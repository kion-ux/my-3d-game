// Unit tests for the spell helper layer (src/arsenal/lib): stroke classifier + polygon tools (H1), rhythm, two-hand
// charge state machine (H6), material pitch / metal queries (H5), and (further below) statuses (H3), time scale (H7),
// zones (H2) and tethers (H4) with a stub game.
// Run: node tests/unit/spell-helpers.test.mjs
import assert from 'node:assert/strict';
import {
  classifyStroke, strokeResult, resample, simplifyPoly, polygonArea, convexHull2D, selfIntersects, triangulate, convexParts,
  encodePts, decodePts,
} from '../../src/arsenal/lib/stroke.js';
import * as THREE from 'three';
import { rt } from '../../src/arsenal/lib/spellrt.js';
import { applyStatus, hasStatus, statusLeft, statusAmount, clearStatus, capStatus, PVP_CAP, statusCount } from '../../src/arsenal/lib/status.js';
import { setTimeScale, freeze, stored, setCooldownRate, timeScaleOf, timeCount } from '../../src/arsenal/lib/timefx.js';
import { zone, zonesAt, zoneCount, inZone, ZONE_CAP } from '../../src/arsenal/lib/zones.js';
import { tether, tetherRef, cutTethers, tetherCount, TETHER_CAP } from '../../src/arsenal/lib/tether.js';
import { PieceHistory, HISTORY } from '../../src/destruct/PieceHistory.js';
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


// ---------------------------------------------------------------------------------------------- engine layer (stub game)
function stubGame() {
  const handlers = {};
  const effects = [];
  const g = {
    time: { now: 0 }, errors: [],
    events: { on(n, f) { (handlers[n] = handlers[n] || []).push(f); }, emit(n, e) { for (const f of handlers[n] || []) f(e); } },
    spells: { effects: { add(e) { effects.push(e); return e; } }, casters: [] },
    reportError(where, e) { g.errors.push(where + ': ' + e.message); },
    isHostile: (a, b) => a !== b && a.team !== b.team,
    actors: { list: [] },
    _effects: effects,
  };
  g.combatants = () => [g.player, ...g.actors.list].filter((c) => c && c.alive);
  g.step = (dt, n = 1) => { for (let i = 0; i < n; i++) { g.time.now += dt; for (const e of effects.slice()) e.update(dt); } };
  return g;
}
function stubActor(g, opts = {}) {
  const a = {
    kind: 'actor', game: g, alive: true, team: opts.team || 'enemy', def: { name: 'x', stunMax: Infinity, ...(opts.def || {}) },
    position: new THREE.Vector3(...(opts.pos || [0, 0, 0])), center: new THREE.Vector3(...(opts.pos || [0, 1, 0])), radius: 0.4,
    status: { burn: 0, frozen: 0, shock: 0, wet: 0 }, extVel: new THREE.Vector3(), stagger: 0, timeScale: 1, _stasis: null, hp: 100,
    damaged: [], impulses: [],
    damage(amount, type, source) { if (this._stasis) { this._stasis.hit(amount, type, source, null); return 0; } this.hp -= amount; this.damaged.push([amount, type]); g.events.emit('damage', { target: this, amount, type, source }); return amount; },
    applyImpulse(v) { if (this._stasis) { this._stasis.push(v); return; } this.impulses.push(v.clone()); },
    heal(n) { this.hp += n; },
  };
  if (opts.attack) { a.attack = { tel: [{ kill() { a.telKilled = true; } }] }; a.interrupt = function () { for (const t of this.attack.tel) t.kill(); this.attack = null; }; }
  g.actors.list.push(a);
  return a;
}
function stubPlayer(g) {
  const p = {
    kind: 'player', game: g, alive: true, team: 'player', position: new THREE.Vector3(5, 0, 0), center: new THREE.Vector3(5, 1, 0), radius: 0.3,
    status: { burn: 0, frozen: 0, shock: 0, wet: 0 }, vignette: 0,
    motion: { gravityScale: 1, maxFall: 40, speedScale: 1, jumpScale: 1, airControl: 1, airJumps: 0, noFallDamage: false },
    resetMotion() { Object.assign(this.motion, { gravityScale: 1, speedScale: 1, jumpScale: 1 }); this.vignette = 0; },
    addVelocity(v) { (this.vels || (this.vels = [])).push(v.clone()); },
  };
  g.player = p;
  return p;
}

test('capStatus: PvP caps, 12 s max, boss caps + immunity', () => {
  const pl = { kind: 'player' }, rem = { kind: 'remote' }, act = { kind: 'actor', def: { stunMax: Infinity } }, boss = { kind: 'actor', def: { stunMax: 1.5, stunImmune: 2 } };
  assert.deepEqual(capStatus(pl, 'root', 3, 1), [PVP_CAP.root, 1]);
  assert.deepEqual(capStatus(rem, 'daze', 3, 1), [0.6, 1]);
  assert.deepEqual(capStatus(pl, 'stasis', 5, 1), [1.2, 1]);
  assert.deepEqual(capStatus(pl, 'slow', 4, 0.85), [4, 0.5]);
  assert.deepEqual(capStatus(act, 'root', 30, 1), [12, 1]);
  assert.deepEqual(capStatus(act, 'slow', 2, 1.5), [2, 0.9]);
  assert.deepEqual(capStatus(boss, 'root', 3, 1), [1, 1]);
  assert.equal(capStatus({ ...boss, _ccImmune: 5 }, 'daze', 1, 1, 4), null);
  assert.deepEqual(capStatus({ ...boss, _ccImmune: 5 }, 'slow', 1, 0.5, 4), [1, 0.5]);
  assert.equal(capStatus(act, 'root', 0, 1), null);
});

test('applyStatus: actor + player effects, expiry, events, puppets / remote, cleanup on death / respawn / mode', () => {
  const g = stubGame(), a = stubActor(g, { attack: true }), p = stubPlayer(g);
  const ev = []; g.events.on('status:apply', (e) => ev.push(['+', e.kind])); g.events.on('status:end', (e) => ev.push(['-', e.kind, e.reason]));
  assert.equal(applyStatus(g, a, 'slow', 1, 0.5), 1);
  assert.ok(hasStatus(a, 'slow')); near(statusAmount(a, 'slow'), 0.5);
  g.step(0.1);
  near(a.timeScale, 0.5);                                  // slow -> actor time scale
  applyStatus(g, a, 'daze', 0.5);
  assert.ok(a.stagger >= 0.5); assert.ok(a.telKilled); assert.equal(a.attack, null);
  applyStatus(g, p, 'root', 5);
  near(statusLeft(p, 'root'), 1.2);                        // PvP cap
  p.resetMotion(); g.step(0.1); assert.equal(p.motion.speedScale, 0); assert.equal(p.motion.jumpScale, 0);
  g.step(0.1, 12);                                         // > 1.2 s: root over, slow over
  p.resetMotion(); g.step(0.1); assert.equal(p.motion.speedScale, 1);
  assert.ok(!hasStatus(a, 'slow')); near(a.timeScale, 1);
  applyStatus(g, p, 'slow', 3, 0.9); p.resetMotion(); g.step(0.05); near(p.motion.speedScale, 0.5);   // slow capped at 50 %
  applyStatus(g, p, 'blind', 2); p.resetMotion(); g.step(0.05); near(p.vignette, 0.8);
  applyStatus(g, p, 'float', 2, 1); p.resetMotion(); g.step(0.05); near(p.motion.gravityScale, -0.4);
  // puppet actors and dead targets are skipped; remote players get information only
  const pup = stubActor(g); pup.puppet = true;
  assert.equal(applyStatus(g, pup, 'root', 1), 0);
  const rem = { kind: 'remote', alive: true, status: {}, position: new THREE.Vector3() };
  assert.equal(applyStatus(g, rem, 'veil', 3), 3); assert.ok(hasStatus(rem, 'veil'));
  // death / respawn / mode clear every status
  applyStatus(g, a, 'mark', 5);
  g.events.emit('kill', { target: a });
  assert.ok(!hasStatus(a, 'mark'));
  assert.ok(ev.some((e) => e[0] === '-' && e[1] === 'mark' && e[2] === 'death'));
  g.events.emit('player:respawn', {});
  assert.ok(!hasStatus(p, 'slow') && !hasStatus(p, 'blind'));
  applyStatus(g, a, 'veil', 4); g.events.emit('mode:start', {});
  assert.ok(!hasStatus(a, 'veil')); assert.equal(statusCount(g), 0);
  assert.equal(applyStatus(g, a, 'nope', 1), 0); assert.equal(g.errors.length, 1); g.errors.length = 0;
});

test('mark amplifies damage taken, withered refunds damage dealt, clearStatus', () => {
  const g = stubGame(), a = stubActor(g), b = stubActor(g, { team: 'player' });
  applyStatus(g, a, 'mark', 4, 0.1);
  a.damage(20, 'magic', b);
  near(100 - a.hp, 22);
  applyStatus(g, b, 'withered', 4);
  const hp0 = a.hp; a.damage(10, 'cut', b);
  near(hp0 - a.hp, 10 + 1 - 3, 1e-9);                     // +10 % mark (quiet extra hit), -30 % withered refund (of the 10)
  clearStatus(a, 'mark'); assert.ok(!hasStatus(a, 'mark'));
  clearStatus(b); assert.ok(!hasStatus(b, 'withered'));
});

test('time scale: actors / projectiles multiply + expire; freeze stores damage and releases the sum once', () => {
  const g = stubGame(), a = stubActor(g);
  setTimeScale(g, a, 0.5, 1, null, 'dome');
  setTimeScale(g, a, 0.5, 2, null, 'dome');                // same key refreshes (no stacking)
  setTimeScale(g, a, 0.8, 0.5);
  g.step(0.1); near(a.timeScale, 0.4);
  g.step(0.1, 5); near(a.timeScale, 0.5);                  // 0.8 entry over
  g.step(0.1, 16); near(a.timeScale, 1); assert.equal(timeCount(g), 0);
  const proj = { pos: new THREE.Vector3(), vel: new THREE.Vector3(), life: 3, age: 0, alive: true, seed: 0.42, timeScale: 1 };
  setTimeScale(g, proj, 0.2, 1); g.step(0.05); near(timeScaleOf(proj), 0.2);
  proj.seed = 0.77;                                         // pooled projectile reused by another shot: entry dropped
  g.step(0.05); near(proj.timeScale, 1);
  // freeze + accumulate
  freeze(g, a, 2.5, { cap: 50 });
  g.step(0.05); assert.equal(a.timeScale, 0);
  a.damage(12, 'cut'); a.damage(20, 'fire'); a.damage(9, 'magic'); a.applyImpulse(new THREE.Vector3(0, 0, 100));
  assert.equal(a.damaged.length, 0); near(stored(a).damage, 41);
  g.step(0.1, 25);
  assert.equal(a.timeScale, 1); assert.equal(a._stasis, null);
  assert.equal(a.damaged.length, 1); near(a.damaged[0][0], 41, 1); assert.equal(a.damaged[0][1], 'fire');
  assert.equal(a.impulses.length, 1); near(a.impulses[0].z, 100);
  // cap
  freeze(g, a, 1, { cap: 30 }); g.step(0.05); a.damage(80, 'impact'); g.step(0.1, 12);
  near(a.damaged[1][0], 30);
  // bosses: 1 s max
  const boss = stubActor(g, { def: { stunMax: 1.4 } });
  freeze(g, boss, 2.5); g.step(0.1, 11); assert.equal(boss.timeScale, 1);
  // mode change drops the freeze without releasing (world reset)
  freeze(g, a, 3); g.step(0.05); a.damage(10, 'cut'); g.events.emit('mode:end', {});
  assert.equal(a.timeScale, 1); assert.equal(a.damaged.length, 2);
  // players: freeze = stasis status (capped 1.2 s)
  const p = stubPlayer(g); freeze(g, p, 5); near(statusLeft(p, 'stasis'), 1.2);
});

test('setCooldownRate multiplies and restores', () => {
  const g = stubGame(), owner = { alive: true }, cs = { owner, cooldownRate: 1 };
  g.spells.casters.push(cs);
  setCooldownRate(g, owner, 1.25, 1, 'haste'); near(cs.cooldownRate, 1.25);
  setCooldownRate(g, owner, 0.5, 2); near(cs.cooldownRate, 0.625);
  g.step(0.1, 12); near(cs.cooldownRate, 0.5);
  g.step(0.1, 10); near(cs.cooldownRate, 1);
});

test('zones: membership enter / tick / exit, who filter, caps, zonesAt, cleanup', () => {
  const g = stubGame(), p = stubPlayer(g), a = stubActor(g, { pos: [0, 0, 0] }), b = stubActor(g, { pos: [10, 0, 0] });
  const log = [];
  const ctx = { game: g, owner: p, def: { id: 'tardy_dome' } };
  const z = zone(ctx, { radius: 4, life: 2, tags: ['slow'], onEnter: (z, c) => log.push(['in', c]), onExit: (z, c) => log.push(['out', c]), onTick: (z, dt, m) => log.push(['tick', m.length]) });
  assert.ok(z.has(a)); assert.ok(!z.has(b)); assert.ok(!z.has(p));   // p at x=5 > 4 + radius
  b.position.set(2, 0, 0); g.step(0.1);
  assert.ok(z.has(b));
  a.position.set(30, 0, 0); g.step(0.1);
  assert.ok(!z.has(a)); assert.ok(log.some((e) => e[0] === 'out' && e[1] === a));
  assert.equal(zonesAt(g, new THREE.Vector3(1, 1, 0), 'slow'), z); assert.equal(zonesAt(g, new THREE.Vector3(1, 1, 0), 'light'), null);
  assert.equal(zonesAt(g, new THREE.Vector3(1, 5, 0)), null);     // above the 3 m cylinder
  assert.ok(inZone({ pos: new THREE.Vector3(), radius: 1, shape: 'sphere' }, new THREE.Vector3(0, 0.9, 0)));
  // hostiles only
  const z2 = zone(ctx, { key: 'k2', radius: 50, who: { owner: false, friends: false } });
  assert.ok(z2.has(b) && !z2.has(p));
  // global cap 8
  for (let i = 0; i < 10; i++) zone(ctx, { key: 'many' + i, radius: 1 });
  assert.equal(zoneCount(g), ZONE_CAP);
  // per key cap
  for (let i = 0; i < 6; i++) zone(ctx, { key: 'same', cap: 2, radius: 1 });
  assert.equal(zoneCount(g, 'same'), 2);
  g.events.emit('mode:start', {});
  assert.equal(zoneCount(g), 0);
  assert.ok(log.some((e) => e[0] === 'out' && e[1] === b));    // members exit on clear
});

test('tethers: pair pull + meet, leash, snap, gone, cut, ref, caps', () => {
  const g = stubGame(), p = stubPlayer(g), a = stubActor(g, { pos: [0, 0, 0] });
  a.center.set(0, 1, 0); p.center.set(4, 1, 0);
  const ctx = { game: g, owner: p, def: { id: 'static_tether' }, authority: true };
  let met = false, ticks = 0, endReason = null;
  const t = tether(ctx, { a, b: p, pull: 4, life: 5, onMeet: () => { met = true; }, onTick: () => ticks++, onEnd: (t, r) => { endReason = r; } });
  near(t.length, 4);
  g.step(0.1);
  assert.ok(a.extVel.x > 0); assert.ok(p.vels.length === 1 && p.vels[0].x < 0);
  assert.ok(ticks >= 0);
  a.center.set(3.6, 1, 0); g.step(0.1);
  assert.ok(met); assert.equal(endReason, 'met');
  // leash: b pulled back only beyond length
  const t2 = tether(ctx, { a: [0, 1, 0], b: a, mode: 'leash', length: 5, pull: 4, life: 5 });
  a.center.set(3, 1, 0); a.extVel.set(0, 0, 0); g.step(0.1); near(a.extVel.x, 0);
  a.center.set(8, 1, 0); g.step(0.1); assert.ok(a.extVel.x < 0);
  a.center.set(30, 1, 0); g.step(0.1); assert.ok(!t2.alive);                  // snapped (> 18 m)
  const t3 = tether(ctx, { a: [0, 1, 0], b: a, mode: 'rope', length: 50, life: 5 });
  a.alive = false; g.step(0.1); assert.ok(!t3.alive); a.alive = true;
  const t4 = tether(ctx, { a: [0, 1, 0], b: [0, 1, 10], mode: 'rope', length: 50, life: 5 });
  assert.equal(cutTethers(g, new THREE.Vector3(-1, 1, 5), new THREE.Vector3(1, 1, 5)), 1); assert.ok(!t4.alive);
  const ref = tetherRef(a); assert.equal(ref.k, 'c');
  const t5 = tether(ctx, { a: ref, b: tetherRef([1, 2, 3]), mode: 'rope', length: 99, life: 5 });
  assert.equal(t5.a.obj, a); assert.equal(t5.b.kind, 'point');
  for (let i = 0; i < 9; i++) tether(ctx, { key: 'x' + i, a: [0, 0, 0], b: [0, 0, 1], mode: 'rope', length: 9 });
  assert.equal(tetherCount(g), TETHER_CAP);
  g.events.emit('mode:end', {}); assert.equal(tetherCount(g), 0);
});

test('runtime: idle ticker does no work; PieceHistory ring records, interpolates and recycles', () => {
  const g = stubGame();
  const r = rt(g);
  applyStatus(g, stubActor(g), 'mark', 0.05);
  g.step(0.1, 3);
  const f = r.frames; g.step(0.1, 10); assert.equal(r.frames, f);      // nothing active: no system ran
  const h = new PieceHistory();
  const pc = { id: 7, alive: true, static: true, position: new THREE.Vector3(0, 2, 0), quaternion: new THREE.Quaternion() };
  h.track(pc, 0); pc.static = false;
  for (let i = 1; i <= 20; i++) { pc.position.y = 2 - i * 0.1; h.step(i / HISTORY.HZ); }
  const o = new THREE.Vector3(), q = new THREE.Quaternion();
  assert.ok(h.sample(pc, 0, o, q)); near(o.y, 0, 1e-6);
  assert.ok(h.sample(pc, 0.55, o, q)); near(o.y, 0.55, 1e-6);
  assert.ok(h.sample(pc, 99, o, q)); near(o.y, 2, 1e-6);                 // clamped to the static pose
  assert.equal(h.forEachNear(new THREE.Vector3(0, 0, 0), 1, () => {}), 1);
  for (let i = 0; i < HISTORY.MAX + 4; i++) h.track({ id: 100 + i, alive: true, position: new THREE.Vector3(), quaternion: new THREE.Quaternion() }, 10 + i);
  assert.equal(h.count, HISTORY.MAX); assert.ok(!h.has(pc));            // the oldest track was recycled
  pc.alive = false; h.clear(); assert.equal(h.count, 0);
});


test('PieceHistory.step records 96 pieces without allocating (heap check with --expose-gc)', () => {
  const h = new PieceHistory();
  const P = [];
  for (let i = 0; i < HISTORY.MAX; i++) { const p = { id: i + 1, alive: true, static: false, position: new THREE.Vector3(i, 1, 0), quaternion: new THREE.Quaternion() }; P.push(p); h.track(p, 0); }
  let t = 0;
  for (let f = 0; f < 200; f++) { t += 1 / 72; for (const p of P) p.position.y += 0.001; h.step(t); }    // warm
  if (typeof globalThis.gc !== 'function') { console.log('   (no --expose-gc: heap check skipped)'); return; }
  globalThis.gc(); const m0 = process.memoryUsage().heapUsed;
  let recs = 0;
  for (let f = 0; f < 72 * 600; f++) { const k = f % 792; if (k === 0) h.nextT = 0; const c0 = h.nextT; h.step(k / 72); if (h.nextT !== c0) recs++; }   // 0..11 s windows (inside TRACK_FOR)
  globalThis.gc(); const m1 = process.memoryUsage().heapUsed;
  console.log(`   heap delta over 43200 steps (${recs} x 96 recorded samples): ${((m1 - m0) / 1024).toFixed(1)} KB`);
  assert.ok(recs > 4000);
  assert.ok(m1 - m0 < 64 * 1024, `history step allocates (${m1 - m0} bytes)`);
});

console.log(`\n${n} tests passed`);
