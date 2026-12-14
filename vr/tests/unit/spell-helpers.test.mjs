// Unit tests for the spell helper layer (src/arsenal/lib): stroke classifier + polygon tools (H1), rhythm, two-hand
// charge state machine (H6), material pitch / metal queries (H5), and (further below) statuses (H3), time scale (H7),
// zones (H2) and tethers (H4) with a stub game.
// Run: node tests/unit/spell-helpers.test.mjs
import assert from 'node:assert/strict';
import {
  classifyStroke, strokeResult, resample, simplifyPoly, polygonArea, convexHull2D, selfIntersects, triangulate, convexParts,
  encodePts, decodePts,
} from '../../src/arsenal/lib/stroke.js';
import { beatClock } from '../../src/arsenal/lib/rhythm.js';
import { chargeState, chargeStart, chargeStep, chargeEvents, CHARGE_DEFAULTS } from '../../src/arsenal/lib/charge.js';
import { MATERIAL_PITCH, pitchOf, pitchMatch, metalOf, matchMaterial, forEachPiece, forEachProjectile } from '../../src/arsenal/lib/query.js';

let n = 0;
const test = (name, fn) => { fn(); n++; console.log(`ok - ${name}`); };
const near = (a, b, e = 1e-6) => assert.ok(Math.abs(a - b) <= e, `${a} ≈ ${b}`);

// ---------------------------------------------------------------------------------------------- stroke fixtures
// Deterministic pseudo-random (mulberry32)
function rng(seed) { return () => { seed |= 0; seed = (seed + 0x6d2b79f5) | 0; let t = Math.imul(seed ^ (seed >>> 15), 1 | seed); t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t; return ((t ^ (t >>> 14)) >>> 0) / 4294967296; }; }

/** Sample a polyline (closed when closed) of corner points into ~k hand-drawn points: wobble, jitter, overshoot. */
function drawPoly(corners, { k = 60, closed = true, noise = 0.012, seed = 1, rot = 0, scale = 1, overshoot = 0, startAt = 0 } = {}) {
  const r = rng(seed);
  const C = corners.slice(startAt).concat(corners.slice(0, startAt));
  if (closed) C.push(C[0]);
  let L = 0; for (let i = 1; i < C.length; i++) L += Math.hypot(C[i][0] - C[i - 1][0], C[i][1] - C[i - 1][1]);
  const out = [];
  const ph = r() * 6.28, cr = Math.cos(rot), sr = Math.sin(rot);
  for (let j = 0; j <= k; j++) {
    let s = (j / k) * L * (1 + overshoot);
    let i = 1;
    while (i < C.length - 1 && s > Math.hypot(C[i][0] - C[i - 1][0], C[i][1] - C[i - 1][1])) { s -= Math.hypot(C[i][0] - C[i - 1][0], C[i][1] - C[i - 1][1]); i++; }
    const seg = Math.hypot(C[i][0] - C[i - 1][0], C[i][1] - C[i - 1][1]) || 1;
    const t = Math.min(1.2, s / seg);
    let x = C[i - 1][0] + (C[i][0] - C[i - 1][0]) * t, y = C[i - 1][1] + (C[i][1] - C[i - 1][1]) * t;
    x += Math.sin(j * 0.31 + ph) * noise + (r() - 0.5) * noise; y += Math.cos(j * 0.27 + ph) * noise + (r() - 0.5) * noise;
    out.push((x * cr - y * sr) * scale, (x * sr + y * cr) * scale);
  }
  return Float32Array.from(out);
}
function drawCircle({ k = 64, rx = 0.25, ry = 0.25, noise = 0.01, seed = 1, rot = 0, sweep = 1, dir = 1, start = 0 } = {}) {
  const r = rng(seed), out = [], cr = Math.cos(rot), sr = Math.sin(rot);
  for (let j = 0; j <= k; j++) {
    const a = start + dir * (j / k) * Math.PI * 2 * sweep;
    const x = Math.cos(a) * rx + (r() - 0.5) * noise, y = Math.sin(a) * ry + (r() - 0.5) * noise;
    out.push(x * cr - y * sr, x * sr + y * cr);
  }
  return Float32Array.from(out);
}
const tri = (s = 0.5) => [[0, 0], [s, 0], [s * 0.5, s * 0.85]];
const sq = (w = 0.5, h = 0.5) => [[0, 0], [w, 0], [w, h], [0, h]];
const zz = (n = 4, w = 0.6, h = 0.25) => { const p = []; for (let i = 0; i <= n; i++) p.push([(i / n) * w, i % 2 ? h : 0]); return p; };

const FIX = [];
// 10 circles: sizes, ellipse ratio, noise, start angle, direction, slight overshoot
for (let i = 0; i < 10; i++) FIX.push(['circle', drawCircle({ seed: 10 + i, rx: 0.15 + 0.05 * i, ry: (0.15 + 0.05 * i) * (0.85 + 0.03 * (i % 5)), noise: 0.006 + 0.002 * (i % 4), rot: i * 0.7, dir: i % 2 ? -1 : 1, start: i * 0.9, sweep: 1 + 0.04 * (i % 3) })]);
// 8 triangles: rotations, scales, start corners, mid-edge starts
for (let i = 0; i < 8; i++) FIX.push(['triangle', drawPoly(tri(0.3 + 0.08 * i), { seed: 30 + i, rot: i * 0.8, startAt: i % 3, noise: 0.008 + 0.002 * (i % 3), overshoot: 0.03 * (i % 2) })]);
// 8 squares / rectangles
for (let i = 0; i < 8; i++) FIX.push(['square', drawPoly(sq(0.35 + 0.05 * i, 0.35 + 0.04 * ((i * 3) % 5)), { seed: 50 + i, rot: i * 0.4, startAt: i % 4, noise: 0.008 + 0.002 * (i % 3) })]);
// 7 lines
for (let i = 0; i < 7; i++) FIX.push(['line', drawPoly([[0, 0], [0.4 + 0.1 * i, 0.1 * (i - 3)]], { closed: false, seed: 70 + i, rot: i * 0.9, noise: 0.01 })]);
// 7 zig-zags
for (let i = 0; i < 7; i++) FIX.push(['zigzag', drawPoly(zz(3 + (i % 3), 0.5 + 0.05 * i, 0.2 + 0.03 * i), { closed: false, seed: 90 + i, rot: i * 0.5, noise: 0.008 })]);

test(`classifyStroke: ${FIX.length} hand-drawn fixtures >= 95 % correct`, () => {
  const out = strokeResult();
  let ok = 0; const bad = [];
  for (const [want, pts] of FIX) {
    const r = classifyStroke(pts, pts.length / 2, out);
    if (r.kind === want) ok++; else bad.push(`${want}->${r.kind} (cv ${r.cv.toFixed(2)}, np ${r.np}, closed ${r.closed})`);
  }
  assert.equal(FIX.length, 40);
  console.log(`   classifier: ${ok}/${FIX.length}${bad.length ? ' misses: ' + bad.join('; ') : ''}`);
  assert.ok(ok / FIX.length >= 0.95, `accuracy ${ok}/${FIX.length}: ${bad.join('; ')}`);
});

test('classifyStroke: degenerate input, open curve, score range, closed area', () => {
  const out = strokeResult();
  assert.equal(classifyStroke(new Float32Array([0, 0, 0, 0]), 2, out).kind, null);
  assert.equal(classifyStroke(new Float32Array([0, 0, 0, 0, 0, 0, 0, 0]), 4, out).kind, null);
  // a 120 deg arc: open, not straight, no sharp turns -> null
  const arc = drawCircle({ sweep: 1 / 3, noise: 0.002 });
  assert.equal(classifyStroke(arc, arc.length / 2, out).kind, null);
  const c = drawCircle({ rx: 0.5, ry: 0.5, noise: 0 });
  const r = classifyStroke(c, c.length / 2, out);
  assert.equal(r.kind, 'circle'); assert.ok(r.score > 0.9 && r.score <= 1); assert.ok(r.closed);
  near(r.area, Math.PI * 0.25, 0.03); near(r.centroid.x, 0, 0.02); near(r.centroid.y, 0, 0.02);
  for (const [, pts] of FIX) { const q = classifyStroke(pts, pts.length / 2, out); assert.ok(q.score >= 0 && q.score <= 1); }
});

test('resample / simplifyPoly / polygonArea / hull / selfIntersects', () => {
  const line = Float32Array.from([0, 0, 1, 0, 3, 0]);
  const o = new Float32Array(20);
  assert.equal(resample(line, 3, 4, o), 4); near(o[2], 1); near(o[4], 2); near(o[6], 3);
  const sqp = Float32Array.from([0, 0, 0.5, 0, 1, 0, 1, 0.5, 1, 1, 0.5, 1, 0, 1, 0, 0.5]);
  const s = new Float32Array(32);
  const m = simplifyPoly(sqp, 8, 0.05, s, true);
  assert.equal(m, 4);
  near(Math.abs(polygonArea(s, m)), 1);
  near(polygonArea(Float32Array.from([0, 0, 1, 0, 1, 1, 0, 1]), 4), 1);
  near(polygonArea(Float32Array.from([0, 0, 0, 1, 1, 1, 1, 0]), 4), -1);
  const h = new Float32Array(20);
  assert.equal(convexHull2D(Float32Array.from([0, 0, 1, 0, 0.5, 0.2, 1, 1, 0, 1]), 5, h), 4);
  assert.equal(selfIntersects(Float32Array.from([0, 0, 1, 1, 1, 0, 0, 1]), 4), true);       // bow tie
  assert.equal(selfIntersects(Float32Array.from([0, 0, 1, 0, 1, 1, 0, 1]), 4), false);
});

test('triangulate / convexParts: L shape and star decompose into <= 6 convex parts covering the area', () => {
  const L = Float32Array.from([0, 0, 2, 0, 2, 1, 1, 1, 1, 2, 0, 2]);              // area 3
  const idx = new Int32Array(30);
  const t = triangulate(L, 6, idx);
  assert.equal(t, 4);
  let a = 0; for (let i = 0; i < t; i++) { const T = Float32Array.from([L[idx[i * 3] * 2], L[idx[i * 3] * 2 + 1], L[idx[i * 3 + 1] * 2], L[idx[i * 3 + 1] * 2 + 1], L[idx[i * 3 + 2] * 2], L[idx[i * 3 + 2] * 2 + 1]]); a += Math.abs(polygonArea(T, 3)); }
  near(a, 3, 1e-5);
  const cp = convexParts(L, 6, 6);
  assert.equal(cp.parts.length, 2); near(cp.parts.reduce((s, p) => s + p.area, 0), 3, 1e-5); near(cp.lost, 0);
  // 8-point star (concave): parts <= 6, total area preserved minus `lost`
  const star = []; for (let i = 0; i < 16; i++) { const r = i % 2 ? 0.4 : 1, an = (i / 16) * Math.PI * 2; star.push(Math.cos(an) * r, Math.sin(an) * r); }
  const S = Float32Array.from(star), area = Math.abs(polygonArea(S, 16));
  const sp = convexParts(S, 16, 6);
  assert.ok(sp.parts.length <= 6);
  near(sp.parts.reduce((s, p) => s + p.area, 0) + sp.lost, area, 1e-4);
  // every part convex
  for (const p of sp.parts) {
    let sign = 0;
    for (let i = 0; i < p.n; i++) {
      const a0 = i, b0 = (i + 1) % p.n, c0 = (i + 2) % p.n, P = p.pts;
      const cr = (P[b0 * 2] - P[a0 * 2]) * (P[c0 * 2 + 1] - P[a0 * 2 + 1]) - (P[b0 * 2 + 1] - P[a0 * 2 + 1]) * (P[c0 * 2] - P[a0 * 2]);
      if (Math.abs(cr) < 1e-9) continue; const sg = Math.sign(cr); if (!sign) sign = sg; assert.equal(sg, sign);
    }
  }
});

test('encodePts / decodePts: cm round trip, <= 24 numbers, resampling keeps the ends, junk tolerated', () => {
  const origin = { x: 10, y: 2, z: -5 };
  const pts = new Float32Array(3 * 20);
  for (let i = 0; i < 20; i++) { pts[i * 3] = 10 + i * 0.5; pts[i * 3 + 1] = 2 + Math.sin(i) * 0.3; pts[i * 3 + 2] = -5 + i * 0.1; }
  const enc = encodePts(pts, 20, origin, 24);
  assert.equal(enc.length, 24); assert.ok(enc.every(Number.isInteger));
  const back = new Float32Array(3 * 8);
  assert.equal(decodePts(enc, origin, back), 8);
  near(back[0], 10, 0.006); near(back[21], 19.5, 0.006); near(back[23], -3.1, 0.006);
  const few = encodePts(pts, 3, origin, 24); assert.equal(few.length, 9); near(few[3], 50); near(few[5], 10);
  assert.equal(decodePts('junk', origin, back), 0);
  assert.equal(decodePts([1, 2, 'x', 4, 5, 6], origin, back), 1);
});

// ---------------------------------------------------------------------------------------------- rhythm
test('beatClock: on-beat window, consumed beats, misses, ticks', () => {
  const c = beatClock(90, 0.12).start(10);
  near(c.period, 60 / 90);
  assert.equal(c.onBeat(10.05), 1);        // beat 0
  assert.equal(c.onBeat(10.08), 0);        // same beat again: ignored
  assert.equal(c.onBeat(10.33), -1);       // halfway: miss
  assert.equal(c.onBeat(10 + c.period - 0.1), 1);   // early but inside the window: beat 1
  assert.equal(c.beat(10 + 2 * c.period + 0.01), 2);
  near(c.offset(10 + c.period * 3 - 0.05), -0.05, 1e-9);
  near(c.phase(10 + c.period * 0.25), 0.25, 1e-9);
  const t = beatClock(120).start(0);
  let ticks = 0; for (let f = 0; f <= 120; f++) if (t.tick(f / 60)) ticks++;   // 2 s at 60 Hz -> beats 0,1,2,3,4
  assert.equal(ticks, 5);
  assert.ok(beatClock(600, 1).window <= 0.1 * 0.45 + 1e-9);   // window capped below half a period
});

// ---------------------------------------------------------------------------------------------- charge
test('chargeStep stages: gap gating, stage events at 0.8 / 1.8 / 3.0, push release, overheat', () => {
  const o = { ...CHARGE_DEFAULTS, mode: 'stages', stages: [0.8, 1.8, 3.0], overheat: 5 };
  const st = chargeStart(chargeState(), 0.2), ev = chargeEvents();
  const stages = [];
  const inp = { held: true, released: false, gap: 0.2, closing: 0, push: 0, vy: 0, rise: 0 };
  for (let f = 0; f < 60 * 3.2; f++) { chargeStep(st, o, inp, 1 / 60, ev); if (ev.stage > 0) stages.push([ev.stage, +st.t.toFixed(2)]); }
  assert.deepEqual(stages.map((s) => s[0]), [1, 2, 3]);
  near(stages[0][1], 0.8, 0.025); near(stages[1][1], 1.8, 0.025); near(stages[2][1], 3.0, 0.025);
  // hands too far apart: the charge pauses
  const t0 = st.t; inp.gap = 0.5; chargeStep(st, o, inp, 0.5, ev); near(st.t, t0);
  inp.gap = 0.2; inp.push = 2.5; chargeStep(st, o, inp, 1 / 60, ev);
  assert.ok(ev.release); assert.equal(st.phase, 'done');
  // overheat
  const s2 = chargeStart(chargeState(), 0.2); inp.push = 0;
  let over = false; for (let f = 0; f < 60 * 6 && !over; f++) { chargeStep(s2, o, inp, 1 / 60, ev); over = ev.overheat; }
  assert.ok(over); near(s2.t, 5, 0.02);
  // early release (stage 0) = cancel
  const s3 = chargeStart(chargeState(), null);
  chargeStep(s3, o, { held: true, released: false, gap: null }, 0.3, ev); assert.equal(ev.cancel, false);
  chargeStep(s3, o, { held: false, released: true, gap: null }, 0, ev); assert.ok(ev.cancel); assert.ok(!ev.release);
  // desktop (gap null): hold time alone charges, release after stage 1 fires
  const s4 = chargeStart(chargeState(), null);
  chargeStep(s4, o, { held: true, released: false, gap: null }, 1.0, ev); assert.equal(s4.stage, 1);
  chargeStep(s4, o, { held: false, released: true, gap: null }, 0, ev); assert.ok(ev.release);
});

test('chargeStep gap / lift / clap modes', () => {
  const ev = chargeEvents();
  const og = { ...CHARGE_DEFAULTS, mode: 'gap' };
  const g = chargeStart(chargeState(), 0.8);
  chargeStep(g, og, { held: true, gap: 0.5, closing: 2 }, 0.1, ev); assert.ok(!ev.release); near(g.gap, 0.5);
  chargeStep(g, og, { held: true, gap: 0.6, closing: -2 }, 0.15, ev); assert.ok(ev.release && ev.burst);
  const gd = chargeStart(chargeState(), null);                     // desktop squeeze 0.6 -> 0.06 over 1.5 s
  chargeStep(gd, og, { held: true, gap: null }, 0.75, ev); near(gd.gap, 0.33, 1e-9);
  chargeStep(gd, og, { held: true, gap: null }, 5.3, ev); assert.ok(ev.release && !ev.burst);   // maxTime 6 s
  const ol = { ...CHARGE_DEFAULTS, mode: 'lift', maxLift: 1 };
  const l = chargeStart(chargeState(), 0.3);
  chargeStep(l, ol, { held: true, rise: 0.4, vy: 0 }, 0.2, ev); near(l.lift, 0.4);
  chargeStep(l, ol, { held: true, rise: 3, vy: 0 }, 0.02, ev); near(l.lift, 1);
  chargeStep(l, ol, { held: true, rise: 0.5, vy: -3 }, 0.02, ev); assert.ok(ev.slam);
  const oc = { ...CHARGE_DEFAULTS, mode: 'clap' };
  const c = chargeStart(chargeState(), 0.5);
  let claps = 0;
  const seq = [[0.4, 2], [0.1, 2], [0.05, 2], [0.2, -1], [0.1, 2], [0.4, -2], [0.1, 2]];
  for (const [gap, closing] of seq) { chargeStep(c, oc, { held: true, gap, closing }, 0.05, ev); if (ev.clap) claps++; }
  assert.equal(claps, 2);    // the second clap needs the hands apart (> 0.3 m) first
});

// ---------------------------------------------------------------------------------------------- query (pure parts)
test('MATERIAL_PITCH / pitchOf / pitchMatch / metalOf / matchMaterial', () => {
  assert.equal(MATERIAL_PITCH.ice, 1); assert.equal(MATERIAL_PITCH.iron, 8); assert.equal(MATERIAL_PITCH.wood, 6);
  assert.equal(pitchOf('stone'), 3); assert.equal(pitchOf({ material: { name: 'brick' } }), 4); assert.equal(pitchOf('leaves'), 0);
  assert.ok(pitchMatch(3, 'stone')); assert.ok(!pitchMatch(4, 'stone')); assert.ok(pitchMatch(4, 'stone', 1)); assert.ok(!pitchMatch(0, 'leaves', 1));
  const iron = { kind: 'piece', material: { name: 'iron' } };
  assert.ok(metalOf(iron)); assert.ok(!metalOf({ ...iron, rusted: true })); assert.ok(metalOf({ kind: 'piece', material: { name: 'stone' }, metal: true }));
  assert.ok(!metalOf({ kind: 'piece', material: { name: 'wood' } }));
  assert.ok(metalOf({ kind: 'actor', def: { metal: true } })); assert.ok(metalOf({ kind: 'actor', status: { magnet: 2 } }));
  assert.ok(!metalOf({ kind: 'actor', status: { magnet: 0 } })); assert.ok(metalOf({ kind: 'player', ironSkin: true })); assert.ok(!metalOf(null));
  const p = { material: { name: 'iron' } };
  assert.ok(matchMaterial('iron', p)); assert.ok(matchMaterial(['wood', 'iron'], p)); assert.ok(matchMaterial(new Set(['iron']), p));
  assert.ok(!matchMaterial('wood', p)); assert.ok(matchMaterial((n) => n === 'iron', p)); assert.ok(matchMaterial(null, p));
});

test('forEachPiece / forEachProjectile with stub systems: filters, max, stop, nesting', () => {
  const mk = (id, mat, st, x) => ({ id, alive: true, static: st, material: { name: mat }, kind: 'piece', position: { x, y: 0, z: 0 } });
  const P = [mk(1, 'iron', false, 0), mk(2, 'stone', true, 1), mk(3, 'iron', true, 2), mk(4, 'wood', false, 3)];
  const game = {
    pieces: { forEachInSphere(c, r, cb) { for (const p of P) { const d = Math.abs(p.position.x - c.x); if (d <= r) cb(p, d); } } },
    projectiles: { list: [{ alive: true, pos: { x: 0, y: 0, z: 0 }, owner: 'a' }, { alive: true, pos: { x: 5, y: 0, z: 0 }, owner: 'b' }, { alive: true, parked: true, pos: { x: 0, y: 0, z: 0 }, owner: 'b' }] },
    isHostile: (a, b) => a !== b,
  };
  const ids = [];
  assert.equal(forEachPiece(game, { x: 0, y: 0, z: 0 }, 10, (p) => ids.push(p.id)), 4);
  assert.equal(forEachPiece(game, { x: 0, y: 0, z: 0 }, 10, () => {}, { material: 'iron' }), 2);
  assert.equal(forEachPiece(game, { x: 0, y: 0, z: 0 }, 10, () => {}, { static: false }), 2);
  assert.equal(forEachPiece(game, { x: 0, y: 0, z: 0 }, 10, () => {}, { dynamic: false, metal: true }), 1);
  assert.equal(forEachPiece(game, { x: 0, y: 0, z: 0 }, 10, () => {}, { max: 3 }), 3);
  assert.equal(forEachPiece(game, { x: 0, y: 0, z: 0 }, 10, () => false), 1);
  // nested query inside a callback keeps both counts correct
  let inner = 0;
  const outer = forEachPiece(game, { x: 0, y: 0, z: 0 }, 10, () => { inner += forEachPiece(game, { x: 0, y: 0, z: 0 }, 1.5, () => {}); });
  assert.equal(outer, 4); assert.equal(inner, 8);
  assert.equal(forEachPiece({}, { x: 0, y: 0, z: 0 }, 1, () => {}), 0);
  assert.equal(forEachProjectile(game, { x: 0, y: 0, z: 0 }, 2, () => {}), 1);
  assert.equal(forEachProjectile(game, { x: 0, y: 0, z: 0 }, 9, () => {}), 2);
  assert.equal(forEachProjectile(game, { x: 0, y: 0, z: 0 }, 9, () => {}, { owner: 'a' }), 1);
  assert.equal(forEachProjectile(game, { x: 0, y: 0, z: 0 }, 9, () => {}, { hostileTo: 'b' }), 1);
  assert.equal(forEachProjectile(game, { x: 0, y: 0, z: 0 }, 9, () => {}, { parked: true }), 3);
});

// @@ENGINE@@

console.log(`\n${n} tests passed`);
