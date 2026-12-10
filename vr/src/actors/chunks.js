// Sculpted chunk library: every creature is assembled from irregular, hand-sculpted-looking rock / wood / metal
// chunks. A chunk is defined by a small convex point cloud (procedural generators below: boulders, hewn slabs,
// tapered limb prisms, shards, plates). From the convex hull we derive
//   - `hull`  : Float32Array of <= 24 points (generator frame) = the PHYSICAL shape used when the chunk becomes a
//               real piece (pieces.spawnConvex) on death / cut, and
//   - `geo`   : a sculpted render mesh: the hull is subdivided, its edges rounded, the surface displaced by 3D noise
//               (crooked eroded edges instead of straight polyhedron edges) and shaded with bent normals so faces
//               read as chiselled stone with soft bevels. Vertex attribute `color` carries sculpt data for the
//               shader: r = cavity/ambient occlusion, g = tint variation, b = edge wear.
// Pure data + THREE.BufferGeometry (no scene objects): usable from Node tests.
import * as THREE from 'three';
import * as CV from '../destruct/Convex.js';
import { makeRng } from '../core/math.js';

// ------------------------------------------------------------------ deterministic 3D value noise (sculpting only)
function h3(x, y, z, s) {
  let h = (Math.imul(x, 374761393) + Math.imul(y, 668265263) + Math.imul(z, 1274126177) + Math.imul(s, 362437)) | 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  h ^= h >>> 16;
  return (h >>> 0) / 4294967296;
}
/** Smooth value noise in [-1, 1]. */
export function noise3(x, y, z, s = 0) {
  const xi = Math.floor(x), yi = Math.floor(y), zi = Math.floor(z);
  let u = x - xi, v = y - yi, w = z - zi;
  u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v); w = w * w * (3 - 2 * w);
  const l = (a, b, t) => a + (b - a) * t;
  const a = l(l(h3(xi, yi, zi, s), h3(xi + 1, yi, zi, s), u), l(h3(xi, yi + 1, zi, s), h3(xi + 1, yi + 1, zi, s), u), v);
  const b = l(l(h3(xi, yi, zi + 1, s), h3(xi + 1, yi, zi + 1, s), u), l(h3(xi, yi + 1, zi + 1, s), h3(xi + 1, yi + 1, zi + 1, s), u), v);
  return l(a, b, w) * 2 - 1;
}

// ------------------------------------------------------------------ point-cloud generators (return number[] xyz)
/**
 * Generators. Conventions: boulders/slabs/plates are centred on the origin; prisms/shards start at the origin
 * (the joint) and extend along -Y (hanging limb) unless `up` is set (then +Y). Every generator takes `seed`.
 */
export const gen = {
  /** Irregular boulder inside an ellipsoid. o: { n=14, jitter=0.2, flat=0 (0..1 flattens the underside), seed } */
  boulder(rx, ry, rz, o = {}) {
    const n = o.n ?? 14, jit = o.jitter ?? 0.2, rng = makeRng(o.seed ?? 1), out = [];
    const rot = rng() * 6.283;
    for (let i = 0; i < n; i++) {
      const y = 1 - (2 * (i + 0.5)) / n, r = Math.sqrt(1 - y * y), a = i * 2.399963 + rot;
      const k = 1 + jit * (rng() * 2 - 1);
      let py = ry * y * k;
      if (o.flat) py = Math.max(py, -ry * (1 - o.flat));
      out.push(rx * r * Math.cos(a) * k, py, rz * r * Math.sin(a) * k);
    }
    return out;
  },
  /** Hewn block with chamfered corners. o: { bevel=0.22 (of the smallest half extent), jitter=0.07, taper=1 (top scale), skew=0, seed } */
  slab(sx, sy, sz, o = {}) {
    const rng = makeRng(o.seed ?? 1), out = [];
    const hx = sx / 2, hy = sy / 2, hz = sz / 2, m = Math.min(hx, hy, hz);
    const b = (o.bevel ?? 0.22) * m, j = (o.jitter ?? 0.07) * m * 2, taper = o.taper ?? 1, skew = o.skew ?? 0;
    for (let c = 0; c < 8; c++) {
      const X = c & 1 ? hx : -hx, Y = c & 2 ? hy : -hy, Z = c & 4 ? hz : -hz;
      for (let a = 0; a < 3; a++) {
        let x = X - (a === 0 ? Math.sign(X) * b : 0), y = Y - (a === 1 ? Math.sign(Y) * b : 0), z = Z - (a === 2 ? Math.sign(Z) * b : 0);
        const t = y / sy + 0.5, k = 1 + (taper - 1) * t;
        x = x * k + skew * (t - 0.5) * sx; z *= k;
        out.push(x + (rng() - 0.5) * j, y + (rng() - 0.5) * j, z + (rng() - 0.5) * j);
      }
    }
    return out;
  },
  /** Tapered many-sided limb / log from the origin along -Y (or +Y with up).
   *  o: { sides=6, rings=3, jitter=0.12, bulge=0, oval=1 (z scale), up=false, cap=0.35 (end dome, in radii), bend=0, seed } */
  prism(len, r0, r1, o = {}) {
    const rng = makeRng(o.seed ?? 1), out = [];
    const sides = o.sides ?? 6, rings = o.rings ?? 3, jit = o.jitter ?? 0.12, bulge = o.bulge ?? 0, oval = o.oval ?? 1;
    const dir = o.up ? 1 : -1, cap = o.cap ?? 0.35, bend = o.bend ?? 0;
    const tw = rng() * 6.283;
    for (let i = 0; i < rings; i++) {
      const t = rings === 1 ? 0 : i / (rings - 1);
      const r = (r0 + (r1 - r0) * t) * (1 + bulge * Math.sin(Math.PI * t));
      const off = bend * Math.sin(Math.PI * t) * len;
      for (let s = 0; s < sides; s++) {
        const a = tw + (s / sides) * 6.283 + i * 0.35, k = 1 + jit * (rng() * 2 - 1);
        out.push(Math.cos(a) * r * k, dir * len * t + (rng() - 0.5) * jit * r, Math.sin(a) * r * oval * k + off);
      }
    }
    if (cap > 0) { out.push(0, -dir * cap * r0, 0); out.push(0, dir * (len + cap * r1), 0); }
    return out;
  },
  /** Crystal / spike pointing +Y from the origin. o: { sides=5, jitter=0.15, lean=0, seed } */
  shard(len, r, o = {}) {
    const rng = makeRng(o.seed ?? 1), out = [], sides = o.sides ?? 5, jit = o.jitter ?? 0.15, tw = rng() * 6.283;
    for (let i = 0; i < 2; i++) {
      const y = i ? len * 0.38 : 0, rr = i ? r * 1.12 : r * 0.8;
      for (let s = 0; s < sides; s++) {
        const a = tw + (s / sides) * 6.283 + i * 0.5, k = 1 + jit * (rng() * 2 - 1);
        out.push(Math.cos(a) * rr * k, y + (rng() - 0.5) * jit * r, Math.sin(a) * rr * k);
      }
    }
    out.push((o.lean ?? 0) * len, len, (rng() - 0.5) * 0.2 * r);
    out.push(0, -len * 0.1, 0);
    return out;
  },
  /** Bowed armour plate / shell segment facing -Z (convex side forward). o: { bow=0.25 (of w), jitter=0.05, taper=1, seed } */
  plate(w, h, t, o = {}) {
    const rng = makeRng(o.seed ?? 1), out = [], bow = (o.bow ?? 0.25) * w, jit = (o.jitter ?? 0.05) * Math.min(w, h), taper = o.taper ?? 1;
    const nx = 5, ny = 2;
    for (let iy = 0; iy <= ny; iy++) {
      const v = iy / ny - 0.5, k = 1 + (taper - 1) * (v + 0.5);
      for (let ix = 0; ix < nx; ix++) {
        const u = ix / (nx - 1) - 0.5;
        const edge = 1 - 4 * u * u, ev = 1 - 4 * v * v * 0.35;
        const x = u * w * k + (rng() - 0.5) * jit, y = v * h + (rng() - 0.5) * jit;
        out.push(x, y, -bow * edge * ev - t * 0.5);
        if (ix === 0 || ix === nx - 1 || iy === 0 || iy === ny) out.push(x * 0.96, y * 0.96, -bow * edge * ev + t * 0.5);
      }
    }
    return out;
  },
  /** Mirror a point list across the YZ plane (left/right variants: BatchedMesh cannot mirror by negative scale). */
  mirror(points) { const o = points.slice(); for (let i = 0; i < o.length; i += 3) o[i] = -o[i]; return o; },
  /** Translate / scale helpers for composing clouds. */
  offset(points, x, y, z) { const o = points.slice(); for (let i = 0; i < o.length; i += 3) { o[i] += x; o[i + 1] += y; o[i + 2] += z; } return o; },
};

// ------------------------------------------------------------------ sculpting: hull -> detailed render mesh
const _key = (a, b) => (a < b ? a * 65536 + b : b * 65536 + a);

/**
 * Sculpt a convex point cloud. opts:
 *   detail 1|2 (subdivision levels, default 1)   round 0..1 (edge rounding / pillowing, default 0.5)
 *   rough  0..0.12 (noise displacement as a fraction of the radius, default 0.045)   freq (noise frequency, default 2.2)
 *   soft   0..1 (0 = faceted, 1 = fully smooth normals; default 0.45)               seed
 * Returns { hull, geo, radius, volume, center:[x,y,z], tris }.
 */
export function sculpt(points, opts = {}) {
  const count = (points.length / 3) | 0;
  const shape = CV.makeShape(points, count);
  if (!shape) throw new Error('sculpt: degenerate chunk');
  const cx = shape.ox, cy = shape.oy, cz = shape.oz, R = shape.radius || 0.1;
  const hull = new Float32Array(shape.n * 3);
  for (let i = 0; i < shape.n; i++) { hull[i * 3] = shape.pts[i * 3] + cx; hull[i * 3 + 1] = shape.pts[i * 3 + 1] + cy; hull[i * 3 + 2] = shape.pts[i * 3 + 2] + cz; }
  const detail = opts.detail ?? 1, round = opts.round ?? 0.5, rough = opts.rough ?? 0.045, soft = opts.soft ?? 0.45;
  const freq = (opts.freq ?? 2.2) / R, seed = (opts.seed ?? 7) | 0;
  // working mesh (centred on the centroid)
  let P = Array.from(shape.pts), T = Array.from(shape.tris.subarray(0, shape.t * 3));
  let wear = new Array(shape.n).fill(0);
  // sharp edges of the hull (dihedral angle) -> wear on their vertices
  let sharp = new Map();
  {
    const fn = [], em = new Map();
    for (let f = 0; f < T.length; f += 3) {
      const a = T[f] * 3, b = T[f + 1] * 3, c = T[f + 2] * 3;
      const ux = P[b] - P[a], uy = P[b + 1] - P[a + 1], uz = P[b + 2] - P[a + 2], vx = P[c] - P[a], vy = P[c + 1] - P[a + 1], vz = P[c + 2] - P[a + 2];
      let nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx; const l = Math.hypot(nx, ny, nz) || 1;
      fn.push(nx / l, ny / l, nz / l);
      for (let e = 0; e < 3; e++) {
        const k = _key(T[f + e], T[f + (e + 1) % 3]), fi = f / 3;
        if (em.has(k)) {
          const g = em.get(k), d = fn[g * 3] * fn[fi * 3] + fn[g * 3 + 1] * fn[fi * 3 + 1] + fn[g * 3 + 2] * fn[fi * 3 + 2];
          const s = Math.min(1, Math.max(0, (1 - d - 0.03) / 0.35));
          if (s > 0) sharp.set(k, s);
        } else em.set(k, fi);
      }
    }
    for (const [k, s] of sharp) { const a = Math.floor(k / 65536), b = k % 65536; wear[a] = Math.max(wear[a], s); wear[b] = Math.max(wear[b], s); }
  }
  for (let lvl = 0; lvl < detail; lvl++) {
    const mids = new Map(), nT = [], nSharp = new Map();
    const mid = (a, b) => {
      const k = _key(a, b);
      let m = mids.get(k);
      if (m !== undefined) return m;
      m = P.length / 3;
      let x = (P[a * 3] + P[b * 3]) / 2, y = (P[a * 3 + 1] + P[b * 3 + 1]) / 2, z = (P[a * 3 + 2] + P[b * 3 + 2]) / 2;
      const el = Math.hypot(P[a * 3] - P[b * 3], P[a * 3 + 1] - P[b * 3 + 1], P[a * 3 + 2] - P[b * 3 + 2]);
      const l = Math.hypot(x, y, z) || 1, push = round * 0.11 * el * Math.min(1, el / R + 0.3);
      x += (x / l) * push; y += (y / l) * push; z += (z / l) * push;
      P.push(x, y, z);
      const s = sharp.get(k);
      if (s !== undefined) { wear.push(s); nSharp.set(_key(a, m), s); nSharp.set(_key(m, b), s); } else wear.push(0);
      mids.set(k, m);
      return m;
    };
    for (let f = 0; f < T.length; f += 3) {
      const a = T[f], b = T[f + 1], c = T[f + 2], ab = mid(a, b), bc = mid(b, c), ca = mid(c, a);
      nT.push(a, ab, ca, ab, b, bc, ca, bc, c, ab, bc, ca);
    }
    T = nT; sharp = nSharp;
  }
  // noise displacement along the radial direction (+ slight inward pull on worn edges = chipped bevels)
  const nv = P.length / 3, disp = new Float32Array(nv);
  for (let i = 0; i < nv; i++) {
    const x = P[i * 3], y = P[i * 3 + 1], z = P[i * 3 + 2], l = Math.hypot(x, y, z) || 1;
    const d = rough * R * (noise3(x * freq, y * freq, z * freq, seed) + 0.4 * noise3(x * freq * 2.9, y * freq * 2.9, z * freq * 2.9, seed + 5)) - wear[i] * 0.025 * R * round;
    disp[i] = d / R;
    P[i * 3] = x + (x / l) * d; P[i * 3 + 1] = y + (y / l) * d; P[i * 3 + 2] = z + (z / l) * d;
  }
  // normals: face + area-weighted smooth
  const nt = T.length / 3, FN = new Float32Array(nt * 3), SN = new Float32Array(nv * 3);
  for (let f = 0; f < nt; f++) {
    const a = T[f * 3] * 3, b = T[f * 3 + 1] * 3, c = T[f * 3 + 2] * 3;
    const ux = P[b] - P[a], uy = P[b + 1] - P[a + 1], uz = P[b + 2] - P[a + 2], vx = P[c] - P[a], vy = P[c + 1] - P[a + 1], vz = P[c + 2] - P[a + 2];
    const nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = Math.hypot(nx, ny, nz) || 1;
    FN[f * 3] = nx / l; FN[f * 3 + 1] = ny / l; FN[f * 3 + 2] = nz / l;
    for (const q of [a, b, c]) { SN[q] += nx; SN[q + 1] += ny; SN[q + 2] += nz; }
  }
  for (let i = 0; i < nv; i++) { const l = Math.hypot(SN[i * 3], SN[i * 3 + 1], SN[i * 3 + 2]) || 1; SN[i * 3] /= l; SN[i * 3 + 1] /= l; SN[i * 3 + 2] /= l; }
  const pos = new Float32Array(nt * 9), nrm = new Float32Array(nt * 9), col = new Float32Array(nt * 9);
  let o = 0;
  for (let f = 0; f < nt; f++) {
    for (let e = 0; e < 3; e++) {
      const i = T[f * 3 + e], q = i * 3;
      pos[o] = P[q] + cx; pos[o + 1] = P[q + 1] + cy; pos[o + 2] = P[q + 2] + cz;
      let nx = FN[f * 3] + (SN[q] - FN[f * 3]) * soft, ny = FN[f * 3 + 1] + (SN[q + 1] - FN[f * 3 + 1]) * soft, nz = FN[f * 3 + 2] + (SN[q + 2] - FN[f * 3 + 2]) * soft;
      const l = Math.hypot(nx, ny, nz) || 1;
      nrm[o] = nx / l; nrm[o + 1] = ny / l; nrm[o + 2] = nz / l;
      const low = 0.5 + 0.5 * Math.max(-1, Math.min(1, P[q + 1] / R));           // 0 at the underside .. 1 on top
      col[o] = Math.max(0.5, Math.min(1.12, 0.86 + 3.2 * disp[i])) * (0.88 + 0.12 * low);
      col[o + 1] = 0.5 + 0.5 * noise3(P[q] * freq * 0.6, P[q + 1] * freq * 0.6, P[q + 2] * freq * 0.6, seed + 11);
      col[o + 2] = wear[i];
      o += 3;
    }
  }
  const geo = new THREE.BufferGeometry();
  geo.setAttribute('position', new THREE.BufferAttribute(pos, 3));
  geo.setAttribute('normal', new THREE.BufferAttribute(nrm, 3));
  geo.setAttribute('color', new THREE.BufferAttribute(col, 3));
  return { hull, geo, radius: R + Math.hypot(cx, cy, cz), volume: shape.volume, center: [cx, cy, cz], tris: nt };
}

/** Smooth teardrop / flame mesh for the glow batch (not a physical chunk). Base at y=0, tip at y=h. */
export function flameGeometry(h = 1, r = 0.35, seg = 10, rings = 8) {
  const pos = [], nrm = [], col = [];
  const prof = (t) => Math.pow(Math.sin(Math.PI * Math.pow(t, 0.62)), 0.9) * r;      // fat low, long tapering tip
  const pt = (i, j, out) => {
    const t = j / rings, a = (i / seg) * 6.283, rr = prof(t);
    out[0] = Math.cos(a) * rr; out[1] = t * h; out[2] = Math.sin(a) * rr;
    const dr = (prof(Math.min(1, t + 0.01)) - prof(Math.max(0, t - 0.01))) / (0.02 * h);
    const l = Math.hypot(1, dr) || 1;
    out[3] = Math.cos(a) / l; out[4] = -dr / l; out[5] = Math.sin(a) / l; out[6] = t;
  };
  const A = [], B = [], C = [], D = [];
  const push = (v) => { pos.push(v[0], v[1], v[2]); nrm.push(v[3], v[4], v[5]); col.push(v[6], 0, 0); };
  for (let j = 0; j < rings; j++) for (let i = 0; i < seg; i++) {
    pt(i, j, A); pt(i + 1, j, B); pt(i, j + 1, C); pt(i + 1, j + 1, D);
    push(A); push(C); push(B); push(B); push(C); push(D);
  }
  const geo = new THREE.BufferGeometry();
  geo.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
  geo.setAttribute('normal', new THREE.Float32BufferAttribute(nrm, 3));
  geo.setAttribute('color', new THREE.Float32BufferAttribute(col, 3));
  return geo;
}

/** Smooth sphere for glow halos / orbs (glow batch). */
export function orbGeometry(r = 1, detail = 2) {
  const g = new THREE.IcosahedronGeometry(r, detail);
  g.deleteAttribute('uv');
  const n = g.attributes.position.count, p = g.attributes.position.array, nr = new Float32Array(n * 3);
  for (let i = 0; i < n * 3; i += 3) { const l = Math.hypot(p[i], p[i + 1], p[i + 2]) || 1; nr[i] = p[i] / l; nr[i + 1] = p[i + 1] / l; nr[i + 2] = p[i + 2] / l; }
  g.setAttribute('normal', new THREE.BufferAttribute(nr, 3));
  g.setAttribute('color', new THREE.BufferAttribute(new Float32Array(n * 3).fill(1), 3));
  return g;
}

// ------------------------------------------------------------------ library
/**
 * Shared chunk library (one per Actors system). Entries are created once and reused by every creature:
 *   lib.define(key, points | () => points, sculptOpts) -> entry { key, hull, geo, radius, volume, center, gid:[-1,-1] }
 *   lib.defineGeometry(key, geometry, radius)            (raw render-only geometry, e.g. flames / halos)
 *   lib.defineCompound(key, parts, sculptOpts)           (several sculpted parts = one chunk; see the method)
 *   lib.get(key)
 */
export class ChunkLibrary {
  constructor() { this.map = new Map(); this.verts = 0; }
  define(key, points, opts = {}) {
    let e = this.map.get(key);
    if (e) return e;
    const pts = typeof points === 'function' ? points() : points;
    const s = sculpt(pts, opts);
    e = { key, hull: s.hull, geo: s.geo, radius: s.radius, volume: s.volume, center: s.center, tris: s.tris, gid: [-1, -1] };
    this.verts += s.geo.attributes.position.count;
    this.map.set(key, e);
    return e;
  }
  defineGeometry(key, geo, radius = 1) {
    let e = this.map.get(key);
    if (e) return e;
    e = { key, hull: null, geo, radius, volume: 0, center: [0, 0, 0], tris: geo.attributes.position.count / 3, gid: [-1, -1] };
    this.verts += geo.attributes.position.count;
    this.map.set(key, e);
    return e;
  }
  /**
   * Compound chunk: several sculpted convex parts merged into ONE render geometry (one batch instance, one matrix)
   * with ONE physical hull (the convex hull of all parts, <= 24 points). Fine detail (rows of teeth, claws, fur
   * shards, layered plates, brow ridges) costs no extra instance, and the debris still looks like the body part.
   *   parts: [{ pts: number[] | () => number[], at: [x, y, z], rot: [rx, ry, rz] (Euler YXZ, as rig.add), s: 1,
   *             shade: 1 (brightness of the part: < 1 darker, > 1 lighter), ...sculpt opts }]
   *   opts : default sculpt opts of every part + { hull: false } (no physical hull: the chunk vanishes instead of
   *          becoming debris: tiny trims such as teeth and claws)
   */
  defineCompound(key, parts, opts = {}) {
    let e = this.map.get(key);
    if (e) return e;
    const pos = [], nrm = [], col = [], all = [];
    let tris = 0;
    for (const part of parts) {
      const src = typeof part.pts === 'function' ? part.pts() : part.pts, pts = new Array(src.length);
      for (let i = 0; i < src.length; i++) pts[i] = src[i] * UPSCALE;   // sculpt() is scale-free; tiny trims (teeth) would fail its volume floor
      const s = sculpt(pts, { ...opts, ...part });
      const k = (part.s ?? 1) / UPSCALE, sh = part.shade ?? 1, at = part.at || ZERO3, rot = part.rot || ZERO3;
      _cq.setFromEuler(_ce.set(rot[0], rot[1], rot[2]));
      const P = s.geo.attributes.position.array, N = s.geo.attributes.normal.array, C = s.geo.attributes.color.array;
      for (let i = 0; i < P.length; i += 3) {
        _cv.set(P[i], P[i + 1], P[i + 2]).multiplyScalar(k).applyQuaternion(_cq);
        pos.push(_cv.x + at[0], _cv.y + at[1], _cv.z + at[2]);
        _cv.set(N[i], N[i + 1], N[i + 2]).applyQuaternion(_cq);
        nrm.push(_cv.x, _cv.y, _cv.z);
        col.push(C[i] * sh, C[i + 1], C[i + 2]);
      }
      for (let i = 0; i < s.hull.length; i += 3) {
        _cv.set(s.hull[i], s.hull[i + 1], s.hull[i + 2]).multiplyScalar(k).applyQuaternion(_cq);
        all.push(_cv.x + at[0], _cv.y + at[1], _cv.z + at[2]);
      }
      tris += s.tris;
      s.geo.dispose();
    }
    const geo = new THREE.BufferGeometry();
    geo.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
    geo.setAttribute('normal', new THREE.Float32BufferAttribute(nrm, 3));
    geo.setAttribute('color', new THREE.Float32BufferAttribute(col, 3));
    const shape = CV.makeShape(all, (all.length / 3) | 0);
    let hull = null, radius = 0, volume = 0, center = [0, 0, 0];
    if (shape) {
      hull = new Float32Array(shape.n * 3);
      for (let i = 0; i < shape.n; i++) { hull[i * 3] = shape.pts[i * 3] + shape.ox; hull[i * 3 + 1] = shape.pts[i * 3 + 1] + shape.oy; hull[i * 3 + 2] = shape.pts[i * 3 + 2] + shape.oz; }
      center = [shape.ox, shape.oy, shape.oz];
      radius = shape.radius + Math.hypot(shape.ox, shape.oy, shape.oz); volume = shape.volume;
    } else for (let i = 0; i < all.length; i += 3) radius = Math.max(radius, Math.hypot(all[i], all[i + 1], all[i + 2]));
    if (opts.hull === false) hull = null;
    e = { key, hull, geo, radius, volume: hull ? volume : 0, center, tris, gid: [-1, -1] };
    this.verts += pos.length / 3;
    this.map.set(key, e);
    return e;
  }
  get(key) { return this.map.get(key) || null; }
}
const ZERO3 = [0, 0, 0], UPSCALE = 16;
const _ce = new THREE.Euler(0, 0, 0, 'YXZ'), _cq = new THREE.Quaternion(), _cv = new THREE.Vector3();
