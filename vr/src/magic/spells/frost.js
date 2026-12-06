// 氷霜 frost — quick tap: piercing ice shard; hold: freezing cone (8 m, 30°) at 10 mana/s.
import * as THREE from 'three';
import * as kit from '../kit.js';
import { colorOf, palm, hapticRamp, releaseBurst } from './common.js';

const _o = new THREE.Vector3(), _d = new THREE.Vector3(), _v = new THREE.Vector3();
const CONE = { cone: 1, channel: 1 }, SHARD = { shard: 1 };   // channel: HandView keeps the focus halo small
const TAP = 0.18;
const CONE_OPTS = { origin: null, dir: null, range: 8, angle: 30, samples: 3, cold: 0.35, damage: 2.5, dmgType: 'cold', status: { frozenAdd: 0.28, frozenMax: 4 } };
const BURST_OPTS = { origin: null, dir: null, range: 12, angle: 36, samples: 4, cold: 1, damage: 18, dmgType: 'cold', status: { frozen: 3.5 }, particles: 'frost', particleCount: 14 };
const SPRAY = { dir: new THREE.Vector3(), spread: 0.45, speed: [6, 11], size: [0.1, 0.22], life: [0.35, 0.75], drag: 1.2 };
const MIST = { dir: new THREE.Vector3(), spread: 0.5, speed: [3, 6], size: [0.35, 0.6], life: [0.5, 0.9] };
const SHARD_OPTS = { power: 1 };
const MIST_AHEAD = 0.12;   // m in front of the palm where the mist puffs are born

export default {
  id: 'frost', kind: 'spell', category: 'frost', name: '氷霜', glyph: '氷', color: '#8fe3ff',
  cost: 10, cooldown: 0.2, rarity: 1, costMode: 'cast',
  description: '長押しで冷気を噴射し、水を凍らせ火を消し敵を凍結させる。短く押すと貫通する氷の矢。',
  press(ctx) { const st = ctx.state; st.cone = false; st.pulse = 0; st.charge = 0; },
  hold(ctx, dt) {
    const st = ctx.state, g = ctx.game, col = colorOf(this);
    palm(ctx, _o, 0.1);
    if (ctx.t < TAP) { st.charge = 0.3 * ctx.t / TAP; ctx.spells.fx.glows.add(_o.x, _o.y, _o.z, 0.08, col.r, col.g, col.b, 0.6, 0.4); return; }
    if (!st.cone) { st.cone = true; st.loop = ctx.sound('frost_loop', _o, { loop: true, volume: 0.6 }) || null; }
    if (!ctx.drain(10 * dt)) { this.release(ctx); ctx.fizzle('mana'); return; }
    st.charge = 1;
    hapticRamp(ctx, dt, 0.25, 0.06, 28);
    st.loop?.setPosition?.(_o);
    // continuous spray visuals
    const h = ctx.hand;
    SPRAY.dir.copy(h.aimDir); MIST.dir.copy(h.aimDir);
    g.particles?.emit?.('frost', _o, Math.random() < 0.5 ? 2 : 1, SPRAY);
    // the big mist puffs start ahead of the palm so they do not bury the hand
    if (Math.random() < dt * 14) g.particles?.emit?.('mist', _v.copy(_o).addScaledVector(h.aimDir, MIST_AHEAD), 1, MIST);
    ctx.spells.fx.glows.add(_o.x, _o.y, _o.z, 0.08, col.r, col.g, col.b, 0.45, 0.2);
    st.pulse -= dt;
    if (st.pulse <= 0) { st.pulse = 0.1; ctx.cast(_o, h.aimDir, 1, CONE); }
  },
  release(ctx) {
    const st = ctx.state;
    st.loop?.stop?.(); st.loop = null; st.charge = 0;
    if (ctx.cancelled || st.cone) return;
    if (!ctx.commit(8)) { ctx.fizzle('mana'); return; }
    palm(ctx, _o, 0.15);
    ctx.aim(_d, 6, 60);
    releaseBurst(ctx, _o, colorOf(this), 0.5, 'iceHit');
    ctx.cast(_o, _d, 1, SHARD);
  },
  execute(ctx, pl) {
    const g = ctx.game, ex = pl.extra || {};
    if (pl.power >= 2) {                                    // amplified: freezing blast
      BURST_OPTS.origin = pl.origin; BURST_OPTS.dir = pl.dir;
      kit.cone(ctx, BURST_OPTS);
      g.particles?.burst?.('iceHit', _v.copy(pl.origin).addScaledVector(pl.dir, 3), 2.2, pl.dir);
      g.vfx?.ring?.(_v, pl.dir, { color: 0xbfefff, radius: 4, life: 0.5 });
      g.audio?.play?.('freeze', pl.origin, { volume: 1 });
      return;
    }
    if (ex.shard) {
      _v.copy(pl.dir).multiplyScalar(40);
      const p = g.projectiles?.spawn?.('iceShard', pl.origin, _v, ctx.owner, SHARD_OPTS);
      if (p) p.authority = ctx.authority !== false;
      g.audio?.play?.('whoosh', pl.origin, { volume: 0.6, pitch: 1.5 });
      return;
    }
    CONE_OPTS.origin = pl.origin; CONE_OPTS.dir = pl.dir;
    kit.cone(ctx, CONE_OPTS);
    CONE_OPTS.origin = CONE_OPTS.dir = null;
  },
};
