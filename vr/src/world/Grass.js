// Grass: dense stylised meadow made of geometric tapered blade clumps (no alpha cards), plus a
// sprinkle of little flowers. Three draw calls (mono): near clumps (curved 3-triangle blades),
// far clumps (1-triangle blades, LOD-thinned + widened) and flowers.
//
// Layout
//  - Instances are placed once per world build on terrain vertices with grass > 0 (seeded, cosmetic
//    RNG; never consumes game.rng) and stored in CPU "master" arrays sorted by 4x4-vertex chunk.
//    Inside a chunk the clumps are sorted by a random LOD rank, so any prefix is a uniform subsample.
//  - Around the head (re-centred every few metres) the visible chunks are copied (typed-array block
//    copies) into the three GPU instance buffers: near chunks fully, far chunks as a rank prefix.
//    The vertex shader fades instances by rank/distance so the density falls off smoothly.
//  - Per-instance data: aOffset (world base xyz, rank) + aColor (terrain vertex colour = the exact
//    ground colour under the clump, height scale). Terrain state therefore drives the look for free:
//    scorched = black stubble, frozen = white-blue, wet = darker, grass = 0 = gone.
//  - terrain.onChange(rect) re-syncs only the instances of the touched chunks (block GPU uploads).
//  - Vertex shader: wind gusts (game.worldFX.wind), 4 radial push shockwaves, LOD fade, fire glow
//    (Fire's intensity texture), per-vertex hemisphere+sun lighting with back-lit translucency.
import * as THREE from 'three';
import { SHARED, GLSL_LIGHT, GLSL_SHADE, visualTier } from './skyShared.js';
import { makeRng, fbm2, smoothstep, clamp } from '../core/math.js';

const CH = 4;               // chunk size in vertices (= metres)
const RECENTER = 2.5;       // re-centre the visible set after the head moved this far (m)
const MAX_PUSH = 4;

/** Per-tier tunables (density additionally scales with game.quality.grassDensity). */
const TIERS = {
  high: { perCellK: 1.1, near: 14, far: 54, fade: 46, minFrac: 0.2, nearBlades: 8, farBlades: 5, flowerRate: 0.07, flowerFar: 36, capK: 1.25 },
  quest: { perCellK: 1.2, near: 12, far: 44, fade: 37, minFrac: 0.18, nearBlades: 7, farBlades: 4, flowerRate: 0.05, flowerFar: 28, capK: 1.0 },
  low: { perCellK: 1.0, near: 9, far: 34, fade: 28, minFrac: 0.15, nearBlades: 5, farBlades: 3, flowerRate: 0.03, flowerFar: 20, capK: 0.7 },
};

// Flower head colours (sRGB): cream, buttercup, lavender, coral, sky blue
const FLOWER_COLS = [0xf6efe0, 0xffd34e, 0xb9a0ee, 0xff8a6e, 0x8cc8ff].map((c) => new THREE.Color(c));
const WHITE = new THREE.Color(0xeaf6ff);

// ------------------------------------------------------------------ geometry
/** Clump of tapered blades. segs 2 = curved blade (3 tris, 5 verts), segs 1 = single triangle. */
function buildClump(blades, segs, seed) {
  const rng = makeRng(seed);
  const pos = [], bl = [], idx = [];
  for (let b = 0; b < blades; b++) {
    const a = (b / blades) * Math.PI * 2 + rng() * 0.9;
    const r = 0.04 + 0.26 * Math.sqrt(rng());
    const cx = Math.cos(a) * r, cz = Math.sin(a) * r;
    const yaw = rng() * Math.PI * 2, sx = Math.cos(yaw), sz = Math.sin(yaw);
    const hb = 0.62 + 0.5 * rng();
    const w = (segs === 2 ? 0.038 : 0.06) + 0.025 * rng();
    let lx = Math.cos(a) + (rng() - 0.5) * 0.9, lz = Math.sin(a) + (rng() - 0.5) * 0.9;
    const ll = Math.hypot(lx, lz) || 1, lean = 0.1 + 0.22 * rng();
    lx = (lx / ll) * lean; lz = (lz / ll) * lean;
    const v0 = pos.length / 3;
    pos.push(cx - sx * w * 0.5, 0, cz - sz * w * 0.5, cx + sx * w * 0.5, 0, cz + sz * w * 0.5);
    bl.push(0, hb, 0, hb);
    if (segs === 2) {
      const mx = cx + lx * 0.28, mz = cz + lz * 0.28, mw = w * 0.36;
      pos.push(mx - sx * mw, hb * 0.5, mz - sz * mw, mx + sx * mw, hb * 0.5, mz + sz * mw, cx + lx, hb, cz + lz);
      bl.push(0.5, hb, 0.5, hb, 1, hb);
      idx.push(v0, v0 + 1, v0 + 2, v0 + 1, v0 + 3, v0 + 2, v0 + 2, v0 + 3, v0 + 4);
    } else {
      pos.push(cx + lx, hb, cz + lz);
      bl.push(1, hb);
      idx.push(v0, v0 + 1, v0 + 2);
    }
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
  g.setAttribute('aBlade', new THREE.Float32BufferAttribute(bl, 2));
  g.setIndex(idx);
  return g;
}

/** Flower: thin stem (2 tris) + 5-petal star head (10 tris). aBlade = (height fraction, part). */
function buildFlower() {
  const pos = [], bl = [], idx = [];
  const w = 0.014, lean = 0.05;
  pos.push(-w, 0, 0, w, 0, 0, -w * 0.6 + lean, 1, 0, w * 0.6 + lean, 1, 0);
  bl.push(0, 0, 0, 0, 1, 0, 1, 0);
  idx.push(0, 1, 2, 1, 3, 2);
  const c0 = pos.length / 3;
  pos.push(lean, 1.04, 0);
  bl.push(1, 2);                                     // part 2 = centre
  for (let k = 0; k < 10; k++) {
    const a = (k / 10) * Math.PI * 2, r = k % 2 === 0 ? 0.11 : 0.045;
    pos.push(lean + Math.cos(a) * r, 1.0 + (k % 2 === 0 ? 0.06 : 0.01), Math.sin(a) * r);
    bl.push(1, 1);                                   // part 1 = petals
  }
  for (let k = 0; k < 10; k++) idx.push(c0, c0 + 1 + k, c0 + 1 + ((k + 1) % 10));
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
  g.setAttribute('aBlade', new THREE.Float32BufferAttribute(bl, 2));
  g.setIndex(idx);
  return g;
}

// ------------------------------------------------------------------ shaders
const VS = /* glsl */`
#include <common>
#include <fog_pars_vertex>
${GLSL_LIGHT}
attribute vec2 aBlade;      // x: height fraction (0 root .. 1 tip), y: blade unit height (flowers: part id)
attribute vec4 aOffset;     // world base xyz, w: LOD rank / random seed
attribute vec4 aColor;      // linear ground colour, a: height scale (0 = hidden)
uniform float uTime;
uniform vec2 uWind;
uniform vec3 uCenter;
uniform vec4 uLod;          // near, far, fade start, min LOD fraction
uniform vec4 uPush[${MAX_PUSH}];      // x, z, radius, start time
uniform vec4 uPushS;        // strengths
uniform sampler2D uFireTex;
uniform float uFireOn;
uniform vec4 uGrid;
uniform vec2 uGridO;
${GLSL_SHADE}
varying vec3 vCol;
void main() {
  vec3 base = aOffset.xyz;
  float seed = aOffset.w;
  float dist = distance(base.xz, uCenter.xz);
  float far01 = smoothstep(uLod.x, uLod.y, dist);
  float vis = 1.0 - smoothstep(uLod.z, uLod.y, dist);
#ifndef FLOWER
  float frac = 1.0 - (1.0 - uLod.w) * far01;
  vis *= 1.0 - smoothstep(frac - 0.07, frac, seed);
#endif
  float fire = 0.0;
  if (uFireOn > 0.5) fire = texture2D(uFireTex, (base.xz - uGridO + 0.5) / uGrid.y).r;
  float H = aColor.a * vis * (1.0 - fire * 0.45);
  float t = aBlade.x;
  float ang = fract(seed * 91.7 + base.x * 0.37 + base.z * 0.21) * 6.2831853;
  float ca = cos(ang), sa = sin(ang);
  vec3 p = position;
#ifndef FLOWER
  p.xz *= 1.0 + far01 * 1.25;            // wider far blades compensate the thinner LOD
  float bh = aBlade.y * H;
#else
  float bh = H;
#endif
  p.xz = vec2(ca * p.x - sa * p.z, sa * p.x + ca * p.z);
  p.y *= H;
  // wind: gusts travelling downwind + per-clump flutter
  float wl = length(uWind);
  vec2 wd = uWind / max(wl, 1e-3);
  float ph = dot(base.xz, wd) * 0.22 - uTime * (1.1 + wl * 0.5);
  float gust = 0.5 + 0.5 * sin(ph) * (0.6 + 0.4 * sin(ph * 0.43 + 1.7));
  vec2 bend = uWind * (0.05 + 0.12 * gust) + vec2(sin(uTime * 2.1 + seed * 40.0), cos(uTime * 1.7 + seed * 33.0)) * 0.04;
  // shockwave pushes: wavefront travels out at 24 m/s, flattens radially, recovers in ~1.5 s
  for (int k = 0; k < ${MAX_PUSH}; k++) {
    vec4 P = uPush[k];
    float age = uTime - P.w;
    if (age < 0.0 || age > 2.4) continue;
    vec2 dv = base.xz - P.xy;
    float d = length(dv);
    if (d > P.z) continue;
    float a = age - d / 24.0;
    if (a < 0.0) continue;
    float env = min(a * 12.0, 1.0) * exp(-a * 2.4);
    bend += dv / (d + 0.05) * uPushS[k] * env * (1.0 - d / P.z) * 1.8;
  }
  float bl = length(bend);
  bend *= min(1.0, 1.0 / max(bl, 1e-4));
  bl = min(bl, 1.0);
  float k2 = t * t;
  p.xz += bend * k2 * bh;
  p.y *= 1.0 - 0.55 * bl * bl * k2;
  vec3 wp = base + p;
  vec4 mvPosition = viewMatrix * vec4(wp, 1.0);
  gl_Position = projectionMatrix * mvPosition;
  // ---- colour (ground colour at the root -> brighter, warmer tips) and per-vertex lighting
  vec3 baseCol = aColor.rgb;
#ifdef FLOWER
  vec3 col = aBlade.y < 0.5 ? mix(vec3(0.05, 0.12, 0.03), vec3(0.16, 0.32, 0.07), t)
           : (aBlade.y < 1.5 ? baseCol : vec3(0.85, 0.55, 0.1));
#else
  float shade = fract(seed * 13.7 + aBlade.y * 7.1);
  vec3 col = mix(baseCol * 0.8, baseCol * (1.4 + 0.3 * shade) + vec3(0.05, 0.045, 0.0), t * t * (3.0 - 2.0 * t));
#endif
  vec3 N = normalize(vec3(bend.x * 0.5, 1.0, bend.y * 0.5));
  // baked ground shading at the root: building / tree shadows and contact occlusion (tips see a bit more sky)
  vec2 shd = groundShade(base.xz);
  vec3 irr = worldIrradianceShaded(N, shd.x, mix(shd.y, 1.0, 0.35 * t) * mix(vec3(1.0), uShadowTint, 1.0 - shd.x));
  col *= irr * RECIPROCAL_PI;
  vec3 V = normalize(cameraPosition - wp);
  float back = pow(max(dot(-V, uSunDir), 0.0), 3.0) * shd.x;
  col += (baseCol + vec3(0.03, 0.03, 0.0)) * uSunColor * back * t * 0.6;   // translucent tips against a low sun
  col += vec3(1.0, 0.33, 0.06) * fire * (0.25 + t) * 1.3;  // burning blades glow
  vCol = col;
  #include <fog_vertex>
}`;

const FS = /* glsl */`
#include <common>
#include <fog_pars_fragment>
varying vec3 vCol;
void main() {
  gl_FragColor = vec4(vCol, 1.0);
  #include <colorspace_fragment>
  #include <fog_fragment>
}`;

const _plane = new THREE.Vector3();

export class Grass {
  constructor(game) {
    this.game = game;
    this.M = 0;                       // instances (clumps + flowers)
    this.bufs = [];
    this.enabled = true;
    this._center = new THREE.Vector2(1e9, 1e9);
    this._forceRecenter = true;
    this._ver = -1;
    this.stats = { instances: 0, near: 0, far: 0, flowers: 0, tris: 0 };
  }

  init(scene) {
    const g = this.game, t = g.terrain;
    this.terrain = t;
    this.tier = visualTier(g);
    const T = TIERS[this.tier];
    const dens = g.quality?.grassDensity ?? 1;
    this.cfg = Object.assign({}, T, { perCell: 3.2 * dens * T.perCellK });
    this.L = Math.ceil(t.N / CH);
    const nc = this.L * this.L;
    this.cStart = new Int32Array(nc); this.cClumps = new Int32Array(nc); this.cFlowers = new Int32Array(nc);
    this.cMesh = new Int8Array(nc).fill(-1); this.cGpu = new Int32Array(nc); this.cGpuN = new Int32Array(nc);
    this.cFl = new Int32Array(nc); this.cFlN = new Int32Array(nc);
    // chunk visiting order around the head (nearest first)
    const R = Math.ceil(this.cfg.far / CH) + 1, ring = [];
    for (let dz = -R; dz <= R; dz++) for (let dx = -R; dx <= R; dx++) ring.push([dx, dz, Math.hypot(dx, dz)]);
    ring.sort((a, b) => a[2] - b[2]);
    this.ring = new Int16Array(ring.length * 2);
    ring.forEach((r, k) => { this.ring[k * 2] = r[0]; this.ring[k * 2 + 1] = r[1]; });
    // push shockwaves
    this.pushes = [];
    for (let k = 0; k < MAX_PUSH; k++) this.pushes.push(new THREE.Vector4(0, 0, 1, -99));
    this.pushS = new THREE.Vector4();
    const common = {
      uTime: SHARED.uTime, uWind: SHARED.uWind, uCenter: { value: new THREE.Vector3() },
      uPush: { value: this.pushes }, uPushS: { value: this.pushS },
      uFireTex: SHARED.uFireTex, uFireOn: SHARED.uFireOn, uGrid: SHARED.uGrid, uGridO: SHARED.uGridO, uShadeO: SHARED.uShadeO, uShadeTex: SHARED.uShadeTex, uShadeK: SHARED.uShadeK, uShadowTint: SHARED.uShadowTint,
      uSunDir: SHARED.uSunDir, uSunColor: SHARED.uSunColor, uHemiSky: SHARED.uHemiSky, uHemiGround: SHARED.uHemiGround,
    };
    this.uCenter = common.uCenter;
    const c = this.cfg;
    this.grassMat = new THREE.ShaderMaterial({
      uniforms: { ...THREE.UniformsUtils.clone(THREE.UniformsLib.fog), ...common, uLod: { value: new THREE.Vector4(c.near, c.far, c.fade, c.minFrac) } },
      vertexShader: VS, fragmentShader: FS, side: THREE.DoubleSide, fog: true,
    });
    this.flowerMat = new THREE.ShaderMaterial({
      uniforms: { ...THREE.UniformsUtils.clone(THREE.UniformsLib.fog), ...common, uLod: { value: new THREE.Vector4(c.near, c.flowerFar, c.flowerFar - 6, 1) } },
      vertexShader: VS, fragmentShader: FS, side: THREE.DoubleSide, fog: true, defines: { FLOWER: 1 },
    });
    const perM2 = c.perCell;
    const nearArea = Math.PI * (c.near + CH * 1.5) ** 2, farArea = Math.PI * (c.far + CH) ** 2;
    const nearCap = Math.ceil(nearArea * perM2 * 1.05 * c.capK);
    const farCap = Math.ceil((farArea - Math.PI * c.near * c.near) * perM2 * 0.62 * c.capK);
    const flCap = Math.ceil(Math.PI * (c.flowerFar + CH) ** 2 * perM2 * c.flowerRate * 0.7 + 64);
    this.bufs = [
      this._makeBuf(buildClump(c.nearBlades, 2, 101), nearCap, this.grassMat, 'grass-near'),
      this._makeBuf(buildClump(c.farBlades, 1, 202), farCap, this.grassMat, 'grass-far'),
      this._makeBuf(buildFlower(), flCap, this.flowerMat, 'grass-flowers'),
    ];
    for (const b of this.bufs) scene.add(b.mesh);
    t.onChange((x0, z0, x1, z1) => this._onTerrain(x0, z0, x1, z1));
    // terrain already generated (late init)? build now
    for (let i = 0; i < t.grass.length; i += 97) if (t.grass[i] > 0) { this._rebuild(); break; }
  }

  _makeBuf(geo, cap, mat, name) {
    const ig = new THREE.InstancedBufferGeometry();
    ig.setIndex(geo.index);
    ig.setAttribute('position', geo.getAttribute('position'));
    ig.setAttribute('aBlade', geo.getAttribute('aBlade'));
    const off = new Float32Array(cap * 4), col = new Float32Array(cap * 4);
    const aOff = new THREE.InstancedBufferAttribute(off, 4).setUsage(THREE.DynamicDrawUsage);
    const aCol = new THREE.InstancedBufferAttribute(col, 4).setUsage(THREE.DynamicDrawUsage);
    ig.setAttribute('aOffset', aOff); ig.setAttribute('aColor', aCol);
    ig.instanceCount = 0;
    const mesh = new THREE.Mesh(ig, mat);
    mesh.name = name;
    mesh.frustumCulled = false;
    mesh.matrixAutoUpdate = false;
    return { geo: ig, mesh, off, col, aOff, aCol, cap, count: 0, tris: geo.index.count / 3 };
  }

  // ---------------------------------------------------------------- contract
  /** Shockwave: grass flattens radially away from pos and recovers over ~1.5 s. */
  push(pos, radius, strength = 1) {
    if (!pos || !(radius > 0) || !(strength > 0)) return;
    const now = SHARED.uTime.value;
    let slot = 0, oldest = Infinity;
    for (let k = 0; k < MAX_PUSH; k++) { const w = this.pushes[k].w; if (w < oldest) { oldest = w; slot = k; } }
    this.pushes[slot].set(pos.x, pos.z, radius, now);
    this.pushS.setComponent(slot, clamp(strength, 0, 2));
  }

  /** Blades crossed by the cut plane within radius of center lose their top. */
  cut(plane, center, radius) {
    if (!this.M || !plane || !center) return 0;
    const n = plane.normal, r2 = radius * radius;
    let count = 0;
    this._forChunks(center.x, center.z, radius, (c) => {
      const s = this.cStart[c], e = s + this.cClumps[c] + this.cFlowers[c];
      let touched = false;
      for (let j = s; j < e; j++) {
        const o = j * 4, x = this.mOff[o], y = this.mOff[o + 1], z = this.mOff[o + 2];
        const dx = x - center.x, dz = z - center.z;
        if (dx * dx + dz * dz > r2) continue;
        const dist = plane.distanceToPoint(_plane.set(x, y, z));
        const H = this.mH[j];
        let k = 1;
        if (Math.abs(n.y) > 0.25) {
          const cross = -dist / n.y;                 // height above the root where the plane crosses
          if (cross > 0 && cross < H) k = Math.max(0.15, cross / H);
        } else if (Math.abs(dist) < 0.3) k = 0.18;
        if (k < this.mCut[j]) { this.mCut[j] = k; this._refresh(j, false); touched = true; count++; }
      }
      if (touched) this._upload(c);
    });
    return count;
  }

  /** Re-sync instances in radius with the terrain (heights + state). */
  refresh(pos, radius) {
    if (!this.M || !pos) return;
    const r2 = radius * radius;
    this._forChunks(pos.x, pos.z, radius, (c) => {
      const s = this.cStart[c], e = s + this.cClumps[c] + this.cFlowers[c];
      for (let j = s; j < e; j++) {
        const dx = this.mOff[j * 4] - pos.x, dz = this.mOff[j * 4 + 2] - pos.z;
        if (dx * dx + dz * dz <= r2) this._refresh(j, true);
      }
      this._upload(c);
    });
  }

  update(dt) {
    const g = this.game;
    SHARED.uTime.value = g.time.now;
    const w = g.worldFX?.wind;
    if (w) SHARED.uWind.value.set(w.x, w.z);
    const head = g.rig?.head;
    if (!head) return;
    this.uCenter.value.copy(head);
    if (!this.M) return;
    const dx = head.x - this._center.x, dz = head.z - this._center.y;
    if (this._forceRecenter || dx * dx + dz * dz > RECENTER * RECENTER) this._recenter(head.x, head.z);
  }

  /** Rebuild placement from the current terrain (called automatically when the whole map changes). */
  rebuild() { this._rebuild(); }

  // ---------------------------------------------------------------- placement
  _rebuild() {
    const t = this.terrain, N = t.N, L = this.L, c = this.cfg, cell = t.cell;
    // live window bounds (classic: -64 .. 64); clumps stay 5 cm inside
    const lx0 = t.ox + 0.05, lx1 = t.ox + t.size - 0.05, lz0 = t.oz + 0.05, lz1 = t.oz + t.size - 0.05;
    const rng = makeRng(((this.game.seed || 1) ^ 0x6a09e667) >>> 0);
    const X = [], Z = [], CELL = [], HB = [], KIND = [], RANK = [];
    const clumps = [], flowers = [];
    for (let cz = 0; cz < L; cz++) {
      for (let cx = 0; cx < L; cx++) {
        const ci = cz * L + cx;
        clumps.length = 0; flowers.length = 0;
        for (let iz = cz * CH; iz < Math.min(N, cz * CH + CH); iz++) {
          for (let ix = cx * CH; ix < Math.min(N, cx * CH + CH); ix++) {
            const i = iz * N + ix, gr = t.grass[i];
            if (gr < 0.05) continue;
            const x0 = t.xOf(ix), z0 = t.zOf(iz);
            const patch = fbm2(x0 * 0.06, z0 * 0.06, 2, 5);
            const n = Math.floor(c.perCell * (0.4 + 0.6 * gr) + rng());
            for (let k = 0; k < n; k++) {
              const x = clamp(x0 + (rng() - 0.5) * cell, lx0, lx1);
              const z = clamp(z0 + (rng() - 0.5) * cell, lz0, lz1);
              clumps.push(X.length);
              X.push(x); Z.push(z); CELL.push(i); KIND.push(0); RANK.push(0);
              HB.push((0.3 + 0.28 * rng()) * (0.8 + 0.25 * gr) * (1 + 0.32 * patch));
            }
            // flowers grow in soft patches; colour is coherent per patch
            const fp = c.flowerRate * smoothstep(-0.15, 0.55, fbm2(x0 * 0.045 + 3.1, z0 * 0.045 - 7.3, 2, 9));
            if (rng() < fp * Math.max(1, n)) {
              const x = clamp(x0 + (rng() - 0.5) * cell, lx0, lx1);
              const z = clamp(z0 + (rng() - 0.5) * cell, lz0, lz1);
              const ck = (Math.floor((fbm2(x0 * 0.03, z0 * 0.03, 1, 21) * 0.5 + 0.5) * FLOWER_COLS.length * 1.6 + rng() * 1.2)) % FLOWER_COLS.length;
              flowers.push(X.length);
              X.push(x); Z.push(z); CELL.push(i); KIND.push(1 + ck); RANK.push(rng());
              HB.push(0.34 + 0.2 * rng());
            }
          }
        }
        // shuffle clumps, then assign stratified ascending ranks (prefix = uniform subsample)
        for (let k = clumps.length - 1; k > 0; k--) { const r = Math.floor(rng() * (k + 1)); const tmp = clumps[k]; clumps[k] = clumps[r]; clumps[r] = tmp; }
        for (let k = 0; k < clumps.length; k++) RANK[clumps[k]] = (k + rng()) / clumps.length;
        this.cClumps[ci] = clumps.length; this.cFlowers[ci] = flowers.length;
        // append this chunk (clumps by rank, then flowers) to the final order
        CHUNK_ORDER.push(...clumps, ...flowers);
      }
    }
    // final typed arrays in chunk order
    const M = CHUNK_ORDER.length;
    this.M = M;
    this.mOff = new Float32Array(M * 4); this.mCol = new Float32Array(M * 4);
    this.mCell = new Int32Array(M); this.mH = new Float32Array(M); this.mCut = new Float32Array(M).fill(1); this.mKind = new Uint8Array(M);
    let s = 0;
    for (let ci = 0; ci < L * L; ci++) { this.cStart[ci] = s; s += this.cClumps[ci] + this.cFlowers[ci]; }
    for (let j = 0; j < M; j++) {
      const src = CHUNK_ORDER[j];
      this.mOff[j * 4] = X[src]; this.mOff[j * 4 + 2] = Z[src]; this.mOff[j * 4 + 3] = RANK[src];
      this.mCell[j] = CELL[src]; this.mH[j] = HB[src]; this.mKind[j] = KIND[src];
    }
    CHUNK_ORDER.length = 0;
    for (let j = 0; j < M; j++) this._refresh(j, true);
    this._ver = t.version;
    this.stats.instances = M;
    this._forceRecenter = true;
  }

  /** Recompute one instance from the terrain state (height optional). */
  _refresh(j, heights) {
    const t = this.terrain, o = j * 4, i = this.mCell[j];
    if (heights) this.mOff[o + 1] = t.heightAt(this.mOff[o], this.mOff[o + 2]);
    const gr = t.grass[i], sc = t.scorch[i], kind = this.mKind[j];
    const mc = this.mCol;
    if (kind === 0) {
      let hs;
      if (gr > 0.04) hs = this.mH[j] * (0.5 + 0.5 * Math.min(1, gr * 1.25)) * (1 - 0.72 * smoothstep(0.25, 0.75, sc));
      else if (sc > 0.25 && t.soil[i] === 0) hs = this.mH[j] * 0.24;      // burnt black stubble
      else hs = 0;
      const col = t.aCol ? t.aCol.array : null;
      if (col) { mc[o] = col[i * 3]; mc[o + 1] = col[i * 3 + 1]; mc[o + 2] = col[i * 3 + 2]; }
      else { mc[o] = 0.1; mc[o + 1] = 0.25; mc[o + 2] = 0.05; }
      mc[o + 3] = hs * this.mCut[j];
    } else {
      const fc = FLOWER_COLS[kind - 1], fr = t.frozen[i], wet = t.wet[i];
      const dk = 1 - wet * 0.3;
      mc[o] = (fc.r + (WHITE.r - fc.r) * fr * 0.8) * dk;
      mc[o + 1] = (fc.g + (WHITE.g - fc.g) * fr * 0.8) * dk;
      mc[o + 2] = (fc.b + (WHITE.b - fc.b) * fr * 0.8) * dk;
      mc[o + 3] = gr > 0.04 && sc < 0.3 ? this.mH[j] * this.mCut[j] : 0;
    }
  }

  // ---------------------------------------------------------------- visible set
  _recenter(hx, hz) {
    this._forceRecenter = false;
    this._center.set(hx, hz);
    const t = this.terrain, c = this.cfg, L = this.L, cell = t.cell, cw = CH * cell;
    this.cMesh.fill(-1); this.cFlN.fill(0);
    const [near, far, fl] = this.bufs;
    let nN = 0, nF = 0, nFl = 0;
    const hcx = Math.floor(Math.round((hx - t.ox) / cell) / CH), hcz = Math.floor(Math.round((hz - t.oz) / cell) / CH);
    const ring = this.ring;
    for (let k = 0; k < ring.length; k += 2) {
      const cx = hcx + ring[k], cz = hcz + ring[k + 1];
      if (cx < 0 || cz < 0 || cx >= L || cz >= L) continue;
      const ci = cz * L + cx, ncl = this.cClumps[ci], nfl = this.cFlowers[ci];
      if (!ncl && !nfl) continue;
      const ax0 = t.ox + cx * cw - 0.5 * cell, az0 = t.oz + cz * cw - 0.5 * cell;
      const dx = Math.max(ax0 - hx, 0, hx - (ax0 + cw)), dz = Math.max(az0 - hz, 0, hz - (az0 + cw));
      const d = Math.sqrt(dx * dx + dz * dz);
      if (d > c.far) continue;
      const s = this.cStart[ci];
      if (ncl) {
        if (d < c.near) {
          if (nN + ncl <= near.cap) { this._copy(near, nN, s, ncl); this.cMesh[ci] = 0; this.cGpu[ci] = nN; this.cGpuN[ci] = ncl; nN += ncl; }
        } else {
          const f = 1 - (1 - c.minFrac) * smoothstep(c.near, c.far, Math.max(0, d - RECENTER));
          const cnt = Math.min(ncl, Math.ceil(ncl * f + 0.5));
          if (cnt > 0 && nF + cnt <= far.cap) { this._copy(far, nF, s, cnt); this.cMesh[ci] = 1; this.cGpu[ci] = nF; this.cGpuN[ci] = cnt; nF += cnt; }
        }
      }
      if (nfl && d < c.flowerFar && nFl + nfl <= fl.cap) {
        this._copy(fl, nFl, s + ncl, nfl); this.cFl[ci] = nFl; this.cFlN[ci] = nfl; nFl += nfl;
      }
    }
    const counts = [nN, nF, nFl];
    for (let b = 0; b < 3; b++) {
      const B = this.bufs[b];
      B.count = counts[b];
      B.geo.instanceCount = counts[b];
      if (counts[b] > 0) {
        B.aOff.clearUpdateRanges(); B.aCol.clearUpdateRanges();
        B.aOff.addUpdateRange(0, counts[b] * 4); B.aCol.addUpdateRange(0, counts[b] * 4);
        B.aOff.needsUpdate = true; B.aCol.needsUpdate = true;
      }
    }
    this.stats.near = nN; this.stats.far = nF; this.stats.flowers = nFl;
    this.stats.tris = nN * near.tris + nF * far.tris + nFl * fl.tris;
  }

  _copy(B, dst, src, n) {
    B.off.set(this.mOff.subarray(src * 4, (src + n) * 4), dst * 4);
    B.col.set(this.mCol.subarray(src * 4, (src + n) * 4), dst * 4);
  }

  /** Push a chunk's (already refreshed) master data to the GPU buffers it is mapped to. */
  _upload(ci) {
    const s = this.cStart[ci], m = this.cMesh[ci];
    if (m >= 0) {
      const B = this.bufs[m], g0 = this.cGpu[ci], n = this.cGpuN[ci];
      this._copy(B, g0, s, n);
      B.aOff.addUpdateRange(g0 * 4, n * 4); B.aCol.addUpdateRange(g0 * 4, n * 4);
      B.aOff.needsUpdate = true; B.aCol.needsUpdate = true;
    }
    const nf = this.cFlN[ci];
    if (nf > 0) {
      const B = this.bufs[2], g0 = this.cFl[ci];
      this._copy(B, g0, s + this.cClumps[ci], nf);
      B.aOff.addUpdateRange(g0 * 4, nf * 4); B.aCol.addUpdateRange(g0 * 4, nf * 4);
      B.aOff.needsUpdate = true; B.aCol.needsUpdate = true;
    }
  }

  /** Calls fn(chunkIndex) for chunks overlapping the square around (x, z) +- r. */
  _forChunks(x, z, r, fn) {
    const t = this.terrain, L = this.L;
    const cx0 = Math.max(0, Math.floor(Math.floor(t.ix(x - r) - 1) / CH)), cx1 = Math.min(L - 1, Math.floor(Math.ceil(t.ix(x + r) + 1) / CH));
    const cz0 = Math.max(0, Math.floor(Math.floor(t.iz(z - r) - 1) / CH)), cz1 = Math.min(L - 1, Math.floor(Math.ceil(t.iz(z + r) + 1) / CH));
    for (let cz = cz0; cz <= cz1; cz++) for (let cx = cx0; cx <= cx1; cx++) fn(cz * L + cx);
  }

  _onTerrain(x0, z0, x1, z1) {
    const t = this.terrain, N = t.N, L = this.L;
    if (x0 <= 0 && z0 <= 0 && x1 >= N - 1 && z1 >= N - 1) { this._rebuild(); return; }
    if (!this.M) return;
    // one terrain update can call this once per dirty rect: decide "heights changed" once per update
    if (t.updateSeq === undefined || t.updateSeq !== this._seq) { this._seq = t.updateSeq; this._heights = t.version !== this._ver; this._ver = t.version; }
    const heights = this._heights;
    x0 = Math.max(0, x0 - 1); z0 = Math.max(0, z0 - 1); x1 = Math.min(N - 1, x1 + 1); z1 = Math.min(N - 1, z1 + 1);
    const cx0 = Math.floor(x0 / CH), cx1 = Math.min(L - 1, Math.floor(x1 / CH));
    const cz0 = Math.floor(z0 / CH), cz1 = Math.min(L - 1, Math.floor(z1 / CH));
    for (let cz = cz0; cz <= cz1; cz++) {
      for (let cx = cx0; cx <= cx1; cx++) {
        const ci = cz * L + cx, s = this.cStart[ci], e = s + this.cClumps[ci] + this.cFlowers[ci];
        if (e === s) continue;
        for (let j = s; j < e; j++) {
          const i = this.mCell[j], ix = i % N, iz = (i / N) | 0;
          if (ix < x0 || ix > x1 || iz < z0 || iz > z1) continue;
          this._refresh(j, heights);
        }
        this._upload(ci);
      }
    }
  }
}

// scratch list used by _rebuild (instance indices in final chunk order)
const CHUNK_ORDER = [];
