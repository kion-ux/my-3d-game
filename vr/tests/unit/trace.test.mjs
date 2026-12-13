// Unit tests for the traced cut math (src/magic/trace.js: ゆびでなぞる切断). Run: node tests/unit/trace.test.mjs
import assert from 'node:assert/strict';
import * as THREE from 'three';
import {
  TRACE, PS, Stroke, StrokeBuilder, quantDir, dequantDir, simplifyDirs, encodeStroke, decodeStrokes, buildPanels,
  panelF, panelSD, panelHitVerts, panelHitSphere, panelHitCapsule, panelRegion, panelClampFar, costOf, cooldownOf, angForCost,
  traceThreat, TraceCut, traceStats,
} from '../../src/magic/trace.js';
import { sanitizeExtra, encode, MAX_MSG } from '../../src/net/protocol.js';

let n = 0;
const test = (name, fn) => { fn(); n++; console.log(`ok - ${name}`); };
const MAXP = TRACE.STROKES_MAX * (TRACE.PTS_MAX - 1);
const DEG = Math.PI / 180;

/** Stroke from yaw/pitch degree pairs (world: yaw 0 = -Z, positive yaw = +X), eye E, near d0. */
function strokeOf(E, d0, pts) {
  const s = new Stroke();
  s.E[0] = E[0]; s.E[1] = E[1]; s.E[2] = E[2]; s.d0 = d0;
  pts.forEach(([yaw, pitch], i) => {
    const a = yaw * DEG, b = pitch * DEG;
    quantDir(Math.sin(a) * Math.cos(b), Math.sin(b), -Math.cos(a) * Math.cos(b), s.q, i);
    dequantDir(s.q, i, s.u);
  });
  s.n = pts.length; s.measure();
  return s;
}
const angErr = (u, i, v) => Math.acos(Math.min(1, u[i * 3] * v.x + u[i * 3 + 1] * v.y + u[i * 3 + 2] * v.z));
/** Box (8 vertices) centred at c with half extents h. */
function box(c, h) {
  const v = new Float64Array(24);
  let i = 0;
  for (const sx of [-1, 1]) for (const sy of [-1, 1]) for (const sz of [-1, 1]) { v[i++] = c[0] + sx * h[0]; v[i++] = c[1] + sy * h[1]; v[i++] = c[2] + sz * h[2]; }
  return v;
}

test('quantised directions are within 1 mrad', () => {
  const q = new Int16Array(2), u = new Float64Array(3);
  let worst = 0;
  for (let i = 0; i < 2000; i++) {
    const d = new THREE.Vector3(Math.random() * 2 - 1, Math.random() * 1.8 - 0.9, Math.random() * 2 - 1).normalize();
    quantDir(d.x, d.y, d.z, q, 0); dequantDir(q, 0, u);
    worst = Math.max(worst, angErr(u, 0, d));
  }
  assert.ok(worst < 1.0e-3, `worst ${worst}`);
});

test('encode -> sanitizeExtra -> decode round trip (6 strokes x 30 points), size fits a cast message', () => {
  const strokes = [];
  for (let s = 0; s < 6; s++) {
    const pts = [];
    for (let j = 0; j < 30; j++) pts.push([-30 + j * 2 + s, 10 * Math.sin(j * 0.4 + s)]);
    strokes.push(strokeOf([1.2 + s * 0.1, 1.6, -3 + s * 0.05], 0.55, pts));
  }
  const O = [1.2, 1.6, -3];
  const extra = { tc: 1, k: strokes.map((s) => encodeStroke(s, O)) };
  const clean = sanitizeExtra(extra);
  assert.deepEqual(clean, extra);
  const msg = encode({ t: 'c', p: { s: 'rift', sd: 'right', o: O, d: [0, 0, -1], pw: 1, x: clean } });
  assert.ok(msg && msg.length < 3000 && msg.length < MAX_MSG, `message ${msg && msg.length}`);
  const out = []; for (let i = 0; i < 6; i++) out.push(new Stroke());
  // the decoder truncates at the cost cap, so compare the prefix it kept
  const cnt = decodeStrokes(clean.k, O, out);
  assert.ok(cnt >= 1);
  for (let s = 0; s < cnt; s++) {
    for (let a = 0; a < 3; a++) assert.ok(Math.abs(out[s].E[a] - strokes[s].E[a]) <= 0.006, 'eye');
    for (let j = 0; j < out[s].n; j++) for (let a = 0; a < 3; a++) assert.ok(Math.abs(out[s].u[j * 3 + a] - strokes[s].u[j * 3 + a]) < 1e-9);
  }
  let total = 0; for (let s = 0; s < cnt; s++) total += out[s].ang;
  assert.ok(total <= TRACE.ANG_MAX + 1e-9, `total ${total}`);
});

test('decodeStrokes never throws on garbage and rejects bad strokes', () => {
  const out = []; for (let i = 0; i < 6; i++) out.push(new Stroke());
  const O = [0, 1.6, 0];
  const good = [0, 0, 0, 50, 0, 0, 200, 0];
  const cases = [
    null, undefined, 'x', 42, {}, [null], [['a', 1, 2, 3, 4, 5, 6, 7]], [[NaN, 0, 0, 50, 0, 0, 200, 0]],
    [[1e9, 0, 0, 50, 0, 0, 200, 0]], [[0, 0, 0, 50, 0, 0]], [[0, 0, 0, 50, 0, 0, 200]], [[0, 0, 0, 50, 0.5, 0, 200, 0]],
    [[0, 0, 0, 50, 9999, 0, 200, 0]], [new Array(4 + 70 * 2).fill(0)], [[0, 0, 0, 50, 0, 0, 1, 0]],
  ];
  for (const k of cases) assert.equal(decodeStrokes(k, O, out), 0, JSON.stringify(k)?.slice(0, 60));
  assert.equal(decodeStrokes([good], ['a', 0, 0], out), 0);
  assert.equal(decodeStrokes(Array(9).fill(good), O, out), 6);
  // d0 clamped
  decodeStrokes([[0, 0, 0, 5000, 0, 0, 200, 0]], O, out);
  assert.equal(out[0].d0, TRACE.D0_MAX);
});

test('simplifyDirs: noisy straight line -> 2 points, arc within tolerance, zig-zag keeps its corners', () => {
  const N = 120, D = new Float64Array(N * 3), idx = new Int16Array(N), keep = new Uint8Array(N), stack = new Int16Array(N * 4);
  const eye = new THREE.Vector3(0, 1.6, 0), p = new THREE.Vector3();
  for (let i = 0; i < N; i++) {
    p.set(-0.15 + 0.3 * i / (N - 1) + (Math.random() - 0.5) * 0.002, 1.6 + 0.1 * i / (N - 1) + (Math.random() - 0.5) * 0.002, -0.5).sub(eye).normalize();
    D[i * 3] = p.x; D[i * 3 + 1] = p.y; D[i * 3 + 2] = p.z;
  }
  assert.equal(simplifyDirs(D, N, TRACE.RDP_TOL, idx, keep, stack), 2);
  // 90 deg arc
  for (let i = 0; i < N; i++) {
    const t = (i / (N - 1)) * Math.PI / 2, yaw = Math.sin(t) * 30 * DEG, pitch = Math.cos(t) * 30 * DEG - 15 * DEG;
    D[i * 3] = Math.sin(yaw) * Math.cos(pitch); D[i * 3 + 1] = Math.sin(pitch); D[i * 3 + 2] = -Math.cos(yaw) * Math.cos(pitch);
  }
  const m = simplifyDirs(D, N, TRACE.RDP_TOL, idx, keep, stack);
  assert.ok(m >= 4 && m <= TRACE.PTS_MAX, `arc ${m}`);
  // every original direction lies within ~tol of the polyline (chord distance)
  for (let i = 0; i < N; i++) {
    let best = Infinity;
    for (let k = 0; k + 1 < m; k++) {
      const a = idx[k], b = idx[k + 1];
      const ax = D[a * 3], ay = D[a * 3 + 1], az = D[a * 3 + 2], dx = D[b * 3] - ax, dy = D[b * 3 + 1] - ay, dz = D[b * 3 + 2] - az;
      const px = D[i * 3] - ax, py = D[i * 3 + 1] - ay, pz = D[i * 3 + 2] - az, L2 = dx * dx + dy * dy + dz * dz;
      const t = Math.max(0, Math.min(1, (px * dx + py * dy + pz * dz) / L2));
      best = Math.min(best, Math.hypot(px - dx * t, py - dy * t, pz - dz * t));
    }
    assert.ok(best <= TRACE.RDP_TOL * 1.05, `dev ${best / DEG} deg`);
  }
  // zig-zag (5 corners)
  const Z = 61;
  for (let i = 0; i < Z; i++) {
    const seg = Math.floor(i / 15), f = (i % 15) / 15, yaw = (-20 + i * (40 / (Z - 1))) * DEG, pitch = ((seg % 2 ? 1 - f : f) * 12 - 6) * DEG;
    D[i * 3] = Math.sin(yaw) * Math.cos(pitch); D[i * 3 + 1] = Math.sin(pitch); D[i * 3 + 2] = -Math.cos(yaw) * Math.cos(pitch);
  }
  const mz = simplifyDirs(D, Z, TRACE.RDP_TOL, idx, keep, stack);
  for (const c of [0, 15, 30, 45, 60]) assert.ok(Array.from(idx.slice(0, mz)).some((j) => Math.abs(j - c) <= 1), `corner ${c}`);
});

test('panels: inward half-planes, near / far chords, shared side rays, degenerate skipped', () => {
  const s = strokeOf([0, 1.6, 0], 0.5, [[-20, 0], [0, 5], [0, 5.05], [20, 0]]);
  const P = new Float64Array(MAXP * PS), range = new Int16Array(12);
  const np = buildPanels([s], 1, 40, P, range);
  // [0,5] -> [0,5.05] is 0.05 deg: skipped
  assert.equal(np, 2);
  assert.equal(range[0], 0); assert.equal(range[1], 2);
  const f = new Float64Array(4), E = new THREE.Vector3(0, 1.6, 0), p = new THREE.Vector3(), mid = new THREE.Vector3();
  // bisector point at 10 m: inside
  mid.set(P[13], P[14], P[15]);
  p.copy(E).addScaledVector(mid, 10);
  assert.ok(panelF(P, 0, p.x, p.y, p.z, f) > 0, `inside ${f}`);
  assert.ok(Math.abs(panelSD(P, 0, p.x, p.y, p.z)) < 1e-9);
  // before the near chord / beyond the far chord
  p.copy(E).addScaledVector(mid, 0.2); panelF(P, 0, p.x, p.y, p.z, f); assert.ok(f[2] < 0);
  p.copy(E).addScaledVector(mid, 45); panelF(P, 0, p.x, p.y, p.z, f); assert.ok(f[3] < 0);
  // shared side ray: f2 of panel 0 == f1 of panel 1 == 0 on the ray, and opposite elsewhere
  const r = new THREE.Vector3(s.u[3], s.u[4], s.u[5]);
  p.copy(E).addScaledVector(r, 12);
  const f0 = new Float64Array(4), f1 = new Float64Array(4);
  panelF(P, 0, p.x, p.y, p.z, f0); panelF(P, 1, p.x, p.y, p.z, f1);
  assert.ok(Math.abs(f0[1]) < 1e-9 && Math.abs(f1[0]) < 1e-9);
  // ward clamp
  panelClampFar(P, 0, 8);
  p.copy(E).addScaledVector(mid, 10); panelF(P, 0, p.x, p.y, p.z, f); assert.ok(f[3] < 0);
});

test('panelHitVerts: straddling box inside, outside a side ray, a half lying on the plane (idempotent)', () => {
  // horizontal stroke at eye height from yaw -10 to +10 deg: a vertical-ish plane? no: a horizontal panel (n = up)
  const s = strokeOf([0, 1.6, 0], 0.5, [[-10, 0], [10, 0]]);
  const P = new Float64Array(MAXP * PS), range = new Int16Array(12);
  assert.equal(buildPanels([s], 1, 40, P, range), 1);
  // box 10 m ahead, straddling y = 1.6
  assert.ok(panelHitVerts(P, 0, box([0, 1.6, -10], [0.5, 0.5, 0.5]), 8));
  // box 10 m ahead but 3 m to the side (the 10 deg ray is at 1.76 m)
  assert.ok(!panelHitVerts(P, 0, box([3.2, 1.6, -10], [0.5, 0.5, 0.5]), 8));
  // the lower half after the cut: its top face lies on the plane -> not cut again
  assert.ok(!panelHitVerts(P, 0, box([0, 1.35, -10], [0.5, 0.25, 0.5]), 8));
  // a sliver: the plane bites 1 cm -> rejected
  assert.ok(!panelHitVerts(P, 0, box([0, 1.11, -10], [0.5, 0.5, 0.5]), 8));
  // behind the far chord
  assert.ok(!panelHitVerts(P, 0, box([0, 1.6, -42], [0.5, 0.5, 0.5]), 8));
  // a box across the side ray is cut (its section reaches into the quad)
  assert.ok(panelHitVerts(P, 0, box([1.9, 1.6, -10], [0.5, 0.5, 0.5]), 8));
  // a piece leaning into the wedge ABOVE the plane while its section lies beside the stroke's end: not cut (the
  // vertices alone are inside every boundary half-plane, the cut face is not)
  const lean = new Float64Array([...box([3.2, 1.6, -10.2], [0.2, 0.2, 0.2]), 0, 3.0, -10.2]);
  assert.ok(!panelHitVerts(P, 0, lean, 9));
  // the same lean straddling inside the quad is cut
  const lean2 = new Float64Array([...box([0.5, 1.6, -10.2], [0.2, 0.2, 0.2]), -3, 3.0, -10.2]);
  assert.ok(panelHitVerts(P, 0, lean2, 9));
  assert.ok(panelHitSphere(P, 0, 0, 1.6, -10, 0.5));
  assert.ok(!panelHitSphere(P, 0, 0, 3, -10, 0.5));
});

test('panelHitCapsule + panelRegion: through / beside / beyond, inscribed radius', () => {
  // vertical stroke straight ahead: a vertical panel (plane x = 0) from pitch -20 to +10 deg
  const s = strokeOf([0, 1.6, 0], 0.5, [[0, -20], [0, 10]]);
  const P = new Float64Array(MAXP * PS), range = new Int16Array(12);
  buildPanels([s], 1, 40, P, range);
  const A = new THREE.Vector3(), B = new THREE.Vector3(), X = new THREE.Vector3(), hit = { center: new THREE.Vector3(), radius: 0 };
  A.set(0.1, 0.4, -10); B.set(0.1, 1.3, -10);
  assert.ok(panelHitCapsule(P, 0, A, B, 0.4, X));
  panelRegion(P, 0, X, hit);
  assert.ok(hit.radius >= 0.25 && hit.radius <= 3);
  assert.ok(Math.abs(panelSD(P, 0, hit.center.x, hit.center.y, hit.center.z)) < 1e-6);
  // beside: 2 m to the side
  A.set(2, 0.4, -10); B.set(2, 1.3, -10);
  assert.ok(!panelHitCapsule(P, 0, A, B, 0.4, X));
  // beyond the far chord
  A.set(0.1, 0.4, -50); B.set(0.1, 1.3, -50);
  assert.ok(!panelHitCapsule(P, 0, A, B, 0.4, X));
  // region clamped at the stroke end: a point far above the top ray is pulled back inside
  X.set(0, 9, -10);
  panelRegion(P, 0, X, hit);
  assert.ok(hit.center.y < 1.6 + Math.tan(10 * DEG) * 10 + 0.3, `clamped ${hit.center.y}`);
});

test('cost / cooldown / budget', () => {
  assert.equal(costOf(0.1), 25);
  assert.ok(Math.abs(costOf(60 * DEG) - (25 + 16 * (60 * DEG - 0.35))) < 1e-9);
  assert.equal(costOf(99), 95);
  assert.ok(Math.abs(costOf(angForCost(70)) - 70) < 1e-9);
  assert.equal(cooldownOf(1), 1.02); assert.equal(cooldownOf(6), 1.6);
});

test('StrokeBuilder: a drawn line becomes a 2-point stroke, a tap is rejected', () => {
  const b = new StrokeBuilder(), out = new Stroke();
  const eye = new THREE.Vector3(0, 1.6, 0), tip = new THREE.Vector3();
  tip.set(-0.15, 1.5, -0.5); b.begin(eye, tip, false);
  for (let i = 1; i <= 40; i++) { tip.set(-0.15 + 0.3 * i / 40, 1.5 + 0.2 * i / 40, -0.5); b.sample(eye, tip, 1 / 72); }
  for (let i = 0; i < 10; i++) b.sample(eye, tip, 1 / 72);     // settle the smoothing
  assert.ok(b.finish(out));
  assert.ok(out.n >= 2 && out.n <= 3, `n ${out.n}`);
  assert.ok(Math.abs(out.d0 - 0.53) < 0.05, `d0 ${out.d0}`);
  const b2 = new StrokeBuilder();
  tip.set(0, 1.5, -0.5); b2.begin(eye, tip, false);
  for (let i = 0; i < 5; i++) { tip.x += 0.001; b2.sample(eye, tip, 1 / 72); }
  assert.ok(!b2.finish(out));
});

test('traceThreat: a release that reaches a sphere returns the front ETA, others -1', () => {
  const s = strokeOf([0, 1.6, 0], 0.5, [[0, -20], [0, 10]]);
  const O = [0, 1.6, 0];
  const e = { extra: { tc: 1, k: [encodeStroke(s, O)] }, power: 1, origin: new THREE.Vector3(0, 1.6, 0) };
  const nrm = new THREE.Vector3();
  const eta = traceThreat(e, new THREE.Vector3(0, 1, -20), 0.8, nrm);
  assert.ok(eta > TRACE.FLASH && eta <= TRACE.FLASH + TRACE.SWEEP, `eta ${eta}`);
  assert.ok(Math.abs(Math.abs(nrm.x) - 1) < 1e-6);
  assert.equal(traceThreat(e, new THREE.Vector3(5, 1, -20), 0.8, nrm), -1);
  assert.equal(traceThreat({ ...e, power: 0 }, new THREE.Vector3(0, 1, -20), 0.8, nrm), -1);
  assert.equal(traceThreat({ extra: { n: [0, 1, 0] }, power: 1, origin: e.origin }, new THREE.Vector3(0, 1, -20), 0.8, nrm), -1);
});

// ---------------------------------------------------------------------------------------------- TraceCut work loop
/** A fake world: static boxes (8 world vertices each) with the slice / knock-loose API TraceCut uses. */
function fakeWorld(boxes, opts = {}) {
  const log = { sliced: [], loosened: [], errors: [] };
  const list = boxes.map((b, i) => ({ id: i, alive: true, static: true, queued: false, heldBy: null, fading: false, combatant: null,
    position: new THREE.Vector3(...b.c), radius: Math.hypot(...b.h), mass: 10, verts: box(b.c, b.h) }));
  const pieces = {
    forEachInSphere(c, r, cb) { for (const p of list) if (p.alive && p.position.distanceTo(c) <= r + p.radius) cb(p, p.position.distanceTo(c)); },
    _worldPoints(p, out) { out.set(p.verts); return 8; },
    slicePiece(p) {
      if (opts.sliceMs) { const t0 = performance.now(); while (performance.now() - t0 < opts.sliceMs); }
      p.alive = false; log.sliced.push(p.id); return true;          // halves are not modelled (none re-enter the panel)
    },
    makeDynamic(p, imp) { assert.ok(imp && Number.isFinite(imp.x)); p.static = false; log.loosened.push(p.id); return true; },
  };
  const game = { qualityName: opts.quality || 'high', time: { now: 0, frame: 0, real: 0 }, pieces, reportError: (w, e) => log.errors.push(`${w}: ${e && e.message}`) };
  const fxs = { ribbons: { start() {}, point() { return true; }, end() {} }, glows: { add() {} } };
  const spells = { game, fx: fxs, effects: { add() {}, list: [] }, wards: [] };
  return { list, log, game, spells };
}
function runCut(w, strokes, dt, cap) {
  const tc = new TraceCut(w.spells).start(null, true, strokes, strokes.length, { local: true });
  if (cap !== undefined) tc.cap = cap;
  for (let f = 0; f < 600 && tc.live; f++) { w.game.time.now += dt; w.game.time.real += dt; w.game.time.frame++; tc.update(dt); }
  return tc;
}
// 30 boxes straddling the horizontal plane through the eye along -Z (5..32 m), listed FAR first (grid order is arbitrary)
const rowOfBoxes = () => Array.from({ length: 30 }, (_, i) => ({ c: [0.3 * Math.sin(i), 1.6, -(32 - i * 0.93)], h: [0.3, 0.35, 0.3] }));

test('TraceCut: pieces under the stroke are cut nearest first; past the cap the rest is knocked loose', () => {
  const w = fakeWorld(rowOfBoxes());
  const s = strokeOf([0, 1.6, 0], 0.5, [[-20, 0], [20, 0]]);
  const tc = runCut(w, [s], 1 / 72, 10);
  assert.deepEqual(w.log.errors, []);
  assert.ok(!tc.live && tc.workDone);
  assert.equal(w.log.sliced.length, 10);
  const dist = (id) => w.list[id].position.length();
  const sorted = w.list.map((p) => p.id).sort((a, b) => dist(a) - dist(b));
  assert.deepEqual(w.log.sliced.slice().sort((a, b) => dist(a) - dist(b)), sorted.slice(0, 10), 'the 10 nearest are cut');
  for (let i = 1; i < w.log.sliced.length; i++) assert.ok(dist(w.log.sliced[i]) >= dist(w.log.sliced[i - 1]) - 1e-9, 'in distance order');
  assert.equal(w.log.loosened.length, 20, 'the other 20 are knocked loose');
  assert.equal(traceStats.loosened, 20);
  assert.ok(w.list.every((p) => !p.alive || !p.static), 'nothing under the stroke stays standing');
});

test('TraceCut: a machine too slow to finish in the catch-up time knocks the rest loose instead of dropping it', () => {
  const w = fakeWorld(rowOfBoxes(), { quality: 'low', sliceMs: 2.5 });
  const s = strokeOf([0, 1.6, 0], 0.5, [[-20, 0], [20, 0]]);
  const tc = runCut(w, [s], 0.1);
  assert.deepEqual(w.log.errors, []);
  assert.ok(tc.workDone && traceStats.dropped === 0);
  assert.ok(w.log.sliced.length > 0 && w.log.sliced.length < 30, `sliced ${w.log.sliced.length}`);
  assert.equal(w.log.sliced.length + w.log.loosened.length, 30);
  // boxes beside the stroke are never touched
  const w2 = fakeWorld([{ c: [12, 1.6, -10], h: [0.3, 0.3, 0.3] }, { c: [0, 6, -10], h: [0.3, 0.3, 0.3] }]);
  runCut(w2, [s], 1 / 72, 0);
  assert.equal(w2.log.sliced.length + w2.log.loosened.length, 0);
});

test('TraceCut visuals: a straight front flying through the viewer\'s head never lights up near the eye', () => {
  // the opponent stands 10 m in front of the caster, right on a 2-point line (60 deg wide): the vertices are ~10 m
  // apart, the segment between them passes through the viewer's eye
  const w = fakeWorld([]);
  const pts = [];
  w.spells.fx.ribbons = { start() {}, end() {}, point(x, y, z, hw, r, g, b, a) { pts.push([x, y, z, a]); return true; } };
  const eye = new THREE.Vector3(0, 1.6, -10);
  w.game.rig = { head: eye };
  const s = strokeOf([0, 1.6, 0], 0.5, [[-30, 0], [30, 0]]);
  const tc = new TraceCut(w.spells).start(null, false, [s], 1, { local: false });
  let near = 0, bright = 0;
  for (let f = 0; f < 60 && tc.live; f++) {
    pts.length = 0;
    w.game.time.now += 1 / 72; w.game.time.real += 1 / 72; w.game.time.frame++;
    tc.update(1 / 72);
    for (const [x, y, z, a] of pts) {
      const d = Math.hypot(x - eye.x, y - eye.y, z - eye.z);
      if (d < 0.6) { near++; assert.ok(a < 1e-6, `alpha ${a} at ${d.toFixed(2)} m from the eye`); }
      if (d < 1.0 && a > 0.36) bright++;           // smoothstep(0.6, 1.6) at 1.0 m = 0.352
    }
  }
  assert.ok(near > 0, 'the front did pass through the viewer (extra points inserted near the eye)');
  assert.equal(bright, 0);
});

console.log(`trace: ${n} tests passed`);
