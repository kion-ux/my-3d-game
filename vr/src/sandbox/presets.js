// Sandbox presets 編成 (design sandbox.md 2.4.4, package SB7). Pure module: no three.js, no DOM (storage is injected),
// so it is unit-tested in node (tests/unit/sandbox-presets.test.mjs).
//
// Storage: localStorage['mf.sbx.presets.v1'] = { v: 1, list: [Preset] } (user presets only; built-ins are code).
// Preset = { id, name, map: 'arena' | 'village' | <layout id> | null, spectate: bool, hold: bool, desc?,
//            items: [Item] (<= 64) }
// Item   = { e: entry id, x, z (m, relative to the anchor), yaw (relative), n: count 1..12, f: 'cluster' | 'line' | 'ring',
//            t: team, ai: 0 | 1, hp, lv, el: elite id | 0, par: {} | null, tier?: 'desktop' (skipped on the Quest tier) }
// The anchor is the arena floor centre (yaw 0) on the arena layout and the player's feet / facing anywhere else, so a
// preset opens in front of the player on any map. Yaw 0 looks toward -Z (the game convention).
//
//   capture(things, anchor, anchorYaw, opts) -> Preset            from live sandbox things (their SPAWN positions)
//   validate(obj, registry, opts) -> Preset | null                drops unknown entries (.skipped), clamps numbers
//   toWorld(item, anchor, anchorYaw, out) -> out { x, z, yaw }     relative -> world
//   toLocal(x, z, yaw, anchor, anchorYaw, out) -> out { x, z, yaw } world -> relative
//   summary(preset, nameOf) -> '盾騎士 ×3（紅組） 対 石兵 ×3（蒼組）'
//   new PresetStore(storage) : list() builtins() user() get(id) save(name, preset) overwrite(id, preset) rename(id, name)
//                              delete(id) registerBuiltin(preset) unregisterBuiltin(id) unregisterNamespace(ns) version

export const PRESET_KEY = 'mf.sbx.presets.v1';
export const PRESET_LIMITS = Object.freeze({ user: 12, items: 64, name: 12, count: 12, coord: 200 });
const TEAMS = ['enemy', 'player', 'red', 'blue'];
const FORMS = ['cluster', 'line', 'ring'];
const HP = [0.25, 0.5, 1, 2, 5];
const ELITES = ['burning', 'freezing', 'shocking', 'armored', 'splitting'];
const ENTRY_RE = /^[a-z0-9_.-]+:[a-z0-9_.:-]+$/;
const PRESET_ID_RE = /^[a-z0-9_.-]+:[a-z0-9_.:-]{1,40}$|^u\d{1,3}$/;
const TEAM_NAMES = { enemy: '敵', player: '味方', red: '紅組', blue: '蒼組' };

const num = (v, lo, hi, d) => { const n = Number(v); return Number.isFinite(n) ? Math.min(hi, Math.max(lo, n)) : d; };
const near = (v, steps, d) => { const n = Number(v); if (!Number.isFinite(n)) return d; let b = steps[0]; for (const s of steps) if (Math.abs(s - n) < Math.abs(b - n)) b = s; return b; };
const round = (v, k = 1000) => Math.round(v * k) / k;
const wrap = (a) => { a = ((a + Math.PI) % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI) - Math.PI; return a; };

/** Relative -> world. out gets x, z, yaw (pass a Vector3 + read out.yaw, or a plain object). */
export function toWorld(item, anchor, anchorYaw, out = {}) {
  const c = Math.cos(anchorYaw), s = Math.sin(anchorYaw);
  out.x = anchor.x + item.x * c + item.z * s;
  out.z = anchor.z - item.x * s + item.z * c;
  out.yaw = wrap((item.yaw || 0) + anchorYaw);
  return out;
}

/** World -> relative to the anchor. */
export function toLocal(x, z, yaw, anchor, anchorYaw, out = {}) {
  const dx = x - anchor.x, dz = z - anchor.z, c = Math.cos(anchorYaw), s = Math.sin(anchorYaw);
  out.x = dx * c - dz * s;
  out.z = dx * s + dz * c;
  out.yaw = wrap((yaw || 0) - anchorYaw);
  return out;
}

/** Clean one item (null when unusable). */
export function cleanItem(it, registry = null) {
  if (!it || typeof it !== 'object' || typeof it.e !== 'string' || !ENTRY_RE.test(it.e) || it.e.length > 48) return null;
  if (registry && !registry.get(it.e)) return null;
  const L = PRESET_LIMITS.coord;
  const out = {
    e: it.e, x: round(num(it.x, -L, L, 0)), z: round(num(it.z, -L, L, 0)), yaw: round(wrap(num(it.yaw, -100, 100, 0)), 10000),
    n: Math.round(num(it.n, 1, PRESET_LIMITS.count, 1)), f: FORMS.includes(it.f) ? it.f : 'cluster',
    t: TEAMS.includes(it.t) ? it.t : 'enemy', ai: it.ai === 0 || it.ai === false ? 0 : 1, hp: near(it.hp ?? 1, HP, 1),
    lv: Math.round(num(it.lv, 1, 10, 1)), el: ELITES.includes(it.el) ? it.el : 0,
    par: it.par && typeof it.par === 'object' && !Array.isArray(it.par) ? cleanPar(it.par) : null,
  };
  if (it.tier === 'desktop') out.tier = 'desktop';
  return out;
}

function cleanPar(p) {
  const out = {};
  let k = 0;
  for (const key of Object.keys(p)) {
    if (k >= 12 || !/^[a-zA-Z0-9_]{1,24}$/.test(key)) continue;
    const v = p[key];
    if (typeof v === 'number' && Number.isFinite(v)) out[key] = v;
    else if (typeof v === 'boolean') out[key] = v;
    else if (typeof v === 'string' && v.length <= 48) out[key] = v;
    else continue;
    k++;
  }
  return out;
}

export function cleanName(name, fallback = '編成') {
  const s = typeof name === 'string' ? name.replace(/[\u0000-\u001f]/g, '').trim() : '';
  return [...(s || fallback)].slice(0, PRESET_LIMITS.name).join('');
}

/**
 * Validate a preset object (from storage, a mod or a file). Returns a clean copy or null. Unknown entries (not in
 * the registry, when one is given) are dropped; their number is in result.skipped.
 */
export function validate(obj, registry = null, opts = {}) {
  if (!obj || typeof obj !== 'object' || !Array.isArray(obj.items)) return null;
  const items = [];
  let skipped = 0;
  for (const it of obj.items.slice(0, PRESET_LIMITS.items)) {
    const c = cleanItem(it, registry);
    if (c) items.push(c); else skipped++;
  }
  skipped += Math.max(0, obj.items.length - PRESET_LIMITS.items);
  if (!items.length && !opts.allowEmpty) return null;
  const id = typeof obj.id === 'string' && PRESET_ID_RE.test(obj.id) ? obj.id : (opts.id || null);
  const out = {
    id, name: cleanName(obj.name), map: typeof obj.map === 'string' && /^[a-z0-9_:.-]{1,24}$/.test(obj.map) ? obj.map : null,
    spectate: !!obj.spectate, hold: obj.hold !== false, items, skipped,
  };
  if (typeof obj.desc === 'string') out.desc = obj.desc.slice(0, 60);
  if (typeof obj.glyph === 'string' && obj.glyph) out.glyph = [...obj.glyph][0];
  if (obj.builtin) out.builtin = true;
  return out;
}

/**
 * Build a preset from live things: [{ entry: { id, ... }, pos: {x, z}, yaw, opts: SpawnOpts, batch }]. One item per
 * placed unit (its spawn position); several things of the same unit (a spawn returning an array) are kept once.
 * opts.alive(thing) filters (default: all).
 */
export function capture(things, anchor, anchorYaw, opts = {}) {
  const items = [], seen = new Set(), tmp = {};
  for (const th of things) {
    if (items.length >= PRESET_LIMITS.items) break;
    if (!th || !th.entry || !th.pos || (opts.alive && !opts.alive(th))) continue;
    if (th.entry.preset || th.entry.cat === 'preset') continue;
    const key = `${th.batch}|${Math.round(th.pos.x * 100)}|${Math.round(th.pos.z * 100)}`;
    if (seen.has(key)) continue;
    seen.add(key);
    toLocal(th.pos.x, th.pos.z, th.yaw || 0, anchor, anchorYaw, tmp);
    const o = th.opts || {};
    const it = cleanItem({ e: th.entry.id, x: tmp.x, z: tmp.z, yaw: tmp.yaw, n: 1, f: 'cluster', t: o.team, ai: o.ai === false ? 0 : 1, hp: o.hp, lv: o.level, el: o.elite || 0, par: o.par && Object.keys(o.par).length ? o.par : null });
    if (it) items.push(it);
  }
  return { id: null, name: cleanName(opts.name), map: opts.map || null, spectate: !!opts.spectate, hold: opts.hold !== false, items, skipped: 0 };
}

/** One-line Japanese summary: units per entry and team, sides joined by 対. */
export function summary(preset, nameOf = (id) => id) {
  if (!preset || !preset.items?.length) return '';
  const byTeam = new Map();
  for (const it of preset.items) {
    const t = it.t || 'enemy';
    if (!byTeam.has(t)) byTeam.set(t, new Map());
    const m = byTeam.get(t), nm = nameOf(it.e) || it.e;
    m.set(nm, (m.get(nm) || 0) + (it.n || 1));
  }
  const sides = [];
  for (const [t, m] of byTeam) {
    const parts = [...m].map(([nm, n]) => (n > 1 ? `${nm} ×${n}` : nm));
    sides.push(`${parts.join('・')}（${TEAM_NAMES[t] || t}）`);
  }
  return sides.join(' 対 ');
}

/** Total units of a preset (optionally for one tier). */
export function unitCount(preset, tier = 'desktop') {
  let n = 0;
  for (const it of preset?.items || []) if (tier === 'desktop' || it.tier !== 'desktop') n += it.n || 1;
  return n;
}

/** Presets that contain neither 'enemy' nor 'player' units watch by default (観戦 auto ON). */
export function wantsSpectate(preset) {
  if (!preset) return false;
  if (preset.spectate) return true;
  const hasRB = preset.items.some((i) => i.t === 'red' || i.t === 'blue');
  return hasRB && !preset.items.some((i) => (i.t === 'enemy' || i.t === 'player') && isActorEntry(i.e));
}
const isActorEntry = (e) => /:(actor|kit|rival)\./.test(e);

const memoryStorage = () => { const m = new Map(); return { getItem: (k) => (m.has(k) ? m.get(k) : null), setItem: (k, v) => m.set(k, String(v)), removeItem: (k) => m.delete(k) }; };

export class PresetStore {
  /** storage: { getItem, setItem } (localStorage); null = memory only. registry: for validation (optional). */
  constructor(storage = null, registry = null) {
    this.storage = storage || memoryStorage();
    this.registry = registry;
    this._builtins = new Map();
    this._user = [];
    this.version = 0;
    this.errors = [];
    this._load();
  }

  _load() {
    let raw = null;
    try { raw = JSON.parse(this.storage.getItem(PRESET_KEY) || 'null'); } catch (e) { raw = null; }
    this._user = [];
    if (raw && raw.v === 1 && Array.isArray(raw.list)) {
      for (const p of raw.list.slice(0, PRESET_LIMITS.user)) {
        // user presets are kept even when an entry is unknown right now (a mod may be disabled): validate without registry
        const v = validate(p, null, { allowEmpty: true });
        if (v && typeof v.id === 'string' && /^u\d{1,3}$/.test(v.id)) { delete v.skipped; this._user.push(v); }
      }
    }
    this.version++;
  }

  _persist() {
    const list = this._user.map((p) => ({ id: p.id, name: p.name, map: p.map, spectate: p.spectate, hold: p.hold, items: p.items }));
    try { this.storage.setItem(PRESET_KEY, JSON.stringify({ v: 1, list })); return true; } catch (e) { this.errors.push(`save: ${e.message}`); return false; }
  }

  reload() { this._load(); }
  builtins() { return [...this._builtins.values()]; }
  user() { return this._user.slice(); }
  list() { return [...this.builtins(), ...this.user()]; }
  get(id) { return this._builtins.get(id) || this._user.find((p) => p.id === id) || null; }
  isBuiltin(id) { return this._builtins.has(id); }
  get full() { return this._user.length >= PRESET_LIMITS.user; }

  /** The next free default name 「編成1」..「編成12」. */
  nextName() {
    for (let i = 1; i <= PRESET_LIMITS.user; i++) { const n = `編成${i}`; if (!this._user.some((p) => p.name === n)) return n; }
    return `編成${this._user.length + 1}`;
  }

  /** Save a new user preset. Returns the stored preset or null (full / empty / invalid). */
  save(name, preset) {
    if (this.full) return null;
    const v = validate(preset, null);
    if (!v) return null;
    let k = 1;
    while (this._user.some((p) => p.id === `u${k}`)) k++;
    v.id = `u${k}`; v.name = cleanName(name, this.nextName()); delete v.skipped; delete v.builtin;
    this._user.push(v);
    this.version++;
    this._persist();
    return v;
  }

  /** Replace the content of a user preset (name kept). */
  overwrite(id, preset) {
    const i = this._user.findIndex((p) => p.id === id);
    const v = validate(preset, null);
    if (i < 0 || !v) return null;
    v.id = id; v.name = this._user[i].name; delete v.skipped; delete v.builtin;
    this._user[i] = v;
    this.version++;
    this._persist();
    return v;
  }

  rename(id, name) {
    const p = this._user.find((x) => x.id === id);
    if (!p) return false;
    p.name = cleanName(name, p.name);
    this.version++;
    this._persist();
    return true;
  }

  delete(id) {
    const i = this._user.findIndex((p) => p.id === id);
    if (i < 0) return false;
    this._user.splice(i, 1);
    this.version++;
    this._persist();
    return true;
  }

  /**
   * A read-only preset shipped by the core or a mod. id '<ns>:preset.<name>'. Entries unknown now are kept (they are
   * checked again at load time) so registration order between mods does not matter. Returns the preset or null.
   */
  registerBuiltin(preset) {
    if (!preset || typeof preset.id !== 'string' || !/^[a-z0-9_.-]+:[a-z0-9_.:-]{1,40}$/.test(preset.id)) {
      this.errors.push(`preset ${preset && preset.id}: id must be '<ns>:preset.<name>'`);
      return null;
    }
    const v = validate(preset, null);
    if (!v) { this.errors.push(`preset ${preset.id}: items missing or invalid`); return null; }
    v.builtin = true; delete v.skipped;
    v.ns = preset.id.slice(0, preset.id.indexOf(':'));
    this._builtins.set(v.id, v);
    this.version++;
    return v;
  }

  unregisterBuiltin(id) { const ok = this._builtins.delete(id); if (ok) this.version++; return ok; }

  unregisterNamespace(ns) {
    let n = 0;
    for (const [id, p] of [...this._builtins]) if (p.ns === ns) { this._builtins.delete(id); n++; }
    if (n) this.version++;
    return n;
  }
}
