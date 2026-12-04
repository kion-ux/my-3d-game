// Unit tests for src/char/ik.js: two-bone IK reaches targets, clamps out-of-reach targets, pole stays stable.
import * as THREE from 'three';
import assert from 'node:assert/strict';
import { solveTwoBone, softReach, frameZY, frameYX, signedAngle, springTo } from '../../src/char/ik.js';

const V = (x, y, z) => new THREE.Vector3(x, y, z);
const mid = V(0, 0, 0), end = V(0, 0, 0), info = {};
const l1 = 0.30, l2 = 0.26;
let n = 0;
const ok = (name) => { n++; console.log('  ok', name); };

// 1. reachable targets: exact end position, exact bone lengths, joint on the pole side
{
  const root = V(0.2, 1.4, 0), pole = V(0.3, -1, 0.2);
  let seed = 7; const rnd = () => { seed = (seed * 16807) % 2147483647; return seed / 2147483647; };
  for (let i = 0; i < 400; i++) {
    const dir = V(rnd() * 2 - 1, rnd() * 2 - 1, rnd() * 2 - 1).normalize();
    const dist = 0.08 + rnd() * 0.42;                       // inside the soft zone start (0.92 * 0.56 = 0.515)
    const target = root.clone().addScaledVector(dir, dist);
    solveTwoBone(root, target, pole, l1, l2, mid, end, info);
    assert.ok(end.distanceTo(target) < 1e-5, `end reaches target (${end.distanceTo(target)})`);
    assert.ok(Math.abs(mid.distanceTo(root) - l1) < 1e-5, 'upper length kept');
    assert.ok(Math.abs(mid.distanceTo(end) - l2) < 1e-5, 'lower length kept');
    const side = mid.clone().sub(root).addScaledVector(dir, -mid.clone().sub(root).dot(dir));
    const pp = pole.clone().addScaledVector(dir, -pole.dot(dir));
    if (pp.length() > 0.05 && side.length() > 1e-4) assert.ok(side.dot(pp) > 0, 'joint bends toward the pole');
    assert.equal(info.clamped, false);
  }
  ok('reaches 400 random targets with exact bone lengths');
}
// 2. out of reach: clamped on the root->target line, never longer than the chain, monotonic and continuous
{
  const root = V(0, 1.4, 0), pole = V(0, -1, 0);
  let prev = 0;
  for (let d = 0.3; d < 3; d += 0.01) {
    const target = V(0, 1.4, -d);
    solveTwoBone(root, target, pole, l1, l2, mid, end, info);
    const len = end.distanceTo(root);
    assert.ok(len <= l1 + l2 + 1e-9, 'never exceeds the chain length');
    assert.ok(len >= prev - 1e-9, 'monotonic');
    if (prev > 0) assert.ok(len - prev < 0.0101, 'continuous (no popping)');
    assert.ok(Math.abs(end.x) < 1e-9 && Math.abs(end.y - 1.4) < 1e-9, 'stays on the line');
    assert.ok(Math.abs(mid.distanceTo(root) - l1) < 1e-5 && Math.abs(mid.distanceTo(end) - l2) < 1e-5, 'lengths kept when clamped');
    prev = len;
  }
  solveTwoBone(root, V(0, 1.4, -5), pole, l1, l2, mid, end, info);
  assert.ok(info.clamped && info.excess > 4.4, 'reports the excess');
  assert.ok(Math.abs(softReach(0.2, 0.56) - 0.2) < 1e-12 && softReach(100, 0.56) <= 0.56, 'softReach bounds');
  ok('clamps out-of-reach targets softly');
}
// 3. pole stability: small target motion -> small joint motion, also when the target passes near the root / pole axis
{
  const root = V(0, 1.4, 0), pole = V(0.4, -1, 0.3);
  const prevMid = V(0, 0, 0);
  let worst = 0;
  for (let i = 0; i <= 2000; i++) {
    const a = i / 2000 * Math.PI * 4;
    const target = V(Math.sin(a) * 0.3, 1.4 - 0.25 + Math.cos(a * 0.7) * 0.2, -0.2 + Math.cos(a) * 0.25);
    solveTwoBone(root, target, pole, l1, l2, mid, end, info);
    if (i > 0) worst = Math.max(worst, mid.distanceTo(prevMid));
    prevMid.copy(mid);
  }
  assert.ok(worst < 0.02, `elbow moves smoothly (worst step ${worst.toFixed(4)} m)`);
  // degenerate: target exactly along the pole, target at the root
  solveTwoBone(root, V(0, 1.0, 0), V(0, -1, 0), l1, l2, mid, end, info);
  assert.ok(Number.isFinite(mid.x + mid.y + mid.z) && Math.abs(mid.distanceTo(root) - l1) < 1e-5, 'pole parallel to the limb');
  solveTwoBone(root, root.clone(), pole, l1, l2, mid, end, info);
  assert.ok(Number.isFinite(mid.x + mid.y + mid.z + end.x + end.y + end.z), 'target at the root');
  ok('pole stays stable for nearby targets and degenerate cases');
}
// 4. frames, angles, springs
{
  const q = new THREE.Quaternion();
  frameZY(V(1, 2, -0.5), V(0, 1, 0), q);
  const z = V(0, 0, 1).applyQuaternion(q), y = V(0, 1, 0).applyQuaternion(q), x = V(1, 0, 0).applyQuaternion(q);
  assert.ok(z.distanceTo(V(1, 2, -0.5).normalize()) < 1e-6 && Math.abs(y.dot(z)) < 1e-6 && y.y > 0 && x.clone().cross(y).distanceTo(z) < 1e-6, 'frameZY orthonormal, right-handed');
  frameYX(V(0, 0, -3), V(1, 0.2, 0), q);
  assert.ok(V(0, 1, 0).applyQuaternion(q).distanceTo(V(0, 0, -1)) < 1e-6, 'frameYX');
  assert.ok(Math.abs(signedAngle(V(1, 0, 0), V(0, 0, -1), V(0, 1, 0)) - Math.PI / 2) < 1e-6, 'signedAngle +90');
  assert.ok(Math.abs(signedAngle(V(1, 0, 0), V(0, 0, 1), V(0, 1, 0)) + Math.PI / 2) < 1e-6, 'signedAngle -90');
  const s = { x: 0, v: 0 };
  for (let i = 0; i < 300; i++) springTo(s, 1, 3, 1 / 72);
  assert.ok(Math.abs(s.x - 1) < 1e-3 && Math.abs(s.v) < 1e-2, 'spring converges without overshoot blow-up');
  ok('frames, signed angles, springs');
}
console.log(`PASS ik (${n} groups)`);
