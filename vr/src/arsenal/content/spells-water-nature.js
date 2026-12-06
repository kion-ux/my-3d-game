// Water + nature spells (arsenal content; see docs/ARSENAL-IMPL.md):
//   tide_orb        潮玉     gather a wobbling water orb (scoop from the river for a huge one), lob it to soak / douse
//   torrent_jet     奔流     channel: ballistic fire-hose stream that pushes, soaks, erodes; point down to hover
//   foam_drifters   泡沫     wave the hand like a bubble wand: drifting bubbles that pop on enemies and swallow shots
//   water_raiment   水衣     pour water over yourself: 15 s fire-proof wet cloak that cushions the first big hit
//   breaker_wave    砕波     scoop upward: a curling wall of water rolls 24 m over the terrain carrying enemies
//   bramble_garden  茨庭     sower's fling: 5 seeds grow thorny wooden clumps that slow and cut (and burn well)
//   sudden_grove    芽吹     pull a real tree out of the ground (cover, fuel, launch pad), reforesting the area
//   puffball_haze   胞子霧   lobbed puffball bursts into a spore cloud that detonates when fire reaches it
//   puppet_ivy      傀儡蔦   seed an enemy and hold its strings: it fights for your team until released
// Spells: no held models (the default crystal shows the glyph); feedback = glows, particles, sounds, haptics.
import * as THREE from 'three';
import {
  kit, desktop, tracked, isLocalPlayer, motion, arsenalOf, aimSurface, groundAt, forEachCombatant, hurt, shove, heal,
  burst, glow, line, hapticPulse, ready, throwVelocity, terrainEdit, pieceAlive, overlapsPlayer, channel, fxCtx,
  headOf, heldPose, clamp, clamp01, startCooldown,
} from '../lib/index.js';

const _p = new THREE.Vector3(), _d = new THREE.Vector3(), _v = new THREE.Vector3(), _o = new THREE.Vector3();
const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _h = new THREE.Vector3(), _s = new THREE.Vector3();
const _ap = new THREE.Vector3(), _q = new THREE.Quaternion(), _e = new THREE.Euler();
const UP = new THREE.Vector3(0, 1, 0);
const TAU = Math.PI * 2;
const _cl = [];

// ------------------------------------------------------------------------------------------ local helpers
/** Status with the authority rule (remote replays only touch the local player). */
function setStatus(ctx, c, key, v) {
  if (!c || !c.status || (ctx.authority === false && c !== ctx.game.player)) return;
  c.status[key] = Math.max(c.status[key] || 0, v);
}
/** Hostiles whose FEET are within r (horizontal) of a ground point: cb(c, aimPoint). No allocation. */
function forEachOnGround(ctx, pos, r, cb) {
  const g = ctx.game, owner = ctx.owner, list = kit.combatantsCopy(g, _cl);
  let n = 0;
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (!c.alive || c === owner || (owner && !g.isHostile(owner, c)) || !c.position) continue;
    const dx = c.position.x - pos.x, dz = c.position.z - pos.z, rr = r + (c.radius || 0.4);
    if (dx * dx + dz * dz > rr * rr) continue;
    const dy = c.position.y - pos.y;
    if (dy < -1.6 - r || dy > 1.5) continue;
    kit.aimPointOf(c, _ap); n++;
    cb(c, _ap);
  }
  return n;
}
/** Horizontal aim direction (desktop: view, VR: hand). */
function flatAim(ctx, out) {
  const g = ctx.game;
  const ad = desktop(ctx) && g.rig ? g.rig.headForward : (ctx.hand ? ctx.hand.aimDir : _v.set(0, 0, -1));
  out.set(ad.x, 0, ad.z);
  if (out.lengthSq() < 1e-4) out.set(0, 0, -1);
  return out.normalize();
}
/** Render procedural sounds at equip time (outside the frame loop); see spells-fire-frost.js. */
const WORLD_SND = ['explosion_small', 'explosion_big', 'stone_break', 'wood_break', 'glass_break', 'stone_hit', 'wood_hit', 'splash'];
function warmSounds(ctx, names) {
  try { ctx.game.audio?.prewarm?.([...names, ...WORLD_SND]); } catch (e) { /* audio optional */ }
}
const P_OPTS = (o) => ({ dir: new THREE.Vector3(0, 1, 0), spread: 0.5, speed: [0.5, 2], size: [0.1, 0.2], life: [0.3, 0.6], ...o });
/** Throttle shared by impact-time terrain paints that have no HandCtx (projectile callbacks, buffs). */
let _paintT = -1;
function paintOk(g, gap = 0.25) {
  const t = g.time?.now ?? 0;
  if (t - _paintT < gap && t >= _paintT) return false;
  _paintT = t; return true;
}
function removeMesh(m) { if (m && m.parent) m.parent.remove(m); }
/** Per-owner throttle usable from execute / entity callbacks (replay contexts have no hand state). */
const _otm = new WeakMap(), _NOOWNER = {};
function ownerReady(g, owner, key, s) {
  const o = owner || _NOOWNER;
  let tm = _otm.get(o); if (!tm) { tm = {}; _otm.set(o, tm); }
  const t = g.time?.now ?? 0;
  if (t - (tm[key] ?? -1e9) < s && t >= (tm[key] ?? -1e9)) return false;
  tm[key] = t; return true;
}

const WATER_DROP = P_OPTS({ dir: new THREE.Vector3(0, -1, 0), spread: 0.3, speed: [0.2, 0.9], size: [0.03, 0.06], life: [0.3, 0.6], color: 0x9fdcff });
const WATER_SPRAY = P_OPTS({ spread: 0.6, speed: [1, 3], size: [0.04, 0.09], life: [0.3, 0.6], color: 0xcfefff });

// ===================================================================================== tide_orb
// Deviations: the orb's radius R is gathered 0.3 -> 1.0 m in 1.2 s (aiming at water within 10 m: up to 2 m in
// 0.8 s, with water.disturb + spray rising from the surface); the held orb is a glow sphere (no extra mesh) that
// floats above the palm once R > 0.6 and is pushed forward away from the face. Impact push 3-10 m/s (velocity
// change), 6 + 12 R damage; the wet terrain paint is throttled. Sounds 'splash' (water_gather gurgle n/a).
const TIDE = { rMin: 0.3, rMax: 1.0, rRiver: 2.0, tCharge: 1.2, tRiver: 0.8, vMin: 14, vMax: 24 };
const TIDE_COL = new THREE.Color('#4db8ff'), TIDE_CORE = new THREE.Color('#e8f8ff');
const TIDE_SCOOP = P_OPTS({ spread: 0.35, speed: [1.5, 3.5], size: [0.06, 0.12], life: [0.4, 0.7], color: 0xbfe6ff });
const TIDE_IMP = { owner: null, damage: 0, up: 0.3, breakStatic: false };
let _tideFc = null;
function tideAlly(c) { if (c.status && (_tideFc.authority !== false || c === _tideFc.game.player)) c.status.burn = 0; }

function tideOrbPos(ctx, out) {
  const st = ctx.state, R = st.R || TIDE.rMin;
  if (desktop(ctx)) { ctx.origin(out, 0.35 + R * 0.6); return out; }
  ctx.origin(out, 0.06);
  if (R > 0.6) out.y += 0.3 + R * 0.6;
  // keep the orb out of the face: push it forward along the view if it gets near the head
  headOf(ctx, _h);
  const near = R + 0.5;
  if (out.distanceToSquared(_h) < near * near) {
    flatAim(ctx, _a);
    _b.subVectors(out, _h); _b.y = 0;
    const along = _b.dot(_a);
    out.addScaledVector(_a, Math.max(0, near - along));
  }
  return out;
}
function tideHit(p, hit) {
  const d = p.data; if (!d) return undefined;
  const fc = d.fc, g = fc.game, R = d.R;
  _a.copy(hit.point || p.pos);
  const wr = 2 + 3 * R;
  g.worldFX?.wet?.(_a, wr, fc.owner);
  g.fire?.extinguish?.(_a, wr);
  TIDE_IMP.owner = fc.owner; TIDE_IMP.damage = p.authority ? 6 + 12 * R : 0; TIDE_IMP.breakStatic = R > 1.2;
  g.worldFX?.impulse?.(_a, 1.5 + 2 * R, Math.min(10, 3 + 3.5 * R), TIDE_IMP);
  const t = g.terrain;
  if (t && paintOk(g)) t.paint(_a.x, _a.z, 1 + 1.5 * R, 'wet', 1, 'max');
  g.water?.splash?.(_a, 0.5 + R);
  _tideFc = fc;
  forEachCombatant(fc, _a, wr, tideAlly, { friends: true, self: true });
  burst(g, 'splash', _a, 0.6 + R);
  g.vfx?.ring?.(_a, null, { color: 0x7fd0ff, radius: wr * 0.8, life: 0.5, width: 0.3 });
  g.audio?.play?.('splash', _a, { volume: clamp(0.5 + R * 0.4, 0.5, 1.2), pitch: 1.3 - 0.25 * R });
  return undefined;
}
const tideOrb = {
  id: 'tide_orb',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['splash', 'whoosh']); },
  press(ctx) {
    const st = ctx.state;
    st.armed = true; st.R = TIDE.rMin; st.river = false; st.charge = 0;
    if (!st.wp) st.wp = new THREE.Vector3();
    ctx.sound('splash', null, { volume: 0.3, pitch: 1.6 });
    if (!ctx.local) { st.R = 0.7; tideThrow(ctx); }
  },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.armed) return;
    const g = ctx.game;
    if (ready(ctx, 'tscan', 0.15)) {
      const s = aimSurface(ctx, 10, kit.Q.ground);
      st.river = !!(s && g.terrain && g.terrain.isWater(s.point.x, s.point.z));
      if (st.river) st.wp.copy(s.point);
    }
    const max = st.river ? TIDE.rRiver : TIDE.rMax;
    const rate = st.river ? (TIDE.rRiver - TIDE.rMin) / TIDE.tRiver : (TIDE.rMax - TIDE.rMin) / TIDE.tCharge;
    if (st.R < max) st.R = Math.min(max, st.R + rate * dt);
    st.charge = clamp01((st.R - TIDE.rMin) / (TIDE.rRiver - TIDE.rMin) * 1.5);
    tideOrbPos(ctx, _p);
    const wob = 1 + 0.06 * Math.sin(ctx.t * 9);
    glow(ctx, _p, st.R * wob, TIDE_COL, 0.55, 0.25);
    _o.copy(_p); _o.y += st.R * 0.3; _o.x += st.R * 0.15;
    glow(ctx, _o, st.R * 0.3, TIDE_CORE, 0.5, 0.8);
    const P = g.particles;
    if (P && Math.random() < dt * (6 + 6 * st.R)) { _o.copy(_p); _o.y -= st.R * 0.8; P.emit('water', _o, 1, WATER_DROP); }
    if (st.river) {
      if (ready(ctx, 'tdist', 0.3)) { g.water?.disturb?.(st.wp, 1); ctx.sound('splash', st.wp, { volume: 0.25, pitch: 0.7 }); }
      if (P && Math.random() < dt * 25) { TIDE_SCOOP.dir.subVectors(_p, st.wp).normalize(); P.emit('water', st.wp, 1, TIDE_SCOOP); }
      hapticPulse(ctx, 'scoop', 0.12, 0.25, 15);
    } else hapticPulse(ctx, 'gather', 0.25, 0.12, 10);
  },
  release(ctx) {
    const st = ctx.state; if (!st.armed) return;
    if (ctx.cancelled) { st.armed = false; st.charge = 0; return; }
    tideThrow(ctx);
  },
  cancel(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, P = g.projectiles; if (!P?.spawn) return;
    const R = clamp(pl.extra?.R ?? 0.5, TIDE.rMin, TIDE.rRiver);
    _v.copy(pl.dir).multiplyScalar(clamp(pl.power || TIDE.vMin, TIDE.vMin, TIDE.vMax));
    const p = P.spawn('custom', pl.origin, _v, ctx.owner, {
      style: 'orb', radius: 0.12 + 0.22 * R, size: 0.15 + 0.3 * R, color: '#5cc0ff', haloColor: '#bfe8ff', emissive: 0.45,
      gravity: 1, life: 4, trail: { color: '#8fd4ff', width: 0.06 + 0.1 * R, core: 0.4 },
      particles: { type: 'water', rate: 18 + 14 * R, size: [0.04, 0.1], color: '#bfe8ff' }, spin: 2, data: null, onHit: tideHit,
    });
    if (p) { p.authority = ctx.authority !== false; p.data = { fc: fxCtx(ctx), R }; }
    g.audio?.play?.('whoosh', pl.origin, { volume: 0.5, pitch: 1.2 - 0.2 * R });
  },
};
function tideThrow(ctx) {
  const st = ctx.state;
  st.armed = false; st.charge = 0;
  const R = st.R || TIDE.rMin;
  const sp = clamp(throwVelocity(ctx, _d, TIDE.vMin + 4 * (1 - R / 2), 1.6, TIDE.vMax), TIDE.vMin, TIDE.vMax);
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  tideOrbPos(ctx, _p);
  ctx.haptic(0.6, 50);
  ctx.cast(_p, _d, sp, { R: Math.round(R * 100) / 100 });
}

// ===================================================================================== torrent_jet
// Deviations: each 0.1 s tick is replicated with ctx.cast; the stream is a 22 m/s parabola sampled in 8 ray
// segments (max ~16 m); at the first hit: worldFX.impulse r 1.2 / 2 m/s (2.8 braced), wet r 1.5, extinguish
// r 1.8; combatants along the stream take 1 impact per tick (10 dps, 14 braced) + a 1.2 m/s shove. Erosion: one
// terrain.crater(0.8, 0.12) at most every 0.5 s (terrainEdit). Hover: aiming > 60 deg down eases the local
// player's vertical speed toward +1.4 m/s (2 braced) via setVelocity (Player motion API) instead of pulsed
// applyImpulse, with fall damage off while hovering and 3 s after. Sounds 'frost_loop' low (hose_roar n/a),
// 'fizzle' on fire, 'splash' at the impact.
const JET = { v: 22, samples: 8, maxT: 0.75, interval: 0.1, dps: 10, hover: 1.4 };
const JET_EX = { j: 1 };
const JET_COL = new THREE.Color('#3aa6f5'), JET_FOAM = new THREE.Color('#e8f6ff'), JET_FOAM2 = new THREE.Color('#8fd0ff');
const JET_IMP = { dir: null, owner: null, damage: 0, up: 0.2 };
const JET_DROP = P_OPTS({ spread: 0.5, speed: [0.5, 2], size: [0.05, 0.1], life: [0.25, 0.5], color: 0xbfe6ff });
const _arc = []; for (let i = 0; i <= JET.samples; i++) _arc.push(new THREE.Vector3());
let _jctx = null, _jdir = null, _jpow = 1;
function jetHitC(c, p) { hurt(_jctx, c, JET.dps * JET.interval * _jpow, 'impact', p, _jdir); shove(_jctx, c, _jdir, 1.2 * _jpow, 0.2); setStatus(_jctx, c, 'wet', 1); }
/** Fill _arc from origin/dir; returns the parameter (0..1) where the stream stops, writes the hit point to out. */
function jetArc(g, o, dir, owner, out, rays) {
  const G = 9.81, dt = JET.maxT / JET.samples;
  _arc[0].copy(o);
  let stop = 1, hitKind = 0;
  for (let i = 1; i <= JET.samples; i++) {
    const t = i * dt;
    _arc[i].set(o.x + dir.x * JET.v * t, o.y + dir.y * JET.v * t - 0.5 * G * t * t, o.z + dir.z * JET.v * t);
    if (!rays) continue;
    _s.subVectors(_arc[i], _arc[i - 1]);
    const len = _s.length(); if (len < 1e-4) continue;
    _s.divideScalar(len);
    const hit = kit.raycast(g, _arc[i - 1], _s, len, kit.Q.world, owner);
    if (hit) { out.copy(hit.point); _arc[i].copy(hit.point); stop = i / JET.samples; hitKind = hit.owner && hit.owner.kind === 'terrain' ? 2 : 1; return stop + hitKind * 10; }
  }
  out.copy(_arc[JET.samples]);
  return 1;
}
const torrentJet = {
  id: 'torrent_jet',
  costMode: 'channel',
  equip(ctx) { warmSounds(ctx, ['frost_loop', 'fizzle', 'splash']); },
  ...channel({
    interval: JET.interval, sound: 'frost_loop', volume: 0.55, pitch: () => 0.55,
    onStart(ctx) { ctx.sound('splash', null, { volume: 0.6, pitch: 0.8 }); ctx.state.jetStop = 1; },
    onTick(ctx) {
      ctx.origin(_o, 0.12); ctx.aim(_d, 3);
      const brace = !desktop(ctx) && ctx.otherHand && ctx.otherHand.pos.distanceTo(ctx.hand.pos) < 0.3 ? 1.4 : 1;
      ctx.cast(_o, _d, brace, JET_EX);
      hapticPulse(ctx, 'jet', 0.1, 0.4 * brace, 30);
    },
    onFrame(ctx, dt) {
      const g = ctx.game, st = ctx.state;
      ctx.origin(_o, 0.12); ctx.aim(_d, 3);
      jetArc(g, _o, _d, ctx.owner, _p, false);
      const n = Math.max(1, Math.round((st.jetStop || 1) * JET.samples));
      const w = ctx.otherHand && !desktop(ctx) && ctx.otherHand.pos.distanceTo(ctx.hand.pos) < 0.3 ? 0.07 : 0.1;
      for (let i = 1; i <= n; i++) {
        line(ctx, _arc[i - 1], _arc[i], i & 1 ? JET_COL : JET_FOAM2, w * (0.7 + 0.5 * i / n), 0.75);
      }
      const P = g.particles;
      if (P && Math.random() < dt * 30) {
        const k = 1 + Math.floor(Math.random() * n);
        JET_DROP.dir.subVectors(_arc[k], _arc[k - 1]).normalize();
        P.emit('water', _arc[k], 1, JET_DROP);
      }
      // hover: aiming steeply down lifts the caster gently (own body only)
      if (isLocalPlayer(ctx) && _d.y < -0.866) {
        const pl = g.player, tv = JET.hover * (w < 0.09 ? 1.4 : 1);
        if (typeof pl.vy === 'number' && pl.vy < tv) pl.setVelocity?.(null, Math.min(tv, pl.vy + 14 * dt), null);
        const m = motion(ctx); if (m) m.noFallDamage = true;
        st.hoverUntil = (g.time?.now ?? 0) + 3;
      }
    },
  }),
  update(ctx, dt) {
    heldPose(ctx, dt);
    const st = ctx.state;
    if (st.hoverUntil && isLocalPlayer(ctx)) {
      if ((ctx.game.time?.now ?? 0) < st.hoverUntil) { const m = motion(ctx); if (m) m.noFallDamage = true; } else st.hoverUntil = 0;
    }
  },
  execute(ctx, pl) {
    const g = ctx.game, pow = clamp(pl.power || 1, 1, 1.4);
    const r = jetArc(g, pl.origin, pl.dir, ctx.owner, _p, true);
    const stop = r >= 10 ? r % 10 : r, kind = r >= 20 ? 2 : r >= 10 ? 1 : 0;
    if (ctx.state && ctx.local) ctx.state.jetStop = stop;
    // combatants along the stream (up to the hit)
    _jctx = ctx; _jdir = pl.dir; _jpow = pow;
    const n = Math.max(1, Math.round(stop * JET.samples));
    for (let i = 1; i <= n; i++) forEachAlongSegmentLocal(ctx, _arc[i - 1], _arc[i], 0.35, jetHitC);
    if (!kind) return;
    _s.subVectors(_arc[n], _arc[Math.max(0, n - 1)]).normalize();
    JET_IMP.dir = _s; JET_IMP.owner = ctx.owner;
    g.worldFX?.impulse?.(_p, 1.2, 2 * pow, JET_IMP);
    if (ownerReady(g, ctx.owner, 'jwet', 0.2)) g.worldFX?.wet?.(_p, 1.5, ctx.owner);
    const fire = g.fire;
    if (fire && fire.intensityAt?.(_p.x, _p.z) > 0.05) {
      fire.extinguish(_p, 1.8);
      if (ownerReady(g, ctx.owner, 'jhiss', 0.4)) { g.audio?.play?.('fizzle', _p, { volume: 0.6, pitch: 0.6 }); burst(g, 'smokePlume', _p, 0.4, null, null, '#e8f0f4'); }
    } else fire?.extinguish?.(_p, 1.8);
    if (ownerReady(g, ctx.owner, 'jsplash', 0.3)) { burst(g, 'splash', _p, 0.5); g.audio?.play?.('splash', _p, { volume: 0.45, pitch: 1.1 }); }
    const t = g.terrain;
    if (kind === 2 && t && !t.isWater(_p.x, _p.z) && ownerReady(g, ctx.owner, 'jcrater', 0.5)) {
      t.crater(_p.x, _p.z, 0.8, 0.12, { rim: 0.02 });
      t.paint(_p.x, _p.z, 1.2, 'wet', 1, 'max');
    }
  },
};
/** Hostiles within r of segment a-b (forEachAlongSegment without the import cycle of closures). */
function forEachAlongSegmentLocal(ctx, a, b, r, cb) {
  const g = ctx.game, owner = ctx.owner, list = kit.combatantsCopy(g, _cl);
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (c === owner || !c.alive || (owner && !g.isHostile(owner, c))) continue;
    if (kit.sweepCombatant(c, a, b, r) < 0) continue;
    kit.aimPointOf(c, _ap);
    cb(c, _ap);
  }
}

// ===================================================================================== foam_drifters
// Deviations: one bubble per 0.3 m of hand travel (desktop: per 0.3 "travel" = hand speed x dt + 0.4 m/s
// baseline, so holding still still blows a slow stream); bubbles are shared translucent spheres (4 tints for the
// iridescent look) driven by entities (cap 10, 12 s) that drift toward wind x 0.6 + 0.3 m/s up and stay >= 0.6 m
// above the ground. Pop on a hostile: 9 impact (impulse r 1.5, 2.5 m/s), wet r 2.5, extinguish r 2. Hostile
// projectiles touching a bubble are swallowed. Fire below (<= 4 m) pops it as a rain shower (extinguish r 2.5).
// Gust reaction comes from worldFX.wind only. Sounds 'splash' high pitch (bloop / pop n/a).
const FOAM = { step: 0.3, r: 0.5, cap: 10, life: 12 };
const FOAM_EX = { f: 1 };
const FOAM_IMP = { owner: null, damage: 0, up: 0.3 };
const FOAM_RAIN = P_OPTS({ dir: new THREE.Vector3(0, -1, 0), spread: 0.25, speed: [2, 4], size: [0.04, 0.08], life: [0.4, 0.8], color: 0xbfe6ff });
let _foamGeo = null; const _foamMat = [];
function foamMesh(i) {
  if (!_foamGeo) {
    _foamGeo = new THREE.SphereGeometry(1, 18, 12);
    const tints = [[0xbfeaff, 0x3a7aa0], [0xe6c8ff, 0x6a4a9a], [0xc8ffe6, 0x3a9a7a], [0xfff0c0, 0x9a8a4a]];
    for (const [c, e] of tints) _foamMat.push(new THREE.MeshPhongMaterial({ color: c, emissive: e, emissiveIntensity: 0.45, specular: 0xffffff, shininess: 90, transparent: true, opacity: 0.32, depthWrite: false }));
  }
  const m = new THREE.Mesh(_foamGeo, _foamMat[i % _foamMat.length]);
  m.name = 'foam_bubble'; m.renderOrder = 2;
  return m;
}
function foamPop(e, rain) {
  const d = e.data, fc = e.ctx, g = fc.game;
  d.popped = true;
  if (rain) {
    _a.copy(e.pos); _a.y = groundAt(g, _a, 0.5, 8);
    g.fire?.extinguish?.(_a, 2.5);
    g.particles?.emit?.('water', e.pos, 14, FOAM_RAIN);
    g.audio?.play?.('splash', e.pos, { volume: 0.5, pitch: 1.4 });
    return;
  }
  if (!d.swallow) {
    g.worldFX?.wet?.(e.pos, 2.5, fc.owner);
    g.fire?.extinguish?.(e.pos, 2);
    FOAM_IMP.owner = fc.owner; FOAM_IMP.damage = fc.authority !== false ? 9 : 0;
    g.worldFX?.impulse?.(e.pos, 1.5, 2.5, FOAM_IMP);
  }
  burst(g, 'splash', e.pos, 0.45);
  g.vfx?.ring?.(e.pos, null, { color: 0xcfefff, radius: 1.2, life: 0.3, width: 0.15 });
  g.audio?.play?.('splash', e.pos, { volume: 0.55, pitch: 1.9 });
}
function foamUpdate(e, dt) {
  const d = e.data, fc = e.ctx, g = fc.game, t = g.terrain;
  const w = g.worldFX?.wind;
  const k = Math.min(1, 1.2 * dt);
  d.vel.x += ((w ? w.x * 0.6 : 0) - d.vel.x) * k;
  d.vel.y += (0.3 - d.vel.y) * k;
  d.vel.z += ((w ? w.z * 0.6 : 0) - d.vel.z) * k;
  e.pos.addScaledVector(d.vel, dt);
  if (t) {
    if (!t.inside(e.pos.x, e.pos.z)) return false;
    const gy = t.heightAt(e.pos.x, e.pos.z);
    if (e.pos.y < gy + 0.6) { e.pos.y = gy + 0.6; if (d.vel.y < 0) d.vel.y = 0; }
    d.gy = gy;
  }
  // swallow hostile projectiles
  const L = g.projectiles?.list;
  if (L) {
    for (let i = 0; i < L.length; i++) {
      const q = L[i];
      if (!q.alive || q.parked || !q.owner || q.owner === fc.owner || !g.isHostile(fc.owner, q.owner)) continue;
      const rr = FOAM.r + (q.radius || 0.1);
      if (q.pos.distanceToSquared(e.pos) < rr * rr) { q.alive = false; d.swallow = true; foamPop(e, false); return false; }
    }
  }
  d.hit = null;
  forEachCombatant(fc, e.pos, FOAM.r, d.cb);
  if (d.hit) { foamPop(e, false); return false; }
  d.acc += dt;
  if (d.acc >= 0.25) {
    d.acc = 0;
    if (g.fire && e.pos.y - (d.gy ?? e.pos.y) < 4 && g.fire.intensityAt(e.pos.x, e.pos.z) > 0.2) { foamPop(e, true); return false; }
  }
  const m = d.mesh;
  if (m) {
    const grow = Math.min(1, e.age / 0.25), fade = Math.min(1, (e.life - e.age) / 0.5);
    const s = FOAM.r * grow * fade, wb = 0.07 * Math.sin(e.age * 5 + d.ph);
    m.position.copy(e.pos);
    m.scale.set(s * (1 + wb), s * (1 - wb), s * (1 + wb * 0.5));
    m.rotation.y += dt * 0.6;
  }
  return true;
}
function foamEnd(e) { removeMesh(e.data.mesh); e.data.mesh = null; }
function foamBlow(ctx) {
  if (!ctx.commit()) { ctx.fizzle('mana'); ctx.state.on = false; return; }
  ctx.origin(_p, 0.2);
  const h = ctx.hand;
  if (tracked(ctx) && h) _v.copy(h.vel).multiplyScalar(0.5);
  else { ctx.aim(_v, 0); _v.multiplyScalar(2.2); _v.y += 0.3; }
  let sp = _v.length();
  if (sp > 6) { _v.multiplyScalar(6 / sp); sp = 6; }
  if (sp < 1e-3) { _v.set(0, 1, 0); sp = 0; } else _v.divideScalar(sp);
  ctx.haptic(0.2, 15);
  ctx.cast(_p, _v, sp, FOAM_EX);
}
const foamDrifters = {
  id: 'foam_drifters',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['splash']); },
  press(ctx) {
    const st = ctx.state;
    st.on = true; st.travel = 0; st.charge = 0.2;
    if (!st.last) st.last = new THREE.Vector3();
    st.last.copy(ctx.hand.pos);
    foamBlow(ctx);
  },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.on) return;
    const h = ctx.hand;
    if (tracked(ctx)) { st.travel += Math.min(0.5, h.pos.distanceTo(st.last)); st.last.copy(h.pos); }
    else st.travel += dt * (0.4 + Math.min(3, h.speed || 0) * 0.5);
    st.charge = clamp01(0.2 + st.travel / FOAM.step);
    if (st.travel >= FOAM.step) { st.travel = Math.min(FOAM.step, st.travel - FOAM.step); foamBlow(ctx); }
    ctx.origin(_p, 0.1);
    glow(ctx, _p, 0.05, JET_FOAM, 0.6, 0.6);
  },
  release(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  cancel(ctx) { ctx.state.on = false; ctx.state.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const data = { vel: new THREE.Vector3().copy(pl.dir).multiplyScalar(pl.power || 0), mesh: null, acc: 0, hit: null, cb: null, ph: (pl.origin.x * 7.3 + pl.origin.z * 3.1) % TAU, popped: false, swallow: false, gy: undefined };
    const e = ars.entities.spawn(ctx, { key: 'foam_drifters', cap: FOAM.cap, life: FOAM.life, pos: pl.origin, data, update: foamUpdate, end: foamEnd });
    data.cb = (c) => { data.hit = c; };
    const n = ars.entities.count('foam_drifters');
    data.mesh = foamMesh(n);
    data.mesh.position.copy(pl.origin); data.mesh.scale.setScalar(0.01);
    g.scene?.add(data.mesh);
    g.audio?.play?.('splash', pl.origin, { volume: 0.25, pitch: 2.2 });
    void e;
  },
};

// ===================================================================================== water_raiment
// Deviations: VR gesture = the casting hand above the head while the trigger is held (palm direction is not
// checked); desktop and AI cast on press. The buff (15 s) zeroes burn and keeps status.wet = 1 every frame;
// fire damage x 0.5 through the buff's damageTypes; every 0.2 s extinguish r 2.2 at the feet, every 0.4 s a
// wet paint r 1.5. The first hit of 10+ (any type) heals 60 % back (max 30) and bursts the cloak: wet r 5 and a
// 5 m/s push (spec 500 / 100). Drips fall around the body below chest height (never at the eyes). Sounds 'splash'.
const RAI = { duration: 15, cushion: 0.6, cushionMax: 30, minHit: 10 };
const RAI_EX = { w: 1 };
const RAI_DRIP = P_OPTS({ dir: new THREE.Vector3(0, -1, 0), spread: 0.15, speed: [0.5, 1.5], size: [0.03, 0.06], life: [0.4, 0.7], color: 0x9fdcff });
const RAI_IMP = { owner: null, damage: 0, up: 0.35 };
const _raiGames = new WeakSet();
function raiListen(g) {
  if (_raiGames.has(g) || !g.events?.on) return;
  _raiGames.add(g);
  g.events.on('damage', (ev) => {
    const tg = ev && ev.target; if (!tg || !(ev.amount >= RAI.minHit)) return;
    const ars = arsenalOf(g); if (!ars) return;
    const b = ars.buffs.get(tg, 'water_raiment');
    if (!b || !b.alive || b.data.used) return;
    b.data.used = true;
    if (tg === g.player || tg.kind === 'actor') heal(tg, Math.min(RAI.cushionMax, ev.amount * RAI.cushion));
    const pos = tg.position || ev.point; if (!pos) return;
    _a.copy(pos); _a.y += 0.9;
    g.worldFX?.wet?.(_a, 5, tg);
    RAI_IMP.owner = tg;
    g.worldFX?.impulse?.(_a, 4, 5, RAI_IMP);
    burst(g, 'splash', _a, 1.6);
    g.vfx?.ring?.(_b.copy(pos).setY(pos.y + 0.1), null, { color: 0x6fc8f0, radius: 5, life: 0.5, width: 0.4 });
    g.audio?.play?.('splash', _a, { volume: 1, pitch: 0.7 });
    b.left = Math.min(b.left, 0.01);                               // the cloak is spent (ends next tick)
  });
}
function raiFrame(b, dt) {
  const o = b.owner, g = b.data.g;
  if (o.status) { o.status.burn = 0; o.status.wet = 1; }
  const P = g?.particles;
  if (P && o.position && Math.random() < dt * 22) {
    const a = Math.random() * TAU, r = 0.35 + Math.random() * 0.15;
    _o.set(o.position.x + Math.cos(a) * r, o.position.y + 0.7 + Math.random() * 0.5, o.position.z + Math.sin(a) * r);
    P.emit('water', _o, 1, RAI_DRIP);
  }
}
function raiTick(b) {
  const o = b.owner, g = b.data.g; if (!o.position || !g) return;
  g.fire?.extinguish?.(o.position, 2.2);
  b.data.n++;
  const t = g.terrain;
  if (t && b.data.n % 2 === 0) t.paint(o.position.x, o.position.z, 1.5, 'wet', 1, 'max');
  if (b.data.n % 5 === 0) { _a.copy(o.position); _a.y += 0.08; g.vfx?.ring?.(_a, null, { color: 0x6fc8f0, radius: 1.1, life: 0.6, width: 0.12 }); }
}
function raiPour(ctx) {
  const st = ctx.state; st.armed = false; st.charge = 0;
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  ctx.haptic(0.6, 80);
  _p.copy(ctx.owner.position || ctx.hand.pos);
  ctx.cast(_p, UP, 1, RAI_EX);
}
const waterRaiment = {
  id: 'water_raiment',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['splash', 'heal']); raiListen(ctx.game); },
  press(ctx) {
    const st = ctx.state; st.armed = true; st.charge = 0.2;
    if (!ctx.local || desktop(ctx)) { raiPour(ctx); return; }
    if (headOf(ctx, _h) && ctx.hand.pos.y > _h.y + 0.05) raiPour(ctx);
  },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.armed) return;
    headOf(ctx, _h);
    const lift = ctx.hand.pos.y - (_h.y - 0.4);
    st.charge = clamp01(0.2 + lift / 0.5);
    ctx.origin(_p, 0.08);
    glow(ctx, _p, 0.07, TIDE_COL, 0.7, 0.5);
    if (Math.random() < dt * 8) ctx.game.particles?.emit?.('water', _p, 1, WATER_DROP);
    if (ctx.hand.pos.y > _h.y + 0.05) raiPour(ctx);
  },
  release(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  cancel(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g), o = ctx.owner; if (!ars || !o) return;
    raiListen(g);
    ars.buffs.add(o, 'water_raiment', {
      duration: RAI.duration, stack: 'replace', damageTypes: { fire: 0.5 }, clear: ['burn'], color: '#6fc8f0',
      interval: 0.2, onInterval: raiTick, tick: raiFrame, data: { g, n: 0, used: false },
    });
    if (o.status) { o.status.burn = 0; o.status.wet = 1; }
    g.fire?.extinguish?.(pl.origin, 2.5);
    _a.copy(pl.origin); _a.y += 0.6;
    burst(g, 'splash', _a, 1.1);
    _a.copy(pl.origin); _a.y += 0.08;
    g.vfx?.ring?.(_a, null, { color: 0x6fc8f0, radius: 1.6, life: 0.6, width: 0.25 });
    g.audio?.play?.('splash', pl.origin, { volume: 0.9, pitch: 0.9 });
  },
};

// ===================================================================================== breaker_wave
// Deviations: VR gesture = a fast upward-forward scoop (hand rises >= 0.25 m from its lowest point while moving
// > 2 m/s upward) during the hold; desktop: flick the mouse up while holding, or simply release; AI: press. The
// wave is an entity with one curling half-pipe mesh (shared geometry/material) following the terrain at 13 m/s.
// Every 0.1 s at 5 points across: worldFX.impulse r 2.2 / 4.5 m/s (spec 450 / 100, no static breaks), wet,
// extinguish. Hostiles in the front: 18 impact once (26 near water) then carried by a 2 m/s shove per tick.
// Near water (river/sea within 12 m): 15 m wide, 30 m. Frozen cells stop it in an icy burst (no ice slabs:
// they would be permanent pieces). Sounds 'splash' + 'whoosh' low (wave_roar n/a).
const WAVE = { speed: 13, width: 10, height: 2.5, range: 24, dmg: 18, bigW: 15, bigR: 30, bigDmg: 26 };
const WAVE_IMP = { dir: null, owner: null, damage: 0, up: 0.25, breakStatic: false, coneCos: -1 };
const WAVE_SPRAY = P_OPTS({ spread: 0.5, speed: [1.5, 4], size: [0.08, 0.18], life: [0.4, 0.8], color: 0xe8f6ff });
let _waveGeo = null, _waveMat = null;
function waveMesh() {
  if (!_waveGeo) {
    const NU = 12, NV = 12, pos = [], idx = [];
    for (let v = 0; v <= NV; v++) {
      const a = (v / NV) * 1.25 * Math.PI;
      const z = -0.5 * Math.sin(a), y = 0.5 - 0.5 * Math.cos(a);
      for (let u = 0; u <= NU; u++) {
        const x = u / NU - 0.5;
        const taper = 1 - 0.35 * Math.pow(Math.abs(x) * 2, 3);       // lower at the ends
        pos.push(x, y * taper, z * taper);
      }
    }
    for (let v = 0; v < NV; v++) for (let u = 0; u < NU; u++) {
      const a = v * (NU + 1) + u, b = a + 1, c = a + NU + 1, d = c + 1;
      idx.push(a, c, b, b, c, d);
    }
    _waveGeo = new THREE.BufferGeometry();
    _waveGeo.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
    _waveGeo.setIndex(idx); _waveGeo.computeVertexNormals();
    _waveMat = new THREE.MeshPhongMaterial({ color: 0x3fa8f0, emissive: 0x0c3a60, emissiveIntensity: 0.6, specular: 0x9fd0ff, shininess: 60, transparent: true, opacity: 0.6, side: THREE.DoubleSide, depthWrite: false });
  }
  const m = new THREE.Mesh(_waveGeo, _waveMat);
  m.name = 'breaker_wave'; m.renderOrder = 2;
  return m;
}
function waveNearWater(t, pos) {
  if (!t) return false;
  if (t.isWater(pos.x, pos.z)) return true;
  for (let r = 6; r <= 12; r += 6) for (let i = 0; i < 8; i++) {
    const a = i / 8 * TAU, x = pos.x + Math.cos(a) * r, z = pos.z + Math.sin(a) * r;
    if (t.inside(x, z) && t.isWater(x, z)) return true;
  }
  return false;
}
function waveUpdate(e, dt) {
  const d = e.data, fc = e.ctx, g = fc.game, t = g.terrain;
  if (!t) return false;
  const step = WAVE.speed * dt;
  d.dist += step;
  e.pos.addScaledVector(d.dir, step);
  if (!t.inside(e.pos.x, e.pos.z) || d.dist >= d.range) return false;
  const gy = t.heightAt(e.pos.x, e.pos.z);
  const wl = t.isWater(e.pos.x, e.pos.z) ? Math.max(gy, t.waterLevel ?? gy) : gy;
  e.pos.y += (wl - e.pos.y) * Math.min(1, dt * 10);
  const i = t.indexAt(e.pos.x, e.pos.z);
  if (i >= 0 && t.frozen && t.frozen[i] > 0.5) { d.how = 'ice'; return false; }
  d.acc += dt;
  if (d.acc >= 0.1) {
    d.acc -= 0.1;
    WAVE_IMP.dir = d.dir; WAVE_IMP.owner = fc.owner;
    for (let k = 0; k < 5; k++) {
      _a.copy(e.pos).addScaledVector(d.side, d.width * (k / 4 - 0.5)); _a.y = t.heightAt(_a.x, _a.z) + 0.8;
      g.worldFX?.impulse?.(_a, 2.2, 4.5, WAVE_IMP);
      if (k % 2 === 0) g.worldFX?.wet?.(_a, 2.5, fc.owner);
      g.fire?.extinguish?.(_a, 2.5);
    }
    _a.copy(e.pos); _a.y += 1.2;
    forEachCombatant(fc, _a, d.width * 0.5 + 0.5, d.cb);
  }
  // visuals
  const m = d.mesh;
  if (m) {
    const grow = Math.min(1, e.age / 0.3), fade = clamp01((d.range - d.dist) / 4);
    const h = WAVE.height * grow * (0.4 + 0.6 * fade);
    m.position.copy(e.pos); m.position.y -= 0.2;
    m.scale.set(d.width * (0.7 + 0.3 * grow), h, h * 0.9);
  }
  const P = g.particles;
  if (P) {
    const n = Math.random() < dt * 40 ? 2 : 1;
    for (let k = 0; k < n; k++) {
      _a.copy(e.pos).addScaledVector(d.side, d.width * (Math.random() - 0.5)); _a.y += WAVE.height * (0.6 + Math.random() * 0.4);
      _a.addScaledVector(d.dir, 0.3);
      WAVE_SPRAY.dir.copy(d.dir); WAVE_SPRAY.dir.y = 0.8;
      P.emit('water', _a, 1, WAVE_SPRAY);
    }
  }
  d.loop?.setPosition?.(e.pos);
  return true;
}
function waveEnd(e, reason) {
  const d = e.data, g = e.ctx.game;
  removeMesh(d.mesh); d.mesh = null;
  d.loop?.stop?.(0.3); d.loop = null;
  if (reason === 'clear' || reason === 'error') return;
  _a.copy(e.pos); _a.y += 0.8;
  if (d.how === 'ice') {
    g.worldFX?.cold?.(_a, 3, 0.6, e.ctx.owner);
    burst(g, 'iceHit', _a, 1.4);
    g.audio?.play?.('ice_crack', _a, { volume: 0.9 });
  } else {
    burst(g, 'splash', _a, 1.5);
    g.audio?.play?.('splash', _a, { volume: 0.8, pitch: 0.6 });
  }
}
function waveFire(ctx) {
  const st = ctx.state; st.armed = false; st.charge = 0;
  const g = ctx.game, o = ctx.owner;
  flatAim(ctx, _d);
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  _p.copy(o.position || ctx.hand.pos).addScaledVector(_d, 1.8);
  if (g.terrain) _p.y = g.terrain.heightAt(_p.x, _p.z);
  const big = waveNearWater(g.terrain, o.position || _p) ? 1 : 0;
  ctx.haptic(0.9, 90);
  ctx.cast(_p, _d, 1, big ? WAVE_BIG : WAVE_SMALL);
}
const WAVE_BIG = { big: 1 }, WAVE_SMALL = { big: 0 };
const breakerWave = {
  id: 'breaker_wave',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['splash', 'whoosh', 'ice_crack']); },
  press(ctx) {
    const st = ctx.state; st.armed = true; st.charge = 0.2; st.low = ctx.hand.pos.y;
    if (!ctx.local) waveFire(ctx);
  },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.armed) return;
    const h = ctx.hand;
    st.charge = Math.min(1, 0.2 + ctx.t * 1.5);
    ctx.origin(_p, 0.1);
    glow(ctx, _p, 0.08 + 0.03 * Math.sin(ctx.t * 10), TIDE_COL, 0.85, 0.5);
    if (Math.random() < dt * 10) ctx.game.particles?.emit?.('water', _p, 1, WATER_DROP);
    if (tracked(ctx)) {
      st.low = Math.min(st.low, h.pos.y);
      if (h.vel.y > 1 && h.speed > 2 && h.pos.y - st.low > 0.25) waveFire(ctx);
    } else if (ctx.t > 0.08 && h.vel && h.vel.y > 1.5) waveFire(ctx);
  },
  release(ctx) {
    const st = ctx.state; if (!st.armed) return;
    if (ctx.cancelled || tracked(ctx)) { st.armed = false; st.charge = 0; return; }
    waveFire(ctx);                                                   // desktop: release also sends it
  },
  cancel(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const big = !!pl.extra?.big;
    const dir = new THREE.Vector3(pl.dir.x, 0, pl.dir.z);
    if (dir.lengthSq() < 1e-4) dir.set(0, 0, -1);
    dir.normalize();
    const data = {
      dir, side: new THREE.Vector3(dir.z, 0, -dir.x), dist: 0, acc: 0.1, how: null,
      width: big ? WAVE.bigW : WAVE.width, range: big ? WAVE.bigR : WAVE.range, dmg: big ? WAVE.bigDmg : WAVE.dmg,
      hit: new Set(), cb: null, mesh: waveMesh(), loop: g.audio?.play?.('frost_loop', pl.origin, { loop: true, volume: 0.5, pitch: 0.45 }) || null,
    };
    const e = ars.entities.spawn(ctx, { key: 'breaker_wave', cap: 2, life: data.range / WAVE.speed + 0.5, pos: pl.origin, data, update: waveUpdate, end: waveEnd });
    const fc = e.ctx;
    data.cb = (c, p) => {
      // only things in the front band (within 1.8 m along the travel direction)
      _b.subVectors(c.position || p, e.pos);
      const along = _b.dot(data.dir);
      if (along < -1.5 || along > 2) return;
      if (!data.hit.has(c)) { data.hit.add(c); hurt(fc, c, data.dmg, 'impact', p, data.dir); burst(g, 'splash', p, 0.6); }
      setStatus(fc, c, 'wet', 1);
      shove(fc, c, data.dir, 2, 0.25);
    };
    data.mesh.position.copy(pl.origin);
    data.mesh.rotation.set(0, Math.atan2(dir.x, dir.z), 0);
    data.mesh.scale.set(0.01, 0.01, 0.01);
    g.scene?.add(data.mesh);
    burst(g, 'splash', pl.origin, big ? 1.8 : 1.2);
    g.audio?.play?.('splash', pl.origin, { volume: 1, pitch: 0.5 });
    g.audio?.play?.('whoosh', pl.origin, { volume: 0.8, pitch: 0.5 });
  },
};

// ===================================================================================== bramble_garden
// Deviations: the 5 seeds are simulated inside one entity per cast (deterministic fan of +-15 deg, 10-14 m/s,
// gravity 1, landing on terrain height) instead of projectiles, so every peer grows the same clumps; max 3 casts
// alive (= 15 clumps). Each clump: 3 crossed static 'wood' boxes 0.15 x 1.4 x 0.15 (skipped where they would
// overlap the player), grass painted to 1 (r 2) as fuel, 25 s life. Hostiles within 1.6 m: 5 cut dps; actors are
// dragged (velocity x 0.3 at 4 Hz with an opposing impulse), a hostile local player walks at 55 % speed.
// A burning clump adds worldFX.heat(p, 2, 0.8) once. Sounds 'wood_hit' / 'wood_break' (vine_grow n/a).
const BRAM = { n: 5, fan: 30, life: 25, r: 1.6, dps: 5 };
const BRAM_COL = new THREE.Color('#c0203a'), BRAM_SEED = new THREE.Color('#8fd060');
const BRAM_SIZE = new THREE.Vector3(0.15, 1.4, 0.15);
let _bctx = null;
const _bramLast = new WeakMap();      // combatant -> game time of the last thorn tick (clumps never stack)
function bramHitC(c, p) {
  const now = _bctx.game.time?.now ?? 0, last = _bramLast.get(c);
  if (last !== undefined && now - last < 0.24 && now >= last) return;
  _bramLast.set(c, now);
  hurt(_bctx, c, BRAM.dps * 0.25, 'cut', p, null);
  if (c.kind === 'actor' && c.velocity && _bctx.authority !== false) {
    const m = c.mass || 80;
    _v.set(-c.velocity.x * m * 0.7, 0, -c.velocity.z * m * 0.7);
    c.applyImpulse?.(_v);
  }
}
function bramGrow(e, s) {
  const fc = e.ctx, g = fc.game, P = g.pieces, t = g.terrain;
  s.state = 1; s.t = 0;
  if (t && t.isWater(s.pos.x, s.pos.z)) { s.state = 2; g.water?.splash?.(s.pos, 0.3); return; }
  burst(g, 'leafBurst', s.pos, 0.7);
  g.audio?.play?.('wood_hit', s.pos, { volume: 0.5, pitch: 0.55 + 0.1 * s.i });
  if (t) t.paint(s.pos.x, s.pos.z, 2, 'grass', 1, 'max');
  g.grass?.refresh?.(s.pos, 2.2);
  if (!P?.spawnBox) return;
  for (let k = 0; k < 3; k++) {
    const yaw = k * Math.PI / 3 + s.i, tilt = 0.28 * (k - 1);
    _e.set(tilt, yaw, 0.18 * ((k + s.i) % 3 - 1));
    _q.setFromEuler(_e);
    _a.set(s.pos.x, s.pos.y + 0.6, s.pos.z);
    if (overlapsPlayer(g, _a, BRAM_SIZE, 0.05)) continue;
    const pc = P.spawnBox({ pos: _a.clone(), quat: _q.clone(), size: BRAM_SIZE.clone(), material: 'wood', static: true, color: k === 1 ? '#3a5a22' : '#2a4a1a' });
    if (pc) s.pieces.push(pc);
  }
}
function bramUpdate(e, dt) {
  const d = e.data, fc = e.ctx, g = fc.game, t = g.terrain;
  let live = 0;
  d.acc += dt;
  const tick = d.acc >= 0.25; if (tick) d.acc = 0;
  const pl = g.player;
  const plHostile = pl && pl.alive && pl !== fc.owner && fc.owner && g.isHostile(fc.owner, pl);
  for (let i = 0; i < d.seeds.length; i++) {
    const s = d.seeds[i];
    if (s.state === 2) continue;
    live++;
    if (s.state === 0) {
      s.vel.y -= 9.81 * dt;
      s.pos.addScaledVector(s.vel, dt);
      const gy = t ? (t.inside(s.pos.x, s.pos.z) ? t.heightAt(s.pos.x, s.pos.z) : -99) : 0;
      if (s.pos.y <= gy || e.age > 3) {
        if (gy < -50) { s.state = 2; continue; }
        s.pos.y = gy; bramGrow(e, s);
      } else glow(fc, s.pos, 0.07, BRAM_SEED, 0.9, 0.7);
      continue;
    }
    // grown clump
    s.t += dt;
    let alive = 0, burning = false;
    for (let k = 0; k < s.pieces.length; k++) {
      const pc = s.pieces[k];
      if (!pieceAlive(pc)) continue;
      alive++;
      if (pc.burning > 0.1) burning = true;
    }
    if (s.pieces.length && !alive) { s.state = 2; continue; }
    if (burning && !s.lit) { s.lit = true; _a.copy(s.pos); _a.y += 0.6; g.worldFX?.heat?.(_a, 2, 0.8, fc.owner); }
    if (!s.lit) { _a.copy(s.pos); _a.y += 1.2 + 0.05 * Math.sin(s.t * 3 + i); glow(fc, _a, 0.06, BRAM_COL, 0.9, 0.8); }
    if (tick) {
      _bctx = fc;
      if (forEachOnGround(fc, s.pos, BRAM.r, bramHitC) && ownerReady(g, s, 'rustle', 1.2)) g.audio?.play?.('wood_hit', s.pos, { volume: 0.35, pitch: 1.5 });
    }
    if (plHostile && pl.position) {
      const dx = pl.position.x - s.pos.x, dz = pl.position.z - s.pos.z;
      if (dx * dx + dz * dz < BRAM.r * BRAM.r && Math.abs(pl.position.y - s.pos.y) < 1.5 && pl.motion) pl.motion.speedScale *= 0.55;
    }
  }
  return live > 0;
}
function bramEnd(e, reason) {
  const d = e.data, g = e.ctx.game, P = g.pieces;
  for (const s of d.seeds) {
    for (const pc of s.pieces) if (pieceAlive(pc)) P?.remove?.(pc);
    s.pieces.length = 0;
    if (s.state === 1 && reason !== 'clear') burst(g, 'leafBurst', s.pos, 0.4);
  }
}
function bramFire(ctx) {
  const st = ctx.state; st.armed = false; st.charge = 0;
  const sp = clamp(throwVelocity(ctx, _d, 12, 1.2, 14), 10, 14);
  _d.y = clamp(_d.y, -0.2, 0.6); _d.normalize();
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  ctx.origin(_p, 0.15);
  ctx.haptic(0.5, 40);
  ctx.cast(_p, _d, sp, BRAM_EX);
}
const BRAM_EX = { b: 1 };
const brambleGarden = {
  id: 'bramble_garden',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['wood_hit', 'whoosh']); },
  press(ctx) { const st = ctx.state; st.armed = true; st.charge = 0.2; if (!ctx.local) bramFire(ctx); },
  hold(ctx) {
    const st = ctx.state; if (!st.armed) return;
    st.charge = Math.min(1, 0.2 + ctx.t * 2);
    ctx.origin(_p, 0.08);
    glow(ctx, _p, 0.05, BRAM_SEED, 0.9, 0.6);
  },
  release(ctx) {
    const st = ctx.state; if (!st.armed) return;
    if (ctx.cancelled) { st.armed = false; st.charge = 0; return; }
    bramFire(ctx);
  },
  cancel(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const sp = clamp(pl.power || 12, 10, 14), seeds = [];
    for (let i = 0; i < BRAM.n; i++) {
      const a = (i / (BRAM.n - 1) - 0.5) * BRAM.fan * Math.PI / 180, c = Math.cos(a), s = Math.sin(a);
      const vx = pl.dir.x * c + pl.dir.z * s, vz = -pl.dir.x * s + pl.dir.z * c;
      const k = sp * (0.88 + 0.06 * ((i * 3) % 5));
      seeds.push({ i, state: 0, t: 0, lit: false, pos: pl.origin.clone(), vel: new THREE.Vector3(vx * k, pl.dir.y * k, vz * k), pieces: [] });
    }
    ars.entities.spawn(ctx, { key: 'bramble_garden', cap: 3, life: BRAM.life + 3, pos: pl.origin, data: { seeds, acc: 0 }, update: bramUpdate, end: bramEnd });
    g.audio?.play?.('whoosh', pl.origin, { volume: 0.5, pitch: 1.5 });
  },
};

// ===================================================================================== sudden_grove
// Deviations: VR = aim at the ground, hold, lift the hand 0.3 m; desktop = hold + release (no lift); AI = press.
// The tree is worldgen.spawnBlueprint('pine' 30 % / 'tree', no terrain flattening) at least 2 m from the caster;
// launch above it = worldFX.impulse r 2 / 6 m/s straight up (spec 600 / 100). Scorch cleared r 6, grass painted
// to 1 and refreshed, fire.extinguish r 2, allies within 6 m +10 hp. Max 6 grown trees per caster (oldest
// removed in a leaf burst); trees are ordinary world structures (worldgen.reset clears them). Sounds 'wood_break'
// low (growth_creak n/a) + 'magic_generic' high (chime).
const GROVE = { range: 20, minDist: 2, max: 6, lift: 0.3 };
const GROVE_COL = new THREE.Color('#8fe070');
const GROVE_IMP = { owner: null, damage: 0, up: 1 };
const GROVE_MOTE = P_OPTS({ spread: 0.6, speed: [1, 3], size: [0.06, 0.12], life: [0.6, 1.1], color: 0x9fe870 });
const _trees = [];          // { s: structure, owner }
let _gctx = null;
function groveHeal(c) { if (_gctx.authority !== false || c === _gctx.game.player) heal(c, 10); }
function groveAim(ctx) {
  const s = aimSurface(ctx, GROVE.range, kit.Q.ground);
  if (!s || s.normal.y < 0.55) return null;
  const g = ctx.game, t = g.terrain, o = ctx.owner;
  if (t && (!t.inside(s.point.x, s.point.z) || t.isWater(s.point.x, s.point.z))) return null;
  if (o?.position) { const dx = s.point.x - o.position.x, dz = s.point.z - o.position.z; if (dx * dx + dz * dz < GROVE.minDist * GROVE.minDist) return null; }
  return s.point;
}
function grovePrune(g, owner) {
  for (let i = _trees.length - 1; i >= 0; i--) {
    const s = _trees[i].s;
    let alive = false;
    if (s && s.pieces) for (const p of s.pieces) { if (pieceAlive(p)) { alive = true; break; } }
    if (!alive) _trees.splice(i, 1);
  }
  let n = 0; for (const t of _trees) if (t.owner === owner) n++;
  while (n >= GROVE.max) {
    const i = _trees.findIndex((t) => t.owner === owner); if (i < 0) break;
    const s = _trees[i].s; _trees.splice(i, 1); n--;
    const list = Array.from(s.pieces);
    if (list[0]?.position) burst(g, 'leafBurst', list[0].position, 1.4);
    for (const p of list) if (pieceAlive(p)) g.pieces?.remove?.(p);
  }
}
function groveGrow(ctx) {
  const st = ctx.state; st.armed = false; st.charge = 0;
  const pt = groveAim(ctx);
  if (!pt) { ctx.fizzle('target'); return; }
  _p.copy(pt);
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  ctx.haptic(0.9, 100);
  ctx.cast(_p, UP, 1, { pine: Math.random() < 0.3 ? 1 : 0, yaw: Math.round(Math.random() * 628) / 100 });
}
const suddenGrove = {
  id: 'sudden_grove',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['wood_break', 'magic_generic', 'heal']); },
  press(ctx) {
    const st = ctx.state; st.armed = true; st.charge = 0.1; st.y0 = ctx.hand.pos.y;
    if (!st.aim) st.aim = new THREE.Vector3();
    if (!ctx.local) groveGrow(ctx);
  },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.armed) return;
    const pt = groveAim(ctx);
    st.ok = !!pt; if (pt) st.aim.copy(pt);
    if (tracked(ctx)) st.charge = clamp01((ctx.hand.pos.y - st.y0) / GROVE.lift);
    else st.charge = Math.min(1, ctx.t * 2);
    if (st.ok) {
      _a.copy(st.aim); _a.y += 0.1;
      glow(ctx, _a, 0.5 + 0.6 * st.charge, GROVE_COL, 0.55, 0.3);
      if (Math.random() < dt * (6 + 20 * st.charge)) ctx.game.particles?.emit?.('leaf', _a, 1, GROVE_MOTE);
      hapticPulse(ctx, 'grove', 0.2 - 0.12 * st.charge, 0.1 + 0.3 * st.charge, 12);
    }
    if (tracked(ctx) && ctx.local && ctx.hand.pos.y - st.y0 >= GROVE.lift) groveGrow(ctx);
  },
  release(ctx) {
    const st = ctx.state; if (!st.armed) return;
    if (ctx.cancelled || tracked(ctx)) { st.armed = false; st.charge = 0; return; }
    groveGrow(ctx);
  },
  cancel(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, pos = pl.origin, ex = pl.extra || {};
    GROVE_IMP.owner = ctx.owner;
    _a.copy(pos); _a.y += 0.6;
    g.worldFX?.impulse?.(_a, 2, 6, GROVE_IMP);
    grovePrune(g, ctx.owner);
    const name = ex.pine ? 'pine' : 'tree';
    const seed = (Math.floor(pos.x * 73.1) * 31 + Math.floor(pos.z * 41.7)) >>> 0;
    const s = g.worldgen?.spawnBlueprint?.(name, pos, ex.yaw || 0, { flatten: false, seed });
    if (s) _trees.push({ s, owner: ctx.owner });
    const t = g.terrain;
    if (t) { t.paint(pos.x, pos.z, 6, 'scorch', 0, 'set'); t.paint(pos.x, pos.z, 6, 'grass', 1, 'max'); }
    g.grass?.refresh?.(pos, 6);
    g.fire?.extinguish?.(pos, 2);
    _gctx = ctx;
    forEachCombatant(ctx, pos, 6, groveHeal, { friends: true, self: true });
    burst(g, 'leafBurst', _a, 1.6);
    _a.y += 2; burst(g, 'leafBurst', _a, 1.2);
    burst(g, 'magicSparkle', _a, 1, null, GROVE_COL);
    _b.copy(pos); _b.y += 0.1;
    g.vfx?.ring?.(_b, null, { color: 0x8fe070, radius: 6, life: 0.9, width: 0.35 });
    g.audio?.play?.('wood_break', pos, { volume: 0.9, pitch: 0.55 });
    g.audio?.play?.('magic_generic', pos, { volume: 0.6, pitch: 1.6 });
  },
};

// ===================================================================================== puffball_haze
// Deviations: lobbed 'orb' (gravity 1, 8-14 m/s by throw); the cloud (r 5, 12 s, max 2 per caster) drifts with
// wind x 0.5 at 1.4 m above the ground. Hostiles inside: 4 magic dps (1 per 0.25 s). Ignition check every 0.25 s:
// fire.intensityAt > 0.2 at 5 samples, a burning piece inside, a burning combatant inside, a fire-damage
// projectile inside, or any 'explosion' event reaching the cloud. Detonation 0.12 s later (chains to nearby
// clouds of anyone): explode r 7, 36 dmg (spec 42 toned down; still the strongest combo), 9 m/s (spec 900 / 100),
// fire. The amber flash is a light (no view-filling flash). Sounds 'magic_generic' low (spore_puff n/a),
// 'explosion_big' (fuel_air_boom n/a).
const PUFF = { r: 5, life: 12, dps: 4, fuse: 0.12 };
const PUFF_EX = { p: 1 };
const PUFF_COL = new THREE.Color('#b7d66a');
const PUFF_BOOM = { radius: 7, damage: 36, force: 9, fire: 1, crater: 0.2, vfx: 'fire' };
const PUFF_DUST = P_OPTS({ spread: 1, speed: [0.05, 0.3], size: [0.35, 0.7], life: [1.6, 2.6], color: 0xc8dc78, gravity: -0.02 });
const PUFF_GLINT = P_OPTS({ spread: 1, speed: [0.1, 0.4], size: [0.03, 0.06], life: [0.5, 1], color: 0xf0ffa0 });
const _booms = [{ p: new THREE.Vector3(), r: 0, t: -99 }, { p: new THREE.Vector3(), r: 0, t: -99 }, { p: new THREE.Vector3(), r: 0, t: -99 }, { p: new THREE.Vector3(), r: 0, t: -99 }];
let _boomI = 0;
const _puffGames = new WeakSet();
function puffListen(g) {
  if (_puffGames.has(g) || !g.events?.on) return;
  _puffGames.add(g);
  g.events.on('explosion', (ev) => {
    if (!ev || !ev.pos) return;
    const b = _booms[_boomI++ % _booms.length];
    b.p.copy(ev.pos); b.r = ev.radius || 2; b.t = g.time?.now ?? 0;
  });
}
let _pctx = null, _pBurnHit = false;
function puffHurt(c, p) { hurt(_pctx, c, PUFF.dps * 0.25, 'magic', p, null); if (c.status && c.status.burn > 0) _pBurnHit = true; }
function puffIgnites(e) {
  const g = e.ctx.game, d = e.data, r = PUFF.r, pos = e.pos;
  const f = g.fire;
  if (f) {
    if (f.intensityAt(pos.x, pos.z) > 0.2) return true;
    for (let i = 0; i < 4; i++) {
      const a = i * Math.PI / 2 + d.ph;
      if (f.intensityAt(pos.x + Math.cos(a) * r * 0.7, pos.z + Math.sin(a) * r * 0.7) > 0.2) return true;
    }
  }
  const B = g.pieces?.burning;
  if (B && B.size) for (const pc of B) { if (pc.position && pc.position.distanceToSquared(pos) < r * r) return true; }
  const L = g.projectiles?.list;
  if (L) for (let i = 0; i < L.length; i++) {
    const q = L[i];
    if (q.alive && !q.parked && (q.dmgType === 'fire' || (q.explode && q.explode.fire)) && q.pos.distanceToSquared(pos) < r * r) return true;
  }
  const now = g.time?.now ?? 0;
  for (const b of _booms) if (now - b.t < 0.3 && now >= b.t && b.p.distanceTo(pos) < r + b.r) return true;
  return false;
}
function puffUpdate(e, dt) {
  const d = e.data, fc = e.ctx, g = fc.game, t = g.terrain;
  if (d.fuse >= 0) { d.fuse -= dt; if (d.fuse <= 0) { d.how = 'boom'; return false; } }
  const w = g.worldFX?.wind;
  if (w) { e.pos.x += w.x * 0.5 * dt; e.pos.z += w.z * 0.5 * dt; }
  if (t) {
    if (!t.inside(e.pos.x, e.pos.z)) return false;
    const gy = Math.max(t.heightAt(e.pos.x, e.pos.z), t.isWater(e.pos.x, e.pos.z) ? (t.waterLevel ?? -99) : -99);
    e.pos.y += (gy + 1.4 - e.pos.y) * Math.min(1, dt * 2);
  }
  d.acc += dt;
  if (d.acc >= 0.25) {
    d.acc = 0;
    _pctx = fc; _pBurnHit = false;
    forEachCombatant(fc, e.pos, PUFF.r, puffHurt);
    if (d.fuse < 0 && e.age > 0.3 && (_pBurnHit || puffIgnites(e))) d.fuse = PUFF.fuse;
  }
  // visuals: slow motes hanging in a dome
  const fade = Math.min(1, e.age / 0.6, (e.life - e.age) / 1.2);
  const P = g.particles;
  if (P && Math.random() < dt * 14 * fade) {
    const a = Math.random() * TAU, r = Math.sqrt(Math.random()) * PUFF.r;
    _a.set(e.pos.x + Math.cos(a) * r, e.pos.y - 1 + Math.random() * 2.4 * (1 - r / PUFF.r * 0.5), e.pos.z + Math.sin(a) * r);
    P.emit('dust', _a, 1, PUFF_DUST);
    if (Math.random() < 0.4) P.emit('magic', _a, 1, PUFF_GLINT);
  }
  glow(fc, e.pos, PUFF.r * 1.1, PUFF_COL, 0.12 * fade, 0.05);
  return true;
}
function puffEnd(e, reason) {
  const d = e.data, fc = e.ctx, g = fc.game;
  if (reason !== 'clear' && reason !== 'error' && d.how === 'boom') {
    _a.copy(e.pos);
    kit.explode(fc, _a, PUFF_BOOM);
    g.fire?.ignite?.(_a, 4, 1, fc.owner);
    burst(g, 'explosion', _a, 1.6);
    burst(g, 'emberShower', _a, 1.8);
    g.vfx?.light?.(_a, 0xffb040, 60, 0.5);
    g.vfx?.ring?.(_a, null, { color: 0xc8dc60, radius: 8, life: 0.6, width: 0.6 });
    g.audio?.play?.('explosion_big', _a, { volume: 1.1, pitch: 0.85 });
    // chain: other clouds nearby catch
    const ars = arsenalOf(g);
    if (ars) for (const o of ars.entities.list) {
      if (o === e || !o.alive || o.key !== 'puffball_haze' || o.data.fuse >= 0) continue;
      if (o.pos.distanceTo(e.pos) < PUFF_BOOM.radius + PUFF.r) o.data.fuse = 0.25;
    }
  }
}
function puffLand(p, hit) {
  const fc = p.data; if (!fc) return undefined;
  const g = fc.game, ars = arsenalOf(g); if (!ars) return undefined;
  _a.copy(hit.point || p.pos);
  _a.y = groundAt(g, _a, 1, 4) + 1.4;
  ars.entities.spawn(fc, { key: 'puffball_haze', cap: 2, life: PUFF.life, pos: _a, data: { acc: 0, fuse: -1, how: null, ph: p.seed * TAU || 0 }, update: puffUpdate, end: puffEnd });
  burst(g, 'dustPuff', _a, 1.6, null, '#c8dc78');
  burst(g, 'smokeRing', _a, 1, null, '#b7d66a');
  g.audio?.play?.('magic_generic', _a, { volume: 0.7, pitch: 0.5 });
  return undefined;
}
function puffThrow(ctx) {
  const st = ctx.state; st.armed = false; st.charge = 0;
  const sp = clamp(throwVelocity(ctx, _d, 12, 1.2, 14), 8, 14);
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  ctx.origin(_p, 0.15);
  ctx.haptic(0.4, 40);
  ctx.cast(_p, _d, sp, PUFF_EX);
}
const puffballHaze = {
  id: 'puffball_haze',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['magic_generic', 'explosion_big', 'whoosh']); puffListen(ctx.game); },
  press(ctx) { const st = ctx.state; st.armed = true; st.charge = 0.2; if (!ctx.local) puffThrow(ctx); },
  hold(ctx, dt) {
    const st = ctx.state; if (!st.armed) return;
    st.charge = Math.min(1, 0.2 + ctx.t * 2);
    ctx.origin(_p, 0.1);
    glow(ctx, _p, 0.08 + 0.015 * Math.sin(ctx.t * 6), PUFF_COL, 0.85, 0.4);
    if (Math.random() < dt * 6) ctx.game.particles?.emit?.('magic', _p, 1, PUFF_GLINT);
  },
  release(ctx) {
    const st = ctx.state; if (!st.armed) return;
    if (ctx.cancelled) { st.armed = false; st.charge = 0; return; }
    puffThrow(ctx);
  },
  cancel(ctx) { ctx.state.armed = false; ctx.state.charge = 0; },
  execute(ctx, pl) {
    const g = ctx.game, P = g.projectiles; if (!P?.spawn) return;
    puffListen(g);
    _v.copy(pl.dir).multiplyScalar(clamp(pl.power || 12, 8, 14));
    const p = P.spawn('custom', pl.origin, _v, ctx.owner, {
      style: 'orb', radius: 0.12, size: 0.16, color: '#b7d66a', haloColor: '#e0f090', emissive: 0.5, gravity: 1, life: 4,
      particles: { type: 'dust', rate: 12, size: [0.08, 0.16], color: '#c8dc78' }, spin: 3, data: null, onHit: puffLand,
    });
    if (p) { p.authority = ctx.authority !== false; p.data = fxCtx(ctx); }
    g.audio?.play?.('whoosh', pl.origin, { volume: 0.4, pitch: 1.6 });
  },
};

// ===================================================================================== puppet_ivy
// Deviations: seed = 'shard' projectile 30 m/s, homing 0.2, 2.5 s. Golems, wisps and brutes (never bosses,
// rivals or players) switch to the caster's team for 12 s (brutes 7 s) and drop their current target; anything
// else takes 14 cut. While a thrall lives, VR: raising the hand above head height arms the strings, lowering it
// 0.6 m below the head releases early; desktop / AI: pressing again releases. The hand cooldown is cleared while
// the thrall lives (so SpellCaster does not fizzle the re-press) and the real cooldown starts when it ends. On release / expiry: team restored, 20 cut + 1 s shock, thorn burst r 2.5 for
// 12. The green tint is a glow at the eyes plus 3 vine rings. Sounds 'wood_hit' (vine_creak n/a) + 'summon'
// (marionette chime n/a).
const IVY = { speed: 30, dur: 12, bruteDur: 7, types: ['golem', 'wisp', 'brute'], other: 14, endDmg: 20 };
const IVY_COL = new THREE.Color('#58c878'), IVY_EYE = new THREE.Color('#7dff8a');
const IVY_BURST = { radius: 2.5, damage: 12, force: 3, crater: 0, vfx: 'none' };
const IVY_REL = { rel: 1 }, IVY_SEED = { s: 1 };
/** The caster hand still holding puppet_ivy (cooldowns are per hand; skip if the player swapped spells). */
function ivyHand(fc) {
  const c = fc.caster; if (!c?.cooldowns || !fc.side || fc.side === 'both') return null;
  return c.ctx?.[fc.side]?.def?.id === 'puppet_ivy' ? c : null;
}
const IVY_LEAF = P_OPTS({ spread: 0.8, speed: [0.3, 1.2], size: [0.06, 0.1], life: [0.6, 1], color: 0x58c878 });
function ivyEligible(t, owner) {
  if (!t || t.kind !== 'actor' || !t.alive) return false;
  if (t.boss || t.isBoss || t.def?.boss || t.team === 'rival') return false;
  if (owner && t.team === owner.team) return false;
  return IVY.types.indexOf(t.type) >= 0;
}
function ivyHit(p, hit) {
  const fc = p.data; if (!fc || hit.kind === 'expire') return undefined;
  const g = fc.game;
  _a.copy(hit.point || p.pos);
  burst(g, 'leafBurst', _a, 0.6);
  if (hit.kind !== 'combatant' || !hit.target) return undefined;
  const t = hit.target;
  if (!ivyEligible(t, fc.owner)) { kit.hurtAs(g, p.owner, p.authority, t, IVY.other, 'cut', _a, p.vel); return undefined; }
  const ars = arsenalOf(g); if (!ars) return undefined;
  const data = { t, team: t.team, ph: 0 };
  ars.entities.spawn(fc, { key: 'puppet_ivy', cap: 1, life: t.type === 'brute' ? IVY.bruteDur : IVY.dur, pos: _a, data, update: ivyUpdate, end: ivyEnd });
  t.team = fc.owner?.team ?? t.team;
  if ('target' in t) t.target = null;
  // thrall bound: free the hand so a desktop / AI re-press reaches press() and releases (cooldown restarts in ivyEnd)
  const ch = p.authority !== false ? ivyHand(fc) : null;
  if (ch) ch.cooldowns[fc.side] = 0;
  g.vfx?.floatText?.(_b.copy(_a).setY(_a.y + 0.8), '傀儡', 'color:#7dff8a', 0.6);
  g.audio?.play?.('summon', _a, { volume: 0.7, pitch: 1.5 });
  g.audio?.play?.('wood_hit', _a, { volume: 0.6, pitch: 0.6 });
  return undefined;
}
function ivyUpdate(e, dt) {
  const d = e.data, fc = e.ctx, g = fc.game, t = d.t;
  if (!t || !t.alive) return false;
  d.ph += dt;
  kit.aimPointOf(t, _a);
  e.pos.copy(_a);
  // strings from the caster's hand (or chest) to the thrall
  const o = fc.owner;
  if (fc.local && fc.hand?.pos) _o.copy(fc.hand.pos);
  else if (o?.position) { _o.copy(o.position); _o.y += 1.6; } else _o.copy(_a);
  for (let k = 0; k < 3; k++) {
    _b.copy(_a); _b.y += 0.35 * (k - 1);
    line(fc, _o, _b, IVY_COL, 0.012, 0.75, 0.25 + 0.1 * k, 6);
  }
  const h = t.height || 1.8, base = t.position ? t.position.y : _a.y - 1;
  for (let k = 0; k < 3; k++) {
    _b.set(t.position ? t.position.x : _a.x, base + h * (0.25 + 0.25 * k), t.position ? t.position.z : _a.z);
    glow(fc, _b, (t.radius || 0.5) * 1.3, IVY_COL, 0.35 + 0.1 * Math.sin(d.ph * 4 + k), 0.15);
  }
  _b.set(_a.x, base + h * 0.88, _a.z);
  glow(fc, _b, 0.18, IVY_EYE, 0.9, 0.8);
  if (Math.random() < dt * 5) g.particles?.emit?.('leaf', _a, 1, IVY_LEAF);
  return true;
}
function ivyEnd(e, reason) {
  const d = e.data, fc = e.ctx, g = fc.game, t = d.t;
  if (t && t.team === (fc.owner?.team ?? t.team)) t.team = d.team;
  if (t && 'target' in t) t.target = null;
  if (fc.authority && reason !== 'clear' && ivyHand(fc)) startCooldown(fc, fc.def?.cooldown ?? 14);
  if (reason === 'clear' || reason === 'error' || !t || !t.alive) return;
  kit.aimPointOf(t, _a);
  hurt(fc, t, IVY.endDmg, 'cut', _a, null);
  setStatus(fc, t, 'shock', 1);
  kit.explode(fc, _a, IVY_BURST);
  burst(g, 'leafBurst', _a, 1.2);
  burst(g, 'woodSplinters', _a, 0.6, null, '#3a6a2a');
  g.audio?.play?.('wood_break', _a, { volume: 0.8, pitch: 1.2 });
}
const puppetIvy = {
  id: 'puppet_ivy',
  costMode: 'cast',
  equip(ctx) { warmSounds(ctx, ['summon', 'wood_hit', 'wood_break', 'whoosh']); },
  press(ctx) {
    const g = ctx.game, ars = arsenalOf(g), st = ctx.state;
    st.charge = 0.3;
    if (ars && ars.entities.find('puppet_ivy', ctx.owner)) {          // second press: cut the strings
      ctx.origin(_p, 0.1); ctx.cast(_p, UP, 0, IVY_REL); ctx.haptic(0.5, 40); return;
    }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    ctx.origin(_p, 0.15); ctx.aim(_d, 8);
    st.raised = false; st.strings = true; st.castT = ctx.game.time?.now ?? 0;
    ctx.haptic(0.6, 50);
    ctx.cast(_p, _d, IVY.speed, IVY_SEED);
  },
  release(ctx) { ctx.state.charge = 0; },
  cancel(ctx) { ctx.state.charge = 0; },
  unequip(ctx) {
    ctx.state.strings = false;
    // swapping away while a thrall lives must not skip the cooldown (SpellCaster saves it per entry on swap)
    if (ctx.authority !== false && arsenalOf(ctx.game)?.entities.find('puppet_ivy', ctx.owner)) startCooldown(ctx, ctx.def?.cooldown ?? 14);
  },
  update(ctx) {
    const st = ctx.state; if (!st.strings || !tracked(ctx) || !ctx.local) return;
    const ars = arsenalOf(ctx.game);
    if (!ars || !ars.entities.find('puppet_ivy', ctx.owner)) { if ((ctx.game.time?.now ?? 0) - (st.castT || 0) > 3) st.strings = false; return; }
    headOf(ctx, _h);
    const y = ctx.hand.pos.y;
    if (y > _h.y - 0.25) st.raised = true;
    hapticPulse(ctx, 'ivy', 0.5, 0.08, 10);
    if (st.raised && y < _h.y - 0.6) { st.strings = false; ctx.origin(_p, 0.1); ctx.cast(_p, UP, 0, IVY_REL); ctx.haptic(0.5, 40); }
  },
  execute(ctx, pl) {
    const g = ctx.game, ex = pl.extra || {};
    if (ex.rel) {
      const ars = arsenalOf(g), e = ars?.entities.find('puppet_ivy', ctx.owner);
      if (e) e.kill('released');
      return;
    }
    const P = g.projectiles; if (!P?.spawn) return;
    _v.copy(pl.dir).multiplyScalar(IVY.speed);
    const p = P.spawn('custom', pl.origin, _v, ctx.owner, {
      style: 'shard', radius: 0.08, size: 0.1, color: '#58c878', haloColor: '#9fffa0', emissive: 0.8, gravity: 0, life: 2.5, homing: 0.2,
      damage: 0, trail: { color: '#58c878', width: 0.03, core: 0.6 }, particles: { type: 'leaf', rate: 14, size: [0.04, 0.07], color: '#58c878' },
      data: null, onHit: ivyHit,
    });
    if (p) { p.authority = ctx.authority !== false; p.data = fxCtx(ctx); }
    g.audio?.play?.('whoosh', pl.origin, { volume: 0.5, pitch: 1.9 });
  },
};

export default [tideOrb, torrentJet, foamDrifters, waterRaiment, breakerWave, brambleGarden, suddenGrove, puffballHaze, puppetIvy];
