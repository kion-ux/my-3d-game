// Shared decal pool (design gore.md 2.9 / vfx B4 "fx-decal"): flat marks lying on the ground, on walls and on resting
// pieces, all drawn in ONE instanced draw call (0 draws while the pool is empty). Built by the gore blood package (G5)
// because no decal system existed yet; the signature is the one the graphics plan proposed, so its decal package can
// adopt this file (add atlas cells and kinds) instead of building a second pool.
//
//   decals.add(kind, pos, normal, opts) -> handle | -1
//     kind: a registered kind name (KINDS below: blood_splat_a/b/c, blood_pool, blood_streak, blood_drip)
//     opts: { radius (m, half size), aspect (y / x), rot (rad about the normal) | dir (Vector3, the +y of the mark is
//             aligned with dir projected onto the surface), color (0xRRGGBB, sRGB), life (s), fade (s, default 3),
//             grow0 (start scale 0..1), growT (s), wetT (s: wet + glossy -> dry + dark over this time),
//             host (an object with .position and .alive, e.g. a piece: the mark is removed when the host moves
//             > 0.15 m or dies), ground (true: removed when the terrain under it is edited), quota (max marks of the
//             same group: the oldest of the group is recycled), maxCover (drop the mark when that many marks of the
//             same group already cover its centre) }
//   decals.setRadius(handle, r)    decals.remove(handle)    decals.clear(group?)    decals.count(group?)
//   decals.alive(handle) -> bool   decals.stats() -> { n, cap, byGroup }   decals.update(dt)
// Ages, growth, drying and fading are computed in the shaders from the birth time (no per-frame uniform churn besides
// uTime). No allocation per frame. Atlas: one procedural 512 x 256 RGBA texture (R = coverage, G = thickness), baked
// once on first use by bakeDecalAtlas() (pure, Node-testable).
import * as THREE from 'three';

export const ATLAS_W = 512, ATLAS_H = 256, CELL = 128, GRID_X = 4, GRID_Y = 2;

/** kind -> { cell, group, anchorTop (grows downward from the top edge, wall drips) } */
export const KINDS = {
  blood_splat_a: { cell: 0, group: 'blood' },
  blood_splat_b: { cell: 1, group: 'blood' },
  blood_splat_c: { cell: 2, group: 'blood' },
  blood_pool: { cell: 3, group: 'bloodpool' },      // own group: splats never recycle a pool (pools have their own cap)
  blood_streak: { cell: 4, group: 'blood' },
  blood_drip: { cell: 5, group: 'blood', anchorTop: true },
};
const GROUPS = ['blood', 'bloodpool', 'other'];
const groupId = (g) => { const i = GROUPS.indexOf(g); return i < 0 ? 2 : i; };

/** Pool size by quality tier (design 3.3: low 64, quest 112, high 192). */
export const DECAL_POOL = { low: 64, quest: 112, high: 192 };

// ------------------------------------------------------------------------------------------ atlas (pure)
function rng(seed) {
  let s = seed >>> 0;
  return () => { s = (s + 0x6d2b79f5) >>> 0; let t = s; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; };
}

/** Metaball shapes (cell space -1..1, +y up) for each cell. Each ball: [x, y, r, sx, sy] (sx / sy: ellipse squash). */
function cellBalls(cell) {
  const R = rng(1000 + cell * 77), B = [];
  const ball = (x, y, r, sx = 1, sy = 1) => B.push([x, y, r, sx, sy]);
  const chain = (x, y, ang, len, r0, r1, n) => { for (let i = 0; i < n; i++) { const t = i / (n - 1); ball(x + Math.cos(ang) * len * t, y + Math.sin(ang) * len * t, r0 + (r1 - r0) * t); } };
  if (cell === 0) {            // round splat: core, lobes, spikes, satellites
    ball(0, 0, 0.30);
    for (let i = 0; i < 10; i++) { const a = i / 10 * 6.283 + R() * 0.5, d = 0.22 + R() * 0.18; ball(Math.cos(a) * d, Math.sin(a) * d, 0.07 + R() * 0.07); }
    for (let i = 0; i < 6; i++) { const a = R() * 6.283; chain(Math.cos(a) * 0.3, Math.sin(a) * 0.3, a, 0.28 + R() * 0.25, 0.05, 0.018, 6); }
    for (let i = 0; i < 16; i++) { const a = R() * 6.283, d = 0.55 + R() * 0.38; ball(Math.cos(a) * d, Math.sin(a) * d, 0.012 + R() * 0.035); }
  } else if (cell === 1) {     // directional splat: elongated body toward +y, tail of drops, forward satellites
    ball(0, -0.35, 0.26, 1, 0.75);
    ball(0, -0.12, 0.2, 1, 0.8);
    for (let i = 0; i < 6; i++) ball((R() - 0.5) * 0.3, -0.4 + R() * 0.3, 0.06 + R() * 0.06);
    chain(0.02, 0.0, 1.57 + (R() - 0.5) * 0.2, 0.6, 0.1, 0.03, 9);
    for (let i = 0; i < 4; i++) { const a = 1.57 + (R() - 0.5) * 1.2; chain(0, -0.2, a, 0.45 + R() * 0.3, 0.05, 0.015, 6); }
    for (let i = 0; i < 14; i++) { const a = 1.57 + (R() - 0.5) * 1.3, d = 0.45 + R() * 0.5; ball(Math.cos(a) * d, -0.15 + Math.sin(a) * d, 0.012 + R() * 0.03); }
  } else if (cell === 2) {     // scattered small drops
    for (let i = 0; i < 26; i++) { const a = R() * 6.283, d = Math.sqrt(R()) * 0.78; ball(Math.cos(a) * d, Math.sin(a) * d, 0.025 + R() * R() * 0.09); }
  } else if (cell === 3) {     // pool: big soft disc with a wobbly rim
    ball(0, 0, 0.58);
    for (let i = 0; i < 9; i++) { const a = i / 9 * 6.283 + R() * 0.4, d = 0.45 + R() * 0.12; ball(Math.cos(a) * d, Math.sin(a) * d, 0.16 + R() * 0.1); }
  } else if (cell === 4) {     // streak / smear along +y
    for (let k = 0; k < 4; k++) { const x = (k - 1.5) * 0.14 + (R() - 0.5) * 0.06; chain(x, -0.8 + R() * 0.2, 1.57 + (R() - 0.5) * 0.06, 1.3 + R() * 0.3, 0.07 + R() * 0.03, 0.02, 14); }
    ball(0, -0.72, 0.2, 1.3, 0.8);
  } else if (cell === 5) {     // wall drip: blob at the top, runs downward ending in bulbs
    ball(0, 0.78, 0.2, 1.3, 0.7);
    chain(0.0, 0.7, -1.57, 1.3, 0.05, 0.035, 18); ball(0, -0.62, 0.075);
    chain(-0.16, 0.72, -1.57, 0.7, 0.035, 0.025, 10); ball(-0.16, 0.0, 0.055);
    chain(0.15, 0.72, -1.57, 0.45, 0.03, 0.02, 8); ball(0.15, 0.25, 0.045);
  }
  return B;
}

/** RGBA atlas: R = coverage (0..255), G = thickness, B = 0, A = 255. Pure (no DOM). */
export function bakeDecalAtlas() {
  const out = new Uint8Array(ATLAS_W * ATLAS_H * 4);
  for (let i = 3; i < out.length; i += 4) out[i] = 255;
  for (let cell = 0; cell < 6; cell++) {
    const B = cellBalls(cell), cx0 = (cell % GRID_X) * CELL, cy0 = ((cell / GRID_X) | 0) * CELL;
    for (let py = 0; py < CELL; py++) {
      const y = 1 - (py + 0.5) / CELL * 2;     // texture row 0 = top? DataTexture row 0 is v = 0 (bottom): flip below
      for (let px = 0; px < CELL; px++) {
        const x = (px + 0.5) / CELL * 2 - 1;
        let f = 0;
        for (let k = 0; k < B.length; k++) {
          const b = B[k], dx = (x - b[0]) / b[3], dy = (y - b[1]) / b[4], d2 = dx * dx + dy * dy, r2 = b[2] * b[2];
          if (d2 < r2 * 16) f += r2 / Math.max(d2, 1e-6);
        }
        // fade to 0 at the cell border (mip bleeding)
        const edge = Math.min(1, (1 - Math.max(Math.abs(x), Math.abs(y))) * 12);
        const cov = Math.max(0, Math.min(1, (f - 0.85) / 0.3)) * Math.max(0, edge);
        const th = Math.max(0, Math.min(1, (f - 1) * 0.35)) * Math.max(0, edge);
        // v = 0 is the bottom row of a DataTexture (flipY false): row index from the bottom
        const row = cy0 + (CELL - 1 - py), o = (row * ATLAS_W + cx0 + px) * 4;
        out[o] = Math.round(cov * 255); out[o + 1] = Math.round(th * 255);
      }
    }
  }
  return out;
}

// ------------------------------------------------------------------------------------------ shaders
const VS_PARS = /* glsl */`
attribute vec4 aDecA;   // birth, life, growT, grow0
attribute vec4 aDecB;   // linear rgb, wetT
attribute vec4 aDecC;   // atlas cell, anchorTop, fade, alpha
uniform float uDecTime;
varying vec2 vDecUv;
varying vec4 vDecCol;   // rgb, alpha
varying float vDecWet;
`;
const VS_BEGIN = /* glsl */`
#include <begin_vertex>
{
  float age = uDecTime - aDecA.x;
  float g = aDecA.z > 0.0 ? mix(aDecA.w, 1.0, smoothstep(0.0, aDecA.z, age)) : 1.0;
  if (aDecC.y > 0.5) { transformed.y = 0.5 - (0.5 - position.y) * g; transformed.x *= mix(0.85, 1.0, g); }
  else transformed.xy *= g;
  float cell = aDecC.x;
  vec2 c0 = vec2(mod(cell, ${GRID_X}.0), floor(cell / ${GRID_X}.0));
  vDecUv = (c0 + uv) / vec2(${GRID_X}.0, ${GRID_Y}.0);
  float wet = aDecB.w > 0.0 ? clamp(1.0 - age / aDecB.w, 0.0, 1.0) : 0.0;
  vDecWet = wet;
  // drying: colour darkens toward a brown-black (computed in linear space)
  vec3 dry = aDecB.rgb * vec3(0.42, 0.33, 0.33);
  vDecCol.rgb = mix(dry, aDecB.rgb, wet * 0.85 + 0.15);
  float fade = aDecC.z > 0.0 ? clamp((aDecA.y - age) / aDecC.z, 0.0, 1.0) : 1.0;
  vDecCol.a = aDecC.w * fade * step(0.0, age);
}
`;
const FS_PARS = /* glsl */`
uniform sampler2D uDecAtlas;
varying vec2 vDecUv;
varying vec4 vDecCol;
varying float vDecWet;
`;
const FS_COLOR = /* glsl */`
#include <color_fragment>
vec4 decT = texture2D(uDecAtlas, vDecUv);
float decCov = decT.r * vDecCol.a;
if (decCov < 0.02) discard;
// thick centre a bit darker, the rim (thin film) lighter and redder; dried marks keep a darker coffee ring
float decTh = decT.g;
vec3 decRgb = vDecCol.rgb * mix(1.25, 0.8, smoothstep(0.0, 0.6, decTh));
decRgb *= 1.0 - (1.0 - vDecWet) * 0.25 * (1.0 - smoothstep(0.0, 0.15, decTh)) * step(0.05, decT.r);
diffuseColor.rgb = decRgb;
diffuseColor.a = decCov;
`;
const FS_SPEC = /* glsl */`
#include <specularmap_fragment>
specularStrength = vDecWet * (0.35 + 0.65 * smoothstep(0.05, 0.5, decT.g));
`;

// ------------------------------------------------------------------------------------------ pool
const _m = new THREE.Matrix4(), _q = new THREE.Quaternion(), _s = new THREE.Vector3(), _p = new THREE.Vector3();
const _x = new THREE.Vector3(), _y = new THREE.Vector3(), _z = new THREE.Vector3(), _c = new THREE.Color();
const UP = new THREE.Vector3(0, 1, 0);

export class Decals {
  constructor(game, cap = null) {
    this.game = game;
    this.cap = cap || DECAL_POOL[game?.qualityName] || DECAL_POOL.quest;
    const N = this.cap;
    this.n = 0;                                     // live marks = rendered instances [0, n)
    // records (stable slots, handle = gen * 4096 + slot)
    this.gen = new Uint32Array(N);
    this.used = new Uint8Array(N);
    this.ri = new Int32Array(N).fill(-1);           // record -> render index
    this.rr = new Int32Array(N).fill(-1);           // render index -> record
    this.grp = new Uint8Array(N);
    this.birth = new Float64Array(N);
    this.seq = new Float64Array(N); this._seq = 0;   // creation order (age ties at the same time)
    this.death = new Float64Array(N);
    this.px = new Float32Array(N); this.py = new Float32Array(N); this.pz = new Float32Array(N);
    this.rad = new Float32Array(N); this.aspect = new Float32Array(N);
    this.ground = new Uint8Array(N);
    this.host = new Array(N).fill(null);
    this.hx = new Float32Array(N); this.hy = new Float32Array(N); this.hz = new Float32Array(N);
    this.mat = new Float32Array(N * 16);            // per record: world matrix without the radius (for setRadius)
    this.time = 0;
    this._scan = 0;
    this.mesh = null;
    this._byGroup = { blood: 0, bloodpool: 0, other: 0 };
    this._st = { n: 0, cap: N, byGroup: this._byGroup };
    this.counts = new Int32Array(GROUPS.length);
    this._a = { A: new Float32Array(N * 4), B: new Float32Array(N * 4), C: new Float32Array(N * 4) };   // per record
  }

  /** Lazily builds the GPU side (atlas texture, material, instanced mesh). Safe without a scene (records only). */
  init(scene) {
    if (this.mesh || !scene) return;
    const N = this.cap;
    const tex = new THREE.DataTexture(bakeDecalAtlas(), ATLAS_W, ATLAS_H, THREE.RGBAFormat);
    tex.generateMipmaps = true; tex.minFilter = THREE.LinearMipmapLinearFilter; tex.magFilter = THREE.LinearFilter;
    tex.wrapS = tex.wrapT = THREE.ClampToEdgeWrapping; tex.colorSpace = THREE.NoColorSpace; tex.needsUpdate = true;
    this.tex = tex;
    this.uTime = { value: 0 };
    const mat = new THREE.MeshPhongMaterial({ color: 0xffffff, specular: 0x4a3a3a, shininess: 90, transparent: true, depthWrite: false,
      polygonOffset: true, polygonOffsetFactor: -2, polygonOffsetUnits: -4 });
    mat.name = 'fx-decal';
    mat.onBeforeCompile = (sh) => {
      sh.uniforms.uDecTime = this.uTime; sh.uniforms.uDecAtlas = { value: tex };
      sh.vertexShader = VS_PARS + sh.vertexShader.replace('#include <begin_vertex>', VS_BEGIN);
      sh.fragmentShader = FS_PARS + sh.fragmentShader.replace('#include <color_fragment>', FS_COLOR).replace('#include <specularmap_fragment>', FS_SPEC);
    };
    mat.customProgramCacheKey = () => 'fx-decal-v1';
    this.material = mat;
    const geo = new THREE.PlaneGeometry(1, 1);
    const mk = () => new THREE.InstancedBufferAttribute(new Float32Array(N * 4), 4).setUsage(THREE.DynamicDrawUsage);
    this.aA = mk(); this.aB = mk(); this.aC = mk();
    geo.setAttribute('aDecA', this.aA); geo.setAttribute('aDecB', this.aB); geo.setAttribute('aDecC', this.aC);
    const mesh = new THREE.InstancedMesh(geo, mat, N);
    mesh.name = 'fx-decal';
    mesh.count = 0; mesh.visible = false;
    mesh.frustumCulled = false; mesh.matrixAutoUpdate = false;
    mesh.renderOrder = 2;
    mesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    this.mesh = mesh;
    // replay records added before init
    for (let r = 0; r < N; r++) if (this.used[r]) this._writeRender(r);
    scene.add(mesh);
  }

  _handle(r) { return this.gen[r] * 4096 + r; }
  _rec(h) { if (!(h >= 0)) return -1; const r = h % 4096; return r < this.cap && this.used[r] && this.gen[r] === Math.floor(h / 4096) ? r : -1; }
  alive(h) { return this._rec(h) >= 0; }
  count(group) { return group ? this.counts[groupId(group)] : this.n; }

  /** Number of live marks of a group whose disc covers the point (within 0.8 radius). */
  cover(group, x, y, z) {
    const gi = groupId(group);
    let k = 0;
    for (let i = 0; i < this.n; i++) {
      const r = this.rr[i];
      if (this.grp[r] !== gi) continue;
      const dx = this.px[r] - x, dy = this.py[r] - y, dz = this.pz[r] - z, rr = this.rad[r] * 0.8;
      if (dx * dx + dy * dy + dz * dz < rr * rr) k++;
    }
    return k;
  }

  /** Oldest live record of a group (or -1). */
  _oldest(gi) {
    let best = -1, bt = Infinity;
    for (let i = 0; i < this.n; i++) { const r = this.rr[i]; if (this.grp[r] === gi && this.seq[r] < bt) { bt = this.seq[r]; best = r; } }
    return best;
  }

  add(kind, pos, normal, opts = {}) {
    const K = KINDS[kind];
    if (!K || !pos) return -1;
    const gi = groupId(K.group);
    if (opts.maxCover && this.cover(K.group, pos.x, pos.y, pos.z) >= opts.maxCover) return -1;
    if (opts.quota !== undefined) {
      if (opts.quota <= 0) return -1;
      while (this.counts[gi] >= opts.quota) { const o = this._oldest(gi); if (o < 0) break; this._free(o); }
    }
    let r = -1;
    if (this.n < this.cap) { for (let i = 0; i < this.cap; i++) if (!this.used[i]) { r = i; break; } }
    if (r < 0) { const o = this._oldest(gi); if (o < 0) return -1; this._free(o); r = o; }   // never evicts another group
    const now = this.time;
    this.used[r] = 1; this.gen[r] = (this.gen[r] + 1) % 1048576; this.grp[r] = gi; this.counts[gi]++;
    this.birth[r] = now; this.seq[r] = ++this._seq; const life = opts.life ?? 45; this.death[r] = now + life;
    this.px[r] = pos.x; this.py[r] = pos.y; this.pz[r] = pos.z;
    this.rad[r] = Math.max(0.005, opts.radius ?? 0.1); this.aspect[r] = opts.aspect ?? 1;
    this.ground[r] = opts.ground ? 1 : 0;
    const h = opts.host || null;
    this.host[r] = h;
    if (h && h.position) { this.hx[r] = h.position.x; this.hy[r] = h.position.y; this.hz[r] = h.position.z; }
    // basis: z = normal, y = dir projected on the surface (or rot about the normal)
    _z.set(normal?.x ?? 0, normal?.y ?? 1, normal?.z ?? 0);
    if (_z.lengthSq() < 1e-8) _z.set(0, 1, 0);
    _z.normalize();
    if (opts.dir) { _y.copy(opts.dir).addScaledVector(_z, -opts.dir.dot(_z)); }
    else _y.set(0, 0, 0);
    if (_y.lengthSq() < 1e-6) {
      // vertical marks (walls): +y is world up projected; flat marks: any tangent
      _y.copy(Math.abs(_z.y) < 0.9 ? UP : _x.set(1, 0, 0)).addScaledVector(_z, -(Math.abs(_z.y) < 0.9 ? _z.y : _z.x));
    }
    _y.normalize();
    _x.crossVectors(_y, _z).normalize();
    const rot = opts.rot || 0;
    if (rot) { const c = Math.cos(rot), s = Math.sin(rot); _p.copy(_x).multiplyScalar(c).addScaledVector(_y, s); _y.multiplyScalar(c).addScaledVector(_x, -s); _x.copy(_p); }
    const lift = (opts.lift ?? 0.004) + (this.counts[gi] % 8) * 0.0007;     // small stagger against coplanar fighting; walls/pieces lift more (collider vs mesh)
    _m.makeBasis(_x, _y, _z).setPosition(pos.x + _z.x * lift, pos.y + _z.y * lift, pos.z + _z.z * lift);
    _m.toArray(this.mat, r * 16);
    // render data
    this.ri[r] = this.n; this.rr[this.n] = r; this.n++;
    const o = r * 4;
    const A = this._a.A, Bv = this._a.B, C = this._a.C;
    A[o] = now; A[o + 1] = life; A[o + 2] = opts.growT ?? 0; A[o + 3] = opts.grow0 ?? 1;
    _c.set(opts.color ?? 0x6a0707);
    Bv[o] = _c.r; Bv[o + 1] = _c.g; Bv[o + 2] = _c.b; Bv[o + 3] = opts.wetT ?? 0;
    C[o] = K.cell; C[o + 1] = K.anchorTop ? 1 : 0; C[o + 2] = opts.fade ?? 3; C[o + 3] = opts.alpha ?? 1;
    this._writeRender(r);
    return this._handle(r);
  }

  /** Change the radius (pools growing). */
  setRadius(h, radius) {
    const r = this._rec(h);
    if (r < 0) return false;
    this.rad[r] = radius;
    if (this.mesh) this._writeMatrix(r, this.ri[r]);
    return true;
  }

  _writeMatrix(r, i) {
    _m.fromArray(this.mat, r * 16);
    const s = this.rad[r] * 2;
    _s.set(s, s * this.aspect[r], 1);
    _m.scale(_s);
    this.mesh.setMatrixAt(i, _m);
    this.mesh.instanceMatrix.needsUpdate = true;
  }

  _writeRender(r) {
    if (!this.mesh) return;
    const i = this.ri[r], o = r * 4, d = i * 4, a = this._a;
    this._writeMatrix(r, i);
    for (let k = 0; k < 4; k++) { this.aA.array[d + k] = a.A[o + k]; this.aB.array[d + k] = a.B[o + k]; this.aC.array[d + k] = a.C[o + k]; }
    this.aA.needsUpdate = this.aB.needsUpdate = this.aC.needsUpdate = true;
    this.mesh.count = this.n; this.mesh.visible = this.n > 0;
  }

  /** Remove the oldest mark of a group; false when the group is empty. */
  evictOldest(group) { const r = this._oldest(groupId(group)); if (r < 0) return false; this._free(r); return true; }

  remove(h) { const r = this._rec(h); if (r >= 0) this._free(r); return r >= 0; }

  _free(r) {
    if (!this.used[r]) return;
    this.used[r] = 0; this.host[r] = null; this.counts[this.grp[r]]--;
    const i = this.ri[r], last = this.n - 1;
    this.ri[r] = -1;
    if (i !== last) {
      const lr = this.rr[last];
      this.rr[i] = lr; this.ri[lr] = i;
      if (this.mesh) {
        // move the last instance into the hole
        const M = this.mesh.instanceMatrix.array;
        for (let k = 0; k < 16; k++) M[i * 16 + k] = M[last * 16 + k];
        for (let k = 0; k < 4; k++) { this.aA.array[i * 4 + k] = this.aA.array[last * 4 + k]; this.aB.array[i * 4 + k] = this.aB.array[last * 4 + k]; this.aC.array[i * 4 + k] = this.aC.array[last * 4 + k]; }
      }
    }
    this.rr[last] = -1;
    this.n = last;
    if (this.mesh) {
      this.mesh.instanceMatrix.needsUpdate = true;
      this.aA.needsUpdate = this.aB.needsUpdate = this.aC.needsUpdate = true;
      this.mesh.count = this.n; this.mesh.visible = this.n > 0;
    }
  }

  /** Remove every mark (of a group, or all). */
  clear(group = null) {
    const gi = group ? groupId(group) : -1;
    for (let i = this.n - 1; i >= 0; i--) { const r = this.rr[i]; if (gi < 0 || this.grp[r] === gi) this._free(r); }
  }

  stats() {
    this._st.n = this.n;
    this._byGroup.blood = this.counts[0]; this._byGroup.bloodpool = this.counts[1]; this._byGroup.other = this.counts[2];
    return this._st;
  }

  update(dt) {
    this.time += dt;
    if (this.uTime) this.uTime.value = this.time;
    if (!this.n) return;
    // hygiene, round robin (<= 8 marks per frame): expired, host moved / gone, terrain edited under a ground mark
    const ter = this.game?.terrain;
    const k = Math.min(this.n, 8);
    for (let j = 0; j < k; j++) {
      if (this._scan >= this.n) this._scan = 0;
      const r = this.rr[this._scan];
      let kill = this.time >= this.death[r];
      const h = this.host[r];
      if (!kill && h) {
        if (h.alive === false || !h.position) kill = true;
        else { const dx = h.position.x - this.hx[r], dy = h.position.y - this.hy[r], dz = h.position.z - this.hz[r]; kill = dx * dx + dy * dy + dz * dz > 0.0225; }
      }
      if (!kill && this.ground[r] && ter && ter.heightAt) {
        const gy = ter.heightAt(this.px[r], this.pz[r]);
        kill = Math.abs(gy - this.py[r]) > 0.08;
      }
      if (kill) this._free(r); else this._scan++;
    }
  }
}
