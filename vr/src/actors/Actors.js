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
import { Wolf } from './Wolf.js';
import { Drake } from './Drake.js';
import { SpiritKnight } from './SpiritKnight.js';
import registerBosses from './registerBosses.js';

/** Built-in creature types: [type name, class]. (colossus / rival / serpent are registered by src/actors of ACTORS-B.) */
const BUILTIN = [['golem', Golem], ['guardian', Guardian], ['brute', Brute], ['wisp', Wisp], ['archer', Archer], ['bomber', Bomber],
  ['knight', Knight], ['knight.shield', ShieldProp], ['shaman', Shaman], ['dummy', Dummy],
  ['wolf', Wolf], ['drake', Drake], ['spirit_knight', SpiritKnight]];

const MAX_ACTORS = 72;
// debris that keeps its sculpted chunk look (see adoptChunk)
const GHOST_MAX = 360;          // chunk instances lent to debris at most (oldest go back to plain hulls first)
const GHOST_RESERVE = 200;      // stone instances always kept free for new actors
const GHOST_COOL = 1.6;         // s: crack glow of torn-off chunks cools down over this time
const GHOST_FAR2 = 22 * 22;     // m^2: after GHOST_OLD s, debris this far from the eye goes back to a plain hull
const GHOST_OLD = 30;
const _gv = new THREE.Vector3(), _gs = new THREE.Vector3(), _gm = new THREE.Matrix4();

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
    this.ghosts = []; this._ghostOf = new Map();
  }

  init(scene) {
    const g = this.game, lib = this.lib;
    this.renderer.init(scene);
    this.renderer.onStarve = () => this._evictGhost();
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
    for (const e of this.ghosts) this._dropGhost(e);
    this.ghosts.length = 0;
  }

  /**
   * Remove one actor at once (sandbox undo / remove): no death effects, no 'kill' event, its body and chunk
   * instances are freed. Props riding on it (the knight's shield) go with it. a.removed = true afterwards.
   * Returns false when the actor is not in the list.
   */
  remove(a) {
    const list = this.list, i = list.indexOf(a);
    if (i < 0) return false;
    list.splice(i, 1);
    a.removed = true;
    try { a.dispose(); } catch (e) { this.game.reportError('actors.remove', e); }
    for (let k = list.length - 1; k >= 0; k--) {
      const p = list[k];
      if (p.host !== a) continue;
      list.splice(k, 1);
      p.removed = true;
      try { p.dispose(); } catch (e) { this.game.reportError('actors.remove prop', e); }
    }
    return true;
  }

  /** Capacity left: actor slots (MAX_ACTORS) and free sculpted-chunk instances (stone pool minus the reserve). */
  budget() {
    const nf = this.renderer?.nFree;
    const chunks = nf ? nf[0] : 0;
    return { count: this.list.length, max: MAX_ACTORS, free: MAX_ACTORS - this.list.length, chunkFree: chunks, chunkReserve: GHOST_RESERVE };
  }
  get maxActors() { return MAX_ACTORS; }

  update(dt) {
    const t0 = performance.now(), list = this.list, g = this.game;
    for (let i = 0; i < list.length; i++) {
      const a = list[i];
      try {
        if (a.alive) { const k = a.timeScale; if (k === 1 || k === undefined) a.update(dt); else if (k > 0) a.update(dt * k); }   // k: spell time scale (timefx.js), 0 = frozen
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
    if (this.ghosts.length) this._updateGhosts(dt);
  }

  // ---- debris that keeps the chunk's look ---------------------------------------------------------------------
  // A detached chunk becomes a physical piece (pieces.spawnConvex with the chunk's hull), but the piece renderer only
  // knows flat hulls of <= 24 points with a generic pattern. So the chunk's own sculpted instance (moss, wood grain,
  // cracks, char) is lent to the piece: it follows the piece's body every step (after pieces.postStep), the piece's
  // hull is drawn at ~zero size (piece.vis), and the crack glow cools down instead of vanishing. The instance goes
  // back to the pool (and the hull comes back) when the piece is removed, fades out, is sliced / shattered, under
  // pool pressure, or when old debris lies far away.
  /** Called by ChunkRig.detach for a stone chunk that just became `p`. True = the instance now follows the piece. */
  adoptChunk(p, c, sc, rig) {
    const r = this.renderer, sh = p.shape;
    if (!sh || c.inst < 0 || !(p.rb >= 0) || r.nFree[0] < GHOST_RESERVE) return false;
    if (this.ghosts.length >= GHOST_MAX) this._evictGhost();
    const k = c.glow * rig.glowLevel;
    const e = {
      p, inst: c.inst, sc, ox: sh.ox, oy: sh.oy, oz: sh.oz, t: 0, key: -1, dead: false, cool: 0,
      a0: c.mat + 8 * Math.round(c.moss * 3), char0: Math.round(Math.min(1, rig.char) * 7), tint: c.tint, seed: c.seed,
      gr: rig.glowColor.r * k, gg: rig.glowColor.g * k, gb: rig.glowColor.b * k, px: NaN, py: 0, pz: 0, qx: 0, qy: 0, qz: 0, qw: 0, k: 1,
    };
    e.cool = e.gr + e.gg + e.gb > 0.003 ? 1 : 0;
    this.ghosts.push(e); this._ghostOf.set(p, e);
    p.vis = 0.001;                                             // hide the hull (it keeps colliding as before)
    p.lent = true; p.lentFade = 1;                             // a fade-out shrinks the lent instance, not the hull
    this.game.pieces?.renderer?.setMatrix?.(p);
    this._ghostPose(e); this._ghostColor(e);
    return true;
  }

  /** Give a piece's chunk instance back (the piece keeps living with its plain hull). */
  releaseChunk(p) { const e = this._ghostOf.get(p); if (e) this._dropGhost(e); }

  _ghostPose(e) {
    const p = e.p, q = p.quaternion, x = p.position, k = p.fading ? p.lentFade : 1;
    if (x.x === e.px && x.y === e.py && x.z === e.pz && q.x === e.qx && q.y === e.qy && q.z === e.qz && q.w === e.qw && k === e.k) return;
    e.px = x.x; e.py = x.y; e.pz = x.z; e.qx = q.x; e.qy = q.y; e.qz = q.z; e.qw = q.w; e.k = k;
    _gv.set(e.ox, e.oy, e.oz).applyQuaternion(q).multiplyScalar(k);   // the piece's origin is the hull centroid
    _gv.subVectors(x, _gv);
    const s = e.sc * k;
    this.renderer.setMatrix(0, e.inst, _gm.compose(_gv, q, _gs.set(s, s, s)));
  }

  _ghostColor(e) {
    const p = e.p;
    const ch = Math.max(e.char0, Math.round(Math.min(1, p.char || 0) * 7)), fr = Math.round(Math.min(1, p.frozen || 0) * 7);
    const wb = (p.wet || 0) > 0.5 ? 1 : (p.burning || 0) > 0 ? 2 : 0;
    const key = ch * 64 + fr * 4 + wb;
    if (key === e.key) return;
    e.key = key;
    this.renderer.setColor(0, e.inst, e.tint.r, e.tint.g, e.tint.b, e.a0 + 32 * fr + 256 * ch + 2048 * wb);
  }

  _dropGhost(e) {
    if (e.dead) return;
    e.dead = true;
    this._ghostOf.delete(e.p);
    this.renderer.setGlow(e.inst, 0, 0, 0, e.seed);
    this.renderer.release(0, e.inst);
    const p = e.p;
    p.lent = false;
    if (p.alive && p.rb >= 0) { p.vis = p.fading ? p.lentFade : 1; this.game.pieces?.renderer?.setMatrix?.(p); }
    e.p = null;
  }

  /** Oldest debris goes back to a plain hull (pool pressure / cap). */
  _evictGhost() {
    for (const e of this.ghosts) if (!e.dead) { this._dropGhost(e); return true; }
    return false;
  }

  _updateGhosts(dt) {
    const gs = this.ghosts, r = this.renderer, eye = this.game.rig?.head;
    let w = 0;
    for (let i = 0; i < gs.length; i++) {
      const e = gs[i];
      if (!e.dead) {
        const p = e.p;
        e.t += dt;
        if (!p.alive || !(p.rb >= 0) || p.vis !== 0.001) this._dropGhost(e);
        else if (e.t > GHOST_OLD && eye && p.position.distanceToSquared(eye) > GHOST_FAR2) this._dropGhost(e);
        else {
          this._ghostPose(e);
          this._ghostColor(e);
          if (e.cool) {
            const k = e.t < GHOST_COOL ? (1 - e.t / GHOST_COOL) ** 2 : 0;
            r.setGlow(e.inst, e.gr * k, e.gg * k, e.gb * k, e.seed);
            if (k === 0) e.cool = 0;
          }
        }
      }
      if (!e.dead) gs[w++] = e;
    }
    gs.length = w;
    while (r.nFree[0] < GHOST_RESERVE && this._evictGhost()) { /* free instances for new actors */ }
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
