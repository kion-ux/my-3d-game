// One realistic human avatar (CONTRACTS section 14). Created by game.avatars.create(); usable at once: a neutral
// placeholder silhouette is shown until the preset's GLB is loaded, then the skinned model is swapped in place.
//
// Spaces: root (Object3D) sits at the feet with rotation.y = game yaw (forward = (-sin yaw, 0, -cos yaw));
// `model` below it is turned by PI (the model faces +Z) plus the gait twist, and scaled to the requested height.
// The pose is built on typed arrays in model space (pose.js) and written to the bones once per update.
import * as THREE from 'three';
import { PARTS, MORPHS, CHAINS, CHAIN_OF_PART } from './assets.js';
import { avatarUniforms, makeMaterial, placeholderMaterial } from './materials.js';
import { Pose, armIK, legIK, buildIdle, FINGER_POSES, applyFingers, sampleClip } from './pose.js';
import { qmul, qmulInvA, qmulInvB, qrot, qrotInv, qnlerp, qaxis, qcopy, qframe, qident, qnorm, clamp, lerp, smooth, dampK, wrapPi } from './qmath.js';
import { bakeAvatar, buildStump } from './bake.js';

const HALF_PI = Math.PI / 2;
const EXPR = { blink: [0, 1], angry: [2], pain: [3], shout: [4], smile: [5] };
const TRANSIENT = { pain: 1.1, shout: 1.3 };            // expressions that relax by themselves after this many seconds
const SIDES = ['left', 'right'], SIDE_SGN = [1, -1];

const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _q = new THREE.Quaternion(), _m = new THREE.Matrix4(), _pl = new THREE.Plane();
const _a = new Float32Array(4), _b = new Float32Array(4), _c = new Float32Array(4), _d = new Float32Array(4);
const _p = new Float32Array(3), _p2 = new Float32Array(3), _pole = new Float32Array(3);
const _tq = new Float32Array(24 * 4), _tq2 = new Float32Array(24 * 4), _th = new Float32Array(3), _th2 = new Float32Array(3);
const _ankle = [new Float32Array(3), new Float32Array(3)], _footQ = [new Float32Array(4), new Float32Array(4)];
const _knee = new Float32Array([0, 0.1, 1]);

let _phGeo = null;
function placeholderGeometry() {
  if (_phGeo) return _phGeo;
  // robed silhouette: lathe profile with a head on top (one draw call)
  const pts = [[0.001, 0], [0.27, 0], [0.24, 0.3], [0.18, 0.75], [0.17, 1.0], [0.215, 1.28], [0.2, 1.4], [0.075, 1.47], [0.06, 1.52], [0.1, 1.58], [0.105, 1.66], [0.07, 1.74], [0.001, 1.76]];
  _phGeo = new THREE.LatheGeometry(pts.map((p) => new THREE.Vector2(p[0], p[1])), 14);
  return _phGeo;
}

export class Avatar {
  constructor(mgr, preset, asset, opts) {
    this.mgr = mgr; this.preset = preset; this.id = preset.id; this.asset = asset; this.opts = opts;
    this.name = opts.name || preset.name;
    this.PARTS = PARTS;
    this.severed = new Set();
    this.loaded = false;
    this.root = new THREE.Group(); this.root.name = `avatar:${this.id}`;
    this.model = new THREE.Group(); this.model.name = 'avatar-model'; this.model.rotation.order = 'YXZ'; this.model.rotation.y = Math.PI;
    this.root.add(this.model);
    this.scale = (opts.height || preset.height) / preset.height;
    this.model.scale.setScalar(this.scale);
    this.placeholder = new THREE.Mesh(placeholderGeometry(), placeholderMaterial());
    this.placeholder.scale.setScalar((opts.height || preset.height) / 1.76);
    this.placeholder.frustumCulled = false;
    this.root.add(this.placeholder);
    // attach points (re-parented to the hand bones when the model is loaded)
    this.grips = { left: new THREE.Group(), right: new THREE.Group() };
    for (const s of SIDES) { this.grips[s].name = `avatar-grip-${s}`; this.grips[s].position.set(s === 'left' ? -0.28 : 0.28, 0.85 * this.scale, -0.1); this.root.add(this.grips[s]); }
    // state
    this.pos = new THREE.Vector3(); this.yaw = 0;
    this.vel = new THREE.Vector3(); this._velT = -1; this._lastPos = new THREE.Vector3(); this._hasLast = false;
    this.visible = true; this.culled = false; this.local = !!opts.local; this._stale = true; this.lod = 1; this.lodForced = Number.isInteger(opts.lod) ? clamp(opts.lod, 0, 2) : -1;
    this.dist = 0; this.time = Math.random() * 10; this.seed = Math.random();
    this.twist = 0; this.wMove = 0; this.wRun = 0; this.phase = Math.random(); this.backward = false;
    this.look = { on: false, t: 0, point: new THREE.Vector3(), yaw: 0, pitch: 0, eyeYaw: 0, eyePitch: 0, sacT: 0, sacX: 0, sacY: 0 };
    this.headT = { on: false, t: 0, pos: new THREE.Vector3(), quat: new THREE.Quaternion(), drop: 0, leanX: 0, leanZ: 0, w: 0 };
    this.air = { ride: false, t: -1e9, ws: 0, wg: 0, lean: 0, l: 0 };   // setAirPose: seat / glide leg weights, body lean
    this.airLean = 0;                                    // applied forward lean of the whole body (rad, setAirPose)
    this.hands = {
      left: { on: false, pos: new THREE.Vector3(), quat: new THREE.Quaternion(), w: 0, mp: new Float32Array(3), mq: new Float32Array(4) },
      right: { on: false, pos: new THREE.Vector3(), quat: new THREE.Quaternion(), w: 0, mp: new Float32Array(3), mq: new Float32Array(4) },
    };
    this.finger = { left: { name: 'relax', w: 1, cur: new Float32Array(15), spread: 0, grip: 0 }, right: { name: 'relax', w: 1, cur: new Float32Array(15), spread: 0, grip: 0 } };
    for (const s of SIDES) for (let f = 0; f < 5; f++) for (let k = 0; k < 3; k++) this.finger[s].cur[f * 3 + k] = FINGER_POSES.relax.curl[f][k];
    this.gest = null;
    this.exprTgt = new Float32Array(MORPHS.length); this.exprCur = new Float32Array(MORPHS.length); this.exprHold = new Float32Array(MORPHS.length);
    this.blinkT = 1 + Math.random() * 3; this.blink = 0;
    this.flinch = { x: 0, z: 0, vx: 0, vz: 0 };
    this.dead = null; this.fade = 1;
    this.uniforms = avatarUniforms();
    this._cutPlanes = this.uniforms.uCut.value;
    this._stumps = [null, null, null, null, null];
    this._worldDirty = true; this._frame = 0;
    this.meshes = { lod0: null, lod1: null, lod2: null }; this.mats = [];
    this.bones = null; this.skeleton = null; this.pose = null;
    this._poseDt = 0;                                    // time not yet posed (LOD2 avatars pose every other frame)
    // build at once when the preset is already loaded (e.g. the player's own body created right at a lethal cut)
    if (asset.state === 'ready') { this._build(); this.ready = Promise.resolve(this); } else this.ready = this._waitAsset(asset);
  }

  /** Build when `asset` (or the asset that replaces it after a failed load, see Avatars._asset) is ready. */
  _waitAsset(asset) {
    return asset.promise.then(() => {
      if (this._disposed || this.loaded) return this;
      if (asset.state === 'ready' && this.asset === asset) this._build();
      else if (this.asset !== asset && this.asset.state !== 'disposed') return this._waitAsset(this.asset);
      return this;
    });
  }

  // ------------------------------------------------------------------ construction
  _build() {
    const A = this.asset, nb = A.nb;
    if (!A.idleQ) A.idleQ = buildIdle(A);
    this.pose = new Pose(A);
    this.pose.lq.set(A.idleQ); this.pose.fk();
    const bones = [];
    for (let i = 0; i < nb; i++) {
      const b = new THREE.Bone(); b.name = A.names[i];
      b.position.set(A.offset[i * 3], A.offset[i * 3 + 1], A.offset[i * 3 + 2]);
      bones.push(b);
      if (A.parent[i] >= 0) bones[A.parent[i]].add(b); else this.model.add(b);
    }
    this.bones = bones;
    this.skeleton = new THREE.Skeleton(bones, A.boneInverses);
    const tier = this.mgr.tier;
    const lodMat = makeMaterial('lod', A.tex, tier, this.uniforms, false);
    this.mats.push(lodMat);
    this.meshes.lod1 = this._mesh(A.geo.lod1, lodMat, 'lod1');
    this.meshes.lod2 = this._mesh(A.geo.lod2, lodMat, 'lod2');
    // open-hand mapping of hand targets: fingers along the target's -Z (slightly pitched down), back of the hand up
    // and rolled outward; closed hand: WebXR grip-space convention (see assets.js qGrip)
    this._handMap = {};
    for (const s of SIDES) {
      const S = A.side[s], p = 0.2, r = 0.55 * -S.sgn;
      const open = new Float32Array(4), grip = new Float32Array(4);
      qframe(_a, 0, 0, -Math.sin(p), -Math.cos(p), Math.sin(r), Math.cos(r) * Math.cos(p), -Math.cos(r) * Math.sin(p));
      qmulInvB(open, 0, _a, 0, S.qBind, 0);
      grip[0] = -S.qGrip[0]; grip[1] = -S.qGrip[1]; grip[2] = -S.qGrip[2]; grip[3] = S.qGrip[3];
      this._handMap[s] = { open, grip };
      const g = this.grips[s];
      bones[S.iHand].add(g);
      g.position.set(S.gripOff[0], S.gripOff[1], S.gripOff[2]); g.quaternion.set(S.qGrip[0], S.qGrip[1], S.qGrip[2], S.qGrip[3]);
    }
    this.root.remove(this.placeholder); this.placeholder = null;
    this.loaded = true;
    this._applyLod(this.lod === 0 ? 1 : this.lod);
    this._writeBones();
    this._applyVisibility();
  }

  _mesh(geo, mat, name) {
    const m = new THREE.SkinnedMesh(geo, mat);
    m.name = `avatar-${name}`; m.frustumCulled = false; m.visible = false;
    m.bind(this.skeleton, m.matrixWorld);       // identity bind matrix; the mesh rides on `model` like the bones
    this.model.add(m);
    return m;
  }

  _buildLod0() {
    const A = this.asset, tier = this.mgr.tier, list = [];
    for (const kind of ['skin', 'cloth', 'face', 'hair']) {
      const mat = makeMaterial(kind, A.tex, tier, this.uniforms, this.mgr.a2c, { mouth: (kind === 'skin' || kind === 'face') && !!A.geo[kind].attributes._mouth });
      this.mats.push(mat);
      list.push(this._mesh(A.geo[kind], mat, `lod0-${kind}`));
    }
    this.meshes.lod0 = list;
  }

  _applyLod(l) {
    const A = this.asset;
    if (l === 0) {
      if (A.lod0State === 'none' || A.lod0State === 'error') A.requestLod0();    // 'error': retried after a cooldown
      if (A.lod0State !== 'ready') l = 1; else if (!this.meshes.lod0) this._buildLod0();
    }
    this.lod = l;
    if (!this.loaded) return;
    if (this.meshes.lod0) for (const m of this.meshes.lod0) m.visible = l === 0;
    this.meshes.lod1.visible = l === 1; this.meshes.lod2.visible = l === 2;
  }

  _applyVisibility() {
    this.root.visible = this.visible && this.fade > 0.001;
    this.model.visible = !this.culled;
  }

  // ------------------------------------------------------------------ public API
  setTransform(pos, yaw = this.yaw) {
    this.pos.copy(pos); this.yaw = yaw;
    this.root.position.copy(pos); this.root.rotation.y = yaw;
    this._worldDirty = true;
  }

  setVelocity(v) { this.vel.copy(v); this._velT = this.time; }

  lookAt(point) { this.look.point.copy(point); this.look.on = true; this.look.t = this.time; }

  setHead(pos, quat) { const h = this.headT; h.pos.copy(pos); if (quat) h.quat.copy(quat); h.hasQuat = !!quat; h.on = true; h.t = this.time; }

  /**
   * Airborne leg pose for flight content, sent every frame while it lasts (it lapses 0.4 s after the last call):
   * 'ride' sits astride a seat (knees forward and apart), anything else trails the legs in a glide (pointed toes).
   * Either one stops the walk / run cycle the velocity would otherwise drive. `lean` (rad, <= 1.4) pitches the whole
   * body forward about the hips (eased; a flier at speed lies into the travel direction); it lapses with the pose.
   */
  setAirPose(kind, lean = 0) { const a = this.air; a.ride = kind === 'ride'; a.t = this.time; a.lean = lean > 0 ? Math.min(lean, 1.4) : 0; }

  setHandTargets(left, right) {
    const L = this.hands.left, R = this.hands.right;
    L.on = !!left; if (left) { L.pos.copy(left.pos); L.quat.copy(left.quat); }
    R.on = !!right; if (right) { R.pos.copy(right.pos); R.quat.copy(right.quat); }
  }

  setFingerPose(side, name, w = 1) { const f = this.finger[side]; if (!f) return; f.name = FINGER_POSES[name] ? name : 'relax'; f.w = clamp(w, 0, 1); }

  attach(side, object3D) { const g = this.grips[side]; if (!g || !object3D) return null; g.add(object3D); return g; }

  /** Procedural arm motions for AI: 'cast' | 'swing' | 'ward' | 'throw'. opts: { dir (world Vector3), power 0..1, side }. */
  gesture(name, opts = {}) {
    const T = { cast: 0.75, swing: 0.7, ward: 1.1, throw: 0.8 }[name];
    if (!T) return false;
    const g = this.gest || (this.gest = { dir: new THREE.Vector3() });
    g.name = name; g.t = 0; g.T = T; g.power = clamp(opts.power ?? 0.7, 0, 1); g.side = opts.side === 'left' ? 'left' : 'right';
    if (opts.dir) g.dir.copy(opts.dir).normalize(); else g.dir.set(-Math.sin(this.yaw), 0, -Math.cos(this.yaw));
    g.active = true;
    return true;
  }

  /**
   * World pose of a hand: palm centre and an aim-like orientation (-Z along the fingers, +Y out of the back of the
   * hand), i.e. the same convention setHandTargets takes for an open hand.
   */
  handWorld(side, outPos, outQuat) {
    if (!this.loaded) {
      this.root.updateMatrixWorld(true);
      if (outPos) this.grips[side].getWorldPosition(outPos);
      if (outQuat) outQuat.setFromAxisAngle(_v.set(0, 1, 0), this.yaw);
      return outPos;
    }
    this._ensureWorld();
    const S = this.asset.side[side], hb = this.bones[S.iHand], map = this._handMap[side];
    if (outPos) outPos.set(S.palmOff[0], S.palmOff[1], S.palmOff[2]).applyMatrix4(hb.matrixWorld);
    if (outQuat) { hb.getWorldQuaternion(outQuat); _q.set(-map.open[0], -map.open[1], -map.open[2], map.open[3]); outQuat.multiply(_q); }
    return outPos;
  }

  /** 'blink' | 'angry' | 'pain' | 'shout' | 'smile' | 'neutral' (neutral clears the others). */
  expression(name, w = 1) {
    if (name === 'neutral') { this.exprTgt.fill(0); return; }
    const ids = EXPR[name];
    if (!ids) return;
    if (name !== 'blink') for (let i = 2; i < this.exprTgt.length; i++) this.exprTgt[i] *= 0.25;
    for (const i of ids) { this.exprTgt[i] = clamp(w, 0, 1); this.exprHold[i] = TRANSIENT[name] || (name === 'blink' ? 0.12 : 0); }
  }

  /** Flinch away from a hit. dir: world direction the hit travels; strength 0..1. */
  hit(dir, strength = 0.5) {
    const s = clamp(strength, 0, 1.5);
    let fx = 0, fz = -1;
    if (dir && (dir.x || dir.z)) {
      const sy = Math.sin(this.yaw), cy = Math.cos(this.yaw), l = Math.hypot(dir.x, dir.z) || 1;
      fz = (-sy * dir.x - cy * dir.z) / l; fx = -(cy * dir.x - sy * dir.z) / l;        // model space (x = left, z = forward)
    }
    this.flinch.vx += fz * s * 7; this.flinch.vz += -fx * s * 7;
    if (s > 0.25 && this.exprTgt[3] < 0.5) this.expression('pain', Math.min(1, s + 0.2));
  }

  /** Collapse and dissolve. opts: { dir (world), fade (default true), type }. */
  die(opts = {}) {
    if (this.dead) return;
    let fx = 0, fz = -1;
    const dir = opts.dir;
    if (dir && (dir.x || dir.z)) {
      const sy = Math.sin(this.yaw), cy = Math.cos(this.yaw), l = Math.hypot(dir.x, dir.z) || 1;
      fz = (-sy * dir.x - cy * dir.z) / l; fx = -(cy * dir.x - sy * dir.z) / l;
    }
    this.dead = { t: 0, fx, fz, fade: opts.fade !== false };
    this.model.position.z = 0; this.air.l = 0; this.airLean = 0;            // a setAirPose lean ends with the fall
    this.exprTgt.fill(0); this.exprTgt[3] = 0.6; this.exprHold[3] = 0.5;
    this.gest && (this.gest.active = false);
  }

  respawn() {
    this.dead = null; this.fade = 1; this.uniforms.uFade.value = 1;
    this.model.rotation.set(0, Math.PI, 0); this.model.position.set(0, 0, 0); this.air.l = 0; this.airLean = 0;
    this.exprTgt.fill(0); this.exprCur.fill(0); this.flinch.x = this.flinch.z = this.flinch.vx = this.flinch.vz = 0;
    for (let c = 0; c < 5; c++) {
      this._cutPlanes[c].set(0, 0, 0, -1);
      const st = this._stumps[c];
      if (st) { st.parent?.remove(st); st.geometry.dispose(); this._stumps[c] = null; }
    }
    this.severed.clear();
    this.clearWounds();
    for (const s of SIDES) this.grips[s].visible = true;
    this.uniforms.uTint.value.w = 0;
    this.visible = true; this._applyVisibility();
  }

  setTint(color, amount = 0) {
    const u = this.uniforms.uTint.value;
    if (color !== undefined && color !== null) { const c = color.isColor ? color : _col.set(color); u.x = c.r; u.y = c.g; u.z = c.b; }
    u.w = clamp(amount, 0, 1);
  }

  setVisible(b) { this.visible = !!b; this._applyVisibility(); }

  dispose() {
    if (this._disposed) return;
    this._disposed = true;
    this.root.parent?.remove(this.root);
    for (const m of this.mats) m.dispose();
    for (const st of this._stumps) if (st) st.geometry.dispose();
    this.skeleton?.dispose();
    this.mgr._removed(this);
  }

  // ------------------------------------------------------------------ dismemberment support
  /** Body part nearest to a world point (within its radius), or null. */
  partAt(worldPoint) {
    if (!this.loaded) return null;
    this._toModel(worldPoint, _p);
    const seg = this.asset.partSeg, P = this.pose;
    let best = -1, bestD = Infinity;
    for (let part = 0; part < 17; part++) {
      if (this.severed.has(PARTS[part])) continue;
      const o = part * 8, bi = seg[o];
      qrot(_p2, 0, P.wq, bi * 4, seg, o + 1);
      const ax = P.wp[bi * 3] + _p2[0], ay = P.wp[bi * 3 + 1] + _p2[1], az = P.wp[bi * 3 + 2] + _p2[2];
      qrot(_p2, 0, P.wq, bi * 4, seg, o + 4);
      const bx = P.wp[bi * 3] + _p2[0] - ax, by = P.wp[bi * 3 + 1] + _p2[1] - ay, bz = P.wp[bi * 3 + 2] + _p2[2] - az;
      const px = _p[0] - ax, py = _p[1] - ay, pz = _p[2] - az;
      const t = clamp((px * bx + py * by + pz * bz) / (bx * bx + by * by + bz * bz || 1), 0, 1);
      const d = Math.hypot(px - bx * t, py - by * t, pz - bz * t) / seg[o + 7];
      if (d < bestD) { bestD = d; best = part; }
    }
    return best >= 0 && bestD <= 1.6 ? PARTS[best] : null;
  }

  /** Bounding sphere of a body part in the current pose (world). Returns outSphere, or null for unknown parts. */
  partBounds(part, outSphere) {
    const pi = PARTS.indexOf(part);
    if (pi < 0) return null;
    if (!this.loaded) {
      outSphere.center.copy(this.pos); outSphere.center.y += this.preset.height * this.scale * 0.55; outSphere.radius = 0.5;
      return outSphere;
    }
    this._ensureWorld();
    const seg = this.asset.partSeg, o = pi * 8, b = this.bones[seg[o]];
    _v.set(seg[o + 1], seg[o + 2], seg[o + 3]).applyMatrix4(b.matrixWorld);
    _v2.set(seg[o + 4], seg[o + 5], seg[o + 6]).applyMatrix4(b.matrixWorld);
    outSphere.center.copy(_v).add(_v2).multiplyScalar(0.5);
    outSphere.radius = _v.distanceTo(_v2) * 0.5 + seg[o + 7] * this.scale;
    return outSphere;
  }

  // ------------------------------------------------------------------ gore G6: contact part, bind space, wounds
  /**
   * Body part a blade segment a..b (world) touches: segment-vs-17-capsules in the current pose (severed parts skipped).
   * Writes `out` ({ part, point, normal, dist }; point = the contact point on the capsule surface, normal = outward
   * surface normal, dist = gap between the blade and the capsule surface, <= 0 inside) and returns it, or null when
   * not loaded. a === b is a point query. No allocation.
   */
  closestPart(a, b, out) {
    if (!this.loaded || !out) return null;
    this._ensureWorld();
    const seg = this.asset.partSeg;
    // a point query snaps to the NEAREST surface (|gap|; capsules overlap at the joints and where the arms hang by
    // the body); a blade segment picks the deepest penetration
    const point = a === b || a.distanceToSquared(b) < 1e-12;
    let best = -1, bestD = Infinity, bestS = Infinity;
    for (let part = 0; part < 17; part++) {
      if (this.severed.has(PARTS[part])) continue;
      const o = part * 8, bm = this.bones[seg[o]].matrixWorld;
      _w0.set(seg[o + 1], seg[o + 2], seg[o + 3]).applyMatrix4(bm);
      _w1.set(seg[o + 4], seg[o + 5], seg[o + 6]).applyMatrix4(bm);
      const d = segSeg(a, b, _w0, _w1, _wS, _wT) - seg[o + 7] * this.scale;
      const sc = point ? Math.abs(d) : d;
      if (sc < bestS) { bestS = sc; bestD = d; best = part; _wBest.copy(_wT); _wBestS.copy(_wS); }
    }
    if (best < 0) return null;
    const r = seg[best * 8 + 7] * this.scale;
    // outward normal: from the capsule axis toward the blade; blade on the axis -> toward the blade's start (attacker side)
    const n = out.normal || (out.normal = new THREE.Vector3());
    n.subVectors(_wBestS, _wBest);
    if (n.lengthSq() < 1e-8) {
      n.subVectors(a, _wBest);
      const o = best * 8, bm = this.bones[seg[o]].matrixWorld;
      _w0.set(seg[o + 1], seg[o + 2], seg[o + 3]).applyMatrix4(bm); _w1.set(seg[o + 4], seg[o + 5], seg[o + 6]).applyMatrix4(bm).sub(_w0).normalize();
      n.addScaledVector(_w1, -n.dot(_w1));
      if (n.lengthSq() < 1e-8) n.set(Math.sin(this.yaw), 0, Math.cos(this.yaw));
    }
    n.normalize();
    out.part = best; out.dist = bestD;
    (out.point || (out.point = new THREE.Vector3())).copy(_wBest).addScaledVector(n, r);
    return out;
  }

  /** World point -> bind space of `part`'s bone (the space of the shader's `position`; uCut / wounds live here). */
  worldToBind(part, p, out) {
    if (!this.loaded) return out.copy(p);
    this._ensureWorld();
    const bi = this.asset.partSeg[part * 8];
    _m.multiplyMatrices(this.bones[bi].matrixWorld, this.asset.boneInverses[bi]).invert();
    return out.copy(p).applyMatrix4(_m);
  }

  /** World direction -> bind space of `part` (unit; after worldToBind for the same part the matrix is reused). */
  dirToBind(part, d, out) {
    if (!this.loaded) return out.copy(d).normalize();
    this._ensureWorld();
    const bi = this.asset.partSeg[part * 8];
    _m.multiplyMatrices(this.bones[bi].matrixWorld, this.asset.boneInverses[bi]).invert();
    return out.copy(d).transformDirection(_m);
  }

  /** Bind space -> world (current pose) for `part` (tests: wounds follow the animation). */
  bindToWorld(part, p, out) {
    if (!this.loaded) return out.copy(p);
    this._ensureWorld();
    const bi = this.asset.partSeg[part * 8];
    _m.multiplyMatrices(this.bones[bi].matrixWorld, this.asset.boneInverses[bi]);
    return out.copy(p).applyMatrix4(_m);
  }

  /** Remove every wound (respawn, pool reuse). The slots live in src/gore/wounds.js; the uniforms are ours. */
  clearWounds() {
    const u = this.uniforms;
    if (u.uWoundN) u.uWoundN.value = 0;
    if (this._wounds) this._wounds.n = 0;
  }

  /** CPU-skinned snapshot of the current pose in world space (see bake.js). */
  bake(opts = null) {
    // hidden / not yet posed avatars are brought up to date first (they are skipped by the per-frame update)
    if (this.loaded && (this._stale || !this.visible)) this.mgr.pose(this);
    // opts.anatomy 'A' | 'B': append the posed procedural anatomy as an 'inner' group (gore G4, bake.js)
    return bakeAvatar(this, opts);
  }

  /**
   * The live avatar loses everything beyond the plane along the limb chain of `part` (arm / leg parts, 'head').
   * The plane is kept in bind space (= fixed to the bones) and a cap is drawn on the stump.
   * opts.seared: the cut was a searing 'magic' cut (charred cap instead of flesh).
   */
  sever(part, planeWorld, opts = null) {
    const pi = PARTS.indexOf(part), chain = pi < 0 ? -1 : CHAIN_OF_PART[pi];
    if (!this.loaded || chain < 0 || !planeWorld) return false;
    const parts = CHAINS[chain], A = this.asset, seg = A.partSeg;
    this._ensureWorld();
    // the chain part whose bone segment the plane crosses (current pose)
    let cross = -1;
    for (let k = 0; k < parts.length; k++) {
      const o = parts[k] * 8, b = this.bones[seg[o]];
      const da = planeWorld.distanceToPoint(_v.set(seg[o + 1], seg[o + 2], seg[o + 3]).applyMatrix4(b.matrixWorld));
      const db = planeWorld.distanceToPoint(_v2.set(seg[o + 4], seg[o + 5], seg[o + 6]).applyMatrix4(b.matrixWorld));
      if ((da > 0) !== (db > 0)) { cross = k; break; }
    }
    if (cross < 0) return false;
    const o = parts[cross] * 8, bi = seg[o], bone = this.bones[bi];
    // world plane -> bind space of the cut bone
    _m.multiplyMatrices(bone.matrixWorld, A.boneInverses[bi]).invert();
    _pl.copy(planeWorld).applyMatrix4(_m);
    // +normal must point to the distal (removed) side
    const lo = parts[parts.length - 1] * 8, lb = seg[lo] * 3;
    const tipD = _pl.normal.x * (A.head[lb] + seg[lo + 4]) + _pl.normal.y * (A.head[lb + 1] + seg[lo + 5]) + _pl.normal.z * (A.head[lb + 2] + seg[lo + 6]) + _pl.constant;
    if (tipD < 0) { _pl.normal.negate(); _pl.constant = -_pl.constant; }
    const u = this._cutPlanes[chain];
    if (u.x !== 0 || u.y !== 0 || u.z !== 0) {
      // an earlier cut on this chain: the new plane must cross what is still there
      const hx = A.head[bi * 3], hy = A.head[bi * 3 + 1], hz = A.head[bi * 3 + 2];
      const ax = hx + seg[o + 1], ay = hy + seg[o + 2], az = hz + seg[o + 3], bx = hx + seg[o + 4], by = hy + seg[o + 5], bz = hz + seg[o + 6];
      const da = _pl.normal.x * ax + _pl.normal.y * ay + _pl.normal.z * az + _pl.constant, db = _pl.normal.x * bx + _pl.normal.y * by + _pl.normal.z * bz + _pl.constant;
      const tt = Math.abs(da - db) > 1e-9 ? da / (da - db) : 0.5;
      if (u.x * (ax + (bx - ax) * tt) + u.y * (ay + (by - ay) * tt) + u.z * (az + (bz - az) * tt) + u.w > 0) return false;
    }
    u.set(_pl.normal.x, _pl.normal.y, _pl.normal.z, _pl.constant);
    const first = Math.min(cross, Math.max(0, parts.indexOf(pi)));
    for (let k = first; k < parts.length; k++) this.severed.add(PARTS[parts[k]]);
    // stump cap on the cut bone
    const old = this._stumps[chain];
    if (old) { old.parent?.remove(old); old.geometry.dispose(); this._stumps[chain] = null; }
    const cap = buildStump(A, chain, u, [A.head[bi * 3], A.head[bi * 3 + 1], A.head[bi * 3 + 2]], parts[cross], { seared: !!opts?.seared, stub: opts?.stub || 0 });
    if (cap) { bone.add(cap); this._stumps[chain] = cap; }
    if (chain < 2) this.grips[chain === 0 ? 'left' : 'right'].visible = false;
    return true;
  }

  // ------------------------------------------------------------------ helpers
  _ensureWorld() { if (this._worldDirty) { this.root.updateMatrixWorld(true); this._worldDirty = false; } }

  /** World point -> model space (array out). */
  _toModel(v, out) {
    const a = -(this.yaw + this.model.rotation.y), s = Math.sin(a), c = Math.cos(a), k = 1 / this.scale;
    const x = v.x - this.pos.x, y = v.y - this.pos.y, z = v.z - this.pos.z;
    out[0] = (c * x + s * z) * k; out[1] = y * k; out[2] = (-s * x + c * z) * k;
    return out;
  }

  /** World direction -> model space (array out, not scaled). */
  _dirToModel(v, out) {
    const a = -(this.yaw + this.model.rotation.y), s = Math.sin(a), c = Math.cos(a);
    out[0] = c * v.x + s * v.z; out[1] = v.y; out[2] = -s * v.x + c * v.z;
    return out;
  }

  /** World quaternion -> model space (array out). */
  _quatToModel(q, out) {
    qaxis(_d, 0, 0, 1, 0, -(this.yaw + this.model.rotation.y));
    _c[0] = q.x; _c[1] = q.y; _c[2] = q.z; _c[3] = q.w;
    qmul(out, 0, _d, 0, _c, 0);
    return out;
  }

  _writeBones() {
    const lq = this.pose.lq, bones = this.bones, A = this.asset;
    for (let i = 0, n = bones.length; i < n; i++) { const o = i * 4; bones[i].quaternion.set(lq[o], lq[o + 1], lq[o + 2], lq[o + 3]); }
    bones[0].position.set(A.offset[0] + this.pose.hip[0], A.offset[1] + this.pose.hip[1], A.offset[2] + this.pose.hip[2]);
    this._worldDirty = true;
  }

  // ------------------------------------------------------------------ per-frame update (called by Avatars.update)
  _update(dt, full) {
    this.time += dt;
    // velocity fallback from the transform when setVelocity is not being called
    if (this.time - this._velT > 0.3) {
      if (this._hasLast && dt > 1e-4) { _v.copy(this.pos).sub(this._lastPos).multiplyScalar(1 / dt); _v.y = 0; if (_v.lengthSq() > 400) _v.set(0, 0, 0); this.vel.lerp(_v, dampK(10, dt)); }
    }
    this._lastPos.copy(this.pos); this._hasLast = true;
    if (this.dead) this._updateDeath(dt);
    else this._airLean(dt);
    if (!this.loaded) return;
    this._updateExpression(dt);
    // the pose catches up the time of the frames it skipped (LOD2 / off-screen); everything else runs in real time
    this._poseDt += dt;
    if (full) { this._pose(Math.min(this._poseDt, 0.1)); this._writeBones(); this._poseDt = 0; }
  }

  /** setAirPose lean: the model pitches forward about the hips (the model's own transform; death / respawn reset it). */
  _airLean(dt) {
    const a = this.air, tgt = this.time - a.t < 0.4 ? a.lean : 0;
    if (a.l === 0 && tgt === 0) return;
    a.l += (tgt - a.l) * dampK(3.5, dt);
    if (tgt === 0 && a.l < 1e-3) a.l = 0;
    const hp = 0.55 * this.preset.height * this.scale, m = this.model;
    m.rotation.x = a.l;                                   // order YXZ: x pitches in the model frame (+ = toward its face)
    m.position.set(0, hp * (1 - Math.cos(a.l)), hp * Math.sin(a.l));
    this.airLean = a.l;
    this._worldDirty = true;
  }

  _updateDeath(dt) {
    const d = this.dead;
    d.t += dt;
    const k = clamp(d.t / 0.95, 0, 1), e = k * k * (3 - 2 * k) * k;            // accelerating fall
    const bounce = d.t > 0.95 && d.t < 1.25 ? Math.sin((d.t - 0.95) / 0.3 * Math.PI) * 0.035 : 0;
    const th = (HALF_PI - 0.05) * e - bounce;
    this.model.rotation.x = th * d.fz; this.model.rotation.z = -th * d.fx;
    this.model.position.y = 0.11 * e * this.scale;
    if (d.fade && d.t > 1.7) {
      this.fade = clamp(1 - (d.t - 1.7) / 1.3, 0, 1);
      this.uniforms.uFade.value = this.fade;
      if (this.fade <= 0.001) this._applyVisibility();
    }
    this._worldDirty = true;
  }

  _updateExpression(dt) {
    const tgt = this.exprTgt, cur = this.exprCur, hold = this.exprHold;
    // automatic blinking
    this.blinkT -= dt;
    if (this.blinkT <= 0) { this.blinkT = 2.2 + Math.random() * 4; this.blink = 0.16; }
    let auto = 0;
    if (this.blink > 0) { this.blink -= dt; const u = 1 - Math.max(0, this.blink) / 0.16; auto = u < 0.4 ? u / 0.4 : 1 - (u - 0.4) / 0.6; }
    if (this.dead) auto = Math.max(auto, clamp(this.dead.t / 0.5, 0, 1));
    for (let i = 0; i < tgt.length; i++) {
      if (hold[i] > 0) { hold[i] -= dt; if (hold[i] <= 0) tgt[i] = 0; }
      const want = i < 2 ? Math.max(tgt[i], auto) : tgt[i];
      cur[i] += (want - cur[i]) * dampK(i < 2 ? 40 : 12, dt);
    }
    const l0 = this.meshes.lod0;
    if (l0 && this.lod === 0) for (const m of l0) { const inf = m.morphTargetInfluences; if (inf) for (let i = 0; i < inf.length && i < cur.length; i++) inf[i] = cur[i] < 0.004 ? 0 : cur[i]; }
  }

  _pose(dt) {
    const A = this.asset, P = this.pose, lq = P.lq, I = A.idx, s = this.scale;
    lq.set(A.idleQ);
    P.hip[0] = P.hip[1] = P.hip[2] = 0;
    const dead = this.dead, alive = !dead;
    // ---------------- locomotion
    const sy = Math.sin(this.yaw), cy = Math.cos(this.yaw);
    const vf = (-sy * this.vel.x - cy * this.vel.z) / s, vl = -(cy * this.vel.x - sy * this.vel.z) / s;   // forward, left (model units)
    // airborne (setAirPose): seat / glide weights; the legs are posed after the FK below, no gait meanwhile
    const air = this.air, airOn = alive && this.time - air.t < 0.4;
    air.ws += ((airOn && air.ride ? 1 : 0) - air.ws) * dampK(6, dt);
    air.wg += ((airOn && !air.ride ? 1 : 0) - air.wg) * dampK(4, dt);
    const aw = Math.min(1, air.ws + air.wg);
    const speed = alive ? Math.hypot(vf, vl) * (1 - aw) : 0;
    const ang = Math.atan2(vl, vf);
    if (speed > 0.25) { if (!this.backward && Math.abs(ang) > 2.15) this.backward = true; else if (this.backward && Math.abs(ang) < 1.85) this.backward = false; }
    let twT = 0;
    if (speed > 0.25) twT = this.backward ? clamp(wrapPi(ang - Math.PI), -0.8, 0.8) : clamp(ang, -1.05, 1.05);
    this.twist += (twT - this.twist) * dampK(7, dt);
    this.model.rotation.y = Math.PI + this.twist;
    this.wMove += (smooth((speed - 0.06) / 0.45) - this.wMove) * dampK(9, dt);
    const runT = this.backward ? Math.min(0.3, smooth((speed - 2.0) / 1.6)) : smooth((speed - 1.9) / 1.5);
    this.wRun += (runT - this.wRun) * dampK(6, dt);
    const clips = A.clips;
    if (clips && this.wMove > 0.003) {
      const walk = clips.walk, run = clips.run;
      const stride = lerp(walk.speed * walk.duration, run.speed * run.duration, this.wRun);
      const cps = clamp(speed / stride, 0.45, 2.4);
      this.phase += cps * dt * (this.backward ? -1 : 1);
      this.phase -= Math.floor(this.phase);
      const ch = sampleClip(walk, this.phase, _tq, _th);
      if (this.wRun > 0.01) {
        sampleClip(run, this.phase, _tq2, _th2);
        for (let c = 0; c < ch; c++) qnlerp(_tq, c * 4, _tq, c * 4, _tq2, c * 4, this.wRun);
        _th[0] = lerp(_th[0], _th2[0], this.wRun); _th[1] = lerp(_th[1], _th2[1], this.wRun); _th[2] = lerp(_th[2], _th2[2], this.wRun);
      }
      const w = this.wMove, bones = walk.bones;
      for (let c = 0; c < ch; c++) { const b = bones[c] * 4; qnlerp(lq, b, lq, b, _tq, c * 4, w); }
      P.hip[0] = _th[0] * w; P.hip[1] = _th[1] * w; P.hip[2] = _th[2] * w;
    } else if (!clips && this.wMove > 0.003) {
      // procedural fallback gait (no clip data): leg / arm swing
      this.phase += clamp(speed / 1.5, 0.5, 2.2) * dt; this.phase -= Math.floor(this.phase);
      const sw = Math.sin(this.phase * Math.PI * 2) * 0.5 * this.wMove;
      for (let si = 0; si < 2; si++) {
        const S = A.side[SIDES[si]], k = SIDE_SGN[si];
        qaxis(_a, 0, 1, 0, 0, -sw * k); qmul(lq, S.iUpLeg * 4, _a, 0, lq, S.iUpLeg * 4);
        qaxis(_a, 0, 1, 0, 0, Math.max(0, sw * k) * 1.2); qmul(lq, S.iLeg * 4, _a, 0, lq, S.iLeg * 4);
        qaxis(_a, 0, 1, 0, 0, sw * k * 0.7); qmul(lq, S.iArm * 4, _a, 0, lq, S.iArm * 4);
      }
      P.hip[1] = -Math.abs(Math.cos(this.phase * Math.PI * 2)) * 0.02 * this.wMove;
    }
    // counter-rotate the spine so the chest keeps facing the avatar's yaw while the legs follow the motion
    if (Math.abs(this.twist) > 0.003) {
      qaxis(_a, 0, 0, 1, 0, -this.twist / 3);
      qmul(lq, I.Spine * 4, _a, 0, lq, I.Spine * 4); qmul(lq, I.Spine1 * 4, _a, 0, lq, I.Spine1 * 4); qmul(lq, I.Spine2 * 4, _a, 0, lq, I.Spine2 * 4);
    }
    // ---------------- breathing, idle sway, flinch
    const t = this.time, idle = 1 - this.wMove;
    const br = Math.sin(t * 1.55 + this.seed * 6);
    qaxis(_a, 0, 1, 0, 0, br * 0.014 - 0.01); qmul(lq, I.Spine2 * 4, lq, I.Spine2 * 4, _a, 0);
    if (idle > 0.01 && alive) {
      const sw = Math.sin(t * 0.43 + this.seed * 9) * idle;
      P.hip[0] += sw * 0.008; P.hip[1] += -Math.abs(sw) * 0.002;
      qaxis(_a, 0, 0, 0, 1, sw * 0.012); qmul(lq, I.Spine * 4, lq, I.Spine * 4, _a, 0);
      qaxis(_a, 0, 0, 0, 1, -sw * 0.012); qmul(lq, I.Spine1 * 4, lq, I.Spine1 * 4, _a, 0);
    }
    const fl = this.flinch;
    fl.vx += (-fl.x * 90 - fl.vx * 11) * dt; fl.vz += (-fl.z * 90 - fl.vz * 11) * dt;
    fl.x = clamp(fl.x + fl.vx * dt, -0.6, 0.6); fl.z = clamp(fl.z + fl.vz * dt, -0.6, 0.6);
    if (Math.abs(fl.x) + Math.abs(fl.z) > 0.002) {
      qaxis(_a, 0, 1, 0, 0, fl.x * 0.6); qaxis(_b, 0, 0, 0, 1, fl.z * 0.6); qmul(_a, 0, _a, 0, _b, 0);
      qmul(lq, I.Spine1 * 4, lq, I.Spine1 * 4, _a, 0);
      qnlerp(_b, 0, _IDENT, 0, _a, 0, 0.6); qmul(lq, I.Neck * 4, lq, I.Neck * 4, _b, 0);
      P.hip[2] += fl.x * 0.05; P.hip[0] += -fl.z * 0.05;
    }
    // ---------------- death: limp body
    let drop = 0, leanX = 0, leanZ = 0;
    if (dead) {
      const k = clamp(dead.t / 0.8, 0, 1);
      drop = Math.sin(k * Math.PI) * 0.16 * A.hipHeight;
      qaxis(_a, 0, 1, 0, 0, 0.25 * k); qmul(lq, I.Spine1 * 4, lq, I.Spine1 * 4, _a, 0);
      qaxis(_a, 0, 1, 0, 0, -0.35 * k); qmul(lq, I.Neck * 4, lq, I.Neck * 4, _a, 0);
      for (let si = 0; si < 2; si++) { const S = A.side[SIDES[si]], sg = SIDE_SGN[si]; qaxis(_a, 0, 0, 0, 1, sg * 0.5 * k); qmul(lq, S.iArm * 4, _a, 0, lq, S.iArm * 4); }
    }
    P.fk();
    if (aw > 0.003) this._airLegs(air);
    // ---------------- tracked head position (remote VR players): crouch + lean, feet stay planted
    const hT = this.headT;
    const headOn = alive && hT.on && this.time - hT.t < 0.5;
    hT.w += ((headOn ? 1 : 0) - hT.w) * dampK(8, dt);
    if (headOn) {
      this._toModel(hT.pos, _p);
      const hb = I.Head;
      _p2[0] = A.eyeMid[0] - A.head[hb * 3]; _p2[1] = A.eyeMid[1] - A.head[hb * 3 + 1]; _p2[2] = A.eyeMid[2] - A.head[hb * 3 + 2];
      qrot(_p2, 0, P.wq, hb * 4, _p2, 0);
      const ex = P.wp[hb * 3] + _p2[0], ey = P.wp[hb * 3 + 1] + _p2[1], ez = P.wp[hb * 3 + 2] + _p2[2];
      hT.drop += (clamp(ey - _p[1], -0.05, A.hipHeight * 0.62) - hT.drop) * dampK(12, dt);
      hT.leanX += (clamp(_p[0] - ex, -0.3, 0.3) - hT.leanX) * dampK(10, dt);
      hT.leanZ += (clamp(_p[2] - ez, -0.3, 0.4) - hT.leanZ) * dampK(10, dt);
    }
    if (hT.w > 0.01) { drop += hT.drop * hT.w; leanX = hT.leanX * hT.w; leanZ = hT.leanZ * hT.w; }
    if (drop > 0.002 || Math.abs(leanX) + Math.abs(leanZ) > 0.004) {
      for (let k = 0; k < 2; k++) {
        const S = A.side[SIDES[k]];
        _ankle[k][0] = P.wp[S.iFoot * 3]; _ankle[k][1] = P.wp[S.iFoot * 3 + 1]; _ankle[k][2] = P.wp[S.iFoot * 3 + 2];
        qcopy(_footQ[k], 0, P.wq, S.iFoot * 4);
      }
      P.hip[1] -= drop; P.hip[2] -= drop * 0.18;
      if (Math.abs(leanX) + Math.abs(leanZ) > 0.004) {
        qaxis(_a, 0, 1, 0, 0, Math.atan2(leanZ + drop * 0.35, 0.5)); qaxis(_b, 0, 0, 0, 1, -Math.atan2(leanX, 0.5)); qmul(_a, 0, _a, 0, _b, 0);
        qmul(lq, I.Spine * 4, lq, I.Spine * 4, _a, 0);
      }
      P.fk();
      for (let k = 0; k < 2; k++) legIK(P, A.side[SIDES[k]], _ankle[k], _footQ[k], _knee);
    }
    // ---------------- head: tracked orientation or look-at; eyes
    const lk = this.look;
    let yawT = 0, pitchT = 0;
    const lookOn = alive && lk.on && this.time - lk.t < 0.6;
    if (lookOn) {
      this._toModel(lk.point, _p);
      const hb = I.Head * 3;
      const dx = _p[0] - P.wp[hb], dy = _p[1] - (P.wp[hb + 1] + 0.07), dz = _p[2] - P.wp[hb + 2];
      yawT = clamp(wrapPi(Math.atan2(dx, dz) + this.twist), -1.25, 1.25);
      pitchT = clamp(Math.atan2(dy, Math.hypot(dx, dz) || 1e-3), -0.7, 0.7);
    }
    const kL = dampK(7, dt);
    lk.yaw += (yawT * 0.72 - lk.yaw) * kL; lk.pitch += (pitchT * 0.7 - lk.pitch) * kL;
    lk.sacT -= dt;
    if (lk.sacT <= 0) { lk.sacT = 0.6 + Math.random() * 2.2; lk.sacX = (Math.random() - 0.5) * (lookOn ? 0.04 : 0.22); lk.sacY = (Math.random() - 0.5) * (lookOn ? 0.03 : 0.1); }
    const eyT = clamp(yawT - lk.yaw + lk.sacX, -0.5, 0.5), epT = clamp(pitchT - lk.pitch + lk.sacY, -0.32, 0.32);
    lk.eyeYaw += (eyT - lk.eyeYaw) * dampK(22, dt); lk.eyePitch += (epT - lk.eyePitch) * dampK(22, dt);
    if (headOn && hT.hasQuat) {
      // head bone world rotation = tracked orientation (camera looks along -Z, the head bone along +Z)
      _q.copy(hT.quat);
      this._quatToModel(_q, _a);
      qaxis(_b, 0, 0, 1, 0, Math.PI); qmul(_a, 0, _a, 0, _b, 0); qnorm(_a, 0);
      const ch = I.Spine2 * 4;
      // limit the turn relative to the chest
      const dotc = Math.min(1, Math.abs(_a[0] * P.wq[ch] + _a[1] * P.wq[ch + 1] + _a[2] * P.wq[ch + 2] + _a[3] * P.wq[ch + 3]));
      if (dotc < 0.72) qnlerp(_a, 0, P.wq, ch, _a, 0, 1.53 / (2 * Math.acos(dotc)));
      qnlerp(_b, 0, P.wq, ch, _a, 0, 0.45);
      P.setWorld(I.Neck, _b); P.setWorld(I.Head, _a);
    } else if (Math.abs(lk.yaw) + Math.abs(lk.pitch) > 0.002) {
      qaxis(_a, 0, 0, 1, 0, lk.yaw * 0.38); qaxis(_b, 0, 1, 0, 0, -lk.pitch * 0.35); qmul(_a, 0, _a, 0, _b, 0);
      qmul(lq, I.Neck * 4, _a, 0, lq, I.Neck * 4);
      qaxis(_a, 0, 0, 1, 0, lk.yaw * 0.62); qaxis(_b, 0, 1, 0, 0, -lk.pitch * 0.65); qmul(_a, 0, _a, 0, _b, 0);
      qmul(lq, I.Head * 4, _a, 0, lq, I.Head * 4);
    }
    qaxis(_a, 0, 0, 1, 0, lk.eyeYaw); qaxis(_b, 0, 1, 0, 0, -lk.eyePitch); qmul(_a, 0, _a, 0, _b, 0);
    qcopy(lq, I.LeftEye * 4, _a, 0); qcopy(lq, I.RightEye * 4, _a, 0);
    // jaw follows the shout / pain morphs a little (teeth and tongue ride on the jaw bone)
    P.fk(I.Neck, I.RightEye + 1);
    // ---------------- arms: explicit hand targets, else gestures
    const g = this.gest;
    if (g && g.active) { g.t += dt; if (g.t >= g.T || dead) g.active = false; }
    for (let k = 0; k < 2; k++) {
      const side = SIDES[k], H = this.hands[side], S = A.side[side], F = this.finger[side], map = this._handMap[side];
      let on = false, fingerName = F.name, fingerW = F.w;
      const armGone = this.severed.has(S.sgn > 0 ? 'upperArmL' : 'upperArmR');
      if (alive && H.on && !armGone) {
        on = true;
        this._toModel(H.pos, H.mp);
        this._quatToModel(H.quat, _a);
        // open-hand and closed-hand interpretations of the target, blended by the grip amount
        qmul(_b, 0, _a, 0, map.open, 0); qmul(_c, 0, _a, 0, map.grip, 0);
        qnlerp(H.mq, 0, _b, 0, _c, 0, F.grip);
        const gk = F.grip;
        _p2[0] = lerp(S.palmOff[0], S.gripOff[0], gk); _p2[1] = lerp(S.palmOff[1], S.gripOff[1], gk); _p2[2] = lerp(S.palmOff[2], S.gripOff[2], gk);
        qrot(_p2, 0, H.mq, 0, _p2, 0);
        H.mp[0] -= _p2[0]; H.mp[1] -= _p2[1]; H.mp[2] -= _p2[2];
      } else if (alive && g && g.active && !armGone && this._gestureTarget(g, side, S, H)) {
        on = true; fingerName = g.name === 'swing' ? 'grip' : g.name === 'throw' ? (g.t / g.T < 0.55 ? 'grip' : 'open') : 'cast'; fingerW = 1;
      }
      H.w += ((on ? 1 : 0) - H.w) * dampK(on ? 14 : 7, dt);
      if (H.w > 0.004) {
        _pole[0] = S.sgn * 0.55; _pole[1] = -0.62; _pole[2] = -0.5;
        armIK(P, S, H.mp, H.mq, _pole, H.w);
      }
      // fingers
      const tgtPose = FINGER_POSES[fingerName] || FINGER_POSES.relax, rel = FINGER_POSES.relax, kf = dampK(16, dt);
      for (let f = 0; f < 5; f++) for (let j = 0; j < 3; j++) { const want = lerp(rel.curl[f][j], tgtPose.curl[f][j], fingerW); F.cur[f * 3 + j] += (want - F.cur[f * 3 + j]) * kf; }
      F.spread += (tgtPose.spread * fingerW - F.spread) * kf;
      const gripT = (fingerName === 'grip' || fingerName === 'fist') ? fingerW : 0;
      F.grip += (gripT - F.grip) * dampK(10, dt);
      applyFingers(P, S, F.cur, F.spread);
    }
  }

  /** setAirPose legs (model space, the model faces +Z): ankle targets blended over the animated pose, leg IK. */
  _airLegs(air) {
    const P = this.pose, A = this.asset, wp = P.wp, tot = air.ws + air.wg, n = tot > 1 ? 1 / tot : 1;
    const ws = air.ws * n, wg = air.wg * n, w0 = 1 - ws - wg;
    for (let k = 0; k < 2; k++) {
      const S = A.side[SIDES[k]], h = S.iUpLeg * 3, f = S.iFoot * 3, L = S.lThigh + S.lShin, sg = S.sgn;
      // astride: ankles forward of the hips and apart; glide: together, a little behind
      _ankle[k][0] = wp[f] * w0 + (wp[h] + sg * 0.13 * L) * ws + (wp[h] + sg * 0.035 * L) * wg;
      _ankle[k][1] = wp[f + 1] * w0 + (wp[h + 1] - 0.56 * L) * ws + (wp[h + 1] - 0.96 * L) * wg;
      _ankle[k][2] = wp[f + 2] * w0 + (wp[h + 2] + 0.2 * L) * ws + (wp[h + 2] - 0.2 * L) * wg;
      qaxis(_a, 0, 1, 0, 0, 0.45 * ws + 1.0 * wg);                   // toes down
      qmul(_footQ[k], 0, _a, 0, P.wq, S.iFoot * 4);
      _pole[0] = sg * 0.45 * ws; _pole[1] = 0.1 * (1 - ws); _pole[2] = 1;
      legIK(P, S, _ankle[k], _footQ[k], _pole);
    }
  }

  /** Hand target (model space wrist position H.mp + hand rotation H.mq) of a running gesture; false if this side rests. */
  _gestureTarget(g, side, S, H) {
    const two = g.name === 'ward';
    if (!two && side !== g.side) return false;
    const A = this.asset, P = this.pose, u = g.t / g.T, pw = 0.6 + 0.4 * g.power;
    const sh = S.iArm * 3, sx = P.wp[sh], sy = P.wp[sh + 1], sz = P.wp[sh + 2], reach = (S.lArm + S.lFore) * 0.93;
    this._dirToModel(g.dir, _p);                    // aim in model space
    let ax = _p[0], ay = _p[1], az = _p[2];
    const sg = S.sgn;
    // rest point in front of the chest
    const rx = sx - sg * 0.06, ry = sy - 0.24, rz = sz + 0.2;
    let x, y, z, e;
    if (g.name === 'cast') {
      e = u < 0.3 ? -smooth(u / 0.3) * 0.25 : u < 0.5 ? -0.25 + smooth((u - 0.3) / 0.2) * 1.25 : u < 0.75 ? 1 : 1 - smooth((u - 0.75) / 0.25);
      const k = Math.max(0, e), b = Math.min(0, e);
      x = lerp(rx, sx + ax * reach * pw, k) - sg * 0.02 * b; y = lerp(ry, sy + ay * reach * pw + 0.02, k) + b * 0.05; z = lerp(rz, sz + az * reach * pw, k) + b * 0.4;
    } else if (g.name === 'throw') {
      e = u < 0.4 ? smooth(u / 0.4) : u < 0.62 ? 1 + smooth((u - 0.4) / 0.22) : 2 - smooth((u - 0.62) / 0.38) * 2;
      const back = Math.min(1, e), fw = clamp(e - 1, 0, 1);
      x = lerp(lerp(rx, sx + sg * 0.16, back), sx + ax * reach, fw); y = lerp(lerp(ry, sy + 0.28, back), sy + ay * reach + 0.05, fw); z = lerp(lerp(rz, sz - 0.2, back), sz + az * reach, fw);
      if (fw < 0.5) { ax = lerp(0, ax, fw * 2); ay = lerp(0.8, ay, fw * 2); az = lerp(0.6, az, fw * 2); }
    } else if (g.name === 'swing') {
      const a = lerp(-1.25, 1.15, smooth((u - 0.15) / 0.5)) * -sg;          // sweep across the body
      const r = reach * (0.72 + 0.2 * pw), up = lerp(0.32, -0.3, smooth((u - 0.15) / 0.5));
      // sweep around the vertical axis relative to the aim direction
      const yawA = Math.atan2(ax, az) + a;
      x = sx + Math.sin(yawA) * r; z = sz + Math.cos(yawA) * r; y = sy + up * r + ay * 0.2;
      ax = Math.sin(yawA); az = Math.cos(yawA); ay = up * 0.6;
      e = 1;
    } else {  // ward: both palms up in front of the chest
      e = u < 0.2 ? smooth(u / 0.2) : u < 0.8 ? 1 : 1 - smooth((u - 0.8) / 0.2);
      const yawA = Math.atan2(ax, az), fx = Math.sin(yawA), fz = Math.cos(yawA);
      x = lerp(rx, sx - sg * 0.07 + fx * 0.34, e); y = lerp(ry, sy + 0.02, e); z = lerp(rz, sz + fz * 0.34, e);
      ax = fx * 0.35; ay = 0.94; az = fz * 0.35;                           // fingers up, palms out
    }
    const al = Math.hypot(ax, ay, az) || 1; ax /= al; ay /= al; az /= al;
    // aim-like target frame: -Z along the aim, +Y up (or back when aiming up)
    let ux = 0, uy = 1, uz = 0;
    if (Math.abs(ay) > 0.9) { const yawA = Math.atan2(_p[0], _p[2]); ux = -Math.sin(yawA); uy = 0; uz = -Math.cos(yawA); }
    // frame X = right = up x back ; qframe(x, n) with x = -aim cross ... build from basis: Z = -aim, Y = up_perp
    const zx = -ax, zy = -ay, zz = -az;
    let xx = uy * zz - uz * zy, xy = uz * zx - ux * zz, xz = ux * zy - uy * zx;
    const xl = Math.hypot(xx, xy, xz) || 1; xx /= xl; xy /= xl; xz /= xl;
    const yx = zy * xz - zz * xy, yy = zz * xx - zx * xz, yz = zx * xy - zy * xx;
    qframe(_a, 0, xx, xy, xz, yx, yy, yz);
    const map = this._handMap[side];
    qmul(H.mq, 0, _a, 0, map.open, 0);
    _p2[0] = S.palmOff[0]; _p2[1] = S.palmOff[1]; _p2[2] = S.palmOff[2];
    qrot(_p2, 0, H.mq, 0, _p2, 0);
    H.mp[0] = x - _p2[0]; H.mp[1] = y - _p2[1]; H.mp[2] = z - _p2[2];
    void A; void e;
    return true;
  }
}

// gore G6 (closestPart)
const _w0 = new THREE.Vector3(), _w1 = new THREE.Vector3(), _wS = new THREE.Vector3(), _wT = new THREE.Vector3(), _wBest = new THREE.Vector3(), _wBestS = new THREE.Vector3();
const _sd1 = new THREE.Vector3(), _sd2 = new THREE.Vector3(), _sr = new THREE.Vector3();
/** Closest points of segments p1..q1 (-> c1) and p2..q2 (-> c2); returns their distance. */
function segSeg(p1, q1, p2, q2, c1, c2) {
  _sd1.subVectors(q1, p1); _sd2.subVectors(q2, p2); _sr.subVectors(p1, p2);
  const a = _sd1.lengthSq(), e = _sd2.lengthSq(), f = _sd2.dot(_sr);
  let s, t;
  if (a <= 1e-10 && e <= 1e-10) { s = 0; t = 0; }
  else if (a <= 1e-10) { s = 0; t = clamp(f / e, 0, 1); }
  else {
    const c = _sd1.dot(_sr);
    if (e <= 1e-10) { t = 0; s = clamp(-c / a, 0, 1); }
    else {
      const b = _sd1.dot(_sd2), den = a * e - b * b;
      s = den > 1e-12 ? clamp((b * f - c * e) / den, 0, 1) : 0;
      t = (b * s + f) / e;
      if (t < 0) { t = 0; s = clamp(-c / a, 0, 1); } else if (t > 1) { t = 1; s = clamp((b - c) / a, 0, 1); }
    }
  }
  c1.copy(p1).addScaledVector(_sd1, s); c2.copy(p2).addScaledVector(_sd2, t);
  return c1.distanceTo(c2);
}
const _IDENT = new Float32Array([0, 0, 0, 1]);
const _col = new THREE.Color();
void qmulInvA; void qrotInv; void qident;
