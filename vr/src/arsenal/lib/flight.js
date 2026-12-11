// Flight helper for arsenal defs (sky_wings, witch_broom, drake_rider ...). See docs/ARSENAL-IMPL.md.
//
// A def keeps one state per hand (flightState(), allocated in equip) and one frozen config (flightCfg({...})):
//   press   -> flightStart(ctx, cfg, st)      take-off (hop from the ground), carries the current velocity over
//   hold    -> flightStep(ctx, dt, cfg, st)   EVERY frame while held: reads the steering input, eases the velocity,
//                                             writes player.motion + setVelocity, ceiling / map bounds, ramming;
//                                             returns st (kinematics for visuals and sound)
//   release / cancel / unequip -> flightEnd(ctx, cfg, st)   feather-fall buff when still in the air
//   execute -> if (pl.extra?.ram) flightRam(ctx, pl, cfg)   the ram hit on every peer (damage honours ctx.authority)
// Only the LOCAL player flies (flightStep is inert for AI / replayed owners: st.active stays false).
//
// cfg (flightCfg fills the defaults):
//   maxSpeed 14        m/s at full throttle
//   accel 3            1/s: the speed eases toward the target speed at this rate, and so does the travel direction
//                      toward the steering direction (low = heavy, wide turns). Above ~2.5 m/s the direction TURNS
//                      (speed kept through a turn: no slow-down when reversing), in heading and elevation together, so
//                      a U-turn swings round through the horizontal and never loops over the top; slower than that the
//                      velocity vector simply eases (a hover can back off in any direction)
//   turnRate 2.4       rad/s: the fastest the travel direction turns (comfort: lateral acceleration <= speed x rate)
//   minAirSpeed 0      m/s kept while off the ground (> 0: cannot hover; the shortfall is added along the steering).
//                      Such a flier is DEFLECTED by the limits instead of stopping at them (see margin / ceiling)
//   ceiling 45         m above the terrain (the highest ground within 22 m, eased down when it falls away, so a
//                      cliff or a valley does not force a dive; over the last 4 m the upward share of the steering fades
//                      out, so a climb levels off at the ceiling at full speed and a look straight up hovers there (a
//                      minAirSpeed flier levels off along its heading instead); above it the flight sinks at up to
//                      3 m/s). Nothing world-absolute: WORLD.flightCeiling (optional absolute y cap, read at call time)
//                      is honoured when the config defines it.
//   level 0.05         steering dead zone around level flight (sin of the pitch): a look / hand held within ~3° of the
//                      horizon cruises at a constant height (long crossings do not drift up or down)
//   hop 0.8            m of take-off hop when started on the ground (0 = none)
//   skim 1.2           m: level flight (steering inside the `level` band) lifts itself to this height over the terrain,
//                      so a level take-off rises and cruises over the fields / up the hills instead of scraping (0 = off)
//   steer 'aim'        VR steering direction: 'aim' (hand.aimDir) | 'grip' (the held model's −Z, i.e. a handle) |
//                      (ctx, out) => unit Vector3
//   reach [0.25, 0.6]  VR throttle: hand-to-shoulder distance (m) mapped to 0..1 (scaled with arms.scale)
//   desktop { speed 9, boost 14 }   m/s while held on desktop / with Shift (rig.sprint)
//   brakeGrip false    def.usesGrip defs: the hand's grip button = brake (throttle 0: hover, or minAirSpeed)
//   stick 1            share of stick locomotion kept in flight (it fades out as the flight speed nears maxSpeed, so
//                      the total never exceeds it); airControl 2 (multiplies motion.airControl)
//   bankGain 0.045, bankMax 0.6    visual bank (rad) = turn rate x horizontal speed x gain
//   margin 3           m kept from the world edge (the outward speed is eased to 0 there; over the 12 m before it the
//                      outward share of the steering fades out: the flight slides along the edge, or stops when pointed
//                      straight at it. A minAirSpeed flier instead turns its outward share along the edge, starting
//                      12 m + 1.2 turn radii out, and the speed the edge clamp takes is turned along it: it sweeps round
//                      and slides on at speed, never climbing / diving along the edge). The extent is read every call
//                      (flightBounds: terrain.half, else WORLD.size / 2; not finite = unbounded world)
//   ram null | { speed 8 (m/s needed), damage 10, shove 6 (m/s), up 0.2, radius 0.9, slow 0 (share of speed lost),
//                lockout 0.7 (s) }
//   feather { time 3, maxFall 3, lateFall 8, limit 40 } | null   buff after the flight ends in the air: `time` s of
//                      feather-fall at maxFall m/s, then the fall eases to lateFall m/s; no fall damage, and it lasts
//                      until the flier lands (at most `limit` s), so a release at the ceiling never ends in a hard landing
//
// st (flightState):
//   flying  between flightStart and flightEnd        active  flightStep steered the local player this frame
//   vel (Vector3, commanded m/s)   dir (Vector3 unit, steering input)   throttle 0..1   reach (m, VR)
//   speed (m/s)  speed01 (speed / maxSpeed)  climb (m/s)  accel (m/s², smoothed change of speed)
//   heading (yaw rad of the horizontal travel; forward = (-sin, 0, -cos))   turn (rad/s, + = to the left)
//   bank (rad, + = left wing down)   pitch (rad, + = climbing)   alt (m above the terrain under the player)   airborne
//   ground (m, the terrain height the ceiling is measured from)
//   t (s since start)   rams (count)   braking
//
// Speeds, measured (tests in the flight scratch scripts): extVel set by Player.setVelocity is applied whole in the next
// player.update and only then damped (1.5/s in the air, 8/s on the ground), so writing it every frame gives exactly
// the commanded horizontal speed; stick locomotion adds on top (hence `stick`).
//
// bodyFrame(game, owner, dt) -> frame   where things worn on the back / ridden sit, for ANY owner (see below).
//
// flight(o) -> hooks   the whole hold-to-fly entry as an archetype (spread into the def, see the bottom of this file):
//   a channel that flies the local player with flightStep and shows a worn / ridden visual on EVERY peer. A new style
//   (wings, broom, drake ...) is a cfg plus a `worn` visual ({create, pose, release}); see content/flight.js.
import * as THREE from 'three';
import { PLAYER, WORLD } from '../../core/config.js';
import { desktop, isLocalPlayer, motion, lookDir, gripDir, arsenalOf, forEachCombatant, hurt, shove, burst, colorOf, heldPose } from './core.js';
import { clamp, clamp01 } from './pure.js';

const _dir = new THREE.Vector3(), _tv = new THREE.Vector3(), _a = new THREE.Vector3(), _b = new THREE.Vector3();
const _u = new THREE.Vector3(), _vl = new THREE.Vector3();
const _q = new THREE.Quaternion(), _sph = new THREE.Sphere();
const ZERO = new THREE.Vector3();
const HOP_T = 0.4, CEIL_R = 22, CEIL_D = [1, 0, -1, 0, 0, 1, 0, -1], EDGE_FADE = 12, CEIL_FADE = 4;
const RAM_X = Object.freeze({ ram: 1, channel: 1 });
export const wrapPi = (a) => a - Math.round(a / (Math.PI * 2)) * Math.PI * 2;
// which way along an edge a deflected flight slides: with its current slide (v), else its steering (d), else inward
// share of the outward steering faded out at position x (moving along d) within fd m of the edge
const edgeW = (d, x, half, lim, fd) => (half < 1e9 && d * x > 0 ? clamp01((Math.abs(x) - lim + fd) / fd) : 0);
const slideSign = (v, d, p) => (Math.abs(v) > 0.5 ? Math.sign(v) : Math.abs(d) > 0.02 ? Math.sign(d) : p > 0 ? -1 : 1);

const DEFAULTS = {
  maxSpeed: 14, accel: 3, turnRate: 2.4, minAirSpeed: 0, ceiling: 45, level: 0.05, hop: 0.8, skim: 1.2, steer: 'aim', reach: [0.25, 0.6],
  desktop: { speed: 9, boost: 14 }, brakeGrip: false, stick: 1, airControl: 2, bankGain: 0.045, bankMax: 0.6, margin: 3,
  ram: null, feather: { time: 3, maxFall: 3, lateFall: 8, limit: 40 },
};
const RAM_DEFAULTS = { speed: 8, damage: 10, shove: 6, up: 0.2, radius: 0.9, slow: 0, lockout: 0.7 };

/** Frozen flight config: the defaults above with `o` on top (nested desktop / ram / feather are merged too). */
export function flightCfg(o = {}) {
  const c = { ...DEFAULTS, ...o };
  c.desktop = Object.freeze({ ...DEFAULTS.desktop, ...(o.desktop || {}) });
  c.reach = Object.freeze((o.reach || DEFAULTS.reach).slice());
  c.ram = o.ram ? Object.freeze({ ...RAM_DEFAULTS, ...o.ram }) : null;
  c.feather = o.feather === null ? null : Object.freeze({ ...DEFAULTS.feather, ...(o.feather || {}) });
  return Object.freeze(c);
}

/** Per-hand flight state (allocate once, in equip). */
export function flightState() {
  return {
    flying: false, active: false, vel: new THREE.Vector3(), dir: new THREE.Vector3(0, 0, -1), throttle: 0, reach: 0,
    speed: 0, speed01: 0, climb: 0, accel: 0, heading: 0, turn: 0, bank: 0, pitch: 0, alt: 0, airborne: false,
    t: 0, rams: 0, braking: false, hop: 0, ramUntil: -1, ground: null, _hasHeading: false,
  };
}

/** Begin flying (def.press). The current velocity carries over; a grounded start gets the take-off hop. */
export function flightStart(ctx, cfg, st) {
  st.flying = true; st.active = false; st.t = 0; st.hop = 0; st.ground = null; st.turn = 0; st.bank = 0; st.accel = 0; st._hasHeading = false;
  st.vel.set(0, 0, 0); st.speed = st.speed01 = 0;
  if (!isLocalPlayer(ctx)) return st;
  const pl = ctx.game.player;
  // the feather-fall of a previous flight would cap this one's dive speed
  if (cfg.feather) arsenalOf(ctx.game)?.buffs.remove(pl, ctx.def.id);
  if (pl.velocity) { st.vel.copy(pl.velocity); if (pl.grounded) st.vel.y = 0; const l = st.vel.length(); if (l > cfg.maxSpeed) st.vel.multiplyScalar(cfg.maxSpeed / l); }
  if (pl.grounded && cfg.hop > 0) st.hop = HOP_T;
  st.speed = st.vel.length();
  return st;
}

/**
 * Half extent (m) of the flyable world around the origin, read when called: the live terrain's `half`, else
 * WORLD.size / 2; Infinity when neither is a finite number (an unbounded / streamed world: no edge easing).
 */
export function flightBounds(game) {
  const ter = game.terrain;
  const h = ter && !ter.__null && typeof ter.half === 'number' ? ter.half : WORLD.size / 2;
  return h > 0 && Number.isFinite(h) ? h : Infinity;
}

let _ramC = null, _ramD = 0;
const _ramP = new THREE.Vector3();
function ramFind(c, p, d) { if (!_ramC || d < _ramD) { _ramC = c; _ramD = d; _ramP.copy(p); } }

/** One frame of flight (def.hold). Returns st; st.active tells whether the local player was steered. */
export function flightStep(ctx, dt, cfg, st) {
  st.active = false;
  const g = ctx.game;
  if (!st.flying || !isLocalPlayer(ctx)) return st;
  const pl = g.player, rig = g.rig;
  if (!rig || pl.alive === false || !(dt > 0)) return st;
  st.active = true; st.t += dt;
  const fr = bodyFrame(g, pl, dt);
  const air = !pl.grounded;
  // ---- steering input: direction + target speed
  const braking = st.braking = !!(cfg.brakeGrip && ctx.hand.buttons?.grip?.pressed);
  const base = air ? cfg.minAirSpeed : 0;
  let speedT;
  if (desktop(ctx)) {
    lookDir(ctx, _dir);
    speedT = braking ? 0 : (rig.sprint ? cfg.desktop.boost : cfg.desktop.speed);
  } else {
    if (typeof cfg.steer === 'function') cfg.steer(ctx, _dir); else if (cfg.steer === 'grip') gripDir(ctx, 0, 0, -1, _dir); else _dir.copy(ctx.hand.aimDir);
    const k = fr.scale;
    st.reach = fr.shoulder[ctx.side === 'left' ? 'left' : 'right'].distanceTo(ctx.hand.pos);
    const thr = braking ? 0 : clamp01((st.reach - cfg.reach[0] * k) / ((cfg.reach[1] - cfg.reach[0]) * k));
    speedT = base + thr * (cfg.maxSpeed - base);
  }
  if (speedT < base) speedT = base;
  if (_dir.lengthSq() < 1e-6) _dir.set(0, 0, -1);
  _dir.normalize();
  if (cfg.level > 0) {                               // level-flight dead zone (keeps the heading, flattens the pitch)
    const ay = Math.abs(_dir.y), hl = Math.hypot(_dir.x, _dir.z);
    if (ay < 0.98 && hl > 1e-4) {
      const y = ay <= cfg.level ? 0 : Math.sign(_dir.y) * (ay - cfg.level) / (1 - cfg.level), k = Math.sqrt(1 - y * y) / hl;
      _dir.set(_dir.x * k, y, _dir.z * k);
    }
  }
  // ---- the ceiling above the terrain (measured here: it shapes the steering below)
  const ter = g.terrain, tOk = ter && !ter.__null && typeof ter.heightAt === 'function';
  const p = pl.position;
  let gh = tOk ? ter.heightAt(p.x, p.z) : 0;
  st.alt = p.y - gh;
  // the ceiling follows the highest ground within CEIL_R m (eased down, at once up): flying off a cliff or over a
  // valley does not force a dive
  if (tOk) for (let i = 0; i < 4; i++) { const h = ter.heightAt(p.x + CEIL_D[i * 2] * CEIL_R, p.z + CEIL_D[i * 2 + 1] * CEIL_R); if (h > gh) gh = h; }
  if (st.ground === null || gh > st.ground) st.ground = gh; else st.ground += (gh - st.ground) * (1 - Math.exp(-0.35 * dt));
  let head = cfg.ceiling - (p.y - st.ground);
  const cap = WORLD.flightCeiling;                   // optional absolute cap (config), read at call time
  if (typeof cap === 'number' && cap - p.y < head) head = cap - p.y;
  // ---- limits shape the steering: within EDGE_FADE m of the world edge the outward share of the direction fades
  // out, within CEIL_FADE m of the ceiling the upward share. A flier that can hover keeps what remains as the new
  // direction: the target speed is kept while a fair share remains (sliding along the edge, levelling off at the
  // ceiling at full speed) and drops when pointed straight at a limit (it stops there and hovers). One that cannot
  // stop (minAirSpeed) is deflected instead: the outward share turns along the edge (the way it already slides, else
  // toward the middle; in a corner inward), the upward share into its level heading, at full speed. The hard limits
  // below stay as a safety net, and nothing builds speed in a sideways / upward slide along them.
  const half = flightBounds(g), lim = half - cfg.margin, deflect = air && cfg.minAirSpeed > 0;
  // a deflected flier starts turning early enough to come round at its turn rate (12 m + 1.2 turn radii)
  const fd = deflect ? EDGE_FADE + 1.2 * st.vel.length() / cfg.turnRate : EDGE_FADE;
  let wx = edgeW(_dir.x, p.x, half, lim, fd), wz = 0;
  const wy = _dir.y > 0 && head < CEIL_FADE ? clamp01(1 - head / CEIL_FADE) : 0;
  if (deflect) {
    if (wx > 0) { const o = _dir.x * wx; _dir.x -= o; _dir.z += Math.abs(o) * slideSign(st.vel.z, _dir.z, p.z); }
    wz = edgeW(_dir.z, p.z, half, lim, fd);
    if (wz > 0) { const o = _dir.z * wz; _dir.z -= o; _dir.x += Math.abs(o) * slideSign(st.vel.x, _dir.x, p.x); }
    if (wy > 0) {
      const o = _dir.y * wy, h = Math.hypot(_dir.x, _dir.z);
      _dir.y -= o;
      if (h > 0.02) { const k = (h + o) / h; _dir.x *= k; _dir.z *= k; } else { _dir.x -= Math.sin(fr.yaw) * o; _dir.z -= Math.cos(fr.yaw) * o; }
    }
    if (wx > 0 || wz > 0 || wy > 0) { if (_dir.lengthSq() < 1e-6) _dir.set(-Math.sin(fr.yaw), 0, -Math.cos(fr.yaw)); _dir.normalize(); }
  } else {
    wz = edgeW(_dir.z, p.z, half, lim, fd);
    if (wx > 0 || wz > 0 || wy > 0) {
      _dir.x *= 1 - wx; _dir.z *= 1 - wz; _dir.y *= 1 - wy;
      const l = _dir.length();
      speedT *= clamp01((l - 0.1) / 0.5);             // nearly straight at a limit: stop (no creep)
      if (l > 0.02) _dir.multiplyScalar(1 / l);
      else {
        const wf = 1 - Math.max(wx, wz);
        _dir.set(-Math.sign(p.x) * wx - Math.sin(fr.yaw) * wf, 0, -Math.sign(p.z) * wz - Math.cos(fr.yaw) * wf);
        if (_dir.lengthSq() < 1e-6) _dir.set(0, 0, -1);
        _dir.normalize();
      }
    }
  }
  st.dir.copy(_dir);
  st.throttle = speedT / cfg.maxSpeed;
  _tv.copy(_dir).multiplyScalar(speedT);
  // ---- what the last command really did (walls, the ground): do not keep pushing a speed the body does not have
  const v = st.vel, sp0 = v.length();
  if (sp0 > 2 && pl.velocity && st.t > 0.1) {
    const along = (pl.velocity.x * v.x + pl.velocity.y * v.y + pl.velocity.z * v.z) / sp0;
    if (along < sp0 * 0.45) v.lerp(pl.velocity, 1 - Math.exp(-8 * dt));
  }
  // ---- ease: turn the travel direction toward the steering (speed kept), ease the speed; slow = plain vector ease.
  // The turn runs in heading / elevation (yaw and pitch move together, the remaining angle eased at `accel`, at most
  // turnRate rad/s): a U-turn swings round through the horizontal, never in a loop over the top
  const kE = 1 - Math.exp(-cfg.accel * dt), sp1 = v.length();
  const wTurn = clamp01((Math.min(sp1, speedT) - 1.5) / 2.5);
  if (wTurn > 0) {
    _u.copy(v).multiplyScalar(1 / sp1);
    const hu = Math.hypot(_u.x, _u.z), hd = Math.hypot(_dir.x, _dir.z);
    const ev = Math.asin(clamp(_u.y, -1, 1)), ed = Math.asin(clamp(_dir.y, -1, 1));
    const yd = hd > 1e-4 ? Math.atan2(-_dir.x, -_dir.z) : hu > 1e-4 ? Math.atan2(-_u.x, -_u.z) : 0;
    const yv = hu > 1e-4 ? Math.atan2(-_u.x, -_u.z) : yd;
    let dY = wrapPi(yd - yv);
    if (Math.abs(dY) > Math.PI - 0.02) dY = st.turn < -0.05 ? -Math.abs(dY) : Math.abs(dY);   // straight back: keep turning the way it was (else left)
    const dE = ed - ev, ang = Math.hypot(dY * Math.cos(ev), dE);
    if (ang > 1e-5) {
      const f = Math.min(ang * kE, cfg.turnRate * dt) / ang, y = yv + dY * f, e = ev + dE * f, ce = Math.cos(e);
      _u.set(-Math.sin(y) * ce, Math.sin(e), -Math.cos(y) * ce);
    }
    _u.multiplyScalar(sp1 + (speedT - sp1) * kE);
    if (wTurn < 1) { _vl.copy(v).lerp(_tv, kE); v.lerpVectors(_vl, _u, wTurn); } else v.copy(_u);
  } else v.lerp(_tv, kE);
  if (air && cfg.minAirSpeed > 0) {
    // the shortfall is made up along the steering, so a sideways / vertical remainder (a wall, the edge clamp) is
    // never blown up to the minimum speed
    const l = v.length();
    if (l < cfg.minAirSpeed) {
      v.addScaledVector(_dir, cfg.minAirSpeed - l);
      const l2 = v.length();
      if (l2 < cfg.minAirSpeed) { if (l2 > 0.3) v.multiplyScalar(cfg.minAirSpeed / l2); else v.copy(_dir).multiplyScalar(cfg.minAirSpeed); }
    }
  }
  // ---- hard limits: the ceiling (above it the flight sinks at up to 3 m/s), the map bounds
  if (v.y > head * 1.5) v.y = Math.max(head * 1.5, -3);
  if (half < 1e9) {
    const x0 = v.x, z0 = v.z;
    if (v.x > (lim - p.x) * 2) v.x = Math.max((lim - p.x) * 2, -6); else if (-v.x > (lim + p.x) * 2) v.x = Math.min(-(lim + p.x) * 2, 6);
    if (v.z > (lim - p.z) * 2) v.z = Math.max((lim - p.z) * 2, -6); else if (-v.z > (lim + p.z) * 2) v.z = Math.min(-(lim + p.z) * 2, 6);
    // a flier that cannot stop slides on: the speed the edge took turns along it (level), so the turn model never
    // regrows it in what is left (a climb / dive)
    if (deflect) {
      const cx = Math.abs(x0 - v.x), cz = Math.abs(z0 - v.z);
      if (cx > 0) v.z = Math.hypot(v.z, cx) * slideSign(v.z, _dir.z, p.z);
      if (cz > 0) v.x = Math.hypot(v.x, cz) * slideSign(v.x, _dir.x, p.x);
    }
  }
  // take-off hop (v0 falling to 0 over HOP_T covers cfg.hop metres) and the skim height (level flight lifts to cfg.skim
  // m over the ground): added to what is applied only, the steered velocity is not tilted up by them
  let vy = v.y;
  if (st.hop > 0) { const v0 = 2 * cfg.hop / HOP_T * (st.hop / HOP_T); if (vy < v0) vy = v0; st.hop -= dt; }
  if (cfg.skim > 0 && _dir.y === 0 && st.alt < cfg.skim) { const lift = Math.min(4, (cfg.skim - st.alt) * 3); if (vy < lift) vy = lift; }
  // ---- apply through the motion API
  const hs = Math.hypot(v.x, v.z), sp = v.length();
  const mo = motion(ctx);
  if (mo) {
    mo.gravityScale = 0; mo.noFallDamage = true; mo.airControl *= cfg.airControl;
    mo.speedScale *= cfg.stick * clamp01((cfg.maxSpeed - hs) / PLAYER.sprintSpeed);
  }
  if (!air && vy <= 0.05) { v.y = 0; pl.setVelocity(v.x, null, v.z); } else pl.setVelocity(v.x, vy, v.z);
  // ---- kinematics for visuals / sound
  const kS = 1 - Math.exp(-6 * dt);
  st.accel += ((sp - st.speed) / dt - st.accel) * kS;
  st.speed = sp; st.speed01 = clamp01(sp / cfg.maxSpeed); st.climb = v.y; st.airborne = air;
  let turn = 0;
  if (hs > 0.8) {
    const h = Math.atan2(-v.x, -v.z);
    if (st._hasHeading) turn = wrapPi(h - st.heading) / dt;
    st.heading = h; st._hasHeading = true;
  }
  st.turn += (clamp(turn, -6, 6) - st.turn) * kS;
  st.bank += (clamp(st.turn * hs * cfg.bankGain, -cfg.bankMax, cfg.bankMax) - st.bank) * (1 - Math.exp(-5 * dt));
  st.pitch += ((sp > 1 ? Math.asin(clamp(v.y / sp, -1, 1)) : 0) - st.pitch) * kS;
  // comfort: hard turns at speed tighten the existing vignette (Player computed this frame's value already)
  if (rig.isXR && g.settings?.vignette && typeof pl.vignette === 'number') {
    const lat = Math.abs(st.turn) * hs;
    if (lat > 4) pl.vignette = Math.max(pl.vignette, Math.min(0.9, 0.55 + lat / 40));
  }
  // ---- ramming
  const R = cfg.ram;
  if (R && sp > R.speed && g.time.now >= st.ramUntil) {
    _ramC = null; _ramD = 0;
    _a.copy(pl.center || p).addScaledVector(v, 0.06 / Math.max(sp, 1e-3) * sp);
    forEachCombatant(ctx, _a, R.radius, ramFind);
    if (_ramC) {
      st.ramUntil = g.time.now + R.lockout; st.rams++;
      _b.copy(v).multiplyScalar(1 / sp);
      ctx.cast(_ramP, _b, clamp01(sp / cfg.maxSpeed), RAM_X);
      if (R.slow > 0) { v.multiplyScalar(1 - R.slow); pl.setVelocity(v.x, air ? v.y : null, v.z); }
      ctx.haptic(0.9, 90);
      _ramC = null;
    }
  }
  return st;
}

/** End of the flight (release / cancel / unequip / empty mana): feather-fall while still in the air. */
export function flightEnd(ctx, cfg, st) {
  const was = st.flying;
  st.flying = false; st.active = false; st.hop = 0; st.braking = false;
  if (!was || !isLocalPlayer(ctx)) return;
  const pl = ctx.game.player;
  if (pl.alive === false || pl.grounded || !cfg.feather) return;
  const F = cfg.feather;
  // per release (not per frame): the buff's own motion record, eased by featherTick
  arsenalOf(ctx.game)?.buffs.add(pl, ctx.def.id, {
    duration: Math.max(F.time, F.limit), motion: { maxFall: F.maxFall, noFallDamage: true }, color: null, data: { F }, tick: featherTick,
  });
}
function featherTick(b, dt) {
  const F = b.data.F, m = b.opts.motion;
  if (b.t > F.time && m.maxFall < F.lateFall) m.maxFall = Math.min(F.lateFall, m.maxFall + 4 * dt);
  if (b.t > 0.2 && b.owner.grounded) b.end('landed');
}

/** Execute side of a ram (payload.extra.ram): damage + shove around the impact point, on every peer. */
export function flightRam(ctx, pl, cfg) {
  const R = cfg.ram, g = ctx.game;
  if (!R) return;
  forEachCombatant(ctx, pl.origin, R.radius + 0.5, (c, p) => {
    hurt(ctx, c, R.damage, 'impact', p, pl.dir);
    shove(ctx, c, pl.dir, R.shove, R.up);
  });
  burst(g, 'impactRing', pl.origin, 0.5 + 0.4 * pl.power, pl.dir, colorOf(ctx.def));
  ctx.sound('punch', pl.origin, { volume: 0.9, pitch: 0.8 });
}

// ------------------------------------------------------------------------------------ body frame
// Where the back and the seat of an owner are, for wings, mounts and anything else worn or ridden.
//   bodyFrame(game, owner, dt) -> fr   (one cached frame per owner, refreshed at most once per game frame)
//   fr.pos     upper back between the shoulder blades (world)      fr.seat   pelvis (world)
//   fr.yaw     torso yaw (forward = (-sin, 0, -cos))               fr.scale  body size factor (1 = 1.7 m)
//   fr.shoulder {left, right}  shoulder joints (world)             fr.vel    the owner's velocity (Vector3, world)
//   fr.parent  Object3D to parent visuals to: the local player's rig.dolly (the dolly moves AFTER rig.head was
//              sampled, so world-space visuals would trail the camera by a frame), null (= the scene) otherwise
//   fr.lpos / fr.lseat / fr.lyaw   the same anchors in fr.parent's space (equal to the world values without one)
//   fr.local   the owner is the local player (first person: keep lights away from the eyes)
// Local player: no tracked torso exists, so the yaw follows the head with a dead zone (looking over the shoulder
// does not turn the back: wings stay where they are and can be looked at), is dragged along past 72° (XR) / 52°
// (desktop) and recentres slowly (XR: quickly once the head has been still for 2.5 s; desktop: at 2.2/s, so a
// mouse flick shows the wing for a moment). Airborne above 2.5 m/s it turns toward the travel direction instead
// (within the same limits from the head). Snap turns carry the torso with them.
// Others: the avatar's chest / pelvis (Avatar.partBounds) when it is loaded, else the Combatant's centre.
const _frames = new WeakMap();
function newFrame() {
  return {
    pos: new THREE.Vector3(), seat: new THREE.Vector3(), yaw: 0, scale: 1, vel: new THREE.Vector3(), parent: null, local: false,
    lpos: new THREE.Vector3(), lseat: new THREE.Vector3(), lyaw: 0,
    shoulder: { left: new THREE.Vector3(), right: new THREE.Vector3() },
    _frame: -1, _t: -1e9, _head: 0, _still: 0, _init: false,
  };
}
export function bodyFrame(game, owner, dt = 0) {
  let fr = _frames.get(owner);
  if (!fr) { fr = newFrame(); _frames.set(owner, fr); }
  const stamp = game.time?.frame ?? -1, now = game.time?.real ?? 0;
  if (stamp >= 0 && fr._frame === stamp) return fr;
  if (now - fr._t > 1) fr._init = false;            // not asked for a while: start from the head again
  fr._frame = stamp; fr._t = now;
  const rig = game.rig;
  if (owner === game.player && rig && rig.dolly) {
    const hy = rig.headYaw, xr = !!rig.isXR;
    if (!fr._init) { fr.yaw = hy; fr._head = hy; fr._still = 0; fr._init = true; }
    const step = wrapPi(hy - fr._head), rate = dt > 1e-5 ? Math.abs(step) / dt : 0;
    fr._head = hy;
    if (xr && rate > 14) fr.yaw = wrapPi(fr.yaw + step);            // snap turn / teleport facing: the torso comes along
    const lim = xr ? 1.25 : 0.9;
    let d = wrapPi(hy - fr.yaw);
    if (d > lim) fr.yaw = hy - lim; else if (d < -lim) fr.yaw = hy + lim;
    d = wrapPi(hy - fr.yaw);
    fr._still = rate < 0.35 ? fr._still + dt : 0;
    // in the air at speed the torso turns toward the travel direction (wings / a mount face where you go, so looking
    // around shows them); never toward a heading far behind the head
    const ov = owner.velocity, hv = ov && owner.grounded === false ? Math.hypot(ov.x, ov.z) : 0;
    let fly = 0;
    if (hv > 2.5) {
      const tgt = Math.atan2(-ov.x, -ov.z);
      if (Math.abs(wrapPi(tgt - hy)) < 1.6) {
        fly = clamp01((hv - 2.5) / 4);
        fr.yaw = wrapPi(fr.yaw + wrapPi(tgt - fr.yaw) * (1 - Math.exp(-3 * fly * dt)));
        d = wrapPi(hy - fr.yaw);
        if (d > lim) fr.yaw = hy - lim; else if (d < -lim) fr.yaw = hy + lim;
        d = wrapPi(hy - fr.yaw);
      }
    }
    const k = (xr ? (Math.abs(d) < 0.5 ? 0.35 : fr._still > 2.5 ? 0.9 : 0) : 2.2) * (1 - fly);
    fr.yaw = wrapPi(fr.yaw + d * (1 - Math.exp(-k * dt)));
    const arms = game.arms;
    const s = fr.scale = arms && !arms.__null && typeof arms.scale === 'number' ? arms.scale : 1;
    const dy = rig.dolly.rotation.y, ly = fr.lyaw = fr.yaw - dy;
    // neck pivot under the eyes (as the first-person arms estimate it), in dolly space
    rig.headLocal(_a);
    _q.copy(rig.dolly.quaternion).invert().multiply(rig.headQuat);
    _b.set(0, -0.075 * s, 0.085 * s).applyQuaternion(_q);
    const nx = _a.x + _b.x, ny = _a.y + _b.y - 0.06 * s, nz = _a.z + _b.z;
    const sn = Math.sin(ly), cs = Math.cos(ly);                       // back = (sn, 0, cs), right = (cs, 0, -sn)
    fr.lpos.set(nx + sn * 0.1 * s, ny - 0.17 * s, nz + cs * 0.1 * s);
    fr.lseat.set(nx + sn * 0.03 * s, ny - 0.62 * s, nz + cs * 0.03 * s);
    fr.parent = rig.dolly; fr.local = true;
    fr.pos.copy(fr.lpos).applyMatrix4(rig.dolly.matrixWorld);
    fr.seat.copy(fr.lseat).applyMatrix4(rig.dolly.matrixWorld);
    for (let i = 0; i < 2; i++) {
      const sg = i ? 1 : -1;
      fr.shoulder[i ? 'right' : 'left'].set(nx + cs * 0.185 * s * sg - sn * 0.01, ny - 0.04 * s, nz - sn * 0.185 * s * sg - cs * 0.01).applyMatrix4(rig.dolly.matrixWorld);
    }
    fr.vel.copy(owner.velocity || ZERO);
    return fr;
  }
  // ---- anyone else: avatar bones when there are any, else the Combatant's box
  const av = owner.avatar, P = owner.position || ZERO;
  const yaw = fr.yaw = fr.lyaw = typeof owner.yaw === 'number' ? owner.yaw : (av && typeof av.yaw === 'number' ? av.yaw : 0);
  const sn = Math.sin(yaw), cs = Math.cos(yaw), H = owner.height || 1.7;
  const s = fr.scale = clamp((av && av.scale ? av.scale * (av.preset?.height || 1.7) : H) / 1.7, 0.6, 1.6);
  let chest = false, pelvis = false;
  if (av && av.loaded && av.visible !== false && typeof av.partBounds === 'function') {
    try {
      // a body leaned forward in flight (Avatar.setAirPose lean): the back faces up and back
      const ln = typeof av.airLean === 'number' ? av.airLean : 0, cl = Math.cos(ln), sl = Math.sin(ln);
      const bk = 0.115 * s, up = 0.07 * s;
      if (av.partBounds('chest', _sph)) {
        chest = true;
        fr.pos.set(_sph.center.x + sn * (bk * cl - up * sl), _sph.center.y + bk * sl + up * cl, _sph.center.z + cs * (bk * cl - up * sl));
      }
      if (av.partBounds('pelvis', _sph)) { pelvis = true; fr.seat.copy(_sph.center); }
    } catch (e) { chest = pelvis = false; }
  }
  if (!chest) fr.pos.set(P.x + sn * 0.14 * s, P.y + H * 0.8, P.z + cs * 0.14 * s);
  if (!pelvis) fr.seat.set(P.x, P.y + H * 0.54, P.z);
  fr.lpos.copy(fr.pos); fr.lseat.copy(fr.seat);
  fr.parent = null; fr.local = false;
  fr.shoulder.left.set(fr.pos.x - cs * 0.185 * s - sn * 0.1, fr.pos.y + 0.12 * s, fr.pos.z + sn * 0.185 * s - cs * 0.1);
  fr.shoulder.right.set(fr.pos.x + cs * 0.185 * s - sn * 0.1, fr.pos.y + 0.12 * s, fr.pos.z - sn * 0.185 * s - cs * 0.1);
  fr.vel.copy(owner.velocity || ZERO);
  return fr;
}

// ------------------------------------------------------------------------------------ flight archetype
// ...flight({ cfg, worn, sound, takeoff, onStart, onFrame, onUpdate, onEnd, onExecute })  -> costMode 'channel' + hooks
//   cfg       flightCfg({...}) (above)
//   worn      the visual every peer sees on the flier (null = none):
//             { create(e) -> vis,  pose(vis, e, dt, k) -> keep (return false once faded out after k.open went false),
//               release(vis, e) }   (create / release once per flight; pose every frame; pool what you allocate)
//             k (one reused object): game, owner, side ('left'|'right'), local (owner is the local player), fr (bodyFrame
//             of the owner: back / seat anchors, parent to add meshes to: fr.parent || game.scene), vel (world m/s,
//             Vector3), air (off the ground), open (still flying; false = fold / dismount and fade), t (s since the
//             visual opened), fl (the local flight state: dir / bank / speed01 / braking ..., null on other peers)
//   sound     { loop: 'frost_loop', volume: [v0, v1], pitch: [p0, p1] } (local player only; lerped by speed / maxSpeed)
//   takeoff   one-shot sound name played at the press
//   onEquip(ctx) (e.g. build the worn visual's geometry ahead of the first take-off)
//   onStart(ctx, st) onFrame(ctx, dt, st) (while flying) onUpdate(ctx, dt) (every frame, before heldPose)
//   onEnd(ctx, st) onExecute(ctx, pl) (every other cast, e.g. a breath; pl.extra without fly / ram)
// Replication: the press casts {fly: 1} and repeats it every WORN_BEAT s while held (heartbeat); the release / cancel /
//   unequip / empty mana casts {fly: 0}. execute() spawns ONE worn entity per owner and def (life WORN_LIFE, renewed
//   by every heartbeat), so a peer that misses the close still folds the visual (k.open turns false WORN_FOLD s before
//   the life runs out). Rams cast {ram: 1} -> flightRam. AI owners press to no effect (no flight, no visual, no cast).
//   A third style, e.g.  ...flight({ cfg: flightCfg({ maxSpeed: 16, accel: 2, minAirSpeed: 2 }), worn: DRAKE })
export const WORN_BEAT = 2, WORN_LIFE = 3.5, WORN_FOLD = 0.7;
const FLY_ON = Object.freeze({ fly: 1, channel: 1 }), FLY_OFF = Object.freeze({ fly: 0, channel: 1 });
const _o = new THREE.Vector3(), _od = new THREE.Vector3();
const K = { game: null, owner: null, side: 'right', local: false, fr: null, vel: new THREE.Vector3(), air: false, open: false, t: 0, fl: null };

/** Is this owner off the ground? (Player.grounded when it has one, else its height above the terrain / its fall.) */
export function ownerAirborne(game, o) {
  if (typeof o.grounded === 'boolean') return !o.grounded;
  const ter = game.terrain, p = o.position;
  if (!p || !ter || ter.__null || typeof ter.heightAt !== 'function') return false;
  const alt = p.y - ter.heightAt(p.x, p.z);
  return alt > 0.9 || (alt > 0.25 && Math.abs(o.velocity?.y || 0) > 1.2);
}

function flyCast(ctx, extra) {
  const g = ctx.game, fr = bodyFrame(g, ctx.owner, 0);
  lookDir(ctx, _od);
  _o.copy(fr.pos);
  ctx.cast(_o, _od, 1, extra);
}

function wornUpdate(e, dt) {
  const d = e.data, g = e.ctx.game, o = e.owner;
  if (!o || o.alive === false || e.life - e.age < WORN_FOLD) d.open = false;
  d.t += dt;
  K.game = g; K.owner = o; K.side = d.side; K.local = o === g.player;
  K.fr = bodyFrame(g, o, dt); K.vel.copy(K.fr.vel); K.air = ownerAirborne(g, o);
  K.open = d.open; K.t = d.t; K.fl = K.local ? d.fl : null;
  e.pos.copy(K.fr.pos);
  const keep = d.worn.pose(d.vis, e, dt, K) !== false;
  K.owner = K.fl = K.fr = null;
  return keep || d.open;
}
function wornEnd(e) {
  const d = e.data;
  if (d.vis) { try { d.worn.release(d.vis, e); } finally { d.vis = null; } }
}
/** execute side of {fly}: spawn / renew / close the owner's worn entity (every peer). */
function wornExecute(ctx, pl, open, worn) {
  const A = arsenalOf(ctx.game);
  if (!A || !worn) return null;
  const key = ctx.def.id;
  let e = A.entities.find(key, ctx.owner);
  if (!open) { if (e) e.data.open = false; return e; }
  if (e) { e.data.open = true; e.life = e.age + WORN_LIFE; return e; }
  const local = isLocalPlayer(ctx);
  e = A.entities.spawn(ctx, {
    key, cap: 1, life: WORN_LIFE, pos: pl.origin, update: wornUpdate, end: wornEnd,
    data: { open: true, side: pl.side === 'left' ? 'left' : 'right', t: 0, fl: local ? ctx.state?.fl || null : null, worn, vis: null },
  });
  e.data.vis = worn.create(e);
  return e;
}

export function flight(o = {}) {
  const cfg = o.cfg || flightCfg();
  const worn = o.worn || null, snd = o.sound || null;
  const stop = (ctx) => {
    const s = ctx.state, st = s.fl;
    if (s.loop) { s.loop.stop?.(0.35); s.loop = null; }
    s.charge = 0;
    if (!st || !st.flying) return;
    flightEnd(ctx, cfg, st);
    if (isLocalPlayer(ctx)) flyCast(ctx, FLY_OFF);
    o.onEnd?.(ctx, st);
  };
  return {
    costMode: 'channel',
    equip(ctx) {
      ctx.state.fl = flightState();
      const names = [snd?.loop, o.takeoff, 'punch'].filter(Boolean);
      try { ctx.game.audio?.prewarm?.(names); } catch (e) { /* audio is optional */ }
      o.onEquip?.(ctx);
    },
    unequip(ctx) { stop(ctx); heldPose(ctx, 0); },
    cancel: stop,
    release: stop,
    press(ctx) {
      const s = ctx.state;
      if (!s.fl) s.fl = flightState();
      if (!isLocalPlayer(ctx)) return;                 // AI owners do not fly
      flightStart(ctx, cfg, s.fl);
      s.beat = 0;
      flyCast(ctx, FLY_ON);
      if (snd) s.loop = ctx.sound(snd.loop, null, { loop: true, volume: snd.volume[0], pitch: snd.pitch[0] }) || null;
      if (o.takeoff) ctx.sound(o.takeoff, null, { volume: 0.55, pitch: 1.1 });
      o.onStart?.(ctx, s.fl);
    },
    hold(ctx, dt) {
      const s = ctx.state, st = s.fl;
      if (!st || !st.flying) return;
      flightStep(ctx, dt, cfg, st);
      if (!st.active) return;
      s.charge = 0.3 + 0.7 * st.speed01;
      if ((s.beat += dt) >= WORN_BEAT) { s.beat = 0; flyCast(ctx, FLY_ON); }
      if (s.loop) {
        const k = st.speed01;
        s.loop.setVolume?.(snd.volume[0] + (snd.volume[1] - snd.volume[0]) * k);
        s.loop.setPitch?.(snd.pitch[0] + (snd.pitch[1] - snd.pitch[0]) * k);
      }
      o.onFrame?.(ctx, dt, st);
    },
    update(ctx, dt) { o.onUpdate?.(ctx, dt); heldPose(ctx, dt); },
    execute(ctx, pl) {
      const x = pl.extra;
      if (x && x.ram) flightRam(ctx, pl, cfg);
      else if (x && x.fly !== undefined) wornExecute(ctx, pl, !!x.fly, worn);
      else o.onExecute?.(ctx, pl);
    },
  };
}
