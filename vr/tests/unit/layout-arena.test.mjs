// World layouts: the colosseum ('arena') height map, spawn points and piece layout, and the village regression pin.
//   - arena genMap for 3 seeds: every vertex with r <= 24 is exactly y 6.00; the mesh border is under water; the bank
//     crest is 9.6 +- 0.05 at r 31 away from the gates; the gate corridors are at floor height through the bank;
//     deterministic (same seed -> same hash, other seed -> other outer slope only)
//   - spawn points inside r <= 23.5 (gates <= 24) on the floor
//   - the arena rows built with real physics + pieces on every tier: 554 +- 30 pieces, <= 60 hull slots, nothing loose,
//     no 'house' or other building blueprint
//   - registry: registerLayout validation, setLayout on WorldGen (unknown id -> village)
//   - village: genMap height hash equals the pin taken before the layout registry existed (seeds 1, 7, 42)
// Run: node tests/unit/layout-arena.test.mjs
import * as THREE from 'three';
import { QUALITY } from '../../src/core/config.js';
import { LAYOUTS, registerLayout, getLayout, layoutIds } from '../../src/world/layouts/index.js';
import { ARENA, arenaRows, genArenaMap } from '../../src/world/layouts/arena.js';
import { WorldGen, genVillageMap } from '../../src/world/WorldGen.js';
import { BLUEPRINTS, Builder } from '../../src/world/blueprints/index.js';

let pass = 0, fail = 0;
const ok = (c, msg) => { if (c) pass++; else { fail++; console.log('FAIL', msg); } };
const section = (s) => console.log('-', s);
const N = 129, half = 64, WL = -0.6;
const hashH = (H) => { let h = 2166136261 >>> 0; for (let k = 0; k < H.length; k++) { h ^= Math.round(H[k] * 1000) & 0xffffffff; h = Math.imul(h, 16777619) >>> 0; } return h; };

// ================================================================================================ registry
section('registry');
{
  ok(LAYOUTS.has('village') && LAYOUTS.has('arena'), 'village + arena registered');
  ok(layoutIds()[0] === 'village', `village listed first (${layoutIds().join(',')})`);
  const a = getLayout('arena');
  ok(a.name === '闘技場' && a.glyph === '闘' && a.info.buildings === false && a.info.floorY === 6 && a.info.maxDig === 5, 'arena name / glyph / info');
  const warn = console.warn; console.warn = () => {};
  ok(!registerLayout({ id: 'Bad Id', genMap() {}, populate() {}, points() {} }), 'bad id rejected');
  ok(!registerLayout({ id: 'mod:x', genMap() {} }), 'missing functions rejected');
  ok(registerLayout({ id: 'mod:x', genMap: () => null, populate() {}, points() {} }) && LAYOUTS.has('mod:x'), 'mod layout accepted');
  LAYOUTS.delete('mod:x');
  const wg = new WorldGen({ params: new URLSearchParams('') });
  ok(wg.layout === 'village', 'default layout village');
  ok(wg.setLayout('arena') === true && wg.layout === 'arena', 'setLayout arena');
  ok(wg.setLayout('arena') === false, 'setLayout same id -> false');
  ok(wg.setLayout('nope') === true && wg.layout === 'village', 'unknown id -> village');
  ok(new WorldGen({ params: new URLSearchParams('map=arena&mode=sandbox') }).layout === 'arena', '?map=arena&mode=sandbox selects the arena');
  ok(new WorldGen({ params: new URLSearchParams('map=arena') }).layout === 'village', '?map=arena on the title stays village');
  console.warn = warn;
}

// ================================================================================================ arena height map
section('arena height map');
const hashes = {};
for (const seed of [1, 7, 20261204]) {
  const m = genArenaMap(seed, N, half);
  let floorBad = 0, floorN = 0, crestBad = 0, crestN = 0, gateBad = 0, gateN = 0, borderBad = 0, nan = 0, sandBad = 0;
  for (let iz = 0; iz < N; iz++) for (let ix = 0; ix < N; ix++) {
    const i = iz * N + ix, x = ix - half, z = iz - half, r = Math.hypot(x, z), h = m.H[i];
    if (!Number.isFinite(h)) nan++;
    if (r <= ARENA.floorR) { floorN++; if (h !== 6) floorBad++; if (m.S[i] !== 3 || m.G[i] !== 0) sandBad++; }
    const lat = Math.min(Math.abs(x), Math.abs(z));
    if (Math.abs(r - 31) < 0.5 && lat > 6) { crestN++; if (Math.abs(h - 9.6) > 0.05) crestBad++; }
    if (r > 24 && r <= 32 && lat <= 2) { gateN++; if (Math.abs(h - 6) > 1e-6) gateBad++; }
    if (ix === 0 || iz === 0 || ix === N - 1 || iz === N - 1) { if (!(h < WL - 1)) borderBad++; }
  }
  ok(nan === 0, `seed ${seed}: finite heights`);
  ok(floorN > 1700 && floorBad === 0, `seed ${seed}: floor r <= 24 exactly 6.00 (${floorN} vertices, ${floorBad} off)`);
  ok(sandBad === 0, `seed ${seed}: floor is sand without grass`);
  ok(crestN > 50 && crestBad === 0, `seed ${seed}: crest 9.6 at r 31 (${crestN} vertices, ${crestBad} off)`);
  ok(gateN > 20 && gateBad === 0, `seed ${seed}: gate corridors at floor height (${gateN} vertices, ${gateBad} off)`);
  ok(borderBad === 0, `seed ${seed}: the mesh border is under water`);
  // slopes walkable on the outer slope and gate ramps (< 0.75 rise per m)
  let steep = 0;
  for (let iz = 1; iz < N - 1; iz++) for (let ix = 1; ix < N - 1; ix++) {
    const x = ix - half, z = iz - half, r = Math.hypot(x, z), lat = Math.min(Math.abs(x), Math.abs(z));
    if (r < 33 || r > 49 || (lat > 2 && lat < 30)) continue;
    const i = iz * N + ix, sx = (m.H[i + 1] - m.H[i - 1]) / 2, sz = (m.H[i + N] - m.H[i - N]) / 2;
    if (Math.hypot(sx, sz) > 0.75) steep++;
  }
  ok(steep === 0, `seed ${seed}: outer slope and gate ramps walkable (${steep} steep vertices)`);
  const h1 = hashH(m.H), h2 = hashH(genArenaMap(seed, N, half).H);
  ok(h1 === h2, `seed ${seed}: deterministic (${h1})`);
  hashes[seed] = h1;
}
ok(hashes[1] !== hashes[7], 'the seed varies the outer slope');

// ================================================================================================ spawn points
section('spawn points');
{
  const L = getLayout('arena'), m = genArenaMap(1, N, half);
  const hAt = (x, z) => m.H[Math.round(z + half) * N + Math.round(x + half)];
  const P = (x, z, yaw = 0) => { const v = new THREE.Vector3(x, hAt(x, z), z); v.yaw = yaw; return v; };
  const lp = L.points({ seed: 1 }, P);
  const all = [lp.player, ...lp.duel, ...lp.pveEnemy, ...lp.online, lp.dojo];
  ok(all.every((p) => Math.hypot(p.x, p.z) <= 23.5 && Math.abs(p.y - 6) < 0.13 && Number.isFinite(p.yaw)), 'all points on the floor inside r 23.5');
  ok(lp.gates.length === 3 && lp.gates.every((p) => Math.hypot(p.x, p.z) <= 24), '3 gate points');
  ok(lp.duel.length === 2 && Math.abs(lp.duel[0].distanceTo(lp.duel[1]) - 20) < 0.01, 'duel points 20 m apart');
  ok(lp.pveEnemy.length === 7 && lp.online.length === 8, '7 PvE points, 8 online points');
  ok(lp.floorR === 24 && lp.center.x === 0 && lp.center.z === 0, 'centre + floorR');
  // yaw convention: forward = (-sin yaw, -cos yaw) looks at the centre from the player spawn
  const f = [-Math.sin(lp.player.yaw), -Math.cos(lp.player.yaw)], to = [-lp.player.x, -lp.player.z];
  ok(f[0] * to[0] + f[1] * to[1] > 0.99 * Math.hypot(...to), 'player spawn looks at the centre');
  ok(Math.abs(lp.dojo.y - 6.12) < 1e-6 && Math.abs(-Math.sin(lp.dojo.yaw) + 1) < 1e-6, 'dojo point on the deck looking west');
}

// ================================================================================================ pieces (real physics)
section('arena pieces');
{
  const rows = arenaRows('full');
  const names = new Set(rows.map((r) => r[0]));
  ok(!names.has('house') && !names.has('tower') && !names.has('windmill') && !names.has('stall') && !names.has('ruins'), `no buildings (${[...names].join(', ')})`);
  ok(rows.filter((r) => r[0] === 'arena_wall').length === 20 && rows.filter((r) => r[0] === 'arena_gate').length === 4, '20 wall arcs + 4 gates');
  ok(arenaRows('poi').length === 14, 'poi rows: 8 arcs, 4 lamps, 2 signs');
  const { Physics } = await import('../../src/physics/Physics.js');
  const { Pieces } = await import('../../src/destruct/Pieces.js');
  const m = genArenaMap(1, N, half);
  const heightAt = (x, z) => {        // bilinear on the grid
    const fx = x + half, fz = z + half, x0 = Math.max(0, Math.min(N - 2, Math.floor(fx))), z0 = Math.max(0, Math.min(N - 2, Math.floor(fz)));
    const tx = fx - x0, tz = fz - z0, H = m.H, i = z0 * N + x0;
    return (H[i] * (1 - tx) + H[i + 1] * tx) * (1 - tz) + (H[i + N] * (1 - tx) + H[i + N + 1] * tx) * tz;
  };
  const warn = console.warn; console.warn = () => {};
  for (const q of ['low', 'quest', 'high']) {
    const game = { qualityName: q, quality: QUALITY[q], seed: 1, scene: new THREE.Scene(), params: new URLSearchParams(''),
      time: { now: 0, dt: 1 / 72, frame: 0 }, events: { emit() {}, on() {}, off() {} }, reportError: (w, e) => { throw e; } };
    game.physics = new Physics(game); await game.physics.init();
    game.terrain = { heightAt, waterLevel: WL, inside: () => true };
    game.pieces = new Pieces(game); game.pieces.init(game.scene);
    const L = { low: 0, quest: 1, high: 2 }[q];
    let pieces = 0, hulls = 0, loose = 0, n = 0;
    const looseTags = {};
    for (const [name, x, z, yaw, opts] of rows) {
      const b = new Builder(game, name, { x, y: heightAt(x, z), z }, yaw, { seed: 1000 + ++n, detail: L });
      BLUEPRINTS[name].build(b, { ...opts });
      const s = b.finish();
      pieces += s.count; hulls += s.hulls; loose += s.loose;
      if (s.looseTags) for (const k in s.looseTags) looseTags[k] = (looseTags[k] || 0) + s.looseTags[k];
    }
    console.log(`  ${q.padEnd(5)} arena: ${pieces} pieces, ${hulls} hulls, loose ${loose}`);
    ok(Math.abs(pieces - 554) <= 30, `${q}: 554 +- 30 pieces (${pieces})`);
    ok(hulls <= 60, `${q}: <= 60 hull slots (${hulls})`);
    ok(loose === 0, `${q}: no unsupported pieces ${JSON.stringify(looseTags)}`);
    game.pieces.clearAll?.();
  }
  console.warn = warn;
}

// ================================================================================================ village regression pin
section('village regression');
{
  // heights of the village genMap, pinned before the layout registry existed (WorldGen.genMap at a8f8519)
  const PIN = { 1: 3193449678, 7: 35790517, 42: 1924573249 };
  for (const seed of [1, 7, 42]) {
    const h = hashH(genVillageMap(seed, N, half).H);
    ok(h === PIN[seed], `village seed ${seed}: height hash ${h} equals the pin ${PIN[seed]}`);
  }
}

console.log(`layout-arena: ${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
