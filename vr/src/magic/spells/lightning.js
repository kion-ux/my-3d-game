// 雷撃 lightning — tap: instant bolt (aim assist) chaining to 3 hostiles; hold: continuous arc (25 mana/s).
import * as THREE from 'three';
import * as kit from '../kit.js';
import { colorOf, palm, hapticRamp } from './common.js';

const _o = new THREE.Vector3(), _d = new THREE.Vector3(), _p = new THREE.Vector3();
const ARC = { arc: 1, channel: 1 };          // channel: HandView keeps the focus halo small under the palm glow
const BEAM = { origin: null, dir: null, range: 40, damage: 20, chain: 3, chainRadius: 7, chainFalloff: 0.7, color: '#c9b8ff', width: 0.055, life: 0.2, branches: 3, skyFlash: 0.12, sound: 'lightning', volume: 1 };

export default {
  id: 'lightning', kind: 'spell', category: 'storm', name: '雷撃', glyph: '雷', color: '#c9b8ff',
  cost: 15, cooldown: 0.3, rarity: 2, costMode: 'press',
  description: '狙った先へ稲妻を放ち、近くの敵へ連鎖する。濡れた敵と水に強い。長押しで放電し続ける。',
  press(ctx) {
    palm(ctx, _o, 0.12);
    ctx.aim(_d, 6, 40);
    ctx.state.pulse = 0; ctx.state.charge = 0.4;
    ctx.haptic(0.9, 60);
    ctx.cast(_o, _d, 1, null);
  },
  hold(ctx, dt) {
    const st = ctx.state, col = colorOf(this), fx = ctx.spells.fx;
    palm(ctx, _o, 0.1);
    // crackling hand
    const t = ctx.game.time.real;
    for (let i = 0; i < 3; i++) {
      _p.set(Math.sin(t * 41 + i * 2.1), Math.sin(t * 33 + i * 1.3), Math.cos(t * 37 + i)).multiplyScalar(0.05).add(_o);
      fx.glows.add(_p.x, _p.y, _p.z, 0.03, col.r, col.g, col.b, 0.9, 1);
    }
    fx.glows.add(_o.x, _o.y, _o.z, 0.07, col.r, col.g, col.b, 0.45, 0.2);   // small palm glow: the arc and sparks carry it
    if (ctx.t < 0.32) return;
    if (!ctx.drain(25 * dt)) { st.charge = 0; ctx.fizzle('mana'); return; }
    st.charge = 1;
    hapticRamp(ctx, dt, 0.45 + 0.2 * Math.random(), 0.05, 35);
    st.pulse -= dt;
    if (st.pulse <= 0) {
      st.pulse = 0.09;
      ctx.aim(_d, 6, 30);
      ctx.cast(_o, _d, 0.25, ARC);
    }
  },
  release(ctx) { ctx.state.charge = 0; },
  execute(ctx, pl) {
    const arc = !!(pl.extra && pl.extra.arc), amp = pl.power >= 2;
    BEAM.origin = pl.origin; BEAM.dir = pl.dir;
    BEAM.damage = arc ? 5 : amp ? 34 : 20;
    BEAM.chain = arc ? 2 : amp ? 5 : 3;
    BEAM.width = arc ? 0.035 : amp ? 0.08 : 0.055;
    BEAM.life = arc ? 0.11 : 0.22; BEAM.branches = arc ? 1 : 3;
    BEAM.skyFlash = arc ? 0 : 0.12; BEAM.sound = arc ? 'zap' : 'lightning'; BEAM.volume = arc ? 0.5 : 1;
    BEAM.color = this.color;
    kit.beam(ctx, BEAM);
    BEAM.origin = BEAM.dir = null;
  },
};
