// SpawnRegistry: everything the sandbox can place (design sandbox.md 2.2.2). Pure module (no three.js, no DOM):
// entries are data + plain functions, so it is unit-tested in node (tests/unit/sandbox-registry.test.mjs).
//
// SpawnEntry {
//   id        '<ns>:<name>', [a-z0-9_.:-]{3,40}, ns = 'core' or a mod id
//   cat       category id ('enemy' | 'fighter' | 'object' | 'weapon' | 'target' | 'preset' | registered by mods)
//   sub       sub-tab id inside the category (optional)
//   name      Japanese name (<= 12 full-width chars)      glyph  one character for the card      desc  (optional)
//   footprint { shape: 'disc' | 'box', r?, sx?, sz?, h }   ghost size in metres
//   cost      { actors?, fighters?, bosses?, pieces?, hulls?, pickups?, targets? } per unit (optional)
//   place     { snap: 'ground' | 'surface' | 'air', maxSlope?, water?, maxCount?, face: 'player' | 'away' | 'free',
//               front: '-z' (actors: yaw 0 looks along -Z) | '+z' (blueprints), height?, pad?: 'building' | 'nature' }
//   params    [{ key, label, type: 'segment' | 'int' | 'toggle' | 'pick', options?, min?, max?, step?, def, source? }]
//   uses      ['count', 'team', 'ai', 'hp', 'level', 'elite', 'scale', 'respawn', 'formation'] common options that apply
//   spawn(ctx, pos, yaw, opts) -> ref | ref[] | null       (synchronous; ctx = { game, sandbox, team, batch, say })
//   remove?(ctx, ref)          available?(game) -> bool    net?: 'actor' | 'pieces' | 'local'
//   source    'actor' | 'blueprint' | 'arsenal' | 'rival' | 'custom' (set by the automatic mirrors)
//   override  true: replace an existing entry with the same id instead of throwing
// }
// SpawnOpts { count 1..12, team, ai, hp, level 1..10, elite (string | false), scale, formation, respawn, par {} }

import { SBX } from './tune.js';

const ID_RE = /^[a-z0-9_.-]+:[a-z0-9_.:-]+$/;
const MAX_CATS = 8, MAX_SUBS = 16;   // the weapon category alone has 15 core subs (12 weapon kinds + item / tool / spell)
const USES = ['count', 'team', 'ai', 'hp', 'level', 'elite', 'scale', 'respawn', 'formation'];
const ELITES = ['burning', 'freezing', 'shocking', 'armored', 'splitting'];
const EMPTY = Object.freeze([]);

const clampNum = (v, lo, hi, d) => { const n = Number(v); return Number.isFinite(n) ? Math.min(hi, Math.max(lo, n)) : d; };
/** Nearest allowed step value (keeps the menu segments 1:1 with the options). */
const nearest = (v, steps, d) => {
  const n = Number(v);
  if (!Number.isFinite(n)) return d;
  let best = steps[0], bd = Infinity;
  for (const s of steps) { const e = Math.abs(s - n); if (e < bd) { bd = e; best = s; } }
  return best;
};

export class SpawnRegistry {
  constructor() {
    this.entries = new Map();
    this.version = 0;
    this._cats = new Map();          // id -> { id, name, glyph, order, subs: Map }
    this._lists = new Map();         // cache key -> SpawnEntry[] (valid for _listVer)
    this._listVer = -1;
    this._catList = null; this._catVer = -1;
    this.errors = [];                // validation messages of rejected entries (mods read this)
  }

  // ------------------------------------------------------------------ categories
  /** Add (or rename) a category. At most 8. Returns the category or null. */
  registerCategory(c) {
    if (!c || typeof c.id !== 'string' || !c.id) return this._reject('category: id missing');
    let cat = this._cats.get(c.id);
    if (!cat) {
      if (this._cats.size >= MAX_CATS) return this._reject(`category ${c.id}: at most ${MAX_CATS} categories`);
      cat = { id: c.id, name: c.id, glyph: '', order: this._cats.size * 10, subs: new Map() };
      this._cats.set(c.id, cat);
    }
    const before = `${cat.name}|${cat.glyph}|${cat.order}|${cat.ns}`;
    if (typeof c.name === 'string') cat.name = c.name;
    if (typeof c.glyph === 'string') cat.glyph = c.glyph;
    if (Number.isFinite(c.order)) cat.order = c.order;
    if (c.ns) cat.ns = c.ns;
    if (`${cat.name}|${cat.glyph}|${cat.order}|${cat.ns}` !== before || cat.subs.size === 0) this.version++;
    return cat;
  }

  /** Add (or rename) a sub-tab of a category. At most 8 per category. */
  registerSub(catId, s) {
    const cat = this._cats.get(catId);
    if (!cat) return this._reject(`sub ${s?.id}: unknown category ${catId}`);
    if (!s || typeof s.id !== 'string' || !s.id) return this._reject(`sub of ${catId}: id missing`);
    let sub = cat.subs.get(s.id);
    if (!sub) {
      if (cat.subs.size >= MAX_SUBS) return this._reject(`sub ${s.id}: at most ${MAX_SUBS} subs in ${catId}`);
      sub = { id: s.id, name: s.id, order: cat.subs.size * 10 };
      cat.subs.set(s.id, sub);
    }
    const before = `${sub.name}|${sub.order}|${sub.ns}`;
    if (typeof s.name === 'string') sub.name = s.name;
    if (Number.isFinite(s.order)) sub.order = s.order;
    if (s.ns) sub.ns = s.ns;
    if (`${sub.name}|${sub.order}|${sub.ns}` !== before) this.version++;
    return sub;
  }

  /** [{ id, name, glyph, order, subs: [{ id, name, order }] }] sorted by order (cached per version). */
  categories() {
    if (this._catList && this._catVer === this.version) return this._catList;
    const out = [];
    for (const c of this._cats.values()) {
      const subs = [...c.subs.values()].sort((a, b) => a.order - b.order).map((s) => ({ id: s.id, name: s.name, order: s.order }));
      out.push({ id: c.id, name: c.name, glyph: c.glyph, order: c.order, subs });
    }
    out.sort((a, b) => a.order - b.order);
    this._catList = out; this._catVer = this.version;
    return out;
  }

  // ------------------------------------------------------------------ entries
  /** Validate and add an entry (frozen copy). Throws on an invalid entry or a duplicate id (unless entry.override). */
  register(entry) {
    const err = this.validate(entry);
    if (err) { this.errors.push(err); throw new Error(`[sandbox] ${err}`); }
    if (this.entries.has(entry.id) && entry.override !== true) {
      const msg = `entry ${entry.id}: duplicate id`;
      this.errors.push(msg);
      throw new Error(`[sandbox] ${msg}`);
    }
    const e = Object.assign({}, entry);
    e.ns = entry.id.slice(0, entry.id.indexOf(':'));
    e.footprint = Object.freeze(Object.assign({ shape: 'disc', r: 0.5, h: 1.8 }, entry.footprint));
    e.cost = Object.freeze(Object.assign({}, entry.cost));
    e.place = Object.freeze(Object.assign({ snap: 'ground', face: 'player', front: '-z' }, entry.place));
    e.uses = Object.freeze((entry.uses || ['count']).filter((u) => USES.includes(u)));
    e.params = Object.freeze(Array.isArray(entry.params) ? entry.params.slice() : []);
    e.source = entry.source || 'custom';
    delete e.override;
    Object.freeze(e);
    this.entries.set(e.id, e);
    this.version++;
    return e;
  }

  /** Register without throwing: returns the entry or null (the message is kept in errors / console). */
  tryRegister(entry) {
    try { return this.register(entry); } catch (e) { if (typeof console !== 'undefined') console.error(e.message); return null; }
  }

  /** null when the entry is acceptable, else a message naming the field. */
  validate(e) {
    if (!e || typeof e !== 'object') return 'entry: not an object';
    if (typeof e.id !== 'string' || e.id.length < 3 || e.id.length > 40 || !ID_RE.test(e.id)) return `entry ${e.id}: id must be '<ns>:<name>' of [a-z0-9_.:-], 3-40 chars`;
    if (typeof e.cat !== 'string' || !this._cats.has(e.cat)) return `entry ${e.id}: unknown cat '${e.cat}'`;
    if (e.sub !== undefined && e.sub !== null && !this._cats.get(e.cat).subs.has(e.sub)) return `entry ${e.id}: unknown sub '${e.sub}' in ${e.cat}`;
    if (typeof e.name !== 'string' || !e.name) return `entry ${e.id}: name missing`;
    if (typeof e.spawn !== 'function') return `entry ${e.id}: spawn must be a function`;
    if (e.remove !== undefined && typeof e.remove !== 'function') return `entry ${e.id}: remove must be a function`;
    if (e.available !== undefined && typeof e.available !== 'function') return `entry ${e.id}: available must be a function`;
    const f = e.footprint;
    if (f !== undefined) {
      if (typeof f !== 'object' || !f) return `entry ${e.id}: footprint must be an object`;
      if (f.shape !== undefined && f.shape !== 'disc' && f.shape !== 'box') return `entry ${e.id}: footprint.shape must be 'disc' or 'box'`;
      for (const k of ['r', 'sx', 'sz', 'h']) if (f[k] !== undefined && !(Number(f[k]) > 0 && Number(f[k]) < 100)) return `entry ${e.id}: footprint.${k} out of range`;
    }
    if (e.uses !== undefined && !Array.isArray(e.uses)) return `entry ${e.id}: uses must be an array`;
    if (e.params !== undefined && !Array.isArray(e.params)) return `entry ${e.id}: params must be an array`;
    return null;
  }

  unregister(id) {
    const ok = this.entries.delete(id);
    if (ok) this.version++;
    return ok;
  }

  /** Remove every entry (and category / sub) of a namespace (mod disabled). Returns the number of entries removed. */
  unregisterNamespace(ns) {
    let n = 0;
    const pre = `${ns}:`;
    for (const id of [...this.entries.keys()]) if (id.startsWith(pre)) { this.entries.delete(id); n++; }
    for (const [cid, c] of [...this._cats]) {
      if (c.ns === ns) { this._cats.delete(cid); continue; }
      for (const [sid, s] of [...c.subs]) if (s.ns === ns) c.subs.delete(sid);
    }
    this.version++;
    return n;
  }

  get(id) { return this.entries.get(id) || null; }

  /** Entries of a category (optionally one sub), in registration order. Cached until the next change. */
  list(cat, sub = null) {
    if (this._listVer !== this.version) { this._lists.clear(); this._listVer = this.version; }
    const key = `${cat}|${sub ?? ''}`;
    let out = this._lists.get(key);
    if (out) return out;
    out = [];
    for (const e of this.entries.values()) if (e.cat === cat && (sub === null || sub === undefined || e.sub === sub)) out.push(e);
    this._lists.set(key, out.length ? out : EMPTY);
    return out.length ? out : EMPTY;
  }

  /** Entries visible in the book for this game (entry.available). */
  visible(cat, sub, game) {
    const all = this.list(cat, sub);
    let hidden = false;
    for (const e of all) if (e.available && !safeAvail(e, game)) { hidden = true; break; }
    return hidden ? all.filter((e) => !e.available || safeAvail(e, game)) : all;
  }

  /** Clamped copy of the common options for an entry (unknown keys dropped). */
  cleanOpts(entry, opts = {}) {
    const o = opts || {}, uses = entry?.uses || EMPTY, place = entry?.place || {};
    const maxCount = Math.min(SBX.maxCount, place.maxCount || SBX.maxCount);
    const out = {
      count: uses.includes('count') ? Math.round(clampNum(o.count, 1, maxCount, 1)) : 1,
      team: SBX.teams.includes(o.team) ? o.team : (entry?.defTeam || 'enemy'),
      ai: o.ai !== false && o.ai !== 0,
      hp: nearest(o.hp ?? 1, SBX.hpSteps, 1),
      level: Math.round(clampNum(o.level, 1, SBX.maxLevel, 1)),
      elite: uses.includes('elite') && ELITES.includes(o.elite) ? o.elite : false,
      scale: nearest(o.scale ?? 1, SBX.scaleSteps, 1),
      formation: SBX.formations.includes(o.formation) ? o.formation : 'cluster',
      respawn: !!o.respawn,
      par: {},
    };
    if (!uses.includes('team') && !SBX.teams.includes(o.team)) out.team = entry?.defTeam || 'enemy';
    const par = o.par && typeof o.par === 'object' ? o.par : {};
    for (const p of entry?.params || EMPTY) {
      let v = par[p.key];
      if (p.type === 'int') v = Math.round(clampNum(v, p.min ?? 0, p.max ?? 99, p.def));
      else if (p.type === 'toggle') v = v === undefined ? !!p.def : !!v;
      else if (p.type === 'segment') v = Array.isArray(p.options) && p.options.some((x) => (x && x.id !== undefined ? x.id : x) === v) ? v : p.def;
      else if (v === undefined || v === null) v = p.def;
      out.par[p.key] = v;
    }
    return out;
  }

  // ------------------------------------------------------------------ automatic mirrors
  /**
   * Mirror the game's tables into the registry (idempotent; stale mirrored entries are dropped). `mirrors` is a
   * function (registry, game, src) -> Set of mirrored ids (src/sandbox/content/core.js mirrorAll) so this module
   * stays free of game imports.
   */
  syncFromGame(game, mirrors, src = {}) {
    if (typeof mirrors !== 'function') return 0;
    const before = this.version;
    const seen = mirrors(this, game, src) || new Set();
    for (const [id, e] of [...this.entries]) {
      if (e.source !== 'custom' && e.source !== undefined && e.mirror === true && !seen.has(id)) { this.entries.delete(id); this.version++; }
    }
    return this.version - before;
  }

  _reject(msg) { this.errors.push(msg); if (typeof console !== 'undefined') console.error(`[sandbox] ${msg}`); return null; }
}

function safeAvail(e, game) { try { return e.available(game) !== false; } catch (err) { return false; } }
