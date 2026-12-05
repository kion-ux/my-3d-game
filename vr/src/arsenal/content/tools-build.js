// Build tools (category 'build'):
//   slide_ramp       滑り坂    drag low edge -> high point: one static triangular-prism ramp (stone / plank / ice)
//   palisade_line    杭並べ    sweep the aim: wooden stakes hammer in along the path (max 28 per stroke)
//   far_bank_bridge  向こう岸  press near edge, release far edge: planks roll out across the gap + side rails
//   coil_stairs      巻き階    raise the hand: spiral staircase around a stone core (up to 12 m)
//   scaffold_tower   櫓組み    lift the hand: up to 6 timber floors, hatch decks, parapet; rides you to the top
//   mold_stamp       型取り印  tap a structure to take its mould, stamp copies anywhere
//
// Shared conventions:
// - Spec "stick L/R / wheel" controls are on the grip instead (usesGrip; desktop grip key), because the stick and the
//   wheel belong to turning / the spell wheel (guide §5 Input). Desktop height uses the view pitch while holding.
// - Every build is replicated through ctx.cast -> execute; execute spawns a builder entity (every peer builds its own
//   pieces, as Net replays casts on local pieces). The builder finalizes its structure when done, or when it is
//   cleared / evicted (cleanup on mode change). Pieces that would overlap the local player are skipped.
// - Cost is paid on a successful release (costMode 'cast'), except palisade_line (paid at press).
import * as THREE from 'three';
import {
  makeModel, kit, colorOf, desktop, tracked, aimSurface, ghostBox, boxEdges, overlapsPlayer, materialColor,
  materialSound, arsenalOf, burst, heldPose, hapticPulse, line, clamp, groundAt, pickTarget, pieceAlive,
} from '../lib/index.js';

const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3(), _d = new THREE.Vector3();
const _p = new THREE.Vector3(), _s = new THREE.Vector3(), _w = new THREE.Vector3(), _v = new THREE.Vector3();
const _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion(), _e = new THREE.Euler(), _m4 = new THREE.Matrix4();
const _up = new THREE.Vector3(0, 1, 0), _X = new THREE.Vector3(1, 0, 0), _Z = new THREE.Vector3(0, 0, 1);
const _col = new THREE.Color(), _red = new THREE.Color('#ff5040'), _cyan = new THREE.Color('#6fd6c4');
const TAU = Math.PI * 2;
const hash01 = (seed, n) => { const x = Math.sin(seed * 12.9898 + n * 78.233) * 43758.5453; return x - Math.floor(x); };
const MAT_JA = { stone: '石', plank: '板', ice: '氷', wood: '木' };

// ------------------------------------------------------------------------------------ shared helpers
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
/** Hand lift since press (VR / AI) or view pitch lift (desktop), in "lift units". */
function liftOf(ctx, st) {
  if (desktop(ctx)) return ((ctx.game.rig?.headForward?.y ?? 0) - st.pitch0);
  return ctx.hand ? ctx.hand.pos.y - st.y0 : 0;
}
function markLift(ctx, st) { st.y0 = ctx.hand ? ctx.hand.pos.y : 0; st.pitch0 = ctx.game.rig?.headForward?.y ?? 0; }
/** Horizontal ring on the ribbon batch. */
function ring(ctx, c, r, color, segs = 20, width = 0.02) {
  const rib = ctx.spells?.fx?.ribbons; if (!rib) return;
  rib.start();
  for (let i = 0; i <= segs; i++) {
    const a = i / segs * TAU;
    rib.point(c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r, width, color.r, color.g, color.b, 0.8, 0.4);
  }
  rib.end();
}
/** Spawn one static box (skips boxes deep in the local player; margin < 0 tolerates feet resting on top). */
function putBox(g, pos, quat, size, material, structure, margin = 0.05) {
  const P = g.pieces; if (!P?.spawnBox) return null;
  if (overlapsPlayer(g, pos, size, margin)) return null;
  return P.spawnBox({ pos: pos.clone(), quat: quat ? quat.clone() : undefined, size: size.clone(), material, static: true, structure: structure || undefined });
}
/** spec list item */
const spec = (pos, quat, size, m, grp = 0, margin = 0.05) => ({ p: pos.clone(), q: quat.clone(), s: size.clone(), m, g: grp, mg: margin });
/**
 * Builder entity: places `list` over time (`interval` s per tick, `batch` items per tick; groupMode places one whole
 * group `g` per tick), all static in one new structure, finalized at the end (or on clear / eviction).
 */
function runBuild(ctx, key, list, { interval = 0.03, batch = 1, group = false, name = key, onPiece, onDone, life = 20 } = {}) {
  const g = ctx.game, P = g.pieces, ars = arsenalOf(g);
  if (!ars || !P?.createStructure || !list.length) return null;
  const st = P.createStructure(name);
  return ars.entities.spawn(ctx, {
    key, cap: 3, life, pos: list[0].p,
    data: { i: 0, acc: interval, st, done: false, pieces: [] },
    update(e, dt) {
      const d = e.data;
      d.acc += dt;
      let ticksLeft = 2;
      while (d.acc >= interval && d.i < list.length && ticksLeft-- > 0) {
        d.acc -= interval;
        const g0 = list[d.i].g;
        for (let k = 0; k < (group ? 999 : batch) && d.i < list.length; k++) {
          const it = list[d.i];
          if (group && it.g !== g0) break;
          const pc = putBox(g, it.p, it.q, it.s, it.m, d.st, it.mg);
          if (pc) d.pieces.push(pc);
          onPiece?.(e, it, pc, d.i);
          d.i++;
        }
      }
      if (d.i >= list.length) {
        d.done = true;
        P.finalizeStructure?.(d.st);
        onDone?.(e);
        return false;
      }
      return true;
    },
    end(e) {
      const d = e.data;
      if (!d.done) { d.done = true; try { P.finalizeStructure?.(d.st); } catch (err) { /* world reset */ } }
    },
  });
}

// ===================================================================================== slide_ramp
// Deviations: material cycles on grip (spec: stick L/R / wheel). The ramp appears in one go (one convex piece)
// with a dirt-spray line along its base instead of an animated rise. Rise is at least 0.4 m (flat drags make a
// low kicker). If the local player stands inside the new wedge they are lifted onto its surface (teleportSafe).
const RAMP = { range: 30, maxRun: 14, maxRise: 8, minRise: 0.4, maxSlope: Math.tan(40 * Math.PI / 180), half: 1.5 };
const RAMP_MATS = ['stone', 'plank', 'ice'];
const _RA = new THREE.Vector3(), _RB = new THREE.Vector3(), _RD = new THREE.Vector3();
/** Ramp from two picks into _RA (low edge centre, on the ground), _RB (high edge centre), _RD (horizontal dir). */
function rampGeom(a0, b0) {
  const lo = a0.y <= b0.y ? a0 : b0, hi = lo === a0 ? b0 : a0;
  _RD.set(hi.x - lo.x, 0, hi.z - lo.z);
  let run = _RD.length();
  if (run < 0.4) return false;
  _RD.divideScalar(run);
  const rise = clamp(hi.y - lo.y, RAMP.minRise, RAMP.maxRise);
  run = Math.max(Math.min(run, RAMP.maxRun), rise / RAMP.maxSlope);
  _RA.set(hi.x - _RD.x * run, lo.y, hi.z - _RD.z * run);
  _RB.set(hi.x, lo.y + rise, hi.z);
  return true;
}
const ramp = {
  id: 'slide_ramp',
  costMode: 'cast',
  usesGrip: true,
  desktopPitch: -0.6,
  equip(ctx) { const st = ctx.state; st.mat = st.mat ?? 0; st.a = new THREE.Vector3(); st.b = new THREE.Vector3(); st.on = false; },
  unequip(ctx) { ctx.state.on = false; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state, s = aimSurface(ctx, RAMP.range, kit.Q.world);
    if (!s) { ctx.fizzle('target'); return; }
    st.a.copy(s.point); st.b.copy(s.point); st.on = true;
    ctx.haptic(0.3, 20);
  },
  hold(ctx) {
    const st = ctx.state; if (!st.on) return;
    const s = aimSurface(ctx, RAMP.range, kit.Q.world);
    if (s) st.b.copy(s.point);
    const ok = rampGeom(st.a, st.b);
    const col = ok ? materialColor(ctx.game, RAMP_MATS[st.mat], _col) : _red;
    if (!ok) { line(ctx, st.a, st.b, col, 0.015); return; }
    _w.set(-_RD.z, 0, _RD.x).multiplyScalar(RAMP.half);
    _a.copy(_RA).sub(_w); _b.copy(_RA).add(_w); line(ctx, _a, _b, col, 0.02);           // low edge
    _c.copy(_RB).sub(_w); _d.copy(_RB).add(_w); line(ctx, _c, _d, col, 0.02);           // high edge
    line(ctx, _a, _c, col, 0.02); line(ctx, _b, _d, col, 0.02);                        // slope edges
    _p.set(_RB.x, _RA.y, _RB.z); line(ctx, _p, _RB, col, 0.02);                         // back post
    st.charge = Math.min(1, (_RB.y - _RA.y) / RAMP.maxRise + 0.2);
    hapticPulse(ctx, 'drag', 0.15, 0.06, 10);
  },
  release(ctx) {
    const st = ctx.state; if (!st.on) return;
    st.on = false; st.charge = 0;
    if (ctx.cancelled) return;
    if (!rampGeom(st.a, st.b)) { ctx.fizzle('target'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    ctx.cast(_RA, _RD, 1, { b: [_RB.x, _RB.y, _RB.z], m: st.mat });
    ctx.haptic(0.6, 60);
  },
  update(ctx, dt) {
    gripCycle(ctx, 'mat', RAMP_MATS.length, (i) => `坂の素材: ${MAT_JA[RAMP_MATS[i]]}`);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, P = g.pieces; if (!P?.spawnConvex || !pl.extra?.b) return;
    const A = _a.copy(pl.origin), B = _b.fromArray(pl.extra.b);
    const mat = RAMP_MATS[pl.extra.m | 0] || 'stone';
    _d.set(B.x - A.x, 0, B.z - A.z); const run = _d.length(); if (run < 0.1) return; _d.divideScalar(run);
    _w.set(-_d.z, 0, _d.x).multiplyScalar(RAMP.half);
    const rise = B.y - A.y;
    const gB = Math.min(A.y, groundAt(g, B, 0.5, 10)) - 0.3 - A.y;     // ground under the high edge, relative
    const pts = new Float32Array(24);
    let k = 0;
    const put = (x, y, z) => { pts[k++] = x; pts[k++] = y; pts[k++] = z; };
    put(-_w.x, 0.02, -_w.z); put(_w.x, 0.02, _w.z);                       // low edge (flush with the ground)
    put(-_w.x - _d.x * 0.3, -0.3, -_w.z - _d.z * 0.3); put(_w.x - _d.x * 0.3, -0.3, _w.z - _d.z * 0.3);   // buried toe
    put(_d.x * run - _w.x, rise, _d.z * run - _w.z); put(_d.x * run + _w.x, rise, _d.z * run + _w.z);       // high edge
    put(_d.x * run - _w.x, gB, _d.z * run - _w.z); put(_d.x * run + _w.x, gB, _d.z * run + _w.z);           // ground below B
    const st = P.createStructure?.('slide_ramp');
    const pc = P.spawnConvex({ points: pts, pos: A, material: mat, static: true, structure: st || undefined });
    if (!pc) return;
    if (st) P.finalizeStructure?.(st);
    // lift the local player out of the wedge if they stood where it rose
    const pl0 = g.player;
    if (pl0 && pl0.alive) {
      _v.subVectors(pl0.position, A);
      const t = (_v.x * _d.x + _v.z * _d.z) / run, lat = Math.abs(_v.x * -_d.z + _v.z * _d.x);
      if (t > 0 && t <= 1.02 && lat < RAMP.half + 0.4) {
        const surf = A.y + rise * Math.min(1, t);
        if (pl0.position.y < surf - 0.05 && pl0.position.y > A.y + gB - 0.5) { _p.copy(pl0.position); _p.y = surf + 0.1; pl0.teleportSafe?.(_p); }
      }
    }
    // dust along the base, grinding sound
    for (let i = 0; i < 4; i++) {
      _p.copy(A).addScaledVector(_d, run * (i / 3)); _p.y = A.y + 0.1;
      burst(g, 'dirtSpray', _p, 0.7, _up);
    }
    _p.copy(A).addScaledVector(_d, run * 0.5); _p.y = A.y + rise * 0.5;
    g.audio?.play?.('earth_rumble', _p, { volume: 0.6, pitch: 1.4 });
    g.audio?.play?.(materialSound(g, mat), _p, { volume: 0.8, pitch: 0.7 });
    if (mat === 'ice') burst(g, 'iceHit', _RB.copy(B), 0.8);
  },
  model: makeModel((b) => {
    b.paint('#5a3c22', 0, 0.15).grip({ length: 0.11, r: 0.016, z: 0.03 });
    b.paint('#b08858', 0, 0.3).box(0.05, 0.012, 0.2, [0, 0.0, -0.12]);                                     // base leg
    b.paint('#c9a27a', 0, 0.3).box(0.05, 0.012, 0.2, [0, 0.055, -0.115], [0.55, 0, 0]);                     // folded leg (wedge)
    b.paint('#d8c090', 0.4, 0.9).cyl(0.012, 0.012, 0.06, [0, 0.005, -0.025], [0, 0, Math.PI / 2], 10);     // brass hinge
    b.paint('#3a2a18', 0, 0.1);
    for (let i = 0; i < 5; i++) b.box(0.052, 0.014, 0.003, [0, 0.0, -0.05 - i * 0.035]);                    // ruler ticks
    b.paint('#fff0c0', 0.8, 0.5).box(0.054, 0.004, 0.004, [0, 0.11, -0.215], [0.55, 0, 0]);                  // glowing lip
  }),
};

// ===================================================================================== palisade_line
// Deviations: stake height (1.6 / 2.4 / 3.2 m) cycles on grip (spec: stick up/down). Each stake is its own cast
// (replicated); every stake finalizes the stroke structure so a cancelled stroke never leaves unfinalized pieces.
// Up to 3 stakes per frame are interpolated along fast sweeps.
const PAL = { range: 30, step: 0.45, max: 28, heights: [1.6, 2.4, 3.2] };
const _pals = new THREE.Vector3(0.4, 2, 0.4);
const palisade = {
  id: 'palisade_line',
  costMode: 'press',
  usesGrip: true,
  desktopPitch: -0.5,
  equip(ctx) { const st = ctx.state; st.h = st.h ?? 1; st.last = new THREE.Vector3(); st.aim = new THREE.Vector3(); st.on = false; st.n = 0; st.has = false; },
  unequip(ctx) { ctx.state.on = false; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state;
    st.on = true; st.n = 0; st.has = false; st.stroke = (st.stroke | 0) + 1;
    ctx.haptic(0.3, 20);
    palisade.hold(ctx, 0);
  },
  hold(ctx) {
    const st = ctx.state; if (!st.on) return;
    const s = aimSurface(ctx, PAL.range, kit.Q.world);
    if (!s) return;
    st.aim.copy(s.point);
    const ok = s.normal.y > 0.55;
    if (st.has) line(ctx, st.last, st.aim, ok ? materialColor(ctx.game, 'wood', _col).offsetHSL(0, 0, 0.25) : _red, 0.012);
    if (!ok || st.n >= PAL.max) return;
    if (!st.has) { palStake(ctx, st.aim); return; }
    let k = 0;
    while (k++ < 3 && st.n < PAL.max) {
      _d.subVectors(st.aim, st.last); _d.y = 0;
      const dist = _d.length();
      if (dist < PAL.step) break;
      _p.copy(st.last).addScaledVector(_d.divideScalar(dist), PAL.step);
      _p.y = dist < PAL.step * 1.5 ? st.aim.y : groundAt(ctx.game, _p, 2, 6);
      palStake(ctx, _p);
    }
    st.charge = st.n / PAL.max;
  },
  release(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  update(ctx, dt) {
    gripCycle(ctx, 'h', PAL.heights.length, (i) => `杭の高さ: ${PAL.heights[i]} m`);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, P = g.pieces, x = pl.extra; if (!P?.spawnBox || !x) return;
    const st = ctx.state;
    if (x.i === 0 || !st.palSt || st.palStroke !== x.k || !P.structures?.has?.(st.palSt)) { st.palSt = P.createStructure('palisade'); st.palStroke = x.k; }
    const h = pl.power;
    _e.set(x.tx, x.y, x.tz, 'YXZ'); _q.setFromEuler(_e);
    _p.copy(pl.origin); _p.y += h / 2 - 0.3;
    _pals.set(0.4, h, 0.4);
    const pc = putBox(g, _p, _q, _pals, 'wood', st.palSt);
    if (!pc) return;
    P.finalizeStructure?.(st.palSt);
    burst(g, 'dirtSpray', pl.origin, 0.6, _up);
    g.audio?.play?.('wood_hit', _p, { volume: 0.7, pitch: 0.75 + 0.5 * hash01(5, x.i) });
    if (x.i % 4 === 0) g.audio?.play?.('hammer_hit', pl.origin, { volume: 0.35, pitch: 0.8 });
    if (ctx.local) ctx.haptic(0.25, 15);
  },
  model: makeModel((b) => {
    b.paint('#4a3220', 0, 0.15).grip({ length: 0.12, r: 0.015, z: 0.03 });
    b.paint('#8a6a44', 0, 0.2).rod([0, 0, -0.03], [0, 0, -0.2], 0.011, 0.01, 8);                          // shaft
    b.paint('#b98a52', 0, 0.25).cyl(0.035, 0.035, 0.11, [0, 0, -0.23], [0, 0, Math.PI / 2], 12);          // mallet head
    b.paint('#5a5f66', 0, 0.8).cyl(0.037, 0.037, 0.012, [0.05, 0, -0.23], [0, 0, Math.PI / 2], 12)
      .cyl(0.037, 0.037, 0.012, [-0.05, 0, -0.23], [0, 0, Math.PI / 2], 12);                               // iron bands
    b.paint('#fff4d8', 0.7, 0.4).box(0.004, 0.004, 0.1, [0, -0.012, -0.12]);                                // chalk line
  }),
};
function palStake(ctx, pos) {
  const st = ctx.state, i = st.n++;
  st.last.copy(pos); st.has = true;
  const seed = st.stroke * 31 + i;
  const deg = Math.PI / 180;
  ctx.cast(pos, _up, PAL.heights[st.h ?? 1], { i, k: st.stroke, y: +(hash01(1, seed) * Math.PI).toFixed(3), tx: +((hash01(2, seed) - 0.5) * 8 * deg).toFixed(4), tz: +((hash01(3, seed) - 0.5) * 8 * deg).toFixed(4) });
}

// ===================================================================================== far_bank_bridge
// Deviations: planks overlap by a few cm (spec spacing 0.85 with 0.8 planks would leave gaps and the support graph
// would drop every plank); rails = posts every ~6.5 m on both sides + one rail beam between neighbouring posts.
// Plank count n = ceil(span / 0.85), one plank per 30 ms, rails after the deck.
const BR = { range: 34, min: 2, max: 26, step: 0.85, camber: 0.05 };
const _plank = new THREE.Vector3(), _post = new THREE.Vector3(0.12, 1.0, 0.12), _railS = new THREE.Vector3();
function bridgePoint(A, B, t, span, out) {
  out.lerpVectors(A, B, t);
  out.y += Math.sin(Math.PI * t) * span * BR.camber - 0.08;
  return out;
}
const bridge = {
  id: 'far_bank_bridge',
  costMode: 'cast',
  desktopPitch: -0.6,
  equip(ctx) { const st = ctx.state; st.a = new THREE.Vector3(); st.b = new THREE.Vector3(); st.on = false; st.okB = false; },
  unequip(ctx) { ctx.state.on = false; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state, s = aimSurface(ctx, BR.range, kit.Q.world);
    if (!s) { ctx.fizzle('target'); return; }
    st.a.copy(s.point); st.b.copy(s.point); st.on = true; st.okB = false;
    ctx.haptic(0.3, 20);
  },
  hold(ctx) {
    const st = ctx.state; if (!st.on) return;
    const s = aimSurface(ctx, BR.range, kit.Q.world);
    if (s) { st.b.copy(s.point); st.okB = true; }
    const span = st.a.distanceTo(st.b);
    const ok = st.okB && span >= BR.min && span <= BR.max;
    const col = ok ? materialColor(ctx.game, 'plank', _col).offsetHSL(0, 0, 0.2) : _red;
    _d.subVectors(st.b, st.a); _d.y = 0; if (_d.lengthSq() < 1e-6) _d.set(0, 0, 1); _d.normalize();
    _w.set(-_d.z, 0, _d.x).multiplyScalar(1.1);
    _a.copy(st.a).add(_w); _b.copy(st.b).add(_w); line(ctx, _a, _b, col, 0.018, 0.9, -span * BR.camber, 12);
    _a.copy(st.a).sub(_w); _b.copy(st.b).sub(_w); line(ctx, _a, _b, col, 0.018, 0.9, -span * BR.camber, 12);
    // tick marks every 2 planks
    const n = Math.min(32, Math.ceil(span / BR.step));
    for (let i = 0; i <= n; i += 2) {
      bridgePoint(st.a, st.b, i / n, span, _p); _p.y += 0.08;
      _a.copy(_p).addScaledVector(_w, 0.9); _b.copy(_p).addScaledVector(_w, -0.9);
      line(ctx, _a, _b, col, 0.008, 0.5);
    }
    st.charge = ok ? span / BR.max : 0;
    hapticPulse(ctx, 'drag', 0.15, 0.06, 10);
  },
  release(ctx) {
    const st = ctx.state; if (!st.on) return;
    st.on = false; st.charge = 0;
    if (ctx.cancelled) return;
    const span = st.a.distanceTo(st.b);
    if (!st.okB || span < BR.min || span > BR.max) { ctx.fizzle('target'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    _d.subVectors(st.b, st.a).normalize();
    ctx.cast(st.a, _d, span, { b: [+st.b.x.toFixed(3), +st.b.y.toFixed(3), +st.b.z.toFixed(3)] });
    ctx.haptic(0.5, 40);
  },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game; if (!pl.extra?.b) return;
    const A = pl.origin.clone(), B = new THREE.Vector3().fromArray(pl.extra.b);
    const span = A.distanceTo(B); if (span < 0.5) return;
    _d.subVectors(B, A); const dh = Math.hypot(_d.x, _d.z) || 1e-3;
    const yaw = Math.atan2(-_d.x, -_d.z);
    const n = Math.max(2, Math.ceil(span / BR.step)), step = span / n;
    _plank.set(2.2, 0.16, step * 1.06);
    const list = [];
    for (let i = 0; i < n; i++) {
      const t = (i + 0.5) / n;
      bridgePoint(A, B, t, span, _p);
      const slope = (B.y - A.y + Math.cos(Math.PI * t) * Math.PI * span * BR.camber) / dh;
      _e.set(Math.atan(slope), yaw, 0, 'YXZ'); _q.setFromEuler(_e);
      list.push(spec(_p, _q, _plank, 'plank', 0, -0.12));
    }
    // rails: posts every ~6.5 m on both sides, beams between neighbouring posts
    const posts = Math.max(2, Math.round(span / 6.5) + 1);
    _q2.setFromEuler(_e.set(0, yaw, 0));
    _w.set(1, 0, 0).applyQuaternion(_q2);
    for (const side of [-1, 1]) {
      let prev = null;
      for (let k = 0; k < posts; k++) {
        const t = clamp(k / (posts - 1), 0.5 / n, 1 - 0.5 / n);
        bridgePoint(A, B, t, span, _p).addScaledVector(_w, side * 1.02); _p.y += 0.08 + 0.5;
        list.push(spec(_p, _q2, _post, 'wood', 1));
        _c.copy(_p); _c.y += 0.44;
        if (prev) {
          _v.subVectors(_c, prev); const len = _v.length();
          _q.setFromUnitVectors(_Z, _v.divideScalar(len));
          _s.copy(prev).add(_c).multiplyScalar(0.5);
          _railS.set(0.1, 0.1, len);
          list.push(spec(_s, _q, _railS, 'wood', 1));
        }
        prev = (prev || new THREE.Vector3()).copy(_c);
      }
    }
    runBuild(ctx, 'far_bank_bridge', list, {
      interval: 0.03, batch: 1, name: 'bridge',
      onPiece(e, it, pc, i) {
        if (!pc) return;
        if (i < n) g.audio?.play?.('wood_hit', it.p, { volume: 0.45, pitch: 0.8 + 0.9 * (i / n) });   // xylophone run
        if (i === n - 1) { burst(g, 'dustPuff', it.p, 1); g.audio?.play?.('build_place', it.p, { volume: 0.7 }); }
        else if (i % 3 === 0) burst(g, 'woodSplinters', it.p, 0.3);
      },
    });
  },
  model: makeModel((b) => {
    b.paint('#4a3220', 0, 0.15).grip({ length: 0.1, r: 0.015, z: 0.04 });
    b.paint('#c79a5e', 0, 0.25).cyl(0.045, 0.045, 0.16, [0, 0.02, -0.06], [0, 0, Math.PI / 2], 14);     // rolled mat
    b.paint('#8a6a44', 0, 0.2);
    for (let i = 0; i < 6; i++) { const a = i / 6 * TAU; b.box(0.162, 0.004, 0.02, [0, 0.02 + Math.sin(a) * 0.046, -0.06 + Math.cos(a) * 0.046], [a, 0, 0]); }
    b.paint('#d8c8a0', 0, 0.1).torus(0.047, 0.004, [0.05, 0.02, -0.06], [0, Math.PI / 2, 0], TAU, 16, 5)
      .torus(0.047, 0.004, [-0.05, 0.02, -0.06], [0, Math.PI / 2, 0], TAU, 16, 5);                         // ties
    b.paint('#c79a5e', 0, 0.25).box(0.14, 0.01, 0.07, [0, -0.025, -0.13]);                                  // unrolled tongue
    b.paint('#fff0c0', 0.7, 0.4).box(0.14, 0.004, 0.004, [0, -0.02, -0.165]);
  }),
};

// ===================================================================================== coil_stairs
// Deviations: desktop height follows the view pitch while holding (spec: wheel; default 3 m). The core is a stack of
// 0.6 x 2 x 0.6 stone blocks (one per 2 m) so steps rest on it; steps reach 0.1 m into the core for support.
// The spiral starts facing the caster.
const COIL = { range: 25, rise: 0.3, turn: 24 * Math.PI / 180, maxSteps: 40, r: 1.0 };
const _step = new THREE.Vector3(1.6, 0.14, 0.6), _core = new THREE.Vector3(0.6, 2, 0.6);
function coilHeight(ctx, st) {
  if (desktop(ctx)) return clamp(3 + liftOf(ctx, st) * 16, 1, 12);
  return clamp(liftOf(ctx, st) * 12, 1, 12);
}
const coil = {
  id: 'coil_stairs',
  costMode: 'cast',
  desktopPitch: -0.4,
  equip(ctx) { const st = ctx.state; st.c = new THREE.Vector3(); st.on = false; st.H = 1; },
  unequip(ctx) { ctx.state.on = false; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state, s = aimSurface(ctx, COIL.range, kit.Q.world);
    if (!s || s.normal.y < 0.5) { ctx.fizzle('target'); return; }
    st.c.copy(s.point); st.on = true; markLift(ctx, st);
    _d.subVectors(ctx.owner?.position || st.c, st.c);
    st.a0 = Math.atan2(_d.z, _d.x);
    ctx.haptic(0.3, 20);
  },
  hold(ctx) {
    const st = ctx.state; if (!st.on) return;
    st.H = coilHeight(ctx, st);
    const n = Math.min(COIL.maxSteps, Math.round(st.H / COIL.rise));
    const bad = overlapsPlayer(ctx.game, _p.set(st.c.x, st.c.y + 1, st.c.z), _s.set(0.6, 2, 0.6), 0.05);
    const col = bad ? _red : _col.set('#ffe0a8');
    _p.copy(st.c); _p.y += 0.05;
    ring(ctx, _p, COIL.r + 0.8, col, 24, 0.025);
    ring(ctx, _p, 0.42, col, 8, 0.02);
    const rib = ctx.spells?.fx?.ribbons;
    if (rib) {
      rib.start();
      for (let j = 0; j <= n; j++) {
        const a = st.a0 + j * COIL.turn, r = COIL.r + 0.6;
        rib.point(st.c.x + Math.cos(a) * r, st.c.y + j * COIL.rise, st.c.z + Math.sin(a) * r, 0.03, col.r, col.g, col.b, 0.85, 0.4);
      }
      rib.end();
    }
    _a.copy(st.c); _b.copy(st.c); _b.y += st.H; line(ctx, _a, _b, col, 0.03, 0.6);
    st.charge = st.H / 12;
    hapticPulse(ctx, 'h', 0.3 / Math.max(0.2, st.charge + 0.2), 0.08, 8);
  },
  release(ctx) {
    const st = ctx.state; if (!st.on) return;
    st.on = false; st.charge = 0;
    if (ctx.cancelled) return;
    if (overlapsPlayer(ctx.game, _p.set(st.c.x, st.c.y + 1, st.c.z), _s.set(0.6, 2, 0.6), 0.05)) { ctx.fizzle('blocked'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    _d.set(Math.cos(st.a0), 0, Math.sin(st.a0));
    ctx.cast(st.c, _d, +st.H.toFixed(2), null);
    ctx.haptic(0.5, 40);
  },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, C = pl.origin, H = clamp(pl.power || 1, 1, 12);
    const a0 = Math.atan2(pl.dir.z, pl.dir.x);
    const n = Math.min(COIL.maxSteps, Math.round(H / COIL.rise));
    const top = n * COIL.rise;
    const list = [];
    const cores = Math.min(6, Math.ceil((top + 0.3) / 2));
    for (let k = 0; k < cores; k++) {
      _p.set(C.x, C.y - 0.15 + 1 + 2 * k, C.z);
      list.push(spec(_p, _q.identity(), _core, 'stone'));
    }
    for (let j = 1; j <= n; j++) {
      const a = a0 + j * COIL.turn;
      _p.set(C.x + Math.cos(a) * COIL.r, C.y + j * COIL.rise - 0.07, C.z + Math.sin(a) * COIL.r);
      _q.setFromAxisAngle(_up, -a);
      list.push(spec(_p, _q, _step, 'plank'));
    }
    g.vfx?.ring?.(_p.set(C.x, C.y + 0.05, C.z), _up, { color: 0xffe0a8, radius: 1.8, life: 0.6, width: 0.08 });
    runBuild(ctx, 'coil_stairs', list, {
      interval: 1 / 60, batch: 3, name: 'coil_stairs',
      onPiece(e, it, pc, i) {
        if (!pc) return;
        if (i < cores) { if (i === 0) { burst(g, 'dirtSpray', C, 0.8, _up); g.audio?.play?.('stone_hit', it.p, { volume: 0.6, pitch: 0.7 }); } return; }
        const j = i - cores;
        if (j % 2 === 0) g.audio?.play?.('wood_hit', it.p, { volume: 0.4, pitch: 0.7 + 1.1 * (j / Math.max(1, n)) });  // rising scale
        if (j % 3 === 0) burst(g, 'dustPuff', it.p, 0.25);
      },
      onDone(e) { _p.set(C.x, C.y + top, C.z); g.audio?.play?.('build_place', _p, { volume: 0.6 }); },
    });
  },
  model: makeModel((b) => {
    b.paint('#5a3c22', 0, 0.15).grip({ length: 0.11, r: 0.015, z: 0.03 });
    b.paint('#9a9488', 0, 0.3).box(0.018, 0.16, 0.018, [0, 0.06, -0.06]);                                 // tiny core
    b.paint('#d9b98c', 0, 0.25);
    for (let j = 0; j < 9; j++) {
      const a = j * 0.75, y = -0.01 + j * 0.017;
      b.box(0.05, 0.006, 0.018, [Math.cos(a) * 0.03, y, -0.06 + Math.sin(a) * 0.03], [0, -a, 0]);
    }
    b.paint('#ffe0a8', 0.8, 0.4).torus(0.05, 0.003, [0, -0.02, -0.06], [Math.PI / 2, 0, 0], TAU, 20, 4);   // rune base
  }),
};

// ===================================================================================== scaffold_tower
// Deviations: desktop floors follow the view pitch while holding (spec: wheel; default 2 floors). Posts of each
// floor stand on the deck below (stacked), the hatch is in one corner of every deck. The teleport to the top deck
// happens once the tower is complete, only for the local caster that stood in the footprint (teleportSafe).
const SCAF = { range: 25, floor: 3, half: 1.35, max: 6 };
const _postS = new THREE.Vector3(0.3, 3, 0.3), _deckA = new THREE.Vector3(3, 0.15, 1.9), _deckB = new THREE.Vector3(1.9, 0.15, 1.1);
const _brace = new THREE.Vector3(0.14, Math.hypot(2.7, 3), 0.14), _parX = new THREE.Vector3(3, 0.9, 0.12), _parZ = new THREE.Vector3(0.12, 0.9, 3);
function scafFloors(ctx, st) {
  if (desktop(ctx)) return clamp(2 + Math.floor(liftOf(ctx, st) / 0.1), 1, SCAF.max);
  return clamp(1 + Math.floor(liftOf(ctx, st) / 0.12), 1, SCAF.max);
}
/** Local (tower frame) -> world. */
function scafPt(C, yawQ, x, y, z, out) { return out.set(x, y, z).applyQuaternion(yawQ).add(C); }
function inFootprint(C, yaw, pos) {
  const dx = pos.x - C.x, dz = pos.z - C.z, c = Math.cos(yaw), s = Math.sin(yaw);
  const lx = dx * c - dz * s, lz = dx * s + dz * c;
  return Math.abs(lx) < 1.5 && Math.abs(lz) < 1.5 && Math.abs(pos.y - C.y) < 1.5;
}
const scaffold = {
  id: 'scaffold_tower',
  costMode: 'cast',
  desktopPitch: -0.4,
  equip(ctx) { const st = ctx.state; st.c = new THREE.Vector3(); st.on = false; st.f = 1; st.q = new THREE.Quaternion(); },
  unequip(ctx) { ctx.state.on = false; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state, s = aimSurface(ctx, SCAF.range, kit.Q.world);
    if (!s || s.normal.y < 0.5) { ctx.fizzle('target'); return; }
    st.c.copy(s.point); st.on = true; markLift(ctx, st);
    const o = ctx.owner?.position;
    st.yaw = o ? Math.atan2(-(st.c.x - o.x), -(st.c.z - o.z)) : 0;
    st.q.setFromAxisAngle(_up, st.yaw);
    st.f = scafFloors(ctx, st);
    ctx.haptic(0.3, 20);
  },
  hold(ctx) {
    const st = ctx.state; if (!st.on) return;
    const f = scafFloors(ctx, st);
    if (f !== st.f) { st.f = f; ctx.haptic(0.35, 18); ctx.sound('wood_hit', st.c, { volume: 0.3, pitch: 1.2 + f * 0.1 }); }
    _col.set('#e8c890');
    _s.set(3, SCAF.floor, 3);
    for (let k = 0; k < f; k++) { scafPt(st.c, st.q, 0, SCAF.floor * (k + 0.5), 0, _p); boxEdges(ctx, _p, _s, st.q, _col, 0.015, 0.75); }
    _s.set(3, SCAF.floor * f + 0.9, 3);
    scafPt(st.c, st.q, 0, _s.y / 2, 0, _p);
    ghostBox(ctx, _p, _s, st.q, _col);
    st.charge = f / SCAF.max;
  },
  release(ctx) {
    const st = ctx.state; if (!st.on) return;
    st.on = false; st.charge = 0;
    if (ctx.cancelled) return;
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    _d.set(-Math.sin(st.yaw), 0, -Math.cos(st.yaw));
    ctx.cast(st.c, _d, st.f, null);
    ctx.haptic(0.5, 40);
  },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, C = pl.origin.clone(), f = clamp(Math.round(pl.power || 1), 1, SCAF.max);
    const yaw = Math.atan2(-pl.dir.x, -pl.dir.z);
    const yq = new THREE.Quaternion().setFromAxisAngle(_up, yaw);
    const H = SCAF.half, F = SCAF.floor, list = [];
    const braceQ = new THREE.Quaternion().setFromAxisAngle(_Z, -Math.atan2(2.7, 3)).premultiply(yq);
    const braceQ2 = new THREE.Quaternion().setFromAxisAngle(_Z, Math.atan2(2.7, 3)).premultiply(yq);
    for (let k = 0; k < f; k++) {
      const y0 = F * k;
      for (const [x, z] of [[-H, -H], [H, -H], [-H, H], [H, H]]) list.push(spec(scafPt(C, yq, x, y0 + F / 2 - (k === 0 ? 0.1 : 0), z, _p), yq, _postS, 'wood', k));
      list.push(spec(scafPt(C, yq, 0, y0 + F / 2, -H, _p), k % 2 ? braceQ2 : braceQ, _brace, 'wood', k));
      list.push(spec(scafPt(C, yq, 0, y0 + F - 0.075, -0.55, _p), yq, _deckA, 'plank', k, -0.12));
      list.push(spec(scafPt(C, yq, -0.55, y0 + F - 0.075, 0.95, _p), yq, _deckB, 'plank', k, -0.12));
    }
    const top = F * f;
    list.push(spec(scafPt(C, yq, 0, top + 0.45, -1.44, _p), yq, _parX, 'plank', f));
    list.push(spec(scafPt(C, yq, 0, top + 0.45, 1.44, _p), yq, _parX, 'plank', f));
    list.push(spec(scafPt(C, yq, -1.44, top + 0.45, 0, _p), yq, _parZ, 'plank', f));
    list.push(spec(scafPt(C, yq, 1.44, top + 0.45, 0, _p), yq, _parZ, 'plank', f));
    const me = g.player, ride = !!me && me.alive && ctx.owner === me && inFootprint(C, yaw, me.position);
    runBuild(ctx, 'scaffold_tower', list, {
      group: true, interval: 0.15, name: 'scaffold',
      onPiece(e, it, pc, i) {
        if (!pc) return;
        const k = it.g;
        if (i === k * 7 || (k === f && i === f * 7)) {        // first piece of a floor
          scafPt(C, yq, 0, F * k + F, 0, _p);
          g.audio?.play?.('hammer_hit', _p, { volume: 0.6, pitch: 0.9 + 0.08 * k });
          g.audio?.play?.('wood_hit', _p, { volume: 0.4, pitch: 0.6 });
          burst(g, 'woodSplinters', _p, 0.5, _up);
          burst(g, 'dustPuff', _p, 0.6);
        }
      },
      onDone() {
        scafPt(C, yq, 0, top + 0.3, 0, _p);
        g.audio?.play?.('build_place', _p, { volume: 0.7 });
        if (ride && me.alive) {
          scafPt(C, yq, 0, top + 0.05, -0.55, _p);
          me.teleportSafe?.(_p);
          if (ctx.local) ctx.sound?.('teleport', null, { volume: 0.4 });
        }
      },
    });
  },
  model: makeModel((b) => {
    b.paint('#4a3220', 0, 0.15).grip({ length: 0.1, r: 0.015, z: 0.04 });
    b.paint('#a9825a', 0, 0.2);
    const xs = [[-0.012, -0.012], [0.012, -0.012], [-0.012, 0.012], [0.012, 0.012], [0, 0.024], [0, -0.024]];
    for (const [x, y] of xs) b.box(0.014, 0.014, 0.2, [x, y + 0.01, -0.09]);                                 // timbers
    b.paint('#d8c8a0', 0, 0.1).torus(0.032, 0.004, [0, 0.01, -0.05], null, TAU, 14, 5).torus(0.032, 0.004, [0, 0.01, -0.14], null, TAU, 14, 5);
    b.paint('#e8c890', 0.5, 0.3).box(0.044, 0.044, 0.006, [0, 0.01, -0.19]);                                 // glowing ends
  }),
};

// ===================================================================================== mold_stamp
// Deviations: rotation (15° steps) on grip (spec: stick L/R / wheel). A press on a piece takes the mould (free);
// a press on terrain with a mould previews, release stamps (pays 15 mana). The mould persists per caster until
// overwritten (also across re-equips). Copies keep each piece's material and orientation; non-box pieces become
// cubes of edge radius x 1.2. Up to 64 pieces, 8 per frame.
const MOLD = { range: 40, max: 64, perFrame: 8, rotStep: 15 * Math.PI / 180 };
const MATS = ['stone', 'brick', 'wood', 'plank', 'thatch', 'plaster', 'slate', 'ice', 'crystal', 'leaves', 'earth', 'bone', 'iron'];
const moulds = new WeakMap();   // owner -> { d: number[], n, bc: [x,y,z], bs: [x,y,z] }
const _hx = new THREE.Vector3();
function takeMould(ctx, piece, point) {
  let src;
  if (piece.structure && piece.static && piece.structure.pieces?.size > 1) {
    src = [];
    for (const p of piece.structure.pieces) if (pieceAlive(p) && p.static) src.push(p);
    if (src.length > MOLD.max) { src.sort((x, y) => x.position.distanceToSquared(point) - y.position.distanceToSquared(point)); src.length = MOLD.max; }
  } else src = [piece];
  let cx = 0, cz = 0, minY = Infinity;
  const half = [];
  for (const p of src) {
    if (p.size) {
      _m4.makeRotationFromQuaternion(p.quaternion); const e = _m4.elements;
      _hx.set(0.5 * (Math.abs(e[0]) * p.size.x + Math.abs(e[4]) * p.size.y + Math.abs(e[8]) * p.size.z),
        0.5 * (Math.abs(e[1]) * p.size.x + Math.abs(e[5]) * p.size.y + Math.abs(e[9]) * p.size.z),
        0.5 * (Math.abs(e[2]) * p.size.x + Math.abs(e[6]) * p.size.y + Math.abs(e[10]) * p.size.z));
    } else { const r = (p.radius || 0.5) * 0.6; _hx.set(r, r, r); }
    half.push(_hx.clone());
    cx += p.position.x; cz += p.position.z; minY = Math.min(minY, p.position.y - _hx.y);
  }
  cx /= src.length; cz /= src.length;
  const d = [], mn = [Infinity, Infinity, Infinity], mx = [-Infinity, -Infinity, -Infinity];
  src.forEach((p, i) => {
    const ox = p.position.x - cx, oy = p.position.y - minY, oz = p.position.z - cz;
    const q = p.size ? p.quaternion : _q.identity();
    const r = (p.radius || 0.5) * 1.2;
    const sx = p.size ? p.size.x : r, sy = p.size ? p.size.y : r, sz = p.size ? p.size.z : r;
    const mi = Math.max(0, MATS.indexOf(p.material?.name || 'stone'));
    d.push(+ox.toFixed(3), +oy.toFixed(3), +oz.toFixed(3), +q.x.toFixed(4), +q.y.toFixed(4), +q.z.toFixed(4), +q.w.toFixed(4), +sx.toFixed(3), +sy.toFixed(3), +sz.toFixed(3), mi);
    const h = half[i];
    mn[0] = Math.min(mn[0], ox - h.x); mn[1] = Math.min(mn[1], oy - h.y); mn[2] = Math.min(mn[2], oz - h.z);
    mx[0] = Math.max(mx[0], ox + h.x); mx[1] = Math.max(mx[1], oy + h.y); mx[2] = Math.max(mx[2], oz + h.z);
  });
  const m = { d, n: src.length, bc: [(mn[0] + mx[0]) / 2, (mn[1] + mx[1]) / 2, (mn[2] + mx[2]) / 2], bs: [mx[0] - mn[0], mx[1] - mn[1], mx[2] - mn[2]] };
  moulds.set(ctx.owner, m);
  // scan ring sweep over the source
  const g = ctx.game;
  _p.set(cx, minY + 0.05, cz);
  const R = Math.max(1, Math.hypot(m.bs[0], m.bs[2]) * 0.55);
  g.vfx?.ring?.(_p, _up, { color: 0x6fd6c4, radius: R, life: 0.7, width: 0.08 });
  _p.y += m.bs[1] * 0.5;
  g.vfx?.ring?.(_p, _up, { color: 0x6fd6c4, radius: R, life: 0.9, width: 0.06 });
  burst(g, 'magicSparkle', point, 0.8, null, _cyan);
  ctx.sound('magic_generic', point, { volume: 0.6, pitch: 1.4 });
  g.ui?.toast?.(`型を取った (${m.n} 個)`, 1.4);
  ctx.haptic(0.5, 40);
}
const stamp = {
  id: 'mold_stamp',
  costMode: 'cast',
  usesGrip: true,
  desktopPitch: -1.0,
  equip(ctx) { const st = ctx.state; st.rot = st.rot ?? 0; st.at = new THREE.Vector3(); st.on = false; st.yq = new THREE.Quaternion(); },
  unequip(ctx) { ctx.state.on = false; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state;
    const t = pickTarget(ctx, MOLD.range);
    if (t && t.piece && pieceAlive(t.piece)) { takeMould(ctx, t.piece, t.point); st.on = false; return; }
    if (!moulds.get(ctx.owner)) { ctx.fizzle('target'); return; }
    const s = aimSurface(ctx, MOLD.range, kit.Q.world);
    if (!s) { ctx.fizzle('target'); return; }
    st.at.copy(s.point); st.on = true;
    ctx.haptic(0.3, 20);
  },
  hold(ctx) {
    const st = ctx.state; if (!st.on) return;
    const m = moulds.get(ctx.owner); if (!m) { st.on = false; return; }
    const s = aimSurface(ctx, MOLD.range, kit.Q.world);
    if (s) st.at.copy(s.point);
    st.yq.setFromAxisAngle(_up, st.rot * MOLD.rotStep);
    _p.fromArray(m.bc).applyQuaternion(st.yq).add(st.at);
    _s.fromArray(m.bs);
    const bad = overlapsPlayer(ctx.game, _p, _s, 0);
    const col = bad ? _red : _cyan;
    ghostBox(ctx, _p, _s, st.yq, col);
    // corner posts
    for (let i = 0; i < 4; i++) {
      _a.set((i & 1 ? 0.5 : -0.5) * m.bs[0] + m.bc[0], 0, (i & 2 ? 0.5 : -0.5) * m.bs[2] + m.bc[2]).applyQuaternion(st.yq).add(st.at);
      _b.copy(_a); _b.y += m.bs[1] + 0.4;
      line(ctx, _a, _b, col, 0.03, 0.9);
    }
    st.charge = Math.min(1, m.n / MOLD.max + 0.3);
  },
  release(ctx) {
    const st = ctx.state; if (!st.on) return;
    st.on = false; st.charge = 0;
    if (ctx.cancelled) return;
    const m = moulds.get(ctx.owner); if (!m) return;
    st.yq.setFromAxisAngle(_up, st.rot * MOLD.rotStep);
    _p.fromArray(m.bc).applyQuaternion(st.yq).add(st.at);
    if (overlapsPlayer(ctx.game, _p, _s.fromArray(m.bs), 0)) { ctx.fizzle('blocked'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    ctx.cast(st.at, _up, 1, { r: st.rot, d: m.d });
    kickStamp(ctx);
  },
  update(ctx, dt) {
    gripCycle(ctx, 'rot', 24, (i) => `回転: ${i * 15}°`);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, x = pl.extra; if (!x?.d) return;
    const C = pl.origin.clone();
    const yq = new THREE.Quaternion().setFromAxisAngle(_up, (x.r | 0) * MOLD.rotStep);
    const d = x.d, n = Math.min(MOLD.max, Math.floor(d.length / 11));
    const list = [];
    for (let i = 0; i < n; i++) {
      const o = i * 11;
      _p.set(d[o], d[o + 1], d[o + 2]).applyQuaternion(yq).add(C);
      _q.set(d[o + 3], d[o + 4], d[o + 5], d[o + 6]).normalize().premultiply(yq);
      _s.set(Math.max(0.05, d[o + 7]), Math.max(0.05, d[o + 8]), Math.max(0.05, d[o + 9]));
      list.push(spec(_p, _q, _s, MATS[d[o + 10]] || 'stone'));
    }
    g.audio?.play?.('hammer_hit', C, { volume: 0.8, pitch: 0.6 });
    burst(g, 'impactRing', C, 0.8, _up, _cyan);
    runBuild(ctx, 'mold_stamp', list, {
      interval: 1 / 60, batch: MOLD.perFrame, name: 'stamp',
      onPiece(e, it, pc, i) {
        if (!pc || i % 4) return;
        burst(g, 'magicSparkle', it.p, 0.5, null, _cyan);
      },
      onDone() { g.audio?.play?.('build_place', C, { volume: 0.7 }); burst(g, 'dustPuff', C, 0.8); },
    });
  },
  model: makeModel((b) => {
    b.paint('#3a2a1e', 0, 0.2).grip({ length: 0.1, r: 0.016, z: 0.04 });
    b.paint('#6a5038', 0, 0.3).cyl(0.02, 0.016, 0.04, [0, 0, -0.03], [Math.PI / 2, 0, 0], 10);              // neck
    b.paint('#4fa898', 0.1, 0.5).rbox(0.07, 0.07, 0.06, 0.3, [0, 0, -0.08]);                                // seal block
    b.paint('#6fd6c4', 0.9, 0.4).box(0.05, 0.05, 0.006, [0, 0, -0.112]);                                    // glowing face
    b.paint('#1a3a34', 0.2, 0.2).box(0.03, 0.008, 0.004, [0, 0.008, -0.1155]).box(0.008, 0.03, 0.004, [-0.01, -0.004, -0.1155]); // glyph
  }),
};
function kickStamp(ctx) { ctx.haptic(0.8, 70); ctx.state.kick = 1; ctx.state.kickBack = 0.05; ctx.state.kickPitch = 0.2; }

export default [ramp, palisade, bridge, coil, scaffold, stamp];
