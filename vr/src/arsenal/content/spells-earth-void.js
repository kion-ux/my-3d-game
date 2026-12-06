// Earth + void spells (see docs/ARSENAL-IMPL.md):
//   fault_runner   罅走り  slam the fist down: a zigzag crack races 20 m along the ground, trenching and tossing
//   sinking_sand   沈み砂  press the palm down: a 5 m sand bowl that drags hostiles and finally bogs them down
//   crystal_fangs  晶牙   claw upward: 7 crystal spikes erupt in a fan, impale, then stand as brittle cover
//   orbit_stones   巡岩   rip 3 rocks out of the ground; they orbit you as a shield; each tap fires one
//   titan_palm     巨岩掌  channel: a giant stone fist mirrors your hand at ×4 and smashes what it meets
//   hollow_double  虚像   plant an indigo decoy enemies mob; it implodes (pull, then void blast)
//   float_gaol     浮獄   channel: lift everything in a 5 m circle with your hand, swing down to spike it
//   void_swap      虚換   snap a void shard: swap places with debris, or blink behind an enemy
//   null_devourer  虚喰   a drifting black sphere that silently erases matter and bores round tunnels
import * as THREE from 'three';
import {
  kit, makeModel, desktop, tracked, arsenalOf, aimSurface, groundAt, headOf, lookDir, forEachCombatant,
  forEachAlongSegment, hurt, shove, burst, glow, line, show, heldPose, kick, gripPoint, hapticPulse, startCooldown,
  terrainEdit, overlapsPlayer, clamp, clamp01,
} from '../lib/index.js';
import { FLAT_GRIP } from '../../char/gripSpace.js';

const _p = new THREE.Vector3(), _d = new THREE.Vector3(), _v = new THREE.Vector3(), _a = new THREE.Vector3();
const _b = new THREE.Vector3(), _c = new THREE.Vector3(), _h = new THREE.Vector3(), _t = new THREE.Vector3();
const _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion(), _m = new THREE.Matrix4(), _s = new THREE.Vector3();
const _up = new THREE.Vector3(0, 1, 0), _negZ = new THREE.Vector3(0, 0, -1);
const _lv = { x: 0, y: 0, z: 0 };
const _qT = new THREE.Quaternion();
/** Titan fist orientation: the hand's grip; a desktop caster uses the grip peers receive (aim x FLAT_GRIP), so all views match. */
const titanQ = (ctx, out) => (desktop(ctx) && ctx.hand.aimQuat ? out.copy(ctx.hand.aimQuat).multiply(FLAT_GRIP[ctx.side === 'left' ? 'left' : 'right']) : out.copy(ctx.hand.quat));
const TAU = Math.PI * 2, DEG = Math.PI / 180;

const COL = {
  fault: new THREE.Color('#c89858'), sand: new THREE.Color('#e0c080'), fang: new THREE.Color('#e8c878'),
  orbit: new THREE.Color('#c8a070'), titan: new THREE.Color('#d8aa66'), hollow: new THREE.Color('#a48cff'),
  gaol: new THREE.Color('#7a5cff'), swap: new THREE.Color('#9a7bff'), nul: new THREE.Color('#5b3fd6'),
  stone: new THREE.Color('#7d7264'), stoneDark: new THREE.Color('#5e554a'), stoneLight: new THREE.Color('#968a78'),
};
const HEX = { fault: 0xc89858, sand: 0xe0c080, fang: 0xffe2a0, orbit: 0xc8a070, titan: 0xd8aa66, hollow: 0xa48cff, gaol: 0x7a5cff, swap: 0x9a7bff, nul: 0x6a4cff };

// ------------------------------------------------------------------------------------------------ shared helpers
/** Deterministic pseudo random 0..1 from a seed and a counter (same on every peer). */
function hash01(seed, n) { const x = Math.sin(seed * 12.9898 + n * 78.233) * 43758.5453; return x - Math.floor(x); }
const keysOf = (id) => ({ left: id + ':left', right: id + ':right', both: id + ':both' });
const keyOf = (keys, side) => keys[side] || keys.right;
/** Ground point the caster aims at (desktop: crosshair). Writes out; false if nothing in range. */
function groundTarget(ctx, range, out) {
  const s = aimSurface(ctx, range, kit.Q.ground);
  if (!s) return false;
  out.copy(s.point);
  out.y = groundAt(ctx.game, out, 1.0, 6);
  return Number.isFinite(out.y) && (!ctx.game.terrain || ctx.game.terrain.inside(out.x, out.z));
}
/** groundTarget, else the ground `ahead` m in front of the caster (looking at the horizon). */
function groundOrAhead(ctx, range, ahead, out) {
  if (groundTarget(ctx, range, out)) return true;
  flatLook(ctx, _d);
  out.copy(ctx.owner.position).addScaledVector(_d, ahead);
  out.y = groundAt(ctx.game, out, 2, 6);
  return Number.isFinite(out.y) && (!ctx.game.terrain || ctx.game.terrain.inside(out.x, out.z));
}
/** Horizontal facing of the caster (head look; hand aim fallback). Writes a unit vector. */
function flatLook(ctx, out) {
  lookDir(ctx, out); out.y = 0;
  if (out.lengthSq() < 0.01) { out.copy(ctx.hand ? ctx.hand.aimDir : _negZ); out.y = 0; }
  if (out.lengthSq() < 1e-4) out.set(0, 0, -1);
  return out.normalize();
}
function hostileProj(g, owner, p) {
  if (!p.alive || p.parked || p.owner === owner) return false;
  return !p.owner || !owner || g.isHostile(owner, p.owner);
}
const isBoss = (c) => !!(c && (c.boss || c.isBoss || c.def?.boss));
const loopAt = (g, name, pos, volume, pitch) => g.audio?.play?.(name, pos, { loop: true, volume, pitch }) || null;
const stopLoop = (h) => { try { h?.stop?.(0.2); } catch (e) { /* ignore */ } };
/** Pre-render procedural sounds on equip (outside the frame loop) so the first cast does not hitch.
 *  Queued via Audio.prewarm (non-blocking). */
function warm(ctx, names) {
  try { ctx.game.audio?.prewarm?.(names); } catch (e) { /* audio optional */ }
}
const cdActive = (ctx) => (ctx.caster?.cooldowns?.[ctx.side] ?? 0) > 0;
/** Clear this hand's cooldown (entries whose cooldown starts when their effect is spent). */
function clearCooldown(ctx) { const c = ctx.caster; if (c?.cooldowns && ctx.side !== 'both') c.cooldowns[ctx.side] = 0; }
/** Give back mana (failed swap / blink). */
function refund(owner, amount) { if (owner && typeof owner.mana === 'number') owner.mana = Math.min(owner.maxMana ?? 1e9, owner.mana + amount); }
/** Set a dynamic piece's linear velocity (reused object; tolerant of removed bodies). */
function setLinvel(pc, x, y, z) {
  if (!pc || pc.alive === false || !pc.body) return;
  _lv.x = x; _lv.y = y; _lv.z = z;
  try { pc.body.setLinvel(_lv, true); } catch (e) { /* removed body */ }
}
function pieceImpulse(pc, x, y, z) {
  if (!pc || pc.alive === false || !pc.body) return;
  _lv.x = x; _lv.y = y; _lv.z = z;
  try { pc.body.applyImpulse(_lv, true); } catch (e) { /* removed body */ }
}
const DUST_P = { dir: new THREE.Vector3(0, 1, 0), spread: 0.6, speed: [0.3, 1.2], size: [0.25, 0.5], life: [0.8, 1.4], color: 0xc8b08a, gravity: -0.05 };
const CLOD_P = { dir: new THREE.Vector3(0, 1, 0), spread: 0.5, speed: [2, 5], size: [0.05, 0.1], life: [0.6, 1.1] };
const MOTE_P = { dir: new THREE.Vector3(0, 1, 0), spread: 0.6, speed: [0.3, 1.0], size: [0.04, 0.08], life: [0.6, 1.1], color: 0xa48cff, gravity: -0.1 };
const SAND_P = { dir: new THREE.Vector3(0, 1, 0), spread: 0.3, speed: [0.5, 1.5], size: [0.03, 0.06], life: [0.5, 0.9], color: 0xe0c080, gravity: 0.3 };

// ===================================================================================================== fault_runner
// Deviations: the trench is 1.3 m wide and 1.1 m deep (spec 1.6 / 2.4 would leave unclimbable pits) and the terrain
// is edited in batches every 0.28 s (≤ 4 Hz rule) while the crack front advances 24 m/s in 2 m zigzag segments.
// Per segment: pieces get a 5 m/s up-kick (breakStatic, so foundations lose support), hostiles near the segment take
// 20 impact once per crack and are tossed 6 m/s. Sounds 'earth_rumble' + 'stone_break' (rock_crack n/a).
// VR: hold the trigger and slam the fist down (> 2 m/s, hand below the waist); desktop / AI: click.
const FAULT = { n: 10, seg: 2, speed: 24, zig: 0.6, width: 1.3, depth: 1.1, r: 1.5, dmg: 20, toss: 6, edit: 0.28, slam: 2 };
let _faultCtx = null, _faultHit = null, _faultDir = null;
const _faultCb = (c, p) => {
  if (_faultHit.has(c)) return; _faultHit.add(c);
  hurt(_faultCtx, c, FAULT.dmg, 'impact', p, _up);
  shove(_faultCtx, c, _faultDir, FAULT.toss, 0.8);
  burst(_faultCtx.game, 'dirtSpray', p, 0.6, _up);
};
const FAULT_IMP = { up: 0.8, owner: null, damage: 20, breakStatic: true };

function faultCast(ctx) {
  const st = ctx.state;
  if (st.done) return; st.done = true; st.charge = 0;
  flatLook(ctx, _d);
  const o = ctx.owner;
  _p.copy(o.position).addScaledVector(_d, 1.5);
  const t = ctx.game.terrain;
  if (t && !t.inside(_p.x, _p.z)) { ctx.fizzle('target'); return; }
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  kick(ctx, 0.03, -0.4, 1, 120);
  ctx.cast(_p, _d, 1, null);
}
function faultStep(e, dt) {
  const g = e.ctx.game, d = e.data, t = g.terrain;
  d.dist += FAULT.speed * dt;
  while (!d.stopped && d.i < FAULT.n && (d.i + 1) * FAULT.seg <= d.dist) {
    const i = ++d.i;
    const zig = (i % 2 ? 1 : -1) * FAULT.zig * (0.4 + 0.6 * hash01(d.seed, i));
    _b.copy(e.pos).addScaledVector(d.dir, i * FAULT.seg);
    _b.x += d.dir.z * zig; _b.z -= d.dir.x * zig;
    if (t && !t.inside(_b.x, _b.z)) { d.stopped = true; break; }
    _b.y = t ? t.heightAt(_b.x, _b.z) : e.pos.y;
    if (t?.isWater?.(_b.x, _b.z)) { d.stopped = true; burst(g, 'splash', _b, 1.2, _up); g.audio?.play?.('splash', _b, { volume: 0.7 }); break; }
    d.pend.push(_b.x, _b.z);
    // segment effects
    _c.lerpVectors(d.a, _b, 0.5);
    FAULT_IMP.owner = e.owner; FAULT_IMP.damage = e.ctx.authority ? 20 : 0;
    g.pieces?.applyImpulseSphere?.(_c, 2.2, 5, FAULT_IMP);
    _a.copy(d.a); _a.y += 0.6; _h.copy(_b); _h.y += 0.6;
    _faultCtx = e.ctx; _faultHit = d.hit; _faultDir = d.dir;
    forEachAlongSegment(e.ctx, _a, _h, FAULT.r, _faultCb);
    _faultCtx = null; _faultHit = null; _faultDir = null;
    burst(g, 'dirtSpray', _b, 0.9, _up);
    if (i % 2 === 0) burst(g, 'stoneChips', _c, 0.8, _up);
    g.particles?.emit?.('clod', _b, 5, CLOD_P);
    g.grass?.push?.(_b, 2, 0.8);
    if (i % 2 === 1) g.audio?.play?.('stone_break', _b, { volume: 0.55, pitch: 0.7 + 0.3 * hash01(d.seed, i + 20) });
    d.a.copy(_b);
  }
  const finished = d.stopped || d.i >= FAULT.n;
  // batched terrain edits (≤ 4 Hz)
  if (t && d.pend.length >= 4 && (finished || e.age - d.lastEdit >= FAULT.edit)) {
    d.lastEdit = e.age;
    const P = d.pend;
    for (let k = 0; k + 3 < P.length; k += 2) t.trench(P[k], P[k + 1], P[k + 2], P[k + 3], FAULT.width, FAULT.depth);
    const lx = P[P.length - 2], lz = P[P.length - 1];
    P.length = 0; P.push(lx, lz);
  }
  // dust curtain behind the front
  if (Math.random() < dt * 30) {
    const k = Math.random() * Math.min(d.i, FAULT.n) * FAULT.seg;
    _c.copy(e.pos).addScaledVector(d.dir, k);
    if (t) _c.y = t.heightAt(_c.x, _c.z) + 0.2;
    g.particles?.emit?.('dust', _c, 1, DUST_P);
  }
  return !(finished && d.pend.length < 4);
}
const faultRunner = {
  id: 'fault_runner',
  costMode: 'cast',
  desktopPitch: -0.9,
  equip(ctx) { warm(ctx, ['earth_rumble', 'stone_break']); show(ctx, 0.95); },
  unequip(ctx) { show(ctx, 1); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.done = true; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state; st.done = false; st.charge = 0.2;
    if (desktop(ctx) || !ctx.local) faultCast(ctx);
  },
  hold(ctx, dt) {
    const st = ctx.state; if (st.done) return;
    st.charge = Math.min(1, 0.2 + ctx.t * 2);
    headOf(ctx, _h);
    const low = ctx.hand.pos.y < _h.y - 0.7;
    if (ctx.t > 0.05 && low && ctx.hand.vel.y < -FAULT.slam) faultCast(ctx);
    hapticPulse(ctx, 'fr', 0.12, 0.08, 10);
  },
  release(ctx) { ctx.state.done = true; ctx.state.charge = 0; },
  update(ctx, dt) { show(ctx, cdActive(ctx) ? 0.7 : 0.95); heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const t = g.terrain;
    const o = pl.origin.clone();
    if (t && t.inside(o.x, o.z)) o.y = t.heightAt(o.x, o.z);
    const dir = new THREE.Vector3(pl.dir.x, 0, pl.dir.z);
    if (dir.lengthSq() < 1e-4) dir.set(0, 0, -1);
    dir.normalize();
    ars.entities.spawn(ctx, {
      key: 'fault_runner', cap: 2, life: 2.5, pos: o,
      data: { dir, a: o.clone(), dist: 0, i: 0, stopped: false, pend: [o.x, o.z], lastEdit: 0, hit: new Set(), seed: (Math.abs(o.x * 7.31 + o.z * 3.17) % 97) + 1 },
      update: faultStep,
    });
    burst(g, 'dustPuff', o, 1.2, _up);
    g.vfx?.ring?.(_c.copy(o).addScaledVector(_up, 0.1), null, { color: HEX.fault, radius: 2.2, life: 0.4, width: 0.2 });
    g.audio?.play?.('earth_rumble', o, { volume: 1, pitch: 0.9 });
    g.audio?.play?.('punch', o, { volume: 0.7, pitch: 0.6 });
  },
  model: makeModel((b) => {
    b.paint('#6e6052', 0, 0.2).rbox(0.1, 0.075, 0.11, 0.4, [0, 0.005, -0.01]);                       // stone knuckle block
    b.paint('#5a4e42', 0, 0.2).rbox(0.09, 0.06, 0.05, 0.4, [0, 0.0, 0.06]);                           // wrist plate
    b.paint('#ffb760', 1.1, 0.3)
      .box(0.004, 0.078, 0.06, [-0.02, 0.005, -0.03], [0, 0.3, 0])
      .box(0.004, 0.078, 0.05, [0.018, 0.005, -0.015], [0, -0.4, 0])
      .box(0.09, 0.004, 0.004, [0, 0.044, -0.045], [0, 0.2, 0]);                                      // glowing cracks
    b.paint('#7d6e5e', 0, 0.2).oct(0.018, [-0.035, 0.05, -0.06]).oct(0.014, [0.03, 0.048, -0.064]);   // knuckle studs
  }),
};

// ===================================================================================================== sinking_sand
// Deviations: hostile human players inside are slowed through the motion API (speed ×0.35, jump ×0.6) instead of
// opposing impulses and never get the 'sunk' stun (PvP comfort); AI hostiles get the spec's opposing impulses every
// 0.25 s (−v × mass × 0.7) and after 2 s inside a refreshed 0.5 s shock. Loose pieces inside get linear damping 4
// (restored when they leave / the zone ends). No sand tint (no terrain tint field API); no loop sound (sand_hiss n/a):
// 'earth_rumble' at the cast and a soft one every 2.5 s. VR: press the palm down (> 1 m/s) or hold ≥ 0.4 s and release.
const SAND = { R: 5, life: 10, tick: 0.25, drag: 0.7, sink: 2, stun: 0.5, range: 25 };
function sandCast(ctx) {
  const st = ctx.state;
  if (st.done) return; st.done = true; st.charge = 0;
  if (!st.ok) { ctx.fizzle('target'); return; }
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  kick(ctx, 0.02, -0.3, 0.7, 70);
  ctx.cast(st.tgt, _up, 1, null);
}
function sandGrounded(g, c) {
  const t = g.terrain; if (!t) return true;
  return c.position.y - t.heightAt(c.position.x, c.position.z) < 0.7;
}
function sandStep(e, dt) {
  const g = e.ctx.game, d = e.data, base = e.pos, owner = e.owner;
  const R2 = SAND.R * SAND.R;
  // local player (every peer slows its own)
  const pl = g.player;
  if (!d.frozen && pl && pl.alive && pl !== owner && g.isHostile(owner, pl)) {
    const dx = pl.position.x - base.x, dz = pl.position.z - base.z;
    if (dx * dx + dz * dz < R2 && sandGrounded(g, pl) && pl.motion) {
      pl.motion.speedScale *= 0.35; pl.motion.jumpScale *= 0.6;
    }
  }
  d.tickT -= dt;
  if (d.tickT <= 0) {
    d.tickT += SAND.tick; d.gen++;
    // hostile AI
    if (!d.frozen) {
      const list = kit.combatantsCopy(g, d.combat);
      for (let i = 0; i < list.length; i++) {
        const c = list[i];
        if (!c.alive || c === owner || !g.isHostile(owner, c) || c.kind !== 'actor' || c.def?.flying) { d.inT.delete(c); continue; }
        const dx = c.position.x - base.x, dz = c.position.z - base.z;
        if (dx * dx + dz * dz > R2 || !sandGrounded(g, c)) { d.inT.delete(c); continue; }
        const tin = (d.inT.get(c) || 0) + SAND.tick;
        d.inT.set(c, tin);
        if (e.ctx.authority) {
          const v = c.velocity, m = (c.mass || 80) * SAND.drag;
          if (v) { _a.set(-v.x * m, 0, -v.z * m); c.applyImpulse?.(_a); }
          if (tin >= SAND.sink && !isBoss(c)) kit.stun(e.ctx, c, SAND.stun);
        }
        // grains stream toward the victim, dust to the knees
        _c.set(c.position.x - dx * 0.4, c.position.y + 0.1, c.position.z - dz * 0.4);
        SAND_P.dir.set(dx, 0.4, dz).normalize();
        g.particles?.emit?.('clod', _c, 2, SAND_P);
        if (tin >= SAND.sink) { _c.set(c.position.x, c.position.y + 0.3, c.position.z); g.particles?.emit?.('dust', _c, 1, DUST_P); }
      }
    }
    // loose pieces: heavy damping while inside
    d.scanGen = d.gen;
    _sandData = d; _sandBase = base;
    g.pieces?.forEachInSphere?.(base, SAND.R, _sandPcCb);
    _sandData = null; _sandBase = null;
    for (const [pc, rec] of d.pcs) {
      if (rec.gen === d.gen) continue;
      if (pc.alive !== false && pc.body) { try { pc.body.setLinearDamping(rec.orig); } catch (err) { /* removed */ } }
      d.pcs.delete(pc);
    }
  }
  // visuals: swirling dust ring + slow ripples
  d.spin += dt * 0.9;
  for (let i = 0; i < 2; i++) {
    const a = d.spin * (i ? -1 : 1) + i * Math.PI + Math.random() * 0.6, r = SAND.R * (0.35 + 0.6 * Math.random());
    _c.set(base.x + Math.cos(a) * r, base.y + 0.15, base.z + Math.sin(a) * r);
    if (g.terrain) _c.y = g.terrain.heightAt(_c.x, _c.z) + 0.15;
    if (Math.random() < dt * 20) g.particles?.emit?.('dust', _c, 1, DUST_P);
  }
  d.ringT -= dt;
  if (d.ringT <= 0) {
    d.ringT = 0.8;
    _c.copy(base); _c.y += 0.12;
    g.vfx?.ring?.(_c, _up, { color: HEX.sand, radius: SAND.R * (0.5 + 0.5 * hash01(d.n++, 3)), life: 1.4, width: 0.12 });
  }
  d.sndT -= dt;
  if (d.sndT <= 0) { d.sndT = 2.5; g.audio?.play?.('earth_rumble', base, { volume: 0.25, pitch: 1.6 }); }
  return true;
}
let _sandData = null, _sandBase = null;
const _sandPcCb = (pc) => {
  const d = _sandData;
  if (pc.static || !pc.body || pc.heldBy) return;
  const dx = pc.position.x - _sandBase.x, dz = pc.position.z - _sandBase.z;
  if (dx * dx + dz * dz > SAND.R * SAND.R) return;
  let rec = d.pcs.get(pc);
  if (!rec) {
    if (d.pcs.size >= 24) return;
    let orig = 0.02;
    try { orig = pc.body.linearDamping(); pc.body.setLinearDamping(4); } catch (err) { return; }
    rec = { orig, gen: 0 }; d.pcs.set(pc, rec);
  }
  rec.gen = d.gen;
};
function sandEnd(e) {
  for (const [pc, rec] of e.data.pcs) if (pc.alive !== false && pc.body) { try { pc.body.setLinearDamping(rec.orig); } catch (err) { /* removed */ } }
  e.data.pcs.clear(); e.data.inT.clear();
}
const sinkingSand = {
  id: 'sinking_sand',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['earth_rumble']); show(ctx, 0.9); ctx.state.tgt = ctx.state.tgt || new THREE.Vector3(); },
  unequip(ctx) { show(ctx, 1); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.done = true; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state; st.done = false; st.tgt = st.tgt || new THREE.Vector3();
    st.ok = groundOrAhead(ctx, SAND.range, 7, st.tgt);
    if (desktop(ctx) || !ctx.local) sandCast(ctx);
  },
  hold(ctx, dt) {
    const st = ctx.state; if (st.done) return;
    if (ctx.hand.vel.y > -0.6 && groundTarget(ctx, SAND.range, _p)) { st.tgt.copy(_p); st.ok = true; }
    st.charge = st.ok ? Math.min(1, ctx.t / 0.4) : 0.1;
    if (st.ok && ctx.local && ctx.spells?.fx) {
      for (let i = 0; i < 10; i++) {
        const a = i / 10 * TAU + ctx.t * 0.8;
        _h.set(st.tgt.x + Math.cos(a) * SAND.R, st.tgt.y + 0.2, st.tgt.z + Math.sin(a) * SAND.R);
        glow(ctx, _h, 0.35, COL.sand, 0.5, 0.2);
      }
    }
    if (ctx.t > 0.08 && ctx.hand.vel.y < -1) sandCast(ctx);
  },
  release(ctx) {
    const st = ctx.state; st.charge = 0;
    if (!st.done && !ctx.cancelled && tracked(ctx) && ctx.t >= 0.4) sandCast(ctx);
    st.done = true;
  },
  update(ctx, dt) { show(ctx, cdActive(ctx) ? 0.5 : 0.9); heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g), t = g.terrain; if (!ars) return;
    const c = pl.origin;
    const i = t?.indexAt ? t.indexAt(c.x, c.z) : -1;
    const frozen = !!(t && i >= 0 && t.frozen && t.frozen[i] > 0.5);
    if (t && !frozen && t.inside(c.x, c.z)) { t.crater(c.x, c.z, SAND.R, 0.6, { rim: 0 }); g.grass?.refresh?.(c, SAND.R * 1.5); }
    const base = c.clone(); if (t && t.inside(c.x, c.z)) base.y = t.heightAt(c.x, c.z);
    ars.entities.spawn(ctx, {
      key: 'sinking_sand', cap: 1, life: SAND.life, pos: base,
      data: { frozen, tickT: 0.1, ringT: 0, sndT: 2.5, spin: 0, n: 1, gen: 0, scanGen: 0, inT: new Map(), pcs: new Map(), combat: [] },
      update: sandStep, end: sandEnd,
    });
    burst(g, 'dirtSpray', base, 1.4, _up);
    burst(g, 'dustPuff', base, 1.6);
    g.vfx?.ring?.(_c.copy(base).addScaledVector(_up, 0.1), _up, { color: HEX.sand, radius: SAND.R, life: 0.6, width: 0.3 });
    g.audio?.play?.('earth_rumble', base, { volume: 0.9, pitch: 1.3 });
  },
  model: makeModel((b) => {
    b.paint('#5a4632', 0, 0.2).torus(0.042, 0.008, [0, 0, 0.03], [0, 0, 0], TAU, 18, 6);             // wrist band
    b.paint('#c9a46a', 0, 0.2).cyl(0.055, 0.03, 0.02, [0, -0.045, -0.05], [0, 0, 0], 14);              // sand disc under the palm
    b.paint('#e0c080', 0.5, 0.2).torus(0.04, 0.004, [0, -0.06, -0.05], [Math.PI / 2, 0, 0], TAU, 18, 4)
      .torus(0.025, 0.004, [0, -0.07, -0.05], [Math.PI / 2, 0, 0.5], TAU, 14, 4);                      // swirl rings
    b.paint('#f0d8a0', 0.8, 0.2).sphere(0.008, [0.02, -0.08, -0.05]).sphere(0.006, [-0.018, -0.085, -0.04]);
  }),
};

// ===================================================================================================== crystal_fangs
// Deviations: the 7 spikes form a forward wedge inside the 50° fan (edges at 2 m, the centre spike at 9 m), so the
// staggered 0.04 s/m eruption rings outward like an arpeggio; each eruption: 22 cut dmg once per target per cast
// (hostiles within 1 m) and a 6 m/s up-forward toss. A spike is not spawned where it would overlap the local player
// or a combatant (they are tossed instead). Spikes are static 'crystal' pieces for 20 s (cap 2 casts = 14 spikes),
// then they crumble away (hits shatter them earlier into throwable shards: brittle crystal). Sounds 'ice_crack' rising arpeggio + 'glass_break' + 'stone_break'
// (crystal_chime / rock_crack n/a). VR: hand low, rake up (> 1.8 m/s); desktop / AI: click (forward if no ground).
const FANG = { n: 7, fan: 50, near: 2, far: 9, stagger: 0.04, life: 20, r: 1.0, dmg: 22, toss: 6, range: 12, rake: 1.8, tilt: 25 * DEG };
const FANG_PTS = new Float32Array([-0.3, -1.3, -0.3, 0.3, -1.3, -0.3, 0.3, -1.3, 0.3, -0.3, -1.3, 0.3, 0.04, 1.3, -0.02]);
const FANG_SIZE = new THREE.Vector3(0.7, 2.6, 0.7);
let _fangCtx = null, _fangHit = null, _fangDir = null, _fangBlocked = false, _fangPos = null;
const _fangCb = (c, p) => {
  const hd = Math.hypot(c.position.x - _fangPos.x, c.position.z - _fangPos.z);
  if (hd < 0.8) _fangBlocked = true;
  if (_fangHit.has(c)) return; _fangHit.add(c);
  hurt(_fangCtx, c, FANG.dmg, 'cut', p, _up);
  shove(_fangCtx, c, _fangDir, FANG.toss, 0.7);
  burst(_fangCtx.game, 'glassShards', p, 0.6, _up, '#ffe2a0');
};
function fangCast(ctx) {
  const st = ctx.state;
  if (st.done) return; st.done = true; st.charge = 0;
  flatLook(ctx, _d);
  if (desktop(ctx) || !tracked(ctx)) {
    const s = aimSurface(ctx, FANG.range, kit.Q.ground);
    if (s && s.normal.y > 0.3) { _a.subVectors(s.point, ctx.owner.position); _a.y = 0; if (_a.lengthSq() > 0.25) _d.copy(_a).normalize(); }
  }
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  kick(ctx, 0.02, 0.5, 0.8, 80);
  ctx.cast(ctx.owner.position, _d, 1, null);
}
function fangErupt(e, i) {
  const g = e.ctx.game, d = e.data;
  const ang = (-FANG.fan / 2 + i * FANG.fan / (FANG.n - 1)) * DEG;
  const dist = d.dists[i];
  const ca = Math.cos(ang), sa = Math.sin(ang);
  _d.set(d.dir.x * ca - d.dir.z * sa, 0, d.dir.x * sa + d.dir.z * ca);       // rotate about Y
  _p.copy(e.pos).addScaledVector(_d, dist);
  if (g.terrain && !g.terrain.inside(_p.x, _p.z)) return;
  _p.y = groundAt(g, _p, 2, 6);
  if (!Number.isFinite(_p.y)) return;
  // impale
  _c.copy(_p); _c.y += 0.9;
  _fangCtx = e.ctx; _fangHit = d.hit; _fangDir = _d; _fangBlocked = false; _fangPos = _p;
  forEachCombatant(e.ctx, _c, FANG.r, _fangCb);
  const blocked = _fangBlocked;
  _fangCtx = null; _fangHit = null; _fangDir = null; _fangPos = null;
  g.pieces?.applyImpulseSphere?.(_c, 1.3, 4, { up: 0.9, owner: e.owner, damage: 0, breakStatic: false });
  // the spike (static, tilted 25° outward)
  _a.crossVectors(_up, _d).normalize();
  _q.setFromAxisAngle(_a, FANG.tilt);
  _h.copy(_p).addScaledVector(_up, 0.75);
  _t.copy(_up).applyQuaternion(_q).multiplyScalar(1.3).add(_h);                 // tip
  _b.copy(_h).addScaledVector(_up, 0.0);
  const P = g.pieces;
  if (!blocked && P?.spawnConvex && !overlapsPlayer(g, _b, FANG_SIZE, 0.1)) {
    const s = P.spawnConvex({ points: FANG_PTS, pos: _h.clone(), quat: _q.clone(), material: 'crystal', static: true, color: i % 2 ? '#f2d690' : '#e8c878' });
    if (s) { s.thrower = e.owner; d.spikes.push(s); }
  }
  burst(g, 'glassShards', _t, 0.7, _up, '#ffe8b0');
  burst(g, 'dirtSpray', _p, 0.6, _up);
  g.vfx?.flash?.(_t, HEX.fang, 0.7, 0.12);
  g.audio?.play?.('ice_crack', _t, { volume: 0.7, pitch: 0.9 + d.k * 0.12 });
  if (d.k === 1) g.audio?.play?.('stone_break', _p, { volume: 0.7, pitch: 0.8 });
}
function fangStep(e) {
  const d = e.data;
  while (d.k < FANG.n && d.delays[d.order[d.k]] <= e.age) fangErupt(e, d.order[d.k++]);
  if (d.k >= FANG.n) {
    for (let i = d.spikes.length - 1; i >= 0; i--) if (d.spikes[i].alive === false) d.spikes.splice(i, 1);
    if (!d.spikes.length) return false;
  }
  return true;
}
function fangEnd(e, reason) {
  const g = e.ctx.game, d = e.data;
  for (let i = 0; i < d.spikes.length; i++) {
    const s = d.spikes[i];
    if (s.alive === false) continue;
    if (reason === 'expired') burst(g, 'glassShards', s.position, 0.6, _up, '#ffe2a0');
    g.pieces?.remove?.(s);
  }
  if (reason === 'expired') g.audio?.play?.('glass_break', e.pos, { volume: 0.5, pitch: 1.4 });
  d.spikes.length = 0;
}
const crystalFangs = {
  id: 'crystal_fangs',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['ice_crack', 'glass_break', 'stone_break']); show(ctx, 0.95); },
  unequip(ctx) { show(ctx, 1); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.done = true; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state; st.done = false; st.low = false; st.charge = 0.15;
    if (desktop(ctx) || !ctx.local) fangCast(ctx);
  },
  hold(ctx) {
    const st = ctx.state; if (st.done) return;
    headOf(ctx, _h);
    if (ctx.hand.pos.y < _h.y - 0.55) st.low = true;
    st.charge = st.low ? 0.7 : 0.3;
    flatLook(ctx, _d);
    const v = ctx.hand.vel;
    if (ctx.t > 0.05 && st.low && v.y > FANG.rake && v.x * _d.x + v.z * _d.z > -0.3) fangCast(ctx);
    if (ctx.local && st.low && Math.random() < 0.3) { gripPoint(ctx, 0, 0.02, -0.08, _p); ctx.game.particles?.emit?.('shard', _p, 1, MOTE_P_GOLD); }
  },
  release(ctx) { ctx.state.done = true; ctx.state.charge = 0; },
  update(ctx, dt) { show(ctx, cdActive(ctx) ? 0.6 : 0.95); heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const dir = new THREE.Vector3(pl.dir.x, 0, pl.dir.z);
    if (dir.lengthSq() < 1e-4) dir.set(0, 0, -1);
    dir.normalize();
    const dists = [], delays = [], order = [];
    for (let i = 0; i < FANG.n; i++) {
      const k = Math.abs(i - (FANG.n - 1) / 2) / ((FANG.n - 1) / 2);
      dists.push(FANG.far - (FANG.far - FANG.near) * k);
      delays.push(dists[i] * FANG.stagger);
      order.push(i);
    }
    order.sort((a, b) => delays[a] - delays[b] || a - b);
    ars.entities.spawn(ctx, {
      key: 'crystal_fangs', cap: 2, life: FANG.life, pos: pl.origin,
      data: { dir, dists, delays, order, k: 0, spikes: [], hit: new Set() },
      update: fangStep, end: fangEnd,
    });
    g.audio?.play?.('earth_rumble', pl.origin, { volume: 0.6, pitch: 1.3 });
  },
  model: makeModel((b) => {
    b.paint('#5a4a3a', 0, 0.2).torus(0.042, 0.008, [0, 0, 0.03], [0, 0, 0], TAU, 18, 6);             // wrist band
    b.paint('#6e5c48', 0, 0.2).rbox(0.09, 0.025, 0.07, 0.4, [0, 0.035, -0.02]);                        // back-of-hand plate
    b.paint('#f2d690', 0.6, 0.9)
      .cone(0.012, 0.09, [-0.03, 0.06, -0.06], [-1.1, 0, 0.15], 5)
      .cone(0.014, 0.11, [0, 0.065, -0.065], [-1.1, 0, 0], 5)
      .cone(0.012, 0.09, [0.03, 0.06, -0.06], [-1.1, 0, -0.15], 5);                                   // three crystal claws
    b.paint('#fff0c8', 1.1, 0.9).oct(0.012, [0, 0.05, -0.02]);
  }),
};
const MOTE_P_GOLD = { dir: new THREE.Vector3(0, 1, 0), spread: 0.8, speed: [0.2, 0.6], size: [0.02, 0.035], life: [0.25, 0.45], color: 0xffe2a0 };

// ===================================================================================================== orbit_stones
// Deviations: def.override.cost = 0 and the 28 mana are drained when the rocks are raised (the caster checks the
// catalogue cost on every press, which would block firing the rocks below 28 mana); the cooldown starts when the
// last rock is gone. 3 rocks (description: 三つ) of ~0.2 m (~35 kg) spring-driven on a 1.7 m orbit at chest height,
// one turn per 2.6 s; their real colliders block projectiles and bump enemies (normal piece impact rule). Tap: the
// rock nearest the aim flies at 32 m/s (thrower = owner). Lasts 20 s. VR: press and lift the hand (> 1.2 m/s) or hold
// 0.3 s and release; desktop / AI: click to raise, click to fire. Sounds 'whoosh', 'tk_throw', 'earth_rumble'.
const ORBIT = { n: 3, r: 1.7, period: 2.6, k: 10, maxV: 18, speed: 32, life: 20, cost: 28, cd: 6, rise: 1.2 };
const ORBIT_KEY = keysOf('orbit_stones');
const ROCK_PTS = (() => {
  const a = [], n = 9;
  for (let i = 0; i < n; i++) {
    const y = 1 - (i + 0.5) * 2 / n, r = Math.sqrt(1 - y * y), th = i * 2.399;
    const s = 0.17 + 0.05 * hash01(3.3, i);
    a.push(Math.cos(th) * r * s * 1.1, y * s * 0.85, Math.sin(th) * r * s);
  }
  return new Float32Array(a);
})();
const RAISE = { raise: 1 };
const FIRE = [{ fire: 0 }, { fire: 1 }, { fire: 2 }];

function orbitRaise(ctx) {
  const st = ctx.state;
  if (st.done) return; st.done = true; st.charge = 0;
  flatLook(ctx, _d);
  _p.copy(ctx.owner.position).addScaledVector(_d, 1.5);
  if (ctx.game.terrain && !ctx.game.terrain.inside(_p.x, _p.z)) { ctx.fizzle('target'); return; }
  if (!ctx.drain(ORBIT.cost)) { ctx.fizzle('mana'); return; }
  kick(ctx, 0.02, 0.5, 0.8, 80);
  ctx.cast(_p, _d, 1, RAISE);
}
function orbitFire(ctx, e) {
  const d = e.data;
  ctx.aim(_d, 6);
  const ap = ctx.local && ctx.game.rig && !ctx.game.rig.isXR ? ctx.game.rig.head : ctx.hand.aimPos;
  let best = -1, bd = -2;
  for (let i = 0; i < d.rocks.length; i++) {
    const r = d.rocks[i];
    if (d.fired[i] || !r || r.alive === false) continue;
    _a.subVectors(r.position, ap).normalize();
    const s = _a.dot(_d);
    if (s > bd) { bd = s; best = i; }
  }
  if (best < 0) return false;
  kick(ctx, 0.04, 0.3, 0.8, 60);
  ctx.cast(d.rocks[best].position, _d, 1, FIRE[best]);
  return true;
}
function orbitStep(e, dt) {
  const g = e.ctx.game, d = e.data, o = e.owner;
  if (!o || !o.alive) return false;
  kit.aimPointOf(o, _c);
  let live = 0;
  const w = TAU / ORBIT.period, k = e.age < 0.5 ? 4 : ORBIT.k;
  for (let i = 0; i < d.rocks.length; i++) {
    const r = d.rocks[i];
    if (!r || r.alive === false) { d.fired[i] = true; if (d.tr[i]) { d.tr[i].end?.(); d.tr[i] = null; } continue; }
    if (d.fired[i]) {
      if (d.tr[i]) { if (e.age - d.firedAt[i] < 0.8) d.tr[i].push?.(r.position); else { d.tr[i].end?.(); d.tr[i] = null; } }
      continue;
    }
    if (r.heldBy) { d.fired[i] = true; continue; }                                    // telekinesis took it
    live++;
    const a = e.age * w + i * TAU / ORBIT.n;
    _t.set(_c.x + Math.cos(a) * ORBIT.r, _c.y - 0.1 + 0.15 * Math.sin(e.age * 2 + i * 2), _c.z + Math.sin(a) * ORBIT.r);
    _v.subVectors(_t, r.position).multiplyScalar(k);
    const s = _v.length(); if (s > ORBIT.maxV) _v.multiplyScalar(ORBIT.maxV / s);
    setLinvel(r, _v.x, _v.y, _v.z);
    if (Math.random() < dt * 3) g.particles?.emit?.('dust', r.position, 1, DUST_P);
  }
  for (let i = 0; i < d.tr.length; i++) if (d.tr[i]) live++;
  d.passT -= dt;
  if (d.passT <= 0 && live) { d.passT = ORBIT.period / ORBIT.n; g.audio?.play?.('whoosh', _c, { volume: 0.18, pitch: 0.6 }); }
  return live > 0;
}
function orbitEnd(e, reason) {
  const d = e.data;
  for (let i = 0; i < d.tr.length; i++) { d.tr[i]?.end?.(); d.tr[i] = null; }
  if (e.ctx.authority && reason !== 'clear') startCooldown(e.ctx, ORBIT.cd);
  if (reason !== 'clear') for (let i = 0; i < d.rocks.length; i++) { const r = d.rocks[i]; if (!d.fired[i] && r && r.alive !== false) burst(e.ctx.game, 'dustPuff', r.position, 0.4); }
}
const orbitStones = {
  id: 'orbit_stones',
  costMode: 'cast',
  override: { cost: 0 },          // the 28 mana are drained at the raise (see deviations above)
  equip(ctx) { warm(ctx, ['earth_rumble', 'whoosh', 'tk_throw']); show(ctx, 0.9); },
  unequip(ctx) {
    // swapping away with stones up must not skip the cooldown (orbitEnd skips it on 'clear'; SpellCaster saves it per entry)
    const ars = arsenalOf(ctx.game), key = keyOf(ORBIT_KEY, ctx.side);
    if (ctx.authority !== false && ars?.entities.find(key, ctx.owner)) startCooldown(ctx, ORBIT.cd);
    ars?.entities.clear(key, ctx.owner); show(ctx, 1); heldPose(ctx, 0);
  },
  cancel(ctx) { ctx.state.done = true; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state; st.done = false; st.charge = 0.2;
    const e = arsenalOf(ctx.game)?.entities.find(keyOf(ORBIT_KEY, ctx.side), ctx.owner);
    if (e) { st.done = true; if (!orbitFire(ctx, e)) ctx.fizzle('empty'); return; }
    if (desktop(ctx) || !ctx.local) orbitRaise(ctx);
  },
  hold(ctx) {
    const st = ctx.state; if (st.done) return;
    st.charge = Math.min(1, 0.2 + ctx.t * 2.5);
    if (ctx.t > 0.05 && ctx.hand.vel.y > ORBIT.rise) orbitRaise(ctx);
  },
  release(ctx) {
    const st = ctx.state; st.charge = 0;
    if (!st.done && !ctx.cancelled && tracked(ctx) && ctx.t >= 0.3) orbitRaise(ctx);
    st.done = true;
  },
  update(ctx, dt) {
    const e = ctx.local ? arsenalOf(ctx.game)?.entities.find(keyOf(ORBIT_KEY, ctx.side), ctx.owner) : null;
    show(ctx, e ? 0.6 : cdActive(ctx) ? 0.5 : 0.9);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const key = keyOf(ORBIT_KEY, ctx.side), ex = pl.extra || {};
    if (ex.raise) {
      const P = g.pieces, t = g.terrain, c = pl.origin;
      if (t && t.inside(c.x, c.z)) { t.crater(c.x, c.z, 1, 0.3, { rim: 0.3 }); g.grass?.refresh?.(c, 1.5); }
      const gy = t && t.inside(c.x, c.z) ? t.heightAt(c.x, c.z) : c.y;
      const rocks = [];
      if (P?.spawnConvex) {
        for (let i = 0; i < ORBIT.n; i++) {
          const a = i * TAU / ORBIT.n;
          _p.set(c.x + Math.cos(a) * 0.45, gy + 0.35, c.z + Math.sin(a) * 0.45);
          _v.set(0, 6, 0);
          const r = P.spawnConvex({ points: ROCK_PTS, pos: _p.clone(), material: 'stone', static: false, linvel: _v.clone(), color: i === 1 ? '#a08660' : '#8c7a62' });
          if (r) { r.thrower = ctx.owner; rocks.push(r); }
        }
      }
      burst(g, 'dirtSpray', _p.set(c.x, gy, c.z), 1, _up);
      g.audio?.play?.('earth_rumble', c, { volume: 0.8, pitch: 1.2 });
      if (!rocks.length) { if (ctx.local) refund(ctx.owner, ORBIT.cost); return; }
      ars.entities.spawn(ctx, {
        key, cap: 1, life: ORBIT.life, pos: c,
        data: { rocks, fired: rocks.map(() => false), firedAt: rocks.map(() => 0), tr: rocks.map(() => null), passT: 0.5 },
        update: orbitStep, end: orbitEnd,
      });
      return;
    }
    const e = ars.entities.find(key, ctx.owner);
    if (!e || ex.fire === undefined) return;
    const d = e.data, i = ex.fire, r = d.rocks[i];
    if (!r || r.alive === false || d.fired[i]) return;
    d.fired[i] = true; d.firedAt[i] = e.age;
    _d.copy(pl.dir).normalize();
    setLinvel(r, _d.x * ORBIT.speed, _d.y * ORBIT.speed, _d.z * ORBIT.speed);
    try { r.body?.enableCcd?.(true); } catch (err) { /* ignore */ }
    r.thrower = ctx.owner;
    d.tr[i] = g.vfx?.trail?.({ color: HEX.orbit, width: 0.12, life: 0.3, core: 0.4 }) || null;
    burst(g, 'dustPuff', r.position, 0.5, _d);
    g.audio?.play?.('tk_throw', r.position, { volume: 0.8, pitch: 0.8 });
    g.audio?.play?.('whoosh', r.position, { volume: 0.5, pitch: 0.7 });
  },
  model: makeModel((b) => {
    b.paint('#5e5040', 0, 0.2).torus(0.042, 0.009, [0, 0, 0.03], [0, 0, 0], TAU, 18, 6);             // wrist band
    b.paint('#ffc070', 0.8, 0.3).torus(0.075, 0.0025, [0, 0.03, -0.03], [Math.PI / 2 - 0.3, 0, 0], TAU, 28, 4); // orbit ring
    b.paint('#8c7a62', 0, 0.2).oct(0.018, [0.075, 0.03, -0.03], [0.4, 0.3, 0])
      .oct(0.016, [-0.04, 0.05, -0.09], [0.2, 0.9, 0.3]).oct(0.017, [-0.035, 0.01, 0.03], [0.7, 0.1, 0.5]); // three pebbles
  }),
};

// ===================================================================================================== titan_palm
// Deviations: the fist is a virtual body (no Rapier kinematic collider, which would shove the caster's own capsule):
// it moves toward head + (hand − head) × 4 + forward × 2 (desktop: 4 m along the crosshair, offset to the hand's side; mouse sweeps it) at
// ≤ 16 m/s and, above 4 m/s, knocks pieces with pieces.applyImpulseSphere(r 1.8, min(13, 0.8 v), breakStatic) every
// 0.08 s; hostiles it overlaps take min(24, 2 v) impact (once per 0.7 s each; spec cap 30 lowered for the 22 mana/s
// channel) and are knocked min(13, 0.8 v) m/s. Downward slam (vy < −8 near the ground): worldFX.crater r 2 depth 0.5
// and a 14 dmg ring (r 3), 1.5 s apart. Drawn with the instanced magic stone blocks (palm + 3 fingers + thumb).
// Sounds 'earth_rumble' loop + 'hammer_hit' / 'stone_hit' (stone_move / rock_impact n/a).
const TITAN = { scale: 4, ahead: 2, desk: 4, maxV: 16, hitV: 4, dmgK: 2, dmgMax: 24, knockK: 0.8, knockMax: 13, per: 0.7, r: 0.95, slamVy: -8, slamCd: 1.5, slamDmg: 14 };
const TITAN_KEY = keysOf('titan_palm');
// palm + 3 finger blocks + thumb (fist space: -Z forward, +Y up; metres at full size)
const TITAN_BLOCKS = [
  { o: [0, 0, 0.1], s: [1.1, 0.75, 0.95], c: COL.stone },
  { o: [-0.36, 0.08, -0.55], s: [0.34, 0.5, 0.42], c: COL.stoneLight },
  { o: [0, 0.1, -0.58], s: [0.34, 0.54, 0.44], c: COL.stoneDark },
  { o: [0.36, 0.08, -0.55], s: [0.34, 0.5, 0.42], c: COL.stoneLight },
  { o: [0.55, -0.22, -0.2], s: [0.3, 0.32, 0.55], c: COL.stoneDark },
];
const TITAN_ON = { spawn: 1 }, TITAN_OFF = { end: 1 };
let _titanCtx = null, _titanD = null, _titanV = 0, _titanNow = 0;
const _titanCb = (c, p) => {
  const d = _titanD;
  if (_titanNow - (d.hitT.get(c) ?? -9) < TITAN.per) return;
  d.hitT.set(c, _titanNow);
  hurt(_titanCtx, c, Math.min(TITAN.dmgMax, TITAN.dmgK * _titanV), 'impact', p, d.dir);
  shove(_titanCtx, c, d.dir, Math.min(TITAN.knockMax, TITAN.knockK * _titanV), 0.3);
  const g = _titanCtx.game;
  burst(g, 'stoneChips', p, 0.9, d.dir); burst(g, 'dustPuff', p, 0.7);
  g.audio?.play?.('hammer_hit', p, { volume: 1, pitch: 0.6 });
  _titanCtx.haptic?.(1, 80);
  d.punch = 1;
};
let _slamCtx = null;
const _slamCb = (c, p) => { hurt(_slamCtx, c, TITAN.slamDmg, 'impact', p, _up); shove(_slamCtx, c, _up, 5, 1); };
const TITAN_IMP = { dir: null, coneCos: 0.2, up: 0.2, owner: null, damage: 10, breakStatic: true };

function titanTarget(e, out) {
  const fc = e.ctx, h = fc.hand;
  headOf(fc, _h);
  if (!h) return out.copy(e.pos);
  if (tracked(fc)) {
    flatLook(fc, _a);
    out.subVectors(h.pos, _h).multiplyScalar(TITAN.scale).add(_h).addScaledVector(_a, TITAN.ahead);
  } else {
    out.subVectors(h.pos, _h).multiplyScalar(1.3).add(_h).addScaledVector(h.aimDir, TITAN.desk);   // off to the hand's side
  }
  const t = fc.game.terrain;
  if (t && t.inside(out.x, out.z)) out.y = Math.max(out.y, t.heightAt(out.x, out.z) + 0.55);
  return out;
}
function titanStep(e, dt) {
  const g = e.ctx.game, d = e.data, o = e.owner;
  if (!o || !o.alive) return false;
  titanTarget(e, _t);
  _v.subVectors(_t, e.pos);
  const len = _v.length(), max = TITAN.maxV * dt;
  if (len > max) _v.multiplyScalar(max / len);
  e.pos.add(_v);
  d.vel.copy(_v).divideScalar(Math.max(1e-3, dt));
  const v = d.vel.length();
  if (v > 1e-3) d.dir.copy(d.vel).divideScalar(v);
  // orientation: follow the hand
  const h = e.ctx.hand;
  if (h) d.quat.slerp(titanQ(e.ctx, _qT), Math.min(1, 12 * dt));
  // draw (instanced lit stone blocks; rune seams glow with speed)
  const blocks = e.ctx.spells?.fx?.blocks;
  d.punch = Math.max(0, d.punch - dt * 3);
  if (blocks) {
    const gl = 0.15 + Math.min(0.5, v * 0.03) + d.punch * 0.6;
    for (let i = 0; i < TITAN_BLOCKS.length; i++) {
      const B = TITAN_BLOCKS[i];
      _p.set(B.o[0], B.o[1], B.o[2]).applyQuaternion(d.quat).add(e.pos);
      _s.set(B.s[0], B.s[1], B.s[2]);
      _m.compose(_p, d.quat, _s);
      blocks.add(_m, B.c, i === 0 ? gl : gl * 0.6);
    }
  }
  if (v > 3 && Math.random() < dt * 25) g.particles?.emit?.('dust', e.pos, 1, DUST_P);
  if (d.loop) { d.loop.setPosition?.(e.pos); d.loop.setPitch?.(0.6 + Math.min(0.8, v * 0.05)); }
  // strikes
  const now = g.time.now;
  if (v > TITAN.hitV) {
    _titanCtx = e.ctx; _titanD = d; _titanV = v; _titanNow = now;
    forEachCombatant(e.ctx, e.pos, TITAN.r, _titanCb);
    _titanCtx = null; _titanD = null;
    d.tickT -= dt;
    if (d.tickT <= 0) {
      d.tickT = 0.08;
      TITAN_IMP.dir = d.dir; TITAN_IMP.owner = o; TITAN_IMP.damage = e.ctx.authority ? 10 : 0;
      const n = g.pieces?.applyImpulseSphere?.(e.pos, 1.8, Math.min(TITAN.knockMax, TITAN.knockK * v), TITAN_IMP) || 0;
      TITAN_IMP.dir = null;
      if (n > 0 && now - d.sndT > 0.25) { d.sndT = now; g.audio?.play?.('stone_hit', e.pos, { volume: 0.9, pitch: 0.6 }); burst(g, 'stoneChips', e.pos, 0.8, d.dir); e.ctx.haptic?.(0.7, 50); }
    }
  }
  // slam
  const t = g.terrain;
  if (d.vel.y < TITAN.slamVy && t && t.inside(e.pos.x, e.pos.z) && now - d.slamT > TITAN.slamCd) {
    const gy = t.heightAt(e.pos.x, e.pos.z);
    if (e.pos.y - gy < 1.2) {
      d.slamT = now;
      _c.set(e.pos.x, gy, e.pos.z);
      g.worldFX?.crater?.(_c, 2, 0.5, { scorch: 0 });
      _slamCtx = e.ctx; forEachCombatant(e.ctx, _c, 3, _slamCb); _slamCtx = null;
      g.vfx?.ring?.(_p.copy(_c).addScaledVector(_up, 0.1), _up, { color: HEX.titan, radius: 3.5, life: 0.45, width: 0.3 });
      burst(g, 'dustPuff', _c, 1.6); burst(g, 'stoneChips', _c, 1.2, _up);
      g.audio?.play?.('earth_rumble', _c, { volume: 1, pitch: 0.8 });
      g.audio?.play?.('hammer_hit', _c, { volume: 1, pitch: 0.45 });
      e.ctx.haptic?.(1, 120);
    }
  }
  return true;
}
const titanPalm = {
  id: 'titan_palm',
  costMode: 'channel',
  desktopPitch: -0.9,
  equip(ctx) { warm(ctx, ['earth_rumble', 'hammer_hit', 'stone_hit']); show(ctx, 0.95); },
  unequip(ctx) { arsenalOf(ctx.game)?.entities.clear(keyOf(TITAN_KEY, ctx.side), ctx.owner); show(ctx, 1); heldPose(ctx, 0); },
  press(ctx) {
    ctx.origin(_p, 0.2);
    ctx.sound('earth_rumble', _p, { volume: 0.6, pitch: 1.4 });
    ctx.haptic(0.6, 60);
    ctx.cast(_p, ctx.hand.aimDir, 1, TITAN_ON);
  },
  hold(ctx) {
    const e = arsenalOf(ctx.game)?.entities.find(keyOf(TITAN_KEY, ctx.side), ctx.owner);
    if (!e) { if (ctx.t > 0.3) { startCooldown(ctx, ctx.def.cooldown ?? 2); ctx.finish(); } return; }
    const v = e.data.vel.length();
    ctx.state.charge = Math.min(1, 0.3 + v / TITAN.maxV);
    hapticPulse(ctx, 'tp', 0.1, 0.05 + Math.min(0.4, v * 0.025), 12);
  },
  release(ctx) {
    ctx.state.charge = 0;
    const e = arsenalOf(ctx.game)?.entities.find(keyOf(TITAN_KEY, ctx.side), ctx.owner);
    if (e) ctx.cast(e.pos, _up, 1, TITAN_OFF);
  },
  update(ctx, dt) {
    const e = ctx.local ? arsenalOf(ctx.game)?.entities.find(keyOf(TITAN_KEY, ctx.side), ctx.owner) : null;
    show(ctx, e ? 0.75 : 0.95);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const key = keyOf(TITAN_KEY, ctx.side);
    if (pl.extra?.spawn) {
      const e = ars.entities.spawn(ctx, {
        key, cap: 1, life: 60, pos: pl.origin,
        data: { vel: new THREE.Vector3(), dir: new THREE.Vector3(0, 0, -1), quat: new THREE.Quaternion(), hitT: new Map(), tickT: 0, sndT: -9, slamT: -9, punch: 0, loop: loopAt(g, 'earth_rumble', pl.origin, 0.25, 0.6) },
        update: titanStep,
        end(en, reason) {
          stopLoop(en.data.loop); en.data.loop = null; en.data.hitT.clear();
          if (reason !== 'clear') { burst(en.ctx.game, 'dustPuff', en.pos, 1.2); burst(en.ctx.game, 'stoneChips', en.pos, 0.8); en.ctx.game.audio?.play?.('stone_break', en.pos, { volume: 0.6, pitch: 0.7 }); }
        },
      });
      if (ctx.hand) titanQ(ctx, e.data.quat);
      titanTarget(e, e.pos);
      burst(g, 'stoneChips', e.pos, 1, _up); burst(g, 'dustPuff', e.pos, 1);
      return;
    }
    ars.entities.find(key, ctx.owner)?.kill('released');
  },
  model: makeModel((b) => {
    b.paint('#8a7a66', 0, 0.2).rbox(0.1, 0.045, 0.1, 0.5, [0, 0.03, -0.02]);                          // stone back plate
    b.paint('#786a58', 0, 0.2).rbox(0.09, 0.04, 0.05, 0.5, [0, 0.01, 0.06]);                           // cuff
    b.paint('#9a8a74', 0, 0.2).rbox(0.026, 0.032, 0.036, 0.4, [-0.033, 0.032, -0.085])
      .rbox(0.026, 0.034, 0.036, 0.4, [0, 0.034, -0.09]).rbox(0.026, 0.032, 0.036, 0.4, [0.033, 0.032, -0.085]); // knuckle blocks
    b.paint('#ffb45a', 1.2, 0.3).box(0.004, 0.003, 0.05, [-0.012, 0.054, -0.035], [0, 0.5, 0])
      .box(0.004, 0.003, 0.05, [0.012, 0.054, 0.005], [0, -0.5, 0]);                                  // rune seam zigzag
  }),
};

// ===================================================================================================== hollow_double
// Deviations: def.override.cost = 0 (the 26 mana are committed at the plant) because the caster checks the catalogue
// cost on every press, which would block the early-detonation tap below 26 mana; the 10 s cooldown starts when the
// double is gone. The decoy is a 'dummy' actor re-teamed to the caster (noTarget off) on the authoritative machine;
// other peers see the indigo ghost silhouette (glows) only. Damage absorbed is summed by wrapping the dummy's
// damage() (a Dummy refills its hp before every hit, so hp alone shows only the last hit); ≥ 60 in total → implode. Implosion: worldFX.gravityWell(r 6, 10 m/s, 0.8 s, no built-in burst) then kit.explode r 4.5, 30 magic,
// force 9, vfx 'void' (authority aware). Sounds 'summon', 'gravity_hum' loop, 'rift_whoosh' + explosion (void_* n/a).
const HOLLOW = { range: 20, life: 8, absorb: 60, wellR: 6, wellS: 10, wellT: 0.8, R: 4.5, dmg: 30, force: 9, cost: 26, cd: 10 };
const HOLLOW_KEY = 'hollow_double';
const HOLLOW_DET = { det: 1 };
function hollowRemoveActor(g, a) {
  if (!a) return;
  const list = g.actors?.list;
  const i = list ? list.indexOf(a) : -1;
  if (i >= 0) list.splice(i, 1);
  try { a.alive = false; a.dispose?.(); } catch (err) { /* ignore */ }
}
function hollowStep(e, dt) {
  const g = e.ctx.game, d = e.data;
  const a = d.actor;
  if (a && e.ctx.authority && !d.wantDet && (!a.alive || d.absorbed >= HOLLOW.absorb)) d.wantDet = true;
  // ghost silhouette + motes
  const fl = 0.75 + 0.25 * Math.sin(e.age * 23) * Math.sin(e.age * 7.1);
  _c.copy(e.pos); _c.y += 1.65; glow(e.ctx, _c, 0.55 * fl, COL.hollow, 0.7, 0.3);
  _c.y -= 0.6; glow(e.ctx, _c, 0.9 * fl, COL.hollow, 0.45, 0.2);
  _c.y -= 0.55; glow(e.ctx, _c, 0.75 * fl, COL.gaol, 0.35, 0.1);
  if (Math.random() < dt * 10) { _c.set(e.pos.x + (Math.random() - 0.5) * 0.8, e.pos.y + Math.random() * 1.8, e.pos.z + (Math.random() - 0.5) * 0.8); g.particles?.emit?.('magic', _c, 1, MOTE_P); }
  if (d.loop) d.loop.setPosition?.(e.pos);
  return true;
}
function hollowEnd(e, reason) {
  const g = e.ctx.game, d = e.data;
  stopLoop(d.loop); d.loop = null;
  d.rune?.kill?.(); d.rune = null;
  hollowRemoveActor(g, d.actor); d.actor = null;
  if (reason === 'clear') return;
  if (e.ctx.authority) startCooldown(e.ctx, HOLLOW.cd);
  _c.copy(e.pos); _c.y += 1;
  g.worldFX?.gravityWell?.(_c, HOLLOW.wellR, HOLLOW.wellS, HOLLOW.wellT, e.owner, 0);
  g.vfx?.ring?.(_c, null, { color: HEX.hollow, radius: HOLLOW.wellR, life: HOLLOW.wellT, width: 0.2 });
  burst(g, 'swirl', _c, 1.2, _up, '#a48cff');
  g.audio?.play?.('rift_whoosh', _c, { volume: 0.9, pitch: 0.6 });
  const ars = arsenalOf(g);
  ars?.entities.spawn(e.ctx, {
    key: 'hollow_double:pop', cap: 2, life: HOLLOW.wellT, pos: _c,
    update(p, dt2) { glow(p.ctx, p.pos, 0.6 + p.age * 2, COL.nul, 0.5, 0.6); if (Math.random() < dt2 * 30) burst(p.ctx.game, 'magicSparkle', p.pos, 0.3, null, '#a48cff'); return true; },
    end(p, why) {
      if (why === 'clear') return;
      kit.explode(p.ctx, p.pos, { radius: HOLLOW.R, damage: HOLLOW.dmg, force: HOLLOW.force, vfx: 'void', type: 'magic' });
      p.ctx.game.audio?.play?.('rift_whoosh', p.pos, { volume: 1, pitch: 1.4 });
    },
  });
}
const hollowDouble = {
  id: 'hollow_double',
  costMode: 'cast',
  override: { cost: 0 },          // the 26 mana are committed at the plant (see deviations above)
  equip(ctx) { warm(ctx, ['summon', 'gravity_hum', 'rift_whoosh', 'explosion_small']); show(ctx, 0.9); ctx.state.tgt = ctx.state.tgt || new THREE.Vector3(); },
  unequip(ctx) {
    const ars = arsenalOf(ctx.game);
    if (ctx.authority !== false && ars?.entities.find(HOLLOW_KEY, ctx.owner)) startCooldown(ctx, HOLLOW.cd);   // no free re-plant via swap
    ars?.entities.clear(HOLLOW_KEY, ctx.owner); show(ctx, 1); heldPose(ctx, 0);
  },
  press(ctx) {
    const st = ctx.state, g = ctx.game;
    const e = arsenalOf(g)?.entities.find(HOLLOW_KEY, ctx.owner);
    if (e) { e.data.sent = true; ctx.haptic(0.8, 60); ctx.cast(e.pos, _up, 1, HOLLOW_DET); return; }
    st.tgt = st.tgt || new THREE.Vector3();
    if (!groundOrAhead(ctx, HOLLOW.range, 4, st.tgt)) { ctx.fizzle('target'); return; }
    if (!ctx.commit(HOLLOW.cost)) { ctx.fizzle('mana'); return; }
    clearCooldown(ctx);
    ctx.haptic(0.6, 60);
    ctx.cast(st.tgt, _up, 1, null);
  },
  update(ctx, dt) {
    const e = arsenalOf(ctx.game)?.entities.find(HOLLOW_KEY, ctx.owner);
    if (e && e.data.wantDet && !e.data.sent) { e.data.sent = true; ctx.cast(e.pos, _up, 1, HOLLOW_DET); }
    show(ctx, e ? 0.55 : cdActive(ctx) ? 0.5 : 0.9);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    if (pl.extra?.det) { ars.entities.find(HOLLOW_KEY, ctx.owner)?.kill('det'); return; }
    const pos = pl.origin.clone();
    let actor = null;
    if (ctx.authority !== false && g.actors?.spawn) {
      actor = g.actors.spawn('dummy', pos, { team: ctx.owner?.team, summoner: ctx.owner, glow: HEX.hollow, instant: true });
      if (actor) { actor.team = ctx.owner?.team ?? actor.team; actor.noTarget = false; actor.name = '虚像'; actor.summoner = ctx.owner; }
    }
    const data = { actor, absorbed: 0, wantDet: false, sent: false, rune: null, loop: null };
    if (actor && typeof actor.damage === 'function') {
      // count every hit the decoy takes (instance-level wrap; the actor is removed with the double)
      const orig = actor.damage.bind(actor);
      actor.damage = (amt, ...r) => { const got = orig(amt, ...r); if (got > 0) data.absorbed += got; return got; };
    }
    _c.copy(pos); _c.y += 0.06;
    data.rune = g.vfx?.runeCircle?.(_c, _up, 1.1, HOLLOW.life + 1, HEX.hollow) || null;
    data.loop = loopAt(g, 'gravity_hum', pos, 0.25, 1.4);
    ars.entities.spawn(ctx, {
      key: HOLLOW_KEY, cap: 1, life: HOLLOW.life, pos,
      data,
      update: hollowStep, end: hollowEnd,
    });
    burst(g, 'magicSparkle', _c.copy(pos).addScaledVector(_up, 1), 1.2, _up, '#a48cff');
    g.audio?.play?.('summon', pos, { volume: 0.8, pitch: 0.8 });
  },
  model: makeModel((b) => {
    b.paint('#2c2442', 0, 0.3).torus(0.042, 0.008, [0, 0, 0.03], [0, 0, 0], TAU, 18, 6);             // wrist band
    b.paint('#3a2f5c', 0.2, 0.6).cyl(0.035, 0.035, 0.006, [0, 0.05, -0.06], [0, 0, 0], 16);           // mirror disc
    b.paint('#b8a4ff', 0.9, 0.4).sphere(0.011, [0, 0.087, -0.06])                                      // ghost figure: head
      .cyl(0.008, 0.014, 0.03, [0, 0.068, -0.06], [0, 0, 0], 8);                                       // body
    b.paint('#a48cff', 0.7, 0.4).torus(0.036, 0.0025, [0, 0.054, -0.06], [Math.PI / 2, 0, 0], TAU, 20, 4);
  }),
};

// ===================================================================================================== float_gaol
// Deviations: lift on the caster's machine follows the hand (VR: (hand.y − start) × 8; desktop: aim pitch × 12,
// mouse up lifts); on other peers the zone rises on a fixed 2 m/s ramp to 4 m (no hand stream). Lifted AI actors
// are briefly staggered (0.25 s shock refreshed while > 1.5 m up: puppets). Pieces: up to 16 dynamic ≤ 800 kg,
// steered with impulses mass × (targetVy − vy) × 0.5 (+ gravity); actors: up-kicks toward the target height. Slam
// (release with the hand moving down > 1.5 m/s, or a hard down-swing > 2.5 m/s while lifted): pieces dv −16 m/s
// (thrower = caster), lifted actors pushed down and 25 × min(1, h / 3) impact, one worldFX.crater(centre, 3, 0.3);
// hostile humans inside take only the 15 dmg ring + 4 m/s outward push. Sounds 'gravity_hum' loop + slam
// 'explosion_small' + 'earth_rumble' (void_hum / void_thud n/a).
const GAOL = { R: 5, maxH: 8, life: 6.2, range: 25, kV: 8, kP: 12, maxPcs: 16, maxActs: 8, slam: 1.5, slamHard: 2.5, slamV: 16, slamDmg: 25, ringDmg: 15 };
const GAOL_KEY = keysOf('float_gaol');
const GAOL_SLAM = { slam: 1 }, GAOL_DROP = { slam: 0 };
let _gaolD = null, _gaolBase = null;
const _gaolPcCb = (pc) => {
  const d = _gaolD;
  if (d.pcs.length >= GAOL.maxPcs || pc.static || !pc.body || pc.heldBy || (pc.mass || 0) > 800) return;
  const dx = pc.position.x - _gaolBase.x, dz = pc.position.z - _gaolBase.z;
  if (dx * dx + dz * dz > GAOL.R * GAOL.R || d.pcs.indexOf(pc) >= 0) return;
  d.pcs.push(pc); d.pBase.push(pc.position.y); d.pPrev.push(pc.position.y);
};
function gaolHeight(e) {
  const fc = e.ctx, d = e.data, h = fc.hand;
  if (!fc.local || !h) return Math.min(4, e.age * 2);
  if (tracked(fc)) return clamp((h.pos.y - d.y0) * GAOL.kV, 0, GAOL.maxH);
  return clamp((Math.asin(clamp(h.aimDir.y, -1, 1)) - d.p0) * GAOL.kP, 0, GAOL.maxH);
}
function gaolStep(e, dt) {
  const g = e.ctx.game, d = e.data, base = e.pos, o = e.owner;
  if (!o || !o.alive) return false;
  const Ht = gaolHeight(e);
  d.H += (Ht - d.H) * Math.min(1, 6 * dt);
  // gather
  d.scanT -= dt;
  if (d.scanT <= 0) {
    d.scanT = 0.25;
    for (let i = d.pcs.length - 1; i >= 0; i--) if (d.pcs[i].alive === false || !d.pcs[i].body || d.pcs[i].heldBy) { d.pcs.splice(i, 1); d.pBase.splice(i, 1); d.pPrev.splice(i, 1); }
    _c.copy(base); _c.y += d.H * 0.5;
    _gaolD = d; _gaolBase = base;
    g.pieces?.forEachInSphere?.(_c, Math.hypot(GAOL.R, d.H * 0.5 + 1.5), _gaolPcCb);
    _gaolD = null; _gaolBase = null;
    const list = kit.combatantsCopy(g, d.combat);
    for (let i = d.acts.length - 1; i >= 0; i--) if (!d.acts[i].alive) { d.acts.splice(i, 1); d.aBase.splice(i, 1); }
    for (let i = 0; i < list.length && d.acts.length < GAOL.maxActs; i++) {
      const c = list[i];
      if (!c.alive || c === o || c.kind !== 'actor' || isBoss(c) || c.isProp || c.def?.fixed || d.acts.indexOf(c) >= 0) continue;
      const dx = c.position.x - base.x, dz = c.position.z - base.z;
      if (dx * dx + dz * dz > GAOL.R * GAOL.R || c.position.y > base.y + d.H + 2) continue;
      d.acts.push(c); d.aBase.push(c.position.y);
    }
  }
  // steer pieces
  const idt = 1 / Math.max(1e-3, dt);
  for (let i = 0; i < d.pcs.length; i++) {
    const pc = d.pcs[i];
    if (pc.alive === false || !pc.body || pc.heldBy) continue;
    const y = pc.position.y, vy = (y - d.pPrev[i]) * idt;
    d.pPrev[i] = y;
    const tvy = clamp((d.pBase[i] + d.H - y) * 3, -5, 6);
    const m = pc.mass || 1;
    pieceImpulse(pc, 0, m * ((tvy - vy) * 0.5 + 9.81 * dt), 0);
  }
  // steer AI actors (authoritative machine)
  if (e.ctx.authority) {
    for (let i = 0; i < d.acts.length; i++) {
      const c = d.acts[i]; if (!c.alive) continue;
      const tvy = (d.aBase[i] + d.H - c.position.y) * 3;
      if (tvy > 0.6) { _a.set(0, (c.mass || 80) * Math.min(8, tvy), 0); c.applyImpulse?.(_a); }
      if (c.position.y - d.aBase[i] > 1.5) kit.stun(e.ctx, c, 0.25);
    }
  }
  // visuals: rim beams at the lift height, motes
  const rimY = base.y + 0.1 + d.H;
  d.spin += dt * 0.6;
  for (let i = 0; i < 8; i++) {
    const a = d.spin + i * TAU / 8;
    _c.set(base.x + Math.cos(a) * GAOL.R, rimY, base.z + Math.sin(a) * GAOL.R);
    glow(e.ctx, _c, 0.35, COL.gaol, 0.6, 0.4);
    if (i % 2 === 0 && d.H > 0.3) { _a.set(_c.x, base.y + 0.1, _c.z); line(e.ctx, _a, _c, COL.gaol, 0.03, 0.25); }
  }
  if (Math.random() < dt * 14) {
    const a = Math.random() * TAU, r = Math.sqrt(Math.random()) * GAOL.R;
    _c.set(base.x + Math.cos(a) * r, base.y + 0.2 + Math.random() * (d.H + 0.5), base.z + Math.sin(a) * r);
    g.particles?.emit?.('magic', _c, 1, MOTE_P);
  }
  if (d.loop) d.loop.setPitch?.(0.7 + d.H * 0.08);
  return true;
}
let _gaolCtx = null, _gaolBase2 = null;
const _gaolRingCb = (c, p) => {
  if (c.kind === 'actor') return;
  hurt(_gaolCtx, c, GAOL.ringDmg, 'impact', p, _up);
  _a.set(c.position.x - _gaolBase2.x, 0, c.position.z - _gaolBase2.z);
  if (_a.lengthSq() < 1e-4) _a.set(1, 0, 0);
  _a.normalize();
  shove(_gaolCtx, c, _a, 4, 0.2);
};
function gaolSlam(e, ctx) {
  const g = e.ctx.game, d = e.data, base = e.pos;
  for (let i = 0; i < d.pcs.length; i++) {
    const pc = d.pcs[i]; if (pc.alive === false || !pc.body) continue;
    setLinvel(pc, 0, -GAOL.slamV, 0); pc.thrower = e.owner;
  }
  for (let i = 0; i < d.acts.length; i++) {
    const c = d.acts[i]; if (!c.alive) continue;
    const h = c.position.y - d.aBase[i];
    if (h < 0.6) continue;
    if (ctx.authority !== false && typeof c.vy === 'number') c.vy = -14;
    kit.aimPointOf(c, _c);
    hurt(ctx, c, GAOL.slamDmg * Math.min(1, h / 3), 'impact', _c, _up);
    burst(g, 'dustPuff', _c, 0.6);
  }
  _gaolCtx = ctx; _gaolBase2 = base;
  forEachCombatant(ctx, _c.copy(base).addScaledVector(_up, 0.8), GAOL.R, _gaolRingCb);
  _gaolCtx = null; _gaolBase2 = null;
  g.worldFX?.crater?.(base, 3, 0.3, { scorch: 0 });
  g.vfx?.ring?.(_c.copy(base).addScaledVector(_up, 0.15), _up, { color: HEX.gaol, radius: GAOL.R + 1, life: 0.5, width: 0.35 });
  burst(g, 'dustPuff', base, 2);
  g.audio?.play?.('explosion_small', base, { volume: 0.9, pitch: 0.6 });
  g.audio?.play?.('earth_rumble', base, { volume: 1, pitch: 0.7 });
}
const floatGaol = {
  id: 'float_gaol',
  costMode: 'channel',
  equip(ctx) { warm(ctx, ['gravity_hum', 'explosion_small', 'earth_rumble']); show(ctx, 0.9); ctx.state.tgt = ctx.state.tgt || new THREE.Vector3(); },
  unequip(ctx) { arsenalOf(ctx.game)?.entities.clear(keyOf(GAOL_KEY, ctx.side), ctx.owner); show(ctx, 1); heldPose(ctx, 0); },
  press(ctx) {
    const st = ctx.state; st.tgt = st.tgt || new THREE.Vector3();
    if (!groundOrAhead(ctx, GAOL.range, 7, st.tgt)) { ctx.fizzle('target'); return; }
    const h = ctx.hand;
    ctx.haptic(0.5, 50);
    ctx.sound('gravity_hum', st.tgt, { volume: 0.6, pitch: 1.3 });
    ctx.cast(st.tgt, _up, 1, { open: 1, y0: h ? h.pos.y : 0, p0: h ? Math.asin(clamp(h.aimDir.y, -1, 1)) : 0 });
  },
  hold(ctx) {
    const e = arsenalOf(ctx.game)?.entities.find(keyOf(GAOL_KEY, ctx.side), ctx.owner);
    if (!e) { if (ctx.t > 0.2) { startCooldown(ctx, ctx.def.cooldown ?? 3); ctx.finish(); } return; }
    ctx.state.charge = Math.min(1, 0.2 + e.data.H / GAOL.maxH);
    hapticPulse(ctx, 'fg', 0.12, 0.05 + e.data.H * 0.03, 12);
    if (ctx.t > 0.3 && e.data.H > 1 && ctx.hand.vel.y < -GAOL.slamHard) { ctx.state.slammed = true; ctx.cast(e.pos, _up, 1, GAOL_SLAM); ctx.haptic(1, 100); startCooldown(ctx, ctx.def.cooldown ?? 3); ctx.finish(); }
  },
  release(ctx) {
    ctx.state.charge = 0;
    const e = arsenalOf(ctx.game)?.entities.find(keyOf(GAOL_KEY, ctx.side), ctx.owner);
    if (!e) return;
    const slam = !ctx.cancelled && ctx.hand && ctx.hand.vel.y < -GAOL.slam;
    ctx.cast(e.pos, _up, 1, slam ? GAOL_SLAM : GAOL_DROP);
    if (slam) ctx.haptic(1, 100);
  },
  update(ctx, dt) {
    const e = ctx.local ? arsenalOf(ctx.game)?.entities.find(keyOf(GAOL_KEY, ctx.side), ctx.owner) : null;
    show(ctx, e ? 0.7 : 0.9);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const key = keyOf(GAOL_KEY, ctx.side), ex = pl.extra || {};
    if (ex.open) {
      const base = pl.origin.clone();
      _c.copy(base); _c.y += 0.08;
      const rune = g.vfx?.runeCircle?.(_c, _up, GAOL.R, GAOL.life + 0.5, HEX.gaol) || null;
      ars.entities.spawn(ctx, {
        key, cap: 1, life: GAOL.life, pos: base,
        data: { y0: ex.y0 || 0, p0: ex.p0 || 0, H: 0, scanT: 0, spin: 0, pcs: [], pBase: [], pPrev: [], acts: [], aBase: [], combat: [], rune, loop: loopAt(g, 'gravity_hum', base, 0.35, 0.7) },
        update: gaolStep,
        end(e) { stopLoop(e.data.loop); e.data.loop = null; e.data.rune?.kill?.(); e.data.rune = null; e.data.pcs.length = 0; e.data.acts.length = 0; },
      });
      burst(g, 'magicSparkle', _c, 1.2, _up, '#7a5cff');
      return;
    }
    const e = ars.entities.find(key, ctx.owner);
    if (!e) return;
    if (ex.slam) gaolSlam(e, ctx);
    e.kill(ex.slam ? 'slam' : 'drop');
  },
  model: makeModel((b) => {
    b.paint('#2a2244', 0, 0.3).torus(0.042, 0.008, [0, 0, 0.03], [0, 0, 0], TAU, 18, 6);             // wrist band
    b.paint('#7a5cff', 0.9, 0.4).torus(0.05, 0.003, [0, 0.06, -0.05], [Math.PI / 2, 0, 0], TAU, 22, 4)
      .torus(0.05, 0.003, [0, 0.11, -0.05], [Math.PI / 2, 0, 0], TAU, 22, 4);                          // cage rings
    for (let i = 0; i < 4; i++) { const a = i * TAU / 4 + 0.4; b.paint('#5a46b0', 0.4, 0.4).cyl(0.003, 0.003, 0.05, [Math.cos(a) * 0.05, 0.085, -0.05 + Math.sin(a) * 0.05], [0, 0, 0], 4); }
    b.paint('#8c7a62', 0, 0.2).oct(0.012, [0.01, 0.085, -0.05], [0.5, 0.3, 0.2]);                    // floating pebble
    b.paint('#c4b4ff', 1.1, 0.3).sphere(0.006, [-0.015, 0.1, -0.045]);
  }),
};

// ===================================================================================================== void_swap
// Deviations: the swap / blink happens on the caster's machine only (the local player is moved with player.teleport
// after the validation; other peers see the shard, rings and the swapped piece only if it is their own debris sim).
// Piece swap: 60–1500 kg dynamic piece; two overlap spheres (r 0.35) at its spot + 0.5 / 1.3 m must hold nothing but
// the piece; blocked = void pop + 60 % refund. Actor hit (non-boss AI): blink to a free standable spot 1.5 m behind it
// (else refund 60 %), actor takes 6 magic + 0.8 s shock. Terrain / static / players: void pop r 1.5, 10 dmg.
// Sounds 'teleport' + 'rift_whoosh' (void_blink n/a).
const SWAP = { speed: 45, range: 35, refund: 0.6, popR: 1.5, popDmg: 10, actDmg: 6, shock: 0.8, minM: 60, maxM: 1500, behind: 1.5 };
function swapRings(g, pos) {
  g.vfx?.ring?.(pos, null, { color: HEX.swap, radius: 1.4, life: 0.35, width: 0.15 });
  burst(g, 'magicSparkle', pos, 0.8, null, '#9a7bff');
}
function swapPop(fc, pos) {
  kit.explode(fc, pos, { radius: SWAP.popR, damage: SWAP.popDmg, force: 3, vfx: 'void', type: 'magic', sound: false });
  swapRings(fc.game, pos);
  fc.game.audio?.play?.('rift_whoosh', pos, { volume: 0.6, pitch: 1.6 });
}
/** True when nothing but `piece` (and the owner) occupies the standing column at feet. */
function swapClear(g, feet, piece, owner) {
  const ph = g.physics; if (!ph?.overlapSphere) return false;
  for (let k = 0; k < 2; k++) {
    _a.set(feet.x, feet.y + (k ? 1.3 : 0.5), feet.z);
    const cols = ph.overlapSphere(_a, 0.35, kit.Q.solid);
    for (let i = 0; i < cols.length; i++) {
      const ow = ph.ownerOf ? ph.ownerOf(cols[i]) : null;
      if (ow === piece || (ow && (ow === owner || ow.combatant === owner))) continue;
      return false;
    }
  }
  return true;
}
function swapHit(fc, p, hit) {
  if (hit.kind === 'expire') return undefined;
  const g = fc.game, o = fc.owner, local = o === g.player && fc.local;
  _p.copy(hit.point);
  // AI actor: blink behind it
  if (hit.kind === 'combatant' && hit.target && hit.target.kind === 'actor' && !isBoss(hit.target)) {
    const tg = hit.target;
    hurt(fc, tg, SWAP.actDmg, 'magic', _p, p.vel);
    kit.stun(fc, tg, SWAP.shock);
    swapRings(g, _p);
    if (!local && !(fc.authority && o && o !== g.player && typeof o.teleport === 'function')) return undefined;
    _d.set(tg.position.x - o.position.x, 0, tg.position.z - o.position.z);
    if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1);
    _d.normalize();
    let ok = false;
    for (let k = 0; k < 3 && !ok; k++) {
      _b.copy(tg.position).addScaledVector(_d, (tg.radius || 0.4) + SWAP.behind - 0.4 + k * 0.4);
      _b.y = groundAt(g, _b, 1.5, 4);
      if (!Number.isFinite(_b.y)) continue;
      if (local) { if (g.player.canStandAt?.(_b)) { _c.copy(o.position); g.player.teleport(_b); ok = true; } }
      else { _c.copy(o.position); o.teleport(_b); ok = true; }
    }
    if (ok) { swapRings(g, _c.addScaledVector(_up, 1)); g.audio?.play?.('teleport', _b, { volume: 0.8, pitch: 1.3 }); fc.haptic(0.8, 60); }
    else { refund(o, 16 * SWAP.refund); g.audio?.play?.('fizzle', _p, { volume: 0.5 }); }
    return undefined;
  }
  // dynamic piece: swap places
  const pc = hit.piece;
  if (pc && !pc.static && pc.alive !== false && pc.body && (pc.mass || 0) >= SWAP.minM && (pc.mass || 0) <= SWAP.maxM && !pc.heldBy) {
    if (!local) { swapRings(g, pc.position); return undefined; }
    _b.copy(pc.position); _b.y -= Math.min(0.6, (pc.radius || 0.5) * 0.6);
    const t = g.terrain;
    if (t && t.inside(_b.x, _b.z)) _b.y = Math.max(_b.y, t.heightAt(_b.x, _b.z));
    if (!t || t.inside(_b.x, _b.z)) {
      if (swapClear(g, _b, pc, o)) {
        _c.copy(o.position);
        g.player.teleport(_b);
        _lv.x = _c.x; _lv.y = _c.y + 0.6 + Math.min(1, pc.radius || 0.5) * 0.5; _lv.z = _c.z;
        try { pc.body.setTranslation(_lv, true); pc.position.set(_lv.x, _lv.y, _lv.z); } catch (err) { /* removed */ }
        pc.thrower = o;
        swapRings(g, _b.addScaledVector(_up, 1)); swapRings(g, _c.addScaledVector(_up, 1));
        g.audio?.play?.('teleport', _b, { volume: 0.8, pitch: 1.2 });
        g.audio?.play?.('rift_whoosh', _c, { volume: 0.6, pitch: 1.8 });
        fc.haptic(0.9, 70);
        return undefined;
      }
    }
    refund(o, 16 * SWAP.refund);
    swapPop(fc, _p);
    return undefined;
  }
  swapPop(fc, _p);
  return undefined;
}
const voidSwap = {
  id: 'void_swap',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['teleport', 'rift_whoosh', 'magic_generic']); show(ctx, 0.95); },
  unequip(ctx) { show(ctx, 1); heldPose(ctx, 0); },
  press(ctx) {
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    gripPoint(ctx, 0, 0, -0.16, _p);
    ctx.aim(_d, 5);
    kick(ctx, 0.03, 0.35, 0.6, 40);
    ctx.sound('magic_generic', _p, { volume: 0.6, pitch: 1.8 });
    ctx.cast(_p, _d, SWAP.speed, null);
  },
  update(ctx, dt) { show(ctx, cdActive(ctx) ? 0.6 : 0.95); heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, P = g.projectiles; if (!P?.spawn) return;
    const fc = fxCtxLite(ctx);
    _v.copy(pl.dir).normalize().multiplyScalar(SWAP.speed);
    const p = P.spawn('custom', pl.origin, _v, ctx.owner, {
      style: 'shard', radius: 0.07, size: 0.16, color: '#9a7bff', haloColor: '#3a2470', emissive: 0.8, gravity: 0, life: 1.2,
      maxDist: SWAP.range, damage: 0, dmgType: 'magic', mode: 0,
      trail: { color: '#3a2470', width: 0.05, core: 0.2 }, particles: { type: 'magic', rate: 30, size: [0.03, 0.06], color: '#9a7bff' },
      onHit: (pp, hit) => swapHit(fc, pp, hit),
    });
    if (p) p.authority = ctx.authority !== false;
    swapRings(g, pl.origin);
  },
  model: makeModel((b) => {
    b.paint('#2a2244', 0, 0.3).grip({ length: 0.1, r: 0.015, z: 0.02, wrap: '#4a3a7a', bands: 3 });
    b.paint('#9a7bff', 0.9, 0.7).oct(0.03, [0, 0, -0.1], [0, 0, 0], [0.6, 0.6, 1.8]);                 // void shard
    b.paint('#1a1030', 0.1, 0.8).oct(0.018, [0, 0, -0.1], [0, 0.785, 0], [0.7, 0.7, 2.2]);            // dark core
    b.paint('#c4b4ff', 1, 0.3).torus(0.035, 0.0025, [0, 0, -0.07], [0, 0, 0], TAU, 20, 4)
      .torus(0.03, 0.0025, [0, 0, -0.13], [0, 0, 0], TAU, 20, 4);                                     // twin rings (two ends)
  }),
};
/** kit ctx snapshot for projectile callbacks (no per-hand state; allocated per cast). */
function fxCtxLite(ctx) {
  return { _fx: true, game: ctx.game, spells: ctx.spells, owner: ctx.owner, def: ctx.def, side: ctx.side, caster: ctx.caster,
    hand: ctx.hand, otherHand: ctx.otherHand, authority: ctx.authority !== false, local: !!ctx.local, inExecute: true, state: {}, kit,
    haptic(i, ms) { this.hand?.haptic?.(i, ms); } };
}

// ===================================================================================================== null_devourer
// Deviations: terrain is bored at 4 Hz (crater r 1.3, depth 0.6 every 0.25 s — the orb moves 1.5 m between edits)
// instead of every 0.1 s; pieces are processed every 0.1 s (max 5: < 300 kg erased, heavier shattered with 400).
// Hostile projectiles inside are erased (life ended). Combatants inside take 3.2 magic per 0.1 s (32 dps). The orb is
// a matte black sphere mesh (one per cast, removed at the end) with an indigo additive rim glow. It starts 1.6 m ahead
// of the hand. End: worldFX.gravityWell(r 3, 4 m/s, 0.4 s, no burst). VR: hold ≥ 0.5 s, release (a gentle push is
// optional); desktop: hold then release; AI: press. Sounds 'gravity_hum' loop, 'rift_whoosh', soft 'magic_generic'.
const NUL = { R: 1.1, eat: 1.2, speed: 6, life: 5, tick: 0.1, maxEat: 5, eatMass: 300, energy: 400, dps: 32, form: 0.5, ahead: 1.6 };
let _nulGeo = null, _nulMat = null;
function nulMesh(g) {
  if (!g.scene) return null;
  if (!_nulGeo) { _nulGeo = new THREE.SphereGeometry(1, 20, 14); _nulMat = new THREE.MeshBasicMaterial({ color: 0x040208 }); }
  const m = new THREE.Mesh(_nulGeo, _nulMat);
  m.name = 'null_devourer'; m.frustumCulled = true; m.scale.setScalar(0.2);
  g.scene.add(m);
  return m;
}
let _nulBuf = null, _nulCtx = null;
const _nulPcCb = (pc) => { if (_nulBuf.length < 12) _nulBuf.push(pc); };
const _nulHitCb = (c, p) => { hurt(_nulCtx, c, NUL.dps * NUL.tick, 'magic', p, null); };
function nulStep(e, dt) {
  const g = e.ctx.game, d = e.data;
  e.pos.addScaledVector(d.dir, NUL.speed * dt);
  const t = g.terrain;
  if (t && !t.inside(e.pos.x, e.pos.z)) return false;
  const grow = Math.min(1, e.age / 0.3);
  if (d.mesh) { d.mesh.position.copy(e.pos); d.mesh.scale.setScalar(NUL.R * (0.2 + 0.8 * grow)); }
  glow(e.ctx, e.pos, NUL.R * 2.7 * grow, COL.nul, 0.55, 0);
  if (Math.random() < dt * 25) {
    _a.set(Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5).normalize();
    _c.copy(e.pos).addScaledVector(_a, NUL.R * 2.2);
    NUL_P.dir.copy(_a).negate();
    g.particles?.emit?.('magic', _c, 1, NUL_P);
  }
  if (d.loop) d.loop.setPosition?.(e.pos);
  // hostile projectiles inside are erased (every frame: they are fast)
  const list = g.projectiles?.list;
  if (list) for (let i = 0; i < list.length; i++) { const p = list[i]; if (hostileProj(g, e.owner, p) && p.pos.distanceTo(e.pos) < NUL.eat + (p.radius || 0)) p.life = Math.min(p.life, p.age); }
  d.tickT -= dt;
  if (d.tickT <= 0) {
    d.tickT += NUL.tick;
    // matter
    const P = g.pieces;
    if (P?.forEachInSphere) {
      _nulBuf = d.buf; _nulBuf.length = 0;
      P.forEachInSphere(e.pos, NUL.eat, _nulPcCb);
      _nulBuf = null;
      let n = 0;
      for (let i = 0; i < d.buf.length && n < NUL.maxEat; i++) {
        const pc = d.buf[i];
        if (pc.alive === false || pc.heldBy) continue;
        n++;
        if ((pc.mass || 0) < NUL.eatMass) {
          _c.copy(pc.position);
          P.remove(pc);
          if (d.pops++ % 3 === 0) { burst(g, 'magicSparkle', _c, 0.4, null, '#5b3fd6'); g.audio?.play?.('magic_generic', _c, { volume: 0.25, pitch: 0.5 }); }
        } else P.shatter?.(pc, e.pos, NUL.energy);
      }
      d.buf.length = 0;
    }
    // combatants
    _nulCtx = e.ctx; forEachCombatant(e.ctx, e.pos, NUL.R, _nulHitCb); _nulCtx = null;
  }
  // ground (4 Hz)
  if (t && e.age - d.digT >= 0.25) {
    const gy = t.heightAt(e.pos.x, e.pos.z);
    if (e.pos.y - gy < NUL.R && terrainEdit(e.ctx, 4)) { d.digT = e.age; t.crater(e.pos.x, e.pos.z, 1.3, 0.6, { rim: 0 }); g.grass?.refresh?.(e.pos, 2); }
  }
  return true;
}
const NUL_P = { dir: new THREE.Vector3(), spread: 0.1, speed: [1.5, 2.5], size: [0.04, 0.08], life: [0.5, 0.7], color: 0x7a5cff, drag: 0, gravity: 0 };
function nulEnd(e, reason) {
  const g = e.ctx.game, d = e.data;
  stopLoop(d.loop); d.loop = null;
  if (d.mesh) { d.mesh.removeFromParent(); d.mesh = null; }
  if (reason === 'clear') return;
  g.worldFX?.gravityWell?.(e.pos, 3, 4, 0.4, e.owner, 0);
  g.vfx?.ring?.(e.pos, null, { color: HEX.nul, radius: 2.5, life: 0.4, width: 0.15 });
  burst(g, 'swirl', e.pos, 0.8, _up, '#5b3fd6');
  g.audio?.play?.('rift_whoosh', e.pos, { volume: 0.7, pitch: 0.5 });
}
function nulLaunch(ctx) {
  const st = ctx.state;
  st.on = false; st.charge = 0;
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  const desk = desktop(ctx);
  if (desk) _d.copy(ctx.game.rig.headForward); else ctx.aim(_d, 3);
  const o = desk ? ctx.game.rig.head : ctx.hand.pos;
  _p.copy(o).addScaledVector(_d, NUL.ahead + NUL.R);
  kick(ctx, 0.03, 0.2, 0.7, 70);
  ctx.cast(_p, _d, 1, null);
}
const nullDevourer = {
  id: 'null_devourer',
  costMode: 'cast',
  equip(ctx) { warm(ctx, ['gravity_hum', 'rift_whoosh', 'magic_generic']); show(ctx, 0.9); },
  unequip(ctx) { ctx.state.on = false; show(ctx, 1); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state; st.on = true; st.charge = 0;
    ctx.sound('gravity_hum', ctx.hand.pos, { volume: 0.3, pitch: 1.6 });
    if (!ctx.local) nulLaunch(ctx);
  },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.on) return;
    const k = Math.min(1, ctx.t / NUL.form);
    st.charge = k;
    if (ctx.local && ctx.spells?.fx) {
      gripPoint(ctx, 0, 0.07, -0.08, _p);
      glow(ctx, _p, 0.05 + 0.12 * k, COL.nul, 0.7, 0);
      if (Math.random() < dt * 20) { _a.set(Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5).normalize(); _c.copy(_p).addScaledVector(_a, 0.2); NUL_P.dir.copy(_a).negate(); ctx.game.particles?.emit?.('magic', _c, 1, NUL_P_SMALL); }
    }
    if (k >= 1) hapticPulse(ctx, 'nd', 0.15, 0.15, 12);
  },
  release(ctx) {
    const st = ctx.state; if (!st.on) return;
    st.on = false; st.charge = 0;
    if (ctx.cancelled) return;
    if (ctx.t < NUL.form) { ctx.fizzle('charge'); return; }
    nulLaunch(ctx);
  },
  update(ctx, dt) {
    const st = ctx.state;
    show(ctx, st.on ? 0.9 + 0.2 * Math.min(1, ctx.t / NUL.form) : cdActive(ctx) ? 0.55 : 0.9);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const dir = pl.dir.clone().normalize();
    ars.entities.spawn(ctx, {
      key: 'null_devourer', cap: 2, life: NUL.life, pos: pl.origin,
      data: { dir, tickT: 0.05, digT: -1, pops: 0, buf: [], mesh: nulMesh(g), loop: loopAt(g, 'gravity_hum', pl.origin, 0.35, 0.45) },
      update: nulStep, end: nulEnd,
    });
    g.audio?.play?.('rift_whoosh', pl.origin, { volume: 0.7, pitch: 0.7 });
  },
  model: makeModel((b) => {
    b.paint('#1e1830', 0, 0.3).torus(0.042, 0.008, [0, 0, 0.03], [0, 0, 0], TAU, 18, 6);             // wrist band
    b.paint('#2c2448', 0, 0.4).cyl(0.04, 0.03, 0.012, [0, 0.03, -0.07], [0, 0, 0], 16);                // palm cup
    b.paint('#050308', 0, 0.1).sphere(0.034, [0, 0.07, -0.07]);                                        // black orb
    b.paint('#6a4cff', 1.0, 0.4).torus(0.037, 0.003, [0, 0.07, -0.07], [Math.PI / 2, 0, 0], TAU, 24, 4)
      .torus(0.037, 0.002, [0, 0.07, -0.07], [0.3, 1.2, 0], TAU, 24, 4);                               // indigo rim
  }),
};
const NUL_P_SMALL = { dir: new THREE.Vector3(), spread: 0.1, speed: [0.3, 0.5], size: [0.01, 0.02], life: [0.3, 0.45], color: 0x7a5cff, drag: 0, gravity: 0 };

export default [faultRunner, sinkingSand, crystalFangs, orbitStones, titanPalm, hollowDouble, floatGaol, voidSwap, nullDevourer];
