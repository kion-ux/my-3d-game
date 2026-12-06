// Movement tools (see docs/ARSENAL-IMPL.md):
//   vault_pole      高飛び竿  plant, push down, release to vault (velocity launch, braked landing)
//   bookmark_blink  往還の栞  arc blink with a 6 s return bookmark
//   kite_mantle     凧羽織    glide while airborne (arms spread), bank by hand height, ride fire updrafts
//   rising_lantern  揚げ灯籠  hand height = vertical speed (hover elevator), feather-fall after
//   pendulum_rope   振り子綱  fixed-length rope swing, can rip weak anchors down
// All player movement goes through the Player motion API (setVelocity / addVelocity / motion / teleportSafe);
// AI casters get visuals (and the vault as a discrete impulse) only.
import * as THREE from 'three';
import {
  makeModel, kit, colorOf, desktop, tracked, isLocalPlayer, motion, aimSurface, groundAt, pickTarget, pieceAlive,
  rope, arsenalOf, burst, glow, line, show, heldPose, hapticPulse, ready, headOf, lookDir, headDistance, handGap,
  channel, clamp, clamp01, gripPoint,
} from '../lib/index.js';

const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3(), _d = new THREE.Vector3();
const _v = new THREE.Vector3(), _o = new THREE.Vector3(), _n = new THREE.Vector3();
const _up = new THREE.Vector3(0, 1, 0), _down = new THREE.Vector3(0, -1, 0);
const _col = new THREE.Color(), _col2 = new THREE.Color();

/** Aim ray of the hand (desktop: the view ray). Writes origin / dir. */
function aimRay(ctx, o, d) {
  if (desktop(ctx) && ctx.game.rig) { headOf(ctx, o); lookDir(ctx, d); return; }
  const h = ctx.hand;
  o.copy(h.aimPos || h.pos); d.copy(h.aimDir);
}
/** Feather / no-fall-damage buff for the owner (auto cleanup on death / mode change). */
function softLanding(ctx, id, duration, maxFall) {
  const ars = arsenalOf(ctx.game);
  if (!ars || !ctx.owner || ctx.owner.alive === false) return;
  ars.buffs.add(ctx.owner, id, { duration, motion: maxFall ? { maxFall, noFallDamage: true } : { noFallDamage: true }, color: null });
}

// ===================================================================================== vault_pole
// Deviations: launch = Player.setVelocity (up 5+6c, toward the plant 3+6c m/s) instead of applyImpulse; the pole's
// bend is shown as a bowed glowing line from the hand to the plant point (held model is one rigid mesh); if the
// aim ray finds no ground within 3.5 m (desktop looking level) the plant falls back to the ground 1.5 m ahead.
// AI casters get the same launch as a discrete impulse (mass × velocity). Landing brake: within 2.5 m of the
// ground the fall speed is capped at 6 m/s, fall damage off for the vault (≤ 4 s).
const VAULT = { range: 3.5, drop: 0.45, dtime: 0.6, up: 5, upC: 6, fwd: 3, fwdC: 6, air: 4, brake: 6 };
const VAULT_X = { v: 1 };

const vaultPole = {
  id: 'vault_pole',
  desktopPitch: -0.5,
  costMode: 'cast',
  equip(ctx) { const st = ctx.state; st.plant = new THREE.Vector3(); st.planted = false; st.vaulting = false; },
  unequip(ctx) { ctx.state.planted = false; ctx.state.vaulting = false; ctx.state.charge = 0; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.planted = false; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state, g = ctx.game;
    const s = aimSurface(ctx, VAULT.range, kit.Q.world);
    if (s && s.normal.y > 0.3) st.plant.copy(s.point);
    else {
      const o = ctx.owner; if (!o?.position) { ctx.fizzle('target'); return; }
      lookDir(ctx, _d); _d.y = 0;
      if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1);
      _d.normalize();
      _a.copy(o.position).addScaledVector(_d, 1.5);
      const gy = groundAt(g, _a, 1.0, 2.0);
      if (Math.abs(gy - o.position.y) > 1.2) { ctx.fizzle('target'); return; }
      st.plant.set(_a.x, gy, _a.z);
    }
    st.planted = true; st.h0 = ctx.hand.pos.y; st.charge = 0;
    burst(g, 'dustPuff', st.plant, 0.35, _up);
    ctx.sound('wood_hit', st.plant, { volume: 0.6, pitch: 1.2 });
    ctx.haptic(0.4, 30);
  },
  hold(ctx) {
    const st = ctx.state; if (!st.planted) return;
    const c = tracked(ctx) && ctx.local ? clamp01((st.h0 - ctx.hand.pos.y) / VAULT.drop) : clamp01(ctx.t / VAULT.dtime);
    st.charge = Math.max(st.charge * 0.98, c);
    // bending pole: bowed line hand -> plant, creak rising in pitch
    _col.set(colorOf(ctx.def) || '#a8d672');
    line(ctx, ctx.hand.pos, st.plant, _col, 0.01 + 0.01 * st.charge, 0.55 + 0.4 * st.charge, -0.35 * st.charge, 8);
    glow(ctx, st.plant, 0.05 + 0.08 * st.charge, _col, 0.7, 0.5);
    if (ready(ctx, 'creak', 0.2 - 0.08 * st.charge)) ctx.sound('wood_hit', ctx.hand.pos, { volume: 0.15 + 0.2 * st.charge, pitch: 0.5 + st.charge });
    hapticPulse(ctx, 'bend', 0.1, 0.05 + 0.25 * st.charge, 12);
  },
  release(ctx) {
    const st = ctx.state, g = ctx.game;
    if (!st.planted) return;
    st.planted = false;
    const c = st.charge; st.charge = 0;
    if (ctx.cancelled) return;
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    const o = ctx.owner;
    _d.set(st.plant.x - o.position.x, 0, st.plant.z - o.position.z);
    if (_d.lengthSq() < 0.09) { lookDir(ctx, _d); _d.y = 0; }
    if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1);
    _d.normalize();
    const up = VAULT.up + VAULT.upC * c, fwd = VAULT.fwd + VAULT.fwdC * c;
    if (isLocalPlayer(ctx)) {
      g.player.setVelocity(_d.x * fwd, up, _d.z * fwd);
      st.vaulting = true; st.vaultT = g.time.now;
    } else if (ctx.authority !== false && typeof o.applyImpulse === 'function') {
      const m = o.mass || 80;
      o.applyImpulse(_v.set(_d.x * fwd * m, up * m, _d.z * fwd * m));
    }
    ctx.haptic(0.9, 70);
    ctx.cast(st.plant, _d, c, VAULT_X);
  },
  update(ctx, dt) {
    const st = ctx.state, g = ctx.game;
    if (st.vaulting) {
      if (!isLocalPlayer(ctx) || g.time.now - st.vaultT > VAULT.air || g.player.alive === false) st.vaulting = false;
      else {
        const pl = g.player, el = g.time.now - st.vaultT;
        const mo = motion(ctx); if (mo) mo.noFallDamage = true;
        if (el > 0.25 && pl.grounded) {
          st.vaulting = false;
          g.grass?.push?.(pl.position, 3, 1);
          burst(g, 'dustPuff', pl.position, 0.8, _up);
          ctx.sound('land', pl.position, { volume: 0.7 });
          ctx.haptic(0.5, 40);
        } else {
          if (pl.vy < -VAULT.brake && pl.position.y - groundAt(g, pl.position, 0.1, 2.5) < 2.5) pl.setVelocity(null, -VAULT.brake, null);
          if (ready(ctx, 'streak', 0.07)) {
            _v.copy(pl.velocity || _up); if (_v.lengthSq() < 1e-4) _v.set(0, 1, 0);
            _v.normalize();
            _a.copy(pl.position).addScaledVector(_v, -0.8); _a.y += 0.4;
            burst(g, 'sparkleTrail', _a, 0.35, _v, colorOf(ctx.def));
          }
        }
      }
    }
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    if (!pl.extra?.v) return;
    const g = ctx.game;
    burst(g, 'dustPuff', pl.origin, 0.6 + 0.6 * pl.power, _up);
    ctx.sound('wood_hit', pl.origin, { volume: 0.9, pitch: 1.6 + 0.3 * pl.power });
    ctx.sound('jump', pl.origin, { volume: 0.6 });
  },
  model: makeModel((b) => {
    b.paint('#5a4028', 0, 0.1).grip({ length: 0.14, r: 0.017, z: 0 });
    b.paint('#a8c86a', 0, 0.35).cyl(0.016, 0.019, 1.9, [0, 0, -0.55], [Math.PI / 2, 0, 0], 10);   // bamboo shaft
    b.paint('#7f9a48', 0, 0.3);
    for (let i = 0; i < 7; i++) b.torus(0.019, 0.004, [0, 0, 0.3 - i * 0.28], [0, 0, 0], Math.PI * 2, 12, 4);  // nodes
    b.paint('#3a3a30', 0, 0.4).cone(0.02, 0.06, [0, 0, -1.53], [-Math.PI / 2, 0, 0], 8);          // foot cap
    b.paint('#d8ff9a', 0.7, 0.4).torus(0.021, 0.003, [0, 0, -1.4], [0, 0, 0], Math.PI * 2, 12, 4);   // glow band
  }),
};

// ===================================================================================== bookmark_blink
// Deviations: the target marker is a glow + periodic vfx.ring (a runeCircle per frame would allocate); the
// bookmark is a replicated entity (6 s) drawing a ribbon marker and a shrinking ring; mana is only spent when the
// blink succeeds (blocked target = red marker, no cost). AI casters do not blink.
const BM = { speed: 13, g: 9.8, samples: 24, step: 0.09, range: 18, life: 6, tap: 0.2 };
const bmKey = (ctx) => `bookmark_blink:${ctx.side}`;
const BM_RET = { ret: 1 };

/** Simulate the arc; writes st.tgt / st.ok. Also draws it when draw. */
function bmArc(ctx, st, draw) {
  const g = ctx.game;
  aimRay(ctx, _o, _d);
  _v.copy(_d).multiplyScalar(BM.speed);
  _a.copy(_o);
  st.ok = false; st.hit = false;
  if (draw) _col.set(colorOf(ctx.def) || '#b79cff');
  const pp = ctx.owner?.position || _o;
  for (let i = 0; i < BM.samples; i++) {
    _b.copy(_a).addScaledVector(_v, BM.step);
    _b.y -= 0.5 * BM.g * BM.step * BM.step;
    _v.y -= BM.g * BM.step;
    _c.subVectors(_b, _a);
    const len = _c.length();
    if (len > 1e-4) {
      _c.multiplyScalar(1 / len);
      const hit = kit.raycast(g, _a, _c, len, kit.Q.world, ctx.owner);
      if (hit) {
        st.tgt.copy(hit.point); st.hit = true;
        st.ok = hit.normal.y > 0.6 && Math.hypot(hit.point.x - pp.x, hit.point.z - pp.z) <= BM.range;
        break;
      }
    }
    if (draw && (i & 1) === 0) glow(ctx, _b, 0.025, _col, 0.8, 0.6);
    _a.copy(_b);
    if (Math.hypot(_a.x - pp.x, _a.z - pp.z) > BM.range + 1) break;
  }
  if (draw && st.hit) {
    if (st.ok) _col2.set('#d8c8ff'); else _col2.set('#ff4a3a');
    _a.copy(st.tgt); _a.y += 0.05;
    glow(ctx, _a, 0.18, _col2, 0.9, 0.5);
    if (ready(ctx, 'bmring', 0.35)) ctx.game.vfx?.ring?.(_a, null, { color: st.ok ? 0xb79cff : 0xff4a3a, radius: 0.7, life: 0.35, width: 0.04 });
  }
  return st.ok;
}

const bookmarkBlink = {
  id: 'bookmark_blink',
  costMode: 'cast',
  equip(ctx) { const st = ctx.state; st.tgt = new THREE.Vector3(); st.origin = new THREE.Vector3(); st.ok = false; },
  unequip(ctx) { arsenalOf(ctx.game)?.entities.clear(bmKey(ctx), ctx.owner); ctx.state.charge = 0; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.charge = 0; },
  press(ctx) { ctx.state.charge = 0; ctx.haptic(0.2, 15); },
  hold(ctx) {
    const st = ctx.state;
    const mark = arsenalOf(ctx.game)?.entities.find(bmKey(ctx), ctx.owner);
    if (ctx.t < BM.tap && mark) return;           // maybe a return tap
    bmArc(ctx, st, ctx.local);
    st.charge = st.ok ? 1 : 0.3;
    hapticPulse(ctx, 'arc', 0.15, 0.05, 10);
  },
  release(ctx) {
    const st = ctx.state, g = ctx.game;
    st.charge = 0;
    if (ctx.cancelled || !isLocalPlayer(ctx)) return;
    const pl = g.player;
    const ars = arsenalOf(g);
    const mark = ars?.entities.find(bmKey(ctx), ctx.owner);
    if (ctx.t < BM.tap && mark) {
      // free return to the bookmark
      _o.copy(pl.position);
      if (!pl.teleportSafe(mark.pos)) { ctx.fizzle('blocked'); return; }
      ctx.haptic(0.7, 50);
      ctx.cast(_o, _up, 1, BM_RET);
      return;
    }
    if (!bmArc(ctx, st, false)) { ctx.fizzle('target'); ctx.sound('fizzle', st.hit ? st.tgt : null, { volume: 0.4 }); return; }
    const cost = ctx.def.cost || 0;
    if (!pl.infiniteMana && (pl.mana ?? 1e9) < cost) { ctx.fizzle('mana'); return; }
    _o.copy(pl.position);
    if (!pl.teleportSafe(st.tgt)) { ctx.fizzle('blocked'); return; }
    if (!ctx.commit()) { pl.teleportSafe(_o); ctx.fizzle('mana'); return; }
    ctx.haptic(0.8, 60);
    ctx.cast(st.tgt, _up, 1, { bm: 1, ox: _o.x, oy: _o.y, oz: _o.z });
  },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g), x = pl.extra || {};
    const key = bmKey(ctx);
    if (x.ret) {
      const m = ars?.entities.find(key, ctx.owner);
      if (m) { burst(g, 'magicSparkle', m.pos, 0.8, _up, colorOf(ctx.def)); m.kill('killed'); }
      ars?.entities.clear(key, ctx.owner);
      burst(g, 'magicSparkle', pl.origin, 0.5, _up, colorOf(ctx.def));
      ctx.sound('teleport', null, { volume: 0.7, pitch: 1.3 });
      return;
    }
    if (!x.bm) return;
    // arrival
    burst(g, 'magicSparkle', pl.origin, 0.9, _up, colorOf(ctx.def));
    g.grass?.push?.(pl.origin, 2, 0.8);
    ctx.sound('teleport', pl.origin, { volume: 0.8 });
    ctx.sound('ui_hover', pl.origin, { volume: 0.5, pitch: 0.7 });          // page flip
    // bookmark at the origin
    if (!ars) return;
    ars.entities.clear(key, ctx.owner);
    ars.entities.spawn(ctx, {
      key, cap: 1, life: BM.life, pos: [x.ox, x.oy, x.oz], data: { ring: 0 },
      update(e, dt) {
        const k = 1 - e.age / e.life;
        _col.set(colorOf(e.def) || '#b79cff');
        _a.copy(e.pos); _a.y += 1.2 + Math.sin(e.age * 3) * 0.06;
        _b.copy(_a); _b.y -= 0.5;
        line(e.ctx, _a, _b, _col, 0.035, 0.85, 0, 1);                 // ribbon
        glow(e.ctx, _a, 0.1, _col, 0.9, 0.6);
        e.data.ring -= dt;
        if (e.data.ring <= 0) {
          e.data.ring = 0.5;
          _c.copy(e.pos); _c.y += 0.05;
          e.ctx.game.vfx?.ring?.(_c, null, { color: 0xb79cff, radius: 0.3 + 0.9 * k, life: 0.45, width: 0.04 });
        }
        return e.owner?.alive !== false;
      },
    });
  },
  model: makeModel((b) => {
    // the card stands out of the top of the fist (−Z) from a slim clasp the fist closes on; the ribbon trails out of
    // the bottom of the fist (+Z, under the little finger)
    b.paint('#8a6a3a', 0, 0.6).cyl(0.009, 0.009, 0.11, [0, 0, -0.005], [Math.PI / 2, 0, 0], 8);   // clasp
    b.box(0.006, 0.054, 0.008, [0, 0, -0.058]);                                                    // clasp jaw
    b.paint('#efe2c8', 0.05, 0.2).box(0.003, 0.05, 0.17, [0, 0, -0.145]);                         // card
    b.paint('#b79cff', 0.8, 0.4).box(0.0045, 0.03, 0.03, [0, 0, -0.185], [Math.PI / 4, 0, 0]);   // glyph
    b.paint('#7a5ad0', 0.2, 0.3).box(0.004, 0.044, 0.004, [0, 0, -0.105]).box(0.004, 0.044, 0.004, [0, 0, -0.215]);
    b.paint('#9a6ae0', 0.3, 0.3).path([[0, 0, 0.05], [0.004, -0.012, 0.085], [-0.004, -0.004, 0.12], [0.006, -0.016, 0.155]], 0.004, 0.003, 4);  // ribbon
    b.paint('#d8c8ff', 0.6, 0.3).sphere(0.008, [0.006, -0.017, 0.16], null, 8, 6);
  }),
};

// ===================================================================================== kite_mantle
// Deviations: lift / thrust are velocity steering through setVelocity + motion (gravityScale, maxFall) instead of
// applyImpulse; bank = lateral velocity head-right × (leftY − rightY) × 8 (≤ 5 m/s); forward speed 9 m/s
// (12 tucked, VR hands < 0.6 m apart or desktop looking steeply down); fire updraft rises at up to 5 m/s; wind
// adds half its speed. Wing tips are the held kite plus glowing ribbons trailing from both hands (no camera-
// attached geometry, no extra vignette beyond the automatic comfort vignette). AI casters do not glide.
const KITE = { minAlt: 1.2, slowFall: 1.4, diveFall: 4, speed: 9, dive: 12, bank: 8, bankMax: 5, updraft: 5 };
function kiteFrame(ctx, dt) {
  const st = ctx.state, g = ctx.game;
  st.gliding = false;
  if (!isLocalPlayer(ctx)) return;
  const pl = g.player;
  if (pl.grounded || pl.alive === false) return;
  _a.copy(pl.position); _a.y += 0.05;
  if (kit.raycast(g, _a, _down, KITE.minAlt + 0.05, kit.Q.ground, ctx.owner)) return;
  st.gliding = true;
  const mo = motion(ctx);
  // pose
  let spread, bank = 0;
  lookDir(ctx, _d); const lookY = _d.y; _d.y = 0;
  if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1);
  _d.normalize();
  if (desktop(ctx)) spread = lookY > -0.6;
  else {
    spread = handGap(ctx) > 1.1 || (handGap(ctx) > 0.6 && !ctx.otherHand);
    if (ctx.otherHand) {
      const ly = ctx.side === 'left' ? ctx.hand.pos.y : ctx.otherHand.pos.y;
      const ry = ctx.side === 'left' ? ctx.otherHand.pos.y : ctx.hand.pos.y;
      bank = clamp((ly - ry) * KITE.bank, -KITE.bankMax, KITE.bankMax);
    }
  }
  const tucked = !spread && handGap(ctx) < 0.6;
  const cap = spread ? KITE.slowFall : KITE.diveFall;
  const fwd = tucked || (desktop(ctx) && !spread) ? KITE.dive : KITE.speed;
  // horizontal: steer extVel toward forward (+ bank + wind)
  const w = g.worldFX?.wind;
  const tx = _d.x * fwd + (-_d.z) * bank + (w ? w.x * 0.5 : 0);
  const tz = _d.z * fwd + _d.x * bank + (w ? w.z * 0.5 : 0);
  const ev = pl.extVel || _v.set(0, 0, 0);
  const k = Math.min(1, 1.6 * dt);
  pl.setVelocity(ev.x + (tx - ev.x) * k, null, ev.z + (tz - ev.z) * k);
  // vertical: lift caps the fall speed; fire below = updraft
  const heat = g.fire?.intensityAt?.(pl.position.x, pl.position.z) ?? 0;
  if (heat > 0.3 && spread) {
    if (mo) mo.gravityScale = Math.min(mo.gravityScale, 0);
    pl.setVelocity(null, pl.vy + (KITE.updraft * heat - pl.vy) * Math.min(1, 2 * dt), null);
    if (ready(ctx, 'heat', 0.15)) { _a.copy(pl.position); _a.y -= 0.5; g.particles?.emit?.('ember', _a, 2, EMBER_UP); }
  } else {
    if (mo) { mo.gravityScale = Math.min(mo.gravityScale, spread ? 0.35 : 0.7); }
    if (pl.vy < -cap) pl.setVelocity(null, pl.vy + (-cap - pl.vy) * Math.min(1, 5 * dt), null);
  }
  if (mo) { mo.noFallDamage = true; mo.airControl *= 0.5; }
  st.charge = spread ? 1 : 0.5;
  // feedback
  const sp = Math.hypot(pl.velocity?.x || 0, pl.velocity?.z || 0);
  if (ready(ctx, 'flutter', Math.max(0.35, 1.2 - sp * 0.07))) ctx.sound('whoosh', null, { volume: 0.12 + sp * 0.02, pitch: 0.7 + sp * 0.04 });
  hapticPulse(ctx, 'flutter', Math.max(0.08, 0.3 - sp * 0.02), 0.06, 10);
}
const EMBER_UP = { dir: new THREE.Vector3(0, 1, 0), spread: 0.4, speed: [3, 5], size: [0.03, 0.05], life: [0.8, 1.3] };
function kiteRibbon(ctx, hand, vel) {
  if (!hand || !hand.pos) return;
  _a.copy(hand.pos).addScaledVector(vel, -0.7); _a.y -= 0.08;
  line(ctx, hand.pos, _a, _col, 0.03, 0.75, 0.05, 4);
}

const kiteMantle = {
  id: 'kite_mantle',
  desktopPitch: -0.4,
  costMode: 'channel',
  ...channel({
    interval: 0.1,
    onStart(ctx) { ctx.state.gliding = false; ctx.haptic(0.3, 20); },
    onFrame(ctx, dt) {
      kiteFrame(ctx, dt);
      if (!ctx.local || !ctx.state.gliding) return;
      const v = ctx.game.player.velocity;
      _n.copy(v || _up); if (_n.lengthSq() < 1e-4) _n.set(0, -1, 0);
      _n.normalize();
      _col.set(colorOf(ctx.def) || '#f2a35e');
      kiteRibbon(ctx, ctx.hand, _n);
      if (ctx.otherHand && ctx.otherHand.connected !== false) kiteRibbon(ctx, ctx.otherHand, _n);
    },
    onEnd(ctx) {
      const st = ctx.state;
      if (st.gliding && isLocalPlayer(ctx) && !ctx.cancelled) softLanding(ctx, 'kite_mantle', 0.8, 6);
      st.gliding = false;
    },
  }),
  model: makeModel((b) => {
    b.paint('#5a3a20', 0, 0.1).grip({ length: 0.1, r: 0.015, z: 0 });
    b.paint('#c89858', 0, 0.2).rod([0, 0.01, -0.04], [0, 0.01, -0.46], 0.005).rod([-0.17, 0.01, -0.22], [0.17, 0.01, -0.22], 0.005);  // bamboo cross
    b.paint('#f2a35e', 0.05, 0.15).box(0.28, 0.003, 0.28, [0, 0.015, -0.24], [0, Math.PI / 4, 0]);        // paper diamond
    b.paint('#d84a3a', 0.15, 0.15).box(0.12, 0.004, 0.12, [0, 0.016, -0.24], [0, Math.PI / 4, 0]);       // red crest
    b.paint('#fff0c8', 0.4, 0.2).path([[0, 0.01, -0.04], [0.04, 0.0, 0.02], [-0.02, -0.01, 0.08], [0.03, -0.02, 0.14]], 0.006, 0.004, 4);   // tail ribbon
  }),
};

// ===================================================================================== rising_lantern
// Deviations: vertical speed is steered through setVelocity with gravityScale 0 (instead of applyImpulse with a
// position-delta estimate); feather-fall = a 2 s buff (maxFall 3, no fall damage) after release / empty mana.
// Desktop: view pitch sets the speed (dead zone ±0.15 = hover). Stick movement in the air: airControl × 2.
const LANT = { gain: 8, min: -3, max: 3.5, ceil: 30, feather: 2, featherFall: 3 };
const EMBER_DOWN = { dir: new THREE.Vector3(0, -1, 0), spread: 0.5, speed: [0.3, 0.8], size: [0.02, 0.04], life: [1.2, 2] };
function lanternPoint(ctx, out) { return gripPoint(ctx, 0, 0.1, -0.3, out); }

const risingLantern = {
  id: 'rising_lantern',
  costMode: 'channel',
  equip(ctx) { ctx.game.audio?.prewarm?.(['wisp_hum']); },
  ...channel({
    interval: 0.1,
    sound: 'wisp_hum',
    volume: 0.35,
    pitch: (ctx) => 0.8 + 0.6 * clamp01(ctx.state.alt / 20),
    onStart(ctx) { ctx.state.alt = 0; ctx.haptic(0.3, 20); },
    onFrame(ctx, dt) {
      const st = ctx.state, g = ctx.game;
      st.alt = 0;
      if (isLocalPlayer(ctx)) {
        const pl = g.player, mo = motion(ctx);
        let vyT;
        if (desktop(ctx)) { lookDir(ctx, _d); const y = _d.y; vyT = Math.abs(y) < 0.15 ? 0 : (y - Math.sign(y) * 0.15) * 7; }
        else { headOf(ctx, _a); vyT = (ctx.hand.pos.y - _a.y + 0.25) * LANT.gain; }
        vyT = clamp(vyT, LANT.min, LANT.max);
        const th = g.terrain ? g.terrain.heightAt(pl.position.x, pl.position.z) : 0;
        st.alt = pl.position.y - th;
        if (st.alt > LANT.ceil) vyT = Math.min(vyT, 0);
        if (mo) { mo.gravityScale = 0; mo.noFallDamage = true; mo.airControl *= 2; }
        if (!(pl.grounded && vyT <= 0.05)) pl.setVelocity(null, pl.vy + (vyT - pl.vy) * Math.min(1, 4 * dt), null);
        st.charge = clamp01(0.5 + vyT / 7);
        // soft ring beneath
        if (st.alt > 1.5 && ready(ctx, 'ring', 0.7)) {
          _a.copy(pl.position); _a.y = groundAt(g, pl.position, 0.2, 40) + 0.05;
          g.vfx?.ring?.(_a, null, { color: 0xffcf7a, radius: 1.2, life: 0.6, width: 0.04 });
        }
      }
      // lantern glow, warmer and brighter as you rise
      const h = clamp01(st.alt / 20);
      lanternPoint(ctx, _b);
      _col.set('#ff8a3a').lerp(_col2.set('#fff2c0'), h);
      glow(ctx, _b, 0.05 + 0.04 * h, _col, 0.8, 0.6);
    },
    onTick(ctx) {
      if (!ctx.local || headDistance(ctx) < 0.5) return;
      lanternPoint(ctx, _b); _b.y -= 0.12;
      ctx.game.particles?.emit?.('ember', _b, 1, EMBER_DOWN);
    },
    onEnd(ctx) {
      if (isLocalPlayer(ctx) && !ctx.cancelled && !ctx.game.player.grounded) softLanding(ctx, 'rising_lantern', LANT.feather, LANT.featherFall);
      ctx.state.alt = 0;
    },
  }),
  model: makeModel((b) => {
    b.paint('#4a3020', 0, 0.1).grip({ length: 0.12, r: 0.015, z: 0.02 });
    b.paint('#8a6a3a', 0, 0.2).rod([0, 0, -0.04], [0, 0.17, -0.3], 0.007, 0.006, 6);              // short pole
    b.paint('#3a2a1a', 0, 0.3).rod([0, 0.17, -0.3], [0, 0.14, -0.3], 0.002, 0.002, 4);            // cord
    b.paint('#ffcf7a', 0.9, 0.2).lathe([[0.02, -0.08], [0.055, -0.06], [0.065, -0.02], [0.055, 0.02], [0.02, 0.035]], [0, 0.1, -0.3], null, 12);  // paper lantern
    b.paint('#5a2a1a', 0, 0.3).cyl(0.022, 0.022, 0.012, [0, 0.135, -0.3]).cyl(0.022, 0.022, 0.012, [0, 0.022, -0.3]);   // caps
  }),
};

// ===================================================================================== pendulum_rope
// Deviations: the constraint is applied as velocity (Player.setVelocity with airControl 0 while hanging, which
// also preserves the swing's horizontal momentum) instead of applyImpulse; L starts 0.5 m shorter than the latch
// distance so the rope lifts you into a swing. Reel (the stick belongs to locomotion): VR pull the hand toward
// your chest to shorten, push it down to lengthen (4 m/s, 3–35 m); desktop: no reel. Weak anchors: rope strain
// accumulates; a piece < 600 kg rips loose (replicated impulse 8 m/s toward you) and the rope lets go.
// Horizontal swing speed capped at 16 m/s (comfort). Fall damage off while hanging and 1.5 s after release.
const PEND = { range: 35, minL: 3, maxL: 35, reel: 4, stiff: 8, vmax: 16, rip: 45, ripMass: 600, life: 30 };
const PON = { on: 1 }, POFF = { on: 0 }, PRIP = { rip: 1 };
const pendKey = (ctx) => `pendulum_rope:${ctx.side}`;

function pendEnd(ctx) {
  const st = ctx.state;
  if (!st.hooked) return;
  st.hooked = false; st.piece = null; st.charge = 0;
  ctx.cast(ctx.hand ? ctx.hand.pos : ctx.owner.position, ctx.hand ? ctx.hand.aimDir : _up, 0, POFF);
}
function pendAnchor(st, out) {
  const pc = st.piece;
  if (pc && pieceAlive(pc)) return out.copy(st.local).applyQuaternion(pc.quaternion).add(pc.position);
  return out.copy(st.anchor);
}
const _iq = new THREE.Quaternion();

const pendulumRope = {
  id: 'pendulum_rope',
  desktopPitch: -0.9,
  costMode: 'cast',
  equip(ctx) { const st = ctx.state; st.anchor = new THREE.Vector3(); st.local = new THREE.Vector3(); st.hooked = false; },
  unequip(ctx) { pendEnd(ctx); arsenalOf(ctx.game)?.entities.clear(pendKey(ctx), ctx.owner); heldPose(ctx, 0); },
  cancel(ctx) { pendEnd(ctx); },
  press(ctx) {
    const st = ctx.state, g = ctx.game;
    const t = pickTarget(ctx, PEND.range);
    headOf(ctx, _a);
    if (!t || t.combatant || t.point.y < _a.y + 0.3) { ctx.fizzle('target'); return; }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    st.anchor.copy(t.point); st.piece = null;
    if (t.piece && pieceAlive(t.piece)) {
      st.piece = t.piece;
      _iq.copy(t.piece.quaternion).invert();
      st.local.copy(t.point).sub(t.piece.position).applyQuaternion(_iq);
    }
    const c = ctx.owner.center || ctx.owner.position;
    st.L = clamp(c.distanceTo(t.point) - 0.5, PEND.minL, PEND.maxL);
    st.r0 = headDistance(ctx); st.y0 = ctx.hand.pos.y;
    st.strain = 0; st.vyPrev = 0; st.hooked = true;
    ctx.haptic(0.6, 40);
    burst(g, 'stoneChips', t.point, 0.3, t.normal);
    ctx.cast(t.point, ctx.hand.aimDir, 1, PON);
  },
  hold(ctx, dt) {
    const st = ctx.state, g = ctx.game;
    if (!st.hooked) return;
    if (st.piece && !pieceAlive(st.piece)) { pendEnd(ctx); return; }
    pendAnchor(st, _a);
    const cord = arsenalOf(g)?.entities.find(pendKey(ctx), ctx.owner);
    if (cord) { cord.pos.copy(_a); cord.data.L = st.L; }
    if (!isLocalPlayer(ctx)) return;
    const pl = g.player;
    // reel (VR): pull in = shorten, push down = lengthen
    if (tracked(ctx)) {
      const dr = headDistance(ctx) - st.r0, dy = ctx.hand.pos.y - st.y0;
      if (dr < -0.12) st.L = Math.max(PEND.minL, st.L - PEND.reel * dt);
      else if (dy < -0.25) st.L = Math.min(PEND.maxL, st.L + PEND.reel * dt);
    }
    const mo = motion(ctx);
    if (mo) { mo.noFallDamage = true; if (!pl.grounded) mo.airControl = 0; }
    _n.subVectors(pl.center, _a);
    const d = _n.length();
    _v.copy(pl.velocity || _o.set(0, 0, 0));
    let corr = 0;
    if (d > st.L && d > 1e-3) {
      _n.multiplyScalar(1 / d);
      const vr = _v.dot(_n);
      corr = Math.min(25, vr + (d - st.L) * PEND.stiff);
      if (corr > 0) _v.addScaledVector(_n, -corr); else corr = 0;
    }
    const hs = Math.hypot(_v.x, _v.z);
    if (hs > PEND.vmax) { _v.x *= PEND.vmax / hs; _v.z *= PEND.vmax / hs; }
    if (corr > 0) pl.setVelocity(_v.x, _v.y, _v.z);
    else if (!pl.grounded) pl.setVelocity(_v.x, null, _v.z);
    st.charge = clamp01(hs / 12);
    // whoosh at the bottom of the arc
    if (st.vyPrev < -0.5 && _v.y >= -0.5 && hs > 5 && ready(ctx, 'whoosh', 0.6)) {
      ctx.sound('whoosh', null, { volume: 0.3 + hs * 0.03, pitch: 0.8 + hs * 0.03 });
      ctx.haptic(0.4, 30);
    }
    st.vyPrev = _v.y;
    if (corr > 2) hapticPulse(ctx, 'taut', 0.12, Math.min(0.5, corr * 0.05), 15);
    // weak anchor: strain builds, then rips loose
    if (st.piece && corr > 0) {
      st.strain += corr * dt * 10;
      if (st.strain > PEND.rip && (st.piece.mass ?? 1e9) < PEND.ripMass) {
        _d.copy(_n);
        ctx.cast(_a, _d, 1, PRIP);
        pendEnd(ctx);
        softLanding(ctx, 'pendulum_rope', 1.5, 0);
      }
    }
  },
  release(ctx) {
    const was = ctx.state.hooked;
    pendEnd(ctx);
    if (was && isLocalPlayer(ctx) && !ctx.cancelled) softLanding(ctx, 'pendulum_rope', 1.5, 0);
  },
  update(ctx, dt) { heldPose(ctx, dt); },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const key = pendKey(ctx), x = pl.extra || {};
    if (x.rip) {
      g.pieces?.applyImpulseSphere?.(pl.origin, 0.4, 8, { dir: pl.dir, coneCos: -1, owner: ctx.owner, breakStatic: true });
      burst(g, 'woodSplinters', pl.origin, 0.8, pl.dir);
      ctx.sound('wood_break', pl.origin, { volume: 0.9 });
      return;
    }
    ars.entities.clear(key, ctx.owner);
    if (!x.on) { ctx.sound('whoosh', pl.origin, { volume: 0.3, pitch: 1.5 }); return; }
    burst(g, 'impactRing', pl.origin, 0.3, null, colorOf(ctx.def));
    ctx.sound('tk_grab', pl.origin, { volume: 0.7, pitch: 1.1 });
    ars.entities.spawn(ctx, {
      key, cap: 1, life: PEND.life, pos: pl.origin, data: { L: 0 },
      update(e) {
        if (e.owner && e.owner.alive === false) return false;
        const h = e.ctx.hand;
        if (h && h.pos) _c.copy(h.pos); else kit.aimPointOf(e.owner, _c);
        const d = _c.distanceTo(e.pos);
        const slack = Math.max(0, (e.data.L || d) - d);
        _col.set(colorOf(e.def) || '#e0c48a');
        rope(e.ctx, _c, e.pos, _col, { width: 0.014, sag: Math.min(1.5, slack * 0.5), segs: 8, core: 0.4, wobble: slack > 0.1 ? 0.005 : 0.012 });
        glow(e.ctx, e.pos, 0.08, _col, 0.8, 0.6);
        return true;
      },
    });
  },
  model: makeModel((b) => {
    b.paint('#6a4a2a', 0, 0.1).grip({ length: 0.11, r: 0.017, z: 0.01 });
    b.paint('#e0c48a', 0, 0.2);
    for (let i = 0; i < 3; i++) b.torus(0.03, 0.009, [0, 0, -0.07 - i * 0.018], [0, 0, 0], Math.PI * 2, 14, 6);   // coiled rope
    b.paint('#b8bcc4', 0, 0.9).path([[0, 0, -0.12], [0, 0, -0.17], [0.025, 0, -0.2], [0.03, 0, -0.17]], 0.006, 0.004, 6)
      .path([[0, 0, -0.17], [-0.025, 0, -0.2], [-0.03, 0, -0.17]], 0.005, 0.004, 6);                          // hook
    b.paint('#ffe8b0', 0.7, 0.4).sphere(0.008, [0, 0, -0.12], null, 8, 6);
  }),
};

export default [vaultPole, bookmarkBlink, kiteMantle, risingLantern, pendulumRope];
