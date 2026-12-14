// Weapon archetypes: factories returning def hooks. Spread them into a def and pass callbacks for the
// entry's personality:   export default [{ id: 'x', ...melee({ reach: 1, damage: 16, onHit(ctx, c, p, k, info) {...} }), model }]
// Every archetype: works on either hand, on desktop (synthetic swing / tap / hold fallbacks), for AI casters
// (VirtualHand) and in network replays (effects that others must see go through ctx.cast -> execute), and
// cleans up on unequip / cancel / death. Callbacks receive the HandCtx; execute-side callbacks receive the
// replay-safe ctx (ctx.authority honoured by kit / hurt).
//
//   melee(o)   swept blade / club / polearm: speed-scaled hits, world cuts, slams, thrusts, desktop swing arcs
//   bow(o)     two-handed draw (other hand pinches the string near the bow), desktop hold-to-draw
//   gun(o)     tap / auto fire, magazine + reload (auto / upward flick), recoil kick, ammo glow bar
//   thrown(o)  conjure on press, throw on release with hand velocity, optional returning + catch
//   shield(o)  held ward (blocks / parries projectiles, beams, blades), charges, bash / thrust callback
import * as THREE from 'three';
import { Ward } from '../../magic/spells/index.js';
import {
  kit, colorOf, tracked, desktop, ready, lock, locked, startCooldown, gripPose, gripPoint, startSwing, desktopArc,
  animStep, swinging, animating, heldPose, kick, show, fxCtx, throwVelocity, edge, hapticPulse, thrusting, burst, line, arsenalOf,
} from './core.js';
import { kFactor, drawAmount, rollOf, clamp, clamp01 } from './pure.js';
import { edgeQuality, gripsPre, gripsEnd, grip2K, grip2Input, grip2Holding, stickTry, GRIP2, STICK } from './grips.js';
import { heldModel as goreHeldModel } from './core.js';      // gore G6: blood on the held blade

const _gp = new THREE.Vector3(), _gq = new THREE.Quaternion(), _ax = new THREE.Vector3(), _base = new THREE.Vector3(), _tip = new THREE.Vector3();
const _v = new THREE.Vector3(), _d = new THREE.Vector3(), _n = new THREE.Vector3(), _p = new THREE.Vector3(), _p2 = new THREE.Vector3();
const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3(), _up = new THREE.Vector3(0, 1, 0);
const _plane = new THREE.Plane();
const _combat = [];
const _col = new THREE.Color(), _SHAFT = new THREE.Color('#d8c8a0');
const _info = { k: 1, speed: 0, dir: new THREE.Vector3(), vel: new THREE.Vector3(), thrust: false, upswing: false, point: new THREE.Vector3(), piece: null,
  // weapon archetypes (grips.js) + gore.strike inputs: cut quality, blade segment now (a, b) and one frame earlier (pa, pb)
  q: 1, edge: 1, steady: 1, flat: null, wedge: false, clean: false, axis: new THREE.Vector3(), sharp: 1, wound: null,
  a: null, b: null, pa: null, pb: null, side: 'right', def: null, target: null, lever: 1 };
const CUT_EXTRA = { cut: 1, r: 2 }, CUT_EXTRA_CLEAN = { cut: 1, r: 2, pa: 0.15 }, SLAM_EXTRA = { slam: 1 };
const _cutN = new THREE.Vector3();

// =====================================================================================================
// MELEE
// =====================================================================================================
/**
 * Swept melee weapon. Options (all optional):
 *   base 0.1 (blade start from the grip along -Z), reach 0.9 (blade length), radius 0.07 (hit thickness),
 *   damage 15, dmgType 'cut', minSpeed 3 (m/s at the tip), kDiv 3 / kMin 0.3 / kMax 2 (k = clamp(v/kDiv)),
 *   perTarget 0.4 (s between hits on one target), shove 2 (m/s knock along the swing, ×k),
 *   pieceDv 6 (m/s to a piece the blade strikes, ×k; 0 = none), pieceRadius 0.35,
 *   cut {speed 3, radius 2, pushApart 1.5, lockout 0.3, trenchDepth 0} — the blade slices pieces it touches,
 *   slam {speed 3, at 1 (fraction of reach = head), radius 0.25, lockout 0.8, onSlam(ctx, point, k, pl)} — head
 *        driven into the ground (execute-side, replicated); desktop: a 'chop' arc slams if ground is within 1.8 m,
 *   thrust {speed 2.5, damageMul 1.3} — tip moving along the blade axis (polearms) sets info.thrust,
 *   twoHand {dist 0.3, capWithout 0.8} — k is capped unless the other hand is near the grip (greatswords),
 *   swingSound 'sword_swing', hitSound 'sword_hit', color (trail; def.color), trail true, arcDuration 0.24,
 *   arc(ctx) -> 'slash'|'chop'|'upper'|'thrust'... (desktop arc chooser; default from the mouse flick)
 * Weapon archetypes (grips.js, docs/ARSENAL-IMPL.md 'Weapon archetypes'):
 *   sharp 0..1 / wound 'slash'|'stab'|'blunt' (gore.strike metadata; defaults from dmgType),
 *   edge {flat [1,0,0], min 0.55, clean 0.85, wedgeMul 1, cleanMul 1, cleanRadius, cleanPushApart 0.15, lag, maxDeg,
 *     onQuality(ctx, q, info)} — cut quality q per frame (info.q / info.edge / info.steady / info.wedge / info.clean);
 *     q < min: no piece cut (wedge), q >= clean: clean cut; 'blade:cut' / 'blade:wedge' events carry q,
 *   grip2 {shaft [z0,z1], tol, lever [min,max], spacing, capWithout 0.6, droop 0.26, lag 0.06, blend 0.7} — two-hand
 *     slide grip (info.lever), stick {...grips.STICK} — stab and stick, kMul(ctx, info, k) -> extra k factor.
 * Callbacks: onHit(ctx, target, point, k, info) onPiece(ctx, piece, point, k, info) onSwing(ctx, info) (swing start)
 *   onPress(ctx) -> return false to skip the desktop swing; onHold(ctx, dt); onRelease(ctx); onUpdate(ctx, dt);
 *   onExecute(ctx, pl) (your own ctx.cast payloads; cut/slam payloads are handled here).
 */
export function melee(o = {}) {
  const cfg = {
    base: 0.1, reach: 0.9, radius: 0.07, damage: 15, dmgType: 'cut', minSpeed: 3, kDiv: 3, kMin: 0.3, kMax: 2,
    perTarget: 0.4, shove: 2, pieceDv: 6, pieceRadius: 0.35, cut: null, slam: null, thrust: null, twoHand: null,
    swingSound: 'sword_swing', hitSound: 'sword_hit', trail: true, arcDuration: 0.24, edge: null, grip2: null, stick: null, ...o,
  };
  if (cfg.edge) cfg.edge = { min: 0.55, clean: 0.85, ...(cfg.edge === true ? {} : cfg.edge) };
  if (cfg.grip2) cfg.grip2 = { ...GRIP2, ...(cfg.grip2 === true ? {} : cfg.grip2) };
  if (cfg.stick) cfg.stick = { ...STICK, ...(cfg.stick === true ? {} : cfg.stick) };
  if (cfg.sharp === undefined) cfg.sharp = cfg.dmgType === 'cut' ? 1 : 0;
  if (cfg.wound === undefined) cfg.wound = cfg.dmgType === 'cut' ? 'slash' : cfg.dmgType === 'impact' || cfg.dmgType === 'blast' ? 'blunt' : null;
  const G2 = cfg.grip2;
  return {
    arch: G2 ? 'grip2' : cfg.stick && cfg.thrust ? 'stick' : 'melee',       // def.arch (sandbox fighter AI scripts)
    meleeGore: { wound: cfg.wound, sharp: cfg.sharp, dmgType: cfg.dmgType, reach: cfg.reach, base: cfg.base, thrust: !!cfg.thrust },   // gore G6 (read-only)
    ...(G2 ? { input(ctx) { if (ctx.local) grip2Input(ctx, G2); }, claimsGrip: grip2Holding } : null),
    equip(ctx) { ctx.state.sw = null; },
    unequip(ctx) { gripsEnd(ctx); ctx.state.sw = null; if (ctx.state.anim) ctx.state.anim.on = false; heldPose(ctx, 0); },
    press(ctx) {
      if (cfg.onPress && cfg.onPress(ctx) === false) return;
      if (desktop(ctx)) startSwing(ctx, cfg.arc ? cfg.arc(ctx) : desktopArc(ctx), cfg.arcDuration);
    },
    hold(ctx, dt) { cfg.onHold?.(ctx, dt); },
    release(ctx) { cfg.onRelease?.(ctx); },
    update(ctx, dt) {
      animStep(ctx, dt);
      if (G2 || cfg.stick) gripsPre(ctx, cfg, dt);      // two-hand grip / stuck blade (pose override)
      meleeStep(ctx, cfg, dt);
      cfg.onUpdate?.(ctx, dt);
      heldPose(ctx, dt);
    },
    execute(ctx, pl) {
      const ex = pl.extra;
      if (ex && ex.cut) meleeCutExecute(ctx, pl, cfg);
      else if (ex && ex.slam) cfg.slam?.onSlam?.(ctx, pl.origin, pl.power, pl);
      else cfg.onExecute?.(ctx, pl);
    },
  };
}

/** One frame of the swept blade (exported for custom weapons that need it outside melee()). */
export function meleeStep(ctx, cfg, dt) {
  const h = ctx.hand, g = ctx.game;
  if (!h || dt <= 0) return 0;
  const st = ctx.state.sw || (ctx.state.sw = { base: new THREE.Vector3(), tip: new THREE.Vector3(), head: new THREE.Vector3(), has: false, hits: new Map(), active: false, vel: new THREE.Vector3(), slamTried: false });
  gripPose(ctx, _gp, _gq);
  _ax.set(0, 0, -1).applyQuaternion(_gq);
  _base.copy(_gp).addScaledVector(_ax, cfg.base);
  _tip.copy(_gp).addScaledVector(_ax, cfg.base + cfg.reach);
  // skipped frames (pause, menu, death, severed arm: update was not called) leave a stale sample: no fake speed
  const gap = frameGap(ctx, st);
  if (gap || !st.has || _tip.distanceToSquared(st.tip) > 0.36 || ctx.state.stuck) {     // first frame / gap / teleport / snap turn / stuck blade
    st.base.copy(_base); st.tip.copy(_tip); st.has = true; st.active = false; return 0;
  }
  // tip velocity relative to the owner's own motion (walking with a sword is not a swing). Tracked local hands
  // move in real time while dt is game time (slow motion): divide by the real elapsed time for them.
  const vdt = tracked(ctx) && ctx.local ? dt / (g.time.slow || 1) : dt;
  st.vel.subVectors(_tip, st.tip).divideScalar(vdt);
  const ov = ctx.owner?.velocity;
  if (ov && ov.isVector3) st.vel.sub(ov);
  const speed = st.vel.length();
  const desk = desktop(ctx);
  const muted = desk ? !swinging(ctx) : false;
  let hits = 0;
  if (speed >= cfg.minSpeed && !muted) {
    let k = kFactor(speed, cfg.kDiv, cfg.kMin, cfg.kMax);
    if (cfg.twoHand && !(ctx.otherHand && ctx.otherHand.pos.distanceTo(h.pos) < (cfg.twoHand.dist ?? 0.3))) k = Math.min(k, cfg.twoHand.capWithout ?? 0.8);
    if (cfg.grip2) { k = grip2K(ctx, cfg.grip2, k); _info.lever = ctx.state.g2?.on ? ctx.state.g2.lever : 1; } else _info.lever = 1;
    _info.k = k; _info.speed = speed; _info.vel.copy(st.vel); _info.dir.copy(st.vel).divideScalar(speed);
    _info.thrust = !!cfg.thrust && st.vel.dot(_ax) > (cfg.thrust.speed ?? 2.5);
    _info.upswing = st.vel.y > 3;
    meleeInfo(ctx, cfg, st);
    if (cfg.kMul) { k *= cfg.kMul(ctx, _info, k); _info.k = k; }
    if (!st.active) {
      st.active = true;
      if (ready(ctx, 'swingSnd', 0.22)) g.audio?.play?.(cfg.swingSound, _tip, { volume: clamp(speed / 10, 0.3, 0.9), pitch: 0.85 + Math.min(0.4, speed / 30) });
      cfg.onSwing?.(ctx, _info);
    }
    hits += meleeHitCombatants(ctx, cfg, st, k);
    if (!ctx.state.stuck) hits += meleeHitPieces(ctx, cfg, st, k);
    if (cfg.stick?.ground && !ctx.state.stuck) hits += meleeHitGround(ctx, cfg);
    if (cfg.trail !== false && ctx.spells?.fx) {
      colorOf(ctx.def); const c = cfg.color ? (cfg._c || (cfg._c = new THREE.Color(cfg.color))) : ctx.def._col;
      const rib = ctx.spells.fx.ribbons;
      rib.start();
      rib.point(st.base.x, st.base.y, st.base.z, 0.01, c.r, c.g, c.b, 0.05, 0);
      rib.point(st.tip.x, st.tip.y, st.tip.z, 0.035, c.r, c.g, c.b, clamp01(speed / 14) * 0.7, 0.4);
      rib.point(_tip.x, _tip.y, _tip.z, 0.05, c.r, c.g, c.b, clamp01(speed / 10), 0.6);
      rib.end();
    }
  } else if (speed < cfg.minSpeed * 0.6) st.active = false;
  // slams (blunt): head moving down into the ground
  if (cfg.slam && !locked(ctx, 'slam')) meleeSlam(ctx, cfg, st, speed, desk);
  st.base.copy(_base); st.tip.copy(_tip);
  return hits;
}

/** Per-frame archetype fields of the shared swing info (edge quality, gore.strike inputs). */
function meleeInfo(ctx, cfg, st) {
  _info.side = ctx.side; _info.def = ctx.def; _info.target = null;
  _info.axis.copy(_ax); _info.a = _base; _info.b = _tip; _info.pa = st.base; _info.pb = st.tip;
  _info.sharp = cfg.sharp; _info.wound = _info.thrust ? 'stab' : cfg.wound;
  const E = cfg.edge;
  if (E) {
    const eq = edgeQuality(ctx, st, undefined, E);
    _info.q = eq.q; _info.edge = eq.edge; _info.steady = eq.steady; _info.flat = eq.hasFlat ? eq.flat : null;
    _info.wedge = !_info.thrust && eq.q < E.min; _info.clean = !_info.thrust && eq.q >= E.clean;
  } else { _info.q = 1; _info.edge = 1; _info.steady = 1; _info.flat = null; _info.wedge = false; _info.clean = false; }
}

/** Fill kit.BLADE_CUT from the swing info and emit `name` ('blade:cut' | 'blade:wedge'). n = cut plane normal or null. */
function emitBlade(ctx, name, kind, piece, target, n) {
  const g = ctx.game, e = kit.BLADE_CUT;
  if (!g.events) return;
  e.kind = kind; e.side = ctx.side; e.owner = ctx.owner; e.def = ctx.def; e.local = !!ctx.local; e.authority = ctx.authority !== false;
  e.speed = _info.speed; e.k = _info.k; e.q = _info.q; e.edge = _info.edge; e.steady = _info.steady; e.clean = _info.clean; e.wedge = _info.wedge;
  e.thrust = _info.thrust; e.sharp = _info.sharp; e.wound = _info.wound; e.hasFlat = !!_info.flat;
  kit.setArr3(e.dir, _info.dir); kit.setArr3(e.axis, _info.axis); kit.setArr3(e.point, _info.point);
  if (n) kit.setArr3(e.normal, n); else kit.setArr3(e.normal, _info.dir);
  if (_info.flat) kit.setArr3(e.flat, _info.flat);
  e.piece = piece; e.target = target; e.time = g.time.now;
  g.events.emit(name, e);
}

/** Stick option ground anchor: the tip driven into the terrain. */
function meleeHitGround(ctx, cfg) {
  const ter = ctx.game.terrain;
  if (!ter || !ter.inside?.(_tip.x, _tip.z)) return 0;
  const y = ter.heightAt(_tip.x, _tip.z);
  if (_tip.y > y + 0.02) return 0;
  _p.set(_tip.x, y, _tip.z);
  _info.point.copy(_p); _info.piece = null;
  return stickTry(ctx, cfg, 'ground', null, _p, _info) ? 1 : 0;
}

/**
 * True when frames were skipped since the last call for this state object (time.frame advances every Game.frame,
 * even while paused or when a caster is blocked and its def.update is not called). Records the current frame.
 */
export function frameGap(ctx, st) {
  const f = ctx.game.time?.frame;
  if (f === undefined) return false;
  const gap = st._f !== undefined && f - st._f > 1;
  st._f = f;
  return gap;
}

/** Remember when a combatant was struck; prunes dead / expired entries so the map stays small. */
function meleeMarkHit(st, c, now, perTarget) {
  if (st.hits.size > 16) for (const [o, t] of st.hits) if (!o.alive || now - t > perTarget) st.hits.delete(o);
  st.hits.set(c, now);
}

function meleeHitCombatants(ctx, cfg, st, k) {
  const g = ctx.game, owner = ctx.owner, now = g.time.now;
  const r = cfg.slam ? Math.max(cfg.radius, cfg.slam.radius ?? 0.25) : cfg.radius;
  const list = kit.combatantsCopy(g, _combat);
  let n = 0;
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (c === owner || !c.alive || (owner && !g.isHostile(owner, c))) continue;
    const last = st.hits.get(c);
    if (last !== undefined && now - last < cfg.perTarget) continue;
    if (kit.sweepCombatant(c, st.tip, _tip, r) < 0 && kit.sweepCombatant(c, _base, _tip, r) < 0) continue;
    meleeMarkHit(st, c, now, cfg.perTarget);
    const gr = g.gore && !g.gore.__null && typeof g.gore.strike === 'function' ? g.gore : null;     // gore G6
    const gPart = gr ? gr.contact(c, _base, _tip, _p) : (kit.aimPointOf(c, _p), -1);              // real contact point
    _info.point.copy(_p); _info.piece = null; _info.target = c;
    const E = cfg.edge;
    const dmg = cfg.damage * k * (_info.thrust ? (cfg.thrust.damageMul ?? 1.3) : 1) * (E ? (_info.wedge ? (E.wedgeMul ?? 1) : _info.clean ? (E.cleanMul ?? 1) : 1) : 1);
    const dealt = kit.hurt(ctx, c, dmg, cfg.dmgType, _p, _info.dir);
    if (gr && (dealt > 0 || ctx.authority === false)) goreStrike(ctx, gr, c, cfg, st, dealt, gPart);
    if (E) { E.onQuality?.(ctx, _info.q, _info); if (cfg.dmgType === 'cut') emitBlade(ctx, 'blade:cut', 'body', null, c, swingPlaneN()); }
    if (cfg.shove && (ctx.authority !== false || c === g.player)) {
      _a.copy(_info.dir).multiplyScalar(0.85); _a.y += 0.15; _a.normalize().multiplyScalar(cfg.shove * k * (c.mass || 80));
      c.applyImpulse?.(_a);
    }
    if (!gr || !(dealt > 0)) burst(g, 'bloodless', _p, 0.5 + 0.3 * k, _info.dir);   // with gore: the body's own hit feedback
    g.audio?.play?.(cfg.hitSound, _p, { volume: 0.6 + 0.2 * k, pitch: 1.1 - 0.1 * k });
    ctx.haptic(Math.min(1, 0.45 + 0.25 * k), 45);
    if (ctx.local && !ctx.inExecute) ctx.spells?.broadcastKit?.(ctx, 'melee', _p, _info.dir, { damage: dmg, dmgType: cfg.dmgType });
    cfg.onHit?.(ctx, c, _p, k, _info);
    if (cfg.stick && c.alive) stickTry(ctx, cfg, 'body', c, _p, _info);
    n++;
    if (ctx.state.stuck) break;
  }
  return n;
}

const _gs = { kind: null, a: null, b: null, pa: null, pb: null, dir: null, speed: 0, axis: null, flat: null, edge: 1, sharp: 1, damage: 0,
  owner: null, authority: true, model: null, assist: false, thrust: false, dmgType: null, length: 0.9, side: null, point: null, part: -1 };
/** gore G6: report a body hit to game.gore.strike (limb off / death cut on the real blade plane, stab, bruise, wound). */
function goreStrike(ctx, gr, c, cfg, st, dealt, part) {
  const o = _gs;
  o.kind = _info.thrust ? 'stab' : (cfg.wound || null); o.a = _base; o.b = _tip; o.pa = st.base; o.pb = st.tip;
  o.dir = _info.dir; o.speed = _info.speed; o.axis = _info.axis; o.flat = _info.flat; o.edge = _info.edge; o.sharp = cfg.sharp;
  o.damage = dealt || 0; o.owner = ctx.owner; o.authority = ctx.authority !== false; o.model = goreHeldModel(ctx);
  o.assist = desktop(ctx) || !ctx.local; o.thrust = _info.thrust; o.dmgType = cfg.dmgType; o.length = cfg.reach; o.side = ctx.side;
  o.point = _p; o.part = part;
  gr.strike(c, o);
}

/** Cut-plane normal of the current swing (axis x dir) in a scratch vector; null when degenerate (thrust). */
function swingPlaneN() { _cutN.crossVectors(_info.axis, _info.dir); const l = _cutN.length(); return l > 1e-4 ? _cutN.divideScalar(l) : null; }

function meleeHitPieces(ctx, cfg, st, k) {
  const g = ctx.game;
  _d.subVectors(_tip, st.tip);
  const len = _d.length();
  let hit = null;
  if (len > 1e-4) { _d.divideScalar(len); hit = kit.raycast(g, st.tip, _d, len + 0.05, kit.Q.pieces, ctx.owner); }
  if (!hit) { _d.subVectors(_tip, _base); const l2 = _d.length(); if (l2 > 1e-4) hit = kit.raycast(g, _base, _d.divideScalar(l2), l2, kit.Q.pieces, ctx.owner); }
  // the swept quad's diagonal (base now -> tip a frame ago): thin targets (a rope, a bamboo) between two blade lines
  if (!hit) { _d.subVectors(st.tip, _base); const l3 = _d.length(); if (l3 > 1e-4) hit = kit.raycast(g, _base, _d.divideScalar(l3), l3, kit.Q.pieces, ctx.owner); }
  if (!hit || !hit.owner || (hit.owner.kind !== 'piece' && hit.owner.kind !== 'flesh')) return 0;
  const piece = hit.owner;
  const fleshHit = piece.kind === 'flesh';           // gore G7: corpses / flesh pieces are cut along the blade plane (sever.cutAt)
  _p.copy(hit.point);
  _info.point.copy(_p); _info.piece = piece; _info.target = null;
  const speed = _info.speed, E = cfg.edge;
  if (E) E.onQuality?.(ctx, _info.q, _info);
  // stab-and-stick: a thrust (or a wedged bad-edge swing) binds the blade to the piece
  if (!fleshHit && cfg.stick && stickTry(ctx, cfg, 'piece', piece, _p, _info)) {
    if (_info.wedge) emitBlade(ctx, 'blade:wedge', 'piece', piece, null, null);
    cfg.onPiece?.(ctx, piece, _p, k, _info);
    return 1;
  }
  if (cfg.cut && speed >= (cfg.cut.speed ?? 3) && !(E && _info.wedge) && !locked(ctx, 'cut')) {
    lock(ctx, 'cut', piece.cutLock ?? cfg.cut.lockout ?? 0.3);                  // piece.cutLock: practice targets
    _n.crossVectors(_ax, _info.dir).normalize();
    if (_n.lengthSq() < 0.5) return 0;
    const ex = E && _info.clean && E.cleanPushApart !== null ? CUT_EXTRA_CLEAN : CUT_EXTRA;
    ex.r = piece.cutRadius ?? (ex === CUT_EXTRA_CLEAN ? E.cleanRadius ?? cfg.cut.radius : cfg.cut.radius) ?? 2;   // piece.cutRadius: practice targets
    if (ex === CUT_EXTRA_CLEAN) ex.pa = E.cleanPushApart ?? 0.15;
    emitBlade(ctx, 'blade:cut', 'piece', piece, null, _n);          // before the cast: listeners see it before piece:cut
    ctx.cast(_p, _n, k, ex);                                   // replicated world cut (meleeCutExecute)
    ctx.haptic(_info.clean ? 0.6 : 0.7, _info.clean ? 30 : 45);
    if (!fleshHit) cfg.onPiece?.(ctx, piece, _p, k, _info);
    return 1;
  }
  if (fleshHit) return 0;
  if (E && _info.wedge && cfg.cut && speed >= (cfg.cut.speed ?? 3) && ready(ctx, 'wedge', 0.3)) { emitBlade(ctx, 'blade:wedge', 'piece', piece, null, null); ctx.haptic(0.8, 80); }
  if (cfg.pieceDv && (st.lastPiece !== piece || ready(ctx, 'piece', 0.25))) {
    st.lastPiece = piece;
    g.pieces?.applyImpulseSphere?.(_p, cfg.pieceRadius, cfg.pieceDv * k, { dir: _info.dir, coneCos: -1, owner: ctx.owner, damage: cfg.damage * 0.5 * k * (E && _info.wedge ? (E.wedgeMul ?? 0.4) : 1), breakStatic: !(E && _info.wedge) });   // a wedged (bad-edge) blade does not shatter static posts
    const snd = piece.material?.sound;
    g.audio?.play?.(snd === 'wood' || snd === 'leaf' ? 'wood_hit' : snd === 'glass' ? 'glass_break' : 'stone_hit', _p, { volume: 0.5 + 0.2 * k });
    burst(g, snd === 'wood' || snd === 'leaf' ? 'woodSplinters' : 'stoneChips', _p, 0.35 + 0.2 * k, _info.dir);
    ctx.haptic(0.55, 35);
    cfg.onPiece?.(ctx, piece, _p, k, _info);
    return 1;
  }
  return 0;
}

/** Execute side of a melee world cut (runs on every peer). pl.origin = point, pl.dir = plane normal, extra.r. */
export function meleeCutExecute(ctx, pl, cfg) {
  const g = ctx.game;
  _plane.setFromNormalAndCoplanarPoint(pl.dir, pl.origin);
  const n = kit.cutWorld(g, _plane, pl.origin, pl.extra.r ?? 2, { owner: ctx.owner, pushApart: pl.extra.pa ?? cfg?.cut?.pushApart ?? 1.5, trenchDepth: cfg?.cut?.trenchDepth ?? 0 });
  g.audio?.play?.('slash', pl.origin, { volume: 0.8 });
  burst(g, 'stoneChips', pl.origin, 0.5, pl.dir);
  return n;
}

function meleeSlam(ctx, cfg, st, speed, desk) {
  const g = ctx.game, S = cfg.slam;
  const at = cfg.base + cfg.reach * (S.at ?? 1);
  _p.copy(_gp).addScaledVector(_ax, at);                  // head now
  const vy = st.vel.y;
  let ground = null;
  if (!desk && vy < -(S.speed ?? 3) && speed >= (S.speed ?? 3)) {
    const ter = g.terrain;
    const r = S.radius ?? 0.25;
    if (ter && ter.inside(_p.x, _p.z) && _p.y - ter.heightAt(_p.x, _p.z) < r + 0.12) { ground = _p2.set(_p.x, ter.heightAt(_p.x, _p.z), _p.z); }
    else {
      const hit = kit.raycast(g, _p, _c.set(0, -1, 0), r + 0.15, kit.Q.ground, ctx.owner);
      if (hit) ground = _p2.copy(hit.point);
    }
  } else if (desk) {
    const a = ctx.state.anim;
    if (a && a.on && a.kind === 'chop' && a.t >= a.dur * 0.85) {
      if (!st.slamTried) {
        st.slamTried = true;
        const hit = kit.raycast(g, _p, _c.set(0, -1, 0), 1.8, kit.Q.ground, ctx.owner);
        if (hit) ground = _p2.copy(hit.point);
      }
    } else st.slamTried = false;
  }
  if (!ground) return;
  const k = desk ? 1.4 : kFactor(speed, cfg.kDiv, cfg.kMin, cfg.kMax);
  lock(ctx, 'slam', S.lockout ?? 0.8);
  ctx.haptic(0.9, 120);
  _d.set(0, -1, 0);
  ctx.cast(ground, _d, k, SLAM_EXTRA);
}

// =====================================================================================================
// BOW
// =====================================================================================================
/**
 * Two-handed bow (set twoHanded:true + costMode:'cast' on the def; the catalogue usually does the first).
 * VR: the OTHER hand squeezes its trigger near the string (nockRadius of the nock point) and pulls back:
 *   draw d = 0..1 from the hand separation [drawMin, drawMax]; releasing that trigger looses along draw hand -> bow.
 *   The bow hand's own trigger also works as a one-handed hold-to-draw (accessibility; same as desktop).
 * Desktop: hold the trigger (LMB) drawTime seconds for a full draw, release to loose along the crosshair.
 * Options: drawMin 0.1, drawMax 0.75, drawTime 1, nockRadius 0.3, minLoose 0.15, top [0,0.72,0.1], bottom
 *   [0,-0.72,0.1] (limb tips in grip space, for the string), restZ 0.1 (string rest), stringColor, assist 3,
 *   fullHold 0.3, speed(d) -> m/s, arrow(ctx, d) -> projectile options (custom 'arrow' style; damage etc.).
 * Callbacks: onLoose(ctx, projectile, d) onFullDraw(ctx) onDraw(ctx, d, dt).
 */
export function bow(o = {}) {
  const cfg = { drawMin: 0.1, drawMax: 0.75, drawTime: 1, nockRadius: 0.3, minLoose: 0.15, top: [0, 0.72, 0.1], bottom: [0, -0.72, 0.1], restZ: 0.1, assist: 3, fullHold: 0.3, speed: (d) => 20 + 60 * d, ...o };
  const reset = (ctx) => { const st = ctx.state; st.mode = null; st.draw = 0; st.charge = 0; st.fullT = 0; st.fullFx = false; };
  return {
    arch: 'bow',
    equip: reset,
    unequip(ctx) { reset(ctx); heldPose(ctx, 0); },
    cancel: reset,
    press(ctx) { const st = ctx.state; if (!st.mode) { st.mode = 'self'; ctx.sound('bow_draw', null, { volume: 0.5 }); } },
    hold(ctx, dt) { const st = ctx.state; if (st.mode === 'self') st.draw = Math.min(1, ctx.t / cfg.drawTime); },
    release(ctx) { const st = ctx.state; if (st.mode !== 'self') return; if (ctx.cancelled) { reset(ctx); return; } bowLoose(ctx, cfg); },
    update(ctx, dt) {
      const st = ctx.state, other = ctx.otherHand;
      // a string draw left over from before a pause / menu / death (update was skipped) is dropped, never loosed
      if (frameGap(ctx, st) || ctx.owner?.alive === false) {
        if (st.mode === 'string') reset(ctx);
      }
      // VR string draw with the other hand
      if (other && tracked(ctx) && other.buttons?.trigger) {
        const trig = other.buttons.trigger.pressed;
        const e = edge(ctx, 'string', trig);
        gripPoint(ctx, 0, 0, cfg.restZ, _p);
        if (!st.mode && e === 1 && other.pos.distanceTo(_p) < cfg.nockRadius) {
          if ((ctx.caster?.cooldowns?.[ctx.side] ?? 0) > 0) ctx.fizzle('cooldown');
          else { st.mode = 'string'; ctx.haptic(0.3, 20); other.haptic?.(0.4, 25); ctx.sound('bow_draw', other.pos, { volume: 0.55 }); }
        }
        if (st.mode === 'string') {
          if (!trig) bowLoose(ctx, cfg);
          else st.draw = drawAmount(other.pos.distanceTo(ctx.hand.pos), cfg.drawMin, cfg.drawMax);
        }
      }
      const d = st.draw || 0;
      st.charge = d;
      if (st.mode) {
        cfg.onDraw?.(ctx, d, dt);
        hapticPulse(ctx, 'creak', 0.11 - 0.05 * d, 0.06 + 0.3 * d, 15);
        if (st.mode === 'string') hapticPulse(ctx, 'creak2', 0.12, 0.05 + 0.25 * d, 12);
        if (d >= 0.98) {
          st.fullT = (st.fullT || 0) + dt;
          if (st.fullT >= cfg.fullHold && !st.fullFx) { st.fullFx = true; ctx.sound('magic_generic', null, { volume: 0.45, pitch: 1.9 }); ctx.haptic(0.5, 30); cfg.onFullDraw?.(ctx); }
        } else { st.fullT = 0; st.fullFx = false; }
      }
      bowDrawString(ctx, cfg, d);
      heldPose(ctx, dt);
    },
  };
}

function bowNock(ctx, cfg, d, out) {
  const st = ctx.state;
  if (st.mode === 'string' && ctx.otherHand) return out.copy(ctx.otherHand.pos);
  return gripPoint(ctx, 0, 0, cfg.restZ + 0.5 * d, out);
}

function bowDrawString(ctx, cfg, d) {
  const fx = ctx.spells?.fx; if (!fx) return;
  gripPoint(ctx, cfg.top[0], cfg.top[1], cfg.top[2], _a);
  gripPoint(ctx, cfg.bottom[0], cfg.bottom[1], cfg.bottom[2], _b);
  bowNock(ctx, cfg, d, _c);
  const sc = cfg._sc || (cfg._sc = new THREE.Color(cfg.stringColor || '#ffe7a0'));
  const w = 0.004 + 0.003 * d, al = 0.75 + 0.25 * d;
  line(ctx, _a, _c, sc, w, al);
  line(ctx, _c, _b, sc, w, al);
  if (ctx.state.mode && d > 0.05) {
    // nocked arrow: shaft from the nock toward the bow, glowing head
    gripPoint(ctx, 0, 0, 0, _p);
    _d.subVectors(_p, _c); const L = _d.length(); if (L < 1e-3) return;
    _d.divideScalar(L);
    _p2.copy(_c).addScaledVector(_d, Math.max(L + 0.12, 0.75));
    line(ctx, _c, _p2, _SHAFT, 0.006, 0.9);
    colorOf(ctx.def);
    const c = ctx.def._col;
    fx.glows.add(_p2.x, _p2.y, _p2.z, 0.02 + 0.03 * d, c.r, c.g, c.b, 0.5 + 0.5 * d, 0.6 * d);
  }
}

function bowLoose(ctx, cfg) {
  const st = ctx.state, d = st.draw || 0, mode = st.mode, g = ctx.game;
  const pos = bowNock(ctx, cfg, d, _c);
  st.mode = null; st.draw = 0; st.charge = 0; st.fullT = 0;
  if (d < cfg.minLoose) { ctx.sound('bow_draw', null, { volume: 0.25, pitch: 1.5 }); return; }
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  gripPoint(ctx, 0, 0, 0, _p);
  if (mode === 'string') _d.subVectors(_p, pos).normalize();
  else _d.copy(ctx.hand.aimDir);
  kit.assistDir(g, ctx.owner, _p, _d, cfg.assist, 90, _d);
  const opts = cfg.arrow ? cfg.arrow(ctx, d) : { style: 'arrow', size: 0.75, radius: 0.05, gravity: 0.6, damage: 10 + 20 * d, dmgType: 'impact', stick: true, hitSound: 'arrow_hit', color: '#b08a5a', emissive: 0 };
  opts.origin = _p2.copy(_p).addScaledVector(_d, 0.15); opts.dir = _d; opts.speed = cfg.speed(d); opts.assist = 0;
  const p = kit.shootProjectile(ctx, opts);
  opts.origin = null; opts.dir = null;
  ctx.sound('bow_release', _p, { volume: 0.6 + 0.4 * d, pitch: 1.1 - 0.2 * d });
  ctx.haptic(0.4 + 0.5 * d, 50);
  ctx.otherHand?.haptic?.(0.5 + 0.4 * d, 40);
  cfg.onLoose?.(ctx, p, d);
}

// =====================================================================================================
// GUN / WAND
// =====================================================================================================
/**
 * Projectile gun / wand. Fires on press (def costMode 'press': def.cooldown = time between shots);
 * auto (shots/s) keeps firing while held. Options: muzzle [0,0.03,-0.2] (grip space), speed 90,
 * projectile (ctx) -> 'custom' projectile options (or a plain object), spread 0 (deg), assist 4 (deg),
 * ammo 0 (0 = no magazine), reload 1.2 (s after empty, automatic), flick 2.5 (m/s upward muzzle flick reloads;
 * VR only), auto 0, recoil [back 0.03, pitch 0.3, haptic 0.5, ms 40], sound 'gun_shot', pitch 1, volume 0.8,
 * flash color (muzzle flash), cell {from:[x,y,z], to:[x,y,z]} ammo glow bar in grip space.
 * Callbacks: onShot(ctx, projectile) onEmpty(ctx) onReload(ctx).
 */
export function gun(o = {}) {
  const cfg = { muzzle: [0, 0.03, -0.2], speed: 90, spread: 0, assist: 4, ammo: 0, reload: 1.2, flick: 2.5, auto: 0, recoil: [0.03, 0.3, 0.5, 40], sound: 'gun_shot', pitch: 1, volume: 0.8, ...o };
  const reload = (ctx) => {
    const st = ctx.state; st.ammo = cfg.ammo; st.emptyAt = null;
    ctx.sound('equip', null, { volume: 0.5, pitch: 1.4 }); ctx.haptic(0.35, 30);
    cfg.onReload?.(ctx);
  };
  return {
    arch: 'gun',                 // wands built on gun() keep 'gun' (consumers map category 'wand')
    equip(ctx) { ctx.state.ammo = cfg.ammo; ctx.state.emptyAt = null; },
    unequip(ctx) { heldPose(ctx, 0); },
    press(ctx) { gunFire(ctx, cfg, reload); },
    hold(ctx, dt) { if (cfg.auto > 0) { const n = ticksAuto(ctx, cfg.auto, dt); for (let i = 0; i < n; i++) gunFire(ctx, cfg, reload); } },
    update(ctx, dt) {
      const st = ctx.state;
      if (cfg.ammo > 0) {
        if (st.ammo === undefined) st.ammo = cfg.ammo;
        if (st.ammo < cfg.ammo) {
          if (st.ammo <= 0 && st.emptyAt == null) st.emptyAt = ctx.game.time.now;
          const auto = st.emptyAt != null && ctx.game.time.now - st.emptyAt >= cfg.reload;
          const flick = tracked(ctx) && ctx.hand.vel.y > cfg.flick && ctx.hand.aimDir.y > 0.1 && ready(ctx, 'flick', 0.4);
          if (auto || flick) reload(ctx);
        }
        if (cfg.cell && ctx.spells?.fx) {
          colorOf(ctx.def); const c = ctx.def._col, n = cfg.ammo;
          for (let i = 0; i < n; i++) {
            const t = n > 1 ? i / (n - 1) : 0.5;
            gripPoint(ctx, cfg.cell.from[0] + (cfg.cell.to[0] - cfg.cell.from[0]) * t, cfg.cell.from[1] + (cfg.cell.to[1] - cfg.cell.from[1]) * t, cfg.cell.from[2] + (cfg.cell.to[2] - cfg.cell.from[2]) * t, _p);
            const on = i < st.ammo;
            ctx.spells.fx.glows.add(_p.x, _p.y, _p.z, on ? 0.012 : 0.007, c.r, c.g, c.b, on ? 0.95 : 0.2, on ? 0.5 : 0);
          }
        }
      }
      heldPose(ctx, dt);
    },
  };
}
function ticksAuto(ctx, rate, dt) {
  const st = ctx.state; st._auto = (st._auto ?? 0) + dt;
  let n = 0; const iv = 1 / rate;
  while (st._auto >= iv && n < 3) { st._auto -= iv; n++; }
  return n;
}
function gunFire(ctx, cfg, reload) {
  const st = ctx.state, g = ctx.game;
  if (cfg.ammo > 0 && (st.ammo ?? cfg.ammo) <= 0) {
    ctx.sound('ui_click', null, { volume: 0.6, pitch: 0.6 }); ctx.haptic(0.2, 15);
    cfg.onEmpty?.(ctx);
    return null;
  }
  gripPoint(ctx, cfg.muzzle[0], cfg.muzzle[1], cfg.muzzle[2], _p);
  kit.assistDir(g, ctx.owner, ctx.hand.aimPos, ctx.hand.aimDir, cfg.assist, 80, _d);
  const opts = typeof cfg.projectile === 'function' ? cfg.projectile(ctx) : { ...(cfg.projectile || { style: 'bolt', radius: 0.05, size: 0.3, damage: 8, color: ctx.def.color }) };
  opts.origin = _p; opts.dir = _d; opts.speed = opts.speed ?? cfg.speed; opts.spread = opts.spread ?? cfg.spread; opts.assist = 0;
  const p = kit.shootProjectile(ctx, opts);
  if (cfg.ammo > 0) st.ammo = (st.ammo ?? cfg.ammo) - 1;
  const r = cfg.recoil;
  kick(ctx, r[0], r[1], r[2], r[3]);
  g.audio?.play?.(cfg.sound, _p, { volume: cfg.volume, pitch: cfg.pitch * (0.95 + Math.random() * 0.1) });
  colorOf(ctx.def);
  const c = cfg.flash ? _col.set(cfg.flash) : ctx.def._col;
  ctx.spells?.fx?.glows?.add(_p.x, _p.y, _p.z, 0.09, c.r, c.g, c.b, 1, 1);
  g.particles?.burst?.('muzzle', _p, 0.4, _d, { color: c });
  cfg.onShot?.(ctx, p);
  return p;
}

// =====================================================================================================
// THROWN
// =====================================================================================================
/**
 * Thrown weapon (def costMode 'cast'). Press conjures it in the hand (model grows), release throws it with the
 * hand velocity (desktop: along the crosshair, mouse flick adds speed). The throw is replicated: ctx.cast ->
 * execute spawns the projectile on every peer. Options: base 10, gain 1.6, maxSpeed 40, conjure 0.15 (s),
 * spawn [0,0,-0.1] (grip space), projectile(ctx, pl) -> 'custom' projectile options (execute side!),
 * returning {after 0.9 (s outbound), catchRadius 0.45, desktopCatch 1.2, curve 18 (m/s² per rad of wrist roll),
 *   life 6} — comes back to the hand; trigger while it is near = catch (no cooldown, combo++ up to 3);
 *   a miss starts def.cooldown. Callbacks: onThrow(ctx, pl) onCatch(ctx, combo) onHit(ctx, p, hit) (execute side,
 *   return 'continue' to keep flying) onMiss(ctx).
 */
export function thrown(o = {}) {
  const cfg = { base: 10, gain: 1.6, maxSpeed: 40, conjure: 0.15, spawn: [0, 0, -0.1], ...o };
  const R = cfg.returning ? { after: 0.9, catchRadius: 0.45, desktopCatch: 1.2, curve: 18, life: 6, ...cfg.returning } : null;
  const key = (ctx) => ctx.state._tk || (ctx.state._tk = `${ctx.def.id}:${ctx.side}`);
  return {
    arch: 'throw',
    equip(ctx) { ctx.state.combo = 0; show(ctx, 0.8); },
    unequip(ctx) {
      const ars = arsenalOf(ctx.game); ars?.entities?.clear(key(ctx), ctx.owner);
      ctx.state.holding = false; show(ctx, 1); heldPose(ctx, 0);
    },
    cancel(ctx) { ctx.state.holding = false; },
    press(ctx) {
      const st = ctx.state;
      const ars = arsenalOf(ctx.game);
      const flying = R && ars?.entities?.find(key(ctx), ctx.owner);
      if (flying) { thrownTryCatch(ctx, flying, R, cfg, true); return; }
      st.holding = true; st.conj = 0;
    },
    hold(ctx, dt) { const st = ctx.state; if (st.holding) st.conj = Math.min(1, (st.conj || 0) + dt / cfg.conjure); },
    release(ctx) {
      const st = ctx.state;
      if (!st.holding) return;
      st.holding = false;
      if (ctx.cancelled) return;
      const speed = throwVelocity(ctx, _d, cfg.base, cfg.gain, cfg.maxSpeed);
      // returning weapons pay mana now but only start the cooldown on a missed catch
      if (R) { if (!ctx.drain(ctx.def.cost || 0)) { ctx.fizzle('mana'); return; } }
      else if (!ctx.commit()) { ctx.fizzle('mana'); return; }
      gripPoint(ctx, cfg.spawn[0], cfg.spawn[1], cfg.spawn[2], _p);
      let roll = 0;
      if (R) {
        if (tracked(ctx)) roll = rollOf(ctx.hand.quat);
        else { _a.crossVectors(_d, _up).normalize(); roll = clamp(-ctx.hand.vel.dot(_a) * 0.6, -1, 1) || 0.35 * (ctx.side === 'left' ? -1 : 1); }
      }
      ctx.haptic(0.6, 40);
      ctx.sound(cfg.sound || 'tk_throw', _p, { volume: 0.7 });
      const pl = ctx.cast(_p, _d, speed, { roll, combo: st.combo || 0 });
      cfg.onThrow?.(ctx, pl);
      st.combo = 0;
    },
    update(ctx, dt) {
      const st = ctx.state, ars = arsenalOf(ctx.game);
      const flying = R && ars?.entities?.find(key(ctx), ctx.owner);
      const cd = (ctx.caster?.cooldowns?.[ctx.side] ?? 0) > 0;
      show(ctx, flying ? 0 : st.holding ? 0.4 + 0.6 * (st.conj || 0) : cd ? 0.3 : 0.8);
      if (flying) thrownTryCatch(ctx, flying, R, cfg, false);
      heldPose(ctx, dt);
    },
    execute(ctx, pl) {
      const g = ctx.game, P = g.projectiles;
      if (!P?.spawn) return;
      const fctx = fxCtx(ctx);
      const opts = cfg.projectile ? cfg.projectile(fctx, pl) : { style: 'disc', radius: 0.1, damage: 12 };
      const userHit = opts.onHit || cfg.onHit;
      let ent = null;
      if (R) opts.life = R.life;
      opts.onHit = (p, hit) => {
        if (R && ent && ent.alive) {
          if (hit.kind === 'combatant' && hit.target && p.hits.indexOf(hit.target) < 0) p.hits.push(hit.target);
          if (hit.kind === 'world' || hit.kind === 'water') {
            ent.data.back = true;
            const vn = p.vel.dot(hit.normal); p.vel.addScaledVector(hit.normal, -2 * vn).multiplyScalar(0.8);
            p.pos.addScaledVector(hit.normal, 0.08);
          }
          userHit?.(fctx, p, hit);
          return 'continue';
        }
        return userHit ? userHit(fctx, p, hit) : undefined;
      };
      _v.copy(pl.dir).multiplyScalar(pl.power);
      const p = P.spawn('custom', pl.origin, _v, ctx.owner, opts);
      if (!p) return;
      p.authority = ctx.authority !== false;
      if (R) {
        const ars = arsenalOf(g);
        ent = ars?.entities?.spawn(ctx, {
          key: key(ctx), cap: 1, life: R.life + 0.5,
          data: { p, hit: opts.onHit, roll: pl.extra?.roll || 0, speed: pl.power, back: false, near: 99, caught: false, combo: pl.extra?.combo || 0 },
          update: (e, dt) => thrownReturnStep(e, dt, R),
          end: (e) => {
            const pp = thrownLive(e.data);              // null once the pool reused the projectile object
            if (pp && !e.data.caught) pp.life = Math.min(pp.life, pp.age + 0.6);
            if (pp && e.data.caught) { pp.alive = false; }
            if (!e.data.caught && e.ctx.local) { startCooldown(e.ctx, ctx.def.cooldown ?? 1); cfg.onMiss?.(e.ctx); }
          },
        }) || null;
      }
    },
  };
}

/** The entity's projectile if it is still the one it spawned (pooled objects get reused: onHit identity check). */
function thrownLive(d) { const p = d.p; return p && p.alive && p.onHit === d.hit ? p : null; }

function thrownReturnStep(e, dt, R) {
  const d = e.data, p = thrownLive(d);
  if (!p) return false;
  const sp = Math.max(8, d.speed);
  if (!d.back && e.age < R.after) {
    // curve sideways from the wrist roll at release
    _a.crossVectors(p.vel, _up); if (_a.lengthSq() > 1e-6) { _a.normalize(); p.vel.addScaledVector(_a, -Math.sin(d.roll) * R.curve * dt); p.vel.setLength(sp); }
    return true;
  }
  d.back = true;
  // home in on the thrower's hand
  const hand = e.ctx.hand;
  if (hand && hand.pos) _b.copy(hand.pos); else kit.aimPointOf(e.owner, _b);
  _v.subVectors(_b, p.pos);
  const dist = _v.length();
  if (dist > 1e-3) { _v.multiplyScalar(sp / dist); p.vel.lerp(_v, Math.min(1, 5 * dt)).setLength(sp); }
  if (dist < d.near) d.near = dist;
  else if (d.near < 1.0 && dist > d.near + 0.6) { p.gravity = 1; p.life = Math.min(p.life, p.age + 1); return false; }   // flew past: missed
  return true;
}

function thrownTryCatch(ctx, ent, R, cfg, pressed) {
  const d = ent.data, p = thrownLive(d);
  if (!p || !d.back || !ctx.local && ctx.authority === false) return false;
  const dist = p.pos.distanceTo(ctx.hand.pos);
  const r = desktop(ctx) ? R.desktopCatch : R.catchRadius;
  const trig = ctx.hand.buttons?.trigger;
  if (dist > r || !(pressed || (trig && trig.pressed && tracked(ctx)))) return false;
  d.caught = true;
  ctx.state.combo = Math.min(3, (d.combo || 0) + 1);
  ent.kill('caught');
  startCooldown(ctx, 0);
  ctx.haptic(0.8, 60);
  ctx.sound('pickup', ctx.hand.pos, { volume: 0.8, pitch: 1.2 });
  burst(ctx.game, 'magicSparkle', ctx.hand.pos, 0.3, null, colorOf(ctx.def));
  cfg.onCatch?.(ctx, ctx.state.combo);
  return true;
}

// =====================================================================================================
// SHIELD
// =====================================================================================================
/** Ward that follows a held shield: invisible disc (the model is the shield), flashes on blocks. */
class HeldWard extends Ward {
  update(dt) {
    if (this.owner && this.owner.alive === false) this.lower();
    this.age += dt;
    if (this.lowered) { this.lowerT += dt; return this.lowerT <= 0.12; }
    this._place(dt);
    this._syncBody(false);
    this.flash = Math.max(0, this.flash - dt * 4);
    if (this.flash > 0.02) {
      const c = this.color;
      this.spells.fx.glows.add(this.center.x, this.center.y, this.center.z, this.radius * (1 + 0.6 * this.flash), c.r, c.g, c.b, 0.5 * this.flash, 0.3);
    }
    return true;
  }
  _place(dt) {
    const h = this.hand, g = this.game;
    if (this.local && !g.rig?.isXR) { super._place(dt); return; }
    if (!h) return;
    this.center.copy(h.pos).addScaledVector(h.aimDir, this._off ?? 0.12);
    this.normal.copy(h.aimDir);
  }
  onBlock(p, point) { super.onBlock(p, point); try { this._cb?.onBlock?.(this, p, point); } catch (e) { this.game.reportError('shield.onBlock', e); } }
  onParry(p, point) {
    super.onParry(p, point);
    if (p && this._reflect) { p.vel.multiplyScalar(this._reflect.speed / 1.15); p.power = (p.power || 1) * this._reflect.power; }
    try { this._cb?.onParry?.(this, p, point); } catch (e) { this.game.reportError('shield.onParry', e); }
  }
}
const SHIELD_ON = { shield: 1 }, SHIELD_OFF = { shield: 0 };

/**
 * Held shield: a ward disc in front of the hand while equipped (blocks projectiles / beams / blades / debris).
 * Parry = the hand moving faster than parrySpeed, or within parryWindow after a trigger press: projectiles are
 * reflected at reflectSpeed × and reflectPower × damage. Blocks and parries add charges (max charges).
 * Options: radius 0.32, offset 0.12, parrySpeed 1.5, parryWindow 0.25, reflectSpeed 1.5, reflectPower 1.5,
 *   charges 3, chargeOnParry 1, bash {speed 2.2, lockout 0.8} (forward punch while the trigger is up),
 *   thrustSpeed 2 (forward punch while the trigger is held -> onThrust).
 * Callbacks: onBlock(ctx, projectile, point) onParry(ctx, projectile, point) onBash(ctx, k) (local; replicate
 *   with your own ctx.cast) onThrust(ctx, charges) onPress(ctx) onRelease(ctx, heldSeconds) onExecute(ctx, pl).
 * Read ctx.state.charges; spend with shieldSpend(ctx).
 */
export function shield(o = {}) {
  const cfg = { radius: 0.32, offset: 0.12, parrySpeed: 1.5, parryWindow: 0.25, reflectSpeed: 1.5, reflectPower: 1.5, charges: 3, chargeOnParry: 1, thrustSpeed: 2, ...o };
  const raise = (ctx) => { if (!ctx.hand) return; ctx.cast(ctx.hand.pos, ctx.hand.aimDir, 1, SHIELD_ON); };
  return {
    arch: 'shield',
    equip(ctx) { ctx.state.charges = 0; raise(ctx); },
    unequip(ctx) { const w = ctx.state.ward; if (w) { ctx.cast(ctx.hand ? ctx.hand.pos : w.center, w.normal, 1, SHIELD_OFF); } heldPose(ctx, 0); },
    press(ctx) {
      const w = ctx.state.ward; if (w) w.raisedAt = ctx.game.time.now;
      cfg.onPress?.(ctx);
    },
    release(ctx) { if (!ctx.cancelled) cfg.onRelease?.(ctx, ctx.t); },
    update(ctx, dt) {
      const st = ctx.state;
      let w = st.ward;
      // re-announce the ward when the net session / peer set or the mode changes: casts are not resent to
      // late joiners, so a ward raised before hosting / joining would exist only on this machine
      // (execute lowers the old ward before raising the new one).
      if (ctx.local) {
        const net = ctx.game.net, ars = arsenalOf(ctx.game);
        const sid = (net?.inSession ? 1 : 0) + (net?.remotes?.length || 0) * 2 + (ars?.epoch || 0) * 1024;
        if (st.sid === undefined) st.sid = sid;
        else if (sid !== st.sid) { st.sid = sid; if (w && !w.lowered) { raise(ctx); w = st.ward; } }
      }
      if (!w || w.lowered) { if (ready(ctx, 'raise', 0.5)) raise(ctx); }
      else {
        w.hand = ctx.hand;
        if (tracked(ctx) && ctx.hand.speed > cfg.parrySpeed) w.raisedAt = ctx.game.time.now;
        if (thrusting(ctx, cfg.thrustSpeed)) {
          const trig = ctx.hand.buttons?.trigger?.pressed;
          if (trig && cfg.onThrust && ready(ctx, 'thrust', 0.4)) cfg.onThrust(ctx, st.charges || 0);
          else if (!trig && cfg.bash && !locked(ctx, 'bash')) { lock(ctx, 'bash', cfg.bash.lockout ?? 0.8); cfg.onBash?.(ctx, kFactor(ctx.hand.vel.dot(ctx.hand.aimDir), 3, 0.3, 2)); }
        }
      }
      st.charge = cfg.charges ? (st.charges || 0) / cfg.charges : 0;
      cfg.onUpdate?.(ctx, dt);
      heldPose(ctx, dt);
    },
    execute(ctx, pl) {
      const ex = pl.extra, st = ctx.state;
      if (ex && ex.shield !== undefined) {
        if (st.ward) { st.ward.lower(); st.ward = null; }
        if (!ex.shield) return;
        colorOf(ctx.def);
        const w = new HeldWard(ctx.spells, ctx.owner, ctx.authority !== false, {
          hand: ctx.hand, side: ctx.side, local: ctx.local, color: ctx.def.color, radius: cfg.radius,
          center: pl.origin, normal: pl.dir, parryWindow: cfg.parryWindow,
        });
        w._off = cfg.offset; w._reflect = { speed: cfg.reflectSpeed, power: cfg.reflectPower };
        const lctx = ctx;
        w._cb = {
          onBlock: (ward, p, point) => { if (!lctx.local) return; lctx.state.charges = Math.min(cfg.charges, (lctx.state.charges || 0) + 1); cfg.onBlock?.(lctx, p, point); },
          onParry: (ward, p, point) => { if (!lctx.local) return; lctx.state.charges = Math.min(cfg.charges, (lctx.state.charges || 0) + cfg.chargeOnParry); cfg.onParry?.(lctx, p, point); },
        };
        st.ward = w;
        return;
      }
      cfg.onExecute?.(ctx, pl);
    },
  };
}
/** Spend all shield charges; returns how many there were. */
export function shieldSpend(ctx) { const n = ctx.state.charges || 0; ctx.state.charges = 0; return n; }

export { animating };
