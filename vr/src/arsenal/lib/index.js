// Arsenal helper library — one import for content files:
//   import { melee, bow, potion, makeModel, hurt, ... } from '../lib/index.js';
// Reference: docs/ARSENAL-IMPL.md (exact signatures + rules). Header comment of each file documents its part.
export * from './pure.js';      // math / gesture-free helpers (unit tested in Node)
export * from './core.js';      // ctx helpers: timers, gestures, held-model pose, targeting, combat, fx
export * from './models.js';    // ModelBuilder / makeModel (procedural held models, 1 mesh, shared material)
export * from './tools.js';     // ghosts, grid snap, safe placement, terrain throttle, ropes, pickTarget
export * from './weapons.js';   // melee / bow / gun / thrown / shield archetypes
export * from './grips.js';     // weapon grip archetypes: edgeCut (edgeQuality), grip2, paired, stick (+ pure helpers)
export * from './items.js';     // potion / bomb / scroll / rune / charm / channel archetypes
export * from './flight.js';    // free flight of the local player (flightStep ...) + bodyFrame (back / seat anchors)
export { Buffs } from './buffs.js';
export { Entities, GLOBAL_CAP } from './entities.js';
export * as morph from './morph.js';   // transformation forms: registerForm / begin / end / absorb / curse ... (CONTRACTS §Morph)
// spell helper layer (docs/CONTRACTS.md "Spell helper layer"): finger-trace shapes, two-hand charge, world queries, beats
export * from './stroke.js';    // H1 classifyStroke / traceGesture / projectStroke / encodePts / convexParts
export * from './charge.js';    // H6 twoHandCharge (+ pure chargeStep)
export * from './query.js';     // H5 forEachPiece / forEachProjectile / metalOf / MATERIAL_PITCH
export * from './rhythm.js';    // beatClock
export * from './status.js';    // H3 applyStatus / hasStatus / clearStatus (+ PVP_CAP)
export * from './timefx.js';    // H7 setTimeScale / freeze / setCooldownRate / pieceHistory
export * from './zones.js';     // H2 zone / zonesAt
export * from './tether.js';    // H4 tether / tetherRef / cutTethers
export * from './flex.js';      // WB chain / ropeTether / flexModel / FlexView (+ flexcore solver, ropeMesh tubes)
export * as imbue from './imbue.js';   // WF imbue.set / give / hit / spend / absorbNear / touchSpell / wardAbsorb
