// Node unit test for the fire cellular automaton (no browser): grass burns, scorch rises, the fire
// grows then dies out, never crosses water, extinguish works, wind pushes the fire downwind.
// Run: timeout 60 node tests/unit/fire.test.mjs
import * as THREE from 'three';
import { Terrain } from '../../src/world/Terrain.js';
import { Fire } from '../../src/world/Fire.js';

let fails = 0;
const ok = (c, m) => { console.log(`${c ? 'ok  ' : 'FAIL'} ${m}`); if (!c) fails++; };

function makeGame(wind = new THREE.Vector3(1.2, 0, 0.4)) {
  const game = { seed: 7, quality: { maxFlames: 240 }, qualityName: 'quest', time: { now: 0 }, reportError: (w, e) => { throw e; },
    worldFX: { wind }, combatants: () => [], rig: { head: new THREE.Vector3(0, 1.6, 0) } };
  const t = new Terrain(game);
  t._buildMesh();                       // visual buffers only (no physics needed)
  game.terrain = t;
  t.generate(t.defaultGenerator(7));
  t.update = function () { const d = this._dirty; if (d.x1 >= 0) { this._refreshRegion(Math.max(0, d.x0), Math.max(0, d.z0), Math.min(this.N - 1, d.x1), Math.min(this.N - 1, d.z1)); for (const fn of this.listeners) fn(d.x0, d.z0, d.x1, d.z1); d.x0 = d.z0 = 1e9; d.x1 = d.z1 = -1; } };
  t.update();
  const fire = new Fire(game);
  fire.init(new THREE.Scene());
  game.fire = fire;
  return { game, t, fire };
}

function run(game, fire, seconds, dt = 1 / 30, onStep) {
  for (let s = 0; s < seconds / dt; s++) { game.time.now += dt; game.terrain.update(); fire.update(dt); onStep && onStep(); }
}

// --- 1: fire on grass west of the river grows, then dies; consumes grass, scorches, does not cross
{
  const { game, t, fire } = makeGame();
  // find the river (water) along z = 0 and a grass cell 8 m west of it
  let riverX = null;
  for (let x = 0; x < 60; x += 0.5) if (t.isWater(x, 0)) { riverX = x; break; }
  ok(riverX !== null, `river found at x=${riverX}`);
  const pos = new THREE.Vector3(riverX - 7, 0, 0); pos.y = t.heightAt(pos.x, pos.z);
  const i0 = t.indexAt(pos.x, pos.z);
  const g0 = t.grass[i0];
  let farSide = 0;
  for (let x = riverX; x < 64; x++) if (!t.isWater(x, 0)) { farSide = x; break; }
  const n = fire.ignite(pos, 2, 1, { id: 'owner' });
  ok(n > 0, `ignite lit ${n} cells`);
  let peak = 0, peakT = 0, tt = 0, crossed = false;
  run(game, fire, 14, 1 / 30, () => {
    tt += 1 / 30;
    if (fire.burningCount > peak) { peak = fire.burningCount; peakT = tt; }
    for (let k = 0; k < fire.activeCount; k++) { const i = fire.active[k]; if (t.xOf(i % t.N) >= farSide && fire.phase[i]) crossed = true; }
  });
  console.log(`   peak ${peak} burning cells at ${peakT.toFixed(1)} s; after 14 s: burning ${fire.burningCount}, smoulder ${fire.smoulderCount}, active ${fire.activeCount}`);
  ok(peak > 30, 'fire spread (peak > 30 cells)');
  ok(fire.burningCount < peak * 0.5, 'fire died down');
  ok(t.grass[i0] < g0 * 0.2, `grass consumed at ignition (${g0.toFixed(2)} -> ${t.grass[i0].toFixed(2)})`);
  ok(t.scorch[i0] > 0.5, `scorch raised (${t.scorch[i0].toFixed(2)})`);
  ok(!crossed, 'fire never crossed the river');
  run(game, fire, 12);
  ok(fire.activeCount === 0, `all fire gone eventually (active ${fire.activeCount})`);
}

// --- 2: wind pushes the fire downwind; extinguish; no fuel => no fire unless intensity >= 1
{
  const { game, t, fire } = makeGame(new THREE.Vector3(0, 0, 3));
  const pos = new THREE.Vector3(-30, 0, -20); pos.y = t.heightAt(pos.x, pos.z);
  fire.ignite(pos, 1.5, 1, null);
  let minZ = 1e9, maxZ = -1e9;
  run(game, fire, 8, 1 / 30, () => {
    for (let k = 0; k < fire.activeCount; k++) { const i = fire.active[k]; const z = t.zOf((i / t.N) | 0); minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z); }
  });
  console.log(`   wind +z: burnt z range ${minZ - pos.z} .. ${maxZ - pos.z}`);
  ok(maxZ - pos.z > (pos.z - minZ) * 1.5, 'fire runs further downwind');
  ok(fire.activeCount > 0, 'still burning before extinguish');
  fire.extinguish(new THREE.Vector3(pos.x, 0, pos.z), 60);
  ok(fire.burningCount >= 0 && fire.intensityAt(pos.x, maxZ) === 0, 'extinguish clears intensity');
  run(game, fire, 0.5);
  ok(fire.activeCount === 0, 'extinguish removed every cell');
  // bare ground: low intensity does nothing, intensity 1 lights magic fire briefly
  const wx = -64 + 28 + 2, bare = new THREE.Vector3(wx, 0, 30);
  let found = null;
  for (let x = -60; x < 60 && !found; x++) for (let z = -60; z < 60; z++) { const i = t.indexAt(x, z); if (t.grass[i] === 0 && !t.isWater(x, z) && t.wet[i] < 0.3) { found = new THREE.Vector3(x, t.h[i], z); break; } }
  void bare;
  ok(!!found, 'found bare dry ground');
  ok(fire.ignite(found, 1, 0.5) === 0, 'no fuel + intensity 0.5 => no fire');
  ok(fire.ignite(found, 1, 1) > 0, 'intensity 1 => magic fire on bare ground');
  run(game, fire, 0.3);
  ok(fire.burningCount > 0, 'magic fire burns');
  run(game, fire, 6);
  ok(fire.burningCount === 0, 'magic fire dies out');
  fire.enabled = false;
  const p2 = new THREE.Vector3(-20, 0, 20); p2.y = t.heightAt(p2.x, p2.z);
  const n2 = fire.ignite(p2, 1, 1);
  run(game, fire, 3);
  let lit = 0; for (let k = 0; k < fire.activeCount; k++) if (fire.phase[fire.active[k]]) lit++;
  ok(fire.activeCount <= n2, `enabled=false: no spread (${fire.activeCount} <= ${n2})`);
  fire.clear();
  ok(fire.activeCount === 0 && fire.burningCount === 0, 'clear()');
}

console.log(fails ? `FAIL fire.test (${fails})` : 'PASS fire.test');
process.exit(fails ? 1 : 0);
