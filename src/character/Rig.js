// ============================================================
// 人型リグ (骨格)
//   ・ワールド静止姿勢で骨を定義し、ローカル変換へ変換
//   ・髪 / 羽織 / 帯 の揺れ骨 (スプリング) を内蔵
//   身長 1.78m / 8頭身寄りの引き締まった青年体型。正面は +Z。
// ============================================================
import * as THREE from 'three';
import { clamp, clamp01, damp, lerp, tmp } from '../core/util.js';

/** 骨の定義: pos はワールド静止位置 */
export const SKELETON_DEF = [
  // ── 体幹 ──
  { name: 'hips', parent: null, pos: [0, 0.965, 0] },
  { name: 'spine', parent: 'hips', pos: [0, 1.085, -0.005] },
  { name: 'chest', parent: 'spine', pos: [0, 1.235, 0.005] },
  { name: 'upperChest', parent: 'chest', pos: [0, 1.375, 0.010] },
  { name: 'neck', parent: 'upperChest', pos: [0, 1.505, -0.012] },
  { name: 'head', parent: 'neck', pos: [0, 1.585, 0.012] },
  { name: 'headTop', parent: 'head', pos: [0, 1.775, 0.005] },
  // ── 顔 (表情用) ──
  { name: 'jaw', parent: 'head', pos: [0, 1.610, 0.020] },
  { name: 'eyeL', parent: 'head', pos: [0.0248, 1.6585, 0.0742] },
  { name: 'eyeR', parent: 'head', pos: [-0.0248, 1.6585, 0.0742] },
  { name: 'lidUL', parent: 'head', pos: [0.0248, 1.6585, 0.0742] },
  { name: 'lidLL', parent: 'head', pos: [0.0248, 1.6585, 0.0742] },
  { name: 'lidUR', parent: 'head', pos: [-0.0248, 1.6585, 0.0742] },
  { name: 'lidLR', parent: 'head', pos: [-0.0248, 1.6585, 0.0742] },
  // ── 左腕 (刀の柄頭側) ──
  { name: 'shoulderL', parent: 'upperChest', pos: [0.045, 1.455, 0.004] },
  { name: 'upperArmL', parent: 'shoulderL', pos: [0.172, 1.442, 0.002] },
  { name: 'lowerArmL', parent: 'upperArmL', pos: [0.215, 1.180, -0.012] },
  { name: 'handL', parent: 'lowerArmL', pos: [0.243, 0.945, 0.020] },
  { name: 'fingersL', parent: 'handL', pos: [0.250, 0.856, 0.036] },
  { name: 'thumbL', parent: 'handL', pos: [0.212, 0.892, 0.056] },
  // ── 右腕 (利き手) ──
  { name: 'shoulderR', parent: 'upperChest', pos: [-0.045, 1.455, 0.004] },
  { name: 'upperArmR', parent: 'shoulderR', pos: [-0.172, 1.442, 0.002] },
  { name: 'lowerArmR', parent: 'upperArmR', pos: [-0.215, 1.180, -0.012] },
  { name: 'handR', parent: 'lowerArmR', pos: [-0.243, 0.945, 0.020] },
  { name: 'fingersR', parent: 'handR', pos: [-0.250, 0.856, 0.036] },
  { name: 'thumbR', parent: 'handR', pos: [-0.212, 0.892, 0.056] },
  { name: 'weaponR', parent: 'handR', pos: [-0.243, 0.905, 0.030] },   // 武器取り付け
  // ── 左脚 ──
  { name: 'thighL', parent: 'hips', pos: [0.094, 0.918, 0.002] },
  { name: 'shinL', parent: 'thighL', pos: [0.100, 0.500, 0.010] },
  { name: 'footL', parent: 'shinL', pos: [0.104, 0.088, -0.018] },
  { name: 'toeL', parent: 'footL', pos: [0.104, 0.028, 0.104] },
  // ── 右脚 ──
  { name: 'thighR', parent: 'hips', pos: [-0.094, 0.918, 0.002] },
  { name: 'shinR', parent: 'thighR', pos: [-0.100, 0.500, 0.010] },
  { name: 'footR', parent: 'shinR', pos: [-0.104, 0.088, -0.018] },
  { name: 'toeR', parent: 'footR', pos: [-0.104, 0.028, 0.104] },
  // ── 髪 (後ろで括った束) ──
  { name: 'hairRoot', parent: 'head', pos: [0, 1.712, -0.070] },
  { name: 'hair1', parent: 'hairRoot', pos: [0, 1.640, -0.140] },
  { name: 'hair2', parent: 'hair1', pos: [0, 1.545, -0.178] },
  { name: 'hair3', parent: 'hair2', pos: [0, 1.440, -0.190] },
  // ── 前髪 (左右の房) ──
  { name: 'bangL', parent: 'head', pos: [0.058, 1.706, 0.058] },
  { name: 'bangL2', parent: 'bangL', pos: [0.070, 1.618, 0.084] },
  { name: 'bangR', parent: 'head', pos: [-0.058, 1.706, 0.058] },
  { name: 'bangR2', parent: 'bangR', pos: [-0.070, 1.618, 0.084] },
  // ── 羽織の裾 (前2・後2・脇2) ──
  { name: 'coatFL', parent: 'hips', pos: [0.150, 0.940, 0.108] },
  { name: 'coatFL2', parent: 'coatFL', pos: [0.166, 0.700, 0.122] },
  { name: 'coatFR', parent: 'hips', pos: [-0.150, 0.940, 0.108] },
  { name: 'coatFR2', parent: 'coatFR', pos: [-0.166, 0.700, 0.122] },
  { name: 'coatBL', parent: 'hips', pos: [0.140, 0.940, -0.126] },
  { name: 'coatBL2', parent: 'coatBL', pos: [0.156, 0.690, -0.150] },
  { name: 'coatBR', parent: 'hips', pos: [-0.140, 0.940, -0.126] },
  { name: 'coatBR2', parent: 'coatBR', pos: [-0.156, 0.690, -0.150] },
  // ── 帯の結び (後ろ) ──
  { name: 'obiKnot', parent: 'hips', pos: [0, 1.020, -0.150] },
  // ── 鞘 (左腰・帯差し) ──
  { name: 'saya', parent: 'hips', pos: [0.115, 0.985, -0.045] },
];

export class Rig {
  constructor(def = SKELETON_DEF, scale = 1) {
    this.def = def;
    this.scale = scale;
    this.names = def.map((d) => d.name);
    this.index = new Map(this.names.map((n, i) => [n, i]));
    this.rest = new Map();     // name -> ワールド静止位置 (Vector3)
    this.bones = [];

    for (const d of def) this.rest.set(d.name, new THREE.Vector3(d.pos[0] * scale, d.pos[1] * scale, d.pos[2] * scale));

    // 骨生成 (ローカル位置 = ワールド差分。静止姿勢では回転なし)
    for (const d of def) {
      const b = new THREE.Bone();
      b.name = d.name;
      const w = this.rest.get(d.name);
      if (d.parent) {
        const pw = this.rest.get(d.parent);
        b.position.set(w.x - pw.x, w.y - pw.y, w.z - pw.z);
      } else b.position.copy(w);
      this.bones.push(b);
    }
    for (let i = 0; i < def.length; i++) {
      const d = def[i];
      if (d.parent) this.bones[this.index.get(d.parent)].add(this.bones[i]);
    }
    this.root = this.bones[0];
    this.root.updateMatrixWorld(true);
    this.skeleton = new THREE.Skeleton(this.bones);
    // バインド姿勢を記録
    this.restQuat = this.bones.map((b) => b.quaternion.clone());
    this.restPos = this.bones.map((b) => b.position.clone());
  }

  i(name) {
    const v = this.index.get(name);
    if (v === undefined) throw new Error('unknown bone: ' + name);
    return v;
  }
  bone(name) { return this.bones[this.i(name)]; }
  restOf(name) { return this.rest.get(name); }
  /** 骨 a→b の静止方向・長さ */
  restDir(a, b) { return this.rest.get(b).clone().sub(this.rest.get(a)); }
  restLen(a, b) { return this.rest.get(b).distanceTo(this.rest.get(a)); }

  /** 静止姿勢に戻す */
  resetPose() {
    for (let i = 0; i < this.bones.length; i++) {
      this.bones[i].quaternion.copy(this.restQuat[i]);
      this.bones[i].position.copy(this.restPos[i]);
      this.bones[i].scale.set(1, 1, 1);
    }
  }
}

// ────────────────────────────────────────────────
// 揺れ骨 (スプリング)  — 髪・羽織・帯
//   親のワールド運動に追従しつつ慣性で遅れる
// ────────────────────────────────────────────────
export class SpringChain {
  constructor(rig, boneNames, opts = {}) {
    this.rig = rig;
    this.bones = boneNames.map((n) => rig.bone(n));
    this.stiffness = opts.stiffness ?? 22;
    this.damping = opts.damping ?? 5.2;
    this.gravity = opts.gravity ?? -1.6;
    this.inertia = opts.inertia ?? 1.0;
    this.maxAngle = opts.maxAngle ?? 1.15;
    this.windScale = opts.windScale ?? 1;
    // 各骨の静止ローカル方向と長さ
    this.restDirs = [];
    this.lengths = [];
    for (let i = 0; i < this.bones.length; i++) {
      const b = this.bones[i];
      const child = this.bones[i + 1];
      const len = child ? child.position.length() : (opts.tipLength ?? 0.10);
      this.lengths.push(len);
      this.restDirs.push(child ? child.position.clone().normalize() : new THREE.Vector3(0, -1, 0));
    }
    // 状態: 各節点のワールド位置と速度
    this.pts = this.bones.map(() => new THREE.Vector3());
    this.vel = this.bones.map(() => new THREE.Vector3());
    this.inited = false;
    this._q = new THREE.Quaternion();
    this._m = new THREE.Matrix4();
  }

  reset() { this.inited = false; }

  update(dt, wind = null, extAccel = null) {
    if (dt <= 0) return;
    dt = Math.min(dt, 1 / 30);
    const bones = this.bones;
    bones[0].parent?.updateMatrixWorld(true);

    for (let i = 0; i < bones.length; i++) {
      const b = bones[i];
      const parent = i === 0 ? b.parent : bones[i - 1];
      parent.updateMatrixWorld(false);
      // 親のワールド回転・位置
      const pw = tmp.v1.setFromMatrixPosition(i === 0 ? b.matrixWorld : bones[i - 1].matrixWorld);
      // 静止方向をワールドへ
      const pq = tmp.q1.setFromRotationMatrix(
        tmp.m1.extractRotation(i === 0 ? (b.parent?.matrixWorld ?? b.matrixWorld) : bones[i - 1].matrixWorld));
      const restW = tmp.v2.copy(this.restDirs[i]).applyQuaternion(pq).normalize();
      const anchor = i === 0 ? tmp.v3.setFromMatrixPosition(b.matrixWorld) : this.pts[i - 1];
      const target = tmp.v4.copy(anchor).addScaledVector(restW, this.lengths[i]);

      if (!this.inited) { this.pts[i].copy(target); this.vel[i].set(0, 0, 0); continue; }

      const p = this.pts[i], v = this.vel[i];
      // ばね + 減衰 + 重力 + 風 + 外部加速度
      v.addScaledVector(tmp.v5.copy(target).sub(p), this.stiffness * dt);
      v.multiplyScalar(Math.exp(-this.damping * dt));
      v.y += this.gravity * dt;
      if (wind) v.addScaledVector(wind, dt * this.windScale);
      if (extAccel) v.addScaledVector(extAccel, dt * this.inertia);
      p.addScaledVector(v, dt);
      // 長さ拘束
      tmp.v5.copy(p).sub(anchor);
      const len = tmp.v5.length() || 1e-6;
      tmp.v5.divideScalar(len);
      // 角度制限
      const cosLim = Math.cos(this.maxAngle);
      if (tmp.v5.dot(restW) < cosLim) {
        // restW から maxAngle 以内へ引き戻す
        const axis = tmp.v6.crossVectors(restW, tmp.v5);
        if (axis.lengthSq() > 1e-10) {
          axis.normalize();
          tmp.v5.copy(restW).applyAxisAngle(axis, this.maxAngle);
        } else tmp.v5.copy(restW);
      }
      p.copy(anchor).addScaledVector(tmp.v5, this.lengths[i]);

      // ワールド方向 → 骨のローカル回転
      const parentWorldQ = tmp.q2.setFromRotationMatrix(
        this._m.extractRotation(i === 0 ? (b.parent?.matrixWorld ?? new THREE.Matrix4()) : bones[i - 1].matrixWorld));
      const localDir = tmp.v6.copy(tmp.v5).applyQuaternion(parentWorldQ.invert());
      this._q.setFromUnitVectors(this.restDirs[i], localDir.normalize());
      b.quaternion.copy(this._q);
      b.updateMatrixWorld(true);
    }
    this.inited = true;
  }
}

/** 複数チェーンをまとめて更新 */
export class SpringSystem {
  constructor() { this.chains = []; this.wind = new THREE.Vector3(); this.accel = new THREE.Vector3(); this._prevVel = new THREE.Vector3(); }
  add(chain) { this.chains.push(chain); return chain; }
  reset() { this.chains.forEach((c) => c.reset()); }
  /** ownerVelocity から慣性加速度を推定して各チェーンに与える */
  update(dt, ownerVelocity, windTime = 0, windStrength = 0.35) {
    if (dt <= 0) return;
    if (ownerVelocity) {
      this.accel.copy(this._prevVel).sub(ownerVelocity).multiplyScalar(1 / Math.max(dt, 1e-4));
      this.accel.clampLength(0, 45);
      this._prevVel.copy(ownerVelocity);
    }
    const w = this.wind;
    w.set(
      Math.sin(windTime * 0.9) * 0.6 + Math.sin(windTime * 2.3) * 0.25,
      Math.sin(windTime * 1.7 + 1.2) * 0.2,
      Math.cos(windTime * 0.7) * 0.6 + Math.cos(windTime * 1.9) * 0.2
    ).multiplyScalar(windStrength);
    for (const c of this.chains) c.update(dt, w, this.accel);
  }
}
