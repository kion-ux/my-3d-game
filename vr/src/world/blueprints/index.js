// Blueprint registry: name -> { build(builder, opts), prep?(opts, rng), pad?(opts) -> [halfX, halfZ, margin], bare }
// pad = terrain footprint flattened before building (local X / Z half extents + blend margin); bare = clear the grass.
import { buildHouse, prepHouse, buildTower, buildWindmill, buildWell, buildStall, buildBridge, buildRuins, buildWall } from './buildings.js';
import { buildTree, buildPine, buildBoulder, buildBush } from './nature.js';
import { buildCrates, buildBarrel, buildFence, buildLamp, buildBench, buildWoodpile, buildHay, buildScarecrow, buildSign, buildCart } from './props.js';
import { LANDMARKS } from './landmarks.js';
import { ARENA_BLUEPRINTS } from './arena.js';

export { Builder, DETAIL } from './kit.js';

export const BLUEPRINTS = {
  house: { build: buildHouse, prep: prepHouse, pad: (o) => [o.w / 2 + 1.0, o.d / 2 + 1.0 + (o.jetty || 0), 2.5], bare: true },
  tower: { build: buildTower, pad: () => [3.0, 3.0, 2.5], bare: true },
  windmill: { build: buildWindmill, pad: () => [3.3, 3.3, 3], bare: true },
  well: { build: buildWell, pad: () => [1.5, 1.5, 1], bare: true, dig: true },
  stall: { build: buildStall, pad: () => [1.7, 1.4, 1] },
  ruins: { build: buildRuins, pad: () => [6.2, 6.2, 4] },
  wall: { build: buildWall, pad: (o) => [(o.len ?? 6) / 2 + 0.3, 0.7, 1.2] },
  bridge: { build: buildBridge },
  tree: { build: buildTree },
  pine: { build: buildPine },
  boulder: { build: buildBoulder },
  bush: { build: buildBush },
  crates: { build: buildCrates },
  barrel: { build: buildBarrel },
  fence: { build: buildFence },
  lamp: { build: buildLamp },
  bench: { build: buildBench },
  woodpile: { build: buildWoodpile },
  hay: { build: buildHay },
  scarecrow: { build: buildScarecrow },
  sign: { build: buildSign },
  cart: { build: buildCart, pad: () => [1.6, 0.9, 1] },
  // open-world landmarks (landmarks.js)
  waystone: LANDMARKS.waystone,
  menhir: LANDMARKS.menhir,
  brazier: LANDMARKS.brazier,
  tent: LANDMARKS.tent,
  campfire: LANDMARKS.campfire,
  seal: LANDMARKS.seal,
  // colosseum (arena.js): ring wall arc, gate, banner pole, dojo deck
  ...ARENA_BLUEPRINTS,
};
