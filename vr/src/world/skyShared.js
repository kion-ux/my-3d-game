// Shared resources of the world-visual systems (Sky, Water, Grass, Fire) and the terrain "look" patch.
//  - one tileable RGBA noise texture (R = fbm, GB = its gradient, A = finer fbm) used by every shader,
//  - shared uniform objects (time, sun / hemisphere light, sky colours, wind, fire glow texture).
//    Uniform objects are shared BY REFERENCE between materials, so writing `.value` once per frame
//    updates every material that uses them (Sky writes the light/sky values, Fire the glow texture).
//  - `patchTerrainMaterial()`: cheap world-space detail noise, slope tint and fire/ember glow for the
//    terrain's MeshLambertMaterial (onBeforeCompile).
//  - `visualTier(game)`: 'high' | 'quest' | 'low' (from game.qualityName) used to scale shader detail.
import * as THREE from 'three';
import { WORLD } from '../core/config.js';
import { hash2 } from '../core/math.js';

const HALF = WORLD.size / 2;
const NV = WORLD.res + 1;

/** Quality tier used by the world visuals. */
export function visualTier(game) {
  const q = game && game.qualityName;
  return q === 'high' || q === 'low' ? q : 'quest';
}

/** Shared uniforms (linear colours). Sky.update() keeps the light/sky ones in sync with the mood. */
export const SHARED = {
  uTime: { value: 0 },
  uNoise: { value: null },
  uFireTex: { value: null },
  uFireOn: { value: 0 },
  // x = half map size, y = vertices per side, z = cell size (m)
  uGrid: { value: new THREE.Vector4(HALF, NV, WORLD.size / WORLD.res, 0) },
  uSunDir: { value: new THREE.Vector3(-0.5, 0.25, -0.8).normalize() },
  uSunColor: { value: new THREE.Color(2.4, 1.9, 1.4) },     // sun light colour x intensity
  uHemiSky: { value: new THREE.Color(1.9, 1.7, 1.5) },      // hemisphere sky colour x intensity
  uHemiGround: { value: new THREE.Color(0.6, 0.48, 0.32) },
  uZenith: { value: new THREE.Color(0.03, 0.15, 0.24) },
  uHorizon: { value: new THREE.Color(0.95, 0.58, 0.36) },
  uSunGlow: { value: new THREE.Color(1.0, 0.4, 0.12) },
  uWind: { value: new THREE.Vector2(1.2, 0.4) },
};

// ------------------------------------------------------------------ noise texture
let _noiseTex = null;

/** Periodic value-noise fbm on an S x S grid; periods = lattice cells per tile for each octave. */
function fbmTile(S, periods, seed) {
  const out = new Float32Array(S * S);
  let amp = 1;
  for (const P of periods) {
    const lat = new Float32Array(P * P);
    for (let k = 0; k < P * P; k++) lat[k] = hash2(k % P, (k / P) | 0, seed + P * 7);
    for (let y = 0; y < S; y++) {
      const fy = (y / S) * P, y0 = Math.floor(fy), v0 = fy - y0, v = v0 * v0 * (3 - 2 * v0);
      const ya = (y0 % P) * P, yb = ((y0 + 1) % P) * P;
      for (let x = 0; x < S; x++) {
        const fx = (x / S) * P, x0 = Math.floor(fx), u0 = fx - x0, u = u0 * u0 * (3 - 2 * u0);
        const xa = x0 % P, xb = (x0 + 1) % P;
        const a = lat[ya + xa], b = lat[ya + xb], c = lat[yb + xa], d = lat[yb + xb];
        out[y * S + x] += amp * (a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v);
      }
    }
    amp *= 0.5;
  }
  // stretch to the full 0..1 range (better thresholds for clouds / foam)
  let mn = Infinity, mx = -Infinity;
  for (let i = 0; i < out.length; i++) { if (out[i] < mn) mn = out[i]; if (out[i] > mx) mx = out[i]; }
  const k = 1 / Math.max(1e-6, mx - mn);
  for (let i = 0; i < out.length; i++) out[i] = (out[i] - mn) * k;
  return out;
}

/** 128x128 tileable RGBA8 noise: R fbm (coarse), G/B gradient of R (0.5 = flat), A fbm (finer). */
export function getNoiseTexture() {
  if (_noiseTex) return _noiseTex;
  const S = 128;
  const a = fbmTile(S, [4, 8, 16, 32], 11);
  const b = fbmTile(S, [8, 16, 32, 64], 29);
  const data = new Uint8Array(S * S * 4);
  let gmax = 1e-6;
  const gx = new Float32Array(S * S), gy = new Float32Array(S * S);
  for (let y = 0; y < S; y++) for (let x = 0; x < S; x++) {
    const i = y * S + x;
    gx[i] = a[y * S + ((x + 1) % S)] - a[y * S + ((x - 1 + S) % S)];
    gy[i] = a[((y + 1) % S) * S + x] - a[((y - 1 + S) % S) * S + x];
    gmax = Math.max(gmax, Math.abs(gx[i]), Math.abs(gy[i]));
  }
  for (let i = 0; i < S * S; i++) {
    data[i * 4] = Math.round(a[i] * 255);
    data[i * 4 + 1] = Math.round(127.5 + (gx[i] / gmax) * 127);
    data[i * 4 + 2] = Math.round(127.5 + (gy[i] / gmax) * 127);
    data[i * 4 + 3] = Math.round(b[i] * 255);
  }
  const tex = new THREE.DataTexture(data, S, S, THREE.RGBAFormat, THREE.UnsignedByteType);
  tex.wrapS = tex.wrapT = THREE.RepeatWrapping;
  tex.magFilter = THREE.LinearFilter;
  tex.minFilter = THREE.LinearMipmapLinearFilter;
  tex.generateMipmaps = true;
  tex.needsUpdate = true;
  _noiseTex = tex;
  SHARED.uNoise.value = tex;
  return tex;
}

// 1x1 black placeholder for the fire glow texture until Fire.init() provides the real one
const _black = new THREE.DataTexture(new Uint8Array([0, 0, 0, 255]), 1, 1, THREE.RGBAFormat);
_black.needsUpdate = true;
SHARED.uFireTex.value = _black;
getNoiseTexture();

// ------------------------------------------------------------------ GLSL helpers
/** Hemisphere + sun diffuse like three's Lambert (irradiance / PI). Needs the SHARED light uniforms. */
export const GLSL_LIGHT = /* glsl */`
uniform vec3 uSunDir;
uniform vec3 uSunColor;
uniform vec3 uHemiSky;
uniform vec3 uHemiGround;
vec3 worldIrradiance(vec3 N) {
  return mix(uHemiGround, uHemiSky, 0.5 + 0.5 * N.y) + uSunColor * max(dot(N, uSunDir), 0.0);
}
`;

/** Cheap 2D hash (Dave Hoskins), [0,1). */
export const GLSL_HASH = /* glsl */`
float hash12(vec2 p) {
  vec3 p3 = fract(vec3(p.xyx) * 0.1031);
  p3 += dot(p3, p3.yzx + 33.33);
  return fract((p3.x + p3.y) * p3.z);
}
`;

// ------------------------------------------------------------------ terrain look
/**
 * Adds world-space detail to the terrain's vertex-coloured Lambert material:
 * macro colour variation (ochre / cool patches), fine grain, darker steep faces with faint strata,
 * and the orange glow of burning / smouldering cells (Fire's intensity texture).
 * One program variant ('terrain-look-v2'); uniforms are the shared objects above.
 */
export function patchTerrainMaterial(mat, tier = 'quest') {
  const hi = tier === 'high';
  mat.onBeforeCompile = (shader) => {
    shader.uniforms.uNoise = SHARED.uNoise;
    shader.uniforms.uFireTex = SHARED.uFireTex;
    shader.uniforms.uFireOn = SHARED.uFireOn;
    shader.uniforms.uTime = SHARED.uTime;
    shader.uniforms.uGrid = SHARED.uGrid;
    shader.uniforms.uSunDir = SHARED.uSunDir;
    shader.uniforms.uSunGlow = SHARED.uSunGlow;
    shader.vertexShader = shader.vertexShader
      .replace('#include <common>', '#include <common>\nvarying vec3 vTWorld;\nvarying float vTSlope;')
      .replace('#include <begin_vertex>', '#include <begin_vertex>\nvTWorld = (modelMatrix * vec4(transformed, 1.0)).xyz;\nvTSlope = 1.0 - normalize(objectNormal).y;');
    shader.fragmentShader = shader.fragmentShader
      .replace('#include <common>', `#include <common>
uniform sampler2D uNoise;
uniform sampler2D uFireTex;
uniform float uFireOn;
uniform float uTime;
uniform vec4 uGrid;
uniform vec3 uSunDir;
uniform vec3 uSunGlow;
varying vec3 vTWorld;
varying float vTSlope;`)
      .replace('#include <color_fragment>', `#include <color_fragment>
{
  vec4 nA = texture2D(uNoise, vTWorld.xz * 0.0125);
  vec4 nB = texture2D(uNoise, vTWorld.xz * 0.19 + 0.37);
  float lum = dot(diffuseColor.rgb, vec3(0.3, 0.59, 0.11));
  // macro patches: warm ochre vs cool green, fine grain brightness
  vec3 warm = diffuseColor.rgb * vec3(1.12, 1.02, 0.80);
  vec3 cool = diffuseColor.rgb * vec3(0.90, 1.02, 1.04);
  diffuseColor.rgb = mix(cool, warm, smoothstep(0.25, 0.8, nA.r));
  diffuseColor.rgb *= 0.9 + 0.2 * nB.a;
  ${hi ? `vec4 nC = texture2D(uNoise, vTWorld.xz * 0.83 + 0.71);
  diffuseColor.rgb *= 0.93 + 0.14 * nC.r;` : ''}
  // steep faces: darker, slightly desaturated with faint horizontal strata
  float steep = smoothstep(0.22, 0.55, vTSlope);
  float strata = 0.5 + 0.5 * sin(vTWorld.y * 5.0 + nB.r * 6.0);
  diffuseColor.rgb = mix(diffuseColor.rgb, mix(vec3(lum), diffuseColor.rgb, 0.7) * (0.82 + 0.12 * strata), steep * 0.8);
}`)
      .replace('#include <emissivemap_fragment>', `#include <emissivemap_fragment>
if (uFireOn > 0.5) {
  float fireK = texture2D(uFireTex, (vTWorld.xz + uGrid.x + 0.5) / uGrid.y).r;
  float flick = 0.7 + 0.3 * texture2D(uNoise, vTWorld.xz * 0.35 + vec2(uTime * 0.37, -uTime * 0.21)).r;
  totalEmissiveRadiance += vec3(1.0, 0.30, 0.05) * fireK * fireK * flick * 1.5;
}`);
  };
  mat.customProgramCacheKey = () => `terrain-look-v2-${hi ? 'hi' : 'std'}`;
  return mat;
}
