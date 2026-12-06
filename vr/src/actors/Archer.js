// Archer 石弓兵 (stone arbalest soldier): a lean stone-and-timber frame — V-shaped chest stone on a timber spine,
// hooded head with a single visor eye, long thin timber limbs with stone greaves, a quiver of bolts, and a right
// forearm that IS an arbalest (stock + swept bow limbs + loaded bolt). Keeps 14-22 m, strafes, leads its shots
// (telegraph: raises the arm, draw sound, glint at the bolt tip), and runs away when rushed.
import * as THREE from 'three';
import { Actor } from './Actor.js';
import { gen } from './chunks.js';
import { Gait } from './ChunkRig.js';
import { MAT, GLOW } from './ChunkRender.js';
import { clamp, damp, wrapPI } from '../core/math.js';

const _v = new THREE.Vector3(), _a = new THREE.Vector3(), _vel = new THREE.Vector3(), _f = new THREE.Vector3();
const AIM = 0.75, H = Math.PI / 2;
const BOLT = { style: 'bolt', radius: 0.07, size: 0.09, color: '#cfe4ff', emissive: 0.5, gravity: 0.15, life: 3.5, damage: 10, dmgType: 'impact', trail: { color: '#bcd8ff', width: 0.035, core: 0.6 }, hitSound: 'arrow_hit', stick: true };

export class Archer extends Actor {
  static def = { ...Actor.def, name: '石弓兵', hp: 45, radius: 0.36, height: 1.85, mass: 170, speed: 2.9, turn: 5, glow: 0x9fd8ff, thinkHz: 7, hitBurst: 'stoneChips' };

  static prepare(lib) {
    const B = { round: 0.5, rough: 0.045, soft: 0.45 }, W = { round: 0.3, rough: 0.03, soft: 0.55 };
    lib.define('a.torso', gen.slab(0.42, 0.5, 0.27, { bevel: 0.35, taper: 1.28, jitter: 0.08, seed: 81 }), { ...B, detail: 2 });
    lib.define('a.hip', gen.slab(0.3, 0.2, 0.22, { bevel: 0.35, taper: 0.85, seed: 82 }), B);
    lib.define('a.spine', gen.prism(0.52, 0.05, 0.045, { up: true, sides: 7, rings: 2, seed: 83 }), W);
    lib.define('a.head', gen.slab(0.25, 0.31, 0.28, { bevel: 0.4, taper: 0.6, seed: 84 }), { ...B, detail: 2, round: 0.7 });
    lib.define('a.limb', gen.prism(0.46, 0.05, 0.042, { sides: 6, rings: 2, seed: 85, jitter: 0.08 }), W);
    lib.define('a.sleeve', gen.prism(0.22, 0.08, 0.07, { seed: 86 }), B);
    lib.define('a.foot', gen.slab(0.14, 0.09, 0.3, { bevel: 0.35, taper: 0.7, seed: 87 }), B);
    lib.define('a.stock', gen.slab(0.1, 0.1, 0.62, { bevel: 0.3, seed: 88 }), W);
    lib.define('a.bow', gen.prism(0.42, 0.036, 0.02, { sides: 5, rings: 3, bend: 0.18, seed: 89, up: true }), W);
    lib.define('a.bolt', gen.shard(0.5, 0.024, { sides: 4, seed: 90, jitter: 0.05 }), { round: 0.1, rough: 0.01, soft: 0.2 });
    lib.define('a.quiver', gen.prism(0.4, 0.07, 0.06, { sides: 6, rings: 2, seed: 91 }), W);
    lib.define('a.pauldron', gen.plate(0.3, 0.22, 0.05, { bow: 0.25, seed: 92 }), B);
  }

  build() {
    const rig = this.rig, R = rig.root, gc = rig.glowColor.getHex();
    const T = (k = 1) => new THREE.Color(0x8a8f96).multiplyScalar(k * (0.92 + Math.random() * 0.16));
    const wood = { tint: 0x6e5132, mat: MAT.WOOD, piece: 'wood' }, dark = { tint: 0x54402a, mat: MAT.WOOD, piece: 'wood' };
    const pelvis = this.pelvis = rig.bone('pelvis', R, 0, 0.95, 0);
    const spine = this.spine = rig.bone('spine', pelvis, 0, 0.1, 0);
    const chest = this.chest = rig.bone('chest', spine, 0, 0.44, 0);
    const head = this.head = rig.bone('head', chest, 0, 0.4, -0.03);
    rig.add(pelvis, 'a.hip', 0, 0, 0, 0, 0, 0, { tint: T(0.9) });
    rig.add(spine, 'a.spine', 0, -0.05, 0.02, 0, 0, 0, wood);
    rig.add(chest, 'a.torso', 0, 0.04, 0, -0.08, 0, 0, { tint: T(1), moss: 0.34, glow: 0.7 });
    rig.add(chest, 'a.quiver', -0.12, 0.3, 0.2, 0.3, 0, 0.35, { ...dark, loose: true });
    for (let i = 0; i < 3; i++) rig.add(chest, 'a.bolt', -0.2 + i * 0.035, 0.22, 0.2 + (i % 2) * 0.03, -0.3, 0, 0.35, { tint: 0x9aa4b0, mat: MAT.METAL, piece: 'iron', s: 0.8, loose: true });
    rig.add(head, 'a.head', 0, 0.08, 0, 0, 0, 0, { tint: T(0.95), lag: 0.02 });
    rig.glow(head, 'fx.eye', 0, 0.06, -0.15, gc, { s: 1.5, level: 2.4 });
    const shR = this.shR = rig.bone('shR', chest, 0.27, 0.22, 0), elR = this.elR = rig.bone('elR', shR, 0, -0.34, 0);
    const shL = this.shL = rig.bone('shL', chest, -0.27, 0.22, 0), elL = this.elL = rig.bone('elL', shL, 0, -0.34, 0);
    rig.add(shR, 'a.pauldron', 0.03, 0.06, 0, H, -H, 0, { tint: T(0.85), loose: true, lag: 0.02 });
    rig.add(shL, 'a.pauldron', -0.03, 0.06, 0, H, H, 0, { tint: T(0.85), loose: true, lag: 0.02 });
    rig.add(shR, 'a.limb', 0, 0, 0, 0, 0, 0, { ...wood, s: 0.78 });
    rig.add(shL, 'a.limb', 0, 0, 0, 0, 1, 0, { ...wood, s: 0.78 });
    rig.add(elL, 'a.limb', 0, 0, 0, 0, 2, 0, { ...wood, s: 0.76 });
    rig.add(elL, 'a.sleeve', 0, -0.1, 0, 0, 0, 0, { tint: T(0.9) });
    // the arbalest forearm: stock along the forearm, bow limbs swept back at the muzzle, loaded bolt
    rig.add(elR, 'a.stock', 0, -0.3, 0, H, 0, 0, wood);
    rig.add(elR, 'a.sleeve', 0, -0.02, 0, 0, 0, 0, { tint: T(0.9), s: 1.15 });
    rig.add(elR, 'a.bow', 0, -0.54, 0, -H, 0, H, dark);
    rig.add(elR, 'a.bow', 0, -0.54, 0, -H, 0, -H, dark);
    this.bolt = rig.add(elR, 'a.bolt', 0, -0.14, -0.065, Math.PI, 0, 0, { tint: 0xb4c0cc, mat: MAT.METAL, piece: 'iron' });
    this.glint = rig.glow(elR, 'fx.orb', 0, -0.66, -0.065, gc, { s: 0.07, mode: GLOW.HALO, level: 0 });
    const legs = [];
    for (const s of [-1, 1]) {
      const hip = rig.bone('hip', pelvis, 0.13 * s, -0.05, 0), up = rig.bone('thigh', R), lo = rig.bone('shin', R), ft = rig.bone('foot', R);
      rig.add(up, 'a.limb', 0, 0, 0, 0, s, 0, wood);
      rig.add(lo, 'a.limb', 0, 0, 0, 0, 2 * s, 0, wood);
      rig.add(lo, 'a.sleeve', 0, -0.18, 0, 0, s, 0, { tint: T(0.92), s: 1.1 });
      rig.add(ft, 'a.foot', 0, 0, -0.05, 0, 0, 0, { tint: T(0.88) });
      legs.push({ hip, upper: up, lower: lo, foot: ft, a: 0.46, b: 0.46, hx: 0.16 * s, hz: 0.02, group: s > 0 ? 1 : 0 });
    }
    this.gait = new Gait(this, rig, legs, { stepLen: 0.8, stepTime: 0.26, lift: 0.14, footY: 0.05 });
    this.cool = 0.8 + Math.random() * 1.2; this.strafeT = 0; this.strafeDir = Math.random() < 0.5 ? 1 : -1;
    this.aimK = 0; this.aimPitch = 0; this.reload = 0; this.shots = 0;
  }

  think(dt) {
    const tg = this.findTarget();
    if (!tg) { this.stop(); return; }
    const dx = tg.position.x - this.position.x, dz = tg.position.z - this.position.z, d = Math.max(0.1, this.targetDist);
    if (this.state === 'aim') { this.stop(); this.faceTarget(tg); return; }
    if (this.disarmed) {                                                                // no crossbow arm: kick
      if (d > 1.1 + (tg.radius || 0.4)) this.steer(dx, dz, this.def.speed);
      else { this.stop(); this.faceTarget(tg); if (this.cool <= 0) { this.meleeHit(tg, 6 * this.dmgScale, 4); this.cool = 1.4; } }
      return;
    }
    if (d < 9) { this.steer(-dx, -dz, this.def.speed * 1.25); return; }               // rushed: run
    const see = this.canSee(tg);
    if (!see) { this.steer(dx, dz, this.def.speed); return; }
    this.strafeT -= dt;
    if (this.strafeT <= 0) { this.strafeT = 1.5 + Math.random() * 2; this.strafeDir = -this.strafeDir; }
    const nx = dx / d, nz = dz / d, rad = d > 22 ? 1 : d < 14 ? -0.7 : 0;
    this.steer(nx * rad - nz * this.strafeDir * 0.7, nz * rad + nx * this.strafeDir * 0.7, this.def.speed * 0.6, true);
    this.faceTarget(tg);
    if (this.cool <= 0 && d < 36 && Math.abs(wrapPI(this.faceYaw - this.yaw)) < 0.6) {
      this.setState('aim'); this.stop();
      this.game.audio?.play?.('bow_draw', this.center, { volume: 0.7 });
    }
  }

  act(dt) {
    if (this.cool > 0) this.cool -= dt;
    if (this.reload > 0) { this.reload -= dt; if (this.reload <= 0) this.rig.setVisible(this.bolt, true); }
    if (this.state !== 'aim') return;
    if (this.disarmed) { this.setState('idle'); return; }
    this.stop();
    const tg = this.target;
    if (!tg || !tg.alive) { this.setState('idle'); return; }
    this.faceTarget(tg);
    if (this.targetDist < 5) { this.setState('idle'); this.cool = 0.8; return; }       // too close: break off
    if (this.stateT >= AIM) { this._shoot(tg); this.setState('idle'); this.cool = 2.2 + Math.random() * 0.8; }
  }

  /** Losing the right arm loses the arbalest: no more aiming or bolts (it closes in and kicks instead). */
  onLimbLost(name, limb, plane, owner) {
    super.onLimbLost(name, limb, plane, owner);
    if (name === 'armR') { this.disarmed = true; if (this.state === 'aim') this.setState('idle'); }
  }

  _muzzle(out) { return out.set(0, -0.62 * this.scale, -0.065 * this.scale).applyQuaternion(this.elR.wq).add(this.elR.wp); }

  _shoot(tg) {
    const g = this.game, speed = 30;
    this._muzzle(_v);
    this.leadPoint(tg, _v, speed, _a, 0.9);
    this.ballisticVel(_v, _a, speed, BOLT.gravity, _vel);
    BOLT.damage = 10 * this.dmgScale;
    g.projectiles?.spawn?.('custom', _v, _vel, this, BOLT);
    g.audio?.play?.('bow_release', _v, { volume: 0.8 });
    this.rig.setVisible(this.bolt, false); this.reload = 1.1; this.shots++;
  }

  animate(dt) {
    const g = this.gait, t = this.age, tg = this.target;
    const sp = Math.hypot(this.velocity.x, this.velocity.z), run = clamp(sp / this.def.speed, 0, 1);
    const breath = Math.sin(t * 1.9 + this.thinkT);
    const aiming = this.state === 'aim';
    this.aimK = damp(this.aimK, aiming ? 1 : 0, aiming ? 9 : 5, dt);
    const k = this.aimK;
    this.forward(_f);
    const fl = this.flinch, flF = fl.x * _f.x + fl.z * _f.z;
    this.pelvis.pos.y = 0.95 - 0.08 * g.spread + 0.006 * breath - 0.03 * k;
    this.pelvis.pos.x = g.sway * 0.03;
    this.spine.rx = -0.06 - 0.16 * run - flF * 0.4;
    this.chest.ry = 0.35 * k;
    let pitch = 0, hy = 0;
    if (tg) {
      const dx = tg.position.x - this.position.x, dz = tg.position.z - this.position.z, d = Math.hypot(dx, dz) + 0.5;
      pitch = clamp(Math.atan2((tg.center ? tg.center.y : tg.position.y + 1) - this.shR.wp.y, d) + d * 0.004, -0.6, 0.8);
      hy = clamp(wrapPI(Math.atan2(-dx, -dz) - this.yaw), -1, 1);
    }
    this.aimPitch = damp(this.aimPitch, pitch, 8, dt);
    this.head.ry = hy * 0.8 - this.chest.ry; this.head.rx = 0.05 + this.aimPitch * 0.6;
    const L = g.legs[0], Rr = g.legs[1];
    const swing = clamp(((L.cur.x - Rr.cur.x) * _f.x + (L.cur.z - Rr.cur.z) * _f.z) / (0.8 * this.scale), -1, 1);
    // right arm: carried low and forward -> raised straight at the target while aiming
    this.shR.rx = (0.35 + 0.1 * breath) * (1 - k) + (H + this.aimPitch) * k - this.spine.rx; this.shR.ry = -0.35 * k;
    this.elR.rx = 1.0 * (1 - k) + 0.04 * k;
    this.shL.rx = 0.15 - swing * 0.5 * (1 - k) + 0.9 * k; this.shL.rz = -0.12; this.elL.rx = 0.4 + 0.9 * k;
    const draw = aiming ? clamp(this.stateT / AIM, 0, 1) : 0;
    this.glint.glow = 3 * draw * draw; this.glint.gscale = 0.6 + 1.6 * draw;
    if (draw > 0) this.rig.dirty = true;
    this.rig.setGlowLevel(1 + 0.8 * draw);
  }
}
