// 重力核 gravity — charge a void core and throw it: where it lands a gravity well pulls in everything
// (pieces, enemies, projectiles) for 3.5 s, then bursts outward.
import * as THREE from 'three';
import { colorOf, palm, hapticRamp, drawChargeOrb, releaseBurst, throwVector } from './common.js';
import { groundGlow } from '../MagicFX.js';

const _o = new THREE.Vector3(), _d = new THREE.Vector3(), _v = new THREE.Vector3(), _p = new THREE.Vector3();
const _a = new THREE.Vector3(), _b = new THREE.Vector3();
const SPAWN = { power: 1 };
const BLAST = { radius: 5.6, damage: 30, force: 12, vfx: 'void', telegraph: false };
const INFALL = { dir: new THREE.Vector3(), spread: 0.1, speed: [2, 4], size: [0.08, 0.14], life: [0.5, 0.8], color: null };

/** Visual of an active well: accretion disc of spiralling light, dark heart, infalling motes. */
export class VoidWell {
  constructor(spells, pos, radius, life, color, core) {
    this.spells = spells; this.game = spells.game; this.pos = pos.clone(); this.radius = radius; this.life = life;
    this.age = 0; this.color = new THREE.Color(color); this.core = core || null; this.seed = Math.random() * 10;
    // Projectiles are pooled: remember which spawn this is so a recycled object is never followed
    this.coreSeed = core ? core.seed : -1;
    this.loop = this.game.audio?.play?.('gravity_hum', this.pos, { loop: true, volume: 0.8, pitch: 0.55 }) || null;
  }
  dispose() { this.loop?.stop?.(0.3); this.loop = null; }
  update(dt) {
    this.age += dt;
    const g = this.game, fx = this.spells.fx, c = this.color, t = this.age, r = this.radius;
    if (this.core) {
      if (this.core.alive && this.core.seed === this.coreSeed) this.pos.copy(this.core.pos);
      else this.core = null;
    }
    if (this.age >= this.life) {
      g.vfx?.ring?.(this.pos, null, { color: 0xb090ff, radius: r * 1.1, life: 0.5, width: 0.4 });
      g.vfx?.flash?.(this.pos, 0xc0a0ff, r * 0.5, 0.2);
      g.particles?.burst?.('magicSparkle', this.pos, 2.2);
      return false;
    }
    const inK = Math.min(1, t / 0.3), outK = Math.min(1, (this.life - t) / 0.4), k = inK * outK;
    // spiral arms
    const rib = fx.ribbons;
    for (let arm = 0; arm < 4; arm++) {
      rib.start();
      const base = arm * Math.PI / 2 + t * 2.6 + this.seed;
      for (let i = 0; i <= 14; i++) {
        const q = i / 14, rr = r * 0.62 * (1 - q) + 0.25, ang = base + q * 3.2;
        const y = Math.sin(ang * 2 + t) * 0.15 * (1 - q);
        rib.point(this.pos.x + Math.cos(ang) * rr, this.pos.y + y, this.pos.z + Math.sin(ang) * rr, 0.04 + 0.06 * q, c.r, c.g, c.b, 0.55 * q * k, 0.3 * q);
      }
      rib.end();
    }
    // tilted orbit rings of motes
    const gl = fx.glows;
    for (let i = 0; i < 14; i++) {
      const ang = t * (3 + (i % 3)) + i * 0.449, rr = 0.6 + (i % 5) * 0.35;
      _a.set(Math.cos(ang) * rr, Math.sin(ang * 1.7 + i) * 0.35, Math.sin(ang) * rr).add(this.pos);
      gl.add(_a.x, _a.y, _a.z, 0.06, c.r * 1.2, c.g * 1.1, c.b, 0.8 * k, 0.6);
    }
    // accretion-disc glow lying in the plane of the spiral arms (on the ground when the well sits on it), a smaller
    // volumetric halo, and the lensing ring
    groundGlow(gl, g.terrain, this.pos.x, this.pos.y, this.pos.z, r * 0.62, c.r * 0.5, c.g * 0.35, c.b, 0.3 * k, 0);
    gl.add(this.pos.x, this.pos.y, this.pos.z, Math.min(1.6, r * 0.22), c.r * 0.5, c.g * 0.35, c.b, 0.3 * k, 0);
    gl.add(this.pos.x, this.pos.y, this.pos.z, 0.8, c.r, c.g, c.b, 0.6 * k, 0);
    // infalling motes from the rim
    if (Math.random() < dt * 30) {
      _d.set(Math.random() - 0.5, (Math.random() - 0.5) * 0.6, Math.random() - 0.5).normalize();
      _p.copy(this.pos).addScaledVector(_d, r * (0.6 + Math.random() * 0.3));
      INFALL.dir.copy(_d).negate(); INFALL.color = c; INFALL.speed[0] = r * 0.9; INFALL.speed[1] = r * 1.3;
      g.particles?.emit?.('magic', _p, 1, INFALL);
    }
    return true;
  }
}

export default {
  id: 'gravity', kind: 'spell', category: 'void', name: '重力核', glyph: '重', color: '#8a6bff',
  cost: 30, cooldown: 1.2, rarity: 3, costMode: 'cast',
  description: '虚空の核を投げ、着弾点に重力井戸を生む。瓦礫も敵も吸い寄せ、最後に弾け飛ばす。',
  press(ctx) {
    ctx.state.charge = 0;
    ctx.state.loop = ctx.sound('gravity_hum', null, { loop: true, volume: 0.35 }) || null;
  },
  hold(ctx, dt) {
    const st = ctx.state, col = colorOf(this), fx = ctx.spells.fx, t = ctx.game.time.real;
    st.charge = Math.min(1, ctx.t / 0.7);
    palm(ctx, _o, 0.11);
    drawChargeOrb(ctx, _o, st.charge, col, { size: 0.04, grow: 0.06, dark: true, spin: -5 });
    // dark heart + inward-falling sparks (gravity "sucking" the light in)
    fx.glows.add(_o.x, _o.y, _o.z, 0.05 + 0.04 * st.charge, 0.05, 0.02, 0.12, 1, 0);
    for (let i = 0; i < 5; i++) {
      const ph = (t * 1.6 + i / 5) % 1, ang = i * 2.4 + t;
      const rr = 0.25 * (1 - ph);
      _p.set(Math.cos(ang) * rr, Math.sin(ang * 1.3) * rr * 0.6, Math.sin(ang) * rr).add(_o);
      fx.glows.add(_p.x, _p.y, _p.z, 0.02, col.r * 1.4, col.g * 1.2, col.b, ph * st.charge, 0.7);
    }
    st.loop?.setPosition?.(_o); st.loop?.setPitch?.(0.7 + 0.5 * st.charge);
    hapticRamp(ctx, dt, 0.1 + 0.3 * st.charge, 0.1, 30);
  },
  release(ctx) {
    const st = ctx.state;
    st.loop?.stop?.(0.1); st.loop = null;
    if (ctx.cancelled) { st.charge = 0; return; }
    if (!ctx.commit()) { st.charge = 0; ctx.fizzle('mana'); return; }
    st.charge = 0;
    palm(ctx, _o, 0.15);
    const speed = throwVector(ctx, _d, 16);
    releaseBurst(ctx, _o, colorOf(this), 0.8, 'magicSparkle');
    ctx.cast(_o, _d, 1, { speed });
  },
  execute(ctx, pl) {
    const g = ctx.game;
    SPAWN.power = pl.power >= 2 ? 2 : 1;
    _v.copy(pl.dir).multiplyScalar(pl.extra?.speed ?? 16);
    const p = g.projectiles?.spawn?.('voidCore', pl.origin, _v, ctx.owner, SPAWN);
    if (p) p.authority = ctx.authority !== false;
    g.audio?.play?.('magic_generic', pl.origin, { volume: 0.7, pitch: 0.6 });
  },
};

/**
 * spells.voidWell implementation (called by Projectiles when a 'well' projectile lands).
 * cfg: {radius, strength, life, burst}. Non-authoritative wells pull but their burst only hurts the local player.
 */
export function voidWell(spells, pos, owner, authority, power, cfg, proj) {
  const g = spells.game;
  const amp = power >= 2 ? 1.4 : 1;
  const r = (cfg.radius ?? 7) * amp, life = cfg.life ?? 3.5, burst = (cfg.burst ?? 12) * amp;
  g.worldFX?.gravityWell?.(pos, r, (cfg.strength ?? 9) * amp, life, owner, authority !== false ? burst : 0);
  if (authority === false && burst) {
    BLAST.radius = r * 0.8; BLAST.force = burst; BLAST.damage = 30;
    spells.effects.delayedBlast(pos, life, BLAST, owner, false);
  }
  spells.effects.add(new VoidWell(spells, pos, r, life, proj?.color || '#8a6bff', proj));
  g.vfx?.ring?.(pos, null, { color: 0x8a6bff, radius: r, life: 0.6, width: 0.35 });
}
