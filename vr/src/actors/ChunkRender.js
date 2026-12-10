// Rendering of every actor chunk with TWO BatchedMeshes (one draw call each per eye):
//   layer 0 "stone": lit sculpted chunks (Lambert + object-space procedural material: stone strata/speckle/cracks,
//            wood grain, worn metal, glossy chitin, obsidian, fluted carved stone, straw, crystal; moss on up-facing
//            surfaces, frost / char / hit-flash state, emissive cracks driven by a per-instance glow colour, sky rim
//            sheen and a cheap sun glint so the chunks read as real carved material instead of flat low-poly).
//   layer 1 "glow":  unlit emissive chunks: eyes / cores (mode 0: solid glowing stones, partly covering what is
//            behind them so pale tints keep their hue), soft halos (mode 1) and living flames (mode 2, vertex-animated
//            teardrops), both purely additive. One premultiplied blend (src + dst * (1 - a)) serves all three.
// Instances are pre-created hidden (setColorAt on all, so no program variant appears mid-game) and handed out from
// a free list; geometries come from the shared ChunkLibrary and are added to a batch the first time they are used.
//
// Stone instance colour: rgb = tint, a = mat(0..7) + 8*mossQ(0..3) + 32*frostQ(0..7) + 256*charQ(0..7)
//                        + 2048*wetBurn(0 dry | 1 wet | 2 burning) + flash(0..0.95)
// Stone instance data  : rgb = crack glow colour (x intensity), a = per-chunk random seed 0..1   (uActorData texture)
// Glow instance colour : rgb = emission colour (x intensity), a = mode(0|1|2) + phase(0..0.95)
import * as THREE from 'three';

export const MAT = { STONE: 0, WOOD: 1, METAL: 2, CHITIN: 3, OBSIDIAN: 4, CARVED: 5, STRAW: 6, CRYSTAL: 7 };
export const GLOW = { CORE: 0, HALO: 1, FLAME: 2 };

const _c4 = new THREE.Vector4();

const VERT_PARS = /* glsl */`
varying vec3 vALocal;
varying vec3 vASculpt;
varying float vAUp;
flat varying vec4 vAState;
flat varying float vAFlash;
flat varying float vAWet;
flat varying vec4 vAGlow;
uniform highp sampler2D uActorData;
`;
const VERT_COLOR = /* glsl */`
vASculpt = vec3(1.0, 0.5, 0.0);
#ifdef USE_COLOR
  vASculpt = color;
#endif
#ifdef USE_BATCHING_COLOR
{
  float bi = getIndirectIndex(gl_DrawID);
  vec4 bc = getBatchingColor(bi);
  vColor = vec4(bc.rgb, 1.0);
  float pa = bc.a + 0.0005;
  float pk = floor(pa);
  vAFlash = clamp(pa - pk - 0.0005, 0.0, 1.0);
  vAWet = floor(pk / 2048.0); pk -= vAWet * 2048.0;
  float charQ = floor(pk / 256.0); pk -= charQ * 256.0;
  float frostQ = floor(pk / 32.0); pk -= frostQ * 32.0;
  float mossQ = floor(pk / 8.0); pk -= mossQ * 8.0;
  vAState = vec4(pk, mossQ / 3.0, frostQ / 7.0, charQ / 7.0);
  int ds = textureSize(uActorData, 0).x; int dj = int(bi);
  vAGlow = texelFetch(uActorData, ivec2(dj % ds, dj / ds), 0);
}
#else
  vAState = vec4(0.0); vAFlash = 0.0; vAWet = 0.0; vAGlow = vec4(0.0);
#endif
`;
const VERT_BEGIN = /* glsl */`
vALocal = position;
#ifdef USE_BATCHING
  vAUp = normalize(mat3(batchingMatrix) * normal).y;
#else
  vAUp = normal.y;
#endif
`;
const FRAG_PARS = /* glsl */`
uniform float uATime;
uniform vec3 uASky;
varying vec3 vALocal;
varying vec3 vASculpt;
varying float vAUp;
flat varying vec4 vAState;
flat varying float vAFlash;
flat varying float vAWet;
flat varying vec4 vAGlow;
float aCrack = 0.0; float aGloss = 0.0; float aOcc = 1.0; float aBurn = 0.0;
float aHash(vec3 p) {
  p = fract(p * 0.3183099 + vec3(0.71, 0.113, 0.419));
  p *= 17.0;
  return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}
float aNoise(vec3 x) {
  vec3 i = floor(x); vec3 f = fract(x); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(mix(aHash(i), aHash(i + vec3(1.0, 0.0, 0.0)), f.x), mix(aHash(i + vec3(0.0, 1.0, 0.0)), aHash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
             mix(mix(aHash(i + vec3(0.0, 0.0, 1.0)), aHash(i + vec3(1.0, 0.0, 1.0)), f.x), mix(aHash(i + vec3(0.0, 1.0, 1.0)), aHash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);
}
`;
const FRAG_COLOR = /* glsl */`
{
  vec3 lp = vALocal;
  float sd = vAGlow.a;
  float matId = vAState.x;
  vec3 base = diffuseColor.rgb;
  float occ = vASculpt.x, vary = vASculpt.y, wear = vASculpt.z;
  float n1 = aNoise(lp * 3.3 + sd * 17.0);
  float cn = aNoise(lp * 7.5 + vec3(3.7, 1.1, 8.3) + sd * 31.0);
  float crack = 1.0 - smoothstep(0.005, 0.034, abs(cn - 0.5));
  float shade = 1.0; float gloss = 0.06; float mossK = 1.0;
  if (matId < 0.5) {                                        // stone: blotches, thin strata, speckle, dark fissures
    float strata = sin((lp.y + 0.10 * n1) * 52.0);
    shade = 0.90 + 0.34 * n1 + 0.045 * strata;
    float sp = aHash(floor(lp * 80.0));
    shade *= 1.0 + 0.13 * step(0.9, sp) - 0.13 * step(sp, 0.08);
    base *= mix(vec3(0.90, 0.95, 1.04), vec3(1.08, 1.02, 0.92), vary);
    shade *= 1.0 - 0.5 * crack;
  } else if (matId < 1.5) {                                 // wood: grain along local Y, rings, weathering
    float warp = aNoise(vec3(lp.xz * 3.0, lp.y * 0.7) + sd * 9.0) * 5.0;
    float grain = sin((lp.x * 1.3 + lp.z) * 70.0 + warp + lp.y * 3.0);
    float fib = aNoise(vec3(lp.x * 46.0, lp.y * 3.0, lp.z * 46.0));
    shade = 0.80 + 0.10 * grain + 0.22 * (fib - 0.5) + 0.16 * (n1 - 0.5);
    base *= mix(vec3(0.86, 0.84, 0.82), vec3(1.10, 1.02, 0.90), vary);
    shade *= 1.0 - 0.35 * crack * step(0.5, n1);
    mossK = 0.6; crack *= 0.4;
  } else if (matId < 2.5) {                                 // worn metal: scratches, rust in the cavities
    float scr = aNoise(vec3(lp.x * 60.0, lp.y * 6.0, lp.z * 60.0));
    shade = 0.86 + 0.16 * (scr - 0.5) + 0.12 * (n1 - 0.5);
    float rust = smoothstep(0.52, 0.8, n1 + (1.0 - occ) * 0.9);
    rust *= 1.0 - smoothstep(0.26, 0.38, dot(base, vec3(0.3, 0.55, 0.15)));   // bright (polished / gilded) plate stays clean
    base = mix(base, vec3(0.30, 0.13, 0.05), rust * 0.75);
    gloss = 0.55 * (1.0 - rust); mossK = 0.3; crack *= 0.25;
  } else if (matId < 3.5) {                                 // chitin: glossy shell with fine ridges
    float ridge = sin(lp.z * 95.0 + n1 * 4.0);
    shade = 0.84 + 0.07 * ridge + 0.2 * (n1 - 0.5);
    base *= mix(vec3(0.85, 0.9, 1.1), vec3(1.15, 0.95, 0.85), vary);
    gloss = 0.8; mossK = 0.0; crack *= 0.3;
  } else if (matId < 4.5) {                                 // obsidian / charred core
    shade = 0.75 + 0.5 * pow(n1, 2.0);
    gloss = 0.7; mossK = 0.0;
  } else if (matId < 5.5) {                                 // carved stone: vertical flutes (robes, pillars)
    float fl = sin(atan(lp.x, lp.z) * 13.0 + n1 * 1.6 + lp.y * 1.2);
    shade = 0.80 + 0.14 * fl + 0.2 * (n1 - 0.5);
    float sp2 = aHash(floor(lp * 70.0));
    shade *= 1.0 + 0.08 * step(0.9, sp2) - 0.08 * step(sp2, 0.08);
    shade *= 1.0 - 0.35 * crack;
  } else if (matId < 6.5) {                                 // straw / rope: fibrous streaks
    float st = aNoise(vec3(lp.x * 70.0, lp.y * 4.0, lp.z * 70.0));
    shade = 0.70 + 0.5 * st;
    base *= mix(vec3(0.9, 0.85, 0.7), vec3(1.1, 1.05, 0.9), aNoise(lp * 9.0));
    mossK = 0.0; crack = 0.0;
  } else {                                                  // crystal: bright facets
    shade = 0.8 + 0.6 * pow(n1, 3.0);
    gloss = 0.9; mossK = 0.0;
  }
  shade *= occ;
  base = mix(base, base * 1.32 + 0.035, wear * (0.35 + 0.3 * n1));          // worn, lighter edges
  // moss / lichen creeping over up-facing surfaces
  float moss = vAState.y * mossK;
  if (moss > 0.0) {
    float m = moss * smoothstep(0.30, 0.75, vAUp * 0.75 + 0.55 * (n1 - 0.4) + 0.3 * vary);
    vec3 mc = mix(vec3(0.13, 0.25, 0.07), vec3(0.34, 0.42, 0.12), aNoise(lp * 21.0));
    base = mix(base, mc, m * 0.92);
    gloss *= 1.0 - m; crack *= 1.0 - m;
  }
  float frost = vAState.z;
  if (frost > 0.0) {
    float top = smoothstep(0.2, 0.85, vAUp);
    base = mix(base, vec3(0.78, 0.9, 1.0), clamp(frost * (0.35 + 0.4 * n1) + frost * top * 0.5, 0.0, 0.92));
    shade += frost * 0.3 * step(0.93, aHash(floor(lp * 90.0)));
    gloss = max(gloss, frost * 0.6);
  }
  float charA = vAState.w;
  if (charA > 0.0) base = mix(base, vec3(0.03, 0.025, 0.022), clamp(charA * (0.75 + 0.4 * n1), 0.0, 0.95));
  if (vAWet > 0.5 && vAWet < 1.5) {                         // soaked: darker, cool blue-grey, glossy, slow running streaks
    float run = smoothstep(0.55, 0.8, aNoise(vec3(lp.x * 26.0, lp.y * 3.0 + uATime * 0.9 + sd * 7.0, lp.z * 26.0)));
    float wl = dot(base, vec3(0.3, 0.5, 0.2));
    base = mix(base * 0.55, vec3(0.45, 0.62, 0.9) * wl + vec3(0.02, 0.04, 0.07), 0.45 + 0.2 * run);
    gloss = max(gloss, 0.55 + 0.3 * run);
  } else if (vAWet > 1.5) {                                 // burning: thin ember veins crawling up the surface + firelight
    float en = aNoise(lp * 6.0 + vec3(0.0, -uATime * 1.4, 0.0) + sd * 13.0);
    aBurn = 0.12 + 0.85 * (1.0 - smoothstep(0.015, 0.075, abs(en - 0.5)));
  }
  diffuseColor.rgb = base * shade;
  aCrack = crack * smoothstep(0.40, 0.62, n1); aGloss = gloss; aOcc = occ;
}
`;
const FRAG_EMISSIVE = /* glsl */`
{
  float gsum = vAGlow.r + vAGlow.g + vAGlow.b;
  if (gsum > 0.003) {
    float pulse = 0.72 + 0.28 * sin(uATime * 2.6 + vAGlow.a * 40.0 + vALocal.y * 3.0);
    totalEmissiveRadiance += vAGlow.rgb * (aCrack * 1.5 * pulse + 0.05 * (1.0 - smoothstep(0.62, 0.95, aOcc)));
  }
  totalEmissiveRadiance += vec3(1.0, 0.9, 0.78) * vAFlash * 0.6;
  totalEmissiveRadiance += vec3(1.0, 0.36, 0.06) * aBurn * (0.75 + 0.25 * sin(uATime * 11.0 + vAGlow.a * 30.0 + vALocal.y * 5.0));
  vec3 aV = normalize(vViewPosition);
  float rim = pow(1.0 - clamp(dot(normal, aV), 0.0, 1.0), 3.0);
  totalEmissiveRadiance += uASky * rim * (0.16 + aGloss * 0.8) * aOcc;
#if NUM_DIR_LIGHTS > 0
  vec3 aH = normalize(directionalLights[0].direction + aV);
  float spec = pow(clamp(dot(normal, aH), 0.0, 1.0), mix(10.0, 64.0, aGloss)) * aGloss;
  totalEmissiveRadiance += directionalLights[0].color * spec * 0.55 * aOcc;
#endif
}
`;

const GLOW_VERT = /* glsl */`
#include <common>
#include <batching_pars_vertex>
uniform float uATime;
varying vec3 vGN; varying vec3 vGV; varying vec3 vGC; varying float vGT; varying float vGDepth;
flat varying float vGMode;
void main() {
  #include <batching_vertex>
  vec4 bc = vec4(1.0, 0.6, 0.2, 0.0);
#ifdef USE_BATCHING_COLOR
  bc = getBatchingColor(getIndirectIndex(gl_DrawID));
#endif
  float mode = floor(bc.a + 0.001); float ph = (bc.a - mode) * 40.0;
  vec3 p = position;
  float tt = 0.0;
#ifdef USE_COLOR
  tt = color.r;
#endif
  if (mode > 1.5) {
    float w = tt * tt;
    p.x += (sin(uATime * 7.0 + p.y * 9.0 + ph) * 0.11 + sin(uATime * 13.0 + p.y * 17.0 + ph * 1.7) * 0.05) * w;
    p.z += (cos(uATime * 6.0 + p.y * 8.0 + ph * 1.3) * 0.11 + sin(uATime * 11.0 + p.y * 15.0 + ph) * 0.05) * w;
    p.y *= 1.0 + 0.13 * sin(uATime * 9.0 + ph);
  }
  mat4 bm = mat4(1.0);
#ifdef USE_BATCHING
  bm = batchingMatrix;
#endif
  vec4 mv = viewMatrix * (bm * vec4(p, 1.0));
  vGN = normalize(mat3(viewMatrix) * (mat3(bm) * normal));
  vGV = normalize(-mv.xyz);
  vGC = bc.rgb; vGT = tt; vGMode = mode; vGDepth = -mv.z;
  gl_Position = projectionMatrix * mv;
}
`;
const GLOW_FRAG = /* glsl */`
uniform vec2 uAFog;
varying vec3 vGN; varying vec3 vGV; varying vec3 vGC; varying float vGT; varying float vGDepth;
flat varying float vGMode;
void main() {
  float ndv = abs(dot(normalize(vGN), normalize(vGV)));
  vec3 col; float a = 0.0;
  if (vGMode < 0.5) {
    // solid glowing core (eyes, gems): an exponential roll-off instead of a hard clip keeps the hue of over-bright
    // tints (pale blue visors read blue with a white-hot centre instead of a flat white hole), and ~80 % coverage
    // keeps the stone behind from adding the rest of the way to white. Coverage follows the emission, so a fading
    // glow (death, pulses) never turns into a dark spot.
    vec3 e = vGC * (0.5 + 0.8 * ndv * ndv);
    col = 1.0 - exp(-1.35 * e);
    a = min(1.0, max(e.r, max(e.g, e.b))) * 0.8;
  } else {
    if (vGMode < 1.5) col = vGC * pow(ndv, 2.6);
    else {
      // flames: slightly hollow where the shell faces the viewer, so the kernel / eyes inside still read
      float body = pow(ndv, 1.3) * (1.0 - 0.6 * smoothstep(0.78, 1.0, ndv));
      float tip = 1.0 - smoothstep(0.5, 1.0, vGT);
      col = mix(vGC, vGC * vec3(1.0, 0.5, 0.2), smoothstep(0.05, 0.85, vGT)) * body * tip * 1.25;
    }
    col *= smoothstep(0.35, 1.6, vGDepth);      // big additive volumes never flood the view when held / up close
  }
  float fog = 1.0 - smoothstep(uAFog.x, uAFog.y, vGDepth);
  gl_FragColor = vec4(col * fog, a * fog);
  #include <colorspace_fragment>
}
`;

export class ChunkRenderer {
  constructor(game, lib, opts = {}) {
    this.game = game; this.lib = lib;
    this.maxInst = [opts.stoneInstances ?? 1280, opts.glowInstances ?? 384];
    this.maxVerts = [opts.stoneVerts ?? 110000, opts.glowVerts ?? 30000];
    this.batches = [null, null];
    this.free = [null, null]; this.nFree = [0, 0];
    this.used = [0, 0];
    this.uTime = { value: 0 };
    this.uSky = { value: new THREE.Color(0.5, 0.55, 0.6) };
    this.uFog = { value: new THREE.Vector2(60, 200) };
    this.data = null; this.dataTex = null;
    this._warned = false;
    this.onStarve = null;
  }

  init(scene) {
    // ---- stone material
    const ds = Math.ceil(Math.sqrt(this.maxInst[0]));
    this.data = new Float32Array(ds * ds * 4);
    this.dataTex = new THREE.DataTexture(this.data, ds, ds, THREE.RGBAFormat, THREE.FloatType);
    this.dataTex.needsUpdate = true;
    const uData = { value: this.dataTex };
    const stone = this.stoneMaterial = new THREE.MeshLambertMaterial({ vertexColors: true });
    stone.name = 'actor-chunks';
    stone.onBeforeCompile = (shader) => {
      shader.uniforms.uATime = this.uTime; shader.uniforms.uASky = this.uSky; shader.uniforms.uActorData = uData;
      shader.vertexShader = shader.vertexShader
        .replace('#include <common>', `#include <common>\n${VERT_PARS}`)
        .replace('#include <color_vertex>', `#include <color_vertex>\n${VERT_COLOR}`)
        .replace('#include <begin_vertex>', `#include <begin_vertex>\n${VERT_BEGIN}`);
      shader.fragmentShader = shader.fragmentShader
        .replace('#include <common>', `#include <common>\n${FRAG_PARS}`)
        .replace('#include <color_fragment>', `#include <color_fragment>\n${FRAG_COLOR}`)
        .replace('#include <emissivemap_fragment>', `#include <emissivemap_fragment>\n${FRAG_EMISSIVE}`);
    };
    stone.customProgramCacheKey = () => 'magia-actor-chunks-v3';
    // ---- glow material
    const glow = this.glowMaterial = new THREE.ShaderMaterial({
      name: 'actor-glow', vertexShader: GLOW_VERT, fragmentShader: GLOW_FRAG, vertexColors: true,
      uniforms: { uATime: this.uTime, uAFog: this.uFog },
      transparent: true, depthWrite: false,
      // premultiplied: a = 0 (halos, flames) is plain additive, a > 0 (cores) partly covers the background
      blending: THREE.CustomBlending, blendEquation: THREE.AddEquation,
      blendSrc: THREE.OneFactor, blendDst: THREE.OneMinusSrcAlphaFactor,
      blendSrcAlpha: THREE.ZeroFactor, blendDstAlpha: THREE.OneFactor,
    });
    const mats = [stone, glow];
    const seed = new THREE.BufferGeometry();
    seed.setAttribute('position', new THREE.Float32BufferAttribute(new Float32Array(9), 3));
    seed.setAttribute('normal', new THREE.Float32BufferAttribute([0, 1, 0, 0, 1, 0, 0, 1, 0], 3));
    seed.setAttribute('color', new THREE.Float32BufferAttribute(new Float32Array(9).fill(1), 3));
    for (let L = 0; L < 2; L++) {
      const n = this.maxInst[L];
      const bm = new THREE.BatchedMesh(n, this.maxVerts[L], 0, mats[L]);
      bm.name = L ? 'actor-glow' : 'actor-chunks';
      bm.frustumCulled = false; bm.perObjectFrustumCulled = false; bm.sortObjects = false;
      bm.matrixAutoUpdate = false;
      bm.renderOrder = L ? 6 : 0;
      const sg = bm.addGeometry(seed);
      this.free[L] = new Int32Array(n);
      _c4.set(1, 1, 1, 0);
      for (let i = 0; i < n; i++) {
        const id = bm.addInstance(sg);
        bm.setVisibleAt(id, false);
        bm.setColorAt(id, _c4);
        this.free[L][n - 1 - i] = id;
      }
      this.nFree[L] = n;
      this.batches[L] = bm;
      scene.add(bm);
    }
  }

  /** Geometry id of a library entry in a batch (added on first use; the batch grows if needed). */
  geoId(L, entry) {
    if (entry.gid[L] >= 0) return entry.gid[L];
    const bm = this.batches[L], need = entry.geo.attributes.position.count;
    if (bm.unusedVertexCount < need) {
      this.maxVerts[L] = Math.max(this.maxVerts[L] * 2, this.maxVerts[L] + need * 4);
      bm.setGeometrySize(this.maxVerts[L], 0);
    }
    entry.gid[L] = bm.addGeometry(entry.geo);
    return entry.gid[L];
  }

  /** Allocate an instance for a library entry. Returns the instance id or -1 (pool exhausted). */
  alloc(L, entry) {
    if (this.nFree[L] <= 0 && L === 0) this.onStarve?.();      // debris lent a chunk instance gives it back
    if (this.nFree[L] <= 0) {
      if (!this._warned) { this._warned = true; console.warn('[actors] chunk instance pool exhausted'); }
      return -1;
    }
    const id = this.free[L][--this.nFree[L]];
    const bm = this.batches[L];
    bm.setGeometryIdAt(id, this.geoId(L, entry));
    bm.setVisibleAt(id, true);
    this.used[L]++;
    return id;
  }

  release(L, id) {
    if (id < 0) return;
    this.batches[L].setVisibleAt(id, false);
    this.free[L][this.nFree[L]++] = id;
    this.used[L]--;
  }

  setMatrix(L, id, m) { this.batches[L].setMatrixAt(id, m); }
  setVisible(L, id, v) { this.batches[L].setVisibleAt(id, v); }
  setColor(L, id, r, g, b, a) { _c4.set(r, g, b, a); this.batches[L].setColorAt(id, _c4); }
  /** Crack-glow colour (already multiplied by intensity) + per-chunk seed for a stone instance. */
  setGlow(id, r, g, b, seed) {
    const d = this.data, o = id * 4;
    d[o] = r; d[o + 1] = g; d[o + 2] = b; d[o + 3] = seed;
    this.dataTex.needsUpdate = true;
  }

  update(dt) {
    const g = this.game;
    this.uTime.value = g.time.now;
    const hemi = g.sky?.hemi;
    if (hemi && hemi.color) this.uSky.value.copy(hemi.color).multiplyScalar(Math.min(1.2, (hemi.intensity ?? 1) * 0.5));
    const fog = g.scene?.fog;
    if (fog && fog.far) this.uFog.value.set(fog.near * 1.2, fog.far * 1.1);
  }

  stats() { return { stone: this.used[0], glow: this.used[1], libVerts: this.lib.verts }; }
}
