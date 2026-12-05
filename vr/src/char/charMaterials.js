// Character surface shader shared by the first-person arms and the humanoid avatars.
// One MeshLambertMaterial (lit by the scene's hemisphere + directional light, so it follows the sky moods) extended
// via onBeforeCompile with procedural surface families selected per vertex (attribute aMG.x):
//   skin (wrap diffuse + warm terminator, nails, fitted leather glove mask), cloth (twill weave + sheen),
//   embroidered trim, leather (grain), studded leather, metal (fake sky/ground environment), hair, glow, eyes.
// Extras: fresnel sheen, tint (frozen / burning / hit flash) and a noise dissolve with a glowing edge.
// Every material instance has its own uniforms (material.userData.u) but shares ONE program ('char-v1').
import * as THREE from 'three';

/** Surface family ids written to the aMG.x vertex attribute. */
export const MAT = { SKIN: 0, CLOTH: 1, LEATHER: 2, METAL: 3, HAIR: 4, GLOW: 5, EYE: 6, TRIM: 7, STUD: 8 };

/** Six natural skin tones (game.settings.skinTone 0..5). */
export const SKIN_TONES = [0xf5d6c3, 0xeabf9f, 0xd9a680, 0xbd8862, 0x8d5c3c, 0x5a3926].map((h) => new THREE.Color(h));
export function skinTone(i) { return SKIN_TONES[Math.max(0, Math.min(5, (i ?? 2) | 0))]; }

/** Shared animation clock (seconds); Avatars.update / Arms.update advance it. */
export const charTime = { value: 0 };

const VERT_PARS = `#include <common>
attribute vec2 aMG;      // x = surface family id, y = glove coordinate (> 0 = covered by the glove)
attribute vec3 aNail;    // nail-space coordinates (x across -1..1, y along 0..1, z > 0 on the dorsal side)
uniform vec4 uGlove;
varying float vMat; varying float vGlove; varying vec3 vNail; varying vec3 vRest; varying vec2 vUvC;`;

const VERT_MAIN = `#include <begin_vertex>
vMat = aMG.x; vGlove = aMG.y; vNail = aNail; vRest = position; vUvC = uv;
transformed += normal * 0.0012 * clamp(aMG.y * 6.0, 0.0, 1.0) * uGlove.a;   // the glove sits on top of the skin`;

const FRAG_PARS = `#include <common>
uniform vec3 uSkin; uniform vec4 uGlove; uniform vec3 uAccent; uniform vec3 uTrim; uniform vec4 uTint; uniform vec4 uFx;
uniform vec3 uEdge; uniform float uTime;
varying float vMat; varying float vGlove; varying vec3 vNail; varying vec3 vRest; varying vec2 vUvC;
float chSpec; float chGloss; float chSheen; float chMetal; float chSkin; float chEdge; vec3 chEmis;
float chHash(vec3 p) { p = fract(p * 0.3183099 + 0.1); p *= 17.0; return fract(p.x * p.y * p.z * (p.x + p.y + p.z)); }
float chNoise(vec3 x) {
  vec3 i = floor(x), f = fract(x); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(mix(chHash(i), chHash(i + vec3(1, 0, 0)), f.x), mix(chHash(i + vec3(0, 1, 0)), chHash(i + vec3(1, 1, 0)), f.x), f.y),
             mix(mix(chHash(i + vec3(0, 0, 1)), chHash(i + vec3(1, 0, 1)), f.x), mix(chHash(i + vec3(0, 1, 1)), chHash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}`;

const FRAG_ALBEDO = `#include <color_fragment>
{
  chSpec = 0.0; chGloss = 20.0; chSheen = 0.0; chMetal = 0.0; chSkin = 0.0; chEdge = 0.0; chEmis = vec3(0.0);
  if (uFx.x > 0.001) {                                   // dissolve (death / materialise)
    float dn = chNoise(vRest * 26.0) * 0.6 + clamp(vRest.y * uFx.z, 0.0, 1.0) * 0.4;
    float cut = uFx.x * 1.12 - 0.06;
    if (dn < cut) discard;
    chEdge = 1.0 - smoothstep(0.0, 0.07, dn - cut);
  }
  vec3 base = diffuseColor.rgb;
  int m = int(vMat + 0.5);
  float grain = chNoise(vRest * 240.0);
  vec2 w = vUvC * 520.0;
  float fade = clamp(1.0 - fwidth(w.x + w.y) * 0.9, 0.0, 1.0);
  float twill = sin((w.x + floor(w.y) * 0.5) * 6.2832) * sin(w.y * 3.1416);
  if (m == 0) {                                          // ---- skin (vertex colour = modulation of the tone)
    vec3 sk = base * uSkin * (0.95 + 0.1 * chNoise(vRest * 95.0));
    chSkin = 1.0; chSpec = 0.10; chGloss = 14.0; chSheen = 0.28;
    vec2 nq = abs(vec2(vNail.x, vNail.y * 2.0 - 1.0));
    float nd = length(max(nq - vec2(0.48, 0.42), 0.0));
    float dors = step(0.0, vNail.z);
    float nail = (1.0 - smoothstep(0.40, 0.47, nd)) * dors;
    vec3 nc = sk * vec3(1.08, 0.95, 0.93) + vec3(0.07, 0.045, 0.045);
    nc = mix(nc, nc * 1.12 + 0.05, smoothstep(0.8, 1.0, vNail.y));
    sk *= 1.0 - 0.22 * (smoothstep(0.36, 0.46, nd) - smoothstep(0.48, 0.66, nd)) * dors;   // nail fold
    sk = mix(sk, nc, nail); chSpec = mix(chSpec, 0.6, nail); chGloss = mix(chGloss, 70.0, nail);
    float g = smoothstep(-0.02, 0.02, vGlove) * uGlove.a;
    if (g > 0.0) {                                       // fitted fingerless leather glove
      vec3 lc = uGlove.rgb * (0.78 + 0.44 * (chNoise(vRest * 160.0) * 0.6 + grain * 0.4));
      float hem = smoothstep(0.02, 0.05, vGlove) - smoothstep(0.11, 0.15, vGlove);
      lc *= 1.0 + 0.45 * hem;
      sk = mix(sk, lc, g); chSkin *= 1.0 - g; chSpec = mix(chSpec, 0.25, g); chGloss = mix(chGloss, 24.0, g); chSheen = mix(chSheen, 0.18, g);
    }
    base = sk;
  } else if (m == 1 || m == 7) {                         // ---- woven cloth (+ embroidered trim)
    base *= 1.0 + 0.17 * twill * fade;
    base *= 0.88 + 0.24 * chNoise(vRest * 38.0);
    chSheen = 0.6; chSpec = 0.03;
    if (m == 7) {                                        // trim uv: x metres along the band, y 0..1 across it
      float u = vUvC.x * 46.0, v = vUvC.y;
      float d = abs(fract(u) - 0.5) * 2.0 + abs(v - 0.5) * 2.7;
      float pat = (smoothstep(0.50, 0.57, d) - smoothstep(0.68, 0.75, d)) + (1.0 - smoothstep(0.12, 0.19, d));
      pat = max(pat, (smoothstep(0.05, 0.08, v) - smoothstep(0.13, 0.16, v)) + (smoothstep(0.84, 0.87, v) - smoothstep(0.92, 0.95, v)));
      pat = mix(0.4, pat, clamp(1.0 - fwidth(u) * 1.5, 0.0, 1.0));
      base = mix(base, uTrim * (0.85 + 0.25 * grain), pat);
      chSpec = mix(chSpec, 0.55, pat); chGloss = 34.0; chMetal = 0.3 * pat;
    }
  } else if (m == 2 || m == 8) {                         // ---- leather (+ brass studs)
    float gr = chNoise(vRest * 160.0) * 0.6 + grain * 0.4;
    base *= 0.76 + 0.48 * gr;
    chSpec = 0.3; chGloss = 22.0; chSheen = 0.22;
    if (m == 8) {                                        // stud uv: x metres along, y 0..1 across the strap
      vec2 sp = vec2((fract(vUvC.x / 0.021) - 0.5) * 0.021, (vUvC.y - 0.5) * 0.016);
      float r = length(sp);
      float stud = 1.0 - smoothstep(0.0034, 0.0042, r);
      base = mix(base * (1.0 - 0.35 * (1.0 - smoothstep(0.0042, 0.0062, r))), uTrim * (1.15 - 60.0 * r), stud);
      chMetal = stud; chSpec = mix(chSpec, 0.9, stud); chGloss = mix(chGloss, 50.0, stud);
    }
  } else if (m == 3) {                                   // ---- metal with engraved grooves
    float groove = smoothstep(0.0, 0.14, abs(fract(vUvC.y * 55.0 + 0.22 * sin(vUvC.x * 110.0)) - 0.5) - 0.06);
    base *= (0.86 + 0.2 * chNoise(vRest * 300.0)) * mix(0.5, 1.0, mix(1.0, groove, fade));
    chMetal = 1.0; chSpec = 0.9; chGloss = 46.0;
  } else if (m == 4) {                                   // ---- hair
    base *= 0.72 + 0.56 * chNoise(vec3(vUvC.x * 900.0, vUvC.y * 14.0, 1.7));
    chSpec = 0.22; chGloss = 12.0; chSheen = 0.45;
  } else if (m == 5) {                                   // ---- glowing accent (crystals, runes)
    chEmis = uAccent * (1.0 + 0.3 * sin(uTime * 2.3 + vRest.y * 31.0)) * (0.55 + 0.6 * base.r);
    base = uAccent * 0.3;
    chSpec = 0.6; chGloss = 40.0;
  } else {                                               // ---- eye (uv -1..1 across the eye opening)
    vec2 e = vUvC;
    vec2 pm = vec2(e.x * 13.0, e.y * 6.0);               // millimetres
    float r = length(pm);
    float iris = 1.0 - smoothstep(4.9, 5.6, r), pupil = 1.0 - smoothstep(1.7, 2.3, r);
    float almond = smoothstep(0.0, 0.12, pow(max(1.0 - e.x * e.x, 0.0), 0.75) - abs(e.y));
    vec3 ic = mix(uAccent * 0.6 + 0.05, vec3(0.02), pupil) * (0.55 + 0.45 * smoothstep(5.4, 2.0, r));
    vec3 ec = mix(vec3(0.80, 0.78, 0.76) * (0.62 + 0.38 * smoothstep(0.9, -0.2, e.y)), ic, iris);
    base = mix(uSkin * 0.42, ec, almond);
    float glint = 1.0 - smoothstep(0.5, 1.1, length(pm - vec2(-1.7, 1.6)));
    chEmis = (uAccent * iris * (1.0 - pupil) * 0.5 + vec3(0.85) * glint) * almond;
    chSpec = 0.5 * almond; chGloss = 60.0;
  }
  if (!gl_FrontFacing) base *= 0.4;                      // inside of sleeves / hoods / skirts
  diffuseColor.rgb = base;
}`;

const FRAG_LIGHT = `#include <lights_fragment_end>
{
  vec3 chN = normalize(normal), chV = normalize(vViewPosition);
  #if NUM_DIR_LIGHTS > 0
    vec3 chL = directionalLights[0].direction, chLc = directionalLights[0].color;
  #else
    vec3 chL = vec3(0.0, 1.0, 0.0), chLc = vec3(0.0);
  #endif
  #if NUM_HEMI_LIGHTS > 0
    vec3 chSky = hemisphereLights[0].skyColor, chGnd = hemisphereLights[0].groundColor, chUp = hemisphereLights[0].direction;
  #else
    vec3 chSky = vec3(0.3), chGnd = vec3(0.1), chUp = vec3(0.0, 1.0, 0.0);
  #endif
  float ndl = dot(chN, chL);
  vec3 alb = diffuseColor.rgb;
  float wrap = clamp((ndl + 0.55) / 1.55, 0.0, 1.0);       // subsurface-like wrap with a warm terminator
  vec3 extra = chSkin * alb * RECIPROCAL_PI * chLc * (wrap - max(ndl, 0.0)) * vec3(1.0, 0.34, 0.2) * 1.25;
  vec3 chH = normalize(chL + chV);
  extra += chLc * chSpec * pow(max(dot(chN, chH), 0.0), chGloss) * (chGloss + 8.0) * 0.02 * smoothstep(-0.1, 0.2, ndl)
         * mix(vec3(1.0), alb * 4.0, chMetal);
  float fr = pow(1.0 - max(dot(chN, chV), 0.0), 3.0);      // fresnel sheen lit by the sky
  extra += chSheen * fr * (chSky * 0.3 + chLc * 0.12 * max(ndl + 0.4, 0.0)) * mix(vec3(0.6), alb * 2.5 + 0.1, 0.6);
  if (chMetal > 0.0) {                                     // fake environment from the hemisphere colours
    vec3 R = reflect(-chV, chN);
    float up = dot(R, chUp) * 0.5 + 0.5;
    vec3 env = mix(chGnd * 0.6, chSky, smoothstep(0.25, 0.75, up)) + chLc * 0.25 * pow(max(dot(R, chL), 0.0), 8.0);
    extra += chMetal * alb * env * (0.35 + 0.5 * fr);
    reflectedLight.directDiffuse *= 1.0 - 0.55 * chMetal; reflectedLight.indirectDiffuse *= 1.0 - 0.7 * chMetal;
  }
  totalEmissiveRadiance += extra + chEmis;
}`;

const FRAG_OUT = `{
  float lum = dot(outgoingLight, vec3(0.3, 0.6, 0.1));
  outgoingLight = mix(outgoingLight, uTint.rgb * (lum * 1.1 + 0.18), uTint.a * 0.8);
  outgoingLight += uTint.rgb * uTint.a * 0.22 * (0.6 + 0.4 * sin(uTime * 7.0 + vRest.y * 23.0));
  outgoingLight += vec3(1.0, 0.95, 0.9) * uFx.y + uEdge * chEdge * 3.0;
}
#include <opaque_fragment>`;

/**
 * Create a character material. opts: { skin: Color, accent: hex|Color, trim: hex|Color, glove: hex|Color|null }.
 * Uniforms live in material.userData.u: uSkin, uGlove (rgb + enabled), uAccent, uTrim, uTint (rgb + amount),
 * uFx (x dissolve 0..1, y flash, z 1/height for the dissolve gradient), uEdge (dissolve edge colour).
 */
export function makeCharMaterial(opts = {}) {
  const glove = opts.glove != null ? new THREE.Color(opts.glove) : null;
  const u = {
    uSkin: { value: (opts.skin || SKIN_TONES[2]).clone() },
    uGlove: { value: new THREE.Vector4(glove ? glove.r : 0.05, glove ? glove.g : 0.035, glove ? glove.b : 0.028, glove ? 1 : 0) },
    uAccent: { value: new THREE.Color(opts.accent ?? 0xffb060) },
    uTrim: { value: new THREE.Color(opts.trim ?? 0xc9a24a) },
    uTint: { value: new THREE.Vector4(1, 1, 1, 0) },
    uFx: { value: new THREE.Vector4(0, 0, 1 / 1.8, 0) },
    uEdge: { value: new THREE.Color(1.0, 0.45, 0.12) },
    uTime: charTime,
  };
  const mat = new THREE.MeshLambertMaterial({ vertexColors: true, side: THREE.DoubleSide });
  mat.userData.u = u;
  mat.onBeforeCompile = (shader) => {
    Object.assign(shader.uniforms, u);
    shader.vertexShader = shader.vertexShader.replace('#include <common>', VERT_PARS).replace('#include <begin_vertex>', VERT_MAIN);
    shader.fragmentShader = shader.fragmentShader
      .replace('#include <common>', FRAG_PARS)
      .replace('#include <color_fragment>', FRAG_ALBEDO)
      .replace('#include <lights_fragment_end>', FRAG_LIGHT)
      .replace('#include <opaque_fragment>', FRAG_OUT);
  };
  mat.customProgramCacheKey = () => 'char-v1';
  return mat;
}
