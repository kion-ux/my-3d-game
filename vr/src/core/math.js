// Shared math helpers, seeded RNG and noise. No per-call allocations in hot helpers.
import * as THREE from 'three';

export const TAU = Math.PI * 2;
export const DEG = Math.PI / 180;
export const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
export const clamp01 = (v) => (v < 0 ? 0 : v > 1 ? 1 : v);
export const lerp = (a, b, t) => a + (b - a) * t;
export const invLerp = (a, b, v) => (b === a ? 0 : (v - a) / (b - a));
export const smoothstep = (a, b, v) => { const t = clamp01((v - a) / (b - a)); return t * t * (3 - 2 * t); };
export const damp = (a, b, lambda, dt) => lerp(a, b, 1 - Math.exp(-lambda * dt));
export const wrapPI = (a) => { a = (a + Math.PI) % TAU; if (a < 0) a += TAU; return a - Math.PI; };
export const sign = (v) => (v < 0 ? -1 : 1);

/** Deterministic PRNG (mulberry32). rng() -> [0,1). */
export function makeRng(seed = 1) {
  let s = seed >>> 0;
  const rng = () => {
    s = (s + 0x6d2b79f5) >>> 0;
    let t = s;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
  rng.range = (a, b) => a + (b - a) * rng();
  rng.int = (a, b) => a + Math.floor(rng() * (b - a + 1));
  rng.pick = (arr) => arr[Math.floor(rng() * arr.length)];
  rng.sign = () => (rng() < 0.5 ? -1 : 1);
  rng.chance = (p) => rng() < p;
  rng.seed = () => s;
  return rng;
}

/** Hash two ints to [0,1). */
export function hash2(x, y, seed = 0) {
  let h = (Math.imul(x | 0, 374761393) + Math.imul(y | 0, 668265263) + Math.imul(seed | 0, 2147483647)) | 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  h ^= h >>> 16;
  return (h >>> 0) / 4294967296;
}

/** Smooth 2D value noise in [-1,1]. */
export function valueNoise2(x, y, seed = 0) {
  const xi = Math.floor(x), yi = Math.floor(y);
  const xf = x - xi, yf = y - yi;
  const u = xf * xf * (3 - 2 * xf), v = yf * yf * (3 - 2 * yf);
  const a = hash2(xi, yi, seed), b = hash2(xi + 1, yi, seed), c = hash2(xi, yi + 1, seed), d = hash2(xi + 1, yi + 1, seed);
  return (lerp(lerp(a, b, u), lerp(c, d, u), v)) * 2 - 1;
}

/** Fractal (fbm) value noise in roughly [-1,1]. */
export function fbm2(x, y, octaves = 4, seed = 0, lacunarity = 2, gain = 0.5) {
  let amp = 1, freq = 1, sum = 0, norm = 0;
  for (let i = 0; i < octaves; i++) {
    sum += amp * valueNoise2(x * freq, y * freq, seed + i * 17);
    norm += amp; amp *= gain; freq *= lacunarity;
  }
  return sum / norm;
}

// Shared temporaries. Each module should prefer its own module-level temps; these are for short leaf helpers only.
export const V1 = new THREE.Vector3();
export const V2 = new THREE.Vector3();
export const Q1 = new THREE.Quaternion();
export const UP = new THREE.Vector3(0, 1, 0);
export const ZERO = new THREE.Vector3(0, 0, 0);

/** Distance from point p to segment ab (THREE.Vector3s). */
export function distPointSegment(p, a, b) {
  const abx = b.x - a.x, aby = b.y - a.y, abz = b.z - a.z;
  const apx = p.x - a.x, apy = p.y - a.y, apz = p.z - a.z;
  const len2 = abx * abx + aby * aby + abz * abz;
  let t = len2 > 0 ? (apx * abx + apy * aby + apz * abz) / len2 : 0;
  t = clamp01(t);
  const dx = apx - abx * t, dy = apy - aby * t, dz = apz - abz * t;
  return Math.sqrt(dx * dx + dy * dy + dz * dz);
}

/** Random unit vector into out using rng. */
export function randomUnit(rng, out) {
  const z = rng() * 2 - 1, a = rng() * TAU, r = Math.sqrt(1 - z * z);
  return out.set(r * Math.cos(a), z, r * Math.sin(a));
}

/** Yaw (radians) of a quaternion's forward (-Z) projected on XZ. */
const _fwd = new THREE.Vector3();
export function yawOf(quat) {
  _fwd.set(0, 0, -1).applyQuaternion(quat);
  return Math.atan2(-_fwd.x, -_fwd.z);
}

/** Simple fixed-capacity object pool. */
export class Pool {
  constructor(factory, size) { this.items = []; this.free = []; for (let i = 0; i < size; i++) { const o = factory(i); this.items.push(o); this.free.push(o); } }
  get() { return this.free.pop() || null; }
  release(o) { this.free.push(o); }
}
