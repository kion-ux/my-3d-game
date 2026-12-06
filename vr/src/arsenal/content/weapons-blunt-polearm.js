// Blunt weapons + polearms (10 entries): ogre_club bell_breaker_mace pressure_fist_gauntlets meteor_chain_flail
// implosion_maul third_moon_halberd wind_reaper_scythe tide_trident bond_spear cloud_crossing_naginata.
// See docs/ARSENAL-IMPL.md. Spec numbers on the old scale are divided by ~100 (impulses are m/s velocity changes).
import * as THREE from 'three';
import {
  melee, makeModel, kit, colorOf, desktop, tracked, isLocalPlayer, motion, arsenalOf, ready, lock, locked, ticks,
  startSwing, swinging, gripPoint, gripDir, gripPose, forEachCombatant, forEachInCone, hurt, shove, heal, burst, line,
  hapticPulse, show, heldPose, fxCtx, clamp, clamp01, pickTarget, aimSurface, headOf, lookDir, yanking, pieceAlive,
} from '../lib/index.js';

const _p = new THREE.Vector3(), _d = new THREE.Vector3(), _n = new THREE.Vector3(), _a = new THREE.Vector3(), _b = new THREE.Vector3();
const _c = new THREE.Vector3(), _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion(), _plane = new THREE.Plane();
const _combat = [];
const UP = new THREE.Vector3(0, 1, 0);
const PI2 = Math.PI / 2;
const RX = [PI2, 0, 0];            // cylinder along Z
const CONE_FWD = [-PI2, 0, 0];     // cone pointing -Z

function pieceSound(piece) { const s = piece?.material?.sound; return s === 'wood' || s === 'leaf' ? 'wood_hit' : 'stone_hit'; }
function glowAt(ctx, pos, size, col, a, core) { ctx.spells?.fx?.glows?.add(pos.x, pos.y, pos.z, size, col.r, col.g, col.b, a, core); }

// ===================================================================================== ogre_club
// Deviations: piece launch uses the melee piece impulse (14*k m/s, no forced 12 deg loft); reflect is done
// every frame mid-swing against hostile projectiles within 0.6 m of the club axis (speed x1.2 on top of reflect's own).
const ogreClub = {
  id: 'ogre_club',
  ...melee({
    base: 0.25, reach: 0.75, radius: 0.12, damage: 14, dmgType: 'impact', minSpeed: 2, shove: 4, pieceDv: 14, pieceRadius: 0.5,
    swingSound: 'whoosh', hitSound: 'hammer_hit', color: '#c8a070',
    onPiece(ctx, piece, point, k) {
      piece.thrower = ctx.owner;
      burst(ctx.game, 'woodSplinters', point, 0.6);
      if (k > 1.2) { ctx.game.vfx?.ring?.(point, null, { color: 0xffffff, radius: 1.2, life: 0.25, width: 0.1 }); ctx.sound('hammer_hit', point, { pitch: 1.3, volume: 0.9 }); }
    },
    onHit(ctx, c, point, k) { burst(ctx.game, 'woodSplinters', point, 0.5); },
    onUpdate(ctx) {
      const st = ctx.state.sw, g = ctx.game, P = g.projectiles;
      if (!st || !P?.list || st.vel.length() < 2.5) return;
      if (desktop(ctx) && !swinging(ctx)) return;
      for (let i = 0; i < P.list.length; i++) {
        const p = P.list[i];
        if (!p.alive || !p.owner || p.owner === ctx.owner || !g.isHostile(ctx.owner, p.owner)) continue;
        if (kit.distPointSegment(p.pos, st.base, st.tip) > 0.6) continue;
        P.reflect(p, ctx.owner); p.vel.multiplyScalar(1.2);
        ctx.haptic(0.9, 60); ctx.sound('hammer_hit', p.pos, { pitch: 1.4 });
        g.vfx?.ring?.(p.pos, null, { color: 0xffffff, radius: 1, life: 0.25, width: 0.1 });
      }
    },
  }),
  model: makeModel((b) => {
    b.paint('#a06a3a', 0, 0.15).cyl(0.075, 0.04, 0.8, [0, 0, -0.5], RX, 8);                  // tapered octagonal club
    b.paint('#5a3a22', 0, 0.1).grip({ length: 0.3, r: 0.02, z: 0.1, wrap: '#d8c8a0', bands: 6, pommel: 0.03 });
    b.paint('#2c2c34', 0, 0.8);
    for (let i = 0; i < 8; i++) {
      const a = i * 0.785 + (i % 2) * 0.3, z = -0.35 - (i % 4) * 0.16, r = 0.055 + (0.04 * (0.35 + (i % 4) * 0.16)) / 0.5 * 0.2;
      b.cone(0.022, 0.06, [Math.cos(a) * r, Math.sin(a) * r, z], [Math.sin(a) * -PI2 * 0 + (Math.cos(a) * PI2), 0, -Math.sin(a) * PI2], 5);
    }
  }),
};

// ===================================================================================== bell_breaker_mace
// Deviations: piece shatter energy 120*k (spec 300), explode force 9 m/s; shatters at most 4 pieces within 2 m.
const MACE = { window: 3, need: 4 };
const maceShatter = (g, piece, point, e) => { if (piece && piece.alive) g.pieces?.shatter?.(piece, point, e); };
function maceResonate(ctx, point) {
  const st = ctx.state, g = ctx.game, now = g.time.now;
  if (now - (st.resT || -99) > MACE.window) st.res = 0;
  st.res = (st.res || 0) + 1; st.resT = now;
  ctx.sound('ward_block', point, { pitch: 0.8 + st.res * 0.25, volume: 0.8 });
  if (st.res < MACE.need) return;
  st.res = 0;
  kit.explode(ctx, point, { radius: 3.5, force: 9, damage: 24, vfx: 'magic', breakStatic: false });
  let n = 0;
  const L = g.pieces?.list;
  if (L) for (let i = 0; i < L.length && n < 4; i++) {
    const p = L[i];
    if (p.alive && p.position.distanceToSquared(point) < 4) { maceShatter(g, p, point, 90); n++; }
  }
  burst(g, 'glassShards', point, 1); burst(g, 'stoneChips', point, 1);
  ctx.sound('explosion_small', point, { pitch: 0.7 });
  g.vfx?.ring?.(point, null, { color: 0xffd27a, radius: 3.5, life: 0.4, width: 0.2 });
}
const bellMace = {
  id: 'bell_breaker_mace',
  ...melee({
    base: 0.2, reach: 0.65, radius: 0.2, damage: 18, dmgType: 'impact', minSpeed: 2, shove: 2, pieceDv: 1.5, pieceRadius: 0.4,
    swingSound: 'whoosh', hitSound: 'hammer_hit', color: '#ffd27a',
    onPiece(ctx, piece, point, k) {
      const g = ctx.game, brittle = piece.material?.brittle || piece.frozen ? 2 : 1;
      maceShatter(g, piece, point, 120 * k * brittle);
      burst(g, piece.material?.sound === 'glass' ? 'glassShards' : 'stoneChips', point, 0.7);
      maceResonate(ctx, point);
    },
    onHit(ctx, c, point, k) {
      if (c.status?.frozen > 0) hurt(ctx, c, 9 * k, 'impact', point, null);
      burst(ctx.game, 'stoneChips', point, 0.4);
      maceResonate(ctx, point);
    },
    onUpdate(ctx) {
      const st = ctx.state, now = ctx.game.time.now;
      if (st.res && now - st.resT > MACE.window) st.res = 0;
      st.charge = (st.res || 0) / MACE.need;
      if (!st.res) return;
      const col = colorOf(ctx.def);
      for (let i = 0; i < st.res; i++) {
        const a = i * 1.57;
        gripPoint(ctx, Math.cos(a) * 0.1, Math.sin(a) * 0.1, -0.78, _p);
        glowAt(ctx, _p, 0.03 + 0.01 * st.res, col, 0.8, 0.8);
      }
    },
  }),
  model: makeModel((b) => {
    b.paint('#3a3a42', 0, 0.6).cyl(0.02, 0.022, 0.62, [0, 0, -0.32], RX, 8);                 // iron shaft
    b.paint('#5a3a22', 0, 0.1).grip({ length: 0.2, r: 0.022, z: 0.1, wrap: '#6a4a2a', bands: 5 });
    b.torus(0.04, 0.007, [0, -0.09, 0.2], [0, 0, 0], Math.PI * 1.5, 10, 4);                  // leather loop
    b.paint('#ffd27a', 0.15, 0.9).lathe([[0.04, 0], [0.07, -0.05], [0.115, -0.12], [0.125, -0.15]], [0, 0, -0.76], [-PI2, 0, 0], 14);  // bell head
    b.paint('#fff0b0', 0.6, 1);
    for (let i = 0; i < 6; i++) { const a = i * Math.PI / 3; b.box(0.008, 0.07, 0.1, [Math.cos(a) * 0.11, Math.sin(a) * 0.11, -0.84], [0, 0, a - PI2]); }
  }),
};

// ===================================================================================== pressure_fist_gauntlets
// Both hands are fists (twoHanded catalogue entry; the held mesh is a gauntlet on the main hand, the other fist
// gets a glow). Punch >2.5 m/s: 10*k impact + 8*k m/s on pieces. Charged punch (trigger held 0.5 s on that fist,
// coral seam glows): cone blast (impulse 14 m/s, damage 20, 2 s lock). Both fists strike the ground within 0.15 s:
// explode (4.5 m, 10 m/s, 18 dmg, 3 s lock). Desktop: LMB jab; hold 0.5 s + release = blast along the view,
// charged release while looking steeply down = ground slam.
const FIST = { r: 0.16, minSpeed: 2.5, charge: 0.5, blastLock: 2, slamLock: 3 };
const BLAST = { blast: 1 }, SLAM = { slam: 1 };
function fistGroundY(g, pos) { const t = g.terrain; return t && t.inside(pos.x, pos.z) ? t.heightAt(pos.x, pos.z) : -99; }
const gauntlets = {
  id: 'pressure_fist_gauntlets',
  equip(ctx) {
    const st = ctx.state;
    st.f = [0, 1].map(() => ({ prev: new THREE.Vector3(), has: false, held: 0, hits: new Map(), gt: -9 }));
    st.main = false;
  },
  unequip(ctx) { const st = ctx.state; st.main = false; if (st.f) for (const f of st.f) { f.has = false; f.held = 0; f.hits.clear(); } heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.main = false; if (ctx.state.f) for (const f of ctx.state.f) f.held = 0; ctx.state.charge = 0; },
  press(ctx) {
    const st = ctx.state; st.main = true;
    if (desktop(ctx)) { startSwing(ctx, 'thrust', 0.18); fistJabDesktop(ctx); }
  },
  hold(ctx, dt) { if (desktop(ctx)) ctx.state.charge = clamp01(ctx.t / FIST.charge); },
  release(ctx) {
    const st = ctx.state; st.main = false;
    if (!desktop(ctx) || ctx.cancelled) { st.charge = 0; return; }
    if (ctx.t >= FIST.charge && !locked(ctx, 'blast')) {
      lookDir(ctx, _d); ctx.origin(_p, 0.5);
      if (_d.y < -0.6) {
        const s = aimSurface(ctx, 4);
        if (s && !locked(ctx, 'slam')) { lock(ctx, 'slam', FIST.slamLock); lock(ctx, 'blast', 0.8); startSwing(ctx, 'chop', 0.2); ctx.cast(s.point, UP, 1, SLAM); ctx.haptic(1, 100); st.charge = 0; return; }
      }
      lock(ctx, 'blast', FIST.blastLock); startSwing(ctx, 'thrust', 0.2);
      ctx.cast(_p, _d, 1, BLAST); ctx.haptic(0.9, 80);
    }
    st.charge = 0;
  },
  update(ctx, dt) {
    const st = ctx.state, g = ctx.game;
    if (!st.f) return;
    heldPose(ctx, dt);
    if (!tracked(ctx)) { if (swinging(ctx) === false && !st.main) st.charge = 0; return; }
    const hands = [ctx.hand, ctx.otherHand];
    const col = colorOf(ctx.def);
    for (let i = 0; i < 2; i++) {
      const h = hands[i], f = st.f[i];
      if (!h) continue;
      const trig = i === 0 ? st.main : !!h.buttons?.trigger?.pressed;
      f.held = trig ? f.held + dt : 0;
      const charged = f.held >= FIST.charge;
      if (charged) { glowAt(ctx, h.pos, 0.06, col, 0.9, 0.9); if (i === 1) hapticPulse(ctx, 'ch', 0.15, 0.1, 10); }
      if (i === 0) st.charge = clamp01(f.held / FIST.charge);
      if (!f.has || f.prev.distanceToSquared(h.pos) > 1) { f.prev.copy(h.pos); f.has = true; continue; }
      const sp = h.vel.length();
      const now = g.time.now;
      // ground strike bookkeeping
      if (h.vel.y < -2 && h.pos.y - fistGroundY(g, h.pos) < FIST.r + 0.1) f.gt = now;
      if (sp > FIST.minSpeed) {
        _d.copy(h.vel).divideScalar(sp);
        if (charged && !locked(ctx, 'blast') && i === 0 ? true : charged && !locked(ctx, 'blast' + i)) {
          lock(ctx, 'blast', FIST.blastLock); lock(ctx, 'blast' + i, FIST.blastLock);
          f.held = 0;
          ctx.cast(h.pos, _d, 1, BLAST); ctx.haptic(1, 80);
          f.prev.copy(h.pos);
          continue;
        }
        fistHit(ctx, f, h.pos, f.prev, _d, sp);
      }
      f.prev.copy(h.pos);
    }
    if (Math.abs(st.f[0].gt - st.f[1].gt) < 0.15 && st.f[0].gt > 0 && !locked(ctx, 'slam')) {
      lock(ctx, 'slam', FIST.slamLock); st.f[0].gt = st.f[1].gt = -9;
      _p.addVectors(ctx.hand.pos, ctx.otherHand.pos).multiplyScalar(0.5); _p.y = fistGroundY(g, _p);
      ctx.cast(_p, UP, 1, SLAM); ctx.haptic(1, 120);
    }
  },
  execute(ctx, pl) {
    const g = ctx.game, ex = pl.extra;
    if (ex?.blast) {
      g.worldFX?.impulse?.(pl.origin, 6, 14, { dir: pl.dir, coneCos: 0.85, damage: 20, breakStatic: true, owner: ctx.owner });
      g.vfx?.ring?.(pl.origin, pl.dir, { color: 0xe0795a, radius: 2.4, life: 0.35, width: 0.15 });
      burst(g, 'dustPuff', pl.origin, 1, pl.dir); ctx.sound('explosion_small', pl.origin, { pitch: 0.8, volume: 0.9 });
    } else if (ex?.slam) {
      kit.explode(ctx, pl.origin, { radius: 4.5, force: 10, damage: 18, crater: 0.5, vfx: 'earth' });
      burst(g, 'dirtSpray', pl.origin, 1.2); burst(g, 'dustPuff', pl.origin, 1.2);
      ctx.sound('earth_rumble', pl.origin, { volume: 0.9 });
    }
  },
  // Cestus-style overlay on the realistic fist (grip space, right hand; mirrored for the left): a grip bar through
  // the fist channel, armoured lames over the proximal finger bones (the punching face, −Y/+X), dorsal lames over
  // the back of the hand (+X) and side straps joining them past the thumb and little-finger ends.
  mirrorLeft: true,
  offhandModel: true,          // a pair: the locked off fist wears the mirrored gauntlet (HandView)
  model: makeModel((b) => {
    b.paint('#5a3426', 0, 0.3).cyl(0.012, 0.012, 0.13, [0, 0, 0], [Math.PI / 2, 0, 0], 10);           // grip bar
    const R = 0.05;
    b.paint('#9a9aa4', 0, 0.8);
    for (let i = 0; i < 4; i++) {                                                                       // knuckle lames
      const a = -0.17 - i * 0.49, c = Math.cos(a), s = Math.sin(a);
      b.rbox(0.008, 0.026, 0.092, 0.25, [c * R, s * R, 0], [0, 0, a]);
    }
    for (let i = 0; i < 3; i++) b.rbox(0.009, 0.028, 0.084 - i * 0.004, 0.25, [0.054 + i * 0.002, 0.008 + i * 0.022, 0.002]);   // dorsal lames
    b.paint('#b87333', 0, 0.9);
    for (let i = 0; i < 4; i++) for (const a of [-0.66, -1.15]) b.sphere(0.0055, [Math.cos(a) * (R + 0.005), Math.sin(a) * (R + 0.005), -0.033 + i * 0.022], null, 8, 6);
    b.paint('#7a4a3a', 0, 0.35);
    for (const z of [-0.058, 0.059]) {                                                                  // side straps
      b.rod([0, 0, z], [Math.cos(-0.9) * R, Math.sin(-0.9) * R, z], 0.006, 0.006, 6);
      b.rod([0, 0, z], [0.052, 0.03, z], 0.005, 0.005, 6);
    }
    b.paint('#e0795a', 0.9, 0.6).box(0.004, 0.006, 0.086, [Math.cos(-0.9) * (R + 0.0045), Math.sin(-0.9) * (R + 0.0045), 0], [0, 0, -0.9]);   // coral seam
  }),
};
function fistHit(ctx, f, pos, prev, dir, sp) {
  const g = ctx.game, now = g.time.now, k = clamp(sp / 3, 0.3, 2);
  const list = kit.combatantsCopy(g, _combat);
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (c === ctx.owner || !c.alive || !g.isHostile(ctx.owner, c)) continue;
    const last = f.hits.get(c); if (last !== undefined && now - last < 0.4) continue;
    if (kit.sweepCombatant(c, prev, pos, FIST.r) < 0) continue;
    f.hits.set(c, now); kit.aimPointOf(c, _p);
    hurt(ctx, c, 10 * k, 'impact', _p, dir); shove(ctx, c, dir, 3 * k);
    burst(g, 'dustPuff', _p, 0.4, dir); ctx.sound('punch', _p, { volume: 0.7 + 0.2 * k });
    ctx.haptic(Math.min(1, 0.5 + 0.2 * k), 50);
  }
  _a.subVectors(pos, prev); const l = _a.length();
  if (l > 1e-4 && ready(ctx, 'fp' + (f === ctx.state.f[0] ? 0 : 1), 0.2)) {
    const hit = kit.raycast(g, prev, _a.divideScalar(l), l + FIST.r, kit.Q.pieces, ctx.owner);
    if (hit && hit.owner?.kind === 'piece') {
      g.pieces?.applyImpulseSphere?.(hit.point, 0.5, 8 * k, { dir, coneCos: -1, owner: ctx.owner, damage: 5 * k, breakStatic: true });
      burst(g, 'stoneChips', hit.point, 0.4); ctx.sound(pieceSound(hit.owner), hit.point, { volume: 0.7 }); ctx.haptic(0.6, 40);
    }
  }
}
function fistJabDesktop(ctx) {
  const g = ctx.game; lookDir(ctx, _d); ctx.origin(_p, 0.3);
  let hit = false;
  forEachInCone(ctx, _p, _d, 2.2, 35, (c, p, d, k) => { hurt(ctx, c, 10, 'impact', p, _d); shove(ctx, c, _d, 3); hit = true; burst(g, 'dustPuff', p, 0.4, _d); });
  const h = kit.raycast(g, _p, _d, 2.2, kit.Q.pieces, ctx.owner);
  if (h && h.owner?.kind === 'piece') { g.pieces?.applyImpulseSphere?.(h.point, 0.5, 8, { dir: _d, coneCos: -1, owner: ctx.owner, damage: 5, breakStatic: true }); burst(g, 'stoneChips', h.point, 0.4); hit = true; }
  ctx.sound(hit ? 'punch' : 'whoosh', _p, { volume: 0.7 }); if (hit) ctx.haptic(0.6, 40);
}

// ===================================================================================== meteor_chain_flail
// Ball = verlet point mass on a rope-like constraint (1.4 m, 4 m while the trigger is held; reels back in on release).
// Damage 2*speed (max 40) 'impact' above 5 m/s, ball bounces back at 0.4x; pieces take a speed-scaled impulse.
// Deviations: chain drawn as one sagging ribbon; ball drawn as a glow (no mesh); desktop press = a forward lash.
const FL = { short: 1.4, long: 4, r: 0.22, g: 9.8, minHit: 5 };
const flail = {
  id: 'meteor_chain_flail',
  desktopPitch: -0.6,
  equip(ctx) {
    const st = ctx.state;
    st.ball = new THREE.Vector3(); st.prev = new THREE.Vector3(); st.L = FL.short; st.free = false; st.init = false; st.hits = new Map(); st.speed = 0;
  },
  unequip(ctx) { ctx.state.init = false; ctx.state.free = false; ctx.state.hits?.clear(); heldPose(ctx, 0); },
  cancel(ctx) { ctx.state.free = false; },
  press(ctx) {
    const st = ctx.state; st.free = true;
    if (desktop(ctx) && st.init) { _d.copy(ctx.hand.aimDir); st.prev.copy(st.ball).addScaledVector(_d, -16 / 60); ctx.sound('whoosh', st.ball, { pitch: 0.7 }); }
  },
  release(ctx) { ctx.state.free = false; },
  update(ctx, dt) {
    const st = ctx.state, g = ctx.game;
    if (!st.ball) return;
    heldPose(ctx, dt);
    dt = Math.min(dt, 0.033); if (dt <= 0) return;
    gripPoint(ctx, 0, 0, -0.14, _a);                                   // handle tip
    if (!st.init || st.ball.distanceToSquared(_a) > 49) { st.ball.copy(_a); st.ball.y -= FL.short; st.prev.copy(st.ball); st.init = true; }
    const targetL = st.free ? FL.long : FL.short;
    st.L += (targetL - st.L) * Math.min(1, (st.free ? 3 : 7) * dt);
    // verlet
    _b.subVectors(st.ball, st.prev).multiplyScalar(0.995);
    st.prev.copy(st.ball);
    st.ball.add(_b); st.ball.y -= FL.g * dt * dt;
    // chain constraint (rope: only when stretched)
    _d.subVectors(st.ball, _a); const dist = _d.length();
    if (dist > st.L) st.ball.copy(_a).addScaledVector(_d, st.L / dist);
    // ground
    const ter = g.terrain;
    if (ter && ter.inside(st.ball.x, st.ball.z)) {
      const gy = ter.heightAt(st.ball.x, st.ball.z) + FL.r;
      if (st.ball.y < gy) { const vy = st.ball.y - st.prev.y; st.ball.y = gy; st.prev.y = gy + vy * 0.3; st.prev.x += (st.ball.x - st.prev.x) * 0.08; st.prev.z += (st.ball.z - st.prev.z) * 0.08; }
    }
    const speed = _b.subVectors(st.ball, st.prev).length() / dt;
    st.speed = speed;
    st.charge = clamp01(speed / 20);
    // hits
    if (speed > FL.minHit) {
      _d.copy(_b).divideScalar(Math.max(1e-4, speed * dt));
      const now = g.time.now, list = kit.combatantsCopy(g, _combat);
      for (let i = 0; i < list.length; i++) {
        const c = list[i];
        if (c === ctx.owner || !c.alive || !g.isHostile(ctx.owner, c)) continue;
        const last = st.hits.get(c); if (last !== undefined && now - last < 0.4) continue;
        if (kit.sweepCombatant(c, st.prev, st.ball, FL.r) < 0) continue;
        st.hits.set(c, now); kit.aimPointOf(c, _c);
        hurt(ctx, c, clamp(2 * speed, 0, 40), 'impact', _c, _d); shove(ctx, c, _d, Math.min(8, speed * 0.3));
        burst(g, 'shockHit', _c, 0.5, _d); ctx.sound('hammer_hit', _c, { volume: 0.9, pitch: 0.9 }); ctx.haptic(0.9, 60);
        st.prev.copy(st.ball).addScaledVector(_d, 0.4 * speed * dt);      // bounce back at 0.4x
        break;
      }
      _a.subVectors(st.ball, st.prev);
      const l = _a.length();
      if (l > 1e-4 && ready(ctx, 'fp', 0.15)) {
        _a.divideScalar(l);
        const hit = kit.raycast(g, st.prev, _a, l + FL.r, kit.Q.pieces, ctx.owner);
        if (hit && hit.owner?.kind === 'piece') {
          g.pieces?.applyImpulseSphere?.(hit.point, 1.0, Math.min(14, 0.5 * speed), { dir: _a, coneCos: -1, owner: ctx.owner, damage: speed * 0.8, breakStatic: speed > 14 });
          burst(g, 'stoneChips', hit.point, 0.5); ctx.sound(pieceSound(hit.owner), hit.point, { volume: 0.8 }); ctx.haptic(0.8, 50);
          st.prev.copy(st.ball).addScaledVector(_a, 0.4 * speed * dt);
        }
      }
    }
    // feedback
    if (speed > 9 && ready(ctx, 'wh', 0.25)) ctx.sound('whoosh', st.ball, { volume: clamp01(speed / 25), pitch: 0.7 + speed / 40 });
    if (speed > 8) hapticPulse(ctx, 'sp', 0.1, clamp01(speed / 30) * 0.35, 10);
    const col = colorOf(ctx.def);
    gripPoint(ctx, 0, 0, -0.14, _a);
    line(ctx, _a, st.ball, col, 0.01, 0.9, st.L > dist ? 0.12 : 0.02, 8);
    glowAt(ctx, st.ball, 0.14, col, 0.9, clamp01(speed / 18));
    if (speed > 12) {
      const rib = ctx.spells?.fx?.ribbons;
      if (rib) { rib.start(); rib.point(st.prev.x, st.prev.y, st.prev.z, 0.02, 1, 0.6, 0.3, 0, 0.4); rib.point(st.ball.x, st.ball.y, st.ball.z, 0.1, 1, 0.6, 0.3, clamp01(speed / 25) * 0.8, 0.6); rib.end(); }
    }
  },
  execute() {},
  model: makeModel((b) => {
    b.paint('#4a4a52', 0, 0.6).grip({ length: 0.26, r: 0.02, z: 0.06, wrap: '#2a2a30', bands: 6, pommel: 0.025 });
    b.paint('#a9b4c8', 0, 0.9).torus(0.032, 0.007, [0, 0, -0.13], [0, 0, 0], Math.PI * 2, 14, 5);
    b.torus(0.026, 0.006, [0, 0.0, -0.17], [0, PI2, 0], Math.PI * 2, 12, 5);
    b.torus(0.026, 0.006, [0, 0, -0.2], [0, 0, 0], Math.PI * 2, 12, 5);
    b.paint('#d86a30', 0.5, 0.6).sphere(0.028, [0, 0, -0.24]);
  }),
};

// ===================================================================================== implosion_maul
// Deviations: gravityWell strength 12 (spec 55 on the old scale), 1.2 s, no end burst; the 5 s well cooldown is
// replaced by the slam lockout (1 s) since a second slam within 2.5 s detonates instead; the 'mark' entity (swirl
// glow) tracks the heap. Two hands on the shaft (one hand caps k at 0.7).
const MAUL_KEY = 'implosion_maul:mark';
const maul = {
  id: 'implosion_maul',
  ...melee({
    base: 0.3, reach: 0.85, radius: 0.2, damage: 28, dmgType: 'impact', minSpeed: 2.8, shove: 3, pieceDv: 12, pieceRadius: 1.0,
    twoHand: { dist: 0.5, capWithout: 0.7 }, swingSound: 'whoosh', hitSound: 'hammer_hit', color: '#a070ff',
    slam: {
      speed: 2.8, at: 1, radius: 0.3, lockout: 1.0,
      onSlam(ctx, point, k) {
        const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
        const mark = ars.entities.find(MAUL_KEY, ctx.owner);
        if (mark && mark.pos.distanceTo(point) < 3.5) {
          const at = mark.pos.clone(); mark.kill('used');
          kit.explode(ctx, at, { radius: 5.5, force: 20, damage: 32, crater: 0.9, vfx: 'void' });
          g.vfx?.ring?.(at, null, { color: 0x7a5cf0, radius: 6, life: 0.5, width: 0.4 });
          ctx.sound('earth_rumble', at, { volume: 1 });
          return;
        }
        g.worldFX?.gravityWell?.(point, 8, 12, 1.2, ctx.owner, 0);
        g.vfx?.ring?.(point, null, { color: 0x7a5cf0, radius: 5, life: 0.5, width: 0.3 });
        burst(g, 'dustPuff', point, 1); ctx.sound('gravity_hum', point, { volume: 0.9 });
        ars.entities.spawn(ctx, {
          key: MAUL_KEY, cap: 1, life: 2.5, pos: point,
          update(e, dt) {
            const col = colorOf(e.def);
            for (let i = 0; i < 6; i++) {
              const a = e.age * 3 + i * 1.047, r = 0.8 + 1.2 * (1 - (e.age * 1.6 + i / 6) % 1);
              _p.set(e.pos.x + Math.cos(a) * r, e.pos.y + 0.3 + 0.2 * Math.sin(a * 2), e.pos.z + Math.sin(a) * r);
              e.ctx.spells?.fx?.glows?.add(_p.x, _p.y, _p.z, 0.05, col.r, col.g, col.b, 0.8, 0.6);
            }
            if (e.age < 1.2 && ticks(e.ctx, 'mm', 0.2, dt)) burst(e.ctx.game, 'swirl', e.pos, 0.8, null, '#7a5cf0');
            return true;
          },
        });
      },
    },
  }),
  model: makeModel((b) => {
    b.paint('#3a3446', 0, 0.5).rod([0, 0, 0.35], [0, 0, -1.0], 0.024, 0.026, 8);
    b.paint('#8a8a96', 0, 0.8); for (const z of [0.1, -0.3, -0.7]) b.cyl(0.032, 0.032, 0.04, [0, 0, z], RX, 10);
    b.paint('#3a2a8a', 0, 0.4).rbox(0.3, 0.3, 0.3, 0.15, [0, 0, -1.1]);
    b.paint('#9a70ff', 1, 0.6).box(0.02, 0.2, 0.31, [0, 0, -1.1]);                                // glowing core slit
    b.paint('#5a4a7a', 0, 0.7).sphere(0.07, [0, 0, 0.4]);                                         // counterweight
  }),
};

// ===================================================================================== third_moon_halberd
// Deviations: hook point = the blade head (hand yank >1.8 m/s toward the body); targets within 0.9 m of the head
// are dragged with a 9 m/s shove + shock 0.8 s; pieces get a 9 m/s pull (breakStatic frees statics). 1 s lock.
const HOOK_EXTRA = { hook: 1 };
const halberd = {
  id: 'third_moon_halberd',
  ...melee({
    base: 0.3, reach: 1.8, radius: 0.12, damage: 20, dmgType: 'cut', minSpeed: 2.6, shove: 2, pieceDv: 6,
    cut: { speed: 2.6, radius: 2.6, pushApart: 2, lockout: 0.4 }, thrust: { speed: 2.5, damageMul: 1.2 },
    swingSound: 'whoosh', hitSound: 'sword_hit', color: '#d8e0f0',
    onPress(ctx) {
      if (!desktop(ctx)) return true;
      const st = ctx.state, now = ctx.game.time.now;
      const dbl = now - (st.lastPress || -9) < 0.3; st.lastPress = now;
      if (dbl && !locked(ctx, 'hook')) { const t = pickTarget(ctx, 4); if (t) { doHook(ctx, t.point); return false; } }
      return true;
    },
    onUpdate(ctx) {
      if (!tracked(ctx) || locked(ctx, 'hook') || !yanking(ctx, 1.8)) return;
      gripPoint(ctx, 0, 0, -1.9, _a);
      let found = false;
      forEachCombatant(ctx, _a, 0.9, () => { found = true; });
      if (!found) {
        gripDir(ctx, 0, 0, -1, _d);
        _b.copy(_a).addScaledVector(_d, -0.4);
        const hit = kit.raycast(ctx.game, _b, _d, 0.8, kit.Q.pieces, ctx.owner);
        if (hit && hit.owner?.kind === 'piece') found = true;
      }
      if (found) doHook(ctx, _a);
    },
    onExecute(ctx, pl) {
      if (!pl.extra?.hook) return;
      const g = ctx.game;
      forEachCombatant(ctx, pl.origin, 0.9, (c) => {
        shove(ctx, c, pl.dir, 9, 0.1);
        if (c.status) c.status.shock = Math.max(c.status.shock || 0, 0.8);
      });
      g.pieces?.applyImpulseSphere?.(pl.origin, 0.7, 9, { dir: pl.dir, coneCos: -1, owner: ctx.owner, breakStatic: true });
      burst(g, 'stoneChips', pl.origin, 0.6); g.vfx?.ring?.(pl.origin, pl.dir, { color: 0xd8e0f0, radius: 1, life: 0.25, width: 0.1 });
      ctx.sound('hammer_hit', pl.origin, { pitch: 0.6, volume: 0.9 });
    },
  }),
  model: makeModel((b) => {
    b.paint('#2a2630', 0, 0.3).rod([0, 0, 0.5], [0, 0, -1.8], 0.019, 0.019, 8);
    b.paint('#8a8a94', 0, 0.8).cyl(0.026, 0.026, 0.05, [0, 0, -1.55], RX, 8);
    b.paint('#dfe6f2', 0, 1).torus(0.2, 0.014, [0, 0.09, -1.62], [0, PI2, 0 + 0], Math.PI, 18, 4);   // crescent blade
    b.cone(0.02, 0.2, [0, 0, -1.95], CONE_FWD, 6);                                                // top spike
    b.paint('#b8b8c4', 0, 0.9).cone(0.018, 0.16, [0, -0.09, -1.62], [Math.PI, 0, 0], 6);          // rear hook spike
    b.paint('#c02830', 0, 0.2).box(0.02, 0.1, 0.02, [0, -0.06, -1.5]);                             // tassel
  }),
};
function doHook(ctx, point) {
  lock(ctx, 'hook', 1);
  headOf(ctx, _c); _d.subVectors(_c, point).normalize();
  _p.copy(point);
  ctx.cast(_p, _d, 1, HOOK_EXTRA); ctx.haptic(0.9, 80);
}

// ===================================================================================== wind_reaper_scythe
// Horizontal sweep above 2.4 m/s: execute-side horizontal cut plane 3 m ahead (pieces), AoE 14*k 'cut' on every enemy
// within 3 m of the arc (+3 HP each, max 12/swing), grass cut and 5 terrain dabs ahead ('grass' -> 0 = firebreak).
// Deviations: the blade itself only does 8 base damage (the arc does the rest, so one swing is not double-counted).
const scythe = {
  id: 'wind_reaper_scythe',
  ...melee({
    base: 0.4, reach: 1.1, radius: 0.15, damage: 8, dmgType: 'cut', minSpeed: 2.4, shove: 1, pieceDv: 3,
    swingSound: 'slash', hitSound: 'sword_hit', color: '#8fd67a', arc: () => 'slash',
    onUpdate(ctx) {
      const sw = ctx.state.sw; if (!sw || locked(ctx, 'reap')) return;
      if (desktop(ctx) && !swinging(ctx)) return;
      const h = Math.hypot(sw.vel.x, sw.vel.z);
      if (h < 2.4 || Math.abs(sw.vel.y) > h * 0.6) return;
      lock(ctx, 'reap', 0.5);
      gripPoint(ctx, 0, 0, -1.2, _p);
      lookDir(ctx, _d); _d.y = 0; if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1); _d.normalize();
      _p.addScaledVector(_d, 1.2);
      REAP.fx = _d.x; REAP.fz = _d.z;
      ctx.cast(_p, UP, clamp(h / 3, 0.3, 2), REAP); ctx.haptic(0.6, 50);
    },
    onExecute(ctx, pl) {
      if (!pl.extra?.reap) return;
      const g = ctx.game, k = pl.power, fx = pl.extra.fx, fz = pl.extra.fz;
      _plane.setFromNormalAndCoplanarPoint(pl.dir, pl.origin);
      kit.cutWorld(g, _plane, pl.origin, 3, { owner: ctx.owner, pushApart: 1 });
      g.grass?.cut?.(_plane, pl.origin, 5);
      let healed = 0;
      forEachCombatant(ctx, pl.origin, 3, (c, p) => {
        hurt(ctx, c, 14 * k, 'cut', p, pl.dir);
        if (healed < 12 && ctx.authority !== false) { heal(ctx.owner, 3); healed += 3; }
        burst(g, 'leafBurst', p, 0.5);
      });
      if (g.terrain) for (let i = 0; i < 5; i++) g.terrain.paint(pl.origin.x + fx * (i * 0.8 - 1.2), pl.origin.z + fz * (i * 0.8 - 1.2), 1.2, 'grass', 0, 'min');
      burst(g, 'leafBurst', pl.origin, 1, null, '#8fd67a');
      if (healed > 0) g.audio?.play?.('heal', pl.origin, { volume: 0.4, pitch: 1.4 });
      g.vfx?.ring?.(pl.origin, UP, { color: 0x8fd67a, radius: 3, life: 0.3, width: 0.15 });
    },
  }),
  model: makeModel((b) => {
    b.paint('#a88a60', 0, 0.2).path([[0, 0, 0.55], [0, 0.02, -0.4], [0, 0.0, -1.3]], 0.02, 0.016, 8);   // bent ash shaft
    b.paint('#6a4a2a', 0, 0.1).box(0.2, 0.025, 0.025, [0.06, 0, -0.12]);                         // side handle
    // crosswise blade at the head of the snath (blade −Z → grip −Y, edge toward the hand, tip curling back); the
    // melee hit capsule keeps its reach along the shaft (cfg above)
    b.paint('#d8e8d0', 0, 0.85).frame([0, 0.012, -1.285], [-Math.PI / 2, 0, 0], (bb) => bb.blade({ length: 0.72, width: 0.08, thick: 0.008, start: 0, curve: -0.16, tip: 0.22, edge: '#9fffa0', edgeGlow: 0.6 }));
    b.paint('#c8c8c8', 0, 0.9).box(0.035, 0.05, 0.06, [0, 0.0, -1.29]);
  }),
};
const REAP = { reap: 1, fx: 0, fz: -1 };

// ===================================================================================== tide_trident
// Thrust: melee with a wide 0.12 m radius (the three prongs), 9 dmg x k, target wet. Hold >0.3 s (not thrusting):
// water jet, 9 m, a cast every 0.1 s that wets / extinguishes / pushes (2.5 m/s) at the end point; 4 s tank, +1 s/s
// refill, instant when dipped in water. Plunge into water >2 m/s: 13 m/s geyser (radius 5), wet 7 m, 3 s lock.
// Deviations: damage from the jet is none (it soaks + pushes); the three raycasts are one fat sweep.
const JET = { jet: 1 }, PLUNGE = { plunge: 1 };
function inWater(g, p) { const t = g.terrain; return !!t && t.inside(p.x, p.z) && p.y < t.waterLevel + 0.15 && t.isWater(p.x, p.z); }
const trident = {
  id: 'tide_trident',
  ...melee({
    base: 0.3, reach: 1.9, radius: 0.12, damage: 9, dmgType: 'cut', minSpeed: 2.2, shove: 1, pieceDv: 3,
    thrust: { speed: 2.2, damageMul: 1.3 }, swingSound: 'whoosh', hitSound: 'sword_hit', color: '#4fb8e8',
    onHit(ctx, c, p) { if (c.status) { c.status.wet = 1; c.status.burn = 0; } burst(ctx.game, 'splash', p, 0.5); },
    onPress(ctx) {
      const st = ctx.state; st.spray = 0;
      if (desktop(ctx) && !locked(ctx, 'plunge')) {
        const gp = kit.aimGround(ctx, 4);
        if (gp && inWater(ctx.game, _p.copy(gp).setY(ctx.game.terrain.waterLevel))) { lock(ctx, 'plunge', 3); ctx.cast(_p, UP, 1, PLUNGE); st.tank = 4; return false; }
      }
      return true;
    },
    onHold(ctx, dt) {
      const st = ctx.state;
      if (ctx.t < 0.3 || (st.tank || 0) <= 0 || (st.sw && st.sw.vel.length() > 2.5 && tracked(ctx))) { st.spray = 0; return; }
      st.spray = 1; st.tank -= dt;
      if (ticks(ctx, 'jet', 0.1, dt)) {
        gripPoint(ctx, 0, 0, -2.25, _p);
        if (desktop(ctx)) { ctx.origin(_p, 0.5); _d.copy(ctx.hand.aimDir); } else gripDir(ctx, 0, 0, -1, _d);
        ctx.cast(_p, _d, 1, JET);
      }
      hapticPulse(ctx, 'jet', 0.08, 0.25, 12);
    },
    onRelease(ctx) { ctx.state.spray = 0; },
    onUpdate(ctx, dt) {
      const st = ctx.state, g = ctx.game;
      if (st.tank === undefined) st.tank = 4;
      if (!st.spray) st.tank = Math.min(4, st.tank + dt);
      gripPoint(ctx, 0, 0, -2.2, _p);
      if (tracked(ctx) && inWater(g, _p)) {
        st.tank = 4;
        if (st.sw && st.sw.vel.y < -2 && !locked(ctx, 'plunge')) { lock(ctx, 'plunge', 3); _p.y = g.terrain.waterLevel; ctx.cast(_p, UP, 1, PLUNGE); ctx.haptic(1, 100); }
      }
      st.charge = st.tank / 4;
    },
    onExecute(ctx, pl) {
      const g = ctx.game, ex = pl.extra;
      if (ex?.jet) {
        const hit = kit.raycast(g, pl.origin, pl.dir, 9, kit.Q.world, ctx.owner);
        if (hit) _a.copy(hit.point); else _a.copy(pl.origin).addScaledVector(pl.dir, 9);
        g.worldFX?.wet?.(_a, 1.6, ctx.owner);
        g.fire?.extinguish?.(_a, 1.8);
        g.worldFX?.impulse?.(_a, 1.5, 2.5, { dir: pl.dir, owner: ctx.owner, coneCos: -1 });
        g.vfx?.beam?.(pl.origin, _a, { color: 0x7fd4ff, width: 0.05, life: 0.12 });
        burst(g, 'splash', _a, 0.4); burst(g, 'splash', pl.origin, 0.2, pl.dir);
        if (ready(ctx, 'jsnd', 0.3)) ctx.sound('splash', pl.origin, { volume: 0.35, pitch: 1.6 });
      } else if (ex?.plunge) {
        g.worldFX?.impulse?.(pl.origin, 5, 13, { up: 0.7, owner: ctx.owner, affectPlayer: false });
        g.worldFX?.wet?.(pl.origin, 7, ctx.owner);
        g.water?.disturb?.(pl.origin, 4);
        burst(g, 'splash', pl.origin, 2.2); g.vfx?.ring?.(pl.origin, UP, { color: 0x7fd4ff, radius: 5, life: 0.5, width: 0.3 });
        ctx.sound('splash', pl.origin, { volume: 1 });
      }
    },
  }),
  model: makeModel((b) => {
    b.paint('#2a78a8', 0, 0.5).rod([0, 0, 0.5], [0, 0, -1.7], 0.02, 0.02, 8);
    b.paint('#c8e8f8', 0, 1).box(0.2, 0.025, 0.03, [0, 0, -1.7]);                                  // crossbar
    for (const x of [-0.09, 0, 0.09]) b.cone(0.022, x === 0 ? 0.3 : 0.24, [x, 0, -1.85 - (x === 0 ? 0.03 : 0)], CONE_FWD, 6);
    b.paint('#7fd4ff', 0.4, 0.8).torus(0.045, 0.014, [0, 0, -1.55], [0, PI2, 0], Math.PI * 1.7, 12, 6);  // spiral shell
  }),
};

// ===================================================================================== bond_spear
// Thrust (melee, 15*k 'cut'). VR: hold the trigger, throw overhand (hand >3.5 m/s), release to hurl; spear speed
// 16 + 2.2 * hand speed (max 55), gravity 0.5, pierces 2 (30 dmg), embeds in the world (remembers the piece).
// Recall: press the trigger while it is out: it flies back at 45 m/s (18 dmg along the path) and rips its piece free.
// Desktop: tap = stab, hold >0.35 s + release = throw along the crosshair, tap = recall.
// Deviations: the flying spear is an arsenal entity drawn with ribbons/glow (not a projectile), per-hand key.
const SPEAR = { len: 1.9, g: 4.9, recall: 45, life: 14 };
const SPEAR_THROW = { throw: 1 }, SPEAR_RECALL = { recall: 1 };
const spearKey = (ctx) => `bond_spear:${ctx.side}`;
const spearBase = melee({
  base: 0.3, reach: 1.6, radius: 0.1, damage: 15, dmgType: 'cut', minSpeed: 2.5, shove: 1.5, pieceDv: 4,
  thrust: { speed: 2.5, damageMul: 1.3 }, swingSound: 'whoosh', hitSound: 'sword_hit', color: '#7fd4ff',
});
const spear = {
  id: 'bond_spear',
  costMode: 'cast',
  ...spearBase,
  unequip(ctx) { arsenalOf(ctx.game)?.entities.clear(spearKey(ctx), ctx.owner); ctx.state.armed = false; spearBase.unequip(ctx); },
  cancel(ctx) { ctx.state.armed = false; },
  press(ctx) {
    const st = ctx.state, ars = arsenalOf(ctx.game);
    if (ars?.entities.find(spearKey(ctx), ctx.owner)) {
      st.armed = false;
      ctx.origin(_p, 0.1); ctx.cast(_p, ctx.hand.aimDir, 1, SPEAR_RECALL); ctx.haptic(0.5, 40);
      return;
    }
    st.armed = true;
    if (desktop(ctx)) startSwing(ctx, 'thrust', 0.2);
  },
  hold(ctx) { ctx.state.charge = ctx.state.armed ? clamp01(ctx.t / 0.35) : 0; },
  release(ctx) {
    const st = ctx.state, h = ctx.hand; st.charge = 0;
    if (!st.armed) return;
    st.armed = false;
    if (ctx.cancelled) return;
    let speed, dir = _d;
    if (desktop(ctx)) { if (ctx.t < 0.35) return; ctx.aim(dir, 4, 60); speed = 28; dir.y += 0.05; dir.normalize(); }
    else {
      if (h.speed < 3.5) return;
      ctx.aim(dir, 4, 60); _a.copy(h.vel).divideScalar(h.speed);
      if (_a.dot(dir) > 0.88) dir.lerp(_a, 0.4).normalize(); else dir.copy(_a);
      speed = clamp(16 + 2.2 * h.speed, 16, 55);
    }
    if (!ctx.commit()) { ctx.fizzle('mana'); return; }
    gripPoint(ctx, 0, 0, -1.2, _p);
    ctx.haptic(0.8, 60); ctx.sound('tk_throw', _p, { volume: 0.8, pitch: 0.8 });
    ctx.cast(_p, dir, speed, SPEAR_THROW);
  },
  update(ctx, dt) {
    const ars = arsenalOf(ctx.game);
    spearBase.update(ctx, dt);
    show(ctx, ars?.entities.find(spearKey(ctx), ctx.owner) ? 0 : 1);
    heldPose(ctx, dt);
  },
  execute(ctx, pl) {
    const g = ctx.game, ars = arsenalOf(g); if (!ars) return;
    const key = spearKey(ctx);
    if (pl.extra?.recall) {
      const e = ars.entities.find(key, ctx.owner); if (!e || e.data.phase === 2) return;
      e.data.phase = 2; e.data.hits.length = 0;
      const pc = e.data.piece;
      if (pc && pieceAlive(pc)) {
        const h = e.ctx.hand; _d.subVectors(h ? h.pos : ctx.owner.position, pc.position).normalize();
        g.pieces?.makeDynamic?.(pc, _d.multiplyScalar(Math.min(900, pc.mass * 8)), null, { immediate: true });
      }
      e.data.piece = null;
      ctx.sound('whoosh', e.pos, { pitch: 1.6 });
      return;
    }
    if (!pl.extra?.throw) { spearBase.execute(ctx, pl); return; }
    ars.entities.clear(key, ctx.owner);
    ars.entities.spawn(ctx, {
      key, cap: 1, life: SPEAR.life, pos: pl.origin,
      data: { vel: pl.dir.clone().multiplyScalar(pl.power), dir: pl.dir.clone(), phase: 0, piece: null, local: new THREE.Vector3(), hits: [], prev: pl.origin.clone() },
      update: spearStep,
    });
  },
  model: makeModel((b) => {
    b.paint('#d8d0c0', 0, 0.2).rod([0, 0, 0.4], [0, 0, -1.4], 0.016, 0.014, 8);
    b.paint('#4a7a9a', 0, 0.2).grip({ length: 0.22, r: 0.02, z: 0.05, wrap: '#2a5a7a', bands: 8 });
    b.paint('#7fd4ff', 0.5, 0.9).cone(0.04, 0.3, [0, 0, -1.55], CONE_FWD, 4);
    b.box(0.07, 0.01, 0.1, [0, 0, -1.45]);
    b.paint('#bfeaff', 0.7, 0.9).box(0.1, 0.008, 0.06, [0, 0, -1.4], [0, 0.5, 0]);
  }),
};
function spearStep(e, dt) {
  const g = e.ctx.game, D = e.data, col = colorOf(e.def), pl = g.player;
  if (e.owner && e.owner.alive === false) return false;
  const hand = e.ctx.hand;
  D.prev.copy(e.pos);
  if (D.phase === 0) {
    D.vel.y -= SPEAR.g * dt;
    e.pos.addScaledVector(D.vel, dt);
    const L = D.vel.length(); D.dir.copy(D.vel).divideScalar(L);
    _a.subVectors(e.pos, D.prev); const seg = _a.length();
    const list = kit.combatantsCopy(g, _combat);
    for (let i = 0; i < list.length; i++) {
      const c = list[i];
      if (c === e.owner || !c.alive || (e.owner && !g.isHostile(e.owner, c)) || D.hits.indexOf(c) >= 0) continue;
      if (kit.sweepCombatant(c, D.prev, e.pos, 0.2) < 0) continue;
      D.hits.push(c); kit.aimPointOf(c, _c);
      kit.hurt(e.ctx, c, 30, 'cut', _c, D.dir);
      burst(g, 'bloodless', _c, 0.6, D.dir); g.audio?.play?.('arrow_hit', _c, { volume: 0.8 });
      if (D.hits.length >= 2) { D.phase = 1; break; }
    }
    if (D.phase === 0 && seg > 1e-4) {
      const hit = kit.raycast(g, D.prev, _a.divideScalar(seg), seg + 0.05, kit.Q.world, e.owner);
      if (hit) {
        e.pos.copy(hit.point); D.phase = 1;
        const pc = hit.owner?.kind === 'piece' ? hit.owner : null;
        if (pc) { D.piece = pc; _q.copy(pc.quaternion).invert(); D.local.copy(hit.point).sub(pc.position).applyQuaternion(_q); }
        g.audio?.play?.('stone_hit', hit.point, { volume: 0.8, pitch: 1.2 });
        burst(g, 'stoneChips', hit.point, 0.5, hit.normal);
      } else if (g.terrain?.inside(e.pos.x, e.pos.z) && e.pos.y < g.terrain.heightAt(e.pos.x, e.pos.z)) { D.phase = 1; e.pos.y = g.terrain.heightAt(e.pos.x, e.pos.z); g.audio?.play?.('stone_hit', e.pos, { volume: 0.6 }); }
    }
  } else if (D.phase === 1) {
    if (D.piece) {
      if (pieceAlive(D.piece)) e.pos.copy(D.local).applyQuaternion(D.piece.quaternion).add(D.piece.position);
      else D.piece = null;
    }
  } else {
    const target = hand ? hand.pos : e.owner?.position;
    if (!target) return false;
    _d.subVectors(target, e.pos); const dist = _d.length();
    if (dist < 0.6) { e.ctx.haptic?.(0.8, 60); g.audio?.play?.('equip', target, { volume: 0.5, pitch: 1.5 }); return false; }
    _d.divideScalar(dist); D.dir.copy(_d).negate().negate();
    e.pos.addScaledVector(_d, Math.min(dist, SPEAR.recall * dt));
    const list = kit.combatantsCopy(g, _combat);
    for (let i = 0; i < list.length; i++) {
      const c = list[i];
      if (c === e.owner || !c.alive || (e.owner && !g.isHostile(e.owner, c)) || D.hits.indexOf(c) >= 0) continue;
      if (kit.sweepCombatant(c, D.prev, e.pos, 0.25) < 0) continue;
      D.hits.push(c); kit.aimPointOf(c, _c);
      kit.hurt(e.ctx, c, 18, 'cut', _c, _d);
      burst(g, 'bloodless', _c, 0.6, _d);
    }
    if (hand) line(e.ctx, hand.pos, e.pos, col, 0.008, 0.6, 0.0, 1);
  }
  const fwd = D.phase === 2 ? -1 : 1;
  _b.copy(e.pos).addScaledVector(D.dir, -SPEAR.len * fwd * (D.phase === 2 ? 1 : 1));
  if (D.phase === 2) { _b.copy(e.pos).addScaledVector(D.dir, SPEAR.len * 0); _b.copy(e.pos).addScaledVector(_d, SPEAR.len); }
  line(e.ctx, _b, e.pos, col, 0.025, 1, 0, 1);
  e.ctx.spells?.fx?.glows?.add(e.pos.x, e.pos.y, e.pos.z, 0.07, col.r, col.g, col.b, 0.9, 0.9);
  return true;
}

// ===================================================================================== cloud_crossing_naginata
// Vault: butt (grip z +0.9) within 0.35 m of the ground, trigger held, hand pushing down >1.2 m/s: +7.5 m/s up and
// 4 m/s along the view (player.addVelocity; 2.5 s lock). Airborne downward slash (>3.5 m/s): cut radius 4.5 and +16*k
// damage on hit; landing: impulse 4 m radius / 7 m/s + no fall damage while airborne. Desktop: hold LMB >0.4 s
// while looking steeply down vaults (instead of Space + aim).
const DIVE = { cut: 1, r: 4.5 }, LAND = { land: 1 };
function naginataVault(ctx) {
  const pl = ctx.game.player, st = ctx.state;
  if (!isLocalPlayer(ctx) || !pl.grounded) return false;
  lock(ctx, 'vault', 2.5);
  lookDir(ctx, _d); _d.y = 0; if (_d.lengthSq() < 1e-4) _d.set(0, 0, -1); _d.normalize();
  pl.addVelocity(_c.set(_d.x * 4, 7.5, _d.z * 4));
  st.air = true; st.airT = 0;
  burst(ctx.game, 'dustPuff', pl.position, 1); ctx.sound('whoosh', pl.position, { pitch: 0.6, volume: 0.9 }); ctx.haptic(1, 100);
  return true;
}
const naginata = {
  id: 'cloud_crossing_naginata',
  ...melee({
    base: 0.3, reach: 1.7, radius: 0.12, damage: 16, dmgType: 'cut', minSpeed: 2.5, shove: 1.5, pieceDv: 5,
    cut: { speed: 2.8, radius: 2, pushApart: 1.5, lockout: 0.4 }, swingSound: 'sword_swing', hitSound: 'sword_hit', color: '#f0c0d8',
    onHit(ctx, c, p, k) { if (ctx.state.air) hurt(ctx, c, 16 * k, 'cut', p, null); },
    onHold(ctx) {
      if (desktop(ctx) && ctx.t > 0.4 && !locked(ctx, 'vault') && ctx.game.rig.headForward.y < -0.6) naginataVault(ctx);
    },
    onUpdate(ctx, dt) {
      const st = ctx.state, g = ctx.game, sw = st.sw;
      if (st.air) {
        st.airT += dt;
        const mo = motion(ctx); if (mo) mo.noFallDamage = true;
        if (st.airT > 0.3 && g.player.grounded) { st.air = false; ctx.cast(g.player.position, UP, 1, LAND); }
        else if (sw && sw.vel.y < -3.5 && !locked(ctx, 'dive')) {
          lock(ctx, 'dive', 0.8);
          gripDir(ctx, 0, 0, -1, _a); _n.crossVectors(_a, _d.copy(sw.vel).normalize());
          if (_n.lengthSq() > 0.25) { gripPoint(ctx, 0, 0, -1.6, _p); ctx.cast(_p, _n.normalize(), 1.5, DIVE); }
        }
        return;
      }
      if (!tracked(ctx) || !sw || !ctx.active || locked(ctx, 'vault')) return;
      gripPoint(ctx, 0, 0, 0.9, _p);
      const gy = g.terrain && g.terrain.inside(_p.x, _p.z) ? g.terrain.heightAt(_p.x, _p.z) : -99;
      if (_p.y - gy < 0.35 && ctx.hand.vel.y < -1.2 && ctx.hand.buttons?.trigger?.pressed !== false) naginataVault(ctx);
    },
    onExecute(ctx, pl) {
      if (!pl.extra?.land) return;
      const g = ctx.game;
      g.worldFX?.impulse?.(pl.origin, 4, 7, { up: 0.5, owner: ctx.owner, affectPlayer: false });
      burst(g, 'dustPuff', pl.origin, 1.4); g.vfx?.ring?.(pl.origin, UP, { color: 0xf0c0d8, radius: 4, life: 0.4, width: 0.2 });
      ctx.sound('land', pl.origin, { volume: 0.9 });
    },
  }),
  cancel(ctx) { ctx.state.air = false; },
  model: makeModel((b) => {
    b.paint('#3a1a24', 0, 0.6).rod([0, 0, 0.9], [0, 0, -1.3], 0.018, 0.016, 8);                  // lacquered shaft
    b.paint('#c8a860', 0, 0.9).cyl(0.021, 0.021, 0.04, [0, 0, 0.9], RX, 8);                      // butt cap
    b.paint('#d8c8b0', 0, 0.5).grip({ length: 0.22, r: 0.021, z: 0.05, wrap: '#e8d8c0', bands: 7 });
    b.paint('#e8eef4', 0, 1).blade({ length: 0.7, width: 0.04, thick: 0.007, start: -1.3, curve: 0.08, tip: 0.1, edge: '#ffd8ec', edgeGlow: 0.6 });
    b.paint('#c8a860', 0, 0.9).cyl(0.04, 0.04, 0.012, [0, 0, -1.3], RX, 12);                      // oval guard
    b.paint('#f0a8c8', 0.15, 0.3).box(0.012, 0.16, 0.012, [0.02, -0.1, -1.18]).box(0.01, 0.18, 0.01, [-0.01, -0.12, -1.2]);   // silk ribbon
  }),
};

export default [ogreClub, bellMace, gauntlets, flail, maul, halberd, scythe, trident, spear, naginata];
