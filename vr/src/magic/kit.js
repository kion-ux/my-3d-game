// Content-author kit: reusable building blocks for spells / weapons / items / tools.
// Every function takes a ctx (HandCtx from SpellCaster, or the replay ctx built by
// spells.remoteCast) that provides { game, spells, owner, side, hand, def, state, authority, local, inExecute }.
//
// DAMAGE AUTHORITY: ctx.authority === false (network replay of a remote player's cast) means
// "visuals + physics only, damage ONLY to the local player". All kit damage helpers obey it, so
// content written with the kit is network-safe automatically.
//
// NETWORK: kit calls made from a local hook OUTSIDE def.execute auto-broadcast a replay payload
// ({spellId, side, origin, dir, power, extra:{kit, opts}}); the receiving side re-runs the same kit
// call with authority=false (callback options such as onHit only run on the caster's machine).
// Defs that cast through ctx.cast() + def.execute() replicate exactly instead.
import * as THREE from 'three';
import { GROUP, groups } from '../core/config.js';
import { clamp, clamp01, smoothstep, distPointSegment } from '../core/math.js';

const G = GROUP;
/** Scene-query collision-group masks (query membership = all, filter = what we want to hit). */
export const Q = {
  world: groups(0xffff, G.TERRAIN | G.STATIC | G.DEBRIS | G.HELD),
  solid: groups(0xffff, G.TERRAIN | G.STATIC | G.DEBRIS | G.HELD | G.ACTOR),
  ground: groups(0xffff, G.TERRAIN | G.STATIC),
  terrain: groups(0xffff, G.TERRAIN),
  pieces: groups(0xffff, G.STATIC | G.DEBRIS | G.HELD),
};

const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3(), _d = new THREE.Vector3();
const _e = new THREE.Vector3(), _f = new THREE.Vector3(), _t = new THREE.Vector3(), _n = new THREE.Vector3();
const _o = new THREE.Vector3(), _dir = new THREE.Vector3(), _vel = new THREE.Vector3(), _up = new THREE.Vector3(0, 1, 0);
const _ground = new THREE.Vector3();
const _plane = new THREE.Plane();
const _cutHit = { center: new THREE.Vector3(), radius: 0 };
const _col = new THREE.Color();
const _combat = [];
const _chainHit = [];

/** Copy game.combatants() into a private array (safe to iterate while calling worldFX, which reuses it). */
export function combatantsCopy(game, out = _combat) {
  const src = game.combatants ? game.combatants() : [];
  out.length = 0;
  for (let i = 0; i < src.length; i++) out.push(src[i]);
  return out;
}

export function aimPointOf(c, out) {
  if (c.getAimPoint) return c.getAimPoint(out);
  return out.copy(c.center || c.position);
}

export function colorOf(css, out = new THREE.Color()) {
  if (css && css.isColor) return out.copy(css);
  return out.set(css ?? '#ffffff');
}

// ------------------------------------------------------------------------------------ queries
let _phys = null, _exOwner = null;
function _pred(col) {
  const o = _phys.owners.get(col.handle);
  if (!o) return true;
  if (o === _exOwner || (o.combatant && o.combatant === _exOwner)) return false;
  if (o.kind === 'ward' || o.kind === 'projectile') return false;
  if (o.heldBy && o.heldBy.owner === _exOwner) return false;
  return true;
}
const _rayOpts = { groups: Q.world, predicate: undefined };
/** physics.raycast that ignores colliders of `excludeOwner` (its body parts, its held objects) and wards.
 *  Returns the reused physics hit (copy what you keep) or null. */
export function raycast(game, origin, dir, maxDist, mask = Q.world, excludeOwner = null) {
  const ph = game.physics;
  if (!ph || !ph.world || maxDist <= 0) return null;
  _phys = ph; _exOwner = excludeOwner;
  _rayOpts.groups = mask; _rayOpts.predicate = excludeOwner ? _pred : undefined;
  try { return ph.raycast(origin, dir, maxDist, _rayOpts); } catch (e) { return null; }
}

/** Line of sight between two points through world geometry. */
export function lineOfSight(game, from, to, excludeOwner = null) {
  _d.subVectors(to, from);
  const len = _d.length();
  if (len < 1e-3) return true;
  _d.divideScalar(len);
  return !raycast(game, from, _d, len - 0.3, Q.world, excludeOwner);
}

/** Closest distance between segment p0-p1 and segment q0-q1; writes s (param on p) to _segS. */
let _segS = 0;
export function segSegDist(p0, p1, q0, q1) {
  const d1x = p1.x - p0.x, d1y = p1.y - p0.y, d1z = p1.z - p0.z;
  const d2x = q1.x - q0.x, d2y = q1.y - q0.y, d2z = q1.z - q0.z;
  const rx = p0.x - q0.x, ry = p0.y - q0.y, rz = p0.z - q0.z;
  const a = d1x * d1x + d1y * d1y + d1z * d1z, e = d2x * d2x + d2y * d2y + d2z * d2z;
  const f = d2x * rx + d2y * ry + d2z * rz;
  let s, t;
  if (a <= 1e-9 && e <= 1e-9) { _segS = 0; return Math.sqrt(rx * rx + ry * ry + rz * rz); }
  if (a <= 1e-9) { s = 0; t = clamp01(f / e); }
  else {
    const c = d1x * rx + d1y * ry + d1z * rz;
    if (e <= 1e-9) { t = 0; s = clamp01(-c / a); }
    else {
      const b = d1x * d2x + d1y * d2y + d1z * d2z, den = a * e - b * b;
      s = den > 1e-9 ? clamp01((b * f - c * e) / den) : 0;
      t = (b * s + f) / e;
      if (t < 0) { t = 0; s = clamp01(-c / a); } else if (t > 1) { t = 1; s = clamp01((b - c) / a); }
    }
  }
  _segS = s;
  const x = rx + d1x * s - d2x * t, y = ry + d1y * s - d2y * t, z = rz + d1z * s - d2z * t;
  return Math.sqrt(x * x + y * y + z * z);
}
export function lastSegS() { return _segS; }

/** Combatant capsule (feet .. head) vs swept sphere p0->p1 of radius r. Returns param s in [0,1] or -1. */
export function sweepCombatant(c, p0, p1, r) {
  const h = c.height || 1.7, cr = c.radius || 0.4;
  _e.copy(c.position); _e.y += Math.min(cr, h * 0.5);
  _f.copy(c.position); _f.y += Math.max(h - cr, h * 0.5);
  const d = segSegDist(p0, p1, _e, _f);
  return d <= cr + r ? _segS : -1;
}

// ------------------------------------------------------------------------------------ aiming
/** Hand position pushed `forward` m along the aim direction. */
export function originOf(ctx, out, forward = 0.12) {
  const h = ctx.hand;
  if (!h) return out.copy(ctx.owner?.center || ctx.owner?.position || _up);
  return out.copy(h.pos).addScaledVector(h.aimDir, forward);
}

/**
 * Gentle aim assist: if a hostile combatant lies within `coneDeg` of `dir` (and in line of sight),
 * bend the direction toward its aim point. Writes into `out`; returns the target or null.
 */
let _assistTarget = null;
export function assistDir(game, owner, origin, dir, coneDeg, maxDist, out) {
  _assistTarget = null;
  out.copy(dir);
  if (!owner || coneDeg <= 0) return null;
  const cosMax = Math.cos(coneDeg * Math.PI / 180);
  let best = cosMax, bestDist = 0;
  const list = combatantsCopy(game, _combat);
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (c === owner || !c.alive || !game.isHostile(owner, c)) continue;
    aimPointOf(c, _t);
    _d.subVectors(_t, origin);
    const dist = _d.length();
    if (dist < 0.6 || dist > maxDist) continue;
    const cs = _d.dot(dir) / dist;
    if (cs <= best) continue;
    if (!lineOfSight(game, origin, _t, owner)) continue;
    best = cs; bestDist = dist; _assistTarget = c; _a.copy(_t);
  }
  if (_assistTarget) out.subVectors(_a, origin).normalize();
  return _assistTarget;
}
export function lastAssistTarget() { return _assistTarget; }

/** ctx aim direction (hand aim + assist). */
export function aimDir(ctx, out, assistDeg = 6, range = 60) {
  const h = ctx.hand;
  if (!h) return out.set(0, 0, -1);
  return assistDir(ctx.game, ctx.owner, h.aimPos, h.aimDir, assistDeg, range, out), out;
}

/**
 * Point on the ground the hand aims at (terrain, or terrain+static pieces with includeStatic).
 * Returns a REUSED Vector3 (copy it) or null.
 */
export function aimGround(ctx, maxDist = 40, includeStatic = false) {
  const h = ctx.hand, g = ctx.game;
  if (!h) return null;
  const hit = raycast(g, h.aimPos, h.aimDir, maxDist, includeStatic ? Q.ground : Q.terrain, ctx.owner);
  if (hit) return _ground.copy(hit.point);
  // fallback: march the terrain heightfield (first frames before the collider exists, tests)
  const t = g.terrain;
  if (!t || h.aimDir.y > -0.02) return null;
  for (let s = 0.5; s <= maxDist; s += 0.5) {
    _t.copy(h.aimPos).addScaledVector(h.aimDir, s);
    if (!t.inside(_t.x, _t.z)) return null;
    const gy = t.heightAt(_t.x, _t.z);
    if (_t.y <= gy) { _t.y = gy; return _ground.copy(_t); }
  }
  return null;
}

// ------------------------------------------------------------------------------------ damage (authority aware)
/** Damage through worldFX with the network authority rule. */
export function hurtAs(game, owner, authority, target, amount, type = 'magic', point = null, dir = null) {
  if (!target || amount <= 0) return 0;
  if (authority === false && target !== game.player) return 0;
  return game.worldFX?.damage?.(target, amount, type, owner, point, dir) || 0;
}
export function hurt(ctx, target, amount, type, point, dir) { return hurtAs(ctx.game, ctx.owner, ctx.authority, target, amount, type, point, dir); }

/** worldFX.explode with the authority rule (non-authoritative: visuals/physics + damage to the local player only). */
export function explodeAs(game, owner, authority, pos, opts) {
  const wfx = game.worldFX;
  if (!wfx) return;
  opts.owner = owner;
  if (authority !== false) { wfx.explode(pos, opts); return; }
  const dmg = opts.damage ?? 25, shock = opts.shock;
  opts.damage = 0; opts.shock = 0;
  wfx.explode(pos, opts);
  opts.damage = dmg; opts.shock = shock;
  const p = game.player;
  if (!p || !p.alive || p === owner || dmg <= 0) return;
  aimPointOf(p, _a);
  const R = (opts.radius ?? 4) + (p.radius || 0.4), d = _a.distanceTo(pos);
  if (d > R) return;
  const k = 1 - smoothstep(0, R, d) * 0.85;
  wfx.damage(p, dmg * k, opts.type ?? (opts.fire ? 'fire' : 'blast'), owner, _a, null);
}
export function explode(ctx, pos, opts) { explodeAs(ctx.game, ctx.owner, ctx.authority, pos, opts); }

/** Short shock status (stagger) on a combatant, authority aware. */
export function stun(ctx, c, seconds) {
  if (!c || !c.status || (ctx.authority === false && c !== ctx.game.player)) return;
  c.status.shock = Math.max(c.status.shock || 0, seconds);
}

/** worldFX.shock with the authority rule. Returns the hit list (worldFX's array). */
export function shockAs(game, owner, authority, pos, radius, damage) {
  const wfx = game.worldFX;
  if (!wfx) return null;
  if (authority !== false) return wfx.shock(pos, radius, damage, owner);
  const hit = wfx.shock(pos, radius, 0, owner);
  if (hit && hit.indexOf(game.player) >= 0) wfx.damage(game.player, damage, 'shock', owner, game.player.center, null);
  return hit;
}

// ------------------------------------------------------------------------------------ world cut
/**
 * Slice pieces / trench the terrain / cut grass along a plane WITHOUT touching combatants
 * (worldFX.cut also damages + onCut()s every combatant in the region, which is wrong for network
 * replays and for blades that do their own per-target damage). Returns the number of pieces cut.
 * opts: owner, pushApart=2, trenchDepth=0 (m), trenchWidth=0.45
 */
export function cutWorld(game, plane, center, radius, opts = {}) {
  const wfx = game.worldFX;
  if (wfx && wfx.cutWorldOnly) return wfx.cut(plane, center, radius, { ...opts, combatants: false, damage: 0 });
  const n = game.pieces?.slice?.(plane, center, radius, { owner: opts.owner ?? null, separation: opts.pushApart ?? 2 }) || 0;
  const depth = opts.trenchDepth ?? 0;
  if (depth > 0 && game.terrain && wfx) {
    const fn = wfx.trench || wfx._trenchAlongPlane;
    if (fn) fn.call(wfx, plane, center, radius, depth, opts.trenchWidth ?? 0.45);
  }
  game.grass?.cut?.(plane, center, radius);
  return n;
}

// ------------------------------------------------------------------------------------ broadcast helper
/** JSON-safe shallow copy of kit options (functions dropped, vectors -> arrays). */
export function sanitize(opts) {
  if (!opts || typeof opts !== 'object') return null;
  const out = {};
  for (const k in opts) {
    const v = opts[k];
    if (v === undefined || typeof v === 'function') continue;
    if (v && v.isVector3) out[k] = [v.x, v.y, v.z];
    else if (v && v.isColor) out[k] = `#${v.getHexString()}`;
    else if (v && typeof v === 'object') { if (!v.isObject3D && k !== 'owner' && k !== 'target') out[k] = Array.isArray(v) ? v.slice() : sanitize(v); }
    else out[k] = v;
  }
  return out;
}
function maybeBroadcast(ctx, kitName, origin, dir, opts) {
  if (!ctx.local || ctx.inExecute || !ctx.spells) return;
  ctx.spells.broadcastKit(ctx, kitName, origin, dir, opts);
}

// ------------------------------------------------------------------------------------ projectile
/**
 * Fire a projectile from the hand. opts = projectiles 'custom' options (see Projectiles.js) plus:
 *   type ('custom' | named preset), speed (m/s, default 24), origin?, dir?, assist (deg, 6), range (assist, 80),
 *   spread (deg), inherit (fraction of hand velocity added), forward (spawn offset, 0.15)
 * Returns the projectile (or null).
 */
export function shootProjectile(ctx, opts = {}) {
  const g = ctx.game, P = g.projectiles;
  if (!P || !P.spawn) return null;
  const origin = _o;
  if (opts.origin) origin.copy(opts.origin); else originOf(ctx, origin, opts.forward ?? 0.15);
  if (opts.dir) _dir.copy(opts.dir).normalize();
  else if (ctx.hand) assistDir(g, ctx.owner, ctx.hand.aimPos, ctx.hand.aimDir, opts.assist ?? 6, opts.range ?? 80, _dir);
  else _dir.set(0, 0, -1);
  if (opts.spread) {
    const s = opts.spread * Math.PI / 180;
    _dir.x += (Math.random() - 0.5) * 2 * s; _dir.y += (Math.random() - 0.5) * 2 * s; _dir.z += (Math.random() - 0.5) * 2 * s;
    _dir.normalize();
  }
  _vel.copy(_dir).multiplyScalar(opts.speed ?? 24);
  if (opts.inherit && ctx.hand) _vel.addScaledVector(ctx.hand.vel, opts.inherit);
  const p = P.spawn(opts.type || 'custom', origin, _vel, ctx.owner, opts);
  if (p) p.authority = ctx.authority !== false;
  maybeBroadcast(ctx, 'shoot', origin, _dir, opts);
  return p;
}

// ------------------------------------------------------------------------------------ beam (lightning-like)
const _beamRes = { point: new THREE.Vector3(), target: null, distance: 0, ward: null, normal: new THREE.Vector3() };
/**
 * Instant beam along the aim: first hit among combatants (capsules), world colliders and wards.
 * opts: origin?, dir?, range=40, assist=6, damage=20, dmgType='shock', chain=0, chainRadius=7,
 *   chainFalloff=0.7, color='#c9b8ff', width=0.05, life=0.16, branches=2, skyFlash=0, impulse=0,
 *   worldShock=true (shock splash at world hits), sound, onHit(result)
 * Returns a reused result { point, target, distance, ward, normal }.
 */
export function beam(ctx, opts = {}) {
  const g = ctx.game, owner = ctx.owner, spells = ctx.spells;
  const range = opts.range ?? 40;
  const origin = _o;
  if (opts.origin) origin.copy(opts.origin); else originOf(ctx, origin, 0.1);
  if (opts.dir) _dir.copy(opts.dir).normalize();
  else if (ctx.hand) assistDir(g, owner, ctx.hand.aimPos, ctx.hand.aimDir, opts.assist ?? 6, range, _dir);
  else _dir.set(0, 0, -1);
  maybeBroadcast(ctx, 'beam', origin, _dir, opts);
  const res = _beamRes;
  res.target = null; res.ward = null; res.distance = range;
  res.point.copy(origin).addScaledVector(_dir, range); res.normal.copy(_dir).negate();
  // world
  const hit = raycast(g, origin, _dir, range, Q.solid, owner);
  if (hit) {
    res.distance = hit.distance; res.point.copy(hit.point); res.normal.copy(hit.normal);
    const cmb = g.worldFX?.combatantOf?.(hit.owner);
    if (cmb && cmb !== owner) res.target = cmb;
  }
  // combatant capsules (players / remotes / small actors)
  _b.copy(origin).addScaledVector(_dir, res.distance);
  const list = combatantsCopy(g, _combat);
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (c === owner || !c.alive || (owner && !g.isHostile(owner, c))) continue;
    const s = sweepCombatant(c, origin, _b, 0.12);
    if (s < 0) continue;
    const d = s * res.distance;
    if (d < res.distance || !res.target) { res.distance = d; res.target = c; aimPointOf(c, res.point); }
  }
  // wards block beams
  const w = spells?.wardHit?.(origin, _dir, res.distance, owner);
  if (w) { res.ward = w.ward; res.target = null; res.distance = w.t; res.point.copy(origin).addScaledVector(_dir, w.t); w.ward.onBlock?.(null, res.point); }
  // visuals
  _col.set(opts.color ?? '#c9b8ff');
  spells?.effects?.bolt(origin, res.point, _col, opts.width ?? 0.05, opts.life ?? 0.16, opts.branches ?? 2);
  if (opts.sound !== false) g.audio?.play?.(opts.sound || 'lightning', origin, { volume: opts.volume ?? 0.9 });
  if (opts.skyFlash) g.sky?.flash?.(_col, opts.skyFlash);
  // effects
  const dmg = opts.damage ?? 20, type = opts.dmgType ?? 'shock';
  if (res.target) {
    hurt(ctx, res.target, dmg, type, res.point, _dir);
    if (type === 'shock') stun(ctx, res.target, 0.5);
    if (opts.impulse) { _a.copy(_dir).multiplyScalar(opts.impulse * (res.target.mass || 80)); res.target.applyImpulse?.(_a); }
    g.particles?.burst?.('shockHit', res.point, 0.6);
    if (opts.chain) chain(ctx, res.target, opts.chain, opts.chainRadius ?? 7, dmg * (opts.chainFalloff ?? 0.7), _col, opts.width ?? 0.05, type);
  } else if (!res.ward && hit && res.distance < range - 0.01) {
    if (opts.worldShock !== false) {
      if (type === 'shock') shockAs(g, owner, ctx.authority, res.point, 1.2, dmg * 0.5);
      g.particles?.burst?.('shockHit', res.point, 0.8);
      g.vfx?.flash?.(res.point, _col.getHex(), 0.8, 0.12);
    }
    if (opts.impulse) g.worldFX?.impulse?.(res.point, 1.2, opts.impulse, { dir: _dir, coneCos: -1, owner, affectPlayer: true });
  }
  if (opts.onHit) { try { opts.onHit(res); } catch (e) { g.reportError('kit.beam onHit', e); } }
  return res;
}

/** Chain from `first` to up to `count` further hostiles within `radius` (line of sight), damage each. */
export function chain(ctx, first, count, radius, damage, color, width = 0.04, type = 'shock') {
  const g = ctx.game, owner = ctx.owner, spells = ctx.spells;
  _chainHit.length = 0; _chainHit.push(first);
  let cur = first;
  const list = combatantsCopy(g, _combat);
  for (let k = 0; k < count; k++) {
    aimPointOf(cur, _a);
    let best = null, bd = radius;
    for (let i = 0; i < list.length; i++) {
      const c = list[i];
      if (!c.alive || c === owner || _chainHit.indexOf(c) >= 0 || (owner && !g.isHostile(owner, c))) continue;
      aimPointOf(c, _t);
      const d = _t.distanceTo(_a);
      if (d < bd && lineOfSight(g, _a, _t, owner)) { bd = d; best = c; }
    }
    if (!best) break;
    aimPointOf(best, _t);
    spells?.effects?.bolt(_a, _t, color, width * 0.8, 0.18, 1);
    hurt(ctx, best, damage, type, _t, null);
    if (type === 'shock') stun(ctx, best, 0.4);
    _chainHit.push(best);
    cur = best;
    damage *= 0.85;
  }
  return _chainHit.length - 1;
}

// ------------------------------------------------------------------------------------ cone
/**
 * Cone effect from the hand (frost breath, gust, flamethrower...). opts: origin?, dir?, range=8,
 * angle=30 (deg, half angle), samples=3, cold=0, heat=0, wet=false, impulse=0, up=0.15, damage=0,
 * dmgType='magic', status:{frozen, burn, wet, shock} (seconds/amount, max-merged; frozenAdd+frozenMax
 * accumulate per call), particles (type),
 * particleCount=6, color, pull=false. Returns the number of combatants affected.
 */
export function cone(ctx, opts = {}) {
  const g = ctx.game, owner = ctx.owner, wfx = g.worldFX;
  const range = opts.range ?? 8, ang = (opts.angle ?? 30) * Math.PI / 180;
  const origin = _o;
  if (opts.origin) origin.copy(opts.origin); else originOf(ctx, origin, 0.1);
  if (opts.dir) _dir.copy(opts.dir).normalize(); else if (ctx.hand) _dir.copy(ctx.hand.aimDir); else _dir.set(0, 0, -1);
  maybeBroadcast(ctx, 'cone', origin, _dir, opts);
  const samples = opts.samples ?? 3, tanA = Math.tan(ang);
  for (let i = 0; i < samples; i++) {
    const t = (i + 1) / samples;
    _a.copy(origin).addScaledVector(_dir, range * t * 0.92);
    // follow the ground when the cone dips into it
    const ter = g.terrain;
    if (ter && ter.inside(_a.x, _a.z)) { const gy = ter.heightAt(_a.x, _a.z); if (_a.y < gy + 0.2) _a.y = gy + 0.2; }
    const r = Math.max(0.7, range * t * tanA);
    if (opts.cold) wfx?.cold?.(_a, r, opts.cold, owner);
    if (opts.heat) wfx?.heat?.(_a, r, opts.heat, owner);
    if (opts.wet) wfx?.wet?.(_a, r, owner);
    if (opts.particles) g.particles?.emit?.(opts.particles, _a, opts.particleCount ?? 6, particleOpts(_dir, r, opts.color));
  }
  if (opts.impulse) wfx?.impulse?.(origin, range, opts.impulse, { dir: opts.pull ? _b.copy(_dir).negate() : _dir, coneCos: Math.cos(ang), up: opts.up ?? 0.15, owner });
  let n = 0;
  const cosA = Math.cos(ang);
  const list = combatantsCopy(g, _combat);
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (c === owner || !c.alive || (owner && !g.isHostile(owner, c))) continue;
    aimPointOf(c, _t);
    _d.subVectors(_t, origin);
    const dist = _d.length();
    if (dist > range + (c.radius || 0.4) || dist < 1e-3) continue;
    if (_d.dot(_dir) / dist < cosA - (c.radius || 0.4) / Math.max(dist, 1)) continue;
    n++;
    const k = 1 - 0.5 * dist / range;
    if (opts.damage) hurt(ctx, c, opts.damage * k, opts.dmgType ?? 'magic', _t, _dir);
    if (opts.status && c.status && (ctx.authority !== false || c === g.player)) {
      const st = opts.status;
      if (st.frozen) { c.status.burn = 0; c.status.frozen = Math.max(c.status.frozen || 0, st.frozen * k); }
      if (st.frozenAdd) { c.status.burn = 0; c.status.frozen = Math.min(st.frozenMax ?? 4, (c.status.frozen || 0) + st.frozenAdd * k); }
      if (st.burn) { c.status.burn = Math.max(c.status.burn || 0, st.burn * k); c.status.burnSource = owner; }
      if (st.wet) c.status.wet = Math.max(c.status.wet || 0, st.wet);
      if (st.shock) c.status.shock = Math.max(c.status.shock || 0, st.shock);
    }
  }
  return n;
}
const _pOpts = { dir: new THREE.Vector3(), spread: 0.4, speed: [3, 7], size: [0.12, 0.35], life: [0.4, 0.8], color: undefined, gravity: 0, drag: 1.5 };
function particleOpts(dir, r, color) {
  _pOpts.dir.copy(dir); _pOpts.spread = 0.5; _pOpts.speed[0] = 2; _pOpts.speed[1] = 5;
  _pOpts.size[0] = 0.15; _pOpts.size[1] = 0.25 + r * 0.12; _pOpts.color = color;
  return _pOpts;
}

// ------------------------------------------------------------------------------------ area
const _areaOpts = { radius: 3, force: 8, damage: 20, crater: 0, fire: 0, cold: 0, shock: 0, vfx: 'magic', type: undefined, owner: null, sound: undefined };
/**
 * Area blast at a point (optionally delayed with a ground telegraph). opts: radius=3, damage=20,
 * dmgType, force=8, fire, cold, shock, crater, vfx='magic', delay=0, telegraph=true, color, sound.
 */
export function area(ctx, point, opts = {}) {
  const g = ctx.game;
  maybeBroadcast(ctx, 'area', point, _up, opts);
  const delay = opts.delay ?? 0;
  if (delay > 0 && ctx.spells?.effects) {
    ctx.spells.effects.delayedBlast(point, delay, opts, ctx.owner, ctx.authority !== false);
    return;
  }
  areaNow(g, ctx.owner, ctx.authority !== false, point, opts);
}
export function areaNow(g, owner, authority, point, opts) {
  const o = _areaOpts;
  o.radius = opts.radius ?? 3; o.force = opts.force ?? 8; o.damage = opts.damage ?? 20; o.crater = opts.crater ?? 0;
  o.fire = opts.fire ?? 0; o.cold = opts.cold ?? 0; o.shock = opts.shock ?? 0; o.vfx = opts.vfx ?? 'magic';
  o.type = opts.dmgType; o.sound = opts.sound;
  explodeAs(g, owner, authority, point, o);
}

// ------------------------------------------------------------------------------------ melee
// ------------------------------------------------------------------------------------ blade events
/**
 * Shared payload of the 'blade:cut' / 'blade:wedge' events (docs/CONTRACTS.md 'Weapon archetypes'): emitted by the
 * arsenal melee archetype (src/arsenal/lib/weapons.js) and meleeBlade when an edged blade cuts a piece or strikes a
 * body. ONE reused object: listeners copy what they need. Vectors are plain [x, y, z] arrays (pure consumers).
 *   kind 'piece'|'body', side, owner, def, local, authority, speed (m/s tip), k, q (cut quality 0..1), edge, steady,
 *   clean, wedge, thrust, sharp, wound, hasFlat, dir, axis, point, normal (cut plane), flat, piece, target, time
 */
export const BLADE_CUT = {
  kind: 'piece', side: 'right', owner: null, def: null, local: false, authority: true, speed: 0, k: 1, q: 1, edge: 1, steady: 1,
  clean: false, wedge: false, thrust: false, sharp: 1, wound: 'slash', hasFlat: false,
  dir: [0, 0, -1], axis: [0, 0, -1], point: [0, 0, 0], normal: [0, 1, 0], flat: [1, 0, 0], piece: null, target: null, time: 0,
};
/** Copy a Vector3 into a 3-array (no allocation). */
export function setArr3(a, v) { a[0] = v.x; a[1] = v.y; a[2] = v.z; return a; }
/** gore G6: gore.strike options of a magic blade hit without opts.cut (wound / bruise only; opts.cut blades sever via onCut). */
const _gbo = { kind: null, a: null, b: null, dir: null, speed: 0, axis: null, flat: null, sharp: 1, damage: 0, owner: null, authority: true,
  assist: true, noCut: true, dmgType: null, length: 0.9, point: null, part: -1, side: null };
function goreBladeOpts(ctx, opts, o, swing, speed, dealt, part) {
  const b = _gbo, dt = opts.dmgType ?? o.dmgType;
  b.kind = dt === 'cut' ? 'slash' : dt === 'impact' || dt === 'blast' ? 'blunt' : null;
  b.a = _a; b.b = _b; b.dir = swing; b.speed = speed; b.axis = _axis; b.damage = dealt; b.owner = ctx.owner;
  b.authority = ctx.authority !== false; b.dmgType = dt; b.length = opts.length ?? o.length; b.point = _t; b.part = part; b.side = ctx.side;
  return b;
}

function emitMagicBlade(ctx, kind, piece, target, speed, swing, axis, point, n) {
  const g = ctx.game, e = BLADE_CUT;
  if (!g.events) return;
  e.kind = kind; e.side = ctx.side; e.owner = ctx.owner; e.def = ctx.def || null; e.local = !!ctx.local; e.authority = ctx.authority !== false;
  e.speed = speed; e.k = 1; e.q = 1; e.edge = 1; e.steady = 1; e.clean = false; e.wedge = false; e.thrust = false; e.sharp = 1; e.wound = 'slash'; e.hasFlat = false;
  setArr3(e.dir, swing); setArr3(e.axis, axis); setArr3(e.point, point); setArr3(e.normal, n);
  e.piece = piece; e.target = target; e.time = g.time.now;
  g.events.emit('blade:cut', e);
}

const _meleeDefaults = { tipOffset: 0.08, length: 0.9, minSpeed: 3, damage: 25, dmgType: 'cut', cut: false, impulse: 6, axis: null, radius: 0.08, perTarget: 0.45, cutRate: 0.25 };
const _axis = new THREE.Vector3();
/**
 * Swept melee blade from the hand pose (call every frame from def.update or def.hold).
 * The blade runs along the hand's local `axis` (default -Z, the fist's forward) from `tipOffset` to
 * `tipOffset+length`. When the tip moves faster than `minSpeed`, the swept segment hits combatants
 * (damage scaled by speed) and pieces (impulse; with cut:true slices them along the swing plane via
 * worldFX.cut, rate-limited). State lives in ctx.state._melee. Returns the number of hits this frame.
 * opts: tipOffset, length, minSpeed, damage, dmgType='cut', cut=false, impulse=6, axis (Vector3 local),
 *   radius=0.08, perTarget=0.45 (s between hits on the same target), cutRate=0.25 (s), color, trail=true
 */
export function meleeBlade(ctx, opts = {}) {
  const h = ctx.hand, g = ctx.game;
  if (!h) return 0;
  const o = _meleeDefaults;
  const tipOffset = opts.tipOffset ?? o.tipOffset, len = opts.length ?? o.length;
  const st = ctx.state._melee || (ctx.state._melee = { base: new THREE.Vector3(), tip: new THREE.Vector3(), has: false, hits: new Map(), lastCut: -99, trail: [] });
  _axis.copy(opts.axis || _negZ).applyQuaternion(h.quat).normalize();
  _a.copy(h.pos).addScaledVector(_axis, tipOffset);           // base now
  _b.copy(h.pos).addScaledVector(_axis, tipOffset + len);     // tip now
  if (!st.has) { st.base.copy(_a); st.tip.copy(_b); st.has = true; return 0; }
  const dt = Math.max(g.time.dt, 1e-4);
  const tipSpeed = _c.subVectors(_b, st.tip).length() / dt;
  let hits = 0;
  const now = g.time.now;
  if (tipSpeed >= (opts.minSpeed ?? o.minSpeed)) {
    const swing = _d.subVectors(_b, st.tip).normalize();
    const dmgScale = clamp(tipSpeed / (opts.minSpeed ?? o.minSpeed) * 0.75, 0.75, 1.7);
    const owner = ctx.owner;
    // combatants: test the swept tip path and the current blade line
    const list = combatantsCopy(g, _combat);
    for (let i = 0; i < list.length; i++) {
      const c = list[i];
      if (c === owner || !c.alive || (owner && !g.isHostile(owner, c))) continue;
      const last = st.hits.get(c);
      if (last !== undefined && now - last < (opts.perTarget ?? o.perTarget)) continue;
      const r = opts.radius ?? o.radius;
      if (sweepCombatant(c, st.tip, _b, r) < 0 && sweepCombatant(c, _a, _b, r) < 0) continue;
      st.hits.set(c, now);
      const gr = g.gore && !g.gore.__null && typeof g.gore.strike === 'function' ? g.gore : null;     // gore G6
      const gPart = gr ? gr.contact(c, _a, _b, _t) : (aimPointOf(c, _t), -1);
      const dealt = hurt(ctx, c, (opts.damage ?? o.damage) * dmgScale, opts.dmgType ?? o.dmgType, _t, swing);
      if (gr && dealt > 0 && !opts.cut) gr.strike(c, goreBladeOpts(ctx, opts, o, swing, tipSpeed, dealt, gPart));
      const imp = opts.impulse ?? o.impulse;
      if (imp && (ctx.authority !== false || c === g.player)) { _e.copy(swing).multiplyScalar(imp * (c.mass || 80) * 0.5); _e.y += imp * 10; c.applyImpulse?.(_e); }
      if (opts.cut && c.onCut && (ctx.authority !== false)) { _n.crossVectors(_axis, swing).normalize(); _plane.setFromNormalAndCoplanarPoint(_n, _t); _cutHit.center.copy(_t); _cutHit.radius = Math.max(0.3, (opts.length ?? o.length ?? 0.9) * 0.5); emitMagicBlade(ctx, 'body', null, c, tipSpeed, swing, _axis, _t, _n); c.onCut(_plane, owner, _cutHit); }
      h.haptic?.(0.8, 50);
      if (!gr || !(dealt > 0)) g.particles?.burst?.('bloodless', _t, 0.7, swing);
      g.audio?.play?.(opts.hitSound || 'melee_hit', _t, { volume: 0.8 });
      hits++;
      if (ctx.local && !ctx.inExecute) ctx.spells?.broadcastKit(ctx, 'melee', _t, swing, { damage: (opts.damage ?? o.damage) * dmgScale, dmgType: opts.dmgType ?? o.dmgType, cut: !!opts.cut });
    }
    // pieces along the tip path
    _c.subVectors(_b, st.tip);
    const plen = _c.length();
    if (plen > 1e-3) {
      _c.divideScalar(plen);
      const hit = raycast(g, st.tip, _c, plen + 0.05, Q.pieces, ctx.owner) || raycast(g, _a, _axis, len, Q.pieces, ctx.owner);
      if (hit && hit.owner && (hit.owner.kind === 'piece' || (opts.cut && hit.owner.kind === 'flesh'))) {   // flesh: corpses (gore G7)
        const piece = hit.owner;
        _t.copy(hit.point);
        if (opts.cut && now - st.lastCut > (piece.cutLock ?? opts.cutRate ?? o.cutRate)) {   // piece.cutLock / cutRadius: practice targets (sbtame)
          st.lastCut = now;
          _n.crossVectors(_axis, swing).normalize();
          _plane.setFromNormalAndCoplanarPoint(_n, _t);
          emitMagicBlade(ctx, 'piece', piece, null, tipSpeed, swing, _axis, _t, _n);
          cutWorld(g, _plane, _t, piece.cutRadius ?? Math.max(0.6, len * 0.8), { owner: ctx.owner, trenchDepth: 0, pushApart: 1 });
          g.audio?.play?.('slash', _t, { volume: 0.7 });
          h.haptic?.(0.6, 40);
          hits++;
        } else if (!st.lastPiece || st.lastPiece !== piece || now - st.lastPieceT > 0.3) {
          st.lastPiece = piece; st.lastPieceT = now;
          const imp = (opts.impulse ?? o.impulse) * 10 * dmgScale;
          g.pieces?.applyImpulseSphere?.(_t, 0.35, imp, { dir: swing, coneCos: -1, owner: ctx.owner, damage: (opts.damage ?? o.damage) * 0.5, breakStatic: true });
          g.particles?.burst?.('stoneChips', _t, 0.4, swing);
          h.haptic?.(0.5, 30);
          hits++;
        }
      }
    }
    // swing trail
    if (opts.trail !== false && ctx.spells?.fx) {
      const fx = ctx.spells.fx.ribbons;
      // parse the css colour only when it changes (Color.set(string) runs a regex + allocates)
      const key = opts.color ?? ctx.def?.color ?? '#ffffff';
      if (!st.col) st.col = new THREE.Color();
      if (st.colKey !== key) { st.col.set(key); st.colKey = key; }
      const col = st.col;
      fx.start();
      fx.point(st.tip.x, st.tip.y, st.tip.z, 0.02, col.r, col.g, col.b, 0.15, 0);
      fx.point(_b.x, _b.y, _b.z, 0.05, col.r, col.g, col.b, clamp01(tipSpeed / 12), 0.4);
      fx.end();
    }
  }
  st.base.copy(_a); st.tip.copy(_b);
  return hits;
}
const _negZ = new THREE.Vector3(0, 0, -1);

/** Replay of a remote melee hit: slash visuals and damage to the local player if it stands there. */
export function meleeReplay(ctx, point, dir, opts) {
  const g = ctx.game, p = g.player;
  // gore G6: the struck body's own hit feedback (blood / chips) at the real contact point, if a body is there
  const gr = g.gore && !g.gore.__null && typeof g.gore.hitFx === 'function' ? g.gore : null;
  let tg = null;
  if (gr && point) {
    const list = combatantsCopy(g, _combat);
    let best = 0.7;
    for (let i = 0; i < list.length; i++) { const c = list[i]; if (c === ctx.owner || !c.alive) continue; aimPointOf(c, _e); const d = _e.distanceTo(point); if (d < best) { best = d; tg = c; } }
  }
  if (tg && tg !== p) gr.hitFx(tg, point, dir, 0.8); else g.particles?.burst?.('bloodless', point, 0.7, dir);
  if (p && p.alive && p !== ctx.owner) {
    aimPointOf(p, _t);
    if (_t.distanceTo(point) < 1.1) hurt(ctx, p, opts?.damage ?? 20, opts?.dmgType ?? 'cut', point, dir);
  }
}

/** Generic replay used by spells.remoteCast for kit-broadcast payloads. */
export function replay(ctx, payload) {
  const ex = payload.extra || {}, opts = ex.opts || {};
  const o = payload.origin, d = payload.dir;
  switch (ex.kit) {
    case 'shoot': opts.origin = o; opts.dir = d; return shootProjectile(ctx, opts);
    case 'beam': opts.origin = o; opts.dir = d; return beam(ctx, opts);
    case 'cone': opts.origin = o; opts.dir = d; return cone(ctx, opts);
    case 'area': return area(ctx, o, opts);
    case 'melee': return meleeReplay(ctx, o, d, opts);
    default: return null;
  }
}

export { distPointSegment };
