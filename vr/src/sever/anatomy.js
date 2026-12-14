// Procedural human anatomy (skeleton, organs, vessels) fitted to one avatar preset, as pure data (no three.js).
//
// buildAnatomy(asset, detail) reads the rig of a CharAsset (src/char/avatar/assets.js) in BIND space -- bone heads /
// tails, the 17 body-part capsules (partSeg), eye and mouth landmarks -- and the LOD0 body surface (skin + cloth +
// face; the hair cards and the teeth / tongue are ignored) and returns one indexed triangle mesh made of closed,
// outward-oriented 2-manifold ELEMENTS (a bone, an organ, a vessel trunk). Every element is rigidly bound to ONE rig
// bone (no weights) and tagged with a tissue id, so a cut pipeline can pose it with one matrix per element and slice it
// together with the skin (gore design 2.3, package G2; integration into the cut pipeline is G4).
//
// Fitting: the element layout follows the rig joints and a measured body map (horizontal slices of the body surface
// around the trunk / neck / head axis, ray-cast at 24 angles per level). Every vertex of the trunk and the head is
// finally pulled inside that map with a margin, limb elements inside their part capsules, so no element pokes through
// the skin of any of the 9 presets (verified against the real meshes in tests/unit/anatomy.test.mjs).
//
// Deterministic (no random numbers, fixed iteration order): two builds of the same preset are byte-identical.

export const TISSUE = Object.freeze({ BONE: 0, CARTILAGE: 1, BRAIN: 2, HEART: 3, LUNG: 4, LIVER: 5, STOMACH: 6, GUT: 7, KIDNEY: 8, VESSEL: 9, EYE: 10 });
export const TISSUE_NAMES = Object.freeze(['bone', 'cartilage', 'brain', 'heart', 'lung', 'liver', 'stomach', 'gut', 'kidney', 'vessel', 'eye']);
/** Budgets of the design (2.3): triangles / vertices per detail level. */
export const ANATOMY_BUDGET = Object.freeze({ A: { tris: 4200, verts: 3400 }, B: { tris: 1200, verts: 1200 } });

// ------------------------------------------------------------------------------------------------ vector helpers
const add = (a, b) => [a[0] + b[0], a[1] + b[1], a[2] + b[2]];
const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
const mul = (a, s) => [a[0] * s, a[1] * s, a[2] * s];
const madd = (a, b, s) => [a[0] + b[0] * s, a[1] + b[1] * s, a[2] + b[2] * s];
const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
const len = (a) => Math.hypot(a[0], a[1], a[2]);
const norm = (a) => { const l = len(a) || 1; return [a[0] / l, a[1] / l, a[2] / l]; };
const lerp = (a, b, t) => [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t];
const clamp = (x, a, b) => (x < a ? a : x > b ? b : x);
const ortho = (v, axis) => norm(madd(v, axis, -dot(v, axis)));     // v made perpendicular to the unit axis
const X = [1, 0, 0], Y = [0, 1, 0], Z = [0, 0, 1];

/** Catmull-Rom resampling of a control polyline into n points (endpoints kept). */
function spline(ctrl, n) {
  const out = [], m = ctrl.length - 1;
  for (let i = 0; i < n; i++) {
    const t = (i / (n - 1)) * m, k = Math.min(m - 1, Math.floor(t)), f = t - k;
    const p0 = ctrl[Math.max(0, k - 1)], p1 = ctrl[k], p2 = ctrl[k + 1], p3 = ctrl[Math.min(m, k + 2)];
    const f2 = f * f, f3 = f2 * f;
    const c = (j) => 0.5 * (2 * p1[j] + (-p0[j] + p2[j]) * f + (2 * p0[j] - 5 * p1[j] + 4 * p2[j] - p3[j]) * f2 + (-p0[j] + 3 * p1[j] - 3 * p2[j] + p3[j]) * f3);
    out.push([c(0), c(1), c(2)]);
  }
  return out;
}

/** Parallel-transport frames along a polyline: [{t, u, w}] with u starting perpendicular to t toward `ref`. */
function frames(path, ref) {
  const n = path.length, out = [];
  let u = null;
  for (let i = 0; i < n; i++) {
    const a = path[Math.max(0, i - 1)], b = path[Math.min(n - 1, i + 1)];
    const t = norm(sub(b, a));
    if (!u) { u = ortho(ref, t); if (!(len(u) > 0.5) || !Number.isFinite(u[0])) u = ortho(Math.abs(t[1]) < 0.9 ? Y : X, t); } else u = ortho(u, t);
    out.push({ t, u, w: cross(t, u) });
  }
  return out;
}

// profiles (unit, in the (u, w) plane of a station)
const CIRC = (n, phase = 0) => Array.from({ length: n }, (_, k) => { const a = phase + (k / n) * Math.PI * 2; return [Math.cos(a), Math.sin(a)]; });
const P4 = CIRC(4), P4R = CIRC(4, Math.PI / 4), P5 = CIRC(5), P6 = CIRC(6), P8 = CIRC(8);
// vertebra in the transverse plane: u = lateral, w = front (+) / back (-): body in front, transverse and spinous processes
const VERTEBRA = (spin) => [[0, 1], [0.78, 0.62], [1.25, -0.05], [0.42, -0.5], [0, -spin], [-0.42, -0.5], [-1.25, -0.05], [-0.78, 0.62]];

// ------------------------------------------------------------------------------------------------ mesh builder
class Builder {
  constructor() { this.P = []; this.V = []; this.I = []; this.els = []; this.cur = null; }
  begin(name, tissue, bone, part, spill = false) {
    this.cur = { name, tissue, bone, part, spill, v0: this.P.length / 3, i0: this.I.length, comps: [] };
    return this;
  }
  /** Adds a vertex (absolute index returned). */
  vert(p, v) { this.P.push(p[0], p[1], p[2]); this.V.push(v); return this.P.length / 3 - 1; }
  tri(a, b, c) { this.I.push(a, b, c); }
  /** Starts a closed component of the current element; sign +1 = solid (outward), -1 = cavity (inward, shells). */
  comp(sign = 1) { this.cur.comps.push({ i0: this.I.length, sign }); }
  /** Rings (arrays of points, same length) lofted into a closed tube; caps 'fan' (centre vertex) or 'flat'. */
  loft(rings, cap = 'fan', sign = 1) {
    this.comp(sign);
    const S = rings.length, n = rings[0].length, base = this.P.length / 3;
    for (let s = 0; s < S; s++) for (let k = 0; k < n; k++) this.vert(rings[s][k], s / (S - 1));
    for (let s = 0; s < S - 1; s++) {
      for (let k = 0; k < n; k++) {
        const a = base + s * n + k, b = base + s * n + ((k + 1) % n), c = a + n, d = b + n;
        this.tri(a, b, d); this.tri(a, d, c);
      }
    }
    const last = base + (S - 1) * n;
    if (cap === 'flat') {
      for (let k = 1; k < n - 1; k++) { this.tri(base, base + k + 1, base + k); this.tri(last, last + k, last + k + 1); }
    } else {
      const c0 = this.vert(centroid(rings[0]), 0), c1 = this.vert(centroid(rings[S - 1]), 1);
      for (let k = 0; k < n; k++) { const k1 = (k + 1) % n; this.tri(c0, base + k1, base + k); this.tri(c1, last + k, last + k1); }
    }
  }
  /** UV-sphere style ellipsoid with poles on the `ay` axis; deform(p, l, i) may move each vertex (l = local unit dir). */
  ellipsoid(c, ax, ay, az, rx, ry, rz, nLat, nLon, deform = null, sign = 1) {
    this.comp(sign);
    const base = this.P.length / 3;
    const put = (lx, ly, lz, v) => {
      let p = [c[0] + ax[0] * lx * rx + ay[0] * ly * ry + az[0] * lz * rz, c[1] + ax[1] * lx * rx + ay[1] * ly * ry + az[1] * lz * rz, c[2] + ax[2] * lx * rx + ay[2] * ly * ry + az[2] * lz * rz];
      if (deform) p = deform(p, [lx, ly, lz]) || p;
      return this.vert(p, v);
    };
    const s0 = put(0, -1, 0, 0);
    for (let j = 1; j < nLat; j++) {
      const ph = -Math.PI / 2 + (Math.PI * j) / nLat, cp = Math.cos(ph), sp = Math.sin(ph);
      for (let k = 0; k < nLon; k++) { const th = (Math.PI * 2 * k) / nLon; put(cp * Math.cos(th), sp, cp * Math.sin(th), j / nLat); }
    }
    const s1 = put(0, 1, 0, 1);
    const ring = (j, k) => base + 1 + (j - 1) * nLon + (k % nLon);
    for (let k = 0; k < nLon; k++) this.tri(s0, ring(1, k), ring(1, k + 1));
    for (let j = 1; j < nLat - 1; j++) for (let k = 0; k < nLon; k++) { this.tri(ring(j, k), ring(j + 1, k), ring(j + 1, k + 1)); this.tri(ring(j, k), ring(j + 1, k + 1), ring(j, k + 1)); }
    for (let k = 0; k < nLon; k++) this.tri(s1, ring(nLat - 1, k + 1), ring(nLat - 1, k));
  }
  /** Ends the element: applies the fit functions (p -> p) to its vertices, then orients every component. */
  end(fits = []) {
    const e = this.cur, P = this.P, v1 = P.length / 3;
    for (let v = e.v0; v < v1; v++) {
      let p = [P[v * 3], P[v * 3 + 1], P[v * 3 + 2]];
      for (const f of fits) p = f(p) || p;
      P[v * 3] = p[0]; P[v * 3 + 1] = p[1]; P[v * 3 + 2] = p[2];
    }
    const I = this.I, i1 = I.length;
    e.comps.forEach((c, ci) => {
      c.i1 = ci + 1 < e.comps.length ? e.comps[ci + 1].i0 : i1;
      const vol = volumeOf(P, I, c.i0, c.i1);
      if (Math.sign(vol) !== c.sign) for (let i = c.i0; i < c.i1; i += 3) { const t = I[i + 1]; I[i + 1] = I[i + 2]; I[i + 2] = t; }
    });
    e.v1 = v1; e.i1 = i1;
    this.els.push(e); this.cur = null;
    return e;
  }
}

const centroid = (pts) => { const c = [0, 0, 0]; for (const p of pts) { c[0] += p[0]; c[1] += p[1]; c[2] += p[2]; } return mul(c, 1 / pts.length); };

function volumeOf(P, I, i0, i1) {
  let v = 0;
  for (let i = i0; i < i1; i += 3) {
    const a = I[i] * 3, b = I[i + 1] * 3, c = I[i + 2] * 3;
    v += P[a] * (P[b + 1] * P[c + 2] - P[b + 2] * P[c + 1]) - P[a + 1] * (P[b] * P[c + 2] - P[b + 2] * P[c]) + P[a + 2] * (P[b] * P[c + 1] - P[b + 1] * P[c]);
  }
  return v / 6;
}

// ------------------------------------------------------------------------------------------------ rig landmarks
function rigOf(asset) {
  const I = asset.idx, H = asset.head, T = asset.tail;
  const hd = (n) => [H[I[n] * 3], H[I[n] * 3 + 1], H[I[n] * 3 + 2]];
  const tl = (n) => [T[I[n] * 3], T[I[n] * 3 + 1], T[I[n] * 3 + 2]];
  const height = asset.heightM || asset.info?.height || 1.72;
  const k = height / 1.72;
  const hipL = hd('LeftUpLeg'), hipR = hd('RightUpLeg');
  const yHip = (hipL[1] + hipR[1]) / 2, yNeck = hd('Neck')[1];
  const boneOf = (n, fb) => (I[n] !== undefined ? I[n] : I[fb]);
  const partOfBone = (b) => (asset.part ? asset.part[b] : 0);
  const eyeL = hd('LeftEye'), eyeR = hd('RightEye');
  const eyeMid = asset.eyeMid || lerp(eyeL, eyeR, 0.5);
  const mouth = asset.mouth || { zF: eyeMid[2] + 0.012 * k, yLo: eyeMid[1] - 0.085 * k, yHi: eyeMid[1] - 0.06 * k };
  return { I, hd, tl, k, height, hipL, hipR, yHip, yNeck, T: yNeck - yHip, boneOf, partOfBone, eyeL, eyeR, eyeMid, mouth, partSeg: asset.partSeg, head: H };
}

// ------------------------------------------------------------------------------------------------ body map
// Horizontal slices of the body surface every `dy` metres from below the hip joints to the top of the head; per slice
// the distance from the slice centre (x = 0, z = cz) to the INNERMOST surface hit at NA angles (0 = front +Z,
// pi/2 = the avatar's left +X).
const NA = 24;
const FAR_PART = [0, 0, 0, 0, 0, 0, 1, 1, 0, 1, 1, 0, 1, 1, 0, 1, 1];
const _maps = new WeakMap();                                    // asset -> body map (shared by detail A and B)

function surfaces(asset) {
  const out = [], g = asset.geo;
  if (!g) return out;
  for (const key of ['skin', 'cloth', 'face']) {
    const m = g[key]; if (!m || !m.attributes?.position || !m.index) continue;
    const pos = m.attributes.position.array, idx = m.index.array;
    // teeth and tongue (face uv.x >= 0.5) are not body surface; forearms, hands, shins and feet never reach the
    // trunk / head slices (the map only serves the trunk, the neck and the head)
    const n = pos.length / 3, skip = new Uint8Array(n), uv = key === 'face' ? m.attributes.uv?.array : null, pt = m.attributes._PART?.array;
    for (let v = 0; v < n; v++) if ((uv && uv[v * 2] >= 0.5) || (pt && FAR_PART[pt[v]])) skip[v] = 1;
    out.push({ pos, idx, skip });
  }
  return out;
}

function bodyMap(asset, R) {
  const k = R.k, y0 = R.yHip - 0.12 * k, dy = 0.01 * k;
  const y1 = R.height + 0.01, NL = Math.ceil((y1 - y0) / dy) + 1;
  const segs = Array.from({ length: NL }, () => []);
  let yTop = -Infinity;
  const ex = new Float64Array(6);
  for (const { pos, idx, skip } of surfaces(asset)) {
    for (let t = 0; t < idx.length; t += 3) {
      const a = idx[t], b = idx[t + 1], c = idx[t + 2];
      if (skip && (skip[a] || skip[b] || skip[c])) continue;
      const ya = pos[a * 3 + 1], yb = pos[b * 3 + 1], yc = pos[c * 3 + 1];
      if (Math.abs(pos[a * 3]) < 0.03 && ya > yTop) yTop = ya;
      const lo = ya < yb ? (ya < yc ? ya : yc) : (yb < yc ? yb : yc), hi = ya > yb ? (ya > yc ? ya : yc) : (yb > yc ? yb : yc);
      const L0 = Math.max(0, Math.ceil((lo - y0) / dy)), L1 = Math.min(NL - 1, Math.floor((hi - y0) / dy));
      if (L1 < L0) continue;
      const xa = pos[a * 3], za = pos[a * 3 + 2], xb = pos[b * 3], zb = pos[b * 3 + 2], xc = pos[c * 3], zc = pos[c * 3 + 2];
      for (let L = L0; L <= L1; L++) {
        const Yl = y0 + L * dy, da = ya - Yl, db = yb - Yl, dc = yc - Yl;
        let n = 0;
        if ((da < 0) !== (db < 0)) { const f = da / (da - db); ex[0] = xa + (xb - xa) * f; ex[1] = za + (zb - za) * f; n = 1; }
        if ((db < 0) !== (dc < 0)) { const f = db / (db - dc); ex[n * 2] = xb + (xc - xb) * f; ex[n * 2 + 1] = zb + (zc - zb) * f; n++; }
        if (n < 2 && (dc < 0) !== (da < 0)) { const f = dc / (dc - da); ex[n * 2] = xc + (xa - xc) * f; ex[n * 2 + 1] = zc + (za - zc) * f; n++; }
        if (n === 2) segs[L].push(ex[0], ex[1], ex[2], ex[3]);
      }
    }
  }
  // slice centres: start from the spine chain (+ an offset toward the belly), then centre between front and back hits
  const chain = ['Hips', 'Spine', 'Spine1', 'Spine2', 'Neck', 'Head'].map((n) => R.hd(n));
  const zGuess = (y) => {
    if (y <= chain[0][1]) return chain[0][2] + 0.05 * k;
    for (let i = 0; i < chain.length - 1; i++) {
      const a = chain[i], b = chain[i + 1];
      if (y <= b[1]) { const f = (y - a[1]) / Math.max(1e-6, b[1] - a[1]); return a[2] + (b[2] - a[2]) * f + (i < 3 ? 0.045 * k : 0.02 * k); }
    }
    return chain[5][2] + 0.02 * k;
  };
  const ray = (q, ox, oz, dx, dz) => {       // innermost hit distance from (ox, oz) along (dx, dz)
    let best = Infinity;
    for (let i = 0; i < q.length; i += 4) {
      const px = q[i] - ox, pz = q[i + 1] - oz, ex = q[i + 2] - q[i], ez = q[i + 3] - q[i + 1];
      const den = dx * ez - dz * ex;
      if (Math.abs(den) < 1e-12) continue;
      const t = (px * ez - pz * ex) / den, s = (px * dz - pz * dx) / den;
      if (t > 1e-5 && s >= 0 && s <= 1 && t < best) best = t;
    }
    return best;
  };
  const cz = new Float64Array(NL), rad = new Float64Array(NL * NA).fill(Infinity), has = new Uint8Array(NL);
  const DA = (Math.PI * 2) / NA, SN = new Float64Array(NA), CS = new Float64Array(NA);
  for (let a = 0; a < NA; a++) { SN[a] = Math.sin(a * DA); CS[a] = Math.cos(a * DA); }
  for (let L = 0; L < NL; L++) {
    const q = segs[L], y = y0 + L * dy, zs = zGuess(y);
    cz[L] = zs;
    if (q.length < 12) continue;
    const f = ray(q, 0, zs, 0, 1), b = ray(q, 0, zs, 0, -1);
    if (Number.isFinite(f) && Number.isFinite(b)) cz[L] = zs + (f - b) / 2;
    // every segment is tested only against the rays inside its angular span seen from the slice centre
    const c = cz[L], o = L * NA;
    for (let i = 0; i < q.length; i += 4) {
      const ax = q[i], az = q[i + 1] - c, bx = q[i + 2], bz = q[i + 3] - c;
      const t1 = Math.atan2(ax, az);
      let d = Math.atan2(bx, bz) - t1;
      if (d > Math.PI) d -= Math.PI * 2; else if (d < -Math.PI) d += Math.PI * 2;
      const lo = d >= 0 ? t1 : t1 + d, ks = Math.ceil((lo - 1e-9) / DA), ke = Math.floor((lo + Math.abs(d) + 1e-9) / DA);
      const ex = bx - ax, ez = bz - az;
      for (let kk = ks; kk <= ke; kk++) {
        const a = ((kk % NA) + NA) % NA, dx = SN[a], dz = CS[a];
        const den = dx * ez - dz * ex;
        if (Math.abs(den) < 1e-12) continue;
        const t = (ax * ez - az * ex) / den;
        if (t > 1e-5 && t < rad[o + a]) rad[o + a] = t;
      }
    }
    has[L] = 1;
  }
  // smoothed trunk profiles for the LAYOUT (front / back along x = 0, half width): median of +-4 slices, then a box
  // blur (cloth folds, hoods and collars must not bend the spine); the fit itself always uses the raw rays
  const raw = (a) => Array.from({ length: NL }, (_, L) => rad[L * NA + a]);
  const smooth = (arr) => {
    const med = arr.map((_, L) => { const w = []; for (let j = -4; j <= 4; j++) { const v = arr[clamp(L + j, 0, NL - 1)]; if (Number.isFinite(v)) w.push(v); } w.sort((x, y) => x - y); return w.length ? w[w.length >> 1] : Infinity; });
    return med.map((_, L) => { let s2 = 0, n = 0; for (let j = -3; j <= 3; j++) { const v = med[clamp(L + j, 0, NL - 1)]; if (Number.isFinite(v)) { s2 += v; n++; } } return n ? s2 / n : Infinity; });
  };
  const czS = Array.from(cz);
  const fr = smooth(raw(0)), bk = smooth(raw(NA / 2)), wl = smooth(raw(NA / 4)), wr = smooth(raw((3 * NA) / 4));
  const prof = { front: new Float64Array(NL), back: new Float64Array(NL), half: new Float64Array(NL) };
  for (let L = 0; L < NL; L++) {
    let s2 = 0, n = 0; for (let j = -3; j <= 3; j++) { s2 += czS[clamp(L + j, 0, NL - 1)]; n++; }
    const c = s2 / n;
    prof.front[L] = c + fr[L]; prof.back[L] = c - bk[L]; prof.half[L] = Math.min(wl[L], wr[L]);
  }
  return { y0, dy, NL, cz, rad, has, prof, yTop: Number.isFinite(yTop) ? yTop : R.height };
}

/** Map queries (conservative: min over the 2 nearest slices x 2 nearest angles). */
function mapAt(M, y) { const l = clamp((y - M.y0) / M.dy, 0, M.NL - 1); const L = Math.floor(l); return { L, f: l - L }; }
function mapCz(M, y) { const { L, f } = mapAt(M, y); const L1 = Math.min(M.NL - 1, L + 1); return M.cz[L] + (M.cz[L1] - M.cz[L]) * f; }
function mapR(M, y, th) {
  const { L } = mapAt(M, y), L1 = Math.min(M.NL - 1, L + 1);
  let a = ((th / (Math.PI * 2)) * NA) % NA; if (a < 0) a += NA;
  const A0 = Math.floor(a) % NA, A1 = (A0 + 1) % NA;
  return Math.min(M.rad[L * NA + A0], M.rad[L * NA + A1], M.rad[L1 * NA + A0], M.rad[L1 * NA + A1]);
}
/** Smoothed layout profile value (front / back z, half width) at height y. */
function profAt(M, key, y) { const { L, f } = mapAt(M, y); const L1 = Math.min(M.NL - 1, L + 1), a = M.prof[key][L], b = M.prof[key][L1]; return Number.isFinite(a) && Number.isFinite(b) ? a + (b - a) * f : Number.isFinite(a) ? a : b; }
/** Body surface point of slice y in direction th (front = 0, left = pi/2). */
function surfAt(M, y, th) { const r = mapR(M, y, th), c = mapCz(M, y); return [Math.sin(th) * r, y, c + Math.cos(th) * r]; }

// ------------------------------------------------------------------------------------------------ the generator
/**
 * Build the anatomy of one avatar preset.
 * @param asset CharAsset (or the same fields: idx, head, tail, part, partSeg, heightM, eyeMid, mouth, geo)
 * @param detail 'A' (LOD0 bodies, <= 4200 triangles) | 'B' (<= 1200 triangles)
 */
export function buildAnatomy(asset, detail = 'A') {
  const R = rigOf(asset), k = R.k, hi = detail !== 'B';
  let M = _maps.get(asset);
  if (!M) { M = bodyMap(asset, R); _maps.set(asset, M); }
  const B = new Builder();
  const vessels = [], boneSeg = [];
  const bone = (n, fb = 'Head') => R.boneOf(n, fb);
  const partOf = (b) => R.partOfBone(b);
  const yF = (f) => R.yHip + f * R.T;                         // trunk level: 0 = hip joints, 1 = base of the neck
  const fOf = (y) => (y - R.yHip) / R.T;
  // trunk measures at level y: front / back along x = 0, half width
  const front = (y) => profAt(M, 'front', y), back = (y) => profAt(M, 'back', y), halfW = (y) => profAt(M, 'half', y);
  // vertebral body centre line (z) and the inner front wall of the trunk
  const zSpine = (y) => { const b = back(y), d = front(y) - b; return b + clamp(0.24 * d, 0.05 * k, 0.075 * k); };
  const zFrontIn = (y) => front(y) - 0.024 * k;
  const zRel = (y, rel) => zSpine(y) + rel * (zFrontIn(y) - zSpine(y));
  // fit: pull a point inside the body map with margin m (trunk / neck / head)
  const fitBody = (m) => (p) => {
    const c = mapCz(M, p[1]), dx = p[0], dz = p[2] - c, r = Math.hypot(dx, dz);
    let y = Math.min(p[1], M.yTop - m);
    const lim = mapR(M, y, Math.atan2(dx, dz)) - m;
    if (Number.isFinite(lim) && r > lim) { const s = Math.max(0, lim) / (r || 1); return [dx * s, y, c + dz * s]; }
    return [p[0], y, p[2]];
  };
  // fit: inside the capsule of a part with margin m
  const capsule = (part) => {
    const o = part * 8, b = R.partSeg[o], h = [R.head[b * 3], R.head[b * 3 + 1], R.head[b * 3 + 2]];
    return { a: add(h, [R.partSeg[o + 1], R.partSeg[o + 2], R.partSeg[o + 3]]), b: add(h, [R.partSeg[o + 4], R.partSeg[o + 5], R.partSeg[o + 6]]), r: R.partSeg[o + 7] };
  };
  const fitCapsule = (part, m) => { const C = capsule(part); return (p) => {
    const ab = sub(C.b, C.a), t = clamp(dot(sub(p, C.a), ab) / Math.max(1e-9, dot(ab, ab)), 0, 1), q = madd(C.a, ab, t), d = sub(p, q), r = len(d), lim = C.r - m;
    return r > lim ? madd(q, d, lim / r) : p;
  }; };
  // fit: keep a point out of an ellipsoid (c, axes, radii) scaled by s
  const outOfEllipsoid = (E, s = 1) => (p) => {
    const d = sub(p, E.c), l = [dot(d, E.ax) / E.r[0], dot(d, E.ay) / E.r[1], dot(d, E.az) / E.r[2]], q = Math.hypot(l[0], l[1], l[2]);
    if (q >= s || q < 1e-9) return p;
    const f = s / q;
    return add(E.c, add(add(mul(E.ax, l[0] * f * E.r[0]), mul(E.ay, l[1] * f * E.r[1])), mul(E.az, l[2] * f * E.r[2])));
  };
  const BODY = fitBody(0.007 * k), BODY_DEEP = fitBody(0.02 * k);

  const el = (name, tissue, boneIdx, spill = false) => B.begin(name, tissue, boneIdx, partOf(boneIdx), spill);
  const trunkBone = (y) => (y >= R.hd('Spine2')[1] ? bone('Spine2') : y >= R.hd('Spine1')[1] ? bone('Spine1') : y >= R.hd('Spine')[1] ? bone('Spine') : bone('Hips'));
  const tube = (path, radii, prof, cap = 'fan', ref = Z, ru = null) => {
    const F = frames(path, ref);
    return path.map((c, i) => {
      const r = Array.isArray(radii) ? radii[i] : radii, r2 = ru ? (Array.isArray(ru) ? ru[i] : ru) : r;
      return prof.map(([a, b]) => madd(madd(c, F[i].u, a * r2), F[i].w, b * r));
    });
  };

  // ================================================================== HEAD: cranium (hollow), mandible, brain, eyes
  const eyeY = R.eyeMid[1], eyeZ = R.eyeMid[2], mo = R.mouth;
  const headY0 = mo.yHi + 0.004 * k;                            // lowest point of the upper face (maxilla)
  const zc = (front(eyeY) + back(eyeY)) / 2;
  const C = [0, eyeY + 0.012 * k, zc - 0.004 * k];
  const scalp = 0.0065 * k;
  const yBase = (z) => {                                        // skull base: under the maxilla in front, occiput at the back
    const t = clamp((z - (zc - 0.02 * k)) / (eyeZ - (zc - 0.02 * k)), 0, 1);
    return (eyeY - 0.068 * k) + (headY0 - (eyeY - 0.068 * k)) * t;
  };
  const inHead = (p, m) => {                                    // inside the scalp with margin m and above the base?
    if (p[1] > M.yTop - m) return false;
    const c = mapCz(M, p[1]), r = Math.hypot(p[0], p[2] - c);
    return r < mapR(M, p[1], Math.atan2(p[0], p[2] - c)) - m;
  };
  const faceLimit = (p) => (p[1] < eyeY + 0.01 * k ? p[2] <= eyeZ + 0.011 * k : true);
  const outerR = (d) => {                                       // skull outer radius from C along unit d (bisection)
    let lo = 0.02 * k, hiR = 0.16 * k;
    for (let it = 0; it < 18; it++) {
      const m = (lo + hiR) / 2, p = madd(C, d, m);
      if (inHead(p, scalp) && faceLimit(p)) lo = m; else hiR = m;
    }
    return lo;
  };
  const sockets = [R.eyeL, R.eyeR].map((e) => ({ c: add(e, [0, 0.001 * k, 0.006 * k]), r: 0.0185 * k }));
  const nasal = { c: [0, eyeY - 0.032 * k, eyeZ + 0.022 * k], r: 0.0135 * k };
  const dent = (p) => {                                         // eye sockets and the flat skull base
    for (const s of [...sockets, nasal]) { const d = sub(p, s.c), l = len(d); if (l < s.r) p = madd(s.c, d, s.r / (l || 1)); }
    const yb = yBase(p[2]);
    if (p[1] < yb) p = [p[0], yb, p[2]];
    return p;
  };
  const Ccav = [0, eyeY + 0.03 * k, zc - 0.012 * k];
  const cavFloor = (z) => { const t = clamp((z - (zc - 0.03 * k)) / (eyeZ - (zc - 0.03 * k)), 0, 1); return (eyeY - 0.022 * k) + 0.046 * k * t; };
  const cavityR = (d) => {                                      // cranial cavity radius from Ccav along d
    let lo = 0.01 * k, hiR = 0.15 * k;
    for (let it = 0; it < 16; it++) {
      const m = (lo + hiR) / 2, p = madd(Ccav, d, m);
      const ok = inHead(p, scalp + 0.0065 * k) && faceLimit(madd(p, Z, 0.0065 * k)) && p[1] > cavFloor(p[2]) && sockets.every((s) => len(sub(p, s.c)) > s.r + 0.004 * k);
      if (ok) lo = m; else hiR = m;
    }
    return lo;
  };
  {
    const hb = bone('Head');
    el('cranium', TISSUE.BONE, hb);
    const [la, lo] = hi ? [10, 14] : [6, 8];
    B.ellipsoid(C, X, Y, Z, 1, 1, 1, la, lo, (p, l) => dent(madd(C, l, outerR(norm(l)))));
    const [la2, lo2] = hi ? [6, 9] : [4, 6];
    B.ellipsoid(Ccav, X, Y, Z, 1, 1, 1, la2, lo2, (p, l) => { const d = norm(l); return madd(Ccav, d, cavityR(d)); }, -1);
    B.end([BODY]);
    // mandible: U-shaped band from one jaw joint around the chin to the other
    const jb = bone('Jaw', 'Head');
    const yJ = mo.yLo - 0.01 * k, zChin = mo.zF - 0.004 * k, half = Math.min(mapR(M, yJ, Math.PI / 2), mapR(M, yJ, -Math.PI / 2));
    const cond = (s) => [s * Math.min(0.05 * k, half - 0.012 * k), eyeY - 0.04 * k, zc + 0.004 * k];
    const ang = (s) => [s * Math.min(0.047 * k, half - 0.012 * k), yJ - 0.014 * k, zc + 0.012 * k];
    const body1 = (s) => [s * Math.min(0.038 * k, half - 0.012 * k), yJ - 0.006 * k, zc + 0.045 * k];
    const body2 = (s) => [s * 0.022 * k, yJ - 0.008 * k, zChin - 0.016 * k];
    const ctrl = [cond(-1), ang(-1), body1(-1), body2(-1), [0, yJ - 0.01 * k, zChin], body2(1), body1(1), ang(1), cond(1)];
    if (hi) {
      el('mandible', TISSUE.BONE, jb);
      const path = spline(ctrl, 9);
      const hgt = path.map((_, i) => { const t = Math.abs(i / 8 - 0.5) * 2; return (0.009 + 0.005 * t) * k; });
      B.loft(tube(path, 0.0042 * k, P4R, 'flat', Y, hgt), 'flat');
      B.end([BODY]);
    }
    // brain: two hemispheres + cerebellum inside the cavity
    const cer = { c: [0, cavFloor(zc - 0.03 * k) + 0.018 * k, Ccav[2] - 0.045 * k], ax: X, ay: Y, az: Z, r: [0.042 * k, 0.019 * k, 0.026 * k] };
    const inCav = (p, s) => { const d = sub(p, Ccav), l = len(d); const lim = cavityR(mul(d, 1 / (l || 1))) * s; return l > lim ? madd(Ccav, d, lim / l) : p; };
    for (const s of hi ? [1, -1] : [0]) {
      el(s ? (s > 0 ? 'brain.L' : 'brain.R') : 'brain', TISSUE.BRAIN, hb, true);
      const hc = add(Ccav, [s * 0.03 * k, 0.004 * k, 0.004 * k]);
      const [a1, o1] = hi ? [6, 9] : [4, 7];
      B.ellipsoid(hc, X, Y, Z, s ? 0.05 * k : 0.08 * k, 0.07 * k, 0.1 * k, a1, o1, (p) => {
        p = inCav(p, 0.94);
        if (s && p[0] * s < 0.0015 * k) p = [s * 0.0015 * k, p[1], p[2]];   // the longitudinal fissure
        return outOfEllipsoid(cer, 1.12)(p);
      });
      B.end();
    }
    if (hi) {
      el('cerebellum', TISSUE.BRAIN, hb, true);
      B.ellipsoid(cer.c, X, Y, Z, cer.r[0], cer.r[1], cer.r[2], 5, 8, (p) => inCav(p, 0.92));
      B.end();
      for (const [s, e] of [[1, R.eyeL], [-1, R.eyeR]]) {
        el(s > 0 ? 'eye.L' : 'eye.R', TISSUE.EYE, hb, true);
        B.ellipsoid(e, X, Z, Y, 0.0112 * k, 0.0112 * k, 0.0112 * k, 4, 6);
        B.end();
      }
    }
  }

  // ================================================================== SPINE: 3 cervical, 6 thoracic, 3 lumbar, sacrum
  const skullBase = yBase(zc) - 0.004 * k;
  const neckZ = (y) => { const b = back(y), d = front(y) - b; return b + 0.42 * d; };
  const spineAt = (y) => {                                      // centre of the vertebral body at height y
    if (y <= R.yNeck) return [0, y, zSpine(y)];
    const t = clamp((y - R.yNeck) / Math.max(1e-6, skullBase - R.yNeck), 0, 1);
    const zn = neckZ(y), zt = zSpine(R.yNeck);
    return [0, y, zt + (zn - zt) * Math.min(1, t * 2.5)];
  };
  const vert = (name, yLo, yHi, rb, spin, b) => {
    const h = yHi - yLo, gap = h * 0.14;
    const p0 = spineAt(yLo + gap), p1 = spineAt(yHi - gap), t = norm(sub(p1, p0)), u = ortho(X, t), w = cross(u, t);
    const prof = VERTEBRA(spin);
    const ring = (c, s) => prof.map(([a, bb]) => madd(madd(c, u, a * rb * s), w, bb * rb * s));
    el(name, TISSUE.BONE, b);
    B.loft([ring(p0, 0.96), ring(p1, 1)], 'fan');
    B.end([BODY]);
  };
  const fC = fOf(skullBase);
  if (hi) {
    for (let i = 0; i < 3; i++) { const a = R.yNeck + (skullBase - R.yNeck) * (i / 3), b2 = R.yNeck + (skullBase - R.yNeck) * ((i + 1) / 3); vert(`cervical${3 - i}`, a, b2, 0.0115 * k, 1.35, bone('Neck')); }
    for (let i = 0; i < 6; i++) { const a = yF(0.5 + 0.5 * (i / 6)), b2 = yF(0.5 + 0.5 * ((i + 1) / 6)); vert(`thoracic${6 - i}`, a, b2, (0.019 - 0.0035 * (i / 5)) * k, 1.9, trunkBone((a + b2) / 2)); }
    for (let i = 0; i < 3; i++) { const a = yF(0.2 + 0.1 * i), b2 = yF(0.2 + 0.1 * (i + 1)); vert(`lumbar${3 - i}`, a, b2, 0.0215 * k, 1.55, trunkBone((a + b2) / 2)); }
  } else {
    // detail B: one column per region (cervical, thoracic, lumbar)
    for (const [name, a, b2, rb, bn] of [['cervical', R.yNeck, skullBase, 0.012 * k, bone('Neck')], ['thoracic', yF(0.5), yF(1), 0.018 * k, bone('Spine2')], ['lumbar', yF(0.2), yF(0.5), 0.021 * k, bone('Spine')]]) {
      const p0 = spineAt(a + 0.004 * k), p1 = spineAt(b2 - 0.004 * k), pm = spineAt((a + b2) / 2);
      el(name, TISSUE.BONE, bn);
      const ringAt = (c) => P6.map(([x, z]) => [c[0] + x * rb, c[1], c[2] + z * rb]);
      B.loft([ringAt(p0), ringAt(pm), ringAt(p1)], 'flat');
      B.end([BODY]);
    }
  }
  void fC;
  boneSeg.push({ part: 1, element: B.els.findIndex((e) => e.name.startsWith('cervical')), a: spineAt(R.yNeck), b: spineAt(skullBase), r: 0.012 * k });

  // ================================================================== THORAX: rib cage, sternum
  const W60 = halfW(yF(0.62)) - 0.03 * k;                       // reference half width of the rib cage
  const widthTpl = (f) => clamp(0.58 + (0.96 - f) * 1.2, 0.58, 1);        // rib cage narrows toward the top
  const ribE = (y) => {                                         // rib-cage centre line ellipse at height y
    const f = fOf(y), zb = zSpine(y) - 0.028 * k, zf = front(y) - 0.022 * k;
    const a = Math.max(0.04 * k, Math.min(halfW(y) - 0.03 * k, W60 * widthTpl(f)));
    return { cz: (zb + zf) / 2, a, b: Math.max(0.03 * k, (zf - zb) / 2) };
  };
  const insideRibs = (m) => (p) => {                            // keep organs inside the rib cage (lateral / front)
    const f = fOf(p[1]); if (f < 0.45 || f > 1.02) return p;
    const E = ribE(clamp(p[1], yF(0.5), yF(0.95))), dx = p[0] / (E.a - m), dz = (p[2] - E.cz) / (E.b - m), q = Math.hypot(dx, dz);
    return q > 1 ? [p[0] / q, p[1], E.cz + (p[2] - E.cz) / q] : p;
  };
  const RIBS = [[0.9, 0.035], [0.83, 0.055], [0.76, 0.07], [0.69, 0.08], [0.62, 0.085], [0.55, 0.085]];
  if (hi) {
    RIBS.forEach(([fb, drop], i) => {
      for (const s of [1, -1]) {
        const yb = yF(fb), xEnd = [0.03, 0.036, 0.045, 0.058, 0.075, 0.095][i] * k;
        const E0 = ribE(yb);
        const a0 = 0.32, a1 = Math.PI - Math.asin(clamp(xEnd / E0.a, 0, 0.95));
        const path = [];
        for (let j = 0; j < 6; j++) {
          const t = j / 5, al = a0 + (a1 - a0) * t, y = yb + 0.006 * k * Math.sin(t * Math.PI) - drop * k * Math.pow(t, 1.4);
          const E = ribE(y);
          path.push([s * E.a * Math.sin(al), y, E.cz - E.b * Math.cos(al)]);
        }
        const b2 = i < 3 ? bone('Spine2') : bone('Spine1', 'Spine2');
        el(`rib${i + 1}.${s > 0 ? 'L' : 'R'}`, TISSUE.BONE, b2);
        B.loft(tube(path, 0.0034 * k, P4, 'flat', Y, 0.0062 * k), 'flat');
        B.end([BODY]);
      }
    });
    el('sternum', TISSUE.BONE, bone('Spine2'));
    const st = [0.9, 0.76, 0.6].map((f, i) => [0, yF(f) - (i ? 0 : 0.004 * k), front(yF(f)) - 0.02 * k]);
    B.loft(st.map((c, i) => P4R.map(([a, b2]) => [c[0] + a * [0.022, 0.016, 0.012][i] * k, c[1], c[2] + b2 * 0.0055 * k])), 'flat');
    B.end([BODY]);
  } else {
    // detail B: one hollow rib-cage shell (outer and inner wall, open top and bottom closed by annuli)
    el('ribcage', TISSUE.BONE, bone('Spine2'));
    const lv = [0.9, 0.82, 0.72, 0.62, 0.52], n = 8, base = B.P.length / 3;
    B.comp(1);
    const ringPts = (f, inset) => { const y = yF(f), E = ribE(y); return CIRC(n).map(([c, s]) => [s * (E.a - inset), y, E.cz - c * (E.b - inset)]); };
    for (const f of lv) for (const p of ringPts(f, -0.003 * k)) B.vert(p, f);
    for (const f of lv) for (const p of ringPts(f, 0.004 * k)) B.vert(p, f);
    const S = lv.length, O = (s, kk) => base + s * n + (kk % n), In = (s, kk) => base + (S + s) * n + (kk % n);
    for (let s = 0; s < S - 1; s++) for (let kk = 0; kk < n; kk++) {
      B.tri(O(s, kk), O(s, kk + 1), O(s + 1, kk + 1)); B.tri(O(s, kk), O(s + 1, kk + 1), O(s + 1, kk));
      B.tri(In(s, kk), In(s + 1, kk + 1), In(s, kk + 1)); B.tri(In(s, kk), In(s + 1, kk), In(s + 1, kk + 1));
    }
    for (let kk = 0; kk < n; kk++) {
      B.tri(O(0, kk), In(0, kk), In(0, kk + 1)); B.tri(O(0, kk), In(0, kk + 1), O(0, kk + 1));
      B.tri(O(S - 1, kk), O(S - 1, kk + 1), In(S - 1, kk + 1)); B.tri(O(S - 1, kk), In(S - 1, kk + 1), In(S - 1, kk));
    }
    B.end([BODY]);
  }

  // ================================================================== SHOULDER GIRDLE: clavicles, scapulae
  const backPoint = (y, x) => {                                 // body surface point at the back with lateral offset x
    let best = null;
    for (let i = 0; i <= 40; i++) {
      const th = Math.PI - Math.sign(x || 1) * (i / 40) * (Math.PI / 2), p = surfAt(M, y, th);
      if (Math.abs(p[0]) >= Math.abs(x)) { best = p; break; }
      best = p;
    }
    return best;
  };
  for (const [s, S] of [[1, 'Left'], [-1, 'Right']]) {
    const sb = bone(`${S}Shoulder`, 'Spine2'), arm = R.hd(`${S}Arm`);
    const yN = yF(0.9), notch = [s * 0.018 * k, yN, front(yN) - 0.02 * k];
    const acr = [arm[0] - s * 0.012 * k, arm[1] + 0.012 * k, arm[2] - 0.004 * k];
    const mid = lerp(notch, acr, 0.45); mid[2] += 0.012 * k; mid[1] += 0.004 * k;
    el(`clavicle.${s > 0 ? 'L' : 'R'}`, TISSUE.BONE, sb);
    if (hi) B.loft(tube(spline([notch, mid, acr], 5), 0.0058 * k, P4R, 'flat', Y), 'flat');
    else B.loft(tube([notch, acr], 0.006 * k, P4R, 'flat', Y), 'flat');
    B.end([BODY]);
    boneSeg.push({ part: partOf(sb), element: B.els.length - 1, a: notch, b: acr, r: 0.0058 * k });
    if (hi) {
      // scapula: a thin triangular plate on the back, glenoid near the shoulder joint, inferior angle below
      const yT = arm[1] + 0.006 * k, yB = arm[1] - 0.15 * k, xs = [0.105, 0.098, 0.085].map((v) => v * k);
      const ys = [yT, (yT + yB) / 2, yB], wd = [0.05, 0.032, 0.006].map((v) => v * k);
      const rings = ys.map((y, i) => {
        const pc = backPoint(y, s * xs[i]), pa = backPoint(y, s * (xs[i] - 0.03 * k)), pb = backPoint(y, s * (xs[i] + 0.03 * k));
        const tan = norm(sub(pb, pa)), nrm = norm(cross(tan, Y)), inward = dot(nrm, [0, 0, 1]) > 0 ? nrm : mul(nrm, -1);
        const c = madd(pc, inward, 0.017 * k);
        return P4R.map(([a, b2]) => madd(madd(c, tan, a * wd[i] * s), inward, b2 * 0.0045 * k));
      });
      el(`scapula.${s > 0 ? 'L' : 'R'}`, TISSUE.BONE, sb);
      B.loft(rings, 'flat');
      B.end([BODY]);
    }
  }

  // ================================================================== PELVIS: two hip bones (wing + pubic / ischial ring) and the sacrum
  {
    const hb = bone('Hips');
    const ySac = yF(0.2), zSac = zSpine(ySac);
    if (hi) {
      el('sacrum', TISSUE.BONE, hb);
      const sp = [[0, ySac - 0.006 * k, zSac], [0, yF(0.08), back(yF(0.08)) + 0.04 * k], [0, yF(-0.04), back(yF(-0.04)) + 0.034 * k], [0, yF(-0.1), back(yF(-0.1)) + 0.04 * k]];
      B.loft(tube(sp, [0.017, 0.015, 0.011, 0.005].map((v) => v * k), P6, 'flat', X, [0.05, 0.042, 0.026, 0.008].map((v) => v * k)), 'flat');
      B.end([BODY]);
      for (const [s, S] of [[1, 'Left'], [-1, 'Right']]) {
        const hj = R.hd(`${S}UpLeg`), yc = yF(0.2), czc = mapCz(M, yc);
        const wing = [[s * 0.045 * k, yc + 0.012 * k, zSac - 0.012 * k], [s * 0.095 * k, yc + 0.03 * k, czc - 0.028 * k], [s * 0.118 * k, yc + 0.026 * k, czc + 0.004 * k], [s * 0.108 * k, yc + 0.008 * k, czc + 0.045 * k]];
        const Fw = frames(wing, Y);
        const hh = [0.028, 0.048, 0.05, 0.022].map((v) => v * k);
        const rings = wing.map((c, i) => {
          const outward = norm([c[0], 0, 0.25 * (c[2] - czc)]), up = norm(madd(Y, outward, 0.35)), u = ortho(up, Fw[i].t), w = cross(Fw[i].t, u);
          const cc = madd(c, u, -hh[i] * 0.55);
          return P6.map(([a, b2]) => madd(madd(cc, u, a * hh[i]), w, b2 * 0.0065 * k));
        });
        el(`ilium.${s > 0 ? 'L' : 'R'}`, TISSUE.BONE, hb);
        B.loft(rings, 'flat');
        B.end([BODY]);
        const zPub = Math.min(front(yF(-0.05)) - 0.035 * k, hj[2] + 0.058 * k);
        const ring = [madd(hj, [s * 0.006, 0.042, -0.012], k), madd(hj, [-s * 0.03, 0.004, -0.028], k), madd(hj, [-s * 0.036, -0.05, -0.022], k), madd(hj, [-s * 0.06, -0.06, 0.018], k), [s * 0.012 * k, R.yHip - 0.045 * k, zPub]];
        el(`pubis.${s > 0 ? 'L' : 'R'}`, TISSUE.BONE, hb);
        B.loft(tube(spline(ring, 6), 0.0085 * k, P4R, 'flat', X), 'flat');
        B.end([BODY]);
      }
    } else {
      el('pelvis', TISSUE.BONE, hb);
      const yc = yF(0.1), czc = mapCz(M, yc), wP = Math.min(0.11 * k, halfW(yc) - 0.025 * k);
      const ringAt = (y, a, b2) => CIRC(6).map(([c, sn]) => [sn * a, y, czc - c * b2]);
      B.loft([ringAt(yF(0.24), wP, 0.05 * k), ringAt(yF(0.08), wP * 0.85, 0.05 * k), ringAt(yF(-0.06), wP * 0.45, 0.04 * k)], 'flat');
      B.end([BODY]);
    }
  }

  // ================================================================== LIMBS: long bones, patellae, hands, feet
  const longBone = (name, a, b, part, bn, rE0, rS, rE1, off = [0, 0, 0]) => {
    const d = norm(sub(b, a)), p0 = add(a, off), p1 = add(b, off);
    const ts = hi ? [0, 0.1, 0.86, 1] : [0, 1];
    const rs = hi ? [rE0 * 0.85, rS, rS * 1.08, rE1] : [(rE0 + rS) / 2, (rE1 + rS) / 2];
    const path = ts.map((t) => lerp(p0, p1, t));
    el(name, TISSUE.BONE, bn);
    B.loft(tube(path, rs, hi ? P6 : P4R, 'flat', Math.abs(d[1]) > 0.7 ? Z : Y), 'flat');
    B.end([fitCapsule(part, 0.0075 * k)]);
    boneSeg.push({ part, element: B.els.length - 1, a: p0, b: p1, r: rS });
  };
  const handAcross = (S) => norm(sub(R.hd(`${S}HandIndex1`), R.hd(`${S}HandPinky1`)));     // toward the thumb
  for (const [s, S, side] of [[1, 'Left', 'L'], [-1, 'Right', 'R']]) {
    const pa = s > 0 ? 5 : 8, pl = s > 0 ? 11 : 14;
    const sh = R.hd(`${S}Arm`), el0 = R.hd(`${S}ForeArm`), wr = R.hd(`${S}Hand`);
    const dA = norm(sub(el0, sh)), dF = norm(sub(wr, el0));
    longBone(`humerus.${side}`, madd(sh, dA, 0.012 * k), madd(el0, dA, -0.008 * k), pa, bone(`${S}Arm`), 0.019 * k, 0.0105 * k, 0.017 * k);
    const th = ortho(handAcross(S), dF);
    longBone(`radius.${side}`, madd(el0, dF, 0.01 * k), madd(wr, dF, -0.006 * k), pa + 1, bone(`${S}ForeArm`), 0.0075 * k, 0.0065 * k, 0.0105 * k, mul(th, 0.0105 * k));
    longBone(`ulna.${side}`, madd(el0, dF, -0.004 * k), madd(wr, dF, -0.01 * k), pa + 1, bone(`${S}ForeArm`), 0.011 * k, 0.0062 * k, 0.0062 * k, mul(th, -0.009 * k));
    vessels.push({ name: `brachial.${side}`, part: pa, bone: bone(`${S}Arm`), a: madd(lerp(sh, el0, 0.2), ortho(mul(X, -s), dA), 0.012 * k), b: lerp(sh, el0, 0.92), radius: 0.0028 * k, flow: 0.6 });
    vessels.push({ name: `radial.${side}`, part: pa + 1, bone: bone(`${S}ForeArm`), a: madd(lerp(el0, wr, 0.15), th, 0.012 * k), b: madd(lerp(el0, wr, 0.95), th, 0.014 * k), radius: 0.0016 * k, flow: 0.35 });
    // hand: carpal block, 5 metacarpals (thumb: on the Thumb1 bone), 5 proximal phalanges (finger bones)
    {
      const hb = bone(`${S}Hand`), mid1 = R.hd(`${S}HandMiddle1`), fd = norm(sub(mid1, wr)), across = ortho(handAcross(S), fd), dors = cross(fd, across);
      const box = (name, a, b, bn, hw, ht, up = dors) => {
        const d = norm(sub(b, a)), w = ortho(across, d), u = ortho(up, d);
        const ring = (c) => P4R.map(([x, z]) => madd(madd(c, w, x * hw), u, z * ht));
        el(name, TISSUE.BONE, bn);
        B.loft([ring(a), ring(b)], 'flat');
        B.end([fitCapsule(pa + 2, 0.002 * k)]);
      };
      if (hi) {
        box(`carpals.${side}`, madd(wr, fd, 0.006 * k), lerp(wr, mid1, 0.26), hb, 0.017 * k, 0.0075 * k);
        for (const f of ['Thumb', 'Index', 'Middle', 'Ring', 'Pinky']) {
          const k1 = R.hd(`${S}Hand${f}1`), t1 = R.tl(`${S}Hand${f}1`);
          if (f === 'Thumb') {
            const k2 = R.hd(`${S}HandThumb2`), t2 = R.tl(`${S}HandThumb2`);
            box(`metacarpal1.${side}`, lerp(k1, k2, 0.12), lerp(k1, k2, 0.86), bone(`${S}HandThumb1`), 0.0042 * k, 0.0042 * k);
            box(`phalanx1.${side}`, lerp(k2, t2, 0.1), lerp(k2, t2, 0.86), bone(`${S}HandThumb2`), 0.0036 * k, 0.0036 * k);
          } else {
            box(`metacarpal${['', 'Index', 'Middle', 'Ring', 'Pinky'].indexOf(f) + 1}.${side}`, lerp(wr, k1, 0.3), lerp(wr, k1, 0.93), hb, 0.0036 * k, 0.0038 * k);
            box(`phalanx${['', 'Index', 'Middle', 'Ring', 'Pinky'].indexOf(f) + 1}.${side}`, lerp(k1, t1, 0.08), lerp(k1, t1, 0.88), bone(`${S}Hand${f}1`), 0.0033 * k, 0.0032 * k);
          }
        }
      } else box(`hand.${side}`, madd(wr, fd, 0.006 * k), lerp(wr, mid1, 0.9), hb, 0.022 * k, 0.007 * k);
    }
    // leg
    const hp = R.hd(`${S}UpLeg`), kn = R.hd(`${S}Leg`), an = R.hd(`${S}Foot`);
    const dT = norm(sub(kn, hp)), dS = norm(sub(an, kn));
    longBone(`femur.${side}`, madd(hp, dT, 0.004 * k), madd(kn, dT, -0.009 * k), pl, bone(`${S}UpLeg`), 0.02 * k, 0.012 * k, 0.022 * k);
    const med = ortho(mul(X, -s), dS), fw = ortho(Z, dS);
    longBone(`tibia.${side}`, madd(kn, dS, 0.008 * k), madd(an, dS, -0.006 * k), pl + 1, bone(`${S}Leg`), 0.022 * k, 0.0105 * k, 0.0145 * k, add(mul(med, 0.006 * k), mul(fw, 0.004 * k)));
    longBone(`fibula.${side}`, madd(kn, dS, 0.022 * k), madd(an, dS, -0.002 * k), pl + 1, bone(`${S}Leg`), 0.0065 * k, 0.0045 * k, 0.0068 * k, add(mul(med, -0.021 * k), mul(fw, -0.006 * k)));
    vessels.push({ name: `femoral.${side}`, part: pl, bone: bone(`${S}UpLeg`), a: madd(madd(hp, fw, 0.022 * k), med, 0.012 * k), b: madd(lerp(hp, kn, 0.85), fw, -0.01 * k), radius: 0.0042 * k, flow: 1 });
    vessels.push({ name: `tibial.${side}`, part: pl + 1, bone: bone(`${S}Leg`), a: madd(lerp(kn, an, 0.12), fw, -0.012 * k), b: madd(lerp(kn, an, 0.92), med, 0.01 * k), radius: 0.0016 * k, flow: 0.35 });
    if (hi) {
      el(`patella.${side}`, TISSUE.BONE, bone(`${S}Leg`));
      const pc = madd(madd(kn, fw, 0.036 * k), dT, -0.012 * k);
      B.ellipsoid(pc, ortho(X, fw), dT, fw, 0.019 * k, 0.022 * k, 0.0075 * k, 3, 6);
      B.end([fitCapsule(pl + 1, 0.0065 * k)]);
    }
    // foot: tarsal block (heel), metatarsals, toes
    {
      const fb = bone(`${S}Foot`), ball = R.hd(`${S}ToeBase`), tip = R.tl(`${S}ToeBase`);
      const fdir = norm([ball[0] - an[0], 0, ball[2] - an[2]]), lat = mul(norm(cross(Y, fdir)), s);   // lat: toward the outside of the foot
      const box = (name, a, b, bn, hw, ht) => {
        const d = norm(sub(b, a)), w = ortho(lat, d), u = ortho(Y, d);
        const ring = (c) => P4R.map(([x, z]) => madd(madd(c, w, x * hw), u, z * ht));
        el(name, TISSUE.BONE, bn);
        B.loft([ring(a), ring(b)], 'flat');
        B.end([fitCapsule(pl + 2, 0.006 * k)]);
      };
      const footY = (an[1] + ball[1]) / 2;
      if (hi) {
        box(`tarsals.${side}`, [an[0] - fdir[0] * 0.05 * k, footY - 0.008 * k, an[2] - fdir[2] * 0.05 * k], madd(an, fdir, 0.035 * k), fb, 0.017 * k, 0.017 * k);
        for (const [j, o] of [[1, -0.017], [2, 0.0], [3, 0.017]]) box(`metatarsal${j}.${side}`, madd(madd(an, fdir, 0.045 * k), lat, o * k), madd(madd(ball, lat, o * k), fdir, -0.004 * k), fb, 0.0045 * k, 0.0045 * k);
        const tb = bone(`${S}ToeBase`, `${S}Foot`);
        box(`hallux.${side}`, madd(madd(ball, lat, -0.016 * k), fdir, 0.006 * k), madd(lerp(ball, tip, 0.8), lat, -0.017 * k), tb, 0.0055 * k, 0.0045 * k);
        box(`toes.${side}`, madd(madd(ball, lat, 0.012 * k), fdir, 0.006 * k), madd(lerp(ball, tip, 0.65), lat, 0.016 * k), tb, 0.011 * k, 0.0035 * k);
      } else box(`foot.${side}`, [an[0] - fdir[0] * 0.05 * k, footY - 0.008 * k, an[2] - fdir[2] * 0.05 * k], ball, fb, 0.018 * k, 0.012 * k);
    }
  }

  // ================================================================== NECK: trachea, esophagus, carotids
  const yLar = mo.yLo - 0.05 * k;
  if (hi) {
    const tp = [0, 1, 2].map((i) => { const y = yLar + (R.yNeck - 0.01 * k - yLar) * (i / 2); return [0, y, front(y) - 0.018 * k]; });
    el('trachea', TISSUE.CARTILAGE, bone('Neck'));
    B.loft(tube(tp, [0.0105, 0.0095, 0.009].map((v) => v * k), P6, 'flat', X), 'flat');
    B.end([BODY]);
    const ep = [yF(0.97), yF(0.82), yF(0.66)].map((y, i) => [0.006 * k * i, y, zSpine(y) + 0.032 * k]);
    el('esophagus', TISSUE.CARTILAGE, bone('Spine2'));
    B.loft(tube(ep, 0.0068 * k, P5, 'flat', X), 'flat');
    B.end([BODY]);
  }
  for (const [s, side] of [[1, 'L'], [-1, 'R']]) {
    vessels.push({ name: `carotid.${side}`, part: 1, bone: bone('Neck'), a: [s * 0.024 * k, R.yNeck + 0.004 * k, neckZ(R.yNeck) + 0.018 * k], b: [s * 0.03 * k, yLar + 0.01 * k, neckZ(yLar) + 0.02 * k], radius: 0.0038 * k, flow: 1 });
  }

  // ================================================================== ORGANS (trunk)
  const fitOrg = [BODY_DEEP, insideRibs(0.012 * k)];
  const yDia = (x) => yF(0.61 + 0.025 * Math.cos(clamp(x / (0.1 * k), -1.6, 1.6) * 1.2) - (x < 0 ? -0.012 : 0.012));   // diaphragm dome (right side higher)
  // heart
  const hc = [0.016 * k, yF(0.7), zRel(yF(0.7), 0.62)];
  const hAx = norm([0.55, -0.72, 0.42]), hAz = ortho(Z, hAx), hAx2 = cross(hAx, hAz);
  const heartE = { c: hc, ax: hAx2, ay: hAx, az: hAz, r: [0.041 * k, 0.056 * k, 0.037 * k] };
  el('heart', TISSUE.HEART, bone('Spine2'), true);
  B.ellipsoid(hc, hAx2, hAx, hAz, heartE.r[0], heartE.r[1], heartE.r[2], hi ? 6 : 3, hi ? 9 : 6, (p, l) => {
    const taper = 1 - 0.32 * Math.max(0, l[1]) ** 1.5;                 // apex (local +y = toward lower left front)
    const bulge = 1 + 0.16 * Math.exp(-((l[0] + 0.6) ** 2 + (l[1] + 0.5) ** 2) * 3) + 0.12 * Math.exp(-((l[2] - 0.5) ** 2 + (l[1] + 0.7) ** 2) * 4);
    const d = sub(p, hc), along = dot(d, hAx), radial = madd(d, hAx, -along);
    return add(add(hc, mul(hAx, along * (l[1] < 0 ? bulge : 1))), mul(radial, taper * bulge));
  });
  B.end(fitOrg);
  // lungs (left smaller with the cardiac notch), clipped by the rib cage and the diaphragm, kept off the heart
  for (const [s, side] of [[1, 'L'], [-1, 'R']]) {
    const yTopL = yF(0.97), yBot = yF(0.6), yc = (yTopL + yBot) / 2, E = ribE(yF(0.72));
    const c = [s * E.a * 0.5, yc, E.cz - E.b * 0.05];
    el(`lung.${side}`, TISSUE.LUNG, bone('Spine2'), true);
    B.ellipsoid(c, X, Y, Z, E.a * (s > 0 ? 0.48 : 0.52), (yTopL - yBot) / 2, E.b * 0.82, hi ? 7 : 3, hi ? 8 : 6, (p, l) => {
      const t = (l[1] + 1) / 2, sh = t > 0.55 ? Math.sqrt(Math.max(0.05, 1 - ((t - 0.55) / 0.45) ** 2)) : 1;
      p = [c[0] + (p[0] - c[0]) * sh, p[1], c[2] + (p[2] - c[2]) * sh];
      if (s * p[0] < 0.026 * k) p = [s * 0.026 * k, p[1], p[2]];          // mediastinum
      const yd = yDia(p[0]) + 0.006 * k; if (p[1] < yd) p = [p[0], yd + (p[2] < E.cz - E.b * 0.3 ? -0.03 * k * (1 - t) : 0), p[2]];
      return outOfEllipsoid(heartE, 1.12)(p);
    });
    B.end([BODY_DEEP, insideRibs(0.011 * k), outOfEllipsoid(heartE, 1.1)]);
  }
  // liver (right, wedge), stomach (J, left), spleen
  const lc = [-0.04 * k, yF(0.55), zRel(yF(0.55), 0.55)];
  const liverE = { c: lc, ax: X, ay: Y, az: Z, r: [0.085 * k, 0.048 * k, 0.065 * k] };
  el('liver', TISSUE.LIVER, bone('Spine1', 'Spine2'), true);
  B.ellipsoid(lc, X, Y, Z, liverE.r[0], liverE.r[1], liverE.r[2], hi ? 6 : 3, hi ? 8 : 6, (p, l) => {
    const thick = 0.45 + 0.55 * clamp(0.5 - l[0] * 0.6, 0, 1);         // thick on the right, thin left lobe
    let q = [p[0], lc[1] + (p[1] - lc[1]) * thick, p[2]];
    const yd = yDia(q[0]) - 0.006 * k; if (q[1] > yd) q = [q[0], yd, q[2]];
    return q;
  });
  B.end([BODY_DEEP, insideRibs(0.012 * k)]);
  {
    const yS = (f) => yF(f);
    const ctrl = [[0.022, 0.6, 0.3], [0.06, 0.6, 0.42], [0.075, 0.54, 0.55], [0.062, 0.475, 0.68], [0.025, 0.455, 0.72], [-0.012, 0.48, 0.62]].map(([x, f, r]) => [x * k, yS(f), zRel(yS(f), r)]);
    const path = spline(ctrl, hi ? 7 : 4), rr = hi ? [0.012, 0.03, 0.034, 0.03, 0.022, 0.016, 0.01] : [0.014, 0.032, 0.024, 0.012];
    el('stomach', TISSUE.STOMACH, bone('Spine1', 'Spine2'), true);
    B.loft(tube(path, rr.map((v) => v * k), hi ? P6 : P5, 'fan', Z), hi ? 'fan' : 'flat');
    B.end([BODY_DEEP, insideRibs(0.012 * k), outOfEllipsoid(liverE, 1.04), outOfEllipsoid(heartE, 1.1), (p) => { const yd = yDia(p[0]) - 0.006 * k; return p[1] > yd ? [p[0], yd, p[2]] : p; }]);
  }
  if (hi) {
    el('spleen', TISSUE.LIVER, bone('Spine1', 'Spine2'), true);
    const spc = [0.085 * k, yF(0.535), zRel(yF(0.535), 0.12)];
    B.ellipsoid(spc, X, Y, Z, 0.016 * k, 0.036 * k, 0.022 * k, 4, 6);
    B.end([BODY_DEEP, insideRibs(0.008 * k)]);
    for (const [s, side] of [[1, 'L'], [-1, 'R']]) {
      const yk = yF(s > 0 ? 0.45 : 0.43), kc = [s * 0.058 * k, yk, zSpine(yk) + 0.004 * k];
      el(`kidney.${side}`, TISSUE.KIDNEY, bone('Spine'), true);
      B.ellipsoid(kc, X, Y, Z, 0.022 * k, 0.045 * k, 0.017 * k, 4, 6, (p, l) => (l[0] * s < -0.5 ? madd(p, X, s * 0.008 * k * (-(l[0] * s) - 0.5)) : p));
      B.end([BODY_DEEP]);
    }
    // large intestine: a frame around the small intestine (cecum, ascending, transverse, descending, sigmoid, rectum)
    const colon = [[-0.07, 0.17, 0.62], [-0.082, 0.3, 0.6], [-0.075, 0.41, 0.66], [-0.03, 0.385, 0.86], [0.03, 0.39, 0.86], [0.078, 0.43, 0.6], [0.086, 0.29, 0.5], [0.078, 0.15, 0.52], [0.035, 0.075, 0.62], [0.0, 0.07, 0.42], [0.0, 0.0, 0.18]].map(([x, f, r]) => [x * k, yF(f), zRel(yF(f), r)]);
    el('colon', TISSUE.GUT, bone('Spine'), true);
    B.loft(tube(spline(colon, 13), 0.019 * k, P6, 'fan', Z), 'flat');
    B.end([BODY_DEEP, outOfEllipsoid(liverE, 1.02)]);
  }
  // small intestine: one folded tube (A) / one lobed mass (B)
  if (hi) {
    const ctrl = [];
    const rows = [0.345, 0.285, 0.225, 0.165], xs = [-0.044, 0.05];
    rows.forEach((f, i) => {
      const dir = i % 2 ? -1 : 1, xa = dir > 0 ? xs[0] : xs[1], xb = dir > 0 ? xs[1] : xs[0];
      for (let j = 0; j < 4; j++) { const t = j / 3; ctrl.push([(xa + (xb - xa) * t) * k, yF(f + 0.012 * Math.sin(t * Math.PI * 2 + i)), zRel(yF(f), 0.62 + 0.16 * Math.sin(t * Math.PI * 3 + i * 1.7))]); }
    });
    el('small_intestine', TISSUE.GUT, bone('Spine'), true);
    B.loft(tube(spline(ctrl, 22), 0.0125 * k, P6, 'fan', Z), 'flat');
    B.end([BODY_DEEP]);
  } else {
    el('small_intestine', TISSUE.GUT, bone('Spine'), true);
    const ic = [0.003 * k, yF(0.25), zRel(yF(0.25), 0.62)];
    B.ellipsoid(ic, X, Y, Z, 0.07 * k, 0.07 * k, 0.045 * k, 6, 8, (p, l) => madd(ic, sub(p, ic), 1 + 0.12 * Math.sin(l[0] * 9) * Math.sin(l[1] * 7 + 1)));
    B.end([BODY_DEEP]);
  }
  if (hi) {
    el('bladder', TISSUE.STOMACH, bone('Hips'), true);
    const bc = [0, yF(0.02), zRel(yF(0.02), 0.72)];
    B.ellipsoid(bc, X, Y, Z, 0.027 * k, 0.023 * k, 0.022 * k, 4, 6);
    B.end([BODY_DEEP]);
    // aorta (arch + descending thoracic on Spine2, abdominal on Spine) and the vena cava (Spine1)
    const ao = (f, x, r) => [x * k, yF(f), zRel(yF(f), r)];
    const thor = [ao(0.78, 0.004, 0.5), ao(0.86, 0.006, 0.38), ao(0.84, 0.014, 0.2), ao(0.72, 0.016, 0.2), ao(0.6, 0.014, 0.21)];
    el('aorta.thoracic', TISSUE.VESSEL, bone('Spine2'));
    B.loft(tube(spline(thor, 6), 0.0085 * k, P5, 'flat', X), 'flat');
    B.end([BODY_DEEP]);
    const abd = [ao(0.59, 0.014, 0.21), ao(0.45, 0.012, 0.22), ao(0.32, 0.008, 0.24), ao(0.27, 0.004, 0.25)];
    el('aorta.abdominal', TISSUE.VESSEL, bone('Spine'));
    B.loft(tube(abd, 0.0078 * k, P5, 'flat', X), 'flat');
    B.end([BODY_DEEP]);
    const vc = [ao(0.68, -0.02, 0.4), ao(0.55, -0.022, 0.3), ao(0.42, -0.02, 0.26), ao(0.28, -0.016, 0.26)];
    el('vena_cava', TISSUE.VESSEL, bone('Spine1', 'Spine'));
    B.loft(tube(vc, 0.0085 * k, P5, 'flat', X), 'flat');
    B.end([BODY_DEEP]);
  }
  {
    const ao = (f, x, r) => [x * k, yF(f), zRel(yF(f), r)];
    vessels.push({ name: 'aorta.thoracic', part: partOf(bone('Spine2')), bone: bone('Spine2'), a: ao(0.84, 0.014, 0.2), b: ao(0.6, 0.014, 0.21), radius: 0.0085 * k, flow: 1 });
    vessels.push({ name: 'aorta.abdominal', part: partOf(bone('Spine')), bone: bone('Spine'), a: ao(0.59, 0.014, 0.21), b: ao(0.27, 0.004, 0.25), radius: 0.0078 * k, flow: 1 });
    for (const [s, side] of [[1, 'L'], [-1, 'R']]) {
      const hj = R.hd(s > 0 ? 'LeftUpLeg' : 'RightUpLeg');
      vessels.push({ name: `iliac.${side}`, part: partOf(bone('Hips')), bone: bone('Hips'), a: ao(0.26, 0.006 * s, 0.25), b: [hj[0] - s * 0.012 * k, R.yHip + 0.03 * k, front(R.yHip + 0.03 * k) - 0.05 * k], radius: 0.0055 * k, flow: 1 });
    }
  }
  return finish(B, vessels, boneSeg);
}

/** Packs the builder into typed arrays and computes normals, element centres and volumes. */
function finish(B, vessels, boneSeg) {
  const nv = B.P.length / 3, position = new Float32Array(B.P), normal = new Float32Array(nv * 3), uv = new Float32Array(nv * 2);
  const bone = new Uint8Array(nv), part = new Uint8Array(nv), index = new Uint16Array(B.I);
  if (nv > 65535) throw new Error('anatomy: too many vertices');
  const elements = B.els.map((e, id) => {
    for (let v = e.v0; v < e.v1; v++) { bone[v] = e.bone; part[v] = e.part; uv[v * 2] = e.tissue + 0.5; uv[v * 2 + 1] = B.V[v]; }
    // area-weighted vertex normals and the volume centroid of the element
    let vol = 0, cx = 0, cy = 0, cz = 0;
    for (let i = e.i0; i < e.i1; i += 3) {
      const a = index[i], b = index[i + 1], c = index[i + 2];
      const ax = position[a * 3], ay = position[a * 3 + 1], az = position[a * 3 + 2];
      const ux = position[b * 3] - ax, uy = position[b * 3 + 1] - ay, uz = position[b * 3 + 2] - az;
      const wx = position[c * 3] - ax, wy = position[c * 3 + 1] - ay, wz = position[c * 3 + 2] - az;
      const nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
      for (const v of [a, b, c]) { normal[v * 3] += nx; normal[v * 3 + 1] += ny; normal[v * 3 + 2] += nz; }
      const bx = position[b * 3], by = position[b * 3 + 1], bz = position[b * 3 + 2], qx = position[c * 3], qy = position[c * 3 + 1], qz = position[c * 3 + 2];
      const tv = (ax * (by * qz - bz * qy) - ay * (bx * qz - bz * qx) + az * (bx * qy - by * qx)) / 6;
      vol += tv; cx += tv * (ax + bx + qx) / 4; cy += tv * (ay + by + qy) / 4; cz += tv * (az + bz + qz) / 4;
    }
    for (let v = e.v0; v < e.v1; v++) {
      const l = Math.hypot(normal[v * 3], normal[v * 3 + 1], normal[v * 3 + 2]) || 1;
      normal[v * 3] /= l; normal[v * 3 + 1] /= l; normal[v * 3 + 2] /= l;
    }
    const center = vol > 1e-12 ? [cx / vol, cy / vol, cz / vol] : [position[e.v0 * 3], position[e.v0 * 3 + 1], position[e.v0 * 3 + 2]];
    return { id, name: e.name, tissue: e.tissue, part: e.part, bone: e.bone, v0: e.v0, v1: e.v1, i0: e.i0, i1: e.i1, closed: true, spill: e.spill, center, volume: vol };
  });
  return { position, normal, uv, bone, part, index, elements, vessels, boneSeg };
}

/** Bytes held by one anatomy record's typed arrays (memory budget check). */
export function anatomyBytes(a) {
  return a.position.byteLength + a.normal.byteLength + a.uv.byteLength + a.bone.byteLength + a.part.byteLength + a.index.byteLength;
}
