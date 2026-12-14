// Flexible weapons (design weapons.md W5 / W6 / 2.2): chain(o) archetype (whips, chain sickles, rope darts, flails,
// three-section staves, anchors) and ropeTether(o) ropes (harpoons, rope bows, rope darts, anchors), on the pure node
// solver in flexcore.js, drawn with ropeMesh.js (1 draw call per chain; all tethers share 1 draw call).
//
// NETWORK (W5): the chain shape is simulated on every peer from the replicated hand pose -- the owner's archetype
// drives the sim locally (and for AI casters); remote peers get a FlexView inside the def's held model (flexModel())
// that simulates itself from where the remote hand holds the model. Hits are computed only by the owner
// (ctx.authority), never from a remote shape. Cracks are replicated as a tiny cast ({crk: 1}). Tethers are arsenal
// entities spawned inside execute (every peer has them; yanks / zips act only on the owner's machine).
//
// ---------------------------------------------------------------------------------------------- chain(o)
//   ...chain({
//     nodes 16, length 3, mass {root, tip, last, end} | number | [], stiffness 0.9, damping 0.3 (1/s), iters 6,
//     sub 1/144, elastic 0 (whips 1), bend 0, rigid [[i, j, len]], radius 0.02 (collision), vmax 60,
//     anchor [0, 0, -0.3]   grip-space point node 0 hangs from (the handle tip; model frame with modelOffset),
//     tube { r0, r1, style 'braid'|'links'|'twist'|'plain', colorA, colorB, period, sides 6, sub 3 },
//     tipRadius 0.06, hitSpeed 6 (m/s at the tip), damage(vt, ctx) -> number (default 0.6 vt, cap 30),
//     dmgType 'impact', perTarget 0.35 (s), shove(vt) -> m/s (default min(6, 0.2 vt)),
//     pieces { speed 6, dv(vt) -> m/s (default min(14, 0.5 vt)), damage(vt) } | false,
//     crack { speed 28, onCrack(ctx, point, vt, dir) } | null     (sound + white ring are replicated by the archetype)
//     wrap { hold 2, pull 2.5, when(ctx) -> bool (default: trigger held), onWrap(ctx, target, limb, point),
//            onPull(ctx, target, limb, speed, dir) (default: shove the target toward the hand 5 m/s), onEnd(ctx) } | null
//     reel { min, max, rate 3 } (length eases to max while the trigger is held, else min) | length(ctx) -> metres
//     desktop 'crack' (press = lash toward the crosshair) | 'spin' (hold = whirl, release = lash) | 'none'
//     env { actors true, pieces true, ground true }
//   callbacks: onTipHit(ctx, c, point, vt, dir) -> false skips the default damage; onTipPiece(ctx, piece, point, vt, dir);
//     onTouch(ctx, c, limb, node, speed) (slow body contact, every 0.3 s per target); onPress onHold onRelease
//     onUpdate(ctx, dt, f) onExecute(ctx, pl).
//   State: ctx.state.flex = { st (flexcore state), tip Vector3, tipSpeed, wrap {target, limb, t} | null, tension 0..1 }.
//   Helpers: flexTip(ctx, out), flexNode(ctx, i, out), flexState(ctx), flexUnwrap(ctx).
//   Model: model: flexModel(makeModel((b) => { handle }), { anchor, ...same chain/tube options }) -- the handle mesh plus
//   a FlexView (the remote peers' self-simulating rope). Without flexModel the archetype draws its own rope (local / AI).
//
// ---------------------------------------------------------------------------------------------- ropeTether(o)  (design name "tether"; renamed: lib/tether.js already exports the spell tether)
//   const T = ropeTether({ max 18, nodes 12, yank 2, pullLight 10, zip 12, zipAccel 30, light 150 (kg), life 8, cap 4,
//                      radius 0.007, colorA, colorB, style 'twist', onYank(ctx, end, kind), onZip(ctx, end), onEnd(e) });
//   In execute (every peer):   const p = kit.shootProjectile(...) / projectiles.spawn(...);  T.spawn(ctx, { proj: p })
//                              or T.spawn(ctx, { point: Vector3, piece?, target? })   -> entity
//   Projectile options: T.hook(opts) wraps opts.onHit so the tether learns what the projectile stuck in.
//   In update (owner):         T.update(ctx, dt)    yank (hand pulled away from the end > yank m/s): a light target /
//                              piece is pulled toward the hand at pullLight m/s, a heavy / static end zips the player
//                              (player.pullToward(end, zip, zipAccel)) while T.zipping(ctx); T.zip(ctx, true) starts a zip.
//   T.cut(ctx) (newest) / T.cutAll(ctx) / T.count(ctx) / T.list(ctx) -> entities. Rope ends: { point, piece, target, proj }.
import * as THREE from 'three';
import { kit, tracked, desktop, ready, gripPoint, gripPose, heldModel, heldPose, hurt, shove, burst, arsenalOf, lookDir } from './core.js';
import {
  createFlex, createFlexEnv, flexReset, flexStep, flexPin, flexUnpin, flexKick, flexSetLength,
} from './flexcore.js';
import { RopeTube, RopeBatch } from './ropeMesh.js';

export * from './flexcore.js';
export { ropeTube, ropeBatch, ropeMaterial, RopeTube, RopeBatch } from './ropeMesh.js';

const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3(), _d = new THREE.Vector3(), _e = new THREE.Vector3();
const _p = new THREE.Vector3(), _q = new THREE.Quaternion(), _m = new THREE.Matrix4(), _s = new THREE.Vector3();
const _combat = [];
const _v3 = new Float64Array(3);
const CRACK_EXTRA = { crk: 1 };

let _game = null;
/** Remember the game for remote FlexViews (terrain collision). Called by every flex / imbue entry point. */
export function flexBindGame(g) { if (g && !_game) _game = g; }
const _groundFns = new WeakMap();
function groundFn(g) {
  const t = g?.terrain;
  if (!t || typeof t.heightAt !== 'function') return null;
  let f = _groundFns.get(t);
  if (!f) { f = (x, z) => (t.inside && !t.inside(x, z) ? -1e4 : t.heightAt(x, z)); _groundFns.set(t, f); }
  return f;
}

// ---------------------------------------------------------------------------------------------- environment
/**
 * Fill a flexcore env around (cx, cy, cz) within `reach`: terrain, nearby combatants as capsules (limb capsules for
 * rigged actors, body capsules otherwise; meta.c[k] / meta.limb[k] name the owner of capsule k) and nearby pieces as
 * boxes. opts { actors, pieces, ground, exclude (combatant) }.
 */
export function flexGather(g, cx, cy, cz, reach, env, meta, opts = {}) {
  env.ground = opts.ground === false ? null : groundFn(g);
  env.nCaps = 0; env.nBoxes = 0;
  if (meta) { meta.c.length = 0; meta.limb.length = 0; }
  if (opts.actors !== false) {
    const list = kit.combatantsCopy(g, _combat);
    for (let i = 0; i < list.length && env.nCaps < env.maxCaps; i++) {
      const c = list[i];
      if (!c.alive || c === opts.exclude || !c.position) continue;
      const h = c.height || 1.7;
      const dx = c.position.x - cx, dz = c.position.z - cz, dy = c.position.y + h * 0.5 - cy;
      if (dx * dx + dz * dz + dy * dy > (reach + h) * (reach + h)) continue;
      let limbs = null;
      try { limbs = c.rig && typeof c.limbs === 'function' ? c.limbs() : null; } catch (e) { limbs = null; }
      const lr = Math.min(0.45, Math.max(0.06, (c.radius || 0.4) * 0.38));
      let added = 0;
      if (limbs && limbs.length) {
        for (const l of limbs) {
          const ch = l.chain;
          for (let j = 0; j + 1 < ch.length && env.nCaps < env.maxCaps; j++) {
            const A = ch[j].wp, B = ch[j + 1].wp;
            if (!A || !B || A.distanceToSquared(B) < 1e-4) continue;
            pushCap(env, A.x, A.y, A.z, B.x, B.y, B.z, lr);
            if (meta) { meta.c.push(c); meta.limb.push(l.name); }
            added++;
          }
        }
      }
      // the trunk (always): a capsule a bit thinner than the body
      if (env.nCaps < env.maxCaps) {
        const r = (c.radius || 0.4) * (added ? 0.75 : 0.9);
        pushCap(env, c.position.x, c.position.y + Math.min(r, h * 0.5), c.position.z, c.position.x, c.position.y + Math.max(h - r, h * 0.5), c.position.z, r);
        if (meta) { meta.c.push(c); meta.limb.push(''); }
      }
    }
  }
  if (opts.pieces !== false && g.physics?.overlapSphere) {
    let cols = null;
    try { _p.set(cx, cy, cz); cols = g.physics.overlapSphere(_p, reach, kit.Q.pieces); } catch (e) { cols = null; }
    if (cols) {
      for (let i = 0; i < cols.length && env.nBoxes < env.maxBoxes; i++) {
        const o = g.physics.owners.get(cols[i].handle);
        if (!o || o.kind !== 'piece' || !o.alive) continue;
        let dup = false;
        for (let k = 0; k < (meta ? meta.pieces.length : 0); k++) if (meta.pieces[k] === o) { dup = true; break; }
        if (dup) continue;
        const b = env.boxes, k = env.nBoxes * 10;
        if (o.size && o.shapeKind !== 'hull') {
          b[k] = o.position.x; b[k + 1] = o.position.y; b[k + 2] = o.position.z;
          b[k + 3] = o.size.x * 0.5; b[k + 4] = o.size.y * 0.5; b[k + 5] = o.size.z * 0.5;
          b[k + 6] = o.quaternion.x; b[k + 7] = o.quaternion.y; b[k + 8] = o.quaternion.z; b[k + 9] = o.quaternion.w;
        } else if (o.aabb && o.aabb[3] > o.aabb[0]) {
          const A = o.aabb;
          b[k] = (A[0] + A[3]) * 0.5; b[k + 1] = (A[1] + A[4]) * 0.5; b[k + 2] = (A[2] + A[5]) * 0.5;
          b[k + 3] = (A[3] - A[0]) * 0.5; b[k + 4] = (A[4] - A[1]) * 0.5; b[k + 5] = (A[5] - A[2]) * 0.5;
          b[k + 6] = 0; b[k + 7] = 0; b[k + 8] = 0; b[k + 9] = 1;
        } else continue;
        env.nBoxes++;
        if (meta) meta.pieces.push(o);
      }
    }
    if (meta) meta.pieces.length = env.nBoxes;
  }
  return env;
}
function pushCap(env, ax, ay, az, bx, by, bz, r) {
  const k = env.nCaps * 7, C = env.caps;
  C[k] = ax; C[k + 1] = ay; C[k + 2] = az; C[k + 3] = bx; C[k + 4] = by; C[k + 5] = bz; C[k + 6] = r;
  env.nCaps++;
}
export function flexMeta() { return { c: [], limb: [], pieces: [] }; }

// ---------------------------------------------------------------------------------------------- chain options
const CHAIN_DEFAULTS = {
  nodes: 16, length: 3, mass: { root: 0.1, tip: 0.05 }, stiffness: 0.9, damping: 0.3, iters: 6, sub: 1 / 144, elastic: 0,
  bend: 0, rigid: null, radius: 0.02, vmax: 60, anchor: [0, 0, -0.3],
  tube: null, tipRadius: 0.06, hitSpeed: 6, damage: null, dmgType: 'impact', perTarget: 0.35, shove: null,
  pieces: {}, crack: null, wrap: null, reel: null, desktop: 'crack', env: null,
};
function solverOpts(c) {
  return { nodes: c.nodes, length: typeof c.length === 'number' ? c.length : (c.reel ? c.reel.max : 3), mass: c.mass, stiffness: c.stiffness, damping: c.damping, iters: c.iters, sub: c.sub, elastic: c.elastic, bend: c.bend, rigid: c.rigid, radius: c.radius, vmax: c.vmax };
}
function tubeOpts(c) {
  const t = c.tube || {};
  return { nodes: c.nodes, sides: t.sides ?? 6, sub: t.sub ?? 3, r0: t.r0 ?? 0.012, r1: t.r1 ?? t.r0 ?? 0.012, style: t.style ?? 'braid', colorA: t.colorA ?? '#7a5636', colorB: t.colorB ?? '#2e1d10', period: t.period, glow: t.glow ?? 0 };
}

// tubes for local / AI casters, cached per HandCtx and def (built on first equip, reused)
const _tubes = new WeakMap();
function tubeFor(ctx, cfg) {
  let m = _tubes.get(ctx);
  if (!m) { m = new Map(); _tubes.set(ctx, m); }
  let t = m.get(ctx.def.id);
  if (!t) { t = new RopeTube(tubeOpts(cfg)); t.mesh.matrixWorldAutoUpdate = false; m.set(ctx.def.id, t); }
  return t;
}
function findView(obj) {
  if (!obj) return null;
  let v = null;
  obj.traverse((o) => { if (!v && o.isFlexView) v = o; });
  return v;
}

/** Chain / rope / whip archetype. See the file header. */
export function chain(o = {}) {
  const cfg = { ...CHAIN_DEFAULTS, ...o, mass: o.mass ?? CHAIN_DEFAULTS.mass };
  const anchorOf = (ctx, out) => gripPoint(ctx, cfg.anchor[0], cfg.anchor[1], cfg.anchor[2], out);
  const flick = (ctx) => {
    const f = ctx.state.flex; if (!f) return;
    lookDir(ctx, _d); _d.y += 0.12; _d.normalize();
    const n = f.st.n;
    for (let i = 1; i < n; i++) { const u = i / (n - 1); const v = 5 + 32 * u * u * u; flexKick(f.st, i, _d.x * v, _d.y * v + 2 * (1 - u), _d.z * v); }
    ctx.sound('whoosh', f.tip, { volume: 0.7, pitch: 1.3 });
  };
  return {
    arch: 'chain',
    equip(ctx) {
      flexBindGame(ctx.game);
      const f = ctx.state.flex = {
        st: createFlex(solverOpts(cfg)), env: createFlexEnv(8, 8), meta: flexMeta(), tube: null, view: null, ownTube: false,
        tip: new THREE.Vector3(), tipPrev: new THREE.Vector3(), tipSpeed: 0, hits: new Map(), touches: new Map(),
        wrap: null, tension: 0, init: false, spin: 0, len: typeof cfg.length === 'number' ? cfg.length : (cfg.reel ? cfg.reel.max : 3),
      };
      if (cfg.reel) flexSetLength(f.st, f.len = cfg.reel.min);
      // the local held model's FlexView (flexModel) is driven by this sim; otherwise draw our own rope
      const view = findView(heldModel(ctx));
      if (view) { f.view = view; view.driver = f; f.tube = view.tube; }
      else { f.tube = tubeFor(ctx, cfg); f.ownTube = true; ctx.game.scene?.add(f.tube.mesh); }
    },
    unequip(ctx) {
      const f = ctx.state.flex;
      if (f) {
        if (f.view) { f.view.driver = null; f.view.reset = true; }
        if (f.ownTube) f.tube.mesh.removeFromParent();
        if (f.wrap) unwrap(ctx, cfg);
      }
      ctx.state.flex = null;
      heldPose(ctx, 0);
    },
    cancel(ctx) { if (ctx.state.flex?.wrap) unwrap(ctx, cfg); cfg.onRelease?.(ctx); },
    press(ctx) {
      if (cfg.onPress && cfg.onPress(ctx) === false) return;
      if (desktop(ctx) && cfg.desktop === 'crack') flick(ctx);
    },
    hold(ctx, dt) { cfg.onHold?.(ctx, dt); },
    release(ctx) {
      if (!ctx.cancelled && desktop(ctx) && cfg.desktop === 'spin') flick(ctx);
      if (ctx.state.flex?.wrap) unwrap(ctx, cfg);
      cfg.onRelease?.(ctx);
    },
    update(ctx, dt) {
      heldPose(ctx, dt);
      const f = ctx.state.flex;
      if (!f || dt <= 0) return;
      const g = ctx.game, st = f.st;
      // view re-acquired (HandView swaps its model after equip on the first frames)
      if (f.ownTube && ctx.local) {
        const view = findView(heldModel(ctx));
        if (view) { f.tube.mesh.removeFromParent(); f.ownTube = false; f.view = view; view.driver = f; f.tube = view.tube; }
      }
      anchorOf(ctx, _a);
      // desktop whirl: the anchor circles in the plane facing the aim
      if (desktop(ctx) && cfg.desktop === 'spin' && ctx.active) {
        f.spin += dt * 2.6 * Math.PI * 2;
        lookDir(ctx, _d); _b.set(0, 1, 0).cross(_d).normalize(); _c.crossVectors(_d, _b);
        _a.addScaledVector(_b, Math.cos(f.spin) * 0.22).addScaledVector(_c, Math.sin(f.spin) * 0.22);
      }
      if (!f.init || _a.distanceToSquared(_e.set(st.ax, st.ay, st.az)) > 9) {          // first frame / teleport
        gripPose(ctx, _p, _q); _d.set(0, -1, 0);
        flexReset(st, _a.x, _a.y, _a.z, _d.x, _d.y, _d.z);
        f.init = true; f.tipPrev.set(st.pos[(st.n - 1) * 3], st.pos[(st.n - 1) * 3 + 1], st.pos[(st.n - 1) * 3 + 2]);
      }
      // reel
      if (typeof cfg.length === 'function' || cfg.reel) {
        const target = typeof cfg.length === 'function' ? cfg.length(ctx) : (ctx.hand?.buttons?.trigger?.pressed ? cfg.reel.max : cfg.reel.min);
        const L = f.len + (target - f.len) * Math.min(1, (cfg.reel?.rate ?? 3) * dt);
        if (Math.abs(L - f.len) > 1e-3) { f.len = L; flexSetLength(st, L); }
      }
      // environment + wrap pins
      const reach = f.len + 1;
      flexGather(g, _a.x, _a.y, _a.z, reach, f.env, f.meta, { ...(cfg.env || {}), exclude: ctx.owner });
      if (f.wrap) wrapStep(ctx, cfg, f, dt);
      f.tipPrev.set(st.pos[(st.n - 1) * 3], st.pos[(st.n - 1) * 3 + 1], st.pos[(st.n - 1) * 3 + 2]);
      flexStep(st, _a.x, _a.y, _a.z, dt, f.env);
      const k = (st.n - 1) * 3;
      f.tip.set(st.pos[k], st.pos[k + 1], st.pos[k + 2]);
      f.tipSpeed = st.tipSpeed;
      f.tension = Math.min(1, Math.max(0, (st.stretch - 1) * 20));
      ctx.state.charge = Math.min(1, f.tipSpeed / (cfg.crack?.speed ?? 20));
      // rope mesh
      gripPose(ctx, _p, _q); _b.set(1, 0, 0).applyQuaternion(_q);
      f.tube.setRef(_b.x, _b.y, _b.z);
      f.tube.update(st.pos, st.n);
      if (f.view) f.view.drivenFrame = g.time.frame;
      // hits (owner only)
      if (ctx.authority !== false) hits(ctx, cfg, f);
      if (cfg.wrap && !f.wrap) tryWrap(ctx, cfg, f);
      if (tracked(ctx) && f.tension > 0.05 && ctx.local) ctx.haptic(0.1 + 0.4 * f.tension, 12);
      cfg.onUpdate?.(ctx, dt, f);
    },
    execute(ctx, pl) {
      if (pl.extra && pl.extra.crk) {
        ctx.game.vfx?.ring?.(pl.origin, pl.dir, { color: 0xffffff, radius: 0.12, life: 0.12, width: 0.6 });
        ctx.sound('gun_shot', pl.origin, { volume: 0.55, pitch: 1.9 });
        burst(ctx.game, 'impactRing', pl.origin, 0.25);
        return;
      }
      cfg.onExecute?.(ctx, pl);
    },
  };
}

function hits(ctx, cfg, f) {
  const g = ctx.game, now = g.time.now, st = f.st;
  const vt = f.tipSpeed;
  _d.subVectors(f.tip, f.tipPrev);
  const segLen = _d.length();
  if (segLen > 1e-5) _d.divideScalar(segLen); else _d.set(0, 0, -1);
  // crack
  if (cfg.crack && vt > (cfg.crack.speed ?? 28) && ready(ctx, 'flexCrack', 0.25)) {
    ctx.cast(f.tip, _d, vt / 30, CRACK_EXTRA);
    cfg.crack.onCrack?.(ctx, f.tip, vt, _d);
    ctx.haptic(0.7, 30);
  }
  if (vt >= cfg.hitSpeed && segLen > 1e-5) {
    const list = kit.combatantsCopy(g, _combat);
    for (let i = 0; i < list.length; i++) {
      const c = list[i];
      if (c === ctx.owner || !c.alive || (ctx.owner && !g.isHostile(ctx.owner, c))) continue;
      const last = f.hits.get(c); if (last !== undefined && now - last < cfg.perTarget) continue;
      if (kit.sweepCombatant(c, f.tipPrev, f.tip, cfg.tipRadius) < 0) continue;
      f.hits.set(c, now);
      _p.copy(f.tipPrev).lerp(f.tip, kit.lastSegS());
      if (cfg.onTipHit && cfg.onTipHit(ctx, c, _p, vt, _d) === false) continue;
      const dmg = cfg.damage ? cfg.damage(vt, ctx) : Math.min(30, 0.6 * vt);
      hurt(ctx, c, dmg, cfg.dmgType, _p, _d);
      shove(ctx, c, _d, cfg.shove ? cfg.shove(vt) : Math.min(6, 0.2 * vt));
      burst(g, cfg.dmgType === 'cut' ? 'bloodless' : 'dustPuff', _p, 0.35, _d);
      ctx.sound(cfg.dmgType === 'cut' ? 'sword_hit' : 'punch', _p, { volume: 0.7, pitch: 1.2 });
      ctx.haptic(0.6, 40);
    }
    const pc = cfg.pieces;
    if (pc && vt >= (pc.speed ?? 6) && ready(ctx, 'flexPiece', 0.12)) {
      const hit = kit.raycast(g, f.tipPrev, _d, segLen + cfg.tipRadius, kit.Q.pieces, ctx.owner);
      if (hit && hit.owner?.kind === 'piece') {
        _p.copy(hit.point);
        const piece = hit.owner;
        if (!(cfg.onTipPiece && cfg.onTipPiece(ctx, piece, _p, vt, _d) === false)) {
          g.pieces?.applyImpulseSphere?.(_p, 0.5, pc.dv ? pc.dv(vt) : Math.min(14, 0.5 * vt), { dir: _d, coneCos: -1, owner: ctx.owner, damage: pc.damage ? pc.damage(vt) : vt * 0.5, breakStatic: vt > 14 });
          burst(g, 'stoneChips', _p, 0.3);
        }
      }
    }
  }
  // slow body contacts (touch callback)
  if (cfg.onTouch) {
    for (let i = 0; i < st.n - 1; i++) {
      const ci = st.touch[i]; if (ci < 0) continue;
      const c = f.meta.c[ci]; if (!c || c === ctx.owner) continue;
      const last = f.touches.get(c); if (last !== undefined && now - last < 0.3) continue;
      f.touches.set(c, now);
      const k = i * 3, h = st.h || 1 / 144;
      const sp = Math.hypot(st.pos[k] - st.prev[k], st.pos[k + 1] - st.prev[k + 1], st.pos[k + 2] - st.prev[k + 2]) / h;
      cfg.onTouch(ctx, c, f.meta.limb[ci], i, sp);
    }
  }
}

// ---------------------------------------------------------------------------------------------- wrap
function tryWrap(ctx, cfg, f) {
  const w = cfg.wrap, st = f.st, n = st.n;
  const want = w.when ? w.when(ctx) : (desktop(ctx) ? ctx.active : !!ctx.hand?.buttons?.trigger?.pressed);
  if (!want || f.tipSpeed < 2 || (f.wrapCd && ctx.game.time.now < f.wrapCd)) return;   // no instant re-wrap after a pull / release
  let ci = -1;
  for (let i = n - 2; i >= Math.max(0, n - 4); i--) if (st.touch[i] >= 0) { ci = st.touch[i]; break; }
  if (ci < 0) return;
  const c = f.meta.c[ci]; if (!c || !c.alive || c === ctx.owner) return;
  const limb = f.meta.limb[ci];
  // local frame of the wrap around the capsule axis at the tip
  const C = f.env.caps, o = ci * 7;
  _a.set(C[o], C[o + 1], C[o + 2]); _b.set(C[o + 3], C[o + 4], C[o + 5]);
  const t = closestT(_a, _b, f.tip);
  f.wrap = { target: c, limb, t, theta: 0, age: 0, point: new THREE.Vector3(), r: C[o + 6] };
  w.onWrap?.(ctx, c, limb, f.tip);
  ctx.sound('whoosh', f.tip, { volume: 0.5, pitch: 0.7 }); ctx.haptic(0.6, 50);
}
function closestT(a, b, p) {
  _c.subVectors(b, a); const l2 = _c.lengthSq(); if (l2 < 1e-9) return 0;
  return Math.max(0, Math.min(1, _e.subVectors(p, a).dot(_c) / l2));
}
function wrapStep(ctx, cfg, f, dt) {
  const w = f.wrap, st = f.st, n = st.n, wc = cfg.wrap;
  w.age += dt;
  // the capsule of the wrapped target / limb this frame
  let ci = -1;
  for (let k = 0; k < f.meta.c.length; k++) if (f.meta.c[k] === w.target && f.meta.limb[k] === w.limb) { ci = k; break; }
  if (ci < 0 || !w.target.alive || w.age > (wc.hold ?? 2)) { unwrap(ctx, cfg); return; }
  const C = f.env.caps, o = ci * 7;
  _a.set(C[o], C[o + 1], C[o + 2]); _b.set(C[o + 3], C[o + 4], C[o + 5]);
  const r = C[o + 6] + st.radius * 1.5;
  w.point.copy(_a).lerp(_b, w.t);
  _c.subVectors(_b, _a).normalize();                           // axis
  _d.set(0, 1, 0); if (Math.abs(_c.y) > 0.9) _d.set(1, 0, 0);
  _e.crossVectors(_c, _d).normalize(); _d.crossVectors(_e, _c);   // (e, d) span the plane around the axis
  for (let j = 0; j < 3; j++) {
    const i = n - 1 - j, th = w.theta + j * 2.1;
    flexPin(st, i, w.point.x + (_e.x * Math.cos(th) + _d.x * Math.sin(th)) * r + _c.x * j * 0.02,
      w.point.y + (_e.y * Math.cos(th) + _d.y * Math.sin(th)) * r + _c.y * j * 0.02,
      w.point.z + (_e.z * Math.cos(th) + _d.z * Math.sin(th)) * r + _c.z * j * 0.02);
  }
  // pull: the hand moving away from the wrap point
  const h = ctx.hand;
  if (h && ctx.authority !== false) {
    _p.subVectors(h.pos, w.point); const l = _p.length();
    if (l > 1e-3) {
      _p.divideScalar(l);
      const sp = desktop(ctx) ? (ctx.hand.buttons?.grip?.pressed ? 3 : 0) : h.vel.dot(_p);
      if (sp > (wc.pull ?? 2.5)) {
        if (wc.onPull) wc.onPull(ctx, w.target, w.limb, sp, _p);
        else shove(ctx, w.target, _p, 5, 0.1);
        ctx.haptic(0.9, 80); ctx.sound('whoosh', w.point, { volume: 0.7, pitch: 0.6 });
        unwrap(ctx, cfg);
      }
    }
  }
}
function unwrap(ctx, cfg) {
  const f = ctx.state.flex; if (!f || !f.wrap) return;
  for (let j = 0; j < 3; j++) flexUnpin(f.st, f.st.n - 1 - j);
  f.wrap = null; f.wrapCd = ctx.game.time.now + 0.8;
  cfg.wrap?.onEnd?.(ctx);
}
/** End a chain wrap now (content callbacks). */
export function flexUnwrap(ctx) { const f = ctx.state.flex; if (f && f.wrap) { for (let j = 0; j < 3; j++) flexUnpin(f.st, f.st.n - 1 - j); f.wrap = null; } }
export function flexState(ctx) { return ctx.state.flex || null; }
export function flexTip(ctx, out) { const f = ctx.state.flex; return f ? out.copy(f.tip) : null; }
export function flexNode(ctx, i, out) { const f = ctx.state.flex; if (!f) return null; const k = Math.min(i, f.st.n - 1) * 3; return out.set(f.st.pos[k], f.st.pos[k + 1], f.st.pos[k + 2]); }

// ---------------------------------------------------------------------------------------------- FlexView (remote peers)
/**
 * A self-simulating rope inside a held model (Object3D). Its own position in the model is the anchor (handle tip).
 * Driven by the chain archetype on the owner's machine (driver set), self-simulated from its world transform on
 * remote avatars (the RemotePlayer attaches a clone of the def's model to the remote hand).
 */
export class FlexView extends THREE.Object3D {
  constructor(spec = {}) {
    super();
    this.isFlexView = true;
    this.spec = spec;
    this.driver = null; this.drivenFrame = -1; this.reset = true;
    const cfg = { ...CHAIN_DEFAULTS, ...spec, mass: spec.mass ?? CHAIN_DEFAULTS.mass };
    this.cfg = cfg;
    this.tube = new RopeTube(tubeOpts(cfg));
    const m = this.tube.mesh;
    m.matrixWorldAutoUpdate = false; m.matrixWorld.identity();
    m.frustumCulled = false;
    m.onBeforeRender = (renderer) => this._tick(renderer);
    this.add(m);
    this.st = null; this.env = null; this._frame = -1; this._t = 0;
    if (spec.anchor) this.position.fromArray(spec.anchor);
  }
  copy(source, recursive) {
    // own rope geometry per clone (never share the dynamic buffer)
    super.copy(source, false);
    this.isFlexView = true;
    return this;
  }
  clone() { const v = new FlexView(this.spec); v.position.copy(this.position); v.quaternion.copy(this.quaternion); v.scale.copy(this.scale); v.name = this.name; return v; }
  _tick(renderer) {
    const g = _game;
    // once per game frame (a frame can hold several render calls: mirror, UI layers, post passes)
    const f = g && g.time && Number.isFinite(g.time.frame) ? g.time.frame : (renderer?.info?.render?.frame ?? 0);
    if (f === this._frame) return;
    this._frame = f;
    // hidden held model (thrown / not conjured): collapse
    const e = this.matrixWorld.elements, sc = Math.hypot(e[0], e[1], e[2]);
    this.tube.mesh.geometry.setDrawRange(0, sc < 0.05 ? 0 : Infinity);
    if (this.driver && g && g.time && this.drivenFrame >= g.time.frame - 1) return;     // the owner's archetype drives it
    if (this.driver && !g) return;
    // self-simulation from the world anchor
    // game clock (frame-rate independent, follows the fixed-step test clock); wall clock only without a game
    const now = g && g.time && Number.isFinite(g.time.now) ? g.time.now : performance.now() / 1000;
    const dt = this._t ? Math.min(1 / 15, Math.max(0, now - this._t)) : 1 / 72;
    if (dt <= 0) return;
    this._t = now;
    if (!this.st) { this.st = createFlex(solverOpts(this.cfg)); this.env = createFlexEnv(0, 0); }
    const ax = e[12], ay = e[13], az = e[14];
    if (this.reset || !this.st.has || Math.hypot(ax - this.st.ax, ay - this.st.ay, az - this.st.az) > 3) { flexReset(this.st, ax, ay, az, 0, -1, 0); this.reset = false; }
    this.env.ground = groundFn(g);
    flexStep(this.st, ax, ay, az, dt, this.env);
    this.tube.setRef(e[0] / (sc || 1), e[1] / (sc || 1), e[2] / (sc || 1));
    this.tube.update(this.st.pos, this.st.n);
  }
}
/**
 * Model function = the handle model + a FlexView (remote peers see the rope swing; the owner's archetype drives the
 * same view). spec: the def's chain() options (nodes, length, mass, tube, anchor ...).
 */
export function flexModel(base, spec) {
  return function model(T, def) {
    const m = base(T, def);
    const v = new FlexView(spec);
    if (m) m.add(v);
    return m;
  };
}

// ---------------------------------------------------------------------------------------------- tethers
let _batch = null, _batchScene = null, _batchFrame = -1;
function ropeBatchFor(g) {
  if (!_batch) {
    _batch = new RopeBatch({ max: 8, nodes: 16, sides: 6, sub: 2, name: 'tethers' });
    _batch.mesh.matrixWorldAutoUpdate = false;
    _batch.mesh.onBeforeRender = () => { if (_batchFrame < (_game?.time?.frame ?? 0) - 1) _batch.mesh.geometry.setDrawRange(0, 0); };
  }
  if (g.scene && _batchScene !== g.scene) { g.scene.add(_batch.mesh); _batchScene = g.scene; }
  if (_batchFrame !== g.time.frame) { _batch.begin(); _batchFrame = g.time.frame; }
  return _batch;
}
const TETHER_DEFAULTS = { max: 18, nodes: 12, yank: 2, pullLight: 10, zip: 12, zipAccel: 30, light: 150, life: 8, cap: 4, radius: 0.007, colorA: '#cdb88e', colorB: '#8a2a22', style: 'twist', period: 0.5 };

/** Tether controller (rope between a hand and a projectile / stuck point). See the file header. */
export function ropeTether(o = {}) {
  const cfg = { ...TETHER_DEFAULTS, ...o };
  const key = cfg.key || 'tether';
  const T = {
    arch: 'tether', cfg,
    /** Wrap projectile options: the tether learns where it stuck (point / piece / combatant). */
    hook(opts) {
      const prev = opts.onHit;
      opts.onHit = (p, hit) => {
        const e = p.data && p.data.tether;
        if (e && e.alive && hit && hit.kind !== 'expire') setEnd(e, hit.point, hit.piece || (hit.owner?.kind === 'piece' ? hit.owner : null), hit.target);
        return prev ? prev(p, hit) : undefined;
      };
      opts.stick = opts.stick ?? true;
      return opts;
    },
    /** Spawn a rope (inside execute: every peer). end: { proj } or { point, piece?, target? }. Returns the entity. */
    spawn(ctx, end) {
      flexBindGame(ctx.game);
      const ars = arsenalOf(ctx.game); if (!ars) return null;
      // global cap 8 ropes: end the oldest
      let n = 0, oldest = null;
      for (const x of ars.entities.list) if (x.spec && x.spec.isTether) { n++; if (!oldest || x.age > oldest.age) oldest = x; }
      if (n >= 8 && oldest) oldest.kill('evicted');
      const st = createFlex({ nodes: cfg.nodes, length: 1, mass: 0.05, damping: 1.2, iters: 6, radius: cfg.radius });
      const data = {
        st, hand: ctx.hand, side: ctx.side, local: !!ctx.local, proj: end.proj || null, point: new THREE.Vector3(),
        local3: new THREE.Vector3(), piece: null, target: null, stuck: false, len: 1, zipping: false, init: false, taut: 0,
        q: new THREE.Quaternion(),
      };
      if (end.proj) { end.proj.data = end.proj.data || {}; }
      const e = ars.entities.spawn(ctx, {
        key, cap: cfg.cap, life: cfg.life, isTether: true, data,
        update: (ent, dt) => tetherStep(ent, dt, cfg),
        end: (ent, reason) => { if (ent.data.proj && ent.data.proj.alive && !ent.data.proj.stuck) { /* free flight continues */ } cfg.onEnd?.(ent, reason); },
      });
      if (end.proj) end.proj.data.tether = e;
      else setEnd(e, end.point, end.piece || null, end.target || null);
      return e;
    },
    /** Owner input: yank / zip (call every frame from the def's update). */
    update(ctx, dt) {
      const ars = arsenalOf(ctx.game); if (!ars) return;
      const h = ctx.hand; if (!h) return;
      for (const e of ars.entities.list) {
        if (!e.spec?.isTether || e.key !== key || e.owner !== ctx.owner || e.data.side !== ctx.side) continue;
        const d = e.data;
        if (!d.stuck && !(d.proj && d.proj.alive)) continue;
        endPoint(d, _b);
        _a.subVectors(h.pos, _b); const l = _a.length(); if (l < 1e-3) continue; _a.divideScalar(l);
        const sp = desktop(ctx) ? (ctx.hand.buttons?.secondary?.pressed || ctx.hand.buttons?.grip?.pressed ? cfg.yank + 1 : 0) : h.vel.dot(_a);
        if (d.stuck && sp > cfg.yank && d.taut > 0.6 && ready(ctx, 'tetherYank', 0.35)) {
          const kind = yankKind(d, cfg);
          if (cfg.onYank && cfg.onYank(ctx, e, kind) === false) continue;
          _c.copy(_a);                                                      // toward the hand
          if (kind === 'target') shove(ctx, d.target, _c, cfg.pullLight, 0.25);
          else if (kind === 'piece') { try { const v = d.piece.body.linvel(); d.piece.body.setLinvel({ x: v.x + _c.x * cfg.pullLight, y: v.y + _c.y * cfg.pullLight + 2, z: v.z + _c.z * cfg.pullLight }, true); } catch (err) { /* removed */ } }
          else if (kind === 'heavy') d.zipping = true;
          ctx.haptic(0.8, 60); ctx.sound('whoosh', _b, { volume: 0.6, pitch: 0.7 });
        }
        if (d.zipping && ctx.owner === ctx.game.player && ctx.owner.pullToward) {
          const dist = ctx.owner.pullToward(_b, cfg.zip, cfg.zipAccel, dt);
          cfg.onZip?.(ctx, e);
          if (dist < 1.5) { d.zipping = false; e.kill('arrived'); }
        }
      }
    },
    zip(ctx, on = true) { for (const e of T.list(ctx)) if (e.data.stuck) e.data.zipping = on; },
    zipping(ctx) { for (const e of T.list(ctx)) if (e.data.zipping) return true; return false; },
    list(ctx) { const ars = arsenalOf(ctx.game), out = []; if (!ars) return out; for (const e of ars.entities.list) if (e.spec?.isTether && e.key === key && e.owner === ctx.owner) out.push(e); return out; },
    count(ctx) { return T.list(ctx).length; },
    cut(ctx) { const l = T.list(ctx); let n = null; for (const e of l) if (!n || e.age < n.age) n = e; if (n) n.kill('cut'); return !!n; },
    cutAll(ctx) { for (const e of T.list(ctx)) e.kill('cut'); },
  };
  return T;
}
function setEnd(e, point, piece, target) {
  const d = e.data;
  d.stuck = true; d.piece = piece && piece.alive ? piece : null; d.target = !d.piece && target && target.alive ? target : null;
  d.point.copy(point);
  if (d.piece) { d.q.copy(d.piece.quaternion).invert(); d.local3.subVectors(point, d.piece.position).applyQuaternion(d.q); }
  else if (d.target) d.local3.subVectors(point, d.target.position);
}
function endPoint(d, out) {
  if (d.stuck) {
    if (d.piece && d.piece.alive) return out.copy(d.local3).applyQuaternion(d.piece.quaternion).add(d.piece.position);
    if (d.target && d.target.alive) return out.copy(d.local3).add(d.target.position);
    return out.copy(d.point);
  }
  if (d.proj && d.proj.alive) return out.copy(d.proj.pos);
  return out.copy(d.point);
}
function yankKind(d, cfg) {
  if (d.target && d.target.alive) return (d.target.mass || 80) < cfg.light && (d.target.height || 1.7) < 3.2 ? 'target' : 'heavy';
  if (d.piece && d.piece.alive && !d.piece.static && (d.piece.mass || 1) < cfg.light * 1.3) return 'piece';
  return 'heavy';
}
function tetherStep(e, dt, cfg) {
  const d = e.data, g = e.ctx.game, st = d.st, h = d.hand;
  if (!h || !h.pos) return false;
  if (!d.stuck && !(d.proj && d.proj.alive)) return false;                 // the projectile vanished without sticking
  _a.copy(h.pos);
  endPoint(d, _b);
  const dist = _a.distanceTo(_b);
  if (dist > cfg.max * 1.25) return false;                                   // snapped
  if (!d.stuck && d.proj && dist > cfg.max) {                                // the rope stops the projectile at max
    _c.subVectors(d.proj.pos, _a).normalize();
    d.proj.pos.copy(_a).addScaledVector(_c, cfg.max);
    const vr = d.proj.vel.dot(_c); if (vr > 0) d.proj.vel.addScaledVector(_c, -vr * 1.2);
  }
  // rope length pays out while flying, then stays (slack hangs; yank tightens it)
  d.len = Math.min(cfg.max, Math.max(d.len, dist * 1.04));
  if (!d.init) { flexReset(st, _a.x, _a.y, _a.z, _b.x - _a.x, _b.y - _a.y, _b.z - _a.z); d.init = true; }
  flexSetLength(st, Math.max(0.3, d.len));
  d.taut = Math.min(1, Math.max(0, dist / d.len));
  flexPin(st, st.n - 1, _b.x, _b.y, _b.z);
  flexStep(st, _a.x, _a.y, _a.z, dt, null);
  const b = ropeBatchFor(g);
  b.add(st.pos, st.n, cfg.radius, cfg.colorA, cfg.colorB, cfg.style, 0, cfg.period);
  b.end();
  e.pos.copy(_b);
  return true;
}
