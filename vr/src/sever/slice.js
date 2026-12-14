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
//     ± plane normal, planar UVs normalised per loop (|uv| ~ 0 core .. 1 rim, centred on the loop's area centroid) and
//     their own material index (opts.capMaterial, default = max material + 1). Optional cap policies (additive opts):
//       capRoles  : per source material index 'shell' (a garment: its loop stays OPEN when it encloses another cut
//                   loop, e.g. a sleeve around an arm, and is capped when it is the only surface, e.g. a robe over
//                   removed skin) or 'none' (thin cards such as hair: never capped); anything else = solid,
//       fillHoles : inner (hole) loops are filled instead of cut out (pockets such as the mouth cavity of a body
//                   mesh), and solid loops lying inside another capped loop are dropped (covered, no z-fighting),
//       capDist   : interior Steiner points are added to each cap and every cap vertex carries its distance to the
//                   rim (model units) in its normal LENGTH: |normal| = 2 + distance (2 on the rim; plain caps keep
//                   length 1); cap shaders read it for skin / fat rings. Recuts keep the encoded length
//                   (interpolated, not renormalised),
//       capRoles[g] = 'inner' (nested closed meshes inside the body: bones, organs; gore G3): see INNER below,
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
//
// INNER (opts.capRoles[g] === 'inner'; nothing below happens when no role is 'inner', the output is then byte-identical):
//  - a cut loop made only of 'inner' edges is an INNER loop; its element = opts.elementOf[v] (per input vertex,
//    default 0) and its tissue tag = opts.innerTag[element] when given, else floor(uv.x) of the cut edge's vertex,
//  - inner loops never take part in the body rules (fillHoles coverage, 'shell' coverage, body hole owners) and nest
//    only with inner loops of the SAME element: a hollow shell (cranium: outer + reversed inner surface) keeps its hole
//    => ring cap; another element inside it (brain) gets its own disc cap. Holes of inner loops are never filled,
//  - inner caps: plain earcut, no Steiner points (so they never take the body's Steiner budget); same cap material as body caps; the tag is encoded in
//    the cap normal LENGTH: |n| = 2 + d + 2 * (1 + tag), d = min(0.999, rimDist / 0.05) (body caps keep 2 + rimDist,
//    decode t = floor((|n| - 2) / 2): 0 body, 1 + tissue inner); cap triangles flagged as inner caps,
//  - the inner cap AND the inner element's rim vertices are moved by opts.innerOffset (default 0.4 mm) along the cap
//    normal (out of the piece), so the inner cap wins the depth test against the coplanar flesh cap and stays closed,
//  - stray loops: an inner loop whose centre lies inside no body loop of the plane (a rigid bone end poking through a
//    bent joint) gets no cap and its component is dropped (res.stray counts them); only when the plane cut a body loop,
//  - components made only of inner triangles (+ their caps) get comp.inner = true, comp.elements (sorted unique element
//    ids), comp.elementOf (Uint16Array per output vertex) and are never merged by mergeContained, nor used as a merge
//    target; body components get comp.inner = false. res.caps = { tags, elements, tris } per capped loop (debug).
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
    this.elem = new Buf(Uint16Array, 4096);    // inner element id per vertex (0 when no 'inner' role is used)
    this.idx = new Buf(Uint32Array, 3 * 8192);
    this.mat = new Buf(Uint16Array, 8192);     // material per triangle
    this.capFlag = new Buf(Uint8Array, 8192);  // 1 = cap triangle
    this.vcount = 0; this.tcount = 0;
  }
  reset() {
    this.pos.reset(); this.nrm.reset(); this.uv.reset(); this.part.reset(); this.weld.reset(); this.cap.reset(); this.elem.reset();
    this.idx.reset(); this.mat.reset(); this.capFlag.reset(); this.vcount = 0; this.tcount = 0;
  }
  addVertex(x, y, z, nx, ny, nz, u, v, part, weld, cap, el = 0) {
    if (this.vcount >= this.part.a.length) { this.pos.ensure(3); this.nrm.ensure(3); this.uv.ensure(2); this.part.ensure(1); this.weld.ensure(1); this.cap.ensure(1); this.elem.ensure(1); }
    const p = this.pos.a, n = this.nrm.a, t = this.uv.a, i = this.vcount;
    p[i * 3] = x; p[i * 3 + 1] = y; p[i * 3 + 2] = z;
    n[i * 3] = nx; n[i * 3 + 1] = ny; n[i * 3 + 2] = nz;
    t[i * 2] = u; t[i * 2 + 1] = v;
    this.part.a[i] = part; this.weld.a[i] = weld; this.cap.a[i] = cap; this.elem.a[i] = el;
    const c = ++this.vcount;
    this.pos.n = c * 3; this.nrm.n = c * 3; this.uv.n = c * 2; this.part.n = c; this.weld.n = c; this.cap.n = c; this.elem.n = c;
    return i;
  }
  addTri(a, b, c, mat, isCap) {
    if (this.tcount >= this.mat.a.length) { this.idx.ensure(3); this.mat.ensure(1); this.capFlag.ensure(1); }
    const I = this.idx.a, k = this.tcount * 3;
    I[k] = a; I[k + 1] = b; I[k + 2] = c;
    this.mat.a[this.tcount] = mat; this.capFlag.a[this.tcount] = isCap ? (isCap === 2 ? 2 : 1) : 0;   // 2 = inner cap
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
 * mergeContained (true), sides ('both'|'pos'|'neg'), capRoles ([materialIndex] -> 'shell'|'none'|'inner'), fillHoles, capDist,
 * debugLoops (an array that receives { mat, area, n, open, hole } per cut loop; + inner, elem, tag, stray with 'inner'),
 * elementOf (Uint16Array per input vertex: inner element id; default mesh.elementOf), innerTag ([element] -> tissue tag; default floor(uv.x)),
 * innerOffset (m, default 4e-4) }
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
  // ---- 'inner' role (nested anatomy): per-material flag table, only allocated when some group uses it
  let innerMat = null;
  const roles0 = opts.capRoles;
  if (roles0) for (let m = 0; m < roles0.length; m++) if (roles0[m] === 'inner') { if (!innerMat) innerMat = new Uint8Array(Math.max(roles0.length, maxMat + 1)); innerMat[m] = 1; }
  const EL = innerMat ? (opts.elementOf || mesh.elementOf || null) : null, ITAG = innerMat ? (opts.innerTag || null) : null;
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
  const segA = [], segB = [], segM = [];    // directed cap segments of the POSITIVE side (cap point ids, source material)
  const segE = innerMat ? [] : null, segT = innerMat ? [] : null;   // 'inner': element id / tissue tag per segment (-1 body)
  const segInfo = (m, v) => {
    if (innerMat[m]) { const e = EL ? EL[v] : 0; segE.push(e); segT.push(ITAG ? (ITAG[e] | 0) : (UV ? Math.floor(UV[v * 2]) : 0)); }
    else { segE.push(-1); segT.push(-1); }
  };

  const vP = (i) => {           // original vertex i on the positive side
    let o = _map[i];
    if (o < 0) o = _map[i] = SP.addVertex(P[i * 3], P[i * 3 + 1], P[i * 3 + 2], N ? N[i * 3] : 0, N ? N[i * 3 + 1] : 1, N ? N[i * 3 + 2] : 0,
      UV ? UV[i * 2] : 0, UV ? UV[i * 2 + 1] : 0, PARTS ? PARTS[i] : 0, W[i], -1, EL ? EL[i] : 0);
    return o;
  };
  const vN = (i) => {
    let o = _mapN[i];
    if (o < 0) o = _mapN[i] = SN.addVertex(P[i * 3], P[i * 3 + 1], P[i * 3 + 2], N ? N[i * 3] : 0, N ? N[i * 3 + 1] : 1, N ? N[i * 3 + 2] : 0,
      UV ? UV[i * 2] : 0, UV ? UV[i * 2 + 1] : 0, PARTS ? PARTS[i] : 0, W[i], -1, EL ? EL[i] : 0);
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
      // unit direction, interpolated LENGTH (cap normals of earlier cuts encode their rim distance in it; 1 otherwise)
      const lp = Math.hypot(N[p * 3], N[p * 3 + 1], N[p * 3 + 2]), lq = Math.hypot(N[q * 3], N[q * 3 + 1], N[q * 3 + 2]);
      const l = (Math.hypot(fx, fy, fz) || 1) / ((lp + (lq - lp) * t) || 1); fx /= l; fy /= l; fz /= l;
    }
    const u = UV ? UV[p * 2] + (UV[q * 2] - UV[p * 2]) * t : 0, v = UV ? UV[p * 2 + 1] + (UV[q * 2 + 1] - UV[p * 2 + 1]) * t : 0;
    const part = PARTS ? PARTS[p] : 0;
    const c = CP.id(x, y, z, part);
    s = eP.length;
    const el = EL ? EL[p] : 0;
    eP.push(SP.addVertex(x, y, z, fx, fy, fz, u, v, part, -1, c, el));
    eN.push(SN.addVertex(x, y, z, fx, fy, fz, u, v, part, -1, c, el));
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
        if (eC[s1] !== eC[s2]) { segA.push(eC[s2]); segB.push(eC[s1]); segM.push(m); if (innerMat) segInfo(m, x); }
      } else {
        // x negative, y & z positive
        const s1 = cross(y, x), s2 = cross(z, x);
        SN.addTri(vN(x), eN[s1], eN[s2], m, false);
        SP.addTri(eP[s1], vP(y), vP(z), m, false);
        SP.addTri(eP[s1], vP(z), eP[s2], m, false);
        if (eC[s1] !== eC[s2]) { segA.push(eC[s1]); segB.push(eC[s2]); segM.push(m); if (innerMat) segInfo(m, x); }
      }
    }
  } else {
    const S = anyPos ? SP : SN, vf = anyPos ? vP : vN;
    for (let t = 0; t < T; t++) S.addTri(vf(I[t * 3]), vf(I[t * 3 + 1]), vf(I[t * 3 + 2]), _triMat[t], false);
  }

  // ---- caps
  let loopsN = 0, capTris = 0, inn = null;
  if (innerMat) inn = { mat: innerMat, segE, segT, capPt: null, stray: null, nStray: 0, tags: [], elements: [], tris: [] };
  if (segA.length >= 3) {
    const r = buildCaps(segA, segB, segM, nx, ny, nz, pd, capMat, opts.capUVScale ?? 1, opts, inn);
    loopsN = r.loops; capTris = r.tris;
  }
  // inner caps + the inner rims: moved out of the piece along the cap normal (depth win over the flesh cap, stays closed)
  if (inn && inn.capPt) {
    const off = opts.innerOffset ?? 4e-4, cp = inn.capPt, L = cp.length;
    for (const [S, sg] of [[SP, -1], [SN, 1]]) {
      const Cp = S.cap.a, Pp = S.pos.a;
      for (let i = 0; i < S.vcount; i++) {
        const c = Cp[i];
        if (c >= 0 && c < L && cp[c]) { Pp[i * 3] += sg * nx * off; Pp[i * 3 + 1] += sg * ny * off; Pp[i * 3 + 2] += sg * nz * off; }
      }
    }
  }
  // ---- components
  const res = { pos: [], neg: [], rejected: 0, loops: loopsN, capTris, ms: 0 };
  if (inn) { res.stray = inn.nStray; res.caps = { tags: inn.tags, elements: inn.elements, tris: inn.tris }; }
  const minVol = opts.minVolume ?? 1e-7;
  const merge = opts.mergeContained !== false;
  const want = opts.sides || 'both';
  if (want !== 'neg') splitComponents(SP, +1, res.pos, res, minVol, merge, mesh._weldCount, CP.n, inn);
  if (want !== 'pos') splitComponents(SN, -1, res.neg, res, minVol, merge, mesh._weldCount, CP.n, inn);
  res.ms = now() - t0;
  return res;
}

function now() { return (typeof performance !== 'undefined' ? performance : Date).now(); }

// ------------------------------------------------------------------ caps
const STEINER_LOOP = 24, STEINER_RING = 48, STEINER_ALL = 320;   // cap Steiner points (opts.capDist): grid / inset ring per loop, per cut

let _capK = 1;   // cap triangle flag for addTri: 1 = body cap, 2 = inner cap ('inner' role)

function buildCaps(segA, segB, segM, nx, ny, nz, pd, capMat, uvScale, opts, inn) {
  const M = CP.n;
  const roles = opts.capRoles || null, fill = !!opts.fillHoles, dist = !!opts.capDist;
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
  const EXTRA = 64 + (segA.length >> 2) + (dist ? STEINER_ALL : 0);   // room for fallback fan centres / Steiner points
  const U = new Float64Array(M + EXTRA), V = new Float64Array(M + EXTRA);
  const E = dist ? new Float64Array(M + EXTRA) : null;                 // distance to the rim per cap point (0 = rim)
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
    let cur = segB[s0], guard = 0, closed = false, allInner = inn ? inn.segE[s0] >= 0 : false;
    while (guard++ < segA.length + 2) {
      if (cur === loop[0]) { closed = true; break; }
      let s = head[cur];
      while (s >= 0 && used[s]) s = nextSeg[s];
      if (s < 0) break;
      used[s] = 1; loop.push(cur); cur = segB[s];
      if (allInner && inn.segE[s] < 0) allInner = false;
    }
    if (!closed) {
      // open chain (open mesh / non-manifold input): close it only when the gap is small relative to its size
      const gx = U[cur] - U[loop[0]], gy = V[cur] - V[loop[0]];
      loop.push(cur);
      if (loop.length < 3) continue;
      let ext = 0;
      for (let i = 1; i < loop.length; i++) ext = Math.max(ext, Math.abs(U[loop[i]] - U[loop[0]]) + Math.abs(V[loop[i]] - V[loop[0]]));
      if (Math.hypot(gx, gy) > 0.25 * ext) {
        // gore G4: a dropped open BODY chain (skin left open under clothing) still bounds where the body is: inner
        // loops inside its box are not judged stray (they would lose their bones otherwise)
        if (inn && !allInner && !(roles && roles[segM[s0]] === 'none')) {
          const ob = inn.openBox || (inn.openBox = [Infinity, Infinity, -Infinity, -Infinity]);
          for (const p of loop) { if (U[p] < ob[0]) ob[0] = U[p]; if (V[p] < ob[1]) ob[1] = V[p]; if (U[p] > ob[2]) ob[2] = U[p]; if (V[p] > ob[3]) ob[3] = V[p]; }
        }
        continue;
      }
    }
    if (loop.length < 3) continue;
    let area = 0;
    for (let i = 0, j = loop.length - 1; i < loop.length; j = i++) area += U[loop[j]] * V[loop[i]] - U[loop[i]] * V[loop[j]];
    if (roles && roles[segM[s0]] === 'none') continue;          // thin cards (hair): never capped
    const L = { pts: loop, area: area * 0.5, mat: segM[s0], open: false, owner: null };
    if (inn) { L.inner = allInner; L.elem = allInner ? inn.segE[s0] : -1; L.tag = allInner ? inn.segT[s0] : -1; L.stray = false; }
    loops.push(L);
  }
  // outer (CCW, area > 0) / holes (CW). Holes go to the smallest containing outer loop.
  const outers = loops.filter((L) => L.area > 0).sort((a, b) => a.area - b.area);
  const holes = loops.filter((L) => L.area < 0);
  for (const o of outers) o.holes = [];
  for (const h of holes) {
    const p = h.pts[0];
    if (inn && h.inner) {
      // inner holes (hollow shells) belong to the smallest inner outer loop of the SAME element and are never filled
      for (const o of outers) if (o.inner && o.elem === h.elem && pointInLoop(U[p], V[p], o.pts, U, V)) { o.holes.push(h); h.owner = o; break; }
      continue;
    }
    // fillHoles: pockets (mouth cavity) are filled, not cut out
    for (const o of outers) if (!o.inner && pointInLoop(U[p], V[p], o.pts, U, V)) { if (!fill) o.holes.push(h); h.owner = o; break; }
  }
  // stray inner loops: centre inside no body loop of this plane (only judged when the plane cut a body loop)
  if (inn) {
    let bodyN = 0;
    for (const o of outers) if (!o.inner) bodyN++;
    if (bodyN) {
      for (const L of loops) {
        if (!L.inner || (L.area < 0 && L.owner)) continue;
        let mu = 0, mv = 0; for (const p of L.pts) { mu += U[p]; mv += V[p]; } mu /= L.pts.length; mv /= L.pts.length;
        let ok = false;
        for (const o of outers) if (!o.inner && (pointInLoop(mu, mv, o.pts, U, V) || pointInLoop(U[L.pts[0]], V[L.pts[0]], o.pts, U, V))) { ok = true; break; }
        const ob = inn.openBox;
        if (!ok && ob && mu >= ob[0] - 0.01 && mu <= ob[2] + 0.01 && mv >= ob[1] - 0.01 && mv <= ob[3] + 0.01) ok = true;
        if (!ok) { L.stray = true; L.open = true; if (L.area < 0) L.owner = L; inn.nStray++; }
      }
      for (const L of loops) if (L.inner && L.area < 0 && L.owner && L.owner !== L && L.owner.stray) L.stray = true;
      for (const L of loops) if (L.stray) {
        if (!inn.stray) inn.stray = new Uint8Array(M);
        for (const p of L.pts) inn.stray[p] = 1;
      }
    }
  }
  // garments around a cut body part stay open (a sleeve around the arm: body loops inside cover >= 10 % of it),
  // garments that ARE the surface (skin removed under them; other garment layers inside) get a cap
  if (roles) {
    for (const o of outers) {
      if (roles[o.mat] !== 'shell') continue;
      let inner = 0;
      for (const k of outers) {
        if (k !== o && !k.inner && k.area < o.area && roles[k.mat] !== 'shell' && insideFrac(k.pts, o.pts, U, V) >= 0.9) inner += k.area;
      }
      if (inner >= 0.1 * o.area) o.open = true;
    }
  }
  // filled pockets: a loop inside another capped loop (tongue inside the filled mouth) is covered by it
  if (fill) {
    for (const o of outers) {
      if (o.open || o.inner) continue;
      for (const k of outers) if (k !== o && !k.open && !k.inner && k.area > o.area && insideFrac(o.pts, k.pts, U, V) >= 0.9) { o.open = true; break; }
    }
  }
  // Cap vertices: one per cap point and side (positive normal -n, negative normal +n), created lazily.
  const capP = new Int32Array(M + EXTRA).fill(-1), capN = new Int32Array(M + EXTRA).fill(-1);
  // Cap UVs are planar and normalised per outer loop: uv = (p - loop centre) / loop radius, so |uv| ~ 0 at the core
  // and ~ 1 at the rim (affine in position, so interior fragments interpolate it exactly; the cap shader uses it).
  // The centre is the loop's area centroid (vertex mean when that falls outside a concave loop): the cap shader puts
  // the bone there.
  let cu = 0, cv = 0, ir = 1;
  const setLoop = (pts) => {
    let mu = 0, mv = 0; for (const p of pts) { mu += U[p]; mv += V[p]; } mu /= pts.length; mv /= pts.length;
    let a2 = 0, au = 0, av = 0;
    for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) {
      const uj = U[pts[j]] - mu, vj = V[pts[j]] - mv, ui = U[pts[i]] - mu, vi = V[pts[i]] - mv, c = uj * vi - ui * vj;
      a2 += c; au += (uj + ui) * c; av += (vj + vi) * c;
    }
    cu = mu; cv = mv;
    if (Math.abs(a2) > 1e-12) {
      const tu = mu + au / (3 * a2), tv = mv + av / (3 * a2);
      if (pointInLoop(tu, tv, pts, U, V)) { cu = tu; cv = tv; }
    }
    let r = 1e-6; for (const p of pts) r = Math.max(r, Math.hypot(U[p] - cu, V[p] - cv)); ir = uvScale / r;
  };
  // inner loops: tag (tissue) and element of the loop being capped (-1 / 0 for body loops)
  let tagS = -1, elS = 0;
  const capLen = (i) => (tagS >= 0 ? 2 + 2 * (1 + tagS) + Math.min(0.999, (E ? E[i] : 0) / 0.05) : (E ? 2 + E[i] : 1));
  const cvP = (i) => {
    if (capP[i] >= 0) return capP[i];
    if (_capK === 2) inn.capPt[i] = 1;
    const s = capLen(i);
    return (capP[i] = SP.addVertex(CP.x[i], CP.y[i], CP.z[i], -nx * s, -ny * s, -nz * s, (U[i] - cu) * ir, (V[i] - cv) * ir, CP.part[i], -1, i, elS));
  };
  const cvN = (i) => {
    if (capN[i] >= 0) return capN[i];
    if (_capK === 2) inn.capPt[i] = 1;
    const s = capLen(i);
    return (capN[i] = SN.addVertex(CP.x[i], CP.y[i], CP.z[i], nx * s, ny * s, nz * s, (U[i] - cu) * ir, (V[i] - cv) * ir, CP.part[i], -1, i, elS));
  };
  // Steiner points of an outer loop (capDist), single-point "holes" for earcut, each with its distance to the rim
  // (outer + hole edges): an inset ring at depth `dIn` along the rim (so the rim band interpolates 0 -> dIn and the
  // shader's skin / fat iso-lines follow the outline) + a coarse grid inside it
  let steinerLeft = STEINER_ALL;
  const ox = -nx * pd, oy = -ny * pd, oz = -nz * pd;          // plane origin (u, v) = (0, 0)
  const addSteiner = (o, ids, holeIdx) => {
    // inner loops: plain earcut, never Steiner points (earcut + Steiner points can overlap triangles on near-straight
    // rims; inner pieces must stay closed). Their rim distance is 0; the cap shader has the planar |uv| (0 core..1 rim)
    if (!o.inner) addSteiner0(o, ids, holeIdx);
  };
  const addSteiner0 = (o, ids, holeIdx) => {
    if (!E || steinerLeft <= 0) return;
    let u0 = Infinity, u1 = -Infinity, v0 = Infinity, v1 = -Infinity;
    for (const p of o.pts) { u0 = Math.min(u0, U[p]); u1 = Math.max(u1, U[p]); v0 = Math.min(v0, V[p]); v1 = Math.max(v1, V[p]); }
    const h = Math.max(Math.sqrt(o.area / 18), 1e-4);
    const dIn = Math.min(Math.max((uvScale / ir) * 0.15, 0.006), 0.026);
    const part = CP.part[o.pts[0]];
    let added = 0, ring = 0;
    const tryPoint = (u, v, minE) => {
      if (!pointInLoop(u, v, o.pts, U, V)) return false;
      for (const hl of o.holes) if (pointInLoop(u, v, hl.pts, U, V)) return false;
      let e = edgeDist(u, v, o.pts, U, V);
      for (const hl of o.holes) e = Math.min(e, edgeDist(u, v, hl.pts, U, V));
      if (e < minE) return false;
      const c = CP.id(ox + u * ux + v * vx, oy + u * uy + v * vy, oz + u * uz + v * vz, part);
      if (c >= U.length || c < M) return false;
      U[c] = u; V[c] = v; E[c] = e;
      holeIdx.push(ids.length); ids.push(c);
      added++; steinerLeft--;
      return true;
    };
    // inset ring: samples along the rim (arc length), pushed inward (CCW loop: interior on the left)
    const P = o.pts, np = P.length;
    let per = 0;
    for (let i = 0, j = np - 1; i < np; j = i++) per += Math.hypot(U[P[i]] - U[P[j]], V[P[i]] - V[P[j]]);
    const step = Math.max(dIn * 1.2, per / STEINER_RING);
    let acc = step * 0.5;
    for (let i = 0, j = np - 1; i < np && ring < STEINER_RING && steinerLeft > 0; j = i++) {
      const ax = U[P[j]], ay = V[P[j]], dx = U[P[i]] - ax, dy = V[P[i]] - ay, L = Math.hypot(dx, dy);
      if (L <= 0) continue;
      while (acc <= L && ring < STEINER_RING && steinerLeft > 0) {
        const t = acc / L;
        if (tryPoint(ax + dx * t - dy / L * dIn, ay + dy * t + dx / L * dIn, dIn * 0.6)) ring++;
        acc += step;
      }
      acc -= L;
    }
    const before = added;
    for (let u = u0 + h * 0.5; u < u1 && added - before < STEINER_LOOP && steinerLeft > 0; u += h) {
      for (let v = v0 + h * 0.5; v < v1 && added - before < STEINER_LOOP && steinerLeft > 0; v += h) tryPoint(u, v, Math.max(h * 0.35, dIn * 1.5));
    }
    if (!added && steinerLeft > 0) tryPoint(cu, cv, 1e-5);
  };
  let tris = 0;
  const emit = (a, b, c) => {
    // orient CCW in (u,v) (= normal -n for the positive cap)
    const cr = (U[b] - U[a]) * (V[c] - V[a]) - (V[b] - V[a]) * (U[c] - U[a]);
    if (cr < 0) { const t = b; b = c; c = t; }
    SP.addTri(cvP(a), cvP(b), cvP(c), capMat, _capK);
    SN.addTri(cvN(a), cvN(c), cvN(b), capMat, _capK);
    tris++;
  };
  // inner loop bookkeeping: tag / element for the cap vertices, cap points to offset, debug record
  const beginLoop = (L) => {
    if (!inn) return;
    if (L.inner) {
      tagS = L.tag; elS = L.elem; _capK = 2;
      if (!inn.capPt) inn.capPt = new Uint8Array(M + EXTRA);
    } else { tagS = -1; elS = 0; _capK = 1; }
  };
  const endLoop = (L, t0) => {
    if (!inn) return;
    inn.tags.push(L.inner ? 1 + L.tag : 0); inn.elements.push(L.inner ? L.elem : -1); inn.tris.push(tris - t0);
    tagS = -1; elS = 0; _capK = 1;
  };
  const tri2 = (ids, holeIdx, steiner) => {
    const flat = new Float64Array(ids.length * 2);
    for (let i = 0; i < ids.length; i++) { flat[i * 2] = U[ids[i]]; flat[i * 2 + 1] = V[ids[i]]; }
    let tri = null;
    try { tri = earcut(flat, holeIdx.length ? holeIdx : null, 2); } catch (e) { tri = null; }
    const expect = ids.length - 2 + 2 * holeIdx.length;
    if (!(tri && tri.length / 3 >= Math.max(1, expect - 2 - holeIdx.length * 2))) return null;
    // with Steiner points: Delaunay edge flips (rim edges fixed) turn earcut's slivers into well-shaped triangles,
    // so the interpolated rim distance follows the outline
    if (steiner) delaunayFlips(tri, flat, ids.length, holeIdx, steiner);
    return tri;
  };
  for (const o of outers) {
    if (o.open) continue;
    setLoop(o.pts);
    const t0 = tris;
    beginLoop(o);
    let ids = o.pts.slice();
    let holeIdx = [];
    for (const h of o.holes) { holeIdx.push(ids.length); for (const p of h.pts) ids.push(p); }
    const base = ids.length, baseHoles = holeIdx.length;
    addSteiner(o, ids, holeIdx);
    let tri = tri2(ids, holeIdx, ids.length > base ? base : 0);
    if (!tri && ids.length > base) { ids = ids.slice(0, base); holeIdx = holeIdx.slice(0, baseHoles); tri = tri2(ids, holeIdx, 0); }
    if (tri) {
      for (let k = 0; k < tri.length; k += 3) emit(ids[tri[k]], ids[tri[k + 1]], ids[tri[k + 2]]);
    } else {
      fanCap(o.pts, U, V, E, nx, ny, nz, uvScale, capMat, cvP, cvN, (t) => { tris += t; });
      for (const h of o.holes) fanCap(h.pts, U, V, E, nx, ny, nz, uvScale, capMat, cvP, cvN, (t) => { tris += t; }, true);
    }
    if (inn) endLoop(o, t0);
  }
  // holes without an outer loop (inconsistent input): cap them on their own (reversed); holes of OPEN loops stay open
  for (const h of holes) {
    if (h.owner) continue;
    setLoop(h.pts);
    const t0 = tris;
    beginLoop(h);
    fanCap(h.pts, U, V, E, nx, ny, nz, uvScale, capMat, cvP, cvN, (t) => { tris += t; }, true);
    if (inn) endLoop(h, t0);
  }
  if (opts.debugLoops) opts.debugLoops.push(...loops.map((L) => (inn ? { mat: L.mat, area: +L.area.toFixed(5), n: L.pts.length, open: L.open, hole: L.area < 0, inner: L.inner, elem: L.elem, tag: L.tag, stray: L.stray }
    : { mat: L.mat, area: +L.area.toFixed(5), n: L.pts.length, open: L.open, hole: L.area < 0 })));
  return { loops: loops.length, tris };
}

/** Robust fallback: fan from the loop centroid (new centre vertex on both sides). */
function fanCap(pts, U, V, E, nx, ny, nz, uvScale, capMat, cvP, cvN, add, reversed = false) {
  let cx = 0, cy = 0, cz = 0;
  for (const p of pts) { cx += CP.x[p]; cy += CP.y[p]; cz += CP.z[p]; }
  cx /= pts.length; cy /= pts.length; cz /= pts.length;
  const c = CP.id(cx, cy, cz, CP.part[pts[0]]);
  if (c >= U.length) return;            // out of fallback room (pathological input): leave this loop open
  const s = pts.length;
  let su = 0, sv = 0; for (const p of pts) { su += U[p]; sv += V[p]; }
  U[c] = su / s; V[c] = sv / s;
  if (E) E[c] = edgeDist(U[c], V[c], pts, U, V);
  let t = 0;
  for (let i = 0; i < pts.length; i++) {
    const a = pts[i], b = pts[(i + 1) % pts.length];
    if (a === b) continue;
    if (!reversed) { SP.addTri(cvP(c), cvP(a), cvP(b), capMat, _capK); SN.addTri(cvN(c), cvN(b), cvN(a), capMat, _capK); }
    else { SP.addTri(cvP(c), cvP(b), cvP(a), capMat, _capK); SN.addTri(cvN(c), cvN(a), cvN(b), capMat, _capK); }
    t++;
  }
  add(t);
}

/**
 * Lawson edge flips towards a constrained Delaunay triangulation, in place. tri: earcut output (local indices into
 * flat [x, y, ...]); the polygon edges (outer loop 0..holeIdx[0]-1 and each multi-point hole) are fixed; points from
 * `steinerFrom` on are free Steiner points.
 */
function delaunayFlips(tri, flat, nv, holeIdx, steinerFrom) {
  const nt = (tri.length / 3) | 0;
  const X = (i) => flat[i * 2], Y = (i) => flat[i * 2 + 1];
  const orient = (a, b, c) => (X(b) - X(a)) * (Y(c) - Y(a)) - (Y(b) - Y(a)) * (X(c) - X(a));
  for (let t = 0; t < nt; t++) if (orient(tri[t * 3], tri[t * 3 + 1], tri[t * 3 + 2]) < 0) { const k = tri[t * 3 + 1]; tri[t * 3 + 1] = tri[t * 3 + 2]; tri[t * 3 + 2] = k; }
  const key = (a, b) => (a < b ? a * nv + b : b * nv + a);
  const fixed = new Set();
  const ringEnd = [];                                          // polygon rings: [start, end)
  let s0 = 0;
  for (const h of holeIdx) { if (h >= steinerFrom) break; ringEnd.push([s0, h]); s0 = h; }
  ringEnd.push([s0, Math.min(steinerFrom, holeIdx.find((h) => h >= steinerFrom) ?? steinerFrom)]);
  for (const [a, b] of ringEnd) for (let i = a; i < b; i++) fixed.add(key(i, i + 1 < b ? i + 1 : a));
  const E = new Map();                                         // edge -> [t0, t1]
  const add = (a, b, t) => { const k = key(a, b), e = E.get(k); if (!e) E.set(k, [t, -1]); else if (e[0] < 0) e[0] = t; else e[1] = t; };
  const repl = (a, b, from, to) => { const e = E.get(key(a, b)); if (!e) return; if (e[0] === from) e[0] = to; else if (e[1] === from) e[1] = to; };
  for (let t = 0; t < nt; t++) { const a = tri[t * 3], b = tri[t * 3 + 1], c = tri[t * 3 + 2]; add(a, b, t); add(b, c, t); add(c, a, t); }
  const stack = [...E.keys()];
  let guard = nt * 40;
  while (stack.length && guard-- > 0) {
    const k = stack.pop();
    if (fixed.has(k)) continue;
    const e = E.get(k);
    if (!e || e[0] < 0 || e[1] < 0) continue;
    const ea = Math.floor(k / nv), eb = k - ea * nv;
    // t0 = (p, q, c) and t1 = (q, p, d), both CCW
    let t0 = e[0], t1 = e[1], r = 0;
    for (; r < 3; r++) { const p = tri[t0 * 3 + r], q = tri[t0 * 3 + (r + 1) % 3]; if ((p === ea && q === eb) || (p === eb && q === ea)) break; }
    if (r === 3) continue;
    const p = tri[t0 * 3 + r], q = tri[t0 * 3 + (r + 1) % 3], c = tri[t0 * 3 + (r + 2) % 3];
    let d = -1;
    for (let j = 0; j < 3; j++) { const v = tri[t1 * 3 + j]; if (v !== p && v !== q) { d = v; break; } }
    if (d < 0) continue;
    // in-circle of (p, q, c) for d
    const adx = X(p) - X(d), ady = Y(p) - Y(d), bdx = X(q) - X(d), bdy = Y(q) - Y(d), cdx = X(c) - X(d), cdy = Y(c) - Y(d);
    const det = (adx * adx + ady * ady) * (bdx * cdy - cdx * bdy) - (bdx * bdx + bdy * bdy) * (adx * cdy - cdx * ady) + (cdx * cdx + cdy * cdy) * (adx * bdy - bdx * ady);
    const sc = adx * adx + ady * ady + bdx * bdx + bdy * bdy + cdx * cdx + cdy * cdy;
    if (!(det > 1e-9 * sc * sc)) continue;
    if (orient(p, d, c) <= 0 || orient(d, q, c) <= 0) continue;   // non-convex quad (numerics): keep
    tri[t0 * 3] = p; tri[t0 * 3 + 1] = d; tri[t0 * 3 + 2] = c;
    tri[t1 * 3] = d; tri[t1 * 3 + 1] = q; tri[t1 * 3 + 2] = c;
    E.delete(k);
    E.set(key(c, d), [t0, t1]);
    repl(q, c, t0, t1); repl(p, d, t1, t0);
    stack.push(key(p, d), key(d, q), key(q, c), key(c, p));
  }
}

/** Fraction of the points of loop `a` (up to 16 samples) inside loop `b`: overlapping loops (an arm pressed into the
 *  torso) are not "contained". */
function insideFrac(a, b, U, V) {
  const n = a.length, step = Math.max(1, Math.floor(n / 16));
  let k = 0, m = 0;
  for (let i = 0; i < n; i += step) { m++; if (pointInLoop(U[a[i]], V[a[i]], b, U, V)) k++; }
  return m ? k / m : 0;
}

/** Distance from (x, y) to the closed polyline pts (plane coordinates). */
function edgeDist(x, y, pts, U, V) {
  let best = Infinity;
  for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) {
    const ax = U[pts[j]], ay = V[pts[j]], bx = U[pts[i]] - ax, by = V[pts[i]] - ay, px = x - ax, py = y - ay;
    const L = bx * bx + by * by;
    const t = L > 0 ? Math.min(1, Math.max(0, (px * bx + py * by) / L)) : 0;
    const dx = px - bx * t, dy = py - by * t, d = dx * dx + dy * dy;
    if (d < best) best = d;
  }
  return Math.sqrt(best);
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

function splitComponents(S, side, out, res, minVol, merge, weldCount, capCount, inn) {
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
  // 'inner' role: a component is inner when every triangle is an inner-group triangle or an inner cap; inner components
  // touching a stray loop are dropped
  let isInner = null, isStray = null;
  if (inn) {
    isInner = new Uint8Array(nc).fill(1); isStray = new Uint8Array(nc);
    const Mt0 = S.mat.a, Cf0 = S.capFlag.a, im = inn.mat;
    for (let t = 0; t < nt; t++) {
      const f = Cf0[t];
      if (f === 2 || (f === 0 && Mt0[t] < im.length && im[Mt0[t]])) continue;
      isInner[comp[I[t * 3]]] = 0;
    }
    if (inn.stray) {
      const st = inn.stray, Cs = S.cap.a;
      for (let i = 0; i < nv; i++) { const c = Cs[i]; if (c >= 0 && c < st.length && st[c]) isStray[comp[i]] = 1; }
    }
  }
  // merge small components whose bounds sit inside a bigger component's bounds (eyes, teeth, inner parts)
  const target = new Int32Array(nc); for (let c = 0; c < nc; c++) target[c] = c;
  if (merge && nc > 1) {
    for (let c = 0; c < nc; c++) {
      if (isInner && isInner[c]) continue;                        // inner anatomy: never merged
      let best = -1, bestVol = Infinity;
      const sizeC = (bmax[c * 3] - bmin[c * 3]) + (bmax[c * 3 + 1] - bmin[c * 3 + 1]) + (bmax[c * 3 + 2] - bmin[c * 3 + 2]);
      for (let o = 0; o < nc; o++) {
        if (o === c || (isInner && isInner[o])) continue;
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
  // 'inner': the inward-facing surface of a hollow element (cranium cavity, negative volume) joins the smallest outer
  // surface of the SAME element that encloses its bounds (always, independent of mergeContained)
  if (isInner && nc > 1) {
    let el0 = null;
    for (let c = 0; c < nc; c++) {
      if (!isInner[c] || !(vol[c] < 0)) continue;
      if (!el0) { el0 = new Int32Array(nc).fill(-1); for (let i = nv - 1; i >= 0; i--) el0[comp[i]] = S.elem.a[i]; }
      let best = -1, bestVol = Infinity;
      for (let o = 0; o < nc; o++) {
        if (o === c || !isInner[o] || !(vol[o] > 0) || el0[o] !== el0[c] || target[o] !== o) continue;
        let inside = true;
        for (let k = 0; k < 3 && inside; k++) inside = bmin[c * 3 + k] >= bmin[o * 3 + k] - 1e-4 && bmax[c * 3 + k] <= bmax[o * 3 + k] + 1e-4;
        if (inside && vol[o] < bestVol) { best = o; bestVol = vol[o]; }
      }
      if (best >= 0) target[c] = best;
    }
  }
  // final component ids
  const fin = new Int32Array(nc).fill(-1); let nf = 0;
  const fT = [], fV = [], fVol = [];
  for (let c = 0; c < nc; c++) { const t = target[c]; if (fin[t] < 0) { fin[t] = nf++; fT.push(0); fV.push(0); fVol.push(0); } }
  for (let c = 0; c < nc; c++) { const f = fin[target[c]]; fT[f] += ct[c]; fV[f] += cv[c]; fVol[f] += vol[c]; }
  // reject tiny
  const keep = new Int32Array(nf).fill(-1); const comps = [];
  let fInner = null;
  if (inn) {
    fInner = new Uint8Array(nf);   // 1 inner, 2 inner + stray (dropped)
    for (let c = 0; c < nc; c++) if (target[c] === c && isInner[c]) fInner[fin[c]] = isStray[c] ? 2 : 1;
  }
  for (let f = 0; f < nf; f++) {
    if (fInner && fInner[f] === 2) { res.strayDropped = (res.strayDropped || 0) + 1; continue; }
    if (fT[f] < 4 || Math.abs(fVol[f]) < minVol) { res.rejected++; continue; }
    keep[f] = comps.length;
    const cc = { side, verts: fV[f], tris: fT[f], volume: Math.abs(fVol[f]), capTris: 0 };
    if (fInner) cc.inner = fInner[f] === 1;
    comps.push(cc);
  }
  if (!comps.length) return;
  // allocate component arrays (inner anatomy: ~100 small components per cut => views into a few shared buffers)
  const vi = new Int32Array(comps.length), ti = new Int32Array(comps.length);
  let iv = 0, it = 0, fb = null, ub = null, hb = null, bb = null, sb = null, fo = 0, uo = 0, ho = 0, bo = 0;
  if (fInner) {
    for (const c of comps) if (c.inner) { iv += c.verts; it += c.tris; }
    if (iv) { fb = new Float32Array(iv * 8); ub = new Uint32Array(it * 6); hb = new Uint16Array(it + iv); bb = new Uint8Array(iv); sb = true; }
  }
  for (const c of comps) {
    if (sb && c.inner) {
      const v = c.verts, t = c.tris;
      c.positions = fb.subarray(fo, fo += v * 3); c.normals = fb.subarray(fo, fo += v * 3); c.uvs = fb.subarray(fo, fo += v * 2);
      c.parts = bb.subarray(bo, bo += v); c.indices = ub.subarray(uo, uo += t * 3); c._tri = ub.subarray(uo, uo += t * 3);
      c._mat = hb.subarray(ho, ho += t); c.elementOf = hb.subarray(ho, ho += v);
    } else {
      c.positions = new Float32Array(c.verts * 3); c.normals = new Float32Array(c.verts * 3); c.uvs = new Float32Array(c.verts * 2);
      c.parts = new Uint8Array(c.verts); c.indices = new Uint32Array(c.tris * 3);
      c._mat = new Uint16Array(c.tris); c._tri = new Uint32Array(c.tris * 3);
    }
    c.min = [Infinity, Infinity, Infinity]; c.max = [-Infinity, -Infinity, -Infinity];
  }
  const cOf = (i) => keep[fin[target[comp[i]]]];
  const Np = S.nrm.a, Up = S.uv.a, Pt = S.part.a;
  for (let i = 0; i < nv; i++) {
    const k = cOf(i);
    if (k < 0) { _newIdx[i] = -1; continue; }
    const c = comps[k], j = vi[k]++;
    _newIdx[i] = j;
    for (let a = 0; a < 3; a++) {
      const x = Pp[i * 3 + a];
      c.positions[j * 3 + a] = x; c.normals[j * 3 + a] = Np[i * 3 + a];
      if (x < c.min[a]) c.min[a] = x; if (x > c.max[a]) c.max[a] = x;
    }
    c.uvs[j * 2] = Up[i * 2]; c.uvs[j * 2 + 1] = Up[i * 2 + 1]; c.parts[j] = Pt[i];
    if (c.elementOf) c.elementOf[j] = S.elem.a[i];
  }
  const Mt = S.mat.a, Cf = S.capFlag.a;
  for (let t = 0; t < nt; t++) {
    const k = cOf(I[t * 3]);
    if (k < 0) continue;
    const c = comps[k], j = ti[k]++;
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
    if (c.inner) {
      // inner: the hull is only needed for the few pieces that get a collider (spilled organs) => computed on first read
      let hp = null;
      Object.defineProperty(c, 'hullPoints', { enumerable: true, configurable: true, get() { return hp || (hp = hullPoints(Pc, c.verts)); } });
      c.elements = elementsOf(c.elementOf);
    } else c.hullPoints = hullPoints(Pc, c.verts);
    out.push(c);
  }
}

function elementsOf(E) {
  let last = -1, out = [];
  for (let i = 0; i < E.length; i++) { const e = E[i]; if (e !== last) { last = e; if (out.indexOf(e) < 0) out.push(e); } }
  return out.length > 1 ? out.sort((a, b) => a - b) : out;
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
  if (list.every((c) => c.elementOf)) {          // 'inner' components keep their per-vertex element ids
    out.inner = list.every((c) => c.inner); out.elementOf = new Uint16Array(nv);
    let o = 0; for (const c of list) { out.elementOf.set(c.elementOf, o); o += c.verts; }
    out.elements = [...new Set(out.elementOf)].sort((x, y) => x - y);
  }
  return out;
}
