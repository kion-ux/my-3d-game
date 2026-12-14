// H4 — tethers: a glowing line between two ends that can pull them together, leash one to the other, or act as a rope.
//
//   tether(ctx, spec) -> t       call INSIDE execute (every peer draws it; pulls follow the authority rules below)
//   spec: { a, b              ends: a combatant, a piece, a point (Vector3 | [x,y,z] | {x,y,z}), or a ref from
//                              tetherRef() (resolved to the nearest combatant / piece within 1.5 m of its position)
//           mode: 'pair' (both ends accelerate toward each other) | 'leash' (b is pulled back when farther than length)
//                 | 'rope' (both pulled back when farther than length) - default 'pair'
//           length (rest length m; default: the distance at creation), pull (m/s^2, default 4), life (s, default 4),
//           tick (s, default 0.25) + onTick(t, pa, pb), onMeet(t, mid) ('pair': ends closer than meet = 0.8 m; the tether
//           then ends with reason 'met'), onEnd(t, reason) (reason 'expired' | 'snapped' | 'gone' | 'met' | 'cut' |
//           'clear' | 'evicted' | 'killed'), breakAt (m, default 18: farther = snapped), cuttable (default true),
//           color ('#9fd8ff'), width (0.02), sag (0), wobble (0.02), key (cap group, default def id), cap (per key +
//           owner, default 3), data }
//   t: { a, b (resolved ends: { kind 'combatant'|'piece'|'point', obj, pos (Vector3 live) }), age, life, alive, length,
//        dist (current), data, kill(reason) }
//   tetherRef(thing) -> plain JSON { k: 'c'|'p'|'x', p: [x, y, z] } for ctx.cast extras (ends travel by position)
//   cutTethers(game, a, b, radius = 0.2) -> count   end every cuttable tether whose line passes within radius of the
//                                                    segment a-b (blades / cut spells may call it)
//   tetherCount(game, key = null)   endTethers(game, key = null, owner = null)
// Pull authority: pieces only where the piece is simulated (host / offline: ctx.authority), actors only when they are
// not puppets, the local player on its own machine only (player.addVelocity); remote players are never pushed here.
// Caps: 6 live tethers in total (oldest evicted). Drawn with the shared ribbon batch (rope()): no extra draw call.
import * as THREE from 'three';
import { rt, rtIf } from './spellrt.js';
import { fxCtx } from './core.js';
import { rope } from './tools.js';

export const TETHER_CAP = 6;
const _d = new THREE.Vector3(), _m = new THREE.Vector3(), _imp = { x: 0, y: 0, z: 0 }, _c = new THREE.Color();
const _q = new THREE.Vector3(), _r = new THREE.Vector3();

function isCombatant(o) { return !!o && (o.kind === 'actor' || o.kind === 'player' || o.kind === 'remote') && !!o.position; }

/** Resolve an end spec into { kind, obj, pos } (pos copied for points; live for objects). */
export function resolveEnd(game, x, out = { kind: 'point', obj: null, pos: new THREE.Vector3() }) {
  out.obj = null; out.kind = 'point';
  if (!x) return out;
  if (isCombatant(x)) { out.kind = 'combatant'; out.obj = x; return out; }
  if (x.kind === 'piece') { out.kind = 'piece'; out.obj = x; return out; }
  if (Array.isArray(x)) { out.pos.fromArray(x); return out; }
  if (x.k && Array.isArray(x.p)) {
    out.pos.fromArray(x.p);
    if (x.k === 'c') {
      let best = null, bd = 1.5 * 1.5;
      for (const c of game.combatants?.() || []) { const d = (c.center || c.position).distanceToSquared(out.pos); if (d < bd) { bd = d; best = c; } }
      if (best) { out.kind = 'combatant'; out.obj = best; }
    } else if (x.k === 'p' && game.pieces?.forEachInSphere) {
      let best = null, bd = Infinity;
      game.pieces.forEachInSphere(out.pos, 1.5, (p, d) => { if (d < bd) { bd = d; best = p; } });
      if (best) { out.kind = 'piece'; out.obj = best; }
    }
    return out;
  }
  if (typeof x.x === 'number') { out.pos.set(x.x, x.y, x.z); return out; }
  return out;
}

/** World position of an end into its pos (objects: centre / position). Returns false when the end is gone. */
function endPos(e) {
  const o = e.obj;
  if (!o) return true;
  if (o.alive === false) return false;
  if (e.kind === 'combatant') e.pos.copy(o.center || o.position);
  else e.pos.copy(o.position);
  return true;
}

export function tetherRef(t) {
  const r3 = (v) => Math.round(v * 100) / 100;
  if (isCombatant(t)) { const p = t.center || t.position; return { k: 'c', p: [r3(p.x), r3(p.y), r3(p.z)] }; }
  if (t && t.kind === 'piece') return { k: 'p', p: [r3(t.position.x), r3(t.position.y), r3(t.position.z)] };
  if (Array.isArray(t)) return { k: 'x', p: t.slice(0, 3).map(r3) };
  if (t && typeof t.x === 'number') return { k: 'x', p: [r3(t.x), r3(t.y), r3(t.z)] };
  return null;
}

class Tether {
  constructor(sys, ctx, spec) {
    this.sys = sys;
    this.ctx = ctx._fx || !ctx.state ? ctx : fxCtx(ctx);
    this.game = ctx.game; this.owner = ctx.owner || null;
    this.key = spec.key || ctx.def?.id || 'tether';
    this.spec = spec;
    this.a = resolveEnd(this.game, spec.a); this.b = resolveEnd(this.game, spec.b);
    endPos(this.a); endPos(this.b);
    this.length = spec.length ?? this.a.pos.distanceTo(this.b.pos);
    this.dist = this.a.pos.distanceTo(this.b.pos);
    this.mode = spec.mode || 'pair';
    this.pull = spec.pull ?? 4; this.breakAt = spec.breakAt ?? 18; this.meet = spec.meet ?? 0.8;
    this.tick = spec.tick ?? 0.25; this._tickT = this.tick;
    this.age = 0; this.life = spec.life ?? 4; this.alive = true;
    this.data = spec.data || {};
    this.color = new THREE.Color(spec.color ?? '#9fd8ff');
  }
  kill(reason = 'killed') { this.sys.end(this, reason); }
}

class TetherSystem {
  constructor(game) { this.name = 'tethers'; this.game = game; this.list = []; }
  active() { return this.list.length > 0; }

  spawn(ctx, spec) {
    const t = new Tether(this, ctx, spec);
    const cap = spec.cap ?? 3;
    let n = 0, oldest = null;
    for (const x of this.list) if (x.key === t.key && x.owner === t.owner) { n++; if (!oldest || x.age > oldest.age) oldest = x; }
    if (n >= cap && oldest) this.end(oldest, 'evicted');
    if (this.list.length >= TETHER_CAP) { let o = this.list[0]; for (const x of this.list) if (x.age > o.age) o = x; this.end(o, 'evicted'); }
    this.list.push(t);
    return t;
  }

  _push(t, e, dirx, diry, dirz, dv) {
    const o = e.obj, g = this.game;
    if (!o || dv <= 0) return;
    if (e.kind === 'piece') {
      if (o.static || !o.body || t.ctx.authority === false || o.timeFrozen) return;
      const m = o.mass || 1;
      _imp.x = dirx * dv * m; _imp.y = diry * dv * m; _imp.z = dirz * dv * m;
      o.body.applyImpulse(_imp, true);
    } else if (o === g.player) {
      _q.set(dirx * dv, diry * dv, dirz * dv);
      o.addVelocity?.(_q);
    } else if (o.kind === 'actor' && !o.puppet && !o.def?.fixed && !o._stasis) {
      o.extVel.x += dirx * dv; o.extVel.y += Math.max(0, diry * dv); o.extVel.z += dirz * dv;
    }
  }

  update(dt) {
    const L = this.list, g = this.game;
    for (let i = L.length - 1; i >= 0; i--) {
      const t = L[i];
      if (!t || !t.alive) continue;
      t.age += dt;
      if (t.age >= t.life) { this.end(t, 'expired'); continue; }
      if (!endPos(t.a) || !endPos(t.b)) { this.end(t, 'gone'); continue; }
      _d.subVectors(t.b.pos, t.a.pos);
      const dist = _d.length(); t.dist = dist;
      if (dist > t.breakAt) { this.end(t, 'snapped'); continue; }
      const sp = t.spec;
      try {
        if (dist > 1e-4 && t.pull > 0) {
          const ux = _d.x / dist, uy = _d.y / dist, uz = _d.z / dist, dv = t.pull * dt;
          if (t.mode === 'pair') {
            if (dist < t.meet) {
              _m.addVectors(t.a.pos, t.b.pos).multiplyScalar(0.5);
              sp.onMeet?.(t, _m);
              this.end(t, 'met'); continue;
            }
            this._push(t, t.a, ux, uy, uz, dv); this._push(t, t.b, -ux, -uy, -uz, dv);
          } else if (dist > t.length) {
            const k = Math.min(3, (dist - t.length) + 0.5);
            this._push(t, t.b, -ux, -uy, -uz, dv * k);
            if (t.mode === 'rope') this._push(t, t.a, ux, uy, uz, dv * k);
          }
        }
        if (sp.onTick) {
          t._tickT -= dt;
          if (t._tickT <= 0) { t._tickT += t.tick; sp.onTick(t, t.a.pos, t.b.pos); }
        }
      } catch (e) { g.reportError?.(`tether ${t.key}`, e); this.end(t, 'error'); continue; }
      if (!t.alive) continue;
      // draw (fade in / out)
      const k = Math.min(1, t.age / 0.15, (t.life - t.age) / 0.3);
      rope(t.ctx, t.a.pos, t.b.pos, t.color, { width: sp.width ?? 0.02, sag: (sp.sag ?? 0) * Math.max(0, 1 - dist / Math.max(0.1, t.length)), segs: 10, alpha: 0.9 * k, core: 0.6, wobble: sp.wobble ?? 0.02 });
    }
  }

  end(t, reason) {
    if (!t.alive) return;
    t.alive = false;
    const i = this.list.indexOf(t); if (i >= 0) this.list.splice(i, 1);
    try { t.spec.onEnd?.(t, reason); } catch (e) { this.game.reportError?.(`tether ${t.key}.onEnd`, e); }
  }
  clear() { for (const t of this.list.slice()) this.end(t, 'clear'); }
  forget(c) { for (const t of this.list.slice()) if (t.a.obj === c || t.b.obj === c) this.end(t, 'gone'); }
}

function sysOf(game) { const r = rt(game); return r.get('tethers') || r.add('tethers', new TetherSystem(game)); }

export function tether(ctx, spec = {}) {
  const t = sysOf(ctx.game).spawn(ctx, spec);
  rt(ctx.game).ensure();
  return t;
}

/** Distance from point p to segment a-b (pure). */
function segSeg(a0, a1, b0, b1) {
  // closest distance between segments a0-a1 and b0-b1 (approximate by sampling b; tethers are short, 9 samples)
  let best = Infinity;
  for (let i = 0; i <= 8; i++) {
    _r.lerpVectors(b0, b1, i / 8);
    _m.subVectors(a1, a0);
    const l2 = _m.lengthSq();
    let s = l2 > 1e-9 ? _q.subVectors(_r, a0).dot(_m) / l2 : 0;
    s = s < 0 ? 0 : s > 1 ? 1 : s;
    _q.copy(a0).addScaledVector(_m, s);
    const d = _q.distanceTo(_r);
    if (d < best) best = d;
  }
  return best;
}

export function cutTethers(game, a, b, radius = 0.2) {
  const s = rtIf(game)?.get('tethers');
  if (!s) return 0;
  let n = 0;
  for (const t of s.list.slice()) {
    if (t.spec.cuttable === false) continue;
    if (segSeg(t.a.pos, t.b.pos, a, b) <= radius) { s.end(t, 'cut'); n++; }
  }
  return n;
}
export function tetherCount(game, key = null) { const s = rtIf(game)?.get('tethers'); if (!s) return 0; let n = 0; for (const t of s.list) if (!key || t.key === key) n++; return n; }
export function endTethers(game, key = null, owner = null) {
  const s = rtIf(game)?.get('tethers'); if (!s) return;
  for (const t of s.list.slice()) if ((!key || t.key === key) && (!owner || t.owner === owner)) s.end(t, 'clear');
}
