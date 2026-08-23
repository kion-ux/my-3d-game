// ============================================================
// 汎用ユーティリティ
// ============================================================
import * as THREE from 'three';

export const TAU = Math.PI * 2;
export const DEG = Math.PI / 180;

export const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
export const clamp01 = (v) => (v < 0 ? 0 : v > 1 ? 1 : v);
export const lerp = (a, b, t) => a + (b - a) * t;
export const invLerp = (a, b, v) => (b - a === 0 ? 0 : (v - a) / (b - a));
export const remap = (v, a, b, c, d) => lerp(c, d, clamp01(invLerp(a, b, v)));
export const smoothstep = (t) => { t = clamp01(t); return t * t * (3 - 2 * t); };
export const smootherstep = (t) => { t = clamp01(t); return t * t * t * (t * (t * 6 - 15) + 10); };
export const easeOutCubic = (t) => 1 - Math.pow(1 - t, 3);
export const easeInCubic = (t) => t * t * t;
export const easeOutQuint = (t) => 1 - Math.pow(1 - t, 5);
export const easeInOutQuad = (t) => (t < .5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2);
export const easeOutBack = (t, s = 1.70158) => 1 + (s + 1) * Math.pow(t - 1, 3) + s * Math.pow(t - 1, 2);
export const easeOutElastic = (t) => {
  if (t === 0 || t === 1) return t;
  const c = TAU / 3;
  return Math.pow(2, -10 * t) * Math.sin((t * 10 - 0.75) * c) + 1;
};
export const easeOutExpo = (t) => (t === 1 ? 1 : 1 - Math.pow(2, -10 * t));
export const easeInExpo = (t) => (t === 0 ? 0 : Math.pow(2, 10 * t - 10));
// 打撃のインパクト曲線: 溜め→爆発→余韻
export const impactCurve = (t) => {
  if (t < 0.28) return easeInCubic(t / 0.28) * -0.22;
  const u = (t - 0.28) / 0.72;
  return easeOutQuint(u);
};

/** フレームレート非依存の指数減衰補間 */
export const damp = (a, b, lambda, dt) => lerp(a, b, 1 - Math.exp(-lambda * dt));
export const dampAngle = (a, b, lambda, dt) => a + shortAngle(a, b) * (1 - Math.exp(-lambda * dt));

/** -PI..PI に正規化 */
export const wrapPI = (a) => {
  a = (a + Math.PI) % TAU;
  if (a < 0) a += TAU;
  return a - Math.PI;
};
export const shortAngle = (from, to) => wrapPI(to - from);

export const rand = (a = 1, b) => (b === undefined ? Math.random() * a : a + Math.random() * (b - a));
export const randInt = (a, b) => Math.floor(rand(a, b + 1));
export const randSign = () => (Math.random() < .5 ? -1 : 1);
export const pick = (arr) => arr[(Math.random() * arr.length) | 0];
export const shuffle = (arr) => {
  for (let i = arr.length - 1; i > 0; i--) {
    const j = (Math.random() * (i + 1)) | 0;
    [arr[i], arr[j]] = [arr[j], arr[i]];
  }
  return arr;
};
/** ガウス分布 (Box-Muller) */
export const gauss = (mean = 0, sd = 1) => {
  let u = 0, v = 0;
  while (u === 0) u = Math.random();
  while (v === 0) v = Math.random();
  return mean + sd * Math.sqrt(-2 * Math.log(u)) * Math.cos(TAU * v);
};

/** 決定論的な擬似乱数 (mulberry32) */
export function makeRNG(seed = 1337) {
  let a = seed >>> 0;
  const f = () => {
    a |= 0; a = (a + 0x6D2B79F5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
  f.range = (lo, hi) => lo + f() * (hi - lo);
  f.int = (lo, hi) => Math.floor(f.range(lo, hi + 1));
  f.pick = (arr) => arr[Math.floor(f() * arr.length)];
  f.sign = () => (f() < .5 ? -1 : 1);
  return f;
}

/** 2D値ノイズ (テクスチャ生成用) */
export function makeNoise2D(seed = 1) {
  const rng = makeRNG(seed);
  const P = new Uint8Array(512);
  const perm = new Uint8Array(256);
  for (let i = 0; i < 256; i++) perm[i] = i;
  for (let i = 255; i > 0; i--) { const j = rng.int(0, i); const t = perm[i]; perm[i] = perm[j]; perm[j] = t; }
  for (let i = 0; i < 512; i++) P[i] = perm[i & 255];
  const grad = (h, x, y) => {
    switch (h & 3) {
      case 0: return x + y; case 1: return -x + y; case 2: return x - y; default: return -x - y;
    }
  };
  const fade = (t) => t * t * t * (t * (t * 6 - 15) + 10);
  const noise = (x, y) => {
    const X = Math.floor(x) & 255, Y = Math.floor(y) & 255;
    x -= Math.floor(x); y -= Math.floor(y);
    const u = fade(x), v = fade(y);
    const aa = P[P[X] + Y], ab = P[P[X] + Y + 1];
    const ba = P[P[X + 1] + Y], bb = P[P[X + 1] + Y + 1];
    return lerp(
      lerp(grad(aa, x, y), grad(ba, x - 1, y), u),
      lerp(grad(ab, x, y - 1), grad(bb, x - 1, y - 1), u), v
    );
  };
  noise.fbm = (x, y, oct = 4, lac = 2, gain = .5) => {
    let s = 0, amp = .5, f = 1, norm = 0;
    for (let i = 0; i < oct; i++) { s += noise(x * f, y * f) * amp; norm += amp; amp *= gain; f *= lac; }
    return s / norm;
  };
  /** リッジノイズ: 岩肌や布のしわ向き */
  noise.ridge = (x, y, oct = 4) => {
    let s = 0, amp = .5, f = 1, norm = 0;
    for (let i = 0; i < oct; i++) {
      s += (1 - Math.abs(noise(x * f, y * f))) * amp; norm += amp; amp *= .5; f *= 2;
    }
    return s / norm;
  };
  return noise;
}

/** 円形にゆらぐ疑似ノイズ (時間ベース、軽量) */
export function wobble(t, seed = 0) {
  return Math.sin(t * 1.7 + seed) * .5 + Math.sin(t * 2.9 + seed * 2.3) * .3 + Math.sin(t * 5.3 + seed * .7) * .2;
}

/** 使い回し用の一時オブジェクト (GC 回避) */
export const tmp = {
  v1: new THREE.Vector3(), v2: new THREE.Vector3(), v3: new THREE.Vector3(),
  v4: new THREE.Vector3(), v5: new THREE.Vector3(), v6: new THREE.Vector3(),
  q1: new THREE.Quaternion(), q2: new THREE.Quaternion(), q3: new THREE.Quaternion(),
  m1: new THREE.Matrix4(), m2: new THREE.Matrix4(),
  e1: new THREE.Euler(), c1: new THREE.Color(), c2: new THREE.Color(),
  box: new THREE.Box3(), sph: new THREE.Sphere(),
};

/** オブジェクトプール */
export class Pool {
  constructor(factory, reset, initial = 0) {
    this.factory = factory; this.reset = reset;
    this.free = []; this.used = new Set();
    for (let i = 0; i < initial; i++) this.free.push(factory());
  }
  get() {
    const o = this.free.pop() || this.factory();
    this.used.add(o); return o;
  }
  release(o) {
    if (!this.used.has(o)) return;
    this.used.delete(o); this.reset?.(o); this.free.push(o);
  }
  releaseAll() { for (const o of [...this.used]) this.release(o); }
}

/** 線分と球の交差判定 (スイープ攻撃判定用) */
export function segmentSphere(p0, p1, center, radius) {
  const dx = p1.x - p0.x, dy = p1.y - p0.y, dz = p1.z - p0.z;
  const fx = p0.x - center.x, fy = p0.y - center.y, fz = p0.z - center.z;
  const a = dx * dx + dy * dy + dz * dz;
  if (a < 1e-9) return fx * fx + fy * fy + fz * fz <= radius * radius ? 0 : -1;
  const b = 2 * (fx * dx + fy * dy + fz * dz);
  const c = fx * fx + fy * fy + fz * fz - radius * radius;
  const disc = b * b - 4 * a * c;
  if (disc < 0) return -1;
  const sq = Math.sqrt(disc);
  const t1 = (-b - sq) / (2 * a), t2 = (-b + sq) / (2 * a);
  if (t1 >= 0 && t1 <= 1) return t1;
  if (t2 >= 0 && t2 <= 1) return t2;
  if (t1 < 0 && t2 > 1) return 0;
  return -1;
}

/** 扇形判定: origin から forward 方向、角度 halfAngle、半径 radius 内に target があるか */
export function inCone(origin, forward, target, radius, halfAngleCos) {
  const dx = target.x - origin.x, dz = target.z - origin.z;
  const d2 = dx * dx + dz * dz;
  if (d2 > radius * radius) return false;
  if (d2 < 1e-6) return true;
  const inv = 1 / Math.sqrt(d2);
  return (dx * inv * forward.x + dz * inv * forward.z) >= halfAngleCos;
}

/** 平面上の距離 (XZ) */
export const distXZ = (a, b) => Math.hypot(a.x - b.x, a.z - b.z);
export const distXZ2 = (a, b) => { const dx = a.x - b.x, dz = a.z - b.z; return dx * dx + dz * dz; };

/** 数値の桁区切り */
export const fmt = (n) => Math.round(n).toLocaleString('en-US');

/** 時間管理付きイベントバス */
export class Emitter {
  constructor() { this.map = new Map(); }
  on(k, fn) { (this.map.get(k) ?? this.map.set(k, []).get(k)).push(fn); return () => this.off(k, fn); }
  off(k, fn) { const a = this.map.get(k); if (!a) return; const i = a.indexOf(fn); if (i >= 0) a.splice(i, 1); }
  emit(k, ...args) { const a = this.map.get(k); if (!a) return; for (let i = a.length - 1; i >= 0; i--) a[i](...args); }
  clear() { this.map.clear(); }
}

/** 簡易タイマー集合 (dt 駆動) */
export class Timers {
  constructor() { this.list = []; }
  after(sec, fn) { const t = { t: sec, fn, repeat: 0 }; this.list.push(t); return t; }
  every(sec, fn) { const t = { t: sec, fn, repeat: sec }; this.list.push(t); return t; }
  cancel(t) { const i = this.list.indexOf(t); if (i >= 0) this.list.splice(i, 1); }
  clear() { this.list.length = 0; }
  update(dt) {
    for (let i = this.list.length - 1; i >= 0; i--) {
      const t = this.list[i];
      t.t -= dt;
      if (t.t <= 0) {
        if (t.repeat > 0) { t.t += t.repeat; t.fn(); }
        else { this.list.splice(i, 1); t.fn(); }
      }
    }
  }
}
