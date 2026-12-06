// Colossus 巨像ガルム: an ~11 m ancient stone titan (boss of the PvE battle). ~120 sculpted chunks: a hunched torso with
// a carved breastplate, moss-overgrown boulder shoulders with crystal outcrops, a crowned head with glowing eye slits,
// long heavy arms (gorilla stance) and pillar legs. Four LIMB CORES (glowing crystals at elbows and knees, 300 hp each)
// are its weak points: damage near a core hurts it 1.6x, plain stone only ~0.55x.
//
//   actors.spawn('colossus', pos, { team, level, difficulty })
//   colossus.boss = { name, hp, maxHp, phase, parts: [{ name, hp, maxHp, alive }] }   (boss bar data, live)
//   events: 'boss:start' {actor}  'boss:phase' {actor, phase}  'boss:partDestroyed' {actor, part, name}  'boss:end' {actor}
//   colossus.lost (Set of limb names: armL armR legL legR)   colossus.onLimbLost(name)
//   colossus.cores { armL, armR, legL, legR: { hp, maxHp, alive, ... } }  (limb cores; limbs() returns [] so the
//   generic Actor sever code leaves the stone boss to its own core logic)
//
// Attacks (all telegraphed): STOMP (leg raised over a red ring -> explosion, crater, grass flattened), ARM SWEEP (arm
// cocked to the side, then a low sweep: kinematic arm colliders + an impulse sphere along the fist smash pieces and
// knock players), BOULDER THROW (rips up rock, ring at the landing spot), SUMMON (2 golems), and in PHASE 2 (<= 50 %
// total: crimson sky, faster) the GROUND SLAM SHOCK LINE (both fists -> a trench + shock wave racing to the target).
// A destroyed core makes that limb fall off as physical debris (lost leg -> it kneels / crawls, lost arm -> no sweep or
// throw with that side). A rift cut through a limb whose core is below 50 % severs it outright (crossing chunks are
// sliced along the blade). Death: a long collapse (knees buckle, it topples forward) before it breaks into rubble.
import * as THREE from 'three';
import { Actor } from './Actor.js';
import { gen } from './chunks.js';
import { Gait } from './ChunkRig.js';
import { MAT, GLOW } from './ChunkRender.js';
import { clamp, damp, wrapPI } from '../core/math.js';

const ease = (t) => { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); };
const lerp = (a, b, t) => a + (b - a) * t;
const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _v3 = new THREE.Vector3(), _f = new THREE.Vector3(), _d = new THREE.Vector3();
const _pole = new THREE.Vector3(), _fq = new THREE.Quaternion(), _Y = new THREE.Vector3(0, 1, 0);
const _lin = new THREE.Vector3(), _ang = { x: 0, y: 0, z: 0 };
const PART_NAMES = { armL: '左腕', armR: '右腕', legL: '左脚', legR: '右脚' };
const CORE_HP = 300;
/** Death rubble stagger: seconds before the end of the collapse, chunks per frame (min / max), pebble radius (m). */
const RUBBLE_T = 0.7, RUBBLE_MIN = 3, RUBBLE_MAX = 14, RUBBLE_TINY = 0.18;
const STONE = 0x8a8478, CARVE = 0x9a9284, CORE_COL = 0xff5a1e, CORE_COL2 = 0xff2a10;

/** Timings (s) per attack: wind-up (telegraph), strike, recover. Phase 2 scales them by 0.75. */
const ATK = {
  stomp: { wind: 1.15, hit: 0.14, rec: 0.9 },
  sweep: { wind: 1.0, hit: 0.6, rec: 0.75 },
  throw: { wind: 1.3, hit: 0.2, rec: 0.8 },
  slam: { wind: 1.35, hit: 0.16, rec: 1.1 },
  summon: { wind: 1.6, hit: 0.2, rec: 0.6 },
  roar: { wind: 1.6, hit: 0.3, rec: 0.6 },
};

export class Colossus extends Actor {
  static def = {
    ...Actor.def, name: '巨像ガルム', hp: 1200, radius: 2.0, height: 11, mass: 60000, speed: 1.5, accel: 2.2, turn: 0.75,
    thinkHz: 4, sight: 120, rise: 2.6, glow: CORE_COL, grabbable: false, aim: 0.62,
    hitBurst: 'stoneChips', hitSound: 'stone_hit', deathSound: 'stone_break', dmgMul: { cut: 0.7 },
    stunMax: 0.15, stunImmune: 4, stunInAttack: false,
  };

  static prepare(lib) {
    const B = { round: 0.55, rough: 0.06, soft: 0.45 };
    lib.define('c.knuckle', gen.boulder(0.28, 0.24, 0.3, { n: 14, jitter: 0.22, seed: 401 }), B);
    lib.define('c.moss', gen.boulder(0.62, 0.3, 0.55, { n: 14, jitter: 0.25, flat: 0.55, seed: 402 }), { ...B, rough: 0.08 });
    lib.define('c.rib', gen.slab(1.6, 0.42, 0.7, { bevel: 0.35, jitter: 0.1, taper: 0.8, seed: 403 }), B);
    lib.define('c.crown', gen.shard(1.1, 0.22, { sides: 5, lean: 0.15, jitter: 0.2, seed: 404 }), { round: 0.25, rough: 0.04, soft: 0.3 });
  }

  constructor(sys, type, pos, opts = {}) {
    super(sys, type, pos, opts);
    this.difficulty = clamp(opts.difficulty ?? 0.5, 0, 1);
    this.lost = this.lost instanceof Set ? this.lost : new Set();
    this.phase = 1;
    this.cool = 2.5; this.summonT = 10; this.attack = null; this.atkSide = 1;
    this.collapse = -1; this._ended = false; this._finalPlane = null; this._finalOwner = null;
    this.stepShake = 0; this.smashT = 0;
    this.boss = { name: this.name, hp: this.hp, maxHp: this.maxHp, phase: 1, parts: [] };
  }

  // ------------------------------------------------------------------ construction
  build() {
    const rig = this.rig, R = rig.root, gc = CORE_COL;
    const T = (k = 1, base = STONE) => new THREE.Color(base).multiplyScalar(k * (0.9 + Math.random() * 0.2));
    const st = (k = 1, o = {}) => ({ tint: T(k), glow: 0.35, ...o });
    const carved = (k = 1, o = {}) => ({ tint: T(k, CARVE), mat: MAT.CARVED, glow: 0.25, ...o });
    const mossy = (k = 1, o = {}) => ({ tint: T(k), moss: 1, glow: 0.15, ...o });
    const pelvis = this.pelvis = rig.bone('pelvis', R, 0, 5.2, 0);
    const spine = this.spine = rig.bone('spine', pelvis, 0, 0.95, 0.1);
    const chest = this.chest = rig.bone('chest', spine, 0, 1.55, -0.1);
    const head = this.headB = rig.bone('head', chest, 0, 1.75, -1.1);
    this.cores = {};
    const L = (name, side) => (this.cores[name] = { name, side, label: PART_NAMES[name], hp: CORE_HP, maxHp: CORE_HP, alive: true, chunks: [], parts: [], bones: [] });

    // --- pelvis + loin plates
    rig.add(pelvis, 'g.pelvis', 0, 0, 0, 0, 0, 0, st(0.9, { s: 4.6 }));
    for (const [x, z, ry] of [[-0.95, -0.55, 0.5], [0.95, -0.55, -0.5], [0, -0.85, 0], [0, 0.75, Math.PI]]) {
      rig.add(pelvis, 'k.tasset', x, -0.6, z, 0.15, ry, 0, carved(0.95, { s: 3.6, lag: 0.05, loose: true }));
    }
    // --- belly + ribs
    rig.add(spine, 'g.belly', 0, 0.3, 0, 0, 0.4, 0, st(0.95, { s: 4.3 }));
    rig.add(spine, 'c.rib', 0, 0.75, -0.55, 0.3, 0, 0, carved(0.9));
    rig.add(spine, 'c.rib', 0, 0.2, -0.72, 0.15, 0, 0, carved(0.88, { s: 0.85 }));
    // --- chest: carved breastplate, mossy hump, back spikes, chest core
    rig.add(chest, 'g.chest', 0, 0.45, 0, -0.12, 0, 0, st(1, { s: 4.4, glow: 0.7, moss: 0.34 }));
    rig.add(chest, 'k.cuirass', 0, 0.5, -1.25, 0.1, 0, 0, carved(1.05, { s: 3.4 }));
    rig.add(chest, 'c.rib', -0.9, 1.1, -1.05, 0.2, 0.3, 0.25, carved(0.95, { s: 0.8, loose: true }));
    rig.add(chest, 'c.rib', 0.9, 1.1, -1.05, 0.2, -0.3, -0.25, carved(0.95, { s: 0.8, loose: true }));
    rig.add(chest, 'g.hump', 0, 1.35, 0.85, 0.3, 0.2, 0, mossy(0.95, { s: 5 }));
    rig.add(chest, 'c.moss', -0.6, 1.9, 0.5, 0.1, 0.5, 0, mossy(0.9, { loose: true, lag: 0.05 }));
    rig.add(chest, 'c.moss', 0.7, 1.8, 0.7, -0.1, 1.5, 0.1, mossy(0.92, { loose: true, lag: 0.05, s: 0.85 }));
    for (let i = 0; i < 5; i++) {
      const x = (i - 2) * 0.55, z = 1.1 + Math.abs(i - 2) * -0.1;
      rig.add(chest, 'g.spike', x, 1.6 - Math.abs(i - 2) * 0.25, z, 0.7, 0, -x * 0.2, st(0.8, { s: 3.6 - Math.abs(i - 2) * 0.5, mat: MAT.OBSIDIAN, glow: 0.5 }));
    }
    // weathered carved back plates and a belt of hewn stones
    for (const [x, y, ry, rz] of [[-0.95, 0.6, 0.35, 0.15], [0.95, 0.6, -0.35, -0.15], [-0.7, -0.15, 0.25, 0.1], [0.7, -0.15, -0.25, -0.1]]) {
      rig.add(chest, 'k.cuirass', x, y, 1.15, -0.15, Math.PI + ry, rz, carved(0.85, { s: 1.6 }));
    }
    for (let i = 0; i < 6; i++) {
      const a = (i / 6) * Math.PI * 2 + 0.3;
      rig.add(spine, 'c.knuckle', Math.sin(a) * 1.35, -0.25, Math.cos(a) * 1.05, 0, a, 0, carved(0.8, { s: 1.5 }));
    }
    rig.add(chest, 'g.spike', -1.3, 1.5, 0.3, 0.3, 0.4, 0.6, { tint: 0xc8a6ff, mat: MAT.CRYSTAL, glow: 1, s: 2.2 });
    rig.add(chest, 'g.spike', 1.2, 1.6, 0.45, 0.25, -0.6, -0.5, { tint: 0xb894ff, mat: MAT.CRYSTAL, glow: 1, s: 1.8 });
    rig.glow(chest, 'fx.gem', 0, 0.55, -1.62, gc, { s: 4.5, level: 2, rx: -1.57 });
    rig.glow(chest, 'fx.orb', 0, 0.55, -1.75, gc, { s: 0.95, mode: GLOW.HALO, level: 0.8 });
    // --- head: crowned, brow, jaw, eye slits
    rig.add(head, 'g.head', 0, 0.3, 0, 0, 0, 0, st(1.02, { s: 3.3, moss: 0.34 }));
    rig.add(head, 'g.brow', 0, 0.62, -0.5, 0.15, 0, 0, carved(0.9, { s: 3.4 }));
    rig.add(head, 'g.jaw', 0, -0.2, -0.2, 0, 0, 0, st(0.86, { s: 3.4 }));
    for (let i = 0; i < 5; i++) {
      const a = (i - 2) * 0.42;
      rig.add(head, 'c.crown', Math.sin(a) * 0.55, 0.75, Math.cos(a) * 0.25 + 0.1, -0.25, 0, -a * 0.9, st(0.85, { s: 1 - Math.abs(i - 2) * 0.2, mat: MAT.OBSIDIAN, glow: 0.8, loose: true }));
    }
    this.eyes = [rig.glow(head, 'fx.eye', -0.3, 0.38, -0.62, gc, { s: 5.5, level: 2.4 }), rig.glow(head, 'fx.eye', 0.3, 0.38, -0.62, gc, { s: 5.5, level: 2.4 })];

    // --- arms
    this.arms = [];
    for (const s of [-1, 1]) {
      const limb = L(s < 0 ? 'armL' : 'armR', s);
      const sh = rig.bone('shoulder', chest, 2.35 * s, 1.15, 0.05), el = rig.bone('elbow', sh, 0, -2.6, 0), ha = rig.bone('hand', el, 0, -2.85, 0);
      limb.bones.push(sh, el, ha);
      const C = limb.chunks, add = (b, k, x, y, z, rx, ry, rz, o) => { const c = rig.add(b, k, x, y, z, rx, ry, rz, o); C.push(c); return c; };
      // overgrown shoulder: boulder, moss mounds, carved pauldron, crystal outcrop
      add(sh, 'g.shoulder', -0.1 * s, 0.35, 0, 0, s > 0 ? 2.6 : 0.6, 0.15 * s, mossy(1.02, { s: 6.2, glow: 0.3 }));
      add(sh, 'c.moss', 0.25 * s, 1.05, 0.15, 0.1, 0.8 * s, 0.1 * s, mossy(0.95, { s: 1.2, loose: true, lag: 0.06 }));
      add(sh, 'c.moss', -0.35 * s, 0.95, -0.45, -0.2, 2 * s, 0, mossy(0.9, { s: 0.8, loose: true, lag: 0.06 }));
      add(sh, 'k.pauldron', 0.65 * s, 0.4, 0, 1.2, -1.57 * s, 0, carved(0.95, { s: 4.2, loose: true, lag: 0.04 }));
      add(sh, 'g.spike', 0.3 * s, 1.0, 0.55, 0.4, 0, -0.5 * s, { tint: 0xc8a6ff, mat: MAT.CRYSTAL, glow: 1, s: 3.4, loose: true });
      add(sh, 'g.spike', 0.6 * s, 0.85, 0.2, 0.2, 1, -0.9 * s, { tint: 0xb894ff, mat: MAT.CRYSTAL, glow: 1, s: 2.4, loose: true });
      add(sh, 'c.moss', 0.85 * s, 0.6, 0.55, 0.3, 1.2 * s, 0.4 * s, mossy(0.88, { s: 0.7, loose: true, lag: 0.06 }));
      add(sh, 'g.spike', -0.05 * s, 1.15, 0.2, -0.1, 2, -0.2 * s, { tint: 0xd0b4ff, mat: MAT.CRYSTAL, glow: 1, s: 1.9, loose: true });
      add(sh, 'g.uparm', 0, -0.1, 0, 0, 0.5 * s, 0, st(0.94, { s: 7 }));
      add(sh, 'k.tasset', 0.55 * s, -1.4, -0.35, 0.05, -0.9 * s, 0, carved(0.85, { s: 2.6 }));
      add(sh, 'k.band', -0.85, -1.1, 0, 0, 0, -1.57, carved(0.9, { s: 2 }));
      // elbow knob + forearm with plates and spikes; the arm core glows at the elbow
      add(el, 'c.knuckle', 0, 0.1, 0.25, 0, 0, 0, st(0.92, { s: 3.2 }));
      add(el, 'g.forearm', 0, -0.05, 0, 0, 1.1 * s, 0, st(1, { s: 6.6, glow: 0.8 }));
      add(el, 'k.greave', 0.6 * s, -1.2, -0.3, 0, -0.9 * s, 0, carved(0.92, { s: 5 }));
      add(el, 'k.greave', -0.5 * s, -1.6, -0.45, 0, 0.7 * s, 0, carved(0.88, { s: 4.4, loose: true }));
      add(el, 'g.spike', 0.2 * s, -0.9, 0.85, 1.9, 0, 0.2 * s, st(0.8, { s: 3, mat: MAT.OBSIDIAN, glow: 0.6 }));
      add(el, 'g.spike', 0.2 * s, -1.7, 0.95, 2.1, 0, 0.1 * s, st(0.8, { s: 2.5, mat: MAT.OBSIDIAN, glow: 0.6 }));
      add(el, 'k.band', -0.95, -2.2, 0, 0, 0, -1.57, carved(0.92, { s: 2.2 }));
      // fist + knuckles
      add(ha, 'g.fist', 0, -0.4, 0, 0, 0.7 * s, 0, st(0.96, { s: 5.2, lag: 0.08 }));
      for (let k = 0; k < 4; k++) add(ha, 'c.knuckle', (k - 1.5) * 0.36, -0.75, -0.62, 0.2, k, 0, st(0.9, { s: 1.15, lag: 0.08 }));
      limb.core = rig.glow(el, 'fx.gem', 0, -0.35, -0.95, gc, { s: 3.6, level: 2.2, rx: -1.3 });
      limb.halo = rig.glow(el, 'fx.orb', 0, -0.35, -1.0, gc, { s: 0.75, mode: GLOW.HALO, level: 0.8 });
      limb.chunks.push(limb.core, limb.halo);
      limb.coreBone = el; limb.coreOff = new THREE.Vector3(0, -0.35, -0.95);
      limb.parts.push(rig.part(sh, 0.95, 0, -1.3, 0, limb.name), rig.part(el, 1.05, 0, -1.4, 0, limb.name), rig.part(ha, 1.05, 0, -0.45, 0, limb.name));
      limb.radius = 1.3;
      this.arms.push({ s, sh, el, ha, limb });
    }

    // --- legs (IK + gait)
    const legs = [];
    for (const s of [-1, 1]) {
      const limb = L(s < 0 ? 'legL' : 'legR', s);
      const hip = rig.bone('hip', pelvis, 1.2 * s, -0.4, 0), up = rig.bone('thigh', R), lo = rig.bone('shin', R), ft = rig.bone('foot', R);
      limb.bones.push(hip, up, lo, ft);
      const C = limb.chunks, add = (b, k, x, y, z, rx, ry, rz, o) => { const c = rig.add(b, k, x, y, z, rx, ry, rz, o); C.push(c); return c; };
      add(up, 'g.thigh', 0, 0, 0, 0, 0.3 * s, 0, st(0.95, { s: 6.6 }));
      add(up, 'k.tasset', 0.55 * s, -0.8, -0.55, 0.1, -0.6 * s, 0, carved(0.92, { s: 3.2, loose: true, lag: 0.05 }));
      add(up, 'c.moss', 0.3 * s, -0.4, 0.6, 0.4, 0.5, 0, mossy(0.9, { s: 0.8, loose: true }));
      add(up, 'k.band', -0.95, -0.35, 0, 0, 0, -1.57, carved(0.9, { s: 2.1 }));
      add(up, 'k.tasset', -0.5 * s, -1.2, 0.5, -0.1, Math.PI + 0.5 * s, 0, carved(0.85, { s: 2.8 }));
      add(lo, 'c.knuckle', 0, 0.1, -0.55, 0, 0, 0, carved(0.95, { s: 3.4 }));
      add(lo, 'g.shin', 0, 0, 0, 0, 0.9 * s, 0, st(0.98, { s: 6.4, glow: 0.7 }));
      add(lo, 'k.greave', 0, -1.15, -0.72, 0, 0, 0, carved(0.95, { s: 5.2 }));
      add(lo, 'k.band', -0.85, -1.9, 0, 0, 0, -1.57, carved(0.9, { s: 1.9 }));
      add(lo, 'c.moss', 0.2 * s, -0.6, 0.55, 0.6, 0.3, 0, mossy(0.85, { s: 0.65 }));
      add(lo, 'g.spike', 0.45 * s, -0.4, 0.4, 1.2, 0, -0.7 * s, st(0.8, { s: 1.8, mat: MAT.OBSIDIAN, glow: 0.6 }));
      add(ft, 'g.foot', 0, 0, -0.35, 0, 0, 0, st(0.9, { s: 4.6 }));
      for (let k = 0; k < 3; k++) add(ft, 'c.knuckle', (k - 1) * 0.42, -0.15, -1.25, 0, k * 1.7, 0, st(0.88, { s: 1.2 }));
      limb.core = rig.glow(lo, 'fx.gem', 0, -0.25, -1.05, gc, { s: 3.4, level: 2.2, rx: -1.4 });
      limb.halo = rig.glow(lo, 'fx.orb', 0, -0.25, -1.1, gc, { s: 0.7, mode: GLOW.HALO, level: 0.8 });
      limb.chunks.push(limb.core, limb.halo);
      limb.coreBone = lo; limb.coreOff = new THREE.Vector3(0, -0.25, -1.05);
      limb.parts.push(rig.part(up, 1.05, 0, -1.25, 0, limb.name), rig.part(lo, 0.95, 0, -1.3, 0, limb.name));
      limb.radius = 1.3;
      const leg = { hip, upper: up, lower: lo, foot: ft, a: 2.5, b: 2.45, hx: 1.25 * s, hz: 0.1, group: s > 0 ? 1 : 0, limb };
      legs.push(leg);
    }
    this.legs = legs.slice();
    this.gait = new Gait(this, rig, legs, {
      stepLen: 2.6, stepTime: 1.0, lift: 0.9, footY: 0.42, poleZ: -1, poleOut: 0.15,
      onStep: (l) => this._footfall(l),
    });
    // stomp: re-solve the stomping leg after the gait (foot lifted over the telegraph ring)
    rig.solvers.push(() => this._stompSolve());
    this.boss.parts = ['armL', 'armR', 'legL', 'legR'].map((k) => { const l = this.cores[k]; return { name: l.label, key: k, hp: l.hp, maxHp: l.maxHp, alive: true }; });
    this.headYaw = 0; this.headPitch = 0; this.swing = 0; this.kneel = 0; this.lean = 0;
  }

  init() {
    super.init();
    this.game.events?.emit?.('boss:start', { actor: this, boss: this.boss });
    this.game.audio?.play?.('boss_roar', this.position, { volume: 1, pitch: 0.6 });
  }

  // ------------------------------------------------------------------ frame
  update(dt) {
    super.update(dt);
    if (!this.alive) return;
    const b = this.boss;
    b.hp = Math.max(0, this.hp); b.maxHp = this.maxHp; b.phase = this.phase;
    for (const p of b.parts) { const l = this.cores[p.key]; p.hp = Math.max(0, l.hp); p.alive = l.alive; }
    if (this.phase === 1 && this.hp <= this.maxHp * 0.5) this._enterPhase2();
    // walking through buildings: smash what blocks the way
    this.smashT -= dt;
    if (this.smashT <= 0 && (this.stuckT > 0.35 || this.blocked) && Math.hypot(this.wishX, this.wishZ) > 0.3) {
      this.smashT = 0.45;
      this.forward(_f);
      _v.copy(this.position).addScaledVector(_f, 3.2); _v.y += 2.5;
      this.game.pieces?.applyImpulseSphere?.(_v, 3.6, 10, { dir: _f, coneCos: -0.2, owner: this, damage: 60, breakStatic: true, up: 0.3 });
      this.stuckT *= 0.5;
    }
    // core pulse
    const pulse = 0.85 + 0.15 * Math.sin(this.age * (this.phase > 1 ? 7 : 3.5));
    for (const k in this.cores) { const l = this.cores[k]; if (l.alive) { const w = 1 - l.hp / l.maxHp; l.core.gscale = pulse * (1 + 0.25 * w); } }
  }

  _speedMul() {
    const legs = (this.cores.legL.alive ? 1 : 0) + (this.cores.legR.alive ? 1 : 0);
    return (this.phase > 1 ? 1.3 : 1) * (legs === 2 ? 1 : legs === 1 ? 0.42 : 0.26);
  }

  think(dt) {
    if (this.attack) return;
    const tg = this.findTarget();
    if (this.cool > 0) this.cool -= dt;
    this.summonT -= dt;
    if (!tg) { this.stop(); return; }
    const dist = this.targetDist, sp = this.def.speed * this._speedMul();
    const dx = tg.position.x - this.position.x, dz = tg.position.z - this.position.z;
    const ang = Math.abs(wrapPI(Math.atan2(-dx, -dz) - this.yaw));
    const armL = this.cores.armL.alive, armR = this.cores.armR.alive, legs = this.cores.legL.alive && this.cores.legR.alive;
    // pick an attack
    if (this.cool <= 0) {
      const p2 = this.phase > 1;
      const opts = [];
      if (this.summonT <= 0 && this._golems() < 3) opts.push(['summon', 3]);
      if (dist < 7.5 + this.radius && legs) opts.push(['stomp', 2.2]);
      if (dist < 11 + this.radius && ang < 1.4 && (armL || armR)) opts.push(['sweep', 2.4]);
      if (dist < 6.5 + this.radius && !legs && (armL || armR)) opts.push(['slam', 2]);
      if (p2 && dist > 7 && dist < 34 && (armL || armR)) opts.push(['slam', 1.6]);
      if (dist > 10 && dist < 55 && (armL || armR)) opts.push(['throw', 1.4 + (dist > 18 ? 1 : 0)]);
      if (opts.length) {
        let sum = 0; for (const o of opts) sum += o[1];
        let r = Math.random() * sum, pickA = opts[0][0];
        for (const o of opts) { r -= o[1]; if (r <= 0) { pickA = o[0]; break; } }
        this._startAttack(pickA, tg);
        return;
      }
    }
    if (dist > 6 + this.radius) this.steer(dx, dz, sp);
    else { this.stop(); this.faceTarget(tg); }
  }

  _golems() { let n = 0; for (const a of this.sys.list) if (a.alive && a.summoner === this) n++; return n; }

  // ------------------------------------------------------------------ attacks
  _startAttack(kind, tg) {
    const g = this.game, k = this.phase > 1 ? 0.75 : 1, A = ATK[kind];
    const atk = this.attack = { kind, t: 0, wind: A.wind * k, hit: A.hit, rec: A.rec * k, done: false, hits: new Set(), point: new THREE.Vector3(), dir: new THREE.Vector3(), side: 1, tel: [], target: tg };
    this.stop();
    this.faceTarget(tg);
    this.forward(_f);
    const ground = (v) => { v.y = g.terrain ? g.terrain.heightAt(v.x, v.z) : v.y; return v; };
    if (kind === 'stomp') {
      // the leg on the target's side lifts and comes down near the target (but within reach)
      const s = this._sideOf(tg.position);
      atk.leg = this.legs.find((l) => l.limb.alive && Math.sign(l.hx) === s) || this.legs.find((l) => l.limb.alive);
      _d.subVectors(tg.position, this.position).setY(0);
      const reach = clamp(_d.length(), 2.5, 5.5); _d.normalize();
      atk.point.copy(this.position).addScaledVector(_d, reach);
      ground(atk.point);
      atk.from = atk.leg.plant.clone();
      atk.tel.push(g.vfx?.telegraph?.(atk.point, 5.2, atk.wind + 0.1, 0xff3020));
      g.audio?.play?.('boss_roar', this.center, { volume: 0.55, pitch: 0.8 });
    } else if (kind === 'sweep') {
      const s0 = this._sideOf(tg.position);
      atk.side = this.cores[s0 < 0 ? 'armL' : 'armR'].alive ? s0 : -s0;
      _v.copy(this.position).addScaledVector(_f, 6); ground(_v);
      atk.tel.push(g.vfx?.telegraph?.(_v, 7.5, atk.wind + 0.15, 0xff5020));
      g.audio?.play?.('whoosh', this.center, { volume: 0.8, pitch: 0.35 });
    } else if (kind === 'throw') {
      atk.side = this.cores.armR.alive ? 1 : -1;
      this.leadPoint(tg, this.center, 24, atk.point, 0.7);
      ground(atk.point);
      atk.tel.push(g.vfx?.telegraph?.(atk.point, 4.2, atk.wind + 1.6, 0xff7a30));
    } else if (kind === 'slam') {
      _d.subVectors(tg.position, this.position).setY(0).normalize();
      atk.dir.copy(_d);
      atk.point.copy(this.position).addScaledVector(_d, 4.5); ground(atk.point);
      if (this.phase > 1) {
        for (let i = 1; i <= 7; i++) { _v.copy(atk.point).addScaledVector(_d, i * 3.4); ground(_v); atk.tel.push(g.vfx?.telegraph?.(_v, 2, atk.wind + 0.12 + i * 0.07 * 2.2, 0xff2a10)); }
      }
      atk.tel.push(g.vfx?.telegraph?.(atk.point, 4.5, atk.wind + 0.1, 0xff2a10));
      g.audio?.play?.('boss_roar', this.center, { volume: 0.8, pitch: 0.55 });
    } else if (kind === 'summon' || kind === 'roar') {
      this.summonT = (this.phase > 1 ? 15 : 22) * (1.2 - 0.4 * this.difficulty);
      g.audio?.play?.('boss_roar', this.center, { volume: 1, pitch: 0.5 });
      if (kind === 'summon') {
        atk.spots = [];
        for (const s of [-1, 1]) {
          _v.copy(this.position).addScaledVector(_f, 5).addScaledVector(_v2.set(-_f.z, 0, _f.x), s * 5); ground(_v);
          atk.spots.push(_v.clone());
          g.vfx?.runeCircle?.(_v, null, 1.8, atk.wind + 0.4, CORE_COL);
        }
      }
    }
  }

  _sideOf(p) {
    this.forward(_f);
    const rx = -_f.z, rz = _f.x;            // right
    return (p.x - this.position.x) * rx + (p.z - this.position.z) * rz >= 0 ? 1 : -1;
  }

  act(dt) {
    const a = this.attack;
    if (!a) return;
    a.t += dt;
    this.stop();
    if (a.t < a.wind * 0.6 && a.target && a.target.alive) this.faceTarget(a.target);
    const T = a.t, hitAt = a.wind;
    if (a.kind === 'sweep' && T >= a.wind && T < a.wind + a.hit) this._sweepHits(a);
    if (!a.done && T >= hitAt) { a.done = true; this._strike(a); }
    if (a.kind === 'slam' && a.wave) this._slamWave(a, dt);
    if (T >= a.wind + a.hit + a.rec && (!a.wave || a.wave.done)) {
      for (const tl of a.tel) tl?.kill?.();
      this.attack = null;
      this.cool = (this.phase > 1 ? 0.9 : 1.6) * (1.25 - 0.5 * this.difficulty) + Math.random() * 0.8;
    }
  }

  _strike(a) {
    const g = this.game, wfx = g.worldFX, D = this.dmgScale;
    if (a.kind === 'stomp') {
      const p = a.point;
      wfx?.explode?.(p, { radius: 5, damage: 30 * D, force: 12, crater: 0.7, owner: this, vfx: 'earth', sound: false });
      g.grass?.push?.(p, 9, 1);
      g.audio?.play?.('boss_stomp', p, { volume: 1.2, pitch: 0.8 });
      g.particles?.burst?.('dustPuff', p, 2.2);
      g.vfx?.ring?.(p, null, { color: 0xd8c0a0, radius: 9, life: 0.6, width: 0.6 });
      if (a.leg) { a.leg.plant.copy(p); a.leg.cur.copy(p); }
      this._shakePlayer(p, 22);
    } else if (a.kind === 'throw') {
      const arm = this.arms.find((x) => x.s === a.side);
      if (!arm || !arm.limb.alive) return;
      _v.copy(arm.ha.wp); _v.y += 0.6;
      const tg = a.target;
      if (tg && tg.alive) { this.leadPoint(tg, _v, 26, a.point, 0.7); if (g.terrain) a.point.y = Math.max(a.point.y - 1, g.terrain.heightAt(a.point.x, a.point.z)); }
      this.ballisticVel(_v, a.point, 26, 1, _v2);
      g.projectiles?.spawn?.('boulder', _v, _v2, this, {
        radius: 1.0, size: 1.15, power: 1.4, debris: 4, spin: 2,
        explode: { radius: 4.2, damage: 32 * D, force: 13, crater: 0.8, vfx: 'earth' },
      });
      g.audio?.play?.('whoosh', _v, { volume: 1, pitch: 0.4 });
    } else if (a.kind === 'slam') {
      const p = a.point;
      wfx?.explode?.(p, { radius: 4.5, damage: 26 * D, force: 11, crater: 0.6, owner: this, vfx: 'earth', sound: false });
      g.audio?.play?.('boss_stomp', p, { volume: 1.3, pitch: 0.65 });
      g.grass?.push?.(p, 8, 1);
      this._shakePlayer(p, 24);
      if (this.phase > 1) a.wave = { pos: p.clone(), dist: 0, t: 0, done: false, last: p.clone() };
    } else if (a.kind === 'summon') {
      for (const s of a.spots || []) {
        const gl = this.sys.spawn('golem', s, { team: this.team, summoner: this, level: this.level, yaw: this.yaw, elite: this.phase > 1 && Math.random() < 0.4 ? 'burning' : undefined });
        if (gl) g.particles?.burst?.('dirtSpray', s, 1.2);
      }
    }
  }

  /** Phase 2: the shock line races from the slam point toward the target, trenching the ground. */
  _slamWave(a, dt) {
    const w = a.wave, g = this.game;
    if (w.done) return;
    w.t += dt;
    while (w.t >= 0.07 && !w.done) {
      w.t -= 0.07;
      w.dist += 1.7;
      _v.copy(a.point).addScaledVector(a.dir, w.dist);
      const t = g.terrain;
      if (!t || !t.inside(_v.x, _v.z) || w.dist > 28) { w.done = true; break; }
      _v.y = t.heightAt(_v.x, _v.z);
      t.trench?.(w.last.x, w.last.z, _v.x, _v.z, 1.3, 0.55);
      g.worldFX?.shock?.(_v, 2.2, 16 * this.dmgScale, this);
      g.pieces?.applyImpulseSphere?.(_v, 2.6, 9, { up: 0.9, owner: this, damage: 30, breakStatic: true });
      g.particles?.burst?.('dirtSpray', _v, 0.9);
      if ((w.dist / 1.7) % 3 < 1) { g.particles?.burst?.('shockHit', _v, 0.8); g.audio?.play?.('earth_rumble', _v, { volume: 0.6 }); }
      w.last.copy(_v);
    }
  }

  /** Arm sweep: the fist and forearm smash everything along their path. */
  _sweepHits(a) {
    const g = this.game, arm = this.arms.find((x) => x.s === a.side);
    if (!arm || !arm.limb.alive) return;
    _d.subVectors(arm.ha.wp, arm.el.wp).normalize();
    this.forward(_f);
    _v2.set(-_f.z, 0, _f.x).multiplyScalar(-a.side);         // sweep direction: across the front
    for (const k of [0.5, 1]) {
      _v.lerpVectors(arm.el.wp, arm.ha.wp, k);
      g.pieces?.applyImpulseSphere?.(_v, 2.3, 15, { dir: _v2, coneCos: -1, owner: this, damage: 45, breakStatic: true, up: 0.35 });
    }
    for (const c of g.combatants()) {
      if (c === this || !g.isHostile(this, c) || a.hits.has(c)) continue;
      const cp = c.center || c.position;
      if (segDist(cp, arm.el.wp, arm.ha.wp) < 2.1 + (c.radius || 0.4)) {
        a.hits.add(c);
        this.meleeHit(c, 28, 11, cp);
        g.audio?.play?.('stone_hit', cp, { volume: 1, pitch: 0.5 });
      }
    }
  }

  _footfall(l) {
    const g = this.game, p = l.plant;
    g.audio?.play?.('boss_stomp', p, { volume: 0.55, pitch: 1.1 });
    g.particles?.burst?.('dustPuff', p, 0.9);
    g.grass?.push?.(p, 3.5, 0.8);
    g.pieces?.applyImpulseSphere?.(p, 2.2, 5, { up: 0.8, owner: this, damage: 25, breakStatic: true });
    for (const c of g.combatants()) {
      if (c === this || !g.isHostile(this, c)) continue;
      if (Math.hypot(c.position.x - p.x, c.position.z - p.z) < 1.9 && c.position.y < p.y + 1.5) this.meleeHit(c, 18, 7);
    }
    this._shakePlayer(p, 14);
  }

  _shakePlayer(p, range) {
    const g = this.game, pl = g.player;
    if (!pl || !pl.position) return;
    const d = pl.position.distanceTo(p);
    if (d > range) return;
    const k = 1 - d / range;
    try { g.rig?.hands?.left?.haptic?.(0.5 * k, 90); g.rig?.hands?.right?.haptic?.(0.5 * k, 90); } catch (e) { /* ignore */ }
  }

  // ------------------------------------------------------------------ phase 2
  _enterPhase2() {
    const g = this.game;
    this.phase = 2; this.boss.phase = 2;
    g.sky?.setMood?.('crimson', 3);
    this.rig.setGlowColor(CORE_COL2);
    for (const c of this.rig.chunks) if (c.layer === 1) c.tint.set(CORE_COL2);
    this.rig.dirty = true;
    g.events?.emit?.('boss:phase', { actor: this, phase: 2, boss: this.boss });
    // a roar that blows the arena back
    g.worldFX?.impulse?.(this.center, 14, 9, { owner: this, up: 0.35 });
    g.vfx?.ring?.(this.position, null, { color: 0xff3a20, radius: 14, life: 0.8, width: 0.8 });
    if (this.attack) { for (const tl of this.attack.tel) tl?.kill?.(); this.attack = null; }
    this._startAttack('roar', this.target || this);
    this.summonT = Math.min(this.summonT, 4);
  }

  // ------------------------------------------------------------------ damage routing to the limb cores
  absorb(amount, type, source, point, dir) {
    if (!point || type === 'fall') return amount * 0.8;
    let best = null, bd = Infinity;
    for (const k in this.cores) {
      const l = this.cores[k];
      if (!l.alive) continue;
      const b = l.bones, d = segDist(point, b[0].wp, b[b.length - 1].wp);
      if (d < bd) { bd = d; best = l; }
    }
    // chest core (front of the chest)
    this.chest.wq && _v3.set(0, 0.55, -1.6).applyQuaternion(this.chest.wq).add(this.chest.wp);
    const chestCore = point.distanceTo(_v3) < 1.8;
    if (best && bd < best.radius + 1.0 && !chestCore) {
      _v.copy(best.coreOff).applyQuaternion(best.coreBone.wq).add(best.coreBone.wp);
      const weak = point.distanceTo(_v) < 1.7;
      const mul = weak ? 1.6 : 0.85;
      this._hurtLimb(best, amount * mul * (weak ? 1 : 0.8), source);
      if (weak) this.game.particles?.burst?.('fireHit', _v, 0.4);
      return amount * mul;
    }
    return amount * (chestCore ? 1.5 : 0.55);
  }

  _hurtLimb(l, amount, source, plane = null) {
    if (!l.alive) return;
    l.hp -= amount;
    l.core.glow = 2.2 + 2 * (1 - Math.max(0, l.hp) / l.maxHp); this.rig.dirty = true;
    if (l.hp <= 0) this._destroyLimb(l, plane, source);
  }

  /** Core destroyed / limb severed: every chunk of the limb becomes debris, its colliders go away. */
  _destroyLimb(l, plane = null, owner = null) {
    if (!l.alive) return;
    const g = this.game, rig = this.rig;
    l.alive = false; l.hp = 0;
    _v.copy(l.coreOff).applyQuaternion(l.coreBone.wq).add(l.coreBone.wp);
    const pieces = [];
    for (const c of l.chunks) {
      if (!c.alive) continue;
      if (c.layer === 1) { if (c.inst >= 0) rig.r.release(1, c.inst); c.inst = -1; c.alive = false; continue; }
      _lin.subVectors(c.sp, this.center).setY(0).normalize().multiplyScalar(1.5 + Math.random() * 1.5);
      _lin.y = 0.5 + Math.random();
      _ang.x = (Math.random() - 0.5) * 2; _ang.y = (Math.random() - 0.5) * 2; _ang.z = (Math.random() - 0.5) * 2;
      const p = rig.detach(c, _lin, _ang, owner);
      if (p) pieces.push(p);
    }
    if (plane && g.pieces?.slicePiece) {
      for (const p of pieces) {
        if (!p.alive || Math.abs(plane.distanceToPoint(p.position)) > (p.radius || 1) * 0.8) continue;
        try { g.pieces.slicePiece(p, plane, { owner, separation: 1.2 }); } catch (e) { g.reportError('colossus.slice', e); }
      }
    }
    for (const p of l.parts) rig.removePart(p);
    l.parts.length = 0;
    // a lost leg leaves the gait
    const gi = this.gait.legs.findIndex((x) => x.limb === l);
    if (gi >= 0) this.gait.legs.splice(gi, 1);
    g.particles?.burst?.('stoneChips', _v, 2);
    g.particles?.burst?.('dustPuff', _v, 2.2);
    g.particles?.burst?.('fireHit', _v, 1.2);
    g.vfx?.flash?.(_v, CORE_COL, 3, 0.3);
    g.audio?.play?.('stone_break', _v, { volume: 1.2, pitch: 0.5 });
    g.audio?.play?.('boss_roar', this.center, { volume: 0.9, pitch: 0.7 });
    const part = this.boss.parts.find((p) => p.key === l.name);
    if (part) { part.alive = false; part.hp = 0; }
    this.lost.add(l.name);
    try { this.onLimbLost(l.name); } catch (e) { g.reportError('colossus.onLimbLost', e); }
    g.events?.emit?.('boss:partDestroyed', { actor: this, part, name: l.label, key: l.name });
    if (this.attack && ((this.attack.kind === 'stomp' && this.attack.leg?.limb === l) || ((this.attack.kind === 'sweep' || this.attack.kind === 'throw') && this.arms.find((x) => x.s === this.attack.side)?.limb === l))) {
      for (const tl of this.attack.tel) tl?.kill?.();
      this.attack = null; this.cool = 1.5;
    }
    this.stagger = Math.max(this.stagger, 1.2);
    // the total takes a heavy blow as well
    if (this.alive) { this.hp -= this.maxHp * 0.06; if (this.hp <= 0) this.die(owner, 'blast'); }
  }

  /** The generic chunk-rig sever path (Actor._severLimbs) does not apply: limbs are handled by the cores above. */
  limbs() { return []; }

  /** Boss-specific consequences of a lost limb (also the hook the sever system calls). */
  onLimbLost(name) {
    if (name === 'legL' || name === 'legR') this.kneelTarget = (this.cores.legL.alive ? 0 : 1) + (this.cores.legR.alive ? 0 : 1);
  }

  /** A blade through a weakened limb (core < 50 %) severs it; otherwise it chips stones and hurts the core. */
  onCut(plane, owner, hit) {
    if (!this.alive) { this._finalPlane = plane.clone(); this._finalOwner = owner; super.onCut(plane, owner, hit); return; }
    const c = hit && hit.center, r = hit ? hit.radius : 4;
    let best = null, bk = Infinity;
    for (const k in this.cores) {
      const l = this.cores[k];
      if (!l.alive) continue;
      const a = l.bones[0].wp, b = l.bones[l.bones.length - 1].wp;
      const da = plane.distanceToPoint(a), db = plane.distanceToPoint(b);
      const crosses = da * db < 0 || Math.min(Math.abs(da), Math.abs(db)) < 0.9;
      if (!crosses) continue;
      if (c && segDist(c, a, b) > r + l.radius + 1.5) continue;
      const k2 = l.hp / l.maxHp;
      if (k2 < bk) { bk = k2; best = l; }
    }
    if (best) {
      if (best.hp < best.maxHp * 0.5) { this._destroyLimb(best, plane, owner); return; }
      this._hurtLimb(best, 40, owner, plane);
    }
    super.onCut(plane, owner, hit);
  }

  // ------------------------------------------------------------------ animation
  _stompSolve() {
    const a = this.attack;
    if (!a || a.kind !== 'stomp' || !a.leg || !a.leg.limb.alive || !this.alive) return;
    const T = a.t, l = a.leg, rig = this.rig;
    let k, lift;
    if (T < a.wind) { k = ease(T / a.wind) * 0.65; lift = Math.sin(Math.min(1, T / a.wind) * Math.PI * 0.5) * 3.2; }
    else if (T < a.wind + a.hit) { const u = (T - a.wind) / a.hit; k = 0.65 + 0.35 * u; lift = 3.2 * (1 - u * u); }
    else { k = 1; lift = 0; }
    _v.lerpVectors(a.from, a.point, k); _v.y += lift + 0.42;
    const s = Math.sin(this.yaw), c = Math.cos(this.yaw);
    _pole.set(-s * 1 + c * 0.15 * Math.sign(l.hx), 0.3, -c * 1 - s * 0.15 * Math.sign(l.hx)).normalize();
    _fq.setFromAxisAngle(_Y, this.yaw);
    rig.solveLimb(l.upper, l.lower, l.foot, l.hip.wp, _v, _pole, l.a, l.b, _fq);
  }

  animate(dt) {
    const g = this.gait, t = this.age, tg = this.target, a = this.attack;
    const breath = Math.sin(t * 0.9);
    // attack envelopes
    let wind = 0, strike = 0, kind = a ? a.kind : null;
    if (a) {
      if (a.t < a.wind) wind = ease(a.t / a.wind);
      else if (a.t < a.wind + a.hit) { const k = ease((a.t - a.wind) / a.hit); wind = 1 - k; strike = k; }
      else strike = 1 - ease((a.t - a.wind - a.hit) / a.rec);
    }
    const kneelT = this.kneelTarget || 0;
    this.kneel = damp(this.kneel, kneelT, 1.5, dt);
    this.forward(_f);
    const fl = this.flinch, flF = fl.x * _f.x + fl.z * _f.z;
    // body
    // no legs left in the gait: it crawls on its knees (kneel drives the pelvis down, no step spread / sway)
    const legless = g.legs.length === 0;
    const spread = legless ? 0 : g.spread, sway = legless ? 0 : g.sway;
    this.pelvis.pos.y = 5.2 - 0.35 * spread - 2.1 * Math.min(1, this.kneel) - 1.3 * Math.max(0, this.kneel - 1) + 0.04 * breath - (kind === 'slam' ? 0.6 * strike : 0);
    this.pelvis.pos.x = sway * 0.25; this.pelvis.rz = sway * 0.04 + (this.cores.legL.alive !== this.cores.legR.alive ? (this.cores.legL.alive ? 0.12 : -0.12) * Math.min(1, this.kneel) : 0);
    let spineRx = -0.28 - 0.25 * Math.min(1, this.kneel) - flF * 0.12;
    let chestRy = 0, chestRx = -0.05 + 0.03 * breath, headRx = 0.35;
    if (kind === 'sweep') { chestRy = a.side * (0.55 * wind - 0.75 * strike); spineRx += -0.25 * (wind + strike); }
    else if (kind === 'throw') { spineRx += -0.55 * wind * (1 - wind) * 4 * 0.5 + 0.2 * wind - 0.3 * strike; chestRy = -a.side * 0.3 * wind; }
    else if (kind === 'slam') { spineRx += 0.3 * wind - 0.8 * strike; }
    else if (kind === 'stomp') { spineRx += 0.12 * wind - 0.15 * strike; }
    else if (kind === 'summon' || kind === 'roar') { spineRx += 0.35 * wind; headRx = 0.35 - 0.8 * wind; chestRx -= 0.1 * wind; }
    this.spine.rx = spineRx; this.chest.ry = chestRy; this.chest.rx = chestRx;
    // head tracking
    let hy = 0, hp = 0;
    if (tg) {
      const dx = tg.position.x - this.position.x, dz = tg.position.z - this.position.z;
      hy = clamp(wrapPI(Math.atan2(-dx, -dz) - this.yaw), -0.8, 0.8) - chestRy;
      hp = clamp(Math.atan2((tg.center ? tg.center.y : tg.position.y + 1) - this.headB.wp.y, Math.hypot(dx, dz) + 1), -0.6, 0.3);
    }
    this.headYaw = damp(this.headYaw, hy, 3, dt); this.headPitch = damp(this.headPitch, hp, 3, dt);
    this.headB.ry = this.headYaw * 0.8; this.headB.rx = headRx + this.headPitch;
    // arms: heavy counter-swing, knuckles near the ground; attack overlays
    const L = this.legs[0], Rr = this.legs[1];
    const dl = legless ? 0 : (L.cur.x - Rr.cur.x) * _f.x + (L.cur.z - Rr.cur.z) * _f.z;
    this.swing = damp(this.swing, clamp(dl / 2.6, -1, 1), 4, dt);
    for (const arm of this.arms) {
      const s = arm.s;
      let rx = 0.28 - spineRx * 0.8 + this.swing * 0.25 * s + 0.02 * breath, rz = s * 0.12, ry = 0, el = 0.35;
      if (this.kneel > 0.5) { rx += 0.35; el += 0.2; }             // crawling: arms reach forward to the ground
      if (kind === 'sweep' && s === a.side) {
        rz = s * (0.12 + 1.15 * wind - 1.45 * strike); rx = lerp(rx, 0.25, wind) + 0.55 * strike; el = 0.15; ry = -s * 0.5 * strike;
      } else if (kind === 'throw' && s === a.side) {
        rx = lerp(rx, 0.9, Math.min(1, wind * 2)) + 2.2 * Math.max(0, wind * 2 - 1) - 1.4 * strike; el = 0.5 + 0.6 * wind - 0.5 * strike; rz = s * 0.25;
      } else if (kind === 'slam') {
        rx = lerp(rx, 2.9, wind) - 2.1 * strike; el = 0.25 + 0.4 * wind; rz = s * (0.12 + 0.15 * wind);
      } else if (kind === 'summon' || kind === 'roar') {
        rz = s * (0.12 + 1.0 * wind); rx = lerp(rx, 0.6, wind); el = 0.6 * wind + 0.2;
      }
      arm.sh.rx = rx; arm.sh.rz = rz; arm.sh.ry = ry; arm.el.rx = el;
    }
    // glow: breathing cracks, flare on wind-ups
    this.rig.setGlowLevel((this.phase > 1 ? 1.35 : 1) * (1 + 1.2 * wind + 0.15 * breath));
    this.eyes[0].glow = this.eyes[1].glow = 2.4 + 2 * wind;
  }

  // ------------------------------------------------------------------ death: long collapse, then rubble
  onDeath(source, type) {
    const g = this.game;
    if (this.attack) { for (const tl of this.attack.tel) tl?.kill?.(); this.attack = null; }
    this.boss.hp = 0;
    if (!this._ended) { this._ended = true; g.events?.emit?.('boss:end', { actor: this, boss: this.boss, killer: source }); }
    g.audio?.play?.('boss_roar', this.center, { volume: 1.2, pitch: 0.4 });
    // the mode usually frames the decisive moment; outside a boss mode do it here
    const m = g.modes?.current;
    if (!m || typeof m._bossDown !== 'function') g.slowMo?.(1.4, 0.3);
  }

  _shatter(plane, owner, burst) {
    if (this._shattered) return;
    if (this.collapse < 0) {                   // start the collapse; rubble comes at its end
      this.collapse = 0; this._cutPending = 0;
      if (plane) this._finalPlane = plane.clone();
      this._finalOwner = owner;
      return;
    }
    return super._shatter(plane || this._finalPlane, owner || this._finalOwner, burst ?? 1.1);
  }

  updateDead(dt) {
    if (this.collapse >= 0 && !this._shattered) {
      const D = 3.0;
      this.collapse += dt;
      const k = ease(this.collapse / D);
      this.pelvis.pos.y = lerp(this.pelvis.pos.y, 1.6, Math.min(1, dt * 1.6));
      this.spine.rx = lerp(-0.3, -1.05, k); this.chest.rx = lerp(0, -0.35, k);
      this.headB.rx = lerp(0.35, 0.9, k);
      for (const arm of this.arms) { arm.sh.rz = arm.s * lerp(0.12, 0.7, k); arm.sh.rx = lerp(0.3, 1.2, k); arm.el.rx = lerp(0.3, 0.1, k); }
      this.rig.setGlowLevel(Math.max(0.05, 1 - k) * (1 + 0.6 * Math.sin(this.collapse * 18) * (1 - k)));
      this.rig.update(dt);
      if (Math.random() < dt * 6) { _v.copy(this.center); _v.x += (Math.random() - 0.5) * 4; _v.y += (Math.random() - 0.5) * 5; _v.z += (Math.random() - 0.5) * 4; this.game.particles?.burst?.('stoneChips', _v, 0.6); }
      // the rubble comes off over the last RUBBLE_T s (a few chunks per frame) instead of ~116 hulls in one frame
      if (this.collapse >= D - RUBBLE_T && this.collapse < D) this._rubbleStep(dt, D - this.collapse);
      if (this.collapse >= D) {
        this.game.audio?.play?.('boss_stomp', this.position, { volume: 1.4, pitch: 0.5 });
        this.game.particles?.burst?.('dustPuff', this.position, 3);
        this.game.vfx?.ring?.(this.position, null, { color: 0xd8c0a0, radius: 14, life: 0.9, width: 0.8 });
        this.lastHitDir.set(0, 0, 0);
        this._shatter(this._finalPlane, this._finalOwner, 1.1);
        this.deadT = 0;
      }
      return false;
    }
    return super.updateDead(dt);
  }

  /** Staggered death rubble: detach the largest remaining stone chunks first; tiny ones turn into stone chips. */
  _rubbleStep(dt, left) {
    const rig = this.rig, g = this.game, S = this.scale;
    if (!this._rubble) {
      this._removeBody();                     // the capsule and part colliders would shove the fresh pieces apart
      while (rig.parts.length) rig.removePart(rig.parts[rig.parts.length - 1]);
      this._rubble = rig.chunks.filter((c) => c.alive && c.layer === 0).sort((a, b) => b.entry.radius * b.s - a.entry.radius * a.s);
      this._rubbleI = 0;
    }
    const list = this._rubble, rem = list.length - this._rubbleI;
    if (rem <= 0) return;
    const n = Math.min(rem, RUBBLE_MAX, Math.max(RUBBLE_MIN, Math.ceil(rem * dt / Math.max(dt, left))));
    const plane = this._finalPlane, owner = this._finalOwner || null;
    for (let i = 0; i < n; i++) {
      const c = list[this._rubbleI++];
      if (!c.alive) continue;
      if (c.entry.radius * c.s * S < RUBBLE_TINY) {      // pebbles: particles, no rigid body
        g.particles?.burst?.('stoneChips', c.sp, 0.35);
        if (c.inst >= 0) rig.r.release(c.layer, c.inst);
        c.inst = -1; c.alive = false;
        continue;
      }
      _lin.subVectors(c.sp, this.center);
      const d = _lin.length() || 1;
      _lin.multiplyScalar((1.1 * (0.5 + Math.random() * 0.7)) / d);
      _lin.y += 0.8 + Math.random() * 1.2;
      if (plane) _lin.addScaledVector(plane.normal, (plane.distanceToPoint(c.sp) >= 0 ? 1 : -1) * 1.6);
      _ang.x = (Math.random() - 0.5) * 6; _ang.y = (Math.random() - 0.5) * 6; _ang.z = (Math.random() - 0.5) * 6;
      const p = rig.detach(c, _lin, _ang, owner);
      if (p && plane && g.pieces?.slicePiece && p.alive && Math.abs(plane.distanceToPoint(p.position)) <= (p.radius || 1) * 0.8) {
        try { g.pieces.slicePiece(p, plane, { owner, separation: 1.8 }); } catch (e) { g.reportError('colossus.slice', e); }
      }
    }
    rig.dirty = true;
  }

  dispose() {
    if (this.attack) { for (const tl of this.attack.tel) tl?.kill?.(); this.attack = null; }
    if (!this._ended) { this._ended = true; this.game.events?.emit?.('boss:end', { actor: this, boss: this.boss }); }
    super.dispose();
  }
}

/** Distance from point p to segment ab. */
export function segDist(p, a, b) {
  const abx = b.x - a.x, aby = b.y - a.y, abz = b.z - a.z;
  const l2 = abx * abx + aby * aby + abz * abz;
  let t = l2 > 1e-9 ? ((p.x - a.x) * abx + (p.y - a.y) * aby + (p.z - a.z) * abz) / l2 : 0;
  t = t < 0 ? 0 : t > 1 ? 1 : t;
  const x = a.x + abx * t - p.x, y = a.y + aby * t - p.y, z = a.z + abz * t - p.z;
  return Math.sqrt(x * x + y * y + z * z);
}
