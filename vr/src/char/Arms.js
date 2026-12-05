// game.arms — realistic first-person arms of the local player (XR and flat mode).
//
// Each arm is ONE skinned mesh (1 draw call; 2 for both arms, x2 eyes in VR): the rigged realistic hand
// (public/models/hand-*.glb, see HandModel.js) merged with a procedurally lofted mage sleeve: leather wrist wrap +
// fingerless glove, leather-and-brass bracer (rims, studded straps, engraved dorsal plate with an accent gem), a
// fitted linen inner sleeve, a loose robe sleeve with an embroidered cuff and a short over-sleeve. Shading:
// charMaterials.js (lit by the sky's hemisphere + sun, so it follows the sky moods).
//
// Posing: the hand sits exactly on the controller (WebXR grip space measured on Quest: -Z runs along the handle
// toward the thumb, the back of the RIGHT hand faces +X, of the LEFT hand -X, +Y points toward the wrist). The
// arm is a two-bone IK chain from an estimated shoulder (neck pivot under the head, chest yaw = smoothed blend of
// head yaw and the direction of the hands) with a smoothed elbow pole, forearm twist spread over two twist bones,
// a soft reach limit (the shoulder follows when the hand is out of reach) and a lagging sleeve cuff.
// In flat mode the hand uses a natural grip derived from the aim ray (Rig's flat hand.quat is an aim-like tilt).
//
// Public API (CONTRACTS section 14):
//   arms.active            true once the models are loaded and shown: other systems must not draw hand geometry
//   arms.visible           show / hide both arms
//   arms.setPose(side, name, weight)   finger pose hint: 'relax' 'fist' 'grip' 'point' 'cast' 'pinch' 'draw' 'flat'
//                          (call every frame while it applies; without hints the fingers follow trigger / grip / thumb)
//   arms.attachPoint(side) Object3D at the visual grip pose (XR grip space: handle along local -Z through the fist,
//                          +Y toward the wrist, palm of the right hand toward -X / left hand +X)
//   arms.update(dt)
// Additions: arms.gripWorld(side, outPos, outQuat) (visual grip pose, e.g. for network snapshots),
//   arms.focusLocal(side, out) (point above the palm in attachPoint space where a spell focus should float),
//   arms.setAccent(side, color) (bracer gem colour), arms.source ('glb' | 'fallback'), arms.stats().
import * as THREE from 'three';
import { loadHands, HandRig, POSES, mixPose, controllerPose } from './HandModel.js';
import { MeshBuilder, ell, rgb } from './MeshBuilder.js';
import { makeCharMaterial, MAT, skinTone, charTime } from './charMaterials.js';
import { solveTwoBone, frameZY, signedAngle } from './ik.js';

const LF = 0.26, LU = 0.30;                    // forearm / upper arm length (m) at scale 1
const UPPER = 0, FORE = 1, TWA = 2, TWB = 3, CUFF = 4, HAND0 = 5;
const Z_TWA = 0.13, Z_TWB = 0.06, Z_CUFF = 0.115;
export const ARM_PALETTE = { robe: 0x24335a, over: 0x3a5486, inner: 0xd6cbb2, leather: 0x4a3122, strap: 0x35231a, metal: 0xb38a3c, accent: 0xffb060 };

// Quest Touch grip space relative to the target ray (measured, iwer meta-quest-touch-plus): used in flat mode
// to derive a natural grip from the aim pose. Extra pitch makes the wrist comfortable for hands held low.
const FLAT_GRIP = {
  left: new THREE.Quaternion().setFromRotationMatrix(new THREE.Matrix4().set(0.99255, 0.08617, 0.08617, 0, 0, 0.70711, -0.70711, 0, -0.12187, 0.70184, 0.70184, 0, 0, 0, 0, 1)),
  right: new THREE.Quaternion().setFromRotationMatrix(new THREE.Matrix4().set(0.99255, -0.08617, -0.08617, 0, 0, 0.70711, -0.70711, 0, 0.12187, 0.70184, 0.70184, 0, 0, 0, 0, 1)),
};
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
const _q = new THREE.Quaternion(), _qe = new THREE.Quaternion(), _qw = new THREE.Quaternion(), _gq = new THREE.Quaternion();
const _right = new THREE.Vector3(), _fwd = new THREE.Vector3(), _neck = new THREE.Vector3(), _pole = new THREE.Vector3();
const _info = { reach: 0, clamped: false, excess: 0 };
const _pose = new Float32Array(20);
const wrapPI = (a) => { a = (a + Math.PI) % (Math.PI * 2); if (a < 0) a += Math.PI * 2; return a - Math.PI; };

class Arm {
  constructor(side, hd, material, scene) {
    this.side = side; this.sgn = side === 'left' ? -1 : 1; this.hd = hd;
    this.rig = new HandRig(hd);
    this.root = new THREE.Group(); this.root.name = `arm-${side}`;
    // bind pose (hand space H): arm bones run from the wrist along the wrist joint's +Z
    const P0 = hd.Pj[0], Q0 = hd.Qj[0], Zw = new THREE.Vector3(0, 0, 1).applyQuaternion(Q0);
    const mk = (z, name) => { const b = new THREE.Bone(); b.name = `${side}-${name}`; b.position.copy(P0).addScaledVector(Zw, z); b.quaternion.copy(Q0); this.root.add(b); return b; };
    this.upper = mk(LF + LU, 'upper'); this.fore = mk(LF, 'fore'); this.twA = mk(Z_TWA, 'twistA'); this.twB = mk(Z_TWB, 'twistB'); this.cuff = mk(Z_CUFF, 'cuff');
    this.root.add(this.rig.wrist);
    this.root.updateMatrixWorld(true);
    this.skeleton = new THREE.Skeleton([this.upper, this.fore, this.twA, this.twB, this.cuff, ...this.rig.bones]);
    this.mesh = new THREE.SkinnedMesh(buildArmGeometry(hd, ARM_PALETTE), material);
    this.mesh.name = `arm-mesh-${side}`; this.mesh.frustumCulled = false;
    this.mesh.bind(this.skeleton, new THREE.Matrix4());
    scene.add(this.root, this.mesh);
    this.pole = new THREE.Vector3(0, -1, 0); this.twist = 0; this.cuffPos = new THREE.Vector3(); this.cuffVel = new THREE.Vector3();
    this.fresh = true;
    this.hint = null; this.hintW = 0; this.hintFrame = -9; this.hintCur = 0; this.hintPose = POSES.relax;
    this.target = new Float32Array(POSES.relax);
  }
}

export class Arms {
  constructor(game) {
    this.game = game;
    this.active = false; this.visible = true; this.source = 'none';
    this.sides = { left: null, right: null };
    this.attach = { left: new THREE.Object3D(), right: new THREE.Object3D() };
    this.attach.left.name = 'arm-attach-left'; this.attach.right.name = 'arm-attach-right';
    this.shoulders = { left: new THREE.Vector3(), right: new THREE.Vector3() };
    this.chestYaw = 0; this._chestInit = false; this.scale = 1; this._maxHead = 1.62;
    this.material = null; this._hints = { left: { name: null, w: 0, frame: -9 }, right: { name: null, w: 0, frame: -9 } };
    this._frame = 0; this.ms = 0;
  }

  async init(scene) {
    this.scene = scene;
    scene.add(this.attach.left, this.attach.right);
    this.material = makeCharMaterial({ skin: skinTone(this.game.settings?.skinTone), glove: ARM_PALETTE.leather, trim: ARM_PALETTE.metal, accent: ARM_PALETTE.accent });
    try {
      const hands = await loadHands();
      for (const side of ['left', 'right']) this.sides[side] = new Arm(side, hands[side], this.material, scene);
      this.source = hands.left.source === 'glb' && hands.right.source === 'glb' ? 'glb' : 'fallback';
      this.active = this.visible;
      this.update(0);
    } catch (e) {
      this.game.reportError?.('arms.init', e);
      this.active = false;
    }
  }

  /** Finger pose hint (call every frame while it applies). */
  setPose(side, name, weight = 1) {
    const h = this._hints[side];
    if (!h || !POSES[name]) return;
    h.name = name; h.w = weight < 0 ? 0 : weight > 1 ? 1 : weight; h.frame = this._frame;
  }
  attachPoint(side) { return this.attach[side] || null; }
  /** Visual grip pose of a hand in world space. */
  gripWorld(side, outPos, outQuat) {
    const a = this.attach[side];
    if (!a) return false;
    if (outPos) outPos.copy(a.position);
    if (outQuat) outQuat.copy(a.quaternion);
    return true;
  }
  /** Point above the palm (attachPoint space) where a spell focus can float without touching the hand. */
  focusLocal(side, out = new THREE.Vector3()) { return out.set(side === 'left' ? 0.075 : -0.075, -0.02, -0.02); }
  setAccent(side, color) { this.material?.userData.u.uAccent.value.set(color); }
  stats() { return { ms: this.ms, source: this.source, triangles: (this.sides.right?.mesh.geometry.index.count ?? 0) / 3 * 2 }; }

  /** Neck / chest / shoulder estimate from the head pose and the hands. */
  _chest(dt) {
    const rig = this.game.rig, L = rig.hands.left, Rh = rig.hands.right;
    if (rig.isXR && !this.game.settings?.seated) {
      const hy = rig.head.y - rig.dolly.position.y;
      this._maxHead = Math.max(this._maxHead - dt * 0.002, Math.min(2.1, hy), 1.45);
      this.scale += (Math.min(1.15, Math.max(0.9, this._maxHead / 1.62)) - this.scale) * Math.min(1, dt * 2);
    } else this.scale = 1;
    const k = this.scale;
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
    const loaded = !!this.sides.right;
    this.active = loaded && this.visible;
    if (loaded) { this.material.userData.u.uSkin.value.copy(skinTone(g.settings?.skinTone)); this._chest(dt); }
    for (const side of ['left', 'right']) {
      const hand = rig.hands[side], at = this.attach[side];
      // visual grip pose: the controller's grip in XR, a natural grip derived from the aim ray in flat mode
      if (rig.isXR) _gq.copy(hand.quat); else _gq.copy(hand.aimQuat).multiply(FLAT_PITCH).multiply(FLAT_GRIP[side]);
      at.position.copy(hand.pos); at.quaternion.copy(_gq);
      const arm = this.sides[side];
      if (!arm) continue;
      const show = this.visible && alive && hand.connected !== false;
      arm.mesh.visible = show;
      if (!show) { arm.fresh = true; continue; }
      this._pose(arm, hand, menu, dt);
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
    arm.hintCur += ((live ? h.w : 0) - arm.hintCur) * (1 - Math.exp(-14 * dt));
    let w = arm.hintCur, hp = arm.hintPose;
    if (menu) { hp = POSES.point; w = 1; }
    if (w > 0.002) mixPose(_pose, _pose, hp, w);
    arm.rig.update(_pose, dt > 0 ? dt : 1, 18);
  }

  /** Place the hand on the grip pose, solve the arm and write every bone (world space). */
  _solve(arm, gripPos, gripQuat, dt) {
    const hd = arm.hd, k = this.scale, sgn = arm.sgn;
    _m.compose(gripPos, gripQuat, _one).multiply(hd.gripInv);            // hand space H -> world
    _m2.multiplyMatrices(_m, hd.rest[0]).decompose(_W, _qw, _s);        // wrist joint (X lateral, Y dorsal, Z toward the elbow)
    const wrist = arm.rig.wrist;
    wrist.position.copy(_W); wrist.quaternion.copy(_qw);
    const l1 = LU * k, l2 = LF * k;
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
    arm.fore.position.copy(_E); arm.fore.quaternion.copy(_qe);
    arm.twA.position.copy(_W).addScaledVector(_f, Z_TWA * k); arm.twA.quaternion.setFromAxisAngle(_f, arm.twist * 0.4).multiply(_qe);
    arm.twB.position.copy(_W).addScaledVector(_f, Z_TWB * k); arm.twB.quaternion.setFromAxisAngle(_f, arm.twist * 0.75).multiply(_qe);
    _v.subVectors(_S, _E).normalize();
    arm.upper.position.copy(_S); frameZY(_v, _n, arm.upper.quaternion);
    // sleeve cuff: lags behind the forearm and sags under gravity
    _v.copy(_W).addScaledVector(_f, Z_CUFF * k);
    if (arm.fresh || dt <= 0 || arm.cuffPos.distanceToSquared(_v) > 0.09) { arm.cuffPos.copy(_v); arm.cuffVel.set(0, 0, 0); }
    else {
      const w = 26, damp = 9;                                            // spring toward the forearm
      arm.cuffVel.addScaledVector(_v2.subVectors(_v, arm.cuffPos), w * w * dt).multiplyScalar(Math.exp(-damp * dt));
      arm.cuffPos.addScaledVector(arm.cuffVel, dt);
    }
    _v2.subVectors(arm.cuffPos, _v);
    if (_v2.lengthSq() > 0.03 * 0.03) { _v2.setLength(0.03); arm.cuffPos.copy(_v).add(_v2); }
    _v2.y -= 0.02 * (1 - Math.abs(_f.y));
    arm.cuff.position.copy(_v).add(_v2); arm.cuff.quaternion.copy(_qe);
    arm.fresh = false;
  }
}
