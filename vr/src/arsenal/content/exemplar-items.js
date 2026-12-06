// Exemplar items (reference implementations; see docs/ARSENAL-IMPL.md):
//   bloom_draught  芽吹きの雫  potion: regen buff + extinguish + regrow grass, allies heal
//   inferno_jar    劫火壺      bomb: fire blast + 6 burning droplets
//   spring_glyph   跳ね紋      rune: launch pad on any surface (player via the motion API)
import * as THREE from 'three';
import { potion, bomb, rune, makeModel, kit, arsenalOf, forEachCombatant, heal, hurt, shove, burst, NECK_HOLD } from '../lib/index.js';

const _p = new THREE.Vector3(), _v = new THREE.Vector3(), _L = new THREE.Vector3();
const _up = new THREE.Vector3(0, 1, 0);

// ===================================================================================== bloom_draught
// Deviations: sounds 'potion_drink' + 'heal' (gulp/chime/leafRustle n/a). Ally heal excludes the drinker.
const bloom = {
  id: 'bloom_draught',
  costMode: 'cast',
  ...potion({
    drinkTime: 0.35, desktopHold: 0.5, nearHead: 0.22,
    onDrink(ctx, pl) {
      const g = ctx.game, owner = ctx.owner, pos = _p.copy(pl.origin);
      if (ctx.authority !== false) {
        arsenalOf(g)?.buffs.add(owner, 'bloom_draught', { duration: 4, regen: 10, clear: ['burn'], color: '#7fe08a' });
        if (owner.status) owner.status.burn = 0;
        forEachCombatant(ctx, pos, 5, (c) => { if (c !== owner) heal(c, 25); }, { hostile: false, friends: true });
      }
      g.fire?.extinguish?.(pos, 5);
      const t = g.terrain;
      if (t) { t.paint(pos.x, pos.z, 5, 'scorch', 0, 'min'); t.paint(pos.x, pos.z, 5, 'grass', 1, 'max'); }
      g.grass?.refresh?.(pos, 5);
      burst(g, 'leafBurst', pos, 1.2); burst(g, 'magicSparkle', _v.copy(pos).addScaledVector(_up, 0.5), 0.8, _up, '#7fe08a');
      burst(g, 'healAura', pos, 1, null, '#7fe08a');
      g.vfx?.ring?.(_v.copy(pos).addScaledVector(_up, 0.1), null, { color: 0x7fe08a, radius: 5, life: 0.7 });
      g.audio?.play?.('heal', pos, { volume: 0.8 });
    },
  }),
  model: makeModel((b) => {
    b.flask({ r: 0.042, liquid: '#7fe08a', liquidGlow: 0.6, cork: '#6a8a3a' });          // NECK_HOLD (potion archetype)
    b.paint('#5ab04a', 0.2, 0.3).cone(0.016, 0.045, [0.012, 0.238, 0], [0, 0, -0.6], 5);    // leaf on the cork
  }),
};

// ===================================================================================== inferno_jar
// Deviations: droplets spread on a fixed hexagon (deterministic on every peer), bounce 0 (they burst where
// they land); sounds 'glass_break' + explosion (fuseHiss / potBreak / fireWhoosh n/a).
const DROPS = 6;
const jar = {
  id: 'inferno_jar',
  costMode: 'cast',
  ...bomb({
    base: 9, gain: 1.6, maxSpeed: 26, wick: [0, 0.24, 0], spawn: [0, 0.2, 0],     // model space (NECK_HOLD below)
    projectile: () => ({
      style: 'rock', radius: 0.14, size: 0.14, gravity: 1, color: '#a8643a', haloColor: '#ff5a1f', emissive: 0.4, life: 8,
      particles: { type: 'ember', rate: 30, size: 0.04, color: '#ff8a2e' },
    }),
    onExplode(ctx, point, pl, proj) {
      const g = ctx.game, owner = ctx.owner;
      _p.copy(point).addScaledVector(_up, 0.15);
      kit.explode(ctx, _p, { radius: 2.2, force: 4, damage: 12, fire: 1, vfx: 'fire' });
      g.fire?.ignite?.(_p, 5, 1, owner);
      g.worldFX?.heat?.(_p, 4, 0.8, owner);
      burst(g, 'glassShards', _p, 0.6, null, '#c08050'); burst(g, 'fireHit', _p, 1.2);
      g.audio?.play?.('glass_break', _p, { volume: 0.8, pitch: 0.8 });
      const P = g.projectiles; if (!P?.spawn) return;
      const authority = ctx.authority !== false;
      for (let i = 0; i < DROPS; i++) {
        const a = i / DROPS * Math.PI * 2 + 0.3, sp = 5 + 3 * ((i * 7) % 3) / 2;
        _v.set(Math.cos(a) * sp, 4 + (i % 2) * 1.5, Math.sin(a) * sp);
        P.spawn('custom', _p, _v, owner, DROP_OPTS(g, authority));
      }
    },
  }),
  // held like a bottle (NECK_HOLD): clay jar below the fist, the fist on its neck, the rag wick above the thumb
  modelOffset: NECK_HOLD,
  model: makeModel((b) => {
    b.paint('#a8643a', 0, 0.2).lathe([[0.001, 0], [0.048, 0.004], [0.064, 0.035], [0.06, 0.068], [0.036, 0.09], [0.017, 0.102], [0.016, 0.15],
      [0.0175, 0.185], [0.023, 0.19], [0.021, 0.197], [0.012, 0.197]], null, null, 16);
    b.paint('#ff5a1f', 0.5, 0.3).torus(0.0645, 0.005, [0, 0.04, 0], [Math.PI / 2, 0, 0], Math.PI * 2, 24, 5);   // painted flame band
    b.paint('#d8c8a0', 0.1, 0.05).cyl(0.011, 0.015, 0.05, [0, 0.215, 0], [0.2, 0, 0], 6);      // rag wick
  }),
};
function DROP_OPTS(g, authority) {
  return {
    style: 'orb', radius: 0.07, size: 0.08, gravity: 1, color: '#ff8a2e', haloColor: '#ff5a1f', emissive: 1, life: 2.5,
    trail: { color: '#ff8a2e', width: 0.03 }, authority, damage: 5, dmgType: 'fire',
    onHit(p, hit) { g.fire?.ignite?.(hit.point, 1.6, 0.8, p.owner); burst(g, 'fireHit', hit.point, 0.4); return undefined; },
  };
}

// ===================================================================================== spring_glyph
// Deviations: the player is launched with Player.setVelocity (13 m/s along normal×0.8 + up×0.2, motion API)
// instead of applyImpulse; other combatants get an 11 m/s velocity change; pieces 8 m/s (spec 800 ÷ 100).
const SPRING = { player: 13, others: 11, pieces: 8, damage: 10 };
const spring = {
  id: 'spring_glyph',
  desktopPitch: -0.8,                 // desktop: tilt from the arms' upright 'ready' grip toward the aim
  costMode: 'cast',
  ...rune({
    range: 12, radius: 1.1, life: 90, max: 3, rearm: 1.2,
    who: { owner: true, hostiles: true, friends: true, pieces: true },
    onTrigger(ctx, e, victims, pieces) {
      const g = ctx.game, n = e.data.normal, now = g.time.now;
      _L.copy(n).multiplyScalar(0.8).addScaledVector(_up, 0.2).normalize();
      for (const c of victims) {
        if (c === g.player) {
          // every peer launches its own local player (the rune entity runs everywhere)
          g.player.setVelocity(_L.x * SPRING.player, _L.y * SPRING.player, _L.z * SPRING.player);
          g.player.noFallDamageUntil = Math.max(g.player.noFallDamageUntil ?? -1, now + 4);
          g.rig?.hands?.right?.haptic?.(0.6, 60); g.rig?.hands?.left?.haptic?.(0.6, 60);
        } else shove(ctx, c, _L, SPRING.others, 0);
        if (c !== e.owner && g.isHostile(e.owner, c)) hurt(ctx, c, SPRING.damage, 'impact', c.position, _L);
      }
      if (pieces) g.pieces?.applyImpulseSphere?.(e.pos, 1.1, SPRING.pieces, { dir: _L, coneCos: -1, up: 0, owner: e.owner });
      g.vfx?.ring?.(_p.copy(e.pos).addScaledVector(n, 0.1), _L, { color: 0x7df0c2, radius: 1.8, life: 0.4 });
      burst(g, 'magicSparkle', e.pos, 0.8, _L, '#7df0c2');
      g.audio?.play?.('jump', e.pos, { volume: 0.9, pitch: 0.7 });
      g.audio?.play?.('gust', e.pos, { volume: 0.6, pitch: 1.4 });
    },
  }),
  model: makeModel((b) => {
    // a stamp: slim jade handle along the fist channel, the rune tablet above the thumb (−Z)
    b.paint('#3a8a6a', 0, 0.4).rbox(0.034, 0.034, 0.112, 0.45, [0, 0, -0.004]);                 // jade handle
    b.cyl(0.02, 0.014, 0.016, [0, 0, -0.064], [Math.PI / 2, 0, 0], 10);                          // neck
    b.paint('#4aa07a', 0, 0.5).tablet({ w: 0.1, h: 0.1, d: 0.03, rune: '#7df0c2', at: [0, 0, -0.087] });
  }),
};

export default [bloom, jar, spring];
