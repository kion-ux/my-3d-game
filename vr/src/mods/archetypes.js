// Data-mod archetypes (design mods.md 2.3, package MD1). A DATA mod is JSON only: its spells / weapons / items are
// built from whitelisted archetypes with clamped parameters and a model made of whitelisted ModelBuilder primitives;
// spawns / presets / waves / texts are checked and namespaced. No callbacks ever come from data.
//
// Pure module (no three.js, no DOM): the game parts are injected, so node tests run it with the real ModelBuilder.
//
//   normalizeData(data, modId) -> { data: { spells, weapons, items, spawns, presets, waves, texts }, errors: [ja] }
//     every entry: numbers clamped to their range (NaN / wrong type -> default), unknown keys dropped, enums checked,
//     strings cleaned; an entry with a hard error (bad name, category, archetype, model op) is dropped with an error
//     naming it. ids: arsenal '<mod>:<name>' (<= 41 chars), spawn '<mod>:<name>'.
//   normalizeModel(list) -> { ops, error }   ops = [[op, ...args]] in positional form (frame children nested)
//   runModel(builder, ops)                   executes the ops on a ModelBuilder (arsenal/lib/models.js)
//   buildDefs(norm, deps) -> { defs: [arsenal def], errors }
//     deps = { lib (arsenal/lib/index.js namespace: melee bow gun thrown shield potion bomb scroll rune charm channel
//              ModelBuilder makeModel heal arsenalOf AIM_HOLD AIM_DESKTOP_PITCH ...), kit (magic/kit.js) }
//     defs are complete arsenal defs (meta + hooks + model) with def.mod = modId, def.source = 'mod:<id>';
//     a model above MAX_VERTS is rejected with 「モデルが大きすぎます」 (built once here, then cached by Spells).
//   spawnEntry(spec, registry) -> SpawnEntry for the sandbox registry (delegates to the mirrored core entry)
import { MOD_ERRORS as E } from '../ui/strings.js';
import { cleanText, isPlainObject, COLOR_RE } from './manifest.js';

export const MAX_OPS = 64;
export const MAX_VERTS = 6000;
export const MAX_DEPTH = 4;
export const CAPS = Object.freeze({ spells: 24, weapons: 24, items: 24, spawns: 24, presets: 12, waves: 8, texts: 200 });
export const NAME_RE = /^[a-z0-9_]{1,28}$/;

/** Categories a data mod may use per kind (D7: existing categories only; 'morph' / 'summon' / tools: script mods). */
export const KIND_CATEGORIES = Object.freeze({
  spell: ['fire', 'frost', 'storm', 'wind', 'earth', 'void', 'light', 'rift', 'water', 'nature', 'arcane', 'time', 'sound', 'metal', 'shadow'],
  weapon: ['blade', 'axe', 'dagger', 'blunt', 'polearm', 'chain', 'fist', 'bow', 'wand', 'throwing', 'shield', 'gun'],
  item: ['potion', 'bomb', 'scroll', 'rune', 'charm'],
});
export const DMG_TYPES = ['magic', 'cut', 'impact', 'fire', 'cold', 'shock', 'blast'];
export const STYLES = ['orb', 'shard', 'arrow', 'bolt', 'disc', 'rock'];
export const STATUS = ['burn', 'freeze', 'shock'];
export const SPAWN_CATS = ['enemy', 'fighter', 'object', 'weapon', 'target'];
export const TEAMS = ['red', 'blue', 'enemy', 'ally', 'none'];
export const ELITES = ['burning', 'freezing', 'shocking', 'armored', 'splitting'];

// ------------------------------------------------------------------------------------------- clamping primitives
const has = (o, k) => Object.prototype.hasOwnProperty.call(o, k);
const num = (lo, hi, d, int = false) => ({ t: 'n', lo, hi, d, int });
const en = (list, d) => ({ t: 'e', list, d });
const col = (d) => ({ t: 'c', d });
const bool = (d) => ({ t: 'b', d });
/** Clamp one value to its spec (wrong type / NaN / Infinity -> default). */
export function clampVal(v, s) {
  switch (s.t) {
    case 'n': {
      const n = typeof v === 'number' ? v : typeof v === 'string' && v.length < 32 ? Number(v) : NaN;
      if (!Number.isFinite(n)) return s.d;
      const c = Math.min(s.hi, Math.max(s.lo, n));
      return s.int ? Math.round(c) : c;
    }
    case 'e': return s.list.includes(v) ? v : s.d;
    case 'c': return typeof v === 'string' && COLOR_RE.test(v) ? v.toLowerCase() : s.d;
    case 'b': return typeof v === 'boolean' ? v : s.d;
    default: return s.d;
  }
}
/** Clamp an object against a spec table; unknown keys are dropped, nested specs ({ spec: {...} }) recurse. */
export function clampParams(src, spec) {
  const out = {};
  const o = isPlainObject(src) ? src : {};
  for (const k of Object.keys(spec)) {
    const s = spec[k];
    if (s.t === 'o') {                       // optional sub-object: absent / false -> null, true / object -> clamped
      const v = has(o, k) ? o[k] : undefined;
      out[k] = v === true || isPlainObject(v) ? clampParams(v === true ? {} : v, s.spec) : null;
    } else out[k] = clampVal(has(o, k) ? o[k] : undefined, s);
  }
  return out;
}
const sub = (spec) => ({ t: 'o', spec });

// ------------------------------------------------------------------------------------------- archetype tables
export const ARCHETYPES = Object.freeze({
  spell: {
    bolt: { damage: num(0, 80, 15), speed: num(4, 60, 24), radius: num(0.05, 2, 0.15), explode: num(0, 6, 0), dmgType: en(DMG_TYPES, 'magic'),
      charge: num(0, 2, 0), count: num(1, 5, 1, true), spread: num(0, 15, 0), homing: num(0, 1, 0), gravity: num(0, 2, 0), style: en(STYLES, 'orb'), color: col(null) },
    beam: { damage: num(0, 60, 20), range: num(2, 40, 25), chain: num(0, 4, 0, true), width: num(0.01, 0.3, 0.05), dmgType: en(DMG_TYPES, 'shock'), color: col(null) },
    cone: { damage: num(0, 40, 8), range: num(1, 12, 6), angle: num(10, 90, 30), status: en(STATUS, null), impulse: num(0, 10, 0), dmgType: en(DMG_TYPES, 'magic'), color: col(null) },
    area: { damage: num(0, 80, 25), radius: num(0.5, 8, 3), delay: num(0, 3, 0.6), lift: num(0, 12, 6), range: num(4, 40, 25), crater: num(0, 1.5, 0), fire: num(0, 1, 0), dmgType: en(DMG_TYPES, 'magic'), color: col(null) },
    chain: { damage: num(0, 50, 18), count: num(1, 8, 3, true), radius: num(2, 12, 7), range: num(4, 40, 25), color: col(null) },
  },
  weapon: {
    melee: { base: num(0, 0.5, 0.1), reach: num(0.2, 2.2, 0.9), radius: num(0.02, 0.25, 0.07), damage: num(1, 60, 15), dmgType: en(DMG_TYPES, 'cut'),
      minSpeed: num(1, 8, 3), perTarget: num(0.1, 2, 0.4), shove: num(0, 10, 2), pieceDv: num(0, 15, 6),
      cut: sub({ radius: num(0.2, 4, 2), pushApart: num(0, 4, 1.5) }), slam: sub({ radius: num(0.1, 1.5, 0.25) }),
      thrust: sub({ damageMul: num(1, 2.5, 1.3) }), twoHand: bool(false) },
    bow: { damage: num(2, 80, 25), speed: num(20, 90, 70), drawTime: num(0.3, 3, 1), gravity: num(0, 1.5, 0.6), color: col(null) },
    gun: { damage: num(1, 60, 12), speed: num(10, 120, 90), spread: num(0, 10, 0), ammo: num(0, 60, 0, true), reload: num(0.3, 5, 1.2),
      auto: num(0, 15, 0), radius: num(0.02, 0.3, 0.06), explode: num(0, 3, 0), gravity: num(0, 1, 0), dmgType: en(DMG_TYPES, 'magic'), style: en(STYLES, 'bolt'), color: col(null) },
    thrown: { damage: num(1, 60, 15), base: num(3, 20, 10), maxSpeed: num(5, 50, 40), radius: num(0.03, 0.4, 0.1), gravity: num(0, 2, 0.4),
      returning: bool(false), spin: num(0, 40, 18), dmgType: en(DMG_TYPES, 'cut'), style: en(STYLES, 'disc'), color: col(null) },
    shield: { radius: num(0.15, 0.8, 0.32), parrySpeed: num(0.5, 5, 1.5), reflectSpeed: num(0.5, 3, 1.5), reflectPower: num(0.5, 3, 1.5), charges: num(0, 10, 3, true) },
  },
  item: {
    potion: { heal: num(0, 100, 30), duration: num(0, 30, 0), regen: num(0, 20, 0), manaRegen: num(0, 20, 0), speedScale: num(0.5, 1.8, 1), color: col(null) },
    bomb: { damage: num(0, 120, 40), radius: num(0.5, 8, 3), force: num(0, 20, 8), fire: num(0, 1, 0), cold: num(0, 1, 0), crater: num(0, 2, 0.5), color: col(null) },
    scroll: { damage: num(0, 80, 30), radius: num(0.5, 8, 3), lift: num(0, 12, 6), range: num(4, 40, 30), fire: num(0, 1, 0), crater: num(0, 1.5, 0), color: col(null) },
    rune: { damage: num(0, 80, 30), radius: num(0.5, 3, 1.1), blast: num(0.5, 6, 2.5), life: num(5, 180, 90), max: num(1, 5, 3, true), rearm: num(0.3, 10, 1.2), color: col(null) },
    charm: { speedScale: num(0.5, 1.6, 1), jumpScale: num(0.5, 2, 1), damageScale: num(0.3, 1, 1), regen: num(0, 5, 0), manaRegen: num(0, 10, 0), color: col(null) },
  },
});
const META = { cost: num(0, 100, 10), cooldown: num(0, 30, 0.5), rarity: num(1, 5, 1, true) };
const KIND_COLOR = { spell: '#9fd0ff', weapon: '#d0d8e0', item: '#e0c27a' };

// ------------------------------------------------------------------------------------------- model primitives
const L = num(0.001, 2.5, 0.1), R = num(0, 0.5, 0.02), SIDES = num(3, 32, 12, true);
const V3 = { t: 'v', lim: 3, d: null }, ROT = { t: 'v', lim: 7, d: null }, SCALE = { t: 's', d: 1 };
const opt = (spec) => ({ t: 'opt', spec });
/** Whitelisted ModelBuilder ops: positional argument specs (names = the object form keys). */
export const MODEL_OPS = Object.freeze({
  paint: [['c', col('#999999')], ['glow', num(0, 2, 0)], ['shine', num(0, 1, 0.3)]],
  color: [['c', col('#999999')]],
  glow: [['g', num(0, 2, 0)]],
  shine: [['s', num(0, 1, 0.3)]],
  box: [['w', L], ['h', L], ['d', L], ['at', V3], ['rot', ROT]],
  rbox: [['w', L], ['h', L], ['d', L], ['round', num(0, 1, 0.4)], ['at', V3], ['rot', ROT]],
  cyl: [['rTop', R], ['rBottom', R], ['len', L], ['at', V3], ['rot', ROT], ['sides', SIDES], ['open', bool(false)]],
  rod: [['a', { t: 'v', lim: 3, d: [0, 0, 0] }], ['b', { t: 'v', lim: 3, d: [0, 0, -0.1] }], ['r0', R], ['r1', R], ['sides', num(3, 32, 10, true)]],
  cone: [['r', R], ['len', L], ['at', V3], ['rot', ROT], ['sides', SIDES]],
  sphere: [['r', R], ['at', V3], ['scale', SCALE], ['ws', num(3, 32, 12, true)], ['hs', num(2, 24, 8, true)]],
  torus: [['R', num(0.001, 1, 0.05)], ['r', R], ['at', V3], ['rot', ROT], ['arc', num(0.01, Math.PI * 2, Math.PI * 2)], ['seg', num(3, 48, 24, true)], ['sides', num(3, 16, 8, true)]],
  oct: [['r', R], ['at', V3], ['rot', ROT], ['scale', SCALE]],
  grip: [['o', opt({ length: num(0.05, 0.6, 0.24), r: num(0.005, 0.05, 0.017), z: num(-0.3, 0.3, 0), wrap: col(null), bands: num(0, 16, 7, true), pommel: num(0, 0.06, 0) })]],
  blade: [['o', opt({ length: num(0.05, 2, 0.8), width: num(0.005, 0.2, 0.032), thick: num(0.001, 0.04, 0.007), start: num(-0.2, 0.3, -0.02), curve: num(-0.3, 0.3, 0),
    tip: num(0, 0.4, 0.08), edge: col(null), edgeGlow: num(0, 2, 0.6), edgeFrac: num(0, 0.5, 0.22), double: bool(false), segs: num(2, 24, 14, true) })]],
  bow: [['o', opt({ height: num(0.3, 2, 1.5), depth: num(0, 0.4, 0.12), r: num(0.005, 0.05, 0.017), tipR: num(0.002, 0.03, 0.008), tipColor: col(null), segs: num(3, 12, 7, true) })]],
  flask: [['o', opt({ r: num(0.01, 0.1, 0.045), neck: num(0.005, 0.04, 0.0135), liquid: col('#7fe08a'), liquidGlow: num(0, 2, 0.5), glass: col('#d8f0ff'), cork: col('#8a6a44') })]],
  scroll: [['o', opt({ w: num(0.05, 0.4, 0.2), r: num(0.005, 0.05, 0.022), sheet: num(0.02, 0.3, 0.12), paper: col('#efe2c0'), knob: col('#8a5a2a'), ink: col(null) })]],
  tablet: [['o', opt({ w: num(0.01, 0.3, 0.09), h: num(0.01, 0.3, 0.12), d: num(0.005, 0.1, 0.03), rune: col('#7df0c2'), at: { t: 'v', lim: 0.5, d: [0, 0.02, -0.06] } })]],
  orbStem: [['o', opt({ r: num(0.005, 0.04, 0.0125), color: col(null), knob: col(null) })]],
  shieldMount: [['o', opt({ face: num(-0.3, 0, -0.1), r: num(0.005, 0.04, 0.015), color: col(null) })]],
  frame: [['at', V3], ['rot', ROT], ['scale', num(0.05, 10, 1)]],        // + children (nested op list)
  gripFrame: [],                                                         // + children
});
function vec(v, lim, d) {
  if (!Array.isArray(v) || v.length !== 3) return d;
  const out = [0, 0, 0];
  for (let i = 0; i < 3; i++) { const n = typeof v[i] === 'number' && Number.isFinite(v[i]) ? v[i] : 0; out[i] = Math.min(lim, Math.max(-lim, n)); }
  return out;
}
function argOf(v, s) {
  if (s.t === 'v') return vec(v, s.lim, s.d);
  if (s.t === 's') {
    if (typeof v === 'number' && Number.isFinite(v)) return Math.min(10, Math.max(0.05, v));
    if (Array.isArray(v)) return vec(v, 10, null)?.map((x) => Math.max(0.05, Math.abs(x))) ?? 1;
    return 1;
  }
  if (s.t === 'opt') {
    const o = clampParams(v, s.spec), out = {};
    for (const k of Object.keys(o)) if (o[k] !== null) out[k] = o[k];     // null = keep the builder default
    return out;
  }
  return clampVal(v, s);
}
/** Normalize a model primitive list (array of { op, ...named } or [op, ...positional]). */
export function normalizeModel(list) {
  const ctx = { count: 0, error: null };
  const ops = normOps(list, 0, ctx);
  return ctx.error ? { ops: null, error: ctx.error } : { ops, error: null };
}
function normOps(list, depth, ctx) {
  if (!Array.isArray(list)) { ctx.error = E.modelOp('?'); return null; }
  const out = [];
  for (const raw of list) {
    if (ctx.error) return null;
    if (++ctx.count > MAX_OPS) { ctx.error = E.modelOps; return null; }
    let name, named = null, pos = null;
    if (Array.isArray(raw)) { name = raw[0]; pos = raw.slice(1, 9); } else if (isPlainObject(raw)) { name = raw.op; named = raw; }
    if (typeof name !== 'string' || !has(MODEL_OPS, name)) { ctx.error = E.modelOp(cleanText(String(name ?? '?'), 20) || '?'); return null; }
    const sig = MODEL_OPS[name], args = [name];
    for (let i = 0; i < sig.length; i++) {
      const [key, s] = sig[i];
      const v = named ? (has(named, key) ? named[key] : (s.t === 'opt' ? named : undefined)) : pos[i];
      args.push(argOf(v, s));
    }
    if (name === 'frame' || name === 'gripFrame') {
      if (depth >= MAX_DEPTH) { ctx.error = E.modelOps; return null; }
      const kids = named ? named.children : pos[sig.length];
      args.push(normOps(Array.isArray(kids) ? kids : [], depth + 1, ctx));
    }
    out.push(args);
  }
  return out;
}
/** Execute normalized ops on a ModelBuilder. */
export function runModel(b, ops) {
  for (const a of ops) {
    const op = a[0];
    if (op === 'frame') b.frame(a[1], a[2], (bb) => runModel(bb, a[4]), a[3]);
    else if (op === 'gripFrame') b.gripFrame((bb) => runModel(bb, a[1]));
    else b[op](...a.slice(1));
  }
  return b;
}
/** Default model per archetype (when the entry has none). */
export function defaultModel(arch, color) {
  const c = color || '#c8d0d8';
  switch (arch) {
    case 'melee': return [['paint', '#3a3a44', 0, 0.3], ['grip', { length: 0.24 }], ['paint', c, 0, 0.9], ['blade', { length: 0.8 }]];
    case 'bow': return [['paint', '#7a5a3a', 0, 0.3], ['bow', { tipColor: c }]];
    case 'gun': return [['gripFrame', [['paint', '#3a3a44', 0, 0.4], ['box', 0.03, 0.11, 0.035, [0, 0, 0], null]]], ['paint', c, 0.3, 0.6], ['cyl', 0.016, 0.02, 0.22, [0, 0.03, -0.12], [Math.PI / 2, 0, 0]]];
    case 'thrown': return [['paint', c, 0.2, 0.8], ['torus', 0.08, 0.012, [0, 0, -0.06], [Math.PI / 2, 0, 0]]];
    case 'shield': return [['shieldMount', {}], ['paint', c, 0, 0.5], ['cyl', 0.3, 0.3, 0.025, [0, 0, -0.112], [Math.PI / 2, 0, 0], 24]];
    case 'potion': return [['flask', { liquid: c }]];
    case 'bomb': return [['paint', '#2a2a30', 0, 0.5], ['sphere', 0.04, [0, 0, 0]], ['orbStem', {}]];
    case 'scroll': return [['scroll', { ink: c }]];
    case 'rune': return [['tablet', { rune: c }]];
    case 'charm': return [['paint', c, 0.6, 0.8], ['oct', 0.03, [0, 0, -0.05]], ['paint', '#d8b060', 0, 0.9], ['torus', 0.02, 0.004, [0, 0, -0.02]]];
    default: return [];
  }
}

// ------------------------------------------------------------------------------------------- normalizeData
const ARSENAL_GROUPS = [['spells', 'spell'], ['weapons', 'weapon'], ['items', 'item']];
/** Check, clamp and namespace a data section. Never throws. */
export function normalizeData(data, modId) {
  const errors = [];
  const out = { spells: [], weapons: [], items: [], spawns: [], presets: [], waves: [], texts: {} };
  if (!isPlainObject(data)) return { data: out, errors: data == null ? [] : [E.dataType] };
  const names = new Set();
  const err = (what, name, msg) => errors.push(E.entry(what, cleanText(String(name ?? '?'), 28) || '?', msg));
  for (const [group, kind] of ARSENAL_GROUPS) {
    const list = has(data, group) ? data[group] : undefined;
    if (list === undefined) continue;
    if (!Array.isArray(list)) { err(group, group, E.dataType); continue; }
    if (list.length > CAPS[group]) err(group, group, E.tooMany(CAPS[group]));
    for (const raw of list.slice(0, CAPS[group])) {
      const e = arsenalEntry(raw, kind, modId, names);
      if (e.error) err(group, isPlainObject(raw) ? raw.name : '?', e.error); else { out[group].push(e.def); names.add(e.def.name); }
    }
  }
  // spawns
  if (has(data, 'spawns')) {
    const list = Array.isArray(data.spawns) ? data.spawns : [];
    if (!Array.isArray(data.spawns)) err('spawns', 'spawns', E.dataType);
    const seen = new Set();
    for (const raw of list.slice(0, CAPS.spawns)) {
      const e = spawnSpec(raw, modId, seen);
      if (e.error) err('spawns', isPlainObject(raw) ? raw.name : '?', e.error); else { out.spawns.push(e.spec); seen.add(e.spec.name); }
    }
  }
  // presets: structure is checked by the sandbox (presets.js); here: plain objects, size-capped, namespaced name
  if (has(data, 'presets')) {
    const list = Array.isArray(data.presets) ? data.presets : [];
    for (const raw of list.slice(0, CAPS.presets)) {
      if (!isPlainObject(raw)) { err('presets', '?', E.dataType); continue; }
      let text;
      try { text = JSON.stringify(raw); } catch (e) { text = null; }
      if (!text || text.length > 32768) { err('presets', raw.name, E.tooBig); continue; }
      const p = JSON.parse(text);
      delete p.__proto__;
      out.presets.push(p);
    }
  }
  // waves
  if (has(data, 'waves')) {
    const list = Array.isArray(data.waves) ? data.waves : [];
    for (const raw of list.slice(0, CAPS.waves)) {
      const w = waveSet(raw, modId);
      if (w.error) err('waves', isPlainObject(raw) ? raw.name : '?', w.error); else out.waves.push(w.set);
    }
  }
  // texts { ja: { key: text } }
  if (has(data, 'texts')) {
    const t = data.texts;
    if (!isPlainObject(t) || (has(t, 'ja') && !isPlainObject(t.ja))) err('texts', 'texts', E.texts);
    else if (has(t, 'ja')) {
      let n = 0;
      for (const k of Object.keys(t.ja)) {
        if (!/^[a-z0-9_.]{1,40}$/.test(k)) continue;
        if (++n > CAPS.texts) { err('texts', 'texts', E.tooMany(CAPS.texts)); break; }
        const s = typeof t.ja[k] === 'string' ? cleanText(t.ja[k], 200) : '';
        if (s) out.texts[k] = s;
      }
    }
  }
  return { data: out, errors };
}

function arsenalEntry(raw, kind, modId, names) {
  if (!isPlainObject(raw)) return { error: E.dataType };
  const name = raw.name;
  if (typeof name !== 'string' || !NAME_RE.test(name)) return { error: E.nameRule };
  if (names.has(name)) return { error: E.dupName };
  const archs = ARCHETYPES[kind];
  const arch = raw.archetype;
  if (typeof arch !== 'string' || !has(archs, arch)) return { error: E.archetype(cleanText(String(arch ?? '?'), 16) || '?') };
  const cats = KIND_CATEGORIES[kind];
  const defCat = kind === 'item' ? arch : kind === 'weapon' ? ({ melee: 'blade', bow: 'bow', gun: 'gun', thrown: 'throwing', shield: 'shield' })[arch] : null;
  const category = raw.category === undefined && defCat ? defCat : raw.category;
  if (!cats.includes(category)) return { error: E.category(cleanText(String(category ?? '?'), 16) || '?') };
  const meta = clampParams(raw, META);
  const jp = cleanText(raw.jp, 16) || name;
  const def = {
    id: `${modId}:${name}`, name, kind, category, archetype: arch, jp,
    glyph: cleanText(raw.glyph, 1) || Array.from(jp)[0],
    color: clampVal(raw.color, col(KIND_COLOR[kind])),
    cost: meta.cost, cooldown: meta.cooldown, rarity: meta.rarity,
    description: cleanText(raw.description, 120),
    twoHanded: kind === 'weapon' && (arch === 'bow' || raw.twoHanded === true),
    params: clampParams(raw.params, archs[arch]),
    model: null,
  };
  if (kind !== 'spell') {
    const m = normalizeModel(raw.model !== undefined ? raw.model : defaultModel(arch, def.color));
    if (m.error) return { error: m.error };
    def.model = m.ops;
  }
  return { def };
}

function spawnSpec(raw, modId, seen) {
  if (!isPlainObject(raw)) return { error: E.dataType };
  const name = raw.name;
  if (typeof name !== 'string' || !/^[a-z0-9_.-]{1,28}$/.test(name)) return { error: E.nameRule };
  if (seen.has(name)) return { error: E.dupName };
  const cat = SPAWN_CATS.includes(raw.cat) ? raw.cat : (typeof raw.cat === 'string' && raw.cat.startsWith(`${modId}:`) && /^[a-z0-9_:.-]{3,40}$/.test(raw.cat) ? raw.cat : null);
  if (!cat) return { error: E.category(cleanText(String(raw.cat ?? '?'), 16) || '?') };
  const mk = raw.make;
  if (!isPlainObject(mk)) return { error: E.make };
  const keys = ['actor', 'blueprint', 'arsenal'].filter((k) => has(mk, k));
  if (keys.length !== 1 || typeof mk[keys[0]] !== 'string') return { error: E.make };
  const ref = mk[keys[0]];
  const ok = keys[0] === 'actor' ? /^[a-z][a-z0-9_]{1,23}$/.test(ref) : /^[a-z0-9_.:-]{1,48}$/.test(ref);
  if (!ok) return { error: E.make };
  const make = { kind: keys[0], ref };
  if (keys[0] === 'actor') {
    make.count = clampVal(mk.count, num(1, 8, 1, true));
    make.team = clampVal(mk.team, en(TEAMS, null));
    make.elite = clampVal(mk.elite, en(ELITES, null));
    make.scale = clampVal(mk.scale, num(0.5, 2, 1));
  }
  const jp = cleanText(raw.jp, 12) || name;
  return { spec: {
    id: `${modId}:${name}`, name, cat, sub: typeof raw.sub === 'string' && /^[a-z0-9_.-]{1,28}$/.test(raw.sub) ? raw.sub : null,
    jp, glyph: cleanText(raw.glyph, 1) || Array.from(jp)[0], desc: cleanText(raw.desc, 80), make,
  } };
}

function waveSet(raw, modId) {
  if (!isPlainObject(raw)) return { error: E.dataType };
  const name = raw.name;
  if (typeof name !== 'string' || !NAME_RE.test(name)) return { error: E.nameRule };
  if (!Array.isArray(raw.waves) || !raw.waves.length) return { error: E.dataType };
  const waves = [];
  for (const w of raw.waves.slice(0, 30)) {
    if (!Array.isArray(w)) return { error: E.dataType };
    const groups = [];
    let total = 0;
    for (const g of w.slice(0, 16)) {
      if (!isPlainObject(g) || typeof g.type !== 'string' || !/^[a-z][a-z0-9_]{1,23}$/.test(g.type)) return { error: E.dataType };
      const count = Math.min(clampVal(g.count, num(1, 40, 1, true)), 40 - total);
      if (count <= 0) break;
      total += count;
      groups.push({ type: g.type, count, elite: clampVal(g.elite, en(ELITES, null)) });
    }
    waves.push(groups);
  }
  return { set: { id: `${modId}:${name}`, name, jp: cleanText(raw.jp, 16) || name, waves } };
}

// ------------------------------------------------------------------------------------------- buildDefs (runtime)
/** Build complete arsenal defs from normalized entries. deps = { lib, kit }. Never throws. */
export function buildDefs(norm, modId, deps) {
  const defs = [], errors = [];
  const lib = deps && deps.lib, kit = (deps && deps.kit) || lib?.kit;
  if (!lib || !kit) return { defs, errors: ['buildDefs: lib / kit missing'] };
  const all = [...(norm?.spells || []), ...(norm?.weapons || []), ...(norm?.items || [])];
  for (const e of all) {
    try {
      const def = buildOne(e, lib, kit);
      def.mod = modId; def.source = `mod:${modId}`;
      if (e.model) {
        // validate the size once (the real model is built again by Spells and cached)
        const b = runModel(new lib.ModelBuilder(), e.model);
        const n = b.vertexCount;
        b.pos.length = b.nrm.length = b.col.length = b.mat.length = 0;
        if (n > MAX_VERTS) { errors.push(E.entry(e.kind, e.name, E.modelBig)); continue; }
        const ops = e.model;
        def.model = lib.makeModel((bb) => runModel(bb, ops));
      }
      defs.push(def);
    } catch (err) {
      errors.push(E.entry(e.kind, e.name, String(err && err.message || err).slice(0, 120)));
    }
  }
  return { defs, errors };
}

function baseDef(e) {
  return { id: e.id, kind: e.kind, category: e.category, name: e.jp, glyph: e.glyph, color: e.color, cost: e.cost,
    cooldown: e.cooldown, rarity: e.rarity, description: e.description, twoHanded: e.twoHanded || undefined, archetype: e.archetype };
}
const STATUS_OPTS = { burn: { burn: 2 }, freeze: { frozenAdd: 0.35, frozenMax: 3 }, shock: { shock: 1 } };
const STATUS_FX = { burn: 'fire', freeze: 'frost', shock: 'spark' };
function projectile(p, color, dmgDefault) {
  return {
    style: p.style || 'orb', radius: p.radius ?? 0.1, size: p.radius ?? 0.1, color: p.color || color, emissive: 0.9,
    gravity: p.gravity ?? 0, homing: p.homing || 0, damage: p.damage ?? dmgDefault, dmgType: p.dmgType || 'magic', life: 4,
    trail: { color: p.color || color, width: Math.min(0.2, (p.radius ?? 0.1) * 0.8) },
    explode: p.explode > 0 ? { radius: p.explode, damage: (p.damage ?? dmgDefault) * 0.6, force: 6 } : undefined,
  };
}

function buildOne(e, lib, kit) {
  const p = e.params, def = baseDef(e), color = p.color || e.color;
  switch (`${e.kind}.${e.archetype}`) {
    case 'spell.bolt': {
      const P = { ...projectile(p, color, 15), type: 'custom', speed: p.speed, spread: p.spread || (p.count > 1 ? 4 : 0), power: 1 };
      const fire = (ctx, power) => { P.power = power; for (let i = 0; i < p.count; i++) kit.shootProjectile(ctx, P); };
      if (p.charge > 0) {
        Object.assign(def, {
          costMode: 'cast',
          press(ctx) { ctx.state.charge = 0; },
          hold(ctx) { ctx.state.charge = Math.min(1, ctx.t / p.charge); },
          release(ctx) {
            const c = ctx.state.charge || 0; ctx.state.charge = 0;
            if (ctx.cancelled || !ctx.commit()) return;
            fire(ctx, 0.4 + 0.6 * c);
          },
          cancel(ctx) { ctx.state.charge = 0; },
        });
      } else Object.assign(def, { costMode: 'press', press(ctx) { fire(ctx, 1); } });
      return def;
    }
    case 'spell.beam': {
      const B = { range: p.range, damage: p.damage * 0.1, dmgType: p.dmgType, color, width: p.width, chain: p.chain, life: 0.1 };
      return Object.assign(def, { costMode: 'channel' }, lib.channel({ interval: 0.1, onTick(ctx) { kit.beam(ctx, B); } }));
    }
    case 'spell.cone': {
      const C = { range: p.range, angle: p.angle / 2, damage: p.damage * 0.1, dmgType: p.dmgType, color, impulse: p.impulse,
        status: p.status ? STATUS_OPTS[p.status] : undefined, heat: p.status === 'burn' ? 0.35 : 0, cold: p.status === 'freeze' ? 0.35 : 0,
        particles: STATUS_FX[p.status] || 'magic' };
      return Object.assign(def, { costMode: 'channel' }, lib.channel({ interval: 0.1, onTick(ctx) { kit.cone(ctx, C); } }));
    }
    case 'spell.area': {
      const A = { radius: p.radius, damage: p.damage, delay: p.delay, force: p.lift, crater: p.crater, fire: p.fire, dmgType: p.dmgType, color, vfx: 'magic' };
      return Object.assign(def, { costMode: 'press', press(ctx) { const pt = kit.aimGround(ctx, p.range, true); if (pt) kit.area(ctx, pt, A); else ctx.fizzle?.('no ground'); } });
    }
    case 'spell.chain': {
      const B = { range: p.range, damage: p.damage, dmgType: 'shock', color, chain: p.count - 1, chainRadius: p.radius };
      return Object.assign(def, { costMode: 'press', press(ctx) { kit.beam(ctx, B); } });
    }
    case 'weapon.melee': {
      const o = { base: p.base, reach: p.reach, radius: p.radius, damage: p.damage, dmgType: p.dmgType, minSpeed: p.minSpeed, perTarget: p.perTarget,
        shove: p.shove, pieceDv: p.pieceDv, color };
      if (p.cut) o.cut = { speed: 3, radius: p.cut.radius, pushApart: p.cut.pushApart, lockout: 0.3 };
      if (p.slam) o.slam = { speed: 3, at: 1, radius: p.slam.radius, lockout: 0.8 };
      if (p.thrust) o.thrust = { speed: 2.5, damageMul: p.thrust.damageMul };
      if (p.twoHand) o.twoHand = { dist: 0.3, capWithout: 0.8 };
      return Object.assign(def, lib.melee(o));
    }
    case 'weapon.bow': {
      const A = { style: 'arrow', size: 0.75, radius: 0.05, gravity: p.gravity, damage: 0, dmgType: 'impact', stick: true, hitSound: 'arrow_hit', color, emissive: 0.2 };
      return Object.assign(def, { costMode: 'cast', modelOffset: lib.AIM_HOLD, mirrorLeft: true, desktopPitch: lib.AIM_DESKTOP_PITCH },
        lib.bow({ drawTime: p.drawTime, speed: (d) => p.speed * (0.3 + 0.7 * d), arrow: (ctx, d) => { A.damage = p.damage * (0.3 + 0.7 * d); return A; } }));
    }
    case 'weapon.gun': {
      const P = projectile(p, color, 12);
      return Object.assign(def, { costMode: 'press', modelOffset: lib.AIM_HOLD, mirrorLeft: true, desktopPitch: lib.AIM_DESKTOP_PITCH },
        lib.gun({ speed: p.speed, spread: p.spread, ammo: p.ammo, reload: p.reload, auto: p.auto, flash: color, projectile: () => P }));
    }
    case 'weapon.thrown': {
      const P = { ...projectile(p, color, 15), spin: p.spin, emissive: 0.3, trail: null };
      return Object.assign(def, { costMode: 'cast' },
        lib.thrown({ base: p.base, maxSpeed: p.maxSpeed, projectile: () => P, ...(p.returning ? { returning: {} } : null) }));
    }
    case 'weapon.shield':
      return Object.assign(def, { costMode: 'press', modelOffset: lib.AIM_HOLD, mirrorLeft: true, desktopPitch: lib.AIM_DESKTOP_PITCH },
        lib.shield({ radius: p.radius, parrySpeed: p.parrySpeed, reflectSpeed: p.reflectSpeed, reflectPower: p.reflectPower, charges: p.charges }));
    case 'item.potion': {
      const id = e.id;
      return Object.assign(def, { costMode: 'cast' }, lib.potion({
        onDrink(ctx) {
          const g = ctx.game, o = ctx.owner;
          if (ctx.authority === false && o !== g.player) return;
          if (p.heal > 0) lib.heal(o, p.heal);
          if (p.duration > 0) lib.arsenalOf(g)?.buffs?.add(o, id, { duration: p.duration, regen: p.regen, manaRegen: p.manaRegen,
            motion: p.speedScale !== 1 ? { speedScale: p.speedScale } : undefined, color });
        },
      }));
    }
    case 'item.bomb': {
      const X = { radius: p.radius, damage: p.damage, force: p.force, fire: p.fire, cold: p.cold, crater: p.crater };
      return Object.assign(def, { costMode: 'cast' }, lib.bomb({ projectile: () => ({ color }), onExplode(fctx, point) { kit.explode(fctx, point, X); } }));
    }
    case 'item.scroll': {
      const A = { radius: p.radius, damage: p.damage, force: p.lift, fire: p.fire, crater: p.crater, color, vfx: 'magic' };
      return Object.assign(def, { costMode: 'cast' }, lib.scroll({ range: p.range, radius: p.radius, onCast(ctx, point) { kit.area(ctx, point, A); } }));
    }
    case 'item.rune': {
      const X = { radius: p.blast, damage: p.damage, force: 6 };
      return Object.assign(def, { costMode: 'cast' }, lib.rune({ radius: p.radius, life: p.life, max: p.max, rearm: p.rearm,
        onTrigger(ctx, ent) { kit.explode(ctx, ent.pos, X); } }));
    }
    case 'item.charm': {
      const motion = {};
      if (p.speedScale !== 1) motion.speedScale = p.speedScale;
      if (p.jumpScale !== 1) motion.jumpScale = p.jumpScale;
      const passive = { color, regen: p.regen, manaRegen: p.manaRegen };
      if (Object.keys(motion).length) passive.motion = motion;
      if (p.damageScale !== 1) passive.damageScale = p.damageScale;
      return Object.assign(def, { costMode: 'press' }, lib.charm({ passive }));
    }
    default: throw new Error(E.archetype(e.archetype));
  }
}

// ------------------------------------------------------------------------------------------- sandbox spawn entry
/**
 * SpawnEntry for a normalized data spawn: it delegates to the entry the sandbox mirrors for the target
 * (actor -> 'core:actor.<type>', blueprint -> 'core:bp.<id>', arsenal '<ns>:<name>' -> '<ns>:arm.<name>', plain
 * arsenal id -> 'core:arm.<id>'). Returns null when the registry has no such entry (yet).
 */
export function spawnEntry(spec, registry) {
  const ref = spec.make.ref, c = ref.indexOf(':');
  const target = spec.make.kind === 'actor' ? `core:actor.${ref}` : spec.make.kind === 'blueprint' ? `core:bp.${ref}`
    : c > 0 ? `${ref.slice(0, c)}:arm.${ref.slice(c + 1)}` : `core:arm.${ref}`;
  const base = registry && typeof registry.get === 'function' ? registry.get(target) : null;
  if (!base) return null;
  const mk = spec.make;
  const entry = {
    id: spec.id, cat: spec.cat, name: spec.jp, glyph: spec.glyph, desc: spec.desc || base.desc,
    footprint: base.footprint, place: base.place, cost: base.cost, params: base.params, uses: base.uses, net: base.net,
    spawn(ctx, pos, yaw, opts) {
      const o = { ...(opts || {}) };
      if (mk.kind === 'actor') {
        if (mk.count > 1 && !(opts && opts.count > 1)) o.count = mk.count;
        if (mk.team && !(opts && opts.team)) o.team = mk.team;
        if (mk.elite && !(opts && opts.elite)) o.elite = mk.elite;
        if (mk.scale !== 1 && !(opts && opts.scale)) o.scale = mk.scale;
      }
      return base.spawn(ctx, pos, yaw, o);
    },
  };
  if (spec.sub) entry.sub = spec.sub;
  if (base.remove) entry.remove = base.remove;
  return entry;
}
