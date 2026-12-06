// Shield knight 盾騎士: a stone soldier in worn iron plate (cuirass, pauldrons, crested helm with a glowing visor
// slit, tassets, greaves) with a spiked mace and a huge hewn slab shield carried in front.
// The shield is its own prop combatant (ShieldProp): a kinematic slab collider in front of the knight, so frontal
// projectiles / bolts / blades physically hit the shield, which has its own hp. It can be broken, cut in two (rift),
// or ripped away with telekinesis — in every case it becomes real physical debris. Flank the knight (it turns
// slowly) or take the shield; without it the knight charges in a rage.
import * as THREE from 'three';
import { RAPIER } from '../physics/Physics.js';
import { COLLIDE } from '../core/config.js';
import { Actor } from './Actor.js';
import { Golem } from './Golem.js';
import { gen } from './chunks.js';
import { MAT, GLOW } from './ChunkRender.js';
import { wrapPI } from '../core/math.js';

const H = Math.PI / 2;
const _q = new THREE.Quaternion(), _Y = new THREE.Vector3(0, 1, 0), _v = new THREE.Vector3(), _zero = new THREE.Vector3();
const _kt = { x: 0, y: 0, z: 0 };

export class Knight extends Golem {
  static def = { ...Golem.def, name: '盾騎士', hp: 90, radius: 0.45, height: 2.0, mass: 380, speed: 1.9, turn: 1.7, glow: 0x9fd8ff, punch: 16, dmgMul: null, grabbable: false };
  static stone = 0x70757f;
  static moss = 0;

  static prepare(lib) {
    const M = { round: 0.5, rough: 0.025, soft: 0.7 };
    lib.define('k.cuirass', gen.plate(0.8, 0.62, 0.1, { bow: 0.22, taper: 1.15, seed: 111 }), M);
    lib.define('k.pauldron', gen.plate(0.44, 0.36, 0.07, { bow: 0.3, seed: 112 }), M);
    lib.define('k.helm', gen.slab(0.37, 0.4, 0.42, { bevel: 0.42, taper: 0.72, jitter: 0.05, seed: 113 }), { ...M, detail: 2 });
    lib.define('k.crest', gen.shard(0.36, 0.05, { sides: 4, lean: -0.3, seed: 115 }), M);
    lib.define('k.tasset', gen.plate(0.3, 0.34, 0.05, { bow: 0.2, taper: 0.8, seed: 116 }), M);
    lib.define('k.greave', gen.plate(0.24, 0.34, 0.05, { bow: 0.3, seed: 117 }), M);
    lib.define('k.maceHead', gen.boulder(0.2, 0.2, 0.2, { n: 16, jitter: 0.25, seed: 118 }), { round: 0.3, rough: 0.05, soft: 0.3 });
    lib.define('k.haft', gen.prism(0.6, 0.04, 0.045, { sides: 6, rings: 2, seed: 119 }), M);
    lib.define('k.shield', gen.slab(0.95, 1.5, 0.16, { bevel: 0.3, jitter: 0.04, taper: 0.85, seed: 120 }), { detail: 2, round: 0.35, rough: 0.03, soft: 0.4 });
    lib.define('k.boss', gen.boulder(0.2, 0.2, 0.09, { n: 14, jitter: 0.06, seed: 121 }), M);
    lib.define('k.band', gen.prism(0.9, 0.05, 0.05, { sides: 5, rings: 2, seed: 122, up: true }), M);
  }

  build() {
    super.build();
    const rig = this.rig, gc = rig.glowColor.getHex();
    const iron = (k = 1, o = {}) => ({ tint: new THREE.Color(0x66707c).multiplyScalar(k * (0.92 + Math.random() * 0.16)), mat: MAT.METAL, piece: 'iron', glow: 0.2, ...o });
    rig.add(this.chest, 'k.cuirass', 0, 0.12, -0.3, 0, 0, 0, iron(1, { loose: true }));
    rig.add(this.chest, 'k.cuirass', 0, 0.2, 0.3, 0, Math.PI, 0, iron(0.9, { s: 0.9 }));
    rig.add(this.head, 'k.helm', 0, 0.12, 0, 0, 0, 0, iron(1.05));
    rig.add(this.head, 'k.crest', 0, 0.3, 0.02, 0.2, 0, 0, { tint: 0x8a2a22, mat: MAT.CARVED, loose: true, lag: 0.03 });
    rig.glow(this.head, 'fx.eye', 0, 0.12, -0.215, gc, { s: 2.6, level: 2.2 });
    for (const a of this.arms) rig.add(a.sh, 'k.pauldron', 0.06 * a.s, 0.16, 0, H * 0.75, -H * a.s, 0, iron(1, { loose: true, lag: 0.03 }));
    for (const s of [-1, 1]) rig.add(this.pelvis, 'k.tasset', 0.2 * s, -0.12, -0.16, 0.12, -0.5 * s, 0, iron(0.92, { loose: true, lag: 0.03 }));
    for (const l of this.gait.legs) rig.add(l.lower, 'k.greave', 0, -0.2, -0.1, 0, 0, 0, iron(0.95));
    // mace in the right fist
    const ha = this.arms[1].ha;
    rig.add(ha, 'k.haft', 0, -0.1, 0, 1.3, 0, 0, { tint: 0x4a3626, mat: MAT.WOOD, piece: 'wood' });
    rig.add(ha, 'k.maceHead', 0, -0.26, -0.58, 0, 0, 0, iron(0.85, { lag: 0.05 }));
    for (let i = 0; i < 4; i++) rig.add(ha, 'g.spike', 0, -0.26, -0.58, i * H + 0.8, i * 1.3, 0, iron(1.1, { s: 0.45 }));
    this.shieldBone = rig.bone('shieldHold', this.pelvis, -0.16, 0.22, -0.66);
    this.shield = null; this.rage = false; this.punchSide = -1;
  }

  init() {
    super.init();
    // the shield wears its bearer's elite look (a burning knight's slab is charred with magma cracks, ...) but keeps
    // elite: null, so its damage rules do not change
    this.shield = this.sys.spawn('knight.shield', this.position, { team: this.team, host: this, level: this.level, scale: this.scale, eliteLook: this.elite });
  }

  _startAttack() { this.punchSide = -1; super._startAttack(); }         // always the mace arm (flipped to +1 inside)

  think(dt) {
    super.think(dt);
    if (this.rage) { this.wishX *= 1.7; this.wishZ *= 1.7; }
  }

  onShieldLost() {
    if (this.rage) return;
    this.shield = null; this.rage = true;
    this.rig.setGlowColor(0xff6a50);
    for (const c of this.rig.chunks) if (c.layer === 1) c.tint.set(0xff6a50);
    this.game.audio?.play?.('boss_roar', this.center, { volume: 0.5, pitch: 1.6 });
  }

  /** Blasts and elemental bursts from the front are mostly soaked by the shield. */
  absorb(amount, type, source, point, dir) {
    const sh = this.shield;
    if (!sh || !sh.alive || type === 'impact' || type === 'cut' || type === 'fall') return amount;
    const from = point || (source && (source.center || source.position));
    if (!from) return amount;
    if (Math.abs(wrapPI(Math.atan2(-(from.x - this.position.x), -(from.z - this.position.z)) - this.yaw)) > 1.0) return amount;
    sh.damage(amount * 0.5, type, source, sh.center, dir, true);
    return amount * 0.3;
  }

  animate(dt) {
    super.animate(dt);
    if (this.shield && this.shield.alive) {                 // left arm braces the shield
      const a = this.arms[0];
      a.sh.rx = 0.95 - this.spine.rx; a.sh.rz = 0.1; a.el.rx = 0.9;
    }
  }
}

/** The knight's slab shield: a prop combatant following its host (see the header). */
export class ShieldProp extends Actor {
  static def = {
    ...Actor.def, name: '石盾', hp: 80, radius: 0.5, height: 1.5, mass: 150, fixed: true, noTarget: true, isProp: true, grabbable: true,
    rise: 0, dmgMul: { cut: 2.5 }, glow: 0x9fd8ff, aim: 0.5, thinkHz: 1,
  };

  constructor(sys, type, pos, opts = {}) { super(sys, type, pos, { ...opts, elite: null, instant: true }); this.host = opts.host || null; this._rip = null; }

  _createBody() {
    const ph = this.game.physics, S = this.scale;
    this.body = ph.createBody(RAPIER.RigidBodyDesc.kinematicPositionBased().setTranslation(this.position.x, this.position.y + 0.75 * S, this.position.z));
    this.collider = ph.createCollider(RAPIER.ColliderDesc.cuboid(0.47 * S, 0.75 * S, 0.09 * S).setCollisionGroups(COLLIDE.actor), this.body, this.owner);
  }

  build() {
    const rig = this.rig, R = rig.root, gc = rig.glowColor.getHex();
    const iron = { tint: 0x5c6672, mat: MAT.METAL, piece: 'iron', glow: 0.2 };
    this.slab = rig.add(R, 'k.shield', 0, 0.75, 0, 0, 0, 0, { tint: 0x8c8a84, moss: 0.34, glow: 1.2 });
    rig.add(R, 'k.band', -0.45, 1.12, -0.07, 0, 0, -H, iron);
    rig.add(R, 'k.band', -0.42, 0.4, -0.07, 0, 0, -H, { ...iron, s: 0.93 });
    rig.add(R, 'k.boss', 0, 0.78, -0.1, 0, 0, 0, iron);
    rig.glow(R, 'fx.gem', 0, 0.78, -0.02, gc, { s: 0.8, level: 1.6, rx: -H });
  }

  _moveFixed(dt) {
    const h = this.host;
    if (!h || !h.alive || !h.shieldBone) { this.die(null, 'drop'); return; }
    this.position.copy(h.shieldBone.wp).addScaledVector(h.velocity, dt); this.position.y -= 0.75 * this.scale;   // (updated before its host: lead by one frame)
    this.yaw = h.yaw; this.velocity.copy(h.velocity);
    _kt.x = this.position.x; _kt.y = this.position.y + 0.75 * this.scale; _kt.z = this.position.z;
    this.body.setNextKinematicTranslation(_kt);
    this.body.setNextKinematicRotation(_q.setFromAxisAngle(_Y, this.yaw));
    this.center.set(_kt.x, _kt.y, _kt.z);
  }

  update(dt) {
    if (this._rip) { this._ripAway(); return; }
    super.update(dt);
  }

  tkGrab(hold) {
    if (hold === null) return this.alive;
    this._rip = hold;
    return true;
  }
  tkMove() {}
  tkRelease() {}

  /** Telekinesis took the shield: it becomes a physical slab and the grabbing hand keeps holding that piece. */
  _ripAway() {
    const g = this.game, hold = this._rip, hand = hold.hands && hold.hands[0], owner = hold.owner;
    this._rip = null;
    this.alive = false; this.hp = 0; this.deathType = 'ripped'; this.deadT = 0;
    this._shattered = true;
    const pieces = this.rig.shatter({ center: this.center, burst: 0, vel: _v.copy(_zero), owner, spin: 0.5 });
    this._removeBody();
    this.host?.onShieldLost?.();
    let slab = null;
    for (const p of pieces) if (!slab || p.mass > slab.mass) slab = p;
    try {
      const tk = g.telekinesis;
      if (tk && hand) { tk.release?.(hand); if (slab) tk.grab?.(hand, slab, owner); }
    } catch (e) { g.reportError('knight.shield rip', e); }
    g.audio?.play?.('stone_break', this.center, { volume: 0.7 });
  }

  onDeath() { this.host?.onShieldLost?.(); }

  _shatter(plane, owner) {                                   // the slab topples forward, away from its bearer
    this.lastHitDir.set(-Math.sin(this.yaw), 0, -Math.cos(this.yaw));
    return super._shatter(plane, owner, 0.6);
  }

  animate() {}
}
