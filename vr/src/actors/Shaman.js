// Shaman 祈祷師: a thin robed figure of fluted carved stone that glides just above the ground — tiered robe, narrow
// mantle, long mask-like face with two pale eyes, thin arms in wide sleeves raised in prayer, and a halo of floating
// crystal shards turning above its head. Keeps far from hostiles, channels a heal beam into the most wounded ally,
// blesses allies with a brief barrier and summons a wisp every 12 s. Fragile: the priority target.
import * as THREE from 'three';
import { Actor } from './Actor.js';
import { gen } from './chunks.js';
import { MAT, GLOW } from './ChunkRender.js';
import { clamp, damp, wrapPI } from '../core/math.js';

const _v = new THREE.Vector3(), _f = new THREE.Vector3();
const SUMMON = 0.9;

export class Shaman extends Actor {
  static def = { ...Actor.def, name: '祈祷師', hp: 38, radius: 0.36, height: 1.95, mass: 150, speed: 2.1, turn: 4, glow: 0x8dffb4, thinkHz: 5, rise: 1.0 };

  static prepare(lib) {
    const C = { round: 0.45, rough: 0.035, soft: 0.6 };
    lib.define('m.skirt', gen.prism(0.95, 0.42, 0.2, { up: true, sides: 9, rings: 3, jitter: 0.06, seed: 131, cap: 0.1 }), { ...C, detail: 2 });
    lib.define('m.torso', gen.prism(0.6, 0.2, 0.26, { up: true, sides: 8, rings: 3, jitter: 0.06, bulge: 0.1, seed: 132 }), C);
    lib.define('m.mantle', gen.slab(0.64, 0.15, 0.32, { bevel: 0.4, taper: 0.8, seed: 133 }), C);
    lib.define('m.mask', gen.slab(0.2, 0.34, 0.2, { bevel: 0.4, taper: 1.35, seed: 134 }), { ...C, detail: 2, round: 0.7, rough: 0.02 });
    lib.define('m.hood', gen.boulder(0.2, 0.23, 0.22, { n: 14, seed: 135, flat: 0.2 }), C);
    lib.define('m.arm', gen.prism(0.42, 0.045, 0.035, { sides: 6, rings: 2, seed: 136 }), C);
    lib.define('m.sleeve', gen.prism(0.3, 0.07, 0.14, { sides: 7, rings: 2, seed: 138 }), C);
    lib.define('m.hand', gen.boulder(0.06, 0.08, 0.05, { n: 10, seed: 137 }), C);
  }

  build() {
    const rig = this.rig, R = rig.root, gc = rig.glowColor.getHex();
    const robe = (hex, o = {}) => ({ tint: new THREE.Color(hex).multiplyScalar(0.94 + Math.random() * 0.12), mat: MAT.CARVED, glow: 0.5, ...o });
    const body = this.bodyB = rig.bone('body', R, 0, 0.1, 0);
    const chest = this.chest = rig.bone('chest', body, 0, 0.9, 0);
    const head = this.head = rig.bone('head', chest, 0, 0.72, -0.02);
    const halo = this.halo = rig.bone('halo', head, 0, 0.42, 0.04);
    rig.add(body, 'm.skirt', 0, 0, 0, 0, 0, 0, robe(0x7d7a86));
    rig.add(chest, 'm.torso', 0, -0.02, 0, 0, 0.4, 0, robe(0x8a8794));
    rig.add(chest, 'm.mantle', 0, 0.58, 0, 0, 0, 0, robe(0x5d5a70, { loose: true, lag: 0.02 }));
    rig.add(head, 'm.hood', 0, 0.06, 0.05, 0, 0, 0, robe(0x55526a));
    rig.add(head, 'm.mask', 0, 0.02, -0.1, -0.08, 0, 0, { tint: 0xd9d2c0, mat: MAT.STONE, piece: 'bone', glow: 0.2 });
    // eyes on the mask's face: the pillowed, tapered mask surface sits at z ≈ -0.262 here (measured from the sculpt),
    // so the 1.8 cm deep glow slits are set half proud of it (at -0.2 they were buried 6 cm inside the stone)
    rig.glow(head, 'fx.eye', -0.045, 0.07, -0.268, gc, { s: 0.6, level: 2.2, rz: 0.25 });
    rig.glow(head, 'fx.eye', 0.045, 0.07, -0.268, gc, { s: 0.6, level: 2.2, rz: -0.25 });
    this.arms = [];
    for (const s of [-1, 1]) {
      const sh = rig.bone('sh', chest, 0.3 * s, 0.56, 0), el = rig.bone('el', sh, 0, -0.4, 0);
      rig.add(sh, 'm.arm', 0, 0, 0, 0, s, 0, robe(0x8a8794));
      rig.add(sh, 'm.sleeve', 0, -0.12, 0, 0, s, 0, robe(0x66637a));
      rig.add(el, 'm.arm', 0, 0, 0, 0, 2 * s, 0, { tint: 0xcfc8b6, mat: MAT.STONE, piece: 'bone', s: 0.85 });
      rig.add(el, 'm.hand', 0, -0.38, 0, 0, 0, 0, { tint: 0xd9d2c0, mat: MAT.STONE, piece: 'bone' });
      this.arms.push({ s, sh, el });
    }
    this.shards = [];
    for (let i = 0; i < 5; i++) {
      const a = (i / 5) * 6.283;
      this.shards.push(rig.add(halo, 'fx.gem', Math.cos(a) * 0.27, 0, Math.sin(a) * 0.27, 0.25, -a, 0, { tint: 0x9fe8c4, mat: MAT.CRYSTAL, piece: 'crystal', glow: 3, s: 0.8, lag: 0.03, loose: true }));
    }
    this.haloGlow = rig.glow(halo, 'fx.orb', 0, 0.05, 0, gc, { s: 0.2, mode: GLOW.HALO, level: 0.6 });
    this.ally = null; this.channel = 0; this.chK = 0; this.beamT = 0; this.barrierT = 3 + Math.random() * 3; this.summonT = 6 + Math.random() * 3;
    this.summons = 0; this.healed = 0; this.rune = false;
  }

  think(dt) {
    const g = this.game, tg = this.findTarget();
    // the most wounded ally in range
    let ally = null, worst = 0.97, front = null, fd = 1e9;
    for (const a of this.sys.list) {
      if (a === this || !a.alive || a.isProp || a.team !== this.team) continue;
      if (a.position.distanceTo(this.position) > 22) continue;
      const k = a.hp / a.maxHp;
      if (k < worst) { worst = k; ally = a; }
      if (tg) { const d = a.position.distanceToSquared(tg.position); if (d < fd) { fd = d; front = a; } }
    }
    this.ally = ally;
    if (this.state === 'summon') return;
    if (tg) {
      const dx = tg.position.x - this.position.x, dz = tg.position.z - this.position.z, d = this.targetDist;
      if (d < 16) this.steer(-dx, -dz, this.def.speed);
      else if (d > 27) this.steer(dx, dz, this.def.speed * 0.8);
      else { this.stop(); this.faceTarget(ally || tg); }
      this.barrierT -= dt;
      if (this.barrierT <= 0 && front) {
        this.barrierT = 8; front.barrier = 3.5;
        g.vfx?.ring?.(front.center, null, { color: 0xffe9a8, radius: front.radius * 3, life: 0.6, width: 0.12 });
        g.audio?.play?.('ward_block', front.center, { volume: 0.5, pitch: 0.8 });
      }
      this.summonT -= dt;
      if (this.summonT <= 0) {
        let mine = 0;
        for (const a of this.sys.list) if (a.alive && a.summoner === this) mine++;
        if (mine < 2 && this.sys.list.length < 56) { this.setState('summon'); this.rune = false; this.stop(); } else this.summonT = 3;
      }
    } else this.stop();
  }

  act(dt) {
    const g = this.game;
    if (this.state === 'summon') {
      this.stop();
      this.forward(_f);
      _v.copy(this.position).addScaledVector(_f, 1.6); _v.y += 2.6;
      if (!this.rune) { this.rune = true; g.vfx?.runeCircle?.(_v, _f, 0.9, SUMMON + 0.4, 0xff8a30); g.audio?.play?.('summon', _v, { volume: 0.6, pitch: 1.3 }); }
      if (this.stateT >= SUMMON) {
        _v.y -= 0.36;
        if (this.sys.spawn('wisp', _v, { team: this.team, summoner: this, level: this.level, yaw: this.yaw })) this.summons++;
        this.summonT = 12; this.setState('idle');
      }
      this.channel = 1;
      return;
    }
    const a = this.ally;
    if (a && a.alive && a.hp < a.maxHp) {
      const before = a.hp;
      a.heal(9 * dt); this.healed += a.hp - before;
      this.channel = 1;
      this.beamT -= dt;
      if (this.beamT <= 0) {
        this.beamT = 0.22;
        g.vfx?.beam?.(this.halo.wp, a.center, { color: 0x8dffb4, width: 0.1, life: 0.28, jagged: false });
        if (Math.random() < 0.3) g.particles?.burst?.('healAura', a.center, 0.5, null, { color: 0x8dffb4 });
      }
    } else this.channel = 0;
  }

  animate(dt) {
    const t = this.age;
    this.chK = damp(this.chK, this.channel, 5, dt);
    const k = this.chK, sp = Math.hypot(this.velocity.x, this.velocity.z);
    this.forward(_f);
    const fl = this.flinch, flF = fl.x * _f.x + fl.z * _f.z;
    this.bodyB.pos.y = 0.1 + Math.sin(t * 1.7 + this.thinkT * 9) * 0.035;
    this.bodyB.rx = -clamp(sp * 0.05, 0, 0.2) - flF * 0.3;
    this.chest.rx = 0.04 * Math.sin(t * 1.3) - 0.1 * k;
    this.head.rx = 0.12 * k + 0.03 * Math.sin(t * 0.9);
    let hy = 0;
    const look = this.ally || this.target;
    if (look) hy = clamp(wrapPI(Math.atan2(-(look.position.x - this.position.x), -(look.position.z - this.position.z)) - this.yaw), -1, 1);
    this.head.ry = damp(this.head.ry, hy, 5, dt);
    for (const a of this.arms) {
      a.sh.rx = 0.25 + 2.1 * k + 0.05 * Math.sin(t * 1.5 + a.s); a.sh.rz = a.s * (0.15 + 0.45 * k); a.el.rx = 0.8 - 0.5 * k;
    }
    this.halo.ry = t * (0.9 + 3 * k); this.halo.pos.y = 0.42 + 0.03 * Math.sin(t * 2.1);
    this.haloGlow.glow = 0.6 + 1.6 * k; this.haloGlow.gscale = 1 + 0.8 * k;
    if (k > 0.02) this.rig.dirty = true;
    this.rig.setGlowLevel(1 + 1.2 * k);
  }
}
