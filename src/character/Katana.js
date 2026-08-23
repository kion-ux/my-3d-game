// ============================================================
// 刀 — 刀身(鎬造り・反り) / 鎺 / 鍔 / 柄(柄巻・目貫) / 頭 / 鞘(下緒付き)
//   ローカル空間: 原点 = 柄頭、+Y = 切先方向、+Z = 刃、-Z = 峰
// ============================================================
import * as THREE from 'three';
import { loftProfile, frames, mergeGeos, deform, smoothNormals, ensureOutward } from './MeshLab.js';
import { bladeMaps, lacquerMaps, metalMaps, tsukaitoMaps, leatherMaps } from '../gfx/Textures.js';
import { lerp, clamp01, smoothstep, TAU, makeRNG } from '../core/util.js';

const V = (x, y, z) => new THREE.Vector3(x, y, z);

export const KATANA_SPEC = {
  tsukaLen: 0.255,      // 柄
  habakiLen: 0.036,     // 鎺
  nagasa: 0.735,        // 刀身長
  sori: 0.021,          // 反り
  bladeW: [0.0322, 0.0225],   // 元幅 → 先幅
  bladeT: [0.0074, 0.0048],   // 元重 → 先重
  kissaki: 0.036,       // 切先
  tsubaR: 0.0385,
};

/** 刀身の背骨カーブ (y: 0=鎺元, 1=切先) */
function spineAt(t, spec) {
  const y = spec.tsukaLen + spec.habakiLen + t * spec.nagasa;
  // 反り: 元から先へ向かって -Z 側へ緩やかに (刃が凸)
  const z = -spec.sori * (1 - Math.cos(t * Math.PI * 0.62)) / (1 - Math.cos(Math.PI * 0.62));
  return V(0, y, z);
}

/** 鎬造りの断面 (a = 峰→刃 方向 = +Z, b = 平地の厚み = ±X) */
function shinogiProfile(steps = 5) {
  // [across(-0.5..0.5 相当), thickness(-0.5..0.5), u]
  const pts = [];
  // 峰(むね) 側: 庵棟の稜線
  pts.push({ x: -0.50, t: 0.00, u: 0.00 });
  pts.push({ x: -0.455, t: 0.42, u: 0.045 });
  pts.push({ x: -0.30, t: 0.50, u: 0.20 });
  pts.push({ x: -0.06, t: 0.50, u: 0.44 });   // 鎬筋 (最大厚)
  // 平地 → 刃へ細く
  for (let i = 1; i <= steps; i++) {
    const k = i / steps;
    pts.push({ x: lerp(-0.06, 0.50, k), t: 0.50 * Math.pow(1 - k, 1.35), u: lerp(0.44, 1.0, k) });
  }
  // 反対面 (対称に戻る)
  const back = [];
  for (let i = pts.length - 2; i >= 1; i--) {
    back.push({ x: pts[i].x, t: -pts[i].t, u: pts[i].u });
  }
  return [...pts, ...back].map((p) => ({ a: p.x, b: p.t, u: p.u }));
}

/** 刀身ジオメトリ */
export function buildBlade(spec = KATANA_SPEC, opts = {}) {
  const { segments = 44, widthScale = 1, glowEdge = false } = opts;
  const prof = shinogiProfile(6);
  const pts = [];
  for (let i = 0; i <= segments; i++) pts.push(spineAt(i / segments, spec));
  const F = frames(pts, V(0, 0, 1));
  const rings = F.map((f, i) => {
    const t = i / segments;
    // 先端 (切先) で急激に細く
    const kt = clamp01((t - (1 - spec.kissaki / spec.nagasa)) / (spec.kissaki / spec.nagasa));
    const taper = 1 - Math.pow(kt, 1.25) * 0.98;
    const w = lerp(spec.bladeW[0], spec.bladeW[1], Math.pow(t, 0.82)) * widthScale;
    const th = lerp(spec.bladeT[0], spec.bladeT[1], Math.pow(t, 0.9));
    return {
      P: f.P,
      // N を「峰→刃」方向 (+Z)、B を厚み方向 (+X) に取る
      N: V(0, 0, 1), B: V(1, 0, 0),
      sa: w * (kt > 0 ? taper : 1),
      sb: th * (kt > 0 ? Math.max(0.12, taper) : 1),
      bones: [[0, 1]],
    };
  });
  // 切先の先端を一点に寄せる
  const last = rings[rings.length - 1];
  last.sa *= 0.12; last.sb *= 0.12;
  const g = loftProfile({ rings, profile: prof, capStart: true, capEnd: true, uvScaleV: 1 });
  // 切先を前方へ少し伸ばす
  ensureOutward(g, V(0, spec.tsukaLen + spec.nagasa * 0.5, 0));
  smoothNormals(g);
  return g;
}

/** 鎺 (habaki) */
function buildHabaki(spec) {
  const y0 = spec.tsukaLen + 0.004, y1 = spec.tsukaLen + spec.habakiLen;
  const prof = shinogiProfile(4);
  const rings = [];
  for (let i = 0; i <= 5; i++) {
    const t = i / 5;
    rings.push({
      P: V(0, lerp(y0, y1, t), lerp(0, -0.0008, t)),
      N: V(0, 0, 1), B: V(1, 0, 0),
      sa: spec.bladeW[0] * lerp(1.10, 1.02, t),
      sb: spec.bladeT[0] * lerp(2.5, 1.9, t),
      bones: [[0, 1]],
    });
  }
  const g = loftProfile({ rings, profile: prof, capStart: true, capEnd: true });
  ensureOutward(g, V(0, (y0 + y1) / 2, 0));
  return g;
}

/** 鍔 (tsuba) — 木瓜形の板に透かし */
function buildTsuba(spec, opts = {}) {
  const { style = 'mokko' } = opts;
  const y = spec.tsukaLen + 0.0035;
  const R = spec.tsubaR;
  const N = 48;
  const shapeR = (a) => {
    switch (style) {
      case 'mokko': return R * (1 + Math.cos(a * 4) * 0.085);
      case 'round': return R;
      case 'square': return R * 1.06 / Math.max(Math.abs(Math.cos(a)), Math.abs(Math.sin(a))) * 0.78;
      default: return R;
    }
  };
  const pos = [], idx = [], uvs = [];
  const th = 0.0042;
  // 表裏 + 縁
  for (let face = 0; face < 2; face++) {
    const zs = face === 0 ? th : -th;
    const base = pos.length / 3;
    pos.push(0, y, 0); uvs.push(0.5, 0.5);
    for (let i = 0; i <= N; i++) {
      const a = (i / N) * TAU;
      const rr = shapeR(a);
      // 中央がやや厚い椀形
      pos.push(Math.cos(a) * rr, y + Math.sin(a) * rr * 0.0, zs * 0.35);
      uvs.push(0.5 + Math.cos(a) * 0.5, 0.5 + Math.sin(a) * 0.5);
    }
    for (let i = 0; i < N; i++) {
      if (face === 0) idx.push(base, base + 1 + i, base + 2 + i);
      else idx.push(base, base + 2 + i, base + 1 + i);
    }
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.BufferAttribute(new Float32Array(pos), 3));
  g.setAttribute('uv', new THREE.BufferAttribute(new Float32Array(uvs), 2));
  g.setIndex(idx);
  // 板を X 方向に厚みとして押し出す (刀身の平地に平行)
  deform(g, (v) => {
    const r = Math.hypot(v.x, v.z);
    const k = clamp01(1 - r / R);
    v.y = y;
    // 実際の厚みは X 軸方向 (刀身の厚み方向)
  }, false);
  // 板をきちんと厚みのある円盤に: リング押し出しで作り直す
  const rings = [];
  for (let s = -1; s <= 1; s += 2) {
    rings.push({ x: s * th });
  }
  const prof = [];
  for (let i = 0; i < N; i++) {
    const a = (i / N) * TAU;
    const rr = shapeR(a);
    prof.push({ a: Math.cos(a) * rr, b: Math.sin(a) * rr, u: i / N });
  }
  const rr2 = [
    { P: V(-th, y, 0), N: V(0, 0, 1), B: V(0, 1, 0), sa: 0.92, sb: 0.92, bones: [[0, 1]] },
    { P: V(-th * 0.5, y, 0), N: V(0, 0, 1), B: V(0, 1, 0), sa: 1, sb: 1, bones: [[0, 1]] },
    { P: V(th * 0.5, y, 0), N: V(0, 0, 1), B: V(0, 1, 0), sa: 1, sb: 1, bones: [[0, 1]] },
    { P: V(th, y, 0), N: V(0, 0, 1), B: V(0, 1, 0), sa: 0.92, sb: 0.92, bones: [[0, 1]] },
  ];
  const disc = loftProfile({ rings: rr2, profile: prof, capStart: true, capEnd: true });
  ensureOutward(disc, V(0, y, 0));
  smoothNormals(disc);
  return disc;
}

/** 柄 (tsuka) — 楕円断面、やや先細り */
function buildTsuka(spec) {
  const N = 18;
  const rings = [];
  for (let i = 0; i <= N; i++) {
    const t = i / N;
    const y = t * spec.tsukaLen;
    // 中央がわずかに細い (握りやすい)
    const pinch = 1 - Math.sin(t * Math.PI) * 0.07;
    const w = lerp(0.0176, 0.0166, t) * pinch;
    const d = lerp(0.0130, 0.0122, t) * pinch;
    // 柄も刀身の反りに合わせて僅かに曲がる
    const z = -0.0018 * (1 - t) * (1 - t);
    rings.push({
      P: V(0, y, z), N: V(0, 0, 1), B: V(1, 0, 0),
      sa: w, sb: d, bones: [[0, 1]],
    });
  }
  const prof = [];
  const M = 16;
  for (let i = 0; i < M; i++) {
    const a = (i / M) * TAU;
    prof.push({ a: Math.cos(a), b: Math.sin(a), u: i / M });
  }
  const g = loftProfile({ rings, profile: prof, capStart: false, capEnd: false, uvScaleV: 3.2 });
  ensureOutward(g, V(0, spec.tsukaLen / 2, 0));
  smoothNormals(g);
  return g;
}

/** 縁・頭 (金具) */
function buildFittings(spec) {
  const parts = [];
  const mk = (y0, y1, s0, s1) => {
    const rings = [];
    for (let i = 0; i <= 4; i++) {
      const t = i / 4;
      rings.push({
        P: V(0, lerp(y0, y1, t), -0.0018 * (1 - lerp(y0, y1, t) / spec.tsukaLen) ** 2),
        N: V(0, 0, 1), B: V(1, 0, 0),
        sa: lerp(s0[0], s1[0], t), sb: lerp(s0[1], s1[1], t), bones: [[0, 1]],
      });
    }
    const prof = [];
    for (let i = 0; i < 16; i++) { const a = (i / 16) * TAU; prof.push({ a: Math.cos(a), b: Math.sin(a), u: i / 16 }); }
    const g = loftProfile({ rings, profile: prof, capStart: true, capEnd: true });
    ensureOutward(g, V(0, (y0 + y1) / 2, 0));
    return g;
  };
  // 頭 (kashira)
  parts.push(mk(-0.002, 0.017, [0.0166, 0.0122], [0.0186, 0.0138]));
  // 縁 (fuchi)
  parts.push(mk(spec.tsukaLen - 0.016, spec.tsukaLen + 0.002, [0.0172, 0.0128], [0.0190, 0.0142]));
  const g = mergeGeos(parts);
  smoothNormals(g);
  return g;
}

/** 目貫 (menuki) — 柄の小さな飾り金具 */
function buildMenuki(spec) {
  const parts = [];
  for (const s of [1, -1]) {
    const g = new THREE.SphereGeometry(0.0075, 10, 8);
    deform(g, (v) => { v.x *= 0.55; v.y *= 1.9; v.z *= 0.9; }, true);
    g.applyMatrix4(new THREE.Matrix4().makeTranslation(s * 0.0135, spec.tsukaLen * 0.46, 0));
    parts.push(g);
  }
  return mergeGeos(parts);
}

/** 鞘 (saya) — 刀身とほぼ同じ反り、断面は一回り大きい */
export function buildSaya(spec = KATANA_SPEC, opts = {}) {
  const { withSageo = true } = opts;
  const parts = [];
  const len = spec.nagasa + spec.habakiLen + 0.012;
  const N = 36;
  const prof = [];
  const M = 18;
  for (let i = 0; i < M; i++) {
    const a = (i / M) * TAU;
    // 断面: 刀身の平べったい形を包む角の丸い形
    const c = Math.cos(a), s = Math.sin(a);
    const k = Math.pow(Math.abs(c), 2.2) + Math.pow(Math.abs(s), 2.2);
    const r = Math.pow(k, -1 / 2.2);
    prof.push({ a: c * r, b: s * r, u: i / M });
  }
  const rings = [];
  for (let i = 0; i <= N; i++) {
    const t = i / N;
    // 鞘のカーブは刀身と同じ
    const z = -spec.sori * (1 - Math.cos(t * Math.PI * 0.62)) / (1 - Math.cos(Math.PI * 0.62));
    const w = lerp(spec.bladeW[0] * 1.20, spec.bladeW[1] * 1.16, Math.pow(t, 0.8));
    const th = lerp(spec.bladeT[0] * 2.5, spec.bladeT[1] * 2.5, Math.pow(t, 0.85));
    // 鐺(こじり)へ向かって丸く閉じる
    const close = t > 0.965 ? Math.cos((t - 0.965) / 0.035 * Math.PI / 2) : 1;
    rings.push({
      P: V(0, t * len, z), N: V(0, 0, 1), B: V(1, 0, 0),
      sa: w * close, sb: th * close, bones: [[0, 1]],
    });
  }
  const body = loftProfile({ rings, profile: prof, capStart: true, capEnd: true, uvScaleV: 1 });
  ensureOutward(body, V(0, len / 2, 0));
  smoothNormals(body);
  parts.push(body);

  // 栗形 (下緒を通す突起)
  {
    const g = new THREE.BoxGeometry(0.020, 0.026, 0.013, 2, 2, 2);
    deform(g, (v) => {
      v.x *= 1 - Math.pow(Math.abs(v.y) / 0.013, 2) * 0.3;
      v.z *= 1 - Math.pow(Math.abs(v.y) / 0.013, 2) * 0.3;
    }, true);
    g.applyMatrix4(new THREE.Matrix4().makeTranslation(0, len * 0.14, spec.bladeT[0] * 2.5 + 0.005));
    parts.push(g);
  }
  return { body: mergeGeos(parts), sageo: withSageo ? buildSageo(spec, len) : null, length: len };
}

function buildSageo(spec, len) {
  const pts = [];
  const rng = makeRNG(4);
  for (let i = 0; i <= 20; i++) {
    const t = i / 20;
    pts.push(V(
      Math.sin(t * 5.2) * 0.020 * t,
      len * 0.14 - t * 0.34,
      spec.bladeT[0] * 2.5 + 0.006 + Math.sin(t * 3.1) * 0.014 * t
    ));
  }
  const F = frames(pts, V(1, 0, 0));
  const prof = [];
  for (let i = 0; i < 8; i++) { const a = (i / 8) * TAU; prof.push({ a: Math.cos(a) * 0.0028, b: Math.sin(a) * 0.0018, u: i / 8 }); }
  const rings = F.map((f) => ({ P: f.P, N: f.N, B: f.B, sa: 1, sb: 1, bones: [[0, 1]] }));
  const g = loftProfile({ rings, profile: prof, capStart: true, capEnd: true, uvScaleV: 8 });
  smoothNormals(g);
  return g;
}

// ────────────────────────────────────────────────
// 組み立て
// ────────────────────────────────────────────────
export function createKatana(opts = {}) {
  const {
    spec = KATANA_SPEC,
    hamon = 'notare',
    ito = '#101418',
    lacquer = '#07080b',
    fittingColor = '#8a7444',
    tsubaStyle = 'mokko',
    bladeTint = null,
    envIntensity = 1.2,
    glow = 0,
  } = opts;

  const group = new THREE.Group();
  group.name = 'katana';

  const bm = bladeMaps({ hamonStyle: hamon, tintColor: bladeTint });
  const bladeMat = new THREE.MeshPhysicalMaterial({
    map: bm.map, normalMap: bm.normalMap, roughnessMap: bm.roughnessMap, metalnessMap: bm.metalnessMap,
    metalness: 1.0, roughness: 0.16, envMapIntensity: envIntensity * 2.2,
    normalScale: new THREE.Vector2(0.4, 0.4),
    clearcoat: 0.45, clearcoatRoughness: 0.08,
  });
  if (glow > 0) { bladeMat.emissive = new THREE.Color(0x66aaff); bladeMat.emissiveIntensity = glow; }

  const fittingsMaps = metalMaps({ color: fittingColor, rust: 0.10, seed: 91 });
  const fittingMat = new THREE.MeshStandardMaterial({
    map: fittingsMaps.map, normalMap: fittingsMaps.normalMap, roughnessMap: fittingsMaps.roughnessMap,
    metalness: 0.95, roughness: 0.34, envMapIntensity: envIntensity * 1.4,
  });
  const tsubaMaps = metalMaps({ color: '#2e2a24', rust: 0.32, seed: 17 });
  const tsubaMat = new THREE.MeshStandardMaterial({
    map: tsubaMaps.map, normalMap: tsubaMaps.normalMap, roughnessMap: tsubaMaps.roughnessMap,
    metalness: 0.92, roughness: 0.48, envMapIntensity: envIntensity,
  });
  const itoMaps = tsukaitoMaps({ color: ito });
  const itoMat = new THREE.MeshStandardMaterial({
    map: itoMaps.map, normalMap: itoMaps.normalMap, roughnessMap: itoMaps.roughnessMap,
    metalness: 0.02, roughness: 0.78, envMapIntensity: envIntensity * 0.5,
    normalScale: new THREE.Vector2(1.4, 1.4),
  });
  const lacMaps = lacquerMaps({ color: lacquer, flecks: 260 });
  const lacMat = new THREE.MeshPhysicalMaterial({
    map: lacMaps.map, normalMap: lacMaps.normalMap, roughnessMap: lacMaps.roughnessMap,
    metalness: 0.05, roughness: 0.16, envMapIntensity: envIntensity * 1.5,
    clearcoat: 0.9, clearcoatRoughness: 0.06,
  });

  const blade = new THREE.Mesh(buildBlade(spec), bladeMat);
  blade.name = 'blade';
  blade.castShadow = true;
  const habaki = new THREE.Mesh(buildHabaki(spec), fittingMat);
  const tsuba = new THREE.Mesh(buildTsuba(spec, { style: tsubaStyle }), tsubaMat);
  const tsuka = new THREE.Mesh(buildTsuka(spec), itoMat);
  const fittings = new THREE.Mesh(buildFittings(spec), fittingMat);
  const menuki = new THREE.Mesh(buildMenuki(spec), fittingMat);
  [habaki, tsuba, tsuka, fittings, menuki].forEach((m) => { m.castShadow = true; });
  group.add(blade, habaki, tsuba, tsuka, fittings, menuki);

  // 刃先・切先のワールド位置を取り出すためのマーカー
  const tipL = new THREE.Object3D();
  tipL.position.set(0, spec.tsukaLen + spec.habakiLen + spec.nagasa, -spec.sori);
  const baseL = new THREE.Object3D();
  baseL.position.set(0, spec.tsukaLen + spec.habakiLen, 0);
  const edgeL = new THREE.Object3D();   // 刃の中ほど
  edgeL.position.set(0, spec.tsukaLen + spec.habakiLen + spec.nagasa * 0.55, spec.bladeW[0] * 0.4);
  group.add(tipL, baseL, edgeL);
  group.userData = { tip: tipL, base: baseL, edge: edgeL, spec, bladeMat, length: spec.tsukaLen + spec.habakiLen + spec.nagasa };

  // 鞘
  const sayaParts = buildSaya(spec);
  const sayaGroup = new THREE.Group();
  sayaGroup.name = 'saya';
  const sayaMesh = new THREE.Mesh(sayaParts.body, lacMat);
  sayaMesh.castShadow = true;
  sayaGroup.add(sayaMesh);
  if (sayaParts.sageo) {
    const cordMaps = leatherMaps({ color: '#3a2226', seed: 63 });
    const cordMat = new THREE.MeshStandardMaterial({
      map: cordMaps.map, normalMap: cordMaps.normalMap, roughness: 0.85, metalness: 0.0,
    });
    sayaGroup.add(new THREE.Mesh(sayaParts.sageo, cordMat));
  }

  return { sword: group, saya: sayaGroup, materials: { bladeMat, fittingMat, tsubaMat, itoMat, lacMat }, spec };
}
