// 召喚：石守 summon — aim at the ground and release: a stone guardian rises from a rune circle and
// fights for you (max 2 alive per caster).
import * as THREE from 'three';
import * as kit from '../kit.js';
import { colorOf, hapticRamp } from './common.js';

const _p = new THREE.Vector3();
const MAX = 2;
const RISE = { dir: new THREE.Vector3(0, 1, 0), spread: 0.5, speed: [1, 3], size: [0.1, 0.2], life: [0.6, 1.2], color: null };

function alive(spells, owner) {
  const arr = spells.summons.get(owner);
  if (!arr) return 0;
  for (let i = arr.length - 1; i >= 0; i--) if (!arr[i] || arr[i].alive === false || arr[i].removed) arr.splice(i, 1);
  return arr.length;
}

export default {
  id: 'summon', kind: 'spell', category: 'nature', name: '召喚：石守', glyph: '召', color: '#9ad07a',
  cost: 45, cooldown: 3, rarity: 4, costMode: 'cast', aimsGround: true,
  description: '狙った地面に魔法陣を描き、味方の石の守護者を呼び出す（同時に2体まで）。',
  press(ctx) {
    const st = ctx.state;
    if (alive(ctx.spells, ctx.owner) >= MAX) { ctx.fizzle('limit'); return; }
    const pt = kit.aimGround(ctx, 25, true);
    if (!pt) { ctx.fizzle('target'); return; }
    st.point = pt.clone(); st.charge = 0;
    st.marker = ctx.spells.effects.marker(pt, 1.4, colorOf(this), 30);
  },
  hold(ctx, dt) {
    const st = ctx.state;
    if (!st.point) return;
    const pt = kit.aimGround(ctx, 25, true);
    if (pt) { st.point.copy(pt); st.marker?.pos.copy(pt); }
    st.charge = Math.min(1, ctx.t / 0.5);
    hapticRamp(ctx, dt, 0.1 + 0.2 * st.charge, 0.1, 25);
  },
  release(ctx) {
    const st = ctx.state;
    st.marker?.kill(); st.marker = null; st.charge = 0;
    if (ctx.cancelled || !st.point) { st.point = null; return; }
    if (!ctx.commit()) { st.point = null; ctx.fizzle('mana'); return; }
    _p.subVectors(st.point, ctx.hand.pos); _p.y = 0; if (_p.lengthSq() < 1e-4) _p.set(0, 0, -1); _p.normalize();
    ctx.haptic(0.8, 80);
    ctx.cast(st.point, _p, 1, null);
    st.point = null;
  },
  execute(ctx, pl) {
    const g = ctx.game, col = colorOf(this);
    g.vfx?.runeCircle?.(pl.origin, null, 1.8, 2.2, col.getHex());
    g.vfx?.ring?.(pl.origin, null, { color: col.getHex(), radius: 3, life: 0.6, width: 0.25 });
    g.particles?.burst?.('dirtSpray', pl.origin, 0.9);
    RISE.color = col;
    g.particles?.emit?.('magic', pl.origin, 18, RISE);
    g.audio?.play?.('summon', pl.origin, { volume: 1 });
    // only the authoritative side spawns the actor (actors are replicated by their own system)
    if (ctx.authority === false) return;
    const yaw = Math.atan2(-pl.dir.x, -pl.dir.z);               // face away from the caster (rig yaw convention)
    const team = ctx.owner?.team;
    const n = pl.power >= 2 ? 2 : 1;
    for (let i = 0; i < n; i++) {
      if (alive(ctx.spells, ctx.owner) >= MAX + (pl.power >= 2 ? 1 : 0)) break;
      _p.copy(pl.origin); if (i) { _p.x += 1.6; _p.z += 0.8; }
      const a = g.actors?.spawn?.('guardian', _p, { team, summoner: ctx.owner, yaw });
      if (!a) continue;
      let arr = ctx.spells.summons.get(ctx.owner);
      if (!arr) ctx.spells.summons.set(ctx.owner, arr = []);
      arr.push(a);
    }
  },
};
