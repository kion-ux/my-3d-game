// Drake 飛竜 (summoned wyvern, ally): ~5.5 m nose to tail blade, ~7.5 m wingspan, sculpted from ~80 compound chunks:
// horned head with brow ridges, cheek blades and a nasal horn, hinged jaw with rows of fangs and a glowing throat, a
// five-segment neck and an eight-segment tail with dorsal spines and underside scutes, a crescent tail blade, a barrel
// chest with a keel and overlapping ochre belly plates, back scutes, two clawed hind legs (thigh / shin / tarsus /
// three-toed foot with talons) and two wings: humerus, forearm, palm, wing claw and three finger spars carrying thin
// membrane panels (a folding fan of sub-panels between the spars, inner membrane strips on the forearm and humerus)
// with ember veins in the membranes.
//
// Flight (own model, replaces Actor._moveFly): forward speed along the heading, coordinated banking in turns, climb /
// sink toward a goal altitude, wing beats when slow or climbing, glides otherwise, tucked wings in the dive.
// AI (ally of its summoner, def.flying): takes off from the rune circle, circles 6-10 m above the terrain near its
// summoner, stalks the nearest hostile within the leash (26 m around the summoner, never map extents), then swoops:
//   breath  dives to ~3 m above the prey, hovers back-winging and breathes a fire cone (8 m, 1.6 s, 12 fire dmg/s,
//           ignites grass via fire.ignite and wood via pieces.heatSphere; team-aware: never burns its own side),
//   rake    a low pass with the talons thrown forward (16 cut dmg),
// then climbs back. 140 hp, cold x1.5, lasts 75 s.
//
// MOUNTED API (drake_rider): drake.mounted = true suspends AI and own movement; the caller writes position and yaw
// every frame plus the animation fields flapRate (0..1 wing beat), bank (rad, + = roll left: left wing down, the sign
// of a left = increasing-yaw turn), pitch (rad, + = nose up) and breath (0..1: jaw open, throat glow and flame
// particles from the mouth, visual only). mouthWorld(out) / saddleWorld(out) return world points (the seat lies
// between the wing roots). While mounted the drake does not think, target or move by itself, is noTarget, its
// collider only meets projectiles (never pushes the rider or anything else), and incoming damage is passed to
// drake.onMountedDamage?.(amount, type, source, point, dir) instead of its hp; it still animates (wings, neck and tail
// lag). A mounted drake is not replicated by RemoteAllies (the rider spell spawns one on every peer). Spawn it with
// { life: 0 } for no time limit.
//
// Online puppets (opts.puppet): attitude (bank, pitch, flap, tuck) is derived from the streamed motion; netFlags
// publishes AIR, ATTACK (rake) and BREATH, netAnim = breath amount while breathing, else the dive tuck.
import * as THREE from 'three';
import { Actor, Q_WORLD } from './Actor.js';
import { gen } from './chunks.js';
import { MAT, GLOW } from './ChunkRender.js';
import { loft, sheet, part, mirrorParts, toY, fan } from './parts.js';
import { COLLIDE, GROUP, WORLD, groups } from '../core/config.js';
import { clamp, damp, lerp, smoothstep, wrapPI } from '../core/math.js';
import { allyTarget, stillPrey } from './allyAI.js';

const H = Math.PI / 2, TAU = Math.PI * 2;
const BODY_Y = 1.05;
const SCALE = 0x3f4d55, SCALE_D = 0x2b353c, BELLY = 0xc6a676, HORN = 0xe6dcc4, MEMB = 0x6a2a2c, CLAW = 0x1c1918, SPINE = 0xb3a184, IVORY = 0xf3ecd8;
const NECK_S = [1.12, 1.0, 0.9, 0.82, 0.75], TAIL_S = [1, 0.88, 0.77, 0.67, 0.58, 0.5, 0.43, 0.37];
// finger spread (rad, + = swept back) relative to the palm: spread pose / tucked pose; lengths
const F_OPEN = [-0.1, 0.45, 0.98], F_SHUT = [0.18, 0.3, 0.42], F_LEN = [1.55, 1.35, 1.05];
const SUBS = 4;                                  // membrane sub-panels per finger wedge
const BREATH_T = 1.6, BREATH_RANGE = 8, BREATH_DPS = 12, BREATH_COS = Math.cos(0.42), RAKE = 16;
const LEASH = 26;                                // m around the summoner (no map extents)
const _v = new THREE.Vector3(), _a = new THREE.Vector3(), _d = new THREE.Vector3(), _f = new THREE.Vector3(), _m = new THREE.Vector3();
const _hd = new THREE.Vector3(), _t = new THREE.Vector3();
const FIRE_P = { dir: new THREE.Vector3(), spread: 0.14, speed: [8, 12], size: [0.12, 0.3], sizeEnd: 1.1, life: [0.45, 0.75], drag: 0.9, gravity: -0.2 };
const EMBER_P = { dir: new THREE.Vector3(), spread: 0.35, speed: [3, 7], size: [0.025, 0.05], life: [0.5, 1.0] };
const SMOKE_P = { dir: new THREE.Vector3(), spread: 0.4, speed: [0.8, 1.6], size: [0.6, 1.1], life: [1.2, 1.8], gravity: -0.15 };
const IDLE_P = { dir: new THREE.Vector3(0, 1, 0), spread: 0.5, speed: [0.3, 0.8], size: [0.03, 0.06], life: [0.4, 0.8] };
const MOUNT_GROUPS = groups(GROUP.ACTOR, GROUP.PROJ);

export class Drake extends Actor {
  static def = {
    ...Actor.def, name: '飛竜', hp: 140, radius: 0.8, height: 1.6, mass: 420, speed: 9, accel: 3, turn: 1.5, flying: true,
    team: 'player', glow: 0xff8a3a, thinkHz: 8, sight: 60, rise: 1.2, aim: 0.6, dmgMul: { cold: 1.5 },
    hitBurst: 'stoneChips', hitSound: 'stone_hit', deathSound: 'stone_break',
  };

  constructor(sys, type, pos, opts = {}) {
    super(sys, type, pos, { life: 75, ...opts });
    this._mounted = false;
    this.onMountedDamage = null;
  }

  // ------------------------------------------------------------------ chunks
  static prepare(lib) {
    let seed = 700;
    const HIDE = { round: 0.55, rough: 0.03, soft: 0.55 };
    const plate = (w, h, t, at, rot, o = {}) => part(gen.plate(w, h, t, { bow: o.bow ?? 0.3, taper: o.taper ?? 1, seed: seed++ }), at, rot, { detail: 1, round: 0.3, rough: 0.01, soft: 0.35, shade: o.shade ?? 1 });
    const spike = (len, r, at, dir, o = {}) => part(gen.shard(len, r, { sides: 5, lean: o.lean ?? 0, jitter: 0.06, seed: seed++ }), at, toY(dir[0], dir[1], dir[2]), { detail: 1, round: 0.2, rough: 0.008, soft: 0.3, shade: o.shade ?? 1 });
    const fang = (len, r, at, rot) => part(gen.shard(len, r, { sides: 4, jitter: 0.05, seed: seed++ }), at, rot, { detail: 0, rough: 0.004, soft: 0.5 });
    const bump = (rx, ry, rz, at, rot = null, o = {}) => part(gen.boulder(rx, ry, rz, { n: 12, jitter: 0.08, seed: seed++ }), at, rot, o);
    const both = (list) => [...list, ...mirrorParts(list)];
    // segments along a curve: prisms joined end to end (horns), each pointing its generator +Y along dirs[i]
    const curve = (start, dirs, lens, radii) => {
      const out = [], p = start.slice();
      for (let i = 0; i < dirs.length; i++) {
        const d = dirs[i], l = Math.hypot(d[0], d[1], d[2]);
        const last = i === dirs.length - 1;
        out.push(last
          ? part(gen.shard(lens[i], radii[i], { sides: 6, jitter: 0.04, seed: seed++ }), p.slice(), toY(d[0], d[1], d[2]), { detail: 1, round: 0.3, rough: 0.008, soft: 0.6 })
          : part(gen.prism(lens[i], radii[i], radii[i + 1], { sides: 6, rings: 2, up: true, jitter: 0.04, cap: 0.2, seed: seed++ }), p.slice(), toY(d[0], d[1], d[2]), { detail: 1, round: 0.4, rough: 0.008, soft: 0.6 }));
        p[0] += (d[0] / l) * lens[i] * 0.94; p[1] += (d[1] / l) * lens[i] * 0.94; p[2] += (d[2] / l) * lens[i] * 0.94;
      }
      return out;
    };

    // ---- chest barrel (origin = chest bone; neck base at -Z, wing roots on top)
    lib.defineCompound('dk.chest', [
      part(loft([
        { z: 0.42, y: -0.02, w: 0.37, h: 0.36 },
        { z: 0.1, y: 0.0, w: 0.45, h: 0.43, top: 0.95 },
        { z: -0.22, y: 0.03, w: 0.43, h: 0.42 },
        { z: -0.52, y: 0.1, w: 0.27, h: 0.29 },
      ], { seed: 701, capF: 0.06, capFy: 0.04 }), null, null, { detail: 2 }),
      ...both([bump(0.17, 0.15, 0.25, [0.29, 0.21, -0.14], [0, 0, -0.55])]),                     // wing-root muscles
      part(loft([{ z: 0.12, y: -0.35, w: 0.1, h: 0.08 }, { z: -0.2, y: -0.42, w: 0.12, h: 0.1 }, { z: -0.46, y: -0.27, w: 0.075, h: 0.07 }], { seed: 703 })),   // keel
    ], { ...HIDE, rough: 0.035 });
    // overlapping belly scutes under the chest (face down, each tucked under the one in front)
    lib.defineCompound('dk.bellyC', fan(5, (i, t) => plate(lerp(0.33, 0.24, Math.abs(t - 0.45) * 1.6), 0.26, 0.035,
      [0, -0.4 - 0.05 * Math.sin(Math.PI * t) + (t < 0.25 ? 0.06 * (0.25 - t) * 4 : 0), lerp(0.36, -0.46, t)], [-H + 0.16 - 0.25 * t, 0, 0], { bow: 0.5, shade: 1 - 0.04 * i })), { hull: true });
    // back scutes + a dorsal spine before and after the saddle
    lib.defineCompound('dk.backC', [
      ...fan(4, (i, t) => plate(0.14 - 0.02 * t, 0.15, 0.025, [0, 0.43 - 0.02 * t, lerp(-0.2, 0.38, t)], [H - 0.18, 0, 0], { bow: 0.5 })),
      spike(0.3, 0.06, [0, 0.36, -0.45], [0, 1, 0.75]),
      spike(0.2, 0.045, [0, 0.41, 0.42], [0, 1, 0.9]),
    ], {});
    // ---- hips / loin (origin = hips bone, tail root at +Z)
    lib.defineCompound('dk.hips', [
      part(loft([{ z: -0.25, y: 0.0, w: 0.38, h: 0.36 }, { z: 0.1, y: 0.0, w: 0.34, h: 0.32 }, { z: 0.42, y: 0.02, w: 0.24, h: 0.24 }, { z: 0.62, y: 0.04, w: 0.19, h: 0.2 }], { seed: 710 }), null, null, { detail: 2 }),
      ...both([bump(0.12, 0.2, 0.25, [0.26, -0.08, 0.1], [0.3, 0, 0.15])]),                     // haunches
    ], HIDE);
    lib.defineCompound('dk.bellyH', fan(3, (i, t) => plate(lerp(0.28, 0.18, t), 0.25, 0.032, [0, -0.33 + 0.06 * t, lerp(-0.12, 0.42, t)], [-H - 0.1 - 0.12 * t, 0, 0], { bow: 0.5 })), {});
    lib.defineCompound('dk.backH', [
      ...fan(3, (i, t) => plate(0.12 - 0.02 * t, 0.15, 0.024, [0, 0.35 - 0.07 * t, lerp(-0.12, 0.45, t)], [H - 0.15, 0, 0], { bow: 0.5 })),
      spike(0.26, 0.05, [0, 0.31, 0.02], [0, 1, 0.85]), spike(0.22, 0.045, [0, 0.26, 0.36], [0, 1, 0.95]),
    ], {});

    // ---- neck segments (origin = joint, extends to -Z): two variants so the spines do not repeat exactly
    const neck = (k) => [
      part(loft([{ z: 0.07, y: 0, w: 0.2, h: 0.21 }, { z: -0.14, y: 0.0, w: 0.185, h: 0.2 }, { z: -0.33, y: 0, w: 0.17, h: 0.185 }], { seed: 720 + k })),
      plate(0.25, 0.32, 0.034, [0, -0.18, -0.13], [-H + 0.1, 0, 0], { bow: 0.5 }),                // throat plate
      spike(k ? 0.17 : 0.22, 0.042, [0, 0.17, -0.12], [0, 1, k ? 1.1 : 0.85]),                    // dorsal spine
      ...both([plate(0.13, 0.16, 0.022, [0.135, 0.09, -0.14], [0.1, -1.15, 0], { bow: 0.35, shade: 0.9 })]),
    ];
    lib.defineCompound('dk.neckA', neck(0), HIDE);
    lib.defineCompound('dk.neckB', neck(1), HIDE);

    // ---- head (origin = occiput joint; snout toward -Z)
    const cheek = sheet([[-0.02, 0], [0.05, 0], [0.04, 0.17], [0.005, 0.24]], 0.02, { edge: 0.35 });
    lib.defineCompound('dk.head', [
      part(loft([{ z: 0.06, y: 0.03, w: 0.14, h: 0.12 }, { z: -0.1, y: 0.06, w: 0.165, h: 0.14 }, { z: -0.28, y: 0.03, w: 0.13, h: 0.105 }], { seed: 730, capF: 0.03 }), null, null, { detail: 2 }),
      part(loft([{ z: -0.22, y: 0.0, w: 0.12, h: 0.095, pow: 2.4 }, { z: -0.46, y: -0.012, w: 0.096, h: 0.078, pow: 2.4 }, { z: -0.68, y: -0.026, w: 0.07, h: 0.058, pow: 2.4 }], { seed: 731, capB: 0.025, capBy: -0.01 })),
      spike(0.11, 0.032, [0, 0.06, -0.53], [0, 1, 0.55]),                                         // nasal horn
      spike(0.06, 0.022, [0, 0.07, -0.42], [0, 1, 0.8]),
      ...both([
        bump(0.03, 0.022, 0.036, [0.042, 0.026, -0.64]),                                           // nostril
        part(gen.slab(0.085, 0.045, 0.22, { bevel: 0.3, taper: 0.65, seed: 735 }), [0.115, 0.125, -0.2], [0.3, -0.32, 0.3], { detail: 1, round: 0.35, rough: 0.01, soft: 0.4 }),   // brow ridge
        part(cheek, [0.145, -0.03, -0.08], [H + 0.35, 0.55, 0.15], { detail: 0, round: 0.2, rough: 0, soft: 0.4, shade: 0.9 }),              // cheek blade
        part(cheek, [0.13, -0.07, -0.02], [H + 0.6, 0.45, 0.25], { detail: 0, round: 0.2, rough: 0, soft: 0.4, s: 0.75, shade: 0.85 }),
        spike(0.13, 0.03, [0.14, 0.1, -0.01], [0.55, 0.45, 1]),                                     // small horn above the ear
        bump(0.03, 0.06, 0.13, [0.1, -0.06, -0.42], [0, 0.08, 0], { shade: 0.9 }),                // upper lip ridge
      ]),
    ], { ...HIDE, rough: 0.02 });
    // fangs: upper row hangs outside the lower jaw (trims: no hull)
    const tu = [], tl = [];
    for (const s of [-1, 1]) {
      tu.push(fang(0.085, 0.016, [0.07 * s, -0.075, -0.6], [Math.PI, 0, 0.1 * s]));
      tu.push(fang(0.06, 0.013, [0.084 * s, -0.08, -0.5], [Math.PI, 0, 0.08 * s]));
      for (let i = 0; i < 4; i++) tu.push(fang(0.04 - i * 0.004, 0.01, [(0.09 + 0.004 * i) * s, -0.078 - 0.003 * i, -0.42 + i * 0.06], [Math.PI, 0, 0.05 * s]));
      tl.push(fang(0.07, 0.014, [0.048 * s, -0.02, -0.53], [0, 0, -0.08 * s]));
      for (let i = 0; i < 4; i++) tl.push(fang(0.035, 0.009, [(0.055 + 0.003 * i) * s, -0.022, -0.44 + i * 0.07], null));
    }
    lib.defineCompound('dk.teethU', tu, { hull: false });
    lib.defineCompound('dk.teethL', tl, { hull: false });
    // lower jaw (origin = hinge)
    lib.defineCompound('dk.jaw', [
      part(loft([{ z: 0.04, y: -0.05, w: 0.115, h: 0.045 }, { z: -0.3, y: -0.06, w: 0.078, h: 0.04 }, { z: -0.6, y: -0.05, w: 0.052, h: 0.032 }], { seed: 740, capB: 0.02 })),
      spike(0.07, 0.022, [0, -0.085, -0.5], [0, -1, -0.35]),                                     // chin barb
      plate(0.16, 0.24, 0.025, [0, -0.08, -0.12], [-H + 0.05, 0, 0], { bow: 0.5, shade: 1.1 }),  // throat scute
    ], { ...HIDE, rough: 0.02 });
    // horns (origin on the skull, sweep back, up and out; right side authored)
    const horn = curve([0, 0, 0], [[0.22, 0.55, 1], [0.28, 0.12, 1], [0.22, -0.2, 1]], [0.24, 0.22, 0.2], [0.055, 0.04, 0.028]);
    lib.defineCompound('dk.hornR', horn, { round: 0.4, rough: 0.008, soft: 0.6 });
    lib.defineCompound('dk.hornL', mirrorParts(horn), { round: 0.4, rough: 0.008, soft: 0.6 });

    // ---- tail segment (origin = joint, extends +Z) and the crescent blade
    const tail = (k) => [
      part(loft([{ z: -0.06, y: 0, w: 0.2, h: 0.2 }, { z: 0.16, y: 0, w: 0.18, h: 0.185 }, { z: 0.37, y: 0, w: 0.16, h: 0.17 }], { seed: 750 + k })),
      spike(k ? 0.16 : 0.2, 0.038, [0, 0.16, 0.12], [0, 1, k ? 1.25 : 1.05]),
      plate(0.2, 0.3, 0.03, [0, -0.16, 0.16], [-H - 0.08, 0, 0], { bow: 0.5 }),
      ...both([plate(0.11, 0.17, 0.02, [0.14, 0.07, 0.16], [0.05, 1.2, 0], { bow: 0.35, shade: 0.9 })]),
    ];
    lib.defineCompound('dk.tailA', tail(0), HIDE);
    lib.defineCompound('dk.tailB', tail(1), HIDE);
    const B = { detail: 1, round: 0.25, rough: 0.004, soft: 0.35 };
    const barb = sheet([[0.04, 0.05], [0.33, -0.06], [0.13, 0.26]], 0.03, { edge: 0.3 });
    lib.defineCompound('dk.blade', [
      part(sheet([[-0.07, -0.02], [0.07, -0.02], [0.13, 0.2], [0, 0.62], [-0.13, 0.2]], 0.04, { edge: 0.3 }), [0, 0, 0], [H, 0, 0], B),
      part(barb, [0, 0, 0.02], [H, 0, 0], B),
      part(gen.mirror(barb), [0, 0, 0.02], [H, 0, 0], B),
      part(loft([{ z: -0.04, y: 0, w: 0.05, h: 0.045 }, { z: 0.28, y: 0, w: 0.03, h: 0.03 }], { seed: 757 }), null, null, { round: 0.5, rough: 0.01 }),   // midrib
    ], {});

    // ---- legs (bone -Y runs down the segment, -Z forward)
    lib.defineCompound('dk.thigh', [
      part(gen.prism(0.44, 0.13, 0.085, { sides: 7, rings: 3, bulge: 0.2, oval: 1.3, seed: 760 })),
      bump(0.1, 0.18, 0.13, [0, -0.13, 0.04], null),
    ], HIDE);
    lib.defineCompound('dk.shin', [
      part(gen.prism(0.42, 0.08, 0.055, { sides: 6, rings: 3, bulge: 0.08, oval: 1.2, seed: 761 })),
      spike(0.12, 0.026, [0, -0.04, 0.06], [0, 0.4, 1]),                                           // spur behind the knee
      plate(0.1, 0.26, 0.02, [0, -0.2, -0.055], [0, 0, 0], { bow: 0.4 }),                          // shin scute
    ], HIDE);
    lib.define('dk.tarsus', gen.prism(0.27, 0.055, 0.045, { sides: 6, rings: 2, seed: 762 }), HIDE);
    const foot = [bump(0.07, 0.045, 0.08, [0, -0.04, -0.02], null, { shade: 0.9 })], talons = [];
    for (const [x, len, yaw] of [[-0.05, 0.17, 0.3], [0, 0.2, 0], [0.05, 0.17, -0.3]]) {
      foot.push(part(gen.prism(len, 0.028, 0.02, { sides: 5, rings: 2, seed: seed++ }), [x, -0.05, -0.04], [-H + 0.15, yaw, 0], { round: 0.4, rough: 0.01 }));
      const tz = -0.04 - Math.cos(yaw) * len, tx = x - Math.sin(yaw) * len;
      talons.push(part(gen.shard(0.075, 0.016, { sides: 4, lean: 0.35, seed: seed++ }), [tx, -0.05, tz], toY(-Math.sin(yaw) * 0.6, -0.55, -Math.cos(yaw) * 0.6), { detail: 0, rough: 0.004, soft: 0.5 }));
    }
    foot.push(part(gen.prism(0.1, 0.022, 0.016, { sides: 5, rings: 2, seed: seed++ }), [0, -0.05, 0.02], [H - 0.3, 0, 0]));   // hind toe
    talons.push(part(gen.shard(0.06, 0.014, { sides: 4, lean: 0.3, seed: seed++ }), [0, -0.075, 0.115], toY(0, -0.6, 0.7), { detail: 0, rough: 0.004, soft: 0.5 }));
    lib.defineCompound('dk.foot', foot, HIDE);
    lib.defineCompound('dk.talons', talons, { hull: false });

    // ---- wings (right side authored along +X; left = mirrored)
    const W = { round: 0.45, rough: 0.015, soft: 0.6 };
    const R = (k, list) => { lib.defineCompound(k + 'R', list, W); lib.defineCompound(k + 'L', mirrorParts(list), W); };
    R('dk.hum', [
      part(gen.prism(0.8, 0.09, 0.062, { sides: 6, rings: 3, bulge: 0.12, oval: 1.2, seed: 770 }), null, [0, 0, H]),
      bump(0.13, 0.1, 0.14, [0.13, 0.04, 0.0], null),                                              // deltoid
    ]);
    R('dk.fore', [
      part(gen.prism(1.02, 0.062, 0.045, { sides: 6, rings: 3, bulge: 0.05, oval: 1.25, seed: 771 }), null, [0, 0, H]),
      bump(0.075, 0.07, 0.075, [0.02, 0, 0], null),                                                 // elbow
      plate(0.6, 0.05, 0.02, [0.5, 0.0, -0.05], [0, 0, 0], { bow: 0.2 }),                          // leading-edge ridge
    ]);
    R('dk.palm', [
      bump(0.07, 0.06, 0.07, [0.01, 0, 0], null),                                                   // wrist
      part(gen.prism(0.24, 0.05, 0.04, { sides: 6, rings: 2, seed: 772 }), null, [0, 0, H]),
      bump(0.045, 0.04, 0.05, [0.22, 0, 0], null),                                                  // knuckle
    ]);
    for (let i = 0; i < 3; i++) R(`dk.f${i + 1}`, [part(gen.prism(F_LEN[i], 0.034 - 0.003 * i, 0.011, { sides: 5, rings: 3, bend: 0.025, jitter: 0.05, seed: 773 + i }), null, [0, 0, H])]);
    R('dk.thumb', [
      part(gen.prism(0.1, 0.03, 0.022, { sides: 5, rings: 2, up: true, seed: 777 }), null, toY(0.15, 0.2, -1)),
      part(gen.shard(0.13, 0.02, { sides: 4, lean: 0.4, seed: 778 }), [0.015, 0.02, -0.1], toY(0.1, -0.6, -0.8), { detail: 0, rough: 0.004 }),
    ]);
    // membranes: thin wedge panels in the wing plane (XZ, + angle = swept back), detail 0 (flat), veins = crack glow
    const MEM = { detail: 0, round: 0, rough: 0, soft: 0.85 };
    const T = 0.022, polar = (r, a, y) => [r * Math.cos(a), y, r * Math.sin(a)];
    const panel = (rIn, outer) => {                    // outer: [[r, a], ...] (convex), inner arc at rIn
      const pts = [], a0 = outer[0][1], a1 = outer[outer.length - 1][1];
      for (const y of [-T / 2, T / 2]) {
        pts.push(...polar(rIn, a0, y), ...polar(rIn, a1, y));
        for (const [r, a] of outer) pts.push(...polar(r, a, y));
      }
      return pts;
    };
    const wedgeR = (la, lb, t) => lerp(la, lb, t) * (1 - 0.17 * Math.sin(Math.PI * t)) - 0.04;
    for (let w = 0; w < 2; w++) {
      const span = F_OPEN[w + 1] - F_OPEN[w], hw = span / (2 * SUBS) + 0.035;
      for (let k = 0; k < SUBS; k++) {
        const tc = (k + 0.5) / SUBS, t0 = tc - 0.5 / SUBS, t1 = tc + 0.5 / SUBS;
        const pts = panel(0.07, [[wedgeR(F_LEN[w], F_LEN[w + 1], t0), -hw], [wedgeR(F_LEN[w], F_LEN[w + 1], tc), 0], [wedgeR(F_LEN[w], F_LEN[w + 1], t1), hw]]);
        R(`dk.m${w}${k}`, [part(pts, null, null, MEM)]);
      }
    }
    // inner membrane: behind finger 3 (on the palm, aligned with it), the forearm strip and the humerus strip
    R('dk.mC', [part(panel(0.08, [[F_LEN[2] - 0.05, -0.04], [0.86, 0.45], [0.7, 0.9], [0.58, 1.3]]), null, null, MEM)]);
    const strip = (pts) => { const out = []; for (const y of [-T / 2, T / 2]) for (const [x, z] of pts) out.push(x, y, z); return out; };
    R('dk.mF', [part(strip([[0.0, 0.0], [1.0, 0.02], [1.02, 0.5], [0.55, 0.78], [0.02, 0.88]]), null, null, MEM)]);
    R('dk.mH', [part(strip([[-0.05, 0.0], [0.8, 0.0], [0.8, 0.86], [0.35, 0.98], [-0.05, 0.98]]), null, null, MEM)]);
  }

  // ------------------------------------------------------------------ skeleton + chunks
  build() {
    const rig = this.rig, R = rig.root, gc = rig.glowColor.getHex();
    const T = (base, k = 1) => new THREE.Color(base).multiplyScalar(k * (0.94 + Math.random() * 0.12));
    const hide = (base, o = {}) => ({ tint: T(base), mat: MAT.STONE, glow: 0.35, piece: 'slate', ...o });
    const scute = (base, o = {}) => ({ tint: T(base), mat: MAT.CHITIN, glow: 0.15, piece: 'slate', ...o });
    const horn = (o = {}) => ({ tint: T(HORN), mat: MAT.CHITIN, glow: 0.05, piece: 'bone', ...o });
    // ---- trunk
    const body = this.trunk = rig.bone('body', R, 0, BODY_Y, 0);
    const chest = this.chest = rig.bone('chest', body, 0, 0.02, -0.28);
    const hips = this.hips = rig.bone('hips', body, 0, -0.02, 0.5);
    rig.add(chest, 'dk.chest', 0, 0, 0, 0, 0, 0, hide(SCALE, { glow: 0.5 }));
    rig.add(chest, 'dk.bellyC', 0, 0, 0, 0, 0, 0, scute(BELLY, { loose: true }));
    rig.add(chest, 'dk.backC', 0, 0, 0, 0, 0, 0, scute(SCALE_D, { loose: true, glow: 0.4 }));
    rig.add(hips, 'dk.hips', 0, 0, 0, 0, 0, 0, hide(SCALE, { glow: 0.45 }));
    rig.add(hips, 'dk.bellyH', 0, 0, 0, 0, 0, 0, scute(BELLY, { loose: true }));
    rig.add(hips, 'dk.backH', 0, 0, 0, 0, 0, 0, scute(SCALE_D, { loose: true, glow: 0.4 }));
    // ---- neck + head
    this.neck = [];
    let nb = chest, nz = -0.5, ny = 0.16;
    for (let i = 0; i < NECK_S.length; i++) {
      const s = NECK_S[i], b = rig.bone(`neck${i + 1}`, nb, 0, ny, nz);
      rig.add(b, i % 2 ? 'dk.neckB' : 'dk.neckA', 0, 0, 0, 0, 0, 0, hide(i < 2 ? SCALE : SCALE_D, { s, glow: 0.3, lag: 0.004 + 0.003 * i }));
      this.neck.push(b); nb = b; nz = -0.3 * s; ny = 0;
    }
    const head = this.head = rig.bone('head', nb, 0, 0, -0.24);
    const jaw = this.jaw = rig.bone('jaw', head, 0, -0.075, -0.05);
    rig.add(head, 'dk.head', 0, 0, 0, 0, 0, 0, hide(SCALE_D, { glow: 0.35 }));
    rig.add(head, 'dk.teethU', 0, 0, 0, 0, 0, 0, { tint: IVORY, mat: MAT.CRYSTAL, glow: 0 });
    rig.add(jaw, 'dk.jaw', 0, 0, 0, 0, 0, 0, hide(SCALE, { glow: 0.4 }));
    rig.add(jaw, 'dk.teethL', 0, 0, 0, 0, 0, 0, { tint: IVORY, mat: MAT.CRYSTAL, glow: 0 });
    this.horns = [rig.bone('hornL', head, -0.1, 0.1, 0.02), rig.bone('hornR', head, 0.1, 0.1, 0.02)];
    rig.add(this.horns[0], 'dk.hornL', 0, 0, 0, 0, 0, 0, horn({ loose: true }));
    rig.add(this.horns[1], 'dk.hornR', 0, 0, 0, 0, 0, 0, horn({ loose: true }));
    this.eyes = [
      rig.glow(head, 'fx.eye', -0.112, 0.085, -0.265, 0xffc060, { s: 1.15, level: 2.6, ry: 0.45, rz: -0.35 }),
      rig.glow(head, 'fx.eye', 0.112, 0.085, -0.265, 0xffc060, { s: 1.15, level: 2.6, ry: -0.45, rz: 0.35 }),
    ];
    this.maw = rig.glow(jaw, 'fx.orb', 0, -0.01, -0.28, gc, { s: 0.07, mode: GLOW.HALO, level: 0.9 });
    this.throat = [
      rig.glow(this.neck[3], 'fx.orb', 0, -0.17, -0.15, gc, { s: 0.15, mode: GLOW.HALO, level: 0.35 }),
      rig.glow(this.neck[4], 'fx.orb', 0, -0.15, -0.15, gc, { s: 0.13, mode: GLOW.HALO, level: 0.45 }),
      rig.glow(jaw, 'fx.orb', 0, -0.07, -0.08, gc, { s: 0.11, mode: GLOW.HALO, level: 0.5 }),
    ];
    // ember vents between the back scutes
    for (const [b, z, s] of [[chest, -0.32, 0.45], [chest, 0.24, 0.4], [hips, 0.2, 0.36]]) rig.glow(b, 'fx.gem', 0, b === chest ? 0.42 : 0.33, z, gc, { s, level: 1.2, rx: H });
    // ---- tail
    this.tail = [];
    let tb = hips, tz = 0.58;
    for (let i = 0; i < TAIL_S.length; i++) {
      const s = TAIL_S[i], b = rig.bone(`tail${i + 1}`, tb, 0, i ? 0 : 0.03, tz);
      rig.add(b, i % 2 ? 'dk.tailB' : 'dk.tailA', 0, 0, 0, 0, 0, 0, hide(i < 3 ? SCALE : SCALE_D, { s, glow: 0.3, lag: 0.006 + 0.004 * i }));
      this.tail.push(b); tb = b; tz = 0.34 * s;
    }
    const blade = rig.bone('tailBlade', tb, 0, 0, 0.34 * TAIL_S[TAIL_S.length - 1] * 0.9);
    rig.add(blade, 'dk.blade', 0, 0, 0, 0, 0, 0, horn({ s: 1.05, lag: 0.03 }));
    // ---- hind legs (FK: tucked in flight, thrown forward for the rake)
    const legs = [];
    for (const s of [-1, 1]) {
      const hip = rig.bone('hipH', hips, 0.27 * s, -0.16, 0.06);
      const up = rig.bone('thigh', hip), lo = rig.bone('shin', up, 0, -0.42, 0), ta = rig.bone('tarsus', lo, 0, -0.4, 0), ft = rig.bone('foot', ta, 0, -0.26, 0);
      rig.add(up, 'dk.thigh', 0, 0, 0, 0, 0, 0, hide(SCALE, { glow: 0.3 }));
      rig.add(lo, 'dk.shin', 0, 0, 0, 0, 0, 0, hide(SCALE, { glow: 0.25 }));
      rig.add(ta, 'dk.tarsus', 0, 0, 0, 0, 0, 0, hide(SCALE_D, { glow: 0.2 }));
      rig.add(ft, 'dk.foot', 0, 0, 0, 0, 0, 0, hide(SCALE_D, { glow: 0.15 }));
      rig.add(ft, 'dk.talons', 0, 0, 0, 0, 0, 0, { tint: CLAW, mat: MAT.OBSIDIAN, glow: 0 });
      legs.push({ hip, upper: up, lower: lo, foot: ta, toe: ft, side: s });
    }
    this.legs = legs;
    this.gait = { legs };                              // (Actor.limbs() finds the legs here: they can be cut off)
    // ---- wings
    this.wings = [];
    for (const s of [-1, 1]) {
      const K = s > 0 ? 'R' : 'L', sh = rig.bone(s > 0 ? 'shR' : 'shL', chest, 0.3 * s, 0.3, -0.12);
      const el = rig.bone('elbow', sh, 0.78 * s, 0, 0), wr = rig.bone('wrist', el, 1.0 * s, 0, 0), palm = rig.bone('palm', wr, 0.22 * s, 0, 0);
      const mem = (o = {}) => ({ tint: T(MEMB), mat: MAT.STONE, glow: 0.9, piece: 'leaves', ...o });
      rig.add(sh, 'dk.hum' + K, 0, 0, 0, 0, 0, 0, hide(SCALE, { glow: 0.3 }));
      rig.add(sh, 'dk.mH' + K, 0, -0.02, 0, 0, 0, 0, mem());
      rig.add(el, 'dk.fore' + K, 0, 0, 0, 0, 0, 0, hide(SCALE, { glow: 0.25 }));
      const mF = rig.add(el, 'dk.mF' + K, 0, -0.015, 0, 0, 0, 0, mem());
      rig.add(wr, 'dk.palm' + K, 0, 0, 0, 0, 0, 0, hide(SCALE_D, { glow: 0.2 }));
      rig.add(wr, 'dk.thumb' + K, 0.03 * s, 0.01, -0.03, 0, 0, 0, horn({ tint: T(CLAW), mat: MAT.OBSIDIAN }));
      const fingers = [], subs = [];
      for (let i = 0; i < 3; i++) {
        const f = rig.bone(`finger${i + 1}`, palm);
        rig.add(f, `dk.f${i + 1}` + K, 0, 0, 0, 0, 0, 0, hide(SCALE_D, { glow: 0.2, lag: 0.006 }));
        fingers.push(f);
      }
      for (let w = 0; w < 2; w++) for (let k = 0; k < SUBS; k++) {
        const b = rig.bone('membrane', palm);
        subs.push({ b, w, t: (k + 0.5) / SUBS, c: rig.add(b, `dk.m${w}${k}` + K, 0, -0.012 + 0.003 * k, 0, 0, 0, 0, mem({ glow: 0.8 + 0.1 * k })) });
      }
      const mc = rig.bone('membrane', palm);
      const mC = rig.add(mc, 'dk.mC' + K, 0, -0.016, 0, 0, 0, 0, mem());
      this.wings.push({ s, sh, el, wr, palm, fingers, subs, mc, mC, mF });
    }
    // ---- state (AI scratch is harmless on puppets)
    this.flapRate = 0; this.bank = 0; this.pitch = 0; this.breath = 0; this.tuck = 0;
    this.flapPh = Math.random() * TAU; this.flapAmp = 0; this.fold = 1; this.rake = 0; this.gape = 0;
    this.spd = 0; this.vy = 0; this.yawRate = 0; this.wantSpd = 0; this.goal = new THREE.Vector3().copy(this.position); this.goal.y += 7;
    this.home = new THREE.Vector3().copy(this.position);
    this.orbitDir = Math.random() < 0.5 ? 1 : -1; this.cool = 2 + Math.random(); this.attackKind = 'breath'; this.nextRake = Math.random() < 0.5;
    this.didRake = false; this._tick = 0; this._igT = 0; this._lightT = 0; this._lp = new THREE.Vector3().copy(this.position);
    this.headYaw = 0; this.headPitch = 0; this.tailYaw = 0; this.tailPitch = 0; this.prevYaw = this.yaw; this.seed = Math.random() * 100;
    this.breaths = 0; this.rakes = 0; this.burned = 0; this.netAnim = 0; this._lastFlap = 0;
    this.setState(this.puppet ? 'puppet' : 'takeoff');
  }

  // ------------------------------------------------------------------ mounted API
  get mounted() { return this._mounted; }
  set mounted(v) {
    v = !!v;
    if (v === this._mounted) return;
    this._mounted = v;
    this.collider?.setCollisionGroups?.(v ? MOUNT_GROUPS : COLLIDE.actor);
    this.noTarget = v ? true : this.def.noTarget;
    this.target = null; this.targetDist = Infinity;
    this.wishX = this.wishY = this.wishZ = 0;
    if (v) { this.setState('mounted'); this._lp.copy(this.position); this.breath = 0; }
    else {
      this.spd = Math.hypot(this.velocity.x, this.velocity.z); this.vy = this.velocity.y; this.faceYaw = this.yaw;
      this.goal.copy(this.position); this.goal.y += 4; this.breath = 0; this.cool = 2;
      this.setState('climb');
    }
  }

  /** World position of the mouth (between the jaws) into out. */
  mouthWorld(out) { return this._local(this.head, 0, -0.07, -0.7, out); }
  /** World position of the rider's seat (on the withers, between the wing roots) into out. */
  saddleWorld(out) { return this._local(this.chest, 0, 0.5, 0.1, out); }
  _local(bone, x, y, z, out) { return out.set(x, y, z).multiplyScalar(this.rig.scale).applyQuaternion(bone.wq).add(bone.wp); }

  absorb(amount, type, source, point, dir) {
    if (!this._mounted) return amount;
    try { this.onMountedDamage?.(amount, type, source, point, dir); } catch (e) { this.game.reportError('drake.onMountedDamage', e); }
    return 0;
  }

  // ------------------------------------------------------------------ AI
  followTarget() { const s = this.summoner; return s && s.alive !== false && !s.disposed ? s : null; }
  /** Nearest hostile that can be hurt (skips invulnerable players). */
  findTarget() { return allyTarget(this); }

  /** Ground (terrain or water surface) under x, z. */
  _ground(x, z) { const t = this.game.terrain; return t ? Math.max(t.heightAt(x, z), t.waterLevel) : 0; }

  think(dt) {
    if (this._mounted || this.puppet) return;
    const st = this.state, p = this.position, sm = this.followTarget();
    const anchor = sm ? sm.position : this.home;
    if (st === 'takeoff') {
      this.goal.set(p.x - Math.sin(this.yaw) * 8, this._ground(p.x, p.z) + 7.5, p.z - Math.cos(this.yaw) * 8);
      this.wantSpd = 5.5;
      if (p.y - this._ground(p.x, p.z) > 5 || this.stateT > 3) this.setState('patrol');
      return;
    }
    // target: nearest hostile near the summoner (leash relative to the summoner, not the map); an attack run stays
    // committed to its prey (re-picking mid-swoop between two foes at similar range made it chase neither)
    const busy = st === 'swoop' || st === 'breath' || st === 'rake', cur = this.target;
    let tg;
    if (busy && stillPrey(this, cur)) {
      tg = cur; this.targetDist = Math.hypot(cur.position.x - p.x, cur.position.z - p.z);
    } else tg = this.findTarget();
    if (tg && Math.hypot(tg.position.x - anchor.x, tg.position.z - anchor.z) > LEASH) { tg = this.target = null; }
    if (st === 'swoop' || st === 'breath' || st === 'rake') {
      if (!tg || !tg.alive) this.setState('climb');
      return;
    }
    if (st === 'climb') {
      this.wantSpd = 8.5;
      this.goal.set(p.x - Math.sin(this.yaw) * 10, Math.max(this._ground(p.x, p.z), (tg ? tg.position.y : anchor.y)) + 7.5, p.z - Math.cos(this.yaw) * 10);
      if (p.y > this.goal.y - 1.5 || this.stateT > 3) this.setState(tg ? 'stalk' : 'patrol');
      return;
    }
    // orbit (patrol around the summoner / stalk around the prey)
    const c = tg ? tg.position : anchor, R = tg ? 12 : 9;
    let rx = p.x - c.x, rz = p.z - c.z;
    const d = Math.hypot(rx, rz) || 1;
    rx /= d; rz /= d;
    // aim at a point on the circle a little ahead (tangent + radial correction)
    const a = this.orbitDir * 0.7, ca = Math.cos(a), sa = Math.sin(a);
    const ox = rx * ca - rz * sa, oz = rx * sa + rz * ca;
    const alt = tg ? Math.max(tg.position.y + 6.5, this._ground(p.x, p.z) + 6) : this._ground(c.x, c.z) + 7.5 + 1.5 * Math.sin(this.age * 0.25 + this.seed);
    this.goal.set(c.x + ox * R, alt, c.z + oz * R);
    if (d > R * 2.5) this.goal.set(c.x, alt, c.z);            // far away: head back first
    this.wantSpd = tg ? 9.5 : 7.5;
    this._avoid();
    if (!tg) { if (st !== 'patrol') this.setState('patrol'); return; }
    if (st !== 'stalk') this.setState('stalk');
    if (this.cool <= 0 && this.targetDist < 30 && this.canSee(tg, this.center)) {
      const low = tg.position.y - this._ground(tg.position.x, tg.position.z) < 2.5;
      this.attackKind = low && this.nextRake ? 'rake' : 'breath';
      this.nextRake = !this.nextRake;
      this.didRake = false;
      this.setState('swoop');
      this.game.audio?.play?.('boss_roar', this.center, { volume: 0.45, pitch: 1.35 + Math.random() * 0.2 });
    }
  }

  /** Something solid ahead in the flight path: climb over it. */
  _avoid() {
    const p = this.position, g = this.game;
    this.forward(_f);
    _v.set(p.x, p.y + 0.9, p.z);
    const look = 4 + this.spd * 1.2;
    if (g.physics.raycast(_v, _f, look, { groups: Q_WORLD })) this.goal.y = Math.max(this.goal.y, p.y + 6);
    // terrain ahead
    const ax = p.x + _f.x * look, az = p.z + _f.z * look;
    this.goal.y = Math.max(this.goal.y, this._ground(ax, az) + 4.5);
  }

  act(dt) {
    if (this._mounted || this.puppet) return;
    const g = this.game, tg = this.target, p = this.position, st = this.state;
    if (this.cool > 0 && st !== 'swoop' && st !== 'breath' && st !== 'rake') this.cool -= dt;
    // heading toward the goal (think sets it; the attack states steer every frame)
    if (st === 'swoop' && tg && tg.alive) {
      tg.getAimPoint ? tg.getAimPoint(_a) : _a.copy(tg.center || tg.position);
      if (this.attackKind === 'breath') {
        // approach point: ~6 m short of the prey on the drake's side, ~3 m above it
        _d.set(p.x - _a.x, 0, p.z - _a.z); const hd = _d.length() || 1; _d.multiplyScalar(1 / hd);
        this.goal.set(_a.x + _d.x * 6, Math.max(_a.y + 3, this._ground(p.x, p.z) + 2.4), _a.z + _d.z * 6);
        this.wantSpd = hd > 12 ? 13 : 7;
        if (hd < 8.5 && Math.abs(p.y - this.goal.y) < 2.2) { this.setState('breath'); this._tick = 0; this.breaths++; g.audio?.play?.('fireball_cast', this.center, { volume: 0.9, pitch: 0.55 }); }
      } else {
        // rake: a straight low pass through the prey, talons at its chest height
        this.goal.set(_a.x + tg.velocity.x * 0.3, Math.max(tg.position.y + 0.2, this._ground(_a.x, _a.z) + 0.5), _a.z + tg.velocity.z * 0.3);
        this.wantSpd = 12;
        this._talons(_m);
        if (!this.didRake && _m.distanceTo(_a) < 1.6 + (tg.radius || 0.4)) this._rakeHit(tg, _m);
        const hd = Math.hypot(_a.x - p.x, _a.z - p.z);
        if (this.didRake || (this.stateT > 0.6 && hd < 1.5)) { this.setState('rake'); }
      }
      if (this.stateT > 5) this.setState('climb');
    } else if (st === 'rake') {
      this.wantSpd = 11; this._talons(_m);
      if (!this.didRake && tg && tg.alive) { tg.getAimPoint ? tg.getAimPoint(_a) : _a.copy(tg.center || tg.position); if (_m.distanceTo(_a) < 1.6 + (tg.radius || 0.4)) this._rakeHit(tg, _m); }
      if (this.stateT > 0.5) { this.setState('climb'); this.cool = 2.5 + Math.random() * 1.5; }
    } else if (st === 'breath') {
      this.wantSpd = 2.2;
      if (tg && tg.alive) {
        tg.getAimPoint ? tg.getAimPoint(_a) : _a.copy(tg.center || tg.position);
        this.goal.set(p.x - Math.sin(this.yaw) * 3, Math.max(_a.y + 3, this._ground(p.x, p.z) + 2.4), p.z - Math.cos(this.yaw) * 3);
        this.faceTarget(tg);
      }
      this._tick += dt;
      while (this._tick >= 0.1) { this._tick -= 0.1; this._breathTick(); }
      if (this.stateT >= BREATH_T) { this.setState('climb'); this.cool = 3 + Math.random() * 1.5; }
      return;
    }
    // steer toward the goal
    this.faceYaw = Math.atan2(-(this.goal.x - p.x), -(this.goal.z - p.z));
  }

  /** Midpoint between the two feet (talons) into out. */
  _talons(out) { return out.copy(this.legs[0].toe.wp).add(this.legs[1].toe.wp).multiplyScalar(0.5); }

  _rakeHit(tg, at) {
    const g = this.game;
    this.didRake = true; this.rakes++;
    this.forward(_f);
    const applied = g.worldFX ? g.worldFX.damage(tg, RAKE * this.dmgScale, 'cut', this, at, _f) : tg.damage(RAKE * this.dmgScale, 'cut', this, at, _f);
    g.audio?.play?.('sword_hit', at, { volume: 0.8, pitch: 0.7 });
    if (applied > 0) {
      g.particles?.burst?.('bloodless', at, 0.6, _f);
      _v.copy(_f).multiplyScalar(4 * Math.min(tg.mass || 80, 160)); _v.y = 1.5 * Math.min(tg.mass || 80, 160);
      tg.applyImpulse?.(_v);
    }
  }

  /** One 0.1 s tick of the fire breath: team-aware damage in the cone + ignition where it meets the ground. */
  _breathTick() {
    const g = this.game, owner = this;
    this.mouthWorld(_m);
    _hd.set(0, 0, -1).applyQuaternion(this.head.wq);
    const list = g.combatants();
    const dmg = BREATH_DPS * 0.1 * this.dmgScale;
    for (let i = 0; i < list.length; i++) {
      const c = list[i];
      if (c === owner || !c.alive || !g.isHostile(owner, c)) continue;
      c.getAimPoint ? c.getAimPoint(_t) : _t.copy(c.center || c.position);
      _d.subVectors(_t, _m);
      const dist = _d.length(), r = c.radius || 0.4;
      if (dist > BREATH_RANGE + r || dist < 1e-3) continue;
      if (_d.dot(_hd) / dist < BREATH_COS - r / Math.max(dist, 1)) continue;
      const k = 1 - 0.4 * dist / BREATH_RANGE;
      const ap = g.worldFX ? g.worldFX.damage(c, dmg * k, 'fire', owner, _t, _hd) : c.damage(dmg * k, 'fire', owner, _t, _hd);
      if (ap > 0) this.burned += ap;
    }
    // world: march down the stream, ignite grass where it reaches the ground, heat wood along the way
    this._igT = (this._igT + 1) % 2;
    if (this._igT) return;
    let ground = false;
    for (let s = 1; s <= 16; s++) {
      const dd = s * 0.5;
      _t.copy(_m).addScaledVector(_hd, dd);
      const gy = this._ground(_t.x, _t.z);
      const r = 0.5 + dd * 0.18;
      if (s % 4 === 0) g.pieces?.heatSphere?.(_t, r, 0.6);
      if (_t.y < gy + 0.35) { _t.y = gy; g.fire?.ignite?.(_t, r + 0.4, 0.9, owner); g.pieces?.heatSphere?.(_t, r + 0.3, 0.8); ground = true; break; }
    }
    if (!ground) { _t.copy(_m).addScaledVector(_hd, BREATH_RANGE); g.fire?.ignite?.(_t, 1.6, 0.8, owner); }
  }

  // ------------------------------------------------------------------ flight
  _moveFly(dt) {
    const p = this.position, v = this.velocity, def = this.def;
    if (this._mounted) {                                // the rider spell drives position + yaw
      if (dt > 1e-5) v.set((p.x - this._lp.x) / dt, (p.y - this._lp.y) / dt, (p.z - this._lp.z) / dt);
      this._lp.copy(p); this.faceYaw = this.yaw;
      this._placeBody(false);
      this.center.set(p.x, p.y + this.height * def.aim, p.z);
      return;
    }
    if (this.rising > 0) {
      v.set(0, 0, 0); this._lp.copy(p);
      this._placeBody(false); this.center.set(p.x, p.y + this.height * def.aim, p.z);
      return;
    }
    const frozen = this.status.frozen > 0, stun = this.stunned;
    // heading: turn toward faceYaw (tighter when slow)
    const maxTurn = def.turn * (frozen ? 0.4 : 1) * (this.spd < 4 ? 1.7 : 1);
    const yr = clamp(wrapPI(this.faceYaw - this.yaw) * 2.2, -maxTurn, maxTurn);
    this.yawRate = damp(this.yawRate, yr, 5, dt);
    this.yaw = wrapPI(this.yaw + this.yawRate * dt);
    const want = frozen || stun ? 2 : this.wantSpd;
    this.spd = damp(this.spd, want, want > this.spd ? 1.0 : 1.5, dt);
    let vyW = clamp((this.goal.y - p.y) * 1.1, this.state === 'swoop' ? -9 : -4, 5);
    if (frozen) vyW = -5;
    this.vy = damp(this.vy, vyW, 2.4, dt);
    v.set(-Math.sin(this.yaw) * this.spd, this.vy, -Math.cos(this.yaw) * this.spd);
    p.x += (v.x + this.extVel.x) * dt; p.y += (v.y + this.extVel.y) * dt; p.z += (v.z + this.extVel.z) * dt;
    this.extVel.multiplyScalar(Math.exp(-dt * 2.5));
    const floor = this._ground(p.x, p.z) + 0.6;
    if (p.y < floor) {                                 // (eases up off the rune circle instead of popping)
      p.y = Math.max(floor - 0.6, Math.min(floor, p.y + Math.max(1.5 * dt, (floor - p.y) * Math.min(1, 8 * dt))));
      if (this.vy < 0) this.vy = 0; if (this.extVel.y < 0) this.extVel.y = 0;
    }
    const lim = WORLD.size / 2 - 2;                    // (read at call time: the world may grow)
    p.x = clamp(p.x, -lim, lim); p.z = clamp(p.z, -lim, lim);
    this._lp.copy(p);
    this._placeBody(false);
    this.center.set(p.x, p.y + this.height * def.aim, p.z);
    // attitude for the pose
    this._attitude(dt, this.yawRate, this.spd, this.vy);
    const st = this.state;
    if (st === 'breath') { this.flapRate = 1; this.pitch = damp(this.pitch, 0.32, 3, dt); }
    else if (st === 'takeoff' || st === 'climb') this.flapRate = 1;
    this.breath = damp(this.breath, st === 'breath' ? 1 : 0, st === 'breath' ? 10 : 6, dt);
    this.rake = damp(this.rake, (st === 'swoop' && this.attackKind === 'rake') || st === 'rake' ? 1 : 0, 6, dt);
  }

  /** Bank, pitch, flap and tuck from the flight state (AI and puppets). */
  _attitude(dt, yawRate, spd, vy) {
    this.bank = damp(this.bank, clamp(Math.atan(yawRate * Math.max(spd, 2) / 9.81), -0.75, 0.75), 3, dt);
    this.pitch = damp(this.pitch, clamp(Math.atan2(vy, Math.max(spd, 3)) * 0.85, -0.65, 0.45), 3, dt);
    const dive = clamp((-vy - 2.5) / 4.5, 0, 1) * clamp((spd - 5) / 4, 0, 1);
    this.tuck = damp(this.tuck, dive, 4, dt);
    // beat when slow or climbing, glide otherwise (with a few lazy beats now and then)
    const lazy = Math.sin(this.age * 0.45 + this.seed) > 0.75 ? 0.45 : 0.08;
    const fr = Math.max(clamp((6.5 - spd) / 3, 0, 1), clamp(vy / 2.5, 0, 1), lazy) * (1 - dive);
    this.flapRate = damp(this.flapRate, fr, 3, dt);
  }

  // ------------------------------------------------------------------ replication
  netFlags() {
    const st = this.state;
    return super.netFlags() | ((st === 'swoop' && this.attackKind === 'rake') || st === 'rake' ? 1 : 0) | (st === 'breath' ? 4 : 0);
  }

  onLimbLost(name, limb, plane, owner) {
    if (limb && limb.kind === 'arm') { this.die(owner, 'cut'); this._shatter(plane, owner); return; }   // a wing: it falls apart
    if (limb && limb.kind === 'leg') { this.dmgScale *= 0.85; return; }                                // flies on
    super.onLimbLost(name, limb, plane, owner);
  }

  // ------------------------------------------------------------------ pose
  animate(dt) {
    const t = this.age, g = this.game;
    let breath = this.breath, rake = this.rake;
    if (this.puppet) {
      const yr = dt > 1e-5 ? wrapPI(this.yaw - this.prevYaw) / dt : 0;
      const hs = Math.hypot(this.velocity.x, this.velocity.z);
      this.yawRate = damp(this.yawRate, yr, 6, dt);
      this._attitude(dt, this.yawRate, hs, this.velocity.y);
      const br = (this.netF & 4) !== 0;
      breath = this.breath = damp(this.breath, br ? Math.max(0.35, this.netA) : 0, 8, dt);
      if (!br) this.tuck = damp(this.tuck, this.netA, 5, dt);
      rake = this.rake = damp(this.rake, (this.netF & 1) ? 1 : 0, 6, dt);
    } else if (this._mounted) {
      this.flapRate = clamp(this.flapRate, 0, 1); this.breath = breath = clamp(this.breath, 0, 1);
      this.tuck = damp(this.tuck, clamp((-this.pitch - 0.35) * 1.6, 0, 0.8) * (1 - this.flapRate), 4, dt);
      rake = this.rake = damp(this.rake, 0, 6, dt);
    } else this.netAnim = this.state === 'breath' ? breath : this.tuck;
    const yawRate = dt > 1e-5 ? wrapPI(this.yaw - this.prevYaw) / dt : 0;
    this.prevYaw = this.yaw;
    const rise = this.rising > 0 ? 1 : 0;
    const tuck = this.tuck;
    // ---- wing beat: phase speed and amplitude from flapRate
    const fr = this.flapRate;
    this.flapPh += dt * TAU * lerp(0.35, 2.1, fr);
    if (this.flapPh > TAU * 1000) this.flapPh -= TAU * 1000;
    this.flapAmp = damp(this.flapAmp, lerp(0.05, 0.85, fr) * (1 - tuck) * (1 - rise), 4, dt);
    const ph = this.flapPh, A = this.flapAmp;
    const down = Math.sin(ph);                                    // + = wings above the mid stroke
    if (A > 0.4 && this._lastFlap > 0 && down <= 0) g.audio?.play?.('whoosh', this.center, { volume: 0.18 + 0.2 * A, pitch: 0.42 + Math.random() * 0.08 });
    this._lastFlap = down;
    // spread: folded while rising out of the circle, partly folded in the dive
    this.fold = damp(this.fold, rise ? 1 : 0.62 * tuck, rise ? 20 : 3, dt);
    const fold = this.fold;
    // ---- body attitude (applied at the body centre) + heave from the beat
    const b = this.trunk, flinch = this.flinch;
    this.forward(_f);
    const flF = flinch.x * _f.x + flinch.z * _f.z, flR = flinch.x * _f.z - flinch.z * _f.x;
    b.pos.y = BODY_Y - 0.07 * A * Math.cos(ph) + (rise ? -0.1 : 0);
    b.rx = this.pitch - flF * 0.3 + (rise ? 0.25 : 0);
    b.rz = this.bank + flR * 0.3;
    this.chest.rx = 0.03 * Math.sin(t * 1.7) + 0.04 * A * Math.cos(ph);
    this.hips.rx = -0.05 * A * Math.cos(ph) + 0.15 * rake;
    // ---- wings
    for (const w of this.wings) {
      const s = w.s;
      // sweep (+ = back) per joint: spread glide -> tucked dive / folded
      const hSweep = lerp(-0.18, 0.62, fold), eSweep = lerp(0.5, 0.9, fold), wSweep = lerp(-0.35, 0.2, fold);
      const lift = lerp(0.1, 0.32, fold) + A * Math.sin(ph) + (rise ? 0.9 : 0);
      w.sh.ry = -s * hSweep;
      w.sh.rz = s * lift;
      w.sh.rx = 0.12 * A * Math.cos(ph) - 0.08;                   // angle of attack through the stroke
      w.el.ry = -s * (eSweep + 0.25 * A * Math.max(0, Math.cos(ph + 0.6)));
      w.el.rz = s * (0.35 * A * Math.sin(ph - 0.7) - 0.05);
      w.wr.ry = -s * (wSweep + 0.35 * A * Math.max(0, Math.cos(ph + 0.3)));
      w.wr.rz = s * (0.3 * A * Math.sin(ph - 1.1) - 0.06 - 0.25 * fold);
      const spread = 1 - fold * 0.85 - 0.2 * A * Math.max(0, Math.cos(ph + 0.3));
      for (let i = 0; i < 3; i++) {
        const f = w.fingers[i], ang = lerp(F_SHUT[i], F_OPEN[i], spread);
        f.ry = -s * ang; f.rz = s * (-0.04 - 0.05 * i + 0.12 * A * Math.sin(ph - 1.4 - 0.2 * i));
        f.rx = 0.05 * i;
      }
      for (const sp of w.subs) {
        const a0 = lerp(F_SHUT[sp.w], F_OPEN[sp.w], spread), a1 = lerp(F_SHUT[sp.w + 1], F_OPEN[sp.w + 1], spread);
        const f0 = w.fingers[sp.w], f1 = w.fingers[sp.w + 1];
        sp.b.ry = -s * lerp(a0, a1, sp.t);
        sp.b.rz = lerp(f0.rz, f1.rz, sp.t); sp.b.rx = lerp(f0.rx, f1.rx, sp.t);
        sp.c.gscale = lerp(0.72, 1, spread);
      }
      w.mc.ry = w.fingers[2].ry; w.mc.rz = w.fingers[2].rz; w.mc.rx = w.fingers[2].rx;
      w.mC.gscale = lerp(0.45, 1, spread); w.mF.gscale = lerp(0.5, 1, 1 - fold);
    }
    // ---- neck + head: look at the prey (breath aims the whole neck), else along the flight path
    let hy = 0, hp = 0;
    const tg = this.target;
    if (tg && tg.alive && !this.puppet && !this._mounted) {
      tg.getAimPoint ? tg.getAimPoint(_a) : _a.copy(tg.center || tg.position);
      const dx = _a.x - this.head.wp.x, dz = _a.z - this.head.wp.z;
      hy = clamp(wrapPI(Math.atan2(-dx, -dz) - this.yaw), -1.1, 1.1) * (this.state === 'breath' || this.state === 'swoop' ? 1 : 0.6);
      hp = clamp(Math.atan2(_a.y - this.head.wp.y, Math.hypot(dx, dz)) - this.pitch, -1.2, 0.5) * (this.state === 'breath' || this.state === 'swoop' ? 1 : 0.5);
    } else {
      hy = clamp(-yawRate * 0.35, -0.5, 0.5) + 0.25 * Math.sin(t * 0.4 + this.seed) * (1 - fr);
      hp = -this.pitch * 0.4 - (this._mounted ? 0.25 * breath : 0);
    }
    this.headYaw = damp(this.headYaw, hy, 4, dt); this.headPitch = damp(this.headPitch, hp, 4, dt);
    const nk = this.neck, hy2 = this.headYaw, hp2 = this.headPitch;
    const curl = 0.25 * rise - 0.12 * tuck;
    const NW = [0.15, 0.17, 0.2, 0.22, 0.2];
    for (let i = 0; i < nk.length; i++) {
      nk[i].ry = hy2 * NW[i] - this.bank * 0.12;
      nk[i].rx = (i === 0 ? 0.32 + curl : i === 1 ? 0.06 : -0.08 - 0.02 * i) + hp2 * NW[i] - 0.05 * A * Math.cos(ph - 0.8 - 0.4 * i) - (i === 0 ? this.chest.rx : 0);
      nk[i].rz = -this.bank * 0.1;
    }
    this.head.ry = hy2 * 0.06; this.head.rx = -0.06 + hp2 * 0.06 - 0.35 * rise - curl * 0.4;
    // jaw: open in the breath, a growl now and then
    const growl = Math.max(0, Math.sin(t * 0.7 + this.seed) - 0.9) * 4;
    this.gape = damp(this.gape, Math.max(breath * 0.95, 0.15 * growl, 0.35 * rake), 10, dt);
    this.jaw.rx = -this.gape * 0.7;
    // ---- tail: streams behind, swings out of turns, waves with the beat, hangs while hovering
    this.tailYaw = damp(this.tailYaw, clamp(yawRate * 0.35, -0.6, 0.6), 3, dt);
    this.tailPitch = damp(this.tailPitch, clamp(this.pitch * 0.5 + 0.25 * breath - 0.1 * tuck + 0.4 * rise, -0.4, 0.6), 3, dt);
    for (let i = 0; i < this.tail.length; i++) {
      const tb = this.tail[i], lag = ph - 1.2 - 0.55 * i;
      tb.ry = this.tailYaw * (0.18 + 0.04 * i) + 0.06 * Math.sin(t * 1.3 + i * 0.7 + this.seed) * (1 - tuck);
      tb.rx = this.tailPitch * (i < 3 ? 0.25 : 0.08) + 0.06 * A * Math.sin(lag) + (rise ? 0.12 : 0) - (i === 0 ? 0.08 : 0);
      tb.rz = this.bank * 0.06;
    }
    // ---- legs: tucked in flight, thrown forward for the rake, standing while rising from the circle
    for (const l of this.legs) {
      const s = l.side, st = rise ? 1 : 0;
      l.upper.rx = lerp(lerp(-0.85, 0.95, rake), 0.4, st); l.upper.rz = s * lerp(0.12, 0.08, st);
      l.lower.rx = lerp(lerp(-0.45, -0.25, rake), -0.85, st);
      l.foot.rx = lerp(lerp(-0.25, 0.3, rake), 0.95, st);
      l.toe.rx = lerp(lerp(1.1, -0.6 + 0.4 * Math.sin(t * 9) * rake, rake), -0.5, st);
    }
    // ---- glow: eyes steady, throat and maw flare with the breath, vents pulse
    const heat = Math.max(breath, 0.25 * growl);
    this.maw.gscale = 0.2 + 2.6 * heat;
    for (let i = 0; i < this.throat.length; i++) this.throat[i].gscale = 0.5 + 1.8 * heat * (0.7 + 0.15 * i);
    this.rig.setGlowLevel(1 + 0.8 * heat + 0.1 * Math.sin(t * 2.3));
    // ---- fire: flames from the mouth while breathing (also on puppets and when mounted: visual only)
    if (breath > 0.05 && g.particles?.emit) this._breathFx(dt, breath);
    else if (!this.puppet && Math.random() < dt * 1.5 * (0.3 + heat)) { this.mouthWorld(_m); g.particles?.emit?.('ember', _m, 1, IDLE_P); }
  }

  /** Flame particles from the mouth along the head's forward axis (no gameplay). */
  _breathFx(dt, k) {
    const g = this.game, P = g.particles;
    this.mouthWorld(_m);
    _hd.set(0, 0, -1).applyQuaternion(this.head.wq);
    FIRE_P.dir.copy(_hd); EMBER_P.dir.copy(_hd); SMOKE_P.dir.copy(_hd);
    let n = dt * 70 * k, c = n | 0;
    if (Math.random() < n - c) c++;
    if (c > 0) { FIRE_P.size[0] = 0.12; FIRE_P.size[1] = 0.28; P.emit('fire', _m, c, FIRE_P); }
    _t.copy(_m).addScaledVector(_hd, 1.6);
    if (Math.random() < dt * 40 * k) { FIRE_P.size[0] = 0.3; FIRE_P.size[1] = 0.55; P.emit('fire', _t, 1, FIRE_P); }
    if (Math.random() < dt * 18 * k) P.emit('ember', _m, 1, EMBER_P);
    if (Math.random() < dt * 5 * k) { _t.copy(_m).addScaledVector(_hd, 5); P.emit('smoke', _t, 1, SMOKE_P); }
    this._lightT -= dt;
    if (this._lightT <= 0) { this._lightT = 0.15; _t.copy(_m).addScaledVector(_hd, 2.2); g.vfx?.light?.(_t, 0xff8a3a, 30 * k, 0.2); }
  }
}
