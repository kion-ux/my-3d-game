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
  let cx = origin[0], cy = origin[1], cz = origin[2], R0 = 0.05;
  if (part >= 0) {
    const o = part * 8, bi = seg[o] * 3;
    const ax = H[bi] + seg[o + 1], ay = H[bi + 1] + seg[o + 2], az = H[bi + 2] + seg[o + 3];
    const bx = H[bi] + seg[o + 4], by = H[bi + 1] + seg[o + 5], bz = H[bi + 2] + seg[o + 6];
    const da = nx * ax + ny * ay + nz * az + w, db = nx * bx + ny * by + nz * bz + w;
    const t = Math.abs(da - db) > 1e-9 ? Math.min(1, Math.max(0, da / (da - db))) : 0.5;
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
  // keep the triangles facing +n (the removed side) so the cap is lit like the surface it replaces
  for (let i = 0; i < tri.length; i += 3) {
    const a = tri[i], b = tri[i + 1], c = tri[i + 2];
    const e1x = vp[b * 3] - vp[a * 3], e1y = vp[b * 3 + 1] - vp[a * 3 + 1], e1z = vp[b * 3 + 2] - vp[a * 3 + 2];
    const e2x = vp[c * 3] - vp[a * 3], e2y = vp[c * 3 + 1] - vp[a * 3 + 1], e2z = vp[c * 3 + 2] - vp[a * 3 + 2];
    if ((e1y * e2z - e1z * e2y) * nx + (e1z * e2x - e1x * e2z) * ny + (e1x * e2y - e1y * e2x) * nz < 0) { tri[i + 1] = c; tri[i + 2] = b; }
  }
  const geo = new THREE.BufferGeometry();
  geo.setAttribute('position', new THREE.BufferAttribute(vp, 3));
  geo.setAttribute('normal', new THREE.BufferAttribute(vn, 3));
  geo.setAttribute('color', new THREE.BufferAttribute(vc, 3));
  geo.setAttribute('uv', new THREE.BufferAttribute(vu, 2));
  geo.setAttribute('capW', new THREE.BufferAttribute(vw, 1));
  geo.setIndex(tri);
  const mesh = new THREE.Mesh(geo, stumpMaterial(!!opts.seared));
  mesh.name = 'av-stump'; mesh.frustumCulled = false;
  return mesh;
}

export { CHAINS };
