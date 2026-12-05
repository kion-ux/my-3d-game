// Pure helpers of the arsenal library (no game, no DOM, only THREE math) — unit-tested in
// tests/unit/arsenal.test.mjs. Everything here is allocation-free unless it says otherwise.
import * as THREE from 'three';

export const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
export const clamp01 = (v) => (v < 0 ? 0 : v > 1 ? 1 : v);
export const lerp = (a, b, t) => a + (b - a) * t;
/** Smooth 0..1 ease (cubic in-out). */
export const ease = (t) => { t = clamp01(t); return t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2; };

/** Swing strength factor used by every melee spec: k = clamp(speed / div, min, max). */
export function kFactor(speed, div = 3, min = 0.3, max = 2) { return clamp(speed / div, min, max); }

/** Bow draw amount 0..1 from the hand separation (m): 0 at `min`, 1 at `max`. */
export function drawAmount(sep, min = 0.1, max = 0.75) { return clamp01((sep - min) / Math.max(1e-6, max - min)); }

/** Snap a scalar to a grid. */
export function snap1(v, grid) { return grid > 0 ? Math.round(v / grid) * grid : v; }
/** Snap a Vector3 to a grid (in place, or into out). */
export function snapVec(v, grid, out = v) { return out.set(snap1(v.x, grid), snap1(v.y, grid), snap1(v.z, grid)); }

/**
 * Axis-aligned box between two corner points, snapped to `grid`, every extent clamped to [minSize, maxSize].
 * The box grows away from `a` (the anchor) so the anchor corner stays put. Writes centre and size; returns size.
 */
export function boxFromCorners(a, b, grid, minSize, maxSize, outCenter, outSize) {
  const axes = ['x', 'y', 'z'];
  for (let i = 0; i < 3; i++) {
    const k = axes[i];
    const a0 = snap1(a[k], grid);
    let d = snap1(b[k], grid) - a0;
    const s = Math.sign(d) || 1;
    let len = clamp(Math.abs(d), minSize, maxSize);
    if (grid > 0) len = Math.max(minSize, Math.round(len / grid) * grid);
    outSize[k] = len;
    outCenter[k] = a0 + s * len * 0.5;
  }
  return outSize;
}

/** Roll angle of a grip orientation (rad): rotation of the hand's local +X around its forward (-Z). 0 = level. */
const _rx = new THREE.Vector3(), _fw = new THREE.Vector3(), _lv = new THREE.Vector3(), _up = new THREE.Vector3(0, 1, 0);
export function rollOf(quat) {
  _rx.set(1, 0, 0).applyQuaternion(quat);
  _fw.set(0, 0, -1).applyQuaternion(quat);
  _lv.crossVectors(_fw, _up);                        // level "right" for this forward
  if (_lv.lengthSq() < 1e-6) return 0;
  _lv.normalize();
  const s = _rx.dot(_up);                             // + = right side raised
  const c = _rx.dot(_lv);
  return Math.atan2(s, c);
}

/** Closest point on segment ab to p (writes out) and returns the distance. */
export function segmentDistance(p, a, b, out) {
  const abx = b.x - a.x, aby = b.y - a.y, abz = b.z - a.z;
  const l2 = abx * abx + aby * aby + abz * abz;
  let t = l2 > 1e-12 ? ((p.x - a.x) * abx + (p.y - a.y) * aby + (p.z - a.z) * abz) / l2 : 0;
  t = clamp01(t);
  out.set(a.x + abx * t, a.y + aby * t, a.z + abz * t);
  return out.distanceTo(p);
}

/** Do two axis-aligned boxes (centre + full size) overlap (with a margin)? */
export function boxesOverlap(c1, s1, c2, s2, margin = 0) {
  return Math.abs(c1.x - c2.x) * 2 < s1.x + s2.x + margin * 2
    && Math.abs(c1.y - c2.y) * 2 < s1.y + s2.y + margin * 2
    && Math.abs(c1.z - c2.z) * 2 < s1.z + s2.z + margin * 2;
}

/** Ring buffer of recent points with a minimum spacing (drawn strokes, wands). Pre-allocated. */
export class PointTrail {
  constructor(max = 16, spacing = 0.07) { this.max = max; this.spacing = spacing; this.pts = Array.from({ length: max }, () => new THREE.Vector3()); this.n = 0; }
  reset() { this.n = 0; }
  /** Add p if it is at least `spacing` away from the last point; returns true when added. */
  push(p) {
    if (this.n >= this.max) return false;
    if (this.n > 0 && this.pts[this.n - 1].distanceTo(p) < this.spacing) return false;
    this.pts[this.n++].copy(p);
    return true;
  }
  get closed() { return this.n > 3 && this.pts[0].distanceTo(this.pts[this.n - 1]) < this.spacing * 2.2; }
}
