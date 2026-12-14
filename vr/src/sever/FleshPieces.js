// Physical "flesh" pieces produced by dismemberment (see Sever.js, docs/CONTRACTS.md §15).
//
// A flesh piece = one sliced mesh component (slice.js) in its own LOCAL frame (origin = its centroid) + one dynamic
// Rapier body with a convex-hull collider (hull of a decimated point set, ≤ 24 points via Convex.makeShape; thin
// pancake slices get a rounded hull so they never explode or tunnel). Pieces never carry gameplay state.
//
// Rendering: one BatchedMesh per source material (the avatar's own materials are shared, not cloned) + one shared
// cap BatchedMesh with the cross-section shader. Each piece adds one geometry per material group, so the whole flesh
// system costs (#distinct materials + 1) draw calls per eye, whatever the piece count. Instance colour of the cap
// batch packs per-piece state: r = ember glow (0..1, 'magic' mode cools it over 2 s), g = seared (0 flesh, 1 seared).
//
// Lifetime: ≤ MAX_LIVE pieces (oldest dissolve first), pieces dissolve ~25 s after they spawned (sooner once asleep
// for a while is NOT done: players like to look at what they cut), dissolving = 0.5 s shrink + embers, then the
// geometry ranges and the body are released. clear() removes everything at once.
//
// Physics owner protocol: collider owner = the piece ({kind:'flesh', alive, position, mass, radius, body, ...}).
// Sever forwards worldFX impulses / explosions / gravity wells to applyImpulseSphere / pullSphere.
import * as THREE from 'three';
import { RAPIER } from '../physics/Physics.js';
import { COLLIDE, GROUP, groups } from '../core/config.js';

// pieces of the local player's own body never touch the player's capsule (they spawn inside it and would be launched)
const DEBRIS_NO_PLAYER = groups(GROUP.DEBRIS, 0xffff & ~GROUP.PLAYER);
// spilled organs (gore G4) start inside their host piece: they only touch the ground and buildings, never other debris
const ORGAN_GROUPS = groups(GROUP.SMALL, GROUP.TERRAIN | GROUP.STATIC);
import * as CV from '../destruct/Convex.js';
import { ANAT_GLSL } from '../char/avatar/materials.js';

export const FLESH = {
  maxLive: 28,          // live pieces (oldest dissolve first)
  life: 25,             // s until a piece dissolves
  fadeTime: 0.5,        // s shrink-out
  density: 1010,        // kg/m³
  minThickness: 0.035,  // m: thinner hulls are rounded up to this
  smallVolume: 0.0008,  // m³: smaller pieces use the cosmetic collision group (no pushing the player)
  glowTime: 2.0,        // s: 'magic' ember rim cooling time
  maxDv: 26,            // m/s clamp of one impulse
};

const CAP = Symbol('cap');      // sentinel in piece.materials: resolved to the shared cap material

const _m = new THREE.Matrix4(), _s = new THREE.Vector3(), _p = new THREE.Vector3(), _q = new THREE.Quaternion();
const _v = new THREE.Vector3(), _v2 = new THREE.Vector3(), _c = new THREE.Color();
const _lv = { x: 0, y: 0, z: 0 }, _rv = { x: 0, y: 0, z: 0 };
const UP = new THREE.Vector3(0, 1, 0);

let _nextId = 1;

class FleshPiece {
  constructor() {
    this.id = _nextId++;
    this.kind = 'flesh';
    this.alive = true;
    this.body = null; this.collider = null;
    this.mesh = null;                 // { positions, normals, uvs, parts, indices, groups } in the local frame
    this.materials = null;            // material per materialIndex (CAP sentinel for the cap index)
    this.capIndex = 0;
    this.slots = [];                  // [{ batch, geo, inst }]
    this.position = new THREE.Vector3();
    this.quaternion = new THREE.Quaternion();
    this.mass = 1; this.volume = 0; this.radius = 0.1; this.size = 0.1;
    this.bornAt = 0; this.fading = false; this.fade = 0; this.glow = 0; this.seared = 0;
    this.tris = 0;
    this.combatant = null; this.thrower = null; this.heldBy = null;
    this.sourceAvatar = null;
    this.capMode = 'full';
    // gore G4: anatomy record (src/sever/anatomy.js) when the piece carries bones / organs CPU-side, group indices,
    // organ = a spilled organ (drawn with the anatomy material), anatVerts = anatomy vertices held (pool accounting)
    this.anat = null; this.anatIndex = -1; this.cavIndex = -1; this.organ = false; this.anatVerts = 0;
  }
}

/** One BatchedMesh for one material, with grow / compact on demand. */
class Batch {
  constructor(sys, material, isCap) {
    this.sys = sys; this.material = material; this.isCap = isCap;
    // material batches hold LOD0 body pieces (~27.5k tris per body): start large enough that the first cuts of a
    // body do not reallocate inside the cut frame; the cap batch only holds small cap fans
    this.verts = isCap ? 16384 : 49152; this.indices = isCap ? 49152 : 147456; this.maxInst = 72;
    this.liveVerts = 0; this.liveIndices = 0;   // vertices / indices of live geometries (what optimize() keeps)
    this.sizes = new Map();                    // gid -> [nv, ni]
    this.bm = new THREE.BatchedMesh(this.maxInst, this.verts, this.indices, material);
    this.bm.frustumCulled = false; this.bm.perObjectFrustumCulled = false; this.bm.sortObjects = false;
    this.bm.name = isCap ? 'flesh-cap' : 'flesh-' + (material.name || material.type);
    this.bm.renderOrder = 0;
    this.bm.visible = isCap;                   // material batches draw only while they hold pieces (add / remove)
    this.count = 0;
    sys.root.add(this.bm);
  }
  add(geo) {
    const nv = geo.attributes.position.count, ni = geo.index.count;
    const bm = this.bm;
    if (bm.unusedVertexCount < nv || bm.unusedIndexCount < ni) {
      // compaction only helps when the live data plus the new piece fit; otherwise grow directly (no wasted
      // full-buffer compaction + re-upload in the cut frame)
      if (this.verts - this.liveVerts >= nv && this.indices - this.liveIndices >= ni) bm.optimize();
      if (bm.unusedVertexCount < nv || bm.unusedIndexCount < ni) {
        let v = this.verts, i = this.indices;
        while (v - (this.verts - bm.unusedVertexCount) < nv) v *= 2;
        while (i - (this.indices - bm.unusedIndexCount) < ni) i *= 2;
        bm.setGeometrySize(v, i); this.verts = v; this.indices = i;
      }
    }
    if (bm.instanceCount >= this.maxInst) { this.maxInst *= 2; bm.setInstanceCount(this.maxInst); }
    const gid = bm.addGeometry(geo);
    const inst = bm.addInstance(gid);
    this.sizes.set(gid, [nv, ni]);
    this.liveVerts += nv; this.liveIndices += ni;
    this.count++;
    bm.visible = true;
    return { gid, inst };
  }
  remove(gid, inst) {
    try { this.bm.deleteInstance(inst); } catch (e) { /* already gone */ }
    try { this.bm.deleteGeometry(gid); } catch (e) { /* already gone */ }
    const sz = this.sizes.get(gid);
    if (sz) { this.liveVerts -= sz[0]; this.liveIndices -= sz[1]; this.sizes.delete(gid); }
    this.count--;
    if (this.count <= 0 && !this.isCap) {
      // empty: stop drawing it (saves per-eye program/texture setup) and reset the buffer cursor (nothing to copy)
      this.count = 0;
      this.bm.visible = false;
      this.bm.optimize();
    }
  }
  dispose() { this.sys.root.remove(this.bm); this.bm.dispose(); }
}

export class FleshPieces {
  constructor(game) {
    this.game = game;
    this.list = [];
    this.batches = new Map();         // material -> Batch
    this.root = new THREE.Group(); this.root.name = 'flesh';
    this.capMaterial = null;
    this.capBatch = null;
    this.maxLive = FLESH.maxLive;
    this.spawned = 0; this.dissolved = 0;
    this.anatVerts = 0;               // anatomy vertices held by live pieces (Sever: pool limit -> painted fallback)
  }

  init(scene) {
    scene?.add?.(this.root);
    this.capMaterial = makeCapMaterial();
    this.capBatch = new Batch(this, this.capMaterial, true);
    // the colour texture must exist before the first render (program variant USE_BATCHING_COLOR): add a hidden seed
    const seed = new THREE.BufferGeometry();
    seed.setAttribute('position', new THREE.BufferAttribute(new Float32Array(9), 3));
    seed.setAttribute('normal', new THREE.BufferAttribute(new Float32Array([0, 1, 0, 0, 1, 0, 0, 1, 0]), 3));
    seed.setAttribute('uv', new THREE.BufferAttribute(new Float32Array(6), 2));
    seed.setIndex([0, 1, 2]);
    const s = this.capBatch.add(seed);
    this.capBatch.bm.setColorAt(s.inst, _c.setRGB(0, 0, 0));
    this.capBatch.bm.setVisibleAt(s.inst, false);
    this._seed = s;
  }

  _batch(material) {
    if (material === CAP) return this.capBatch;
    let b = this.batches.get(material);
    if (!b) { b = new Batch(this, material, false); this.batches.set(material, b); }
    return b;
  }

  /**
   * Spawn a piece from a sliced component whose positions are in the frame (framePos, frameQuat).
   * The component arrays are taken over (recentred in place). opts: { materials (array per materialIndex, the cap
   * index holds anything — it is replaced by the cap), capIndex, capMode 'full'|'magic', linvel, angvel, owner,
   * sourceAvatar, glow (0..1), noPlayer (never collides with the player capsule) }. Returns the piece or null (degenerate).
   */
  spawn(comp, framePos, frameQuat, opts = {}) {
    const g = this.game, ph = g.physics;
    if (!ph?.world || ph.dead) return null;
    const cx = comp.centroid[0], cy = comp.centroid[1], cz = comp.centroid[2];
    // ---- collider shape (local, around the centroid)
    const hp = comp.hullPoints, hn = (hp.length / 3) | 0;
    const loc = new Float32Array(hp.length);
    for (let i = 0; i < hn; i++) { loc[i * 3] = hp[i * 3] - cx; loc[i * 3 + 1] = hp[i * 3 + 1] - cy; loc[i * 3 + 2] = hp[i * 3 + 2] - cz; }
    const shape = CV.makeShape(loc, hn, null, 0, { minVolume: 1e-9 });
    if (!shape) return null;
    // ---- recentre the render mesh
    const P = comp.positions;
    for (let i = 0; i < P.length; i += 3) { P[i] -= cx; P[i + 1] -= cy; P[i + 2] -= cz; }
    const p = new FleshPiece();
    p.mesh = { positions: P, normals: comp.normals, uvs: comp.uvs, parts: comp.parts, indices: comp.indices, groups: comp.groups };
    if (comp.renderGroups) { p.mesh.renderGroups = comp.renderGroups; p.mesh.elementOf = comp.elementOf; }
    if (opts.anat && comp.elementOf) {
      p.anat = opts.anat; p.anatIndex = opts.anatIndex ?? -1; p.cavIndex = opts.cavIndex ?? -1; p.organ = !!(opts.organ || comp.organ);
      p.anatVerts = comp.organ ? comp.verts | 0 : comp.innerVerts | 0;
      this.anatVerts += p.anatVerts;
    }
    p.capIndex = opts.capIndex ?? 0;
    p.materials = opts.materials ? opts.materials.slice() : [];
    p.materials[p.capIndex] = CAP;
    p.capMode = opts.capMode || 'full';
    p.seared = p.capMode === 'magic' ? 1 : 0;
    p.glow = p.capMode === 'magic' ? (opts.glow ?? 1) : 0;
    p.volume = comp.volume;
    p.mass = Math.max(p.organ ? 0.02 : 0.2, comp.volume * (p.organ ? 1050 : FLESH.density));
    p.radius = shape.radius + Math.hypot(shape.ox, shape.oy, shape.oz);
    p.size = Math.max(comp.max[0] - comp.min[0], comp.max[1] - comp.min[1], comp.max[2] - comp.min[2]);
    p.tris = comp.tris;
    p.thrower = opts.owner || null;
    p.sourceAvatar = opts.sourceAvatar || null;
    p.noPlayer = !!opts.noPlayer;
    p.bornAt = g.time?.now ?? 0;
    // gore G7: owning actor (sever.clear({source})), pinned remains (FIXED body: practice body), corpse / life (Sever.makeCorpse)
    p.source = opts.source || null; p.fixed = !!opts.fixed; p.corpse = false; p.life = 0; p.pinned = false;
    // world transform of the centroid
    const fq = frameQuat || _q.identity();
    _p.set(cx, cy, cz).applyQuaternion(fq);
    if (framePos) _p.add(framePos);
    p.position.copy(_p); p.quaternion.copy(fq);
    // ---- physics
    const bd = (p.fixed ? RAPIER.RigidBodyDesc.fixed() : RAPIER.RigidBodyDesc.dynamic()).setTranslation(_p.x, _p.y, _p.z).setRotation(fq)
      .setLinearDamping(p.organ ? 1.2 : 0.08).setAngularDamping(p.organ ? 1.5 : 0.5).setCcdEnabled(true);
    if (opts.linvel && !p.fixed) bd.setLinvel(opts.linvel.x, opts.linvel.y, opts.linvel.z);
    if (opts.angvel && !p.fixed) bd.setAngvel(opts.angvel);
    const body = ph.createBody(bd);
    const minW = CV.minWidth(shape);
    let cd = null;
    if (minW < FLESH.minThickness) cd = RAPIER.ColliderDesc.roundConvexHull(shape.pts, (FLESH.minThickness - minW) * 0.5);
    if (!cd) cd = RAPIER.ColliderDesc.convexHull(shape.pts);
    if (!cd) { ph.removeBody(body); return null; }
    cd.setTranslation(shape.ox, shape.oy, shape.oz).setMass(p.mass).setFriction(p.organ ? 1.4 : 0.9).setRestitution(p.organ ? 0.0 : 0.04)
      .setCollisionGroups(p.organ ? ORGAN_GROUPS : p.volume < FLESH.smallVolume ? COLLIDE.small : opts.noPlayer ? DEBRIS_NO_PLAYER : COLLIDE.debris);
    let col = null;
    try { col = ph.createCollider(cd, body, p); } catch (e) { col = null; }
    if (!col) { ph.removeBody(body); return null; }
    p.body = body; p.collider = col;
    // ---- render
    this._addRender(p);
    this.list.push(p);
    this.spawned++;
    this._enforceCap();
    return p;
  }

  _addRender(p) {
    const m = p.mesh;
    // renderGroups (gore G4): the anatomy inside a piece and the cavity group are not drawn as such
    const groups = m.renderGroups || (m.groups && m.groups.length ? m.groups : [{ start: 0, count: m.indices.length, materialIndex: 0 }]);
    _m.compose(p.position, p.quaternion, _s.set(1, 1, 1));
    for (const gr of groups) {
      const mat = p.materials[gr.materialIndex] ?? (gr.materialIndex === p.capIndex ? CAP : p.materials[0]);
      if (!mat) continue;
      const geo = subGeometry(m, gr.start, gr.count);
      if (!geo) continue;
      const batch = this._batch(mat);
      let slot;
      try { slot = batch.add(geo); } catch (e) { this.game.reportError?.('sever: flesh batch add', e); continue; }
      batch.bm.setMatrixAt(slot.inst, _m);
      if (batch.isCap) batch.bm.setColorAt(slot.inst, _c.setRGB(p.glow, p.seared, p.anat ? 1 : 0));
      p.slots.push({ batch, gid: slot.gid, inst: slot.inst });
    }
  }

  /** Remove a piece (dissolve = false: immediately, no effects). */
  remove(p, dissolve = true) {
    if (!p || !p.alive) return;
    if (dissolve) { if (!p.fading) { p.fading = true; p.fade = 0; this._dissolveFx(p); } return; }
    this._destroy(p);
  }

  _destroy(p) {
    if (!p.alive) return;
    p.alive = false;
    this.anatVerts -= p.anatVerts; p.anatVerts = 0;
    for (const s of p.slots) s.batch.remove(s.gid, s.inst);
    p.slots.length = 0;
    if (p.body) this.game.physics?.removeBody?.(p.body);
    p.body = null; p.collider = null; p.mesh = null;
    const i = this.list.indexOf(p);
    if (i >= 0) this.list.splice(i, 1);
  }

  _dissolveFx(p) {
    const ps = this.game.particles;
    if (!ps) return;
    const n = Math.min(10, 2 + Math.round(p.size * 14));
    ps.emit?.('ember', p.position, n, { radius: Math.min(0.3, p.size * 0.5) });
    if (p.size > 0.15) ps.emit?.('smoke', p.position, 1, { size: [0.2, 0.35], alpha: 0.25 });
    this.dissolved++;
  }

  _enforceCap() {
    let live = 0;
    for (const p of this.list) if (!p.fading) live++;
    // gore G7: the oldest NON-corpse pieces dissolve first (pinned remains last of all), then corpses
    for (let pass = 0; pass < 3 && live > this.maxLive; pass++) {
      for (let i = 0; i < this.list.length && live > this.maxLive; i++) {
        const p = this.list[i];
        if (p.fading) continue;
        if (pass === 0 && (p.corpse || p.pinned)) continue;
        if (pass === 1 && p.pinned) continue;
        this.remove(p, true); live--;
      }
    }
  }

  /** gore G7: seared channel of a piece's caps (fire-death corpse: dry, charred cross-sections). */
  setSeared(p, v) {
    p.seared = v;
    for (const s of p.slots) if (s.batch.isCap) s.batch.bm.setColorAt(s.inst, _c.setRGB(p.glow, p.seared, p.anat ? 1 : 0));
  }

  /** Lifetimes, dissolve shrink, ember glow cooling. */
  update(dt) {
    const now = this.game.time?.now ?? 0;
    for (let i = this.list.length - 1; i >= 0; i--) {
      const p = this.list[i];
      if (!p.fading && now - p.bornAt > (p.life || FLESH.life)) this.remove(p, true);
      if (p.fading) {
        p.fade += dt / FLESH.fadeTime;
        if (p.fade >= 1) { this._destroy(p); continue; }
        this._writeMatrix(p);
      }
      if (p.glow > 0) {
        p.glow = Math.max(0, p.glow - dt / FLESH.glowTime);
        for (const s of p.slots) if (s.batch.isCap) s.batch.bm.setColorAt(s.inst, _c.setRGB(p.glow, p.seared, p.anat ? 1 : 0));
      }
    }
  }

  /** Sync transforms from the bodies (after the physics step). Removes pieces that fell out of the world. */
  postStep() {
    for (let i = this.list.length - 1; i >= 0; i--) {
      const p = this.list[i];
      const b = p.body;
      if (!b) continue;
      if (b.isSleeping() && !p.fading) continue;
      const t = b.translation(), r = b.rotation();
      p.position.set(t.x, t.y, t.z); p.quaternion.set(r.x, r.y, r.z, r.w);
      if (t.y < -40) { this._destroy(p); continue; }
      // safety net against heightfield tunnelling (thin fast pieces): put it back on the ground
      const ter = this.game.terrain;
      if (ter && ter.inside?.(t.x, t.z)) {
        const gy = ter.heightAt(t.x, t.z);
        if (t.y < gy - 0.25) {
          _rv.x = t.x; _rv.y = gy + Math.min(0.3, p.radius); _rv.z = t.z;
          b.setTranslation(_rv, true); _rv.x = 0; _rv.y = 0; _rv.z = 0; b.setLinvel(_rv, true);
          p.position.y = _rv.y = gy + Math.min(0.3, p.radius);
        }
      }
      this._writeMatrix(p);
    }
  }

  _writeMatrix(p) {
    const k = p.fading ? Math.max(0.001, 1 - p.fade * p.fade) : 1;
    _m.compose(p.position, p.quaternion, _s.set(k, k, k));
    for (const s of p.slots) s.batch.bm.setMatrixAt(s.inst, _m);
  }

  /** Velocity change (m/s at the centre, falls off linearly) for pieces in a sphere. Mirrors pieces.applyImpulseSphere. */
  applyImpulseSphere(center, radius, impulse, opts = {}) {
    if (!(radius > 0) || !(impulse > 0)) return 0;
    const dir = opts.dir || null, coneCos = opts.coneCos ?? 0.5, up = opts.up ?? 0.15;
    let n = 0;
    for (const p of this.list) {
      if (!p.body || p.fading) continue;
      _v.copy(p.position).sub(center);
      const d = _v.length(), dd = Math.max(0, d - p.radius * 0.6);
      if (dd > radius) continue;
      if (d > 1e-4) _v.multiplyScalar(1 / d); else _v.copy(UP);
      if (dir && _v.dot(dir) < coneCos && d > p.radius) continue;
      const k = 1 - dd / radius;
      _v2.copy(dir || _v).multiplyScalar(1 - up).addScaledVector(UP, up).normalize();
      const dv = Math.min(FLESH.maxDv, impulse * k);
      _rv.x = _v2.x * dv * p.mass; _rv.y = _v2.y * dv * p.mass; _rv.z = _v2.z * dv * p.mass;
      p.body.applyImpulse(_rv, true);
      if (opts.owner) p.thrower = opts.owner;
      n++;
    }
    return n;
  }

  /** Gravity-well pull (velocity change toward the centre). */
  pullSphere(center, radius, strength, dt) {
    if (!(radius > 0)) return;
    for (const p of this.list) {
      if (!p.body || p.fading) continue;
      _v.copy(center).sub(p.position);
      const d = _v.length();
      if (d > radius || d < 0.3) continue;
      _v.multiplyScalar(1 / d);
      const lv = p.body.linvel(_lv);
      if (lv.x * _v.x + lv.y * _v.y + lv.z * _v.z > 14) continue;
      const dv = strength * (0.5 + 1.5 * (1 - d / radius)) * dt;
      _rv.x = _v.x * dv * p.mass; _rv.y = _v.y * dv * p.mass; _rv.z = _v.z * dv * p.mass;
      p.body.applyImpulse(_rv, true);
    }
  }

  forEachInSphere(center, radius, cb) {
    for (let i = this.list.length - 1; i >= 0; i--) {
      const p = this.list[i];
      if (p.alive && !p.fading && p.position.distanceTo(center) <= radius + p.radius) cb(p);
    }
  }

  /** Remove everything immediately; empty material batches are disposed (the cap batch stays). */
  clear() {
    for (let i = this.list.length - 1; i >= 0; i--) this._destroy(this.list[i]);
    for (const [m, b] of this.batches) { b.dispose(); this.batches.delete(m); }
  }

  liveCount() { let n = 0; for (const p of this.list) if (!p.fading) n++; return n; }
  /** Live spilled organ pieces (gore G4). */
  organCount() { let n = 0; for (const p of this.list) if (p.organ && !p.fading) n++; return n; }

  stats() {
    let tris = 0;
    for (const p of this.list) tris += p.tris;
    let dc = this.list.length ? 1 : 0;
    for (const b of this.batches.values()) if (b.count > 0) dc++;
    return { pieces: this.list.length, live: this.liveCount(), tris, drawCalls: dc, batches: this.batches.size + 1, spawned: this.spawned, dissolved: this.dissolved, organs: this.organCount(), anatVerts: this.anatVerts };
  }
}

/** Compact BufferGeometry for one material group of a piece mesh (only the referenced vertices). */
function subGeometry(m, start, count) {
  if (count < 3) return null;
  const I = m.indices, nv = (m.positions.length / 3) | 0;
  const remap = new Int32Array(nv).fill(-1);
  let k = 0;
  for (let j = start; j < start + count; j++) if (remap[I[j]] < 0) remap[I[j]] = k++;
  const pos = new Float32Array(k * 3), nrm = new Float32Array(k * 3), uv = new Float32Array(k * 2);
  const P = m.positions, N = m.normals, U = m.uvs;
  for (let v = 0; v < nv; v++) {
    const r = remap[v];
    if (r < 0) continue;
    pos[r * 3] = P[v * 3]; pos[r * 3 + 1] = P[v * 3 + 1]; pos[r * 3 + 2] = P[v * 3 + 2];
    nrm[r * 3] = N[v * 3]; nrm[r * 3 + 1] = N[v * 3 + 1]; nrm[r * 3 + 2] = N[v * 3 + 2];
    if (U) { uv[r * 2] = U[v * 2]; uv[r * 2 + 1] = U[v * 2 + 1]; }
  }
  const idx = new Uint32Array(count);
  for (let j = 0; j < count; j++) idx[j] = remap[I[start + j]];
  const geo = new THREE.BufferGeometry();
  geo.setAttribute('position', new THREE.BufferAttribute(pos, 3));
  geo.setAttribute('normal', new THREE.BufferAttribute(nrm, 3));
  geo.setAttribute('uv', new THREE.BufferAttribute(uv, 2));
  geo.setIndex(new THREE.BufferAttribute(idx, 1));
  return geo;
}

/**
 * Shared cross-section material (Phong, wet). Cap UVs are planar and normalised to the cut loop (|uv| ≈ 0 at the
 * loop's centroid, ≈ 1 at its farthest rim point; see slice.js), so |d position| / |d uv| (screen derivatives) gives
 * the loop radius in metres and uv * radius the metric position on the cap. Body cuts (Sever: slice capDist) also
 * encode each cap vertex's distance to the rim in its normal length (2 + d; plain caps keep 1). Layers, all metric:
 *  skin + dermis line and a subcutaneous fat ring at the rim, marbled muscle with fascia lines, darker organ mottling
 *  on torso-sized loops, a bone (ivory cortex + red marrow) at the centre of limb / neck-sized loops, wet specular
 *  break-up and a fine bump. Instance colour: r = ember glow, g = seared (0/1).
 *  seared : charcoal with a glowing ember rim that cools (r -> 0), matte
 * Double-sided: a filled pocket (mouth cavity) is seen from inside through the open mouth.
 */
export function makeCapMaterial() {
  const mat = new THREE.MeshPhongMaterial({ color: 0xffffff, specular: 0x4a3030, shininess: 40, side: THREE.DoubleSide, name: 'flesh-cap' });
  mat.onBeforeCompile = (sh) => {
    sh.vertexShader = sh.vertexShader
      .replace('#include <common>', '#include <common>\nvarying vec2 vCapUv;\nvarying float vCapE;\nvarying float vCapT;')
      .replace('#include <uv_vertex>', `#include <uv_vertex>
	vCapUv = uv;
	float capL = length( normal );
	// gore G4: |n| = 2 + rim distance (body cap) | 2 + 2 * (1 + tissue) (inner cap) | 32 (cavity of a spilled organ)
	vCapT = capL > 1.5 ? floor( ( capL - 2.0 ) * 0.5 + 0.01 ) : 0.0;
	vCapE = capL > 1.5 ? ( vCapT > 0.5 ? 0.0 : capL - 2.0 ) : -1.0;`);
    sh.fragmentShader = sh.fragmentShader
      .replace('#include <common>', `#include <common>
varying vec2 vCapUv;
varying float vCapE;
varying float vCapT;
${ANAT_GLSL}
float capHash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float capNoise(vec2 p) { vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(capHash(i), capHash(i + vec2(1, 0)), f.x), mix(capHash(i + vec2(0, 1)), capHash(i + vec2(1, 1)), f.x), f.y); }`)
      .replace('#include <color_fragment>', `
	float capGlow = 0.0, capSear = 0.0, capAn = 0.0;
	// the batching colour reaches the FRAGMENT stage as vColor under USE_COLOR_ALPHA (three only defines
	// USE_BATCHING_COLOR in the vertex stage)
#if defined( USE_COLOR_ALPHA ) || defined( USE_COLOR )
	capGlow = vColor.r; capSear = vColor.g; capAn = step( 0.5, vColor.b );
#endif
	vec3 capDx = dFdx( vViewPosition ), capDy = dFdy( vViewPosition );
	vec2 capUx = dFdx( vCapUv ), capUy = dFdy( vCapUv );
	float capRad = clamp( sqrt( ( dot( capDx, capDx ) + dot( capDy, capDy ) ) / max( dot( capUx, capUx ) + dot( capUy, capUy ), 1e-14 ) ), 0.004, 0.6 );
	vec2 capQ = vCapUv * capRad;
	float capD = length( capQ );
	float capE = vCapE >= 0.0 ? vCapE : max( 1.0 - length( vCapUv ), 0.0 ) * capRad * 0.6;
	float capN1 = capNoise( capQ * 78.0 ), capN2 = capNoise( capQ * 222.0 + 5.1 );
	float capN = capN1 * 0.6 + capN2 * 0.4;
	vec2 capW = mat2( 0.8, -0.6, 0.6, 0.8 ) * capQ;
	float capFas = 1.0 - smoothstep( 0.012, 0.05, abs( capNoise( capW * 31.0 + 7.3 ) * 0.62 + capNoise( capW.yx * 67.0 + 1.9 ) * 0.38 - 0.5 ) );
	vec3 capCol = mix( vec3( 0.29, 0.03, 0.025 ), vec3( 0.36, 0.05, 0.038 ), capN1 ) * ( 0.72 + 0.56 * capN );
	capCol = mix( capCol, vec3( 0.46, 0.24, 0.2 ), capFas * 0.35 );
	// pieces that carry real anatomy (instance colour b) show the true bone / organ sections instead of painted ones
	float capOrg = smoothstep( 0.45, 0.8, capNoise( capQ * 13.0 + 2.7 ) ) * smoothstep( 0.1, 0.16, capRad ) * ( 1.0 - capAn );
	capCol = mix( capCol, vec3( 0.13, 0.022, 0.028 ) * ( 0.8 + 0.4 * capN2 ), capOrg * 0.8 );
	float capFatT = clamp( capRad * 0.09, 0.0035, 0.016 ) * ( 0.75 + 0.5 * capN2 );
	float capFat = 1.0 - smoothstep( capFatT * 0.75, capFatT, capE );
	capCol = mix( capCol, vec3( 0.58, 0.42, 0.2 ) * ( 0.85 + 0.3 * capN1 ), capFat );
	capCol = mix( capCol, vec3( 0.5, 0.2, 0.14 ), 1.0 - smoothstep( 0.0011, 0.002, capE ) );
	capCol = mix( capCol, vec3( 0.46, 0.27, 0.19 ), 1.0 - smoothstep( 0.0003, 0.0008, capE ) );
	float capRb = clamp( capRad * 0.22, 0.004, 0.015 );
	float capBone = ( 1.0 - smoothstep( capRb - 0.0007, capRb + 0.0003, capD ) ) * ( 1.0 - smoothstep( 0.095, 0.125, capRad ) ) * ( 1.0 - capAn );
	float capMarrow = 1.0 - smoothstep( capRb * 0.5, capRb * 0.64, capD );
	capCol = mix( capCol, mix( vec3( 0.6, 0.52, 0.4 ) * ( 0.88 + 0.24 * capN2 ), vec3( 0.3, 0.075, 0.045 ) * ( 0.7 + 0.6 * capN2 ), capMarrow ), capBone );
	float capWet = 0.0;
	if ( vCapT > 0.5 ) {
		// inner cap (gore G4): a true section of one anatomy element; |uv| 0 core .. 1 rim of its loop
		float capR = clamp( length( vCapUv ), 0.0, 1.0 );
		float capRimM = ( 1.0 - capR ) * capRad;              // metres to the element's surface
		float capTs = vCapT - 1.0;
		capFat = 0.0; capOrg = 0.0; capFas = 0.0;
		if ( vCapT > 14.5 ) {
			// cavity left by a spilled organ: dark wet hollow, a thin glossy rim
			capCol = mix( vec3( 0.05, 0.006, 0.005 ), vec3( 0.2, 0.03, 0.025 ), smoothstep( 0.2, 1.0, capR ) ) * ( 0.75 + 0.5 * capN );
			capBone = 0.0; capWet = 1.0;
		} else if ( capTs < 0.5 ) {
			// bone: ivory cortex ring + red marrow with trabecular noise
			// cortex: >= 2.6 mm or the outer third of the section; inside: spongy bone, pink-tan with red pores (reads
			// as bone next to the dark muscle, not as more meat)
			float capCort = max( smoothstep( 0.0034, 0.0024, capRimM ), smoothstep( 0.4, 0.3, 1.0 - capR ) );
			float capPore = smoothstep( 0.45, 0.75, capNoise( capQ * 900.0 ) );
			vec3 capMar = mix( vec3( 0.62, 0.36, 0.24 ), vec3( 0.36, 0.07, 0.05 ), capPore ) * ( 0.85 + 0.3 * capNoise( capQ * 260.0 + 1.3 ) );
			capCol = mix( capMar, anatColor( 0.0 ) * ( 0.9 + 0.2 * capN2 ), capCort );
			capCol = mix( capCol, vec3( 0.55, 0.45, 0.32 ), smoothstep( 0.0007, 0.0, capRimM ) );
			capBone = capCort; capWet = 0.25;
		} else {
			vec3 capB = anatColor( capTs ) * 0.85 * ( 0.82 + 0.3 * capN1 );
			if ( capTs < 1.5 ) capB = mix( capB, vec3( 0.1, 0.03, 0.03 ), smoothstep( 0.62, 0.5, capR ) );
			else if ( capTs < 2.5 ) capB = mix( vec3( 0.74, 0.5, 0.48 ) * ( 0.92 + 0.12 * capN2 ), vec3( 0.4, 0.24, 0.25 ), clamp( smoothstep( 0.005, 0.0025, capRimM ) + 0.35 * ( 1.0 - smoothstep( 0.02, 0.07, abs( capNoise( capQ * 60.0 ) - 0.5 ) ) ), 0.0, 1.0 ) );
			else if ( capTs < 3.5 ) capB = mix( capB, vec3( 0.05, 0.004, 0.004 ), smoothstep( 0.42, 0.3, length( vCapUv - vec2( 0.12, -0.08 ) ) ) * 0.9 );
			else if ( capTs < 4.5 ) capB = mix( capB * 1.15, vec3( 0.2, 0.05, 0.05 ), 0.6 * smoothstep( 0.35, 0.7, capNoise( capQ * 700.0 ) ) );
			else if ( capTs < 5.5 ) capB *= 0.8 + 0.35 * smoothstep( 0.3, 0.7, capNoise( capQ * 160.0 ) );
			else if ( capTs < 7.5 ) { capB = mix( capB, vec3( 0.36, 0.1, 0.08 ), smoothstep( 0.75, 0.6, capR ) * 0.6 ); capB = mix( capB, vec3( 0.07, 0.025, 0.015 ), smoothstep( 0.6, 0.48, capR ) ); }
			else if ( capTs < 8.5 ) capB = mix( capB * 1.25, vec3( 0.09, 0.012, 0.01 ), smoothstep( 0.62, 0.4, capR ) * smoothstep( 0.35, 0.6, capNoise( vec2( atan( vCapUv.y, vCapUv.x ) * 2.0, capR ) ) ) );
			else if ( capTs < 9.5 ) capB = mix( capB, vec3( 0.09, 0.0, 0.004 ), smoothstep( 0.7, 0.55, capR ) );
			else capB = mix( capB, vec3( 0.32, 0.3, 0.28 ), smoothstep( 0.85, 0.5, capR ) );
			capCol = mix( capB, capB * 0.55, smoothstep( 0.0016, 0.0004, capRimM ) );
			capBone = 0.0; capWet = anatWet( capTs );
		}
	}
	vec3 capChar = mix( vec3( 0.045, 0.04, 0.037 ), vec3( 0.09, 0.08, 0.07 ), capBone ) * ( 0.7 + 0.6 * capN );
	diffuseColor.rgb = mix( capCol, capChar, capSear );`)
      .replace('#include <specularmap_fragment>', `float specularStrength = mix( vCapT > 0.5 ? capWet * ( 0.5 + 0.5 * capN2 ) : ( 0.4 + 0.6 * capN2 ) * ( 1.0 - 0.5 * capBone ), 0.06, capSear );`)
      .replace('#include <normal_fragment_maps>', `#include <normal_fragment_maps>
	{
		// fine wet bump (muscle fibres, fascia ridges, raised bone), metric height
		float capH = ( capN2 * 0.5 + capN1 * 0.5 - capFas * 0.6 + capBone * 1.2 ) * 0.0007 * ( 1.0 - capSear * 0.5 );
		vec3 capR1 = cross( -capDy, normal ), capR2 = cross( normal, -capDx );
		float capDet = dot( -capDx, capR1 ) * faceDirection;
		vec3 capGrad = sign( capDet ) * ( dFdx( capH ) * capR1 + dFdy( capH ) * capR2 );
		normal = normalize( abs( capDet ) * normal - capGrad );
	}`)
      .replace('#include <emissivemap_fragment>', `#include <emissivemap_fragment>
	float capRimW = clamp( capRad * 0.12, 0.003, 0.012 );
	float capRim = ( 1.0 - smoothstep( capRimW * 0.2, capRimW, capE ) ) * ( 0.55 + 0.45 * capN );
	totalEmissiveRadiance += vec3( 1.0, 0.32, 0.06 ) * capSear * capGlow * ( capRim * 2.2 + 0.05 * capN );`);
  };
  mat.customProgramCacheKey = () => 'flesh-cap-v3';
  return mat;
}
