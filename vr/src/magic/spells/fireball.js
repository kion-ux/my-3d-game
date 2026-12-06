// 火球 fireball — hold to grow an orb in the palm (0.6 s), release to launch; a fast swing throws it.
import * as THREE from 'three';
import { colorOf, palm, hapticRamp, drawChargeOrb, releaseBurst, throwVector } from './common.js';

const _o = new THREE.Vector3(), _d = new THREE.Vector3(), _v = new THREE.Vector3(), _w = new THREE.Vector3();
const SPAWN = { power: 1, size: 0.17, radius: 0.18 };
const EMBER = { dir: new THREE.Vector3(0, 1, 0), spread: 0.8, speed: [0.3, 1.2], size: [0.06, 0.14], life: [0.25, 0.5] };

export default {
  id: 'fireball', kind: 'spell', category: 'fire', name: '火球', glyph: '火', color: '#ff7a2a',
  cost: 12, cooldown: 0.25, rarity: 1, costMode: 'cast',
  description: '長押しで火球を溜め、離すか振り投げて放つ。着弾で爆発し、草や木を燃やす。',
  press(ctx) {
    ctx.state.charge = 0;
    ctx.state.loop = ctx.sound('charge_loop', null, { loop: true, volume: 0.45 }) || null;
  },
  hold(ctx, dt) {
    const st = ctx.state, col = colorOf(this);
    st.charge = Math.min(1, ctx.t / 0.6);
    palm(ctx, _o, 0.1);
    drawChargeOrb(ctx, _o, st.charge, col, { size: 0.045, grow: 0.075 });
    hapticRamp(ctx, dt, 0.08 + 0.32 * st.charge, 0.07, 25);
    st.loop?.setPosition?.(_o); st.loop?.setPitch?.(0.8 + 0.5 * st.charge);
    if (Math.random() < dt * (10 + 30 * st.charge)) ctx.game.particles?.emit?.('ember', _o, 1, EMBER);
  },
  release(ctx) {
    const st = ctx.state;
    st.loop?.stop?.(); st.loop = null;
    if (ctx.cancelled) { st.charge = 0; return; }
    if (!ctx.commit()) { st.charge = 0; ctx.fizzle('mana'); return; }
    const charge = st.charge || 0;
    st.charge = 0;
    palm(ctx, _o, 0.14);
    const speed = throwVector(ctx, _d, 24 * (0.8 + 0.2 * charge));
    // the caster's own view: the burst sits further out along the throw, so the palm is not blown out on release
    if (ctx.local) _w.copy(_o).addScaledVector(_d, 0.16); else _w.copy(_o);
    releaseBurst(ctx, _w, colorOf(this), (0.6 + 0.6 * charge) * (ctx.local ? 0.8 : 1), 'fireHit');
    ctx.cast(_o, _d, charge, { speed });
  },
  /** Effect (local and network replay). payload.power = charge 0..1 (2 = amplified fusion). */
  execute(ctx, pl) {
    const g = ctx.game, P = g.projectiles;
    const s = pl.power >= 2 ? 1.75 : 0.62 + 0.38 * pl.power;
    const speed = pl.extra?.speed ?? 24;
    SPAWN.power = s; SPAWN.size = 0.15 * Math.pow(s, 0.7); SPAWN.radius = 0.16 * Math.pow(s, 0.5);
    _v.copy(pl.dir).multiplyScalar(speed);
    const p = P?.spawn?.('fireball', pl.origin, _v, ctx.owner, SPAWN);
    if (p) p.authority = ctx.authority !== false;
    g.audio?.play?.('fireball_cast', pl.origin, { volume: 0.7 + 0.3 * Math.min(1, s) });
    // local caster: the muzzle flash starts ahead of the palm and smaller (peers see the full flash at the hand)
    if (ctx.local) g.vfx?.flash?.(_w.copy(pl.origin).addScaledVector(pl.dir, 0.3), 0xffa040, 0.24 * s, 0.1);
    else g.vfx?.flash?.(pl.origin, 0xffa040, 0.35 * s, 0.12);
  },
};
