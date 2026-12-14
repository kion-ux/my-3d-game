// Node unit test for the terrain destruction limits (SB9, sandbox.md 2.7.2 / 2.7.4 / 2.7.6):
// ten craters at one point stop at base - maxDig; editDepth + strata soil; slope pass bound 2.4 m; returned volume
// equals the height sum; raise limit; restore() returns the exact original surface; the layout's info.maxDig is
// honoured; after a collider rebuild resting pieces outside the edited box sleep again (step cost) while pieces at
// the crater wake and fall in.
// Run: timeout 120 node tests/unit/terrain-limits.test.mjs
import * as THREE from 'three';
import { applyWorldProfile } from '../../src/core/config.js';
import { Terrain, SOIL, DIG } from '../../src/world/Terrain.js';
import { Physics, RAPIER } from '../../src/physics/Physics.js';

let fails = 0, passes = 0;
const ok = (c, m) => { if (c) passes++; else { fails++; console.log(`FAIL ${m}`); } if (process.env.VERBOSE) console.log(`${c ? 'ok  ' : 'FAIL'} ${m}`); };

applyWorldProfile('classic');
const game = { seed: 7, quality: { grassDensity: 0.7 }, qualityName: 'quest', time: { now: 0 }, reportError: (w, e) => { throw e; },
  events: { on() {} }, pieces: null, rig: { head: new THREE.Vector3(0, 1.6, 0) } };
game.physics = new Physics(game);
await game.physics.init();
const ph = game.physics;
const t = new Terrain(game);
game.terrain = t;
t.init(new THREE.Scene());
// gentle terrain: flat grass at y 2 with a sand patch at x < -20 and a slope in z > 30
t.generate((x, z, out) => { out.h = 2 + (z > 30 ? (z - 30) * 0.3 : 0); out.soil = x < -20 ? SOIL.SAND : SOIL.GRASS; out.grass = 1; });
t.update();
const base0 = Float32Array.from(t.base);
const N = t.N;
const at = (x, z) => t.indexAt(x, z);

// ---- 1. ten craters at one point stop at exactly base - 5 m
ok(t.digLimit() === DIG.maxDig && DIG.maxDig === 5, `default dig limit 5 m (${t.digLimit()})`);
const ic = at(0, 0);
for (let k = 0; k < 10; k++) t.crater(0, 0, 6, 2.2, { scorch: 0.5 });
ok(Math.abs(t.h[ic] - (t.base[ic] - 5)) < 1e-5, `10 meteors stop at base - 5.00 m (depth ${(t.base[ic] - t.h[ic]).toFixed(4)})`);
let minDiff = Infinity;
for (let i = 0; i < t.h.length; i++) minDiff = Math.min(minDiff, t.h[i] - t.base[i]);
ok(minDiff >= -5 - 1e-5, `no cell below base - 5 (${minDiff.toFixed(4)})`);
ok(t.editDepth[ic] === 50, `editDepth at the centre = 50 dm (${t.editDepth[ic]})`);
ok(t.soil[ic] === SOIL.ROCK, 'bottom of a 5 m pit is ROCK (bedrock)');
// strata ring: find cells dug 0.8..2 m -> SUBSOIL, < 0.8 m (from grass) -> DIRT
let sub = 0, subOk = 0, dirtOk = true, edOk = true;
for (let i = 0; i < t.h.length; i++) {
  const d = t.base[i] - t.h[i];
  if (Math.abs(t.editDepth[i] - (d > 0 ? Math.min(255, Math.round(d * 10)) : 0)) > 0) edOk = false;
  if (d >= 0.8 && d < 2) { sub++; if (t.soil[i] === SOIL.SUBSOIL) subOk++; }
  if (d > 0.05 && d < 0.8 && t.soil[i] !== SOIL.DIRT) dirtOk = false;
}
ok(edOk, 'editDepth = round(dug m x 10) on every cell');
ok(sub > 0 && subOk === sub, `cells dug 0.8..2 m are SUBSOIL (${subOk}/${sub})`);
ok(dirtOk, 'shallow dug grass cells are DIRT');
// ---- 2. slope pass bound
const x0 = Math.floor(t.ix(-12)), x1 = Math.ceil(t.ix(12));
ok(t.maxStep(x0, x0, x1, x1) <= DIG.slope + 1e-4, `slope after stacked craters <= 2.4 m (${t.maxStep(x0, x0, x1, x1).toFixed(3)})`);
// narrow deep craters stacked: a needle pit would be > 2.4 m per cell without the pass
for (let k = 0; k < 6; k++) t.crater(20, -10, 1.2, 3);
const nx0 = Math.floor(t.ix(16)), nx1 = Math.ceil(t.ix(24)), nz0 = Math.floor(t.iz(-14)), nz1 = Math.ceil(t.iz(-6));
ok(t.maxStep(nx0, nz0, nx1, nz1) <= DIG.slope + 1e-4, `narrow stacked pit slope <= 2.4 (${t.maxStep(nx0, nz0, nx1, nz1).toFixed(3)})`);
for (let k = 0; k < 8; k++) t.raise(-30, -40, 1.5, 4);
const rx0 = Math.floor(t.ix(-34)), rx1 = Math.ceil(t.ix(-26)), rz0 = Math.floor(t.iz(-44)), rz1 = Math.ceil(t.iz(-36));
ok(t.maxStep(rx0, rz0, rx1, rz1) <= DIG.slope + 1e-4, `stacked raise needle slope <= 2.4 (${t.maxStep(rx0, rz0, rx1, rz1).toFixed(3)})`);
let maxUp = -Infinity;
for (let i = 0; i < t.h.length; i++) maxUp = Math.max(maxUp, t.h[i] - t.base[i]);
ok(maxUp <= DIG.maxRaise + 1e-5, `raise limit base + 6 m (${maxUp.toFixed(3)})`);
// ---- 3. returned volume = height sum (fresh spot)
{
  const before = Float32Array.from(t.h);
  const v = t.crater(-40, 10, 3, 0.8, {});
  let s = 0;
  for (let i = 0; i < t.h.length; i++) if (before[i] > t.h[i]) s += before[i] - t.h[i];
  ok(v > 0 && Math.abs(v - s * t.cell * t.cell) < 1e-3, `crater volume ${v.toFixed(3)} = height sum ${s.toFixed(3)}`);
  const i = at(-40, 10);
  ok(t.soil[i] === SOIL.SAND, 'sand keeps SAND when dug < 0.8 m');
  const b2 = Float32Array.from(t.h);
  const tv = t.trench(-45, 20, -35, 20, 0.5, 0.6);
  let s2 = 0;
  for (let k = 0; k < t.h.length; k++) if (b2[k] > t.h[k]) s2 += b2[k] - t.h[k];
  ok(tv > 0 && Math.abs(tv - s2) < 1e-3, `trench volume ${tv.toFixed(3)} = height sum ${s2.toFixed(3)}`);
}
// ---- 4. layout maxDig is honoured, terrain.maxDig overrides it
game.worldgen = { layoutInfo: { maxDig: 1.2 } };
ok(t.digLimit() === 1.2, 'layout info.maxDig read');
for (let k = 0; k < 5; k++) t.crater(40, 40, 3, 2);
const i40 = at(40, 40);
ok(Math.abs(t.base[i40] - t.h[i40] - 1.2) < 1e-5, `layout limit 1.2 m (${(t.base[i40] - t.h[i40]).toFixed(4)})`);
t.maxDig = 3; ok(t.digLimit() === 3, 'terrain.maxDig overrides the layout');
t.maxDig = null; game.worldgen = null;
// ---- 5. restore() = exact original surface, editDepth cleared
t.restore();
let same = true;
for (let i = 0; i < t.h.length; i++) if (t.h[i] !== base0[i]) { same = false; break; }
ok(same, 'restore() returns the exact original heights');
ok(t.editDepth.every((v) => v === 0), 'restore() clears editDepth');
t.update();
ph.step(1 / 72);

// ---- 6. re-sleep after a collider rebuild (node benchmark, sandbox.md 2.7.6)
// 300 resting boxes in a 15 x 20 grid around (0, -40); one probe box at (30, 20) where the crater will be.
const dyn = [];
const mkBox = (x, z) => {
  const y = t.heightAt(x, z) + 0.2;
  const b = ph.createBody(RAPIER.RigidBodyDesc.dynamic().setTranslation(x, y, z));
  ph.world.createCollider(RAPIER.ColliderDesc.cuboid(0.2, 0.2, 0.2).setFriction(0.9), b);
  const p = { body: b, position: new THREE.Vector3(x, y, z), radius: 0.35, alive: true, fading: false };
  dyn.push(p);
  return p;
};
for (let a = 0; a < 15; a++) for (let c = 0; c < 20; c++) mkBox(-14 + a * 2, -50 + c * 1.0 + (a % 2) * 0.3);
const probe = mkBox(30, 20);
const syncPos = () => { for (const p of dyn) { const q = p.body.translation(); p.position.set(q.x, q.y, q.z); } };
for (let k = 0; k < 400; k++) ph.step(1 / 72);
syncPos();
const sleeping = () => dyn.reduce((n, p) => n + (p.body.isSleeping() ? 1 : 0), 0);
ok(sleeping() === 301, `all boxes asleep before the edit (${sleeping()}/301)`);
const timeStep = (n = 5) => { let best = Infinity; for (let k = 0; k < n; k++) { const s = performance.now(); ph.step(1 / 72); best = Math.min(best, performance.now() - s); } return best; };
const idle = timeStep(10);
// a) without re-sleep (no piece list): every resting box wakes
game.pieces = null;
t.crater(30, 20, 3, 0.8); t.update();
const tNo0 = timeStep(1); game.time.now += 1 / 72; t.update();
const wakeAll = 301 - sleeping();
const tNo = timeStep(1);
for (let k = 0; k < 400; k++) ph.step(1 / 72);
syncPos();
// b) with re-sleep
game.pieces = { dyn };
const py0 = probe.body.translation().y;
t.crater(30, 20, 3, 0.8); t.update();
const tYes0 = timeStep(1); game.time.now += 1 / 72; t.update();     // the step after the rebuild wakes; update re-sleeps
const awakeAfter = 301 - sleeping();
const tYes = timeStep(1);
ok(wakeAll > 250, `without re-sleep the rebuild wakes the rubble field (${wakeAll} awake)`);
ok(awakeAfter === 1 && !probe.body.isSleeping(), `with re-sleep only the box at the crater is awake (${awakeAfter})`);
ok(t.stats.resleep === 300, `re-slept 300 (${t.stats.resleep})`);
console.log(`  step: idle ${idle.toFixed(3)} ms | first step after the rebuild (new contact pairs) ${tNo0.toFixed(3)} / ${tYes0.toFixed(3)} ms | next step: no re-sleep ${tNo.toFixed(3)} ms, re-sleep ${tYes.toFixed(3)} ms`);
ok(tYes < 0.6 && tYes < tNo, `next step after a crater with 300 resting boxes outside the edit < 0.6 ms (${tYes.toFixed(3)} ms)`);
for (let k = 0; k < 200; k++) ph.step(1 / 72);
const py1 = probe.body.translation().y, gy = t.heightAt(30, 20);
ok(py1 < py0 - 0.3 && py1 > gy - 0.05, `the box at the crater fell in and rests on the new floor (y ${py0.toFixed(2)} -> ${py1.toFixed(2)}, ground ${gy.toFixed(2)})`);
// pieces outside never moved
let moved = 0;
for (const p of dyn) if (p !== probe && p.body.translation().y < p.position.y - 0.05) moved++;
ok(moved === 0, `no resting box fell through or jittered (${moved})`);

console.log(`terrain-limits: ${passes} passed, ${fails} failed`);
process.exit(fails ? 1 : 0);
