// Deformable heightfield terrain: one render mesh (vertex colours from per-vertex state),
// one Rapier heightfield collider (rebuilt on change), per-vertex gameplay state
// (grass fuel, scorch, wet, frozen, soil type). All state arrays share the vertex grid:
// index = iz * N + ix, N = res + 1, world x = -size/2 + ix * cell, z = -size/2 + iz * cell.
import * as THREE from 'three';
import { WORLD, COLLIDE } from '../core/config.js';
import { clamp, clamp01, fbm2, lerp, smoothstep, hash2 } from '../core/math.js';
import { RAPIER } from '../physics/Physics.js';
import { patchTerrainMaterial, visualTier } from './skyShared.js';
import { TerrainShade } from './terrainShade.js';

export const SOIL = { GRASS: 0, DIRT: 1, ROCK: 2, SAND: 3, PATH: 4, RIVERBED: 5 };
// "Ember-dusk storybook" palette (sRGB hex). Visual-only constants owned by the world-visuals system.
const SOIL_COLORS = [0x5b8a3c, 0x7a5636, 0x8a8174, 0xc8b27f, 0xae8d5f, 0x5a6656].map((c) => new THREE.Color(c));
const GRASS_COL = new THREE.Color(0x58893a), GRASS_DRY = new THREE.Color(0xb5a24b), GRASS_LUSH = new THREE.Color(0x44773b);
const SCORCH = new THREE.Color(0x272019), ASH = new THREE.Color(0x585049), SNOW = new THREE.Color(0xe4f1f8), MUD = new THREE.Color(0x3d3024);
const _c = new THREE.Color(), _c2 = new THREE.Color();
const MAX_RECTS = 4;                       // dirty rects kept per frame (see _touchRect)
const RECT_SLACK = 12;                     // a touch within this many vertices of a rect grows that rect
const _rectScratch = new Int32Array(MAX_RECTS * 4);
const H_MIN = WORLD.killY + 5, H_MAX = 45; // deformation limits: above killY, below the bounds-wall top (y = 60)
/** New height nh for a vertex at h0, kept inside [H_MIN, H_MAX] (a vertex already outside never moves further out). */
const clampH = (h0, nh) => (nh < H_MIN ? Math.max(nh, Math.min(h0, H_MIN)) : nh > H_MAX ? Math.min(nh, Math.max(h0, H_MAX)) : nh);

export class Terrain {
  constructor(game) {
    this.game = game;
    this.size = WORLD.size;
    this.res = WORLD.res;
    this.N = this.res + 1;
    this.cell = this.size / this.res;
    this.half = this.size / 2;
    this.waterLevel = WORLD.waterLevel;
    const n = this.N * this.N;
    this.h = new Float32Array(n);          // heights (m)
    this.base = new Float32Array(n);       // original heights (for "repair" / sandbox reset)
    this.grass = new Float32Array(n);      // 0..1 grass coverage / fuel
    this.scorch = new Float32Array(n);     // 0..1 burnt
    this.wet = new Float32Array(n);        // 0..1
    this.frozen = new Float32Array(n);     // 0..1 frost / snow
    this.soil = new Uint8Array(n);
    this.tint = new Float32Array(n);       // per-vertex colour variation (static)
    this.mesh = null;
    this.collider = null;
    this.shade = null;                     // baked contact occlusion + sun shadows of the static pieces (terrainShade.js)
    // up to MAX_RECTS dirty rects (vertex index space): two small edits far apart in one frame refresh two small
    // regions instead of one map-wide box. _dirty = the rect touched last (fast path for coherent strokes).
    this._rects = [];
    for (let k = 0; k < MAX_RECTS; k++) this._rects.push({ x0: 1e9, z0: 1e9, x1: -1, z1: -1 });
    this._nRects = 0;
    this._dirty = this._rects[0];
    this._hf = null;                       // reused heightfield buffer (Rapier copies it into WASM)
    this.updateSeq = 0;                    // increments once per update() that refreshed anything
    this._colliderDirty = false;
    this.version = 0;                      // increments when heights change (grass etc. can follow)
    this.stateVersion = 0;                 // increments when per-vertex state changes
    this.owner = { kind: 'terrain', terrain: this };
    this.listeners = [];                   // fn(x0,z0,x1,z1) called after a region changed
  }

  init(scene) {
    this._buildMesh();
    scene.add(this.mesh);
    this._addBounds();
    this.shade = new TerrainShade(this.game, this);
  }

  // ------------------------------------------------------------------ coordinates
  ix(x) { return (x + this.half) / this.cell; }
  iz(z) { return (z + this.half) / this.cell; }
  xOf(ix) { return -this.half + ix * this.cell; }
  zOf(iz) { return -this.half + iz * this.cell; }
  inside(x, z) { return x > -this.half && x < this.half && z > -this.half && z < this.half; }
  /** Nearest vertex index for world (x, z) or -1 if outside. */
  indexAt(x, z) {
    const ix = Math.round(this.ix(x)), iz = Math.round(this.iz(z));
    if (ix < 0 || iz < 0 || ix >= this.N || iz >= this.N) return -1;
    return iz * this.N + ix;
  }
  posOf(index, out) {
    const ix = index % this.N, iz = (index / this.N) | 0;
    return out.set(this.xOf(ix), this.h[index], this.zOf(iz));
  }

  /** Exact surface height matching the physics heightfield triangulation. */
  heightAt(x, z) {
    const N = this.N, h = this.h;
    let fx = this.ix(x), fz = this.iz(z);
    fx = clamp(fx, 0, this.res - 1e-4); fz = clamp(fz, 0, this.res - 1e-4);
    const j = Math.floor(fx), i = Math.floor(fz);
    const u = fx - j, v = fz - i;
    const h00 = h[i * N + j], h10 = h[(i + 1) * N + j], h01 = h[i * N + j + 1], h11 = h[(i + 1) * N + j + 1];
    // diagonal from (i, j+1) to (i+1, j) — same as Rapier
    return (u + v <= 1) ? h00 + u * (h01 - h00) + v * (h10 - h00) : h11 + (1 - u) * (h10 - h11) + (1 - v) * (h01 - h11);
  }

  normalAt(x, z, out) {
    const e = this.cell;
    const hl = this.heightAt(x - e, z), hr = this.heightAt(x + e, z), hd = this.heightAt(x, z - e), hu = this.heightAt(x, z + e);
    return out.set(hl - hr, 2 * e, hd - hu).normalize();
  }

  isWater(x, z) { return this.heightAt(x, z) < this.waterLevel - 0.05; }

  /** Calls cb(index, ix, iz, dist) for every vertex within radius of (x, z). */
  forEachInRadius(x, z, r, cb) {
    const N = this.N;
    const x0 = Math.max(0, Math.floor(this.ix(x - r))), x1 = Math.min(N - 1, Math.ceil(this.ix(x + r)));
    const z0 = Math.max(0, Math.floor(this.iz(z - r))), z1 = Math.min(N - 1, Math.ceil(this.iz(z + r)));
    const r2 = r * r;
    for (let iz = z0; iz <= z1; iz++) {
      const dz = this.zOf(iz) - z;
      for (let ix = x0; ix <= x1; ix++) {
        const dx = this.xOf(ix) - x, d2 = dx * dx + dz * dz;
        if (d2 <= r2) cb(iz * N + ix, ix, iz, Math.sqrt(d2));
      }
    }
  }

  // ------------------------------------------------------------------ generation
  /**
   * Fill heights/soil from fn(x, z) -> { h, soil?, grass? }. Rebuilds everything.
   * WorldGen calls this once; a default generator is used if nobody does.
   */
  generate(fn) {
    const N = this.N;
    const out = { h: 0, soil: SOIL.GRASS, grass: 1 };
    for (let iz = 0; iz < N; iz++) {
      for (let ix = 0; ix < N; ix++) {
        const i = iz * N + ix;
        out.h = 0; out.soil = SOIL.GRASS; out.grass = 1;
        fn(this.xOf(ix), this.zOf(iz), out);
        this.h[i] = out.h; this.base[i] = out.h;
        this.soil[i] = out.soil;
        this.grass[i] = out.h < this.waterLevel ? 0 : clamp01(out.grass);
        this.scorch[i] = 0; this.wet[i] = out.h < this.waterLevel + 0.15 ? 1 : 0; this.frozen[i] = 0;
        this.tint[i] = hash2(ix, iz, 7) * 0.5 + fbm2(ix * 0.08, iz * 0.08, 3, 11) * 0.5;
      }
    }
    this.markDirty(0, 0, N - 1, N - 1, true);
  }

  defaultGenerator(seed = 1) {
    return (x, z, out) => {
      const r = Math.hypot(x, z);
      let h = fbm2(x * 0.025, z * 0.025, 4, seed) * 3.0 + fbm2(x * 0.09, z * 0.09, 2, seed + 5) * 0.4;
      h *= smoothstep(10, 34, r);                                   // flat plaza in the middle
      h += smoothstep(46, 62, Math.max(Math.abs(x), Math.abs(z))) * 14;   // rim hills
      // river crossing on the east side
      const rx = x - (28 + Math.sin(z * 0.06) * 6);
      const river = 1 - smoothstep(2.5, 6.5, Math.abs(rx));
      h = lerp(h, -1.8, river);
      out.h = h;
      out.soil = river > 0.6 ? SOIL.RIVERBED : river > 0.25 ? SOIL.SAND : h > 8 ? SOIL.ROCK : SOIL.GRASS;
      out.grass = out.soil === SOIL.GRASS ? 0.75 + 0.25 * fbm2(x * 0.2, z * 0.2, 2, seed + 9) : 0;
    };
  }

  // ------------------------------------------------------------------ deformation API
  /**
   * Bowl-shaped crater with a raised rim. Returns the removed volume (m^3, approx).
   * opts: { rim = 0.25 (fraction of depth), scorch = 0 (0..1), soil = SOIL.DIRT }
   */
  crater(x, z, radius, depth, opts = {}) {
    const rim = opts.rim ?? 0.25, scorch = opts.scorch ?? 0, soil = opts.soil ?? SOIL.DIRT;
    let vol = 0;
    const R = radius * 1.45;
    this.forEachInRadius(x, z, R, (i, ix, iz, d) => {
      const t = d / radius;
      let dh;
      if (t < 1) dh = -depth * (0.5 + 0.5 * Math.cos(Math.PI * t)) + depth * rim * smoothstep(0.55, 1.0, t);
      else dh = depth * rim * (1 - smoothstep(1.0, 1.45, t));
      const nh = clampH(this.h[i], this.h[i] + dh);
      vol -= Math.min(0, nh - this.h[i]);
      this.h[i] = nh;
      if (t < 1.15) {
        this.grass[i] = 0;
        if (this.soil[i] === SOIL.GRASS || this.soil[i] === SOIL.PATH) this.soil[i] = soil;
        this.frozen[i] *= 0.3;
      }
      if (scorch > 0 && t < 1.3) this.scorch[i] = Math.max(this.scorch[i], scorch * (1 - smoothstep(0.6, 1.3, t)));
      this._touch(ix, iz);
    });
    this._colliderDirty = true; this.version++; this.stateVersion++;
    return vol * this.cell * this.cell;
  }

  /** Smooth raise (positive) or lower (negative) bump. */
  raise(x, z, radius, height) {
    this.forEachInRadius(x, z, radius, (i, ix, iz, d) => {
      const t = d / radius;
      this.h[i] = clampH(this.h[i], this.h[i] + height * (0.5 + 0.5 * Math.cos(Math.PI * t)));
      if (height > 0 && t < 0.8) { this.grass[i] *= 0.3; if (this.soil[i] === SOIL.GRASS) this.soil[i] = SOIL.DIRT; }
      this._touch(ix, iz);
    });
    this._colliderDirty = true; this.version++; this.stateVersion++;
  }

  /** Narrow trench along segment a->b (world xz). */
  trench(ax, az, bx, bz, width, depth) {
    const dx = bx - ax, dz = bz - az, len2 = dx * dx + dz * dz;
    const cx = (ax + bx) / 2, cz = (az + bz) / 2;
    const R = Math.sqrt(len2) / 2 + width * 2;
    this.forEachInRadius(cx, cz, R, (i, ix, iz) => {
      const px = this.xOf(ix) - ax, pz = this.zOf(iz) - az;
      let t = len2 > 0 ? (px * dx + pz * dz) / len2 : 0;
      t = clamp01(t);
      const ex = px - dx * t, ez = pz - dz * t, d = Math.sqrt(ex * ex + ez * ez);
      if (d > width * 1.6) return;
      const k = 1 - smoothstep(width * 0.5, width * 1.6, d);
      this.h[i] = clampH(this.h[i], this.h[i] - depth * k);
      if (k > 0.3) { this.grass[i] = 0; if (this.soil[i] === SOIL.GRASS || this.soil[i] === SOIL.PATH) this.soil[i] = SOIL.DIRT; }
      this._touch(ix, iz);
    });
    this._colliderDirty = true; this.version++; this.stateVersion++;
  }

  /**
   * Paint a state field ('grass' | 'scorch' | 'wet' | 'frozen') in a radius with smooth falloff.
   * mode: 'max' (default), 'min', 'add', 'set'.
   */
  paint(x, z, radius, field, value, mode = 'max') {
    const arr = this[field];
    if (!arr) return;
    this.forEachInRadius(x, z, radius, (i, ix, iz, d) => {
      const k = 1 - smoothstep(radius * 0.5, radius, d);
      const v = value * k;
      if (mode === 'max') arr[i] = Math.max(arr[i], v);
      else if (mode === 'min') arr[i] = Math.min(arr[i], lerp(arr[i], value, k));
      else if (mode === 'add') arr[i] = clamp01(arr[i] + v);
      else arr[i] = lerp(arr[i], value, k);
      this._touch(ix, iz);
    });
    this.stateVersion++;
  }

  /** Mark one vertex as changed (heights or state). Use after writing arrays directly. */
  touchIndex(i) { this._touch(i % this.N, (i / this.N) | 0); this.stateVersion++; }

  _touch(ix, iz) {
    const d = this._dirty;
    if (this._nRects > 0 && ix >= d.x0 - RECT_SLACK && ix <= d.x1 + RECT_SLACK && iz >= d.z0 - RECT_SLACK && iz <= d.z1 + RECT_SLACK) {
      if (ix < d.x0) d.x0 = ix; if (iz < d.z0) d.z0 = iz;
      if (ix > d.x1) d.x1 = ix; if (iz > d.z1) d.z1 = iz;
      return;
    }
    this._touchRect(ix, iz, ix, iz);
  }

  /** Add rect (x0..x1, z0..z1) to the dirty set: grow a nearby rect, open a new one, or (full) grow the closest. */
  _touchRect(x0, z0, x1, z1) {
    const R = this._rects;
    let best = -1, bestD = Infinity;
    for (let k = 0; k < this._nRects; k++) {
      const r = R[k];
      // gap between the two boxes (0 when they overlap) in vertices
      const gx = Math.max(0, r.x0 - x1, x0 - r.x1), gz = Math.max(0, r.z0 - z1, z0 - r.z1), gd = Math.max(gx, gz);
      if (gd < bestD) { bestD = gd; best = k; }
    }
    let d;
    if (best >= 0 && (bestD <= RECT_SLACK || this._nRects === MAX_RECTS)) d = R[best];
    else { d = R[this._nRects++]; d.x0 = d.z0 = 1e9; d.x1 = d.z1 = -1; }
    if (x0 < d.x0) d.x0 = x0; if (z0 < d.z0) d.z0 = z0;
    if (x1 > d.x1) d.x1 = x1; if (z1 > d.z1) d.z1 = z1;
    this._dirty = d;
  }

  markDirty(x0, z0, x1, z1, collider = false) {
    this._touchRect(Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1));
    if (collider) { this._colliderDirty = true; this.version++; }
    this.stateVersion++;
  }

  /** Restore the original landscape (sandbox reset). */
  restore() {
    this.h.set(this.base);
    this.scorch.fill(0); this.frozen.fill(0);
    this.markDirty(0, 0, this.N - 1, this.N - 1, true);
  }

  // ------------------------------------------------------------------ update / rebuild
  update() {
    if (this._colliderDirty) this._rebuildCollider();
    if (this.shade) { try { this.shade.update(); } catch (e) { this.game.reportError('terrain shade', e); } }
    if (this._nRects === 0) return;
    const R = this._rects;
    // merge rects that grew into each other (padded by the 1-vertex normal border) so no vertex is refreshed twice
    for (let a = 0; a < this._nRects; a++) {
      for (let b = a + 1; b < this._nRects; b++) {
        const p = R[a], q = R[b];
        if (p.x0 - 2 > q.x1 || q.x0 - 2 > p.x1 || p.z0 - 2 > q.z1 || q.z0 - 2 > p.z1) continue;
        p.x0 = Math.min(p.x0, q.x0); p.z0 = Math.min(p.z0, q.z0); p.x1 = Math.max(p.x1, q.x1); p.z1 = Math.max(p.z1, q.z1);
        const last = R[--this._nRects]; R[this._nRects] = q; R[b] = last;   // swap-remove b (keep the object pooled)
        b = a;                                                             // p grew: re-test it against the rest
      }
    }
    this.updateSeq++;
    // snapshot, then clear: a listener that touches the terrain again queues that for the next update
    const n = this._nRects, S = _rectScratch, M = this.N - 1;
    for (let k = 0; k < n; k++) {
      const d = R[k];
      S[k * 4] = Math.max(0, d.x0 - 1); S[k * 4 + 1] = Math.max(0, d.z0 - 1); S[k * 4 + 2] = Math.min(M, d.x1 + 1); S[k * 4 + 3] = Math.min(M, d.z1 + 1);
      d.x0 = d.z0 = 1e9; d.x1 = d.z1 = -1;
    }
    this._nRects = 0; this._dirty = R[0];
    const heights = this.version !== this._shadeVer;       // heights changed: the baked shading follows the ground
    this._shadeVer = this.version;
    for (let k = 0; k < n; k++) {
      const x0 = S[k * 4], z0 = S[k * 4 + 1], x1 = S[k * 4 + 2], z1 = S[k * 4 + 3];
      this._refreshRegion(x0, z0, x1, z1);
      if (heights && this.shade && (x1 - x0 < this.N - 2 || z1 - z0 < this.N - 2)) this.shade.onTerrain(x0, z0, x1, z1);
      for (const fn of this.listeners) { try { fn(x0, z0, x1, z1); } catch (e) { this.game.reportError('terrain listener', e); } }
    }
  }

  onChange(fn) { this.listeners.push(fn); }

  _rebuildCollider() {
    this._colliderDirty = false;
    const ph = this.game.physics, N = this.N;
    const hf = this._hf || (this._hf = new Float32Array(N * N));   // reused: Rapier copies it
    for (let iz = 0; iz < N; iz++) for (let ix = 0; ix < N; ix++) hf[ix * N + iz] = this.h[iz * N + ix];   // column-major
    if (this.collider) ph.removeCollider(this.collider, true);
    const desc = RAPIER.ColliderDesc.heightfield(this.res, this.res, hf, { x: this.size, y: 1, z: this.size })
      .setTranslation(0, 0, 0).setFriction(0.9).setCollisionGroups(COLLIDE.terrain);
    this.collider = ph.createCollider(desc, undefined, this.owner);
  }

  _buildMesh() {
    const N = this.N, n = N * N;
    const pos = new Float32Array(n * 3), nor = new Float32Array(n * 3), col = new Float32Array(n * 3), gnd = new Float32Array(n * 4);
    for (let iz = 0; iz < N; iz++) for (let ix = 0; ix < N; ix++) {
      const i = iz * N + ix;
      pos[i * 3] = this.xOf(ix); pos[i * 3 + 1] = 0; pos[i * 3 + 2] = this.zOf(iz);
      nor[i * 3 + 1] = 1;
    }
    const idx = new Uint32Array(this.res * this.res * 6);
    let k = 0;
    for (let i = 0; i < this.res; i++) for (let j = 0; j < this.res; j++) {
      const v00 = i * N + j, v10 = (i + 1) * N + j, v01 = i * N + j + 1, v11 = (i + 1) * N + j + 1;
      idx[k++] = v00; idx[k++] = v10; idx[k++] = v01;   // matches Rapier's diagonal
      idx[k++] = v11; idx[k++] = v01; idx[k++] = v10;
    }
    const g = new THREE.BufferGeometry();
    this.aPos = new THREE.BufferAttribute(pos, 3).setUsage(THREE.DynamicDrawUsage);
    this.aNor = new THREE.BufferAttribute(nor, 3).setUsage(THREE.DynamicDrawUsage);
    this.aCol = new THREE.BufferAttribute(col, 3).setUsage(THREE.DynamicDrawUsage);
    // surface kind for the detail shader: x bare ground, y sand / riverbed, z rock soil, w detail allowed (0 under snow / ash)
    this.aGround = new THREE.BufferAttribute(gnd, 4).setUsage(THREE.DynamicDrawUsage);
    g.setAttribute('position', this.aPos); g.setAttribute('normal', this.aNor); g.setAttribute('color', this.aCol);
    g.setAttribute('aGround', this.aGround);
    g.setIndex(new THREE.BufferAttribute(idx, 1));
    g.boundingSphere = new THREE.Sphere(new THREE.Vector3(), this.size);
    g.boundingBox = new THREE.Box3(new THREE.Vector3(-this.half, -50, -this.half), new THREE.Vector3(this.half, 60, this.half));
    this.material = patchTerrainMaterial(new THREE.MeshLambertMaterial({ vertexColors: true }), visualTier(this.game));
    this.mesh = new THREE.Mesh(g, this.material);
    this.mesh.name = 'terrain';
    this.mesh.frustumCulled = false;
    this.mesh.matrixAutoUpdate = false;
    this.mesh.updateMatrix();
  }

  _refreshRegion(x0, z0, x1, z1) {
    const N = this.N, h = this.h, pos = this.aPos.array, nor = this.aNor.array, col = this.aCol.array, gnd = this.aGround.array, e = this.cell;
    for (let iz = z0; iz <= z1; iz++) {
      for (let ix = x0; ix <= x1; ix++) {
        const i = iz * N + ix;
        pos[i * 3 + 1] = h[i];
        const hl = h[iz * N + Math.max(0, ix - 1)], hr = h[iz * N + Math.min(N - 1, ix + 1)];
        const hd = h[Math.max(0, iz - 1) * N + ix], hu = h[Math.min(N - 1, iz + 1) * N + ix];
        let nx = hl - hr, ny = 2 * e, nz = hd - hu;
        const inv = 1 / Math.hypot(nx, ny, nz);
        nor[i * 3] = nx * inv; nor[i * 3 + 1] = ny * inv; nor[i * 3 + 2] = nz * inv;
        this._vertexColor(i, ny * inv);
        col[i * 3] = _c.r; col[i * 3 + 1] = _c.g; col[i * 3 + 2] = _c.b;
        const soil = this.soil[i];
        gnd[i * 4] = 1 - clamp01(this.grass[i] * 1.15);
        gnd[i * 4 + 1] = soil === SOIL.SAND || soil === SOIL.RIVERBED ? 1 : 0;
        gnd[i * 4 + 2] = soil === SOIL.ROCK ? 1 : 0;
        gnd[i * 4 + 3] = 1 - 0.88 * clamp01(Math.max(this.frozen[i] * 1.3, smoothstep(0.15, 0.6, this.scorch[i])));
      }
    }
    const start = z0 * N * 3, count = (z1 - z0 + 1) * N * 3;
    this.aPos.addUpdateRange(start, count); this.aNor.addUpdateRange(start, count); this.aCol.addUpdateRange(start, count);
    this.aGround.addUpdateRange(z0 * N * 4, (z1 - z0 + 1) * N * 4);
    this.aPos.needsUpdate = this.aNor.needsUpdate = this.aCol.needsUpdate = this.aGround.needsUpdate = true;
  }

  _vertexColor(i, ny) {
    const soil = this.soil[i];
    _c.copy(SOIL_COLORS[soil] || SOIL_COLORS[1]);
    const slope = 1 - ny;
    if (slope > 0.35 && soil === SOIL.GRASS) _c.lerp(SOIL_COLORS[SOIL.ROCK], smoothstep(0.35, 0.6, slope));
    const g = this.grass[i];
    if (g > 0) {
      // lush deep green in hollows / near water, sun-dried ochre on crests (tint = static variation)
      const h = this.h[i];
      _c2.copy(GRASS_COL).lerp(GRASS_DRY, clamp01(this.tint[i] * 0.9 - 0.1 + smoothstep(2, 9, h) * 0.35));
      _c2.lerp(GRASS_LUSH, (1 - smoothstep(-0.2, 1.2, h)) * 0.6);
      _c.lerp(_c2, g * 0.92);
    }
    const t = this.tint[i] - 0.5;
    _c.multiplyScalar(1 + t * 0.22);
    if (this.wet[i] > 0) _c.lerp(MUD, this.wet[i] * 0.35);
    const sc = this.scorch[i];
    if (sc > 0) { _c2.copy(ASH).lerp(SCORCH, smoothstep(0.2, 0.7, sc)); _c.lerp(_c2, Math.min(1, sc * 1.4) * 0.9); }
    if (this.frozen[i] > 0) _c.lerp(SNOW, this.frozen[i] * 0.85);
  }

  _addBounds() {
    // invisible walls keep players/actors inside the map; debris may fly out and gets culled by killY
    const ph = this.game.physics, h = this.half, t = 1, H = 60;
    const walls = [[h + t, 0, 0, t, H, h + t], [-h - t, 0, 0, t, H, h + t], [0, 0, h + t, h + t, H, t], [0, 0, -h - t, h + t, H, t]];
    const g = ((1 << 4 | 1 << 5) << 16) | (1 << 4 | 1 << 5);   // player+actor only
    for (const [x, y, z, hx, hy, hz] of walls) {
      ph.createCollider(RAPIER.ColliderDesc.cuboid(hx, hy, hz).setTranslation(x, y, z).setCollisionGroups(g >>> 0), undefined, { kind: 'bounds' });
    }
  }
}
