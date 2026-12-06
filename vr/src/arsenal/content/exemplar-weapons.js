// Exemplar weapons (reference implementations; see docs/ARSENAL-IMPL.md). One per archetype:
//   haze_ichimonji_katana  melee + cut + custom quick-draw      skyquake_warhammer  melee + slam + upswing
//   distant_song_longbow   bow (distance-scaled damage)          azure_flash_pistol  gun (cell, triple-hit mark)
//   afterglow_buckler      shield (reflect, charges, beam)       swallow_boomerang   thrown, returning + catch
import * as THREE from 'three';
import {
  melee, bow, gun, shield, shieldSpend, thrown, makeModel, kit, colorOf, desktop, still, lock, locked,
  startSwing, gripPoint, forEachCombatant, hurt, shove, burst, hitStop, hapticPulse, AIM_HOLD, AIM_DESKTOP_PITCH,
} from '../lib/index.js';

const _p = new THREE.Vector3(), _d = new THREE.Vector3(), _n = new THREE.Vector3(), _a = new THREE.Vector3(), _r = new THREE.Vector3();
const _plane = new THREE.Plane();
const _up = new THREE.Vector3(0, 1, 0);
const UP = new THREE.Vector3(0, 1, 0);

// ===================================================================================== haze_ichimonji_katana
// Quick-draw ("iai"): VR — trigger held with the hand still (< 0.4 m/s) for 0.5 s arms it (click + haptic),
// then a swing > 3.5 m/s within 1.5 s releases a cut of radius 6 centred 4 m ahead along the swing plane.
// Desktop — hold LMB 0.7 s (blade sheathed glow), release = quick-draw along the view (diagonal plane).
// Deviations: quick-draw lockout is a hand-local 4 s lock (normal swings stay available); world-cut damage to
// combatants is the blade hit itself (worldFX.cut damage is world-only in kit.cutWorld), the quick-draw deals
// 40 'cut' to hostiles within 1.2 m of its plane.
const QD = { still: 0.5, deskHold: 0.7, window: 1.5, speed: 3.5, radius: 6, ahead: 4, damage: 40, lockout: 4 };
const QD_EXTRA = { qd: 1 };

function qdFire(ctx, normal) {
  const st = ctx.state, g = ctx.game;
  st.qdArmed = 0; st.charge = 0;
  lock(ctx, 'qd', QD.lockout);
  // centre: 4 m ahead (horizontal view / hand direction) at hand height
  if (desktop(ctx)) _d.copy(g.rig.headForward); else _d.copy(ctx.hand.aimDir);
  _d.y = 0; if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1); _d.normalize();
  _p.copy(ctx.hand.pos).addScaledVector(_d, QD.ahead);
  // the plane must contain the forward direction: remove its forward component
  _n.copy(normal).addScaledVector(_d, -normal.dot(_d));
  if (_n.lengthSq() < 1e-4) _n.set(0, 1, 0);
  _n.normalize();
  ctx.haptic(1, 120);
  hitStop(ctx, 0.3, 0.3);
  ctx.cast(_p, _n, 1, QD_EXTRA);
}

const katana = {
  id: 'haze_ichimonji_katana',
  ...melee({
    base: 0.1, reach: 1.0, radius: 0.06, damage: 16, dmgType: 'cut', minSpeed: 3, shove: 1.5, pieceDv: 5,
    cut: { speed: 3, radius: 2.2, pushApart: 1.5, lockout: 0.3 },
    swingSound: 'sword_swing', hitSound: 'sword_hit', color: '#e8f6ff',
    onHold(ctx, dt) {
      const st = ctx.state;
      if (locked(ctx, 'qd')) return;
      if (desktop(ctx)) {
        if (ctx.t >= QD.deskHold && !st.qdArmed) { st.qdArmed = ctx.game.time.now; ctx.sound('ui_click', null, { volume: 0.6, pitch: 0.7 }); }
        st.charge = Math.min(1, ctx.t / QD.deskHold);
        return;
      }
      if (st.qdArmed) return;
      st.still = still(ctx, 0.4) ? (st.still || 0) + dt : 0;
      st.charge = Math.min(1, st.still / QD.still);
      if (st.still >= QD.still) { st.qdArmed = ctx.game.time.now; ctx.sound('ui_click', null, { volume: 0.7, pitch: 0.7 }); ctx.haptic(0.5, 40); }
    },
    onRelease(ctx) {
      const st = ctx.state;
      st.still = 0;
      if (desktop(ctx)) {
        if (st.qdArmed && !ctx.cancelled) { startSwing(ctx, 'slash', 0.16); qdFire(ctx, _r.set(0.35, 1, 0)); }
        st.qdArmed = 0; st.charge = 0;
      }
    },
    onUpdate(ctx) {
      const st = ctx.state;
      if (!st.qdArmed || desktop(ctx)) return;
      if (ctx.game.time.now - st.qdArmed > QD.window) { st.qdArmed = 0; st.charge = 0; return; }
      hapticPulse(ctx, 'qd', 0.25, 0.15, 12);
      const sw = st.sw;
      if (sw && sw.vel.length() > QD.speed) {
        _a.set(0, 0, -1).applyQuaternion(ctx.hand.quat);            // blade axis
        _r.copy(sw.vel).normalize();
        _n.crossVectors(_a, _r);
        qdFire(ctx, _n.lengthSq() > 1e-4 ? _n.normalize() : _n.set(0, 1, 0));
      }
    },
    onExecute(ctx, pl) {
      if (!pl.extra?.qd) return;
      const g = ctx.game;
      _plane.setFromNormalAndCoplanarPoint(pl.dir, pl.origin);
      kit.cutWorld(g, _plane, pl.origin, QD.radius, { owner: ctx.owner, pushApart: 1.5, trenchDepth: 0.3 });
      g.grass?.cut?.(_plane, pl.origin, QD.radius);
      forEachCombatant(ctx, pl.origin, QD.radius, (c, p) => {
        if (Math.abs(_plane.distanceToPoint(p)) < 1.2) hurt(ctx, c, QD.damage, 'cut', p, pl.dir);
      });
      g.vfx?.flash?.(pl.origin, 0xe8f6ff, 2.5, 0.25);
      g.vfx?.ring?.(pl.origin, pl.dir, { color: 0xcfe8ff, radius: QD.radius, life: 0.4, width: 0.12 });
      g.audio?.play?.('slash', pl.origin, { volume: 1.1, pitch: 0.8 });
      g.audio?.play?.('magic_generic', pl.origin, { volume: 0.5, pitch: 2 });
    },
  }),
  model: makeModel((b) => {
    b.paint('#2a2430', 0, 0.15).grip({ length: 0.26, r: 0.016, z: 0.04, wrap: '#d8d0c0', bands: 8 });
    b.paint('#b08a4a', 0, 0.8).cyl(0.038, 0.038, 0.01, [0, 0, -0.095], [Math.PI / 2, 0, 0], 16);   // round bronze tsuba
    b.paint('#c8a060', 0, 0.8).cyl(0.017, 0.019, 0.03, [0, 0, -0.115], [Math.PI / 2, 0, 0], 8);
    b.paint('#dfe8ee', 0, 1).blade({ length: 0.92, width: 0.03, thick: 0.007, start: -0.13, curve: 0.035, tip: 0.07, edge: '#9fe8ff', edgeGlow: 0.8, edgeFrac: 0.25 });
  }),
};

// ===================================================================================== skyquake_warhammer
// Deviations: piece hits are a 9×k m/s velocity change in r 0.6 (spec 1400×k at r 1.8 ÷ 100, radius kept local
// so one blow knocks a few bricks, not a wall); slam explode force 9×k m/s (spec 1100×k ÷ ~120), clamped 18.
const hammer = {
  id: 'skyquake_warhammer',
  ...melee({
    base: 0.1, reach: 0.78, radius: 0.08, damage: 22, dmgType: 'impact', minSpeed: 3, shove: 3,
    pieceDv: 9, pieceRadius: 0.6, swingSound: 'whoosh', hitSound: 'hammer_hit', color: '#ffd9a0',
    slam: {
      speed: 3, at: 1, radius: 0.25, lockout: 0.8,
      onSlam(ctx, point, k, pl) {
        const g = ctx.game, kk = Math.min(2, k);
        kit.explode(ctx, point, { radius: 5, force: Math.min(18, 9 * kk), damage: 20 * kk, crater: 0.7, vfx: 'earth', sound: false });
        g.grass?.push?.(point, 6, 1.2);
        g.vfx?.ring?.(point, null, { color: 0xcf9b5a, radius: 6, life: 0.5, width: 0.4 });
        burst(g, 'dirtSpray', point, 1.2); burst(g, 'stoneChips', point, 0.8);
        g.audio?.play?.('hammer_hit', point, { volume: 1, pitch: 0.6 });
        g.audio?.play?.('earth_rumble', point, { volume: 0.9 });
      },
    },
    onHit(ctx, c, point, k, info) {
      if (info.upswing) shove(ctx, c, UP, 9, 1);           // launch: +9 m/s straight up
    },
    arc(ctx) { return ctx.hand.vel.y > 1 ? 'upper' : 'chop'; },   // desktop: mouse up = launch, else slam
  }),
  model: makeModel((b) => {
    b.paint('#c9a676', 0, 0.15).rod([0, 0, 0.18], [0, 0, -0.8], 0.016, 0.018, 8);          // ash shaft
    b.paint('#b08a4a', 0, 0.8);
    for (const z of [-0.12, -0.66, -0.74]) b.cyl(0.021, 0.021, 0.02, [0, 0, z], [Math.PI / 2, 0, 0], 10);
    b.paint('#8d8a84', 0, 0.2).rbox(0.11, 0.13, 0.2, 0.2, [0, 0.01, -0.8], [0, Math.PI / 2, 0]);  // stone head
    b.paint('#7d7a74', 0, 0.2).box(0.115, 0.135, 0.02, [0.105, 0.01, -0.8], [0, Math.PI / 2, 0]); // flat face
    b.cone(0.05, 0.12, [-0.15, 0.01, -0.8], [0, 0, Math.PI / 2], 8);                           // beak
    b.paint('#cf9b5a', 0.25, 0.8).cyl(0.075, 0.075, 0.02, [0.03, 0.01, -0.8], [0, 0, Math.PI / 2], 14);
  }),
};

// ===================================================================================== distant_song_longbow
// Deviations: base damage (10+22d) is applied by the projectile everywhere; the distance bonus (up to ×2 at
// 50 m) is added by the shooter's onHit only (network replays deal the base damage). Piece impulse 9×d m/s.
const LONGBOW_TIPS = { top: [0, 0.75, 0.085], bottom: [0, -0.75, 0.085] };
const longbow = {
  id: 'distant_song_longbow',
  modelOffset: AIM_HOLD, mirrorLeft: true,   // stave upright across the XR target ray, handle in the fist channel
  desktopPitch: AIM_DESKTOP_PITCH,
  costMode: 'cast',
  ...bow({
    drawMin: 0.1, drawMax: 0.75, drawTime: 1, top: LONGBOW_TIPS.top, bottom: LONGBOW_TIPS.bottom, restZ: 0.1,
    stringColor: '#ffd77a', fullHold: 0.3,
    speed: (d) => 25 + 65 * d,
    arrow(ctx, d) {
      const full = !!ctx.state.fullFx, base = 10 + 22 * d, g = ctx.game;
      return {
        style: 'arrow', size: 0.8, radius: 0.045, gravity: 0.6, pierce: 1, stick: true, damage: base, dmgType: 'impact',
        hitSound: 'arrow_hit', color: '#f4e7c8', haloColor: '#c9a25e', emissive: full ? 0.6 : 0,
        trail: full ? { color: '#ffd77a', width: 0.03 } : undefined,
        onHit(p, hit) {
          const far = Math.min(p.travelled || 0, 50) / 50;
          if (hit.kind === 'combatant' && hit.target) {
            const c = hit.target;
            if (far > 0.02) kit.hurtAs(g, p.owner, p.authority, c, base * far, 'impact', hit.point, p.vel);
            if (!c.alive && (p.travelled || 0) > 40) g.vfx?.floatText?.(hit.point, '遠当て', '#ffd77a', 0.35);
          } else if (hit.kind === 'world') {
            _d.copy(p.vel).normalize();
            g.pieces?.applyImpulseSphere?.(hit.point, 0.5, 9 * d * (full ? 1.3 : 1), { dir: _d, coneCos: -1, owner: p.owner, breakStatic: full });
          }
          return undefined;
        },
      };
    },
    onFullDraw(ctx) { ctx.haptic(0.6, 40); },
  }),
  model: makeModel((b) => {
    b.paint('#c9a25e', 0, 0.35).bow({ height: 1.5, depth: 0.16, r: 0.017, tipR: 0.008, tipColor: '#b08a4a' });
    b.paint('#5a3a22', 0, 0.1).fistRod(-0.045, 0.05, 0.0205);                                   // leather grip wrap
    b.paint('#ffd77a', 0.6, 0.5).sphere(0.012, [0, 0.1, -0.062]);                               // arrow rest gem
  }),
};

// ===================================================================================== azure_flash_pistol
// Mark: 3 consecutive bolt hits on one target within 2 s -> +18 'magic' and a 5 m/s push (spec 500 ÷ 100).
const MARK = { hits: 3, window: 2, damage: 18, dv: 5 };
const pistol = {
  id: 'azure_flash_pistol',
  modelOffset: AIM_HOLD, mirrorLeft: true,   // barrel along the XR target ray (the shot line), grip in the fist
  desktopPitch: AIM_DESKTOP_PITCH,
  ...gun({
    muzzle: [0, 0.087, -0.2], speed: 95, ammo: 8, reload: 1.2, flick: 2.5, assist: 3,
    recoil: [0.03, 0.35, 0.5, 40], sound: 'gun_shot', pitch: 1.35, volume: 0.6, flash: '#9fd8ff',
    cell: { from: [0, 0.106, 0.0], to: [0, 0.106, -0.13] },
    projectile(ctx) {
      const g = ctx.game, st = ctx.state;
      return {
        style: 'bolt', radius: 0.04, size: 0.35, gravity: 0, damage: 9, dmgType: 'magic', color: '#5fb4ff', emissive: 1,
        trail: { color: '#5fb4ff', width: 0.02 }, hitSound: 'arrow_hit',
        onHit(p, hit) {
          if (hit.kind === 'combatant' && hit.target) {
            const now = g.time.now, m = st.mark || (st.mark = { target: null, n: 0, t: 0 });
            if (m.target === hit.target && now - m.t < MARK.window) m.n++; else { m.target = hit.target; m.n = 1; }
            m.t = now;
            if (m.n >= MARK.hits) {
              m.n = 0; m.target = null;
              kit.hurtAs(g, p.owner, p.authority, hit.target, MARK.damage, 'magic', hit.point, p.vel);
              g.worldFX?.impulse?.(hit.point, 2, MARK.dv, { owner: p.owner });
              g.vfx?.ring?.(hit.point, null, { color: 0x5fb4ff, radius: 2, life: 0.35 });
              burst(g, 'shockHit', hit.point, 0.8, null, '#5fb4ff');
              g.audio?.play?.('lightning', hit.point, { volume: 0.6, pitch: 1.6 });
            }
          } else if (hit.kind === 'world') {
            _d.copy(p.vel).normalize();
            g.pieces?.applyImpulseSphere?.(hit.point, 0.35, 7, { dir: _d, coneCos: -1, owner: p.owner });
            burst(g, 'shockHit', hit.point, 0.3, null, '#5fb4ff');
          }
          return undefined;
        },
      };
    },
  }),
  // AIM_HOLD frame: barrel −Z, top +Y; the raked grip follows the fist channel, the slide rides above the thumb web
  model: makeModel((b) => {
    b.paint('#232a36', 0, 0.35).gripFrame((g) => {
      g.rbox(0.027, 0.033, 0.118, 0.5, [0, 0.002, 0.01]);                                        // grip (in the fist)
      g.paint('#3a4456', 0, 0.85).rbox(0.031, 0.036, 0.014, 0.4, [0, 0.002, 0.07]);              // butt cap
    });
    b.paint('#232a36', 0, 0.45).rbox(0.022, 0.036, 0.05, 0.25, [0, 0.058, -0.052]);              // frame (grip -> slide)
    b.paint('#2c3442', 0, 0.75).rbox(0.026, 0.03, 0.2, 0.18, [0, 0.087, -0.06]);                 // slide
    b.paint('#3a4456', 0, 0.9).cyl(0.011, 0.011, 0.04, [0, 0.087, -0.172], [Math.PI / 2, 0, 0], 10); // barrel
    b.paint('#141820', 0, 0.2).cyl(0.006, 0.006, 0.042, [0, 0.087, -0.172], [Math.PI / 2, 0, 0], 8);  // bore
    b.paint('#5fb4ff', 0.9, 0.6).cyl(0.0065, 0.0065, 0.15, [0, 0.105, -0.065], [Math.PI / 2, 0, 0], 8); // cell tube
    b.paint('#9fd8ff', 0.6, 0.9).torus(0.011, 0.0025, [0, 0.118, -0.135], null);                 // ring sight
    b.paint('#232a36', 0, 0.5).torus(0.019, 0.003, [0, 0.05, -0.083], [Math.PI, Math.PI / 2, 0], Math.PI, 12, 5); // trigger guard
    b.paint('#3a4456', 0, 0.8).box(0.005, 0.016, 0.006, [0, 0.052, -0.078], [0.4, 0, 0]);       // trigger
  }),
};

// ===================================================================================== afterglow_buckler
// Deviations: melee parry stun applies to the nearest hostile within 2 m of the shield when a blade is
// parried (ward hits from blades carry no attacker); the beam impulse is 5×charges m/s (spec 500 ÷ 100).
const buckler = {
  id: 'afterglow_buckler',
  // the disc faces the XR target ray like the ward (AIM_HOLD); the fist closes on a handle along the fist channel
  modelOffset: AIM_HOLD, mirrorLeft: true, desktopPitch: AIM_DESKTOP_PITCH,
  ...shield({
    radius: 0.32, offset: 0.1, parrySpeed: 1.5, parryWindow: 0.25, reflectSpeed: 1.5, reflectPower: 1.5, charges: 3,
    thrustSpeed: 2,
    onBlock(ctx, p, point) { ctx.haptic(0.5, 40); },
    onParry(ctx, p, point) {
      const g = ctx.game;
      g.vfx?.ring?.(point || ctx.hand.pos, ctx.hand.aimDir, { color: 0xffffff, radius: 0.8, life: 0.25 });
      burst(g, 'shockHit', point || ctx.hand.pos, 0.4, null, '#ffe6c2');
      if (!p) forEachCombatant(ctx, ctx.hand.pos, 2, (c) => { if (c.status) c.status.shock = Math.max(c.status.shock || 0, 1.5); });
    },
    onThrust(ctx, n) { discharge(ctx); },
    onRelease(ctx, held) { if (desktop(ctx) && held > 0.35) discharge(ctx); },
    onUpdate(ctx) {
      const fx = ctx.spells?.fx; if (!fx) return;
      const n = ctx.state.charges || 0, c = colorOf(ctx.def);
      for (let i = 0; i < 3; i++) {
        const a = -Math.PI / 2 + (i - 1) * 2.1;
        gripPoint(ctx, Math.cos(a) * 0.19, Math.sin(a) * 0.19, -0.1, _p);
        fx.glows.add(_p.x, _p.y, _p.z, i < n ? 0.03 : 0.012, c.r, c.g, c.b, i < n ? 0.95 : 0.25, i < n ? 0.7 : 0);
      }
    },
    onExecute(ctx, pl) {
      if (!pl.extra?.beam) return;
      const n = pl.power;
      kit.beam(ctx, { origin: pl.origin, dir: pl.dir, range: 30, assist: 3, damage: 14 * n, dmgType: 'magic', impulse: 5 * n, color: 0xffe6c2, width: 0.05 + 0.03 * n, life: 0.3, branches: 0, sound: 'lightning', volume: 0.6 });
      ctx.game.vfx?.flash?.(pl.origin, 0xffe6c2, 0.8, 0.2);
    },
  }),
  model: makeModel((b) => {
    b.paint('#e8d2b0', 0.12, 0.6).lathe([[0.001, -0.12], [0.12, -0.11], [0.2, -0.095], [0.215, -0.087]], null, [Math.PI / 2, 0, 0], 28); // disc (faces -Z)
    b.paint('#d8dce4', 0, 0.95).torus(0.215, 0.012, [0, 0, -0.089], null, Math.PI * 2, 32, 6);  // silver rim
    b.paint('#ffe6c2', 0.5, 0.8);
    for (let i = 0; i < 3; i++) { const a = -Math.PI / 2 + (i - 1) * 2.1; b.oct(0.016, [Math.cos(a) * 0.19, Math.sin(a) * 0.19, -0.1]); }
    b.shieldMount({ face: -0.107, color: '#6a4a2a' });                                         // handle + standoffs
  }),
};
function discharge(ctx) {
  const n = shieldSpend(ctx);
  if (n <= 0) { ctx.fizzle('empty'); return; }
  ctx.origin(_p, 0.2);
  ctx.haptic(0.9, 90);
  ctx.cast(_p, desktop(ctx) ? ctx.game.rig.headForward : ctx.hand.aimDir, n, BEAM_EXTRA);
}
const BEAM_EXTRA = { beam: 1 };

// ===================================================================================== swallow_boomerang
// Deviations: piece slicing is pieces.slice(spin plane, pos, 1.0, {maxPieces 2}) on at most 2 pieces per throw;
// the catch re-arms the throw immediately (keep the trigger held / release to rethrow).
const boomerang = {
  id: 'swallow_boomerang',
  desktopPitch: -0.5,                 // desktop: tilt from the arms' upright 'ready' grip toward the aim
  costMode: 'cast',
  ...thrown({
    base: 14, gain: 2, maxSpeed: 40, conjure: 0.12, spawn: [0, 0.02, -0.12],
    returning: { after: 0.9, catchRadius: 0.45, desktopCatch: 1.2, curve: 18, life: 6 },
    projectile(fctx, pl) {
      const combo = pl.extra?.combo || 0, g = fctx.game;
      let slices = 0;
      return {
        style: 'disc', radius: 0.12, size: 0.22, gravity: 0, damage: 14 * (1 + 0.25 * combo), dmgType: 'cut', pierce: 3,
        color: '#ffe07a', haloColor: '#ffb030', emissive: 0.8, trail: { color: '#ffe07a', width: 0.05 }, hitSound: 'sword_hit',
        onHit(p, hit) {
          if (hit.piece && slices < 2 && g.pieces?.slice) {
            slices++;
            _plane.setFromNormalAndCoplanarPoint(_up, hit.point);          // spin plane: horizontal disc
            g.pieces.slice(_plane, hit.point, 1.0, { owner: p.owner, maxPieces: 2 });
            if (hit.piece.material?.sound === 'leaf') burst(g, 'leafBurst', hit.point, 0.6);
          }
          return undefined;
        },
      };
    },
    onCatch(ctx, combo) {
      ctx.state.holding = true; ctx.state.conj = 1;                      // instant rethrow on release
      ctx.game.vfx?.floatText?.(ctx.hand.pos, `×${(1 + 0.25 * combo).toFixed(2)}`, '#ffe07a', 0.12);
    },
  }),
  model: makeModel((b) => {
    b.paint('#e8c050', 0.35, 0.9).torus(0.13, 0.022, [0, 0, -0.06], [Math.PI / 2, 0, 0], Math.PI * 1.15, 24, 6);
    b.paint('#8a6a2a', 0, 0.4).box(0.05, 0.02, 0.04, [0, 0, 0]);                              // grip notch
    b.paint('#fff0b0', 0.9, 0.9).torus(0.152, 0.004, [0, 0, -0.06], [Math.PI / 2, 0, 0], Math.PI * 1.15, 24, 3);
  }),
};

export default [katana, hammer, longbow, pistol, buckler, boomerang];
