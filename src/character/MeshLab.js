// ============================================================
// メッシュ生成ラボ
//   スプライン / 平行移動フレーム / ロフト(輪切り積層) /
//   パラメトリック・スキニング / 頂点変形ユーティリティ
//   → 外部モデル無しで人体・衣服・武器を組み上げるための土台
// ============================================================
import * as THREE from 'three';
import { clamp, clamp01, lerp, smoothstep, TAU, makeNoise2D } from '../core/util.js';

// ────────────────────────────────────────────────
// スプライン
// ────────────────────────────────────────────────
/** Catmull-Rom で点列を細分化 */
export function resample(points, subdiv = 6, tension = 0.5, closed = false) {
  const p = points.map((v) => (v.isVector3 ? v.clone() : new THREE.Vector3(v[0], v[1], v[2])));
  if (p.length < 2) return p;
  const curve = new THREE.CatmullRomCurve3(p, closed, 'catmullrom', tension);
  const n = Math.max(2, (p.length - 1) * subdiv + 1);
  return curve.getPoints(n - 1);
}

/**
 * 平行移動フレーム (parallel transport)。ねじれの無いフレーム列を返す。
 * @returns [{T,N,B}]
 */
export function frames(points, up = new THREE.Vector3(0, 1, 0)) {
  const n = points.length;
  const T = [], N = [], B = [];
  for (let i = 0; i < n; i++) {
    const a = points[Math.max(0, i - 1)], b = points[Math.min(n - 1, i + 1)];
    const t = new THREE.Vector3().subVectors(b, a);
    if (t.lengthSq() < 1e-12) t.set(0, 1, 0);
    T.push(t.normalize());
  }
  // 初期法線: T と最も直交する軸から
  let ref = Math.abs(T[0].dot(up)) > 0.92 ? new THREE.Vector3(1, 0, 0) : up.clone();
  let nrm = new THREE.Vector3().crossVectors(T[0], ref).normalize();
  if (nrm.lengthSq() < 1e-9) nrm.set(1, 0, 0);
  N.push(nrm.clone());
  B.push(new THREE.Vector3().crossVectors(T[0], nrm).normalize());
  for (let i = 1; i < n; i++) {
    // 前のフレームを回転で運ぶ
    const axis = new THREE.Vector3().crossVectors(T[i - 1], T[i]);
    const prevN = N[i - 1].clone();
    const s = axis.length();
    if (s > 1e-8) {
      axis.divideScalar(s);
      const ang = Math.atan2(s, clamp(T[i - 1].dot(T[i]), -1, 1));
      prevN.applyAxisAngle(axis, ang);
    }
    // 直交化
    prevN.addScaledVector(T[i], -prevN.dot(T[i])).normalize();
    N.push(prevN);
    B.push(new THREE.Vector3().crossVectors(T[i], prevN).normalize());
  }
  return points.map((p, i) => ({ P: p, T: T[i], N: N[i], B: B[i] }));
}

// ────────────────────────────────────────────────
// ロフト: 輪切り断面を積み上げてチューブ状メッシュを作る
// ────────────────────────────────────────────────
/**
 * @param {Object} o
 *  rings: [{ P:Vector3, N:Vector3, B:Vector3, rx, rz, roll, bones:[[boneIdx,weight],...], shape?:(ang,t)=>({r,dx,dz}) }]
 *  radial: 円周分割数
 *  capStart / capEnd: 端を閉じるか
 *  uvScaleV: v 方向 UV スケール
 */
export function loft(o) {
  const { rings, radial = 12, capStart = false, capEnd = false, uvScaleV = 1, uvOffsetV = 0, uvScaleU = 1, flipV = false } = o;
  const R = rings.length;
  const cols = radial + 1;                 // UV シームのため 1 列複製
  const vCount = R * cols + (capStart ? 1 : 0) + (capEnd ? 1 : 0);
  const pos = new Float32Array(vCount * 3);
  const uv = new Float32Array(vCount * 2);
  const si = new Uint16Array(vCount * 4);
  const sw = new Float32Array(vCount * 4);
  const idx = [];

  // v 座標 = 累積弧長
  const vs = new Float32Array(R);
  let total = 0;
  for (let i = 1; i < R; i++) { total += rings[i].P.distanceTo(rings[i - 1].P); vs[i] = total; }
  if (total > 1e-6) for (let i = 0; i < R; i++) vs[i] /= total;

  let vi = 0;
  for (let i = 0; i < R; i++) {
    const r = rings[i];
    const t = R > 1 ? i / (R - 1) : 0;
    const roll = r.roll || 0;
    for (let j = 0; j < cols; j++) {
      const ang = (j % radial) / radial * TAU + roll;
      let ca = Math.cos(ang), sa = Math.sin(ang);
      let rx = r.rx, rz = r.rz ?? r.rx, dx = 0, dz = 0;
      if (r.shape) {
        const s = r.shape(ang - roll, t, i);
        if (s) {
          if (s.r !== undefined) { rx *= s.r; rz *= s.r; }
          if (s.rx !== undefined) rx *= s.rx;
          if (s.rz !== undefined) rz *= s.rz;
          dx = s.dx || 0; dz = s.dz || 0;
        }
      }
      const x = r.P.x + r.N.x * (ca * rx + dx) + r.B.x * (sa * rz + dz);
      const y = r.P.y + r.N.y * (ca * rx + dx) + r.B.y * (sa * rz + dz);
      const z = r.P.z + r.N.z * (ca * rx + dx) + r.B.z * (sa * rz + dz);
      pos[vi * 3] = x; pos[vi * 3 + 1] = y; pos[vi * 3 + 2] = z;
      uv[vi * 2] = (j / radial) * uvScaleU;
      uv[vi * 2 + 1] = (flipV ? 1 - vs[i] : vs[i]) * uvScaleV + uvOffsetV;
      writeBones(si, sw, vi, r.bones);
      vi++;
    }
  }
  // 側面インデックス
  for (let i = 0; i < R - 1; i++) {
    for (let j = 0; j < radial; j++) {
      const a = i * cols + j, b = a + 1, c = a + cols, d = c + 1;
      idx.push(a, c, b, b, c, d);
    }
  }
  // キャップ
  if (capStart) {
    const center = vi;
    const r = rings[0];
    pos[vi * 3] = r.P.x; pos[vi * 3 + 1] = r.P.y; pos[vi * 3 + 2] = r.P.z;
    uv[vi * 2] = 0.5; uv[vi * 2 + 1] = flipV ? 1 : 0;
    writeBones(si, sw, vi, r.bones); vi++;
    for (let j = 0; j < radial; j++) idx.push(center, j, j + 1);
  }
  if (capEnd) {
    const center = vi;
    const r = rings[R - 1];
    pos[vi * 3] = r.P.x; pos[vi * 3 + 1] = r.P.y; pos[vi * 3 + 2] = r.P.z;
    uv[vi * 2] = 0.5; uv[vi * 2 + 1] = flipV ? 0 : 1;
    writeBones(si, sw, vi, r.bones); vi++;
    const base = (R - 1) * cols;
    for (let j = 0; j < radial; j++) idx.push(center, base + j + 1, base + j);
  }

  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.BufferAttribute(pos, 3));
  g.setAttribute('uv', new THREE.BufferAttribute(uv, 2));
  g.setAttribute('skinIndex', new THREE.BufferAttribute(si, 4));
  g.setAttribute('skinWeight', new THREE.BufferAttribute(sw, 4));
  g.setIndex(idx);
  g.computeVertexNormals();
  return g;
}

/**
 * 断面プロファイルを押し出すロフト (刀身のような非円形断面向け)
 *  profile: [{a, b, u}]  a=N方向オフセット, b=B方向オフセット, u=UV の u 座標
 *  rings:   [{P,N,B, sa, sb, roll, bones}]  sa/sb = 断面のスケール
 */
export function loftProfile({ rings, profile, capStart = false, capEnd = false, closed = true, uvScaleV = 1, flipV = false }) {
  const R = rings.length;
  const cols = closed ? profile.length + 1 : profile.length;
  const vc = R * cols + (capStart ? 1 : 0) + (capEnd ? 1 : 0);
  const pos = new Float32Array(vc * 3), uv = new Float32Array(vc * 2);
  const si = new Uint16Array(vc * 4), sw = new Float32Array(vc * 4);
  const idx = [];
  const vs = new Float32Array(R);
  let total = 0;
  for (let i = 1; i < R; i++) { total += rings[i].P.distanceTo(rings[i - 1].P); vs[i] = total; }
  if (total > 1e-6) for (let i = 0; i < R; i++) vs[i] /= total;

  let vi = 0;
  for (let i = 0; i < R; i++) {
    const r = rings[i];
    for (let j = 0; j < cols; j++) {
      const pf = profile[j % profile.length];
      const ca = Math.cos(r.roll || 0), sa2 = Math.sin(r.roll || 0);
      const A = pf.a * (r.sa ?? 1), B2 = pf.b * (r.sb ?? 1);
      const aa = A * ca - B2 * sa2, bb = A * sa2 + B2 * ca;
      pos[vi * 3] = r.P.x + r.N.x * aa + r.B.x * bb;
      pos[vi * 3 + 1] = r.P.y + r.N.y * aa + r.B.y * bb;
      pos[vi * 3 + 2] = r.P.z + r.N.z * aa + r.B.z * bb;
      uv[vi * 2] = (j === profile.length ? 1 : pf.u);
      uv[vi * 2 + 1] = (flipV ? 1 - vs[i] : vs[i]) * uvScaleV;
      writeBones(si, sw, vi, r.bones);
      vi++;
    }
  }
  for (let i = 0; i < R - 1; i++) for (let j = 0; j < cols - 1; j++) {
    const a = i * cols + j, b = a + 1, c = a + cols, d = c + 1;
    idx.push(a, c, b, b, c, d);
  }
  if (capStart) {
    const center = vi; const r = rings[0];
    pos[vi * 3] = r.P.x; pos[vi * 3 + 1] = r.P.y; pos[vi * 3 + 2] = r.P.z;
    uv[vi * 2] = 0.5; uv[vi * 2 + 1] = 0;
    writeBones(si, sw, vi, r.bones); vi++;
    for (let j = 0; j < cols - 1; j++) idx.push(center, j, j + 1);
  }
  if (capEnd) {
    const center = vi; const r = rings[R - 1];
    pos[vi * 3] = r.P.x; pos[vi * 3 + 1] = r.P.y; pos[vi * 3 + 2] = r.P.z;
    uv[vi * 2] = 0.5; uv[vi * 2 + 1] = 1;
    writeBones(si, sw, vi, r.bones); vi++;
    const base = (R - 1) * cols;
    for (let j = 0; j < cols - 1; j++) idx.push(center, base + j + 1, base + j);
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.BufferAttribute(pos, 3));
  g.setAttribute('uv', new THREE.BufferAttribute(uv, 2));
  g.setAttribute('skinIndex', new THREE.BufferAttribute(si, 4));
  g.setAttribute('skinWeight', new THREE.BufferAttribute(sw, 4));
  g.setIndex(idx);
  g.computeVertexNormals();
  return g;
}

function writeBones(si, sw, vi, bones) {
  const b = bones || [[0, 1]];
  let sum = 0;
  for (let k = 0; k < 4; k++) {
    const e = b[k];
    si[vi * 4 + k] = e ? e[0] : 0;
    sw[vi * 4 + k] = e ? e[1] : 0;
    sum += e ? e[1] : 0;
  }
  if (sum > 1e-6) for (let k = 0; k < 4; k++) sw[vi * 4 + k] /= sum;
  else sw[vi * 4] = 1;
}

/** 2つのボーンを t でブレンドした weight 配列 */
export const bw = (a, b, t) => (t <= 0 ? [[a, 1]] : t >= 1 ? [[b, 1]] : [[a, 1 - t], [b, t]]);
/** 3つブレンド */
export const bw3 = (a, wa, b, wb, c, wc) => [[a, wa], [b, wb], [c, wc]];

// ────────────────────────────────────────────────
// 骨鎖に沿ってリングを作るヘルパ
// ────────────────────────────────────────────────
/**
 * 関節列に沿ったチューブのリング列を生成する。
 * joints: [{ p:[x,y,z], r:radius or [rx,rz], bone:index }]
 * subdiv: 関節間の分割数
 * blend:  関節付近でウェイトを混ぜる幅 (0..0.5)
 */
export function chainRings(joints, { subdiv = 4, blend = 0.34, shape = null, taperEnds = 0, up = null } = {}) {
  const pts = [];
  const meta = [];   // 各サンプル点の (segIndex, localT)
  for (let s = 0; s < joints.length - 1; s++) {
    const A = joints[s], B = joints[s + 1];
    const last = s === joints.length - 2;
    const n = subdiv + (last ? 1 : 0);
    for (let k = 0; k < n; k++) {
      const t = k / subdiv;
      pts.push(new THREE.Vector3(
        lerp(A.p[0], B.p[0], t), lerp(A.p[1], B.p[1], t), lerp(A.p[2], B.p[2], t)));
      meta.push({ seg: s, t });
    }
  }
  const F = frames(pts, up || new THREE.Vector3(0, 1, 0));
  const rings = F.map((f, i) => {
    const m = meta[i];
    const A = joints[m.seg], B = joints[m.seg + 1];
    const ra = Array.isArray(A.r) ? A.r : [A.r, A.r];
    const rb = Array.isArray(B.r) ? B.r : [B.r, B.r];
    // 滑らかな半径補間
    const tt = smoothstep(m.t) * 0.35 + m.t * 0.65;
    let rx = lerp(ra[0], rb[0], tt), rz = lerp(ra[1], rb[1], tt);
    if (taperEnds > 0) {
      const g = i / (F.length - 1);
      const k = Math.min(smoothstep(g / taperEnds), smoothstep((1 - g) / taperEnds));
      rx *= lerp(0.55, 1, k); rz *= lerp(0.55, 1, k);
    }
    // ウェイト: 関節をまたぐ所で線形ブレンド
    let bones;
    const bA = A.bone, bB = B.bone;
    if (bA === bB) bones = [[bA, 1]];
    else if (m.t < blend && m.seg > 0) {
      // 前セグメントの骨とも混ぜる
      const prev = joints[m.seg - 1].bone;
      const w = 0.5 - (m.t / blend) * 0.5;
      bones = [[bA, 1 - w], [prev, w]];
    } else if (m.t > 1 - blend) {
      const w = (m.t - (1 - blend)) / blend * 0.5;
      bones = [[bA, 1 - w], [bB, w]];
    } else bones = [[bA, 1]];
    return { P: f.P, N: f.N, B: f.B, T: f.T, rx, rz, bones, shape };
  });
  return rings;
}

// ────────────────────────────────────────────────
// 変形ユーティリティ
// ────────────────────────────────────────────────
/** 頂点位置を関数で書き換える (法線再計算付き) */
export function deform(geo, fn, recompute = true) {
  const p = geo.attributes.position;
  const v = new THREE.Vector3();
  for (let i = 0; i < p.count; i++) {
    v.fromBufferAttribute(p, i);
    fn(v, i, geo);
    p.setXYZ(i, v.x, v.y, v.z);
  }
  p.needsUpdate = true;
  if (recompute) geo.computeVertexNormals();
  return geo;
}

/** 局所的な膨らみ/へこみ (球状ブラシ) */
export function bulge(geo, center, radius, amount, dir = null, falloff = 2) {
  const c = center.isVector3 ? center : new THREE.Vector3(...center);
  return deform(geo, (v) => {
    const d = v.distanceTo(c);
    if (d > radius) return;
    const k = Math.pow(1 - d / radius, falloff) * amount;
    if (dir) v.addScaledVector(dir, k);
    else { const n = v.clone().sub(c); if (n.lengthSq() > 1e-9) v.addScaledVector(n.normalize(), k); }
  }, false);
}

/**
 * 異方性ブラシ: 楕円体状の減衰で頂点を動かす。解剖学的な隆起を作るのに向く。
 * @param center [x,y,z]  @param radii [rx,ry,rz]  @param amount 移動量
 * @param dir 方向 (null なら中心からの放射)  @param power 減衰の鋭さ
 */
export function blob(geo, center, radii, amount, dir = null, power = 2) {
  const c = center.isVector3 ? center : new THREE.Vector3(...center);
  const R = Array.isArray(radii) ? radii : [radii, radii, radii];
  const d = dir ? (dir.isVector3 ? dir.clone().normalize() : new THREE.Vector3(...dir).normalize()) : null;
  return deform(geo, (v) => {
    const ex = (v.x - c.x) / R[0], ey = (v.y - c.y) / R[1], ez = (v.z - c.z) / R[2];
    const q = Math.hypot(ex, ey, ez);
    if (q >= 1) return;
    const k = Math.pow(1 - q * q, power) * amount;
    if (d) v.addScaledVector(d, k);
    else {
      const n = v.clone().sub(c);
      if (n.lengthSq() > 1e-10) v.addScaledVector(n.normalize(), k);
    }
  }, false);
}

/** 稜線ブラシ: 曲線に沿って盛り上げる (鼻筋・眉弓など) */
export function ridge(geo, pts, radius, amount, dir = null, power = 2) {
  const P = pts.map((p) => (p.isVector3 ? p : new THREE.Vector3(...p)));
  const R = Array.isArray(radius) ? radius : [radius, radius, radius];
  const d = dir ? (dir.isVector3 ? dir.clone().normalize() : new THREE.Vector3(...dir).normalize()) : null;
  const amounts = Array.isArray(amount) ? amount : P.map(() => amount);
  const tmpV = new THREE.Vector3(), seg = new THREE.Vector3(), rel = new THREE.Vector3();
  return deform(geo, (v) => {
    let best = Infinity, bestAmt = 0;
    for (let i = 0; i < P.length - 1; i++) {
      seg.copy(P[i + 1]).sub(P[i]);
      rel.copy(v).sub(P[i]);
      const t = clamp01(rel.dot(seg) / Math.max(1e-9, seg.lengthSq()));
      tmpV.copy(P[i]).addScaledVector(seg, t);
      const ex = (v.x - tmpV.x) / R[0], ey = (v.y - tmpV.y) / R[1], ez = (v.z - tmpV.z) / R[2];
      const q = Math.hypot(ex, ey, ez);
      if (q < best) { best = q; bestAmt = lerp(amounts[i], amounts[Math.min(amounts.length - 1, i + 1)], t); }
    }
    if (best >= 1) return;
    const k = Math.pow(1 - best * best, power) * bestAmt;
    if (d) v.addScaledVector(d, k);
    else {
      const n = v.clone().sub(tmpV);
      if (n.lengthSq() > 1e-10) v.addScaledVector(n.normalize(), k);
    }
  }, false);
}

/** 軸方向のスケール勾配 (体型調整) */
export function taper(geo, axis, from, to, sFrom, sTo, other = ['x', 'z']) {
  return deform(geo, (v) => {
    const t = clamp01((v[axis] - from) / (to - from));
    const s = lerp(sFrom, sTo, smoothstep(t));
    for (const a of other) v[a] *= s;
  }, false);
}

/** ねじり */
export function twist(geo, axis, from, to, radFrom, radTo) {
  const other = axis === 'y' ? ['x', 'z'] : axis === 'x' ? ['y', 'z'] : ['x', 'y'];
  return deform(geo, (v) => {
    const t = clamp01((v[axis] - from) / (to - from));
    const a = lerp(radFrom, radTo, t);
    const c = Math.cos(a), s = Math.sin(a);
    const p = v[other[0]], q = v[other[1]];
    v[other[0]] = p * c - q * s;
    v[other[1]] = p * s + q * c;
  }, false);
}

/** ノイズによる微細な非対称ゆらぎ (人工物感を消す) */
export function organicNoise(geo, amount = 0.004, scale = 6, seed = 3) {
  const n = makeNoise2D(seed);
  const nrm = geo.attributes.normal;
  return deform(geo, (v, i) => {
    const k = n.fbm(v.x * scale + 10, v.y * scale, 3) * amount;
    if (nrm) {
      v.x += nrm.getX(i) * k; v.y += nrm.getY(i) * k; v.z += nrm.getZ(i) * k;
    } else { v.multiplyScalar(1 + k); }
  });
}

/** ジオメトリを結合 (skinIndex/skinWeight 対応) */
export function mergeGeos(geos) {
  const list = geos.filter(Boolean);
  if (!list.length) return new THREE.BufferGeometry();
  let vc = 0, ic = 0;
  const hasSkin = list.every((g) => g.attributes.skinIndex);
  const hasUv2 = list.every((g) => g.attributes.uv2);
  for (const g of list) { vc += g.attributes.position.count; ic += g.index ? g.index.count : g.attributes.position.count; }
  const pos = new Float32Array(vc * 3), nor = new Float32Array(vc * 3), uv = new Float32Array(vc * 2);
  const si = hasSkin ? new Uint16Array(vc * 4) : null;
  const sw = hasSkin ? new Float32Array(vc * 4) : null;
  const uv2 = hasUv2 ? new Float32Array(vc * 2) : null;
  const idx = vc > 65535 ? new Uint32Array(ic) : new Uint16Array(ic);
  let vo = 0, io = 0;
  for (const g of list) {
    const c = g.attributes.position.count;
    pos.set(g.attributes.position.array.subarray(0, c * 3), vo * 3);
    if (g.attributes.normal) nor.set(g.attributes.normal.array.subarray(0, c * 3), vo * 3);
    if (g.attributes.uv) uv.set(g.attributes.uv.array.subarray(0, c * 2), vo * 2);
    if (uv2 && g.attributes.uv2) uv2.set(g.attributes.uv2.array.subarray(0, c * 2), vo * 2);
    if (hasSkin) {
      si.set(g.attributes.skinIndex.array.subarray(0, c * 4), vo * 4);
      sw.set(g.attributes.skinWeight.array.subarray(0, c * 4), vo * 4);
    }
    if (g.index) { for (let i = 0; i < g.index.count; i++) idx[io + i] = g.index.array[i] + vo; io += g.index.count; }
    else { for (let i = 0; i < c; i++) idx[io + i] = i + vo; io += c; }
    vo += c;
  }
  const out = new THREE.BufferGeometry();
  out.setAttribute('position', new THREE.BufferAttribute(pos, 3));
  out.setAttribute('normal', new THREE.BufferAttribute(nor, 3));
  out.setAttribute('uv', new THREE.BufferAttribute(uv, 2));
  if (uv2) out.setAttribute('uv2', new THREE.BufferAttribute(uv2, 2));
  if (hasSkin) {
    out.setAttribute('skinIndex', new THREE.BufferAttribute(si, 4));
    out.setAttribute('skinWeight', new THREE.BufferAttribute(sw, 4));
  }
  out.setIndex(new THREE.BufferAttribute(idx, 1));
  return out;
}

/** 既存ジオメトリに一律のスキンウェイトを付与 */
export function assignBone(geo, boneIdx, weightFn = null) {
  const c = geo.attributes.position.count;
  const si = new Uint16Array(c * 4), sw = new Float32Array(c * 4);
  const v = new THREE.Vector3();
  for (let i = 0; i < c; i++) {
    if (weightFn) {
      v.fromBufferAttribute(geo.attributes.position, i);
      const list = weightFn(v, i) || [[boneIdx, 1]];
      writeBones(si, sw, i, list);
    } else { si[i * 4] = boneIdx; sw[i * 4] = 1; }
  }
  geo.setAttribute('skinIndex', new THREE.BufferAttribute(si, 4));
  geo.setAttribute('skinWeight', new THREE.BufferAttribute(sw, 4));
  return geo;
}

/** 法線を平滑化 (角度しきい値なしの単純平均) */
export function smoothNormals(geo, iterations = 1) {
  geo.computeVertexNormals();
  const pos = geo.attributes.position, nor = geo.attributes.normal;
  const key = (i) => `${pos.getX(i).toFixed(4)},${pos.getY(i).toFixed(4)},${pos.getZ(i).toFixed(4)}`;
  for (let it = 0; it < iterations; it++) {
    const groups = new Map();
    for (let i = 0; i < pos.count; i++) {
      const k = key(i);
      if (!groups.has(k)) groups.set(k, []);
      groups.get(k).push(i);
    }
    for (const list of groups.values()) {
      if (list.length < 2) continue;
      let x = 0, y = 0, z = 0;
      for (const i of list) { x += nor.getX(i); y += nor.getY(i); z += nor.getZ(i); }
      const l = Math.hypot(x, y, z) || 1;
      for (const i of list) nor.setXYZ(i, x / l, y / l, z / l);
    }
  }
  nor.needsUpdate = true;
  return geo;
}

/** 板ポリ (髪の房・布のひらひら) */
export function ribbon({ path, widths, bones, twistFn = null, uvRepeat = 1, doubleSided = false, widthDir = null, bow = null }) {
  const F = frames(path);
  const R = F.length;
  const COLS = bow ? 3 : 1;          // 湾曲させる時は幅方向に分割
  const N2 = R * (COLS + 1);
  const pos = new Float32Array(N2 * 3);
  const uv = new Float32Array(N2 * 2);
  const si = new Uint16Array(N2 * 4), sw = new Float32Array(N2 * 4);
  const idx = [];
  for (let i = 0; i < R; i++) {
    const t = i / (R - 1);
    const w = typeof widths === 'function' ? widths(t) : lerp(widths[0], widths[1], t);
    const roll = twistFn ? twistFn(t) : 0;
    let dir;
    if (widthDir) {
      // 指定された幅方向を接線に直交化して使う (髪カードを頭皮に沿わせる等)
      const wd = widthDir(t, i);
      dir = (wd.isVector3 ? wd.clone() : new THREE.Vector3(...wd));
      dir.addScaledVector(F[i].T, -dir.dot(F[i].T));
      if (dir.lengthSq() < 1e-10) dir.copy(F[i].N); else dir.normalize();
      if (roll) {
        const side = new THREE.Vector3().crossVectors(F[i].T, dir).normalize();
        dir.multiplyScalar(Math.cos(roll)).addScaledVector(side, Math.sin(roll)).normalize();
      }
    } else {
      dir = F[i].N.clone().multiplyScalar(Math.cos(roll)).addScaledVector(F[i].B, Math.sin(roll));
    }
    // 板をわずかに湾曲させる (筒状に見せる)
    const curve = bow ? bow(t) : 0;
    const b = typeof bones === 'function' ? bones(t) : bones;
    const nrm = new THREE.Vector3().crossVectors(F[i].T, dir).normalize();
    for (let s = 0; s <= COLS; s++) {
      const k = i * (COLS + 1) + s;
      const u = s / COLS;
      const sgn = (u - 0.5) * 2;
      const lift = curve * (1 - sgn * sgn);
      pos[k * 3] = F[i].P.x + dir.x * w * sgn + nrm.x * lift;
      pos[k * 3 + 1] = F[i].P.y + dir.y * w * sgn + nrm.y * lift;
      pos[k * 3 + 2] = F[i].P.z + dir.z * w * sgn + nrm.z * lift;
      uv[k * 2] = u; uv[k * 2 + 1] = t * uvRepeat;
      writeBones(si, sw, k, b);
    }
    if (i < R - 1) {
      for (let s = 0; s < COLS; s++) {
        const a = i * (COLS + 1) + s, b2 = a + 1, c = a + COLS + 1, d = c + 1;
        idx.push(a, c, b2, b2, c, d);
        if (doubleSided) idx.push(a, b2, c, b2, d, c);
      }
    }
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.BufferAttribute(pos, 3));
  g.setAttribute('uv', new THREE.BufferAttribute(uv, 2));
  g.setAttribute('skinIndex', new THREE.BufferAttribute(si, 4));
  g.setAttribute('skinWeight', new THREE.BufferAttribute(sw, 4));
  g.setIndex(idx);
  g.computeVertexNormals();
  return g;
}

/** 曲面パッチ (布・羽織の身頃) */
export function patch({ rows, cols, fn, uvFn = null }) {
  const vc = (rows + 1) * (cols + 1);
  const pos = new Float32Array(vc * 3), uv = new Float32Array(vc * 2);
  const si = new Uint16Array(vc * 4), sw = new Float32Array(vc * 4);
  const idx = [];
  const v = new THREE.Vector3();
  for (let i = 0; i <= rows; i++) {
    for (let j = 0; j <= cols; j++) {
      const u = j / cols, t = i / rows;
      const res = fn(u, t, v.set(0, 0, 0));
      const k = i * (cols + 1) + j;
      pos[k * 3] = v.x; pos[k * 3 + 1] = v.y; pos[k * 3 + 2] = v.z;
      const st = uvFn ? uvFn(u, t) : [u, t];
      uv[k * 2] = st[0]; uv[k * 2 + 1] = st[1];
      writeBones(si, sw, k, res || [[0, 1]]);
    }
  }
  for (let i = 0; i < rows; i++) for (let j = 0; j < cols; j++) {
    const a = i * (cols + 1) + j, b = a + 1, c = a + cols + 1, d = c + 1;
    idx.push(a, c, b, b, c, d);
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.BufferAttribute(pos, 3));
  g.setAttribute('uv', new THREE.BufferAttribute(uv, 2));
  g.setAttribute('skinIndex', new THREE.BufferAttribute(si, 4));
  g.setAttribute('skinWeight', new THREE.BufferAttribute(sw, 4));
  g.setIndex(idx);
  g.computeVertexNormals();
  return g;
}

/** 面の向きが外向きかを確認し、内向きなら反転する */
export function ensureOutward(geo, center = null) {
  geo.computeVertexNormals();
  const pos = geo.attributes.position, nor = geo.attributes.normal;
  const c = center ? (center.isVector3 ? center : new THREE.Vector3(...center)) : (() => {
    const b = new THREE.Box3().setFromBufferAttribute(pos);
    return b.getCenter(new THREE.Vector3());
  })();
  let dot = 0;
  const step = Math.max(1, Math.floor(pos.count / 400));
  for (let i = 0; i < pos.count; i += step) {
    const dx = pos.getX(i) - c.x, dy = pos.getY(i) - c.y, dz = pos.getZ(i) - c.z;
    dot += dx * nor.getX(i) + dy * nor.getY(i) + dz * nor.getZ(i);
  }
  if (dot < 0) {
    const idx = geo.index;
    if (idx) {
      const a = idx.array;
      for (let i = 0; i < a.length; i += 3) { const t = a[i]; a[i] = a[i + 2]; a[i + 2] = t; }
      idx.needsUpdate = true;
    }
    geo.computeVertexNormals();
  }
  return geo;
}

/** 静的ジオメトリを行列で焼き込む */
export function bake(geo, matrix) { geo.applyMatrix4(matrix); return geo; }
export const M = {
  t: (x, y, z) => new THREE.Matrix4().makeTranslation(x, y, z),
  rx: (a) => new THREE.Matrix4().makeRotationX(a),
  ry: (a) => new THREE.Matrix4().makeRotationY(a),
  rz: (a) => new THREE.Matrix4().makeRotationZ(a),
  s: (x, y = x, z = x) => new THREE.Matrix4().makeScale(x, y, z),
  chain: (...ms) => ms.reduce((acc, m) => acc.multiply(m), new THREE.Matrix4()),
};
