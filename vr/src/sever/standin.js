// Stand-in humanoid implementing the Avatar dismemberment subset of docs/CONTRACTS.md §14
// (root, PARTS, bake(), partAt(), partBounds(), sever(), severed, setVisible(), setTransform(), dispose()).
// Used by Sever's tests (and as a fallback dummy body) until the realistic avatars of src/char exist.
//
// Build: 17 parts, each a closed capsule rigidly bound to its own "bone" (Object3D) in a small hierarchy
// (rigid skinning: every vertex 100 % on its part's bone), ~11k triangles, UV-checker texture. bake() writes the
// current pose in WORLD space; sever(part, plane) slices the part's own mesh in bone space, keeps the proximal side
// (with a cap = stump) and hides every part further down the chain.
import * as THREE from 'three';
import { sliceMesh } from './slice.js';

export const PARTS = ['head', 'neck', 'chest', 'abdomen', 'pelvis', 'upperArmL', 'forearmL', 'handL', 'upperArmR', 'forearmR', 'handR',
  'thighL', 'shinL', 'footL', 'thighR', 'shinR', 'footR'];
/** Skeleton parent of each part (dismemberment chains follow it). */
export const PART_PARENT = { head: 'neck', neck: 'chest', chest: 'abdomen', abdomen: 'pelvis', pelvis: null,
  upperArmL: 'chest', forearmL: 'upperArmL', handL: 'forearmL', upperArmR: 'chest', forearmR: 'upperArmR', handR: 'forearmR',
  thighL: 'pelvis', shinL: 'thighL', footL: 'shinL', thighR: 'pelvis', shinR: 'thighR', footR: 'shinR' };
/** The part and everything below it in the skeleton. */
export function chainOf(part) {
  const out = [part];
  for (let i = 0; i < out.length; i++) for (const p of PARTS) if (PART_PARENT[p] === out[i]) out.push(p);
  return out;
}

// rest pose (world, feet at 0, facing +Z, the character's left = +X): [part, joint xyz, segment xyz, radius]
const REST = [
  ['pelvis', [0, 0.88, 0], [0, 0.2, 0], 0.13],
  ['abdomen', [0, 1.08, 0], [0, 0.18, 0], 0.12],
  ['chest', [0, 1.26, 0], [0, 0.22, 0], 0.15],
  ['neck', [0, 1.48, 0], [0, 0.08, 0], 0.05],
  ['head', [0, 1.56, 0], [0, 0.14, 0.01], 0.1],
  ['upperArmL', [0.2, 1.44, 0], [0.06, -0.28, 0], 0.05],
  ['forearmL', [0.26, 1.16, 0], [0.03, -0.25, 0.02], 0.042],
  ['handL', [0.29, 0.91, 0.02], [0.01, -0.13, 0.01], 0.034],
  ['upperArmR', [-0.2, 1.44, 0], [-0.06, -0.28, 0], 0.05],
  ['forearmR', [-0.26, 1.16, 0], [-0.03, -0.25, 0.02], 0.042],
  ['handR', [-0.29, 0.91, 0.02], [-0.01, -0.13, 0.01], 0.034],
  ['thighL', [0.1, 0.9, 0], [0.01, -0.42, 0], 0.075],
  ['shinL', [0.11, 0.48, 0], [0.01, -0.4, -0.01], 0.055],
  ['footL', [0.12, 0.08, -0.01], [0, -0.03, 0.17], 0.042],
  ['thighR', [-0.1, 0.9, 0], [-0.01, -0.42, 0], 0.075],
  ['shinR', [-0.11, 0.48, 0], [-0.01, -0.4, -0.01], 0.055],
  ['footR', [-0.12, 0.08, -0.01], [0, -0.03, 0.17], 0.042],
];

let _checker = null;
function checkerTexture() {
  if (_checker) return _checker;
  const N = 64, data = new Uint8Array(N * N * 4);
  for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) {
    const on = ((x >> 3) + (y >> 3)) & 1, i = (y * N + x) * 4;
    const c = on ? [214, 190, 160] : [120, 92, 150];
    data[i] = c[0]; data[i + 1] = c[1]; data[i + 2] = c[2]; data[i + 3] = 255;
  }
  _checker = new THREE.DataTexture(data, N, N);
  _checker.wrapS = _checker.wrapT = THREE.RepeatWrapping;
  _checker.colorSpace = THREE.SRGBColorSpace;
  _checker.magFilter = THREE.NearestFilter;
  _checker.needsUpdate = true;
  return _checker;
}

let _mat = null;
const _v = new THREE.Vector3(), _a = new THREE.Vector3(), _b = new THREE.Vector3(), _n3 = new THREE.Matrix3();
const _pl = new THREE.Plane(), _m4 = new THREE.Matrix4();

export class StandinAvatar {
  /** opts: { capMaterial (THREE.Material for stumps), name } */
  constructor(opts = {}) {
    if (!_mat) _mat = new THREE.MeshLambertMaterial({ map: checkerTexture(), name: 'standin-skin' });
    this.material = _mat;
    this.capMaterial = opts.capMaterial || new THREE.MeshLambertMaterial({ color: 0x5a0d0d });
    this.PARTS = PARTS;
    this.root = new THREE.Group(); this.root.name = opts.name || 'standin';
    this.severed = new Set();
    this.loaded = true; this.ready = Promise.resolve(this);
    this.bones = {}; this.meshes = {}; this.seg = {}; this.radius = {};
    const joints = {};
    for (const [name, j, s, r] of REST) {
      joints[name] = new THREE.Vector3(...j);
      const bone = new THREE.Object3D(); bone.name = name;
      const parent = PART_PARENT[name] ? this.bones[PART_PARENT[name]] : this.root;
      bone.position.copy(joints[name]);
      if (PART_PARENT[name]) bone.position.sub(joints[PART_PARENT[name]]);
      parent.add(bone);
      this.bones[name] = bone;
      const seg = new THREE.Vector3(...s);
      this.seg[name] = seg; this.radius[name] = r;
      const geo = capsule(r, seg);
      const mesh = new THREE.Mesh(geo, [this.material, this.capMaterial]);
      mesh.name = 'standin-' + name;
      bone.add(mesh);
      this.meshes[name] = mesh;
    }
    this.root.updateMatrixWorld(true);
  }

  setTransform(pos, yaw = 0) { this.root.position.copy(pos); this.root.rotation.set(0, yaw, 0); this.root.updateMatrixWorld(true); }
  setVisible(b) { this.root.visible = !!b; }
  /** Simple idle / swing pose (t seconds, amount 0..1) so bake() is tested on a non-rest pose. */
  pose(t, amount = 1) {
    const s = Math.sin(t * 2.2) * 0.5 * amount;
    this.bones.upperArmL.rotation.x = s; this.bones.upperArmR.rotation.x = -s;
    this.bones.forearmL.rotation.x = -0.4 * amount; this.bones.forearmR.rotation.x = -0.4 * amount;
    this.bones.thighL.rotation.x = -s * 0.6; this.bones.thighR.rotation.x = s * 0.6;
    this.bones.shinL.rotation.x = 0.3 * amount; this.bones.shinR.rotation.x = 0.3 * amount;
    this.root.updateMatrixWorld(true);
  }

  /** CPU snapshot of the current pose in world space (contract §14 BakedMesh). */
  bake() {
    this.root.updateMatrixWorld(true);
    const list = [];
    let nv = 0, ni = 0;
    for (let pi = 0; pi < PARTS.length; pi++) {
      const m = this.meshes[PARTS[pi]];
      if (!m.visible) continue;
      list.push([pi, m]); nv += m.geometry.attributes.position.count; ni += m.geometry.index.count;
    }
    const positions = new Float32Array(nv * 3), normals = new Float32Array(nv * 3), uvs = new Float32Array(nv * 2);
    const parts = new Uint8Array(nv);
    const byMat = [[], []];
    let vo = 0;
    for (const [pi, m] of list) {
      const g = m.geometry, P = g.attributes.position.array, N = g.attributes.normal.array, U = g.attributes.uv.array;
      const mw = m.matrixWorld; _n3.getNormalMatrix(mw);
      const n = g.attributes.position.count;
      for (let i = 0; i < n; i++) {
        _v.fromArray(P, i * 3).applyMatrix4(mw).toArray(positions, (vo + i) * 3);
        _v.fromArray(N, i * 3).applyMatrix3(_n3).normalize().toArray(normals, (vo + i) * 3);
        uvs[(vo + i) * 2] = U[i * 2]; uvs[(vo + i) * 2 + 1] = U[i * 2 + 1];
        parts[vo + i] = pi;
      }
      const I = g.index.array;
      const groups = g.groups.length ? g.groups : [{ start: 0, count: I.length, materialIndex: 0 }];
      for (const gr of groups) for (let j = gr.start; j < gr.start + gr.count; j++) byMat[gr.materialIndex ? 1 : 0].push(I[j] + vo);
      vo += n;
    }
    const indices = new Uint32Array(ni);
    indices.set(byMat[0], 0); indices.set(byMat[1], byMat[0].length);
    const groups = [{ start: 0, count: byMat[0].length, materialIndex: 0 }];
    if (byMat[1].length) groups.push({ start: byMat[0].length, count: byMat[1].length, materialIndex: 1 });
    return { positions, normals, uvs, indices, parts, groups, materials: [this.material, this.capMaterial] };
  }

  _segWorld(part, a, b) {
    const bone = this.bones[part];
    a.set(0, 0, 0).applyMatrix4(bone.matrixWorld);
    b.copy(this.seg[part]).applyMatrix4(bone.matrixWorld);
  }

  partBounds(part, out) {
    if (!this.bones[part]) return null;
    this._segWorld(part, _a, _b);
    out.center = out.center || new THREE.Vector3();
    out.center.copy(_a).add(_b).multiplyScalar(0.5);
    out.radius = _a.distanceTo(_b) * 0.5 + this.radius[part];
    return out;
  }

  partAt(p) {
    let best = null, bd = Infinity;
    for (const part of PARTS) {
      if (!this.meshes[part].visible) continue;
      this._segWorld(part, _a, _b);
      const d = distToSeg(p, _a, _b) - this.radius[part];
      if (d < bd) { bd = d; best = part; }
    }
    return bd < 0.15 ? best : null;
  }

  /** The live avatar loses everything beyond the plane along the chain of `part` (stump capped). */
  sever(part, planeWorld) {
    if (!this.bones[part] || this.severed.has(part)) return false;
    const mesh = this.meshes[part];
    if (!mesh.visible) return false;
    this.root.updateMatrixWorld(true);
    _m4.copy(mesh.matrixWorld).invert();
    _pl.copy(planeWorld).applyMatrix4(_m4);           // plane in the part's local frame
    const g = mesh.geometry;
    const src = { positions: g.attributes.position.array, normals: g.attributes.normal.array, uvs: g.attributes.uv.array,
      indices: g.index.array, groups: g.groups.length ? g.groups : null };
    // keep the side containing the proximal joint (local origin)
    const keepPos = _pl.constant >= 0;
    const r = sliceMesh(src, _pl, { capMaterial: 1 });
    const keep = keepPos ? r.pos : r.neg;
    for (const p of chainOf(part)) { if (p !== part) this.meshes[p].visible = false; this.severed.add(p); }
    if (!keep.length) { mesh.visible = false; return true; }
    let c = keep[0]; for (const k of keep) if (k.volume > c.volume) c = k;
    const ng = new THREE.BufferGeometry();
    ng.setAttribute('position', new THREE.BufferAttribute(c.positions, 3));
    ng.setAttribute('normal', new THREE.BufferAttribute(c.normals, 3));
    ng.setAttribute('uv', new THREE.BufferAttribute(c.uvs, 2));
    ng.setIndex(new THREE.BufferAttribute(c.indices, 1));
    for (const gr of c.groups) ng.addGroup(gr.start, gr.count, gr.materialIndex >= 1 ? 1 : 0);
    g.dispose();
    mesh.geometry = ng;
    return true;
  }

  restore() {
    for (const [name, , s, r] of REST) {
      const m = this.meshes[name];
      if (this.severed.has(name)) { m.geometry.dispose(); m.geometry = capsule(r, new THREE.Vector3(...s)); }
      m.visible = true;
    }
    this.severed.clear();
  }

  dispose() {
    this.root.parent?.remove(this.root);
    for (const p of PARTS) this.meshes[p].geometry.dispose();
  }
}

function distToSeg(p, a, b) {
  const abx = b.x - a.x, aby = b.y - a.y, abz = b.z - a.z;
  const l2 = abx * abx + aby * aby + abz * abz;
  let t = l2 > 0 ? ((p.x - a.x) * abx + (p.y - a.y) * aby + (p.z - a.z) * abz) / l2 : 0;
  t = Math.max(0, Math.min(1, t));
  const x = a.x + abx * t - p.x, y = a.y + aby * t - p.y, z = a.z + abz * t - p.z;
  return Math.sqrt(x * x + y * y + z * z);
}

/** Closed capsule from the local origin along seg (radius r). */
function capsule(r, seg) {
  const len = seg.length();
  const g = new THREE.CapsuleGeometry(r, Math.max(0.001, len), 8, 22);
  g.rotateX(0); // CapsuleGeometry is along +Y, centred
  const q = new THREE.Quaternion().setFromUnitVectors(new THREE.Vector3(0, 1, 0), seg.clone().normalize());
  g.applyQuaternion(q);
  g.translate(seg.x / 2, seg.y / 2, seg.z / 2);
  // UVs: scale the checker so squares look roughly square on every limb
  const uv = g.attributes.uv.array;
  for (let i = 0; i < uv.length; i += 2) { uv[i] *= 4; uv[i + 1] *= Math.max(1, (len + 2 * r) * 10); }
  g.clearGroups(); g.addGroup(0, g.index.count, 0);
  return g;
}
