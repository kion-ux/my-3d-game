// Deformable heightfield terrain over the LIVE window of the world (config.js WORLD: classic = the whole 128 m map,
// open = a 256 m window of the 1024 m world). Per-vertex gameplay state (grass fuel, scorch, wet, frozen, soil
// type) and the CPU render masters share the window's vertex grid:
//   index = iz * N + ix, N = res + 1, world x = ox + ix * cell, z = oz + iz * cell   (ox, oz = window origin).
// Rendering + physics are split into SECTIONS of WORLD.chunk m: classic = ONE 128 m section (the single mesh with
// the masters as its attributes + one Rapier heightfield, exactly as before); open = 4 x 4 sections of 64 m, each
// with its own copied attributes (LOD0/1/2 index buffers with 2 m skirts, shared) and its own heightfield, rebuilt
// only when that section's heights changed. "visual = physics = heightAt" holds on LOD0 (sections near the head).
import * as THREE from 'three';
import { WORLD, COLLIDE } from '../core/config.js';
import { clamp, clamp01, fbm2, lerp, smoothstep, hash2 } from '../core/math.js';
import { RAPIER } from '../physics/Physics.js';
import { patchTerrainMaterial, visualTier, setGridUniforms } from './skyShared.js';
import { TerrainShade } from './terrainShade.js';

export const SOIL = { GRASS: 0, DIRT: 1, ROCK: 2, SAND: 3, PATH: 4, RIVERBED: 5, SUBSOIL: 6 };
// "Ember-dusk storybook" palette (sRGB hex). Visual-only constants owned by the world-visuals system.
// SUBSOIL (strata 0.8 - 2 m below the original surface, sandbox.md 2.7.4): darker, redder clay.
const SOIL_COLORS = [0x5b8a3c, 0x7a5636, 0x8a8174, 0xc8b27f, 0xae8d5f, 0x5a6656, 0x6e4027].map((c) => new THREE.Color(c));
// ---- terrain destruction limits (SB9, sandbox.md 2.7.2 / 2.7.4)
export const DIG = Object.freeze({
  maxDig: 5,          // m below the ORIGINAL surface (base) a cell may be dug (layout info.maxDig overrides)
  maxRaise: 6,        // m above base a cell may be raised
  slope: 2.4,         // m: max height step between neighbouring 1 m cells after an edit (slope limiter)
  subsoil: 0.8,       // m dug: DIRT above, SUBSOIL below
  rock: 2.0,          // m dug: ROCK below (bedrock)
  wakePad: 2,         // m: dynamic pieces within the edited box + this stay awake after a collider rebuild
});
const GRASS_COL = new THREE.Color(0x58893a), GRASS_DRY = new THREE.Color(0xb5a24b), GRASS_LUSH = new THREE.Color(0x44773b);
const SCORCH = new THREE.Color(0x272019), ASH = new THREE.Color(0x585049), SNOW = new THREE.Color(0xe4f1f8), MUD = new THREE.Color(0x3d3024);
const _c = new THREE.Color(), _c2 = new THREE.Color();
const MAX_RECTS = 4;                       // dirty rects kept per frame (see _touchRect)
const RECT_SLACK = 12;                     // a touch within this many vertices of a rect grows that rect
const _rectScratch = new Int32Array(MAX_RECTS * 4);
const H_MIN = WORLD.killY + 5, H_MAX = 45; // deformation limits: above killY, below the bounds-wall top (y = 60)
/** New height nh for a vertex at h0, kept inside [H_MIN, H_MAX] (a vertex already outside never moves further out). */
const clampH = (h0, nh) => (nh < H_MIN ? Math.max(nh, Math.min(h0, H_MIN)) : nh > H_MAX ? Math.min(nh, Math.max(h0, H_MAX)) : nh);
const SKIRT = 2;                           // skirt depth (m) under the edges of multi-section meshes (LOD cracks)
const LOD_STEP = [1, 2, 4];                // vertex stride of LOD0 / LOD1 / LOD2
const LOD_D1 = 20, LOD_D2 = 100;           // section distance from the head (m) beyond which LOD1 / LOD2 are drawn

export class Terrain {
  constructor(game) {
    this.game = game;
    this.profile = WORLD.profile || 'classic';
    this.size = WORLD.size;                // live window side (m)
    this.res = WORLD.res;
    this.N = this.res + 1;
    this.cell = this.size / this.res;
    this.half = this.size / 2;             // half the WINDOW (classic: = worldHalf)
    this.worldHalf = (WORLD.extent || WORLD.size) / 2;
    // window origin (world x / z of vertex 0): the window starts centred on the origin (grid-aligned to the chunks)
    this.ox = -this.half;
    this.oz = -this.half;
    this.cullMargin = WORLD.cullMargin ?? 336;
    // sections: secN x secN, each secV cells (secV + 1 vertices) per side
    this.chunk = Math.min(WORLD.chunk || this.size, this.size);
    this.secN = Math.max(1, Math.round(this.size / this.chunk));
    this.secV = Math.round(this.chunk / this.cell);
    this.sections = [];
    this._lodIdx = null;                   // shared index buffers of the multi-section meshes [LOD0, LOD1, LOD2]
    this._baseH = null;                    // base-height provider outside the window (setBaseHeightProvider)
    this.shiftListeners = [];              // onShift(fn(dix, diz)) registry (fired by the window shift, WP6)
    this.anchor = { x: 0, z: 0 };          // setAnchor / follow / pin: inert while WORLD.shiftAt is Infinity
    this.followObj = null;
    this.pinned = null;
    this.lastMs = 0;                       // CPU ms of this frame's streaming work (window shift; 0 without one)
    this.stats = { colliderRebuilds: 0, shifts: 0 };
    this.waterLevel = WORLD.waterLevel;
    const n = this.N * this.N;
    this.h = new Float32Array(n);          // heights (m)
    this.base = new Float32Array(n);       // original heights (for "repair" / sandbox reset)
    this.grass = new Float32Array(n);      // 0..1 grass coverage / fuel
    this.scorch = new Float32Array(n);     // 0..1 burnt
    this.wet = new Float32Array(n);        // 0..1
    this.frozen = new Float32Array(n);     // 0..1 frost / snow
    this.soil = new Uint8Array(n);
    this.editDepth = new Uint8Array(n);    // dm dug below base by crater / trench (0..255, strata colours; SB9)
    this.maxDig = null;                    // null = layout info.maxDig ?? DIG.maxDig (see digLimit)
    this.maxRaise = DIG.maxRaise;
    this._eb = [1e9, 1e9, -1e9, -1e9];     // world xz box of height edits since the last collider rebuild (re-sleep)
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
    setGridUniforms(this);
  }

  init(scene) {
    this._buildMesh();
    scene.add(this.mesh);
    this._addBounds();
    this.shade = new TerrainShade(this.game, this);
  }

  // ------------------------------------------------------------------ coordinates
  ix(x) { return (x - this.ox) / this.cell; }
  iz(z) { return (z - this.oz) / this.cell; }
  xOf(ix) { return this.ox + ix * this.cell; }
  zOf(iz) { return this.oz + iz * this.cell; }
  /** Live terrain data exists at (x, z) (inside the window). */
  inside(x, z) { return x > this.ox && x < this.ox + this.size && z > this.oz && z < this.oz + this.size; }
  /** (x, z) is inside the WORLD square (shrunk by margin m). */
  inWorld(x, z, margin = 0) { const h = this.worldHalf - margin; return x > -h && x < h && z > -h && z < h; }
  /** Dynamic debris at (x, z) is far enough outside the live window to be culled (classic: |x| or |z| > 400). */
  outsideCull(x, z) {
    const c = this.half + this.cullMargin;
    return Math.abs(x - (this.ox + this.half)) > c || Math.abs(z - (this.oz + this.half)) > c;
  }
  /** World rect of the live window: out = { x0, z0, x1, z1 }. */
  windowRect(out = {}) { out.x0 = this.ox; out.z0 = this.oz; out.x1 = this.ox + this.size; out.z1 = this.oz + this.size; return out; }
  /**
   * Height source for points OUTSIDE the window: fn(x, z) -> height or null (null = clamp to the window edge as
   * before). heightAt / normalAt / isWater use it; null provider = classic behaviour.
   */
  setBaseHeightProvider(fn) { this._baseH = typeof fn === 'function' ? fn : null; }
  /** Register fn(dix, diz) called after the window shifted by (dix, diz) cells (fired by the shift, WP6). */
  onShift(fn) { this.shiftListeners.push(fn); }
  // window control (inert while WORLD.shiftAt is Infinity: the classic window never moves)
  setAnchor(x, z) { this.anchor.x = x; this.anchor.z = z; }
  follow(obj) { this.followObj = obj || null; }
  pin(x, z) { this.pinned = { x, z }; }
  unpin() { this.pinned = null; }
  /** Move the window so (x, z) is near its centre; returns true if it moved (never while shiftAt is Infinity). */
  recenter(x, z) { void x; void z; return false; }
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
    if (this._baseH !== null && (fx < 0 || fz < 0 || fx > this.res || fz > this.res)) {
      const b = this._baseH(x, z);
      if (b !== null && b !== undefined) return b;
    }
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
        this.h[i] = out.h; this.base[i] = out.h; this.editDepth[i] = 0;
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
   * Bowl-shaped crater with a raised rim. Returns the removed volume (m^3: sum of the lowered heights x cell area,
   * rim excluded). Heights stay inside [base - digLimit(), base + maxRaise] (SB9: repeated blasts stop at the
   * bedrock limit), one slope pass relaxes walls steeper than DIG.slope per cell, dug cells take the strata soil.
   * opts: { rim = 0.25 (fraction of depth), scorch = 0 (0..1), soil = SOIL.DIRT }
   */
  crater(x, z, radius, depth, opts = {}) {
    const rim = opts.rim ?? 0.25, scorch = opts.scorch ?? 0, soil = opts.soil ?? SOIL.DIRT;
    const R = radius * 1.45;
    this._beginEdit();
    this.forEachInRadius(x, z, R, (i, ix, iz, d) => {
      const t = d / radius;
      let dh;
      if (t < 1) dh = -depth * (0.5 + 0.5 * Math.cos(Math.PI * t)) + depth * rim * smoothstep(0.55, 1.0, t);
      else dh = depth * rim * (1 - smoothstep(1.0, 1.45, t));
      this._rec(i);
      const h0 = this.h[i];
      // the rim piles up to base + this blast's rim height, never cumulatively (stacked blasts would build walls)
      let nh = h0 + dh;
      if (dh > 0) nh = Math.min(nh, Math.max(h0, this.base[i] + dh));
      this.h[i] = this._limitH(i, h0, nh);
      if (t < 1.15) {
        this.grass[i] = 0;
        if (this.soil[i] === SOIL.GRASS || this.soil[i] === SOIL.PATH) this.soil[i] = soil;
        this.frozen[i] *= 0.3;
      }
      if (scorch > 0 && t < 1.3) this.scorch[i] = Math.max(this.scorch[i], scorch * (1 - smoothstep(0.6, 1.3, t)));
      this._touch(ix, iz);
    });
    const vol = this._endEdit(-1);
    this._colliderDirty = true; this.version++; this.stateVersion++;
    this._markRadius(x, z, R);
    return vol * this.cell * this.cell;
  }

  /** Smooth raise (positive) or lower (negative) bump (same base-relative limits and slope pass as crater). */
  raise(x, z, radius, height) {
    this._beginEdit();
    this.forEachInRadius(x, z, radius, (i, ix, iz, d) => {
      const t = d / radius;
      this._rec(i);
      this.h[i] = this._limitH(i, this.h[i], this.h[i] + height * (0.5 + 0.5 * Math.cos(Math.PI * t)));
      if (height > 0 && t < 0.8) { this.grass[i] *= 0.3; if (this.soil[i] === SOIL.GRASS) this.soil[i] = SOIL.DIRT; }
      this._touch(ix, iz);
    });
    this._endEdit(height >= 0 ? 1 : -1);
    this._colliderDirty = true; this.version++; this.stateVersion++;
    this._markRadius(x, z, radius);
  }

  /** Narrow trench along segment a->b (world xz). Returns the removed volume (m^3). */
  trench(ax, az, bx, bz, width, depth) {
    const dx = bx - ax, dz = bz - az, len2 = dx * dx + dz * dz;
    const cx = (ax + bx) / 2, cz = (az + bz) / 2;
    const R = Math.sqrt(len2) / 2 + width * 2;
    this._beginEdit();
    this.forEachInRadius(cx, cz, R, (i, ix, iz) => {
      const px = this.xOf(ix) - ax, pz = this.zOf(iz) - az;
      let t = len2 > 0 ? (px * dx + pz * dz) / len2 : 0;
      t = clamp01(t);
      const ex = px - dx * t, ez = pz - dz * t, d = Math.sqrt(ex * ex + ez * ez);
      if (d > width * 1.6) return;
      const k = 1 - smoothstep(width * 0.5, width * 1.6, d);
      this._rec(i);
      this.h[i] = this._limitH(i, this.h[i], this.h[i] - depth * k);
      if (k > 0.3) { this.grass[i] = 0; if (this.soil[i] === SOIL.GRASS || this.soil[i] === SOIL.PATH) this.soil[i] = SOIL.DIRT; }
      this._touch(ix, iz);
    });
    const vol = this._endEdit(-1);
    this._colliderDirty = true; this.version++; this.stateVersion++;
    this._markRadius(cx, cz, R);
    return vol * this.cell * this.cell;
  }

  // ------------------------------------------------------------------ edit limits / strata / slope (SB9)
  /** Max dig depth below the original surface (m): terrain.maxDig, else the world layout's info.maxDig, else 5. */
  digLimit() {
    const v = this.maxDig ?? this.game?.worldgen?.layoutInfo?.maxDig;
    return typeof v === 'number' && v >= 0 ? v : DIG.maxDig;
  }

  /** New height nh for vertex i (now h0) inside [base - digLimit, base + maxRaise] and [H_MIN, H_MAX]; a vertex
   *  already outside a limit never moves further out. */
  _limitH(i, h0, nh) {
    const lo = this.base[i] - this._dig, hi = this.base[i] + this.maxRaise;
    if (nh < lo) nh = Math.max(nh, Math.min(h0, lo));
    else if (nh > hi) nh = Math.min(nh, Math.max(h0, hi));
    return clampH(h0, nh);
  }

  /** Start recording the vertices of one edit (scratch buffers, allocated once). */
  _beginEdit() {
    const n = this.h.length;
    if (!this._mk || this._mk.length !== n) { this._mk = new Uint16Array(n); this._tl = new Int32Array(n); this._bf = new Float32Array(n); this._st = 0; }
    this._st = (this._st + 1) & 0xffff;
    if (this._st === 0) { this._mk.fill(0); this._st = 1; }
    this._tn = 0;
    this._dig = this.digLimit();
  }

  _rec(i) {
    if (this._mk[i] === this._st) return;
    this._mk[i] = this._st; this._tl[this._tn++] = i; this._bf[i] = this.h[i];
  }

  /**
   * Finish an edit: slope pass over the edited vertices (dir -1 = the edit dug: too-low cells are raised back toward
   * their pre-edit height; dir 1 = it raised: too-high cells are lowered back), then editDepth + strata soil.
   * Returns the removed volume in height units (sum of max(0, before - after)).
   */
  _endEdit(dir) {
    const N = this.N, h = this.h, L = this._tl, n = this._tn, bf = this._bf;
    const S = DIG.slope * this.cell, M = N - 1;
    for (let pass = 0; pass < 8; pass++) {
      let moved = false;
      for (let q = 0; q < n; q++) {
        const i = L[pass & 1 ? n - 1 - q : q], ix = i % N, iz = (i / N) | 0;
        const a = ix > 0 ? h[i - 1] : h[i], b = ix < M ? h[i + 1] : h[i], c = iz > 0 ? h[i - N] : h[i], d = iz < M ? h[i + N] : h[i];
        if (dir < 0) {
          const want = Math.min(Math.max(a, b, c, d) - S, bf[i]);
          if (want > h[i] + 1e-5) { h[i] = want; moved = true; }
        } else {
          const want = Math.max(Math.min(a, b, c, d) + S, bf[i]);
          if (want < h[i] - 1e-5) { h[i] = want; moved = true; }
        }
      }
      if (!moved) break;
    }
    let vol = 0;
    const base = this.base, ed = this.editDepth, soil = this.soil;
    for (let q = 0; q < n; q++) {
      const i = L[q], dv = bf[i] - h[i];
      if (dv > 0) vol += dv;
      const dug = base[i] - h[i];
      ed[i] = dug > 0 ? Math.min(255, Math.round(dug * 10)) : 0;
      if (dug >= DIG.rock) soil[i] = SOIL.ROCK;
      else if (dug >= DIG.subsoil && soil[i] !== SOIL.ROCK) soil[i] = SOIL.SUBSOIL;
      if (dug >= DIG.subsoil) this.scorch[i] *= 0.35;     // freshly exposed layers below the burnt surface
    }
    return vol;
  }

  /** Maximum |height step| between 4-neighbours over the vertex rect (tests / diagnostics). */
  maxStep(x0, z0, x1, z1) {
    const N = this.N, h = this.h;
    let m = 0;
    for (let iz = Math.max(0, z0); iz <= Math.min(N - 1, z1); iz++) for (let ix = Math.max(0, x0); ix <= Math.min(N - 1, x1); ix++) {
      const i = iz * N + ix;
      if (ix < N - 1) m = Math.max(m, Math.abs(h[i] - h[i + 1]));
      if (iz < N - 1) m = Math.max(m, Math.abs(h[i] - h[i + N]));
    }
    return m;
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
    if (collider) { this._growEditBox(Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1)); this._colliderDirty = true; this.version++; this._markSections(Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1)); }
    this.stateVersion++;
  }

  /** Grow the world-space height-edit box (re-sleep after the collider rebuild) by a vertex rect. */
  _growEditBox(x0, z0, x1, z1) {
    const eb = this._eb, ax = this.xOf(x0), az = this.zOf(z0), bx = this.xOf(x1), bz = this.zOf(z1);
    if (ax < eb[0]) eb[0] = ax; if (az < eb[1]) eb[1] = az;
    if (bx > eb[2]) eb[2] = bx; if (bz > eb[3]) eb[3] = bz;
  }

  /** Heights changed for the vertices within r of (x, z): their sections rebuild their colliders. */
  _markRadius(x, z, r) {
    const eb = this._eb;
    if (x - r < eb[0]) eb[0] = x - r; if (z - r < eb[1]) eb[1] = z - r;
    if (x + r > eb[2]) eb[2] = x + r; if (z + r > eb[3]) eb[3] = z + r;
    this._markSections(Math.ceil(this.ix(x - r)), Math.ceil(this.iz(z - r)), Math.floor(this.ix(x + r)), Math.floor(this.iz(z + r)));
  }

  /** Flag the sections overlapping the vertex rect (a seam vertex belongs to both sections) for a collider rebuild. */
  _markSections(x0, z0, x1, z1) {
    const M = this.N - 1, V = this.secV, S = this.secN;
    x0 = Math.max(0, x0); z0 = Math.max(0, z0); x1 = Math.min(M, x1); z1 = Math.min(M, z1);
    if (x0 > x1 || z0 > z1) return;
    for (let sz = 0; sz < S; sz++) {
      if (sz * V > z1 || (sz + 1) * V < z0) continue;
      for (let sx = 0; sx < S; sx++) {
        if (sx * V > x1 || (sx + 1) * V < x0) continue;
        const sec = this.sections[sz * S + sx];
        if (sec) sec.dirty = true;
      }
    }
  }

  /** Restore the original landscape (sandbox reset). */
  restore() {
    this.h.set(this.base);
    this.scorch.fill(0); this.frozen.fill(0);
    this.editDepth.fill(0);
    this.markDirty(0, 0, this.N - 1, this.N - 1, true);
  }

  // ------------------------------------------------------------------ update / rebuild
  update() {
    if (this._sleepPending) this._resleep();
    if (this._colliderDirty) this._rebuildCollider();
    if (this.secN > 1) this._updateLods();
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

  /**
   * Rebuild the heightfield of every section whose heights changed. An edit that moved no vertex (outside the
   * window, or a radius that falls between vertices) flags nothing: the single classic section is rebuilt anyway
   * (as before the split: the rebuild wakes what rests on the ground), a multi-section window rebuilds nothing.
   */
  _rebuildCollider() {
    this._colliderDirty = false;
    // SB9 re-sleep: removing / re-creating a heightfield wakes every body resting on it (a 300-box rubble field then
    // costs ms per step). Dynamic pieces that slept before the rebuild and lie outside the edited box (+ DIG.wakePad)
    // are put back to sleep right after it; pieces near the edit wake and settle into the new ground.
    const P = this.game.pieces, dyn = P && Array.isArray(P.dyn) ? P.dyn : null, eb = this._eb;
    const sl = this._sleepers || (this._sleepers = []);
    // a list still pending from the previous rebuild (no physics step since) keeps its entries
    if (!this._sleepPending) sl.length = 0;
    if (dyn) {
      const pad = DIG.wakePad, x0 = eb[0] - pad, z0 = eb[1] - pad, x1 = eb[2] + pad, z1 = eb[3] + pad;
      for (let k = 0; k < dyn.length; k++) {
        const p = dyn[k], b = p.body;
        if (!b || !p.alive || p.fading || !b.isSleeping()) continue;
        const r = p.radius || 0.5, q = p.position;
        if (q.x + r >= x0 && q.x - r <= x1 && q.z + r >= z0 && q.z - r <= z1) continue;
        if (!p._tsl) { p._tsl = true; sl.push(p); }
      }
      // pending entries that the new edit box now covers stay awake
      for (let k = sl.length - 1; k >= 0; k--) {
        const p = sl[k], r = p.radius || 0.5, q = p.position;
        if (q.x + r >= x0 && q.x - r <= x1 && q.z + r >= z0 && q.z - r <= z1) { p._tsl = false; sl[k] = sl[sl.length - 1]; sl.pop(); }
      }
    }
    const S = this.sections, one = S.length === 1;
    for (let k = 0; k < S.length; k++) if (S[k].dirty || one) this._rebuildSectionCollider(S[k]);
    if (one) this.collider = S[0].collider;
    // the new collider's contact pairs wake the bodies during the NEXT physics step: re-sleep after it (update())
    this._sleepPending = sl.length > 0;
    this._sleepAt = this.game.time?.now ?? 0;
    eb[0] = eb[1] = 1e9; eb[2] = eb[3] = -1e9;
  }

  /** Put the recorded sleepers back to sleep once a physics step ran after the rebuild (see _rebuildCollider). */
  _resleep() {
    if ((this.game.time?.now ?? 0) <= this._sleepAt) return;       // no step yet (paused frame)
    const sl = this._sleepers;
    let n = 0;
    for (let k = 0; k < sl.length; k++) {
      const p = sl[k], b = p.body;
      p._tsl = false;
      if (!b || !p.alive || p.fading || p.heldBy || !b.isValid?.()) continue;
      // only bodies that are still at rest (an explosion impulse in the same frame keeps its body awake)
      const v = b.linvel();
      if (v.x * v.x + v.y * v.y + v.z * v.z > 0.04) continue;
      b.sleep(); n++;
    }
    this.stats.resleep = n;
    sl.length = 0;
    this._sleepPending = false;
  }

  _rebuildSectionCollider(sec) {
    sec.dirty = false;
    const ph = this.game.physics, N = this.N, V = this.secV, SN = V + 1, h = this.h;
    const hf = this._hf || (this._hf = new Float32Array(SN * SN));   // reused: Rapier copies it
    for (let lz = 0; lz < SN; lz++) {
      const row = (sec.iz0 + lz) * N + sec.ix0;
      for (let lx = 0; lx < SN; lx++) hf[lx * SN + lz] = h[row + lx];   // column-major
    }
    if (sec.collider) ph.removeCollider(sec.collider, true);
    const half = this.chunk / 2;
    const desc = RAPIER.ColliderDesc.heightfield(V, V, hf, { x: this.chunk, y: 1, z: this.chunk })
      .setTranslation(sec.x0 + half, 0, sec.z0 + half).setFriction(0.9).setCollisionGroups(COLLIDE.terrain);
    sec.collider = ph.createCollider(desc, undefined, this.owner);
    this.stats.colliderRebuilds++;
  }

  _buildMesh() {
    const N = this.N, n = N * N;
    const pos = new Float32Array(n * 3), nor = new Float32Array(n * 3), col = new Float32Array(n * 3), gnd = new Float32Array(n * 4);
    for (let iz = 0; iz < N; iz++) for (let ix = 0; ix < N; ix++) {
      const i = iz * N + ix;
      pos[i * 3] = this.xOf(ix); pos[i * 3 + 1] = 0; pos[i * 3 + 2] = this.zOf(iz);
      nor[i * 3 + 1] = 1;
    }
    // CPU masters (window index space). Classic: they ARE the single section's attributes.
    this.aPos = new THREE.BufferAttribute(pos, 3).setUsage(THREE.DynamicDrawUsage);
    this.aNor = new THREE.BufferAttribute(nor, 3).setUsage(THREE.DynamicDrawUsage);
    this.aCol = new THREE.BufferAttribute(col, 3).setUsage(THREE.DynamicDrawUsage);
    // surface kind for the detail shader: x bare ground, y sand / riverbed, z rock soil, w detail allowed (0 under snow / ash)
    this.aGround = new THREE.BufferAttribute(gnd, 4).setUsage(THREE.DynamicDrawUsage);
    this.material = patchTerrainMaterial(new THREE.MeshLambertMaterial({ vertexColors: true }), visualTier(this.game));
    this.sections.length = 0;
    if (this.secN === 1) {
      const idx = new Uint32Array(this.res * this.res * 6);
      let k = 0;
      for (let i = 0; i < this.res; i++) for (let j = 0; j < this.res; j++) {
        const v00 = i * N + j, v10 = (i + 1) * N + j, v01 = i * N + j + 1, v11 = (i + 1) * N + j + 1;
        idx[k++] = v00; idx[k++] = v10; idx[k++] = v01;   // matches Rapier's diagonal
        idx[k++] = v11; idx[k++] = v01; idx[k++] = v10;
      }
      const g = new THREE.BufferGeometry();
      g.setAttribute('position', this.aPos); g.setAttribute('normal', this.aNor); g.setAttribute('color', this.aCol);
      g.setAttribute('aGround', this.aGround);
      g.setIndex(new THREE.BufferAttribute(idx, 1));
      g.boundingSphere = new THREE.Sphere(new THREE.Vector3(), this.size);
      g.boundingBox = new THREE.Box3(new THREE.Vector3(-this.half, -50, -this.half), new THREE.Vector3(this.half, 60, this.half));
      this.mesh = new THREE.Mesh(g, this.material);
      this.mesh.name = 'terrain';
      this.mesh.frustumCulled = false;
      this.mesh.matrixAutoUpdate = false;
      this.mesh.updateMatrix();
      this.sections.push(this._section(0, 0, this.mesh));
      return;
    }
    // multi-section window: one mesh per section with its own attribute copies (grid + skirt vertices)
    this._lodIdx = LOD_STEP.map((st) => new THREE.BufferAttribute(this._sectionIndex(st), 1));
    const root = new THREE.Group();
    root.name = 'terrain';
    root.matrixAutoUpdate = false;
    for (let sz = 0; sz < this.secN; sz++) for (let sx = 0; sx < this.secN; sx++) {
      const sec = this._section(sx, sz, null);
      sec.mesh = this._sectionMesh(sec);
      root.add(sec.mesh);
      this.sections.push(sec);
    }
    this.mesh = root;
  }

  _section(sx, sz, mesh) {
    const ix0 = sx * this.secV, iz0 = sz * this.secV;
    return { sx, sz, ix0, iz0, x0: this.xOf(ix0), z0: this.zOf(iz0), mesh, collider: null, lod: 0, minY: 0, maxY: 0, dirty: true };
  }

  /** Skirt vertex k (0..SN-1) of edge e (0 north iz=0, 1 south, 2 west ix=0, 3 east) -> local grid vertex. */
  _edgeVertex(e, k) {
    const SN = this.secV + 1, M = this.secV;
    return e === 0 ? k : e === 1 ? M * SN + k : e === 2 ? k * SN : k * SN + M;
  }

  /** Index buffer (local vertex ids) of one section at vertex stride st: grid triangles + outward-facing skirts. */
  _sectionIndex(st) {
    const SN = this.secV + 1, M = this.secV, c = M / st, base = SN * SN;
    const idx = new Uint16Array(c * c * 6 + 4 * c * 6);
    let k = 0;
    for (let i = 0; i < c; i++) for (let j = 0; j < c; j++) {
      const r0 = i * st * SN, r1 = (i + 1) * st * SN, c0 = j * st, c1 = (j + 1) * st;
      const v00 = r0 + c0, v10 = r1 + c0, v01 = r0 + c1, v11 = r1 + c1;
      idx[k++] = v00; idx[k++] = v10; idx[k++] = v01;   // matches Rapier's diagonal
      idx[k++] = v11; idx[k++] = v01; idx[k++] = v10;
    }
    // skirts hang SKIRT m below every edge vertex; winding chosen so the face points away from the section
    const OUT = [[0, -1], [0, 1], [-1, 0], [1, 0]];
    for (let e = 0; e < 4; e++) {
      for (let q = 0; q < c; q++) {
        const a = this._edgeVertex(e, q * st), b = this._edgeVertex(e, (q + 1) * st);
        const sa = base + e * SN + q * st, sb = base + e * SN + (q + 1) * st;
        // flat local coords of a and b: normal of (a, b, sa) = (b - a) x (0, -1, 0) = (bz - az, 0, -(bx - ax))
        const ax = a % SN, az = (a / SN) | 0, bx = b % SN, bz = (b / SN) | 0;
        const nx = bz - az, nz = -(bx - ax);
        if (nx * OUT[e][0] + nz * OUT[e][1] > 0) { idx[k++] = a; idx[k++] = b; idx[k++] = sa; idx[k++] = b; idx[k++] = sb; idx[k++] = sa; }
        else { idx[k++] = b; idx[k++] = a; idx[k++] = sb; idx[k++] = a; idx[k++] = sa; idx[k++] = sb; }
      }
    }
    return idx;
  }

  _sectionMesh(sec) {
    const SN = this.secV + 1, nv = SN * SN + 4 * SN;
    const pos = new Float32Array(nv * 3), nor = new Float32Array(nv * 3), col = new Float32Array(nv * 3), gnd = new Float32Array(nv * 4);
    for (let lz = 0; lz < SN; lz++) for (let lx = 0; lx < SN; lx++) {
      const i = lz * SN + lx;
      pos[i * 3] = this.xOf(sec.ix0 + lx); pos[i * 3 + 2] = this.zOf(sec.iz0 + lz); nor[i * 3 + 1] = 1;
    }
    for (let e = 0; e < 4; e++) for (let q = 0; q < SN; q++) {
      const s = SN * SN + e * SN + q, v = this._edgeVertex(e, q);
      pos[s * 3] = pos[v * 3]; pos[s * 3 + 1] = -SKIRT; pos[s * 3 + 2] = pos[v * 3 + 2]; nor[s * 3 + 1] = 1;
    }
    const g = new THREE.BufferGeometry();
    g.setAttribute('position', new THREE.BufferAttribute(pos, 3).setUsage(THREE.DynamicDrawUsage));
    g.setAttribute('normal', new THREE.BufferAttribute(nor, 3).setUsage(THREE.DynamicDrawUsage));
    g.setAttribute('color', new THREE.BufferAttribute(col, 3).setUsage(THREE.DynamicDrawUsage));
    g.setAttribute('aGround', new THREE.BufferAttribute(gnd, 4).setUsage(THREE.DynamicDrawUsage));
    g.setIndex(this._lodIdx[0]);
    g.boundingBox = new THREE.Box3(new THREE.Vector3(sec.x0, -SKIRT, sec.z0), new THREE.Vector3(sec.x0 + this.chunk, 0, sec.z0 + this.chunk));
    g.boundingSphere = new THREE.Sphere();
    g.boundingBox.getBoundingSphere(g.boundingSphere);
    const m = new THREE.Mesh(g, this.material);
    m.name = `terrain-${sec.sx}-${sec.sz}`;
    m.matrixAutoUpdate = false;
    m.updateMatrix();
    return m;
  }

  /** Pick each section's LOD from its distance to the head (LOD0 < 20 m, LOD1 < 100 m, LOD2 beyond). */
  _updateLods() {
    const head = this.game.rig?.head;
    if (!head || !this._lodIdx) return;
    const C = this.chunk;
    for (const sec of this.sections) {
      const dx = Math.max(sec.x0 - head.x, 0, head.x - (sec.x0 + C)), dz = Math.max(sec.z0 - head.z, 0, head.z - (sec.z0 + C));
      const d2 = dx * dx + dz * dz;
      const lod = d2 < LOD_D1 * LOD_D1 ? 0 : d2 < LOD_D2 * LOD_D2 ? 1 : 2;
      if (lod !== sec.lod) { sec.lod = lod; sec.mesh.geometry.setIndex(this._lodIdx[lod]); }
    }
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
        gnd[i * 4 + 3] = (1 - 0.88 * clamp01(Math.max(this.frozen[i] * 1.3, smoothstep(0.15, 0.6, this.scorch[i]))))
          * (soil === SOIL.SUBSOIL ? 0.2 : 1);   // SB9: the clay stratum keeps its own colour on steep crater walls
      }
    }
    if (this.secN > 1) { this._copyToSections(x0, z0, x1, z1); return; }
    const start = z0 * N * 3, count = (z1 - z0 + 1) * N * 3;
    this.aPos.addUpdateRange(start, count); this.aNor.addUpdateRange(start, count); this.aCol.addUpdateRange(start, count);
    this.aGround.addUpdateRange(z0 * N * 4, (z1 - z0 + 1) * N * 4);
    this.aPos.needsUpdate = this.aNor.needsUpdate = this.aCol.needsUpdate = this.aGround.needsUpdate = true;
  }

  /** Copy the refreshed master rect into every section it overlaps (grid rows + touched skirt edges). */
  _copyToSections(x0, z0, x1, z1) {
    const N = this.N, V = this.secV, SN = V + 1, S = this.secN, base = SN * SN;
    const mp = this.aPos.array, mn = this.aNor.array, mc = this.aCol.array, mg = this.aGround.array;
    for (let sz = 0; sz < S; sz++) {
      if (sz * V > z1 || (sz + 1) * V < z0) continue;
      for (let sx = 0; sx < S; sx++) {
        if (sx * V > x1 || (sx + 1) * V < x0) continue;
        const sec = this.sections[sz * S + sx], g = sec.mesh.geometry;
        const aP = g.attributes.position, aN = g.attributes.normal, aC = g.attributes.color, aG = g.attributes.aGround;
        const P = aP.array, Nn = aN.array, C = aC.array, G = aG.array;
        const lx0 = Math.max(x0, sec.ix0) - sec.ix0, lx1 = Math.min(x1, sec.ix0 + V) - sec.ix0;
        const lz0 = Math.max(z0, sec.iz0) - sec.iz0, lz1 = Math.min(z1, sec.iz0 + V) - sec.iz0;
        const full = lx0 === 0 && lz0 === 0 && lx1 === V && lz1 === V;
        let mnY = full ? Infinity : sec.minY, mxY = full ? -Infinity : sec.maxY;
        for (let lz = lz0; lz <= lz1; lz++) {
          const src = (sec.iz0 + lz) * N + sec.ix0, dst = lz * SN;
          for (let lx = lx0; lx <= lx1; lx++) {
            const i = src + lx, d = dst + lx, y = mp[i * 3 + 1];
            P[d * 3 + 1] = y;
            Nn[d * 3] = mn[i * 3]; Nn[d * 3 + 1] = mn[i * 3 + 1]; Nn[d * 3 + 2] = mn[i * 3 + 2];
            C[d * 3] = mc[i * 3]; C[d * 3 + 1] = mc[i * 3 + 1]; C[d * 3 + 2] = mc[i * 3 + 2];
            G[d * 4] = mg[i * 4]; G[d * 4 + 1] = mg[i * 4 + 1]; G[d * 4 + 2] = mg[i * 4 + 2]; G[d * 4 + 3] = mg[i * 4 + 3];
            if (y < mnY) mnY = y; if (y > mxY) mxY = y;
          }
        }
        // skirts of the touched edges follow their edge vertex (2 m lower)
        let skirt = false;
        for (let e = 0; e < 4; e++) {
          const on = e === 0 ? lz0 === 0 : e === 1 ? lz1 === V : e === 2 ? lx0 === 0 : lx1 === V;
          if (!on) continue;
          skirt = true;
          const q0 = e < 2 ? lx0 : lz0, q1 = e < 2 ? lx1 : lz1;
          for (let q = q0; q <= q1; q++) {
            const s = base + e * SN + q, v = this._edgeVertex(e, q);
            P[s * 3 + 1] = P[v * 3 + 1] - SKIRT;
            Nn[s * 3] = Nn[v * 3]; Nn[s * 3 + 1] = Nn[v * 3 + 1]; Nn[s * 3 + 2] = Nn[v * 3 + 2];
            C[s * 3] = C[v * 3]; C[s * 3 + 1] = C[v * 3 + 1]; C[s * 3 + 2] = C[v * 3 + 2];
            G[s * 4] = G[v * 4]; G[s * 4 + 1] = G[v * 4 + 1]; G[s * 4 + 2] = G[v * 4 + 2]; G[s * 4 + 3] = G[v * 4 + 3];
          }
        }
        const r3 = lz0 * SN * 3, n3 = (lz1 - lz0 + 1) * SN * 3;
        aP.addUpdateRange(r3, n3); aN.addUpdateRange(r3, n3); aC.addUpdateRange(r3, n3);
        aG.addUpdateRange(lz0 * SN * 4, (lz1 - lz0 + 1) * SN * 4);
        if (skirt) {
          aP.addUpdateRange(base * 3, 4 * SN * 3); aN.addUpdateRange(base * 3, 4 * SN * 3); aC.addUpdateRange(base * 3, 4 * SN * 3);
          aG.addUpdateRange(base * 4, 4 * SN * 4);
        }
        aP.needsUpdate = aN.needsUpdate = aC.needsUpdate = aG.needsUpdate = true;
        if (mnY !== sec.minY || mxY !== sec.maxY) {
          sec.minY = mnY; sec.maxY = mxY;
          g.boundingBox.min.y = mnY - SKIRT - 0.5; g.boundingBox.max.y = mxY + 0.5;
          g.boundingBox.getBoundingSphere(g.boundingSphere);
        }
      }
    }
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
    // strata bands on dug walls (SB9): alternating 0.4 m layers, slightly darker with depth
    const ed = this.editDepth[i];
    if (ed > 3) _c.multiplyScalar((((ed / 4) | 0) & 1 ? 0.9 : 1.04) * (1 - Math.min(ed, 50) * (soil === SOIL.ROCK ? 0.008 : 0.004)));
    if (this.wet[i] > 0) _c.lerp(MUD, this.wet[i] * 0.35);
    const sc = this.scorch[i];
    if (sc > 0) { _c2.copy(ASH).lerp(SCORCH, smoothstep(0.2, 0.7, sc)); _c.lerp(_c2, Math.min(1, sc * 1.4) * 0.9); }
    if (this.frozen[i] > 0) _c.lerp(SNOW, this.frozen[i] * 0.85);
  }

  _addBounds() {
    // invisible walls keep players/actors inside the WORLD (inner face at +-worldHalf); debris may fly out and gets
    // culled by killY / outsideCull
    const ph = this.game.physics, h = this.worldHalf, t = 1, H = 60;
    const walls = [[h + t, 0, 0, t, H, h + t], [-h - t, 0, 0, t, H, h + t], [0, 0, h + t, h + t, H, t], [0, 0, -h - t, h + t, H, t]];
    const g = ((1 << 4 | 1 << 5) << 16) | (1 << 4 | 1 << 5);   // player+actor only
    for (const [x, y, z, hx, hy, hz] of walls) {
      ph.createCollider(RAPIER.ColliderDesc.cuboid(hx, hy, hz).setTranslation(x, y, z).setCollisionGroups(g >>> 0), undefined, { kind: 'bounds' });
    }
  }

  /**
   * Shift a window-indexed N x N array (stride values per vertex) in place after the window origin moved by
   * (dix, diz) cells: new(ix, iz) = old(ix + dix, iz + diz); cells whose source left the window get `fill`.
   * memmove-based (copyWithin), no allocation.
   */
  static shiftArray(arr, N, stride, dix, diz, fill = 0) {
    if (dix === 0 && diz === 0) return arr;
    if (Math.abs(dix) >= N || Math.abs(diz) >= N) { arr.fill(fill, 0, N * N * stride); return arr; }
    const row = N * stride, ax = Math.abs(dix), len = (N - ax) * stride;
    const dOff = dix < 0 ? ax * stride : 0, sOff = dix > 0 ? ax * stride : 0;
    const fOff = dix > 0 ? (N - ax) * stride : 0;          // columns left without a source
    const down = diz > 0 || (diz === 0 && dix > 0);         // data moves to lower addresses: walk rows upwards
    for (let k = 0; k < N; k++) {
      const iz = down ? k : N - 1 - k, sz = iz + diz;
      const o = iz * row;
      if (sz < 0 || sz >= N) { arr.fill(fill, o, o + row); continue; }
      arr.copyWithin(o + dOff, sz * row + sOff, sz * row + sOff + len);
      if (ax > 0) arr.fill(fill, o + fOff, o + fOff + ax * stride);
    }
    return arr;
  }
}
