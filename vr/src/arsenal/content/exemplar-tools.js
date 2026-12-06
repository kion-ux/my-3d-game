// Exemplar tools (reference implementations; see docs/ARSENAL-IMPL.md):
//   block_trowel  積み鏝  drag-to-size static boxes (ghost preview, grid snap, material cycle on grip)
//   tow_hook      曳き鉤  grapple: reel the player in (motion API) or pull light pieces to the hand
import * as THREE from 'three';
import {
  makeModel, kit, colorOf, desktop, isLocalPlayer, motion, aimSurface, ghostBox, buildStructure, placeBox,
  overlapsPlayer, materialColor, materialSound, boxFromCorners, snap1, pickTarget, pieceAlive, rope, arsenalOf,
  yanking, lock, locked, burst, show, heldPose, hapticPulse,
} from '../lib/index.js';

const _p = new THREE.Vector3(), _c = new THREE.Vector3(), _s = new THREE.Vector3(), _d = new THREE.Vector3(), _v = new THREE.Vector3();
const _q = new THREE.Quaternion();
const _col = new THREE.Color();

// ===================================================================================== block_trowel
// Controls: trigger = anchor corner, drag the aim to stretch, release = place. Grip (VR) / E-Q keys (desktop)
// cycle the material (the right stick and wheel belong to turning / the spell wheel). Height: lift the hand
// (VR) or pitch the view up (desktop) while dragging. Deviations: material cycling on grip (spec: stick/wheel);
// cost (3 mana) is paid per placed box, not per press.
const MATS = ['stone', 'brick', 'wood', 'plank', 'plaster', 'ice', 'crystal', 'iron'];
const MAT_JA = { stone: '石', brick: '煉瓦', wood: '木', plank: '板', plaster: '漆喰', ice: '氷', crystal: '水晶', iron: '鉄' };
const TROWEL = { range: 30, grid: 0.5, min: 0.5, max: 4, lift: 4, pitch: 10 };
const _UP = new THREE.Vector3(0, 1, 0);

let _floor = false;
function trowelPoint(ctx, out) {
  const s = aimSurface(ctx, TROWEL.range, kit.Q.world);
  if (!s) return null;
  _floor = s.normal.y > 0.7;
  return out.copy(s.point).addScaledVector(s.normal, TROWEL.grid * 0.5);   // into the free cell next to the surface
}
function trowelBox(ctx, st) {
  // anchor -> current aim (+ height from hand lift / view pitch), snapped and clamped per axis
  _p.copy(st.cur);
  const lift = desktop(ctx) ? (ctx.game.rig.headForward.y - st.pitch0) * TROWEL.pitch : (ctx.hand.pos.y - st.h0) * TROWEL.lift;
  _p.y += Math.max(0, lift);
  boxFromCorners(st.anchor, _p, TROWEL.grid, TROWEL.min, TROWEL.max, _c, _s);
  // on floors keep the bottom on the real ground height (the grid snaps the horizontal layout and the sizes)
  if (st.floor && _c.y > st.anchor.y - TROWEL.grid) _c.y += st.anchor.y - snap1(st.anchor.y, TROWEL.grid) - TROWEL.grid * 0.5;
  return _c;
}

const trowel = {
  id: 'block_trowel',
  desktopPitch: -0.7,                 // desktop: tilt from the arms' upright 'ready' grip toward the aim
  costMode: 'cast',
  usesGrip: true,
  equip(ctx) { ctx.state.mat = ctx.state.mat ?? 0; },
  unequip(ctx) { ctx.state.anchor = null; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.anchor = null; },
  press(ctx) {
    const st = ctx.state;
    if (!trowelPoint(ctx, _p)) { ctx.fizzle('target'); return; }
    st.anchor = (st.anchor || new THREE.Vector3()).copy(_p); st.floor = _floor;
    st.cur = (st.cur || new THREE.Vector3()).copy(_p);
    st.h0 = ctx.hand.pos.y; st.pitch0 = ctx.game.rig?.headForward?.y ?? 0;
    st.center = st.center || new THREE.Vector3(); st.size = st.size || new THREE.Vector3();
    ctx.haptic(0.3, 20);
  },
  hold(ctx) {
    const st = ctx.state; if (!st.anchor) return;
    if (trowelPoint(ctx, _p)) st.cur.copy(_p);
    trowelBox(ctx, st);
    st.center.copy(_c); st.size.copy(_s);
    const bad = overlapsPlayer(ctx.game, _c, _s, 0.05);
    const col = bad ? _col.set('#ff5040') : materialColor(ctx.game, MATS[st.mat], _col);
    ghostBox(ctx, _c, _s, null, col);
    st.charge = Math.min(1, (_s.x * _s.y * _s.z) / 16);
    hapticPulse(ctx, 'drag', 0.12, 0.08, 10);
  },
  release(ctx) {
    const st = ctx.state, g = ctx.game;
    if (!st.anchor) return;
    st.anchor = null; st.charge = 0;
    if (ctx.cancelled) return;
    if (overlapsPlayer(g, st.center, st.size, 0.05)) { ctx.fizzle('blocked'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    // replicated: execute places the box on every peer (and here)
    ctx.cast(st.center, _UP, 1, { s: [+st.size.x.toFixed(3), +st.size.y.toFixed(3), +st.size.z.toFixed(3)], m: st.mat ?? 0 });
  },
  // Every peer places the box itself. Remote payloads are untrusted: size clamped, material index validated.
  // placeBox's player-overlap check uses the receiving machine's own player, so a peer standing inside the
  // box refuses it locally (accepted: nobody gets trapped inside a wall).
  execute(ctx, pl) {
    const g = ctx.game, ex = pl.extra, s = ex && ex.s;
    if (!s || s.length !== 3) return;
    for (let i = 0; i < 3; i++) { const v = +s[i]; _s.setComponent(i, Number.isFinite(v) ? Math.min(TROWEL.max, Math.max(TROWEL.min, v)) : TROWEL.min); }
    const mi = Number.isInteger(ex.m) && ex.m >= 0 && ex.m < MATS.length ? ex.m : 0;
    const mat = MATS[mi];
    _c.copy(pl.origin);
    const piece = placeBox(ctx, { pos: _c, size: _s, material: mat, structure: buildStructure(ctx, 'trowel') });
    if (!piece) { if (ctx.local) ctx.fizzle('full'); return; }
    burst(g, 'dustPuff', _c, Math.min(1.5, 0.5 + _s.length() * 0.2));
    g.audio?.play?.(materialSound(g, mat), _c, { volume: 0.8, pitch: 0.9 });
    g.audio?.play?.('build_place', _c, { volume: 0.6 });
    if (ctx.local) ctx.haptic(0.6, 50);
  },
  update(ctx, dt) {
    const st = ctx.state, grip = ctx.hand?.buttons?.grip;
    if (ctx.local && grip && grip.fresh) {
      st.mat = (st.mat + 1) % MATS.length;
      ctx.game.ui?.toast?.(`素材: ${MAT_JA[MATS[st.mat]]}`, 1.2);
      ctx.sound('ui_click', null, { volume: 0.5 });
      ctx.haptic(0.25, 15);
    }
    // glowing edge tinted with the current material
    const fx = ctx.spells?.fx;
    if (fx && ctx.local) {
      materialColor(ctx.game, MATS[st.mat ?? 0], _col);
      ctx.hand && fx.glows.add(ctx.hand.pos.x + ctx.hand.aimDir.x * 0.2, ctx.hand.pos.y + ctx.hand.aimDir.y * 0.2, ctx.hand.pos.z + ctx.hand.aimDir.z * 0.2, 0.025, _col.r, _col.g, _col.b, 0.8, 0.4);
    }
    heldPose(ctx, dt);
  },
  model: makeModel((b) => {
    b.paint('#6a4a2a', 0, 0.15).grip({ length: 0.11, r: 0.016, z: 0.03 });
    b.paint('#c8a060', 0, 0.9).rod([0, 0, -0.03], [0, 0.03, -0.06], 0.006, 0.006, 6);          // brass neck
    b.paint('#d2a452', 0.05, 0.72).rbox(0.09, 0.006, 0.15, 0.12, [0, 0.03, -0.13]);              // blade (slightly dished: no flat white card)
    b.paint('#9a7232', 0, 0.8).box(0.006, 0.009, 0.148, [0.044, 0.03, -0.13]).box(0.006, 0.009, 0.148, [-0.044, 0.03, -0.13]);   // rolled edges
    b.box(0.01, 0.01, 0.1, [0, 0.03, -0.105]);                                                    // centre rib
    b.paint('#fff0c0', 0.9, 0.6).box(0.092, 0.003, 0.004, [0, 0.03, -0.205]);                   // glowing edge
  }),
};

// ===================================================================================== tow_hook
// Player mode: Player.pullToward(anchor, 15 m/s, 26 m/s²) + gravityScale 0.4 while reeling; within 1.8 m you
// hang there. Release keeps the momentum (extVel). Yank (hand pulled back > 1.5 m/s, VR) = +4 m/s burst, 0.8 s
// lockout. Piece mode: pieces < 150 kg are knocked loose and pulled to the hand (velocity steering, released at
// 1 m). The cord is replicated: cast {on:1} spawns a cord entity on every peer, cast {on:0} ends it.
// Deviations: cord drawn as a rope ribbon (no pooled beam needed); no wind-whistle loop (n/a sound).
const HOOK = { range: 45, speed: 15, accel: 26, stop: 1.8, light: 150, yank: 4, life: 20 };
const ON = { on: 1, piece: 0 }, OFF = { on: 0 };
const CORD_KEYS = { left: 'tow_hook:left', right: 'tow_hook:right', both: 'tow_hook:both' };
const cordKey = (ctx) => CORD_KEYS[ctx.side] || `tow_hook:${ctx.side}`;

function hookEnd(ctx) {
  const st = ctx.state;
  if (!st.hooked) return;
  st.hooked = false; st.piece = null; st.charge = 0;
  ctx.cast(ctx.hand ? ctx.hand.pos : ctx.owner.position, ctx.hand ? ctx.hand.aimDir : _d.set(0, 0, -1), 0, OFF);
}
function anchorOf(st, out) {
  const pc = st.piece;
  if (pc && pieceAlive(pc)) return out.copy(st.local).applyQuaternion(pc.quaternion).add(pc.position);
  if (st.combatant && st.combatant.alive) return out.copy(st.combatant.position).add(st.local);
  return out.copy(st.anchor);
}

const towHook = {
  id: 'tow_hook',
  desktopPitch: -1.0,                 // desktop: tilt from the arms' upright 'ready' grip toward the aim
  costMode: 'cast',
  equip(ctx) { const st = ctx.state; st.anchor = new THREE.Vector3(); st.local = new THREE.Vector3(); st.hooked = false; },
  unequip(ctx) { hookEnd(ctx); arsenalOf(ctx.game)?.entities.clear(cordKey(ctx), ctx.owner); heldPose(ctx, 0); },
  cancel(ctx) { hookEnd(ctx); },
  press(ctx) {
    const st = ctx.state, g = ctx.game;
    const t = pickTarget(ctx, HOOK.range);
    if (!t) { ctx.fizzle('target'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    st.anchor.copy(t.point); st.piece = null; st.combatant = null; st.pullPiece = false;
    if (t.piece) {
      st.piece = t.piece;
      _q.copy(t.piece.quaternion).invert();
      st.local.copy(t.point).sub(t.piece.position).applyQuaternion(_q);
      st.pullPiece = t.piece.mass < HOOK.light;
    } else if (t.combatant) { st.combatant = t.combatant; st.local.copy(t.point).sub(t.combatant.position); }
    st.hooked = true;
    ON.piece = st.pullPiece ? 1 : 0;
    ctx.haptic(0.6, 40);
    ctx.sound('tk_grab', t.point, { volume: 0.8, pitch: 1.3 });
    burst(g, 'stoneChips', t.point, 0.3, t.normal);
    ctx.cast(t.point, ctx.hand.aimDir, 1, ON);
  },
  hold(ctx, dt) {
    const st = ctx.state, g = ctx.game;
    if (!st.hooked) return;
    if (st.piece && !pieceAlive(st.piece)) { hookEnd(ctx); return; }
    anchorOf(st, _p);
    const ars = arsenalOf(g);
    const cord = ars?.entities.find(cordKey(ctx), ctx.owner);
    if (cord) cord.pos.copy(_p);
    else if (ars) { hookEnd(ctx); return; }        // cord gone (expired / cleared): the hook lets go too
    if (st.pullPiece && st.piece) {
      // pull the piece toward the hand (velocity steering, gravity compensated)
      const pc = st.piece, P = g.pieces;
      _d.subVectors(ctx.hand.pos, pc.position);
      const dist = _d.length();
      if (dist < 1.0) { hookEnd(ctx); return; }
      _d.divideScalar(dist);
      const lv = pc.body && !pc.static ? pc.body.linvel() : null;
      _v.copy(_d).multiplyScalar(Math.min(12, dist * 3));
      if (lv) { _v.x -= lv.x; _v.y -= lv.y; _v.z -= lv.z; }
      _v.multiplyScalar(Math.min(1, 8 * dt));
      _v.y += 9.81 * dt;
      _v.multiplyScalar(pc.mass);
      P?.makeDynamic?.(pc, _v, null, { immediate: true });
      st.charge = 1;
      return;
    }
    if (!isLocalPlayer(ctx)) return;
    const pl = g.player;
    const d = pl.pullToward(_p, HOOK.speed, HOOK.accel, dt);
    const mo = motion(ctx);
    if (mo) { mo.gravityScale = Math.min(mo.gravityScale, 0.4); mo.noFallDamage = true; }
    if (d < HOOK.stop) { pl.setVelocity(0, 0, 0); if (mo) mo.gravityScale = 0; }
    if (yanking(ctx, 1.5) && !locked(ctx, 'yank')) {
      lock(ctx, 'yank', 0.8);
      _d.subVectors(_p, pl.center).normalize().multiplyScalar(HOOK.yank);
      pl.addVelocity(_d);
      ctx.haptic(0.8, 60);
      ctx.sound('gust', null, { volume: 0.5, pitch: 1.5 });
    }
    st.charge = Math.min(1, 1 - Math.min(1, d / HOOK.range) + 0.2);
    hapticPulse(ctx, 'reel', 0.1, 0.12, 12);
  },
  release(ctx) { hookEnd(ctx); },
  update(ctx, dt) {
    show(ctx, ctx.state.hooked ? 0.6 : 1);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const ars = arsenalOf(ctx.game); if (!ars) return;
    const key = cordKey(ctx);
    ars.entities.clear(key, ctx.owner);
    if (!pl.extra?.on) return;
    ars.entities.spawn(ctx, {
      key, cap: 1, life: HOOK.life, pos: pl.origin,
      update(e) {
        const h = e.ctx.hand;
        if (h && h.pos) _c.copy(h.pos); else kit.aimPointOf(e.owner, _c);
        if (e.owner && e.owner.alive === false) return false;
        rope(e.ctx, _c, e.pos, colorOf(e.def), { width: 0.012, sag: 0, segs: 6, core: 0.6, wobble: 0.01 });
        return true;
      },
    });
  },
  model: makeModel((b) => {
    b.paint('#3a4048', 0, 0.6).grip({ length: 0.12, r: 0.018, z: 0.02 });
    b.paint('#9fd4e8', 0.4, 0.8).cyl(0.02, 0.016, 0.05, [0, 0, -0.065], [Math.PI / 2, 0, 0], 10); // launcher
    b.paint('#c8ccd4', 0, 1);
    for (let i = 0; i < 3; i++) {
      const a = i / 3 * Math.PI * 2;
      b.path([[0, 0, -0.09], [Math.cos(a) * 0.025, Math.sin(a) * 0.025, -0.12], [Math.cos(a) * 0.035, Math.sin(a) * 0.035, -0.1]], 0.005, 0.003, 5);
    }
  }),
};

export default [trowel, towHook];
