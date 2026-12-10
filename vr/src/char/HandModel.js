// Realistic rigged hands. Loads public/models/hand-{left,right}.glb (WebXR generic hand, MIT, 25 joints named after
// the WebXR hand joints, all in one flat list) and turns each into HandData: geometry in "hand space" H (the GLB's
// own space: fingers along -Y, thumb toward -Z, back of the RIGHT hand toward +X / LEFT toward -X) with procedural
// skin masks (palm / creases / fingertips as vertex-colour modulation, nail coordinates, glove coordinate), a
// canonical bone hierarchy, pose axes and the grip frame (WebXR grip space of the closed hand, expressed in H).
// If a GLB cannot be loaded a simple procedural hand with the same skeleton is generated instead (never throws).
// HandRig = 25 bones + the finger pose library (per-joint curl / spread angles, smoothly blended).
import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { MeshBuilder, ell } from './MeshBuilder.js';

export const HAND_BONES = ['wrist',
  'thumb-metacarpal', 'thumb-phalanx-proximal', 'thumb-phalanx-distal', 'thumb-tip',
  ...['index', 'middle', 'ring', 'pinky'].flatMap((f) => ['metacarpal', 'phalanx-proximal', 'phalanx-intermediate', 'phalanx-distal', 'tip'].map((p) => `${f}-finger-${p}`))];
export const HAND_PARENT = [-1, 0, 1, 2, 3, 0, 5, 6, 7, 8, 0, 10, 11, 12, 13, 0, 15, 16, 17, 18, 0, 20, 21, 22, 23];
const FINGERS = [[5, 6, 7, 8, 9], [10, 11, 12, 13, 14], [15, 16, 17, 18, 19], [20, 21, 22, 23, 24]];
// Rest joints of the right hand (x, y, z, qx, qy, qz, qw) in H space: fallback when the GLB is unavailable.
const REST_RIGHT = [0.0391, 0.0558, 0.0092, -0.5, -0.5, -0.5, 0.5, 0.02, 0.0198, -0.0189, -0.4643, 0.1583, -0.2094, 0.8459, 0.0048, -0.0034, -0.0358, -0.4183, 0.0352, -0.2559, 0.8708, -0.0046, -0.0273, -0.0578, -0.345, 0.1087, -0.2086, 0.9087, -0.0098, -0.0359, -0.0687, -0.3435, 0.1142, -0.2148, 0.9071, 0.0321, 0.0266, -0.001, -0.4802, -0.4549, -0.5219, 0.5386, 0.0318, -0.0328, -0.0144, -0.5426, -0.4637, -0.5029, 0.4875, 0.0286, -0.078, -0.0129, -0.5373, -0.487, -0.5076, 0.4653, 0.0264, -0.1021, -0.0115, -0.5076, -0.5423, -0.4631, 0.4835, 0.027, -0.1136, -0.0103, -0.5125, -0.5477, -0.458, 0.477, 0.0331, 0.0267, 0.0057, -0.4623, -0.5136, -0.5418, 0.4785, 0.0366, -0.0359, 0.0074, -0.5452, -0.5015, -0.5052, 0.4428, 0.0321, -0.0823, 0.0118, -0.5477, -0.5186, -0.496, 0.4301, 0.0293, -0.1096, 0.0148, -0.4841, -0.5787, -0.4641, 0.4641, 0.0304, -0.1216, 0.0165, -0.4804, -0.5764, -0.469, 0.4658, 0.0331, 0.0288, 0.0173, -0.4707, -0.5854, -0.5307, 0.3925, 0.0326, -0.0289, 0.0266, -0.5545, -0.5538, -0.4881, 0.3842, 0.0282, -0.0705, 0.0359, -0.546, -0.5786, -0.4913, 0.3546, 0.025, -0.0961, 0.0423, -0.5122, -0.5766, -0.5031, 0.3899, 0.0242, -0.1078, 0.0447, -0.5107, -0.5773, -0.5058, 0.3875, 0.0297, 0.0217, 0.0322, -0.4594, -0.643, -0.5348, 0.2993, 0.0254, -0.0181, 0.0442, -0.518, -0.5807, -0.5245, 0.3454, 0.021, -0.0516, 0.0515, -0.516, -0.6264, -0.4996, 0.3029, 0.0182, -0.0706, 0.0581, -0.4844, -0.6212, -0.5096, 0.3461, 0.0174, -0.0821, 0.0611, -0.4981, -0.6316, -0.4963, 0.3266];

// ---------------------------------------------------------------------------------------------- pose library
// 20 angles (radians): thumb [opposition, adduction, mcp flex, ip flex], then index / middle / ring / pinky
// [mcp curl, pip curl, dip curl, spread].
const P = (...a) => new Float32Array(a);
export const POSES = {
  flat: P(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
  relax: P(0.2, 0.12, 0.15, 0.22, 0.32, 0.42, 0.24, 0, 0.42, 0.52, 0.3, 0, 0.48, 0.58, 0.32, 0, 0.55, 0.6, 0.32, 0.03),
  fist: P(0.62, 0.5, 0.55, 0.95, 1.42, 1.72, 1.12, 0, 1.46, 1.74, 1.14, 0, 1.5, 1.74, 1.12, 0, 1.54, 1.72, 1.1, 0),
  grip: P(0.55, 0.42, 0.35, 0.6, 1.02, 1.36, 0.8, 0, 1.12, 1.42, 0.85, 0, 1.18, 1.45, 0.86, 0, 1.24, 1.46, 0.86, 0),
  hold: P(0.42, 0.24, 0.2, 0.32, 0.62, 0.92, 0.48, -0.03, 1.06, 1.38, 0.8, 0, 1.12, 1.42, 0.82, 0, 1.18, 1.44, 0.84, 0),
  point: P(0.62, 0.48, 0.5, 0.8, 0.04, 0.05, 0.03, 0, 1.44, 1.72, 1.12, 0, 1.5, 1.74, 1.12, 0, 1.54, 1.72, 1.1, 0),
  cast: P(-0.1, -0.42, -0.08, -0.05, -0.14, 0.22, 0.15, 0.26, -0.12, 0.25, 0.18, 0.02, -0.1, 0.3, 0.2, 0.2, -0.08, 0.32, 0.22, 0.4),
  pinch: P(0.6, 0.22, 0.3, 0.38, 0.86, 0.86, 0.46, 0, 0.55, 0.65, 0.35, 0, 0.6, 0.7, 0.38, 0, 0.66, 0.7, 0.4, 0),
  draw: P(0.55, 0.42, 0.4, 0.62, 0.35, 1.26, 0.86, 0, 0.36, 1.3, 0.9, 0, 0.4, 1.3, 0.9, 0, 1.2, 1.5, 0.9, 0),
  // 剣印 (sword sign, 断弧 trace drawing): index + middle straight and closed together, ring + pinky curled, thumb
  // pressed over the curled ring finger
  sword: P(0.66, 0.5, 0.52, 0.84, 0.02, 0.04, 0.02, -0.07, 0.02, 0.04, 0.02, -0.03, 1.5, 1.74, 1.12, 0, 1.54, 1.72, 1.1, 0),
};
/** Index finger pulling the trigger / remaining fingers squeezing the grip (controller driven pose). */
const TRIGGER_INDEX = [0.92, 1.34, 0.74, 0];
/** out = lerp(a, b, t) for pose arrays. */
export function mixPose(out, a, b, t) { for (let i = 0; i < 20; i++) out[i] = a[i] + (b[i] - a[i]) * t; return out; }
/** Controller pose: trigger curls the index, grip curls the other fingers, thumb moves to the pressed control. */
export function controllerPose(out, trigger, grip, thumb = 0) {
  const h = POSES.hold;
  for (let i = 0; i < 20; i++) out[i] = h[i];
  for (let k = 0; k < 4; k++) out[4 + k] = h[4 + k] + (TRIGGER_INDEX[k] - h[4 + k]) * trigger;
  for (let i = 8; i < 20; i++) out[i] = h[i] + (i % 4 !== 3 ? 0.14 * grip : 0);          // squeeze = tighter fist
  out[0] = h[0] + 0.14 * thumb; out[1] = h[1] + 0.12 * thumb; out[2] = h[2] + 0.2 * thumb; out[3] = h[3] + 0.32 * thumb;
  return out;
}

const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _v3 = new THREE.Vector3(), _q = new THREE.Quaternion(), _m = new THREE.Matrix4();
const AX = new THREE.Vector3(1, 0, 0), AY = new THREE.Vector3(0, 1, 0);

// ---------------------------------------------------------------------------------------------- HandRig
export class HandRig {
  constructor(data) {
    this.data = data;
    this.bones = []; this.restQ = [];
    for (let i = 0; i < 25; i++) { const b = new THREE.Bone(); b.name = `${data.side}-${HAND_BONES[i]}`; this.bones.push(b); }
    for (let i = 0; i < 25; i++) {
      const p = HAND_PARENT[i], b = this.bones[i];
      if (p < 0) _m.copy(data.rest[i]); else { _m.copy(data.rest[p]).invert().multiply(data.rest[i]); this.bones[p].add(b); }
      _m.decompose(b.position, b.quaternion, _v);
      this.restQ.push(b.quaternion.clone());
    }
    this.wrist = this.bones[0];
    this.cur = new Float32Array(POSES.relax);
    this.apply();
  }
  /** Move the finger angles toward `target` (20 angles) and write the bone rotations. */
  update(target, dt, rate = 16) {
    const k = 1 - Math.exp(-rate * dt), c = this.cur;
    for (let i = 0; i < 20; i++) c[i] += (target[i] - c[i]) * k;
    this.apply();
  }
  setPose(pose) { this.cur.set(pose); this.apply(); }
  apply() {
    const c = this.cur, b = this.bones, rq = this.restQ, ax = this.data.axes;
    b[1].quaternion.copy(rq[1]).multiply(_q.setFromAxisAngle(ax.thumbOpp, c[0])).multiply(_q.setFromAxisAngle(ax.thumbAdd, c[1]));
    b[2].quaternion.copy(rq[2]).multiply(_q.setFromAxisAngle(AX, -c[2]));
    b[3].quaternion.copy(rq[3]).multiply(_q.setFromAxisAngle(AX, -c[3]));
    for (let k = 0; k < 4; k++) {
      const o = 4 + k * 4, f = FINGERS[k];
      b[f[1]].quaternion.copy(rq[f[1]]).multiply(_q.setFromAxisAngle(AY, ax.spread[k] * c[o + 3])).multiply(_q.setFromAxisAngle(AX, -c[o]));
      b[f[2]].quaternion.copy(rq[f[2]]).multiply(_q.setFromAxisAngle(AX, -c[o + 1]));
      b[f[3]].quaternion.copy(rq[f[3]]).multiply(_q.setFromAxisAngle(AX, -c[o + 2]));
    }
  }
}

// ---------------------------------------------------------------------------------------------- HandData
function restFromTable(side) {
  const out = [];
  for (let i = 0; i < 25; i++) {
    const o = i * 7, s = side === 'left' ? -1 : 1;
    _v.set(REST_RIGHT[o] * s, REST_RIGHT[o + 1], REST_RIGHT[o + 2]);
    _q.set(REST_RIGHT[o + 3], REST_RIGHT[o + 4] * s, REST_RIGHT[o + 5] * s, REST_RIGHT[o + 6]).normalize();
    out.push(new THREE.Matrix4().compose(_v, _q, _v2.set(1, 1, 1)));
  }
  return out;
}

/** Simple lofted hand (palm + finger tubes) on the canonical skeleton: used only when the GLB failed to load. */
function fallbackGeometry(Pj, Qj) {
  const B = new MeshBuilder(), white = [1, 1, 1];
  const axis = (i, x, y, z) => _v.set(x, y, z).applyQuaternion(Qj[i]).toArray();
  const Xw = axis(0, 1, 0, 0), Yw = axis(0, 0, 1, 0), Zw = new THREE.Vector3(0, 0, 1).applyQuaternion(Qj[0]);
  const a = Pj[0].clone().addScaledVector(Zw, 0.022), b = Pj[11];
  const palm = [[0, 0.027, 0.018], [0.3, 0.031, 0.02], [0.65, 0.04, 0.017], [0.95, 0.042, 0.013], [1.08, 0.034, 0.008]]
    .map(([t, rx, ry]) => ({ c: a.clone().lerp(b, t).toArray(), u: Xw, v: Yw, f: ell(rx, ry, 2.6), color: white, w: [0, 1] }));
  B.loft(palm, { n: 12, capStart: true, capEnd: true });
  const tube = (chain, radii) => {
    const rings = [];
    for (let k = 0; k < chain.length - 1; k++) {
      const i = chain[k], j = chain[k + 1], u = axis(i, 1, 0, 0), v = axis(i, 0, 1, 0);
      const r0 = radii[k], r1 = radii[k + 1];
      rings.push({ c: Pj[i].toArray(), u, v, f: ell(r0, r0 * 0.9), color: white, w: k === 0 ? [i, 1] : [chain[k - 1], 0.5, i, 0.5] });
      rings.push({ c: Pj[i].clone().lerp(Pj[j], 0.5).toArray(), u, v, f: ell((r0 + r1) / 2, (r0 + r1) * 0.45), color: white, w: [i, 1] });
      if (k === chain.length - 2) rings.push({ c: Pj[i].clone().lerp(Pj[j], 0.93).toArray(), u, v, f: ell(r1 * 0.8, r1 * 0.7), color: white, w: [i, 1] });
    }
    B.loft(rings, { n: 8, capStart: true, capEnd: true });
  };
  tube([1, 2, 3, 4], [0.0125, 0.0108, 0.0095, 0.008]);
  for (const f of FINGERS) tube(f.slice(1), f[0] === 20 ? [0.0078, 0.007, 0.0064, 0.0056] : [0.009, 0.0082, 0.0074, 0.0064]);
  const g = B.build();
  return { pos: g.attributes.position.array, nrm: g.attributes.normal.array, si: g.attributes.skinIndex.array, sw: g.attributes.skinWeight.array, idx: g.index.array };
}

/** Build HandData from rest joint matrices (H space) and raw skinned geometry (bone indices already canonical). */
export function makeHandData(side, rest, geo) {
  const sgn = side === 'left' ? -1 : 1;
  const Pj = rest.map((m) => new THREE.Vector3().setFromMatrixPosition(m));
  const Qj = rest.map((m) => new THREE.Quaternion().setFromRotationMatrix(m));
  const d = { side, sgn, rest, Pj, Qj, source: geo ? 'glb' : 'fallback' };
  if (!geo) geo = fallbackGeometry(Pj, Qj);
  const nv = geo.pos.length / 3;
  d.pos = geo.pos; d.nrm = geo.nrm; d.si = geo.si; d.sw = geo.sw; d.idx = geo.idx; d.uv = null;
  d.col = new Float32Array(nv * 3); d.glove = new Float32Array(nv); d.nail = new Float32Array(nv * 3);
  const D = new THREE.Vector3(0, 1, 0).applyQuaternion(Qj[0]);          // dorsal direction of the hand
  // --- pose axes ---------------------------------------------------------------------------------
  const dT = new THREE.Vector3(0, 0, -1).applyQuaternion(Qj[1]);
  const inv1 = Qj[1].clone().invert();
  const oppW = new THREE.Vector3().crossVectors(dT, D.clone().negate()).normalize();
  const toward = Pj[6].clone().sub(Pj[2]).normalize();
  const addW = D.clone().multiplyScalar(Math.sign(_v.crossVectors(D, dT).dot(toward)) || 1);
  const away = [Pj[6].clone().sub(Pj[11]), Pj[6].clone().sub(Pj[16]).multiplyScalar(0.3), Pj[16].clone().sub(Pj[11]), Pj[21].clone().sub(Pj[16])];
  d.axes = {
    thumbOpp: oppW.applyQuaternion(inv1), thumbAdd: addW.applyQuaternion(inv1),
    spread: FINGERS.map((f, k) => {
      const Yb = _v.set(0, 1, 0).applyQuaternion(Qj[f[1]]), dB = _v2.set(0, 0, -1).applyQuaternion(Qj[f[1]]);
      return Math.sign(_v3.crossVectors(Yb, dB).dot(away[k])) || 1;
    }),
  };
  // --- per-vertex masks ----------------------------------------------------------------------------
  const chainOf = new Int8Array(25).fill(-1);                           // -1 palm, 0 thumb, 1..4 fingers
  [2, 3, 4].forEach((i) => { chainOf[i] = 0; });
  FINGERS.forEach((f, k) => f.slice(1).forEach((i) => { chainOf[i] = k + 1; }));
  const tipInv = [4, 9, 14, 19, 24].map((i) => rest[i].clone().invert());
  const NAIL = [[0.0074, 0.0125], [0.0058, 0.0105], [0.006, 0.011], [0.0056, 0.0102], [0.0047, 0.009]];   // half width, length
  const ss = (a, b, x) => { const t = Math.min(1, Math.max(0, (x - a) / (b - a))); return t * t * (3 - 2 * t); };
  const p = new THREE.Vector3(), n = new THREE.Vector3(), by = new THREE.Vector3();
  // the tip joints sit inside the finger pads: find how far each fingertip really extends beyond its tip joint
  const dom = new Uint8Array(nv), domW = new Float32Array(nv), zEnd = [0, 0, 0, 0, 0];
  for (let i = 0; i < nv; i++) {
    let best = 0, bw = -1;
    for (let k = 0; k < 4; k++) if (d.sw[i * 4 + k] > bw) { bw = d.sw[i * 4 + k]; best = d.si[i * 4 + k]; }
    dom[i] = best; domW[i] = bw;
    const ch = chainOf[best];
    if (ch >= 0) zEnd[ch] = Math.min(zEnd[ch], p.fromArray(d.pos, i * 3).applyMatrix4(tipInv[ch]).z);
  }
  for (let i = 0; i < nv; i++) {
    p.fromArray(d.pos, i * 3); n.fromArray(d.nrm, i * 3);
    const best = dom[i], bw = domW[i];
    const ch = chainOf[best];
    by.set(0, 1, 0).applyQuaternion(Qj[ch < 0 ? 0 : best]);
    const dors = n.dot(by);                                             // +1 back of the hand, -1 palm side
    let r = 1, g = 1, b = 1;
    const palmK = ss(0.1, -0.5, dors);
    r += 0.07 * palmK; g -= 0.015 * palmK; b -= 0.03 * palmK;           // lighter, pinker palm
    const crease = ch >= 0 ? ss(0.86, 0.55, bw) : ss(0.8, 0.5, bw) * 0.5;
    r -= (0.13 - 0.05 * palmK) * crease; g -= 0.2 * crease; b -= 0.2 * crease;   // knuckle / joint creases
    let glove = 1, nx = 9, ny = 9, nz = -9;
    if (ch >= 0) {
      const tipI = ch === 0 ? 4 : FINGERS[ch - 1][4];
      const a = ch === 0 ? 2 : FINGERS[ch - 1][1], c = ch === 0 ? 3 : FINGERS[ch - 1][2];
      _v.subVectors(Pj[c], Pj[a]);
      const len = _v.length();
      const t = p.clone().sub(Pj[a]).dot(_v) / (len * len);             // 0 at the knuckle, 1 at the next joint
      glove = (ch === 0 ? 0.42 : 0.5) - t;
      const l = _v2.copy(p).applyMatrix4(tipInv[ch]);                   // tip frame: x lateral, y dorsal, z toward the base
      const [hw, nl] = NAIL[ch];
      nx = l.x / hw; ny = (zEnd[ch] + 0.0016 + nl - l.z) / nl; nz = l.y / 0.004 + 0.1;
      const pad = ss(0.012, 0.0, l.z - zEnd[ch] - 0.012) * ss(0.0, -0.6, dors);
      r += 0.05 * pad; g -= 0.07 * pad; b -= 0.06 * pad;                // rosy finger pads
    }
    d.col[i * 3] = r; d.col[i * 3 + 1] = g; d.col[i * 3 + 2] = b;
    d.glove[i] = glove; d.nail[i * 3] = nx; d.nail[i * 3 + 1] = ny; d.nail[i * 3 + 2] = nz;
  }
  // --- wrist cross-section (for the forearm that continues the hand) ----------------------------------
  const Xw = new THREE.Vector3(1, 0, 0).applyQuaternion(Qj[0]), Zw = new THREE.Vector3(0, 0, 1).applyQuaternion(Qj[0]);
  let x0 = 1, x1 = -1, y0 = 1, y1 = -1, zmax = 0;
  for (let i = 0; i < nv; i++) {
    p.fromArray(d.pos, i * 3).sub(Pj[0]);
    const z = p.dot(Zw);
    if (z > zmax) zmax = z;
    if (z < 0.008) continue;
    const x = p.dot(Xw), y = p.dot(D);
    x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y);
  }
  d.wristRing = x1 > x0 ? { cx: (x0 + x1) / 2, cy: (y0 + y1) / 2, rx: (x1 - x0) / 2, ry: (y1 - y0) / 2, len: zmax } : { cx: 0, cy: 0, rx: 0.028, ry: 0.02, len: 0.02 };
  // --- grip frame: WebXR grip space of the closed hand, expressed in H ----------------------------------
  const rig = new HandRig(d);
  rig.setPose(POSES.grip);
  rig.wrist.updateMatrixWorld(true);
  const cen = new THREE.Vector3(), cI = new THREE.Vector3(), cP = new THREE.Vector3();
  FINGERS.forEach((f, k) => f.slice(1).forEach((i) => {
    _v.setFromMatrixPosition(rig.bones[i].matrixWorld); cen.addScaledVector(_v, 1 / 16);
    if (k === 0) cI.addScaledVector(_v, 0.25); if (k === 3) cP.addScaledVector(_v, 0.25);
  }));
  const Z = cP.clone().sub(cI).normalize();                             // -Z runs along the handle toward the thumb side
  const X = D.clone().multiplyScalar(sgn); X.addScaledVector(Z, -X.dot(Z)).normalize();   // back of the right hand = +X
  const Y = new THREE.Vector3().crossVectors(Z, X);
  d.grip = new THREE.Matrix4().makeBasis(X, Y, Z).setPosition(cen);
  d.gripInv = d.grip.clone().invert();
  return d;
}

function extractGLB(gltf) {
  let mesh = null;
  gltf.scene.updateMatrixWorld(true);
  gltf.scene.traverse((o) => { if (o.isSkinnedMesh && !mesh) mesh = o; });
  if (!mesh) throw new Error('no skinned mesh');
  const sk = mesh.skeleton, map = sk.bones.map((b) => HAND_BONES.indexOf(b.name));
  const rest = new Array(25).fill(null);
  map.forEach((c, i) => { if (c >= 0) rest[c] = sk.boneInverses[i].clone().invert(); });
  if (rest.some((m) => !m)) throw new Error('hand joints missing');
  const g = mesh.geometry, A = g.attributes, nv = A.position.count;
  const pos = new Float32Array(nv * 3), nrm = new Float32Array(nv * 3), si = new Uint16Array(nv * 4), sw = new Float32Array(nv * 4);
  for (let i = 0; i < nv; i++) {
    pos[i * 3] = A.position.getX(i); pos[i * 3 + 1] = A.position.getY(i); pos[i * 3 + 2] = A.position.getZ(i);
    nrm[i * 3] = A.normal.getX(i); nrm[i * 3 + 1] = A.normal.getY(i); nrm[i * 3 + 2] = A.normal.getZ(i);
    let sum = 0;
    for (let k = 0; k < 4; k++) { const w = A.skinWeight.getComponent(i, k); sw[i * 4 + k] = w; sum += w; si[i * 4 + k] = Math.max(0, map[A.skinIndex.getComponent(i, k)] ?? 0); }
    if (sum > 0) for (let k = 0; k < 4; k++) sw[i * 4 + k] /= sum; else sw[i * 4] = 1;
  }
  const idx = g.index ? Uint32Array.from(g.index.array) : Uint32Array.from({ length: nv }, (_, i) => i);
  g.dispose();
  return { rest, geo: { pos, nrm, si, sw, idx } };
}

let _hands = null;
/**
 * Load both hands once (shared by Arms and Avatars). Always resolves to { left: HandData, right: HandData }:
 * a side whose GLB is missing / broken / slower than timeoutMs falls back to the procedural hand.
 */
export function loadHands(timeoutMs = 8000) {
  if (_hands) return _hands;
  const one = async (side) => {
    try {
      const url = new URL(`models/hand-${side}.glb`, document.baseURI).href;
      const gltf = await Promise.race([
        new GLTFLoader().loadAsync(url),
        new Promise((_, rej) => setTimeout(() => rej(new Error('timeout')), timeoutMs)),
      ]);
      const { rest, geo } = extractGLB(gltf);
      return makeHandData(side, rest, geo);
    } catch (e) {
      console.warn(`[char] hand-${side}.glb unavailable (${e && e.message ? e.message : e}); using the procedural hand`);
      return makeHandData(side, restFromTable(side), null);
    }
  };
  _hands = Promise.all([one('left'), one('right')]).then(([left, right]) => ({ left, right }));
  return _hands;
}
/** Procedural hands only (tests / no network). */
export function fallbackHands() { return { left: makeHandData('left', restFromTable('left'), null), right: makeHandData('right', restFromTable('right'), null) }; }
