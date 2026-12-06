// 隆起 earth — aim at the ground and release: a stacked stone pillar erupts (0.25 s), launching whatever
// stands there. Hold and drag the aim across the ground to raise a wall (up to 6 segments).
import * as THREE from 'three';
import * as kit from '../kit.js';
import { COLLIDE } from '../../core/config.js';
import { makeRng } from '../../core/math.js';
import { colorOf, hapticRamp } from './common.js';

const _p = new THREE.Vector3(), _d = new THREE.Vector3(), _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion();
const _m = new THREE.Matrix4(), _s = new THREE.Vector3(), _e = new THREE.Euler(), _up = new THREE.Vector3(0, 1, 0);
const _c = new THREE.Color();
const WALL = { wall: 1 };
const MAX_SEG = 6, SEG = 1.6;
const PILLAR = [[1.3, 1.0, 1.3, 0.5], [1.1, 0.9, 1.1, 1.45], [0.8, 0.7, 0.8, 2.25]];
const WALLB = [[1.6, 1.1, 0.7, 0.55], [1.5, 1.0, 0.65, 1.6]];
const IMP = { dir: new THREE.Vector3(0, 1, 0), coneCos: -0.3, up: 1, owner: null, breakStatic: true };
const CLODS = { dir: new THREE.Vector3(0, 1, 0), spread: 0.7, speed: [3, 7], size: [0.08, 0.17], life: [1.5, 2.5] };
const LIVE = [];          // live earth entities (cap)

export class EarthPillar {
  /** seed: block jitter / colour RNG seed (derive it from the payload so every peer builds the same stone). */
  constructor(spells, owner, point, yaw, wall, scale = 1, seed = null) {
    const rnd = seed == null ? Math.random : makeRng(seed);
    this.spells = spells; this.game = spells.game; this.owner = owner;
    this.pos = point.clone(); this.yaw = yaw; this.wall = wall; this.scale = scale;
    this.age = 0; this.life = wall ? 20 : 25; this.dead = false; this.converted = false;
    this.rise = wall ? 0.22 : 0.25;
    const defs = wall ? WALLB : PILLAR;
    this.blocks = defs.map(([x, y, z, off], i) => ({
      size: new THREE.Vector3(x, y, z).multiplyScalar(scale), off: off * scale,
      rot: new THREE.Quaternion().setFromEuler(_e.set((rnd() - 0.5) * 0.1, (rnd() - 0.5) * 0.5, (rnd() - 0.5) * 0.1)),
      color: new THREE.Color().setHSL(0.08 + rnd() * 0.03, 0.12 + rnd() * 0.06, 0.36 + rnd() * 0.08),
    }));
    this.height = (defs[defs.length - 1][3] + defs[defs.length - 1][1] / 2) * scale;
    this.sink = this.height + 0.2;
    this.quat = new THREE.Quaternion().setFromAxisAngle(_up, yaw);
    this.owners = { kind: 'earth', entity: this };
    this.body = null; this._makeBody();
    LIVE.push(this);
    if (LIVE.length > 14) LIVE[0].age = Math.max(LIVE[0].age, LIVE[0].life);   // oldest sinks
  }
  _makeBody() {
    const P = this.game.physics, R = P?.RAPIER;
    if (!R) return;
    const y0 = this.pos.y - this.sink;
    this.body = P.createBody(R.RigidBodyDesc.kinematicPositionBased().setTranslation(this.pos.x, y0, this.pos.z)
      .setRotation({ x: this.quat.x, y: this.quat.y, z: this.quat.z, w: this.quat.w }));
    for (const b of this.blocks) {
      const d = R.ColliderDesc.cuboid(b.size.x / 2 * 0.96, b.size.y / 2, b.size.z / 2 * 0.96).setTranslation(0, b.off, 0)
        .setRotation({ x: b.rot.x, y: b.rot.y, z: b.rot.z, w: b.rot.w })
        .setCollisionGroups(COLLIDE.staticPiece).setFriction(0.9);
      P.createCollider(d, this.body, this.owners);
    }
  }
  _offset() {
    const a = this.age;
    if (a < this.rise) { const k = a / this.rise; return -this.sink * (1 - (1 - (1 - k) * (1 - k) * (1 - k)) * 1.04); }
    if (a < this.rise + 0.12) return this.sink * 0.04 * (1 - (a - this.rise) / 0.12);         // settle overshoot
    if (a > this.life) return -this.sink * Math.min(1, (a - this.life) / 1.2);
    return 0;
  }
  update(dt) {
    if (this.dead) return false;
    this.age += dt;
    const off = this._offset();
    if (this.body) this.body.setNextKinematicTranslation({ x: this.pos.x, y: this.pos.y + off, z: this.pos.z });
    if (!this.converted && this.age > this.rise + 0.15 && this._toPieces()) { this.dispose(); return false; }
    if (this.age > this.life + 1.2) { this.dispose(); return false; }
    if (this.age > this.life && Math.random() < dt * 6) { _p.copy(this.pos); this.game.particles?.emit?.('dust', _p, 1, null); }
    // draw
    const fx = this.spells.fx.blocks;
    // eruption heat: cooled by the time the blocks become real stone pieces (they have no heat glow), so the
    // hand-over does not pop from glowing tan to grey in one frame
    const cool = Math.max(0, 1 - this.age / (this.rise + 0.15)), glow = cool * cool * 0.9;
    for (const b of this.blocks) {
      _p.set(0, b.off + off, 0).applyQuaternion(this.quat).add(this.pos);
      _q.copy(this.quat).multiply(b.rot);
      _m.compose(_p, _q, b.size);
      fx.add(_m, b.color, glow * (0.6 + 0.4 * Math.sin(this.age * 20 + b.off)));
    }
    return true;
  }
  /** Become real destructible stone pieces once risen (needs pieces.spawnBox); false = keep the kinematic body. */
  _toPieces() {
    this.converted = true;
    const P = this.game.pieces;
    if (!P || !P.spawnBox || !P.createStructure) return false;
    const st = P.createStructure(this.wall ? 'earth-wall' : 'earth-pillar');
    const made = [];
    for (const b of this.blocks) {
      _p.set(0, b.off, 0).applyQuaternion(this.quat).add(this.pos);
      _q.copy(this.quat).multiply(b.rot);
      _c.copy(b.color);
      const pc = P.spawnBox({ pos: _p.clone(), quat: _q.clone(), size: b.size.clone(), material: 'stone', static: true, structure: st, color: _c.clone() });
      if (!pc) { for (const m of made) P.remove?.(m); return false; }
      made.push(pc);
    }
    P.finalizeStructure?.(st);
    return true;
  }
  dispose() {
    if (this.dead) return;
    this.dead = true;
    if (this.body) { this.game.physics.removeBody(this.body); this.body = null; }
    const i = LIVE.indexOf(this); if (i >= 0) LIVE.splice(i, 1);
  }
}

/** 32-bit seed from a position rounded to 1 mm (the precision Net sends cast origins with). */
function originSeed(o) {
  let h = 0x811c9dc5;
  for (const v of [o.x, o.y, o.z]) { h = Math.imul(h ^ (Math.round(v * 1000) | 0), 0x01000193) >>> 0; }
  return h >>> 0;
}

/** Visual/physical eruption at a point (shared by the pillar, the wall and fusions). */
export function erupt(game, owner, point, scale, strength) {
  IMP.owner = owner;
  game.worldFX?.impulse?.(point, 2.2 * scale, strength, IMP);
  game.terrain?.raise?.(point.x, point.z, 2.0 * scale, 0.35 * scale);
  game.particles?.burst?.('dirtSpray', point, 1.1 * scale, _up);
  game.particles?.burst?.('dustPuff', point, 1.2 * scale);
  game.particles?.emit?.('clod', point, Math.round(8 * scale), CLODS);
  game.vfx?.ring?.(point, null, { color: 0xd0a060, radius: 3 * scale, life: 0.45, width: 0.3 });
  game.audio?.play?.('earth_rumble', point, { volume: Math.min(1, 0.7 * scale) });
}

export default {
  id: 'earth', kind: 'spell', category: 'earth', name: '隆起', glyph: '岩', color: '#d0a060',
  cost: 15, cooldown: 0.6, rarity: 2, costMode: 'cast', aimsGround: true,
  description: '狙った地面から石柱を突き上げ、上にいるものを打ち上げる。押したまま地面をなぞると石壁を築く。',
  press(ctx) {
    const st = ctx.state;
    const pt = kit.aimGround(ctx, 30, true);
    if (!pt) { ctx.fizzle('target'); return; }
    st.start = pt.clone(); st.last = pt.clone(); st.segs = 0; st.charge = 0.2;
    st.marker = ctx.spells.effects.marker(pt, 1.1, colorOf(this), 30);
  },
  hold(ctx, dt) {
    const st = ctx.state;
    if (!st.start) return;
    const pt = kit.aimGround(ctx, 30, true);
    st.charge = Math.min(1, 0.2 + ctx.t * 2);
    if (pt && st.marker) st.marker.pos.copy(pt);
    hapticRamp(ctx, dt, 0.12 + 0.05 * st.segs, 0.1, 18);
    if (!pt || st.segs >= MAX_SEG) return;
    _d.subVectors(pt, st.last); _d.y = 0;
    const len = _d.length();
    if (len < SEG) return;
    if (st.segs === 0 && !ctx.commit()) { this._end(ctx); ctx.fizzle('mana'); return; }
    _d.divideScalar(len);
    // place a segment centred between the last anchor and the next one
    const n = Math.min(Math.floor(len / SEG), MAX_SEG - st.segs);
    for (let i = 0; i < n; i++) {
      _p.copy(st.last).addScaledVector(_d, SEG * 0.5);
      const ter = ctx.game.terrain; if (ter && ter.inside(_p.x, _p.z)) _p.y = ter.heightAt(_p.x, _p.z);
      ctx.cast(_p, _d, 1, WALL);
      st.last.addScaledVector(_d, SEG);
      st.segs++;
    }
    ctx.haptic(0.6, 40);
  },
  release(ctx) {
    const st = ctx.state;
    if (ctx.cancelled || !st.start) { this._end(ctx); return; }
    if (st.segs === 0) {
      if (!ctx.commit()) { this._end(ctx); ctx.fizzle('mana'); return; }
      const pt = kit.aimGround(ctx, 30, true) || st.start;
      ctx.haptic(0.9, 70);
      ctx.cast(pt, _up, 1, null);
    }
    this._end(ctx);
  },
  _end(ctx) { const st = ctx.state; st.marker?.kill(); st.marker = null; st.start = null; st.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, wall = !!(pl.extra && pl.extra.wall), amp = pl.power >= 2;
    const scale = amp ? 1.45 : 1;
    // deterministic from the payload (execute is replayed on every peer): seed from the origin at the network's
    // 1 mm precision, so the local cast and every replay build identical colliders
    const seed = originSeed(pl.origin);
    const yaw = wall ? Math.atan2(-pl.dir.z, pl.dir.x) : makeRng(seed ^ 0x5bd1e995)() * Math.PI * 2;   // wall: local X (length) along the drag
    const e = new EarthPillar(ctx.spells, ctx.owner, pl.origin, yaw, wall, scale, seed);
    ctx.spells.effects.add(e);
    erupt(g, ctx.owner, pl.origin, wall ? 0.75 * scale : scale, (wall ? 6 : 10) * (amp ? 1.6 : 1));
  },
};
