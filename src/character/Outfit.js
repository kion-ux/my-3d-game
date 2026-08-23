// ============================================================
// 衣装ジオメトリ
//   襦袢(下衣) / 陣羽織(袖なし長羽織) / 帯 / 野袴 / 脚絆 / 手甲
//   胴体サンプラに沿わせるので身体に自然に密着する。
// ============================================================
import * as THREE from 'three';
import {
  loft, chainRings, patch, ribbon, mergeGeos, assignBone, deform,
  smoothNormals, ensureOutward, bw,
} from './MeshLab.js';
import { torsoSampler } from './Body.js';
import { clamp, clamp01, lerp, smoothstep, TAU, makeRNG, makeNoise2D } from '../core/util.js';

const V = (x, y, z) => new THREE.Vector3(x, y, z);
const FRONT = V(0, 0, 1), LEFT = V(1, 0, 0), UP = V(0, 1, 0);

// ────────────────────────────────────────────────
// 襦袢 — 体に沿う下衣。深い V の合わせ。
// ────────────────────────────────────────────────
export function buildJuban(rig, cfg, o = {}) {
  const { inflate = 0.009, bottomY = 0.905, topY = 1.462, vDepth = 0.30, collarW = 0.055 } = o;
  const S = torsoSampler(rig, cfg, inflate);
  const parts = [];

  // 前合わせの V: 角度 ang が前方 (|ang| < vHalf) にある列は上端を下げる
  const topAt = (ang) => {
    const a = Math.atan2(Math.sin(ang), Math.cos(ang));   // -π..π (0=前)
    const f = clamp01(1 - Math.abs(a) / (Math.PI * 0.42));
    return topY - Math.pow(f, 1.25) * vDepth * (topY - bottomY) * 0.92;
  };

  const COLS = 40, ROWS = 16;
  const g = patch({
    rows: ROWS, cols: COLS,
    fn: (u, t, out) => {
      const ang = u * TAU;
      const y = lerp(bottomY, topAt(ang), t);
      const p = S(y, ang);
      out.copy(p);
      return S.bones(y);
    },
    uvFn: (u, t) => [u * 2.0, t * 1.6],
  });
  ensureOutward(g, V(0, 1.15, 0));
  parts.push(g);

  // 襟 (合わせの縁取り) — V に沿った帯
  for (const side of [1, -1]) {
    const pts = [];
    const N = 14;
    for (let i = 0; i <= N; i++) {
      const t = i / N;
      // 首の後ろ(ang=π) → 肩 → 前の V 先端(ang=0)
      const ang = side * lerp(Math.PI, 0.0, t);
      const y = lerp(topY + 0.012, topAt(0) - 0.004, Math.pow(t, 1.12));
      pts.push(S(y, ang, 0.004));
    }
    parts.push(ribbon({
      path: new THREE.CatmullRomCurve3(pts).getPoints(22),
      widths: (t) => lerp(collarW * 0.85, collarW * 0.55, t),
      bones: (t) => S.bones(lerp(topY, topAt(0), t)),
      doubleSided: true, uvRepeat: 3,
    }));
  }

  // 袖 (肘上まで)
  for (const side of [1, -1]) {
    const L = side > 0 ? 'L' : 'R';
    const a = cfg.armR;
    const sh = rig.restOf('upperArmL').clone(); sh.x *= side;
    const el = rig.restOf('lowerArmL').clone(); el.x *= side;
    const bS = rig.i('shoulder' + L), bU = rig.i('upperArm' + L), bLo = rig.i('lowerArm' + L);
    const cuffT = 0.30;   // 肘から先へどれだけ
    const joints = [
      { p: [side * cfg.shoulderW * 0.42, sh.y + 0.070, sh.z], r: [a.deltoid * 1.16, a.deltoid * 1.20], bone: bS },
      { p: [sh.x, sh.y + 0.006, sh.z], r: [a.deltoid * 1.13, a.deltoid * 1.15], bone: bU },
      { p: [lerp(sh.x, el.x, 0.45), lerp(sh.y, el.y, 0.45), lerp(sh.z, el.z, 0.45)], r: [a.bicep * 1.20, a.bicep * 1.22], bone: bU },
      { p: [lerp(sh.x, el.x, 0.94), lerp(sh.y, el.y, 0.94), lerp(sh.z, el.z, 0.94)], r: [a.elbow * 1.22, a.elbow * 1.24], bone: bU },
      { p: [lerp(el.x, rig.restOf('handL').x * side, cuffT), lerp(el.y, rig.restOf('handL').y, cuffT), lerp(el.z, rig.restOf('handL').z, cuffT)], r: [a.forearm * 1.20, a.forearm * 1.22], bone: bLo },
    ];
    const rings = chainRings(joints, { subdiv: 3, blend: 0.34, up: FRONT });
    const sg = loft({ rings, radial: 14, uvScaleV: 2.0 });
    ensureOutward(sg, V(side * 0.2, 1.2, 0));
    parts.push(sg);
  }

  const out = mergeGeos(parts);
  smoothNormals(out);
  return out;
}

// ────────────────────────────────────────────────
// 陣羽織 — 袖なしの長羽織。前開き、裾は膝下まで、揺れ骨付き。
// ────────────────────────────────────────────────
export function buildJinbaori(rig, cfg, o = {}) {
  const {
    inflate = 0.026, shoulderY = 1.452, hemY = 0.44, openAngle = 0.58,
    flare = 0.72, sideSlit = 0.30, seed = 12,
  } = o;
  const S = torsoSampler(rig, cfg, inflate);
  const hipsI = rig.i('hips');
  const rng = makeRNG(seed);
  const noise = makeNoise2D(seed + 4);
  const parts = [];

  const coatBones = {
    FL: [rig.i('coatFL'), rig.i('coatFL2')],
    FR: [rig.i('coatFR'), rig.i('coatFR2')],
    BL: [rig.i('coatBL'), rig.i('coatBL2')],
    BR: [rig.i('coatBR'), rig.i('coatBR2')],
  };
  const hipY = 0.94;

  /** 角度に応じた揺れ骨の選択 */
  const swayBones = (ang, t) => {
    // ang: 0=前, π/2=左, π=後, 3π/2=右
    const a = Math.atan2(Math.sin(ang), Math.cos(ang));   // -π..π
    const left = a > 0;
    const front = Math.abs(a) < Math.PI / 2;
    const key = (front ? 'F' : 'B') + (left ? 'L' : 'R');
    const chain = coatBones[key];
    if (t < 0.18) return S.bones(hipY);
    const k = clamp01((t - 0.18) / 0.82);
    if (k < 0.5) {
      const q = k / 0.5;
      return [[hipsI, 1 - q], [chain[0], q]];
    }
    const q = (k - 0.5) / 0.5;
    return [[chain[0], 1 - q], [chain[1], q]];
  };

  /** 前開きを避けた角度マップ: u∈[0,1] を 開き角以外の周に写す */
  const angAt = (u) => {
    const half = openAngle;                      // 前の開き半角 (rad)
    const span = TAU - half * 2;
    return half + u * span;                      // 前開きの右端から一周
  };

  const COLS = 56, ROWS = 20;
  const g = patch({
    rows: ROWS, cols: COLS,
    fn: (u, t, out) => {
      const ang = angAt(u);
      const a = Math.atan2(Math.sin(ang), Math.cos(ang));
      const side = Math.abs(a) < Math.PI / 2 ? 1 : 0;    // 前身頃か
      // 脇のスリット: 真横 (|a| ≈ π/2) は裾を短く
      const sideness = Math.exp(-Math.pow((Math.abs(a) - Math.PI / 2) / 0.36, 2));
      const localHem = lerp(hemY, lerp(hemY, hipY - 0.06, sideSlit), sideness);
      const yTop = shoulderY;
      const y = lerp(yTop, localHem, Math.pow(t, 1.06));
      let p;
      if (y >= S.yMin) {
        p = S(y, ang, 0);
      } else {
        // 腰より下は円錐状に広がる
        const base = S(S.yMin, ang, 0);
        const drop = (S.yMin - y);
        const fl = 1 + drop * flare * (0.5 + 0.5 * (1 - sideness));
        p = V(base.x * fl, y, base.z * fl);
      }
      // 布の揺らぎ (静止形状にも自然なうねりを)
      const wob = noise.fbm(ang * 1.6, t * 3.2, 3) * 0.016 * smoothstep((t - 0.25) / 0.75);
      const rad = Math.hypot(p.x, p.z) || 1;
      p.x += (p.x / rad) * wob; p.z += (p.z / rad) * wob;
      p.y += noise.fbm(ang * 2.2 + 7, t * 2.0, 2) * 0.012 * smoothstep((t - 0.4) / 0.6);
      out.copy(p);
      return swayBones(ang, t);
    },
    uvFn: (u, t) => [u * 2.2, t * 2.0],
  });
  ensureOutward(g, V(0, 1.0, 0));
  parts.push(g);

  // 襟 (立ち襟から前身頃の縁へ)
  for (const sgn of [1, -1]) {
    const pts = [];
    const N = 16;
    for (let i = 0; i <= N; i++) {
      const t = i / N;
      const ang = sgn * lerp(Math.PI, openAngle, Math.pow(t, 0.92));
      const y = lerp(shoulderY + 0.048, shoulderY, Math.min(1, t * 2.4));
      pts.push(S(y, ang, 0.006));
    }
    // 前身頃の縁を裾まで下ろす
    const edgeAng = sgn * openAngle;
    for (let i = 1; i <= 10; i++) {
      const t = i / 10;
      const y = lerp(shoulderY, hemY, Math.pow(t, 1.06));
      if (y >= S.yMin) pts.push(S(y, edgeAng, 0.006));
      else {
        const base = S(S.yMin, edgeAng, 0.006);
        const fl = 1 + (S.yMin - y) * flare * 0.5;
        pts.push(V(base.x * fl, y, base.z * fl));
      }
    }
    parts.push(ribbon({
      path: new THREE.CatmullRomCurve3(pts).getPoints(30),
      widths: (t) => lerp(0.042, 0.028, t),
      bones: (t) => {
        if (t < 0.42) return S.bones(shoulderY);
        return swayBones(sgn * openAngle, (t - 0.42) / 0.58);
      },
      doubleSided: true, uvRepeat: 5,
    }));
  }

  // 肩の縁取り (袖ぐり)
  for (const sgn of [1, -1]) {
    const pts = [];
    const shoulderX = sgn * cfg.shoulderW * 0.60;
    for (let i = 0; i <= 18; i++) {
      const t = i / 18;
      const a = t * TAU;
      const y = shoulderY - 0.010 + Math.sin(a) * 0.10;
      const ang = sgn * (Math.PI / 2) + Math.cos(a) * 0.52 * sgn;
      pts.push(S(clamp(y, S.yMin, S.yMax), ang, 0.004));
    }
    parts.push(ribbon({
      path: new THREE.CatmullRomCurve3(pts, true).getPoints(26),
      widths: 0.016,
      bones: S.bones(shoulderY),
      doubleSided: true, uvRepeat: 4,
    }));
  }

  const out = mergeGeos(parts);
  smoothNormals(out);
  return out;
}

// ────────────────────────────────────────────────
// 帯 — 腰に巻く幅広の布 + 後ろの結び
// ────────────────────────────────────────────────
export function buildObi(rig, cfg, o = {}) {
  const { yc = 1.010, halfH = 0.062, inflate = 0.016, knot = true } = o;
  const S = torsoSampler(rig, cfg, inflate);
  const parts = [];
  const COLS = 40, ROWS = 6;
  const g = patch({
    rows: ROWS, cols: COLS,
    fn: (u, t, out) => {
      const ang = u * TAU;
      const y = yc + lerp(-halfH, halfH, t);
      // 上下端をわずかに締める
      const pinch = 1 - Math.pow(Math.abs(t - 0.5) * 2, 3) * 0.10;
      const p = S(y, ang, 0);
      out.set(p.x * pinch, y, p.z * pinch);
      return S.bones(y);
    },
    uvFn: (u, t) => [u * 5, t],
  });
  ensureOutward(g, V(0, yc, 0));
  parts.push(g);

  if (knot) {
    const k = rig.i('obiKnot');
    const kp = rig.restOf('obiKnot');
    // 結び目
    const box = new THREE.BoxGeometry(0.115, 0.072, 0.056, 4, 3, 3);
    deform(box, (v) => {
      v.x *= 1 - Math.pow(Math.abs(v.y) / 0.036, 2) * 0.28;
      v.z *= 1 - Math.pow(Math.abs(v.y) / 0.036, 2) * 0.22;
      v.z *= 1 - Math.pow(Math.abs(v.x) / 0.058, 3) * 0.30;
    }, true);
    box.applyMatrix4(new THREE.Matrix4().makeTranslation(kp.x, yc, kp.z + 0.010));
    parts.push(assignBone(box, k));
    // 垂れ
    for (const sgn of [1, -1]) {
      const pts = [
        V(kp.x + sgn * 0.030, yc - 0.010, kp.z + 0.006),
        V(kp.x + sgn * 0.048, yc - 0.090, kp.z + 0.020),
        V(kp.x + sgn * 0.042, yc - 0.165, kp.z + 0.008),
      ];
      parts.push(ribbon({
        path: new THREE.CatmullRomCurve3(pts).getPoints(9),
        widths: (t) => lerp(0.034, 0.026, t),
        bones: (t) => (t < 0.4 ? [[k, 1]] : [[k, 1 - (t - 0.4) / 0.6 * 0.4], [rig.i('hips'), (t - 0.4) / 0.6 * 0.4]]),
        doubleSided: true, uvRepeat: 2,
      }));
    }
  }
  const out = mergeGeos(parts);
  smoothNormals(out);
  return out;
}

// ────────────────────────────────────────────────
// 野袴 — 腿は広く、膝下は絞る
// ────────────────────────────────────────────────
export function buildHakama(rig, cfg, o = {}) {
  const { waistY = 1.055, inflate = 0.020, flare = 1.0, cuffTight = 0.55 } = o;
  const S = torsoSampler(rig, cfg, inflate);
  const parts = [];
  const hipsI = rig.i('hips');

  // 腰まわり (股まで)
  const crotchY = 0.845;
  {
    const COLS = 36, ROWS = 8;
    const g = patch({
      rows: ROWS, cols: COLS,
      fn: (u, t, out) => {
        const ang = u * TAU;
        const y = lerp(waistY, crotchY, t);
        const p = S(clamp(y, S.yMin, S.yMax), ang, t * 0.012);
        out.copy(p); out.y = y;
        return S.bones(clamp(y, S.yMin, S.yMax));
      },
      uvFn: (u, t) => [u * 4, t * 1.2],
    });
    ensureOutward(g, V(0, 0.95, 0));
    parts.push(g);
  }

  // 両脚
  for (const side of [1, -1]) {
    const L = side > 0 ? 'L' : 'R';
    const r = cfg.legR;
    const hip = rig.restOf('thighL').clone(); hip.x *= side;
    const knee = rig.restOf('shinL').clone(); knee.x *= side;
    const ankle = rig.restOf('footL').clone(); ankle.x *= side;
    const bT = rig.i('thigh' + L), bS = rig.i('shin' + L), bF = rig.i('foot' + L);
    const joints = [
      { p: [hip.x * 1.02, crotchY + 0.014, hip.z], r: [r.thigh * 1.16 * flare, r.thigh * 1.14 * flare], bone: hipsI },
      { p: [hip.x * 1.02, hip.y - 0.075, hip.z], r: [r.thigh * 1.24 * flare, r.thigh * 1.28 * flare], bone: bT },
      { p: [lerp(hip.x, knee.x, 0.55), lerp(hip.y, knee.y, 0.55), lerp(hip.z, knee.z, 0.55)], r: [r.thigh * 1.20 * flare, r.thigh * 1.26 * flare], bone: bT },
      { p: [knee.x, knee.y + 0.045, knee.z], r: [r.knee * 1.44, r.knee * 1.52], bone: bT },
      { p: [knee.x, knee.y - 0.020, knee.z + 0.006], r: [r.knee * 1.36, r.knee * 1.42], bone: bS },
      { p: [lerp(knee.x, ankle.x, 0.34), lerp(knee.y, ankle.y, 0.34), lerp(knee.z, ankle.z, 0.34) + 0.008], r: [r.calf * 1.14, r.calf * 1.20], bone: bS },
      { p: [lerp(knee.x, ankle.x, 0.74), lerp(knee.y, ankle.y, 0.74), lerp(knee.z, ankle.z, 0.74)], r: [r.ankle * lerp(1.8, 1.20, cuffTight), r.ankle * lerp(1.8, 1.20, cuffTight)], bone: bS },
      { p: [ankle.x, ankle.y + 0.030, ankle.z], r: [r.ankle * 1.14, r.ankle * 1.12], bone: bS },
    ];
    const rings = chainRings(joints, { subdiv: 3, blend: 0.34, up: FRONT });
    // 布のひだ
    rings.forEach((rr, i) => {
      const t = i / (rings.length - 1);
      rr.shape = (ang) => ({ r: 1 + Math.sin(ang * 7) * 0.022 * smoothstep((0.75 - t) / 0.5) });
    });
    const g = loft({ rings, radial: 18, uvScaleV: 2.0 });
    ensureOutward(g, V(side * 0.12, 0.55, 0));
    parts.push(g);
  }
  const out = mergeGeos(parts);
  smoothNormals(out);
  return out;
}

// ────────────────────────────────────────────────
// 脚絆 (すねの巻き) と 手甲
// ────────────────────────────────────────────────
export function buildWraps(rig, cfg, o = {}) {
  const { shin = true, forearm = true, turns = 5 } = o;
  const parts = [];
  const r = cfg.legR, a = cfg.armR;
  if (shin) {
    for (const side of [1, -1]) {
      const L = side > 0 ? 'L' : 'R';
      const knee = rig.restOf('shinL').clone(); knee.x *= side;
      const ankle = rig.restOf('footL').clone(); ankle.x *= side;
      const bS = rig.i('shin' + L);
      const joints = [
        { p: [lerp(knee.x, ankle.x, 0.42), lerp(knee.y, ankle.y, 0.42), lerp(knee.z, ankle.z, 0.42) + 0.006], r: [r.calf * 1.12, r.calf * 1.16], bone: bS },
        { p: [lerp(knee.x, ankle.x, 0.72), lerp(knee.y, ankle.y, 0.72), lerp(knee.z, ankle.z, 0.72)], r: [r.ankle * 1.42, r.ankle * 1.40], bone: bS },
        { p: [ankle.x, ankle.y + 0.030, ankle.z], r: [r.ankle * 1.22, r.ankle * 1.20], bone: bS },
      ];
      const rings = chainRings(joints, { subdiv: 4, blend: 0.3, up: FRONT });
      rings.forEach((rr, i) => {
        const t = i / (rings.length - 1);
        rr.shape = () => ({ r: 1 + Math.sin(t * turns * TAU) * 0.055 });
      });
      const g = loft({ rings, radial: 12, capStart: false, uvScaleV: 2.5 });
      ensureOutward(g, V(side * 0.1, 0.3, 0));
      parts.push(g);
    }
  }
  if (forearm) {
    for (const side of [1, -1]) {
      const L = side > 0 ? 'L' : 'R';
      const el = rig.restOf('lowerArmL').clone(); el.x *= side;
      const wr = rig.restOf('handL').clone(); wr.x *= side;
      const bLo = rig.i('lowerArm' + L), bH = rig.i('hand' + L);
      const joints = [
        { p: [lerp(el.x, wr.x, 0.46), lerp(el.y, wr.y, 0.46), lerp(el.z, wr.z, 0.46)], r: [a.forearm * 1.14, a.forearm * 1.18], bone: bLo },
        { p: [lerp(el.x, wr.x, 0.82), lerp(el.y, wr.y, 0.82), lerp(el.z, wr.z, 0.82)], r: [a.wrist * 1.44, a.wrist * 1.38], bone: bLo },
        { p: [wr.x, wr.y + 0.006, wr.z], r: [a.wrist * 1.22, a.wrist * 1.10], bone: bH },
      ];
      const rings = chainRings(joints, { subdiv: 3, blend: 0.3, up: FRONT });
      rings.forEach((rr, i) => {
        const t = i / (rings.length - 1);
        rr.shape = () => ({ r: 1 + Math.sin(t * 3.4 * TAU) * 0.045 });
      });
      const g = loft({ rings, radial: 12, uvScaleV: 2 });
      ensureOutward(g, V(side * 0.2, 1.05, 0));
      parts.push(g);
    }
  }
  const out = mergeGeos(parts);
  smoothNormals(out);
  return out;
}

// ────────────────────────────────────────────────
// 襷 (たすき) — 肩から斜めに掛ける紐
// ────────────────────────────────────────────────
export function buildTasuki(rig, cfg, o = {}) {
  const { inflate = 0.030, width = 0.014 } = o;
  const S = torsoSampler(rig, cfg, inflate);
  const pts = [];
  for (let i = 0; i <= 28; i++) {
    const t = i / 28;
    const ang = t * TAU;
    const y = lerp(1.40, 1.02, (Math.cos(ang) * 0.5 + 0.5));
    pts.push(S(clamp(y, S.yMin, S.yMax), ang, 0));
  }
  const g = ribbon({
    path: new THREE.CatmullRomCurve3(pts, true).getPoints(40),
    widths: width,
    bones: (t) => S.bones(lerp(1.40, 1.02, t)),
    doubleSided: true, uvRepeat: 6,
  });
  smoothNormals(g);
  return g;
}
