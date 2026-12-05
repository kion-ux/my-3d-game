// Terrain tools (category 'terrain'):
//   soil_scoop      土掬い      aim at the ground, scoop upward: a small crater, three earth clods fly where you swing
//   grass_comb      草梳き      sweep the ground: palm down grows grass, palm up mows it (firebreaks / fuses)
//   plateau_rake    均し熊手    drag over the ground: land levels to the start height (+ hand height offset)
//   sapling_raiser  若木起こし  pull a tree out of the ground; the pull height sets its size
//   bowl_carver     擂り鉢彫り  hold to grow a ring (2 -> 9 m), release carves a bowl (no damage)
//   brook_liner     川筋引き    draw a line on the ground: a trench follows the aim, water flows in below water level
//
// Shared conventions:
// - Every terrain edit is replicated through ctx.cast -> execute (each peer edits its own heightfield) and throttled
//   with terrainEdit (<= 4 Hz per hand, spec brush rates of 15-20 Hz are compensated with stronger steps).
// - Spec "stick / wheel" controls live on the grip (usesGrip; desktop grip key) because the stick and the wheel
//   belong to turning / the spell wheel (guide §5 Input).
// - After an edit that raises ground, the local player is lifted out of the terrain if needed (teleportSafe).
import * as THREE from 'three';
import {
  makeModel, kit, desktop, tracked, aimSurface, arsenalOf, burst, glow, line, heldPose, hapticPulse,
  terrainEdit, gripDir, clamp, clamp01, pieceAlive, isLocalPlayer,
} from '../lib/index.js';

const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3(), _d = new THREE.Vector3();
const _p = new THREE.Vector3(), _v = new THREE.Vector3(), _n = new THREE.Vector3();
const UP = new THREE.Vector3(0, 1, 0);
const TAU = Math.PI * 2;
const hash01 = (seed, n) => { const x = Math.sin(seed * 12.9898 + n * 78.233) * 43758.5453; return x - Math.floor(x); };

// ------------------------------------------------------------------------------------ shared helpers
/** Horizontal ring on the ribbon batch, following the terrain if `hug`. */
function ring(ctx, c, r, color, { segs = 24, width = 0.03, alpha = 0.8, hug = false, lift = 0.08 } = RING_DEF) {
  const rib = ctx.spells?.fx?.ribbons; if (!rib) return;
  const t = ctx.game.terrain;
  rib.start();
  for (let i = 0; i <= segs; i++) {
    const a = i / segs * TAU, x = c.x + Math.cos(a) * r, z = c.z + Math.sin(a) * r;
    const y = hug && t ? t.heightAt(x, z) + lift : c.y;
    rib.point(x, y, z, width, color.r, color.g, color.b, alpha, 0.4);
  }
  rib.end();
}
const RING_DEF = {};
const RING_HUG = { segs: 28, width: 0.04, alpha: 0.85, hug: true, lift: 0.1 };
const RING_FLAT = { segs: 28, width: 0.025, alpha: 0.7, hug: false };
const RING_SMALL = { segs: 16, width: 0.03, alpha: 0.75, hug: true, lift: 0.08 };

/** Ground point the hand aims at (terrain or static tops), or null. Reused result. */
function aimGround(ctx, range, terrainOnly = false) {
  const s = aimSurface(ctx, range, terrainOnly ? kit.Q.terrain : kit.Q.ground);
  if (!s) return null;
  const t = ctx.game.terrain;
  if (t && !t.inside(s.point.x, s.point.z)) return null;
  return s;
}
/** Local player buried by a raised edit -> lift onto the surface. */
function liftPlayer(g, x, z, r) {
  const pl = g.player, t = g.terrain;
  if (!pl || !pl.alive || !t || !pl.position) return;
  const dx = pl.position.x - x, dz = pl.position.z - z;
  if (dx * dx + dz * dz > (r + 1) * (r + 1)) return;
  const h = t.heightAt(pl.position.x, pl.position.z);
  if (pl.position.y < h - 0.05) { _p.copy(pl.position); _p.y = h + 0.15; pl.teleportSafe?.(_p); }
}
/** Knock static pieces in a sphere loose (budgeted). */
function loosen(g, center, r, maxMass = Infinity) {
  const P = g.pieces; if (!P?.forEachInSphere) return 0;
  let n = 0;
  P.forEachInSphere(center, r, (pc) => { if (pc.static && pc.mass < maxMass && n < 24) { P.makeDynamic(pc); n++; } });
  return n;
}
/** Grip press (fresh) on the local hand: cycles an index, toasts the label. */
function gripCycle(ctx, key, n, label) {
  const grip = ctx.hand?.buttons?.grip;
  if (!ctx.local || !grip || !grip.fresh) return false;
  ctx.state[key] = ((ctx.state[key] ?? 0) + 1) % n;
  if (label) ctx.game.ui?.toast?.(label(ctx.state[key]), 1.2);
  ctx.sound('ui_click', null, { volume: 0.5 });
  ctx.haptic(0.25, 15);
  return true;
}
const P_OPTS = (o) => ({ dir: new THREE.Vector3(0, 1, 0), spread: 0.5, speed: [0.5, 2], size: [0.1, 0.2], life: [0.3, 0.6], ...o });

// ===================================================================================== soil_scoop
// VR: aim at the ground (<= 6 m from the hand ray, 9 m on desktop), press, scoop the hand upward (> 1.3 m/s) — or
// just tap (release without the swing). Desktop: click (a mouse flick upward while held scoops early).
// Crater r 1.3 x 0.55 (rim 0.1). Three earth clods (fixed 8-point hulls 0.35-0.45 m, thrower = owner, so they deal
// physics impact damage) fly along hand.vel x 2.2 + 3 m/s up (clamped 4-14 m/s); desktop throws them along the aim.
// Clods crumble after 6 s (entity-owned, max 4 scoops = 12 clods per caster). A static piece < 300 kg under the
// aim is pried loose instead (makeDynamic + up/forward kick). Craters reaching below the water level splash.
const SCOOP = { range: 6, rangeDesk: 9, swing: 1.3, r: 1.3, depth: 0.55, life: 6, light: 300 };
const CLOD_HULLS = [0, 1, 2].map((k) => {
  const pts = new Float32Array(24);
  for (let i = 0; i < 8; i++) {
    const s = 0.16 + 0.06 * hash01(k + 3, i);
    pts[i * 3] = (i & 1 ? 1 : -1) * s * (0.8 + 0.4 * hash01(k, i + 9));
    pts[i * 3 + 1] = (i & 2 ? 1 : -1) * s * (0.7 + 0.3 * hash01(k, i + 19));
    pts[i * 3 + 2] = (i & 4 ? 1 : -1) * s * (0.8 + 0.4 * hash01(k, i + 29));
  }
  return pts;
});
const SCOOP_COL = new THREE.Color('#c99a5c');
const CLOD_DUST = P_OPTS({ spread: 0.8, speed: [1, 3.5], size: [0.06, 0.14], life: [0.5, 0.9], color: 0x6b4a2a });

function scoopNow(ctx) {
  const st = ctx.state; st.armed = false; st.charge = 0;
  if (ctx.cancelled) return;
  const g = ctx.game;
  const s = aimGround(ctx, desktop(ctx) ? SCOOP.rangeDesk : SCOOP.range);
  if (!s) { ctx.fizzle('target'); return; }
  // throw velocity
  if (tracked(ctx) && ctx.hand) _v.copy(ctx.hand.vel).multiplyScalar(2.2);
  else _v.copy(ctx.hand.aimDir).multiplyScalar(7);
  _v.y += 3;
  let sp = _v.length();
  if (sp < 1e-3) { _v.copy(UP); sp = 1; }
  _v.divideScalar(sp); sp = clamp(sp, 4, 14);
  if (s.piece && s.piece.static && s.piece.mass < SCOOP.light) {
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    const pc = s.piece;
    _d.copy(_v).multiplyScalar(Math.min(6, sp) * pc.mass);
    g.pieces?.makeDynamic?.(pc, _d, s.point, { immediate: true });
    pc.thrower = ctx.owner;
    burst(g, 'dirtSpray', s.point, 0.8, UP);
    ctx.sound('stone_hit', s.point, { volume: 0.8, pitch: 0.7 });
    ctx.haptic(0.7, 50);
    return;
  }
  if (!s.terrain) { ctx.fizzle('target'); return; }
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  _p.copy(s.point);
  ctx.cast(_p, _v, sp, { k: (Math.floor(_p.x * 7 + _p.z * 13) & 255) });
  ctx.haptic(0.8, 60);
}
const soilScoop = {
  id: 'soil_scoop',
  costMode: 'cast',
  desktopPitch: -0.7,
  equip(ctx) { ctx.state.armed = false; ctx.game.audio?.prewarm?.(['earth_rumble', 'stone_hit', 'splash']); },
  unequip(ctx) { ctx.state.armed = false; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state; st.armed = true; st.charge = 0.2;
    if (!ctx.local && !tracked(ctx)) scoopNow(ctx);
  },
  hold(ctx) {
    const st = ctx.state; if (!st.armed) return;
    const s = aimGround(ctx, desktop(ctx) ? SCOOP.rangeDesk : SCOOP.range);
    if (s) { _a.copy(s.point); ring(ctx, _a, SCOOP.r, SCOOP_COL, RING_SMALL); }
    st.charge = Math.min(1, 0.2 + ctx.t * 2);
    if (ctx.hand && ctx.hand.vel.y > SCOOP.swing && ctx.t > 0.04) scoopNow(ctx);
  },
  release(ctx) { if (ctx.state.armed) scoopNow(ctx); },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, t = g.terrain, P = g.pieces, o = pl.origin;
    if (t && t.inside(o.x, o.z)) {
      t.crater(o.x, o.z, SCOOP.r, SCOOP.depth, { rim: 0.1, scorch: 0 });
      g.grass?.refresh?.(o, SCOOP.r * 1.5);
      if (t.heightAt(o.x, o.z) < t.waterLevel) g.water?.splash?.(o, 0.8);
    }
    const ars = arsenalOf(g);
    const clods = [];
    if (P?.spawnConvex) {
      const k = pl.extra?.k | 0;
      for (let i = 0; i < 3; i++) {
        const a = (i / 3) * TAU + k;
        _p.set(o.x + Math.cos(a) * 0.45, o.y + 0.55 + i * 0.12, o.z + Math.sin(a) * 0.45);
        if (t) _p.y = Math.max(_p.y, t.heightAt(_p.x, _p.z) + 0.4);
        const spread = 0.12;
        _v.copy(pl.dir).multiplyScalar(pl.power);
        _v.x += Math.cos(a) * spread * pl.power; _v.z += Math.sin(a) * spread * pl.power; _v.y += (i - 1) * 0.6;
        const pc = P.spawnConvex({ points: CLOD_HULLS[i], pos: _p.clone(), material: 'earth', static: false, linvel: _v.clone(), color: i === 1 ? '#5a3e24' : '#6e4c2c' });
        if (pc) { pc.thrower = ctx.owner; clods.push(pc); }
      }
    }
    if (ars && clods.length) {
      ars.entities.spawn(ctx, {
        key: 'soil_scoop', cap: 4, life: SCOOP.life, pos: o, data: { clods },
        update(e) {
          const p0 = e.data.clods[0];
          if (p0 && pieceAlive(p0) && Math.random() < 0.15) g.particles?.emit?.('clod', p0.position, 1, CLOD_DUST);
          return true;
        },
        end(e) {
          for (const pc of e.data.clods) {
            if (pieceAlive(pc)) { burst(g, 'dustPuff', pc.position, 0.4); g.pieces?.remove?.(pc); }
          }
          e.data.clods.length = 0;
        },
      });
    }
    _a.copy(o); _a.y += 0.3;
    burst(g, 'dirtSpray', _a, 1.1, pl.dir);
    g.particles?.emit?.('clod', _a, 6, CLOD_DUST);
    g.audio?.play?.('earth_rumble', o, { volume: 0.55, pitch: 1.6 });
    g.audio?.play?.('stone_hit', o, { volume: 0.6, pitch: 0.55 });
  },
  model: makeModel((b) => {
    b.paint('#5a3d22', 0, 0.2).grip({ length: 0.14, r: 0.017, z: 0.02 });
    b.paint('#7a5634', 0, 0.25).rod([0, 0, -0.05], [0, 0, -0.55], 0.014, 0.013, 8);              // shaft
    b.paint('#3a2a1a', 0, 0.2).torus(0.05, 0.01, [0, 0, 0.1], [0, 0, 0], Math.PI * 2, 16, 6);    // D-handle ring
    b.paint('#8a8f96', 0, 0.85).box(0.15, 0.012, 0.22, [0, -0.01, -0.66]);                       // blade
    b.box(0.15, 0.05, 0.012, [0, 0.012, -0.555]);                                                  // blade shoulder
    b.paint('#ffc070', 0.9, 0.5).box(0.02, 0.014, 0.15, [0, -0.002, -0.66]);                      // rune line
    b.box(0.1, 0.014, 0.012, [0, -0.002, -0.62]);
  }),
};

// ===================================================================================== grass_comb
// Channel (2 mana/s). Brush r 2.5 at the aim point (<= 14 m), edits at 4 Hz (spec 15 Hz; the brush is applied
// at full strength per tick instead). Mode: VR = the hand's up vector (back of the hand up / palm down -> grow,
// palm up -> mow); desktop = grip key toggles grow / mow (spec: wheel, which opens the spell wheel). AI: grow.
// Grow: grass 1 'max', scorch 0 'min'; mow: grass 0.12 'min' + leafBurst clippings.
const COMB = { range: 14, r: 2.5 };
const COMB_GROW = new THREE.Color('#8fe060'), COMB_MOW = new THREE.Color('#e0d070');
const COMB_MOTE = P_OPTS({ spread: 0.5, speed: [0.6, 2.2], size: [0.05, 0.1], life: [0.6, 1.0], color: 0x9fe870 });
const COMB_FLOWER = P_OPTS({ spread: 0.6, speed: [0.4, 1.4], size: [0.05, 0.09], life: [0.7, 1.2], color: 0xffd0f0 });
const COMB_CLIP = P_OPTS({ dir: new THREE.Vector3(1, 0.4, 0), spread: 0.7, speed: [2, 4], size: [0.04, 0.08], life: [0.4, 0.7], color: 0xb8d060 });
function combMow(ctx) {
  if (desktop(ctx)) return !!ctx.state.mow;
  if (!ctx.local && !ctx.game.rig) return false;
  return gripDir(ctx, 0, 1, 0, _n).y < 0;
}
const grassComb = {
  id: 'grass_comb',
  costMode: 'channel',
  usesGrip: true,
  desktopPitch: -0.8,
  equip(ctx) { const st = ctx.state; st.mow = st.mow ?? 0; st.on = false; st.pt = new THREE.Vector3(); st.ok = false; },
  unequip(ctx) { ctx.state.on = false; ctx.state.charge = 0; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  press(ctx) { ctx.state.on = true; ctx.haptic(0.2, 15); },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.on) return;
    const s = aimGround(ctx, COMB.range);
    st.ok = !!s;
    st.charge = Math.min(1, ctx.t * 2);
    if (!s) return;
    st.pt.copy(s.point);
    const mow = combMow(ctx);
    ring(ctx, st.pt, COMB.r, mow ? COMB_MOW : COMB_GROW, RING_SMALL);
    if (ctx.local && Math.random() < dt * 10) {
      _a.copy(st.pt); _a.y += 0.2;
      ctx.game.particles?.emit?.(mow ? 'leaf' : 'magic', _a, 1, mow ? COMB_CLIP : COMB_MOTE);
    }
    hapticPulse(ctx, 'comb', mow ? 0.12 : 0.2, 0.08, 10);
    if (s.terrain && terrainEdit(ctx, 4)) {
      ctx.cast(st.pt, UP, 1, mow ? MOW_X : GROW_X);
      if (mow) ctx.sound('slash', st.pt, { volume: 0.25, pitch: 1.8 });
    }
  },
  release(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  update(ctx, dt) {
    gripCycle(ctx, 'mow', 2, (i) => (i ? '草梳き: 刈る' : '草梳き: 茂らす'));
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, t = g.terrain, o = pl.origin;
    if (!t || !t.inside(o.x, o.z)) return;
    _a.copy(o); _a.y += 0.25;
    if (pl.extra?.m) {
      t.paint(o.x, o.z, COMB.r, 'grass', 0.12, 'min');
      g.grass?.refresh?.(o, COMB.r + 0.5);
      burst(g, 'leafBurst', _a, 0.6, null, COMB_MOW);
      g.particles?.emit?.('leaf', _a, 4, COMB_CLIP);
    } else {
      t.paint(o.x, o.z, COMB.r, 'grass', 1, 'max');
      t.paint(o.x, o.z, COMB.r, 'scorch', 0, 'min');
      g.grass?.refresh?.(o, COMB.r + 0.5);
      g.particles?.emit?.('magic', _a, 3, COMB_MOTE);
      g.particles?.emit?.('leaf', _a, 2, COMB_FLOWER);
    }
  },
  model: makeModel((b) => {
    b.paint('#6b4a2a', 0, 0.2).grip({ length: 0.12, r: 0.016, z: 0.03 });
    b.paint('#8a6238', 0, 0.3).rod([0, 0, -0.03], [0, 0, -0.16], 0.012, 0.01, 8);
    b.paint('#a57a48', 0, 0.35).box(0.26, 0.03, 0.035, [0, 0, -0.18]);                          // comb spine
    b.paint('#c89a60', 0, 0.3);
    for (let i = 0; i < 11; i++) b.box(0.008, 0.008, 0.09, [-0.12 + i * 0.024, -0.005, -0.24]);   // teeth
    b.paint('#a8ff70', 0.8, 0.3).box(0.2, 0.006, 0.006, [0, 0.018, -0.18]);                       // glowing inlay
  }),
};
const MOW_X = { m: 1 }, GROW_X = { m: 0 };

// ===================================================================================== plateau_rake
// Channel (4 mana/s), reach 16 m (terrain only). Press stores h0 = ground height at the aim. VR target =
// h0 + clamp((hand.y - pressY) x 6, -5, 8). Desktop: the grip key steps the offset (0, +1, +2, +4, +6, -1, -2 m;
// spec: wheel). Edits at 4 Hz (spec 20 Hz x 0.2): h += (target - h) x 0.5 x falloff (r 3, smooth edge), each step
// limited to 1.2 m so raises feel like rising sand rather than popping. Static pieces where the ground moved
// > 0.4 m are knocked loose. A buried local player is lifted onto the new surface.
const RAKE = { range: 16, r: 3, gain: 0.5, step: 1.2, lift: 6, lo: -5, hi: 8 };
const RAKE_STEPS = [0, 1, 2, 4, 6, -1, -2];
const RAKE_COL = new THREE.Color('#f0e2b8'), RAKE_HI = new THREE.Color('#ffd27a'), RAKE_LO = new THREE.Color('#8fc8ff');
const RAKE_X = { t: 0 };
function rakeTarget(ctx, st) {
  let off;
  if (desktop(ctx)) off = RAKE_STEPS[st.step | 0] || 0;
  else off = ctx.hand ? (ctx.hand.pos.y - st.y0) * RAKE.lift : 0;
  return st.h0 + clamp(off, RAKE.lo, RAKE.hi);
}
const plateauRake = {
  id: 'plateau_rake',
  costMode: 'channel',
  usesGrip: true,
  desktopPitch: -0.8,
  equip(ctx) { const st = ctx.state; st.on = false; st.step = st.step ?? 0; st.pt = new THREE.Vector3(); ctx.game.audio?.prewarm?.(['earth_rumble']); },
  unequip(ctx) { ctx.state.on = false; ctx.state.charge = 0; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state, g = ctx.game;
    const s = aimGround(ctx, RAKE.range, true);
    if (!s || !g.terrain) { st.on = false; ctx.fizzle('target'); return; }
    st.on = true; st.h0 = g.terrain.heightAt(s.point.x, s.point.z); st.y0 = ctx.hand ? ctx.hand.pos.y : 0;
    st.pt.copy(s.point);
    ctx.haptic(0.3, 20);
  },
  hold(ctx) {
    const st = ctx.state; if (!st.on) return;
    const s = aimGround(ctx, RAKE.range, true);
    const target = rakeTarget(ctx, st);
    st.charge = clamp01(0.3 + Math.abs(target - st.h0) / 8);
    if (!s) return;
    st.pt.copy(s.point);
    // level disc at the target height + ground contact ring
    _a.set(st.pt.x, target + 0.03, st.pt.z);
    const col = target > st.h0 + 0.2 ? RAKE_HI : target < st.h0 - 0.2 ? RAKE_LO : RAKE_COL;
    ring(ctx, _a, RAKE.r, col, RING_FLAT);
    ring(ctx, _a, RAKE.r * 0.5, col, RING_FLAT);
    ring(ctx, st.pt, RAKE.r, RAKE_COL, RING_SMALL);
    _b.copy(st.pt); _b.y += 0.05; line(ctx, _b, _a, col, 0.015, 0.6);
    hapticPulse(ctx, 'rake', 0.15, 0.08, 10);
    if (terrainEdit(ctx, 4)) {
      RAKE_X.t = Math.round(target * 100) / 100;
      ctx.cast(st.pt, UP, 1, RAKE_X);
    }
  },
  release(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  update(ctx, dt) {
    if (desktop(ctx)) gripCycle(ctx, 'step', RAKE_STEPS.length, (i) => `均し高さ: ${RAKE_STEPS[i] >= 0 ? '+' : ''}${RAKE_STEPS[i]} m`);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, t = g.terrain, o = pl.origin;
    if (!t || !t.inside(o.x, o.z)) return;
    const target = +pl.extra?.t;
    if (!Number.isFinite(target)) return;
    const r = RAKE.r, h = t.h;
    let x0 = 1e9, z0 = 1e9, x1 = -1, z1 = -1, maxD = 0, sumD = 0;
    t.forEachInRadius(o.x, o.z, r, (i, ix, iz, d) => {
      const k = d < r * 0.5 ? 1 : 1 - (d - r * 0.5) / (r * 0.5);
      let dh = (target - h[i]) * RAKE.gain * k;
      if (dh > RAKE.step) dh = RAKE.step; else if (dh < -RAKE.step) dh = -RAKE.step;
      if (Math.abs(dh) < 0.002) return;
      h[i] += dh;
      if (dh > 0.05 && t.grass[i] > 0.3) t.grass[i] *= 0.7;
      const ad = Math.abs(dh); if (ad > maxD) maxD = ad; sumD += ad;
      if (ix < x0) x0 = ix; if (iz < z0) z0 = iz; if (ix > x1) x1 = ix; if (iz > z1) z1 = iz;
    });
    if (x1 < 0) return;
    t.markDirty(x0, z0, x1, z1, true);
    g.grass?.refresh?.(o, r + 1);
    if (maxD > 0.4) { _a.set(o.x, t.heightAt(o.x, o.z) + 0.5, o.z); loosen(g, _a, r); }
    liftPlayer(g, o.x, o.z, r);
    if (sumD > 0.5) {
      _a.set(o.x, t.heightAt(o.x, o.z) + 0.2, o.z);
      burst(g, 'dustPuff', _a, Math.min(1.2, 0.4 + sumD * 0.05));
      g.audio?.play?.('earth_rumble', _a, { volume: Math.min(0.5, 0.15 + sumD * 0.02), pitch: 1.4 });
    }
  },
  model: makeModel((b) => {
    b.paint('#d8c7a0', 0, 0.3).grip({ length: 0.14, r: 0.016, z: 0.02 });
    b.paint('#e8dcc0', 0, 0.35).rod([0, 0, -0.05], [0, 0, -0.5], 0.013, 0.012, 8);               // bone shaft
    b.paint('#efe4c8', 0, 0.35).box(0.34, 0.025, 0.03, [0, 0, -0.52]);                            // head bar
    for (let i = 0; i < 9; i++) {
      const x = -0.15 + i * 0.0375;
      b.rod([x, 0, -0.52], [x, -0.07, -0.56], 0.007, 0.004, 5);                                   // tines
    }
    b.paint('#ffe8a8', 0.8, 0.4).box(0.3, 0.006, 0.006, [0, 0.016, -0.52]);                        // glow rune
  }),
};

// ===================================================================================== sapling_raiser
// Aim at dry ground (<= 20 m), press and pull the hand up: scale s = clamp(0.5 + (hand.y - pressY) x 2.2, 0.5, 2);
// desktop: s grows with hold time (0.5 -> 2 over 1.5 s). Release grows the tree (worldgen.spawnBlueprint
// 'tree' / 'pine', scale s, no flattening). Species: grip toggles (spec: stick L/R). Needs dry land, no piece
// within 1 m and >= 1.5 m from the caster. grass painted to 1 (r 2). Max 12 raised trees per caster: the oldest
// withers (leafBurst + removed). Trees are ordinary world structures (worldgen.reset clears them). The 0.5 s
// unfurl is a growth burst (leaves at several heights) — blueprints spawn whole. Birdsong n/a: high 'magic_generic'.
const SAP = { range: 20, minDist: 1.5, max: 12, lift: 2.2, clearR: 1.0 };
const SAP_COL = new THREE.Color('#9fe870'), SAP_BAD = new THREE.Color('#ff6050'), SAP_TRUNK = new THREE.Color('#c89060');
const SAP_MOTE = P_OPTS({ spread: 0.6, speed: [0.8, 2.5], size: [0.05, 0.11], life: [0.6, 1.1], color: 0x9fe870 });
const _saplings = [];       // { s: structure, owner }
let _blocked = false;
function sapBlock(pc) { if (pc.alive !== false) _blocked = true; }
function sapAim(ctx) {
  const s = aimGround(ctx, SAP.range);
  if (!s || s.normal.y < 0.55) return null;
  const g = ctx.game, t = g.terrain;
  if (t && t.isWater(s.point.x, s.point.z)) return null;
  const o = ctx.owner;
  if (o?.position) { const dx = s.point.x - o.position.x, dz = s.point.z - o.position.z; if (dx * dx + dz * dz < SAP.minDist * SAP.minDist) return null; }
  _blocked = false;
  _a.copy(s.point); _a.y += 0.6;
  g.pieces?.forEachInSphere?.(_a, SAP.clearR, sapBlock);
  if (_blocked) return null;
  return s.point;
}
function sapScale(ctx, st) {
  if (desktop(ctx) || !ctx.local && !tracked(ctx)) return clamp(0.5 + ctx.t, 0.5, 2);
  return clamp(0.5 + (ctx.hand.pos.y - st.y0) * SAP.lift, 0.5, 2);
}
function sapPrune(g, owner) {
  for (let i = _saplings.length - 1; i >= 0; i--) {
    const s = _saplings[i].s;
    let alive = false;
    if (s && s.pieces) for (const p of s.pieces) { if (pieceAlive(p)) { alive = true; break; } }
    if (!alive) _saplings.splice(i, 1);
  }
  let n = 0; for (const t of _saplings) if (t.owner === owner) n++;
  while (n >= SAP.max) {
    const i = _saplings.findIndex((t) => t.owner === owner); if (i < 0) break;
    const s = _saplings[i].s; _saplings.splice(i, 1); n--;
    const list = Array.from(s.pieces);
    if (list[0]?.position) burst(g, 'leafBurst', list[0].position, 1.2);
    for (const p of list) if (pieceAlive(p)) g.pieces?.remove?.(p);
  }
}
const saplingRaiser = {
  id: 'sapling_raiser',
  costMode: 'cast',
  usesGrip: true,
  equip(ctx) { const st = ctx.state; st.pine = st.pine ?? 0; st.on = false; st.pt = new THREE.Vector3(); ctx.game.audio?.prewarm?.(['wood_break', 'magic_generic']); },
  unequip(ctx) { ctx.state.on = false; ctx.state.charge = 0; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state;
    st.on = true; st.y0 = ctx.hand ? ctx.hand.pos.y : 0; st.s = 0.5; st.ok = false;
    const pt = sapAim(ctx);
    if (pt) { st.pt.copy(pt); st.ok = true; }
    ctx.haptic(0.3, 20);
  },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.on) return;
    const pt = sapAim(ctx);
    st.ok = !!pt; if (pt) st.pt.copy(pt);
    st.s = sapScale(ctx, st);
    st.charge = clamp01((st.s - 0.5) / 1.5);
    const col = st.ok ? SAP_COL : SAP_BAD;
    // ghost sapling: trunk line from the ground, crown glow at the size it will reach (scaled down preview)
    const hgt = 1 + st.s * 2.2;
    _a.copy(st.pt); _b.copy(st.pt); _b.y += hgt;
    line(ctx, _a, _b, st.ok ? SAP_TRUNK : SAP_BAD, 0.04 + st.s * 0.03, 0.7);
    glow(ctx, _b, 0.5 + st.s * 0.6, col, 0.5, 0.3);
    ring(ctx, st.pt, 0.6 + st.s * 0.5, col, RING_SMALL);
    if (st.ok && ctx.local && Math.random() < dt * (5 + 15 * st.charge)) { _c.copy(st.pt); _c.y += 0.2; ctx.game.particles?.emit?.('leaf', _c, 1, SAP_MOTE); }
    hapticPulse(ctx, 'sap', 0.22 - 0.12 * st.charge, 0.1 + 0.3 * st.charge, 12);
  },
  release(ctx) {
    const st = ctx.state; if (!st.on) return;
    st.on = false; st.charge = 0;
    if (ctx.cancelled) return;
    const pt = sapAim(ctx) || (st.ok ? st.pt : null);
    if (!pt) { ctx.fizzle('target'); return; }
    _p.copy(pt);
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    const s = Math.round(sapScale(ctx, st) * 100) / 100;
    ctx.cast(_p, UP, s, { pine: st.pine ? 1 : 0, yaw: Math.round(Math.random() * 628) / 100 });
    ctx.haptic(0.9, 90);
  },
  update(ctx, dt) {
    gripCycle(ctx, 'pine', 2, (i) => (i ? '若木: 針葉樹' : '若木: 広葉樹'));
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, pos = pl.origin, ex = pl.extra || {}, t = g.terrain;
    const scale = clamp(+pl.power || 1, 0.5, 2);
    sapPrune(g, ctx.owner);
    const name = ex.pine ? 'pine' : 'tree';
    const seed = (Math.floor(pos.x * 73.1) * 31 + Math.floor(pos.z * 41.7)) >>> 0;
    const s = g.worldgen?.spawnBlueprint?.(name, pos, ex.yaw || 0, { flatten: false, seed, scale });
    if (s) _saplings.push({ s, owner: ctx.owner });
    if (t) { t.paint(pos.x, pos.z, 2, 'grass', 1, 'max'); t.paint(pos.x, pos.z, 2, 'scorch', 0, 'min'); }
    g.grass?.refresh?.(pos, 2.5);
    for (let i = 0; i < 3; i++) { _a.copy(pos); _a.y += 0.5 + i * 1.6 * scale; burst(g, 'leafBurst', _a, 0.7 + 0.3 * scale); }
    _a.copy(pos); _a.y += 0.3;
    burst(g, 'dirtSpray', _a, 0.7, UP);
    _b.copy(pos); _b.y += 0.08;
    g.vfx?.ring?.(_b, null, { color: 0x9fe870, radius: 1 + scale, life: 0.6, width: 0.2 });
    g.audio?.play?.('wood_break', pos, { volume: 0.8, pitch: 0.5 });
    g.audio?.play?.('magic_generic', pos, { volume: 0.4, pitch: 2.0 });
  },
  model: makeModel((b) => {
    b.paint('#6a4a2c', 0, 0.2).grip({ length: 0.12, r: 0.015, z: 0.03 });
    b.paint('#7e5a36', 0, 0.3).path([[0, 0, -0.03], [0.005, 0.01, -0.14], [-0.004, 0.02, -0.24]], 0.011, 0.008, 7);
    b.paint('#8fbf58', 0.2, 0.3).sphere(0.04, [0, 0.025, -0.28], [0.8, 0.8, 1.3], 10, 8);           // seed pod
    b.paint('#c8ff90', 0.9, 0.3).sphere(0.018, [0, 0.03, -0.31], null, 8, 6);
    b.paint('#6ab048', 0, 0.3);
    b.box(0.05, 0.004, 0.025, [0.03, 0.02, -0.2], [0, 0.5, 0.4]);                                 // leaves
    b.box(0.05, 0.004, 0.025, [-0.03, 0.025, -0.17], [0, -0.5, -0.4]);
  }),
};

// ===================================================================================== bowl_carver
// Hold: the ring grows 2 -> 9 m over 1.5 s (hum = 'charge_loop', pitch rising), release carves:
// terrain.crater(r, depth r x 0.38, rim fraction 0.16 = r x 0.06, no scorch). Static pieces inside are knocked loose
// (budgeted makeDynamic, max 24) so buildings slump; worldFX.impulse(r, 3 m/s, damage 0) (spec 120 / 100 ~ 1.2,
// raised slightly so loose debris visibly hops). No damage. Bowls below the water level splash (and fill: the water
// plane is global). A buried local player (rim) is lifted onto the surface.
const BOWL = { range: 30, r0: 2, r1: 9, full: 1.5, depthK: 0.38, rim: 0.16, force: 3 };
const BOWL_COL = new THREE.Color('#e0b070'), BOWL_FULL = new THREE.Color('#ffd890');
const BOWL_IMP = { owner: null, damage: 0, up: 0.8 };
const bowlR = (ctx) => BOWL.r0 + (BOWL.r1 - BOWL.r0) * Math.min(ctx.t / BOWL.full, 1);
function bowlStop(ctx) {
  const st = ctx.state;
  if (st.loop) { st.loop.stop?.(0.15); st.loop = null; }
  st.on = false; st.charge = 0;
}
const bowlCarver = {
  id: 'bowl_carver',
  costMode: 'cast',
  desktopPitch: -0.6,
  equip(ctx) { const st = ctx.state; st.on = false; st.pt = new THREE.Vector3(); ctx.game.audio?.prewarm?.(['charge_loop', 'earth_rumble', 'boss_stomp']); },
  unequip(ctx) { bowlStop(ctx); heldPose(ctx, 0); },
  cancel(ctx) { bowlStop(ctx); },
  press(ctx) {
    const st = ctx.state; st.on = true; st.ok = false;
    const s = aimGround(ctx, BOWL.range, true);
    if (s) { st.pt.copy(s.point); st.ok = true; }
    st.loop = ctx.sound('charge_loop', null, { loop: true, volume: 0.35, pitch: 0.6 }) || null;
  },
  hold(ctx) {
    const st = ctx.state; if (!st.on) return;
    const s = aimGround(ctx, BOWL.range, true);
    if (s) { st.pt.copy(s.point); st.ok = true; }
    const r = bowlR(ctx), k = Math.min(ctx.t / BOWL.full, 1);
    st.charge = k;
    if (st.ok) {
      const col = k >= 1 ? BOWL_FULL : BOWL_COL;
      ring(ctx, st.pt, r, col, RING_HUG);
      ring(ctx, st.pt, r * 0.45, col, RING_SMALL);
    }
    if (st.loop) { st.loop.setPosition?.(ctx.hand.pos); st.loop.setPitch?.(0.6 + 0.8 * k); }
    hapticPulse(ctx, 'bowl', 0.25 - 0.15 * k, 0.1 + 0.3 * k, 12);
  },
  release(ctx) {
    const st = ctx.state; if (!st.on) return;
    const r = bowlR(ctx);
    bowlStop(ctx);
    if (ctx.cancelled) return;
    const s = aimGround(ctx, BOWL.range, true);
    if (s) { st.pt.copy(s.point); st.ok = true; }
    if (!st.ok) { ctx.fizzle('target'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    _p.copy(st.pt);
    ctx.cast(_p, UP, Math.round(r * 100) / 100, null);
    ctx.haptic(1, 120);
  },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, t = g.terrain, o = pl.origin;
    const r = clamp(+pl.power || BOWL.r0, BOWL.r0, BOWL.r1);
    if (!t || !t.inside(o.x, o.z)) return;
    t.crater(o.x, o.z, r, r * BOWL.depthK, { rim: BOWL.rim, scorch: 0 });
    g.grass?.refresh?.(o, r * 1.5);
    _a.set(o.x, t.heightAt(o.x, o.z) + r * 0.3, o.z);
    loosen(g, _a, r);
    BOWL_IMP.owner = ctx.owner;
    g.worldFX?.impulse?.(_a, r, BOWL.force, BOWL_IMP);
    liftPlayer(g, o.x, o.z, r * 1.45);
    if (t.heightAt(o.x, o.z) < t.waterLevel) g.water?.splash?.(o, Math.min(2, r * 0.25));
    // three concentric dust rings, clods hopping along the rim
    for (let i = 0; i < 3; i++) {
      _b.set(o.x, o.y + 0.15, o.z);
      g.vfx?.ring?.(_b, null, { color: 0xc8a070, radius: r * (0.5 + 0.35 * i), life: 0.5 + 0.25 * i, width: 0.25 + 0.1 * i });
    }
    const n = 8;
    for (let i = 0; i < n; i++) {
      const a = i / n * TAU;
      _c.set(o.x + Math.cos(a) * r, 0, o.z + Math.sin(a) * r); _c.y = t.heightAt(_c.x, _c.z) + 0.3;
      burst(g, i & 1 ? 'dustPuff' : 'dirtSpray', _c, 0.6 + r * 0.06, UP);
    }
    _a.set(o.x, t.heightAt(o.x, o.z) + 0.3, o.z);
    burst(g, 'smokeRing', _a, 0.6 + r * 0.1);
    g.audio?.play?.('boss_stomp', o, { volume: 0.9, pitch: 0.7 });
    g.audio?.play?.('earth_rumble', o, { volume: 0.8, pitch: 0.7 });
  },
  model: makeModel((b) => {
    b.paint('#7a5a3a', 0, 0.2).grip({ length: 0.12, r: 0.018, z: 0.02 });
    // stone pestle: thick rounded club along -Z
    b.paint('#a89a88', 0, 0.35).lathe([[0.02, 0], [0.026, 0.06], [0.034, 0.14], [0.045, 0.2], [0.048, 0.23], [0.03, 0.25], [0.001, 0.255]], [0, 0, -0.04], [-Math.PI / 2, 0, 0], 12);
    b.paint('#ffcc80', 0.85, 0.4).torus(0.046, 0.005, [0, 0, -0.22], [0, 0, 0], Math.PI * 2, 16, 5);   // glowing band
    b.torus(0.035, 0.004, [0, 0, -0.15], [0, 0, 0], Math.PI * 2, 14, 5);
  }),
};

// ===================================================================================== brook_liner
// Press on the ground (<= 30 m; pays 8 mana at the press), then move the aim: every 1.5 m (max 4 m per step,
// terrain edits <= 4 Hz) terrain.trench(width 1.8, depth) + wet paint, max 40 m per stroke. Depth: grip cycles
// 0.8 / 1.5 / 2.5 m (spec: stick up/down). Where the bed drops below the water level, water.disturb + a splash.
// Static pieces straddling the cut are knocked loose. The rod hums (haptics + tip glow) when the aim is near water.
const BROOK = { range: 30, step: 1.5, maxStep: 4, maxLen: 40, width: 1.8, depths: [0.8, 1.5, 2.5] };
const BROOK_COL = new THREE.Color('#6fd0ff'), BROOK_TIP = new THREE.Color('#bfefff');
const BROOK_DROP = P_OPTS({ spread: 0.5, speed: [0.5, 1.6], size: [0.04, 0.08], life: [0.4, 0.7], color: 0x9fdcff });
function nearWater(t, p) {
  if (!t) return false;
  return t.isWater(p.x, p.z) || t.isWater(p.x + 3, p.z) || t.isWater(p.x - 3, p.z) || t.isWater(p.x, p.z + 3) || t.isWater(p.x, p.z - 3);
}
const brookLiner = {
  id: 'brook_liner',
  costMode: 'cast',
  usesGrip: true,
  desktopPitch: -0.6,
  equip(ctx) { const st = ctx.state; st.dep = st.dep ?? 1; st.on = false; st.last = new THREE.Vector3(); st.cur = new THREE.Vector3(); ctx.game.audio?.prewarm?.(['splash', 'earth_rumble']); },
  unequip(ctx) { ctx.state.on = false; ctx.state.charge = 0; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state;
    const s = aimGround(ctx, BROOK.range, true);
    if (!s) { ctx.fizzle('target'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    st.on = true; st.len = 0;
    st.last.copy(s.point); st.cur.copy(s.point);
    burst(ctx.game, 'dirtSpray', s.point, 0.5, UP);
    ctx.haptic(0.4, 30);
  },
  hold(ctx) {
    const st = ctx.state; if (!st.on) return;
    const s = aimGround(ctx, BROOK.range, true);
    if (s) st.cur.copy(s.point);
    st.charge = clamp01(st.len / BROOK.maxLen);
    // chalk-line preview
    _a.copy(st.last); _a.y += 0.12; _b.copy(st.cur); _b.y += 0.12;
    line(ctx, _a, _b, BROOK_COL, 0.03, 0.85);
    if (nearWater(ctx.game.terrain, st.cur)) {
      hapticPulse(ctx, 'dowse', 0.09, 0.15, 8);
      if (ctx.hand) { _c.copy(ctx.hand.pos).addScaledVector(ctx.hand.aimDir, 0.3); glow(ctx, _c, 0.04, BROOK_TIP, 0.9, 0.6); }
    }
    if (st.len >= BROOK.maxLen) return;
    _d.subVectors(st.cur, st.last); _d.y = 0;
    let dist = _d.length();
    if (dist < BROOK.step) return;
    if (!terrainEdit(ctx, 4)) return;
    if (dist > BROOK.maxStep) { _d.multiplyScalar(BROOK.maxStep / dist); dist = BROOK.maxStep; }
    dist = Math.min(dist, BROOK.maxLen - st.len);
    _d.setLength(dist);
    _p.copy(st.last);
    ctx.cast(_p, UP, BROOK.depths[st.dep | 0] || 1.5, { b: [Math.round((st.last.x + _d.x) * 100) / 100, Math.round((st.last.z + _d.z) * 100) / 100] });
    st.last.x += _d.x; st.last.z += _d.z;
    if (ctx.game.terrain) st.last.y = ctx.game.terrain.heightAt(st.last.x, st.last.z);
    st.len += dist;
    ctx.haptic(0.35, 25);
    if (st.len >= BROOK.maxLen) ctx.game.ui?.toast?.('川筋: 最大の長さ', 1);
  },
  release(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  update(ctx, dt) {
    gripCycle(ctx, 'dep', BROOK.depths.length, (i) => `川筋の深さ: ${BROOK.depths[i]} m`);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, t = g.terrain, a = pl.origin, bb = pl.extra?.b;
    if (!t || !bb) return;
    const bx = +bb[0], bz = +bb[1];
    if (!Number.isFinite(bx) || !Number.isFinite(bz) || !t.inside(a.x, a.z) || !t.inside(bx, bz)) return;
    const depth = clamp(+pl.power || 1.5, 0.5, 2.5);
    t.trench(a.x, a.z, bx, bz, BROOK.width, depth);
    const mx = (a.x + bx) / 2, mz = (a.z + bz) / 2;
    t.paint(mx, mz, 1.5 + Math.hypot(bx - a.x, bz - a.z) * 0.5, 'wet', 0.6, 'max');
    _c.set(mx, t.heightAt(mx, mz), mz);
    g.grass?.refresh?.(_c, 4);
    _a.set(mx, _c.y + depth * 0.5, mz);
    loosen(g, _a, BROOK.width + 0.6);
    // soil peels aside
    _b.set(bx, t.heightAt(bx, bz) + 0.2, bz);
    burst(g, 'dirtSpray', _b, 0.7, UP);
    g.audio?.play?.('earth_rumble', _b, { volume: 0.35, pitch: 1.5 });
    if (t.heightAt(bx, bz) < t.waterLevel) {
      _b.y = t.waterLevel;
      g.water?.disturb?.(_b, 1.5);
      g.particles?.emit?.('water', _b, 5, BROOK_DROP);
      g.audio?.play?.('splash', _b, { volume: 0.35, pitch: 1.3 });
    }
  },
  model: makeModel((b) => {
    b.paint('#5a4430', 0, 0.2).grip({ length: 0.12, r: 0.015, z: 0.03 });
    b.paint('#7a5a3c', 0, 0.3).rod([0, 0, -0.03], [0, 0, -0.14], 0.012, 0.011, 8);
    b.path([[0, 0, -0.14], [0.03, 0.005, -0.24], [0.055, 0.01, -0.34]], 0.01, 0.006, 6);         // fork arms
    b.path([[0, 0, -0.14], [-0.03, 0.005, -0.24], [-0.055, 0.01, -0.34]], 0.01, 0.006, 6);
    b.paint('#7fe0ff', 0.9, 0.5).sphere(0.012, [0.055, 0.01, -0.345], null, 8, 6);                 // tip crystals
    b.sphere(0.012, [-0.055, 0.01, -0.345], null, 8, 6);
    b.paint('#5fb6d9', 0.6, 0.5).torus(0.014, 0.003, [0, 0, -0.1], [0, 0, 0], Math.PI * 2, 12, 5);
  }),
};

export default [soilScoop, grassComb, plateauRake, saplingRaiser, bowlCarver, brookLiner];
