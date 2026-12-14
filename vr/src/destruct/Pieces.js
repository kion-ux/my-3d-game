// Destructible world: every breakable thing (houses, towers, trees, ice sheets, boulders, enemy blocks) is a
// "piece" = one convex body (box or convex hull) with its own Rapier body, rendered through PieceRenderer.
//
//  - Static pieces are FIXED bodies (free while idle). They are knocked loose (setBodyType Dynamic) by impulses,
//    impacts, damage or loss of support - budgeted per frame, nearest-to-cause first.
//  - Structures: pieces registered with createStructure/finalizeStructure get a support graph (face contacts
//    between pieces + ground contacts). When a static piece leaves, connectivity is re-run (BFS from grounded
//    pieces) and everything unsupported is released bottom-up over a few frames, so collapses look natural.
//  - Slicing (rift / blades): convex plane cuts with lighter cut faces, sliver rejection, support-aware halves.
//  - Shattering, burning / charring / burn-out, frost + brittleness, ice melting, gravity-well pull,
//    impact damage to combatants (credited to piece.thrower), impact sounds / particles (rate limited).
//  - Caps: quality.maxDynamicPieces awake debris; long-sleeping big debris settles into static rubble,
//    the rest is evicted (shrink-out) oldest / smallest / farthest first.
// See docs/CONTRACTS.md section 7 for the public API.
import * as THREE from 'three';
import { RAPIER } from '../physics/Physics.js';
import { COLLIDE, GROUP, WORLD, groups } from '../core/config.js';
import { clamp, clamp01 } from '../core/math.js';
import { makeMaterials } from './materials.js';
import * as CV from './Convex.js';
import { PieceRenderer } from './PieceRenderer.js';
import { PieceHistory } from './PieceHistory.js';

// ------------------------------------------------------------------ tunables
const TUNE = {
  convBudget: 50,          // static -> dynamic conversions per frame
  sliceBudget: 40,         // piece cuts per frame (quest: 24)
  sliceMs: 4,              // ms of slicing per frame (quest: 3): blade spam can never stall a frame
  supportGap: 0.045,       // m: max gap for two pieces to count as touching
  minContactArea: 0.003,   // m^2: smaller contacts (edges / corners) do not support
  groundTol: 0.15,         // m: bottom this close to terrain = grounded
  rootDepth: 0.08,         // m: a rooted piece (opts.rooted) whose bottom sits this deep in the soil is held by it
  rootHold: 6,             // rooted: x contact strength (debris hits never knock it loose, they only dent it)
  rootBlast: 3,            // rooted: x blast threshold (only a strong blast uproots it)
  refMass: 220,            // kg: material strength / refMass = Δv (m/s) that knocks a ~400 kg piece loose
  maxDv: 28,               // m/s: clamp of velocity change from one impulse
  maxSpin: 18,             // rad/s
  rubbleAfter: 3.0,        // s asleep before big debris settles into static rubble
  rubbleMinVolume: 0.02,   // m^3
  smallVolume: 0.004,      // m^3: tiny fragments use the cosmetic collision group
  fadeTime: 0.3,           // s shrink-out when evicted
  fxPerFrame: 6,           // impact sounds / particles per frame
  burnCap: 140,            // simultaneously burning pieces (quest: 90)
  collapseDelay: 0.035,    // s per metre of height (bottom-up staggered release)
  shatterBudget: 8,        // contact / damage driven shatters per frame (quest/low: 4); the rest are deferred
  rubbleReserve: 0.25,     // fraction of static convex slots kept free for cut halves (rubble stops settling there)
};
const UP = new THREE.Vector3(0, 1, 0);
const PICK_GROUPS = groups(0xffff, GROUP.TERRAIN | GROUP.STATIC | GROUP.DEBRIS | GROUP.SMALL);
const GRID = 2;            // m: static spatial hash cell
const gkey = (ix, iz) => (ix + 4096) * 8192 + (iz + 4096);

// module temporaries (no per-frame allocations in hot paths)
const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _v3 = new THREE.Vector3();
const _imp = new THREE.Vector3(), _q = new THREE.Quaternion();
const _lv = { x: 0, y: 0, z: 0 }, _av = { x: 0, y: 0, z: 0 }, _rv = { x: 0, y: 0, z: 0 };
const _lv0 = { x: 0, y: 0, z: 0 };   // zero velocity (setTimeFreeze)
const _PA = new Float64Array(CV.MAX_POINTS * 3 * 2), _PB = new Float64Array(CV.MAX_POINTS * 3 * 2);
const _AX = new Float64Array(256 * 3);
const _off = [0, 0, 0];

/** Rotate (x,y,z) by quaternion q, write into out[o..o+2]. */
function rotInto(q, x, y, z, out, o) {
  const qx = q.x, qy = q.y, qz = q.z, qw = q.w;
  const tx = 2 * (qy * z - qz * y), ty = 2 * (qz * x - qx * z), tz = 2 * (qx * y - qy * x);
  out[o] = x + qw * tx + (qy * tz - qz * ty);
  out[o + 1] = y + qw * ty + (qz * tx - qx * tz);
  out[o + 2] = z + qw * tz + (qx * ty - qy * tx);
}

class Piece {
  constructor(sys, id) {
    this.sys = sys;
    this.id = id;
    this.kind = 'piece';
    this.alive = true;
    this.material = null;
    this.static = true;
    this.body = null;
    this.collider = null;
    this.structure = null;
    this.hp = 1; this.maxHp = 1;
    this.mass = 1; this.volume = 0;
    this.size = null;               // Vector3 full extents (boxes only)
    this.radius = 0.5;
    this.position = new THREE.Vector3();
    this.quaternion = new THREE.Quaternion();
    this.heat = 0; this.burning = 0; this.frozen = 0; this.char = 0; this.wet = 0;
    this.thrower = null; this.heldBy = null; this.combatant = null;
    this.shapeKind = 'box'; this.shape = null;
    this.pat = 0;                   // procedural surface pattern id (the material's, unless the spawner overrides it)
    this.color = new THREE.Color();
    this.rb = -1; this.ri = -1; this.rs = -1; this.vis = 1;
    // support graph (static pieces)
    this.links = []; this.grounded = false; this.gref = 0; this.anchors = null; this.dependents = null;
    this.rooted = false;            // set in the soil (a trunk's foot, see TUNE.rootDepth): held by the ground itself
    this.embed = 0;                 // m: how deep its bottom reaches below the terrain (static, see _computeGround)
    this.aabb = new Float32Array(6);
    this.gx0 = 0; this.gz0 = 0; this.gx1 = -1; this.gz1 = -1;
    // bookkeeping
    this.listIndex = -1; this.dynIndex = -1;
    this.bornAt = 0; this.sleepT = 0; this.fade = 0; this.fading = false; this.lent = false; this.lentFade = 1; this.queued = false; this.small = false; this.rubble = false;
    this.breakEmitted = false; this.pendingBreak = false;
    this.lastImpactT = -9; this.lastImpact = 0; this.lastHitT = -9; this.lastHitTarget = null;
    this.qstamp = 0; this.bstamp = 0; this.cutStamp = 0; this.madeStamp = 0; this.madeSide = 0;
    this.supportA = 0; this.colorQueued = false; this._sd = 0;
    this.colorT = 0; this.spreadT = 0; this.frostQ = 0; this.charQ = 0;
  }
  /** Physics callback (after the step): queue for processing in postStep. */
  onContactForce(impulse, other) { if (this.alive && !this.static) this.sys._onContact(this, impulse, other); }
}

// ---- practice targets (試し斬り, sandbox SB10): pieces tagged piece.tame (target), cutRadius, cutLock, tameAx (unit
// axis of the cut body, world). A small cut (radius < 0.65 m: melee blades) only slices a tagged piece whose axis line
// passes within `radius` of the hit point, so one cut slices the touched target only. 'piece:cut' is emitted for tagged
// pieces only (untagged cuts do no extra work); payload = ONE reused object { piece, tame, plane, a, b, owner }
// (a = positive-side half or null, b = negative-side half or null).
const PIECE_CUT = { piece: null, tame: null, plane: null, a: null, b: null, owner: null };
function emitPieceCut(game, piece, tame, plane, a, b, owner) {
  const e = PIECE_CUT;
  e.piece = piece; e.tame = tame; e.plane = plane; e.a = a; e.b = b; e.owner = owner ?? null;
  game.events?.emit?.('piece:cut', e);
  e.piece = e.tame = e.plane = e.a = e.b = e.owner = null;
}
function tameAway(p, c, r) {
  const P = p.position, A = p.tameAx;
  const dx = c.x - P.x, dy = c.y - P.y, dz = c.z - P.z;
  if (!A || !p.static) return false;                 // loose halves: the normal sphere test only
  const k = dx * A.x + dy * A.y + dz * A.z;
  const ex = dx - k * A.x, ey = dy - k * A.y, ez = dz - k * A.z;
  return ex * ex + ey * ey + ez * ez > r * r;
}

export class Pieces {
  constructor(game) {
    this.game = game;
    this.materials = makeMaterials();
    this.list = [];
    this.dyn = [];
    this.burning = new Set();
    this.structures = new Set();
    this.renderer = new PieceRenderer(game);
    this.history = new PieceHistory();   // pose ring of recently collapsed pieces (rewind spells; lazy buffer)
    this._warm = new Set();
    this._frosty = new Set();
    this._grid = new Map();
    this._nextId = 0;
    this._nextStruct = 0;
    this._qstamp = 1; this._bstamp = 1; this._cutStamp = 1;
    this._queue = []; this._queuePool = []; this._queueDirty = false;
    this._pendingCuts = [];
    this._silent = false;            // pre-warm: no events / effects
    this._dirtyStructs = new Set();
    this._budget = TUNE.convBudget;
    this._sliceBudget = TUNE.sliceBudget;
    this._sliceMs = TUNE.sliceMs;
    this._fxLeft = TUNE.fxPerFrame;
    this._fading = 0;
    this._shatterBudget = TUNE.shatterBudget;
    this._pendingBreaks = [];       // { p, pt, e } deferred over-budget breaks (pooled)
    this._breakPool = [];
    this._rubble = new Set();       // static rubble in settle order (oldest first): evicted when the static batch is full
    this._gatherStack = [];        // reusable result arrays for nested gathers
    this._gatherDepth = 0;
    const CMAX = 512;
    this._cP = new Array(CMAX).fill(null); this._cO = new Array(CMAX).fill(null); this._cI = new Float32Array(CMAX); this._cN = 0;
    this._colorDirty = [];
    this._warned = {};
    this._queueSort = (a, b) => (a.t - b.t) || (a.key - b.key);
  }

  init(scene) {
    const g = this.game, q = g.quality || {};
    const name = g.qualityName;
    this.maxDynamic = q.maxDynamicPieces || 220;
    this.hq = name === 'high';
    if (name !== 'high') { TUNE.sliceBudget = name === 'low' ? 16 : 24; TUNE.sliceMs = name === 'low' ? 2 : 3; TUNE.burnCap = name === 'low' ? 60 : 90; TUNE.shatterBudget = 4; }
    this._sliceBudget = TUNE.sliceBudget; this._sliceMs = TUNE.sliceMs;
    const staticSlots = name === 'high' ? 1024 : name === 'low' ? 512 : 768;
    this._rubbleReserve = Math.round(staticSlots * TUNE.rubbleReserve);
    this.renderer.init(scene, {
      staticInstances: name === 'low' ? 3072 : 4096,
      staticSlots,
      dynamicInstances: this.maxDynamic + 160,
      dynamicSlots: q.maxDebrisSlots || 340,
    });
    g.terrain?.onChange?.((x0, z0, x1, z1) => this._onTerrainChange(x0, z0, x1, z1));
    this._prewarm();
  }

  /** Run the slice / spawn / contact / shatter paths once far below the world so the first real cut is warm. */
  _prewarm() {
    if (!this.game.physics?.world) return;
    this._silent = true;
    try {
      const pos = new THREE.Vector3(0, -900, 0), size = new THREE.Vector3(0.8, 0.6, 0.5);
      const st = this.createStructure('prewarm');
      for (let k = 0; k < 3; k++) {
        const a = this.spawnBox({ pos, size, material: 'stone', structure: st });
        const b = this.spawnBox({ pos: _v.set(0.8, -900, 0), size, material: 'stone', structure: st });
        this.finalizeStructure(st);
        const plane = new THREE.Plane().setFromNormalAndCoplanarPoint(_v2.set(0.6, 1, 0.2).normalize(), pos);
        this.slice(plane, pos, 2);
        for (const p of this.list.slice()) if (p.alive && p.position.y < -800 && p.shapeKind === 'hull' && p.volume > 0.02) { this.shatter(p, null, 50); break; }
        for (const p of this.list.slice()) if (p.position.y < -800) this._destroy(p);
        if (a) this._destroy(a); if (b) this._destroy(b);
      }
      this.structures.delete(st);
      this._dirtyStructs.clear();
      this._pendingCuts.length = 0;
      for (const e of this._queue) { e.p = null; this._queuePool.push(e); }
      this._queue.length = 0;
    } catch (e) { this.game.reportError?.('pieces prewarm', e); }
    this._silent = false;
    this._budget = TUNE.convBudget; this._sliceBudget = TUNE.sliceBudget; this._sliceMs = TUNE.sliceMs; this._fxLeft = TUNE.fxPerFrame;
    this._shatterBudget = TUNE.shatterBudget;
  }

  // ================================================================== creation
  createStructure(name = 'structure') {
    const s = { id: ++this._nextStruct, name, pieces: new Set(), dirty: false, finalized: false };
    this.structures.add(s);
    return s;
  }

  /**
   * opts: { pos, quat?, size (Vector3 full extents), material, static=true, structure?, color?, hp?, pattern? (PATTERN id override),
   *         rooted?, like? (a piece whose look the new one takes over: pattern override + pattern frame, rooted; see spawnConvex) }
   */
  spawnBox(opts) {
    const s = opts.size;
    if (!s || !(s.x > 0.005 && s.y > 0.005 && s.z > 0.005)) return null;
    return this._spawn(opts, 'box', null, opts.pos, opts.quat, opts.static !== false);
  }

  /**
   * opts: { points (xyz, any frame), pos, quat?, material, static=false, linvel?, angvel?, color?, structure?, hp?,
   *         pattern? (PATTERN id override, inherited by cut / shattered children),
   *         deco? (render-only decoration triangles: a Convex.setDeco spec in the frame of `points`, or a function
   *         (shape) => spec that derives it from the finished shape),
   *         rooted? (set in the soil: debris hits cannot knock it loose while its foot is embedded, see TUNE.rootDepth),
   *         like? + likeScale? (re-spawning a piece, e.g. rescaled by k = likeScale from like.shape.pts * k in its own
   *         frame: the new piece takes over its pattern override, pattern frame, decoration (scaled) and rooted flag) }
   */
  spawnConvex(opts) {
    const pts = opts.points;
    if (!pts || pts.length < 12) return null;
    const shape = CV.makeShape(pts, (pts.length / 3) | 0);
    if (!shape) return null;
    if (opts.deco) CV.setDeco(shape, typeof opts.deco === 'function' ? opts.deco(shape) : opts.deco);
    else if (opts.like && opts.like.shape && opts.like.shape.deco) CV.setDeco(shape, CV.scaledDeco(opts.like.shape.deco, opts.likeScale ?? 1));
    const q = opts.quat || _q.identity();
    rotInto(q, shape.ox, shape.oy, shape.oz, _off, 0);
    _v3.set(opts.pos.x + _off[0], opts.pos.y + _off[1], opts.pos.z + _off[2]);
    return this._spawn(opts, 'hull', shape, _v3, q, opts.static === true);
  }

  _material(m) {
    if (m && typeof m === 'object') return m;
    return this.materials[m] || this.materials.stone;
  }

  /** Core spawn. pos = world centre of mass. Returns the piece or null (capacity / degenerate). */
  _spawn(opts, kind, shape, pos, quat, isStatic) {
    const g = this.game, ph = g.physics;
    if (!ph?.world || ph.dead) return null;
    const isHull = kind === 'hull';
    const mat = this._material(opts.material);
    // capacity: dynamic spawns evict old debris (never parked in the static batch while room can be made);
    // static spawns evict the oldest rubble; a static hull that still finds no static slot spawns as debris
    // (static pieces never take dynamic convex slots for good); static boxes fall back to the dynamic batch.
    const r = this.renderer;
    if (isStatic && !r.canHold(0, isHull)) {
      this._evictRubble(isHull);
      if (isHull && !r.canHold(0, true)) isStatic = false;
    }
    if (!isStatic && !r.canHold(1, isHull)) this._makeRoom(isHull);
    if (!r.canHold(isStatic ? 0 : 1, isHull) && !r.canHold(isStatic ? 1 : 0, isHull)) {
      if (!this._makeRoom(isHull)) { this._warnOnce('full', '[pieces] render capacity exhausted'); return null; }
    }
    const p = new Piece(this, ++this._nextId);
    p.material = mat;
    const like = opts.like && opts.like.material ? opts.like : null;
    p.pat = opts.pattern ?? (like ? like.pat : mat.pattern);
    p.rooted = !!(opts.rooted ?? (like && like.rooted));
    p.shapeKind = kind;
    p.static = isStatic;
    p.position.copy(pos);
    if (quat) p.quaternion.copy(quat); else p.quaternion.identity();
    p.color.copy(opts.color ? (opts.color.isColor ? opts.color : _tmpColor.set(opts.color)) : mat.color);
    let vol;
    if (isHull) {
      p.shape = shape; vol = shape.volume; p.radius = shape.radius;
    } else {
      p.size = new THREE.Vector3().copy(opts.size);
      vol = p.size.x * p.size.y * p.size.z;
      p.radius = 0.5 * p.size.length();
    }
    p.volume = vol;
    p.mass = Math.max(0.05, vol * mat.density);
    p.small = vol < TUNE.smallVolume;
    p.maxHp = opts.hp ?? mat.hp * clamp(Math.cbrt(vol / 0.125), 0.35, 2.5);
    p.hp = p.maxHp;
    p.bornAt = g.time.now;
    // ---- physics
    const bd = (isStatic ? RAPIER.RigidBodyDesc.fixed() : RAPIER.RigidBodyDesc.dynamic())
      .setTranslation(p.position.x, p.position.y, p.position.z)
      .setRotation(p.quaternion);
    if (!isStatic) {
      bd.setLinearDamping(0.02).setAngularDamping(0.12);
      if (opts.linvel) bd.setLinvel(opts.linvel.x, opts.linvel.y, opts.linvel.z);
      if (opts.angvel) bd.setAngvel(opts.angvel);
    }
    const body = ph.createBody(bd);
    body.userData = p;
    let cd;
    if (isHull) cd = RAPIER.ColliderDesc.convexHull(shape.pts);
    else cd = RAPIER.ColliderDesc.cuboid(p.size.x / 2, p.size.y / 2, p.size.z / 2);
    p.friction = opts.friction ?? mat.friction;
    cd.setDensity(mat.density).setFriction(p.friction).setRestitution(mat.restitution)
      .setCollisionGroups(isStatic ? COLLIDE.staticPiece : p.small ? COLLIDE.small : COLLIDE.debris);
    if (!isStatic) this._setEvents(cd, p.mass, true);
    let col = null;
    try { col = ph.createCollider(cd, body, p); } catch (e) { col = null; }
    if (!col || !(col.volume() > 1e-7)) { ph.removeBody(body); return null; }
    p.body = body; p.collider = col;
    // ---- bookkeeping
    p.listIndex = this.list.length; this.list.push(p);
    if (!r.add(p, isStatic ? 0 : 1)) { this._destroy(p); return null; }
    if (like && like.patO && r.setPatternOrigin) {
      // the same pattern frame: a hull rescaled by k about its own centre keeps its pattern axis (bark, staves...)
      const k = isHull ? opts.likeScale ?? 1 : 1, o = like.patO;
      r.setPatternOrigin(p, o[0] * k + (isHull ? shape.ox : 0), o[1] * k + (isHull ? shape.oy : 0), o[2] * k + (isHull ? shape.oz : 0));
    }
    if (isStatic) {
      this._computeAabb(p);
      this._gridInsert(p);
      if (opts.structure) { p.structure = opts.structure; opts.structure.pieces.add(p); }
    } else {
      this._capOne();
      p.dynIndex = this.dyn.length; this.dyn.push(p);
      p.structure = opts.structure || null;
    }
    return p;
  }

  _setEvents(target, mass, isDesc) {
    const imp = Math.max(15, mass * 0.6);                 // N·s; resting weight never reaches it
    const force = imp * 72;
    if (isDesc) target.setActiveEvents(RAPIER.ActiveEvents.CONTACT_FORCE_EVENTS).setContactForceEventThreshold(force);
    else { target.setActiveEvents(RAPIER.ActiveEvents.CONTACT_FORCE_EVENTS); target.setContactForceEventThreshold(force); }
  }

  // ================================================================== removal
  /** Remove a piece immediately (no effects). */
  remove(piece) { if (piece && piece.alive) this._destroy(piece); }

  _destroy(p) {
    if (!p.alive) return;
    p.alive = false;
    if (p.rubble) this._rubble.delete(p);
    if (p.static) this._leaveStatic(p);
    else this._dynRemove(p);
    if (p.fading) { this._fading--; p.fading = false; p.fade = 0; }
    this.burning.delete(p); this._warm.delete(p); this._frosty.delete(p);
    if (p.body) this.game.physics.removeBody(p.body);
    p.body = null; p.collider = null;
    this.renderer.remove(p);
    const i = p.listIndex, last = this.list.pop();
    if (last !== p && i >= 0) { this.list[i] = last; last.listIndex = i; }
    p.listIndex = -1;
  }

  _dynRemove(p) {
    const i = p.dynIndex;
    if (i < 0) return;
    const last = this.dyn.pop();
    if (last !== p) { this.dyn[i] = last; last.dynIndex = i; }
    p.dynIndex = -1;
  }

  /** A static piece stops being static (became dynamic / removed): grid, graph, anchors, rubble above. */
  _leaveStatic(p) {
    this._gridRemove(p);
    const s = p.structure;
    if (s) {
      for (let i = 0; i < p.links.length; i++) {
        const nb = p.links[i], j = nb.links.indexOf(p);
        if (j >= 0) { nb.links[j] = nb.links[nb.links.length - 1]; nb.links.pop(); }
      }
      s.pieces.delete(p);
      if (s.finalized) { s.dirty = true; this._dirtyStructs.add(s); }
    }
    p.links.length = 0;
    if (p.dependents) {
      for (const d of p.dependents) {
        if (!d.anchors) continue;
        const j = d.anchors.indexOf(p);
        if (j >= 0) d.anchors.splice(j, 1);
        if (d.structure && d.alive && d.static) { d.structure.dirty = true; this._dirtyStructs.add(d.structure); }
      }
      p.dependents = null;
    }
    if (p.anchors) {
      for (const a of p.anchors) if (a.dependents) { const j = a.dependents.indexOf(p); if (j >= 0) a.dependents.splice(j, 1); }
      p.anchors = null;
    }
    this._wakeRubbleAbove(p);
  }

  /** Static rubble / loose statics resting on a piece that just left fall too. */
  _wakeRubbleAbove(p) {
    const a = p.aabb, m = 0.06;
    const arr = this._gatherBox(a[0] - m, a[2] - m, a[3] + m, a[5] + m);
    for (let i = 0; i < arr.length; i++) {
      const q = arr[i];
      if (q === p || !q.alive || !q.static || q.structure || !q.rubble) continue;
      const b = q.aabb;
      if (b[1] < a[1] + 0.05 || b[1] > a[4] + m) continue;
      if (b[0] > a[3] + m || b[3] < a[0] - m || b[2] > a[5] + m || b[5] < a[2] - m) continue;
      this._enqueue(q, null, null, 0.04 + Math.random() * 0.05, 0);
    }
    this._gatherEnd();
  }

  // ================================================================== static <-> dynamic
  /**
   * Knock a static piece loose (budgeted: queued when over the per-frame budget) and/or apply an impulse.
   * Additional 4th arg opts: { immediate (skip the budget, e.g. telekinesis), key (priority; lower first) }.
   */
  makeDynamic(piece, impulse = null, point = null, opts = null) {
    if (!piece || !piece.alive) return false;
    if (!piece.static) { if (impulse) this._applyImpulse(piece, impulse, point); return true; }
    if ((opts && opts.immediate) || this._budget > 0) { this._convert(piece, impulse, point); return true; }
    this._enqueue(piece, impulse, point, 0, opts?.key ?? 0);
    return true;
  }

  _convert(p, impulse, point) {
    if (!p.alive || !p.static) return;
    this._budget--;
    this.history.track(p, this.game.time.now);   // its static pose = first history sample
    this._leaveStatic(p);
    if (p.rubble) this._rubble.delete(p);
    p.static = false; p.rubble = false; p.grounded = false;
    // uprooted: lift the foot out of the soil first (a body starting inside the terrain would sink through it)
    if (p.rooted && p.embed > 0.02) { p.position.y += p.embed + 0.02; p.body.setTranslation(p.position, false); }
    p.rooted = false; p.embed = 0;
    p.body.setBodyType(RAPIER.RigidBodyType.Dynamic, true);
    p.body.setLinearDamping(0.02); p.body.setAngularDamping(0.12);
    p.collider.setCollisionGroups(p.small ? COLLIDE.small : COLLIDE.debris);
    this._setEvents(p.collider, p.mass, false);
    this._capOne();
    p.dynIndex = this.dyn.length; this.dyn.push(p);
    p.sleepT = 0; p.bornAt = this.game.time.now;
    // moving pieces must not stay in the static batch (its whole matrix texture would re-upload every frame)
    const hull = p.shapeKind === 'hull';
    if (!this.renderer.canHold(1, hull)) this._makeRoom(hull, 1, p);
    this.renderer.transfer(p, 1);
    if (impulse) this._applyImpulse(p, impulse, point);
  }

  /** Dynamic -> static rubble (long-sleeping debris; keeps the world persistent and the dynamic budget free). */
  _toRubble(p) {
    if (!p.alive || p.static || p.fading || !p.body) return;
    this._dynRemove(p);
    p.static = true; p.rubble = true; p.structure = null;
    this._rubble.add(p);
    p.body.setBodyType(RAPIER.RigidBodyType.Fixed, false);
    p.collider.setCollisionGroups(COLLIDE.staticPiece);
    p.collider.setActiveEvents(RAPIER.ActiveEvents.NONE);
    p.body.translation(p.position); p.body.rotation(p.quaternion);
    this._computeAabb(p);
    this._gridInsert(p);
    this.renderer.transfer(p, 0);
    this.renderer.setMatrix(p);
  }

  _applyImpulse(p, imp, point) {
    const b = p.body;
    if (!b) return;
    const m = Math.max(p.mass, 0.2);
    let l = imp.length();
    if (!(l > 0) || !Number.isFinite(l)) return;
    const k = l / m > TUNE.maxDv ? (TUNE.maxDv * m) / l : 1;
    _rv.x = imp.x * k; _rv.y = imp.y * k; _rv.z = imp.z * k;
    if (point) b.applyImpulseAtPoint(_rv, point, true); else b.applyImpulse(_rv, true);
    const w = b.angvel(_av);
    const s = Math.hypot(w.x, w.y, w.z);
    if (s > TUNE.maxSpin) { const f = TUNE.maxSpin / s; _av.x = w.x * f; _av.y = w.y * f; _av.z = w.z * f; b.setAngvel(_av, true); }
  }

  _enqueue(p, impulse, point, delay, key) {
    if (!p.alive || !p.static) return;
    const now = this.game.time.now;
    if (p.queued) {
      for (const e of this._queue) if (e.p === p) {
        if (impulse && (!e.hasImp || impulse.lengthSq() > e.imp.lengthSq())) { e.imp.copy(impulse); e.hasImp = true; if (point) e.pt.copy(point); e.hasPt = !!point; }
        e.t = Math.min(e.t, now + delay); this._queueDirty = true;
        break;
      }
      return;
    }
    const e = this._queuePool.pop() || { p: null, t: 0, key: 0, imp: new THREE.Vector3(), pt: new THREE.Vector3(), hasImp: false, hasPt: false };
    e.p = p; e.t = now + delay; e.key = key;
    e.hasImp = !!impulse; if (impulse) e.imp.copy(impulse);
    e.hasPt = !!point; if (point) e.pt.copy(point);
    p.queued = true;
    this._queue.push(e);
    this._queueDirty = true;
  }

  _processQueue() {
    const q = this._queue;
    if (!q.length) return;
    if (this._queueDirty) { q.sort(this._queueSort); this._queueDirty = false; }
    const now = this.game.time.now;
    let i = 0;
    while (i < q.length && this._budget > 0) {
      const e = q[i];
      if (e.t > now) break;
      const p = e.p;
      p.queued = false;
      if (p.alive && p.static) this._convert(p, e.hasImp ? e.imp : null, e.hasImp && e.hasPt ? e.pt : null);
      e.p = null; this._queuePool.push(e);
      i++;
    }
    if (i > 0) { q.copyWithin(0, i); q.length -= i; }
  }

  // ================================================================== spatial hash (static pieces)
  _computeAabb(p) {
    const n = this._worldPoints(p, _PA);
    const a = p.aabb;
    a[0] = a[1] = a[2] = Infinity; a[3] = a[4] = a[5] = -Infinity;
    for (let i = 0; i < n; i++) {
      const x = _PA[i * 3], y = _PA[i * 3 + 1], z = _PA[i * 3 + 2];
      if (x < a[0]) a[0] = x; if (y < a[1]) a[1] = y; if (z < a[2]) a[2] = z;
      if (x > a[3]) a[3] = x; if (y > a[4]) a[4] = y; if (z > a[5]) a[5] = z;
    }
  }

  _gridInsert(p) {
    const a = p.aabb;
    p.gx0 = Math.floor(a[0] / GRID); p.gz0 = Math.floor(a[2] / GRID);
    p.gx1 = Math.min(p.gx0 + 16, Math.floor(a[3] / GRID)); p.gz1 = Math.min(p.gz0 + 16, Math.floor(a[5] / GRID));
    for (let ix = p.gx0; ix <= p.gx1; ix++) for (let iz = p.gz0; iz <= p.gz1; iz++) {
      const k = gkey(ix, iz);
      let cell = this._grid.get(k);
      if (!cell) { cell = []; this._grid.set(k, cell); }
      cell.push(p);
    }
  }

  _gridRemove(p) {
    if (p.gx1 < p.gx0) return;
    for (let ix = p.gx0; ix <= p.gx1; ix++) for (let iz = p.gz0; iz <= p.gz1; iz++) {
      const cell = this._grid.get(gkey(ix, iz));
      if (!cell) continue;
      const j = cell.indexOf(p);
      if (j >= 0) { cell[j] = cell[cell.length - 1]; cell.pop(); }
    }
    p.gx1 = p.gx0 - 1;
  }

  _gatherArr() {
    let arr = this._gatherStack[this._gatherDepth];
    if (!arr) { arr = []; this._gatherStack[this._gatherDepth] = arr; }
    this._gatherDepth++;
    arr.length = 0;
    return arr;
  }
  _gatherEnd() { this._gatherDepth--; }

  /** Static pieces whose grid cells overlap the xz rectangle (deduplicated). Call _gatherEnd() after use. */
  _gatherBox(x0, z0, x1, z1) {
    const arr = this._gatherArr();
    const st = ++this._qstamp;
    const gx0 = Math.floor(x0 / GRID), gx1 = Math.floor(x1 / GRID), gz0 = Math.floor(z0 / GRID), gz1 = Math.floor(z1 / GRID);
    for (let ix = gx0; ix <= gx1; ix++) for (let iz = gz0; iz <= gz1; iz++) {
      const cell = this._grid.get(gkey(ix, iz));
      if (!cell) continue;
      for (let i = 0; i < cell.length; i++) { const p = cell[i]; if (p.qstamp !== st) { p.qstamp = st; arr.push(p); } }
    }
    return arr;
  }

  /**
   * Pieces (static + dynamic) whose bounds intersect the sphere. Fills a reused array + parallel distances
   * (centre-to-centre) in this._gd. Call _gatherEnd() after use.
   */
  _gather(c, r) {
    const arr = this._gatherBox(c.x - r, c.z - r, c.x + r, c.z + r);
    let n = 0;
    for (let i = 0; i < arr.length; i++) {
      const p = arr[i], a = p.aabb;
      const dx = Math.max(a[0] - c.x, 0, c.x - a[3]), dy = Math.max(a[1] - c.y, 0, c.y - a[4]), dz = Math.max(a[2] - c.z, 0, c.z - a[5]);
      if (dx * dx + dy * dy + dz * dz <= r * r && p.alive) arr[n++] = p;
    }
    arr.length = n;
    const dyn = this.dyn, cx = c.x, cy = c.y, cz = c.z;
    for (let i = 0; i < dyn.length; i++) {
      const p = dyn[i], q = p.position;
      const dx = q.x - cx, dy = q.y - cy, dz = q.z - cz, rr = r + p.radius;
      if (dx * dx + dy * dy + dz * dz <= rr * rr && !p.fading) arr.push(p);
    }
    return arr;
  }

  /** cb(piece, dist) for every piece intersecting the sphere (dist = centre distance). Safe to mutate inside. */
  forEachInSphere(center, radius, cb) {
    const arr = this._gather(center, radius);
    try {
      for (let i = 0; i < arr.length; i++) { const p = arr[i]; if (p.alive) cb(p, p.position.distanceTo(center)); }
    } finally { this._gatherEnd(); }
  }

  // ================================================================== geometry helpers
  /** World-space vertices of a piece into out (xyz); returns the count. */
  _worldPoints(p, out) {
    const q = p.quaternion, P = p.position;
    if (p.shapeKind === 'box') {
      const hx = p.size.x / 2, hy = p.size.y / 2, hz = p.size.z / 2;
      for (let i = 0; i < 8; i++) {
        rotInto(q, i & 1 ? hx : -hx, i & 2 ? hy : -hy, i & 4 ? hz : -hz, out, i * 3);
        out[i * 3] += P.x; out[i * 3 + 1] += P.y; out[i * 3 + 2] += P.z;
      }
      return 8;
    }
    const s = p.shape, pts = s.pts;
    for (let i = 0; i < s.n; i++) {
      rotInto(q, pts[i * 3], pts[i * 3 + 1], pts[i * 3 + 2], out, i * 3);
      out[i * 3] += P.x; out[i * 3 + 1] += P.y; out[i * 3 + 2] += P.z;
    }
    return s.n;
  }

  /** World face-normal axes (SAT) into out starting at index o (in axes); returns the new axis count. */
  _worldAxes(p, out, o) {
    const q = p.quaternion;
    if (p.shapeKind === 'box') {
      rotInto(q, 1, 0, 0, out, o * 3); rotInto(q, 0, 1, 0, out, o * 3 + 3); rotInto(q, 0, 0, 1, out, o * 3 + 6);
      return o + 3;
    }
    const ax = CV.shapeAxes(p.shape);
    const m = Math.min(ax.length / 3, 80);
    for (let i = 0; i < m; i++) rotInto(q, ax[i * 3], ax[i * 3 + 1], ax[i * 3 + 2], out, (o + i) * 3);
    return o + m;
  }

  /**
   * Contact area between two pieces; 0 when not touching. Separating-axis test (face normals) with a gap
   * tolerance, then for the axes of least overlap the real contact patch: both bodies are clipped to a thin
   * slab around the contact plane, projected, and the 2D convex outlines intersected. Exact enough to tell a
   * face contact from an edge / line contact (e.g. two halves on opposite sides of a cut).
   */
  _touchArea(a, b, tol = TUNE.supportGap) {
    const A = a.aabb, B = b.aabb;
    if (A[0] > B[3] + tol || B[0] > A[3] + tol || A[1] > B[4] + tol || B[1] > A[4] + tol || A[2] > B[5] + tol || B[2] > A[5] + tol) return 0;
    const na = this._worldPoints(a, _PA), nb = this._worldPoints(b, _PB);
    let nax = this._worldAxes(a, _AX, 0);
    nax = this._worldAxes(b, _AX, nax);
    let minOv = Infinity;
    for (let k = 0; k < nax; k++) {
      const x = _AX[k * 3], y = _AX[k * 3 + 1], z = _AX[k * 3 + 2];
      let a0 = Infinity, a1 = -Infinity, b0 = Infinity, b1 = -Infinity;
      for (let i = 0; i < na; i++) { const d = x * _PA[i * 3] + y * _PA[i * 3 + 1] + z * _PA[i * 3 + 2]; if (d < a0) a0 = d; if (d > a1) a1 = d; }
      for (let i = 0; i < nb; i++) { const d = x * _PB[i * 3] + y * _PB[i * 3 + 1] + z * _PB[i * 3 + 2]; if (d < b0) b0 = d; if (d > b1) b1 = d; }
      if (Math.max(b0 - a1, a0 - b1) > tol) return 0;
      const ov = Math.min(a1, b1) - Math.max(a0, b0);
      _OV[k * 5] = ov; _OV[k * 5 + 1] = a0; _OV[k * 5 + 2] = a1; _OV[k * 5 + 3] = b0; _OV[k * 5 + 4] = b1;
      if (ov < minOv) minOv = ov;
    }
    let best = 0;
    for (let k = 0; k < nax; k++) {
      if (_OV[k * 5] > minOv + 0.01) continue;
      const nx = _AX[k * 3], ny = _AX[k * 3 + 1], nz = _AX[k * 3 + 2];
      const a0 = _OV[k * 5 + 1], a1 = _OV[k * 5 + 2], b0 = _OV[k * 5 + 3], b1 = _OV[k * 5 + 4];
      // contact level between the facing sides
      const aLow = a0 + a1 < b0 + b1;
      const fa = aLow ? a1 : a0, fb = aLow ? b0 : b1;
      const c = (fa + fb) * 0.5, h = Math.max(0.012, Math.abs(fa - fb) * 0.5 + 0.006);
      // in-plane basis
      if (Math.abs(nx) < 0.9) { _v2.set(0, nz, -ny); } else { _v2.set(-nz, 0, nx); }
      _v2.normalize();
      _v3.set(ny * _v2.z - nz * _v2.y, nz * _v2.x - nx * _v2.z, nx * _v2.y - ny * _v2.x);
      const ma = slab2D(a, _PA, na, nx, ny, nz, _v2, _v3, c - h, c + h, _S2A);
      if (ma < 3) continue;
      const mb = slab2D(b, _PB, nb, nx, ny, nz, _v2, _v3, c - h, c + h, _S2B);
      if (mb < 3) continue;
      const pa = hull2(_S2A, ma, _PLA), pb = hull2(_S2B, mb, _PLB);
      if (pa < 3 || pb < 3) continue;
      const area = clipArea2(_PLA, pa, _PLB, pb);
      if (area > best) best = area;
    }
    // relative threshold: a sliver of contact on a big face is no support
    const fa = Math.pow(Math.max(a.volume, 1e-6), 2 / 3), fb = Math.pow(Math.max(b.volume, 1e-6), 2 / 3);
    return best >= 0.04 * Math.min(fa, fb) ? best : 0;
  }

  /** Ground contact: grounded flag + terrain reference height under the piece's bottom points. */
  _computeGround(p) {
    const t = this.game.terrain;
    if (!t) { p.grounded = false; p.embed = 0; return; }
    const n = this._worldPoints(p, _PA);
    let minY = Infinity;
    for (let i = 0; i < n; i++) minY = Math.min(minY, _PA[i * 3 + 1]);
    let contact = Infinity, gref = -Infinity;
    for (let i = 0; i < n; i++) {
      const y = _PA[i * 3 + 1];
      if (y > minY + 0.08) continue;
      const h = t.heightAt(_PA[i * 3], _PA[i * 3 + 2]);
      contact = Math.min(contact, y - h); gref = Math.max(gref, h);
    }
    // footprint centre too (a big slab over a bump)
    const hc = t.heightAt(p.position.x, p.position.z);
    contact = Math.min(contact, minY - hc);
    p.grounded = contact < TUNE.groundTol;
    p.gref = gref;
    p.embed = contact < 0 ? -contact : 0;
  }

  /** Held by the soil: a rooted static piece whose foot is still embedded in the terrain (a stump, a tree's trunk). */
  _isRooted(p) { return p.rooted && p.static && p.grounded && p.embed > TUNE.rootDepth; }

  /** Max signed distance of the piece's vertices from plane (n, d): how far it reaches into the + side. */
  _extentAlong(p, nx, ny, nz, d) {
    const n = this._worldPoints(p, _PA);
    let m = -Infinity;
    for (let i = 0; i < n; i++) m = Math.max(m, nx * _PA[i * 3] + ny * _PA[i * 3 + 1] + nz * _PA[i * 3 + 2] + d);
    return m;
  }

  /** Horizontal area of the piece's footprint at height y0 (vertices within 3 cm of y0). */
  _bottomArea(p, y0) {
    const n = this._worldPoints(p, _PA);
    let m = 0;
    for (let i = 0; i < n; i++) {
      if (_PA[i * 3 + 1] > y0 + 0.03) continue;
      _H2[m * 2] = _PA[i * 3]; _H2[m * 2 + 1] = _PA[i * 3 + 2]; m++;
    }
    return hullArea2(_H2, m);
  }

  _shapeOf(p) {
    if (p.shapeKind === 'hull') return p.shape;
    return CV.boxShape(p.size.x, p.size.y, p.size.z);
  }

  // ================================================================== structures & support
  /** Build the support graph of a structure (face contacts + ground), then release anything unsupported. */
  finalizeStructure(s) {
    if (!s) return;
    const arr = [];
    for (const p of s.pieces) if (p.alive && p.static) arr.push(p);
    for (const p of arr) { p.links.length = 0; this._computeGround(p); }
    const gap = TUNE.supportGap;
    for (let i = 0; i < arr.length; i++) {
      const a = arr[i], A = a.aabb;
      const cand = this._gatherBox(A[0] - gap, A[2] - gap, A[3] + gap, A[5] + gap);
      for (let j = 0; j < cand.length; j++) {
        const b = cand[j];
        if (b.structure !== s || b.id <= a.id || !b.alive || !b.static) continue;
        if (this._touchArea(a, b) > TUNE.minContactArea) { a.links.push(b); b.links.push(a); }
      }
      this._gatherEnd();
    }
    // external anchors: resting on static pieces of other structures / standalone statics
    for (const p of arr) {
      if (p.grounded) continue;
      const A = p.aabb, m = TUNE.supportGap;
      const cand = this._gatherBox(A[0] - m, A[2] - m, A[3] + m, A[5] + m);
      for (let i = 0; i < cand.length; i++) {
        const q = cand[i];
        if (q.structure === s || !q.alive || !q.static || q.aabb[1] > A[1] + 0.05) continue;
        if (this._touchArea(p, q) > TUNE.minContactArea) {
          (p.anchors || (p.anchors = [])).push(q);
          (q.dependents || (q.dependents = [])).push(p);
        }
      }
      this._gatherEnd();
    }
    s.finalized = true;
    this._checkStructure(s, true);
  }

  /** BFS from grounded / anchored pieces; release everything else bottom-up (staggered). */
  _checkStructure(s, immediate = false) {
    s.dirty = false;
    const st = ++this._bstamp;
    const open = this._gatherArr();
    for (const p of s.pieces) {
      if (p.alive && p.static && (p.grounded || (p.anchors && p.anchors.length))) { p.bstamp = st; open.push(p); }
    }
    for (let i = 0; i < open.length; i++) {
      const p = open[i];
      for (let j = 0; j < p.links.length; j++) {
        const nb = p.links[j];
        if (nb.bstamp !== st && nb.alive && nb.static) { nb.bstamp = st; open.push(nb); }
      }
    }
    this._gatherEnd();
    let baseY = Infinity;
    const loose = this._gatherArr();
    for (const p of s.pieces) if (p.alive && p.static && p.bstamp !== st && !p.queued) { loose.push(p); baseY = Math.min(baseY, p.aabb[1]); }
    // freshly severed by a cut: drift away from the cut plane (the section lifts off, then slides / topples)
    const lc = s.lastCut && this.game.time.now - s.lastCut.t < 0.6 ? s.lastCut : null;
    for (let i = 0; i < loose.length; i++) {
      const p = loose[i];
      const delay = immediate ? 0 : (p.aabb[1] - baseY) * TUNE.collapseDelay + Math.random() * 0.03;
      let imp = null;
      if (lc) {
        // lift off the cut, then slide down along it (the severed part visibly leaves; gravity does the rest)
        const sd = lc.n.dot(p.position) + lc.d, sg = sd >= 0 ? 1 : -1;
        imp = _imp.copy(lc.n).multiplyScalar(sg * Math.min(1, lc.sep * 0.35));
        if (lc.n.y * sg > 0.05 && lc.n.y * sg < 0.97) {
          _v2.set(0, -1, 0).addScaledVector(lc.n, lc.n.y).normalize();      // down-slope direction in the plane
          imp.addScaledVector(_v2, Math.min(2.5, lc.sep * 0.8));
        }
        imp.multiplyScalar(p.mass);
      }
      this._enqueue(p, imp, null, delay, p.aabb[1]);
    }
    this._gatherEnd();
  }

  _onTerrainChange(x0, z0, x1, z1) {
    const t = this.game.terrain;
    if (!t || !this.list.length || t.version === this._terrainVersion) return;     // paint-only changes: nothing to do
    this._terrainVersion = t.version;
    const wx0 = t.xOf(x0) - 0.5, wx1 = t.xOf(x1) + 0.5, wz0 = t.zOf(z0) - 0.5, wz1 = t.zOf(z1) + 0.5;
    const arr = this._gatherBox(wx0, wz0, wx1, wz1);
    const list = arr.slice();
    this._gatherEnd();
    for (const p of list) {
      if (!p.alive || !p.static || p.combatant) continue;
      const a = p.aabb;
      if (a[3] < wx0 || a[0] > wx1 || a[5] < wz0 || a[2] > wz1) continue;
      const wasGrounded = p.grounded, gref = p.gref;
      this._computeGround(p);
      if (wasGrounded && p.gref - gref > 0.3) {
        // the ground rose into the piece (earth pillar): launch it
        const rise = p.gref - gref;
        p.gref = gref;
        _imp.set(0, Math.min(8, rise * 6 + 3) * p.mass, 0);
        this.makeDynamic(p, _imp, null, { key: 0 });
        continue;
      }
      if (wasGrounded !== p.grounded && p.structure) { p.structure.dirty = true; this._dirtyStructs.add(p.structure); }
      if (!p.grounded && wasGrounded && !p.structure && !p.rubble) this._enqueue(p, null, null, 0.02, 0);
      if (!p.grounded && p.rubble) this._enqueue(p, null, null, 0.02, 0);
      if (p.grounded) p.gref = Math.min(p.gref, gref);
    }
  }

  // ================================================================== forces & damage
  /** Contact-impulse strength (N·s) of a static piece: what a hit must deliver to knock it loose. */
  _strength(p) {
    const m = p.material;
    let s = m.strength * clamp(Math.pow(p.mass / 400, 0.35), 0.5, 3);
    if (p.frozen > 0.3) s *= 0.5; else if (m.brittle) s *= 0.85;
    return s;
  }

  /** Velocity change (m/s) a blast must give a static piece to knock it loose. */
  _looseDv(p) {
    const m = p.material;
    let v = (m.strength / TUNE.refMass) * clamp(Math.pow(p.mass / 400, 0.25), 0.6, 2);
    if (p.frozen > 0.3) v *= 0.5; else if (m.brittle) v *= 0.85;
    if (p.tame && (p.tameHold || 0) > this.game.time.now) v *= 1e4;   // practice target just cut (sbtame): the blade running on does not knock the stump off
    return v;
  }

  /**
   * Radial (or cone) impulse. `impulse` is a velocity change (m/s) at the centre, falling off linearly to the
   * radius. Small spheres act locally: the pushed mass is capped at ~600·r² kg, so a hammer blow (r 0.35)
   * knocks out bricks and planks but only dents a one-ton block, while a blast moves everything in range.
   * Static pieces are knocked loose when their Δv beats the material's threshold, otherwise they take damage.
   * opts: { dir, coneCos=0.5, up=0.15, owner, damage=0, breakStatic=true }. Returns the number of pieces affected.
   */
  applyImpulseSphere(center, radius, impulse, opts = {}) {
    if (!(radius > 0) || !(impulse > 0)) return 0;
    const dir = opts.dir || null, coneCos = opts.coneCos ?? 0.5, up = opts.up ?? 0.15, owner = opts.owner ?? null;
    const damage = opts.damage || 0, breakStatic = opts.breakStatic !== false;
    const mCap = Math.max(25, 600 * radius * radius);
    // nearest first so the conversion budget goes to the pieces closest to the cause
    const list = this._sortByDistance(this._gather(center, radius), center);
    let count = 0;
    try {
    for (let i = 0; i < list.length; i++) {
      const p = list[i];
      if (!p.alive || p.heldBy || (p.combatant && p.combatant.alive) || p.fading) continue;
      _v.copy(p.position).sub(center);
      const d = _v.length();
      const dd = Math.max(0, d - p.radius * 0.6);
      if (dd > radius) continue;
      if (d > 1e-4) _v.multiplyScalar(1 / d); else _v.copy(UP);
      if (dir && _v.dot(dir) < coneCos && d > p.radius) continue;
      const k = 1 - dd / radius;
      _v2.copy(dir || _v).multiplyScalar(1 - up).addScaledVector(UP, up).normalize();
      const mass = p.mass;
      const dvP = impulse * k * (Math.min(mass, mCap) / mass) / (1 + mass / 5000);
      if (p.static) {
        const th = this._looseDv(p) * (this._isRooted(p) ? TUNE.rootBlast : 1);
        if (breakStatic && dvP > th) {
          _imp.copy(_v2).multiplyScalar(Math.min(dvP, TUNE.maxDv) * mass);
          if (owner) p.thrower = owner;
          this._knockLoose(p, _imp, center, dd);
        } else {
          const dmg = damage * k * 0.7 + (dvP / th) * 30 * k;
          if (dmg > 0.5) this._damage(p, dmg, 'blast', center, owner, breakStatic);
        }
      } else {
        _imp.copy(_v2).multiplyScalar(Math.min(dvP, TUNE.maxDv) * mass);
        if (owner) p.thrower = owner;
        this._applyImpulse(p, _imp, null);
        if (damage > 0) this._damage(p, damage * k * 0.6, 'blast', center, owner, true);
      }
      count++;
    }
    } finally { this._gatherEnd(); }
    return count;
  }

  /** Sort a gathered array in place, nearest first. */
  _sortByDistance(arr, c) {
    if (arr.length > 1) {
      for (let i = 0; i < arr.length; i++) arr[i]._sd = arr[i].position.distanceToSquared(c);
      arr.sort(byDist);
    }
    return arr;
  }

  _knockLoose(p, imp, point, key = 0) {
    if (!p.alive || !p.static) return;
    if (p.queued) { this.makeDynamic(p, imp, null, { key }); return; }   // already on its way: no repeat event / fx
    this._emitBreak({ piece: p, point: point ? point.clone() : p.position.clone() });
    this._fx(p.material.fx.burst, p.material.fx.brk, p.position, Math.min(1.5, 0.4 + p.radius * 0.5), 0.6);
    this.makeDynamic(p, imp, null, { key });
  }

  /** Public damage entry. type: 'cut' | 'blast' | 'impact' | 'fire' | 'cold' | 'magic' | 'shock' ... */
  damagePiece(piece, amount, type = 'impact', point = null, owner = null) {
    if (!piece || !piece.alive || !(amount > 0)) return;
    this._damage(piece, amount, type, point, owner, true);
  }

  _damage(p, amount, type, point, owner, canBreak) {
    if (p.combatant && p.combatant.alive) {
      this.game.worldFX?.damage?.(p.combatant, amount, type, owner, point || p.position, null);
      return;
    }
    if (type === 'fire') { this._addHeat(p, amount * 0.04); return; }
    if (type === 'cold') { this._addFrost(p, amount * 0.03); return; }
    const m = p.material;
    let mult = (m.brittle ? 1.6 : 1) * (p.frozen > 0.3 ? 1.5 : 1);
    if (type === 'cut') mult *= 1.3;
    if (type === 'shock' && m.sound === 'wood') this._addHeat(p, amount * 0.02);
    p.hp -= amount * mult;
    if (p.hp <= 0 && canBreak) this._break(p, point, amount * mult);
  }

  /** hp exhausted: shatter into fragments (or crumble small / leafy pieces). */
  _break(p, point, energy) {
    if (!p.alive) return;
    const m = p.material;
    if (m.sound === 'leaf' || p.volume < 0.012) { this._crumble(p, point); return; }
    // per-frame shatter budget (a blast at a building base must not shatter dozens of pieces in one frame)
    if (this._shatterBudget <= 0) {
      // moving debris while the dynamic cap is saturated: dust instead of more fragments
      if (!p.static && this.dyn.length - this._fading >= this.maxDynamic) { this._crumble(p, point); return; }
      this._deferBreak(p, point, energy);       // hp stays <= 0: a later hit also finishes it
      return;
    }
    this._shatterBudget--;
    this.shatter(p, point || p.position, Math.max(energy, 40));
  }

  _deferBreak(p, point, energy) {
    if (p.pendingBreak || this._pendingBreaks.length >= 64) return;
    const e = this._breakPool.pop() || { p: null, pt: new THREE.Vector3(), e: 0 };
    e.p = p; e.pt.copy(point || p.position); e.e = energy;
    p.pendingBreak = true;
    this._pendingBreaks.push(e);
  }

  /** Deferred breaks first (oldest first), within this frame's shatter budget. */
  _processPendingBreaks() {
    const q = this._pendingBreaks;
    let i = 0;
    while (i < q.length && this._shatterBudget > 0) {
      const e = q[i++], p = e.p;
      e.p = null; this._breakPool.push(e);
      if (!p.alive) continue;
      p.pendingBreak = false;
      if (p.hp <= 0) this._break(p, e.pt, e.e);
    }
    if (i > 0) { q.copyWithin(0, i); q.length -= i; }
  }

  /** Remove with a particle burst (too small to fragment). */
  _crumble(p, point) {
    const pos = point || p.position;
    if (p.static) this._emitBreak({ piece: p, point: pos.clone() });
    this._fx(p.material.fx.burst, p.material.fx.brk, pos, Math.min(1.6, 0.5 + p.radius), 0.7, true);
    this._destroy(p);
  }

  /** Split a piece into convex fragments flying outward from point. Returns the fragments. */
  shatter(piece, point = null, energy = 100) {
    const p = piece;
    if (!p || !p.alive) return [];
    const m = p.material;
    if (p.volume < CV.MIN_VOLUME * 2.5) { this._crumble(p, point); return []; }
    let n = Math.round(2 + p.volume / 0.02) + (m.brittle ? 2 : 0);
    if (m.sound === 'wood') n = Math.min(n, 3);
    n = clamp(n, 2, this.hq ? 8 : 6);
    const shape = this._shapeOf(p);
    let center = null;
    if (point) {
      _q.copy(p.quaternion).invert();
      _v.copy(point).sub(p.position).applyQuaternion(_q);
      center = [_v.x, _v.y, _v.z];
    }
    const frags = CV.shatterShape(shape, center, n, Math.random, { minVolume: CV.MIN_VOLUME, minThickness: 0.03 });
    if (frags.length < 2) { this._crumble(p, point); return []; }
    this._makeRoom(true, frags.length, p);
    if (!p.alive || (!p.static && !p.body)) return [];   // making room can evict the very piece being shattered
    // inherited motion
    let vx = 0, vy = 0, vz = 0;
    if (!p.static) { const lv = p.body.linvel(_lv); vx = lv.x; vy = lv.y; vz = lv.z; }
    const pos = _v3.copy(p.position), quat = _q.copy(p.quaternion);
    const P0 = pos.clone(), Q0 = quat.clone();
    const origin = point ? point.clone() : P0.clone();
    const wasStatic = p.static, structure = p.structure, thrower = p.thrower, char = p.char, frozen = p.frozen, color = p.color.clone(), pattern = p.pat;
    const lift = wasStatic && p.rooted ? p.embed : 0;     // a rooted foot bursts out of the soil (no fragment starts inside the terrain)
    const speed = clamp(energy / Math.max(p.mass, 1) * 0.6, 1.2, 7);
    if (wasStatic) this._emitBreak({ piece: p, point: origin.clone() });
    this._destroy(p);
    const out = [];
    const lin = new THREE.Vector3(), ang = { x: 0, y: 0, z: 0 };
    for (const f of frags) {
      rotInto(Q0, f.ox, f.oy, f.oz, _off, 0);
      const wp = new THREE.Vector3(P0.x + _off[0], P0.y + _off[1] + lift, P0.z + _off[2]);
      lin.copy(wp).sub(origin);
      const l = lin.length() || 1;
      lin.multiplyScalar(speed * (0.6 + Math.random() * 0.6) / l);
      lin.x += vx; lin.y += vy + speed * 0.35; lin.z += vz;
      ang.x = (Math.random() - 0.5) * 8; ang.y = (Math.random() - 0.5) * 8; ang.z = (Math.random() - 0.5) * 8;
      const fp = this._spawn({ material: m, color, linvel: lin, angvel: ang, structure, pattern }, 'hull', f, wp, Q0, false);
      if (!fp) continue;
      fp.thrower = thrower; fp.char = char; fp.frozen = frozen;
      if (char > 0 || frozen > 0) this.renderer.setColor(fp);
      out.push(fp);
    }
    this._fx(m.fx.burst, m.fx.brk, origin, Math.min(1.8, 0.6 + Math.cbrt(p.volume)), 0.9, true);
    if (m.fx.burst !== 'dustPuff' && p.volume > 0.05) this.game.particles?.burst?.('dustPuff', origin, Math.min(1.5, Math.cbrt(p.volume) * 1.2));
    return out;
  }

  // ================================================================== slicing
  /**
   * Slice every piece crossed by `plane` within `radius` of `center`.
   * opts: { owner, separation (m/s, default 1.5), maxPieces (default 24), includeCombatants=false }
   * Returns the number of pieces cut. Cheap enough for melee blades (small radius, several calls per second):
   * work is time-capped per frame (the rest of a big cut completes over the next frames) and slivers are shaved off as dust.
   */
  slice(plane, center, radius, opts = {}) {
    if (!(radius > 0) || !plane) return 0;
    const t0 = performance.now();
    const cand = this._sortByDistance(this._gather(center, radius), center);
    const stamp = ++this._cutStamp;
    const maxPieces = opts.maxPieces ?? (radius < 2 ? 8 : 96);
    let n = 0, deferred = null;
    try {
      let m = 0;
      for (let i = 0; i < cand.length; i++) {
        const p = cand[i];
        if (!p.alive || p.heldBy || p.fading || (p.combatant && p.combatant.alive && !opts.includeCombatants)
          || Math.abs(plane.distanceToPoint(p.position)) > p.radius) continue;
        if (p.tame && ((p.tameHold || 0) > this.game.time.now || (radius < 0.65 && tameAway(p, center, radius)))) continue;   // practice target: just cut by this swing / not touched (sbtame)
        p.cutStamp = stamp;
        cand[m++] = p;
      }
      cand.length = Math.min(m, maxPieces);
      for (let i = 0; i < cand.length; i++) {
        const p = cand[i];
        if (!p.alive) continue;
        if (this._sliceBudget <= 0 || performance.now() - t0 > this._sliceMs) {
          // stall guard: finish this cut over the next frames (melee spam is dropped when the queue is full)
          if (this._pendingCuts.length < (radius < 2 ? 6 : 16)) {
            deferred = { plane: plane.clone(), opts: { owner: opts.owner ?? null, separation: opts.separation }, stamp, list: cand.slice(i) };
            this._pendingCuts.push(deferred);
          }
          break;
        }
        if (this._slicePiece(p, plane, opts, stamp)) { n++; this._sliceBudget--; }
      }
    } finally { this._gatherEnd(); }
    this._sliceMs -= performance.now() - t0;
    return n + (deferred ? deferred.list.length : 0);
  }

  /** Continue deferred cuts (postStep, own time budget). */
  _processPendingCuts() {
    const q = this._pendingCuts;
    const t0 = performance.now(), limit = TUNE.sliceMs * 1.5;
    while (q.length) {
      const e = q[0];
      while (e.list.length) {
        if (performance.now() - t0 > limit) return;
        const p = e.list.pop();
        if (!p.alive || p.heldBy || p.fading || Math.abs(e.plane.distanceToPoint(p.position)) > p.radius) continue;
        this._slicePiece(p, e.plane, e.opts, e.stamp);
      }
      q.shift();
    }
  }

  /** Slice one piece (also usable directly, e.g. by actors). Returns true when the piece was cut.
   *  opts: { owner, separation (m/s, default 1.5), out (array: the new halves are pushed into it) } */
  slicePiece(piece, plane, opts = {}) {
    if (!piece || !piece.alive) return false;
    const stamp = ++this._cutStamp;
    piece.cutStamp = stamp;
    return this._slicePiece(piece, plane, opts, stamp);
  }

  _slicePiece(p, plane, opts, stamp) {
    // plane into the piece's local frame
    _q.copy(p.quaternion).invert();
    _v.copy(plane.normal).applyQuaternion(_q);
    const dl = plane.constant + plane.normal.dot(p.position);
    const shape = this._shapeOf(p);
    const res = CV.sliceShape(shape, _v.x, _v.y, _v.z, dl);
    if (!res.cut) return false;
    const m = p.material;
    // cut point for effects: piece centre projected on the plane
    const cutPt = _v3.copy(p.position).addScaledVector(plane.normal, -plane.distanceToPoint(p.position)).clone();
    if (!res.pos && !res.neg) { this._crumble(p, cutPt); if (p.tame) emitPieceCut(this.game, p, p.tame, plane, null, null, opts.owner); return true; }
    if (!res.pos || !res.neg) {
      // one side is a sliver: shave it off as dust and keep the bulk side (no corner may poke across the cut,
      // it would key the severed part in place)
      this._fx(m.fx.burst, null, cutPt, 0.3, 0);
    }
    this._makeRoom(true, res.pos && res.neg ? 2 : 1, p);
    if (!p.alive || (!p.static && !p.body)) return true;    // defensive: making room never evicts p (except arg)
    const wasStatic = p.static;
    const P0 = p.position.clone(), Q0 = p.quaternion.clone();
    const pMinY = p.aabb[1];
    let vx = 0, vy = 0, vz = 0, wx = 0, wy = 0, wz = 0;
    if (!wasStatic) {
      const lv = p.body.linvel(_lv); vx = lv.x; vy = lv.y; vz = lv.z;
      const av = p.body.angvel(_av); wx = av.x; wy = av.y; wz = av.z;
    }
    const nbs = wasStatic ? p.links.slice() : null;
    const baseArea = wasStatic ? this._bottomArea(p, pMinY) : 0;
    const anchors = wasStatic && p.anchors ? p.anchors.slice() : null;
    const grounded = p.grounded, structure = p.structure, rooted = p.rooted;
    const inherit = { thrower: opts.owner || p.thrower, heat: p.heat, burning: p.burning, frozen: p.frozen, char: p.char, wet: p.wet };
    const tame = p.tame || null, tameR = p.cutRadius, tameL = p.cutLock, tameAx = p.tameAx;   // practice targets (sbtame)
    const hpShare = p.hp / p.maxHp, fric = p.material.friction;
    const color = p.color.clone(), pattern = p.pat;
    this._destroy(p);
    const sep = res.pos && res.neg ? opts.separation ?? 1.5 : 0;
    const halves = [res.pos, res.neg];
    const made = [null, null];
    for (let h = 0; h < 2; h++) {
      const sh = halves[h];
      if (!sh) continue;
      rotInto(Q0, sh.ox, sh.oy, sh.oz, _off, 0);
      const wp = new THREE.Vector3(P0.x + _off[0], P0.y + _off[1], P0.z + _off[2]);
      let lin = null, ang = null;
      if (!wasStatic) {
        // rigid-body velocity at the half's centre + separation along ±normal
        const rx = _off[0], ry = _off[1], rz = _off[2];
        const sgn = h === 0 ? 1 : -1;
        lin = new THREE.Vector3(vx + (wy * rz - wz * ry), vy + (wz * rx - wx * rz), vz + (wx * ry - wy * rx)).addScaledVector(plane.normal, sgn * sep * 0.5);
        ang = { x: wx, y: wy, z: wz };
      }
      const np = this._spawn({ material: m, color, structure: wasStatic ? structure : null, linvel: lin, angvel: ang, friction: Math.max(0.25, fric * 0.6), pattern }, 'hull', sh, wp, Q0, wasStatic);
      if (!np) continue;
      np.madeStamp = stamp; np.madeSide = h;
      np.thrower = inherit.thrower; np.heat = inherit.heat; np.frozen = inherit.frozen; np.char = inherit.char; np.wet = inherit.wet;
      np.hp = Math.max(1, np.maxHp * hpShare);
      if (!wasStatic) np.structure = structure;
      if (tame) { np.tame = tame; np.cutRadius = tameR; np.cutLock = tameL; np.tameAx = tameAx; }
      if (inherit.burning > 0) { np.burning = inherit.burning; this.burning.add(np); }
      if (np.frozen > 0) this._frosty.add(np);
      if (np.char > 0 || np.frozen > 0 || np.burning > 0) this.renderer.setColor(np);
      made[h] = np;
      if (opts.out) opts.out.push(np);                      // caller collects the halves (trace cut: re-test them)
    }
    if (wasStatic) {
      // relink static halves to the old neighbours they still touch ON THEIR SIDE of the plane (no support
      // across the cut), then decide which half keeps its support: the one(s) holding the original bottom.
      const nx = plane.normal.x, ny = plane.normal.y, nz = plane.normal.z, pd = plane.constant;
      for (let h = 0; h < 2; h++) {
        const np = made[h];
        if (!np || !np.static) continue;
        const sg = h === 0 ? 1 : -1;
        if (nbs) for (const nb of nbs) {
          if (!nb.alive || !nb.static) continue;
          if (this._extentAlong(nb, nx * sg, ny * sg, nz * sg, pd * sg) < 0.01) continue;
          if (this._touchArea(np, nb) > TUNE.minContactArea) { np.links.push(nb); nb.links.push(np); }
        }
        if (anchors) for (const a of anchors) {
          if (!a.alive || !a.static || this._extentAlong(a, nx * sg, ny * sg, nz * sg, pd * sg) < 0.01) continue;
          if (this._touchArea(np, a) > TUNE.minContactArea) {
            (np.anchors || (np.anchors = [])).push(a); (a.dependents || (a.dependents = [])).push(np);
          }
        }
        if (grounded) this._computeGround(np);
        np.rooted = rooted && np.grounded;                  // the stump stays rooted, the severed part does not
        np.supportA = this._bottomArea(np, pMinY);
      }
      const a0 = made[0] && made[0].static ? made[0].supportA : -1, a1 = made[1] && made[1].static ? made[1].supportA : -1;
      for (let h = 0; h < 2; h++) {
        const np = made[h];
        if (!np || !np.static) continue;
        const mine = h === 0 ? a0 : a1, other = h === 0 ? a1 : a0;
        // no clear bottom (tilted / hanging piece): keep both and let the support graph decide
        const keep = baseArea < 1e-3 || mine >= 0.25 * baseArea || mine >= other;
        if (keep) continue;
        // slides off along the cut: small push along its side of the plane
        this._convert(np, null, null);
        this._budget++;                                       // slicing does not eat the collapse budget
        const sgn = h === 0 ? 1 : -1;
        _rv.x = nx * sgn * sep * 0.5; _rv.y = ny * sgn * sep * 0.5; _rv.z = nz * sgn * sep * 0.5;
        np.body.setLinvel(_rv, true);
        _rv.x = (Math.random() - 0.5) * 0.4; _rv.y = (Math.random() - 0.5) * 0.4; _rv.z = (Math.random() - 0.5) * 0.4;
        np.body.setAngvel(_rv, true);
      }
      if (structure && structure.finalized) {
        structure.dirty = true; this._dirtyStructs.add(structure);
        const lc = structure.lastCut || (structure.lastCut = { n: new THREE.Vector3(), d: 0, t: 0, sep: 0 });
        lc.n.copy(plane.normal); lc.d = plane.constant; lc.t = this.game.time.now; lc.sep = sep;
      }
    }
    this._fx(m.fx.burst, m.fx.brk, cutPt, Math.min(1.2, 0.35 + p.radius * 0.4), 0.45);
    if (tame) emitPieceCut(this.game, p, tame, plane, made[0], made[1], opts.owner);
    return true;
  }

  // ================================================================== elements
  _addHeat(p, amount) {
    if (amount <= 0 || !p.alive) return;
    const m = p.material;
    if (p.wet > 0.2) { p.wet = Math.max(0, p.wet - amount); return; }
    if (p.frozen > 0) { p.frozen = Math.max(0, p.frozen - amount * 1.5); this._markColor(p); }
    if (m.name === 'ice') {
      p.hp -= amount * 70;
      if (p.hp <= 0) this._melt(p);
      return;
    }
    if (m.flammable <= 0) return;
    p.heat += amount * (0.4 + m.flammable);
    this._warm.add(p);
    if (p.heat >= 1 && p.burning <= 0) this._ignite(p);
  }

  _ignite(p) {
    if (this.burning.size >= TUNE.burnCap || p.burning > 0 || !p.alive) return;
    p.burning = 0.12;
    p.spreadT = 0.3 + Math.random() * 0.4;
    this.burning.add(p);
    this._markColor(p);
  }

  _extinguish(p) {
    if (p.burning <= 0) return;
    p.burning = 0; p.heat = 0;
    this.burning.delete(p);
    this._markColor(p);
    this.game.particles?.emit?.('smoke', p.position, 4, { speed: [0.3, 1], life: [1, 2] });
  }

  _addFrost(p, amount) {
    if (!p.alive || amount <= 0) return;
    if (p.burning > 0) this._extinguish(p);
    p.heat = 0;
    p.frozen = Math.min(1, Math.max(p.frozen, amount));
    this._frosty.add(p);
    this._markColor(p);
  }

  _melt(p) {
    this.game.particles?.burst?.('splash', p.position, Math.min(1.5, 0.4 + p.radius));
    this.game.particles?.emit?.('water', p.position, 6, { speed: [0.5, 2], life: [0.4, 0.9] });
    if (p.static) this._emitBreak({ piece: p, point: p.position.clone() });
    this._destroy(p);
  }

  /** Heat pieces in a sphere: flammable ones ignite at heat >= 1, frost and ice melt. amount 0..1. */
  heatSphere(center, radius, amount = 1) {
    if (!(radius > 0) || !(amount > 0)) return;
    const arr = this._gather(center, radius);
    for (let i = 0; i < arr.length; i++) {
      const p = arr[i];
      if (p.combatant && p.combatant.alive) continue;
      const d = p.position.distanceTo(center);
      const k = clamp01(1 - Math.max(0, d - p.radius * 0.5) / radius);
      if (k > 0) this._addHeat(p, amount * k);
    }
    this._gatherEnd();
  }

  /** Cool pieces: extinguish, frost tint, brittleness (strength x0.5 while frozen). amount 0..1. */
  coldSphere(center, radius, amount = 1) {
    if (!(radius > 0) || !(amount > 0)) return;
    const arr = this._gather(center, radius);
    for (let i = 0; i < arr.length; i++) {
      const p = arr[i];
      if (p.combatant && p.combatant.alive) continue;
      const d = p.position.distanceTo(center);
      const k = clamp01(1 - Math.max(0, d - p.radius * 0.5) / radius);
      if (k > 0) this._addFrost(p, amount * k);
    }
    this._gatherEnd();
  }

  /** Gravity well: pull dynamic pieces toward the centre, loosen light statics (< 300 kg). */
  pullSphere(center, radius, strength, dt) {
    if (!(radius > 0)) return;
    const dyn = this.dyn;
    for (let i = 0; i < dyn.length; i++) {
      const p = dyn[i];
      if (p.heldBy || p.fading || (p.combatant && p.combatant.alive)) continue;
      _v.copy(center).sub(p.position);
      const d = _v.length();
      if (d > radius || d < 0.3) continue;
      _v.multiplyScalar(1 / d);
      const k = 1 - d / radius;
      const lv = p.body.linvel(_lv);
      const toward = lv.x * _v.x + lv.y * _v.y + lv.z * _v.z;
      if (toward > 14) continue;
      const dv = strength * (0.5 + 1.5 * k) * dt;
      _imp.copy(_v).multiplyScalar(dv * p.mass);
      _rv.x = _imp.x; _rv.y = _imp.y; _rv.z = _imp.z;
      p.body.applyImpulse(_rv, true);
    }
    // loosen light statics a few times per second
    if ((this.game.time.frame + ((center.x * 13) | 0)) % 9 === 0) {
      const arr = this._gather(center, radius * 0.7);
      for (let i = 0; i < arr.length; i++) {
        const p = arr[i];
        if (!p.static || p.mass > 300 || (p.combatant && p.combatant.alive)) continue;
        this.makeDynamic(p, null, null, { key: p.position.distanceTo(center) });
      }
      this._gatherEnd();
    }
  }

  /** First piece hit by a ray (terrain occludes), or null. */
  pick(origin, dir, maxDist = 30) {
    const hit = this.game.physics?.raycast?.(origin, dir, maxDist, { groups: PICK_GROUPS });
    const o = hit && hit.owner;
    return o && o.kind === 'piece' && o.alive ? o : null;
  }

  // ================================================================== contacts (impact damage, sounds)
  _onContact(p, impulse, other) {
    const n = this._cN;
    if (n >= this._cP.length) return;
    this._cP[n] = p; this._cO[n] = other; this._cI[n] = impulse; this._cN = n + 1;
  }

  _processContacts() {
    const g = this.game, now = g.time.now, n = this._cN;
    this._cN = 0;                            // reset first: an exception below must never poison later frames
    for (let i = 0; i < n; i++) {
      const p = this._cP[i], other = this._cO[i], imp = this._cI[i];
      this._cP[i] = null; this._cO[i] = null;
      if (!p || !p.alive || p.static || !p.body) continue;
      if (now - p.lastImpactT < 0.1 && imp < p.lastImpact * 1.5) continue;
      p.lastImpactT = now; p.lastImpact = imp;
      const lv = p.body.linvel(_lv);
      _v.set(lv.x, lv.y, lv.z);
      const speed = _v.length();
      if (speed > 1e-3) _v.multiplyScalar(1 / speed); else _v.set(0, -1, 0);
      // ---- combatant hit
      const c = g.worldFX?.combatantOf?.(other);
      if (c && c !== p.combatant && c !== p.thrower && imp > 60 && !(p.lastHitTarget === c && now - p.lastHitT < 0.4)) {
        // light debris cannot hit hard (clods from a crater at your feet), and one burst of rubble is budgeted per target:
        // at most 45 impact damage per 0.6 s window, however many pieces land (one fireball used to add up to 300+).
        let dmg = clamp((imp - 60) * 0.12, 0, Math.min(45, 4 + p.mass * 0.45));
        if (!(now - c._impactT < 0.6)) { c._impactT = now; c._impactSum = 0; }
        dmg = Math.min(dmg, 45 - c._impactSum);
        if (dmg > 0.5) { c._impactSum += dmg; if (p.thrower) { c._thrownVia = p; c._thrownViaT = now; } g.worldFX.damage(c, dmg, 'impact', p.thrower || null, p.position, _v); }
        _imp.copy(_v).multiplyScalar(Math.min(imp * 0.5, (c.mass || 80) * 7));
        _imp.y = Math.max(_imp.y, 0);
        c.applyImpulse?.(_imp);
        p.lastHitTarget = c; p.lastHitT = now;
      }
      // ---- hitting a static piece (thrown debris breaks walls)
      if (other && other.kind === 'piece' && other !== p && other.alive && other.static && !(other.combatant && other.combatant.alive)) {
        const rooted = this._isRooted(other), S = this._strength(other) * (rooted ? TUNE.rootHold : 1);
        if (imp > S && !rooted) {
          other.thrower = p.thrower || other.thrower;
          _imp.copy(_v).multiplyScalar(imp * 0.5);
          this._knockLoose(other, _imp, p.position, 0);
        } else if (imp > S * 0.12) {
          // a falling trunk only dents its own stump: a third of its hp per hit at most
          const dmg = (imp / S) * 45;
          this._damage(other, rooted ? Math.min(dmg, other.maxHp * 0.34) : dmg, 'impact', p.position, p.thrower, true);
        }
      }
      // ---- self damage (brittle things shatter on hard landings)
      const m = p.material;
      const selfThr = m.strength * (m.brittle ? 0.4 : 0.9) * (p.frozen > 0.3 ? 0.5 : 1);
      if (imp > selfThr && p.volume > CV.MIN_VOLUME * 2) this._damage(p, ((imp - selfThr) / selfThr) * 60 + 5, 'impact', p.position, p.thrower, true);
      // ---- feedback
      if (p.alive && imp > Math.max(25, p.mass * 1.5) && this._fxLeft > 0) {
        const vol = clamp(Math.log10(imp) / 3.2, 0.12, 1) * (m.fx.hitVol || 1);
        if (m.fx.hit) g.audio?.play?.(m.fx.hit, p.position, { volume: vol, pitch: (m.fx.pitch || 1) * (0.85 + Math.random() * 0.3) * (p.mass < 30 ? 1.25 : p.mass > 600 ? 0.75 : 1) });
        if (imp > 250) g.particles?.burst?.(imp > 1200 ? 'dustPuff' : m.fx.burst, p.position, clamp(imp / 1500, 0.25, 1.2));
        this._fxLeft--;
      }
    }
  }

  /** Rate-limited break feedback. */
  _fx(burst, sound, pos, scale = 1, volume = 0.6, force = false) {
    if ((this._fxLeft <= 0 && !force) || this._silent) return;
    this._fxLeft--;
    const g = this.game;
    if (burst) g.particles?.burst?.(burst, pos, scale);
    if (sound && volume > 0) g.audio?.play?.(sound, pos, { volume, pitch: 0.9 + Math.random() * 0.2 });
  }

  _emitBreak(ev) {
    if (this._silent) return;
    const p = ev.piece;
    if (p) { if (p.breakEmitted) return; p.breakEmitted = true; }      // one 'piece:break' per piece
    this.game.events?.emit?.('piece:break', ev);
  }

  _markColor(p) {
    if (p.colorQueued) return;
    p.colorQueued = true;
    this._colorDirty.push(p);
  }

  // ================================================================== caps
  /** Make room in the dynamic batch for `count` new hull (or box) pieces by settling / evicting debris. */
  /** `except`: a piece that must not be evicted (the one being cut / shattered). Fading pieces go first. */
  _makeRoom(isHull, count = 1, except = null) {
    const r = this.renderer;
    for (let guard = 0; guard < count + 8; guard++) {
      const st = r.stats();
      const free = isHull ? Math.min(st.dynFree, st.dynSlotsFree) : st.dynFree;
      if (free >= count) return true;
      const v = this._worstDebris(isHull, except, true);
      if (!v) return r.canHold(0, isHull) || r.canHold(1, isHull);
      if (!v.fading && !v.small && v.volume >= TUNE.rubbleMinVolume && v.body.isSleeping() && this._canRubble(v)) this._toRubble(v);
      else { if (!v.fading) this.game.particles?.burst?.('dustPuff', v.position, 0.4); this._destroy(v); }
    }
    return r.canHold(1, isHull);
  }

  /** Room for one more rubble piece in the static batch, keeping a reserve of convex slots for cut halves. */
  _canRubble(p) {
    const b = this.renderer.batches[0];
    if (!b) return false;
    if (p.shapeKind !== 'hull') return b.nFreeInst > 64;
    return b.nFreeInst > 64 && b.nFreeSlot > (this._rubbleReserve || 0);
  }

  /** Static batch full: remove the oldest settled rubble (dust puff) until a piece of this kind fits. */
  _evictRubble(isHull) {
    const r = this.renderer;
    let n = 0;
    for (const q of this._rubble) {
      if (r.canHold(0, isHull) || n >= 4) break;
      if (!q.alive || !q.rubble || !q.static) { this._rubble.delete(q); continue; }
      if (q.structure || q.rb !== 0 || (isHull && q.rs < 0) || (q.combatant && q.combatant.alive)) continue;
      if (!this._silent) this.game.particles?.burst?.('dustPuff', q.position, Math.min(1, 0.3 + q.radius));
      this._destroy(q);
      n++;
    }
    return r.canHold(0, isHull);
  }

  _worstDebris(needHull, except = null, fadingFirst = false) {
    const pp = this.game.player?.position, now = this.game.time.now;
    let best = null, bs = -Infinity;
    for (let i = 0; i < this.dyn.length; i++) {
      const p = this.dyn[i];
      if (p === except || p.heldBy || (p.combatant && p.combatant.alive)) continue;
      if (needHull && p.rs < 0) continue;
      const s = this._evictScore(p, pp, now) + (fadingFirst && p.fading ? 2000 : 0);
      if (s > bs) { bs = s; best = p; }
    }
    return best;
  }

  _evictScore(p, pp, now) {
    const age = now - p.bornAt;
    const dist = pp ? p.position.distanceTo(pp) : 0;
    return age + dist * 0.35 + (p.small ? 25 : 0) + 6 / (1 + p.volume * 40) + (p.fading ? -1000 : 0);
  }

  _enforceCaps() {
    const over = this.dyn.length - this._fading - this.maxDynamic;
    if (over <= 0) return;
    const pp = this.game.player?.position, now = this.game.time.now;
    let left = Math.min(over, 24);
    // 1) settle sleeping big debris into rubble (invisible)
    for (let i = this.dyn.length - 1; i >= 0 && left > 0; i--) {
      const p = this.dyn[i];
      if (p.fading || p.heldBy || p.small || p.burning > 0 || (p.combatant && p.combatant.alive)) continue;
      if (p.volume >= TUNE.rubbleMinVolume && p.body.isSleeping() && this._canRubble(p)) { this._toRubble(p); left--; }
    }
    // 2) shrink-out the worst-scored debris
    while (left > 0) {
      let best = null, bs = -Infinity;
      for (let i = 0; i < this.dyn.length; i++) {
        const p = this.dyn[i];
        if (p.fading || p.heldBy || (p.combatant && p.combatant.alive)) continue;
        const s = this._evictScore(p, pp, now);
        if (s > bs) { bs = s; best = p; }
      }
      if (!best) break;
      this._startFade(best);
      left--;
    }
  }

  /** Keep awake debris at the cap: a new dynamic piece shrinks out the worst one (settles it if asleep). */
  _capOne() {
    if (this.dyn.length - this._fading < this.maxDynamic) return;
    const v = this._worstDebris(false);
    if (!v || v.fading) return;
    if (v.body.isSleeping() && !v.small && v.volume >= TUNE.rubbleMinVolume && this._canRubble(v)) this._toRubble(v);
    else this._startFade(v);
  }

  _startFade(p) {
    if (p.fading) return;
    p.fade = TUNE.fadeTime; p.fading = true;
    this._fading++;
    p.collider?.setCollisionGroups(COLLIDE.small);
    p.collider?.setActiveEvents(RAPIER.ActiveEvents.NONE);
  }

  // ================================================================== frame
  postStep(dt) {
    const g = this.game, now = g.time.now;
    this.renderer.uTime.value = now;
    if (this._pendingBreaks.length) this._processPendingBreaks();
    if (this._cN) this._processContacts();
    if (this._pendingCuts.length) this._processPendingCuts();
    this._processQueue();
    // support re-checks (a few structures per frame; wait until deferred cuts are complete)
    if (this._dirtyStructs.size && !this._pendingCuts.length) {
      let k = 0;
      for (const s of this._dirtyStructs) {
        this._dirtyStructs.delete(s);
        if (s.dirty) this._checkStructure(s);
        if (++k >= 4) break;
      }
    }
    this._updateElements(dt);
    if (this.history.count) this.history.step(now);
    // read back awake dynamic bodies
    const dyn = this.dyn, r = this.renderer, killY = WORLD.killY;
    let rubbleLeft = 8;
    for (let i = dyn.length - 1; i >= 0; i--) {
      const p = dyn[i];
      const b = p.body;
      if (p.fading) {
        p.fade -= dt;
        if (p.fade <= 0) { this._destroy(p); continue; }
        // a chunk instance lent by Actors (p.lent) shrinks in place of the hidden hull
        if (p.lent) p.lentFade = Math.max(0.02, p.fade / TUNE.fadeTime);
        else p.vis = Math.max(0.02, p.fade / TUNE.fadeTime);
        b.translation(p.position); b.rotation(p.quaternion);
        r.setMatrix(p);
        continue;
      }
      if (b.isSleeping()) {
        p.sleepT += dt;
        if (p.sleepT > TUNE.rubbleAfter && rubbleLeft > 0 && !p.heldBy && !p.small && p.burning <= 0 && p.volume >= TUNE.rubbleMinVolume
          && !(p.combatant && p.combatant.alive) && !p.timeFrozen && this._canRubble(p)) { this._toRubble(p); rubbleLeft--; }
        continue;
      }
      p.sleepT = 0;
      b.translation(p.position); b.rotation(p.quaternion);
      const y = p.position.y;
      if (!(y > killY) || Math.abs(p.position.x) > 400 || Math.abs(p.position.z) > 400) { this._destroy(p); continue; }
      r.setMatrix(p);
    }
    this._enforceCaps();
    // colour/state uploads
    const cd = this._colorDirty;
    for (let i = 0; i < cd.length; i++) { const p = cd[i]; p.colorQueued = false; if (p.alive) r.setColor(p); }
    cd.length = 0;
    // budgets for the next frame
    this._budget = TUNE.convBudget;
    this._sliceBudget = TUNE.sliceBudget;
    this._sliceMs = TUNE.sliceMs;
    this._fxLeft = TUNE.fxPerFrame;
    this._shatterBudget = TUNE.shatterBudget;
  }

  _updateElements(dt) {
    const g = this.game, now = g.time.now;
    if (this.burning.size) {
      for (const p of this.burning) {
        if (!p.alive) { this.burning.delete(p); continue; }
        const m = p.material;
        if (p.wet > 0.3 || p.frozen > 0.4) { this._extinguish(p); continue; }
        p.burning = Math.min(1, p.burning + dt * 0.3 * (0.4 + m.flammable));
        p.char = Math.min(1, p.char + dt * 0.06 * (0.5 + m.flammable));
        p.hp -= dt * (2.5 + 8 * m.flammable) * (0.4 + p.burning) * (150 / Math.max(60, p.maxHp)) * 0.5;
        if (now - p.colorT > 0.25) { p.colorT = now; this._markColor(p); }
        p.spreadT -= dt;
        if (p.spreadT <= 0) {
          p.spreadT = 0.5 + Math.random() * 0.5;
          this._spreadFire(p);
        }
        if (p.hp <= 0) this._burnOut(p);
      }
    }
    if (this._warm.size) {
      for (const p of this._warm) {
        if (!p.alive || p.burning > 0) { this._warm.delete(p); continue; }
        p.heat -= dt * 0.12;
        if (p.heat <= 0) { p.heat = 0; this._warm.delete(p); }
      }
    }
    if (this._frosty.size && (g.time.frame & 7) === 0) {
      const step = dt * 8;
      for (const p of this._frosty) {
        if (!p.alive) { this._frosty.delete(p); continue; }
        p.frozen = Math.max(0, p.frozen - step * 0.012);
        const q = Math.round(p.frozen * 7);
        if (q !== p.frostQ) { p.frostQ = q; this._markColor(p); }
        if (p.frozen <= 0) this._frosty.delete(p);
      }
    }
  }

  _spreadFire(p) {
    const g = this.game, k = p.burning;
    for (let i = 0; i < p.links.length; i++) {
      const nb = p.links[i];
      if (nb.alive && nb.material.flammable > 0 && nb.burning <= 0) this._addHeat(nb, 0.3 * k);
    }
    const arr = this._gather(p.position, p.radius + 0.7);
    for (let i = 0; i < arr.length; i++) {
      const q = arr[i];
      if (q !== p && q.burning <= 0 && q.material.flammable > 0) this._addHeat(q, 0.16 * k);
    }
    this._gatherEnd();
    // ignite grass under low burning pieces
    const t = g.terrain;
    if (t && g.fire?.ignite) {
      const h = t.heightAt(p.position.x, p.position.z);
      if (p.position.y - p.radius - h < 0.6) { _v.set(p.position.x, h, p.position.z); g.fire.ignite(_v, Math.min(2, 0.6 + p.radius), 0.5 * k, null); }
    }
  }

  /** Fully burnt: crumble into a few charred fragments + smoke. */
  _burnOut(p) {
    const g = this.game, pos = p.position.clone();
    this.burning.delete(p);
    p.burning = 0;
    g.particles?.burst?.('smokePlume', pos, Math.min(1.6, 0.5 + p.radius));
    g.particles?.burst?.('emberShower', pos, Math.min(1.2, 0.4 + p.radius * 0.5));
    if (p.volume > 0.02 && p.material.sound !== 'leaf') {
      const frags = this.shatter(p, pos, 20);            // emits 'piece:break' itself for static pieces
      for (const f of frags) { f.char = 1; f.hp = Math.min(f.hp, 20); this._markColor(f); }
    } else {
      if (p.static) this._emitBreak({ piece: p, point: pos });
      this._destroy(p);
    }
  }

  // ================================================================== misc API
  /** Remove every piece (sandbox reset). */
  /**
   * Spell time freeze (src/arsenal/lib/timefx.js): a DYNAMIC piece becomes kinematic in place (on = true) or dynamic
   * again (on = false, woken). While frozen it never settles into rubble; callers may move it with
   * body.setNextKinematicTranslation / Rotation (rewind). Returns false for static / dead pieces.
   */
  setTimeFreeze(p, on) {
    if (!p || !p.alive || !p.body || p.static) return false;
    const b = p.body;
    if (on) {
      if (p.timeFrozen) return true;
      p.timeFrozen = true;
      b.setLinvel(_lv0, false); b.setAngvel(_lv0, false);
      b.setBodyType(RAPIER.RigidBodyType.KinematicPositionBased, true);
    } else {
      if (!p.timeFrozen) return true;
      p.timeFrozen = false;
      b.setBodyType(RAPIER.RigidBodyType.Dynamic, true);
      b.wakeUp();
      p.sleepT = 0;
    }
    return true;
  }

  /** Dynamic piece -> static rubble in place now (rewind end, spells). False when it cannot (static / full batch). */
  settle(p) {
    if (!p || !p.alive || p.static || p.fading) return false;
    if (p.timeFrozen) this.setTimeFreeze(p, false);
    if (!this._canRubble(p)) return false;
    this._toRubble(p);
    return true;
  }

  clearAll() {
    const ph = this.game.physics;
    this.history.clear();
    for (const p of this.list) {
      p.alive = false;
      if (p.body) ph.removeBody(p.body);
      p.body = null; p.collider = null; p.rb = -1;
    }
    this.list.length = 0; this.dyn.length = 0;
    this.burning.clear(); this._warm.clear(); this._frosty.clear();
    this._grid.clear();
    for (const e of this._queue) { e.p = null; this._queuePool.push(e); }
    this._queue.length = 0;
    this._dirtyStructs.clear();
    this._pendingCuts.length = 0;
    for (const e of this._pendingBreaks) { e.p = null; this._breakPool.push(e); }
    this._pendingBreaks.length = 0;
    this._rubble.clear();
    for (const s of this.structures) s.pieces.clear();
    this.structures.clear();
    for (let i = 0; i < this._cN; i++) { this._cP[i] = null; this._cO[i] = null; }
    this._cN = 0;
    this._colorDirty.length = 0;
    this._fading = 0;
    this.renderer.clear();
  }

  /**
   * Remove every piece (static and dynamic, incl. pieces that broke loose and slice halves) of a structure, given as
   * the structure object or its id; the structure is forgotten. No effects. Returns the number of pieces removed.
   */
  removeStructure(s) {
    if (typeof s === 'number') { let f = null; for (const x of this.structures) if (x.id === s) { f = x; break; } s = f; }
    if (!s || typeof s !== 'object') return 0;
    let n = 0;
    const list = this.list;
    for (let i = list.length - 1; i >= 0; i--) {
      const p = list[i];
      if (p && p.alive && p.structure === s) {
        this._destroy(p); n++;          // a telekinesis hold on it ends by itself (dead target)
      }
    }
    s.pieces.clear();
    this.structures.delete(s);
    this._dirtyStructs.delete(s);
    return n;
  }

  /** Remove every dynamic piece not held by telekinesis (sandbox 「破片を消す」). Returns the count. */
  clearDebris() {
    let n = 0;
    const dyn = this.dyn;
    for (let i = dyn.length - 1; i >= 0; i--) {
      const p = dyn[i];
      if (!p || !p.alive || p.heldBy) continue;
      this._destroy(p); n++;
    }
    return n;
  }

  /** Free static instances / static hull slots / dynamic instances (capacity checks before big spawns). */
  get staticFree() { return this.renderer.stats().staticFree; }
  get hullFree() { return this.renderer.stats().staticSlotsFree; }
  get dynamicFree() { return this.maxDynamic - (this.dyn.length - this._fading); }

  stats() {
    const rs = this.renderer.stats();
    return {
      total: this.list.length, dynamic: this.dyn.length, static: this.list.length - this.dyn.length,
      slots: rs.dynSlots - rs.dynSlotsFree, burning: this.burning.size, queued: this._queue.length,
      fading: this._fading, structures: this.structures.size,
    };
  }

  _warnOnce(key, msg) { if (!this._warned[key]) { this._warned[key] = true; console.warn(msg); } }
}

const _tmpColor = new THREE.Color();
const _H2 = new Float64Array(CV.MAX_POINTS * 2 * 2);

const _OV = new Float64Array(512 * 5);
const _S2A = new Float64Array(512), _S2B = new Float64Array(512);
const _PLA = new Float64Array(512), _PLB = new Float64Array(512);
const _CL1 = new Float64Array(1024), _CL2 = new Float64Array(1024);
const _HI2 = new Int32Array(256), _HS2 = new Int32Array(512);
const BOX_EDGES = new Uint8Array([0, 1, 2, 3, 4, 5, 6, 7, 0, 2, 1, 3, 4, 6, 5, 7, 0, 4, 1, 5, 2, 6, 3, 7]);

/** Undirected edge list of a convex shape (cached on the shape). */
function shapeEdges(shape) {
  if (shape.edges) return shape.edges;
  const t = shape.t, tris = shape.tris, list = [];
  for (let i = 0; i < t; i++) for (let e = 0; e < 3; e++) {
    const a = tris[i * 3 + e], b = tris[i * 3 + (e + 1) % 3];
    if (a < b) list.push(a, b);
  }
  shape.edges = new Uint8Array(list);
  return shape.edges;
}

/** Part of a piece inside the slab lo <= n·x <= hi, projected on (u, v): vertices + edge crossings. */
function slab2D(p, P, np, nx, ny, nz, u, v, lo, hi, out) {
  let m = 0;
  for (let i = 0; i < np; i++) {
    const x = P[i * 3], y = P[i * 3 + 1], z = P[i * 3 + 2];
    const d = nx * x + ny * y + nz * z;
    if (d >= lo && d <= hi && m < 250) { out[m * 2] = u.x * x + u.y * y + u.z * z; out[m * 2 + 1] = v.x * x + v.y * y + v.z * z; m++; }
  }
  const E = p.shapeKind === 'box' ? BOX_EDGES : shapeEdges(p.shape);
  for (let k = 0; k < E.length; k += 2) {
    const i = E[k] * 3, j = E[k + 1] * 3;
    const di = nx * P[i] + ny * P[i + 1] + nz * P[i + 2], dj = nx * P[j] + ny * P[j + 1] + nz * P[j + 2];
    for (let s = 0; s < 2; s++) {
      const bound = s ? hi : lo;
      if ((di < bound) === (dj < bound) || m >= 250) continue;
      const t = (bound - di) / (dj - di);
      const x = P[i] + (P[j] - P[i]) * t, y = P[i + 1] + (P[j + 1] - P[i + 1]) * t, z = P[i + 2] + (P[j + 2] - P[i + 2]) * t;
      out[m * 2] = u.x * x + u.y * y + u.z * z; out[m * 2 + 1] = v.x * x + v.y * y + v.z * z; m++;
    }
  }
  return m;
}

function cross2(P, o, a, b) { return (P[a * 2] - P[o * 2]) * (P[b * 2 + 1] - P[o * 2 + 1]) - (P[a * 2 + 1] - P[o * 2 + 1]) * (P[b * 2] - P[o * 2]); }

/** 2D convex hull (monotone chain) of n points in P -> CCW polygon in out; returns its vertex count. */
function hull2(P, n, out) {
  if (n < 3) return 0;
  for (let i = 0; i < n; i++) _HI2[i] = i;
  for (let i = 1; i < n; i++) {
    const k = _HI2[i], kx = P[k * 2], ky = P[k * 2 + 1];
    let j = i - 1;
    while (j >= 0 && (P[_HI2[j] * 2] > kx || (P[_HI2[j] * 2] === kx && P[_HI2[j] * 2 + 1] > ky))) { _HI2[j + 1] = _HI2[j]; j--; }
    _HI2[j + 1] = k;
  }
  let m = 0;
  for (let i = 0; i < n; i++) {
    const k = _HI2[i];
    while (m >= 2 && cross2(P, _HS2[m - 2], _HS2[m - 1], k) <= 1e-12) m--;
    _HS2[m++] = k;
  }
  for (let i = n - 2, t = m + 1; i >= 0; i--) {
    const k = _HI2[i];
    while (m >= t && cross2(P, _HS2[m - 2], _HS2[m - 1], k) <= 1e-12) m--;
    _HS2[m++] = k;
  }
  m--;
  for (let i = 0; i < m; i++) { out[i * 2] = P[_HS2[i] * 2]; out[i * 2 + 1] = P[_HS2[i] * 2 + 1]; }
  return m;
}

function polyArea2(P, n) {
  let a = 0;
  for (let i = 0; i < n; i++) { const j = (i + 1) % n; a += P[i * 2] * P[j * 2 + 1] - P[j * 2] * P[i * 2 + 1]; }
  return Math.abs(a) * 0.5;
}

/** Area of the 2D convex hull of n points. */
function hullArea2(P, n) {
  const m = hull2(P, n, _PLA);
  return m >= 3 ? polyArea2(_PLA, m) : 0;
}

/** Area of the intersection of two CCW convex polygons (Sutherland–Hodgman). */
function clipArea2(A, na, B, nb) {
  let src = _CL1, dst = _CL2, n = na;
  for (let i = 0; i < na * 2; i++) src[i] = A[i];
  for (let e = 0; e < nb && n > 0; e++) {
    const ex = B[e * 2], ey = B[e * 2 + 1], fx = B[((e + 1) % nb) * 2], fy = B[((e + 1) % nb) * 2 + 1];
    const dx = fx - ex, dy = fy - ey;
    let m = 0;
    for (let i = 0; i < n; i++) {
      const j = (i + 1) % n;
      const px = src[i * 2], py = src[i * 2 + 1], qx = src[j * 2], qy = src[j * 2 + 1];
      const sp = dx * (py - ey) - dy * (px - ex), sq = dx * (qy - ey) - dy * (qx - ex);
      if (sp >= 0) { dst[m * 2] = px; dst[m * 2 + 1] = py; m++; }
      if ((sp >= 0) !== (sq >= 0)) {
        const t = sp / (sp - sq);
        dst[m * 2] = px + (qx - px) * t; dst[m * 2 + 1] = py + (qy - py) * t; m++;
      }
      if (m > 500) break;
    }
    const tmp = src; src = dst; dst = tmp; n = m;
  }
  return n >= 3 ? polyArea2(src, n) : 0;
}

function byDist(a, b) { return a._sd - b._sd; }
