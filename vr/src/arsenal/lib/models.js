// Procedural held models: a tiny builder that MERGES primitives into ONE BufferGeometry (position, normal,
// vertex colour, aMat = (glow, shine)) drawn with ONE shared Phong material (vertex colours, per-vertex
// emissive glow and specular strength, procedural surface breakup, dielectric / metal specular). Every arsenal
// model is therefore exactly 1 mesh / 1 draw call and all models share the same shader program.
//
// Conventions = WebXR grip space of the realistic arms (src/char/Arms.js, arms.attachPoint): metres, origin in
// the middle of the closed fist; the fist channel (a held handle) runs along Z, −Z out of the top of the fist
// (thumb side), +Z out of the bottom (little finger); +Y toward the wrist / forearm, −Y out of the knuckles;
// +X out of the back of the RIGHT hand (palm side −X). The 'grip' finger pose closes around a handle of radius
// ~0.017 m along Z through the origin: keep everything else outside the fist (|x| < 0.065, y −0.04..0.07,
// z −0.045..0.05). Swords / axes / staves: blade or shaft along −Z. Real proportions: a katana blade is
// ~0.75–1.0 m, a pistol ~0.22 m long, a potion flask ~0.14 m tall.
//
// Hold frames (def.modelOffset presets, applied by HandView / RemotePlayer, and by gripPose(): every grip-space
// point a def passes to gripPoint / gripDir is then in its model space):
//   AIM_HOLD   the model's −Z follows the XR target ray (shots / arrows / the ward), +Y up when aiming level.
//              Quest grip space is pitched ~45° above the ray: author guns, bows, shields in this frame with the
//              handle on the fist channel (fistAxis / gripFrame) and set desktopPitch: AIM_DESKTOP_PITCH and
//              mirrorLeft: true (the ray is also yawed ~7° toward the palm).
//   NECK_HOLD  a bottle authored standing on +Y, held by its neck (y 0.10..0.19) with the cork above the thumb.
//
// Usage in a def:   model: makeModel((b) => { b.color('#3a3a44').grip({ length: 0.26 }); b.color('#d0d8e0').shine(0.9).blade({...}); })
// Builder state: color(css|[r,g,b]) glow(0..2) shine(0..1) — sticky until changed; every primitive takes
// at = [x,y,z] (position) and rot = [x,y,z] (Euler XYZ radians) and returns the builder (chainable).
// frame(at, rot, fn) authors a group of primitives in a sub-frame; gripFrame(fn) = grip space inside AIM_HOLD.
import * as THREE from 'three';

let _material = null;
/** The one shared material of every arsenal held model. */
export function modelMaterial() {
  if (_material) return _material;
  // DoubleSide: builders never have to worry about winding (no extra draw call; Phong flips back-face normals).
  // Shading (all in the one program, no textures): object-space value noise breaks up the flat vertex colours
  // (fine mottling + wood grain on matte parts), shine > ~0.6 reads as metal (albedo-tinted specular, darker
  // diffuse, a cheap sky / ground reflection), dielectrics get a 4 % specular, and the direct highlight is
  // soft-clipped so flat faces never saturate to white (the renderer has no tone mapping).
  const m = new THREE.MeshPhongMaterial({ vertexColors: true, shininess: 60, specular: new THREE.Color(0.04, 0.04, 0.04), side: THREE.DoubleSide });
  m.onBeforeCompile = (sh) => {
    sh.vertexShader = sh.vertexShader
      .replace('#include <common>', '#include <common>\nattribute vec2 aMat;\nvarying vec2 vMat;\nvarying vec3 vObj;')
      .replace('#include <begin_vertex>', '#include <begin_vertex>\nvMat = aMat;\nvObj = position;');
    sh.fragmentShader = sh.fragmentShader
      .replace('#include <common>', `#include <common>
varying vec2 vMat;
varying highp vec3 vObj;
highp float amHash(highp vec3 p) { p = fract(p * 0.1031); p += dot(p, p.zyx + 31.32); return fract((p.x + p.y) * p.z); }
float amNoise(highp vec3 p) {
  highp vec3 i = floor(p); vec3 f = fract(p); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(mix(amHash(i), amHash(i + vec3(1.0, 0.0, 0.0)), f.x), mix(amHash(i + vec3(0.0, 1.0, 0.0)), amHash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
             mix(mix(amHash(i + vec3(0.0, 0.0, 1.0)), amHash(i + vec3(1.0, 0.0, 1.0)), f.x), mix(amHash(i + vec3(0.0, 1.0, 1.0)), amHash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);
}`)
      .replace('#include <color_fragment>', `#include <color_fragment>
float amMetal = smoothstep(0.55, 0.92, vMat.y);
vec3 amAlbedo = diffuseColor.rgb;
{
  float lit = 1.0 - clamp(vMat.x, 0.0, 1.0);
  float n = amNoise(vObj * 46.0);
  float grain = amNoise(vec3(vObj.xy * 150.0, vObj.z * 11.0) + n * 1.7);
  float matte = 1.0 - smoothstep(0.18, 0.5, vMat.y);
  diffuseColor.rgb *= 1.0 + lit * ((n - 0.5) * mix(0.36, 0.18, amMetal) + (grain - 0.5) * 0.36 * matte);
  amAlbedo = diffuseColor.rgb;
  diffuseColor.rgb *= 1.0 - 0.45 * amMetal * lit;
}`)
      .replace('#include <specularmap_fragment>', '#include <specularmap_fragment>\nspecularStrength = vMat.y;')
      .replace('#include <lights_phong_fragment>', `#include <lights_phong_fragment>
material.specularColor = mix(vec3(0.05), amAlbedo * 0.9 + 0.04, amMetal);
material.specularShininess = mix(24.0, 72.0, vMat.y);`)
      .replace('#include <lights_fragment_end>', `#include <lights_fragment_end>
{
  vec3 V = normalize(vViewPosition);
  vec3 R = reflect(-V, normal);
  float up = dot(R, normalize((viewMatrix * vec4(0.0, 1.0, 0.0, 0.0)).xyz));
  vec3 env = mix(vec3(0.16, 0.13, 0.10), vec3(0.58, 0.68, 0.82), smoothstep(-0.3, 0.55, up));
  float fr = pow(1.0 - clamp(abs(dot(V, normal)), 0.0, 1.0), 5.0);
  vec3 F = mix(vec3(0.04), amAlbedo, amMetal);
  F += (1.0 - F) * fr * 0.6;
  reflectedLight.indirectSpecular += env * F * vMat.y * (0.3 + 0.7 * amMetal);
  reflectedLight.directSpecular /= 1.0 + 0.75 * reflectedLight.directSpecular;
}`)
      .replace('#include <emissivemap_fragment>', `#include <emissivemap_fragment>
{
  float rim = pow(1.0 - abs(dot(normalize(vViewPosition), normal)), 3.0);
  totalEmissiveRadiance += vColor.rgb * (vMat.x * 1.6 + rim * (0.08 + vMat.y * 0.12));
}`);
  };
  m.customProgramCacheKey = () => 'arsenal-model-v2';
  return m;
}

/**
 * Gore G6: a per-model copy of the shared material with blood on the blade (src/gore/wounds.js bloodyWeapon swaps it
 * in after a bleeding hit and back after the 血振り flick). One extra program for all bloody models; the blood level
 * is the material's own uniform (userData.blood.value 0..1). Blood covers the blade part (object -Z beyond the grip,
 * mesh.userData.blade = [z0, z1] overrides), heavier toward the tip, broken by noise; wet dark red, glossy.
 * Returns null for a material that is not the shared arsenal material.
 */
export function modelMaterialBloody(src) {
  // any instance of the arsenal material (a second module instance builds its own copy: same program key)
  const base = src && src.customProgramCacheKey?.() === 'arsenal-model-v2' ? src : modelMaterial();
  if (src && src !== base) return null;
  const m = new THREE.MeshPhongMaterial({ vertexColors: true, shininess: 60, specular: base.specular.clone(), side: THREE.DoubleSide });
  const u = { value: 0 };
  m.userData.blood = u;
  m.onBeforeCompile = (sh) => {
    base.onBeforeCompile(sh);
    sh.uniforms.uBlood = u;
    sh.fragmentShader = sh.fragmentShader
      .replace('#include <common>', '#include <common>\nuniform float uBlood;')
      .replace('specularStrength = vMat.y;', `specularStrength = vMat.y;
{
  float bz = clamp((-vObj.z - 0.12) / 0.85, 0.0, 1.0);
  float bn = amNoise(vObj * 34.0) * 0.7 + amNoise(vObj * 110.0) * 0.3;
  float bm = smoothstep(0.0, 0.07, uBlood * (0.35 + 0.95 * bz) - bn * 0.8) * step(0.1, -vObj.z) * (1.0 - clamp(vMat.x * 2.0, 0.0, 1.0));
  diffuseColor.rgb = mix(diffuseColor.rgb, vec3(0.26, 0.012, 0.01), bm * 0.92);
  amAlbedo = mix(amAlbedo, vec3(0.3, 0.02, 0.015), bm);
  amMetal *= 1.0 - bm * 0.8;
  specularStrength = mix(specularStrength, 0.75, bm);
}`);
  };
  m.customProgramCacheKey = () => 'arsenal-model-v2-blood';
  m.name = 'arsenal-model-bloody';
  return m;
}

// ------------------------------------------------------------------------------------ hold frames
// Quest Touch grip space relative to the target ray of the RIGHT hand (the same measurement as FLAT_GRIP in
// src/char/Arms.js): grip = aim x GRIP_FROM_AIM, so a model rotated by its inverse inside the grip points along
// the ray. The left hand is the mirror image (mirrorLeft on the def).
const GRIP_FROM_AIM = new THREE.Matrix4().set(0.99255, -0.08617, -0.08617, 0, 0, 0.70711, -0.70711, 0, 0.12187, 0.70184, 0.70184, 0, 0, 0, 0, 1);
const _aimRot = new THREE.Euler().setFromRotationMatrix(new THREE.Matrix4().copy(GRIP_FROM_AIM).invert());
const _gripRot = new THREE.Euler().setFromRotationMatrix(GRIP_FROM_AIM);
/**
 * modelOffset preset: model −Z along the XR target ray (guns, bows, shields); pair with mirrorLeft: true.
 * The ray's ~7° yaw toward the palm (yaw, mirrored per hand) is baked into the geometry by makeModel and applied
 * to grip points by gripPose, so HandView's mirrorLeft (scale.x = −1) mirrors it correctly; rot is the pitch.
 */
export const AIM_HOLD = Object.freeze({ rot: Object.freeze([_aimRot.x, 0, 0]), yaw: _aimRot.y });
/** Grip-space rotation seen from inside AIM_HOLD (use with frame(): parts that must follow the fist channel). */
export const GRIP_IN_AIM = Object.freeze([_gripRot.x, _gripRot.y, _gripRot.z]);
/** Grip +Z (fist channel toward the little finger) expressed in the AIM_HOLD frame. */
export const FIST_AXIS = Object.freeze([-0.08617, -0.70711, 0.70184]);
/** desktopPitch for AIM_HOLD models: the desktop arms pitch the wrist 0.3 rad above the XR grip; undo it so the
 *  barrel / arrow / shield face follow the crosshair. */
export const AIM_DESKTOP_PITCH = -0.3;
/** modelOffset preset: bottle standing on +Y held by its neck (model y 0.10..0.19 in the fist, cork above the thumb). */
export const NECK_HOLD = Object.freeze({ rot: Object.freeze([-Math.PI / 2, 0, 0]), pos: Object.freeze([0, 0, 0.145]) });
/** modelOffset preset: orb / bomb centred on the origin and standing on +Y, raised above the thumb on a short stem
 *  (orbStem) that the fist closes on; the orb's top (+Y, wick / fuse) points out of the top of the fist. */
export const ORB_HOLD = Object.freeze({ rot: Object.freeze([-Math.PI / 2, 0, 0]), pos: Object.freeze([0, 0, -0.08]) });
/** Point on the fist channel inside AIM_HOLD (t = grip Z: −0.045 top of the fist … +0.05 bottom). */
export function fistPoint(t, out = []) { out[0] = FIST_AXIS[0] * t; out[1] = FIST_AXIS[1] * t; out[2] = FIST_AXIS[2] * t; return out; }

const _m = new THREE.Matrix4(), _q = new THREE.Quaternion(), _e = new THREE.Euler(), _s = new THREE.Vector3(), _p = new THREE.Vector3();
const _v = new THREE.Vector3(), _w = new THREE.Vector3(), _up = new THREE.Vector3(0, 1, 0);
const _col = new THREE.Color();

function toRGB(c) {
  if (Array.isArray(c)) return c;
  _col.set(c);
  return [_col.r, _col.g, _col.b];
}

export class ModelBuilder {
  constructor() { this.pos = []; this.nrm = []; this.col = []; this.mat = []; this._c = [0.6, 0.6, 0.6]; this._g = 0; this._sh = 0.3; this._frame = null; }
  /** Current colour (css string, hex number or [r,g,b] linear). */
  color(c) { this._c = toRGB(c); return this; }
  /** Current emissive glow (0 = none, 1 = bright). */
  glow(g) { this._g = g; return this; }
  /** Current specular strength (0 = matte leather/wood, 1 = polished metal). */
  shine(s) { this._sh = s; return this; }
  /** Shortcut: color + glow + shine at once. */
  paint(c, glow = 0, shine = 0.3) { return this.color(c).glow(glow).shine(shine); }
  /** Author the primitives added inside fn(b) in a sub-frame (at = [x,y,z], rot = Euler XYZ, uniform scale); frames nest. */
  frame(at, rot, fn, scale = 1) {
    const prev = this._frame, f = new THREE.Matrix4().compose(
      new THREE.Vector3(at ? at[0] : 0, at ? at[1] : 0, at ? at[2] : 0),
      new THREE.Quaternion().setFromEuler(new THREE.Euler(rot ? rot[0] : 0, rot ? rot[1] : 0, rot ? rot[2] : 0)), new THREE.Vector3(scale, scale, scale));
    this._frame = prev ? prev.clone().multiply(f) : f;
    try { fn(this); } finally { this._frame = prev; }
    return this;
  }
  /** Inside an AIM_HOLD model: author fn(b) in plain grip space (handle along Z through the fist, see header). */
  gripFrame(fn) { return this.frame(null, GRIP_IN_AIM, fn); }
  /** Inside an ORB_HOLD model: the stem under the orb that the fist holds (grip z −0.03..+0.05) with an end knob. */
  orbStem({ r = 0.0125, color = null, knob = null } = {}) {
    const k = this._c, g = this._g, sh = this._sh;
    if (color) this.color(color).glow(0).shine(0.4);
    this.cyl(r * 0.85, r, 0.1, [0, -0.095, 0], null, 10);
    if (knob) this.color(knob).shine(0.7);
    this.sphere(r * 1.35, [0, -0.15, 0], [1, 0.75, 1], 10, 6);
    this.torus(r * 1.05, r * 0.3, [0, -0.047, 0], [Math.PI / 2, 0, 0], Math.PI * 2, 12, 5);
    this._c = k; this._g = g; this._sh = sh;
    return this;
  }
  /** Inside an AIM_HOLD model: rod on the fist channel from grip z = t0 to t1 (−: thumb end, +: little finger end). */
  fistRod(t0, t1, r0, r1 = r0, sides = 10) { return this.rod(fistPoint(t0), fistPoint(t1), r0, r1, sides); }
  /**
   * Inside an AIM_HOLD model: a shield's fist handle (on the fist channel) and two standoffs to a board whose back
   * face is at model z = face (−Z = the ward's facing). The thumb-end standoff runs straight forward above the
   * thumb; the little-finger one first drops out of the fist (grip −Y) so it passes under the curled fingers.
   */
  shieldMount({ face = -0.1, r = 0.015, color = null } = {}) {
    const k = this._c, g = this._g, sh = this._sh;
    if (color) this.color(color).glow(0).shine(0.25);
    this.fistRod(-0.072, 0.072, r, r, 10);
    const s = r * 0.7, a = fistPoint(-0.064), b = fistPoint(0.064);
    const c = [b[0] + 0.08617 * 0.068, b[1] - 0.70711 * 0.068, b[2] - 0.70184 * 0.068];   // grip −Y from b
    this.rod(a, [a[0], a[1], face], s, s, 8);
    this.rod(b, c, s, s, 8).sphere(s * 1.05, c, null, 8, 5).rod(c, [c[0], c[1], face], s, s, 8);
    for (const p of [a, c]) this.cyl(s * 2, s * 2.2, 0.006, [p[0], p[1], face - 0.003], [Math.PI / 2, 0, 0], 10);
    this._c = k; this._g = g; this._sh = sh;
    return this;
  }

  /**
   * Add any THREE geometry with a transform. at=[x,y,z], rot=[x,y,z] Euler, scale=[x,y,z]|number.
   * own = true: the geometry's own 'color' (rgb) / 'aMat' (glow, shine) attributes are used per vertex where present
   * (gradients along a part: tube(), feather()); the builder colour / glow / shine fill in what is missing.
   */
  add(geo, at, rot, scale, own = false) {
    _q.setFromEuler(_e.set(rot ? rot[0] : 0, rot ? rot[1] : 0, rot ? rot[2] : 0));
    _p.set(at ? at[0] : 0, at ? at[1] : 0, at ? at[2] : 0);
    if (Array.isArray(scale)) _s.set(scale[0], scale[1], scale[2]); else _s.setScalar(scale ?? 1);
    _m.compose(_p, _q, _s);
    if (this._frame) _m.premultiply(this._frame);
    const g = geo.index ? geo.toNonIndexed() : geo;
    if (!g.attributes.normal) g.computeVertexNormals();
    g.applyMatrix4(_m);
    const P = g.attributes.position, N = g.attributes.normal;
    const C = own ? g.attributes.color : null, M = own ? g.attributes.aMat : null;
    const [r, gg, b] = this._c;
    for (let i = 0; i < P.count; i++) {
      this.pos.push(P.getX(i), P.getY(i), P.getZ(i));
      this.nrm.push(N.getX(i), N.getY(i), N.getZ(i));
      if (C) this.col.push(C.getX(i), C.getY(i), C.getZ(i)); else this.col.push(r, gg, b);
      if (M) this.mat.push(M.getX(i), M.getY(i)); else this.mat.push(this._g, this._sh);
    }
    if (g !== geo) g.dispose();
    geo.dispose();
    return this;
  }
  box(w, h, d, at, rot) { return this.add(new THREE.BoxGeometry(w, h, d), at, rot); }
  /** Rounded box (vertices pushed toward an ellipsoid by `round` 0..1). */
  rbox(w, h, d, round = 0.4, at, rot) {
    const g = new THREE.BoxGeometry(1, 1, 1, 3, 3, 3), p = g.attributes.position;
    for (let i = 0; i < p.count; i++) {
      _v.set(p.getX(i), p.getY(i), p.getZ(i));
      const l = _v.length() || 1;
      _w.copy(_v).multiplyScalar(0.5 * Math.sqrt(3) / l * 0.82);
      _v.lerp(_w, round);
      p.setXYZ(i, _v.x * w, _v.y * h, _v.z * d);
    }
    g.computeVertexNormals();
    return this.add(g, at, rot);
  }
  /** Cylinder along local Y (rotate with rot; [Math.PI/2,0,0] lays it along Z). */
  cyl(rTop, rBottom, len, at, rot, sides = 12, open = false) { return this.add(new THREE.CylinderGeometry(rTop, rBottom, len, sides, 1, open), at, rot); }
  /** Tapered rod between two points a=[x,y,z] and b (r0 at a, r1 at b). */
  rod(a, b, r0, r1 = r0, sides = 10) {
    _v.set(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
    const len = _v.length(); if (len < 1e-5) return this;
    const g = new THREE.CylinderGeometry(r1, r0, len, sides, 1, false);
    _q.setFromUnitVectors(_up, _v.normalize());
    _p.set((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2);
    _m.compose(_p, _q, _s.setScalar(1));
    g.applyMatrix4(_m);
    return this.add(g);
  }
  /** Rods through a polyline of points with radii lerped r0 -> r1 (bow limbs, chains, hooks). */
  path(points, r0, r1 = r0, sides = 8, joints = true) {
    const n = points.length - 1;
    for (let i = 0; i < n; i++) {
      const ra = r0 + (r1 - r0) * (i / n), rb = r0 + (r1 - r0) * ((i + 1) / n);
      this.rod(points[i], points[i + 1], ra, rb, sides);
      if (joints && i > 0) this.sphere(ra * 1.02, points[i], null, sides, Math.max(4, sides >> 1));
    }
    return this;
  }
  cone(r, len, at, rot, sides = 12) { return this.add(new THREE.ConeGeometry(r, len, sides, 1), at, rot); }
  sphere(r, at, scale, ws = 12, hs = 8) { return this.add(new THREE.SphereGeometry(r, ws, hs), at, null, scale ?? 1); }
  /** Torus (ring) in the local XY plane; arc < 2π for partial rings. */
  torus(R, r, at, rot, arc = Math.PI * 2, seg = 24, sides = 8) { return this.add(new THREE.TorusGeometry(R, r, sides, seg, arc), at, rot); }
  /** Lathe around local Y: profile = [[radius, y], ...] bottom to top. */
  lathe(profile, at, rot, seg = 14) {
    const pts = profile.map(([r, y]) => new THREE.Vector2(Math.max(1e-4, r), y));
    return this.add(new THREE.LatheGeometry(pts, seg), at, rot);
  }
  oct(r, at, rot, scale) { return this.add(new THREE.OctahedronGeometry(r, 0), at, rot, scale); }
  /**
   * Bent tube through a path with a varying radius and smooth normals (crooked handles, twigs, cords, horns):
   * points [[x,y,z], ...]; radius: number | [r per point] | (t 0..1) => r; sides.
   * opts: smooth (Catmull-Rom subdivisions per span, 0 = straight spans), caps (true), squash (0..1: cross-section
   * scale along the frame normal, < 1 = a flat band), normals ([[x,y,z] per point]: frame normal hint, e.g. the
   * radial direction of a wrap; default: twist-free parallel transport), tipColor (css | rgb: colour lerped along
   * the tube), tipGlow (glow lerped along the tube), bump ((t, a) => radius factor: knots, ragged bark), shade
   * ((t, a) => colour factor: wood grain, patina; a = angle around the tube).
   */
  tube(points, radius = 0.01, sides = 8, { smooth = 0, caps = true, squash = 1, normals = null, tipColor = null, tipGlow = null, bump = null, shade = null } = {}) {
    let pts = points.map((p) => new THREE.Vector3(p[0], p[1], p[2]));
    if (pts.length < 2) return this;
    const n0 = pts.length - 1;
    let hint = normals ? normals.map((p) => new THREE.Vector3(p[0], p[1], p[2])) : null;
    if (smooth > 0 && pts.length > 2) {
      const div = n0 * smooth;
      pts = new THREE.CatmullRomCurve3(pts, false, 'centripetal').getPoints(div);
      if (hint) { const h = []; for (let i = 0; i <= div; i++) { const f = i / div * n0, a = Math.min(n0 - 1, Math.floor(f)); h.push(hint[a].clone().lerp(hint[a + 1], f - a)); } hint = h; }
    }
    const n = pts.length - 1;
    const rAt = (t) => (typeof radius === 'function' ? radius(t) : Array.isArray(radius)
      ? (() => { const f = t * (radius.length - 1), a = Math.min(radius.length - 2, Math.floor(f)); return radius.length < 2 ? radius[0] : radius[a] + (radius[a + 1] - radius[a]) * (f - a); })()
      : radius);
    const c0 = this._c, c1 = tipColor ? toRGB(tipColor).slice() : c0, g0 = this._g, g1 = tipGlow ?? g0;
    const P = [], C = [], M = [], idx = [];
    const T = new THREE.Vector3(), Tp = new THREE.Vector3(), N = new THREE.Vector3(), B = new THREE.Vector3(), q = new THREE.Quaternion();
    for (let i = 0; i <= n; i++) {
      const t = i / n;
      T.subVectors(pts[Math.min(n, i + 1)], pts[Math.max(0, i - 1)]).normalize();
      if (i === 0) {
        N.set(Math.abs(T.y) < 0.9 ? 0 : 1, Math.abs(T.y) < 0.9 ? 1 : 0, 0);
        N.addScaledVector(T, -N.dot(T)).normalize();
      } else { q.setFromUnitVectors(Tp, T); N.applyQuaternion(q); }
      Tp.copy(T);
      if (hint) { N.copy(hint[i]); N.addScaledVector(T, -N.dot(T)); if (N.lengthSq() < 1e-8) N.set(0, 1, 0); N.normalize(); }
      B.crossVectors(T, N).normalize();
      const r = rAt(t);
      for (let j = 0; j < sides; j++) {
        const a = j / sides * Math.PI * 2, k = bump ? bump(t, a) : 1;
        const cn = Math.cos(a) * r * k * squash, cb = Math.sin(a) * r * k, sk = shade ? shade(t, a) : 1;
        P.push(pts[i].x + N.x * cn + B.x * cb, pts[i].y + N.y * cn + B.y * cb, pts[i].z + N.z * cn + B.z * cb);
        C.push((c0[0] + (c1[0] - c0[0]) * t) * sk, (c0[1] + (c1[1] - c0[1]) * t) * sk, (c0[2] + (c1[2] - c0[2]) * t) * sk);
        M.push(g0 + (g1 - g0) * t, this._sh);
      }
    }
    for (let i = 0; i < n; i++) for (let j = 0; j < sides; j++) {
      const a = i * sides + j, b = i * sides + (j + 1) % sides, c = a + sides, d = b + sides;
      idx.push(a, c, b, b, c, d);
    }
    if (caps) {
      for (const e of [0, n]) {
        const base = P.length / 3, o = e * sides, t = e ? 1 : 0;
        P.push(pts[e].x, pts[e].y, pts[e].z);
        C.push(c0[0] + (c1[0] - c0[0]) * t, c0[1] + (c1[1] - c0[1]) * t, c0[2] + (c1[2] - c0[2]) * t); M.push(g0 + (g1 - g0) * t, this._sh);
        for (let j = 0; j < sides; j++) { if (e) idx.push(base, o + j, o + (j + 1) % sides); else idx.push(base, o + (j + 1) % sides, o + j); }
      }
    }
    const g = new THREE.BufferGeometry();
    g.setAttribute('position', new THREE.Float32BufferAttribute(P, 3));
    g.setAttribute('color', new THREE.Float32BufferAttribute(C, 3));
    g.setAttribute('aMat', new THREE.Float32BufferAttribute(M, 2));
    g.setIndex(idx);
    g.computeVertexNormals();
    return this.add(g, null, null, 1, true);
  }
  /**
   * Cord / band wound around an axis from a to b (binding wraps, leather grips): turns, radius R of the winding (number
   * or [R at a, R at b]), r = cord radius, opts: sides (5), squash (< 1 = flat band lying on the surface), seg (points
   * per turn, 10), phase (rad), tipColor.
   */
  coil(a, b, turns, R, r = 0.003, { sides = 5, squash = 1, seg = 10, phase = 0, tipColor = null } = {}) {
    const A = new THREE.Vector3(a[0], a[1], a[2]), D = new THREE.Vector3(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
    const len = D.length(); if (len < 1e-6) return this;
    D.multiplyScalar(1 / len);
    const U = new THREE.Vector3(Math.abs(D.y) < 0.9 ? 0 : 1, Math.abs(D.y) < 0.9 ? 1 : 0, 0); U.addScaledVector(D, -U.dot(D)).normalize();
    const V = new THREE.Vector3().crossVectors(D, U);
    const n = Math.max(2, Math.round(turns * seg)), pts = [], nr = [];
    const R0 = Array.isArray(R) ? R[0] : R, R1 = Array.isArray(R) ? R[1] : R;
    for (let i = 0; i <= n; i++) {
      const t = i / n, ang = phase + t * turns * Math.PI * 2, rr = R0 + (R1 - R0) * t;
      const cx = Math.cos(ang), sx = Math.sin(ang);
      const nx = U.x * cx + V.x * sx, ny = U.y * cx + V.y * sx, nz = U.z * cx + V.z * sx;
      pts.push([A.x + D.x * len * t + nx * rr, A.y + D.y * len * t + ny * rr, A.z + D.z * len * t + nz * rr]);
      nr.push([nx, ny, nz]);
    }
    return this.tube(pts, r, sides, { squash, normals: nr, tipColor });
  }
  /**
   * Feather blade along −Z from the origin of its frame (quill at z = 0, tip at z = −length), vanes across X, upper
   * side +Y: a bare quill, two tapered vanes (the leading one, −X, narrower by `asym`), a raised rachis, barbs swept
   * toward the tip (chevron rows with alternating tone and a serrated edge) and a few barb splits in the trailing
   * edge. {length, width (full, at the widest), asym 0..0.8, quill (bare fraction), tip 'point'|'round', camber (m,
   * vane droop), curve (m, tip sweep toward +X), segs, splits, rachis (css colour), tipColor, tipGlow, barb (forward
   * sweep of the barbs: tip-ward offset of a vane edge per metre of half-width), stripe (barb tone contrast 0..0.3),
   * serrate (edge notch 0..0.2), at, rot}. Vanes use the current colour / glow / shine (gradient toward tipColor / tipGlow).
   */
  feather({ length = 0.2, width = 0.05, asym = 0.35, quill = 0.14, tip = 'point', camber = 0.004, curve = 0, segs = 9, splits = 2, rachis = null, tipColor = null, tipGlow = null, barb = 0.55, stripe = 0.1, serrate = 0.08, at = null, rot = null, seed = 1 } = {}) {
    const c0 = this._c, c1 = tipColor ? toRGB(tipColor).slice() : c0, g0 = this._g, g1 = tipGlow ?? g0, sh = this._sh;
    const P = [], C = [], M = [], idx = [];
    let h = (seed * 9301 + 49297) % 233280;
    const rnd = () => { h = (h * 9301 + 49297) % 233280; return h / 233280; };
    const cuts = []; for (let i = 0; i < splits; i++) cuts.push(0.42 + 0.4 * rnd());
    const prof = (s) => {                       // vane half-width profile 0..1 along the feather
      if (s < quill) return 0;
      const u = (s - quill) / (1 - quill);
      const rise = Math.min(1, u / 0.22), fall = tip === 'round' ? Math.sqrt(Math.max(0, 1 - Math.pow(Math.max(0, (u - 0.72) / 0.28), 2))) : Math.pow(Math.max(0, 1 - Math.pow(Math.max(0, (u - 0.5) / 0.5), 1.6)), 0.8);
      return Math.sin(rise * Math.PI / 2) * fall;
    };
    const cols = [-1, -0.62, -0.26, 0, 0.26, 0.62, 1], NC = cols.length;
    for (let i = 0; i <= segs; i++) {
      const s = i / segs, w = prof(s) * width / 2, z = -length * s, bx = curve * s * s;
      let notch = 1;
      for (const c of cuts) notch = Math.min(notch, 0.8 + 0.2 * Math.min(1, Math.abs(s - c) / 0.04));
      const odd = i & 1, ser = 1 - serrate * odd * (w > 0 ? 1 : 0);
      for (let j = 0; j < NC; j++) {
        const u = cols[j], au = Math.abs(u), lead = u < 0;
        let half = lead ? w * (1 - asym) : w;
        if (au === 1) half *= ser * (lead ? 1 : notch);
        // barbs leave the rachis toward the tip: the outer vane runs ahead of the shaft (chevrons)
        const x = bx + u * half, y = (u === 0 ? camber * 0.9 : 0) - camber * 2.2 * u * u * (w > 0 ? 1 : 0);
        P.push(x, y, z - barb * au * half);
        const k = Math.min(1, s * 1.05), tone = (1 - 0.12 * au) * (1 + (odd ? -stripe : stripe * 0.5) * au);
        C.push((c0[0] + (c1[0] - c0[0]) * k) * tone, (c0[1] + (c1[1] - c0[1]) * k) * tone, (c0[2] + (c1[2] - c0[2]) * k) * (tone + 0.02 * au));
        M.push(g0 + (g1 - g0) * k * k, sh);
      }
      if (i < segs) for (let j = 0; j < NC - 1; j++) { const a = i * NC + j, b = a + 1, c = a + NC, d = c + 1; idx.push(a, c, b, b, c, d); }
    }
    const g = new THREE.BufferGeometry();
    g.setAttribute('position', new THREE.Float32BufferAttribute(P, 3));
    g.setAttribute('color', new THREE.Float32BufferAttribute(C, 3));
    g.setAttribute('aMat', new THREE.Float32BufferAttribute(M, 2));
    g.setIndex(idx);
    g.computeVertexNormals();
    const keep = this._c, kg = this._g, ks = this._sh;
    this.frame(at, rot, (b) => {
      b.add(g, null, null, 1, true);
      // rachis: a tapered shaft from the quill end to just short of the tip, riding on the ridge
      b.color(rachis || [Math.min(1, c0[0] * 1.5 + 0.15), Math.min(1, c0[1] * 1.5 + 0.15), Math.min(1, c0[2] * 1.5 + 0.15)]).shine(Math.max(sh, 0.45));
      const rp = [], rr = width * 0.045 + length * 0.004;
      for (let i = 0; i <= 5; i++) { const s = i / 5 * 0.96; rp.push([curve * s * s, camber * 0.9 * Math.min(1, s / Math.max(quill, 0.01)) + rr * 0.35, -length * s]); }
      b.tube(rp, [rr * 1.15, rr, rr * 0.8, rr * 0.55, rr * 0.3, rr * 0.12], 5, { tipGlow: g1 });
    });
    this._c = keep; this._g = kg; this._sh = ks;
    return this;
  }

  // ---------------------------------------------------------------- composite parts
  /**
   * Handle along Z centred at the grip: {length=0.24, r=0.017, z=0 (centre), wrap: css colour for diagonal bands, pommel: r}.
   * Uses the current colour for the core.
   */
  grip({ length = 0.24, r = 0.017, z = 0, wrap = null, bands = 7, pommel = 0 } = {}) {
    this.cyl(r, r * 1.05, length, [0, 0, z], [Math.PI / 2, 0, 0], 10);
    if (wrap) {
      const keep = this._c, g = this._g, sh = this._sh;
      this.color(wrap).glow(0).shine(0.15);
      for (let i = 0; i < bands; i++) {
        const zz = z - length / 2 + (i + 0.5) * length / bands;
        this.torus(r * 1.02, r * 0.28, [0, 0, zz], [0.35, 0, 0], Math.PI * 2, 12, 5);
      }
      this._c = keep; this._g = g; this._sh = sh;
    }
    if (pommel) this.sphere(pommel, [0, 0, z + length / 2 + pommel * 0.6], [1, 1, 0.8]);
    return this;
  }
  /**
   * Blade along −Z with the cutting edge toward −Y: {length, width, thick, start (z where it begins, ≤0),
   * curve (spine rise at the tip, m), tip (tip length), edge (css colour of the edge bevel), edgeGlow, edgeFrac,
   * double (two-edged)}. The body uses the current colour/shine.
   */
  blade({ length = 0.8, width = 0.032, thick = 0.007, start = -0.02, curve = 0, tip = 0.08, edge = null, edgeGlow = 0.6, edgeFrac = 0.22, double = false, segs = 14 } = {}) {
    const body = this._c, bodySh = this._sh, bodyG = this._g;
    const edgeC = edge ? toRGB(edge) : body;
    const st = [];
    for (let i = 0; i <= segs; i++) {
      const s = i / segs, z = start - s * length;
      const lift = curve * s * s;
      let w = width * (1 - 0.25 * s);
      const tipK = length > 0 ? Math.max(0, (s * length - (length - tip)) / Math.max(tip, 1e-4)) : 0;
      const top = double ? lift + w / 2 * (1 - tipK) : lift;
      const bot = double ? lift - w / 2 * (1 - tipK) : lift - w * (1 - tipK * tipK * 0.98);
      const t = thick * (1 - 0.6 * s) * (1 - tipK * 0.9);
      st.push({ z, top, bot, t, bev: bot + (top - bot) * edgeFrac, bevT: top - (top - bot) * edgeFrac });
    }
    const P = [], C = [], M = [];
    const tri = (a, b, c, col, g, sh) => { P.push(...a, ...b, ...c); for (let k = 0; k < 3; k++) { C.push(...col); M.push(g, sh); } };
    const quad = (a, b, c, d, col, g, sh) => { tri(a, b, c, col, g, sh); tri(a, c, d, col, g, sh); };
    for (let i = 0; i < segs; i++) {
      const A = st[i], B = st[i + 1];
      for (const sx of [-1, 1]) {
        // body face: spine (or upper bevel for double) down to the edge bevel line
        const topA = double ? A.bevT : A.top, topB = double ? B.bevT : B.top;
        const fa = [sx * A.t / 2, topA, A.z], fb = [sx * B.t / 2, topB, B.z], fc = [sx * B.t / 2, B.bev, B.z], fd = [sx * A.t / 2, A.bev, A.z];
        if (sx > 0) quad(fa, fb, fc, fd, body, bodyG, bodySh); else quad(fa, fd, fc, fb, body, bodyG, bodySh);
        // lower edge bevel (glowing strip)
        const ea = [sx * A.t / 2, A.bev, A.z], eb = [sx * B.t / 2, B.bev, B.z], ec = [0, B.bot, B.z], ed = [0, A.bot, A.z];
        if (sx > 0) quad(ea, eb, ec, ed, edgeC, edgeGlow, 0.95); else quad(ea, ed, ec, eb, edgeC, edgeGlow, 0.95);
        if (double) {
          const ua = [sx * A.t / 2, A.bevT, A.z], ub = [sx * B.t / 2, B.bevT, B.z], uc = [0, B.top, B.z], ud = [0, A.top, A.z];
          if (sx > 0) quad(ud, uc, ub, ua, edgeC, edgeGlow, 0.95); else quad(ud, ua, ub, uc, edgeC, edgeGlow, 0.95);
        }
      }
      if (!double) {   // flat spine
        quad([-A.t / 2, A.top, A.z], [A.t / 2, A.top, A.z], [B.t / 2, B.top, B.z], [-B.t / 2, B.top, B.z], body, bodyG, bodySh);
      }
    }
    const g = new THREE.BufferGeometry();
    g.setAttribute('position', new THREE.Float32BufferAttribute(P, 3));
    g.computeVertexNormals();
    if (this._frame) g.applyMatrix4(this._frame);
    const N = g.attributes.normal, PP = g.attributes.position;
    for (let i = 0; i < P.length / 3; i++) {
      this.pos.push(PP.getX(i), PP.getY(i), PP.getZ(i));
      this.nrm.push(N.getX(i), N.getY(i), N.getZ(i));
      this.col.push(C[i * 3], C[i * 3 + 1], C[i * 3 + 2]); this.mat.push(M[i * 2], M[i * 2 + 1]);
    }
    g.dispose();
    return this;
  }
  /**
   * Bow for an AIM_HOLD def: the stave stands along ±Y (upright while aiming level), the limbs bend back toward
   * the archer (+Z) with recurved tips, and the riser's handle runs diagonally along the fist channel so the
   * realistic fist closes on it (limb roots set forward / back of the hand, blending into the stave line):
   * {height=1.5, depth=0.12 (limb sweep), r=0.016, tipR=0.008, tipColor, grip (handle radius)}. Tips stay at
   * [0, ±height/2, depth − 0.075]; they are returned in this.bowTips = {top, bottom} (for the dynamic string).
   */
  bow({ height = 1.5, depth = 0.12, r = 0.017, tipR = 0.008, tipColor = null, segs = 7, grip = r * 1.12 } = {}) {
    const half = height / 2, tips = {};
    const gt = fistPoint(-0.05), gb = fistPoint(0.055);                    // handle ends (thumb / little finger)
    for (const sy of [1, -1]) {
      const g0 = sy > 0 ? gt : gb, y0 = sy * 0.095, z0 = sy > 0 ? -0.042 : 0.042;
      const pts = [[g0[0], g0[1], g0[2]]];
      for (let i = 0; i <= segs; i++) {
        const s = i / segs, y = y0 + s * (sy * half - y0);
        const z = z0 * (1 - s) * (1 - s) + depth * s * s - (s > 0.85 ? (s - 0.85) * 0.5 : 0);     // bend back, then recurve
        pts.push([0, y, z]);
      }
      this.path(pts, r * 1.25, tipR * 1.4, 8);
      const last = pts[pts.length - 1];
      if (tipColor) { const k = this._c, g = this._g, sh = this._sh; this.color(tipColor).shine(0.8); this.cone(tipR * 1.6, 0.05, [0, last[1] + sy * 0.02, last[2]], sy > 0 ? null : [Math.PI, 0, 0], 8); this._c = k; this._g = g; this._sh = sh; }
      tips[sy > 0 ? 'top' : 'bottom'] = [0, last[1], last[2]];
    }
    this.rod(gt, gb, grip, grip, 10);                                        // riser handle in the fist
    this.sphere(r * 1.3, [0, 0.095, -0.042], null, 8, 6); this.sphere(r * 1.3, [0, -0.095, 0.042], null, 8, 6);
    this.bowTips = tips;
    return this;
  }
  /**
   * Potion flask for a NECK_HOLD def (standing on +Y): round bulb below y 0.1, a slender neck y 0.1..0.19 that the
   * fist closes on, lip and cork above (y 0.19..0.23, out of the top of the fist):
   * {r=0.045 (bulb), neck=0.0135 (radius), liquid, liquidGlow, glass, cork}.
   */
  flask({ r = 0.045, neck = 0.0135, liquid = '#7fe08a', liquidGlow = 0.5, glass = '#d8f0ff', cork = '#8a6a44' } = {}) {
    const k = this._c, g = this._g, sh = this._sh;
    const top = 0.1, y0 = top - 1.9 * r;                                     // bulb from y0 up to the shoulder at `top`
    this.color(liquid).glow(liquidGlow).shine(0.9);
    this.lathe([[0.001, y0], [r * 0.62, y0 + r * 0.06], [r * 0.95, y0 + r * 0.55], [r, y0 + r * 0.95], [r * 0.9, y0 + r * 1.4], [r * 0.55, y0 + r * 1.75], [neck * 1.25, top]], null, null, 16);
    this.color(glass).glow(0.1).shine(0.85);
    this.lathe([[neck * 1.25, top - 0.004], [neck * 1.02, top + 0.02], [neck, 0.18], [neck * 1.3, 0.188], [neck * 1.35, 0.196], [neck * 1.05, 0.2]], null, null, 12);
    this.color(cork).glow(0).shine(0.1);
    this.cyl(neck * 1.12, neck * 0.95, 0.032, [0, 0.212, 0], null, 8);
    this._c = k; this._g = g; this._sh = sh;
    return this;
  }
  /**
   * Scroll held like a baton: the lower rod end sits in the fist (along Z), the paper roll stands out of the top
   * of the fist (−Z) and a sheet unfurls from it toward the palm side (−X, toward the other hand; mirrorLeft
   * flips it). The held model keeps its shape while unrolling (feedback: ground marker, haptics, sound).
   * {w (roll length), r (roll radius), sheet (unrolled flap), paper, knob, ink}.
   */
  scroll({ w = 0.2, r = 0.022, sheet = 0.12, paper = '#efe2c0', knob = '#8a5a2a', ink = null } = {}) {
    const k = this._c, g = this._g, sh = this._sh;
    const z0 = -0.06, z1 = z0 - w, zc = (z0 + z1) / 2;
    this.color(knob).shine(0.45);
    this.cyl(0.0125, 0.0135, 0.12, [0, 0, 0.0], [Math.PI / 2, 0, 0], 10);          // wooden rod through the fist
    this.sphere(0.017, [0, 0, 0.065], [1, 1, 0.8], 10, 6);                          // end knob under the little finger
    this.cyl(r * 1.2, r * 1.2, 0.01, [0, 0, z0 + 0.004], [Math.PI / 2, 0, 0], 12);   // roller discs
    this.cyl(r * 1.2, r * 1.2, 0.01, [0, 0, z1 - 0.004], [Math.PI / 2, 0, 0], 12);
    this.sphere(r * 0.7, [0, 0, z1 - 0.016], [1, 1, 0.8], 10, 6);                   // top knob
    this.color(paper).glow(0).shine(0.05);
    this.cyl(r, r, w, [0, 0, zc], [Math.PI / 2, 0, 0], 14);
    if (sheet > 0) {
      this.box(sheet, 0.0025, w * 0.94, [-(r * 0.6 + sheet / 2), r * 0.75, zc]);
      this.cyl(r * 0.45, r * 0.45, w * 0.94, [-(r * 0.6 + sheet), r * 0.75 - r * 0.4, zc], [Math.PI / 2, 0, 0], 10);   // curl at the free edge
    }
    if (ink && sheet > 0) {
      this.color(ink).glow(0.9);
      for (let i = 0; i < 3; i++) this.box(0.006, 0.002, w * 0.6, [-(r * 0.6 + sheet * (0.28 + i * 0.22)), r * 0.75 + 0.002, zc]);
    }
    this._c = k; this._g = g; this._sh = sh;
    return this;
  }
  /** Rune tablet / stamp: a stone slab with glowing grooves on its −Z face: {w, h, d, rune (css), at}. */
  tablet({ w = 0.09, h = 0.12, d = 0.03, rune = '#7df0c2', at = [0, 0.02, -0.06] } = {}) {
    this.rbox(w, h, d, 0.25, at);
    const k = this._c, g = this._g, sh = this._sh;
    this.color(rune).glow(1).shine(0.2);
    const z = at[2] - d / 2 - 0.001;
    this.torus(Math.min(w, h) * 0.3, 0.004, [at[0], at[1], z], null, Math.PI * 1.6, 20, 4);
    this.box(0.006, h * 0.5, 0.003, [at[0], at[1], z]);
    this._c = k; this._g = g; this._sh = sh;
    return this;
  }
  /** Staff / wand along −Z from the grip with an ornament head: {length, r, head:'crystal'|'orb'|'ring', headColor, glow}. */
  staff({ length = 0.4, r = 0.012, head = 'crystal', headColor = '#9fe8ff', headGlow = 1, back = 0.12 } = {}) {
    this.rod([0, 0, back], [0, 0, -length], r * 1.1, r * 0.8, 8);
    const k = this._c, g = this._g, sh = this._sh;
    this.color(headColor).glow(headGlow).shine(0.9);
    const z = -length - 0.03;
    if (head === 'orb') this.sphere(r * 2.6, [0, 0, z]);
    else if (head === 'ring') { this.torus(r * 3, r * 0.6, [0, 0, z], null); this.sphere(r * 1.4, [0, 0, z]); }
    else this.oct(r * 2.4, [0, 0, z - 0.01], [Math.PI / 2, 0, 0], [0.8, 1.6, 0.8]);
    this._c = k; this._g = g; this._sh = sh;
    return this;
  }

  /** Merge everything into one Mesh with the shared material. */
  build(name = 'arsenal-model') {
    const g = new THREE.BufferGeometry();
    g.setAttribute('position', new THREE.Float32BufferAttribute(this.pos, 3));
    g.setAttribute('normal', new THREE.Float32BufferAttribute(this.nrm, 3));
    g.setAttribute('color', new THREE.Float32BufferAttribute(this.col, 3));
    g.setAttribute('aMat', new THREE.Float32BufferAttribute(this.mat, 2));
    g.computeBoundingSphere();
    const mesh = new THREE.Mesh(g, modelMaterial());
    mesh.name = name;
    mesh.frustumCulled = false;
    return mesh;
  }
  get vertexCount() { return this.pos.length / 3; }
}

/** def.model factory: makeModel((b, def) => { ... }) -> (THREE, def) => Mesh (built once, cached by Spells; bakes def.modelOffset.yaw). */
export function makeModel(fn) {
  return function model(T, def) {
    const b = new ModelBuilder();
    const yaw = def?.modelOffset?.yaw;
    if (yaw) b.frame(null, [0, yaw, 0], (bb) => fn(bb, def)); else fn(b, def);
    return b.build(`arsenal-${def?.id || 'model'}`);
  };
}
