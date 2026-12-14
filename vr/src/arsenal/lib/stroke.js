// H1 — finger-trace shapes for spells (ice_sculpt, light_bridge, rift_drop, sigil_draw, ...).
//
// PURE part (no game, unit tested in tests/unit/spell-helpers.test.mjs; points are flat arrays [x0,y0, x1,y1, ...]):
//   classifyStroke(pts, n, out?) -> out { kind: 'line'|'circle'|'triangle'|'square'|'zigzag'|'loop'|null, score 0..1,
//        closed, gap (end-start distance), length, area (closed: polygon area, m^2), centroid {x,y}, size (bbox diagonal),
//        corners (simplified polygon vertex count), poly (Float32Array of the simplified polygon), np }
//   resample(pts, n, m, out) -> m   equidistant resampling along the path
//   simplifyPoly(pts, n, tol, out, closed) -> count   Ramer-Douglas-Peucker in 2D
//   polygonArea(pts, n) (signed, CCW +)   convexHull2D(pts, n, out) -> count   selfIntersects(pts, n)
//   triangulate(pts, n, outIdx) -> triangle count (ear clipping, any simple polygon)
//   convexParts(pts, n, maxParts=6) -> [{ pts: Float32Array, n }]   ear clipping + greedy merge of convex neighbours
//        (Hertel-Mehlhorn); more parts than maxParts: the smallest are merged into their hull neighbours' hull / dropped
//   encodePts(pts3, n, origin, maxNums=24, out=[]) -> int[] (cm, relative to origin, resampled to <= maxNums/3 points)
//   decodePts(ints, origin, out Float32Array) -> n
// GAME part:
//   traceGesture(o) -> hooks { press, hold, release, cancel, unequip }  (spread into the def; costMode 'cast' and commit
//        in onStroke). Samples the fingertip (VR: index tip of the aim frame, like 断弧; desktop: the crosshair, i.e. a
//        mouse-look drag while LMB is held) with trace.js StrokeBuilder, draws the live stroke, and on release builds a
//        StrokeResult:
//        { kind, score, closed, gap, area, size, centroid2 {x,y}, pts2 (Float32Array 2D in the view plane, metres at the
//          drawing distance), n2, eye (Vector3), view (unit Vector3), right, up, world (Float32Array xyz), nw, normal }
//      o: { mode: 'plane'|'ground'|'eye' (projectStroke mode), closedOnly, openOnly, minSize (m, default 0.12),
//           maxPts (world points, default 24), range (eye/ground: max distance, default 25), desktopDist (3),
//           color ('#9fe8ff'), onStroke(ctx, res) (VR + desktop, NOT for AI), onFail(ctx, reason) ('short'|'open'|'closed'|
//           'small'|'shape'), onDraw(ctx, b) per frame, aiShape (AI hands: a kind to cast directly via onAi(ctx)) }
//   projectStroke(ctx, res, mode, out Float32Array, max=24, range=25) -> n world points
//      'plane': the drawn points themselves (VR); on desktop the eye rays scaled to desktopDist (3 m)
//      'eye':   each eye ray -> first world hit (terrain / pieces) within range, else interpolated distance of the
//               neighbours' hits (or range * 0.5)
//      'ground': each eye ray -> terrain / static ground hit (rays above the horizon are pitched down to hit at range)
import * as THREE from 'three';
import { StrokeBuilder, TRACE } from '../../magic/trace.js';
import { desktop, line } from './core.js';
import { GROUP, groups } from '../../core/config.js';

const clampN = (v, a, b) => (v < a ? a : v > b ? b : v);

// =====================================================================================================================
// pure 2D geometry
// =====================================================================================================================
/** Signed area of polygon pts[0..n) (CCW positive). */
export function polygonArea(pts, n) {
  let a = 0;
  for (let i = 0, j = n - 1; i < n; j = i++) a += pts[j * 2] * pts[i * 2 + 1] - pts[i * 2] * pts[j * 2 + 1];
  return a * 0.5;
}

/** Path length of an open polyline. */
export function pathLength(pts, n) {
  let L = 0;
  for (let i = 1; i < n; i++) L += Math.hypot(pts[i * 2] - pts[i * 2 - 2], pts[i * 2 + 1] - pts[i * 2 - 1]);
  return L;
}

/** Resample a polyline into m equidistant points (out Float32Array >= 2m). Returns m (or n when n < 2). */
export function resample(pts, n, m, out) {
  if (n < 2) { if (n === 1) { out[0] = pts[0]; out[1] = pts[1]; } return n; }
  const L = pathLength(pts, n);
  if (L < 1e-9) { for (let k = 0; k < m; k++) { out[k * 2] = pts[0]; out[k * 2 + 1] = pts[1]; } return m; }
  const step = L / (m - 1);
  out[0] = pts[0]; out[1] = pts[1];
  let k = 1, acc = 0, i = 1;
  let px = pts[0], py = pts[1];
  while (k < m - 1 && i < n) {
    const qx = pts[i * 2], qy = pts[i * 2 + 1];
    const d = Math.hypot(qx - px, qy - py);
    if (acc + d >= step && d > 0) {
      const t = (step - acc) / d;
      px = px + (qx - px) * t; py = py + (qy - py) * t;
      out[k * 2] = px; out[k * 2 + 1] = py; k++;
      acc = 0;
    } else { acc += d; px = qx; py = qy; i++; }
  }
  for (; k < m; k++) { out[k * 2] = pts[(n - 1) * 2]; out[k * 2 + 1] = pts[(n - 1) * 2 + 1]; }
  return m;
}

function segDist2(px, py, ax, ay, bx, by) {
  const abx = bx - ax, aby = by - ay, l2 = abx * abx + aby * aby;
  let t = l2 > 1e-12 ? ((px - ax) * abx + (py - ay) * aby) / l2 : 0;
  t = t < 0 ? 0 : t > 1 ? 1 : t;
  const dx = ax + abx * t - px, dy = ay + aby * t - py;
  return dx * dx + dy * dy;
}

const _keep = new Uint8Array(512), _stack = new Int16Array(1024);
/**
 * Ramer-Douglas-Peucker (2D). closed: the polyline is a loop (pts[n-1] ~ pts[0] or not): split at the vertex farthest
 * from pts[0] so both halves simplify. Writes the kept points to out, returns the count (closed: last != first).
 */
export function simplifyPoly(pts, n, tol, out, closed = false) {
  if (n <= 2) { for (let i = 0; i < n * 2; i++) out[i] = pts[i]; return n; }
  n = Math.min(n, 512);
  const keep = _keep; keep.fill(0, 0, n);
  const t2 = tol * tol;
  let sp = 0;
  const run = (lo, hi) => { keep[lo] = 1; keep[hi] = 1; _stack[sp++] = lo; _stack[sp++] = hi; };
  if (closed) {
    let far = 0, fd = -1;
    for (let i = 1; i < n; i++) { const d = (pts[i * 2] - pts[0]) ** 2 + (pts[i * 2 + 1] - pts[1]) ** 2; if (d > fd) { fd = d; far = i; } }
    run(0, far); run(far, n - 1);
  } else run(0, n - 1);
  while (sp > 0) {
    const hi = _stack[--sp], lo = _stack[--sp];
    if (hi - lo < 2) continue;
    let best = -1, bd = t2;
    const ax = pts[lo * 2], ay = pts[lo * 2 + 1], bx = pts[hi * 2], by = pts[hi * 2 + 1];
    for (let i = lo + 1; i < hi; i++) { const d = segDist2(pts[i * 2], pts[i * 2 + 1], ax, ay, bx, by); if (d > bd) { bd = d; best = i; } }
    if (best >= 0) { keep[best] = 1; _stack[sp++] = lo; _stack[sp++] = best; _stack[sp++] = best; _stack[sp++] = hi; }
  }
  let m = 0;
  for (let i = 0; i < n; i++) if (keep[i]) { out[m * 2] = pts[i * 2]; out[m * 2 + 1] = pts[i * 2 + 1]; m++; }
  if (closed && m > 2) {
    // drop the duplicated closing point and the start point when it lies on a straight edge
    if (Math.hypot(out[(m - 1) * 2] - out[0], out[(m - 1) * 2 + 1] - out[1]) < tol) m--;
    m = dropStraight(out, m, tol);
  }
  return m;
}

/** Remove vertices of a closed polygon whose distance to the chord of their neighbours is < tol (in place). */
function dropStraight(P, m, tol) {
  let changed = true;
  while (changed && m > 3) {
    changed = false;
    for (let i = 0; i < m && m > 3; i++) {
      const a = (i + m - 1) % m, b = (i + 1) % m;
      if (segDist2(P[i * 2], P[i * 2 + 1], P[a * 2], P[a * 2 + 1], P[b * 2], P[b * 2 + 1]) < tol * tol * 0.81) {
        for (let k = i; k < m - 1; k++) { P[k * 2] = P[k * 2 + 2]; P[k * 2 + 1] = P[k * 2 + 3]; }
        m--; changed = true; break;
      }
    }
  }
  return m;
}

/** Convex hull (monotone chain), CCW, into out; returns the count. Allocates one index array (call per stroke). */
export function convexHull2D(pts, n, out) {
  const idx = Array.from({ length: n }, (_, i) => i).sort((a, b) => pts[a * 2] - pts[b * 2] || pts[a * 2 + 1] - pts[b * 2 + 1]);
  const H = [];
  const cross = (o, a, b) => (pts[a * 2] - pts[o * 2]) * (pts[b * 2 + 1] - pts[o * 2 + 1]) - (pts[a * 2 + 1] - pts[o * 2 + 1]) * (pts[b * 2] - pts[o * 2]);
  for (const i of idx) { while (H.length >= 2 && cross(H[H.length - 2], H[H.length - 1], i) <= 0) H.pop(); H.push(i); }
  const lo = H.length + 1;
  for (let k = idx.length - 2; k >= 0; k--) { const i = idx[k]; while (H.length >= lo && cross(H[H.length - 2], H[H.length - 1], i) <= 0) H.pop(); H.push(i); }
  H.pop();
  for (let k = 0; k < H.length; k++) { out[k * 2] = pts[H[k] * 2]; out[k * 2 + 1] = pts[H[k] * 2 + 1]; }
  return H.length;
}

function segX(ax, ay, bx, by, cx, cy, dx, dy) {
  const d1 = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax), d2 = (bx - ax) * (dy - ay) - (by - ay) * (dx - ax);
  const d3 = (dx - cx) * (ay - cy) - (dy - cy) * (ax - cx), d4 = (dx - cx) * (by - cy) - (dy - cy) * (bx - cx);
  return ((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0)) && ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0));
}
/** Does the closed polygon cross itself? O(n^2), n <= ~32. */
export function selfIntersects(pts, n) {
  for (let i = 0; i < n; i++) {
    const i2 = (i + 1) % n;
    for (let j = i + 2; j < n; j++) {
      const j2 = (j + 1) % n;
      if (j2 === i) continue;
      if (segX(pts[i * 2], pts[i * 2 + 1], pts[i2 * 2], pts[i2 * 2 + 1], pts[j * 2], pts[j * 2 + 1], pts[j2 * 2], pts[j2 * 2 + 1])) return true;
    }
  }
  return false;
}

/** Ear-clipping triangulation of a simple polygon (any winding). Writes index triples to outIdx; returns the count. */
export function triangulate(pts, n, outIdx) {
  if (n < 3) return 0;
  const ccw = polygonArea(pts, n) > 0;
  const V = []; for (let i = 0; i < n; i++) V.push(ccw ? i : n - 1 - i);
  let t = 0, guard = 0;
  const X = (i) => pts[i * 2], Y = (i) => pts[i * 2 + 1];
  const convex = (a, b, c) => (X(b) - X(a)) * (Y(c) - Y(a)) - (Y(b) - Y(a)) * (X(c) - X(a)) > 1e-12;
  const inside = (p, a, b, c) => {
    const s1 = (X(b) - X(a)) * (Y(p) - Y(a)) - (Y(b) - Y(a)) * (X(p) - X(a));
    const s2 = (X(c) - X(b)) * (Y(p) - Y(b)) - (Y(c) - Y(b)) * (X(p) - X(b));
    const s3 = (X(a) - X(c)) * (Y(p) - Y(c)) - (Y(a) - Y(c)) * (X(p) - X(c));
    return s1 >= 0 && s2 >= 0 && s3 >= 0;
  };
  while (V.length > 3 && guard++ < n * n) {
    let clipped = false;
    for (let k = 0; k < V.length; k++) {
      const a = V[(k + V.length - 1) % V.length], b = V[k], c = V[(k + 1) % V.length];
      if (!convex(a, b, c)) continue;
      let ok = true;
      for (const p of V) { if (p !== a && p !== b && p !== c && inside(p, a, b, c)) { ok = false; break; } }
      if (!ok) continue;
      outIdx[t * 3] = a; outIdx[t * 3 + 1] = b; outIdx[t * 3 + 2] = c; t++;
      V.splice(k, 1); clipped = true; break;
    }
    if (!clipped) { // degenerate (collinear) remainder: fan it
      for (let k = 1; k + 1 < V.length; k++) { outIdx[t * 3] = V[0]; outIdx[t * 3 + 1] = V[k]; outIdx[t * 3 + 2] = V[k + 1]; t++; }
      return t;
    }
  }
  if (V.length === 3) { outIdx[t * 3] = V[0]; outIdx[t * 3 + 1] = V[1]; outIdx[t * 3 + 2] = V[2]; t++; }
  return t;
}

function isConvexRing(ring, pts) {
  const m = ring.length; let sign = 0;
  for (let i = 0; i < m; i++) {
    const a = ring[i], b = ring[(i + 1) % m], c = ring[(i + 2) % m];
    const cr = (pts[b * 2] - pts[a * 2]) * (pts[c * 2 + 1] - pts[a * 2 + 1]) - (pts[b * 2 + 1] - pts[a * 2 + 1]) * (pts[c * 2] - pts[a * 2]);
    if (Math.abs(cr) < 1e-12) continue;
    const s = cr > 0 ? 1 : -1;
    if (sign === 0) sign = s; else if (s !== sign) return false;
  }
  return true;
}
function ringArea(ring, pts) { let a = 0; for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) a += pts[ring[j] * 2] * pts[ring[i] * 2 + 1] - pts[ring[i] * 2] * pts[ring[j] * 2 + 1]; return Math.abs(a) * 0.5; }

/**
 * Decompose a simple polygon into convex parts (<= maxParts): ear clipping, then greedily merge two parts sharing an
 * edge while the union stays convex (biggest unions first). If still more than maxParts, the smallest parts are
 * dropped (their area is reported as `lost`). Returns { parts: [{ pts: Float32Array, n, area }], lost }.
 * Allocates (call once per cast, not per frame).
 */
export function convexParts(pts, n, maxParts = 6) {
  const tri = new Int32Array(Math.max(3, (n - 2) * 3));
  const t = triangulate(pts, n, tri);
  let rings = [];
  for (let i = 0; i < t; i++) rings.push([tri[i * 3], tri[i * 3 + 1], tri[i * 3 + 2]]);
  let merged = true;
  while (merged && rings.length > 1) {
    merged = false;
    let best = null, bestA = -1;
    for (let i = 0; i < rings.length; i++) {
      for (let j = i + 1; j < rings.length; j++) {
        const u = unionRing(rings[i], rings[j]);
        if (!u || !isConvexRing(u, pts)) continue;
        const a = ringArea(u, pts);
        if (a > bestA) { bestA = a; best = [i, j, u]; }
      }
    }
    if (best) { const [i, j, u] = best; rings.splice(j, 1); rings[i] = u; merged = true; }
  }
  rings.sort((a, b) => ringArea(b, pts) - ringArea(a, pts));
  let lost = 0;
  while (rings.length > maxParts) lost += ringArea(rings.pop(), pts);
  const parts = rings.map((r) => {
    const P = new Float32Array(r.length * 2);
    r.forEach((k, i) => { P[i * 2] = pts[k * 2]; P[i * 2 + 1] = pts[k * 2 + 1]; });
    return { pts: P, n: r.length, area: ringArea(r, pts) };
  });
  return { parts, lost };
}
/** Union of two index rings sharing exactly one edge (a,b) / (b,a); null otherwise. */
function unionRing(A, B) {
  for (let i = 0; i < A.length; i++) {
    const a0 = A[i], a1 = A[(i + 1) % A.length];
    for (let j = 0; j < B.length; j++) {
      const b0 = B[j], b1 = B[(j + 1) % B.length];
      if (a0 === b1 && a1 === b0) {
        const out = [];
        for (let k = 0; k < A.length; k++) { out.push(A[(i + 1 + k) % A.length]); }   // a1 ... a0
        // B from b1(=a0) around to b0(=a1), skipping both ends
        for (let k = 2; k < B.length; k++) out.push(B[(j + k) % B.length]);
        return out;
      }
    }
  }
  return null;
}

// =====================================================================================================================
// classifier
// =====================================================================================================================
const RS = 48;
const _rs = new Float32Array(RS * 2), _poly = new Float32Array(RS * 2);

/** Fresh result object for classifyStroke (reuse it; classifyStroke never allocates). */
export function strokeResult() {
  return { kind: null, score: 0, closed: false, gap: 0, length: 0, area: 0, size: 0, centroid: { x: 0, y: 0 }, corners: 0, poly: new Float32Array(RS * 2), np: 0, cv: 0 };
}
const _defOut = strokeResult();

/**
 * Classify a drawn 2D stroke (metres or any unit: the thresholds are relative to the stroke size).
 *   closed: end within 22 % of the bbox diagonal of the start and the path > 1.7 x the bbox diagonal
 *   line: open, straightness (chord / path) >= 0.9
 *   zigzag: open, >= 2 sharp turns (> 95 deg) along the simplified path
 *   circle: closed, radial spread (std / mean of the distance to the centroid) <= 0.16 and no strong corner
 *   triangle / square: closed, 3 / 4 corners after RDP (tol 9 % of the size)
 *   loop: closed but none of the above (also: an open curl with self-crossing)
 * score 0..1 = how cleanly the shape matches (1 = perfect).
 */
export function classifyStroke(pts, n, out = _defOut) {
  out.kind = null; out.score = 0; out.closed = false; out.gap = 0; out.length = 0; out.area = 0; out.size = 0; out.corners = 0; out.np = 0; out.cv = 0;
  out.centroid.x = 0; out.centroid.y = 0;
  if (n < 3) return out;
  let x0 = Infinity, y0 = Infinity, x1 = -Infinity, y1 = -Infinity;
  for (let i = 0; i < n; i++) { const x = pts[i * 2], y = pts[i * 2 + 1]; if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; }
  const size = Math.hypot(x1 - x0, y1 - y0);
  out.size = size;
  if (size < 1e-6) return out;
  const L = pathLength(pts, n);
  out.length = L;
  const gap = Math.hypot(pts[(n - 1) * 2] - pts[0], pts[(n - 1) * 2 + 1] - pts[1]);
  out.gap = gap;
  const m = resample(pts, n, RS, _rs);
  // centroid of the resampled path (uniform in arc length)
  let cx = 0, cy = 0;
  for (let i = 0; i < m; i++) { cx += _rs[i * 2]; cy += _rs[i * 2 + 1]; }
  cx /= m; cy /= m; out.centroid.x = cx; out.centroid.y = cy;
  const closed = gap < 0.22 * size && L > 1.7 * size;
  out.closed = closed;
  const tol = 0.09 * size;
  if (!closed) {
    // straightness on a lightly simplified path (hand jitter must not make a straight line look curved)
    const nl = simplifyPoly(_rs, m, 0.035 * size, out.poly, false);
    const straight = gap / Math.max(1e-9, pathLength(out.poly, nl));
    const np = simplifyPoly(_rs, m, tol, out.poly, false);
    out.np = np;
    let sharp = 0;
    for (let i = 1; i < np - 1; i++) if (turnAngle(out.poly, i - 1, i, i + 1) > 95 * Math.PI / 180) sharp++;
    out.corners = sharp;
    if (straight >= 0.9) { out.kind = 'line'; out.score = clampN((straight - 0.9) / 0.08, 0, 1) * 0.5 + 0.5; return out; }
    if (sharp >= 2) { out.kind = 'zigzag'; out.score = clampN(0.55 + 0.15 * (sharp - 2) + 0.3 * (1 - straight), 0, 1); return out; }
    if (L > 2.4 * size && selfIntersects(out.poly, np)) { out.kind = 'loop'; out.score = 0.5; return out; }
    return out;                                                    // an open curve: nothing
  }
  // closed: radial spread for the circle test
  let mean = 0;
  for (let i = 0; i < m; i++) mean += Math.hypot(_rs[i * 2] - cx, _rs[i * 2 + 1] - cy);
  mean /= m;
  let v = 0;
  for (let i = 0; i < m; i++) { const d = Math.hypot(_rs[i * 2] - cx, _rs[i * 2 + 1] - cy) - mean; v += d * d; }
  const cv = Math.sqrt(v / m) / Math.max(1e-9, mean);
  out.cv = cv;
  const np = simplifyPoly(_rs, m, tol, out.poly, true);
  out.np = np; out.corners = np;
  out.area = Math.abs(polygonArea(_rs, m));
  // the sharpest turn: circles have none above ~70 deg
  let maxTurn = 0;
  for (let i = 0; i < m - 1; i += 1) {
    const a = (i + m - 4) % (m - 1), c = (i + 4) % (m - 1);
    const t = turnAngle(_rs, a, i, c);
    if (t > maxTurn) maxTurn = t;
  }
  const corner = maxTurn > 78 * Math.PI / 180;
  if (cv <= 0.16 && (!corner || np >= 6)) { out.kind = 'circle'; out.score = clampN(1 - cv / 0.2, 0, 1); return out; }
  if (np === 3) { out.kind = 'triangle'; out.score = clampN(1 - polyFit(out.poly, np, _rs, m) / (0.12 * size), 0, 1) * 0.6 + 0.4; return out; }
  if (np === 4) { out.kind = 'square'; out.score = clampN(1 - polyFit(out.poly, np, _rs, m) / (0.12 * size), 0, 1) * 0.6 + 0.4; return out; }
  if (cv <= 0.22 && np >= 5) { out.kind = 'circle'; out.score = clampN(1 - cv / 0.25, 0, 1) * 0.7; return out; }
  out.kind = 'loop'; out.score = 0.5;
  return out;
}

/** Turning angle (0 = straight, PI = reversal) at vertex b of a-b-c. */
function turnAngle(P, a, b, c) {
  const ux = P[b * 2] - P[a * 2], uy = P[b * 2 + 1] - P[a * 2 + 1], vx = P[c * 2] - P[b * 2], vy = P[c * 2 + 1] - P[b * 2 + 1];
  const lu = Math.hypot(ux, uy), lv = Math.hypot(vx, vy);
  if (lu < 1e-12 || lv < 1e-12) return 0;
  return Math.acos(clampN((ux * vx + uy * vy) / (lu * lv), -1, 1));
}
/** Mean distance of the path samples to the polygon outline. */
function polyFit(poly, np, P, m) {
  let s = 0;
  for (let i = 0; i < m; i++) {
    let best = Infinity;
    for (let k = 0; k < np; k++) {
      const k2 = (k + 1) % np;
      const d = segDist2(P[i * 2], P[i * 2 + 1], poly[k * 2], poly[k * 2 + 1], poly[k2 * 2], poly[k2 * 2 + 1]);
      if (d < best) best = d;
    }
    s += Math.sqrt(best);
  }
  return s / m;
}

// =====================================================================================================================
// network encoding
// =====================================================================================================================
const _enc = new Float32Array(3 * 256);
/**
 * Quantise 3D points (flat xyz, n points) relative to origin (Vector3 or {x,y,z}) into integer centimetres. More points
 * than maxNums / 3 are resampled evenly along the path (end points kept). Returns out (plain number array).
 */
export function encodePts(pts, n, origin, maxNums = 24, out = []) {
  out.length = 0;
  if (n <= 0) return out;
  const k = Math.max(1, Math.min(n, Math.floor(maxNums / 3)));
  let src = pts;
  if (k < n) {
    // resample in 3D along the path
    let L = 0; for (let i = 1; i < n; i++) L += Math.hypot(pts[i * 3] - pts[i * 3 - 3], pts[i * 3 + 1] - pts[i * 3 - 2], pts[i * 3 + 2] - pts[i * 3 - 1]);
    const step = k > 1 ? L / (k - 1) : 0;
    _enc[0] = pts[0]; _enc[1] = pts[1]; _enc[2] = pts[2];
    let j = 1, acc = 0, i = 1, px = pts[0], py = pts[1], pz = pts[2];
    while (j < k - 1 && i < n) {
      const qx = pts[i * 3], qy = pts[i * 3 + 1], qz = pts[i * 3 + 2], d = Math.hypot(qx - px, qy - py, qz - pz);
      if (acc + d >= step && d > 0) { const t = (step - acc) / d; px += (qx - px) * t; py += (qy - py) * t; pz += (qz - pz) * t; _enc[j * 3] = px; _enc[j * 3 + 1] = py; _enc[j * 3 + 2] = pz; j++; acc = 0; }
      else { acc += d; px = qx; py = qy; pz = qz; i++; }
    }
    for (; j < k; j++) { _enc[j * 3] = pts[(n - 1) * 3]; _enc[j * 3 + 1] = pts[(n - 1) * 3 + 1]; _enc[j * 3 + 2] = pts[(n - 1) * 3 + 2]; }
    src = _enc; n = k;
  }
  const ox = origin.x, oy = origin.y, oz = origin.z;
  for (let i = 0; i < n; i++) {
    out.push(clampN(Math.round((src[i * 3] - ox) * 100), -9999, 9999), clampN(Math.round((src[i * 3 + 1] - oy) * 100), -9999, 9999), clampN(Math.round((src[i * 3 + 2] - oz) * 100), -9999, 9999));
  }
  return out;
}
/** Inverse of encodePts: writes world xyz into out (Float32Array), returns the point count. Robust to junk input. */
export function decodePts(ints, origin, out) {
  if (!Array.isArray(ints)) return 0;
  const n = Math.min(Math.floor(ints.length / 3), Math.floor(out.length / 3));
  let k = 0;
  for (let i = 0; i < n; i++) {
    const x = +ints[i * 3], y = +ints[i * 3 + 1], z = +ints[i * 3 + 2];
    if (!Number.isFinite(x) || !Number.isFinite(y) || !Number.isFinite(z)) continue;
    out[k * 3] = origin.x + x / 100; out[k * 3 + 1] = origin.y + y / 100; out[k * 3 + 2] = origin.z + z / 100; k++;
  }
  return k;
}

// =====================================================================================================================
// game part: traceGesture / projectStroke
// =====================================================================================================================
const _eye = new THREE.Vector3(), _tip = new THREE.Vector3(), _tipOff = new THREE.Vector3();
const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3();
const _hitOpts = { groups: groups(0xffff, GROUP.TERRAIN | GROUP.STATIC | GROUP.DEBRIS) };

/** Fingertip used for drawing: VR = index tip on the aim ray; desktop = the crosshair at TRACE.FLAT_DIST. */
export function traceTip(ctx, out) {
  const h = ctx.hand, rig = ctx.game.rig;
  if (desktop(ctx) && rig) return out.copy(rig.headForward).multiplyScalar(TRACE.FLAT_DIST).add(rig.head);
  out.copy(h.aimPos || h.pos).addScaledVector(h.aimDir, TRACE.TIP_FWD);
  if (h.aimQuat) out.add(_tipOff.set(ctx.side === 'left' ? -TRACE.TIP_SIDE : TRACE.TIP_SIDE, TRACE.TIP_UP, 0).applyQuaternion(h.aimQuat));
  return out;
}
function traceEye(ctx, out) {
  const rig = ctx.game.rig;
  if (ctx.local && rig) return out.copy(rig.head);
  if (ctx.owner?.head?.isVector3) return out.copy(ctx.owner.head);
  out.copy(ctx.hand.pos); out.y += 0.4; return out;
}

/** Per-hand trace state (created on first press). */
class TraceState {
  constructor() {
    this.b = new StrokeBuilder();
    this.drawing = false;
    this.res = {
      kind: null, score: 0, closed: false, gap: 0, area: 0, size: 0, length: 0, centroid2: { x: 0, y: 0 }, corners: 0,
      pts2: new Float32Array(TRACE.RAW_MAX * 2), n2: 0, eye: new THREE.Vector3(), view: new THREE.Vector3(), right: new THREE.Vector3(),
      up: new THREE.Vector3(), world: new Float32Array(3 * 64), nw: 0, normal: new THREE.Vector3(), desktop: false, dist: 0,
      poly: null, np: 0,
    };
    this.cls = strokeResult();
  }
}

/** Build the 2D view-plane coordinates of the builder's raw points into res (pts2 / n2 / basis / dist). */
function flatten(st, res, desk, desktopDist) {
  const b = st.b, n = b.n, r = b.raw;
  // eye = mean head over the stroke
  const en = Math.max(1, b.eyeN);
  res.eye.set(b.eyeSum[0] / en, b.eyeSum[1] / en, b.eyeSum[2] / en);
  // view direction = eye -> centroid of the points
  _a.set(0, 0, 0);
  for (let i = 0; i < n; i++) { _a.x += r[i * 3]; _a.y += r[i * 3 + 1]; _a.z += r[i * 3 + 2]; }
  _a.multiplyScalar(1 / Math.max(1, n));
  res.view.subVectors(_a, res.eye);
  const dist = res.view.length() || 0.5;
  res.view.multiplyScalar(1 / dist);
  res.right.crossVectors(res.view, _c.set(0, 1, 0));
  if (res.right.lengthSq() < 1e-6) res.right.set(1, 0, 0); else res.right.normalize();
  res.up.crossVectors(res.right, res.view).normalize();
  // perspective projection onto the plane at the centroid distance (desktop: scaled to desktopDist metres)
  const D = desk ? desktopDist : dist;
  res.dist = D;
  for (let i = 0; i < n; i++) {
    _b.set(r[i * 3] - res.eye.x, r[i * 3 + 1] - res.eye.y, r[i * 3 + 2] - res.eye.z);
    const z = _b.dot(res.view) || 1e-3;
    res.pts2[i * 2] = (_b.dot(res.right) / z) * D;
    res.pts2[i * 2 + 1] = (_b.dot(res.up) / z) * D;
  }
  res.n2 = n;
}

/**
 * World points of the stroke (see header for modes). res = the StrokeResult of traceGesture. Writes xyz into out,
 * returns the count (<= max, resampled along the 2D path).
 */
export function projectStroke(ctx, res, mode, out, max = 24, range = 25) {
  const g = ctx.game, n = res.n2;
  if (n < 1) return 0;
  const m = Math.min(max, n, Math.floor(out.length / 3));
  const tmp = _proj2;
  const k = m >= 2 ? resample(res.pts2, n, m, tmp) : (tmp[0] = res.pts2[0], tmp[1] = res.pts2[1], 1);
  let last = -1;
  for (let i = 0; i < k; i++) {
    // direction through the 2D point at distance res.dist
    _b.copy(res.view).multiplyScalar(res.dist).addScaledVector(res.right, tmp[i * 2]).addScaledVector(res.up, tmp[i * 2 + 1]);
    const L = _b.length(); _b.multiplyScalar(1 / L);
    let d = -1;
    if (mode === 'plane') d = L;
    else {
      if (mode === 'ground' && _b.y > -0.05) { _b.y = -0.05; _b.normalize(); }
      const h = g.physics?.raycast?.(res.eye, _b, range, _hitOpts);
      if (h) d = h.distance;
      if (d < 0 && mode === 'ground' && g.terrain) {
        // march to the terrain (cheap, 0.5 m steps)
        for (let s = 0.5; s <= range; s += 0.5) { const x = res.eye.x + _b.x * s, z = res.eye.z + _b.z * s, y = res.eye.y + _b.y * s; if (y <= g.terrain.heightAt(x, z)) { d = s; break; } }
      }
    }
    if (d < 0) d = last >= 0 ? last : range * 0.5;
    last = d;
    out[i * 3] = res.eye.x + _b.x * d; out[i * 3 + 1] = res.eye.y + _b.y * d; out[i * 3 + 2] = res.eye.z + _b.z * d;
  }
  return k;
}
const _proj2 = new Float32Array(2 * 64);

/** Hooks for a finger-trace def (see header). */
export function traceGesture(o = {}) {
  const color = o.color || '#9fe8ff', minSize = o.minSize ?? 0.12, desktopDist = o.desktopDist ?? 3;
  const S = (ctx) => ctx.state._trace || (ctx.state._trace = new TraceState());
  const fail = (ctx, why) => { ctx.sound('fizzle', null, { volume: 0.3, pitch: 1.3 }); o.onFail?.(ctx, why); };
  return {
    press(ctx) {
      if (!ctx.local) { o.onAi?.(ctx); return; }                 // AI / remote: no drawing (execute carries the shape)
      const st = S(ctx);
      traceEye(ctx, _eye); traceTip(ctx, _tip);
      st.b.begin(_eye, _tip, desktop(ctx));
      st.drawing = true;
      o.onPress?.(ctx);
    },
    hold(ctx, dt) {
      const st = ctx.state._trace;
      if (!st || !st.drawing) return;
      traceEye(ctx, _eye); traceTip(ctx, _tip);
      const r = st.b.sample(_eye, _tip, dt, true);
      // live line: at most 40 segments (every k-th raw point)
      const n = st.b.n, step = Math.max(1, Math.ceil(n / 40));
      for (let i = step; i < n; i += step) line(ctx, st.b.point(i - step, _a), st.b.point(i, _b), color, 0.012, 0.9);
      if (n > 0) line(ctx, st.b.point(n - 1, _a), st.b.sm, color, 0.012, 0.9);
      ctx.state.charge = Math.min(1, st.b.t / TRACE.STROKE_MAX_T);
      o.onDraw?.(ctx, st.b);
      if (r < 0) this.release(ctx);
    },
    release(ctx) {
      const st = ctx.state._trace;
      if (!st || !st.drawing) return;
      st.drawing = false; ctx.state.charge = 0;
      const res = st.res, b = st.b;
      if (b.n < 3) { fail(ctx, 'short'); return; }
      res.desktop = desktop(ctx);
      flatten(st, res, res.desktop, desktopDist);
      const c = classifyStroke(res.pts2, res.n2, st.cls);
      res.kind = c.kind; res.score = c.score; res.closed = c.closed; res.gap = c.gap; res.area = c.area; res.size = c.size; res.length = c.length;
      res.centroid2.x = c.centroid.x; res.centroid2.y = c.centroid.y; res.corners = c.corners; res.poly = c.poly; res.np = c.np;
      if (c.size < minSize) { fail(ctx, 'small'); return; }
      if (o.closedOnly && !c.closed) { fail(ctx, 'open'); return; }
      if (o.openOnly && c.closed) { fail(ctx, 'closed'); return; }
      res.nw = projectStroke(ctx, res, o.mode || 'plane', res.world, o.maxPts ?? 24, o.range ?? 25);
      // plane normal (VR plane mode: facing the eye)
      res.normal.copy(res.view).negate();
      o.onStroke?.(ctx, res);
    },
    cancel(ctx) { const st = ctx.state._trace; if (st) st.drawing = false; ctx.state.charge = 0; },
    unequip(ctx) { const st = ctx.state._trace; if (st) st.drawing = false; },
  };
}
