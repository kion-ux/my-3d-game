// H7 — per-object time scale (never the global clock: online peers keep one clock; time spells act on objects).
//
//   setTimeScale(game, obj, k, seconds, owner = null, key = null) -> handle | null
//        obj: an Actor (its update runs with dt x k; k = 0 skips it), a projectile (Projectiles.update moves it with
//        dt x p.timeScale), or a DYNAMIC piece (k < 1: linear / angular damping + 6 x (1 - k), gravity x k^2;
//        k = 0 = kinematic in place, see Pieces.setTimeFreeze). Several entries on one object multiply; an actor's
//        'slow' status (H3) multiplies in as (1 - amount). key: one entry per (obj, key) - re-setting refreshes it
//        (k replaced, seconds = max). handle.end() ends it early. Puppet actors (another machine's copy) are ignored.
//   freeze(game, obj, seconds, { owner, cap = Infinity, accumulate = true, key = 'freeze' }) -> handle | null
//        actors: time scale 0 for seconds (bosses: def.stasisMax or min(1, def.stunMax)); with accumulate, damage
//        and impulses taken meanwhile are STORED (cap = max stored damage) and released as one hit when the freeze
//        ends (type of the biggest hit, credited to its source). Players: status 'stasis' (<= 1.2 s, no storing).
//        Projectiles: stopped in place for seconds (their life clock stops too). Pieces: kinematic in place.
//   stored(obj) -> { damage, impulse (Vector3), hits } | null     (the running accumulation of a frozen actor)
//   unfreeze(game, obj)                      end every freeze on obj now (releases the stored hit)
//   setCooldownRate(game, owner, k, seconds, key = null) -> handle   spell cooldowns of owner's casters tick x k
//   timeScaleOf(obj) -> current effective scale (1 when untouched)
//   touchTime(game, actor)                   re-evaluate an actor's scale next tick (status.js calls it for 'slow')
//   pieceHistory(game) -> the Pieces history ring (src/destruct/PieceHistory.js) or null:
//        .sample(piece, secondsAgo, outPos, outQuat) -> bool   .has(piece)   .wasStatic(piece)
//        .forEachNear(pos, r, cb(piece, slot))   (pieces that collapsed recently, 10 Hz samples, 6 s, 96 pieces)
// Cleanup: entries end with their seconds, when the object dies / is removed / reused, on death of an actor (kill),
// and on mode start / end, world reset, spells.clear (everything restored to 1, stored hits released quietly: no,
// DROPPED on mode change - the world is being reset).
import * as THREE from 'three';
import { rt, rtIf } from './spellrt.js';
import { applyStatus } from './status.js';

class Entry {
  constructor() { this.obj = null; this.kind = ''; this.k = 1; this.left = 0; this.key = null; this.owner = null; this.stamp = 0; this.alive = false; this.freeze = false; this.sys = null; }
  end() { if (this.alive) this.left = 0; }
}

function kindOf(o) {
  if (!o) return null;
  if (o.kind === 'actor') return 'actor';
  if (o.kind === 'piece') return 'piece';
  if (o.kind === 'player') return 'player';
  if (o.pos && o.vel && 'life' in o && 'age' in o) return 'proj';
  return null;
}
function stampOf(o, kind) { return kind === 'proj' ? o.seed : kind === 'piece' ? o.id : 0; }
function liveObj(o, kind, stamp) {
  if (kind === 'proj') return o.alive && o.seed === stamp;
  if (kind === 'piece') return o.alive && o.id === stamp;
  return o.alive !== false;
}

/** Stored hits of a frozen actor (actor._stasis). Actor.damage / applyImpulse call hit() / push() while it is set. */
class Stasis {
  constructor() { this.damage = 0; this.impulse = new THREE.Vector3(); this.hits = 0; this.cap = Infinity; this.bigType = 'magic'; this.big = 0; this.source = null; this.point = new THREE.Vector3(); this.hasPoint = false; }
  hit(amount, type, source, point) {
    if (!(amount > 0)) return;
    this.damage += amount; this.hits++;
    if (amount > this.big) { this.big = amount; this.bigType = type; this.source = source; if (point) { this.point.copy(point); this.hasPoint = true; } }
  }
  push(imp) { if (imp) this.impulse.add(imp); }
}

class TimeSystem {
  constructor(game) {
    this.name = 'time';
    this.game = game;
    this.entries = [];          // live entries
    this.pool = [];
    this.dirty = new Set();     // objects whose scale must be recomputed
    this.cool = [];             // cooldown-rate entries { owner, k, left, key, alive }
    this.pieceBase = new Map(); // piece -> { ld, ad, gs } original body values
  }
  active() { return this.entries.length > 0 || this.dirty.size > 0 || this.cool.length > 0; }

  add(obj, kind, k, seconds, owner, key, freeze = false) {
    if (key) {
      for (const e of this.entries) if (e.obj === obj && e.key === key && e.alive) { e.k = k; e.left = Math.max(e.left, seconds); e.owner = owner; this.dirty.add(obj); return e; }
    }
    const e = this.pool.pop() || new Entry();
    e.obj = obj; e.kind = kind; e.k = k; e.left = seconds; e.key = key; e.owner = owner; e.stamp = stampOf(obj, kind); e.alive = true; e.freeze = freeze; e.sys = this;
    this.entries.push(e);
    this.dirty.add(obj);
    return e;
  }

  update(dt) {
    const E = this.entries;
    for (let i = E.length - 1; i >= 0; i--) {
      const e = E[i];
      e.left -= dt;
      if (e.left <= 0 || !liveObj(e.obj, e.kind, e.stamp)) {
        this.dirty.add(e.obj);
        e.alive = false; E[i] = E[E.length - 1]; E.pop();
        this.pool.push(e);
      }
    }
    if (this.dirty.size) {
      for (const o of this.dirty) this._apply(o);
      this.dirty.clear();
    }
    // a slowed piece (gravity x k^2, heavy damping) would fall asleep in mid-air and hang there: keep it awake while
    // its entry lasts (few pieces, a few seconds); _piece also wakes it when the scale is restored
    for (let i = 0; i < E.length; i++) {
      const e = E[i];
      if (e.kind === 'piece' && !e.obj.timeFrozen && e.obj.body?.isSleeping?.()) e.obj.body.wakeUp();
    }
    // actors that carry a time scale but no longer have entries / slow are restored inside _apply; slowed actors
    // whose status ended were touched by status.js
    const C = this.cool;
    if (C.length) {
      for (let i = C.length - 1; i >= 0; i--) {
        const c = C[i]; c.left -= dt;
        if (c.left <= 0 || c.owner?.alive === false) { c.alive = false; C[i] = C[C.length - 1]; C.pop(); this._applyCool(c.owner); }
      }
    }
  }

  /** Effective scale of obj from its entries (and an actor's slow). */
  scaleOf(o) {
    let k = 1, frozen = false;
    for (const e of this.entries) if (e.obj === o) { k *= e.k; if (e.freeze) frozen = true; }
    if (o.kind === 'actor' && o.status && o.status.slow > 0) k *= 1 - Math.min(0.9, o.statusK?.slow ?? 0.5);
    return frozen ? 0 : Math.max(0, k);
  }

  _apply(o) {
    const kind = kindOf(o);
    if (!kind) return;
    const k = this.scaleOf(o);
    if (kind === 'actor') {
      o.timeScale = k;
      if (o._stasis && !this._hasFreeze(o)) this._release(o);
    } else if (kind === 'proj') {
      o.timeScale = o.alive ? k : 1;
    } else if (kind === 'piece') {
      this._piece(o, o.alive ? k : 1);
    }
  }
  _hasFreeze(o) { for (const e of this.entries) if (e.obj === o && e.freeze) return true; return false; }

  _piece(p, k) {
    const b = p.body, pcs = this.game.pieces;
    if (!b || !p.alive) { this.pieceBase.delete(p); return; }
    if (p.static && !p.timeFrozen) { this.pieceBase.delete(p); return; }
    if (k <= 0) {
      if (!p.timeFrozen && pcs?.setTimeFreeze) pcs.setTimeFreeze(p, true);
      p.timeScale = 0;
      return;
    }
    if (p.timeFrozen && pcs?.setTimeFreeze) pcs.setTimeFreeze(p, false);
    let base = this.pieceBase.get(p);
    if (k < 1) {
      if (!base) { base = { ld: b.linearDamping?.() ?? 0, ad: b.angularDamping?.() ?? 0, gs: b.gravityScale?.() ?? 1 }; this.pieceBase.set(p, base); }
      b.setLinearDamping?.(base.ld + 6 * (1 - k)); b.setAngularDamping?.(base.ad + 6 * (1 - k)); b.setGravityScale?.(base.gs * k * k, true);
      p.timeScale = k;
    } else if (base) {
      b.setLinearDamping?.(base.ld); b.setAngularDamping?.(base.ad); b.setGravityScale?.(base.gs, true);
      b.wakeUp?.(); p.sleepT = 0;
      this.pieceBase.delete(p); p.timeScale = 1;
    } else p.timeScale = 1;
  }

  _release(a) {
    const s = a._stasis;
    a._stasis = null;
    if (!s || !a.alive) return;
    if (s.damage > 0) {
      const dmg = Math.min(s.damage, s.cap);
      a.damage(dmg, s.bigType, s.source, s.hasPoint ? s.point : null, null, false);
    }
    if (a.alive && s.impulse.lengthSq() > 1e-6) a.applyImpulse(s.impulse);
    this.game.events?.emit?.('time:release', { target: a, damage: Math.min(s.damage, s.cap), hits: s.hits });
  }

  _applyCool(owner) {
    let k = 1;
    for (const c of this.cool) if (c.owner === owner && c.alive) k *= c.k;
    for (const cs of this.game.spells?.casters || []) if (cs.owner === owner) cs.cooldownRate = k;
  }

  clear() {
    for (const e of this.entries) { e.alive = false; this.dirty.add(e.obj); this.pool.push(e); }
    this.entries.length = 0;
    for (const o of this.dirty) { if (o.kind === 'actor') o._stasis = null; this._apply(o); }
    this.dirty.clear();
    const owners = new Set(this.cool.map((c) => c.owner));
    this.cool.length = 0;
    for (const o of owners) this._applyCool(o);
  }
  forget(c) {
    let hit = false;
    for (const e of this.entries) if (e.obj === c) { e.left = 0; hit = true; }
    if (c && c.kind === 'actor') c._stasis = null;
    if (hit) this.dirty.add(c);
    for (const x of this.cool) if (x.owner === c) x.left = 0;
  }
}

function sysOf(game) { const r = rt(game); return r.get('time') || r.add('time', new TimeSystem(game)); }

export function setTimeScale(game, obj, k, seconds, owner = null, key = null) {
  const kind = kindOf(obj);
  if (!kind || kind === 'player' || !(seconds > 0) || obj.puppet) return null;
  if (kind === 'piece' && obj.static) return null;
  const sys = sysOf(game);
  const e = sys.add(obj, kind, Math.max(0, k), Math.min(seconds, 60), owner, key, false);
  rt(game).ensure();
  return e;
}

export function freeze(game, obj, seconds, o = {}) {
  const kind = kindOf(obj);
  if (!kind || !(seconds > 0) || obj.puppet) return null;
  if (kind === 'player') {
    // players: status 'stasis' (capped by status.js); imported lazily to keep the module graph acyclic
    applyStatus(game, obj, 'stasis', seconds, 1, o.owner ?? null);
    return null;
  }
  if (kind === 'piece' && obj.static) return null;
  let s = seconds;
  if (kind === 'actor') {
    const d = obj.def;
    if (d && Number.isFinite(d.stunMax)) s = Math.min(s, d.stasisMax ?? Math.max(0.3, Math.min(1, d.stunMax)));
    if (o.accumulate !== false) {
      const st = obj._stasis || (obj._stasis = new Stasis());
      st.cap = Math.min(st.cap, o.cap ?? Infinity);
    }
  }
  const sys = sysOf(game);
  const e = sys.add(obj, kind, 0, Math.min(s, 60), o.owner ?? null, o.key ?? 'freeze', true);
  e.freeze = true;
  rt(game).ensure();
  return e;
}

export function stored(obj) { return obj && obj._stasis ? obj._stasis : null; }

export function unfreeze(game, obj) {
  const sys = rtIf(game)?.get('time');
  if (!sys) return;
  for (const e of sys.entries) if (e.obj === obj && e.freeze) e.left = 0;
  sys.dirty.add(obj);
}

export function setCooldownRate(game, owner, k, seconds, key = null) {
  if (!owner || !(seconds > 0)) return null;
  const sys = sysOf(game);
  let c = key ? sys.cool.find((x) => x.owner === owner && x.key === key && x.alive) : null;
  if (c) { c.k = k; c.left = Math.max(c.left, seconds); }
  else { c = { owner, k, left: seconds, key, alive: true, end() { this.left = 0; } }; sys.cool.push(c); }
  sys._applyCool(owner);
  rt(game).ensure();
  return c;
}

export function timeScaleOf(obj) { return obj && typeof obj.timeScale === 'number' ? obj.timeScale : 1; }

export function touchTime(game, actor) {
  const sys = sysOf(game);
  sys.dirty.add(actor);
  rt(game).ensure();
}

export function pieceHistory(game) { return game?.pieces?.history || null; }

/** Live time entries (tests / perf). */
export function timeCount(game) { const s = rtIf(game)?.get('time'); return s ? s.entries.length : 0; }

