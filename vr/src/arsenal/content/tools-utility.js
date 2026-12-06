// Utility tools (category 'utility'):
//   scrap_magnet     屑寄せ磁石  hold: loose rubble streams to a focus 3 m ahead; release: pressed into one cube
//   bond_thread      縁結び糸    click two things: a rope ties them; hold the trigger to winch the newest rope
//   midair_pin_hand  宙留めの手  hold on a piece: carry / rotate it on a beam; grip pins it mid-air
//   measure_rule     寸変えの尺  hold on a piece, raise / lower the hand to scale the ghost, release to apply
//   sky_reel         空繰り車    hold + flick: right/left = next/previous sky, down = rain, up = clear + wind
//   calm_clock       凪時計      hold to place a stillness sphere, release: everything inside stops and banks momentum
//
// Shared conventions:
// - Spec "stick" / "wheel" / "other trigger" controls are replaced (guide §5 Input: the stick and wheel belong to
//   turning and the spell wheel): distances follow pushing / pulling the hand (VR) and the view pitch (desktop);
//   pinning uses the grip (usesGrip; desktop E/Q); winching = keep the trigger held.
// - Local physics steering (magnet stream, carried piece) runs on the caster's peer like the tow_hook exemplar; the
//   results (compression, pin, rescale, ropes, weather, stillness spheres) are replicated via ctx.cast -> execute.
import * as THREE from 'three';
import {
  makeModel, kit, colorOf, desktop, tracked, arsenalOf, burst, glow, line, heldPose, hapticPulse, show,
  pickTarget, pieceAlive, rope, ghostBox, boxEdges, overlapsPlayer, materialSound, aimSurface, headOf,
  forEachCombatant, ready, clamp, shove,
} from '../lib/index.js';

const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3(), _d = new THREE.Vector3();
const _p = new THREE.Vector3(), _s = new THREE.Vector3(), _v = new THREE.Vector3(), _w = new THREE.Vector3();
const _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion();
const _col = new THREE.Color(), _col2 = new THREE.Color();
const _UP = new THREE.Vector3(0, 1, 0);
const _LV = { x: 0, y: 0, z: 0 };
const TAU = Math.PI * 2;
const hash01 = (seed, n) => { const x = Math.sin(seed * 12.9898 + n * 78.233) * 43758.5453; return x - Math.floor(x); };

/** Usable loose piece (not a body part, not held by anything, not fading). */
const loose = (pc) => pieceAlive(pc) && !pc.combatant && !pc.heldBy && !pc.fading;

// ---- nearest piece to a point (execute side: resolve a piece from a replicated point)
let _nearBest = null, _nearD = Infinity, _nearPt = null;
function _nearCb(pc, d) {
  if (!loose(pc)) return;
  const k = d - (pc.radius || 0.3) * 0.5;
  if (k < _nearD) { _nearD = k; _nearBest = pc; }
}
function pieceNear(g, point, r = 0.6) {
  const P = g.pieces; if (!P?.forEachInSphere) return null;
  _nearBest = null; _nearD = Infinity; _nearPt = point;
  P.forEachInSphere(point, r, _nearCb);
  const pc = _nearBest; _nearBest = null; _nearPt = null;
  return pc;
}

/** Ribbon circle (sphere shells, rune rings). axis: 0 = horizontal (XZ), 1 = XY, 2 = YZ. */
function circle(ctx, c, r, axis, color, alpha = 0.6, width = 0.02, segs = 20, phase = 0) {
  const rib = ctx.spells?.fx?.ribbons; if (!rib) return;
  rib.start();
  for (let i = 0; i <= segs; i++) {
    const t = phase + i / segs * TAU, x = Math.cos(t) * r, y = Math.sin(t) * r;
    if (axis === 0) rib.point(c.x + x, c.y, c.z + y, width, color.r, color.g, color.b, alpha, 0.4);
    else if (axis === 1) rib.point(c.x + x, c.y + y, c.z, width, color.r, color.g, color.b, alpha, 0.4);
    else rib.point(c.x, c.y + y, c.z + x, width, color.r, color.g, color.b, alpha, 0.4);
  }
  rib.end();
}
const setLin = (body, v) => { _LV.x = v.x; _LV.y = v.y; _LV.z = v.z; body.setLinvel(_LV, true); };
const zeroVel = (body) => { _LV.x = 0; _LV.y = 0; _LV.z = 0; body.setLinvel(_LV, true); body.setAngvel(_LV, true); };

// ===================================================================================== scrap_magnet
// Deviations: rubble that already settled into static rubble is woken (max 3 per frame) so the magnet has something
// to gather; the stream list is rescanned at 6 Hz (not every frame) to keep the 11 m sphere query cheap. The cube
// keeps the summed piece volume (gaps between rubble are lost, so it is a little smaller than the heap).
const MAG = { focus: 3, range: 11, maxMass: 200, max: 30, speed: 9, damp: 1.2, press: 1.6, minSide: 0.4, maxSide: 2.2 };
const _magList = [];
let _magCtx = null, _magWake = 0, _magFrame = 0;
function magScanCb(pc) {
  if (_magList.length >= MAG.max || !loose(pc) || (pc.mass || 0) > MAG.maxMass) return;
  if (pc.static) {
    if (!pc.rubble || _magWake >= 3) return;
    _magWake++;
    _magCtx.game.pieces.makeDynamic(pc, null, null, { immediate: true });
    if (pc.static) return;
  }
  _magList.push(pc);
}
function magFocus(ctx, out) { return out.copy(ctx.hand.aimPos).addScaledVector(ctx.hand.aimDir, MAG.focus); }

// execute-side compression
const _cmpMat = new Map();
let _cmpVol = 0, _cmpN = 0, _cmpG = null, _cmpOwner = null;
function cmpCb(pc) {
  if (_cmpN >= MAG.max + 6 || !loose(pc) || (pc.static && !pc.rubble) || (pc.mass || 0) > MAG.maxMass) return;
  const vol = pc.volume || (pc.mass / (pc.material?.density || 2000));
  _cmpVol += vol; _cmpN++;
  const name = pc.material?.name || 'stone';
  _cmpMat.set(name, (_cmpMat.get(name) || 0) + vol);
  burst(_cmpG, 'sparkleTrail', pc.position, 0.3, null, _col.set('#c6a6ff'));
  _cmpG.pieces.remove(pc);
}

const scrapMagnet = {
  id: 'scrap_magnet',
  costMode: 'channel',                // 3 mana / s while held
  desktopPitch: -0.9,
  equip(ctx) { ctx.state.list = []; ctx.state.F = new THREE.Vector3(); ctx.game.audio?.prewarm?.(['gravity_hum']); },
  unequip(ctx) { magStop(ctx); heldPose(ctx, 0); },
  cancel(ctx) { magStop(ctx); },
  press(ctx) {
    const st = ctx.state;
    st.on = true; st.scanT = 0; st.list.length = 0;
    st.loop = ctx.sound('gravity_hum', ctx.hand.pos, { loop: true, volume: 0.45, pitch: 1.6 }) || null;
    ctx.haptic(0.3, 25);
  },
  hold(ctx, dt) {
    const st = ctx.state, g = ctx.game; if (!st.on) return;
    const F = magFocus(ctx, st.F);
    st.scanT -= dt;
    if (st.scanT <= 0 && g.pieces?.forEachInSphere) {
      st.scanT = 0.16;
      _magList.length = 0; _magCtx = ctx; _magWake = 0;
      g.pieces.forEachInSphere(F, MAG.range, magScanCb);
      _magCtx = null;
      st.list.length = 0;
      for (let i = 0; i < _magList.length; i++) st.list.push(_magList[i]);
      _magList.length = 0;
    }
    let near = 0;
    const blend = Math.min(1, 7 * dt);
    for (let i = st.list.length - 1; i >= 0; i--) {
      const pc = st.list[i];
      if (!loose(pc) || pc.static) { st.list.splice(i, 1); continue; }
      _d.subVectors(F, pc.position);
      const dist = _d.length();
      if (dist < MAG.press) near++;
      const sp = dist < MAG.damp ? dist * 3 : Math.min(MAG.speed, 2 + dist * 2);
      if (dist > 1e-3) _d.multiplyScalar(sp / dist);
      const lv = pc.body.linvel();
      _v.set(lv.x + (_d.x - lv.x) * blend, lv.y + (_d.y - lv.y) * blend + 9.81 * dt, lv.z + (_d.z - lv.z) * blend);
      setLin(pc.body, _v);
      pc.thrower = ctx.owner;
      if (ctx.local && ((i + (_magFrame++)) % 9) === 0) g.particles?.emit?.('spark', pc.position, 1, MAG_SPARK);
    }
    st.near = near;
    st.charge = Math.min(1, near / 8);
    // visuals: swirling focus + thin beam from the magnet
    if (ctx.local) {
      const t = g.time.now;
      _col.set('#c6a6ff');
      glow(ctx, F, 0.25 + 0.08 * Math.sin(t * 9), _col, 0.7, 0.6);
      circle(ctx, F, 0.6 + 0.5 * (1 - st.charge), 0, _col, 0.5, 0.015, 16, t * 3);
      line(ctx, ctx.hand.pos, F, _col, 0.006, 0.35);
      hapticPulse(ctx, 'mag', 0.12, 0.06 + 0.04 * Math.min(1, near / 6), 12);
    }
    if (st.loop) st.loop.setPosition?.(ctx.hand.pos);
  },
  release(ctx) {
    const st = ctx.state; if (!st.on) return;
    const n = st.near | 0;
    magStop(ctx);
    if (ctx.cancelled || n < 1) return;
    _v.copy(ctx.hand.vel).multiplyScalar(1.5);
    if (_v.length() > 14) _v.setLength(14);
    ctx.cast(st.F, ctx.hand.aimDir, 1, { v: [+_v.x.toFixed(2), +_v.y.toFixed(2), +_v.z.toFixed(2)] });
  },
  update(ctx, dt) { show(ctx, 1); heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, P = g.pieces; if (!P?.forEachInSphere || !P.spawnBox) return;
    const F = _c.copy(pl.origin);
    _cmpVol = 0; _cmpN = 0; _cmpMat.clear(); _cmpG = g; _cmpOwner = ctx.owner;
    P.forEachInSphere(F, MAG.press, cmpCb);
    _cmpG = null;
    if (_cmpN < 1 || _cmpVol <= 0) { _cmpOwner = null; return; }
    let mat = 'stone', best = -1;
    for (const [k, v] of _cmpMat) if (v > best) { best = v; mat = k; }
    _cmpMat.clear();
    const side = clamp(Math.cbrt(_cmpVol), MAG.minSide, MAG.maxSide);
    _s.set(side, side, side);
    // keep it out of the local player
    if (overlapsPlayer(g, F, _s, 0.05)) F.addScaledVector(pl.dir, side * 0.7 + 0.4);
    const pc = P.spawnBox({ pos: F.clone(), size: _s.clone(), material: mat, static: false });
    if (pc) {
      pc.thrower = _cmpOwner;
      const v = pl.extra?.v;
      if (v && pc.body) { _v.set(v[0] || 0, v[1] || 0, v[2] || 0); setLin(pc.body, _v); }
      // seams glow for 1 s
      arsenalOf(g)?.entities.spawn(ctx, {
        key: 'scrap_magnet:seam', cap: 3, life: 1, pos: F, data: { pc },
        update(e) {
          const p = e.data.pc; if (!pieceAlive(p)) return false;
          _col2.set('#e8d8ff');
          const k = 1 - e.age / e.life;
          _s.setScalar(side * 1.02);
          boxEdges(e.ctx, p.position, _s, p.quaternion, _col2, 0.02, 0.9 * k);
          return true;
        },
      });
    }
    _cmpOwner = null;
    g.vfx?.ring?.(F, _UP, { color: '#c6a6ff', radius: side * 1.6, life: 0.35, width: 0.12 });
    burst(g, 'impactRing', F, 0.6 + side * 0.4, null, _col.set('#c6a6ff'));
    g.audio?.play?.('hammer_hit', F, { volume: 0.9, pitch: 1.25 - side * 0.2 });
    g.audio?.play?.(materialSound(g, mat), F, { volume: 0.7, pitch: 0.8 });
    if (ctx.local) ctx.haptic?.(0.7, 60);
  },
  model: makeModel((b) => {
    b.paint('#3a3444', 0, 0.3).grip({ length: 0.11, r: 0.016, z: 0.03 });
    b.paint('#6a5a8a', 0, 0.8).rod([0, 0, -0.02], [0, 0.01, -0.045], 0.012, 0.016, 8);              // neck
    b.paint('#8a5cff', 0.25, 0.7).torus(0.045, 0.014, [0, 0.015, -0.075], [Math.PI / 2, 0, 0], Math.PI, 16, 8); // horseshoe bow
    b.rod([0.045, 0.015, -0.075], [0.045, 0.015, -0.15], 0.014, 0.014, 8);
    b.rod([-0.045, 0.015, -0.075], [-0.045, 0.015, -0.15], 0.014, 0.014, 8);
    b.paint('#f0ecff', 0.9, 0.6).cyl(0.0145, 0.0145, 0.024, [0.045, 0.015, -0.162], [Math.PI / 2, 0, 0], 8);   // poles
    b.cyl(0.0145, 0.0145, 0.024, [-0.045, 0.015, -0.162], [Math.PI / 2, 0, 0], 8);
    b.paint('#d8c8ff', 0.8, 0.5);                                                                     // filings
    for (let i = 0; i < 10; i++) {
      const s = i % 2 ? 1 : -1, z = -0.13 - (i >> 1) * 0.012;
      b.oct(0.006, [s * (0.06 + (i % 3) * 0.004), 0.015 + ((i * 7) % 5 - 2) * 0.006, z], [i, i * 2, 0], [0.5, 1.6, 0.5]);
    }
  }),
};
const MAG_SPARK = { color: '#d8c8ff', speed: [0.2, 0.8], size: [0.02, 0.04], life: [0.2, 0.4] };
function magStop(ctx) {
  const st = ctx.state;
  if (st.loop) { st.loop.stop?.(0.15); st.loop = null; }
  st.on = false; st.charge = 0;
  if (st.list) st.list.length = 0;
}

// ===================================================================================== bond_thread
// Soft rope constraint instead of a Rapier rope joint: every frame each overstretched rope removes the separating
// velocity of its ends and adds a small closing impulse (mass weighted, applied at the knot -> pieces swing). Cheaper,
// never leaves dangling joints when a piece is sliced / removed, identical on every peer. Static ends are anchors until
// the accumulated pull exceeds the piece material strength, then they are knocked loose (spec). Combatant ends are
// tugged (shove, authority-aware). Winch: keep the trigger held (> 0.3 s) — the newest rope shortens 3 m/s (spec:
// stick down / wheel). Max 8 ropes per caster (oldest removed), each lasts 90 s.
const BOND = { range: 30, max: 8, life: 90, winch: 3, minLen: 0.5, holdT: 0.3, maxDv: 14 };
const bondKey = 'bond_thread';
let _bondSeq = 0;

function bondEndPos(e, end, out) {
  if (end.pc) return out.copy(end.local).applyQuaternion(end.pc.quaternion).add(end.pc.position);
  if (end.c) return out.copy(end.c.position).add(end.local);
  return out.copy(end.local);
}
function bondResolve(g, ctx, pt, kind) {
  const end = { pc: null, c: null, local: new THREE.Vector3(), tens: 0 };
  if (kind === 1) {
    const pc = pieceNear(g, pt, 0.8);
    if (pc) { end.pc = pc; _q.copy(pc.quaternion).invert(); end.local.copy(pt).sub(pc.position).applyQuaternion(_q); return end; }
  } else if (kind === 2) {
    let best = null, bd = 2.5;
    forEachCombatant(ctx, pt, 2.5, (c, p, d) => { if (d < bd && c !== ctx.owner) { bd = d; best = c; } }, { hostile: false, friends: false, self: false });
    if (!best) forEachCombatant(ctx, pt, 2.5, (c, p, d) => { if (d < bd && c !== ctx.owner) { bd = d; best = c; } });
    if (best) { end.c = best; end.local.copy(pt).sub(best.position); return end; }
  }
  end.local.copy(pt);
  return end;
}
function bondInvMass(end) {
  if (end.pc) return end.pc.static ? 0 : 1 / Math.max(0.5, end.pc.mass || 1);
  if (end.c) return 1 / Math.max(20, end.c.mass || 80);
  return 0;
}
function bondApply(e, end, n, J, point) {
  // J: impulse (kg·m/s) along n applied to this end
  if (end.pc) {
    const pc = end.pc;
    if (pc.static) {
      end.tens += Math.abs(J);
      const str = pc.material?.strength ?? 200;
      if (end.tens > str && e.ctx.game.pieces?.makeDynamic) e.ctx.game.pieces.makeDynamic(pc, null, null, { immediate: true });
      return;
    }
    const dv = Math.min(BOND.maxDv, Math.abs(J) / Math.max(0.5, pc.mass || 1)) * Math.sign(J) * (pc.mass || 1);
    _w.copy(n).multiplyScalar(dv);
    try { pc.body.applyImpulseAtPoint({ x: _w.x, y: _w.y, z: _w.z }, { x: point.x, y: point.y, z: point.z }, true); } catch (err) { /* body gone */ }
  } else if (end.c && e.ctx.authority !== false) {
    const dv = Math.min(4, Math.abs(J) / Math.max(20, end.c.mass || 80));
    if (dv > 0.6 && (e.data.tug -= 1) <= 0) {
      e.data.tug = 6;
      if (end.c === e.ctx.game.player) return;              // never yank the local player around
      _w.copy(n).multiplyScalar(Math.sign(J));
      shove(e.ctx, end.c, _w, dv, 0.1);
    }
  }
}
const _bvA = new THREE.Vector3(), _bvB = new THREE.Vector3();
function endVel(end, out) {
  if (end.pc && !end.pc.static && end.pc.body) { const lv = end.pc.body.linvel(); return out.set(lv.x, lv.y, lv.z); }
  if (end.c && end.c.velocity) return out.copy(end.c.velocity);
  return out.set(0, 0, 0);
}
function bondUpdate(e, dt) {
  const d = e.data, A = d.A, B = d.B;
  if (e.owner && e.owner.alive === false) return false;
  if ((A.pc && !pieceAlive(A.pc)) || (B.pc && !pieceAlive(B.pc))) return false;
  if ((A.c && !A.c.alive) || (B.c && !B.c.alive)) return false;
  bondEndPos(e, A, _a); bondEndPos(e, B, _b);
  _d.subVectors(_b, _a);
  const dist = _d.length();
  e.pos.copy(_a);
  A.tens *= Math.max(0, 1 - 2 * dt); B.tens *= Math.max(0, 1 - 2 * dt);
  if (dist > d.len && dist > 1e-3) {
    _d.divideScalar(dist);
    const wA = bondInvMass(A), wB = bondInvMass(B);
    const excess = dist - d.len;
    if (wA + wB > 0) {
      endVel(A, _bvA); endVel(B, _bvB);
      const sep = _bvB.sub(_bvA).dot(_d);                 // + = separating
      const want = Math.min(6, excess * 4);
      const J = (Math.max(0, sep) + want) / (wA + wB);
      bondApply(e, A, _d, J, _a);
      bondApply(e, B, _d, -J, _b);
    } else {
      // both anchored: pull accumulates on static pieces
      A.tens += excess * 40; B.tens += excess * 40;
      if (A.pc) bondApply(e, A, _d, 0, _a);
      if (B.pc) bondApply(e, B, _d, 0, _b);
    }
    d.taut = Math.min(1, excess * 2 + 0.3);
  } else d.taut = 0;
  // visuals
  const sag = Math.max(0, d.len - dist) * 0.35;
  _col.set('#ff6f7d');
  rope(e.ctx, _a, _b, _col, { width: 0.016, sag: Math.min(1.5, sag), segs: 10, core: 0.5 + 0.3 * d.taut, wobble: d.taut * 0.01 });
  _col2.set('#ffd27a');
  glow(e.ctx, _a, 0.06, _col2, 0.9, 0.6);
  glow(e.ctx, _b, 0.06, _col2, 0.9, 0.6);
  return true;
}

const bondThread = {
  id: 'bond_thread',
  costMode: 'cast',                   // 5 mana when the rope is tied
  desktopPitch: -0.8,
  equip(ctx) { ctx.state.first = null; ctx.state.fp = new THREE.Vector3(); ctx.state.fl = new THREE.Vector3(); },
  unequip(ctx) { ctx.state.first = null; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.winching = false; },
  press(ctx) {
    const st = ctx.state;
    st.winching = false; st.wT = 0;
    st.tgt = pickTarget(ctx, BOND.range);
    st.tk = st.tgt ? (st.tgt.piece ? 1 : st.tgt.combatant ? 2 : 0) : -1;
    if (st.tgt) { st.tp = (st.tp || new THREE.Vector3()).copy(st.tgt.point); st.tpc = st.tgt.piece; }
    st.tgt = null;
  },
  hold(ctx, dt) {
    const st = ctx.state, ars = arsenalOf(ctx.game);
    if (ctx.t < BOND.holdT || !ars) return;
    // winch the newest rope
    const last = bondNewest(ars, ctx.owner);
    if (!last) return;
    if (!st.winching) { st.winching = true; st.wLen = last.data.len; ctx.sound('bow_draw', ctx.hand.pos, { volume: 0.6, pitch: 1.2 }); }
    st.wLen = Math.max(BOND.minLen, st.wLen - BOND.winch * dt);
    st.charge = 1 - Math.min(1, st.wLen / 20);
    if (ready(ctx, 'winch', 0.2)) {
      ctx.cast(last.pos, ctx.hand.aimDir, 1, { w: 1, len: +st.wLen.toFixed(2), s: last.data.seq });
      ctx.sound('bow_draw', last.pos, { volume: 0.3, pitch: 1 + 0.8 * (last.data.taut || 0) });
    }
    hapticPulse(ctx, 'winch', 0.1, 0.1 + 0.2 * (last.data.taut || 0), 12);
  },
  release(ctx) {
    const st = ctx.state;
    if (st.winching) { st.winching = false; st.charge = 0; return; }
    if (ctx.cancelled) return;
    if (st.tk < 0) { ctx.fizzle('target'); return; }
    if (!st.first) {
      st.first = { kind: st.tk, pc: st.tpc };
      st.fp.copy(st.tp);
      if (st.tpc) { _q.copy(st.tpc.quaternion).invert(); st.fl.copy(st.tp).sub(st.tpc.position).applyQuaternion(_q); }
      ctx.sound('ui_click', st.tp, { volume: 0.6, pitch: 1.4 });
      burst(ctx.game, 'magicSparkle', st.tp, 0.25, null, _col.set('#ff6f7d'));
      ctx.haptic(0.3, 20);
      return;
    }
    const f = st.first; st.first = null;
    if (f.pc) { if (!pieceAlive(f.pc)) { ctx.fizzle('target'); return; } st.fp.copy(st.fl).applyQuaternion(f.pc.quaternion).add(f.pc.position); }
    if (st.fp.distanceTo(st.tp) < 0.3 || (f.pc && f.pc === st.tpc)) { ctx.fizzle('target'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    const len = Math.max(BOND.minLen, st.fp.distanceTo(st.tp));
    ctx.cast(st.fp, ctx.hand.aimDir, 1, { b: [st.tp.x, st.tp.y, st.tp.z], ka: f.kind, kb: st.tk, len: +len.toFixed(2) });
    ctx.haptic(0.5, 40);
  },
  update(ctx, dt) {
    const st = ctx.state;
    if (st.first && ctx.local) {
      if (st.first.pc) { if (!pieceAlive(st.first.pc)) { st.first = null; return heldPose(ctx, dt); } st.fp.copy(st.fl).applyQuaternion(st.first.pc.quaternion).add(st.first.pc.position); }
      _col.set('#ff6f7d');
      gripTip(ctx, _a);
      rope(ctx, _a, st.fp, _col, { width: 0.008, sag: 0.3, segs: 8, alpha: 0.5 });
      glow(ctx, st.fp, 0.07, _col, 0.9, 0.6);
    }
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g), x = pl.extra; if (!ars || !x) return;
    if (x.w) {
      const e = bondFind(ars, ctx.owner, x.s);
      if (e) e.data.len = clamp(x.len, BOND.minLen, 60);
      return;
    }
    if (!x.b) return;
    const B = new THREE.Vector3().fromArray(x.b);
    const A = pl.origin.clone();
    const endA = bondResolve(g, ctx, A, x.ka), endB = bondResolve(g, ctx, B, x.kb);
    const seq = ++_bondSeq;
    ars.entities.spawn(ctx, { key: bondKey, cap: BOND.max, life: BOND.life, pos: A, data: { A: endA, B: endB, len: x.len || A.distanceTo(B), seq, taut: 0, tug: 0 }, update: bondUpdate });
    g.audio?.play?.('bow_release', A, { volume: 0.7, pitch: 1.4 });
    g.audio?.play?.('bow_release', B, { volume: 0.5, pitch: 1.7 });
    burst(g, 'magicSparkle', A, 0.35, null, _col.set('#ffd27a'));
    burst(g, 'magicSparkle', B, 0.35, null, _col);
  },
  model: makeModel((b) => {
    b.paint('#5a2a30', 0, 0.3).grip({ length: 0.1, r: 0.015, z: 0.03 });
    b.paint('#c8a060', 0.1, 0.9).rod([0, 0, -0.02], [0, 0, -0.05], 0.006, 0.006, 6);
    b.cyl(0.04, 0.04, 0.008, [-0.026, 0, -0.08], [0, 0, Math.PI / 2], 16);                   // spool flanges
    b.cyl(0.04, 0.04, 0.008, [0.026, 0, -0.08], [0, 0, Math.PI / 2], 16);
    b.paint('#ff4f62', 0.35, 0.4).cyl(0.03, 0.03, 0.044, [0, 0, -0.08], [0, 0, Math.PI / 2], 16);  // wound thread
    b.paint('#ffd27a', 0.5, 0.6).torus(0.0305, 0.003, [0, 0, -0.08], [0, Math.PI / 2, 0], TAU, 16, 4);
    b.paint('#ff6f7d', 0.4, 0.4).path([[0, 0.03, -0.08], [0, 0.02, -0.12], [0, -0.01, -0.14]], 0.003, 0.003, 4);  // loose end
    b.paint('#ffd27a', 0.8, 0.6).oct(0.012, [0, -0.016, -0.145]);                          // knot charm
  }),
};
function bondNewest(ars, owner) {
  let best = null;
  for (const e of ars.entities.list) if (e.alive && e.key === bondKey && e.owner === owner && (!best || e.data.seq > best.data.seq)) best = e;
  return best;
}
function bondFind(ars, owner, seq) {
  for (const e of ars.entities.list) if (e.alive && e.key === bondKey && e.owner === owner && e.data.seq === seq) return e;
  return bondNewest(ars, owner);
}
/** World point at the front of the held model. */
function gripTip(ctx, out) { return out.copy(ctx.hand.pos).addScaledVector(ctx.hand.aimDir, 0.15); }

// ===================================================================================== midair_pin_hand
// Deviations: distance follows pushing / pulling the hand (VR, x8) instead of the stick; desktop keeps the grab
// distance. Pin = grip (VR) / E-Q (desktop) while carrying (spec: other trigger / RMB, which belong to the other hand).
// Pinning turns the piece into fixed rubble (pieces._toRubble), so it stays put and any later hit knocks it loose again
// like other settled debris; grabbing a pinned piece unpins it.
const PIN = { range: 35, maxMass: 5000, minD: 1.5, maxD: 35, gain: 10, maxV: 20, push: 8, keep: 0.3 };
const PIN_HELD = { pin: true };
const PIN_X = { pin: 1 };

function pinDrop(ctx, keep = PIN.keep) {
  const st = ctx.state, pc = st.piece;
  st.piece = null; st.charge = 0;
  if (!pc) return;
  if (pc.heldBy === PIN_HELD) pc.heldBy = null;
  if (pieceAlive(pc) && !pc.static) {
    try { pc.body.setGravityScale(1, true); const lv = pc.body.linvel(); _v.set(lv.x * keep, lv.y * keep, lv.z * keep); setLin(pc.body, _v); } catch (err) { /* gone */ }
  }
}
const midairPin = {
  id: 'midair_pin_hand',
  costMode: 'cast',
  usesGrip: true,
  desktopPitch: -1.0,
  equip(ctx) { const st = ctx.state; st.piece = null; st.hq0 = new THREE.Quaternion(); st.pq0 = new THREE.Quaternion(); st.tq = new THREE.Quaternion(); },
  unequip(ctx) { pinDrop(ctx); heldPose(ctx, 0); },
  cancel(ctx) { pinDrop(ctx); },
  press(ctx) {
    const st = ctx.state, g = ctx.game, P = g.pieces;
    const t = pickTarget(ctx, PIN.range);
    const pc = t?.piece;
    if (!pc || !loose(pc) || (pc.mass || 0) > PIN.maxMass) { ctx.fizzle('target'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    if (pc.static) P.makeDynamic(pc, null, null, { immediate: true });
    if (pc.static || !pc.body) { ctx.fizzle('target'); return; }
    pc.heldBy = PIN_HELD; pc.thrower = ctx.owner; pc.pinned = false;
    st.piece = pc;
    st.d = clamp(t.distance, PIN.minD, PIN.maxD);
    st.h0 = tracked(ctx) ? headDistanceOf(ctx) : 0;
    st.d0 = st.d;
    st.hq0.copy(ctx.hand.quat); st.pq0.copy(pc.quaternion);
    try { pc.body.setGravityScale(0, true); } catch (err) { /* */ }
    ctx.sound('tk_grab', pc.position, { volume: 0.7, pitch: 1.2 });
    burst(g, 'magicSparkle', t.point, 0.3, null, _col.set('#7fe0ff'));
    ctx.haptic(0.3 + 0.4 * Math.min(1, pc.mass / 1500), 30);
  },
  hold(ctx, dt) {
    const st = ctx.state, pc = st.piece, g = ctx.game;
    if (!pc) return;
    if (!pieceAlive(pc) || pc.static || pc.heldBy !== PIN_HELD) { pinDrop(ctx); return; }
    if (tracked(ctx)) st.d = clamp(st.d0 + (headDistanceOf(ctx) - st.h0) * PIN.push, PIN.minD, PIN.maxD);
    _p.copy(ctx.hand.aimPos).addScaledVector(ctx.hand.aimDir, st.d);
    _v.subVectors(_p, pc.position).multiplyScalar(PIN.gain);
    if (_v.length() > PIN.maxV) _v.setLength(PIN.maxV);
    setLin(pc.body, _v);
    // rotation follows the wrist: target = (handQ * inv(handQ0)) * pieceQ0
    _q.copy(st.hq0).invert().premultiply(ctx.hand.quat);
    st.tq.copy(st.pq0).premultiply(_q);
    _q2.copy(pc.quaternion).invert().premultiply(st.tq);       // error = target * inv(current)
    if (_q2.w < 0) { _q2.x = -_q2.x; _q2.y = -_q2.y; _q2.z = -_q2.z; _q2.w = -_q2.w; }
    const sn = Math.sqrt(_q2.x * _q2.x + _q2.y * _q2.y + _q2.z * _q2.z);
    const ang = 2 * Math.atan2(sn, _q2.w);
    const k = sn > 1e-5 ? Math.min(10, ang * 8) / sn : 0;
    _LV.x = _q2.x * k; _LV.y = _q2.y * k; _LV.z = _q2.z * k;
    pc.body.setAngvel(_LV, true);
    st.charge = Math.min(1, pc.mass / 1500);
    // pin (grip)
    const grip = ctx.hand?.buttons?.grip;
    if (ctx.local && grip && grip.fresh) {
      grip.consume?.();
      PIN_X.pin = 1;
      ctx.cast(pc.position, ctx.hand.aimDir, 1, PIN_X);
      pinDrop(ctx, 0);
      return;
    }
    // visuals: steady beam + hex-ish outline
    if (ctx.local) {
      _col.set('#7fe0ff');
      gripTip(ctx, _a);
      line(ctx, _a, pc.position, _col, 0.008, 0.55);
      if (pc.size) boxEdges(ctx, pc.position, _s.copy(pc.size).multiplyScalar(1.04), pc.quaternion, _col, 0.012, 0.6 + 0.2 * Math.sin(g.time.now * 10));
      else glow(ctx, pc.position, (pc.radius || 0.4) * 0.9, _col, 0.35, 0.2);
      hapticPulse(ctx, 'pin', 0.1, 0.05 + 0.25 * st.charge, 10);
    }
  },
  release(ctx) { pinDrop(ctx); },
  update(ctx, dt) { show(ctx, 1); heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, P = g.pieces; if (!P || !pl.extra?.pin) return;
    const pc = pieceNear(g, pl.origin, 1.0) || (ctx.state.piece && pieceAlive(ctx.state.piece) ? ctx.state.piece : null);
    if (!pc || pc.static) return;
    if (pc.heldBy === PIN_HELD) pc.heldBy = null;
    try { pc.body.setGravityScale(1, true); zeroVel(pc.body); } catch (err) { /* */ }
    if (typeof P._toRubble === 'function') P._toRubble(pc);
    else { try { pc.body.setBodyType(1, true); } catch (err) { /* */ } }
    pc.pinned = true;
    g.vfx?.ring?.(pc.position, pl.dir, { color: '#7fe0ff', radius: Math.max(0.4, (pc.radius || 0.4) * 1.3), life: 0.4, width: 0.05 });
    burst(g, 'magicSparkle', pc.position, 0.5, null, _col.set('#bff4ff'));
    g.audio?.play?.('ui_click', pc.position, { volume: 0.9, pitch: 0.8 });
    g.audio?.play?.('build_place', pc.position, { volume: 0.6, pitch: 1.3 });
    if (ctx.local) ctx.haptic?.(0.6, 35);
  },
  model: makeModel((b) => {
    b.paint('#2c3a44', 0, 0.5).grip({ length: 0.1, r: 0.017, z: 0.03 });
    b.paint('#4a6070', 0.05, 0.8).rbox(0.07, 0.035, 0.08, 0.4, [0, 0.005, -0.04]);           // gauntlet back plate
    b.paint('#9fd8e8', 0.1, 1).torus(0.026, 0.006, [0, 0.005, -0.085], null, TAU, 18, 6);    // lens ring
    b.paint('#7fe0ff', 0.9, 0.6).cyl(0.022, 0.022, 0.006, [0, 0.005, -0.085], [Math.PI / 2, 0, 0], 16);  // lens
    b.paint('#c8f4ff', 0.6, 0.6);
    for (let i = 0; i < 6; i++) { const a = i / 6 * TAU; b.box(0.004, 0.004, 0.02, [Math.cos(a) * 0.034, 0.005 + Math.sin(a) * 0.034, -0.078]); }
  }),
};
function headDistanceOf(ctx) { return headOf(ctx, _w).distanceTo(ctx.hand.pos); }

// ===================================================================================== measure_rule
// Deviations: desktop scales with the view pitch while holding (spec: wheel, which opens the spell wheel); the ghost
// for non-box pieces is a cube of the scaled bounding size. Cost (10) is paid on a successful apply.
const RULE = { range: 30, kMin: 0.35, kMax: 3, maxSize: 6, lift: 3, pitch: 4 };
function ruleK(ctx, st) {
  const pc = st.piece;
  const e = desktop(ctx) ? (ctx.game.rig.headForward.y - st.p0) * RULE.pitch : (ctx.hand.pos.y - st.y0) * RULE.lift;
  let k = clamp(Math.pow(2, e), RULE.kMin, RULE.kMax);
  const ext = pc.size ? Math.max(pc.size.x, pc.size.y, pc.size.z) : (pc.radius || 0.5) * 2;
  k = Math.min(k, RULE.maxSize / Math.max(0.05, ext));
  return Math.max(RULE.kMin, k);
}
function ruleSize(pc, k, out) {
  if (pc.size) return out.copy(pc.size).multiplyScalar(k);
  return out.setScalar((pc.radius || 0.5) * 1.2 * k);
}
const measureRule = {
  id: 'measure_rule',
  costMode: 'cast',
  desktopPitch: -0.8,
  equip(ctx) { ctx.state.piece = null; },
  unequip(ctx) { ctx.state.piece = null; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.piece = null; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state;
    const t = pickTarget(ctx, RULE.range);
    const pc = t?.piece;
    if (!pc || !loose(pc)) { ctx.fizzle('target'); return; }
    st.piece = pc; st.k = 1;
    st.y0 = ctx.hand.pos.y; st.p0 = ctx.game.rig?.headForward?.y ?? 0;
    ctx.sound('ui_click', pc.position, { volume: 0.5, pitch: 1.2 });
    ctx.haptic(0.25, 20);
  },
  hold(ctx, dt) {
    const st = ctx.state, pc = st.piece, g = ctx.game;
    if (!pc) return;
    if (!pieceAlive(pc)) { st.piece = null; return; }
    const k = st.k = ruleK(ctx, st);
    st.charge = (k - RULE.kMin) / (RULE.kMax - RULE.kMin);
    ruleSize(pc, k * (1 + 0.025 * Math.sin(g.time.now * 6)), _s);
    _p.copy(pc.position);
    if (k > 1) _p.y += (pc.size ? pc.size.y : pc.radius) * (k - 1) * 0.5;
    _col.set(k >= 1 ? '#ffd24a' : '#7fe0ff');
    ghostBox(ctx, _p, _s, pc.quaternion, _col);
    if (ctx.local) {
      gripTip(ctx, _a);
      line(ctx, _a, pc.position, _col, 0.005, 0.4);
      hapticPulse(ctx, 'rule', 0.06 + 0.1 * Math.abs(Math.log2(k)) / 1.6, 0.08, 8);
    }
    show(ctx, 0.9 + 0.25 * Math.min(1, Math.max(0, k - 1) / 2));
  },
  release(ctx) {
    const st = ctx.state, pc = st.piece;
    st.piece = null; st.charge = 0;
    if (!pc || ctx.cancelled) return;
    if (!pieceAlive(pc)) { ctx.fizzle('target'); return; }
    const k = st.k || 1;
    if (Math.abs(k - 1) < 0.06) return;                         // nothing to change
    ruleSize(pc, k, _s); _p.copy(pc.position);
    if (k > 1) _p.y += (pc.size ? pc.size.y : pc.radius) * (k - 1) * 0.5;
    if (k > 1 && overlapsPlayer(ctx.game, _p, _s, 0.05)) { ctx.fizzle('blocked'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    ctx.cast(pc.position, ctx.hand.aimDir, k, null);
    ctx.haptic(0.6, 50);
  },
  update(ctx, dt) { if (!ctx.state.piece) show(ctx, 1); heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, P = g.pieces; if (!P?.spawnBox) return;
    const k = clamp(pl.power || 1, RULE.kMin, RULE.kMax);
    const pc = pieceNear(g, pl.origin, 0.8);
    if (!pc) return;
    const pos = pc.position.clone(), quat = pc.quaternion.clone(), mat = pc.material, isStatic = !!pc.static;
    const structure = isStatic && !pc.rubble ? pc.structure : null;
    let lv = null;
    if (!isStatic && pc.body) { const v = pc.body.linvel(); lv = new THREE.Vector3(v.x, v.y, v.z); }
    const lift = k > 1 ? (pc.size ? pc.size.y : pc.radius) * (k - 1) * 0.5 : 0;
    pos.y += lift;
    let np = null;
    if (pc.size) {
      const size = pc.size.clone().multiplyScalar(k);
      P.remove(pc);
      np = P.spawnBox({ pos, quat, size, material: mat, static: isStatic, structure: structure || undefined, color: pc.color });
    } else if (pc.shape?.pts && P.spawnConvex) {
      const n = pc.shape.n || (pc.shape.pts.length / 3) | 0;
      const pts = new Float32Array(n * 3);
      for (let i = 0; i < n * 3; i++) pts[i] = pc.shape.pts[i] * k;
      const color = pc.color;
      P.remove(pc);
      np = P.spawnConvex({ points: pts, pos, quat, material: mat, static: isStatic, linvel: lv || undefined, color, structure: structure || undefined });
    }
    if (np) {
      if (lv && np.body && !np.static) setLin(np.body, lv);
      if (structure) { if (np.static && !structure.pieces.has(np)) structure.pieces.add(np), np.structure = structure; P.finalizeStructure?.(structure); }
      np.thrower = ctx.owner;
    }
    burst(g, 'magicSparkle', pos, 0.4 + 0.3 * k, null, _col.set('#ffd24a'));
    burst(g, 'dustPuff', pos, 0.3 + 0.3 * k);
    g.audio?.play?.('magic_generic', pos, { volume: 0.7, pitch: k > 1 ? 0.6 : 1.6 });
    g.audio?.play?.(k > 1 ? 'stone_hit' : 'ui_click', pos, { volume: 0.5, pitch: k > 1 ? 0.6 : 1.8 });
  },
  model: makeModel((b) => {
    b.paint('#6a4a2a', 0, 0.2).grip({ length: 0.09, r: 0.014, z: 0.03 });
    b.paint('#e8c040', 0.05, 0.5);
    for (let i = 0; i < 3; i++) b.box(0.022, 0.005, 0.1, [0, i * 0.0055, -0.04 - i * 0.07]);   // folding segments
    b.paint('#9a7a2a', 0, 0.9);
    for (let i = 0; i < 3; i++) b.cyl(0.006, 0.006, 0.014, [0, i * 0.0055, -0.09 - i * 0.07 + 0.005], [0, 0, Math.PI / 2], 8);  // hinges
    b.paint('#2a2010', 0, 0.2);
    for (let i = 0; i < 14; i++) b.box(i % 2 ? 0.006 : 0.012, 0.0015, 0.0015, [-0.005 + (i % 2 ? 0.003 : 0), 0.0035 + ((i / 5) | 0) * 0.0055, -0.0 - i * 0.015]);
    b.paint('#ffd24a', 0.9, 0.5).box(0.024, 0.006, 0.004, [0, 0.011, -0.215]);               // glowing tip
  }),
};

// ===================================================================================== sky_reel
// Flick > 1.4 m/s while holding the trigger, dominant axis in head space (right/left/down/up). Desktop: flick the mouse
// while holding LMB; a tap (no flick) = next sky on both platforms. One action per press (12 mana, 2 s cooldown).
// Rain (40 s, one storm for the whole world): 4x/s worldFX.wet + fire.extinguish at points around the caster (28 m),
// rain streak particles 3-9 m around the head (never within 0.5 m of the eyes). Up: rain stops (also others' rain),
// the sky clears from 'storm' to 'day', and worldFX.wind becomes aim-flat x 6 m/s (fire spread follows it).
const MOODS = ['day', 'dusk', 'night', 'storm', 'ember', 'crimson'];
const MOOD_JA = { day: '昼', dusk: '黄昏', night: '夜', storm: '嵐', ember: '燠', crimson: '紅' };
const REEL = { flick: 1.4, rainLife: 40, rainR: 28, windLife: 25 };
const RAIN_P = { vel: new THREE.Vector3(0, -14, 0), stretch: 6, size: [0.02, 0.035], life: [0.5, 0.8], gravity: 0, color: '#a8c8ff', alpha: 0.6 };
const WIND_P = { vel: new THREE.Vector3(), stretch: 4, size: [0.03, 0.05], life: [0.6, 1.0], gravity: 0, color: '#e0ecff', alpha: 0.35 };
const _hr = new THREE.Vector3(), _hf = new THREE.Vector3();
function reelAct(ctx, op) {
  const st = ctx.state, g = ctx.game;
  st.armed = false;
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  const cur = Math.max(0, MOODS.indexOf(g.sky?.mood || 'day'));
  const m = op === 'next' ? MOODS[(cur + 1) % MOODS.length] : op === 'prev' ? MOODS[(cur + MOODS.length - 1) % MOODS.length] : null;
  _d.copy(ctx.hand.aimDir); _d.y = 0; if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1); _d.normalize();
  headOf(ctx, _p);
  ctx.cast(_p, _d, 1, { op, m });
  ctx.haptic(0.6, 60);
  kickReel(ctx);
}
function kickReel(ctx) { ctx.state.spin = 1; }
const skyReel = {
  id: 'sky_reel',
  costMode: 'cast',
  desktopPitch: -0.6,
  equip(ctx) { ctx.state.armed = false; ctx.state.spin = 0; ctx.state.rot = 0; ctx.game.audio?.prewarm?.(['gust', 'splash']); },
  unequip(ctx) { ctx.state.armed = false; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.armed = false; },
  press(ctx) { ctx.state.armed = true; ctx.sound('ui_click', ctx.hand.pos, { volume: 0.4, pitch: 0.8 }); },
  hold(ctx) {
    const st = ctx.state; if (!st.armed) return;
    const v = ctx.hand.vel, g = ctx.game;
    if (!v) return;
    const hf = g.rig?.headForward;
    _hf.set(hf ? hf.x : ctx.hand.aimDir.x, 0, hf ? hf.z : ctx.hand.aimDir.z);
    if (_hf.lengthSq() < 1e-4) _hf.set(0, 0, -1);
    _hf.normalize();
    _hr.crossVectors(_hf, _UP);                  // head right
    const vx = v.dot(_hr), vy = v.y;
    st.charge = Math.min(1, Math.max(Math.abs(vx), Math.abs(vy)) / REEL.flick);
    if (Math.abs(vx) < REEL.flick && Math.abs(vy) < REEL.flick) return;
    reelAct(ctx, Math.abs(vx) >= Math.abs(vy) ? (vx > 0 ? 'next' : 'prev') : (vy < 0 ? 'rain' : 'clear'));
  },
  release(ctx) {
    const st = ctx.state; st.charge = 0;
    if (!st.armed) return;
    st.armed = false;
    if (ctx.cancelled) return;
    reelAct(ctx, 'next');                         // tap fallback
  },
  update(ctx, dt) {
    const st = ctx.state;
    st.spin = Math.max(0, (st.spin || 0) - dt * 0.8);
    if (st.spin > 0 && ctx.local) {
      gripTip(ctx, _a);
      _col.set('#8fb4ff');
      glow(ctx, _a, 0.05 + 0.05 * st.spin, _col, st.spin, 0.5);
    }
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, x = pl.extra || {}, ars = arsenalOf(g);
    const sky = g.sky;
    if ((x.op === 'next' || x.op === 'prev') && x.m && MOODS.includes(x.m)) {
      sky?.setMood?.(x.m, 4);
      if (ctx.local) g.ui?.toast?.(`空模様: ${MOOD_JA[x.m]}`, 1.5);
      g.audio?.play?.('gust', pl.origin, { volume: 0.5, pitch: 0.7 });
      g.audio?.play?.('magic_generic', pl.origin, { volume: 0.5, pitch: x.op === 'next' ? 1.2 : 0.8 });
      _p.copy(pl.origin); _p.y += 4;
      burst(g, 'smokeRing', _p, 1.2, _UP, _col.set('#dfe8ff'));
    } else if (x.op === 'rain' && ars) {
      ars.entities.clear('sky_reel:rain');
      _p.copy(pl.origin); _p.y += 5;
      burst(g, 'smokePlume', _p, 1.0, _UP, _col.set('#9aa6bc'));
      g.audio?.play?.('splash', pl.origin, { volume: 0.6, pitch: 0.6 });
      if (ctx.local) g.ui?.toast?.('雨よ、降れ', 1.5);
      ars.entities.spawn(ctx, {
        key: 'sky_reel:rain', cap: 1, life: REEL.rainLife, pos: pl.origin, data: { n: 0, acc: 0, seed: (pl.origin.x * 7 + pl.origin.z * 13) | 0 },
        update(e, dt) {
          const d = e.data, gg = e.ctx.game, o = e.owner;
          if (o && o.position) e.pos.copy(o.position);
          d.acc += dt;
          while (d.acc >= 0.25) {
            d.acc -= 0.25; d.n++;
            const a = hash01(d.seed, d.n) * TAU, r = Math.sqrt(hash01(d.seed + 1, d.n)) * REEL.rainR;
            _c.set(e.pos.x + Math.cos(a) * r, e.pos.y, e.pos.z + Math.sin(a) * r);
            gg.worldFX?.wet?.(_c, 6, o);
            gg.fire?.extinguish?.(_c, 6);
          }
          // streaks around the local viewer (3-9 m away, from above)
          const head = gg.rig?.head;
          if (head && gg.particles?.emit) {
            for (let i = 0; i < 3; i++) {
              const a = Math.random() * TAU, r = 3 + Math.random() * 6;
              _c.set(head.x + Math.cos(a) * r, head.y + 4 + Math.random() * 3, head.z + Math.sin(a) * r);
              RAIN_P.vel.set(gg.worldFX?.wind?.x * 0.3 || 0, -14, gg.worldFX?.wind?.z * 0.3 || 0);
              gg.particles.emit('water', _c, 1, RAIN_P);
            }
          }
          return true;
        },
      });
    } else if (x.op === 'clear') {
      ars?.entities.clear('sky_reel:rain');
      if (sky?.mood === 'storm') sky.setMood?.('day', 4);
      const wf = g.worldFX;
      if (wf?.wind && ars) {
        // the gust is temporary: a timed entity remembers the wind from before the first gust and restores it when
        // it ends (expiry, mode change / arsenal clear, eviction). A repeated gust extends the same entity.
        const prev = ars.entities.find('sky_reel:wind');
        if (prev) prev.life = prev.age + REEL.windLife;
        else {
          ars.entities.spawn(ctx, {
            key: 'sky_reel:wind', cap: 1, life: REEL.windLife, pos: pl.origin, data: { base: wf.wind.clone() },
            end(e) { wf.wind.copy(e.data.base); },
          });
        }
        wf.wind.set(pl.dir.x * 6, 0, pl.dir.z * 6);
      }
      if (ctx.local) g.ui?.toast?.('晴れよ、風よ', 1.5);
      g.audio?.play?.('gust', pl.origin, { volume: 0.8, pitch: 1.1 });
      WIND_P.vel.set(pl.dir.x * 9, 0, pl.dir.z * 9);
      for (let i = 0; i < 12; i++) {
        const a = (i / 12) * TAU, r = 2.5 + (i % 3) * 1.5;
        _c.set(pl.origin.x + Math.cos(a) * r, pl.origin.y - 0.5 + (i % 4) * 0.5, pl.origin.z + Math.sin(a) * r);
        g.particles?.emit?.('mist', _c, 1, WIND_P);
      }
    }
  },
  model: makeModel((b) => {
    b.paint('#4a3a2a', 0, 0.3).grip({ length: 0.1, r: 0.015, z: 0.03 });
    b.paint('#c8a060', 0.05, 0.9).rod([0, 0, -0.02], [0, 0.04, -0.06], 0.006, 0.006, 6);       // arm
    b.rod([-0.035, 0.04, -0.06], [0.035, 0.04, -0.06], 0.005, 0.005, 6);                       // axle (X)
    b.paint('#8fb4ff', 0.3, 0.4);
    for (let i = 0; i < 6; i++) {                                                              // paper vanes
      const a = i / 6 * TAU;
      b.box(0.05, 0.002, 0.045, [0, 0.04 + Math.sin(a) * 0.03, -0.06 + Math.cos(a) * 0.03], [a, 0, 0]);
    }
    b.paint('#ffe8a0', 0.6, 0.6).torus(0.055, 0.003, [0.026, 0.04, -0.06], [0, Math.PI / 2, 0], TAU, 20, 4);
    b.torus(0.055, 0.003, [-0.026, 0.04, -0.06], [0, Math.PI / 2, 0], TAU, 20, 4);
  }),
};

// ===================================================================================== calm_clock
// Sphere r 4.5 m, 6 s, one per caster. Dynamic pieces inside (max 48) and projectiles (max 16) are stilled: velocity
// banked, zeroed every frame, gravity off. Hostile actors inside get status.frozen refreshed (authority only; never the
// local player of another peer for more than the refresh). On end every piece gets its banked velocity (cap 40 m/s)
// and gravity back; projectiles resume with their banked velocity. Deviations: distance (spec stick) follows pushing /
// pulling the hand (VR) and is the aim hit or 10 m on desktop; pieces are scanned at 10 Hz, stilled every frame.
const CALM = { r: 4.5, life: 6, maxD: 25, d: 10, maxP: 48, maxProj: 16, cap: 40 };
const CALM_HELD = { calm: true };
const CALM_END = { end: 1 };
const _cTeal = new THREE.Color('#7fd8c8');
let _calmE = null;
function calmPcCb(pc, dist) {
  const d = _calmE.data;
  if (d.pcs.length >= CALM.maxP || pc.static || !pieceAlive(pc) || pc.heldBy || pc.combatant || pc.fading) return;
  if (dist > CALM.r) return;
  pc.heldBy = CALM_HELD;
  d.pcs.push(pc);
  d.bank.push(new THREE.Vector3());
  try { pc.body.setGravityScale(0, true); } catch (err) { /* */ }
}
function calmPoint(ctx, out) {
  const st = ctx.state;
  if (tracked(ctx)) st.d = clamp(st.d0 + (headDistanceOf(ctx) - st.h0) * 25, 2, CALM.maxD);
  const s = aimSurface(ctx, Math.min(CALM.maxD, st.d));
  if (s) return out.copy(s.point).addScaledVector(s.normal, 1.0);
  return out.copy(ctx.hand.aimPos).addScaledVector(ctx.hand.aimDir, st.d);
}
function drawShell(ctx, c, r, a, t) {
  circle(ctx, c, r, 0, _cTeal, a, 0.03, 28, t * 0.2);
  circle(ctx, c, r, 1, _cTeal, a * 0.7, 0.025, 28, 0);
  circle(ctx, c, r, 2, _cTeal, a * 0.7, 0.025, 28, 0);
}
function calmEnd(e) {
  const d = e.data, g = e.ctx.game;
  for (let i = 0; i < d.pcs.length; i++) {
    const pc = d.pcs[i];
    if (pc.heldBy === CALM_HELD) pc.heldBy = null;
    if (!pieceAlive(pc)) continue;
    if (pc.static && pc.rubble) g.pieces?.makeDynamic?.(pc, null, null, { immediate: true });
    if (pc.static) continue;
    try {
      pc.body.setGravityScale(1, true);
      _v.copy(d.bank[i]); if (_v.length() > CALM.cap) _v.setLength(CALM.cap);
      setLin(pc.body, _v);
      if (_v.lengthSq() > 4) pc.thrower = e.owner;
    } catch (err) { /* body gone */ }
  }
  for (let i = 0; i < d.prj.length; i++) {
    const p = d.prj[i];
    if (p.alive && p.data !== undefined) { p.vel.copy(d.pbank[i]); }
  }
  d.pcs.length = 0; d.prj.length = 0;
  g.audio?.play?.('magic_generic', e.pos, { volume: 0.8, pitch: 0.55 });
  g.audio?.play?.('whoosh', e.pos, { volume: 0.7, pitch: 0.8 });
  g.vfx?.ring?.(e.pos, _UP, { color: '#7fd8c8', radius: CALM.r, life: 0.4, width: 0.15 });
  burst(g, 'swirl', e.pos, 1.0, null, _cTeal);
}
const calmClock = {
  id: 'calm_clock',
  costMode: 'cast',
  desktopPitch: -0.5,
  equip(ctx) { ctx.state.placing = false; ctx.state.P = new THREE.Vector3(); ctx.game.audio?.prewarm?.(['magic_generic', 'whoosh']); },
  unequip(ctx) { ctx.state.placing = false; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.placing = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state, ars = arsenalOf(ctx.game);
    st.placing = false;
    if (ars?.entities.find('calm_clock', ctx.owner)) {         // tap again: end early
      ctx.cast(ctx.hand.pos, ctx.hand.aimDir, 1, CALM_END);
      ctx.haptic(0.4, 30);
      return;
    }
    st.placing = true;
    st.d = st.d0 = CALM.d; st.h0 = tracked(ctx) ? headDistanceOf(ctx) : 0;
    ctx.sound('ui_click', ctx.hand.pos, { volume: 0.4, pitch: 0.7 });
  },
  hold(ctx) {
    const st = ctx.state; if (!st.placing) return;
    calmPoint(ctx, st.P);
    st.charge = Math.min(1, ctx.t / 0.6);
    if (ctx.local) {
      drawShell(ctx, st.P, CALM.r, 0.35, ctx.game.time.now);
      glow(ctx, st.P, 0.2, _cTeal, 0.6, 0.5);
      hapticPulse(ctx, 'tick', 0.5, 0.12, 10);
      if (ready(ctx, 'tickS', 0.5)) ctx.sound('ui_hover', ctx.hand.pos, { volume: 0.25, pitch: 1.6 });
    }
  },
  release(ctx) {
    const st = ctx.state;
    if (!st.placing) return;
    st.placing = false; st.charge = 0;
    if (ctx.cancelled) return;
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    ctx.cast(st.P, ctx.hand.aimDir, 1, null);
    ctx.haptic(0.7, 60);
  },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    if (pl.extra?.end) { ars.entities.clear('calm_clock', ctx.owner); return; }
    ars.entities.spawn(ctx, {
      key: 'calm_clock', cap: 1, life: CALM.life, pos: pl.origin,
      data: { pcs: [], bank: [], prj: [], pbank: [], page: [], scan: 0, cscan: 0 },
      update(e, dt) {
        const d = e.data, gg = e.ctx.game, c = e.pos;
        if (e.owner && e.owner.alive === false) return false;
        d.scan -= dt;
        if (d.scan <= 0) {
          d.scan = 0.1;
          if (gg.pieces?.forEachInSphere) { _calmE = e; gg.pieces.forEachInSphere(c, CALM.r, calmPcCb); _calmE = null; }
          const list = gg.projectiles?.list;
          if (list) {
            for (let i = 0; i < list.length && d.prj.length < CALM.maxProj; i++) {
              const p = list[i];
              if (!p.alive || p.pos.distanceToSquared(c) > CALM.r * CALM.r || d.prj.includes(p)) continue;
              d.prj.push(p); d.pbank.push(p.vel.clone()); d.page.push(p.age || 0);
            }
          }
        }
        // still pieces: bank + zero
        for (let i = d.pcs.length - 1; i >= 0; i--) {
          const pc = d.pcs[i];
          if (!pieceAlive(pc) || pc.heldBy !== CALM_HELD) {
            if (pc.heldBy === CALM_HELD) pc.heldBy = null;
            d.pcs.splice(i, 1); d.bank.splice(i, 1); continue;
          }
          if (pc.static) continue;
          const lv = pc.body.linvel();
          d.bank[i].x += lv.x; d.bank[i].y += lv.y; d.bank[i].z += lv.z;
          zeroVel(pc.body);
          if (i < 16) glow(e.ctx, pc.position, Math.min(0.5, (pc.radius || 0.3) * 0.6), _cTeal, 0.25, 0.1);
        }
        for (let i = d.prj.length - 1; i >= 0; i--) {
          const p = d.prj[i];
          if (!p.alive) { d.prj.splice(i, 1); d.pbank.splice(i, 1); d.page.splice(i, 1); continue; }
          p.vel.set(0, 0, 0);
          if (typeof p.age === 'number') p.age = d.page[i];
        }
        // hostile actors: refresh frozen (authority only)
        d.cscan -= dt;
        if (d.cscan <= 0 && e.ctx.authority !== false) {
          d.cscan = 0.25;
          forEachCombatant(e.ctx, c, CALM.r, (cb) => { if (cb.status && cb !== gg.player) cb.status.frozen = Math.max(cb.status.frozen || 0, 0.4); });
        }
        // shell + motes
        const k = 1 - e.age / e.life;
        drawShell(e.ctx, c, CALM.r, 0.25 + 0.2 * k, 0);
        glow(e.ctx, c, 0.15, _cTeal, 0.5, 0.5);
        return true;
      },
      end: calmEnd,
    });
    g.vfx?.ring?.(pl.origin, _UP, { color: '#7fd8c8', radius: CALM.r, life: 0.5, width: 0.1 });
    g.audio?.play?.('freeze', pl.origin, { volume: 0.6, pitch: 1.4 });
    burst(g, 'magicSparkle', pl.origin, 1.2, null, _cTeal);
  },
  model: makeModel((b) => {
    b.paint('#2a3a38', 0, 0.3).grip({ length: 0.1, r: 0.015, z: 0.03 });
    b.paint('#b89a5a', 0.05, 0.9).cyl(0.034, 0.034, 0.008, [0, 0.0, -0.06], null, 16);        // bottom plate
    b.cyl(0.034, 0.034, 0.008, [0, 0.1, -0.06], null, 16);                                      // top plate
    for (let i = 0; i < 3; i++) { const a = i / 3 * TAU; b.rod([Math.cos(a) * 0.03, 0, -0.06 + Math.sin(a) * 0.03], [Math.cos(a) * 0.03, 0.1, -0.06 + Math.sin(a) * 0.03], 0.003, 0.003, 5); }
    b.paint('#bff0e8', 0.35, 0.9).lathe([[0.001, 0.004], [0.024, 0.008], [0.026, 0.03], [0.005, 0.05], [0.026, 0.07], [0.024, 0.092], [0.001, 0.096]], [0, 0, -0.06]);  // glass
    b.paint('#ffe0a0', 0.6, 0.3).cone(0.018, 0.02, [0, 0.016, -0.06], null, 10);               // sand below
    b.cone(0.016, 0.018, [0, 0.074, -0.06], [Math.PI, 0, 0], 10);                              // sand above (hanging still)
    b.paint('#7fd8c8', 0.8, 0.5).rod([0, -0.002, -0.02], [0, 0.0, -0.04], 0.006, 0.006, 6);
  }),
};

export default [scrapMagnet, bondThread, midairPin, measureRule, skyReel, calmClock];
