// Polygon-mesh helpers for the character pipeline.
//
// A "part" is a polygon mesh with face-varying UVs (as in OBJ) plus per-vertex skin and optional morph offsets:
//   { name, mat, pos Float32Array(3n) [metres], faceSizes Uint8Array, faceVerts Uint32Array, faceUVs Uint32Array,
//     uvs Float32Array(2m) [OBJ convention, v up], skin { j Uint8Array(4n), w Float32Array(4n) },
//     morphs [Float32Array(3n)] | null, normals Float32Array(3n) (optional, else computed), color Float32Array(3n) (optional) }
// buildPrimitive() converts one or more parts into render arrays (vertices split at UV seams, triangles).
import { fitProxy } from './pack.mjs';
import { proxySkin } from './rig.mjs';

/** The body faces of the base mesh as a part (positions already morphed, metres). */
export function basePart(base, pos, skin, name = 'body') {
  const nf = base.meta.faceCount, faceSizes = new Uint8Array(nf).fill(4);
  return { name, pos, faceSizes, faceVerts: base.arrays.faceVerts, faceUVs: base.arrays.faceUVs, uvs: base.arrays.uvs, skin, morphs: null };
}

/**
 * A proxy fitted to the morphed base. `fit(basePositionsDm) -> metres` converts spaces, morphBases = morphed base
 * positions (dm) per expression (the proxy follows the face when it moves).
 */
export function proxyPart(proxy, baseDm, toMetres, skin, morphBases = null, name = proxy.meta.id) {
  const a = proxy.arrays;
  const pos = toMetres(fitProxy(proxy, baseDm));
  let morphs = null;
  if (morphBases) {
    morphs = morphBases.map((mb) => {
      const p = toMetres(fitProxy(proxy, mb));
      for (let i = 0; i < p.length; i++) p[i] -= pos[i];
      return p;
    });
  }
  return { name, pos, faceSizes: a.faceSizes, faceVerts: a.faceVerts, faceUVs: a.faceUVs, uvs: a.uvs, skin: proxySkin(proxy, skin), morphs };
}

/** Keep only faces accepted by keep(faceIndex, cornersArray); vertices stay (unused ones are dropped at build time). */
export function filterFaces(part, keep) {
  const sizes = [], verts = [], uvs = [];
  let o = 0;
  for (let f = 0; f < part.faceSizes.length; f++) {
    const s = part.faceSizes[f];
    const corners = part.faceVerts.subarray(o, o + s);
    if (keep(f, corners)) { sizes.push(s); for (let k = 0; k < s; k++) { verts.push(part.faceVerts[o + k]); uvs.push(part.faceUVs[o + k]); } }
    o += s;
  }
  return { ...part, faceSizes: Uint8Array.from(sizes), faceVerts: Uint32Array.from(verts), faceUVs: Uint32Array.from(uvs) };
}

/** Smooth angle-weighted vertex normals (per position vertex, so UV seams stay smooth). */
export function vertexNormals(part) {
  const p = part.pos, n = new Float32Array(p.length);
  let o = 0;
  for (let f = 0; f < part.faceSizes.length; f++) {
    const s = part.faceSizes[f];
    for (let k = 0; k < s; k++) {
      const a = part.faceVerts[o + k] * 3, b = part.faceVerts[o + (k + 1) % s] * 3, c = part.faceVerts[o + (k + s - 1) % s] * 3;
      const ux = p[b] - p[a], uy = p[b + 1] - p[a + 1], uz = p[b + 2] - p[a + 2];
      const vx = p[c] - p[a], vy = p[c + 1] - p[a + 1], vz = p[c + 2] - p[a + 2];
      let nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
      const nl = Math.hypot(nx, ny, nz);
      if (nl < 1e-14) continue;
      const cos = (ux * vx + uy * vy + uz * vz) / (Math.hypot(ux, uy, uz) * Math.hypot(vx, vy, vz) || 1);
      const ang = Math.acos(Math.max(-1, Math.min(1, cos))) / nl;
      n[a] += nx * ang; n[a + 1] += ny * ang; n[a + 2] += nz * ang;
    }
    o += s;
  }
  for (let i = 0; i < n.length; i += 3) {
    const l = Math.hypot(n[i], n[i + 1], n[i + 2]);
    if (l > 1e-12) { n[i] /= l; n[i + 1] /= l; n[i + 2] /= l; } else n[i + 1] = 1;
  }
  return n;
}

/**
 * Merge parts into one render primitive: vertices split at UV seams, polygons fanned into triangles.
 * opts: { partOfBone: Uint8Array (bone -> part id), uvXform: (part) => [su, sv, ou, ov] | null, morphCount }
 * Returns { attributes: { POSITION, NORMAL, TEXCOORD_0, JOINTS_0, WEIGHTS_0, _PART }, indices, targets: [{POSITION}], vertexCount }.
 */
export function buildPrimitive(parts, opts = {}) {
  const P = [], N = [], UV = [], J = [], W = [], PT = [], C = [], idx = [];
  const morphCount = opts.morphCount || 0;
  const M = Array.from({ length: morphCount }, () => []);
  let anyColor = parts.some((p) => p.color);
  for (const part of parts) {
    const normals = part.normals || vertexNormals(part);
    const xf = (opts.uvXform && opts.uvXform(part)) || null;
    const seen = new Map();
    const nv = part.pos.length / 3;
    let o = 0;
    const vert = (v, t) => {
      const key = v * 4194304 + t;       // v < 2^22, t < 2^22
      let i = seen.get(key);
      if (i !== undefined) return i;
      i = P.length / 3;
      seen.set(key, i);
      P.push(part.pos[v * 3], part.pos[v * 3 + 1], part.pos[v * 3 + 2]);
      N.push(normals[v * 3], normals[v * 3 + 1], normals[v * 3 + 2]);
      let u = part.uvs[t * 2], w = part.uvGL ? part.uvs[t * 2 + 1] : 1 - part.uvs[t * 2 + 1];      // glTF convention: v down
      if (part.uvX) { u = u * part.uvX[0] + part.uvX[2]; w = w * part.uvX[1] + part.uvX[3]; }
      if (xf) { u = u * xf[0] + xf[2]; w = w * xf[1] + xf[3]; }
      UV.push(u, w);
      for (let k = 0; k < 4; k++) { J.push(part.skin.j[v * 4 + k]); W.push(part.skin.w[v * 4 + k]); }
      PT.push(part.partId !== undefined ? part.partId : (opts.partOfBone ? opts.partOfBone[part.skin.j[v * 4]] : 0));
      if (anyColor) { if (part.color) C.push(part.color[v * 3], part.color[v * 3 + 1], part.color[v * 3 + 2]); else C.push(1, 1, 1); }
      for (let m = 0; m < morphCount; m++) {
        const d = part.morphs && part.morphs[m];
        if (d) M[m].push(d[v * 3], d[v * 3 + 1], d[v * 3 + 2]); else M[m].push(0, 0, 0);
      }
      return i;
    };
    for (let f = 0; f < part.faceSizes.length; f++) {
      const s = part.faceSizes[f];
      const i0 = vert(part.faceVerts[o], part.faceUVs[o]);
      let prev = vert(part.faceVerts[o + 1], part.faceUVs[o + 1]);
      for (let k = 2; k < s; k++) {
        const cur = vert(part.faceVerts[o + k], part.faceUVs[o + k]);
        if (i0 !== prev && prev !== cur && cur !== i0) idx.push(i0, prev, cur);
        prev = cur;
      }
      o += s;
    }
    void nv;
  }
  const vertexCount = P.length / 3;
  const attributes = {
    POSITION: Float32Array.from(P), NORMAL: Float32Array.from(N), TEXCOORD_0: Float32Array.from(UV),
    JOINTS_0: Uint8Array.from(J), WEIGHTS_0: Float32Array.from(W), _PART: Uint8Array.from(PT),
  };
  if (anyColor) attributes.COLOR_0 = Float32Array.from(C);
  const indices = vertexCount > 65535 ? Uint32Array.from(idx) : Uint16Array.from(idx);
  return { attributes, indices, targets: M.map((m) => ({ POSITION: Float32Array.from(m) })), vertexCount, triCount: idx.length / 3 };
}

/** Concatenate primitives built separately (same attribute set) into one; returns the merged primitive and group ranges. */
export function mergePrimitives(prims) {
  const keys = Object.keys(prims[0].attributes);
  const total = prims.reduce((s, p) => s + p.vertexCount, 0);
  const attributes = {};
  for (const k of keys) {
    const T = prims[0].attributes[k].constructor, n = prims[0].attributes[k].length / prims[0].vertexCount;
    const out = new T(total * n);
    let o = 0;
    for (const p of prims) { out.set(p.attributes[k], o); o += p.attributes[k].length; }
    attributes[k] = out;
  }
  const ni = prims.reduce((s, p) => s + p.indices.length, 0);
  const indices = total > 65535 ? new Uint32Array(ni) : new Uint16Array(ni);
  const groups = [];
  let vo = 0, io = 0;
  for (const p of prims) {
    for (let i = 0; i < p.indices.length; i++) indices[io + i] = p.indices[i] + vo;
    groups.push({ start: io, count: p.indices.length });
    vo += p.vertexCount; io += p.indices.length;
  }
  const nt = prims[0].targets.length, targets = [];
  for (let t = 0; t < nt; t++) {
    const out = new Float32Array(total * 3);
    let o = 0;
    for (const p of prims) { out.set(p.targets[t].POSITION, o); o += p.vertexCount * 3; }
    targets.push({ POSITION: out });
  }
  return { attributes, indices, targets, vertexCount: total, triCount: ni / 3, groups };
}

/**
 * Vertex-clustering decimation (for distant LODs of hair): vertices in the same grid cell are merged, degenerate
 * faces dropped. Face-varying UVs are kept per corner. Returns a new part (triangles).
 */
export function clusterDecimate(part, cell) {
  const nv = part.pos.length / 3, cellOf = new Map(), map = new Int32Array(nv), sum = [], cnt = [];
  for (let v = 0; v < nv; v++) {
    const k = `${Math.floor(part.pos[v * 3] / cell)},${Math.floor(part.pos[v * 3 + 1] / cell)},${Math.floor(part.pos[v * 3 + 2] / cell)}`;
    let c = cellOf.get(k);
    if (c === undefined) { c = sum.length / 3; cellOf.set(k, c); sum.push(0, 0, 0); cnt.push(0); }
    map[v] = c; sum[c * 3] += part.pos[v * 3]; sum[c * 3 + 1] += part.pos[v * 3 + 1]; sum[c * 3 + 2] += part.pos[v * 3 + 2]; cnt[c]++;
  }
  const nc = cnt.length, pos = new Float32Array(nc * 3), j = new Uint8Array(nc * 4), w = new Float32Array(nc * 4), best = new Float32Array(nc).fill(Infinity);
  for (let c = 0; c < nc; c++) { pos[c * 3] = sum[c * 3] / cnt[c]; pos[c * 3 + 1] = sum[c * 3 + 1] / cnt[c]; pos[c * 3 + 2] = sum[c * 3 + 2] / cnt[c]; }
  for (let v = 0; v < nv; v++) {
    const c = map[v], d = Math.hypot(part.pos[v * 3] - pos[c * 3], part.pos[v * 3 + 1] - pos[c * 3 + 1], part.pos[v * 3 + 2] - pos[c * 3 + 2]);
    if (d < best[c]) { best[c] = d; for (let k = 0; k < 4; k++) { j[c * 4 + k] = part.skin.j[v * 4 + k]; w[c * 4 + k] = part.skin.w[v * 4 + k]; } }
  }
  const sizes = [], verts = [], uvs = [];
  let o = 0;
  for (let f = 0; f < part.faceSizes.length; f++) {
    const s = part.faceSizes[f];
    for (let k = 1; k < s - 1; k++) {
      const a = map[part.faceVerts[o]], b = map[part.faceVerts[o + k]], c = map[part.faceVerts[o + k + 1]];
      if (a === b || b === c || c === a) continue;
      sizes.push(3); verts.push(a, b, c); uvs.push(part.faceUVs[o], part.faceUVs[o + k], part.faceUVs[o + k + 1]);
    }
    o += s;
  }
  return { ...part, pos, skin: { j, w }, morphs: null, normals: null, faceSizes: Uint8Array.from(sizes), faceVerts: Uint32Array.from(verts), faceUVs: Uint32Array.from(uvs) };
}

/** Uniform-grid spatial index over points (metres) for nearest-neighbour queries (weight transfer, snapping). */
export class PointGrid {
  constructor(pos, cell = 0.03, mask = null) {
    this.pos = pos; this.cell = cell; this.cells = new Map();
    for (let i = 0; i < pos.length / 3; i++) {
      if (mask && !mask(i)) continue;
      const k = this.key(Math.floor(pos[i * 3] / cell), Math.floor(pos[i * 3 + 1] / cell), Math.floor(pos[i * 3 + 2] / cell));
      let a = this.cells.get(k); if (!a) this.cells.set(k, a = []); a.push(i);
    }
  }
  key(x, y, z) { return (x + 512) * 1048576 + (y + 512) * 1024 + (z + 512); }
  /** k nearest points to (x, y, z): [{ i, d }] sorted by distance. */
  nearest(x, y, z, k = 1, maxRings = 8) {
    const c = this.cell, cx = Math.floor(x / c), cy = Math.floor(y / c), cz = Math.floor(z / c), out = [];
    for (let r = 0; r <= maxRings; r++) {
      for (let ix = cx - r; ix <= cx + r; ix++) for (let iy = cy - r; iy <= cy + r; iy++) for (let iz = cz - r; iz <= cz + r; iz++) {
        if (Math.max(Math.abs(ix - cx), Math.abs(iy - cy), Math.abs(iz - cz)) !== r) continue;
        const a = this.cells.get(this.key(ix, iy, iz));
        if (!a) continue;
        for (const i of a) out.push({ i, d: Math.hypot(this.pos[i * 3] - x, this.pos[i * 3 + 1] - y, this.pos[i * 3 + 2] - z) });
      }
      if (out.length >= k) {
        out.sort((a, b) => a.d - b.d);
        if (out[k - 1].d <= r * c) break;       // nothing closer can be in farther rings
      }
    }
    out.sort((a, b) => a.d - b.d);
    return out.slice(0, k);
  }
}
