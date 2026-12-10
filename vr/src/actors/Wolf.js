// Spirit wolf 霊狼 (summoned ally, 0.85 m at the shoulder, 1.5 m nose to rump): a lean quadruped sculpted from ~40
// compound chunks: wedge skull with brow ridges and cheek ruffs, hinged jaw with fangs and premolars, pricked ears,
// a thick neck ruff of overlapping fur shards, a dark glowing chest core behind pale rib bars, tucked loin, broad
// haunches, four legs (upper / lower / pastern / paw with toes and claws), a bushy four-segment tail, glowing eyes
// and rune studs along the spine.
//
// Movement is a real quadruped cycle (QuadGait below): lateral-sequence walk, diagonal trot and a rotary gallop with
// a suspension phase and spine flex; paws are planted in the world during stance and fold under the wrist / hock in
// the swing. The head tracks the target, ears and tail react.
// AI: follows its summoner (heel slot), hunts the nearest hostile it can reach, circles it, then crouches with a
// snarl (telegraph: bared teeth, flattened ears, flaring runes) and pounces: bite = 9 cut damage, the victim is
// slowed for 1 s. Hops over low obstacles. Crumbles into its chunks on death / when its 60 s run out.
import * as THREE from 'three';
import { Actor, Q_STATIC } from './Actor.js';
import { gen } from './chunks.js';
import { MAT, GLOW } from './ChunkRender.js';
import { loft, sheet, part, place, mirrorParts, toY, fan } from './parts.js';
import { clamp, damp, lerp, smoothstep, wrapPI } from '../core/math.js';

const H = Math.PI / 2, TAU = Math.PI * 2;
const CROUCH = 0.3, LUNGE = 0.26, RECOVER = 0.2;
const FUR = 0xcfd8e4, UNDER = 0x8494ab, CORE = 0x1d2634, BONE = 0xeef1f5, IVORY = 0xf6f0de, CLAW = 0x262a33;
const BODY_Y = 0.77;
const _v = new THREE.Vector3(), _a = new THREE.Vector3(), _f = new THREE.Vector3(), _d = new THREE.Vector3();
const ease = (t) => { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); };
const BITE_SLOW = { duration: 1, motion: { speedScale: 0.55 }, color: null };

// ------------------------------------------------------------------ quadruped gait
const WALK = [0.25, 0.75, 0, 0.5], TROT = [0.5, 1, 0, 0.5], GALLOP = [0.5, 0.63, 0, 0.13];   // phase offsets FL FR HL HR
const _home = new THREE.Vector3(), _K = new THREE.Vector3(), _P = new THREE.Vector3(), _pole = new THREE.Vector3(), _dir = new THREE.Vector3(), _fw = new THREE.Vector3();
const _yq = new THREE.Quaternion(), _pq = new THREE.Quaternion(), _X = new THREE.Vector3(1, 0, 0), _Y = new THREE.Vector3(0, 1, 0);

/**
 * Phase-driven quadruped gait with world-planted paws and three-segment legs.
 *   legs (order FL FR HL HR): [{ hip: Bone (joint on the body), upper, lower, foot (wrist / hock), meta, paw: Bones
 *          (made manual), a, b (upper / lower length), m (pastern length), hx, hz (paw home in root space), side: ±1,
 *          front: bool, tilt (rest lean of the pastern, rad), fold (extra lean while the paw is in the air) }]
 * Reads actor.position / yaw / velocity / grounded; exposes phase (0..1), wTrot, wGallop, move, air (0..1 blends).
 */
export class QuadGait {
  constructor(actor, rig, legs, o = {}) {
    this.actor = actor; this.rig = rig; this.legs = legs;
    this.phase = Math.random(); this.wTrot = 0; this.wGallop = 0; this.move = 0; this.air = 0; this.airT = 0;
    this.lift = o.lift ?? 0.1; this.pawY = o.pawY ?? 0.05; this.onStep = o.onStep || null;
    this.spread = 0; this.sway = 0;
    for (const l of legs) {
      l.upper.manual = l.lower.manual = l.foot.manual = l.meta.manual = l.paw.manual = true;
      l.plant = new THREE.Vector3(); l.from = new THREE.Vector3(); l.to = new THREE.Vector3(); l.cur = new THREE.Vector3();
      l.swing = false; l.timed = false; l.s = 0; l.flex = 0; l.init = false;
    }
    rig.solvers.push((dt) => this.solve(dt));
  }

  _home(l, lead, out) {
    const a = this.actor, S = this.rig.scale, s = Math.sin(a.yaw), c = Math.cos(a.yaw);
    out.set(a.position.x + (l.hx * c + l.hz * s) * S + a.velocity.x * lead, 0, a.position.z + (-l.hx * s + l.hz * c) * S + a.velocity.z * lead);
    out.y = a.groundAt(out.x, out.z);
    return out;
  }

  _land(l, speed) {
    l.swing = false; l.timed = false; l.s = 0; l.flex = 0;
    l.plant.copy(l.to); l.plant.y = this.actor.groundAt(l.plant.x, l.plant.z); l.cur.copy(l.plant);
    if (this.onStep) this.onStep(l, speed);
  }

  /** Snap every paw to its home (spawn / teleport / landing). */
  reset() { for (const l of this.legs) { this._home(l, 0.02, l.plant); l.cur.copy(l.plant); l.swing = false; l.timed = false; l.s = 0; l.flex = 0; l.init = true; } }

  solve(dt) {
    const a = this.actor, rig = this.rig, S = rig.scale, legs = this.legs;
    const v = Math.hypot(a.velocity.x, a.velocity.z);
    // airborne (pounce, hop, fall): legs leave the ground and reach / trail
    this.airT = a.grounded || a.rising > 0 || a.def.flying ? 0 : this.airT + dt;
    const inAir = this.airT > 0.05;
    if (!inAir && this._wasAir) this.reset();
    this._wasAir = inAir;
    this.air = damp(this.air, inAir ? 1 : 0, inAir ? 12 : 24, dt);
    const moving = v > 0.35 * S && !inAir;
    this.move = damp(this.move, moving ? 1 : 0, 10, dt);
    const wT = this.wTrot = smoothstep(1.5, 2.6, v / S), wG = this.wGallop = smoothstep(4.0, 5.4, v / S);
    const f = clamp(1.4 + 0.3 * v / S, 1.4, 3.4);
    if (moving) { this.phase += f * dt; this.phase -= Math.floor(this.phase); }
    const duty = lerp(lerp(0.64, 0.5, wT), 0.34, wG), stance = duty / f, swingDur = (1 - duty) / f;
    let nSwing = 0;
    for (let i = 0; i < legs.length; i++) if (legs[i].swing) nSwing++;
    for (let i = 0; i < legs.length; i++) {
      const l = legs[i];
      if (!l.init) { this._home(l, 0, l.plant); l.cur.copy(l.plant); l.init = true; }
      if (moving) {
        let p = this.phase + lerp(lerp(WALK[i], TROT[i], wT), GALLOP[i], wG); p -= Math.floor(p);
        if (!l.swing && p >= duty) { l.swing = true; l.timed = false; l.from.copy(l.cur); l.s = 0; }
        else if (l.swing && !l.timed && p < duty) this._land(l, v);
        if (l.swing && !l.timed) l.s = (p - duty) / (1 - duty);
      } else if (l.swing) l.timed = true;                       // stopped mid-stride: finish the step on its own clock
      else if (nSwing === 0 && !inAir) {                        // standing: shuffle a paw that is off its home
        this._home(l, 0, _home);
        if (Math.hypot(_home.x - l.plant.x, _home.z - l.plant.z) > 0.12 * S) { l.swing = true; l.timed = true; l.s = 0; l.from.copy(l.cur); nSwing++; }
      }
      if (l.swing && l.timed) { l.s += dt / 0.17; if (l.s >= 1) { this._home(l, 0, l.to); this._land(l, v); } }
      if (l.swing) {
        const s = l.s, e = s * s * (3 - 2 * s);
        this._home(l, moving && !l.timed ? (1 - s) * swingDur + stance * 0.5 : 0, l.to);
        l.cur.lerpVectors(l.from, l.to, e);
        l.flex = Math.sin(Math.PI * s);
        l.cur.y += l.flex * this.lift * S * (0.55 + 0.25 * wT + 0.75 * wG);
      } else { l.plant.y = a.groundAt(l.plant.x, l.plant.z); l.cur.copy(l.plant); l.flex = 0; }
    }
    // ---- IK: hip -> wrist / hock (two bones), then pastern and paw
    const sy = Math.sin(a.yaw), cy = Math.cos(a.yaw), air = this.air;
    const sink = rig.root.wp.y - a.position.y;                  // <= 0 while rising out of the ground
    _yq.setFromAxisAngle(_Y, a.yaw);
    _fw.set(-sy, 0, -cy);
    for (let i = 0; i < legs.length; i++) {
      const l = legs[i];
      _P.copy(l.cur);
      if (air > 0.01) {                                         // airborne pose: fronts reach forward, hinds trail
        const az = l.hz + (l.front ? -0.2 : 0.3), ay = l.front ? 0.3 : 0.24;
        _home.set(a.position.x + (l.hx * cy + az * sy) * S, a.position.y + ay * S, a.position.z + (-l.hx * sy + az * cy) * S);
        _P.lerp(_home, air);
      }
      _P.y += this.pawY * S + sink;
      const fold = Math.max(l.flex, air * 0.75);
      const th = l.tilt - l.fold * fold, m = l.m * S, bz = Math.sin(th) * m;
      _K.set(_P.x + sy * bz, _P.y + Math.cos(th) * m, _P.z + cy * bz);
      const out = 0.16 * l.side, pz = l.front ? 1 : -1;         // elbows point back, stifles forward
      _pole.set(out * cy + pz * sy, 0.05, -out * sy + pz * cy).normalize();
      rig.solveLimb(l.upper, l.lower, l.foot, l.hip.wp, _K, _pole, l.a, l.b, null);
      _K.copy(l.foot.wp);                                       // (the IK clamps over-long reaches)
      _dir.subVectors(_P, _K);
      if (_dir.lengthSq() < 1e-8) _dir.set(0, -1, 0); else _dir.normalize();
      _P.copy(_K).addScaledVector(_dir, m);
      l.meta.wp.copy(_K);
      rig._aim(l.meta.wq, _dir, _fw);
      l.paw.wp.copy(_P);
      l.paw.wq.copy(_yq);
      if (fold > 0.01) l.paw.wq.multiply(_pq.setFromAxisAngle(_X, -0.95 * fold));
    }
  }
}

// ------------------------------------------------------------------ the wolf
export class Wolf extends Actor {
  static def = {
    ...Actor.def, name: '霊狼', hp: 34, radius: 0.36, height: 0.98, mass: 60, speed: 7, accel: 16, turn: 8.5, team: 'player',
    glow: 0x8fd4ff, thinkHz: 10, sight: 42, rise: 0.75, aim: 0.62, hitBurst: 'magicSparkle', bite: 9,
  };

  constructor(sys, type, pos, opts = {}) { super(sys, type, pos, { life: 60, ...opts }); }

  static prepare(lib) {
    let seed = 300;
    const F = { round: 0.55, rough: 0.035, soft: 0.6 };                       // soft fur-covered masses
    const SH = { detail: 1, round: 0.2, rough: 0.02, soft: 0.4 };             // fur shards
    const tuft = (len, r, at, dir, o) => part(gen.shard(len, r, { sides: 3, jitter: 0.12, seed: seed++ }), at, toY(dir[0], dir[1], dir[2]), { ...SH, ...o });
    const fang = (len, r, at, rot, lean = 0) => part(gen.shard(len, r, { sides: 4, jitter: 0.05, lean, seed: seed++ }), at, rot, { detail: 0, round: 0.1, rough: 0.005, soft: 0.5 });
    const yup = (pts) => place(pts, null, [-H, 0, 0]);                        // loft +Z (back) -> chunk +Y (fur grain runs along Y)

    // ---- head: cranium + muzzle + nose + brow ridges + cheek ruffs (origin = skull base, forward -Z)
    const head = [
      part(loft([{ z: 0.035, y: 0.02, w: 0.068, h: 0.064 }, { z: -0.05, y: 0.03, w: 0.094, h: 0.08 }, { z: -0.14, y: 0.018, w: 0.078, h: 0.062 }], { seed: 301, capF: 0.022 }), null, null, { detail: 2 }),
      part(loft([{ z: -0.1, y: -0.004, w: 0.056, h: 0.048, pow: 2.6 }, { z: -0.22, y: -0.014, w: 0.044, h: 0.039, pow: 2.6 }, { z: -0.31, y: -0.022, w: 0.032, h: 0.03, pow: 2.6 }], { seed: 302, capB: 0.014 })),
      part(gen.boulder(0.024, 0.019, 0.022, { n: 10, jitter: 0.06, seed: 303 }), [0, -0.012, -0.325], null, { shade: 0.3, rough: 0.015 }),
    ];
    for (const s of [-1, 1]) {
      head.push(part(gen.slab(0.074, 0.024, 0.06, { bevel: 0.4, seed: 304 }), [0.05 * s, 0.078, -0.128], [0.3, -0.42 * s, -0.42 * s], { round: 0.6 }));   // brow ridge
      head.push(part(gen.boulder(0.03, 0.036, 0.05, { n: 10, seed: 306 }), [0.07 * s, -0.012, -0.075], null, {}));                                        // cheek (jaw muscle)
      head.push(tuft(0.15, 0.034, [0.082 * s, -0.005, -0.045], [0.55 * s, -0.3, 0.78]));
      head.push(tuft(0.12, 0.03, [0.075 * s, -0.04, -0.03], [0.4 * s, -0.62, 0.68]));
      head.push(tuft(0.1, 0.028, [0.06 * s, 0.055, 0.01], [0.35 * s, 0.25, 0.9]));
    }
    lib.defineCompound('wf.head', head, F);
    // upper teeth (fangs, premolars, incisors) and lower teeth: trims without a hull
    const tu = [], tl = [];
    for (const s of [-1, 1]) {
      tu.push(fang(0.058, 0.0125, [0.027 * s, -0.04, -0.284], [Math.PI, 0, 0.1 * s], 0.12));
      for (let i = 0; i < 3; i++) tu.push(fang(0.022 - i * 0.002, 0.0095, [(0.036 + i * 0.006) * s, -0.045 + i * 0.002, -0.235 + i * 0.038], [Math.PI, 0, 0]));
      for (let i = 0; i < 2; i++) tu.push(fang(0.014, 0.006, [(0.007 + i * 0.012) * s, -0.045, -0.318 + i * 0.006], [Math.PI, 0, 0]));
      tl.push(fang(0.046, 0.011, [0.021 * s, 0.008, -0.222], [0, 0, -0.08 * s], -0.1));
      for (let i = 0; i < 3; i++) tl.push(fang(0.018, 0.0085, [(0.03 + i * 0.006) * s, 0.012, -0.175 + i * 0.036], null));
      tl.push(fang(0.011, 0.005, [0.008 * s, 0.01, -0.246], null));
    }
    lib.defineCompound('wf.teethU', tu, { hull: false });
    lib.defineCompound('wf.teethL', tl, { hull: false });
    // lower jaw (origin = hinge)
    lib.defineCompound('wf.jaw', [
      part(loft([{ z: 0.03, y: -0.004, w: 0.058, h: 0.028, pow: 2.4 }, { z: -0.11, y: -0.008, w: 0.044, h: 0.022, pow: 2.4 }, { z: -0.245, y: -0.004, w: 0.026, h: 0.017, pow: 2.4 }], { seed: 310, capB: 0.01 })),
      tuft(0.09, 0.026, [0, -0.022, -0.07], [0, -0.6, 0.8]),
      tuft(0.07, 0.022, [0, -0.02, -0.15], [0, -0.7, 0.7]),
    ], F);
    // ears (origin = ear base, tip +Y): cupped outer shell + darker inner fold
    const ear = [
      part(sheet([[-0.04, -0.01], [0.036, -0.01], [0.03, 0.06], [0.012, 0.135], [-0.006, 0.13], [-0.034, 0.05]], 0.02, { bow: -0.012, edge: 0.5 }), null, null, { round: 0.5, rough: 0.02, soft: 0.5 }),
      part(sheet([[-0.024, 0], [0.022, 0], [0.008, 0.1], [-0.004, 0.096]], 0.008), [0, 0.006, -0.011], null, { shade: 0.42, round: 0.3, rough: 0.01 }),
    ];
    lib.defineCompound('wf.earR', ear, F);
    lib.defineCompound('wf.earL', mirrorParts(ear), F);

    // ---- neck segments with the ruff (chunk frame: +Y = toward the body, so the fur grain runs along the shards)
    const ruff = (n, len, r, rx, ry, y0, k, lean) => fan(n, (i) => {
      const a = -0.5 + (i / (n - 1)) * (Math.PI + 1);                          // from under one cheek over the top to the other
      const c = Math.cos(a), sn = Math.sin(a), big = 1 + 0.25 * Math.sin(i * 2.1);
      return tuft(len * big, r * big, [c * rx, y0 + (i % 2) * 0.03, sn * ry * -1], [c * k, 1, -sn * k + lean]);
    });
    lib.defineCompound('wf.neck1', [
      part(yup(loft([{ z: -0.2, y: 0, w: 0.074, h: 0.088 }, { z: -0.08, y: -0.006, w: 0.088, h: 0.108 }, { z: 0.06, y: -0.02, w: 0.1, h: 0.125 }], { seed: 320 })), null, null, {}),
      ...ruff(8, 0.21, 0.05, 0.075, 0.09, 0.02, 0.4, 0),
      ...ruff(7, 0.17, 0.044, 0.07, 0.085, 0.11, 0.34, 0),
    ], F);
    lib.defineCompound('wf.neck2', [
      part(yup(loft([{ z: -0.19, y: 0, w: 0.062, h: 0.07 }, { z: -0.08, y: 0, w: 0.068, h: 0.08 }, { z: 0.04, y: 0, w: 0.074, h: 0.09 }], { seed: 330 })), null, null, {}),
      ...ruff(7, 0.16, 0.04, 0.062, 0.072, 0.03, 0.42, 0),
      ...ruff(6, 0.13, 0.034, 0.058, 0.066, 0.11, 0.36, 0),
    ], F);
    // bib of fur under the throat / over the brisket (+Y = down the chest)
    lib.defineCompound('wf.mane', [
      tuft(0.2, 0.05, [0, 0, 0], [0, 1, 0.12]), tuft(0.17, 0.044, [-0.05, 0.02, 0.02], [-0.3, 1, 0.2]), tuft(0.17, 0.044, [0.05, 0.02, 0.02], [0.3, 1, 0.2]),
      tuft(0.14, 0.04, [-0.085, 0.05, 0.05], [-0.5, 1, 0.3]), tuft(0.14, 0.04, [0.085, 0.05, 0.05], [0.5, 1, 0.3]), tuft(0.15, 0.04, [0, 0.09, 0.03], [0, 1, 0.3]),
    ], F);

    // ---- trunk
    lib.defineCompound('wf.chest', [
      part(loft([{ z: 0.12, y: -0.1, w: 0.118, h: 0.14 }, { z: -0.08, y: -0.135, w: 0.148, h: 0.2, bot: 1.05 }, { z: -0.28, y: -0.14, w: 0.128, h: 0.19 }, { z: -0.4, y: -0.11, w: 0.074, h: 0.12 }], { seed: 340 }), null, null, { detail: 2 }),
    ], { ...F, rough: 0.05 });
    // rib bars on one side: four bowed bars raked back, standing a little proud of the chest core
    const ribs = fan(4, (i, t) => part(gen.prism(0.27 - 0.03 * Math.abs(i - 1.2), 0.021, 0.013, { sides: 5, rings: 4, bend: 0.2, jitter: 0.06, cap: 0.3, seed: 350 + i }),
      [0.062 - 0.01 * t, 0.045 - 0.012 * i, -0.33 + i * 0.105], [0.3, H, 0], { round: 0.4, rough: 0.02, soft: 0.6 }));
    ribs.push(part(gen.boulder(0.05, 0.1, 0.08, { n: 12, seed: 356 }), [0.118, -0.03, -0.345], [0, 0, -0.18], { round: 0.6, rough: 0.03 }));   // shoulder blade
    lib.defineCompound('wf.ribsR', ribs, {});
    lib.defineCompound('wf.ribsL', mirrorParts(ribs), {});
    // fur along the back (+Y = toward the tail): hackles over the withers, a ridge over the loin
    lib.defineCompound('wf.withers', [
      tuft(0.2, 0.05, [0, -0.02, 0], [0, 1, -0.55]), tuft(0.19, 0.048, [0, 0.09, -0.01], [0, 1, -0.5]), tuft(0.17, 0.044, [0, 0.19, 0], [0, 1, -0.42]),
      tuft(0.15, 0.04, [-0.06, 0.03, 0.02], [-0.3, 1, -0.3]), tuft(0.15, 0.04, [0.06, 0.03, 0.02], [0.3, 1, -0.3]),
      tuft(0.14, 0.038, [-0.065, 0.15, 0.03], [-0.25, 1, -0.25]), tuft(0.14, 0.038, [0.065, 0.15, 0.03], [0.25, 1, -0.25]),
    ], F);
    lib.defineCompound('wf.backfur', [
      tuft(0.15, 0.04, [0, 0, 0], [0, 1, -0.38]), tuft(0.14, 0.038, [0, 0.1, 0], [0, 1, -0.34]), tuft(0.13, 0.036, [0, 0.2, 0], [0, 1, -0.3]),
      tuft(0.12, 0.034, [-0.075, 0.06, 0.07], [-0.5, 1, 0.1]), tuft(0.12, 0.034, [0.075, 0.06, 0.07], [0.5, 1, 0.1]),
    ], F);
    lib.defineCompound('wf.loin', [
      part(loft([{ z: 0.17, y: -0.08, w: 0.1, h: 0.115 }, { z: 0, y: -0.078, w: 0.096, h: 0.108 }, { z: -0.2, y: -0.095, w: 0.112, h: 0.135 }], { seed: 360 })),
    ], F);
    lib.defineCompound('wf.rump', [
      part(loft([{ z: 0.21, y: -0.02, w: 0.05, h: 0.06 }, { z: 0.08, y: -0.055, w: 0.108, h: 0.115 }, { z: -0.09, y: -0.075, w: 0.112, h: 0.12 }], { seed: 365, capF: 0.02 })),
    ], F);

    // ---- tail: four bushy segments (+Y = toward the tip) and a tip
    const brush = (r, len) => [
      part(gen.boulder(r, len * 0.62, r, { n: 12, jitter: 0.1, seed: seed++ }), [0, len * 0.5, 0], null, {}),
      ...fan(5, (i) => { const a = i * 1.257 + 0.4; return tuft(len * 0.95, r * 0.62, [Math.cos(a) * r * 0.62, len * 0.22, Math.sin(a) * r * 0.62], [Math.cos(a) * 0.32, 1, Math.sin(a) * 0.32]); }),
    ];
    lib.defineCompound('wf.tail', brush(0.062, 0.2), F);
    lib.defineCompound('wf.tailtip', [tuft(0.2, 0.05, [0, 0, 0], [0, 1, 0]), tuft(0.15, 0.04, [0.02, -0.01, 0.015], [0.2, 1, 0.12]), tuft(0.15, 0.04, [-0.02, -0.01, -0.01], [-0.2, 1, -0.1])], F);

    // ---- legs (bone -Y runs down the segment; -Z = toward the elbow (front legs) / the stifle (hind legs))
    lib.defineCompound('wf.uparm', [
      part(gen.prism(0.25, 0.07, 0.046, { sides: 6, rings: 3, bulge: 0.14, oval: 1.35, seed: 371 })),
      tuft(0.1, 0.028, [0, -0.19, -0.045], [0, -0.55, -0.85]),
    ], F);
    lib.defineCompound('wf.forearm', [
      part(gen.prism(0.3, 0.043, 0.03, { sides: 6, rings: 3, bulge: 0.06, oval: 1.15, seed: 373 })),
      tuft(0.1, 0.022, [0, -0.04, -0.03], [0, -0.8, -0.6]), tuft(0.085, 0.02, [0, -0.13, -0.028], [0, -0.85, -0.5]),
    ], F);
    lib.define('wf.metaF', gen.prism(0.105, 0.03, 0.034, { sides: 6, rings: 2, seed: 376 }), F);
    lib.defineCompound('wf.thigh', [
      part(gen.prism(0.3, 0.09, 0.05, { sides: 6, rings: 3, bulge: 0.2, oval: 1.6, seed: 378 })),
      tuft(0.14, 0.036, [0, -0.07, 0.1], [0, -0.6, 0.8]), tuft(0.12, 0.032, [0, -0.16, 0.075], [0, -0.7, 0.7]),
    ], F);
    lib.define('wf.shank', gen.prism(0.31, 0.05, 0.028, { sides: 6, rings: 3, bulge: 0.08, oval: 1.3, seed: 381 }), F);
    lib.defineCompound('wf.metaH', [
      part(gen.prism(0.19, 0.027, 0.031, { sides: 6, rings: 2, seed: 383 })),
      tuft(0.065, 0.02, [0, 0.005, 0.012], [0, 0.35, 1]),
    ], F);
    // paw (origin = joint above the heel pad, toes toward -Z, sole 0.05 below) and its claws
    const paw = [part(gen.boulder(0.038, 0.027, 0.046, { n: 12, flat: 0.35, seed: 385 }), [0, -0.024, -0.022])], claws = [];
    for (const [x, z, yaw] of [[-0.034, -0.062, 0.4], [-0.0125, -0.08, 0.1], [0.0125, -0.08, -0.1], [0.034, -0.062, -0.4]]) {
      paw.push(part(gen.boulder(0.0135, 0.016, 0.027, { n: 10, flat: 0.3, seed: seed++ }), [x, -0.033, z], [0, yaw, 0], { rough: 0.02 }));
      claws.push(fang(0.03, 0.0065, [x - Math.sin(yaw) * 0.022, -0.03, z - Math.cos(yaw) * 0.022], toY(-Math.sin(yaw) * 0.8, -0.5, -Math.cos(yaw) * 0.8)));
    }
    lib.defineCompound('wf.paw', paw, F);
    lib.defineCompound('wf.claws', claws, { hull: false });
  }

  build() {
    const rig = this.rig, R = rig.root, gc = rig.glowColor.getHex();
    const T = (base, k = 1) => new THREE.Color(base).multiplyScalar(k * (0.94 + Math.random() * 0.12));
    const fur = (k = 1, o = {}) => ({ tint: T(FUR, k), mat: MAT.STRAW, glow: 0, piece: 'stone', ...o });
    const hide = (k = 1, o = {}) => ({ tint: T(FUR, k), mat: MAT.STONE, glow: 0.55, ...o });
    // ---- skeleton (root at the ground under the loin; forward = -Z)
    const body = this.trunk = rig.bone('body', R, 0, BODY_Y, 0.06);
    const loin = this.loin = rig.bone('loin', body, 0, 0, 0);
    const hips = this.hips = rig.bone('hips', loin, 0, 0, 0.2);
    const chest = this.chest = rig.bone('chest', loin, 0, 0, -0.2);
    const neck1 = this.neck1 = rig.bone('neck1', chest, 0, 0.045, -0.36);
    const neck2 = this.neck2 = rig.bone('neck2', neck1, 0, 0, -0.17);
    const head = this.head = rig.bone('head', neck2, 0, 0, -0.17);
    const jaw = this.jaw = rig.bone('jaw', head, 0, -0.04, -0.05);
    this.ears = [rig.bone('earL', head, -0.066, 0.086, -0.01), rig.bone('earR', head, 0.066, 0.086, -0.01)];
    this.tail = [];
    let tp = hips;
    for (let i = 0; i < 4; i++) { tp = rig.bone(`tail${i + 1}`, tp, 0, i ? 0 : -0.005, i ? 0.165 : 0.2); this.tail.push(tp); }
    // ---- trunk
    rig.add(chest, 'wf.chest', 0, 0, 0, 0, 0, 0, { tint: T(CORE), mat: MAT.OBSIDIAN, glow: 1.5 });
    rig.add(chest, 'wf.ribsL', 0, 0, 0, 0, 0, 0, { tint: T(BONE), glow: 0.15, loose: true, lag: 0.006 });
    rig.add(chest, 'wf.ribsR', 0, 0, 0, 0, 0, 0, { tint: T(BONE), glow: 0.15, loose: true, lag: 0.006 });
    this.hackles = rig.add(chest, 'wf.withers', 0, 0.05, -0.33, H + 0.1, 0, 0, fur(1.02, { loose: true, lag: 0.012 }));
    rig.add(chest, 'wf.mane', 0, -0.13, -0.4, Math.PI - 0.35, 0, 0, fur(1.06, { loose: true, lag: 0.015 }));
    rig.add(loin, 'wf.loin', 0, 0, 0, 0, 0, 0, hide(0.9));
    rig.add(loin, 'wf.backfur', 0, 0.035, -0.16, H + 0.05, 0, 0, fur(0.98, { loose: true, lag: 0.01 }));
    rig.add(hips, 'wf.rump', 0, 0, 0, 0, 0, 0, hide(0.94));
    // ---- neck + head
    rig.add(neck1, 'wf.neck1', 0, 0, 0, H, 0, 0, fur(1.04, { lag: 0.008 }));
    rig.add(neck2, 'wf.neck2', 0, 0, 0, H, 0, 0, fur(1.08, { lag: 0.006 }));
    rig.add(head, 'wf.head', 0, 0, 0, 0, 0, 0, hide(1.08, { glow: 0.35 }));
    rig.add(head, 'wf.teethU', 0, 0, 0, 0, 0, 0, { tint: IVORY, mat: MAT.CRYSTAL, glow: 0 });
    rig.add(jaw, 'wf.jaw', 0, 0, 0, 0, 0, 0, hide(0.98, { glow: 0.3 }));
    rig.add(jaw, 'wf.teethL', 0, 0, 0, 0, 0, 0, { tint: IVORY, mat: MAT.CRYSTAL, glow: 0 });
    rig.add(this.ears[0], 'wf.earL', 0, 0, 0, 0, 0, 0, hide(1.0, { glow: 0.2, loose: true }));
    rig.add(this.ears[1], 'wf.earR', 0, 0, 0, 0, 0, 0, hide(1.0, { glow: 0.2, loose: true }));
    this.eyes = [
      rig.glow(head, 'fx.eye', -0.056, 0.05, -0.133, gc, { s: 0.62, level: 2.6, rz: -0.5, ry: 0.5 }),
      rig.glow(head, 'fx.eye', 0.056, 0.05, -0.133, gc, { s: 0.62, level: 2.6, rz: 0.5, ry: -0.5 }),
    ];
    this.maw = rig.glow(jaw, 'fx.orb', 0, 0.012, -0.12, gc, { s: 0.04, mode: GLOW.HALO, level: 1.1 });
    // rune studs along the spine
    this.runes = [];
    const rune = (b, y, z, s) => this.runes.push(rig.glow(b, 'fx.gem', 0, y, z, gc, { s, level: 1.7, rx: H }));
    rune(chest, 0.085, -0.3, 0.3); rune(chest, 0.1, -0.14, 0.34); rune(chest, 0.088, 0.02, 0.3); rune(loin, 0.062, 0.0, 0.27); rune(hips, 0.075, -0.02, 0.25);
    // ---- tail
    const ts = [1, 1.08, 0.94, 0.74];
    for (let i = 0; i < 4; i++) rig.add(this.tail[i], 'wf.tail', 0, 0, -0.01, H, i * 1.9, 0, fur(1.0 + 0.05 * i, { s: ts[i], lag: 0.01 + 0.006 * i }));
    rig.add(this.tail[3], 'wf.tailtip', 0, 0, 0.1, H, 0, 0, fur(1.22, { lag: 0.03 }));
    // ---- legs: FL FR HL HR
    const legs = [];
    for (const front of [true, false]) {
      for (const s of [-1, 1]) {
        const hip = front ? rig.bone('hipF', chest, 0.118 * s, -0.11, -0.2) : rig.bone('hipH', hips, 0.105 * s, -0.07, 0.03);
        const up = rig.bone('upper', R), lo = rig.bone('lower', R), ft = rig.bone('hock', lo), meta = rig.bone('meta', ft), paw = rig.bone('paw', meta);
        if (front) {
          rig.add(up, 'wf.uparm', 0, 0, 0, 0, 0, 0, hide(0.97));
          rig.add(lo, 'wf.forearm', 0, 0, 0, 0, 0, 0, hide(0.88, { tint: T(FUR, 0.86).lerp(new THREE.Color(UNDER), 0.25) }));
          rig.add(meta, 'wf.metaF', 0, 0, 0, 0, 0, 0, { tint: T(UNDER), glow: 0.4 });
        } else {
          rig.add(up, 'wf.thigh', 0, 0, 0, 0, 0, 0, hide(0.95));
          rig.add(lo, 'wf.shank', 0, 0, 0, 0, 0, 0, hide(0.86, { tint: T(FUR, 0.84).lerp(new THREE.Color(UNDER), 0.3) }));
          rig.add(meta, 'wf.metaH', 0, 0, 0, 0, 0, 0, { tint: T(UNDER), glow: 0.4 });
        }
        rig.add(paw, 'wf.paw', 0, 0, 0, 0, 0, 0, { tint: T(UNDER, 0.9), glow: 0.3, s: front ? 1.08 : 1 });
        rig.add(paw, 'wf.claws', 0, 0, 0, 0, 0, 0, { tint: CLAW, mat: MAT.OBSIDIAN, glow: 0, s: front ? 1.08 : 1 });
        legs.push(front
          ? { hip, upper: up, lower: lo, foot: ft, meta, paw, a: 0.25, b: 0.3, m: 0.105, hx: 0.135 * s, hz: -0.33, side: s, front: true, tilt: 0.22, fold: 1.25 }
          : { hip, upper: up, lower: lo, foot: ft, meta, paw, a: 0.3, b: 0.31, m: 0.19, hx: 0.125 * s, hz: 0.5, side: s, front: false, tilt: 0.18, fold: 1.0 });
      }
    }
    this.gait = new QuadGait(this, rig, legs, {
      lift: 0.085, pawY: 0.05,
      onStep: (l, v) => { if (v > 4 && l.front && Math.random() < 0.5) this.game.particles?.burst?.('dustPuff', l.plant, 0.12); },
    });
    rig.part(head, 0.17, 0, 0, -0.12, 'head');
    // ---- state
    this.cool = 0.3 + Math.random() * 0.5; this.orbit = Math.random() < 0.5 ? 1 : -1; this.orbitT = 0;
    this.didBite = false; this.bites = 0; this.lx = 0; this.lz = 0; this.victim = null; this.slowUntil = 0;
    this.slot = Math.random() * TAU; this.hopT = 0;
    this.headYaw = 0; this.headPitch = 0; this.snarl = 0; this.pCrouch = 0; this.pLunge = 0; this.jawOpen = 0; this.earBack = 0;
    this.tailUp = 0; this.tailYaw = 0; this.prevYaw = this.yaw; this.seed = Math.random() * 100; this.netAnim = 0;
  }

  // ------------------------------------------------------------------ AI
  /** Nearest hostile the wolf can actually reach with its jaws (flyers well above the ground are ignored). */
  findTarget() {
    const g = this.game, sight = this.def.sight;
    let best = null, bd = sight * sight;
    for (const c of g.combatants()) {
      if (c === this || !c.alive || c.noTarget || !g.isHostile(this, c)) continue;
      const ter = g.terrain;
      if (ter && c.position.y - ter.heightAt(c.position.x, c.position.z) > 2.2 && c.position.y - this.position.y > 1.8) continue;
      let d = c.position.distanceToSquared(this.position);
      if (c === this.target) d *= 0.6;
      if (d < bd) { bd = d; best = c; }
    }
    this.target = best;
    this.targetDist = best ? Math.hypot(best.position.x - this.position.x, best.position.z - this.position.z) : Infinity;
    return best;
  }

  followTarget() { const s = this.summoner; return s && s.alive !== false ? s : null; }

  think(dt) {
    const st = this.state;
    if (st === 'crouch' || st === 'lunge' || st === 'recover') return;
    const p = this.position, speed = this.def.speed;
    const tg = this.findTarget();
    if (!tg) {
      // heel: a slot on a circle around the summoner
      const f = this.followTarget();
      if (!f) { this.stop(); return; }
      const sx = f.position.x + Math.cos(this.slot) * 2.3 - p.x, sz = f.position.z + Math.sin(this.slot) * 2.3 - p.z, d = Math.hypot(sx, sz);
      if (d > (this.heeling ? 0.7 : 1.9)) { this.heeling = true; this.steer(sx, sz, clamp(d * 1.6, 1.3, speed)); this._hop(); }
      else { this.heeling = false; this.stop(); this.faceYaw = Math.atan2(-(f.position.x - p.x), -(f.position.z - p.z)) + Math.sin(this.age * 0.3 + this.seed) * 0.9; }
      return;
    }
    const dx = tg.position.x - p.x, dz = tg.position.z - p.z, d = Math.max(0.05, this.targetDist), nx = dx / d, nz = dz / d;
    const reach = 2.3 * this.scale + (tg.radius || 0.4);
    if (this.cool > 0) {
      // circle the prey just outside its reach until the jaws are ready again
      this.orbitT -= dt;
      if (this.orbitT <= 0 || this.blocked) { this.orbitT = 1.2 + Math.random() * 1.6; this.orbit = -this.orbit; }
      const radial = clamp((d - reach - 0.7) * 0.9, -1, 1);
      this.steer(nx * radial - nz * this.orbit * 0.95, nz * radial + nx * this.orbit * 0.95, speed * (d > reach + 3 ? 1 : 0.6));
    } else if (d > reach) { this.steer(dx, dz, speed); this._hop(); }
    else {
      this.stop(); this.faceTarget(tg);
      if (Math.abs(wrapPI(this.faceYaw - this.yaw)) < 0.7) {
        this.setState('crouch');
        this.game.audio?.play?.('boss_roar', this.center, { volume: 0.16, pitch: 2.6 + Math.random() * 0.5 });
      }
    }
  }

  /** Blocked by something low while running: jump it. */
  _hop() {
    if (!this.grounded || this.hopT > 0 || !(this.blocked || this.stuckT > 0.2)) return;
    const g = this.game;
    this.forward(_f);
    _v.set(this.position.x, this.position.y + 1.25 * this.scale, this.position.z);
    if (g.physics.raycast(_v, _f, 2.2, { groups: Q_STATIC })) return;          // too tall: steer() walks around it
    this.extVel.y = 5.4; this.hopT = 0.9; this.avoidT = 0; this.stuckT = 0;
    this.mvx = _f.x * this.def.speed * 0.8; this.mvz = _f.z * this.def.speed * 0.8;
    g.audio?.play?.('whoosh', this.center, { volume: 0.25, pitch: 1.5 });
  }

  act(dt) {
    const g = this.game, st = this.state, tg = this.target;
    if (this.cool > 0) this.cool -= dt;
    if (this.hopT > 0) this.hopT -= dt;
    if (st === 'crouch') {
      this.stop();
      if (!tg || !tg.alive) { this.setState('idle'); return; }
      this.faceTarget(tg);
      if (this.stateT >= CROUCH) {
        // pounce: a short dash through the target's position with a small hop
        _d.subVectors(tg.position, this.position).setY(0);
        const d = _d.length() || 1, sp = clamp((d + 0.4) / LUNGE, 6, 12.5);
        this.lx = (_d.x / d) * sp; this.lz = (_d.z / d) * sp;
        this.extVel.y = 2.3; this.didBite = false;
        this.setState('lunge');
        g.audio?.play?.('whoosh', this.center, { volume: 0.35, pitch: 1.7 });
      }
    } else if (st === 'lunge') {
      const k = 1 - 0.5 * clamp(this.stateT / LUNGE, 0, 1);
      this.mvx = this.wishX = this.lx * k; this.mvz = this.wishZ = this.lz * k;
      this.faceYaw = Math.atan2(-this.lx, -this.lz);
      if (!this.didBite && tg && tg.alive) {
        const d = Math.hypot(tg.position.x - this.position.x, tg.position.z - this.position.z);
        if (d < 0.95 * this.scale + (tg.radius || 0.4) && Math.abs(tg.position.y - this.position.y) < 1.9) this._bite(tg);
      }
      if (this.stateT >= LUNGE) { this.setState('recover'); this.stop(); }
    } else if (st === 'recover') {
      this.stop();
      if (this.stateT >= RECOVER) { this.setState('idle'); this.cool = 0.22 + Math.random() * 0.2; this.orbitT = 0; }
    }
    // a bitten actor stays hobbled for a second (players are slowed through the buff system)
    const v = this.victim;
    if (v) {
      if (!v.alive || g.time.now > this.slowUntil) this.victim = null;
      else if (v.mvx !== undefined && v.def && !v.def.fixed) {
        const max = (v.def.speed || 2) * 0.5, s = Math.hypot(v.mvx, v.mvz);
        if (s > max) { v.mvx *= max / s; v.mvz *= max / s; }
      }
    }
  }

  _bite(tg) {
    const g = this.game;
    this.didBite = true; this.bites++;
    this.forward(_f);
    tg.getAimPoint ? tg.getAimPoint(_a) : _a.copy(tg.center || tg.position);
    _v.copy(this.head.wp).addScaledVector(_f, 0.3 * this.scale);
    _a.y = clamp(_v.y, tg.position.y + 0.15, _a.y + 0.2);
    _a.x = lerp(_a.x, _v.x, 0.35); _a.z = lerp(_a.z, _v.z, 0.35);
    const dmg = this.def.bite * this.dmgScale;
    const applied = g.worldFX ? g.worldFX.damage(tg, dmg, 'cut', this, _a, _f) : tg.damage(dmg, 'cut', this, _a, _f);
    g.audio?.play?.('sword_hit', _a, { volume: 0.4, pitch: 1.5 + Math.random() * 0.3 });
    if (!(applied > 0)) return;
    g.particles?.burst?.('bloodless', _a, 0.35);
    // the jaws hold on: a tug toward the wolf and a second of slowed movement
    _v.copy(_f).multiplyScalar(-1.4 * Math.min(tg.mass || 80, 160)); _v.y = 0;
    tg.applyImpulse?.(_v);
    this.victim = tg; this.slowUntil = g.time.now + 1;
    if (tg.motion) g.arsenal?.buffs?.add?.(tg, 'wolf_bite', BITE_SLOW);
  }

  /** Replicated state (online puppets): ATTACK while pouncing, netAnim = snarl amount. */
  netFlags() { return (super.netFlags ? super.netFlags() : 0) | (this.state === 'lunge' ? 1 : 0); }

  // ------------------------------------------------------------------ pose
  animate(dt) {
    const g = this.gait, t = this.age, tg = this.target, st = this.state;
    const sp = Math.hypot(this.velocity.x, this.velocity.z), run = clamp(sp / this.def.speed, 0, 1.3);
    // ---- drivers: crouch (telegraph), lunge, snarl
    let crouch = 0, lunge = 0, snarl = 0, bit = this.didBite;
    if (this.puppet) { snarl = this.netA || 0; lunge = (this.netF & 1) ? 1 : 0; crouch = lunge ? 0 : snarl; bit = false; }
    else if (st === 'crouch') { crouch = ease(this.stateT / (CROUCH * 0.8)); snarl = 1; }
    else if (st === 'lunge') { lunge = 1; snarl = 1; }
    else if (st === 'recover') { snarl = 0.5; }
    else if (tg && this.targetDist < 7) snarl = 0.35;
    this.netAnim = snarl;
    this.pCrouch = damp(this.pCrouch, crouch, 16, dt); this.pLunge = damp(this.pLunge, lunge, 20, dt);
    this.snarl = damp(this.snarl, snarl, 12, dt);
    const pc = this.pCrouch, pl = this.pLunge, sn = this.snarl, air = g.air;
    const jawT = lunge ? (bit ? 0.04 : 1.05) : 0.14 * sn + 0.22 * crouch + (run > 0.5 ? 0.1 + 0.05 * Math.sin(t * 9) : 0);
    this.jawOpen = damp(this.jawOpen, jawT, bit ? 45 : 18, dt);
    this.earBack = damp(this.earBack, clamp(sn * 0.9 + run * 0.35, 0, 1), 10, dt);
    // ---- trunk: bob, rock and spine flex from the gait phase
    const ph = g.phase * TAU, mv = g.move, wG = g.wGallop, wT = g.wTrot * (1 - wG), wW = (1 - g.wTrot) * (1 - wG);
    const breath = Math.sin(t * 2.1 + this.seed);
    const bob = mv * (wG * 0.05 * Math.cos(ph - 2.3) + wT * 0.016 * Math.cos(2 * ph + 0.6) + wW * 0.008 * Math.cos(2 * ph));
    const rock = mv * (wG * 0.11 * Math.sin(ph - 2.0) + wT * 0.012 * Math.sin(2 * ph));
    const flex = mv * wG * 0.26 * Math.cos(ph - 5.3) + 0.3 * air - 0.12 * pl;           // > 0: spine arched (gathered)
    const sway = mv * (wW * 0.045 + wT * 0.03) * Math.sin(ph);
    this.forward(_f);
    const fl = this.flinch, flF = fl.x * _f.x + fl.z * _f.z, flR = fl.x * _f.z - fl.z * _f.x;
    const body = this.trunk;
    body.pos.y = BODY_Y + bob - 0.085 * pc - 0.03 * run + 0.004 * breath + 0.05 * pl;
    body.pos.z = 0.06 + 0.05 * pc - 0.06 * pl;
    body.rx = rock - 0.2 * pc + 0.16 * pl - flF * 0.25 + 0.1 * air;
    body.rz = flR * 0.3 + sway * 0.5;
    body.ry = sway * 0.6;
    this.hips.rx = 0.9 * flex + 0.08 * pc; this.hips.ry = -sway * 1.2;
    this.chest.rx = -0.75 * flex + 0.02 * breath; this.chest.ry = sway * 1.1;
    this.loin.rx = 0.06 * flex;
    // ---- head: tracks the prey (or the summoner), carried low at speed and in the crouch
    let hy = 0, hp = 0;
    const look = tg || (this.heeling === false ? this.followTarget() : null);
    if (look && !lunge) {
      const dx = look.position.x - this.position.x, dz = look.position.z - this.position.z;
      hy = clamp(wrapPI(Math.atan2(-dx, -dz) - this.yaw), -1.25, 1.25);
      const ly = look.center ? look.center.y : look.position.y + 1;
      hp = clamp(Math.atan2(ly - this.head.wp.y, Math.hypot(dx, dz) + 0.4), -0.6, 0.75);
    } else if (!lunge) { hy = Math.sin(t * 0.55 + this.seed) * 0.5 * (1 - run); hp = 0.05 * Math.sin(t * 0.8 + this.seed * 2); }
    this.headYaw = damp(this.headYaw, hy, 9, dt); this.headPitch = damp(this.headPitch, hp, 9, dt);
    const up = lerp(0.82, 0.3, clamp(run * 1.15, 0, 1)) * (1 - 0.75 * pc) * (1 - 0.6 * pl) + 0.06 * breath * (1 - run) + 0.25 * air;
    const hyw = this.headYaw, hpt = this.headPitch;
    this.neck1.rx = up * 0.62 + hpt * 0.3 - body.rx * 0.5 - this.chest.rx * 0.6; this.neck1.ry = hyw * 0.32;
    this.neck2.rx = up * 0.38 + hpt * 0.25; this.neck2.ry = hyw * 0.3;
    this.head.rx = -up * 0.92 + hpt * 0.45 - 0.1 + 0.3 * pl + 0.12 * pc - 0.25 * this.jawOpen * (lunge ? 0 : 1) + mv * wG * 0.05 * Math.sin(ph - 1.2);
    this.head.ry = hyw * 0.4; this.head.rz = -hyw * 0.12 + (st === 'recover' && bit ? Math.sin(this.stateT * 38) * 0.25 : 0);   // worrying shake after a bite
    this.jaw.rx = -this.jawOpen * 0.78;
    // ---- ears: pricked, twitching; laid back in the snarl / at speed
    const eb = this.earBack;
    for (let i = 0; i < 2; i++) {
      const e = this.ears[i], s = i ? 1 : -1, tw = Math.max(0, Math.sin(t * 1.7 + this.seed * (i + 1) * 3.1) - 0.93) * 6;
      e.rx = -0.12 + 1.25 * eb + tw * 0.25; e.rz = -s * (0.2 + 0.45 * eb); e.ry = -s * (0.15 + 0.5 * eb + tw * 0.4) - hyw * 0.15;
    }
    // ---- tail: hangs at rest, wags near the summoner, streams out behind at speed, stiff and high in the snarl
    const yawRate = dt > 0 ? wrapPI(this.yaw - this.prevYaw) / dt : 0; this.prevYaw = this.yaw;
    this.tailYaw = damp(this.tailYaw, clamp(-yawRate * 0.09, -0.7, 0.7), 6, dt);
    this.tailUp = damp(this.tailUp, clamp(sn * 0.9 + run * 0.75, 0, 1.1), 7, dt);
    const tu = this.tailUp, wag = (1 - clamp(run * 3, 0, 1)) * (1 - sn) * (tg ? 0.1 : 0.42) * Math.sin(t * 7.5 + this.seed);
    for (let i = 0; i < 4; i++) {
      const b = this.tail[i], lagPh = ph - 1.1 - i * 0.7;
      b.rx = (i === 0 ? lerp(0.95, -0.08, tu) : lerp(0.14 - 0.1 * i, 0.03, tu)) + mv * wG * 0.16 * Math.sin(lagPh) - 0.5 * flex * (i === 0 ? 1 : 0) - 0.25 * sn * (i === 0 ? 1 : 0);
      b.ry = this.tailYaw * (0.5 + 0.3 * i) + wag * Math.cos(i * 0.8 - t * 7.5 * 0) * (0.7 + 0.25 * i) + mv * wT * 0.1 * Math.sin(ph - i * 0.6);
    }
    // ---- glow: eyes, runes and maw flare with the snarl
    this.hackles.gscale = 1 + 0.28 * sn;
    this.maw.gscale = 0.2 + 1.6 * clamp(this.jawOpen, 0, 1);
    this.rig.setGlowLevel(1 + 1.1 * sn + 0.5 * pl + 0.08 * breath);
  }
}
