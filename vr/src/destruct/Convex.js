// Convex polyhedron toolkit for destructible pieces. Pure math (no scene objects), Node-testable.
//
// A "shape" describes one convex piece in its LOCAL frame, centred on its centre of mass:
//   { pts: Float32Array (n*3 hull vertices), n, tris: Uint8Array (t*3 outward CCW indices), t,
//     volume, cuts: Float32Array (k*4 local planes nx,ny,nz,d that produced fresh cut faces) | null, k,
//     ox, oy, oz (where this shape's local origin sits in the frame it was built from), axes (lazy SAT axes),
//     deco: render-only decoration triangles | null (see setDeco) }
// Planes follow THREE.Plane: signed distance = n·p + d.
//
// Slicing a convex body by a plane: each half-space part = hull(points on that side ∪ the intersections of every
// hull edge that crosses the plane). Hull edges are enough (the cross-section of a convex polytope is the hull of
// its edge crossings), which keeps the candidate point count small. Point count is capped (MAX_POINTS) by merging
// the closest vertices so every piece fits a fixed-size render slot and a cheap physics hull.

export const MAX_POINTS = 24;
export const MAX_TRIS = 2 * MAX_POINTS - 4;       // closed triangulated convex polyhedron: F = 2V - 4
export const DECO_TRIS = 28;                      // render-only decoration triangles that fit on top of a full hull
export const SLOT_TRIS = MAX_TRIS + DECO_TRIS;    // triangles per render slot (hull faces + decoration)
export const MAX_VERTS = SLOT_TRIS * 3;           // non-indexed render vertices per slot
export const DECO_NORMAL = 2;                     // decoration vertices carry normals of this length (shader flag: not a cut face)
export const MIN_VOLUME = 0.0015;                 // m^3: smaller parts become particle bursts
export const MIN_THICKNESS = 0.02;                // m: thinner slices become particle bursts
export const ON_PLANE = 3e-3;                     // m: vertex-on-cut-plane tolerance (cut face detection)
const MAX_CUTS = 6;
const DEDUPE = 1e-3;                               // m: points closer than this are merged (robustness)

// ------------------------------------------------------------------ incremental hull (scratch storage)
const HMAX = 256;                                  // max input points per hull call
const FMAX = 4096;                                 // face records per call (dead ones included)
const _P = new Float64Array(HMAX * 3);
const _fa = new Int32Array(FMAX), _fb = new Int32Array(FMAX), _fc = new Int32Array(FMAX);
const _fn = new Float64Array(FMAX * 4);
const _alive = new Uint8Array(FMAX), _vis = new Int32Array(FMAX);
const _edgeFace = new Int32Array(HMAX * HMAX).fill(-1);
const _visList = new Int32Array(FMAX);
const _hor = new Int32Array(FMAX * 2);
const _remap = new Int32Array(HMAX);
const _order = new Int32Array(HMAX), _okey = new Float64Array(HMAX);
let _fcount = 0, _visStamp = 1;

function _setFace(f, a, b, c) {
  const P = _P;
  const ax = P[a * 3], ay = P[a * 3 + 1], az = P[a * 3 + 2];
  const ux = P[b * 3] - ax, uy = P[b * 3 + 1] - ay, uz = P[b * 3 + 2] - az;
  const vx = P[c * 3] - ax, vy = P[c * 3 + 1] - ay, vz = P[c * 3 + 2] - az;
  let nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
  const l = Math.sqrt(nx * nx + ny * ny + nz * nz) || 1e-30;
  nx /= l; ny /= l; nz /= l;
  _fa[f] = a; _fb[f] = b; _fc[f] = c;
  _fn[f * 4] = nx; _fn[f * 4 + 1] = ny; _fn[f * 4 + 2] = nz; _fn[f * 4 + 3] = -(nx * ax + ny * ay + nz * az);
  _alive[f] = 1;
  _edgeFace[a * HMAX + b] = f; _edgeFace[b * HMAX + c] = f; _edgeFace[c * HMAX + a] = f;
}

function _killFace(f) {
  _alive[f] = 0;
  const a = _fa[f], b = _fb[f], c = _fc[f];
  if (_edgeFace[a * HMAX + b] === f) _edgeFace[a * HMAX + b] = -1;
  if (_edgeFace[b * HMAX + c] === f) _edgeFace[b * HMAX + c] = -1;
  if (_edgeFace[c * HMAX + a] === f) _edgeFace[c * HMAX + a] = -1;
}

const _dist = (f, i) => _fn[f * 4] * _P[i * 3] + _fn[f * 4 + 1] * _P[i * 3 + 1] + _fn[f * 4 + 2] * _P[i * 3 + 2] + _fn[f * 4 + 3];

function _clearEdges() {
  for (let f = 0; f < _fcount; f++) {
    const a = _fa[f], b = _fb[f], c = _fc[f];
    _edgeFace[a * HMAX + b] = -1; _edgeFace[b * HMAX + c] = -1; _edgeFace[c * HMAX + a] = -1;
  }
}

/** Core incremental hull over _P[0..n). Returns true on a valid closed hull (faces left in the _f* arrays). */
function _hullCore(n, eps) {
  _fcount = 0;
  const P = _P;
  // ---- initial simplex: the most distant pair among the axis extremes
  let best = -1, i0 = 0, i1 = 0;
  const ext = [0, 0, 0, 0, 0, 0];
  for (let i = 1; i < n; i++) {
    for (let k = 0; k < 3; k++) {
      if (P[i * 3 + k] < P[ext[k * 2] * 3 + k]) ext[k * 2] = i;
      if (P[i * 3 + k] > P[ext[k * 2 + 1] * 3 + k]) ext[k * 2 + 1] = i;
    }
  }
  for (let a = 0; a < 6; a++) for (let b = a + 1; b < 6; b++) {
    const p = ext[a], q = ext[b];
    const dx = P[p * 3] - P[q * 3], dy = P[p * 3 + 1] - P[q * 3 + 1], dz = P[p * 3 + 2] - P[q * 3 + 2];
    const d = dx * dx + dy * dy + dz * dz;
    if (d > best) { best = d; i0 = p; i1 = q; }
  }
  if (best < eps * eps * 100) return false;
  // farthest from the line i0-i1
  const lx = P[i1 * 3] - P[i0 * 3], ly = P[i1 * 3 + 1] - P[i0 * 3 + 1], lz = P[i1 * 3 + 2] - P[i0 * 3 + 2];
  const ll = Math.sqrt(lx * lx + ly * ly + lz * lz);
  let i2 = -1; best = 0;
  for (let i = 0; i < n; i++) {
    const px = P[i * 3] - P[i0 * 3], py = P[i * 3 + 1] - P[i0 * 3 + 1], pz = P[i * 3 + 2] - P[i0 * 3 + 2];
    const cx = py * lz - pz * ly, cy = pz * lx - px * lz, cz = px * ly - py * lx;
    const d = Math.sqrt(cx * cx + cy * cy + cz * cz) / ll;
    if (d > best) { best = d; i2 = i; }
  }
  if (i2 < 0 || best < eps * 10) return false;
  // farthest from the plane i0 i1 i2
  _setFace(0, i0, i1, i2); _killFace(0);
  let i3 = -1; best = 0;
  for (let i = 0; i < n; i++) { const d = Math.abs(_dist(0, i)); if (d > best) { best = d; i3 = i; } }
  if (i3 < 0 || best < eps * 10) return false;
  // four faces, each oriented so the opposite vertex lies behind it
  const quad = [i0, i1, i2, i3];
  const combos = [[0, 1, 2, 3], [0, 3, 1, 2], [1, 3, 2, 0], [2, 3, 0, 1]];
  for (let k = 0; k < 4; k++) {
    const a = quad[combos[k][0]], b = quad[combos[k][1]], c = quad[combos[k][2]], o = quad[combos[k][3]];
    // orientation by signed volume (no edge-map writes for the rejected winding)
    const ax = P[a * 3], ay = P[a * 3 + 1], az = P[a * 3 + 2];
    const ux = P[b * 3] - ax, uy = P[b * 3 + 1] - ay, uz = P[b * 3 + 2] - az;
    const vx = P[c * 3] - ax, vy = P[c * 3 + 1] - ay, vz = P[c * 3 + 2] - az;
    const wx = P[o * 3] - ax, wy = P[o * 3 + 1] - ay, wz = P[o * 3 + 2] - az;
    const vol = wx * (uy * vz - uz * vy) + wy * (uz * vx - ux * vz) + wz * (ux * vy - uy * vx);
    if (vol > 0) _setFace(_fcount, a, c, b); else _setFace(_fcount, a, b, c);
    _fcount++;
  }
  // ---- add the remaining points, farthest from the simplex centre first (fewer, more stable faces)
  const cx = (P[i0 * 3] + P[i1 * 3] + P[i2 * 3] + P[i3 * 3]) / 4;
  const cy = (P[i0 * 3 + 1] + P[i1 * 3 + 1] + P[i2 * 3 + 1] + P[i3 * 3 + 1]) / 4;
  const cz = (P[i0 * 3 + 2] + P[i1 * 3 + 2] + P[i2 * 3 + 2] + P[i3 * 3 + 2]) / 4;
  let no = 0;
  for (let p = 0; p < n; p++) {
    if (p === i0 || p === i1 || p === i2 || p === i3) continue;
    _order[no] = p;
    _okey[p] = (P[p * 3] - cx) ** 2 + (P[p * 3 + 1] - cy) ** 2 + (P[p * 3 + 2] - cz) ** 2;
    no++;
  }
  // insertion sort by descending distance (n <= 256, usually < 50)
  for (let a = 1; a < no; a++) {
    const v = _order[a], kv = _okey[v];
    let b = a - 1;
    while (b >= 0 && _okey[_order[b]] < kv) { _order[b + 1] = _order[b]; b--; }
    _order[b + 1] = v;
  }
  for (let q = 0; q < no; q++) {
    const p = _order[q];
    // the face p is most outside of seeds a connected flood fill over visible neighbours
    let seed = -1, sd = eps;
    for (let f = 0; f < _fcount; f++) {
      if (!_alive[f]) continue;
      const d = _dist(f, p);
      if (d > sd) { sd = d; seed = f; }
    }
    if (seed < 0) continue;                                     // inside (or on) the current hull
    const stamp = ++_visStamp;
    let nv = 0;
    _vis[seed] = stamp; _visList[nv++] = seed;
    for (let k = 0; k < nv; k++) {
      const f = _visList[k];
      const e0 = _fa[f], e1 = _fb[f], e2 = _fc[f];
      for (let s = 0; s < 3; s++) {
        const a = s === 0 ? e0 : s === 1 ? e1 : e2, b = s === 0 ? e1 : s === 1 ? e2 : e0;
        const g = _edgeFace[b * HMAX + a];
        // near-coplanar neighbours (dist > -eps) are absorbed too: no reflex / sliver faces at the horizon
        if (g >= 0 && _vis[g] !== stamp && _dist(g, p) > -eps) { _vis[g] = stamp; _visList[nv++] = g; }
      }
    }
    // horizon = directed edges of visible faces whose twin face is not visible
    let nh = 0;
    for (let k = 0; k < nv; k++) {
      const f = _visList[k];
      const e0 = _fa[f], e1 = _fb[f], e2 = _fc[f];
      for (let s = 0; s < 3; s++) {
        const a = s === 0 ? e0 : s === 1 ? e1 : e2, b = s === 0 ? e1 : s === 1 ? e2 : e0;
        const g = _edgeFace[b * HMAX + a];
        if (g < 0 || _vis[g] !== stamp) { if (nh >= FMAX) return false; _hor[nh * 2] = a; _hor[nh * 2 + 1] = b; nh++; }
      }
    }
    for (let k = 0; k < nv; k++) _killFace(_visList[k]);
    if (_fcount + nh >= FMAX) return false;
    for (let k = 0; k < nh; k++) { _setFace(_fcount, _hor[k * 2], _hor[k * 2 + 1], p); _fcount++; }
  }
  // ---- validate: closed 2-manifold (every directed edge has its twin) and Euler F = 2V - 4
  let F = 0, V = 0;
  _remap.fill(-1, 0, n);
  for (let f = 0; f < _fcount; f++) {
    if (!_alive[f]) continue;
    F++;
    const a = _fa[f], b = _fb[f], c = _fc[f];
    if (_edgeFace[b * HMAX + a] < 0 || _edgeFace[c * HMAX + b] < 0 || _edgeFace[a * HMAX + c] < 0) return false;
    if (_remap[a] < 0) _remap[a] = V++;
    if (_remap[b] < 0) _remap[b] = V++;
    if (_remap[c] < 0) _remap[c] = V++;
  }
  if (F < 4 || F !== 2 * V - 4) return false;
  // geometric check: every hull vertex behind every face (catches folded faces from near-coplanar input)
  const tol = Math.max(eps * 50, 1e-6);
  for (let f = 0; f < _fcount; f++) {
    if (!_alive[f]) continue;
    for (let i = 0; i < n; i++) if (_remap[i] >= 0 && _dist(f, i) > tol) return false;
  }
  return true;
}

/**
 * Convex hull of n points (xyz in src, Float32Array/Float64Array/Array). Points closer than 1 mm are merged.
 * Returns { pts: Float32Array, n, tris: Uint8Array, t } (outward CCW triangles) or null if degenerate.
 */
export function hull(src, count = (src.length / 3) | 0) {
  let n = 0;
  // dedupe into _P
  let minx = Infinity, maxx = -Infinity, miny = Infinity, maxy = -Infinity, minz = Infinity, maxz = -Infinity;
  for (let i = 0; i < count; i++) {
    const x = src[i * 3], y = src[i * 3 + 1], z = src[i * 3 + 2];
    if (!(Number.isFinite(x) && Number.isFinite(y) && Number.isFinite(z))) continue;
    let dup = false;
    for (let j = 0; j < n; j++) {
      const dx = _P[j * 3] - x, dy = _P[j * 3 + 1] - y, dz = _P[j * 3 + 2] - z;
      if (dx * dx + dy * dy + dz * dz < DEDUPE * DEDUPE) { dup = true; break; }
    }
    if (dup) continue;
    if (n >= HMAX) break;
    _P[n * 3] = x; _P[n * 3 + 1] = y; _P[n * 3 + 2] = z; n++;
    if (x < minx) minx = x; if (x > maxx) maxx = x;
    if (y < miny) miny = y; if (y > maxy) maxy = y;
    if (z < minz) minz = z; if (z > maxz) maxz = z;
  }
  if (n < 4) return null;
  const extent = Math.max(maxx - minx, maxy - miny, maxz - minz);
  let eps = 2e-5 * (1 + extent);                      // ~20 µm per metre: float noise never creates sliver faces
  let ok = false;
  for (let attempt = 0; attempt < 3 && !ok; attempt++) {
    ok = _hullCore(n, eps);
    if (!ok) { _clearEdges(); eps *= 8; }
  }
  if (!ok) { _clearEdges(); return null; }
  // compact output (remap filled by validation)
  let V = 0;
  for (let i = 0; i < n; i++) if (_remap[i] >= 0) V = Math.max(V, _remap[i] + 1);
  const pts = new Float32Array(V * 3);
  for (let i = 0; i < n; i++) {
    const r = _remap[i];
    if (r >= 0) { pts[r * 3] = _P[i * 3]; pts[r * 3 + 1] = _P[i * 3 + 1]; pts[r * 3 + 2] = _P[i * 3 + 2]; }
  }
  let T = 0;
  for (let f = 0; f < _fcount; f++) if (_alive[f]) T++;
  const tris = V <= 255 ? new Uint8Array(T * 3) : new Uint16Array(T * 3);
  let k = 0;
  for (let f = 0; f < _fcount; f++) {
    if (!_alive[f]) continue;
    tris[k++] = _remap[_fa[f]]; tris[k++] = _remap[_fb[f]]; tris[k++] = _remap[_fc[f]];
  }
  _clearEdges();
  return { pts, n: V, tris, t: T };
}

// ------------------------------------------------------------------ measures
/** Volume (m^3) and centroid (written into out[0..2]) of a closed outward-oriented triangle mesh. */
export function volumeCentroid(pts, n, tris, t, out) {
  let rx = 0, ry = 0, rz = 0;
  for (let i = 0; i < n; i++) { rx += pts[i * 3]; ry += pts[i * 3 + 1]; rz += pts[i * 3 + 2]; }
  rx /= n; ry /= n; rz /= n;
  let vol = 0, cx = 0, cy = 0, cz = 0;
  for (let f = 0; f < t; f++) {
    const a = tris[f * 3] * 3, b = tris[f * 3 + 1] * 3, c = tris[f * 3 + 2] * 3;
    const ax = pts[a] - rx, ay = pts[a + 1] - ry, az = pts[a + 2] - rz;
    const bx = pts[b] - rx, by = pts[b + 1] - ry, bz = pts[b + 2] - rz;
    const qx = pts[c] - rx, qy = pts[c + 1] - ry, qz = pts[c + 2] - rz;
    const v = (ax * (by * qz - bz * qy) + ay * (bz * qx - bx * qz) + az * (bx * qy - by * qx)) / 6;
    vol += v;
    cx += v * (ax + bx + qx) / 4; cy += v * (ay + by + qy) / 4; cz += v * (az + bz + qz) / 4;
  }
  if (out) {
    if (Math.abs(vol) > 1e-12) { out[0] = rx + cx / vol; out[1] = ry + cy / vol; out[2] = rz + cz / vol; }
    else { out[0] = rx; out[1] = ry; out[2] = rz; }
  }
  return vol;
}

/** Unique face-normal axes of a shape (|dot| > 0.9995 merged): Float32Array (m*3), cached on the shape. */
export function shapeAxes(shape) {
  if (shape.axes) return shape.axes;
  const { pts, tris, t } = shape;
  const tmp = [];
  for (let f = 0; f < t; f++) {
    const a = tris[f * 3] * 3, b = tris[f * 3 + 1] * 3, c = tris[f * 3 + 2] * 3;
    const ux = pts[b] - pts[a], uy = pts[b + 1] - pts[a + 1], uz = pts[b + 2] - pts[a + 2];
    const vx = pts[c] - pts[a], vy = pts[c + 1] - pts[a + 1], vz = pts[c + 2] - pts[a + 2];
    let nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
    const l = Math.sqrt(nx * nx + ny * ny + nz * nz);
    if (l < 2e-6) continue;                         // sliver triangle: its normal is numerically meaningless
    nx /= l; ny /= l; nz /= l;
    let dup = false;
    for (let j = 0; j < tmp.length; j += 3) if (Math.abs(tmp[j] * nx + tmp[j + 1] * ny + tmp[j + 2] * nz) > 0.9995) { dup = true; break; }
    if (!dup) tmp.push(nx, ny, nz);
  }
  shape.axes = new Float32Array(tmp);
  return shape.axes;
}

/** Minimum width of the shape over its face-normal directions (m). */
export function minWidth(shape) {
  const ax = shapeAxes(shape), { pts, n } = shape;
  let w = Infinity;
  for (let j = 0; j < ax.length; j += 3) {
    let lo = Infinity, hi = -Infinity;
    for (let i = 0; i < n; i++) {
      const d = ax[j] * pts[i * 3] + ax[j + 1] * pts[i * 3 + 1] + ax[j + 2] * pts[i * 3 + 2];
      if (d < lo) lo = d; if (d > hi) hi = d;
    }
    if (hi - lo < w) w = hi - lo;
  }
  return w;
}

/** Bounding radius around the local origin. */
export function boundingRadius(pts, n) {
  let r = 0;
  for (let i = 0; i < n; i++) r = Math.max(r, pts[i * 3] ** 2 + pts[i * 3 + 1] ** 2 + pts[i * 3 + 2] ** 2);
  return Math.sqrt(r);
}

// ------------------------------------------------------------------ shape construction
const _c3 = [0, 0, 0];

/** Merge the closest vertices until at most `max` remain. Points lying on the newest cut plane keep their place. */
function capPoints(pts, n, max, cuts, k) {
  let P = Array.from(pts.subarray(0, n * 3));
  const onPlane = (i) => {
    if (!k) return false;
    const j = (k - 1) * 4;
    return Math.abs(cuts[j] * P[i * 3] + cuts[j + 1] * P[i * 3 + 1] + cuts[j + 2] * P[i * 3 + 2] + cuts[j + 3]) < ON_PLANE;
  };
  let cnt = n;
  while (cnt > max) {
    // greedy: merge disjoint closest pairs, as many as needed this round
    const pairs = [];
    for (let i = 0; i < cnt; i++) for (let j = i + 1; j < cnt; j++) {
      const dx = P[i * 3] - P[j * 3], dy = P[i * 3 + 1] - P[j * 3 + 1], dz = P[i * 3 + 2] - P[j * 3 + 2];
      pairs.push(dx * dx + dy * dy + dz * dz, i, j);
    }
    const order = [];
    for (let q = 0; q < pairs.length; q += 3) order.push(q);
    order.sort((a, b) => pairs[a] - pairs[b]);
    const used = new Uint8Array(cnt), dead = new Uint8Array(cnt);
    let need = cnt - max;
    for (const q of order) {
      if (need <= 0) break;
      const i = pairs[q + 1], j = pairs[q + 2];
      if (used[i] || used[j]) continue;
      used[i] = used[j] = 1;
      const pi = onPlane(i), pj = onPlane(j);
      if (pj && !pi) { P[i * 3] = P[j * 3]; P[i * 3 + 1] = P[j * 3 + 1]; P[i * 3 + 2] = P[j * 3 + 2]; }
      else if (!(pi && !pj)) {
        P[i * 3] = (P[i * 3] + P[j * 3]) / 2; P[i * 3 + 1] = (P[i * 3 + 1] + P[j * 3 + 1]) / 2; P[i * 3 + 2] = (P[i * 3 + 2] + P[j * 3 + 2]) / 2;
      }
      dead[j] = 1; need--;
    }
    const Q = [];
    for (let i = 0; i < cnt; i++) if (!dead[i]) Q.push(P[i * 3], P[i * 3 + 1], P[i * 3 + 2]);
    const h = hull(Q, Q.length / 3);
    if (!h) return null;
    P = Array.from(h.pts); cnt = h.n;
    if (cnt <= max) return h;
  }
  return hull(P, cnt);
}

/**
 * Build a shape from raw points (any frame). cuts: planes (k*4) in the same frame (inherited + new).
 * opts: { minVolume = 1e-6, minThickness = 0 }. Returns the shape (recentred on its centroid; ox/oy/oz = the
 * centroid in the input frame; cut planes moved into the new frame and pruned) or null (degenerate / too small).
 */
export function makeShape(src, count, cuts = null, k = 0, opts = {}) {
  let h = hull(src, count);
  if (!h) return null;
  if (h.n > MAX_POINTS) { h = capPoints(h.pts, h.n, MAX_POINTS, cuts, k); if (!h) return null; }
  const vol = volumeCentroid(h.pts, h.n, h.tris, h.t, _c3);
  if (!(vol > (opts.minVolume ?? 1e-6))) return null;
  const cx = _c3[0], cy = _c3[1], cz = _c3[2];
  const pts = h.pts;
  for (let i = 0; i < h.n; i++) { pts[i * 3] -= cx; pts[i * 3 + 1] -= cy; pts[i * 3 + 2] -= cz; }
  // move cut planes into the recentred frame and keep only those that still carry a face (>= 3 vertices on them)
  let outCuts = null, ok = 0;
  if (cuts && k > 0) {
    const tmp = [];
    for (let j = Math.max(0, k - MAX_CUTS * 2); j < k; j++) {
      const nx = cuts[j * 4], ny = cuts[j * 4 + 1], nz = cuts[j * 4 + 2];
      const d = cuts[j * 4 + 3] + nx * cx + ny * cy + nz * cz;
      let on = 0;
      for (let i = 0; i < h.n && on < 3; i++) if (Math.abs(nx * pts[i * 3] + ny * pts[i * 3 + 1] + nz * pts[i * 3 + 2] + d) < ON_PLANE) on++;
      if (on >= 3) tmp.push(nx, ny, nz, d);
    }
    ok = tmp.length / 4;
    if (ok > MAX_CUTS) { tmp.splice(0, (ok - MAX_CUTS) * 4); ok = MAX_CUTS; }
    if (ok) outCuts = new Float32Array(tmp);
  }
  const shape = { pts, n: h.n, tris: h.tris, t: h.t, volume: vol, cuts: outCuts, k: ok, ox: cx, oy: cy, oz: cz, axes: null, radius: 0, deco: null };
  shape.radius = boundingRadius(pts, h.n);
  if (opts.minThickness && minWidth(shape) < opts.minThickness) return null;
  return shape;
}

/** Box shape (full extents sx, sy, sz) centred on the origin. */
export function boxShape(sx, sy, sz) {
  const x = sx / 2, y = sy / 2, z = sz / 2;
  const p = [-x, -y, -z, x, -y, -z, x, y, -z, -x, y, -z, -x, -y, z, x, -y, z, x, y, z, -x, y, z];
  return makeShape(p, 8);
}

// ------------------------------------------------------------------ slicing
const SMAX = 128;
const _sd = new Float64Array(MAX_POINTS * 4);
const _A = new Float64Array(SMAX * 3), _B = new Float64Array(SMAX * 3);
const _cutBuf = new Float32Array((MAX_CUTS * 2 + 2) * 4);

/**
 * Slice a shape by the local plane n·p + d = 0.
 * Returns { cut: bool, pos: shape|null (n·p+d >= 0 side), neg: shape|null, posThin: bool, negThin: bool }.
 * cut = false when the plane misses the body. A side that is too thin / too small comes back null with
 * posThin/negThin = true (callers turn it into a particle burst or skip the cut).
 * opts: { minVolume = MIN_VOLUME, minThickness = MIN_THICKNESS }
 */
export function sliceShape(shape, nx, ny, nz, d, opts = {}) {
  const res = { cut: false, pos: null, neg: null, posThin: false, negThin: false };
  const { pts, n, tris, t } = shape;
  const l = Math.hypot(nx, ny, nz) || 1; nx /= l; ny /= l; nz /= l; d /= l;
  const eps = 1e-6;
  let maxD = -Infinity, minD = Infinity;
  for (let i = 0; i < n; i++) {
    const s = nx * pts[i * 3] + ny * pts[i * 3 + 1] + nz * pts[i * 3 + 2] + d;
    _sd[i] = s;
    if (s > maxD) maxD = s; if (s < minD) minD = s;
  }
  if (maxD <= eps || minD >= -eps) return res;
  res.cut = true;
  let na = 0, nb = 0;
  for (let i = 0; i < n; i++) {
    const s = _sd[i];
    if (s >= -eps) { _A[na * 3] = pts[i * 3]; _A[na * 3 + 1] = pts[i * 3 + 1]; _A[na * 3 + 2] = pts[i * 3 + 2]; na++; }
    if (s <= eps) { _B[nb * 3] = pts[i * 3]; _B[nb * 3 + 1] = pts[i * 3 + 1]; _B[nb * 3 + 2] = pts[i * 3 + 2]; nb++; }
  }
  // crossing hull edges (each undirected edge appears twice; handle it once with a < b)
  for (let f = 0; f < t; f++) {
    for (let s = 0; s < 3; s++) {
      const a = tris[f * 3 + s], b = tris[f * 3 + (s + 1) % 3];
      if (a > b) continue;
      const sa = _sd[a], sb = _sd[b];
      if ((sa > eps && sb < -eps) || (sa < -eps && sb > eps)) {
        const u = sa / (sa - sb);
        const x = pts[a * 3] + (pts[b * 3] - pts[a * 3]) * u;
        const y = pts[a * 3 + 1] + (pts[b * 3 + 1] - pts[a * 3 + 1]) * u;
        const z = pts[a * 3 + 2] + (pts[b * 3 + 2] - pts[a * 3 + 2]) * u;
        if (na < SMAX) { _A[na * 3] = x; _A[na * 3 + 1] = y; _A[na * 3 + 2] = z; na++; }
        if (nb < SMAX) { _B[nb * 3] = x; _B[nb * 3 + 1] = y; _B[nb * 3 + 2] = z; nb++; }
      }
    }
  }
  // inherited cut planes + this plane
  let k = 0;
  if (shape.cuts) for (let j = 0; j < shape.k && k < MAX_CUTS * 2; j++, k++) for (let c = 0; c < 4; c++) _cutBuf[k * 4 + c] = shape.cuts[j * 4 + c];
  _cutBuf[k * 4] = nx; _cutBuf[k * 4 + 1] = ny; _cutBuf[k * 4 + 2] = nz; _cutBuf[k * 4 + 3] = d; k++;
  const minVolume = opts.minVolume ?? MIN_VOLUME, minThickness = opts.minThickness ?? MIN_THICKNESS;
  const o = { minVolume, minThickness };
  if (maxD >= minThickness) res.pos = makeShape(_A, na, _cutBuf, k, o);
  if (-minD >= minThickness) res.neg = makeShape(_B, nb, _cutBuf, k, o);
  res.posThin = !res.pos; res.negThin = !res.neg;
  if (shape.deco) splitDeco(shape.deco, res.pos, res.neg, nx, ny, nz, d);
  return res;
}

/** Random unit vector [x,y,z] from rng() in [0,1). */
function randDir(rng, out) {
  const z = rng() * 2 - 1, a = rng() * Math.PI * 2, r = Math.sqrt(1 - z * z);
  out[0] = r * Math.cos(a); out[1] = z; out[2] = r * Math.sin(a);
  return out;
}

/**
 * Shatter a shape into up to `count` convex fragments by repeated random plane cuts through jittered centres.
 * center: [x,y,z] impact point in the shape's local frame (or null). Returns an array of shapes whose
 * ox/oy/oz are expressed in the ORIGINAL shape's local frame. Always returns at least [shape] (copy-free).
 * opts: { minVolume, minThickness, jitter = 0.35 }
 */
export function shatterShape(shape, center, count, rng = Math.random, opts = {}) {
  const frags = [{ s: shape, ox: 0, oy: 0, oz: 0 }];
  const dir = [0, 0, 0];
  const jitter = opts.jitter ?? 0.35;
  for (let i = 1; i < count; i++) {
    let bi = 0;
    for (let j = 1; j < frags.length; j++) if (frags[j].s.volume > frags[bi].s.volume) bi = j;
    const f = frags[bi];
    const r = f.s.radius;
    let done = false;
    for (let attempt = 0; attempt < 4 && !done; attempt++) {
      randDir(rng, dir);
      let px = 0, py = 0, pz = 0;
      if (center && i === 1 && attempt < 2) { px = center[0] - f.ox; py = center[1] - f.oy; pz = center[2] - f.oz; }
      px += (rng() - 0.5) * r * jitter; py += (rng() - 0.5) * r * jitter; pz += (rng() - 0.5) * r * jitter;
      // keep the plane inside the fragment: clamp the point toward the centroid
      const pl = Math.hypot(px, py, pz);
      if (pl > r * 0.5) { px *= r * 0.5 / pl; py *= r * 0.5 / pl; pz *= r * 0.5 / pl; }
      const d = -(dir[0] * px + dir[1] * py + dir[2] * pz);
      const res = sliceShape(f.s, dir[0], dir[1], dir[2], d, opts);
      if (res.pos && res.neg) {
        frags.splice(bi, 1,
          { s: res.pos, ox: f.ox + res.pos.ox, oy: f.oy + res.pos.oy, oz: f.oz + res.pos.oz },
          { s: res.neg, ox: f.ox + res.neg.ox, oy: f.oy + res.neg.oy, oz: f.oz + res.neg.oz });
        done = true;
      }
    }
  }
  return frags.map((f) => { if (f.s !== shape) { f.s.ox = f.ox; f.s.oy = f.oy; f.s.oz = f.oz; } return f.s; });
}

// ------------------------------------------------------------------ render-only decoration
// A hull piece may carry extra render triangles that are not part of its collision hull: leaf tufts that break up a
// crown's outline, limbs forking from a trunk, root flares, the scallops of an awning. They live in the shape's
// local frame, move / burn / freeze with the piece (same instance), cost no body and no draw call - only vertices
// of the piece's render slot. Triangles are organised in GROUPS (one tuft, one limb): a group has an ANCHOR point on
// the hull; when the shape is cut the group goes to the half that still holds its anchor, clipped at the cut plane
// (a root flare that reached up the bole ends at the stump's cut face, a tuft is cut flush with the crown), and is
// dropped when that part of the hull is gone. A half keeps only the groups that fit its render slot WHOLE next to
// its own (now drawn) hull faces: a slot never shows a group cut off mid-way.
//   deco: { p: Float32Array (m*9 positions), c: Float32Array (m*9 vertex colour factors) | null, m,
//           ge: Uint16Array (group end triangle index, exclusive), ga: Float32Array (group anchors xyz), ng,
//           hide: bool - the decoration covers every hull face (the hull's own faces are not drawn while uncut),
//           round: 0..1 + rc: [x, y, z] - blend the flat triangle normals toward the direction from rc (soft, rounded
//           shading of a leaf mass instead of hard facets) }
const DECO_TOL = 0.06;                             // m: an anchor this far outside a half still belongs to it

/**
 * Attach decoration to a shape. spec: { p (flat xyz, 9 per triangle, CCW = outward), c? (flat rgb per vertex),
 * ge? (group end indices; default: one group), ga? (anchors xyz per group; default: the group's centroid), hide?,
 * round? (0..1) + rc? ([x, y, z] centre of the rounded shading), local? }
 * given in the frame the shape was BUILT from (the same frame as makeShape's points), or - with local: true - in the
 * shape's own centred frame (decoration derived from shape.pts / shape.tris). Returns the shape.
 */
export function setDeco(shape, spec) {
  if (!shape || !spec || !spec.p || spec.p.length < 9) return shape;
  const m = (spec.p.length / 9) | 0;
  const p = new Float32Array(m * 9);
  const ox = spec.local ? 0 : shape.ox, oy = spec.local ? 0 : shape.oy, oz = spec.local ? 0 : shape.oz;
  for (let i = 0; i < m * 3; i++) { p[i * 3] = spec.p[i * 3] - ox; p[i * 3 + 1] = spec.p[i * 3 + 1] - oy; p[i * 3 + 2] = spec.p[i * 3 + 2] - oz; }
  let c = null;
  if (spec.c && spec.c.length >= m * 9) { c = new Float32Array(m * 9); for (let i = 0; i < m * 9; i++) c[i] = spec.c[i]; }
  const ng = spec.ge && spec.ge.length ? spec.ge.length : 1;
  const ge = new Uint16Array(ng), ga = new Float32Array(ng * 3);
  for (let g = 0, t0 = 0; g < ng; g++) {
    const t1 = Math.min(m, spec.ge && spec.ge.length ? spec.ge[g] : m);
    ge[g] = t1;
    if (spec.ga && spec.ga.length >= (g + 1) * 3) {
      ga[g * 3] = spec.ga[g * 3] - ox; ga[g * 3 + 1] = spec.ga[g * 3 + 1] - oy; ga[g * 3 + 2] = spec.ga[g * 3 + 2] - oz;
    } else {
      let x = 0, y = 0, z = 0;
      for (let i = t0 * 3; i < t1 * 3; i++) { x += p[i * 3]; y += p[i * 3 + 1]; z += p[i * 3 + 2]; }
      const k = Math.max(1, (t1 - t0) * 3);
      ga[g * 3] = x / k; ga[g * 3 + 1] = y / k; ga[g * 3 + 2] = z / k;
    }
    t0 = t1;
  }
  const round = spec.round > 0 && spec.rc ? Math.min(1, spec.round) : 0;
  shape.deco = { p, c, m, ge, ga, ng, hide: !!spec.hide, round, rc: round ? [spec.rc[0] - ox, spec.rc[1] - oy, spec.rc[2] - oz] : null };
  return shape;
}

/**
 * Decoration spec (for setDeco) of a shape's decoration `deco` scaled by k about the shape's own origin: the
 * decoration of a shape re-made from that shape's points * k (a rescaled piece keeps its tufts, limbs, pebbles).
 */
export function scaledDeco(deco, k = 1) {
  const p = new Float32Array(deco.m * 9), ga = new Float32Array(deco.ng * 3);
  for (let i = 0; i < p.length; i++) p[i] = deco.p[i] * k;
  for (let i = 0; i < ga.length; i++) ga[i] = deco.ga[i] * k;
  return { p, c: deco.c, ge: deco.ge, ga, hide: deco.hide, round: deco.round, rc: deco.rc ? [deco.rc[0] * k, deco.rc[1] * k, deco.rc[2] * k] : null };
}

/** How far point (x, y, z) lies outside a shape (<= 0: inside). */
function outside(shape, x, y, z) {
  const { pts, tris, t } = shape;
  let far = -Infinity;
  for (let f = 0; f < t; f++) {
    const a = tris[f * 3] * 3, b = tris[f * 3 + 1] * 3, c = tris[f * 3 + 2] * 3;
    const ux = pts[b] - pts[a], uy = pts[b + 1] - pts[a + 1], uz = pts[b + 2] - pts[a + 2];
    const wx = pts[c] - pts[a], wy = pts[c + 1] - pts[a + 1], wz = pts[c + 2] - pts[a + 2];
    const nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
    const l = Math.sqrt(nx * nx + ny * ny + nz * nz);
    if (l < 1e-12) continue;
    const d = (nx * (x - pts[a]) + ny * (y - pts[a + 1]) + nz * (z - pts[a + 2])) / l;
    if (d > far) far = d;
  }
  return far;
}

// clipping scratch: polygon of a triangle clipped by a plane (<= 4 vertices: xyz + colour factor rgb)
const _cp = new Float64Array(4 * 6);

/**
 * Clip decoration triangle i (parent frame) to the side sg * (n·p + d) >= 0; append the 0..2 resulting triangles to
 * p / c at triangle index w, shifted into the half's frame by -o. Returns the number of triangles written (with
 * p = null: only counts them).
 */
function clipTri(deco, i, nx, ny, nz, d, sg, p, c, w, ox, oy, oz) {
  const P = deco.p, C = deco.c, a = i * 9;
  let nv = 0;
  for (let s = 0; s < 3; s++) {
    const q = a + s * 3, r = a + ((s + 1) % 3) * 3;
    const sq = sg * (nx * P[q] + ny * P[q + 1] + nz * P[q + 2] + d), sr = sg * (nx * P[r] + ny * P[r + 1] + nz * P[r + 2] + d);
    if (sq >= 0) {
      if (p) { const o = nv * 6; _cp[o] = P[q]; _cp[o + 1] = P[q + 1]; _cp[o + 2] = P[q + 2]; if (C) { _cp[o + 3] = C[q]; _cp[o + 4] = C[q + 1]; _cp[o + 5] = C[q + 2]; } }
      nv++;
    }
    if ((sq > 0 && sr < 0) || (sq < 0 && sr > 0)) {   // the edge crosses the plane: its crossing point
      if (p) {
        const u = sq / (sq - sr), o = nv * 6;
        for (let k = 0; k < 3; k++) _cp[o + k] = P[q + k] + (P[r + k] - P[q + k]) * u;
        if (C) for (let k = 0; k < 3; k++) _cp[o + 3 + k] = C[q + k] + (C[r + k] - C[q + k]) * u;
      }
      nv++;
    }
  }
  const nt = nv < 3 ? 0 : nv - 2;
  if (!p) return nt;
  for (let t = 0; t < nt; t++, w++) {                  // fan 0, t+1, t+2 (keeps the winding)
    for (let s = 0; s < 3; s++) {
      const o = (s === 0 ? 0 : t + s) * 6, v = w * 9 + s * 3;
      p[v] = _cp[o] - ox; p[v + 1] = _cp[o + 1] - oy; p[v + 2] = _cp[o + 2] - oz;
      if (c) { c[v] = C ? _cp[o + 3] : 1; c[v + 1] = C ? _cp[o + 4] : 1; c[v + 2] = C ? _cp[o + 5] : 1; }
    }
  }
  return nt;
}

/**
 * Hand the groups of a cut shape's decoration to its halves (either may be null). Plane: n·p + d, in the parent's frame.
 * Each group goes to the half that holds its anchor, clipped to that half's side of the plane; a half keeps the groups
 * (in order) that fit its render slot whole next to its own hull faces (drawn from now on).
 */
function splitDeco(deco, pos, neg, nx, ny, nz, d) {
  const halves = [pos, neg];
  for (let h = 0; h < 2; h++) {
    const sh = halves[h];
    if (!sh) continue;
    const sg = h === 0 ? 1 : -1;
    let room = SLOT_TRIS - sh.t, m = 0, L = null, N = null;
    for (let g = 0; g < deco.ng && room > 0; g++) {
      const ax = deco.ga[g * 3], ay = deco.ga[g * 3 + 1], az = deco.ga[g * 3 + 2];
      if ((nx * ax + ny * ay + nz * az + d >= 0 ? 0 : 1) !== h || outside(sh, ax - sh.ox, ay - sh.oy, az - sh.oz) > DECO_TOL) continue;
      let n = 0;
      for (let i = g ? deco.ge[g - 1] : 0; i < deco.ge[g]; i++) n += clipTri(deco, i, nx, ny, nz, d, sg, null);
      if (n === 0 || n > room) continue;                 // nothing left on this side / does not fit whole
      (L || (L = [])).push(g); (N || (N = [])).push(n);
      m += n; room -= n;
    }
    if (!L) continue;
    const p = new Float32Array(m * 9), c = deco.c ? new Float32Array(m * 9) : null;
    const ge = new Uint16Array(L.length), ga = new Float32Array(L.length * 3);
    let w = 0;
    L.forEach((g, j) => {
      for (let i = g ? deco.ge[g - 1] : 0; i < deco.ge[g]; i++) w += clipTri(deco, i, nx, ny, nz, d, sg, p, c, w, sh.ox, sh.oy, sh.oz);
      ge[j] = w;
      ga[j * 3] = deco.ga[g * 3] - sh.ox; ga[j * 3 + 1] = deco.ga[g * 3 + 1] - sh.oy; ga[j * 3 + 2] = deco.ga[g * 3 + 2] - sh.oz;
    });
    sh.deco = { p, c, m: w, ge, ga, ng: L.length, hide: false, round: deco.round, rc: deco.round ? [deco.rc[0] - sh.ox, deco.rc[1] - sh.oy, deco.rc[2] - sh.oz] : null };
  }
}

/** Does the hull draw its own faces? (not while an uncut shape's decoration covers them all) */
const hullHidden = (shape) => !!(shape.deco && shape.deco.hide && !shape.k);

/** Decoration triangles drawn next to t hull faces: whole groups only, as many as fit the render slot. */
function decoDrawn(deco, t) {
  const room = SLOT_TRIS - t;
  if (deco.m <= room) return deco.m;
  let m = 0;
  for (let g = 0; g < deco.ng && deco.ge[g] <= room; g++) m = deco.ge[g];
  return m;
}

/** Render vertex count of a shape (hull faces + the decoration groups that fit the slot whole). */
export function renderVerts(shape) {
  const t = hullHidden(shape) ? 0 : shape.t;
  return (t + (shape.deco ? decoDrawn(shape.deco, t) : 0)) * 3;
}

// ------------------------------------------------------------------ render data
/**
 * Write non-indexed triangle data (flat normals) for a shape into pos/nrm/col (Float32Arrays, >= renderVerts * 3 each).
 * Outer faces get colour factor (1,1,1); faces lying on one of the shape's cut planes get (cr, cg, cb)
 * (= cutColor / baseColor, so instance colour x factor = cut colour). Decoration triangles follow with their own
 * colour factors and normals of length DECO_NORMAL (the shader's "not a cut face" flag). Returns the vertex count.
 */
export function writeRender(shape, cr, cg, cb, pos, nrm, col) {
  const { pts, tris, cuts, k } = shape;
  const t = hullHidden(shape) ? 0 : shape.t;
  let v = 0;
  for (let f = 0; f < t; f++) {
    const a = tris[f * 3] * 3, b = tris[f * 3 + 1] * 3, c = tris[f * 3 + 2] * 3;
    const ux = pts[b] - pts[a], uy = pts[b + 1] - pts[a + 1], uz = pts[b + 2] - pts[a + 2];
    const wx = pts[c] - pts[a], wy = pts[c + 1] - pts[a + 1], wz = pts[c + 2] - pts[a + 2];
    let nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
    const l = Math.sqrt(nx * nx + ny * ny + nz * nz) || 1;
    nx /= l; ny /= l; nz /= l;
    let cut = false;
    for (let j = 0; j < k && !cut; j++) {
      const px = cuts[j * 4], py = cuts[j * 4 + 1], pz = cuts[j * 4 + 2], pd = cuts[j * 4 + 3];
      if (Math.abs(nx * px + ny * py + nz * pz) < 0.995) continue;
      cut = Math.abs(px * pts[a] + py * pts[a + 1] + pz * pts[a + 2] + pd) < ON_PLANE
        && Math.abs(px * pts[b] + py * pts[b + 1] + pz * pts[b + 2] + pd) < ON_PLANE
        && Math.abs(px * pts[c] + py * pts[c + 1] + pz * pts[c + 2] + pd) < ON_PLANE;
    }
    const r = cut ? cr : 1, g = cut ? cg : 1, bl = cut ? cb : 1;
    for (let s = 0; s < 3; s++) {
      const q = s === 0 ? a : s === 1 ? b : c;
      pos[v * 3] = pts[q]; pos[v * 3 + 1] = pts[q + 1]; pos[v * 3 + 2] = pts[q + 2];
      nrm[v * 3] = nx; nrm[v * 3 + 1] = ny; nrm[v * 3 + 2] = nz;
      col[v * 3] = r; col[v * 3 + 1] = g; col[v * 3 + 2] = bl;
      v++;
    }
  }
  const deco = shape.deco;
  if (deco) {
    const m = decoDrawn(deco, t), P = deco.p, C = deco.c, rk = deco.round, rc = deco.rc;
    for (let f = 0; f < m; f++) {
      const a = f * 9;
      const ux = P[a + 3] - P[a], uy = P[a + 4] - P[a + 1], uz = P[a + 5] - P[a + 2];
      const wx = P[a + 6] - P[a], wy = P[a + 7] - P[a + 1], wz = P[a + 8] - P[a + 2];
      let nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
      const l = Math.sqrt(nx * nx + ny * ny + nz * nz) || 1;
      nx /= l; ny /= l; nz /= l;
      for (let s = 0; s < 3; s++) {
        const q = a + s * 3;
        pos[v * 3] = P[q]; pos[v * 3 + 1] = P[q + 1]; pos[v * 3 + 2] = P[q + 2];
        let vx = nx, vy = ny, vz = nz;
        if (rk > 0) {                                      // rounded shading: lean toward the direction from the centre
          const dx = P[q] - rc[0], dy = P[q + 1] - rc[1], dz = P[q + 2] - rc[2], dl = Math.sqrt(dx * dx + dy * dy + dz * dz) || 1;
          vx += (dx / dl - nx) * rk; vy += (dy / dl - ny) * rk; vz += (dz / dl - nz) * rk;
          const vl = Math.sqrt(vx * vx + vy * vy + vz * vz) || 1;
          vx /= vl; vy /= vl; vz /= vl;
        }
        nrm[v * 3] = vx * DECO_NORMAL; nrm[v * 3 + 1] = vy * DECO_NORMAL; nrm[v * 3 + 2] = vz * DECO_NORMAL;
        if (C) { col[v * 3] = C[q]; col[v * 3 + 1] = C[q + 1]; col[v * 3 + 2] = C[q + 2]; } else { col[v * 3] = 1; col[v * 3 + 1] = 1; col[v * 3 + 2] = 1; }
        v++;
      }
    }
  }
  return v;
}

/** Number of render triangles that lie on cut planes (diagnostics/tests). */
export function countCutFaces(shape) {
  const n = Math.max(shape.t * 3, renderVerts(shape)), pos = new Float32Array(n * 3), nrm = new Float32Array(n * 3), col = new Float32Array(n * 3);
  const v = writeRender(shape, 2, 2, 2, pos, nrm, col);
  let c = 0;
  for (let i = 0; i < v / 3; i++) if (col[i * 9] === 2 && Math.abs(nrm[i * 9] ** 2 + nrm[i * 9 + 1] ** 2 + nrm[i * 9 + 2] ** 2 - 1) < 0.01) c++;
  return c;
}
