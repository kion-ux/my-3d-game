// ACTORS system: enemies, allies, training dummies (docs/CONTRACTS.md section 11, DESIGN "Enemies").
//
//   actors.spawn(type, pos, { team, yaw, summoner, level, elite, scale, life, instant, hpScale, damageScale }) -> Actor | null
//   actors.list   actors.clear()   actors.count(team?)   actors.update(dt)   actors.postStep(dt)   actors.stats()
//
// EXTENSION POINTS (new creature types plug in without touching this folder's files):
//   actors.registerType(name, Class)   Class extends Actor (src/actors/Actor.js):
//       static def = { ...Actor.def, name, hp, radius, height, mass, speed, ... }   (stats; see Actor.def)
//       static prepare(lib)   define sculpted chunks once: lib.define('my.chunk', gen.boulder(...), { detail, rough, ... })
//       build()               bones + chunks:  const b = this.rig.bone('chest', this.rig.root, 0, 1.2, 0);
//                             this.rig.add(b, 'my.chunk', x, y, z, rx, ry, rz, { tint, mat: MAT.STONE, moss, lag, loose, piece });
//                             this.rig.glow(b, 'fx.eye', x, y, z, color, { s, mode: GLOW.CORE });
//                             this.rig.part(bone, radius, x, y, z, 'name')  (extra limb colliders for big actors)
//       think(dt) (AI at def.thinkHz)   act(dt) (per frame)   animate(dt) (pose bones)   onDeath(source, type)
//   actors.lib        ChunkLibrary (src/actors/chunks.js: gen.boulder / slab / prism / shard / plate, sculpt())
//   actors.renderer   ChunkRenderer (two BatchedMeshes: lit sculpted chunks + additive glow; MAT.*, GLOW.*)
//   Helpers on Actor: findTarget(), steer(dx, dz, speed), canSee(c), leadPoint(), ballisticVel(), meleeHit(),
//       rig.solveLimb() + Gait (src/actors/ChunkRig.js) for planted feet, rig.shatter() / rig.detach() -> physical pieces.
//   Elite modifiers (opts.elite: burning | freezing | shocking | armored | splitting) and opts.level are handled by Actor.
// Team conventions: PvE enemies 'enemy', summons take their summoner's team, the dummy is 'dummy' (never targeted by AI).
import * as THREE from 'three';
import { ChunkLibrary, gen, flameGeometry, orbGeometry } from './chunks.js';
import { ChunkRenderer } from './ChunkRender.js';
import { Actor } from './Actor.js';
import { Golem, Guardian } from './Golem.js';
import { Brute } from './Brute.js';
import { Wisp } from './Wisp.js';
import { Archer } from './Archer.js';
import { Bomber } from './Bomber.js';
import { Knight, ShieldProp } from './Knight.js';
import { Shaman } from './Shaman.js';
import { Dummy } from './Dummy.js';
import registerBosses from './registerBosses.js';

/** Built-in creature types: [type name, class]. (colossus / rival / serpent are registered by src/actors of ACTORS-B.) */
const BUILTIN = [['golem', Golem], ['guardian', Guardian], ['brute', Brute], ['wisp', Wisp], ['archer', Archer], ['bomber', Bomber],
  ['knight', Knight], ['knight.shield', ShieldProp], ['shaman', Shaman], ['dummy', Dummy]];

const MAX_ACTORS = 72;

export class Actors {
  constructor(game) {
    this.game = game;
    this.list = [];
    this.types = new Map();
    this.lib = new ChunkLibrary();
    this.renderer = new ChunkRenderer(game, this.lib);
    this.cc = null;
    this.aiMs = 0; this._warned = new Set();
    this._dead = [];
  }

  init(scene) {
    const g = this.game, lib = this.lib;
    this.renderer.init(scene);
    this.cc = g.physics.createCharacterController(0.02);
    this._pv = new WeakMap();            // debris position object -> last-step velocity (see isShove)
    // shared glow shapes
    lib.define('fx.eye', gen.boulder(0.055, 0.024, 0.03, { n: 10, jitter: 0.04, seed: 3 }), { soft: 1, rough: 0, round: 0.8 });
    lib.define('fx.gem', gen.shard(0.2, 0.07, { seed: 5, sides: 6 }), { soft: 0.1, rough: 0.01, round: 0.1 });
    lib.defineGeometry('fx.orb', orbGeometry(1, 2), 1);
    lib.defineGeometry('fx.flame', flameGeometry(1, 0.36, 10, 8), 1);
    for (const [name, cls] of BUILTIN) this.registerType(name, cls);
    try { registerBosses(this); } catch (e) { g.reportError('actors.registerBosses', e); }   // rival, colossus, serpent
  }

  /** Register a creature class under a type name (see the header for the class contract). */
  registerType(name, cls) {
    this.types.set(name, cls);
    try { cls.prepare?.(this.lib); } catch (e) { this.game.reportError(`actors.prepare ${name}`, e); }
    return cls;
  }

  spawn(type, pos, opts = {}) {
    const cls = this.types.get(type);
    if (!cls) {
      if (!this._warned.has(type)) { this._warned.add(type); console.warn(`[actors] unknown type '${type}'`); }
      return null;
    }
    if (this.list.length >= MAX_ACTORS || !pos) return null;
    let a = null;
    try {
      a = new cls(this, type, pos, opts);
      a.init();
    } catch (e) {
      this.game.reportError(`actors.spawn ${type}`, e);
      try { a?.dispose(); } catch (e2) { /* ignore */ }
      return null;
    }
    this.list.push(a);
    return a;
  }

  /** Living actors (optionally of one team). Props (shields) are not counted. */
  count(team) {
    let n = 0;
    for (const a of this.list) if (a.alive && !a.isProp && (team === undefined || a.team === team)) n++;
    return n;
  }

  clear() {
    for (const a of this.list) { try { a.dispose(); } catch (e) { this.game.reportError('actors.clear', e); } }
    this.list.length = 0;
  }

  update(dt) {
    const t0 = performance.now(), list = this.list, g = this.game;
    for (let i = 0; i < list.length; i++) {
      const a = list[i];
      try {
        if (a.alive) a.update(dt);
        else if (a.updateDead(dt)) this._dead.push(a);
      } catch (e) {
        g.reportError(`actor ${a.type}`, e);
        this._dead.push(a);
      }
    }
    if (this._dead.length) {
      for (const a of this._dead) {
        const i = list.indexOf(a);
        if (i >= 0) list.splice(i, 1);
        try { a.dispose(); } catch (e) { g.reportError('actors.dispose', e); }
      }
      this._dead.length = 0;
    }
    this.renderer.update(dt);
    this.aiMs += (performance.now() - t0 - this.aiMs) * 0.1;
  }

  postStep(dt) {
    const list = this.list;
    for (let i = 0; i < list.length; i++) { const a = list[i]; if (a.alive) a.postStep(dt); }
    if (list.length) this._trackPieces(dt);
  }

  // ---- debris bookkeeping -------------------------------------------------------------------------------------
  // Actors are kinematic: walking into (or stepping on) resting rubble produces huge contact impulses, which the
  // debris system reports as 'impact' damage. Only debris that was really flying may hurt an actor, so the system
  // remembers every dynamic piece's velocity of the previous step (keyed by the piece's position object, which is
  // exactly what arrives as `point` of such a hit).
  trackPiece(piece, vel) {
    const q = piece && piece.position;
    if (q) this._pv.set(q, { x: q.x, y: q.y, z: q.z, vx: vel ? vel.x : 0, vy: vel ? vel.y : 0, vz: vel ? vel.z : 0 });
  }

  _trackPieces(dt) {
    const dyn = this.game.pieces && this.game.pieces.dyn;
    if (!Array.isArray(dyn) || !(dt > 0)) return;
    const pv = this._pv, inv = 1 / dt;
    for (let i = 0; i < dyn.length; i++) {
      const q = dyn[i].position, r = pv.get(q);
      if (!r) { pv.set(q, { x: q.x, y: q.y, z: q.z, vx: NaN, vy: 0, vz: 0 }); continue; }
      r.vx = (q.x - r.x) * inv; r.vy = (q.y - r.y) * inv; r.vz = (q.z - r.z) * inv;
      r.x = q.x; r.y = q.y; r.z = q.z;
    }
  }

  /**
   * True when an 'impact' hit whose `point` is a debris piece's position was only the actor bumping into, standing
   * on or squeezing slow debris (or a fragment that broke off under it): a real hit needs a piece that was flying
   * (>= 2.2 m/s) and closing in on the actor. Unknown points (melee, projectiles, same-frame fragments) -> false.
   */
  isShove(point, actor) {
    const r = this._pv.get(point);
    if (!r) return false;
    if (r.vx !== r.vx) return true;                          // seen once, velocity unknown: a fresh fragment under the actor
    if (Math.hypot(r.vx, r.vy, r.vz) < 2.2) return true;
    const v = actor.velocity, c = actor.center;
    const dx = c.x - r.x, dy = c.y - r.y, dz = c.z - r.z, d = Math.hypot(dx, dy, dz) || 1;
    const closing = ((r.vx - v.x) * dx + (r.vy - v.y) * dy + (r.vz - v.z) * dz) / d;
    return closing < Math.max(2.5, Math.hypot(v.x, v.z) + 1);
  }

  stats() { return { actors: this.list.length, alive: this.count(), ms: this.aiMs, ...this.renderer.stats() }; }
}

export { Actor, THREE };
