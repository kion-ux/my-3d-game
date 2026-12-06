// Fire: grass fires that spread. A cellular automaton on the terrain vertex grid (index iz*N+ix).
//  - Fuel = terrain.grass; burning consumes it and raises terrain.scorch; burnt-out cells smoulder
//    (embers glow on the ground via the shared fire texture) and die.
//  - Only cells in the ACTIVE LIST are processed (never a full-grid scan), at a fixed 10 Hz tick.
//  - Spread: each burning cell tries its 8 neighbours with a probability weighted by its flame,
//    the neighbour's fuel and dryness, the wind (game.worldFX.wind: downwind faster) and the slope
//    (uphill faster). Every hop carries a "power" that decays, so a fire's size depends on how it
//    was started (a meteor burns a field, a spark a patch) and fires run further downwind.
//    Never into water, wet or frozen cells. fire.enabled = false stops spreading.
//  - Intensity >= 1 at the impact point lights short-lived "magic fire" on bare ground.
//  - Visuals: one instanced camera-facing (cylindrical) flame billboard mesh with a procedural
//    flickering teardrop shader (additive), one per sampled burning cell + flames on burning pieces
//    (game.pieces.burning); smoke + embers through game.particles (rate-limited); a fire_loop sound
//    at the burning cell nearest to the listener; ground/grass glow via SHARED.uFireTex (R8 texture).
//  - Gameplay: combatants standing in flames get status.burn credited to the cell's igniting owner;
//    flammable pieces near flames get heat (pieces.heatSphere, low rate); burning pieces ignite grass.
import * as THREE from 'three';
import { SHARED, visualTier } from './skyShared.js';
import { clamp } from '../core/math.js';

const TICK = 0.1;             // CA step (s)
const BURN_RATE = 0.33;       // fuel consumed per second while burning
const SCORCH_RATE = 0.4;      // scorch gained per second while burning
const SPREAD = 1.05;          // base neighbour ignition rate
const DECAY = 0.87;           // spread power kept per hop (x wind/slope factor, capped below 1)
const MIN_POWER = 0.12;       // below this a cell burns but does not spread further
const TOUCH_STEP = 0.12;      // visual re-sync threshold for grass/scorch changes
const TOUCH_WIN = 12;         // half size (vertices) of the terrain window flushed per frame
const IN_LIST = 1;

// 8-neighbourhood
const NB_DX = [1, -1, 0, 0, 1, 1, -1, -1];
const NB_DZ = [0, 0, 1, -1, 1, -1, 1, -1];
const NB_LEN = NB_DX.map((x, k) => Math.hypot(x, NB_DZ[k]));
const NB_UX = NB_DX.map((x, k) => x / NB_LEN[k]);
const NB_UZ = NB_DZ.map((z, k) => z / NB_LEN[k]);

const _v = new THREE.Vector3();
const _p = new THREE.Vector3();
const UP = new THREE.Vector3(0, 1, 0);
// per-frame particle options (hoisted: Particles.emit only reads them)
const SMOKE_OPTS = Object.freeze({ dir: UP, spread: 0.35, speed: [0.6, 1.4], size: [0.6, 1.3], life: [2.0, 3.6], gravity: -0.15, drag: 0.5 });
const EMBER_OPTS = Object.freeze({ dir: UP, spread: 0.7, speed: [1.2, 3.4], size: [0.03, 0.07], life: [0.8, 1.9], gravity: -0.5, drag: 0.3 });

/** Stable per-cell hash in [0,1). */
function cellHash(i, s) {
  let h = Math.imul(i ^ (s * 0x9e3779b1), 0x85ebca6b);
  h ^= h >>> 13; h = Math.imul(h, 0xc2b2ae35); h ^= h >>> 16;
  return (h >>> 0) / 4294967296;
}

const FLAME_VS = /* glsl */`
attribute vec4 aF0;   // world base xyz, size (m)
attribute vec4 aF1;   // seed, intensity, kind (0 flame, 1 ember), aspect
uniform float uTime;
varying vec2 vUv;
varying vec3 vF;
void main() {
  vUv = position.xy + 0.5;
  vF = aF1.xyz;
  vec3 c = aF0.xyz;
  vec3 toCam = cameraPosition - c;
  vec3 right = normalize(vec3(toCam.z, 0.0, -toCam.x) + vec3(1e-5, 0.0, 0.0));   // upright billboard
  float flick = 0.88 + 0.12 * sin(uTime * (8.0 + aF1.x * 5.0) + aF1.x * 40.0);
  float size = aF0.w * (aF1.z > 0.5 ? 1.0 : flick);
  vec3 wp = c + right * (position.x * size) + vec3(0.0, (position.y + 0.5) * size * aF1.w, 0.0);
  wp += normalize(toCam) * 0.12;                                                   // avoid ground clipping
  gl_Position = projectionMatrix * viewMatrix * vec4(wp, 1.0);
}`;

const FLAME_FS = /* glsl */`
#include <common>
uniform sampler2D uNoise;
uniform float uTime;
varying vec2 vUv;
varying vec3 vF;      // seed, intensity, kind
void main() {
  float seed = vF.x, inten = vF.y;
  vec3 col;
  float a;
  if (vF.z > 0.5) {
    // ember: small pulsing glow dot
    float d = length(vUv - 0.5) * 2.0;
    a = (1.0 - smoothstep(0.05, 1.0, d)) * inten * (0.6 + 0.4 * sin(uTime * 3.0 + seed * 30.0));
    col = mix(vec3(1.0, 0.22, 0.02), vec3(1.0, 0.62, 0.2), 1.0 - d);
  } else {
    float y = vUv.y;
    // two noise layers scrolling upward make licking tongues
    float n = texture2D(uNoise, vec2(vUv.x * 0.7 + seed * 7.0, y * 0.42 - uTime * 1.05 - seed)).r;
    float n2 = texture2D(uNoise, vec2(vUv.x * 1.7 + seed * 3.0, y * 0.95 - uTime * 2.1)).a;
    float x = (vUv.x - 0.5) * 2.0 + (n - 0.5) * 1.15 * y + (n2 - 0.5) * 0.45 * y;
    // pointed flame: wide soft base, linear taper, noisy tongue tips
    float w = (1.0 - y) * (0.5 + 0.5 * smoothstep(0.0, 0.3, y));
    float top = 0.5 + 0.5 * n2;
    float body = (1.0 - smoothstep(w * 0.3, w, abs(x))) * smoothstep(0.0, 0.1, y) * (1.0 - smoothstep(top - 0.3, top, y));
    float core = (1.0 - smoothstep(0.0, w * 0.5, abs(x))) * (1.0 - smoothstep(0.05, 0.5, y + (n2 - 0.5) * 0.25));
    float heatC = clamp(body * 1.2 - y * 0.35, 0.0, 1.0);
    col = mix(vec3(0.75, 0.10, 0.015), vec3(1.0, 0.36, 0.04), smoothstep(0.0, 0.6, heatC));
    col = mix(col, vec3(1.0, 0.74, 0.3), smoothstep(0.6, 1.0, heatC) * 0.5 + core * 0.4);
    a = clamp(body * (0.55 + 0.45 * core), 0.0, 1.0) * inten * 0.72;
  }
  gl_FragColor = vec4(col * a, a);
  #include <colorspace_fragment>
}`;

export class Fire {
  constructor(game) {
    this.game = game;
    this.enabled = true;
    this.burningCount = 0;     // cells with open flames
    this.smoulderCount = 0;    // cells with embers only
    this.activeCount = 0;
    this.owners = [null];
    this._ownerRot = 0;
    this._acc = 0;
    this._seed = 0x2545f491;
    this._smokeAcc = 0; this._emberAcc = 0;
    this._audio = null;
    this._cellFlames = 0;
    this.stats = { flames: 0, ticks: 0 };
  }

  init(scene) {
    const g = this.game, t = g.terrain;
    this.terrain = t;
    this.N = t.N;
    const n = t.N * t.N;
    this.heat = new Float32Array(n);     // flame intensity 0..1.2
    this.power = new Float32Array(n);    // spread power carried by this cell
    this.magic = new Float32Array(n);    // seconds of fuel-less magic fire left
    this.phase = new Uint8Array(n);      // 0 none, 1 burning, 2 smouldering
    this.flags = new Uint8Array(n);      // IN_LIST
    this.ownerIdx = new Uint8Array(n);
    this.lastG = new Float32Array(n);
    this.lastS = new Float32Array(n);
    this.pendFlag = new Uint8Array(n);
    this.active = new Int32Array(n);
    this.spawn = new Int32Array(n); this.spawnCount = 0;
    this.pending = new Int32Array(n); this.pendingCount = 0;
    // ground/grass glow texture (R8, one texel per vertex)
    this.texData = new Uint8Array(n);
    this.tex = new THREE.DataTexture(this.texData, t.N, t.N, THREE.RedFormat, THREE.UnsignedByteType);
    this.tex.magFilter = this.tex.minFilter = THREE.LinearFilter;
    this.tex.wrapS = this.tex.wrapT = THREE.ClampToEdgeWrapping;
    this.tex.needsUpdate = true;
    SHARED.uFireTex.value = this.tex;
    // flames
    this.tier = visualTier(g);
    const tierK = this.tier === 'high' ? 1.25 : this.tier === 'low' ? 0.8 : 1;
    this.cap = Math.max(32, Math.round((g.quality?.maxFlames ?? 240) * tierK));
    const geo = new THREE.InstancedBufferGeometry();
    geo.setAttribute('position', new THREE.Float32BufferAttribute([-0.5, -0.5, 0, 0.5, -0.5, 0, 0.5, 0.5, 0, -0.5, 0.5, 0], 3));
    geo.setIndex([0, 1, 2, 0, 2, 3]);
    this.f0 = new Float32Array(this.cap * 4); this.f1 = new Float32Array(this.cap * 4);
    this.aF0 = new THREE.InstancedBufferAttribute(this.f0, 4).setUsage(THREE.DynamicDrawUsage);
    this.aF1 = new THREE.InstancedBufferAttribute(this.f1, 4).setUsage(THREE.DynamicDrawUsage);
    geo.setAttribute('aF0', this.aF0); geo.setAttribute('aF1', this.aF1);
    geo.instanceCount = 0;
    this.flameGeo = geo;
    const mat = new THREE.ShaderMaterial({
      uniforms: { uNoise: SHARED.uNoise, uTime: SHARED.uTime },
      vertexShader: FLAME_VS, fragmentShader: FLAME_FS,
      transparent: true, depthWrite: false, depthTest: true, fog: false,
      blending: THREE.AdditiveBlending, premultipliedAlpha: true,
    });
    this.flames = new THREE.Mesh(geo, mat);
    this.flames.name = 'fire-flames';
    this.flames.frustumCulled = false;
    this.flames.renderOrder = 12;
    this.flames.matrixAutoUpdate = false;
    scene.add(this.flames);
    // bound callbacks (no per-call closures)
    this._igniteCb = (i, ix, iz, d) => this._igniteCell(i, d);
    this._extCb = (i) => this._extinguishCell(i);
    t.onChange((x0, z0, x1, z1) => { if (x0 <= 0 && z0 <= 0 && x1 >= t.N - 1 && z1 >= t.N - 1 && !this._clearing) this.clear(); });
  }

  // ---------------------------------------------------------------- contract
  /** Ignite grass in radius. intensity 0..1 (>= 1 also burns bare ground briefly). */
  ignite(pos, radius = 1, intensity = 1, owner = null) {
    const t = this.terrain;
    if (!t || !pos || !(intensity > 0)) return 0;
    if (!t.inside(pos.x, pos.z)) return 0;
    const r = Math.max(0.6, radius || 0);
    if (pos.y !== undefined && pos.y - t.heightAt(pos.x, pos.z) > r + 1.2) return 0;   // too high above the ground
    this._igInt = intensity; this._igR = r; this._igOwner = this._ownerIndex(owner); this._igCount = 0;
    t.forEachInRadius(pos.x, pos.z, r, this._igniteCb);
    return this._igCount;
  }

  /** Put out fire in radius (embers too). Scorch stays. */
  extinguish(pos, radius = 1) {
    const t = this.terrain;
    if (!t || !pos || this.activeCount === 0) return 0;
    this._extCount = 0;
    t.forEachInRadius(pos.x, pos.z, Math.max(0.5, radius), this._extCb);
    if (this._extCount > 0) {
      this.tex.needsUpdate = true;
      _p.set(pos.x, t.heightAt(pos.x, pos.z) + 0.3, pos.z);
      this.game.particles?.emit?.('smoke', _p, Math.min(10, 2 + (this._extCount >> 2)), { dir: UP, spread: 0.5, speed: [0.6, 1.6], life: [1.0, 2.0], size: [0.4, 0.9], color: 0xdfe6ea });
      this.game.audio?.play?.('fizzle', _p, { volume: Math.min(1, 0.3 + this._extCount * 0.02) });
    }
    return this._extCount;
  }

  /** Flame intensity (0..1.2) at a world position (0 = no fire). */
  intensityAt(x, z) {
    const i = this.terrain ? this.terrain.indexAt(x, z) : -1;
    return i >= 0 && this.phase[i] ? this.heat[i] : 0;
  }

  /** Remove every fire immediately. */
  clear() {
    for (let k = 0; k < this.activeCount; k++) {
      const i = this.active[k];
      this.phase[i] = 0; this.heat[i] = 0; this.power[i] = 0; this.magic[i] = 0; this.flags[i] = 0; this.texData[i] = 0;
      this.ownerIdx[i] = 0;
    }
    this.owners.length = 1; this._ownerRot = 0;            // drop references to owners (removed actors) - index 0 = null
    for (let k = 0; k < this.pendingCount; k++) this.pendFlag[this.pending[k]] = 0;
    this.activeCount = 0; this.spawnCount = 0; this.pendingCount = 0;
    this.burningCount = 0; this.smoulderCount = 0; this._cellFlames = 0;
    if (this.flameGeo) this.flameGeo.instanceCount = 0;
    if (this.tex) this.tex.needsUpdate = true;
    SHARED.uFireOn.value = 0;
    if (this._audio) { try { this._audio.stop(); } catch (e) { /* ignore */ } this._audio = null; }
  }

  /** Added: fan flames in a cone/sphere (gust): stronger flames and spread power around pos. */
  fan(pos, radius, dir = null, strength = 1) {
    if (!this.activeCount || !pos) return;
    const t = this.terrain, r2 = radius * radius;
    for (let k = 0; k < this.activeCount; k++) {
      const i = this.active[k];
      if (this.phase[i] !== 1) continue;
      const dx = t.xOf(i % this.N) - pos.x, dz = t.zOf((i / this.N) | 0) - pos.z, d2 = dx * dx + dz * dz;
      if (d2 > r2) continue;
      if (dir && d2 > 0.01 && (dx * dir.x + dz * dir.z) / Math.sqrt(d2) < 0.2) continue;
      this.heat[i] = Math.min(1.2, this.heat[i] + 0.35 * strength);
      this.power[i] = Math.max(this.power[i], Math.min(1, 0.55 * strength + this.power[i]));
    }
  }

  update(dt) {
    if (!this.terrain) return;
    const g = this.game;
    SHARED.uTime.value = g.time.now;
    if (dt > 0 && this.activeCount > 0) {
      this._acc += dt;
      let n = 0;
      while (this._acc >= TICK && n < 3) { this._acc -= TICK; this._tick(TICK); n++; }
      if (n === 3) this._acc = 0;
      if (n > 0) this._buildCellFlames();
    } else if (this.activeCount === 0) this._acc = 0;
    this._flushTouches();
    this._buildPieceFlames();
    if (dt > 0) this._emitParticles(dt);
  }

  // ---------------------------------------------------------------- automaton
  _rand() {
    let s = this._seed;
    s ^= s << 13; s ^= s >>> 17; s ^= s << 5;
    this._seed = s;
    return (s >>> 0) / 4294967296;
  }

  _ownerIndex(owner) {
    if (!owner) return 0;
    const k = this.owners.indexOf(owner);
    if (k > 0) return k;
    if (this.owners.length < 255) { this.owners.push(owner); return this.owners.length - 1; }
    this._ownerRot = (this._ownerRot % 254) + 1;
    this.owners[this._ownerRot] = owner;
    return this._ownerRot;
  }

  _igniteCell(i, d) {
    const t = this.terrain;
    if (t.h[i] < t.waterLevel + 0.02 || t.wet[i] > 0.3 || t.frozen[i] > 0.3) return;
    const r = this._igR, intensity = this._igInt;
    let pw = intensity * (1 - 0.35 * d / r);
    if (d < 1.0) pw = Math.max(pw, 0.2);
    if (t.grass[i] < 0.05) {
      if (intensity < 1 || d > Math.max(1.1, r * 0.6)) return;
      this.magic[i] = Math.max(this.magic[i], 1.2 + this._rand() * 1.3);
    }
    this._start(i, pw, this._igOwner, true);
    this._igCount++;
  }

  _start(i, pw, ownerIdx, direct) {
    if (pw > this.power[i]) this.power[i] = pw;
    if (this.phase[i] !== 1) {
      this.phase[i] = 1;
      this.heat[i] = Math.max(this.heat[i], direct ? 0.55 : 0.3);
      this.ownerIdx[i] = ownerIdx;
      this.lastG[i] = this.terrain.grass[i]; this.lastS[i] = this.terrain.scorch[i];
    } else if (direct) this.ownerIdx[i] = ownerIdx;
    if (!(this.flags[i] & IN_LIST)) {
      this.flags[i] |= IN_LIST;
      if (this._ticking) this.spawn[this.spawnCount++] = i;
      else this.active[this.activeCount++] = i;
    }
    SHARED.uFireOn.value = 1;
  }

  _extinguishCell(i) {
    if (!this.phase[i]) return;
    this.phase[i] = 0; this.heat[i] = 0; this.power[i] = 0; this.magic[i] = 0; this.texData[i] = 0;
    this._queueTouch(i);
    this._extCount++;
  }

  _queueTouch(i) {
    if (this.pendFlag[i]) return;
    this.pendFlag[i] = 1;
    this.pending[this.pendingCount++] = i;
    this.lastG[i] = this.terrain.grass[i]; this.lastS[i] = this.terrain.scorch[i];
  }

  _tick(dt) {
    const t = this.terrain, N = this.N, grass = t.grass, scorch = t.scorch, wet = t.wet, frozen = t.frozen, h = t.h;
    const heat = this.heat, power = this.power, phase = this.phase, magic = this.magic, tex = this.texData;
    const w = this.game.worldFX?.wind;
    const ws = w ? Math.hypot(w.x, w.z) : 0, wx = ws > 1e-3 ? w.x / ws : 0, wz = ws > 1e-3 ? w.z / ws : 0;
    const spread = this.enabled;
    let burning = 0, smoulder = 0, write = 0;
    this._ticking = true; this.spawnCount = 0;
    for (let k = 0; k < this.activeCount; k++) {
      const i = this.active[k];
      let ph = phase[i];
      if (ph !== 0 && (wet[i] > 0.35 || frozen[i] > 0.35 || h[i] < t.waterLevel)) { ph = 0; phase[i] = 0; heat[i] = 0; this._queueTouch(i); }
      if (ph === 0) { this.flags[i] = 0; tex[i] = 0; heat[i] = 0; power[i] = 0; continue; }
      const fuel = grass[i];
      if (ph === 1 && (fuel > 0.02 || magic[i] > 0)) {
        let target;
        if (fuel > 0.02) {
          grass[i] = Math.max(0, fuel - BURN_RATE * dt);
          target = (0.45 + 0.55 * Math.min(1, power[i] * 1.5)) * (0.55 + 0.45 * Math.min(1, fuel * 1.4));
        } else { magic[i] -= dt; target = 0.85; }
        heat[i] += (target - heat[i]) * Math.min(1, dt * 5);
        scorch[i] = Math.min(1, scorch[i] + SCORCH_RATE * dt);
        burning++;
        // ---- spread to neighbours
        if (spread && power[i] > MIN_POWER && heat[i] > 0.3) {
          const ix = i % N, iz = (i / N) | 0;
          for (let nb = 0; nb < 8; nb++) {
            const jx = ix + NB_DX[nb], jz = iz + NB_DZ[nb];
            if (jx < 0 || jz < 0 || jx >= N || jz >= N) continue;
            const j = jz * N + jx;
            if (phase[j] !== 0 || this.flags[j] & IN_LIST) continue;
            const gj = grass[j];
            if (gj < 0.06 || wet[j] > 0.3 || frozen[j] > 0.3 || h[j] < t.waterLevel + 0.02) continue;
            const fw = clamp(1 + 0.55 * ws * (NB_UX[nb] * wx + NB_UZ[nb] * wz), 0.25, 2);
            const fs = clamp(1 + 1.6 * (h[j] - h[i]) / NB_LEN[nb], 0.45, 2);
            const F = fw * fs;
            const dry = 0.75 + 0.5 * (t.tint[j] || 0.5);
            const p = SPREAD * heat[i] * Math.min(1, power[i] * 1.6) * (0.35 + 0.65 * gj) * dry * F * dt / NB_LEN[nb];
            if (this._rand() < p) this._start(j, power[i] * DECAY * clamp(0.88 + 0.08 * F, 0.85, 1.06), this.ownerIdx[i], false);
          }
        }
      } else {
        // ---- smoulder: flames die quickly, embers glow for a few seconds
        if (ph === 1) { phase[i] = 2; this._queueTouch(i); }
        heat[i] -= dt * (heat[i] > 0.4 ? 1.4 : 0.11);
        if (heat[i] <= 0.02) { phase[i] = 0; heat[i] = 0; power[i] = 0; this.flags[i] = 0; tex[i] = 0; this._queueTouch(i); continue; }
        smoulder++;
      }
      tex[i] = Math.min(255, Math.round(heat[i] * (phase[i] === 1 ? 210 : 330)));
      // visual re-sync of grass / scorch when they changed enough
      if (!this.pendFlag[i] && (Math.abs(grass[i] - this.lastG[i]) > TOUCH_STEP || scorch[i] - this.lastS[i] > TOUCH_STEP)) this._queueTouch(i);
      this.active[write++] = i;
    }
    for (let k = 0; k < this.spawnCount; k++) this.active[write++] = this.spawn[k];
    this.activeCount = write;
    this.spawnCount = 0;
    this._ticking = false;
    this.burningCount = burning;
    this.smoulderCount = smoulder;
    this.tex.needsUpdate = true;
    SHARED.uFireOn.value = this.activeCount > 0 ? 1 : 0;
    this.stats.ticks++;
    this._gameplay();
  }

  /** Burn combatants, heat pieces, let burning pieces ignite grass, steer the crackle sound. */
  _gameplay() {
    const g = this.game, t = this.terrain, N = this.N;
    if (this.burningCount > 0) {
      for (const c of g.combatants()) {
        if (!c.status || !c.position) continue;
        const i = t.indexAt(c.position.x, c.position.z);
        if (i < 0 || this.phase[i] !== 1 || this.heat[i] < 0.3) continue;
        if (c.position.y > t.h[i] + 1.3) continue;
        if (c.status.wet > 0.3) continue;
        c.status.burn = Math.max(c.status.burn || 0, 1.6);
        c.status.burnSource = this.owners[this.ownerIdx[i]] || null;
      }
      // a few heat queries per tick toward flammable pieces near flames
      const pieces = g.pieces;
      if (pieces && !pieces.__null && typeof pieces.heatSphere === 'function') {
        for (let n = 0; n < 3; n++) {
          const i = this.active[(this._rand() * this.activeCount) | 0];
          if (this.phase[i] !== 1) continue;
          t.posOf(i, _p); _p.y += 0.5;
          pieces.heatSphere(_p, 1.7, 0.18 * this.heat[i]);
        }
      }
    }
    // burning pieces resting near the ground ignite the grass under them
    const set = g.pieces?.burning;
    if (set && set.size && typeof set[Symbol.iterator] === 'function') {
      let n = 0;
      for (const p of set) {
        if (n++ > 24) break;
        if (!p || !p.position || (p.burning || 0) < 0.3) continue;
        const gy = t.inside(p.position.x, p.position.z) ? t.heightAt(p.position.x, p.position.z) : -1e9;
        if (p.position.y - gy > (p.radius || 0.5) + 0.8) continue;
        const i = t.indexAt(p.position.x, p.position.z);
        if (i >= 0 && this.phase[i] === 0 && t.grass[i] > 0.1 && this._rand() < 0.35) {
          this._igOwner = this._ownerIndex(p.thrower || null);
          this._start(i, 0.55, this._igOwner, true);
        }
      }
    }
    // crackle loop at the burning cell nearest to the listener
    const audio = g.audio;
    if (this.burningCount > 0 && audio && !audio.__null) {
      const head = g.rig?.head;
      let best = -1, bd = Infinity;
      const step = Math.max(1, (this.activeCount / 64) | 0);
      for (let k = 0; k < this.activeCount; k += step) {
        const i = this.active[k];
        if (this.phase[i] !== 1) continue;
        if (!head) { best = i; break; }
        const dx = t.xOf(i % N) - head.x, dz = t.zOf((i / N) | 0) - head.z, d = dx * dx + dz * dz;
        if (d < bd) { bd = d; best = i; }
      }
      if (best >= 0) {
        t.posOf(best, _p); _p.y += 0.4;
        const vol = clamp(0.25 + this.burningCount / 70, 0.25, 1);
        // re-play when the loop was stolen or refused (suspended context): at most once a second
        const tNow = this.game.time?.now ?? 0;
        if (!this._audio || (!this._audio.playing && tNow - (this._audioT || 0) > 1)) { this._audioT = tNow; this._audio = audio.play('fire_loop', _p, { loop: true, volume: vol }) || null; }
        else { this._audio.setPosition?.(_p); this._audio.setVolume?.(vol); }
      }
    } else if (this._audio) { try { this._audio.stop(); } catch (e) { /* ignore */ } this._audio = null; }
  }

  /** Flush pending terrain touches, one compact window per frame (keeps terrain refresh rects small). */
  _flushTouches() {
    if (!this.pendingCount) return;
    const t = this.terrain, N = this.N;
    const i0 = this.pending[0], cx = i0 % N, cz = (i0 / N) | 0;
    let w = 0;
    for (let k = 0; k < this.pendingCount; k++) {
      const i = this.pending[k], ix = i % N, iz = (i / N) | 0;
      if (Math.abs(ix - cx) <= TOUCH_WIN && Math.abs(iz - cz) <= TOUCH_WIN) {
        this.pendFlag[i] = 0;
        this.lastG[i] = t.grass[i]; this.lastS[i] = t.scorch[i];
        t.touchIndex(i);
      } else this.pending[w++] = i;
    }
    this.pendingCount = w;
  }

  // ---------------------------------------------------------------- visuals
  _buildCellFlames() {
    const t = this.terrain, N = this.N, f0 = this.f0, f1 = this.f1;
    const pieceReserve = Math.min(this.cap >> 2, (this.game.pieces?.burning?.size || 0) * 3);
    const cellCap = this.cap - pieceReserve;
    const emberK = 0.3;
    const want = this.burningCount + this.smoulderCount * emberK;
    const ratio = Math.min(1, cellCap / Math.max(1, want));
    const boost = Math.min(1.8, 1 / Math.sqrt(ratio));
    const per = ratio >= 1 && this.burningCount * 2 + this.smoulderCount * emberK < cellCap ? 2 : 1;
    let k = 0;
    for (let a = 0; a < this.activeCount && k < cellCap; a++) {
      const i = this.active[a], ph = this.phase[i];
      if (!ph) continue;
      const hq = cellHash(i, 1);
      const ix = i % N, iz = (i / N) | 0;
      if (ph === 1) {
        if (hq >= ratio) continue;
        const hv = this.heat[i];
        for (let m = 0; m < per && k < cellCap; m++) {
          const h1 = cellHash(i, 2 + m), h2 = cellHash(i, 5 + m);
          const x = t.xOf(ix) + (h1 - 0.5) * 0.9, z = t.zOf(iz) + (h2 - 0.5) * 0.9;
          const o = k * 4;
          f0[o] = x; f0[o + 1] = t.heightAt(x, z) - 0.08; f0[o + 2] = z;
          f0[o + 3] = (0.38 + 0.62 * hv) * boost * (m ? 0.7 : 1) * (0.85 + 0.3 * h1);
          f1[o] = hq * 7.31 + m; f1[o + 1] = Math.min(1, 0.45 + hv * 0.55); f1[o + 2] = 0; f1[o + 3] = 1.7 + h2 * 0.8;
          k++;
        }
      } else {
        if (hq >= ratio * emberK) continue;
        const h1 = cellHash(i, 3), h2 = cellHash(i, 4);
        const x = t.xOf(ix) + (h1 - 0.5) * 0.8, z = t.zOf(iz) + (h2 - 0.5) * 0.8;
        const o = k * 4;
        f0[o] = x; f0[o + 1] = t.heightAt(x, z) - 0.02; f0[o + 2] = z; f0[o + 3] = 0.16 + 0.12 * h1;
        f1[o] = hq * 5.1; f1[o + 1] = Math.min(1, this.heat[i] * 2.2); f1[o + 2] = 1; f1[o + 3] = 1;
        k++;
      }
    }
    this._cellFlames = k;
  }

  _buildPieceFlames() {
    let k = this.activeCount > 0 ? this._cellFlames : 0;
    const set = this.game.pieces?.burning;
    const f0 = this.f0, f1 = this.f1;
    if (set && set.size && typeof set[Symbol.iterator] === 'function') {
      for (const p of set) {
        if (k >= this.cap) break;
        const b = p && p.burning || 0;
        if (b < 0.05 || !p.position) continue;
        const r = p.radius || 0.5;
        const cnt = r > 1.2 ? 3 : r > 0.6 ? 2 : 1;
        const id = (p.id | 0) * 13 + 7;
        for (let m = 0; m < cnt && k < this.cap; m++) {
          const h1 = cellHash(id, m * 3 + 1), h2 = cellHash(id, m * 3 + 2);
          const o = k * 4;
          f0[o] = p.position.x + (h1 - 0.5) * r * 0.9; f0[o + 1] = p.position.y + r * (0.15 + 0.25 * h2); f0[o + 2] = p.position.z + (h2 - 0.5) * r * 0.9;
          f0[o + 3] = (0.35 + r * 0.55) * (0.55 + 0.5 * Math.min(1, b));
          f1[o] = h1 * 9.7 + m; f1[o + 1] = Math.min(1, 0.5 + b * 0.5); f1[o + 2] = 0; f1[o + 3] = 1.5 + h2 * 0.5;
          k++;
        }
      }
    }
    if (k !== this.flameGeo.instanceCount || k > 0) {
      this.flameGeo.instanceCount = k;
      if (k > 0) {
        this.aF0.clearUpdateRanges(); this.aF1.clearUpdateRanges();
        this.aF0.addUpdateRange(0, k * 4); this.aF1.addUpdateRange(0, k * 4);
        this.aF0.needsUpdate = true; this.aF1.needsUpdate = true;
      }
    }
    this.stats.flames = k;
  }

  _emitParticles(dt) {
    const g = this.game, parts = g.particles;
    if (!parts || parts.__null || typeof parts.emit !== 'function') return;
    const pb = g.pieces?.burning?.size || 0;
    if (this.burningCount === 0 && pb === 0) return;
    this._smokeAcc += dt * Math.min(14, (this.burningCount ? 1.5 + this.burningCount * 0.1 : 0) + pb * 0.6);
    this._emberAcc += dt * Math.min(24, (this.burningCount ? 2 + this.burningCount * 0.18 : 0) + pb * 0.8);
    let guard = 0;
    while ((this._smokeAcc >= 1 || this._emberAcc >= 1) && guard++ < 8) {
      if (!this._pickBurning(_v)) { this._smokeAcc = this._emberAcc = 0; break; }
      if (this._smokeAcc >= 1) {
        this._smokeAcc -= 1;
        _v.y += 1.0;
        parts.emit('smoke', _v, 1, SMOKE_OPTS);
        _v.y -= 1.0;
      }
      if (this._emberAcc >= 1) {
        this._emberAcc -= 1;
        _v.y += 0.4;
        parts.emit('ember', _v, 1, EMBER_OPTS);
      }
    }
  }

  /** Random burning cell (or burning piece) position into out. */
  _pickBurning(out) {
    const t = this.terrain;
    for (let n = 0; n < 6 && this.activeCount > 0; n++) {
      const i = this.active[(this._rand() * this.activeCount) | 0];
      if (this.phase[i] === 1) { t.posOf(i, out); out.x += (this._rand() - 0.5) * 0.8; out.z += (this._rand() - 0.5) * 0.8; return true; }
    }
    const set = this.game.pieces?.burning;
    if (set && set.size) for (const p of set) { if (p && p.position && this._rand() < 0.5) { out.copy(p.position); return true; } }
    return false;
  }
}
