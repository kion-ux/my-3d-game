// Weapon grip archetypes shared by the 100-weapon catalogue (docs/ARSENAL-IMPL.md 'Weapon archetypes'):
//
//   edgeCut  edgeQuality(ctx, st, out, E)  cut quality q = edge alignment x swing-plane steadiness, computed ONCE per
//            frame by meleeStep when melee({ edge }) is set; q goes into info.q, the 'blade:cut' event, gore.strike.
//   grip2    melee({ grip2: { shaft, ... } })  two-hand slide grip: the other hand grips (grip button) anywhere on
//            the shaft; leverage from the hand spacing, blade direction from rear hand -> front hand. Without it:
//            k cap, droop and lag.
//   paired   paired(o)  one def that fills both hands (catalogue twoHanded:true): a melee per hand, shared combo,
//            mirror swings (onMirror), desktop LMB = main hand / RMB = other hand.
//   stick    melee({ stick: { ... } })  stab-and-stick: a thrust (or a wedged bad-edge hit) binds the blade to the
//            piece / body / ground; it stays until released / pulled out / timed out; pieces drag, bodies are pinned.
//
// The pure helpers (edgeAlign, swingNormal, NormalRing, shaftCoord, grip2Lever, stickDepth, twistDelta, mirrorScore)
// have no game dependency and are unit tested (tests/unit/weapon-archetypes.test.mjs).
// Desktop / AI assists (design W8): edge quality 0.9, grip2 = fixed mid-shaft grip without droop, paired desktop
// RMB swings the other hand, mirror = both buttons within the window.
// No allocation per frame: module-level scratch objects; per-hand state objects are created once per equip.
import * as THREE from 'three';
import { tracked, desktop, gripPose, POSE_RAW, POSE_NOHOLD, lock, locked } from './core.js';
import { clamp, clamp01, lerp } from './pure.js';
import { melee } from './weapons.js';

const _p = new THREE.Vector3(), _p2 = new THREE.Vector3(), _v = new THREE.Vector3(), _w = new THREE.Vector3(), _n = new THREE.Vector3();
const _ax = new THREE.Vector3(), _fl = new THREE.Vector3(), _d = new THREE.Vector3();
const _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion(), _q3 = new THREE.Quaternion(), _qi = new THREE.Quaternion();
const _up = new THREE.Vector3(0, 1, 0);
const _fp = new THREE.Vector3(), _fq = new THREE.Quaternion();

/** Edge quality used for desktop (animated swings) and AI hands (design W8 / Q5: no punishment without real hands). */
export const EDGE_ASSIST = 0.9;
/** Default blade flat normal in grip space: ModelBuilder.blade() lies in the YZ plane (thickness along X). */
export const DEFAULT_FLAT = Object.freeze([1, 0, 0]);
const DEG = Math.PI / 180;

/** True for AI stand-in hands (VirtualHand: scripted, buttons from press()). */
export function isAI(ctx) { const h = ctx.hand; return !ctx.local && !!h && h._want !== undefined; }

// =====================================================================================================
// PURE HELPERS (no game, no allocation; vectors are anything with x / y / z)
// =====================================================================================================
/** Edge alignment 0..1: 1 = the edge leads (flat normal perpendicular to the travel), 0 = slapping with the flat. */
export function edgeAlign(flat, dir) {
  return 1 - Math.min(1, Math.abs(flat.x * dir.x + flat.y * dir.y + flat.z * dir.z));
}
/** Swing-plane normal = normalize(axis x dir) into out (zero vector when degenerate, e.g. a pure thrust). */
export function swingNormal(axis, dir, out) {
  const x = axis.y * dir.z - axis.z * dir.y, y = axis.z * dir.x - axis.x * dir.z, z = axis.x * dir.y - axis.y * dir.x;
  const l = Math.hypot(x, y, z);
  if (l < 1e-6) { out.x = 0; out.y = 0; out.z = 0; return out; }
  out.x = x / l; out.y = y / l; out.z = z / l;
  return out;
}
/**
 * Ring of the last N swing-plane normals with their times (per hand). steady(t, n) compares n with the sample
 * taken `lag` seconds earlier: 1 - angle / maxDeg, clamped. Samples older than lag + 0.25 s are ignored (a new
 * swing starts steady); no usable sample -> 1.
 */
export class NormalRing {
  constructor(n = 8) { this.n = n; this.a = new Float32Array(n * 4); this.head = 0; this.count = 0; }
  reset() { this.head = 0; this.count = 0; }
  push(t, nx, ny, nz) {
    const i = this.head * 4, a = this.a;
    a[i] = t; a[i + 1] = nx; a[i + 2] = ny; a[i + 3] = nz;
    this.head = (this.head + 1) % this.n; if (this.count < this.n) this.count++;
  }
  steady(t, nx, ny, nz, lag = 0.08, maxDeg = 30) {
    const a = this.a, n = this.n;
    let pick = -1;
    for (let k = 1; k <= this.count; k++) {
      const i = ((this.head - k) % n + n) % n, age = t - a[i * 4];
      if (age > lag + 0.25) break;
      pick = i;
      if (age >= lag) break;
    }
    if (pick < 0) return 1;
    const j = pick * 4;
    const d = clamp(a[j + 1] * nx + a[j + 2] * ny + a[j + 3] * nz, -1, 1);
    return 1 - clamp01(Math.acos(d) / (maxDeg * DEG));
  }
}
/** Shaft coordinate (grip-space z) of a point in grip space when it lies within tol of the shaft [z0, z1]; NaN otherwise. */
export function shaftCoord(local, shaft, tol = 0.08) {
  const z0 = Math.min(shaft[0], shaft[1]), z1 = Math.max(shaft[0], shaft[1]);
  const s = clamp(local.z, z0, z1);
  return Math.hypot(local.x, local.y, local.z - s) <= tol ? s : NaN;
}
/** Leverage of a two-hand grip: lerp(lever[0], lever[1], |sMain - sOther| / spacing). */
export function grip2Lever(sMain, sOther, spacing, lever = [0.8, 1.4]) {
  return lerp(lever[0], lever[1], clamp01(Math.abs(sMain - sOther) / Math.max(1e-3, spacing)));
}
/** Penetration depth of a stuck blade: how far the tip went past the entry point along the blade axis, clamped. */
export function stickDepth(tip, entry, axis, max = 0.3) {
  return clamp((tip.x - entry.x) * axis.x + (tip.y - entry.y) * axis.y + (tip.z - entry.z) * axis.z, 0, max);
}
/** Signed wrist twist (deg) about axis between two hand side vectors (both roughly perpendicular to axis). */
export function twistDelta(prev, cur, axis) {
  // project both onto the plane perpendicular to the axis
  const pd = prev.x * axis.x + prev.y * axis.y + prev.z * axis.z, cd = cur.x * axis.x + cur.y * axis.y + cur.z * axis.z;
  const ax = prev.x - axis.x * pd, ay = prev.y - axis.y * pd, az = prev.z - axis.z * pd;
  const bx = cur.x - axis.x * cd, by = cur.y - axis.y * cd, bz = cur.z - axis.z * cd;
  const cx = ay * bz - az * by, cy = az * bx - ax * bz, cz = ax * by - ay * bx;
  const sin = cx * axis.x + cy * axis.y + cz * axis.z, cos = ax * bx + ay * by + az * bz;
  if (Math.abs(sin) < 1e-9 && Math.abs(cos) < 1e-9) return 0;
  return Math.atan2(sin, cos) / DEG;
}
/**
 * Mirror score 0..1 of two hand velocities about the body's sagittal plane (unit normal `right`): the left velocity
 * reflected across the plane compared with the right one (cosine, clamped at 0).
 */
export function mirrorScore(vL, vR, right) {
  const d = vL.x * right.x + vL.y * right.y + vL.z * right.z;
  const mx = vL.x - 2 * d * right.x, my = vL.y - 2 * d * right.y, mz = vL.z - 2 * d * right.z;
  const lm = Math.hypot(mx, my, mz), lr = Math.hypot(vR.x, vR.y, vR.z);
  if (lm < 1e-6 || lr < 1e-6) return 0;
  return clamp01((mx * vR.x + my * vR.y + mz * vR.z) / (lm * lr));
}

// =====================================================================================================
// POSE OVERRIDE (core.js gripPose / heldPose read ctx.state.pose = {on, p, q}: grip-local transform)
// =====================================================================================================
function poseOf(ctx) {
  return ctx.state.pose || (ctx.state.pose = { on: false, p: new THREE.Vector3(), q: new THREE.Quaternion() });
}
/** Rotate the held weapon by the WORLD rotation dq about the grip origin (writes the pose override). */
function poseRotateWorld(ctx, dq) {
  const ps = poseOf(ctx);
  gripPose(ctx, _p2, _q3, POSE_RAW | POSE_NOHOLD);
  _qi.copy(_q3).invert();
  ps.q.copy(_qi).multiply(dq).multiply(_q3);
  ps.p.set(0, 0, 0);
  ps.on = true;
}
/** Place the held weapon's pre-hold grip frame at the world pose (pos, quat) regardless of the real hand. */
function posePlaceWorld(ctx, pos, quat) {
  const ps = poseOf(ctx);
  gripPose(ctx, _p2, _q3, POSE_RAW | POSE_NOHOLD);
  _qi.copy(_q3).invert();
  ps.q.copy(_qi).multiply(quat);
  ps.p.subVectors(pos, _p2).applyQuaternion(_qi);
  ps.on = true;
}

// =====================================================================================================
// EDGE CUT
// =====================================================================================================
const EQ = { edge: 1, steady: 1, q: 1, assist: false, flat: new THREE.Vector3(), hasFlat: false, plane: new THREE.Vector3() };
/**
 * Cut quality of the current frame of a melee swing (meleeStep calls it once per frame when cfg.edge is set).
 * st = the melee state (ctx.state.sw: vel = tip velocity this frame), E = cfg.edge {flat, lag 0.08, maxDeg 30}.
 * Writes and returns out {edge, steady, q, assist, flat (world, valid when hasFlat), hasFlat, plane (unit normal)}.
 * Desktop and AI hands: q = EDGE_ASSIST (0.9), hasFlat false (gore treats the blade as aligned).
 */
export function edgeQuality(ctx, st, out = EQ, E = null) {
  const speed = st.vel.length();
  gripPose(ctx, _p, _q);
  _ax.set(0, 0, -1).applyQuaternion(_q);
  if (speed > 1e-4) _d.copy(st.vel).divideScalar(speed); else _d.copy(_ax);
  swingNormal(_ax, _d, out.plane);
  if (!tracked(ctx) || isAI(ctx)) {
    out.edge = EDGE_ASSIST; out.steady = 1; out.q = EDGE_ASSIST; out.assist = true; out.hasFlat = false;
    return out;
  }
  const f = (E && E.flat) || ctx.def?.flat || DEFAULT_FLAT;
  out.flat.set(f[0], f[1], f[2]).applyQuaternion(_q).normalize();
  out.hasFlat = true; out.assist = false;
  out.edge = edgeAlign(out.flat, _d);
  const ring = st._ring || (st._ring = new NormalRing(8));
  const t = ctx.game.time.now, pl = out.plane;
  if (speed > 1 && pl.lengthSq() > 0.5) {
    out.steady = ring.steady(t, pl.x, pl.y, pl.z, E?.lag ?? 0.08, E?.maxDeg ?? 30);
    ring.push(t, pl.x, pl.y, pl.z);
  } else { out.steady = 1; if (speed < 0.5) ring.reset(); }
  out.q = clamp01(out.edge) * clamp01(out.steady);
  return out;
}

// =====================================================================================================
// TWO-HAND SLIDE GRIP (melee option grip2)
// =====================================================================================================
/** Defaults of melee({ grip2 }) (grip-space metres; shaft = [z0, z1] along the blade axis, main hand at z = 0). */
export const GRIP2 = Object.freeze({ shaft: [0.1, -0.4], tol: 0.08, lever: [0.8, 1.4], spacing: 0, capWithout: 0.6, droop: 0.26, lag: 0.06, blend: 0.7 });
function g2State(ctx) {
  return ctx.state.g2 || (ctx.state.g2 = { on: false, s: 0, lever: 1, assist: false, dir: new THREE.Vector3(), has: false });
}
function g2Local(ctx, other, out) {
  gripPose(ctx, _p, _q, POSE_RAW);
  return out.subVectors(other.pos, _p).applyQuaternion(_qi.copy(_q).invert());
}
/** input(ctx) pre-pass (local hands, before telekinesis): a fresh grip press of the OTHER hand on the shaft is ours. */
export function grip2Input(ctx, G) {
  const other = ctx.otherHand, gb = other?.buttons?.grip;
  if (!gb || !gb.fresh || !tracked(ctx)) return;
  const s = shaftCoord(g2Local(ctx, other, _v), G.shaft, G.tol);
  if (Number.isNaN(s)) return;
  gb.consume();
  const g = g2State(ctx);
  g.on = true; g.s = s;
  ctx.haptic(0.3, 20); other.haptic?.(0.45, 30);
}
/** True while the other hand holds the shaft (def.claimsGrip of grip2 weapons). */
export function grip2Holding(ctx) { const g = ctx.state.g2; return !!g && g.on && !g.assist; }
/**
 * Per-frame grip2 step (before meleeStep): slide coordinate, leverage, and the held weapon's orientation
 * (two hands: blade along rear hand -> front hand, blended; one hand: droop + lag). Returns the state.
 */
export function grip2Step(ctx, G, dt) {
  const g = g2State(ctx), other = ctx.otherHand;
  const z0 = Math.min(G.shaft[0], G.shaft[1]), z1 = Math.max(G.shaft[0], G.shaft[1]);
  const spacing = G.spacing || Math.max(0.05, Math.max(Math.abs(z0), Math.abs(z1)));
  g.assist = desktop(ctx) || isAI(ctx);
  if (g.assist) {                                    // W8: fixed mid grip, no droop
    g.on = true; g.s = (z0 + z1) * 0.5 || -spacing * 0.5;
    g.lever = grip2Lever(0, g.s, spacing, G.lever);
    return g;
  }
  const gb = other?.buttons?.grip;
  if (g.on) {
    if (!other || other.connected === false || !gb || !gb.pressed) g.on = false;
    else {
      g2Local(ctx, other, _v);
      const s = clamp(_v.z, z0, z1);
      if (Math.hypot(_v.x, _v.y, _v.z - s) > G.tol * 3) g.on = false;      // the hand left the shaft
      else g.s = s;                                                          // slides along the shaft
    }
  } else if (!ctx.local && gb && gb.pressed && other) {
    // remote / replayed hands: no input pre-pass; a held grip on the shaft counts
    const s = shaftCoord(g2Local(ctx, other, _v), G.shaft, G.tol);
    if (!Number.isNaN(s)) { g.on = true; g.s = s; }
  }
  g.lever = g.on ? grip2Lever(0, g.s, spacing, G.lever) : 1;
  // orientation
  gripPose(ctx, _p, _q, POSE_RAW);
  _ax.set(0, 0, -1).applyQuaternion(_q);                                   // raw blade direction
  if (!g.has) { g.dir.copy(_ax); g.has = true; }
  if (g.on) {
    _w.subVectors(other.pos, _p);
    const l = _w.length();
    if (l > 0.05) {
      _w.divideScalar(l);
      if (_w.dot(_ax) < 0) _w.negate();
      _w.lerp(_ax, 1 - G.blend).normalize();
    } else _w.copy(_ax);
    g.dir.copy(_w);
  } else {
    // one hand: the heavy blade lags behind the wrist and droops
    const k = G.lag > 0 ? 1 - Math.exp(-dt / G.lag) : 1;
    g.dir.lerp(_ax, k).normalize();
    _w.copy(g.dir);
    const hz = Math.hypot(_w.x, _w.z);
    _w.y -= Math.tan(G.droop) * hz;
    _w.normalize();
  }
  if (_w.dot(_ax) < 0.99999) { _q2.setFromUnitVectors(_ax, _w); poseRotateWorld(ctx, _q2); }
  return g;
}
/** Damage factor of a grip2 weapon this frame: k x lever with both hands, else min(k, capWithout). */
export function grip2K(ctx, G, k) {
  const g = ctx.state.g2;
  if (g && g.on) return k * g.lever;
  return Math.min(k, G.capWithout);
}

// =====================================================================================================
// STAB AND STICK (melee option stick)
// =====================================================================================================
/**
 * Defaults of melee({ stick }): on 'both' ('thrust' | 'wedge' | 'both': what binds the blade), hold true (stays
 * while the trigger is held; false = fixed `time`), time 0.4, maxTime 2.5, pull 1.8 (m/s hand speed backward along
 * the blade tears it out), tear 0.35 (m between the hand and the bound grip releases), dragSpeed 3 (m/s: dynamic
 * pieces follow the hand, bodies are dragged), pieces true, bodies true, ground false (tip into the terrain = anchor).
 * Callbacks: onStick(ctx, s) onStuck(ctx, s, dt) onRelease(ctx, s, reason 'pull'|'release'|'time'|'tear'|'gone'|'unequip').
 * s = ctx.state.stuck = { kind 'piece'|'body'|'ground', piece, target, point (world tip, updated), entry (world, at
 *   stick), axis (world blade dir), depth, t, max, twist (deg, signed sum), twistRate (deg/s), pullV (m/s), thrust }.
 */
export const STICK = Object.freeze({ on: 'both', hold: true, time: 0.4, maxTime: 2.5, pull: 1.8, tear: 0.35, dragSpeed: 3, pieces: true, bodies: true, ground: false });

function frameOf(s, outP, outQ) {
  if (s.kind === 'piece') { outP.copy(s.piece.position); outQ.copy(s.piece.quaternion); }
  else if (s.kind === 'body') { const c = s.target; outP.copy(c.position); outQ.setFromAxisAngle(_up, c.yaw || 0); }
  else { outP.set(0, 0, 0); outQ.identity(); }
}
function stuckGone(s) {
  if (s.kind === 'piece') return !s.piece || !s.piece.alive;
  if (s.kind === 'body') return !s.target || !s.target.alive;
  return false;
}
/**
 * Try to bind the blade (called by meleeStep's hit code). kind 'piece' | 'body' | 'ground', obj = piece / combatant
 * / null, point = world contact. Honors S.on (thrust / wedge) except for the ground anchor. Returns true when stuck.
 */
export function stickTry(ctx, cfg, kind, obj, point, info) {
  const S = cfg.stick;
  if (!S || ctx.state.stuck) return false;
  if (kind === 'piece' && !S.pieces) return false;
  if (kind === 'body' && (!S.bodies || !obj || !obj.alive)) return false;
  if (kind === 'ground' && !S.ground) return false;
  if (kind !== 'ground') {
    const ok = S.on === 'thrust' ? info.thrust : S.on === 'wedge' ? info.wedge : (info.thrust || info.wedge);
    if (!ok) return false;
  }
  const s = ctx.state._stk || (ctx.state._stk = {
    kind: '', piece: null, target: null, point: new THREE.Vector3(), entry: new THREE.Vector3(), axis: new THREE.Vector3(),
    cfg: null, depth: 0, t: 0, max: 0, twist: 0, twistRate: 0, pullV: 0, thrust: false,
    lp: new THREE.Vector3(), gp: new THREE.Vector3(), gq: new THREE.Quaternion(), side: new THREE.Vector3(),
  });
  s.cfg = S; s.kind = kind; s.piece = kind === 'piece' ? obj : null; s.target = kind === 'body' ? obj : null;
  s.t = 0; s.max = S.hold ? S.maxTime : S.time; s.twist = 0; s.twistRate = 0; s.pullV = 0; s.thrust = !!info.thrust;
  frameOf(s, _fp, _fq);
  _qi.copy(_fq).invert();
  gripPose(ctx, _p, _q, POSE_NOHOLD);                   // the weapon as drawn now (incl. a grip2 override)
  s.gp.subVectors(_p, _fp).applyQuaternion(_qi);
  s.gq.copy(_qi).multiply(_q);
  // tip: where the blade end is now (it went in at `point`)
  gripPose(ctx, _p2, _q2);
  _ax.set(0, 0, -1).applyQuaternion(_q2);
  const tipDist = (cfg.base ?? 0.1) + (cfg.reach ?? 0.9);
  _v.copy(_p2).addScaledVector(_ax, tipDist);
  s.axis.copy(_ax);
  s.entry.copy(point);
  s.depth = stickDepth(_v, point, _ax, 0.5);
  s.point.copy(_v);
  s.lp.subVectors(_v, _fp).applyQuaternion(_qi);
  s.side.set(1, 0, 0).applyQuaternion(ctx.hand.quat);
  ctx.state.stuck = s;
  if (kind === 'body' && ctx.authority !== false) obj.pin?.(_v, ctx.owner, 0.3, S.dragSpeed);
  ctx.haptic(0.8, 80);
  try { S.onStick?.(ctx, s); } catch (e) { ctx.game.reportError?.('stick.onStick', e); }
  return true;
}
/** Free a stuck blade (reason: see STICK). */
export function stickRelease(ctx, reason = 'release') {
  const s = ctx.state.stuck;
  if (!s) return;
  ctx.state.stuck = null;
  const ps = ctx.state.pose; if (ps) ps.on = false;
  const sw = ctx.state.sw; if (sw) { sw.has = false; sw.active = false; }
  if (s.kind === 'body' && ctx.authority !== false) s.target?.unpin?.(ctx.owner);
  if (reason === 'pull' || reason === 'tear') ctx.haptic(0.6, 50);
  const S = s.cfg;
  try { S?.onRelease?.(ctx, s, reason); } catch (e) { ctx.game.reportError?.('stick.onRelease', e); }
}
/**
 * Per-frame stick step (before meleeStep): keeps the drawn weapon at its binding, drags pieces / pins bodies, and
 * releases on trigger up / pull-out / tear / time / target gone. Returns true while stuck.
 */
export function stickStep(ctx, cfg, dt) {
  const s = ctx.state.stuck, S = cfg.stick;
  if (!s) return false;
  s.cfg = S;
  s.t += dt;
  const h = ctx.hand;
  let reason = null;
  if (stuckGone(s)) reason = 'gone';
  else if (s.t > s.max) reason = 'time';
  else if (S.hold && !ctx.active) reason = 'release';
  if (!reason) {
    frameOf(s, _fp, _fq);
    _p.copy(s.gp).applyQuaternion(_fq).add(_fp);                         // bound grip (world)
    _q.copy(_fq).multiply(s.gq);
    s.point.copy(s.lp).applyQuaternion(_fq).add(_fp);                    // bound tip (world)
    _ax.subVectors(s.point, _p); const L = _ax.length(); if (L > 1e-4) _ax.divideScalar(L); else _ax.copy(s.axis);
    s.axis.copy(_ax);
    gripPose(ctx, _p2, _q2, POSE_RAW | POSE_NOHOLD);                    // the real hand
    s.pullV = tracked(ctx) && h ? -h.vel.dot(_ax) : 0;
    // wrist twist about the blade
    _v.set(1, 0, 0).applyQuaternion(h ? h.quat : _q2);
    const dd = twistDelta(s.side, _v, _ax);
    s.side.copy(_v);
    s.twist += dd; s.twistRate = dt > 0 ? dd / dt : 0;
    const sep = _p2.distanceTo(_p);
    if (S.hold && s.pullV > S.pull) reason = 'pull';
    else if (sep > S.tear * (s.kind === 'piece' && !s.piece.static ? 2 : 1)) reason = 'tear';
    else {
      // drag what the blade is in toward where the hand carries it
      if (ctx.authority !== false) {
        if (s.kind === 'piece' && !s.piece.static && s.piece.body) {
          _w.subVectors(_p2, _p).divideScalar(Math.max(dt, 1 / 90));
          if (_w.length() > S.dragSpeed) _w.setLength(S.dragSpeed);
          const lv = s.piece.body.linvel();
          s.piece.body.setLinvel({ x: _w.x, y: Math.max(_w.y, lv.y), z: _w.z }, true);
        } else if (s.kind === 'body') {
          _w.subVectors(_p2, _p).add(s.point);                           // the tip where the hand would carry it
          s.target.pin?.(_w, ctx.owner, 0.3, S.dragSpeed);
        }
      }
      posePlaceWorld(ctx, _p, _q);
      try { S.onStuck?.(ctx, s, dt); } catch (e) { ctx.game.reportError?.('stick.onStuck', e); }
      return true;
    }
  }
  stickRelease(ctx, reason);
  return false;
}

/**
 * melee() pre-step: resets the pose override, then grip2 and stick write it (stick wins while stuck).
 * Called by melee().update before meleeStep (weapons.js hook).
 */
export function gripsPre(ctx, cfg, dt) {
  const ps = ctx.state.pose; if (ps) ps.on = false;
  if (cfg.grip2) grip2Step(ctx, cfg.grip2, dt);
  if (cfg.stick) stickStep(ctx, cfg, dt);
}
/** melee() unequip / cancel: release a stuck blade, drop the grip2 hold and the pose override. */
export function gripsEnd(ctx, reason = 'unequip') {
  if (ctx.state.stuck) stickRelease(ctx, reason);
  const g = ctx.state.g2; if (g) { g.on = false; g.has = false; }
  const ps = ctx.state.pose; if (ps) ps.on = false;
}

// =====================================================================================================
// PAIRED (one def, a weapon in each hand)
// =====================================================================================================
/**
 * Paired weapons: spread into a def whose catalogue entry is twoHanded:true. Each hand runs its own melee (same
 * options; `left: {...}` overrides for the left-hand weapon). The other hand's model is the def's model (mirrored)
 * through offhandModel. Options (o.paired): combo 0.8 (s window for alternating hits), comboStep 0.12, comboMax 1.6
 * (k multiplier), mirrorSpeed 3 (m/s both hands), mirrorWindow 0.2 (s), mirrorMin 0.7, lockout 1 (s after a mirror).
 * Callbacks: onMirror(ctx, score, M) with M = {mid, tipMain, tipOther, velMain, velOther} (world, reused);
 *   onAlternate(ctx, n, side) when the alternating combo grows. Every melee callback receives the hand's ctx
 *   (ctx.side = the hand that swung; for the other hand it is a proxy ctx: ctx.paired === 'other').
 * Desktop: LMB swings the main hand, RMB the other one; both within the window = mirror (score 1).
 * Helpers: pairedMirror(ctx) -> last mirror score 0..1 (within the window), pairedAlternate(ctx) -> combo count.
 */
export function paired(o = {}) {
  const P = { combo: 0.8, comboStep: 0.12, comboMax: 1.6, mirrorSpeed: 3, mirrorWindow: 0.2, mirrorMin: 0.7, lockout: 1, ...(o.paired || {}) };
  const comboMul = (ctx) => { const c = pairState(ctx.paired === 'other' ? ctx._main : ctx); return Math.min(P.comboMax, 1 + P.comboStep * c.n); };
  const onHit = (ctx, c, p, k, info) => {
    const main = ctx.paired === 'other' ? ctx._main : ctx, ps = pairState(main), now = ctx.game.time.now;
    if (ps.lastSide && ps.lastSide !== ctx.side && now - ps.lastT < P.combo) { ps.n++; P.onAlternate?.(ctx, ps.n, ctx.side); }
    else if (now - ps.lastT >= P.combo) ps.n = 0;
    ps.lastSide = ctx.side; ps.lastT = now;
    (ctx.paired === 'other' && o.left?.onHit ? o.left.onHit : o.onHit)?.(ctx, c, p, k, info);
  };
  const mk = (extra) => melee({ ...o, ...extra, onHit, kMul: (ctx, info, k) => comboMul(ctx) * (extra.kMul || o.kMul ? (extra.kMul || o.kMul)(ctx, info, k) : 1) });
  const R = mk({}), L = o.left ? mk(o.left) : R;
  return {
    arch: 'paired', offhandModel: true, meleeGore: R.meleeGore,      // gore G6
    equip(ctx) { R.equip(ctx); L.equip(pairSub(ctx)); },
    unequip(ctx) { R.unequip(ctx); L.unequip(pairSub(ctx)); },
    cancel(ctx) { R.cancel?.(ctx); L.cancel?.(pairSub(ctx)); },
    press(ctx) { R.press(ctx); pairMark(ctx, ctx.side, true); },
    hold(ctx, dt) { R.hold(ctx, dt); },
    release(ctx) { R.release(ctx); },
    input(ctx) { R.input?.(ctx); },
    claimsGrip(ctx) { return !!R.claimsGrip?.(ctx); },
    update(ctx, dt) {
      R.update(ctx, dt);
      const sub = pairSub(ctx);
      if (!sub.hand || sub.hand.connected === false || ctx.owner?.handDisabled?.[sub.side] > 0) return;
      // the other hand's trigger is ignored by its own caster (twoHanded): read it here
      const trig = sub.hand.buttons?.trigger, ps = pairState(ctx);
      const down = !!trig && trig.pressed;
      if (down && !ps.otherDown) {
        L.press(sub);                                   // desktop: starts the other hand's swing animation
        pairMark(ctx, sub.side, true);
      } else if (!down && ps.otherDown) L.release?.(sub);
      ps.otherDown = down;
      L.update(sub, dt);
      pairMirrorStep(ctx, sub, P);
    },
    execute(ctx, pl) { R.execute(ctx, pl); },
  };
}
const _M = { mid: new THREE.Vector3(), tipMain: new THREE.Vector3(), tipOther: new THREE.Vector3(), velMain: new THREE.Vector3(), velOther: new THREE.Vector3(), score: 0 };
function pairState(ctx) {
  return ctx.state.pc || (ctx.state.pc = { n: 0, lastSide: null, lastT: -99, otherDown: false, fastR: -99, fastL: -99, vR: new THREE.Vector3(), vL: new THREE.Vector3(), mirrorT: -99, mirror: 0, deskR: -99, deskL: -99 });
}
/** Proxy HandCtx for the other hand (cached per equip): hand / otherHand swapped, own state, casts through ctx. */
export function pairSub(ctx) {
  let sub = ctx.state._pairSub;
  if (sub && sub._main === ctx) return sub;
  sub = Object.create(ctx);
  const other = ctx.side === 'left' ? 'right' : 'left';
  Object.defineProperties(sub, {
    _main: { value: ctx },
    paired: { value: 'other' },
    side: { value: other },
    state: { value: {} },
    hand: { get() { return ctx.otherHand; } },
    otherHand: { get() { return ctx.hand; } },
    active: { get() { return !!ctx.otherHand?.buttons?.trigger?.pressed; } },
    cast: { value: (origin, dir, power, extra) => ctx.cast(origin, dir, power, extra) },
  });
  Object.defineProperty(ctx.state, '_pairSub', { value: sub, writable: true, configurable: true, enumerable: false });
  return sub;
}
function pairMark(ctx, side, desk) {
  if (!desk || !desktop(ctx)) return;
  const ps = pairState(ctx), now = ctx.game.time.now;
  if (side === 'right') ps.deskR = now; else ps.deskL = now;
}
function pairMirrorStep(ctx, sub, P) {
  const ps = pairState(ctx), now = ctx.game.time.now, main = ctx.hand, oth = sub.hand;
  if (!main || !oth) return;
  let score = 0;
  if (desktop(ctx)) {
    if (Math.abs(ps.deskR - ps.deskL) < P.mirrorWindow && Math.min(ps.deskR, ps.deskL) > ps.mirrorT) score = 1;
  } else {
    const vR = ctx.side === 'right' ? main.vel : oth.vel, vL = ctx.side === 'right' ? oth.vel : main.vel;
    if (vR.length() > P.mirrorSpeed) { ps.fastR = now; ps.vR.copy(vR); }
    if (vL.length() > P.mirrorSpeed) { ps.fastL = now; ps.vL.copy(vL); }
    if (now - ps.fastR < P.mirrorWindow && now - ps.fastL < P.mirrorWindow && now - ps.mirrorT > P.lockout) {
      // sagittal plane normal = the body's right: from the look direction (local player) or the owner's yaw
      const cam = ctx.local ? ctx.game.rig?.camera : null;
      if (cam) { cam.getWorldDirection(_fl); _n.set(-_fl.z, 0, _fl.x); }
      else { const yaw = ctx.owner?.yaw ?? 0; _n.set(Math.cos(yaw), 0, -Math.sin(yaw)); }   // (the sign is irrelevant)
      if (_n.lengthSq() < 1e-6) _n.set(1, 0, 0);
      _n.normalize();
      score = mirrorScore(ps.vL, ps.vR, _n);
      if (score < P.mirrorMin) score = 0;
    }
  }
  if (score > 0 && !locked(ctx, 'mirror')) {
    lock(ctx, 'mirror', P.lockout);
    ps.mirrorT = now; ps.mirror = score;
    const swM = ctx.state.sw, swO = sub.state.sw;
    if (swM) _M.tipMain.copy(swM.tip); if (swO) _M.tipOther.copy(swO.tip);
    _M.mid.addVectors(_M.tipMain, _M.tipOther).multiplyScalar(0.5);
    _M.velMain.copy(main.vel); _M.velOther.copy(oth.vel); _M.score = score;
    ctx.haptic(0.9, 60); oth.haptic?.(0.9, 60);
    try { P.onMirror?.(ctx, score, _M); } catch (e) { ctx.game.reportError?.('paired.onMirror', e); }
  }
}
/** Last mirror score (0..1) if a mirror swing happened within the window, else 0. */
export function pairedMirror(ctx, window = 0.2) {
  const main = ctx.paired === 'other' ? ctx._main : ctx, ps = main.state.pc;
  return ps && main.game.time.now - ps.mirrorT < window ? ps.mirror : 0;
}
/** Current alternating-combo count of a paired def. */
export function pairedAlternate(ctx) { const main = ctx.paired === 'other' ? ctx._main : ctx; return main.state.pc?.n || 0; }
