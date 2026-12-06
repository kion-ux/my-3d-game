// Rapier wrapper: world, stepping, owner registry, events and scene queries.
// Rules (see docs/CONTRACTS.md): never mutate the world inside query callbacks; never touch a
// removed body/collider wrapper; always go through removeBody/removeCollider here.
import * as THREE from 'three';
import RAPIER from '@dimforge/rapier3d-simd-compat';
import { WORLD, COLLIDE } from '../core/config.js';
import { clamp } from '../core/math.js';

export { RAPIER };

const _ray = { origin: { x: 0, y: 0, z: 0 }, dir: { x: 0, y: 1, z: 0 } };
const _v = { x: 0, y: 0, z: 0 };
const _q = { x: 0, y: 0, z: 0, w: 1 };
const IDENT_Q = { x: 0, y: 0, z: 0, w: 1 };

export class Physics {
  constructor(game) {
    this.game = game;
    this.world = null;
    this.eq = null;
    this.owners = new Map();          // collider.handle -> owner object
    this.forceEvents = [];            // reused buffers: [h1, h2, impulse] flattened
    // one closure for the whole session (no per-step / per-event allocation); impulse = force * dt (N·s)
    this._onForceEv = (ev) => {
      this.forceEvents.push(ev.collider1(), ev.collider2(), ev.totalForceMagnitude() * this.world.timestep);
    };
    this.collisionEvents = [];        // [h1, h2, started]
    this.stepCount = 0;
    this.lastStepMs = 0;
    this.hit = { collider: null, owner: null, point: new THREE.Vector3(), normal: new THREE.Vector3(), distance: 0 };
    this._ballShapes = new Map();
    this._overlap = [];
    this.dead = false;
  }

  async init() {
    await RAPIER.init();
    this.RAPIER = RAPIER;
    this._prewarm();
    this.world = new RAPIER.World({ x: 0, y: WORLD.gravity, z: 0 });
    this.world.timestep = 1 / 72;
    this.eq = new RAPIER.EventQueue(true);
    this.ray = new RAPIER.Ray({ x: 0, y: 0, z: 0 }, { x: 0, y: 1, z: 0 });
  }

  /** Warm the WASM tier-up so the first real step does not hitch (measured 40 ms cold). */
  _prewarm() {
    const w = new RAPIER.World({ x: 0, y: -9.81, z: 0 });
    w.createCollider(RAPIER.ColliderDesc.cuboid(20, 0.5, 20).setTranslation(0, -0.5, 0));
    for (let i = 0; i < 120; i++) {
      const b = w.createRigidBody(RAPIER.RigidBodyDesc.dynamic().setTranslation((i % 10) - 5, 1 + Math.floor(i / 10) * 0.6, 0));
      w.createCollider(RAPIER.ColliderDesc.cuboid(0.25, 0.25, 0.25), b);
    }
    for (let i = 0; i < 40; i++) fastStep(w, null);
    w.free();
  }

  setGravityScale(s) { this.world.gravity.y = WORLD.gravity * s; }

  /** Advance the simulation by dt (variable step, clamped). Collect events, then dispatch them. */
  step(dt) {
    if (this.dead) return;
    const w = this.world;
    w.timestep = clamp(dt, 1 / 144, 1 / 40);
    const t0 = performance.now();
    try {
      fastStep(w, this.eq);
    } catch (e) {
      this.dead = true;
      this.game.reportError('physics.step (world is now dead)', e);
      return;
    }
    this.stepCount++;
    const fe = this.forceEvents; fe.length = 0;
    const ce = this.collisionEvents; ce.length = 0;
    this.eq.drainCollisionEvents((h1, h2, started) => { ce.push(h1, h2, started); });
    this.eq.drainContactForceEvents(this._onForceEv);   // stride 3: [h1, h2, impulse]
    this.lastStepMs = performance.now() - t0;
    this._dispatch();
  }

  _dispatch() {
    const fe = this.forceEvents, owners = this.owners;
    for (let i = 0; i < fe.length; i += 3) {
      const a = owners.get(fe[i]), b = owners.get(fe[i + 1]);
      const impulse = fe[i + 2];
      if (a && a.onContactForce) this._safe(a, 'onContactForce', impulse, b, fe[i + 1]);
      if (b && b.onContactForce) this._safe(b, 'onContactForce', impulse, a, fe[i]);
    }
    const ce = this.collisionEvents;
    for (let i = 0; i < ce.length; i += 3) {
      const a = owners.get(ce[i]), b = owners.get(ce[i + 1]);
      const started = ce[i + 2];
      if (a && a.onCollision) this._safe(a, 'onCollision', b, started, ce[i + 1]);
      if (b && b.onCollision) this._safe(b, 'onCollision', a, started, ce[i]);
    }
  }

  _safe(o, fn, x, y, z) {
    try { o[fn](x, y, z); } catch (e) { this.game.reportError(`physics ${fn} (${o.kind || '?'})`, e); }
  }

  // ---------------------------------------------------------------- registry
  register(collider, owner) { this.owners.set(collider.handle, owner); return collider; }
  unregister(collider) { if (collider) this.owners.delete(collider.handle); }
  ownerOf(colliderOrHandle) {
    if (colliderOrHandle == null) return null;
    const h = typeof colliderOrHandle === 'number' ? colliderOrHandle : colliderOrHandle.handle;
    return this.owners.get(h) || null;
  }

  // ---------------------------------------------------------------- creation helpers
  createBody(desc) { return this.world.createRigidBody(desc); }
  createCollider(desc, body, owner) {
    const c = this.world.createCollider(desc, body);
    if (owner) this.owners.set(c.handle, owner);
    return c;
  }

  /** Fast O(1) body removal (also removes its colliders/joints and their owner entries). Safe to call twice. */
  removeBody(body) {
    if (!body) return false;
    const w = this.world, bodies = w.bodies, colliders = w.colliders, raw = bodies.raw, h = body.handle;
    if (!raw.contains(h)) return false;
    const n = raw.rbNumColliders(h);
    for (let i = 0; i < n; i++) {
      const ch = raw.rbCollider(h, i);
      this.owners.delete(ch);
      colliders.unmap(ch);
    }
    w.impulseJoints.forEachJointHandleAttachedToRigidBody(h, (jh) => w.impulseJoints.unmap(jh));
    w.multibodyJoints.forEachJointHandleAttachedToRigidBody(h, (jh) => w.multibodyJoints.unmap(jh));
    raw.remove(h, w.islands.raw, colliders.raw, w.softBodies.raw, w.impulseJoints.raw, w.multibodyJoints.raw);
    bodies.map.delete(h);
    return true;
  }

  removeCollider(collider, wakeUp = true) {
    if (!collider || !collider.isValid()) return;
    this.owners.delete(collider.handle);
    this.world.removeCollider(collider, wakeUp);
  }

  // ---------------------------------------------------------------- queries (see world freshness rule: last step)
  /**
   * Ray cast. dir must be normalized. Returns this.hit (reused!) or null. Copy fields you keep.
   * opts: { groups, excludeCollider, excludeBody, solid=true, flags, predicate(collider)->bool }
   */
  raycast(origin, dir, maxDist, opts) {
    const r = this.ray;
    r.origin.x = origin.x; r.origin.y = origin.y; r.origin.z = origin.z;
    r.dir.x = dir.x; r.dir.y = dir.y; r.dir.z = dir.z;
    const o = opts || EMPTY;
    const res = this.world.castRayAndGetNormal(r, maxDist, o.solid !== false, o.flags, o.groups, o.excludeCollider, o.excludeBody, o.predicate);
    if (!res) return null;
    const hit = this.hit;
    hit.collider = res.collider;
    hit.owner = this.owners.get(res.collider.handle) || null;
    hit.distance = res.timeOfImpact;
    hit.point.set(origin.x + dir.x * res.timeOfImpact, origin.y + dir.y * res.timeOfImpact, origin.z + dir.z * res.timeOfImpact);
    hit.normal.set(res.normal.x, res.normal.y, res.normal.z);
    return hit;
  }

  _ball(r) {
    const key = Math.round(r * 100);
    let s = this._ballShapes.get(key);
    if (!s) { s = new RAPIER.Ball(key / 100); this._ballShapes.set(key, s); }
    return s;
  }

  /**
   * Colliders overlapping a sphere. Returns a reused array of colliders (copy if you keep it).
   * Safe to mutate the world after this returns (we collect first).
   */
  overlapSphere(center, radius, groupsFilter, flags) {
    const out = this._overlap; out.length = 0;
    _v.x = center.x; _v.y = center.y; _v.z = center.z;
    this.world.intersectionsWithShape(_v, IDENT_Q, this._ball(radius), (c) => { out.push(c); return true; }, flags, groupsFilter);
    return out;
  }

  /** Owners (deduplicated) overlapping a sphere. Returns a new Set. */
  ownersInSphere(center, radius, groupsFilter) {
    const set = new Set();
    const cols = this.overlapSphere(center, radius, groupsFilter);
    for (let i = 0; i < cols.length; i++) { const o = this.owners.get(cols[i].handle); if (o) set.add(o); }
    return set;
  }

  /** Sphere cast along dir (normalized) up to maxDist. Returns {collider, owner, distance, point, normal} or null (new object). */
  sphereCast(origin, dir, radius, maxDist, groupsFilter, excludeBody) {
    _v.x = origin.x; _v.y = origin.y; _v.z = origin.z;
    const vel = { x: dir.x, y: dir.y, z: dir.z };
    const res = this.world.castShape(_v, IDENT_Q, vel, this._ball(radius), 0, maxDist, true, undefined, groupsFilter, undefined, excludeBody);
    if (!res) return null;
    return {
      collider: res.collider, owner: this.owners.get(res.collider.handle) || null, distance: res.time_of_impact,
      point: new THREE.Vector3(res.witness1.x, res.witness1.y, res.witness1.z),
      normal: new THREE.Vector3(res.normal1.x, res.normal1.y, res.normal1.z),
    };
  }

  /** Character controller factory (KinematicCharacterController). Caller owns it; free with removeCharacterController. */
  createCharacterController(offset = 0.02) {
    const cc = this.world.createCharacterController(offset);
    cc.setUp({ x: 0, y: 1, z: 0 });
    cc.setMaxSlopeClimbAngle(50 * Math.PI / 180);
    cc.setMinSlopeSlideAngle(35 * Math.PI / 180);
    cc.enableAutostep(0.45, 0.15, false);
    cc.enableSnapToGround(0.3);
    cc.setApplyImpulsesToDynamicBodies(true);
    cc.setCharacterMass(80);
    return cc;
  }

  stats() {
    const w = this.world;
    let awake = 0;
    w.forEachActiveRigidBody(() => { awake++; });
    return { bodies: w.bodies.len(), colliders: w.colliders.len(), awake, stepMs: this.lastStepMs };
  }
}

const EMPTY = {};
export { COLLIDE };

/** World.step without the O(n) soft-body bookkeeping scan (bit-identical, see docs). */
export function fastStep(w, eq, hooks) {
  w.physicsPipeline.step(w.gravity, w.integrationParameters, w.islands, w.broadPhase, w.narrowPhase,
    w.bodies, w.colliders, w.softBodies, w.impulseJoints, w.multibodyJoints, w.ccdSolver, eq, hooks);
}

/** Copy a Rapier rotation into a THREE.Quaternion etc. */
export const tmpRapierVec = _v;
export const tmpRapierQuat = _q;
