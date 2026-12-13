// 断弧 TRACE CUT (ゆびでなぞる切断): the cutting magic drawn with the two-finger sword sign.
//
// The player traces lines in the air with the index + middle fingertips (VR: trigger held; desktop: left drag paints at
// the crosshair). Each finished stroke hangs in the air as a glowing line; up to TRACE.STROKES_MAX strokes can be stacked
// (crossing allowed). The release (VR: grip; desktop: the other mouse button or the grip key) projects every stroke from
// the eye: each stroke segment becomes a planar PANEL through the eye bounded by the two rays through its end points
// (from the fingertips out to TRACE.RANGE m). Everything under the drawn line as the player SAW it is cut along those
// panels: pieces (houses, trees, rocks) by pieces.slicePiece, creatures / humans through onCut with a region limited to
// the drawn shape, flesh pieces by sever.cutAt, the ground by one batched trench.
//
// Geometry (one panel, stroke eye E, near distance d0, unit rays u = u_i, w = u_i+1):
//   n = normalize(u x w) (plane n.p = n.E)  m_a = normalize(n x u)  m_b = normalize(w x n)  c = normalize(u + w)
//   f1 = m_a.(p-E) >= 0 (side ray u)  f2 = m_b.(p-E) >= 0 (side ray w)  f3 = c.(p-E) - d0 cosH >= 0  f4 = R cosH - c.(p-E) >= 0
//   (cosH = c.u). Adjacent panels share their side ray exactly, so a curve / zig-zag cuts as a fan with no gaps.
//
// Network payload (one 'c' message through ctx.cast, power 1): extra = { tc: 1, k: [S0, S1, ...] } with
//   S = [ex, ey, ez, d0, a0, b0, a1, b1, ...] integers: eye offset from payload.origin (cm), fingertip distance (cm),
//   per point world yaw a = round(1000 atan2(x, -z)) and pitch b = round(1000 asin(y)) (mrad). The caster's own execute
//   decodes the SAME integers, so every machine cuts identical planes. Previews (power 0, no cost, no cut) let the
//   opponent see the lines while they are drawn: { tc: 2, i, k: [S] } adds stroke i, { tc: 3, i } drops strokes >= i.
//
// Exports: TRACE (tuning), costOf / cooldownOf, Stroke, quantDir / dequantDir, simplifyDirs, encodeStroke,
//   decodeStrokes, buildPanels, panelF, panelHitVerts, panelHitSphere, panelHitCapsule, panelRegion, StrokeBuilder,
//   TraceSet (hovering lines entity), TraceCut (release entity), startTraceCut, traceExecute, LocalTrace (the local
//   player's input state machine used by rift.js), traceStats (last release stats, tests).
import * as THREE from 'three';
import * as kit from './kit.js';
import { clampPos } from '../net/protocol.js';

const DEG = Math.PI / 180;
export const TRACE = {
  RANGE: 40, FLASH: 0.12, SWEEP: 0.30, CATCHUP: 1.0, FRONT_FADE: 0.22,
  STROKES_MAX: 6, PTS_MAX: 30, RAW_MAX: 192,
  SPACING: 0.006, FLAT_SPACING: 0.25 * DEG, SMOOTH_RATE: 35,
  RDP_TOL: 0.45 * DEG, MIN_KEEP: 0.4 * DEG, MIN_SEG: 0.2 * DEG, MIN_ANG: 2.5 * DEG, MIN_PATH: 0.03,
  TAP_LEN: 0.02, TAP_T: 0.25, FLAT_QUICK_T: 0.28, FLICK_T: 0.35, FLICK_SPEED: 2.8,
  STROKE_MAX_T: 4, EYE_DRIFT: 0.35, D0_MIN: 0.2, D0_MAX: 1.2, FLAT_DIST: 0.55, TIP_FWD: 0.058, TIP_SIDE: 0.022, TIP_UP: 0.007,
  IDLE_TIMEOUT: 12, FADE: 0.4, OFFSET_MAX: 300,
  COST_BASE: 25, COST_PER_RAD: 16, COST_FREE: 0.35, COST_MAX: 95,
  CD_BASE: 0.9, CD_PER: 0.12, CD_MAX: 1.6,
  DMG_FIRST: 42, DMG_MORE: 18, DMG_CAP: 78, ONCUT_MAX: 2, HIT_PAD: 0.15,
  SEP: 2.0, T_STRADDLE: 0.02, EPS: 0.03,
  CUTS_FRAME: { high: 12, quest: 8, low: 5 }, MS_FRAME: { high: 2.5, quest: 2.0, low: 1.5 }, CUT_CAP: { high: 160, quest: 96, low: 56 },
  LOOSE_CAP: { high: 120, quest: 80, low: 48 }, LOOSE_FRAME: 24, LOOSE_T: 2.0,
  FLESH_MAX: 4, TRENCH_DEPTH: 0.30, TRENCH_WIDTH: 0.25, TRENCH_MAX: 40, TRENCH_SKIP_NEAR: 2.5, SPLASH_MAX: 6, SPRAY_MAX: 8,
  PREVIEW_RATE: 4, REMOTE_MIN_GAP: 0.6, SEAM_MAX: 96, SEAM_PTS: 10, SEAM_LIFE: 0.85, SEAM_KEEP: 0.35, LIVE_MAX: 4, BAND_MAX: 8,
  SEAM_MS: { high: 1.0, quest: 0.8, low: 0.6 },
};
const ANG_MAX = TRACE.COST_FREE + (TRACE.COST_MAX - TRACE.COST_BASE) / TRACE.COST_PER_RAD;   // 4.725 rad: the cost cap
TRACE.ANG_MAX = ANG_MAX;
/** Mana cost of a release with total angular length L (rad). */
export function costOf(L) { return Math.min(TRACE.COST_MAX, TRACE.COST_BASE + TRACE.COST_PER_RAD * Math.max(0, L - TRACE.COST_FREE)); }
/** Angular length (rad) a mana budget pays for. */
export function angForCost(c) { return TRACE.COST_FREE + (Math.max(TRACE.COST_BASE, c) - TRACE.COST_BASE) / TRACE.COST_PER_RAD; }
/** Cooldown after a release of n strokes. */
export function cooldownOf(n) { return Math.min(TRACE.CD_MAX, TRACE.CD_BASE + TRACE.CD_PER * n); }

const clamp = (x, a, b) => (x < a ? a : x > b ? b : x);
const COL = { r: 1, g: 0.23, b: 0.31 };            // 断弧 red (linear-ish, as colorOf('#ff3b4e'))
const HOT = { r: 1, g: 0.72, b: 0.62 };
const _v = new THREE.Vector3(), _w = new THREE.Vector3(), _a = new THREE.Vector3(), _b = new THREE.Vector3();
const _p = new THREE.Vector3(), _q = new THREE.Vector3(), _up = new THREE.Vector3(0, 1, 0);
const _plane = new THREE.Plane();
const _hit = { center: new THREE.Vector3(), radius: 0 };
const _combat = [];
const _f4 = new Float64Array(4);

// =====================================================================================================================
// strokes: quantised eye-relative directions
// =====================================================================================================================
/** One stroke as cut: eye E, fingertip distance d0, n unit rays u (dequantised from q, the network integers). */
export class Stroke {
  constructor() {
    this.E = new Float64Array(3); this.d0 = 0.5; this.n = 0; this.ang = 0; this.t = 0;
    this.u = new Float64Array(TRACE.PTS_MAX * 3); this.q = new Int16Array(TRACE.PTS_MAX * 2);
  }
  copy(s) { this.E.set(s.E); this.d0 = s.d0; this.n = s.n; this.ang = s.ang; this.t = s.t; this.u.set(s.u); this.q.set(s.q); return this; }
  /** Angular length (rad) from the rays. */
  measure() {
    let L = 0;
    for (let j = 1; j < this.n; j++) L += angleBetween(this.u, (j - 1) * 3, this.u, j * 3);
    this.ang = L;
    return L;
  }
  /** World point of ray j at eye distance r into out (Vector3). */
  at(j, r, out) { const u = this.u, E = this.E; return out.set(E[0] + u[j * 3] * r, E[1] + u[j * 3 + 1] * r, E[2] + u[j * 3 + 2] * r); }
}
function angleBetween(A, i, B, j) {
  const d = A[i] * B[j] + A[i + 1] * B[j + 1] + A[i + 2] * B[j + 2];
  const cx = A[i + 1] * B[j + 2] - A[i + 2] * B[j + 1], cy = A[i + 2] * B[j] - A[i] * B[j + 2], cz = A[i] * B[j + 1] - A[i + 1] * B[j];
  return Math.atan2(Math.sqrt(cx * cx + cy * cy + cz * cz), d);
}
/** Quantise a unit direction into world yaw / pitch mrad integers (q[i*2], q[i*2+1]). */
export function quantDir(x, y, z, q, i) {
  q[i * 2] = Math.round(1000 * Math.atan2(x, -z));
  q[i * 2 + 1] = Math.round(1000 * Math.asin(clamp(y, -1, 1)));
}
/** Integers -> unit direction u[i*3..]. */
export function dequantDir(q, i, u) {
  const a = q[i * 2] / 1000, b = q[i * 2 + 1] / 1000, cb = Math.cos(b);
  u[i * 3] = Math.sin(a) * cb; u[i * 3 + 1] = Math.sin(b); u[i * 3 + 2] = -Math.cos(a) * cb;
}

/**
 * Angular Ramer-Douglas-Peucker on unit directions dirs[0..n) (xyz). Kept indices are written to idx; returns the
 * count. The deviation of a direction p from the span (a, b) is its angle to the great-circle ARC a..b (sin of the
 * angle to the plane through the eye spanned by a and b while p lies inside the arc's wedge, else the chord distance to
 * the nearer end), so a straight drawn line (one plane through the eye) always simplifies to its 2 end points.
 * tol = max deviation (rad). Endpoints are always kept; points closer than TRACE.MIN_KEEP to the previous kept one are
 * dropped. Allocation free with the caller's scratch (keep, stack).
 */
export function simplifyDirs(dirs, n, tol, idx, keep, stack) {
  if (n <= 0) return 0;
  if (n === 1) { idx[0] = 0; return 1; }
  keep.fill(0, 0, n); keep[0] = 1; keep[n - 1] = 1;
  let sp = 0;
  stack[sp++] = 0; stack[sp++] = n - 1;
  while (sp > 0) {
    const hi = stack[--sp], lo = stack[--sp];
    if (hi - lo < 2) continue;
    const ax = dirs[lo * 3], ay = dirs[lo * 3 + 1], az = dirs[lo * 3 + 2];
    const bx = dirs[hi * 3], by = dirs[hi * 3 + 1], bz = dirs[hi * 3 + 2];
    let nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
    const nl = Math.sqrt(nx * nx + ny * ny + nz * nz), arc = nl > 1e-9 && ax * bx + ay * by + az * bz > -0.99;
    if (arc) { nx /= nl; ny /= nl; nz /= nl; }
    let best = -1, bd = tol;
    for (let j = lo + 1; j < hi; j++) {
      const px = dirs[j * 3], py = dirs[j * 3 + 1], pz = dirs[j * 3 + 2];
      let d;
      // inside the wedge: (a x p).n >= 0 and (p x b).n >= 0
      const wa = (ay * pz - az * py) * nx + (az * px - ax * pz) * ny + (ax * py - ay * px) * nz;
      const wb = (py * bz - pz * by) * nx + (pz * bx - px * bz) * ny + (px * by - py * bx) * nz;
      if (arc && wa >= 0 && wb >= 0) d = Math.abs(px * nx + py * ny + pz * nz);
      else {
        const da = (px - ax) ** 2 + (py - ay) ** 2 + (pz - az) ** 2, db = (px - bx) ** 2 + (py - by) ** 2 + (pz - bz) ** 2;
        d = Math.sqrt(Math.min(da, db));
      }
      if (d > bd) { bd = d; best = j; }
    }
    if (best < 0) continue;
    keep[best] = 1;
    stack[sp++] = lo; stack[sp++] = best; stack[sp++] = best; stack[sp++] = hi;
  }
  let m = 0;
  for (let j = 0; j < n; j++) {
    if (!keep[j]) continue;
    if (m > 0 && j !== n - 1 && angleBetween(dirs, idx[m - 1] * 3, dirs, j * 3) < TRACE.MIN_KEEP) continue;
    if (m > 1 && j === n - 1 && angleBetween(dirs, idx[m - 1] * 3, dirs, j * 3) < TRACE.MIN_KEEP) m--;   // keep the true end
    idx[m++] = j;
  }
  return m;
}

/** Integer array S for one stroke, eye relative to origin O ([x,y,z]). */
export function encodeStroke(s, O) {
  const out = new Array(4 + s.n * 2);
  out[0] = Math.round((s.E[0] - O[0]) * 100); out[1] = Math.round((s.E[1] - O[1]) * 100); out[2] = Math.round((s.E[2] - O[2]) * 100);
  out[3] = Math.round(clamp(s.d0, TRACE.D0_MIN, TRACE.D0_MAX) * 100);
  for (let j = 0; j < s.n * 2; j++) out[4 + j] = s.q[j];
  return out;
}

const isInt = (x) => typeof x === 'number' && Number.isFinite(x) && Math.floor(x) === x;
/**
 * Decode untrusted stroke arrays (the payload's k) relative to origin O into out[] (Stroke objects, at most
 * TRACE.STROKES_MAX). Bad strokes are dropped, the total angular length is truncated at the cost cap. Never throws.
 * Returns the number of strokes written.
 */
export function decodeStrokes(k, O, out, maxStrokes = TRACE.STROKES_MAX) {
  if (!Array.isArray(k) || !O) return 0;
  const ox = +O[0], oy = +O[1], oz = +O[2];
  if (!Number.isFinite(ox) || !Number.isFinite(oy) || !Number.isFinite(oz)) return 0;
  let count = 0, total = 0;
  for (let i = 0; i < k.length && count < maxStrokes && count < out.length; i++) {
    const S = k[i];
    if (!Array.isArray(S) || S.length < 8 || S.length > 4 + TRACE.PTS_MAX * 2 || (S.length & 1)) continue;
    let ok = true;
    for (let j = 0; j < S.length; j++) if (!isInt(S[j])) { ok = false; break; }
    if (!ok) continue;
    if (Math.abs(S[0]) > TRACE.OFFSET_MAX || Math.abs(S[1]) > TRACE.OFFSET_MAX || Math.abs(S[2]) > TRACE.OFFSET_MAX) continue;
    const s = out[count];
    s.E[0] = ox + S[0] / 100; s.E[1] = oy + S[1] / 100; s.E[2] = oz + S[2] / 100;
    s.d0 = clamp(S[3] / 100, TRACE.D0_MIN, TRACE.D0_MAX);
    const m = (S.length - 4) >> 1;
    let n = 0;
    for (let j = 0; j < m; j++) {
      const a = S[4 + j * 2], b = S[5 + j * 2];
      if (a < -3142 || a > 3142 || b < -1571 || b > 1571) { ok = false; break; }
      s.q[n * 2] = a; s.q[n * 2 + 1] = b;
      dequantDir(s.q, n, s.u);
      // drop degenerate segments; truncate at the cost cap
      if (n > 0) {
        const seg = angleBetween(s.u, (n - 1) * 3, s.u, n * 3);
        if (seg < TRACE.MIN_SEG) continue;
        if (total + seg > ANG_MAX) break;
        total += seg;
      }
      n++;
    }
    if (!ok || n < 2) continue;
    s.n = n; s.measure();
    count++;
  }
  return count;
}

// =====================================================================================================================
// panels
// =====================================================================================================================
export const PS = 24;          // doubles per panel
// layout: 0-2 n, 3 n.E, 4-6 E, 7-9 m_a, 10-12 m_b, 13-15 c, 16 near (d0 cosH), 17 far (R cosH), 18 stroke, 19 start ray j,
//         20 cosH, 21 far distance R' (ward clamp), 22 ground-done flag, 23 end ray (j + 1 unless a degenerate ray was
//         skipped: the next panel then starts at the last used ray, so the fan never has a gap)
const MAX_PANELS = TRACE.STROKES_MAX * (TRACE.PTS_MAX - 1);

/** Build the panels of strokes[0..count) into P (Float64Array(MAX_PANELS*PS)). Writes stroke ranges into
 *  range (Int16Array(STROKES_MAX*2)). Returns the panel count. */
export function buildPanels(strokes, count, R, P, range) {
  let np = 0;
  const sinMin = Math.sin(TRACE.MIN_SEG);
  for (let s = 0; s < count; s++) {
    const st = strokes[s], u = st.u, E = st.E;
    range[s * 2] = np;
    let j = 0;
    for (let jb = 1; jb < st.n; jb++) {
      const ux = u[j * 3], uy = u[j * 3 + 1], uz = u[j * 3 + 2], wx = u[jb * 3], wy = u[jb * 3 + 1], wz = u[jb * 3 + 2];
      let nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
      const nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
      if (nl < sinMin) continue;
      nx /= nl; ny /= nl; nz /= nl;
      let ax = ny * uz - nz * uy, ay = nz * ux - nx * uz, az = nx * uy - ny * ux;          // n x u
      let al = Math.sqrt(ax * ax + ay * ay + az * az); ax /= al; ay /= al; az /= al;
      let bx = wy * nz - wz * ny, by = wz * nx - wx * nz, bz = wx * ny - wy * nx;          // w x n
      let bl = Math.sqrt(bx * bx + by * by + bz * bz); bx /= bl; by /= bl; bz /= bl;
      let cx = ux + wx, cy = uy + wy, cz = uz + wz;
      const cl = Math.sqrt(cx * cx + cy * cy + cz * cz); cx /= cl; cy /= cl; cz /= cl;
      const cosH = cx * ux + cy * uy + cz * uz;
      const o = np * PS;
      P[o] = nx; P[o + 1] = ny; P[o + 2] = nz; P[o + 3] = nx * E[0] + ny * E[1] + nz * E[2];
      P[o + 4] = E[0]; P[o + 5] = E[1]; P[o + 6] = E[2];
      P[o + 7] = ax; P[o + 8] = ay; P[o + 9] = az; P[o + 10] = bx; P[o + 11] = by; P[o + 12] = bz;
      P[o + 13] = cx; P[o + 14] = cy; P[o + 15] = cz;
      P[o + 16] = st.d0 * cosH; P[o + 17] = R * cosH; P[o + 18] = s; P[o + 19] = j; P[o + 20] = cosH; P[o + 21] = R;
      P[o + 22] = 0; P[o + 23] = jb;
      np++;
      j = jb;
    }
    range[s * 2 + 1] = np;
  }
  return np;
}
/** Clamp panel k's far limit to eye distance r (ward). */
export function panelClampFar(P, k, r) { const o = k * PS; P[o + 21] = Math.min(P[o + 21], r); P[o + 17] = P[o + 21] * P[o + 20]; }
/** Signed plane distance of (x,y,z). */
export function panelSD(P, k, x, y, z) { const o = k * PS; return P[o] * x + P[o + 1] * y + P[o + 2] * z - P[o + 3]; }
/** f1..f4 of (x,y,z) into out (length 4); returns min. */
export function panelF(P, k, x, y, z, out = _f4) {
  const o = k * PS, ex = x - P[o + 4], ey = y - P[o + 5], ez = z - P[o + 6];
  const c = P[o + 13] * ex + P[o + 14] * ey + P[o + 15] * ez;
  out[0] = P[o + 7] * ex + P[o + 8] * ey + P[o + 9] * ez;
  out[1] = P[o + 10] * ex + P[o + 11] * ey + P[o + 12] * ez;
  out[2] = c - P[o + 16];
  out[3] = P[o + 17] - c;
  return Math.min(out[0], out[1], out[2], out[3]);
}
/**
 * Does panel k cut the convex point set verts[0..nv) (xyz)? The plane must bite at least T into both sides (pieces the
 * plane misses, slivers, and halves whose cut face already lies on this plane are rejected: idempotent), and no
 * boundary half-plane may separate the CUT FACE from the panel quad: the face (hull of the set on the plane) is the hull
 * of the crossing points of every vertex pair on opposite sides, and f1..f4 are linear, so each crossing point's f is
 * interpolated from its two vertices (a large piece leaning into the wedge above the plane while its section lies
 * beside the stroke's end is not cut). Conservative by eps.
 */
let _hv = new Float64Array(5 * 128);
export function panelHitVerts(P, k, verts, nv, T = TRACE.T_STRADDLE, eps = TRACE.EPS) {
  const o = k * PS, nx = P[o], ny = P[o + 1], nz = P[o + 2], nd = P[o + 3];
  if (_hv.length < nv * 5) _hv = new Float64Array(nv * 5);
  const S = _hv;
  const Ex = P[o + 4], Ey = P[o + 5], Ez = P[o + 6];
  let mn = Infinity, mx = -Infinity;
  for (let i = 0; i < nv; i++) {
    const x = verts[i * 3], y = verts[i * 3 + 1], z = verts[i * 3 + 2];
    const s = nx * x + ny * y + nz * z - nd;
    if (s < mn) mn = s; if (s > mx) mx = s;
    const ex = x - Ex, ey = y - Ey, ez = z - Ez, c = P[o + 13] * ex + P[o + 14] * ey + P[o + 15] * ez, q = i * 5;
    S[q] = s;
    S[q + 1] = P[o + 7] * ex + P[o + 8] * ey + P[o + 9] * ez;
    S[q + 2] = P[o + 10] * ex + P[o + 11] * ey + P[o + 12] * ez;
    S[q + 3] = c - P[o + 16];
    S[q + 4] = P[o + 17] - c;
  }
  if (!(mn < -T && mx > T)) return false;
  let m1 = -Infinity, m2 = -Infinity, m3 = -Infinity, m4 = -Infinity;
  for (let i = 0; i < nv; i++) {
    const a = i * 5, sa = S[a];
    if (sa < 0) continue;
    for (let j = 0; j < nv; j++) {
      const b = j * 5, sb = S[b];
      if (sb >= 0) continue;
      const t = sa / (sa - sb);
      const f1 = S[a + 1] + t * (S[b + 1] - S[a + 1]); if (f1 > m1) m1 = f1;
      const f2 = S[a + 2] + t * (S[b + 2] - S[a + 2]); if (f2 > m2) m2 = f2;
      const f3 = S[a + 3] + t * (S[b + 3] - S[a + 3]); if (f3 > m3) m3 = f3;
      const f4 = S[a + 4] + t * (S[b + 4] - S[a + 4]); if (f4 > m4) m4 = f4;
    }
  }
  return m1 >= -eps && m2 >= -eps && m3 >= -eps && m4 >= -eps;
}
/** Cheap sphere pre-test (piece bounding sphere, chunk sphere): plane within r and no half-plane beyond r. */
export function panelHitSphere(P, k, x, y, z, r) {
  if (Math.abs(panelSD(P, k, x, y, z)) > r) return false;
  return panelF(P, k, x, y, z) >= -r;
}
/**
 * Capsule A-B (radius r) vs panel k. outX = the hit point on the plane: of the axis crossing and 6 axis samples within
 * r of the plane (projected onto it), the one deepest inside the panel quad (a stroke drawn across one arm of an
 * upright body runs parallel to the body axis: the nearer END would be the head or the feet). Returns true on hit.
 */
export function panelHitCapsule(P, k, A, B, r, outX) {
  const sA = panelSD(P, k, A.x, A.y, A.z), sB = panelSD(P, k, B.x, B.y, B.z);
  if (sA * sB > 0 && Math.min(Math.abs(sA), Math.abs(sB)) > r) return false;
  const o = k * PS, nx = P[o], ny = P[o + 1], nz = P[o + 2];
  let best = -Infinity;
  for (let i = 0; i <= 6; i++) {
    let t;
    if (i === 6) { if (!(sA * sB < 0)) continue; t = sA / (sA - sB); } else t = i / 5;
    const s = sA + (sB - sA) * t;
    if (Math.abs(s) > r) continue;
    const x = A.x + (B.x - A.x) * t - nx * s, y = A.y + (B.y - A.y) * t - ny * s, z = A.z + (B.z - A.z) * t - nz * s;
    const f = panelF(P, k, x, y, z);
    if (f > best) { best = f; outX.set(x, y, z); }
  }
  return best >= -r;
}
/**
 * Cut region for onCut: X clamped into the panel quad (2 passes along the violated half-planes' gradients), radius =
 * inscribed distance to the nearest boundary, clamped [0.25, 3] (protocol cutHit max). Writes out.center / radius.
 */
export function panelRegion(P, k, X, out) {
  const o = k * PS;
  out.center.copy(X);
  for (let pass = 0; pass < 2; pass++) {
    panelF(P, k, out.center.x, out.center.y, out.center.z, _f4);
    if (_f4[0] < 0) out.center.set(out.center.x - P[o + 7] * _f4[0], out.center.y - P[o + 8] * _f4[0], out.center.z - P[o + 9] * _f4[0]);
    if (_f4[1] < 0) out.center.set(out.center.x - P[o + 10] * _f4[1], out.center.y - P[o + 11] * _f4[1], out.center.z - P[o + 12] * _f4[1]);
    if (_f4[2] < 0) out.center.set(out.center.x - P[o + 13] * _f4[2], out.center.y - P[o + 14] * _f4[2], out.center.z - P[o + 15] * _f4[2]);
    if (_f4[3] < 0) out.center.set(out.center.x + P[o + 13] * _f4[3], out.center.y + P[o + 14] * _f4[3], out.center.z + P[o + 15] * _f4[3]);
  }
  out.radius = clamp(panelF(P, k, out.center.x, out.center.y, out.center.z), 0.25, 3);
  return out;
}
/** THREE.Plane of panel k into out. */
export function panelPlane(P, k, out) { const o = k * PS; out.normal.set(P[o], P[o + 1], P[o + 2]); out.constant = -P[o + 3]; return out; }

// =====================================================================================================================
// StrokeBuilder: raw fingertip samples -> one quantised Stroke
// =====================================================================================================================
export class StrokeBuilder {
  constructor() {
    this.raw = new Float32Array(TRACE.RAW_MAX * 3); this.n = 0;
    this.dirs = new Float64Array(TRACE.RAW_MAX * 3);
    this.idx = new Int16Array(TRACE.RAW_MAX); this.keep = new Uint8Array(TRACE.RAW_MAX); this.stack = new Int16Array(TRACE.RAW_MAX * 4);
    this.eyeSum = new Float64Array(3); this.eyeN = 0; this.eye0 = new THREE.Vector3();
    this.sm = new THREE.Vector3(); this.last = new THREE.Vector3(); this.lastDir = new THREE.Vector3();
    this.t = 0; this.path = 0; this.ang = 0; this.flat = false; this.peak = 0;
  }
  begin(eye, tip, flat) {
    this.n = 0; this.eyeSum.fill(0); this.eyeN = 0; this.eye0.copy(eye);
    this.sm.copy(tip); this.last.copy(tip); this.t = 0; this.path = 0; this.ang = 0; this.flat = !!flat; this.peak = 0;
    this.lastDir.subVectors(tip, eye).normalize();
    this._push(eye, tip);
  }
  _push(eye, p) {
    if (this.n >= TRACE.RAW_MAX) return false;
    const i = this.n++ * 3;
    this.raw[i] = p.x; this.raw[i + 1] = p.y; this.raw[i + 2] = p.z;
    this.eyeSum[0] += eye.x; this.eyeSum[1] += eye.y; this.eyeSum[2] += eye.z; this.eyeN++;
    return true;
  }
  /** Feed one frame. Returns 1 = point added, 0 = waiting for spacing, -1 = stroke must end (full / drift / too long). */
  sample(eye, tip, dt, allow = true) {
    this.t += dt;
    if (this.flat) this.sm.copy(tip);
    else this.sm.lerp(tip, 1 - Math.exp(-TRACE.SMOOTH_RATE * dt));
    if (this.t > TRACE.STROKE_MAX_T || eye.distanceTo(this.eye0) > TRACE.EYE_DRIFT) return -1;
    if (!allow) return 0;
    _v.subVectors(this.sm, eye).normalize();
    const da = _v.angleTo(this.lastDir);
    const moved = this.flat ? da >= TRACE.FLAT_SPACING : this.sm.distanceTo(this.last) >= TRACE.SPACING;
    if (!moved) return 0;
    this.path += this.sm.distanceTo(this.last);
    this.ang += da;
    this.last.copy(this.sm); this.lastDir.copy(_v);
    if (!this._push(eye, this.sm)) return -1;
    return this.n >= TRACE.RAW_MAX ? -1 : 1;
  }
  /** Raw point i into out. */
  point(i, out) { const r = this.raw; return out.set(r[i * 3], r[i * 3 + 1], r[i * 3 + 2]); }
  /**
   * Finish into a Stroke (quantised + dequantised rays, eye = mean head position, d0 = mean fingertip distance).
   * Returns false when too short to be a stroke.
   */
  finish(out) {
    const n = this.n;
    if (n < 2 || this.eyeN < 1) return false;
    const ex = this.eyeSum[0] / this.eyeN, ey = this.eyeSum[1] / this.eyeN, ez = this.eyeSum[2] / this.eyeN;
    let dsum = 0;
    const D = this.dirs, r = this.raw;
    for (let i = 0; i < n; i++) {
      const x = r[i * 3] - ex, y = r[i * 3 + 1] - ey, z = r[i * 3 + 2] - ez;
      const l = Math.sqrt(x * x + y * y + z * z) || 1;
      dsum += l;
      D[i * 3] = x / l; D[i * 3 + 1] = y / l; D[i * 3 + 2] = z / l;
    }
    let tol = TRACE.RDP_TOL, m = 0;
    for (let tries = 0; tries < 8; tries++) {
      m = simplifyDirs(D, n, tol, this.idx, this.keep, this.stack);
      if (m <= TRACE.PTS_MAX) break;
      tol *= 1.5;
    }
    if (m > TRACE.PTS_MAX) m = TRACE.PTS_MAX;
    out.E[0] = ex; out.E[1] = ey; out.E[2] = ez;
    out.d0 = clamp(dsum / n, TRACE.D0_MIN, TRACE.D0_MAX);
    let k = 0;
    for (let i = 0; i < m; i++) {
      const j = this.idx[i];
      quantDir(D[j * 3], D[j * 3 + 1], D[j * 3 + 2], out.q, k);
      dequantDir(out.q, k, out.u);
      if (k > 0 && angleBetween(out.u, (k - 1) * 3, out.u, k * 3) < TRACE.MIN_SEG) continue;
      k++;
    }
    out.n = k;
    if (k < 2) return false;
    out.measure();
    if (out.ang < TRACE.MIN_ANG) return false;
    if (!this.flat && this.path < TRACE.MIN_PATH) return false;
    return true;
  }
}

// =====================================================================================================================
// TraceSet: the stacked strokes hovering where they were drawn (local + remote previews)
// =====================================================================================================================
export class TraceSet {
  constructor(spells, opts = {}) {
    this.spells = spells; this.game = spells.game;
    this.local = !!opts.local; this.owner = opts.owner || null; this.side = opts.side || 'right';
    this.strokes = []; for (let i = 0; i < TRACE.STROKES_MAX; i++) this.strokes.push(new Stroke());
    this.count = 0; this.fadeT = -1; this.lastAdd = -99; this.inList = false; this.flash = 0;
    this.sent = 0;                // local: strokes already previewed to the network
    this.dropTo = -1;             // local: strokes >= dropTo were undone after being previewed (tc 3 pending)
    this.onCleared = null;
  }
  get total() { let L = 0; for (let i = 0; i < this.count; i++) L += this.strokes[i].ang; return L; }
  _enlist() { if (!this.inList) { this.inList = true; this.spells.effects.add(this); } }
  /** Append (or replace at index i) a stroke. */
  set(i, s) {
    if (i < 0 || i >= TRACE.STROKES_MAX || i > this.count) return false;
    this.strokes[i].copy(s); this.strokes[i].t = this.game.time.now;
    this.count = i + 1; this.fadeT = -1; this.lastAdd = this.game.time.now;
    this._enlist();
    return true;
  }
  add(s) { return this.set(this.count, s); }
  truncate(n) {
    if (n < this.count) this.count = Math.max(0, n);
    if (this.sent > this.count) { this.dropTo = this.dropTo < 0 ? this.count : Math.min(this.dropTo, this.count); this.sent = this.count; }
  }
  /** Drop every stroke (fade = dissolve over TRACE.FADE, else at once). */
  clear(fade = true) {
    if (!this.count) return;
    if (fade) { if (this.fadeT < 0) this.fadeT = 0; }
    else { this.count = 0; this.fadeT = -1; }
  }
  update(dt) {
    if (!this.count) { this.inList = false; return false; }
    const g = this.game, o = this.owner;
    if (this.local && o && (o.alive === false || o.handDisabled?.[this.side] > 0) && this.fadeT < 0) { this.fadeT = 0; this.onCleared?.(); }
    if (!this.local && g.time.now - this.lastAdd > TRACE.IDLE_TIMEOUT + 1 && this.fadeT < 0) this.fadeT = 0;
    let a = 1;
    if (this.fadeT >= 0) {
      this.fadeT += dt;
      a = 1 - this.fadeT / TRACE.FADE;
      if (a <= 0) { this.count = 0; this.fadeT = -1; this.inList = false; return false; }
    }
    this.draw(a);
    return true;
  }
  draw(alpha) {
    const fx = this.spells.fx, rib = fx.ribbons, gl = fx.glows, t = this.game.time.real, now = this.game.time.now;
    const eye = this.game.rig?.head;
    for (let i = 0; i < this.count; i++) {
      const s = this.strokes[i], age = now - s.t;
      const ink = age < 0.18 ? 1 - age / 0.18 : 0;                       // fresh stroke "sets" with a flash
      const pulse = 0.8 + 0.16 * Math.sin(t * 2.5 * Math.PI * 2 + i * 1.7);
      // the opponent's lines hang at the caster's arm length, often 10+ m away: keep them >= ~2 px wide
      let hw0 = 0.0048;
      if (!this.local && eye) { s.at(s.n >> 1, s.d0, _p); hw0 = Math.max(0.0042, 0.0016 * _p.distanceTo(eye)); }
      const a = alpha * (pulse + 0.5 * ink), hw = hw0 * (1 + 0.8 * ink), core = 0.55 + 0.45 * ink;
      rib.start();
      for (let j = 0; j < s.n; j++) { s.at(j, s.d0, _p); rib.point(_p.x, _p.y, _p.z, hw, COL.r, COL.g, COL.b, a, core); }
      rib.end();
      // soft halo strip + end sparks
      rib.start();
      for (let j = 0; j < s.n; j++) { s.at(j, s.d0, _p); rib.point(_p.x, _p.y, _p.z, hw * 3.2, COL.r, COL.g * 0.6, COL.b * 0.7, a * 0.22, 0); }
      rib.end();
      s.at(0, s.d0, _p); gl.add(_p.x, _p.y, _p.z, 0.014, 1, 0.5, 0.5, 0.85 * alpha, 1);
      s.at(s.n - 1, s.d0, _p); gl.add(_p.x, _p.y, _p.z, 0.014, 1, 0.5, 0.5, 0.85 * alpha, 1);
      // a spark running along the line (reads as "live" magic)
      const run = (t * 0.7 + i * 0.37) % 1, f = run * (s.n - 1), j0 = Math.min(s.n - 2, Math.floor(f)), k = f - j0;
      s.at(j0, s.d0, _p); s.at(j0 + 1, s.d0, _q); _p.lerp(_q, k);
      gl.add(_p.x, _p.y, _p.z, 0.011, 1, 0.8, 0.75, 0.9 * alpha, 1);
      // opponent's view: a faint ghost of the stroke projected 3.5 m out along the caster's rays = where the cut will
      // fly (the caster sees it exactly behind the drawn line, so it is drawn for remote strokes only)
      if (!this.local && eye) {
        const rg = Math.max(s.d0 + 1, 3.5);
        s.at(s.n >> 1, rg, _p);
        const gw = Math.max(0.006, 0.0014 * _p.distanceTo(eye)), ga = alpha * (0.22 + 0.08 * Math.sin(t * 5 + i));
        _ribStart(rib);
        for (let j = 0; j < s.n; j++) { s.at(j, rg, _p); _ribPt(rib, eye, _p.x, _p.y, _p.z, gw, COL.r, COL.g, COL.b, ga, 0.15, 0.5, 1.2); }
        rib.end();
      }
    }
  }
  // effects.clear (mode change) or the last stroke gone: previewed strokes still owe the network a drop (tc 3)
  dispose() { this.count = 0; this.fadeT = -1; this.inList = false; if (this.sent > 0) { this.dropTo = 0; this.sent = 0; } }
}

// =====================================================================================================================
// TraceCut: the release (flash -> sweeping front -> time-sliced cuts)
// =====================================================================================================================
export const traceStats = { casts: 0, cuts: 0, loosened: 0, frames: 0, maxMs: 0, sumMs: 0, maxCutsFrame: 0, flesh: 0, hits: 0, onCut: 0, trench: 0, splash: 0, panels: 0, strokes: 0, dropped: 0, seams: 0, seamsDropped: 0, lastAt: -1, strokeCuts: [0, 0, 0, 0, 0, 0] };
const POOL = [];
let _frameId = -1, _frameCuts = 0, _frameMs = 0;
const MAX_CHUNKS = 32;

function quality(g) { const q = g.qualityName; return q === 'low' || q === 'quest' ? q : 'high'; }

export class TraceCut {
  constructor(spells) {
    this.spells = spells; this.game = spells.game;
    this.strokes = []; for (let i = 0; i < TRACE.STROKES_MAX; i++) this.strokes.push(new Stroke());
    this.count = 0;
    this.P = new Float64Array(MAX_PANELS * PS); this.np = 0; this.range = new Int16Array(TRACE.STROKES_MAX * 2);
    this.chS = new Int16Array(MAX_CHUNKS); this.chA = new Int16Array(MAX_CHUNKS); this.chB = new Int16Array(MAX_CHUNKS);
    this.chJ0 = new Int16Array(MAX_CHUNKS); this.chJ1 = new Int16Array(MAX_CHUNKS);
    this.chM = new Float64Array(MAX_CHUNKS * 3); this.chDone = new Float32Array(MAX_CHUNKS); this.chSeam = new Float32Array(MAX_CHUNKS); this.nCh = 0;
    this.cand = []; this.halves = []; this.flesh = []; this.candD = new Float64Array(512);
    this.verts = new Float64Array(128 * 3);
    this.hits = new Map();
    this.wards = []; this.wardT = [];
    // ground points: x, y, z, eye distance, kind (0 ground, 1 water), emitted
    this.gp = new Float32Array(64 * 6); this.ngp = 0;
    this.tr = new Float32Array(TRACE.TRENCH_MAX * 6); this.ntr = 0;  // ax, az, bx, bz, my (mid y), stroke panel k
    this.trK = new Int16Array(TRACE.TRENCH_MAX);
    // seams (glowing cut outlines): ring buffer
    this.seam = new Float32Array(TRACE.SEAM_MAX * TRACE.SEAM_PTS * 3); this.seamN = new Uint8Array(TRACE.SEAM_MAX);
    this.seamAge = new Float32Array(TRACE.SEAM_MAX); this.seamR = new Float32Array(TRACE.SEAM_MAX); this.seamD = new Float32Array(TRACE.SEAM_MAX); this.seamHead = 0;
    this.sc = new Float64Array(160 * 2); this.hullI = new Int16Array(160);
    this.live = false;
    this.cutOpts = { owner: null, separation: TRACE.SEP, out: this.halves };
    this._collect = (p) => { this.cand.push(p); };
    this._collectFlesh = (p) => { this.flesh.push(p); };
  }

  /** (Re)start with decoded strokes. */
  start(owner, authority, strokes, count, opts = {}) {
    const g = this.game;
    this.owner = owner; this.authority = authority !== false; this.local = !!opts.local; this.side = opts.side || 'right';
    this.count = count;
    for (let i = 0; i < count; i++) this.strokes[i].copy(strokes[i]);
    this.R = opts.range ?? TRACE.RANGE;
    this.np = buildPanels(this.strokes, count, this.R, this.P, this.range);
    this.t = 0; this.workDone = false; this.trenchDone = false; this.cuts = 0; this.cur = 0; this.fleshCuts = 0; this.splashes = 0; this.sprays = 0;
    this.lastSlash = -1; this.sparks = 0; this.hits.clear(); this.wards.length = 0; this.wardT.length = 0;
    this.loose = false; this.loosened = 0;
    for (let i = 0; i < TRACE.SEAM_MAX; i++) { this.seamN[i] = 0; this.seamAge[i] = 99; }
    this.q = quality(g);
    this.cap = TRACE.CUT_CAP[this.q]; this.looseCap = TRACE.LOOSE_CAP[this.q];
    let dmin = TRACE.D0_MAX;
    for (let i = 0; i < count; i++) dmin = Math.min(dmin, this.strokes[i].d0);
    this.dmin = dmin;
    this.ms = 0; this.frames = 0; this.maxMs = 0; this.maxCutsFrame = 0;
    this._chunks();
    this._wardsAtRelease();
    this._ground();
    // radial light streaks (the blade sheet seen from the side): only for viewers other than the caster, whose eye lies
    // in every panel (the streaks would be seen end-on there)
    this.streaks = opts.streaks ?? !this.local;
    this.live = true;
    traceStats.casts++; traceStats.cuts = 0; traceStats.frames = 0; traceStats.maxMs = 0; traceStats.sumMs = 0; traceStats.maxCutsFrame = 0;
    traceStats.flesh = 0; traceStats.hits = 0; traceStats.onCut = 0; traceStats.trench = 0; traceStats.splash = 0; traceStats.dropped = 0; traceStats.seams = 0; traceStats.seamsDropped = 0; traceStats.loosened = 0;
    traceStats.panels = this.np; traceStats.strokes = count; traceStats.lastAt = g.time.now; traceStats.strokeCuts.fill(0);
    // release flash a little in front of the strokes (lights what is about to be cut, not the caster's own arms)
    const s0 = this.strokes[0];
    if (s0) { s0.at(s0.n >> 1, Math.max(s0.d0, 2.5), _p); g.vfx?.light?.(_p, 0xff4050, 9, 0.18); }
    return this;
  }

  /** Group consecutive panels of a stroke so one gather sphere covers each chunk's band. */
  _chunks() {
    let nc = 0;
    for (let s = 0; s < this.count && nc < MAX_CHUNKS; s++) {
      const a = this.range[s * 2], b = this.range[s * 2 + 1], st = this.strokes[s];
      let k = a;
      while (k < b && nc < MAX_CHUNKS) {
        const j0 = this.P[k * PS + 19];
        let e = k + 1;
        // extend while every ray stays within 40 deg of the chunk's first ray
        while (e < b) {
          const j1 = this.P[e * PS + 23];
          if (angleBetween(st.u, j0 * 3, st.u, j1 * 3) > 40 * DEG) break;
          e++;
        }
        if (nc === MAX_CHUNKS - 1) e = b;
        const j1 = this.P[(e - 1) * PS + 23];
        let mx = 0, my = 0, mz = 0;
        for (let j = j0; j <= j1; j++) { mx += st.u[j * 3]; my += st.u[j * 3 + 1]; mz += st.u[j * 3 + 2]; }
        const ml = Math.sqrt(mx * mx + my * my + mz * mz) || 1;
        this.chM[nc * 3] = mx / ml; this.chM[nc * 3 + 1] = my / ml; this.chM[nc * 3 + 2] = mz / ml;
        this.chS[nc] = s; this.chA[nc] = k; this.chB[nc] = e; this.chJ0[nc] = j0; this.chJ1[nc] = j1; this.chDone[nc] = 0; this.chSeam[nc] = 0;
        nc++;
        k = e;
      }
    }
    this.nCh = nc;
  }

  _wardsAtRelease() {
    const sp = this.spells;
    if (!sp.wards || !sp.wards.length || !sp.wardHit) return;
    for (let k = 0; k < this.np; k++) {
      const o = k * PS;
      _a.set(this.P[o + 4], this.P[o + 5], this.P[o + 6]);
      const st = this.strokes[this.P[o + 18]], j = this.P[o + 19], jb = this.P[o + 23];
      for (let r = 0; r < 3; r++) {
        if (r === 0) _v.set(st.u[j * 3], st.u[j * 3 + 1], st.u[j * 3 + 2]);
        else if (r === 1) _v.set(st.u[jb * 3], st.u[jb * 3 + 1], st.u[jb * 3 + 2]);
        else _v.set(this.P[o + 13], this.P[o + 14], this.P[o + 15]);
        const h = sp.wardHit(_a, _v, this.R, this.owner, 0);
        if (!h) continue;
        panelClampFar(this.P, k, Math.max(this.strokes[this.P[o + 18]].d0, h.t));
        const wi = this.wards.indexOf(h.ward);
        if (wi < 0 && this.wards.length < 4) { this.wards.push(h.ward); this.wardT.push(h.t); }
        else if (wi >= 0) this.wardT[wi] = Math.min(this.wardT[wi], h.t);
      }
    }
  }

  // ------------------------------------------------------------------------------------------------ ground lines
  _surf(x, z) { const t = this.game.terrain; if (!t || !t.inside(x, z)) return NaN; const h = t.heightAt(x, z); return Math.max(h, t.waterLevel ?? -1e9); }
  /** First surface crossing along ray j of stroke s (march 1 m, refine). Returns distance or -1. */
  _rayGround(st, j, R) {
    const E = st.E, u = st.u, ux = u[j * 3], uy = u[j * 3 + 1], uz = u[j * 3 + 2];
    if (uy > 0.02) return -1;
    let prev = Math.max(st.d0, 0.3);
    let hp = E[1] + uy * prev - this._surf(E[0] + ux * prev, E[2] + uz * prev);
    if (!(hp > 0)) return -1;
    for (let r = prev + 1; r <= R + 1e-6; r += 1) {
      const h = E[1] + uy * r - this._surf(E[0] + ux * r, E[2] + uz * r);
      if (h !== h) return -1;
      if (h <= 0) {
        let lo = prev, hi = r;
        for (let it = 0; it < 5; it++) { const m = (lo + hi) / 2, hm = E[1] + uy * m - this._surf(E[0] + ux * m, E[2] + uz * m); if (hm > 0) lo = m; else hi = m; }
        return (lo + hi) / 2;
      }
      prev = r; hp = h;
    }
    return -1;
  }
  _addGP(x, y, z, r, kind) {
    if (this.ngp >= 64) return;
    const o = this.ngp++ * 6, g = this.gp;
    g[o] = x; g[o + 1] = y; g[o + 2] = z; g[o + 3] = r; g[o + 4] = kind; g[o + 5] = 0;
  }
  /** Where the panels meet the ground: trench segments (applied at the end) + timed dirt / splash points. */
  _ground() {
    this.ngp = 0; this.ntr = 0;
    const ter = this.game.terrain;
    if (!ter) return;
    const R = this.R, wl = ter.waterLevel ?? -1e9;
    const hits = this._rayHits || (this._rayHits = new Float64Array(TRACE.PTS_MAX));
    const pts = this._gpts || (this._gpts = new Float64Array(16 * 4));
    const O = this.strokes[0].E;
    for (let s = 0; s < this.count; s++) {
      const st = this.strokes[s];
      for (let j = 0; j < st.n; j++) hits[j] = this._rayGround(st, j, R);
      const a = this.range[s * 2], b = this.range[s * 2 + 1];
      for (let k = a; k < b; k++) {
        const o = k * PS, j = this.P[o + 19], jb = this.P[o + 23], nx = this.P[o], ny = this.P[o + 1], nz = this.P[o + 2];
        if (Math.abs(ny) > 0.92) continue;                       // horizontal cut: no ground line
        const Rk = this.P[o + 21];
        let np = 0;
        const add = (x, y, z, r) => { if (np < 16) { pts[np * 4] = x; pts[np * 4 + 1] = y; pts[np * 4 + 2] = z; pts[np * 4 + 3] = r; np++; } };
        for (let e = 0; e < 2; e++) {
          const je = e ? jb : j, t = hits[je];
          if (t > 0 && t <= Rk) add(st.E[0] + st.u[je * 3] * t, 0, st.E[2] + st.u[je * 3 + 2] * t, t);
        }
        // chords at fixed eye distances crossing the surface (strokes that cross the horizon / slant away)
        for (let q = 1; q <= 8; q++) {
          const r = st.d0 + (Rk - st.d0) * (q / 8) ** 1.6;
          const ax = st.E[0] + st.u[j * 3] * r, ay = st.E[1] + st.u[j * 3 + 1] * r, az = st.E[2] + st.u[j * 3 + 2] * r;
          const bx = st.E[0] + st.u[jb * 3] * r, by = st.E[1] + st.u[jb * 3 + 1] * r, bz = st.E[2] + st.u[jb * 3 + 2] * r;
          const ha = ay - this._surf(ax, az), hb = by - this._surf(bx, bz);
          if (!(ha * hb < 0)) continue;
          const f = ha / (ha - hb);
          add(ax + (bx - ax) * f, 0, az + (bz - az) * f, r);
        }
        if (!np) continue;
        // order along the horizontal in-plane direction d = n x up
        let dx = -nz, dz = nx; const dl = Math.hypot(dx, dz) || 1; dx /= dl; dz /= dl;
        for (let i = 1; i < np; i++) {
          for (let m = i; m > 0; m--) {
            const k0 = pts[(m - 1) * 4] * dx + pts[(m - 1) * 4 + 2] * dz, k1 = pts[m * 4] * dx + pts[m * 4 + 2] * dz;
            if (k0 <= k1) break;
            for (let c = 0; c < 4; c++) { const tmp = pts[m * 4 + c]; pts[m * 4 + c] = pts[(m - 1) * 4 + c]; pts[(m - 1) * 4 + c] = tmp; }
          }
        }
        for (let i = 0; i < np; i++) {
          const x = pts[i * 4], z = pts[i * 4 + 2], h = ter.heightAt(x, z), water = h < wl - 0.05;
          pts[i * 4 + 1] = water ? wl : h;
          if (i % 2 === 0 || np <= 2) this._addGP(x, pts[i * 4 + 1], z, pts[i * 4 + 3], water ? 1 : 0);
        }
        for (let i = 0; i + 1 < np && this.ntr < TRACE.TRENCH_MAX; i++) {
          const ax = pts[i * 4], az = pts[i * 4 + 2], bx = pts[i * 4 + 4], bz = pts[i * 4 + 6];
          const L = Math.hypot(bx - ax, bz - az);
          if (L < 0.3 || L > 8) continue;
          const mx = (ax + bx) / 2, mz = (az + bz) / 2;
          if (Math.hypot(mx - O[0], mz - O[2]) < TRACE.TRENCH_SKIP_NEAR) continue;
          if (ter.heightAt(mx, mz) < wl - 0.05) continue;
          const t = this.tr, w = this.ntr * 6;
          t[w] = ax; t[w + 1] = az; t[w + 2] = bx; t[w + 3] = bz; t[w + 4] = (pts[i * 4 + 1] + pts[i * 4 + 5]) / 2; t[w + 5] = (pts[i * 4 + 3] + pts[i * 4 + 7]) / 2;
          this.trK[this.ntr] = k;
          this.ntr++;
        }
      }
    }
  }
  _applyTrench() {
    if (this.trenchDone) return;
    this.trenchDone = true;
    const g = this.game, ter = g.terrain;
    if (!ter || !this.ntr) return;
    for (let i = 0; i < this.ntr; i++) {
      const t = this.tr, w = i * 6;
      try { ter.trench(t[w], t[w + 1], t[w + 2], t[w + 3], TRACE.TRENCH_WIDTH, TRACE.TRENCH_DEPTH); } catch (e) { g.reportError('trace.trench', e); }
      if (g.grass?.cut) {
        panelPlane(this.P, this.trK[i], _plane);
        _p.set((t[w] + t[w + 2]) / 2, t[w + 4], (t[w + 1] + t[w + 3]) / 2);
        try { g.grass.cut(_plane, _p, Math.hypot(t[w + 2] - t[w], t[w + 3] - t[w + 1]) / 2 + 0.3); } catch (e) { g.reportError('trace.grass', e); }
      }
    }
    traceStats.trench = this.ntr;
    g.audio?.play?.('earth_rumble', _p.set(this.tr[0], this.tr[4], this.tr[1]), { volume: 0.3, pitch: 1.3 });
  }

  // ------------------------------------------------------------------------------------------------ frame
  front() {
    const k = clamp((this.t - TRACE.FLASH) / TRACE.SWEEP, 0, 1);
    return this.dmin + (this.R - this.dmin) * k;
  }
  update(dt) {
    if (!this.live) return false;
    const g = this.game;
    this.t += dt;
    const r = this.front();
    if (g.time.frame !== _frameId) { _frameId = g.time.frame; _frameCuts = 0; _frameMs = 0; }
    if (this.t >= TRACE.FLASH && !this.workDone) {
      const t0 = performance.now();
      try { this._work(r); } catch (e) { g.reportError('trace.cut', e); this.workDone = true; }
      const ms = performance.now() - t0;
      this.ms += ms; this.frames++; this.maxMs = Math.max(this.maxMs, ms);
      traceStats.frames++; traceStats.sumMs += ms; traceStats.maxMs = Math.max(traceStats.maxMs, ms);
    }
    if (this.t >= TRACE.FLASH) { try { this._combat(r); } catch (e) { g.reportError('trace.combat', e); } }
    this._groundFx(r);
    this._wardFx(r);
    const late = this.t > TRACE.FLASH + TRACE.SWEEP + TRACE.CATCHUP;
    if (late && !this.workDone && !this.loose) this.loose = true;     // could not keep up: the rest is knocked loose (cheap)
    if (late && !this.workDone && this.t > TRACE.FLASH + TRACE.SWEEP + TRACE.CATCHUP + TRACE.LOOSE_T) {
      this.workDone = true; traceStats.dropped++;                     // never stall
    }
    if (r >= this.R && (this.workDone || late)) this._applyTrench();
    for (let i = 0; i < TRACE.SEAM_MAX; i++) if (this.seamN[i]) this.seamAge[i] += dt;
    this._draw(r);
    let seams = false;
    for (let i = 0; i < TRACE.SEAM_MAX; i++) if (this.seamN[i] && this.seamAge[i] < TRACE.SEAM_LIFE) { seams = true; break; }
    const over = this.t > TRACE.FLASH + TRACE.SWEEP + TRACE.FRONT_FADE && this.workDone && this.trenchDone;
    if (over && !seams) { this.live = false; return false; }
    return true;
  }

  /** Per frame while the front sweeps: cut bands behind the front (time / count budgets) + seams at the front. */
  _work(r) {
    const g = this.game, pieces = g.pieces;
    if (!pieces || !pieces.forEachInSphere || !pieces.slicePiece) { this.workDone = true; return; }
    const t0 = this._t0 = performance.now();
    this._cf = 0; this._lf = 0;
    const R = this.R, front = Math.min(r, R);
    let allDone = true, out = false, seamMs = 0;    // out: this frame's cut budget is spent (only seams from now on)
    // round robin: start after the chunk the last frame ran out of budget in, so one dense stroke never starves the others
    const nCh = this.nCh, c0 = this.cur < nCh ? this.cur : 0;
    for (let ci = 0; ci < nCh; ci++) {
      const c = (c0 + ci) % nCh;
      if (this.chDone[c] >= R) continue;
      if (this.cuts >= this.cap && this.loosened >= this.looseCap) { this.chDone[c] = R; continue; }
      const done = this.chDone[c], seamLo = this.chSeam[c];
      if (!out) {
        // cut band [done, hi) of piece centres (eye distance); capped so a machine that fell behind never gathers the
        // whole stroke at once
        const hi = Math.min(front, done + TRACE.BAND_MAX), last = hi >= R - 1e-6;
        if (hi > done || last) {
          const st = this._band(c, done, hi, last, false, seamLo);
          if (st === 2) this.chDone[c] = R;                                    // loose cap reached
          else if (st === 0) this.chDone[c] = last ? R : hi;
          else { out = true; this.cur = c + 1; }                              // budget: redo the band later (idempotent)
          if (hi > this.chSeam[c]) this.chSeam[c] = hi;
        }
      }
      // the glowing seams follow the FRONT, whatever the cut backlog: the line burns onto the surfaces as it passes
      // (own small time budget; a chunk skipped this frame catches up next frame)
      const s0 = Math.max(this.chSeam[c], this.chDone[c]);
      if (front > s0 && this.chDone[c] < R && seamMs < TRACE.SEAM_MS[this.q]) {
        const ts = performance.now();
        this._band(c, s0, front, front >= R - 1e-6, true, s0); this.chSeam[c] = front;
        seamMs += performance.now() - ts;
      }
      if (this.chDone[c] < R) allDone = false;
    }
    _frameMs += performance.now() - t0;
    if (this._cf > this.maxCutsFrame) this.maxCutsFrame = this._cf;
    if (this._cf > traceStats.maxCutsFrame) traceStats.maxCutsFrame = this._cf;
    if (allDone && front >= R - 1e-6) this.workDone = true;
  }
  /** Over this frame's cut budget (count / time, shared by every live TraceCut)? */
  _over() {
    const q = this.q, el = performance.now() - this._t0, ms = TRACE.MS_FRAME[q], n = TRACE.CUTS_FRAME[q];
    return this._cf >= n || _frameCuts >= n * 1.5 || el > ms || _frameMs + el > ms * 1.5;
  }

  /**
   * One band [lo, hi) (piece centre eye distance; last: everything beyond too) of chunk c, nearest pieces first: every
   * piece a panel of the chunk really crosses gets its glowing seam (when its centre lies at or beyond seamLo: the seams
   * of nearer pieces were made by an earlier pass) and, unless seamOnly, is cut (pieces.slicePiece; the halves are
   * re-tested against the remaining panels, so curves and crossings cut as drawn) or, past the cut cap / catch-up time,
   * knocked LOOSE (pieces.makeDynamic with a push off the plane: cheap, and it still breaks the structure along the
   * line). Returns 0 done, 1 out of budget (the rest of the band only got its seams), 2 loose cap reached.
   */
  _band(c, lo, hi, last, seamOnly, seamLo) {
    const g = this.game, pieces = g.pieces, P = this.P;
    const s = this.chS[c], st = this.strokes[s], E = st.E;
    // band gather sphere
    const rm = (lo + hi) / 2, mx = this.chM[c * 3], my = this.chM[c * 3 + 1], mz = this.chM[c * 3 + 2];
    let rad = 0;
    for (let j = this.chJ0[c]; j <= this.chJ1[c]; j++) {
      for (let e = 0; e < 2; e++) {
        const rr = e ? hi : lo;
        const dx = st.u[j * 3] * rr - mx * rm, dy = st.u[j * 3 + 1] * rr - my * rm, dz = st.u[j * 3 + 2] * rr - mz * rm;
        rad = Math.max(rad, dx * dx + dy * dy + dz * dz);
      }
    }
    rad = Math.sqrt(rad) + 0.6;
    _a.set(E[0] + mx * rm, E[1] + my * rm, E[2] + mz * rm);
    const cand = this.cand; cand.length = 0;
    pieces.forEachInSphere(_a, rad, this._collect);
    // keep the pieces whose centre lies in the band and near a panel of the chunk (each piece is handled once per chunk
    // sweep), nearest first: the faces the caster sees are cut (and glow) first, whatever the budget
    const ka = this.chA[c], kb = this.chB[c], top = last ? Infinity : hi;
    let m = 0;
    if (this.candD.length < cand.length) this.candD = new Float64Array(cand.length * 2);
    const D = this.candD;
    for (let i = 0; i < cand.length; i++) {
      const p = cand[i], q = p.position;
      if (!p.alive || p.heldBy || p.fading || (p.combatant && p.combatant.alive)) continue;
      const d = Math.sqrt((q.x - E[0]) ** 2 + (q.y - E[1]) ** 2 + (q.z - E[2]) ** 2);
      if ((d < lo && lo > 0) || d >= top) continue;
      let near = false;
      for (let k = ka; k < kb && !near; k++) near = panelHitSphere(P, k, q.x, q.y, q.z, p.radius + TRACE.EPS);
      if (!near) continue;
      let j = m - 1;
      while (j >= 0 && D[j] > d) { cand[j + 1] = cand[j]; D[j + 1] = D[j]; j--; }
      cand[j + 1] = p; D[j + 1] = d; m++;
    }
    cand.length = m;
    // flesh pieces (dead bodies) in the band
    if (!seamOnly && this.fleshCuts < TRACE.FLESH_MAX && g.sever?.flesh?.list?.length) this._flesh(c, _a, rad, lo, top);
    let status = 0, slicing = !seamOnly;
    for (let k = ka; k < kb; k++) {
      const kFar = P[k * PS + 21];
      for (let i = 0; i < cand.length; i++) {
        const p = cand[i];
        if (!p.alive || p.heldBy || p.fading || (p.combatant && p.combatant.alive)) continue;
        const seam = i < m && D[i] >= seamLo;                       // halves appended below: the original's seam covers them
        if (!slicing && !seam) continue;
        const looseNow = this.loose || this.cuts >= this.cap;
        if (looseNow && (!p.static || p.queued)) continue;           // loose mode: dynamic debris is free already
        const q = p.position;
        if (!panelHitSphere(P, k, q.x, q.y, q.z, p.radius + TRACE.EPS)) continue;
        if ((q.x - E[0]) ** 2 + (q.y - E[1]) ** 2 + (q.z - E[2]) ** 2 > (kFar + p.radius) ** 2) continue;
        const nv = Math.min(128, pieces._worldPoints(p, this.verts));
        if (!panelHitVerts(P, k, this.verts, nv)) continue;
        if (seam) this._seam(k, nv, p.radius);
        if (!slicing) continue;
        if (looseNow) {
          if (this.loosened >= this.looseCap) return 2;
          if (this._lf >= TRACE.LOOSE_FRAME || this._over()) { slicing = false; status = 1; continue; }
          this._loosen(p, k);
          this._lf++;
          continue;
        }
        if (this._over()) { slicing = false; status = 1; continue; }
        panelPlane(P, k, _plane);
        this.halves.length = 0;
        this.cutOpts.owner = this.owner;
        let ok = false;
        try { ok = pieces.slicePiece(p, _plane, this.cutOpts); } catch (e) { g.reportError('trace.slice', e); }
        if (!ok) continue;
        this.cuts++; this._cf++; _frameCuts++; traceStats.cuts++; traceStats.strokeCuts[s]++;
        for (let h = 0; h < this.halves.length; h++) cand.push(this.halves[h]);
        if (g.time.now - this.lastSlash > 0.11) {
          this.lastSlash = g.time.now;
          g.audio?.play?.('slash', q, { volume: 0.55, pitch: 0.8 + Math.random() * 0.3 });
        }
      }
    }
    return status;
  }

  /** Knock piece p loose off panel k (push away from the plane, as the separation of a cut). */
  _loosen(p, k) {
    const g = this.game, P = this.P, o = k * PS, q = p.position;
    const sd = panelSD(P, k, q.x, q.y, q.z), sg = sd >= 0 ? 1 : -1, imp = (p.mass || 1) * TRACE.SEP * 0.35 * sg;
    _v.set(P[o] * imp, P[o + 1] * imp, P[o + 2] * imp);
    let ok = false;
    try { ok = g.pieces.makeDynamic(p, _v, null); } catch (e) { g.reportError('trace.loose', e); }
    if (!ok) return;
    this.loosened++; traceStats.loosened++;
    if (g.time.now - this.lastSlash > 0.11) {
      this.lastSlash = g.time.now;
      g.audio?.play?.('slash', q, { volume: 0.5, pitch: 0.7 + Math.random() * 0.3 });
    }
  }

  _flesh(c, center, rad, lo, top) {
    const g = this.game, sv = g.sever, fl = this.flesh;
    fl.length = 0;
    sv.flesh.forEachInSphere(center, rad, this._collectFlesh);
    const st = this.strokes[this.chS[c]], E = st.E;
    for (let i = 0; i < fl.length && this.fleshCuts < TRACE.FLESH_MAX; i++) {
      const p = fl[i], q = p.position;
      const d = Math.sqrt((q.x - E[0]) ** 2 + (q.y - E[1]) ** 2 + (q.z - E[2]) ** 2);
      if ((d < lo && lo > 0) || d >= top) continue;
      for (let k = this.chA[c]; k < this.chB[c]; k++) {
        if (!panelHitSphere(this.P, k, q.x, q.y, q.z, p.radius)) continue;
        panelPlane(this.P, k, _plane);
        _w.copy(q);
        try { if (sv.cutAt(_plane, _w, p.radius * 1.05, { owner: this.owner }) > 0) { this.fleshCuts++; traceStats.flesh++; } } catch (e) { g.reportError('trace.flesh', e); }
        break;
      }
    }
  }

  /** Remember the cross-section outline of a piece about to be cut by panel k (glowing seam). */
  _seam(k, nv, pr) {
    if (pr < 0.06) return;
    const P = this.P, o = k * PS, V = this.verts, sc = this.sc;
    const Ex = P[o + 4], Ey = P[o + 5], Ez = P[o + 6];
    const cx = P[o + 13], cy = P[o + 14], cz = P[o + 15];
    const nx = P[o], ny = P[o + 1], nz = P[o + 2];
    const ex = ny * cz - nz * cy, ey = nz * cx - nx * cz, ez = nx * cy - ny * cx;            // e2 = n x c (in plane)
    // intersections of every vertex pair on opposite sides (their hull = the cross-section)
    let m = 0;
    for (let i = 0; i < nv && m < 160; i++) {
      const si = nx * V[i * 3] + ny * V[i * 3 + 1] + nz * V[i * 3 + 2] - P[o + 3];
      if (si <= 0) continue;
      for (let j = 0; j < nv && m < 160; j++) {
        const sj = nx * V[j * 3] + ny * V[j * 3 + 1] + nz * V[j * 3 + 2] - P[o + 3];
        if (sj >= 0) continue;
        const f = si / (si - sj);
        const x = V[i * 3] + (V[j * 3] - V[i * 3]) * f - Ex, y = V[i * 3 + 1] + (V[j * 3 + 1] - V[i * 3 + 1]) * f - Ey, z = V[i * 3 + 2] + (V[j * 3 + 2] - V[i * 3 + 2]) * f - Ez;
        sc[m * 2] = x * cx + y * cy + z * cz; sc[m * 2 + 1] = x * ex + y * ey + z * ez;
        m++;
      }
    }
    if (m < 3) return;
    // gift wrapping (h <= SEAM_PTS - 1)
    let start = 0;
    for (let i = 1; i < m; i++) if (sc[i * 2] < sc[start * 2] || (sc[i * 2] === sc[start * 2] && sc[i * 2 + 1] < sc[start * 2 + 1])) start = i;
    const H = this.hullI;
    let h = 0, cur = start;
    do {
      H[h++] = cur;
      let nxt = cur === 0 ? 1 : 0;
      for (let i = 0; i < m; i++) {
        if (i === cur) continue;
        const ax = sc[nxt * 2] - sc[cur * 2], ay = sc[nxt * 2 + 1] - sc[cur * 2 + 1];
        const bx = sc[i * 2] - sc[cur * 2], by = sc[i * 2 + 1] - sc[cur * 2 + 1];
        const cr = ax * by - ay * bx;
        if (cr < 0 || (cr === 0 && bx * bx + by * by > ax * ax + ay * ay)) nxt = i;
      }
      cur = nxt;
    } while (cur !== start && h < 64);
    if (h < 3) return;
    // ring buffer in creation order: the head is the oldest; a young one is kept (the nearest faces are seamed first)
    const slot = this.seamHead;
    if (this.seamN[slot] && this.seamAge[slot] < TRACE.SEAM_KEEP) { traceStats.seamsDropped++; return; }
    this.seamHead = (this.seamHead + 1) % TRACE.SEAM_MAX;
    const maxP = TRACE.SEAM_PTS - 1, step = h > maxP ? h / maxP : 1, cnt = Math.min(h, maxP);
    const out = this.seam, base = slot * TRACE.SEAM_PTS * 3;
    for (let i = 0; i < cnt; i++) {
      const id = H[Math.floor(i * step)], a = sc[id * 2], b = sc[id * 2 + 1];
      // pulled toward the eye (stays in the panel plane: the caster still sees it exactly on the drawn line) so the
      // glowing outline is not buried in the surface it runs along
      const L = Math.sqrt(a * a + b * b) || 1, k = Math.max(0.2, 1 - (0.07 + 0.008 * L) / L);
      out[base + i * 3] = Ex + (cx * a + ex * b) * k; out[base + i * 3 + 1] = Ey + (cy * a + ey * b) * k; out[base + i * 3 + 2] = Ez + (cz * a + ez * b) * k;
    }
    this.seamN[slot] = cnt; this.seamAge[slot] = 0; this.seamR[slot] = pr;
    // eye distance of the outline (width scale) + a burst of sparks where the blade bites
    let cx0 = 0, cy0 = 0, cz0 = 0;
    for (let i = 0; i < cnt; i++) { cx0 += out[base + i * 3]; cy0 += out[base + i * 3 + 1]; cz0 += out[base + i * 3 + 2]; }
    cx0 /= cnt; cy0 /= cnt; cz0 /= cnt;
    this.seamD[slot] = Math.sqrt((cx0 - Ex) ** 2 + (cy0 - Ey) ** 2 + (cz0 - Ez) ** 2);
    if (this.sparks < 24) { this.sparks++; _p.set(cx0, cy0, cz0); this.game.particles?.emit?.('spark', _p, 2, null); }
    traceStats.seams++;
  }

  // ------------------------------------------------------------------------------------------------ combatants
  _combat(r) {
    const g = this.game, owner = this.owner;
    if (this.t > TRACE.FLASH + TRACE.SWEEP + 0.4) return;
    const list = kit.combatantsCopy(g, _combat);
    for (let i = 0; i < list.length; i++) {
      const c = list[i];
      if (c === owner || !c.alive || (owner && !g.isHostile(owner, c))) continue;
      if (!this.authority && c !== g.player) continue;
      let rec = this.hits.get(c);
      if (rec && (rec.done || rec.dmg >= TRACE.DMG_CAP)) continue;
      for (let s = 0; s < this.count; s++) {
        if (rec && (rec.mask & (1 << s))) continue;
        const k = this._hitTest(c, s, r);
        if (k < 0) continue;
        if (!rec) { rec = { mask: 0, dmg: 0, n: 0, cuts: 0, done: false }; this.hits.set(c, rec); }
        rec.mask |= 1 << s;
        this._apply(c, rec, k);
        if (!c.alive) { rec.done = true; break; }
      }
    }
  }
  /** Panel of stroke s that crosses combatant c within the front (eye distance <= r), or -1. Leaves the crossing point in _w. */
  _hitTest(c, s, r) {
    const a = this.range[s * 2], b = this.range[s * 2 + 1], P = this.P, E = this.strokes[s].E;
    // serpent-like bodies: segment spheres; chunk rigs: each chunk's centroid sphere (exact limbs); else the capsule
    if (Array.isArray(c.segs) && c.segs.length) {
      let best = -1, bestF = -Infinity;
      for (let i = 0; i < c.segs.length; i++) {
        const sg = c.segs[i], wp = sg.bone && sg.bone.wp;
        if (!wp || sg.alive === false) continue;
        for (let k = a; k < b; k++) {
          if (!panelHitSphere(P, k, wp.x, wp.y, wp.z, sg.radius || 0.5) || !_near(E, r, wp.x, wp.y, wp.z, sg.radius || 0.5)) continue;
          const f = panelF(P, k, wp.x, wp.y, wp.z);
          if (f > bestF) { bestF = f; best = k; const sd = panelSD(P, k, wp.x, wp.y, wp.z); _w.set(wp.x - P[k * PS] * sd, wp.y - P[k * PS + 1] * sd, wp.z - P[k * PS + 2] * sd); }
        }
      }
      return best;
    }
    const chunks = c.rig && Array.isArray(c.rig.chunks) ? c.rig.chunks : null;
    if (chunks && chunks.length && !c.avatar) {
      const S = c.scale || 1;
      let best = -1, bestF = -Infinity;
      for (let i = 0; i < chunks.length; i++) {
        const ch = chunks[i];
        if (!ch.alive || ch.layer !== 0 || !ch.entry) continue;
        const e = ch.entry, sc = (ch.s || 1) * S, ce = e.center;
        if (ce) _v.set(ce[0] * sc, ce[1] * sc, ce[2] * sc).applyQuaternion(ch.wq).add(ch.sp); else _v.copy(ch.sp);
        const rc = Math.max(0.05, ((e.radius || 0.2) - (ce ? Math.hypot(ce[0], ce[1], ce[2]) : 0)) * sc);
        for (let k = a; k < b; k++) {
          if (!panelHitSphere(P, k, _v.x, _v.y, _v.z, rc) || !_near(E, r, _v.x, _v.y, _v.z, rc)) continue;
          const f = panelF(P, k, _v.x, _v.y, _v.z);
          if (f > bestF) { bestF = f; best = k; const sd = panelSD(P, k, _v.x, _v.y, _v.z); _w.set(_v.x - P[k * PS] * sd, _v.y - P[k * PS + 1] * sd, _v.z - P[k * PS + 2] * sd); }
        }
      }
      return best;
    }
    const h = c.height || 1.7, cr = c.radius || 0.4;
    if (cr > 1.2 || c.boss) {
      kit.aimPointOf(c, _v);
      for (let k = a; k < b; k++) {
        if (!panelHitSphere(P, k, _v.x, _v.y, _v.z, cr) || !_near(E, r, _v.x, _v.y, _v.z, cr)) continue;
        const sd = panelSD(P, k, _v.x, _v.y, _v.z);
        _w.set(_v.x - P[k * PS] * sd, _v.y - P[k * PS + 1] * sd, _v.z - P[k * PS + 2] * sd);
        return k;
      }
      return -1;
    }
    _a.copy(c.position); _a.y += Math.min(cr, h * 0.5);
    _b.copy(c.position); _b.y += Math.max(h - cr, h * 0.5);
    for (let k = a; k < b; k++) {
      if (!panelHitCapsule(P, k, _a, _b, cr + TRACE.HIT_PAD, _w)) continue;
      if (!_near(E, r, _w.x, _w.y, _w.z, cr)) continue;
      return k;
    }
    return -1;
  }
  _apply(c, rec, k) {
    const g = this.game, P = this.P, o = k * PS;
    const X = _q.copy(_w);
    // a ward between the eye and the hit blocks it
    if (this.spells.wards?.length && this.spells.wardHit) {
      _a.set(P[o + 4], P[o + 5], P[o + 6]);
      _v.subVectors(X, _a); const L = _v.length();
      if (L > 1e-3) { _v.divideScalar(L); if (this.spells.wardHit(_a, _v, L, this.owner, 0)) return; }
    }
    const dmg = Math.min(rec.n === 0 ? TRACE.DMG_FIRST : TRACE.DMG_MORE, TRACE.DMG_CAP - rec.dmg);
    _v.set(P[o], P[o + 1], P[o + 2]);
    if (dmg > 0) kit.hurtAs(g, this.owner, this.authority, c, dmg, 'cut', X, _v);
    rec.dmg += Math.max(0, dmg); rec.n++;
    traceStats.hits++;
    panelPlane(P, k, _plane);
    panelRegion(P, k, X, _hit);
    if (this.authority && c.onCut && rec.cuts < TRACE.ONCUT_MAX) {
      rec.cuts++; traceStats.onCut++;
      try { c.onCut(_plane, this.owner, _hit); } catch (e) { g.reportError('trace.onCut', e); }
    } else if (!this.authority && c === g.player && rec.cuts < 1 && g.player.onCut) {
      // network replay on the victim's machine: the victim's own arm / body is cut where the stroke crossed it
      rec.cuts++; traceStats.onCut++;
      try { g.player.onCut(_plane, this.owner, _hit); } catch (e) { g.reportError('trace.playerCut', e); }
    }
    g.particles?.burst?.('bloodless', X, 1.1, _v);
    g.vfx?.flash?.(X, 0xff5060, 1.1, 0.1);
    g.audio?.play?.('slash', X, { volume: 1 });
    if (this.local) { g.rig?.hands?.[this.side]?.haptic?.(0.7, 50); }
  }

  _groundFx(r) {
    const g = this.game, gp = this.gp;
    for (let i = 0; i < this.ngp; i++) {
      const o = i * 6;
      if (gp[o + 5] || gp[o + 3] > r) continue;
      gp[o + 5] = 1;
      _p.set(gp[o], gp[o + 1] + 0.05, gp[o + 2]);
      if (gp[o + 4] > 0.5) {
        if (this.splashes < TRACE.SPLASH_MAX) { this.splashes++; traceStats.splash++; try { g.water?.splash?.(_p, 0.6); } catch (e) { /* optional */ } }
      } else if (this.sprays < TRACE.SPRAY_MAX) {
        this.sprays++;
        g.particles?.emit?.('spark', _p, 3, null);
        g.particles?.burst?.('dirtSpray', _p, 0.5, _up);
      }
    }
  }
  _wardFx(r) {
    for (let i = 0; i < this.wards.length; i++) {
      const w = this.wards[i];
      if (!w || this.wardT[i] < 0 || this.wardT[i] > r) continue;
      this.wardT[i] = -1;
      const g = this.game;
      if (w.canParry && g.time.now - (w.raisedAt ?? -99) <= (w.parryWindow ?? 0)) w.onParry?.(null, w.center);
      else w.onBlock?.(null, w.center);
      if (this.local) g.rig?.hands?.[this.side]?.haptic?.(0.8, 80);
    }
  }

  // ------------------------------------------------------------------------------------------------ visuals
  _draw(r) {
    const fx = this.spells.fx, rib = fx.ribbons, gl = fx.glows, t = this.t;
    // the sweeping front, its streaks / end glows and the seams fade out near the VIEWER's eyes (an opponent the front
    // flies through must not get a screen-filling additive glare; VR comfort: nothing bright within ~0.6 m)
    const eye = this.game.rig?.head || null;
    const flashK = t < TRACE.FLASH ? t / TRACE.FLASH : 0;
    const sweepK = clamp((t - TRACE.FLASH) / TRACE.SWEEP, 0, 1);
    const endFade = t > TRACE.FLASH + TRACE.SWEEP ? 1 - clamp((t - TRACE.FLASH - TRACE.SWEEP) / TRACE.FRONT_FADE, 0, 1) : 1;
    let total = 0;
    for (let s = 0; s < this.count; s++) total += this.strokes[s].n;
    const sheet = total <= 120;
    for (let s = 0; s < this.count; s++) {
      const st = this.strokes[s];
      // the drawn line: flares up (tell), then burns out while the cut flies away
      const lineA = t < TRACE.FLASH ? 0.9 + 0.3 * flashK : Math.max(0, 1 - sweepK * 2.2);
      if (lineA > 0.01) {
        let hw = 0.0045 * (1 + 0.9 * (t < TRACE.FLASH ? flashK : 1 - sweepK));
        if (!this.local && eye) { st.at(st.n >> 1, st.d0, _p); hw *= Math.max(1, (0.0016 * _p.distanceTo(eye)) / 0.0045); }
        rib.start();
        for (let j = 0; j < st.n; j++) { st.at(j, st.d0, _p); rib.point(_p.x, _p.y, _p.z, hw, HOT.r, HOT.g * 0.7, HOT.b * 0.7, lineA, 1); }
        rib.end();
        rib.start();
        for (let j = 0; j < st.n; j++) { st.at(j, st.d0, _p); rib.point(_p.x, _p.y, _p.z, hw * 2.4, COL.r, COL.g, COL.b, lineA * 0.28, 0); }
        rib.end();
        if (t < TRACE.FLASH) for (let j = 0; j < st.n; j++) { st.at(j, st.d0, _p); gl.add(_p.x, _p.y, _p.z, 0.016, 1, 0.45, 0.45, 0.6 * flashK, 0.8); }
      }
      if (t < TRACE.FLASH || endFade <= 0) continue;
      // the travelling front: the stroke shape at eye distance r (what was drawn, scaled out into the world). Widths are
      // ANGULAR (proportional to r): from the caster's eye every layer lies on the drawn line, so they must not bloat
      // it; seen from the side (the opponent) they read as a blade of light flying out of the fingers.
      for (let ghost = 0; ghost < (sheet ? 5 : 3); ghost++) {
        let rr, a, hw, core;
        if (ghost === 0) {
          rr = r; a = 1; hw = 0.006 + 0.0045 * r; core = 0.9;
          // soft halo around the edge
          _ribStart(rib);
          for (let j = 0; j < st.n; j++) { st.at(j, rr, _p); _ribPt(rib, eye, _p.x, _p.y, _p.z, hw * 2.6, COL.r, COL.g * 0.7, COL.b * 0.8, 0.22 * endFade, 0); }
          rib.end();
        }
        else if (ghost === 1) { rr = r - 1.2; a = 0.4; hw = 0.003 + 0.0028 * rr; core = 0.25; }
        else if (ghost === 2) { rr = r - 2.6; a = 0.18; hw = 0.003 + 0.0024 * rr; core = 0; }
        else { rr = r * (ghost === 3 ? 0.55 : 0.8); a = 0.13; hw = 0.003 + 0.004 * rr; core = 0; }
        if (rr <= st.d0) continue;
        a *= endFade;
        _ribStart(rib);
        for (let j = 0; j < st.n; j++) { st.at(j, rr, _p); _ribPt(rib, eye, _p.x, _p.y, _p.z, hw, COL.r, COL.g, COL.b, a, core); }
        rib.end();
      }
      // the sheet: streaks along the rays behind the edge (side view = a fan of light flying out of the fingers)
      if (this.streaks && r > st.d0 + 0.5) {
        const trail = Math.min(r - st.d0, 3 + 0.3 * r), r0 = r - trail, step = Math.max(1, Math.ceil(st.n / 10));
        for (let j = 0; ; j = Math.min(st.n - 1, j + step)) {
          _ribStart(rib);
          st.at(j, r0, _p); _ribPt(rib, eye, _p.x, _p.y, _p.z, 0.003 + 0.0015 * r0, COL.r, COL.g, COL.b, 0, 0);
          st.at(j, r0 + trail * 0.7, _p); _ribPt(rib, eye, _p.x, _p.y, _p.z, 0.003 + 0.0015 * (r0 + trail * 0.7), COL.r, COL.g, COL.b, 0.3 * endFade, 0.1);
          st.at(j, r, _p); _ribPt(rib, eye, _p.x, _p.y, _p.z, 0.003 + 0.0015 * r, HOT.r, HOT.g, HOT.b, 0.6 * endFade, 0.5);
          rib.end();
          if (j === st.n - 1) break;
        }
      }
      const eg = 0.03 + 0.012 * r;
      st.at(0, r, _p); gl.add(_p.x, _p.y, _p.z, eg, 1, 0.55, 0.5, 0.9 * endFade * _nearFade(eye, _p, 0.8, 2.5), 1);
      st.at(st.n - 1, r, _p); gl.add(_p.x, _p.y, _p.z, eg, 1, 0.55, 0.5, 0.9 * endFade * _nearFade(eye, _p, 0.8, 2.5), 1);
      if (Math.random() < 0.7) {
        const j = Math.floor(Math.random() * (st.n - 1)), f = Math.random();
        st.at(j, r, _p); st.at(j + 1, r, _q); _p.lerp(_q, f);
        this.game.particles?.emit?.('magic', _p, 1, null);
      }
    }
    // glowing seams on the cut faces (the line burnt onto the surfaces as the front passes): a white-hot core in a
    // rift-red glow, a short flare when the blade bites, then red -> out
    for (let i = 0; i < TRACE.SEAM_MAX; i++) {
      const n = this.seamN[i], age = this.seamAge[i];
      if (!n || age >= TRACE.SEAM_LIFE) continue;
      const k = age / TRACE.SEAM_LIFE, a = (1 - k) ** 1.2, base = i * TRACE.SEAM_PTS * 3, S = this.seam;
      const bite = age < 0.09 ? 1 - age / 0.09 : 0, cool = Math.min(1, k * 2);
      const hw = ((0.01 + 0.0026 * this.seamD[i]) * (1.25 - 0.6 * k) + Math.min(0.02, this.seamR[i] * 0.01)) * (1.5 + 0.7 * bite);
      const cr = 1, cg = 0.5 - 0.28 * cool + 0.3 * bite, cb = 0.55 - 0.25 * cool + 0.3 * bite;
      _ribStart(rib);
      for (let j = 0; j <= n; j++) { const q = base + (j % n) * 3; _ribPt(rib, eye, S[q], S[q + 1], S[q + 2], hw, cr, cg, cb, a, Math.max(0, 1 - k * 1.4)); }
      rib.end();
    }
  }
  dispose() { this.live = false; }
}

/** 0 within a of the viewer's eye, 1 beyond b (smooth): keeps bright additive strips off the eyes. */
function _nearFade(eye, p, a = 0.6, b = 1.6) {
  if (!eye) return 1;
  return _fadeAt(eye, p.x, p.y, p.z, a, b);
}
function _fadeAt(eye, x, y, z, a, b) {
  const d = Math.sqrt((x - eye.x) ** 2 + (y - eye.y) ** 2 + (z - eye.z) ** 2);
  if (d >= b) return 1;
  if (d <= a) return 0;
  const k = (d - a) / (b - a);
  return k * k * (3 - 2 * k);
}

// Near-eye aware ribbon emitter. A per-vertex fade is not enough: a straight 2-point stroke scaled out to 10+ m has its
// vertices metres apart and its MIDDLE can fly right through the viewer's head (the opponent's screen went white). So
// between consecutive points, where the segment passes within `fb` of the eye, a few extra points are inserted and
// faded there. Emits exactly the plain points when nothing is near (no allocations: one static scratch record).
const _rp = { has: false, x: 0, y: 0, z: 0, w: 0, r: 0, g: 0, b: 0, a: 0, c: 0 };
const NEAR_SUB = 6;
function _ribStart(rib) { _rp.has = false; rib.start(); }
function _ribPt(rib, eye, x, y, z, w, r, g, b, a, c, fa = 0.6, fb = 1.6) {
  if (!eye) { rib.point(x, y, z, w, r, g, b, a, c); return; }
  if (_rp.has) {
    const dx = x - _rp.x, dy = y - _rp.y, dz = z - _rp.z, L2 = dx * dx + dy * dy + dz * dz;
    if (L2 > 0.16) {             // shorter segments: the per-vertex fade interpolates well enough
      const ex = eye.x - _rp.x, ey = eye.y - _rp.y, ez = eye.z - _rp.z;
      const tc = clamp((ex * dx + ey * dy + ez * dz) / L2, 0, 1);
      const cx = _rp.x + dx * tc - eye.x, cy = _rp.y + dy * tc - eye.y, cz = _rp.z + dz * tc - eye.z;
      const dm2 = cx * cx + cy * cy + cz * cz;
      if (dm2 < fb * fb) {
        const L = Math.sqrt(L2), half = Math.sqrt(fb * fb - dm2) / L;
        const t0 = Math.max(0, tc - half), t1 = Math.min(1, tc + half);
        const K = clamp(Math.ceil((t1 - t0) * L / 0.3), 2, NEAR_SUB);
        for (let k = 0; k <= K; k++) {
          const u = t0 + (t1 - t0) * (k / K);
          if (u <= 1e-4 || u >= 1 - 1e-4) continue;
          const px = _rp.x + dx * u, py = _rp.y + dy * u, pz = _rp.z + dz * u;
          rib.point(px, py, pz, _rp.w + (w - _rp.w) * u, _rp.r + (r - _rp.r) * u, _rp.g + (g - _rp.g) * u, _rp.b + (b - _rp.b) * u,
            (_rp.a + (a - _rp.a) * u) * _fadeAt(eye, px, py, pz, fa, fb), _rp.c + (c - _rp.c) * u);
        }
      }
    }
  }
  rib.point(x, y, z, w, r, g, b, a * _fadeAt(eye, x, y, z, fa, fb), c);
  _rp.has = true; _rp.x = x; _rp.y = y; _rp.z = z; _rp.w = w; _rp.r = r; _rp.g = g; _rp.b = b; _rp.a = a; _rp.c = c;
}
function _near(E, r, x, y, z, pad) { const dx = x - E[0], dy = y - E[1], dz = z - E[2]; return dx * dx + dy * dy + dz * dz <= (r + pad) * (r + pad); }

/** Start a release from decoded strokes (pooled entity, <= 4 live). */
export function startTraceCut(spells, owner, authority, strokes, count, opts = {}) {
  let tc = null;
  for (const c of POOL) if (!c.live && c.spells === spells) { tc = c; break; }
  if (!tc) {
    if (POOL.filter((c) => c.spells === spells).length < 4) { tc = new TraceCut(spells); POOL.push(tc); }
    else {
      // the oldest one finishes abruptly
      let best = null;
      for (const c of POOL) if (c.spells === spells && (!best || c.t > best.t)) best = c;
      tc = best; tc.live = false;
      const i = spells.effects.list.indexOf(tc); if (i >= 0) spells.effects.list.splice(i, 1);
    }
  }
  tc.start(owner, authority, strokes, count, opts);
  spells.effects.add(tc);
  return tc;
}

// =====================================================================================================================
// execute (local release + network replays of releases and previews)
// =====================================================================================================================
const _dec = []; for (let i = 0; i < TRACE.STROKES_MAX; i++) _dec.push(new Stroke());
const _O = [0, 0, 0];
/** rift.execute for payloads with extra.tc (1 release, 2 preview add, 3 preview drop). */
export function traceExecute(def, ctx, pl) {
  const ex = pl.extra, g = ctx.game, sp = ctx.spells;
  const remote = ctx.authority === false && !ctx.local;
  _O[0] = pl.origin.x; _O[1] = pl.origin.y; _O[2] = pl.origin.z;
  const tc = ex.tc | 0;
  if (tc === 2 || tc === 3) {
    if (!remote || pl.power > 0) return;                           // previews never cut, and only replays show them
    let set = ctx.state.rset;
    if (!set) set = ctx.state.rset = new TraceSet(sp, { local: false, owner: ctx.owner, side: ctx.side });
    const i = clamp(ex.i | 0, 0, TRACE.STROKES_MAX);
    if (tc === 3) { set.truncate(i); if (!set.count) set.clear(false); return; }
    if (decodeStrokes(ex.k, _O, _dec, 1) !== 1 || i > set.count) return;
    set.set(i, _dec[0]);
    return;
  }
  if (tc !== 1) return;
  if (remote) {
    const now = g.time.now;
    if (now - (ctx.state.lastTc1 ?? -99) < TRACE.REMOTE_MIN_GAP) return;
    ctx.state.lastTc1 = now;
    ctx.state.rset?.clear(false);
  }
  const n = decodeStrokes(ex.k, _O, _dec);
  if (!n) return;
  startTraceCut(sp, ctx.owner, ctx.authority !== false, _dec, n, { local: ctx.local, side: ctx.side });
  g.audio?.play?.('rift_whoosh', pl.origin, { volume: 1, pitch: 1.15 });
}

/**
 * AI telegraph helper ('spell:cast' listeners, e.g. Rival dodge): does a traced release (extra.tc 1) reach the sphere
 * (center, radius)? Returns the seconds until the sweeping front gets there (writes the cutting panel's normal into
 * outN), or -1. Previews and classic payloads return -1. Allocation free (module scratch).
 */
const _thrP = new Float64Array(MAX_PANELS * PS), _thrR = new Int16Array(TRACE.STROKES_MAX * 2);
export function traceThreat(e, center, radius, outN) {
  const ex = e && e.extra;
  if (!ex || (ex.tc | 0) !== 1 || !(e.power > 0) || !e.origin) return -1;
  _O[0] = e.origin.x; _O[1] = e.origin.y; _O[2] = e.origin.z;
  const n = decodeStrokes(ex.k, _O, _dec);
  if (!n) return -1;
  const np = buildPanels(_dec, n, TRACE.RANGE, _thrP, _thrR);
  let dmin = TRACE.D0_MAX;
  for (let i = 0; i < n; i++) dmin = Math.min(dmin, _dec[i].d0);
  for (let k = 0; k < np; k++) {
    if (!panelHitSphere(_thrP, k, center.x, center.y, center.z, radius)) continue;
    const o = k * PS, dx = center.x - _thrP[o + 4], dy = center.y - _thrP[o + 5], dz = center.z - _thrP[o + 6];
    const d = Math.sqrt(dx * dx + dy * dy + dz * dz);
    if (d > TRACE.RANGE + radius) continue;
    if (outN) outN.set(_thrP[o], _thrP[o + 1], _thrP[o + 2]);
    return TRACE.FLASH + TRACE.SWEEP * clamp((d - dmin) / (TRACE.RANGE - dmin), 0, 1);
  }
  return -1;
}

// =====================================================================================================================
// LocalTrace: the local player's drawing state machine (rift.js hooks call into it; ctx.local only)
// =====================================================================================================================
const _stroke = new Stroke();
const _tip = new THREE.Vector3(), _eye = new THREE.Vector3(), _tipOff = new THREE.Vector3();
export class LocalTrace {
  constructor(ctx) {
    this.ctx = ctx;
    this.builder = new StrokeBuilder();
    this.set = new TraceSet(ctx.spells, { local: true, owner: ctx.owner, side: ctx.side });
    this.set.onCleared = () => this._previewClear();
    this.drawing = false; this.refused = false; this.loop = null; this.tokens = TRACE.PREVIEW_RATE; this.fullT = 0;
    this.speedPeak = 0; this.flatK = 0; this.lastSpark = 0;
  }
  get flat() { return !this.ctx.game.rig?.isXR; }
  /**
   * Fingertip (VR: between the index and middle tips of the sword sign, measured on the arms model in the aim frame:
   * TIP_FWD along the aim ray, TIP_SIDE toward the thumb-less side (mirrored for the left hand), TIP_UP) or the
   * crosshair point (desktop).
   */
  tip(out) {
    const h = this.ctx.hand, rig = this.ctx.game.rig;
    if (this.flat && rig) return out.copy(rig.headForward).multiplyScalar(TRACE.FLAT_DIST).add(rig.head);
    out.copy(h.aimPos).addScaledVector(h.aimDir, TRACE.TIP_FWD);
    if (h.aimQuat) out.add(_tipOff.set(this.ctx.side === 'left' ? -TRACE.TIP_SIDE : TRACE.TIP_SIDE, TRACE.TIP_UP, 0).applyQuaternion(h.aimQuat));
    return out;
  }
  eye(out) { const rig = this.ctx.game.rig; return rig ? out.copy(rig.head) : out.copy(this.ctx.hand.pos); }
  /** Angular length the current mana pays for (minus stacked strokes). */
  budget() {
    const o = this.ctx.owner, mana = o.infiniteMana || o.mana === undefined ? TRACE.COST_MAX : Math.min(TRACE.COST_MAX, o.mana);
    return angForCost(mana) - this.set.total;
  }
  projectedCost() { return costOf(this.set.total + (this.drawing ? this.builder.ang : 0)); }
  get busy() { return this.drawing || this.set.count > 0; }

  press() {
    const ctx = this.ctx;
    this.eye(_eye); this.tip(_tip);
    this.builder.begin(_eye, _tip, this.flat);
    this.drawing = true; this.speedPeak = 0;
    this.refused = this.set.count >= TRACE.STROKES_MAX || this.budget() <= TRACE.MIN_ANG;
    if (this.refused) { ctx.haptic(0.25, 15); return; }
    this.loop?.stop?.(0.05);
    this.loop = ctx.sound('charge_loop', _tip, { loop: true, volume: 0.15, pitch: 1.4 }) || null;
  }
  /** Every frame while the trigger is held. Returns 'flick' when the classic crescent should fire instead. */
  hold(dt) {
    const ctx = this.ctx, h = ctx.hand, b = this.builder;
    if (!this.drawing) return null;
    this.eye(_eye); this.tip(_tip);
    // XR: a fast flick with nothing stacked keeps the classic 断弧 crescent
    if (!this.flat && !this.set.count) {
      this.speedPeak = Math.max(this.speedPeak, h.speed);
      if (b.t <= TRACE.FLICK_T && this.speedPeak >= TRACE.FLICK_SPEED && h.speed < Math.max(1.2, this.speedPeak * 0.45)) { this._endDraw(); return 'flick'; }
    }
    const room = !this.refused && b.ang < this.budget();
    const res = b.sample(_eye, _tip, dt, room);
    if (res < 0) { this.endStroke(); ctx.finish(); return null; }
    const tipSpeed = this.flat ? 0 : h.speed;
    const k = Math.min(1, tipSpeed / 1.5);
    if (this.loop) { this.loop.setPosition?.(b.sm); this.loop.setVolume?.(0.15 + 0.25 * k); this.loop.setPitch?.(1.4 + 0.6 * k); }
    if (!room && !this.refused) {
      this.fullT -= dt;
      if (this.fullT <= 0) { this.fullT = 0.33; ctx.haptic(0.25, 15); }
    } else if (!this.flat) {
      const st = ctx.state; st._hT = (st._hT || 0) - dt;
      if (st._hT <= 0) { st._hT = 0.045; ctx.haptic(0.08 + 0.12 * k, 12); }
    }
    ctx.state.charge = this.projectedCost() / TRACE.COST_MAX;
    this._drawLive(!room);
    return null;
  }
  /** Trigger released (not cancelled). Returns 'classic' (fire the crescent), 'stroke', 'undo' or null. */
  release() {
    const b = this.builder;
    if (!this.drawing) return null;
    const quick = this.flat ? (b.t < TRACE.FLAT_QUICK_T || b.ang < TRACE.MIN_ANG) : (b.path < TRACE.TAP_LEN && b.t < TRACE.TAP_T);
    if (quick) {
      this._endDraw();
      if (!this.set.count) return 'classic';
      this.undo();
      return 'undo';
    }
    return this.endStroke() ? 'stroke' : null;
  }
  cancel() { this._endDraw(); }
  _endDraw() { this.drawing = false; this.loop?.stop?.(0.05); this.loop = null; }
  /** Finish the stroke being drawn: valid -> stacked (and previewed). */
  endStroke() {
    const ctx = this.ctx, g = ctx.game;
    const was = this.drawing;
    this._endDraw();
    if (!was || this.refused) return false;
    if (!this.builder.finish(_stroke)) { ctx.sound('fizzle', null, { volume: 0.2, pitch: 1.6 }); return false; }
    if (!this.set.add(_stroke)) return false;
    _stroke.at(_stroke.n - 1, _stroke.d0, _p);
    g.audio?.play?.('magic_generic', _p, { volume: 0.25, pitch: 1.6 });
    ctx.haptic(0.35, 25);
    return true;
  }
  undo() {
    const ctx = this.ctx;
    if (!this.set.count) return;
    this.set.truncate(this.set.count - 1);
    ctx.sound('fizzle', null, { volume: 0.3, pitch: 1.2 });
    ctx.haptic(0.3, 20);
    if (!this.set.count) this.set.clear(false);
  }
  /** Drop everything (unequip / timeout). */
  clear(fade = true) {
    this._endDraw();
    if (this.set.count) { this.set.clear(fade); this._previewClear(); }
  }

  /** Release input of this hand: VR grip; desktop grip key or the other mouse button. Returns true when consumed. */
  input() {
    const ctx = this.ctx, h = ctx.hand;
    if (!this.busy) return false;
    const grip = h.buttons && h.buttons.grip;
    let btn = grip && grip.fresh ? grip : null;
    if (!btn && this.flat) {
      const o = ctx.otherHand && ctx.otherHand.buttons && ctx.otherHand.buttons.trigger;
      // the other mouse button releases only when there is something to release (a quick first click keeps fusion)
      if (o && o.fresh && (this.set.count > 0 || (this.drawing && this.builder.t >= TRACE.FLAT_QUICK_T && this.builder.ang >= TRACE.MIN_ANG))) btn = o;
    }
    if (!btn) return false;
    btn.consume?.();
    if (this.drawing) { this.endStroke(); ctx.finish(); }
    this.fire();
    return true;
  }
  /** Release every stacked stroke: commit cost + cooldown, cast the payload (execute runs the cut). */
  fire() {
    const ctx = this.ctx, set = this.set, n = set.count;
    if (!n) return false;
    const cost = costOf(set.total), cd = cooldownOf(n);
    if (!ctx.commit(cost, cd)) { ctx.fizzle('mana'); return false; }
    // origin = stroke 0's eye rounded to mm and clamped exactly as the network does (peers decode the same numbers)
    const E0 = set.strokes[0].E;
    _O[0] = Math.round(E0[0] * 1000) / 1000; _O[1] = Math.round(E0[1] * 1000) / 1000; _O[2] = Math.round(E0[2] * 1000) / 1000;
    clampPos(_O);
    _v.set(0, 0, 0);
    const k = [];
    for (let i = 0; i < n; i++) {
      const s = set.strokes[i], m = s.n >> 1;
      k.push(encodeStroke(s, _O));
      _v.x += s.u[m * 3]; _v.y += s.u[m * 3 + 1]; _v.z += s.u[m * 3 + 2];
    }
    if (_v.lengthSq() < 1e-8) _v.copy(this.ctx.hand.aimDir);
    _v.normalize();
    _p.set(_O[0], _O[1], _O[2]);
    set.clear(false); set.sent = 0;
    ctx.haptic(1, 80);
    ctx.otherHand?.haptic?.(0.3, 40);
    ctx.state.charge = 0;
    ctx.cast(_p, _v, 1, { tc: 1, k });
    return true;
  }

  /** Every frame while equipped (local): pose, idle timeout, preview pump. */
  update(dt) {
    const ctx = this.ctx, g = ctx.game, set = this.set;
    const tk = g.telekinesis;
    const holding = tk && tk.isHolding && tk.isHolding(ctx.hand);
    ctx.state.pose = holding ? null : 'sword'; ctx.state.poseWeight = 1;
    if (!this.drawing && set.count && set.fadeT < 0 && g.time.now - set.lastAdd > TRACE.IDLE_TIMEOUT) this.clear(true);
    if (!this.drawing) ctx.state.charge = set.count ? this.projectedCost() / TRACE.COST_MAX : 0;
    // previews (rate limited): the opponent sees the stacked lines
    this.tokens = Math.min(TRACE.PREVIEW_RATE, this.tokens + dt * TRACE.PREVIEW_RATE);
    const net = g.net;
    if (!net || !net.inSession) { set.sent = set.count; set.dropTo = -1; return; }
    if (set.dropTo >= 0) { this._preview(3, set.dropTo, null); set.dropTo = -1; }
    if (set.sent > set.count) set.sent = set.count;
    while (set.sent < set.count && this.tokens >= 1 && set.fadeT < 0) {
      this.tokens -= 1;
      this._preview(2, set.sent, set.strokes[set.sent]);
      set.sent++;
    }
  }
  _previewClear() { const net = this.ctx.game.net; if (net && net.inSession && this.set.sent > 0) this._preview(3, 0, null); this.set.sent = 0; this.set.dropTo = -1; }
  _preview(tc, i, s) {
    const ctx = this.ctx, net = ctx.game.net;
    if (!net || !net.broadcastCast) return;
    let origin, dir, extra;
    if (s) {
      const O = [Math.round(s.E[0] * 1000) / 1000, Math.round(s.E[1] * 1000) / 1000, Math.round(s.E[2] * 1000) / 1000];
      clampPos(O);
      const m = s.n >> 1;
      origin = O; dir = [s.u[m * 3], s.u[m * 3 + 1], s.u[m * 3 + 2]];
      extra = { tc, i, k: [encodeStroke(s, O)] };
    } else {
      origin = [ctx.hand.pos.x, ctx.hand.pos.y, ctx.hand.pos.z]; dir = [ctx.hand.aimDir.x, ctx.hand.aimDir.y, ctx.hand.aimDir.z];
      extra = { tc, i };
    }
    try { net.broadcastCast({ spellId: ctx.def.id, side: ctx.side, origin, dir, power: 0, extra }); } catch (e) { ctx.game.reportError('trace.preview', e); }
  }

  /** The line being drawn: raw (smoothed) samples up to the live fingertip. */
  _drawLive(full) {
    const ctx = this.ctx, fx = ctx.spells.fx, rib = fx.ribbons, gl = fx.glows, b = this.builder, g = ctx.game;
    if (this.refused) return;
    const n = b.n;
    // trailing ~8 cm hot, the rest the 断弧 red; greyed tail once the mana cap is reached
    let total = 0, acc = 0;
    for (let i = 1; i < n; i++) { b.point(i, _p); b.point(i - 1, _q); total += _p.distanceTo(_q); }
    rib.start();
    for (let i = 0; i < n; i++) {
      b.point(i, _p);
      if (i > 0) { b.point(i - 1, _q); acc += _p.distanceTo(_q); }
      const hot = this.flat ? 0 : clamp(1 - (total - acc) / 0.08, 0, 1);
      if (full && i > n - 4) rib.point(_p.x, _p.y, _p.z, 0.004, 0.5, 0.5, 0.5, 0.4, 0);
      else rib.point(_p.x, _p.y, _p.z, 0.0042 + 0.003 * hot, COL.r + (HOT.r - COL.r) * hot, COL.g + (HOT.g - COL.g) * hot, COL.b + (HOT.b - COL.b) * hot, 0.95, 0.6 + 0.4 * hot);
    }
    if (!full) rib.point(b.sm.x, b.sm.y, b.sm.z, 0.007, HOT.r, HOT.g, HOT.b, 0.95, 1);
    rib.end();
    // soft halo
    rib.start();
    for (let i = 0; i < n; i++) { b.point(i, _p); rib.point(_p.x, _p.y, _p.z, 0.014, COL.r, COL.g * 0.6, COL.b * 0.7, 0.18, 0); }
    rib.end();
    // fingertip spark (kept off the eyes)
    this.eye(_eye);
    if (b.sm.distanceTo(_eye) >= 0.25) {
      const s = this.flat ? 0.5 : 1;
      gl.add(b.sm.x, b.sm.y, b.sm.z, 0.02 * s, 1, 0.9, 0.85, 1, 1);
      gl.add(b.sm.x, b.sm.y, b.sm.z, 0.06 * s, COL.r, COL.g, COL.b, 0.5, 0);
    }
    if (!this.flat && ctx.hand.speed > 0.3 && g.time.frame - this.lastSpark >= 2) { this.lastSpark = g.time.frame; g.particles?.emit?.('spark', b.sm, 1, null); }
  }
}
