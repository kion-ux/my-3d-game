// Wisp 火霊 (ember wisp): a living flame — three layered, vertex-animated flame shells + halo (glow batch) around a
// small charred-stone kernel with white-hot eyes and three orbiting ember shards, trailing embers. Flies 3-6 m up,
// strafes around its target and spits small fireballs (telegraphed flare). Telekinesis-grabbable (thrown = small
// fire burst credited to the thrower). Water / frost kill it fast; fire does nothing.
import * as THREE from 'three';
import { Actor } from './Actor.js';
import { gen } from './chunks.js';
import { MAT, GLOW } from './ChunkRender.js';
import { clamp } from '../core/math.js';

const _v = new THREE.Vector3(), _d = new THREE.Vector3(), _a = new THREE.Vector3();
const TRAIL = { dir: new THREE.Vector3(0, 1, 0), spread: 0.7, speed: [0.2, 0.9], size: [0.05, 0.11], life: [0.5, 1.2] };
const CHARGE = 0.55;

export class Wisp extends Actor {
  static def = {
    ...Actor.def, name: '火霊', hp: 30, radius: 0.36, height: 0.72, mass: 12, speed: 4.5, accel: 3.5, turn: 6, flying: true, grabbable: true,
    dmgMul: { cold: 3.5, fire: 0 }, glow: 0xff7a22, rise: 0.5, hitBurst: 'fireHit', hitSound: 'fizzle', deathSound: 'fizzle', aim: 0.5, thinkHz: 6,
  };

  static prepare(lib) {
    lib.define('w.kernel', gen.boulder(0.15, 0.13, 0.14, { n: 14, jitter: 0.16, seed: 41 }), { round: 0.7, rough: 0.05, soft: 0.6 });
    lib.define('w.ember', gen.shard(0.14, 0.04, { seed: 42 }), { round: 0.2, rough: 0.03, soft: 0.2 });
  }

  build() {
    const rig = this.rig, gc = rig.glowColor;
    const body = this.bodyB = rig.bone('body', rig.root, 0, 0.36, 0);
    const orbit = this.orbit = rig.bone('orbit', body, 0, 0, 0);
    const mid = new THREE.Color(gc).lerp(new THREE.Color(0xffc040), 0.45), hot = new THREE.Color(gc).lerp(new THREE.Color(0xfff0c0), 0.7);
    // three nested flame shells + a soft halo, kept below the white clip when stacked (the dark kernel and its eyes
    // must read through them, also when the wisp is held close with telekinesis)
    this.flames = [
      rig.glow(body, 'fx.flame', 0, -0.3, 0, gc, { s: 0.95, mode: GLOW.FLAME, level: 0.38 }),
      rig.glow(body, 'fx.flame', 0, -0.24, 0, mid, { s: 0.7, mode: GLOW.FLAME, level: 0.48 }),
      rig.glow(body, 'fx.flame', 0, -0.17, 0, hot, { s: 0.44, mode: GLOW.FLAME, level: 0.48 }),
    ];
    rig.glow(body, 'fx.orb', 0, 0, 0, gc, { s: 0.45, mode: GLOW.HALO, level: 0.22 });
    rig.add(body, 'w.kernel', 0, 0, 0, 0, 0, 0, { tint: 0x241a16, mat: MAT.OBSIDIAN, glow: 2.2, piece: 'slate' });
    rig.glow(body, 'fx.eye', -0.06, 0.03, -0.125, 0xfff2c8, { s: 0.8, level: 2.4, rz: 0.35 });
    rig.glow(body, 'fx.eye', 0.06, 0.03, -0.125, 0xfff2c8, { s: 0.8, level: 2.4, rz: -0.35 });
    for (let i = 0; i < 3; i++) {
      const a = i * 2.094;
      rig.add(orbit, 'w.ember', Math.cos(a) * 0.3, -0.05 + 0.06 * i, Math.sin(a) * 0.3, 0.4, a, 0.3, { tint: 0x2a1c16, mat: MAT.OBSIDIAN, glow: 2.5, piece: 'slate', lag: 0.05 });
    }
    this.cool = 1 + Math.random() * 1.5; this.strafeT = 0; this.strafeDir = Math.random() < 0.5 ? 1 : -1;
    this.prefDist = 10; this.prefAlt = 4; this.shots = 0;
    this.hum = this.game.audio?.play?.('wisp_hum', this.position, { loop: true, volume: 0.3 }) || null;
  }

  think(dt) {
    const g = this.game, p = this.position, tg = this.findTarget(), ter = g.terrain;
    const ground = ter ? Math.max(ter.heightAt(p.x, p.z), ter.waterLevel) : 0;
    if (this.hum && !this.hum.playing && (g.time?.now ?? 0) - (this._humT || 0) > 1) {     // stolen / refused loop: retry once a second
      this._humT = g.time?.now ?? 0; this.hum = g.audio?.play?.('wisp_hum', this.center, { loop: true, volume: 0.3 }) || this.hum;
    }
    this.hum?.setPosition?.(this.center);
    if (!tg) { this.wishX = this.wishZ = 0; this.wishY = clamp((ground + 3 - p.y) * 1.5, -3, 3); return; }
    this.strafeT -= dt;
    if (this.strafeT <= 0) { this.strafeT = 2.5 + Math.random() * 3; this.strafeDir = -this.strafeDir; this.prefDist = 8 + Math.random() * 5; this.prefAlt = 3 + Math.random() * 3; }
    const dx = tg.position.x - p.x, dz = tg.position.z - p.z, d = Math.max(0.1, this.targetDist), nx = dx / d, nz = dz / d;
    const radial = clamp((d - this.prefDist) * 0.6, -1, 1);
    const sp = this.def.speed * (this.state === 'charge' ? 0.3 : 1);
    this.wishX = (nx * radial - nz * this.strafeDir * 0.8) * sp; this.wishZ = (nz * radial + nx * this.strafeDir * 0.8) * sp;
    const alt = Math.max(ground + this.prefAlt + Math.sin(this.age * 0.9) * 0.5, tg.position.y + 2.2);
    this.wishY = clamp((alt - p.y) * 1.5, -3, 3);
    this.faceTarget(tg);
    if (this.state !== 'charge' && this.cool <= 0 && d < 28 && this.canSee(tg, this.center)) {
      this.setState('charge');
      g.audio?.play?.('fusion_charge', this.center, { volume: 0.35, pitch: 1.8 });
    }
  }

  act(dt) {
    const g = this.game, st = this.status;
    if (this.cool > 0) this.cool -= dt;
    if (this.state === 'charge' && this.stateT >= CHARGE) { this._fire(); this.setState('idle'); this.cool = 2.4 + Math.random() * 1.2; }
    if (st.wet > 0.3) {                                   // doused: hisses away
      this._dot = true; this.damage(5 * dt, 'cold', this.lastAttacker, null, null, true); this._dot = false;
      if (this.alive && Math.random() < dt * 12) g.particles?.emit?.('smoke', this.center, 1, TRAIL);
    }
  }

  _fire() {
    const g = this.game, tg = this.target;
    if (!tg || !tg.alive) return;
    const speed = 16;
    this.leadPoint(tg, this.center, speed, _a);
    _d.subVectors(_a, this.center).normalize();
    _v.copy(this.center).addScaledVector(_d, 0.45);
    this.extVel.addScaledVector(_d, -1.5);
    g.projectiles?.spawn?.('enemyFireball', _v, _d.multiplyScalar(speed), this, { power: this.dmgScale });
    g.audio?.play?.('fireball_cast', _v, { volume: 0.6, pitch: 1.3 });
    this.shots++;
  }

  onThrownImpact(speed) {
    if (speed < 3.5) return;
    const by = this.thrower;
    this.game.worldFX?.explode?.(this.center, { radius: 1.8, damage: 12, force: 4, fire: 0.5, owner: by, vfx: 'fire' });
    this.die(by, 'impact');
  }

  onDeath() {
    const g = this.game;
    this.hum?.stop?.(0.2); this.hum = null;
    g.particles?.burst?.('fireHit', this.center, 0.9);
    g.particles?.burst?.('emberShower', this.center, 0.7);
  }

  dispose() { this.hum?.stop?.(0.1); this.hum = null; super.dispose(); }

  animate(dt) {
    const t = this.age, frozen = this.status.frozen > 0;
    const charge = this.state === 'charge' ? clamp(this.stateT / CHARGE, 0, 1) : 0;
    const b = this.bodyB;
    b.pos.y = 0.36 + Math.sin(t * 2.3 + this.thinkT * 20) * 0.05;
    b.rx = clamp(-(this.velocity.x * -Math.sin(this.yaw) + this.velocity.z * -Math.cos(this.yaw)) * 0.05, -0.4, 0.4);
    this.orbit.ry = t * (2.2 + 4 * charge);
    const k = frozen ? 0.35 : 1 + 0.3 * charge + 0.04 * Math.sin(t * 11);
    for (let i = 0; i < this.flames.length; i++) this.flames[i].gscale = k;
    this.rig.setGlowLevel(frozen ? 0.25 : 1 + 1.3 * charge);
    if (!frozen && Math.random() < dt * 9) this.game.particles?.emit?.('ember', this.center, 1, TRAIL);
  }
}
