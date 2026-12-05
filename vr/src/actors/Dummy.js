// Dummy 木人 (training dummy): a weathered wooden post-and-crossbeam figure stuffed with straw, rope-bound, with a
// dented iron pot for a helmet and a painted target on its chest, standing on mossy footing stones. Infinite hp
// (refills), shows damage numbers, wobbles on its post when hit. Never targeted by AI (team 'dummy').
import * as THREE from 'three';
import { Actor } from './Actor.js';
import { gen } from './chunks.js';
import { MAT } from './ChunkRender.js';
import { clamp } from '../core/math.js';

const _f = new THREE.Vector3();

export class Dummy extends Actor {
  static def = {
    ...Actor.def, name: '木人', hp: 1000, radius: 0.42, height: 1.9, mass: 150, team: 'dummy', fixed: true, noTarget: true, rise: 0.6,
    glow: 0x000000, hitBurst: 'woodSplinters', hitSound: 'wood_hit', deathSound: 'wood_break', thinkHz: 2,
  };

  constructor(sys, type, pos, opts = {}) { super(sys, type, pos, { ...opts, team: 'dummy', elite: null, level: 1 }); }

  static prepare(lib) {
    const W = { round: 0.3, rough: 0.03, soft: 0.55 }, S = { round: 0.7, rough: 0.075, soft: 0.7, freq: 3.2 };
    lib.define('d.post', gen.prism(1.5, 0.085, 0.075, { up: true, sides: 8, rings: 3, jitter: 0.05, seed: 51, cap: 0.2 }), W);
    lib.define('d.beam', gen.prism(1.3, 0.06, 0.055, { up: true, sides: 7, rings: 2, jitter: 0.06, seed: 52 }), W);
    lib.define('d.torso', gen.boulder(0.3, 0.36, 0.25, { n: 18, jitter: 0.12, seed: 53 }), { ...S, detail: 2 });
    lib.define('d.head', gen.boulder(0.19, 0.2, 0.19, { n: 14, jitter: 0.1, seed: 54 }), S);
    lib.define('d.rope', gen.prism(0.06, 0.3, 0.29, { up: true, sides: 9, rings: 2, jitter: 0.03, seed: 55, cap: 0 }), W);
    lib.define('d.pot', gen.boulder(0.21, 0.15, 0.21, { n: 16, flat: 0.6, jitter: 0.07, seed: 56 }), { round: 0.6, rough: 0.03, soft: 0.8 });
    lib.define('d.base', gen.boulder(0.3, 0.17, 0.27, { n: 14, flat: 0.4, seed: 57 }), { round: 0.6, rough: 0.05, soft: 0.5 });
    lib.define('d.disc', gen.prism(0.045, 0.17, 0.17, { up: true, sides: 10, rings: 2, jitter: 0.02, cap: 0, seed: 58 }), W);
    lib.define('d.hand', gen.boulder(0.1, 0.14, 0.1, { n: 12, seed: 59 }), S);
  }

  build() {
    const rig = this.rig, R = rig.root;
    const post = this.post = rig.bone('post', R, 0, 0.04, 0);
    const wood = 0x70502f, straw = 0xc7a450, rope = 0x4b3a26;
    rig.add(R, 'd.base', 0.1, 0.09, 0.06, 0, 0.3, 0, { tint: 0x8c867a, moss: 0.67 });
    rig.add(R, 'd.base', -0.14, 0.07, -0.08, 0, 2.2, 0, { tint: 0x7f7a70, moss: 1, s: 0.75 });
    rig.add(post, 'd.post', 0, 0, 0, 0, 0, 0, { tint: wood, mat: MAT.WOOD, piece: 'wood' });
    rig.add(post, 'd.beam', -0.65, 1.22, 0, 0, 0, -Math.PI / 2, { tint: 0x7a5936, mat: MAT.WOOD, piece: 'wood' });
    rig.add(post, 'd.torso', 0, 0.98, 0, 0, 0.4, 0, { tint: straw, mat: MAT.STRAW, piece: 'thatch', lag: 0.02 });
    rig.add(post, 'd.rope', 0, 0.83, 0, 0.05, 0, 0.04, { tint: rope, mat: MAT.STRAW, piece: 'thatch' });
    rig.add(post, 'd.rope', 0, 1.1, 0, -0.04, 1, -0.05, { tint: rope, mat: MAT.STRAW, piece: 'thatch', s: 0.93 });
    rig.add(post, 'd.head', 0, 1.53, 0, 0, 0, 0, { tint: 0xd2b060, mat: MAT.STRAW, piece: 'thatch', lag: 0.03 });
    rig.add(post, 'd.pot', 0, 1.67, 0.01, -0.12, 0, 0.1, { tint: 0x5c6068, mat: MAT.METAL, piece: 'iron', loose: true, lag: 0.03 });
    rig.add(post, 'd.disc', 0, 1.02, -0.255, Math.PI / 2, 0, 0, { tint: 0xc9a468, mat: MAT.WOOD, piece: 'plank' });
    rig.add(post, 'd.disc', 0, 1.02, -0.275, Math.PI / 2, 0, 0, { tint: 0xa8301c, mat: MAT.WOOD, piece: 'plank', s: 0.5 });
    rig.add(post, 'fx.eye', -0.07, 1.56, -0.168, 0, 0, 0.2, { tint: 0x16110d, mat: MAT.OBSIDIAN });
    rig.add(post, 'fx.eye', 0.07, 1.55, -0.168, 0, 0, -0.25, { tint: 0x16110d, mat: MAT.OBSIDIAN });
    for (const s of [-1, 1]) rig.add(post, 'd.hand', 0.66 * s, 1.2, 0, 0, s, 0.2 * s, { tint: straw, mat: MAT.STRAW, piece: 'thatch', lag: 0.04 });
    this.wx = 0; this.wz = 0; this.vx = 0; this.vz = 0;       // post wobble (local tilt + angular velocity)
  }

  /** Never dies: the hit is shown and the hp bar refills. */
  damage(amount, type, source, point, dir, quiet) {
    this.hp = this.maxHp;
    const a = super.damage(Math.min(amount, this.maxHp - 1), type, source, point, dir, quiet);
    if (a > 0 && !(quiet || this._dot)) this._kick(clamp(a / 18, 0.4, 3));
    return a;
  }

  _kick(k) {
    this.forward(_f);
    const d = this.lastHitDir, lz = -(d.x * _f.x + d.z * _f.z), lx = d.x * -_f.z + d.z * _f.x;
    this.vx += lx * k * 3; this.vz += lz * k * 3;
  }

  applyImpulse(imp) { this.lastHitDir.set(imp.x, 0, imp.z).normalize(); this._kick(clamp(Math.hypot(imp.x, imp.z) / (this.mass * 4), 0.2, 3)); }

  onCut(plane, owner) {
    this._kick(2.5);
    this.game.particles?.burst?.('leafBurst', this.center, 0.8, null, { color: 0xd8b860, color2: 0xb89040 });
    super.onCut(plane, owner);
  }

  think() { if (this.game.time.now - this.lastDamageTime > 2.5) this.hp = this.maxHp; }

  animate(dt) {
    const h = Math.min(dt, 1 / 50);
    this.vx += (-this.wx * 110 - this.vx * 4.5) * h; this.vz += (-this.wz * 110 - this.vz * 4.5) * h;
    this.wx = clamp(this.wx + this.vx * h, -0.6, 0.6); this.wz = clamp(this.wz + this.vz * h, -0.6, 0.6);
    this.post.rx = this.wz; this.post.rz = -this.wx;
  }
}
