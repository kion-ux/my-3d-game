// FX particles. CPU simulation in flat typed arrays (struct-of-arrays, swap-remove), rendered in exactly
// THREE draw calls (6 in VR):
//   1. ADDITIVE camera-facing quads  — spark, ember, fire, magic, frost glints, flash cores
//   2. ALPHA-blended camera-facing quads — smoke, dust, water spray, frost mist (fogged, lit "from above")
//   3. LIT solid instanced chunks (Lambert) — chip, clod, splinter, leaf, shard (gravity, bounce, spin, shrink-out)
// Shapes are computed procedurally in the fragment shaders (no textures). Total capacity = game.quality.maxParticles.
//
// Public API (docs/CONTRACTS.md §9):
//   particles.emit(type, pos, count, {dir, spread, speed:[a,b], size:[a,b], life:[a,b], color, gravity, drag,
//                  /* additions: */ colorEnd, alpha, radius, vel, wind, stretch, sizeEnd, shape, mode, ringRadius,
//                  axial:[a,b], height, swirl})
//   particles.burst(preset, pos, scale = 1, dir = null, {color, color2, count} = null)
//   particles.flash(pos, color, radius, life)   (addition: soft additive glow used by vfx.flash)
//   particles.clear()  particles.update(dt)  particles.stats() -> {add, alpha, solid, total, capacity}
// Types:   spark ember fire smoke dust magic frost water chip clod  (+ extra: flash glow mist splinter leaf shard)
// Blending: the "additive" batch is premultiplied (One, OneMinusSrcAlpha); flames occlude ~80 % of what is
// behind them so dense fire keeps its colour instead of burning to white, everything else is purely additive.
// Presets: explosion fireHit iceHit shockHit dustPuff dirtSpray woodSplinters stoneChips glassShards splash
//          smokePlume magicSparkle emberShower leafBurst bloodless
//          (+ gore: bloodBurst bloodSpray bloodDrip bloodMist ichorBurst; types blood / ichor report landings through
//           particles.onSplat = (x, y, z, vx, vy, vz, size, typeId) => void, at most 3 per frame)
//          (+ recolourable generics: impactRing swirl pillar sparkleTrail shardBurst healAura smokeRing muzzle)
// Colour overrides: opts.color = primary/energy colour (fire, sparks, glints), opts.color2 = secondary
// (smoke, dust, debris). Colours accept 0xRRGGBB, CSS strings or THREE.Color.
import * as THREE from 'three';

// ------------------------------------------------------------------------------------------ constants
const SYS_ADD = 0, SYS_ALPHA = 1, SYS_SOLID = 2;
export const SHAPE = { GLOW: 0, FLAME: 1, STAR: 2, FLASH: 3, SMOKE: 4, DUST: 5, DROP: 6, MIST: 7, BLOOD: 8 };
const GR_NONE = 0, GR_BOUNCE = 1, GR_DIE = 2, GR_SETTLE = 3;      // ground behaviour (billboards)
const CV_LIN = 0, CV_GROW = 1, CV_BELL = 2;                         // size-over-life curves
const FL_FLICKER = 1, FL_TWINKLE = 2, FL_FLUTTER = 4, FL_SETTLED = 8;
const M_CONE = 0, M_RING = 1, M_SWIRL = 2, M_COLUMN = 3;            // emission modes
const MODE_NAMES = { cone: M_CONE, ring: M_RING, swirl: M_SWIRL, column: M_COLUMN };
const G = 9.81;
const QUALITY_MUL = { low: 0.6, quest: 1, high: 1.45 };            // preset count multiplier per quality tier

/**
 * Particle types. size = world metres (billboard diameter / chunk edge), speed m/s, life s,
 * gravity = multiple of g (negative = buoyant), drag = 1/s toward the air velocity (wind × wind).
 * fadeIn / fadeOut = fractions of life; colorPow shapes the colour-over-life blend.
 */
const TYPE_DEFS = {
  spark: { sys: SYS_ADD, shape: SHAPE.GLOW, color: 0xffe6a8, colorEnd: 0xff5a14, size: [0.035, 0.065], sizeEnd: 0.45, life: [0.25, 0.6], speed: [4, 10], gravity: 1, drag: 0.6, stretch: 0.045, ground: GR_BOUNCE, fadeOut: 0.55, colorPow: 0.6, intensity: 1.6 },
  ember: { sys: SYS_ADD, shape: SHAPE.GLOW, color: 0xffb54a, colorEnd: 0xff2a00, size: [0.035, 0.07], sizeEnd: 0.35, life: [1.0, 2.2], speed: [1, 3.5], gravity: -0.05, drag: 1.4, wind: 1, stretch: 0.015, ground: GR_DIE, flags: FL_FLICKER, fadeOut: 0.6, up: true, spread: 0.45, intensity: 1.4 },
  fire: { sys: SYS_ADD, shape: SHAPE.FLAME, color: 0xffcf78, colorEnd: 0xc0300c, size: [0.3, 0.55], sizeEnd: 0.3, curve: CV_BELL, life: [0.35, 0.7], speed: [0.4, 1.4], gravity: -0.55, drag: 2.4, wind: 0.6, fadeIn: 0.06, fadeOut: 0.5, colorPow: 0.75, up: true, spread: 0.3, rotSpeed: 0.6, intensity: 1.0 },
  magic: { sys: SYS_ADD, shape: SHAPE.STAR, color: 0xd8bcff, colorEnd: 0x6f45ff, size: [0.08, 0.16], sizeEnd: 0.25, life: [0.5, 1.1], speed: [0.5, 2.5], gravity: 0, drag: 2.2, flags: FL_TWINKLE, fadeIn: 0.08, fadeOut: 0.5, rotSpeed: 2, intensity: 1.5 },
  frost: { sys: SYS_ADD, shape: SHAPE.STAR, color: 0xf2feff, colorEnd: 0x6cd2ff, size: [0.06, 0.13], sizeEnd: 0.3, life: [0.4, 1.0], speed: [0.5, 3], gravity: 0.12, drag: 2.0, flags: FL_TWINKLE, fadeOut: 0.5, rotSpeed: 1.5, intensity: 1.4 },
  flash: { sys: SYS_ADD, shape: SHAPE.FLASH, color: 0xfff1d8, colorEnd: 0xff8a3a, size: [1, 1], sizeEnd: 1.35, life: [0.2, 0.2], speed: [0, 0], gravity: 0, drag: 0, fadeIn: 0.06, fadeOut: 0.12, colorPow: 0.7, intensity: 1.3 },
  glow: { sys: SYS_ADD, shape: SHAPE.FLASH, color: 0xfff1d8, colorEnd: 0xffb070, size: [0.3, 0.6], sizeEnd: 1.2, life: [0.5, 1.0], speed: [0.2, 1], gravity: 0, drag: 1.5, wind: 0.3, alpha: 0.35, fadeIn: 0.2, fadeOut: 0.55, intensity: 1.0 },
  smoke: { sys: SYS_ALPHA, shape: SHAPE.SMOKE, color: 0x625c57, colorEnd: 0xa29c96, size: [0.5, 0.9], sizeEnd: 2.6, curve: CV_GROW, life: [1.6, 3.0], speed: [0.3, 1.0], gravity: -0.16, drag: 1.1, wind: 1, alpha: 0.62, fadeIn: 0.1, fadeOut: 0.45, ground: GR_SETTLE, up: true, spread: 0.35, rotSpeed: 0.4 },
  dust: { sys: SYS_ALPHA, shape: SHAPE.DUST, color: 0xa8916d, colorEnd: 0xc9b896, size: [0.35, 0.7], sizeEnd: 2.4, curve: CV_GROW, life: [0.9, 1.8], speed: [0.5, 2], gravity: 0.04, drag: 2.4, wind: 0.5, alpha: 0.5, fadeIn: 0.06, fadeOut: 0.35, ground: GR_SETTLE, rotSpeed: 0.3 },
  water: { sys: SYS_ALPHA, shape: SHAPE.DROP, color: 0xd2ecfa, colorEnd: 0xa6d2ee, size: [0.06, 0.12], sizeEnd: 0.7, life: [0.5, 1.1], speed: [2, 6], gravity: 1, drag: 0.25, stretch: 0.04, ground: GR_DIE, alpha: 0.9, fadeOut: 0.7 },
  // gore blood (G5, design gore.md 2.9): dark opaque droplets, die on the ground and report the landing (onSplat).
  // life <= 1.2 s so the blood token bucket (refill after 1.2 s) bounds the live count exactly
  blood: { sys: SYS_ALPHA, shape: SHAPE.BLOOD, color: 0x6a0707, colorEnd: 0x3a0404, size: [0.022, 0.042], sizeEnd: 0.9, life: [0.9, 1.2], speed: [1.5, 3.5], gravity: 1, drag: 0.35, stretch: 0.03, ground: GR_DIE, fadeOut: 0.85, splat: true },
  ichor: { sys: SYS_ALPHA, shape: SHAPE.BLOOD, color: 0x9aa02a, colorEnd: 0x4c5a10, size: [0.022, 0.042], sizeEnd: 0.9, life: [0.9, 1.2], speed: [1.5, 3.5], gravity: 1, drag: 0.35, stretch: 0.03, ground: GR_DIE, fadeOut: 0.85, splat: true },
  mist: { sys: SYS_ALPHA, shape: SHAPE.MIST, color: 0xeaf8ff, colorEnd: 0xcfeeff, size: [0.5, 0.9], sizeEnd: 2.2, curve: CV_GROW, life: [0.8, 1.5], speed: [0.2, 1.2], gravity: -0.02, drag: 2.2, wind: 0.6, alpha: 0.35, fadeIn: 0.15, fadeOut: 0.4, rotSpeed: 0.3 },
  chip: { sys: SYS_SOLID, color: 0x8d8780, size: [0.05, 0.11], life: [1.8, 3.0], speed: [3, 7], gravity: 1, drag: 0.1, bounce: 0.35, scale: [1, 0.75, 0.9] },
  clod: { sys: SYS_SOLID, color: 0x5e4330, size: [0.08, 0.17], life: [1.8, 3.0], speed: [3, 7], gravity: 1, drag: 0.1, bounce: 0.12, scale: [1, 0.85, 1] },
  splinter: { sys: SYS_SOLID, color: 0x9a6b3f, size: [0.035, 0.06], life: [1.8, 3.0], speed: [3, 7], gravity: 1, drag: 0.2, bounce: 0.3, scale: [0.4, 0.35, 3.6] },
  leaf: { sys: SYS_SOLID, color: 0x5d9a35, size: [0.07, 0.12], life: [2.5, 4.0], speed: [1.5, 4], gravity: 0.16, drag: 2.6, bounce: 0, scale: [1, 0.08, 0.7], flags: FL_FLUTTER },
  shard: { sys: SYS_SOLID, color: 0xcff2ff, size: [0.05, 0.11], life: [1.2, 2.2], speed: [3, 7], gravity: 1, drag: 0.15, bounce: 0.3, scale: [1, 0.12, 0.75], emissive: 0.35 },
};
const TYPE_NAMES = Object.keys(TYPE_DEFS);
const TYPE_ID = {};
const NT = TYPE_NAMES.length;
const T_FIN = new Float32Array(NT), T_FOUT = new Float32Array(NT), T_CURVE = new Uint8Array(NT), T_CPOW = new Float32Array(NT);
const T_SPLAT = new Uint8Array(NT);     // types that report their landing (particles.onSplat) and count as blood
TYPE_NAMES.forEach((name, id) => {
  const d = TYPE_DEFS[name];
  d.id = id; TYPE_ID[name] = id;
  T_SPLAT[id] = d.splat ? 1 : 0;
  T_FIN[id] = d.fadeIn ?? 0; T_FOUT[id] = d.fadeOut ?? 0.6; T_CURVE[id] = d.curve ?? CV_LIN; T_CPOW[id] = d.colorPow ?? 1;
  d.c0 = new THREE.Color(d.color).multiplyScalar(d.intensity ?? 1);
  d.c1 = new THREE.Color(d.colorEnd ?? d.color).multiplyScalar(d.intensity ?? 1);
});

// ------------------------------------------------------------------------------------------ shaders
const NOISE_GLSL = /* glsl */`
float hash12(vec2 p) { vec3 p3 = fract(vec3(p.xyx) * 0.1031); p3 += dot(p3, p3.yzx + 33.33); return fract((p3.x + p3.y) * p3.z); }
float vnoise(vec2 p) {
  vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash12(i), hash12(i + vec2(1.0, 0.0)), f.x), mix(hash12(i + vec2(0.0, 1.0)), hash12(i + vec2(1.0, 1.0)), f.x), f.y);
}`;

// Shared billboard vertex shader: camera-facing quad, optional rotation, optional velocity stretch (streaks),
// flash quads are pulled toward the camera so big glows do not clip into the ground.
const BILLBOARD_VS = /* glsl */`
#include <common>
#include <fog_pars_vertex>
attribute vec4 aPosSize;   // world xyz, size (m)
attribute vec4 aColor;     // linear rgb, alpha
attribute vec4 aVel;       // world velocity, stretch (s)
attribute vec4 aMisc;      // rotation, shape, seed, life t
varying vec4 vColor;
varying vec2 vUv;          // quad space -1..1 (rotates with the particle)
varying vec2 vView;        // view-aligned -1..1 (for "light from above")
varying vec3 vMisc;        // shape, seed, t
varying float vNear;       // 0 at the eye .. 1 from 0.7 m: fades smoke/dust that would fill the view (overdraw)
varying float vNearA;      // 0 at the eye .. 1 from 1 m: dims flames / flashes right in front of the eyes (comfort)
void main() {
  vColor = aColor;
  vUv = position.xy * 2.0;
  vMisc = aMisc.yzw;
  vec4 mvPosition = modelViewMatrix * vec4(aPosSize.xyz, 1.0);
  float size = aPosSize.w;
  vNear = smoothstep(0.2, 0.7, -mvPosition.z);
  vNearA = smoothstep(0.3, 1.0, -mvPosition.z);
  vec2 c = position.xy;
  float cr = cos(aMisc.x), sr = sin(aMisc.x);
  vec2 rc = vec2(cr * c.x - sr * c.y, sr * c.x + cr * c.y);
  vView = rc * 2.0;
  vec2 corner = rc * size;
  if (aVel.w > 0.0) {
    vec3 vv = mat3(modelViewMatrix) * aVel.xyz;
    float len = length(vv.xy);
    if (len > 0.01) {
      vec2 d = vv.xy / len;
      float L = min(len * aVel.w, 3.0);
      vec2 n = vec2(-d.y, d.x);
      corner = n * (c.x * size) + d * (c.y * (size + L) - L * 0.5);
      vView = vec2(0.0, c.y * 2.0);
    }
  }
  if (aMisc.y > 2.5 && aMisc.y < 3.5) {
    // pull big flashes toward the camera (less clipping by the ground) and shrink to keep the same angular size
    float dist = length(mvPosition.xyz);
    float pull = min(size * 0.5, max(dist - 0.4, 0.0));
    mvPosition.xyz += normalize(-mvPosition.xyz) * pull;
    corner *= (dist - pull) / max(dist, 1e-3);
  } else if (aMisc.y > 3.5) {
    // alpha-pool shapes (smoke/dust/drop/mist): cap the apparent size near the camera so a head inside a plume
    // does not get many full-view layers of overdraw (additive flames / flashes are dimmed near the eye instead)
    corner *= min(1.0, 0.6 * max(-mvPosition.z, 0.0) / max(size, 1e-3));
  }
  mvPosition.xy += corner;
  gl_Position = projectionMatrix * mvPosition;
  #include <fog_vertex>
}`;

const ADD_FS = /* glsl */`
uniform float uTime;
varying vec4 vColor;
varying vec2 vUv;
varying vec2 vView;
varying vec3 vMisc;
varying float vNearA;
void main() {
  vec2 p = vUv;
  float d2 = dot(p, p);
  if (d2 > 1.0) discard;
  float d = sqrt(d2);
  float shape = vMisc.x;
  vec3 col = vColor.rgb;
  float a;
  if (shape < 0.5) {                       // GLOW: hot core + soft halo (sparks, embers)
    float core = 1.0 - smoothstep(0.0, 0.5, d);
    float halo = (1.0 - d) * (1.0 - d);
    a = halo * 0.55 + core * core;
    col = mix(col, vec3(1.0, 0.97, 0.9) * max(max(col.r, col.g), col.b), core * core * 0.7);
  } else if (shape < 1.5) {                // FLAME: flickering teardrop, tip up in view space
    vec2 q = vView;
    q.x += sin(q.y * 4.5 + uTime * 11.0 + vMisc.y * 40.0) * 0.09 * (q.y + 1.0);
    float yc = q.y + 0.3;
    float wx = 1.0 + max(yc, 0.0) * 1.5;
    float dy = yc * (yc > 0.0 ? 0.77 : 1.43);
    float fd = length(vec2(q.x * wx, dy));
    a = smoothstep(1.0, 0.2, fd);
    col = mix(col * vec3(1.0, 0.58, 0.34), col, smoothstep(0.95, 0.3, fd));   // deeper orange/red rim
    float hot = smoothstep(0.65, 0.0, fd);
    col = mix(col, vec3(1.0, 0.92, 0.68) * 1.12, hot * hot * hot * (1.0 - vMisc.z * 0.85));
  } else if (shape < 2.5) {                // STAR: four-point glint (frost, magic)
    vec2 q = abs(p);
    float arms = max(exp(-q.x * 14.0) * (1.0 - q.y), exp(-q.y * 14.0) * (1.0 - q.x));
    float core = exp(-d2 * 12.0);
    a = arms * 0.85 + core;
    col = mix(col, vec3(1.0), core * 0.6);
  } else {                                 // FLASH: big soft glow (fake bloom)
    float core = exp(-d2 * 16.0);
    a = exp(-d2 * 4.5) * (1.0 - d) * 0.9 + core * 0.55;
    col = mix(col, vec3(1.0, 0.98, 0.92), core * 0.7);
  }
  // Premultiplied "partly additive" blend (One, OneMinusSrcAlpha): flames occlude part of what is behind them,
  // so a dense fireball converges to its own colour instead of saturating to white; glows/sparks stay additive.
  float occl = (shape > 0.5 && shape < 1.5) ? 0.82 : 0.0;
  a *= vColor.a;
  // flames and flashes (cast bursts, fire leaving the hand) are kept from blooming over the eyes; sparks, embers
  // and glints are small and stay as they are
  if ((shape > 0.5 && shape < 1.5) || shape > 2.5) a *= mix(0.15, 1.0, vNearA);
  gl_FragColor = vec4(col, 1.0);
  #include <colorspace_fragment>
  gl_FragColor = vec4(gl_FragColor.rgb * a, a * occl);
}`;

const ALPHA_FS = /* glsl */`
#include <common>
#include <fog_pars_fragment>
${NOISE_GLSL}
varying vec4 vColor;
varying vec2 vUv;
varying vec2 vView;
varying vec3 vMisc;
varying float vNear;
void main() {
  if (vNear * vColor.a < 0.02) discard;    // at the eye: skip the noise/lighting work entirely
  vec2 p = vUv;
  float d2 = dot(p, p);
  if (d2 > 1.0) discard;
  float d = sqrt(d2);
  float shape = vMisc.x, seed = vMisc.y, t = vMisc.z;
  vec3 col = vColor.rgb;
  float a;
  if (shape < 4.5) {                       // SMOKE: billowy noisy puff, lit from above
    float n1 = vnoise(p * 2.2 + seed * 17.0 + t * 1.4), n2 = vnoise(p * 4.6 - seed * 9.0 - t * 0.9);
    float n = n1 * 0.62 + n2 * 0.38;
    float dd = d + (n - 0.5) * 0.6;
    a = smoothstep(1.0, 0.25, dd);
    // fake volumetric shading: sphere normal in view space bent by the billow noise, half-lambert from above
    vec3 nrm = normalize(vec3(vView + vec2(n1 - 0.5, n2 - 0.5) * 1.1, max(0.25, sqrt(max(0.0, 1.0 - d2)))));
    float lit = dot(nrm, vec3(0.27, 0.84, 0.47)) * 0.5 + 0.5;
    col *= (0.46 + 0.74 * lit) * (0.86 + 0.28 * n);
  } else if (shape < 5.5) {                // DUST: soft grainy cloud
    float n = vnoise(p * 3.1 + seed * 13.0 + t * 1.1);
    a = smoothstep(1.0, 0.05, d + (n - 0.5) * 0.45) * 0.85;
    col *= 0.86 + 0.28 * clamp(vView.y * 0.5 + 0.5, 0.0, 1.0);
  } else if (shape < 6.5) {                // DROP: droplet with a highlight
    a = smoothstep(1.0, 0.5, d);
    col = mix(col, vec3(1.0), smoothstep(0.55, 0.0, length(p - vec2(-0.25, 0.3))) * 0.75);
  } else if (shape < 7.5) {                // MIST: very soft, slowly churning
    float n = vnoise(p * 1.9 + seed * 11.0 + t * 0.8);
    a = (1.0 - d) * (1.0 - d) * (0.6 + 0.7 * n);
  } else {                                 // BLOOD: dense dark droplet, thin bright rim light, small wet glint
    a = smoothstep(1.0, 0.72, d);
    col *= 0.8 + 0.45 * smoothstep(0.55, 1.0, d);
    col += vec3(0.55, 0.42, 0.4) * smoothstep(0.32, 0.0, length(p - vec2(-0.3, 0.35)));
  }
  a *= vNear;
  if (a * vColor.a < 0.02) discard;
  gl_FragColor = vec4(col, a * vColor.a);
  #include <colorspace_fragment>
  #include <fog_fragment>
}`;

// ------------------------------------------------------------------------------------------ pools
/** Camera-facing quad pool (one draw call). Struct-of-arrays, swap-remove. */
class BillboardPool {
  constructor(cap, material, renderOrder, name) {
    this.cap = cap;
    this.n = 0;
    const F = () => new Float32Array(cap);
    this.px = F(); this.py = F(); this.pz = F(); this.vx = F(); this.vy = F(); this.vz = F();
    this.age = F(); this.life = F(); this.size = F(); this.sizeEnd = F(); this.rot = F(); this.rotV = F();
    this.drag = F(); this.grav = F(); this.wind = F(); this.alpha = F(); this.seed = F(); this.stretch = F(); this.swirl = F();
    this.r0 = F(); this.g0 = F(); this.b0 = F(); this.r1 = F(); this.g1 = F(); this.b1 = F();
    this.type = new Uint8Array(cap); this.shape = new Uint8Array(cap); this.ground = new Uint8Array(cap); this.flags = new Uint8Array(cap);
    this._f = [this.px, this.py, this.pz, this.vx, this.vy, this.vz, this.age, this.life, this.size, this.sizeEnd, this.rot, this.rotV,
      this.drag, this.grav, this.wind, this.alpha, this.seed, this.stretch, this.swirl, this.r0, this.g0, this.b0, this.r1, this.g1, this.b1];
    this._b = [this.type, this.shape, this.ground, this.flags];
    const g = new THREE.InstancedBufferGeometry();
    g.setAttribute('position', new THREE.Float32BufferAttribute([-0.5, -0.5, 0, 0.5, -0.5, 0, 0.5, 0.5, 0, -0.5, 0.5, 0], 3));
    g.setIndex([0, 1, 2, 0, 2, 3]);
    const mk = () => new THREE.InstancedBufferAttribute(new Float32Array(cap * 4), 4).setUsage(THREE.DynamicDrawUsage);
    this.aPos = mk(); this.aCol = mk(); this.aVel = mk(); this.aMisc = mk();
    this._attrs = [this.aPos, this.aCol, this.aVel, this.aMisc];   // cached: no per-frame array literal in update()
    g.setAttribute('aPosSize', this.aPos); g.setAttribute('aColor', this.aCol);
    g.setAttribute('aVel', this.aVel); g.setAttribute('aMisc', this.aMisc);
    g.instanceCount = 0;
    this.geometry = g;
    this.mesh = new THREE.Mesh(g, material);
    this.mesh.name = name;
    this.mesh.frustumCulled = false;
    this.mesh.matrixAutoUpdate = false;
    this.mesh.renderOrder = renderOrder;
    this.mesh.visible = false;
    this.nBlood = 0;          // live particles of splat types (blood, ichor), counted in update()
    this.onSplat = null;      // (x, y, z, vx, vy, vz, size, typeId) => void, at most 3 calls per update
  }

  /** Index of a new particle (steals a random live one when full). */
  alloc() { return this.n < this.cap ? this.n++ : (Math.random() * this.n) | 0; }

  kill(i) {
    const l = --this.n;
    if (i === l) return;
    const f = this._f, b = this._b;
    for (let k = 0; k < f.length; k++) f[k][i] = f[k][l];
    for (let k = 0; k < b.length; k++) b[k][i] = b[k][l];
  }

  update(dt, wx, wz, terrain, wl) {
    const { px, py, pz, vx, vy, vz, age, life, size, sizeEnd, rot, rotV, drag, grav, wind, alpha, seed, stretch, swirl,
      r0, g0, b0, r1, g1, b1, type, shape, ground, flags } = this;
    const P = this.aPos.array, C = this.aCol.array, V = this.aVel.array, M = this.aMisc.array;
    const onSplat = this.onSplat;
    let i = 0, nb = 0, splats = 0;
    while (i < this.n) {
      const a = age[i] + dt;
      if (a >= life[i]) { this.kill(i); continue; }
      age[i] = a;
      let x = px[i], y = py[i], z = pz[i], ux = vx[i], uy = vy[i], uz = vz[i];
      if (dt > 0) {
        uy -= G * grav[i] * dt;
        let k = drag[i] * dt; if (k > 1) k = 1;
        const w = wind[i];
        ux += (wx * w - ux) * k; uy -= uy * k; uz += (wz * w - uz) * k;
        const sw = swirl[i];
        if (sw !== 0) { const an = sw * dt, c = Math.cos(an), s = Math.sin(an), t = ux * c - uz * s; uz = ux * s + uz * c; ux = t; }
        x += ux * dt; y += uy * dt; z += uz * dt;
        const gm = ground[i];
        if (gm !== GR_NONE && terrain) {
          let gy = terrain.heightAt(x, z);
          if (gy < wl) gy = wl;
          if (y < gy + 0.03) {
            if (gm === GR_DIE) {
              if (onSplat !== null && T_SPLAT[type[i]] === 1 && splats < 3 && y > wl) { splats++; onSplat(x, gy, z, ux, uy, uz, size[i], type[i]); }
              this.kill(i); continue;
            }
            y = gy + 0.03;
            if (gm === GR_BOUNCE) { if (uy < 0) uy = -uy * 0.32; ux *= 0.55; uz *= 0.55; }
            else { if (uy < 0) uy = 0; ux *= 0.9; uz *= 0.9; }
          }
        }
        px[i] = x; py[i] = y; pz[i] = z; vx[i] = ux; vy[i] = uy; vz[i] = uz;
        rot[i] += rotV[i] * dt;
      }
      // ---- appearance over life
      const ty = type[i], t = a / life[i];
      let s = size[i];
      const se = sizeEnd[i], cv = T_CURVE[ty];
      if (cv === CV_LIN) s *= 1 + (se - 1) * t;
      else if (cv === CV_GROW) { const u = 1 - t; s *= 1 + (se - 1) * (1 - u * u * u); }
      else s *= t < 0.2 ? 0.5 + 2.5 * t : 1 + (se - 1) * (t - 0.2) * 1.25;
      let al = alpha[i];
      const fin = T_FIN[ty], fout = T_FOUT[ty];
      if (t < fin) al *= t / fin;
      if (t > fout) al *= (1 - t) / (1 - fout);
      const fl = flags[i];
      if (fl & FL_FLICKER) al *= 0.6 + 0.4 * Math.sin(a * 29 + seed[i] * 60);
      if (fl & FL_TWINKLE) { const tw = Math.sin(a * 13 + seed[i] * 40); al *= 0.3 + 0.7 * tw * tw; }
      const cp = T_CPOW[ty], tc = cp === 1 ? t : Math.pow(t, cp);
      const j = i * 4;
      P[j] = x; P[j + 1] = y; P[j + 2] = z; P[j + 3] = s;
      C[j] = r0[i] + (r1[i] - r0[i]) * tc; C[j + 1] = g0[i] + (g1[i] - g0[i]) * tc; C[j + 2] = b0[i] + (b1[i] - b0[i]) * tc; C[j + 3] = al;
      V[j] = ux; V[j + 1] = uy; V[j + 2] = uz; V[j + 3] = stretch[i];
      M[j] = rot[i]; M[j + 1] = shape[i]; M[j + 2] = seed[i]; M[j + 3] = t;
      nb += T_SPLAT[ty];
      i++;
    }
    this.nBlood = nb;
    const n = this.n;
    this.geometry.instanceCount = n;
    this.mesh.visible = n > 0;
    if (n > 0) for (const attr of this._attrs) {
      attr.clearUpdateRanges(); attr.addUpdateRange(0, n * 4); attr.needsUpdate = true;
    }
  }
}

/** Lit instanced chunk pool (chips, clods, splinters, leaves, shards): one draw call. */
class SolidPool {
  constructor(cap, renderOrder) {
    this.cap = cap;
    this.n = 0;
    const F = () => new Float32Array(cap);
    this.px = F(); this.py = F(); this.pz = F(); this.vx = F(); this.vy = F(); this.vz = F(); this.age = F(); this.life = F();
    this.ax = F(); this.ay = F(); this.az = F(); this.ang = F(); this.angV = F();
    this.sx = F(); this.sy = F(); this.sz = F(); this.drag = F(); this.grav = F(); this.bounce = F(); this.seed = F();
    this.cr = F(); this.cg = F(); this.cb = F();
    this.flags = new Uint8Array(cap);
    this._f = [this.px, this.py, this.pz, this.vx, this.vy, this.vz, this.age, this.life, this.ax, this.ay, this.az, this.ang, this.angV,
      this.sx, this.sy, this.sz, this.drag, this.grav, this.bounce, this.seed, this.cr, this.cg, this.cb];
    // irregular chunk: a box with jittered corners (shared by every chunk; random scale/rotation adds variety)
    const geo = new THREE.BoxGeometry(1, 1, 1);
    const pos = geo.attributes.position;
    const jit = {};
    for (let k = 0; k < pos.count; k++) {
      const key = `${Math.sign(pos.getX(k))}${Math.sign(pos.getY(k))}${Math.sign(pos.getZ(k))}`;
      if (!jit[key]) jit[key] = [0.78 + Math.random() * 0.3, 0.78 + Math.random() * 0.3, 0.78 + Math.random() * 0.3];
      const j = jit[key];
      pos.setXYZ(k, pos.getX(k) * j[0], pos.getY(k) * j[1], pos.getZ(k) * j[2]);
    }
    geo.deleteAttribute('uv');
    this.material = new THREE.MeshLambertMaterial({ flatShading: true });
    this.mesh = new THREE.InstancedMesh(geo, this.material, cap);
    this.mesh.name = 'fx-chunks';
    this.mesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    this.mesh.setColorAt(0, new THREE.Color(1, 1, 1));            // create instanceColor once (program variant)
    this.mesh.instanceColor.setUsage(THREE.DynamicDrawUsage);
    this.mesh.frustumCulled = false;
    this.mesh.matrixAutoUpdate = false;
    this.mesh.renderOrder = renderOrder;
    this.mesh.count = 0;
    this.mesh.visible = false;
    this._colorDirty = false;
  }

  alloc() { return this.n < this.cap ? this.n++ : (Math.random() * this.n) | 0; }

  kill(i) {
    const l = --this.n;
    if (i === l) return;
    const f = this._f;
    for (let k = 0; k < f.length; k++) f[k][i] = f[k][l];
    this.flags[i] = this.flags[l];
    this._colorDirty = true;
  }

  update(dt, wx, wz, terrain, wl) {
    const { px, py, pz, vx, vy, vz, age, life, ax, ay, az, ang, angV, sx, sy, sz, drag, grav, bounce, seed, cr, cg, cb, flags } = this;
    const te = this.mesh.instanceMatrix.array, col = this.mesh.instanceColor.array;
    let i = 0;
    while (i < this.n) {
      const a = age[i] + dt;
      if (a >= life[i]) { this.kill(i); continue; }
      age[i] = a;
      let x = px[i], y = py[i], z = pz[i];
      let fl = flags[i];
      const t = a / life[i];
      const shrink = t > 0.72 ? (1 - t) / 0.28 : 1;
      const hx = sx[i] * shrink, hy = sy[i] * shrink, hz = sz[i] * shrink;
      if (dt > 0 && !(fl & FL_SETTLED)) {
        let ux = vx[i], uy = vy[i], uz = vz[i];
        uy -= G * grav[i] * dt;
        let k = drag[i] * dt; if (k > 1) k = 1;
        if (fl & FL_FLUTTER) {
          const sd = seed[i] * 30;
          ux += Math.sin(a * 5.3 + sd) * 2.4 * dt; uz += Math.cos(a * 4.1 + sd) * 2.4 * dt;
          ux += (wx * 0.6 - ux) * k; uy -= uy * k; uz += (wz * 0.6 - uz) * k;
        } else { ux -= ux * k; uy -= uy * k; uz -= uz * k; }
        x += ux * dt; y += uy * dt; z += uz * dt;
        ang[i] += angV[i] * dt;
        if (terrain) {
          const ht = terrain.heightAt(x, z);
          if (ht < wl && y < wl) { this.kill(i); continue; }      // sank into water
          const hm = Math.min(hx, hy, hz) * 0.45;
          if (y < ht + hm) {
            y = ht + hm;
            if (uy < 0) uy = -uy * bounce[i];
            ux *= 0.5; uz *= 0.5; angV[i] *= 0.5;
            if (uy < 0.8) { uy = 0; ux = 0; uz = 0; angV[i] = 0; fl |= FL_SETTLED; flags[i] = fl; }
          }
        }
        px[i] = x; py[i] = y; pz[i] = z; vx[i] = ux; vy[i] = uy; vz[i] = uz;
      }
      // compose matrix (axis-angle rotation × scale + translation), written straight into the instance buffer
      const h = ang[i] * 0.5, sn = Math.sin(h);
      const qx = ax[i] * sn, qy = ay[i] * sn, qz = az[i] * sn, qw = Math.cos(h);
      const x2 = qx + qx, y2 = qy + qy, z2 = qz + qz;
      const xx = qx * x2, xy = qx * y2, xz = qx * z2, yy = qy * y2, yz = qy * z2, zz = qz * z2, wx2 = qw * x2, wy2 = qw * y2, wz2 = qw * z2;
      const o = i * 16;
      te[o] = (1 - (yy + zz)) * hx; te[o + 1] = (xy + wz2) * hx; te[o + 2] = (xz - wy2) * hx; te[o + 3] = 0;
      te[o + 4] = (xy - wz2) * hy; te[o + 5] = (1 - (xx + zz)) * hy; te[o + 6] = (yz + wx2) * hy; te[o + 7] = 0;
      te[o + 8] = (xz + wy2) * hz; te[o + 9] = (yz - wx2) * hz; te[o + 10] = (1 - (xx + yy)) * hz; te[o + 11] = 0;
      te[o + 12] = x; te[o + 13] = y; te[o + 14] = z; te[o + 15] = 1;
      if (this._colorDirty) { const c = i * 3; col[c] = cr[i]; col[c + 1] = cg[i]; col[c + 2] = cb[i]; }
      i++;
    }
    const n = this.n, m = this.mesh;
    m.count = n;
    m.visible = n > 0;
    if (n > 0) {
      m.instanceMatrix.clearUpdateRanges(); m.instanceMatrix.addUpdateRange(0, n * 16); m.instanceMatrix.needsUpdate = true;
      if (this._colorDirty) { m.instanceColor.clearUpdateRanges(); m.instanceColor.addUpdateRange(0, n * 3); m.instanceColor.needsUpdate = true; }
    }
    this._colorDirty = false;
  }
}

// ------------------------------------------------------------------------------------------ spawn params
/** Reusable spawn description (zero allocations per burst). */
class SpawnParams {
  constructor() {
    this.dir = new THREE.Vector3(0, 1, 0);
    this.vel = new THREE.Vector3();
    this.c0 = new THREE.Color();
    this.c1 = new THREE.Color();
    this.def = null;
  }

  reset(def) {
    this.def = def;
    this.hasDir = !!def.up; this.dir.set(0, 1, 0); this.spread = def.spread ?? 1;
    this.spMin = def.speed[0]; this.spMax = def.speed[1];
    this.szMin = def.size[0]; this.szMax = def.size[1]; this.sizeEnd = def.sizeEnd ?? 1;
    this.lfMin = def.life[0]; this.lfMax = def.life[1];
    this.c0.copy(def.c0); this.c1.copy(def.c1); this.colorJitter = 0;
    this.alpha = def.alpha ?? 1; this.gravity = def.gravity ?? 0; this.drag = def.drag ?? 0; this.wind = def.wind ?? 0;
    this.stretch = def.stretch ?? 0; this.shape = def.shape ?? 0; this.ground = def.ground ?? GR_NONE; this.flags = def.flags ?? 0;
    this.rotSpeed = def.rotSpeed ?? 0; this.bounce = def.bounce ?? 0.3;
    this.radius = 0; this.vel.set(0, 0, 0);
    this.mode = M_CONE; this.ringR = 0; this.axMin = 0; this.axMax = 0; this.height = 0; this.swirlSign = 1;
    this.sclX = def.scale ? def.scale[0] : 1; this.sclY = def.scale ? def.scale[1] : 1; this.sclZ = def.scale ? def.scale[2] : 1;
    return this;
  }

  /** Recolour: c = primary, end colour derived (darker for additive fades, lighter for smoke/dust). */
  tint(color, endMul = null) {
    if (color === null || color === undefined) return this;
    setColor(this.c0, color);
    const d = this.def;
    if (d.sys !== SYS_SOLID) this.c0.multiplyScalar(d.intensity ?? 1);
    this.c1.copy(this.c0).multiplyScalar(endMul ?? (d.sys === SYS_ADD ? 0.45 : d.sys === SYS_ALPHA ? 1.25 : 1));
    if (d.sys === SYS_ALPHA) { const c = this.c1; c.r = Math.min(c.r, 1); c.g = Math.min(c.g, 1); c.b = Math.min(c.b, 1); }   // no HDR in alpha batch
    return this;
  }
}

/** Option ranges accept [a, b] or a plain number. */
const lo = (v) => (typeof v === 'number' ? v : +v[0] || 0);
const hi = (v) => (typeof v === 'number' ? v : +(v[1] ?? v[0]) || 0);

function setColor(out, c) {
  if (c && c.isColor) return out.copy(c);
  return out.set(c);
}

const _P = new SpawnParams();
const _b1 = new THREE.Vector3(), _b2 = new THREE.Vector3(), _d = new THREE.Vector3(), _p = new THREE.Vector3(), _ax = new THREE.Vector3();
const _gp = new THREE.Vector3();
const UPV = new THREE.Vector3(0, 1, 0);
const rnd = (a, b) => a + (b - a) * Math.random();

/** Orthonormal basis (b1, b2) perpendicular to unit vector n. */
function basis(n, b1, b2) {
  if (Math.abs(n.y) < 0.9) b1.set(0, 1, 0); else b1.set(1, 0, 0);
  b1.cross(n).normalize();
  b2.crossVectors(n, b1);
}

// ------------------------------------------------------------------------------------------ system
export class Particles {
  constructor(game) {
    this.game = game;
    this.capacity = 0;
    this.qMul = 1;
    this.time = 0;
    this._warned = new Set();
    this.lastUpdateMs = 0;
  }

  init(scene) {
    const g = this.game;
    const cap = Math.max(300, g.quality?.maxParticles ?? 1400);
    this.capacity = cap;
    this.qMul = QUALITY_MUL[g.qualityName] ?? 1;
    const capAdd = Math.floor(cap * 0.5), capAlpha = Math.floor(cap * 0.32), capSolid = cap - capAdd - capAlpha;
    this.uTime = { value: 0 };
    this.addMaterial = new THREE.ShaderMaterial({
      name: 'fx-particles-add',
      uniforms: { uTime: this.uTime },
      vertexShader: BILLBOARD_VS, fragmentShader: ADD_FS,
      blending: THREE.CustomBlending, blendEquation: THREE.AddEquation, blendSrc: THREE.OneFactor, blendDst: THREE.OneMinusSrcAlphaFactor,
      blendSrcAlpha: THREE.ZeroFactor, blendDstAlpha: THREE.OneFactor, transparent: true, depthWrite: false, depthTest: true, fog: false,
    });
    this.alphaMaterial = new THREE.ShaderMaterial({
      name: 'fx-particles-alpha',
      uniforms: THREE.UniformsUtils.merge([THREE.UniformsLib.fog]),
      vertexShader: BILLBOARD_VS, fragmentShader: ALPHA_FS,
      blending: THREE.NormalBlending, transparent: true, depthWrite: false, depthTest: true, fog: true,
    });
    this.add = new BillboardPool(capAdd, this.addMaterial, 13, 'fx-particles-add');
    this.alpha = new BillboardPool(capAlpha, this.alphaMaterial, 10, 'fx-particles-alpha');
    this.solid = new SolidPool(capSolid, 9);
    this.pools = [this.add, this.alpha];
    scene.add(this.alpha.mesh, this.add.mesh, this.solid.mesh);
  }

  /** Live particle counts. */
  stats() {
    const a = this.add?.n ?? 0, b = this.alpha?.n ?? 0, c = this.solid?.n ?? 0;
    return { add: a, alpha: b, solid: c, total: a + b + c, capacity: this.capacity };
  }

  get count() { return this.stats().total; }

  /** Live blood / ichor particles (types with splat: true). */
  get bloodCount() { return this.alpha ? this.alpha.nBlood : 0; }

  /** Remove every live particle of one billboard type (e.g. 'blood' on gore.clear). */
  clearType(type) {
    const def = TYPE_DEFS[type];
    if (!def || !this.add) return;
    const pool = def.sys === SYS_ADD ? this.add : def.sys === SYS_ALPHA ? this.alpha : null;
    if (!pool) return;
    for (let i = pool.n - 1; i >= 0; i--) if (pool.type[i] === def.id) pool.kill(i);
    pool.update(0, 0, 0, null, 0);
  }

  clear() {
    if (!this.add) return;
    this.add.n = 0; this.alpha.n = 0; this.solid.n = 0;
    this.add.update(0, 0, 0, null, 0); this.alpha.update(0, 0, 0, null, 0); this.solid.update(0, 0, 0, null, 0);
  }

  update(dt) {
    if (!this.add) return;
    const t0 = performance.now();
    this.time += dt;
    this.uTime.value = this.time;
    const g = this.game, w = g.worldFX?.wind;
    const wx = w ? w.x : 0, wz = w ? w.z : 0;
    const terrain = g.terrain || null, wl = terrain ? terrain.waterLevel : -1e9;
    this.add.update(dt, wx, wz, terrain, wl);
    this.alpha.onSplat = this.onSplat || null;      // gore blood landing hook (src/gore/blood.js)
    this.alpha.update(dt, wx, wz, terrain, wl);
    this.solid.update(dt, wx, wz, terrain, wl);
    this.lastUpdateMs = performance.now() - t0;
  }

  // ---------------------------------------------------------------------------------------- emit
  /** Contract emit: type name, world position, count, options (see header). */
  emit(type, pos, count = 1, opts = null) {
    const def = TYPE_DEFS[type];
    if (!def) { this._warn(`unknown particle type '${type}'`); return; }
    if (!this.add || !pos) return;
    const P = _P.reset(def);
    if (opts) {
      if (opts.dir) { P.dir.copy(opts.dir); if (P.dir.lengthSq() > 1e-8) { P.dir.normalize(); P.hasDir = true; } }
      if (opts.spread !== undefined) P.spread = opts.spread;
      if (opts.speed !== undefined && opts.speed !== null) { P.spMin = lo(opts.speed); P.spMax = hi(opts.speed); }
      if (opts.size !== undefined && opts.size !== null) { P.szMin = lo(opts.size); P.szMax = hi(opts.size); }
      if (opts.life !== undefined && opts.life !== null) { P.lfMin = Math.max(0.01, lo(opts.life)); P.lfMax = Math.max(0.01, hi(opts.life)); }
      if (opts.color !== undefined && opts.color !== null) P.tint(opts.color);
      if (opts.colorEnd !== undefined && opts.colorEnd !== null) { setColor(P.c1, opts.colorEnd); if (def.sys !== SYS_SOLID) P.c1.multiplyScalar(def.intensity ?? 1); }
      if (opts.gravity !== undefined) P.gravity = opts.gravity;
      if (opts.drag !== undefined) P.drag = opts.drag;
      if (opts.wind !== undefined) P.wind = opts.wind;
      if (opts.alpha !== undefined) P.alpha = opts.alpha;
      if (opts.radius !== undefined) P.radius = opts.radius;
      if (opts.vel) P.vel.copy(opts.vel);
      if (opts.stretch !== undefined) P.stretch = opts.stretch;
      if (opts.sizeEnd !== undefined) P.sizeEnd = opts.sizeEnd;
      if (opts.shape !== undefined) P.shape = typeof opts.shape === 'string' ? (SHAPE[opts.shape.toUpperCase()] ?? P.shape) : opts.shape;
      if (opts.mode !== undefined) P.mode = MODE_NAMES[opts.mode] ?? M_CONE;
      if (opts.ringRadius !== undefined) P.ringR = opts.ringRadius;
      if (opts.axial) { P.axMin = opts.axial[0]; P.axMax = opts.axial[1] ?? opts.axial[0]; }
      if (opts.height !== undefined) P.height = opts.height;
      if (opts.swirl !== undefined) P.swirlSign = opts.swirl;
    }
    this._spawn(pos, count);
  }

  /** Soft additive glow ("fake bloom"), used by vfx.flash. */
  flash(pos, color = 0xfff0d0, radius = 1, life = 0.2) {
    if (!this.add || !pos) return;
    const P = _P.reset(TYPE_DEFS.flash).tint(color, 0.55);
    P.szMin = P.szMax = radius * 2; P.lfMin = P.lfMax = life;
    P.alpha = Math.min(1, Math.max(0.45, 1.2 / Math.sqrt(Math.max(radius, 0.01))));   // huge flashes: same energy, less burn-out
    this._spawn(pos, 1);
  }

  _warn(msg) {
    if (this._warned.has(msg)) return;
    this._warned.add(msg);
    console.warn(`[particles] ${msg}`);
  }

  /** Spawn `count` particles described by _P at pos. */
  _spawn(pos, count) {
    const P = _P, def = P.def;
    let n = count | 0;
    if (Math.random() < count - n) n++;          // fractional counts round stochastically
    if (n <= 0) return;
    if (n > 600) n = 600;
    const pool = def.sys === SYS_ADD ? this.add : def.sys === SYS_ALPHA ? this.alpha : null;
    // emission frame
    const mode = P.mode;
    const axis = _ax.copy(P.hasDir ? P.dir : UPV);
    basis(axis, _b1, _b2);
    const cosMax = Math.cos(Math.min(1, Math.max(0, P.spread)) * Math.PI);
    for (let k = 0; k < n; k++) {
      // ---- position + direction
      let speed = rnd(P.spMin, P.spMax);
      _p.copy(pos);
      if (mode === M_CONE) {
        if (P.hasDir) {
          const cz = 1 - Math.random() * (1 - cosMax), sz = Math.sqrt(Math.max(0, 1 - cz * cz)), ph = Math.random() * 6.2832;
          _d.copy(axis).multiplyScalar(cz).addScaledVector(_b1, Math.cos(ph) * sz).addScaledVector(_b2, Math.sin(ph) * sz);
        } else {
          const z = Math.random() * 2 - 1, ph = Math.random() * 6.2832, r = Math.sqrt(1 - z * z);
          _d.set(r * Math.cos(ph), z, r * Math.sin(ph));
        }
        _d.multiplyScalar(speed);
      } else {
        const ph = Math.random() * 6.2832, c = Math.cos(ph), s = Math.sin(ph);
        const rr = mode === M_COLUMN ? P.ringR * Math.sqrt(Math.random()) : P.ringR * (0.85 + Math.random() * 0.3);
        _p.addScaledVector(_b1, c * rr).addScaledVector(_b2, s * rr);
        const ax = rnd(P.axMin, P.axMax);
        if (mode === M_RING) _d.copy(_b1).multiplyScalar(c * speed).addScaledVector(_b2, s * speed).addScaledVector(axis, ax);
        else if (mode === M_SWIRL) _d.copy(_b1).multiplyScalar(-s * speed * P.swirlSign).addScaledVector(_b2, c * speed * P.swirlSign).addScaledVector(axis, ax);
        else { _p.addScaledVector(axis, Math.random() * P.height); _d.copy(axis).multiplyScalar(speed); }
      }
      if (P.radius > 0) {
        const z = Math.random() * 2 - 1, ph = Math.random() * 6.2832, r = Math.sqrt(1 - z * z), rr = P.radius * Math.cbrt(Math.random());
        _p.x += r * Math.cos(ph) * rr; _p.y += z * rr; _p.z += r * Math.sin(ph) * rr;
      }
      _d.add(P.vel);
      const life = rnd(P.lfMin, P.lfMax), size = rnd(P.szMin, P.szMax);
      if (pool) {
        const i = pool.alloc();
        pool.px[i] = _p.x; pool.py[i] = _p.y; pool.pz[i] = _p.z;
        pool.vx[i] = _d.x; pool.vy[i] = _d.y; pool.vz[i] = _d.z;
        pool.age[i] = 0; pool.life[i] = life; pool.size[i] = size; pool.sizeEnd[i] = P.sizeEnd;
        pool.rot[i] = Math.random() * 6.2832; pool.rotV[i] = (Math.random() * 2 - 1) * P.rotSpeed;
        pool.drag[i] = P.drag; pool.grav[i] = P.gravity; pool.wind[i] = P.wind; pool.alpha[i] = P.alpha;
        pool.seed[i] = Math.random(); pool.stretch[i] = P.stretch;
        // swirl = rotation of the horizontal velocity about world Y (only meaningful for a near-vertical axis)
        pool.swirl[i] = mode === M_SWIRL && P.ringR > 0 && Math.abs(axis.y) > 0.7 ? speed / P.ringR * P.swirlSign * (axis.y < 0 ? 1 : -1) : 0;
        const j = P.colorJitter ? 1 + (Math.random() * 2 - 1) * P.colorJitter : 1;
        pool.r0[i] = P.c0.r * j; pool.g0[i] = P.c0.g * j; pool.b0[i] = P.c0.b * j;
        pool.r1[i] = P.c1.r * j; pool.g1[i] = P.c1.g * j; pool.b1[i] = P.c1.b * j;
        pool.type[i] = def.id; pool.shape[i] = P.shape; pool.ground[i] = P.ground; pool.flags[i] = P.flags;
        if (mode === M_SWIRL) pool.ground[i] = GR_NONE;
      } else {
        const sp = this.solid, i = sp.alloc();
        sp.px[i] = _p.x; sp.py[i] = _p.y; sp.pz[i] = _p.z;
        sp.vx[i] = _d.x; sp.vy[i] = _d.y; sp.vz[i] = _d.z;
        sp.age[i] = 0; sp.life[i] = life;
        const z = Math.random() * 2 - 1, ph = Math.random() * 6.2832, r = Math.sqrt(1 - z * z);
        sp.ax[i] = r * Math.cos(ph); sp.ay[i] = z; sp.az[i] = r * Math.sin(ph);
        sp.ang[i] = Math.random() * 6.2832; sp.angV[i] = (4 + Math.random() * 10) * (Math.random() < 0.5 ? -1 : 1);
        const v = 0.8 + Math.random() * 0.4;
        sp.sx[i] = size * P.sclX * v; sp.sy[i] = size * P.sclY * (0.8 + Math.random() * 0.4); sp.sz[i] = size * P.sclZ * v;
        sp.drag[i] = P.drag; sp.grav[i] = P.gravity; sp.bounce[i] = P.bounce; sp.seed[i] = Math.random();
        const j = 0.82 + Math.random() * 0.3;
        sp.cr[i] = P.c0.r * j; sp.cg[i] = P.c0.g * j; sp.cb[i] = P.c0.b * j;
        sp.flags[i] = P.flags & FL_FLUTTER;
        sp._colorDirty = true;
      }
    }
  }

  // ---------------------------------------------------------------------------------------- presets
  /**
   * Named composite effects. scale ~ effect radius / 4 (WorldFX convention); dir = main spray direction
   * (impact normal / up). opts: {color, color2, count} (count = extra multiplier).
   */
  burst(preset, pos, scale = 1, dir = null, opts = null) {
    if (!this.add || !pos) return;
    const fn = PRESETS[preset];
    if (!fn) { this._warn(`unknown burst preset '${preset}'`); return; }
    const s = Math.max(0.05, scale || 1);
    const ctx = _ctx;
    ctx.s = s; ctx.z = Math.sqrt(s);
    ctx.c = s * this.qMul * (opts?.count ?? 1);
    ctx.col = opts?.color ?? null; ctx.col2 = opts?.color2 ?? null;
    ctx.hasDir = !!dir && (dir.x !== 0 || dir.y !== 0 || dir.z !== 0);
    if (ctx.hasDir) ctx.dir.copy(dir).normalize(); else ctx.dir.set(0, 1, 0);
    // ground info for presets that react to the ground (dust rings, clods)
    const t = this.game.terrain;
    ctx.groundY = t ? Math.max(t.heightAt(pos.x, pos.z), t.waterLevel) : -1e9;
    ctx.water = t ? t.isWater(pos.x, pos.z) : false;
    ctx.pos.copy(pos);
    fn(this, ctx, pos);
  }

  /** Preset helper: reset _P for a type and set common fields. Returns _P. */
  _t(type) { return _P.reset(TYPE_DEFS[type]); }
}

const _ctx = { s: 1, z: 1, c: 1, col: null, col2: null, hasDir: false, dir: new THREE.Vector3(), groundY: 0, water: false, pos: new THREE.Vector3() };

/** Set direction of _P from the preset context (dir or default up). spread in [0,1] (1 = sphere). */
function aim(P, ctx, spread, sphereIfNoDir = false) {
  if (ctx.hasDir) { P.hasDir = true; P.dir.copy(ctx.dir); P.spread = spread; }
  else if (sphereIfNoDir) { P.hasDir = false; }
  else { P.hasDir = true; P.dir.set(0, 1, 0); P.spread = spread; }
  return P;
}
const range = (P, key, a, b) => { P[key + 'Min'] = a; P[key + 'Max'] = b; return P; };

/** Burst preset table. Each fn(particles, ctx, pos). Counts use ctx.c (scale × quality), sizes/speeds ctx.z. */
const PRESETS = {
  explosion(ps, c, pos) {
    const z = c.z;
    let P = ps._t('flash').tint(c.col ?? 0xffd49a, 0.5);
    P.szMin = P.szMax = 1.9 * z; P.lfMin = P.lfMax = 0.14; ps._spawn(pos, 1);
    P = ps._t('fire').tint(c.col); P.hasDir = false; P.radius = 0.35 * z; P.sizeEnd = 0.35;
    range(P, 'sz', 0.75 * z, 1.35 * z); range(P, 'sp', 1.5 * z, 5 * z); range(P, 'lf', 0.3, 0.58); P.gravity = -0.35; P.drag = 3.2;
    ps._spawn(pos, 10 * c.c);
    P = ps._t('fire').tint(c.col); P.hasDir = false; P.radius = 0.2 * z;
    range(P, 'sz', 0.35 * z, 0.6 * z); range(P, 'sp', 4 * z, 9 * z); range(P, 'lf', 0.25, 0.45); P.drag = 3.5;
    ps._spawn(pos, 8 * c.c);
    P = ps._t('spark').tint(c.col); P.hasDir = false; range(P, 'sp', 7 * z, 16 * z); range(P, 'lf', 0.35, 0.9); P.drag = 0.9;
    ps._spawn(pos, 26 * c.c);
    P = ps._t('ember').tint(c.col); aim(P, c, 0.5); range(P, 'sp', 2 * z, 7 * z); range(P, 'lf', 1.2, 2.6); P.radius = 0.3 * z;
    ps._spawn(pos, 14 * c.c);
    P = ps._t('smoke').tint(c.col2 ?? 0x57504a, 1.8); aim(P, c, 0.55); P.radius = 0.5 * z;
    if (c.col2 === undefined || c.col2 === null) P.c0.setHex(0x6e4630);   // fire-lit at birth, cools to grey
    range(P, 'sz', 0.9 * z, 1.5 * z); range(P, 'sp', 0.6 * z, 2.4 * z); range(P, 'lf', 2.0, 3.6); P.alpha = 0.68;
    ps._spawn(pos, 9 * c.c);
    if (pos.y - c.groundY < 1.6 * z + 0.5) {        // near the ground: dust ring + clods
      _gp.set(pos.x, c.groundY + 0.15, pos.z);
      P = ps._t(c.water ? 'mist' : 'dust').tint(c.col2); P.mode = M_RING; P.ringR = 0.5 * z; range(P, 'sp', 5 * z, 9 * z); range(P, 'ax', 0.2, 1.0);
      range(P, 'sz', 0.6 * z, 1.0 * z); range(P, 'lf', 0.9, 1.6); P.drag = 2.6;
      ps._spawn(_gp, 14 * c.c);
      if (c.water) { P = ps._t('water'); P.hasDir = true; P.spread = 0.3; range(P, 'sp', 5 * z, 10 * z); ps._spawn(_gp, 30 * c.c); }
      else { P = ps._t('clod'); P.hasDir = true; P.spread = 0.45; range(P, 'sp', 4 * z, 9 * z); P.radius = 0.4 * z; ps._spawn(_gp, 6 * c.c); }
    }
  },
  fireHit(ps, c, pos) {
    const z = c.z;
    let P = ps._t('flash').tint(c.col ?? 0xffc070, 0.5); P.szMin = P.szMax = 1.0 * z; P.lfMin = P.lfMax = 0.1; ps._spawn(pos, 1);
    P = ps._t('fire').tint(c.col); P.hasDir = false; P.radius = 0.15 * z; range(P, 'sz', 0.35 * z, 0.6 * z); range(P, 'sp', 0.8 * z, 2.5 * z); ps._spawn(pos, 6 * c.c);
    P = ps._t('spark').tint(c.col); aim(P, c, 0.6, true); range(P, 'sp', 3 * z, 8 * z); ps._spawn(pos, 10 * c.c);
    P = ps._t('ember').tint(c.col); ps._spawn(pos, 6 * c.c);
    P = ps._t('smoke').tint(c.col2); range(P, 'sz', 0.4 * z, 0.7 * z); P.alpha = 0.5; ps._spawn(pos, 2 * c.c);
  },
  iceHit(ps, c, pos) {
    const z = c.z;
    let P = ps._t('flash').tint(c.col ?? 0xbff0ff, 0.6); P.szMin = P.szMax = 1.1 * z; P.lfMin = P.lfMax = 0.12; ps._spawn(pos, 1);
    P = ps._t('frost').tint(c.col); P.hasDir = false; range(P, 'sp', 1 * z, 4.5 * z); P.radius = 0.2 * z; ps._spawn(pos, 14 * c.c);
    P = ps._t('mist').tint(c.col2); P.radius = 0.25 * z; range(P, 'sz', 0.5 * z, 0.9 * z); ps._spawn(pos, 5 * c.c);
    P = ps._t('shard').tint(c.col2 ?? 0xd6f6ff); aim(P, c, 0.6, true); range(P, 'sp', 3 * z, 7 * z); ps._spawn(pos, 7 * c.c);
    P = ps._t('spark').tint(c.col ?? 0xe8fbff, 0.6); P.hasDir = false; range(P, 'sp', 3 * z, 8 * z); range(P, 'lf', 0.15, 0.4); ps._spawn(pos, 6 * c.c);
  },
  shockHit(ps, c, pos) {
    const z = c.z;
    let P = ps._t('flash').tint(c.col ?? 0xd8c8ff, 0.5); P.szMin = P.szMax = 1.6 * z; P.lfMin = P.lfMax = 0.16; ps._spawn(pos, 1);
    P = ps._t('spark').tint(c.col ?? 0xf4eeff, 0.0); P.c1.setHex(0x8a6bff).multiplyScalar(1.6);
    P.hasDir = false; range(P, 'sz', 0.05, 0.09); range(P, 'sp', 7 * z, 17 * z); range(P, 'lf', 0.16, 0.5); P.stretch = 0.08; P.gravity = 0.3;
    ps._spawn(pos, 26 * c.c);
    P = ps._t('magic').tint(c.col ?? 0xcab8ff); P.hasDir = false; range(P, 'sz', 0.22 * z, 0.42 * z); range(P, 'sp', 0.5 * z, 2 * z);
    range(P, 'lf', 0.2, 0.45); ps._spawn(pos, 7 * c.c);
    P = ps._t('magic').tint(c.col ?? 0xe6dcff); P.shape = SHAPE.GLOW; P.flags = 0; P.hasDir = false; range(P, 'sz', 0.12 * z, 0.2 * z);
    range(P, 'sp', 3 * z, 6 * z); range(P, 'lf', 0.3, 0.6); P.drag = 3; ps._spawn(pos, 8 * c.c);
  },
  dustPuff(ps, c, pos) {
    const z = c.z;
    const P = ps._t('dust').tint(c.col2 ?? c.col); aim(P, c, 0.5); P.radius = 0.15 * z;
    range(P, 'sz', 0.3 * z, 0.6 * z); range(P, 'sp', 0.4 * z, 1.5 * z); range(P, 'lf', 0.8, 1.4); ps._spawn(pos, 7 * c.c);
  },
  dirtSpray(ps, c, pos) {
    const z = c.z;
    let P = ps._t('clod').tint(c.col2); aim(P, c, 0.45); range(P, 'sp', 4 * z, 9 * z); P.radius = 0.25 * z; ps._spawn(pos, 10 * c.c);
    P = ps._t('chip').tint(0x77706a); aim(P, c, 0.5); range(P, 'sp', 3 * z, 8 * z); ps._spawn(pos, 3 * c.c);
    P = ps._t('dust').tint(c.col2 ?? 0x8f7655); aim(P, c, 0.4); range(P, 'sp', 1 * z, 3.5 * z); range(P, 'sz', 0.5 * z, 0.9 * z); P.radius = 0.3 * z;
    ps._spawn(pos, 6 * c.c);
    P = ps._t('dust').tint(c.col2 ?? 0x9a8260); P.mode = M_RING; P.ringR = 0.3 * z; range(P, 'sp', 2 * z, 4 * z); range(P, 'ax', 0, 0.4);
    range(P, 'sz', 0.5 * z, 0.8 * z); ps._spawn(pos, 6 * c.c);
  },
  woodSplinters(ps, c, pos) {
    const z = c.z;
    let P = ps._t('splinter').tint(c.col2); aim(P, c, 0.6, true); range(P, 'sp', 3 * z, 8 * z); ps._spawn(pos, 10 * c.c);
    P = ps._t('chip').tint(c.col2 ?? 0x7a5532); aim(P, c, 0.6, true); range(P, 'sz', 0.03, 0.06); ps._spawn(pos, 4 * c.c);
    P = ps._t('dust').tint(0xb39a78); P.radius = 0.15 * z; range(P, 'sz', 0.25 * z, 0.5 * z); P.alpha = 0.4; ps._spawn(pos, 3 * c.c);
  },
  stoneChips(ps, c, pos) {
    const z = c.z;
    let P = ps._t('chip').tint(c.col2); aim(P, c, 0.6, true); range(P, 'sp', 3 * z, 8 * z); ps._spawn(pos, 10 * c.c);
    P = ps._t('dust').tint(c.col2 ? null : 0x9c968e); if (c.col2) P.tint(c.col2, 1.3); P.radius = 0.15 * z; range(P, 'sz', 0.3 * z, 0.6 * z); ps._spawn(pos, 4 * c.c);
    P = ps._t('spark').tint(c.col ?? 0xfff0d0); aim(P, c, 0.5, true); range(P, 'sp', 4, 9); range(P, 'lf', 0.1, 0.3); ps._spawn(pos, 3 * c.c);
  },
  glassShards(ps, c, pos) {
    const z = c.z;
    let P = ps._t('shard').tint(c.col2); aim(P, c, 0.7, true); range(P, 'sp', 3 * z, 8 * z); ps._spawn(pos, 10 * c.c);
    P = ps._t('frost').tint(c.col ?? 0xffffff, 0.7); P.hasDir = false; range(P, 'sp', 1 * z, 5 * z); P.gravity = 0.5; ps._spawn(pos, 10 * c.c);
  },
  splash(ps, c, pos) {
    const z = c.z;
    let P = ps._t('water').tint(c.col); aim(P, c, 0.3); range(P, 'sp', 3 * z, 7 * z); P.radius = 0.2 * z; ps._spawn(pos, 26 * c.c);
    P = ps._t('water').tint(c.col); P.mode = M_RING; P.ringR = 0.25 * z; range(P, 'sp', 1.5 * z, 3 * z); range(P, 'ax', 1.5 * z, 3 * z); ps._spawn(pos, 12 * c.c);
    P = ps._t('mist').tint(c.col2); P.radius = 0.3 * z; range(P, 'sz', 0.4 * z, 0.7 * z); P.alpha = 0.2; ps._spawn(pos, 5 * c.c);
  },
  smokePlume(ps, c, pos) {
    const z = c.z;
    const P = ps._t('smoke').tint(c.col2 ?? c.col ?? 0x58524e, 1.8); aim(P, c, 0.22); P.radius = 0.4 * z;
    range(P, 'sz', 0.8 * z, 1.4 * z); range(P, 'sp', 0.5 * z, 1.6 * z); range(P, 'lf', 2.5, 4.5); P.alpha = 0.6; ps._spawn(pos, 10 * c.c);
  },
  magicSparkle(ps, c, pos) {
    const z = c.z;
    let P = ps._t('magic').tint(c.col ?? 0xb08cff); P.hasDir = false; range(P, 'sp', 0.6 * z, 3 * z); P.radius = 0.2 * z; ps._spawn(pos, 14 * c.c);
    P = ps._t('magic').tint(c.col2 ?? 0xff8ce6); P.hasDir = false; range(P, 'sp', 0.6 * z, 3 * z); P.radius = 0.2 * z; ps._spawn(pos, 6 * c.c);
    P = ps._t('magic').tint(c.col ?? 0xc8a8ff); P.shape = SHAPE.GLOW; P.flags = 0; P.hasDir = false; range(P, 'sz', 0.06, 0.1);
    range(P, 'sp', 2 * z, 5 * z); P.stretch = 0.03; ps._spawn(pos, 8 * c.c);
  },
  emberShower(ps, c, pos) {
    const z = c.z;
    let P = ps._t('ember').tint(c.col); aim(P, c, 0.5); range(P, 'sp', 2 * z, 7 * z); P.radius = 0.25 * z; ps._spawn(pos, 30 * c.c);
    P = ps._t('spark').tint(c.col); aim(P, c, 0.6); range(P, 'sp', 3 * z, 8 * z); ps._spawn(pos, 10 * c.c);
  },
  leafBurst(ps, c, pos) {
    const z = c.z;
    let P = ps._t('leaf').tint(c.col2 ?? 0x5d9a35); aim(P, c, 0.85); range(P, 'sp', 1.5 * z, 4 * z); P.radius = 0.3 * z; ps._spawn(pos, 8 * c.c);
    P = ps._t('leaf').tint(c.col ?? 0x88b83e); aim(P, c, 0.85); range(P, 'sp', 1.5 * z, 4 * z); P.radius = 0.3 * z; ps._spawn(pos, 6 * c.c);
  },
  bloodless(ps, c, pos) {
    const z = c.z;
    let P = ps._t('flash').tint(c.col ?? 0xfff4d0, 0.6); P.szMin = P.szMax = 0.55 * z; P.lfMin = P.lfMax = 0.09; ps._spawn(pos, 1);
    P = ps._t('frost').tint(c.col ?? 0xfff6dc, 0.7); P.flags = 0; range(P, 'sz', 0.3 * z, 0.4 * z); range(P, 'lf', 0.12, 0.18); range(P, 'sp', 0, 0); ps._spawn(pos, 1);
    P = ps._t('spark').tint(c.col ?? 0xfff2c0); aim(P, c, 0.55, true); range(P, 'sp', 3 * z, 7 * z); range(P, 'lf', 0.12, 0.32); ps._spawn(pos, 8 * c.c);
    P = ps._t('dust').tint(c.col2 ?? 0xcfc6b8); range(P, 'sz', 0.2 * z, 0.35 * z); P.alpha = 0.35; ps._spawn(pos, 2 * c.c);
  },
  // ---- gore blood (G5; game.gore.bleedAt is the budgeted path, these are the plain presets for content authors)
  bloodBurst(ps, c, pos) {
    const z = c.z;
    const P = ps._t('blood').tint(c.col ?? 0x6a0707, 0.55); aim(P, c, 0.28, true); range(P, 'sp', 1.5 * z, 3.5 * z); ps._spawn(pos, 11 * c.c);
  },
  bloodSpray(ps, c, pos) {
    const z = c.z;
    const P = ps._t('blood').tint(c.col ?? 0x6a0707, 0.55); aim(P, c, 0.055, true); range(P, 'sp', 3 * z, 4.5 * z); ps._spawn(pos, 6.5 * c.c);
  },
  bloodDrip(ps, c, pos) {
    const P = ps._t('blood').tint(c.col ?? 0x5a0606, 0.6); P.hasDir = true; P.dir.set(0, -1, 0); P.spread = 0.05; range(P, 'sp', 0, 0.1); ps._spawn(pos, 1);
  },
  bloodMist(ps, c, pos) {
    const z = c.z;
    const P = ps._t('mist').tint(c.col ?? 0x5a0808, 0.9); aim(P, c, 0.4, true); range(P, 'sz', 0.1 * z, 0.14 * z); range(P, 'lf', 0.3, 0.4);
    range(P, 'sp', 0.4, 1.2); P.alpha = 0.32; P.sizeEnd = 1.8; ps._spawn(pos, 4 * c.c);
  },
  ichorBurst(ps, c, pos) {
    const z = c.z;
    const P = ps._t('ichor').tint(c.col ?? 0x9aa02a, 0.5); aim(P, c, 0.28, true); range(P, 'sp', 1.5 * z, 3.5 * z); ps._spawn(pos, 11 * c.c);
  },
  // ---- generic, recolourable presets for content authors
  impactRing(ps, c, pos) {
    const z = c.z;
    let P = ps._t('dust').tint(c.col2); P.hasDir = true; P.dir.copy(c.dir); P.mode = M_RING; P.ringR = 0.3 * z;
    range(P, 'sp', 4 * z, 7 * z); range(P, 'ax', 0, 0.5); range(P, 'sz', 0.4 * z, 0.75 * z); P.drag = 3; ps._spawn(pos, 16 * c.c);
    P = ps._t('spark').tint(c.col ?? 0xfff0c8); P.hasDir = true; P.dir.copy(c.dir); P.mode = M_RING; P.ringR = 0.25 * z;
    range(P, 'sp', 5 * z, 9 * z); range(P, 'ax', 0.5, 2); P.gravity = 0.4; range(P, 'lf', 0.2, 0.45); ps._spawn(pos, 12 * c.c);
    P = ps._t('flash').tint(c.col ?? 0xfff0d8, 0.6); P.szMin = P.szMax = 1.2 * z; P.lfMin = P.lfMax = 0.12; ps._spawn(pos, 1);
  },
  swirl(ps, c, pos) {
    const z = c.z;
    let P = ps._t('magic').tint(c.col); P.hasDir = true; P.dir.copy(c.dir); P.mode = M_SWIRL; P.ringR = 0.6 * z;
    range(P, 'sp', 1.6 * z, 2.6 * z); range(P, 'ax', 0.8 * z, 2.4 * z); P.drag = 0; range(P, 'lf', 0.8, 1.4); range(P, 'sz', 0.1 * z, 0.2 * z);
    ps._spawn(pos, 22 * c.c);
    P = ps._t('glow').tint(c.col ?? 0xc8a8ff, 0.5); P.hasDir = true; P.dir.copy(c.dir); P.mode = M_SWIRL; P.ringR = 0.55 * z;
    range(P, 'sp', 1.6 * z, 2.4 * z); range(P, 'ax', 0.6 * z, 1.8 * z); range(P, 'sz', 0.35 * z, 0.6 * z); range(P, 'lf', 0.6, 1.1); P.drag = 0;
    ps._spawn(pos, 7 * c.c);
    P = ps._t('magic').tint(c.col2 ?? c.col); P.shape = SHAPE.GLOW; P.flags = 0; P.hasDir = true; P.dir.copy(c.dir); P.mode = M_SWIRL;
    P.ringR = 0.45 * z; range(P, 'sp', 2 * z, 3 * z); range(P, 'ax', 1 * z, 2 * z); P.drag = 0; range(P, 'sz', 0.05, 0.09); P.stretch = 0.05;
    ps._spawn(pos, 10 * c.c);
  },
  pillar(ps, c, pos) {
    const z = c.z;
    let P = ps._t('magic').tint(c.col ?? 0xffe9a8); P.shape = SHAPE.GLOW; P.flags = 0; P.hasDir = true; P.dir.copy(c.dir); P.mode = M_COLUMN;
    P.ringR = 0.45 * z; P.height = 0.4 * z; range(P, 'sp', 3 * z, 7 * z); P.drag = 0.4; P.stretch = 0.06; range(P, 'sz', 0.06, 0.12); range(P, 'lf', 0.6, 1.1);
    ps._spawn(pos, 28 * c.c);
    P = ps._t('magic').tint(c.col2 ?? c.col ?? 0xffe9a8); P.hasDir = true; P.dir.copy(c.dir); P.mode = M_COLUMN; P.ringR = 0.6 * z; P.height = 2 * z;
    range(P, 'sp', 0.5, 1.5); ps._spawn(pos, 10 * c.c);
    P = ps._t('flash').tint(c.col ?? 0xffe9a8, 0.6); P.szMin = P.szMax = 1.6 * z; P.lfMin = P.lfMax = 0.3; ps._spawn(pos, 1);
    P = ps._t('glow').tint(c.col ?? 0xffe9a8, 0.5); P.hasDir = true; P.dir.copy(c.dir); P.mode = M_COLUMN; P.ringR = 0.12 * z; P.height = 3 * z;
    range(P, 'sp', 0.6 * z, 2 * z); range(P, 'sz', 0.6 * z, 1.0 * z); range(P, 'lf', 0.45, 0.85); P.sizeEnd = 0.6; P.drag = 0.5; P.alpha = 0.28;
    ps._spawn(pos, 20 * c.c);
  },
  sparkleTrail(ps, c, pos) {
    let P = ps._t('magic').tint(c.col ?? 0xfff0ff); P.hasDir = false; range(P, 'sz', 0.04 * c.z, 0.08 * c.z); range(P, 'sp', 0, 0.4); range(P, 'lf', 0.3, 0.6);
    P.radius = 0.05; ps._spawn(pos, 3 * c.c);
    P = ps._t('spark').tint(c.col2 ?? c.col ?? 0xfff0ff); P.hasDir = false; range(P, 'sp', 0.2, 0.8); range(P, 'lf', 0.2, 0.4); P.gravity = 0.1; P.stretch = 0;
    ps._spawn(pos, 1 * c.c);
  },
  shardBurst(ps, c, pos) {
    const z = c.z;
    let P = ps._t('shard').tint(c.col ?? 0xbfe6ff); aim(P, c, 0.7, true); range(P, 'sp', 3 * z, 8 * z); range(P, 'sz', 0.06 * z, 0.13 * z); ps._spawn(pos, 12 * c.c);
    P = ps._t('frost').tint(c.col ?? 0xdff4ff, 0.6); P.hasDir = false; range(P, 'sp', 1 * z, 5 * z); P.radius = 0.15 * z; ps._spawn(pos, 10 * c.c);
    P = ps._t('mist').tint(c.col2 ?? c.col); P.radius = 0.2 * z; range(P, 'sz', 0.4 * z, 0.8 * z); P.alpha = 0.25; ps._spawn(pos, 3 * c.c);
  },
  healAura(ps, c, pos) {
    const z = c.z;
    let P = ps._t('magic').tint(c.col ?? 0x9dffb5); P.shape = SHAPE.GLOW; P.flags = FL_TWINKLE; P.hasDir = true; P.dir.copy(c.dir); P.mode = M_RING;
    P.ringR = 0.5 * z; range(P, 'sp', 0, 0.25); range(P, 'ax', 0.6, 1.6); P.drag = 0.5; range(P, 'sz', 0.06, 0.11); range(P, 'lf', 0.9, 1.6); P.stretch = 0.04;
    ps._spawn(pos, 18 * c.c);
    P = ps._t('magic').tint(c.col2 ?? 0xe8ffb0); P.hasDir = true; P.dir.copy(c.dir); P.mode = M_COLUMN; P.ringR = 0.4 * z; P.height = 1.2 * z;
    range(P, 'sp', 0.3, 0.9); range(P, 'lf', 0.8, 1.4); ps._spawn(pos, 6 * c.c);
    P = ps._t('mist').tint(c.col ?? 0xc8ffd8); P.radius = 0.3 * z; P.alpha = 0.18; range(P, 'sz', 0.5 * z, 0.8 * z); ps._spawn(pos, 2 * c.c);
    P = ps._t('glow').tint(c.col ?? 0x9dffb5, 0.5); P.hasDir = true; P.dir.copy(c.dir); P.mode = M_RING; P.ringR = 0.45 * z;
    range(P, 'sp', 0, 0.2); range(P, 'ax', 0.4, 1.0); range(P, 'sz', 0.35 * z, 0.6 * z); range(P, 'lf', 0.7, 1.2); P.drag = 1;
    ps._spawn(pos, 8 * c.c);
  },
  smokeRing(ps, c, pos) {
    const z = c.z;
    const P = ps._t('smoke').tint(c.col2 ?? c.col ?? 0x8a8078, 1.25); P.hasDir = true; P.dir.copy(c.dir); P.mode = M_RING; P.ringR = 0.5 * z;
    range(P, 'sp', 3 * z, 6 * z); range(P, 'ax', 0.2, 0.6); P.drag = 2.2; range(P, 'sz', 0.6 * z, 1.0 * z); P.sizeEnd = 2.4; range(P, 'lf', 1.2, 2.2);
    P.ground = GR_SETTLE; P.alpha = 0.55; ps._spawn(pos, 14 * c.c);
  },
  muzzle(ps, c, pos) {
    const z = c.z;
    let P = ps._t('flash').tint(c.col ?? 0xffd890, 0.5); P.szMin = P.szMax = 0.6 * z; P.lfMin = P.lfMax = 0.06; ps._spawn(pos, 1);
    P = ps._t('fire').tint(c.col); aim(P, c, 0.08, true); range(P, 'sp', 4 * z, 8 * z); range(P, 'sz', 0.15 * z, 0.3 * z); range(P, 'lf', 0.06, 0.12); P.drag = 6; ps._spawn(pos, 3 * c.c);
    P = ps._t('spark').tint(c.col); aim(P, c, 0.15, true); range(P, 'sp', 8 * z, 16 * z); range(P, 'lf', 0.1, 0.25); ps._spawn(pos, 6 * c.c);
    P = ps._t('smoke').tint(c.col2 ?? 0x9a9590, 1.2); aim(P, c, 0.2, true); range(P, 'sz', 0.15 * z, 0.3 * z); range(P, 'sp', 0.5, 1.5); range(P, 'lf', 0.8, 1.4); P.alpha = 0.4;
    ps._spawn(pos, 2 * c.c);
  },
};

export const PARTICLE_TYPES = TYPE_NAMES;
export const BURST_PRESETS = Object.keys(PRESETS);
