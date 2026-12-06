// Quest Touch grip space relative to the target ray (measured, iwer meta-quest-touch-plus): grip = aim x FLAT_GRIP.
// Used in flat mode to derive a natural grip from the aim pose (Arms), to send a flat player's hands to peers as the
// grip a Touch controller aimed along the ray would report (Net), and to recover the ray from a received grip
// (RemotePlayer: aim = grip x FLAT_AIM).
import * as THREE from 'three';

export const FLAT_GRIP = {
  left: new THREE.Quaternion().setFromRotationMatrix(new THREE.Matrix4().set(0.99255, 0.08617, 0.08617, 0, 0, 0.70711, -0.70711, 0, -0.12187, 0.70184, 0.70184, 0, 0, 0, 0, 1)),
  right: new THREE.Quaternion().setFromRotationMatrix(new THREE.Matrix4().set(0.99255, -0.08617, -0.08617, 0, 0, 0.70711, -0.70711, 0, 0.12187, 0.70184, 0.70184, 0, 0, 0, 0, 1)),
};
/** Inverse of FLAT_GRIP per side: aim = grip x FLAT_AIM[side]. */
export const FLAT_AIM = { left: FLAT_GRIP.left.clone().invert(), right: FLAT_GRIP.right.clone().invert() };
