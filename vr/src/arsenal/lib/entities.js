// Spawned arsenal things (zones, runes, turrets, returning blades, cords, walls of pieces...) with a lifetime,
// per-key and global caps (oldest evicted first) and guaranteed cleanup. Owned by the Arsenal
// (game.arsenal.entities), ticked once per frame by the arsenal ticker (game time: pauses, slow motion).
//
// entities.spawn(ctx, spec) -> entity      (ctx: HandCtx or fxCtx; spawn INSIDE def.execute so every peer has it)
//   spec: key (cap group, default def.id), cap (per key+owner, default 8), life (s, default 10; Infinity allowed
//         but then YOU must kill it), pos (Vector3|[x,y,z], copied), data (object),
//         update(e, dt) -> false to end it, end(e, reason) cleanup (reason 'expired'|'killed'|'evicted'|'clear'|'error')
//   entity: { key, def, owner, ctx (fxCtx: authority-aware kit ctx), age, life, alive, pos, data, kill(reason) }
// entities.count(key?, owner?)  entities.find(key, owner?) -> first live entity  entities.clear(key?, owner?)
// GLOBAL cap 48 live entities; spawning beyond a cap ends the OLDEST one of that group with reason 'evicted'.
import * as THREE from 'three';
import { fxCtx } from './core.js';

export const GLOBAL_CAP = 48;

class Entity {
  constructor(sys, ctx, spec) {
    this.sys = sys;
    this.ctx = fxCtx(ctx);
    this.def = ctx.def; this.owner = ctx.owner;
    this.key = spec.key || ctx.def?.id || 'entity';
    this.spec = spec;
    this.age = 0; this.life = spec.life ?? 10; this.alive = true;
    this.pos = new THREE.Vector3();
    if (spec.pos) { if (Array.isArray(spec.pos)) this.pos.fromArray(spec.pos); else this.pos.copy(spec.pos); }
    this.data = spec.data || {};
  }
  kill(reason = 'killed') { this.sys._end(this, reason); }
}

export class Entities {
  constructor(game) { this.game = game; this.list = []; }
  get size() { return this.list.length; }

  spawn(ctx, spec = {}) {
    const e = new Entity(this, ctx, spec);
    const cap = spec.cap ?? 8;
    // per key+owner cap (oldest first)
    let n = 0, oldest = null;
    for (const x of this.list) if (x.key === e.key && x.owner === e.owner) { n++; if (!oldest || x.age > oldest.age) oldest = x; }
    if (n >= cap && oldest) this._end(oldest, 'evicted');
    if (this.list.length >= GLOBAL_CAP) {
      let o = this.list[0]; for (const x of this.list) if (x.age > o.age) o = x;
      this._end(o, 'evicted');
    }
    this.list.push(e);
    return e;
  }
  count(key = null, owner = null) {
    let n = 0;
    for (const x of this.list) if ((!key || x.key === key) && (!owner || x.owner === owner)) n++;
    return n;
  }
  find(key, owner = null) { for (const x of this.list) if (x.key === key && (!owner || x.owner === owner)) return x; return null; }
  clear(key = null, owner = null) { for (const x of this.list.slice()) if ((!key || x.key === key) && (!owner || x.owner === owner)) this._end(x, 'clear'); }

  _end(e, reason) {
    if (!e.alive) return;
    e.alive = false;
    const i = this.list.indexOf(e); if (i >= 0) this.list.splice(i, 1);
    try { e.spec.end?.(e, reason); } catch (err) { this.game.reportError(`arsenal entity ${e.key}.end`, err); }
  }

  update(dt) {
    for (let i = this.list.length - 1; i >= 0; i--) {
      const e = this.list[i];
      if (!e || !e.alive) continue;
      e.age += dt;
      if (e.age >= e.life) { this._end(e, 'expired'); continue; }
      let keep = true;
      try { keep = e.spec.update ? e.spec.update(e, dt) !== false : true; } catch (err) { this.game.reportError(`arsenal entity ${e.key}`, err); this._end(e, 'error'); continue; }
      if (!keep) this._end(e, 'killed');
    }
  }
}
