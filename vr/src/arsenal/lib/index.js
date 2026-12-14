// Arsenal helper library — one import for content files:
//   import { melee, bow, potion, makeModel, hurt, ... } from '../lib/index.js';
// Reference: docs/ARSENAL-IMPL.md (exact signatures + rules). Header comment of each file documents its part.
export * from './pure.js';      // math / gesture-free helpers (unit tested in Node)
export * from './core.js';      // ctx helpers: timers, gestures, held-model pose, targeting, combat, fx
export * from './models.js';    // ModelBuilder / makeModel (procedural held models, 1 mesh, shared material)
export * from './tools.js';     // ghosts, grid snap, safe placement, terrain throttle, ropes, pickTarget
export * from './weapons.js';   // melee / bow / gun / thrown / shield archetypes
export * from './items.js';     // potion / bomb / scroll / rune / charm / channel archetypes
export * from './flight.js';    // free flight of the local player (flightStep ...) + bodyFrame (back / seat anchors)
export { Buffs } from './buffs.js';
export { Entities, GLOBAL_CAP } from './entities.js';
export * as morph from './morph.js';   // transformation forms: registerForm / begin / end / absorb / curse ... (CONTRACTS §Morph)
