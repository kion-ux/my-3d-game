// Blade weapons: twin_fang_daggers gale_sabre prairie_fire_blade light_needle_rapier
//                mountain_breaker_greatsword thousand_slice_cleaver glass_tachi
import * as THREE from 'three';
import {
  melee, makeModel, kit, desktop, ready, lock, locked, startSwing, swinging, animStep, heldPose, show, gripPoint,
  forEachCombatant, forEachInCone, forEachAlongSegment, hurt, burst, still, hitStop, handGap,
} from '../lib/index.js';

const _p = new THREE.Vector3(), _d = new THREE.Vector3(), _n = new THREE.Vector3(), _a = new THREE.Vector3(), _b = new THREE.Vector3();
const _f = new THREE.Vector3(), _r = new THREE.Vector3(), _c = new THREE.Vector3();
const _plane = new THREE.Plane();
const UP = new THREE.Vector3(0, 1, 0);
const _eo = { dir: new THREE.Vector3(), spread: 0.6, size: [0.06, 0.12], color: '#ff9a40', speed: 0.5 };

/** Horizontal forward of the caster (local: view; others: aim). Writes out. */
function fwdOf(ctx, out) {
  if (ctx.local && ctx.game.rig && ctx.game.rig.headForward) out.copy(ctx.game.rig.headForward);
  else if (ctx.hand) out.copy(ctx.hand.aimDir); else out.set(0, 0, -1);
  out.y = 0; if (out.lengthSq() < 1e-4) out.set(0, 0, -1);
  return out.normalize();
}
/** Unit blade axis (grip -Z) in world space. */
function axisOf(ctx, out) { return out.set(0, 0, -1).applyQuaternion(ctx.hand.quat); }
const swingOk = (ctx) => !desktop(ctx) || swinging(ctx);
function groundY(g, x, z) { const t = g.terrain; return t && t.inside(x, z) ? t.heightAt(x, z) : -1e9; }

// ===================================================================================== twin_fang_daggers
// Deviations: combo is shared per owner (both hands); the X-cut is two vertical-ish crossed planes in front of the
// player (diagonals), damage to combatants is done by hurt() within 1 m of either plane (cutWorld is world-only).
// Desktop: hold LMB 0.5 s with combo >= 2 and release = X-cut (no second hand). Combo bonus is +10 % per step.
const combos = new WeakMap();
function comboOf(ctx) {
  let r = combos.get(ctx.owner);
  if (!r) { r = { n: 0, t: 0, xl: 0, tl: 0, tr: 0, sl: 0, sr: 0, vl: new THREE.Vector3(), vr: new THREE.Vector3(), pl: new THREE.Vector3(), pr: new THREE.Vector3() }; combos.set(ctx.owner, r); }
  const now = ctx.game.time.now;
  if (r.n > 0 && now - r.t > 1.2) r.n = 0;
  return r;
}
const X_EXTRA = { x: 1, n2: [0, 0, 0] };
function fireX(ctx, r, centre, fwd) {
  const combo = r.n; r.n = 0; r.xl = ctx.game.time.now + 1.5;
  _r.crossVectors(fwd, UP).normalize();
  _a.copy(UP).add(_r).normalize(); _n.crossVectors(fwd, _a).normalize();
  _b.copy(UP).sub(_r).normalize(); _d.crossVectors(fwd, _b).normalize();
  X_EXTRA.n2[0] = _d.x; X_EXTRA.n2[1] = _d.y; X_EXTRA.n2[2] = _d.z;
  ctx.haptic(1, 120);
  ctx.cast(centre, _n, combo, X_EXTRA);
}
const fang = {
  id: 'twin_fang_daggers',
  offhandModel: true,          // paired daggers: the locked off hand holds the second one (HandView)
  ...melee({
    base: 0.04, reach: 0.34, radius: 0.09, damage: 7, dmgType: 'cut', minSpeed: 2.2, kDiv: 3, shove: 0.8, pieceDv: 3, pieceRadius: 0.3,
    cut: { speed: 3, radius: 0.9, pushApart: 0.6, lockout: 0.3 }, perTarget: 0.25, color: '#9be0c0', arcDuration: 0.16,
    onHit(ctx, c, p, k) {
      const r = comboOf(ctx);
      if (r.n > 0) hurt(ctx, c, 7 * k * 0.1 * r.n, 'cut', p, _d.copy(ctx.state.sw.vel).normalize());
      r.n = Math.min(8, r.n + 1); r.t = ctx.game.time.now;
      ctx.state.charge = r.n / 8;
      ctx.haptic(Math.min(1, 0.3 + r.n * 0.1), 30);
      burst(ctx.game, 'magicSparkle', p, 0.2 + r.n * 0.04, null, '#9be0c0');
      ctx.game.audio?.play?.('slash', p, { volume: 0.4, pitch: 0.9 + r.n * 0.08 });
    },
    onRelease(ctx) {
      if (!desktop(ctx) || ctx.cancelled || ctx.t < 0.5) return;
      const r = comboOf(ctx);
      if (r.n < 2 || ctx.game.time.now < r.xl) return;
      startSwing(ctx, 'slash', 0.2);
      fwdOf(ctx, _f); _c.copy(ctx.game.rig.head).addScaledVector(_f, 1.6); _c.y = ctx.game.rig.head.y - 0.2;
      fireX(ctx, r, _c, _f);
    },
    onUpdate(ctx) {
      const r = comboOf(ctx), now = ctx.game.time.now, left = ctx.side === 'left';
      if (!ctx.state.sw) return;
      if (r.n === 0) ctx.state.charge = 0;
      if (desktop(ctx)) return;
      const h = ctx.hand;
      if (left) { r.tl = now; r.vl.copy(h.vel); r.pl.copy(h.pos); r.sl = h.vel.length(); }
      else { r.tr = now; r.vr.copy(h.vel); r.pr.copy(h.pos); r.sr = h.vel.length(); }
      if (now < r.xl || Math.abs(r.tl - r.tr) > 0.15 || r.sl < 3 || r.sr < 3) return;
      if (now - Math.min(r.tl, r.tr) > 0.05) return;
      _a.subVectors(r.pr, r.pl);                                  // left -> right
      const gap = _a.length(); if (gap < 0.05) return;
      _b.subVectors(r.vr, r.vl);
      if (_b.dot(_a) / gap < 3) return;                            // hands moving apart
      fwdOf(ctx, _f);
      _c.addVectors(r.pl, r.pr).multiplyScalar(0.5).addScaledVector(_f, 0.9);
      fireX(ctx, r, _c, _f);
    },
    onExecute(ctx, pl) {
      if (!pl.extra?.x) return;
      const g = ctx.game, combo = pl.power, n2 = pl.extra.n2, dmg = 12 + 3 * combo;
      _f.crossVectors(pl.dir, _a.set(n2[0], n2[1], n2[2])).normalize();     // forward (shared by both planes)
      for (let i = 0; i < 2; i++) {
        _n.set(i ? n2[0] : pl.dir.x, i ? n2[1] : pl.dir.y, i ? n2[2] : pl.dir.z);
        _plane.setFromNormalAndCoplanarPoint(_n, pl.origin);
        kit.cutWorld(g, _plane, pl.origin, 1.8, { owner: ctx.owner, pushApart: 2 });
        g.vfx?.ring?.(pl.origin, _f, { color: 0x9be0c0, radius: 1.5, life: 0.3, width: 0.08 });
        const p0 = pl.origin;
        forEachCombatant(ctx, p0, 1.8, (c, p) => {
          if (Math.abs(_plane.distanceToPoint(p)) < 0.8) { hurt(ctx, c, dmg * 0.5, 'cut', p, _f); }
        });
      }
      burst(g, 'magicSparkle', pl.origin, 1.2, null, '#9be0c0');
      g.vfx?.flash?.(pl.origin, 0x9be0c0, 1.5, 0.2);
      g.audio?.play?.('slash', pl.origin, { volume: 1, pitch: 1.3 });
      g.audio?.play?.('magic_generic', pl.origin, { volume: 0.5, pitch: 1.8 });
    },
  }),
  model: makeModel((b) => {
    b.paint('#2e5a48', 0, 0.2).grip({ length: 0.12, r: 0.014, z: 0.02, wrap: '#e8e0c8', bands: 5 });
    b.paint('#9be0c0', 0.3, 0.9).torus(0.022, 0.005, [0, 0, 0.085], null, Math.PI * 2, 14, 5);
    b.paint('#bfae80', 0, 0.8).box(0.05, 0.012, 0.012, [0, 0, -0.045]);
    b.paint('#e8f4ee', 0, 1).blade({ length: 0.32, width: 0.048, thick: 0.006, start: -0.05, curve: 0.01, tip: 0.1, edge: '#7fffc0', edgeGlow: 0.9, edgeFrac: 0.3 });
  }),
};

// ===================================================================================== gale_sabre
// Deviations: wave radius 3 / 4 m/s (spec 8 m / 260 ÷ 100 scaled down), cone damage 5 via hurt on every swing wave.
const WAVE = { wave: 1 };
const sabre = {
  id: 'gale_sabre',
  ...melee({
    base: 0.1, reach: 0.95, radius: 0.07, damage: 13, dmgType: 'cut', minSpeed: 2.5, kDiv: 3, shove: 1.5, pieceDv: 5,
    cut: { speed: 3.2, radius: 1.6, pushApart: 1.2, lockout: 0.3 }, swingSound: 'gust', color: '#bff0dc',
    onUpdate(ctx) {
      const sw = ctx.state.sw;
      if (!sw || !sw.active || !swingOk(ctx)) return;
      const v = sw.vel.length();
      if (v < 2.5 || !ready(ctx, 'wave', 0.45)) return;
      _d.copy(sw.vel).divideScalar(v);
      ctx.haptic(0.4, 30);
      ctx.cast(sw.tip, _d, Math.min(v, 12), WAVE);
    },
    onExecute(ctx, pl) {
      if (!pl.extra?.wave) return;
      const g = ctx.game, v = pl.power;
      _d.copy(pl.dir);
      g.worldFX?.impulse?.(pl.origin, 3, 2 + 0.35 * v, { dir: _d, coneCos: 0.8, owner: ctx.owner, damage: 0 });
      g.projectiles?.deflect?.(pl.origin, 1.5, _d, 1, ctx.owner);
      forEachInCone(ctx, pl.origin, _d, 3.5, 30, (c, p) => hurt(ctx, c, 5, 'impact', p, _d));
      g.vfx?.ring?.(pl.origin, _d, { color: 0xbff0dc, radius: 1.2, life: 0.3, width: 0.1 });
      burst(g, 'dustPuff', pl.origin, 0.5, _d);
      g.audio?.play?.('gust', pl.origin, { volume: 0.5, pitch: 1.2 });
    },
  }),
  model: makeModel((b) => {
    b.paint('#2f4a42', 0, 0.2).grip({ length: 0.2, r: 0.016, z: 0.04, wrap: '#d8f0e4', bands: 6 });
    b.paint('#a8d8c4', 0.1, 0.9).torus(0.05, 0.007, [0, -0.03, -0.02], [0, Math.PI / 2, 0], Math.PI, 12, 5);   // half-torus knuckle-bow
    b.paint('#c8b078', 0, 0.8).box(0.1, 0.012, 0.014, [0, 0, -0.07]);
    b.paint('#7fe0b0', 0.3, 0.5).cone(0.012, 0.09, [0, -0.1, 0.1], [Math.PI, 0, 0], 6);                          // tassel
    b.paint('#e0f8ec', 0, 1).blade({ length: 0.9, width: 0.028, thick: 0.005, start: -0.08, curve: 0.07, tip: 0.1, edge: '#ffffff', edgeGlow: 0.5, edgeFrac: 0.25 });
  }),
};

// ===================================================================================== prairie_fire_blade
// Deviations: stoke (hold still 0.8 s, 5 s window, 6 s lockout) -> next swing: heat cast 3 m + 5 orb embers fanned
// along the swing (shot locally, auto-broadcast). Ground drag ignites every 0.5 m via a replicated cast.
const FIRE_EXTRA = { ig: 1 }, HEAT_EXTRA = { heat: 1 };
const fireBlade = {
  id: 'prairie_fire_blade',
  ...melee({
    base: 0.1, reach: 0.9, radius: 0.07, damage: 12, dmgType: 'fire', minSpeed: 3, kDiv: 3, shove: 1.2, pieceDv: 4,
    cut: { speed: 3, radius: 1.5, pushApart: 0.8, lockout: 0.3 }, swingSound: 'whoosh', color: '#ff8a3c',
    onHit(ctx, c, p, k) {
      if (ctx.authority !== false || c === ctx.game.player) if (c.status) { c.status.burn = Math.max(c.status.burn || 0, 3); c.status.burnSource = ctx.owner; }
      burst(ctx.game, 'fireHit', p, 0.4, null, '#ff8a3c');
    },
    onPiece(ctx, piece, p) { ctx.game.pieces?.heatSphere?.(p, 1.5, 0.6); burst(ctx.game, 'emberShower', p, 0.4); },
    onHold(ctx, dt) {
      const st = ctx.state;
      if (locked(ctx, 'stoke') || st.stokeUntil > ctx.game.time.now) return;
      const calm = desktop(ctx) ? true : still(ctx, 0.4);
      st.hold = calm ? (st.hold || 0) + dt : 0;
      st.charge = Math.min(1, st.hold / 0.8);
      if (st.hold >= 0.8) {
        st.hold = 0; st.stokeUntil = ctx.game.time.now + 5; lock(ctx, 'stoke', 6);
        ctx.haptic(0.8, 80); ctx.sound('fire_loop', null, { volume: 0.5, pitch: 1.4 });
        gripPoint(ctx, 0, 0, -0.6, _p); burst(ctx.game, 'emberShower', _p, 0.8);
      }
    },
    onRelease(ctx) { ctx.state.hold = 0; if (!(ctx.state.stokeUntil > ctx.game.time.now)) ctx.state.charge = 0; },
    onSwing(ctx, info) {
      const st = ctx.state, g = ctx.game;
      if (!(st.stokeUntil > g.time.now)) return;
      st.stokeUntil = 0; st.charge = 0;
      _c.copy(st.sw.tip).addScaledVector(info.dir, 0.3);
      ctx.cast(_c, info.dir, 1, HEAT_EXTRA);
      for (let i = 0; i < 5; i++) {
        _d.copy(info.dir); _d.y += (i - 2) * 0.1; _d.x += (i - 2) * 0.05;
        kit.shootProjectile(ctx, { style: 'orb', origin: _c, dir: _d, speed: 20, radius: 0.1, size: 0.18, gravity: 0.35, damage: 8, dmgType: 'fire', color: '#ff8a3c', haloColor: '#ff5a10', emissive: 1, life: 2, status: { burn: 3 }, assist: 0, hitSound: 'explosion_small', onHit(p, hit) { if (hit.point) { p.owner && ctx.game.fire?.ignite?.(hit.point, 0.8, 0.6, p.owner); } return undefined; } });
      }
    },
    onUpdate(ctx, dt) {
      const sw = ctx.state.sw, st = ctx.state, g = ctx.game;
      if (!sw) return;
      if (!(st.stokeUntil > g.time.now) && !st.hold) st.charge = 0; else if (st.stokeUntil > g.time.now) st.charge = 1;
      // embers dripping from the edge
      if (ready(ctx, 'drip', st.stokeUntil > g.time.now ? 0.06 : 0.25) && g.particles?.emit) {
        gripPoint(ctx, 0, 0, -0.1 - Math.random() * 0.85, _p);
        g.particles.emit('ember', _p, 1, null);
      }
      // ground drag paints fire
      if (!sw.has) return;
      const gy = groundY(g, sw.tip.x, sw.tip.z);
      if (sw.tip.y - gy < 0.4 && sw.vel.length() > 1.5 && swingOk(ctx)) {
        if (!st.dragHas) { st.dragPrev = st.dragPrev || new THREE.Vector3(); st.dragPrev.copy(sw.tip); st.dragHas = true; }
        else if (st.dragPrev.distanceToSquared(sw.tip) > 0.25) {
          st.dragPrev.copy(sw.tip);
          _p.set(sw.tip.x, Math.max(gy, sw.tip.y - 0.1), sw.tip.z);
          ctx.cast(_p, UP, 1, FIRE_EXTRA);
        }
      } else st.dragHas = false;
    },
    onExecute(ctx, pl) {
      const g = ctx.game;
      if (pl.extra?.ig) { g.fire?.ignite?.(pl.origin, 0.8, 0.7, ctx.owner); burst(g, 'fireHit', pl.origin, 0.3); }
      else if (pl.extra?.heat) {
        g.worldFX?.heat?.(pl.origin, 3, 1, ctx.owner);
        burst(g, 'emberShower', pl.origin, 1);
        g.vfx?.flash?.(pl.origin, 0xff8a3c, 1.5, 0.2);
        g.audio?.play?.('fire_loop', pl.origin, { volume: 0.6, pitch: 1.2 });
      }
    },
  }),
  model: makeModel((b) => {
    b.paint('#2a2020', 0, 0.2).grip({ length: 0.22, r: 0.016, z: 0.04, wrap: '#8a3a20', bands: 6 });
    b.paint('#c89a3a', 0, 0.8).torus(0.045, 0.008, [0, 0, -0.085], [0, 0, 0], Math.PI, 12, 5);                    // brass crescent guard
    b.paint('#2a2a2e', 0, 0.4).blade({ length: 0.85, width: 0.045, thick: 0.01, start: -0.1, curve: 0.16, tip: 0.1, edge: '#ffb040', edgeGlow: 1, edgeFrac: 0.4 });
  }),
};

// ===================================================================================== light_needle_rapier
// Deviations: thrust is a replicated cast (raycast + segment sweep in execute, pierce 2), combo "landed" is counted
// on the executing side; the third landed thrust within 2 s fires the 14 m light lance (impulse 8 m/s).
const TH_EXTRA = { th: 1 };
function lunge(ctx, v) {
  if (!ready(ctx, 'lunge', 0.35)) return;
  ctx.origin(_p, 0.1);
  if (desktop(ctx)) _d.copy(ctx.game.rig.headForward); else axisOf(ctx, _d);
  ctx.haptic(0.6, 40);
  ctx.cast(_p, _d, v, TH_EXTRA);
}
const rapier = {
  id: 'light_needle_rapier',
  ...melee({
    base: 0.1, reach: 0.95, radius: 0.05, damage: 5, dmgType: 'cut', minSpeed: 3, kDiv: 3, shove: 0.5, pieceDv: 2, color: '#ffe08a',
    onPress(ctx) {
      if (!desktop(ctx)) return;
      startSwing(ctx, 'thrust', 0.2); lunge(ctx, 3.5); return false;
    },
    onUpdate(ctx) {
      if (desktop(ctx) || !ctx.hand) return;
      axisOf(ctx, _a);
      const along = ctx.hand.vel.dot(_a);
      if (along > 2.2) lunge(ctx, along);
    },
    onExecute(ctx, pl) {
      if (!pl.extra?.th) return;
      const g = ctx.game, st = ctx.state, v = pl.power;
      const reach = Math.min(6, 2.5 + 0.6 * v), dmg = 14 * Math.min(2.2, Math.max(0.5, v / 2.5));
      _b.copy(pl.origin).addScaledVector(pl.dir, reach);
      let hits = 0;
      forEachAlongSegment(ctx, pl.origin, _b, 0.15, (c, p) => {
        if (hits >= 2) return;
        hits++; hurt(ctx, c, dmg, 'cut', p, pl.dir);
        burst(g, 'shockHit', p, 0.4, pl.dir, '#ffe08a');
      });
      const hit = kit.raycast(g, pl.origin, pl.dir, reach, kit.Q.pieces, ctx.owner);
      if (hit && hit.owner && hit.owner.kind === 'piece') {
        hits++;
        g.pieces?.applyImpulseSphere?.(hit.point, 0.4, 7 * Math.min(1.6, v / 2.5), { dir: pl.dir, coneCos: -1, owner: ctx.owner, breakStatic: true });
        burst(g, 'stoneChips', hit.point, 0.4, pl.dir);
      }
      g.vfx?.beam?.(pl.origin, _b, { color: 0xffe08a, width: 0.015, life: 0.12 });
      g.audio?.play?.('arrow_hit', pl.origin, { volume: 0.5, pitch: 2 });
      const now = g.time.now;
      if (hits > 0) {
        if (!st.rapN || now - st.rapT > 2) st.rapN = 0;
        if (st.rapN === 0) st.rapT = now;
        st.rapN++; st.charge = st.rapN / 3;
        if (st.rapN >= 3) {
          st.rapN = 0; st.charge = 0;
          kit.beam(ctx, { origin: pl.origin, dir: pl.dir, range: 14, damage: 24, dmgType: 'cut', impulse: 8, color: '#ffe08a', width: 0.07, life: 0.25, branches: 0, sound: 'lightning', volume: 0.7 });
          g.vfx?.flash?.(pl.origin, 0xffe08a, 1, 0.15);
          ctx.haptic(1, 100);
        }
      } else if (now - (st.rapT || 0) > 2) { st.rapN = 0; st.charge = 0; }
    },
  }),
  model: makeModel((b) => {
    b.paint('#5a3a22', 0, 0.2).grip({ length: 0.14, r: 0.014, z: 0.03, wrap: '#f0e0b0', bands: 5 });
    b.paint('#e8c060', 0.2, 0.9).sphere(0.022, [0, 0, 0.1]);
    b.paint('#e8c060', 0.1, 0.9).torus(0.05, 0.005, [0, 0, -0.045], null, Math.PI * 1.6, 14, 5);
    b.torus(0.04, 0.005, [0, 0, -0.06], [0, Math.PI / 2, 0], Math.PI * 1.2, 12, 5);
    b.paint('#fff0c0', 0.5, 1).cone(0.009, 0.95, [0, 0, -0.55], [-Math.PI / 2, 0, 0], 8);
  }),
};

// ===================================================================================== mountain_breaker_greatsword
// Deviations: no model lag (heavy feel comes from the 0.8 damage cap without the second hand); the world-cut
// swing plane damage is the blade hit itself; chop trench is a vertical cut 9 m ahead along the caster's forward.
const greatsword = {
  id: 'mountain_breaker_greatsword',
  ...melee({
    base: 0.2, reach: 1.5, radius: 0.12, damage: 26, dmgType: 'cut', minSpeed: 2.2, kDiv: 2.5, shove: 3, pieceDv: 7, pieceRadius: 0.5,
    twoHand: { dist: 0.25, capWithout: 0.8 }, swingSound: 'whoosh', color: '#c2a878',
    cut: { speed: 2.2, radius: 3.4, pushApart: 3, lockout: 0.5 },
    slam: {
      speed: 3, at: 1, radius: 0.3, lockout: 1.5,
      onSlam(ctx, point, k) {
        const g = ctx.game;
        fwdOf(ctx, _f);
        _n.crossVectors(_f, UP).normalize();
        _c.copy(point).addScaledVector(_f, 4.5);
        _plane.setFromNormalAndCoplanarPoint(_n, _c);
        kit.cutWorld(g, _plane, _c, 4.5, { owner: ctx.owner, pushApart: 1.5, trenchDepth: 1.2, trenchWidth: 0.8 });
        forEachCombatant(ctx, _c, 5, (c, p) => {
          _a.subVectors(p, point);
          if (_a.dot(_f) > -0.5 && Math.abs(_plane.distanceToPoint(p)) < 1.2) hurt(ctx, c, 30, 'cut', p, _f);
        });
        g.worldFX?.impulse?.(point, 4, 9, { up: 0.6, owner: ctx.owner, damage: 0 });
        burst(g, 'dirtSpray', point, 1.2, UP); burst(g, 'stoneChips', point, 0.8);
        g.vfx?.ring?.(point, UP, { color: 0xc2a878, radius: 4, life: 0.45, width: 0.3 });
        g.audio?.play?.('hammer_hit', point, { volume: 1, pitch: 0.6 });
        g.audio?.play?.('earth_rumble', point, { volume: 0.9 });
      },
    },
    onHold(ctx) { ctx.state.charge = handGap(ctx) < 0.25 ? 1 : 0; },
  }),
  model: makeModel((b) => {
    b.paint('#4a3624', 0, 0.2).grip({ length: 0.42, r: 0.02, z: 0.2, wrap: '#2a2018', bands: 9 });
    b.paint('#8a8478', 0, 0.8).box(0.26, 0.03, 0.035, [0, 0, -0.04]);                       // bar guard
    b.paint('#a09880', 0.05, 0.6).box(0.12, 0.012, 0.8, [0, 0, -0.5]);                       // slab blade
    b.paint('#a09880', 0.05, 0.6).cone(0.084, 0.3, [0, 0, -1.05], [-Math.PI / 2, 0, Math.PI / 4], 4);   // tapered tip
    b.paint('#d8a040', 0.8, 0.5);
    for (const z of [-0.3, -0.5, -0.7]) b.box(0.05, 0.016, 0.04, [0, 0, z]);                // ochre rune inlay
  }),
};

// ===================================================================================== thousand_slice_cleaver
// Deviations: four planes are replicated cuts (cutWorld each, radius 2.4, push 1.2); combatants take 8 per plane
// they straddle. Ground chop scores four 3 m trenches 0.45 m apart. Trail lines replaced by sparkle/splinters.
const SLICE = { sl: 1 };
function slice4(ctx, point, k, info) {
  if (locked(ctx, 'chop') || info.speed < 3) return;
  const sw = ctx.state.sw;
  lock(ctx, 'chop', 0.7);
  _a.subVectors(sw.tip, sw.base).normalize();
  _n.crossVectors(_a, info.dir);
  if (_n.lengthSq() < 0.05) return;
  ctx.haptic(1, 90);
  ctx.cast(point, _n.normalize(), k, SLICE);
}
const cleaver = {
  id: 'thousand_slice_cleaver',
  ...melee({
    base: 0.05, reach: 0.5, radius: 0.1, damage: 20, dmgType: 'cut', minSpeed: 3, kDiv: 3, shove: 2, pieceDv: 3, color: '#b8c4cc',
    swingSound: 'whoosh',
    slam: {
      speed: 3, at: 1, radius: 0.25, lockout: 0.7,
      onSlam(ctx, point) {
        const g = ctx.game;
        fwdOf(ctx, _f);
        _r.crossVectors(_f, UP).normalize();
        for (let i = 0; i < 4; i++) {
          _c.copy(point).addScaledVector(_r, (i - 1.5) * 0.45).addScaledVector(_f, 1.5);
          _plane.setFromNormalAndCoplanarPoint(_r, _c);
          kit.cutWorld(g, _plane, _c, 1.5, { owner: ctx.owner, pushApart: 0.5, trenchDepth: 0.25, trenchWidth: 0.2 });
        }
        burst(g, 'dirtSpray', point, 0.8, UP); burst(g, 'stoneChips', point, 0.6);
        g.audio?.play?.('hammer_hit', point, { volume: 0.8, pitch: 0.9 });
      },
    },
    onHit(ctx, c, p, k, info) { slice4(ctx, p, k, info); },
    onPiece(ctx, piece, p, k, info) { slice4(ctx, p, k, info); },
    onExecute(ctx, pl) {
      if (!pl.extra?.sl) return;
      const g = ctx.game, n = pl.dir;
      for (let i = 0; i < 4; i++) {
        _c.copy(pl.origin).addScaledVector(n, (i - 1.5) * 0.45);
        _plane.setFromNormalAndCoplanarPoint(n, _c);
        kit.cutWorld(g, _plane, _c, 2.4, { owner: ctx.owner, pushApart: 1.2 });
        forEachCombatant(ctx, _c, 2.4, (c, p) => { if (Math.abs(_plane.distanceToPoint(p)) < (c.radius || 0.4) * 0.6) hurt(ctx, c, 8, 'cut', p, n); });
        g.vfx?.ring?.(_c, n, { color: 0xffffff, radius: 1.1, life: 0.25, width: 0.03 });
      }
      burst(g, 'woodSplinters', pl.origin, 0.8); burst(g, 'stoneChips', pl.origin, 0.5);
      g.audio?.play?.('wood_hit', pl.origin, { volume: 0.9, pitch: 0.7 });
      g.audio?.play?.('slash', pl.origin, { volume: 0.7, pitch: 0.7 });
    },
  }),
  model: makeModel((b) => {
    b.paint('#6a4a2a', 0, 0.2).grip({ length: 0.16, r: 0.02, z: 0.05, wrap: '#8a6a3a', bands: 3 });
    b.paint('#aab4bc', 0, 0.9).box(0.014, 0.18, 0.46, [0, 0.07, -0.3]);                       // fat rectangular blade
    b.paint('#f0f6fa', 0.2, 1).box(0.008, 0.012, 0.46, [0, -0.015, -0.3]);                    // bright ground edge
    b.paint('#2a2e32', 0, 0.5).cyl(0.03, 0.03, 0.02, [0, 0.12, -0.46], [0, 0, Math.PI / 2], 12);   // hanging hole ring
  }),
};

// ===================================================================================== glass_tachi
// Deviations: charges are per hand; blocking a hit does not cost a charge (no block hook). Regrowth scales the
// whole held model out of the hilt (0.35 -> 1) over 8 s. cooldown handled internally (costMode 'cast', no commit).
const GT_EXTRA = { gt: 1 };
const tachiBase = melee({
  base: 0.1, reach: 1.0, radius: 0.06, damage: 10, dmgType: 'cut', minSpeed: 2.5, kDiv: 3, shove: 0.8, pieceDv: 0, color: '#bfefff',
  swingSound: 'sword_swing',
  onSwing(ctx, info) {
    const st = ctx.state, g = ctx.game;
    if (st.broken || !ready(ctx, 'gt', 0.45)) return;
    if (st.charges === undefined) st.charges = 3;
    st.charges--; st.charge = st.charges / 3;
    const third = st.charges <= 0;
    _n.crossVectors(axisOf(ctx, _a), info.dir);
    if (_n.lengthSq() < 0.05) _n.copy(UP);
    _n.normalize();
    _c.copy(st.sw.tip).addScaledVector(info.dir, 1.5);
    ctx.haptic(third ? 1 : 0.6, third ? 120 : 50);
    ctx.cast(_c, _n, third ? 1 : 0, GT_EXTRA);
    if (third) {
      for (let i = 0; i < 8; i++) {
        _d.copy(info.dir).addScaledVector(_n, (i - 3.5) * 0.06);
        kit.shootProjectile(ctx, { style: 'shard', origin: st.sw.tip, dir: _d, speed: 45, radius: 0.06, size: 0.1, gravity: 0.1, damage: 5, dmgType: 'cut', pierce: 1, color: '#bfefff', emissive: 0.8, life: 1.2, assist: 0 });
      }
      burst(g, 'glassShards', st.sw.tip, 1.2, info.dir);
      ctx.sound('glass_break', st.sw.tip, { volume: 0.9 });
      st.broken = true; st.regrow = 8; st.charge = 0;
    }
  },
  onExecute(ctx, pl) {
    if (!pl.extra?.gt) return;
    const g = ctx.game;
    _plane.setFromNormalAndCoplanarPoint(pl.dir, pl.origin);
    kit.cutWorld(g, _plane, pl.origin, 2.5, { owner: ctx.owner, pushApart: 0.4, trenchDepth: 0.15 });
    forEachCombatant(ctx, pl.origin, 2.5, (c, p) => { if (Math.abs(_plane.distanceToPoint(p)) < 0.7) hurt(ctx, c, 24, 'cut', p, pl.dir); });
    g.vfx?.ring?.(pl.origin, pl.dir, { color: 0xbfefff, radius: 1.5, life: 0.3, width: 0.05 });
    burst(g, 'iceHit', pl.origin, 0.5, pl.dir, '#bfefff');
    g.audio?.play?.('glass_break', pl.origin, { volume: 0.5, pitch: 1.8 });
  },
});
const glassTachi = {
  id: 'glass_tachi',
  costMode: 'cast',
  ...tachiBase,
  equip(ctx) { tachiBase.equip(ctx); ctx.state.charges = 3; ctx.state.broken = false; ctx.state.regrow = 0; show(ctx, 1); },
  unequip(ctx) { show(ctx, 1); tachiBase.unequip(ctx); },
  update(ctx, dt) {
    const st = ctx.state;
    if (st.broken) {
      st.regrow -= dt;
      animStep(ctx, dt);
      if (ctx.spells?.fx && st.regrow > 0 && ready(ctx, 'frost', 0.25)) { gripPoint(ctx, 0, 0, -0.2 - 0.6 * (1 - st.regrow / 8), _p); burst(ctx.game, 'magicSparkle', _p, 0.15, null, '#dff8ff'); }
      show(ctx, 0.3 + 0.7 * Math.max(0, 1 - st.regrow / 8));
      heldPose(ctx, dt);
      if (st.regrow <= 0) { st.broken = false; st.charges = 3; st.charge = 1; show(ctx, 1); ctx.sound('ui_click', null, { volume: 0.6, pitch: 2 }); ctx.haptic(0.5, 60); }
      return;
    }
    tachiBase.update.call(this, ctx, dt);
  },
  model: makeModel((b) => {
    b.paint('#f0f0f4', 0, 0.2).grip({ length: 0.24, r: 0.015, z: 0.04, wrap: '#ffffff', bands: 8 });
    b.paint('#c8d0d8', 0, 1).cyl(0.032, 0.032, 0.025, [0, 0, -0.095], [Math.PI / 2, 0, 0], 14);   // silver collar
    b.paint('#bfefff', 0.25, 1).blade({ length: 1.0, width: 0.034, thick: 0.008, start: -0.11, curve: 0.04, tip: 0.08, edge: '#e8ffff', edgeGlow: 0.9, edgeFrac: 0.3 });
    b.paint('#ffffff', 0.7, 1).box(0.004, 0.004, 0.8, [0, 0, -0.55]);                              // lighter core strip
  }),
};

export default [fang, sabre, fireBlade, rapier, greatsword, cleaver, glassTachi];
