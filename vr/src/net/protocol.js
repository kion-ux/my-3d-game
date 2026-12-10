// MAGIA FRACTA — network protocol: message encode/decode + strict validation of untrusted peer input.
// PURE module (no three.js / DOM): unit-tested in Node (tests/unit/net.test.mjs).
//
// Wire format: one JSON string per message (PeerJS 'raw' serialization / BroadcastChannel strings), max MAX_MSG chars.
// Every incoming message goes through decode() → validate(): unknown types, wrong shapes, non-finite numbers,
// oversized strings / arrays and prototype-pollution keys are dropped; numbers are clamped to sane ranges.
// Nothing from a peer is ever evaluated or inserted as HTML (names are drawn as canvas text only).
//
// Messages (t = type). "→" = direction in the star topology (the host is the hub and relays; it stamps the
// sender id on everything it relays, so a guest cannot impersonate anyone):
//   hello   {name, version, protocol, avatar}                    guest → host
//   welcome {yourId, seed, players[], match}                     host → guest
//   reject  {reason:'version'|'full'|'closed', version?}         host → guest
//   join    {player}                                             host → all       leave {id}  host → all
//   s       snapshot {id, h[7], l[7], r[7], f[4], v[3], hp, a, iv, st[4], lo[2], u, g[4]}   any → host → all
//   c       cast {id, p:{s, sd, o[3], d[3], pw, x}}                any → host → all
//   d       damage {to, from, a, ty}                               attacker → host → victim
//   k       death {id, by, cause?, plane?[4], hit?[4]}              victim → host → all  (plane = [nx,ny,nz,d], hit = [x,y,z,r])
//   sv      sever {id, part?, plane[4], hit?[4]}                    victim → host → all  (non-lethal limb loss)
//           ('d' may carry pl[4] / hi[4]: the attacker's blade plane, used by the victim for the two above)
//   sc      scoreboard {players:[[id, kills, deaths]], time}        host → all
//   m       match {op:'start'|'end', kw, tl, players?, reason?}     host → all
//   e       world edit {id, n, op, p[3], r, v, q[3]?}                any → host → all
//   as      ally states {id, n, l:[[u, type, x, y, z, yaw, hp01, flags, anim01] ...]}   owner → host → all
//           (the sender's summoned creatures; the others show them as puppets. An entry that disappears = gone)
//   ad      ally damage {to, from, u, a, ty}                         attacker → host → the ally's owner
//   pi/po   ping/pong {ts}                                          both ways (RTT + keep-alive)
//   bye     {}                                                      leaving
export const CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
export const CODE_LEN = 6;
export const HOST_PREFIX = 'mfracta-';
export const MAX_MSG = 12000;            // max chars of one encoded message
export const MAX_PLAYERS = 8;
export const MAP_HALF = 70;              // positions are clamped to [-MAP_HALF, MAP_HALF] on x/z
export const MAP_Y = [-60, 160];
export const DAMAGE_TYPES = ['magic', 'fire', 'cold', 'shock', 'impact', 'cut', 'blast', 'fall'];
export const MAX_DMG_MSG = 200;          // max damage per damage message
export const NAME_MAX = 12;              // visible characters of a display name
export const DEFAULT_NAME = 'まほうつかい';

/** Summoned creature types that are replicated (index = wire id: append only). */
export const ALLY_TYPES = ['guardian', 'wolf', 'drake', 'spirit_knight'];
export const MAX_ALLIES = 8;             // replicated summons per player
export const ALLY_FLAG = { ATTACK: 1, AIR: 2, BREATH: 4, GUARD: 8, DEAD: 16 };

const TYPES = new Set(['hello', 'welcome', 'reject', 'join', 'leave', 's', 'c', 'd', 'k', 'sv', 'sc', 'm', 'e', 'as', 'ad', 'pi', 'po', 'bye']);
const BAD_KEYS = new Set(['__proto__', 'constructor', 'prototype']);
const ID_RE = /^[A-Za-z0-9_-]{1,64}$/;
const DEF_ID_RE = /^[A-Za-z0-9_.:-]{1,48}$/;

// ------------------------------------------------------------------ room codes
export function makeCode(rand = Math.random) {
  let s = '';
  for (let i = 0; i < CODE_LEN; i++) s += CODE_CHARS[Math.floor(rand() * CODE_CHARS.length) % CODE_CHARS.length];
  return s;
}
/** Uppercase, drop invalid characters, max 6. */
export function normalizeCode(v) {
  let out = '';
  for (const ch of String(v ?? '').toUpperCase()) if (CODE_CHARS.includes(ch) && out.length < CODE_LEN) out += ch;
  return out;
}
export const isCode = (s) => typeof s === 'string' && s.length === CODE_LEN && normalizeCode(s) === s;
export const hostPeerId = (code) => HOST_PREFIX + String(code).toLowerCase();
export const isId = (s) => typeof s === 'string' && ID_RE.test(s);
export const isDefId = (s) => typeof s === 'string' && DEF_ID_RE.test(s);

// ------------------------------------------------------------------ primitives
export const fin = (v) => typeof v === 'number' && Number.isFinite(v);
export const num = (v, lo, hi, def = lo) => (fin(v) ? (v < lo ? lo : v > hi ? hi : v) : def);
const int = (v, lo, hi, def = lo) => Math.round(num(v, lo, hi, def));

/**
 * Display name sanitiser: strips control / format / bidi / zero-width characters and markup-ish brackets,
 * collapses whitespace, keeps at most NAME_MAX visible characters (code points). Falls back to DEFAULT_NAME.
 */
export function sanitizeName(v, fallback = DEFAULT_NAME) {
  if (typeof v !== 'string') return fallback;
  if (v.length > 200) v = v.slice(0, 200);
  // \p{C}: control, format (incl. bidi overrides, zero-width joiners), surrogates, private use, unassigned
  let s = v.replace(/[\p{C}<>&"'`\\]/gu, '').replace(/\s+/gu, ' ').trim();
  // drop combining marks beyond 2 per base character ("zalgo" text would overflow the name tag)
  s = s.replace(/(\p{M}{2})\p{M}+/gu, '$1');
  const cps = Array.from(s);
  if (cps.length > NAME_MAX) s = cps.slice(0, NAME_MAX).join('');
  return s || fallback;
}

/** Version strings like '0.2.0' (max 16 chars). */
export const sanitizeVersion = (v) => (typeof v === 'string' && /^[0-9A-Za-z.+-]{1,16}$/.test(v) ? v : '?');

/** Avatar customisation {preset, colors}: preset id string, colours as numbers or '#rrggbb' (max 8 keys). */
export function sanitizeAvatar(a) {
  if (typeof a === 'string') a = { preset: a };          // settings.avatar may be a plain preset id
  if (!a || typeof a !== 'object' || Array.isArray(a)) return null;
  const out = { preset: typeof a.preset === 'string' && /^[A-Za-z0-9_-]{1,24}$/.test(a.preset) ? a.preset : null, colors: null };
  const c = a.colors;
  if (c && typeof c === 'object' && !Array.isArray(c)) {
    const cols = {};
    let n = 0;
    for (const k of Object.keys(c)) {
      if (n >= 8 || BAD_KEYS.has(k) || !/^[A-Za-z0-9_]{1,16}$/.test(k)) continue;
      const v = c[k];
      if (fin(v)) { cols[k] = int(v, 0, 0xffffff); n++; } else if (typeof v === 'string' && /^#[0-9a-fA-F]{6}$/.test(v)) { cols[k] = v; n++; }
    }
    if (n) out.colors = cols;
  }
  return out.preset || out.colors ? out : null;
}

/** Fixed-length numeric array, every entry finite (clamped to ±lim); null when the shape is wrong. */
function numArr(a, n, lim = 1e4) {
  if (!Array.isArray(a) || a.length !== n) return null;
  for (let i = 0; i < n; i++) if (!fin(a[i])) return null;
  return a.map((x) => (x < -lim ? -lim : x > lim ? lim : x));
}
/** Clamp an [x,y,z,...] position in place to the map. */
export function clampPos(a, o = 0) {
  a[o] = num(a[o], -MAP_HALF, MAP_HALF, 0);
  a[o + 1] = num(a[o + 1], MAP_Y[0], MAP_Y[1], 0);
  a[o + 2] = num(a[o + 2], -MAP_HALF, MAP_HALF, 0);
  return a;
}
/** Normalise a quaternion stored at a[o..o+3] (identity when degenerate). */
function normQuat(a, o) {
  const l = Math.hypot(a[o], a[o + 1], a[o + 2], a[o + 3]);
  if (!(l > 1e-6)) { a[o] = a[o + 1] = a[o + 2] = 0; a[o + 3] = 1; return a; }
  for (let i = 0; i < 4; i++) a[o + i] /= l;
  return a;
}
/** Pose [x,y,z,qx,qy,qz,qw]. */
function pose(a) {
  const p = numArr(a, 7);
  return p ? normQuat(clampPos(p), 3) : null;
}
function unitDir(a) {
  const d = numArr(a, 3, 10);
  if (!d) return null;
  const l = Math.hypot(d[0], d[1], d[2]);
  if (!(l > 1e-6)) return [0, 0, -1];
  return [d[0] / l, d[1] / l, d[2] / l];
}

/** Cut plane [nx,ny,nz,d] (normal normalised, d clamped) or null. */
export function cutPlane(a) {
  const p = numArr(a, 4, 1e3);
  if (!p) return null;
  const l = Math.hypot(p[0], p[1], p[2]);
  if (!(l > 1e-6)) return null;
  return [p[0] / l, p[1] / l, p[2] / l, num(p[3] / l, -300, 300, 0)];
}
/** Blade region [x,y,z,r] or null. */
export function cutHit(a) {
  const h = numArr(a, 4);
  if (!h) return null;
  clampPos(h); h[3] = num(h[3], 0, 3, 0.5);
  return h;
}
const CAUSES = ['cut', 'fire', 'cold', 'shock', 'impact', 'blast', 'fall', 'magic'];

// ------------------------------------------------------------------ cast "extra" payloads
/** Heuristic numeric caps by key name: hostile peers must not be able to cast 1e9-radius blasts or 1e6 damage. */
const CAPS = [
  [/damage|dmg|hurt|heal/i, 0, 150],
  [/radius|range|length|width|size|dist|reach|spread|height|depth|crater/i, -40, 40],
  [/force|impulse|strength|speed|power|knock|push|pull|vel/i, -160, 160],
  [/count|samples|chain|branches|bounce|pierce|segments|num|^n$/i, 0, 16],
  [/life|delay|time|duration|dur|seconds|hold/i, 0, 20],
];
function capNum(key, v) {
  for (const [re, lo, hi] of CAPS) if (re.test(key)) return num(v, lo, hi, 0);
  return num(v, -1e4, 1e4, 0);
}
/**
 * Deep-copy a cast's `extra` (or kit opts) into plain JSON data: finite numbers (capped by key name), short strings,
 * booleans, null, arrays (≤ 64), objects (≤ 32 keys), depth ≤ 4. Vector3 → [x,y,z], Color → '#rrggbb'.
 * Functions, Object3D, owners / targets / casters and prototype keys are dropped. Used on send AND on receive.
 */
export function sanitizeExtra(v, depth = 0, key = '') {
  if (v === null || v === undefined) return null;
  const t = typeof v;
  if (t === 'number') return capNum(key, v);
  if (t === 'boolean') return v;
  if (t === 'string') return v.length <= 64 ? v : v.slice(0, 64);
  if (t !== 'object' || depth > 4) return null;
  if (v.isVector3) return [capNum(key, v.x), capNum(key, v.y), capNum(key, v.z)];
  if (v.isColor && typeof v.getHexString === 'function') return `#${v.getHexString()}`;
  if (v.isObject3D || v.isMaterial || v.isBufferGeometry) return null;
  if (Array.isArray(v)) {
    const n = Math.min(v.length, 64), out = new Array(n);
    for (let i = 0; i < n; i++) out[i] = sanitizeExtra(v[i], depth + 1, key);
    return out;
  }
  const out = {};
  let n = 0;
  for (const k of Object.keys(v)) {
    if (n >= 32) break;
    if (BAD_KEYS.has(k) || k === 'owner' || k === 'target' || k === 'caster' || k === 'game' || k === 'ctx' || k.length > 32) continue;
    const x = v[k];
    if (typeof x === 'function' || x === undefined) continue;
    if (x && typeof x === 'object' && (x.kind === 'player' || x.kind === 'actor' || x.kind === 'remote')) continue;   // combatants
    out[k] = sanitizeExtra(x, depth + 1, k);
    n++;
  }
  return out;
}

// ------------------------------------------------------------------ encode / decode
/** Encode a message object to the wire string (null if it would be too large). */
export function encode(msg) {
  let s;
  try { s = JSON.stringify(msg); } catch (e) { return null; }
  return s && s.length <= MAX_MSG ? s : null;
}

/** Wire string → validated message or null. Never throws. */
export function decode(str) {
  if (typeof str !== 'string' || str.length < 7 || str.length > MAX_MSG || str.charCodeAt(0) !== 123 /* { */) return null;
  let m;
  try { m = JSON.parse(str); } catch (e) { return null; }
  return validate(m);
}

function plain(m) { return m && typeof m === 'object' && !Array.isArray(m); }

function playerInfo(p) {
  if (!plain(p) || !isId(p.id)) return null;
  return { id: p.id, name: sanitizeName(p.name), isHost: p.isHost === true, kills: int(p.kills, 0, 999, 0), deaths: int(p.deaths, 0, 999, 0), avatar: sanitizeAvatar(p.avatar) };
}
function board(list) {
  if (!Array.isArray(list)) return null;
  const out = [];
  for (let i = 0; i < Math.min(list.length, MAX_PLAYERS); i++) {
    const r = list[i];
    if (Array.isArray(r) && r.length === 3 && isId(r[0])) out.push([r[0], int(r[1], 0, 999, 0), int(r[2], 0, 999, 0)]);
  }
  return out;
}

/** Validate + normalise a parsed message. Returns a NEW clean object (only known fields) or null. */
export function validate(m) {
  if (!plain(m) || typeof m.t !== 'string' || !TYPES.has(m.t)) return null;
  const optId = (v) => (v === undefined || v === null ? null : isId(v) ? v : undefined);
  switch (m.t) {
    case 'hello':
      return { t: 'hello', name: sanitizeName(m.name), version: sanitizeVersion(m.version), protocol: int(m.protocol, 0, 1e6, 0), avatar: sanitizeAvatar(m.avatar) };
    case 'welcome': {
      if (!isId(m.yourId) || !Array.isArray(m.players) || m.players.length > MAX_PLAYERS) return null;
      const players = m.players.map(playerInfo).filter(Boolean);
      const mt = plain(m.match) ? m.match : {};
      return {
        t: 'welcome', yourId: m.yourId, seed: int(m.seed, 0, 0xffffffff, 0), players,
        match: { active: mt.active === true, time: num(mt.time, 0, 36000, 0), kw: int(mt.kw, 1, 99, 5), tl: num(mt.tl, 30, 7200, 360) },
      };
    }
    case 'reject':
      return { t: 'reject', reason: ['version', 'full', 'closed'].includes(m.reason) ? m.reason : 'closed', version: sanitizeVersion(m.version) };
    case 'join': { const p = playerInfo(m.player); return p ? { t: 'join', player: p } : null; }
    case 'leave': return isId(m.id) ? { t: 'leave', id: m.id } : null;
    case 's': {
      const id = optId(m.id); if (id === undefined) return null;
      const h = pose(m.h), l = pose(m.l), r = pose(m.r), f = numArr(m.f, 4), v = numArr(m.v, 3, 60);
      if (!h || !l || !r || !f) return null;
      clampPos(f); f[3] = num(f[3], -10, 10, 0);
      const st = numArr(m.st, 4, 100) || [0, 0, 0, 0];
      const g = numArr(m.g, 4, 1) || [0, 0, 0, 0];
      for (let i = 0; i < 4; i++) { st[i] = num(st[i], 0, i === 3 ? 1 : 30, 0); g[i] = num(g[i], 0, 1, 0); }
      const lo = Array.isArray(m.lo) && m.lo.length === 2 ? m.lo.map((x) => (isDefId(x) ? x : null)) : [null, null];
      return {
        t: 's', id, n: int(m.n, 0, 2 ** 31, 0), ts: num(m.ts, 0, 1e12, 0), h, l, r, f, v: v || [0, 0, 0],
        hp: num(m.hp, 0, 1000, 100), mhp: num(m.mhp, 1, 1000, 100), a: m.a === 1 || m.a === true, iv: m.iv === 1 || m.iv === true,
        st, lo, u: num(m.u, 0, 1, 0), g,
      };
    }
    case 'c': {
      const id = optId(m.id); if (id === undefined) return null;
      const p = m.p;
      if (!plain(p) || !isDefId(p.s)) return null;
      const o = numArr(p.o, 3), d = unitDir(p.d);
      if (!o || !d) return null;
      clampPos(o);
      const sd = p.sd === 'left' || p.sd === 'both' ? p.sd : 'right';
      let x = null;
      if (p.x !== undefined && p.x !== null) { x = sanitizeExtra(p.x); if (x && typeof x === 'object' && !Array.isArray(x) && x.kit !== undefined && typeof x.kit !== 'string') return null; }
      return { t: 'c', id, p: { s: p.s, sd, o, d, pw: num(p.pw, 0, 4, 1), x } };
    }
    case 'd': {
      const from = optId(m.from); if (from === undefined || !isId(m.to)) return null;
      const out = { t: 'd', to: m.to, from, a: num(m.a, 0, MAX_DMG_MSG, 0), ty: DAMAGE_TYPES.includes(m.ty) ? m.ty : 'magic' };
      const pl = m.pl == null ? null : cutPlane(m.pl);
      if (pl) { out.pl = pl; out.hi = m.hi == null ? null : cutHit(m.hi); }
      return out;
    }
    case 'k': {
      const id = optId(m.id), by = optId(m.by);
      if (id === undefined || by === undefined) return null;
      const out = { t: 'k', id, by };
      if (CAUSES.includes(m.cause)) out.cause = m.cause;
      const pl = m.plane == null ? null : cutPlane(m.plane);
      if (pl) { out.plane = pl; out.hit = m.hit == null ? null : cutHit(m.hit); }
      return out;
    }
    case 'sv': {
      const id = optId(m.id), plane = cutPlane(m.plane);
      if (id === undefined || !plane) return null;
      return { t: 'sv', id, part: typeof m.part === 'string' && /^[A-Za-z0-9_]{1,24}$/.test(m.part) ? m.part : null, plane, hit: m.hit == null ? null : cutHit(m.hit) };
    }
    case 'sc': { const b = board(m.players); return b ? { t: 'sc', players: b, time: num(m.time, 0, 36000, 0) } : null; }
    case 'm': {
      if (m.op !== 'start' && m.op !== 'end') return null;
      const out = { t: 'm', op: m.op, kw: int(m.kw, 1, 99, 5), tl: num(m.tl, 30, 7200, 360) };
      if (m.op === 'end') { out.players = board(m.players) || []; out.reason = ['kills', 'time', 'host', 'end'].includes(m.reason) ? m.reason : 'end'; }
      return out;
    }
    case 'e': {
      const id = optId(m.id); if (id === undefined) return null;
      if (!['crater', 'raise', 'trench', 'paint'].includes(m.op)) return null;
      const p = numArr(m.p, 3); if (!p) return null;
      clampPos(p);
      const q = m.q === undefined || m.q === null ? null : numArr(m.q, 3);
      if (q) clampPos(q);
      return { t: 'e', id, n: int(m.n, 0, 2 ** 31, 0), op: m.op, p, q, r: num(m.r, 0.1, 12, 1), v: num(m.v, -4, 4, 0), f: ['scorch', 'wet', 'frozen', 'grass'].includes(m.f) ? m.f : null };
    }
    case 'as': {
      const id = optId(m.id); if (id === undefined) return null;
      if (!Array.isArray(m.l) || m.l.length > MAX_ALLIES) return null;
      const l = [];
      for (let i = 0; i < m.l.length; i++) {
        const a = numArr(m.l[i], 9, 65535); if (!a) return null;
        const u = int(a[0], 0, 65535, 0), ty = Math.round(a[1]);
        if (u < 1 || !(ty >= 0 && ty < ALLY_TYPES.length) || l.some((e) => e[0] === u)) return null;
        clampPos(a, 2);
        l.push([u, ty, a[2], a[3], a[4], num(a[5], -7, 7, 0), num(a[6], 0, 1, 1), int(a[7], 0, 255, 0), num(a[8], 0, 1, 0)]);
      }
      return { t: 'as', id, n: int(m.n, 0, 2 ** 31, 0), l };
    }
    case 'ad': {
      const from = optId(m.from); if (from === undefined || !isId(m.to)) return null;
      const u = int(m.u, 0, 65535, 0); if (u < 1) return null;
      return { t: 'ad', to: m.to, from, u, a: num(m.a, 0, MAX_DMG_MSG, 0), ty: DAMAGE_TYPES.includes(m.ty) ? m.ty : 'magic' };
    }
    case 'pi': case 'po': return { t: m.t, ts: num(m.ts, 0, 1e13, 0) };
    case 'bye': return { t: 'bye' };
    default: return null;
  }
}

// ------------------------------------------------------------------ rate limiting
/** Token bucket: `rate` tokens per second, burst `burst`. take(now_s, cost) -> bool. */
export class Bucket {
  constructor(rate, burst) { this.rate = rate; this.burst = burst; this.tokens = burst; this.t = -1; }
  take(now, cost = 1) {
    if (this.t < 0) this.t = now;
    this.tokens = Math.min(this.burst, this.tokens + (now - this.t) * this.rate);
    this.t = now;
    if (this.tokens < cost) return false;
    this.tokens -= cost;
    return true;
  }
}

/** Per-peer limits per message type: [rate per second, burst]. Messages beyond them are dropped. */
export const LIMITS = {
  all: [110, 170], s: [30, 45], c: [14, 24], d: [30, 40], k: [2, 3], sv: [3, 5], e: [10, 20], as: [14, 20], ad: [30, 40], pi: [4, 6], po: [4, 6], hello: [1, 2],
};
/** Damage accepted from one peer per second (sum of damage messages). */
export const DMG_PER_SEC = 320;
