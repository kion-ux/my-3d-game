// Mesh slicer for dismemberment (pure geometry, no scene objects; Node-testable).
//
// sliceMesh(mesh, plane, opts) cuts an indexed triangle mesh by a plane into the two half-spaces:
//   mesh = { positions Float32Array(3n), normals Float32Array(3n)?, uvs Float32Array(2n)?, indices Uint32Array|Uint16Array,
//            parts Uint8Array(n)?, groups [{start, count, materialIndex}]? }   (groups index the index buffer, like three.js)
//   plane = { nx, ny, nz, d } or a THREE.Plane (signed distance = n·p + d; "pos" side = distance >= 0)
//
// Steps
//  1. classify vertices by signed distance (d >= 0 -> positive; exact zeros are treated as positive, which keeps the
//     topology consistent without coplanar special cases: they only produce zero-area slivers that weld away),
//  2. split crossing triangles; edge intersections are shared per (a,b) edge and interpolate normals / uvs; they are
//     always interpolated from the positive to the negative end, so UV-seam duplicates land on bit-identical points,
//  3. CAP: the directed cut segments are welded by position (opts.weld) and chained into loops; loops are classified
//     outer / hole by their signed area in plane coordinates, holes go to the smallest containing outer loop, each
//     polygon (+ holes) is triangulated with earcut (three's bundled copy); fallback = centroid fan. Cap vertices get
//     ± plane normal, planar UVs normalised per loop (|uv| ~ 0 core .. 1 rim) and their own material index (opts.capMaterial, default = max material + 1),
//  4. COMPONENTS: union-find over the output vertices of each side (triangle edges + position welds + shared cap
//     points), so e.g. two legs below a waist cut become two pieces; tiny closed inner parts (eyes, teeth) are merged
//     into the component that encloses their bounds (opts.mergeContained, default true),
//  5. each component is compacted into its own arrays with material groups sorted by material, and reports
//     volume (divergence theorem), centroid, bounds, triangle count and a decimated point set for a convex-hull
//     collider (extreme vertices along 26 fixed directions).
// Components with |volume| < opts.minVolume (default 1e-7 m³) or fewer than 4 triangles are rejected (counted).
//
// Returns { pos: Component[], neg: Component[], rejected, loops, capTris, ms }
//   Component = { side (+1|-1), positions, normals, uvs, parts, indices (Uint32Array), groups, volume,
//                 centroid [x,y,z], min [x,y,z], max [x,y,z], hullPoints Float32Array, verts, tris, capTris }
// When the plane misses the mesh, one side is empty and the other holds the (component-split) whole mesh.
import earcut from 'three/src/extras/lib/earcut.js';

// ------------------------------------------------------------------ growable scratch buffers (reused across calls)
class Buf {
  constructor(Type, n) { this.Type = Type; this.a = new Type(n); this.n = 0; }
  reset() { this.n = 0; }
  ensure(extra) {
    if (this.n + extra <= this.a.length) return;
    let cap = this.a.length * 2; while (cap < this.n + extra) cap *= 2;
    const b = new this.Type(cap); b.set(this.a.subarray(0, this.n)); this.a = b;
  }
}

/** One side's output under construction. */
class Side {
  constructor() {
    this.pos = new Buf(Float32Array, 3 * 4096);
    this.nrm = new Buf(Float32Array, 3 * 4096);
    this.uv = new Buf(Float32Array, 2 * 4096);
    this.part = new Buf(Uint8Array, 4096);
    this.weld = new Buf(Int32Array, 4096);     // weld id of the vertex (original vertices), or -1
    this.cap = new Buf(Int32Array, 4096);      // cap point id (cut vertices), or -1
    this.idx = new Buf(Uint32Array, 3 * 8192);
    this.mat = new Buf(Uint16Array, 8192);     // material per triangle
    this.capFlag = new Buf(Uint8Array, 8192);  // 1 = cap triangle
    this.vcount = 0; this.tcount = 0;
  }
  reset() {
    this.pos.reset(); this.nrm.reset(); this.uv.reset(); this.part.reset(); this.weld.reset(); this.cap.reset();
    this.idx.reset(); this.mat.reset(); this.capFlag.reset(); this.vcount = 0; this.tcount = 0;
  }
  addVertex(x, y, z, nx, ny, nz, u, v, part, weld, cap) {
    if (this.vcount >= this.part.a.length) { this.pos.ensure(3); this.nrm.ensure(3); this.uv.ensure(2); this.part.ensure(1); this.weld.ensure(1); this.cap.ensure(1); }
    const p = this.pos.a, n = this.nrm.a, t = this.uv.a, i = this.vcount;
    p[i * 3] = x; p[i * 3 + 1] = y; p[i * 3 + 2] = z;
    n[i * 3] = nx; n[i * 3 + 1] = ny; n[i * 3 + 2] = nz;
    t[i * 2] = u; t[i * 2 + 1] = v;
    this.part.a[i] = part; this.weld.a[i] = weld; this.cap.a[i] = cap;
    const c = ++this.vcount;
    this.pos.n = c * 3; this.nrm.n = c * 3; this.uv.n = c * 2; this.part.n = c; this.weld.n = c; this.cap.n = c;
    return i;
  }
  addTri(a, b, c, mat, isCap) {
    if (this.tcount >= this.mat.a.length) { this.idx.ensure(3); this.mat.ensure(1); this.capFlag.ensure(1); }
    const I = this.idx.a, k = this.tcount * 3;
    I[k] = a; I[k + 1] = b; I[k + 2] = c;
    this.mat.a[this.tcount] = mat; this.capFlag.a[this.tcount] = isCap ? 1 : 0;
    const t = ++this.tcount;
    this.idx.n = t * 3; this.mat.n = t; this.capFlag.n = t;
  }
}

const SP = new Side(), SN = new Side();
let _map = new Int32Array(0), _mapN = new Int32Array(0);   // original vertex -> output index per side
let _dist = new Float64Array(0), _dW = new Float64Array(0), _dWset = new Uint8Array(0);
let _triMat = new Uint16Array(0);

// ------------------------------------------------------------------ weld ids (positions quantised; cached on the mesh)
/**
 * Weld id per vertex: vertices at the same position (UV / normal seams) share an id. Cached as mesh._weld.
 * Exact quantised equality (seam duplicates are bit-identical), cheap O(n) hash.
 */
export function weldIds(mesh, tol = 1e-5) {
  if (mesh._weld && mesh._weldTol === tol) return mesh._weld;
  const P = mesh.positions, n = (P.length / 3) | 0, inv = 1 / tol;
  const ids = new Int32Array(n);
  const head = new Map();
  const next = new Int32Array(n).fill(-1);
  const qx = new Int32Array(n), qy = new Int32Array(n), qz = new Int32Array(n);
  let count = 0;
  for (let i = 0; i < n; i++) {
    const x = Math.round(P[i * 3] * inv) | 0, y = Math.round(P[i * 3 + 1] * inv) | 0, z = Math.round(P[i * 3 + 2] * inv) | 0;
    qx[i] = x; qy[i] = y; qz[i] = z;
    const h = (Math.imul(x, 73856093) ^ Math.imul(y, 19349663) ^ Math.imul(z, 83492791)) | 0;
    let j = head.get(h), found = -1;
    while (j !== undefined && j >= 0) {
      if (qx[j] === x && qy[j] === y && qz[j] === z) { found = ids[j]; break; }
      j = next[j];
    }
    if (found >= 0) { ids[i] = found; }
    else { ids[i] = count++; const old = head.get(h); next[i] = old === undefined ? -1 : old; head.set(h, i); }
  }
  mesh._weld = ids; mesh._weldTol = tol; mesh._weldCount = count;
  return ids;
}

// ------------------------------------------------------------------ cap points (welded cut vertices)
class CapPoints {
  constructor() { this.map = new Map(); this.x = []; this.y = []; this.z = []; this.part = []; this.n = 0; this.inv = 1e5; }
  reset(tol) { this.map.clear(); this.n = 0; this.x.length = 0; this.y.length = 0; this.z.length = 0; this.part.length = 0; this.inv = 1 / tol; }
  id(x, y, z, part) {
    const inv = this.inv;
    const qx = Math.round(x * inv), qy = Math.round(y * inv), qz = Math.round(z * inv);
    const key = qx + ',' + qy + ',' + qz;
    let id = this.map.get(key);
    if (id === undefined) {
      id = this.n++; this.map.set(key, id);
      this.x.push(x); this.y.push(y); this.z.push(z); this.part.push(part);
    }
    return id;
  }
}
const CP = new CapPoints();

// ------------------------------------------------------------------ main entry
const DIRS = (() => {   // 26 directions (cube faces, edges, corners) for hull point decimation
  const d = [];
  for (let x = -1; x <= 1; x++) for (let y = -1; y <= 1; y++) for (let z = -1; z <= 1; z++) {
    if (!x && !y && !z) continue;
    const l = Math.hypot(x, y, z); d.push(x / l, y / l, z / l);
  }
  return new Float64Array(d);
})();

/**
 * Slice `mesh` by `plane`. opts: { weld (m, default 1e-5), minVolume (1e-7), capMaterial, capUVScale (1 = rim at |uv| 1),
 * mergeContained (true), sides ('both'|'pos'|'neg') }
 */
export function sliceMesh(mesh, plane, opts = {}) {
  const t0 = now();
  const nx = plane.nx ?? plane.normal.x, ny = plane.ny ?? plane.normal.y, nz = plane.nz ?? plane.normal.z;
  const pd = plane.d ?? plane.constant;
  const P = mesh.positions, N = mesh.normals, UV = mesh.uvs, I = mesh.indices, PARTS = mesh.parts;
  const n = (P.length / 3) | 0, T = (I.length / 3) | 0;
  const weldTol = opts.weld ?? 1e-5;
  const W = weldIds(mesh, weldTol);
  // ---- material per triangle
  if (_triMat.length < T) _triMat = new Uint16Array(T * 1.5 | 0);
  let maxMat = 0;
  if (mesh.groups && mesh.groups.length) {
    _triMat.fill(0, 0, T);
    for (const g of mesh.groups) {
      const a = (g.start / 3) | 0, b = Math.min(T, ((g.start + g.count) / 3) | 0), m = g.materialIndex | 0;
      for (let t = a; t < b; t++) _triMat[t] = m;
      if (m > maxMat) maxMat = m;
    }
  } else _triMat.fill(0, 0, T);
  const capMat = opts.capMaterial ?? (maxMat + 1);
  // ---- classify
  if (_dist.length < n) { _dist = new Float64Array(n * 1.5 | 0); _map = new Int32Array(n * 1.5 | 0); _mapN = new Int32Array(n * 1.5 | 0); }
  const D = _dist;
  let anyPos = false, anyNeg = false;
  // classify per WELD id (the first vertex of each position group decides): seam duplicates whose coordinates differ
  // by float noise (e.g. 0 vs -3e-17) must land on the same side or the cut would tear the seam open
  const nw = mesh._weldCount;
  if (_dW.length < nw) { _dW = new Float64Array(nw * 1.5 | 0); _dWset = new Uint8Array(nw * 1.5 | 0); }
  _dWset.fill(0, 0, nw);
  for (let i = 0; i < n; i++) {
    const w = W[i];
    let d;
    if (_dWset[w]) d = _dW[w];
    else { d = nx * P[i * 3] + ny * P[i * 3 + 1] + nz * P[i * 3 + 2] + pd; _dW[w] = d; _dWset[w] = 1; }
    D[i] = d;
    if (d >= 0) anyPos = true; else anyNeg = true;
  }
  _map.fill(-1, 0, n); _mapN.fill(-1, 0, n);
  SP.reset(); SN.reset();
  CP.reset(weldTol * 4);
  const edgeMap = new Map();     // edge key -> intersection slot (index into eP / eN arrays)
  const eP = [], eN = [], eC = [];
  const segA = [], segB = [];    // directed cap segments of the POSITIVE side (cap point ids)

  const vP = (i) => {           // original vertex i on the positive side
    let o = _map[i];
    if (o < 0) o = _map[i] = SP.addVertex(P[i * 3], P[i * 3 + 1], P[i * 3 + 2], N ? N[i * 3] : 0, N ? N[i * 3 + 1] : 1, N ? N[i * 3 + 2] : 0,
      UV ? UV[i * 2] : 0, UV ? UV[i * 2 + 1] : 0, PARTS ? PARTS[i] : 0, W[i], -1);
    return o;
  };
  const vN = (i) => {
    let o = _mapN[i];
    if (o < 0) o = _mapN[i] = SN.addVertex(P[i * 3], P[i * 3 + 1], P[i * 3 + 2], N ? N[i * 3] : 0, N ? N[i * 3 + 1] : 1, N ? N[i * 3 + 2] : 0,
      UV ? UV[i * 2] : 0, UV ? UV[i * 2 + 1] : 0, PARTS ? PARTS[i] : 0, W[i], -1);
    return o;
  };
  // intersection on edge (p positive, q negative): returns slot index; both sides get a vertex
  const cross = (p, q) => {
    const key = p * n + q;
    let s = edgeMap.get(key);
    if (s !== undefined) return s;
    const dp = D[p], dq = D[q], t = dp / (dp - dq);
    const x = P[p * 3] + (P[q * 3] - P[p * 3]) * t, y = P[p * 3 + 1] + (P[q * 3 + 1] - P[p * 3 + 1]) * t, z = P[p * 3 + 2] + (P[q * 3 + 2] - P[p * 3 + 2]) * t;
    let fx = 0, fy = 1, fz = 0;
    if (N) {
      fx = N[p * 3] + (N[q * 3] - N[p * 3]) * t; fy = N[p * 3 + 1] + (N[q * 3 + 1] - N[p * 3 + 1]) * t; fz = N[p * 3 + 2] + (N[q * 3 + 2] - N[p * 3 + 2]) * t;
      const l = Math.hypot(fx, fy, fz) || 1; fx /= l; fy /= l; fz /= l;
    }
    const u = UV ? UV[p * 2] + (UV[q * 2] - UV[p * 2]) * t : 0, v = UV ? UV[p * 2 + 1] + (UV[q * 2 + 1] - UV[p * 2 + 1]) * t : 0;
    const part = PARTS ? PARTS[p] : 0;
    const c = CP.id(x, y, z, part);
    s = eP.length;
    eP.push(SP.addVertex(x, y, z, fx, fy, fz, u, v, part, -1, c));
    eN.push(SN.addVertex(x, y, z, fx, fy, fz, u, v, part, -1, c));
    eC.push(c);
    edgeMap.set(key, s);
    return s;
  };

  if (anyPos && anyNeg) {
    for (let t = 0; t < T; t++) {
      const a = I[t * 3], b = I[t * 3 + 1], c = I[t * 3 + 2];
      const sa = D[a] >= 0, sb = D[b] >= 0, sc = D[c] >= 0;
      const m = _triMat[t];
      if (sa && sb && sc) { SP.addTri(vP(a), vP(b), vP(c), m, false); continue; }
      if (!sa && !sb && !sc) { SN.addTri(vN(a), vN(b), vN(c), m, false); continue; }
      // rotate so that the lone vertex is first (order preserved -> winding preserved)
      let x = a, y = b, z = c, lonePos;
      if (sa !== sb && sa !== sc) { lonePos = sa; }
      else if (sb !== sa && sb !== sc) { x = b; y = c; z = a; lonePos = sb; }
      else { x = c; y = a; z = b; lonePos = sc; }
      if (lonePos) {
        // x positive, y & z negative
        const s1 = cross(x, y), s2 = cross(x, z);
        SP.addTri(vP(x), eP[s1], eP[s2], m, false);
        SN.addTri(eN[s1], vN(y), vN(z), m, false);
        SN.addTri(eN[s1], vN(z), eN[s2], m, false);
        if (eC[s1] !== eC[s2]) { segA.push(eC[s2]); segB.push(eC[s1]); }
      } else {
        // x negative, y & z positive
        const s1 = cross(y, x), s2 = cross(z, x);
        SN.addTri(vN(x), eN[s1], eN[s2], m, false);
        SP.addTri(eP[s1], vP(y), vP(z), m, false);
        SP.addTri(eP[s1], vP(z), eP[s2], m, false);
        if (eC[s1] !== eC[s2]) { segA.push(eC[s1]); segB.push(eC[s2]); }
      }
    }
  } else {
    const S = anyPos ? SP : SN, vf = anyPos ? vP : vN;
    for (let t = 0; t < T; t++) S.addTri(vf(I[t * 3]), vf(I[t * 3 + 1]), vf(I[t * 3 + 2]), _triMat[t], false);
  }

  // ---- caps
  let loopsN = 0, capTris = 0;
  if (segA.length >= 3) {
    const r = buildCaps(segA, segB, nx, ny, nz, capMat, opts.capUVScale ?? 1);
    loopsN = r.loops; capTris = r.tris;
  }
  // ---- components
  const res = { pos: [], neg: [], rejected: 0, loops: loopsN, capTris, ms: 0 };
  const minVol = opts.minVolume ?? 1e-7;
  const merge = opts.mergeContained !== false;
  const want = opts.sides || 'both';
  if (want !== 'neg') splitComponents(SP, +1, res.pos, res, minVol, merge, mesh._weldCount, CP.n);
  if (want !== 'pos') splitComponents(SN, -1, res.neg, res, minVol, merge, mesh._weldCount, CP.n);
  res.ms = now() - t0;
  return res;
}

function now() { return (typeof performance !== 'undefined' ? performance : Date).now(); }

// ------------------------------------------------------------------ caps
function buildCaps(segA, segB, nx, ny, nz, capMat, uvScale) {
  const M = CP.n;
  // outgoing segment lists per cap point (chained through `nextSeg`)
  const head = new Int32Array(M).fill(-1), nextSeg = new Int32Array(segA.length).fill(-1), used = new Uint8Array(segA.length);
  for (let s = segA.length - 1; s >= 0; s--) { nextSeg[s] = head[segA[s]]; head[segA[s]] = s; }
  // plane basis: u × v = -n (positive cap faces -n, so its outer loops are CCW in (u,v))
  let ux, uy, uz;
  if (Math.abs(nx) < 0.9) { ux = 0; uy = -nz; uz = ny; } else { ux = nz; uy = 0; uz = -nx; }   // u = n × axis
  let l = Math.hypot(ux, uy, uz); ux /= l; uy /= l; uz /= l;
  // v = u × n  =>  u × v = u × (u × n) = -n   (for unit orthogonal u, n)
  let vx = uy * nz - uz * ny, vy = uz * nx - ux * nz, vz = ux * ny - uy * nx;
  l = Math.hypot(vx, vy, vz); vx /= l; vy /= l; vz /= l;
  const EXTRA = 64 + (segA.length >> 2);             // room for centroid points added by fallback fans
  const U = new Float64Array(M + EXTRA), V = new Float64Array(M + EXTRA);
  for (let i = 0; i < M; i++) {
    U[i] = CP.x[i] * ux + CP.y[i] * uy + CP.z[i] * uz;
    V[i] = CP.x[i] * vx + CP.y[i] * vy + CP.z[i] * vz;
  }
  // chain loops
  const loops = [];
  for (let s0 = 0; s0 < segA.length; s0++) {
    if (used[s0]) continue;
    const loop = [segA[s0]];
    used[s0] = 1;
    let cur = segB[s0], guard = 0, closed = false;
    while (guard++ < segA.length + 2) {
      if (cur === loop[0]) { closed = true; break; }
      let s = head[cur];
      while (s >= 0 && used[s]) s = nextSeg[s];
      if (s < 0) break;
      used[s] = 1; loop.push(cur); cur = segB[s];
    }
    if (!closed) {
      // open chain (open mesh / non-manifold input): close it only when the gap is small relative to its size
      const gx = U[cur] - U[loop[0]], gy = V[cur] - V[loop[0]];
      loop.push(cur);
      if (loop.length < 3) continue;
      let ext = 0;
      for (let i = 1; i < loop.length; i++) ext = Math.max(ext, Math.abs(U[loop[i]] - U[loop[0]]) + Math.abs(V[loop[i]] - V[loop[0]]));
      if (Math.hypot(gx, gy) > 0.25 * ext) continue;
    }
    if (loop.length < 3) continue;
    let area = 0;
    for (let i = 0, j = loop.length - 1; i < loop.length; j = i++) area += U[loop[j]] * V[loop[i]] - U[loop[i]] * V[loop[j]];
    loops.push({ pts: loop, area: area * 0.5 });
  }
  // outer (CCW, area > 0) / holes (CW). Holes go to the smallest containing outer loop.
  const outers = loops.filter((L) => L.area > 0).sort((a, b) => a.area - b.area);
  const holes = loops.filter((L) => L.area < 0);
  for (const o of outers) o.holes = [];
  for (const h of holes) {
    const p = h.pts[0];
    for (const o of outers) if (pointInLoop(U[p], V[p], o.pts, U, V)) { o.holes.push(h); break; }
  }
  // Cap vertices: one per cap point and side (positive normal -n, negative normal +n), created lazily.
  const capP = new Int32Array(M + EXTRA).fill(-1), capN = new Int32Array(M + EXTRA).fill(-1);
  // Cap UVs are planar and normalised per outer loop: uv = (p - loop centre) / loop radius, so |uv| ~ 0 at the core
  // and ~ 1 at the rim (affine in position, so interior fragments interpolate it exactly; the cap shader uses it).
  let cu = 0, cv = 0, ir = 1;
  const setLoop = (pts) => {
    cu = 0; cv = 0; for (const p of pts) { cu += U[p]; cv += V[p]; } cu /= pts.length; cv /= pts.length;
    let r = 1e-6; for (const p of pts) r = Math.max(r, Math.hypot(U[p] - cu, V[p] - cv)); ir = uvScale / r;
  };
  const cvP = (i) => capP[i] >= 0 ? capP[i] : (capP[i] = SP.addVertex(CP.x[i], CP.y[i], CP.z[i], -nx, -ny, -nz, (U[i] - cu) * ir, (V[i] - cv) * ir, CP.part[i], -1, i));
  const cvN = (i) => capN[i] >= 0 ? capN[i] : (capN[i] = SN.addVertex(CP.x[i], CP.y[i], CP.z[i], nx, ny, nz, (U[i] - cu) * ir, (V[i] - cv) * ir, CP.part[i], -1, i));
  let tris = 0;
  const emit = (a, b, c) => {
    // orient CCW in (u,v) (= normal -n for the positive cap)
    const cr = (U[b] - U[a]) * (V[c] - V[a]) - (V[b] - V[a]) * (U[c] - U[a]);
    if (cr < 0) { const t = b; b = c; c = t; }
    SP.addTri(cvP(a), cvP(b), cvP(c), capMat, true);
    SN.addTri(cvN(a), cvN(c), cvN(b), capMat, true);
    tris++;
  };
  for (const o of outers) {
    setLoop(o.pts);
    const ids = o.pts.slice();
    const holeIdx = [];
    for (const h of o.holes) { holeIdx.push(ids.length); for (const p of h.pts) ids.push(p); }
    const flat = new Float64Array(ids.length * 2);
    for (let i = 0; i < ids.length; i++) { flat[i * 2] = U[ids[i]]; flat[i * 2 + 1] = V[ids[i]]; }
    let tri = null;
    try { tri = earcut(flat, holeIdx.length ? holeIdx : null, 2); } catch (e) { tri = null; }
    const expect = ids.length - 2 + 2 * o.holes.length;
    if (tri && tri.length / 3 >= Math.max(1, expect - 2 - o.holes.length * 2)) {
      for (let k = 0; k < tri.length; k += 3) emit(ids[tri[k]], ids[tri[k + 1]], ids[tri[k + 2]]);
    } else {
      fanCap(o.pts, U, V, nx, ny, nz, uvScale, capMat, cvP, cvN, (t) => { tris += t; });
      for (const h of o.holes) fanCap(h.pts, U, V, nx, ny, nz, uvScale, capMat, cvP, cvN, (t) => { tris += t; }, true);
    }
  }
  // holes without an outer loop (inconsistent input): cap them on their own (reversed)
  for (const h of holes) {
    if (outers.some((o) => o.holes.includes(h))) continue;
    setLoop(h.pts);
    fanCap(h.pts, U, V, nx, ny, nz, uvScale, capMat, cvP, cvN, (t) => { tris += t; }, true);
  }
  return { loops: loops.length, tris };
}

/** Robust fallback: fan from the loop centroid (new centre vertex on both sides). */
function fanCap(pts, U, V, nx, ny, nz, uvScale, capMat, cvP, cvN, add, reversed = false) {
  let cx = 0, cy = 0, cz = 0;
  for (const p of pts) { cx += CP.x[p]; cy += CP.y[p]; cz += CP.z[p]; }
  cx /= pts.length; cy /= pts.length; cz /= pts.length;
  const c = CP.id(cx, cy, cz, CP.part[pts[0]]);
  if (c >= U.length) return;            // out of fallback room (pathological input): leave this loop open
  const s = pts.length;
  let su = 0, sv = 0; for (const p of pts) { su += U[p]; sv += V[p]; }
  U[c] = su / s; V[c] = sv / s;
  let t = 0;
  for (let i = 0; i < pts.length; i++) {
    const a = pts[i], b = pts[(i + 1) % pts.length];
    if (a === b) continue;
    if (!reversed) { SP.addTri(cvP(c), cvP(a), cvP(b), capMat, true); SN.addTri(cvN(c), cvN(b), cvN(a), capMat, true); }
    else { SP.addTri(cvP(c), cvP(b), cvP(a), capMat, true); SN.addTri(cvN(c), cvN(a), cvN(b), capMat, true); }
    t++;
  }
  add(t);
}

function pointInLoop(x, y, pts, U, V) {
  let inside = false;
  for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) {
    const xi = U[pts[i]], yi = V[pts[i]], xj = U[pts[j]], yj = V[pts[j]];
    if ((yi > y) !== (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside;
  }
  return inside;
}

// ------------------------------------------------------------------ connected components
let _par = new Int32Array(0), _firstW = new Int32Array(0), _firstC = new Int32Array(0), _comp = new Int32Array(0), _newIdx = new Int32Array(0);
function find(p, i) { while (p[i] !== i) { p[i] = p[p[i]]; i = p[i]; } return i; }
function unite(p, a, b) { a = find(p, a); b = find(p, b); if (a !== b) { if (a < b) p[b] = a; else p[a] = b; } }

function splitComponents(S, side, out, res, minVol, merge, weldCount, capCount) {
  const nv = S.vcount, nt = S.tcount;
  if (!nv || !nt) return;
  if (_par.length < nv) { _par = new Int32Array(nv * 1.5 | 0); _comp = new Int32Array(nv * 1.5 | 0); _newIdx = new Int32Array(nv * 1.5 | 0); }
  if (_firstW.length < weldCount) _firstW = new Int32Array(weldCount * 1.5 | 0);
  if (_firstC.length < capCount + 1) _firstC = new Int32Array((capCount + 1) * 2);
  const par = _par;
  for (let i = 0; i < nv; i++) par[i] = i;
  const I = S.idx.a;
  for (let t = 0; t < nt; t++) { const a = I[t * 3]; unite(par, a, I[t * 3 + 1]); unite(par, a, I[t * 3 + 2]); }
  _firstW.fill(-1, 0, weldCount); _firstC.fill(-1, 0, capCount + 1);
  const Wd = S.weld.a, Cp = S.cap.a;
  for (let i = 0; i < nv; i++) {
    const w = Wd[i];
    if (w >= 0) { if (_firstW[w] < 0) _firstW[w] = i; else unite(par, i, _firstW[w]); }
    const c = Cp[i];
    if (c >= 0 && c <= capCount) { if (_firstC[c] < 0) _firstC[c] = i; else unite(par, i, _firstC[c]); }
  }
  // label components
  const comp = _comp; let nc = 0;
  const rootId = _newIdx; rootId.fill(-1, 0, nv);         // root -> component (scratch, reused below)
  for (let i = 0; i < nv; i++) {
    const r = find(par, i);
    let c = rootId[r];
    if (c < 0) { c = nc++; rootId[r] = c; }
    comp[i] = c;
  }
  // per component stats: triangles, vertices, bounds, volume
  const ct = new Int32Array(nc), cv = new Int32Array(nc);
  const bmin = new Float64Array(nc * 3).fill(Infinity), bmax = new Float64Array(nc * 3).fill(-Infinity);
  const vol = new Float64Array(nc);
  const Pp = S.pos.a;
  for (let i = 0; i < nv; i++) {
    const c = comp[i]; cv[c]++;
    for (let k = 0; k < 3; k++) { const x = Pp[i * 3 + k]; if (x < bmin[c * 3 + k]) bmin[c * 3 + k] = x; if (x > bmax[c * 3 + k]) bmax[c * 3 + k] = x; }
  }
  for (let t = 0; t < nt; t++) {
    const a = I[t * 3] * 3, b = I[t * 3 + 1] * 3, c3 = I[t * 3 + 2] * 3, c = comp[I[t * 3]];
    ct[c]++;
    vol[c] += (Pp[a] * (Pp[b + 1] * Pp[c3 + 2] - Pp[b + 2] * Pp[c3 + 1]) - Pp[a + 1] * (Pp[b] * Pp[c3 + 2] - Pp[b + 2] * Pp[c3]) + Pp[a + 2] * (Pp[b] * Pp[c3 + 1] - Pp[b + 1] * Pp[c3])) / 6;
  }
  // merge small components whose bounds sit inside a bigger component's bounds (eyes, teeth, inner parts)
  const target = new Int32Array(nc); for (let c = 0; c < nc; c++) target[c] = c;
  if (merge && nc > 1) {
    for (let c = 0; c < nc; c++) {
      let best = -1, bestVol = Infinity;
      const sizeC = (bmax[c * 3] - bmin[c * 3]) + (bmax[c * 3 + 1] - bmin[c * 3 + 1]) + (bmax[c * 3 + 2] - bmin[c * 3 + 2]);
      for (let o = 0; o < nc; o++) {
        if (o === c) continue;
        const sizeO = (bmax[o * 3] - bmin[o * 3]) + (bmax[o * 3 + 1] - bmin[o * 3 + 1]) + (bmax[o * 3 + 2] - bmin[o * 3 + 2]);
        if (sizeO <= sizeC * 1.5) continue;
        const m = 0.02 * sizeO;
        let inside = true;
        for (let k = 0; k < 3 && inside; k++) inside = bmin[c * 3 + k] >= bmin[o * 3 + k] - m && bmax[c * 3 + k] <= bmax[o * 3 + k] + m;
        if (inside && Math.abs(vol[o]) < bestVol) { best = o; bestVol = Math.abs(vol[o]); }
      }
      if (best >= 0) target[c] = best;
    }
    // resolve chains
    for (let c = 0; c < nc; c++) { let t = target[c], g = 0; while (target[t] !== t && g++ < nc) t = target[t]; target[c] = t; }
  }
  // final component ids
  const fin = new Int32Array(nc).fill(-1); let nf = 0;
  const fT = [], fV = [], fVol = [];
  for (let c = 0; c < nc; c++) { const t = target[c]; if (fin[t] < 0) { fin[t] = nf++; fT.push(0); fV.push(0); fVol.push(0); } }
  for (let c = 0; c < nc; c++) { const f = fin[target[c]]; fT[f] += ct[c]; fV[f] += cv[c]; fVol[f] += vol[c]; }
  // reject tiny
  const keep = new Int32Array(nf).fill(-1); const comps = [];
  for (let f = 0; f < nf; f++) {
    if (fT[f] < 4 || Math.abs(fVol[f]) < minVol) { res.rejected++; continue; }
    keep[f] = comps.length;
    comps.push({ side, verts: fV[f], tris: fT[f], volume: Math.abs(fVol[f]), vi: 0, ti: 0, capTris: 0 });
  }
  if (!comps.length) return;
  // allocate component arrays
  for (const c of comps) {
    c.positions = new Float32Array(c.verts * 3); c.normals = new Float32Array(c.verts * 3); c.uvs = new Float32Array(c.verts * 2);
    c.parts = new Uint8Array(c.verts); c.indices = new Uint32Array(c.tris * 3);
    c._mat = new Uint16Array(c.tris); c._tri = new Uint32Array(c.tris * 3);
    c.min = [Infinity, Infinity, Infinity]; c.max = [-Infinity, -Infinity, -Infinity];
  }
  const cOf = (i) => keep[fin[target[comp[i]]]];
  const Np = S.nrm.a, Up = S.uv.a, Pt = S.part.a;
  for (let i = 0; i < nv; i++) {
    const k = cOf(i);
    if (k < 0) { _newIdx[i] = -1; continue; }
    const c = comps[k], j = c.vi++;
    _newIdx[i] = j;
    for (let a = 0; a < 3; a++) {
      const x = Pp[i * 3 + a];
      c.positions[j * 3 + a] = x; c.normals[j * 3 + a] = Np[i * 3 + a];
      if (x < c.min[a]) c.min[a] = x; if (x > c.max[a]) c.max[a] = x;
    }
    c.uvs[j * 2] = Up[i * 2]; c.uvs[j * 2 + 1] = Up[i * 2 + 1]; c.parts[j] = Pt[i];
  }
  const Mt = S.mat.a, Cf = S.capFlag.a;
  for (let t = 0; t < nt; t++) {
    const k = cOf(I[t * 3]);
    if (k < 0) continue;
    const c = comps[k], j = c.ti++;
    c._tri[j * 3] = _newIdx[I[t * 3]]; c._tri[j * 3 + 1] = _newIdx[I[t * 3 + 1]]; c._tri[j * 3 + 2] = _newIdx[I[t * 3 + 2]];
    c._mat[j] = Mt[t]; if (Cf[t]) c.capTris++;
  }
  // sort triangles by material (counting sort) -> groups; centroid; hull points
  for (const c of comps) {
    let maxM = 0; for (let j = 0; j < c.tris; j++) if (c._mat[j] > maxM) maxM = c._mat[j];
    const cnt = new Int32Array(maxM + 2);
    for (let j = 0; j < c.tris; j++) cnt[c._mat[j] + 1]++;
    for (let m = 1; m < cnt.length; m++) cnt[m] += cnt[m - 1];
    c.groups = [];
    for (let m = 0; m <= maxM; m++) { const cc = cnt[m + 1] - cnt[m]; if (cc > 0) c.groups.push({ start: cnt[m] * 3, count: cc * 3, materialIndex: m }); }
    const pos = cnt.slice(0, maxM + 1);
    for (let j = 0; j < c.tris; j++) {
      const d = pos[c._mat[j]]++;
      c.indices[d * 3] = c._tri[j * 3]; c.indices[d * 3 + 1] = c._tri[j * 3 + 1]; c.indices[d * 3 + 2] = c._tri[j * 3 + 2];
    }
    c._mat = null; c._tri = null;
    // centroid (volume-weighted, falls back to the vertex mean for open/flat parts)
    const Pc = c.positions, Ic = c.indices;
    let sx = 0, sy = 0, sz = 0, sv = 0;
    for (let j = 0; j < c.tris; j++) {
      const a = Ic[j * 3] * 3, b = Ic[j * 3 + 1] * 3, d = Ic[j * 3 + 2] * 3;
      const v = (Pc[a] * (Pc[b + 1] * Pc[d + 2] - Pc[b + 2] * Pc[d + 1]) - Pc[a + 1] * (Pc[b] * Pc[d + 2] - Pc[b + 2] * Pc[d]) + Pc[a + 2] * (Pc[b] * Pc[d + 1] - Pc[b + 1] * Pc[d])) / 6;
      sv += v; sx += v * (Pc[a] + Pc[b] + Pc[d]) / 4; sy += v * (Pc[a + 1] + Pc[b + 1] + Pc[d + 1]) / 4; sz += v * (Pc[a + 2] + Pc[b + 2] + Pc[d + 2]) / 4;
    }
    if (Math.abs(sv) > 1e-9) c.centroid = [sx / sv, sy / sv, sz / sv];
    else c.centroid = [(c.min[0] + c.max[0]) / 2, (c.min[1] + c.max[1]) / 2, (c.min[2] + c.max[2]) / 2];
    c.hullPoints = hullPoints(Pc, c.verts);
    delete c.vi; delete c.ti;
    out.push(c);
  }
}

/** Decimated point set for a convex-hull collider: extreme vertices along 26 directions (deduplicated). */
export function hullPoints(P, n) {
  const best = new Int32Array(26).fill(-1), bd = new Float64Array(26).fill(-Infinity);
  const step = n > 3000 ? Math.floor(n / 3000) : 1;     // big meshes: a strided sample is plenty for a collider
  for (let i = 0; i < n; i += step) {
    const x = P[i * 3], y = P[i * 3 + 1], z = P[i * 3 + 2];
    for (let k = 0; k < 26; k++) {
      const d = x * DIRS[k * 3] + y * DIRS[k * 3 + 1] + z * DIRS[k * 3 + 2];
      if (d > bd[k]) { bd[k] = d; best[k] = i; }
    }
  }
  const seen = new Set(), out = [];
  for (let k = 0; k < 26; k++) { const i = best[k]; if (i >= 0 && !seen.has(i)) { seen.add(i); out.push(P[i * 3], P[i * 3 + 1], P[i * 3 + 2]); } }
  return new Float32Array(out);
}

/** Volume of a closed mesh (positions + indices). */
export function meshVolume(P, I) {
  let v = 0;
  for (let j = 0; j < I.length; j += 3) {
    const a = I[j] * 3, b = I[j + 1] * 3, d = I[j + 2] * 3;
    v += (P[a] * (P[b + 1] * P[d + 2] - P[b + 2] * P[d + 1]) - P[a + 1] * (P[b] * P[d + 2] - P[b + 2] * P[d]) + P[a + 2] * (P[b] * P[d + 1] - P[b + 1] * P[d])) / 6;
  }
  return v;
}

/** Transform a mesh's positions/normals in place by a column-major 4x4 matrix (array of 16), e.g. world -> local. */
export function transformMesh(mesh, m) {
  const P = mesh.positions, N = mesh.normals;
  for (let i = 0; i < P.length; i += 3) {
    const x = P[i], y = P[i + 1], z = P[i + 2];
    P[i] = m[0] * x + m[4] * y + m[8] * z + m[12];
    P[i + 1] = m[1] * x + m[5] * y + m[9] * z + m[13];
    P[i + 2] = m[2] * x + m[6] * y + m[10] * z + m[14];
    if (N) {
      const a = N[i], b = N[i + 1], c = N[i + 2];
      N[i] = m[0] * a + m[4] * b + m[8] * c; N[i + 1] = m[1] * a + m[5] * b + m[9] * c; N[i + 2] = m[2] * a + m[6] * b + m[10] * c;
    }
  }
  mesh._weld = null;
  return mesh;
}

/**
 * Concatenate components (same frame) into one: groups are rebuilt sorted by material; volume, centroid, bounds and
 * hull points are recomputed. Used by Sever's skeleton-aware merge (separate closed sub-meshes of one body part).
 */
export function mergeComponents(list) {
  if (list.length === 1) return list[0];
  let nv = 0, nt = 0;
  for (const c of list) { nv += c.verts; nt += c.tris; }
  const out = { side: list[0].side, verts: nv, tris: nt, capTris: 0, volume: 0,
    positions: new Float32Array(nv * 3), normals: new Float32Array(nv * 3), uvs: new Float32Array(nv * 2),
    parts: new Uint8Array(nv), indices: new Uint32Array(nt * 3), groups: [],
    min: [Infinity, Infinity, Infinity], max: [-Infinity, -Infinity, -Infinity], centroid: [0, 0, 0] };
  // material -> list of [comp, group]
  const byMat = new Map();
  let vo = 0;
  const base = [];
  for (const c of list) {
    out.positions.set(c.positions, vo * 3); out.normals.set(c.normals, vo * 3); out.uvs.set(c.uvs, vo * 2); out.parts.set(c.parts, vo);
    base.push(vo); vo += c.verts;
    out.capTris += c.capTris || 0;
    out.volume += c.volume;
    for (let k = 0; k < 3; k++) { out.min[k] = Math.min(out.min[k], c.min[k]); out.max[k] = Math.max(out.max[k], c.max[k]); out.centroid[k] += c.centroid[k] * c.volume; }
  }
  for (let k = 0; k < 3; k++) out.centroid[k] = out.volume > 1e-12 ? out.centroid[k] / out.volume : (out.min[k] + out.max[k]) / 2;
  list.forEach((c, ci) => {
    const gs = c.groups && c.groups.length ? c.groups : [{ start: 0, count: c.indices.length, materialIndex: 0 }];
    for (const g of gs) { let a = byMat.get(g.materialIndex); if (!a) byMat.set(g.materialIndex, a = []); a.push([ci, g]); }
  });
  let io = 0;
  for (const m of [...byMat.keys()].sort((a, b) => a - b)) {
    const start = io;
    for (const [ci, g] of byMat.get(m)) {
      const c = list[ci], b = base[ci];
      for (let j = g.start; j < g.start + g.count; j++) out.indices[io++] = c.indices[j] + b;
    }
    out.groups.push({ start, count: io - start, materialIndex: m });
  }
  out.hullPoints = hullPoints(out.positions, nv);
  return out;
}
