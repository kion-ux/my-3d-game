// Thrown weapons, shields and charms:
//   piercing_stakes  穿ち杭    3-charge javelin: knocks enemies off their feet, lands as a burnable pole
//   bursting_shuriken 爆ぜ手裏剣 fan of sticky stars, hold to detonate them all
//   gyre_light_ring  廻光輪    rev-and-fling ring that chain-bounces between enemies
//   ram_shield       衝角盾    block / bash / sprint-ram shield
//   throwable_fort   投げ砦    throw it, it unfolds into an iron wall; trigger recalls it
//   ember_stride     火渡りの符  fire-proof + burning footprints
//   echo_talisman    反響の符   stores damage taken, releases it as a shockwave
//   rubble_halo      瓦解の符   broken pieces fly back as mana
//
// Deviations (summary; details above each def):
//   piercing_stakes: 3 charges are tracked per hand (2.5 s each), knock 3+0.15v m/s (max 10), poles live 15 s (max 9).
//   bursting_shuriken: VR detonation needs the hand roughly still (< 1.2 m/s) for 0.4 s.
//   gyre_light_ring: rev = seconds held (wrist circling not read); the ring ends after its last bounce instead of
//     flying home; no grass skimming.
//   ram_shield: ram gauge refills at 0.75/s; bash/ram damage is hurt() + shove() (velocity changes) not worldFX.impulse.
//   throwable_fort: stabbing into the ground is not a gesture (throw it at the ground instead); no recall damage on
//     the fly-out; wall is 12 s.
//   ember_stride: gesture = hand at least 0.7 m below the head.
//   echo_talisman: release by punch (VR) or click (desktop) or automatically at the cap.
//   rubble_halo: cooldown (30 s) starts when the 18 s buff ends; mote merging adds to the next arriving mote.
import * as THREE from 'three';
import {
  thrown, shield, charm, makeModel, kit, colorOf, desktop, tracked, arsenalOf, forEachCombatant, forEachInCone,
  forEachAlongSegment, hurt, shove, burst, hapticPulse, show, heldPose, startCooldown, gripPoint, headOf, ticks,
  thrusting, throwVelocity, motion, groundAt, overlapsPlayer, pieceAlive, fxCtx, lock, locked, AIM_HOLD, AIM_DESKTOP_PITCH,
} from '../lib/index.js';

const _p = new THREE.Vector3(), _d = new THREE.Vector3(), _v = new THREE.Vector3(), _c = new THREE.Vector3();
const _t = new THREE.Vector3(), _a = new THREE.Vector3();
const _q = new THREE.Quaternion();
const _up = new THREE.Vector3(0, 1, 0), _Z = new THREE.Vector3(0, 0, 1);
const _plane = new THREE.Plane();
const _size = new THREE.Vector3();
const _hits = new WeakMap();                                   // combatant -> last time it was rammed / swept

// ===================================================================================== piercing_stakes
const STAKE = { max: 3, recharge: 2.5, poleLife: 15, poleMax: 9 };
const stakesBase = thrown({
  base: 14, gain: 2.4, maxSpeed: 50, conjure: 0.15, spawn: [0, 0, -0.35], sound: 'tk_throw',
  projectile(fctx, pl) {
    const g = fctx.game, speed = pl.power;
    return {
      style: 'arrow', size: 0.9, radius: 0.06, gravity: 1, damage: 12 + 0.5 * speed, dmgType: 'impact', life: 6,
      color: '#b08a5a', haloColor: '#6a4a2a', emissive: 0.1, hitSound: 'wood_hit',
      trail: { color: '#c9b08a', width: 0.02 },
      onHit(_f, p, hit) {
        _d.copy(p.vel).normalize();
        if (hit.kind === 'combatant' && hit.target) {
          shove(fctx, hit.target, _d, Math.min(10, 3 + 0.15 * speed), 0.25);
          burst(g, 'woodSplinters', hit.point, 0.7, _d);
        } else if (hit.kind === 'world') {
          g.pieces?.applyImpulseSphere?.(hit.point, 0.8, Math.min(10, 0.3 * speed), { dir: _d, coneCos: -1, owner: p.owner });
          burst(g, 'woodSplinters', hit.point, 0.5, _d);
          if (!hit.piece || hit.piece.static !== false) embedPole(fctx, hit.point, _d);
        }
        return undefined;
      },
    };
  },
  onThrow(ctx) { ctx.state.stakes = (ctx.state.stakes ?? STAKE.max) - 1; },
});
function embedPole(fctx, point, dir) {
  const g = fctx.game, P = g.pieces, ars = arsenalOf(g);
  if (!P?.spawnBox || !ars) return;
  _c.copy(point).addScaledVector(dir, -0.4);
  _size.set(0.1, 0.1, 1.6);
  if (overlapsPlayer(g, _c, _size)) return;
  _q.setFromUnitVectors(_Z, dir);
  const piece = P.spawnBox({ pos: _c.clone(), quat: _q.clone(), size: _size.clone(), material: 'wood', static: true, color: '#b08a5a' });
  if (!piece) return;
  ars.entities.spawn(fctx, {
    key: 'piercing_stakes_pole', cap: STAKE.poleMax, life: STAKE.poleLife, pos: point,
    update(e) { return pieceAlive(piece); },
    end() { try { P.remove(piece); } catch (err) { g.reportError?.('stake pole', err); } },
  });
  g.audio?.play?.('wood_hit', point, { volume: 0.9, pitch: 0.8 });
}
const stakes = {
  id: 'piercing_stakes',
  override: { cooldown: 0.4 },                       // charges (below) pace the throws; the catalogue cooldown is per charge
  desktopPitch: -0.5,
  costMode: 'cast',
  ...stakesBase,
  equip(ctx) { stakesBase.equip(ctx); ctx.state.stakes = STAKE.max; ctx.state.rech = 0; },
  press(ctx) {
    if ((ctx.state.stakes ?? STAKE.max) <= 0) { ctx.fizzle('empty'); return; }
    stakesBase.press(ctx);
  },
  update(ctx, dt) {
    const st = ctx.state;
    if ((st.stakes ?? STAKE.max) < STAKE.max) {
      st.rech = (st.rech || 0) + dt;
      if (st.rech >= STAKE.recharge) { st.rech = 0; st.stakes = (st.stakes ?? 0) + 1; ctx.sound('pickup', null, { volume: 0.3, pitch: 1.5 }); }
    } else st.rech = 0;
    st.charge = (st.stakes ?? STAKE.max) / STAKE.max;
    stakesBase.update(ctx, dt);
  },
  model: makeModel((b) => {
    b.paint('#a8814f', 0, 0.15).rod([0, 0, 0.25], [0, 0, -0.62], 0.016, 0.014, 7);                // shaft
    b.paint('#3a2a20', 0, 0.2).cone(0.03, 0.2, [0, 0, -0.74], [-Math.PI / 2, 0, 0], 7);            // fire-hardened tip
    b.paint('#d8c8a0', 0, 0.1);
    for (const z of [-0.5, -0.46, -0.42]) b.cyl(0.021, 0.021, 0.012, [0, 0, z], [Math.PI / 2, 0, 0], 8);   // cord binding
    b.paint('#c0452a', 0.2, 0.1).box(0.05, 0.005, 0.05, [0, 0, 0.2]);                            // tail feather tab
  }),
};

// ===================================================================================== bursting_shuriken
const SHUR = { hold: 0.4, still: 1.2, speed: 30, fan: 7 * Math.PI / 180, perTarget: 4, cap: 12, popGap: 0.06, life: 20 };
const SHUR_KEY = 'bursting_shuriken';
function shurikenThrow(ctx, fast) {
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  throwVelocity(ctx, _d, 30, 0, 30);
  gripPoint(ctx, 0, 0.02, -0.12, _p);
  ctx.haptic(0.5, 30);
  ctx.sound('whoosh', _p, { volume: 0.6, pitch: 1.5 });
  ctx.cast(_p, _d, SHUR.speed, { n: fast ? 5 : 3 });
}
function shurikenDetonate(ctx) {
  const ars = arsenalOf(ctx.game);
  if (!ars || !ars.entities.find(SHUR_KEY, ctx.owner)) return false;
  startCooldown(ctx, 1.5);
  ctx.haptic(0.9, 80);
  ctx.cast(ctx.hand.pos, ctx.hand.aimDir, 1, SHUR_BOOM);
  return true;
}
const SHUR_BOOM = { boom: 1 };
function starStick(fctx, p, hit) {
  const g = fctx.game, ars = arsenalOf(g);
  if (!ars || hit.kind === 'expire' || hit.kind === 'water') return;
  const tgt = (hit.kind === 'combatant' && hit.target) || null;
  if (tgt) {
    let n = 0;
    for (const e of ars.entities.list) if (e.key === SHUR_KEY && e.data.tgt === tgt) n++;
    if (n >= SHUR.perTarget) { burst(g, 'shockHit', hit.point, 0.2, null, '#ff8fb0'); return; }
  }
  const e = ars.entities.spawn(fctx, {
    key: SHUR_KEY, cap: SHUR.cap, life: SHUR.life, pos: hit.point,
    data: { tgt, off: tgt ? new THREE.Vector3().copy(hit.point).sub(tgt.position) : null, pop: -1, ph: Math.random() * 6 },
    update: starUpdate,
  });
  if (e) { g.audio?.play?.('stone_hit', hit.point, { volume: 0.3, pitch: 2 }); }
}
function starUpdate(e, dt) {
  const d = e.data, g = e.ctx.game;
  if (d.tgt) { if (!d.tgt.alive) return false; e.pos.copy(d.tgt.position).add(d.off); }
  if (d.pop >= 0) {
    d.pop -= dt;
    if (d.pop <= 0) {
      kit.explode(e.ctx, e.pos, { radius: 1.6, force: 3, damage: 9, crater: 0, vfx: 'magic', sound: false });
      burst(g, 'shockHit', e.pos, 0.5, null, '#ff8fb0');
      g.vfx?.flash?.(e.pos, 0xff8fb0, 0.8, 0.12);
      g.audio?.play?.('explosion_small', e.pos, { volume: 0.5, pitch: 1.6 });
      return false;
    }
  }
  const fx = e.ctx.spells?.fx;
  if (fx) {
    const c = colorOf(e.def) || e.def._col, pulse = 0.5 + 0.5 * Math.sin(e.age * (6 + e.age) + d.ph);
    fx.glows.add(e.pos.x, e.pos.y, e.pos.z, 0.05 + 0.03 * pulse, c.r, c.g, c.b, 0.6 + 0.4 * pulse, 0.8);
  }
  return true;
}
const shuriken = {
  id: 'bursting_shuriken',
  desktopPitch: -0.4,
  costMode: 'cast',
  equip(ctx) { ctx.state.threw = false; ctx.state.done = false; },
  unequip(ctx) { arsenalOf(ctx.game)?.entities.clear(SHUR_KEY, ctx.owner); show(ctx, 1); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state;
    st.threw = false; st.done = false; st.still = 0; st.charge = 0;
    if (tracked(ctx) && ctx.hand.speed > 1.8) { st.threw = true; shurikenThrow(ctx, ctx.hand.speed > 4); }
  },
  hold(ctx, dt) {
    const st = ctx.state;
    if (st.threw || st.done) return;
    if (desktop(ctx) || ctx.hand.speed < SHUR.still) st.still = (st.still || 0) + dt; else st.still = 0;
    st.charge = Math.min(1, st.still / SHUR.hold);
    if (st.still >= SHUR.hold) {
      st.charge = 0;
      if (shurikenDetonate(ctx)) st.done = true;
    }
  },
  release(ctx) {
    const st = ctx.state; st.charge = 0;
    if (ctx.cancelled || st.threw || st.done) return;
    st.threw = true;
    shurikenThrow(ctx, false);
  },
  update(ctx, dt) { show(ctx, 1); heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g);
    if (pl.extra?.boom) {
      let i = 0;
      if (ars) for (const e of ars.entities.list) if (e.key === SHUR_KEY && e.owner === ctx.owner && e.alive) e.data.pop = SHUR.popGap * (++i);
      g.audio?.play?.('ui_click', pl.origin, { volume: 0.7, pitch: 2 });
      return;
    }
    const P = g.projectiles; if (!P?.spawn) return;
    const fctx = fxCtx(ctx), n = pl.extra?.n || 3;
    for (let i = 0; i < n; i++) {
      _q.setFromAxisAngle(_up, (i - (n - 1) / 2) * SHUR.fan);
      _v.copy(pl.dir).applyQuaternion(_q).multiplyScalar(pl.power);
      const pr = P.spawn('custom', pl.origin, _v, ctx.owner, {
        style: 'disc', radius: 0.07, size: 0.1, gravity: 0.3, damage: 4, dmgType: 'cut', life: 3, spin: 30,
        color: '#ff8fb0', haloColor: '#ffd0e0', emissive: 0.7, trail: { color: '#ff8fb0', width: 0.012 },
        onHit(p, hit) { starStick(fctx, p, hit); return undefined; },
      });
      if (pr) pr.authority = ctx.authority !== false;
    }
  },
  // three stars fanned out of the top of the fist like a hand of cards, pinched by the thumb (faces ±X)
  model: makeModel((b) => {
    for (let i = 0; i < 3; i++) {
      const f = (i - 1) * 0.36, a = 0.3 + i * 0.25, x = (i - 1) * 0.0062;
      const y = Math.sin(f) * 0.06 + 0.006, z = -0.037 - Math.cos(f) * 0.06;
      b.paint('#ff8fb0', 0.35, 0.8);
      b.box(0.006, 0.09, 0.02, [x, y, z], [a, 0, 0]); b.box(0.006, 0.02, 0.09, [x, y, z], [a, 0, 0]);
      b.box(0.006, 0.065, 0.02, [x, y, z], [a + Math.PI / 4, 0, 0]); b.box(0.006, 0.02, 0.065, [x, y, z], [a + Math.PI / 4, 0, 0]);
      b.paint('#ffffff', 1, 0.5).sphere(0.011, [x, y, z], [0.55, 1, 1]);
    }
  }),
};

// ===================================================================================== gyre_light_ring
const RING = { speed: 32, range: 12, dmg: 12 };
const ring = {
  id: 'gyre_light_ring',
  desktopPitch: -0.4,
  costMode: 'cast',
  equip(ctx) { ctx.state.holding = false; },
  unequip(ctx) { ctx.state.holding = false; ctx.state.charge = 0; show(ctx, 1); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.holding = false; ctx.state.charge = 0; },
  press(ctx) { ctx.state.holding = true; ctx.state.rev = 0; },
  hold(ctx) {
    const st = ctx.state; if (!st.holding) return;
    st.rev = Math.min(1, ctx.t); st.charge = st.rev;
    hapticPulse(ctx, 'rev', 0.12, 0.1 + 0.3 * st.rev, 15);
  },
  release(ctx) {
    const st = ctx.state;
    if (!st.holding) return;
    st.holding = false; st.charge = 0;
    if (ctx.cancelled) return;
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    throwVelocity(ctx, _d, RING.speed, 0, RING.speed);
    gripPoint(ctx, 0, 0, -0.12, _p);
    ctx.haptic(0.7, 50);
    ctx.sound('slash', _p, { volume: 0.7, pitch: 1.4 });
    ctx.cast(_p, _d, RING.speed, { rev: Math.round(st.rev * 100) / 100 });
    st.rev = 0;
  },
  update(ctx, dt) {
    const st = ctx.state, cd = (ctx.caster?.cooldowns?.[ctx.side] ?? 0) > 0;
    show(ctx, cd ? 0.2 : 1);
    if (st.holding && st.rev > 0.05) {                       // spinning glow on the finger
      const fx = ctx.spells?.fx, c = colorOf(ctx.def);
      if (fx) { gripPoint(ctx, 0, 0, -0.06, _p); fx.glows.add(_p.x, _p.y, _p.z, 0.04 + 0.06 * st.rev, c.r, c.g, c.b, 0.5 + 0.5 * st.rev, 0.6); }
    }
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, P = g.projectiles; if (!P?.spawn) return;
    const fctx = fxCtx(ctx), rev = pl.extra?.rev || 0, max = Math.round(2 + 4 * rev);
    let n = 0, slices = 0;
    _v.copy(pl.dir).multiplyScalar(RING.speed);
    const pr = P.spawn('custom', pl.origin, _v, ctx.owner, {
      style: 'disc', radius: 0.16, size: 0.24, gravity: 0, damage: RING.dmg, dmgType: 'cut', life: 6, maxDist: 160, spin: 25,
      color: '#9fe8ff', haloColor: '#d8f6ff', emissive: 0.9, trail: { color: '#9fe8ff', width: 0.05 }, hitSound: 'sword_hit',
      onHit(p, hit) {
        if (hit.kind === 'expire' || hit.kind === 'water') return undefined;
        let best = null, bd = 1e9;
        if (hit.kind === 'combatant' && hit.target) {
          n++;
          kit.hurtAs(g, p.owner, p.authority, hit.target, RING.dmg * 0.2 * n, 'cut', hit.point, p.vel);
          p.hits.push(hit.target);
        } else {
          n++;
          if (hit.piece && slices < 3 && g.pieces?.slice) {
            slices++;
            _plane.setFromNormalAndCoplanarPoint(_up, hit.point);
            g.pieces.slice(_plane, hit.point, 1.1, { owner: p.owner, maxPieces: 3 });
          }
          const vn = p.vel.dot(hit.normal); p.vel.addScaledVector(hit.normal, -2 * vn);
          p.pos.addScaledVector(hit.normal, 0.12);
          p.hits.length = 0;
        }
        g.vfx?.ring?.(hit.point, p.vel, { color: 0x9fe8ff, radius: 0.7, life: 0.25 });
        burst(g, 'shockHit', hit.point, 0.35, null, '#9fe8ff');
        g.audio?.play?.('magic_generic', hit.point, { volume: 0.6, pitch: 1 + 0.18 * n });
        if (n >= max) return undefined;
        if (hit.kind === 'combatant') {
          forEachCombatant(fctx, hit.point, RING.range, (c, pt, d) => {
            if (p.hits.indexOf(c) >= 0 || d >= bd) return;
            bd = d; best = c; _t.copy(pt);
          });
          if (best) { p.vel.copy(_t).sub(p.pos).setLength(RING.speed); }
          else { p.vel.negate(); p.hits.length = 0; }
        }
        return 'continue';
      },
    });
    if (pr) pr.authority = ctx.authority !== false;
  },
  model: makeModel((b) => {
    b.paint('#9fe8ff', 0.5, 1).torus(0.1, 0.012, [0, 0, -0.06], null, Math.PI * 2, 32, 6);
    b.paint('#d8f6ff', 0.9, 1);
    for (let i = 0; i < 4; i++) { const a = i * Math.PI / 2; b.box(0.09, 0.006, 0.006, [0, 0, -0.06], [0, 0, a]); }
    b.paint('#5fa8c0', 0.6, 0.6);
    for (let i = 0; i < 8; i++) { const a = i * Math.PI / 4 + 0.2; b.box(0.012, 0.012, 0.012, [Math.cos(a) * 0.1, Math.sin(a) * 0.1, -0.06], [0, 0, a]); }
    b.paint('#6a7a88', 0, 0.3).box(0.02, 0.05, 0.02, [0, -0.06, 0.02]);
  }),
};

// ===================================================================================== ram_shield
const RAM = { gauge: 3, refill: 0.75, tick: 0.12, bash: 2.2 };
const ramBase = shield({
  radius: 0.5, offset: 0.14, parrySpeed: 1.5, parryWindow: 0.2, reflectSpeed: 1.2, reflectPower: 1, charges: 0,
  bash: { speed: RAM.bash, lockout: 0.8 }, thrustSpeed: RAM.bash,
  onBlock(ctx) { ctx.haptic(0.6, 50); },
  onBash(ctx, k) { ramBash(ctx, k); },
  onRelease(ctx, held) { if (desktop(ctx) && held < 0.3 && !ctx.state.ramming && !locked(ctx, 'bash')) { lock(ctx, 'bash', 0.8); ramBash(ctx, 1); } },
  onUpdate(ctx, dt) {
    const st = ctx.state, g = ctx.game;
    if (st.gauge === undefined) st.gauge = RAM.gauge;
    const trig = ctx.hand.buttons?.trigger?.pressed;
    if (ctx.local && trig && g.rig?.sprint && st.gauge > 0) {
      st.gauge -= dt; st.ramming = true;
      const m = motion(ctx); if (m) m.speedScale *= 1.15;
      if (ticks(ctx, 'ram', RAM.tick, dt)) {
        if (desktop(ctx)) _d.copy(g.rig.headForward); else _d.copy(ctx.hand.aimDir);
        _d.y = 0; if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1); _d.normalize();
        headOf(ctx, _p); _p.y -= 0.5; _p.addScaledVector(_d, 1);
        ctx.cast(_p, _d, 1, RAM_EXTRA);
        ctx.haptic(0.5, 40);
      }
    } else {
      st.ramming = false;
      st.gauge = Math.min(RAM.gauge, st.gauge + dt * RAM.refill);
    }
    st.charge = st.gauge / RAM.gauge;
  },
  onExecute(ctx, pl) {
    const g = ctx.game, ex = pl.extra;
    if (ex?.bash) {
      const k = pl.power, now = g.time.now;
      forEachInCone(ctx, pl.origin, pl.dir, 3.5, 53, (c, p) => {
        hurt(ctx, c, 16 * k, 'impact', p, pl.dir);
        shove(ctx, c, pl.dir, Math.min(14, 7 * k), 0.2);
        _hits.set(c, now);
      });
      g.pieces?.applyImpulseSphere?.(_c.copy(pl.origin).addScaledVector(pl.dir, 1), 1.4, Math.min(14, 7 * k), { dir: pl.dir, coneCos: 0, owner: ctx.owner, breakStatic: true });
      _p.copy(pl.origin).addScaledVector(pl.dir, 0.9);
      burst(g, 'dustPuff', _p, 0.8, pl.dir); burst(g, 'stoneChips', _p, 0.5, pl.dir);
      g.vfx?.ring?.(_p, pl.dir, { color: 0xc9793a, radius: 1.4, life: 0.3 });
      g.audio?.play?.('hammer_hit', _p, { volume: 0.9, pitch: 0.9 });
      if (ctx.local) ctx.haptic(1, 90);
    } else if (ex?.ram) {
      const now = g.time.now;
      const n = g.pieces?.applyImpulseSphere?.(pl.origin, 1.6, 10, { dir: pl.dir, coneCos: -0.2, owner: ctx.owner, breakStatic: true }) || 0;
      forEachCombatant(ctx, pl.origin, 1.5, (c, p) => {
        if (now - (_hits.get(c) ?? -9) < 0.6) return;
        _hits.set(c, now);
        hurt(ctx, c, 20, 'impact', p, pl.dir);
        shove(ctx, c, pl.dir, 8, 0.2);
        burst(g, 'dustPuff', p, 0.5, pl.dir);
      });
      if (n > 0) { burst(g, 'stoneChips', pl.origin, 0.6, pl.dir); burst(g, 'dustPuff', pl.origin, 0.9, pl.dir); g.audio?.play?.('stone_break', pl.origin, { volume: 0.7, pitch: 0.9 }); }
      else burst(g, 'dustPuff', pl.origin, 0.3, _up);
    }
  },
});
const RAM_EXTRA = { ram: 1 };
const BASH_EXTRA = { bash: 1 };
function ramBash(ctx, k) {
  if (ctx.state.ramming) return;
  ctx.origin(_p, 0.3);
  _d.copy(desktop(ctx) ? ctx.game.rig.headForward : ctx.hand.aimDir);
  ctx.haptic(1, 80);
  ctx.cast(_p, _d, k, BASH_EXTRA);
}
const ramShield = {
  id: 'ram_shield',
  // the board faces the XR target ray like the ward (AIM_HOLD); the fist closes on a handle along the fist channel
  modelOffset: AIM_HOLD, mirrorLeft: true, desktopPitch: AIM_DESKTOP_PITCH,
  costMode: 'cast',
  ...ramBase,
  equip(ctx) { ramBase.equip(ctx); ctx.state.gauge = RAM.gauge; ctx.state.ramming = false; },
  model: makeModel((b) => {
    b.paint('#c9793a', 0.05, 0.35).box(0.34, 0.38, 0.03, [0, 0.07, -0.115]);
    b.box(0.24, 0.24, 0.03, [0, -0.15, -0.115], [0, 0, Math.PI / 4]);                        // tapered lower wedge
    b.paint('#8a5a2a', 0, 0.3).box(0.36, 0.03, 0.04, [0, 0.27, -0.115]);                     // top rail
    b.box(0.03, 0.62, 0.04, [0, 0.0, -0.115]);                                               // spine
    b.paint('#4a4a52', 0.1, 0.9).cone(0.075, 0.2, [0, 0.03, -0.215], [-Math.PI / 2, 0, 0], 10);  // iron ram boss
    b.cyl(0.085, 0.085, 0.02, [0, 0.03, -0.135], [Math.PI / 2, 0, 0], 12);
    b.paint('#d8c8a0', 0, 0.75);
    for (let i = 0; i < 8; i++) { const a = i * Math.PI / 4; b.sphere(0.012, [Math.cos(a) * 0.14, 0.03 + Math.sin(a) * 0.14, -0.135]); }
    b.shieldMount({ face: -0.095, color: '#5a3a22' });                                       // handle + standoffs
  }),
};

// ===================================================================================== throwable_fort
const FORT = { key: 'throwable_fort', life: 12, size: new THREE.Vector3(2.6, 1.9, 0.25), hp: 220, ret: 30 };
const FORT_OFF = { shield: 0 }, FORT_THROW = { fort: 1 }, FORT_RECALL = { recall: 1 };
const fortBase = shield({
  radius: 0.45, offset: 0.14, parrySpeed: 1.5, parryWindow: 0.2, reflectSpeed: 1.2, reflectPower: 1, charges: 0, thrustSpeed: 2.5,
  onPress(ctx) { if (ctx.state.out) ctx.cast(ctx.hand.pos, ctx.hand.aimDir, 1, FORT_RECALL); },
  onThrust(ctx) { if (!ctx.state.out) fortThrow(ctx); },
  onRelease(ctx, held) { if (desktop(ctx) && held > 0.35 && !ctx.state.out) fortThrow(ctx); },
  onExecute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g);
    if (pl.extra?.fort) fortSpawn(ctx, pl);
    else if (pl.extra?.recall && ars) {
      const e = ars.entities.find(FORT.key, ctx.owner);
      if (e && e.data.mode !== 'return') {
        if (e.data.piece && pieceAlive(e.data.piece)) { g.pieces.remove(e.data.piece); e.data.piece = null; }
        const fp = fortProj(e.data);
        if (fp) { e.pos.copy(fp.pos); fp.alive = false; }
        e.data.p = null;
        e.data.mode = 'return'; e.data.hits.length = 0;
        burst(g, 'dustPuff', e.pos, 0.6);
        g.audio?.play?.('whoosh', e.pos, { volume: 0.8, pitch: 1.5 });
      }
    }
  },
});
function fortThrow(ctx) {
  if (!ctx.commit()) { ctx.fizzle('cooldown'); return; }
  const speed = throwVelocity(ctx, _d, 12, 2, 30);
  gripPoint(ctx, 0, 0, -0.3, _p);
  ctx.haptic(0.8, 70);
  ctx.cast(ctx.hand.pos, ctx.hand.aimDir, 1, FORT_OFF);               // lowers the held ward on every peer
  ctx.cast(_p, _d, speed, FORT_THROW);
}
function fortSpawn(ctx, pl) {
  const g = ctx.game, P = g.projectiles, ars = arsenalOf(g); if (!P?.spawn || !ars) return;
  const fctx = fxCtx(ctx);
  ctx.state.out = true;
  let ent = null;
  const deploy = (point) => {
    if (!ent || !ent.alive) return;
    const hand = ent.ctx.hand;
    _d.copy(point).sub(ent.owner.position || point); _d.y = 0;
    if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1); _d.normalize();
    const gy = groundAt(g, point, 1.5, 6);
    _c.set(point.x, Math.max(gy, point.y - 1) + FORT.size.y / 2, point.z);
    if (!g.pieces?.spawnBox || overlapsPlayer(g, _c, FORT.size)) { ent.data.mode = 'return'; ent.pos.copy(point); return; }
    _q.setFromAxisAngle(_up, Math.atan2(_d.x, _d.z));
    const piece = g.pieces.spawnBox({ pos: _c.clone(), quat: _q.clone(), size: FORT.size.clone(), material: 'iron', static: true, hp: FORT.hp, color: '#e8d8a0' });
    if (!piece) { ent.data.mode = 'return'; ent.pos.copy(point); return; }
    ent.data.mode = 'wall'; ent.data.piece = piece; ent.pos.copy(_c);
    ent.life = ent.age + FORT.life;
    burst(g, 'dustPuff', _c, 1.4); burst(g, 'stoneChips', _c, 0.6);
    g.vfx?.ring?.(point, _up, { color: 0xe8d8a0, radius: 2, life: 0.4 });
    g.audio?.play?.('hammer_hit', point, { volume: 1, pitch: 0.7 });
    if (hand?.haptic && ent.ctx.local) hand.haptic(0.8, 80);
  };
  _v.copy(pl.dir).multiplyScalar(pl.power);
  const token = { fort: 1 };                                          // pooled slot identity (see fortProj)
  const p = P.spawn('custom', pl.origin, _v, ctx.owner, {
    data: token, style: 'disc', radius: 0.45, size: 0.45, gravity: 0.6, damage: 16, dmgType: 'impact', life: 3, spin: 8,
    color: '#e8d8a0', haloColor: '#fff0c0', emissive: 0.3, trail: { color: '#e8d8a0', width: 0.04 }, hitSound: 'stone_hit',
    onHit(pr, hit) {
      if (hit.kind === 'expire') { if (ent && ent.data.mode === 'fly') { ent.data.mode = 'return'; ent.pos.copy(pr.pos); } return undefined; }
      _d.copy(pr.vel).normalize();
      g.pieces?.applyImpulseSphere?.(hit.point, 1.2, 10, { dir: _d, coneCos: -1, owner: pr.owner });
      deploy(hit.point);
      return undefined;
    },
  });
  if (p) p.authority = ctx.authority !== false;
  ent = ars.entities.spawn(fctx, {
    key: FORT.key, cap: 1, life: 8, pos: pl.origin,
    data: { mode: 'fly', p, token, piece: null, hits: [] },
    update: fortUpdate,
    end(e) {
      const d = e.data;
      if (d.piece && pieceAlive(d.piece)) { try { g.pieces.remove(d.piece); } catch (err) { g.reportError?.('fort', err); } }
      const fp = fortProj(d); if (fp) fp.alive = false;
      d.p = null;
      e.ctx.state.out = false;
    },
  });
  if (!ent) ctx.state.out = false;
}
// The fort's own projectile, or null once its pooled slot was freed (and maybe reused by another projectile).
function fortProj(d) { const p = d.p; return p && p.alive && p.data === d.token ? p : null; }
function fortUpdate(e, dt) {
  const d = e.data, g = e.ctx.game;
  if (d.mode === 'fly') { const fp = fortProj(d); if (fp) e.pos.copy(fp.pos); else if (!d.p) return false; return true; }
  if (d.mode === 'wall') {
    if (!pieceAlive(d.piece)) return false;
    return true;
  }
  // return: fold and fly back at 30 m/s, damaging along the path
  const hand = e.ctx.hand; if (!hand) return false;
  _t.copy(e.pos);
  _a.subVectors(hand.pos, e.pos);
  const dist = _a.length();
  if (dist < 0.5) { burst(g, 'magicSparkle', hand.pos, 0.3, null, '#e8d8a0'); g.audio?.play?.('pickup', hand.pos, { volume: 0.7, pitch: 1.2 }); return false; }
  e.pos.addScaledVector(_a, Math.min(dist, FORT.ret * dt) / dist);
  e.life = Math.max(e.life, e.age + 1);
  forEachAlongSegment(e.ctx, _t, e.pos, 0.5, (c, p) => {
    if (d.hits.indexOf(c) >= 0) return;
    d.hits.push(c);
    hurt(e.ctx, c, 10, 'impact', p, _a);
    shove(e.ctx, c, _a.normalize(), 4, 0.2);
    burst(g, 'dustPuff', p, 0.4);
  });
  const fx = e.ctx.spells?.fx;
  if (fx) fx.glows.add(e.pos.x, e.pos.y, e.pos.z, 0.18, 0.9, 0.85, 0.6, 0.9, 0.6);
  return true;
}
const fort = {
  id: 'throwable_fort',
  modelOffset: AIM_HOLD, mirrorLeft: true, desktopPitch: AIM_DESKTOP_PITCH,
  costMode: 'cast',
  ...fortBase,
  equip(ctx) { fortBase.equip(ctx); ctx.state.out = false; },
  unequip(ctx) {
    arsenalOf(ctx.game)?.entities.clear(FORT.key, ctx.owner);
    ctx.state.out = false; show(ctx, 1);
    fortBase.unequip(ctx);
  },
  update(ctx, dt) {
    const st = ctx.state;
    if (st.out) { show(ctx, 0); heldPose(ctx, dt); return; }
    show(ctx, 1);
    fortBase.update(ctx, dt);
  },
  model: makeModel((b) => {
    // domed disc facing −Z (the ward / throw direction), back face 4 cm beyond the knuckles
    b.paint('#e8d8a0', 0.1, 0.45).lathe([[0.001, -0.12], [0.1, -0.11], [0.16, -0.095], [0.175, -0.087]], null, [Math.PI / 2, 0, 0], 24);
    b.paint('#8a7a50', 0.1, 0.8).torus(0.175, 0.012, [0, 0, -0.089], null, Math.PI * 2, 28, 6);
    b.paint('#b0a070', 0.1, 0.45);
    for (let i = 0; i < 3; i++) {                                        // folded hinged panels
      const a = i * Math.PI * 2 / 3 + Math.PI / 2;
      b.box(0.08, 0.1, 0.012, [Math.cos(a) * 0.12, Math.sin(a) * 0.12, -0.1], [0, 0, a - Math.PI / 2]);
    }
    b.paint('#fff0c0', 0.5, 0.7).box(0.05, 0.07, 0.02, [0, 0, -0.123]);                      // keystone emblem
    b.shieldMount({ face: -0.107, color: '#6a4a2a' });
  }),
};

// ===================================================================================== ember_stride
const EMBER = { speed: 1.5, every: 0.25, behind: 1.2 };
const emberBase = charm({
  active: {
    duration: 14, clear: ['burn'], damageTypes: { fire: 0 }, color: '#ff9340',
    tick(b, dt) {
      const o = b.owner, g = b.sys.game, d = b.data;
      if (!d.pv) { d.pv = new THREE.Vector3().copy(o.position); d.acc = 0; d.air = 0; return; }
      const mx = o.position.x - d.pv.x, mz = o.position.z - d.pv.z;
      d.pv.copy(o.position);
      const len = Math.hypot(mx, mz), sp = len / Math.max(dt, 1e-4);
      d.acc += dt;
      if (sp > EMBER.speed && d.acc >= EMBER.every) {
        d.acc = 0;
        _p.set(o.position.x - mx / len * EMBER.behind, o.position.y + 0.1, o.position.z - mz / len * EMBER.behind);
        g.fire?.ignite?.(_p, 1, 0.9, o);
        g.worldFX?.heat?.(_p, 1, 0.4, o);
        burst(g, 'emberShower', _p, 0.4);
      }
      if (typeof o.grounded === 'boolean') {
        if (!o.grounded) d.air += dt;
        else {
          if (d.air > 0.35) {
            _p.copy(o.position);
            g.fire?.ignite?.(_p, 2.5, 1, o); g.worldFX?.heat?.(_p, 2.5, 0.6, o);
            g.vfx?.ring?.(_c.copy(_p).addScaledVector(_up, 0.1), _up, { color: 0xff9340, radius: 2.5, life: 0.5 });
            burst(g, 'fireHit', _p, 0.8);
            g.audio?.play?.('fireball_cast', _p, { volume: 0.5, pitch: 1.2 });
          }
          d.air = 0;
        }
      }
    },
  },
  gesture(ctx) { return headOf(ctx, _p).y - ctx.hand.pos.y > 0.7; },
  onActivate(ctx) {
    ctx.game.audio?.play?.('fireball_cast', ctx.owner.position, { volume: 0.5, pitch: 0.8 });
    burst(ctx.game, 'emberShower', ctx.owner.position, 0.8);
  },
});
const ember = {
  id: 'ember_stride',
  ...emberBase,
  // a lacquered toggle in the fist; the charm tag hangs out of the bottom of the fist (little-finger end) on a cord
  model: makeModel((b) => {
    b.paint('#3a2418', 0, 0.35).cyl(0.0115, 0.0125, 0.1, [0, 0, -0.004], [Math.PI / 2, 0, 0], 8);
    b.paint('#ff9340', 0.6, 0.5).sphere(0.012, [0, 0, -0.06], null, 8, 6);                    // ember bead (thumb end)
    b.paint('#8a5a3a', 0, 0.1).cyl(0.003, 0.003, 0.034, [0, 0, 0.061], [Math.PI / 2, 0, 0], 5); // cord
    b.paint('#2a1c16', 0, 0.2).rbox(0.012, 0.06, 0.12, 0.3, [0, 0, 0.138]);                    // tag
    for (const x of [0.0065, -0.0065]) {                                                       // emblem on both faces
      b.paint('#ff9340', 0.9, 0.5).sphere(0.014, [x * 0.6, 0, 0.128], [0.45, 1, 1]);
      b.box(0.004, 0.03, 0.006, [x, 0, 0.128]); b.box(0.004, 0.006, 0.03, [x, 0, 0.128]);
      b.paint('#ffd29a', 0.9, 0.5).box(0.004, 0.02, 0.006, [x, 0, 0.163], [x > 0 ? 0.5 : -0.5, 0, 0]);
    }
  }),
};

// ===================================================================================== echo_talisman
const ECHO = { cap: 60, take: 0.6, decay: 3, decayAfter: 6, id: 'echo_talisman:store' };
function echoStore(ctx) {
  const g = ctx.game, owner = ctx.owner, ars = arsenalOf(g);
  if (!ars || owner.alive === false) return null;
  let b = ars.buffs.get(owner, ECHO.id);
  if (!b) {
    b = ars.buffs.add(owner, ECHO.id, {
      duration: Infinity,
      data: { stored: 0, last: -99, off: null, sides: new Set() },
      tick(bb, dt) {
        const d = bb.data;
        if (d.stored > 0 && g.time.now - d.last > ECHO.decayAfter) d.stored = Math.max(0, d.stored - ECHO.decay * dt);
      },
      onEnd(bb) { if (bb.data.off) { bb.data.off(); bb.data.off = null; } },
    });
    const d = b.data;
    d.off = g.events?.on?.('damage', (e) => {
      if (e && e.target === owner && e.amount > 0) { d.stored = Math.min(ECHO.cap, d.stored + ECHO.take * e.amount); d.last = g.time.now; }
    });
  }
  return b;
}
function echoRelease(ctx, b) {
  const c = ctx.caster?.cooldowns?.[ctx.side] ?? 0;
  if (c > 0 || b.data.stored < 5) return false;
  const s = Math.round(b.data.stored);
  b.data.stored = 0; ctx.state.arm = 0;
  startCooldown(ctx, 4);
  ctx.haptic(1, 120);
  kit.aimPointOf(ctx.owner, _p);
  ctx.cast(_p, _up, 1, { s });
  return true;
}
const echo = {
  id: 'echo_talisman',
  costMode: 'cast',
  equip(ctx) { const b = echoStore(ctx); b?.data.sides.add(ctx.side); ctx.state.arm = 0; },
  unequip(ctx) {
    heldPose(ctx, 0);
    const b = arsenalOf(ctx.game)?.buffs.get(ctx.owner, ECHO.id);
    if (!b) return;
    b.data.sides.delete(ctx.side);
    if (b.data.sides.size === 0) b.end('removed');
  },
  cancel(ctx) { ctx.state.arm = 0; },
  press(ctx) {
    const b = echoStore(ctx);
    if (!b || b.data.stored < 5) { ctx.fizzle('empty'); return; }
    if (desktop(ctx)) { echoRelease(ctx, b); return; }
    ctx.state.arm = ctx.game.time.now;                       // VR: punch within 1.2 s
  },
  update(ctx, dt) {
    const st = ctx.state, g = ctx.game;
    const b = echoStore(ctx);
    if (b) {
      if (!b.data.sides.has(ctx.side)) b.data.sides.add(ctx.side);
      const k = b.data.stored / ECHO.cap;
      st.charge = k;
      if (k > 0.05) {
        const fx = ctx.spells?.fx;
        if (fx) {
          const c = colorOf(ctx.def); gripPoint(ctx, 0, 0, 0.15, _p);
          fx.glows.add(_p.x, _p.y, _p.z, 0.03 + 0.06 * k, c.r, c.g, c.b, 0.3 + 0.7 * k, 0.5);
        }
        hapticPulse(ctx, 'hum', 0.25 - 0.18 * k, 0.05 + 0.2 * k, 12);
      }
      if (ctx.local || ctx.authority !== false) {
        if (st.arm && g.time.now - st.arm > 1.2) st.arm = 0;
        if (st.arm && tracked(ctx) && thrusting(ctx, 2.2)) echoRelease(ctx, b);
        else if (b.data.stored >= ECHO.cap && ctx.local) echoRelease(ctx, b);
      }
    }
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, s = pl.extra?.s || 10;
    kit.explode(ctx, pl.origin, { radius: 6, damage: Math.max(6, s), force: Math.min(18, 4 + 0.25 * s), selfDamage: false, vfx: 'magic', sound: false });
    g.grass?.push?.(pl.origin, 6, 1.2);
    _c.copy(ctx.owner.position).addScaledVector(_up, 0.15);
    g.vfx?.ring?.(_c, _up, { color: 0xffd98a, radius: 6, life: 0.6, width: 0.3 });
    burst(g, 'magicSparkle', _c, 1.2, _up, '#ffd98a');
    g.audio?.play?.('explosion_big', pl.origin, { volume: 0.8, pitch: 1.3 });
    g.audio?.play?.('ward_block', pl.origin, { volume: 0.8, pitch: 0.6 });
  },
  // a hand bell: wooden handle in the fist, the bronze bell below the little-finger end, mouth away from the hand
  model: makeModel((b) => {
    b.paint('#6a4a2a', 0, 0.3).cyl(0.0125, 0.0115, 0.11, [0, 0, -0.002], [Math.PI / 2, 0, 0], 8);   // handle
    b.sphere(0.014, [0, 0, -0.062], [1, 1, 0.8], 8, 6);                                         // top knob
    b.paint('#b8863a', 0.1, 0.85).lathe([[0.001, 0.06], [0.03, 0.055], [0.05, 0.02], [0.065, -0.03], [0.07, -0.05]], [0, 0, 0.12], [-Math.PI / 2, 0, 0], 16);   // bell
    b.paint('#ffd98a', 0.7, 0.9).torus(0.07, 0.006, [0, 0, 0.17], null, Math.PI * 2, 20, 5);
    b.paint('#ffd98a', 0.9, 0.5).sphere(0.014, [0, 0, 0.165]);                                // clapper
    b.paint('#8a6a44', 0, 0.3).torus(0.0135, 0.004, [0, 0, 0.056], null, Math.PI * 2, 10, 4);  // collar
  }),
};

// ===================================================================================== rubble_halo
const HALO = { duration: 18, cooldown: 30, range: 16, flight: 0.4, mana: 4, manaCap: 40, key: 'rubble_mote', gate: 8 };
const HALO_ON = { halo: 1 };
function haloMote(ctx, b, point) {
  const g = ctx.game, ars = arsenalOf(g), d = b.data;
  if (!ars || !ctx.hand) return;
  if (ars.entities.count(HALO.key, ctx.owner) >= HALO.gate) { d.pending = (d.pending || 0) + 1; return; }
  const hand = ctx.hand, owner = ctx.owner, authority = ctx.authority !== false;
  ars.entities.spawn(ctx, {
    key: HALO.key, cap: HALO.gate, life: HALO.flight + 0.3, pos: point,
    data: { from: new THREE.Vector3().copy(point) },
    update(e, dt) {
      const k = Math.min(1, e.age / HALO.flight), ee = e.data.from;
      _v.copy(ee).lerp(hand.pos, k * k * (3 - 2 * k));
      _v.y += Math.sin(k * Math.PI) * 0.7;
      e.pos.copy(_v);
      const fx = e.ctx.spells?.fx;
      if (fx) fx.glows.add(_v.x, _v.y, _v.z, 0.05, 0.85, 0.7, 0.4, 0.9, 0.7);
      if (e.age >= HALO.flight) {
        if (authority && b.alive) {
          const now = g.time.now;
          if (now - d.win > 1) { d.win = now; d.gain = 0; }
          const want = HALO.mana * (1 + (d.pending || 0)); d.pending = 0;
          const add = Math.min(want, HALO.manaCap - d.gain);
          if (add > 0 && owner.mana !== undefined) { owner.mana = Math.min(owner.maxMana ?? 100, owner.mana + add); d.gain += add; }
          d.n = (d.n || 0) + 1;
          if (d.n % 10 === 0) { if (typeof owner.heal === 'function') owner.heal(5); }
        }
        if (e.ctx.local) hand.haptic?.(0.3, 20);
        g.audio?.play?.('stone_hit', hand.pos, { volume: 0.2, pitch: 1.6 + Math.min(1, (d.n || 0) * 0.05) });
        return false;
      }
      return true;
    },
  });
}
const halo = {
  id: 'rubble_halo',
  costMode: 'cast',
  equip(ctx) { ctx.state.on = false; },
  unequip(ctx) {
    // swapped away while the halo runs: update() will not see the buff end, so book the cooldown now
    // (remaining buff time + 30 s). The caster keeps it per entry id and restores it on re-equip.
    if (ctx.state.on) {
      const b = arsenalOf(ctx.game)?.buffs?.get?.(ctx.owner, 'rubble_halo');
      ctx.state.on = false; startCooldown(ctx, (b ? Math.max(0, b.left || 0) : 0) + HALO.cooldown);
    }
    heldPose(ctx, 0);
  },
  press(ctx) {
    const ars = arsenalOf(ctx.game);
    if (!ars) return;
    if (ars.buffs.has(ctx.owner, 'rubble_halo') || (ctx.caster?.cooldowns?.[ctx.side] ?? 0) > 0) { ctx.fizzle('active'); return; }
    if (tracked(ctx) && ctx.hand.pos.y < headOf(ctx, _p).y + 0.05) { ctx.fizzle('gesture'); return; }
    ctx.state.on = true;
    ctx.haptic(0.6, 60);
    ctx.cast(ctx.hand.pos, ctx.hand.aimDir, 1, HALO_ON);
  },
  update(ctx, dt) {
    const st = ctx.state, ars = arsenalOf(ctx.game);
    if (st.on && ars && !ars.buffs.has(ctx.owner, 'rubble_halo')) {
      st.on = false; startCooldown(ctx, HALO.cooldown);           // cooldown starts at expiry
    }
    st.charge = st.on ? 1 : 0;
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const fctx = fxCtx(ctx), owner = ctx.owner;
    const old = ars.buffs.get(owner, 'rubble_halo'); if (old) old.end('replaced');
    const b = ars.buffs.add(owner, 'rubble_halo', {
      duration: HALO.duration, color: '#d9b36c', data: { off: null, win: -9, gain: 0, n: 0, pending: 0, ring: 0 },
      tick(bb, dt) {
        bb.data.ring -= dt;
        if (bb.data.ring <= 0) {
          bb.data.ring = 1.4;
          g.vfx?.ring?.(_c.copy(owner.position).addScaledVector(_up, 0.05), _up, { color: 0xd9b36c, radius: 1.3, life: 0.9, width: 0.06 });
        }
      },
      onEnd(bb) { if (bb.data.off) { bb.data.off(); bb.data.off = null; } },
    });
    if (!b) return;
    b.data.off = g.events?.on?.('piece:break', (e) => {
      if (!e || !e.point || !b.alive || owner.alive === false) return;
      if (e.point.distanceToSquared(owner.position) > HALO.range * HALO.range) return;
      haloMote(fctx, b, e.point);
    });
    g.audio?.play?.('earth_rumble', owner.position, { volume: 0.5, pitch: 1.3 });
    burst(g, 'dustPuff', owner.position, 0.8);
  },
  model: makeModel((b) => {
    b.paint('#8d8a84', 0, 0.2).torus(0.055, 0.016, [0, 0, 0], null, Math.PI * 2, 18, 7);          // stone ring
    b.paint('#d9b36c', 0.9, 0.6).lathe([[0.001, -0.004], [0.04, -0.004], [0.042, 0.004], [0.001, 0.004]], null, [Math.PI / 2, 0, 0], 16);
    b.paint('#6a4a2a', 0, 0.1).cyl(0.004, 0.004, 0.1, [0, 0.09, 0], null, 5);                     // cord
    b.paint('#a89a84', 0, 0.2).box(0.02, 0.02, 0.02, [0.05, 0.05, 0], [0.3, 0.4, 0.2]);
  }),
};

export default [stakes, shuriken, ring, ramShield, fort, ember, echo, halo];
