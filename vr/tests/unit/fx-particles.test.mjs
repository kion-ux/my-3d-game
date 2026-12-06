// Node unit test for the CPU particle system (no browser/WebGL): every type and burst preset spawns finite
// particles, colour overrides work, the pool is capped, particles die below terrain / settle, and everything
// recycles to 0. Also reports update cost for ~1000 live particles (desktop Node, not Quest).
// Run: timeout 60 node tests/unit/fx-particles.test.mjs
import * as THREE from 'three';
import { Particles, PARTICLE_TYPES, BURST_PRESETS } from '../../src/fx/Particles.js';

let fails = 0;
const ok = (c, m) => { if (!c) { console.log(`FAIL ${m}`); fails++; } };

const terrain = { waterLevel: -5, version: 0, heightAt: (x, z) => 0, isWater: () => false };
const game = { quality: { maxParticles: 1400 }, qualityName: 'quest', terrain, worldFX: { wind: new THREE.Vector3(1, 0, 0) },
  rig: { head: new THREE.Vector3(0, 1.6, 6) }, time: { now: 0 }, warn: () => {}, reportError: (w, e) => { throw e; } };
const scene = new THREE.Scene();
const ps = new Particles(game);
ps.init(scene);
const pos = new THREE.Vector3(0, 1.2, 0);
const step = (sec, dt = 1 / 72) => { for (let t = 0; t < sec; t += dt) ps.update(dt); };

function allFinite() {
  for (const pool of [ps.add, ps.alpha, ps.solid]) {
    for (let i = 0; i < pool.n; i++) if (!Number.isFinite(pool.px[i] + pool.py[i] + pool.pz[i])) return false;
  }
  return true;
}

ok(ps.capacity === 1400, 'capacity from game.quality.maxParticles');
ok(scene.children.length === 3, 'three particle meshes (draw calls) added');
ok(scene.children.every((m) => m.frustumCulled === false), 'frustumCulled=false');
// perf: smoke/dust near the eye fade out and get a size cap (overdraw when the head is inside a plume)
ok(/vNear\s*=\s*smoothstep\(0\.2, 0\.7, -mvPosition\.z\)/.test(ps.alphaMaterial.vertexShader), 'billboard VS computes near-camera fade');
ok(/corner \*= min\(1\.0, 0\.6 \*/.test(ps.alphaMaterial.vertexShader), 'billboard VS caps apparent size near the camera');
ok(/a \*= vNear/.test(ps.alphaMaterial.fragmentShader) && /discard/.test(ps.alphaMaterial.fragmentShader), 'alpha FS fades + discards near the eye');

for (const ty of PARTICLE_TYPES) {
  ps.emit(ty, pos, 10, { dir: new THREE.Vector3(0, 1, 0), spread: 0.4, speed: [1, 3], size: [0.1, 0.2], life: [0.4, 0.8], color: 0xff00ff, gravity: 1, drag: 0.5 });
  ok(ps.count >= 10, `emit '${ty}' spawns`);
  ps.emit(ty, pos, 3, { speed: 2, size: 0.2, life: 0.5 });        // plain numbers accepted too
  step(0.1); ok(allFinite(), `emit '${ty}' finite`);
  ps.clear(); ok(ps.count === 0, 'clear() empties pools');
}
for (const pr of BURST_PRESETS) {
  ps.burst(pr, pos, 1);
  ok(ps.count > 0, `burst '${pr}' spawns`);
  ps.burst(pr, pos, 2.5, new THREE.Vector3(1, 0.3, 0), { color: 0x40ff80, color2: 0x204030 });
  step(0.2); ok(allFinite(), `burst '${pr}' finite`);
}
ps.burst('nope', pos); ps.emit('nope', pos, 5);                     // unknown: warn + no-op, never throw
step(12);
ok(ps.count === 0, `all particles recycled after 12 s (left ${ps.count})`);

// below-terrain behaviour: dust/smoke settle on ground, chips bounce and rest at or above the surface
ps.emit('chip', new THREE.Vector3(0, 0.5, 0), 40, { speed: [2, 4], life: [3, 3] });
step(1.5);
let minY = 1e9; for (let i = 0; i < ps.solid.n; i++) minY = Math.min(minY, ps.solid.py[i]);
ok(ps.solid.n > 0 && minY > -0.1, `chips rest on terrain (min y ${minY.toFixed(3)})`);
ps.clear();

// capacity
for (const ty of ['spark', 'smoke', 'chip']) ps.emit(ty, pos, 3000, { life: [20, 20] });
const s = ps.stats();
ok(s.total <= s.capacity && s.add <= ps.add.cap && s.alpha <= ps.alpha.cap && s.solid <= ps.solid.cap, `capped (${s.total}/${s.capacity})`);
ps.clear();

// perf: ~1000 live mixed particles
for (let k = 0; k < 12; k++) for (const p of ['explosion', 'smokePlume', 'stoneChips', 'splash', 'magicSparkle']) ps.burst(p, pos, 1);
for (const ty of ['ember', 'smoke', 'chip']) ps.emit(ty, pos, 150, { life: [30, 30] });
const live = ps.count;
const t0 = performance.now(); for (let i = 0; i < 300; i++) ps.update(1 / 600); const ms = (performance.now() - t0) / 300;
console.log(`perf: ${live} live particles, update ${ms.toFixed(3)} ms/frame (Node desktop)`);
ok(live >= 900, 'perf scenario ~1000 particles');
console.log(fails ? `FAILED (${fails})` : 'PASS fx-particles');
process.exit(fails ? 1 : 0);
