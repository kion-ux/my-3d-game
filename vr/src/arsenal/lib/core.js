// Arsenal core helpers: environment (VR vs desktop vs AI), game-time timers, gestures, grip pose with the
// desktop swing animation, held-model control (hide / conjure scale / recoil kick), deferred-effect contexts,
// combatant queries and small feedback shortcuts. Every function takes the HandCtx (`ctx`) given to the hooks.
// No function here allocates per call unless noted.
import * as THREE from 'three';
import * as kit from '../../magic/kit.js';
import { colorOf } from '../../magic/spells/common.js';
import { clamp, clamp01, ease } from './pure.js';

export { kit, colorOf };

const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3(), _d = new THREE.Vector3();
const _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion(), _e = new THREE.Euler();
const _m4 = new THREE.Matrix4(), _zero = new THREE.Vector3();
const _up = new THREE.Vector3(0, 1, 0), _negZ = new THREE.Vector3(0, 0, -1);
const _combat = [];

// ------------------------------------------------------------------------------------ environment
/** True when the hand motion is physical: VR controllers, or an AI/remote caster driving a VirtualHand. */
export function tracked(ctx) { return !ctx.local || !!ctx.game.rig?.isXR; }
/** True for the local player on desktop (mouse/keyboard): gestures need a fallback (tap / hold / synthetic swing). */
export function desktop(ctx) { return !!ctx.local && !ctx.game.rig?.isXR; }
/** Arsenal instance (registry, buffs, entities, ghosts). */
export function arsenalOf(game) { const a = game.arsenal; return a && !a.__null ? a : null; }
/** Head position of the caster (local: rig.head; AI: owner.head / aim point). Writes out. */
export function headOf(ctx, out) {
  if (ctx.local && ctx.game.rig) return out.copy(ctx.game.rig.head);
  const o = ctx.owner;
  if (o?.head?.isVector3) return out.copy(o.head);
  if (o?.getAimPoint) return o.getAimPoint(out);
  return out.copy(o?.center || o?.position || _up);
}
/** View direction of the caster (local: rig.headForward; otherwise the hand aim). */
export function lookDir(ctx, out) {
  if (ctx.local && ctx.game.rig) return out.copy(ctx.game.rig.headForward);
  return out.copy(ctx.hand ? ctx.hand.aimDir : _negZ);
}
export const now = (ctx) => ctx.game.time.now;
/** Is the owner the local player (motion API, camera-relative effects allowed)? */
export const isLocalPlayer = (ctx) => !!ctx.owner && ctx.owner === ctx.game.player;

// ------------------------------------------------------------------------------------ timers (game time, per hand)
function timers(ctx) { return ctx.state._tm || (ctx.state._tm = {}); }
// prefixed timer keys ('L' lock, 'T' ticks, 'hp' haptic pulse) cached so per-frame calls never concatenate
const _PK = { L: new Map(), T: new Map(), hp: new Map() };
function pkey(pre, key) { const m = _PK[pre]; let s = m.get(key); if (s === undefined) { s = pre + key; m.set(key, s); } return s; }
/** true (and re-arms) if at least `seconds` passed since the last true for this key. */
export function ready(ctx, key, seconds) {
  const tm = timers(ctx), t = ctx.game.time.now;
  if (t - (tm[key] ?? -1e9) < seconds) return false;
  tm[key] = t; return true;
}
/** Lock a key for `seconds` (lockouts after a slam, a quick-draw, ...). */
export function lock(ctx, key, seconds) { timers(ctx)[pkey('L', key)] = ctx.game.time.now + seconds; }
export function locked(ctx, key) { return ctx.game.time.now < (timers(ctx)[pkey('L', key)] ?? -1); }
/**
 * Fixed-rate ticker: returns how many ticks of `interval` are due this frame (0, 1, rarely 2). Use for
 * "every 0.1 s" damage ticks inside hold/update so the rate does not depend on the frame rate.
 */
export function ticks(ctx, key, interval, dt) {
  const tm = timers(ctx);
  const tk = pkey('T', key);
  let acc = (tm[tk] ?? interval) + dt, n = 0;
  while (acc >= interval && n < 3) { acc -= interval; n++; }
  tm[tk] = Math.min(acc, interval);
  return n;
}
/** Reset a ticks() accumulator so the next call fires immediately. */
export function resetTicks(ctx, key) { timers(ctx)[pkey('T', key)] = undefined; }
/** Start / overwrite this hand's cooldown (e.g. only after a missed catch). */
export function startCooldown(ctx, seconds) {
  const c = ctx.caster; if (!c || !c.cooldowns || ctx.side === 'both') return;
  c.cooldowns[ctx.side] = seconds; c.cooldownMax[ctx.side] = seconds || 1;
}

// ------------------------------------------------------------------------------------ gestures
/** Hand distance to the caster's head (m). */
export function headDistance(ctx, hand = ctx.hand) { return hand ? headOf(ctx, _a).distanceTo(hand.pos) : 99; }
/** Hand within r of the head (drinking, breathing, whispering). Always false on desktop. */
export function nearHead(ctx, r = 0.25, hand = ctx.hand) { return tracked(ctx) && headDistance(ctx, hand) < r; }
/** Radial hand speed relative to the head (m/s): + moving away (push / punch), − toward (pull / yank). */
export function radialSpeed(ctx, hand = ctx.hand) {
  headOf(ctx, _a); _b.subVectors(hand.pos, _a); _b.y *= 0.5;
  const l = _b.length(); return l > 1e-3 ? hand.vel.dot(_b) / l : 0;
}
/** Punch / thrust: hand moving along its aim faster than minSpeed (and away from the head). Tracked hands only. */
export function thrusting(ctx, minSpeed = 2, hand = ctx.hand) {
  return tracked(ctx) && hand.vel.dot(hand.aimDir) > minSpeed && radialSpeed(ctx, hand) > minSpeed * 0.5;
}
/** Hand yanked back toward the body faster than minSpeed. */
export function yanking(ctx, minSpeed = 1.5, hand = ctx.hand) { return tracked(ctx) && radialSpeed(ctx, hand) < -minSpeed; }
/** Hand still (speed below maxSpeed). */
export function still(ctx, maxSpeed = 0.4, hand = ctx.hand) { return hand.speed < maxSpeed; }
/** Distance between the two hands (m); 99 without the other hand. */
export function handGap(ctx) { return ctx.otherHand ? ctx.hand.pos.distanceTo(ctx.otherHand.pos) : 99; }
/** Unit swing direction from the hand path over the last `seconds` (writes out; returns |displacement|). */
export function swingDir(ctx, out, seconds = 0.12, hand = ctx.hand) {
  if (hand.pastPosition) { hand.pastPosition(seconds, _a); out.subVectors(hand.pos, _a); } else out.copy(hand.vel).multiplyScalar(seconds);
  const l = out.length(); if (l > 1e-5) out.divideScalar(l); else out.copy(hand.aimDir);
  return l;
}
/** Desktop "flick": hand lag velocity from mouse motion projected on the head's up axis (+ up, − down). */
export function flickUp(ctx, hand = ctx.hand) { return hand.vel.y; }
/** Edge detector on any Button-like (works for the OTHER hand's buttons too). Call once per frame per key. */
export function edge(ctx, key, pressed) {
  const st = ctx.state, k = '_e' + key, was = !!st[k];
  st[k] = !!pressed;
  return pressed && !was ? 1 : !pressed && was ? -1 : 0;
}

// ------------------------------------------------------------------------------------ throw
/**
 * Throw velocity at release. Tracked hands: hand velocity × gain + base along it (aim-assisted when it roughly
 * matches the aim); desktop: base speed along the assisted aim plus the mouse-flick lag velocity.
 * Writes the unit direction into outDir and returns the speed (clamped to maxSpeed).
 */
export function throwVelocity(ctx, outDir, base = 10, gain = 1.6, maxSpeed = 40) {
  const h = ctx.hand;
  ctx.aim(outDir, 5, 60);
  let speed = base;
  if (tracked(ctx) && h.speed > 1.5) {
    _a.copy(h.vel).divideScalar(h.speed);
    if (_a.dot(outDir) > Math.cos(28 * Math.PI / 180)) outDir.lerp(_a, 0.4).normalize(); else outDir.copy(_a);
    speed = base * 0.5 + h.speed * gain;
  } else if (!tracked(ctx)) {
    outDir.y += 0.08; outDir.normalize();                 // desktop: slight lob so it does not dig in at once
    speed = base + Math.min(6, h.speed) * gain;
  }
  return clamp(speed, 2, maxSpeed);
}

// ------------------------------------------------------------------------------------ grip pose + desktop swings
/**
 * Desktop swing arcs (grip-space rotations, radians): the held model AND the blade test both follow them, so a
 * mouse click performs a real swept swing. [pitch0, yaw0, pitch1, yaw1, roll]
 */
// The desktop visual grip (arms) holds the handle ~60° above the aim (sword "ready" stance), so the strike
// arcs pitch the blade down to the horizontal (≈ -1 rad) while sweeping.
export const ARCS = {
  slash: [-0.85, 1.25, -1.05, -1.35, -0.35],
  backslash: [-0.85, -1.25, -1.05, 1.35, 0.35],
  chop: [0.9, 0.1, -1.9, -0.05, 0],
  upper: [-1.9, -0.1, 0.5, 0.05, 0],
  thrust: [-1.0, 0, -1.0, 0, 0],
};
/**
 * Start a desktop swing animation on this hand. kind: 'slash'|'backslash'|'chop'|'upper'|'thrust'.
 * duration = strike time; the return to rest (0.3 s) is "muted" (st.anim.muted) so it never hits.
 */
export function startSwing(ctx, kind = 'slash', duration = 0.24) {
  const st = ctx.state;
  const a = st.anim || (st.anim = { t: 0, dur: 0.24, kind: 'slash', on: false, muted: false, q: new THREE.Quaternion(), push: 0 });
  a.kind = ARCS[kind] ? kind : 'slash'; a.dur = duration; a.t = 0; a.on = true; a.muted = false;
  return a;
}
/** Pick an arc from the desktop mouse flick (hand lag velocity): down = chop, up = upper, else alternate slashes. */
export function desktopArc(ctx) {
  const v = ctx.hand.vel, st = ctx.state;
  if (v.y < -0.6) return 'chop';
  if (v.y > 0.6) return 'upper';
  st._alt = !st._alt;
  return st._alt ? 'slash' : 'backslash';
}
/** Advance the swing animation (call once per frame from update). Returns the animation phase or null. */
export function animStep(ctx, dt) {
  const a = ctx.state.anim;
  if (!a || !a.on) return null;
  a.t += dt;
  const arc = ARCS[a.kind], ret = 0.3;
  let p, y, r = arc[4], push = 0;
  if (a.t <= a.dur) {
    const k = ease(a.t / a.dur);
    p = arc[0] + (arc[2] - arc[0]) * k; y = arc[1] + (arc[3] - arc[1]) * k;
    if (a.kind === 'thrust') push = Math.sin(k * Math.PI) * 0.45;
    a.muted = false;
  } else if (a.t <= a.dur + ret) {
    const k = ease((a.t - a.dur) / ret);
    p = arc[2] * (1 - k); y = arc[3] * (1 - k); r *= 1 - k;
    a.muted = true;
  } else { a.on = false; a.muted = false; a.q.identity(); a.push = 0; return null; }
  if (a.t <= a.dur) r *= Math.sin(clamp01(a.t / a.dur) * Math.PI);
  _e.set(p, y, r, 'YXZ');
  a.q.setFromEuler(_e); a.push = push;
  return a;
}
/** True while a desktop swing is in its strike phase (hits allowed). */
export function swinging(ctx) { const a = ctx.state.anim; return !!(a && a.on && !a.muted); }
/** True while a desktop swing animation (strike or return) runs. */
export function animating(ctx) { const a = ctx.state.anim; return !!(a && a.on); }
/**
 * Model frame of a def inside the grip: def.modelOffset {pos, rot, yaw} — pos / rot exactly as HandView places
 * the model, then the geometry's baked yaw (models.js AIM_HOLD). The left frame is HandView's mirror image of the
 * right one: pos.x / rot.y / rot.z negated, and the baked yaw negated only with def.mirrorLeft (HandView mirrors the
 * geometry with scale.x = −1, which flips the yaw baked into it). Cached on the def; null without a modelOffset.
 */
function holdFrame(def, left) {
  const off = def && def.modelOffset;
  if (!off) return null;
  let f = def._holdFrame;
  if (!f || f.off !== off) {
    const p = off.pos || [0, 0, 0], r = off.rot || [0, 0, 0], yaw = off.yaw || 0;
    const mk = (sx, sy) => ({
      pos: new THREE.Vector3(p[0] * sx, p[1], p[2]),
      quat: new THREE.Quaternion().setFromEuler(new THREE.Euler(r[0], r[1] * sx, r[2] * sx)).multiply(new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0, 1, 0), yaw * sy)),
    });
    f = { off, aim: off.yaw !== undefined, right: mk(1, 1), left: mk(-1, def.mirrorLeft ? -1 : 1) };
    Object.defineProperty(def, '_holdFrame', { value: f, writable: true, configurable: true, enumerable: false });
  }
  return left ? f.left : f.right;
}
/**
 * World grip pose including the desktop swing animation and the def's model frame (def.modelOffset): grip-space
 * points of a def (gripPoint / gripDir) are in the space its model is authored in. Writes outPos / outQuat.
 */
export const POSE_RAW = 1, POSE_NOHOLD = 2;     // gripPose flags: skip ctx.state.pose / stop before the def's hold frame
export function gripPose(ctx, outPos, outQuat, flags = 0) {
  const h = ctx.hand, a = ctx.state.anim;
  outPos.copy(h.pos); outQuat.copy(h.quat);
  // desktop: the held model hangs on the arms' visual grip (a natural fist pose derived from the aim ray),
  // so blade / muzzle / string points follow what the player sees
  if (ctx.local && ctx.side !== 'both' && !ctx.game.rig?.isXR) {
    const arms = ctx.game.arms, at = arms && !arms.__null && arms.active ? arms.attachPoint?.(ctx.side) : null;
    if (at && at.isObject3D) {
      outQuat.copy(at.quaternion);
      const dp = ctx.def?.desktopPitch;
      if (dp) outQuat.multiply(_q.setFromAxisAngle(_c.set(1, 0, 0), dp));
    }
  }
  if (a && a.on) {
    outQuat.multiply(a.q);
    if (a.push) outPos.addScaledVector(_c.set(0, 0, -1).applyQuaternion(outQuat), a.push);
  }
  // pose override (grips.js: two-hand slide grip, stuck blade): a grip-local transform {on, p, q} set per frame
  const ps = ctx.state.pose;
  if (ps && ps.on && !(flags & POSE_RAW)) { outPos.add(_c.copy(ps.p).applyQuaternion(outQuat)); outQuat.multiply(ps.q); }
  if (flags & POSE_NOHOLD) return outPos;
  const hf = holdFrame(ctx.def, ctx.side === 'left');
  if (hf) {
    // AIM_HOLD turns a grip into the target-ray frame. AI stand-in hands (VirtualHand: quat == aimQuat, no grip)
    // already are that frame: use the aim itself so their muzzle / string points stay on the shot ray.
    if (hf.aim && h.aimQuat && h.aimQuat !== h.quat && h.quat.angleTo(h.aimQuat) < 0.01 && !(a && a.on)) {
      _m4.lookAt(_zero, h.aimDir, _up); outQuat.setFromRotationMatrix(_m4);
    } else { outPos.add(_c.copy(hf.pos).applyQuaternion(outQuat)); outQuat.multiply(hf.quat); }
  }
  return outPos;
}
/** Grip-space point -> world (with the swing animation). */
export function gripPoint(ctx, x, y, z, out) {
  gripPose(ctx, _d, _q2);
  return out.set(x, y, z).applyQuaternion(_q2).add(_d);
}
/** Grip-space direction -> world. */
export function gripDir(ctx, x, y, z, out) {
  gripPose(ctx, _d, _q2);
  return out.set(x, y, z).applyQuaternion(_q2).normalize();
}

// ------------------------------------------------------------------------------------ held model control
/** The local player's held-model instance for this hand (HandView), or null (AI, no model yet, other defs). */
export function heldModel(ctx) {
  if (!ctx.local || ctx.side === 'both') return null;
  const hv = ctx.spells?.handView, h = hv?.hands?.[ctx.side];
  const m = h?.model;
  if (!m || h.shownId !== ctx.def?.id) return null;
  if (!m.userData.base) m.userData.base = { pos: m.position.clone(), quat: m.quaternion.clone(), scale: m.scale.clone() };
  return m;
}
/**
 * Per-frame held-model pose: swing animation, recoil kick decay, and visibility/conjure scale
 * (ctx.state.show: 0..1, default 1; 0 = hidden while thrown / not conjured). Archetypes call it from update.
 */
export function heldPose(ctx, dt) {
  const m = heldModel(ctx);
  const st = ctx.state;
  if (st.kick) st.kick = Math.max(0, st.kick - dt * 9);
  if (!m) return;
  const b = m.userData.base, a = st.anim;
  m.quaternion.copy(b.quat);
  m.position.copy(b.pos);
  const ps = st.pose;
  if (ps && ps.on) { m.quaternion.premultiply(ps.q); m.position.applyQuaternion(ps.q).add(ps.p); }   // see gripPose
  if (a && a.on) {
    // rotate the model around the grip origin (pre-multiply in parent = grip space)
    m.quaternion.premultiply(a.q);
    m.position.applyQuaternion(a.q);
    if (a.push) m.position.z -= a.push;
  }
  if (st.kick) {
    // back along the model's own +Z (the barrel axis) and muzzle-up about its own X (model frame, see gripPose)
    const k = st.kick * st.kick;
    m.position.add(_c.set(0, 0, (st.kickBack ?? 0.035) * k).applyQuaternion(b.quat));
    _q.setFromAxisAngle(_c.set(1, 0, 0).applyQuaternion(b.quat), (st.kickPitch ?? 0.3) * k);
    m.quaternion.premultiply(_q);
  }
  const dp = ctx.def?.desktopPitch;
  if (dp && !ctx.game.rig?.isXR) {           // desktop-only tilt of the held model (see gripPose)
    _q.setFromAxisAngle(_c.set(1, 0, 0), dp);
    m.quaternion.premultiply(_q); m.position.applyQuaternion(_q);
  }
  const s = st.show ?? 1;
  const sc = s <= 0.001 ? 1e-4 : s;
  m.scale.copy(b.scale).multiplyScalar(sc);
}
/** Recoil: kicks the model back/up (decays in heldPose) + haptic. */
export function kick(ctx, back = 0.035, pitch = 0.3, haptic = 0.5, ms = 40) {
  const st = ctx.state; st.kick = 1; st.kickBack = back; st.kickPitch = pitch;
  ctx.haptic(haptic, ms);
}
/** Show / hide / scale the held model (0 hidden .. 1 full); applied by heldPose. */
export function show(ctx, s) { ctx.state.show = s; }

// ------------------------------------------------------------------------------------ deferred contexts
/**
 * Snapshot of what an effect needs after the hook returned (projectile callbacks, entities, buffs):
 * kit-compatible ({game, spells, owner, authority, ...} with inExecute=true so kit calls never re-broadcast).
 * Allocates (once per cast, never per frame).
 */
export function fxCtx(ctx) {
  if (ctx._fx) return ctx;
  return {
    _fx: true,
    game: ctx.game, spells: ctx.spells, owner: ctx.owner, def: ctx.def, side: ctx.side, caster: ctx.caster,
    hand: ctx.hand, otherHand: ctx.otherHand, authority: ctx.authority !== false, local: !!ctx.local,
    inExecute: true, state: ctx.state, kit,
    haptic(i, ms) { this.hand?.haptic?.(i, ms); },
    sound(name, pos, opts) { return this.game.audio?.play?.(name, pos || null, opts); },
  };
}

// ------------------------------------------------------------------------------------ combatant queries
/**
 * Call cb(c, point, dist) for every living combatant whose aim point is within r of pos.
 * opts: hostile (default true: only hostile to the owner), self (include the owner), friends (only same team).
 * Returns the number visited. Safe to damage inside cb (iterates a private copy).
 */
export function forEachCombatant(ctx, pos, r, cb, opts) {
  const g = ctx.game, owner = ctx.owner;
  const hostile = opts?.hostile ?? true, self = !!opts?.self, friends = !!opts?.friends;
  const list = kit.combatantsCopy(g, _combat);
  let n = 0;
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (!c.alive) continue;
    if (c === owner) { if (!self) continue; } else if (friends) { if (g.isHostile(owner, c)) continue; } else if (hostile && owner && !g.isHostile(owner, c)) continue;
    kit.aimPointOf(c, _b);
    const d = _b.distanceTo(pos);
    if (d > r + (c.radius || 0.4)) continue;
    n++; cb(c, _b, d);
  }
  return n;
}
/** Hostiles within r of segment a-b: cb(c, point). */
export function forEachAlongSegment(ctx, a, b, r, cb) {
  const g = ctx.game, owner = ctx.owner;
  const list = kit.combatantsCopy(g, _combat);
  let n = 0;
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (c === owner || !c.alive || (owner && !g.isHostile(owner, c))) continue;
    if (kit.sweepCombatant(c, a, b, r) < 0) continue;
    kit.aimPointOf(c, _c);
    n++; cb(c, _c);
  }
  return n;
}
/** Hostiles inside a cone (origin, unit dir, range, half-angle deg): cb(c, point, dist, k (1 near .. 0.5 far)). */
export function forEachInCone(ctx, origin, dir, range, angleDeg, cb) {
  const cosA = Math.cos(angleDeg * Math.PI / 180);
  return forEachCombatant(ctx, origin, range, (c, p, d) => {
    _a.subVectors(p, origin);
    if (d > 1e-3 && _a.dot(dir) / d < cosA - (c.radius || 0.4) / Math.max(d, 1)) return;
    cb(c, p, d, 1 - 0.5 * d / range);
  });
}
/** Damage with the authority rule (kit.hurt) — the only way content should deal damage directly. */
export const hurt = (ctx, target, amount, type, point, dir) => kit.hurt(ctx, target, amount, type, point, dir);
/** Knock a combatant: velocity change dv (m/s) along dir (authority / local-player aware). */
export function shove(ctx, c, dir, dv, up = 0.15) {
  if (!c || (ctx.authority === false && c !== ctx.game.player)) return;
  _a.copy(dir).multiplyScalar(1 - up); _a.y += up; _a.normalize().multiplyScalar(dv * (c.mass || 80));
  c.applyImpulse?.(_a);
}
/** Heal a combatant if possible (player.heal, actor.heal, or hp clamp). */
export function heal(c, amount) {
  if (!c || !c.alive || amount <= 0) return;
  if (typeof c.heal === 'function') c.heal(amount);
  else if (typeof c.hp === 'number') c.hp = Math.min(c.maxHp ?? c.hp + amount, c.hp + amount);
}

// ------------------------------------------------------------------------------------ player movement
/** Blink the local player to the nearest free spot around dest (comfort-safe). Returns false if none. */
export function blink(ctx, dest) {
  const p = ctx.game.player;
  if (!isLocalPlayer(ctx) || !p?.teleportSafe) return false;
  return !!p.teleportSafe(dest);
}
/** Write per-frame motion modifiers for the local player (call every frame while active). */
export function motion(ctx) { return isLocalPlayer(ctx) ? ctx.game.player.motion || null : null; }

// ------------------------------------------------------------------------------------ world queries
const _surf = { point: new THREE.Vector3(), normal: new THREE.Vector3(), piece: null, owner: null, terrain: false, distance: 0 };
/**
 * What the hand aims at (terrain, pieces, actor bodies): REUSED result {point, normal, piece, owner, terrain, distance}
 * or null. mask: kit.Q.world (default), kit.Q.ground (terrain + static), kit.Q.solid (+ actors).
 */
export function aimSurface(ctx, maxDist = 30, mask = kit.Q.world, origin = null, dir = null) {
  const h = ctx.hand;
  const o = origin || (ctx.local && !ctx.game.rig?.isXR && ctx.game.rig ? ctx.game.rig.head : h.aimPos);
  const d = dir || (origin ? h.aimDir : (ctx.local && !ctx.game.rig?.isXR && ctx.game.rig ? ctx.game.rig.headForward : h.aimDir));
  const hit = kit.raycast(ctx.game, o, d, maxDist, mask, ctx.owner);
  if (!hit) return null;
  _surf.point.copy(hit.point); _surf.normal.copy(hit.normal); _surf.distance = hit.distance;
  _surf.owner = hit.owner || null;
  _surf.piece = hit.owner && hit.owner.kind === 'piece' ? hit.owner : null;
  _surf.terrain = !!(hit.owner && hit.owner.kind === 'terrain');
  return _surf;
}
/** Ground height under a point (terrain or static piece tops via a downward ray from y+up). */
export function groundAt(game, pos, up = 1.5, maxDown = 6) {
  _a.set(pos.x, pos.y + up, pos.z);
  const hit = kit.raycast(game, _a, _c.set(0, -1, 0), up + maxDown, kit.Q.ground, null);
  if (hit) return hit.point.y;
  return game.terrain ? game.terrain.heightAt(pos.x, pos.z) : pos.y;
}

// ------------------------------------------------------------------------------------ feedback shortcuts
/** particles.burst with a colour (presets only — see the guide's cheat-sheet). */
export function burst(game, preset, pos, scale = 1, dir = null, color = null, color2 = null) {
  if (color || color2) { _BOPTS.color = color || undefined; _BOPTS.color2 = color2 || undefined; return game.particles?.burst?.(preset, pos, scale, dir, _BOPTS); }
  return game.particles?.burst?.(preset, pos, scale, dir);
}
const _BOPTS = { color: undefined, color2: undefined };
/** Short glow flash on the MagicFX glow batch (this frame only; call each frame for a sustained glow). */
export function glow(ctx, pos, size, color, a = 1, core = 0.5) {
  ctx.spells?.fx?.glows?.add(pos.x, pos.y, pos.z, size, color.r, color.g, color.b, a, core);
}
/** A straight or sagging glowing line on the shared ribbon batch (cords, strings, tethers, beams). */
export function line(ctx, a, b, color, width = 0.012, alpha = 0.9, sag = 0, segs = 1) {
  const rib = ctx.spells?.fx?.ribbons; if (!rib) return;
  rib.start();
  const n = sag ? Math.max(4, segs) : 1;
  for (let i = 0; i <= n; i++) {
    const t = i / n;
    _d.lerpVectors(a, b, t);
    if (sag) _d.y -= sag * 4 * t * (1 - t);
    rib.point(_d.x, _d.y, _d.z, width, color.r, color.g, color.b, alpha, 0.5);
  }
  rib.end();
}
/** Haptic ramp helper (pulses every interval s while called). */
export function hapticPulse(ctx, key, interval, intensity, ms = 20) { if (ready(ctx, pkey('hp', key), interval)) ctx.haptic(intensity, ms); }
/** Rare decisive moment: slow motion (online-safe: Game ignores it online). Use at most for big finishers. */
export function hitStop(ctx, seconds = 0.25, scale = 0.35) { if (ctx.local) ctx.game.slowMo?.(seconds, scale); }

export { clamp, clamp01 };
