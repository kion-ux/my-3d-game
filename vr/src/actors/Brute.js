// Brute 岩投げ (boulder thrower, 3 m): towering, asymmetrical — one enormous mossy boulder arm, a smaller left arm, a
// small head sunk between the shoulders, short thick legs. Slow. Rips a boulder out of the ground (crater), lifts it
// overhead and throws it in an arc at its target (ground telegraph at the landing spot). Up close it slams the ground.
// Extra part colliders follow the fists and head so spells / debris hit the limbs.
import * as THREE from 'three';
import { Actor } from './Actor.js';
import { gen } from './chunks.js';
import { Gait } from './ChunkRig.js';
import { clamp, damp, wrapPI } from '../core/math.js';

const _v = new THREE.Vector3(), _f = new THREE.Vector3(), _a = new THREE.Vector3(), _vel = new THREE.Vector3();
const ease = (t) => { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); };
const RIP = 1.1, LIFT = 0.75, THROW = 0.3, RECOVER = 0.7, SLAM_WIND = 0.8, SLAM_REC = 0.9;

export class Brute extends Actor {
  static def = { ...Actor.def, name: '岩投げ', hp: 160, radius: 0.8, height: 3.0, mass: 1600, speed: 1.25, accel: 4, turn: 2.2, glow: 0xffa040, thinkHz: 6, rise: 1.4 };

  static prepare(lib) {
    const B = { round: 0.6, rough: 0.055, soft: 0.5 };
    lib.define('b.torso', gen.boulder(0.9, 0.7, 0.68, { n: 22, jitter: 0.15, seed: 61 }), { ...B, detail: 2 });
    lib.define('b.gut', gen.boulder(0.72, 0.5, 0.6, { n: 18, seed: 62 }), B);
    lib.define('b.pelvis', gen.boulder(0.55, 0.3, 0.42, { n: 14, seed: 63 }), B);
    lib.define('b.hump', gen.boulder(0.7, 0.4, 0.5, { n: 16, seed: 64, flat: 0.3 }), B);
    lib.define('b.head', gen.slab(0.42, 0.36, 0.44, { bevel: 0.4, taper: 0.8, jitter: 0.1, seed: 65 }), { ...B, detail: 2, round: 0.7 });
    lib.define('b.jaw', gen.slab(0.4, 0.16, 0.3, { bevel: 0.35, taper: 1.2, seed: 66 }), B);
    lib.define('b.shoulderR', gen.boulder(0.56, 0.46, 0.52, { n: 16, seed: 67, flat: 0.3 }), { ...B, detail: 2 });
    lib.define('b.shoulderL', gen.boulder(0.4, 0.34, 0.4, { n: 14, seed: 68, flat: 0.3 }), B);
    lib.define('b.uparmR', gen.prism(0.7, 0.22, 0.26, { seed: 69, bulge: 0.12 }), B);
    lib.define('b.forearmR', gen.prism(0.85, 0.27, 0.42, { seed: 70, bulge: 0.15, jitter: 0.15, sides: 7 }), B);
    lib.define('b.fistR', gen.boulder(0.44, 0.4, 0.44, { n: 16, jitter: 0.22, seed: 71 }), B);
    lib.define('b.uparmL', gen.prism(0.58, 0.17, 0.19, { seed: 72 }), B);
    lib.define('b.forearmL', gen.prism(0.58, 0.19, 0.27, { seed: 73, bulge: 0.12 }), B);
    lib.define('b.fistL', gen.boulder(0.3, 0.27, 0.3, { n: 14, seed: 74 }), B);
    lib.define('b.thigh', gen.prism(0.55, 0.3, 0.24, { seed: 75, bulge: 0.1 }), B);
    lib.define('b.shin', gen.prism(0.55, 0.22, 0.32, { seed: 76 }), B);
    lib.define('b.foot', gen.slab(0.5, 0.24, 0.7, { bevel: 0.35, taper: 0.75, seed: 77 }), B);
    lib.define('b.rock', gen.boulder(0.55, 0.5, 0.55, { n: 18, jitter: 0.2, seed: 78 }), { ...B, detail: 2, rough: 0.07 });
    lib.define('b.spike', gen.shard(0.6, 0.14, { seed: 79 }), { round: 0.2, rough: 0.03, soft: 0.25 });
  }

  build() {
    const rig = this.rig, R = rig.root, gc = rig.glowColor.getHex();
    const T = (k = 1) => new THREE.Color(0x857d70).multiplyScalar(k * (0.9 + Math.random() * 0.2));
    const pelvis = this.pelvis = rig.bone('pelvis', R, 0, 1.18, 0);
    const spine = this.spine = rig.bone('spine', pelvis, 0, 0.25, 0);
    const chest = this.chest = rig.bone('chest', spine, 0, 0.55, 0);
    const head = this.head = rig.bone('head', chest, 0, 0.38, -0.5);
    this.carry = rig.bone('carry', R, 0, 3.4, -0.2);
    rig.add(pelvis, 'b.pelvis', 0, 0, 0, 0, 0, 0, { tint: T(0.9) });
    rig.add(spine, 'b.gut', 0, 0.12, -0.06, 0, 0.5, 0, { tint: T(0.96) });
    rig.add(chest, 'b.torso', 0, 0.1, 0, -0.1, 0, 0, { tint: T(1), moss: 0.67, glow: 0.8 });
    rig.add(chest, 'b.hump', 0.1, 0.62, 0.3, 0.3, 0.2, 0, { tint: T(0.94), moss: 1, lag: 0.05, loose: true });
    rig.add(chest, 'b.spike', -0.35, 0.75, 0.4, 0.5, 0, 0.3, { tint: T(0.8), loose: true });
    rig.add(chest, 'b.spike', 0.2, 0.9, 0.42, 0.35, 1, -0.15, { tint: T(0.8), loose: true, s: 1.2 });
    rig.add(chest, 'b.spike', 0.55, 0.7, 0.45, 0.6, 2, -0.4, { tint: T(0.8), loose: true, s: 0.8 });
    rig.glow(chest, 'fx.gem', 0, -0.05, -0.6, gc, { s: 1.8, level: 1.5, rx: -1.57 });
    rig.add(head, 'b.head', 0, 0.1, 0, 0, 0, 0, { tint: T(1.02), moss: 0.34 });
    rig.add(head, 'b.jaw', 0, -0.1, -0.08, 0.1, 0, 0, { tint: T(0.86) });
    rig.add(head, 'g.brow', 0, 0.2, -0.18, 0.2, 0, 0, { tint: T(0.85), s: 1.25 });
    rig.glow(head, 'fx.eye', -0.1, 0.11, -0.225, gc, { level: 2.2, s: 1.2 });
    rig.glow(head, 'fx.eye', 0.1, 0.11, -0.225, gc, { level: 2.2, s: 1.2 });
    // big right arm (the throwing arm) and smaller left arm
    const shR = rig.bone('shR', chest, 0.98, 0.3, 0), elR = rig.bone('elR', shR, 0, -0.72, 0), haR = rig.bone('haR', elR, 0, -0.88, 0);
    const shL = rig.bone('shL', chest, -0.88, 0.22, 0), elL = rig.bone('elL', shL, 0, -0.6, 0), haL = rig.bone('haL', elL, 0, -0.6, 0);
    rig.add(shR, 'b.shoulderR', 0.02, 0.12, 0, 0, 0.4, -0.15, { tint: T(1.03), moss: 1, lag: 0.05, loose: true });
    rig.add(shR, 'b.spike', 0.2, 0.42, 0, 0, 0, -0.5, { tint: 0x6a7a80, mat: 7, glow: 2, loose: true, s: 0.7 });
    rig.add(shR, 'b.uparmR', 0, -0.05, 0, 0, 0.5, 0, { tint: T(0.94) });
    rig.add(elR, 'b.forearmR', 0, 0, 0, 0, 1.2, 0, { tint: T(1), moss: 0.34, glow: 0.8 });
    rig.add(haR, 'b.fistR', 0, -0.18, 0, 0, 0.7, 0, { tint: T(0.95), lag: 0.06 });
    rig.add(shL, 'b.shoulderL', -0.02, 0.08, 0, 0, 2.2, 0.15, { tint: T(1.02), moss: 0.67, lag: 0.05, loose: true });
    rig.add(shL, 'b.uparmL', 0, -0.04, 0, 0, 1.5, 0, { tint: T(0.94) });
    rig.add(elL, 'b.forearmL', 0, 0, 0, 0, 2.1, 0, { tint: T(0.98) });
    rig.add(haL, 'b.fistL', 0, -0.12, 0, 0, 1.7, 0, { tint: T(0.95), lag: 0.05 });
    this.shR = shR; this.elR = elR; this.haR = haR; this.shL = shL; this.elL = elL; this.haL = haL;
    this.rock = rig.add(this.carry, 'b.rock', 0, 0, 0, 0, 0, 0, { tint: 0x7c6a56, moss: 0.34, glow: 0.2, lag: 0.04 });
    rig.setVisible(this.rock, false);
    rig.part(haR, 0.46, 0, -0.18, 0, 'fistR'); rig.part(haL, 0.32, 0, -0.12, 0, 'fistL'); rig.part(head, 0.36, 0, 0.08, 0, 'head');
    const legs = [];
    for (const s of [-1, 1]) {
      const hip = rig.bone('hip', pelvis, 0.42 * s, -0.12, 0), up = rig.bone('thigh', R), lo = rig.bone('shin', R), ft = rig.bone('foot', R);
      rig.add(up, 'b.thigh', 0, 0, 0, 0, 0.3 * s, 0, { tint: T(0.94) });
      rig.add(lo, 'b.shin', 0, 0, 0, 0, 0.9 * s, 0, { tint: T(0.97) });
      rig.add(ft, 'b.foot', 0, 0, -0.1, 0, 0, 0, { tint: T(0.9), moss: 0.34 });
      legs.push({ hip, upper: up, lower: lo, foot: ft, a: 0.55, b: 0.55, hx: 0.46 * s, hz: 0.03, group: s > 0 ? 1 : 0 });
    }
    this.gait = new Gait(this, rig, legs, {
      stepLen: 1.1, stepTime: 0.5, lift: 0.25, footY: 0.12,
      onStep: (l) => { const g = this.game; g.audio?.play?.('golem_step', l.plant, { volume: 0.9, pitch: 0.6 }); g.particles?.burst?.('dustPuff', l.plant, 0.35); g.grass?.push?.(l.plant, 1.6, 0.5); },
    });
    this.cool = 1 + Math.random(); this.ripped = false; this.threw = false; this.didHit = false; this.tel = null;
    this.headYaw = 0; this.swing = 0; this.throws = 0;
  }

  think(dt) {
    if (this.state !== 'idle') return;
    const tg = this.findTarget();
    if (!tg) { this.stop(); return; }
    const dx = tg.position.x - this.position.x, dz = tg.position.z - this.position.z, d = this.targetDist;
    const facing = Math.abs(wrapPI(Math.atan2(-dx, -dz) - this.yaw)) < 0.45;
    if (d < 3.4 * this.scale + (tg.radius || 0.4)) {
      this.stop(); this.faceTarget(tg);
      if (this.cool <= 0 && facing) { this.setState('slam'); this.didHit = false; this.tel = null; }
      return;
    }
    const see = d < 36 && this.canSee(tg);
    if (see && d > 7 && this.cool <= 0 && !this.noThrow) {
      this.stop(); this.faceTarget(tg);
      if (facing) { this.setState('rip'); this.ripped = false; this.threw = false; this.game.audio?.play?.('whoosh', this.center, { volume: 0.7, pitch: 0.4 }); }
      return;
    }
    if (this.noThrow || d > 14 || !see || d <= 7) this.steer(dx, dz, this.def.speed); else { this.stop(); this.faceTarget(tg); }
  }

  act(dt) {
    const g = this.game, T = this.stateT, S = this.scale;
    if (this.cool > 0) this.cool -= dt;
    if (this.state === 'idle') return;
    this.stop();
    this.forward(_f);
    if (this.state === 'rip') {
      if (this.target) this.faceTarget(this.target);
      if (!this.ripped && T > 0.6) {
        this.ripped = true;
        _v.copy(this.position).addScaledVector(_f, 1.7 * S);
        g.worldFX?.crater?.(_v, 0.9 * S, 0.35 * S, {});
        g.audio?.play?.('earth_rumble', _v, { volume: 0.7 });
        this.rig.setVisible(this.rock, true); this.rock.gscale = 0.25;
      }
      if (this.ripped) this.rock.gscale = Math.min(1, this.rock.gscale + dt * 4);
      if (T > RIP) {
        this.setState('lift');
        const tg = this.target;
        if (tg) { _a.copy(tg.position); this.tel = g.vfx?.telegraph?.(_a, 2.6, LIFT + THROW * 0.5 + clamp(this.targetDist / 14, 0.5, 2), 0xff5a20) || null; }
      }
    } else if (this.state === 'lift') {
      if (this.target) this.faceTarget(this.target);
      if (T > LIFT) this.setState('throw');
    } else if (this.state === 'throw') {
      if (!this.threw && T > THROW * 0.5) { this.threw = true; this._throw(); }
      if (T > THROW) this.setState('recover');
    } else if (this.state === 'recover') {
      if (T > RECOVER) { this.setState('idle'); this.cool = 2.6 + Math.random() * 1.2; }
    } else if (this.state === 'slam') {
      _v.copy(this.position).addScaledVector(_f, 2.3 * S);
      if (!this.tel) this.tel = g.vfx?.telegraph?.(_v, 3.2 * S, SLAM_WIND, 0xff4020) || true;
      if (!this.didHit && T > SLAM_WIND) {
        this.didHit = true;
        g.worldFX?.explode?.(_v, { radius: 3.2 * S, damage: 20 * this.dmgScale, force: 8, owner: this, vfx: 'earth', crater: 0.3 * S });
        g.audio?.play?.('boss_stomp', _v, { volume: 0.7, pitch: 1.3 });
      }
      if (T > SLAM_WIND + SLAM_REC) { this.setState('idle'); this.cool = 1.8 + Math.random(); this.tel = null; }
    }
  }

  _throw() {
    const g = this.game, tg = this.target, speed = 18;
    const origin = this.rock.sp;
    this.forward(_f);
    if (tg && tg.alive) { _a.copy(tg.position); const v = tg.velocity; if (v) { const t = Math.min(2, this.targetDist / 14); _a.x += v.x * t * 0.7; _a.z += v.z * t * 0.7; } _a.y += 0.3; }
    else _a.copy(origin).addScaledVector(_f, 15).setY(this.position.y);
    this.ballisticVel(origin, _a, speed, 1, _vel);
    g.projectiles?.spawn?.('boulder', origin, _vel, this, { power: this.dmgScale });
    g.audio?.play?.('whoosh', origin, { volume: 1, pitch: 0.6 });
    this.rig.setVisible(this.rock, false);
    this.throws++;
  }

  onDeath() { if (this.tel && this.tel.kill) this.tel.kill(); }

  /** Losing the big right (throwing) arm ends the rip / throw attack for good: it only slams from then on. */
  onLimbLost(name, limb, plane, owner) {
    super.onLimbLost(name, limb, plane, owner);
    if (name !== 'armR' || !this.alive) return;
    this.noThrow = true;
    this.rig.setVisible(this.rock, false);
    if (this.state === 'rip' || this.state === 'lift' || this.state === 'throw') {
      if (this.tel && this.tel.kill) this.tel.kill();
      this.tel = null; this.setState('recover');
    }
  }

  animate(dt) {
    const g = this.gait, t = this.age, tg = this.target, T = this.stateT, st = this.state;
    const sp = Math.hypot(this.velocity.x, this.velocity.z), run = clamp(sp / this.def.speed, 0, 1);
    const breath = Math.sin(t * 1.1 + this.thinkT);
    // pose targets: bend = forward pitch of the spine, armR/armL = shoulder pitch (0 hanging .. 2.9 overhead), elbow
    let bend = 0.15 + 0.08 * run, aR = 0.12, aL = 0.1, el = 0.3, crouch = 0, cy = 3.4, cz = -0.2, glow = 1;
    if (st === 'rip') {
      const k = ease(T / 0.55), up = ease((T - 0.6) / (RIP - 0.6));
      bend = 0.15 + 0.85 * k - 0.35 * up; aR = 0.12 + 0.4 * k; aL = 0.1 + 0.5 * k; crouch = 0.3 * k - 0.1 * up; el = 0.3 - 0.2 * k;
      cy = 0.05 + 0.5 * up; cz = -1.7; glow = 1 + k;
    } else if (st === 'lift') {
      const k = ease(T / LIFT);
      bend = 0.65 - 0.85 * k; aR = 0.52 + 2.4 * k; aL = 0.6 + 2.3 * k; crouch = 0.2 * (1 - k); el = 0.1 + 0.4 * k;
      cy = 0.55 + 2.85 * k; cz = -1.7 + 1.5 * k; glow = 2;
    } else if (st === 'throw') {
      const k = ease(T / THROW);
      bend = -0.2 + 0.75 * k; aR = 2.92 - 1.5 * k; aL = 2.9 - 1.6 * k; el = 0.5 - 0.4 * k; cy = 3.4 - 0.6 * k; cz = -0.2 - 1.4 * k; glow = 2 - k;
    } else if (st === 'recover') {
      const k = ease(T / RECOVER);
      bend = 0.55 - 0.4 * k; aR = 1.42 - 1.3 * k; aL = 1.3 - 1.2 * k; el = 0.1 + 0.2 * k;
    } else if (st === 'slam') {
      const w = ease(T / (SLAM_WIND * 0.8)), h = ease((T - SLAM_WIND * 0.88) / (SLAM_WIND * 0.12)), r = ease((T - SLAM_WIND - 0.25) / (SLAM_REC - 0.25));
      bend = 0.15 - 0.4 * w + 1.0 * h - 0.6 * r; aR = 0.12 + 2.7 * w - 1.9 * h - 0.8 * r; aL = 0.1 + 2.6 * w - 1.9 * h - 0.7 * r; crouch = 0.25 * h * (1 - r); glow = 1 + w;
    }
    this.forward(_f);
    const fl = this.flinch, flF = fl.x * _f.x + fl.z * _f.z;
    this.pelvis.pos.y = 1.18 - 0.1 * g.spread - crouch + 0.012 * breath;
    this.pelvis.pos.x = g.sway * 0.06; this.pelvis.rz = g.sway * 0.05;
    this.spine.rx = -bend - flF * 0.15;
    this.chest.rx = -0.06 + 0.02 * breath;
    let hy = 0;
    if (tg) hy = clamp(wrapPI(Math.atan2(-(tg.position.x - this.position.x), -(tg.position.z - this.position.z)) - this.yaw), -0.8, 0.8);
    this.headYaw = damp(this.headYaw, hy, 5, dt);
    this.head.ry = this.headYaw * 0.8; this.head.rx = 0.1 + bend * 0.7;
    const L = g.legs[0], Rr = g.legs[1];
    this.swing = damp(this.swing, clamp(((L.cur.x - Rr.cur.x) * _f.x + (L.cur.z - Rr.cur.z) * _f.z) / (1.0 * this.scale), -1, 1), 8, dt);
    const idle = st === 'idle' ? 1 : 0;
    this.shR.rx = aR + bend + this.swing * 0.3 * idle; this.shR.rz = 0.16; this.elR.rx = el + 0.1;
    this.shL.rx = aL + bend - this.swing * 0.35 * idle; this.shL.rz = -0.2; this.elL.rx = el + 0.25;
    this.carry.pos.set(0, cy, cz);
    this.rig.setGlowLevel(glow + 0.1 * breath);
  }
}
