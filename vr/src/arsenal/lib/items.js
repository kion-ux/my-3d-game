// Item + spell archetypes (factories returning def hooks; see weapons.js for the conventions).
//   potion(o)   conjure on press, drink by bringing it to the mouth (desktop: hold), effect replicated
//   bomb(o)     conjure (lit) on press, throw on release, explodes on impact
//   scroll(o)   hold to unroll while aiming at the ground (marker preview), release when unrolled = area effect
//   rune(o)     place a rune on the aimed surface (ghost ring while held); it triggers on proximity, re-arms, expires
//   charm(o)    passive buff while equipped (both hands safe) and/or an activated timed buff
//   channel(o)  held channel ticks at a fixed rate with a loop sound (breaths, beams, auras; costMode 'channel')
import * as THREE from 'three';
import {
  kit, colorOf, tracked, desktop, ready, show, heldPose, fxCtx, throwVelocity, gripPoint, nearHead, ticks, resetTicks,
  aimSurface, arsenalOf, hapticPulse, burst, handGap,
} from './core.js';
import { clamp01 } from './pure.js';
import { NECK_HOLD, ORB_HOLD } from './models.js';

const _p = new THREE.Vector3(), _d = new THREE.Vector3(), _v = new THREE.Vector3(), _n = new THREE.Vector3(), _a = new THREE.Vector3(), _b = new THREE.Vector3();
const _up = new THREE.Vector3(0, 1, 0);
const _q = new THREE.Quaternion();
const _victims = [];
const DRINK = { drink: 1 };

// =====================================================================================================
// POTION
// =====================================================================================================
/**
 * Potion (def costMode 'cast'; cooldown = the def's). Press conjures the flask; VR: bring it within nearHead m of
 * the mouth for drinkTime s; desktop / AI: keep holding desktopHold s. The drink is replicated (ctx.cast):
 * onDrink(ctx, pl) runs in execute on every peer (pl.origin = feet). Options: drinkTime 0.35, desktopHold 0.6,
 * nearHead 0.22, conjure 0.2, sound 'potion_drink'. Callbacks: onDrink(ctx, pl).
 * Hold: modelOffset NECK_HOLD (models.js): author the bottle standing on +Y with its neck at y 0.10..0.19 (flask()).
 */
export function potion(o = {}) {
  const cfg = { drinkTime: 0.35, desktopHold: 0.6, nearHead: 0.22, conjure: 0.2, sound: 'potion_drink', ...o };
  return {
    modelOffset: NECK_HOLD,
    equip(ctx) { ctx.state.sip = 0; },
    unequip(ctx) { show(ctx, 1); heldPose(ctx, 0); },
    press(ctx) { ctx.state.sip = 0; ctx.state.conj = 0; },
    hold(ctx, dt) {
      const st = ctx.state;
      st.conj = Math.min(1, (st.conj || 0) + dt / cfg.conjure);
      let done = false;
      if (tracked(ctx) && ctx.local) {
        if (nearHead(ctx, cfg.nearHead)) { st.sip += dt; hapticPulse(ctx, 'sip', 0.08, 0.25, 15); }
        else st.sip = Math.max(0, st.sip - dt * 2);
        st.charge = clamp01(st.sip / cfg.drinkTime);
        done = st.sip >= cfg.drinkTime;
      } else {
        st.charge = clamp01(ctx.t / cfg.desktopHold);
        done = ctx.t >= cfg.desktopHold;
      }
      if (done) {
        st.charge = 0; ctx.finish();
        if (!ctx.commit()) { ctx.fizzle('mana'); return; }
        const pos = ctx.owner.position || ctx.hand.pos;
        ctx.haptic(0.6, 80);
        ctx.cast(pos, _up, 1, DRINK);
      }
    },
    release(ctx) { ctx.state.charge = 0; ctx.state.sip = 0; },
    update(ctx, dt) {
      const st = ctx.state, cd = (ctx.caster?.cooldowns?.[ctx.side] ?? 0) > 0;
      show(ctx, ctx.active ? 0.5 + 0.5 * (st.conj || 0) : cd ? 0 : 0.7);
      if (ctx.active && st.sip > 0) { st.kick = Math.max(st.kick || 0, 0.6); st.kickBack = 0; st.kickPitch = -0.9; }
      heldPose(ctx, dt);
    },
    execute(ctx, pl) {
      ctx.game.audio?.play?.(cfg.sound, ctx.hand?.pos || pl.origin, { volume: 0.8 });
      cfg.onDrink?.(ctx, pl);
    },
  };
}

// =====================================================================================================
// BOMB
// =====================================================================================================
/**
 * Thrown bomb (def costMode 'cast'). Press conjures it (lit wick: onLit glow), release throws it (hand velocity;
 * desktop: crosshair + flick). Replicated: execute spawns the projectile on every peer; onExplode(ctx, point, pl, p)
 * runs where it lands (execute ctx: ctx.authority honoured by kit.explode / kit.hurt).
 * Options: base 9, gain 1.6, maxSpeed 28, conjure 0.2, spawn [0,0,0], projectile(ctx, pl) -> extra 'custom' options (default: style 'rock', radius 0.12, gravity 1),
 * wick [x,y,z] point that glows/sparks while held (default [0,0.065,0]: the fuse on top of the orb).
 * Hold: modelOffset ORB_HOLD (models.js): author the bomb as an orb (r ≈ 0.04) centred on the origin, top +Y, with
 * b.orbStem() under it; spawn / wick are in that model space (a def may set its own modelOffset, e.g. NECK_HOLD).
 */
export function bomb(o = {}) {
  const cfg = { base: 9, gain: 1.6, maxSpeed: 28, conjure: 0.2, spawn: [0, 0, 0], wick: [0, 0.065, 0], ...o };
  return {
    modelOffset: ORB_HOLD,
    unequip(ctx) { show(ctx, 1); heldPose(ctx, 0); },
    press(ctx) { ctx.state.conj = 0; ctx.sound('fireball_cast', null, { volume: 0.25, pitch: 1.6 }); },
    hold(ctx, dt) {
      const st = ctx.state;
      st.conj = Math.min(1, (st.conj || 0) + dt / cfg.conjure);
      st.charge = st.conj;
      if (cfg.wick && ctx.spells?.fx) {
        gripPoint(ctx, cfg.wick[0], cfg.wick[1], cfg.wick[2], _p);
        colorOf(ctx.def); const c = ctx.def._col, t = ctx.game.time.real;
        ctx.spells.fx.glows.add(_p.x, _p.y, _p.z, 0.025 + 0.01 * Math.sin(t * 40), c.r * 1.3, c.g, c.b * 0.6, 0.9, 0.8);
        if (Math.random() < dt * 25) ctx.game.particles?.emit?.('spark', _p, 1, SPARK);
      }
    },
    release(ctx) {
      const st = ctx.state; st.charge = 0;
      if (ctx.cancelled) return;
      const speed = throwVelocity(ctx, _d, cfg.base, cfg.gain, cfg.maxSpeed);
      if (!ctx.commit()) { ctx.fizzle('mana'); return; }
      gripPoint(ctx, cfg.spawn[0], cfg.spawn[1], cfg.spawn[2], _p);
      ctx.haptic(0.6, 40);
      ctx.sound('tk_throw', _p, { volume: 0.7 });
      ctx.cast(_p, _d, speed, null);
    },
    update(ctx, dt) {
      const st = ctx.state, cd = (ctx.caster?.cooldowns?.[ctx.side] ?? 0) > 0;
      show(ctx, ctx.active ? 0.4 + 0.6 * (st.conj || 0) : cd ? 0 : 0.7);
      heldPose(ctx, dt);
    },
    execute(ctx, pl) {
      const g = ctx.game, P = g.projectiles;
      if (!P?.spawn) return;
      const fctx = fxCtx(ctx);
      const opts = { style: 'rock', radius: 0.12, size: 0.12, gravity: 1, emissive: 0.3, color: ctx.def.color, life: 8, ...(cfg.projectile ? cfg.projectile(fctx, pl) : null) };
      let done = false;
      const boom = (p, point) => { if (done) return; done = true; try { cfg.onExplode?.(fctx, point, pl, p); } catch (e) { g.reportError(`${ctx.def.id}.onExplode`, e); } };
      opts.onHit = (p, hit) => { boom(p, hit.point); return undefined; };
      opts.authority = ctx.authority !== false;
      _v.copy(pl.dir).multiplyScalar(pl.power);
      P.spawn('custom', pl.origin, _v, ctx.owner, opts);
    },
  };
}
const SPARK = { dir: new THREE.Vector3(0, 1, 0), spread: 1, speed: [0.5, 2], size: [0.02, 0.04], life: [0.15, 0.35] };

// =====================================================================================================
// SCROLL
// =====================================================================================================
/**
 * Scroll (def costMode 'cast'). Press: a ground marker appears where you aim (range m); hold unroll s to unroll
 * it (VR: pulling the other hand away from the scroll hand unrolls twice as fast); release when unrolled =
 * replicated cast at the marker: onCast(ctx, point, pl) in execute. Releasing early refunds nothing (no cost paid).
 * Options: unroll 0.8, range 30, radius 3 (marker), surface false (true: any surface incl. walls via aimSurface).
 */
export function scroll(o = {}) {
  const cfg = { unroll: 0.8, range: 30, radius: 3, surface: false, ...o };
  const end = (ctx) => { const st = ctx.state; st.marker?.kill?.(); st.marker = null; st.point = null; st.charge = 0; st.unroll = 0; };
  const aim = (ctx) => (cfg.surface ? aimSurface(ctx, cfg.range)?.point : kit.aimGround(ctx, cfg.range, true)) || null;
  return {
    mirrorLeft: true,                // models.js scroll(): the sheet unfurls toward the palm / the other hand
    unequip(ctx) { end(ctx); heldPose(ctx, 0); },
    cancel: end,
    press(ctx) {
      const st = ctx.state, pt = aim(ctx);
      if (!pt) { ctx.fizzle('target'); return; }
      st.point = pt.clone(); st.unroll = 0; st.gap0 = handGap(ctx);
      st.marker = ctx.spells?.effects?.marker?.(pt, cfg.radius, colorOf(ctx.def), 60) || null;
      ctx.sound('ui_open', null, { volume: 0.4, pitch: 0.8 });
    },
    hold(ctx, dt) {
      const st = ctx.state; if (!st.point) return;
      const pt = aim(ctx); if (pt) { st.point.copy(pt); st.marker?.pos?.copy(pt); }
      const fast = tracked(ctx) && handGap(ctx) - (st.gap0 ?? 0) > 0.15 ? 2 : 1;
      const was = st.unroll;
      st.unroll = Math.min(1, st.unroll + dt * fast / cfg.unroll);
      st.charge = st.unroll;
      hapticPulse(ctx, 'unroll', 0.09, 0.1 + 0.25 * st.unroll, 15);
      if (was < 1 && st.unroll >= 1) { ctx.sound('magic_generic', null, { volume: 0.5, pitch: 1.5 }); ctx.haptic(0.5, 40); }
    },
    release(ctx) {
      const st = ctx.state;
      if (ctx.cancelled || !st.point || st.unroll < 1) { end(ctx); return; }
      if (!ctx.commit()) { end(ctx); ctx.fizzle('mana'); return; }
      _p.copy(st.point);
      _d.subVectors(_p, ctx.hand.pos); _d.y = 0; if (_d.lengthSq() < 1e-6) _d.set(0, 0, -1); _d.normalize();
      end(ctx);
      ctx.haptic(0.8, 70);
      ctx.cast(_p, _d, 1, null);
    },
    update(ctx, dt) {
      const st = ctx.state;
      // the scroll visibly "unrolls": the sheet (models.js scroll(): toward −X) stretches while unrolling
      const m = st.unroll || 0;
      show(ctx, 1);
      heldPose(ctx, dt);
      const hm = ctx.local ? ctx.spells?.handView?.hands?.[ctx.side]?.model : null;
      if (hm && hm.userData.base && m > 0) hm.scale.x = hm.userData.base.scale.x * (1 + 0.8 * m);
    },
    execute(ctx, pl) {
      const g = ctx.game;
      g.vfx?.runeCircle?.(pl.origin, null, cfg.radius * 0.6, 1.2, colorOf(ctx.def).getHex());
      g.audio?.play?.('magic_generic', pl.origin, { volume: 0.8, pitch: 0.8 });
      cfg.onCast?.(ctx, pl.origin, pl);
    },
  };
}

// =====================================================================================================
// RUNE
// =====================================================================================================
/**
 * Placed rune trap (def costMode 'cast'). Hold: a ghost ring shows where it will go (any surface within range,
 * or ground only); release (or tap) places it — replicated; every peer runs the rune entity.
 * The rune triggers when something enters radius (re-arms after rearm s), lives life s, max `max` per owner.
 * Options: range 12, radius 1.1, life 90, max 3, rearm 1.2, ground false, who {owner:true, hostiles:true,
 *   friends:false, pieces:false}. Callbacks: onTrigger(ctx, e, victims[], pieces?) (execute-side ctx; victims is a
 *   reused array of combatants inside), onPlace(ctx, e), onUpdate(ctx, e, dt).
 * Entity: e.pos (centre), e.data.normal, e.data.armedAt, e.data.rune (vfx.runeCircle handle).
 */
export function rune(o = {}) {
  const cfg = { range: 12, radius: 1.1, life: 90, max: 3, rearm: 1.2, ground: false, ...o };
  const who = { owner: true, hostiles: true, friends: false, pieces: false, ...(o.who || {}) };
  const aim = (ctx) => (cfg.ground ? (kit.aimGround(ctx, cfg.range, true) ? { point: kit.aimGround(ctx, cfg.range, true), normal: _up } : null) : aimSurface(ctx, cfg.range));
  return {
    unequip(ctx) { heldPose(ctx, 0); },
    hold(ctx) {
      const s = aim(ctx); if (!s) return;
      // ghost ring on the surface (glows, this frame)
      colorOf(ctx.def); const c = ctx.def._col, fx = ctx.spells?.fx; if (!fx) return;
      _n.copy(s.normal);
      _a.set(1, 0, 0); if (Math.abs(_n.x) > 0.9) _a.set(0, 0, 1);
      _b.crossVectors(_n, _a).normalize(); _a.crossVectors(_b, _n).normalize();
      const t = ctx.game.time.real;
      for (let i = 0; i < 16; i++) {
        const ang = i / 16 * Math.PI * 2 + t;
        _p.copy(s.point).addScaledVector(_a, Math.cos(ang) * cfg.radius).addScaledVector(_b, Math.sin(ang) * cfg.radius).addScaledVector(_n, 0.05);
        fx.glows.add(_p.x, _p.y, _p.z, 0.05, c.r, c.g, c.b, 0.6, 0.3);
      }
    },
    release(ctx) {
      if (ctx.cancelled) return;
      const s = aim(ctx);
      if (!s) { ctx.fizzle('target'); return; }
      if (!ctx.commit()) { ctx.fizzle('mana'); return; }
      _p.copy(s.point); _n.copy(s.normal);
      ctx.haptic(0.7, 60);
      ctx.cast(_p, _n, 1, null);
    },
    update(ctx, dt) { heldPose(ctx, dt); },
    execute(ctx, pl) {
      const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
      colorOf(ctx.def);
      const hex = ctx.def._col.getHex();
      const e = ars.entities.spawn(ctx, {
        key: `${ctx.def.id}:rune`, cap: cfg.max, life: cfg.life, pos: pl.origin,
        data: { normal: pl.dir.clone(), armedAt: g.time.now + 0.4, rune: g.vfx?.runeCircle?.(_p.copy(pl.origin).addScaledVector(pl.dir, 0.04), pl.dir, cfg.radius, cfg.life, hex) || null },
        update: (en, dt) => runeStep(en, dt, cfg, who),
        end: (en) => { en.data.rune?.kill?.(); },
      });
      g.audio?.play?.('build_place', pl.origin, { volume: 0.7, pitch: 1.3 });
      burst(g, 'magicSparkle', pl.origin, 0.5, pl.dir, ctx.def._col);
      if (e) cfg.onPlace?.(e.ctx, e);
    },
  };
}
function runeStep(e, dt, cfg, who) {
  const g = e.ctx.game, now = g.time.now;
  cfg.onUpdate?.(e.ctx, e, dt);
  if (now < e.data.armedAt) return true;
  _victims.length = 0;
  const list = kit.combatantsCopy(g);
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (!c.alive) continue;
    const self = c === e.owner;
    if (self ? !who.owner : g.isHostile(e.owner, c) ? !who.hostiles : !who.friends) continue;
    const r = cfg.radius + (c.radius || 0.4) * 0.5;
    if (c.position.distanceTo(e.pos) > r && (c.center ? c.center.distanceTo(e.pos) > r : true)) continue;
    _victims.push(c);
  }
  let pieces = 0;
  if (who.pieces && g.pieces?.forEachInSphere) g.pieces.forEachInSphere(e.pos, cfg.radius, (pc) => { if (!pc.static) pieces++; });
  if (!_victims.length && !pieces) return true;
  e.data.armedAt = now + cfg.rearm;
  try { cfg.onTrigger?.(e.ctx, e, _victims, pieces); } catch (err) { g.reportError(`${e.key}.onTrigger`, err); }
  return true;
}

// =====================================================================================================
// CHARM
// =====================================================================================================
/**
 * Charm: passive buff while equipped (on either or both hands; removed when no hand holds it) and/or an
 * activated buff (press; def costMode 'press' pays cost + cooldown on press; replicated via ctx.cast).
 * Options: passive (buff options, duration forced to Infinity), active (buff options with duration),
 * gesture(ctx) -> bool (VR-only activation condition, e.g. hand above the head; desktop always passes).
 * Callbacks: onActivate(ctx, buff) (execute side).
 */
export function charm(o = {}) {
  const cfg = { ...o };
  const pid = (ctx) => `${ctx.def.id}:passive`;
  return {
    equip(ctx) {
      if (!cfg.passive) return;
      const ars = arsenalOf(ctx.game); if (!ars) return;
      const b = ars.buffs.get(ctx.owner, pid(ctx)) || ars.buffs.add(ctx.owner, pid(ctx), { ...cfg.passive, duration: Infinity, data: { sides: new Set() } });
      b?.data?.sides?.add(ctx.side);
    },
    unequip(ctx) {
      heldPose(ctx, 0);
      if (!cfg.passive) return;
      const ars = arsenalOf(ctx.game), b = ars?.buffs.get(ctx.owner, pid(ctx));
      if (!b) return;
      b.data.sides?.delete(ctx.side);
      if (!b.data.sides || b.data.sides.size === 0) b.end('removed');
    },
    press(ctx) {
      if (!cfg.active) return;
      if (cfg.gesture && tracked(ctx) && !cfg.gesture(ctx)) { ctx.fizzle('gesture'); return; }
      ctx.haptic(0.6, 60);
      ctx.cast(ctx.hand.pos, ctx.hand.aimDir, 1, null);
    },
    update(ctx, dt) {
      // re-apply the passive after death / respawn / mode change cleared it
      if (cfg.passive && ready(ctx, 'passive', 0.5)) {
        const ars = arsenalOf(ctx.game);
        if (ars && ctx.owner.alive !== false && !ars.buffs.has(ctx.owner, pid(ctx))) this.equip(ctx);
      }
      heldPose(ctx, dt);
    },
    execute(ctx, pl) {
      if (!cfg.active) return;
      const ars = arsenalOf(ctx.game); if (!ars) return;
      const b = ars.buffs.add(ctx.owner, ctx.def.id, { color: ctx.def.color, ...cfg.active });
      ctx.game.audio?.play?.('magic_generic', pl.origin, { volume: 0.6, pitch: 1.2 });
      burst(ctx.game, 'healAura', ctx.owner.position || pl.origin, 0.8, null, colorOf(ctx.def));
      cfg.onActivate?.(ctx, b);
    },
  };
}

// =====================================================================================================
// CHANNEL (spells)
// =====================================================================================================
/**
 * Held channel (def costMode 'channel': def.cost is per second). Ticks at a fixed rate while held.
 * Options: interval 0.1, sound (loop name, e.g. 'fire_loop'), volume 0.6, pitch(ctx) -> playback rate.
 * Callbacks: onStart(ctx) onTick(ctx) onFrame(ctx, dt) onEnd(ctx) (also on cancel / starve / unequip).
 * Effects others must see: call kit helpers (auto-broadcast) or ctx.cast from onTick.
 */
export function channel(o = {}) {
  const cfg = { interval: 0.1, volume: 0.6, ...o };
  const stop = (ctx) => {
    const st = ctx.state;
    if (st.loop) { st.loop.stop?.(0.15); st.loop = null; }
    if (st.channeling) { st.channeling = false; st.charge = 0; cfg.onEnd?.(ctx); }
  };
  return {
    unequip(ctx) { stop(ctx); heldPose(ctx, 0); },
    cancel: stop,
    press(ctx) {
      const st = ctx.state;
      st.channeling = true; resetTicks(ctx, 'ch');
      if (cfg.sound) st.loop = ctx.sound(cfg.sound, null, { loop: true, volume: cfg.volume }) || null;
      cfg.onStart?.(ctx);
    },
    hold(ctx, dt) {
      const st = ctx.state; if (!st.channeling) return;
      st.charge = Math.min(1, ctx.t / 0.5);
      const n = ticks(ctx, 'ch', cfg.interval, dt);
      for (let i = 0; i < n; i++) cfg.onTick?.(ctx);
      cfg.onFrame?.(ctx, dt);
      if (st.loop) { st.loop.setPosition?.(ctx.hand.pos); if (cfg.pitch) st.loop.setPitch?.(cfg.pitch(ctx)); }
    },
    release: stop,
    update(ctx, dt) { heldPose(ctx, dt); },
  };
}

export { desktop };
