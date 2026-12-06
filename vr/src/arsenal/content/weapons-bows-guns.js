// Bows and guns batch: ricochet_shortbow flame_feather_bow siege_crossbow frost_pillar_bow thunder_thread_bow
//   petal_scatter_blaster rune_seal_cannon.  See docs/ARSENAL-IMPL.md.
// Common deviations: world side effects of arrows (fire patches, ice spikes, wake thunder) are created by the
// shooter's machine (projectile onHit / an entity bound to the arrow); remote replays show only the arrow and
// its base damage. Spec numbers on the old scale are divided by ~100 (m/s velocity changes).
import * as THREE from 'three';
import {
  bow, gun, makeModel, kit, desktop, tracked, gripPoint, gripDir, heldPose, show, arsenalOf, burst, glow, hapticPulse,
  ready, clamp, clamp01, lerp, overlapsPlayer, AIM_HOLD, AIM_DESKTOP_PITCH,
} from '../lib/index.js';

const _p = new THREE.Vector3(), _d = new THREE.Vector3(), _a = new THREE.Vector3(), _b = new THREE.Vector3(), _n = new THREE.Vector3();
const _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion(), _col = new THREE.Color();
const UP = new THREE.Vector3(0, 1, 0), Y = new THREE.Vector3(0, 1, 0);

function shootAgain(ctx, opts, origin, dir, speed) {
  opts.origin = origin; opts.dir = dir; opts.speed = speed; opts.assist = 0;
  const p = kit.shootProjectile(ctx, opts);
  opts.origin = null; opts.dir = null;
  return p;
}

// ===================================================================================== ricochet_shortbow
// Deviation: the spec's "ricochet" is the beat-streak mechanic (arrows never bounce). Beat tracking is per hand.
const BELL = [1, 1.125, 1.25, 1.5, 1.667, 2, 2.25, 2.5];
const RB = { tol: 0.18, tMin: 0.45, tMax: 1.0 };
const TIPS_S = { top: [0, 0.38, 0.06], bottom: [0, -0.38, 0.06] };
const shortbow = {
  id: 'ricochet_shortbow',
  modelOffset: AIM_HOLD, mirrorLeft: true,   // stave upright across the XR target ray, handle in the fist
  desktopPitch: AIM_DESKTOP_PITCH,
  costMode: 'cast',
  ...(() => {
    const base = bow({
      drawMin: 0.1, drawMax: 0.45, drawTime: 0.35, minLoose: 0.12, top: TIPS_S.top, bottom: TIPS_S.bottom, restZ: 0.06,
      stringColor: '#ffd9a0', fullHold: 0.2, speed: (d) => 30 + 25 * d,
      arrow(ctx, d) {
        const st = ctx.state, g = ctx.game, now = g.time.now;
        // beat tracking (called once per loose)
        let hit = false;
        if (st.lastT != null && now - st.lastT > 1.6 * (st.beat || RB.tMax)) { st.streak = 0; st.beat = 0; }
        if (st.lastT != null && st.beat) {
          const dt = now - st.lastT;
          if (Math.abs(dt - st.beat) <= RB.tol * st.beat) { st.streak = Math.min(8, (st.streak || 0) + 1); hit = true; }
          else { st.streak = 0; st.beat = 0; ctx.sound('wood_hit', null, { volume: 0.4, pitch: 0.7 }); }
        } else if (st.lastT != null && !st.beat) {
          const dt = now - st.lastT;
          if (dt >= RB.tMin * 0.8 && dt <= RB.tMax * 1.2) st.beat = clamp(dt, RB.tMin, RB.tMax);
        }
        st.lastT = now;
        const streak = st.streak || 0;
        if (hit) {
          ctx.sound('magic_generic', null, { volume: 0.5, pitch: 1.2 * BELL[Math.min(7, streak)] });
          ctx.haptic(0.4, 25);
        }
        const dmg = (7 + 5 * d) * (1 + 0.08 * streak);
        return {
          style: 'arrow', size: 0.6, radius: 0.04, gravity: 0.3, pierce: streak >= 5 ? 1 : 0, stick: true, damage: dmg, dmgType: 'impact',
          hitSound: 'arrow_hit', color: '#ffe0b0', haloColor: '#ffb86b', emissive: 0.4 + 0.07 * streak,
          trail: { color: '#ffb86b', width: 0.015 + 0.006 * streak },
          explode: streak >= 8 ? { radius: 1.6, damage: 5, force: 4, vfx: 'fire' } : undefined,
          onHit(p, hit2) {
            if (streak >= 5 && hit2.kind === 'world') {
              _d.copy(p.vel).normalize();
              g.pieces?.applyImpulseSphere?.(hit2.point, 0.5, 6, { dir: _d, coneCos: -1, owner: p.owner });
            }
            return undefined;
          },
        };
      },
    });
    return {
      ...base,
      equip(ctx) { base.equip(ctx); ctx.state.streak = 0; ctx.state.beat = 0; ctx.state.lastT = null; },
      cancel(ctx) { base.cancel(ctx); },
      update(ctx, dt) {
        base.update(ctx, dt);
        const st = ctx.state, now = ctx.game.time.now;
        if (st.lastT != null && st.beat && now - st.lastT > 1.6 * st.beat) { st.streak = 0; st.beat = 0; }
        if (!ctx.spells?.fx) return;
        const s = st.streak || 0;
        // bells at the limb tips glow per streak; ring on the grip pulses on the beat
        for (let i = 0; i < 2; i++) {
          const tip = i ? TIPS_S.bottom : TIPS_S.top;
          gripPoint(ctx, tip[0], tip[1] * 0.92, tip[2], _p);
          ctx.spells.fx.glows.add(_p.x, _p.y, _p.z, 0.014 + 0.003 * s, 1, 0.65, 0.3, 0.45 + 0.07 * s, 0.2 + 0.1 * s);
        }
        if (st.beat && st.lastT != null) {
          const ph = ((now - st.lastT) / st.beat) % 1;
          if (ph < 0.2 || ph > 0.92) { gripPoint(ctx, 0, 0.105, -0.04, _p); ctx.spells.fx.glows.add(_p.x, _p.y, _p.z, 0.05, 1, 0.7, 0.3, 0.7, 0.8); }
        }
      },
    };
  })(),
  model: makeModel((b) => {
    b.paint('#e8782a', 0.1, 0.5).bow({ height: 0.8, depth: 0.12, r: 0.015, tipR: 0.008, tipColor: '#c8a050' });
    b.paint('#2a1a10', 0, 0.2).fistRod(-0.045, 0.05, 0.019);                                    // grip wrap
    b.paint('#d8b050', 0.5, 0.9).sphere(0.02, [0, 0.4, 0.04]); b.sphere(0.02, [0, -0.4, 0.04]);     // brass bells
    b.paint('#ffb86b', 0.9, 0.5).torus(0.022, 0.004, [0, 0.105, -0.04], [Math.PI / 2, 0, 0], Math.PI * 2, 16, 4); // beat ring above the hand
  }),
};

// ===================================================================================== flame_feather_bow
// Deviations: "flying within 1 m of flames" is checked at impact (fire.intensityAt) for the +50% / blast;
// lodged-arrow fire is a local entity (4 s, every 0.25 s heatSphere + ignite).
const FB = { burn: 4 };
const flameBow = {
  id: 'flame_feather_bow',
  modelOffset: AIM_HOLD, mirrorLeft: true,   // stave upright across the XR target ray, handle in the fist
  desktopPitch: AIM_DESKTOP_PITCH,
  costMode: 'cast',
  ...(() => {
    const makeArrow = (ctx, d) => {
      const g = ctx.game, owner = ctx.owner, base = 8 + 12 * d, c = ctx;
      return {
        style: 'arrow', size: 0.8, radius: 0.045, gravity: 0.5, pierce: 0, stick: true, damage: base, dmgType: 'fire',
        status: { burn: FB.burn }, hitSound: 'arrow_hit', color: '#ffd09a', haloColor: '#ff6a3a', emissive: d > 0.5 ? 0.9 : 0.4,
        trail: { color: '#ff7a2a', width: 0.05 }, particles: { type: 'ember', rate: 30, size: [0.05, 0.1] },
        onHit(p, hit) {
          const nearFire = (g.fire?.intensityAt?.(hit.point.x, hit.point.z) || 0) > 0.1;
          if (nearFire) {
            if (hit.kind === 'combatant' && hit.target) kit.hurtAs(g, p.owner, p.authority, hit.target, base * 0.5, 'fire', hit.point, p.vel);
            kit.explodeAs(g, p.owner, p.authority, hit.point, { radius: 2, damage: 10, force: 3, fire: 1, vfx: 'fire' });
          }
          if (hit.kind === "world") {
            const ars = arsenalOf(g);
            if (ars) ars.entities.spawn(c, {
              key: 'flame_feather', cap: 6, life: FB.burn, pos: hit.point, data: { t: 0, own: owner },
              update(e, dt) {
                e.data.t += dt;
                if (e.data.t < 0.25) return true;
                e.data.t -= 0.25;
                g.pieces?.heatSphere?.(e.pos, 1.4, 0.35);
                g.fire?.ignite?.(e.pos, 1.2, 0.8, e.owner);
                g.particles?.emit?.('ember', e.pos, 2, null);
                return true;
              },
            });
          }
          burst(g, 'fireHit', hit.point, 0.5);
          return undefined;
        },
      };
    };
    return bow({
      drawMin: 0.1, drawMax: 0.75, drawTime: 0.8, top: [0, 0.6, 0.08], bottom: [0, -0.6, 0.08], restZ: 0.08,
      stringColor: '#ff9a4a', speed: (d) => 22 + 48 * d, arrow: makeArrow,
      onLoose(ctx, p, d) {
        if (d < 0.97 || !p) return;
        // full draw: 2 extra arrows at +-5 degrees
        _d.copy(p.vel).normalize(); const sp = p.vel.length();
        _a.copy(p.pos);
        for (const s of [-1, 1]) {
          _b.crossVectors(_d, UP).normalize();
          _n.copy(_d).addScaledVector(_b, s * Math.tan(5 * Math.PI / 180)).normalize();
          shootAgain(ctx, makeArrow(ctx, d), _a, _n, sp);
        }
      },
      onDraw(ctx, d) {
        if (d > 0.5 && ctx.spells?.fx) {
          gripPoint(ctx, 0, 0, -0.1 - 0.5 * d, _p);
          ctx.spells.fx.glows.add(_p.x, _p.y, _p.z, 0.03, 1, 0.45, 0.15, 0.8, 0.9);
        }
      },
    });
  })(),
  model: makeModel((b) => {
    b.paint('#2a1c16', 0, 0.2).bow({ height: 1.25, depth: 0.14, r: 0.018, tipR: 0.009, tipColor: '#ff9a3a' });
    b.paint('#3a2418', 0, 0.1).fistRod(-0.045, 0.05, 0.0215);
    b.paint('#ffa030', 0.8, 0.5);
    b.cone(0.03, 0.14, [0, 0.66, 0.05], [-0.4, 0, 0], 4);       // amber feather limb tips
    b.cone(0.03, 0.14, [0, -0.66, 0.05], [Math.PI + 0.4, 0, 0], 4);
    b.paint('#ff5a20', 1, 0.5).sphere(0.012, [0, 0.1, -0.062]);
  }),
};

// ===================================================================================== siege_crossbow
// Deviations: cocking = other hand (trigger near the rail) pulled 0.35 m back along the rail; accessibility /
// desktop: hold the trigger 0.9 s to cock (click), tap fires. Bolt pierces up to 5 pieces (continue after
// shatter); piece shatter energy 300; bolt impulse on bodies 6 m/s.
const SC = { pull: 0.35, hold: 0.9, maxPierce: 5 };
const crossbow = {
  id: 'siege_crossbow',
  modelOffset: AIM_HOLD, mirrorLeft: true,   // barrel along the XR target ray (the shot line), grip in the fist
  desktopPitch: AIM_DESKTOP_PITCH,
  costMode: 'cast',
  usesGrip: false,
  equip(ctx) { const s = ctx.state; s.cocked = false; s.charge = 0; s.pull0 = null; },
  unequip(ctx) { const s = ctx.state; s.cocked = false; s.charge = 0; s.pull0 = null; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.charge = ctx.state.cocked ? 1 : 0; },
  press(ctx) {
    const s = ctx.state;
    if (s.cocked) { fireBolt(ctx); }
  },
  hold(ctx, dt) {
    const s = ctx.state;
    if (s.cocked) return;
    s.charge = clamp01(ctx.t / SC.hold);
    if (ctx.t >= SC.hold) cock(ctx);
  },
  release(ctx) { if (!ctx.state.cocked) ctx.state.charge = 0; },
  update(ctx, dt) {
    const s = ctx.state, other = ctx.otherHand;
    if (!s.cocked && tracked(ctx) && other?.buttons?.trigger) {
      const trig = other.buttons.trigger.pressed;
      gripDir(ctx, 0, 0, -1, _d);
      if (trig) {
        gripPoint(ctx, 0, 0.1, -0.15, _p);
        if (s.pull0 == null) { if (other.pos.distanceTo(_p) < 0.32) s.pull0 = _a.subVectors(other.pos, _p).dot(_d); }
        else {
          const back = s.pull0 - _a.subVectors(other.pos, _p).dot(_d);
          s.charge = clamp01(back / SC.pull);
          hapticPulse(ctx, 'ratchet', 0.08, 0.1 + 0.3 * s.charge, 10);
          if (back >= SC.pull) { cock(ctx); s.pull0 = null; }
        }
      } else s.pull0 = null;
    }
    if (s.cocked && ctx.spells?.fx) {
      gripPoint(ctx, 0, 0.134, -0.2, _p);
      ctx.spells.fx.glows.add(_p.x, _p.y, _p.z, 0.014, 0.85, 0.9, 1, 0.8, 0.5);
    }
    heldPose(ctx, dt);
  },
};
function cock(ctx) {
  const s = ctx.state;
  s.cocked = true; s.charge = 1;
  ctx.sound('ui_click', null, { volume: 0.9, pitch: 0.55 });
  ctx.sound('equip', null, { volume: 0.5, pitch: 0.7 });
  ctx.haptic(0.8, 50); ctx.otherHand?.haptic?.(0.8, 50);
}
function fireBolt(ctx) {
  const s = ctx.state, g = ctx.game;
  if (!ctx.commit()) { ctx.fizzle('cooldown'); return; }
  s.cocked = false; s.charge = 0;
  gripPoint(ctx, 0, 0.132, -0.3, _p);
  kit.assistDir(g, ctx.owner, ctx.hand.aimPos, ctx.hand.aimDir, 3, 80, _d);
  const opts = {
    style: 'bolt', size: 0.55, radius: 0.05, gravity: 0.15, pierce: SC.maxPierce, stick: true, damage: 50, dmgType: 'impact',
    hitSound: 'stone_hit', color: '#c8ccd4', haloColor: '#9aa4b0', emissive: 0.2, trail: { color: '#dfe6ee', width: 0.035 },
    life: 3, data: { n: 0 },
    onHit(p, hit) {
      const d = p.vel.length() > 0 ? _n.copy(p.vel).normalize() : _n.set(0, 0, -1);
      if (hit.kind === 'combatant' && hit.target && !hit.piece) {
        if (p.authority !== false || hit.target === g.player) hit.target.applyImpulse?.(_a.copy(d).multiplyScalar(6 * (hit.target.mass || 80)));
        burst(g, 'bloodless', hit.point, 0.4);
        return undefined;
      }
      if (hit.piece && p.data.n < SC.maxPierce) {
        p.data.n++;
        g.pieces?.shatter?.(hit.piece, hit.point, 300);
        burst(g, 'stoneChips', hit.point, 0.7);
        g.audio?.play?.('stone_break', hit.point, { volume: 0.7, pitch: 1.2 });
        return 'continue';
      }
      if (hit.kind === 'world') {
        g.pieces?.applyImpulseSphere?.(hit.point, 1.2, 9, { dir: d, coneCos: -1, owner: p.owner });
        burst(g, 'stoneChips', hit.point, 1);
      }
      return undefined;
    },
  };
  shootAgain(ctx, opts, _p, _d, 95);
  ctx.sound('bow_release', _p, { volume: 1, pitch: 0.6 });
  ctx.sound('wood_hit', _p, { volume: 0.7, pitch: 0.5 });
  ctx.haptic(1, 70); ctx.otherHand?.haptic?.(0.7, 50);
  kickBack(ctx);
}
function kickBack(ctx) { try { gripPoint(ctx, 0, 0.11, -0.05, _a); burst(ctx.game, 'muzzle', _a, 0.4, null, '#cfd6e0'); } catch (e) { /* cosmetic */ } }
// AIM_HOLD frame (bolt −Z, top +Y): a pistol crossbow — raked grip in the fist, tiller over the hand (no shoulder
// stock: it would run into the forearm), prod at the front
crossbow.model = makeModel((b) => {
  b.paint('#2e2a28', 0, 0.25).gripFrame((g) => g.rbox(0.03, 0.036, 0.12, 0.5, [0, 0.002, 0.01]));   // grip (in the fist)
  b.rbox(0.026, 0.042, 0.05, 0.3, [0, 0.062, -0.05]);                                            // grip -> tiller
  b.rbox(0.05, 0.042, 0.46, 0.25, [0, 0.093, -0.21]);                                            // tiller
  b.paint('#b08a4a', 0, 0.8).box(0.026, 0.012, 0.42, [0, 0.119, -0.21]);                        // brass rail
  b.paint('#6a727c', 0, 0.9).box(0.62, 0.022, 0.045, [0, 0.1, -0.41]);                          // steel prod
  b.box(0.1, 0.026, 0.055, [0.3, 0.1, -0.37], [0, -0.5, 0]); b.box(0.1, 0.026, 0.055, [-0.3, 0.1, -0.37], [0, 0.5, 0]);
  b.paint('#d8cfa0', 0, 0.3).rod([0.34, 0.1, -0.34], [0, 0.125, -0.05], 0.0025, 0.0025, 4);    // string (cocked)
  b.rod([-0.34, 0.1, -0.34], [0, 0.125, -0.05], 0.0025, 0.0025, 4);
  b.paint('#d8cfa0', 0, 0.8).box(0.03, 0.026, 0.04, [0, 0.13, -0.03]);                          // lever knob / nut
  b.paint('#9a8f80', 0.1, 0.9).cyl(0.009, 0.009, 0.36, [0, 0.133, -0.23], [Math.PI / 2, 0, 0], 8);  // bolt
  b.paint('#3a3a3e', 0, 0.9).cone(0.014, 0.05, [0, 0.133, -0.435], [-Math.PI / 2, 0, 0], 6);      // bolt head
});

// ===================================================================================== frost_pillar_bow
// Deviation: ice spikes are a local ledger entity per impact (max 6 impacts x 4 spikes = 24 alive, oldest removed,
// removed after 25 s); water.freeze handles rivers.
const _qa = new THREE.Quaternion(), _qb = new THREE.Quaternion();
const frostBow = {
  id: 'frost_pillar_bow',
  modelOffset: AIM_HOLD, mirrorLeft: true,   // stave upright across the XR target ray, handle in the fist
  desktopPitch: AIM_DESKTOP_PITCH,
  costMode: 'cast',
  ...bow({
    drawMin: 0.1, drawMax: 0.75, drawTime: 0.8, top: [0, 0.62, 0.08], bottom: [0, -0.62, 0.08], restZ: 0.08,
    stringColor: '#d8f6ff', speed: (d) => 24 + 46 * d,
    arrow(ctx, d) {
      const g = ctx.game, c = ctx;
      return {
        style: 'shard', size: 0.14, radius: 0.06, gravity: 0.5, stick: false, damage: 8 + 10 * d, dmgType: 'cold',
        status: { frozen: 2 }, hitSound: 'ice_crack', color: '#c8f2ff', haloColor: '#7fd8ff', emissive: 0.7,
        trail: { color: '#9be8ff', width: 0.035 }, particles: { type: 'frost', rate: 20, size: [0.04, 0.08] },
        onHit(p, hit) {
          const pt = hit.point;
          burst(g, 'iceHit', pt, 0.8, null, '#9be8ff');
          g.vfx?.ring?.(pt, hit.normal, { color: 0x9be8ff, radius: 1.6, life: 0.35, width: 0.12 });
          g.worldFX?.cold?.(pt, 2.5, 0.8, p.owner);
          g.audio?.play?.('glass_break', pt, { volume: 0.5, pitch: 1.5 });
          if (hit.kind === 'water') { g.water?.freeze?.(pt, 2 + 3 * d, p.owner); return undefined; }
          if (hit.kind === 'world' && !hit.target && g.pieces?.spawnBox) {
            const ars = arsenalOf(g); if (!ars) return undefined;
            const n = hit.normal ? _n.copy(hit.normal) : _n.set(0, 1, 0);
            const base = _a.copy(pt);
            const h = 1.2 + 1.4 * d, list = [];
            for (let i = 0; i < 4; i++) {
              const ang = i * Math.PI / 2 + 0.4, tilt = i === 0 ? 0 : 0.4;
              // fan direction: normal tilted toward a tangent
              _b.set(Math.cos(ang), 0, Math.sin(ang));
              _b.addScaledVector(n, -_b.dot(n));
              if (_b.lengthSq() < 1e-4) _b.set(1, 0, 0).addScaledVector(n, -n.x);
              _b.normalize();
              _d.copy(n).addScaledVector(_b, Math.tan(tilt)).normalize();
              _qa.setFromUnitVectors(Y, _d);
              _p.copy(base).addScaledVector(n, 0.03).addScaledVector(_d, h * 0.5 - 0.1);
              // never encase the shooter: skip a pillar whose (tilt-widened) bounds touch the player capsule
              const wide = 0.5 + h * Math.abs(Math.sin(tilt));
              if (overlapsPlayer(g, _p, _sz.set(wide, h, wide), 0.1)) continue;
              const sp = g.pieces.spawnBox({ pos: _p.clone(), size: _sz.set(0.5, h, 0.5), quat: _qa.clone(), material: 'ice', static: true });
              if (sp) list.push(sp);
            }
            if (list.length) ars.entities.spawn(c, {
              key: 'frost_spikes', cap: 6, life: 25, pos: pt, data: { list },
              end(e) { for (const sp of e.data.list) g.pieces?.remove?.(sp); },
            });
          }
          return undefined;
        },
      };
    },
    onFullDraw(ctx) { ctx.haptic(0.5, 40); },
    onDraw(ctx, d) {
      if (d > 0.8 && ctx.spells?.fx && ready(ctx, 'mist', 0.12)) { gripPoint(ctx, 0, 0, 0, _p); ctx.game.particles?.emit?.('mist', _p, 1, null); }
    },
  }),
  model: makeModel((b) => {
    b.paint('#bff0ff', 0.35, 0.95).bow({ height: 1.3, depth: 0.15, r: 0.02, tipR: 0.01, tipColor: '#e8fbff' });
    b.paint('#c8d0d8', 0, 0.8).fistRod(-0.045, 0.05, 0.0225);
    b.paint('#e8fbff', 0.6, 0.9).cone(0.018, 0.1, [0, 0.68, 0.06], [-0.3, 0, 0], 5); b.cone(0.018, 0.1, [0, -0.68, 0.06], [Math.PI + 0.3, 0, 0], 5);
  }),
};
const _sz = new THREE.Vector3();

// ===================================================================================== thunder_thread_bow
// Deviation: wake samples are driven by an entity following the arrow on the shooter's machine (every 3 m,
// max 16), not by a projectile update hook; shock damage / shatter are local-authority only.
const TT = { r: 2.6, step: 3, max: 16 };
const thunderBow = {
  id: 'thunder_thread_bow',
  modelOffset: AIM_HOLD, mirrorLeft: true,   // stave upright across the XR target ray, handle in the fist
  desktopPitch: AIM_DESKTOP_PITCH,
  costMode: 'cast',
  ...bow({
    drawMin: 0.1, drawMax: 0.75, drawTime: 0.7, top: [0, 0.6, 0.06], bottom: [0, -0.6, 0.06], restZ: 0.06,
    stringColor: '#e0d6ff', speed: (d) => 35 + 65 * d,
    arrow(ctx, d) {
      const g = ctx.game;
      return {
        style: 'bolt', size: 0.5, radius: 0.04, gravity: 0.3, pierce: 2, stick: true, damage: 8 + 10 * d, dmgType: 'shock',
        hitSound: 'arrow_hit', color: '#f0eaff', haloColor: '#a890ff', emissive: 0.9, trail: { color: '#c9b8ff', width: 0.02 },
        onHit(p, hit) {
          kit.shockAs(g, p.owner, p.authority, hit.point, 3, 10);
          burst(g, 'shockHit', hit.point, 0.8, null, '#c9b8ff');
          return undefined;
        },
      };
    },
    onLoose(ctx, p, d) {
      if (d < 0.8 || !p) return;
      const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
      ars.entities.spawn(ctx, {
        key: 'thunder_wake', cap: 4, life: 3, pos: p.pos, data: { p, seed: p.seed, last: 0, n: 0, hit: [] },
        update(e) {
          // p.seed is re-rolled on every pooled spawn: a changed seed means the slot now holds another projectile
          const pr = e.data.p; if (!pr || !pr.alive || pr.seed !== e.data.seed) return false;
          e.pos.copy(pr.pos);
          while (pr.travelled - e.data.last >= TT.step && e.data.n < TT.max) {
            e.data.last += TT.step; e.data.n++;
            wakeSample(e, pr);
          }
          return e.data.n < TT.max;
        },
      });
    },
    onFullDraw(ctx) { ctx.haptic(0.5, 40); },
  }),
  model: makeModel((b) => {
    b.paint('#d8d2f0', 0.2, 1).bow({ height: 1.15, depth: 0.12, r: 0.013, tipR: 0.007, tipColor: '#ffffff' });
    b.paint('#403a58', 0, 0.5).fistRod(-0.045, 0.05, 0.0175);
    b.paint('#b8a0ff', 0.9, 0.8);
    for (const s of [1, -1]) {
      b.cone(0.012, 0.09, [-0.025, s * 0.59, 0.05], [s > 0 ? -0.4 : Math.PI + 0.4, 0, 0.35], 4);
      b.cone(0.012, 0.09, [0.025, s * 0.59, 0.05], [s > 0 ? -0.4 : Math.PI + 0.4, 0, -0.35], 4);
    }
  }),
};
function wakeSample(e, p) {
  const g = e.ctx.game, owner = e.owner, pos = p.pos, ctx = e.ctx;
  _d.copy(p.vel); if (_d.lengthSq() > 1e-6) _d.normalize();
  g.worldFX?.impulse?.(pos, TT.r, 6, { owner, breakStatic: false });
  for (const c of g.combatants()) {
    if (c === owner || !c.alive || e.data.hit.indexOf(c) >= 0) continue;
    if (owner && g.isHostile && !g.isHostile(owner, c)) continue;
    if (c.position.distanceTo(pos) > TT.r) continue;
    e.data.hit.push(c);
    kit.hurtAs(g, owner, ctx.authority, c, 9, 'shock', c.center || c.position, _d);
    if (c.status) c.status.shock = Math.max(c.status.shock || 0, 0.8);
  }
  g.projectiles?.deflect?.(pos, TT.r, null, 1, owner);
  g.grass?.push?.(pos, TT.r, 1);
  let n = 0;
  g.pieces?.forEachInSphere?.(pos, TT.r, (pc) => {
    if (n >= 2 || !pc.alive) return;
    if ((pc.frozen || 0) > 0.5 || pc.material?.brittle) { n++; g.pieces.shatter(pc, pos, 150); burst(g, 'glassShards', pc.position, 0.6); }
  });
  g.vfx?.ring?.(pos, _d, { color: 0xd8ccff, radius: TT.r, life: 0.25, width: 0.1 });
  burst(g, 'shockHit', pos, 0.4, null, '#c9b8ff');
  g.audio?.play?.('lightning', pos, { volume: 0.3, pitch: 0.7 + 0.04 * e.data.n });
}

// ===================================================================================== petal_scatter_blaster
// Deviations: pellets are 9 'orb' projectiles (one per shot via the gun archetype, 8 more in onShot);
// blast-jump = one discrete addVelocity(+7 up) when the muzzle points > 55 deg below horizontal, fall damage
// refunded for 3 s via player.noFallDamageUntil (local player only).
const PB = { pellets: 9, spread: 6.5, braced: 3.5, brace: 0.3, jump: 7, jumpAngle: 0.819 };
const petal = {
  id: 'petal_scatter_blaster',
  modelOffset: AIM_HOLD, mirrorLeft: true,   // barrel along the XR target ray (the shot line), grip in the fist
  desktopPitch: AIM_DESKTOP_PITCH,
  ...gun({
    muzzle: [0, 0.098, -0.3], speed: 60, ammo: 2, reload: 1.6, flick: 2.5, assist: 3, recoil: [0.08, 0.6, 0.9, 60],
    sound: 'explosion_small', pitch: 1.3, volume: 0.7, flash: '#ff9a5c',
    cell: { from: [-0.014, 0.131, -0.025], to: [0.014, 0.131, -0.025] },
    projectile(ctx) {
      const braced = isBraced(ctx);
      ctx.state._spreadNow = braced ? PB.braced : PB.spread;
      return pellet(braced);
    },
    onShot(ctx, p) {
      const g = ctx.game, braced = isBraced(ctx);
      gripPoint(ctx, 0, 0.098, -0.3, _p);
      _d.copy(p ? _a.copy(p.vel).normalize() : ctx.hand.aimDir);
      const o = pellet(braced);
      for (let i = 1; i < PB.pellets; i++) shootAgain(ctx, o, _p, _d, 60 * (0.9 + 0.2 * ((i * 37) % 10) / 10));
      g.worldFX?.impulse?.(_p, 5, 14, { dir: _d, coneCos: 0.9, owner: ctx.owner, breakStatic: true });
      burst(g, 'smokePlume', _p, 0.4, _d); burst(g, 'emberShower', _p, 0.3, _d, '#ffb070');
      ctx.sound('wood_hit', _p, { volume: 0.6, pitch: 0.8 });
      // blast jump
      if (ctx.local && ctx.owner === g.player && _d.y < -PB.jumpAngle && g.player?.alive) {
        g.player.addVelocity(_n.set(0, PB.jump, 0));
        g.player.noFallDamageUntil = Math.max(g.player.noFallDamageUntil ?? -1, g.time.now + 3);
        burst(g, 'dustPuff', ctx.hand.pos, 0.6);
      }
    },
  }),
  // AIM_HOLD frame (barrels −Z, top +Y): raked walnut grip in the fist, copper breech above the thumb web
  model: makeModel((b) => {
    b.paint('#6a4a2e', 0, 0.2).gripFrame((g) => g.rbox(0.031, 0.037, 0.12, 0.45, [0, 0.002, 0.01]));   // walnut grip
    b.paint('#b8733a', 0.05, 0.85).rbox(0.028, 0.04, 0.05, 0.3, [0, 0.063, -0.05]);                     // copper frame
    b.rbox(0.068, 0.056, 0.08, 0.2, [0, 0.1, -0.025]);                                                    // copper breech
    b.paint('#3a3a40', 0, 0.9);
    b.cyl(0.024, 0.024, 0.24, [-0.025, 0.098, -0.18], [Math.PI / 2, 0, 0], 12); b.cyl(0.024, 0.024, 0.24, [0.025, 0.098, -0.18], [Math.PI / 2, 0, 0], 12);
    b.paint('#141418', 0, 0.2).cyl(0.016, 0.016, 0.242, [-0.025, 0.098, -0.18], [Math.PI / 2, 0, 0], 10); b.cyl(0.016, 0.016, 0.242, [0.025, 0.098, -0.18], [Math.PI / 2, 0, 0], 10);
    b.paint('#ff9a5c', 0.5, 0.6);
    for (const x of [-0.025, 0.025]) for (let i = 0; i < 6; i++) {
      const a = i * Math.PI / 3;
      b.cone(0.011, 0.045, [x + Math.cos(a) * 0.028, 0.098 + Math.sin(a) * 0.028, -0.315], [-Math.PI / 2 - Math.sin(a) * 0.4, 0, Math.cos(a) * 0.4], 3);
    }
  }),
};
function isBraced(ctx) {
  if (desktop(ctx)) return true;
  const o = ctx.otherHand; if (!o) return false;
  gripPoint(ctx, 0, 0.098, -0.2, _a);
  return o.pos.distanceTo(_a) < PB.brace;
}
function pellet(braced) {
  return {
    style: 'orb', size: 0.04, radius: 0.05, gravity: 0.1, life: 0.35, damage: 5, dmgType: 'impact', color: '#ffc080', haloColor: '#ff8a40',
    emissive: 0.8, spread: braced ? PB.braced : PB.spread, hitSound: 'wood_hit', trail: { color: '#ff9a5c', width: 0.02 },
    
  };
}

// ===================================================================================== rune_seal_cannon
// Deviations: recoil is a 3 m/s horizontal addVelocity opposite the aim (local player, unbraced only); desktop
// counts as braced. Charge circle drawn with per-frame glows (no vfx handle).
const RUNES = [
  { name: '爆', color: '#ff5a6e', rgb: [1, 0.35, 0.43] },
  { name: '氷', color: '#7fe0ff', rgb: [0.5, 0.88, 1] },
  { name: '雷', color: '#b09aff', rgb: [0.69, 0.6, 1] },
];
const RC = { charge: 1.2, tap: 0.25 };
const cannon = {
  id: 'rune_seal_cannon',
  modelOffset: AIM_HOLD, mirrorLeft: true,   // barrel along the XR target ray (the shot line), grip in the fist
  desktopPitch: AIM_DESKTOP_PITCH,
  costMode: 'cast',
  equip(ctx) { const s = ctx.state; s.rune = s.rune || 0; s.charge = 0; s.armed = false; },
  unequip(ctx) { ctx.state.charge = 0; ctx.state.armed = false; heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.charge = 0; ctx.state.armed = false; },
  press(ctx) { ctx.state.armed = true; },
  hold(ctx, dt) {
    const s = ctx.state;
    if (!s.armed) return;
    s.charge = ctx.t < RC.tap ? 0 : clamp01((ctx.t - RC.tap) / (RC.charge - RC.tap));
    if (s.charge > 0) hapticPulse(ctx, 'charge', 0.1, 0.1 + 0.4 * s.charge, 12);
    if (s.charge >= 1 && !s.full) { s.full = true; ctx.haptic(0.7, 50); ctx.sound('magic_generic', null, { volume: 0.5, pitch: 1.6 }); }
  },
  release(ctx) {
    const s = ctx.state, was = s.armed, full = s.charge >= 1;
    s.armed = false; s.full = false;
    if (!was || ctx.cancelled) { s.charge = 0; return; }
    if (ctx.t < RC.tap) {                                   // tap: cycle the rune
      s.rune = (s.rune + 1) % 3; s.charge = 0;
      ctx.sound('ui_click', null, { volume: 0.7, pitch: 0.8 + 0.3 * s.rune }); ctx.haptic(0.4, 25);
      ctx.game.vfx?.floatText?.(ctx.hand.pos, RUNES[s.rune].name, RUNES[s.rune].color, 0.3);
      return;
    }
    s.charge = 0;
    if (!full) { ctx.sound('fizzle', null, { volume: 0.3 }); return; }
    fireCannon(ctx);
  },
  update(ctx, dt) {
    const s = ctx.state, fx = ctx.spells?.fx, R = RUNES[s.rune || 0];
    if (fx) {
      const c = s.charge || 0, t = ctx.game.time.now;
      gripPoint(ctx, 0, 0.14, -0.72, _p);
      // three rune sparks orbit the muzzle (always: show the selected rune; bigger while charging)
      gripDir(ctx, 1, 0, 0, _a); gripDir(ctx, 0, 1, 0, _b);
      for (let i = 0; i < 3; i++) {
        const an = t * (2 + 5 * c) + i * 2.094, r = 0.06 + 0.06 * c;
        fx.glows.add(_p.x + (_a.x * Math.cos(an) + _b.x * Math.sin(an)) * r, _p.y + (_a.y * Math.cos(an) + _b.y * Math.sin(an)) * r,
          _p.z + (_a.z * Math.cos(an) + _b.z * Math.sin(an)) * r, 0.012 + 0.012 * c, R.rgb[0], R.rgb[1], R.rgb[2], 0.8, 0.8);
      }
      if (c > 0) fx.glows.add(_p.x, _p.y, _p.z, 0.04 + 0.08 * c, R.rgb[0], R.rgb[1], R.rgb[2], 0.5 + 0.5 * c, 1);
    }
    heldPose(ctx, dt);
  },
  onExecute() {},
};
function fireCannon(ctx) {
  const s = ctx.state, g = ctx.game, rune = s.rune || 0, R = RUNES[rune];
  if (!ctx.commit()) { ctx.fizzle('cooldown'); return; }
  const braced = isBracedCannon(ctx);
  gripPoint(ctx, 0, 0.14, -0.76, _p);
  kit.assistDir(g, ctx.owner, ctx.hand.aimPos, ctx.hand.aimDir, 3, 80, _d);
  if (!braced) {
    const e = 6 * Math.PI / 180;
    _d.x += (Math.random() - 0.5) * 2 * e; _d.y += (Math.random() - 0.5) * 2 * e; _d.z += (Math.random() - 0.5) * 2 * e; _d.normalize();
  }
  const opts = {
    style: 'rock', size: 0.3, radius: 0.3, gravity: 0.5, life: 6, color: R.color, haloColor: R.color, emissive: 0.7,
    trail: { color: R.color, width: 0.2, core: 0.5 }, hitSound: null, sound: null,
    explode: rune === 0 ? { radius: 4.5, damage: 40, force: 16, crater: 1.2, fire: 1, vfx: 'fire' }
      : rune === 1 ? { radius: 5, damage: 18, force: 6, cold: 1, vfx: 'ice' } : undefined,
    onHit(p, hit) {
      const pt = hit.point;
      if (rune === 1) { g.water?.freeze?.(pt, 6, p.owner); g.worldFX?.cold?.(pt, 5, 0.8, p.owner); burst(g, 'iceHit', pt, 1.5, null, R.color); }
      else if (rune === 2) {
        kit.shockAs(g, p.owner, p.authority, pt, 6.5, 24); g.worldFX?.wet?.(pt, 4, p.owner);
        burst(g, 'shockHit', pt, 1.6, null, R.color); g.audio?.play?.('lightning', pt, { volume: 0.9, pitch: 0.7 });
      } else g.audio?.play?.('explosion_big', pt, { volume: 1 });
      g.vfx?.ring?.(pt, hit.normal, { color: new THREE.Color(R.color).getHex(), radius: 5, life: 0.4, width: 0.3 });
      return undefined;
    },
  };
  shootAgain(ctx, opts, _p, _d, 30);
  ctx.sound('explosion_big', _p, { volume: 0.8, pitch: 1.3 });
  ctx.sound('gun_shot', _p, { volume: 0.7, pitch: 0.5 });
  ctx.haptic(1, 90); ctx.otherHand?.haptic?.(0.8, 70);
  burst(g, 'muzzle', _p, 0.8, _d, R.color); burst(g, 'smokePlume', _p, 0.6, _d);
  if (!braced && ctx.local && g.player?.alive && ctx.owner === g.player) {
    g.player.addVelocity(_n.set(-_d.x * 3, 0, -_d.z * 3));
  }
}
function isBracedCannon(ctx) {
  if (desktop(ctx)) return true;
  const o = ctx.otherHand; if (!o) return false;
  gripPoint(ctx, 0, 0.03, -0.42, _a);
  return o.pos.distanceTo(_a) < 0.3;
}
// AIM_HOLD frame (barrel −Z, top +Y): a hand cannon — raked grip in the fist, the hex barrel rides above the hand
// (no shoulder stock: it would run into the forearm), fore-grip for the bracing hand under the barrel
cannon.model = makeModel((b) => {
  b.paint('#3a2e28', 0, 0.2).gripFrame((g) => g.rbox(0.033, 0.039, 0.12, 0.45, [0, 0.002, 0.01]));   // grip (in the fist)
  b.rbox(0.03, 0.06, 0.05, 0.3, [0, 0.072, -0.05]);                                                   // grip -> barrel
  b.paint('#4a4e58', 0, 0.9).cyl(0.05, 0.06, 0.74, [0, 0.14, -0.38], [Math.PI / 2, 0, 0], 6);          // hex barrel
  b.paint('#2a2c32', 0, 0.6).cyl(0.064, 0.064, 0.09, [0, 0.14, -0.015], [Math.PI / 2, 0, 0], 6);        // breech block
  b.paint('#121216', 0, 0.2).cyl(0.034, 0.034, 0.742, [0, 0.14, -0.38], [Math.PI / 2, 0, 0], 12);       // bore
  b.paint('#6a5a40', 0, 0.3).rbox(0.04, 0.1, 0.05, 0.3, [0, 0.05, -0.42]);                             // fore-grip
  const cols = ['#ff5a6e', '#7fe0ff', '#b09aff'];
  for (let i = 0; i < 3; i++) b.paint(cols[i], 0.8, 0.8).torus(0.072, 0.008, [0, 0.14, -0.25 - i * 0.18], null, Math.PI * 2, 20, 5);
});

export default [shortbow, flameBow, crossbow, frostBow, thunderBow, petal, cannon];
