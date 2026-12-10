// 召喚：石守 summon — aim at the ground and release: a stone guardian rises from a rune circle and
// fights for you (max 2 alive per caster).
import * as THREE from 'three';
import * as kit from '../kit.js';
import { GROUP } from '../../core/config.js';
import { colorOf, hapticRamp } from './common.js';

const _p = new THREE.Vector3(), _q = new THREE.Vector3(), _o = new THREE.Vector3(), _s = new THREE.Vector3(), _down = new THREE.Vector3(0, -1, 0);
const MAX = 2;
const BLOCKED = new THREE.Color('#ff4a3a');
// the guardian's body at spawn (feet at the point): [height, radius] spheres for legs, shoulders + arms, head
const FIT_H = [0.5, 1.3, 1.85], FIT_R = [0.5, 0.82, 0.5];
const Q_STATIC = ((0xffff << 16) | GROUP.STATIC) >>> 0;      // buildings, walls, earth pillars (not loose debris)

/** True when a guardian standing at p would not be inside a building / wall / pillar. */
export function fits(g, p) {
  const ph = g.physics;
  if (!ph?.overlapSphere) return true;
  for (let i = 0; i < FIT_H.length; i++) {
    _q.set(p.x, p.y + FIT_H[i], p.z);
    if (ph.overlapSphere(_q, FIT_R[i], Q_STATIC).length) return false;
  }
  return true;
}

/** Ground (terrain or a static top) under (x, z) near height y, into out. */
export function groundAt(g, x, z, y, out) {
  _o.set(x, y + 1.2, z);
  const hit = kit.raycast(g, _o, _down, 4, kit.Q.ground);
  if (hit) return out.set(x, hit.point.y, z);
  const t = g.terrain;
  return out.set(x, t && t.inside(x, z) ? t.heightAt(x, z) : y, z);
}

/**
 * Where the guardian can rise for an aim point: the point itself when clear, else the nearest clear spot stepping
 * back toward (fromX, fromZ) in 0.3 m steps (and 0.6 m to either side), up to 3 m. Returns out, or null if none.
 */
export function summonSpot(g, point, fromX, fromZ, out) {
  if (fits(g, point)) return out.copy(point);
  let dx = fromX - point.x, dz = fromZ - point.z;
  const len = Math.hypot(dx, dz);
  if (len > 1e-3) { dx /= len; dz /= len; } else { dx = 0; dz = 1; }
  for (let i = 1; i <= 10; i++) {
    const d = i * 0.3;
    if (d > len - 1.0) break;                          // never on top of the caster
    for (let j = 0; j < 3; j++) {
      const side = j === 0 ? 0 : j === 1 ? 0.6 : -0.6;
      groundAt(g, point.x + dx * d - dz * side, point.z + dz * d + dx * side, point.y, out);
      if (fits(g, out)) return out;
    }
  }
  return null;
}
const RISE = { dir: new THREE.Vector3(0, 1, 0), spread: 0.5, speed: [1, 3], size: [0.1, 0.2], life: [0.6, 1.2], color: null };

/** Living summons in spells.summons under key (an owner, or any key object), pruning dead / removed ones. */
export function alive(spells, owner) {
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
    if (!st.aim) st.aim = new THREE.Vector3();
    st.aim.set(Infinity, 0, 0); st.ok = true;
    st.marker = ctx.spells.effects.marker(pt, 1.4, colorOf(this), 30);
  },
  hold(ctx, dt) {
    const st = ctx.state;
    if (!st.point) return;
    const pt = kit.aimGround(ctx, 25, true);
    // the marker shows where the guardian will actually rise (out of walls / pillars), red when nowhere fits
    if (pt && pt.distanceToSquared(st.aim) > 0.01) {
      st.aim.copy(pt);
      const h = ctx.hand.pos, spot = summonSpot(ctx.game, pt, h.x, h.z, st.point);
      st.ok = !!spot;
      if (!spot) st.point.copy(pt);
      st.marker?.pos.copy(st.point);
    }
    st.marker?.color.copy(st.ok ? colorOf(this) : BLOCKED);
    st.charge = Math.min(1, ctx.t / 0.5);
    hapticRamp(ctx, dt, 0.1 + 0.2 * st.charge, 0.1, 25);
  },
  release(ctx) {
    const st = ctx.state;
    st.marker?.kill(); st.marker = null; st.charge = 0;
    if (ctx.cancelled || !st.point) { st.point = null; return; }
    if (st.aim.x === Infinity) st.aim.copy(st.point);
    if (!summonSpot(ctx.game, st.aim, ctx.hand.pos.x, ctx.hand.pos.z, st.point)) { st.point = null; ctx.fizzle('target'); return; }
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
      _p.copy(pl.origin);
      if (i) {                                             // the second one beside the first, also out of walls
        groundAt(g, pl.origin.x + 1.6, pl.origin.z + 0.8, pl.origin.y, _s);
        if (!summonSpot(g, _s, pl.origin.x, pl.origin.z, _p)) _p.copy(_s);
      }
      const a = g.actors?.spawn?.('guardian', _p, { team, summoner: ctx.owner, yaw });
      if (!a) continue;
      let arr = ctx.spells.summons.get(ctx.owner);
      if (!arr) ctx.spells.summons.set(ctx.owner, arr = []);
      arr.push(a);
    }
  },
};
