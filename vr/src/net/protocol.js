// MAGIA FRACTA — network protocol: message encode/decode + strict validation of untrusted peer input.
// PURE module (no three.js / DOM): unit-tested in Node (tests/unit/net.test.mjs). Reads the world profile (WORLD.extent)
// lazily from core/config.js (no imports there) for the position clamp.
//
// Wire format: one JSON string per message (PeerJS 'raw' serialization / BroadcastChannel strings), max MAX_MSG chars.
// Every incoming message goes through decode() → validate(): unknown types, wrong shapes, non-finite numbers,
// oversized strings / arrays and prototype-pollution keys are dropped; numbers are clamped to sane ranges.
// Nothing from a peer is ever evaluated or inserted as HTML (names are drawn as canvas text only).
//
// Messages (t = type). "→" = direction in the star topology (the host is the hub and relays; it stamps the
// sender id on everything it relays, so a guest cannot impersonate anyone). "?" = optional field.
//   hello   {name, version, protocol, avatar, mods?[], wp?}      guest → host
//           (mods = the guest's enabled mods, 'id@hash' strings, see MODS below; wp = its world profile id)
//   welcome {yourId, seed, players[], match{active, time, kw, tl, md?}, wp?{id, ext}, tod?, hp?[3], mods?[]}   host → guest
//           (wp = the host's world profile: a guest on another profile reloads with ?world=; tod = time of day 0..1;
//            hp = the host player's position; mods = the host's mod list)
//   reject  {reason:'version'|'full'|'closed'|'mods'|'world', version?, mods?[], wp?{id, ext}}   host → guest
//           ('mods': the two mod lists differ, mods = the host's list; 'world': other world profile, wp = the host's)
//   join    {player}                                             host → all       leave {id}  host → all
//   s       snapshot {id, h[7], l[7], r[7], f[4], v[3], hp, a, iv, st[4], lo[2], u, g[4], sp?, df?, x?}   any → host → all
//           (h / l / r = head / hand poses [x, y, z, qx, qy, qz, qw] with the position relative to the feet f[0..2],
//            each offset clamped to +-24 m; f[3] = body yaw; a / iv 0 | 1)
//           (sp 1 = spectator: receivers hide the avatar and ignore its casts; df = duel flag 0 off / 1 arming / 2 armed;
//            x = EXTRAS, see below)
//   c       cast {id, p:{s, sd, o[3], d[3], pw, x}}                any → host → all
//   d       damage {to, from, a, ty, en?, u?}                      attacker → host → victim
//           (en 1 = a host-owned enemy hit the victim: u = the enemy's net id; host → guest only, applied at once)
//   k       death {id, by, cause?, plane?[4], hit?[4]}              victim → host → all  (plane = [nx,ny,nz,d], hit = [x,y,z,r])
//   sv      sever {id, part?, plane[4], hit?[4]}                    victim → host → all  (non-lethal limb loss)
//           ('d' may carry pl[4] / hi[4]: the attacker's blade plane, used by the victim for the two above)
//           Planes on the wire: d is RELATIVE to the hit point when the message carries one (dRel = d + n·hit,
//           planeWire / cutPlane), so a cut is exact (< 1 mm) anywhere in a 1 km world; absolute d without a hit.
//   sc      scoreboard {players:[[id, kills, deaths] | [id, kills, deaths, score, team, lives]], time, tm?[2]}   host → all
//   m       match {op:'start'|'end', kw, tl, md?, players?, reason?, tm?}   host → all   (md = match descriptor, matchDesc)
//   e       world edit {id, n, op, p[3], r, v, q[3]?}                any → host → all
//   as      actor states {id, n, l:[[u, type, x, y, z, yaw, hp01, flags, anim01, k?] ...]}   owner → host → all
//           k (10th column, absent = 0): 0 = the sender's summoned creature (type = ALLY_TYPES index, <= MAX_ALLIES rows),
//           1 = a host-owned enemy (type = ENEMY_TYPES index, <= MAX_ENEMY_ROWS rows). The others show them as
//           puppets. An entry that disappears = gone. One 'as' stream per sender (LIMITS.as): the host puts its
//           enemy rows into the SAME message as its own ally rows. TYPE COLUMN: a builtin table index (number) OR a string id
//           (1-24 chars [a-z0-9_]) for types registered at runtime with registerAllyType / registerEnemyType (new
//           summons, sandbox spawns, mods). allyWire / enemyWire give the column for a type id, allyTypeOf / enemyTypeOf
//           resolve it; a peer that does not know a string id skips that row silently (the message stays valid).
//   ad      ally damage {to, from, u, a, ty}                         attacker → host → the ally's owner
//   w       world clock {tod 0..1, ds (s per day), wx (weather / mood 0..7)}   host → all
//   z       hill state {i, o (team -1..1 | peer id | null), p 0..1, c 0|1}   host → all
//   tj      team join {id, team 0|1}                                 guest → host → all
//   ap      enemy projectile (visual only on guests) {u, ty, o[3], v[3]}   host → all
//   ek      enemy kill {u, by}                                       host → all
//   pi/po   ping/pong {ts}                                          both ways (RTT + keep-alive)
//   bye     {}                                                      leaving
//
// Generic carriers of protocol 3 (validated here, never interpreted by the netcode, so new features need no bump):
//   EXTRAS  's'.x = small per-player state object (snapExtras): at most 6 keys, key = 1-3 chars [a-z0-9], value = a
//           finite number (clamped to +-65535, rounded to 3 decimals) | a string of <= 24 chars [a-z0-9_.-] | an array
//           of <= 8 such numbers. Malformed entries are dropped (never the snapshot). The sender fills net.extras
//           (Net.setExtra), receivers read RemotePlayer.extras (null when absent). Reserved keys: mf = morph form id
//           (the player is transformed into a creature), sc = body scale 0.2-5, cx = combat extras (stagger / dodge /
//           combo flags).
//   MODS    hello.mods / welcome.mods = enabled mods as 'id@hash' strings (<= 24 entries, each 1-64 chars
//           [A-Za-z0-9_.@-], sanitizeMods). Net sends net.modList; the host compares the guest's list with its own
//           (modsEqual: same set, any order) and refuses the join with reject reason 'mods' when they differ.
//   CASTS   'c'.p.x (a spell's `extra`, sanitizeExtra, used on send AND receive): plain JSON data, objects <= 32 keys
//           (key <= 32 chars; so the 12 keys the content rules allow per extra always pass), arrays <= 64, strings <=
//           64 chars, depth <= 4. Numbers are capped BY KEY NAME (CAPS): damage / dmg / heal 0-150, radius / range /
//           size / dist / height ... +-40, force / speed / power / vel ... +-160, count / chain / num / n 0-16, life /
//           time / duration / delay 0-20, any other key +-1e4. The keys owner / target / caster / game / ctx and
//           combatant objects are dropped. A cast whose message would exceed MAX_MSG is sent without its extra.
import { WORLD } from '../core/config.js';

/** Bump with any change to what a message means. 3 (open world): positions clamped to mapHalf() of the world profile
 *  and MAP_Y [-60, 220], cut planes relative to the hit point, quaternions rounded to 4 decimals, match descriptor
 *  'md', 'sc' score / team / lives columns + team totals, 'w' / 'z' / 'tj' / 'ap' / 'ek', 'as' kind column, 'd' en / u,
 *  's' sp / df / x (extras) and feet-relative head / hand poses, welcome wp / tod / hp / mods, hello mods / wp, reject
 *  'mods' / 'world', string type ids in 'as' rows. (2: hand quats are grips for flat senders too; crater edits carry
 *  flood as a negative depth and receivers apply the dry-land clamp.) */
export const NET_PROTOCOL = 3;
export const CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
export const CODE_LEN = 6;
export const HOST_PREFIX = 'mfracta-';
export const MAX_MSG = 12000;            // max chars of one encoded message
export const MAX_PLAYERS = 8;
/** Positions are clamped to [-mapHalf(), mapHalf()] on x/z: WORLD.extent / 2 + 32 (classic 96, open 544). Live
 *  binding: refreshed by every mapHalf() call (the world profile is applied at boot, after this module loaded). */
export let MAP_HALF = 96;
export const MAP_Y = [-60, 220];
export const WORLD_IDS = ['classic', 'open'];
export const DAMAGE_TYPES = ['magic', 'fire', 'cold', 'shock', 'impact', 'cut', 'blast', 'fall'];
export const MAX_DMG_MSG = 200;          // max damage per damage message
export const NAME_MAX = 12;              // visible characters of a display name
export const DEFAULT_NAME = 'まほうつかい';

/** Summoned creature types that are replicated (index = wire id: append only). */
export const ALLY_TYPES = ['guardian', 'wolf', 'drake', 'spirit_knight'];
export const MAX_ALLIES = 8;             // replicated summons per player
// CURSED / PETRIFIED: claimed by the morph core (morph.md Q6) for 'as' k=1 enemy rows (curse = shown as a critter,
// petrified = stone tint, anim column = scale x 100); senders / receivers arrive with the morph net glue (MS6)
export const ALLY_FLAG = { ATTACK: 1, AIR: 2, BREATH: 4, GUARD: 8, DEAD: 16, CURSED: 32, PETRIFIED: 64 };
/** Host-owned enemy types replicated as 'as' rows with k = 1 (index = wire id: append only). */
export const ENEMY_TYPES = ['golem', 'wisp', 'brute', 'archer', 'bomber', 'knight', 'shaman', 'wolf', 'serpent', 'colossus'];
export const MAX_ENEMY_ROWS = 24;        // enemy rows per 'as' message
const TYPE_ID_RE = /^[a-z0-9_]{1,24}$/;
const _allyExtra = new Set(), _enemyExtra = new Set();
/**
 * Register a replicated summon type that is not in ALLY_TYPES (new summons, mods): its 'as' rows carry the string id
 * instead of a table index. Call it on every peer before the first summon (content / mod registration). Returns false
 * for an id that cannot travel (1-24 chars [a-z0-9_]).
 */
export function registerAllyType(id) {
  if (typeof id !== 'string' || !TYPE_ID_RE.test(id)) return false;
  if (ALLY_TYPES.indexOf(id) < 0) _allyExtra.add(id);
  return true;
}
/** 'as' type column (k = 0 row) → actor type id, or null when this peer does not know it (skip the row). */
export function allyTypeOf(v) {
  if (typeof v === 'number') return ALLY_TYPES[v] || null;
  return typeof v === 'string' && (_allyExtra.has(v) || ALLY_TYPES.indexOf(v) >= 0) ? v : null;
}
/** Actor type id → 'as' type column of an ally row (builtin index, or the registered string id); null = not replicated. */
export function allyWire(id) {
  const i = ALLY_TYPES.indexOf(id);
  return i >= 0 ? i : _allyExtra.has(id) ? id : null;
}
/** The same three for host-owned enemies (k = 1 rows, ENEMY_TYPES). */
export function registerEnemyType(id) {
  if (typeof id !== 'string' || !TYPE_ID_RE.test(id)) return false;
  if (ENEMY_TYPES.indexOf(id) < 0) _enemyExtra.add(id);
  return true;
}
export function enemyTypeOf(v) {
  if (typeof v === 'number') return ENEMY_TYPES[v] || null;
  return typeof v === 'string' && (_enemyExtra.has(v) || ENEMY_TYPES.indexOf(v) >= 0) ? v : null;
}
export function enemyWire(id) {
  const i = ENEMY_TYPES.indexOf(id);
  return i >= 0 ? i : _enemyExtra.has(id) ? id : null;
}
/** Join refusal codes ('reject'.reason). */
export const REJECTS = ['version', 'full', 'closed', 'mods', 'world'];
export const MAX_MODS = 24;              // entries of a mod list (hello / welcome / reject)
/** Match rule sets of the 'online' mode (match descriptor md.rules). */
export const RULES = ['ffa', 'tdm', 'koth', 'lms'];

/**
 * Interest management (D15): send / relay rate tiers by the distance between two players (m): < near 20 Hz,
 * < mid 5 Hz, else 1 Hz, with `hyst` m of hysteresis. Casts / edits are relayed only to receivers within castRelay of
 * the origin; a receiver skips a cast replay when both the origin and origin + dir x castReach are > castSkip away
 * (Net applies the two cast / edit rules only in a streamed world, i.e. the open profile: on the classic map every
 * peer holds the whole village and replays everything).
 */
export const IM = { near: 80, mid: 250, hyst: 10, hz: [20, 5, 1], castRelay: 160, castSkip: 140, castReach: 45 };

/** Rate tier (0 = 20 Hz, 1 = 5 Hz, 2 = 1 Hz) for distance d (m); prev = the current tier (-1 = none) for hysteresis:
 *  a pair moves to a farther tier only IM.hyst m beyond the boundary, and back below the boundary itself. */
export function rateTier(d, prev = -1) {
  if (!(d >= 0)) return 0;                    // unknown distance: full rate
  const h = prev >= 0 ? IM.hyst : 0;
  let t = 0;
  if (d >= IM.near + (prev <= 0 ? h : 0)) t = 1;
  if (d >= IM.mid + (prev <= 1 ? h : 0)) t = 2;
  return t;
}
/** Remote snapshot jump (m) treated as a teleport for a snapshot interval of intervalMs (14 m/s x 1.5 + 1 m, >= 4). */
export const teleportDist = (intervalMs) => Math.max(4, 14 * (intervalMs / 1000) * 1.5 + 1);
/** Interpolation delay (ms) behind the newest snapshot for a snapshot interval of intervalMs. */
export const interpDelay = (intervalMs) => Math.max(100, 1.5 * intervalMs);

const TYPES = new Set(['hello', 'welcome', 'reject', 'join', 'leave', 's', 'c', 'd', 'k', 'sv', 'sc', 'm', 'e', 'as', 'ad', 'w', 'z', 'tj', 'ap', 'ek', 'pi', 'po', 'bye']);
const BAD_KEYS = new Set(['__proto__', 'constructor', 'prototype']);
const ID_RE = /^[A-Za-z0-9_-]{1,64}$/;
const DEF_ID_RE = /^[A-Za-z0-9_.:-]{1,48}$/;
const POI_RE = /^[A-Za-z0-9_-]{1,24}$/;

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
/** Half-size (m) of the position clamp square for the current world profile (refreshes the MAP_HALF binding). */
export function mapHalf() {
  const e = WORLD && WORLD.extent;
  MAP_HALF = (Number.isFinite(e) ? Math.max(128, Math.min(4096, e)) : 128) / 2 + 32;
  return MAP_HALF;
}
mapHalf();
/** Clamp an [x,y,z,...] position in place to the map. */
export function clampPos(a, o = 0) {
  const h = mapHalf();
  a[o] = num(a[o], -h, h, 0);
  a[o + 1] = num(a[o + 1], MAP_Y[0], MAP_Y[1], 0);
  a[o + 2] = num(a[o + 2], -h, h, 0);
  return a;
}
const q4 = (x) => Math.round(x * 1e4) / 1e4 + 0;      // + 0: no -0 on the wire
/**
 * Normalise a quaternion stored at a[o..o+3] (identity when degenerate), rounded to 4 decimals: the host re-encodes
 * what it relays, and 17-digit doubles made a relayed snapshot ~570 chars. A quaternion the sender already rounded
 * (|q| within 2e-3 of 1, e.g. 3-decimal components) is only rounded, so the relay does not grow it by a digit.
 */
function normQuat(a, o) {
  const l = Math.hypot(a[o], a[o + 1], a[o + 2], a[o + 3]);
  if (!(l > 1e-6)) { a[o] = a[o + 1] = a[o + 2] = 0; a[o + 3] = 1; return a; }
  const k = Math.abs(l - 1) <= 2e-3 ? 1 : 1 / l;
  for (let i = 0; i < 4; i++) a[o + i] = q4(a[o + i] * k);
  return a;
}
const REL_MAX = 24;                      // |head / hand offset| from the feet (m): a body scaled x5 (extras sc) still fits
/** Pose [x,y,z,qx,qy,qz,qw] with the position RELATIVE to the snapshot's feet (protocol 3: short numbers anywhere). */
function pose(a) {
  const p = numArr(a, 7);
  if (!p) return null;
  for (let i = 0; i < 3; i++) p[i] = num(p[i], -REL_MAX, REL_MAX, 0);
  return normQuat(p, 3);
}
function unitDir(a) {
  const d = numArr(a, 3, 10);
  if (!d) return null;
  const l = Math.hypot(d[0], d[1], d[2]);
  if (!(l > 1e-6)) return [0, 0, -1];
  return [d[0] / l, d[1] / l, d[2] / l];
}

const PLANE_REL = 300;                    // |dRel| limit (a blade plane passes within metres of its hit point)
/**
 * Cut plane from the wire: [nx, ny, nz, dRel] with dRel = d + n·hit when the message carries a (validated) hit point,
 * else the absolute d (legacy). Returns the ABSOLUTE plane [nx, ny, nz, d] (n normalised) or null. Relative planes
 * keep a blade cut exact (< 1 mm at the hit) anywhere in the world: the normal's rounding only rotates the plane about
 * the hit point instead of shifting it by |position| x rounding error.
 */
export function cutPlane(a, hit = null) {
  const p = numArr(a, 4, 1e4);
  if (!p) return null;
  const l = Math.hypot(p[0], p[1], p[2]);
  if (!(l > 1e-6)) return null;
  const nx = p[0] / l, ny = p[1] / l, nz = p[2] / l;
  if (hit) return [nx, ny, nz, num(p[3] / l, -PLANE_REL, PLANE_REL, 0) - (nx * hit[0] + ny * hit[1] + nz * hit[2]) + 0];
  const h = mapHalf(), lim = Math.max(PLANE_REL, Math.hypot(h, h, MAP_Y[1]));
  return [nx, ny, nz, num(p[3] / l, -lim, lim, 0)];
}
/**
 * Sender side of cutPlane: absolute plane [nx, ny, nz, d] (unrounded) + optional hit [x, y, z, ...] → wire
 * [nx, ny, nz, dRel] (normal to 4 decimals, dRel to mm; dRel is taken from the exact normal, so the receiver's plane
 * passes the hit point at the same signed distance). No hit → the absolute plane, rounded.
 */
export function planeWire(pl, hit = null) {
  if (!pl) return null;
  const d = hit ? pl[3] + pl[0] * hit[0] + pl[1] * hit[1] + pl[2] * hit[2] : pl[3];
  return [q4(pl[0]), q4(pl[1]), q4(pl[2]), Math.round(d * 1000) / 1000 + 0];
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

// ------------------------------------------------------------------ snapshot extras / mod lists
const XKEY_RE = /^[a-z0-9]{1,3}$/, XSTR_RE = /^[a-z0-9_.-]{0,24}$/;
const xnum = (v) => Math.round((v < -65535 ? -65535 : v > 65535 ? 65535 : v) * 1000) / 1000 + 0;
/**
 * Snapshot extras ('s'.x, see EXTRAS in the header): a NEW clean object with at most 6 entries, or null when nothing
 * valid is left. Key 1-3 chars [a-z0-9]; value = finite number (clamped to +-65535, 3 decimals) | string <= 24 chars
 * [a-z0-9_.-] | array of <= 8 such numbers. Anything else is dropped entry by entry.
 */
export function snapExtras(x) {
  if (!x || typeof x !== 'object' || Array.isArray(x)) return null;
  let out = null, n = 0;
  for (const k of Object.keys(x)) {
    if (n >= 6) break;
    if (!XKEY_RE.test(k)) continue;
    const v = x[k];
    let c;
    if (typeof v === 'number') { if (!fin(v)) continue; c = xnum(v); }
    else if (typeof v === 'string') { if (!XSTR_RE.test(v)) continue; c = v; }
    else if (Array.isArray(v) && v.length <= 8 && v.every(fin)) c = v.map(xnum);
    else continue;
    if (!out) out = {};
    out[k] = c; n++;
  }
  return out;
}
const MOD_RE = /^[A-Za-z0-9_.@-]{1,64}$/;
/** Mod list ('id@hash' strings, see MODS in the header): the valid, distinct entries, at most MAX_MODS. Always an array. */
export function sanitizeMods(v) {
  const out = [];
  if (!Array.isArray(v)) return out;
  for (let i = 0; i < v.length && i < 4 * MAX_MODS && out.length < MAX_MODS; i++) {
    const s = v[i];
    if (typeof s === 'string' && MOD_RE.test(s) && !out.includes(s)) out.push(s);
  }
  return out;
}
/** Do two mod lists name the same set of mods (order-insensitive)? */
export function modsEqual(a, b) {
  a = sanitizeMods(a); b = sanitizeMods(b);
  if (a.length !== b.length) return false;
  for (let i = 0; i < a.length; i++) if (!b.includes(a[i])) return false;
  return true;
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
/** Scoreboard rows: [id, kills, deaths] (ffa, as before) or [id, kills, deaths, score 0-9999, team -1..1, lives 0-9]. */
function board(list) {
  if (!Array.isArray(list)) return null;
  const out = [];
  for (let i = 0; i < Math.min(list.length, MAX_PLAYERS); i++) {
    const r = list[i];
    if (!Array.isArray(r) || !isId(r[0])) continue;
    if (r.length === 3) out.push([r[0], int(r[1], 0, 999, 0), int(r[2], 0, 999, 0)]);
    else if (r.length === 6) out.push([r[0], int(r[1], 0, 999, 0), int(r[2], 0, 999, 0), int(r[3], 0, 9999, 0), int(r[4], -1, 1, -1), int(r[5], 0, 9, 0)]);
  }
  return out;
}
/** Team totals [s0, s1] or undefined. */
function teamTotals(v) {
  return Array.isArray(v) && v.length === 2 && fin(v[0]) && fin(v[1]) ? [int(v[0], 0, 9999, 0), int(v[1], 0, 9999, 0)] : undefined;
}
const bit = (v) => (v === 1 || v === true ? 1 : 0);
/** [x, z] on the map or null. */
function xz(v) {
  if (!Array.isArray(v) || v.length !== 2 || !fin(v[0]) || !fin(v[1])) return null;
  const h = mapHalf();
  return [num(v[0], -h, h, 0), num(v[1], -h, h, 0)];
}

/**
 * Match descriptor of the 'online' mode (D17; 'm' start and welcome.match): {rules 'ffa'|'tdm'|'koth'|'lms', poi (arena
 * POI id <= 24 chars | null), kw, tl, ff 0|1 (friendly fire), flight 0|1, teams [[peer id, 0|1]] <= 8, hill {pts [[x, z]]
 * 1-4, r 2-12, rot 0-600 s} | null, ring {x, z, r0 10-80, r1 2-60, steps [[t, x, z, r <= 80]] <= 8, dps 0-40} | null, pv
 * {fl 0 off / 1 limited / 2 free, ms [costK, regenK] 0.5-2, dk [budget 8-40, move 0-8, flight 0-8, summon 0-8] | null,
 * aa 0|1} | null}. Numbers are clamped; a wrong shape, an unknown rule, a bad POI id, more entries than allowed, or a
 * ring radius outside its range (r0 10-80, step r 0-80: the ring must stay inside the 80 m arena disc) rejects the
 * whole descriptor (null). Returns a NEW clean object.
 */
export function matchDesc(d) {
  if (!plain(d)) return null;
  const rules = d.rules === undefined || d.rules === null ? 'ffa' : d.rules;
  if (!RULES.includes(rules)) return null;
  let poi = null;
  if (d.poi !== undefined && d.poi !== null) { if (typeof d.poi !== 'string' || !POI_RE.test(d.poi)) return null; poi = d.poi; }
  const out = {
    rules, poi, kw: int(d.kw, 1, 99, 5), tl: num(d.tl, 30, 7200, 360), ff: bit(d.ff),
    flight: d.flight === undefined || d.flight === null ? 1 : bit(d.flight), teams: [], hill: null, ring: null, pv: null,
  };
  if (d.teams !== undefined && d.teams !== null) {
    if (!Array.isArray(d.teams) || d.teams.length > MAX_PLAYERS) return null;
    for (const e of d.teams) {
      if (!Array.isArray(e) || e.length !== 2 || !isId(e[0]) || (e[1] !== 0 && e[1] !== 1) || out.teams.some((x) => x[0] === e[0])) return null;
      out.teams.push([e[0], e[1]]);
    }
  }
  if (d.hill !== undefined && d.hill !== null) {
    const hl = d.hill;
    if (!plain(hl) || !Array.isArray(hl.pts) || hl.pts.length < 1 || hl.pts.length > 4) return null;
    const pts = [];
    for (const v of hl.pts) { const q = xz(v); if (!q) return null; pts.push(q); }
    out.hill = { pts, r: num(hl.r, 2, 12, 6), rot: num(hl.rot, 0, 600, 0) };
  }
  if (d.ring !== undefined && d.ring !== null) {
    const rg = d.ring;
    if (!plain(rg) || !fin(rg.r0) || rg.r0 < 10 || rg.r0 > 80) return null;
    const c = xz([rg.x ?? 0, rg.z ?? 0]); if (!c) return null;
    const steps = [];
    if (rg.steps !== undefined && rg.steps !== null) {
      if (!Array.isArray(rg.steps) || rg.steps.length > 8) return null;
      for (const st of rg.steps) {
        if (!Array.isArray(st) || st.length !== 4 || !st.every(fin) || st[3] < 0 || st[3] > 80) return null;
        const q = xz([st[1], st[2]]);
        steps.push([num(st[0], 0, 7200, 0), q[0], q[1], st[3]]);
      }
    }
    out.ring = { x: c[0], z: c[1], r0: rg.r0, r1: num(rg.r1, 2, 60, 8), steps, dps: num(rg.dps, 0, 40, 4) };
  }
  if (d.pv !== undefined && d.pv !== null) {
    const pv = d.pv;
    if (!plain(pv)) return null;
    let ms = [1, 1];
    if (pv.ms !== undefined && pv.ms !== null) {
      if (!Array.isArray(pv.ms) || pv.ms.length !== 2 || !pv.ms.every(fin)) return null;
      ms = [num(pv.ms[0], 0.5, 2, 1), num(pv.ms[1], 0.5, 2, 1)];
    }
    let dk = null;
    if (pv.dk !== undefined && pv.dk !== null) {
      if (!Array.isArray(pv.dk) || pv.dk.length !== 4 || !pv.dk.every(fin)) return null;
      dk = [int(pv.dk[0], 8, 40, 24), int(pv.dk[1], 0, 8, 2), int(pv.dk[2], 0, 8, 1), int(pv.dk[3], 0, 8, 1)];
    }
    out.pv = { fl: int(pv.fl, 0, 2, 2), ms, dk, aa: bit(pv.aa) };
  }
  return out;
}

/** Positive 16-bit net id (actor uid) or 0 when invalid. */
const uid = (v) => (fin(v) && v >= 1 && v <= 65535 ? Math.round(v) : 0);

/** Validate + normalise a parsed message. Returns a NEW clean object (only known fields) or null. */
export function validate(m) {
  if (!plain(m) || typeof m.t !== 'string' || !TYPES.has(m.t)) return null;
  const optId = (v) => (v === undefined || v === null ? null : isId(v) ? v : undefined);
  switch (m.t) {
    case 'hello': {
      const out = { t: 'hello', name: sanitizeName(m.name), version: sanitizeVersion(m.version), protocol: int(m.protocol, 0, 1e6, 0), avatar: sanitizeAvatar(m.avatar), mods: sanitizeMods(m.mods) };
      if (WORLD_IDS.includes(m.wp)) out.wp = m.wp;
      return out;
    }
    case 'welcome': {
      if (!isId(m.yourId) || !Array.isArray(m.players) || m.players.length > MAX_PLAYERS) return null;
      const players = m.players.map(playerInfo).filter(Boolean);
      const mt = plain(m.match) ? m.match : {};
      const out = {
        t: 'welcome', yourId: m.yourId, seed: int(m.seed, 0, 0xffffffff, 0), players,
        match: { active: mt.active === true, time: num(mt.time, 0, 36000, 0), kw: int(mt.kw, 1, 99, 5), tl: num(mt.tl, 30, 7200, 360) },
      };
      // optional protocol-3 fields: dropped (not fatal) when malformed, so a join never fails over them
      const md = mt.md === undefined || mt.md === null ? null : matchDesc(mt.md);
      if (md) out.match.md = md;
      if (plain(m.wp) && WORLD_IDS.includes(m.wp.id)) out.wp = { id: m.wp.id, ext: int(m.wp.ext, 128, 4096, m.wp.id === 'open' ? 1024 : 128) };
      if (fin(m.tod)) out.tod = num(m.tod, 0, 1, 0);
      const hp = numArr(m.hp, 3);
      if (hp) out.hp = clampPos(hp);
      if (Array.isArray(m.mods)) out.mods = sanitizeMods(m.mods);
      return out;
    }
    case 'reject': {
      const out = { t: 'reject', reason: REJECTS.includes(m.reason) ? m.reason : 'closed', version: sanitizeVersion(m.version) };
      if (out.reason === 'mods') out.mods = sanitizeMods(m.mods);
      if (out.reason === 'world' && plain(m.wp) && WORLD_IDS.includes(m.wp.id)) out.wp = { id: m.wp.id, ext: int(m.wp.ext, 128, 4096, m.wp.id === 'open' ? 1024 : 128) };
      return out;
    }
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
      const out = {
        t: 's', id, n: int(m.n, 0, 2 ** 31, 0), ts: num(m.ts, 0, 1e12, 0), h, l, r, f, v: v || [0, 0, 0],
        hp: num(m.hp, 0, 1000, 100), mhp: num(m.mhp, 1, 1000, 100), a: m.a === 1 || m.a === true ? 1 : 0, iv: m.iv === 1 || m.iv === true ? 1 : 0,
        st, lo, u: num(m.u, 0, 1, 0), g,
      };
      if (m.sp === 1 || m.sp === true) out.sp = 1;          // only when set: ffa snapshots stay as small as before
      const df = int(m.df, 0, 2, 0);
      if (df) out.df = df;
      if (m.x !== undefined && m.x !== null) { const x = snapExtras(m.x); if (x) out.x = x; }
      return out;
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
      if (m.en !== undefined && m.en !== null && m.en !== 0) {
        const u = uid(m.u);
        if (m.en !== 1 || !u) return null;                   // a host-owned enemy hit names its enemy
        out.en = 1; out.u = u;
      }
      const hi = m.hi == null ? null : cutHit(m.hi);
      const pl = m.pl == null ? null : cutPlane(m.pl, hi);
      if (pl) { out.pl = pl; out.hi = hi; }
      return out;
    }
    case 'k': {
      const id = optId(m.id), by = optId(m.by);
      if (id === undefined || by === undefined) return null;
      const out = { t: 'k', id, by };
      if (CAUSES.includes(m.cause)) out.cause = m.cause;
      const hit = m.hit == null ? null : cutHit(m.hit);
      const pl = m.plane == null ? null : cutPlane(m.plane, hit);
      if (pl) { out.plane = pl; out.hit = hit; }
      return out;
    }
    case 'sv': {
      const id = optId(m.id); if (id === undefined) return null;
      const hit = m.hit == null ? null : cutHit(m.hit), plane = cutPlane(m.plane, hit);
      if (!plane) return null;
      return { t: 'sv', id, part: typeof m.part === 'string' && /^[A-Za-z0-9_]{1,24}$/.test(m.part) ? m.part : null, plane, hit };
    }
    case 'sc': {
      const b = board(m.players); if (!b) return null;
      const out = { t: 'sc', players: b, time: num(m.time, 0, 36000, 0) };
      const tm = teamTotals(m.tm); if (tm) out.tm = tm;
      return out;
    }
    case 'm': {
      if (m.op !== 'start' && m.op !== 'end') return null;
      const out = { t: 'm', op: m.op, kw: int(m.kw, 1, 99, 5), tl: num(m.tl, 30, 7200, 360) };
      if (m.op === 'end') {
        out.players = board(m.players) || []; out.reason = ['kills', 'time', 'host', 'end'].includes(m.reason) ? m.reason : 'end';
        const tm = teamTotals(m.tm); if (tm) out.tm = tm;
      }
      if (m.md !== undefined && m.md !== null) { const md = matchDesc(m.md); if (!md) return null; out.md = md; }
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
      if (!Array.isArray(m.l) || m.l.length > MAX_ALLIES + MAX_ENEMY_ROWS) return null;
      const l = [];
      let na = 0, ne = 0;
      for (let i = 0; i < m.l.length; i++) {
        const row = m.l[i];
        if (!Array.isArray(row) || (row.length !== 9 && row.length !== 10)) return null;
        // type column: a builtin table index, or the string id of a type registered at runtime (resolved by the receiver)
        let ty = row[1];
        const named = typeof ty === 'string';
        if (named && !TYPE_ID_RE.test(ty)) return null;
        for (let j = 0; j < row.length; j++) if (!fin(row[j]) && !(named && j === 1)) return null;
        const k = row.length === 10 ? row[9] : 0;
        if (k !== 0 && k !== 1) return null;
        const u = int(row[0], 0, 65535, 0);
        if (!named) ty = Math.round(ty);
        if (u < 1 || (!named && !(ty >= 0 && ty < (k ? ENEMY_TYPES : ALLY_TYPES).length))) return null;
        if (k ? ++ne > MAX_ENEMY_ROWS : ++na > MAX_ALLIES) return null;
        for (let j = 0; j < l.length; j++) if (l[j][0] === u && (l[j].length === 10) === (k === 1)) return null;   // uid unique per kind
        const e = [u, ty, row[2], row[3], row[4], num(row[5], -7, 7, 0), num(row[6], 0, 1, 1), int(row[7], 0, 255, 0), num(row[8], 0, 1, 0)];
        clampPos(e, 2);
        if (k) e.push(1);                                    // ally rows stay 9 columns (k = 0 implied)
        l.push(e);
      }
      return { t: 'as', id, n: int(m.n, 0, 2 ** 31, 0), l };
    }
    case 'ad': {
      const from = optId(m.from); if (from === undefined || !isId(m.to)) return null;
      const u = int(m.u, 0, 65535, 0); if (u < 1) return null;
      return { t: 'ad', to: m.to, from, u, a: num(m.a, 0, MAX_DMG_MSG, 0), ty: DAMAGE_TYPES.includes(m.ty) ? m.ty : 'magic' };
    }
    case 'w':
      return fin(m.tod) ? { t: 'w', tod: num(m.tod, 0, 1, 0), ds: num(m.ds, 60, 7200, 1440), wx: int(m.wx, 0, 7, 0) } : null;
    case 'z': {
      let o = null;
      if (typeof m.o === 'number') { if (!fin(m.o)) return null; o = int(m.o, -1, 1, -1); }
      else if (typeof m.o === 'string') { if (!isId(m.o)) return null; o = m.o; }
      else if (m.o !== undefined && m.o !== null) return null;
      return { t: 'z', i: int(m.i, 0, 3, 0), o, p: num(m.p, 0, 1, 0), c: bit(m.c) };
    }
    case 'tj': {
      const id = optId(m.id); if (id === undefined || (m.team !== 0 && m.team !== 1)) return null;
      return { t: 'tj', id, team: m.team };
    }
    case 'ap': {
      const u = uid(m.u); if (!u || !isDefId(m.ty)) return null;
      const o = numArr(m.o, 3), v = numArr(m.v, 3, 120);
      if (!o || !v) return null;
      return { t: 'ap', u, ty: m.ty, o: clampPos(o), v };
    }
    case 'ek': {
      const u = uid(m.u), by = optId(m.by);
      if (!u || by === undefined) return null;
      return { t: 'ek', u, by };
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
  w: [1, 3], z: [6, 10], tj: [4, 8], ap: [20, 30], ek: [10, 20],
};
/** Damage accepted from one peer per second (sum of damage messages). */
export const DMG_PER_SEC = 320;
/** Host-owned enemy damage ('d' en 1) accepted from the host per second (all its enemies together). */
export const ENEMY_DMG_PER_SEC = 400;
