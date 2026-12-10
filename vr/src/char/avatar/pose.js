// Pose building blocks of the avatars (all in MODEL space: +Y up, the character faces +Z, +X = its left; bind pose =
// A-pose with identity bone rotations, so a bone's world rotation is simply the rotation away from the bind pose).
//   Pose      : local rotations + forward kinematics on typed arrays (no per-frame allocations)
//   setLimb   : pose a two-bone limb from two directions with a controlled hinge (no candy-wrapper twist)
//   solveLimb : analytic two-bone IK (shoulder/hip fixed, wrist/ankle target, pole direction)
//   idle pose, finger pose tables, clip sampling
import { qmul, qmulInvA, qrot, qframe, qnlerp, qident, qaxis, qcopy, qtwist, clamp } from './qmath.js';

const _a = new Float32Array(4), _b = new Float32Array(4), _c = new Float32Array(4), _v = new Float32Array(3), _w = new Float32Array(3);

export class Pose {
  constructor(asset) {
    const nb = asset.nb;
    this.asset = asset; this.nb = nb;
    this.lq = new Float32Array(nb * 4);
    this.wq = new Float32Array(nb * 4);
    this.wp = new Float32Array(nb * 3);
    this.hip = new Float32Array(3);                  // hip offset from the bind position (model space, metres)
    for (let i = 0; i < nb; i++) this.lq[i * 4 + 3] = 1;
  }

  /** Forward kinematics for bones i0..i1-1 (parents of i0 must be up to date). */
  fk(i0 = 0, i1 = this.nb) {
    const { parent, offset, head } = this.asset, lq = this.lq, wq = this.wq, wp = this.wp;
    for (let i = i0; i < i1; i++) {
      const p = parent[i];
      if (p < 0) {
        qcopy(wq, i * 4, lq, i * 4);
        wp[i * 3] = head[i * 3] + this.hip[0]; wp[i * 3 + 1] = head[i * 3 + 1] + this.hip[1]; wp[i * 3 + 2] = head[i * 3 + 2] + this.hip[2];
      } else {
        qmul(wq, i * 4, wq, p * 4, lq, i * 4);
        qrot(wp, i * 3, wq, p * 4, offset, i * 3);
        wp[i * 3] += wp[p * 3]; wp[i * 3 + 1] += wp[p * 3 + 1]; wp[i * 3 + 2] += wp[p * 3 + 2];
      }
    }
  }

  /** Set the local rotation of bone i from a desired model-space rotation (parent world rotation must be valid). */
  setWorld(i, q, qo = 0) {
    const p = this.asset.parent[i];
    if (p < 0) qcopy(this.lq, i * 4, q, qo); else qmulInvA(this.lq, i * 4, this.wq, p * 4, q, qo);
    qcopy(this.wq, i * 4, q, qo);
  }
}

/**
 * Model-space rotations of a two-bone limb whose first bone points along u and second along f (unit vectors).
 * d1/d2 = bind directions, n0 = bind hinge axis; pole = hint for the hinge when the limb is straight.
 * Writes qa (first bone) and qb (second bone) as rotations from the bind pose.
 */
export function limbRotations(qa, qb, u, f, d1, d2, n0, pole) {
  // hinge axis of the posed limb: u x f, falling back to the pole when nearly straight
  let nx = u[1] * f[2] - u[2] * f[1], ny = u[2] * f[0] - u[0] * f[2], nz = u[0] * f[1] - u[1] * f[0];
  const l = Math.hypot(nx, ny, nz);
  if (l < 0.02 && pole) {
    // straight limb: the bend plane contains the pole; the limb bends AWAY from the pole side of the joint
    const px = -pole[0], py = -pole[1], pz = -pole[2];
    nx = u[1] * pz - u[2] * py; ny = u[2] * px - u[0] * pz; nz = u[0] * py - u[1] * px;
  }
  qframe(_a, 0, u[0], u[1], u[2], nx, ny, nz);
  qframe(_b, 0, d1[0], d1[1], d1[2], n0[0], n0[1], n0[2]);
  _b[0] = -_b[0]; _b[1] = -_b[1]; _b[2] = -_b[2];
  qmul(qa, 0, _a, 0, _b, 0);
  qframe(_a, 0, f[0], f[1], f[2], nx, ny, nz);
  qframe(_b, 0, d2[0], d2[1], d2[2], n0[0], n0[1], n0[2]);
  _b[0] = -_b[0]; _b[1] = -_b[1]; _b[2] = -_b[2];
  qmul(qb, 0, _a, 0, _b, 0);
}

const _u = new Float32Array(3), _f = new Float32Array(3), _qa = new Float32Array(4), _qb = new Float32Array(4);

/**
 * Two-bone IK: root joint at (rx,ry,rz), end target t (array), lengths l1/l2, pole = direction the middle joint
 * points to. Writes the unit directions of both bones to outU / outF. Returns the reach factor (1 = fully stretched).
 */
export function solveTwoBoneDirs(rx, ry, rz, t, l1, l2, pole, outU, outF) {
  let dx = t[0] - rx, dy = t[1] - ry, dz = t[2] - rz;
  let dist = Math.hypot(dx, dy, dz);
  if (dist < 1e-5) { dx = 0; dy = -1; dz = 0; dist = 1e-5; }
  const ux = dx / dist, uy = dy / dist, uz = dz / dist;
  const maxR = (l1 + l2) * 0.999, minR = Math.abs(l1 - l2) + 0.01;
  const d = clamp(dist, minR, maxR);
  const a = (l1 * l1 - l2 * l2 + d * d) / (2 * d);
  const h = Math.sqrt(Math.max(0, l1 * l1 - a * a));
  // pole made perpendicular to the root->target axis
  const pd = pole[0] * ux + pole[1] * uy + pole[2] * uz;
  let px = pole[0] - ux * pd, py = pole[1] - uy * pd, pz = pole[2] - uz * pd;
  let pl = Math.hypot(px, py, pz);
  if (pl < 1e-4) { px = uy; py = -ux; pz = 0; pl = Math.hypot(px, py, pz) || 1; }
  px /= pl; py /= pl; pz /= pl;
  const ex = ux * a + px * h, ey = uy * a + py * h, ez = uz * a + pz * h;        // middle joint relative to the root
  outU[0] = ex / l1; outU[1] = ey / l1; outU[2] = ez / l1;
  const fx = ux * d - ex, fy = uy * d - ey, fz = uz * d - ez, fl = Math.hypot(fx, fy, fz) || 1;
  outF[0] = fx / fl; outF[1] = fy / fl; outF[2] = fz / fl;
  return dist / (l1 + l2);
}

/**
 * Pose an arm of `pose` so the wrist reaches `wrist` (model space) with hand rotation `handQ` (model space).
 * weight blends against the current (animated) arm. Updates lq and FK of the arm chain.
 */
export function armIK(pose, S, wrist, handQ, pole, weight) {
  const A = pose.asset, wq = pose.wq, wp = pose.wp, lq = pose.lq;
  const i1 = S.iArm, i2 = S.iFore, iT = S.iTwist, iH = S.iHand;
  solveTwoBoneDirs(wp[i1 * 3], wp[i1 * 3 + 1], wp[i1 * 3 + 2], wrist, S.lArm, S.lFore, pole, _u, _f);
  limbRotations(_qa, _qb, _u, _f, S.dArm, S.dFore, S.nArm, pole);
  const p = A.parent[i1];
  if (weight < 0.999) {
    qnlerp(_qa, 0, wq, i1 * 4, _qa, 0, weight);
    qnlerp(_qb, 0, wq, i2 * 4, _qb, 0, weight);
    qnlerp(_c, 0, wq, iH * 4, handQ, 0, weight);
  } else qcopy(_c, 0, handQ, 0);
  qmulInvA(lq, i1 * 4, wq, p * 4, _qa, 0); qcopy(wq, i1 * 4, _qa, 0);
  qmulInvA(lq, i2 * 4, _qa, 0, _qb, 0); qcopy(wq, i2 * 4, _qb, 0);
  // hand: local to the forearm; the twist bone carries part of the roll about the forearm axis
  qmulInvA(lq, iH * 4, _qb, 0, _c, 0);
  qtwist(_a, 0, lq, iH * 4, S.dFore[0], S.dFore[1], S.dFore[2]);
  qident(_b, 0);
  qnlerp(lq, iT * 4, _b, 0, _a, 0, 0.6);
  pose.fk(i1, iH + 16);
}

/** Pose a leg so the ankle reaches `ankle` (model space), keeping the foot's world rotation `footQ`. */
export function legIK(pose, S, ankle, footQ, pole) {
  const A = pose.asset, wq = pose.wq, wp = pose.wp, lq = pose.lq;
  const i1 = S.iUpLeg, i2 = S.iLeg, i3 = S.iFoot;
  solveTwoBoneDirs(wp[i1 * 3], wp[i1 * 3 + 1], wp[i1 * 3 + 2], ankle, S.lThigh, S.lShin, pole, _u, _f);
  _w[0] = -pole[0]; _w[1] = -pole[1]; _w[2] = -pole[2];
  limbRotations(_qa, _qb, _u, _f, S.dThigh, S.dShin, S.nLeg, pole);
  const p = A.parent[i1];
  qmulInvA(lq, i1 * 4, wq, p * 4, _qa, 0); qcopy(wq, i1 * 4, _qa, 0);
  qmulInvA(lq, i2 * 4, _qa, 0, _qb, 0); qcopy(wq, i2 * 4, _qb, 0);
  qmulInvA(lq, i3 * 4, _qb, 0, footQ, 0);
  pose.fk(i1, S.iToe + 1);
}

/** Relaxed standing pose (arms hanging, slight elbow bend) as local rotations: Float32Array(nb * 4). */
export function buildIdle(asset) {
  const pose = new Pose(asset);
  pose.fk();
  for (const key of ['left', 'right']) {
    const S = asset.side[key], s = S.sgn;
    const nu = Math.hypot(0.17, 1, 0.03), nf = Math.hypot(0.1, 1, 0.2);
    _u[0] = 0.17 * s / nu; _u[1] = -1 / nu; _u[2] = 0.03 / nu;
    _f[0] = 0.1 * s / nf; _f[1] = -1 / nf; _f[2] = 0.2 / nf;
    limbRotations(_qa, _qb, _u, _f, S.dArm, S.dFore, S.nArm, null);
    pose.setWorld(S.iArm, _qa); pose.setWorld(S.iFore, _qb);
  }
  return pose.lq;
}

// ---------------------------------------------------------------------------------------------- fingers
// Finger poses: curl angles (rad) per finger [thumb, index, middle, ring, pinky] x 3 joints, + spread (rad).
export const FINGER_POSES = {
  relax: { curl: [[0.12, 0.12, 0.12], [0.22, 0.32, 0.2], [0.3, 0.4, 0.24], [0.38, 0.46, 0.26], [0.44, 0.5, 0.28]], spread: 0 },
  open: { curl: [[-0.12, 0, 0], [0, 0.03, 0.02], [0, 0.03, 0.02], [0.02, 0.04, 0.02], [0.03, 0.05, 0.03]], spread: 0.1 },
  cast: { curl: [[-0.22, -0.05, 0.05], [-0.08, 0.12, 0.1], [-0.04, 0.16, 0.12], [0, 0.2, 0.14], [0.02, 0.24, 0.16]], spread: 0.2 },
  grip: { curl: [[0.5, 0.4, 0.55], [1.2, 1.45, 0.75], [1.25, 1.5, 0.8], [1.3, 1.5, 0.8], [1.3, 1.45, 0.8]], spread: -0.03 },
  fist: { curl: [[0.6, 0.5, 0.7], [1.35, 1.6, 0.9], [1.4, 1.65, 0.9], [1.4, 1.65, 0.9], [1.4, 1.6, 0.9]], spread: -0.04 },
  point: { curl: [[0.55, 0.45, 0.6], [0, 0.04, 0.02], [1.35, 1.6, 0.9], [1.4, 1.65, 0.9], [1.4, 1.6, 0.9]], spread: 0 },
  pinch: { curl: [[0.45, 0.25, 0.35], [0.75, 0.85, 0.4], [0.5, 0.6, 0.35], [0.6, 0.65, 0.35], [0.65, 0.7, 0.4]], spread: 0 },
  draw: { curl: [[0.4, 0.3, 0.4], [0.15, 0.2, 0.1], [0.25, 0.3, 0.15], [1.2, 1.4, 0.8], [1.25, 1.4, 0.8]], spread: 0.05 },
  // 剣印 (sword sign, 断弧 tracing): index + middle straight and together, ring + pinky curled under the thumb
  sword: { curl: [[0.55, 0.45, 0.6], [0, 0.04, 0.02], [0, 0.04, 0.02], [1.35, 1.6, 0.9], [1.4, 1.6, 0.9]], spread: -0.05 },
};
FINGER_POSES.ward = FINGER_POSES.open;

/** Write the local rotations of one hand's fingers from a curl table (Float32Array(15)) and a spread angle. */
export function applyFingers(pose, S, curls, spread) {
  const lq = pose.lq;
  for (let f = 0; f < 5; f++) {
    const F = S.fingers[f];
    for (let k = 0; k < 3; k++) {
      const J = F.joints[k], a = curls[f * 3 + k];
      qaxis(lq, J.bone * 4, J.axis[0], J.axis[1], J.axis[2], a);
      if (k === 0 && f > 0 && spread) {
        // fan the fingers about the palm normal: index one way, ring / pinky the other
        qaxis(_a, 0, F.spread[0], F.spread[1], F.spread[2], spread * (1.5 - f) * -1);
        qmul(lq, J.bone * 4, _a, 0, lq, J.bone * 4);
      }
    }
  }
}

// ---------------------------------------------------------------------------------------------- clips
/**
 * Sample a retargeted clip (see CharAsset._retarget) at phase 0..1 into `outQ` (ch * 4 local rotations) and
 * `outHip` (3). Returns the channel count.
 */
export function sampleClip(clip, phase, outQ, outHip) {
  const F = clip.frames, ch = clip.ch;
  let x = (phase - Math.floor(phase)) * (F - 1);
  let i0 = Math.floor(x); if (i0 >= F - 1) { i0 = F - 2; x = F - 1; }
  const t = x - i0, a = i0 * ch * 4, b = a + ch * 4, loc = clip.loc;
  for (let c = 0; c < ch; c++) qnlerp(outQ, c * 4, loc, a + c * 4, loc, b + c * 4, t);
  const h = clip.hip, ha = i0 * 3, hb = ha + 3;
  outHip[0] = h[ha] + (h[hb] - h[ha]) * t; outHip[1] = h[ha + 1] + (h[hb + 1] - h[ha + 1]) * t; outHip[2] = h[ha + 2] + (h[hb + 2] - h[ha + 2]) * t;
  return ch;
}

export { _v as scratchV3 };
