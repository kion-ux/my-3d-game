// ============================================================
// 三人称アクションカメラ
//  ・オービット追従 + 遅延スプリング
//  ・ロックオン時の二者フレーミング
//  ・地形/壁のめり込み回避 (レイキャストによる引き寄せ)
//  ・トラウマ式シェイク / FOV キック / インパクトナッジ
// ============================================================
import * as THREE from 'three';
import { clamp, clamp01, damp, dampAngle, lerp, wrapPI, smoothstep, tmp, wobble } from './util.js';

export class CameraRig {
  constructor(scene) {
    this.camera = new THREE.PerspectiveCamera(58, 1, 0.08, 900);
    this.scene = scene;

    // オービット状態
    this.yaw = 0;
    this.pitch = -0.13;
    this.targetYaw = 0;
    this.targetPitch = -0.13;
    this.distance = 4.4;
    this.targetDistance = 4.4;
    this.height = 1.42;

    // 追従位置 (プレイヤー腰高)
    this.focus = new THREE.Vector3();
    this.focusVel = new THREE.Vector3();
    this.smoothFocus = new THREE.Vector3();

    // ロックオン
    this.lockTarget = null;
    this.lockBlend = 0;

    // 演出
    this.trauma = 0;          // 0..1、二乗でシェイク量に反映
    this.shakeScale = 1;
    this.shakeSeed = Math.random() * 100;
    this.fovBase = 58;
    this.fovKick = 0;         // 加算 FOV
    this.fovKickVel = 0;
    this.nudge = new THREE.Vector3();   // インパクト時の一瞬のズレ
    this.roll = 0;
    this.targetRoll = 0;
    this.tiltFromMove = 0;

    // 衝突回避
    this.ray = new THREE.Raycaster();
    this.ray.far = 12;
    this.colliders = [];
    this._camDist = this.distance;

    // 内部
    this._t = 0;
    this._offsetRight = 0.34;      // 肩越しオフセット
    this._prevFocus = new THREE.Vector3();
    this.enabled = true;
  }

  setAspect(w, h) {
    this.camera.aspect = w / h;
    this.camera.updateProjectionMatrix();
  }

  reset(pos, yaw = 0) {
    this.yaw = this.targetYaw = yaw;
    this.pitch = this.targetPitch = -0.14;
    this.focus.copy(pos); this.smoothFocus.copy(pos);
    this._prevFocus.copy(pos);
    this.lockTarget = null; this.lockBlend = 0;
    this.trauma = 0; this.fovKick = 0; this.roll = this.targetRoll = 0;
  }

  addLook(dYaw, dPitch) {
    if (this.lockTarget) {
      // ロックオン中は微調整のみ
      this.targetYaw += dYaw * 0.25;
      this.targetPitch = clamp(this.targetPitch + dPitch * 0.4, -0.85, 0.55);
      return;
    }
    this.targetYaw += dYaw;
    this.targetPitch = clamp(this.targetPitch + dPitch, -1.15, 0.92);
  }

  /** 画面揺れを加える (0..1) */
  shake(amount) { this.trauma = clamp01(this.trauma + amount); }
  /** FOV を一瞬広げる (ダッシュ・大技) */
  kickFov(amount) { this.fovKickVel += amount; }
  /** 被弾/斬撃時の瞬間的なカメラずらし */
  impulse(dir, amount) {
    this.nudge.addScaledVector(dir, amount);
  }
  setRoll(r) { this.targetRoll = r; }

  setLockTarget(t) { this.lockTarget = t; }

  update(dt, player, opts = {}) {
    this._t += dt;
    const timeScale = opts.timeScale ?? 1;

    // --- 追従点: 腰より少し上、移動方向に少し先行 ---
    const p = player.root.position;
    tmp.v1.set(p.x, p.y + this.height, p.z);
    if (player.velocity) {
      tmp.v1.x += clamp(player.velocity.x, -6, 6) * 0.07;
      tmp.v1.z += clamp(player.velocity.z, -6, 6) * 0.07;
      tmp.v1.y += clamp(player.velocity.y, -8, 8) * 0.028;
    }
    this.focus.copy(tmp.v1);
    const fl = player.grounded ? 13 : 8.5;
    this.smoothFocus.x = damp(this.smoothFocus.x, this.focus.x, fl, dt);
    this.smoothFocus.y = damp(this.smoothFocus.y, this.focus.y, player.grounded ? 9 : 6, dt);
    this.smoothFocus.z = damp(this.smoothFocus.z, this.focus.z, fl, dt);

    // --- ロックオン: プレイヤーと敵の中間を向く ---
    const hasLock = !!(this.lockTarget && this.lockTarget.alive !== false);
    this.lockBlend = damp(this.lockBlend, hasLock ? 1 : 0, 7, dt);
    if (hasLock) {
      const tp = this.lockTarget.root.position;
      const dx = tp.x - p.x, dz = tp.z - p.z;
      const dist = Math.hypot(dx, dz);
      const desiredYaw = Math.atan2(dx, dz) + Math.PI;
      this.targetYaw = this.yaw + wrapPI(desiredYaw - this.yaw);
      // 敵が高い/低い位置なら見下ろし/見上げ
      const dy = (tp.y + (this.lockTarget.eyeHeight ?? 1.1)) - (p.y + this.height);
      const wantPitch = clamp(-0.1 + Math.atan2(dy, Math.max(1.2, dist)) * 0.55, -0.72, 0.42);
      this.targetPitch = damp(this.targetPitch, wantPitch, 4.5, dt);
      // 距離に応じて引く
      this.targetDistance = clamp(3.9 + dist * 0.30, 4.0, 8.6);
      // 敵側に寄せたフレーミング
      const mid = tmp.v2.set(p.x + dx * 0.22, this.smoothFocus.y + dy * 0.16, p.z + dz * 0.22);
      this.smoothFocus.lerp(mid, this.lockBlend * 0.55);
    } else {
      this.targetDistance = 4.4 + (opts.distanceBias ?? 0);
    }
    if (opts.distanceOverride) this.targetDistance = opts.distanceOverride;

    // --- 角度スプリング ---
    const rot = hasLock ? 11 : 16;
    this.yaw = dampAngle(this.yaw, this.targetYaw, rot, dt);
    this.pitch = damp(this.pitch, this.targetPitch, 13, dt);
    this.distance = damp(this.distance, this.targetDistance, 5.5, dt);

    // --- FOV: 速度 + キック ---
    const speed = player.velocity ? Math.hypot(player.velocity.x, player.velocity.z) : 0;
    const speedFov = smoothstep((speed - 5.5) / 9) * 9;
    this.fovKick = damp(this.fovKick, 0, 6.5, dt);
    this.fovKick += this.fovKickVel * dt * 26;
    this.fovKickVel = damp(this.fovKickVel, 0, 12, dt);
    const targetFov = this.fovBase + speedFov + this.fovKick + (opts.fovBias ?? 0);
    this.camera.fov = damp(this.camera.fov, targetFov, 9, dt);
    this.camera.updateProjectionMatrix();

    // --- 位置計算 ---
    const cp = Math.cos(this.pitch), sp = Math.sin(this.pitch);
    const dirX = Math.sin(this.yaw) * cp, dirZ = Math.cos(this.yaw) * cp, dirY = -sp;
    // カメラは focus の後ろ側
    const want = tmp.v3.set(
      this.smoothFocus.x + dirX * this.distance,
      this.smoothFocus.y - dirY * this.distance + 0.16,
      this.smoothFocus.z + dirZ * this.distance
    );
    // 肩越しオフセット
    const rightX = Math.cos(this.yaw), rightZ = -Math.sin(this.yaw);
    const shoulder = this._offsetRight * (1 - this.lockBlend * 0.35);
    want.x += rightX * shoulder; want.z += rightZ * shoulder;

    // --- 遮蔽回避 ---
    let dist = this.distance;
    if (this.colliders.length) {
      tmp.v4.copy(want).sub(this.smoothFocus);
      const len = tmp.v4.length();
      tmp.v4.divideScalar(len || 1);
      this.ray.set(this.smoothFocus, tmp.v4);
      this.ray.far = len + 0.35;
      const hits = this.ray.intersectObjects(this.colliders, true);
      if (hits.length) {
        const d = Math.max(0.85, hits[0].distance - 0.32);
        if (d < len) {
          want.copy(this.smoothFocus).addScaledVector(tmp.v4, d);
          dist = d;
        }
      }
    }
    this._camDist = damp(this._camDist, dist, 18, dt);

    // --- シェイク (トラウマ二乗) ---
    this.trauma = Math.max(0, this.trauma - dt * 1.55);
    const sh = this.trauma * this.trauma * this.shakeScale;
    if (sh > 0.0002) {
      const t = this._t * 34;
      want.x += wobble(t, this.shakeSeed) * sh * 0.55;
      want.y += wobble(t, this.shakeSeed + 17) * sh * 0.45;
      want.z += wobble(t, this.shakeSeed + 41) * sh * 0.55;
    }

    // --- ナッジ減衰 ---
    want.add(this.nudge);
    this.nudge.multiplyScalar(Math.exp(-dt * 11));

    this.camera.position.copy(want);

    // --- 注視 ---
    tmp.v5.copy(this.smoothFocus);
    tmp.v5.y += 0.08;
    if (sh > 0.0002) {
      tmp.v5.x += wobble(this._t * 27, this.shakeSeed + 5) * sh * 0.3;
      tmp.v5.y += wobble(this._t * 31, this.shakeSeed + 9) * sh * 0.26;
    }
    this.camera.lookAt(tmp.v5);

    // --- ロール (ダッシュ時の傾き + 演出) ---
    const strafe = opts.strafe ?? 0;
    this.tiltFromMove = damp(this.tiltFromMove, -strafe * 0.045, 6, dt);
    this.roll = damp(this.roll, this.targetRoll + this.tiltFromMove, 8, dt);
    if (Math.abs(this.roll) > 1e-4) this.camera.rotateZ(this.roll);

    this.camera.updateMatrixWorld();
  }

  /** ワールド座標 -> 画面 NDC(0..1) */
  worldToScreen(v3, out) {
    tmp.v6.copy(v3).project(this.camera);
    out.x = (tmp.v6.x * 0.5 + 0.5);
    out.y = (-tmp.v6.y * 0.5 + 0.5);
    out.z = tmp.v6.z;
    return out;
  }

  /** カメラ基準の水平前方 / 右方向 */
  basis(outFwd, outRight) {
    outFwd.set(-Math.sin(this.yaw), 0, -Math.cos(this.yaw));
    outRight.set(Math.cos(this.yaw), 0, -Math.sin(this.yaw));
    return this;
  }
}
