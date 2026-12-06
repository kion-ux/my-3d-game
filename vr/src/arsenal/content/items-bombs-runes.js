// Bombs + runes (9 entries; see docs/ARSENAL-IMPL.md):
//   rime_blossom 霜華玉  tack_charge 粘爆玉  burst_pod 爆ぜ莢  soot_veil 煤煙玉  iron_hail 鉄霰玉  devour_orb 鋳潰し玉
//   storm_fence 雷柵紋   maw_glyph 呑地紋   sling_glyph 投石紋
// General deviations: sounds limited to the engine list (squelch/beep/whistle/voidHum... -> closest names).
import * as THREE from 'three';
import {
  bomb, rune, makeModel, kit, arsenalOf, forEachCombatant, forEachAlongSegment, forEachInCone, hurt, shove, burst,
  groundAt, overlapsPlayer, rope, fxCtx,
} from '../lib/index.js';

const _p = new THREE.Vector3(), _v = new THREE.Vector3(), _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3();
const _w = new THREE.Vector3(), _u = new THREE.Vector3();
const _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion();
const _up = new THREE.Vector3(0, 1, 0);
const DEG = Math.PI / 180, TAU = Math.PI * 2;

function glowAt(ctx, p, size, r, g, b, a = 0.9) { ctx.spells?.fx?.glows?.add(p.x, p.y, p.z, size, r, g, b, a, 0.8); }
function spawnProj(ctx, pl, opts) {
  const P = ctx.game.projectiles; if (!P?.spawn) return null;
  const o = { style: 'rock', radius: 0.12, size: 0.12, gravity: 1, emissive: 0.3, color: ctx.def.color, life: 8, ...opts, authority: ctx.authority !== false };
  _v.copy(pl.dir).multiplyScalar(pl.power);
  return P.spawn('custom', pl.origin, _v, ctx.owner, o);
}
function pyramid(base, len) {
  const h = base / 2, l = len / 2;
  return new Float32Array([-h, -l, -h, h, -l, -h, h, -l, h, -h, -l, h, 0, l, 0]);
}

// ===================================================================================== rime_blossom
// Deviations: spikes erupt on a fixed hexagon (deterministic on every peer, 0.07 s apart) and crumble after 20 s
// (entity cleans them up); 'iceCrack'/'glassChime' -> ice_crack + glass_break.
const SPIKE_LEN = [1.8, 2.1, 1.6, 2.2, 1.9, 1.7];
const SPIKE_PTS = SPIKE_LEN.map((l) => pyramid(0.5, l));
const SPIKE_SIZE = new THREE.Vector3(0.7, 0.7, 0.7);
const rimeEx = { radius: 4.5, damage: 10, force: 3, cold: 1, type: 'cold', vfx: 'ice' };
function spikeStep(e, dt) {
  const d = e.data, g = e.ctx.game;
  d.t += dt;
  while (d.k < SPIKE_LEN.length && d.t >= d.k * 0.07) {
    const i = d.k++;
    const a = i / SPIKE_LEN.length * TAU + 0.4;
    _a.set(Math.cos(a), 0, Math.sin(a));
    _p.copy(e.pos).addScaledVector(_a, 1.5);
    _p.y = groundAt(g, _p, 2, 4);
    if (!Number.isFinite(_p.y)) continue;
    _b.crossVectors(_up, _a).normalize();
    _q.setFromAxisAngle(_b, 50 * DEG);
    _c.copy(_up).applyQuaternion(_q);
    const L = SPIKE_LEN[i];
    _c.multiplyScalar(L / 2 - 0.2).add(_p);
    const P = g.pieces;
    if (P?.spawnConvex && !overlapsPlayer(g, _c, SPIKE_SIZE, 0.1)) {
      const s = P.spawnConvex({ points: SPIKE_PTS[i], pos: _c.clone(), quat: _q.clone(), material: 'ice', static: true, color: i % 2 ? '#bfefff' : '#9be8ff' });
      if (s) { s.thrower = e.owner; d.spikes.push(s); }
    }
    _p.y += 0.3;
    burst(g, 'iceHit', _p, 0.5, _up, '#9be8ff');
    g.audio?.play?.('ice_crack', _p, { volume: 0.5, pitch: 0.9 + i * 0.08 });
  }
  if (d.k >= SPIKE_LEN.length) {
    for (let i = d.spikes.length - 1; i >= 0; i--) if (!d.spikes[i].alive) d.spikes.splice(i, 1);
    if (!d.spikes.length) return false;
  }
  return true;
}
function spikeEnd(e) {
  const P = e.ctx.game.pieces;
  for (const s of e.data.spikes) if (s.alive) { P?.remove?.(s); }
  e.data.spikes.length = 0;
}
const rime = {
  id: 'rime_blossom',
  costMode: 'cast',
  ...bomb({
    base: 8, gain: 1.5, maxSpeed: 24, wick: [0, 0.058, 0],
    projectile: () => ({
      style: 'orb', radius: 0.13, size: 0.13, gravity: 0.9, color: '#bff4ff', haloColor: '#9be8ff', emissive: 0.6, life: 8,
      trail: { color: '#cdf6ff', width: 0.06, core: 0.5 }, particles: { type: 'frost', rate: 24, size: [0.05, 0.1] },
    }),
    onExplode(ctx, point) {
      const g = ctx.game, owner = ctx.owner;
      _p.copy(point).addScaledVector(_up, 0.2);
      kit.explode(ctx, _p, rimeEx);
      g.water?.freeze?.(point, 6, owner);
      g.fire?.extinguish?.(point, 6);
      g.pieces?.coldSphere?.(point, 5, 1);
      g.terrain?.paint?.(point.x, point.z, 5, 'frozen', 1, 'max');
      g.vfx?.ring?.(_p, _up, { color: 0x9be8ff, radius: 5, life: 0.6 });
      burst(g, 'iceHit', _p, 1.2, _up, '#9be8ff');
      g.audio?.play?.('ice_crack', point, { volume: 0.9 });
      g.audio?.play?.('glass_break', point, { volume: 0.5, pitch: 1.5 });
      arsenalOf(g)?.entities.spawn(ctx, { key: 'rime_blossom:spikes', cap: 2, life: 20, pos: point, data: { t: 0, k: 0, spikes: [] }, update: spikeStep, end: spikeEnd });
    },
  }),
  // ORB_HOLD (bomb archetype): the orb rides above the thumb on a stem the fist closes on
  model: makeModel((b) => {
    b.frame(null, null, (b) => {
      b.paint('#bff4ff', 0.25, 0.9).sphere(0.062, [0, 0.0, 0], null, 16, 12);
      b.paint('#ffffff', 1.0, 0.5).oct(0.032, [0, 0, 0]);                                   // snowflake core
      for (let i = 0; i < 6; i++) b.paint('#9be8ff', 0.5, 0.8).cone(0.012, 0.05, [Math.cos(i * 1.047) * 0.065, Math.sin(i * 1.047) * 0.065, 0], [0, 0, i * 1.047 - Math.PI / 2], 5);
    }, 0.68);
    b.orbStem({ color: '#d8e8f0', knob: '#9be8ff' });
  }),
};

// ===================================================================================== tack_charge
// Deviations: cooldown overridden 4 -> 0.5 (a 4 s cooldown would block the detonating tap right after a throw;
// the 3-charge cap is the real limit). Sticks to the first thing hit (combatant: follows position; piece: follows
// its pose; terrain/static: fixed). Tap (<0.2 s) detonates all live charges 0.12 s apart.
// 'squelch'/'beep' -> splash / ui_click.
const TACK = { max: 3, life: 10, gap: 0.12 };
const tackEx = { radius: 3.6, damage: 34, force: 10, crater: 0.5, vfx: 'fire' };
const TACK_DET = { det: 1 };
function tackBoom(e) {
  const d = e.data; if (d.done) return; d.done = true;
  const g = e.ctx.game;
  kit.explode(e.ctx, e.pos, tackEx);
  burst(g, 'explosion', e.pos, 0.8);
}
function tackFollow(e) {
  const d = e.data;
  if (d.comb) { if (!d.comb.alive) return false; e.pos.copy(d.comb.position).add(d.off); }
  else if (d.piece) {
    if (!d.piece.alive) return false;
    e.pos.copy(d.off).applyQuaternion(d.piece.quaternion).add(d.piece.position);
  }
  return true;
}
function tackStep(e, dt) {
  const d = e.data;
  if (d.det >= 0 && e.age >= d.det) { tackBoom(e); return false; }
  if (!tackFollow(e)) { tackBoom(e); return false; }
  const remain = e.life - e.age;
  const rate = 2 + (e.age / e.life) * 8 + (d.det >= 0 ? 12 : 0);
  const ph0 = d.ph; d.ph += dt * rate;
  const on = (d.ph % 1) < 0.35;
  if (on) glowAt(e.ctx, e.pos, 0.07, 1.0, 0.15, 0.1, 0.95);
  glowAt(e.ctx, e.pos, 0.04, 0.5, 0.9, 0.2, 0.5);
  if (Math.floor(d.ph) !== Math.floor(ph0) && remain < 5) e.ctx.game.audio?.play?.('ui_click', e.pos, { volume: 0.25, pitch: 1.6 + (1 - remain / 5) });
  return true;
}
function tackEnd(e, reason) { if (reason === 'expired') tackBoom(e); }
function tackStick(fctx, hit) {
  const g = fctx.game, ars = arsenalOf(g); if (!ars || hit.kind === 'expire') return;
  const d = { comb: null, piece: null, off: new THREE.Vector3(), done: false, det: -1, ph: 0 };
  if (hit.kind === 'combatant' && hit.target) { d.comb = hit.target; d.off.copy(hit.point).sub(hit.target.position); }
  else if (hit.piece && hit.piece.alive && !hit.piece.static) {
    d.piece = hit.piece;
    d.off.copy(hit.point).sub(hit.piece.position).applyQuaternion(_q.copy(hit.piece.quaternion).invert());
  }
  ars.entities.spawn(fctx, { key: 'tack_charge:stuck', cap: TACK.max, life: TACK.life, pos: hit.point, data: d, update: tackStep, end: tackEnd });
  g.audio?.play?.('splash', hit.point, { volume: 0.5, pitch: 1.7 });
  burst(g, 'dustPuff', hit.point, 0.3, null, '#b6e04a');
}
const tackBase = bomb({ base: 9, gain: 1.6, maxSpeed: 26, wick: [0, 0.06, 0] });
const tack = {
  id: 'tack_charge',
  costMode: 'cast',
  override: { cooldown: 0.5 },
  ...tackBase,
  release(ctx) {
    if (!ctx.cancelled && ctx.t < 0.2) {
      ctx.state.charge = 0;
      ctx.haptic(0.5, 40);
      ctx.cast(ctx.hand.pos, _up, 1, TACK_DET);
      return;
    }
    tackBase.release.call(this, ctx);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    if (pl.extra?.det) {
      let i = 0;
      for (const e of ars.entities.list) if (e.alive && e.key === 'tack_charge:stuck' && e.owner === ctx.owner && e.data.det < 0) e.data.det = e.age + (i++) * TACK.gap;
      if (i) g.audio?.play?.('ui_click', pl.origin, { volume: 0.6, pitch: 2 });
      return;
    }
    const fctx = fxCtx(ctx);
    let done = false;
    spawnProj(ctx, pl, {
      radius: 0.1, size: 0.1, color: '#b6e04a', haloColor: '#ff3a20', emissive: 0.5,
      trail: { color: '#b6e04a', width: 0.04, core: 0.3 },
      onHit(p, hit) { if (!done) { done = true; tackStick(fctx, hit); } return undefined; },
    });
  },
  model: makeModel((b) => {
    b.frame(null, null, (b) => {
      b.paint('#7aa82a', 0.1, 0.5).sphere(0.055, [0, 0, 0], null, 16, 12);
      for (let i = 0; i < 8; i++) {
        const a = i / 8 * TAU;
        b.paint('#b6e04a', 0.2, 0.5).cone(0.012, 0.035, [Math.cos(a) * 0.055, Math.sin(a) * 0.055 * 0.9, Math.sin(a * 2) * 0.03], [0, 0, a - Math.PI / 2], 5);
      }
      b.paint('#ff3a20', 1.4, 0.2).sphere(0.02, [0, 0.0, -0.05]);                            // red eye
    }, 0.75);
    b.orbStem({ color: '#4a5a2a', knob: '#b6e04a' });
  }),
};

// ===================================================================================== burst_pod
// Deviations: bomblet damage 13 -> 9 (8 stacked on one target would otherwise be ~100); bounce is a count (3,
// 0.7 damping) instead of a 0.55 coefficient; bomblets never roll (projectile system), they hop and pop on their fuse.
const POD = { n: 8, dmg: 9 };
const podEx = { radius: 2.2, damage: POD.dmg, force: 4, crater: 0.25, vfx: 'fire' };
const popEx = { radius: 1.5, damage: 8, force: 3, vfx: 'fire' };
const pod = {
  id: 'burst_pod',
  costMode: 'cast',
  ...bomb({
    base: 9, gain: 1.7, maxSpeed: 26, wick: [0, 0.07, 0],
    projectile: () => ({
      style: 'rock', radius: 0.13, size: 0.13, gravity: 0.9, color: '#8a5a2a', haloColor: '#e8b04a', emissive: 0.5, spin: 8,
      trail: { color: '#e8b04a', width: 0.04, core: 0.4 },
    }),
    onExplode(ctx, point) {
      const g = ctx.game, owner = ctx.owner, P = g.projectiles;
      _p.copy(point).addScaledVector(_up, 0.2);
      kit.explode(ctx, _p, popEx);
      g.audio?.play?.('wood_break', _p, { volume: 0.8, pitch: 0.8 });
      burst(g, 'woodSplinters', _p, 0.8);
      if (!P?.spawn) return;
      const auth = ctx.authority !== false;
      const fctx = fxCtx(ctx);
      for (let i = 0; i < POD.n; i++) {
        const a = i / POD.n * TAU + 0.4, sp = 5 + 3 * ((i * 5) % 8) / 7, up = 4 + 2 * ((i * 3) % 5) / 4;
        _v.set(Math.cos(a) * sp, up, Math.sin(a) * sp);
        let done = false;
        P.spawn('custom', _p, _v, owner, {
          style: 'rock', radius: 0.09, size: 0.09, gravity: 1, bounce: 3, color: '#e8b04a', haloColor: '#ff7a2a', emissive: 0.9,
          life: 0.7 + 0.8 * ((i * 3) % 8) / 7, authority: auth, spin: 12,
          trail: { color: '#ffb050', width: 0.025, core: 0.5 }, particles: { type: 'spark', rate: 30, size: [0.03, 0.06] },
          onHit(p) {
            if (done) return undefined; done = true;
            kit.explode(fctx, p.pos, podEx);
            g.audio?.play?.('explosion_small', p.pos, { volume: 0.4, pitch: 1.5 + (i % 3) * 0.15 });
            return undefined;
          },
        });
      }
    },
  }),
  model: makeModel((b) => {
    b.frame(null, null, (b) => {
      b.paint('#8a5a2a', 0, 0.3).lathe([[0.002, -0.07], [0.04, -0.045], [0.052, 0], [0.04, 0.045], [0.004, 0.075]], null, null, 14);
      for (let i = 0; i < 4; i++) b.paint('#ffb040', 1.2, 0.2).box(0.006, 0.1, 0.006, [Math.cos(i * 1.57) * 0.05, 0, Math.sin(i * 1.57) * 0.05]);
      b.paint('#5a3a1a', 0, 0.2).cyl(0.014, 0.01, 0.04, [0, 0.085, 0], null, 6);
    }, 0.72);
    b.orbStem({ color: '#5a3a1a', knob: '#8a5a2a' });
  }),
};

// ===================================================================================== soot_veil
// Deviations: the cough damage (2 dps) is applied in 1.2 s steps with the cough stun; sounds poof -> gust,
// hiss -> splash (low pitch). Projectile skew applies once per projectile (p.sootMark) in its first 0.1 s of life.
const SOOT = { r: 5.5, life: 9 };
const SMOKE = { dir: new THREE.Vector3(0, 1, 0), spread: 0.4, speed: [0.1, 0.5], size: [1.6, 2.6], life: [2.2, 3], color: '#2a2b30', alpha: 0.5 };
const EMBER = { dir: new THREE.Vector3(0, 1, 0), spread: 1, speed: [0.2, 0.8], size: [0.03, 0.06], life: [0.6, 1.2], color: '#9a9ca8' };
let _sootCtx = null;
function cough(c, p) { hurt(_sootCtx, c, 2.4, 'magic', p, null); kit.stun(_sootCtx, c, 0.4); }
function sootStep(e, dt) {
  const g = e.ctx.game, d = e.data, wind = g.worldFX?.wind;
  if (wind) { e.pos.x += wind.x * 0.5 * dt; e.pos.z += wind.z * 0.5 * dt; }
  d.t += dt; d.puff += dt; d.ring += dt; d.cough += dt;
  if (d.t >= 0.3) { d.t -= 0.3; g.fire?.extinguish?.(e.pos, SOOT.r); }
  if (d.cough >= 1.2) { d.cough -= 1.2; _sootCtx = e.ctx; forEachCombatant(e.ctx, e.pos, SOOT.r, cough); _sootCtx = null; }
  if (d.puff >= 0.25) {
    d.puff -= 0.25;
    const fade = Math.min(1, (SOOT.life - e.age) / 1.5);
    const head = g.rig?.head;
    for (let i = 0; i < 2; i++) {
      const a = Math.random() * TAU, y = 0.4 + Math.random() * 0.8, r = Math.sqrt(1 - y * y * 0.4) * SOOT.r * 0.85;
      _p.set(e.pos.x + Math.cos(a) * r, e.pos.y + 0.3 + y * 3, e.pos.z + Math.sin(a) * r);
      if (head && _p.distanceToSquared(head) < 6.25) continue;
      if (fade > 0.3) g.particles?.emit?.('smoke', _p, 1, SMOKE);
    }
    _p.set(e.pos.x + (Math.random() - 0.5) * 8, e.pos.y + 1, e.pos.z + (Math.random() - 0.5) * 8);
    if (!head || _p.distanceToSquared(head) > 6.25) g.particles?.emit?.('ember', _p, 1, EMBER);
  }
  if (d.ring >= 1) { d.ring -= 1; _p.copy(e.pos).addScaledVector(_up, 0.1); g.vfx?.ring?.(_p, _up, { color: 0x8d8f9a, radius: SOOT.r, life: 1.0, width: 0.4 }); }
  // shots fired from inside veer off
  const list = g.projectiles?.list;
  if (list) {
    const R2 = SOOT.r * SOOT.r;
    for (let i = 0; i < list.length; i++) {
      const p = list[i];
      if (!p.alive || p.age > 0.1 || p.sootMark === p.seed || p.vel.lengthSq() < 1) continue;
      if (p.pos.distanceToSquared(e.pos) > R2) continue;
      p.sootMark = p.seed;
      _a.set(Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5).normalize();
      _b.crossVectors(p.vel, _a);
      if (_b.lengthSq() < 1e-6) continue;
      _q.setFromAxisAngle(_b.normalize(), Math.random() * 12 * DEG);
      p.vel.applyQuaternion(_q);
    }
  }
  return true;
}
const soot = {
  id: 'soot_veil',
  costMode: 'cast',
  ...bomb({
    base: 8, gain: 1.4, maxSpeed: 24, wick: [0, 0.062, 0],
    projectile: () => ({
      style: 'rock', radius: 0.12, size: 0.12, gravity: 1, color: '#202226', haloColor: '#8d8f9a', emissive: 0.1,
      trail: { color: '#6a6c76', width: 0.06, core: 0.1 },
    }),
    onExplode(ctx, point, pl) {
      const g = ctx.game, ars = arsenalOf(g);
      _p.copy(point).addScaledVector(_up, 0.3);
      g.fire?.extinguish?.(point, SOOT.r);
      g.audio?.play?.('gust', point, { volume: 0.6, pitch: 0.7 });
      burst(g, 'smokePlume', _p, 1.2, _up, '#3a3b42');
      ars?.entities.spawn(ctx, { key: 'soot_veil:cloud', cap: 2, life: SOOT.life, pos: _p, data: { t: 0, puff: 0, ring: 1, cough: 0 }, update: sootStep });
    },
  }),
  model: makeModel((b) => {
    b.frame(null, null, (b) => {
      b.paint('#1c1d22', 0, 0.9).sphere(0.058, [0, 0, 0], null, 16, 12);
      b.paint('#8d8f9a', 0.1, 0.4).torus(0.059, 0.007, [0, 0, 0], [Math.PI / 2, 0, 0]);
      b.paint('#8d8f9a', 0.1, 0.4).torus(0.059, 0.007, [0, 0, 0], [0, 0.4, 0], Math.PI * 2);
      b.paint('#3a3b42', 0, 0.3).cyl(0.01, 0.013, 0.03, [0, 0.07, 0], [0, 0, 0], 6);
    }, 0.72);
    b.orbStem({ color: '#3a3b42', knob: '#8d8f9a' });
  }),
};

// ===================================================================================== iron_hail
// Deviations: shard damage 6 -> 4 'impact' (14 point-blank shards = 56 max; 'cut' would trip the sever system);
// 45 degree cone = +-22.5 degrees; shards use the projectile pierce 1 and the built-in piece damage + impulse.
const HAIL_N = 14;
const HAIL_AUTH = { style: 'shard', radius: 0.05, size: 0.07, color: '#eef1f8', emissive: 0.5, gravity: 0, life: 0.55, damage: 4, dmgType: 'impact', pierce: 1, trail: { color: '#ffffff', width: 0.02, core: 0.7 }, authority: true };
const HAIL_NOAUTH = { ...HAIL_AUTH, authority: false };
function hailBurst(fctx, pos, dir) {
  const g = fctx.game, P = g.projectiles; if (!P?.spawn) return;
  _u.set(0, 1, 0); if (Math.abs(dir.y) > 0.95) _u.set(1, 0, 0);
  _a.crossVectors(dir, _u).normalize(); _b.crossVectors(dir, _a);
  const opts = fctx.authority === false ? HAIL_NOAUTH : HAIL_AUTH, tn = Math.tan(22.5 * DEG);
  for (let i = 0; i < HAIL_N; i++) {
    const r = Math.sqrt((i + 0.5) / HAIL_N) * tn, ang = i * 2.39996;
    _c.copy(dir).addScaledVector(_a, Math.cos(ang) * r).addScaledVector(_b, Math.sin(ang) * r).normalize().multiplyScalar(34);
    P.spawn('custom', pos, _c, fctx.owner, opts);
  }
  burst(g, 'stoneChips', pos, 0.8, dir);
  g.vfx?.flash?.(pos, 0xffe8c0, 0.8, 0.1);
  g.audio?.play?.('explosion_small', pos, { volume: 0.7, pitch: 1.8 });
  g.audio?.play?.('sword_hit', pos, { volume: 0.4, pitch: 1.8 });
}
let _hailHit = false;
function hailProbe(c) { _hailHit = true; }
function hailStep(e, dt) {
  const d = e.data, p = d.p;
  if (!p.alive || p.data !== d.token) return false;
  d.t += dt;
  glowAt(e.ctx, p.pos, 0.05, 1, 0.7, 0.4, 0.6);
  if (d.t < 0.05) return true;
  d.t = 0;
  _v.copy(p.vel); if (_v.lengthSq() < 1) return true;
  _v.normalize();
  _hailHit = false;
  forEachInCone(e.ctx, p.pos, _v, 6, 30, hailProbe);
  if (_hailHit && !d.done) { d.done = true; p.alive = false; _p.copy(p.pos); hailBurst(e.ctx, _p, _v); return false; }
  return true;
}
const hail = {
  id: 'iron_hail',
  costMode: 'cast',
  ...bomb({ base: 12, gain: 2.4, maxSpeed: 34, wick: [0, 0.058, 0] }),
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g);
    const fctx = fxCtx(ctx);
    const token = { hail: 1 }; const st = { done: false };
    const p = spawnProj(ctx, pl, {
      radius: 0.1, size: 0.1, gravity: 0.6, color: '#c7ccd6', haloColor: '#ffb070', emissive: 0.4, data: token, spin: 14,
      trail: { color: '#d8dce6', width: 0.04, core: 0.3 },
      onHit(pr, hit) {
        if (st.done) return undefined; st.done = true;
        _w.copy(hit.kind === 'combatant' || hit.kind === 'expire' ? _v.copy(pr.vel).normalize() : hit.normal);
        _p.copy(hit.point).addScaledVector(_w, 0.15);
        hailBurst(fctx, _p, _w);
        return undefined;
      },
    });
    if (p && ars) {
      const d = { p, token, t: 0, done: false };
      // proximity fuse; the impact path shares `st` through the closure above, so flag both
      const ent = ars.entities.spawn(ctx, { key: 'iron_hail:fuse', cap: 4, life: 8, pos: pl.origin, data: d, update: (e, dt) => { const r = hailStep(e, dt); if (r === false && d.done) st.done = true; return r; } });
      void ent;
    }
    g.audio?.play?.('whoosh', pl.origin, { volume: 0.5, pitch: 1.6 });
  },
  model: makeModel((b) => {
    b.frame(null, null, (b) => {
      b.paint('#8b92a0', 0, 0.9).sphere(0.055, [0, 0, 0], null, 16, 12);
      b.paint('#ff9a4a', 1.0, 0.3).torus(0.056, 0.004, [0, 0, 0], [Math.PI / 2, 0, 0]);
      b.paint('#ff9a4a', 1.0, 0.3).torus(0.056, 0.004, [0, 0, 0], [0, 0, 0]);
      for (let i = 0; i < 6; i++) b.paint('#c7ccd6', 0, 0.9).sphere(0.008, [Math.cos(i * 1.047) * 0.045, Math.sin(i * 1.047) * 0.045, 0.036]);
      b.paint('#3a3b42', 0, 0.3).cyl(0.009, 0.012, 0.025, [0, 0.065, 0], null, 6);              // fuse
    }, 0.76);
    b.orbStem({ color: '#4a4e58', knob: '#8b92a0' });
  }),
};

// ===================================================================================== devour_orb
// Deviations: combatant tick damage 3 per 0.1 s (30 dps for 4 s) -> 3 per 0.25 s; iron cube side 0.3 + 0.01 per
// eaten piece (cap 0.7 m) so the block stays liftable; voidHum/implode/clang -> gravity_hum / explosion_small / stone_hit.
const DEVOUR = { r: 1.3, cap: 40 };
let _eatD = null;
function eatCb(pc) {
  if (_eatD.eaten >= DEVOUR.cap || pc.static || pc.heldBy || pc.combatant || pc.fading || pc.mass >= 400) return;
  _eatD.eaten++; _eatD.bites++;
  _eatD.g.pieces.remove(pc);
}
function eatHurt(c, p) { hurt(_sootCtx, c, 3, 'magic', p, null); }
function devourStep(e, dt) {
  const g = e.ctx.game, d = e.data;
  d.t += dt; d.dmg += dt; d.vis += dt;
  const k = 1 - e.age / e.life;
  glowAt(e.ctx, e.pos, 0.12 + 0.05 * Math.sin(e.age * 18), 0.35, 0.2, 0.9, 0.9);
  glowAt(e.ctx, e.pos, 0.06, 0.05, 0.0, 0.1, 1);
  if (d.t >= 0.1) {
    d.t -= 0.1;
    if (g.pieces?.forEachInSphere) { _eatD = d; d.g = g; d.bites = 0; g.pieces.forEachInSphere(e.pos, DEVOUR.r, eatCb); _eatD = null; }
    if (d.bites) { g.audio?.play?.('gravity_hum', e.pos, { volume: 0.5, pitch: 0.8 + d.eaten * 0.025 }); burst(g, 'magicSparkle', e.pos, 0.4, null, '#8a6bff'); }
  }
  if (d.dmg >= 0.25) { d.dmg -= 0.25; _sootCtx = e.ctx; forEachCombatant(e.ctx, e.pos, 1.5, eatHurt); _sootCtx = null; }
  if (d.vis >= 0.12) {
    d.vis -= 0.12;
    const a = Math.random() * TAU, y = (Math.random() - 0.3) * 2, r = 2.6;
    _p.set(e.pos.x + Math.cos(a) * r, e.pos.y + y * 0.8, e.pos.z + Math.sin(a) * r);
    _v.subVectors(e.pos, _p).normalize();
    DEV_P.dir.copy(_v);
    g.particles?.emit?.('magic', _p, 2, DEV_P);
  }
  if (d.ring >= 0 && e.age >= d.ring) { d.ring += 0.8; _p.copy(e.pos); g.vfx?.ring?.(_p, _up, { color: 0x7a5cf0, radius: 1 + 4 * k, life: 0.5, width: 0.3 }); }
  return true;
}
const DEV_P = { dir: new THREE.Vector3(0, 1, 0), spread: 0.1, speed: [3, 5], size: [0.06, 0.12], life: [0.4, 0.6], color: '#8a6bff' };
function devourEnd(e, reason) {
  if (reason !== 'expired') return;
  const g = e.ctx.game, d = e.data;
  const gy = groundAt(g, e.pos, 1, 12);
  _p.set(e.pos.x, Number.isFinite(gy) ? gy : e.pos.y, e.pos.z);
  g.worldFX?.crater?.(_p, 2.4, 1.6, { clods: true });
  burst(g, 'explosion', _p, 0.6);
  g.audio?.play?.('explosion_small', _p, { volume: 0.8, pitch: 0.5 });
  g.audio?.play?.('stone_hit', _p, { volume: 0.9, pitch: 0.5 });
  const P = g.pieces;
  if (P?.spawnBox) {
    const s = Math.min(0.7, 0.3 + d.eaten * 0.01);
    _a.set(s, s, s); _b.set(e.pos.x, _p.y + 1 + s / 2, e.pos.z);
    const pc = P.spawnBox({ pos: _b, size: _a, material: 'iron', static: false, color: '#4a4d58' });
    if (pc) {
      pc.thrower = e.owner;
      try { pc.body.setLinvel({ x: 0, y: 9, z: 0 }, true); } catch (err) { /* removed */ }
    }
  }
}
const devour = {
  id: 'devour_orb',
  costMode: 'cast',
  ...bomb({ base: 4, gain: 1.0, maxSpeed: 12, wick: [0, 0.058, 0] }),
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g), fctx = fxCtx(ctx);
    let done = false;
    spawnProj(ctx, pl, {
      style: 'orb', radius: 0.15, size: 0.15, gravity: 0.25, drag: 0.5, life: 1.6, color: '#5b3dd6', haloColor: '#8a6bff', emissive: 0.8,
      trail: { color: '#7a5cf0', width: 0.07, core: 0.3 }, particles: { type: 'magic', rate: 20, size: [0.05, 0.1], color: '#8a6bff' },
      onHit(p, hit) {
        if (done) return undefined; done = true;
        _p.copy(hit.point);
        const owner = fctx.owner;
        g.worldFX?.gravityWell?.(_p, 9, 12, 4, owner, 0);
        g.audio?.play?.('gravity_hum', _p, { volume: 0.8, pitch: 0.7 });
        ars?.entities.spawn(fctx, { key: 'devour_orb:anchor', cap: 1, life: 4, pos: _p, data: { t: 0, dmg: 0, vis: 0, ring: 0, eaten: 0, bites: 0, g: null }, update: devourStep, end: devourEnd });
        return undefined;
      },
    });
  },
  model: makeModel((b) => {
    b.frame(null, null, (b) => {
      b.paint('#5b3dd6', 0.35, 0.95).sphere(0.062, [0, 0, 0], null, 16, 12);
      b.paint('#07040f', 0, 0.2).sphere(0.034, [0, 0, 0]);
      b.paint('#a58bff', 0.9, 0.5).torus(0.064, 0.005, [0, 0, 0], [Math.PI / 2, 0, 0]);
    }, 0.68);
    b.orbStem({ color: '#2a2040', knob: '#a58bff' });
  }),
};

// ===================================================================================== storm_fence
// Deviations: cooldown overridden 2 -> 0.6 so a fence can be stamped fluidly; nodes link in stamp order
// (each node to the next newer one within 16 m). 'stampThud' -> build_place (rune base), 'zap' -> lightning (quiet);
// the electricHum loop is omitted. Wet check: water or terrain.wet > 0.3 at the link midpoint.
const FENCE = { link: 16, h: 1, r: 0.9, dmg: 7 };
let _fCtx = null;
const _fa = new THREE.Vector3(), _fb = new THREE.Vector3(), _fm = new THREE.Vector3();
function fenceHit(c, p) {
  _a.subVectors(_fb, _fa); const l2 = _a.lengthSq();
  const t = l2 > 1e-6 ? Math.max(0, Math.min(1, _w.subVectors(p, _fa).dot(_a) / l2)) : 0;
  _c.copy(_fa).addScaledVector(_a, t);
  _v.subVectors(p, _c); _v.y = 0;
  if (_v.lengthSq() < 1e-4) { _v.set(-_a.z, 0, _a.x); }
  _v.normalize();
  hurt(_fCtx, c, FENCE.dmg, 'shock', p, _v);
  shove(_fCtx, c, _v, 2.5, 0.1);
  burst(_fCtx.game, 'shockHit', p, 0.4);
}
function fenceStep(ctx, e, dt) {
  const g = ctx.game, ars = arsenalOf(g), d = e.data;
  _a.copy(e.pos); _a.y += FENCE.h;
  glowAt(ctx, _a, 0.09, 0.72, 0.64, 1.0, 0.9);
  _p.copy(e.pos); _p.y += 0.2; _b.copy(e.pos); _b.y += FENCE.h;
  rope(ctx, _p, _b, '#b9a4ff', { width: 0.01, segs: 2, alpha: 0.5, core: 0.7 });
  let nx = null;
  for (const x of ars.entities.list) {
    if (x === e || !x.alive || x.key !== e.key || x.owner !== e.owner || x.age >= e.age) continue;
    if (!nx || x.age > nx.age) nx = x;
  }
  if (!nx || nx.pos.distanceTo(e.pos) > FENCE.link) return;
  _fa.copy(e.pos); _fa.y += FENCE.h; _fb.copy(nx.pos); _fb.y += FENCE.h;
  rope(ctx, _fa, _fb, '#c9b8ff', { width: 0.012, segs: 8, alpha: 0.55, core: 0.8, wobble: 0.06 });
  d.ft = (d.ft || 0) + dt;
  if (d.ft < 0.25) return;
  d.ft -= 0.25;
  g.vfx?.beam?.(_fa, _fb, { color: 0xb9a4ff, width: 0.05, life: 0.3, jagged: true });
  _fCtx = ctx; forEachAlongSegment(ctx, _fa, _fb, FENCE.r, fenceHit); _fCtx = null;
  _fm.addVectors(_fa, _fb).multiplyScalar(0.5); _fm.y = e.pos.y;
  const t = g.terrain;
  const wet = (g.water?.isWater?.(_fm.x, _fm.z)) || (t && t.indexAt && t.indexAt(_fm.x, _fm.z) >= 0 && t.wet[t.indexAt(_fm.x, _fm.z)] > 0.3);
  if (wet) { kit.shockAs(g, e.owner, ctx.authority, _fm, 4, 6); burst(g, 'shockHit', _fm, 0.8); }
  d.fs = (d.fs || 0) + 1;
  if (d.fs % 4 === 0) g.audio?.play?.('lightning', _fm, { volume: 0.12, pitch: 1.9 });
}
const fence = {
  id: 'storm_fence',
  desktopPitch: -0.8,
  costMode: 'cast',
  override: { cooldown: 0.6 },
  ...rune({
    range: 16, radius: 0.5, life: 45, max: 4, ground: true, who: { owner: false, hostiles: false, friends: false, pieces: false },
    onUpdate: fenceStep,
  }),
  model: makeModel((b) => {
    b.paint('#b08a3a', 0, 0.8).cyl(0.012, 0.02, 0.2, [0, 0, 0.0], [Math.PI / 2, 0, 0], 8);
    b.paint('#d8b858', 0.2, 0.9).cone(0.02, 0.07, [0, 0, -0.14], [-Math.PI / 2, 0, 0], 8);
    b.paint('#b9a4ff', 1.0, 0.6).oct(0.025, [0, 0, 0.12]);
    b.paint('#d8b858', 0.1, 0.8).torus(0.03, 0.006, [0, 0, 0.1], [0, 0, 0]);
  }),
};

// ===================================================================================== maw_glyph
// Deviations: ground placement via aimGround (normal assumed up); jaws shut in 4 raise steps over 0.2 s as
// specified (a short burst above the 4 Hz terrain guideline, once per pit). Victims = hostile AI actors only
// ('actor'), human players never trigger it; the spit damage (18) is applied with hurt() so it is authority aware,
// the 12 m/s kick through shove()/applyImpulseSphere; players are kicked with Player.setVelocity.
// Once triggered the entity is re-keyed so it no longer counts toward the max-2 placement cap.
const MAW = { r: 1.8, crater: 2.6, depth: 2.6, wait: 6, tele: 0.6 };
let _mCtx = null, _mE = null;
function mawBelow(c) {
  if (c.position.y < _mE.data.rim - 0.5 && Math.hypot(c.position.x - _mE.pos.x, c.position.z - _mE.pos.z) < MAW.crater) _mE.data.below++;
}
function mawVictim(c, p) {
  const d = _mE.data, dist = Math.hypot(c.position.x - _mE.pos.x, c.position.z - _mE.pos.z);
  if (dist <= MAW.r) { hurt(_mCtx, c, 8, 'fall', p, _up); shove(_mCtx, c, _v.set(0, -1, 0), 4, 0); }
  else { _v.set(c.position.x - _mE.pos.x, 0, c.position.z - _mE.pos.z).normalize(); shove(_mCtx, c, _v, 4, 0.3); }
}
function mawSpit(c, p) {
  if (c.position.y < _mE.data.rim - 0.3) { hurt(_mCtx, c, 18, 'impact', p, _up); }
}
function mawKick(ctx, e) {
  const g = ctx.game, d = e.data;
  _mCtx = ctx; _mE = e;
  _p.set(e.pos.x, d.rim - 1.4, e.pos.z);
  g.pieces?.applyImpulseSphere?.(_p, 3, 12, { dir: _up, coneCos: -1, up: 1, owner: e.owner, damage: 0 });
  forEachCombatant(ctx, _p, 3.2, (c, p) => { if (c.position.y < d.rim - 0.3 && c !== g.player) shove(ctx, c, _up, 12, 1); }, { hostile: true, self: true });
  forEachCombatant(ctx, _p, 3.2, (c, p) => { if (c.position.y < d.rim - 0.3 && c !== g.player) shove(ctx, c, _up, 12, 1); }, { friends: true });
  const pl = g.player;
  if (pl && pl.alive && pl.position.y < d.rim - 0.3 && Math.hypot(pl.position.x - e.pos.x, pl.position.z - e.pos.z) < MAW.crater) pl.setVelocity?.(0, 12, 0);
  burst(g, 'dirtSpray', _p.set(e.pos.x, d.rim, e.pos.z), 1.4, _up);
  g.audio?.play?.('earth_rumble', e.pos, { volume: 0.9, pitch: 1.2 });
  _mCtx = null; _mE = null;
}
function mawLift(pc) {
  const e = _mE, d = e.data;
  if (pc.static || !pc.body || pc.heldBy || pc.position.y > d.rim - 0.2) return;
  if (Math.hypot(pc.position.x - e.pos.x, pc.position.z - e.pos.z) > MAW.crater + 0.2) return;
  try { pc.body.setTranslation({ x: pc.position.x, y: d.rim + pc.radius + 0.3, z: pc.position.z }, true); } catch (err) { /* removed */ }
}
function mawRaise(g, e, n) {
  const t = g.terrain; if (!t || n <= 0) return;
  t.raise(e.pos.x, e.pos.z, MAW.crater, 0.65 * n);
  g.grass?.refresh?.(e.pos, 3);
  burst(g, 'dirtSpray', _p.set(e.pos.x, e.data.rim, e.pos.z), 0.8, _up);
}
function mawOpen(ctx, e) {
  const g = ctx.game, d = e.data, t = g.terrain;
  d.phase = 1; d.t0 = e.age; d.steps = 0; d.below = 0; d.kicks = 0;
  e.key = 'maw_glyph:pit'; e.life = e.age + 16; d.armedAt = Infinity;
  d.rim = t && t.inside(e.pos.x, e.pos.z) ? t.heightAt(e.pos.x, e.pos.z) : e.pos.y;
  if (t && t.inside(e.pos.x, e.pos.z)) { t.crater(e.pos.x, e.pos.z, MAW.crater, MAW.depth, { rim: 0 }); g.grass?.refresh?.(e.pos, 3.5); }
  else d.phase = 0;
  _mCtx = ctx; _mE = e;
  forEachCombatant(ctx, e.pos, MAW.crater + 0.6, mawVictim);
  _mCtx = null; _mE = null;
  burst(g, 'dirtSpray', _p.set(e.pos.x, d.rim, e.pos.z), 1.6, _up);
  g.audio?.play?.('earth_rumble', e.pos, { volume: 0.9, pitch: 0.8 });
  g.audio?.play?.('stone_break', e.pos, { volume: 0.7, pitch: 0.6 });
}
function mawUpdate(ctx, e, dt) {
  const g = ctx.game, d = e.data;
  if (!d.phase) { d.phase = 0; return; }
  if (d.phase === 0) return;
  const age = e.age - d.t0;
  if (d.phase === 1) {
    if (!d.tel && age >= MAW.wait - MAW.tele) { _p.set(e.pos.x, d.rim, e.pos.z); d.tel = g.vfx?.telegraph?.(_p, MAW.crater, MAW.tele, 0xb07a3c) || null; g.audio?.play?.('earth_rumble', e.pos, { volume: 0.5, pitch: 1.4 }); }
    if (age >= MAW.wait) {
      _mCtx = ctx; _mE = e;
      _p.set(e.pos.x, d.rim - 1.4, e.pos.z);
      forEachCombatant(ctx, _p, 3.2, mawSpit);
      _mCtx = null; _mE = null;
      mawKick(ctx, e); d.kickT = 0; d.t1 = e.age; d.phase = 2;
    }
    return;
  }
  if (d.phase === 2) {
    d.kickT += dt;
    if (d.kickT < 0.25) return;
    d.kickT -= 0.25;
    _mE = e; d.below = 0;
    kit.combatantsCopy(g).forEach(mawBelowAny);
    _mE = null;
    const el = e.age - d.t1;
    if (d.below > 0 && el < 1) { mawKick(ctx, e); return; }
    _mE = e; g.pieces?.forEachInSphere?.(_p.set(e.pos.x, d.rim - 1, e.pos.z), 3.4, mawLift); _mE = null;
    d.phase = 3; d.rt = 0;
    return;
  }
  if (d.phase === 3) {
    d.rt += dt;
    while (d.steps < 4 && d.rt >= d.steps * 0.05) { mawRaise(g, e, 1); d.steps++; }
    if (d.steps >= 4) { g.audio?.play?.('stone_hit', e.pos, { volume: 0.9, pitch: 0.5 }); d.phase = 4; e.kill('killed'); }
  }
}
function mawBelowAny(c) { if (c.alive) mawBelow(c); }
function mawEnd(e) {
  const d = e.data, g = e.ctx.game;
  d.tel?.kill?.();
  if (d.phase >= 1 && d.phase < 4) {
    _mE = e; g.pieces?.forEachInSphere?.(_p.set(e.pos.x, d.rim - 1, e.pos.z), 3.4, mawLift); _mE = null;
    mawRaise(g, e, 4 - (d.steps || 0));
  }
}
const maw = {
  id: 'maw_glyph',
  desktopPitch: -0.8,
  costMode: 'cast',
  ...rune({
    range: 12, radius: MAW.r, life: 120, max: 2, rearm: 0.3, ground: true, who: { owner: false, hostiles: true, friends: false, pieces: false },
    onPlace(ctx, e) {
      const prev = e.spec.end;
      e.spec.end = (en, reason) => { prev?.(en, reason); mawEnd(en); };
      e.data.phase = 0;
    },
    onTrigger(ctx, e, victims) {
      if (e.data.phase !== 0) return;
      let actor = false;
      for (const c of victims) if (c.kind === 'actor') { actor = true; break; }
      if (actor) mawOpen(ctx, e);
    },
    onUpdate: mawUpdate,
  }),
  model: makeModel((b) => {
    // a bone stamp: slim handle along the fist channel, the toothed seal plate above the thumb (−Z)
    b.paint('#d8ccb0', 0, 0.35).rbox(0.032, 0.032, 0.11, 0.45, [0, 0, -0.004]);
    b.cyl(0.018, 0.013, 0.016, [0, 0, -0.064], [Math.PI / 2, 0, 0], 10);
    b.paint('#e4d9bd', 0, 0.4).rbox(0.07, 0.1, 0.03, 0.4, [0, 0, -0.085]);
    for (let i = 0; i < 6; i++) { const a = i / 6 * TAU; b.paint('#f2ead0', 0, 0.5).cone(0.008, 0.035, [Math.cos(a) * 0.04, Math.sin(a) * 0.04, -0.105], [Math.PI / 2, 0, 0], 5); }
    b.paint('#b07a3c', 0.5, 0.3).torus(0.03, 0.005, [0, 0, -0.103], [0, 0, 0]);
  }),
};

// ===================================================================================== sling_glyph
// Deviations: ammo that is not a loose piece is a 0.5 m 'earth' rock raised from a 0.7 m scoop in the ground next
// to the glyph; 'ropeSnap' -> tk_throw; the arrow is drawn with glow lines. Impact damage is the engine's piece rule.
const SLING = { range: 28, pick: 6, every: 1.1, speed: 20 };
const SLING_ROCK = (() => {
  const a = [], n = 9;
  for (let i = 0; i < n; i++) { const y = 1 - (i + 0.5) * 2 / n, r = Math.sqrt(1 - y * y), th = i * 2.399; a.push(Math.cos(th) * r * 0.25, y * 0.22, Math.sin(th) * r * 0.25); }
  return new Float32Array(a);
})();
let _best = null, _bestD = 0, _sE = null;
function slingPick(pc, dist) {
  if (pc.static || pc.heldBy || pc.combatant || pc.fading || !pc.body || pc.mass < 8 || pc.mass > 350) return;
  if (!_best || dist < _bestD) { _best = pc; _bestD = dist; }
}
function slingFind(ctx, e) {
  const g = ctx.game, list = kit.combatantsCopy(g);
  let best = null, bd = SLING.range;
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (!c.alive || c === e.owner || !g.isHostile(e.owner, c)) continue;
    const d = c.position.distanceTo(e.pos);
    if (d < bd) { bd = d; best = c; }
  }
  e.data.tgt = best;
}
function slingFire(ctx, e) {
  const g = ctx.game, d = e.data, tgt = d.tgt, P = g.pieces;
  if (!tgt || !tgt.alive || !P) return;
  _best = null; _bestD = 0;
  P.forEachInSphere?.(e.pos, SLING.pick, slingPick);
  let pc = _best; _best = null;
  d.n++;
  if (!pc && P.spawnConvex) {
    const a = d.n * 2.1;
    _p.set(e.pos.x + Math.cos(a) * 1.7, 0, e.pos.z + Math.sin(a) * 1.7);
    const t = g.terrain;
    if (t && t.inside(_p.x, _p.z)) {
      _p.y = t.heightAt(_p.x, _p.z);
      t.crater(_p.x, _p.z, 0.7, 0.35, { rim: 0.1 });
      pc = P.spawnConvex({ points: SLING_ROCK, pos: _b.set(_p.x, _p.y + 0.4, _p.z), material: 'earth', static: false, color: '#7a5a38' });
    }
  }
  if (!pc || !pc.body) return;
  kit.aimPointOf(tgt, _a);
  _c.copy(pc.position);
  _v.subVectors(_a, _c);
  const t = Math.max(0.35, _v.length() / SLING.speed);
  _v.multiplyScalar(1 / t); _v.y += 0.5 * 9.81 * t;
  if (_v.length() > 42) _v.setLength(42);
  try { pc.body.setLinvel({ x: _v.x, y: _v.y, z: _v.z }, true); pc.body.setAngvel({ x: 2, y: 1, z: 3 }, true); } catch (err) { return; }
  pc.thrower = e.owner;
  _p.copy(e.pos); _p.y += 0.3;
  g.vfx?.beam?.(_p, pc.position, { color: 0xe0c070, width: 0.05, life: 0.2 });
  burst(g, 'dustPuff', pc.position, 0.5);
  g.audio?.play?.('tk_throw', e.pos, { volume: 0.5, pitch: 0.8 });
  g.audio?.play?.('whoosh', pc.position, { volume: 0.5, pitch: 0.8 });
}
function slingStep(ctx, e, dt) {
  const d = e.data;
  if (d.n === undefined) { d.n = 0; d.f = 0.6; d.s = 0; d.ang = 0; d.tgt = null; }
  d.f -= dt; d.s -= dt;
  if (d.s <= 0) { d.s = 0.25; slingFind(ctx, e); }
  const tgt = d.tgt && d.tgt.alive ? d.tgt : null;
  // rotating arrow marker pointing at the next target
  if (tgt) { d.ang = Math.atan2(tgt.position.x - e.pos.x, tgt.position.z - e.pos.z); } else d.ang += dt * 1.2;
  const sx = Math.sin(d.ang), cz = Math.cos(d.ang);
  _a.set(e.pos.x + sx * 0.4, e.pos.y + 0.12, e.pos.z + cz * 0.4);
  _b.set(e.pos.x + sx * 1.3, e.pos.y + 0.12, e.pos.z + cz * 1.3);
  rope(ctx, _a, _b, '#e0c070', { width: 0.03, segs: 2, alpha: 0.8, core: 0.7 });
  _c.set(_b.x - sx * 0.25 + cz * 0.2, _b.y, _b.z - cz * 0.25 - sx * 0.2); rope(ctx, _b, _c, '#e0c070', { width: 0.025, segs: 1, alpha: 0.8, core: 0.7 });
  _c.set(_b.x - sx * 0.25 - cz * 0.2, _b.y, _b.z - cz * 0.25 + sx * 0.2); rope(ctx, _b, _c, '#e0c070', { width: 0.025, segs: 1, alpha: 0.8, core: 0.7 });
  if (d.f <= 0 && tgt) { d.f = SLING.every; slingFire(ctx, e); }
}
const sling = {
  id: 'sling_glyph',
  desktopPitch: -0.8,
  costMode: 'cast',
  ...rune({
    range: 12, radius: 1.6, life: 30, max: 1, ground: true, who: { owner: false, hostiles: false, friends: false, pieces: false },
    onUpdate: slingStep,
  }),
  model: makeModel((b) => {
    b.paint('#8a6a3a', 0, 0.4).cyl(0.012, 0.016, 0.14, [0, 0, 0.02], [Math.PI / 2, 0, 0], 8);
    b.paint('#e0c070', 0.4, 0.6).rod([-0.04, 0, -0.1], [0, 0, -0.04], 0.008);
    b.paint('#e0c070', 0.4, 0.6).rod([0.04, 0, -0.1], [0, 0, -0.04], 0.008);
    b.paint('#e0c070', 0.9, 0.5).sphere(0.012, [-0.04, 0, -0.1]);
    b.paint('#e0c070', 0.9, 0.5).sphere(0.012, [0.04, 0, -0.1]);
  }),
};

export default [rime, tack, pod, soot, hail, devour, fence, maw, sling];
