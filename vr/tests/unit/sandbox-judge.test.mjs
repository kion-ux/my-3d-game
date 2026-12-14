// Unit tests: 試し斬り judge (src/sandbox/judge.js), pure scoring of practice cuts.
// Run: node tests/unit/sandbox-judge.test.mjs
import assert from 'node:assert/strict';
import { classify, judgeCut, updateStreak, newStreak, newRing, ringWrite, ringSpeedAt, ringWobble, rankOf, multiName, nameMatches, newResult } from '../../src/sandbox/judge.js';

let n = 0;
const test = (name, fn) => { fn(); n++; console.log('ok', name); };
const norm = (v) => { const l = Math.hypot(...v); return v.map((x) => x / l); };
const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
const D = Math.PI / 180;

/** A planar swing: blade axis `ax` (pointing away from the player), swing direction `dir`; ring of 16 samples at
 *  72 Hz with the tip moving at `v` m/s through the hit point at t = 1, slowing by `slow` after the hit, plus an
 *  out-of-plane wobble amplitude. */
function swing({ ax, dir, v = 6, slow = 1, wob = 0, hitT = 1 }) {
  const n = norm(cross(ax, dir));
  const r = newRing(), p = [0, 1.2, -1];
  const dt = 1 / 72;
  for (let i = 0; i < 16; i++) {
    const t = hitT - 10 * dt + i * dt;
    const rel = t - hitT, s = rel <= 0 ? v * rel : v * slow * rel;
    const w = wob * Math.sin(i * 2.1);
    const tip = [p[0] + dir[0] * s + n[0] * w, p[1] + dir[1] * s + n[1] * w, p[2] + dir[2] * s + n[2] * w];
    ringWrite(r, t, tip[0] - ax[0] * 0.9, tip[1] - ax[1] * 0.9, tip[2] - ax[2] * 0.9, tip[0], tip[1], tip[2]);
  }
  return { ring: r, cut: { normal: n, axis: [0, 1, 0], point: p, dir, right: [1, 0, 0], t: hitT, speed: v, thrust: false, hand: 'right', q: 0.9, va: 1, vb: 1, pieces: 3, multi: 1, kind: 'mat' } };
}

test('classify: named cuts', () => {
  assert.equal(classify(5, -1, 0, false), 'yoko_r');
  assert.equal(classify(5, 1, 0, false), 'yoko_l');
  assert.equal(classify(45, -0.7, -0.7, false), 'kesa');
  assert.equal(classify(45, 0.7, -0.7, false), 'gyaku_kesa');
  assert.equal(classify(45, 0.7, -0.7, false, 'left'), 'kesa', 'left hand mirrored');
  assert.equal(classify(45, -0.7, 0.7, false), 'kiriage');
  assert.equal(classify(85, 0, -1, false), 'karatake');
  assert.equal(classify(30, 0, 0, true), 'tsuki');
  assert.ok(nameMatches('yoko_r', 'yoko') && nameMatches('yoko_l', 'yoko') && !nameMatches('kesa', 'yoko'));
});

test('tilt from the plane: horizontal swing 0 deg, 45 deg diagonal, vertical 90 deg', () => {
  const h = swing({ ax: [0, 0, -1], dir: [-1, 0, 0] });
  const r = judgeCut(h.cut, h.ring, null);
  assert.ok(r.tilt < 0.5, `horizontal tilt ${r.tilt}`);
  assert.equal(r.name, 'yoko_r');
  const dg = norm([-1, -1, 0]);
  const k = swing({ ax: [0, 0, -1], dir: dg });
  const rk = judgeCut(k.cut, k.ring, null);
  assert.ok(Math.abs(rk.tilt - 45) < 0.5, `kesa tilt ${rk.tilt}`);
  assert.equal(rk.name, 'kesa');
  assert.equal(rk.label, '袈裟斬り');
  for (const deg of [10, 30, 60]) {
    const d = [-Math.cos(deg * D), -Math.sin(deg * D), 0];
    const s = swing({ ax: [0, 0, -1], dir: d });
    assert.ok(Math.abs(judgeCut(s.cut, s.ring, null).tilt - deg) < 0.5, `tilt ${deg}`);
  }
  const v = swing({ ax: [0, 0, -1], dir: [0, -1, 0] });
  assert.equal(judgeCut(v.cut, v.ring, null).name, 'karatake');
});

test('ring: speed and wobble', () => {
  const s = swing({ ax: [0, 0, -1], dir: [-1, 0, 0], v: 6.2 });
  assert.ok(Math.abs(ringSpeedAt(s.ring, 1) - 6.2) < 0.05, `speed ${ringSpeedAt(s.ring, 1)}`);
  assert.ok(ringWobble(s.ring, 1, s.cut.normal, s.cut.point) < 1e-4, 'planar swing: no wobble');
  const w = swing({ ax: [0, 0, -1], dir: [-1, 0, 0], wob: 0.03 });
  const wb = ringWobble(w.ring, 1, w.cut.normal, w.cut.point);
  assert.ok(wb > 0.01 && wb < 0.04, `wobble ${wb}`);
  const r0 = judgeCut(s.cut, s.ring, null), r1 = judgeCut(w.cut, w.ring, null);
  assert.equal(r0.hasuji, 100);
  assert.ok(r1.hasuji < 70, `wobbly hasuji ${r1.hasuji}`);
  assert.ok(r1.score < r0.score);
  // a missing ring (desktop animation) falls back to the blade edge quality
  const r2 = judgeCut(s.cut, null, null);
  assert.equal(r2.hasuji, 90);
});

test('follow-through: 良 / 可 / 止', () => {
  const f = (slow) => { const s = swing({ ax: [0, 0, -1], dir: [-1, 0, 0], slow }); return judgeCut(s.cut, s.ring, null); };
  assert.equal(f(1).followLabel, '良');
  assert.equal(f(0.6).followLabel, '可');
  assert.equal(f(0.1).followLabel, '止');
});

test('cleanness, graze, score weights and ranks', () => {
  const s = swing({ ax: [0, 0, -1], dir: [-1, 0, 0], v: 8 });
  const r = judgeCut(s.cut, s.ring, null);
  assert.equal(r.score, 100, `perfect ${r.score}`);
  assert.equal(r.rank, '極');
  s.cut.va = 0.01; s.cut.vb = 1;
  const g = judgeCut(s.cut, s.ring, null);
  assert.ok(g.graze && g.score === 0 && g.name === 'kasuri');
  s.cut.va = 0.1; s.cut.vb = 0.9;     // clean 0.1 -> cleanScore 0.5
  assert.equal(judgeCut(s.cut, s.ring, null).score, 93);
  s.cut.va = 1; s.cut.vb = 1; s.cut.speed = 3;   // speedScore 0
  assert.equal(judgeCut(s.cut, s.ring, null).score, 75);
  s.cut.kind = 'bamboo'; s.cut.speed = 6.5;      // bamboo: (6.5 - 4) / 5 = 0.5
  assert.equal(judgeCut(s.cut, s.ring, null).score, 88);
  assert.deepEqual([rankOf(95), rankOf(80), rankOf(55), rankOf(10)], ['極', '上', '中', '下']);
});

test('course: wanted name and tilt', () => {
  const k = swing({ ax: [0, 0, -1], dir: norm([-1, -1, 0]), v: 8 });
  const ok = judgeCut(k.cut, k.ring, { wanted: { name: 'kesa', tilt: 45 } });
  assert.ok(ok.angleScore > 0.99); assert.ok(ok.wantedOk);
  const off = judgeCut(k.cut, k.ring, { wanted: { name: 'kesa', tilt: 30 } });
  assert.ok(Math.abs(off.angleScore - 0.4) < 0.02, `15 deg off ${off.angleScore}`);
  const wrong = judgeCut(k.cut, k.ring, { wanted: { name: 'kiriage' } });
  assert.equal(wrong.angleScore, 0); assert.ok(!wrong.wantedOk);
  const y = swing({ ax: [0, 0, -1], dir: [1, 0, 0], v: 8 });
  assert.ok(judgeCut(y.cut, y.ring, { wanted: { name: 'yoko', tilt: 0 } }).wantedOk);
});

test('spell cut: angle + cleanness only; rope profile', () => {
  const c = { normal: [0, 1, 0], axis: [0, 1, 0], point: [0, 1, 0], dir: null, right: [1, 0, 0], t: 0, speed: null, va: 1, vb: 1, pieces: 2, kind: 'mat' };
  const r = judgeCut(c, null, null);
  assert.ok(r.spell && r.speed === null && r.hasuji === null && r.score === 100);
  assert.ok(r.name === 'yoko_r' || r.name === 'yoko_l');
  c.kind = 'rope'; c.rope = 0;
  assert.equal(judgeCut(c, null, null).score, 0, 'disc hit scores 0');
});

test('streak and totals', () => {
  const st = newStreak();
  const good = { score: 80 }, bad = { score: 40 };
  updateStreak(st, good, 0); updateStreak(st, good, 2); updateStreak(st, good, 4);
  assert.equal(st.streak, 3);
  assert.equal(st.total, 88 + 96 + 104);
  updateStreak(st, good, 10);                 // > 5 s later: a new streak
  assert.equal(st.streak, 1);
  updateStreak(st, bad, 11);
  assert.equal(st.streak, 0);
  assert.equal(st.best, 3);
  updateStreak(st, { miss: true }, 12);
  assert.equal(st.cuts, 5, 'a miss is not a cut');
  assert.equal(multiName(3), '三本抜き'); assert.equal(multiName(5), '五本抜き'); assert.equal(multiName(1), '');
});

test('judgeCut reuses the out object (no allocation per cut)', () => {
  const out = newResult();
  const s = swing({ ax: [0, 0, -1], dir: [-1, 0, 0] });
  assert.equal(judgeCut(s.cut, s.ring, null, out), out);
});

console.log(`${n} passed`);
