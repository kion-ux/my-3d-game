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


/**
 * Point the shared grid uniforms at a terrain's live window (Terrain calls it on construction and whenever its
 * origin moves). Classic: uGrid (64, 129, 1), uGridO (-64, -64), uShadeO (-64, -64, 128) as before the split.
 */
export function setGridUniforms(terrain) {
  const t = terrain;
  SHARED.uGrid.value.set(t.half, t.N, t.cell, 0);
  SHARED.uGridO.value.set(t.ox, t.oz);
  SHARED.uShadeO.value.set(t.ox, t.oz, t.size);
}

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
  // terrain window (setGridUniforms): x = half window size, y = vertices per side, z = cell size (m)
  uGrid: { value: new THREE.Vector4(WORLD.size / 2, WORLD.res + 1, WORLD.size / WORLD.res, 0) },
  // window origin (world x, z of vertex 0): fire / water-depth UV = (xz - uGridO + 0.5) / uGrid.y
  uGridO: { value: new THREE.Vector2(-WORLD.size / 2, -WORLD.size / 2) },
  // baked-shade window: (x0, z0, size); UV = (xz - uShadeO.xy) / uShadeO.z
  uShadeO: { value: new THREE.Vector3(-WORLD.size / 2, -WORLD.size / 2, WORLD.size) },
  uSunDir: { value: new THREE.Vector3(-0.5, 0.25, -0.8).normalize() },
  uSunColor: { value: new THREE.Color(2.4, 1.9, 1.4) },     // sun light colour x intensity
  uHemiSky: { value: new THREE.Color(1.9, 1.7, 1.5) },      // hemisphere sky colour x intensity
  uHemiGround: { value: new THREE.Color(0.6, 0.48, 0.32) },
  uZenith: { value: new THREE.Color(0.03, 0.15, 0.24) },
  uHorizon: { value: new THREE.Color(0.95, 0.58, 0.36) },
  uSunGlow: { value: new THREE.Color(1.0, 0.4, 0.12) },
  uWind: { value: new THREE.Vector2(1.2, 0.4) },
  // baked ground shading (terrainShade.js): RG8 over the map, R = sun visibility, G = ambient occlusion
  uShadeTex: { value: null },
  uShadeK: { value: 0 },                                     // 0..1 shadow fade (sun moved away from the bake)
  // sky light left in a cast shadow (the occluder also hides the bright sky around the sun): cool tint, set by Sky
  uShadowTint: { value: new THREE.Color(0.8, 0.84, 0.92) },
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
// open sky everywhere until the terrain shade bake provides the real texture
const _open = new THREE.DataTexture(new Uint8Array([255, 255, 255, 255]), 1, 1, THREE.RGBAFormat);
_open.needsUpdate = true;
SHARED.uShadeTex.value = _open;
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
/** Same with the baked ground shading: sunVis scales the sun, ao the sky / bounce light, skyK tints the sky light. */
vec3 worldIrradianceShaded(vec3 N, float sunVis, vec3 ao) {
  return mix(uHemiGround, uHemiSky, 0.5 + 0.5 * N.y) * ao + uSunColor * max(dot(N, uSunDir), 0.0) * sunVis;
}
`;

/** Baked ground shading lookup (needs SHARED.uShadeTex / uShadeK / uShadeO): vec2(sun visibility, ambient occlusion). */
export const GLSL_SHADE = /* glsl */`
uniform sampler2D uShadeTex;
uniform float uShadeK;
uniform vec3 uShadowTint;
uniform vec3 uShadeO;
vec2 groundShade(vec2 xz) {
  vec2 s = texture2D(uShadeTex, (xz - uShadeO.xy) / uShadeO.z).rg;
  return vec2(mix(1.0, s.r, uShadeK), s.g);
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
 * Adds world-space surface detail and baked shading to the terrain's vertex-coloured Lambert material.
 *  - every pixel: macro colour patches (ochre / cool), grain, baked contact occlusion + soft sun shadows of the
 *    static pieces (one fetch of SHARED.uShadeTex; the sun term is scaled in the directional-light loop only),
 *    fire / ember glow (Fire's intensity texture, only while something burns);
 *  - bare ground (aGround.x: plaza, paths, dirt, sand, riverbed): packed-earth mottling, trodden patches, sun-lit
 *    micro relief, round pebbles with contact rings (near the viewer), wind ripples on sand;
 *  - steep faces (slope from the interpolated normal, threshold broken up by noise so the grass edge frays) or
 *    rock soil: biplanar rock (projected on the two vertical planes), warped strata with lit ledges, ridged
 *    cracks, cool grey tint.
 * Dynamic branches keep flat grass ground cheap. Tiers: low = 1 fetch per detail, no pebbles; quest = blended
 * rock + pebbles; high = + finer grain everywhere. Vertex attribute aGround = (bare, sand, rock soil, allow),
 * allow = 0 under snow / ash so the state colour wins (Terrain._refreshRegion keeps it in sync).
 */
export function patchTerrainMaterial(mat, tier = 'quest') {
  const T = tier === 'high' ? 2 : tier === 'low' ? 0 : 1;
  mat.defines = Object.assign(mat.defines || {}, { TERRAIN_TIER: T });
  mat.onBeforeCompile = (shader) => {
    shader.uniforms.uNoise = SHARED.uNoise;
    shader.uniforms.uFireTex = SHARED.uFireTex;
    shader.uniforms.uFireOn = SHARED.uFireOn;
    shader.uniforms.uTime = SHARED.uTime;
    shader.uniforms.uGrid = SHARED.uGrid;
    shader.uniforms.uGridO = SHARED.uGridO;
    shader.uniforms.uShadeO = SHARED.uShadeO;
    shader.uniforms.uSunDir = SHARED.uSunDir;
    shader.uniforms.uSunGlow = SHARED.uSunGlow;
    shader.uniforms.uShadeTex = SHARED.uShadeTex;
    shader.uniforms.uShadeK = SHARED.uShadeK;
    shader.uniforms.uShadowTint = SHARED.uShadowTint;
    shader.vertexShader = shader.vertexShader
      .replace('#include <common>', '#include <common>\nattribute vec4 aGround;\nvarying vec3 vTWorld;\nvarying vec3 vTNrm;\nvarying vec4 vTGround;')
      .replace('#include <begin_vertex>', '#include <begin_vertex>\nvTWorld = (modelMatrix * vec4(transformed, 1.0)).xyz;\nvTNrm = objectNormal;\nvTGround = aGround;');
    const lights = THREE.ShaderChunk.lights_fragment_begin;
    const hook = 'getDirectionalLightInfo( directionalLight, directLight );';
    shader.fragmentShader = shader.fragmentShader
      .replace('#include <common>', `#include <common>
uniform sampler2D uNoise;
uniform sampler2D uFireTex;
uniform float uFireOn;
uniform float uTime;
uniform vec4 uGrid;
uniform vec2 uGridO;
uniform vec3 uSunDir;
uniform vec3 uSunGlow;
varying vec3 vTWorld;
varying vec3 vTNrm;
varying vec4 vTGround;
${GLSL_HASH}
${GLSL_SHADE}`)
      .replace('#include <color_fragment>', `#include <color_fragment>
vec3 tBump = vec3(0.0);
vec2 tShade = groundShade(vTWorld.xz);
{
  vec3 N = normalize(vTNrm);
  float slope = 1.0 - N.y;
  vec2 xz = vTWorld.xz;
  float camD = distance(vTWorld, cameraPosition);
  float nearK = 1.0 - smoothstep(10.0, 26.0, camD);
  float pxW = length(fwidth(vTWorld.xz));                // ground footprint of a pixel (m), in uniform control flow
  vec4 nA = texture2D(uNoise, xz * 0.0125);
  vec4 nB = texture2D(uNoise, xz * 0.19 + 0.37);
  vec3 c = diffuseColor.rgb;
  // macro patches: warm ochre vs cool green, fine grain brightness
  c = mix(c * vec3(0.90, 1.02, 1.04), c * vec3(1.12, 1.02, 0.80), smoothstep(0.25, 0.8, nA.r));
  c *= 0.9 + 0.2 * nB.a;
  float allow = vTGround.w;
  // ---- steep faces / rock soil: decided first (bare-ground relief is planar and fades on cliffs)
  float edge = (nB.a - 0.5) * 0.16;
  float rock = max(vTGround.z, smoothstep(0.15 + edge, 0.29 + edge, slope)) * allow;
  float bare = vTGround.x * allow;
#if TERRAIN_TIER > 1
  vec4 nD = texture2D(uNoise, xz * 0.83 + 0.71);
  c *= 0.94 + 0.12 * nD.r;
#endif
  if (bare > 0.03) {
#if TERRAIN_TIER < 2
    vec4 nD = texture2D(uNoise, xz * 0.83 + 0.71);
#endif
#if TERRAIN_TIER > 0
    // finest octave: every use is weighted by nearK, so beyond 26 m it is not fetched at all
    // (a quad straddling the boundary has nearK ~ 0 there, so its sample weight is ~0 whatever mip it picks)
    vec4 nE = vec4(0.5);
    if (nearK > 0.0) nE = texture2D(uNoise, xz * 3.1 + 0.23);
#else
    vec4 nE = nD;
#endif
    float sand = vTGround.y;
    float flatK = bare * (1.0 - smoothstep(0.05, 0.2, slope));   // planar (xz) detail only where the ground is flat-ish
    // packed earth: broad mottling, fine grain, darker trodden / damp patches, dusty light patches
    float mott = (nD.r - 0.5) * 0.46 + (nE.a - 0.5) * 0.34 * nearK;
    c *= 1.0 + mott * flatK * (1.0 - 0.45 * sand);
    c = mix(c, c * vec3(0.80, 0.78, 0.76), smoothstep(0.56, 0.84, nD.a) * flatK * (1.0 - sand) * 0.85);
    c = mix(c, c * vec3(1.10, 1.07, 1.02), smoothstep(0.62, 0.9, nB.r) * flatK * 0.6);
    // micro relief lit by the (low) sun
    tBump.xz -= ((nD.gb - 0.5) * 0.36 + (nE.gb - 0.5) * 0.30 * nearK) * flatK;
#if TERRAIN_TIER > 0
    // wind ripples on sand
    vec2 rd = vec2(0.89, 0.45);
    float rph = dot(xz, rd) * 9.0 + nD.r * 7.0;
    tBump.xz += rd * cos(rph) * 0.10 * sand * flatK * nearK;
    // pebbles: at most one per 14 cm cell, round, dome-lit, with a dark contact ring
    // the largest pebble (r 0.38 of a 14 cm cell) is fully faded once a pixel covers more than 0.9 r / 1.6 of it:
    // skip the whole block there (identical result, most of the visible ground beyond a few metres)
    if (nearK > 0.0 && pxW * 7.0 * 1.6 < 0.9 * 0.38) {
      vec2 pq = xz * 7.0;
      vec2 cell = floor(pq);
      float h = hash12(cell);
      float dens = mix(0.3, 0.08, sand) * smoothstep(0.25, 0.6, flatK) * smoothstep(0.3, 0.75, nE.r * 0.55 + nD.a * 0.45 + nB.r * 0.2);
      if (h < dens) {
        vec2 o = vec2(fract(h * 37.31), fract(h * 91.17)) - 0.5;
        float sz = fract(h * 13.7);
        float r = 0.12 + 0.26 * sz * sz;
        vec2 dv = (fract(pq) - 0.5 - o * (0.7 - 2.0 * r)) / r;
        float dd = dot(dv, dv);
        float aa = pxW * 7.0 * 1.6 / r;
        float fade = nearK * (1.0 - smoothstep(0.35, 0.9, aa));
        float peb = (1.0 - smoothstep(1.0 - aa, 1.0 + aa, dd)) * fade;
        float ring = smoothstep(0.75, 1.0, dd) * (1.0 - smoothstep(1.0, 1.4, dd)) * fade;
        vec3 pc = mix(vec3(0.17, 0.16, 0.15), vec3(0.47, 0.42, 0.35), fract(h * 53.9));
        pc = mix(pc, c * 0.75, 0.3 * fract(h * 71.3)) * (0.85 + 0.3 * nE.r);
        c *= 1.0 - 0.3 * ring * (1.0 - peb);
        c = mix(c, pc, peb * 0.9);
        tBump.xz += dv * peb * 0.85;
      }
    }
#endif
  }
  if (rock > 0.01) {
    vec3 an = abs(N);
    float wz = clamp((an.z - an.x) * 2.5 + 0.5, 0.0, 1.0);   // 1: face looks along z (sample x/y), 0: along x (z/y)
    vec2 pA = vTWorld.zy, pB = vTWorld.xy;
    vec2 pD = wz > 0.5 ? pB : pA;
#if TERRAIN_TIER > 0
    // biplanar blend: both planes only where they actually mix; a face looking clearly along x or z (wz 0 / 1,
    // most cliff pixels) gives the identical result from one fetch per octave
    vec4 r1, r2;
    if (wz > 0.0 && wz < 1.0) {
      r1 = mix(texture2D(uNoise, pA * 0.11 + 0.21), texture2D(uNoise, pB * 0.11 + 0.53), wz);
      r2 = mix(texture2D(uNoise, pA * 0.62 + 0.17), texture2D(uNoise, pB * 0.62 + 0.71), wz);
    } else if (wz > 0.5) {
      // plane coordinates are set before the branch, so every lane of a 2x2 quad holds valid values for the
      // implicit derivatives (a local assigned inside a divergent branch would be stale in the other lanes)
      r1 = texture2D(uNoise, pB * 0.11 + 0.53);
      r2 = texture2D(uNoise, pB * 0.62 + 0.71);
    } else {
      r1 = texture2D(uNoise, pA * 0.11 + 0.21);
      r2 = texture2D(uNoise, pA * 0.62 + 0.17);
    }
    // fine grain / pitting: weighted by nearK everywhere it is used
    vec4 r3 = vec4(0.5);
    if (nearK > 0.0) r3 = texture2D(uNoise, pD * 2.3 + 0.41);
#else
    vec4 r1 = texture2D(uNoise, pD * 0.11 + 0.53);
    vec4 r2 = texture2D(uNoise, pD * 0.62 + 0.71);
    vec4 r3 = r2;
#endif
    // sedimentary layers (~0.75 m, gently warped), each with its own tone; vertical joints shifted per layer
    float ly = (vTWorld.y + (r1.r - 0.5) * 1.7) * 1.35;
    ly += 0.45 * sin(ly * 0.83 + r1.g * 2.0);                                  // uneven layer thickness (still monotonic)
    float lid = floor(ly), lf = fract(ly);
    float lh = hash12(vec2(lid, 7.31));
    float u = wz > 0.5 ? vTWorld.x : vTWorld.z;                                // dominant face axis (a seam reads as a joint)
    float jn = textureLod(uNoise, vec2(u * 0.3 + lh * 3.7, lid * 0.173 + lf * 0.05 + 0.29), 2.5).r;   // explicit LOD: v jumps per layer
    float aaL = 1.0 - smoothstep(0.12, 0.35, fwidth(ly));                       // layers thinner than a few pixels fade
    float vj = smoothstep(0.8, 0.95, 1.0 - abs(2.0 * jn - 1.0));             // vertical joint (crevice)
    float hj = 1.0 - smoothstep(0.0, 0.07, lf) * (1.0 - smoothstep(0.93, 1.0, lf));   // bedding plane
    vec3 rc = mix(vec3(0.15, 0.142, 0.13), vec3(0.37, 0.34, 0.30), clamp(r1.a * 0.55 + lh * 0.6 + (r2.a - 0.5) * 0.3, 0.0, 1.0));
    rc = mix(rc, c, 0.22);
    rc *= (1.0 - (0.3 * hj + 0.34 * vj * (0.6 + 0.4 * lh)) * aaL) * (0.93 + 0.14 * lf * aaL) * (0.86 + 0.28 * r3.a * nearK + 0.14 * (1.0 - nearK));
    c = mix(c, rc, rock * 0.9);
    // relief: grain in the face plane, block faces bulge between the joints, ledges tilt up at each layer top
    vec2 g2 = r2.gb - 0.5;
    g2 += (r3.gb - 0.5) * 0.6 * nearK;
    tBump -= mix(vec3(0.0, g2.y, g2.x), vec3(g2.x, g2.y, 0.0), wz) * 0.55 * rock;
    tBump.y += (lf - 0.45) * 0.8 * rock * aaL;
  }
  tBump *= 1.0 - 0.65 * smoothstep(22.0, 60.0, camD);
  diffuseColor.rgb = c;
}`)
      .replace('#include <normal_fragment_maps>', `#include <normal_fragment_maps>
normal = normalize(normal + mat3(viewMatrix) * tBump);`)
      .replace('#include <lights_fragment_begin>', lights.includes(hook) ? lights.replace(hook, `${hook}\n\t\tdirectLight.color *= tShade.x;`) : lights)
      .replace('#include <aomap_fragment>', `#include <aomap_fragment>
reflectedLight.indirectDiffuse *= tShade.y * mix(vec3(1.0), uShadowTint, 1.0 - tShade.x);
reflectedLight.directDiffuse *= mix(1.0, tShade.y, 0.55);`)
      .replace('#include <emissivemap_fragment>', `#include <emissivemap_fragment>
if (uFireOn > 0.5) {
  float fireK = texture2D(uFireTex, (vTWorld.xz - uGridO + 0.5) / uGrid.y).r;
  float flick = 0.7 + 0.3 * texture2D(uNoise, vTWorld.xz * 0.35 + vec2(uTime * 0.37, -uTime * 0.21)).r;
  totalEmissiveRadiance += vec3(1.0, 0.30, 0.05) * fireK * fireK * flick * 1.5;
}`);
  };
  mat.customProgramCacheKey = () => `terrain-look-v4-${mat.defines.TERRAIN_TIER}`;
  return mat;
}

/** Switch a patched terrain material to another detail tier at runtime (one program compile; PerfGuard uses it). */
export function setTerrainTier(mat, tier) {
  const T = tier === 'high' ? 2 : tier === 'low' ? 0 : 1;
  if (!mat || !mat.defines || mat.defines.TERRAIN_TIER === T) return false;
  mat.defines.TERRAIN_TIER = T;
  mat.needsUpdate = true;
  return true;
}
