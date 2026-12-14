// CPU side of the dismemberment support (CONTRACTS section 14):
//   bakeAvatar(avatar)  -> BakedMesh: the current pose skinned on the CPU (incl. expression morphs), world space,
//                          all meshes of the shown LOD merged, per-vertex body part ids, groups + plain materials
//   buildStump(...)     -> cap mesh for a severed limb (cross-section of the body at the cut plane, bind space)
// Typed arrays are cached per asset and LOD kind and REUSED by the next bake of the same preset.
import * as THREE from 'three';
import { CHAIN_OF_PART, CHAINS } from './assets.js';
import { makePieceMaterials, stumpMaterial, anatomyMaterial } from './materials.js';
import { buildAnatomy, TISSUE } from '../../sever/anatomy.js';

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
export function bakeAvatar(av, opts = null) {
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
  const out = { positions: P, normals: N, uvs: s.uvs, indices, parts, groups: s.groups, materials: asset.pieceMaterials[mk] };
  const det = opts && opts.anatomy;
  if (det) {
    const A = anatomyOf(asset, det);
    if (A) return appendAnatomy(s, out, A, det, anyCut ? cuts : null);
  }
  return out;
}

// ---------------------------------------------------------------------------------------------- anatomy (gore G4)
/**
 * The procedural anatomy of a preset (src/sever/anatomy.js), built once per detail and cached on the asset.
 * detail 'A' (LOD0 bodies) | 'B'. Returns null when it cannot be built (the body is then cut without anatomy).
 */
export function anatomyOf(asset, detail) {
  if (!asset || (detail !== 'A' && detail !== 'B')) return null;
  const c = asset._anat || (asset._anat = {});
  if (c[detail] === undefined) {
    try {
      const A = buildAnatomy(asset, detail);
      const tags = new Uint8Array(A.elements.length);
      for (const e of A.elements) tags[e.id] = e.tissue;
      A.tags = tags; A.detail = detail;
      c[detail] = A;
    } catch (e) { c[detail] = null; console.warn('[sever] anatomy build failed', e?.message || e); }
  }
  return c[detail];
}
/** True when the anatomy of that detail was already built (or failed) for the asset. */
export function anatomyBuilt(asset, detail) { return !!(asset && asset._anat && asset._anat[detail] !== undefined); }

/**
 * Append the rigidly posed anatomy (one bone per element, world space, same bone matrices as the skin) to a bake as
 * one more group with anatomyMaterial (capRole 'inner'). Elements of a chain that already lost its far part (avatar
 * sever planes, bind space) are left out when any of their vertices lies beyond that plane.
 * Adds: elementOf (Uint16Array per vertex: element id, 0 for the skin), anat (the anatomy record), anatIndex.
 */
function appendAnatomy(s, out, A, det, cuts) {
  const n = s.n, na = A.position.length / 3, nai = A.index.length;
  let ab = s.anatBuf && s.anatBuf[det];
  if (!ab) {
    s.anatBuf = s.anatBuf || {};
    ab = s.anatBuf[det] = {
      positions: new Float32Array((n + na) * 3), normals: new Float32Array((n + na) * 3), uvs: new Float32Array((n + na) * 2),
      parts: new Uint8Array(n + na), elementOf: new Uint16Array(n + na), indices: new Uint32Array(s.allIndices.length + nai),
      keep: new Uint8Array(A.elements.length),
    };
    ab.uvs.set(s.uvs); ab.uvs.set(A.uv, n * 2);
    ab.parts.set(s.parts); ab.parts.set(A.part, n);
    for (const e of A.elements) ab.elementOf.fill(e.id, n + e.v0, n + e.v1);
  }
  ab.positions.set(out.positions); ab.normals.set(out.normals);
  // elements beyond an existing sever plane of their chain are dropped
  const keep = ab.keep;
  keep.fill(1);
  if (cuts) {
    for (const e of A.elements) {
      const c = CHAIN_OF_PART[e.part];
      if (c < 0) continue;
      const p = cuts[c];
      if (!(p.w > -0.5 || p.x !== 0 || p.y !== 0 || p.z !== 0)) continue;
      for (let v = e.v0; v < e.v1; v++) if (p.x * A.position[v * 3] + p.y * A.position[v * 3 + 1] + p.z * A.position[v * 3 + 2] + p.w > 0) { keep[e.id] = 0; break; }
    }
  }
  // rigid posing: one bone per vertex
  const P = ab.positions, N = ab.normals, AP = A.position, AN = A.normal, AB = A.bone;
  for (let v = 0; v < na; v++) {
    const t = AB[v] * 12, i = v * 3, o = (n + v) * 3;
    const x = AP[i], y = AP[i + 1], z = AP[i + 2];
    P[o] = _bm[t] * x + _bm[t + 1] * y + _bm[t + 2] * z + _bm[t + 3];
    P[o + 1] = _bm[t + 4] * x + _bm[t + 5] * y + _bm[t + 6] * z + _bm[t + 7];
    P[o + 2] = _bm[t + 8] * x + _bm[t + 9] * y + _bm[t + 10] * z + _bm[t + 11];
    const nx = AN[i], ny = AN[i + 1], nz = AN[i + 2];
    const ax = _bm[t] * nx + _bm[t + 1] * ny + _bm[t + 2] * nz, ay = _bm[t + 4] * nx + _bm[t + 5] * ny + _bm[t + 6] * nz, az = _bm[t + 8] * nx + _bm[t + 9] * ny + _bm[t + 10] * nz;
    const l = 1 / (Math.hypot(ax, ay, az) || 1);
    N[o] = ax * l; N[o + 1] = ay * l; N[o + 2] = az * l;
  }
  const I = ab.indices, sk = out.indices.length;
  I.set(out.indices);
  let o = sk;
  for (const e of A.elements) {
    if (!keep[e.id]) continue;
    for (let j = e.i0; j < e.i1; j++) I[o++] = A.index[j] + n;
  }
  const M = out.materials.length;
  const groups = out.groups.map((g) => ({ start: g.start, count: g.count, materialIndex: g.materialIndex }));
  if (o > sk) groups.push({ start: sk, count: o - sk, materialIndex: M });
  return {
    positions: P, normals: N, uvs: ab.uvs, indices: I.subarray(0, o), parts: ab.parts, groups,
    materials: [...out.materials, anatomyMaterial()], elementOf: ab.elementOf, anat: A, anatIndex: M, skinVerts: n,
  };
}

// ---------------------------------------------------------------------------------------------- stump cap
const BINS = 32;
const _rad = new Float32Array(BINS), _tmp = new Float32Array(BINS), _has = new Uint8Array(BINS);
// layered cross-section, from the bone outward: [radius fraction of the outline (or absolute bone radius), colour, fibre weight]
// colours are linear; the shader adds marbling / fascia to the muscle (weight 1) and a wet highlight
const C_MARROW = [0.3, 0.075, 0.045], C_BONE = [0.6, 0.52, 0.4], C_MUSCLE_IN = [0.3, 0.032, 0.026], C_MUSCLE = [0.36, 0.05, 0.038];
const C_MUSCLE_OUT = [0.25, 0.028, 0.024], C_FAT = [0.58, 0.42, 0.2], C_DERMIS = [0.5, 0.2, 0.14], C_SKIN = [0.46, 0.27, 0.19];

/**
 * Cap for a cut limb, in BIND space relative to `origin` (the head of the bone it is attached to):
 * the cross-section of the BODY (skin of the LOD0 mesh + the skin quadrant of the LOD1 atlas; clothing is a hollow
 * shell and is not capped) around the point where the cut bone crosses the plane. Where no skin crosses the plane
 * (covered by a sleeve) the part's capsule radius is used. Layers: bone (marrow + cortex), muscle, fat, skin.
 * plane: {x,y,z,w} with n.p + w = 0, +n pointing to the removed side. part: the cut part index (PARTS).
 * opts.seared: charred 'magic' cut. Returns a THREE.Mesh or null.
 */
export function buildStump(asset, chain, plane, origin, part = -1, opts = {}) {
  const nx = plane.x, ny = plane.y, nz = plane.z, w = plane.w;
  // plane basis: u = helper x n, v = n x u
  const hx = Math.abs(nx) < 0.9 ? 1 : 0, hy = 1 - hx;
  let ux = hy * nz, uy = -hx * nz, uz = hx * ny - hy * nx;
  let l = Math.hypot(ux, uy, uz) || 1; ux /= l; uy /= l; uz /= l;
  const vx = ny * uz - nz * uy, vy = nz * ux - nx * uz, vz = nx * uy - ny * ux;
  // centre: the cut bone segment on the plane (fallback: the head of the bone the cap rides on)
  const seg = asset.partSeg, H = asset.head;
  let cx = origin[0], cy = origin[1], cz = origin[2], R0 = 0.05, distal = 1;
  if (part >= 0) {
    const o = part * 8, bi = seg[o] * 3;
    const ax = H[bi] + seg[o + 1], ay = H[bi + 1] + seg[o + 2], az = H[bi + 2] + seg[o + 3];
    const bx = H[bi] + seg[o + 4], by = H[bi + 1] + seg[o + 5], bz = H[bi + 2] + seg[o + 6];
    const da = nx * ax + ny * ay + nz * az + w, db = nx * bx + ny * by + nz * bz + w;
    const t = Math.abs(da - db) > 1e-9 ? Math.min(1, Math.max(0, da / (da - db))) : 0.5;
    distal = db >= da ? 1 : -1;            // side of the plane the removed (distal) part lies on
    cx = ax + (bx - ax) * t; cy = ay + (by - ay) * t; cz = az + (bz - az) * t;
    R0 = seg[o + 7];
  }
  // project the centre onto the plane
  { const d = nx * cx + ny * cy + nz * cz + w; cx -= nx * d; cy -= ny * d; cz -= nz * d; }
  const neck = chain === 4 && part === 1, head = chain === 4 && part === 0;
  // ---- outline of the body skin: farthest crossing point per angular bin
  _rad.fill(0); _has.fill(0);
  const rMax = R0 * 2.6;
  const scan = (g, skinOnly) => {
    if (!g) return;
    const pos = g.attributes.position.array, partA = g.attributes._part?.array, uv = g.attributes.uv.array, idx = g.index.array;
    if (!partA) return;
    const inChain = (v) => CHAIN_OF_PART[partA[v]] === chain && (!skinOnly || (uv[v * 2] < 0.5 && uv[v * 2 + 1] < 0.5));
    const add = (p, q, dp, dq) => {
      if ((dp > 0) === (dq > 0)) return;
      const t = dp / (dp - dq);
      const x = pos[p * 3] + (pos[q * 3] - pos[p * 3]) * t - cx, y = pos[p * 3 + 1] + (pos[q * 3 + 1] - pos[p * 3 + 1]) * t - cy, z = pos[p * 3 + 2] + (pos[q * 3 + 2] - pos[p * 3 + 2]) * t - cz;
      const a = x * ux + y * uy + z * uz, b = x * vx + y * vy + z * vz, r = Math.hypot(a, b);
      if (r > rMax) return;
      const bin = Math.min(BINS - 1, Math.floor((Math.atan2(b, a) + Math.PI) / (Math.PI * 2) * BINS));
      if (r > _rad[bin]) { _rad[bin] = r; _has[bin] = 1; }
    };
    for (let i = 0; i < idx.length; i += 3) {
      const a = idx[i], b = idx[i + 1], c = idx[i + 2];
      if (!inChain(a) || !inChain(b) || !inChain(c)) continue;
      const da = nx * pos[a * 3] + ny * pos[a * 3 + 1] + nz * pos[a * 3 + 2] + w;
      const db = nx * pos[b * 3] + ny * pos[b * 3 + 1] + nz * pos[b * 3 + 2] + w;
      const dc = nx * pos[c * 3] + ny * pos[c * 3 + 1] + nz * pos[c * 3 + 2] + w;
      add(a, b, da, db); add(b, c, db, dc); add(c, a, dc, da);
    }
  };
  scan(asset.geo.skin, false);
  scan(asset.geo.lod1, true);
  let filled = 0; for (let b = 0; b < BINS; b++) filled += _has[b];
  const base = R0 * (neck ? 0.95 : 0.9);
  for (let b = 0; b < BINS; b++) {
    if (_has[b]) continue;
    if (!filled) { _rad[b] = base; continue; }
    // interpolate between the nearest bins that have skin; long gaps lean on the capsule radius
    let i = 1; while (!_has[(b - i + BINS) % BINS]) i++;
    let j = 1; while (!_has[(b + j) % BINS]) j++;
    const ra = _rad[(b - i + BINS) % BINS], rb = _rad[(b + j) % BINS], k = i / (i + j);
    const lerp = ra + (rb - ra) * k, gap = Math.min(i, j);
    _tmp[b] = gap > 2 ? lerp + (base - lerp) * Math.min(1, (gap - 2) / 3) : lerp;
  }
  for (let b = 0; b < BINS; b++) if (!_has[b] && filled) _rad[b] = _tmp[b];
  for (let b = 0; b < BINS; b++) _rad[b] = Math.min(rMax, Math.max(R0 * 0.55, _rad[b]));
  // smooth (no spikes), never inside the raw outline (the skin opening must stay covered), small overlap
  for (let b = 0; b < BINS; b++) _tmp[b] = 0.25 * _rad[(b + BINS - 1) % BINS] + 0.5 * _rad[b] + 0.25 * _rad[(b + 1) % BINS];
  let rMin = Infinity;
  for (let b = 0; b < BINS; b++) { _rad[b] = Math.max(_tmp[b], _rad[b]) * 1.04; rMin = Math.min(rMin, _rad[b]); }
  // ---- anatomy: bone (vertebra behind the centre of a neck cut), layer fractions of the outline
  let bx = 0, by = 0;
  let boneR = Math.min(R0 * (neck ? 0.3 : 0.27), rMin * 0.42);
  if (neck) {
    // model faces +Z: the cervical spine sits toward -Z
    const a = -uz, b = -vz, lb = Math.hypot(a, b) || 1;
    bx = a / lb * R0 * 0.22; by = b / lb * R0 * 0.22;
  }
  if (head) boneR = 0;           // a cut through the skull: no central bone (the skull is the ring below)
  // gore G4: the TRUE sections of the chain's anatomy (bones, airway, vessels, skull + brain) replace the painted bone
  const secs = opts.seared ? null : anatomySections(asset, chain, nx, ny, nz, w, cx, cy, cz, ux, uy, uz, vx, vy, vz, rMax);
  let nBones = 0;
  if (secs && secs.length) {
    for (const sc of secs) if (sc.tissue === TISSUE.BONE) nBones++;
    if (nBones) boneR = 0;
  }
  const rings = head
    // skull: skin, bone ring, then the inside
    ? [[0, C_MUSCLE_IN, 1], [0.78, C_MUSCLE, 1], [0.78, C_BONE, 0], [0.9, C_BONE, 0], [0.9, C_DERMIS, 0], [1, C_SKIN, 0]]
    : [[0.62, C_MUSCLE, 1], [0.86, C_MUSCLE_OUT, 1], [0.86, C_FAT, 0.25], [0.93, C_FAT, 0.25], [0.93, C_DERMIS, 0], [1, C_SKIN, 0]];
  // ---- geometry: centre + per bin: [marrow edge, cortex in, cortex out, muscle in] around the bone + the outline rings
  const R = BINS, boneRings = boneR > 0 ? 4 : 0, nr = boneRings + rings.length;
  const nv = 1 + R * nr;
  const vp = new Float32Array(nv * 3), vn = new Float32Array(nv * 3), vc = new Float32Array(nv * 3), vu = new Float32Array(nv * 2), vw = new Float32Array(nv);
  const put = (i, a, b, col, fib) => {
    const x = cx + ux * a + vx * b, y = cy + uy * a + vy * b, z = cz + uz * a + vz * b;
    vp[i * 3] = x - origin[0]; vp[i * 3 + 1] = y - origin[1]; vp[i * 3 + 2] = z - origin[2];
    vn[i * 3] = nx; vn[i * 3 + 1] = ny; vn[i * 3 + 2] = nz;
    vc[i * 3] = col[0]; vc[i * 3 + 1] = col[1]; vc[i * 3 + 2] = col[2];
    vu[i * 2] = a * 60; vu[i * 2 + 1] = b * 60;          // noise space: 1 unit = 1.7 cm
    vw[i] = fib;
  };
  put(0, bx, by, boneR > 0 ? C_MARROW : C_MUSCLE_IN, boneR > 0 ? 0 : 1);
  for (let r = 0; r < R; r++) {
    const ang = ((r + 0.5) / BINS) * Math.PI * 2 - Math.PI, ca = Math.cos(ang), sa = Math.sin(ang), rr = _rad[r];
    let k = 1 + r * nr;
    if (boneRings) {
      put(k++, bx + ca * boneR * 0.55, by + sa * boneR * 0.55, C_MARROW, 0);
      put(k++, bx + ca * boneR * 0.55, by + sa * boneR * 0.55, C_BONE, 0);
      put(k++, bx + ca * boneR, by + sa * boneR, C_BONE, 0);
      put(k++, bx + ca * boneR, by + sa * boneR, C_MUSCLE_IN, 1);
    }
    for (const [f, col, fib] of rings) {
      // fractions are of the outline radius, measured from the centre; never inside the bone
      const d = Math.max(f * rr, boneR * 1.15 + (f >= 1 ? 0.004 : 0));
      put(k++, ca * d, sa * d, col, fib);
    }
  }
  const tri = [];
  let vpA = vp, vnA = vn, vcA = vc, vuA = vu, vwA = vw;
  if (secs && secs.length) {
    // appended geometry: per section a centre (disc) + [lumen / marrow edge, same ring in the wall colour, outer rim]
    // rings, raised 0.4 mm off the flesh disc toward the viewer; ragged losses (opts.stub) extrude bones as broken stubs
    const stub = Math.max(0, opts.stub || 0);
    let add = 0;
    for (const sc of secs) add += 1 + SEC_BINS * 3 + (stub > 0 && sc.tissue === TISSUE.BONE ? SEC_BINS * 2 + 1 : 0);
    const tot = nv + add;
    vpA = new Float32Array(tot * 3); vnA = new Float32Array(tot * 3); vcA = new Float32Array(tot * 3); vuA = new Float32Array(tot * 2); vwA = new Float32Array(tot);
    vpA.set(vp); vnA.set(vn); vcA.set(vc); vuA.set(vu); vwA.set(vw);
    let k = nv;
    const put2 = (a, b, h, col) => {
      const x = cx + ux * a + vx * b + nx * h, y = cy + uy * a + vy * b + ny * h, z = cz + uz * a + vz * b + nz * h;
      vpA[k * 3] = x - origin[0]; vpA[k * 3 + 1] = y - origin[1]; vpA[k * 3 + 2] = z - origin[2];
      vnA[k * 3] = nx; vnA[k * 3 + 1] = ny; vnA[k * 3 + 2] = nz;
      vcA[k * 3] = col[0]; vcA[k * 3 + 1] = col[1]; vcA[k * 3 + 2] = col[2];
      vuA[k * 2] = a * 60; vuA[k * 2 + 1] = b * 60; vwA[k] = 0;
      return k++;
    };
    const H0 = 0.0006 * distal, stubD = stub * distal;   // toward the removed side = toward a viewer of the stump
    for (const sc of secs) {
      const [cIn, cWall, f] = SEC_STYLE[sc.tissue] || SEC_STYLE.organ;
      const ring = sc.ring;
      const c0 = put2(sc.a, sc.b, H0, ring ? cWall : cIn);
      const base = k;
      for (let i = 0; i < SEC_BINS; i++) {
        const ang = ((i + 0.5) / SEC_BINS) * Math.PI * 2, ca = Math.cos(ang), sa = Math.sin(ang);
        const ro = sc.rOut[i], ri = ring ? sc.rIn[i] : ro * f;
        put2(sc.a + ca * ri, sc.b + sa * ri, H0, cIn);
        put2(sc.a + ca * ri, sc.b + sa * ri, H0, cWall);
        put2(sc.a + ca * ro, sc.b + sa * ro, H0, cWall);
      }
      for (let i = 0; i < SEC_BINS; i++) {
        const j = (i + 1) % SEC_BINS, A = base + i * 3, B = base + j * 3;
        if (!ring) tri.push(c0, A, B);                       // inner disc (marrow / lumen / white matter)
        tri.push(A + 1, A + 2, B + 2, A + 1, B + 2, B + 1);   // wall (cortex / cartilage / grey matter)
      }
      if (stub > 0 && sc.tissue === TISSUE.BONE) {
        // broken stub: the cortex continues beyond the plane, its end is jagged (3 facets per side), marrow at the tip
        const tb = k;
        for (let i = 0; i < SEC_BINS; i++) {
          const ang = ((i + 0.5) / SEC_BINS) * Math.PI * 2, ca = Math.cos(ang), sa = Math.sin(ang), ro = sc.rOut[i] * 0.96;
          const jag = stubD * (0.55 + 0.45 * (((i * 7 + 3) % 5) / 4));
          put2(sc.a + ca * ro, sc.b + sa * ro, H0, C_BONE);
          put2(sc.a + ca * ro * 0.9, sc.b + sa * ro * 0.9, jag, C_BONE);
        }
        const tip = put2(sc.a, sc.b, stubD * 0.5, C_MARROW);
        for (let i = 0; i < SEC_BINS; i++) {
          const j = (i + 1) % SEC_BINS, A = tb + i * 2, B = tb + j * 2;
          tri.push(A, B, B + 1, A, B + 1, A + 1, A + 1, B + 1, tip);
        }
      }
    }
  }
  for (let r = 0; r < R; r++) {
    const r1 = (r + 1) % R, A = 1 + r * nr, B = 1 + r1 * nr;
    tri.push(0, A, B);
    for (let q = 0; q < nr - 1; q++) {
      if (boneRings && (q === 0 || q === 2)) continue;         // duplicated rings: hard colour edges, no strip between
      const a = A + q, b = B + q, c = A + q + 1, d = B + q + 1;
      if (rings.length && q >= boneRings && (rings[q - boneRings][0] === rings[q - boneRings + 1][0])) continue;
      tri.push(a, c, d, a, d, b);
    }
  }
  // keep the triangles facing +n (the removed side) so the cap is lit like the surface it replaces (stub sides: outward)
  const nFlat = tri.length;
  for (let i = 0; i < nFlat; i += 3) {
    const a = tri[i], b = tri[i + 1], c = tri[i + 2];
    const e1x = vpA[b * 3] - vpA[a * 3], e1y = vpA[b * 3 + 1] - vpA[a * 3 + 1], e1z = vpA[b * 3 + 2] - vpA[a * 3 + 2];
    const e2x = vpA[c * 3] - vpA[a * 3], e2y = vpA[c * 3 + 1] - vpA[a * 3 + 1], e2z = vpA[c * 3 + 2] - vpA[a * 3 + 2];
    if ((e1y * e2z - e1z * e2y) * nx + (e1z * e2x - e1x * e2z) * ny + (e1x * e2y - e1y * e2x) * nz < 0) { tri[i + 1] = c; tri[i + 2] = b; }
  }
  const geo = new THREE.BufferGeometry();
  geo.setAttribute('position', new THREE.BufferAttribute(vpA, 3));
  geo.setAttribute('normal', new THREE.BufferAttribute(vnA, 3));
  geo.setAttribute('color', new THREE.BufferAttribute(vcA, 3));
  geo.setAttribute('uv', new THREE.BufferAttribute(vuA, 2));
  geo.setAttribute('capW', new THREE.BufferAttribute(vwA, 1));
  geo.setIndex(tri);
  const mesh = new THREE.Mesh(geo, stumpMaterial(!!opts.seared));
  mesh.name = 'av-stump'; mesh.frustumCulled = false;
  mesh.userData.bones = nBones; mesh.userData.sections = secs ? secs.length : 0;
  return mesh;
}

// ---- true anatomy sections of a stump (gore G4)
const SEC_BINS = 12;
const C_CART = [0.55, 0.5, 0.45], C_LUMEN = [0.07, 0.02, 0.018], C_VESSEL = [0.26, 0.02, 0.02], C_BLOODL = [0.07, 0.0, 0.002];
const C_GREY = [0.42, 0.27, 0.27], C_WHITE = [0.7, 0.58, 0.52], C_EYE = [0.75, 0.75, 0.7], C_EYEIN = [0.3, 0.3, 0.28], C_ORG = [0.3, 0.06, 0.05];
// [inner colour, wall colour, inner radius fraction] per tissue (index = TISSUE id)
const SEC_STYLE = { 0: [C_MARROW, C_BONE, 0.58], 1: [C_LUMEN, C_CART, 0.5], 2: [C_WHITE, C_GREY, 0.82], 9: [C_BLOODL, C_VESSEL, 0.6], 10: [C_EYEIN, C_EYE, 0.7], organ: [C_ORG, C_ORG, 0.6] };
const _sp = [];
/**
 * Sections of the chain's anatomy elements by the stump plane (bind space), in the plane basis around (cx,cy,cz):
 * [{ tissue, a, b (centre), rOut[SEC_BINS], rIn[SEC_BINS] | null, ring }] — radial outline per element (max radius
 * per angular bin around the section centre; hollow elements (cranium) keep their inner radius = ring).
 */
function anatomySections(asset, chain, nx, ny, nz, w, cx, cy, cz, ux, uy, uz, vx, vy, vz, rMax) {
  const A = (asset._anat && (asset._anat.A || asset._anat.B)) || anatomyOf(asset, 'A');
  if (!A) return null;
  const P = A.position, I = A.index, out = [];
  for (const e of A.elements) {
    if (CHAIN_OF_PART[e.part] !== chain) continue;
    const ec = e.center;
    if (Math.abs(nx * ec[0] + ny * ec[1] + nz * ec[2] + w) > 0.2) continue;
    _sp.length = 0;
    for (let j = e.i0; j < e.i1; j += 3) {
      for (let k = 0; k < 3; k++) {
        const p = I[j + k], q = I[j + (k + 1) % 3];
        const dp = nx * P[p * 3] + ny * P[p * 3 + 1] + nz * P[p * 3 + 2] + w, dq = nx * P[q * 3] + ny * P[q * 3 + 1] + nz * P[q * 3 + 2] + w;
        if ((dp > 0) === (dq > 0)) continue;
        const t = dp / (dp - dq);
        const x = P[p * 3] + (P[q * 3] - P[p * 3]) * t - cx, y = P[p * 3 + 1] + (P[q * 3 + 1] - P[p * 3 + 1]) * t - cy, z = P[p * 3 + 2] + (P[q * 3 + 2] - P[p * 3 + 2]) * t - cz;
        _sp.push(x * ux + y * uy + z * uz, x * vx + y * vy + z * vz);
      }
    }
    const np = _sp.length >> 1;
    if (np < 6) continue;
    let ma = 0, mb = 0;
    for (let i = 0; i < np; i++) { ma += _sp[i * 2]; mb += _sp[i * 2 + 1]; }
    ma /= np; mb /= np;
    if (Math.hypot(ma, mb) > rMax * 0.8) continue;           // outside the stump's body outline
    const rOut = new Float32Array(SEC_BINS), rIn = new Float32Array(SEC_BINS).fill(Infinity);
    for (let i = 0; i < np; i++) {
      const a = _sp[i * 2] - ma, b = _sp[i * 2 + 1] - mb, r = Math.hypot(a, b);
      const bin = Math.min(SEC_BINS - 1, Math.floor(((Math.atan2(b, a) + Math.PI * 2) % (Math.PI * 2)) / (Math.PI * 2) * SEC_BINS));
      if (r > rOut[bin]) rOut[bin] = r;
      if (r < rIn[bin]) rIn[bin] = r;
    }
    // fill empty bins from their neighbours, a ring = hollow element (inner surface far from the centre in every bin)
    let ringN = 0, maxR = 0;
    for (let i = 0; i < SEC_BINS; i++) maxR = Math.max(maxR, rOut[i]);
    for (let i = 0; i < SEC_BINS; i++) {
      if (rOut[i] <= 0) { let j = 1; while (j < SEC_BINS && rOut[(i + j) % SEC_BINS] <= 0 && rOut[(i - j + SEC_BINS) % SEC_BINS] <= 0) j++; rOut[i] = Math.max(rOut[(i + j) % SEC_BINS], rOut[(i - j + SEC_BINS) % SEC_BINS]) || maxR; rIn[i] = Infinity; }
      if (rIn[i] !== Infinity && rIn[i] > 0.55 * rOut[i] && rOut[i] - rIn[i] > 0.002) ringN++;
    }
    // section points all lie on the element's surface: only a hollow element (the cranium, with its inner cavity
    // shell) has a second, inner outline
    const ring = e.name === 'cranium' && ringN >= SEC_BINS * 0.5;
    for (let i = 0; i < SEC_BINS; i++) if (!ring || rIn[i] === Infinity) rIn[i] = rOut[i] * 0.85;
    out.push({ tissue: e.tissue, a: ma, b: mb, rOut, rIn: ring ? rIn : null, ring, element: e.id });
  }
  return out;
}

export { CHAINS };
