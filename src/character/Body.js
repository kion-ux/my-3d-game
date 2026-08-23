// ============================================================
// 人体・衣装ジオメトリ生成
//   リグの静止姿勢に沿って、頭・胴・四肢・髪・衣服を組み上げる。
//   すべてスキンウェイト付きで生成されるので、そのまま SkinnedMesh になる。
// ============================================================
import * as THREE from 'three';
import {
  loft, chainRings, frames, deform, bulge, blob, ridge, taper, twist, mergeGeos,
  assignBone, smoothNormals, ribbon, patch, ensureOutward, bake, M, bw,
} from './MeshLab.js';
import { HEAD, FACE, surfacePoint, surfaceOffset } from './FaceArt.js';
import { clamp, clamp01, lerp, smoothstep, TAU, makeNoise2D, makeRNG } from '../core/util.js';

const V = (x, y, z) => new THREE.Vector3(x, y, z);
const FRONT = V(0, 0, 1), LEFT = V(1, 0, 0), UP = V(0, 1, 0);

/** 体型プリセット */
export const BODY = {
  hero: {
    neckR: [0.052, 0.062],
    shoulderW: 0.213, chestW: 0.168, chestD: 0.108,
    waistW: 0.130, waistD: 0.090,
    hipW: 0.150, hipD: 0.106,
    armR: { deltoid: 0.061, bicep: 0.049, elbow: 0.042, forearm: 0.049, wrist: 0.029 },
    legR: { hip: 0.098, thigh: 0.090, knee: 0.061, calf: 0.070, ankle: 0.040 },
    muscle: 1.0, headScale: 1.0, bulk: 1.0,
  },
  lean: {   // 素早い刺客型
    neckR: [0.046, 0.054], shoulderW: 0.192, chestW: 0.150, chestD: 0.094,
    waistW: 0.116, waistD: 0.082, hipW: 0.136, hipD: 0.096,
    armR: { deltoid: 0.052, bicep: 0.042, elbow: 0.036, forearm: 0.042, wrist: 0.026 },
    legR: { hip: 0.086, thigh: 0.078, knee: 0.054, calf: 0.061, ankle: 0.035 },
    muscle: 0.7, headScale: 0.98, bulk: 0.88,
  },
  brute: {  // 重量型
    neckR: [0.072, 0.086], shoulderW: 0.268, chestW: 0.212, chestD: 0.140,
    waistW: 0.178, waistD: 0.126, hipW: 0.190, hipD: 0.136,
    armR: { deltoid: 0.086, bicep: 0.074, elbow: 0.058, forearm: 0.070, wrist: 0.040 },
    legR: { hip: 0.126, thigh: 0.118, knee: 0.078, calf: 0.092, ankle: 0.050 },
    muscle: 1.5, headScale: 1.04, bulk: 1.32,
  },
};

// ────────────────────────────────────────────────
// 頭部
// ────────────────────────────────────────────────
export function buildHead(rig, cfg = {}) {
  const s = cfg.headScale ?? 1;
  const g = new THREE.SphereGeometry(HEAD.radius, 56, 42);
  const C = V(...HEAD.center);
  const SC = HEAD.scale;
  const R = HEAD.radius;

  // ── 頭蓋の基本形 ──
  deform(g, (v) => {
    v.x *= SC[0]; v.y *= SC[1]; v.z *= SC[2];
    const nx = v.x / (R * SC[0]), ny = v.y / (R * SC[1]), nz = v.z / (R * SC[2]);
    // 後頭部を後ろへ張り出させつつ、やや平らに
    if (nz < 0) v.z *= lerp(1.0, 1.05, -nz);
    // 頭頂を抑える
    if (ny > 0.45) v.y *= lerp(1, 0.955, (ny - 0.45) / 0.55);
    // 下半分: 顎へ向けて絞る
    if (ny < 0.10) {
      const t = clamp01((0.10 - ny) / 1.10);
      v.x *= lerp(1, 0.46, Math.pow(t, 1.30));
      v.z = v.z * lerp(1, 0.78, Math.pow(t, 1.45)) + lerp(0, 0.024, Math.pow(t, 1.55));
      v.y *= lerp(1, 1.015, t);
    }
    // 頬骨帯を少し広く / こめかみを削る
    if (ny > -0.15 && ny < 0.55) v.x *= lerp(1, 1.030, Math.sin(clamp01((ny + 0.15) / 0.70) * Math.PI));
    if (ny > 0.28 && Math.abs(nx) > 0.52) v.x *= lerp(1, 0.945, smoothstep((Math.abs(nx) - 0.52) / 0.48) * smoothstep((ny - 0.28) / 0.5));
    v.add(C);
  }, false);

  const F = FACE;
  const EY = F.eyeY;
  /** 表面座標 (x,y) → 3D 点。d を指定すると法線方向にオフセット */
  const SP = (x, y, d = 0) => (d ? surfaceOffset(x, y, d) : surfacePoint(x, y));

  // ── 眉弓 ──
  ridge(g, [
    SP(-0.050, F.browY - 0.004), SP(-0.028, F.browY), SP(0, F.browY - 0.004),
    SP(0.028, F.browY), SP(0.050, F.browY - 0.004),
  ], [0.028, 0.016, 0.038], 0.0072, FRONT, 1.5);

  // ── 眼窩 ──
  for (const sd of [1, -1]) {
    blob(g, SP(sd * 0.028, EY + 0.004), [0.030, 0.021, 0.040], -0.0132, FRONT, 1.25);
    blob(g, SP(sd * 0.013, EY + 0.007), [0.013, 0.015, 0.028], -0.0056, FRONT, 1.3);
  }

  // ── 鼻 ──
  blob(g, SP(0, EY + 0.016), [0.012, 0.010, 0.028], -0.0044, FRONT, 1.4);              // 鼻根
  ridge(g, [
    SP(0, EY + 0.012), SP(0, EY - 0.008), SP(0, F.noseTipY + 0.010), SP(0, F.noseTipY),
  ], [0.0105, 0.028, 0.024], [0.0068, 0.0130, 0.0190, 0.0196], FRONT, 1.25);
  blob(g, SP(0, F.noseTipY - 0.002, 0.014), [0.012, 0.010, 0.020], 0.0056, V(0, -0.35, 1).normalize(), 1.3);
  for (const sd of [1, -1]) {
    blob(g, SP(sd * 0.0125, F.noseBaseY + 0.002, 0.006), [0.0100, 0.0086, 0.018], 0.0074, V(sd * 0.60, -0.12, 0.79).normalize(), 1.3);
    blob(g, SP(sd * 0.0195, F.noseBaseY + 0.002), [0.0058, 0.0072, 0.013], -0.0028, FRONT, 1.3);
  }
  blob(g, SP(0, F.noseBaseY - 0.006), [0.0072, 0.0085, 0.016], -0.0026, FRONT, 1.4);   // 人中

  // ── 口 ──
  ridge(g, [SP(-0.020, F.mouthY + 0.005), SP(0, F.mouthY + 0.006), SP(0.020, F.mouthY + 0.005)],
        [0.013, 0.0080, 0.018], 0.0042, FRONT, 1.4);
  ridge(g, [SP(-0.018, F.mouthY - 0.008), SP(0, F.mouthY - 0.009), SP(0.018, F.mouthY - 0.008)],
        [0.013, 0.0100, 0.018], 0.0050, FRONT, 1.4);
  ridge(g, [SP(-0.023, F.mouthY), SP(0, F.mouthY), SP(0.023, F.mouthY)],
        [0.0075, 0.0030, 0.013], -0.0022, FRONT, 1.5);
  blob(g, SP(0, F.mouthY - 0.019), [0.019, 0.0095, 0.018], -0.0026, FRONT, 1.4);

  // ── 頬・顎 ──
  for (const sd of [1, -1]) {
    blob(g, SP(sd * 0.048, EY - 0.012), [0.028, 0.020, 0.038], 0.0068, null, 1.5);
    blob(g, SP(sd * 0.042, EY - 0.048), [0.023, 0.021, 0.032], -0.0056, null, 1.4);
    blob(g, SP(sd * 0.050, EY - 0.070, -0.030), [0.025, 0.025, 0.028], 0.0042, null, 1.5);
    blob(g, SP(sd * 0.027, EY - 0.056), [0.015, 0.019, 0.022], 0.0024, FRONT, 1.4);
  }
  blob(g, SP(0, F.chinY + 0.008), [0.022, 0.017, 0.028], 0.0070, V(0, -0.30, 1).normalize(), 1.4);
  blob(g, SP(0, EY + 0.048), [0.042, 0.030, 0.044], 0.0030, FRONT, 1.6);
  blob(g, [0, EY + 0.024, HEAD.center[2] - 0.088], [0.055, 0.052, 0.038], 0.0048, null, 1.7);
  blob(g, [0, EY - 0.078, HEAD.center[2] - 0.068], [0.033, 0.026, 0.028], -0.0036, null, 1.5);

  if (s !== 1) deform(g, (v) => { v.sub(C).multiplyScalar(s).add(C); }, false);
  smoothNormals(g, 1);
  assignBone(g, rig.i('head'));

  // 顎まわりを jaw ボーンへ
  const jawI = rig.i('jaw'), headI = rig.i('head');
  const pos = g.attributes.position, si = g.attributes.skinIndex, sw = g.attributes.skinWeight;
  for (let i = 0; i < pos.count; i++) {
    const y = pos.getY(i), z = pos.getZ(i);
    const below = clamp01((EY - 0.040 - y) / 0.066);
    const front = clamp01((z + 0.02) / 0.09);
    const w = Math.pow(below, 1.6) * front * 0.80;
    if (w > 0.01) {
      si.setX(i, headI); si.setY(i, jawI);
      sw.setX(i, 1 - w); sw.setY(i, w);
    }
  }
  si.needsUpdate = true; sw.needsUpdate = true;
  return g;
}

/** 耳 */
export function buildEars(rig, cfg = {}) {
  const s = cfg.headScale ?? 1;
  const parts = [];
  for (const side of [1, -1]) {
    const g = new THREE.SphereGeometry(0.0225, 16, 14);
    deform(g, (v) => {
      v.x *= 0.24; v.y *= 1.18; v.z *= 0.66;
      // 耳たぶへ向かって細く
      const t = clamp01((0.5 - v.y / 0.028) );
      v.z *= lerp(1, 0.72, t);
      // 前縁を薄く
      if (v.z > 0) v.x *= lerp(1, 0.55, clamp01(v.z / 0.018));
    }, false);
    // 耳介のくぼみ
    bulge(g, V(side * 0.006, 0.002, 0.000), 0.016, -0.0055, V(side, 0, 0), 1.4);
    bulge(g, V(side * 0.008, 0.008, -0.006), 0.010, -0.0030, V(side, 0, 0), 1.3);
    const m = new THREE.Matrix4()
      .makeTranslation(side * 0.0705 * s, HEAD.center[1] - 0.006, -0.008)
      .multiply(new THREE.Matrix4().makeRotationY(side * 0.24))
      .multiply(new THREE.Matrix4().makeRotationZ(-side * 0.13))
      .multiply(new THREE.Matrix4().makeRotationX(0.10));
    g.applyMatrix4(m);
    smoothNormals(g);
    assignBone(g, rig.i('head'));
    parts.push(g);
  }
  return mergeGeos(parts);
}

/** 首 */
export function buildNeck(rig, cfg) {
  const c = cfg.neckR;
  const rings = chainRings([
    { p: [0, 1.395, 0.004], r: [c[1] * 1.35, c[1] * 1.20], bone: rig.i('upperChest') },
    { p: [0, 1.470, -0.004], r: [c[1], c[1] * 0.96], bone: rig.i('neck') },
    { p: [0, 1.545, 0.006], r: [c[0] * 1.02, c[0] * 1.0], bone: rig.i('head') },
    { p: [0, 1.585, 0.014], r: [c[0] * 1.16, c[0] * 1.20], bone: rig.i('head') },
  ], { subdiv: 3, blend: 0.42, up: FRONT });
  // 胸鎖乳突筋の張り
  for (const r of rings) {
    r.shape = (ang, t) => {
      const front = Math.cos(ang);        // N=+Z(前)
      const scm = Math.exp(-Math.pow((Math.abs(Math.sin(ang)) - 0.72) / 0.30, 2));
      return { r: 1 + scm * 0.10 * (1 - t) + Math.max(0, front) * 0.03 };
    };
  }
  const g = loft({ rings, radial: 16 });
  ensureOutward(g, V(0, 1.49, 0));
  return g;
}

// ────────────────────────────────────────────────
// 胴体
// ────────────────────────────────────────────────
/** 胴体の断面プロファイル (衣装と共有) */
export function torsoProfile(rig, cfg) {
  const hipsI = rig.i('hips'), spineI = rig.i('spine'), chestI = rig.i('chest'), upperI = rig.i('upperChest');
  return [
    { y: 0.845, w: cfg.hipW * 0.88, d: cfg.hipD * 0.88, b: [[hipsI, 1]] },
    { y: 0.925, w: cfg.hipW, d: cfg.hipD, b: [[hipsI, 1]] },
    { y: 0.985, w: cfg.hipW * 0.95, d: cfg.hipD * 0.97, b: [[hipsI, 0.86], [spineI, 0.14]] },
    { y: 1.045, w: cfg.waistW * 1.04, d: cfg.waistD * 1.04, b: [[hipsI, 0.42], [spineI, 0.58]] },
    { y: 1.100, w: cfg.waistW, d: cfg.waistD, b: [[spineI, 0.92], [chestI, 0.08]] },
    { y: 1.160, w: cfg.waistW * 1.10, d: cfg.waistD * 1.10, b: [[spineI, 0.55], [chestI, 0.45]] },
    { y: 1.225, w: cfg.chestW * 0.94, d: cfg.chestD * 0.94, b: [[chestI, 0.90], [upperI, 0.10]] },
    { y: 1.290, w: cfg.chestW, d: cfg.chestD, b: [[chestI, 0.62], [upperI, 0.38]] },
    { y: 1.350, w: cfg.chestW * 1.02, d: cfg.chestD * 0.98, b: [[chestI, 0.28], [upperI, 0.72]] },
    { y: 1.410, w: cfg.chestW * 1.00, d: cfg.chestD * 0.88, b: [[upperI, 1]] },
    { y: 1.455, w: cfg.chestW * 0.86, d: cfg.chestD * 0.76, b: [[upperI, 1]] },
    { y: 1.492, w: cfg.chestW * 0.58, d: cfg.chestD * 0.58, b: [[upperI, 1]] },
  ];
}

/** 筋肉起伏の形状関数 (高さ比 gt と角度 ang から半径倍率) */
export function torsoShape(m) {
  return (ang, gt) => {
    const cf = Math.cos(ang);       // +1=前 -1=後
    const sf = Math.sin(ang);       // +1=左 -1=右
    let r = 1;
    r *= 1 + (cf < 0 ? -Math.abs(cf) * 0.055 : 0);
    if (gt > 0.12 && gt < 0.52 && cf > 0.3) r += Math.sin(gt * 46) * 0.010 * m * cf;
    if (gt > 0.60 && gt < 0.88) {
      const pec = Math.exp(-Math.pow((Math.abs(sf) - 0.42) / 0.42, 2)) * Math.max(0, cf);
      r += pec * 0.13 * m * Math.sin((gt - 0.60) / 0.28 * Math.PI);
    }
    if (gt > 0.45 && gt < 0.86) {
      const lat = Math.exp(-Math.pow((Math.abs(sf) - 0.94) / 0.28, 2));
      r += lat * 0.11 * m * smoothstep((gt - 0.45) / 0.30);
    }
    if (gt > 0.86) {
      const trap = Math.exp(-Math.pow((Math.abs(sf) - 0.55) / 0.55, 2));
      r += trap * 0.20 * m * smoothstep((gt - 0.86) / 0.14);
    }
    if (gt > 0.88 && cf > 0.2) r -= 0.05 * smoothstep((gt - 0.88) / 0.12) * cf;
    if (gt > 0.30 && gt < 0.55 && cf < -0.2) r -= 0.03 * -cf;
    return r;
  };
}

/**
 * 高さ y と角度 ang から胴体表面の点・ボーンウェイトを返すサンプラ。
 * ang: 0=前(+Z) π/2=左(+X) π=後 3π/2=右
 */
export function torsoSampler(rig, cfg, inflate = 0) {
  const prof = torsoProfile(rig, cfg);
  const shape = torsoShape(cfg.muscle);
  const yMin = prof[0].y, yMax = prof[prof.length - 1].y;
  const at = (y) => {
    const yy = clamp(y, yMin, yMax);
    let i = 0;
    while (i < prof.length - 2 && prof[i + 1].y < yy) i++;
    const a = prof[i], b = prof[i + 1];
    const t = clamp01((yy - a.y) / (b.y - a.y));
    return { w: lerp(a.w, b.w, t) + inflate, d: lerp(a.d, b.d, t) + inflate, b: t < 0.5 ? a.b : b.b, gt: (yy - yMin) / (yMax - yMin) };
  };
  const fn = (y, ang, extra = 0) => {
    const s = at(y);
    const k = shape(ang, s.gt);
    const rz = s.d * k + extra;   // 前後方向 (cos)
    const rx = s.w * k + extra;   // 左右方向 (sin)
    return new THREE.Vector3(Math.sin(ang) * rx, y, Math.cos(ang) * rz);
  };
  fn.bones = (y) => at(y).b;
  fn.radii = (y) => { const s = at(y); return { w: s.w, d: s.d, gt: s.gt }; };
  fn.yMin = yMin; fn.yMax = yMax;
  return fn;
}

export function buildTorso(rig, cfg, opts = {}) {
  const { inflate = 0 } = opts;
  const prof = torsoProfile(rig, cfg);
  const shape = torsoShape(cfg.muscle);
  const yMin = prof[0].y, yMax = prof[prof.length - 1].y;
  const rings = [];
  const SUB = 2;
  for (let i = 0; i < prof.length; i++) {
    const a = prof[i];
    const nx = prof[Math.min(prof.length - 1, i + 1)];
    const steps = i === prof.length - 1 ? 1 : SUB;
    for (let k = 0; k < steps; k++) {
      const t = k / SUB;
      const y = lerp(a.y, nx.y, t);
      const gt = (y - yMin) / (yMax - yMin);
      rings.push({
        P: V(0, y, 0), N: FRONT.clone(), B: LEFT.clone(), T: UP.clone(),
        rx: lerp(a.d, nx.d, t) + inflate, rz: lerp(a.w, nx.w, t) + inflate,
        bones: t < 0.5 ? a.b : nx.b,
        shape: (ang) => ({ r: shape(ang, gt) }),
      });
    }
  }
  const g = loft({ rings, radial: 22, capStart: true, capEnd: false, uvScaleV: 2.2 });
  ensureOutward(g, V(0, 1.15, 0));
  smoothNormals(g);
  return g;
}

// ────────────────────────────────────────────────
// 腕
// ────────────────────────────────────────────────
export function buildArm(rig, cfg, side /* 1=左 -1=右 */, opts = {}) {
  const S = side;
  const L = S > 0 ? 'L' : 'R';
  const a = cfg.armR;
  const m = cfg.muscle;
  const inflate = opts.inflate ?? 0;
  const from = opts.from ?? 'shoulder';    // 'shoulder' | 'elbow'
  const shoulder = rig.restOf('upperArmL').clone(); shoulder.x *= S;
  const elbow = rig.restOf('lowerArmL').clone(); elbow.x *= S;
  const wrist = rig.restOf('handL').clone(); wrist.x *= S;

  const bU = rig.i('upperArm' + L), bLo = rig.i('lowerArm' + L), bH = rig.i('hand' + L), bS = rig.i('shoulder' + L);

  const joints = [];
  if (from === 'shoulder') {
    joints.push(
      { p: [S * (cfg.shoulderW * 0.52), shoulder.y + 0.040, shoulder.z], r: [a.deltoid * 1.02 + inflate, a.deltoid * 1.04 + inflate], bone: bS },
      { p: [shoulder.x, shoulder.y, shoulder.z], r: [a.deltoid + inflate, a.deltoid * 1.02 + inflate], bone: bU },
      { p: [lerp(shoulder.x, elbow.x, 0.42), lerp(shoulder.y, elbow.y, 0.42), lerp(shoulder.z, elbow.z, 0.42)], r: [a.bicep * (0.94 + 0.14 * m) + inflate, a.bicep * (1.0 + 0.10 * m) + inflate], bone: bU },
    );
  } else {
    joints.push({ p: [lerp(shoulder.x, elbow.x, 0.62), lerp(shoulder.y, elbow.y, 0.62), lerp(shoulder.z, elbow.z, 0.62)], r: [a.bicep * 0.96 + inflate, a.bicep + inflate], bone: bU });
  }
  joints.push(
    { p: [elbow.x, elbow.y, elbow.z], r: [a.elbow + inflate, a.elbow * 1.06 + inflate], bone: bLo },
    { p: [lerp(elbow.x, wrist.x, 0.28), lerp(elbow.y, wrist.y, 0.28), lerp(elbow.z, wrist.z, 0.28)], r: [a.forearm * (0.96 + 0.10 * m) + inflate, a.forearm * (1.0 + 0.08 * m) + inflate], bone: bLo },
    { p: [lerp(elbow.x, wrist.x, 0.72), lerp(elbow.y, wrist.y, 0.72), lerp(elbow.z, wrist.z, 0.72)], r: [a.wrist * 1.32 + inflate, a.wrist * 1.24 + inflate], bone: bLo },
    { p: [wrist.x, wrist.y, wrist.z], r: [a.wrist * 1.06 + inflate, a.wrist * 0.92 + inflate], bone: bH },
  );

  const rings = chainRings(joints, { subdiv: 3, blend: 0.36, up: FRONT });
  // 三角筋・上腕二頭筋の非対称な盛り上がり
  const n = rings.length;
  rings.forEach((r, i) => {
    const t = i / (n - 1);
    r.shape = (ang, _t) => {
      const cf = Math.cos(ang), sf = Math.sin(ang);
      let k = 1;
      if (from === 'shoulder') {
        // 三角筋
        k += Math.exp(-Math.pow((t - 0.10) / 0.13, 2)) * 0.14 * m * (0.6 + 0.4 * Math.max(0, -sf * S));
        // 上腕二頭筋 (前側)
        k += Math.exp(-Math.pow((t - 0.30) / 0.14, 2)) * 0.13 * m * Math.max(0, cf);
        // 上腕三頭筋 (後側)
        k += Math.exp(-Math.pow((t - 0.28) / 0.16, 2)) * 0.09 * m * Math.max(0, -cf);
      }
      // 前腕の腕橈骨筋
      k += Math.exp(-Math.pow((t - 0.62) / 0.12, 2)) * 0.10 * m * (0.5 + 0.5 * Math.max(0, cf));
      return { r: k };
    };
  });
  const g = loft({ rings, radial: 14, capStart: from !== 'shoulder', uvScaleV: 2.6 });
  ensureOutward(g, V(S * 0.2, 1.15, 0));
  smoothNormals(g);
  return g;
}

// ────────────────────────────────────────────────
// 手 (握り気味)
// ────────────────────────────────────────────────
export function buildHand(rig, cfg, side) {
  const S = side;
  const L = S > 0 ? 'L' : 'R';
  const bH = rig.i('hand' + L), bF = rig.i('fingers' + L), bT = rig.i('thumb' + L);
  const wrist = rig.restOf('hand' + L).clone();
  const parts = [];
  const sc = cfg.bulk ?? 1;

  // 掌: 丸みのある箱
  const palm = new THREE.BoxGeometry(0.030 * sc, 0.088 * sc, 0.062 * sc, 3, 5, 4);
  deform(palm, (v) => {
    // 角を丸める
    const r = 0.42;
    v.x *= 1 - Math.pow(Math.abs(v.y) / (0.044 * sc), 3) * r * 0.5;
    v.z *= 1 - Math.pow(Math.abs(v.y) / (0.044 * sc), 3) * r * 0.32;
    v.x *= 1 - Math.pow(Math.abs(v.z) / (0.031 * sc), 3) * 0.22;
    // 掌側をわずかにへこませる (S>0 は左手: 掌は -X 側)
    v.x += -S * Math.exp(-Math.pow(v.y / (0.026 * sc), 2)) * Math.exp(-Math.pow(v.z / (0.022 * sc), 2)) * 0.004;
  }, false);
  palm.applyMatrix4(new THREE.Matrix4().makeTranslation(wrist.x + S * 0.002, wrist.y - 0.042 * sc, wrist.z + 0.008));
  parts.push(assignBone(palm, bH, (v) => {
    const t = clamp01((wrist.y - 0.014 - v.y) / 0.058);
    return bw(bH, bF, t * 0.55);
  }));

  // 指 4本 (中手骨から握り込む)
  const fingerZ = [0.028, 0.010, -0.008, -0.024];
  const fingerLen = [0.052, 0.058, 0.054, 0.044];
  for (let f = 0; f < 4; f++) {
    const z0 = wrist.z + fingerZ[f] * sc + 0.010;
    const y0 = wrist.y - 0.082 * sc;
    const len = fingerLen[f] * sc;
    // 握り込むカーブ: 下→前→上 (掌側へ)
    const joints = [
      { p: [wrist.x + S * 0.001, y0 + 0.012, z0], r: 0.0098 * sc, bone: bF },
      { p: [wrist.x - S * 0.004, y0 - len * 0.42, z0 + 0.006], r: 0.0092 * sc, bone: bF },
      { p: [wrist.x - S * 0.016, y0 - len * 0.72, z0 + 0.012], r: 0.0082 * sc, bone: bF },
      { p: [wrist.x - S * 0.030, y0 - len * 0.80, z0 + 0.016], r: 0.0068 * sc, bone: bF },
      { p: [wrist.x - S * 0.040, y0 - len * 0.66, z0 + 0.019], r: 0.0055 * sc, bone: bF },
    ];
    const rings = chainRings(joints, { subdiv: 2, blend: 0.3, up: FRONT });
    const g = loft({ rings, radial: 8, capStart: true, capEnd: true });
    ensureOutward(g, V(wrist.x, y0 - len * 0.4, z0));
    parts.push(g);
  }
  // 親指
  {
    const joints = [
      { p: [wrist.x + S * 0.004, wrist.y - 0.040 * sc, wrist.z + 0.030 * sc], r: 0.0125 * sc, bone: bH },
      { p: [wrist.x - S * 0.008, wrist.y - 0.060 * sc, wrist.z + 0.048 * sc], r: 0.0108 * sc, bone: bT },
      { p: [wrist.x - S * 0.026, wrist.y - 0.070 * sc, wrist.z + 0.052 * sc], r: 0.0090 * sc, bone: bT },
      { p: [wrist.x - S * 0.042, wrist.y - 0.070 * sc, wrist.z + 0.044 * sc], r: 0.0072 * sc, bone: bT },
    ];
    const rings = chainRings(joints, { subdiv: 2, blend: 0.3, up: FRONT });
    const g = loft({ rings, radial: 8, capStart: true, capEnd: true });
    ensureOutward(g, V(wrist.x, wrist.y - 0.055 * sc, wrist.z + 0.04));
    parts.push(g);
  }
  const g = mergeGeos(parts);
  smoothNormals(g);
  return g;
}

// ────────────────────────────────────────────────
// 脚
// ────────────────────────────────────────────────
export function buildLeg(rig, cfg, side, opts = {}) {
  const S = side;
  const L = S > 0 ? 'L' : 'R';
  const r = cfg.legR;
  const m = cfg.muscle;
  const inflate = opts.inflate ?? 0;
  const hip = rig.restOf('thighL').clone(); hip.x *= S;
  const knee = rig.restOf('shinL').clone(); knee.x *= S;
  const ankle = rig.restOf('footL').clone(); ankle.x *= S;
  const bT = rig.i('thigh' + L), bS = rig.i('shin' + L), bF = rig.i('foot' + L), bHip = rig.i('hips');

  const joints = [
    { p: [hip.x, hip.y + 0.052, hip.z], r: [r.hip * 1.02 + inflate, r.hip * 1.06 + inflate], bone: bHip },
    { p: [hip.x, hip.y, hip.z], r: [r.thigh + inflate, r.thigh * 1.04 + inflate], bone: bT },
    { p: [lerp(hip.x, knee.x, 0.42), lerp(hip.y, knee.y, 0.42), lerp(hip.z, knee.z, 0.42)], r: [r.thigh * 0.90 + inflate, r.thigh * 0.94 + inflate], bone: bT },
    { p: [knee.x, knee.y + 0.020, knee.z], r: [r.knee * 1.12 + inflate, r.knee * 1.14 + inflate], bone: bT },
    { p: [knee.x, knee.y - 0.014, knee.z + 0.004], r: [r.knee + inflate, r.knee * 1.02 + inflate], bone: bS },
    { p: [lerp(knee.x, ankle.x, 0.30), lerp(knee.y, ankle.y, 0.30), lerp(knee.z, ankle.z, 0.30) + 0.008], r: [r.calf * 0.96 + inflate, r.calf * 1.04 + inflate], bone: bS },
    { p: [lerp(knee.x, ankle.x, 0.72), lerp(knee.y, ankle.y, 0.72), lerp(knee.z, ankle.z, 0.72)], r: [r.ankle * 1.32 + inflate, r.ankle * 1.30 + inflate], bone: bS },
    { p: [ankle.x, ankle.y + 0.020, ankle.z], r: [r.ankle * 1.10 + inflate, r.ankle * 1.06 + inflate], bone: bF },
  ];
  const rings = chainRings(joints, { subdiv: 3, blend: 0.36, up: FRONT });
  const n = rings.length;
  rings.forEach((rr, i) => {
    const t = i / (n - 1);
    rr.shape = (ang) => {
      const cf = Math.cos(ang), sf = Math.sin(ang);
      let k = 1;
      // 大腿四頭筋 (前)
      k += Math.exp(-Math.pow((t - 0.30) / 0.18, 2)) * 0.10 * m * Math.max(0, cf);
      // ハムストリング (後)
      k += Math.exp(-Math.pow((t - 0.26) / 0.18, 2)) * 0.08 * m * Math.max(0, -cf);
      // 腸脛靭帯 (外側)
      k += Math.exp(-Math.pow((t - 0.32) / 0.22, 2)) * 0.05 * m * Math.max(0, sf * S);
      // 腓腹筋 (ふくらはぎ)
      k += Math.exp(-Math.pow((t - 0.66) / 0.10, 2)) * 0.16 * m * Math.max(0, -cf * 0.9 + 0.25);
      return { r: k };
    };
  });
  const g = loft({ rings, radial: 14, capStart: true, uvScaleV: 3.0 });
  ensureOutward(g, V(S * 0.1, 0.5, 0));
  smoothNormals(g);
  return g;
}

/** 足 (足袋/ブーツ形状) */
export function buildFoot(rig, cfg, side, opts = {}) {
  const S = side;
  const L = S > 0 ? 'L' : 'R';
  const bF = rig.i('foot' + L), bTo = rig.i('toe' + L);
  const ankle = rig.restOf('foot' + L).clone();
  const sc = (cfg.bulk ?? 1);
  const w = 0.044 * sc, len = 0.255 * sc;
  const heelZ = ankle.z - 0.072 * sc, toeZ = ankle.z + len * 0.72;
  const soleY = 0.012;

  const joints = [
    { p: [ankle.x, ankle.y + 0.052, heelZ + 0.030], r: [0.043 * sc, 0.040 * sc], bone: bF },
    { p: [ankle.x, ankle.y + 0.014, heelZ + 0.014], r: [0.046 * sc, 0.044 * sc], bone: bF },
    { p: [ankle.x, soleY + 0.030, heelZ + 0.006], r: [0.042 * sc, 0.043 * sc], bone: bF },
    { p: [ankle.x, soleY + 0.026, ankle.z + 0.020], r: [0.044 * sc, 0.048 * sc], bone: bF },
    { p: [ankle.x, soleY + 0.022, ankle.z + 0.072 * sc], r: [0.040 * sc, 0.050 * sc], bone: bTo },
    { p: [ankle.x, soleY + 0.016, toeZ], r: [0.028 * sc, 0.046 * sc], bone: bTo },
    { p: [ankle.x, soleY + 0.012, toeZ + 0.022 * sc], r: [0.014 * sc, 0.032 * sc], bone: bTo },
  ];
  const rings = chainRings(joints, { subdiv: 2, blend: 0.34, up: FRONT });
  rings.forEach((r) => {
    r.shape = (ang) => {
      const cf = Math.cos(ang);
      // 底を平らに
      return { r: 1, dx: cf < -0.3 ? -(cf + 0.3) * 0.010 : 0 };
    };
  });
  const g = loft({ rings, radial: 12, capStart: true, capEnd: true });
  // 底面を平坦化
  deform(g, (v) => { if (v.y < soleY + 0.006) v.y = lerp(v.y, soleY, 0.85); }, false);
  ensureOutward(g, V(ankle.x, soleY + 0.03, ankle.z));
  smoothNormals(g);
  return g;
}

// ────────────────────────────────────────────────
// 眼球・瞼
// ────────────────────────────────────────────────
export function buildEyes(rig, cfg = {}) {
  const s = cfg.headScale ?? 1;
  const R = 0.0124 * s;
  const out = { eyes: [], lids: [] };
  // 眼の開き: 上瞼は極から 78.3°、下瞼は 112° から下 → 開口 33.7°
  const UP_TH = Math.PI * 0.435;
  const LO_TH = Math.PI * 0.622;

  for (const side of [1, -1]) {
    const name = side > 0 ? 'eyeL' : 'eyeR';
    const c = rig.restOf(name);
    // 眼球
    const g = new THREE.SphereGeometry(R, 24, 18);
    deform(g, (v) => {
      const fz = v.z / R;
      if (fz > 0.52) v.multiplyScalar(1 + (fz - 0.52) * 0.13);   // 角膜の張り出し
    }, true);
    const uv = g.attributes.uv, pos = g.attributes.position;
    for (let i = 0; i < pos.count; i++) {
      const x = pos.getX(i) / R, y = pos.getY(i) / R;
      uv.setXY(i, 0.5 + x * 0.52, 0.5 + y * 0.52);
    }
    uv.needsUpdate = true;
    // 目尻がわずかに上がる傾き
    g.applyMatrix4(new THREE.Matrix4().makeRotationZ(side * 0.06));
    g.applyMatrix4(new THREE.Matrix4().makeTranslation(c.x, c.y, c.z));
    assignBone(g, rig.i(name));
    out.eyes.push(g);

    // 瞼 (球殻の一部)
    for (const upper of [true, false]) {
      const bone = rig.i((upper ? 'lidU' : 'lidL') + (side > 0 ? 'L' : 'R'));
      const th0 = upper ? 0 : LO_TH;
      const thLen = upper ? UP_TH : Math.PI - LO_TH;
      const lg = new THREE.SphereGeometry(R * 1.13, 24, 12, 0, TAU, th0, thLen);
      deform(lg, (v) => {
        // 顔面に馴染むよう横に広く、前後に少し薄く
        v.x *= 1.22; v.z *= 1.04; v.y *= 1.02;
        // 縁を薄く鋭く
        const ny = v.y / (R * 1.13);
        const edge = upper ? clamp01(1 - Math.abs(ny - Math.cos(UP_TH)) / 0.30)
                           : clamp01(1 - Math.abs(ny - Math.cos(LO_TH)) / 0.30);
        v.z *= 1 + edge * 0.05;
      }, true);
      // 目尻の上がりに合わせて傾ける
      lg.applyMatrix4(new THREE.Matrix4().makeRotationZ(side * (upper ? 0.13 : 0.07)));
      lg.applyMatrix4(new THREE.Matrix4().makeTranslation(c.x, c.y, c.z));
      assignBone(lg, bone);
      out.lids.push(lg);
    }
  }
  return { eyes: mergeGeos(out.eyes), lids: mergeGeos(out.lids) };
}

// ────────────────────────────────────────────────
// 髪
// ────────────────────────────────────────────────
export function buildHair(rig, cfg = {}) {
  const {
    ponytail = true, bangs = true, sideLocks = true, seed = 7,
    capExpand = 0.0060, tailLen = 1.0, bangCount = 13, bangDrop = 1.0,
  } = cfg;
  const s = cfg.headScale ?? 1;
  const rng = makeRNG(seed);
  const parts = [];      // アルファ抜きのカード
  const capParts = [];   // 不透明の頭皮
  const headI = rig.i('head');
  const C = V(...HEAD.center);
  const R = HEAD.radius, SC = HEAD.scale;
  const F = FACE;

  /** 球面座標 → 頭皮の点。phi: 0=前(+Z), π/2=左(+X) */
  const scalp = (theta, phi, expand = capExpand) => {
    const rr = R + expand;
    return V(
      C.x + rr * Math.sin(theta) * Math.sin(phi) * SC[0],
      C.y + rr * Math.cos(theta) * SC[1],
      C.z + rr * Math.sin(theta) * Math.cos(phi) * SC[2]
    );
  };
  /** 方位ごとの生え際 (theta の下限) */
  const hairlineTheta = (phi) => {
    const a = Math.atan2(Math.sin(phi), Math.cos(phi));   // -π..π  0=前
    const f = Math.abs(a) / Math.PI;                      // 0=前 1=後
    // 前: 額の生え際 / 横: もみあげ / 後ろ: うなじ
    let th;
    if (f < 0.30) {
      // 前面: M 字の生え際
      const m = Math.abs(a) / (Math.PI * 0.30);           // 0=正面 1=こめかみ
      th = lerp(1.030, 1.235, Math.pow(m, 1.4)) - Math.exp(-Math.pow((m - 0.72) / 0.24, 2)) * 0.085;
    } else if (f < 0.62) {
      const m = (f - 0.30) / 0.32;
      th = lerp(1.235, 1.500, smoothstep(m));
    } else {
      const m = (f - 0.62) / 0.38;
      th = lerp(1.500, 2.020, smoothstep(m));
    }
    return th;
  };

  // ── 頭皮キャップ ──
  {
    const COLS = 108, ROWS = 20;
    const g = patch({
      rows: ROWS, cols: COLS,
      fn: (u, t, out) => {
        const phi = u * TAU;
        const th = lerp(0.001, hairlineTheta(phi), Math.pow(t, 0.92));
        // 毛量で少し膨らませる
        const ex = capExpand + Math.sin(t * Math.PI) * 0.0075;
        out.copy(scalp(th, phi, ex));
        return [[headI, 1]];
      },
      uvFn: (u, t) => [u * 9, t],
    });
    ensureOutward(g, C);
    smoothNormals(g);
    capParts.push(g);
  }

  // ── 前髪 ──
  if (bangs) {
    for (let i = 0; i < bangCount; i++) {
      const q = bangCount > 1 ? i / (bangCount - 1) : 0.5;
      const phi = (q - 0.5) * 1.78 + rng.range(-0.035, 0.035);   // 前面 ±51°
      const rootTh = hairlineTheta(phi) * rng.range(0.86, 0.97);
      const root = scalp(rootTh, phi, capExpand + 0.004);
      // 毛先: 眉～目のあたりまで垂れる
      const dropT = lerp(1.10, 1.38, Math.abs(q - 0.5) * 2) * bangDrop * rng.range(0.90, 1.14);
      const tipTh = rootTh * dropT;
      const tipPhi = phi * rng.range(1.02, 1.20);
      const tip = scalp(Math.min(tipTh, 1.78), tipPhi, capExpand + 0.020 + rng.range(0, 0.006));
      const mid = scalp(lerp(rootTh, Math.min(tipTh, 1.68), 0.55), lerp(phi, tipPhi, 0.6), capExpand + 0.016);
      const path = new THREE.CatmullRomCurve3([
        scalp(rootTh * 0.72, phi, capExpand + 0.002),
        root, mid, tip,
        tip.clone().add(V(Math.sin(tipPhi) * 0.004, -0.016 * bangDrop, Math.cos(tipPhi) * 0.006)),
      ]).getPoints(12);
      const sideBone = phi > 0.25 ? 'bangL' : phi < -0.25 ? 'bangR' : null;
      const b2 = sideBone ? sideBone + '2' : null;
      const wDir = V(Math.cos(tipPhi), 0, -Math.sin(tipPhi));
      parts.push(ribbon({
        path,
        widthDir: () => wDir,
        bow: (t) => 0.0085 * (1 - t * 0.55),
        widths: (t) => lerp(0.0250, 0.0075, Math.pow(t, 1.05)) * s * rng.range(0.85, 1.2),
        bones: (t) => {
          if (!sideBone || t < 0.45) return [[headI, 1]];
          const k = clamp01((t - 0.45) / 0.55);
          return k < 0.6
            ? [[headI, 1 - k * 0.85], [rig.i(sideBone), k * 0.85]]
            : [[rig.i(sideBone), 1 - (k - 0.6) / 0.4 * 0.75], [rig.i(b2), (k - 0.6) / 0.4 * 0.75]];
        },
        uvRepeat: 1, doubleSided: true,
      }));
    }
  }

  // ── 後れ毛 (もみあげ〜頬横) ──
  if (sideLocks) {
    for (const side of [1, -1]) {
      for (let k = 0; k < 3; k++) {
        const phi = side * (1.16 + k * 0.16);
        const rootTh = hairlineTheta(phi) * 0.94;
        const bone = side > 0 ? 'bangL' : 'bangR';
        const len = (0.13 + k * 0.055) * s * rng.range(0.85, 1.15);
        const root = scalp(rootTh, phi, capExpand + 0.003);
        const path = new THREE.CatmullRomCurve3([
          scalp(rootTh * 0.80, phi, capExpand),
          root,
          root.clone().add(V(side * 0.004, -len * 0.5, 0.004)),
          root.clone().add(V(side * 0.006, -len, -0.004)),
        ]).getPoints(10);
        const wDir2 = V(Math.cos(phi), 0, -Math.sin(phi));
        parts.push(ribbon({
          path,
          widthDir: () => wDir2,
          bow: (t) => 0.0040 * (1 - t * 0.5),
          widths: (t) => lerp(0.0165, 0.0045, Math.pow(t, 1.2)) * s,
          bones: (t) => (t < 0.4 ? [[headI, 1]] : [[headI, 1 - (t - 0.4) / 0.6 * 0.8], [rig.i(bone), (t - 0.4) / 0.6 * 0.8]]),
          doubleSided: true, uvRepeat: 1,
        }));
      }
    }
  }

  // ── ポニーテール ──
  if (ponytail) {
    const rootP = rig.restOf('hairRoot');
    const bones = ['hairRoot', 'hair1', 'hair2', 'hair3'].map((n) => rig.i(n));
    const restPts = ['hairRoot', 'hair1', 'hair2', 'hair3'].map((n) => rig.restOf(n).clone());
    // 束ね元
    {
      const g = new THREE.SphereGeometry(0.026 * s, 14, 12);
      deform(g, (v) => { v.z *= 1.35; v.y *= 0.85; v.x *= 0.9; }, true);
      g.applyMatrix4(new THREE.Matrix4().makeTranslation(rootP.x, rootP.y, rootP.z + 0.006));
      capParts.push(assignBone(g, headI));
    }
    const N = 8;
    for (let i = 0; i < N; i++) {
      const off = (i / (N - 1) - 0.5);
      const spread = rng.range(0.7, 1.4);
      const pts = restPts.map((p, k) => {
        const t = k / (restPts.length - 1);
        return V(
          p.x + off * 0.048 * s * (0.30 + t * spread),
          p.y + rng.range(-0.010, 0.010) * t - t * t * 0.030 * s * tailLen,
          p.z + rng.range(-0.012, 0.012) * t - t * 0.026 * s * (tailLen - 1)
        );
      });
      const last = pts[pts.length - 1].clone();
      const dir = last.clone().sub(pts[pts.length - 2]).normalize();
      pts.push(last.clone().addScaledVector(dir, 0.09 * s * tailLen));
      const path = new THREE.CatmullRomCurve3(pts).getPoints(15);
      parts.push(ribbon({
        path,
        widthDir: () => V(1, 0, 0),
        bow: (t) => 0.010 * (1 - t * 0.7),
        widths: (t) => lerp(0.028, 0.005, Math.pow(t, 1.20)) * s * lerp(1, 0.55, Math.abs(off) * 2),
        bones: (t) => {
          const f = t * (bones.length - 1);
          const i0 = Math.min(bones.length - 2, Math.floor(f));
          return bw(bones[i0], bones[i0 + 1], f - i0);
        },
        twistFn: (t) => off * 0.55 + t * 0.2,
        uvRepeat: 1, doubleSided: true,
      }));
    }
  }
  return { cap: mergeGeos(capParts), cards: mergeGeos(parts) };
}
