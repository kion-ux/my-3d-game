// Spirit knight 鎧霊 (summoned ally, ~2.05 m to the crest): an empty suit of polished plate animated by a pale-gold
// spirit light that leaks from every joint. Sculpted from compound chunks: great helm (crown, brow band, face plate
// with a recessed visor slit that glows, vertical face ridge, rivets, a crested fin on top), two-lame gorget, keeled
// cuirass with a plackart and gilded neckline / keel trim, besagews, waist faulds, layered pauldrons (cap + three
// lames), rerebraces, winged couters, vambraces, gauntlets with knuckle plates and a thumb, tassets on the thighs,
// cuisses with front plates, winged poleyns, ridged greaves, laminated sabatons with pointed toes, a kite shield
// (bowed face, boss, gilded rim and cross, a glowing spirit sigil) strapped to the left forearm and a longsword (two
// bevels with a fuller between them, a faint rune in the fuller, crossguard with drooping quillons, leather grip,
// wheel pommel) in the right gauntlet.
//
// AI: on its summoner's team. Keeps to a guard spot between the summoner and the nearest hostile (summoner + 1.6-3.2 m
// toward the threat), facing it with the shield raised; engages anything that comes within 5 m of the summoner or
// 4 m of itself, slashes (wind-up 0.38 s, strike 0.16 s, recover 0.42 s: 14 cut, cleaves every hostile in the
// arc), otherwise follows its summoner at heel (runs when left behind). 120 hp, 2.6 m/s, crumbles after 75 s.
// Shield: a duck-typed ward (ShieldWard below) registered in spells.wards while the shield is raised: projectiles,
// beams and rift blades of hostile owners stop on the disc in front of the knight (frontal ~120 degree arc; from
// behind the body is hit first). absorb(): frontal elemental damage x0.3, frontal melee x0.6 while guarding.
// Losing the left (shield) arm drops the shield (no ward any more); the sword arm deals x0.6.
//
// PUPPETS (online, opts.puppet): netFlags() = ATTACK 1 while slashing | GUARD 8 while the shield is raised; netAnim =
// slash phase 0..1 (0 when not slashing). The puppet replays the slash from the phase, raises its shield from the
// GUARD bit (and keeps a ward up then, so the other player's shots stop on the shield as they do on the owner's game)
// and walks from its velocity. Puppets never deal damage.
import * as THREE from 'three';
import { Actor } from './Actor.js';
import { gen } from './chunks.js';
import { Gait } from './ChunkRig.js';
import { MAT, GLOW } from './ChunkRender.js';
import { sheet, part, mirrorParts, toY, aim, fan } from './parts.js';
import { clamp, damp, lerp, makeRng, wrapPI } from '../core/math.js';
import { allyTarget } from './allyAI.js';
import { anchorFor, leashFor, focusOf } from './allyOrders.js';

const H = Math.PI / 2;
const STEEL = 0xa9b2bd, GOLD = 0xd0ad62, LEATHER = 0x4a3424, SPIRIT = 0xffe3a6;
const WIND = 0.38, STRIKE = 0.16, RECOVER = 0.42, SLASH_T = WIND + STRIKE + RECOVER, SLASH = 14, REACH = 2.0;
const SHIELD_R = 0.55, SHIELD_ROLL = [-0.2, -0.4];          // shield roll about its face normal (relaxed, raised)
const _v = new THREE.Vector3(), _f = new THREE.Vector3(), _d = new THREE.Vector3(), _n = new THREE.Vector3();
const _NZ = new THREE.Vector3(0, 0, -1);
const ease = (t) => { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); };
const SPARK = { color: new THREE.Color(SPIRIT) };
const WISP = { dir: new THREE.Vector3(0, 1, 0), spread: 0.6, speed: [0.2, 0.7], size: [0.03, 0.07], life: [0.6, 1.2], color: new THREE.Color(SPIRIT) };

/**
 * Vertical loft: convex hull of rings around +Y. rings: [{ y, w (half x), d (half z), n = 8, pow = 2 (2 ellipse .. 4
 * boxy), f = 1 / b = 1 (scale of the front -Z / back half), x = 0, z = 0, a0 (first vertex angle; PI/2 puts vertices on
 * the front and back centre line: keels) }]. o: { seed, jitter = 0.01 (fraction), top / bottom: [x, y, z] extra points }.
 */
function vloft(rings, o = {}) {
  const rng = makeRng(o.seed ?? 1), jit = o.jitter ?? 0.01, out = [];
  for (const r of rings) {
    const n = r.n ?? 8, pw = 2 / (r.pow ?? 2), a0 = r.a0 ?? Math.PI / n;
    for (let i = 0; i < n; i++) {
      const a = a0 + (i / n) * Math.PI * 2, c = Math.cos(a), s = Math.sin(a);
      let z = Math.sign(s) * Math.pow(Math.abs(s), pw) * r.d;
      z *= z < 0 ? (r.f ?? 1) : (r.b ?? 1);
      const x = Math.sign(c) * Math.pow(Math.abs(c), pw) * r.w;
      out.push((r.x ?? 0) + x * (1 + jit * (rng() * 2 - 1)), r.y, (r.z ?? 0) + z * (1 + jit * (rng() * 2 - 1)));
    }
  }
  for (const k of ['top', 'bottom', 'extra']) if (o[k]) out.push(...o[k]);
  return out;
}

/**
 * The knight's shield as a ward (duck-typed like spells/ward.js Ward: wardHit reads lowered / owner / center / normal /
 * radius; Projectiles reads canParry / raisedAt / parryWindow / onBlock / onParry / local; Spells.update calls
 * update (false = dispose), clear() calls dispose, forgetOwner calls lower). The knight writes center / normal /
 * lowered every frame from its shield bone. A spells.clear() (mode change, world reset) disposes it: the knight then
 * crumbles (expire) instead of raising a ward the reset just removed.
 */
class ShieldWard {
  constructor(knight) {
    this.kind = 'ward'; this.knight = knight; this.game = knight.game; this.spells = knight.game.spells || null;
    this.owner = knight; this.authority = !knight.puppet; this.local = false;
    this.canParry = false; this.parryWindow = 0; this.raisedAt = -1e9;
    this.radius = SHIELD_R * knight.scale; this.center = new THREE.Vector3(); this.normal = new THREE.Vector3(0, 0, -1);
    this.lowered = true; this.listed = false; this.self = false;
  }
  onBlock(p, point) { this.knight._onBlock(point); }
  onParry(p, point) { this.knight._onBlock(point); }
  lower() { this.lowered = true; }
  update() { const k = this.knight; return !!(k.alive && !k.removed && !k._disposed); }
  dispose() {
    const l = this.spells?.wards, i = l ? l.indexOf(this) : -1;
    if (i >= 0) l.splice(i, 1);
    // disposed by someone else (spells.clear() on a mode change / world reset): the knight's world is gone too
    if (!this.self && this.listed) this.knight._wardCleared = true;
    this.listed = false; this.lowered = true;
  }
  /** The knight's own teardown (death, dispose). */
  release() { this.self = true; this.dispose(); }
}

export class SpiritKnight extends Actor {
  static def = {
    ...Actor.def, name: '鎧霊', hp: 120, radius: 0.42, height: 2.0, mass: 300, speed: 2.6, turn: 4.2, team: 'player',
    glow: SPIRIT, thinkHz: 8, sight: 30, rise: 1.0, aim: 0.6, dmgMul: { shock: 1.25 }, grabbable: false,
    hitBurst: 'stoneChips', hitSound: 'stone_hit', deathSound: 'stone_break',
  };

  constructor(sys, type, pos, opts = {}) { super(sys, type, pos, { life: 75, ...opts }); }

  // ------------------------------------------------------------------ chunks
  static prepare(lib) {
    let seed = 900;
    const POL = { round: 0.3, rough: 0.005, soft: 0.3 };                  // polished plate
    const pl = (w, h, t, at, rot, o = {}) => part(gen.plate(w, h, t, { bow: o.bow ?? 0.3, taper: o.taper ?? 1, jitter: 0.02, seed: seed++ }), at, rot, { detail: 1, ...POL, shade: o.shade ?? 1 });
    const pr = (len, r0, r1, at, rot, o = {}) => part(gen.prism(len, r0, r1, { sides: o.sides ?? 7, rings: o.rings ?? 2, jitter: 0.02, bulge: o.bulge ?? 0, oval: o.oval ?? 1, up: !!o.up, cap: o.cap ?? 0.3, seed: seed++ }), at, rot, { detail: 1, ...POL, shade: o.shade ?? 1 });
    const bb = (rx, ry, rz, at, rot = null, o = {}) => part(gen.boulder(rx, ry, rz, { n: o.n ?? 12, jitter: 0.03, flat: o.flat ?? 0, seed: seed++ }), at, rot, { detail: 1, ...POL, shade: o.shade ?? 1 });
    const vl = (rings, at = null, o = {}) => part(vloft(rings, { seed: seed++, ...o }), at, null, { detail: o.detail ?? 2, ...POL, shade: o.shade ?? 1 });
    // a thin rod between two points (trims, rims)
    const rod = (a, b, r, o = {}) => { const dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2]; return part(gen.prism(Math.hypot(dx, dy, dz), r, r * (o.taper ?? 1), { sides: o.sides ?? 5, rings: 2, up: true, jitter: 0, cap: 0.4, seed: seed++ }), a, toY(dx, dy, dz), { detail: 0, ...POL }); };

    // ---- great helm (head bone = top of the neck). Crown and face plate leave a recessed slit at y 0.072..0.098.
    lib.defineCompound('sk.helm', [
      vl([{ y: 0.098, w: 0.128, d: 0.138, f: 1.08, pow: 2.3 }, { y: 0.24, w: 0.13, d: 0.14, f: 1.04, pow: 2.3 }, { y: 0.285, w: 0.1, d: 0.11, n: 6 }], null, { top: [0, 0.298, 0.005] }),
      vl([{ y: -0.065, w: 0.116, d: 0.126, f: 1.14, a0: H }, { y: 0.02, w: 0.125, d: 0.134, f: 1.16, a0: H }, { y: 0.072, w: 0.124, d: 0.132, f: 1.05, a0: H }]),
      vl([{ y: 0.06, w: 0.112, d: 0.12 }, { y: 0.112, w: 0.112, d: 0.12 }], null, { shade: 0.35, detail: 1 }),   // dark core behind the slit
    ], { ...POL, hull: true });
    // gilded brow band, vertical face ridge with a cross bar, rivets
    lib.defineCompound('sk.helmTrim', [
      vl([{ y: 0.098, w: 0.134, d: 0.146, f: 1.08, n: 10 }, { y: 0.128, w: 0.134, d: 0.146, f: 1.07, n: 10 }], null, { detail: 1 }),
      rod([0, -0.058, -0.143], [0, 0.07, -0.152], 0.011),
      rod([-0.06, 0.012, -0.144], [0.06, 0.012, -0.144], 0.008),
      ...fan(6, (i, t) => bb(0.011, 0.011, 0.008, [Math.sin(-1.2 + 2.4 * t) * 0.142, 0.113, -Math.cos(-1.2 + 2.4 * t) * 0.152], null, { n: 8 })),
    ], { ...POL, hull: false });
    // crest: a swept fin along the crown (outline x = forward)
    lib.defineCompound('sk.crest', [
      part(sheet([[0.11, 0], [0.08, 0.06], [0.0, 0.105], [-0.1, 0.115], [-0.18, 0.08], [-0.2, 0.02], [-0.13, 0]], 0.022, { edge: 0.5 }), [0, 0.285, 0.0], [0, H, 0], { detail: 1, ...POL }),
      part(sheet([[0.08, 0], [0.0, 0.06], [-0.12, 0.07], [-0.17, 0.0]], 0.05), [0, 0.282, 0.0], [0, H, 0], { detail: 1, ...POL, shade: 0.85 }),
    ], { ...POL });
    lib.define('sk.slit', gen.boulder(0.058, 0.011, 0.018, { n: 12, jitter: 0.02, seed: 951 }), { soft: 1, rough: 0, round: 0.8 });

    // ---- torso (chest bone)
    lib.defineCompound('sk.gorget', [
      vl([{ y: 0.19, w: 0.21, d: 0.165, n: 10 }, { y: 0.245, w: 0.16, d: 0.13, n: 10 }], null, { detail: 1 }),
      vl([{ y: 0.24, w: 0.138, d: 0.118, n: 10 }, { y: 0.315, w: 0.106, d: 0.098, n: 10 }], null, { detail: 1, shade: 1.06 }),
    ], { ...POL });
    lib.defineCompound('sk.cuirass', [
      vl([{ y: -0.27, w: 0.168, d: 0.122, f: 1.06, n: 6, a0: H }, { y: -0.05, w: 0.2, d: 0.135, f: 1.18, n: 6, a0: H },
        { y: 0.14, w: 0.236, d: 0.146, f: 1.14, n: 6, a0: H }, { y: 0.225, w: 0.2, d: 0.13, f: 1.0, n: 6, a0: H }]),
      pl(0.27, 0.17, 0.02, [0, -0.17, -0.128], [0.12, 0, 0], { bow: 0.38, taper: 1.12 }),            // plackart
      ...fan(2, (i) => bb(0.07, 0.07, 0.025, [(i ? 1 : -1) * 0.185, 0.07, -0.118], [0, (i ? -1 : 1) * 0.5, 0], { n: 10, flat: 0.4, shade: 1.05 })),   // besagews
    ], { ...POL });
    lib.defineCompound('sk.cuirassTrim', [
      rod([-0.12, 0.205, -0.115], [0, 0.17, -0.16], 0.01),
      rod([0, 0.17, -0.16], [0.12, 0.205, -0.115], 0.01),
      rod([0, 0.165, -0.165], [0, -0.06, -0.162], 0.011),
      rod([0, -0.07, -0.16], [0, -0.25, -0.132], 0.009),
    ], { ...POL, hull: false });
    // ---- waist faulds (pelvis bone)
    lib.defineCompound('sk.faulds', [
      vl([{ y: 0.125, w: 0.178, d: 0.128, f: 1.04 }, { y: 0.045, w: 0.198, d: 0.14, f: 1.06 }], null, { detail: 1 }),
      vl([{ y: 0.05, w: 0.2, d: 0.143, f: 1.06 }, { y: -0.04, w: 0.216, d: 0.152, f: 1.08 }], null, { detail: 1, shade: 0.95 }),
      vl([{ y: -0.035, w: 0.2, d: 0.14, f: 1.06 }, { y: -0.1, w: 0.19, d: 0.135, f: 1.06 }], null, { detail: 1, shade: 0.9 }),
    ], { ...POL });

    // ---- arms (right side; the left is the mirror). Bones: shoulder joint, elbow joint, wrist, all along -Y.
    const pauldron = [
      part(vloft([{ y: -0.05, w: 0.128, d: 0.12 }, { y: 0.02, w: 0.12, d: 0.113 }, { y: 0.055, w: 0.08, d: 0.078, n: 6 }], { seed: seed++, top: [0, 0.066, 0] }), [0.04, 0.03, 0], [0, 0, -0.45], { detail: 2, ...POL }),   // domed cap
      ...fan(2, (i) => part(vloft([{ y: 0, w: 0.1 - 0.007 * i, d: 0.095 - 0.007 * i, n: 10 }, { y: -0.048, w: 0.096 - 0.007 * i, d: 0.091 - 0.007 * i, n: 10 }], { seed: seed++ }), [0.038 + 0.006 * i, -0.06 - 0.052 * i, 0], [0, 0, -0.22 + 0.06 * i], { detail: 1, ...POL, shade: 0.96 - 0.03 * i })),
      pl(0.1, 0.07, 0.014, [-0.03, 0.105, 0.0], aim([0, 1, 0], [0.25, 0.15, -1]), { bow: 0.25, shade: 0.94 }),     // upstanding neck guard
    ];
    lib.defineCompound('sk.pauldronR', pauldron, { ...POL });
    lib.defineCompound('sk.pauldronL', mirrorParts(pauldron), { ...POL });
    lib.defineCompound('sk.rerebrace', [pr(0.25, 0.058, 0.052, [0, -0.06, 0], null)], { ...POL });
    const couter = [
      bb(0.058, 0.06, 0.052, [0, 0.0, 0.012], null, { n: 12 }),
      pl(0.1, 0.11, 0.014, [0.052, 0.0, 0.0], aim([0, 1, 0.2], [1, 0, 0.25]), { bow: 0.45 }),                     // fan wing
      bb(0.025, 0.025, 0.02, [0, 0.0, 0.065], null, { n: 8, shade: 0.9 }),
    ];
    lib.defineCompound('sk.couterR', couter, { ...POL });
    lib.defineCompound('sk.couterL', mirrorParts(couter), { ...POL });
    lib.defineCompound('sk.vambrace', [pr(0.21, 0.05, 0.043, [0, -0.045, 0], null, { oval: 0.9 })], { ...POL });
    const gauntlet = [
      pr(0.085, 0.044, 0.06, [0, -0.03, 0], null, { up: true, sides: 8 }),                                       // flared cuff
      part(gen.slab(0.075, 0.1, 0.095, { bevel: 0.45, taper: 0.9, jitter: 0.03, seed: seed++ }), [0, -0.085, -0.005], null, { detail: 1, ...POL }),
      ...fan(3, (i) => pl(0.085, 0.035, 0.012, [0.042, -0.06 - 0.03 * i, -0.004], aim([0, -1, 0], [1, 0, 0]), { bow: 0.4, shade: 1.04 })),   // knuckle lames
      pr(0.06, 0.017, 0.014, [-0.025, -0.06, -0.045], toY(-0.2, -0.5, -1), { up: true, sides: 5 }),              // thumb
    ];
    lib.defineCompound('sk.gauntletR', gauntlet, { ...POL });
    lib.defineCompound('sk.gauntletL', mirrorParts(gauntlet), { ...POL });

    // ---- legs (thigh / shin bones along -Y from hip / knee, front = -Z; foot bone at the ankle, sole below)
    const tasset = fan(3, (i) => pl(0.17 - 0.015 * i, 0.1, 0.016, [0.025, -0.005 - 0.07 * i, -0.095 - 0.008 * i], [0.06, 0.32, 0], { bow: 0.35, shade: 1 - 0.035 * i }));
    lib.defineCompound('sk.tassetR', tasset, { ...POL });
    lib.defineCompound('sk.tassetL', mirrorParts(tasset), { ...POL });
    lib.defineCompound('sk.cuisse', [
      pr(0.36, 0.085, 0.066, [0, -0.06, 0.005], null, { bulge: 0.08 }),
      pl(0.15, 0.3, 0.016, [0, -0.25, -0.06], [0.06, 0, 0], { bow: 0.5, taper: 0.8 }),
    ], { ...POL });
    const poleyn = [
      bb(0.062, 0.066, 0.05, [0, 0.0, -0.04], null, { n: 12 }),
      pl(0.09, 0.1, 0.014, [0.058, 0.0, -0.01], aim([0, 1, 0], [1, 0, -0.3]), { bow: 0.45 }),                    // side wing
      pl(0.1, 0.05, 0.014, [0, 0.07, -0.05], [-0.3, 0, 0], { bow: 0.4, shade: 0.94 }),                           // upper lame
    ];
    lib.defineCompound('sk.poleynR', poleyn, { ...POL });
    lib.defineCompound('sk.poleynL', mirrorParts(poleyn), { ...POL });
    lib.defineCompound('sk.greave', [
      pr(0.4, 0.063, 0.046, [0, -0.04, 0.004], null, { bulge: 0.12, oval: 0.92 }),
      part(vloft([{ y: -0.08, w: 0.012, d: 0.012 }, { y: -0.36, w: 0.01, d: 0.01 }], { extra: [0, -0.12, -0.073, 0, -0.32, -0.056] }), [0, 0, -0.0], null, { detail: 0, ...POL, shade: 1.05 }),   // front ridge
    ], { ...POL });
    const sabaton = [
      part(vloft([{ y: -0.07, w: 0.055, d: 0.1, f: 1.1, z: -0.04, n: 8 }, { y: -0.02, w: 0.058, d: 0.1, f: 1.05, z: -0.04, n: 8 }, { y: 0.04, w: 0.05, d: 0.06, z: 0.0, n: 8 }], { extra: [0, -0.055, -0.205, 0, -0.035, -0.2] }), null, null, { detail: 1, ...POL }),
      ...fan(4, (i, t) => pl(0.1 - 0.012 * i, 0.045, 0.012, [0, 0.035 - 0.022 * i, -0.025 - 0.04 * i], [H - 0.55 - 0.2 * t, 0, 0], { bow: 0.45, shade: 1.04 - 0.02 * i })),
    ];
    lib.defineCompound('sk.sabaton', sabaton, { ...POL });

    // ---- kite shield (shieldHold bone: +Y = shield up, convex face toward -Z)
    const KITE = [[-0.29, 0.36], [-0.22, 0.43], [0, 0.46], [0.22, 0.43], [0.29, 0.36], [0.26, 0.05], [0.16, -0.25], [0.06, -0.44], [0, -0.5], [-0.06, -0.44], [-0.16, -0.25], [-0.26, 0.05]];
    const bowZ = (x, y) => 0.07 * (x / 0.29) * (x / 0.29) + 0.02 * (y / 0.5) * (y / 0.5);
    lib.defineCompound('sk.shield', [
      part(sheet(KITE, 0.032, { bow: 0.07, bowY: 0.02 }), null, null, { detail: 1, round: 0.25, rough: 0.004, soft: 0.25 }),
      bb(0.075, 0.075, 0.045, [0, 0.12, -0.02], null, { n: 14, flat: 0.5, shade: 1.1 }),                         // boss
    ], { ...POL });
    const rim = [];
    for (let i = 0; i < KITE.length; i++) {
      const a = KITE[i], b = KITE[(i + 1) % KITE.length];
      rim.push(rod([a[0], a[1], bowZ(a[0], a[1]) - 0.018], [b[0], b[1], bowZ(b[0], b[1]) - 0.018], 0.016, { sides: 4 }));
    }
    rim.push(rod([0, 0.44, -0.03], [0, -0.47, -0.03], 0.013, { sides: 4 }), rod([-0.27, 0.12, bowZ(0.27, 0.12) - 0.03], [0.27, 0.12, bowZ(0.27, 0.12) - 0.03], 0.013, { sides: 4 }));
    rim.push(bb(0.04, 0.04, 0.03, [0, 0.12, -0.06], null, { n: 10 }));                                          // boss cap
    lib.defineCompound('sk.shieldRim', rim, { ...POL, hull: false });
    lib.defineCompound('sk.sigil', [
      part([0, 0.11, 0, 0, -0.11, 0, 0.022, 0, 0, -0.022, 0, 0, 0, 0, -0.008, 0, 0, 0.008], null, null, { detail: 0, soft: 1, rough: 0, round: 0 }),
      part([0.08, 0, 0, -0.08, 0, 0, 0, 0.02, 0, 0, -0.02, 0, 0, 0, -0.008, 0, 0, 0.008], null, null, { detail: 0, soft: 1, rough: 0, round: 0 }),
    ], { hull: false, soft: 1, rough: 0, round: 0 });

    // ---- longsword (crossguard at the origin, blade along +Y, grip along -Y)
    lib.defineCompound('sk.blade', [
      part(sheet([[-0.031, 0.0], [0.031, 0.0], [0.027, 0.74], [0.015, 0.86], [0, 0.94], [-0.015, 0.86], [-0.027, 0.74]], 0.009, { edge: 0.35 }), null, null, { detail: 0, round: 0.1, rough: 0.002, soft: 0.2 }),
      part(gen.slab(0.009, 0.7, 0.014, { bevel: 0.4, taper: 0.7, jitter: 0, seed: seed++ }), [-0.012, 0.37, 0], null, { detail: 0, round: 0.2, rough: 0.002, soft: 0.2, shade: 1.08 }),
      part(gen.slab(0.009, 0.7, 0.014, { bevel: 0.4, taper: 0.7, jitter: 0, seed: seed++ }), [0.012, 0.37, 0], null, { detail: 0, round: 0.2, rough: 0.002, soft: 0.2, shade: 1.08 }),
      part(gen.slab(0.05, 0.05, 0.016, { bevel: 0.3, jitter: 0, seed: seed++ }), [0, 0.025, 0], null, { detail: 0, ...POL }),   // ricasso
    ], { ...POL });
    lib.defineCompound('sk.hilt', [
      rod([-0.11, -0.012, 0], [0.11, -0.012, 0], 0.014, { sides: 6 }),
      rod([0.108, -0.012, 0], [0.135, -0.04, 0], 0.012, { sides: 6, taper: 0.7 }),
      rod([-0.108, -0.012, 0], [-0.135, -0.04, 0], 0.012, { sides: 6, taper: 0.7 }),
      bb(0.026, 0.02, 0.02, [0, -0.012, 0], null, { n: 10 }),
      part(gen.prism(0.024, 0.034, 0.034, { sides: 10, rings: 2, up: true, cap: 0.1, jitter: 0, seed: seed++ }), [0, -0.255, -0.012], [H, 0, 0], { detail: 1, ...POL }),   // wheel pommel
      bb(0.012, 0.012, 0.012, [0, -0.29, 0], null, { n: 8 }),
    ], { ...POL, hull: false });
    lib.defineCompound('sk.grip', [pr(0.2, 0.017, 0.015, [0, -0.025, 0], null, { sides: 6, cap: 0.2 })], { round: 0.4, rough: 0.02, soft: 0.6 });
    lib.define('sk.rune', gen.slab(0.005, 0.5, 0.0115, { bevel: 0.3, jitter: 0, seed: 961 }), { soft: 1, rough: 0, round: 0.3 });
  }

  // ------------------------------------------------------------------ rig
  build() {
    const rig = this.rig, R = rig.root, gc = SPIRIT;
    const steel = (k = 1, o = {}) => ({ tint: new THREE.Color(STEEL).multiplyScalar(k * (0.96 + Math.random() * 0.08)), mat: MAT.METAL, piece: 'iron', glow: 0.06, ...o });
    const gold = (o = {}) => ({ tint: new THREE.Color(GOLD), mat: MAT.METAL, piece: 'iron', glow: 0.05, ...o });
    const halo = (bone, x, y, z, s, level = 0.9) => rig.glow(bone, 'fx.orb', x, y, z, gc, { s, mode: GLOW.HALO, level });

    const pelvis = this.pelvis = rig.bone('pelvis', R, 0, 1.0, 0);
    const spine = this.spine = rig.bone('spine', pelvis, 0, 0.12, 0);
    const chest = this.chest = rig.bone('chest', spine, 0, 0.28, 0);
    const neck = this.neck = rig.bone('neck', chest, 0, 0.27, 0);
    const head = this.head = rig.bone('head', neck, 0, 0.08, -0.01);
    // torso + helm
    rig.add(chest, 'sk.cuirass', 0, 0, 0, 0, 0, 0, steel(1));
    rig.add(chest, 'sk.cuirassTrim', 0, 0, 0, 0, 0, 0, gold());
    rig.add(chest, 'sk.gorget', 0, 0, 0, 0, 0, 0, steel(0.96));
    rig.add(pelvis, 'sk.faulds', 0, 0, 0, 0, 0, 0, steel(0.94));
    rig.add(head, 'sk.helm', 0, 0, 0, 0, 0, 0, steel(1.04));
    rig.add(head, 'sk.helmTrim', 0, 0, 0, 0, 0, 0, gold());
    rig.add(head, 'sk.crest', 0, 0, 0, 0, 0, 0, gold({ loose: true, lag: 0.015 }));
    this.slits = [-1, 1].map((s) => rig.glow(head, 'sk.slit', 0.05 * s, 0.085, -0.114, gc, { level: 2.6, ry: -0.4 * s }));
    halo(chest, 0, 0.29, 0, 0.1, 0.55);                                    // neck gap
    halo(spine, 0, 0.02, 0, 0.17, 0.38);                                   // waist gap
    // arms
    this.arms = [];
    for (const s of [-1, 1]) {
      const sd = s > 0 ? 'R' : 'L';
      const sh = rig.bone('shoulder', chest, 0.27 * s, 0.165, 0.02), el = rig.bone('elbow', sh, 0, -0.31, 0), ha = rig.bone('hand', el, 0, -0.28, 0);
      rig.add(sh, 'sk.pauldron' + sd, 0, 0, 0, 0, 0, 0, steel(1.02, { loose: true, lag: 0.02 }));
      rig.add(sh, 'sk.rerebrace', 0, 0, 0, 0, 0, 0, steel(0.9));
      rig.add(el, 'sk.couter' + sd, 0, 0, 0, 0, 0, 0, steel(1));
      rig.add(el, 'sk.vambrace', 0, 0, 0, 0, 0, 0, steel(0.95));
      rig.add(ha, 'sk.gauntlet' + sd, 0, 0, 0, 0, 0, 0, steel(0.98));
      halo(sh, 0, -0.05, 0, 0.075, 0.8);
      halo(el, 0, 0.0, 0.0, 0.05, 0.75);
      this.arms.push({ s, sh, el, ha });
    }
    // kite shield strapped to the left forearm: forearm passes behind its upper third; shield face = forearm's -X
    const L = this.arms[0], Rr = this.arms[1];
    const sq = aim([0, 0, -1], [-1, 0, 0]);
    const sb = this.shieldBone = rig.bone('shieldHold', L.el, -0.135, -0.14, 0.12);
    sb.rx = sq[0]; sb.ry = sq[1]; sb.rz = sq[2]; this._shieldRz = sq[2];
    rig.add(sb, 'sk.shield', 0, 0, 0, 0, 0, 0, steel(1.02, { glow: 0.1 }));
    rig.add(sb, 'sk.shieldRim', 0, 0, 0, 0, 0, 0, gold());
    this.sigil = rig.glow(sb, 'sk.sigil', 0, -0.13, -0.03, gc, { level: 1.4 });
    // longsword in the right gauntlet: crossguard just in front of the fist, blade along the hand's -Z
    const sw = this.swordBone = rig.bone('sword', Rr.ha, 0, -0.085, -0.075);
    sw.rx = -H;
    rig.add(sw, 'sk.blade', 0, 0, 0, 0, 0, 0, { tint: new THREE.Color(0xd5dde6), mat: MAT.METAL, piece: 'iron', glow: 0.2 });
    rig.add(sw, 'sk.hilt', 0, 0, 0, 0, 0, 0, gold());
    rig.add(sw, 'sk.grip', 0, 0, 0, 0, 0, 0, { tint: new THREE.Color(LEATHER), mat: MAT.WOOD, piece: 'wood' });
    this.rune = rig.glow(sw, 'sk.rune', 0, 0.42, 0, gc, { level: 0.9 });
    // legs
    const legs = [];
    for (const s of [-1, 1]) {
      const sd = s > 0 ? 'R' : 'L';
      const hip = rig.bone('hip', pelvis, 0.12 * s, -0.06, 0), up = rig.bone('thigh', R), lo = rig.bone('shin', R), ft = rig.bone('foot', R);
      rig.add(up, 'sk.cuisse', 0, 0, 0, 0, 0, 0, steel(0.98));
      rig.add(up, 'sk.tasset' + sd, 0, 0, 0, 0, 0, 0, steel(1.0, { loose: true, lag: 0.02 }));
      rig.add(lo, 'sk.poleyn' + sd, 0, 0, 0, 0, 0, 0, steel(1.03));
      rig.add(lo, 'sk.greave', 0, 0, 0, 0, 0, 0, steel(0.97));
      rig.add(ft, 'sk.sabaton', 0, 0, 0, 0, 0, 0, steel(0.95));
      halo(lo, 0, 0.0, 0.035, 0.05, 0.7);
      legs.push({ hip, upper: up, lower: lo, foot: ft, a: 0.46, b: 0.46, hx: 0.13 * s, hz: 0, group: s > 0 ? 1 : 0 });
    }
    this.gait = new Gait(this, rig, legs, {
      stepLen: 0.8, stepTime: 0.36, lift: 0.13, footY: 0.075,
      onStep: (l) => this.game.audio?.play?.('stone_hit', l.plant, { volume: 0.22, pitch: 1.7 + Math.random() * 0.2 }),
    });
    // state
    this.guard = 0.3; this.blockT = 0; this.cool = 0.4; this.didHit = false; this.swing = 0;
    this.headYaw = 0; this.headPitch = 0; this.shieldLost = false; this.netAnim = 0;
    this.slashes = 0; this.blocks = 0; this.hits = 0; this._wispT = 0;
    this.goal = new THREE.Vector3(); this.guarding = false;
    this.ward = this.game.spells ? new ShieldWard(this) : null;
    if (this.puppet) this.setState('puppet');
  }

  /** Summoner (or the hold point of a hold / stay order: allyOrders.js; default follow = as before). */
  followTarget() { return anchorFor(this); }
  /** Nearest hostile that can be hurt (skips invulnerable players). */
  findTarget() { return allyTarget(this); }

  // ------------------------------------------------------------------ AI
  think(dt) {
    if (this.state === 'slash') return;
    const p = this.position, f = this.followTarget();
    let tg = this.findTarget();
    // leash: threats far from the summoner are not ours to chase
    if (tg && f && tg.position.distanceTo(f.position) > leashFor(this, 18)) { tg = null; this.target = null; }
    this.guarding = !!tg;
    if (!tg) {
      if (!f) { this.stop(); return; }
      // heel: ~2 m from the summoner on the side it already stands on, looking outward
      let bx = p.x - f.position.x, bz = p.z - f.position.z, bd = Math.hypot(bx, bz);
      if (bd < 1e-3) { bx = 1; bz = 0; bd = 1; }
      const dx = f.position.x + (bx / bd) * 2.0 - p.x, dz = f.position.z + (bz / bd) * 2.0 - p.z, d = Math.hypot(dx, dz);
      if (d > 0.9) this.steer(dx, dz, this.def.speed * (d > 7 ? 1.65 : d > 3 ? 1.2 : 0.8));
      else { this.stop(); this.faceYaw = Math.atan2(-bx, -bz) + Math.sin(this.age * 0.25 + this.thinkT * 5) * 0.5; }
      return;
    }
    const tx = tg.position.x - p.x, tz = tg.position.z - p.z, td = this.targetDist;
    const reach = REACH * this.scale + (tg.radius || 0.4);
    const nearSummoner = f ? Math.hypot(tg.position.x - f.position.x, tg.position.z - f.position.z) : 0;
    const engage = !f || td < 4 || nearSummoner < 5 || (focusOf(this) === tg) || f.isOrderAnchor === true;
    if (td <= reach) {
      this.stop(); this.faceTarget(tg);
      if (this.cool <= 0 && Math.abs(wrapPI(this.faceYaw - this.yaw)) < 0.45) this._startSlash();
      return;
    }
    if (engage) { this.steer(tx, tz, this.def.speed * 1.15); return; }
    // guard spot between the summoner and the threat, facing the threat
    const ox = tg.position.x - f.position.x, oz = tg.position.z - f.position.z, od = Math.hypot(ox, oz) || 1;
    const k = clamp(od * 0.5, 1.6, 3.2);
    this.goal.set(f.position.x + (ox / od) * k, p.y, f.position.z + (oz / od) * k);
    const gx = this.goal.x - p.x, gz = this.goal.z - p.z, gd = Math.hypot(gx, gz);
    if (gd > 0.5) this.steer(gx, gz, this.def.speed * (gd > 4 ? 1.4 : 1), true); else this.stop();
    this.faceTarget(tg);
  }

  _startSlash() {
    this.setState('slash'); this.didHit = false; this.stop(); this.slashes++;
    this.game.audio?.play?.('sword_swing', this.center, { volume: 0.55, pitch: 0.8 });
  }

  act(dt) {
    if (this.blockT > 0) this.blockT = Math.max(0, this.blockT - dt * 3);
    if (this.state === 'slash') {
      this.stop();
      if (this.target && this.stateT < WIND) this.faceTarget(this.target);
      if (!this.didHit && this.stateT >= WIND + STRIKE * 0.45) { this.didHit = true; this._slashHit(); }
      if (this.stateT >= SLASH_T) { this.setState('idle'); this.cool = 0.75 + Math.random() * 0.45; }
    } else if (this.cool > 0) this.cool -= dt;
  }

  /** The strike: every hostile in the frontal arc within reach takes the cut; loose debris is knocked away. */
  _slashHit() {
    const g = this.game, p = this.position;
    this.forward(_f);
    g.audio?.play?.('slash', this.center, { volume: 0.7, pitch: 0.9 });
    _v.copy(this.center).addScaledVector(_f, 1.2 * this.scale);
    g.pieces?.applyImpulseSphere?.(_v, 0.8 * this.scale, 7, { dir: _f, coneCos: 0.2, owner: this, damage: 18 });
    for (const c of g.combatants()) {
      if (c === this || !c.alive || !g.isHostile(this, c)) continue;
      const dx = c.position.x - p.x, dz = c.position.z - p.z, d = Math.hypot(dx, dz);
      if (d > REACH * this.scale + 0.15 + (c.radius || 0.4) || Math.abs(c.position.y - p.y) > 2.2) continue;
      if (d > 0.3 && Math.abs(wrapPI(Math.atan2(-dx, -dz) - this.yaw)) > 1.1) continue;
      _d.set(dx, 0, dz); if (d > 1e-3) _d.multiplyScalar(1 / d); else _d.copy(_f);
      const at = c.getAimPoint ? c.getAimPoint(_n) : _n.copy(c.center || c.position);
      const dmg = SLASH * this.dmgScale;
      const applied = g.worldFX ? g.worldFX.damage(c, dmg, 'cut', this, at, _d) : c.damage(dmg, 'cut', this, at, _d);
      if (applied > 0) this.hits++;
      _v.copy(_d).multiplyScalar(3 * (c.mass || 80)); _v.y = 0.8 * (c.mass || 80);
      c.applyImpulse?.(_v);
      g.particles?.burst?.('magicSparkle', at, 0.5, _d, SPARK);
    }
  }

  /** The shield (ward) stopped something. */
  _onBlock(point) {
    const g = this.game, at = point || this.ward?.center || this.center;
    this.blockT = 1; this.blocks++;
    g.audio?.play?.('ward_block', at, { volume: 0.8, pitch: 0.7 });
    g.particles?.burst?.('magicSparkle', at, 0.6, this.ward?.normal, SPARK);
    if (!this.ward?.local) g.vfx?.ring?.(at, this.ward?.normal, { color: SPIRIT, radius: 0.5, life: 0.22, width: 0.05 });
  }

  /** Frontal hits while the shield is up: elemental x0.3, melee x0.6 (a clang instead of a hit). */
  absorb(amount, type, source, point, dir) {
    if (this.shieldLost || this.guard < 0.5 || type === 'fall') return amount;
    const from = point || (source && (source.center || source.position));
    if (!from) return amount;
    if (Math.abs(wrapPI(Math.atan2(-(from.x - this.position.x), -(from.z - this.position.z)) - this.yaw)) > 1.05) return amount;
    if (type === 'impact' || type === 'cut') { this._onBlock(this.ward?.center); return amount * 0.6; }
    this._onBlock(this.ward?.center);
    return amount * 0.3;
  }

  onLimbLost(name, limb, plane, owner) {
    super.onLimbLost(name, limb, plane, owner);
    if (limb && limb.kind === 'shield') { this.shieldLost = true; if (this.ward) this.ward.lowered = true; }
  }

  netFlags() { return (this.state === 'slash' ? 1 : 0) | (this.guard > 0.5 && !this.shieldLost ? 8 : 0); }

  // ------------------------------------------------------------------ frame
  update(dt) {
    if (this._wardCleared && this.alive) { this._wardCleared = false; this.expire(); return; }
    super.update(dt);
    this._syncWard();
  }

  /** Ward follows the shield bone; raised while guarding (owner) or while the GUARD bit is set (puppet). */
  _syncWard() {
    const w = this.ward;
    if (!w) return;
    const up = this.alive && !this.shieldLost && this.guard > 0.5 && this.rising <= 0 && (this.puppet ? (this.netF & 8) !== 0 : true);
    if (up) {
      const sp = this.game.spells;
      if (!w.listed && sp?.wards) { sp.wards.push(w); w.listed = true; }
      const sb = this.shieldBone;
      w.normal.copy(_NZ).applyQuaternion(sb.wq);
      w.center.copy(sb.wp).addScaledVector(w.normal, 0.04 * this.scale);
      if (w.lowered) w.raisedAt = this.game.time.now;
      w.lowered = false;
    } else w.lowered = true;
  }

  dispose() {
    this._disposed = true;
    this.ward?.release();
    super.dispose();
  }

  onDeath() {
    this.ward?.release();
    const g = this.game;
    WISP.color.set(SPIRIT);
    g.particles?.emit?.('magic', this.center, 26, WISP);
  }

  animate(dt) {
    const g = this.gait, t = this.age, tg = this.target;
    const sp = Math.hypot(this.velocity.x, this.velocity.z), run = clamp(sp / this.def.speed, 0, 1.5);
    const breath = Math.sin(t * 1.7 + this.thinkT * 7);
    // slash phase (owner: state clock, puppet: netAnim) -> wind / strike envelopes
    let phase = 0, slashing = false, guardWant;
    if (this.puppet) {
      slashing = (this.netF & 1) !== 0; phase = slashing ? clamp(this.netA || 0, 0, 1) : 0;
      guardWant = (this.netF & 8) ? 1 : 0.3;
    } else {
      slashing = this.state === 'slash'; phase = slashing ? clamp(this.stateT / SLASH_T, 0, 1) : 0;
      guardWant = this.guarding ? 1 : 0.3;
      this.netAnim = phase;
    }
    let wind = 0, strike = 0;
    if (slashing) {
      const T = phase * SLASH_T;
      if (T < WIND) wind = ease(T / WIND);
      else if (T < WIND + STRIKE) { const k = ease((T - WIND) / STRIKE); wind = 1 - k; strike = k; }
      else strike = 1 - ease((T - WIND - STRIKE) / RECOVER);
      guardWant = Math.min(guardWant, 0.75);
    }
    if (this.shieldLost) guardWant = 0;
    this.guard = damp(this.guard, guardWant, 6, dt);
    const gd = this.guard, bk = this.blockT;
    if (this.puppet && this.blockT > 0) this.blockT = Math.max(0, this.blockT - dt * 3);
    // body
    this.forward(_f);
    const fl = this.flinch, flF = fl.x * _f.x + fl.z * _f.z, flR = fl.x * _f.z - fl.z * _f.x;
    this.pelvis.pos.y = 1.0 - 0.06 * g.spread - 0.05 * wind - 0.04 * strike - 0.03 * gd + 0.006 * breath;
    this.pelvis.pos.x = g.sway * 0.03; this.pelvis.rz = g.sway * 0.04; this.pelvis.ry = 0.12 * wind - 0.1 * strike;
    this.spine.rx = -0.06 - 0.08 * Math.min(1, run) - 0.05 * gd + 0.1 * wind - 0.22 * strike + 0.18 * bk - flF * 0.3;
    this.spine.rz = flR * 0.25;
    this.chest.rx = -0.03 + 0.02 * breath;
    this.chest.ry = 0.12 * gd - 0.5 * wind + 0.42 * strike;
    // head: watches the threat (or looks around)
    let hy = 0, hp = 0;
    const look = tg && tg.alive ? tg : null;
    if (look) {
      const dx = look.position.x - this.position.x, dz = look.position.z - this.position.z;
      hy = clamp(wrapPI(Math.atan2(-dx, -dz) - this.yaw), -0.9, 0.9) - this.chest.ry - this.pelvis.ry;
      hp = clamp(Math.atan2((look.center ? look.center.y : look.position.y + 1) - this.head.wp.y, Math.hypot(dx, dz) + 0.5), -0.45, 0.4);
    } else hy = Math.sin(t * 0.4 + this.thinkT * 9) * 0.35;
    this.headYaw = damp(this.headYaw, hy, 6, dt); this.headPitch = damp(this.headPitch, hp, 6, dt);
    this.neck.ry = this.headYaw * 0.3; this.head.ry = this.headYaw * 0.6;
    this.head.rx = 0.06 + this.headPitch - this.spine.rx * 0.5;
    // arm swing from the feet
    const L = g.legs[0], Rl = g.legs[1];
    const dl = L && Rl ? (L.cur.x - Rl.cur.x) * _f.x + (L.cur.z - Rl.cur.z) * _f.z : 0;
    this.swing = damp(this.swing, clamp(dl / 0.7, -1, 1), 10, dt);
    // sword arm (right): ready guard, overhead wind-up, diagonal cut down to the left
    const A = this.arms[1];
    A.sh.rx = lerp(0.25 - this.spine.rx * 0.5 - this.swing * 0.18, 2.55, wind) * (1 - strike) + strike * lerp(2.55, 0.35, ease(strike * 1.4)) + 0.02 * breath;
    A.sh.rz = 0.12 + 0.3 * wind - 0.42 * strike;
    A.sh.ry = -0.1 * wind + 0.25 * strike;
    A.el.rx = lerp(0.6, 1.35, wind) * (1 - strike) + strike * 0.15;
    A.ha.rx = lerp(0.05, 0.35, wind) * (1 - strike) - strike * 0.95;
    // shield arm (left): relaxed at the side .. raised across the chest; the block pushes it out
    const S = this.arms[0];
    if (!this.shieldLost) {
      S.sh.rx = lerp(0.18, 0.5, gd) - 0.2 * bk + 0.03 * breath - this.spine.rx * 0.4;
      S.sh.ry = lerp(-0.55, -1.12, gd);
      S.sh.rz = lerp(-0.12, -0.2, gd);
      S.el.rx = lerp(1.05, 1.5, gd) + 0.15 * bk;
      this.shieldBone.rz = this._shieldRz + lerp(SHIELD_ROLL[0], SHIELD_ROLL[1], gd);
    } else { S.sh.rx = 0.1 + this.swing * 0.3; S.sh.ry = 0; S.sh.rz = -0.12; S.el.rx = 0.3; }
    S.ha.rx = 0;
    // spirit light
    const flare = 1 + 0.9 * wind + 1.4 * bk + 0.12 * breath;
    this.rig.setGlowLevel(flare);
    for (const c of this.slits) c.glow = 2.6 * (1 + 0.5 * wind);
    if (this.rune) this.rune.glow = 0.9 + 2.2 * (wind + strike);
    if (this.sigil) this.sigil.glow = 1.4 + 2 * bk;
    this._wispT -= dt;
    if (this._wispT <= 0 && this.rising <= 0) {
      this._wispT = 0.35 + Math.random() * 0.3;
      _v.copy(this.chest.wp); _v.y += 0.32 * this.scale;
      this.game.particles?.emit?.('magic', _v, 1, WISP);
    }
  }
}
