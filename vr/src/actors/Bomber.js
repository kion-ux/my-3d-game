// Bomber 爆ぜ蟲 (burst beetle): a small, fast chitinous beetle — wedge head with mandibles and antennae, thorax,
// half-open wing cases over a swelling, glowing sac, six IK legs in a tripod gait. Rushes its target, stops, hisses
// while the sac swells (ground telegraph) and explodes. Telekinesis-grabbable: thrown back it explodes on impact,
// credited to the thrower. Killed early, the sac pops in a smaller blast credited to the killer (chain reactions).
import * as THREE from 'three';
import { Actor } from './Actor.js';
import { gen } from './chunks.js';
import { Gait } from './ChunkRig.js';
import { MAT, GLOW } from './ChunkRender.js';
import { clamp } from '../core/math.js';

const H = Math.PI / 2, FUSE = 0.9;

export class Bomber extends Actor {
  static def = {
    ...Actor.def, name: '爆ぜ蟲', hp: 22, radius: 0.4, height: 0.72, mass: 45, speed: 5.2, accel: 9, turn: 7, grabbable: true, glow: 0xffa028,
    hitBurst: 'bloodless', hitSound: 'wood_hit', deathSound: null, thinkHz: 8, rise: 0.5, aim: 0.5,
  };

  static prepare(lib) {
    const C = { round: 0.6, rough: 0.03, soft: 0.75 };
    lib.define('i.head', gen.slab(0.26, 0.14, 0.24, { bevel: 0.4, taper: 0.7, seed: 101 }), C);
    lib.define('i.thorax', gen.boulder(0.2, 0.15, 0.19, { n: 14, jitter: 0.1, seed: 102, flat: 0.3 }), C);
    lib.define('i.sac', gen.boulder(0.27, 0.25, 0.32, { n: 20, jitter: 0.05, seed: 103 }), { detail: 2, round: 0.9, rough: 0.02, soft: 1 });
    lib.define('i.wing', gen.plate(0.3, 0.5, 0.03, { bow: 0.3, taper: 0.6, seed: 104 }), C);
    lib.define('i.leg', gen.prism(0.3, 0.035, 0.022, { sides: 5, rings: 2, seed: 105, jitter: 0.08, cap: 0.3 }), C);
    lib.define('i.shin', gen.prism(0.34, 0.025, 0.008, { sides: 5, rings: 2, seed: 106, cap: 0.2 }), C);
    lib.define('i.mandible', gen.shard(0.16, 0.03, { sides: 4, lean: 0.35, seed: 107 }), C);
    lib.define('i.horn', gen.shard(0.22, 0.016, { sides: 4, lean: 0.2, seed: 108 }), C);
  }

  build() {
    const rig = this.rig, R = rig.root, gc = rig.glowColor.getHex();
    const shell = (hex, o = {}) => ({ tint: new THREE.Color(hex).multiplyScalar(0.9 + Math.random() * 0.2), mat: MAT.CHITIN, piece: 'bone', glow: 0.3, ...o });
    const body = this.bodyB = rig.bone('body', R, 0, 0.36, 0);
    const head = this.head = rig.bone('head', body, 0, 0, -0.36);
    const sacB = this.sacB = rig.bone('sac', body, 0, 0.06, 0.28);
    rig.add(body, 'i.thorax', 0, 0, -0.1, 0, 0, 0, shell(0x33271d));
    rig.add(head, 'i.head', 0, 0, 0, 0.15, 0, 0, shell(0x2a2019));
    for (const s of [-1, 1]) {
      rig.add(head, 'i.mandible', 0.08 * s, -0.03, -0.1, -H, 0, 0.4 * s, shell(0x1c1612, { s: 1 }));
      rig.add(head, 'i.horn', 0.07 * s, 0.06, -0.04, -0.9, 0, -0.45 * s, shell(0x1c1612, { lag: 0.03 }));
      rig.glow(head, 'fx.eye', 0.1 * s, 0.035, -0.085, 0xff5a30, { s: 0.6, level: 2, ry: -0.6 * s });
      rig.add(body, 'i.wing', 0.15 * s, 0.2, 0.26, H + 0.25, 0.22 * s, -0.55 * s, shell(0x3c2a1a, { loose: true, lag: 0.03 }));
    }
    this.sac = rig.add(sacB, 'i.sac', 0, 0, 0, 0, 0, 0, { tint: 0x8a4214, mat: MAT.CHITIN, piece: 'bone', glow: 3 });
    this.sacGlow = rig.glow(sacB, 'fx.orb', 0, 0, 0, gc, { s: 0.33, mode: GLOW.HALO, level: 0.5 });
    const legs = [];
    const Z = [-0.2, 0.02, 0.24], HZ = [-0.4, 0.03, 0.46];
    for (let i = 0; i < 3; i++) for (const s of [-1, 1]) {
      const hip = rig.bone('hip', body, 0.16 * s, -0.05, Z[i]), up = rig.bone('leg', R), lo = rig.bone('shin', R), ft = rig.bone('foot', R);
      rig.add(up, 'i.leg', 0, 0, 0, 0, 0, 0, shell(0x241b15));
      rig.add(lo, 'i.shin', 0, 0, 0, 0, 0, 0, shell(0x1c1612));
      legs.push({ hip, upper: up, lower: lo, foot: ft, a: 0.3, b: 0.34, hx: 0.5 * s, hz: HZ[i], group: (i + (s > 0 ? 1 : 0)) % 2 });
    }
    this.gait = new Gait(this, rig, legs, { stepLen: 0.5, stepTime: 0.11, lift: 0.1, footY: 0, poleZ: 0, poleOut: 0.5, poleY: 1 });
    this.exploded = false; this.popOwner = null; this.pop = false; this.tel = null; this.zig = Math.random() * 6;
  }

  think(dt) {
    if (this.state === 'fuse') return;
    const tg = this.findTarget();
    if (!tg) { this.stop(); return; }
    const dx = tg.position.x - this.position.x, dz = tg.position.z - this.position.z, d = Math.max(0.1, this.targetDist);
    if (d < 2.0 + (tg.radius || 0.4) && Math.abs(tg.position.y - this.position.y) < 3) { this._fuse(); return; }
    const z = Math.sin(this.age * 5 + this.zig) * Math.min(0.5, d * 0.05);              // scuttling zig-zag
    this.steer(dx / d - (dz / d) * z, dz / d + (dx / d) * z, this.def.speed);
  }

  _fuse() {
    const g = this.game;
    this.setState('fuse'); this.stop();
    g.audio?.play?.('fusion_charge', this.center, { volume: 0.6, pitch: 1.7 });
    this.tel = g.vfx?.telegraph?.(this.position, 3.5 * this.scale, FUSE, 0xff5020) || null;
  }

  act(dt) {
    if (this.state !== 'fuse') return;
    this.stop();
    if (this.stateT >= FUSE) this._explode(this, 1);
  }

  /** The blast. owner = who gets the credit (itself: hurts its enemies; a thrower / killer: hurts theirs). */
  _explode(owner, k) {
    if (this.exploded) return;
    this.exploded = true;
    const g = this.game, S = this.scale;
    g.worldFX?.explode?.(this.center, { radius: 3.5 * k * S, damage: 30 * k * this.dmgScale, force: 9 * k, owner, fire: 0.3, crater: 0.2 * k, vfx: 'fire' });
    // gore G8: the sac bursts into ichor (chitin body class; light burst at gore 'magic' / 'off')
    if (g.gore && !g.gore.__null && g.gore.hitFx) g.gore.hitFx(this, this.center, null, 1.3 * k);
    if (this.alive) this.die(owner === this ? null : owner, 'blast');
  }

  onThrownImpact(speed) { if (speed > 3.5) this._explode(this.thrower || this, 1); }

  onDeath(source, type) {
    if (this.tel && this.tel.kill) this.tel.kill();
    if (!this.exploded && type !== 'expire' && type !== 'fall') { this.pop = true; this.popOwner = source; }
  }

  updateDead(dt) {
    if (this.pop && this.deadT > 0.1) { this.pop = false; this._explode(this.popOwner || this, 0.7); }
    return super.updateDead(dt) && !this.pop;
  }

  animate(dt) {
    const t = this.age, g = this.gait;
    const fuse = this.state === 'fuse' ? clamp(this.stateT / FUSE, 0, 1) : 0;
    const held = this.held || this.thrown ? 1 : 0;
    this.bodyB.pos.y = 0.36 - 0.05 * g.spread - 0.08 * fuse + Math.sin(t * 17) * 0.012 * fuse;
    this.bodyB.rx = 0.06 - 0.12 * fuse; this.bodyB.rz = g.sway * 0.06 + Math.sin(t * 40) * 0.03 * fuse;
    this.head.rx = Math.sin(t * 3) * 0.08;
    const swell = 1 + 0.55 * fuse + 0.05 * Math.sin(t * (5 + 30 * fuse)) + 0.15 * held;
    this.sac.gscale = swell; this.sacGlow.gscale = swell * (1 + 0.5 * fuse);
    this.sacGlow.glow = 0.5 + 2.5 * fuse + 0.6 * held; this.rig.dirty = this.rig.dirty || fuse > 0 || held > 0;
    this.rig.setGlowLevel(1 + 3 * fuse + held);
  }
}
