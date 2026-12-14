// 試し斬り JUDGE (design sandbox.md 2.8.3): pure scoring of one practice cut. No three.js, no DOM: plain numbers and
// [x, y, z] arrays, unit-tested in node (tests/unit/sandbox-judge.test.mjs).
//
//   classify(tilt, dx, dy, thrust, hand) -> 'yoko_r' | 'yoko_l' | 'kesa' | 'gyaku_kesa' | 'kiriage' | 'karatake' | 'tsuki'
//   judgeCut(cut, samples, course) -> CutResult (a reused object when `out` is passed: judgeCut(cut, s, c, out))
//   updateStreak(state, result, t) -> state            newStreak() -> { streak, best, lastT, total, cuts }
//   ringWrite(ring, t, bx, by, bz, tx, ty, tz)         newRing() -> { buf: Float32Array(16 * 7), w: 0 }
//   rankOf(score), multiName(n), NAMES, RANK_COLORS
//
// cut = {
//   normal [3] cut plane normal (unit)      axis [3] target body axis (unit, world)      point [3] hit point
//   dir [3] | null swing direction (unit)   right [3] player right (unit, horizontal)    t  hit time (s)
//   speed (m/s) | null (spells / trace)     thrust bool    hand 'right' | 'left'        q blade edge quality 0..1 | null
//   va, vb  volumes of the two halves (m^3, 0 when a half is missing)                    pieces  alive pieces after
//   multi  targets cut by the same hand within 0.35 s (this one included)                kind  'mat' | 'bamboo' | ...
//   rope  (kind 'rope') 1 rope cut + disc intact, 0 disc hit
// }
// samples = { buf: Float32Array(16 * 7), w } ring of blade poses (t, base xyz, tip xyz), or null
// course  = { wanted: { name?, tilt? } } | null (free practice: angleScore 1)

export const NAMES = Object.freeze({
  yoko_r: '右薙ぎ', yoko_l: '左薙ぎ', kesa: '袈裟斬り', gyaku_kesa: '逆袈裟', kiriage: '斬り上げ', karatake: '唐竹割り', tsuki: '突き',
  kasuri: 'かすり',
});
/** Family label used when a course asks for 'yoko' (either horizontal cut). */
export const FAMILY = Object.freeze({ yoko_r: 'yoko', yoko_l: 'yoko' });
export const RANK_COLORS = Object.freeze({ 極: '#ffd36a', 上: '#9fe0ff', 中: '#d8e0d0', 下: '#b0a0a0' });
const NUM = ['', '一', '二', '三', '四', '五', '六', '七', '八', '九', '十'];

export const RING_N = 16, RING_STRIDE = 7;
export const newRing = () => ({ buf: new Float32Array(RING_N * RING_STRIDE), w: 0 });
export function ringWrite(r, t, bx, by, bz, tx, ty, tz) {
  const o = (r.w % RING_N) * RING_STRIDE, b = r.buf;
  b[o] = t; b[o + 1] = bx; b[o + 2] = by; b[o + 3] = bz; b[o + 4] = tx; b[o + 5] = ty; b[o + 6] = tz;
  r.w++;
}

const clamp = (v, lo, hi) => (v < lo ? lo : v > hi ? hi : v);
const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const DEG = 180 / Math.PI;

export const rankOf = (s) => (s >= 90 ? '極' : s >= 75 ? '上' : s >= 50 ? '中' : '下');
/** 「三本抜き」 for 3 (2..10), '' for 0 / 1. */
export const multiName = (n) => (n >= 2 ? `${NUM[Math.min(10, n)]}本抜き` : '');

/**
 * Named cut from the tilt (deg, 0 = straight across the body), the swing's sideways component dx (+ = toward the
 * player's right), its vertical component dy and the thrust flag. hand: 'right' (default) or 'left' (mirrored:
 * 袈裟 starts on the hand's own shoulder and runs down across the body).
 */
export function classify(tilt, dx, dy, thrust, hand = 'right') {
  if (thrust) return 'tsuki';
  if (tilt < 15) return dx < 0 ? 'yoko_r' : 'yoko_l';
  const across = hand === 'left' ? dx > 0 : dx < 0;      // moving away from the hand's own side
  if (tilt > 70) return dy > 0.25 ? 'kiriage' : 'karatake';
  if (dy > 0.25) return 'kiriage';
  return across ? 'kesa' : 'gyaku_kesa';
}

/** Does a named cut satisfy a wanted name ('yoko' accepts both horizontal cuts)? */
export function nameMatches(name, wanted) {
  if (!wanted) return true;
  return name === wanted || FAMILY[name] === wanted;
}

// blade tip of ring sample i (0 = oldest) -> index into buf
function ringIndex(r, i) {
  const n = Math.min(r.w, RING_N);
  return ((r.w - n + i) % RING_N) * RING_STRIDE;
}

/** Tip speed (m/s) of the ring at time t: over the last sample interval that ends at or before t (+3 ms), or -1. */
export function ringSpeedAt(r, t) {
  if (!r) return -1;
  const n = Math.min(r.w, RING_N), b = r.buf;
  let best = -1, bt = -Infinity;
  for (let i = 1; i < n; i++) {
    const o0 = ringIndex(r, i - 1), o1 = ringIndex(r, i);
    const dt = b[o1] - b[o0];
    if (!(dt > 1e-5) || b[o1] > t + 0.003 || b[o1] <= bt) continue;
    bt = b[o1];
    const dx = b[o1 + 4] - b[o0 + 4], dy = b[o1 + 5] - b[o0 + 5], dz = b[o1 + 6] - b[o0 + 6];
    best = Math.sqrt(dx * dx + dy * dy + dz * dz) / dt;
  }
  return t - bt < 0.05 ? best : -1;
}

/** RMS distance (m) of the ring's tip samples within +-win s of t from the plane (normal n through point p), or -1. */
export function ringWobble(r, t, n, p, win = 0.06) {
  if (!r) return -1;
  const cnt = Math.min(r.w, RING_N), b = r.buf;
  let s = 0, k = 0;
  for (let i = 0; i < cnt; i++) {
    const o = ringIndex(r, i);
    if (Math.abs(b[o] - t) > win) continue;
    const d = n[0] * (b[o + 4] - p[0]) + n[1] * (b[o + 5] - p[1]) + n[2] * (b[o + 6] - p[2]);
    s += d * d; k++;
  }
  return k >= 2 ? Math.sqrt(s / k) : -1;
}

/** Fresh result object (judgeCut fills it). */
export function newResult() {
  return { tilt: 0, name: 'kasuri', label: '', speed: null, hasuji: null, follow: null, followLabel: '', clean: 0, graze: false, pieces: 0, multi: 1, score: 0, rank: '下', angleScore: 1, wantedOk: true, spell: false };
}

/**
 * Judge one cut. samples may be null (spells: speed / wobble / follow are n/a). Returns `out` (or a new object).
 */
export function judgeCut(cut, samples, course, out = newResult()) {
  const n = cut.normal, A = cut.axis || [0, 1, 0];
  const tilt = Math.acos(clamp(Math.abs(dot(n, A)), 0, 1)) * DEG;
  out.tilt = tilt;
  // swing direction in the player's frame (spells without a swing: horizontal cut reads as 横, the rest by the plane)
  const d = cut.dir;
  let dx = 0, dy = 0;
  if (d) { dx = cut.right ? dot(d, cut.right) : d[0]; dy = d[1]; }
  else {
    // no swing (spell / trace): the steepest descent direction inside the plane stands in for the swing
    dy = -Math.sqrt(Math.max(0, 1 - n[1] * n[1]));
    dx = cut.right ? -dot(n, cut.right) * Math.sign(n[1] || 1) : 0;
  }
  const name = classify(tilt, dx, dy, !!cut.thrust, cut.hand || 'right');
  // cleanness: the smaller half's share of the volume
  const va = cut.va || 0, vb = cut.vb || 0;
  const clean = va > 0 && vb > 0 ? Math.min(va, vb) / (va + vb) : 0;
  out.clean = clean;
  out.graze = clean < 0.04;
  out.pieces = cut.pieces || 0;
  out.multi = Math.max(1, cut.multi || 1);
  out.spell = cut.speed == null;
  out.name = out.graze ? 'kasuri' : name;
  out.label = NAMES[out.name] || '';
  // angle: free practice 1; in a course 1 - |tilt - wanted| / 25, 0 for the wrong named cut
  const w = course && course.wanted;
  let ang = 1;
  out.wantedOk = true;
  if (w) {
    if (w.name && !nameMatches(name, w.name)) { ang = 0; out.wantedOk = false; }
    else if (Number.isFinite(w.tilt)) ang = 1 - clamp(Math.abs(tilt - w.tilt) / 25, 0, 1);
  }
  out.angleScore = ang;
  const cleanScore = clamp(clean / 0.2, 0, 1);
  if (out.spell) {
    out.speed = null; out.hasuji = null; out.follow = null; out.followLabel = '';
    out.score = out.graze ? 0 : Math.round(100 * (0.6 * ang + 0.4 * cleanScore));
  } else {
    const v = cut.speed;
    out.speed = v;
    // 刃筋: wobble of the blade tip around the hit; without usable samples (desktop animated swing) the blade's own
    // edge quality stands in
    const ringV = ringSpeedAt(samples, cut.t);
    const wob = ringV > 1 ? ringWobble(samples, cut.t, n, cut.point) : -1;
    out.hasuji = wob >= 0 ? Math.round(100 * (1 - clamp(wob / 0.05, 0, 1))) : Math.round(100 * clamp(cut.q ?? 0.85, 0, 1));
    const after = ringV > 1 ? ringSpeedAt(samples, cut.t + 0.04) : -1;
    out.follow = after >= 0 && ringV > 0 ? clamp(after / ringV, 0, 1) : null;
    out.followLabel = out.follow == null ? '' : out.follow >= 0.75 ? '良' : out.follow >= 0.45 ? '可' : '止';
    const v0 = cut.kind === 'bamboo' ? 4 : 3;
    const speedScore = clamp((v - v0) / 5, 0, 1);
    out.score = out.graze ? 0 : Math.round(35 * out.hasuji / 100 + 25 * speedScore + 25 * ang + 15 * cleanScore);
  }
  if (cut.kind === 'rope' && cut.rope === 0) out.score = 0;     // the disc was hit, not the rope
  out.rank = rankOf(out.score);
  return out;
}

export const newStreak = () => ({ streak: 0, best: 0, lastT: -1e9, total: 0, cuts: 0 });

/** Streak bookkeeping: score >= 60 within 5 s of the previous good cut keeps the streak; anything else resets it. */
export function updateStreak(state, result, t) {
  if (!result || result.graze || result.score < 60 || result.miss) state.streak = 0;
  else {
    if (t - state.lastT > 5) state.streak = 0;
    state.streak++;
    state.lastT = t;
  }
  state.best = Math.max(state.best, state.streak);
  if (result && !result.miss) {
    state.cuts++;
    state.total += Math.round((result.score || 0) * (1 + 0.1 * Math.min(state.streak, 10)));
  }
  return state;
}

/** A swing that passed a fresh target without cutting it (or a graze) breaks the streak. */
export function missStreak(state) { state.streak = 0; return state; }
