// Timed status / buff system (owned by the Arsenal: game.arsenal.buffs). Buffs are ticked once per frame from
// the arsenal ticker (inside spells.update, AFTER player.update), so `motion` modifiers written here are consumed
// by the next player.update — exactly the "write every frame" rule of the Player motion API. Nothing leaks:
// a buff that ends simply stops writing. Death, respawn, mode change and arsenal.clear() end every buff.
//
// buffs.add(owner, id, opts) -> buff        (id: usually the def id; one buff per owner+id)
//   opts: duration (s, Infinity = until removed)  stack: 'refresh' (default) | 'extend' | 'replace'
//         motion: { speedScale, jumpScale, airControl (multiplied), gravityScale, maxFall (min), airJumps (max), noFallDamage (or) }
//         damageScale (incoming damage multiplier, 0.45 = takes 45 %), damageTypes: { fire: 0, fall: 0, ... }
//         regen (hp/s)  manaRegen (mana/s)  clear: ['burn','frozen','shock','wet'] (zeroed every frame)
//         tick(buff, dt)  interval + onInterval(buff)  onEnd(buff, reason)  (reason: 'expired'|'removed'|'clear'|'death'|'replaced')
//         color (css: orbiting motes around the owner; null = no indicator)  data (free object)
//   buff: { owner, id, t (elapsed), left (remaining), duration, data, opts, alive, end(reason) }
// buffs.get(owner, id) / has(owner, id) / remove(owner, id) / clear(owner?) / list / count
// Damage modifiers use owner.damageScale / owner.damageTypeScale when the Combatant supports them (see the
// REQUESTS TO LEAD in the arsenal report); until then they are applied as an immediate refund on 'damage'.
import * as THREE from 'three';

const _c = new THREE.Color();
const MOTION_DEFAULTS = { gravityScale: 1, maxFall: 40, speedScale: 1, jumpScale: 1, airControl: 1, airJumps: 0, noFallDamage: false };

class Buff {
  constructor(sys, owner, id, opts) {
    this.sys = sys; this.owner = owner; this.id = id; this.opts = opts; this.data = opts.data || {};
    this.duration = opts.duration ?? 5; this.left = this.duration; this.t = 0; this.alive = true;
    this._iv = opts.interval || 0; this._ivT = this._iv;
    this.color = opts.color ? new THREE.Color(opts.color) : null;
  }
  /** End this buff now. */
  end(reason = 'removed') { this.sys._end(this, reason); }
}

export class Buffs {
  constructor(game) {
    this.game = game;
    this.list = [];
    this._scaleOwners = new Set();        // owners we wrote damageScale on (reset to 1 when no buff remains)
    this._refund = new Map();             // owner -> {scale, types} fallback refund factors
    this._pool = new WeakMap();           // owner -> reusable {scale, types, typesObj} record
    this._listening = false;
  }
  get count() { return this.list.length; }

  _listen() {
    if (this._listening) return;
    this._listening = true;
    this.game.events?.on?.('damage', (e) => {
      if (!e || !e.target || !this._refund.size) return;
      const r = this._refund.get(e.target);
      if (!r || e.target.damageScale !== undefined) return;            // native support: nothing to refund
      let k = r.scale;
      if (r.types && r.types[e.type] !== undefined) k *= r.types[e.type];
      if (k < 1 && e.amount > 0 && e.target.alive) {
        const back = e.amount * (1 - Math.max(0, k));
        if (typeof e.target.heal === 'function') e.target.heal(back); else e.target.hp = Math.min(e.target.maxHp ?? 1e9, e.target.hp + back);
      }
    });
  }

  add(owner, id, opts = {}) {
    if (!owner) return null;
    this._listen();
    const old = this.get(owner, id);
    if (old) {
      const mode = opts.stack || 'refresh';
      if (mode === 'extend') { old.left += opts.duration ?? 5; old.duration = Math.max(old.duration, old.left); return old; }
      if (mode === 'refresh') { old.left = Math.max(old.left, opts.duration ?? 5); old.duration = Math.max(old.duration, old.left); return old; }
      this._end(old, 'replaced');
    }
    const b = new Buff(this, owner, id, opts);
    this.list.push(b);
    return b;
  }
  get(owner, id) { for (const b of this.list) if (b.owner === owner && b.id === id && b.alive) return b; return null; }
  has(owner, id) { return !!this.get(owner, id); }
  remove(owner, id, reason = 'removed') { const b = this.get(owner, id); if (b) this._end(b, reason); return !!b; }
  /** End every buff (of one owner, or all). */
  clear(owner = null, reason = 'clear') {
    for (const b of this.list.slice()) if (!owner || b.owner === owner) this._end(b, reason);
    if (!owner) this._resetScales();
  }
  _end(b, reason) {
    if (!b.alive) return;
    b.alive = false;
    const i = this.list.indexOf(b); if (i >= 0) this.list.splice(i, 1);
    try { b.opts.onEnd?.(b, reason); } catch (e) { this.game.reportError(`buff ${b.id}.onEnd`, e); }
  }
  _resetScales() {
    for (const o of this._scaleOwners) { if ('damageScale' in o) o.damageScale = 1; if (o.damageTypeScale) o.damageTypeScale = null; }
    this._scaleOwners.clear(); this._refund.clear();
  }

  /** Per-frame tick (called by the arsenal ticker). */
  update(dt) {
    if (!this.list.length) { if (this._scaleOwners.size || this._refund.size) this._resetScales(); return; }
    const g = this.game;
    // 1) timers + custom ticks
    for (let i = this.list.length - 1; i >= 0; i--) {
      const b = this.list[i];
      if (!b.alive) continue;
      if (b.owner.alive === false) { this._end(b, 'death'); continue; }
      b.t += dt; b.left -= dt;
      const o = b.opts;
      try {
        if (o.tick) o.tick(b, dt);
        if (b._iv > 0 && o.onInterval) { b._ivT -= dt; if (b._ivT <= 0) { b._ivT += b._iv; o.onInterval(b); } }
      } catch (e) { g.reportError(`buff ${b.id}`, e); }
      if (b.alive && b.left <= 0) this._end(b, 'expired');
    }
    // 2) aggregate per owner (lists are tiny: a handful of buffs)
    this._refund.clear();
    for (const b of this.list) {
      const o = b.opts, owner = b.owner;
      if (o.motion && owner.motion) {
        const m = owner.motion, M = o.motion;
        if (M.speedScale !== undefined) m.speedScale *= M.speedScale;
        if (M.jumpScale !== undefined) m.jumpScale *= M.jumpScale;
        if (M.airControl !== undefined) m.airControl *= M.airControl;
        if (M.gravityScale !== undefined) m.gravityScale = Math.min(m.gravityScale ?? MOTION_DEFAULTS.gravityScale, M.gravityScale);
        if (M.maxFall !== undefined) m.maxFall = Math.min(m.maxFall ?? MOTION_DEFAULTS.maxFall, M.maxFall);
        if (M.airJumps !== undefined) m.airJumps = Math.max(m.airJumps ?? 0, M.airJumps);
        if (M.noFallDamage) m.noFallDamage = true;
      }
      if (o.regen && owner.alive) {
        if (typeof owner.heal === 'function') owner.heal(o.regen * dt); else if (owner.hp !== undefined) owner.hp = Math.min(owner.maxHp ?? owner.hp, owner.hp + o.regen * dt);
      }
      if (o.manaRegen && owner.mana !== undefined) owner.mana = Math.min(owner.maxMana ?? 100, owner.mana + o.manaRegen * dt);
      if (o.clear && owner.status) for (const k of o.clear) if (owner.status[k]) owner.status[k] = 0;
      if (o.damageScale !== undefined || o.damageTypes) {
        let r = this._refund.get(owner);
        if (!r) {
          // pooled record per owner (no per-frame allocation): zeroed when first touched this frame
          r = this._pool.get(owner);
          if (!r) { r = { scale: 1, types: null, typesObj: {} }; this._pool.set(owner, r); }
          r.scale = 1; r.types = null;
          this._refund.set(owner, r);
        }
        if (o.damageScale !== undefined) r.scale *= o.damageScale;
        if (o.damageTypes) {
          if (!r.types) { r.types = r.typesObj; for (const k in r.types) r.types[k] = undefined; }
          for (const k in o.damageTypes) r.types[k] = (r.types[k] ?? 1) * o.damageTypes[k];
        }
      }
      if (b.color && owner.alive) this._indicator(b, owner);
    }
    // 3) native damage modifiers (Combatant.damageScale / damageTypeScale) when supported
    for (const o of this._scaleOwners) if (!this._refund.has(o)) { if ('damageScale' in o) o.damageScale = 1; if (o.damageTypeScale) o.damageTypeScale = null; }
    this._scaleOwners.clear();
    for (const [owner, r] of this._refund) {
      if (owner.damageScale === undefined) continue;                 // fallback: refund on 'damage'
      owner.damageScale = r.scale; owner.damageTypeScale = r.types;
      this._scaleOwners.add(owner);
    }
  }

  /** Two small motes orbiting the owner's waist (visible when looking down; never in front of the eyes). */
  _indicator(b, owner) {
    const fx = this.game.spells?.fx; if (!fx) return;
    const t = this.game.time.real, p = owner.position, c = b.color;
    const fade = Math.min(1, b.left / 1.5, b.t / 0.3);
    const idx = this.list.indexOf(b);
    for (let k = 0; k < 2; k++) {
      const a = t * 1.7 + k * Math.PI + idx * 1.1;
      const r = (owner.radius || 0.35) + 0.25;
      fx.glows.add(p.x + Math.cos(a) * r, p.y + 0.85 + 0.08 * Math.sin(t * 3 + k + idx), p.z + Math.sin(a) * r, 0.035, c.r, c.g, c.b, 0.85 * fade, 0.6);
    }
  }
}
