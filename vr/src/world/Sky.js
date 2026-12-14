// Sky: gradient dome with sun/moon disc + glow, stylised drifting clouds (noise texture, toon-lit),
// stars at night, a ring of distant low-poly mountain ridges, the two world lights and the scene fog.
// Moods ('day' 'dusk' 'storm' 'ember' 'crimson' 'night') are flat palette vectors blended smoothly.
//
// Cost notes (Quest): the dome is drawn LAST among opaques at the far plane (gl_Position.z = w), so
// every pixel covered by terrain/props is rejected by early-z before the sky shader runs. Clouds are
// 3-4 texture fetches. Mountains are ~800 unlit triangles in one draw call. Lights are created once.
import * as THREE from 'three';
import { SHARED, GLSL_HASH, getNoiseTexture, visualTier } from './skyShared.js';
import { clamp, clamp01, smoothstep, makeRng, DEG } from '../core/math.js';

// ------------------------------------------------------------------ mood palettes (sRGB hex)
const MOODS = {
  dusk: {
    zenith: 0x2a6681, mid: 0x86aaa6, horizon: 0xf8c79c, fog: 0xd9b49a, sunDisc: 0xfff3dc, sunGlow: 0xffa058,
    sunLight: 0xffc48a, hemiSky: 0xf2dcc4, hemiGround: 0x5e4a33, cloudLit: 0xffe0c2, cloudShade: 0x9f8398,
    mountain: 0x3a4466, waterDeep: 0x174a58, waterShallow: 0x3f8a84, foam: 0xfff0e0,
    sunIntensity: 2.5, hemiIntensity: 2.15, fogNear: 18, fogFar: 190, cloudCover: 0.5, stars: 0,
    sunSize: 0.99935, glow: 1.0, sunElev: 15, sunAz: -38,
  },
  day: {
    zenith: 0x347fc0, mid: 0x86bde0, horizon: 0xd8ecf0, fog: 0xc4dce4, sunDisc: 0xffffff, sunGlow: 0xfff0c8,
    sunLight: 0xfff1dc, hemiSky: 0xd6e8ff, hemiGround: 0x5f5a3c, cloudLit: 0xffffff, cloudShade: 0xa9b8c9,
    mountain: 0x5a7a98, waterDeep: 0x1a5c74, waterShallow: 0x4cb0ac, foam: 0xffffff,
    sunIntensity: 2.7, hemiIntensity: 1.8, fogNear: 30, fogFar: 260, cloudCover: 0.45, stars: 0,
    sunSize: 0.99955, glow: 0.55, sunElev: 52, sunAz: 28,
  },
  storm: {
    zenith: 0x221f2d, mid: 0x3b3747, horizon: 0x5d5769, fog: 0x4c4858, sunDisc: 0x9d97b0, sunGlow: 0x6a6080,
    sunLight: 0xaaa4c6, hemiSky: 0x9894b4, hemiGround: 0x2e2a2a, cloudLit: 0x67617c, cloudShade: 0x2b2737,
    mountain: 0x2a2836, waterDeep: 0x141e28, waterShallow: 0x33454e, foam: 0xa8a8b8,
    sunIntensity: 0.7, hemiIntensity: 1.6, fogNear: 16, fogFar: 160, cloudCover: 0.78, stars: 0,
    sunSize: 0.99965, glow: 0.25, sunElev: 30, sunAz: 0,
  },
  ember: {
    zenith: 0x1c0b0a, mid: 0x521f18, horizon: 0xbc532c, fog: 0x6e2f20, sunDisc: 0xffb878, sunGlow: 0xff5a20,
    sunLight: 0xff8a4a, hemiSky: 0xe08a5e, hemiGround: 0x3a1a10, cloudLit: 0xff8448, cloudShade: 0x431812,
    mountain: 0x2c1514, waterDeep: 0x1e0f0c, waterShallow: 0x6a2c1c, foam: 0xffc090,
    sunIntensity: 1.7, hemiIntensity: 1.5, fogNear: 16, fogFar: 190, cloudCover: 0.72, stars: 0,
    sunSize: 0.9984, glow: 1.4, sunElev: 7, sunAz: -38,
  },
  crimson: {
    zenith: 0x15030a, mid: 0x440a16, horizon: 0xa41c2a, fog: 0x4e101a, sunDisc: 0xffd8c8, sunGlow: 0xff2a30,
    sunLight: 0xff6a60, hemiSky: 0xc85e66, hemiGround: 0x2a0c10, cloudLit: 0xd8404e, cloudShade: 0x3a0a12,
    mountain: 0x22070f, waterDeep: 0x1a0508, waterShallow: 0x5a1420, foam: 0xff9a9a,
    sunIntensity: 1.5, hemiIntensity: 1.4, fogNear: 16, fogFar: 180, cloudCover: 0.62, stars: 0,
    sunSize: 0.9987, glow: 1.2, sunElev: 14, sunAz: -20,
  },
  night: {
    zenith: 0x040918, mid: 0x0b1733, horizon: 0x203458, fog: 0x172644, sunDisc: 0xeef3ff, sunGlow: 0x5a78b8,
    sunLight: 0x8eaaff, hemiSky: 0x5d6e9e, hemiGround: 0x121622, cloudLit: 0x3c4c72, cloudShade: 0x0a1022,
    mountain: 0x0b1326, waterDeep: 0x050c18, waterShallow: 0x18304a, foam: 0x8aa0c8,
    sunIntensity: 0.85, hemiIntensity: 1.2, fogNear: 24, fogFar: 220, cloudCover: 0.3, stars: 1,
    sunSize: 0.99968, glow: 0.35, sunElev: 34, sunAz: 30,
  },
};
export const SKY_MOODS = Object.keys(MOODS);

// Palette vector layout: colours (3 floats each, linear) then scalars, then sun direction xyz.
const COLOR_KEYS = ['zenith', 'mid', 'horizon', 'fog', 'sunDisc', 'sunGlow', 'sunLight', 'hemiSky', 'hemiGround',
  'cloudLit', 'cloudShade', 'mountain', 'waterDeep', 'waterShallow', 'foam'];
const NUM_KEYS = ['sunIntensity', 'hemiIntensity', 'fogNear', 'fogFar', 'cloudCover', 'stars', 'sunSize', 'glow'];
const CI = {}; COLOR_KEYS.forEach((k, i) => { CI[k] = i * 3; });
const NI = {}; NUM_KEYS.forEach((k, i) => { NI[k] = COLOR_KEYS.length * 3 + i; });
const SUN_I = COLOR_KEYS.length * 3 + NUM_KEYS.length;
const VEC_LEN = SUN_I + 3;

const _col = new THREE.Color(), _white = new THREE.Color(1, 1, 1);
function moodVector(m) {
  const v = new Float32Array(VEC_LEN);
  for (const k of COLOR_KEYS) { _col.setHex(m[k]); v[CI[k]] = _col.r; v[CI[k] + 1] = _col.g; v[CI[k] + 2] = _col.b; }
  for (const k of NUM_KEYS) v[NI[k]] = m[k];
  const el = m.sunElev * DEG, az = m.sunAz * DEG;
  v[SUN_I] = Math.sin(az) * Math.cos(el); v[SUN_I + 1] = Math.sin(el); v[SUN_I + 2] = -Math.cos(az) * Math.cos(el);
  return v;
}
const MOOD_VECS = {};
for (const k of SKY_MOODS) MOOD_VECS[k] = moodVector(MOODS[k]);

// ------------------------------------------------------------------ shaders
const DOME_VS = /* glsl */`
varying vec3 vDir;
void main() {
  vDir = position;
  vec4 p = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
  gl_Position = vec4(p.xy, p.w * 0.99999, p.w);   // at the far plane: drawn after opaques, early-z culled
}`;

const DOME_FS = /* glsl */`
#include <common>
${GLSL_HASH}
uniform vec3 uZenith, uMid, uHorizon, uGround, uSunDir, uSunDisc, uSunGlow, uCloudLit, uCloudShade, uFlash;
uniform float uSunSize, uGlow, uCloudCover, uStars, uTime;
uniform vec2 uWind;
uniform sampler2D uNoise;
varying vec3 vDir;

float cloudField(vec2 uv) {
  return texture2D(uNoise, uv).r * 0.62 + texture2D(uNoise, uv * 2.7 + vec2(0.31, 0.77)).a * 0.38;
}

void main() {
  vec3 d = normalize(vDir);
  float y = d.y;
  float sd = dot(d, uSunDir);
  // --- gradient: horizon -> mid -> zenith, warm glow toward the sun near the horizon
  vec3 col = mix(uHorizon, uMid, smoothstep(0.0, 0.30, y));
  col = mix(col, uZenith, smoothstep(0.18, 0.92, y));
  float sunSide = max(sd, 0.0);
  col += uSunGlow * (pow(sunSide, 3.0) * 0.30 * (1.0 - smoothstep(0.0, 0.6, y)) + pow(sunSide, 24.0) * 0.45 + pow(sunSide, 300.0) * 0.8) * uGlow;
  // below the horizon: blend into the fog/ground haze
  col = mix(col, uGround, smoothstep(0.0, -0.06, y));
  // --- stars (night)
  if (uStars > 0.01 && y > 0.0) {
    vec3 sp = d * 160.0;
    vec3 cell = floor(sp);
    float h = hash12(cell.xz + cell.y * 17.13);
    if (h > 0.985) {
      float r = length(fract(sp) - 0.5);
      float tw = 0.6 + 0.4 * sin(uTime * (1.5 + h * 4.0) + h * 80.0);
      col += vec3(0.85, 0.9, 1.0) * (1.0 - smoothstep(0.05, 0.28, r)) * tw * uStars * smoothstep(0.02, 0.3, y) * (h - 0.985) * 60.0;
    }
  }
  // --- sun / moon disc (soft edge)
  float disc = smoothstep(uSunSize - 0.00025, uSunSize + 0.00008, sd);
  col = mix(col, uSunDisc, disc * smoothstep(-0.02, 0.01, y));
  // --- clouds: projected on a dome-shaped layer, toon lit from the sun side
  if (y > 0.0) {
    vec2 p = d.xz / (y + 0.10);
    vec2 drift = uWind * uTime * 0.0035;
    vec2 uv = p * 0.075 + drift;
    float n = cloudField(uv);
    float edge = 1.0 - uCloudCover;
    float cov = smoothstep(edge, edge + 0.09, n);
#ifdef HIGH
    // second, higher wispy layer
    vec2 uv2 = p * 0.034 - drift * 1.7 + vec2(0.5, 0.2);
    float n2 = texture2D(uNoise, uv2 * vec2(1.0, 2.6)).a;
    float cov2 = smoothstep(edge + 0.12, edge + 0.32, n2) * 0.55;
#endif
    if (cov > 0.001) {
      float nl = cloudField(uv + uSunDir.xz * 0.018);
      float lit = clamp((n - nl) * 9.0 + 0.55, 0.0, 1.0);
      lit = smoothstep(0.25, 0.75, lit);
      vec3 cc = mix(uCloudShade, uCloudLit, lit);
      cc += uSunGlow * pow(sunSide, 6.0) * 0.55 * (1.0 - cov * 0.6) * uGlow;  // silver lining near the sun
      float fade = smoothstep(0.0, 0.22, y);                                   // distant clouds melt into the haze
      cc = mix(mix(uHorizon, uMid, 0.3), cc, 0.35 + 0.65 * fade);
      col = mix(col, cc, cov * (0.55 + 0.45 * fade));
    }
#ifdef HIGH
    vec3 c2 = mix(uCloudLit, uSunGlow, pow(sunSide, 4.0) * 0.6);
    col = mix(col, c2, cov2 * smoothstep(0.03, 0.35, y) * (1.0 - cov));
#endif
  }
  col += uFlash;
  gl_FragColor = vec4(col, 1.0);
  #include <colorspace_fragment>
  gl_FragColor.rgb += (hash12(gl_FragCoord.xy + fract(uTime) * 61.0) - 0.5) / 255.0;   // dither (no banding)
}`;

const MOUNTAIN_VS = /* glsl */`
attribute float aHaze;
varying vec3 vN;
varying vec3 vWorld;
varying float vHaze;
void main() {
  vN = normal;
  vHaze = aHaze;
  vec4 wp = modelMatrix * vec4(position, 1.0);
  vWorld = wp.xyz;
  gl_Position = projectionMatrix * viewMatrix * wp;
}`;

const MOUNTAIN_FS = /* glsl */`
#include <common>
uniform vec3 uMountain, uHorizon, uGround, uSunDir, uSunGlow, uMid, uSunColor, uHemiSky;
uniform float uGlow;
uniform sampler2D uNoise;
varying vec3 vN;
varying vec3 vWorld;
varying float vHaze;
void main() {
  vec3 n = normalize(vN);
  float sunK = max(dot(n, uSunDir), 0.0);
  float y = vWorld.y;
  // breakup: broad patches + gullies streaking down the faces. The gully noise runs around the ring
  // (angle, an integer number of texture repeats per turn so it wraps seamlessly; LOD 0 avoids the
  // derivative jump at the atan seam) and is stretched along the height.
  vec4 nz = texture2D(uNoise, vWorld.xz * 0.0045 + 0.31);
  float ang = atan(vWorld.z, vWorld.x) * 1.1140846;       // 7 repeats per turn
  vec4 ng = textureLod(uNoise, vec2(ang, y * 0.0042 + 0.57), 0.0);
  float wob = (nz.r - 0.5) * 18.0 + (ng.r - 0.5) * 8.0;
  // vertical zones: dark forested foot -> rock -> pale weathered crest
  float zone = smoothstep(-4.0, 34.0, y + wob);
  vec3 forest = uMountain * vec3(0.4, 0.6, 0.44);
  vec3 rockc = uMountain * vec3(1.22, 1.12, 1.06);
  vec3 base = mix(forest, rockc, zone);
  float gl = 1.0 - abs(ng.r * 2.0 - 1.0);                  // ridged: gully lines down the faces
  float det = (1.0 - 0.42 * smoothstep(0.5, 0.93, gl) * zone) * (0.88 + 0.24 * ng.a)
            * (0.72 + 0.28 * smoothstep(-12.0, 30.0, y));  // gullies, streaks, occluded foot
  float lit = 0.62 + 0.75 * sunK + 0.12 * n.y;              // facets read as volume, not cardboard
  base *= (0.78 + 0.42 * nz.a) * det * lit;
  // snow on the highest, gentler parts, lit by the sky and the sun of the mood
  float snow = smoothstep(36.0, 52.0, y + wob * 0.9) * smoothstep(0.15, 0.5, n.y + (ng.a - 0.5) * 0.4);
  vec3 snowC = uHemiSky * 0.16 + uSunColor * sunK * 0.22;
  base = mix(base, snowC, snow * 0.85);
  // atmospheric perspective: further layers and lower parts are hazier
  float haze = clamp(vHaze + (1.0 - smoothstep(-8.0, 55.0, y)) * 0.3, 0.0, 1.0);
  haze = pow(haze, 1.7);                                   // linear-space mix: keep silhouettes readable
  vec3 dir = normalize(vWorld - cameraPosition);
  vec3 hz = mix(uGround, mix(uHorizon, uMid, 0.25), smoothstep(0.0, 0.22, dir.y));
  hz += uSunGlow * pow(max(dot(dir, uSunDir), 0.0), 3.0) * 0.3 * uGlow;
  vec3 col = mix(base, hz, haze);
  // the base is dark next to the haze in linear space: carry part of the relief through the haze
  col *= mix(1.0, det * (0.8 + 0.2 * lit), 0.55 * (1.0 - haze));
  gl_FragColor = vec4(col, 1.0);
  #include <colorspace_fragment>
}`;

// ------------------------------------------------------------------ mountains
function buildMountains(seed) {
  const rng = makeRng(seed ^ 0x5a17);
  const layers = [
    { R: 150, n: 72, hMin: 18, hMax: 44, haze: 0.16 },
    { R: 205, n: 64, hMin: 28, hMax: 64, haze: 0.36 },
    { R: 268, n: 56, hMin: 40, hMax: 92, haze: 0.55 },
  ];
  const pos = [], haze = [];
  const tri = (a, b, c, hz) => { pos.push(...a, ...b, ...c); haze.push(hz, hz, hz); };
  for (const L of layers) {
    const n = L.n, ph1 = rng() * 6.28, ph2 = rng() * 6.28, ph3 = rng() * 6.28;
    const top = [], mid = [], bot = [];
    for (let k = 0; k < n; k++) {
      const a = (k / n) * Math.PI * 2;
      let prof = 0.5 + 0.28 * Math.sin(a * 3 + ph1) + 0.17 * Math.sin(a * 7 + ph2) + 0.1 * Math.sin(a * 13 + ph3) + (rng() - 0.5) * 0.28;
      if (rng() < 0.12) prof += 0.35;                     // occasional sharp peak
      const h = L.hMin + (L.hMax - L.hMin) * clamp01(prof);
      const rT = L.R + (rng() - 0.5) * 16, rM = L.R - 10 + (rng() - 0.5) * 14;
      const hm = h * (0.38 + 0.22 * rng());
      top.push([Math.cos(a) * rT, h, Math.sin(a) * rT]);
      mid.push([Math.cos(a) * rM, hm, Math.sin(a) * rM]);
      bot.push([Math.cos(a) * (L.R - 18), -30, Math.sin(a) * (L.R - 18)]);
    }
    for (let k = 0; k < n; k++) {
      const k1 = (k + 1) % n;
      tri(bot[k], mid[k], bot[k1], L.haze); tri(bot[k1], mid[k], mid[k1], L.haze);
      tri(mid[k], top[k], mid[k1], L.haze); tri(mid[k1], top[k], top[k1], L.haze);
    }
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
  g.setAttribute('aHaze', new THREE.Float32BufferAttribute(haze, 1));
  g.computeVertexNormals();                                // non-indexed -> flat facet normals
  // make every facet normal face the map centre (inward)
  const p = g.attributes.position.array, nr = g.attributes.normal.array;
  for (let i = 0; i < p.length; i += 9) {
    const cx = p[i] + p[i + 3] + p[i + 6], cz = p[i + 2] + p[i + 5] + p[i + 8];
    if (nr[i] * cx + nr[i + 2] * cz > 0) for (let j = 0; j < 9; j++) nr[i + j] = -nr[i + j];
  }
  return g;
}

// ------------------------------------------------------------------ Sky system
export class Sky {
  constructor(game) {
    this.game = game;
    this.mood = 'dusk';
    this.cur = new Float32Array(VEC_LEN);
    this.from = new Float32Array(VEC_LEN);
    this.to = new Float32Array(VEC_LEN);
    this.blendT = 1; this.blendDur = 1;
    this.flashT = 0; this.flashAmt = 0; this.flashColor = new THREE.Color(1, 1, 1);
    this.hemi = null; this.sun = null; this.dome = null; this.mountains = null;
    /** Sun direction the current blend is heading to (the baked ground shadows follow it, see terrainShade.js). */
    this.sunTarget = new THREE.Vector3(0, 1, 0);
  }

  init(scene) {
    const g = this.game;
    this.tier = visualTier(g);
    getNoiseTexture();
    // --- lights (created once, never added/removed later)
    this.hemi = new THREE.HemisphereLight(0xf2dcc4, 0x5e4a33, 2.0);
    this.hemi.name = 'sky-hemi';
    this.sun = new THREE.DirectionalLight(0xffc48a, 2.5);
    this.sun.name = 'sky-sun';
    scene.add(this.hemi, this.sun);
    // --- dome
    const u = this.u = {
      uZenith: SHARED.uZenith, uHorizon: SHARED.uHorizon, uSunGlow: SHARED.uSunGlow, uSunDir: SHARED.uSunDir,
      uMid: { value: new THREE.Color() }, uGround: { value: new THREE.Color() }, uSunDisc: { value: new THREE.Color() },
      uCloudLit: { value: new THREE.Color() }, uCloudShade: { value: new THREE.Color() }, uFlash: { value: new THREE.Color(0, 0, 0) },
      uSunSize: { value: 0.9993 }, uGlow: { value: 1 }, uCloudCover: { value: 0.45 }, uStars: { value: 0 },
      uTime: SHARED.uTime, uWind: SHARED.uWind, uNoise: SHARED.uNoise,
      uMountain: { value: new THREE.Color() },
    };
    const domeMat = new THREE.ShaderMaterial({
      uniforms: u, vertexShader: DOME_VS, fragmentShader: DOME_FS,
      defines: this.tier === 'high' ? { HIGH: 1 } : {},
      side: THREE.BackSide, depthWrite: false, depthTest: true, fog: false,
    });
    this.dome = new THREE.Mesh(new THREE.SphereGeometry(100, 32, 16), domeMat);
    this.dome.name = 'sky-dome';
    this.dome.frustumCulled = false;
    this.dome.renderOrder = 3;                // after terrain (0), mountains (1), water (2)
    scene.add(this.dome);
    // --- distant mountain ring (static, world space, own haze)
    const mMat = new THREE.ShaderMaterial({
      uniforms: {
        uMountain: u.uMountain, uHorizon: u.uHorizon, uGround: u.uGround, uMid: u.uMid, uSunDir: u.uSunDir, uSunGlow: u.uSunGlow, uGlow: u.uGlow,
        uNoise: SHARED.uNoise, uSunColor: SHARED.uSunColor, uHemiSky: SHARED.uHemiSky,
      },
      vertexShader: MOUNTAIN_VS, fragmentShader: MOUNTAIN_FS, side: THREE.DoubleSide, fog: false,
    });
    this.mountains = new THREE.Mesh(buildMountains(g.seed || 1), mMat);
    this.mountains.name = 'sky-mountains';
    this.mountains.renderOrder = 1;
    this.mountains.frustumCulled = false;
    this.mountains.matrixAutoUpdate = false;
    scene.add(this.mountains);
    // default mood: dusk (title)
    this.cur.set(MOOD_VECS.dusk); this.to.set(MOOD_VECS.dusk);
    this._setSunTarget(MOOD_VECS.dusk);
    this._apply();
  }

  /** Smoothly blend to a palette over `seconds` (0 = instant). Unknown names are ignored. */
  setMood(name, seconds = 2) {
    const v = MOOD_VECS[name];
    if (!v) return;
    this.mood = name;
    this.from.set(this.cur);
    this.to.set(v);
    this._setSunTarget(v);
    this.blendDur = Math.max(0, seconds || 0);
    this.blendT = 0;
    if (this.blendDur <= 0) { this.blendT = 1; this.cur.set(v); this._apply(); }
  }

  /** Brief, subtle ambient brightening (lightning). Never a full-screen flash. */
  flash(color = 0xffffff, intensity = 1) {
    this.flashColor.set(color);
    this.flashAmt = clamp(intensity, 0, 1.5);
    this.flashT = 0.15;
  }

  update(dt) {
    const g = this.game;
    SHARED.uTime.value = g.time.now;
    const w = g.worldFX?.wind;
    if (w) SHARED.uWind.value.set(w.x, w.z);
    if (this.blendT < 1) {
      this.blendT = Math.min(1, this.blendT + dt / Math.max(1e-4, this.blendDur));
      const k = smoothstep(0, 1, this.blendT);
      const a = this.from, b = this.to, c = this.cur;
      for (let i = 0; i < VEC_LEN; i++) c[i] = a[i] + (b[i] - a[i]) * k;
    }
    if (this.flashT > 0) this.flashT = Math.max(0, this.flashT - dt);
    this._apply();
    const head = g.rig?.head;
    if (head) this.dome.position.copy(head);
  }

  // ---------------------------------------------------------------- internals
  _setSunTarget(v) { this.sunTarget.set(v[SUN_I], v[SUN_I + 1], v[SUN_I + 2]).normalize(); }
  _c(key, out) { const i = CI[key], c = this.cur; return out.setRGB(c[i], c[i + 1], c[i + 2]); }
  _n(key) { return this.cur[NI[key]]; }

  _apply() {
    const u = this.u, c = this.cur, scene = this.game.scene;
    this._c('zenith', u.uZenith.value); this._c('mid', u.uMid.value); this._c('horizon', u.uHorizon.value);
    this._c('fog', u.uGround.value); this._c('sunDisc', u.uSunDisc.value); this._c('sunGlow', u.uSunGlow.value);
    this._c('cloudLit', u.uCloudLit.value); this._c('cloudShade', u.uCloudShade.value); this._c('mountain', u.uMountain.value);
    u.uSunSize.value = this._n('sunSize'); u.uGlow.value = this._n('glow');
    u.uCloudCover.value = this._n('cloudCover'); u.uStars.value = this._n('stars');
    const sd = SHARED.uSunDir.value.set(c[SUN_I], c[SUN_I + 1], c[SUN_I + 2]).normalize();
    // flash envelope (0.15 s, eased out)
    const fk = this.flashT > 0 ? (this.flashT / 0.15) ** 2 * this.flashAmt : 0;
    u.uFlash.value.copy(this.flashColor).multiplyScalar(fk * 0.08);
    // lights
    const hemiI = this._n('hemiIntensity') * (1 + fk * 0.9);
    this._c('hemiSky', this.hemi.color);
    if (fk > 0) this.hemi.color.lerp(this.flashColor, fk * 0.4);
    this._c('hemiGround', this.hemi.groundColor);
    this.hemi.intensity = hemiI;
    this._c('sunLight', this.sun.color);
    this.sun.intensity = this._n('sunIntensity');
    this.sun.position.copy(sd).multiplyScalar(100);
    SHARED.uSunColor.value.copy(this.sun.color).multiplyScalar(this.sun.intensity);
    SHARED.uHemiSky.value.copy(this.hemi.color).multiplyScalar(hemiI);
    SHARED.uHemiGround.value.copy(this.hemi.groundColor).multiplyScalar(hemiI);
    // sky light left inside a cast shadow: cooler and dimmer the more the (low) sun dominates the light
    const sunI = this.sun.intensity, share = sunI / Math.max(1e-3, sunI + hemiI);
    const st = clamp(share * (1.75 - sd.y), 0, 0.9);
    this._c('zenith', _col).lerp(_white, 0.55);
    const lz = Math.max(1e-3, (_col.r + _col.g + _col.b) / 3);
    SHARED.uShadowTint.value.setRGB(1 - st * (1 - (_col.r / lz) * 0.64), 1 - st * (1 - (_col.g / lz) * 0.64), 1 - st * (1 - (_col.b / lz) * 0.64));
    // fog + background follow the horizon haze
    if (scene) {
      // fog distances are compared with view-space depth: a scaled view (morph giant / tiny, Rig.setWorldScale) divides
      // view depth by the scale, so divide the fog range too and keep it the same in world metres
      const fk = 1 / (this.game?.rig?.dolly?.scale?.x || 1);
      if (scene.fog) { this._c('fog', scene.fog.color); scene.fog.near = this._n('fogNear') * fk; scene.fog.far = this._n('fogFar') * fk; }
      if (scene.background && scene.background.isColor) this._c('fog', scene.background);
    }
  }

  /** Current palette colour for other systems (e.g. 'waterDeep', 'foam', 'fog'). */
  color(key, out) { return CI[key] === undefined ? out : this._c(key, out); }
}
