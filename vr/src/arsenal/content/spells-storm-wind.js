// Storm + wind spells (see docs/ARSENAL-IMPL.md):
//   thunder_stake      雷杭   thrown lightning-rod bolt; plants a stake that discharges (wider on water / wet ground)
//   storm_pearl        雷珠   channel: a kite-steered ball lightning that zaps nearby hostiles, release = detonate
//   thundercloud_call  招雷雲 toss a cloud into the sky: rain (wet, extinguish) + telegraphed lightning strikes
//   storm_mantle       雷纏い chest thump: 12 s buff, arcs swat projectiles, thrown telekinesis debris is charged
//   rising_gale        昇風   scoop up a column of rising air: owner / allies / AI ride up, debris floats, fire embers
//   gale_piercer       風穿ち punch an invisible air slug that blows through up to 3 walls
//   wind_beckon        風招き sweep the arm: world wind turns that way for 14 s (fire spreads, shots bend)
//   whirl_basket       風籠   channel: a pocket cyclone catches projectiles + debris, release throws them all back
import * as THREE from 'three';
import {
  kit, makeModel, desktop, tracked, isLocalPlayer, motion, arsenalOf, aimSurface, groundAt, headOf, lookDir,
  forEachCombatant, forEachAlongSegment, hurt, shove, burst, glow, line, show, heldPose, kick, gripPoint,
  throwVelocity, thrusting, hapticPulse, clamp, clamp01,
} from '../lib/index.js';

const _p = new THREE.Vector3(), _d = new THREE.Vector3(), _v = new THREE.Vector3(), _a = new THREE.Vector3();
const _b = new THREE.Vector3(), _c = new THREE.Vector3(), _h = new THREE.Vector3(), _t = new THREE.Vector3();
const _up = new THREE.Vector3(0, 1, 0);
const _lv = { x: 0, y: 0, z: 0 };

const COL = {
  stake: new THREE.Color('#b9a6ff'), pearl: new THREE.Color('#d6c8ff'), cloud: new THREE.Color('#9f96d8'),
  mantle: new THREE.Color('#c2b0ff'), gale: new THREE.Color('#cdf5e0'), wind: new THREE.Color('#bff0d8'),
  basket: new THREE.Color('#d2f7e8'), white: new THREE.Color('#f2eeff'),
};
const HEX = { stake: 0xb9a6ff, pearl: 0xd6c8ff, cloud: 0x9f96d8, mantle: 0xc2b0ff, gale: 0xcdf5e0, wind: 0xbff0d8, basket: 0xd2f7e8 };

/** Deterministic pseudo random 0..1 from a seed and a counter (same on every peer). */
function hash01(seed, n) { const x = Math.sin(seed * 12.9898 + n * 78.233) * 43758.5453; return x - Math.floor(x); }
/** Ground point the caster aims at (desktop: crosshair). Writes out; false if nothing in range. */
function groundTarget(ctx, range, out) {
  const s = aimSurface(ctx, range, kit.Q.ground);
  if (!s) return false;
  out.copy(s.point);
  out.y = groundAt(ctx.game, out, 1.0, 6);
  return Number.isFinite(out.y);
}
/** Is the terrain soaked (water or wet > 0.5) at pos? */
function soaked(g, pos) {
  const t = g.terrain; if (!t) return false;
  if (t.isWater?.(pos.x, pos.z)) return true;
  const i = t.indexAt ? t.indexAt(pos.x, pos.z) : -1;
  return i >= 0 && !!t.wet && t.wet[i] > 0.5;
}
function hostileProj(g, owner, p) {
  if (!p.alive || p.parked || p.owner === owner) return false;
  return !p.owner || !owner || g.isHostile(owner, p.owner);
}
/**
 * Electric discharge without worldFX.shock's piece impulse / ignition (those knock structures loose on every tick):
 * hostiles within r take dmg (wet ×1.6 via worldFX), standing in water ×1.5, and water conducts to 3 r when the
 * point is in water. Authority aware (kit.hurt). Returns the reused hit list.
 */
const _zapHits = [];
let _zapF = null, _zapPos = null, _zapR = 0, _zapW = false, _zapD = 0;
const _zapAreaCb = (c, p, dist) => {
  const t = _zapF.game.terrain;
  const cWet = !!(t && t.isWater?.(c.position.x, c.position.z) && c.position.y < (t.waterLevel ?? -1e9) + 0.4);
  if (dist > _zapR + (c.radius || 0.4) && !(_zapW && cWet)) return;
  hurt(_zapF, c, _zapD * (cWet ? 1.5 : 1), 'shock', p, null);
  if (_zapHits.length < 8) _zapHits.push(c);
};
function zapArea(fctx, pos, r, dmg) {
  const t = fctx.game.terrain;
  _zapHits.length = 0;
  _zapF = fctx; _zapPos = pos; _zapR = r; _zapD = dmg;
  _zapW = !!(t && t.isWater?.(pos.x, pos.z) && pos.y < (t.waterLevel ?? -1e9) + 0.6);
  forEachCombatant(fctx, pos, _zapW ? r * 3 : r, _zapAreaCb);
  _zapF = null; _zapPos = null;
  if (_zapW) burst(fctx.game, 'shockHit', pos, 1.5);
  return _zapHits;
}
const SPARK_P = { dir: new THREE.Vector3(0, 1, 0), spread: 1, speed: [0.4, 1.6], size: [0.015, 0.035], life: [0.1, 0.25], color: 0xe4dcff };
const loopAt = (g, name, pos, volume, pitch) => g.audio?.play?.(name, pos, { loop: true, volume, pitch }) || null;
/** Pre-render procedural sounds on equip (outside the frame loop) so the first cast does not hitch.
 *  Uses Audio's private renderer (lib request: a public audio.preload(names)). */
function warm(ctx, names) {
  const a = ctx.game.audio; if (!a) return;
  for (const n of names) { try { if (a._ensureRaw) a._ensureRaw(n); a._ensureBuffers?.(n); } catch (e) { /* optional */ } }
}
const stopLoop = (h) => { try { h?.stop?.(0.2); } catch (e) { /* ignore */ } };

// ===================================================================================================== thunder_stake
// Deviations: discharge tick 6 shock dmg (spec 8) so a target standing in the field for the whole 6 s takes about
// 50 instead of 70; the arc between two stakes ticks with the discharge (every 0.7 s, 6 dmg). Throw speed =
// max(20, hand speed × 2.2) (desktop: 22 + mouse flick). Sounds 'lightning' (thunder_small / zap n/a).
// The stake follows an impaled combatant until it dies. End pop: radius 3, 8 dmg.
const STAKE = { life: 6, tick: 0.7, R: 5, Rwet: 9, dmg: 6, arc: 14, arcDmg: 6, hit: 16 };
let _arcCtx = null;
const _arcHit = (c, p) => { hurt(_arcCtx, c, STAKE.arcDmg, 'shock', p, null); burst(_arcCtx.game, 'shockHit', p, 0.4); };

function stakePlant(fctx, point, target) {
  const ars = arsenalOf(fctx.game); if (!ars) return;
  ars.entities.spawn(fctx, {
    key: 'thunder_stake', cap: 2, life: STAKE.life, pos: point,
    data: { target: target || null, tickT: 0.25, n: 0, id: fctx.game.time.now, wet: soaked(fctx.game, point) },
    update: stakeStep,
    end(e, reason) {
      if (reason === 'clear') return;
      const g = e.ctx.game;
      zapArea(e.ctx, e.pos, 3, 8);
      g.pieces?.applyImpulseSphere?.(e.pos, 2, 3, { owner: e.owner, up: 0.4, breakStatic: false });
      burst(g, 'shockHit', e.pos, 1.2); g.vfx?.flash?.(e.pos, HEX.stake, 2, 0.2);
      g.vfx?.ring?.(e.pos, null, { color: HEX.stake, radius: 3, life: 0.4 });
      g.audio?.play?.('lightning', e.pos, { volume: 0.7, pitch: 1.3 });
    },
  });
  fctx.game.audio?.play?.('lightning', point, { volume: 0.9, pitch: 0.9 });
  burst(fctx.game, 'shockHit', point, 1.0);
}
function stakeStep(e, dt) {
  const g = e.ctx.game, d = e.data;
  if (d.target) { if (d.target.alive) kit.aimPointOf(d.target, e.pos); else d.target = null; }
  // planted stake: glowing rod + crackle
  _a.copy(e.pos).addScaledVector(_up, 0.55);
  line(e.ctx, e.pos, _a, COL.stake, 0.03, 0.9);
  glow(e.ctx, _a, 0.25 + 0.1 * Math.sin(e.age * 25), COL.stake, 0.8, 0.6);
  if (Math.random() < dt * 12) g.particles?.emit?.('spark', _a, 1, SPARK_P);
  d.tickT -= dt;
  if (d.tickT > 0) return true;
  d.tickT += STAKE.tick; d.n++;
  d.wet = soaked(g, e.pos);
  const R = d.wet ? STAKE.Rwet : STAKE.R;
  const hits = zapArea(e.ctx, e.pos, R, STAKE.dmg);
  if (hits) {
    for (let i = 0; i < hits.length && i < 6; i++) {
      const c = hits[i]; kit.aimPointOf(c, _b);
      g.vfx?.beam?.(_a, _b, { color: HEX.stake, width: 0.05, life: 0.14, jagged: true });
      burst(g, 'shockHit', _b, 0.5);
    }
  }
  g.vfx?.ring?.(_c.copy(e.pos).addScaledVector(_up, 0.08), null, { color: HEX.stake, radius: R, life: 0.35, width: 0.06 });
  g.vfx?.light?.(_a, HEX.stake, 18, 0.25);
  g.audio?.play?.('lightning', e.pos, { volume: 0.3, pitch: 1.9 });
  // arc to the owner's other stake (the older one draws it)
  const list = arsenalOf(g)?.entities.list;
  if (list) {
    for (let i = 0; i < list.length; i++) {
      const o = list[i];
      if (o === e || !o.alive || o.key !== 'thunder_stake' || o.owner !== e.owner || o.data.id < d.id) continue;
      if (o.pos.distanceTo(e.pos) > STAKE.arc) continue;
      _c.copy(o.pos).addScaledVector(_up, 0.55);
      g.vfx?.beam?.(_a, _c, { color: HEX.stake, width: 0.09, life: 0.3, jagged: true });
      _arcCtx = e.ctx; forEachAlongSegment(e.ctx, _a, _c, 0.6, _arcHit); _arcCtx = null;
    }
  }
  return true;
}

const thunderStake = {
  id: 'thunder_stake',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['lightning', 'charge_loop', 'tk_throw', 'explosion_small']);  show(ctx, 0.8); },
  unequip(ctx) { ctx.state.holding = false; show(ctx, 1); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.holding = false; ctx.state.charge = 0; },
  press(ctx) { ctx.state.holding = true; ctx.state.conj = 0; ctx.sound('charge_loop', ctx.hand.pos, { volume: 0.25, pitch: 2 }); },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.holding) return;
    st.conj = Math.min(1, (st.conj || 0) + dt / 0.2);
    st.charge = st.conj;
    if (Math.random() < dt * 25) { gripPoint(ctx, 0, 0, -0.25 - Math.random() * 0.2, _p); ctx.game.particles?.emit?.('spark', _p, 1, SPARK_P); }
    hapticPulse(ctx, 'crk', 0.09, 0.12, 10);
  },
  release(ctx) {
    const st = ctx.state;
    if (!st.holding) return;
    st.holding = false; st.charge = 0;
    if (ctx.cancelled) return;
    let speed = throwVelocity(ctx, _d, 22, 2.2, 36);
    if (tracked(ctx)) speed = Math.max(20, speed);
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    gripPoint(ctx, 0, 0, -0.2, _p);
    kick(ctx, 0.04, 0.4, 0.6, 50);
    ctx.sound('tk_throw', _p, { volume: 0.7, pitch: 1.3 });
    ctx.cast(_p, _d, speed, null);
  },
  update(ctx, dt) {
    const st = ctx.state, cd = (ctx.caster?.cooldowns?.[ctx.side] ?? 0) > 0;
    show(ctx, st.holding ? 0.5 + 0.5 * (st.conj || 0) : cd ? 0.25 : 0.85);
    if (!cd && ctx.local && Math.random() < dt * 4) { gripPoint(ctx, 0, 0, -0.35, _p); ctx.game.particles?.emit?.('spark', _p, 1, SPARK_P); }
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, P = g.projectiles; if (!P?.spawn) return;
    const fctx = kitCtx(ctx);
    _v.copy(pl.dir).multiplyScalar(pl.power);
    const p = P.spawn('custom', pl.origin, _v, ctx.owner, {
      style: 'bolt', radius: 0.07, size: 0.32, color: '#b9a6ff', haloColor: '#efe8ff', emissive: 1, gravity: 0.4, life: 3,
      damage: STAKE.hit, dmgType: 'shock', status: { shock: 1.5 }, authority: ctx.authority !== false,
      trail: { color: '#b9a6ff', width: 0.05, core: 0.7 }, particles: { type: 'spark', rate: 30, size: [0.02, 0.04], color: '#e4dcff' },
      onHit(pp, hit) {
        if (hit.kind === 'expire') return undefined;
        stakePlant(fctx, hit.point, hit.kind === 'combatant' ? hit.target : null);
        return undefined;
      },
    });
    if (p) p.authority = ctx.authority !== false;
  },
  model: makeModel((b) => {
    b.paint('#3a3150', 0, 0.3).grip({ length: 0.12, r: 0.016, z: 0.02, wrap: '#6a5a9a', bands: 4 });
    b.paint('#b9a6ff', 0.9, 0.6).cyl(0.011, 0.014, 0.46, [0, 0, -0.27], [-Math.PI / 2, 0, 0], 4);       // violet prism rod
    b.paint('#efe8ff', 1.2, 0.6).cone(0.016, 0.07, [0, 0, -0.535], [-Math.PI / 2, 0, 0], 4);          // tip
    b.paint('#d6c8ff', 1, 0.4).torus(0.03, 0.003, [0, 0, -0.18], [0, 0.4, 0], Math.PI * 2, 16, 4)
      .torus(0.026, 0.003, [0, 0, -0.33], [0.5, -0.3, 0], Math.PI * 2, 16, 4);                         // orbiting spark rings
  }),
};
/** A kit ctx snapshot without the per-hand state (callbacks outlive the hook). */
function kitCtx(ctx) {
  return { _fx: true, game: ctx.game, spells: ctx.spells, owner: ctx.owner, def: ctx.def, side: ctx.side, caster: ctx.caster,
    hand: ctx.hand, otherHand: ctx.otherHand, authority: ctx.authority !== false, local: !!ctx.local, inExecute: true, state: {}, kit };
}

// ===================================================================================================== storm_pearl
// Deviations: zap 5 shock dmg (spec 7; wet ×1.6 via worldFX) every 0.35 s on up to 2 hostiles; the orb follows the
// caster's hand ray on every peer (entity), detonation position is replicated with the release cast. Loop sound
// 'charge_loop' pitched by orb speed, detonation 'lightning' + explosion (electric_drone / thunder_crack n/a).
const PEARL = { reach: 14, k: 6, damp: 2.6, max: 16, zap: 0.35, zapR: 4.5, zapDmg: 5, blastR: 4, blast: 26, life: 8 };
const PEARL_KEY = { left: 'storm_pearl:left', right: 'storm_pearl:right', both: 'storm_pearl:both' };
const SPAWN = { spawn: 1 }, DET = { det: 1 }, QUIET = { det: 0 };
let _zapCtx = null, _zapN = 0, _zapFrom = null;
const _zapCb = (c, p) => {
  if (_zapN >= 2) return; _zapN++;
  hurt(_zapCtx, c, PEARL.zapDmg, 'shock', p, null);
  _zapCtx.game.vfx?.beam?.(_zapFrom, p, { color: HEX.pearl, width: 0.04, life: 0.12, jagged: true });
  burst(_zapCtx.game, 'shockHit', p, 0.4);
};

function pearlStep(e, dt) {
  const g = e.ctx.game, d = e.data, h = e.ctx.hand;
  // steering target: 14 m along the caster's aim (desktop: the view)
  if (e.ctx.local && g.rig && !g.rig.isXR) _t.copy(g.rig.head).addScaledVector(g.rig.headForward, PEARL.reach);
  else if (h) _t.copy(h.aimPos).addScaledVector(h.aimDir, PEARL.reach);
  else _t.copy(e.pos);
  _a.subVectors(_t, e.pos).multiplyScalar(PEARL.k).addScaledVector(d.vel, -PEARL.damp);
  d.vel.addScaledVector(_a, dt);
  const sp = d.vel.length();
  if (sp > PEARL.max) d.vel.multiplyScalar(PEARL.max / sp);
  const step = Math.min(sp, PEARL.max) * dt;
  if (step > 1e-4) {
    _d.copy(d.vel).normalize();
    const hit = kit.raycast(g, e.pos, _d, step + 0.45, kit.Q.world, e.owner);
    if (hit) {
      e.pos.copy(hit.point).addScaledVector(hit.normal, 0.46);
      const vn = d.vel.dot(hit.normal); if (vn < 0) d.vel.addScaledVector(hit.normal, -vn);
    } else e.pos.addScaledVector(_d, step);
  }
  if (g.terrain && !g.terrain.inside(e.pos.x, e.pos.z)) return false;
  // visuals: orb glow, tether to the hand, crawling arcs, pooled light
  const pulse = 0.5 + 0.12 * Math.sin(e.age * 30);
  glow(e.ctx, e.pos, pulse, COL.pearl, 0.9, 0.75);
  glow(e.ctx, e.pos, 0.95, COL.stake, 0.25, 0.1);
  if (h) line(e.ctx, h.pos, e.pos, COL.pearl, 0.008, 0.3);
  d.arcT -= dt;
  if (d.arcT <= 0) {
    d.arcT = 0.09;
    _b.set(Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5).normalize().multiplyScalar(0.55).add(e.pos);
    g.vfx?.beam?.(e.pos, _b, { color: 0xf2eeff, width: 0.025, life: 0.08, jagged: true });
  }
  d.lightT -= dt;
  if (d.lightT <= 0) { d.lightT = 0.25; g.vfx?.light?.(e.pos, HEX.pearl, 14, 0.3); }
  if (d.loop) { d.loop.setPosition?.(e.pos); d.loop.setPitch?.(0.8 + 0.8 * Math.min(1, sp / PEARL.max)); }
  // zaps
  d.zapT -= dt;
  if (d.zapT <= 0) {
    d.zapT += PEARL.zap;
    _zapCtx = e.ctx; _zapN = 0; _zapFrom = e.pos;
    forEachCombatant(e.ctx, e.pos, PEARL.zapR, _zapCb);
    _zapCtx = null; _zapFrom = null;
  }
  // over water: the whole surface conducts
  d.waterT -= dt;
  if (d.waterT <= 0) {
    d.waterT = 1;
    const t = g.terrain;
    if (t?.isWater?.(e.pos.x, e.pos.z) && e.pos.y < (t.waterLevel ?? 0) + 2) { _h.copy(e.pos); _h.y = Math.min(_h.y, (t.waterLevel ?? 0) + 0.3); zapArea(e.ctx, _h, 6, 6); }
  }
  return true;
}

const stormPearl = {
  id: 'storm_pearl',
  costMode: 'channel',
  equip(ctx) { warm(ctx, ['lightning', 'charge_loop', 'magic_generic', 'explosion_small']);  show(ctx, 0.9); },
  unequip(ctx) { arsenalOf(ctx.game)?.entities.clear(PEARL_KEY[ctx.side], ctx.owner); show(ctx, 1); heldPose(ctx, 0); },
  press(ctx) {
    ctx.origin(_p, 0.2);
    ctx.sound('magic_generic', _p, { volume: 0.6, pitch: 1.5 });
    ctx.haptic(0.4, 40);
    ctx.cast(_p, ctx.hand.aimDir, 1, SPAWN);
  },
  hold(ctx, dt) {
    ctx.state.charge = Math.min(1, ctx.t / 1.0);
    hapticPulse(ctx, 'pearl', 0.12, 0.1, 10);
    const e = arsenalOf(ctx.game)?.entities.find(PEARL_KEY[ctx.side], ctx.owner);
    if (!e && ctx.t > 0.3) ctx.finish();
  },
  release(ctx) {
    ctx.state.charge = 0;
    const e = arsenalOf(ctx.game)?.entities.find(PEARL_KEY[ctx.side], ctx.owner);
    if (!e) return;
    ctx.cast(e.pos, ctx.hand.aimDir, 1, ctx.cancelled ? QUIET : DET);
    if (!ctx.cancelled) ctx.haptic(0.9, 80);
  },
  update(ctx, dt) {
    const e = ctx.local ? arsenalOf(ctx.game)?.entities.find(PEARL_KEY[ctx.side], ctx.owner) : null;
    show(ctx, e ? 0.45 : 0.9);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const key = PEARL_KEY[ctx.side] || PEARL_KEY.right;
    if (pl.extra?.spawn) {
      ars.entities.spawn(ctx, {
        key, cap: 1, life: PEARL.life, pos: pl.origin,
        data: { vel: new THREE.Vector3().copy(pl.dir).multiplyScalar(6), zapT: 0.2, waterT: 0.5, arcT: 0, lightT: 0, loop: loopAt(g, 'charge_loop', pl.origin, 0.4, 0.9) },
        update: pearlStep,
        end(e, reason) {
          stopLoop(e.data.loop); e.data.loop = null;
          if (reason === 'clear' || reason === 'quiet') return;
          const gg = e.ctx.game;
          kit.explode(e.ctx, e.pos, { radius: PEARL.blastR, force: 5, damage: PEARL.blast, vfx: 'shock', type: 'shock' });
          forEachCombatant(e.ctx, e.pos, PEARL.blastR, (c) => kit.stun(e.ctx, c, 0.8));
          gg.vfx?.light?.(e.pos, HEX.pearl, 50, 0.35);
          gg.audio?.play?.('lightning', e.pos, { volume: 1, pitch: 0.8 });
        },
      });
      return;
    }
    const e = ars.entities.find(key, ctx.owner);
    if (!e) return;
    e.pos.copy(pl.origin);
    e.kill(pl.extra?.det ? 'det' : 'quiet');
  },
  model: makeModel((b) => {
    b.paint('#2e2a40', 0, 0.4).torus(0.042, 0.009, [0, 0, 0.03], [0, 0, 0], Math.PI * 2, 18, 6);       // wrist band
    b.paint('#f2eeff', 1.4, 0.6).sphere(0.034, [0, 0.055, -0.06]);                                      // pearl
    b.paint('#b9a6ff', 0.9, 0.4).torus(0.05, 0.003, [0, 0.055, -0.06], [0.6, 0.3, 0], Math.PI * 2, 18, 4)
      .torus(0.05, 0.003, [0, 0.055, -0.06], [-0.5, 1.2, 0], Math.PI * 2, 18, 4);
    b.paint('#6a5a9a', 0.2, 0.5).rod([0, 0.01, -0.03], [0, 0.03, -0.05], 0.006, 0.004, 6);
  }),
};

// ===================================================================================================== thundercloud_call
// Deviations: every strike is telegraphed 0.55 s (ground marker) and deals 14 shock (≈ 22 on soaked targets via the
// worldFX wet ×1.6) so the 10 s storm is dodgeable instead of a guaranteed ~180 dmg; the target is the nearest
// hostile under the cloud (deterministic on every peer), else a seeded random ground point. VR: the upward flick
// casts; holding ≥ 0.35 s and releasing also casts (accessibility). The cloud is drawn with dark smoke particles +
// violet flicker glows (an entity has no mesh). Sounds: 'gust' loop (rain) + 'lightning' / 'earth_rumble'.
const CLOUD = { h: 10, life: 10, rain: 0.5, rainR: 6, bolt: 1.3, warn: 0.55, R: 2.2, dmg: 14, reach: 6.5 };
const SMOKE_P = { dir: new THREE.Vector3(0, 1, 0), spread: 1, speed: [0.1, 0.4], size: [2.2, 3.4], life: [1.2, 1.8], color: 0x34323f, gravity: 0, drag: 0.5 };
const RAIN_P = { dir: new THREE.Vector3(0, -1, 0), spread: 0.02, speed: [14, 17], size: [0.02, 0.035], life: [0.55, 0.7], color: 0xbfd8ff, gravity: 0.4 };

function cloudStep(e, dt) {
  const g = e.ctx.game, d = e.data, wfx = g.worldFX;
  if (wfx?.wind) { e.pos.x += wfx.wind.x * 0.3 * dt; e.pos.z += wfx.wind.z * 0.3 * dt; }
  if (g.terrain && !g.terrain.inside(e.pos.x, e.pos.z)) return false;
  // cloud body + rain
  d.puffT -= dt;
  if (d.puffT <= 0) {
    d.puffT = 0.09;
    const a = Math.random() * 6.283, r = Math.random() * 4;
    _a.set(e.pos.x + Math.cos(a) * r, e.pos.y + (Math.random() - 0.5) * 1.2, e.pos.z + Math.sin(a) * r);
    g.particles?.emit?.('smoke', _a, 1, SMOKE_P);
    if (Math.random() < 0.35) { _a.y -= 0.3; glow(e.ctx, _a, 2.2, COL.cloud, 0.5, 0.2); }
  }
  for (let i = 0; i < 2; i++) {
    const a = Math.random() * 6.283, r = Math.sqrt(Math.random()) * 5;
    _a.set(e.pos.x + Math.cos(a) * r, e.pos.y - 0.8, e.pos.z + Math.sin(a) * r);
    g.particles?.emit?.('water', _a, 1, RAIN_P);
  }
  if (d.loop) d.loop.setPosition?.(_c.set(e.pos.x, d.gy + 2, e.pos.z));
  // rain: wet + extinguish under the cloud
  d.rainT -= dt;
  if (d.rainT <= 0) {
    d.rainT += CLOUD.rain;
    _c.set(e.pos.x, e.pos.y, e.pos.z); d.gy = groundAt(g, _c, 0, CLOUD.h + 6);
    _c.y = d.gy;
    wfx?.wet?.(_c, CLOUD.rainR, e.owner);
  }
  // lightning: pick -> telegraph -> strike
  if (d.warn > 0) {
    d.warn -= dt;
    if (d.warn <= 0) cloudStrike(e);
  } else {
    d.boltT -= dt;
    if (d.boltT <= 0) { d.boltT += CLOUD.bolt; cloudPick(e); }
  }
  return true;
}
let _pickBest = 1e9, _pickPos = null, _pickCenter = null;
const _pickCb = (c, p) => {
  const dx = p.x - _pickCenter.x, dz = p.z - _pickCenter.z, dd = dx * dx + dz * dz;
  if (dd < _pickBest && dd < CLOUD.reach * CLOUD.reach) { _pickBest = dd; _pickPos.copy(c.position); }
};
function cloudPick(e) {
  const g = e.ctx.game, d = e.data;
  _pickBest = 1e9; _pickPos = d.at; _pickCenter = _c.set(e.pos.x, d.gy, e.pos.z);
  forEachCombatant(e.ctx, _c, CLOUD.h + CLOUD.reach + 2, _pickCb);
  if (_pickBest > 1e8) {
    d.n++;
    const a = hash01(d.seed, d.n) * 6.283, r = 1 + hash01(d.seed + 7, d.n) * (CLOUD.rainR - 1);
    d.at.set(e.pos.x + Math.cos(a) * r, 0, e.pos.z + Math.sin(a) * r);
  }
  d.at.y = groundAt(g, d.at, 2, CLOUD.h + 6);
  _pickPos = null; _pickCenter = null;
  if (!Number.isFinite(d.at.y)) return;
  d.warn = CLOUD.warn;
  g.vfx?.telegraph?.(d.at, CLOUD.R, CLOUD.warn, HEX.cloud);
  glow(e.ctx, e.pos, 3.5, COL.white, 0.5, 0.3);
}
function cloudStrike(e) {
  const g = e.ctx.game, d = e.data;
  _a.copy(e.pos); _a.y -= 0.8;
  g.vfx?.beam?.(_a, d.at, { color: 0xe8e0ff, width: 0.28, life: 0.3, jagged: true });
  kit.explode(e.ctx, d.at, { radius: CLOUD.R, force: 5, damage: CLOUD.dmg, crater: 0.15, vfx: 'shock', type: 'shock', sound: false });
  forEachCombatant(e.ctx, d.at, CLOUD.R, (c) => kit.stun(e.ctx, c, 0.6));
  g.vfx?.light?.(d.at, 0xd8ccff, 60, 0.3);
  g.audio?.play?.('lightning', d.at, { volume: 1, pitch: 0.7 });
  g.audio?.play?.('earth_rumble', d.at, { volume: 0.4, pitch: 1.4 });
}

const thundercloud = {
  id: 'thundercloud_call',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['lightning', 'gust', 'earth_rumble', 'whoosh', 'explosion_small']);  show(ctx, 0.9); ctx.state.tgt = ctx.state.tgt || new THREE.Vector3(); },
  unequip(ctx) { show(ctx, 1); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.charge = 0; ctx.state.done = true; },
  press(ctx) {
    const st = ctx.state; st.done = false; st.ok = false; st.tgt = st.tgt || new THREE.Vector3();
    if (groundTarget(ctx, 40, st.tgt)) st.ok = true;
    if (desktop(ctx) || !ctx.local) cloudCast(ctx);
  },
  hold(ctx) {
    const st = ctx.state; if (st.done) return;
    // keep the last ground point (the flick itself points the hand at the sky)
    if (ctx.hand.vel.y < 0.8 && groundTarget(ctx, 40, _p)) { st.tgt.copy(_p); st.ok = true; }
    st.charge = st.ok ? Math.min(1, ctx.t / 0.35) : 0.1;
    if (st.ok) g_marker(ctx, st.tgt);
    if (ctx.t > 0.08 && ctx.hand.vel.y > 1.5) cloudCast(ctx);
  },
  release(ctx) {
    const st = ctx.state; st.charge = 0;
    if (!st.done && !ctx.cancelled && tracked(ctx) && ctx.t >= 0.35) cloudCast(ctx);
    st.done = true;
  },
  update(ctx, dt) {
    const cd = (ctx.caster?.cooldowns?.[ctx.side] ?? 0) > 0;
    show(ctx, cd ? 0.35 : 0.9);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    _p.copy(pl.origin); _p.y += CLOUD.h;
    ars.entities.spawn(ctx, {
      key: 'thundercloud_call', cap: 1, life: CLOUD.life, pos: _p,
      data: { gy: pl.origin.y, seed: pl.extra?.seed ?? 1, n: 0, rainT: 0, boltT: 0.9, warn: 0, puffT: 0, at: new THREE.Vector3(),
        loop: loopAt(g, 'gust', pl.origin, 0.3, 1.7) },
      update: cloudStep,
      end(e) { stopLoop(e.data.loop); e.data.loop = null; },
    });
    burst(g, 'smokePlume', _p, 1.5, null, null, '#3a3848');
    g.audio?.play?.('lightning', _p, { volume: 0.6, pitch: 0.5 });
    g.audio?.play?.('gust', pl.origin, { volume: 0.6, pitch: 0.7 });
  },
  model: makeModel((b) => {
    b.paint('#4a4658', 0, 0.2)
      .sphere(0.045, [0, 0.07, -0.05], [1.2, 0.65, 1])
      .sphere(0.035, [0.045, 0.075, -0.03], [1.1, 0.7, 1])
      .sphere(0.034, [-0.045, 0.072, -0.06], [1.1, 0.7, 1])
      .sphere(0.03, [0.02, 0.095, -0.08], [1, 0.7, 1])
      .sphere(0.032, [-0.02, 0.1, -0.02], [1, 0.7, 1]);
    b.paint('#b9a6ff', 1.3, 0.3).sphere(0.018, [0, 0.07, -0.05]);
    b.paint('#d6c8ff', 1.0, 0.3).path([[0.0, 0.05, -0.05], [0.012, 0.03, -0.05], [-0.006, 0.015, -0.05], [0.006, -0.005, -0.05]], 0.003, 0.002, 4, false);
  }),
};
function g_marker(ctx, pos) { if (ctx.local) glow(ctx, _h.copy(pos).addScaledVector(_up, 0.15), 0.6, COL.cloud, 0.6, 0.3); }
function cloudCast(ctx) {
  const st = ctx.state;
  if (st.done) return; st.done = true;
  if (!st.ok) { ctx.fizzle('target'); return; }
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  ctx.haptic(0.7, 60);
  ctx.sound('whoosh', ctx.hand.pos, { volume: 0.6, pitch: 0.8 });
  ctx.cast(st.tgt, _up, 1, { seed: Math.floor(Math.random() * 1e6) / 1000 });
  st.charge = 0;
}

// ===================================================================================================== storm_mantle
// Deviations: VR gesture = trigger with the fist within 0.32 m of the chest (also while holding: bring the fist to
// the chest); desktop / AI: tap. The charged-debris trigger uses the piece speed measured from its position
// (no allocation), fires once its speed drops below half the peak (after a ≥ 6 m/s throw); the pop is a 2 m/s
// push (spec force 200 ÷ 100). The debris charge is detected on the caster's machine only (telekinesis holds are
// local); its damage is replicated by worldFX. Loop sound 'charge_loop' (static_buzz n/a).
const MANTLE = { dur: 12, swat: 0.4, swatR: 4, aura: 0.5, auraR: 2, auraDmg: 6, chargeT: 4, popR: 4, popDmg: 16 };
const MANTLE_ON = { mantle: 1 };
let _auraCtx = null;
const _auraCb = (c, p) => { hurt(_auraCtx, c, MANTLE.auraDmg, 'shock', p, null); burst(_auraCtx.game, 'shockHit', p, 0.3); };

function chestDist(ctx) {
  headOf(ctx, _a); lookDir(ctx, _d); _d.y = 0;
  if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1); else _d.normalize();
  _a.y -= 0.38; _a.addScaledVector(_d, 0.12);
  return _a.distanceTo(ctx.hand.pos);
}
function mantleCast(ctx) {
  const st = ctx.state; if (st.done) return; st.done = true;
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  ctx.haptic(0.9, 90);
  if (ctx.otherHand?.haptic) ctx.otherHand.haptic(0.6, 60);
  ctx.cast(ctx.owner.position || ctx.hand.pos, _up, 1, MANTLE_ON);
}
function mantleTick(b, dt) {
  const d = b.data, fx = d.fx, g = fx.game, owner = b.owner;
  if (!owner || owner.alive === false) return;
  const center = kit.aimPointOf(owner, d.center);
  // arcs over the hands (local player) or the body
  d.arcT -= dt;
  const local = owner === g.player && g.rig?.hands;
  if (local) {
    const L = g.rig.hands.left.pos, R = g.rig.hands.right.pos;
    glow(fx, L, 0.12, COL.mantle, 0.5, 0.5); glow(fx, R, 0.12, COL.mantle, 0.5, 0.5);
  }
  if (d.arcT <= 0) {
    d.arcT = 0.13;
    const src = local ? (Math.random() < 0.5 ? g.rig.hands.left.pos : g.rig.hands.right.pos) : center;
    _b.set(Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5).normalize().multiplyScalar(local ? 0.16 : 0.5).add(src);
    g.vfx?.beam?.(src, _b, { color: HEX.mantle, width: 0.018, life: 0.08, jagged: true });
  }
  d.ringT -= dt;
  if (d.ringT <= 0) { d.ringT = 0.9; g.vfx?.ring?.(_c.copy(owner.position).addScaledVector(_up, 0.05), null, { color: HEX.mantle, radius: 1.1, life: 0.5, width: 0.04 }); }
  if (d.loop) d.loop.setPosition?.(center);
  // (a) swat the nearest hostile projectile
  d.swatT -= dt;
  if (d.swatT <= 0) {
    d.swatT += MANTLE.swat;
    const list = g.projectiles?.list;
    let best = null, bd = MANTLE.swatR;
    if (list) for (let i = 0; i < list.length; i++) { const p = list[i]; if (!hostileProj(g, owner, p)) continue; const dd = p.pos.distanceTo(center); if (dd < bd) { bd = dd; best = p; } }
    if (best) {
      g.vfx?.beam?.(center, best.pos, { color: HEX.mantle, width: 0.05, life: 0.14, jagged: true });
      burst(g, 'shockHit', best.pos, 0.5);
      g.audio?.play?.('lightning', best.pos, { volume: 0.4, pitch: 2 });
      best.alive = false;
    }
  }
  // (c) aura
  d.auraT -= dt;
  if (d.auraT <= 0) { d.auraT += MANTLE.aura; _auraCtx = fx; forEachCombatant(fx, center, MANTLE.auraR, _auraCb); _auraCtx = null; }
  // (b) telekinesis debris: released pieces get charged
  const tk = g.telekinesis, cur = d.cur, prev = d.prev;
  cur.length = 0;
  if (tk?.holds) for (let i = 0; i < tk.holds.length; i++) { const h = tk.holds[i]; if (h.owner === owner && h.kind === 'piece') cur.push(h.target); }
  for (let i = 0; i < prev.length; i++) {
    const pc = prev[i];
    if (cur.indexOf(pc) >= 0 || !pc || pc.alive === false || pc.static) continue;
    let slot = null;
    for (let j = 0; j < d.charged.length; j++) if (!d.charged[j].piece) { slot = d.charged[j]; break; }
    if (!slot) continue;
    slot.piece = pc; slot.t = MANTLE.chargeT; slot.max = 0; slot.last.copy(pc.position);
    burst(g, 'shockHit', pc.position, 0.4);
  }
  d.prev = cur; d.cur = prev;
  for (let j = 0; j < d.charged.length; j++) {
    const s = d.charged[j], pc = s.piece; if (!pc) continue;
    s.t -= dt;
    if (s.t <= 0 || pc.alive === false || pc.heldBy) { s.piece = null; continue; }
    const v = dt > 0 ? pc.position.distanceTo(s.last) / dt : 0;
    s.last.copy(pc.position);
    if (v > s.max) s.max = v;
    glow(fx, pc.position, 0.35 + (pc.radius || 0.2), COL.mantle, 0.6, 0.4);
    if (Math.random() < dt * 20) g.particles?.emit?.('spark', pc.position, 1, SPARK_P);
    if (s.max > 6 && v < s.max * 0.5) {
      zapArea(fx, pc.position, MANTLE.popR, MANTLE.popDmg);
      g.worldFX?.impulse?.(pc.position, 3, 2, { owner, damage: 0 });
      burst(g, 'shockHit', pc.position, 1.2);
      g.vfx?.ring?.(pc.position, null, { color: HEX.mantle, radius: MANTLE.popR, life: 0.35 });
      g.vfx?.light?.(pc.position, HEX.mantle, 35, 0.3);
      g.audio?.play?.('lightning', pc.position, { volume: 0.9, pitch: 1.3 });
      s.piece = null;
    }
  }
}

const stormMantle = {
  id: 'storm_mantle',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['lightning', 'charge_loop', 'punch']);  show(ctx, 1); },
  unequip(ctx) { show(ctx, 1); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.done = true; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state; st.done = false;
    if (desktop(ctx) || !ctx.local || chestDist(ctx) < 0.32) mantleCast(ctx);
  },
  hold(ctx) {
    const st = ctx.state; if (st.done) return;
    const dd = chestDist(ctx);
    st.charge = clamp01(1 - (dd - 0.32) / 0.5);
    if (dd < 0.32) mantleCast(ctx);
  },
  release(ctx) { ctx.state.charge = 0; ctx.state.done = true; },
  update(ctx, dt) {
    const on = ctx.local && arsenalOf(ctx.game)?.buffs.has(ctx.owner, 'storm_mantle');
    if (on && Math.random() < dt * 10) { gripPoint(ctx, (Math.random() - 0.5) * 0.08, 0.03, 0.04, _p); ctx.game.particles?.emit?.('spark', _p, 1, SPARK_P); }
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const fx = kitCtx(ctx);
    const charged = [];
    for (let i = 0; i < 6; i++) charged.push({ piece: null, t: 0, max: 0, last: new THREE.Vector3() });
    ars.buffs.add(ctx.owner, 'storm_mantle', {
      duration: MANTLE.dur, stack: 'replace', color: '#c2b0ff',
      data: { fx, center: new THREE.Vector3(), arcT: 0, ringT: 0, swatT: 0.1, auraT: 0.25, cur: [], prev: [], charged,
        loop: loopAt(g, 'charge_loop', pl.origin, 0.22, 1.7) },
      tick: mantleTick,
      onEnd(b) { stopLoop(b.data.loop); b.data.loop = null; },
    });
    _p.copy(pl.origin).addScaledVector(_up, 1);
    burst(g, 'shockHit', _p, 1.2);
    g.vfx?.ring?.(_c.copy(pl.origin).addScaledVector(_up, 0.05), null, { color: HEX.mantle, radius: 2.5, life: 0.5 });
    g.audio?.play?.('lightning', _p, { volume: 0.8, pitch: 1.5 });
    g.audio?.play?.('punch', _p, { volume: 0.6, pitch: 0.8 });
  },
  model: makeModel((b) => {
    b.paint('#2f2a44', 0, 0.5).cyl(0.047, 0.042, 0.11, [0, 0, 0.07], [Math.PI / 2, 0, 0], 10, true);     // bracer
    b.paint('#6a5a9a', 0.2, 0.6).torus(0.047, 0.005, [0, 0, 0.02], [0, 0, 0], Math.PI * 2, 18, 5)
      .torus(0.044, 0.005, [0, 0, 0.12], [0, 0, 0], Math.PI * 2, 18, 5);
    b.paint('#c2b0ff', 1.2, 0.5).path([[0, 0.05, 0.11], [0.012, 0.05, 0.085], [-0.01, 0.051, 0.065], [0.012, 0.05, 0.045], [0, 0.05, 0.025]], 0.004, 0.003, 4, false);
    b.paint('#c2b0ff', 1.0, 0.5).sphere(0.008, [0.03, 0.035, 0.05]).sphere(0.008, [-0.03, 0.035, 0.09]);
  }),
};

// ===================================================================================================== rising_gale
// Deviations: the local player rides through the motion API (setVelocity toward 4.5 m/s, easing to a hover near
// the top, fall-damage immunity 4 s after leaving) instead of applyImpulse kicks; AI actors get the spec's
// discrete up-kicks (mass × 4.5 every 0.1 s); hostile human players are pushed out once (4 m/s). VR: the
// palm-up scoop casts; holding ≥ 0.35 s and releasing also casts. Debris lift 1.2 m/s per 0.1 s in two spheres.
// Loop sound 'gust' (wind_column n/a).
const GALE = { R: 2.6, H: 14, life: 12, ride: 4.5, tick: 0.1 };
const DUST_P = { dir: new THREE.Vector3(0, 1, 0), spread: 0.15, speed: [4, 6], size: [0.04, 0.09], life: [1.6, 2.4], color: 0xdff5e8, drag: 0.2 };
const EMBER_P = { dir: new THREE.Vector3(0, 1, 0), spread: 0.35, speed: [6, 9], size: [0.03, 0.05], life: [1.2, 2] };

function galeStep(e, dt) {
  const g = e.ctx.game, d = e.data, base = e.pos, now = g.time.now;
  const top = base.y + GALE.H;
  // local player (every peer moves its own)
  const pl = g.player;
  if (pl && pl.alive) {
    const dx = pl.position.x - base.x, dz = pl.position.z - base.z, hd = Math.hypot(dx, dz);
    if (hd < GALE.R && pl.position.y > base.y - 1 && pl.position.y < top) {
      const friendly = pl === e.owner || !g.isHostile(e.owner, pl);
      if (friendly) {
        const target = GALE.ride * clamp((top - 1 - pl.position.y) / 2.5, -0.5, 1);
        const vy = pl.vy ?? 0;
        pl.setVelocity?.(null, vy + (target - vy) * Math.min(1, 6 * dt) + 9.81 * dt, null);
        pl.noFallDamageUntil = Math.max(pl.noFallDamageUntil ?? -1, now + 4);
      } else if (!d.pushed) {
        d.pushed = true;
        if (hd > 1e-3) _a.set(dx / hd * 4, 0, dz / hd * 4); else _a.set(4, 0, 0);
        pl.addVelocity?.(_a);
      }
    }
  }
  d.tickT -= dt;
  if (d.tickT <= 0) {
    d.tickT += GALE.tick; d.n++;
    // AI actors ride on discrete up-kicks (authority side)
    if (e.ctx.authority) {
      const list = kit.combatantsCopy(g, d.combat);
      for (let i = 0; i < list.length; i++) {
        const c = list[i];
        if (!c.alive || c.kind !== 'actor') continue;
        const hd = Math.hypot(c.position.x - base.x, c.position.z - base.z);
        if (hd > GALE.R || c.position.y < base.y - 1 || c.position.y > top) continue;
        const k = c.position.y > top - 2 ? 0.3 : 1;
        _a.set(0, (c.mass || 80) * GALE.ride * k, 0);
        c.applyImpulse?.(_a);
      }
    }
    // debris floats up (alternating low / high sphere)
    _b.copy(base); _b.y += d.n % 2 ? 1.5 : 5;
    g.pieces?.applyImpulseSphere?.(_b, GALE.R, 1.2, { dir: _up, coneCos: -1, up: 1, owner: e.owner, breakStatic: false });
    if (d.n % 5 === 0) g.grass?.push?.(base, GALE.R + 1, 0.5);
    // a fire at the base becomes an ember fountain
    if (d.n % 5 === 0 && (g.fire?.intensityAt?.(base.x, base.z) ?? 0) > 0.3) {
      const a = hash01(d.seed, d.n) * 6.283, r = 2 + hash01(d.seed + 3, d.n) * 5;
      _c.set(base.x + Math.cos(a) * r, base.y, base.z + Math.sin(a) * r);
      g.fire?.ignite?.(_c, 1, 0.6, e.owner);
      g.particles?.emit?.('ember', _b.copy(base).addScaledVector(_up, 1), 10, EMBER_P);
    }
  }
  // visuals: helix of dust, climbing rings
  const a = e.age * 5;
  for (let i = 0; i < 2; i++) {
    const aa = a + i * Math.PI;
    _c.set(base.x + Math.cos(aa) * GALE.R * 0.8, base.y + 0.2 + Math.random() * 1.5, base.z + Math.sin(aa) * GALE.R * 0.8);
    g.particles?.emit?.('dust', _c, 1, DUST_P);
  }
  d.ringT -= dt;
  if (d.ringT <= 0) {
    d.ringT = 0.4; d.ri = (d.ri + 1) % 6;
    _c.copy(base); _c.y += 0.5 + d.ri * 2.4;
    g.vfx?.ring?.(_c, _up, { color: HEX.gale, radius: GALE.R, life: 0.6, width: 0.05 });
    if (d.ri === 0) burst(g, 'leafBurst', _b.copy(base).addScaledVector(_up, 0.5), 0.6, _up);
  }
  return true;
}

function galeCast(ctx) {
  const st = ctx.state;
  if (st.done) return; st.done = true;
  if (!st.ok) { ctx.fizzle('target'); return; }
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  ctx.haptic(0.7, 60);
  ctx.cast(st.tgt, _up, 1, { seed: Math.floor(Math.random() * 1e6) / 1000 });
  st.charge = 0;
}
const risingGale = {
  id: 'rising_gale',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['gust']);  show(ctx, 0.9); ctx.state.tgt = ctx.state.tgt || new THREE.Vector3(); },
  unequip(ctx) { show(ctx, 1); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.charge = 0; ctx.state.done = true; },
  press(ctx) {
    const st = ctx.state; st.done = false; st.ok = false; st.tgt = st.tgt || new THREE.Vector3();
    if (groundTarget(ctx, 30, st.tgt)) st.ok = true;
    if (desktop(ctx) || !ctx.local) galeCast(ctx);
  },
  hold(ctx) {
    const st = ctx.state; if (st.done) return;
    if (ctx.hand.vel.y < 0.8 && groundTarget(ctx, 30, _p)) { st.tgt.copy(_p); st.ok = true; }
    st.charge = st.ok ? Math.min(1, ctx.t / 0.35) : 0.1;
    if (st.ok && ctx.local) { glow(ctx, _h.copy(st.tgt).addScaledVector(_up, 0.2), 0.8, COL.gale, 0.5, 0.2); }
    if (ctx.t > 0.08 && ctx.hand.vel.y > 1.2) galeCast(ctx);
  },
  release(ctx) {
    const st = ctx.state; st.charge = 0;
    if (!st.done && !ctx.cancelled && tracked(ctx) && ctx.t >= 0.35) galeCast(ctx);
    st.done = true;
  },
  update(ctx, dt) {
    const cd = (ctx.caster?.cooldowns?.[ctx.side] ?? 0) > 0;
    show(ctx, cd ? 0.4 : 0.9);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    ars.entities.spawn(ctx, {
      key: 'rising_gale', cap: 2, life: GALE.life, pos: pl.origin,
      data: { seed: pl.extra?.seed ?? 1, n: 0, tickT: 0, ringT: 0, ri: 0, pushed: false, combat: [], loop: loopAt(g, 'gust', pl.origin, 0.35, 0.8) },
      update: galeStep,
      end(e) { stopLoop(e.data.loop); e.data.loop = null; },
    });
    burst(g, 'dustPuff', pl.origin, 1.2, _up);
    burst(g, 'swirl', _p.copy(pl.origin).addScaledVector(_up, 1), 1, _up, '#cdf5e0');
    g.vfx?.ring?.(_c.copy(pl.origin).addScaledVector(_up, 0.1), null, { color: HEX.gale, radius: GALE.R, life: 0.5 });
    g.audio?.play?.('gust', pl.origin, { volume: 0.9, pitch: 0.7 });
  },
  model: makeModel((b) => {
    b.paint('#3c6a58', 0, 0.3).cyl(0.03, 0.022, 0.02, [0, 0.005, -0.03], [0, 0, 0], 12);               // palm disc
    const pts = [];
    for (let i = 0; i <= 14; i++) { const a = i * 0.75, r = 0.028 - i * 0.0012; pts.push([Math.cos(a) * r, 0.02 + i * 0.008, -0.03 + Math.sin(a) * r]); }
    b.paint('#cdf5e0', 0.9, 0.4).path(pts, 0.005, 0.002, 5, false);                                       // rising spiral
    b.paint('#e8fff4', 1.0, 0.3).sphere(0.008, [0, 0.14, -0.03]);
  }),
};

// ===================================================================================================== gale_piercer
// Deviations: impulse 14 × p m/s at each wall contact (spec 1400 ÷ 100), pieces only (combatants along the slug get
// 22 × p impact dmg + a 9 × p m/s shove once); damage capped by p ≤ 1.6 (max 35). The slug is a stepped
// physics.sphereCast (r 0.6) that skips 1 m past each contact. Desktop: hold 0..1 s = power 0.5..1.6; AI: press.
// Sounds 'gust' + 'punch' + 'stone_break' (air_cannon n/a).
const PIERCE = { range: 24, r: 0.6, contacts: 3, dmg: 22, shove: 9, imp: 14 };
let _pierceCtx = null, _pierceP = 1, _pierceDir = null;
const _pierceCb = (c, p) => { hurt(_pierceCtx, c, PIERCE.dmg * _pierceP, 'impact', p, _pierceDir); shove(_pierceCtx, c, _pierceDir, PIERCE.shove * _pierceP, 0.25); burst(_pierceCtx.game, 'dustPuff', p, 0.5, _pierceDir); };

function pierceFire(ctx, p) {
  const st = ctx.state; if (st.done) return; st.done = true;
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  ctx.origin(_p, 0.2); ctx.aim(_d, 3);
  kick(ctx, 0.05, 0.25, 0.4 + 0.4 * clamp01((p - 0.5) / 1.1), 60);
  st.charge = 0;
  ctx.cast(_p, _d, clamp(p, 0.5, 1.6), null);
}
const galePiercer = {
  id: 'gale_piercer',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['gust', 'punch', 'stone_break']);  show(ctx, 1); },
  unequip(ctx) { show(ctx, 1); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.done = true; ctx.state.charge = 0; },
  press(ctx) {
    ctx.state.done = false;
    if (!ctx.local) pierceFire(ctx, 1);
  },
  hold(ctx) {
    const st = ctx.state; if (st.done) return;
    if (desktop(ctx)) { st.charge = clamp01(ctx.t / 1.0); hapticPulse(ctx, 'gp', 0.15, 0.1, 10); return; }
    st.charge = Math.min(1, ctx.t / 0.3);
    if (ctx.t > 0.05 && thrusting(ctx, 2.5)) pierceFire(ctx, ctx.hand.vel.dot(ctx.hand.aimDir) / 5);
  },
  release(ctx) {
    const st = ctx.state;
    if (!st.done && !ctx.cancelled && desktop(ctx)) pierceFire(ctx, 0.5 + 1.1 * clamp01(ctx.t / 1.0));
    st.done = true; st.charge = 0;
  },
  update(ctx, dt) {
    const cd = (ctx.caster?.cooldowns?.[ctx.side] ?? 0) > 0;
    if (ctx.local && ctx.active && !ctx.state.done && Math.random() < dt * 20) { gripPoint(ctx, 0, 0, -0.1, _a); ctx.game.particles?.emit?.('dust', _a, 1, DUST_P); }
    show(ctx, cd ? 0.8 : 1);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, dir = _d.copy(pl.dir).normalize(), p0 = pl.power;
    const ph = g.physics;
    _a.copy(pl.origin);
    let left = PIERCE.range, pw = p0, n = 0;
    _b.copy(pl.origin).addScaledVector(dir, left);           // end of the slug
    while (left > 0.2 && n < PIERCE.contacts && pw > 0) {
      let hit = null;
      try { hit = ph?.world && ph.sphereCast ? ph.sphereCast(_a, dir, PIERCE.r, left, kit.Q.world, null) : null; } catch (e) { hit = null; }
      if (!hit) hit = kit.raycast(g, _a, dir, left, kit.Q.world, ctx.owner);
      if (!hit) break;
      n++;
      const dist = Math.max(0, hit.distance);
      _c.copy(_a).addScaledVector(dir, dist);
      g.pieces?.applyImpulseSphere?.(_c, 1.5, PIERCE.imp * pw, { dir, coneCos: 0.5, up: 0.1, owner: ctx.owner, damage: PIERCE.dmg * pw, breakStatic: true });
      g.grass?.push?.(_c, 1.5, 0.6);
      burst(g, 'dustPuff', _c, 0.9, dir);
      _h.copy(_c).addScaledVector(dir, 1.0);
      burst(g, 'stoneChips', _h, 0.8, dir);
      g.audio?.play?.('stone_break', _c, { volume: 0.7 * pw, pitch: 0.8 });
      pw -= 0.5;
      _a.copy(_c).addScaledVector(dir, 1.0);
      left -= dist + 1.0;
      if (pw <= 0) _b.copy(_c);
    }
    // the slug's path: knock hostiles flying, bend projectiles, ring puffs every 3 m
    const len = pl.origin.distanceTo(_b);
    _pierceCtx = ctx; _pierceP = p0; _pierceDir = dir;
    forEachAlongSegment(ctx, pl.origin, _b, 0.7, _pierceCb);
    _pierceCtx = null; _pierceDir = null;
    for (let s = 3; s <= len; s += 3) {
      _c.copy(pl.origin).addScaledVector(dir, s);
      g.vfx?.ring?.(_c, dir, { color: HEX.gale, radius: 0.45 + 0.15 * p0, life: 0.3 + s * 0.01, width: 0.04 });
      g.projectiles?.deflect?.(_c, 1.5, dir, 6, ctx.owner);
    }
    g.audio?.play?.('gust', pl.origin, { volume: 0.9, pitch: 0.45 + 0.1 * p0 });
    g.audio?.play?.('punch', pl.origin, { volume: 0.7, pitch: 0.7 });
  },
  model: makeModel((b) => {
    b.paint('#2f4a40', 0, 0.3).cyl(0.045, 0.04, 0.1, [0, 0, 0.06], [Math.PI / 2, 0, 0], 10, true);        // wrap
    b.paint('#9fd8c0', 0.1, 0.5);
    for (let i = 0; i < 4; i++) b.sphere(0.013, [-0.03 + i * 0.02, 0.03, -0.035], [1, 0.8, 1]);           // knuckle studs
    b.paint('#e3fbef', 1.0, 0.3).torus(0.05, 0.004, [0, 0, -0.09], [0, 0, 0], Math.PI * 2, 20, 4)
      .torus(0.034, 0.003, [0, 0, -0.13], [0, 0, 0.5], Math.PI * 2, 18, 4);                               // wind rings ahead
  }),
};

// ===================================================================================================== wind_beckon
// Deviations: projectile bend 4 m/s per 0.2 s toward the wind (hostile ones; ownership flips if turned around);
// cone push 3 m/s (spec 250 ÷ 100 ≈ 2.5); owner +30 % move speed while moving downwind (≈ +2 m/s). The newest
// wind_beckon anywhere takes over and restores the original wind when it ends. VR: sweep > 1.8 m/s then release
// (a slow release does nothing, no cost); desktop: hold, flick, release (no flick = view direction).
// Loop sound 'gust' (wind_gale n/a). Weathervane = glowing pointer above the hand while the wind is yours.
const WIND = { speed: 10, life: 14, blend: 1, sweep: 1.8 };
const STREAK_P = { dir: new THREE.Vector3(1, 0, 0), spread: 0.04, speed: [9, 12], size: [0.03, 0.06], life: [0.8, 1.3], color: 0xe6f6ee, drag: 0, gravity: 0 };

function windStep(e, dt) {
  const g = e.ctx.game, d = e.data, wfx = g.worldFX; if (!wfx?.wind) return true;
  // blend in 1 s, out over the last 1 s
  const kIn = clamp01(e.age / WIND.blend), kOut = clamp01((e.life - e.age) / WIND.blend);
  wfx.wind.lerpVectors(d.prev, d.target, Math.min(kIn, kOut));
  // projectiles
  d.projT -= dt;
  if (d.projT <= 0) {
    d.projT += 0.2;
    const list = g.projectiles?.list, owner = e.owner;
    kit.aimPointOf(owner, _a);
    if (list) for (let i = 0; i < list.length; i++) {
      const p = list[i];
      if (!p.alive || p.parked) continue;
      if (p.owner === owner) {
        if (p._wbSeed !== p.seed && p.vel.dot(d.dir) > 0) { p._wbSeed = p.seed; p.vel.multiplyScalar(1.2); }
        continue;
      }
      if (!hostileProj(g, owner, p) || p.pos.distanceTo(_a) > 25) continue;
      _v.copy(p.vel);
      p.vel.addScaledVector(d.dir, 4);
      if (p.vel.dot(_v) < 0) { p.owner = owner; p.authority = owner.kind !== 'remote'; p.hits.length = 0; }
    }
  }
  // owner moving downwind runs faster
  const m = motion(e.ctx);
  if (m && e.owner.velocity && e.owner.velocity.x * d.dir.x + e.owner.velocity.z * d.dir.z > 0.5) m.speedScale *= 1.3;
  // field streaks around the local viewer (every peer draws its own)
  const rig = g.rig;
  if (rig && g.terrain) {
    STREAK_P.dir.copy(d.dir);
    for (let i = 0; i < 2; i++) {
      const a = Math.random() * 6.283, r = 2 + Math.random() * 16;
      _c.set(rig.head.x + Math.cos(a) * r, 0, rig.head.z + Math.sin(a) * r);
      if (!g.terrain.inside(_c.x, _c.z)) continue;
      _c.y = g.terrain.heightAt(_c.x, _c.z) + 0.3 + Math.random() * 2;
      g.particles?.emit?.('dust', _c, 1, STREAK_P);
    }
  }
  d.grassT -= dt;
  if (d.grassT <= 0) { d.grassT = 0.5; kit.aimPointOf(e.owner, _c); _c.addScaledVector(d.dir, -3); g.grass?.push?.(_c, 6, 0.35); }
  return true;
}

const windBeckon = {
  id: 'wind_beckon',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['gust']);  show(ctx, 1); ctx.state.sdir = ctx.state.sdir || new THREE.Vector3(); },
  unequip(ctx) { show(ctx, 1); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.done = true; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state; st.done = false; st.best = 0; st.sdir = st.sdir || new THREE.Vector3();
    if (!ctx.local) { lookDir(ctx, _d); windCast(ctx, _d); }
  },
  hold(ctx) {
    const st = ctx.state; if (st.done) return;
    const v = ctx.hand.vel, hs = Math.hypot(v.x, v.z);
    if (hs > st.best) { st.best = hs; st.sdir.set(v.x, 0, v.z); }
    st.charge = clamp01(st.best / WIND.sweep);
    if (st.best > WIND.sweep) hapticPulse(ctx, 'wb', 0.1, 0.3, 15);
  },
  release(ctx) {
    const st = ctx.state;
    if (!st.done && !ctx.cancelled) {
      if (desktop(ctx)) {
        // mouse flick: lag velocity; no flick = the view direction
        if (st.best > 0.6) _d.copy(st.sdir); else lookDir(ctx, _d);
        windCast(ctx, _d);
      } else if (st.best > WIND.sweep) windCast(ctx, st.sdir);
    }
    st.done = true; st.charge = 0;
  },
  update(ctx, dt) {
    heldPose(ctx, dt);
    if (!ctx.local) return;
    const e = arsenalOf(ctx.game)?.entities.find('wind_beckon', ctx.owner);
    if (!e) return;
    // weathervane above the hand
    gripPoint(ctx, 0, 0.12, -0.05, _a);
    glow(ctx, _a, 0.06, COL.wind, 0.7, 0.6);
    _b.copy(_a).addScaledVector(e.data.dir, 0.12);
    _c.copy(_a).addScaledVector(e.data.dir, -0.06);
    line(ctx, _c, _b, COL.wind, 0.01, 0.9);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g), wfx = g.worldFX; if (!ars || !wfx?.wind) return;
    _d.copy(pl.dir); _d.y = 0; if (_d.lengthSq() < 1e-6) _d.set(0, 0, -1); _d.normalize();
    // take over any running wind_beckon (keep the original wind to restore)
    const prev = new THREE.Vector3().copy(wfx.wind);
    const list = ars.entities.list;
    for (let i = list.length - 1; i >= 0; i--) {
      const o = list[i];
      if (o.key !== 'wind_beckon' || !o.alive) continue;
      prev.copy(o.data.prev); o.data.handed = true; o.kill('replaced');
    }
    ars.entities.spawn(ctx, {
      key: 'wind_beckon', cap: 1, life: WIND.life, pos: pl.origin,
      data: { prev, dir: _d.clone(), target: _d.clone().multiplyScalar(WIND.speed), handed: false, projT: 0, grassT: 0,
        loop: loopAt(g, 'gust', null, 0.25, 0.9) },
      update: windStep,
      end(e) { stopLoop(e.data.loop); e.data.loop = null; if (!e.data.handed && e.ctx.game.worldFX?.wind) e.ctx.game.worldFX.wind.copy(e.data.prev); },
    });
    _p.copy(pl.origin).addScaledVector(_up, 1);
    wfx.impulse?.(_p, 12, 3, { dir: _d, coneCos: 0.6, up: 0.15, owner: ctx.owner, damage: 0 });
    burst(g, 'swirl', _p, 1.2, _d, '#bff0d8');
    burst(g, 'leafBurst', _h.copy(_p).addScaledVector(_d, 2), 1, _d);
    g.audio?.play?.('gust', _p, { volume: 1, pitch: 0.8 });
  },
  model: makeModel((b) => {
    b.paint('#5a4a3a', 0, 0.2).grip({ length: 0.14, r: 0.013, z: 0.02 });
    b.paint('#a8c8b8', 0.1, 0.6).rod([0, 0, -0.05], [0, 0, -0.26], 0.007, 0.005, 8);
    b.paint('#bff0d8', 0.9, 0.4).cone(0.022, 0.05, [0, 0, -0.29], [-Math.PI / 2, 0, 0], 4)              // vane arrow head
      .box(0.003, 0.05, 0.06, [0, 0.02, -0.08], [0, 0, 0])                                                 // tail fin
      .torus(0.03, 0.003, [0, 0, -0.17], [0, 0, 0], Math.PI * 2, 18, 4);
  }),
};
function windCast(ctx, dir) {
  const st = ctx.state; st.done = true;
  _v.copy(dir); _v.y = 0;
  if (_v.lengthSq() < 1e-6) { ctx.fizzle('target'); return; }
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  _v.normalize();
  ctx.haptic(0.7, 80);
  ctx.cast(ctx.owner.position || ctx.hand.pos, _v, 1, null);
}

// ===================================================================================================== whirl_basket
// Deviations: the vortex is an entity that follows the caster's hand ray on every peer (capture runs on each peer,
// release is replicated with the aim); pieces up to 150 kg are gathered with pieces.pullSphere(30) and up to 10 of
// them are launched; caught projectiles orbit at 1 m (their life is extended while held, max 8). Loop sound
// 'gust' pitched by load (wind_swirl n/a). 8 mana/s + 3 per capture.
const BASKET = { ahead: 1.5, R: 2.8, orbit: 1.0, maxProj: 8, maxPcs: 10, launch: 32, launchPcs: 24, spread: 8 };
const BASKET_KEY = { left: 'whirl_basket:left', right: 'whirl_basket:right', both: 'whirl_basket:both' };
const OPEN = { open: 1 }, GO = { go: 1 }, DROP = { go: 0 };
let _pcData = null, _pcCenter = null;
const _pcCb = (pc, dist) => {
  const d = _pcData;
  if (d.pcs.length >= BASKET.maxPcs || pc.static || pc.heldBy || (pc.mass || 0) > 150 || !pc.body) return;
  if (d.pcs.indexOf(pc) < 0) d.pcs.push(pc);
};

function basketCenter(e, out) {
  const g = e.ctx.game, h = e.ctx.hand;
  if (!h) return out.copy(e.pos);
  return out.copy(h.aimPos).addScaledVector(h.aimDir, BASKET.ahead);
}
function basketStep(e, dt) {
  const g = e.ctx.game, d = e.data, h = e.ctx.hand;
  basketCenter(e, e.pos);
  const axis = h ? h.aimDir : _up;
  // capture hostile projectiles
  const list = g.projectiles?.list;
  if (list && d.projs.length < BASKET.maxProj) {
    for (let i = 0; i < list.length && d.projs.length < BASKET.maxProj; i++) {
      const p = list[i];
      if (!hostileProj(g, e.owner, p) || d.projs.indexOf(p) >= 0) continue;
      if (p.pos.distanceTo(e.pos) > BASKET.R) continue;
      g.projectiles.reflect(p, e.owner);
      d.projs.push(p); d.grav.push(p.gravity || 0); d.seeds.push(p.seed);
      p.gravity = 0; d.newCaps++;
      burst(g, 'magicSparkle', p.pos, 0.4, null, '#d2f7e8');
      g.audio?.play?.('whoosh', p.pos, { volume: 0.5, pitch: 1.4 });
    }
  }
  // orbit them around the centre (plane perpendicular to the aim)
  for (let i = d.projs.length - 1; i >= 0; i--) {
    const p = d.projs[i];
    if (!p.alive || p.seed !== d.seeds[i]) { d.projs.splice(i, 1); d.grav.splice(i, 1); d.seeds.splice(i, 1); continue; }
    _a.subVectors(p.pos, e.pos);
    _a.addScaledVector(axis, -_a.dot(axis));
    const r = _a.length();
    if (r < 1e-3) _a.set(1, 0, 0).cross(axis); else _a.divideScalar(r);
    _b.crossVectors(axis, _a);                                // tangent
    _c.copy(e.pos).addScaledVector(_a, BASKET.orbit);         // closest point on the ring
    p.vel.copy(_b).multiplyScalar(9).addScaledVector(_c.sub(p.pos), 6);
    p.life = p.age + 2;
  }
  // debris
  g.pieces?.pullSphere?.(e.pos, BASKET.R, 30, dt);
  d.scanT -= dt;
  if (d.scanT <= 0) {
    d.scanT = 0.25;
    for (let i = d.pcs.length - 1; i >= 0; i--) { const pc = d.pcs[i]; if (pc.alive === false || pc.heldBy || pc.position.distanceTo(e.pos) > BASKET.R * 1.6) d.pcs.splice(i, 1); }
    const n0 = d.pcs.length;
    _pcData = d; _pcCenter = e.pos;
    g.pieces?.forEachInSphere?.(e.pos, BASKET.R, _pcCb);
    _pcData = null; _pcCenter = null;
    d.newCaps += Math.max(0, d.pcs.length - n0);
  }
  // visuals: two looping spirals + a soft core
  const load = d.projs.length + d.pcs.length;
  d.spin += dt * (7 + load);
  _a.set(1, 0, 0); if (Math.abs(axis.x) > 0.9) _a.set(0, 1, 0);
  _a.cross(axis).normalize(); _b.crossVectors(axis, _a);
  for (let i = 0; i < 8; i++) {
    const s = i < 4 ? 1 : -1, ang = d.spin * s + (i % 4) * (Math.PI / 2), rr = 0.5 + 0.25 * (i % 4);
    _c.copy(e.pos).addScaledVector(_a, Math.cos(ang) * rr).addScaledVector(_b, Math.sin(ang) * rr).addScaledVector(axis, (i % 4 - 1.5) * 0.15);
    glow(e.ctx, _c, 0.14, COL.basket, 0.55, 0.4);
  }
  glow(e.ctx, e.pos, 0.6 + 0.04 * load, COL.basket, 0.25, 0.15);
  if (Math.random() < dt * 8) burst(g, 'swirl', e.pos, 0.4, axis, '#d2f7e8');
  if (d.loop) { d.loop.setPosition?.(e.pos); d.loop.setPitch?.(0.9 + 0.08 * load); }
  return true;
}
function basketLetGo(e) {
  const d = e.data;
  for (let i = 0; i < d.projs.length; i++) { const p = d.projs[i]; if (p.alive && p.seed === d.seeds[i]) { p.gravity = d.grav[i]; p.life = p.age + 1.5; } }
  d.projs.length = 0; d.pcs.length = 0;
}

const whirlBasket = {
  id: 'whirl_basket',
  costMode: 'channel',
  desktopPitch: -0.9,
  equip(ctx) { warm(ctx, ['gust', 'whoosh', 'tk_throw']);  show(ctx, 1); },
  unequip(ctx) { arsenalOf(ctx.game)?.entities.clear(BASKET_KEY[ctx.side], ctx.owner); show(ctx, 1); heldPose(ctx, 0); },
  press(ctx) {
    ctx.haptic(0.4, 40);
    ctx.sound('gust', ctx.hand.pos, { volume: 0.5, pitch: 1.5 });
    ctx.cast(ctx.hand.aimPos, ctx.hand.aimDir, 1, OPEN);
  },
  hold(ctx) {
    const e = arsenalOf(ctx.game)?.entities.find(BASKET_KEY[ctx.side], ctx.owner);
    if (!e) { ctx.state.charge = 0; return; }
    const load = e.data.projs.length + e.data.pcs.length;
    ctx.state.charge = Math.min(1, 0.2 + load / 8);
    if (e.data.newCaps > 0) { ctx.drain(3 * e.data.newCaps); ctx.haptic(0.4, 30); e.data.newCaps = 0; }
    hapticPulse(ctx, 'wb', 0.15, 0.08 + 0.03 * load, 12);
  },
  release(ctx) {
    ctx.state.charge = 0;
    const e = arsenalOf(ctx.game)?.entities.find(BASKET_KEY[ctx.side], ctx.owner);
    if (!e) return;
    ctx.aim(_d, 4);
    ctx.cast(e.pos, _d, 1, ctx.cancelled ? DROP : GO);
    if (!ctx.cancelled) kick(ctx, 0.04, 0.2, 0.8, 70);
  },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const key = BASKET_KEY[ctx.side] || BASKET_KEY.right;
    if (pl.extra?.open) {
      ars.entities.spawn(ctx, {
        key, cap: 1, life: 30, pos: pl.origin,
        data: { projs: [], grav: [], seeds: [], pcs: [], scanT: 0, spin: 0, newCaps: 0, launched: false, loop: loopAt(g, 'gust', pl.origin, 0.3, 1) },
        update: basketStep,
        end(e) { stopLoop(e.data.loop); e.data.loop = null; if (!e.data.launched) basketLetGo(e); },
      });
      return;
    }
    const e = ars.entities.find(key, ctx.owner);
    if (!e) return;
    const d = e.data;
    if (pl.extra?.go) {
      const dir = _d.copy(pl.dir).normalize();
      _a.set(1, 0, 0); if (Math.abs(dir.x) > 0.9) _a.set(0, 1, 0);
      _a.cross(dir).normalize(); _b.crossVectors(dir, _a);
      const sp = BASKET.spread * Math.PI / 180;
      let n = 0;
      for (let i = 0; i < d.projs.length; i++) {
        const p = d.projs[i]; if (!p.alive || p.seed !== d.seeds[i]) continue;
        const ang = n * 2.4, k = n ? sp * Math.min(1, 0.4 + n * 0.1) : 0;
        _v.copy(dir).addScaledVector(_a, Math.cos(ang) * k).addScaledVector(_b, Math.sin(ang) * k).normalize();
        p.vel.copy(_v).multiplyScalar(BASKET.launch);
        p.gravity = d.grav[i]; p.life = p.age + 3; p.hits.length = 0;
        n++;
      }
      for (let i = 0; i < d.pcs.length; i++) {
        const pc = d.pcs[i]; if (pc.alive === false || !pc.body) continue;
        _v.copy(dir).multiplyScalar(BASKET.launchPcs);
        _lv.x = _v.x; _lv.y = _v.y; _lv.z = _v.z;
        try { pc.body.setLinvel(_lv, true); pc.body.enableCcd?.(true); } catch (err) { /* removed body */ }
        pc.thrower = ctx.owner;
        n++;
      }
      d.launched = true; d.projs.length = 0; d.pcs.length = 0;
      g.vfx?.ring?.(e.pos, dir, { color: HEX.basket, radius: 1.6, life: 0.35 });
      burst(g, 'dustPuff', e.pos, 0.8, dir);
      g.audio?.play?.('gust', e.pos, { volume: 0.9, pitch: 0.9 });
      if (n) g.audio?.play?.('tk_throw', e.pos, { volume: 0.8 });
    }
    e.kill(pl.extra?.go ? 'launched' : 'dropped');
  },
  model: makeModel((b) => {
    b.paint('#2f4a42', 0, 0.3).torus(0.04, 0.008, [0, 0, 0.03], [0, 0, 0], Math.PI * 2, 18, 6);       // wrist band
    b.paint('#d2f7e8', 0.9, 0.4)
      .torus(0.055, 0.003, [0, 0.01, -0.1], [0, 0, 0], Math.PI * 2, 20, 4)
      .torus(0.055, 0.003, [0, 0.01, -0.1], [0, Math.PI / 2, 0], Math.PI * 2, 20, 4)
      .torus(0.055, 0.003, [0, 0.01, -0.1], [Math.PI / 2, 0, 0], Math.PI * 2, 20, 4)
      .torus(0.04, 0.003, [0, 0.01, -0.1], [0.8, 0.8, 0], Math.PI * 2, 18, 4);                        // wind cage
    b.paint('#ffffff', 1.3, 0.2).sphere(0.012, [0, 0.01, -0.1]);
  }),
};

export default [thunderStake, stormPearl, thundercloud, stormMantle, risingGale, galePiercer, windBeckon, whirlBasket];
