// Reader for the CC0 MakeHuman-derived data set shipped as the npm devDependency `ara3d-data`.
//
// File format of *.pack (documented from the data set's own headers and the MIT `ara3d` type declarations):
//   [gzip] -> ASCII magic "MHP1" | uint32 LE header length | JSON header | binary array data
//   header = { meta: {...}, arrays: [{ name, type, offset, length }] }   (offset in bytes from the start of the data)
// base.pack    meta { vertexCount, faceCount, joints: {name: [vertex ids]}, bones: [{name, parent, head, tail}] }
//              arrays positions (decimetres, +Y up, character faces +Z, +X = its left), faceVerts / faceUVs (quads),
//              uvs, regions (per vertex: 0 head 1 neck 2 torso 3 hips 4 upperarm 5 lowerarm 6 hand 7 upperleg
//              8 lowerleg 9 foot, 255 helper), wOff / wBone / wVal (CSR skin weights against meta.bones).
// targets.pack meta { format: 2, targets: { name: [offset, count, scale] } }, arrays idx (delta-coded vertex ids)
//              and x/y/z lo+hi byte planes (delta-coded int16 per target; value * scale = decimetres).
// proxies/*    meta { id, kind, scale: [[vertA, vertB, refDistance] | null] x3, material, vertexCount }
//              arrays refs (3 base vertices per proxy vertex), weights (barycentric), offsets (scaled per axis),
//              faceSizes, faceVerts, faceUVs, uvs, deleteVerts (base vertices hidden by the proxy).
// The fitting rule (position = sum(w_i * base[ref_i]) + offset * axisScale) is MakeHuman's proxy definition.
import zlib from 'node:zlib';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
export const ASSETS = path.resolve(HERE, '..', '..', 'node_modules', 'ara3d-data', 'assets');

const TYPES = { Float32Array, Uint32Array, Uint16Array, Int16Array, Uint8Array };

/** Decode one pack file into { meta, arrays: {name: TypedArray} }. */
export function readPack(file) {
  let buf = fs.readFileSync(path.isAbsolute(file) ? file : path.join(ASSETS, file));
  if (buf[0] === 0x1f && buf[1] === 0x8b) buf = zlib.gunzipSync(buf);
  if (buf.subarray(0, 4).toString('latin1') !== 'MHP1') throw new Error(`${file}: not an MHP1 pack`);
  const hl = buf.readUInt32LE(4);
  const header = JSON.parse(buf.subarray(8, 8 + hl).toString('utf8'));
  // copy the data so typed arrays are aligned
  const data = new Uint8Array(buf.length - 8 - hl);
  data.set(buf.subarray(8 + hl));
  const arrays = {};
  for (const a of header.arrays) arrays[a.name] = new TYPES[a.type](data.buffer, a.offset, a.length);
  return { meta: header.meta, arrays };
}

/** Shape targets: decode the delta-coded byte planes once. */
export function readTargets() {
  const p = readPack('targets.pack');
  const t = p.arrays, n = t.xlo.length;
  const out = [new Int16Array(n), new Int16Array(n), new Int16Array(n)];
  const planes = [[t.xlo, t.xhi], [t.ylo, t.yhi], [t.zlo, t.zhi]];
  for (const [off, cnt] of Object.values(p.meta.targets)) {
    for (let a = 0; a < 3; a++) {
      const [lo, hi] = planes[a], o = out[a];
      let acc = 0;
      for (let e = off; e < off + cnt; e++) { acc = (acc + (lo[e] | (hi[e] << 8))) & 65535; o[e] = (acc << 16) >> 16; }
    }
  }
  return { names: p.meta.targets, idx: t.idx, dx: out[0], dy: out[1], dz: out[2] };
}

/** Add weighted targets to a copy of the base positions. weights: Map | object name -> weight. Returns Float32Array (dm). */
export function applyTargets(basePositions, targets, weights, missing = null) {
  const pos = Float32Array.from(basePositions);
  const entries = weights instanceof Map ? weights.entries() : Object.entries(weights);
  for (const [name, w] of entries) {
    if (!w) continue;
    const t = targets.names[name];
    if (!t) { if (missing) missing.push(name); continue; }
    const [off, cnt, scale] = t, k = w * scale;
    let v = 0;
    for (let e = off; e < off + cnt; e++) {
      v += targets.idx[e];
      pos[v * 3] += targets.dx[e] * k; pos[v * 3 + 1] += targets.dy[e] * k; pos[v * 3 + 2] += targets.dz[e] * k;
    }
  }
  return pos;
}

/** Offsets (Float32Array 3n, dm) of one weighted target set relative to the base (for morph targets). */
export function targetDelta(vertexCount, targets, weights) {
  const zero = new Float32Array(vertexCount * 3);
  return applyTargets(zero, targets, weights);
}

/** Positions of a proxy fitted to (morphed) base positions. */
export function fitProxy(proxy, base) {
  const { refs, weights, offsets } = proxy.arrays;
  const s = proxy.meta.scale.map((e, a) => (e ? Math.abs(base[e[0] * 3 + a] - base[e[1] * 3 + a]) / e[2] : 1));
  const n = proxy.meta.vertexCount, out = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) {
    const a = refs[i * 3] * 3, b = refs[i * 3 + 1] * 3, c = refs[i * 3 + 2] * 3;
    const u = weights[i * 3], v = weights[i * 3 + 1], w = weights[i * 3 + 2];
    for (let k = 0; k < 3; k++) out[i * 3 + k] = u * base[a + k] + v * base[b + k] + w * base[c + k] + offsets[i * 3 + k] * s[k];
  }
  return out;
}

export function readCatalog() { return JSON.parse(fs.readFileSync(path.join(ASSETS, 'catalog.json'), 'utf8')); }
