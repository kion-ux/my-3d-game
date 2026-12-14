// Unit tests for src/gore/blood.js (G5): token bucket, bleed emitter scheduling (arterial pulses / venous drips),
// pool radius law / merging / expiry, the Blood module with a fake game (caps, levels, clear, stats, no allocation per
// frame) and the decal pool (quota, cover limit, handles, hygiene). Run: timeout 120 node --expose-gc tests/unit/gore-blood.test.mjs
import { TokenBucket, EmitterBank, PoolTable, Blood, BLOOD } from '../../src/gore/blood.js';
import { Decals, bakeDecalAtlas, ATLAS_W, ATLAS_H, CELL, KINDS } from '../../src/fx/Decals.js';
import { Gore } from '../../src/gore/Gore.js';
import * as THREE from 'three';

let failed = 0, passed = 0;
function check(cond, msg) { if (cond) passed++; else { failed++; console.error('  FAIL:', msg); } }
function section(name) { console.log(`- ${name}`); }
const near = (a, b, e) => Math.abs(a - b) <= e;

section('token bucket');
{
  const b = new TokenBucket(160, 1.2, 12);
  check(b.take(100) === 100 && b.take(100) === 60 && b.take(5) === 0, 'never grants more than the cap within the window');
  b.tick(0.6); check(b.take(10) === 0, 'still full after 0.6 s');
  b.tick(0.75); check(b.take(200) === 160, 'refilled 1.2..1.3 s after use');
  // continuous demand: tokens granted in any 1.2 s window <= cap
  const c = new TokenBucket(50, 1.2, 12); const hist = [];
  for (let f = 0; f < 72 * 10; f++) { c.tick(1 / 72); hist.push(c.take(3)); }
  let worst = 0; const W = Math.floor(1.2 * 72);
  for (let i = 0; i + W <= hist.length; i++) { let s = 0; for (let k = 0; k < W; k++) s += hist[i + k]; worst = Math.max(worst, s); }
  check(worst <= 50, `continuous demand stays within the cap per window (${worst})`);
}

section('emitter scheduling');
{
  const bank = new EmitterBank(12); bank.limit = 12;
  const s = bank.alloc(0.9, 5, 10, 0, 1);
  const pulses = []; let drips = 0, t = 0;
  for (let f = 0; f < 72 * 16; f++) { t += 1 / 72; bank.tick(1 / 72, (slot, mode, n, amp) => { if (mode === 0) pulses.push([t, n, amp]); else drips += n; }); }
  check(pulses.length >= 7 && pulses.length <= 9, `arterial: ~1.6 Hz pulses for 5 s (${pulses.length})`);
  const iv = pulses.slice(1).map((p, i) => p[0] - pulses[i][0]);
  check(iv.every((d) => near(d, 1 / 1.6, 0.03)), 'pulse interval 0.625 s');
  check(pulses[0][2] > pulses[pulses.length - 1][2] && near(pulses[pulses.length - 1][2], Math.exp(-pulses[pulses.length - 1][0] / 2.5), 0.05), 'amplitude decays exp(-t/2.5)');
  check(pulses.filter((p) => p[0] >= 2).length >= 1 && pulses[0][1] >= 5, 'pulses still at >= 2 s, first pulse 5..8 drops');
  check(drips >= 9 && drips <= 11, `then 1 drip/s for 10 s (${drips})`);
  check(!bank.active[s], 'emitter ends after life + drip');
  // venous
  const v = new EmitterBank(4); v.limit = 4; v.alloc(0.4, 6, 0, 0, 1);
  let vd = 0; for (let f = 0; f < 72 * 8; f++) v.tick(1 / 72, (sl, mode, n) => { vd += n; });
  check(vd >= 10 && vd <= 18, `venous: decaying drips over 6 s (${vd})`);
  // limit + steal oldest + handles
  const L = new EmitterBank(12); L.limit = 3;
  const a = L.alloc(0.9, 5, 0); L.tick(0.5, () => {}); const b = L.alloc(0.9, 5, 0); const c = L.alloc(0.9, 5, 0); const d = L.alloc(0.9, 5, 0);
  check(L.count === 3 && d === a, 'limit respected, the oldest slot is reused');
  const h = L.handle(b); check(L.slotOf(h) === b, 'handle resolves'); L.stop(b); check(L.slotOf(h) === -1, 'stale handle after stop');
  const Z = new EmitterBank(4); Z.limit = 0; check(Z.alloc(0.9, 5, 0) === -1, 'limit 0: no emitter');
}

section('pools');
{
  check(near(PoolTable.target(0.25, 0.6), 0.18, 0.001) && near(PoolTable.target(1.5, 0.6), 0.441, 0.002), 'radius law 0.36 sqrt(L)');
  check(PoolTable.target(10, 0.6) === 0.6 && PoolTable.target(10, 0.8) === 0.8, 'rMax standard / max');
  check(near(PoolTable.target(1, 0.6, 0.7), 0.252, 0.001), 'soak x0.7');
  const P = new PoolTable(14); P.limit = 6; P.rMax = 0.6;
  const r1 = { i: P.add(0, 0, 0, 0.3, 0, 60), fresh: P.fresh }; const r2 = { i: P.add(0.3, 0, 0.2, 0.4, 1, 60), fresh: P.fresh };
  check(r1.fresh && !r2.fresh && r2.i === r1.i && near(P.L[r1.i], 0.7, 1e-6), 'source within 0.5 m feeds the existing pool');
  const r3 = { i: P.add(2, 0, 0, 0.1, 2, 60), fresh: P.fresh }; check(r3.fresh && r3.i !== r1.i, 'far source opens a new pool');
  let t = 0; while (t < 10) { P.grow(1 / 72); t += 1 / 72; }
  check(P.r[r1.i] >= 0.29 && P.r[r1.i] <= PoolTable.target(0.7, 0.6) + 1e-3, `grows to its target within 10 s (${P.r[r1.i].toFixed(3)})`);
  check(near(P.litresNear(0, 0, 0, 0.1), 0.7, 1e-5), 'litresNear');
  const Q = new PoolTable(14); Q.limit = 6; for (let k = 0; k < 10; k++) Q.add(10 + k * 3, 0, 0, 0.1, 3 + k, 60);
  check(Q.count === 6 && Q.born.filter((b, i) => Q.used[i]).every((b) => b >= 7), 'pool limit recycles the oldest');
  const N = new PoolTable(4); N.limit = 4; check(N.add(0, 0, 0, 1, 0, 60, false) === -1, 'no new pools when not allowed (perf guard)');
}

section('decal atlas + pool');
{
  const t0 = performance.now(); const A = bakeDecalAtlas(); const ms = performance.now() - t0;
  check(A.length === ATLAS_W * ATLAS_H * 4, 'atlas size');
  console.log(`  atlas bake ${ms.toFixed(1)} ms`);
  for (let cell = 0; cell < 6; cell++) {
    let cov = 0, border = 0; const cx = (cell % 4) * CELL, cy = Math.floor(cell / 4) * CELL;
    for (let y = 0; y < CELL; y++) for (let x = 0; x < CELL; x++) {
      const v = A[((cy + y) * ATLAS_W + cx + x) * 4];
      if (v > 128) cov++;
      if ((x === 0 || y === 0 || x === CELL - 1 || y === CELL - 1) && v > 0) border++;
    }
    const f = cov / (CELL * CELL);
    check(f > 0.05 && f < 0.75, `cell ${cell} coverage ${(f * 100).toFixed(1)} %`);
    check(border === 0, `cell ${cell} transparent border`);
  }
  check(bakeDecalAtlas().every((v, i) => v === A[i]), 'deterministic');
  const D = new Decals({ qualityName: 'quest' });
  check(D.cap === 112, 'quest pool 112');
  const up = new THREE.Vector3(0, 1, 0);
  const hs = []; for (let i = 0; i < 60; i++) hs.push(D.add('blood_splat_a', new THREE.Vector3(i, 0, 0), up, { radius: 0.1, quota: 48, life: 45 }));
  check(D.count('blood') === 48 && D.n === 48, 'blood quota recycles the oldest');
  check(!D.alive(hs[0]) && D.alive(hs[59]), 'oldest handle stale, newest alive');
  let dropped = 0; for (let i = 0; i < 6; i++) if (D.add('blood_splat_c', new THREE.Vector3(100, 0, 0), up, { radius: 0.1, quota: 48, maxCover: 3 }) < 0) dropped++;
  check(dropped === 3, `at most 3 overlapping marks (${dropped} dropped)`);
  const host = { position: new THREE.Vector3(5, 0, 5), alive: true };
  const hh = D.add('blood_splat_b', new THREE.Vector3(5, 0, 5), up, { radius: 0.1, host, quota: 60 });
  host.position.x += 0.3;
  for (let i = 0; i < 30; i++) D.update(1 / 72);
  check(!D.alive(hh), 'mark on a moved host removed');
  const ter = { heightAt: () => 0 };
  const E = new Decals({ qualityName: 'low', terrain: ter });
  const gh = E.add('blood_pool', new THREE.Vector3(0, 0, 0), up, { radius: 0.3, ground: true, quota: 24 });
  E.update(1 / 72); check(E.alive(gh), 'ground mark stays');
  ter.heightAt = () => -1; E.update(1 / 72); check(!E.alive(gh), 'ground mark removed when the terrain under it is edited');
  const eh = E.add('blood_splat_a', new THREE.Vector3(0, 0, 0), up, { radius: 0.1, life: 1, quota: 24 });
  for (let i = 0; i < 80; i++) E.update(1 / 72);
  check(!E.alive(eh) && E.n === 0, 'expired mark removed');
  E.add('blood_drip', new THREE.Vector3(0, 0, 0), up, { quota: 0 }); check(E.n === 0, 'quota 0 -> nothing');
  check(Object.keys(KINDS).length === 6, '6 blood kinds');
}

section('Blood module with a fake game');
{
  const emitted = [];
  const particles = { bloodCount: 0, emit(type, pos, n) { emitted.push([type, n]); this.bloodCount += n; }, burst() {}, clearType(t) { this.bloodCount = 0; } };
  const game = { settings: { gore: 'standard' }, qualityName: 'quest', particles, events: null, time: { now: 0 }, terrain: { heightAt: () => 0, normalAt: (x, z, o) => o.set(0, 1, 0), isWater: () => false } };
  const gore = new Gore(game); gore.init();
  const bl = gore.modules.blood;
  check(bl instanceof Blood, 'blood module registered');
  check(bl.bucket.cap === gore.caps.bloodParticles && bl.bank.limit === gore.caps.emitters, 'caps applied');
  // stress: bursts every frame for 5 s; drops granted per 1.2 s window <= cap
  let granted = 0, worst = 0; const win = [];
  for (let f = 0; f < 72 * 5; f++) {
    const before = bl.counters.emitted;
    gore.bleedAt(new THREE.Vector3(0, 1, 0), new THREE.Vector3(1, 0, 0), 1);
    gore.update(1 / 72);
    win.push(bl.counters.emitted - before); if (win.length > 86) win.shift();
    worst = Math.max(worst, win.reduce((a, b) => a + b, 0));
  }
  check(worst <= gore.caps.bloodParticles, `stress: drops per 1.2 s <= cap ${gore.caps.bloodParticles} (${worst})`);
  // emitters: at most caps.emitters
  for (let i = 0; i < 30; i++) gore.bleedFrom(null, new THREE.Vector3(i, 1, 0), new THREE.Vector3(0, 1, 0), { flow: 0.9 });
  check(gore.stats().emitters === gore.caps.emitters, `emitters capped (${gore.stats().emitters})`);
  // a pool fed again from above keeps its decal (regression: a merge used to drop the handle)
  {
    gore.clear('blood');
    const P = bl.pools;
    const i = bl.pool(new THREE.Vector3(9, 0, 9), 0.4); const h = P.handle[i];
    bl.pool(new THREE.Vector3(9.2, 1.5, 9), 0.3); bl.pool(new THREE.Vector3(9, 0.2, 9.1), 0.3);
    for (let f = 0; f < 72 * 4; f++) gore.update(1 / 72);
    check(i >= 0 && h >= 0 && P.handle[i] === h && bl.decals.alive(h) && P.vis[i] === 1 && P.count === 1, 'merged pool keeps its decal');
    check(P.r[i] > 0.3 && Math.abs(bl.decals.rad[h % 4096] - P.r[i]) < 1e-6, `pool decal follows the radius (${P.r[i].toFixed(3)})`);
    gore.clear('blood');
  }
  // pools exist virtually at every level
  const pi = gore.pool(new THREE.Vector3(3, 0, 3), 0.5);
  check(gore.bloodNear(new THREE.Vector3(3, 0, 3), 0.5) >= 0.5, 'bloodNear');
  check(near(gore.consume(new THREE.Vector3(3, 0, 3), 0.5, 0.2), 0.2, 1e-6) && near(gore.bloodNear(new THREE.Vector3(3, 0, 3), 0.5), 0.3, 1e-5), 'consume');
  // no allocation per frame with emitters running
  if (global.gc) {
    const realEmit = particles.emit; particles.emit = function (type, pos, n) { this.bloodCount += n; };   // the fake sink must not allocate
    for (let i = 0; i < 6; i++) gore.bleedFrom(null, new THREE.Vector3(i, 1, 0), new THREE.Vector3(0, 1, 0), { flow: 0.9, life: 1e6 });
    for (let i = 0; i < 2000; i++) gore.update(1 / 72);
    global.gc(); const h0 = process.memoryUsage().heapUsed;
    for (let i = 0; i < 10000; i++) gore.update(1 / 72);
    global.gc(); const dh = process.memoryUsage().heapUsed - h0;
    check(dh < 64 * 1024, `10,000 updates allocate nothing (heap delta ${(dh / 1024).toFixed(1)} KB)`);
    particles.emit = realEmit;
  } else console.log('  (run with --expose-gc for the allocation check)');
  // clear
  gore.clear('blood');
  const st = gore.stats();
  check(st.emitters === 0 && st.decals === 0 && st.pools === 0 && st.blood === 0 && st.poolLitres === 0, 'clear(blood) empties everything');
  // off / magic: no particles, no decals, no emitters
  for (const lv of ['off', 'magic']) {
    gore.setLevel(lv); emitted.length = 0;
    gore.bleedAt(new THREE.Vector3(0, 1, 0), null, 2);
    const h = gore.bleedFrom(null, new THREE.Vector3(0, 1, 0), null, { flow: 0.9 });
    gore.splat(new THREE.Vector3(0, 0, 0), new THREE.Vector3(0, 1, 0), 0.2);
    for (let i = 0; i < 200; i++) gore.update(1 / 72);
    const s2 = gore.stats();
    check(emitted.length === 0 && h === -1 && s2.decals === 0 && s2.emitters === 0, `${lv}: no blood particles, emitters or decals`);
    gore.pool(new THREE.Vector3(7, 0, 7), 0.4);
    check(gore.bloodNear(new THREE.Vector3(7, 0, 7), 0.5) >= 0.4 && gore.stats().pools === 0, `${lv}: pools are litres only (not drawn)`);
  }
  // max: more blood per hit
  gore.setLevel('standard'); let n0 = 0; for (let i = 0; i < 40; i++) { emitted.length = 0; bl.bucket.reset(); gore.bleedAt(new THREE.Vector3(0, 1, 0), null, 1); n0 += emitted.reduce((a, e) => a + (e[0] === 'blood' ? e[1] : 0), 0); }
  gore.setLevel('max'); let n1 = 0; for (let i = 0; i < 40; i++) { emitted.length = 0; bl.bucket.reset(); gore.bleedAt(new THREE.Vector3(0, 1, 0), null, 1); n1 += emitted.reduce((a, e) => a + (e[0] === 'blood' ? e[1] : 0), 0); }
  check(n1 > n0 * 1.35, `max: ~1.6x drops per hit (${n0} -> ${n1})`);
  check(BLOOD.arterial.max > BLOOD.arterial.standard && BLOOD.poolLife.max === 120 && BLOOD.splatLife.standard === 45, 'level lifetimes');
}

console.log(`gore-blood: ${passed} passed, ${failed} failed`);
process.exit(failed ? 1 : 0);
