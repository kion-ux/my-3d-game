// Node-side loader for the avatar GLBs of public/models/char (no three.js): decodes the rig (bone heads / tails in
// bind space, parents), the LOD0 meshes (positions, normals, indices, _PART ids, uv, skin indices / weights) and
// rebuilds the asset fields that src/char/avatar/assets.js derives at load time (partSeg, eyeMid, mouth) with the
// same formulas, so pure modules that take a CharAsset (src/sever/anatomy.js) can be tested in plain node.
// Helper module for tests/unit/*.test.mjs (running it on its own does nothing).
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import MANIFEST from '../../src/char/avatar/manifest.gen.js';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
export const CHAR_DIR = path.join(ROOT, 'public', 'models', 'char');
export { MANIFEST };

const COMP = { 5120: Int8Array, 5121: Uint8Array, 5122: Int16Array, 5123: Uint16Array, 5125: Uint32Array, 5126: Float32Array };
const NCOMP = { SCALAR: 1, VEC2: 2, VEC3: 3, VEC4: 4, MAT4: 16 };

export function readGlb(file) {
  const buf = fs.readFileSync(file);
  const jlen = buf.readUInt32LE(12);
  const json = JSON.parse(buf.subarray(20, 20 + jlen).toString('utf8'));
  const boff = 20 + jlen;
  const blen = buf.readUInt32LE(boff);
  const bin = buf.subarray(boff + 8, boff + 8 + blen);
  const acc = (i) => {
    const a = json.accessors[i], bv = json.bufferViews[a.bufferView];
    const T = COMP[a.componentType], nc = NCOMP[a.type], size = T.BYTES_PER_ELEMENT;
    const stride = bv.byteStride || nc * size, start = (bv.byteOffset || 0) + (a.byteOffset || 0);
    const out = new T(a.count * nc);
    const dv = new DataView(bin.buffer, bin.byteOffset, bin.byteLength);
    const get = { 5120: 'getInt8', 5121: 'getUint8', 5122: 'getInt16', 5123: 'getUint16', 5125: 'getUint32', 5126: 'getFloat32' }[a.componentType];
    for (let e = 0; e < a.count; e++) for (let c = 0; c < nc; c++) out[e * nc + c] = dv[get](start + e * stride + c * size, true);
    return out;
  };
  return { json, acc };
}

const _cache = new Map();

/** Load preset `id` (manifest id) into a CharAsset-like record. */
export function loadPreset(id) {
  if (_cache.has(id)) return _cache.get(id);
  const info = MANIFEST.presets.find((p) => p.id === id);
  if (!info) throw new Error(`unknown preset ${id}`);
  const { json, acc } = readGlb(path.join(CHAR_DIR, info.glb));
  const skin = json.skins[0], joints = skin.joints, nb = joints.length;
  const names = joints.map((j) => json.nodes[j].name), idx = {};
  names.forEach((n, i) => { idx[n] = i; });
  const nodeToBone = new Map(joints.map((j, i) => [j, i]));
  const parent = new Int8Array(nb).fill(-1), head = new Float32Array(nb * 3), tail = new Float32Array(nb * 3), part = new Uint8Array(nb);
  const world = new Map();
  const walk = (ni, p) => {
    const nd = json.nodes[ni], t = nd.translation || [0, 0, 0];
    if (nd.rotation || nd.scale || nd.matrix) throw new Error(`${id}: node ${nd.name} has rotation/scale (loader assumes translations only)`);
    const w = [p[0] + t[0], p[1] + t[1], p[2] + t[2]];
    world.set(ni, w);
    for (const c of nd.children || []) walk(c, w);
  };
  for (const r of json.scenes[json.scene || 0].nodes) walk(r, [0, 0, 0]);
  joints.forEach((j, i) => {
    const nd = json.nodes[j], w = world.get(j);
    head.set(w, i * 3);
    tail.set(nd.extras?.tail || [w[0], w[1] + 0.05, w[2]], i * 3);
    part[i] = nd.extras?.part ?? 0;
    const pj = joints.find((q) => (json.nodes[q].children || []).includes(j));
    parent[i] = pj === undefined ? -1 : nodeToBone.get(pj);
  });
  const meshes = {};
  for (const nd of json.nodes) {
    if (nd.mesh === undefined) continue;
    const prim = json.meshes[nd.mesh].primitives[0], a = prim.attributes;
    meshes[nd.name] = {
      pos: Float32Array.from(acc(a.POSITION)), nrm: Float32Array.from(acc(a.NORMAL)), uv: Float32Array.from(acc(a.TEXCOORD_0)),
      part: Uint8Array.from(acc(a._PART)), index: Uint32Array.from(acc(prim.indices)),
      joints: acc(a.JOINTS_0), weights: Float32Array.from(acc(a.WEIGHTS_0)),
    };
  }
  const asset = { id, info, nb, names, idx, parent, head, tail, part, meshes, heightM: info.height };
  buildPartsLikeAssets(asset);
  asset.eyeMid = [0, 1, 2].map((k) => (head[idx.LeftEye * 3 + k] + head[idx.RightEye * 3 + k]) / 2);
  asset.mouth = mouthLikeAssets(asset);
  // BufferGeometry-shaped views (what CharAsset.geo holds at runtime: attributes.position.array, index.array)
  const geo = (m) => ({ attributes: { position: { array: m.pos }, normal: { array: m.nrm }, uv: { array: m.uv }, _PART: { array: m.part } }, index: { array: m.index } });
  asset.geo = { skin: geo(meshes.lod0_skin), cloth: geo(meshes.lod0_cloth), face: geo(meshes.lod0_face), hair: geo(meshes.lod0_hair), lod1: geo(meshes.lod1) };
  _cache.set(id, asset);
  return asset;
}

/** Same formulas as CharAsset._buildParts (src/char/avatar/assets.js). */
function buildPartsLikeAssets(A) {
  const I = A.idx, H = A.head, T = A.tail, seg = new Float32Array(17 * 8);
  const rel = (bone, p) => [p[0] - H[I[bone] * 3], p[1] - H[I[bone] * 3 + 1], p[2] - H[I[bone] * 3 + 2]];
  const hd = (n) => [H[I[n] * 3], H[I[n] * 3 + 1], H[I[n] * 3 + 2]];
  const tl = (n) => [T[I[n] * 3], T[I[n] * 3 + 1], T[I[n] * 3 + 2]];
  const k = A.info.height / 1.72;
  const R = A.info.partRadius || null;
  const DEF = [0.105, 0.062, 0.15, 0.135, 0.15, 0.052, 0.042, 0.045, 0.052, 0.042, 0.045, 0.085, 0.058, 0.05, 0.085, 0.058, 0.05];
  const set = (p, bone, a, b) => { const o = p * 8; seg[o] = I[bone]; seg.set(rel(bone, a), o + 1); seg.set(rel(bone, b), o + 4); seg[o + 7] = R ? R[p] : DEF[p] * k; };
  const mid = (a, b) => [(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2];
  const headC = hd('Head'), headTop = [headC[0], A.info.height - 0.09 * k, headC[2] + 0.02];
  set(0, 'Head', [headC[0], headC[1] + 0.07 * k, headC[2] + 0.02], headTop);
  set(1, 'Neck', hd('Neck'), hd('Head'));
  set(2, 'Spine1', hd('Spine1'), hd('Neck'));
  set(3, 'Spine', hd('Spine'), hd('Spine1'));
  set(4, 'Hips', hd('Spine'), mid(hd('LeftUpLeg'), hd('RightUpLeg')));
  for (const [S, o] of [['Left', 5], ['Right', 8]]) {
    set(o, `${S}Arm`, hd(`${S}Arm`), hd(`${S}ForeArm`));
    set(o + 1, `${S}ForeArm`, hd(`${S}ForeArm`), hd(`${S}Hand`));
    set(o + 2, `${S}Hand`, hd(`${S}Hand`), tl(`${S}HandMiddle3`));
  }
  for (const [S, o] of [['Left', 11], ['Right', 14]]) {
    set(o, `${S}UpLeg`, hd(`${S}UpLeg`), hd(`${S}Leg`));
    set(o + 1, `${S}Leg`, hd(`${S}Leg`), hd(`${S}Foot`));
    set(o + 2, `${S}Foot`, hd(`${S}Foot`), tl(`${S}ToeBase`));
  }
  A.partSeg = seg;
}

/** Same mouth landmarks as CharAsset._fixMouth: front of the teeth zF and their vertical range. */
function mouthLikeAssets(A) {
  const f = A.meshes.lod0_face, n = f.pos.length / 3, jaw = A.idx.Jaw;
  let zF = -Infinity, yLo = Infinity, yHi = -Infinity;
  for (let v = 0; v < n; v++) {
    const u = f.uv[v * 2];
    if (u < 0.5 || u >= 0.75) continue;
    zF = Math.max(zF, f.pos[v * 3 + 2]); yLo = Math.min(yLo, f.pos[v * 3 + 1]); yHi = Math.max(yHi, f.pos[v * 3 + 1]);
  }
  void jaw;
  return zF > -Infinity ? { zF, yLo, yHi } : null;
}
