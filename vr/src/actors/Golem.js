// Golem 石兵 (stone soldier, 1.9 m): hunched broad torso, heavy forearms, small head with glowing eye slits under a
// heavy brow, moss on the shoulders and hump, magma-lit cracks. Walks to the nearest hostile and punches (telegraphed
// wind-up: twist back, eyes flare). Also smashes whatever blocks its way. Guardian 石守 = summoned ally variant.
import * as THREE from 'three';
import { Actor } from './Actor.js';
import { gen } from './chunks.js';
import { Gait } from './ChunkRig.js';
import { GLOW } from './ChunkRender.js';
import { clamp, damp, wrapPI } from '../core/math.js';

const _v = new THREE.Vector3(), _f = new THREE.Vector3();
const ease = (t) => { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); };
const WIND = 0.5, HIT = 0.13, RECOVER = 0.55;

export class Golem extends Actor {
  static def = { ...Actor.def, name: '石兵', hp: 60, radius: 0.42, height: 1.9, mass: 320, speed: 2.3, turn: 3.6, dmgMul: { cut: 1.5 }, grabbable: 'frozen', glow: 0xff7a2a, punch: 12 };
  static stone = 0x8f897c;
  static moss = 1;

  static prepare(lib) {
    const B = { round: 0.6, rough: 0.05, soft: 0.5 };
    lib.define('g.pelvis', gen.boulder(0.30, 0.19, 0.22, { n: 14, jitter: 0.18, seed: 11 }), B);
    lib.define('g.belly', gen.boulder(0.33, 0.25, 0.27, { n: 16, seed: 12 }), B);
    lib.define('g.chest', gen.boulder(0.54, 0.37, 0.37, { n: 20, jitter: 0.16, seed: 13 }), { ...B, detail: 2, rough: 0.055 });
    lib.define('g.hump', gen.boulder(0.37, 0.22, 0.29, { n: 14, seed: 14, flat: 0.3 }), B);
    lib.define('g.shoulder', gen.boulder(0.25, 0.2, 0.25, { n: 14, seed: 15, flat: 0.35 }), B);
    lib.define('g.uparm', gen.prism(0.36, 0.11, 0.13, { seed: 16, bulge: 0.12 }), B);
    lib.define('g.forearm', gen.prism(0.44, 0.14, 0.21, { seed: 17, bulge: 0.15, jitter: 0.14 }), B);
    lib.define('g.fist', gen.boulder(0.2, 0.18, 0.21, { n: 14, jitter: 0.2, seed: 18 }), B);
    lib.define('g.head', gen.slab(0.34, 0.3, 0.36, { bevel: 0.38, jitter: 0.1, taper: 0.82, seed: 19 }), { ...B, detail: 2, round: 0.7 });
    lib.define('g.brow', gen.slab(0.37, 0.09, 0.17, { bevel: 0.3, seed: 20 }), B);
    lib.define('g.jaw', gen.slab(0.26, 0.11, 0.2, { bevel: 0.35, taper: 1.15, seed: 21 }), B);
    lib.define('g.thigh', gen.prism(0.38, 0.15, 0.12, { seed: 22, bulge: 0.1 }), B);
    lib.define('g.shin', gen.prism(0.38, 0.115, 0.17, { seed: 23, bulge: 0.08 }), B);
    lib.define('g.foot', gen.slab(0.24, 0.13, 0.38, { bevel: 0.35, taper: 0.75, seed: 24 }), B);
    lib.define('g.spike', gen.shard(0.3, 0.07, { seed: 25 }), { round: 0.2, rough: 0.03, soft: 0.25 });
  }

  build() {
    const rig = this.rig, R = rig.root, C = this.constructor, stone = this.opts.stone ?? C.stone, moss = C.moss;
    const T = (k = 1) => new THREE.Color(stone).multiplyScalar(k * (0.9 + Math.random() * 0.2));
    const gc = rig.glowColor.getHex();
    const pelvis = this.pelvis = rig.bone('pelvis', R, 0, 0.82, 0);
    const spine = this.spine = rig.bone('spine', pelvis, 0, 0.14, 0);
    const chest = this.chest = rig.bone('chest', spine, 0, 0.3, -0.02);
    const head = this.head = rig.bone('head', chest, 0, 0.3, -0.22);
    this.arms = [];
    rig.add(pelvis, 'g.pelvis', 0, 0, 0, 0, 0, 0, { tint: T(0.92) });
    rig.add(spine, 'g.belly', 0, 0.1, -0.02, 0, 0.4, 0, { tint: T(0.97) });
    rig.add(chest, 'g.chest', 0, 0.12, -0.03, -0.12, 0, 0, { tint: T(1), moss: moss * 0.67, glow: 0.9 });
    rig.add(chest, 'g.hump', 0, 0.34, 0.2, 0.25, 0.3, 0, { tint: T(0.95), moss, lag: 0.03, loose: true });
    rig.add(chest, 'g.spike', -0.22, 0.4, 0.24, 0.5, 0, 0.35, { tint: T(0.85), loose: true });
    rig.add(chest, 'g.spike', 0.18, 0.44, 0.2, 0.4, 1.3, -0.3, { tint: T(0.85), loose: true, s: 0.8 });
    rig.glow(chest, 'fx.gem', 0, 0.02, -0.3, gc, { level: 1.6, rx: -1.57 });
    rig.glow(chest, 'fx.orb', 0, 0.03, -0.38, gc, { s: 0.2, mode: GLOW.HALO, level: 0.7 });
    rig.add(head, 'g.head', 0, 0.1, 0, 0, 0, 0, { tint: T(1.02), moss: moss * 0.34, lag: 0.02 });
    rig.add(head, 'g.brow', 0, 0.17, -0.14, 0.15, 0, 0, { tint: T(0.9) });
    rig.add(head, 'g.jaw', 0, -0.04, -0.05, 0, 0, 0, { tint: T(0.88) });
    rig.glow(head, 'fx.eye', -0.085, 0.1, -0.185, gc, { level: 2.2 });
    rig.glow(head, 'fx.eye', 0.085, 0.1, -0.185, gc, { level: 2.2 });
    const legs = [];
    for (const s of [-1, 1]) {
      const sh = rig.bone('shoulder', chest, 0.5 * s, 0.2, -0.02), el = rig.bone('elbow', sh, 0, -0.38, 0), ha = rig.bone('hand', el, 0, -0.44, 0);
      rig.add(sh, 'g.shoulder', -0.03 * s, 0.06, 0, 0, s > 0 ? 2.6 : 0.6, 0.15 * s, { tint: T(1.03), moss, lag: 0.035, loose: true });
      rig.add(sh, 'g.uparm', 0, -0.02, 0, 0, 0.5 * s, 0, { tint: T(0.94) });
      rig.add(el, 'g.forearm', 0, 0, 0, 0, 1.1 * s, 0, { tint: T(1), glow: 0.8 });
      rig.add(ha, 'g.fist', 0, -0.1, 0, 0, 0.7 * s, 0, { tint: T(0.96), lag: 0.04 });
      this.arms.push({ s, sh, el, ha });
      const hip = rig.bone('hip', pelvis, 0.2 * s, -0.06, 0), up = rig.bone('thigh', R), lo = rig.bone('shin', R), ft = rig.bone('foot', R);
      rig.add(up, 'g.thigh', 0, 0, 0, 0, 0.3 * s, 0, { tint: T(0.95) });
      rig.add(lo, 'g.shin', 0, 0, 0, 0, 0.9 * s, 0, { tint: T(0.98) });
      rig.add(ft, 'g.foot', 0, 0, -0.06, 0, 0, 0, { tint: T(0.9) });
      legs.push({ hip, upper: up, lower: lo, foot: ft, a: 0.4, b: 0.4, hx: 0.22 * s, hz: 0.02, group: s > 0 ? 1 : 0 });
    }
    this.gait = new Gait(this, rig, legs, {
      stepLen: 0.75, stepTime: 0.34, lift: 0.16, footY: 0.07,
      onStep: (l) => this.game.audio?.play?.('golem_step', l.plant, { volume: 0.45 * this.scale, pitch: 1.1 / this.scale }),
    });
    this.cool = 0.4 + Math.random() * 0.6; this.punchSide = Math.random() < 0.5 ? 1 : -1; this.didHit = false;
    this.headYaw = 0; this.headPitch = 0; this.swing = 0;
  }

  /** Where to go without a target (guardians follow their summoner). */
  followTarget() { return null; }

  think(dt) {
    if (this.state === 'attack') return;
    const tg = this.findTarget();
    if (!tg) {
      const f = this.followTarget();
      if (f && f.position.distanceTo(this.position) > 4) this.steer(f.position.x - this.position.x, f.position.z - this.position.z, this.def.speed);
      else this.stop();
      return;
    }
    const dx = tg.position.x - this.position.x, dz = tg.position.z - this.position.z;
    const stopAt = 1.35 * this.scale + (tg.radius || 0.4);
    if (this.targetDist > stopAt) {
      this.steer(dx, dz, this.def.speed);
      if (this.stuckT > 0.9 && this.cool <= 0) this._startAttack();          // smash whatever blocks the way
    } else {
      this.stop(); this.faceTarget(tg);
      if (this.cool <= 0 && Math.abs(wrapPI(this.faceYaw - this.yaw)) < 0.5) this._startAttack();
    }
  }

  _startAttack() {
    this.setState('attack'); this.didHit = false; this.punchSide = -this.punchSide; this.stuckT = 0;
    this.stop();
    this.game.audio?.play?.('whoosh', this.center, { volume: 0.5, pitch: 0.5 });
  }

  act(dt) {
    if (this.state === 'attack') {
      this.stop();
      if (this.target && this.stateT < WIND) this.faceTarget(this.target);
      if (!this.didHit && this.stateT >= WIND + HIT * 0.5) { this.didHit = true; this._punchHit(); }
      if (this.stateT >= WIND + HIT + RECOVER) { this.setState('idle'); this.cool = 0.5 + Math.random() * 0.5; }
    } else if (this.cool > 0) this.cool -= dt;
  }

  _punchHit() {
    const g = this.game, arm = this.arms[this.punchSide > 0 ? 1 : 0];
    this.forward(_f);
    _v.copy(arm.ha.wp).addScaledVector(_f, 0.25);
    g.pieces?.applyImpulseSphere?.(_v, 0.7 * this.scale, 9, { dir: _f, coneCos: 0.2, owner: this, damage: 25 });
    this.extVel.addScaledVector(_f, 2.2);
    const tg = this.target;
    if (!tg || !tg.alive) return;
    const dx = tg.position.x - this.position.x, dz = tg.position.z - this.position.z, d = Math.hypot(dx, dz);
    if (d < 1.95 * this.scale + (tg.radius || 0.4) && Math.abs(wrapPI(Math.atan2(-dx, -dz) - this.yaw)) < 0.9 && Math.abs(tg.position.y - this.position.y) < 2.2) {
      this.meleeHit(tg, this.def.punch, 5);
    }
  }

  animate(dt) {
    const g = this.gait, t = this.age, tg = this.target;
    const sp = Math.hypot(this.velocity.x, this.velocity.z), run = clamp(sp / this.def.speed, 0, 1);
    const breath = Math.sin(t * 1.6 + this.thinkT);
    // attack envelope
    let wind = 0, strike = 0;
    if (this.state === 'attack') {
      const T = this.stateT;
      if (T < WIND) wind = ease(T / WIND);
      else if (T < WIND + HIT) { const k = ease((T - WIND) / HIT); wind = 1 - k; strike = k; }
      else strike = 1 - ease((T - WIND - HIT) / RECOVER);
    }
    this.forward(_f);
    const fl = this.flinch, flF = fl.x * _f.x + fl.z * _f.z, flR = fl.x * _f.z - fl.z * _f.x;
    const side = this.punchSide;
    this.pelvis.pos.y = 0.82 - 0.07 * g.spread - 0.06 * wind - 0.03 * strike + 0.008 * breath;
    this.pelvis.pos.x = g.sway * 0.035; this.pelvis.rz = g.sway * 0.045;
    this.spine.rx = -0.2 - 0.1 * run + 0.12 * wind - 0.32 * strike - flF * 0.35;
    this.spine.rz = flR * 0.3;
    this.chest.rx = -0.08 + 0.025 * breath;
    this.chest.ry = side * (-0.55 * wind + 0.6 * strike);
    // head tracking
    let hy = 0, hp = 0;
    if (tg) {
      const dx = tg.position.x - this.position.x, dz = tg.position.z - this.position.z;
      hy = clamp(wrapPI(Math.atan2(-dx, -dz) - this.yaw), -0.9, 0.9) - this.chest.ry;
      hp = clamp(Math.atan2((tg.center ? tg.center.y : tg.position.y + 1) - this.head.wp.y, Math.hypot(dx, dz) + 0.5), -0.4, 0.5);
    } else hy = Math.sin(t * 0.45 + this.thinkT * 9) * 0.5;
    this.headYaw = damp(this.headYaw, hy, 6, dt); this.headPitch = damp(this.headPitch, hp, 6, dt);
    this.head.ry = this.headYaw * 0.85; this.head.rx = 0.26 + this.headPitch;
    // arms: counter-swing with the feet, punch overlay
    const L = g.legs[0], Rr = g.legs[1];
    const dl = (L.cur.x - Rr.cur.x) * _f.x + (L.cur.z - Rr.cur.z) * _f.z;
    this.swing = damp(this.swing, clamp(dl / (0.7 * this.scale), -1, 1), 10, dt);
    for (const a of this.arms) {
      const punching = a.s === side;
      let rx = 0.1 + this.swing * 0.42 * a.s + 0.03 * breath, el = 0.35 + 0.15 * run;
      if (punching) { rx += -0.9 * wind + 1.5 * strike; el += 1.3 * wind - 0.3 * strike; } else { rx += 0.3 * wind - 0.45 * strike; }
      a.sh.rx = rx; a.sh.rz = a.s * (0.2 + 0.1 * wind); a.el.rx = el;
    }
    this.rig.setGlowLevel(1 + 1.5 * wind + 0.12 * breath);
  }
}

export class Guardian extends Golem {
  static def = { ...Golem.def, name: '石守', hp: 90, team: 'player', glow: 0x6fe8c8, punch: 16, rise: 1.1, dmgMul: null, grabbable: false };
  static stone = 0x9aa3a6;
  static moss = 0.34;

  constructor(sys, type, pos, opts = {}) { super(sys, type, pos, { life: 40, ...opts }); }

  build() {
    super.build();
    const rig = this.rig, gc = rig.glowColor.getHex();
    // rune crest + shoulder crystals mark it as an ally at a glance
    rig.glow(this.head, 'fx.gem', 0, 0.26, 0.02, gc, { s: 0.9, level: 1.8 });
    for (const a of this.arms) rig.glow(a.sh, 'fx.gem', 0.02 * a.s, 0.2, 0, gc, { s: 0.7, level: 1.5, rz: -0.4 * a.s });
    rig.glow(this.chest, 'fx.orb', 0, 0.2, 0, gc, { s: 0.75, mode: GLOW.HALO, level: 0.16 });
  }

  followTarget() { const s = this.summoner; return s && s.alive !== false ? s : null; }
}
