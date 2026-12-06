// 隕星 meteor (ULTIMATE) — aim at the ground and release: a rune circle opens, the sky turns to ember,
// and 1.6 s later a burning meteor crashes down (r 9 m, 90 damage, big crater, sets the land ablaze).
import * as THREE from 'three';
import * as kit from '../kit.js';
import { colorOf, hapticRamp } from './common.js';
import { groundGlow } from '../MagicFX.js';

const _p = new THREE.Vector3(), _d = new THREE.Vector3(), _v = new THREE.Vector3();
const FALL = 1.6;
const SPAWN = { power: 1 };
const RISE = { dir: new THREE.Vector3(0, 1, 0), spread: 0.25, speed: [2, 5], size: [0.1, 0.22], life: [0.8, 1.4] };

/** Ritual + meteor flight (one per cast). Restores the sky mood when the last strike ends. */
export class MeteorStrike {
  constructor(spells, owner, authority, point, dir, power, color, local) {
    this.spells = spells; this.game = spells.game; this.owner = owner; this.authority = authority;
    this.point = point.clone(); this.power = power; this.color = new THREE.Color(color); this.local = local;
    this.age = 0; this.launched = false; this.done = false;
    const g = this.game, amp = power >= 2 ? 1.35 : 1;
    this.radius = 9 * amp;
    g.vfx?.runeCircle?.(this.point, null, 7.5 * amp, FALL + 0.6, this.color.getHex());
    this.marker = spells.effects.marker(this.point, this.radius, this.color, FALL + 0.3);
    g.vfx?.telegraph?.(this.point, this.radius, FALL, 0xff5020);
    // sky darkens to ember while the meteor falls (ref-counted across concurrent strikes)
    if (g.sky?.setMood) {
      if (spells._meteorMood++ === 0) spells._prevMood = g.sky.mood || 'dusk';
      g.sky.setMood('ember', 0.8);
    }
    g.audio?.play?.('summon', this.point, { volume: 0.8, pitch: 0.6 });
    // the meteor comes in from behind the caster, steep
    _d.subVectors(this.point, owner?.center || owner?.position || this.point); _d.y = 0;
    if (_d.lengthSq() < 1e-4) _d.set(dir.x, 0, dir.z);
    if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1);
    this.horiz = _d.normalize().clone();
  }
  update(dt) {
    const g = this.game, fx = this.spells.fx, c = this.color;
    this.age += dt;
    if (this.age < FALL) {
      const k = Math.min(1, this.age / FALL);
      // pillar of light from the sky marking the target, intensifying
      const rib = fx.ribbons;
      rib.start();
      rib.point(this.point.x, this.point.y + 60, this.point.z, 0.15 + 0.5 * k, c.r, c.g * 0.6, c.b * 0.4, 0.1 * k, 0);
      rib.point(this.point.x, this.point.y + 0.2, this.point.z, 0.25 + 0.8 * k, c.r, c.g * 0.7, c.b * 0.4, 0.5 * k, 0.4 * k);
      rib.end();
      // the beam's pool of light on the ground + a modest glow where it lands (fades out at the ground)
      groundGlow(fx.glows, g.terrain, this.point.x, this.point.y, this.point.z, 2.5 + 3.5 * k, c.r, c.g * 0.6, c.b * 0.35, 0.3 * k, 0);
      fx.glows.add(this.point.x, this.point.y + 0.5, this.point.z, 0.8 + 0.9 * k, c.r, c.g * 0.7, c.b * 0.4, 0.4 * k, 0.15 * k);
      if (Math.random() < dt * 40) {
        const a = Math.random() * Math.PI * 2, r = Math.sqrt(Math.random()) * this.radius * 0.8;
        _p.set(this.point.x + Math.cos(a) * r, this.point.y, this.point.z + Math.sin(a) * r);
        const ter = g.terrain; if (ter && ter.inside(_p.x, _p.z)) _p.y = ter.heightAt(_p.x, _p.z) + 0.1;
        g.particles?.emit?.('ember', _p, 2, RISE);
      }
      if (this.local) { const h = g.rig?.hands; if (h && Math.random() < dt * 8) { h.right?.haptic?.(0.15 + 0.3 * k, 30); h.left?.haptic?.(0.15 + 0.3 * k, 30); } }
      if (!this.launched && this.age >= 0.05) this._launch();
      return true;
    }
    if (this.age > FALL + 2.6) { this._end(); return false; }
    return true;
  }
  _launch() {
    this.launched = true;
    const g = this.game, P = g.projectiles;
    const t = FALL - this.age;
    _p.copy(this.point).addScaledVector(this.horiz, -25); _p.y += 70;
    _v.subVectors(this.point, _p).divideScalar(Math.max(0.2, t));
    SPAWN.power = this.power >= 2 ? 1.35 : 1;
    const m = P?.spawn?.('meteor', _p, _v, this.owner, SPAWN);
    if (m) m.authority = this.authority !== false;
    this.meteor = m;
  }
  _end() {
    if (this.done) return;
    this.done = true;
    const sp = this.spells, g = this.game;
    if (g.sky?.setMood && sp._meteorMood > 0 && --sp._meteorMood === 0) g.sky.setMood(sp._prevMood || 'dusk', 3);
  }
  dispose() { this._end(); this.marker?.kill(); }
}

export default {
  id: 'meteor', kind: 'spell', category: 'fire', name: '隕星', glyph: '星', color: '#ffb347',
  cost: 0, cooldown: 2, ult: true, rarity: 5, costMode: 'cast',
  description: '奥義。狙った地点に魔法陣を開き、燃え盛る隕石を落とす。広範囲を吹き飛ばし大地を焦がす。',
  press(ctx) {
    const st = ctx.state;
    const pt = kit.aimGround(ctx, 80, true);
    st.point = pt ? pt.clone() : null; st.charge = 0;
    if (pt) st.marker = ctx.spells.effects.marker(pt, 9, colorOf(this), 30);
  },
  hold(ctx, dt) {
    const st = ctx.state;
    const pt = kit.aimGround(ctx, 80, true);
    if (pt) {
      if (!st.point) { st.point = pt.clone(); st.marker = ctx.spells.effects.marker(pt, 9, colorOf(this), 30); }
      st.point.copy(pt); st.marker?.pos.copy(pt);
    }
    st.charge = Math.min(1, ctx.t / 0.6);
    hapticRamp(ctx, dt, 0.15 + 0.3 * st.charge, 0.09, 30);
  },
  release(ctx) {
    const st = ctx.state;
    st.marker?.kill(); st.marker = null; st.charge = 0;
    if (ctx.cancelled) { st.point = null; return; }
    if (!st.point) { ctx.fizzle('target'); return; }
    if (!ctx.commit()) { st.point = null; ctx.fizzle('ult'); return; }
    ctx.haptic(1, 120); ctx.otherHand?.haptic?.(0.8, 120);
    ctx.aim(_d, 0, 80);
    ctx.cast(st.point, _d, 1, null);
    st.point = null;
  },
  execute(ctx, pl) {
    ctx.spells.effects.add(new MeteorStrike(ctx.spells, ctx.owner, ctx.authority !== false, pl.origin, pl.dir, pl.power, this.color, ctx.local));
  },
};
