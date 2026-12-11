// Water: one opaque stylised water plane at terrain.waterLevel (terrain above it occludes it; it is
// drawn after the terrain so hidden pixels are early-z rejected). The fragment shader knows the local
// depth from a small RGBA8 DataTexture built from terrain heights (R = depth, G = frost mask), giving
// shallow/deep colour, soft shoreline foam, sky reflection (fresnel), sun glints, ripple rings
// (uniform ring buffer) and frozen patches. Freezing spawns walkable 'ice' box pieces tiled on the
// vertex grid (frozen mask = one byte per terrain vertex), melting removes them.
import * as THREE from 'three';
import { SHARED, GLSL_HASH, visualTier } from './skyShared.js';
import { clamp } from '../core/math.js';

const MAX_RIPPLES = 8;
const MAX_ICE_TILES = 600;
const TILE = new THREE.Vector3(1, 0.25, 1);   // ice tile size (m)
const _v = new THREE.Vector3();

const VS = /* glsl */`
#include <common>
#include <fog_pars_vertex>
varying vec3 vWorld;
void main() {
  vec4 wp = modelMatrix * vec4(position, 1.0);
  vWorld = wp.xyz;
  vec4 mvPosition = viewMatrix * wp;
  gl_Position = projectionMatrix * mvPosition;
  #include <fog_vertex>
}`;

const FS = /* glsl */`
#include <common>
#include <fog_pars_fragment>
${GLSL_HASH}
uniform sampler2D uNoise;
uniform sampler2D uDepth;
uniform float uTime;
uniform vec4 uGrid;
uniform vec2 uGridO;
uniform vec3 uSunDir, uSunColor, uZenith, uHorizon, uDeep, uShallow, uFoam, uHemiSky;
uniform vec4 uRipples[${MAX_RIPPLES}];
varying vec3 vWorld;
void main() {
  vec2 xz = vWorld.xz;
  // ---- depth below the surface (outside the terrain window = deep lake); window centre = uGridO + half
  vec2 gc = uGridO + uGrid.x;
  float inside = step(abs(xz.x - gc.x), uGrid.x - 0.5) * step(abs(xz.y - gc.y), uGrid.x - 0.5);
  vec4 dt = texture2D(uDepth, (xz - uGridO + 0.5) / uGrid.y);
  float depth = mix(4.0, dt.r * 3.5 - 0.5, inside);
  float frost = dt.g * inside;
  // ---- waves: two scrolling gradient samples of the noise texture
  vec4 n1 = texture2D(uNoise, xz * 0.043 + vec2(uTime * 0.011, uTime * 0.006));
  vec4 n2 = texture2D(uNoise, xz * 0.12 + vec2(-uTime * 0.019, uTime * 0.023));
  vec2 grad = (n1.gb - 0.5) * 0.9 + (n2.gb - 0.5) * 0.55;
#ifdef HIGH
  vec4 n3 = texture2D(uNoise, xz * 0.31 + vec2(uTime * 0.031, -uTime * 0.017));
  grad += (n3.gb - 0.5) * 0.3;
#endif
  // ---- ripple rings (disturb / splash)
  float ring = 0.0;
  for (int i = 0; i < ${MAX_RIPPLES}; i++) {
    vec4 r = uRipples[i];
    float age = uTime - r.z;
    if (age < 0.0 || age > 3.2 || r.w <= 0.0) continue;
    vec2 dv = xz - r.xy;
    float d = length(dv);
    float rad = 0.3 + age * (1.6 + r.w * 0.8);
    float w = exp(-(d - rad) * (d - rad) * 5.0) * r.w * exp(-age * 1.15);
    grad += dv / (d + 0.001) * w * 1.4 * sin((d - rad) * 9.0);
    ring += w;
  }
  vec3 N = normalize(vec3(-grad.x * 0.45, 1.0, -grad.y * 0.45));
  vec3 V = normalize(cameraPosition - vWorld);
  float ndv = max(dot(N, V), 0.0);
  float fres = 0.04 + 0.96 * pow(1.0 - ndv, 5.0);
  vec3 R = reflect(-V, N);
  vec3 sky = mix(uHorizon * 0.75, uZenith * 1.1, smoothstep(-0.02, 0.3, R.y));
  // ---- body colour: shallow turquoise over the bed, deep teal
  float shallow = 1.0 - smoothstep(0.0, 1.8, depth);
  vec3 body = mix(uDeep, uShallow, shallow);
  body *= 0.85 + 0.3 * n1.r;                                  // gentle colour shift
  vec3 col = mix(body, sky, clamp(fres, 0.0, 0.55));
  // ---- sun glints / sparkles
  float spec = pow(max(dot(R, uSunDir), 0.0), 220.0);
  float spark = smoothstep(0.72, 0.95, n2.a) * pow(max(dot(R, uSunDir), 0.0), 18.0);
  col += uSunColor * (spec * 0.55 + spark * 0.35) * (1.0 - frost);
  // ---- shoreline foam (noisy, animated) + ripple foam
  float fn = texture2D(uNoise, xz * 0.33 + vec2(uTime * 0.025, -uTime * 0.018)).a;
  float shore = 1.0 - smoothstep(0.0, 0.13, depth + (fn - 0.5) * 0.12);
  float band = smoothstep(0.45, 0.55, fract(depth * 3.0 - uTime * 0.18 + fn * 0.6)) * smoothstep(0.08, 0.16, depth) * (1.0 - smoothstep(0.22, 0.45, depth));
  float foam = clamp(shore * 0.85 + band * 0.25 + ring * 0.45, 0.0, 1.0) * inside;
  col = mix(col, uFoam * (0.55 + 0.25 * uHemiSky), foam * 0.85);
  // ---- frost / ice sheet (pieces draw the real ice; this shows at the borders and without pieces)
  if (frost > 0.01) {
    float crack = 1.0 - smoothstep(0.0, 0.03, abs(n2.r - 0.5));
    vec3 ice = mix(vec3(0.62, 0.82, 0.9), vec3(0.88, 0.96, 1.0), n1.a) * (0.45 + 0.25 * uHemiSky);
    ice = mix(ice, ice * 0.7, crack * 0.5);
    col = mix(col, ice, smoothstep(0.25, 0.75, frost));
  }
  gl_FragColor = vec4(col, 1.0);
  #include <colorspace_fragment>
  #include <fog_fragment>
}`;

export class Water {
  constructor(game) {
    this.game = game;
    this.mesh = null;
    this.tiles = new Map();            // vertex index -> ice piece
    this.rippleSlot = 0;
    this._tileCheckT = 0;
    this._inWater = new WeakMap();     // combatant/piece -> was submerged
    this._pieceCursor = 0;
  }

  init(scene) {
    const g = this.game, t = g.terrain;
    this.tier = visualTier(g);
    this.N = t.N;
    const n = t.N * t.N;
    this.frozen = new Uint8Array(n);
    this.depthData = new Uint8Array(n * 4);
    this.depthTex = new THREE.DataTexture(this.depthData, t.N, t.N, THREE.RGBAFormat, THREE.UnsignedByteType);
    this.depthTex.magFilter = THREE.LinearFilter;
    this.depthTex.minFilter = THREE.LinearFilter;
    this.depthTex.wrapS = this.depthTex.wrapT = THREE.ClampToEdgeWrapping;
    this.depthTex.needsUpdate = true;
    const ripples = [];
    for (let i = 0; i < MAX_RIPPLES; i++) ripples.push(new THREE.Vector4(0, 0, -99, 0));
    this.uniforms = {
      ...THREE.UniformsUtils.clone(THREE.UniformsLib.fog),
      uNoise: SHARED.uNoise, uDepth: { value: this.depthTex }, uTime: SHARED.uTime, uGrid: SHARED.uGrid, uGridO: SHARED.uGridO,
      uSunDir: SHARED.uSunDir, uSunColor: SHARED.uSunColor, uZenith: SHARED.uZenith, uHorizon: SHARED.uHorizon,
      uHemiSky: { value: new THREE.Color(1, 1, 1) },
      uDeep: { value: new THREE.Color(0x1b4d5c) }, uShallow: { value: new THREE.Color(0x4c968d) }, uFoam: { value: new THREE.Color(0xfff0e0) },
      uRipples: { value: ripples },
    };
    const mat = new THREE.ShaderMaterial({
      uniforms: this.uniforms, vertexShader: VS, fragmentShader: FS, fog: true,
      defines: this.tier === 'high' ? { HIGH: 1 } : {},
    });
    const geo = new THREE.PlaneGeometry(720, 720, 1, 1);
    geo.rotateX(-Math.PI / 2);
    this.mesh = new THREE.Mesh(geo, mat);
    this.mesh.name = 'water';
    this.mesh.position.y = t.waterLevel;
    this.mesh.renderOrder = 2;          // after terrain/props: hidden water pixels fail early-z
    this.mesh.frustumCulled = false;
    this.mesh.matrixAutoUpdate = false;
    this.mesh.updateMatrix();
    scene.add(this.mesh);
    this._depthVersion = -1;
    t.onChange((x0, z0, x1, z1) => this._onTerrain(x0, z0, x1, z1));
    this._writeDepth(0, 0, t.N - 1, t.N - 1);
    // bound callbacks (no per-call closures)
    this._freezeCb = (i, ix, iz) => this._freezeVertex(i, ix, iz);
    this._meltCb = (i) => this._meltVertex(i);
  }

  // ---------------------------------------------------------------- contract
  isWater(x, z) { return this.game.terrain.isWater(x, z); }
  levelAt(x, z) { return this.isWater(x, z) ? this.game.terrain.waterLevel : -Infinity; }
  /** Added: true if the water surface at (x, z) is frozen. */
  isFrozen(x, z) { const i = this.game.terrain.indexAt(x, z); return i >= 0 && this.frozen[i] > 0; }

  /** Freeze water in radius: frost mask + walkable ice tiles (pieces, if available). */
  freeze(pos, radius, owner = null) {
    const t = this.game.terrain;
    if (!t || radius <= 0) return 0;
    this._frozeCount = 0; this._owner = owner;
    this._dirty = false;
    t.forEachInRadius(pos.x, pos.z, radius, this._freezeCb);
    if (this._dirty) this.depthTex.needsUpdate = true;
    if (this._frozeCount > 0) {
      this.game.audio?.play?.('freeze', _v.set(pos.x, t.waterLevel, pos.z), { volume: Math.min(1, 0.3 + this._frozeCount * 0.02) });
      this.game.particles?.emit?.('frost', _v, Math.min(14, 2 + this._frozeCount), { speed: [0.3, 1.2], life: [0.4, 0.9] });
    }
    return this._frozeCount;
  }

  /** Melt ice in radius: removes ice tiles and clears the frost mask. */
  melt(pos, radius) {
    const t = this.game.terrain;
    if (!t || radius <= 0 || (this.tiles.size === 0 && !this._anyFrozen)) return 0;
    this._meltCount = 0; this._dirty = false;
    t.forEachInRadius(pos.x, pos.z, radius, this._meltCb);
    if (this._dirty) this.depthTex.needsUpdate = true;
    if (this._meltCount > 0) {
      _v.set(pos.x, t.waterLevel + 0.1, pos.z);
      this.game.particles?.emit?.('smoke', _v, Math.min(8, 1 + (this._meltCount >> 2)), { speed: [0.3, 0.9], life: [0.8, 1.6], color: 0xe8f2f8 });
      this.disturb(_v, Math.min(4, radius));
    }
    return this._meltCount;
  }

  /** Splash particles + ring + ripple at the water surface. */
  splash(pos, size = 1) {
    const g = this.game, wl = g.terrain.waterLevel;
    _v.set(pos.x, wl + 0.02, pos.z);
    g.particles?.burst?.('splash', _v, size);
    g.vfx?.ring?.(_v, null, { color: 0xe6f6ff, radius: 0.8 + size * 1.2, life: 0.55, width: 0.15 });
    g.audio?.play?.('splash', _v, { volume: clamp(0.3 + size * 0.4, 0.2, 1) });
    this.disturb(_v, size);
  }

  /** Ripple rings in the shader (ring buffer of recent disturbances). Ignored far from water. */
  disturb(pos, radius = 1) {
    const t = this.game.terrain;
    if (!t) return;
    const r = Math.max(0.5, radius);
    if (!t.isWater(pos.x, pos.z) && !t.isWater(pos.x + r, pos.z) && !t.isWater(pos.x - r, pos.z) &&
        !t.isWater(pos.x, pos.z + r) && !t.isWater(pos.x, pos.z - r)) return;
    if (pos.y > t.waterLevel + Math.max(3, r * 1.5)) return;
    const slot = this.uniforms.uRipples.value[this.rippleSlot];
    this.rippleSlot = (this.rippleSlot + 1) % MAX_RIPPLES;
    slot.set(pos.x, pos.z, SHARED.uTime.value, clamp(0.35 + r * 0.25, 0.3, 1.6));
  }

  update(dt) {
    const g = this.game;
    // mood colours
    const sky = g.sky;
    if (sky && typeof sky.color === 'function') {
      sky.color('waterDeep', this.uniforms.uDeep.value);
      sky.color('waterShallow', this.uniforms.uShallow.value);
      sky.color('foam', this.uniforms.uFoam.value);
    }
    const hs = SHARED.uHemiSky.value;
    this.uniforms.uHemiSky.value.setRGB(Math.min(1.5, hs.r * 0.45), Math.min(1.5, hs.g * 0.45), Math.min(1.5, hs.b * 0.45));
    // entering water -> splash (combatants every frame, a few dynamic pieces per frame)
    for (const c of g.combatants()) this._checkSubmerge(c, c.position, c.radius || 0.4, c.velocity);
    const list = g.pieces?.list;
    if (Array.isArray(list) && list.length) {
      const n = Math.min(24, list.length);
      for (let k = 0; k < n; k++) {
        this._pieceCursor = (this._pieceCursor + 1) % list.length;
        const p = list[this._pieceCursor];
        if (p && !p.static && p.position) this._checkSubmerge(p, p.position, p.radius || 0.3, null);
      }
    }
    // validate ice tiles (broken / removed pieces open the water again)
    this._tileCheckT -= dt;
    if (this._tileCheckT <= 0 && this.tiles.size) {
      this._tileCheckT = 0.5;
      let changed = false;
      for (const [i, p] of this.tiles) {
        if (!p || !p.static || p.removed || p.dead || p.alive === false || p.body === null) {
          this.tiles.delete(i); this.frozen[i] = 0; this.depthData[i * 4 + 1] = 0; changed = true;
        } else if (!this.frozen[i]) {
          // the ground rose above the water under this tile (_writeDepth cleared the frost): drop the tile too
          this.tiles.delete(i);
          try { g.pieces?.remove?.(p); } catch (e) { g.reportError('water.tile remove', e); }
        }
      }
      if (changed) this.depthTex.needsUpdate = true;
    }
  }

  /** Remove all ice (mode reset). */
  clear() {
    const pieces = this.game.pieces;
    for (const p of this.tiles.values()) { try { pieces?.remove?.(p); } catch (e) { /* already gone */ } }
    this.tiles.clear();
    this.frozen.fill(0);
    for (let i = 0; i < this.frozen.length; i++) this.depthData[i * 4 + 1] = 0;
    this._anyFrozen = false;
    this.depthTex.needsUpdate = true;
  }

  // ---------------------------------------------------------------- internals
  _checkSubmerge(obj, p, r, vel) {
    const t = this.game.terrain;
    if (!t.inside(p.x, p.z)) return;
    const was = this._inWater.get(obj) === true;
    const under = p.y < t.waterLevel + 0.05 && p.y > t.waterLevel - 3 && t.isWater(p.x, p.z) && !this.isFrozen(p.x, p.z);
    if (under !== was) {
      this._inWater.set(obj, under);
      if (under) {
        const speed = vel ? Math.abs(vel.y) + 0.3 * Math.hypot(vel.x, vel.z) : 3;
        if (speed > 0.8) this.splash(p, clamp(r * 1.2 + speed * 0.12, 0.4, 2.5));
        else this.disturb(p, r * 2);
      }
    }
  }

  _freezeVertex(i, ix, iz) {
    if (this.frozen[i]) return;
    const t = this.game.terrain;
    const x = t.xOf(ix), z = t.zOf(iz);
    if (!t.isWater(x, z)) return;
    // the vertex only counts as frozen if its walkable tile exists (frost you would sink through is worse than
    // none); without a pieces system at all the frost is visual only
    const pieces = this.game.pieces;
    if (pieces && !pieces.__null && typeof pieces.spawnBox === 'function') {
      const old = this.tiles.get(i);                     // stale tile (ground rose, then sank again): replace it
      if (old) { this.tiles.delete(i); try { pieces.remove?.(old); } catch (e) { /* already gone */ } }
      if (this.tiles.size >= MAX_ICE_TILES) return;      // cap: leave this vertex as open water
      let p = null;
      try {
        p = pieces.spawnBox({ pos: new THREE.Vector3(x, t.waterLevel + 0.06 - TILE.y / 2, z), size: TILE, material: 'ice', static: true });
      } catch (e) { this.game.reportError('water.freeze spawnBox', e); }
      if (!p) return;                                    // piece capacity: no collider -> no ice
      this.tiles.set(i, p);
    }
    this.frozen[i] = 1; this._anyFrozen = true;
    this.depthData[i * 4 + 1] = 255; this._dirty = true;
    this._frozeCount++;
  }

  _meltVertex(i) {
    if (!this.frozen[i]) return;
    this.frozen[i] = 0;
    this.depthData[i * 4 + 1] = 0; this._dirty = true;
    this._meltCount++;
    const p = this.tiles.get(i);
    if (p) {
      this.tiles.delete(i);
      try { if (p.static) this.game.pieces?.remove?.(p); } catch (e) { this.game.reportError('water.melt remove', e); }
    }
  }

  _onTerrain(x0, z0, x1, z1) {
    const t = this.game.terrain;
    // state-only change (fire, paint): depth unchanged. Decided once per terrain update (one call per dirty rect).
    if (t.updateSeq === undefined || t.updateSeq !== this._seq) { this._seq = t.updateSeq; this._heightsChanged = t.version !== this._depthVersion; }
    if (!this._heightsChanged) return;
    this._writeDepth(x0, z0, x1, z1);
  }

  _writeDepth(x0, z0, x1, z1) {
    const t = this.game.terrain, N = t.N, h = t.h, wl = t.waterLevel, d = this.depthData;
    for (let iz = z0; iz <= z1; iz++) {
      for (let ix = x0; ix <= x1; ix++) {
        const i = iz * N + ix;
        const dep = wl - h[i];
        d[i * 4] = Math.round(clamp((dep + 0.5) / 3.5, 0, 1) * 255);
        d[i * 4 + 1] = this.frozen[i] ? 255 : 0;
        d[i * 4 + 3] = 255;
        // ground raised above the water removes the ice there
        if (this.frozen[i] && dep < 0.02) { this.frozen[i] = 0; d[i * 4 + 1] = 0; }
      }
    }
    this._depthVersion = t.version;
    this.depthTex.needsUpdate = true;
  }
}
