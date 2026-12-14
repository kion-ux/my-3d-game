// game.arms — realistic first-person arms of the local player (XR and flat mode).
//
// The arm MODEL comes from a provider (arms.setModelProvider), the DRIVER below is rig independent: it places the
// wrist from the controller pose, solves a two-bone IK chain from an estimated shoulder (neck pivot under the head,
// chest yaw = smoothed blend of head yaw and the direction of the hands, smoothed elbow pole, soft reach limit),
// spreads the forearm twist over twist bones and drives the fingers from pose tables of per-joint curl / spread
// ANGLES (HandModel.js POSES: thumb [opposition, adduction, mcp, ip] + 4 fingers x [mcp, pip, dip, spread]).
// Every driven bone is re-parented flat under the arm root and posed in world space as
// (canonical limb frame) x (rest offset of that bone), so any skeleton / bone naming / rest pose works.
//
// Built-in provider (BuiltinArmProvider): the rigged generic WebXR hand (public/models/hand-*.glb, MIT) merged with
// a procedurally lofted mage sleeve (glove, bracer, linen + robe sleeve) into ONE skinned mesh per arm.
//
// Hand placement relative to arms.attachPoint(side) (XR: the controller's grip space; flat: derived from the aim):
//   open hand (default, casting, pointing ...): fingers along the controller's pointing ray, back of the hand
//     up / outward, thumbs inward (the palm centre sits on the grip origin);
//   'grip' pose hint (a held model with a handle): the hand rolls onto the handle: handle along local -Z through
//     the fist toward the thumb, back of the right hand +X / left hand -X (WebXR grip-space convention).
//   grip pitch (arms.setGripPitch, with a live 'grip' hint): the closed hand turns about the attach X axis around the
//     attach origin (the fist centre), following a held model that is tilted the same way inside the attach frame
//     (flat mode def.desktopPitch); the attach point itself is not tilted. Past -0.3 rad (handle tipped forward) the
//     fist also rolls about the handle axis (attach Z, mirrored per hand), so the wrist moves outward instead of
//     straight above the fist where the sleeve would hide the hand from the eye; the handle stays in the fist.
//
// Public API (CONTRACTS section 14):
//   arms.active, arms.visible, arms.setPose(side, name, weight) (call every frame while it applies),
//   arms.attachPoint(side) -> Object3D, arms.sever(side, planeWorld) -> bool, arms.restore(side), arms.update(dt)
// Additions: arms.setModelProvider(provider) -> Promise<bool>, arms.severed {left, right}, arms.gripWorld(side, p, q),
//   arms.setGripPitch(side, rad) (call every frame while it applies, like setPose),
//   arms.focusLocal(side, out), arms.setAccent(side, color), arms.source, arms.providerId, arms.stats(),
//   arms.bake(side) -> BakedMesh | null (needs the optional ArmModel.bake(), see src/char/avatar/armProvider.js).
//
// ---- ArmModelProvider -------------------------------------------------------------------------------------
// provider = { id: string, load(ctx) -> Promise<{ left: ArmModel, right: ArmModel }> }      ctx = { game }
// ArmModel = {
//   root: Object3D            holds the bones (any hierarchy) and the skinned mesh(es), in its REST pose; every vector /
//                             matrix below is expressed in this object's local space
//   meshes?: SkinnedMesh[]    default: every SkinnedMesh under root. Use one material INSTANCE per side (the sever
//                             plane is a per-material uniform); any three.js material works (patched on registration)
//   scale?: number            model units -> metres (applied to root.scale)
//   bones: { wrist: Bone,  forearm?: Bone, upperArm?: Bone (both or none: without them only the hand is driven),
//            twist?: [{ bone, weight (0..1 share of the wrist twist) }], shoulder?: Bone (clavicle), cuff?: Bone }
//   fingers: { thumb: [cmc, mcp, ip], index: [mcp, pip, dip], middle: [...], ring: [...], pinky: [...] }  (Bones)
//   rest: { dorsal: Vector3 (out of the back of the hand), toElbow?: Vector3 (wrist -> elbow; default from bones) }
//   grip: Matrix4             attach frame of the CLOSED hand = palm attach offset: origin in the middle of the curled
//                             fingers, -Z along a held handle toward the thumb, +X out of the back of the RIGHT hand
//                             (-X for the left hand), +Y toward the wrist
//   axes?: { thumbOpposition, thumbAdduction (local axes of thumb[0]), thumbCurl (Vector3 | [mcp, ip]),
//            curl (Vector3 | [finger][joint]; positive angle = toward the palm), spread (Vector3 | [finger]),
//            spreadGain: [index, middle, ring, pinky] }   bone-LOCAL unit axes; derived from the rest pose if omitted
//   poseBase?: Float32Array(20)   finger angles already present in the bind pose, subtracted from every pose
//                             (default POSES.relax: the pose tables describe a relaxed hand as 'relax')
//   open?: { pitch, roll, offset: Vector3 }   open-hand placement (rad; defaults 0.785, 0.6, none)
//   capRadius?(part: 'upperArm' | 'forearm' | 'hand', t: 0..1 along that bone) -> metres (stump cap)
//   setSkinTone?(index 0..5), setAccent?(color), dispose?(), source?: string
// }
import * as THREE from 'three';
import { loadHands, HandRig, POSES, mixPose, controllerPose } from './HandModel.js';
import { MeshBuilder, ell, rgb } from './MeshBuilder.js';
import { makeCharMaterial, MAT, skinTone, charTime } from './charMaterials.js';
import { solveTwoBone, frameZY, signedAngle } from './ik.js';
import { stumpMaterial } from './avatar/materials.js';
import { FLAT_GRIP } from './gripSpace.js';
import { levelOf } from '../gore/levels.js';

const LF = 0.26, LU = 0.30;                    // forearm / upper arm length (m) at scale 1
const UPPER = 0, FORE = 1, TWA = 2, TWB = 3, CUFF = 4, HAND0 = 5;
const Z_TWA = 0.13, Z_TWB = 0.06, Z_CUFF = 0.115;
export const ARM_PALETTE = { robe: 0x24335a, over: 0x3a5486, inner: 0xd6cbb2, leather: 0x4a3122, strap: 0x35231a, metal: 0xb38a3c, accent: 0xffb060 };

// Quest Touch grip space relative to the target ray (FLAT_GRIP, ./gripSpace.js): used in flat mode to derive a
// natural grip from the aim pose. Extra pitch makes the wrist comfortable for hands held low.
const FLAT_PITCH = new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(1, 0, 0), 0.3);

const smooth = (t) => { t = t < 0 ? 0 : t > 1 ? 1 : t; return t * t * (3 - 2 * t); };
const lerp = (a, b, t) => a + (b - a) * t;
/** Piecewise-linear lookup in [[z, a, b], ...]. */
function keys(tab, z) {
  if (z <= tab[0][0]) return tab[0];
  for (let i = 1; i < tab.length; i++) if (z <= tab[i][0]) { const t = (z - tab[i - 1][0]) / (tab[i][0] - tab[i - 1][0]); return [z, lerp(tab[i - 1][1], tab[i][1], t), lerp(tab[i - 1][2], tab[i][2], t)]; }
  return tab[tab.length - 1];
}

/** Arm + hand geometry in hand space H (see HandModel.js); z below = distance from the wrist along the forearm. */
function buildArmGeometry(hd, pal) {
  const B = new MeshBuilder();
  const P0 = hd.Pj[0], Q0 = hd.Qj[0], wr = hd.wristRing;
  const ax = (x, y, z) => new THREE.Vector3(x, y, z).applyQuaternion(Q0);
  const Xw = ax(1, 0, 0), Yw = ax(0, 1, 0), Zw = ax(0, 0, 1);
  const U = Xw.toArray(), V = Yw.toArray();
  const at = (z, cx = 0, cy = 0) => P0.clone().addScaledVector(Xw, cx).addScaledVector(Yw, cy).addScaledVector(Zw, z).toArray();
  // anatomical forearm / upper-arm radii [z, lateral, dorsal-palmar]; the wrist matches the hand mesh
  const R = [[0, wr.rx, wr.ry], [0.05, 0.031, 0.0255], [0.13, 0.040, 0.036], [0.2, 0.045, 0.042], [0.26, 0.043, 0.042], [0.4, 0.047, 0.049], [0.56, 0.052, 0.055]];
  const off = (z) => { const k = 1 - smooth(z / 0.09); return [wr.cx * k, wr.cy * k]; };
  const tightW = (z) => {
    if (z <= 0) return [HAND0, 1];
    if (z < Z_TWB) return [HAND0, 1 - z / Z_TWB, TWB, z / Z_TWB];
    if (z < Z_TWA) { const t = (z - Z_TWB) / (Z_TWA - Z_TWB); return [TWB, 1 - t, TWA, t]; }
    if (z < 0.21) { const t = (z - Z_TWA) / (0.21 - Z_TWA); return [TWA, 1 - t, FORE, t]; }
    const t = smooth((z - 0.215) / 0.09); return [FORE, 1 - t, UPPER, t];
  };
  const looseW = (z) => { const e = smooth((z - 0.215) / 0.09), c = 1 - smooth((z - Z_CUFF) / 0.085); return [FORE, (1 - e) * (1 - c), UPPER, e, CUFF, c]; };
  /** ring of a tight layer: forearm radii + grow */
  const tight = (z, grow, color, w = tightW(z)) => { const r = keys(R, z), o = off(z); return { c: at(z, o[0], o[1]), u: U, v: V, f: ell(r[1] + grow, r[2] + grow, 2.3), color, w, vv: z }; };
  const skin = [1, 1, 1], leather = rgb(pal.leather), strap = rgb(pal.strap), metal = rgb(pal.metal), inner = rgb(pal.inner), robe = rgb(pal.robe), over = rgb(pal.over);

  // forearm skin under the wrap (closes the open end of the hand mesh)
  B.loft([tight(Math.max(0.004, wr.len - 0.008), -0.0006, skin), tight(0.03, 0, skin), tight(0.07, 0, skin)], { n: 16, mat: MAT.SKIN });
  // leather wrist wrap: overlapping straps
  B.loft([-0.006, -0.003, 0.004, 0.0095, 0.0105, 0.017, 0.0225, 0.0235, 0.03, 0.0345].map((z, i) =>
    tight(z, [0.0012, 0.0034, 0.0034, 0.0026, 0.0038, 0.0038, 0.003, 0.0042, 0.0042, 0.0018][i], i % 3 === 0 ? strap : leather)), { n: 18, mat: MAT.LEATHER });
  // bracer: leather body, brass rims, studded straps, engraved dorsal plate with an accent gem
  B.loft([0.039, 0.06, 0.085, 0.11, 0.135, 0.162].map((z) => tight(z, 0.0046, leather)), { n: 20, mat: MAT.LEATHER });
  for (const z0 of [0.0355, 0.1565]) B.loft([[0, 0.0036], [0.0018, 0.0076], [0.0062, 0.0076], [0.008, 0.0036]].map(([dz, g]) => tight(z0 + dz, g, metal)), { n: 20, mat: MAT.METAL });
  for (const z0 of [0.052, 0.134]) B.loft([[0, 0.0048], [0.0012, 0.0064], [0.0138, 0.0064], [0.015, 0.0048]].map(([dz, g]) => tight(z0 + dz, g, strap)), { n: 20, mat: MAT.STUD, band: true });
  const plate = [[0.071, 0.1], [0.076, 0.62], [0.1, 0.9], [0.124, 0.62], [0.129, 0.1]].map(([z, k]) => {
    const r = keys(R, z), o = off(z), e = ell(r[1] + 0.0072, r[2] + 0.0072, 2.3);
    return { c: at(z, o[0], o[1]), u: U, v: V, f: (t) => e(Math.PI / 2 + (t - Math.PI / 2) * k), color: metal, w: tightW(z), vv: z };
  });
  B.loft(plate, { n: 8, mat: MAT.METAL, a0: Math.PI / 2 - 0.9, a1: Math.PI / 2 + 0.9 });
  const gz = 0.1, gr = keys(R, gz), gemC = (h) => P0.clone().addScaledVector(Zw, gz).addScaledVector(Yw, gr[2] + h).toArray();
  B.loft([[0.006, 0.0095], [0.0105, 0.0062], [0.0128, 0.002]].map(([h, r]) => ({ c: gemC(h), u: U, v: Zw.toArray(), f: ell(r * 0.8, r * 1.25), color: [1, 1, 1], w: tightW(gz), vv: 0 })), { n: 6, mat: MAT.GLOW, capEnd: true });
  // fitted linen inner sleeve (seen inside the loose cuff)
  B.loft([0.15, 0.19, 0.24, 0.3].map((z) => tight(z, 0.0034, inner)), { n: 16, mat: MAT.CLOTH });
  // loose robe sleeve with soft folds; the cuff hangs from the lagging cuff bone
  const SL = [[0.11, 0.074, 0.08], [0.15, 0.071, 0.076], [0.19, 0.067, 0.07], [0.26, 0.064, 0.066], [0.34, 0.066, 0.068], [0.42, 0.07, 0.071], [0.5, 0.073, 0.074], [0.556, 0.073, 0.074]];
  const fold = (z, amp) => (t) => 1 + amp * (Math.sin(5 * t + z * 31) * 0.6 + Math.sin(3 * t - z * 17 + 1.3) * 0.4);
  const loose = (z, grow, color, amp = 0.035, w = looseW(z)) => {
    const r = keys(SL, z), e = ell(r[1] + grow, r[2] + grow), fd = fold(z, amp + 0.03 * Math.exp(-(((z - 0.26) / 0.05) ** 2)));
    return { c: at(z), u: U, v: V, f: (t) => { const q = e(t), k = fd(t); return [q[0] * k, q[1] * k]; }, color: (t) => { const k = 0.86 + 2.4 * (fd(t) - 1); return [color[0] * k, color[1] * k, color[2] * k]; }, w, vv: z };
  };
  B.loft([loose(0.1125, -0.0062, robe), loose(0.108, -0.003, robe), loose(0.11, 0, robe)], { n: 22, mat: MAT.CLOTH });      // rolled hem
  B.loft([loose(0.11, 0.0006, over), loose(0.148, 0.0006, over)], { n: 22, mat: MAT.TRIM, band: true });                   // embroidered cuff band
  B.loft([0.148, 0.17, 0.195, 0.225, 0.26, 0.295, 0.34, 0.42, 0.5, 0.556].map((z) => loose(z, 0, robe)), { n: 22, mat: MAT.CLOTH });
  B.loft([[0.556, 0], [0.578, -0.012], [0.594, -0.034]].map(([z, g]) => loose(z, g, robe, 0.01)), { n: 22, mat: MAT.CLOTH, capEnd: true });
  // short over-sleeve (second robe layer) with its own trim
  B.loft([loose(0.318, 0.0125, over, 0.03), loose(0.345, 0.0125, over, 0.03)], { n: 22, mat: MAT.TRIM, band: true });
  B.loft([0.345, 0.4, 0.47, 0.54, 0.572].map((z) => loose(z, z > 0.56 ? 0.004 : 0.0125, over, 0.03)), { n: 22, mat: MAT.CLOTH });
  // the hand itself
  B.append(hd, new THREE.Matrix4(), HAND0, MAT.SKIN);
  return B.build();
}

const _m = new THREE.Matrix4(), _m2 = new THREE.Matrix4(), _one = new THREE.Vector3(1, 1, 1), _s = new THREE.Vector3();
const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _v3 = new THREE.Vector3(), _d = new THREE.Vector3(), _p = new THREE.Vector3(), _n = new THREE.Vector3();
const _f = new THREE.Vector3(), _E = new THREE.Vector3(), _end = new THREE.Vector3(), _S = new THREE.Vector3(), _W = new THREE.Vector3();
const _q = new THREE.Quaternion(), _qe = new THREE.Quaternion(), _qw = new THREE.Quaternion(), _gq = new THREE.Quaternion(), _qa = new THREE.Quaternion();
const _right = new THREE.Vector3(), _fwd = new THREE.Vector3(), _neck = new THREE.Vector3(), _pole = new THREE.Vector3(), _pa = new THREE.Vector3();
const _info = { reach: 0, clamped: false, excess: 0 };
const _pose = new Float32Array(20), ZERO20 = new Float32Array(20);
const _plane = new THREE.Plane(), YAXIS = new THREE.Vector3(0, 1, 0), XAXIS = new THREE.Vector3(1, 0, 0), ZAXIS = new THREE.Vector3(0, 0, 1), _qp = new THREE.Quaternion();
const PITCH_ROLL0 = 0.3, PITCH_ROLL = 1.3;     // grip pitch below -PITCH_ROLL0 rolls the fist about the handle by PITCH_ROLL x the excess
const wrapPI = (a) => { a = (a + Math.PI) % (Math.PI * 2); if (a < 0) a += Math.PI * 2; return a - Math.PI; };
const wpos = (b) => new THREE.Vector3().setFromMatrixPosition(b.matrixWorld);
const wquat = (b) => b.getWorldQuaternion(new THREE.Quaternion());
const FINGER_NAMES = ['index', 'middle', 'ring', 'pinky'];
const OPEN_PITCH = 0.785, OPEN_ROLL = 0.6;

// ------------------------------------------------------------------------------------------ built-in provider
function builtinModel(side, hd) {
  const rig = new HandRig(hd);                                   // bone factory (the fingers are driven by FingerRig)
  const root = new THREE.Group(); root.name = `arm-model-${side}`;
  const P0 = hd.Pj[0], Q0 = hd.Qj[0], Zw = new THREE.Vector3(0, 0, 1).applyQuaternion(Q0);
  const mk = (z, name) => { const b = new THREE.Bone(); b.name = `${side}-${name}`; b.position.copy(P0).addScaledVector(Zw, z); b.quaternion.copy(Q0); root.add(b); return b; };
  const upper = mk(LF + LU, 'upper'), fore = mk(LF, 'fore'), twA = mk(Z_TWA, 'twistA'), twB = mk(Z_TWB, 'twistB'), cuff = mk(Z_CUFF, 'cuff');
  root.add(rig.wrist);
  root.updateMatrixWorld(true);
  // NOTE: the skeleton is bound while the fingers are in the 'relax' pose (the pose tables were tuned against this
  // bind), therefore poseBase is zero for this model.
  const skeleton = new THREE.Skeleton([upper, fore, twA, twB, cuff, ...rig.bones]);
  const material = makeCharMaterial({ glove: ARM_PALETTE.leather, trim: ARM_PALETTE.metal, accent: ARM_PALETTE.accent });
  const mesh = new THREE.SkinnedMesh(buildArmGeometry(hd, ARM_PALETTE), material);
  mesh.name = `arm-mesh-${side}`;
  mesh.bind(skeleton, new THREE.Matrix4());
  root.add(mesh);
  const b = rig.bones;
  b.forEach((bone, i) => bone.quaternion.copy(rig.restQ[i]));    // back to the rest pose for the driver
  const NX = new THREE.Vector3(-1, 0, 0);
  return {
    root, meshes: [mesh], scale: 1, source: hd.source,
    bones: { wrist: b[0], forearm: fore, upperArm: upper, twist: [{ bone: twA, weight: 0.4 }, { bone: twB, weight: 0.75 }], cuff },
    fingers: { thumb: [b[1], b[2], b[3]], index: [b[6], b[7], b[8]], middle: [b[11], b[12], b[13]], ring: [b[16], b[17], b[18]], pinky: [b[21], b[22], b[23]] },
    axes: { thumbOpposition: hd.axes.thumbOpp, thumbAdduction: hd.axes.thumbAdd, thumbCurl: NX, curl: NX, spread: new THREE.Vector3(0, 1, 0), spreadGain: hd.axes.spread },
    rest: { dorsal: new THREE.Vector3(0, 1, 0).applyQuaternion(Q0), toElbow: Zw.clone() },
    grip: hd.grip.clone(), poseBase: ZERO20,
    capRadius: (part, t) => (part === 'upperArm' ? 0.079 : part === 'forearm' ? ((1 - t) * LF > 0.11 ? 0.078 : 0.052) : 0.04),
    setSkinTone: (i) => material.userData.u.uSkin.value.copy(skinTone(i)),
    setAccent: (c) => material.userData.u.uAccent.value.set(c),
    dispose: () => { mesh.geometry.dispose(); material.dispose(); },
  };
}
/** Default model: generic rigged WebXR hand + procedural mage sleeve (1 draw call per arm). */
export const BuiltinArmProvider = {
  id: 'generic-hand-sleeve',
  async load() { const hands = await loadHands(); return { left: builtinModel('left', hands.left), right: builtinModel('right', hands.right) }; },
};

// ------------------------------------------------------------------------------------------ fingers
/** Bone-local finger axes from the rest pose (used when a provider gives none). model.root must be at rest. */
export function deriveFingerAxes(model, D) {
  const f = model.fingers;
  const local = (b, axisWorld) => axisWorld.clone().applyQuaternion(wquat(b).invert()).normalize();
  const dirs = (chain) => { const out = []; chain.forEach((b, i) => { const nx = chain[i + 1] || b.children.find((c) => c.isBone); out.push(nx ? wpos(nx).sub(wpos(b)).normalize() : out[i - 1].clone()); }); return out; };
  const curl = [], spread = [];
  for (const n of FINGER_NAMES) { const d = dirs(f[n]); curl.push(f[n].map((b, j) => local(b, new THREE.Vector3().crossVectors(D, d[j])))); spread.push(local(f[n][0], D)); }
  const dI = dirs(f.index)[0], T = wpos(f.index[0]).sub(wpos(f.pinky[0])).normalize();
  const s = Math.sign(new THREE.Vector3().crossVectors(D, dI).dot(T)) || 1;
  const dT = dirs(f.thumb), perp = (v, d) => v.addScaledVector(d, -v.dot(d)).normalize();
  const palm = wpos(f.ring[0]).addScaledVector(D, -0.3 * wpos(f.ring[0]).distanceTo(wpos(f.index[0])));
  const thumbCurl = [1, 2].map((j) => f.thumb[j] ? local(f.thumb[j], new THREE.Vector3().crossVectors(dT[j], perp(palm.clone().sub(wpos(f.thumb[j])), dT[j]))) : new THREE.Vector3(1, 0, 0));
  return {
    thumbOpposition: local(f.thumb[0], new THREE.Vector3().crossVectors(dT[0], perp(D.clone().negate(), dT[0]))),
    thumbAdduction: local(f.thumb[0], new THREE.Vector3().crossVectors(dT[0], perp(wpos(f.index[0]).sub(wpos(f.thumb[0])), dT[0]))),
    thumbCurl, curl, spread, spreadGain: [1, 0.3, -0.4, -1].map((x) => x * s),
  };
}
const pick = (v, k, j) => { let a = Array.isArray(v) ? v[Math.min(k, v.length - 1)] : v; if (Array.isArray(a)) a = a[Math.min(j, a.length - 1)]; return a.clone().normalize(); };

/** Drives any finger skeleton from the 20-angle pose tables (per-joint curl / spread values, no rig-specific data). */
class FingerRig {
  constructor(model, D) {
    const f = model.fingers, ax = model.axes || deriveFingerAxes(model, D);
    this.thumb = f.thumb.slice(0, 3); this.chains = FINGER_NAMES.map((n) => f[n].slice(0, 3));
    this.restT = this.thumb.map((b) => b.quaternion.clone()); this.rest = this.chains.map((c) => c.map((b) => b.quaternion.clone()));
    this.opp = ax.thumbOpposition.clone().normalize(); this.add = ax.thumbAdduction.clone().normalize();
    this.curlT = [pick(ax.thumbCurl, 0, 0), pick(ax.thumbCurl, 1, 0)];
    this.curl = this.chains.map((c, k) => c.map((b, j) => pick(ax.curl, k, j)));
    this.spread = this.chains.map((c, k) => pick(ax.spread, k, 0));
    this.gain = ax.spreadGain || [1, 0.3, -0.4, -1];
    this.base = model.poseBase || POSES.relax;
    this.cur = new Float32Array(POSES.relax);
    this.apply();
  }
  update(target, dt, rate = 16) {
    const k = 1 - Math.exp(-rate * dt), c = this.cur;
    for (let i = 0; i < 20; i++) c[i] += (target[i] - c[i]) * k;
    this.apply();
  }
  apply() {
    const c = this.cur, b = this.base, t = this.thumb;
    t[0].quaternion.copy(this.restT[0]).multiply(_q.setFromAxisAngle(this.opp, c[0] - b[0])).multiply(_q.setFromAxisAngle(this.add, c[1] - b[1]));
    if (t[1]) t[1].quaternion.copy(this.restT[1]).multiply(_q.setFromAxisAngle(this.curlT[0], c[2] - b[2]));
    if (t[2]) t[2].quaternion.copy(this.restT[2]).multiply(_q.setFromAxisAngle(this.curlT[1], c[3] - b[3]));
    for (let k = 0; k < 4; k++) {
      const o = 4 + k * 4, ch = this.chains[k], r = this.rest[k], cu = this.curl[k];
      ch[0].quaternion.copy(r[0]).multiply(_q.setFromAxisAngle(this.spread[k], this.gain[k] * (c[o + 3] - b[o + 3]))).multiply(_q.setFromAxisAngle(cu[0], c[o] - b[o]));
      if (ch[1]) ch[1].quaternion.copy(r[1]).multiply(_q.setFromAxisAngle(cu[1], c[o + 1] - b[o + 1]));
      if (ch[2]) ch[2].quaternion.copy(r[2]).multiply(_q.setFromAxisAngle(cu[2], c[o + 2] - b[o + 2]));
    }
  }
}

// ------------------------------------------------------------------------------------------ severing
/** Add a rest-space cut plane (uniform uSever: discard where dot(restPos, n) + w > 0) to any three.js material. */
function patchSever(material) {
  if (material.userData.uSever) return material.userData.uSever;
  const u = { value: new THREE.Vector4(0, 0, 0, -1) };
  material.userData.uSever = u;
  const prev = material.onBeforeCompile, prevKey = material.customProgramCacheKey;
  material.onBeforeCompile = function (shader, renderer) {
    if (prev) prev.call(this, shader, renderer);
    shader.uniforms.uSever = u;
    shader.vertexShader = shader.vertexShader.replace('void main() {', 'varying vec3 vSevRest;\nvoid main() {\n  vSevRest = position;');
    shader.fragmentShader = shader.fragmentShader.replace('void main() {', 'uniform vec4 uSever;\nvarying vec3 vSevRest;\nvoid main() {\n  if (dot(vSevRest, uSever.xyz) + uSever.w > 0.0) discard;');
  };
  material.customProgramCacheKey = function () { return (prevKey ? prevKey.call(this) : '') + '|sever'; };
  material.needsUpdate = true;
  return u;
}
// Stump cap: the same layered cross-section as the third-person stumps (src/char/avatar/bake.js buildStump: marrow,
// cortical bone, muscle with fascia, fat, dermis, skin; same colours, capW fibre weight and 1 uv = 1.7 cm noise space)
// on a unit disc in the XY plane facing +Z (Arm.sever scales it to the limb radius), drawn with the shared
// stumpMaterial (seared: the charred 'magic' variant). Built once, shared by both arms; 1 draw call.
const CAP_BINS = 32, CAP_BONE = 0.27, CAP_UV = 0.045 * 60;   // bone radius (fraction), noise scale of a ~4.5 cm limb
const C_MARROW = [0.3, 0.075, 0.045], C_BONE = [0.6, 0.52, 0.4], C_MUSCLE_IN = [0.3, 0.032, 0.026], C_MUSCLE = [0.36, 0.05, 0.038];
const C_MUSCLE_OUT = [0.25, 0.028, 0.024], C_FAT = [0.58, 0.42, 0.2], C_DERMIS = [0.5, 0.2, 0.14], C_SKIN = [0.46, 0.27, 0.19];
// [radius fraction, colour, fibre weight]; equal radii = a hard colour edge (no strip between)
const CAP_RINGS = [[CAP_BONE * 0.55, C_MARROW, 0], [CAP_BONE * 0.55, C_BONE, 0], [CAP_BONE, C_BONE, 0], [CAP_BONE, C_MUSCLE_IN, 1],
  [0.62, C_MUSCLE, 1], [0.86, C_MUSCLE_OUT, 1], [0.86, C_FAT, 0.25], [0.93, C_FAT, 0.25], [0.93, C_DERMIS, 0], [1, C_SKIN, 0]];
let _capGeo = null;
function capGeometry() {
  if (_capGeo) return _capGeo;
  const R = CAP_BINS, nr = CAP_RINGS.length, nv = 1 + R * nr;
  const vp = new Float32Array(nv * 3), vn = new Float32Array(nv * 3), vc = new Float32Array(nv * 3), vu = new Float32Array(nv * 2), vw = new Float32Array(nv);
  const put = (i, x, y, col, fib) => {
    vp[i * 3] = x; vp[i * 3 + 1] = y; vn[i * 3 + 2] = 1;
    vc[i * 3] = col[0]; vc[i * 3 + 1] = col[1]; vc[i * 3 + 2] = col[2];
    vu[i * 2] = x * CAP_UV; vu[i * 2 + 1] = y * CAP_UV; vw[i] = fib;
  };
  put(0, 0, 0, C_MARROW, 0);
  for (let r = 0; r < R; r++) {
    const a = ((r + 0.5) / R) * Math.PI * 2, ca = Math.cos(a), sa = Math.sin(a);
    for (let q = 0; q < nr; q++) { const [f, col, fib] = CAP_RINGS[q]; put(1 + r * nr + q, ca * f, sa * f, col, fib); }
  }
  const tri = [];
  for (let r = 0; r < R; r++) {
    const A = 1 + r * nr, B = 1 + ((r + 1) % R) * nr;
    tri.push(0, A, B);
    for (let q = 0; q < nr - 1; q++) {
      if (CAP_RINGS[q][0] === CAP_RINGS[q + 1][0]) continue;
      tri.push(A + q, B + q + 1, B + q, A + q, A + q + 1, B + q + 1);     // counter-clockwise seen from +Z
    }
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.BufferAttribute(vp, 3));
  g.setAttribute('normal', new THREE.BufferAttribute(vn, 3));
  g.setAttribute('color', new THREE.BufferAttribute(vc, 3));
  g.setAttribute('uv', new THREE.BufferAttribute(vu, 2));
  g.setAttribute('capW', new THREE.BufferAttribute(vw, 1));
  g.setIndex(tri);
  g.computeBoundingSphere();
  return (_capGeo = g);
}
function makeCap(seared) {
  const m = new THREE.Mesh(capGeometry(), stumpMaterial(!!seared));
  m.name = 'arm-stump-cap'; m.frustumCulled = false;
  return m;
}

// ------------------------------------------------------------------------------------------ one arm
class Arm {
  constructor(side, model, scene) {
    this.side = side; this.sgn = side === 'left' ? -1 : 1; this.model = model; this.scene = scene;
    this.root = new THREE.Group(); this.root.name = `arm-${side}`;
    if (model.scale && model.scale !== 1) model.root.scale.multiplyScalar(model.scale);
    this.root.add(model.root); scene.add(this.root);
    this.root.updateMatrixWorld(true);
    this.meshes = model.meshes ? model.meshes.slice() : [];
    if (!this.meshes.length) model.root.traverse((o) => { if (o.isSkinnedMesh) this.meshes.push(o); });
    this.materials = [];
    for (const m of this.meshes) { m.frustumCulled = false; for (const mat of Array.isArray(m.material) ? m.material : [m.material]) if (!this.materials.includes(mat)) { this.materials.push(mat); patchSever(mat); } }
    const B = model.bones, mw = model.root.matrixWorld;
    const D = model.rest.dorsal.clone().transformDirection(mw);
    this.hasArm = !!(B.forearm && B.upperArm);
    const Pw = wpos(B.wrist), Pe = this.hasArm ? wpos(B.forearm) : null, Ps = this.hasArm ? wpos(B.upperArm) : null;
    const toElbow = model.rest.toElbow ? model.rest.toElbow.clone().transformDirection(mw) : this.hasArm ? Pe.clone().sub(Pw).normalize() : Pw.clone().sub(wpos(model.fingers.middle[0])).normalize();
    this.lenF = this.hasArm ? Pe.distanceTo(Pw) : LF; this.lenU = this.hasArm ? Ps.distanceTo(Pe) : LU;
    this.fingers = new FingerRig(model, D);
    // rest offsets: bone world orientation = canonical frame (X lateral, Y dorsal, Z toward the parent joint) x offset
    this.wristP = Pw; this.wristQ = frameZY(toElbow, D, new THREE.Quaternion());
    this.offW = this.wristQ.clone().invert().multiply(wquat(B.wrist));
    this.twists = [];
    if (this.hasArm) {
      const fd = Pe.clone().sub(Pw).normalize();
      const cf = frameZY(fd, D, new THREE.Quaternion()).invert(), cu = frameZY(Ps.clone().sub(Pe), D, new THREE.Quaternion()).invert();
      this.offF = cf.clone().multiply(wquat(B.forearm)); this.offU = cu.clone().multiply(wquat(B.upperArm));
      for (const t of B.twist || []) this.twists.push({ bone: t.bone, weight: t.weight ?? 0.5, off: cf.clone().multiply(wquat(t.bone)), dist: wpos(t.bone).sub(Pw).dot(fd) });
      if (B.cuff) this.cuff = { bone: B.cuff, off: cf.clone().multiply(wquat(B.cuff)), dist: wpos(B.cuff).sub(Pw).dot(fd) };
      if (B.shoulder) this.shoulder = { bone: B.shoulder, q: wquat(B.shoulder), off: Ps.clone().sub(wpos(B.shoulder)) };
    }
    // attach alignments (rest space -> attach space): B = closed hand on a handle (model.grip), A = open hand
    const G = new THREE.Matrix4().multiplyMatrices(mw, model.grip), gp = new THREE.Vector3(), gq = new THREE.Quaternion();
    G.decompose(gp, gq, _s);
    this.qB = gq.clone().invert(); this.pB = gp.clone().negate().applyQuaternion(this.qB);
    const o = model.open || {}, p = o.pitch ?? OPEN_PITCH, r = o.roll ?? OPEN_ROLL;
    const F = wpos(model.fingers.middle[0]).sub(Pw).normalize();
    const e1 = D.clone().addScaledVector(F, -D.dot(F)).normalize(), e2 = F.clone().negate(), e3 = new THREE.Vector3().crossVectors(e1, e2);
    const a2 = new THREE.Vector3(0, Math.sin(p), Math.cos(p)), up = new THREE.Vector3(0, Math.cos(p), -Math.sin(p));
    const a1 = up.multiplyScalar(Math.cos(r)).add(new THREE.Vector3(this.sgn * Math.sin(r), 0, 0)), a3 = new THREE.Vector3().crossVectors(a1, a2);
    const Rm = new THREE.Matrix4().makeBasis(e1, e2, e3), Ra = new THREE.Matrix4().makeBasis(a1, a2, a3);
    this.qA = new THREE.Quaternion().setFromRotationMatrix(Ra.multiply(Rm.transpose()));
    this.pA = gp.clone().negate().applyQuaternion(this.qA); if (o.offset) this.pA.add(o.offset);
    // flatten the driven bones (their subtrees follow)
    for (const b of [B.shoulder, B.upperArm, B.forearm, ...this.twists.map((t) => t.bone), B.cuff, B.wrist]) if (b) this.root.attach(b);
    this.pole = new THREE.Vector3(0, -1, 0); this.twist = 0; this.cuffPos = new THREE.Vector3(); this.cuffVel = new THREE.Vector3();
    this.fresh = true; this.hintCur = 0; this.hintPose = POSES.relax; this.gripAlign = 0; this.gripPitch = 0;
    this.severed = false; this.cap = null;
  }
  setVisible(v) { for (const m of this.meshes) m.visible = v; if (this.cap) this.cap.visible = v && this.severed; }
  get triangles() { let n = 0; for (const m of this.meshes) n += (m.geometry.index ? m.geometry.index.count : m.geometry.attributes.position.count) / 3; return n; }

  /** Cut the arm at a world-space plane: everything on the hand's side disappears, a cap closes the stump (seared: the
   *  charred cap of a 'magic' cut). */
  sever(plane, seared = false) {
    const B = this.model.bones, n = _n.copy(plane.normal).normalize();
    const c = plane.constant !== undefined ? plane.constant : -n.dot(plane.point);
    this.root.updateMatrixWorld(true);
    const dist = (p) => n.dot(p) + c;
    const W = wpos(B.wrist), mid = this.model.fingers.middle, T = wpos(mid[mid.length - 1]);
    let bone = null, part = '', a, b;
    if (this.hasArm) {
      const S = wpos(B.upperArm), E = wpos(B.forearm);
      if (dist(S) * dist(E) < 0) { bone = B.upperArm; part = 'upperArm'; a = S; b = E; } else if (dist(E) * dist(W) < 0) { bone = B.forearm; part = 'forearm'; a = E; b = W; }
    }
    if (!bone) { if (dist(W) * dist(T) < 0) { bone = B.wrist; part = 'hand'; a = W; b = T; } else return false; }
    const da = dist(a), db = dist(b), t = da / (da - db), sign = db > 0 ? 1 : -1;
    const P = a.clone().lerp(b, t), nd = n.clone().multiplyScalar(sign);
    for (const mesh of this.meshes) {
      const sk = mesh.skeleton, i = sk.bones.indexOf(bone);
      if (i < 0) continue;
      _m.multiplyMatrices(bone.matrixWorld, sk.boneInverses[i]).multiply(mesh.bindMatrix).invert();     // world -> rest
      _plane.set(nd, c * sign).applyMatrix4(_m);
      for (const mat of Array.isArray(mesh.material) ? mesh.material : [mesh.material]) mat.userData.uSever.value.set(_plane.normal.x, _plane.normal.y, _plane.normal.z, _plane.constant);
    }
    if (!this.cap) this.cap = makeCap(seared); else this.cap.material = stumpMaterial(!!seared);
    this.seared = !!seared;
    const cap = this.cap, rad = this.model.capRadius ? this.model.capRadius(part, t) : (part === 'upperArm' ? 0.05 : part === 'forearm' ? 0.042 : 0.036);
    const cosA = Math.max(0.35, Math.abs(nd.dot(_v.subVectors(b, a).normalize())));
    // an oblique cut through a tube is an ellipse: local X of the disc runs along the slope and is stretched
    _v2.copy(_v).addScaledVector(nd, -_v.dot(nd));
    if (_v2.lengthSq() < 1e-6) { _v2.set(1, 0, 0).addScaledVector(nd, -nd.x); if (_v2.lengthSq() < 1e-6) _v2.set(0, 1, 0); }
    _v2.normalize(); _v3.crossVectors(nd, _v2);
    cap.position.copy(P); cap.quaternion.setFromRotationMatrix(_m2.makeBasis(_v2, _v3, nd)); cap.scale.set(rad / cosA, rad, rad);
    this.root.add(cap); cap.updateMatrixWorld(true); bone.attach(cap);
    cap.visible = true; this.severed = true; this.severPart = part; this.severT = t;
    return true;
  }
  restore() {
    for (const mat of this.materials) mat.userData.uSever.value.set(0, 0, 0, -1);
    if (this.cap) { this.cap.removeFromParent(); this.cap.visible = false; }
    this.severed = false; this.severPart = '';
  }
  dispose() {
    this.restore();
    // the cap geometry and the stump materials are shared (capGeometry / stumpMaterial): nothing to free
    this.scene.remove(this.root);
    if (this.model.dispose) this.model.dispose(); else for (const m of this.meshes) m.geometry.dispose();
  }
}

// ------------------------------------------------------------------------------------------ system
export class Arms {
  constructor(game) {
    this.game = game;
    this.active = false; this.visible = true; this.source = 'none'; this.providerId = 'none';
    this.provider = BuiltinArmProvider;
    this.sides = { left: null, right: null };
    this.severed = { left: false, right: false };
    this.attach = { left: new THREE.Object3D(), right: new THREE.Object3D() };
    this.attach.left.name = 'arm-attach-left'; this.attach.right.name = 'arm-attach-right';
    this.shoulders = { left: new THREE.Vector3(), right: new THREE.Vector3() };
    this.chestYaw = 0; this._chestInit = false; this.scale = 1; this._maxHead = 1.62;
    this._hints = { left: { name: null, w: 0, frame: -9, pitch: 0, pframe: -9 }, right: { name: null, w: 0, frame: -9, pitch: 0, pframe: -9 } };
    this._frame = 0; this.ms = 0; this._tone = -1; this._chain = null; this.scene = null;
  }

  init(scene) {
    this.scene = scene;
    scene.add(this.attach.left, this.attach.right);
    this._chain = (this._chain || Promise.resolve()).then(() => this._useProvider(this.provider));
    return this._chain;
  }

  /**
   * Replace the arm model (see the ArmModelProvider description at the top of this file). Resolves to true when the
   * new model is in use; on failure the current model stays (or the built-in one is loaded) and false is returned.
   */
  setModelProvider(provider) {
    if (!provider || typeof provider.load !== 'function') return Promise.resolve(false);
    this.provider = provider;
    if (!this.scene) return Promise.resolve(true);                 // init() will load it
    this._chain = (this._chain || Promise.resolve()).then(() => this._useProvider(provider));
    return this._chain;
  }
  async _useProvider(provider) {
    try {
      const models = await provider.load({ game: this.game });
      for (const side of ['left', 'right']) { const m = models && models[side]; if (!m || !m.root || !m.bones?.wrist || !m.fingers?.thumb || !m.grip || !m.rest?.dorsal) throw new Error(`arm model provider '${provider.id}': incomplete ${side} model`); }
      const next = {};
      try { next.left = new Arm('left', models.left, this.scene); next.right = new Arm('right', models.right, this.scene); } catch (e) { next.left?.dispose(); throw e; }
      // an arm cut before the new model arrived stays cut (arms.severed must keep matching player.handDisabled)
      const cut = { left: null, right: null };
      for (const side of ['left', 'right']) {
        const o = this.sides[side];
        if (this.severed[side]) cut[side] = { part: (o && o.severPart) || 'forearm', t: o && o.severT >= 0 ? o.severT : 0.5, seared: !!(o && o.seared) };
        o?.dispose(); this.sides[side] = next[side]; this.severed[side] = false; this.attach[side].visible = true;
      }
      this.source = models.right.source || provider.id || 'custom'; this.providerId = provider.id || 'custom';
      this._tone = -1;
      this.active = this.visible;
      this.update(0);
      for (const side of ['left', 'right']) if (cut[side]) this._resever(side, cut[side].part, cut[side].t, cut[side].seared);
      return true;
    } catch (e) {
      this.game.reportError?.('arms.provider', e);
      if (!this.sides.right && provider !== BuiltinArmProvider) return this._useProvider(BuiltinArmProvider);
      this.active = !!this.sides.right && this.visible;
      return false;
    }
  }

  /** Finger pose hint (call every frame while it applies). */
  setPose(side, name, weight = 1) {
    const h = this._hints[side];
    if (!h || !POSES[name]) return;
    h.name = name; h.w = weight < 0 ? 0 : weight > 1 ? 1 : weight; h.frame = this._frame;
  }
  /**
   * Tilt of the closed hand about the attach X axis (rad, around the fist centre) while a 'grip' hint is live: for a
   * held model tilted by the same angle inside the attach frame. Call every frame while it applies; eases to 0.
   */
  setGripPitch(side, rad) {
    const h = this._hints[side];
    if (!h || !Number.isFinite(rad)) return;
    h.pitch = Math.max(-Math.PI, Math.min(Math.PI, rad)); h.pframe = this._frame;
  }
  attachPoint(side) { return this.attach[side] || null; }
  /** Stump: hide everything beyond the world-space plane (THREE.Plane or { normal, constant | point }) on that arm. */
  sever(side, planeWorld) {
    const arm = this.sides[side];
    if (!arm || !planeWorld || !planeWorld.normal) return false;
    // seared (glowing) stump at gore levels 'magic' and 'off'; real flesh at 'standard' / 'max'
    if (!arm.sever(planeWorld, levelOf(this.game) === 'magic' || levelOf(this.game) === 'off')) return false;
    this.severed[side] = true; this.attach[side].visible = false;   // hand, focus and held model are gone
    return true;
  }
  /** Cut a freshly swapped-in arm model at the same body part (perpendicular to the bone) as the arm it replaced. */
  _resever(side, part, t, seared = false) {
    const arm = this.sides[side];
    this.severed[side] = true; this.attach[side].visible = false;
    if (!arm) return;
    const B = arm.model.bones, mid = arm.model.fingers.middle;
    let a = null, b = null;
    if (arm.hasArm && part === 'upperArm' && B.upperArm && B.forearm) { a = B.upperArm; b = B.forearm; } else if (arm.hasArm && part !== 'hand' && B.forearm) { a = B.forearm; b = B.wrist; }
    if (!a) { a = B.wrist; b = mid[mid.length - 1]; }
    arm.root.updateMatrixWorld(true);
    const pa = wpos(a), pb = wpos(b), n = pb.clone().sub(pa);
    if (n.lengthSq() < 1e-10) return;
    arm.sever(new THREE.Plane().setFromNormalAndCoplanarPoint(n.normalize(), pa.lerp(pb, Math.min(0.9, Math.max(0.1, t)))), seared);
  }
  restore(side) {
    const arm = this.sides[side];
    if (arm) arm.restore();
    if (this.severed[side] !== undefined) { this.severed[side] = false; this.attach[side].visible = true; }
  }
  /**
   * CPU-skinned snapshot of one arm in its current pose (BakedMesh as Avatar.bake(): world-space positions / normals,
   * uvs, indices, per-vertex body part ids, groups, materials; the WHOLE arm, ignoring any stump clipping), or null
   * when the arm model cannot be baked (ArmModel.bake is optional; the built-in generic hand has none).
   */
  bake(side) {
    const arm = this.sides[side];
    if (!arm || typeof arm.model.bake !== 'function') return null;
    arm.root.updateMatrixWorld(true);
    try { return arm.model.bake() || null; } catch (e) { this.game.reportError?.('arms.bake', e); return null; }
  }
  /** Visual grip pose of a hand in world space. */
  gripWorld(side, outPos, outQuat) {
    const a = this.attach[side];
    if (!a) return false;
    if (outPos) outPos.copy(a.position);
    if (outQuat) outQuat.copy(a.quaternion);
    return true;
  }
  /** Point above the back of the open hand (attachPoint space) where a spell focus can float. */
  focusLocal(side, out = new THREE.Vector3()) { return out.set(0, 0.07, -0.015); }
  setAccent(side, color) { const arm = this.sides[side]; if (arm?.model.setAccent) arm.model.setAccent(color); }
  stats() {
    const L = this.sides.left, R = this.sides.right;
    return { ms: this.ms, source: this.source, provider: this.providerId, drawCalls: (L ? L.meshes.length : 0) + (R ? R.meshes.length : 0), triangles: (L ? L.triangles : 0) + (R ? R.triangles : 0) };
  }

  /** Neck / chest / shoulder estimate from the head pose and the hands. */
  _chest(dt) {
    const rig = this.game.rig, L = rig.hands.left, Rh = rig.hands.right;
    if (rig.isXR && !this.game.settings?.seated) {
      const hy = (rig.head.y - rig.dolly.position.y) / (rig.worldScale || 1);   // tracking metres (morph view scale out)
      this._maxHead = Math.max(this._maxHead - dt * 0.002, Math.min(2.1, hy), 1.45);
      this.scale += (Math.min(1.15, Math.max(0.9, this._maxHead / 1.62)) - this.scale) * Math.min(1, dt * 2);
    } else this.scale = 1;
    const k = this.scale * (rig.worldScale || 1);           // morph giant / tiny (Rig.setWorldScale): the arms scale too
    _neck.set(0, -0.075 * k, 0.085 * k).applyQuaternion(rig.headQuat).add(rig.head);
    _neck.y -= 0.06 * k;
    _v.addVectors(L.pos, Rh.pos).multiplyScalar(0.5).sub(_neck);
    const len = Math.hypot(_v.x, _v.z);
    const handsYaw = Math.atan2(-_v.x, -_v.z);
    const diff = Math.max(-1, Math.min(1, wrapPI(handsYaw - rig.headYaw)));
    const target = rig.headYaw + diff * 0.5 * smooth((len - 0.15) / 0.25);
    if (!this._chestInit) { this.chestYaw = target; this._chestInit = true; } else this.chestYaw += wrapPI(target - this.chestYaw) * (1 - Math.exp(-6 * dt));
    const y = this.chestYaw;
    _right.set(Math.cos(y), 0, -Math.sin(y)); _fwd.set(-Math.sin(y), 0, -Math.cos(y));
    this.shoulders.left.copy(_neck).addScaledVector(_right, -0.185 * k).addScaledVector(_fwd, 0.01); this.shoulders.left.y -= 0.04 * k;
    this.shoulders.right.copy(_neck).addScaledVector(_right, 0.185 * k).addScaledVector(_fwd, 0.01); this.shoulders.right.y -= 0.04 * k;
  }

  update(dt) {
    const g = this.game, rig = g.rig;
    if (!rig) return;
    const t0 = performance.now();
    this._frame++;
    charTime.value = g.time?.real ?? 0;
    const alive = g.player?.alive !== false;
    const menu = !!g.ui?.isMenuOpen?.();
    const loaded = !!this.sides.right && !!this.sides.left;
    this.active = loaded && this.visible;
    if (loaded) {
      this._chest(dt);
      const tone = g.settings?.skinTone ?? 2;
      if (tone !== this._tone) { this._tone = tone; this.sides.left.model.setSkinTone?.(tone); this.sides.right.model.setSkinTone?.(tone); }
    }
    for (const side of ['left', 'right']) {
      const hand = rig.hands[side], at = this.attach[side];
      // attach pose: the controller's grip in XR, a natural grip derived from the aim ray in flat mode
      if (rig.isXR) _gq.copy(hand.quat); else _gq.copy(hand.aimQuat).multiply(FLAT_PITCH).multiply(FLAT_GRIP[side]);
      at.position.copy(hand.pos); at.quaternion.copy(_gq);
      const arm = this.sides[side];
      if (!arm) continue;
      const show = this.visible && alive && hand.connected !== false;
      arm.setVisible(show);
      if (!show) { arm.fresh = true; continue; }
      this._pose(arm, hand, menu, dt);
      if (arm.gripPitch !== 0) {                                          // the hand only: the attach point is not tilted
        _gq.multiply(_qp.setFromAxisAngle(XAXIS, arm.gripPitch));
        // a handle tipped far forward would put the wrist straight above the fist and the sleeve between the eye and
        // the hand: roll the fist about the handle (it stays in the fist channel) so the wrist moves outward
        if (arm.gripPitch < -PITCH_ROLL0) _gq.multiply(_qp.setFromAxisAngle(ZAXIS, PITCH_ROLL * arm.sgn * (arm.gripPitch + PITCH_ROLL0)));
      }
      this._solve(arm, hand.pos, _gq, dt);
    }
    this.ms = performance.now() - t0;
  }

  /** Finger pose: controller driven (trigger / grip / thumb) blended with the latest hint. */
  _pose(arm, hand, menu, dt) {
    const b = hand.buttons, h = this._hints[arm.side];
    const thumb = b.primary.pressed || b.secondary.pressed || b.stick.pressed ? 1 : (b.thumbrest.pressed ? 0.5 : 0);
    controllerPose(_pose, b.trigger.value || (b.trigger.pressed ? 1 : 0), b.grip.value || (b.grip.pressed ? 1 : 0), thumb);
    const live = this._frame - h.frame <= 2 && h.name;
    if (live) arm.hintPose = POSES[h.name];
    const k = dt > 0 ? 1 - Math.exp(-14 * dt) : 1;
    arm.hintCur += ((live ? h.w : 0) - arm.hintCur) * k;
    const kg = dt > 0 ? 1 - Math.exp(-10 * dt) : 1, gripLive = live && !menu && h.name === 'grip';
    arm.gripAlign += ((gripLive ? h.w : 0) - arm.gripAlign) * kg;
    arm.gripPitch += ((gripLive && this._frame - h.pframe <= 2 ? h.pitch : 0) - arm.gripPitch) * kg;
    if (Math.abs(arm.gripPitch) < 1e-4) arm.gripPitch = 0;
    let w = arm.hintCur, hp = arm.hintPose;
    if (menu) { hp = POSES.point; w = 1; }
    if (w > 0.002) mixPose(_pose, _pose, hp, w);
    arm.fingers.update(_pose, dt > 0 ? dt : 1, 18);
  }

  /** Place the hand on the attach pose, solve the arm and write every driven bone (world space). */
  _solve(arm, gripPos, gripQuat, dt) {
    const ws = this.game.rig?.worldScale || 1, k = this.scale * ws, sgn = arm.sgn, B = arm.model.bones;
    // morph view scale: every driven bone carries it (the finger bones are children of the wrist), so the whole arm and
    // hand grow / shrink with the view instead of a human-size arm floating toward a giant's far hand
    if (arm.ws !== ws) {
      arm.ws = ws;
      for (const b of [B.shoulder, B.upperArm, B.forearm, B.cuff, B.wrist]) if (b) b.scale.setScalar(ws);
      for (let i = 0; i < arm.twists.length; i++) arm.twists[i].bone.scale.setScalar(ws);
    }
    // rest space -> world: attach pose x (open-hand alignment blended toward the handle alignment)
    _pa.copy(arm.pA).lerp(arm.pB, arm.gripAlign); _qa.copy(arm.qA).slerp(arm.qB, arm.gripAlign);
    _q.copy(gripQuat).multiply(_qa);
    _W.copy(arm.wristP).applyQuaternion(_qa).add(_pa).multiplyScalar(ws).applyQuaternion(gripQuat).add(gripPos);
    _qw.copy(_q).multiply(arm.wristQ);                                    // canonical wrist frame (X lateral, Y dorsal, Z toward the elbow)
    B.wrist.position.copy(_W); B.wrist.quaternion.copy(_qw).multiply(arm.offW);
    if (!arm.hasArm) { arm.fresh = false; return; }
    const l1 = arm.lenU * k, l2 = arm.lenF * k;
    _S.copy(this.shoulders[arm.side]);
    // elbow pole: down / out / back, pulled toward where the hand's own axis wants the elbow
    const y = this.chestYaw;
    _right.set(Math.cos(y), 0, -Math.sin(y)); _fwd.set(-Math.sin(y), 0, -Math.cos(y));
    _pole.set(0, -1, 0).addScaledVector(_right, 0.6 * sgn).addScaledVector(_fwd, -0.35).normalize();
    _v.set(0, 0, 1).applyQuaternion(_qw).multiplyScalar(l2).add(_W);    // ideal elbow from the hand's axis
    _v2.addVectors(_S, _W).multiplyScalar(0.5);
    _v.sub(_v2).normalize();
    _pole.addScaledVector(_v, 0.85).normalize();
    if (arm.fresh || dt <= 0) arm.pole.copy(_pole); else arm.pole.lerp(_pole, 1 - Math.exp(-14 * dt)).normalize();
    solveTwoBone(_S, _W, arm.pole, l1, l2, _E, _end, _info);
    _v.subVectors(_W, _end);                                             // out of reach: the shoulder follows the hand
    _S.add(_v); _E.add(_v);
    // frames
    _d.subVectors(_W, _S).normalize();
    _p.subVectors(_E, _S); _p.addScaledVector(_d, -_p.dot(_d));
    if (_p.lengthSq() < 1e-6) { _p.copy(arm.pole).addScaledVector(_d, -arm.pole.dot(_d)); }
    _p.normalize();
    _n.crossVectors(_p, _d).normalize().multiplyScalar(sgn);             // dorsal side of the forearm at the elbow
    _f.subVectors(_E, _W).normalize();
    frameZY(_f, _n, _qe);
    // forearm twist carried by the hand, spread over the twist bones
    _v.set(0, 1, 0).applyQuaternion(_qw); _v2.set(0, 1, 0).applyQuaternion(_qe);
    if (_v3.copy(_v).addScaledVector(_f, -_v.dot(_f)).lengthSq() < 0.2) { _v.set(1, 0, 0).applyQuaternion(_qw); _v2.set(1, 0, 0).applyQuaternion(_qe); }
    let tw = signedAngle(_v2, _v, _f);
    if (!arm.fresh) tw = arm.twist + wrapPI(tw - arm.twist);
    arm.twist = Math.max(-3.4, Math.min(3.4, tw));
    B.forearm.position.copy(_E); B.forearm.quaternion.copy(_qe).multiply(arm.offF);
    for (let i = 0; i < arm.twists.length; i++) {
      const t = arm.twists[i];
      t.bone.position.copy(_W).addScaledVector(_f, t.dist * k); t.bone.quaternion.setFromAxisAngle(_f, arm.twist * t.weight).multiply(_qe).multiply(t.off);
    }
    _v.subVectors(_S, _E).normalize();
    B.upperArm.position.copy(_S); frameZY(_v, _n, B.upperArm.quaternion).multiply(arm.offU);
    if (arm.shoulder) {                                                   // clavicle: follows the chest yaw and the shoulder point
      _q.setFromAxisAngle(YAXIS, this.chestYaw);
      arm.shoulder.bone.position.copy(_S).sub(_v2.copy(arm.shoulder.off).multiplyScalar(k).applyQuaternion(_q)); arm.shoulder.bone.quaternion.copy(_q).multiply(arm.shoulder.q);
    }
    if (arm.cuff) {                                                       // sleeve cuff: lags behind the forearm and sags under gravity
      _v.copy(_W).addScaledVector(_f, arm.cuff.dist * k);
      if (arm.fresh || dt <= 0 || arm.cuffPos.distanceToSquared(_v) > 0.09) { arm.cuffPos.copy(_v); arm.cuffVel.set(0, 0, 0); }
      else {
        const w = 26, damp = 9;
        arm.cuffVel.addScaledVector(_v2.subVectors(_v, arm.cuffPos), w * w * dt).multiplyScalar(Math.exp(-damp * dt));
        arm.cuffPos.addScaledVector(arm.cuffVel, dt);
      }
      _v2.subVectors(arm.cuffPos, _v);
      if (_v2.lengthSq() > 0.03 * 0.03) { _v2.setLength(0.03); arm.cuffPos.copy(_v).add(_v2); }
      _v2.y -= 0.02 * (1 - Math.abs(_f.y));
      arm.cuff.bone.position.copy(_v).add(_v2); arm.cuff.bone.quaternion.copy(_qe).multiply(arm.cuff.off);
    }
    arm.fresh = false;
  }
}
