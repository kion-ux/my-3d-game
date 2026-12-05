// CPU side of the dismemberment support (CONTRACTS section 14):
//   bakeAvatar(avatar)  -> BakedMesh: the current pose skinned on the CPU (incl. expression morphs), world space,
//                          all meshes of the shown LOD merged, per-vertex body part ids, groups + plain materials
//   buildStump(...)     -> cap mesh for a severed limb (cross-section of the body at the cut plane, bind space)
// Typed arrays are cached per asset and LOD kind and REUSED by the next bake of the same preset.
import * as THREE from 'three';
import { CHAIN_OF_PART, CHAINS } from './assets.js';
import { makePieceMaterials, stumpMaterial } from './materials.js';

const EMPTY = { positions: new Float32Array(0), normals: new Float32Array(0), uvs: new Float32Array(0), indices: new Uint32Array(0), parts: new Uint8Array(0), groups: [], materials: [] };

/** Static merged buffers of an asset for one LOD kind ('lod0' = skin + cloth + face + hair, 'lod1', 'lod2'). */
function staticBuffers(asset, kind) {
  asset._bake = asset._bake || {};
  let s = asset._bake[kind];
  if (s) return s;
  const geos = kind === 'lod0' ? [asset.geo.skin, asset.geo.cloth, asset.geo.face, asset.geo.hair] : [asset.geo[kind]];
  let n = 0, ni = 0;
  for (const g of geos) { n += g.attributes.position.count; ni += g.index.count; }
  s = {
    n, geos, src: new Float32Array(n * 3), srcN: new Float32Array(n * 3), uvs: new Float32Array(n * 2), parts: new Uint8Array(n),
    skinIndex: new Uint16Array(n * 4), skinWeight: new Float32Array(n * 4), allIndices: new Uint32Array(ni), indices: new Uint32Array(ni),
    positions: new Float32Array(n * 3), normals: new Float32Array(n * 3), rest: new Float32Array(n * 3), cutFlag: new Uint8Array(n),
    ranges: [], groups: [], morphs: [],
  };
  let vo = 0, io = 0;
  geos.forEach((g, gi) => {
    const a = g.attributes, c = a.position.count;
    s.src.set(a.position.array.subarray(0, c * 3), vo * 3);
    s.srcN.set(a.normal.array.subarray(0, c * 3), vo * 3);
    s.uvs.set(a.uv.array.subarray(0, c * 2), vo * 2);
    const pa = a._part ? a._part.array : null;
    if (pa) s.parts.set(pa.subarray(0, c), vo);
    for (let i = 0; i < c * 4; i++) { s.skinIndex[vo * 4 + i] = a.skinIndex.array[i]; s.skinWeight[vo * 4 + i] = a.skinWeight.array[i]; }
    const idx = g.index.array;
    for (let i = 0; i < idx.length; i++) s.allIndices[io + i] = idx[i] + vo;
    s.ranges.push({ v0: vo, v1: vo + c, i0: io, i1: io + idx.length, material: gi });
    s.groups.push({ start: 0, count: 0, materialIndex: gi });
    // sparse view of each morph target of this mesh: [vertex ids], [deltas]
    const mt = g.morphAttributes.position || [];
    s.morphs.push(mt.map((attr) => {
      const d = attr.array, ids = [];
      for (let v = 0; v < c; v++) if (d[v * 3] !== 0 || d[v * 3 + 1] !== 0 || d[v * 3 + 2] !== 0) ids.push(v);
      const idsA = Uint32Array.from(ids), del = new Float32Array(ids.length * 3);
      ids.forEach((v, k) => { del[k * 3] = d[v * 3]; del[k * 3 + 1] = d[v * 3 + 1]; del[k * 3 + 2] = d[v * 3 + 2]; });
      return { ids: idsA, del };
    }));
    vo += c; io += idx.length;
  });
  asset._bake[kind] = s;
  return s;
}

const _bm = new Float32Array(64 * 12);

/**
 * CPU-skinned snapshot of the avatar's current pose in world space.
 * @returns {{positions:Float32Array, normals:Float32Array, uvs:Float32Array, indices:Uint32Array, parts:Uint8Array,
 *            groups:{start:number,count:number,materialIndex:number}[], materials:THREE.Material[]}}
 */
export function bakeAvatar(av) {
  const asset = av.asset;
  if (!av.loaded || !asset || !asset.geo) return EMPTY;
  const lod0 = av.lod === 0 && av.meshes.lod0 && asset.lod0State === 'ready';
  const kind = lod0 ? 'lod0' : av.lod === 2 ? 'lod2' : 'lod1';
  const s = staticBuffers(asset, kind);
  asset.pieceMaterials = asset.pieceMaterials || {};
  const mk = lod0 ? 'lod0' : 'lod';
  if (!asset.pieceMaterials[mk]) asset.pieceMaterials[mk] = makePieceMaterials(asset, lod0);
  av._ensureWorld();
  av.skeleton.update();
  // bone matrices (world <- bind) as 3x4 rows for speed
  const bmats = av.skeleton.boneMatrices, nb = asset.nb;
  for (let b = 0; b < nb; b++) {
    const o = b * 16, t = b * 12;
    _bm[t] = bmats[o]; _bm[t + 1] = bmats[o + 4]; _bm[t + 2] = bmats[o + 8]; _bm[t + 3] = bmats[o + 12];
    _bm[t + 4] = bmats[o + 1]; _bm[t + 5] = bmats[o + 5]; _bm[t + 6] = bmats[o + 9]; _bm[t + 7] = bmats[o + 13];
    _bm[t + 8] = bmats[o + 2]; _bm[t + 9] = bmats[o + 6]; _bm[t + 10] = bmats[o + 10]; _bm[t + 11] = bmats[o + 14];
  }
  // rest positions + expression morphs
  const rest = s.rest;
  rest.set(s.src);
  if (lod0) {
    const infl = av.exprCur;
    s.ranges.forEach((r, gi) => {
      const list = s.morphs[gi];
      for (let k = 0; k < list.length; k++) {
        const w = infl[k];
        if (!(w > 0.01)) continue;
        const { ids, del } = list[k];
        for (let i = 0; i < ids.length; i++) { const o = (r.v0 + ids[i]) * 3; rest[o] += del[i * 3] * w; rest[o + 1] += del[i * 3 + 1] * w; rest[o + 2] += del[i * 3 + 2] * w; }
      }
    });
  }
  // sever planes (bind space): vertices of a cut chain beyond its plane are flagged
  const cuts = av._cutPlanes, anyCut = av.severed.size > 0, flag = s.cutFlag, parts = s.parts, src = s.src;
  if (anyCut) {
    for (let v = 0; v < s.n; v++) {
      const c = CHAIN_OF_PART[parts[v]];
      let f = 0;
      if (c >= 0) { const p = cuts[c]; if (p.w > -0.5 || p.x !== 0 || p.y !== 0 || p.z !== 0) f = (p.x * src[v * 3] + p.y * src[v * 3 + 1] + p.z * src[v * 3 + 2] + p.w) > 0 ? 1 : 0; }
      flag[v] = f;
    }
  }
  // linear blend skinning
  const P = s.positions, N = s.normals, SN = s.srcN, SI = s.skinIndex, SW = s.skinWeight;
  for (let v = 0; v < s.n; v++) {
    const v3 = v * 3, v4 = v * 4;
    let m0 = 0, m1 = 0, m2 = 0, m3 = 0, m4 = 0, m5 = 0, m6 = 0, m7 = 0, m8 = 0, m9 = 0, m10 = 0, m11 = 0;
    for (let k = 0; k < 4; k++) {
      const w = SW[v4 + k];
      if (w === 0) continue;
      const t = SI[v4 + k] * 12;
      m0 += _bm[t] * w; m1 += _bm[t + 1] * w; m2 += _bm[t + 2] * w; m3 += _bm[t + 3] * w;
      m4 += _bm[t + 4] * w; m5 += _bm[t + 5] * w; m6 += _bm[t + 6] * w; m7 += _bm[t + 7] * w;
      m8 += _bm[t + 8] * w; m9 += _bm[t + 9] * w; m10 += _bm[t + 10] * w; m11 += _bm[t + 11] * w;
    }
    const x = rest[v3], y = rest[v3 + 1], z = rest[v3 + 2];
    P[v3] = m0 * x + m1 * y + m2 * z + m3; P[v3 + 1] = m4 * x + m5 * y + m6 * z + m7; P[v3 + 2] = m8 * x + m9 * y + m10 * z + m11;
    const nx = SN[v3], ny = SN[v3 + 1], nz = SN[v3 + 2];
    const ax = m0 * nx + m1 * ny + m2 * nz, ay = m4 * nx + m5 * ny + m6 * nz, az = m8 * nx + m9 * ny + m10 * nz;
    const l = 1 / (Math.hypot(ax, ay, az) || 1);
    N[v3] = ax * l; N[v3 + 1] = ay * l; N[v3 + 2] = az * l;
  }
  // indices (triangles entirely beyond a cut plane are dropped)
  let indices = s.allIndices;
  if (anyCut) {
    const out = s.indices, all = s.allIndices;
    let o = 0;
    s.ranges.forEach((r, gi) => {
      const start = o;
      for (let i = r.i0; i < r.i1; i += 3) {
        const a = all[i], b = all[i + 1], c = all[i + 2];
        if (flag[a] && flag[b] && flag[c]) continue;
        out[o++] = a; out[o++] = b; out[o++] = c;
      }
      s.groups[gi].start = start; s.groups[gi].count = o - start;
    });
    indices = out.subarray(0, o);
  } else s.ranges.forEach((r, gi) => { s.groups[gi].start = r.i0; s.groups[gi].count = r.i1 - r.i0; });
  return { positions: P, normals: N, uvs: s.uvs, indices, parts, groups: s.groups, materials: asset.pieceMaterials[mk] };
}

// ---------------------------------------------------------------------------------------------- stump cap
const BINS = 20;
const _rad = new Float32Array(BINS), _px = new Float32Array(BINS * 3), _has = new Uint8Array(BINS);

/**
 * Cap for a cut limb: the outer outline of the cross-section of the LOD1 mesh (chain vertices only) with the cut
 * plane, in BIND space, relative to `origin` (the head of the bone the cap is attached to).
 * plane: {x,y,z,w} with n.p + w = 0, +n pointing to the removed side. Returns a THREE.Mesh or null.
 */
export function buildStump(asset, chain, plane, origin) {
  const g = asset.geo.lod1, pos = g.attributes.position.array, part = g.attributes._part.array, idx = g.index.array;
  const nx = plane.x, ny = plane.y, nz = plane.z, w = plane.w;
  // plane basis
  let ux = 0, uy = -nz, uz = ny;
  if (Math.abs(nx) < 0.9) { ux = 0; uy = -nz; uz = ny; } else { ux = -nz; uy = 0; uz = nx; }
  if (Math.abs(nx) < 0.9) { ux = 0; uy = nz; uz = -ny; }
  let l = Math.hypot(ux, uy, uz) || 1; ux /= l; uy /= l; uz /= l;
  const vx = ny * uz - nz * uy, vy = nz * ux - nx * uz, vz = nx * uy - ny * ux;
  const inChain = (v) => CHAIN_OF_PART[part[v]] === chain;
  const pts = [];
  for (let i = 0; i < idx.length; i += 3) {
    const a = idx[i], b = idx[i + 1], c = idx[i + 2];
    if (!inChain(a) || !inChain(b) || !inChain(c)) continue;
    const da = nx * pos[a * 3] + ny * pos[a * 3 + 1] + nz * pos[a * 3 + 2] + w;
    const db = nx * pos[b * 3] + ny * pos[b * 3 + 1] + nz * pos[b * 3 + 2] + w;
    const dc = nx * pos[c * 3] + ny * pos[c * 3 + 1] + nz * pos[c * 3 + 2] + w;
    const edge = (p, q, dp, dq) => {
      if ((dp > 0) === (dq > 0)) return;
      const t = dp / (dp - dq);
      pts.push(pos[p * 3] + (pos[q * 3] - pos[p * 3]) * t, pos[p * 3 + 1] + (pos[q * 3 + 1] - pos[p * 3 + 1]) * t, pos[p * 3 + 2] + (pos[q * 3 + 2] - pos[p * 3 + 2]) * t);
    };
    edge(a, b, da, db); edge(b, c, db, dc); edge(c, a, dc, da);
  }
  const np = pts.length / 3;
  if (np < 6) return null;
  let cx = 0, cy = 0, cz = 0;
  for (let i = 0; i < np; i++) { cx += pts[i * 3]; cy += pts[i * 3 + 1]; cz += pts[i * 3 + 2]; }
  cx /= np; cy /= np; cz /= np;
  _rad.fill(0); _has.fill(0);
  for (let i = 0; i < np; i++) {
    const dx = pts[i * 3] - cx, dy = pts[i * 3 + 1] - cy, dz = pts[i * 3 + 2] - cz;
    const a = Math.atan2(dx * vx + dy * vy + dz * vz, dx * ux + dy * uy + dz * uz);
    const bin = Math.min(BINS - 1, Math.floor((a + Math.PI) / (Math.PI * 2) * BINS));
    const r = Math.hypot(dx, dy, dz);
    if (r > _rad[bin]) { _rad[bin] = r; _has[bin] = 1; _px[bin * 3] = pts[i * 3]; _px[bin * 3 + 1] = pts[i * 3 + 1]; _px[bin * 3 + 2] = pts[i * 3 + 2]; }
  }
  const ring = [];
  for (let b = 0; b < BINS; b++) if (_has[b]) ring.push(b);
  if (ring.length < 5) return null;
  // vertices: centre, then three rings (bone core, flesh, skin edge)
  const R = ring.length, K = [0.28, 0.4, 1.0];
  const COL = [[0.78, 0.66, 0.56], [0.72, 0.6, 0.5], [0.42, 0.045, 0.04], [0.3, 0.03, 0.03]];
  const vp = new Float32Array((1 + R * 3) * 3), vn = new Float32Array((1 + R * 3) * 3), vc = new Float32Array((1 + R * 3) * 3), tri = [];
  const put = (i, x, y, z, col) => { vp[i * 3] = x - origin[0]; vp[i * 3 + 1] = y - origin[1]; vp[i * 3 + 2] = z - origin[2]; vn[i * 3] = nx; vn[i * 3 + 1] = ny; vn[i * 3 + 2] = nz; vc.set(col, i * 3); };
  put(0, cx, cy, cz, COL[0]);
  for (let k = 0; k < 3; k++) for (let r = 0; r < R; r++) {
    const b = ring[r] * 3, f = K[k];
    put(1 + k * R + r, cx + (_px[b] - cx) * f, cy + (_px[b + 1] - cy) * f, cz + (_px[b + 2] - cz) * f, COL[k + 1]);
  }
  for (let r = 0; r < R; r++) {
    const r1 = (r + 1) % R;
    tri.push(0, 1 + r, 1 + r1);
    for (let k = 0; k < 2; k++) { const a = 1 + k * R + r, b = 1 + k * R + r1, c = 1 + (k + 1) * R + r, d = 1 + (k + 1) * R + r1; tri.push(a, c, d, a, d, b); }
  }
  const geo = new THREE.BufferGeometry();
  geo.setAttribute('position', new THREE.BufferAttribute(vp, 3));
  geo.setAttribute('normal', new THREE.BufferAttribute(vn, 3));
  geo.setAttribute('color', new THREE.BufferAttribute(vc, 3));
  geo.setIndex(tri);
  const mesh = new THREE.Mesh(geo, stumpMaterial());
  mesh.name = 'av-stump'; mesh.frustumCulled = false;
  return mesh;
}

export { CHAINS };
