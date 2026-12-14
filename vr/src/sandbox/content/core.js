// Core spawn-book content: the category / sub-tab table and the AUTOMATIC MIRRORS (design sandbox.md 2.2.2):
//   every actor type (not isProp / hidden)   -> core:actor.<type>   cat enemy (dummy -> target, rival -> fighter)
//   every blueprint                          -> core:bp.<id>        cat object (structure / nature / prop)
//   every arsenal def (game.spells.defs)     -> core:arm.<id>       cat weapon (sub = weapon category or kind)
//   every rival profile                      -> core:rival.<id>     cat fighter, sub named
// A mod that registers an actor type / blueprint / arsenal def therefore appears in the book with no extra code
// (namespaced ids: a type 'mymod:beast' becomes 'mymod:actor.beast'). Optional def.sandbox = { sub, glyph, desc,
// hidden } on an actor class def refines its card.
import * as THREE from 'three';
import { S, SPAWN_ENEMIES, SPAWN_STRUCTURES, CATEGORY_LABELS } from '../../ui/strings.js';
import { SBX } from '../tune.js';

const T = S.sbx;
const CAT_ORDER = ['enemy', 'fighter', 'object', 'weapon', 'target', 'preset'];
const STRUCTURE_BP = ['house', 'tower', 'windmill', 'ruins', 'wall', 'bridge', 'well', 'stall', 'tent'];
const NATURE_BP = ['tree', 'pine', 'boulder', 'bush'];
const WEAPON_SUBS = ['blade', 'blunt', 'polearm', 'bow', 'wand', 'throwing', 'shield', 'gun'];
const BP_NAMES = {   // names for blueprints that SPAWN_STRUCTURES does not list
  stall: '露店', well: '井戸', bridge: '橋', bush: '茂み', barrel: '樽', fence: '柵', lamp: '街灯', bench: '長椅子',
  woodpile: '薪の山', hay: '干し草', scarecrow: '案山子', sign: '立て札', cart: '荷車', waystone: '道標石', menhir: '立石',
  brazier: '篝火台', tent: '天幕', campfire: '焚き火', seal: '封印石',
};

/** The core categories and sub-tabs (idempotent). */
export function registerCoreCategories(reg) {
  CAT_ORDER.forEach((id, i) => {
    const [name, glyph] = T.cats[id];
    reg.registerCategory({ id, name, glyph, order: i * 10 });
    const subs = T.subs[id];
    Object.keys(subs).forEach((sid, k) => reg.registerSub(id, { id: sid, name: subs[sid], order: k * 10 }));
  });
}

// ---------------------------------------------------------------------------------------------- spawn functions
// (module-level so every mirrored entry shares them; ids are closed over by tiny wrappers created once per entry)

/** Actor spawn: opts -> actors.spawn options. Book spawns never expire (life 0) and rise as usual. */
function spawnActor(type, extra) {
  return (ctx, pos, yaw, o) => {
    const actors = ctx.game.actors;
    if (!actors || actors.__null || typeof actors.spawn !== 'function') return null;
    const opts = { team: o.team, yaw, level: o.level, hpScale: o.hp, life: 0 };
    if (o.elite) opts.elite = o.elite;
    if (o.scale && o.scale !== 1) opts.scale = o.scale;
    if (extra) Object.assign(opts, extra);
    return actors.spawn(type, pos, opts);
  };
}

function spawnBlueprint(name) {
  return (ctx, pos, yaw) => {
    const wg = ctx.game.worldgen;
    if (!wg || wg.__null || typeof wg.spawnBlueprint !== 'function') return null;
    return wg.spawnBlueprint(name, pos, yaw, { flatten: false, sandbox: ctx.batch });
  };
}

const _pv = new THREE.Vector3(), _ps = new THREE.Vector3(0.45, 0.9, 0.45), _pq = new THREE.Quaternion();
/**
 * Arsenal pick-up. The pick-up system (game.sandbox.pickups, package SB5) owns pedestal + glyph plate + grab; until
 * it exists the fallback is the bare pedestal (one static stone box in its own structure, tinted with the def colour).
 */
function spawnPickup(id) {
  return (ctx, pos, yaw) => {
    const pk = ctx.sandbox?.pickups;
    if (pk && typeof pk.add === 'function') return pk.add(id, pos, yaw, ctx.batch);
    const P = ctx.game.pieces;
    if (!P || P.__null || typeof P.spawnBox !== 'function') return null;
    const def = ctx.game.spells?.defs?.get?.(id);
    const st = P.createStructure(`sbx.pedestal.${id}`);
    _pv.set(pos.x, pos.y + 0.45, pos.z);
    _pq.setFromAxisAngle(THREE.Object3D.DEFAULT_UP, yaw);
    const p = P.spawnBox({ pos: _pv, quat: _pq, size: _ps, material: 'stone', structure: st, color: def?.color ? new THREE.Color(def.color).lerp(new THREE.Color(0x8a8278), 0.6) : undefined });
    if (!p) { P.structures.delete(st); return null; }
    P.finalizeStructure(st);
    st.count = 1;
    return st;
  };
}

// ---------------------------------------------------------------------------------------------- mirrors
const nsOf = (key) => { const i = key.indexOf(':'); return i > 0 ? [key.slice(0, i), key.slice(i + 1)] : ['core', key]; };
const safeId = (s) => String(s).toLowerCase().replace(/[^a-z0-9_.-]/g, '_');

/** Register (or keep) a mirrored entry; returns its id. */
function mirror(reg, seen, e) {
  if (e.id.length > 40) return null;
  seen.add(e.id);
  const old = reg.get(e.id);
  if (old && old.mirror === true && old.source === e.source) return e.id;
  e.mirror = true;
  if (old) e.override = true;
  return reg.tryRegister(e) ? e.id : null;
}

function mirrorActors(reg, game, seen) {
  const types = game.actors?.types;
  if (!types || typeof types.forEach !== 'function') return;
  types.forEach((Cls, type) => {
    const def = Cls?.def;
    if (!def || def.isProp || def.hidden || def.sandbox?.hidden) return;
    const [ns, name] = nsOf(type);
    const boss = !!def.boss || SBX.bossTypes.includes(type);
    const fighter = SBX.fighterTypes.includes(type);
    const dummy = type === 'dummy' || def.team === 'dummy';
    const summon = !boss && (SBX.summonTypes.includes(type) || def.team === 'player' || !!def.summon);
    const known = SPAWN_ENEMIES.find((x) => x.id === type);
    const cat = dummy ? 'target' : fighter ? 'fighter' : 'enemy';
    const sub = def.sandbox?.sub || (dummy ? 'dummy' : fighter ? 'named' : boss ? 'boss' : summon ? 'spirit' : 'grunt');
    const label = fighter ? T.genericRival : (known?.label || def.name || type);
    const uses = dummy ? ['count', 'formation'] : boss ? ['count', 'team', 'ai', 'hp', 'level'] : ['count', 'team', 'ai', 'hp', 'level', 'elite', 'formation'];
    mirror(reg, seen, {
      id: `${ns}:actor.${safeId(name)}`, cat, sub, name: label, glyph: def.sandbox?.glyph || known?.glyph || String(label).charAt(0),
      desc: def.sandbox?.desc, source: 'actor', type,
      footprint: { shape: 'disc', r: Math.max(0.2, def.radius || 0.4), h: Math.max(0.3, def.height || 1.8) },
      cost: { actors: 1, bosses: boss ? 1 : 0, fighters: fighter ? 1 : 0 },
      place: { snap: def.flying ? 'air' : 'ground', height: def.flying ? 1.5 : 0, face: 'player', front: '-z', maxCount: boss ? 2 : SBX.maxCount, minClear: boss ? 10 : 0 },
      defTeam: dummy ? 'dummy' : 'enemy',
      uses, spawn: spawnActor(type, null), net: 'actor',
    });
  });
}

/** Blueprint footprint from its pad (prepared with a fixed rng so house sizes are representative). */
function bpFootprint(bp, rng) {
  let hx = 1, hz = 1;
  try {
    const o = {};
    bp.prep?.(o, rng);
    const pad = bp.pad?.(o);
    if (pad && Number.isFinite(pad[0]) && Number.isFinite(pad[1])) { hx = pad[0]; hz = pad[1]; }
  } catch (e) { /* keep the default */ }
  return { shape: 'box', sx: Math.max(0.4, hx * 2), sz: Math.max(0.4, hz * 2), h: 2 };
}

function mirrorBlueprints(reg, game, seen, blueprints, rng) {
  if (!blueprints) return;
  for (const id of Object.keys(blueprints)) {
    const bp = blueprints[id];
    if (!bp || typeof bp.build !== 'function' || bp.hidden || bp.sandbox?.hidden) continue;
    const [ns, name] = nsOf(id);
    const sub = bp.sandbox?.sub || (STRUCTURE_BP.includes(id) ? 'structure' : NATURE_BP.includes(id) ? 'nature' : 'prop');
    const known = SPAWN_STRUCTURES.find((x) => x.id === id);
    const label = bp.sandbox?.name || known?.label || BP_NAMES[id] || id;
    mirror(reg, seen, {
      id: `${ns}:bp.${safeId(name)}`, cat: 'object', sub, name: label, glyph: bp.sandbox?.glyph || known?.glyph || String(label).charAt(0),
      source: 'blueprint', blueprint: id,
      footprint: bpFootprint(bp, rng),
      cost: { pieces: SBX.blueprintCostGuess },
      place: { snap: 'ground', face: 'away', front: '+z', pad: sub === 'structure' ? 'building' : 'nature', maxCount: 6 },
      uses: ['count'], spawn: spawnBlueprint(id), net: 'pieces',
    });
  }
}

function mirrorArsenal(reg, game, seen) {
  const defs = game.spells?.defs;
  if (!defs || typeof defs.forEach !== 'function') return;
  defs.forEach((def, id) => {
    if (!def || def.hidden || !def.kind) return;
    const kind = def.kind;
    if (kind !== 'weapon' && kind !== 'item' && kind !== 'tool' && kind !== 'spell') return;
    let sub = kind;
    if (kind === 'weapon') {
      sub = typeof def.category === 'string' && /^[a-z0-9_]{2,20}$/.test(def.category) ? def.category : 'blade';
      // weapon kinds added by the arsenal expansion / mods get their own sub-tab (named by CATEGORY_LABELS)
      if (!WEAPON_SUBS.includes(sub) && !reg.categories().find((c) => c.id === 'weapon')?.subs.some((x) => x.id === sub)) {
        if (!reg.registerSub('weapon', { id: sub, name: CATEGORY_LABELS?.[sub] || sub, order: 75 })) sub = 'blade';
      }
    }
    const [ns, name] = nsOf(String(id));
    mirror(reg, seen, {
      id: `${ns}:arm.${safeId(name)}`, cat: 'weapon', sub, name: def.name || id, glyph: def.glyph || String(def.name || id).charAt(0),
      desc: def.description, source: 'arsenal', arsenalId: id,
      footprint: { shape: 'box', sx: 0.6, sz: 0.6, h: 1.25 },
      cost: { pieces: 1, pickups: 1 },
      place: { snap: 'surface', face: 'player', front: '+z', pad: 'nature', maxCount: 6 },
      uses: ['count'], spawn: spawnPickup(id), net: 'pieces',
    });
  });
}

function mirrorRivals(reg, game, seen, rivals) {
  if (!Array.isArray(rivals) || !game.actors?.types?.has?.('rival')) return;
  const def = game.actors.types.get('rival').def || {};
  for (const r of rivals) {
    if (!r || !r.id) continue;
    mirror(reg, seen, {
      id: `core:rival.${safeId(r.id)}`, cat: 'fighter', sub: 'named', name: r.name || r.id, glyph: String(r.name || r.id).charAt(0),
      desc: r.title, source: 'rival', rivalId: r.id,
      footprint: { shape: 'disc', r: def.radius || 0.34, h: def.height || 1.78 },
      cost: { actors: 1, fighters: 1 },
      place: { snap: 'ground', face: 'player', front: '-z', maxCount: 4 },
      uses: ['count', 'team', 'ai', 'hp', 'level', 'formation'], spawn: spawnActor('rival', { rivalId: r.id }), net: 'actor',
    });
  }
}

/** The mirror pass for SpawnRegistry.syncFromGame. src = { blueprints, rivals, rng }. Returns the mirrored ids. */
export function mirrorAll(reg, game, src = {}) {
  const seen = new Set();
  registerCoreCategories(reg);
  const rng = src.rng || Object.assign(() => 0.5, { range: (a, b) => (a + b) / 2, pick: (arr) => arr[0] });
  try { mirrorActors(reg, game, seen); } catch (e) { game.reportError?.('sandbox.mirror actors', e); }
  try { mirrorBlueprints(reg, game, seen, src.blueprints, rng); } catch (e) { game.reportError?.('sandbox.mirror blueprints', e); }
  try { mirrorArsenal(reg, game, seen); } catch (e) { game.reportError?.('sandbox.mirror arsenal', e); }
  try { mirrorRivals(reg, game, seen, src.rivals); } catch (e) { game.reportError?.('sandbox.mirror rivals', e); }
  return seen;
}
