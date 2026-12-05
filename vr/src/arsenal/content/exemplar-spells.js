// Exemplar spells (reference implementations for content authors; see docs/ARSENAL-IMPL.md).
//   ember_breath  焔息   channel archetype, head-aimed breath with a comfort-safe origin
//   bolt_step     迅雷歩 custom hooks: punch gesture -> safe blink + replicated line strike
import * as THREE from 'three';
import {
  channel, kit, colorOf, desktop, nearHead, headOf, lookDir, forEachInCone, forEachAlongSegment, hurt,
  thrusting, isLocalPlayer, groundAt, burst,
} from '../lib/index.js';

const _o = new THREE.Vector3(), _d = new THREE.Vector3(), _p = new THREE.Vector3(), _q = new THREE.Vector3(), _h = new THREE.Vector3();
const _up = new THREE.Vector3(0, 1, 0);

// -------------------------------------------------------------------------------------------- ember_breath
// Spec deviations: damage is 1.8 per 0.1 s tick (= 18 dps) scaled by distance (kit.cone falloff k = 1..0.5);
// the 1.5 m/s push is a velocity change per tick (worldFX.impulse strength); sound 'fire_loop' (flame_roar n/a).
const BREATH = { range: 7, angle: 32, dps: 18, interval: 0.1 };
const FIRE_P = { dir: new THREE.Vector3(), spread: 0.18, speed: [4, 7], size: [0.05, 0.12], life: [0.25, 0.45], drag: 1.2, gravity: -0.15 };
const EMBER_P = { dir: new THREE.Vector3(), spread: 0.3, speed: [3, 6], size: [0.02, 0.04], life: [0.5, 0.9] };
const SMOKE_P = { dir: new THREE.Vector3(), spread: 0.4, speed: [0.6, 1.4], size: [0.4, 0.8], life: [1, 1.6], gravity: -0.1 };
const CONE_OPTS = { origin: null, dir: null, range: 7, angle: 32, samples: 3, heat: 0.35, impulse: 1.5, up: 0.1 };

/** Breath origin + direction: head mode (hand near the mouth, or desktop) never starts at the eyes. */
function breathRay(ctx, outO, outD) {
  const head = desktop(ctx) || nearHead(ctx, 0.25);
  if (head) {
    headOf(ctx, _h); lookDir(ctx, outD);
    outO.copy(_h).addScaledVector(outD, 0.55).addScaledVector(_up, -0.15);
  } else { ctx.origin(outO, 0.12); ctx.aim(outD, 4); }
  return head;
}

const emberBreath = {
  id: 'ember_breath',
  costMode: 'channel',
  ...channel({
    interval: BREATH.interval, sound: 'fire_loop', volume: 0.7,
    pitch: (ctx) => 0.85 + Math.min(0.5, ctx.t * 0.15),
    onStart(ctx) { ctx.sound('fireball_cast', null, { volume: 0.5, pitch: 0.7 }); },
    onTick(ctx) {
      const head = breathRay(ctx, _o, _d);
      const range = BREATH.range * (head ? 1.25 : 1);
      // world: heat (ignites grass / wood, melts ice, dries wet targets) + a small push; kit.cone auto-replicates
      CONE_OPTS.origin = _o; CONE_OPTS.dir = _d; CONE_OPTS.range = range;
      kit.cone(ctx, CONE_OPTS);
      // damage: wet targets take half (heat above already dries them for the next tick)
      forEachInCone(ctx, _o, _d, range, BREATH.angle, (c, p, dist, k) => {
        const wet = c.status && c.status.wet > 0.2;
        hurt(ctx, c, BREATH.dps * BREATH.interval * k * (wet ? 0.5 : 1), 'fire', p, _d);
        if (c.status && !wet && (ctx.authority !== false || c === ctx.game.player)) { c.status.burn = Math.max(c.status.burn || 0, 3); c.status.burnSource = ctx.owner; }
      });
      // pooled light 1.5 m down the stream (never at the head)
      _p.copy(_o).addScaledVector(_d, 1.5);
      ctx.game.vfx?.light?.(_p, 0xff9a3a, 14, 0.16);
      ctx.haptic(0.15, 20);
    },
    onFrame(ctx, dt) {
      const g = ctx.game, P = g.particles; if (!P?.emit) return;
      breathRay(ctx, _o, _d);
      // small flame sprites for the first metre, bigger further out; smoke only beyond 3 m
      FIRE_P.dir.copy(_d); EMBER_P.dir.copy(_d); SMOKE_P.dir.copy(_d);
      const n = Math.random() < dt * 60 ? 1 : 0;
      FIRE_P.size[0] = 0.05; FIRE_P.size[1] = 0.12;
      P.emit('fire', _o, 1 + n, FIRE_P);
      _p.copy(_o).addScaledVector(_d, 1.2);
      FIRE_P.size[0] = 0.18; FIRE_P.size[1] = 0.4;
      P.emit('fire', _p, 1, FIRE_P);
      if (Math.random() < dt * 20) P.emit('ember', _o, 1, EMBER_P);
      if (Math.random() < dt * 6) { _p.copy(_o).addScaledVector(_d, 3.5); P.emit('smoke', _p, 1, SMOKE_P); }
    },
  }),
};

// -------------------------------------------------------------------------------------------- bolt_step
// Spec deviations: the punch may happen any time while the trigger is held (VR); AI casters "punch" by
// pressing (no gesture). Arrival push 3 m/s (spec "300" ÷ 100). Destination snaps to ground or a static
// top via groundAt; Player.teleportSafe picks the nearest free spot; no free spot = fizzle, no mana spent.
const BOLT = { range: 14, stop: 0.6, radius: 1.6, damage: 24, arrivalDv: 3, arrivalDmg: 8 };
const BOLT_EXTRA = { to: [0, 0, 0] };

function boltAttempt(ctx) {
  const g = ctx.game, st = ctx.state;
  if (st.done) return; st.done = true;
  const desk = desktop(ctx);
  const o = desk ? g.rig.head : ctx.hand.aimPos;
  if (desk) _d.copy(g.rig.headForward); else _d.copy(ctx.hand.aimDir);
  _d.y = Math.max(-0.5, Math.min(0.5, _d.y)); _d.normalize();          // a step, not a flight
  const hit = kit.raycast(g, o, _d, BOLT.range, kit.Q.solid, ctx.owner);
  const dist = hit ? Math.max(0, hit.distance - BOLT.stop) : BOLT.range;
  if (dist < 1.2) { ctx.fizzle('target'); return; }
  _p.copy(o).addScaledVector(_d, dist);
  _p.y = groundAt(g, _p, 1.5, 8);
  if (!isFinite(_p.y) || (g.terrain && !g.terrain.inside(_p.x, _p.z))) { ctx.fizzle('target'); return; }
  const owner = ctx.owner;
  _q.copy(owner.position);                                    // feet before the step
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  let ok = false;
  if (isLocalPlayer(ctx)) ok = g.player.teleportSafe(_p);
  else if (typeof owner.teleport === 'function') { owner.teleport(_p); ok = true; }
  else if (owner.position) { owner.position.copy(_p); ok = true; }
  if (!ok) { // refund: mana back, cooldown cleared
    owner.mana = Math.min(owner.maxMana ?? 1e9, (owner.mana ?? 0) + (ctx.def.cost || 0));
    if (ctx.caster?.cooldowns) ctx.caster.cooldowns[ctx.side] = 0;
    ctx.fizzle('target'); return;
  }
  BOLT_EXTRA.to[0] = owner.position.x; BOLT_EXTRA.to[1] = owner.position.y; BOLT_EXTRA.to[2] = owner.position.z;
  ctx.haptic(0.9, 90);
  _o.copy(_q);
  ctx.cast(_o, _d, 1, BOLT_EXTRA);
}

const boltStep = {
  id: 'bolt_step',
  costMode: 'cast',
  press(ctx) {
    ctx.state.done = false;
    ctx.state.charge = 0.3;
    if (desktop(ctx) || !ctx.local) boltAttempt(ctx);          // desktop click / AI caster: no punch gesture
  },
  hold(ctx) {
    if (ctx.state.done) return;
    ctx.state.charge = 0.3 + 0.7 * Math.min(1, ctx.t / 0.4);
    if (ctx.t > 0.05 && thrusting(ctx, 2)) boltAttempt(ctx);
    // crackle at the fist while armed
    if (ctx.spells?.fx && Math.random() < 0.3) { ctx.origin(_p, 0.05); ctx.game.particles?.emit?.('spark', _p, 1, SPARK); }
  },
  release(ctx) { ctx.state.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, ex = pl.extra; if (!ex || !ex.to) return;
    const a = _o.copy(pl.origin).addScaledVector(_up, 1.0);
    const b = _p.set(ex.to[0], ex.to[1] + 1.0, ex.to[2]);
    const col = colorOf(ctx.def).getHex();
    g.vfx?.beam?.(a, b, { color: col, width: 0.3, life: 0.35 });
    g.vfx?.flash?.(a, 0xe4dcff, 1.2, 0.2);
    g.vfx?.ring?.(_h.set(ex.to[0], ex.to[1] + 0.1, ex.to[2]), null, { color: 0x9a7bff, radius: 3, life: 0.5 });
    g.audio?.play?.('lightning', a, { volume: 0.9, pitch: 1.2 });
    g.audio?.play?.('teleport', b, { volume: 0.7 });
    forEachAlongSegment(ctx, a, b, BOLT.radius, (c, p) => {
      hurt(ctx, c, BOLT.damage, 'shock', p, pl.dir);          // worldFX.damage applies the wet ×1.6
      if (c.status && (ctx.authority !== false || c === g.player)) c.status.shock = Math.max(c.status.shock || 0, 0.8);
      burst(g, 'shockHit', p, 0.7);
    });
    // scorch dry grass along the line (4 samples)
    for (let i = 1; i <= 4; i++) {
      _q.lerpVectors(pl.origin, _h, i / 5);
      g.fire?.ignite?.(_q, 0.8, 0.4, ctx.owner);
    }
    g.worldFX?.impulse?.(_h, 3, BOLT.arrivalDv, { owner: ctx.owner, damage: ctx.authority !== false ? BOLT.arrivalDmg : 0 });
  },
};
const SPARK = { dir: new THREE.Vector3(0, 1, 0), spread: 1, speed: [0.5, 2], size: [0.02, 0.04], life: [0.1, 0.25], color: 0xe4dcff };

export default [emberBreath, boltStep];
