// Pure IK / spring helpers for arms and legs (no DOM, unit-tested in Node: tests/unit/ik.test.mjs).
import * as THREE from 'three';

const _d = new THREE.Vector3(), _p = new THREE.Vector3(), _t = new THREE.Vector3();

/**
 * Soft reach limit: maps a raw distance to a chain length that approaches `max` asymptotically.
 * Below `soft * max` the distance is unchanged; above it is compressed smoothly (no popping at full extension).
 */
export function softReach(dist, max, soft = 0.9) {
  const a = max * soft;
  if (dist <= a) return dist;
  const b = max - a;
  return a + b * (1 - Math.exp(-(dist - a) / b));
}

/**
 * Two-bone IK. root -> (l1) -> mid -> (l2) -> end. The end is placed at `target`, or as close as the chain allows
 * (soft-clamped to the reach, and kept above |l1 - l2|). The middle joint is put on the side of `pole` (a direction,
 * need not be normalised or perpendicular). Results: outMid (joint), outEnd (actual end position).
 * Returns the bend-plane normal independent quantities in `info`: { reach (0..1 of max), clamped (bool) }.
 */
export function solveTwoBone(root, target, pole, l1, l2, outMid, outEnd, info = null) {
  _d.subVectors(target, root);
  const raw = _d.length();
  const max = l1 + l2, min = Math.abs(l1 - l2) + 1e-4;
  let dist = softReach(raw, max * 0.999, 0.92);
  if (dist < min) dist = min;
  if (raw > 1e-6) _d.multiplyScalar(1 / raw); else _d.set(0, -1, 0);
  // pole component perpendicular to the root->target axis (stable fallbacks when nearly parallel)
  _p.copy(pole).addScaledVector(_d, -pole.dot(_d));
  if (_p.lengthSq() < 1e-8) {
    _t.set(0, -1, 0); _p.copy(_t).addScaledVector(_d, -_t.dot(_d));
    if (_p.lengthSq() < 1e-8) { _t.set(1, 0, 0); _p.copy(_t).addScaledVector(_d, -_t.dot(_d)); }
  }
  _p.normalize();
  const a = (l1 * l1 - l2 * l2 + dist * dist) / (2 * dist);       // distance of the joint's projection from the root
  const h = Math.sqrt(Math.max(0, l1 * l1 - a * a));
  outMid.copy(root).addScaledVector(_d, a).addScaledVector(_p, h);
  outEnd.copy(root).addScaledVector(_d, dist);
  if (info) { info.reach = dist / max; info.clamped = raw > dist + 1e-5; info.excess = Math.max(0, raw - dist); }
  return outMid;
}

const _x = new THREE.Vector3(), _y = new THREE.Vector3(), _z = new THREE.Vector3(), _m = new THREE.Matrix4();
/**
 * Quaternion whose local +Y axis points along `yDir` and whose local +X axis is as close as possible to `xHint`.
 * (Bind space of the limb geometry: bones run along Y, see Arms.js / HumanoidBuilder.js.)
 */
export function frameYX(yDir, xHint, out) {
  _y.copy(yDir).normalize();
  _x.copy(xHint).addScaledVector(_y, -xHint.dot(_y));
  if (_x.lengthSq() < 1e-10) { _x.set(1, 0, 0).addScaledVector(_y, -_y.x); if (_x.lengthSq() < 1e-10) _x.set(0, 0, 1); }
  _x.normalize();
  _z.crossVectors(_x, _y);
  _m.makeBasis(_x, _y, _z);
  return out.setFromRotationMatrix(_m);
}

/** Signed angle (radians) from vector a to vector b around `axis` (all need not be unit; a, b are projected). */
export function signedAngle(a, b, axis) {
  _x.copy(a).addScaledVector(axis, -a.dot(axis) / axis.lengthSq());
  _y.copy(b).addScaledVector(axis, -b.dot(axis) / axis.lengthSq());
  _z.crossVectors(_x, _y);
  return Math.atan2(_z.dot(axis) / Math.sqrt(axis.lengthSq()), _x.dot(_y));
}

/** Critically damped spring toward a target (scalar). state = { x, v }. */
export function springTo(state, target, freq, dt) {
  const w = freq * 6.2832, f = 1 + 2 * dt * w, ww = w * w, hww = dt * ww, hhww = dt * hww;
  const det = 1 / (f + hhww);
  const x = (f * state.x + dt * state.v + hhww * target) * det;
  const v = (state.v + hww * (target - state.x)) * det;
  state.x = x; state.v = v;
  return x;
}

/**
 * Quaternion whose local +Z axis points along `zDir` and whose local +Y axis is as close as possible to `yHint`
 * (limb frames: Z runs along the bone toward its parent joint, Y is the "dorsal" side; X = Y x Z).
 */
export function frameZY(zDir, yHint, out) {
  _z.copy(zDir).normalize();
  _y.copy(yHint).addScaledVector(_z, -yHint.dot(_z));
  if (_y.lengthSq() < 1e-10) { _y.set(0, 1, 0).addScaledVector(_z, -_z.y); if (_y.lengthSq() < 1e-10) _y.set(1, 0, 0); }
  _y.normalize();
  _x.crossVectors(_y, _z);
  _m.makeBasis(_x, _y, _z);
  return out.setFromRotationMatrix(_m);
}
