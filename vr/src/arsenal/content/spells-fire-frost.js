// Fire + frost spells (arsenal content; see docs/ARSENAL-IMPL.md):
//   creeping_blaze   走火     ground fuse that runs over the terrain igniting a line of grass
//   blast_leap       爆翔     palm blast rocket-jump with a landing cushion and one mid-air recast
//   fire_peony       火牡丹   lobbed firework shell that airbursts into 8 burning bomblets
//   magma_pour       熔岩の雫 channel: pour lava drops that feed burning pools / cool into stepping stones on water
//   rime_stride      霜渡り   channel: glide fast while freezing water and ground under your feet
//   avalanche_ball   雪崩玉   bowled snowball that rolls over the terrain, grows, and bursts at walls
//   glacial_cage     氷牢     box a target in five ice slabs (or conjure a throwable ice block)
//   icicle_fall      垂氷落し hang 3-6 icicles high above a spot, chop down to drop real ice spikes
//   white_zero_hour  白滅の刻 ultimate: freezing ring wave over 26 m, then snap to shatter everything frozen
// Spells: no held models (the default crystal shows the glyph); feedback = glows, particles, sounds, haptics.
import * as THREE from 'three';
import {
  kit, colorOf, desktop, tracked, isLocalPlayer, motion, arsenalOf, aimSurface, groundAt, forEachCombatant, hurt, shove,
  burst, glow, hapticPulse, startCooldown, throwVelocity, terrainEdit, pieceAlive, overlapsPlayer, channel, fxCtx,
  clamp, clamp01,
} from '../lib/index.js';

const _p = new THREE.Vector3(), _d = new THREE.Vector3(), _v = new THREE.Vector3(), _o = new THREE.Vector3();
const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _n = new THREE.Vector3(), _ap = new THREE.Vector3();
const _q = new THREE.Quaternion();
const UP = new THREE.Vector3(0, 1, 0), DOWN = new THREE.Vector3(0, -1, 0);
const TAU = Math.PI * 2;
const _cl = [];

// ------------------------------------------------------------------------------------------ local helpers
/** Status with the authority rule (remote replays only touch the local player). */
function setStatus(ctx, c, key, v) {
  if (!c || !c.status || (ctx.authority === false && c !== ctx.game.player)) return;
  c.status[key] = Math.max(c.status[key] || 0, v);
  if (key === 'burn') c.status.burnSource = ctx.owner;
  if (key === 'frozen') c.status.burn = 0;
}
/** Hostiles whose FEET are within r (horizontal) of a ground point: cb(c, aimPoint). No allocation. */
function forEachOnGround(ctx, pos, r, cb) {
  const g = ctx.game, owner = ctx.owner, list = kit.combatantsCopy(g, _cl);
  let n = 0;
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (!c.alive || c === owner || (owner && !g.isHostile(owner, c)) || !c.position) continue;
    const dx = c.position.x - pos.x, dz = c.position.z - pos.z, rr = r + (c.radius || 0.4);
    if (dx * dx + dz * dz > rr * rr) continue;
    const dy = c.position.y - pos.y;
    if (dy < -1.6 - r || dy > 1.2) continue;
    kit.aimPointOf(c, _ap); n++;
    cb(c, _ap);
  }
  return n;
}
/** Horizontal aim direction (desktop: view, VR: hand). */
function flatAim(ctx, out) {
  const g = ctx.game;
  const ad = desktop(ctx) && g.rig ? g.rig.headForward : (ctx.hand ? ctx.hand.aimDir : DOWN);
  out.set(ad.x, 0, ad.z);
  if (out.lengthSq() < 1e-4) out.set(0, 0, -1);
  return out.normalize();
}
function consumeUlt(o) {
  if (!o) return;
  if (typeof o.addUlt === 'function') o.addUlt(-1); else if (o.ult !== undefined) o.ult = 0;
}
/**
 * Render this def's procedural sounds at equip time (outside the frame loop). Audio renders every sound in the
 * background after boot; this only matters right after loading (and in headless tests), where the first play()
 * of a loop would otherwise render it synchronously mid-frame. Queued via the public Audio.prewarm (non-blocking).
 */
const WORLD_SND = ['explosion_small', 'explosion_big', 'stone_break', 'wood_break', 'glass_break', 'stone_hit', 'wood_hit'];
function warmSounds(ctx, names) {
  try { ctx.game.audio?.prewarm?.([...names, ...WORLD_SND]); } catch (e) { /* audio optional */ }
}
const P_OPTS = (o) => ({ dir: new THREE.Vector3(0, 1, 0), spread: 0.5, speed: [0.5, 2], size: [0.1, 0.2], life: [0.3, 0.6], ...o });

// ===================================================================================== creeping_blaze
// Deviations: the head follows terrain.heightAt (it passes under/through buildings rather than climbing them);
// ignition per metre via worldFX.heat(p, 1.4, 1) (ignite + melt + statuses in one call); the scorch paint is
// throttled by terrainEdit (4 Hz) - the burning grass scorches the rest. VR sweep: a fast low sweep bends the
// fuse toward the sweep direction. Sounds 'fireball_cast' + 'fire_loop' (fire_whoosh / crackle n/a).
const BLAZE = { reach: 6, speed: 14, length: 22, radius: 1.4, dmg: 16, burn: 3, endR: 2.2, endDmg: 14 };
const BLAZE_EX = { b: 1 };
const BLAZE_COL = new THREE.Color('#ff7a2a');
const BLAZE_FIRE = P_OPTS({ spread: 0.45, speed: [0.6, 2.2], size: [0.25, 0.55], life: [0.3, 0.6], gravity: -0.3 });
const BLAZE_EMBER = P_OPTS({ spread: 0.8, speed: [0.5, 2.5], size: [0.02, 0.04], life: [0.3, 0.7] });
const BLAZE_BOOM = { radius: BLAZE.endR, damage: BLAZE.endDmg, force: 3, fire: 1, crater: 0, vfx: 'fire' };

function blazeFire(ctx) {
  const g = ctx.game, o = ctx.owner;
  flatAim(ctx, _d);
  if (tracked(ctx) && ctx.hand && ctx.hand.speed > 1.5) {          // the match-strike sweep steers the fuse
    _v.set(ctx.hand.vel.x, 0, ctx.hand.vel.z);
    if (_v.lengthSq() > 1 && _v.dot(_d) > 0) _d.lerp(_v.normalize(), 0.5).normalize();
  }
  const feet = o.position;
  const s = aimSurface(ctx, 30, kit.Q.ground);
  let dist = 1.5;
  if (s) { _v.subVectors(s.point, feet); _v.y = 0; dist = clamp(_v.length(), 0.8, BLAZE.reach); }
  _p.copy(feet).addScaledVector(_d, dist);
  if (g.terrain && !g.terrain.inside(_p.x, _p.z)) { ctx.fizzle('target'); return; }
  _p.y = groundAt(g, _p, 1.5, 6);
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  ctx.haptic(0.6, 50);
  ctx.cast(_p, _d, 1, BLAZE_EX);
}
function blazeUpdate(e, dt) {
  const d = e.data, fc = e.ctx, g = fc.game, t = g.terrain;
  if (!t) return false;
  const step = BLAZE.speed * dt;
  d.dist += step;
  e.pos.addScaledVector(d.dir, step);
  if (!t.inside(e.pos.x, e.pos.z)) return false;
  e.pos.y = t.heightAt(e.pos.x, e.pos.z);
  const i = t.indexAt(e.pos.x, e.pos.z);
  if (t.isWater(e.pos.x, e.pos.z) || (i >= 0 && t.frozen[i] > 0.5)) {     // doused
    d.doused = true;
    burst(g, 'smokePlume', e.pos, 0.5, null, null, '#d8e4ea');
    g.audio?.play?.('fizzle', e.pos, { volume: 0.7, pitch: 0.6 });
    return false;
  }
  while (d.dist >= d.next) { d.next += 1; blazeNode(e); }
  // head visuals (every frame, pooled)
  const P = g.particles;
  _p.copy(e.pos); _p.y += 0.15;
  P?.emit?.('fire', _p, 1, BLAZE_FIRE);
  if (Math.random() < dt * 25) P?.emit?.('ember', _p, 1, BLAZE_EMBER);
  glow(fc, _p, 0.5, BLAZE_COL, 0.9, 0.5);
  d.trail?.push?.(_p);
  d.loop?.setPosition?.(_p);
  if (d.dist >= BLAZE.length) {
    kit.explode(fc, _p, BLAZE_BOOM);
    burst(g, 'emberShower', _p, 1.2);
    g.fire?.ignite?.(_p, 2.2, 1, fc.owner);
    return false;
  }
  return true;
}
function blazeNode(e) {
  const fc = e.ctx, g = fc.game, t = g.terrain;
  g.worldFX?.heat?.(e.pos, 1.4, 1, fc.owner);
  if (t && terrainEdit(fc, 4)) t.paint(e.pos.x, e.pos.z, 1.3, 'scorch', 0.8, 'max');
  forEachOnGround(fc, e.pos, BLAZE.radius, e.data.cb);
}
function blazeEnd(e) {
  const d = e.data;
  d.trail?.end?.(); d.trail = null;
  d.loop?.stop?.(0.25); d.loop = null;
}

const creepingBlaze = {
  id: 'creeping_blaze',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['fireball_cast', 'fire_loop', 'fizzle']); },
  press(ctx) { ctx.state.armed = true; ctx.state.charge = 0.2; },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.armed) return;
    st.charge = Math.min(1, 0.2 + ctx.t * 2);
    ctx.origin(_p, 0.08);
    glow(ctx, _p, 0.045 + 0.015 * Math.sin(ctx.t * 20), BLAZE_COL, 0.95, 0.7);      // fingertip ember
    if (Math.random() < dt * 12) ctx.game.particles?.emit?.('ember', _p, 1, BLAZE_EMBER);
  },
  release(ctx) {
    const st = ctx.state; if (!st.armed) return;
    st.armed = false; st.charge = 0;
    if (ctx.cancelled) return;
    blazeFire(ctx);
  },
  cancel(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    g.audio?.play?.('fireball_cast', pl.origin, { volume: 0.8, pitch: 0.65 });
    burst(g, 'fireHit', pl.origin, 0.6);
    const data = {
      dir: pl.dir.clone(), dist: 0, next: 0, hit: new Set(), cb: null, doused: false,
      trail: g.vfx?.trail?.({ color: 0xffa040, width: 0.35, life: 0.9, core: 0.5 }) || null,
      loop: g.audio?.play?.('fire_loop', pl.origin, { loop: true, volume: 0.55, pitch: 1.4 }) || null,
    };
    const e = ars.entities.spawn(ctx, { key: 'creeping_blaze', cap: 3, life: BLAZE.length / BLAZE.speed + 0.5, pos: pl.origin, data, update: blazeUpdate, end: blazeEnd });
    const fc = e.ctx;
    data.cb = (c, p) => {
      if (data.hit.has(c)) return;
      data.hit.add(c);
      hurt(fc, c, BLAZE.dmg, 'fire', p, data.dir);
      setStatus(fc, c, 'burn', BLAZE.burn);
      burst(g, 'fireHit', p, 0.5);
    };
  },
};

// ===================================================================================== blast_leap
// Deviations: launch = velocity change through the Player motion API (setVelocity, 13 m/s along -aim, at
// least 35 % upward, horizontal part capped at 10 m/s for comfort) instead of applyImpulse; AI owners get an
// applyImpulse. Blast force 7 m/s (spec 700 / 100). The mid-air recast: the 2.5 s cooldown starts when you
// land (or after 4 s) instead of at the first cast, so one recast is possible while airborne. Cushion: if you
// fall faster than 7 m/s within 1.5 m of the ground, 70 % of the fall speed is cancelled by a fire ring
// (r 2.5, 10 dmg). Sounds 'explosion_small' + 'whoosh' (boom_short / rising whoosh n/a).
const LEAP = { speed: 13, maxH: 10, minUp: 0.35, flight: 4, cushionV: 7, cushionH: 1.5 };
const LEAP_EX = { blast: 1 }, CUSHION_EX = { cushion: 1 };
const LEAP_BLAST = { radius: 3, damage: 20, force: 7, fire: 1, crater: 0.3, vfx: 'fire' };
const LEAP_CUSHION = { radius: 2.5, damage: 10, force: 4, fire: 1, crater: 0, vfx: 'fire' };
const LEAP_JET = P_OPTS({ spread: 0.25, speed: [4, 8], size: [0.15, 0.35], life: [0.2, 0.4], drag: 2 });
const LEAP_FEET = P_OPTS({ dir: new THREE.Vector3(0, -1, 0), spread: 0.5, speed: [1, 3], size: [0.03, 0.06], life: [0.3, 0.6] });
const LEAP_FEETF = P_OPTS({ dir: new THREE.Vector3(0, -1, 0), spread: 0.4, speed: [1, 2.5], size: [0.12, 0.25], life: [0.15, 0.3] });

function leapEnd(ctx) {
  const st = ctx.state;
  if (!(st.flight > 0)) return;
  st.flight = 0;
  if (!st.recastUsed) startCooldown(ctx, ctx.def.cooldown ?? 2.5);
}

const blastLeap = {
  id: 'blast_leap',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['whoosh', 'fireball_cast']); },
  unequip(ctx) { leapEnd(ctx); },
  press(ctx) {
    const g = ctx.game, st = ctx.state, o = ctx.owner;
    const recast = st.flight > 0;
    if (recast && st.recastUsed) { ctx.fizzle('cooldown'); return; }
    ctx.aim(_d, 0);
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    ctx.origin(_p, 0.8);
    ctx.cast(_p, _d, 1, LEAP_EX);
    // launch the opposite way (own body only: every peer moves its own player)
    _a.copy(_d).negate();
    if (_a.y < LEAP.minUp) _a.y = LEAP.minUp;
    _a.normalize();
    if (isLocalPlayer(ctx)) {
      const pl = g.player;
      let hx = _a.x * LEAP.speed, hz = _a.z * LEAP.speed;
      const hl = Math.hypot(hx, hz);
      if (hl > LEAP.maxH) { hx *= LEAP.maxH / hl; hz *= LEAP.maxH / hl; }
      pl.setVelocity(hx, _a.y * LEAP.speed, hz);
    } else if (ctx.authority !== false && o?.applyImpulse) o.applyImpulse(_v.copy(_a).multiplyScalar(LEAP.speed * (o.mass || 80)));
    st.flight = LEAP.flight; st.flightT = 0; st.cushioned = false;
    if (recast) st.recastUsed = true; else { st.recastUsed = false; startCooldown(ctx, 0); }
    ctx.haptic(1, 90);
  },
  update(ctx, dt) {
    const st = ctx.state;
    if (!(st.flight > 0)) return;
    st.flight -= dt; st.flightT += dt;
    const g = ctx.game, o = ctx.owner, P = g.particles;
    if (o?.position && P) {
      if (Math.random() < dt * 40) P.emit('ember', o.position, 1, LEAP_FEET);
      if (st.flightT < 1.2 && Math.random() < dt * 30) P.emit('fire', o.position, 1, LEAP_FEETF);
    }
    if (isLocalPlayer(ctx)) {
      const pl = g.player;
      if (st.flightT > 0.3 && pl.grounded) { leapEnd(ctx); return; }
      if (!st.cushioned && pl.vy < -LEAP.cushionV) {
        const gy = groundAt(g, pl.position, 0.2, LEAP.cushionH + 0.5);
        if (pl.position.y - gy < LEAP.cushionH) {
          st.cushioned = true;
          pl.setVelocity(null, pl.vy * 0.3, null);
          const m = motion(ctx); if (m) m.noFallDamage = true;
          ctx.cast(_p.copy(pl.position), UP, 1, CUSHION_EX);
          ctx.haptic(0.8, 70);
        }
      }
    }
    if (st.flight <= 0) leapEnd(ctx);
  },
  execute(ctx, pl) {
    const g = ctx.game, ex = pl.extra || {};
    if (ex.blast) {
      kit.explode(ctx, pl.origin, LEAP_BLAST);
      burst(g, 'explosion', pl.origin, 0.7);
      LEAP_JET.dir.copy(pl.dir);
      g.particles?.emit?.('fire', pl.origin, 8, LEAP_JET);
      _p.copy(pl.origin); _p.y = groundAt(g, _p, 1, 3) + 0.1;
      g.vfx?.ring?.(_p, null, { color: 0xffa040, radius: 3, life: 0.45, width: 0.5 });
      g.audio?.play?.('explosion_small', pl.origin, { volume: 0.9, pitch: 1.1 });
      g.audio?.play?.('whoosh', pl.origin, { volume: 0.8, pitch: 1.4 });
    } else if (ex.cushion) {
      kit.explode(ctx, pl.origin, LEAP_CUSHION);
      _p.copy(pl.origin); _p.y += 0.1;
      g.vfx?.ring?.(_p, null, { color: 0xff7a2a, radius: 2.5, life: 0.4, width: 0.4 });
      burst(g, 'fireHit', _p, 0.8);
      g.audio?.play?.('fireball_cast', _p, { volume: 0.8, pitch: 0.6 });
    }
  },
};

// ===================================================================================== fire_peony
// Deviations: the shell bursts when its flight time reaches the computed apex (clamped 0.35-1.1 s), so the
// airburst is deterministic on every peer; bomblets fly on a fixed 8-way pattern (18-38 degrees off vertical,
// 9-14 m/s, plus 35 % of the shell's drift); bomblet blasts use vfx 'none' + a small fireHit burst to keep 8
// simultaneous blasts cheap; force 6 / 1.5 m/s. Sounds 'fireball_fly' + 'explosion_small' (firework_whistle /
// pop_crackle n/a).
const PEONY = { min: 16, max: 26, n: 8 };
const PEONY_EX = { s: 1 };
const PEONY_SHELL = { radius: 2.5, damage: 24, force: 6, fire: 1, crater: 0.15, vfx: 'fire' };
const PEONY_BOMB = { radius: 1.7, damage: 11, force: 1.5, fire: 1, crater: 0, vfx: 'none' };
const PEONY_COL = new THREE.Color('#ff9a3c');
let _peonyPop = -1;
const PEONY_BOMBLET = {
  style: 'orb', radius: 0.12, size: 0.12, color: '#ffb050', haloColor: '#ff6a20', emissive: 1, gravity: 1.4, life: 3,
  trail: { color: '#ffa040', width: 0.04, core: 0.6 }, particles: { type: 'ember', rate: 20, size: [0.02, 0.04], color: '#ffb060' },
  data: null, onHit: peonyBombHit,
};
function peonyShellHit(p, hit) {
  const g = p.data; if (!g) return undefined;
  if (hit.kind === 'expire') { peonyAirburst(g, p); return undefined; }
  _a.copy(hit.point);
  kit.explodeAs(g, p.owner, p.authority, _a, PEONY_SHELL);
  g.fire?.ignite?.(_a, 2.5, 1, p.owner);
  burst(g, 'emberShower', _a, 1);
  return undefined;
}
function peonyAirburst(g, p) {
  const pos = _a.copy(p.pos), P = g.projectiles;
  g.vfx?.flash?.(pos, 0xffb050, 3, 0.25);
  g.vfx?.ring?.(pos, null, { color: 0xffa040, radius: 4.5, life: 0.55, width: 0.35 });
  burst(g, 'emberShower', pos, 1.6);
  burst(g, 'sparkleTrail', pos, 1.2, null, PEONY_COL);
  g.vfx?.light?.(pos, 0xffa040, 30, 0.35);
  g.audio?.play?.('explosion_small', pos, { volume: 1, pitch: 1.6 });
  g.audio?.play?.('fireball_cast', pos, { volume: 0.6, pitch: 1.9 });
  if (!P?.spawn) return;
  PEONY_BOMBLET.data = g;
  for (let i = 0; i < PEONY.n; i++) {
    const az = i / PEONY.n * TAU + 0.2, pol = (i % 2 ? 38 : 18) * Math.PI / 180;
    const sp = 9 + ((i * 5) % 8) / 7 * 5;
    _v.set(Math.sin(pol) * Math.cos(az) * sp, -Math.cos(pol) * sp, Math.sin(pol) * Math.sin(az) * sp);
    _v.x += p.vel.x * 0.35; _v.z += p.vel.z * 0.35;
    const q = P.spawn('custom', pos, _v, p.owner, PEONY_BOMBLET);
    if (q) { q.authority = p.authority; q.data = g; }
  }
  PEONY_BOMBLET.data = null;
}
function peonyBombHit(p, hit) {
  const g = p.data; if (!g || hit.kind === 'expire') return undefined;
  _b.copy(hit.point);
  kit.explodeAs(g, p.owner, p.authority, _b, PEONY_BOMB);
  g.fire?.ignite?.(_b, 1.6, 1, p.owner);
  burst(g, 'fireHit', _b, 0.6);
  const now = g.time?.now ?? 0;
  if (now - _peonyPop > 0.08 || now < _peonyPop) { _peonyPop = now; g.audio?.play?.('explosion_small', _b, { volume: 0.45, pitch: 1.5 + Math.random() * 0.3 }); }
  return undefined;
}

const firePeony = {
  id: 'fire_peony',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['fireball_fly', 'fireball_cast', 'whoosh']); },
  press(ctx) { ctx.state.armed = true; ctx.state.charge = 0.2; },
  hold(ctx) {
    const st = ctx.state; if (!st.armed) return;
    st.charge = Math.min(1, 0.2 + ctx.t * 1.6);
    ctx.origin(_p, 0.1);
    glow(ctx, _p, 0.06 + 0.02 * Math.sin(ctx.t * 14), PEONY_COL, 0.9, 0.6);
  },
  release(ctx) {
    const st = ctx.state; if (!st.armed) return;
    st.armed = false; st.charge = 0;
    if (ctx.cancelled) return;
    const sp = Math.max(PEONY.min, throwVelocity(ctx, _d, PEONY.min, 1.6, PEONY.max));
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    ctx.origin(_p, 0.15);
    ctx.haptic(0.7, 60);
    ctx.cast(_p, _d, sp, PEONY_EX);
  },
  cancel(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, P = g.projectiles; if (!P?.spawn) return;
    _v.copy(pl.dir).multiplyScalar(clamp(pl.power || PEONY.min, PEONY.min, PEONY.max));
    const life = clamp(_v.y / 9.81, 0.35, 1.1);
    const p = P.spawn('custom', pl.origin, _v, ctx.owner, {
      style: 'orb', radius: 0.13, size: 0.15, color: '#ffb050', haloColor: '#ff6a20', emissive: 1, gravity: 1, life,
      trail: { color: '#ffc070', width: 0.07, core: 0.6 }, particles: { type: 'spark', rate: 45, size: [0.03, 0.06], color: '#ffd080' },
      spin: 9, sound: 'fireball_fly', data: g, onHit: peonyShellHit,
    });
    if (p) { p.authority = ctx.authority !== false; p.data = g; }
    g.audio?.play?.('whoosh', pl.origin, { volume: 0.6, pitch: 1.8 });
  },
};

// ===================================================================================== magma_pour
// Deviations: the pour point is the aimed ground (<= 6 m; aiming above the horizon flings to 6 m) - the drop
// speed (0.4-8 m/s) is solved from it, which reads naturally on desktop and VR; drops are 'rock' projectiles
// spawned in execute on every peer; a landing drop grows the nearest own pool (r 0.8 -> 2.6, cap 5, 8 s,
// refreshed while fed). Pool tick 0.4 s: 7 fire dmg + burn to hostiles standing in it, worldFX.heat (ignites
// the rim, melts ice, dries ground) and up to 3 shallow crater digs per pool (terrainEdit-throttled).
// Water: drops become static stone slabs at the surface (max 12 per caster, oldest removed). Sounds
// 'fire_loop' (low pitch gurgle) and 'fizzle' (steam hiss).
const MAGMA = { interval: 0.15, reach: 6, grav: 1.6, poolMax: 2.6, pool0: 0.8, dmg: 7, slabs: 12 };
const MAGMA_EX = { m: 1 };
const MAGMA_COL = new THREE.Color('#ff5a1a');
const MAGMA_FIRE = P_OPTS({ spread: 0.3, speed: [0.3, 1.2], size: [0.18, 0.4], life: [0.3, 0.6], gravity: -0.2 });
const MAGMA_SMOKE = P_OPTS({ spread: 0.3, speed: [0.4, 1], size: [0.4, 0.8], life: [1, 1.6], gravity: -0.1 });
const MAGMA_DRIP = P_OPTS({ dir: new THREE.Vector3(0, -1, 0), spread: 0.2, speed: [0.3, 1], size: [0.03, 0.05], life: [0.3, 0.5] });
const SLAB_SIZE = new THREE.Vector3(1.2, 0.5, 1.2);
const _slabs = [];   // { piece, owner }

function magmaTick(ctx) {
  const g = ctx.game;
  ctx.origin(_o, 0.1);
  flatAim(ctx, _d);
  let d = MAGMA.reach, ty;
  const s = aimSurface(ctx, 9, kit.Q.ground);
  if (s) {
    _v.subVectors(s.point, _o); _v.y = 0;
    const l = _v.length();
    if (l <= MAGMA.reach) { d = l; ty = s.point.y; if (l > 0.05) _d.copy(_v).divideScalar(l); }
  }
  if (ty === undefined) { _p.copy(_o).addScaledVector(_d, d); ty = groundAt(g, _p, 2, 10); }
  const h = Math.max(0, _o.y - ty), vy0 = 1, G = 9.81 * MAGMA.grav;
  const tf = (vy0 + Math.sqrt(vy0 * vy0 + 2 * G * h)) / G;
  const vh = clamp(d / tf, 0.4, 8);
  _v.copy(_d).multiplyScalar(vh); _v.y = vy0;
  const sp = _v.length();
  ctx.cast(_o, _v.divideScalar(sp), sp, MAGMA_EX);
  hapticPulse(ctx, 'pour', 0.15, 0.2, 15);
}
function magmaHit(p, hit) {
  const fc = p.data; if (!fc || hit.kind === 'expire') return undefined;
  const g = fc.game;
  if (hit.kind === 'water') { magmaSlab(fc, hit.point); return undefined; }
  if (hit.kind === 'combatant' && hit.target) {
    kit.hurtAs(g, p.owner, p.authority, hit.target, 4, 'fire', hit.point, p.vel);
    setStatus(fc, hit.target, 'burn', 2);
  }
  _a.copy(hit.point);
  if (hit.kind === 'combatant') _a.y = groundAt(g, _a, 0.5, 3);
  burst(g, 'fireHit', _a, 0.3);
  magmaFeed(fc, _a);
  return undefined;
}
function magmaFeed(fc, point) {
  const ars = arsenalOf(fc.game); if (!ars) return;
  const list = ars.entities.list;
  let best = null, bd = 1e9;
  for (let i = 0; i < list.length; i++) {
    const e = list[i];
    if (e.key !== 'magma_pour' || e.owner !== fc.owner || !e.alive) continue;
    const dx = e.pos.x - point.x, dz = e.pos.z - point.z, dd = dx * dx + dz * dz, rr = e.data.r + 0.6;
    if (dd < rr * rr && dd < bd) { bd = dd; best = e; }
  }
  if (best) {
    best.data.r = Math.min(MAGMA.poolMax, best.data.r + 0.08);
    best.age = Math.min(best.age, 1.5);
    return;
  }
  const data = { r: MAGMA.pool0, acc: 0, craters: 0, cb: null };
  const e = ars.entities.spawn(fc, { key: 'magma_pour', cap: 5, life: 8, pos: point, data, update: poolUpdate });
  const ec = e.ctx;
  data.cb = (c, p) => { hurt(ec, c, MAGMA.dmg, 'fire', p, null); setStatus(ec, c, 'burn', 2); };
  fc.game.audio?.play?.('fire_loop', point, { volume: 0.35, pitch: 0.5 });
}
function poolUpdate(e, dt) {
  const d = e.data, fc = e.ctx, g = fc.game;
  const fade = Math.min(1, (e.life - e.age) / 1.5, e.age / 0.2);
  _p.copy(e.pos); _p.y += 0.06;
  glow(fc, _p, d.r * 1.15, MAGMA_COL, 0.55 * fade, 0.35);
  const P = g.particles;
  if (P && Math.random() < dt * (4 + 5 * d.r) * fade) {
    const a = Math.random() * TAU, r = Math.sqrt(Math.random()) * d.r * 0.9;
    _a.set(e.pos.x + Math.cos(a) * r, e.pos.y + 0.1, e.pos.z + Math.sin(a) * r);
    P.emit('fire', _a, 1, MAGMA_FIRE);
    if (Math.random() < 0.15) P.emit('smoke', _a, 1, MAGMA_SMOKE);
  }
  d.acc += dt;
  if (d.acc >= 0.4) {
    d.acc -= 0.4;
    forEachOnGround(fc, e.pos, d.r, d.cb);
    g.worldFX?.heat?.(e.pos, d.r + 0.2, 0.5, fc.owner);
    const t = g.terrain;
    if (t && d.craters < 3 && d.r > 1 && terrainEdit(fc, 2)) { d.craters++; t.crater(e.pos.x, e.pos.z, d.r, 0.04, { scorch: 1, rim: 0.1 }); }
  }
  return true;
}
function magmaSlab(fc, point) {
  const g = fc.game, P = g.pieces, t = g.terrain; if (!P?.spawnBox || !t) return;
  const wl = t.waterLevel ?? point.y;
  _a.set(point.x, wl + 0.1, point.z);
  burst(g, 'smokePlume', _a, 0.6, null, null, '#e8f0f4');
  g.audio?.play?.('fizzle', _a, { volume: 0.8, pitch: 0.55 });
  let mine = 0, oldest = -1;
  for (let i = _slabs.length - 1; i >= 0; i--) {
    const s = _slabs[i];
    if (!pieceAlive(s.piece)) { _slabs.splice(i, 1); continue; }
    if (s.piece.position.distanceToSquared(_a) < 1.1) return;          // already a stone here
  }
  for (let i = 0; i < _slabs.length; i++) if (_slabs[i].owner === fc.owner) { mine++; if (oldest < 0) oldest = i; }
  if (mine >= MAGMA.slabs && oldest >= 0) { P.remove(_slabs[oldest].piece); _slabs.splice(oldest, 1); }
  _a.y = wl - 0.15;
  if (overlapsPlayer(g, _a, SLAB_SIZE, 0.02)) return;
  const piece = P.spawnBox({ pos: _a.clone(), size: SLAB_SIZE.clone(), material: 'stone', static: true, color: '#3a2a24' });
  if (!piece) return;
  _slabs.push({ piece, owner: fc.owner });
  g.audio?.play?.('stone_hit', _a, { volume: 0.6, pitch: 0.7 });
}

const magmaPour = {
  id: 'magma_pour',
  costMode: 'channel',
  equip(ctx) { warmSounds(ctx, ['fire_loop', 'fireball_cast', 'fizzle', 'splash']); },
  ...channel({
    interval: MAGMA.interval, sound: 'fire_loop', volume: 0.5, pitch: () => 0.55,
    onStart(ctx) { ctx.sound('fireball_cast', null, { volume: 0.4, pitch: 0.5 }); },
    onTick: magmaTick,
    onFrame(ctx, dt) {
      ctx.origin(_p, 0.08);
      glow(ctx, _p, 0.08, MAGMA_COL, 0.9, 0.6);
      if (Math.random() < dt * 10) ctx.game.particles?.emit?.('ember', _p, 1, MAGMA_DRIP);
    },
  }),
  execute(ctx, pl) {
    const g = ctx.game, P = g.projectiles; if (!P?.spawn) return;
    _v.copy(pl.dir).multiplyScalar(clamp(pl.power || 2, 0.3, 9));
    const p = P.spawn('custom', pl.origin, _v, ctx.owner, {
      style: 'rock', radius: 0.09, size: 0.11, color: '#ff5a1a', haloColor: '#ff8a2e', emissive: 0.9, gravity: MAGMA.grav, life: 3,
      particles: { type: 'ember', rate: 16, size: [0.03, 0.05], color: '#ff8a2e' }, data: null, onHit: magmaHit,
    });
    if (p) { p.authority = ctx.authority !== false; p.data = fxCtx(ctx); }
  },
};

// ===================================================================================== rime_stride
// Deviations: the glide is Player.motion.speedScale x2 (walk 6.4, sprint 11.2 m/s - the 11 m/s cap of the spec)
// written every frame instead of applyImpulse; the freeze point is replicated with ctx.cast every 0.12 s
// (water.freeze r 2.4 ahead of the feet, fire.extinguish r 2, frozen paint r 2 throttled to 4 Hz); hostiles
// within 1.5 m take 6 cold dps and stay frozen >= 1 s. The trail ribbon is local. Sound 'frost_loop' pitched by
// speed (ice_skate n/a).
const RIME = { interval: 0.12, ahead: 1.5, freezeR: 2.4, dps: 6, near: 1.5, speedScale: 2 };
const RIME_EX = { r: 1 };
const RIME_COL = new THREE.Color('#9fe8ff');
const RIME_FROST = P_OPTS({ spread: 0.9, speed: [0.5, 2], size: [0.08, 0.18], life: [0.4, 0.8], color: 0xe8f8ff });
let _rctx = null;
function rimeHit(c, p) { hurt(_rctx, c, RIME.dps * RIME.interval, 'cold', p, null); setStatus(_rctx, c, 'frozen', 1); }
function rimeDir(ctx, out) {
  const g = ctx.game;
  if (isLocalPlayer(ctx) && g.player.velocity) {
    const v = g.player.velocity;
    out.set(v.x, 0, v.z);
    if (out.lengthSq() > 0.36) return out.normalize();
  }
  return flatAim(ctx, out);
}
function rimeSpeed(ctx) {
  const v = isLocalPlayer(ctx) ? ctx.game.player.velocity : null;
  return v ? Math.hypot(v.x, v.z) : 0;
}

const rimeStride = {
  id: 'rime_stride',
  costMode: 'channel',
  equip(ctx) { warmSounds(ctx, ['frost_loop', 'freeze']); },
  ...channel({
    interval: RIME.interval, sound: 'frost_loop', volume: 0.5,
    pitch: (ctx) => 0.75 + Math.min(0.7, rimeSpeed(ctx) * 0.06),
    onStart(ctx) {
      ctx.state.trail = ctx.game.vfx?.trail?.({ color: 0xe8f8ff, width: 0.45, life: 1.1, core: 0.45 }) || null;
      ctx.sound('freeze', null, { volume: 0.5, pitch: 1.3 });
    },
    onTick(ctx) {
      const o = ctx.owner; if (!o?.position) return;
      rimeDir(ctx, _d);
      _p.copy(o.position).addScaledVector(_d, RIME.ahead);
      ctx.cast(_p, _d, 1, RIME_EX);
    },
    onFrame(ctx, dt) {
      const m = motion(ctx);
      if (m) m.speedScale *= RIME.speedScale;
      const o = ctx.owner, P = ctx.game.particles;
      if (o?.position) {
        _p.copy(o.position); _p.y += 0.06;
        if (P && Math.random() < dt * (12 + rimeSpeed(ctx) * 3)) P.emit('frost', _p, 1, RIME_FROST);
        ctx.state.trail?.push?.(_p);
      }
      ctx.origin(_a, 0.06);
      glow(ctx, _a, 0.05 + 0.01 * Math.sin(ctx.t * 9), RIME_COL, 0.85, 0.6);
    },
    onEnd(ctx) { ctx.state.trail?.end?.(); ctx.state.trail = null; },
  }),
  execute(ctx, pl) {
    const g = ctx.game, o = ctx.owner;
    g.water?.freeze?.(pl.origin, RIME.freezeR, o);
    _a.copy(pl.origin).addScaledVector(pl.dir, -RIME.ahead);           // feet
    g.fire?.extinguish?.(_a, 2);
    if (g.terrain && terrainEdit(ctx, 4)) g.terrain.paint(pl.origin.x, pl.origin.z, 2.2, 'frozen', 1, 'max');
    _rctx = ctx;
    forEachOnGround(ctx, _a, RIME.near, rimeHit);
    _rctx = null;
  },
};

// ===================================================================================== avalanche_ball
// Deviations: rolls on the terrain heightfield (downhill acceleration from the terrain normal, light rolling
// friction); static pieces / big debris in the path or a very steep rise count as a wall; small dynamic debris is
// bowled over (applyImpulseSphere). Contact knock = shove (velocity change clamp(4 r^3, 3, 14) m/s, spec
// 400 r^3 / 100) instead of worldFX.impulse so the authority rule holds. Ends in water with a freezing splash, in
// fire it melts (shrinks to nothing). Final blast: radius 2.2 r, 6 + 10 r dmg, cold. Sound 'earth_rumble' loop
// pitched down as it grows (snow_rumble n/a). The ball is a plain mesh owned by the entity (removed in end).
const BALL = { r0: 0.35, rMax: 1.6, grow: 0.022, life: 6, minV: 8, maxV: 20, desk: 12 };
const BALL_EX = { a: 1 };
const BALL_COL = new THREE.Color('#e6f8ff');
const BALL_BOOM = { radius: 1, damage: 10, force: 4, cold: 1, crater: 0, vfx: 'ice' };
const BALL_FROST = P_OPTS({ spread: 0.7, speed: [0.5, 2.5], size: [0.1, 0.25], life: [0.4, 0.8], color: 0xf4fbff });
const BALL_PUSH = { dir: null, coneCos: -1, up: 0.25, owner: null, damage: 0, breakStatic: false };
const _ax = new THREE.Vector3();
let _ballGeo = null, _ballMat = null;
function ballMesh() {
  if (!_ballGeo) {
    const geo = new THREE.IcosahedronGeometry(1, 2);
    const pos = geo.attributes.position;
    for (let i = 0; i < pos.count; i++) {
      _a.fromBufferAttribute(pos, i);
      const k = 1 + 0.07 * Math.sin(_a.x * 7.1 + _a.y * 3.3) * Math.cos(_a.z * 5.7 - _a.x * 2.1);
      _a.multiplyScalar(k);
      pos.setXYZ(i, _a.x, _a.y, _a.z);
    }
    geo.computeVertexNormals();
    _ballGeo = geo;
    _ballMat = new THREE.MeshLambertMaterial({ color: 0xeef6ff, flatShading: true, emissive: 0x1a2a38, emissiveIntensity: 0.4 });
  }
  const m = new THREE.Mesh(_ballGeo, _ballMat);
  m.castShadow = true; m.name = 'avalanche_ball';
  return m;
}
function ballUpdate(e, dt) {
  const d = e.data, fc = e.ctx, g = fc.game, t = g.terrain;
  if (!t) return false;
  t.normalAt(e.pos.x, e.pos.z, _n);
  d.vel.x += _n.x * 9.81 * 0.85 * dt; d.vel.z += _n.z * 9.81 * 0.85 * dt;   // downhill
  d.vel.multiplyScalar(Math.max(0, 1 - 0.12 * dt));
  let sp = Math.hypot(d.vel.x, d.vel.z);
  if (sp > 22) { d.vel.multiplyScalar(22 / sp); sp = 22; }
  if (sp < 1 && e.age > 0.6) { d.how = 'stop'; return false; }
  if (sp < 1e-3) return true;
  d.dirN.set(d.vel.x / sp, 0, d.vel.z / sp);
  const step = sp * dt;
  // walls: static pieces / heavy debris in the path at the ball's centre height
  const hit = kit.raycast(g, e.pos, d.dirN, d.r + step, kit.Q.pieces, fc.owner);
  if (hit) {
    const pc = hit.owner && hit.owner.kind === 'piece' ? hit.owner : null;
    if (!pc || pc.static || (pc.mass || 0) > 300 * d.r * d.r * d.r + 40) {
      if (pc && d.r > 0.9) { BALL_PUSH.dir = d.dirN; BALL_PUSH.owner = fc.owner; BALL_PUSH.breakStatic = true; g.pieces?.applyImpulseSphere?.(hit.point, d.r, 4 + 6 * d.r, BALL_PUSH); }
      d.how = 'wall'; e.pos.copy(hit.point).addScaledVector(d.dirN, -d.r * 0.5); return false;
    }
  }
  const nx = e.pos.x + d.dirN.x * step, nz = e.pos.z + d.dirN.z * step;
  if (!t.inside(nx, nz)) { d.how = 'wall'; return false; }
  const g0 = t.heightAt(e.pos.x, e.pos.z), g1 = t.heightAt(nx, nz);
  if (g1 - g0 > step * 1.6 + 0.05) { d.how = 'wall'; return false; }        // cliff
  e.pos.x = nx; e.pos.z = nz;
  if (t.isWater(nx, nz) && !g.water?.isFrozen?.(nx, nz)) { d.how = 'water'; e.pos.y = t.waterLevel ?? g1; return false; }
  // grow (twice as fast on frozen ground), melt over fire
  const i = t.indexAt(nx, nz);
  d.r = Math.min(BALL.rMax, d.r + BALL.grow * step * (i >= 0 && t.frozen[i] > 0.3 ? 2 : 1));
  if (g.fire && g.fire.intensityAt(nx, nz) > 0.05) { d.r -= 0.6 * dt; g.fire.extinguish(e.pos, d.r + 0.3); }
  if (d.r < 0.22) { d.how = 'melt'; return false; }
  e.pos.y = g1 + d.r;
  // contacts
  forEachOnGround(fc, e.pos, d.r, d.cb);
  d.acc += dt;
  if (d.acc >= 0.12) {
    d.acc = 0;
    if (d.r > 0.5) { BALL_PUSH.dir = d.dirN; BALL_PUSH.owner = fc.owner; BALL_PUSH.breakStatic = false; g.pieces?.applyImpulseSphere?.(e.pos, d.r + 0.1, 1.5 + 3 * d.r, BALL_PUSH); }
    if (terrainEdit(fc, 4)) t.paint(nx, nz, Math.max(0.8, d.r), 'frozen', 0.9, 'max');
  }
  // visuals
  const m = d.mesh;
  if (m) {
    m.position.copy(e.pos); m.scale.setScalar(d.r);
    _ax.set(d.dirN.z, 0, -d.dirN.x);
    m.rotateOnWorldAxis(_ax, step / d.r);
  }
  const P = g.particles;
  if (P && Math.random() < dt * (10 + 20 * d.r)) {
    _a.copy(e.pos).addScaledVector(d.dirN, -d.r * 0.8); _a.y = g1 + 0.1;
    BALL_FROST.dir.copy(d.dirN).negate(); BALL_FROST.dir.y = 0.6;
    P.emit('frost', _a, 1, BALL_FROST);
  }
  d.loop?.setPosition?.(e.pos);
  d.loop?.setPitch?.(1.4 - 0.45 * (d.r - BALL.r0));
  return true;
}
function ballEnd(e, reason) {
  const d = e.data, fc = e.ctx, g = fc.game;
  if (d.mesh) { d.mesh.parent?.remove(d.mesh); d.mesh = null; }
  d.loop?.stop?.(0.2); d.loop = null;
  if (reason === 'clear' || reason === 'error') return;
  _p.copy(e.pos);
  if (d.how === 'melt') { burst(g, 'smokePlume', _p, 0.4, null, null, '#e8f0f4'); g.audio?.play?.('fizzle', _p, { volume: 0.5 }); return; }
  if (d.how === 'water') {
    g.worldFX?.cold?.(_p, 1.5 + d.r, 1, fc.owner);
    g.water?.splash?.(_p, 0.5 + d.r);
    return;
  }
  BALL_BOOM.radius = 2.2 * d.r; BALL_BOOM.damage = 6 + 10 * d.r; BALL_BOOM.force = 3 + 5 * d.r;
  kit.explode(fc, _p, BALL_BOOM);
  burst(g, 'iceHit', _p, 0.6 + d.r);
  burst(g, 'dustPuff', _p, 0.6 + d.r, null, null, '#f4faff');
  g.audio?.play?.('ice_crack', _p, { volume: 0.9, pitch: 1.2 - 0.3 * d.r });
  if (d.r > 0.8) g.audio?.play?.('stone_break', _p, { volume: 0.7, pitch: 0.7 });
}

const avalancheBall = {
  id: 'avalanche_ball',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['earth_rumble', 'whoosh', 'ice_crack', 'hammer_hit', 'fizzle', 'splash']); },
  press(ctx) { ctx.state.armed = true; ctx.state.charge = 0.2; },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.armed) return;
    st.charge = Math.min(1, 0.2 + ctx.t * 1.5);
    ctx.origin(_p, 0.1);
    glow(ctx, _p, 0.09, BALL_COL, 0.8, 0.5);
    if (Math.random() < dt * 8) ctx.game.particles?.emit?.('frost', _p, 1, BALL_FROST);
  },
  release(ctx) {
    const st = ctx.state; if (!st.armed) return;
    st.armed = false; st.charge = 0;
    if (ctx.cancelled) return;
    const g = ctx.game, o = ctx.owner, h = ctx.hand;
    flatAim(ctx, _d);
    let sp = BALL.desk;
    if (tracked(ctx) && h && h.speed > 2) {                       // underhand bowl: hand speed x2 along the swing
      _v.set(h.vel.x, 0, h.vel.z);
      if (_v.lengthSq() > 1) _d.copy(_v).normalize();
      sp = clamp(h.speed * 2, BALL.minV, BALL.maxV);
    } else if (!tracked(ctx) && h) sp = clamp(BALL.desk + Math.min(6, h.speed), BALL.minV, BALL.maxV);
    _p.copy(o.position).addScaledVector(_d, 1.1);
    if (g.terrain && !g.terrain.inside(_p.x, _p.z)) { ctx.fizzle('target'); return; }
    _p.y = (g.terrain ? g.terrain.heightAt(_p.x, _p.z) : _p.y) + BALL.r0;
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    ctx.haptic(0.6, 60);
    ctx.cast(_p, _d, sp, BALL_EX);
  },
  cancel(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const mesh = ballMesh();
    mesh.position.copy(pl.origin); mesh.scale.setScalar(BALL.r0);
    g.scene?.add(mesh);
    const data = {
      vel: pl.dir.clone().multiplyScalar(clamp(pl.power || BALL.desk, 2, BALL.maxV)), dirN: pl.dir.clone(), r: BALL.r0,
      hit: new Set(), mesh, acc: 0, how: null, cb: null,
      loop: g.audio?.play?.('earth_rumble', pl.origin, { loop: true, volume: 0.45, pitch: 1.4 }) || null,
    };
    const e = ars.entities.spawn(ctx, { key: 'avalanche_ball', cap: 3, life: BALL.life, pos: pl.origin, data, update: ballUpdate, end: ballEnd });
    const fc = e.ctx;
    data.cb = (c, p) => {
      if (data.hit.has(c)) return;
      data.hit.add(c);
      hurt(fc, c, 8 + 14 * data.r, 'impact', p, data.dirN);
      setStatus(fc, c, 'frozen', 1.5);
      shove(fc, c, data.dirN, clamp(4 * data.r * data.r * data.r, 3, 14), 0.3);
      g.fire?.extinguish?.(p, 1.5);
      burst(g, 'iceHit', p, 0.5 + 0.4 * data.r);
      g.audio?.play?.('hammer_hit', p, { volume: 0.7, pitch: 0.8 });
      data.vel.multiplyScalar(0.85);
    };
    g.audio?.play?.('whoosh', pl.origin, { volume: 0.5, pitch: 0.7 });
  },
};

// ===================================================================================== glacial_cage
// Deviations: target pick = kit.assistDir (6 degrees, 28 m, line of sight); on peers the target is the combatant
// nearest to the replicated aim point. Slabs: 5 static 'ice' boxes 0.5 x 2.4 x 1.2 (thin side facing the
// centre); a slab that is knocked loose / broken while the target is still inside deals 18 cut damage once.
// The cage melts away after 9 s (remaining static slabs removed). Bosses: slabs + 1 s freeze, half damage.
// Ice block: a STATIC 1 m 'ice' cube (~900 kg) set against the aimed surface - telekinesis knocks it loose
// when grabbed (a dynamic brittle ice block shatters under its own resting contact in this engine); max 3 per
// caster, each lasts 40 s (removed unless held). Sounds 'freeze' + 'ice_crack' + 'glass_break' (ice_crack_grow / glass_shatter n/a).
const CAGE = { range: 28, cone: 6, n: 5, freeze: 4, bossFreeze: 1, dmg: 8, breakDmg: 18, life: 9 };
const CAGE_T = { t: 1 }, CAGE_B = { b: 1 };
const CAGE_SLAB = new THREE.Vector3(0.5, 2.4, 1.2);
const BLOCK_SIZE = new THREE.Vector3(1.0, 1.0, 1.0);
const CAGE_MOTE = P_OPTS({ spread: 1, speed: [0.2, 0.8], size: [0.05, 0.12], life: [0.5, 1], color: 0xcff4ff });

function cageUpdate(e, dt) {
  const d = e.data, fc = e.ctx, g = fc.game;
  if (d.broke) return true;
  const tg = d.target;
  for (let i = 0; i < d.slabs.length; i++) {
    const s = d.slabs[i];
    if (pieceAlive(s) && s.static) continue;
    d.broke = true;
    if (tg && tg.alive && tg.position) {
      const dx = tg.position.x - e.pos.x, dz = tg.position.z - e.pos.z;
      if (dx * dx + dz * dz < (d.R + 0.2) * (d.R + 0.2)) {
        kit.aimPointOf(tg, _a);
        hurt(fc, tg, CAGE.breakDmg, 'cut', _a, null);
        burst(g, 'glassShards', _a, 0.9, null, '#cff4ff');
      }
    }
    g.audio?.play?.('glass_break', e.pos, { volume: 0.9 });
    break;
  }
  if (Math.random() < dt * 4 && d.slabs.length) {
    const s = d.slabs[(Math.random() * d.slabs.length) | 0];
    if (pieceAlive(s)) g.particles?.emit?.('frost', s.position, 1, CAGE_MOTE);
  }
  return true;
}
function cageEnd(e) {
  const g = e.ctx.game, P = g.pieces;
  let n = 0;
  for (const s of e.data.slabs) {
    if (!pieceAlive(s) || !s.static) continue;
    burst(g, 'iceHit', s.position, 0.5);
    P?.remove?.(s); n++;
  }
  if (n) g.audio?.play?.('ice_crack', e.pos, { volume: 0.5, pitch: 1.3 });
  e.data.slabs.length = 0;
}
function blockUpdate(e) {
  const pc = e.data.piece;
  if (!pieceAlive(pc)) return false;
  e.pos.copy(pc.position);
  return true;
}
function blockEnd(e, reason) {
  const pc = e.data.piece, g = e.ctx.game;
  if (reason === 'killed' || !pieceAlive(pc) || pc.heldBy) return;
  burst(g, 'iceHit', pc.position, 0.8);
  g.pieces?.remove?.(pc);
}

const glacialCage = {
  id: 'glacial_cage',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['freeze', 'ice_crack']); },
  press(ctx) {
    const g = ctx.game, o = ctx.owner;
    const desk = desktop(ctx) && g.rig;
    const org = desk ? g.rig.head : ctx.hand.aimPos, dir = desk ? g.rig.headForward : ctx.hand.aimDir;
    const tg = kit.assistDir(g, o, org, dir, CAGE.cone, CAGE.range, _d);
    if (tg) {
      if (!ctx.commit()) { ctx.fizzle('mana'); return; }
      kit.aimPointOf(tg, _p);
      ctx.haptic(0.8, 70);
      ctx.cast(_p, _d, 1, CAGE_T);
      return;
    }
    const s = aimSurface(ctx, CAGE.range, kit.Q.world);
    if (!s) { ctx.fizzle('target'); return; }
    _p.copy(s.point).addScaledVector(s.normal, 0.52);
    if (s.normal.y > 0.5) _p.y = s.point.y + 0.45;                // sit slightly in the ground on slopes
    if (overlapsPlayer(g, _p, BLOCK_SIZE, 0.05)) { ctx.fizzle('blocked'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    ctx.haptic(0.6, 50);
    ctx.cast(_p, dir, 1, CAGE_B);
  },
  hold(ctx) { ctx.state.charge = Math.max(0, 1 - ctx.t * 3); },
  release(ctx) { ctx.state.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g), P = g.pieces, ex = pl.extra || {};
    if (!ars || !P?.spawnBox) return;
    if (ex.b) {
      const piece = P.spawnBox({ pos: pl.origin.clone(), size: BLOCK_SIZE.clone(), material: 'ice', static: true });
      burst(g, 'iceHit', pl.origin, 1.2);
      g.vfx?.ring?.(pl.origin, null, { color: 0x7fd8ff, radius: 1.6, life: 0.4 });
      g.audio?.play?.('freeze', pl.origin, { volume: 0.9, pitch: 0.8 });
      if (!piece) return;
      piece.thrower = ctx.owner;
      ars.entities.spawn(ctx, { key: 'glacial_block', cap: 3, life: 40, pos: pl.origin, data: { piece }, update: blockUpdate, end: blockEnd });
      return;
    }
    // nearest combatant to the replicated aim point
    let tg = null, best = 2.6;
    const list = kit.combatantsCopy(g, _cl);
    for (let i = 0; i < list.length; i++) {
      const c = list[i];
      if (!c.alive || c === ctx.owner) continue;
      kit.aimPointOf(c, _a);
      const dd = _a.distanceTo(pl.origin);
      if (dd < best) { best = dd; tg = c; }
    }
    const center = tg ? tg.position.clone() : pl.origin.clone();
    if (!tg) center.y = groundAt(g, center, 0.5, 4);
    const boss = !!(tg && (tg.boss || tg.isBoss));
    if (tg) {
      kit.aimPointOf(tg, _a);
      hurt(ctx, tg, boss ? CAGE.dmg * 0.5 : CAGE.dmg, 'cold', _a, pl.dir);
      setStatus(ctx, tg, 'frozen', boss ? CAGE.bossFreeze : CAGE.freeze);
      burst(g, 'iceHit', _a, 1);
    }
    const R = (tg?.radius || 0.4) + 0.5;
    const a0 = Math.atan2(pl.dir.z, pl.dir.x) + Math.PI;            // first slab faces the caster
    const slabs = [];
    for (let i = 0; i < CAGE.n; i++) {
      const a = a0 + i * TAU / CAGE.n;
      _p.set(center.x + Math.cos(a) * R, center.y, center.z + Math.sin(a) * R);
      _p.y = groundAt(g, _p, 1.5, 4) + CAGE_SLAB.y * 0.5 - 0.15;
      if (tg !== g.player && overlapsPlayer(g, _p, CAGE_SLAB, 0)) continue;
      _q.setFromAxisAngle(UP, -a);
      const s = P.spawnBox({ pos: _p.clone(), quat: _q.clone(), size: CAGE_SLAB.clone(), material: 'ice', static: true });
      if (s) { slabs.push(s); burst(g, 'iceHit', _p, 0.7); }
    }
    _p.copy(center); _p.y += 0.06;
    g.vfx?.runeCircle?.(_p, UP, R + 0.5, 0.6, 0x7fd8ff);
    g.audio?.play?.('freeze', center, { volume: 1, pitch: 0.8 });
    g.audio?.play?.('ice_crack', center, { volume: 0.9, pitch: 0.7 });
    ars.entities.spawn(ctx, { key: 'glacial_cage', cap: 2, life: CAGE.life, pos: center, data: { slabs, target: tg, R, broke: false }, update: cageUpdate, end: cageEnd });
  },
};

// ===================================================================================== icicle_fall
// Deviations: while you hold, the icicles are previewed as glowing spikes above the spot (local only) and
// the real ice spikes (pieces.spawnConvex, 5-point 0.5 x 2.2 m, 'ice', ~170 kg) spawn 13 m up at the drop
// with linvel (0, -12, 0) - spawned in execute on every peer; the drop also shows a ground telegraph to
// everyone (~0.7 s of fall). Impact damage = the real piece impact rule (<= 45); first contact adds
// worldFX.cold(p, 2.5, 0.8) and 10 cold dmg (once per target per drop); spikes shatter 0.15 s after contact into
// throwable ice. Spike layout: centre + ring of 2.0 / 2.6 m (no target can be hit by two spikes). Sounds
// 'ice_crack' (chime / smash) + 'glass_break' + 'whoosh' (ice_ring / ice_smash n/a).
const ICE = { range: 40, height: 13, r: 3, grow: 1.2, vy: -12, coldDmg: 10, chop: 1.5 };
const ICE_EX = { i: 1 };
const ICE_COL = new THREE.Color('#a8ecff');
const ICE_V = new THREE.Vector3(0, ICE.vy, 0);
const SPIKE_PTS = new Float32Array([-0.25, 1.1, -0.25, 0.25, 1.1, -0.25, 0.25, 1.1, 0.25, -0.25, 1.1, 0.25, 0, -1.1, 0]);
const ICE_MOTE = P_OPTS({ dir: new THREE.Vector3(0, -1, 0), spread: 1, speed: [0.2, 1], size: [0.06, 0.14], life: [0.5, 1], color: 0xdff8ff });

function icicleSpot(center, i, n, out) {
  if (i === 0) return out.copy(center);
  const a = (i - 1) / (n - 1) * TAU + 0.5, r = i % 2 ? 2.0 : 2.6;
  return out.set(center.x + Math.cos(a) * r, center.y, center.z + Math.sin(a) * r);
}
function icicleAim(ctx, out) {
  const g = ctx.game;
  const s = aimSurface(ctx, ICE.range, kit.Q.ground);
  if (s) return out.copy(s.point);
  flatAim(ctx, _d);
  out.copy(ctx.owner.position).addScaledVector(_d, 12);
  out.y = groundAt(g, out, 3, 12);
  return out;
}
function icicleDrop(ctx) {
  const st = ctx.state;
  st.on = false; st.charge = 0;
  if (ctx.game.terrain && !ctx.game.terrain.inside(st.point.x, st.point.z)) { ctx.fizzle('target'); return; }
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  ctx.haptic(0.9, 80);
  ctx.cast(st.point, DOWN, st.n, ICE_EX);
}
function icicleUpdate(e, dt) {
  const d = e.data, fc = e.ctx, g = fc.game, t = g.terrain;
  let live = 0;
  for (let i = 0; i < d.spikes.length; i++) {
    if (d.state[i] === 2) continue;
    const s = d.spikes[i];
    if (!pieceAlive(s)) { d.state[i] = 2; d.tr[i]?.end?.(); continue; }
    live++;
    const y = s.position.y;
    if (d.state[i] === 0) {
      d.tr[i]?.push?.(s.position);
      const vy = (y - d.prevY[i]) / Math.max(1e-3, dt);
      d.prevY[i] = y;
      const gy = t ? t.heightAt(s.position.x, s.position.z) : -1e9;
      if (e.age > 0.12 && (vy > -4 || y < gy + 0.9)) {          // first contact
        d.state[i] = 1; d.hitT[i] = e.age;
        d.tr[i]?.end?.(); d.tr[i] = null;
        _p.copy(s.position); _p.y -= 0.8;
        g.worldFX?.cold?.(_p, 2.5, 0.8, fc.owner);
        forEachCombatant(fc, _p, 2, d.cb);
        burst(g, 'iceHit', _p, 1.1);
        if (i % 2 === 0) g.audio?.play?.('ice_crack', _p, { volume: 1, pitch: 0.6 });
        if (i === 0) g.audio?.play?.('glass_break', _p, { volume: 0.8, pitch: 0.7 });
      }
    } else if (d.state[i] === 1 && e.age - d.hitT[i] > 0.15) {
      d.state[i] = 2;
      g.pieces?.shatter?.(s, s.position, 150);
    }
  }
  return live > 0;
}
function icicleEnd(e) {
  const d = e.data;
  for (let i = 0; i < d.tr.length; i++) { d.tr[i]?.end?.(); d.tr[i] = null; }
}

const icicleFall = {
  id: 'icicle_fall',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['ice_crack', 'whoosh', 'freeze']); },
  press(ctx) {
    const st = ctx.state;
    st.on = true; st.n = 3; st.charge = 0.1;
    st.point = st.point || new THREE.Vector3();
    icicleAim(ctx, st.point);
  },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.on) return;
    const g = ctx.game;
    icicleAim(ctx, st.point);
    const k = Math.min(1, ctx.t / ICE.grow);
    const n = 3 + Math.floor(3 * k + 1e-6);
    if (n !== st.n) { st.n = n; ctx.haptic(0.35, 25); _p.copy(st.point); _p.y += ICE.height; ctx.sound('ice_crack', _p, { volume: 0.4, pitch: 1.8 }); }
    st.charge = Math.max(0.1, k);
    // preview: ground ring + hanging spikes (ribbon batch, local)
    const rib = ctx.spells?.fx?.ribbons;
    if (rib) {
      const c = ICE_COL, pulse = 0.55 + 0.3 * Math.sin(ctx.t * 8);
      rib.start();
      for (let i = 0; i <= 24; i++) {
        const a = i / 24 * TAU;
        _p.set(st.point.x + Math.cos(a) * ICE.r, st.point.y + 0.12, st.point.z + Math.sin(a) * ICE.r);
        rib.point(_p.x, _p.y, _p.z, 0.07, c.r, c.g, c.b, pulse, 0.5);
      }
      rib.end();
      for (let i = 0; i < st.n; i++) {
        icicleSpot(st.point, i, st.n, _a);
        rib.start();
        rib.point(_a.x, _a.y + ICE.height + 1.1, _a.z, 0.4, c.r, c.g, c.b, 0.7, 0.5);
        rib.point(_a.x, _a.y + ICE.height - 1.1, _a.z, 0.02, c.r, c.g, c.b, 0.9, 0.8);
        rib.end();
      }
    }
    if (Math.random() < dt * 10) { icicleSpot(st.point, (Math.random() * st.n) | 0, st.n, _a); _a.y += ICE.height; g.particles?.emit?.('frost', _a, 1, ICE_MOTE); }
    // chop the hand down (VR swing or desktop mouse flick) to drop early
    if (ctx.t > 0.2 && ctx.hand && ctx.hand.vel.y < -ICE.chop) { icicleDrop(ctx); ctx.finish(); }
  },
  release(ctx) {
    const st = ctx.state; if (!st.on) return;
    if (ctx.cancelled) { st.on = false; st.charge = 0; return; }
    icicleDrop(ctx);
  },
  cancel(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g), P = g.pieces;
    if (!ars || !P?.spawnConvex) return;
    const n = clamp(Math.round(pl.power || 3), 3, 6);
    g.vfx?.telegraph?.(pl.origin, ICE.r + 0.2, 0.9, 0x7fe0ff);
    const spikes = [], tr = [], prevY = [], state = [], hitT = [];
    for (let i = 0; i < n; i++) {
      icicleSpot(pl.origin, i, n, _p);
      _p.y = groundAt(g, _p, 3, 10) + ICE.height;
      const s = P.spawnConvex({ points: SPIKE_PTS, pos: _p.clone(), material: 'ice', static: false, linvel: ICE_V });
      if (!s) continue;
      s.thrower = ctx.owner;
      spikes.push(s); prevY.push(s.position.y); state.push(0); hitT.push(0);
      tr.push(g.vfx?.trail?.({ color: 0x9fe8ff, width: 0.25, life: 0.35, core: 0.6 }) || null);
      burst(g, 'iceHit', _p, 0.6);
    }
    _p.copy(pl.origin); _p.y += ICE.height;
    g.audio?.play?.('ice_crack', _p, { volume: 0.8, pitch: 1.6 });
    g.audio?.play?.('whoosh', pl.origin, { volume: 0.7, pitch: 0.6 });
    if (!spikes.length) return;
    const hitSet = new Set();
    const data = { spikes, tr, prevY, state, hitT, cb: null };
    const e = ars.entities.spawn(ctx, { key: 'icicle_fall', cap: 2, life: 3, pos: pl.origin, data, update: icicleUpdate, end: icicleEnd });
    const fc = e.ctx;
    data.cb = (c, p) => { if (hitSet.has(c)) return; hitSet.add(c); hurt(fc, c, ICE.coldDmg, 'cold', p, DOWN); };
  },
};

// ===================================================================================== white_zero_hour
// Deviations: the ult charge is spent when the wave is cast (so the other hand cannot spend the same charge
// during the 8 s window). The caster's press check then refuses the snap press for want of ult ('ult' fizzle):
// update() turns that fizzle into the snap while the wave is armed (lead request: let SpellCaster skip the
// ult check via def.ultArmed(ctx), which this def already exposes, so the fizzle feedback disappears). Each front step calls worldFX.cold(p, 4, 1) (it already extinguishes, freezes water,
// paints frost and chills pieces), so the separate water.freeze(4.5)/paint/extinguish calls of the spec are folded
// into it; 22 steps x ceil(2 pi R / 6) points (~300 calls). Pieces to shatter (frozen > 0.3 or ice, max 24) are
// shattered 6 per frame by a short entity to avoid a frame spike. VR: hold 0.8 s, then sweep the hand down (or
// release) to send the wave. Sounds 'freeze', 'gust', 'explosion_big' (low), 'glass_break' (ice_boom n/a).
const WZH = { R: 26, steps: 22, spacing: 6, window: 8, charge: 0.8, dmg: 15, frozen: 5, blast: 30, pieces: 24, perFrame: 6 };
const WZH_WAVE = { w: 1 }, WZH_SHATTER = { s: 1 };
const WZH_COL = new THREE.Color('#d8f6ff');
const WZH_WALL = P_OPTS({ spread: 0.35, speed: [1, 3.5], size: [0.3, 0.7], life: [0.6, 1.2], color: 0xf0fbff, drag: 1 });
const WZH_MOTE = P_OPTS({ spread: 1, speed: [0.2, 0.8], size: [0.03, 0.07], life: [0.4, 0.8], color: 0xeefaff });
const _shat = [];
let _sctx = null;
function wzhShatterHit(c, p) {
  if (!c.status || !(c.status.frozen > 0)) return;
  hurt(_sctx, c, WZH.blast, 'blast', p, null);
  burst(_sctx.game, 'glassShards', p, 0.9, null, '#dff6ff');
  _sctx.game.vfx?.flash?.(p, 0xe8f8ff, 0.9, 0.25);
}
function wzhShatter(ctx, center) {
  const g = ctx.game, P = g.pieces;
  _sctx = ctx;
  forEachCombatant(ctx, center, WZH.R, wzhShatterHit);
  _sctx = null;
  g.audio?.play?.('explosion_big', center, { volume: 0.9, pitch: 0.55 });
  g.audio?.play?.('glass_break', center, { volume: 1, pitch: 1.2 });
  g.vfx?.ring?.(_p.copy(center).addScaledVector(UP, 0.3), null, { color: 0xffffff, radius: 8, life: 0.4, width: 0.6 });
  if (!P?.forEachInSphere) return;
  _shat.length = 0;
  P.forEachInSphere(center, WZH.R, (pc) => {
    if (_shat.length < WZH.pieces && pc.alive && (pc.frozen > 0.3 || pc.material?.name === 'ice')) _shat.push(pc);
  });
  if (!_shat.length) return;
  const ars = arsenalOf(g); if (!ars) return;
  ars.entities.spawn(ctx, { key: 'white_zero_hour_s', cap: 1, life: 2, pos: center, data: { list: _shat.slice(), i: 0 }, update: wzhShatterStep });
}
function wzhShatterStep(e) {
  const d = e.data, g = e.ctx.game, P = g.pieces;
  for (let k = 0; k < WZH.perFrame && d.i < d.list.length; k++, d.i++) {
    const pc = d.list[d.i];
    if (!pieceAlive(pc)) continue;
    burst(g, 'glassShards', pc.position, 0.6, null, '#dff6ff');
    P?.shatter?.(pc, pc.position, 250);
  }
  return d.i < d.list.length;
}
function wzhStep(e) {
  const d = e.data, fc = e.ctx, g = fc.game, t = g.terrain, wfx = g.worldFX;
  d.step++;
  const R = WZH.R * d.step / WZH.steps, prevR = WZH.R * (d.step - 1) / WZH.steps;
  const n = Math.max(1, Math.ceil(TAU * R / WZH.spacing)), phase = d.step * 2.39996;
  const P = g.particles, every = Math.max(1, Math.floor(n / 8));
  for (let k = 0; k < n; k++) {
    const a = phase + k * TAU / n;
    _p.set(d.c.x + Math.cos(a) * R, d.c.y, d.c.z + Math.sin(a) * R);
    if (t) { if (!t.inside(_p.x, _p.z)) continue; _p.y = t.heightAt(_p.x, _p.z) + 0.2; }
    wfx?.cold?.(_p, 4, 1, fc.owner);
    if (P && k % every === 0) P.emit('frost', _p, 2, WZH_WALL);
  }
  // hostiles the front passed: once each
  const list = kit.combatantsCopy(g, _cl), owner = fc.owner;
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (!c.alive || c === owner || !c.position || (owner && !g.isHostile(owner, c)) || d.hit.has(c)) continue;
    const dx = c.position.x - d.c.x, dz = c.position.z - d.c.z, dd = Math.sqrt(dx * dx + dz * dz);
    if (dd > R + 1 || dd < prevR - 2.5) continue;
    d.hit.add(c);
    kit.aimPointOf(c, _a);
    hurt(fc, c, WZH.dmg, 'cold', _a, null);
    setStatus(fc, c, 'frozen', WZH.frozen);
    burst(g, 'iceHit', _a, 0.8);
  }
}
function wzhUpdate(e, dt) {
  const d = e.data;
  if (d.step < WZH.steps) {
    d.acc += dt;
    for (let guard = 0; d.acc >= 0.1 && d.step < WZH.steps && guard < 2; guard++) { d.acc -= 0.1; wzhStep(e); }
  } else if (Math.random() < dt * 6) {
    _p.set(d.c.x + (Math.random() - 0.5) * 6, d.c.y + 1 + Math.random(), d.c.z + (Math.random() - 0.5) * 6);
    e.ctx.game.particles?.emit?.('frost', _p, 1, WZH_MOTE);
  }
  if (e.age >= WZH.window) {
    d.shattered = true;
    wzhShatter(e.ctx, d.c);
    wzhRestoreSky(e);
    return false;
  }
  return true;
}
function wzhRestoreSky(e) {
  const g = e.ctx.game, d = e.data;
  if (d.skyDone) return;
  d.skyDone = true;
  if (d.prevMood && g.sky?.mood === 'night') g.sky.setMood?.(d.prevMood, 3);
}
function wzhEnd(e, reason) {
  const d = e.data;
  // the ult was spent at cast (wzhFire), so a wave cleared before the snap needs no extra charge
  if (reason !== 'clear') wzhRestoreSky(e);
}
function wzhFire(ctx) {
  const st = ctx.state, o = ctx.owner;
  st.mode = null; st.charge = 0;
  if ((o?.ult ?? 1) < 1 - 1e-6) { ctx.fizzle('ult'); return; }
  if (ctx.authority !== false) consumeUlt(o);                      // spend the charge now (see deviations)
  ctx.haptic(1, 140);
  ctx.cast(_p.copy(o.position), DOWN, 1, WZH_WAVE);
}
const wzhWave = (ctx) => arsenalOf(ctx.game)?.entities.find('white_zero_hour', ctx.owner) || null;
/** A wave this owner cast is out and can still be snapped (the ult for it is already spent). */
const wzhArmed = (ctx) => { const e = wzhWave(ctx); return !!(e && !e.data.shattered && e.age > 0.25); };
function wzhSnap(ctx, e) {
  ctx.state.mode = null;
  ctx.haptic(1, 160);
  ctx.cast(e.data.c, UP, 1, WZH_SHATTER);
}

const whiteZeroHour = {
  id: 'white_zero_hour',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['freeze', 'gust', 'fusion_charge', 'ice_crack']); },
  press(ctx) {
    const st = ctx.state, e = wzhWave(ctx);
    if (e && !e.data.shattered && e.age > 0.25) {           // second press: snap (ult already spent at cast)
      wzhSnap(ctx, e);
      ctx.finish();
      return;
    }
    if (e) { st.mode = null; ctx.finish(); return; }
    st.mode = 'charge'; st.full = false; st.charge = 0;
  },
  hold(ctx, dt) {
    const st = ctx.state; if (st.mode !== 'charge') return;
    st.charge = Math.min(1, ctx.t / WZH.charge);
    ctx.origin(_p, 0.06);
    glow(ctx, _p, 0.05 + 0.08 * st.charge, WZH_COL, 0.9, 0.7);
    if (Math.random() < dt * 14) ctx.game.particles?.emit?.('frost', _p, 1, WZH_MOTE);
    if (!st.full) { hapticPulse(ctx, 'wzh', 0.12, 0.1 + 0.3 * st.charge, 12); if (ctx.t >= WZH.charge) { st.full = true; ctx.haptic(0.7, 60); ctx.sound('fusion_charge', null, { volume: 0.6, pitch: 1.2 }); } }
    else if (tracked(ctx) && ctx.hand && ctx.hand.vel.y < -1.5) { wzhFire(ctx); ctx.finish(); }
  },
  release(ctx) {
    const st = ctx.state;
    if (st.mode !== 'charge') return;
    if (ctx.cancelled) { st.mode = null; st.charge = 0; return; }
    if (st.full) wzhFire(ctx); else { st.mode = null; st.charge = 0; }
  },
  cancel(ctx) { ctx.state.mode = null; ctx.state.charge = 0; },
  /** True while the snap press must not be refused for want of ult (the charge was spent at cast). */
  ultArmed(ctx) { return wzhArmed(ctx); },
  update(ctx) {
    const e = wzhWave(ctx), st = ctx.state;
    // the snap press fizzled on the (already spent) ult gauge: treat it as the snap
    if (ctx.fizzleReason === 'ult' && ctx.fizzleAt !== st.fzSeen && !ctx.active) {
      st.fzSeen = ctx.fizzleAt;
      if (e && wzhArmed(ctx) && (ctx.game.time?.now ?? 0) - ctx.fizzleAt < 0.25) wzhSnap(ctx, e);
    }
    if (e && !ctx.active) ctx.state.charge = 1 - Math.min(1, e.age / WZH.window);      // HUD: snap window
    else if (!ctx.active && ctx.state.mode !== 'charge') ctx.state.charge = 0;
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g), ex = pl.extra || {};
    if (!ars) return;
    const old = ars.entities.find('white_zero_hour', ctx.owner);
    if (ex.s) {
      const center = old ? old.data.c : pl.origin;
      if (old) old.data.shattered = true;
      wzhShatter(ctx, center);
      if (old) { wzhRestoreSky(old); old.kill('killed'); }
      return;
    }
    if (old) { old.data.shattered = true; old.kill('killed'); }
    const c = pl.origin.clone();
    const prevMood = g.sky?.mood || null;
    g.sky?.setMood?.('night', 2);
    _p.copy(c); _p.y += 0.3;
    g.vfx?.ring?.(_p, null, { color: 0xffffff, radius: WZH.R, life: 2.2, width: 1.6 });
    g.vfx?.ring?.(_p, null, { color: 0xbfe8ff, radius: WZH.R - 2, life: 2.5, width: 0.7 });
    burst(g, 'iceHit', _p, 2);
    g.audio?.play?.('freeze', c, { volume: 1, pitch: 0.6 });
    g.audio?.play?.('gust', c, { volume: 0.8, pitch: 0.5 });
    ars.entities.spawn(ctx, {
      key: 'white_zero_hour', cap: 1, life: WZH.window + 0.25, pos: c,
      data: { c, step: 0, acc: 0.1, hit: new Set(), shattered: false, prevMood, skyDone: false },
      update: wzhUpdate, end: wzhEnd,
    });
  },
};

export default [creepingBlaze, blastLeap, firePeony, magmaPour, rimeStride, avalancheBall, glacialCage, icicleFall, whiteZeroHour];
