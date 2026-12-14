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
  end(fits = [], minScale = 0.85) {
    const e = this.cur, P = this.P, v1 = P.length / 3;
    if (fits.length && !this.noFit) {
      // 1) shrink the whole element toward its vertex centroid (down to minScale) until no vertex needs the fit: keeps
      //    the shape; 2) then clamp what still sticks out vertex by vertex (no collapsed slivers in the common case)
      const c = [0, 0, 0];
      for (let v = e.v0; v < v1; v++) { c[0] += P[v * 3]; c[1] += P[v * 3 + 1]; c[2] += P[v * 3 + 2]; }
      const nv = v1 - e.v0; c[0] /= nv; c[1] /= nv; c[2] /= nv;
      const at = (v, sc) => [c[0] + (P[v * 3] - c[0]) * sc, c[1] + (P[v * 3 + 1] - c[1]) * sc, c[2] + (P[v * 3 + 2] - c[2]) * sc];
      const fit = (p) => { for (const f of fits) p = f(p) || p; return p; };
      let sc = 1;
      for (; sc > minScale; sc -= 0.03) {
        let bad = false;
        for (let v = e.v0; v < v1 && !bad; v++) { const p = at(v, sc), q = fit(p); bad = Math.abs(q[0] - p[0]) + Math.abs(q[1] - p[1]) + Math.abs(q[2] - p[2]) > 1e-7; }
        if (!bad) break;
      }
      for (let v = e.v0; v < v1; v++) { const p = fit(at(v, Math.max(minScale, sc))); P[v * 3] = p[0]; P[v * 3 + 1] = p[1]; P[v * 3 + 2] = p[2]; }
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
  return { I, names: asset.names, hd, tl, k, height, hipL, hipR, yHip, yNeck, T: yNeck - yHip, boneOf, partOfBone, eyeL, eyeR, eyeMid, mouth, partSeg: asset.partSeg, head: H };
}

// ------------------------------------------------------------------------------------------------ body map
// Horizontal slices of the body surface every `dy` metres from below the hip joints to the top of the head; per slice
// the distance from the slice centre (x = 0, z = cz) to the INNERMOST surface hit at NA angles (0 = front +Z,
// pi/2 = the avatar's left +X).
const NA = 24;
const FAR_PART = [0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1];   // limbs: their tubes pierce the trunk
const _maps = new WeakMap();                                    // asset -> body map (shared by detail A and B)

/** Skin vertices of the mouth bag (oral cavity + pharynx, the MakeHuman UV island that CharAsset._fixMouth also
 *  uses): an inner surface; the slicer fills such pockets in every cut face, so it does not bound the anatomy. */
export function isMouthBag(u, w, x, y, mouth, eyeY) {
  return u >= 0.735 && u <= 0.95 && w >= 0.835 && Math.abs(x) < 0.065 && y > mouth.yLo - 0.08 && y < eyeY;
}

function surfaces(asset, R) {
  const out = [], g = asset.geo;
  if (!g) return out;
  for (const key of ['skin', 'cloth', 'face']) {
    const m = g[key]; if (!m || !m.attributes?.position || !m.index) continue;
    const pos = m.attributes.position.array, idx = m.index.array;
    // teeth and tongue (face uv.x >= 0.5) are not body surface; forearms, hands, shins and feet never reach the
    // trunk / head slices (the map only serves the trunk, the neck and the head)
    const n = pos.length / 3, skip = new Uint8Array(n), uv = m.attributes.uv?.array, pt = m.attributes._PART?.array;
    for (let v = 0; v < n; v++) {
      if (pt && FAR_PART[pt[v]]) skip[v] = 1;
      else if (uv && key === 'face' && uv[v * 2] >= 0.5) skip[v] = 1;
      else if (uv && key === 'skin' && isMouthBag(uv[v * 2], uv[v * 2 + 1], pos[v * 3], pos[v * 3 + 1], R.mouth, R.eyeMid[1])) skip[v] = 1;
    }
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
  for (const { pos, idx, skip } of surfaces(asset, R)) {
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
  return { y0, dy, NL, cz, rad, has, prof, limb: limbTriangles(asset), memo: new Map(), yTop: Number.isFinite(yTop) ? yTop : R.height };
}

/** Skin + cloth triangles of the limb parts (5..16), bucketed by the part of their first vertex: Float32Array of
 *  9 floats per triangle, plus centroids (3 floats) for quick rejection. */
function limbTriangles(asset) {
  const g = asset.geo, cnt = new Uint32Array(17), srcs = [];
  for (const key of ['skin', 'cloth']) {
    const m = g?.[key]; if (!m || !m.attributes?.position || !m.index || !m.attributes._PART) continue;
    const idx = m.index.array, pt = m.attributes._PART.array;
    for (let t = 0; t < idx.length; t += 3) cnt[pt[idx[t]]]++;
    srcs.push({ P: m.attributes.position.array, N: m.attributes.normal?.array, idx, pt });
  }
  const out = Array.from({ length: 17 }, (_, p) => ({ n: 0, t: new Float32Array(p ? cnt[p] * 9 : 0), c: new Float32Array(p ? cnt[p] * 3 : 0), up: new Int8Array(p ? cnt[p] : 0) }));
  for (const { P, N, idx, pt } of srcs) {
    for (let tr = 0; tr < idx.length; tr += 3) {
      const p = pt[idx[tr]]; if (p < 1) continue;
      const L = out[p], i = L.n++, o = i * 9, t = L.t, c = L.c;
      const a = idx[tr] * 3; let b = idx[tr + 1] * 3, d = idx[tr + 2] * 3;
      // orientation: the winding is flipped where the authored normals disagree, so that (b - a) x (c - a) points outward
      const e1x = P[b] - P[a], e1y = P[b + 1] - P[a + 1], e1z = P[b + 2] - P[a + 2], e2x = P[d] - P[a], e2y = P[d + 1] - P[a + 1], e2z = P[d + 2] - P[a + 2];
      const fx = e1y * e2z - e1z * e2y; let fy = e1z * e2x - e1x * e2z; const fz = e1x * e2y - e1y * e2x;
      if (N && fx * (N[a] + N[b] + N[d]) + fy * (N[a + 1] + N[b + 1] + N[d + 1]) + fz * (N[a + 2] + N[b + 2] + N[d + 2]) < 0) { const tmp = b; b = d; d = tmp; fy = -fy; }
      for (let q = 0; q < 3; q++) { t[o + q] = P[a + q]; t[o + 3 + q] = P[b + q]; t[o + 6 + q] = P[d + q]; c[i * 3 + q] = (P[a + q] + P[b + q] + P[d + q]) / 3; }
      L.up[i] = fy < 0 ? -1 : 1;   // vertical facing of the outward normal
    }
  }
  return out.map(({ t, c, up }) => {
    const n = up.length;
    let ext = 0;                                                  // largest centroid-to-corner distance (query padding)
    for (let i = 0; i < n; i++) for (let j = 0; j < 3; j++) ext = Math.max(ext, Math.hypot(t[i * 9 + j * 3] - c[i * 3], t[i * 9 + j * 3 + 1] - c[i * 3 + 1], t[i * 9 + j * 3 + 2] - c[i * 3 + 2]));
    // uniform grid over the triangle centroids (counting sort): cell lists for box queries
    const G = 0.02, lo = [Infinity, Infinity, Infinity], hi = [-Infinity, -Infinity, -Infinity];
    for (let i = 0; i < n * 3; i++) { const q = i % 3; if (c[i] < lo[q]) lo[q] = c[i]; if (c[i] > hi[q]) hi[q] = c[i]; }
    if (!n) lo.fill(0);
    const dim = n ? [0, 1, 2].map((q) => Math.max(1, Math.floor((hi[q] - lo[q]) / G) + 1)) : [1, 1, 1];
    const cellOf = (i) => (Math.min(dim[0] - 1, Math.floor((c[i * 3] - lo[0]) / G)) * dim[1] + Math.min(dim[1] - 1, Math.floor((c[i * 3 + 1] - lo[1]) / G))) * dim[2] + Math.min(dim[2] - 1, Math.floor((c[i * 3 + 2] - lo[2]) / G));
    const start = new Uint32Array(dim[0] * dim[1] * dim[2] + 1), order = new Uint32Array(n);
    for (let i = 0; i < n; i++) start[cellOf(i) + 1]++;
    for (let i = 1; i < start.length; i++) start[i] += start[i - 1];
    const fill = start.slice(0, -1);
    for (let i = 0; i < n; i++) order[fill[cellOf(i)]++] = i;
    return { t, c, up, ext, grid: { G, lo, dim, start, order } };
  });
}

/** Call f(i) for every triangle of limb list Lm whose centroid cell overlaps the box [a - pad, b + pad]. */
function forTris(Lm, a, b, pad, f) {
  const { G, lo, dim, start, order } = Lm.grid, r0 = [], r1 = [];
  for (let q = 0; q < 3; q++) {
    r0[q] = Math.max(0, Math.floor((Math.min(a[q], b[q]) - pad - lo[q]) / G));
    r1[q] = Math.min(dim[q] - 1, Math.floor((Math.max(a[q], b[q]) + pad - lo[q]) / G));
    if (r0[q] > r1[q]) return;
  }
  for (let x = r0[0]; x <= r1[0]; x++) for (let y = r0[1]; y <= r1[1]; y++) {
    const base = (x * dim[1] + y) * dim[2];
    for (let i = start[base + r0[2]], e = start[base + r1[2] + 1]; i < e; i++) f(order[i]);
  }
}

const NT = 16;
/**
 * Tube map of a limb segment a -> b: the limb surface (triangles of the given parts) sliced perpendicular to the
 * axis at nL levels, ray-cast from the axis at NT angles (innermost hit), plus the centre of each cross-section.
 */
function tubeMap(M, parts, a, b, nL, maxR, ext = 0) {
  // memoised per asset (the A and B builds share their long-bone maps)
  const key = `${parts}|${a.map((v) => v.toFixed(5))}|${b.map((v) => v.toFixed(5))}|${nL}|${maxR.toFixed(5)}|${ext.toFixed(5)}`;
  let T = M.memo.get(key);
  if (!T) { T = tubeMapRaw(M, parts, a, b, nL, maxR, ext); M.memo.set(key, T); }
  return T;
}
function tubeMapRaw(M, parts, a, b, nL, maxR, ext) {
  const d0 = sub(b, a), L0 = len(d0), dn = mul(d0, 1 / (L0 || 1));
  const A = madd(a, dn, -ext), L = L0 + 2 * ext;
  const u = ortho(Math.abs(dn[1]) < 0.9 ? Y : Z, dn), w = cross(dn, u), ds = L / (nL - 1);
  const segs = Array.from({ length: nL }, () => []), lx = new Float64Array(3), ls = new Float64Array(3), lz = new Float64Array(3), ex = new Float64Array(4);
  const Bn = madd(A, dn, L);
  for (const part of parts) {
    const { t, c } = M.limb[part], te = Math.min(0.012, M.limb[part].ext);
    const reach = maxR * 1.5 + te, r2 = reach * reach;   // rays stop at 1.5 maxR; te covers the triangle size
    forTris(M.limb[part], A, Bn, reach, (i) => {
      const qx = c[i * 3] - A[0], qy = c[i * 3 + 1] - A[1], qz = c[i * 3 + 2] - A[2];
      const sc = qx * dn[0] + qy * dn[1] + qz * dn[2];
      if (sc < -te || sc > L + te) return;
      const px = qx - dn[0] * sc, py = qy - dn[1] * sc, pz = qz - dn[2] * sc;
      if (px * px + py * py + pz * pz > r2) return;
      let lo = Infinity, hi = -Infinity;
      for (let j = 0; j < 3; j++) {
        const vx = t[i * 9 + j * 3] - A[0], vy = t[i * 9 + j * 3 + 1] - A[1], vz = t[i * 9 + j * 3 + 2] - A[2];
        ls[j] = vx * dn[0] + vy * dn[1] + vz * dn[2]; lx[j] = vx * u[0] + vy * u[1] + vz * u[2]; lz[j] = vx * w[0] + vy * w[1] + vz * w[2];
        if (ls[j] < lo) lo = ls[j]; if (ls[j] > hi) hi = ls[j];
      }
      const l0 = Math.max(0, Math.ceil(lo / ds)), l1 = Math.min(nL - 1, Math.floor(hi / ds));
      for (let l = l0; l <= l1; l++) {
        const S = l * ds; let n = 0;
        for (let j = 0; j < 3 && n < 2; j++) {
          const j2 = (j + 1) % 3, da = ls[j] - S, db = ls[j2] - S;
          if ((da < 0) === (db < 0)) continue;
          const f = da / (da - db); ex[n * 2] = lx[j] + (lx[j2] - lx[j]) * f; ex[n * 2 + 1] = lz[j] + (lz[j2] - lz[j]) * f; n++;
        }
        if (n === 2) segs[l].push(ex[0], ex[1], ex[2], ex[3]);
      }
    });
  }
  const rad = new Float64Array(nL * NT).fill(Infinity), cx = new Float64Array(nL), czz = new Float64Array(nL), DA = (Math.PI * 2) / NT;
  for (let l = 0; l < nL; l++) {
    const q = segs[l], o = l * NT;
    for (let i = 0; i < q.length; i += 4) {
      const ax = q[i], az = q[i + 1], bx = q[i + 2], bz = q[i + 3], t1 = Math.atan2(ax, az);
      let dd = Math.atan2(bx, bz) - t1;
      if (dd > Math.PI) dd -= Math.PI * 2; else if (dd < -Math.PI) dd += Math.PI * 2;
      const lo = dd >= 0 ? t1 : t1 + dd, ks = Math.ceil((lo - 1e-9) / DA), ke = Math.floor((lo + Math.abs(dd) + 1e-9) / DA);
      const exx = bx - ax, ezz = bz - az;
      for (let kk = ks; kk <= ke; kk++) {
        const ai = ((kk % NT) + NT) % NT, sx = Math.sin(ai * DA), sz = Math.cos(ai * DA), den = sx * ezz - sz * exx;
        if (Math.abs(den) < 1e-12) continue;
        const tt = (ax * ezz - az * exx) / den;
        if (tt > 1e-5 && tt < rad[o + ai] && tt < maxR * 1.5) rad[o + ai] = tt;
      }
    }
    let sx = 0, sz = 0, nn = 0;
    for (let ai = 0; ai < NT; ai++) { const r = rad[o + ai]; if (Number.isFinite(r)) { sx += Math.sin(ai * DA) * r; sz += Math.cos(ai * DA) * r; nn++; } }
    if (nn >= NT * 0.75) { cx[l] = sx / nn; czz[l] = sz / nn; }
  }
  return { A, dn, u, w, L, nL, ds, rad, cx, cz: czz };
}
/** Pull p inside a tube map with margin m (radially toward the axis); points beyond the ends are left alone. */
const fitTube = (T, m) => (p) => {
  const q = sub(p, T.A), s = dot(q, T.dn);
  if (s < 0 || s > T.L) return p;
  const x = dot(q, T.u), z = dot(q, T.w), r = Math.hypot(x, z);
  const l = clamp(s / T.ds, 0, T.nL - 1), L0 = Math.floor(l), L1 = Math.min(T.nL - 1, L0 + 1);
  let a = ((Math.atan2(x, z) / (Math.PI * 2)) * NT) % NT; if (a < 0) a += NT;
  const A0 = Math.floor(a) % NT, A1 = (A0 + 1) % NT;
  const lim = Math.min(T.rad[L0 * NT + A0], T.rad[L0 * NT + A1], T.rad[L1 * NT + A0], T.rad[L1 * NT + A1]) - m;
  if (!Number.isFinite(lim) || r <= lim) return p;
  const f = Math.max(0, lim) / (r || 1);
  return madd(madd(madd(T.A, T.dn, s), T.u, x * f), T.w, z * f);
};
/**
 * Signed distance to the body surface (positive = outside) from the triangles of the given parts whose centroid lies
 * within rad of centre: nearest triangle, sign from its outward normal. Local and exact where the radial maps are not
 * (layered garments over the shoulder).
 */
function localSdf(M, parts, centre, rad, reach = 0.025) {
  const T = [];
  for (const part of parts) {
    const { t, c } = M.limb[part];
    forTris(M.limb[part], centre, centre, rad, (i) => {
      const dx = c[i * 3] - centre[0], dy = c[i * 3 + 1] - centre[1], dz = c[i * 3 + 2] - centre[2];
      if (dx * dx + dy * dy + dz * dz < rad * rad) for (let j = 0; j < 9; j++) T.push(t[i * 9 + j]);
    });
  }
  const Q = new Float64Array(T), n = Q.length / 9, N = new Float64Array(n * 3), cp = new Float64Array(3);
  for (let i = 0; i < n; i++) {
    const o = i * 9, f = norm(cross([Q[o + 3] - Q[o], Q[o + 4] - Q[o + 1], Q[o + 5] - Q[o + 2]], [Q[o + 6] - Q[o], Q[o + 7] - Q[o + 1], Q[o + 8] - Q[o + 2]]));
    N[i * 3] = f[0]; N[i * 3 + 1] = f[1]; N[i * 3 + 2] = f[2];
  }
  // grid over the triangles' bounding boxes (cell G): queries only look `reach` around p; farther = no answer
  const G = 0.015, lo = [centre[0] - rad - 0.05, centre[1] - rad - 0.05, centre[2] - rad - 0.05], D = Math.ceil((2 * rad + 0.1) / G);
  const cells = new Array(D * D * D);
  for (let i = 0; i < n; i++) {
    const o = i * 9, r0 = [], r1 = [];
    for (let q = 0; q < 3; q++) {
      r0[q] = clamp(Math.floor((Math.min(Q[o + q], Q[o + 3 + q], Q[o + 6 + q]) - lo[q]) / G), 0, D - 1);
      r1[q] = clamp(Math.floor((Math.max(Q[o + q], Q[o + 3 + q], Q[o + 6 + q]) - lo[q]) / G), 0, D - 1);
    }
    for (let x = r0[0]; x <= r1[0]; x++) for (let y = r0[1]; y <= r1[1]; y++) for (let z = r0[2]; z <= r1[2]; z++) {
      const key = (x * D + y) * D + z; (cells[key] || (cells[key] = [])).push(i);
    }
  }
  const stamp = new Uint32Array(n); let gen = 0;
  const hit = [0, 0, 0], nrm = [0, 0, 0];
  /** Signed distance (positive = outside) when a surface lies within `reach` of p, else +Infinity. */
  const sdf = (p) => {
    let best = reach, sg = 1, w = -1, any = false; gen++;
    const x0 = clamp(Math.floor((p[0] - reach - lo[0]) / G), 0, D - 1), x1 = clamp(Math.floor((p[0] + reach - lo[0]) / G), 0, D - 1);
    const y0 = clamp(Math.floor((p[1] - reach - lo[1]) / G), 0, D - 1), y1 = clamp(Math.floor((p[1] + reach - lo[1]) / G), 0, D - 1);
    const z0 = clamp(Math.floor((p[2] - reach - lo[2]) / G), 0, D - 1), z1 = clamp(Math.floor((p[2] + reach - lo[2]) / G), 0, D - 1);
    for (let x = x0; x <= x1; x++) for (let y = y0; y <= y1; y++) for (let z = z0; z <= z1; z++) {
      const L = cells[(x * D + y) * D + z]; if (!L) continue;
      for (const i of L) {
        if (stamp[i] === gen) continue; stamp[i] = gen;
        closestOnTri(p[0], p[1], p[2], Q, i * 9, cp);
        const ex = p[0] - cp[0], ey = p[1] - cp[1], ez = p[2] - cp[2], d = Math.sqrt(ex * ex + ey * ey + ez * ez);
        if (d > best + 1e-9) continue;
        const dd = (ex * N[i * 3] + ey * N[i * 3 + 1] + ez * N[i * 3 + 2]) / (d || 1);
        if (d < best - 1e-9 || Math.abs(dd) > w) { sg = dd; w = Math.abs(dd); hit[0] = cp[0]; hit[1] = cp[1]; hit[2] = cp[2]; nrm[0] = N[i * 3]; nrm[1] = N[i * 3 + 1]; nrm[2] = N[i * 3 + 2]; }
        best = Math.min(best, d); any = true;
      }
    }
    return any ? (sg < 0 ? -best : best) : Infinity;
  };
  /** Inside with margin m. The nearest face's side is trusted only within `far` of it: sleeves pierce the trunk, so a
   *  point deep in the shoulder can be nearest to the inner face of a sleeve opening and read as "outside". */
  sdf.inside = (p, m, far) => { const d = sdf(p); return d < -m || d > far; };
  /** fit: p moved to m under the nearest surface point when it is less than m inside (and not beyond `far`) */
  sdf.fit = (m, far) => (p) => { const d = sdf(p); return d > -m && d <= far ? madd(hit, nrm, -m) : p; };
  return sdf;
}
/** Closest point on triangle Q[o .. o + 9] to (px, py, pz), written to out (Ericson, Real-Time Collision Detection 5.1.5). */
function closestOnTri(px, py, pz, Q, o, out) {
  const ax = Q[o], ay = Q[o + 1], az = Q[o + 2], abx = Q[o + 3] - ax, aby = Q[o + 4] - ay, abz = Q[o + 5] - az, acx = Q[o + 6] - ax, acy = Q[o + 7] - ay, acz = Q[o + 8] - az;
  const set = (u, v) => { out[0] = ax + abx * u + acx * v; out[1] = ay + aby * u + acy * v; out[2] = az + abz * u + acz * v; };
  const apx = px - ax, apy = py - ay, apz = pz - az, d1 = abx * apx + aby * apy + abz * apz, d2 = acx * apx + acy * apy + acz * apz;
  if (d1 <= 0 && d2 <= 0) return set(0, 0);
  const bpx = apx - abx, bpy = apy - aby, bpz = apz - abz, d3 = abx * bpx + aby * bpy + abz * bpz, d4 = acx * bpx + acy * bpy + acz * bpz;
  if (d3 >= 0 && d4 <= d3) return set(1, 0);
  const vc = d1 * d4 - d3 * d2;
  if (vc <= 0 && d1 >= 0 && d3 <= 0) return set(d1 / (d1 - d3), 0);
  const cpx = apx - acx, cpy = apy - acy, cpz = apz - acz, d5 = abx * cpx + aby * cpy + abz * cpz, d6 = acx * cpx + acy * cpy + acz * cpz;
  if (d6 >= 0 && d5 <= d6) return set(0, 1);
  const vb = d5 * d2 - d1 * d6;
  if (vb <= 0 && d2 >= 0 && d6 <= 0) return set(0, d2 / (d2 - d6));
  const va = d3 * d6 - d5 * d4;
  if (va <= 0 && d4 - d3 >= 0 && d5 - d6 >= 0) { const w = (d4 - d3) / ((d4 - d3) + (d5 - d6)); return set(1 - w, w); }
  const den = 1 / (va + vb + vc);
  return set(vb * den, vc * den);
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
export function buildAnatomy(asset, detail = 'A', opts = {}) {
  const R = rigOf(asset), k = R.k, hi = detail !== 'B';
  let M = _maps.get(asset);
  if (!M) { M = bodyMap(asset, R); _maps.set(asset, M); }
  const B = new Builder();
  B.noFit = opts.fit === false;                                 // debugging: raw layout without the containment fits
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
  const capIn = (part, m) => { const C = capsule(part); return (p) => { const ab = sub(C.b, C.a), t = clamp(dot(sub(p, C.a), ab) / Math.max(1e-9, dot(ab, ab)), 0, 1); return len(sub(p, madd(C.a, ab, t))) < C.r - m; }; };
  // shoulder girdle: the trunk map does not see past the sleeve seams, so a point inside the upper arm capsule is
  // accepted as it is (the garments' sleeve tubes pierce the trunk; the test checks the real surface)
  const SHOULDER = (s) => { const inArm = capIn(s > 0 ? 5 : 8, 0.012 * k); return (p) => (inArm(p) ? p : BODY(p)); };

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
  const sockets = [R.eyeL, R.eyeR].map((e) => ({ c: add(e, [0, 0.001 * k, 0.009 * k]), r: 0.0195 * k }));
  const nasal = { c: [0, eyeY - 0.032 * k, eyeZ + 0.022 * k], r: 0.0135 * k };
  const dent = (p) => {                                         // eye sockets and the flat skull base
    for (const s of [...sockets, nasal]) { const d = sub(p, s.c), l = len(d); if (l < s.r) p = madd(s.c, d, s.r / (l || 1)); }
    const yb = yBase(p[2]);
    if (p[1] < yb) p = [p[0], yb, p[2]];
    // maxilla: the face narrows below the cheekbones toward the upper teeth
    const yc = eyeY - 0.022 * k;
    if (p[1] < yc && p[2] > zc) {
      const t = clamp((yc - p[1]) / Math.max(1e-6, yc - headY0), 0, 1), xm = (0.058 - 0.026 * t) * k;
      if (Math.abs(p[0]) > xm) p = [Math.sign(p[0]) * xm, p[1], p[2]];
    }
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
    const [la, lo] = hi ? [12, 16] : [6, 8];
    B.ellipsoid(C, X, Y, Z, 1, 1, 1, la, lo, (p, l) => dent(madd(C, l, outerR(norm(l)))));
    const [la2, lo2] = hi ? [6, 9] : [4, 6];
    B.ellipsoid(Ccav, X, Y, Z, 1, 1, 1, la2, lo2, (p, l) => { const d = norm(l); return madd(Ccav, d, cavityR(d)); }, -1);
    const crE = B.end([BODY]), outerC = crE.comps[0], cav = crE.comps[1];
    // exact radius of a component along unit d from o (ray against its final, fitted triangles)
    const compHit = (comp, o, d) => {
      let best = Infinity;
      const P = B.P, I = B.I, dx = d[0], dy = d[1], dz = d[2];
      for (let i = comp.i0; i < comp.i1; i += 3) {
        const a = I[i] * 3, b = I[i + 1] * 3, c = I[i + 2] * 3;
        const e1x = P[b] - P[a], e1y = P[b + 1] - P[a + 1], e1z = P[b + 2] - P[a + 2], e2x = P[c] - P[a], e2y = P[c + 1] - P[a + 1], e2z = P[c + 2] - P[a + 2];
        const hx = dy * e2z - dz * e2y, hy = dz * e2x - dx * e2z, hz = dx * e2y - dy * e2x, det = e1x * hx + e1y * hy + e1z * hz;
        if (Math.abs(det) < 1e-14) continue;
        const sx = o[0] - P[a], sy = o[1] - P[a + 1], sz = o[2] - P[a + 2], u = (sx * hx + sy * hy + sz * hz) / det; if (u < 0 || u > 1) continue;
        const qx = sy * e1z - sz * e1y, qy = sz * e1x - sx * e1z, qz = sx * e1y - sy * e1x, v = (dx * qx + dy * qy + dz * qz) / det; if (v < 0 || u + v > 1) continue;
        const t = (e2x * qx + e2y * qy + e2z * qz) / det; if (t > 0 && t < best) best = t;
      }
      return best;
    };
    {                                                           // the coarse outer facets cut chords: keep the cavity 3 mm under them
      const seen = new Set();
      for (let i = cav.i0; i < cav.i1; i++) {
        const v = B.I[i]; if (seen.has(v)) continue; seen.add(v);
        const p = [B.P[v * 3], B.P[v * 3 + 1], B.P[v * 3 + 2]], d = sub(p, Ccav), l = len(d), u = mul(d, 1 / (l || 1));
        const lim = compHit(outerC, Ccav, u) - 0.003 * k;
        if (Number.isFinite(lim) && l > lim) { const q = madd(Ccav, u, Math.max(0.01 * k, lim)); B.P[v * 3] = q[0]; B.P[v * 3 + 1] = q[1]; B.P[v * 3 + 2] = q[2]; }
      }
    }
    // exact cavity radius along d: keeps the brain inside
    const cavHit = (d) => { const t = compHit(cav, Ccav, d); return Number.isFinite(t) ? t : cavityR(d); };
    // mandible: U-shaped band from one jaw joint around the chin to the other
    const jb = bone('Jaw', 'Head');
    const yJ = mo.yLo - 0.004 * k, zChin = Math.min(mo.zF + 0.002 * k, surfAt(M, yJ, 0)[2] - 0.012 * k);
    const halfAt = (y) => Math.min(mapR(M, y, Math.PI / 2), mapR(M, y, -Math.PI / 2));
    const jx = (y, want) => Math.min(want * k, halfAt(y) - 0.011 * k);
    const cond = (s) => [s * jx(eyeY - 0.04 * k, 0.05), eyeY - 0.04 * k, zc + 0.004 * k];
    const zA = zc + 0.01 * k, xa = jx(yJ + 0.006 * k, 0.047), zj = (f) => zA + (zChin - zA) * f;
    const ang = (s) => [s * xa, yJ + 0.002 * k, zA];
    const body1 = (s) => [s * xa * 0.86, yJ - 0.007 * k, zj(0.45)];
    const body2 = (s) => [s * xa * 0.52, yJ - 0.009 * k, zj(0.82)];
    const ctrl = [cond(-1), ang(-1), body1(-1), body2(-1), [0, yJ - 0.008 * k, zChin], body2(1), body1(1), ang(1), cond(1)];
    if (hi) {
      el('mandible', TISSUE.BONE, jb);
      const path = spline(ctrl, 9);
      const hgt = path.map((_, i) => { const t = Math.abs(i / 8 - 0.5) * 2; return (0.012 + 0.006 * t) * k; });
      const rings = path.map((c, i) => {                        // band: wide in its own plane, thin across (outward)
        const t = norm(sub(path[Math.min(8, i + 1)], path[Math.max(0, i - 1)]));
        const w = ortho(norm([c[0], 0, Math.max(0, c[2] - zc) * 0.7 + 1e-4]), t), u = norm(cross(w, t));
        return P4R.map(([a, b2]) => madd(madd(c, u, a * hgt[i]), w, b2 * 0.0052 * k));
      });
      B.loft(rings, 'flat');
      B.end([BODY]);
    }
    // brain: two hemispheres + cerebellum inside the cavity
    const cer = { c: [0, cavFloor(zc - 0.03 * k) + 0.018 * k, Ccav[2] - 0.045 * k], ax: X, ay: Y, az: Z, r: [0.042 * k, 0.019 * k, 0.026 * k] };
    const inCav = (p, s) => { const d = sub(p, Ccav), l = len(d); const lim = cavHit(mul(d, 1 / (l || 1))) * s; return l > lim ? madd(Ccav, d, lim / l) : p; };
    for (const s of hi ? [1, -1] : [0]) {
      el(s ? (s > 0 ? 'brain.L' : 'brain.R') : 'brain', TISSUE.BRAIN, hb, true);
      const hc = add(Ccav, [s * 0.03 * k, 0.004 * k, 0.004 * k]);
      const [a1, o1] = hi ? [6, 9] : [4, 7];
      B.ellipsoid(hc, X, Y, Z, s ? 0.05 * k : 0.08 * k, 0.07 * k, 0.1 * k, a1, o1, (p) => {
        if (s && p[0] * s < 0.0015 * k) p = [s * 0.0015 * k, p[1], p[2]];   // the longitudinal fissure
        return inCav(outOfEllipsoid(cer, 1.12)(p), 0.94);
      });
      B.end();
    }
    if (hi) {
      el('cerebellum', TISSUE.BRAIN, hb, true);
      B.ellipsoid(cer.c, X, Y, Z, cer.r[0], cer.r[1], cer.r[2], 5, 8, (p) => inCav(p, 0.92));
      B.end();
      for (const [s, e0] of [[1, R.eyeL], [-1, R.eyeR]]) {
        // centred on the eye joint, inside the face mesh's own eyeball (its vertices with u < 0.5 on this side)
        const e = e0; let r = 0.0112 * k;
        const f = asset.geo?.face;
        if (f) {
          const fp = f.attributes.position.array, fu = f.attributes.uv.array; let m = Infinity;
          for (let v = 0; v < fp.length / 3; v++) if (fu[v * 2] < 0.5 && Math.sign(fp[v * 3]) === s) m = Math.min(m, Math.hypot(fp[v * 3] - e[0], fp[v * 3 + 1] - e[1], fp[v * 3 + 2] - e[2]));
          if (Number.isFinite(m)) r = Math.min(r, m - 0.0012);
        }
        el(s > 0 ? 'eye.L' : 'eye.R', TISSUE.EYE, hb, true);
        B.ellipsoid(e, X, Z, Y, r, r, r, 4, 6);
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
  const RIB_PATH = fitBody(0.02 * k), RIB_FIT = fitBody(0.01 * k);
  const axilla = (s) => {                                         // local exact body surface around the armpit (memoised)
    let ax = M.memo.get(`axilla${s}`);
    if (!ax) {
      const y = yF(0.72), E = ribE(y), c = [s * E.a * 0.95, y, E.cz];
      ax = { c, sdf: localSdf(M, [2, 3, s > 0 ? 5 : 8], c, 0.1 * k) }; M.memo.set(`axilla${s}`, ax);
    }
    return ax;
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
          path.push(RIB_PATH([s * E.a * Math.sin(al), y, E.cz - E.b * Math.cos(al)]));   // centre line >= 20 mm under the surface
        }
        const b2 = i < 3 ? bone('Spine2') : bone('Spine1', 'Spine2');
        el(`rib${i + 1}.${s > 0 ? 'L' : 'R'}`, TISSUE.BONE, b2);
        B.loft(tube(path, 0.0034 * k, P4, 'flat', Y, 0.0062 * k), 'flat');
        // cloth folds at the armpit make small pockets that the radial map smooths over: exact local fit there
        const ax = axilla(s), near = ax.sdf.fit(0.0045 * k, 0.02 * k);
        B.end([RIB_FIT, (p) => (len(sub(p, ax.c)) < 0.07 * k ? near(p) : p)]);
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
    const axs = [axilla(1), axilla(-1)].map((ax) => ({ c: ax.c, near: ax.sdf.fit(0.0045 * k, 0.02 * k) }));
    B.end([RIB_FIT, (p) => { for (const ax of axs) if (len(sub(p, ax.c)) < 0.07 * k) return ax.near(p); return p; }]);
  }

  // ================================================================== SHOULDER GIRDLE: clavicles, scapulae
  const backPoint = (y, x) => {                                 // body surface point at the back with lateral offset x
    let best = [x, y, back(y) + 0.01 * k];
    for (let i = 0; i <= 40; i++) {
      const th = Math.PI - Math.sign(x || 1) * (i / 40) * (Math.PI / 2), p = surfAt(M, y, th);
      if (!Number.isFinite(p[0]) || !Number.isFinite(p[2])) break;
      if (Math.abs(p[0]) >= Math.abs(x)) { best = p; break; }
      best = p;
    }
    return best;
  };
  for (const [s, S] of [[1, 'Left'], [-1, 'Right']]) {
    const sb = bone(`${S}Shoulder`, 'Spine2'), arm = R.hd(`${S}Arm`);
    const yN = yF(0.9), notch = [s * 0.018 * k, yN, front(yN) - 0.02 * k];
    // acromial end: 12 mm over the shoulder joint where the shoulder is round; where layered garments leave a groove
    // over the joint (the radial trunk map cannot see it), the highest spot whose probes are all under the surface
    let sdf = M.memo.get(`shoulderSdf${s}`);
    if (!sdf) { sdf = localSdf(M, [1, 2, s > 0 ? 5 : 8], arm, 0.11 * k); M.memo.set(`shoulderSdf${s}`, sdf); }
    // control points (memoised per asset): acromial end 12 mm over the shoulder joint, mid points on a gently arched
    // line; where layered garments leave a groove over the shoulder or at the collar (the radial trunk map cannot see
    // it) each point is lowered / moved back until its probes are under the surface (exact local signed distance)
    let ctrl = M.memo.get(`clavicle${s}`);
    if (!ctrl) {
      const rC = 0.0058 * k;
      const inside = (c) => [[0, 0, 0], [0, 1, 0], [0, -1, 0], [1, 0, 0], [-1, 0, 0], [0, 0, 1], [0, 0, -1]].every((u) => sdf.inside(madd(c, u, rC), 0.004 * k, 0.02 * k));
      let acr = [arm[0] - s * 0.012 * k, arm[1] + 0.012 * k, arm[2] - 0.004 * k];
      search: for (let dy = 0.012; dy >= -0.05; dy -= 0.004) {
        for (const dx of [0.012, 0.004, 0.02, 0.028, 0.036, 0.044]) {
          const c = [arm[0] - s * dx * k, arm[1] + dy * k, arm[2] - 0.004 * k];
          if (inside(c)) { acr = c; break search; }
        }
      }
      const pts = [0.45, 0.72].map((t, i) => {
        let c = lerp(notch, acr, t);
        if (i === 0) { c[2] += 0.012 * k; c[1] += 0.004 * k; }
        for (let j = 0; j < 14 && !inside(c); j++) c = [c[0], c[1] - 0.003 * k, c[2] - 0.002 * k];
        return c;
      });
      ctrl = [notch, pts[0], pts[1], acr];
      M.memo.set(`clavicle${s}`, ctrl);
    }
    const acr = ctrl[3];
    el(`clavicle.${s > 0 ? 'L' : 'R'}`, TISSUE.BONE, sb);
    if (hi) B.loft(tube(spline(ctrl, 5), 0.0058 * k, P4R, 'flat', Y), 'flat');
    else B.loft(tube(ctrl, 0.006 * k, P4R, 'flat', Y), 'flat');
    const near = sdf.fit(0.004 * k, 0.02 * k), far = SHOULDER(s);
    B.end([(p) => (len(sub(p, arm)) < 0.08 * k ? near(p) : far(p))]);
    boneSeg.push({ part: partOf(sb), element: B.els.length - 1, a: notch, b: acr, r: 0.0058 * k });
    if (hi) {
      // scapula: a thin triangular plate on the back, glenoid near the shoulder joint, inferior angle below
      const yT = arm[1] - 0.004 * k, yB = arm[1] - 0.15 * k, xs = [0.105, 0.098, 0.085].map((v) => v * k);
      const ys = [yT, (yT + yB) / 2, yB], wd = [0.05, 0.032, 0.006].map((v) => v * k);
      const rings = ys.map((y, i) => {
        const pc = backPoint(y, s * xs[i]), pa = backPoint(y, s * (xs[i] - 0.03 * k)), pb = backPoint(y, s * (xs[i] + 0.03 * k));
        const tan = norm(sub(pb, pa)), nrm = norm(cross(tan, Y)), inward = dot(nrm, [0, 0, 1]) > 0 ? nrm : mul(nrm, -1);
        const c = madd(pc, inward, 0.02 * k);
        return P4R.map(([a, b2]) => madd(madd(c, tan, a * wd[i] * s), inward, b2 * 0.0045 * k));
      });
      el(`scapula.${s > 0 ? 'L' : 'R'}`, TISSUE.BONE, sb);
      B.loft(rings, 'flat');
      B.end([SHOULDER(s)]);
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
    const T = tubeMap(M, part === 5 || part === 8 ? [part, 2] : [part], p0, p1, 12, rS * 4 + 0.03 * k, 0.03 * k);
    const fits = [fitCapsule(part, 0.0075 * k), fitTube(T, 0.0045 * k)];
    if (part === 5 || part === 8) {             // humeral head: garment grooves over the shoulder (see the clavicles)
      const sdf = M.memo.get(`shoulderSdf${part === 5 ? 1 : -1}`), near = sdf.fit(0.0045 * k, 0.02 * k);
      fits.push((p) => (len(sub(p, a)) < 0.05 * k ? near(p) : p));
    }
    B.end(fits);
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
        const T = tubeMap(M, [pa + 2], a, b, hi ? 6 : 8, Math.max(hw, ht) * 3, 0.004 * k);
        B.end(/Thumb/.test(R.names?.[bn] || '') ? [fitTube(T, 0.0019 * k)] : [fitCapsule(pa + 2, 0.002 * k), fitTube(T, 0.0019 * k)]);   // the thumb lies off the hand capsule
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
        const T = tubeMap(M, [pl + 2], a, b, 8, Math.max(hw, ht) * 3, 0.01 * k);
        B.end([fitCapsule(pl + 2, 0.006 * k), fitTube(T, 0.0035 * k)]);
      };
      const footY = (an[1] + ball[1]) / 2;
      if (hi) {
        box(`tarsals.${side}`, [an[0] - fdir[0] * 0.04 * k, footY - 0.012 * k, an[2] - fdir[2] * 0.04 * k], madd(an, fdir, 0.035 * k), fb, 0.017 * k, 0.015 * k);
        for (const [j, o] of [[1, -0.017], [2, 0.0], [3, 0.017]]) box(`metatarsal${j}.${side}`, madd(madd(an, fdir, 0.045 * k), lat, o * k), madd(madd(ball, lat, o * k), fdir, -0.004 * k), fb, 0.0045 * k, 0.0045 * k);
        const tb = bone(`${S}ToeBase`, `${S}Foot`);
        box(`hallux.${side}`, madd(madd(ball, lat, -0.016 * k), fdir, 0.006 * k), madd(lerp(ball, tip, 0.72), lat, -0.016 * k), tb, 0.0055 * k, 0.0045 * k);
        box(`toes.${side}`, madd(madd(ball, lat, 0.012 * k), fdir, 0.006 * k), madd(lerp(ball, tip, 0.55), lat, 0.014 * k), tb, 0.011 * k, 0.0035 * k);
      } else box(`foot.${side}`, [an[0] - fdir[0] * 0.04 * k, footY - 0.012 * k, an[2] - fdir[2] * 0.04 * k], ball, fb, 0.018 * k, 0.011 * k);
    }
  }

  // ================================================================== NECK: trachea, esophagus, carotids
  const yLar = mo.yLo - 0.05 * k;
  if (hi) {
    const yTop = Math.max(Math.min(yLar, R.yNeck + 0.07 * k), R.yNeck + 0.02 * k), yBif = yF(0.84);
    const tp = [[0, yTop, neckZ(yTop) + 0.45 * (front(yTop) - neckZ(yTop))], [0, R.yNeck, zRel(R.yNeck, 0.62)], [0, yBif, zRel(yBif, 0.5)]];
    el('trachea', TISSUE.CARTILAGE, bone('Neck'));
    B.loft(tube(spline(tp, 3), [0.0105, 0.0095, 0.009].map((v) => v * k), P6, 'flat', X), 'flat');
    B.end([BODY]);
    const ep = [yF(0.97), yF(0.82), yF(0.66)].map((y, i) => [0.006 * k * i, y, zSpine(y) + 0.032 * k]);
    el('esophagus', TISSUE.CARTILAGE, bone('Spine2'));
    B.loft(tube(ep, 0.0068 * k, P5, 'flat', X), 'flat');
    B.end([BODY]);
  }
  for (const [s, side] of [[1, 'L'], [-1, 'R']]) {
    vessels.push({ name: `carotid.${side}`, part: 1, bone: bone('Neck'), a: [s * 0.024 * k, R.yNeck + 0.004 * k, neckZ(R.yNeck) + 0.018 * k], b: [s * 0.03 * k, Math.max(R.yNeck + 0.03 * k, yLar + 0.01 * k), neckZ(Math.max(R.yNeck + 0.03 * k, yLar + 0.01 * k)) + 0.02 * k], radius: 0.0038 * k, flow: 1 });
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
  // each level of a lung is an ellipse filling the space between the mediastinum (wider beside the heart on the
  // left: the cardiac notch) and the inner wall of the rib cage; the base follows the diaphragm dome, the apex rounds
  for (const [s, side] of [[1, 'L'], [-1, 'R']]) {
    const yTopL = yF(0.965), wall = 0.013 * k;
    const heartY0 = hc[1] - heartE.r[1] * 0.9, heartY1 = hc[1] + heartE.r[1] * 0.7;
    const xMed = (y) => {
      const bump = s > 0 ? clamp(1 - Math.abs((y - (heartY0 + heartY1) / 2) / ((heartY1 - heartY0) / 2)), 0, 1) : 0;
      return 0.026 * k + bump * Math.max(0, hc[0] + heartE.r[0] * 0.85 - 0.026 * k);
    };
    el(`lung.${side}`, TISSUE.LUNG, bone('Spine2'), true);
    const xMid = s * (0.026 * k + ribE(yF(0.72)).a) / 2;
    B.ellipsoid([xMid, (yTopL + yF(0.6)) / 2, ribE(yF(0.72)).cz], X, Y, Z, 1, 1, 1, hi ? 7 : 3, hi ? 8 : 6, (p, l) => {
      const t = (l[1] + 1) / 2, hz = Math.hypot(l[0], l[2]) || 1, ux = l[0] / hz, uz = l[2] / hz;
      const xm = (y) => xMed(y), base = yDia(s * (xm(yF(0.62)) + 0.03 * k)) + 0.008 * k;
      const y = base + (yTopL - base) * t;
      const E = ribE(clamp(y, yF(0.55), yF(0.95))), a = E.a - wall, m = xm(y);
      const half = Math.max(0.006 * k, (a - m) / 2), cx = s * (m + half), dep = Math.max(0.01 * k, E.b - wall) * 0.86;
      const round = t > 0.6 ? Math.sqrt(Math.max(0, 1 - ((t - 0.6) / 0.4) ** 2)) : t < 0.12 ? 0.75 + 0.25 * Math.sqrt(t / 0.12) : 1;
      const r = Math.abs(l[1]) > 0.999 ? 0 : round;
      return [cx + ux * half * r, y, E.cz - 0.06 * E.b + uz * dep * r];
    });
    B.end([BODY_DEEP, outOfEllipsoid(heartE, 1.08)]);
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
    B.loft(tube(spline(ctrl, 16), 0.0125 * k, P6, 'fan', Z), 'flat');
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
      vessels.push({ name: `iliac.${side}`, part: partOf(bone('Hips')), bone: bone('Hips'), a: ao(0.26, 0.006 * s, 0.25), b: [hj[0] - s * 0.012 * k, R.yHip + 0.03 * k, Math.min(front(R.yHip + 0.03 * k) - 0.05 * k, hj[2] + 0.03 * k)], radius: 0.0055 * k, flow: 1 });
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

/** Debug / tests: the cached body map of an asset (after a build), or null. */
export function _debugMap(asset) { return _maps.get(asset) || null; }
