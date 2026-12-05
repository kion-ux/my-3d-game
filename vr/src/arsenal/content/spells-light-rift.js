// Light + rift spells (see docs/ARSENAL-IMPL.md):
//   sun_thread       陽条   channel: pencil-thin sunbeam that scorches lines, ignites thatch, bounces off ice / water
//   ricochet_ray     跳光弾 side-arm flick: a gold disc that gets faster and stronger with every wall it bounces off
//   lantern_sprite   燈精   a shoulder sprite (20 s) that shoots what you point at and swats hostile shots
//   dazzle_clap      閃掌   clap your hands: stun the pack in front, erase every hostile projectile in range
//   radiant_canopy   光天蓋 plant a dome (9 s): shots and hurled debris glance off, allies inside heal
//   halo_cut         円断   sweep the arm: a horizontal ring cut at hand height tops everything around you
//   severing_thread  断糸   drag a wire between two surfaces: enemies, flying rocks and shots crossing it are cut
//   dice_sever       賽断   point + twist the wrist: one object (or enemy) is diced into a 3×3×3 grid
//   heaven_sunder    天裂   ULT, two-handed: raise both hands, cleave down — a 110 m world cut
import * as THREE from 'three';
import {
  kit, makeModel, desktop, tracked, arsenalOf, aimSurface, groundAt, headOf, lookDir,
  forEachCombatant, forEachAlongSegment, hurt, shove, heal, burst, glow, line, show, heldPose, kick, gripPoint,
  hapticPulse, ready, handGap, channel, pickTarget, pieceAlive, rollOf, clamp, clamp01,
} from '../lib/index.js';

const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3(), _d = new THREE.Vector3();
const _p = new THREE.Vector3(), _q = new THREE.Vector3(), _v = new THREE.Vector3(), _h = new THREE.Vector3();
const _n = new THREE.Vector3(), _t = new THREE.Vector3(), _o = new THREE.Vector3(), _r = new THREE.Vector3();
const _s1 = new THREE.Vector3(), _s2 = new THREE.Vector3(), _s3 = new THREE.Vector3(), _s4 = new THREE.Vector3();
const _up = new THREE.Vector3(0, 1, 0), _down = new THREE.Vector3(0, -1, 0);
const _quat = new THREE.Quaternion();
const _plane = new THREE.Plane();
const _cutHit = { center: new THREE.Vector3(), radius: 1 };
const _combat = [];
const _lv = { x: 0, y: 0, z: 0 };
const TAU = Math.PI * 2, DEG = Math.PI / 180;

const COL = {
  sun: new THREE.Color('#ffe08a'), sunCore: new THREE.Color('#fff8e0'), ray: new THREE.Color('#fff3c4'),
  lantern: new THREE.Color('#ffd76a'), dazzle: new THREE.Color('#fff8d8'), canopy: new THREE.Color('#fff0b8'),
  gold: new THREE.Color('#ffcf6a'), halo: new THREE.Color('#ff4a3d'), thread: new THREE.Color('#ff5468'),
  dice: new THREE.Color('#ff6b57'), sunder: new THREE.Color('#ff2d55'), white: new THREE.Color('#ffffff'),
};
const HEX = { sun: 0xffe08a, ray: 0xfff3c4, lantern: 0xffd76a, dazzle: 0xfff8d8, canopy: 0xfff0b8, gold: 0xffcf6a, halo: 0xff4a3d, thread: 0xff5468, dice: 0xff6b57, sunder: 0xff2d55 };

// ------------------------------------------------------------------------------------------------ shared helpers
/** Pre-render procedural sounds on equip (outside the frame loop). Uses Audio's private renderer (lib request). */
function warm(ctx, names) {
  const a = ctx.game.audio; if (!a) return;
  for (const n of names) { try { if (a._ensureRaw) a._ensureRaw(n); a._ensureBuffers?.(n); } catch (e) { /* optional */ } }
}
const stopLoop = (h) => { try { h?.stop?.(0.2); } catch (e) { /* ignore */ } };
function hostileProj(g, owner, p) {
  if (!p.alive || p.parked || p.owner === owner) return false;
  return !p.owner || !owner || g.isHostile(owner, p.owner);
}
const isFlying = (c) => !!(c.def && c.def.flying);
/** Particle option objects (one per use site, reused). */
const P_OPTS = (o) => ({ dir: new THREE.Vector3(0, 1, 0), spread: 1, speed: [0.5, 2], size: [0.02, 0.05], life: [0.2, 0.4], color: 0xffffff, gravity: 0, drag: 0, ...o });
/** Horizontal unit view direction of the caster (writes out). */
function flatLook(ctx, out) {
  lookDir(ctx, out); out.y = 0;
  if (out.lengthSq() < 1e-6) out.set(0, 0, -1);
  return out.normalize();
}
/** Draw a polyline on the shared ribbon batch: pass a flat [x,y,z,...] array of n points. */
function poly(ctx, pts, n, color, width, alpha, core = 0.5) {
  const rib = ctx.spells?.fx?.ribbons; if (!rib || n < 2) return;
  rib.start();
  for (let i = 0; i < n; i++) rib.point(pts[i * 3], pts[i * 3 + 1], pts[i * 3 + 2], width, color.r, color.g, color.b, alpha, core);
  rib.end();
}
/** Call onCut on a combatant (authority only, like kit.meleeBlade). */
function cutCombatant(fctx, c, plane, center, radius) {
  if (!c || fctx.authority === false || typeof c.onCut !== 'function') return;
  _cutHit.center.copy(center); _cutHit.radius = radius;
  try { c.onCut(plane, fctx.owner, _cutHit); } catch (e) { fctx.game.reportError?.('arsenal onCut', e); }
}

// ===================================================================================================== sun_thread
// Deviations: damage 1.6 fire per 0.1 s tick (16 dps), focused 2.6 (26 dps); every tick is replicated through
// ctx.cast so peers see the beam and the world effects. worldFX.heat(0.8, 0.5) already ignites grass (fire.ignite),
// heats pieces and melts water/ice, so those separate calls are folded into it; the scorch paint (r 0.45) is laid
// whenever the dot has moved 0.12 m (or every 0.4 s) so burn lines stay continuous. Focus: the other hand within
// 0.25 m (VR) or 1 s of steady holding (desktop). Reflections: water surface, frozen water, 'ice' / 'crystal'
// pieces — one bounce of 30 m at 70 % power. Sound: 'charge_loop' pitched up while held (light_hum n/a).
const SUN = { range: 45, bounce: 30, dps: 16, focusDps: 26, interval: 0.1, focusGap: 0.25, deskFocus: 1.0 };
const SUN_X = [{ f: 0 }, { f: 1 }];
const _tr = { point: new THREE.Vector3(), normal: new THREE.Vector3(), target: null, piece: null, water: false, hit: false, dist: 0 };
/** Beam trace: world colliders + combatant capsules + wards + water surface. Reused result. */
function trace(g, owner, o, dir, range) {
  const r = _tr;
  r.target = null; r.piece = null; r.water = false; r.hit = false; r.dist = range;
  r.point.copy(o).addScaledVector(dir, range); r.normal.copy(dir).negate();
  const h = kit.raycast(g, o, dir, range, kit.Q.solid, owner);
  if (h) {
    r.hit = true; r.dist = h.distance; r.point.copy(h.point); r.normal.copy(h.normal);
    const cmb = g.worldFX?.combatantOf?.(h.owner);
    if (cmb && cmb !== owner) r.target = cmb;
    else if (h.owner && h.owner.kind === 'piece') r.piece = h.owner;
  }
  _b.copy(o).addScaledVector(dir, r.dist);
  const list = kit.combatantsCopy(g, _combat);
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (c === owner || !c.alive || (owner && !g.isHostile(owner, c))) continue;
    const s = kit.sweepCombatant(c, o, _b, 0.06);
    if (s < 0) continue;
    const dd = s * r.dist;
    if (dd < r.dist) { r.dist = dd; r.target = c; r.piece = null; r.hit = true; r.point.copy(o).addScaledVector(dir, dd); r.normal.copy(dir).negate(); }
  }
  const t = g.terrain;
  if (t && dir.y < -1e-3 && typeof t.waterLevel === 'number' && o.y > t.waterLevel) {
    const tw = (o.y - t.waterLevel) / -dir.y;
    if (tw < r.dist) {
      _c.copy(o).addScaledVector(dir, tw);
      if (t.isWater?.(_c.x, _c.z)) { r.dist = tw; r.point.copy(_c); r.normal.set(0, 1, 0); r.water = true; r.target = null; r.piece = null; r.hit = true; }
    }
  }
  const w = g.spells?.wardHit?.(o, dir, r.dist, owner);
  if (w) { r.dist = w.t; r.point.copy(o).addScaledVector(dir, w.t); r.target = null; r.piece = null; r.water = false; r.hit = true; r.normal.copy(dir).negate(); }
  return r;
}
const reflective = (r) => r.water || !!(r.piece && (r.piece.material?.name === 'ice' || r.piece.material?.name === 'crystal' || r.piece.frozen > 0.6));

function sunRay(ctx, outO, outD) {
  ctx.origin(outO, 0.14);
  ctx.aim(outD, 2, SUN.range);
}
function sunFocused(ctx) {
  if (desktop(ctx)) return ctx.t >= SUN.deskFocus;
  return tracked(ctx) && handGap(ctx) < SUN.focusGap;
}
/** One damage / world tick along a beam segment (execute side). */
function sunSegment(ctx, o, dir, range, focused, power, outEnd) {
  const g = ctx.game, r = trace(g, ctx.owner, o, dir, range);
  outEnd.copy(r.point);
  if (r.target) {
    hurt(ctx, r.target, (focused ? SUN.focusDps : SUN.dps) * SUN.interval * power, 'fire', r.point, dir);
  } else if (r.hit) {
    _p.copy(r.point).addScaledVector(r.normal, 0.05);
    g.worldFX?.heat?.(_p, 0.8, 0.5 * power * (focused ? 1.3 : 1), ctx.owner);
    const st = ctx.state, t = g.terrain;
    if (t && !r.water && !r.piece) {
      st.sunLast = st.sunLast || new THREE.Vector3(1e9, 0, 0);
      const now = g.time.now;
      if (st.sunLast.distanceToSquared(r.point) > 0.12 * 0.12 || now - (st.sunPaintT || 0) > 0.4) {
        st.sunLast.copy(r.point); st.sunPaintT = now;
        t.paint(r.point.x, r.point.z, focused ? 0.35 : 0.45, 'scorch', 1, 'max');
      }
    }
  }
  return r;
}
const sunThread = {
  id: 'sun_thread',
  costMode: 'channel',
  equip(ctx) { warm(ctx, ['charge_loop', 'fireball_cast']); },
  ...channel({
    interval: SUN.interval, sound: 'charge_loop', volume: 0.32,
    pitch: (ctx) => 1.5 + Math.min(0.6, ctx.t * 0.25),
    onStart(ctx) { ctx.sound('fireball_cast', null, { volume: 0.35, pitch: 1.8 }); },
    onTick(ctx) {
      sunRay(ctx, _o, _d);
      ctx.cast(_o, _d, 1, SUN_X[sunFocused(ctx) ? 1 : 0]);
      ctx.haptic(sunFocused(ctx) ? 0.18 : 0.1, 14);
    },
    onFrame(ctx, dt) {
      const g = ctx.game, foc = sunFocused(ctx);
      sunRay(ctx, _o, _d);
      let r = trace(g, ctx.owner, _o, _d, SUN.range);
      const refl = reflective(r);
      _s1.copy(r.point); _s2.copy(r.normal);
      const w = foc ? 0.03 : 0.05, a = foc ? 1 : 0.85;
      line(ctx, _o, _s1, COL.sun, w, a);
      line(ctx, _o, _s1, COL.sunCore, w * 0.35, a);
      glow(ctx, _o, 0.05, COL.sun, 0.8, 0.8);
      if (r.hit) {
        glow(ctx, _s1, (foc ? 0.16 : 0.12) + 0.03 * Math.sin(ctx.t * 40), COL.sunCore, 1, 0.9);
        const P = g.particles;
        if (P?.emit) {
          SUN_SPARK.dir.copy(_s2);
          if (Math.random() < dt * 30) P.emit('spark', _s1, 1, SUN_SPARK);
          if (!r.target && Math.random() < dt * 5) { SUN_SMOKE.dir.copy(_s2); P.emit('smoke', _s1, 1, SUN_SMOKE); }
        }
        if (refl) {
          _s3.copy(_d).reflect(_s2);
          _s4.copy(_s1).addScaledVector(_s2, 0.05);
          r = trace(g, ctx.owner, _s4, _s3, SUN.bounce);
          line(ctx, _s4, r.point, COL.sun, w * 0.8, a * 0.7);
          if (r.hit) glow(ctx, r.point, 0.1, COL.sunCore, 0.8, 0.8);
        }
      }
      if (foc) hapticPulse(ctx, 'sunf', 0.1, 0.12, 10);
    },
  }),
  execute(ctx, pl) {
    const g = ctx.game, foc = !!pl.extra?.f;
    const r = sunSegment(ctx, pl.origin, pl.dir, SUN.range, foc, 1, _s1);
    const refl = r.hit && reflective(r);
    _s2.copy(r.normal);
    if (!ctx.local) g.vfx?.beam?.(pl.origin, _s1, { color: HEX.sun, width: foc ? 0.04 : 0.06, life: 0.13, jagged: false });
    if (refl) {
      _s3.copy(pl.dir).reflect(_s2);
      _s4.copy(_s1).addScaledVector(_s2, 0.05);
      if (r.water) g.particles?.emit?.('mist', _s1, 1, SUN_SMOKE);
      sunSegment(ctx, _s4, _s3, SUN.bounce, foc, 0.7, _s1);
      if (!ctx.local) g.vfx?.beam?.(_s4, _s1, { color: HEX.sun, width: 0.04, life: 0.13, jagged: false });
    }
  },
  model: makeModel((b) => {
    b.paint('#8a6a2a', 0.1, 0.8).torus(0.03, 0.006, [0, 0.0, -0.02], [0, 0, 0], TAU, 20, 6);          // gold finger ring
    b.paint('#ffe08a', 0.9, 0.9).cyl(0.0035, 0.007, 0.16, [0, 0.0, -0.11], [-Math.PI / 2, 0, 0], 6);  // light needle
    b.paint('#fff8e0', 1.4, 0.5).sphere(0.014, [0, 0, -0.195]);                                        // sun bead
    b.paint('#ffcf6a', 0.8, 0.6).torus(0.022, 0.0025, [0, 0, -0.195], [0, 0, 0], TAU, 16, 4)
      .torus(0.022, 0.0025, [0, 0, -0.195], [0, Math.PI / 2, 0], TAU, 16, 4);
  }),
};
const SUN_SPARK = P_OPTS({ spread: 0.9, speed: [0.6, 2.2], size: [0.012, 0.03], life: [0.12, 0.3], color: 0xfff0b0, gravity: 0.6 });
const SUN_SMOKE = P_OPTS({ spread: 0.3, speed: [0.3, 0.8], size: [0.12, 0.25], life: [0.6, 1.1], color: 0x8a8070, gravity: -0.1 });

// ===================================================================================================== ricochet_ray
// Deviations: speed 26 m/s + up to 10 m/s from the wrist flick (sideways hand speed; desktop click: 26). Bounces are
// handled in onHit (each world / water hit reflects the velocity: ×1.15 speed, ×1.3 damage, max 6 bounces, speed cap
// 60 m/s); after 2 bounces the projectile's built-in homing 0.15 takes over (it re-targets the nearest hostile in a
// forward cone, not a strict 8 m sphere). Enemy hit: base 10 magic (×1.3 per bounce) + a 1.2 m pop (4 dmg × the same
// multiplier). Pings: 'parry' pitched along a pentatonic scale (ping n/a).
const RIC = { speed: 26, flickMax: 10, base: 10, bounces: 6, mul: 1.3, spd: 1.15, cap: 60, home: 0.15, pop: 1.2, popDmg: 4, life: 5 };
const RIC_COLS = ['#ffcf5a', '#ffda78', '#ffe497', '#ffedb8', '#fff4d4', '#fffaee', '#ffffff'];
const PENTA = [1, 1.122, 1.26, 1.498, 1.682, 2, 2.245];
const RIC_RING = { color: 0xfff3c4, radius: 0.7, life: 0.25, width: 0.08 };
function ricHit(p, hit) {
  const d = p.data; if (!d || hit.kind === 'expire') return undefined;
  const g = d.fctx.game, mult = Math.pow(RIC.mul, d.n);
  if (hit.kind === 'combatant') {
    kit.explode(d.fctx, hit.point, { radius: RIC.pop, force: 3, damage: RIC.popDmg * mult, vfx: 'none', sound: false, type: 'magic' });
    burst(g, 'magicSparkle', hit.point, 0.6 + 0.1 * d.n, null, RIC_COLS[d.n]);
    g.vfx?.flash?.(hit.point, 0xfff3c4, 0.5 + 0.08 * d.n, 0.14);
    g.audio?.play?.('parry', hit.point, { volume: 0.7, pitch: PENTA[Math.min(6, d.n)] * 1.2 });
    return undefined;
  }
  if (d.n >= RIC.bounces) {
    burst(g, 'magicSparkle', hit.point, 0.8, hit.normal, '#ffffff');
    return undefined;
  }
  d.n++;
  const vn = p.vel.dot(hit.normal);
  p.vel.addScaledVector(hit.normal, -2 * vn).multiplyScalar(RIC.spd);
  const sp = p.vel.length(); if (sp > RIC.cap) p.vel.multiplyScalar(RIC.cap / sp);
  p.pos.copy(hit.point).addScaledVector(hit.normal, p.radius + 0.04);
  p.damage = RIC.base * Math.pow(RIC.mul, d.n);
  if (d.n >= 2) p.homing = RIC.home;
  d.trail.color = RIC_COLS[d.n]; d.trail.width = 0.06 + 0.012 * d.n;
  p.color.set(RIC_COLS[d.n]);
  if (hit.piece) g.pieces?.damagePiece?.(hit.piece, 20, 'impact', hit.point, p.owner);
  burst(g, 'magicSparkle', hit.point, 0.35 + 0.08 * d.n, hit.normal, RIC_COLS[d.n]);
  RIC_RING.color = d.n >= 4 ? 0xffffff : 0xfff3c4;
  g.vfx?.ring?.(hit.point, hit.normal, RIC_RING);
  g.audio?.play?.('parry', hit.point, { volume: 0.45 + 0.05 * d.n, pitch: PENTA[d.n] });
  if (d.n >= 4) g.vfx?.light?.(hit.point, 0xfff3c4, 10, 0.15);
  return 'continue';
}
function ricFire(ctx, flick) {
  const st = ctx.state; st.holding = false; st.charge = 0;
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  const speed = RIC.speed + clamp((flick - 1) * 3, 0, RIC.flickMax);
  ctx.aim(_d, 5);
  gripPoint(ctx, 0, 0.02, -0.1, _p);
  kick(ctx, 0.03, -0.2, 0.5, 40);
  ctx.sound('whoosh', _p, { volume: 0.6, pitch: 1.7 });
  ctx.cast(_p, _d, speed, null);
}
const ricochetRay = {
  id: 'ricochet_ray',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['parry', 'whoosh']); },
  unequip(ctx) { ctx.state.holding = false; show(ctx, 1); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.holding = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state; st.holding = true; st.flick = 0;
    if (!ctx.local) ricFire(ctx, 0);
  },
  hold(ctx) {
    const st = ctx.state; if (!st.holding) return;
    const h = ctx.hand;
    if (tracked(ctx)) {
      // sideways component of the hand velocity (relative to the aim)
      _v.copy(h.vel).addScaledVector(h.aimDir, -h.vel.dot(h.aimDir));
      st.flick = Math.max(st.flick * 0.92, _v.length());
    }
    st.charge = clamp01(0.3 + st.flick / 5);
  },
  release(ctx) {
    const st = ctx.state; if (!st.holding) return;
    st.holding = false;
    if (ctx.cancelled) { st.charge = 0; return; }
    ricFire(ctx, tracked(ctx) ? st.flick : 0);
  },
  update(ctx, dt) {
    const cd = (ctx.caster?.cooldowns?.[ctx.side] ?? 0) > 0;
    show(ctx, cd ? 0.35 : 1);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, P = g.projectiles; if (!P?.spawn) return;
    const trail = { color: RIC_COLS[0], width: 0.06, core: 0.7 };
    _v.copy(pl.dir).multiplyScalar(pl.power);
    const p = P.spawn('custom', pl.origin, _v, ctx.owner, {
      style: 'disc', radius: 0.18, size: 0.2, color: RIC_COLS[0], haloColor: '#fff3c4', emissive: 1, gravity: 0, bounce: 0,
      life: RIC.life, maxDist: 400, damage: RIC.base, dmgType: 'magic', spin: 22, trail, authority: ctx.authority !== false,
      particles: { type: 'spark', rate: 18, size: [0.015, 0.035], color: '#fff3c4' },
      data: { n: 0, fctx: kitCtx(ctx), trail }, onHit: ricHit,
    });
    if (p) p.authority = ctx.authority !== false;
  },
  model: makeModel((b) => {
    b.paint('#6a5020', 0.05, 0.8).torus(0.04, 0.007, [0, 0, 0.03], [0, 0, 0], TAU, 18, 6);            // wrist band
    b.paint('#e0a83a', 0.35, 0.95).cyl(0.05, 0.05, 0.008, [0, 0.03, -0.08], [0, 0, 0], 28);             // flat disc
    b.paint('#fff3c4', 1.0, 0.6).torus(0.05, 0.0035, [0, 0.03, -0.08], [Math.PI / 2, 0, 0], TAU, 28, 5)
      .cyl(0.016, 0.016, 0.012, [0, 0.03, -0.08], [0, 0, 0], 16);
    b.paint('#a07a30', 0.1, 0.6).rod([0, 0.0, -0.01], [0, 0.026, -0.05], 0.006, 0.004, 6);
  }),
};
/** A kit ctx snapshot without the per-hand state (projectile / entity callbacks outlive the hook). */
function kitCtx(ctx) {
  return { _fx: true, game: ctx.game, spells: ctx.spells, owner: ctx.owner, def: ctx.def, side: ctx.side, caster: ctx.caster,
    hand: ctx.hand, otherHand: ctx.otherHand, authority: ctx.authority !== false, local: !!ctx.local, inExecute: true, state: {}, kit };
}

// ===================================================================================================== lantern_sprite
// Deviations: any trigger press releases the sprite (the palm-up pose is not required, so it also works on desktop /
// for AI); it hovers beside the casting hand's shoulder, ~0.6 m from the eyes (comfort). Shots: 8 magic dmg orbs
// (spec 9) with a 1 m pop of 2, so 20 s of non-stop fire is ~190 dmg for 28 mana spread over many targets. Pressing
// again replaces the sprite; unequipping that hand (or dying) dismisses it. Sound: 'magic_generic' high (chime n/a).
const SPR = { life: 20, fire: 0.9, speed: 34, dmg: 8, cone: 12, range: 30, near: 14, swat: 3, swatR: 5, pop: 1, popDmg: 2 };
const SPR_SPAWN = { spawn: 1 };
const SPR_SPARK = P_OPTS({ spread: 1, speed: [0.2, 0.8], size: [0.01, 0.025], life: [0.3, 0.6], color: 0xffe9a0, gravity: -0.2 });
const sprKey = 'lantern_sprite';
function sprShotHit(p, hit) {
  if (hit.kind === 'expire' || !p.data) return undefined;
  kit.explode(p.data, hit.point, { radius: SPR.pop, force: 1.5, damage: SPR.popDmg, vfx: 'none', sound: false, type: 'magic' });
  burst(p.data.game, 'magicSparkle', hit.point, 0.4, null, '#ffd76a');
  return undefined;
}
/** Target: hostile closest to the aim ray (12°, 30 m), else nearest within 14 m of the sprite. Writes the aim point. */
function sprTarget(e, out) {
  const g = e.ctx.game, owner = e.owner, h = e.ctx.hand;
  let ao = null, ad = null;
  if (e.ctx.local && g.rig && !g.rig.isXR) { ao = g.rig.head; ad = g.rig.headForward; } else if (h) { ao = h.aimPos; ad = h.aimDir; }
  const list = kit.combatantsCopy(g, _combat);
  let best = null, bestCos = Math.cos(SPR.cone * DEG), near = null, nd = SPR.near;
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (c === owner || !c.alive || (owner && !g.isHostile(owner, c))) continue;
    kit.aimPointOf(c, _t);
    if (ao) {
      _a.subVectors(_t, ao); const l = _a.length();
      if (l > 0.5 && l < SPR.range) { const k = _a.dot(ad) / l; if (k > bestCos) { bestCos = k; best = c; } }
    }
    const dn = _t.distanceTo(e.pos);
    if (dn < nd) { nd = dn; near = c; }
  }
  if (best) { kit.aimPointOf(best, out); if (kit.lineOfSight(g, e.pos, out, owner)) return best; }
  if (near && near !== best) { kit.aimPointOf(near, out); if (kit.lineOfSight(g, e.pos, out, owner)) return near; }
  return null;
}
function spriteStep(e, dt) {
  const g = e.ctx.game, d = e.data, owner = e.owner;
  if (!owner || owner.alive === false) return false;
  // anchor: above the casting hand's shoulder
  headOf(e.ctx, _h); flatLook(e.ctx, _d);
  _r.crossVectors(_d, _up).normalize();
  _t.copy(_h).addScaledVector(_r, 0.44 * d.sgn).addScaledVector(_up, 0.3).addScaledVector(_d, -0.1);
  _t.y += 0.06 * Math.sin(e.age * 2.1);
  e.pos.lerp(_t, 1 - Math.exp(-7 * dt));
  // visuals: star core, two orbiting specks, soft halo
  d.ang += dt * 5;
  glow(e.ctx, e.pos, 0.09 + 0.015 * Math.sin(e.age * 9), COL.ray, 1, 0.9);
  glow(e.ctx, e.pos, 0.2, COL.lantern, 0.14, 0.1);
  for (let k = 0; k < 2; k++) {
    const a = d.ang + k * Math.PI;
    _p.set(e.pos.x + Math.cos(a) * 0.13, e.pos.y + Math.sin(a * 1.3) * 0.05, e.pos.z + Math.sin(a) * 0.13);
    glow(e.ctx, _p, 0.035, COL.gold, 0.9, 0.7);
  }
  if (Math.random() < dt * 6) g.particles?.emit?.('magic', e.pos, 1, SPR_SPARK);
  const fade = e.life - e.age;
  if (fade < 2 && Math.random() < dt * 10) g.particles?.emit?.('spark', e.pos, 1, SPR_SPARK);
  // fire
  d.fireT -= dt;
  if (d.fireT <= 0) {
    const c = sprTarget(e, _t);
    if (c) {
      d.fireT = SPR.fire;
      _v.subVectors(_t, e.pos).normalize().multiplyScalar(SPR.speed);
      const p = g.projectiles?.spawn?.('custom', e.pos, _v, owner, {
        style: 'orb', radius: 0.08, size: 0.07, color: '#fff3c4', haloColor: '#ffd76a', emissive: 1, homing: 0.3, life: 1.6,
        damage: SPR.dmg, dmgType: 'magic', trail: SPR_TRAIL, authority: e.ctx.authority, data: e.ctx, onHit: sprShotHit,
      });
      if (p) p.authority = e.ctx.authority;
      g.audio?.play?.('magic_generic', e.pos, { volume: 0.3, pitch: 2.3 });
      g.vfx?.flash?.(e.pos, HEX.lantern, 0.25, 0.08);
      if (e.ctx.local) e.ctx.hand?.haptic?.(0.08, 10);
    } else d.fireT = 0.3;
  }
  // swat one hostile projectile within 5 m of the caster every 3 s
  d.swatT -= dt;
  if (d.swatT <= 0) {
    d.swatT = 0.15;
    const list = g.projectiles?.list;
    if (list) {
      kit.aimPointOf(owner, _a);
      for (let i = 0; i < list.length; i++) {
        const p = list[i];
        if (!hostileProj(g, owner, p) || p.pos.distanceTo(_a) > SPR.swatR) continue;
        g.vfx?.beam?.(e.pos, p.pos, { color: HEX.lantern, width: 0.04, life: 0.12, jagged: true });
        burst(g, 'magicSparkle', p.pos, 0.5, null, '#ffe9a0');
        g.audio?.play?.('magic_generic', p.pos, { volume: 0.4, pitch: 2.8 });
        p.alive = false;
        d.swatT = SPR.swat;
        break;
      }
    }
  }
  return true;
}
const SPR_TRAIL = { color: '#ffd76a', width: 0.035, core: 0.8 };
const lanternSprite = {
  id: 'lantern_sprite',
  equip(ctx) { warm(ctx, ['magic_generic', 'spawn']); },
  unequip(ctx) {
    const e = arsenalOf(ctx.game)?.entities.find(sprKey, ctx.owner);
    if (e && e.data.side === ctx.side) e.kill('unequip');
    show(ctx, 1); heldPose(ctx, 0);
  },
  press(ctx) {
    ctx.origin(_p, 0.1);
    ctx.sound('spawn', _p, { volume: 0.5, pitch: 1.6 });
    ctx.haptic(0.4, 40);
    ctx.cast(_p, ctx.hand.aimDir, 1, SPR_SPAWN);
    ctx.finish();
  },
  update(ctx, dt) {
    const e = ctx.local ? arsenalOf(ctx.game)?.entities.find(sprKey, ctx.owner) : null;
    const mine = !!(e && e.data.side === ctx.side);
    show(ctx, mine ? 0.45 : 1);
    if (mine) ctx.state.charge = 1 - e.age / e.life;
    else if (!ctx.active) ctx.state.charge = 0;
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const ars = arsenalOf(ctx.game); if (!ars) return;
    ars.entities.clear(sprKey, ctx.owner);
    burst(ctx.game, 'magicSparkle', pl.origin, 0.6, null, '#ffd76a');
    ars.entities.spawn(ctx, {
      key: sprKey, cap: 1, life: SPR.life, pos: pl.origin,
      data: { side: ctx.side, sgn: ctx.side === 'left' ? -1 : 1, fireT: 0.5, swatT: 0.5, ang: 0 },
      update: spriteStep,
      end(e, reason) {
        if (reason === 'clear') return;
        burst(e.ctx.game, 'magicSparkle', e.pos, 0.7, null, '#ffd76a');
        e.ctx.game.audio?.play?.('magic_generic', e.pos, { volume: 0.35, pitch: 1.4 });
      },
    });
  },
  model: makeModel((b) => {
    b.paint('#5a4420', 0.05, 0.7).torus(0.04, 0.007, [0, 0, 0.03], [0, 0, 0], TAU, 18, 6);            // wrist band
    b.paint('#ffd76a', 1.1, 0.5).add(new THREE.TetrahedronGeometry(0.03), [0, 0.07, -0.06], [0, 0, 0])
      .add(new THREE.TetrahedronGeometry(0.03), [0, 0.07, -0.06], [0, Math.PI / 2, Math.PI]);         // star (2 tetrahedra)
    b.paint('#fff8e0', 1.5, 0.3).sphere(0.012, [0, 0.07, -0.06]);
    b.paint('#ffcf6a', 0.9, 0.4).torus(0.05, 0.0025, [0, 0.07, -0.06], [0.5, 0.2, 0], TAU, 20, 4)
      .torus(0.05, 0.0025, [0, 0.07, -0.06], [-0.6, 1.1, 0], TAU, 20, 4);
    b.paint('#a07a30', 0.1, 0.6).rod([0, 0.01, -0.02], [0, 0.045, -0.05], 0.005, 0.003, 6);
  }),
};

// ===================================================================================================== dazzle_clap
// Deviations: the flash is drawn ≥ 0.9 m in front of the caster's eyes (r 0.8) instead of r 1.2 at the hands (VR
// comfort: hands are ~0.4 m from the eyes); "AI aim reset" = the stagger of status.shock 2.5 s. Clap = hands within
// 0.12 m closing > 1 m/s while the trigger is held; radius 9 + 4 × (clap speed 1 → 3.5 m/s). Desktop / AI: press =
// clap (radius 10). Cost and cooldown are only paid when the clap happens. Sound: 'punch' + 'parry' (clap_crack n/a).
const CLAP = { gap: 0.12, close: 1.0, rMin: 9, rMax: 13, dmg: 10, stun: 2.5, deskR: 10 };
const CLAP_RING = { color: 0xffe9a0, radius: 10, life: 0.4, width: 0.25 };
const CLAP_RING2 = { color: 0xffffff, radius: 4, life: 0.25, width: 0.12 };
let _clapCtx = null, _clapC = null, _clapF = null, _clapN = 0;
function clapHit(c, p, dist) {
  _a.subVectors(p, _clapC);
  if (dist > 2.5 && _a.dot(_clapF) < 0) return;                          // forward half-sphere (close range: all)
  hurt(_clapCtx, c, CLAP.dmg, 'magic', p, _clapF);
  kit.stun(_clapCtx, c, CLAP.stun);
  if (isFlying(c)) shove(_clapCtx, c, _down, 6, 0);
  if (_clapN++ < 8) burst(_clapCtx.game, 'magicSparkle', p, 0.5, null, '#fff8d8');
}
function clapThaw(c) {
  if (!c.status || (_clapCtx.authority === false && c !== _clapCtx.game.player)) return;
  if (c.status.frozen > 0) { c.status.frozen = 0; burst(_clapCtx.game, 'iceHit', c.center || c.position, 0.4); }
}
function clapFire(ctx, speed) {
  const st = ctx.state; st.armed = false; st.charge = 0;
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  const R = tracked(ctx) && ctx.local ? CLAP.rMin + (CLAP.rMax - CLAP.rMin) * clamp01((speed - CLAP.close) / 2.5) : CLAP.deskR;
  if (tracked(ctx) && ctx.otherHand && ctx.local) _p.addVectors(ctx.hand.pos, ctx.otherHand.pos).multiplyScalar(0.5);
  else ctx.origin(_p, 0.25);
  flatLook(ctx, _d);
  ctx.haptic(1, 120); if (ctx.local) ctx.otherHand?.haptic?.(1, 120);
  ctx.cast(_p, _d, R, null);
  ctx.finish();
}
const dazzleClap = {
  id: 'dazzle_clap',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['punch', 'parry', 'magic_generic']); },
  cancel(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state; st.armed = true; st.prevGap = handGap(ctx);
    if (desktop(ctx) || !ctx.local || !ctx.otherHand) clapFire(ctx, 1.5);
  },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.armed) return;
    const gap = handGap(ctx);
    const closing = dt > 0 ? (st.prevGap - gap) / dt : 0;
    st.prevGap = gap;
    st.charge = clamp01(1 - (gap - CLAP.gap) / 0.5);
    if (gap < 0.45 && ctx.otherHand) {
      _p.addVectors(ctx.hand.pos, ctx.otherHand.pos).multiplyScalar(0.5);
      glow(ctx, _p, 0.03 + 0.06 * st.charge, COL.dazzle, 0.5 + 0.5 * st.charge, 0.8);
    }
    if (gap < CLAP.gap) {
      // relative closing speed from the controllers (frame-rate independent), gap delta as a fallback
      _v.subVectors(ctx.otherHand.vel, ctx.hand.vel); _a.subVectors(ctx.otherHand.pos, ctx.hand.pos);
      const l = _a.length(), rel = l > 1e-4 ? -_v.dot(_a) / l : 0;
      const sp = Math.max(rel, closing);
      if (sp > CLAP.close) clapFire(ctx, sp);
    }
  },
  release(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, R = pl.power, C = _s1.copy(pl.origin), F = _s2.copy(pl.dir);
    _clapCtx = ctx; _clapC = C; _clapF = F; _clapN = 0;
    forEachCombatant(ctx, C, R, clapHit);
    forEachCombatant(ctx, C, R, clapThaw, { friends: true, self: true });
    _clapCtx = null; _clapC = null; _clapF = null;
    // erase hostile projectiles in range (front, or anywhere within 3 m)
    const list = g.projectiles?.list;
    let n = 0;
    if (list) {
      for (let i = 0; i < list.length; i++) {
        const p = list[i];
        if (!hostileProj(g, ctx.owner, p)) continue;
        _a.subVectors(p.pos, C); const dd = _a.length();
        if (dd > R || (dd > 3 && _a.dot(F) < 0)) continue;
        p.alive = false;
        if (n++ < 10) burst(g, 'magicSparkle', p.pos, 0.6, null, '#fff8d8');
      }
    }
    // comfort-safe flash: never closer than 0.9 m to the eyes
    headOf(ctx, _h);
    _p.copy(C);
    if (_p.distanceTo(_h) < 0.9) _p.copy(_h).addScaledVector(F, 0.9).addScaledVector(_up, -0.2);
    g.vfx?.flash?.(_p, 0xfff8d8, 0.8, 0.16);
    CLAP_RING.radius = R; g.vfx?.ring?.(_p, F, CLAP_RING);
    g.vfx?.ring?.(_p, F, CLAP_RING2);
    g.vfx?.light?.(_p, 0xfff4d0, 40, 0.25);
    burst(g, 'magicSparkle', _p, 0.9, F, '#fff8d8');
    g.audio?.play?.('punch', C, { volume: 1, pitch: 1.8 });
    g.audio?.play?.('parry', C, { volume: 0.8, pitch: 1.5 });
    g.audio?.play?.('magic_generic', C, { volume: 0.5, pitch: 2.4 });
    if (n) g.audio?.play?.('ward_block', C, { volume: 0.5, pitch: 1.6 });
  },
  model: makeModel((b) => {
    b.paint('#5a4a2a', 0.05, 0.7).torus(0.04, 0.007, [0, 0, 0.03], [0, 0, 0], TAU, 18, 6);            // wrist band
    b.paint('#fff8d8', 0.9, 0.5).torus(0.042, 0.003, [0, -0.04, -0.06], [Math.PI / 2, 0, 0], TAU, 24, 4)
      .torus(0.03, 0.002, [0, -0.04, -0.06], [Math.PI / 2, 0, 0], TAU, 24, 4);                       // palm sigil rings
    b.paint('#ffe9a0', 1.3, 0.4).oct(0.016, [0, -0.04, -0.06], [0, 0.4, 0], [1, 0.5, 1]);
    for (let i = 0; i < 6; i++) {
      const a = i * TAU / 6;
      b.paint('#ffcf6a', 1, 0.4).cone(0.005, 0.02, [Math.cos(a) * 0.052, -0.04, -0.06 + Math.sin(a) * 0.052], [0, 0, -Math.PI / 2], 4);
    }
  }),
};

// ===================================================================================================== radiant_canopy
// Deviations: hostile projectiles crossing the shell from outside are mirrored on the dome normal (×0.8) and
// re-owned by the caster (projectiles.reflect + mirrored velocity); inbound dynamic debris faster than 6 m/s gets its
// inward velocity mirrored ×0.6 (scan at 10 Hz) instead of a fixed impulse. Allies inside: +3 hp every 0.5 s
// (6 hp/s), burn cleared, frozen −1 per 0.5 s (≈ ×3 the natural thaw). Planting: hand held low (VR) = beside the hand;
// else the aimed ground within 10 m; nothing in range = at your feet. Sounds: 'charge_loop' low hum + 'heal' bloom,
// 'ward_block' ting on deflect (choir_pad / bell n/a). The dome is one additive fresnel mesh (pooled, 3 max).
const CAN = { R: 4.5, life: 9, band: 0.7, range: 10, heal: 3, tick: 0.5, pieceV: 6 };
const CAN_RING = { color: 0xfff0b8, radius: 1.2, life: 0.35, width: 0.08 };
const CAN_MOTE = P_OPTS({ spread: 0.25, speed: [0.3, 0.8], size: [0.03, 0.07], life: [1, 1.8], color: 0xffeeb0, gravity: -0.15 });
const _domePool = [];
const DOME_VS = `
varying vec3 vN; varying vec3 vV; varying vec2 vUv;
void main() {
  vUv = uv;
  vec4 mv = modelViewMatrix * vec4(position, 1.0);
  vN = normalize(normalMatrix * normal); vV = -mv.xyz;
  gl_Position = projectionMatrix * mv;
}`;
const DOME_FS = `
uniform vec3 uColor; uniform float uAlpha; uniform float uTime;
varying vec3 vN; varying vec3 vV; varying vec2 vUv;
vec2 hexCell(vec2 p) { vec2 r = vec2(1.0, 1.732); vec2 h = r * 0.5; vec2 a = mod(p, r) - h; vec2 b = mod(p - h, r) - h; return dot(a, a) < dot(b, b) ? a : b; }
float hexDist(vec2 p) { p = abs(p); return max(dot(p, vec2(0.5, 0.866)), p.x); }
void main() {
  float fres = pow(1.0 - abs(dot(normalize(vN), normalize(vV))), 2.2);
  vec2 hp = hexCell(vec2(vUv.x * 46.0, vUv.y * 11.0));
  float edge = smoothstep(0.40, 0.49, hexDist(hp));
  float sweep = 0.5 + 0.5 * sin(vUv.y * 18.0 - uTime * 2.5);
  float base = smoothstep(0.0, 0.06, vUv.y);
  float a = uAlpha * (0.05 + 0.5 * fres + edge * (0.12 + 0.35 * fres) * (0.6 + 0.4 * sweep)) * (0.4 + 0.6 * base);
  gl_FragColor = vec4(uColor * (1.0 + edge * 0.6), a);
}`;
let _domeGeo = null;
function domeTake(g) {
  if (!g.scene) return null;
  let m = null;
  for (const x of _domePool) if (!x.userData.busy) { m = x; break; }
  if (!m) {
    if (_domePool.length >= 3) return null;
    if (!_domeGeo) _domeGeo = new THREE.SphereGeometry(1, 40, 12, 0, TAU, 0, Math.PI / 2);
    const mat = new THREE.ShaderMaterial({
      uniforms: { uColor: { value: new THREE.Color('#ffe6a0') }, uAlpha: { value: 0 }, uTime: { value: 0 } },
      vertexShader: DOME_VS, fragmentShader: DOME_FS, transparent: true, depthWrite: false,
      blending: THREE.AdditiveBlending, side: THREE.DoubleSide,
    });
    m = new THREE.Mesh(_domeGeo, mat);
    m.name = 'radiant-canopy'; m.renderOrder = 11; m.frustumCulled = false;
    _domePool.push(m);
  }
  m.userData.busy = true; m.visible = true;
  g.scene.add(m);
  return m;
}
function domeGive(m) { if (!m) return; m.userData.busy = false; m.visible = false; m.removeFromParent(); }
let _canE = null;
function canPieceCb(pc) {
  const e = _canE, d = e.data;
  if (pc.static || !pc.body || pc.heldBy || d.pcN >= 6) return;
  _a.subVectors(pc.position, e.pos); const dist = _a.length();
  if (dist < 0.3 || Math.abs(dist - CAN.R) > CAN.band + pc.radius || _a.y < -0.3) return;
  let lv; try { lv = pc.body.linvel(_lv); } catch (err) { return; }
  _v.set(lv.x, lv.y, lv.z);
  const sp = _v.length(); if (sp < CAN.pieceV) return;
  _a.divideScalar(dist);
  const vn = _v.dot(_a); if (vn >= 0) return;                      // moving outward
  _v.addScaledVector(_a, -2 * vn).multiplyScalar(0.6);
  _lv.x = _v.x; _lv.y = _v.y; _lv.z = _v.z;
  try { pc.body.setLinvel(_lv, true); } catch (err) { return; }
  d.pcN++;
  _p.copy(e.pos).addScaledVector(_a, CAN.R);
  CAN_RING.radius = 1.4; e.ctx.game.vfx?.ring?.(_p, _a, CAN_RING);
  burst(e.ctx.game, 'magicSparkle', _p, 0.6, _a, '#fff0b8');
  e.ctx.game.audio?.play?.('ward_block', _p, { volume: 0.6, pitch: 1.3 });
}
function canAlly(c) {
  const fc = _canE.ctx, g = fc.game;
  if (!c.position || c.position.distanceTo(_canE.pos) > CAN.R) return;
  if (fc.authority === false && c !== g.player) return;
  heal(c, CAN.heal);
  if (c.status) { c.status.burn = 0; if (c.status.frozen > 0) c.status.frozen = Math.max(0, c.status.frozen - 1); }
  if (_canE.data.healFx-- > 0) burst(g, 'healAura', c.position, 0.4);
}
function canopyStep(e, dt) {
  const g = e.ctx.game, d = e.data, R = CAN.R;
  // fade in / out
  const k = Math.min(1, e.age / 0.35) * Math.min(1, (e.life - e.age) / 0.6);
  if (d.mesh) {
    d.mesh.position.copy(e.pos); d.mesh.scale.setScalar(R * (0.85 + 0.15 * Math.min(1, e.age / 0.35)));
    const u = d.mesh.material.uniforms; u.uAlpha.value = 0.9 * k; u.uTime.value = e.age;
  } else {
    for (let i = 0; i < 8; i++) {                                  // fallback outline (no scene)
      const a = i * TAU / 8;
      _p.set(e.pos.x + Math.cos(a) * R, e.pos.y, e.pos.z + Math.sin(a) * R);
      line(e.ctx, _p, _q.copy(e.pos).addScaledVector(_up, R), COL.canopy, 0.03, 0.4 * k);
    }
  }
  glow(e.ctx, _p.copy(e.pos).addScaledVector(_up, R), 0.4, COL.canopy, 0.3 * k, 0.2);
  // deflect hostile projectiles entering through the shell
  const list = g.projectiles?.list;
  if (list) {
    for (let i = 0; i < list.length; i++) {
      const p = list[i];
      if (!hostileProj(g, e.owner, p) || p.pos.y < e.pos.y - 0.4) continue;
      const dNow = p.pos.distanceTo(e.pos), dPrev = p.prev.distanceTo(e.pos);
      if (dNow > R + CAN.band || dPrev < R - CAN.band * 0.5) continue;     // not at the shell / already inside
      if (!(dNow < R + CAN.band && (dPrev > R || dNow > R - CAN.band))) continue;
      _a.subVectors(p.pos, e.pos); if (_a.lengthSq() < 1e-6) continue; _a.normalize();
      if (p.vel.dot(_a) >= 0) continue;                                    // heading outward
      _v.copy(p.vel);
      g.projectiles.reflect(p, e.owner);
      const vn = _v.dot(_a);
      p.vel.copy(_v).addScaledVector(_a, -2 * vn).multiplyScalar(0.8);
      p.homingTarget = null;
      p.pos.copy(e.pos).addScaledVector(_a, R + CAN.band + 0.05 + p.radius);
      p.authority = e.ctx.authority;
      _p.copy(e.pos).addScaledVector(_a, R);
      CAN_RING.radius = 1.1; g.vfx?.ring?.(_p, _a, CAN_RING);
      burst(g, 'magicSparkle', _p, 0.5, _a, '#fff0b8');
      if (ready(e.ctx, 'canTing', 0.06)) g.audio?.play?.('ward_block', _p, { volume: 0.55, pitch: 1.5 + 0.2 * Math.random() });
    }
  }
  // debris + allies (10 Hz / 2 Hz)
  d.scanT -= dt;
  if (d.scanT <= 0 && g.pieces?.forEachInSphere) {
    d.scanT = 0.1; d.pcN = 0;
    _canE = e; g.pieces.forEachInSphere(e.pos, R + CAN.band + 1, canPieceCb); _canE = null;
  }
  d.healT -= dt;
  if (d.healT <= 0) {
    d.healT += CAN.tick; d.healFx = 3;
    _canE = e; forEachCombatant(e.ctx, e.pos, R + 1, canAlly, { friends: true, self: true }); _canE = null;
  }
  // warm motes rising inside
  if (Math.random() < dt * 10) {
    const a = Math.random() * TAU, rr = Math.sqrt(Math.random()) * (R - 0.5);
    _p.set(e.pos.x + Math.cos(a) * rr, e.pos.y + 0.2, e.pos.z + Math.sin(a) * rr);
    g.particles?.emit?.('glow', _p, 1, CAN_MOTE);
  }
  if (d.loop) d.loop.setVolume?.(0.18 * k);
  return true;
}
function canopyPoint(ctx, out) {
  const g = ctx.game, h = ctx.hand;
  if (tracked(ctx) && ctx.local && h) {
    headOf(ctx, _h);
    if (h.pos.y < _h.y - 0.85) {                                  // hand brought down beside you
      out.copy(h.pos); out.y = groundAt(g, out, 1.2, 3);
      if (Number.isFinite(out.y)) return out;
    }
  }
  const s = aimSurface(ctx, CAN.range, kit.Q.ground);
  if (s && s.normal.y > 0.5) { out.copy(s.point); return out; }
  const o = ctx.owner;
  out.copy(o.position || h.pos);
  out.y = groundAt(g, out, 1.0, 4);
  return Number.isFinite(out.y) ? out : null;
}
const radiantCanopy = {
  id: 'radiant_canopy',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['charge_loop', 'heal', 'ward_block']); },
  press(ctx) {
    ctx.finish();
    const pt = canopyPoint(ctx, _s1);
    if (!pt) { ctx.fizzle('target'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    ctx.haptic(0.6, 60);
    ctx.cast(pt, _up, 1, null);
  },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    ars.entities.clear('radiant_canopy', ctx.owner);
    const mesh = domeTake(g);
    ars.entities.spawn(ctx, {
      key: 'radiant_canopy', cap: 1, life: CAN.life, pos: pl.origin,
      data: { mesh, scanT: 0, healT: 0.2, pcN: 0, healFx: 0, loop: g.audio?.play?.('charge_loop', pl.origin, { loop: true, volume: 0.15, pitch: 0.45 }) || null },
      update: canopyStep,
      end(e) {
        domeGive(e.data.mesh); e.data.mesh = null;
        stopLoop(e.data.loop); e.data.loop = null;
      },
    });
    g.vfx?.ring?.(_p.copy(pl.origin).addScaledVector(_up, 0.1), null, { color: HEX.canopy, radius: CAN.R, life: 0.6, width: 0.3 });
    g.vfx?.light?.(_p.copy(pl.origin).addScaledVector(_up, 2), 0xffe6a0, 30, 0.6);
    burst(g, 'pillar', pl.origin, 0.8, null, '#fff0b8');
    g.audio?.play?.('heal', pl.origin, { volume: 0.8, pitch: 0.9 });
    g.audio?.play?.('ward_block', pl.origin, { volume: 0.5, pitch: 0.8 });
  },
  model: makeModel((b) => {
    b.paint('#5a4a2a', 0.05, 0.7).torus(0.04, 0.007, [0, 0, 0.03], [0, 0, 0], TAU, 18, 6);            // wrist band
    b.paint('#e8c060', 0.35, 0.8).add(new THREE.SphereGeometry(0.04, 16, 6, 0, TAU, 0, Math.PI / 2), [0, 0.03, -0.07]); // tiny dome
    b.paint('#ffcf6a', 0.9, 0.8).torus(0.04, 0.004, [0, 0.03, -0.07], [Math.PI / 2, 0, 0], TAU, 24, 5);
    b.paint('#fff8e0', 1.4, 0.3).sphere(0.009, [0, 0.075, -0.07]);
    b.paint('#a07a30', 0.1, 0.6).rod([0, 0.0, -0.01], [0, 0.03, -0.05], 0.005, 0.004, 6);
  }),
};

// ===================================================================================================== halo_cut
// Deviations: the world cut is one kit.cutWorld(plane, 10 m) issued as the ring passes 3 m (Pieces slices nearest
// first under its own per-frame budget, so the cuts still roll outward with the ring; kit.cutWorld keeps the sever
// hooks and cuts grass); upper halves are pushed outward by applyImpulseSphere 2.5 m/s (spec "200" ÷ 100 ≈ 2) at
// 0.4 s. Combatants: 36 cut once when the ring reaches them and the plane crosses their body (+ onCut). Desktop: hold
// LMB and sweep the mouse sideways, or just click (cuts at the hand's height). Sound: 'slash' + 'rift_whoosh'.
const HALO = { R: 10, grow: 0.35, dmg: 36, swing: 2.2, deskSwing: 1.2, minH: 0.15, maxH: 2.4 };
const HALO_SPARK = P_OPTS({ spread: 0.6, speed: [1, 3], size: [0.015, 0.035], life: [0.15, 0.35], color: 0xffc070, gravity: 0.5 });
function haloFire(ctx) {
  const st = ctx.state; st.armed = false; st.charge = 0;
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  const o = ctx.owner, feet = o.position ? o.position.y : ctx.hand.pos.y - 1.2;
  const y = clamp(ctx.hand.pos.y, feet + HALO.minH, feet + HALO.maxH);
  _p.set(o.position ? o.position.x : ctx.hand.pos.x, y, o.position ? o.position.z : ctx.hand.pos.z);
  ctx.haptic(0.9, 90);
  kick(ctx, 0.02, 0.2, 0.9, 80);
  ctx.cast(_p, _up, 1, null);
  ctx.finish();
}
let _haloE = null;
function haloStep(e, dt) {
  const g = e.ctx.game, d = e.data, R = HALO.R;
  const r = R * Math.min(1, e.age / HALO.grow), prevR = d.r;
  d.r = r;
  _plane.setFromNormalAndCoplanarPoint(_up, d.c);
  if (!d.cut && r >= 3) {
    d.cut = true;
    kit.cutWorld(g, _plane, d.c, R, { owner: e.owner, pushApart: 1.2, trenchDepth: 0 });
  }
  // hostiles in the band, once, as the ring passes
  if (r > prevR) {
    const list = kit.combatantsCopy(g, _combat), owner = e.owner;
    for (let i = 0; i < list.length; i++) {
      const c = list[i];
      if (c === owner || !c.alive || !c.position || d.hit.has(c) || (owner && !g.isHostile(owner, c))) continue;
      const dx = c.position.x - d.c.x, dz = c.position.z - d.c.z, hd = Math.sqrt(dx * dx + dz * dz);
      if (hd > r + (c.radius || 0.4)) continue;
      const base = c.position.y, top = base + (c.height || 1.7);
      if (d.c.y < base - 0.15 || d.c.y > top + 0.15) continue;
      d.hit.add(c);
      _t.set(c.position.x, d.c.y, c.position.z);
      _a.set(dx, 0, dz).normalize();
      hurt(e.ctx, c, HALO.dmg, 'cut', _t, _a);
      cutCombatant(e.ctx, c, _plane, _t, (c.radius || 0.4) + 0.3);
      burst(g, 'bloodless', _t, 0.6, _a);
      g.vfx?.flash?.(_t, 0xffb070, 0.5, 0.12);
    }
  }
  // spark fringe on the ring
  if (r < R && g.particles?.emit) {
    for (let k = 0; k < 6; k++) {
      const a = d.phase + k * TAU / 6 + e.age * 3;
      _p.set(d.c.x + Math.cos(a) * r, d.c.y, d.c.z + Math.sin(a) * r);
      HALO_SPARK.dir.set(Math.cos(a), 0.3, Math.sin(a));
      g.particles.emit('spark', _p, 1, HALO_SPARK);
    }
  }
  if (!d.push && e.age >= 0.4) {
    d.push = true;
    _p.copy(d.c); _p.y -= 0.1;
    g.pieces?.applyImpulseSphere?.(_p, R, 2.5, { up: 0.1, owner: e.owner, breakStatic: false });
    for (let k = 0; k < 5; k++) {
      const a = d.phase * 3 + k * TAU / 5;
      _p.set(d.c.x + Math.cos(a) * 3.5, d.c.y, d.c.z + Math.sin(a) * 3.5);
      burst(g, 'leafBurst', _p, 0.6, _up);
    }
  }
  return e.age < 0.6;
}
const haloCut = {
  id: 'halo_cut',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['slash', 'rift_whoosh']); },
  cancel(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  press(ctx) {
    ctx.state.armed = true;
    if (!ctx.local) haloFire(ctx);
  },
  hold(ctx) {
    const st = ctx.state; if (!st.armed) return;
    const v = ctx.hand.vel, hs = Math.hypot(v.x, v.z);
    st.charge = clamp01(hs / HALO.swing);
    if (tracked(ctx)) { if (hs > HALO.swing && Math.abs(v.y) < hs) haloFire(ctx); }
    else if (hs > HALO.deskSwing && ctx.t > 0.05) haloFire(ctx);
    if (st.armed) { gripPoint(ctx, 0, 0.02, -0.06, _p); glow(ctx, _p, 0.05 + 0.08 * st.charge, COL.halo, 0.7, 0.6); }
  },
  release(ctx) {
    const st = ctx.state; if (!st.armed) return;
    st.armed = false; st.charge = 0;
    if (!ctx.cancelled && desktop(ctx) && ctx.t < 0.35) haloFire(ctx);       // desktop click
  },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const c = pl.origin.clone();
    ars.entities.spawn(ctx, {
      key: 'halo_cut', cap: 2, life: 0.8, pos: c,
      data: { c, r: 0, hit: new Set(), cut: false, push: false, phase: (c.x * 0.37 + c.z * 0.11) % TAU },
      update: haloStep,
    });
    g.vfx?.ring?.(c, null, { color: HEX.halo, radius: HALO.R, life: HALO.grow + 0.05, width: 0.4 });
    g.vfx?.ring?.(c, null, { color: HEX.gold, radius: HALO.R * 1.04, life: HALO.grow + 0.15, width: 0.12 });
    g.vfx?.light?.(c, 0xff6050, 25, 0.3);
    g.audio?.play?.('slash', c, { volume: 1, pitch: 0.75 });
    g.audio?.play?.('rift_whoosh', c, { volume: 0.9, pitch: 1.2 });
  },
  model: makeModel((b) => {
    b.paint('#3a1a1e', 0.05, 0.6).torus(0.042, 0.008, [0, 0, 0.03], [0, 0, 0], TAU, 18, 6);           // wrist band
    b.paint('#ff4a3d', 1.0, 0.6).torus(0.085, 0.004, [0, 0.05, -0.05], [Math.PI / 2, 0, 0], TAU, 32, 4); // floating halo
    b.paint('#ffcf6a', 1.1, 0.6).torus(0.07, 0.002, [0, 0.05, -0.05], [Math.PI / 2, 0, 0], TAU, 32, 4);
    for (let i = 0; i < 4; i++) {
      const a = i * TAU / 4 + 0.4;
      b.paint('#ff7a5a', 1.2, 0.5).oct(0.009, [Math.cos(a) * 0.085, 0.05, -0.05 + Math.sin(a) * 0.085], null, [1, 0.5, 2.2]);
    }
  }),
};

// ===================================================================================================== severing_thread
// Deviations: a short drag (< 1 m, e.g. a tap) strings a default 5 m wire across your aim (raised 1 m when you aim
// at the ground) so the spell is usable without a second surface; a drag longer than 16 m is shortened to 16 m; AI
// casters always get the default wire. Debris cuts: pieces.slice(maxPieces 1, separation 1.5) on the plane through the
// wire and the piece's velocity, at most one every 0.15 s (scan 15 Hz); crossing hostile shots are destroyed and count
// as a cut. Sounds: 'sword_hit' snick, 'slash' on snap (string_tension n/a).
const THR = { max: 16, min: 1, life: 14, r: 0.25, dmg: 34, every: 1.5, snap: 8, pieceV: 3, tapLen: 5 };
const THR_SPARK = P_OPTS({ spread: 1, speed: [1, 3], size: [0.015, 0.035], life: [0.12, 0.3], color: 0xffd0a0, gravity: 0.5 });
const THR_KEY = 'severing_thread';
let _thrE = null;
function thrFx(e, p) {
  const g = e.ctx.game;
  g.vfx?.beam?.(e.data.a, e.data.b, { color: 0xffffff, width: 0.035, life: 0.1, jagged: false });
  g.particles?.emit?.('spark', p, 6, THR_SPARK);
  g.vfx?.flash?.(p, 0xffc0b0, 0.35, 0.1);
  g.audio?.play?.('sword_hit', p, { volume: 0.7, pitch: 1.9 });
}
function thrHit(c, p) {
  const e = _thrE, d = e.data, now = e.ctx.game.time.now;
  const last = d.last.get(c);
  if (last !== undefined && now - last < THR.every) return;
  d.last.set(c, now);
  _a.subVectors(d.b, d.a);
  _n.crossVectors(_a, _up);
  if (_n.lengthSq() < 1e-4) { _t.subVectors(p, d.a); _t.y = 0; _n.crossVectors(_a, _t); }
  if (_n.lengthSq() < 1e-6) _n.set(1, 0, 0);
  _n.normalize();
  _plane.setFromNormalAndCoplanarPoint(_n, d.a);
  hurt(e.ctx, c, THR.dmg, 'cut', p, _n);
  cutCombatant(e.ctx, c, _plane, p, (c.radius || 0.4) + 0.4);
  d.cuts++;
  thrFx(e, p);
}
function thrPieceCb(pc) {
  const e = _thrE, d = e.data;
  if (d.cand || pc.static || !pc.body || pc.heldBy || pc.radius < 0.12) return;
  if (kit.distPointSegment(pc.position, d.a, d.b) > pc.radius + 0.05) return;
  let lv; try { lv = pc.body.linvel(_lv); } catch (err) { return; }
  if (lv.x * lv.x + lv.y * lv.y + lv.z * lv.z < THR.pieceV * THR.pieceV) return;
  d.cand = pc; d.cv.set(lv.x, lv.y, lv.z);
}
function threadStep(e, dt) {
  const g = e.ctx.game, d = e.data, a = d.a, b = d.b;
  const k = Math.min(1, e.age / 0.2) * Math.min(1, (e.life - e.age) / 0.5);
  line(e.ctx, a, b, COL.thread, 0.007, 0.8 * k);
  line(e.ctx, a, b, COL.white, 0.0025, 0.6 * k);
  glow(e.ctx, a, 0.07, COL.thread, 0.9 * k, 0.6); glow(e.ctx, b, 0.07, COL.thread, 0.9 * k, 0.6);
  const gl = e.age % 1;
  if (gl < 0.35) { _p.lerpVectors(a, b, gl / 0.35); glow(e.ctx, _p, 0.09, COL.gold, 0.9 * k, 0.8); }
  _thrE = e;
  forEachAlongSegment(e.ctx, a, b, THR.r, thrHit);
  // hostile shots crossing the wire
  const list = g.projectiles?.list;
  if (list) {
    for (let i = 0; i < list.length; i++) {
      const p = list[i];
      if (!hostileProj(g, e.owner, p)) continue;
      if (kit.segSegDist(p.prev, p.pos, a, b) > THR.r + p.radius) continue;
      p.alive = false; d.cuts++;
      thrFx(e, p.pos);
    }
  }
  // flying debris
  d.pT -= dt; d.scanT -= dt;
  if (d.scanT <= 0 && d.pT <= 0 && g.pieces?.forEachInSphere) {
    d.scanT = 1 / 15;
    d.cand = null;
    g.pieces.forEachInSphere(d.mid, d.half + 1.5, thrPieceCb);
    const pc = d.cand; d.cand = null;
    if (pc && pieceAlive(pc)) {
      _a.subVectors(b, a); _n.crossVectors(_a, d.cv);
      if (_n.lengthSq() > 1e-6) {
        _n.normalize();
        // plane containing the wire direction and the velocity, through the closest wire point
        _plane.setFromNormalAndCoplanarPoint(_n, a);
        _plane.constant = -_n.dot(pc.position);
        g.pieces.slice(_plane, pc.position, pc.radius, { owner: e.owner, maxPieces: 1, separation: 1.5 });
        d.cuts++; d.pT = 0.15;
        thrFx(e, pc.position);
      }
    }
  }
  _thrE = null;
  return d.cuts < THR.snap;
}
function threadEnd(e, reason) {
  if (reason === 'clear') return;
  const g = e.ctx.game, d = e.data;
  burst(g, 'magicSparkle', d.mid, 0.6, null, '#ff5468');
  if (reason !== 'expired') {                                    // snapped
    g.vfx?.beam?.(d.a, d.b, { color: HEX.thread, width: 0.06, life: 0.2, jagged: true });
    g.audio?.play?.('slash', d.mid, { volume: 0.7, pitch: 1.8 });
  }
}
function thrAim(ctx, out, outN) {
  const s = aimSurface(ctx, 30, kit.Q.world);
  if (!s) return false;
  out.copy(s.point); if (outN) outN.copy(s.normal);
  return true;
}
function thrFire(ctx) {
  const st = ctx.state;
  st.mode = null; st.charge = 0;
  if (!st.hasA) { ctx.fizzle('target'); return; }
  const A = st.A, B = st.B;
  const okB = thrAim(ctx, B, null);
  let len = okB ? A.distanceTo(B) : 0;
  if (!ctx.local || len < THR.min) {
    // default wire: 5 m across the aim, 1 m above ground when aimed at the ground
    if (st.An.y > 0.6) A.addScaledVector(_up, 1.0);
    flatLook(ctx, _d); _r.crossVectors(_d, _up).normalize();
    B.copy(A).addScaledVector(_r, THR.tapLen / 2); A.addScaledVector(_r, -THR.tapLen / 2);
    len = THR.tapLen;
  } else if (len > THR.max) { B.sub(A).setLength(THR.max).add(A); len = THR.max; }
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  _d.subVectors(B, A).normalize();
  ctx.haptic(0.6, 50);
  ctx.cast(A, _d, len, null);
}
const severingThread = {
  id: 'severing_thread',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['sword_hit', 'slash']); const st = ctx.state; st.A = new THREE.Vector3(); st.B = new THREE.Vector3(); st.An = new THREE.Vector3(); },
  cancel(ctx) { ctx.state.mode = null; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state;
    st.mode = 'drag';
    st.hasA = thrAim(ctx, st.A, st.An);
    if (st.hasA) { ctx.sound('sword_hit', st.A, { volume: 0.35, pitch: 2.4 }); ctx.haptic(0.3, 20); }
    if (!ctx.local) thrFire(ctx);
  },
  hold(ctx) {
    const st = ctx.state; if (st.mode !== 'drag') return;
    if (!st.hasA) { if (ctx.t < 0.4) st.hasA = thrAim(ctx, st.A, st.An); return; }
    if (!thrAim(ctx, _s1, null)) {
      ctx.aim(_d, 0); _s1.copy(ctx.hand.aimPos).addScaledVector(_d, Math.min(30, st.A.distanceTo(ctx.hand.aimPos)));
    }
    let len = st.A.distanceTo(_s1);
    if (len > THR.max) { _s1.sub(st.A).setLength(THR.max).add(st.A); len = THR.max; }
    st.charge = clamp01(len / THR.max);
    line(ctx, st.A, _s1, COL.thread, 0.004, len >= THR.min ? 0.7 : 0.3);
    glow(ctx, st.A, 0.06, COL.thread, 0.9, 0.6); glow(ctx, _s1, 0.05, COL.gold, 0.8, 0.6);
    hapticPulse(ctx, 'thr', 0.2, 0.05 + 0.1 * st.charge, 8);
  },
  release(ctx) {
    const st = ctx.state; if (st.mode !== 'drag') return;
    if (ctx.cancelled) { st.mode = null; st.charge = 0; return; }
    thrFire(ctx);
  },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const a = pl.origin.clone(), b = pl.origin.clone().addScaledVector(pl.dir, pl.power);
    const mid = a.clone().add(b).multiplyScalar(0.5);
    ars.entities.spawn(ctx, {
      key: THR_KEY, cap: 2, life: THR.life, pos: mid,
      data: { a, b, mid, half: pl.power / 2, cuts: 0, last: new Map(), pT: 0, scanT: 0, cand: null, cv: new THREE.Vector3() },
      update: threadStep, end: threadEnd,
    });
    g.vfx?.beam?.(a, b, { color: HEX.thread, width: 0.05, life: 0.18, jagged: false });
    g.vfx?.flash?.(a, HEX.thread, 0.3, 0.12); g.vfx?.flash?.(b, HEX.thread, 0.3, 0.12);
    g.audio?.play?.('sword_hit', mid, { volume: 0.6, pitch: 2.2 });
    g.audio?.play?.('rift_whoosh', mid, { volume: 0.3, pitch: 2 });
  },
  model: makeModel((b) => {
    b.paint('#3a1a22', 0.05, 0.6).torus(0.04, 0.007, [0, 0, 0.03], [0, 0, 0], TAU, 18, 6);            // wrist band
    b.paint('#4a2a30', 0.1, 0.5).cyl(0.022, 0.022, 0.028, [0, 0.025, -0.05], [0, 0, Math.PI / 2], 14); // spool
    b.paint('#ff5468', 0.9, 0.5).cyl(0.016, 0.016, 0.03, [0, 0.025, -0.05], [0, 0, Math.PI / 2], 14);
    b.paint('#ffcf6a', 0.8, 0.8).cyl(0.026, 0.026, 0.004, [0.016, 0.025, -0.05], [0, 0, Math.PI / 2], 14)
      .cyl(0.026, 0.026, 0.004, [-0.016, 0.025, -0.05], [0, 0, Math.PI / 2], 14);
    b.paint('#ff8090', 1.4, 0.3).rod([0, 0.04, -0.05], [0, 0.03, -0.24], 0.0012, 0.0012, 4);       // the thread
    b.paint('#ffcf6a', 1.2, 0.6).cone(0.004, 0.02, [0, 0.03, -0.25], [-Math.PI / 2, 0, 0], 4);      // needle tip
  }),
};

// ===================================================================================================== dice_sever
// Deviations: the cube frame is the hand frame at the twist (desktop / AI: the view frame); the six planes are cut
// two per frame with pieces.slice(r × 1.05, separation 2.5, maxPieces 12), stopping at 27 fragments; the sphere may
// also catch a neighbouring piece. A combatant target takes 40 cut + onCut on the two central planes (vertical, the
// hand's X and Z axes). Twist = 75° wrist roll from the press (VR); desktop: hold 0.4 s on the target; AI: press.
// Fragments get a 1.5 m/s lift. Sounds: 'ui_click' ticks, 'stone_break' tumble (dice_rattle n/a).
const DICE = { range: 30, maxR: 3, twist: 75 * DEG, desk: 0.4, dmg: 40, frag: 27 };
const DICE_RING = { color: 0xffcf6a, radius: 1, life: 0.25, width: 0.05 };
const _corners = []; for (let i = 0; i < 8; i++) _corners.push(new THREE.Vector3());
const EDGES = [0, 1, 1, 3, 3, 2, 2, 0, 4, 5, 5, 7, 7, 6, 6, 4, 0, 4, 1, 5, 2, 6, 3, 7];
const _ax = [new THREE.Vector3(), new THREE.Vector3(), new THREE.Vector3()];
const _diceQ = new THREE.Quaternion(), _diceE = new THREE.Euler();
function diceAcquire(ctx) {
  const st = ctx.state, t = pickTarget(ctx, DICE.range);
  st.kind = null; st.piece = null; st.cmb = null;
  if (!t) return false;
  if (t.piece && pieceAlive(t.piece) && t.piece.radius <= DICE.maxR) { st.kind = 'piece'; st.piece = t.piece; st.tc.copy(t.piece.position); st.tr = t.piece.radius; return true; }
  const c = t.combatant;
  if (c && c !== ctx.owner && c.alive && ctx.game.isHostile(ctx.owner, c) && (c.height || 1.7) <= 6) {
    st.kind = 'c'; st.cmb = c; kit.aimPointOf(c, st.tc); st.tr = Math.max(c.radius || 0.4, (c.height || 1.7) * 0.5) * 0.9; return true;
  }
  return false;
}
/** Cube frame: tracked = hand quaternion (rolled by the twist), else yaw of the view. */
function diceFrame(ctx, outQ) {
  if (tracked(ctx) && ctx.hand?.quat) return outQ.copy(ctx.hand.quat);
  flatLook(ctx, _d);
  _diceE.set(0, Math.atan2(-_d.x, -_d.z), (ctx.state.charge || 0) * Math.PI / 2, 'YXZ');
  return outQ.setFromEuler(_diceE);
}
function diceCage(ctx, c, r, q, alpha) {
  for (let i = 0; i < 8; i++) _corners[i].set(i & 1 ? r : -r, i & 2 ? r : -r, i & 4 ? r : -r).applyQuaternion(q).add(c);
  for (let i = 0; i < EDGES.length; i += 2) line(ctx, _corners[EDGES[i]], _corners[EDGES[i + 1]], COL.dice, 0.012 + r * 0.004, alpha);
}
function diceFire(ctx) {
  const st = ctx.state; st.mode = null;
  if (!st.kind || (st.kind === 'piece' && !pieceAlive(st.piece)) || (st.kind === 'c' && !st.cmb.alive)) { st.charge = 0; ctx.fizzle('target'); return; }
  if (!ctx.commit()) { st.charge = 0; ctx.fizzle('mana'); return; }
  diceFrame(ctx, _diceQ);
  st.charge = 0;
  st.ex.q[0] = _diceQ.x; st.ex.q[1] = _diceQ.y; st.ex.q[2] = _diceQ.z; st.ex.q[3] = _diceQ.w; st.ex.c = st.kind === 'c' ? 1 : 0;
  ctx.haptic(0.9, 80);
  ctx.cast(st.tc, ctx.hand.aimDir, st.tr, st.ex);
  ctx.finish();
}
function diceStep(e) {
  const g = e.ctx.game, d = e.data, P = g.pieces;
  for (let k = 0; k < 2 && d.i < 6; k++, d.i++) {
    const axis = d.i >> 1, sgn = d.i & 1 ? 1 : -1;
    _n.copy(_ax[axis].set(axis === 0 ? 1 : 0, axis === 1 ? 1 : 0, axis === 2 ? 1 : 0)).applyQuaternion(d.q);
    _p.copy(d.c).addScaledVector(_n, sgn * d.r / 3);
    _plane.setFromNormalAndCoplanarPoint(_n, _p);
    if (!d.combat && P?.slice) d.frags += P.slice(_plane, d.c, d.r * 1.05, { owner: e.owner, separation: 2.5, maxPieces: 12 }) || 0;
    DICE_RING.radius = d.r * 1.15; g.vfx?.ring?.(_p, _n, DICE_RING);
    g.vfx?.flash?.(_p, 0xffe0a0, d.r * 0.5, 0.1);
    g.audio?.play?.('ui_click', _p, { volume: 0.8, pitch: 1.4 + 0.12 * d.i });
    if (d.frags >= DICE.frag - 1) d.i = 6;
  }
  if (d.i >= 6) {
    if (!d.done) {
      d.done = true;
      if (!d.combat) {
        P?.applyImpulseSphere?.(d.c, d.r * 1.4, 1.5, { up: 0.7, owner: e.owner, breakStatic: false });
        g.audio?.play?.('stone_break', d.c, { volume: 0.8, pitch: 1.4 });
      }
      burst(g, 'stoneChips', d.c, Math.min(1.5, 0.4 + d.r * 0.4));
    }
    return e.age < 0.3;
  }
  return true;
}
const diceSever = {
  id: 'dice_sever',
  costMode: 'cast',
  equip(ctx) {
    warm(ctx, ['ui_click', 'stone_break', 'slash']);
    const st = ctx.state; st.tc = new THREE.Vector3(); st.q = new THREE.Quaternion(); st.ex = { q: [0, 0, 0, 1], c: 0 };
  },
  cancel(ctx) { ctx.state.mode = null; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state;
    st.mode = 'aim'; st.charge = 0;
    st.roll0 = ctx.hand?.quat ? rollOf(ctx.hand.quat) : 0;
    const ok = diceAcquire(ctx);
    if (ok) ctx.sound('ui_click', st.tc, { volume: 0.5, pitch: 0.9 });
    if (!ctx.local) diceFire(ctx);
  },
  hold(ctx) {
    const st = ctx.state; if (st.mode !== 'aim') return;
    if (!st.kind && ctx.t < 1.2 && ready(ctx, 'dacq', 0.1)) { if (diceAcquire(ctx)) ctx.sound('ui_click', st.tc, { volume: 0.5, pitch: 0.9 }); }
    if (!st.kind) { st.charge = 0; return; }
    if (st.kind === 'piece') { if (!pieceAlive(st.piece)) { st.kind = null; return; } st.tc.copy(st.piece.position); } else if (st.cmb.alive) kit.aimPointOf(st.cmb, st.tc); else { st.kind = null; return; }
    let twist = 0;
    if (tracked(ctx)) {
      let dr = rollOf(ctx.hand.quat) - st.roll0;
      while (dr > Math.PI) dr -= TAU; while (dr < -Math.PI) dr += TAU;
      twist = Math.abs(dr) / DICE.twist;
    } else twist = ctx.t / DICE.desk;
    st.charge = clamp01(twist);
    diceFrame(ctx, st.q);
    diceCage(ctx, st.tc, st.tr * 1.05, st.q, 0.5 + 0.5 * st.charge);
    hapticPulse(ctx, 'dice', 0.2 - 0.12 * st.charge, 0.08 + 0.25 * st.charge, 10);
    if (twist >= 1) diceFire(ctx);
  },
  release(ctx) { const st = ctx.state; st.mode = null; st.charge = 0; },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const ex = pl.extra || {}, q = new THREE.Quaternion();
    if (Array.isArray(ex.q)) q.fromArray(ex.q).normalize();
    const c = pl.origin.clone(), r = clamp(pl.power || 0.5, 0.2, DICE.maxR);
    if (ex.c) {
      // the combatant nearest the cube centre: 40 cut + two central vertical cuts
      let best = null, bd = r + 0.8;
      forEachCombatant(ctx, c, r + 0.8, (cc, p, dd) => { if (dd < bd) { bd = dd; best = cc; } });
      if (best) {
        kit.aimPointOf(best, _t);
        hurt(ctx, best, DICE.dmg, 'cut', _t, pl.dir);
        for (let k = 0; k < 2; k++) {
          _n.set(k === 0 ? 1 : 0, 0, k === 0 ? 0 : 1).applyQuaternion(q); _n.y = 0;
          if (_n.lengthSq() < 1e-4) _n.set(1, 0, 0);
          _n.normalize();
          _plane.setFromNormalAndCoplanarPoint(_n, _t);
          cutCombatant(ctx, best, _plane, _t, r + 0.3);
        }
        burst(g, 'bloodless', _t, 0.8);
      }
    }
    ars.entities.spawn(ctx, {
      key: 'dice_sever', cap: 3, life: 1.5, pos: c,
      data: { c, r, q, i: 0, frags: 1, combat: !!ex.c, done: false },
      update: diceStep,
    });
    g.audio?.play?.('slash', c, { volume: 0.6, pitch: 1.6 });
  },
  model: makeModel((b) => {
    b.paint('#3a1a1e', 0.05, 0.6).torus(0.04, 0.007, [0, 0, 0.03], [0, 0, 0], TAU, 18, 6);            // wrist band
    const s = 0.028, cz = -0.07, cy = 0.04;
    b.paint('#ff6b57', 1.1, 0.5);
    for (let i = 0; i < 8; i++) {
      const x = i & 1 ? s : -s, y = i & 2 ? s : -s, z = i & 4 ? s : -s;
      if (!(i & 1)) b.rod([x, cy + y, cz + z], [s, cy + y, cz + z], 0.0022, 0.0022, 4);
      if (!(i & 2)) b.rod([x, cy + y, cz + z], [x, cy + s, cz + z], 0.0022, 0.0022, 4);
      if (!(i & 4)) b.rod([x, cy + y, cz + z], [x, cy + y, cz + s], 0.0022, 0.0022, 4);
    }
    b.paint('#ffcf6a', 0.6, 0.8).box(0.022, 0.022, 0.022, [0, cy, cz], [0.6, 0.6, 0]);              // the die
    b.paint('#ff2d40', 1.3, 0.3).sphere(0.004, [0, cy + 0.0125, cz], null, 6, 4);
    b.paint('#a07a30', 0.1, 0.6).rod([0, 0.0, -0.01], [0, 0.012, -0.045], 0.005, 0.004, 6);
  }),
};

// ===================================================================================================== heaven_sunder
// Deviations: the front calls kit.cutWorld every 10 m (r 12, centre 8 m above ground) but trenches only every
// second step (20 m apart, the r 12 trench walk overlaps) to keep terrain edits ≈ 4 Hz; the Colossus limb rule is
// its own onCut (a limb below 50 % is severed, otherwise it takes limb damage). The telegraph (a crimson ground line
// along the aim, replicated) must show 0.8 s before the cleave is accepted. VR: both hands above the head arms it,
// cleave = both hands moving down > 2.5 m/s; desktop: hold LMB ≥ 0.8 s then flick the mouse down or release; AI:
// press arms it and it cleaves after 0.8 s. Tilt ±20° from the sideways component of the swing. The sky blade is a
// pair of additive ribbons (sky-high crimson + gold core). Sounds: 'rift_whoosh', 'earth_rumble', 'explosion_big',
// 'parry' bell on hits (rift_tear / sunder n/a).
const SND = { len: 110, speed: 80, step: 10, R: 12, up: 8, band: 1.2, dmg: 75, arm: 0.8, tilt: 20 * DEG, trench: 2.2, tw: 1.2 };
const SND_TG = { tg: 1 }, SND_UNTG = { tg: -1 };
const SND_SPARK = P_OPTS({ spread: 0.5, speed: [2, 6], size: [0.03, 0.07], life: [0.4, 0.9], color: 0xffcf6a, gravity: 0.8 });
const _tgPts = new Float32Array(24 * 3);
function sndTelegraphStep(e) {
  const g = e.ctx.game, d = e.data, o = e.owner;
  if (!o || o.alive === false) return false;
  if (e.ctx.local) flatLook(e.ctx, d.F);
  const t = g.terrain, ox = o.position.x, oz = o.position.z;
  const n = 23, grow = Math.min(1, e.age / 0.5);
  let m = 0;
  for (let i = 0; i < n; i++) {
    const s = 1.5 + i * (SND.len / (n - 1)) * grow;
    const x = ox + d.F.x * s, z = oz + d.F.z * s;
    const y = t && t.inside(x, z) ? t.heightAt(x, z) + 0.15 : o.position.y;
    _tgPts[m++] = x; _tgPts[m++] = y; _tgPts[m++] = z;
  }
  const pulse = 0.6 + 0.4 * Math.sin(e.age * 14);
  poly(e.ctx, _tgPts, n, COL.sunder, 0.35, 0.55 * pulse, 0.3);
  poly(e.ctx, _tgPts, n, COL.gold, 0.08, 0.7, 0.8);
  return true;
}
function sndCombatants(e, s) {
  const g = e.ctx.game, d = e.data, owner = e.owner;
  const list = kit.combatantsCopy(g, _combat);
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (c === owner || !c.alive || d.hit.has(c) || (owner && !g.isHostile(owner, c))) continue;
    kit.aimPointOf(c, _t);
    _a.subVectors(_t, d.o);
    const along = _a.dot(d.F);
    if (along < -1 || along > s || along > SND.len) continue;
    const pd = Math.abs(d.plane.distanceToPoint(_t));
    if (pd > SND.band + (c.radius || 0.4) + (c.height > 4 ? c.height * 0.15 : 0)) continue;
    d.hit.add(c);
    hurt(e.ctx, c, SND.dmg, 'cut', _t, d.n);
    cutCombatant(e.ctx, c, d.plane, _t, Math.max(3, (c.height || 1.7) * 0.6));
    burst(g, 'bloodless', _t, 1.2, d.n);
    g.vfx?.flash?.(_t, 0xffd0c0, 1, 0.15);
    g.audio?.play?.('parry', _t, { volume: 1, pitch: 0.55 });
  }
}
function sndStep(e, dt) {
  const g = e.ctx.game, d = e.data, t = g.terrain;
  const s = Math.min(SND.len, SND.speed * e.age);
  // world cuts every 10 m the front passed
  while (d.steps * SND.step <= s && d.steps * SND.step <= SND.len) {
    _c.copy(d.o).addScaledVector(d.F, d.steps * SND.step);
    const gy = t && t.inside(_c.x, _c.z) ? t.heightAt(_c.x, _c.z) : d.o.y - 1.6;
    if (Math.abs(d.v.y) > 0.2) _c.addScaledVector(d.v, (gy + SND.up - _c.y) / d.v.y);        // stay on the plane
    const trench = d.steps % 2 === 0 ? SND.trench : 0;
    kit.cutWorld(g, d.plane, _c, SND.R, { owner: e.owner, trenchDepth: trench, trenchWidth: SND.tw, pushApart: 3 });
    _p.set(_c.x, gy + 0.3, _c.z);
    burst(g, 'emberShower', _p, 1.2, _up, '#ffcf6a');
    if (d.steps % 3 === 0) g.audio?.play?.('earth_rumble', _p, { volume: 0.8, pitch: 0.8 });
    d.steps++;
  }
  sndCombatants(e, s);
  // sky blade at the front
  if (s < SND.len) {
    _p.copy(d.o).addScaledVector(d.F, s);
    const gy = t && t.inside(_p.x, _p.z) ? t.heightAt(_p.x, _p.z) : d.o.y - 1.6;
    _a.set(_p.x, gy - 0.5, _p.z);
    _b.copy(_a).addScaledVector(d.v, 45 / Math.max(0.3, d.v.y));
    line(e.ctx, _a, _b, COL.sunder, 1.6, 0.75, 0, 1);
    line(e.ctx, _a, _b, COL.gold, 0.35, 0.9, 0, 1);
    glow(e.ctx, _a, 2.2, COL.sunder, 0.6, 0.4);
    if (g.particles?.emit) { _q.set(_p.x, gy + 0.4, _p.z); g.particles.emit('spark', _q, 4, SND_SPARK); }
    if (d.lightT-- <= 0) { d.lightT = 6; g.vfx?.light?.(_q.set(_p.x, gy + 3, _p.z), 0xff3050, 60, 0.2); }
  } else if (!d.ended) {
    d.ended = true;
    g.audio?.play?.('explosion_big', _p.copy(d.o).addScaledVector(d.F, SND.len), { volume: 0.7, pitch: 0.6 });
  }
  if (!d.skyDone && e.age > SND.len / SND.speed + 2.2) sndSky(e);
  return e.age < SND.len / SND.speed + 2.5;
}
function sndSky(e) {
  const g = e.ctx.game, d = e.data;
  if (d.skyDone) return;
  d.skyDone = true;
  if (g.sky?.mood === 'crimson') g.sky.setMood?.(d.prevMood && d.prevMood !== 'crimson' ? d.prevMood : 'day', 3);
}
function sndArm(ctx) {
  const st = ctx.state;
  if (st.tgUp) return;
  st.tgUp = true;
  flatLook(ctx, _d);
  ctx.cast(ctx.owner.position || ctx.hand.pos, _d, 1, SND_TG);
}
function sndDisarm(ctx) {
  const st = ctx.state;
  st.armT = -1; st.charge = 0;
  if (st.tgUp) { st.tgUp = false; flatLook(ctx, _d); ctx.cast(ctx.owner.position || ctx.hand.pos, _d, 1, SND_UNTG); }
}
function sndFire(ctx, lateral, down) {
  const st = ctx.state;
  st.mode = null;
  if (!ctx.commit()) { sndDisarm(ctx); ctx.fizzle('ult'); return; }
  st.tgUp = false; st.armT = -1; st.charge = 0;
  flatLook(ctx, _d);
  const tilt = clamp(Math.atan2(lateral, Math.max(0.5, down)), -SND.tilt, SND.tilt);
  headOf(ctx, _h);
  st.ex.tilt = tilt;
  ctx.haptic(1, 200); if (ctx.local) ctx.otherHand?.haptic?.(1, 200);
  ctx.cast(_h, _d, 1, st.ex);
  ctx.finish();
}
const heavenSunder = {
  id: 'heaven_sunder',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['rift_whoosh', 'earth_rumble', 'explosion_big', 'parry', 'charge_loop']); ctx.state.ex = { go: 1, tilt: 0 }; ctx.state.armT = -1; },
  unequip(ctx) { if (ctx.state.tgUp) sndDisarm(ctx); ctx.state.mode = null; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.mode = null; sndDisarm(ctx); },
  press(ctx) {
    const st = ctx.state;
    st.mode = 'raise'; st.armT = -1; st.tgUp = false;
    if (!ctx.local) { st.armT = 0; sndArm(ctx); }
  },
  hold(ctx, dt) {
    const st = ctx.state; if (st.mode !== 'raise') return;
    const h = ctx.hand, oh = ctx.otherHand;
    let raised;
    if (!ctx.local) raised = true;
    else if (desktop(ctx)) raised = true;
    else { headOf(ctx, _h); raised = h.pos.y > _h.y + 0.05 && (!oh || oh.pos.y > _h.y + 0.05); }
    if (st.armT < 0) {
      if (raised) { st.armT = 0; sndArm(ctx); ctx.sound('charge_loop', h.pos, { volume: 0.4, pitch: 0.6 }); }
    } else st.armT += dt;
    st.charge = st.armT < 0 ? 0 : clamp01(st.armT / SND.arm);
    // the crimson line climbing into the sky from the hands
    if (st.armT >= 0 && ctx.local) {
      if (oh && tracked(ctx)) _p.addVectors(h.pos, oh.pos).multiplyScalar(0.5); else gripPoint(ctx, 0, 0.05, -0.3, _p);
      _q.copy(_p).addScaledVector(_up, 0.3 + 60 * st.charge * st.charge);
      _a.copy(_p).addScaledVector(_up, 0.3);
      line(ctx, _a, _q, COL.sunder, 0.06 + 0.1 * st.charge, 0.8, 0, 1);
      glow(ctx, _q, 0.6 + 0.6 * st.charge, COL.sunder, 0.7, 0.5);
      hapticPulse(ctx, 'snd', 0.15 - 0.08 * st.charge, 0.15 + 0.4 * st.charge, 14);
    }
    if (st.armT < SND.arm) return;
    if (!ctx.local) { sndFire(ctx, 0, 1); return; }
    if (tracked(ctx)) {
      const vy = oh ? (h.vel.y + oh.vel.y) * 0.5 : h.vel.y;
      if (vy < -2.5) {
        flatLook(ctx, _d); _r.crossVectors(_d, _up);
        const lat = oh ? (h.vel.dot(_r) + oh.vel.dot(_r)) * 0.5 : h.vel.dot(_r);
        sndFire(ctx, lat, -vy);
      }
    } else if (h.vel.y < -0.6) {
      flatLook(ctx, _d); _r.crossVectors(_d, _up);
      sndFire(ctx, h.vel.dot(_r) * 0.5, -h.vel.y);
    }
  },
  release(ctx) {
    const st = ctx.state; if (st.mode !== 'raise') return;
    st.mode = null;
    if (!ctx.cancelled && desktop(ctx) && st.armT >= SND.arm) { sndFire(ctx, 0, 1); return; }
    sndDisarm(ctx);
  },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const ex = pl.extra || {};
    if (ex.tg) {
      ars.entities.clear('heaven_sunder_tg', ctx.owner);
      if (ex.tg > 0) {
        ars.entities.spawn(ctx, { key: 'heaven_sunder_tg', cap: 1, life: 8, pos: pl.origin, data: { F: pl.dir.clone().setY(0).normalize() }, update: sndTelegraphStep });
        g.audio?.play?.('rift_whoosh', pl.origin, { volume: 0.6, pitch: 0.5 });
      }
      return;
    }
    if (!ex.go) return;
    ars.entities.clear('heaven_sunder_tg', ctx.owner);
    const F = pl.dir.clone().setY(0);
    if (F.lengthSq() < 1e-6) F.set(0, 0, -1);
    F.normalize();
    const tilt = clamp(ex.tilt || 0, -SND.tilt, SND.tilt);
    const n0 = new THREE.Vector3().crossVectors(F, _up).normalize();
    const n = n0.clone().multiplyScalar(Math.cos(tilt)).addScaledVector(_up, -Math.sin(tilt)).normalize();
    const v = new THREE.Vector3().crossVectors(n, F).normalize();            // in-plane "up"
    if (v.y < 0) v.negate();
    const o = pl.origin.clone();
    const plane = new THREE.Plane().setFromNormalAndCoplanarPoint(n, o);
    const prevMood = g.sky?.mood || null;
    g.sky?.setMood?.('crimson', 0.6);
    ars.entities.spawn(ctx, {
      key: 'heaven_sunder', cap: 1, life: SND.len / SND.speed + 3, pos: o,
      data: { o, F, n, v, plane, steps: 0, hit: new Set(), prevMood, skyDone: false, ended: false, lightT: 0 },
      update: sndStep,
      end(e, reason) { if (reason !== 'clear') sndSky(e); else e.data.skyDone = true; },
    });
    g.audio?.play?.('rift_whoosh', o, { volume: 1.2, pitch: 0.45 });
    g.audio?.play?.('explosion_big', o, { volume: 0.6, pitch: 0.5 });
    g.vfx?.light?.(_p.copy(o).addScaledVector(F, 3), 0xff3050, 80, 0.4);
  },
  model: makeModel((b) => {
    b.paint('#1e1418', 0.05, 0.5).grip({ length: 0.26, r: 0.017, z: 0.02, wrap: '#ff2d55', bands: 6, pommel: 0.022 });
    b.paint('#ffcf6a', 0.8, 0.9).torus(0.03, 0.006, [0, 0, -0.115], [0, 0, 0], TAU, 20, 6);           // gold guard ring
    b.paint('#ff2d55', 1.2, 0.6).blade({ length: 0.62, width: 0.03, thick: 0.004, start: -0.12, curve: 0.02, tip: 0.1, edge: '#ffd0d8', edgeGlow: 1.4 });
  }),
};

export default [sunThread, ricochetRay, lanternSprite, dazzleClap, radiantCanopy, haloCut, severingThread, diceSever, heavenSunder];
