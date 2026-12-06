// Chunk rig: a light bone hierarchy + sculpted chunks attached to bones, rendered through the shared ChunkRenderer
// and convertible into real physical pieces (pieces.spawnConvex with the chunk's own hull) on death / cut.
//
//   const rig = new ChunkRig(actors, actor);
//   const chest = rig.bone('chest', rig.root, 0, 1.2, 0);           // bones: local pos + Euler rx/ry/rz (order YXZ)
//   rig.add(chest, 'golem.chest', 0, 0, 0, 0, 0, 0, { tint, mat, moss, piece: 'stone', lag: 0.03, loose: true });
//   rig.glow(head, 'eye', x, y, z, color, { s, mode: GLOW.CORE });  // additive eyes / cores / halos / flames
//   rig.part(hand, 0.3, 0, -0.2, 0, 'fistL');                       // extra kinematic collider following a bone
//   rig.update(dt)        // bones -> solvers (IK) -> chunk matrices (with spring lag) -> renderer
//   rig.shatter({ center, owner, plane, burst, vel })  -> pieces[]   rig.detach(chunk, linvel, angvel, owner) -> piece
//   rig.dispose()
// Leg IK: rig.solveLimb(upper, lower, end, hipWorld, targetWorld, pole, lenA, lenB) writes the three bones' world
// transforms directly (they are "manual" bones). Gait (below) plants feet on the terrain and steps them procedurally.
import * as THREE from 'three';
import { RAPIER } from '../physics/Physics.js';
import { COLLIDE } from '../core/config.js';
import { MAT, GLOW } from './ChunkRender.js';

const _e = new THREE.Euler(0, 0, 0, 'YXZ');
const _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion();
const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _v3 = new THREE.Vector3(), _s = new THREE.Vector3();
const _x = new THREE.Vector3(), _y = new THREE.Vector3(), _z = new THREE.Vector3();
const _m = new THREE.Matrix4();
const _lin = new THREE.Vector3(), _ang = { x: 0, y: 0, z: 0 };
const _kt = { x: 0, y: 0, z: 0 };
const _col = new THREE.Color();
const WHITE = new THREE.Color(1, 1, 1);

export class Bone {
  constructor(name, parent, x, y, z) {
    this.name = name; this.parent = parent;
    this.rest = new THREE.Vector3(x, y, z);
    this.pos = new THREE.Vector3(x, y, z);      // local position (unscaled rig units = metres at scale 1)
    this.rx = 0; this.ry = 0; this.rz = 0;      // local Euler, order YXZ (yaw, pitch, roll)
    this.wp = new THREE.Vector3();              // world position
    this.wq = new THREE.Quaternion();           // world rotation
    this.manual = false;                        // world transform written by a solver (IK)
  }
}

export class ChunkRig {
  constructor(sys, actor) {
    this.sys = sys; this.game = sys.game; this.actor = actor;
    this.r = sys.renderer; this.lib = sys.lib;
    this.scale = actor.scale || 1;
    this.bones = []; this.chunks = []; this.parts = []; this.solvers = [];
    this.root = this.bone('root', null, 0, 0, 0);
    this.frost = 0; this.char = 0; this.flash = 0; this.wet = 0; this.burn = 0;
    this.glowColor = new THREE.Color(1, 0.45, 0.1);   // crack glow colour (stone layer)
    this.glowLevel = 1;                               // global multiplier (animated: pulses, wind-ups, death fade)
    this.dirty = true;                                // instance colours need rewriting
    this.first = true;
    this.fade = 1;                                    // glow layer fade (death)
  }

  bone(name, parent, x = 0, y = 0, z = 0) {
    const b = new Bone(name, parent, x, y, z);
    this.bones.push(b);
    return b;
  }

  /**
   * Attach a sculpted chunk to a bone. o: { s (uniform scale), tint (hex|Color), mat (MAT.*), moss 0..1, glow 0..1
   * (crack glow strength), piece (pieces material name, default 'stone'), lag (m, spring follow-through),
   * loose (may be knocked off by a non-lethal cut), tag }
   */
  add(bone, key, x = 0, y = 0, z = 0, rx = 0, ry = 0, rz = 0, o = {}) {
    const entry = this.lib.get(key);
    if (!entry) throw new Error(`chunk '${key}' is not defined`);
    const c = {
      layer: 0, entry, bone, pos: new THREE.Vector3(x, y, z), q: new THREE.Quaternion().setFromEuler(_e.set(rx, ry, rz)),
      s: o.s ?? 1, tint: new THREE.Color(o.tint ?? 0x8f897e), mat: o.mat ?? MAT.STONE, moss: o.moss ?? 0, glow: o.glow ?? 0.5,
      piece: o.piece || 'stone', lag: o.lag ?? 0, loose: !!o.loose, tag: o.tag || null, seed: Math.random(),
      inst: -1, alive: true, visible: true, mode: 0, gscale: 1,
      wp: new THREE.Vector3(), wq: new THREE.Quaternion(), sp: new THREE.Vector3(), sv: new THREE.Vector3(),
    };
    c.inst = this.r.alloc(0, entry);
    this.chunks.push(c);
    this.dirty = true;
    return c;
  }

  /** Additive glow chunk (eyes, cores, halos, flames). o: { s, mode: GLOW.*, level (intensity), rx, ry, rz, tag } */
  glow(bone, key, x, y, z, color, o = {}) {
    const entry = this.lib.get(key);
    if (!entry) throw new Error(`chunk '${key}' is not defined`);
    const c = {
      layer: 1, entry, bone, pos: new THREE.Vector3(x, y, z), q: new THREE.Quaternion().setFromEuler(_e.set(o.rx ?? 0, o.ry ?? 0, o.rz ?? 0)),
      s: o.s ?? 1, tint: new THREE.Color(color ?? 0xff8a30), mat: 0, moss: 0, glow: o.level ?? 1,
      piece: null, lag: 0, loose: false, tag: o.tag || null, seed: Math.random(),
      inst: -1, alive: true, visible: true, mode: o.mode ?? GLOW.CORE, gscale: 1,
      wp: new THREE.Vector3(), wq: new THREE.Quaternion(), sp: new THREE.Vector3(), sv: new THREE.Vector3(),
    };
    c.inst = this.r.alloc(1, entry);
    this.chunks.push(c);
    this.dirty = true;
    return c;
  }

  /** Extra kinematic ball collider following a bone (limbs of big actors). owner = {kind:'actorPart', combatant, part}. */
  part(bone, radius, x = 0, y = 0, z = 0, name = 'part') {
    const ph = this.game.physics;
    const body = ph.createBody(RAPIER.RigidBodyDesc.kinematicPositionBased().setTranslation(this.actor.position.x, this.actor.position.y + 1, this.actor.position.z));
    const owner = { kind: 'actorPart', combatant: this.actor, part: name };
    const collider = ph.createCollider(RAPIER.ColliderDesc.ball(radius * this.scale).setCollisionGroups(COLLIDE.actor), body, owner);
    const p = { bone, body, collider, owner, off: new THREE.Vector3(x, y, z), name, radius: radius * this.scale };
    this.parts.push(p);
    return p;
  }

  removePart(p) {
    const i = this.parts.indexOf(p);
    if (i < 0) return;
    this.parts.splice(i, 1);
    this.game.physics.removeBody(p.body);
  }

  // ------------------------------------------------------------------ per-frame
  /** World transforms of all non-manual bones (parents are always created before their children). */
  updateBones() {
    const S = this.scale, bones = this.bones;
    for (let i = 0; i < bones.length; i++) {
      const b = bones[i];
      if (b.manual) continue;
      _q.setFromEuler(_e.set(b.rx, b.ry, b.rz));
      const p = b.parent;
      if (!p) { b.wq.copy(_q); b.wp.copy(b.pos); continue; }       // root: pos is the world position
      b.wq.multiplyQuaternions(p.wq, _q);
      b.wp.copy(b.pos).multiplyScalar(S).applyQuaternion(p.wq).add(p.wp);
    }
  }

  update(dt) {
    this.updateBones();
    for (let i = 0; i < this.solvers.length; i++) this.solvers[i](dt);
    const r = this.r, S = this.scale, chunks = this.chunks, first = this.first;
    const dirty = this.dirty;
    for (let i = 0; i < chunks.length; i++) {
      const c = chunks[i];
      if (!c.alive || c.inst < 0) continue;
      const b = c.bone;
      c.wq.multiplyQuaternions(b.wq, c.q);
      c.wp.copy(c.pos).multiplyScalar(S).applyQuaternion(b.wq).add(b.wp);
      if (c.lag > 0 && !first && dt > 0) {
        // underdamped spring: heavy stones trail the skeleton and settle with a little overshoot
        const sp = c.sp, sv = c.sv, h = Math.min(dt, 1 / 50);
        sv.x += ((c.wp.x - sp.x) * 620 - sv.x * 30) * h; sv.y += ((c.wp.y - sp.y) * 620 - sv.y * 30) * h; sv.z += ((c.wp.z - sp.z) * 620 - sv.z * 30) * h;
        sp.x += sv.x * h; sp.y += sv.y * h; sp.z += sv.z * h;
        _v.subVectors(sp, c.wp);
        const d = _v.length(), max = c.lag * S;
        if (d > max) { sp.copy(c.wp).addScaledVector(_v, max / d); sv.multiplyScalar(0.6); }
      } else c.sp.copy(c.wp);
      const sc = c.s * S * c.gscale;
      r.setMatrix(c.layer, c.inst, _m.compose(c.sp, c.wq, _s.set(sc, sc, sc)));
      if (dirty) this._writeColor(c);
    }
    this.dirty = false; this.first = false;
    // part colliders follow their bones
    for (let i = 0; i < this.parts.length; i++) {
      const p = this.parts[i];
      _v.copy(p.off).multiplyScalar(S).applyQuaternion(p.bone.wq).add(p.bone.wp);
      _kt.x = _v.x; _kt.y = _v.y; _kt.z = _v.z;
      p.body.setNextKinematicTranslation(_kt);
    }
  }

  _writeColor(c) {
    const r = this.r;
    if (c.layer === 1) {
      const k = c.glow * this.glowLevel * this.fade;
      r.setColor(1, c.inst, c.tint.r * k, c.tint.g * k, c.tint.b * k, c.mode + c.seed * 0.9);
      return;
    }
    // wet / burning: the shader darkens, cools and glosses the surface (sheen + running streaks) or lets embers crawl
    // over it, so the tint stays as is (2048 x 0 dry, 1 wet, 2 burning; the two exclude each other)
    const wb = this.wet > 0.5 ? 2048 : this.burn > 0.5 ? 4096 : 0;
    const a = c.mat + 8 * Math.round(c.moss * 3) + 32 * Math.round(Math.min(1, this.frost) * 7) + 256 * Math.round(Math.min(1, this.char) * 7) + wb + Math.min(0.95, this.flash);
    r.setColor(0, c.inst, c.tint.r, c.tint.g, c.tint.b, a);
    const k = c.glow * this.glowLevel;
    r.setGlow(c.inst, this.glowColor.r * k, this.glowColor.g * k, this.glowColor.b * k, c.seed);
  }

  /** Status tints (0..1). Marks colours dirty only on a visible change. */
  setState(frost, char, flash, wet = 0, burn = 0) {
    const f = Math.round(Math.min(1, frost) * 7), ch = Math.round(Math.min(1, char) * 7), fl = Math.round(Math.min(0.95, flash) * 20), w = Math.round(wet * 4) + (burn > 0.5 ? 8 : 0);
    if (f !== this._f || ch !== this._c || fl !== this._fl || w !== this._w) { this._f = f; this._c = ch; this._fl = fl; this._w = w; this.dirty = true; }
    this.frost = frost; this.char = char; this.flash = flash; this.wet = wet; this.burn = burn;
  }
  setGlowLevel(v) { if (Math.abs(v - this.glowLevel) > 0.03) { this.glowLevel = v; this.dirty = true; } }
  setGlowColor(color) { this.glowColor.set(color); this.dirty = true; }

  setVisible(c, v) { if (c.inst >= 0 && c.alive && c.visible !== v) { c.visible = v; this.r.setVisible(c.layer, c.inst, v); } }

  // ------------------------------------------------------------------ IK
  /**
   * Two-bone IK. Writes world transforms of `upper` (at the hip), `lower` (at the knee) and `end` (at the foot).
   * Bone-local -Y runs along each segment; `pole` (unit) is the direction the knee points.
   */
  solveLimb(upper, lower, end, hip, target, pole, a, b, endQuat) {
    a *= this.scale; b *= this.scale;
    _v.subVectors(target, hip);
    let L = _v.length();
    if (L < 1e-4) { _v.set(0, -1, 0); L = 1e-4; }
    _v.multiplyScalar(1 / L);
    const Lc = Math.min(Math.max(L, Math.abs(a - b) + 0.01), a + b - 0.005);
    const cosA = (a * a + Lc * Lc - b * b) / (2 * a * Lc);
    const proj = a * cosA, h = a * Math.sqrt(Math.max(0, 1 - cosA * cosA));
    _v2.copy(pole).addScaledVector(_v, -pole.dot(_v));
    if (_v2.lengthSq() < 1e-6) _v2.set(0, 0, -1);
    _v2.normalize();
    _v3.copy(hip).addScaledVector(_v, proj).addScaledVector(_v2, h);            // knee
    upper.wp.copy(hip);
    this._aim(upper.wq, _x.subVectors(_v3, hip).normalize(), _v2);
    lower.wp.copy(_v3);
    end.wp.copy(hip).addScaledVector(_v, Lc);
    this._aim(lower.wq, _x.subVectors(end.wp, _v3).normalize(), _v2);
    if (endQuat) end.wq.copy(endQuat);
  }

  /** Quaternion whose local -Y maps to `dir` and whose local -Z leans toward `fwd`. */
  _aim(out, dir, fwd) {
    _y.copy(dir).negate();
    _z.copy(fwd).negate(); _z.addScaledVector(_y, -_z.dot(_y));
    if (_z.lengthSq() < 1e-6) _z.set(0, 0, 1).addScaledVector(_y, -_y.z);
    _z.normalize();
    _x.crossVectors(_y, _z);
    _m.makeBasis(_x, _y, _z);
    return out.setFromRotationMatrix(_m);
  }

  // ------------------------------------------------------------------ conversion to physical pieces
  /** Turn one chunk into a dynamic piece with the same hull. Returns the piece (or null). */
  detach(c, linvel = null, angvel = null, owner = null) {
    if (!c.alive) return null;
    c.alive = false;
    // hidden chunks (a brute's un-ripped boulder, an archer's unloaded bolt) vanish instead of becoming debris
    if (c.visible === false) { if (c.inst >= 0) this.r.release(c.layer, c.inst); c.inst = -1; return null; }
    const g = this.game;
    let piece = null;
    if (c.layer === 0 && c.entry.hull && g.pieces?.spawnConvex) {
      const sc = c.s * this.scale;
      let pts = c.entry.hull;
      if (Math.abs(sc - 1) > 1e-3) { pts = new Float32Array(pts.length); for (let i = 0; i < pts.length; i++) pts[i] = c.entry.hull[i] * sc; }
      _col.copy(c.tint);
      if (this.char > 0.2) _col.multiplyScalar(1 - 0.6 * Math.min(1, this.char));
      try {
        piece = g.pieces.spawnConvex({ points: pts, pos: c.sp, quat: c.wq, material: c.piece, static: false, linvel, angvel, color: _col }) || null;
      } catch (e) { g.reportError('actors.detach', e); piece = null; }
      if (piece && typeof piece === 'object' && piece.kind === 'piece') {
        if (owner) piece.thrower = owner;
        this.sys.trackPiece(piece, linvel);
        if (this.frost > 0.3 && 'frozen' in piece) piece.frozen = Math.min(1, this.frost);
        // the debris keeps this chunk's sculpted look: its instance follows the piece (Actors.adoptChunk)
        if (this.sys.adoptChunk?.(piece, c, sc, this)) { c.inst = -1; return piece; }
      } else piece = null;
    }
    this.r.release(c.layer, c.inst);
    c.inst = -1;
    return piece;
  }

  /**
   * Convert every remaining stone chunk into physical debris.
   * o: { center (Vector3), owner, vel (Vector3 added to all), burst (m/s outward), plane (THREE.Plane: halves fly apart
   * and crossing pieces are sliced), spin }. Glow chunks are kept (they fade via rig.fade) — call dispose() later.
   */
  shatter(o = {}) {
    const g = this.game, out = [];
    const center = o.center || this.root.wp, burst = o.burst ?? 2.2, spin = o.spin ?? 3;
    for (const c of this.chunks) {
      if (!c.alive || c.layer !== 0) continue;
      _lin.subVectors(c.sp, center);
      const d = _lin.length() || 1;
      _lin.multiplyScalar((burst * (0.5 + Math.random() * 0.7)) / d);
      _lin.y += 0.8 + Math.random() * 1.2;
      if (o.vel) _lin.add(o.vel);
      if (o.plane) _lin.addScaledVector(o.plane.normal, (o.plane.distanceToPoint(c.sp) >= 0 ? 1 : -1) * 1.6);
      _ang.x = (Math.random() - 0.5) * spin * 2; _ang.y = (Math.random() - 0.5) * spin * 2; _ang.z = (Math.random() - 0.5) * spin * 2;
      const p = this.detach(c, _lin, _ang, o.owner || null);
      if (p) out.push(p);
    }
    if (o.plane && g.pieces?.slicePiece) {
      for (const p of out) {
        if (!p.alive || Math.abs(o.plane.distanceToPoint(p.position)) > p.radius * 0.8) continue;
        try { g.pieces.slicePiece(p, o.plane, { owner: o.owner || null, separation: 1.8 }); } catch (e) { g.reportError('actors.slice', e); }
      }
    }
    for (const p of this.parts) g.physics.removeBody(p.body);
    this.parts.length = 0;
    return out;
  }

  /** Free every render instance and collider. */
  dispose() {
    for (const c of this.chunks) { if (c.inst >= 0) this.r.release(c.layer, c.inst); c.inst = -1; c.alive = false; }
    for (const p of this.parts) this.game.physics.removeBody(p.body);
    this.parts.length = 0; this.chunks.length = 0;
  }
}

// ------------------------------------------------------------------ procedural gait with planted feet
const _home = new THREE.Vector3(), _hip = new THREE.Vector3(), _pole = new THREE.Vector3(), _fq = new THREE.Quaternion();
const _Y = new THREE.Vector3(0, 1, 0);

/**
 * Feet stay planted on the ground while the body moves; a foot that falls too far behind its home position swings
 * forward in an arc (never both feet of the same group at once). Legs are solved with two-bone IK every frame.
 *   legs: [{ hip: Bone (joint under the pelvis), upper, lower, foot: manual Bones, a, b (segment lengths),
 *            hx, hz (stance offset of the foot in root space), group: 0|1 }]
 *   o: { stepLen, stepTime, lift, poleZ (-1 knees forward, +1 backward), poleOut (sideways splay), onStep(leg) }
 */
export class Gait {
  constructor(actor, rig, legs, o = {}) {
    this.actor = actor; this.rig = rig; this.legs = legs;
    this.stepLen = o.stepLen ?? 0.7; this.stepTime = o.stepTime ?? 0.3; this.lift = o.lift ?? 0.16;
    this.poleZ = o.poleZ ?? -1; this.poleOut = o.poleOut ?? 0; this.poleY = o.poleY ?? 0.15; this.onStep = o.onStep || null;
    this.footY = o.footY ?? 0;          // sole thickness: foot bone sits this far above the ground
    this.spread = 0;                    // 0..1 how far the feet are from home (drives the pelvis drop)
    this.sway = 0;                      // -1..1 weight shift toward the planted side
    this.stepping = 0;
    for (const l of legs) {
      l.upper.manual = l.lower.manual = l.foot.manual = true;
      l.plant = new THREE.Vector3(); l.from = new THREE.Vector3(); l.to = new THREE.Vector3(); l.cur = new THREE.Vector3();
      l.t = 1; l.moving = false; l.init = false;
    }
    rig.solvers.push((dt) => this.solve(dt));
  }

  _homeOf(l, lead, out) {
    const a = this.actor, S = this.rig.scale, s = Math.sin(a.yaw), c = Math.cos(a.yaw);
    // root space -> world (forward = -Z rotated by yaw)
    out.set(a.position.x + (l.hx * c + l.hz * s) * S + a.velocity.x * lead, 0, a.position.z + (-l.hx * s + l.hz * c) * S + a.velocity.z * lead);
    out.y = a.groundAt(out.x, out.z);
    return out;
  }

  /** Snap all feet to their home positions (spawn / teleport). */
  reset() { for (const l of this.legs) { this._homeOf(l, 0, l.plant); l.cur.copy(l.plant); l.moving = false; l.t = 1; l.init = true; } }

  solve(dt) {
    const a = this.actor, rig = this.rig, S = rig.scale;
    const speed = Math.hypot(a.velocity.x, a.velocity.z);
    const stepLen = this.stepLen * S * (0.75 + Math.min(1, speed / (a.def.speed || 2)) * 0.5);
    const stepTime = this.stepTime / (1 + Math.min(1.2, speed * 0.12));
    let movingGroup0 = false, movingGroup1 = false, spread = 0, sway = 0, nMoving = 0;
    for (const l of this.legs) if (l.moving) { nMoving++; if (l.group) movingGroup1 = true; else movingGroup0 = true; }
    for (const l of this.legs) {
      if (!l.init) { this._homeOf(l, 0, l.plant); l.cur.copy(l.plant); l.init = true; }
      if (l.moving) {
        l.t += dt / stepTime;
        const t = Math.min(1, l.t), e = t * t * (3 - 2 * t);
        this._homeOf(l, stepTime * 0.9, _home);                         // keep chasing the moving body
        l.to.lerp(_home, Math.min(1, dt * 12));
        l.cur.lerpVectors(l.from, l.to, e);
        l.cur.y = l.from.y + (l.to.y - l.from.y) * e + Math.sin(Math.PI * t) * this.lift * S;
        if (t >= 1) {
          l.moving = false; l.plant.copy(l.to); l.plant.y = a.groundAt(l.plant.x, l.plant.z); l.cur.copy(l.plant);
          if (this.onStep) this.onStep(l, speed);
        }
      } else {
        this._homeOf(l, 0.1, _home);
        const dx = _home.x - l.plant.x, dz = _home.z - l.plant.z, d = Math.hypot(dx, dz);
        spread += Math.min(1, d / (stepLen * 0.8));
        const otherMoving = l.group ? movingGroup0 : movingGroup1;
        const sameMoving = l.group ? movingGroup1 : movingGroup0;
        const idle = speed < 0.15;
        if ((d > stepLen * 0.5 && !otherMoving && (!sameMoving || this.legs.length > 2)) || d > stepLen * 1.5 || (idle && d > 0.14 * S && nMoving === 0)) {
          l.moving = true; l.t = 0; l.from.copy(l.plant);
          this._homeOf(l, stepTime * 0.9, l.to);
          if (!idle && d > 1e-3) { l.to.x += (dx / d) * stepLen * 0.42; l.to.z += (dz / d) * stepLen * 0.42; l.to.y = a.groundAt(l.to.x, l.to.z); }
          if (l.group) movingGroup1 = true; else movingGroup0 = true;
          nMoving++;
        }
        l.plant.y = a.groundAt(l.plant.x, l.plant.z);                   // terrain may deform under a planted foot
        l.cur.copy(l.plant);
        sway += l.hx > 0 ? 1 : -1;
      }
    }
    const nLegs = this.legs.length;
    if (!nLegs) {                       // every leg lost (e.g. both Colossus leg cores): relax, nothing to solve
      this.spread += (0 - this.spread) * Math.min(1, dt * 10);
      this.sway = 0; this.stepping = 0;
      return;
    }
    this.spread += (Math.min(1, spread / nLegs) - this.spread) * Math.min(1, dt * 10);
    this.sway += (Math.max(-1, Math.min(1, sway)) * (nMoving ? 1 : 0) - this.sway) * Math.min(1, dt * 7);
    this.stepping = nMoving;
    // IK
    const s = Math.sin(a.yaw), c = Math.cos(a.yaw);
    _fq.setFromAxisAngle(_Y, a.yaw);
    for (const l of this.legs) {
      _hip.copy(l.hip.wp);
      const out = this.poleOut * (l.hx > 0 ? 1 : -1);
      _pole.set(out * c + this.poleZ * s, this.poleY, -out * s + this.poleZ * c).normalize();
      _home.copy(l.cur); _home.y += this.footY * S;
      rig.solveLimb(l.upper, l.lower, l.foot, _hip, _home, _pole, l.a, l.b, _fq);
    }
  }
}
