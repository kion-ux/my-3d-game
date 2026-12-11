// Summoning spells (see docs/ARSENAL-IMPL.md; the creatures live in src/actors/Wolf.js, Drake.js, SpiritKnight.js):
//   summon_wolves  召喚：霊狼  two spirit wolves (max 4 alive per caster, 60 s)
//   summon_drake   召喚：飛竜  one wyvern per caster (75 s): circles above, swoops with fire breath / a claw rake
//   summon_knight  召喚：鎧霊  one spirit knight per caster (75 s): guards between the caster and the nearest hostile
// The core summon pattern (src/magic/spells/summon.js): press = aim at the ground (fizzle 'limit' when the caster
// already has the maximum alive, 'target' with no ground in reach), hold = a ground marker that draws the circle
// (its radius grows with the charge; it turns red where nothing fits: summonSpot keeps the spot out of buildings,
// walls and pillars), release = pay + ctx.cast(spot, dir away from the caster) -> execute on every peer: rune circle,
// particles and sound everywhere, the creatures are spawned ONLY on the authoritative side (online, other players
// see them through RemoteAllies puppets).
// Per-caster limits: each spell keeps its own list in spells.summons under a per-owner KEY OBJECT (not the owner
// itself), so the core guardian's limit (which counts every entry stored under the owner) is not taken up by wolves,
// a drake or a knight. spells.clear() drops these lists with the rest.
// Spec deviations: release before the circle is fully drawn still summons (as the core summon; AI casters tap).
// Held models (one mesh each): a wolf-fang totem, a drake-scale horn, a helm sigil sceptre.
import * as THREE from 'three';
import { makeModel, kit, colorOf, heldPose, gripPoint, glow, burst } from '../lib/index.js';
import { summonSpot, groundAt as spotGround, alive as aliveUnder } from '../../magic/spells/summon.js';
import { hapticRamp } from '../../magic/spells/common.js';

const TAU = Math.PI * 2;
const _p = new THREE.Vector3(), _s = new THREE.Vector3(), _d = new THREE.Vector3(), _g = new THREE.Vector3();
const _m4 = new THREE.Matrix4(), _q = new THREE.Quaternion(), _e = new THREE.Euler(), _bx = new THREE.Vector3(), _by = new THREE.Vector3(), _bz = new THREE.Vector3();
const BLOCKED = new THREE.Color('#ff4a3a');
const MOTE = { dir: new THREE.Vector3(0, 1, 0), spread: 0.25, speed: [0.4, 1.2], size: [0.04, 0.08], life: [0.5, 0.9], color: new THREE.Color() };
const RISE = { dir: new THREE.Vector3(0, 1, 0), spread: 0.5, speed: [1, 3.2], size: [0.1, 0.2], life: [0.6, 1.2], color: new THREE.Color() };

// ------------------------------------------------------------------------------------ per-caster lists
const KEYS = new WeakMap();
/** Stable key object for (owner, type) in spells.summons. */
function keyOf(owner, type) {
  let k = KEYS.get(owner);
  if (!k) KEYS.set(owner, k = {});
  return k[type] || (k[type] = { owner, type });
}
function aliveOf(spells, owner, type) { return owner ? aliveUnder(spells, keyOf(owner, type)) : 0; }
function remember(spells, owner, type, a) {
  const key = keyOf(owner, type);
  let arr = spells.summons.get(key);
  if (!arr) spells.summons.set(key, arr = []);
  arr.push(a);
}

// ------------------------------------------------------------------------------------ spell factory
/**
 * o: { type, max (alive per caster), count (per cast), radius (circle), side (m between companions), onExecute(ctx,
 *      pl, col) (extra effects, every peer), spawnOpts, sounds (prewarmed on equip) }
 */
function summonSpell(o) {
  return {
    costMode: 'cast', aimsGround: true,
    // render the cast and creature sounds in the background now, so the first summon does not synthesise them
    // synchronously (a 30-100 ms hitch on the frame the creature appears)
    equip(ctx) { try { ctx.game.audio?.prewarm?.(o.sounds); } catch (e) { /* audio is optional */ } },
    press(ctx) {
      const st = ctx.state;
      st.point = null; st.charge = 0;
      if (aliveOf(ctx.spells, ctx.owner, o.type) >= o.max) { ctx.fizzle('limit'); return; }
      const pt = kit.aimGround(ctx, 25, true);
      if (!pt) { ctx.fizzle('target'); return; }
      if (!st.spot) { st.spot = new THREE.Vector3(); st.aim = new THREE.Vector3(); }
      st.point = st.spot.copy(pt); st.aim.set(Infinity, 0, 0); st.ok = true;
      st.marker = ctx.spells.effects.marker(pt, o.radius * 0.25, colorOf(this), 30);
    },
    hold(ctx, dt) {
      const st = ctx.state;
      if (!st.point) return;
      const pt = kit.aimGround(ctx, 25, true);
      if (pt && pt.distanceToSquared(st.aim) > 0.01) {
        st.aim.copy(pt);
        const h = ctx.hand.pos, spot = summonSpot(ctx.game, pt, h.x, h.z, st.point);
        st.ok = !!spot;
        if (!spot) st.point.copy(pt);
      }
      st.charge = Math.min(1, ctx.t / 0.6);
      const m = st.marker, col = colorOf(this);
      if (m) {
        m.pos.copy(st.point);
        m.radius = o.radius * (0.25 + 0.75 * st.charge * st.charge * (3 - 2 * st.charge));
        m.color.copy(st.ok ? col : BLOCKED);
      }
      // motes rising from the circle as it is drawn, a glow on the held focus
      const g = ctx.game;
      if (st.ok && g.particles?.emit && Math.random() < dt * 22) {
        const a = Math.random() * TAU, r = m ? m.radius : o.radius;
        _p.set(st.point.x + Math.cos(a) * r, st.point.y + 0.05, st.point.z + Math.sin(a) * r);
        MOTE.color.copy(col);
        g.particles.emit('magic', _p, 1, MOTE);
      }
      gripPoint(ctx, o.focus[0], o.focus[1], o.focus[2], _g);
      glow(ctx, _g, 0.05 + 0.07 * st.charge, col, 0.5 + 0.4 * st.charge, 0.6);
      hapticRamp(ctx, dt, 0.08 + 0.2 * st.charge, 0.1, 25);
    },
    release(ctx) {
      const st = ctx.state;
      st.marker?.kill(); st.marker = null; st.charge = 0;
      if (ctx.cancelled || !st.point) { st.point = null; return; }
      if (st.aim.x === Infinity) st.aim.copy(st.point);
      if (!summonSpot(ctx.game, st.aim, ctx.hand.pos.x, ctx.hand.pos.z, st.point)) { st.point = null; ctx.fizzle('target'); return; }
      if (aliveOf(ctx.spells, ctx.owner, o.type) >= o.max) { st.point = null; ctx.fizzle('limit'); return; }
      if (!ctx.commit()) { st.point = null; ctx.fizzle('mana'); return; }
      _d.subVectors(st.point, ctx.hand.pos); _d.y = 0;
      if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1);
      _d.normalize();
      ctx.haptic(0.8, 90);
      ctx.cast(st.point, _d, 1, null);
      st.point = null;
    },
    cancel(ctx) { const st = ctx.state; st.marker?.kill(); st.marker = null; st.point = null; st.charge = 0; },
    unequip(ctx) { const st = ctx.state; st.marker?.kill(); st.marker = null; st.point = null; st.charge = 0; },
    update(ctx, dt) { heldPose(ctx, dt); },
    execute(ctx, pl) {
      const g = ctx.game, col = colorOf(this), hex = col.getHex();
      g.vfx?.runeCircle?.(pl.origin, null, o.radius, 2.4, hex);
      g.vfx?.ring?.(pl.origin, null, { color: hex, radius: o.radius * 1.6, life: 0.6, width: 0.22 });
      g.particles?.burst?.('dirtSpray', pl.origin, 0.8);
      RISE.color.copy(col);
      g.particles?.emit?.('magic', pl.origin, 18, RISE);
      g.audio?.play?.('summon', pl.origin, { volume: 1 });
      o.onExecute?.(ctx, pl, col);
      // only the authoritative side spawns (the actors are replicated by RemoteAllies)
      if (ctx.authority === false || !g.actors?.spawn) return;
      const owner = ctx.owner, yaw = Math.atan2(-pl.dir.x, -pl.dir.z);           // face away from the caster
      const n = Math.min(o.count, o.max - aliveOf(ctx.spells, owner, o.type));
      for (let i = 0; i < n; i++) {
        _p.copy(pl.origin);
        if (i) {                                     // companions beside the first, alternating sides, out of walls
          const side = (i % 2 ? 1 : -1) * o.side * Math.ceil(i / 2);
          spotGround(g, pl.origin.x - pl.dir.z * side, pl.origin.z + pl.dir.x * side, pl.origin.y, _s);
          if (!summonSpot(g, _s, pl.origin.x, pl.origin.z, _p)) _p.copy(_s);
        }
        const a = g.actors.spawn(o.type, _p, { team: owner?.team, summoner: owner, yaw: yaw + (i ? 0.25 * (i % 2 ? -1 : 1) : 0), ...(o.spawnOpts || {}) });
        if (a && owner) remember(ctx.spells, owner, o.type, a);
      }
    },
  };
}

// ------------------------------------------------------------------------------------ model helpers
/** Euler XYZ (array) of the rotation taking local axes X, Y, Z to the given (orthonormalised) directions. */
function basis(x, y, out = [0, 0, 0]) {
  _by.set(y[0], y[1], y[2]).normalize();
  _bx.set(x[0], x[1], x[2]); _bx.addScaledVector(_by, -_bx.dot(_by)).normalize();
  _bz.crossVectors(_bx, _by);
  _m4.makeBasis(_bx, _by, _bz);
  _e.setFromRotationMatrix(_m4, 'XYZ');
  out[0] = _e.x; out[1] = _e.y; out[2] = _e.z;
  return out;
}
/** Euler XYZ taking local +Y to dir (cones, lathes, cylinders). */
function alongY(dir) {
  _by.set(dir[0], dir[1], dir[2]).normalize();
  _q.setFromUnitVectors(_bx.set(0, 1, 0), _by);
  _e.setFromQuaternion(_q, 'XYZ');
  return [_e.x, _e.y, _e.z];
}
/** Euler XYZ taking local -Z to dir (feathers / fur shards). */
function alongNegZ(dir) {
  _by.set(dir[0], dir[1], dir[2]).normalize();
  _q.setFromUnitVectors(_bx.set(0, 0, -1), _by);
  _e.setFromQuaternion(_q, 'XYZ');
  return [_e.x, _e.y, _e.z];
}

// ===================================================================================== wolf-fang totem
// A short totem of pale antler: the grip wound with slate-blue leather between two glowing rune bands, a silver
// paw pommel (pad, four toe beads with tiny claws), a silver collar crowned by a ruff of fur shards, three great
// curved fangs caging a pale-blue spirit stone with three lesser fangs between them, a sinew binding round their
// roots, and two cords hanging from the collar with bone beads and a small fang charm. Head toward -Z (out of the
// thumb side of the fist).
const FANG_FOCUS = [0, 0, -0.155];
const FANG_MODEL = makeModel((b) => {
  // antler haft with knots
  const knot = (t, a) => 1 + 0.16 * Math.exp(-(((t - 0.18) / 0.05) ** 2)) * Math.max(0, Math.cos(a - 1.1)) ** 3 + 0.12 * Math.exp(-(((t - 0.82) / 0.05) ** 2)) * Math.max(0, Math.cos(a + 2)) ** 3;
  b.paint('#d9ceb6', 0, 0.28).tube([[0.002, 0.001, 0.086], [0.001, 0, 0.045], [0, 0, -0.01], [-0.001, 0.001, -0.06], [0, 0.001, -0.088]], [0.0112, 0.0132, 0.0136, 0.0134, 0.0124], 12, { smooth: 2, bump: knot, tipColor: '#e8decb' });
  // leather wrap + rune bands
  b.paint('#46566c', 0, 0.22).coil([0, 0, -0.046], [0, 0, 0.05], 10, 0.0142, 0.0048, { sides: 4, squash: 0.3, seg: 8, tipColor: '#52637a' });
  b.paint('#9fd8ff', 0.95, 0.3);
  for (const z of [-0.055, 0.058]) b.torus(0.0139, 0.0013, [0, 0, z], null, TAU, 18, 4);
  // rune ticks carved between the bands and the ends
  for (let i = 0; i < 6; i++) { const a = i / 6 * TAU; b.box(0.0016, 0.0016, 0.007, [Math.cos(a) * 0.0137, Math.sin(a) * 0.0137, -0.071], [0, 0, a]); }
  // silver paw pommel
  b.paint('#cfd6df', 0, 0.9).lathe([[0.0122, 0], [0.0146, 0.005], [0.0142, 0.012], [0.011, 0.017], [0.004, 0.019]], [0, 0, 0.083], [Math.PI / 2, 0, 0], 16);
  b.paint('#b9c2cc', 0, 0.85).sphere(0.0105, [0, -0.004, 0.105], [1, 0.75, 0.8], 10, 6);
  for (let i = 0; i < 4; i++) {
    const a = (i - 1.5) * 0.48, x = Math.sin(a) * 0.0118, y = -0.006 - Math.cos(a) * 0.008;
    b.paint('#b9c2cc', 0, 0.85).sphere(0.0048, [x, y, 0.111 + 0.004 * Math.cos(a)], [1, 0.9, 1.1], 7, 5);
    b.paint('#20252e', 0, 0.6).cone(0.0018, 0.006, [x * 1.15, y - 0.004, 0.116], alongY([x * 0.5, -1, 0.3]), 6);
  }
  // collar
  b.paint('#cfd6df', 0, 0.9).lathe([[0.0128, 0], [0.0158, 0.006], [0.0172, 0.012], [0.0205, 0.016], [0.0215, 0.019], [0.017, 0.021]], [0, 0, -0.086], [-Math.PI / 2, 0, 0], 18);
  b.paint('#9fd8ff', 0.8, 0.5).torus(0.0175, 0.0012, [0, 0, -0.098], null, TAU, 20, 4);
  // fur ruff: shards splayed out and back from under the collar rim
  b.paint('#8e9cae', 0.03, 0.08);
  for (let i = 0; i < 13; i++) {
    const a = i / 13 * TAU + 0.1, c = Math.cos(a), s = Math.sin(a), long = i % 2 ? 0.034 : 0.044;
    b.feather({ length: long, width: 0.012, asym: 0, quill: 0.02, tip: 'point', camber: 0.003, segs: 4, splits: 1, barb: 1.1, serrate: 0.22, stripe: 0.22,
      tipColor: '#e6eef7', tipGlow: 0.15, at: [c * 0.018, s * 0.018, -0.1], rot: alongNegZ([c * 0.75, s * 0.75, 1]), seed: 21 + i });
  }
  // spirit stone
  b.paint('#7fc4f0', 0.55, 0.9).cone(0.0125, 0.034, [0, 0, -0.172], [-Math.PI / 2, 0.3, 0], 6).cone(0.0125, 0.02, [0, 0, -0.145], [Math.PI / 2, 0.3, 0], 6);
  b.paint('#e8f8ff', 1.5, 0.9).oct(0.0055, [0, 0, -0.158], [Math.PI / 2, 1.2, 0], [0.8, 1.8, 0.8]);
  // three great fangs (ivory, curving out then in over the stone) + three lesser ones between
  // (root in the collar, a smooth outward bow, the tip hooking back in: a canine's curve, flattened side to side)
  const fang = (a, rOut, zMid, rTip, zTip, w) => {
    const c = Math.cos(a), s = Math.sin(a), r0 = 0.014;
    const pts = [[c * r0, s * r0, -0.096], [c * (r0 + (rOut - r0) * 0.7), s * (r0 + (rOut - r0) * 0.7), -0.096 + (zMid + 0.096) * 0.45], [c * rOut, s * rOut, zMid], [c * (rOut + rTip) * 0.5, s * (rOut + rTip) * 0.5, zMid + (zTip - zMid) * 0.6], [c * rTip, s * rTip, zTip]];
    b.tube(pts, (t) => w * Math.pow(1 - t, 0.65) + 0.0005, 7, { smooth: 3, normals: [[c, s, 0], [c, s, 0], [c, s, 0], [c, s, 0], [c, s, 0]], squash: 0.75, tipColor: '#fff8ea' });
  };
  b.paint('#e6dcc2', 0.03, 0.5);
  for (let i = 0; i < 3; i++) fang(i / 3 * TAU + 0.52, 0.031, -0.16, 0.005, -0.238, 0.0098);
  b.paint('#d9cdb0', 0.02, 0.45);
  for (let i = 0; i < 3; i++) fang(i / 3 * TAU + 0.52 + Math.PI / 3, 0.025, -0.13, 0.017, -0.163, 0.0064);
  // sinew binding around the fang roots
  b.paint('#7a5a3c', 0, 0.15).coil([0, 0, -0.1], [0, 0, -0.112], 3, 0.0215, 0.0017, { sides: 4, seg: 14 });
  // hanging cords with bone beads and a little fang charm
  for (const sx of [-1, 1]) {
    const x0 = sx * 0.016, cord = [[x0, -0.012, -0.096], [x0 * 1.5, -0.03, -0.088], [x0 * 1.7, -0.052, -0.076], [x0 * 1.6, -0.07, -0.066]];
    b.paint('#2e3a4e', 0, 0.15).tube(cord, 0.0011, 4, { smooth: 3 });
    b.paint('#e8dfca', 0, 0.35).sphere(0.0042, [x0 * 1.55, -0.04, -0.083], [1, 1.25, 1], 8, 6);
    b.paint('#9fd8ff', 0.7, 0.6).sphere(0.0032, [x0 * 1.68, -0.058, -0.073], null, 8, 6);
    b.paint('#efe6d0', 0, 0.45).tube([[x0 * 1.6, -0.071, -0.066], [x0 * 1.62, -0.083, -0.064], [x0 * 1.5, -0.094, -0.066]], (t) => 0.0034 * (1 - t) + 0.0004, 6, { smooth: 2 });
  }
});

// ===================================================================================== drake-scale horn
// A war horn cut from a drake's horn: the narrow end (bronze mouthpiece) out of the bottom of the fist, the horn
// passing through the grip and sweeping forward and down to a flared bell. Covered in rows of overlapping diamond
// scales that shrink toward the mouthpiece, a ridge of small spines along its outer curve, three bronze bands, a
// bell rimmed with ivory teeth and lit from inside by an ember glow, and a braided carrying cord.
const HORN_PATH = [[0, 0.002, 0.118], [0, 0, 0.07], [0, 0, 0.02], [0, 0, -0.03], [0.002, -0.006, -0.09], [0.006, -0.022, -0.15], [0.011, -0.047, -0.2], [0.015, -0.075, -0.236]];
const HORN_R = (t) => 0.0088 + 0.0085 * Math.min(1, t / 0.45) + 0.024 * Math.max(0, (t - 0.45) / 0.55) ** 1.6;
const HORN_FOCUS = [0.016, -0.082, -0.245];
const HORN_MODEL = makeModel((b) => {
  const curve = new THREE.CatmullRomCurve3(HORN_PATH.map((p) => new THREE.Vector3(p[0], p[1], p[2])), false, 'centripetal');
  const P = new THREE.Vector3(), T = new THREE.Vector3(), N = new THREE.Vector3(), B = new THREE.Vector3();
  const frameAt = (t) => {                          // point, tangent (toward the bell), side normal N (= +X-ish), B
    curve.getPoint(t, P); curve.getTangent(t, T);     // the path runs mouthpiece (+Z) -> bell (-Z)
    N.set(1, 0, 0).addScaledVector(T, -T.x).normalize(); B.crossVectors(T, N).normalize();
  };
  // horn core: dark horn darkening to the bell, faint ridges
  const ridge = (t) => 1 + 0.05 * Math.max(0, Math.sin(t * 60));
  b.paint('#4b2f26', 0, 0.35).tube(HORN_PATH, HORN_R, 14, { smooth: 4, caps: false, bump: (t) => ridge(t), tipColor: '#2a1c18' });
  // scale mantle: rows of overlapping diamond scales (oct) from the bands to the bell
  const ROWS = 11;
  for (let r = 0; r < ROWS; r++) {
    const t = 0.36 + 0.56 * r / (ROWS - 1);
    frameAt(t);
    const rad = HORN_R(t), n = Math.round(7 + rad * 260), sz = 0.0045 + rad * 0.22;
    for (let j = 0; j < n; j++) {
      const a = (j + (r % 2) * 0.5) / n * TAU, ca = Math.cos(a), sa = Math.sin(a);
      const nx = N.x * ca + B.x * sa, ny = N.y * ca + B.y * sa, nz = N.z * ca + B.z * sa;
      const at = [P.x + nx * rad * 1.02, P.y + ny * rad * 1.02, P.z + nz * rad * 1.02];
      // thin axis (Y) out of the surface, long axis (Z) along the horn, tilted so each scale lifts toward the bell
      const rot = basis([T.y * nz - T.z * ny, T.z * nx - T.x * nz, T.x * ny - T.y * nx], [nx + T.x * 0.35, ny + T.y * 0.35, nz + T.z * 0.35]);
      const tone = (r + j) % 3 === 0 ? '#6b3f2a' : (r + j) % 3 === 1 ? '#5a3424' : '#7a4a30';
      b.paint(tone, 0.02, 0.5).oct(sz, at, rot, [0.9, 0.28, 1.45]);
    }
  }
  // dorsal spines along the outer (+Y) side of the curve
  b.paint('#d7c9a8', 0, 0.4);
  for (let i = 0; i < 6; i++) {
    const t = 0.42 + i * 0.085;
    frameAt(t);
    const rad = HORN_R(t);
    const up = [B.x, B.y, B.z];
    if (up[1] < 0) { up[0] = -up[0]; up[1] = -up[1]; up[2] = -up[2]; }
    b.cone(0.0032 + rad * 0.08, 0.012 + rad * 0.3, [P.x + up[0] * rad * 1.15, P.y + up[1] * rad * 1.15, P.z + up[2] * rad * 1.15], alongY([up[0] + T.x * 0.7, up[1] + T.y * 0.7, up[2] + T.z * 0.7]), 6);
  }
  // bronze bands (both ends of the grip, mid-horn) and the mouthpiece
  b.paint('#b5863f', 0.02, 0.85);
  for (const t of [0.17, 0.4, 0.93]) {
    frameAt(t);
    b.torus(HORN_R(t) + 0.0016, 0.0022, [P.x, P.y, P.z], basis([N.x, N.y, N.z], [B.x, B.y, B.z]), TAU, 20, 5);
  }
  b.lathe([[0.0065, 0], [0.0098, 0.004], [0.0092, 0.012], [0.0102, 0.018], [0.0062, 0.021], [0.004, 0.022]], [0, 0.002, 0.118], [Math.PI / 2, 0, 0], 14);
  b.paint('#1a1210', 0, 0.2).cyl(0.0035, 0.0035, 0.003, [0, 0.002, 0.1405], [Math.PI / 2, 0, 0], 10);
  // the bell: flared horn lip, ember throat inside, ivory teeth on the rim
  frameAt(1);
  const bellRot = alongY([T.x, T.y, T.z]), r0 = HORN_R(1);
  // trumpet flare (outside: polished dark horn), its inside glowing like a forge, a bronze lip and ivory teeth
  const flare = [[0.98, -0.006], [1.04, 0.004], [1.14, 0.011], [1.32, 0.018], [1.58, 0.024], [1.8, 0.0275], [1.9, 0.0295]];
  b.paint('#3b2419', 0.02, 0.55).lathe(flare.map(([k, y]) => [r0 * k, y]), [P.x, P.y, P.z], bellRot, 22);
  b.paint('#ff7a2a', 1.15, 0.2).lathe([[r0 * 0.45, -0.004], [r0 * 0.86, 0.005], [r0 * 1.0, 0.011], [r0 * 1.16, 0.018], [r0 * 1.38, 0.024]], [P.x, P.y, P.z], bellRot, 18);
  b.paint('#ffd08a', 1.7, 0.2).sphere(r0 * 0.55, [P.x + T.x * 0.002, P.y + T.y * 0.002, P.z + T.z * 0.002], [1, 1, 1], 10, 6);
  b.paint('#b5863f', 0.05, 0.85).torus(r0 * 1.86, 0.0022, [P.x + T.x * 0.0292, P.y + T.y * 0.0292, P.z + T.z * 0.0292], basis([N.x, N.y, N.z], [B.x, B.y, B.z]), TAU, 28, 5);
  b.paint('#efe3c6', 0.04, 0.5);
  for (let i = 0; i < 12; i++) {
    const a = i / 12 * TAU, ca = Math.cos(a), sa = Math.sin(a);
    const nx = N.x * ca + B.x * sa, ny = N.y * ca + B.y * sa, nz = N.z * ca + B.z * sa, rr = r0 * 1.9;
    b.cone(0.0024, 0.009, [P.x + nx * rr + T.x * 0.034, P.y + ny * rr + T.y * 0.034, P.z + nz * rr + T.z * 0.034], alongY([T.x + nx * 0.7, T.y + ny * 0.7, T.z + nz * 0.7]), 5);
  }
  // braided carrying cord from the mouthpiece band to the bell band, hanging under the horn (-Y side)
  frameAt(0.17); const c0 = [P.x, P.y - HORN_R(0.17) - 0.003, P.z];
  frameAt(0.93); const c1 = [P.x, P.y - HORN_R(0.93) - 0.003, P.z];
  const mid = [(c0[0] + c1[0]) / 2 + 0.01, Math.min(c0[1], c1[1]) - 0.022, (c0[2] + c1[2]) / 2];
  b.paint('#7a2a22', 0, 0.2).tube([c0, [c0[0] + 0.004, c0[1] - 0.014, c0[2] - 0.04], mid, [c1[0] + 0.006, c1[1] - 0.012, c1[2] + 0.035], c1], 0.0017, 5, { smooth: 4 });
  b.paint('#b5863f', 0, 0.85).sphere(0.0045, mid, [1, 1.3, 1], 8, 6);
  b.paint('#ffb070', 0.2, 0.1);
  for (let i = 0; i < 5; i++) b.tube([mid, [mid[0] + (i - 2) * 0.002, mid[1] - 0.016, mid[2] + (i - 2) * 0.0015], [mid[0] + (i - 2) * 0.003, mid[1] - 0.03, mid[2] + (i - 2) * 0.002]], 0.0009, 4, { smooth: 2, tipColor: '#ffd29a' });
});

// ===================================================================================== helm sigil
// A short reliquary sceptre: leather grip under gilded wire, a gilded pommel with a pale gem, drooping quillons,
// a knop ringed by four tiny kite shields, and on top a miniature great helm (flat crown, keeled face plate with a
// glowing visor slit split by a gilded ridge, breathing holes, brow band with rivets, swept crest) set in a sun ring
// of pale-gold light with eight rays. The helm stands along -Z with its face toward +Y (toward the holder).
const HELM_AT = [0, 0, -0.112];
const HELM_ROT = [-Math.PI / 2, Math.PI, 0];
const HELM_FOCUS = [0, 0.024, -0.15];
const HELM_MODEL = makeModel((b) => {
  // grip + wire wrap + pommel
  b.paint('#4a3424', 0, 0.2).cyl(0.0122, 0.0128, 0.104, [0, 0, 0.002], [Math.PI / 2, 0, 0], 12);
  b.paint('#d0ad62', 0.02, 0.9).coil([0, 0, -0.048], [0, 0, 0.052], 11, 0.0128, 0.0012, { sides: 3, seg: 8 });
  b.lathe([[0.0115, 0], [0.0152, 0.004], [0.0162, 0.011], [0.0135, 0.019], [0.0088, 0.024], [0.004, 0.026]], [0, 0, 0.054], [Math.PI / 2, 0, 0], 16);
  b.paint('#ffe9a8', 1.1, 0.9).oct(0.0068, [0, 0, 0.084], [Math.PI / 2, 0.3, 0], [0.9, 1.4, 0.9]);
  // quillons (gilded, drooping toward the helm) with ball ends
  b.paint('#d0ad62', 0.02, 0.9).lathe([[0.0125, 0], [0.0175, 0.004], [0.0175, 0.008], [0.012, 0.011]], [0, 0, -0.05], [-Math.PI / 2, 0, 0], 14);
  for (const s of [-1, 1]) {
    b.tube([[0, 0, -0.056], [s * 0.03, 0.0, -0.059], [s * 0.048, 0.0, -0.068], [s * 0.054, 0.0, -0.08]], (t) => 0.0052 - 0.0022 * t, 8, { smooth: 3 });
    b.sphere(0.0048, [s * 0.055, 0, -0.083], null, 10, 7);
  }
  // knop with four little kite shields, a short neck under the helm
  b.lathe([[0.0105, 0], [0.0088, 0.006], [0.0095, 0.011], [0.0125, 0.0135]], [0, 0, -0.1], [-Math.PI / 2, 0, 0], 14);
  b.lathe([[0.008, 0], [0.012, 0.006], [0.0155, 0.014], [0.013, 0.022], [0.009, 0.028], [0.011, 0.034], [0.0135, 0.04]], [0, 0, -0.06], [-Math.PI / 2, 0, 0], 16);
  const kite = new THREE.Shape();
  kite.moveTo(0, 0.01); kite.quadraticCurveTo(0.0075, 0.0095, 0.0078, 0.004); kite.quadraticCurveTo(0.0065, -0.006, 0, -0.012);
  kite.quadraticCurveTo(-0.0065, -0.006, -0.0078, 0.004); kite.quadraticCurveTo(-0.0075, 0.0095, 0, 0.01);
  for (let i = 0; i < 4; i++) {
    const a = i / 4 * TAU + Math.PI / 4, c = Math.cos(a), s = Math.sin(a);
    const geo = new THREE.ExtrudeGeometry(kite, { depth: 0.0018, bevelEnabled: true, bevelThickness: 0.0007, bevelSize: 0.0006, bevelSegments: 1, curveSegments: 4 });
    // shield plane facing out (radial), point toward the grip (+Z)
    b.paint(i % 2 ? '#c9d0d8' : '#e7dcc0', 0.03, 0.85).add(geo, [c * 0.0158, s * 0.0158, -0.077], basis([-s, c, 0], [0, 0, -1]));
    b.paint('#ffe9a8', 0.9, 0.5).sphere(0.0016, [c * 0.0182, s * 0.0182, -0.0768], null, 6, 4);
  }
  // ---- the helm (local: +Y up = -Z model, face -Z local = +Y model)
  b.frame(HELM_AT, HELM_ROT, (h) => {
    const W = 0.026;
    // crown and skull: a flat-topped great helm
    h.paint('#c5ccd5', 0.02, 0.92).lathe([[0.0, 0.074], [0.014, 0.0735], [0.022, 0.071], [W, 0.064], [W + 0.0006, 0.05], [W + 0.0004, 0.02], [W - 0.0008, 0.004], [W - 0.002, 0]], null, null, 14);
    // keeled face plate (front, local -Z): two angled plates meeting at a ridge
    for (const s of [-1, 1]) h.box(0.026, 0.05, 0.0035, [s * 0.011, 0.026, -W + 0.003], [0, s * 0.32, 0]);
    // visor slit: dark recess with a burning pale-gold line, split by the ridge
    h.paint('#15161a', 0, 0.2).box(0.046, 0.0062, 0.006, [0, 0.051, -W - 0.0005]);
    h.paint('#ffe9a8', 1.9, 0.3);
    for (const s of [-1, 1]) h.box(0.017, 0.0022, 0.003, [s * 0.0115, 0.051, -W - 0.0022], [0, s * 0.32, 0]);
    h.paint('#ffe0a0', 1.3, 0.2).sphere(0.012, [0, 0.048, -0.008], [1.6, 0.6, 1], 10, 6);   // inner light behind the slit
    // gilded face ridge + cross bar, brow band with rivets
    h.paint('#d0ad62', 0.03, 0.92).box(0.0034, 0.052, 0.0034, [0, 0.027, -W - 0.003]);
    for (const sx of [-1, 1]) h.oct(0.0018, [sx * 0.007, 0.04, -W - 0.0012], [0, sx * 0.32, 0], [1, 1, 0.6]);
    h.torus(W + 0.0012, 0.0016, [0, 0.0565, 0], [Math.PI / 2, 0, 0], TAU, 24, 4);
    h.torus(W - 0.0006, 0.0014, [0, 0.004, 0], [Math.PI / 2, 0, 0], TAU, 24, 4);
    for (let i = 0; i < 10; i++) { const a = i / 10 * TAU; h.oct(0.0014, [Math.sin(a) * (W + 0.0024), 0.0605, -Math.cos(a) * (W + 0.0024)], [0, a, 0], [1, 1, 0.7]); }
    // breathing holes (right cheek) in a cross pattern
    h.paint('#1b1c20', 0, 0.2);
    for (let i = 0; i < 5; i++) { const x = 0.012 + (i % 2) * 0.004, y = 0.012 + i * 0.0045; for (const sx of [-1, 1]) h.box(0.0022, 0.0022, 0.002, [sx * x, y, -W + 0.0005 + x * Math.sin(0.32) * 0.95], [0, sx * 0.32, Math.PI / 4]); }
    // crest: a swept gilded fin along the crown (front -Z to back +Z) and a short plume of light
    const fin = new THREE.Shape();
    fin.moveTo(0.016, 0); fin.quadraticCurveTo(0.012, 0.012, 0.0, 0.019); fin.quadraticCurveTo(-0.016, 0.024, -0.03, 0.014);
    fin.quadraticCurveTo(-0.034, 0.006, -0.026, 0); fin.lineTo(0.016, 0);
    const fg = new THREE.ExtrudeGeometry(fin, { depth: 0.0026, bevelEnabled: true, bevelThickness: 0.0008, bevelSize: 0.0008, bevelSegments: 1, curveSegments: 6 });
    h.paint('#d8b46a', 0.05, 0.92).add(fg, [-0.0017, 0.0735, 0], [0, Math.PI / 2, 0]);
    h.paint('#fff1c8', 0.6, 0.1);
    for (let i = 0; i < 5; i++) h.feather({ length: 0.03 - i * 0.002, width: 0.008, asym: 0.1, quill: 0.1, tip: 'round', camber: 0.002, curve: 0.006, segs: 6, splits: 1, tipColor: '#ffe9a8', tipGlow: 1.1, barb: 0.8, at: [0, 0.088 - i * 0.002, 0.014 + i * 0.003], rot: alongNegZ([0, -0.35 - i * 0.12, 1]), seed: 41 + i });
  });
  // sun ring of light around the helm (in the helm's face plane) with eight rays and four gems
  // (the ring lies in the plane of the sceptre: it opens at the bottom where the neck passes, two spokes hold it)
  const GAP = 1.2, inGap = (a) => Math.abs(Math.atan2(Math.sin(a + Math.PI / 2), Math.cos(a + Math.PI / 2))) < GAP / 2 + 0.12;
  b.frame([HELM_AT[0], HELM_AT[1], HELM_AT[2] - 0.037], HELM_ROT, (h) => {
    h.paint('#ffe9a8', 0.95, 0.6).torus(0.05, 0.0024, [0, 0, 0], [0, 0, -Math.PI / 2 + GAP / 2], TAU - GAP, 30, 5);
    h.paint('#d0ad62', 0.1, 0.9).torus(0.0445, 0.0012, [0, 0, 0], [0, 0, -Math.PI / 2 + GAP / 2], TAU - GAP, 30, 4);
    for (let i = 0; i < 8; i++) {
      const a = i / 8 * TAU + TAU / 16, c = Math.cos(a), s = Math.sin(a), long = i % 2 ? 0.012 : 0.02;
      if (inGap(a)) continue;
      h.paint('#ffe9a8', 1.0, 0.5).cone(0.0034, long, [c * (0.052 + long / 2), s * (0.052 + long / 2), 0], [0, 0, a - Math.PI / 2], 4);
    }
    for (let i = 0; i < 4; i++) { const a = i / 4 * TAU; if (inGap(a)) continue; h.paint('#fff6dc', 1.3, 0.9).oct(0.0045, [Math.cos(a) * 0.05, Math.sin(a) * 0.05, 0], [0, 0, a], [1, 1.5, 0.7]); }
    // spokes from the ring's ends to the neck, a gem bead at each end
    const ex = Math.sin(GAP / 2) * 0.0472, ey = -Math.cos(GAP / 2) * 0.0472;
    h.paint('#d0ad62', 0.05, 0.9);
    for (const s of [-1, 1]) {
      h.tube([[s * ex, ey, 0], [s * ex * 0.6, ey - 0.006, 0], [s * 0.0095, -0.05, 0]], 0.0017, 6, { smooth: 2 });
      h.paint('#fff6dc', 1.2, 0.9).sphere(0.0034, [s * Math.sin(GAP / 2) * 0.05, -Math.cos(GAP / 2) * 0.05, 0], null, 8, 6);
      h.paint('#d0ad62', 0.05, 0.9);
    }
  });
});

// ===================================================================================== defs
const summonWolves = {
  id: 'summon_wolves',
  ...summonSpell({
    type: 'wolf', max: 4, count: 2, radius: 1.6, side: 1.3, focus: FANG_FOCUS,
    sounds: ['summon', 'gust', 'spawn', 'boss_roar', 'whoosh', 'sword_hit'],
    onExecute(ctx, pl, col) {
      const g = ctx.game;
      g.particles?.burst?.('swirl', pl.origin, 0.9, null);
      burst(g, 'magicSparkle', pl.origin, 1.0, null, col);
      g.audio?.play?.('gust', pl.origin, { volume: 0.6, pitch: 0.7 });
    },
  }),
  model: FANG_MODEL,
};

const summonDrake = {
  id: 'summon_drake',
  ...summonSpell({
    type: 'drake', max: 1, count: 1, radius: 2.6, side: 0, focus: HORN_FOCUS,
    sounds: ['summon', 'boss_roar', 'spawn', 'whoosh', 'fireball_cast', 'sword_hit'],
    onExecute(ctx, pl, col) {
      const g = ctx.game;
      burst(g, 'emberShower', pl.origin, 1.1, null, col);
      g.particles?.burst?.('smokeRing', pl.origin, 1.2, null);
      g.vfx?.light?.(_p.copy(pl.origin).setY(pl.origin.y + 1), 0xff8a3a, 40, 0.6);
      g.audio?.play?.('boss_roar', pl.origin, { volume: 0.5, pitch: 1.45 });
    },
  }),
  model: HORN_MODEL,
};

const summonKnight = {
  id: 'summon_knight',
  ...summonSpell({
    type: 'spirit_knight', max: 1, count: 1, radius: 1.8, side: 0, focus: HELM_FOCUS,
    sounds: ['summon', 'ward_block', 'spawn', 'stone_hit', 'sword_swing', 'slash'],
    onExecute(ctx, pl, col) {
      const g = ctx.game;
      burst(g, 'pillar', pl.origin, 0.9, null, col);
      burst(g, 'magicSparkle', _p.copy(pl.origin).setY(pl.origin.y + 1), 0.9, null, col);
      g.vfx?.light?.(_p, 0xffe9a8, 30, 0.5);
      g.audio?.play?.('ward_block', pl.origin, { volume: 0.55, pitch: 0.6 });
    },
  }),
  model: HELM_MODEL,
};

export default [summonWolves, summonDrake, summonKnight];
