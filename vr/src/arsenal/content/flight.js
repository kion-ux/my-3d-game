// Flight (see docs/ARSENAL-IMPL.md; the shared flight helper and the flight() archetype live in lib/flight.js):
//   sky_wings    天翔の翼  spell: free flight on large feathered wings of light (fly where the hand points / you look)
//   witch_broom  魔女の箒  tool: fast broom flight (cannot hover), the broom moves from the hand under the rider
// Only the LOCAL player flies (lib/flight.js writes the Player motion API); AI casters press to no effect. What others
// see is a replicated "worn" entity per flier (flight() casts {fly: 1} at the press and every 2 s, {fly: 0} at the end):
// the wings are ONE mesh worn on the back, the ridden broom is the broom mesh under the seat plus its swinging lantern.
// Local player: those meshes are parented to rig.dolly (bodyFrame().parent), so they never trail the camera.
// Deviations from docs/arsenal.json (both defs):
//   - usesGrip: the hand's grip button (desktop: E / Q) brakes: sky_wings hovers in place, witch_broom drops to its
//     minimum air speed. On desktop this is the only way to hover with the wings (the spec's "hand pulled in").
//   - desktop witch_broom: 14 m/s, 20 m/s with Shift (the spec gives no desktop numbers).
//   - a look / hand within ~3 degrees of the horizon flies level (helper `level`), so long crossings hold their height.
//   - sky_wings eases at 3/s (the spec gives no rate). Above ~2.5 m/s both TURN the travel direction (speed kept
//     through a turn; sky_wings at most 2.4 rad/s, witch_broom 1.4 rad/s) instead of easing the velocity vector, so a
//     sharp turn does not bleed the speed away.
//   - level flight skims 1.2 m over the ground (helper `skim`): a level take-off rises off the ground and follows it.
//   - the feather-fall after the release lasts until landing (3 / 2.5 s at 3 m/s as specified, then at most 8 m/s):
//     a release at the 45 m ceiling never ends in fall damage.
//   - the ceiling is 45 m above the highest ground within 22 m (eased down), so flying off a cliff does not dive.
//   - witch_broom steers with the hand's aim ray in VR ("fly along the handle": while riding, the handle you see is the
//     ridden broom, which points where you steer); "twist the wrist to bank": the twist since the trigger was pressed
//     turns the heading up to 0.75 rad to that side and rolls the ridden broom with it. The held broom is carried
//     upright like a staff (a broom whose handle ran back from the fist through the body would pass through the camera
//     in every dive).
import * as THREE from 'three';
import {
  makeModel, ModelBuilder, modelMaterial, desktop, isLocalPlayer, burst, show, hapticPulse, rollOf,
  clamp, clamp01, lerp, flightCfg, flight, wrapPi,
} from '../lib/index.js';

const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3(), _n = new THREE.Vector3();
const _p = new THREE.Vector3(), _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion();
const YAXIS = new THREE.Vector3(0, 1, 0), DOWN = new THREE.Vector3(0, -1, 0);
const TAU = Math.PI * 2;
const smooth = (t) => { t = clamp01(t); return t * t * (3 - 2 * t); };
const damp = (rate, dt) => 1 - Math.exp(-rate * dt);

// ===================================================================================== WINGS of light
// One indexed mesh holds BOTH wings (1 draw call, ~4.4k triangles): per wing a glowing three-bone arm (humerus,
// forearm, hand) with shoulder / elbow / wrist joints and 125 separate feather blades in rows: 10 primaries on the
// hand, 13 secondaries on the forearm, 5 tertials, greater / median / lesser coverts above, underwing coverts below,
// scapulars over the shoulder and a 3-feather alula at the wrist. Every blade has a bare quill, two tapered vanes
// (the leading one narrower) and a rachis ridge; barbs, the rachis line and the glow toward the tips are shaded
// procedurally. Vertices store their feather-local position plus where the feather is rooted on which bone and its
// angle to that bone spread / folded; the vertex shader poses them from a handful of uniforms (bone chain in the
// wing plane, the plane's span / trailing axes, beat, fold), so beating, gliding, folding and banking cost nothing
// on the CPU but ~40 trig calls per frame.
//   wing plane: a = out along the span from the shoulder, b = toward the trailing edge; n = out of the upper side
//   mesh space: +x right, +y up, +z back (the mesh sits between the shoulder blades, yawed with the torso)
const WG = {
  len: [0.36, 0.5, 0.36],            // humerus, forearm, hand (m)
  spread: [-0.5, 0.05, 0.42],        // bone angles in the wing plane (rad from +a toward +b), wings spread
  fold: [1.45, -0.95, 1.75],         //   ... folded (a Z: elbow down, wrist up at the shoulder, hand down)
  span: 1.85, root: [0.085, 0.03, 0.045], layer: 0.007,
  beat: 2.0, timeout: 3.6,           // heartbeat of the replicated wings (s) / how long they last without one
};
const WING_COL = new THREE.Color('#bfe8ff');

let _wingGeo = null;
function wingsGeometry() {
  if (_wingGeo) return _wingGeo;
  const P = [], R = [], A = [], I = [], idx = [];
  let seed = 7;
  const rnd = () => { seed = (seed * 16807) % 2147483647; return seed / 2147483647; };
  // vane half-width profile along the feather: bare quill, quick rise, long body, pointed (round 0) or round (1) tip
  const prof = (u, round) => {
    if (u <= 0.07) return 0;
    const rise = Math.sin(Math.min(1, (u - 0.07) / 0.2) * Math.PI / 2);
    const k0 = 0.5 + 0.28 * round, x = u <= k0 ? 0 : (u - k0) / (1 - k0);
    return rise * Math.pow(Math.max(0, 1 - Math.pow(x, 1.5 + 1.5 * round)), 0.6 + 0.25 * round);
  };
  const feather = (side, bone, d, off, layer, relS, relF, L, W, asym, round, segs, glowK) => {
    const base = P.length / 3, r = rnd();
    const wl = W * 0.5 * (1 - asym), wt = W * 0.5 * (1 + asym);
    for (let i = 0; i <= segs; i++) {
      const u = i / segs, p = prof(u, round), s = u * L;
      for (let j = -1; j <= 1; j++) {
        const w = j < 0 ? -wl * p : j > 0 ? wt * p : 0;
        // shingle tilt (the trailing vane tucks under its neighbour) and the rachis riding on a low ridge
        P.push(w, -0.09 * w + (j === 0 ? 0.0035 * Math.min(1, p * 3) : 0), s);
        R.push(bone, d, off, layer * WG.layer);
        A.push(relS, relF, side, r);
        I.push(u, j, glowK, L);
      }
      if (i < segs) { const a = base + i * 3; idx.push(a, a + 3, a + 1, a + 1, a + 3, a + 4, a + 1, a + 4, a + 2, a + 2, a + 4, a + 5); }
    }
  };
  // a row of n feathers along a bone; s / f = absolute angle spread / folded, values [first, last] are lerped
  const row = (side, bone, n, o) => {
    for (let i = 0; i < n; i++) {
      const t = n > 1 ? i / (n - 1) : 0.5;
      const mx = (v) => (Array.isArray(v) ? v[0] + (v[1] - v[0]) * t : v);
      const L = (mx(o.len) + (o.bulge || 0) * Math.sin(Math.PI * t)) * (1 + (rnd() - 0.5) * 0.07);
      feather(side, bone, mx(o.d), mx(o.off ?? 0), o.layer ?? 0, mx(o.s) - WG.spread[bone] + (rnd() - 0.5) * 0.035,
        mx(o.f) - WG.fold[bone] + (rnd() - 0.5) * 0.05, L, mx(o.w), o.asym ?? 0.1, o.round ?? 1, o.segs ?? 4, o.glow ?? 0.5);
    }
  };
  const bone = (side, k, r0, r1) => {
    const L = WG.len[k], base = P.length / 3, rings = 3, sides = 6;
    for (let i = 0; i <= rings; i++) {
      const u = i / rings, rr = r0 + (r1 - r0) * u;
      for (let j = 0; j < sides; j++) {
        const a = j / sides * TAU;
        P.push(Math.cos(a) * rr, Math.sin(a) * rr, u * L); R.push(k, 0, 0, 0); A.push(0, 0, side, 0.5); I.push(u, Math.cos(a), 2, L);
      }
    }
    for (let i = 0; i < rings; i++) for (let j = 0; j < sides; j++) {
      const a = base + i * sides + j, b = base + i * sides + (j + 1) % sides;
      idx.push(a, a + sides, b, b, a + sides, b + sides);
    }
  };
  const joint = (side, k, d, r) => {
    const base = P.length / 3, ws = 6, hs = 4;
    for (let i = 0; i <= hs; i++) {
      const ph = i / hs * Math.PI;
      for (let j = 0; j < ws; j++) {
        const th = j / ws * TAU;
        P.push(r * Math.sin(ph) * Math.cos(th), r * Math.sin(ph) * Math.sin(th), r * Math.cos(ph));
        R.push(k, d, 0, 0); A.push(0, 0, side, 0.5); I.push(0.5, Math.cos(th) * Math.sin(ph), 2, r);
      }
    }
    for (let i = 0; i < hs; i++) for (let j = 0; j < ws; j++) {
      const a = base + i * ws + j, b = base + i * ws + (j + 1) % ws;
      idx.push(a, a + ws, b, b, a + ws, b + ws);
    }
  };
  for (const side of [1, -1]) {
    // ---- flight feathers (layer 0)
    row(side, 2, 10, { d: [0.03, 0.36], s: [1.28, 0.2], f: [1.6, 1.74], len: [0.6, 0.7], bulge: 0.16, w: [0.125, 0.1], asym: 0.42, round: 0.1, segs: 8, glow: 0.95 });   // primaries
    row(side, 1, 13, { d: [0.02, 0.49], s: [1.62, 1.36], f: [1.48, 1.62], len: [0.44, 0.58], w: 0.14, asym: 0.12, round: 0.85, segs: 6, glow: 0.7 });               // secondaries
    row(side, 0, 5, { d: [0.06, 0.34], s: [2.05, 1.7], f: [1.75, 1.55], len: [0.3, 0.43], w: 0.13, asym: 0.05, round: 1, segs: 5, glow: 0.55 });                    // tertials
    // ---- coverts above, row over row toward the leading edge
    row(side, 2, 9, { d: [0.02, 0.33], off: -0.004, layer: 1, s: [1.22, 0.3], f: [1.62, 1.72], len: [0.26, 0.3], w: 0.085, asym: 0.3, round: 0.5, segs: 4, glow: 0.45 });   // greater primary coverts
    row(side, 1, 13, { d: [0.02, 0.49], off: -0.002, layer: 1, s: [1.6, 1.38], f: [1.5, 1.6], len: [0.25, 0.28], w: 0.1, round: 1, segs: 4, glow: 0.4 });                   // greater secondary coverts
    row(side, 1, 12, { d: [0.0, 0.5], off: -0.006, layer: 2, s: [1.62, 1.34], f: [1.5, 1.62], len: [0.15, 0.17], w: 0.085, round: 1, segs: 3, glow: 0.3 });                 // median coverts
    row(side, 0, 6, { d: [0.05, 0.36], off: -0.004, layer: 2, s: [2.0, 1.7], f: [1.75, 1.55], len: [0.17, 0.2], w: 0.09, round: 1, segs: 3, glow: 0.3 });
    row(side, 1, 12, { d: [0.01, 0.49], off: -0.012, layer: 3, s: [1.66, 1.3], f: [1.5, 1.64], len: 0.095, w: 0.066, round: 1, segs: 3, glow: 0.2 });                        // lesser coverts
    row(side, 0, 7, { d: [0.02, 0.35], off: -0.012, layer: 3, s: [2.1, 1.7], f: [1.8, 1.55], len: 0.105, w: 0.07, round: 1, segs: 3, glow: 0.2 });
    row(side, 2, 7, { d: [0.02, 0.3], off: -0.008, layer: 3, s: [1.15, 0.4], f: [1.62, 1.72], len: [0.1, 0.075], w: 0.055, asym: 0.2, round: 0.8, segs: 3, glow: 0.25 });
    row(side, 0, 5, { d: [0.0, 0.16], off: 0.012, layer: 4, s: [2.35, 1.95], f: [1.95, 1.7], len: [0.2, 0.28], w: 0.1, round: 1, segs: 4, glow: 0.3 });                      // scapulars
    row(side, 2, 3, { d: [0.0, 0.035], off: -0.014, layer: 4, s: [0.62, 0.46], f: [1.72, 1.7], len: [0.15, 0.2], w: 0.05, asym: 0.3, round: 0.2, segs: 4, glow: 0.6 });     // alula
    // ---- underwing coverts (lower side)
    row(side, 1, 10, { d: [0.02, 0.48], off: -0.002, layer: -1, s: [1.6, 1.38], f: [1.5, 1.6], len: [0.22, 0.25], w: 0.11, round: 1, segs: 3, glow: 0.3 });
    row(side, 2, 7, { d: [0.02, 0.32], off: -0.002, layer: -1, s: [1.2, 0.35], f: [1.62, 1.72], len: [0.2, 0.22], w: 0.085, asym: 0.25, round: 0.6, segs: 3, glow: 0.35 });
    row(side, 0, 5, { d: [0.04, 0.34], off: -0.002, layer: -1, s: [2.0, 1.7], f: [1.75, 1.55], len: [0.2, 0.24], w: 0.11, round: 1, segs: 3, glow: 0.3 });
    row(side, 1, 9, { d: [0.02, 0.48], off: -0.01, layer: -2, s: [1.62, 1.34], f: [1.5, 1.62], len: 0.11, w: 0.075, round: 1, segs: 3, glow: 0.2 });
    // ---- the arm of light
    bone(side, 0, 0.02, 0.016); bone(side, 1, 0.016, 0.0125); bone(side, 2, 0.0125, 0.005);
    joint(side, 0, 0, 0.036); joint(side, 1, 0, 0.026); joint(side, 2, 0, 0.022); joint(side, 2, WG.len[2], 0.012);
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.Float32BufferAttribute(P, 3));
  g.setAttribute('aRoot', new THREE.Float32BufferAttribute(R, 4));
  g.setAttribute('aAng', new THREE.Float32BufferAttribute(A, 4));
  g.setAttribute('aInfo', new THREE.Float32BufferAttribute(I, 4));
  g.setIndex(idx);
  // the shader moves every vertex: a fixed sphere around the back covers any pose
  g.boundingSphere = new THREE.Sphere(new THREE.Vector3(0, 0, 0.3), 2.8);
  g.boundingBox = new THREE.Box3(new THREE.Vector3(-2.8, -2.8, -2.5), new THREE.Vector3(2.8, 2.8, 3.1));
  _wingGeo = g;
  return g;
}

const WING_VS = /* glsl */`
#include <common>
#include <fog_pars_vertex>
attribute vec4 aRoot;       // bone (0..2), distance along it (m), offset across it (m, + = trailing side), height off the plane (m)
attribute vec4 aAng;        // angle to the bone: spread, folded (rad); side (+1 right, -1 left); random 0..1
attribute vec4 aInfo;       // u along the feather 0..1, v across -1..1, glow share (>1.5: bone / joint), length (m)
uniform vec4 uBone[6];      // per side x 3 bones: origin (a, b), unit direction (a, b)
uniform vec3 uAx[2];        // span axis of each wing (mesh space)
uniform vec3 uBx[2];        // trailing axis of each wing
uniform vec4 uFlap[2];      // dihedral (rad), beat amplitude (rad), beat phase (rad), feather flex
uniform vec4 uPose;         // fold right, fold left, flutter, time
uniform vec3 uRoot;         // shoulder joint (x mirrored per side)
varying vec4 vInfo;
varying vec3 vMisc;
varying vec3 vView;
void main() {
  float sg = aAng.z;
  int si = sg > 0.0 ? 0 : 1;
  float fold = si == 0 ? uPose.x : uPose.y;
  vec4 bone = uBone[si * 3 + int(aRoot.x + 0.5)];
  vec2 bd = bone.zw, bp = vec2(-bd.y, bd.x);
  vec2 root = bone.xy + bd * aRoot.y + bp * aRoot.z;
  float rel = mix(aAng.x, aAng.y, fold) + uPose.z * 0.045 * sin(uPose.w * 11.0 + aAng.w * 40.0) * aInfo.x * (1.0 - fold);
  float cr = cos(rel), sr = sin(rel);
  vec2 fd = bd * cr + bp * sr, fp = vec2(-fd.y, fd.x);
  vec2 q = root + fd * position.z + fp * position.x;
  vec4 fl = uFlap[si];
  float span = clamp(q.x / ${WG.span.toFixed(2)}, 0.0, 1.15);
  float ph = fl.z - 1.15 * span;
  float psi = fl.x + fl.y * sin(ph) * (0.3 + 0.7 * span);
  // camber, and the vanes / tips trailing behind the beat
  float n = aRoot.w + position.y - 0.14 * q.y * q.y - fl.w * cos(ph) * (0.35 * max(q.y, 0.0) + 0.25 * span * span);
  float cp = cos(psi), sp = sin(psi);
  vec3 A = uAx[si], B = uBx[si], N = cross(B, A) * sg;
  vec3 P = vec3(uRoot.x * sg, uRoot.y, uRoot.z) + B * q.y + (A * cp + N * sp) * q.x + (N * cp - A * sp) * n;
  vec4 mvPosition = modelViewMatrix * vec4(P, 1.0);
  vInfo = aInfo;
  vMisc = vec3(aAng.w, aRoot.w, span);
  vView = mvPosition.xyz;
  gl_Position = projectionMatrix * mvPosition;
  #include <fog_vertex>
}`;
const WING_FS = /* glsl */`
#include <common>
#include <fog_pars_fragment>
uniform vec3 uColor;
uniform float uFade;
uniform vec2 uNear;         // fade-in distance from the eye (m): the wearer's own wings never wall off the view
varying vec4 vInfo;
varying vec3 vMisc;
varying vec3 vView;
void main() {
  float u = vInfo.x, v = vInfo.y, av = abs(v);
  float dith = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
  // nothing of the wings is drawn against the eyes; they grow from the shoulders outward while fading in
  float alpha = uFade * smoothstep(uNear.x, uNear.y, length(vView));
  alpha *= clamp((uFade * 2.4 - vMisc.z - 0.2 * u) * 2.0, 0.0, 1.0);
  vec3 nrm = normalize(cross(dFdx(vView), dFdy(vView)));
  float ndv = abs(dot(nrm, normalize(vView)));
  vec3 col;
  if (vInfo.z > 1.5) {
    col = mix(uColor, vec3(1.0), 0.55) * (1.05 + 0.5 * (1.0 - ndv));
  } else {
    float gk = vInfo.z;
    float bq = u * vInfo.w * 120.0 - av * 3.5;
    float barb = sin(bq * 6.2831853) * clamp(1.0 - fwidth(bq) * 1.8, 0.0, 1.0);
    // pearly roots, light gathering toward the tips: the flight feathers burn sky-blue, the coverts stay paler
    float gl = pow(u, 1.35) * (0.3 + 0.7 * gk);
    col = mix(vec3(0.78, 0.83, 0.95), vec3(0.34, 0.7, 1.0), gl);
    col *= 1.0 + 0.08 * barb;
    // vane edges: a darker margin that turns into a blue rim of light toward the tip (keeps the blades apart)
    float edge = smoothstep(0.5, 1.0, av);
    col = mix(col, col * 0.62, edge * (1.0 - u));
    col = mix(col, vec3(0.42, 0.78, 1.0) * 1.25, edge * u * 0.55);
    col *= v > 0.0 ? 0.92 : 1.0;                               // trailing vane in its neighbour's shade
    col *= mix(0.62, 1.0, smoothstep(0.05, 0.5, u));           // roots lie under the next row
    col *= 0.92 + 0.16 * vMisc.x;                              // per-feather tone
    col = mix(col, vec3(1.0), smoothstep(0.085, 0.02, av) * (0.45 + 0.4 * u));   // rachis, a bright filament
    vec3 L = normalize((viewMatrix * vec4(0.35, 0.85, 0.4, 0.0)).xyz);
    col *= 0.74 + 0.26 * abs(dot(nrm, L));                     // mostly their own light
    // glowing tips, a back-lit rim
    col += vec3(0.3, 0.66, 1.0) * pow(u, 3.0) * 0.85 * gk + uColor * pow(1.0 - ndv, 3.0) * 0.3;
    alpha *= 1.0 - 0.5 * smoothstep(0.88, 1.0, u) * gk;        // airy tips
  }
  if (alpha < dith) discard;
  gl_FragColor = vec4(col, 1.0);
  #include <colorspace_fragment>
  #include <fog_fragment>
}`;

const _wingPool = [];
/** A wings instance (mesh + its own uniforms); instances are pooled and never disposed. */
function wingsAcquire() {
  let w = _wingPool.pop();
  if (!w) {
    const v4 = (n) => { const a = []; for (let i = 0; i < n; i++) a.push(new THREE.Vector4()); return a; };
    const v3 = (n) => { const a = []; for (let i = 0; i < n; i++) a.push(new THREE.Vector3()); return a; };
    const mat = new THREE.ShaderMaterial({
      uniforms: {
        ...THREE.UniformsUtils.clone(THREE.UniformsLib.fog),
        uBone: { value: v4(6) }, uAx: { value: v3(2) }, uBx: { value: v3(2) }, uFlap: { value: v4(2) }, uPose: { value: new THREE.Vector4() },
        uRoot: { value: new THREE.Vector3(WG.root[0], WG.root[1], WG.root[2]) }, uColor: { value: new THREE.Color() }, uFade: { value: 0 },
        uNear: { value: new THREE.Vector2(0.16, 0.4) },
      },
      vertexShader: WING_VS, fragmentShader: WING_FS, side: THREE.DoubleSide, fog: true,
    });
    const mesh = new THREE.Mesh(wingsGeometry(), mat);
    mesh.name = 'sky-wings'; mesh.rotation.order = 'YXZ';
    w = { mesh, u: mat.uniforms, B: new THREE.Vector3(), tip: [new THREE.Vector2(), new THREE.Vector2()], wrist: [new THREE.Vector2(), new THREE.Vector2()] };
  }
  w.fade = 0; w.open = 0; w.air = 0; w.glide = 0; w.effort = 0.2; w.phase = 0; w.bank = 0; w.turn = 0; w.head = 0; w.hasH = false;
  w.sp0 = 0; w.acc = 0; w.t = 0; w.mote = 0; w.beatSign = 0; w.sweep = 0;
  w.B.set(0, -0.966, 0.259);
  w.u.uColor.value.copy(WING_COL); w.u.uFade.value = 0;
  w.mesh.visible = true;
  return w;
}
function wingsRelease(w) {
  w.mesh.removeFromParent(); w.mesh.visible = false;
  _wingPool.push(w);
}

/**
 * Pose one pair of wings for this frame: fr = bodyFrame of the wearer, vel = its world velocity, air = off the ground,
 * want = spread (false: fold and fade out). Returns false once they have faded out completely.
 */
function wingsPose(w, dt, fr, vel, air, want) {
  const u = w.u;
  w.t += dt;
  w.fade = clamp01(w.fade + (want ? dt / 0.4 : -dt / 0.55));
  w.open += ((want ? 1 : 0) - w.open) * damp(want ? 5 : 8, dt);
  w.air += ((air ? 1 : 0) - w.air) * damp(air ? 6 : 4, dt);
  const sp = vel.length(), hs = Math.hypot(vel.x, vel.z), inv = sp > 0.5 ? 1 / sp : 0;
  const sn = Math.sin(fr.yaw), cs = Math.cos(fr.yaw);
  const back = (vel.x * sn + vel.z * cs) * inv;                    // share of the motion that goes backward
  const gl = w.glide += ((air ? smooth((sp - 2) / 6) : 0) - w.glide) * damp(3.5, dt);
  const acc = dt > 0 ? (sp - w.sp0) / dt : 0; w.sp0 = sp;
  w.acc += (clamp(acc, -20, 20) - w.acc) * damp(5, dt);
  // effort: hovering, climbing and speeding up are hard work, a fast glide is nearly free
  const effT = air ? clamp01(0.12 + 0.8 * (1 - gl) + Math.max(0, vel.y) * 0.06 + Math.max(0, w.acc) * 0.07) : 0.05;
  w.effort += (effT - w.effort) * damp(4, dt);
  w.phase += TAU * (1.1 + 1.4 * w.effort + 0.3 * gl) * dt;
  if (w.phase > TAU) w.phase -= TAU;
  const amp = (0.08 + 0.55 * w.effort) * w.open * (0.15 + 0.85 * w.air);
  // bank from the turn rate of the travel direction
  if (hs > 1.5 && dt > 0) {
    const h = Math.atan2(-vel.x, -vel.z);
    w.turn += (clamp(w.hasH ? wrapPi(h - w.head) / dt : 0, -5, 5) - w.turn) * damp(5, dt);
    w.head = h; w.hasH = true;
  } else { w.hasH = false; w.turn += (0 - w.turn) * damp(5, dt); }
  w.bank += (clamp(w.turn * hs * 0.045, -0.6, 0.6) - w.bank) * damp(4, dt);
  // trailing axis: feathers hang down (a little back) in the hover and stream behind the travel direction in the
  // glide; never forward of the back and never far above it (a dive tucks the wings instead)
  _b.set(0, clamp(-vel.y * inv, -1, 0.35), Math.max(0.2, -back)).normalize();
  _a.set(0, -0.966, 0.259).lerp(_b, gl).normalize();
  const B = w.B.lerp(_a, damp(5, dt)).normalize();
  const dive = clamp01((-vel.y * inv - 0.35) * 2) * gl;
  const up = Math.max(0, Math.cos(w.phase));                         // recovery stroke
  // sweep in the wing plane: raised like an angel's in the hover, swept back at speed, forward on the power stroke
  // (the wearer's own wings glide a little further forward: a glance to the side finds them, not only a look back)
  const sweepT = (lerp(-0.42, fr.local ? -0.16 : 0.14, gl) + 0.35 * dive) * w.air - 0.1 * amp * Math.sin(w.phase);
  w.sweep += (sweepT * w.open - w.sweep) * damp(6, dt);
  const cw = Math.cos(w.sweep), sw = Math.sin(w.sweep);
  u.uAx.value[0].set(cw, B.y * sw, B.z * sw); u.uBx.value[0].set(-sw, B.y * cw, B.z * cw);
  u.uAx.value[1].set(-cw, B.y * sw, B.z * sw); u.uBx.value[1].set(sw, B.y * cw, B.z * cw);
  // fold: half open on the ground, a tuck in the dive and on every recovery stroke, the inner wing in a turn
  const base = lerp(0.6, lerp(0.03, 0.1, gl) + 0.4 * dive + 0.2 * w.effort * up, w.air);
  const f0 = 1 - w.open * (1 - base);
  for (let s = 0; s < 2; s++) {
    const f = clamp01(f0 + 0.18 * clamp01((s ? w.bank : -w.bank) / 0.6) * w.open);
    let ox = 0, oy = 0;
    for (let i = 0; i < 3; i++) {
      let th = lerp(WG.spread[i], WG.fold[i], f);
      if (i === 2) th += 0.3 * w.effort * up * w.open * (1 - f);       // the hand trails on the recovery stroke
      const c = Math.cos(th), sn2 = Math.sin(th);
      u.uBone.value[s * 3 + i].set(ox, oy, c, sn2);
      if (i === 2) { w.wrist[s].set(ox, oy); w.tip[s].set(ox + c * 0.95, oy + sn2 * 0.95); }
      ox += c * WG.len[i]; oy += sn2 * WG.len[i];
    }
    if (s) u.uPose.value.y = f; else u.uPose.value.x = f;
    u.uFlap.value[s].set(lerp(-0.14, 0.17, gl) * w.open * w.air, amp, w.phase, 0.5 * amp);
  }
  u.uPose.value.z = (0.3 + 0.7 * clamp01(sp / 14)) * w.air; u.uPose.value.w = w.t;
  u.uFade.value = w.fade;
  if (fr.local) u.uNear.value.set(0.38, 0.85); else u.uNear.value.set(0.16, 0.4);
  w.mesh.position.copy(fr.lpos);
  w.mesh.rotation.set(0, fr.lyaw, w.bank * 0.85);
  w.mesh.scale.setScalar(fr.scale);
  return want || w.fade > 0.004;
}
/**
 * Wing-plane point (a = out along the span, b = toward the trailing edge) of one side (0 right, 1 left) -> world, with
 * the beat applied as the vertex shader does (after wingsPose; the mesh's world matrix must be current).
 */
function wingPoint(w, s, a, b, out) {
  const u = w.u, A = u.uAx.value[s], B = u.uBx.value[s], r = u.uRoot.value, fl = u.uFlap.value[s], sg = s ? -1 : 1;
  const span = clamp(a / WG.span, 0, 1.15), psi = fl.x + fl.y * Math.sin(fl.z - 1.15 * span) * (0.3 + 0.7 * span);
  const cp = Math.cos(psi), sp = Math.sin(psi);
  _n.crossVectors(B, A).multiplyScalar(sg);
  out.set(r.x * sg, r.y, r.z).addScaledVector(B, b).addScaledVector(A, a * cp).addScaledVector(_n, a * sp);
  return out.applyMatrix4(w.mesh.matrixWorld);
}

// worn visual for flight(): the wings on the flier's back, feather motes from the primaries, a soft beat for peers
const MOTE = { dir: new THREE.Vector3(), spread: 0.7, speed: [0.15, 0.6], size: [0.03, 0.06], life: [0.7, 1.3], color: 0xdaf2ff, colorEnd: 0x7cc8ff, gravity: 0.015, drag: 2.5 };
const WINGS = {
  create() { return wingsAcquire(); },
  pose(w, e, dt, k) {
    const g = k.game, fr = k.fr, parent = fr.parent || g.scene;
    if (parent && w.mesh.parent !== parent) parent.add(w.mesh);
    const ph0 = w.phase;
    const keep = wingsPose(w, dt, fr, k.vel, k.air, k.open);
    // a peer's avatar stops its run cycle in the air, lets the legs trail and lies into the travel direction at speed
    const av = k.local ? null : k.owner.avatar;
    const sp = k.vel.length();
    if (av && k.air && k.open && typeof av.setAirPose === 'function') {
      av.setAirPose('glide', sp > 0.5 ? Math.min(Math.acos(clamp(k.vel.y / sp, -1, 1)), 1.2) * smooth((sp - 2) / 7) : 0);
    }
    w.mesh.updateMatrixWorld();
    // feather motes shed from the wing tips (a trail at speed); never near the eyes (the tips are > 1 m away)
    w.mote += dt * (k.open ? 2.5 + sp * 1.2 + 6 * w.effort * k.air : 0) * w.fade;
    const P = g.particles;
    if (w.mote >= 1 && P?.emit) {
      w.mote = Math.min(w.mote - 1, 2);
      const s = (w.side = 1 - (w.side || 0)), r = 0.55 + 0.45 * ((w.t * 7.31) % 1);
      wingPoint(w, s, w.tip[s].x * r + w.wrist[s].x * (1 - r), w.tip[s].y * r + w.wrist[s].y * (1 - r) + 0.12, _p);
      MOTE.dir.copy(k.vel).multiplyScalar(-1); MOTE.dir.y -= 0.3;
      P.emit('magic', _p, 1, MOTE);
    }
    // soft wing beat others can hear (hovering / climbing is hard work); the flier hears the wind loop instead
    if (!k.local && w.phase < ph0 && w.effort > 0.45 && w.fade > 0.5 && k.air) g.audio?.play?.('whoosh', fr.pos, { volume: 0.18 + 0.25 * w.effort, pitch: 0.55 });
    return keep;
  },
  release(w) { wingsRelease(w); },
};

// ===================================================================================== quill talisman (sky_wings held)
// A great flight feather of light set in a carved bone haft: silk cord wrap through the fist, silver ferrule with four
// claws gripping the quill, two lesser feathers and a tuft of down at its foot, a silver pommel with a sky crystal and
// a dangling bead charm on a cord. Feather vanes face up out of the fist, the main blade sweeps forward along -Z.
const QUILL_MODEL = makeModel((b) => {
  // haft (z +0.075 .. -0.07): carved bone, a little waisted, with grooves
  b.paint('#e9dfcb', 0, 0.35).tube([[0, 0, 0.078], [0, 0, 0.045], [0, 0, 0], [0, 0, -0.045], [0, 0, -0.072]], [0.0118, 0.0136, 0.0128, 0.0136, 0.0112], 12, { smooth: 2 });
  b.paint('#c9b998', 0, 0.2);
  for (const z of [-0.058, 0.058]) b.torus(0.0137, 0.0012, [0, 0, z], null, TAU, 16, 4);
  // sky-blue silk cord wound over the grip
  b.paint('#4f86d6', 0.04, 0.35).coil([0, 0, -0.05], [0, 0, 0.05], 8, 0.0139, 0.0016, { sides: 4, squash: 0.65, seg: 10 });
  // silver pommel + crystal
  b.paint('#d9dee8', 0, 0.92).lathe([[0.0118, 0], [0.0145, 0.006], [0.013, 0.012], [0.0085, 0.017], [0.004, 0.02]], [0, 0, 0.076], [Math.PI / 2, 0, 0], 14);
  b.paint('#bfe8ff', 1.1, 0.9).oct(0.0085, [0, 0, 0.1], [Math.PI / 2, 0, 0], [0.8, 1.5, 0.8]);
  // ferrule + claws at the top of the haft
  b.paint('#d9dee8', 0, 0.92).lathe([[0.0112, 0], [0.0135, 0.004], [0.0128, 0.012], [0.0098, 0.016]], [0, 0, -0.07], [-Math.PI / 2, 0, 0], 14);
  for (let i = 0; i < 4; i++) {
    const a = i / 4 * TAU + 0.4, c = Math.cos(a), s = Math.sin(a);
    b.path([[c * 0.0095, s * 0.0095, -0.084], [c * 0.0085, s * 0.0085, -0.096], [c * 0.0045, s * 0.0045, -0.104]], 0.0019, 0.0008, 5, false);
  }
  // charm: cord loop from the pommel with a pale bead and a tiny silver drop
  b.paint('#2f3f66', 0, 0.2).tube([[0.004, -0.011, 0.088], [0.009, -0.026, 0.094], [0.012, -0.045, 0.098]], 0.0011, 4, { smooth: 3 });
  b.paint('#e8f6ff', 0.35, 0.8).sphere(0.0055, [0.012, -0.05, 0.098], null, 10, 7);
  b.paint('#d9dee8', 0, 0.9).cone(0.0035, 0.011, [0.012, -0.0605, 0.098], [Math.PI, 0, 0], 8);
  // the great feather: glowing toward its tip, the trailing vane wider, a few splits in the vane
  b.paint('#8ea7c2', 0.04, 0.28).feather({ length: 0.285, width: 0.072, asym: 0.42, quill: 0.1, tip: 'point', camber: 0.006, curve: 0.03, segs: 26, splits: 3, rachis: '#e8f3ff', tipColor: '#8fd0ff', tipGlow: 0.95, barb: 0.6, stripe: 0.26, serrate: 0.12, at: [0, 0.002, -0.096], rot: [0.08, 0, 0], seed: 3 });
  // two lesser feathers, splayed to the sides
  b.paint('#8aa2bf', 0.04, 0.28).feather({ length: 0.16, width: 0.044, asym: 0.3, quill: 0.12, tip: 'round', camber: 0.004, curve: -0.014, segs: 16, splits: 2, tipColor: '#b0dcff', tipGlow: 0.65, stripe: 0.24, at: [-0.005, -0.002, -0.094], rot: [0.16, 0.3, -0.35], seed: 5 });
  b.feather({ length: 0.13, width: 0.038, asym: 0.3, quill: 0.12, tip: 'round', camber: 0.004, curve: 0.014, segs: 14, splits: 1, tipColor: '#b0dcff', tipGlow: 0.65, stripe: 0.24, at: [0.005, -0.003, -0.092], rot: [0.2, -0.36, 0.4], seed: 9 });
  // a tuft of down where the feathers leave the ferrule
  b.paint('#b4c8de', 0.1, 0.1);
  for (let i = 0; i < 7; i++) {
    const a = i / 7 * TAU, c = Math.cos(a), s = Math.sin(a);
    b.feather({ length: 0.034 + 0.008 * (i % 3), width: 0.022, asym: 0, quill: 0.05, tip: 'round', camber: 0.003, segs: 5, splits: 0, tipGlow: 0.4, barb: 0.9, serrate: 0.18, at: [c * 0.006, s * 0.006, -0.096], rot: [-s * 0.75, c * 0.75, 0], seed: 11 + i });
  }
});

// ===================================================================================== the broom
// Model frame: the handle runs along Z through the fist (grip at z = 0, the crooked top end at z ~ -0.5, the bundle
// bound from z = 0.64 and splayed back to z ~ 1.3), +Y up when ridden (the lantern charm hangs from the front of the
// handle toward -Y). Ash handle: a crooked shaft with knots (bumps with a dark eye) and rings of leftover bark, a wound
// leather grip with tied ends, an iron ferrule capping the top, then a bundle of 72 individual birch twigs (each its own
// tapered, slightly bent stick, splaying outward, a few strays) bound by three hemp-cord wraps, faintly glowing at the
// tips. The ridden broom is a separate pooled mesh without the lantern; its lantern hangs from the hook and swings.
const BR = { top: -0.5, bind: 0.64, seat: 0.42, hook: [0, -0.025, -0.34], r: 0.0172 };
const HANDLE = [
  [0.012, 0.03, -0.505], [0.007, 0.016, -0.478], [0.002, 0.004, -0.43], [-0.003, -0.003, -0.31], [-0.004, -0.001, -0.18],
  [0, 0, -0.07], [0, 0, 0.07], [0.006, -0.004, 0.2], [0.012, -0.002, 0.33], [0.01, 0.005, 0.47], [0.004, 0.004, 0.6], [0, 0, 0.72],
];
const KNOTS = [[0.1, 1.2], [0.31, 4.1], [0.67, 2.3], [0.83, 5.5]];   // [t along the handle, angle]
function rand(seed) { let h = seed >>> 0 || 1; return () => { h = (h * 16807) % 2147483647; return h / 2147483647; }; }

function broomBody(b) {
  // ---- ash handle (tube along the crooked path, knots as bumps)
  const rad = (t) => (t < 0.06 ? 0.0128 + t / 0.06 * 0.0032 : t < 0.4 ? 0.016 + (t - 0.06) * 0.004 : 0.0172 + (t - 0.4) * 0.006);
  const bump = (t, a) => {
    let k = 1;
    for (const [tk, ak] of KNOTS) {
      const d = (t - tk) / 0.018;
      if (d * d < 9) k += 0.42 * Math.exp(-d * d) * Math.pow(Math.max(0, Math.cos(a - ak)), 4);
    }
    return k;
  };
  // ash grain: long streaks that wander round the shaft, darker rings round the knots, a patina where hands hold it
  const grain = (t, a) => {
    let k = 1 + 0.085 * Math.sin(a * 3 + Math.sin(t * 9.3) * 1.7) + 0.05 * Math.sin(a * 7 - t * 23.1) - 0.04 * Math.sin(t * 61 + a * 2);
    for (const [tk, ak] of KNOTS) { const d = (t - tk) / 0.035; if (d * d < 9) k *= 1 - 0.22 * Math.exp(-d * d) * (0.5 + 0.5 * Math.cos(a - ak)); }
    const gz = Math.abs(t - 0.36) / 0.11;                                       // the grip region (z ~ 0) darkened by hands
    if (gz < 1.6) k *= 0.86 + 0.14 * Math.min(1, gz / 1.6);
    return k;
  };
  b.paint('#b49671', 0, 0.22).tube(HANDLE, rad, 10, { smooth: 3, bump, tipColor: '#9c7d5a', shade: grain });
  // knot eyes: dark heartwood where a twig was cut off
  b.paint('#3e2a1b', 0, 0.3);
  const curve = new THREE.CatmullRomCurve3(HANDLE.map((p) => new THREE.Vector3(p[0], p[1], p[2])), false, 'centripetal');
  const at = (t, out) => curve.getPoint(t, out);
  const tan = new THREE.Vector3(), nrm = new THREE.Vector3(), bin = new THREE.Vector3(), pt = new THREE.Vector3(), e = new THREE.Euler(), m = new THREE.Matrix4();
  for (const [tk, ak] of KNOTS) {
    at(tk, pt); curve.getTangent(tk, tan);
    nrm.set(0, 1, 0).addScaledVector(tan, -tan.y).normalize(); bin.crossVectors(tan, nrm);
    const dx = Math.cos(ak), dy = Math.sin(ak), r = rad(tk) * 1.36;
    const o = [pt.x + (nrm.x * dx + bin.x * dy) * r, pt.y + (nrm.y * dx + bin.y * dy) * r, pt.z + (nrm.z * dx + bin.z * dy) * r];
    const out = new THREE.Vector3(o[0] - pt.x, o[1] - pt.y, o[2] - pt.z).normalize();
    m.lookAt(new THREE.Vector3(), out, tan); e.setFromRotationMatrix(m);
    b.add(new THREE.SphereGeometry(0.0055, 7, 4), o, [e.x, e.y, e.z], [1.25, 1, 0.3]);
  }
  // rings of leftover bark
  b.paint('#5b4331', 0, 0.12);
  for (const t of [0.17, 0.235, 0.52, 0.58, 0.74, 0.9]) {
    at(t, pt); curve.getTangent(t, tan);
    m.lookAt(new THREE.Vector3(), tan, YAXIS); e.setFromRotationMatrix(m);
    b.torus(rad(t) * 1.02, 0.0016 + 0.0008 * Math.sin(t * 40), [pt.x, pt.y, pt.z], [e.x, e.y, e.z], TAU, 10, 3);
  }
  // ---- wrapped leather grip with tied ends and a hanging thong
  b.paint('#5a3923', 0, 0.28).coil([0, 0, -0.078], [0, 0, 0.078], 6.5, 0.0178, 0.0034, { sides: 4, squash: 0.42, seg: 9 });
  b.paint('#40281a', 0, 0.3);
  for (const z of [-0.084, 0.084]) b.torus(0.0186, 0.0022, [0, 0, z], null, TAU, 14, 4);
  b.tube([[0, -0.019, 0.086], [0.002, -0.034, 0.092], [0.005, -0.052, 0.094], [0.009, -0.064, 0.09]], [0.0016, 0.0014, 0.0012, 0.001], 4, { smooth: 2, squash: 0.5 });
  // ---- iron ferrule capping the crooked top, three rivets, a collar ring where the lantern hangs
  b.paint('#3b3c41', 0, 0.78);
  {
    const h0 = HANDLE[0], h1 = HANDLE[1], out = new THREE.Vector3(h0[0] - h1[0], h0[1] - h1[1], h0[2] - h1[2]).normalize();
    const ee = new THREE.Euler().setFromQuaternion(new THREE.Quaternion().setFromUnitVectors(YAXIS, out.clone().negate()));
    // cap frame: +Y runs from the very top into the handle
    b.frame([h0[0] + out.x * 0.005, h0[1] + out.y * 0.005, h0[2] + out.z * 0.005], [ee.x, ee.y, ee.z], (bb) => {
      bb.lathe([[0.0001, 0], [0.008, 0.001], [0.0138, 0.005], [0.0142, 0.024], [0.0154, 0.027], [0.0146, 0.032]], null, null, 12);
      for (let i = 0; i < 3; i++) { const a = i / 3 * TAU + 0.5; bb.sphere(0.0021, [Math.cos(a) * 0.0143, 0.016, Math.sin(a) * 0.0143], null, 6, 4); }
    });
  }
  b.torus(0.0172, 0.0021, [0, 0, BR.hook[2]], null, TAU, 14, 4);
  b.torus(0.0052, 0.0012, [0, -0.0205, BR.hook[2]], [0, Math.PI / 2, 0], TAU, 10, 4);
  // ---- iron band where the handle enters the bundle
  b.lathe([[0.0185, 0], [0.0205, 0.003], [0.0205, 0.016], [0.0185, 0.019]], [0, 0, BR.bind - 0.004], [Math.PI / 2, 0, 0], 14);
  // ---- birch twigs: inner ones run straight back, outer ones splay and fork; a few strays stick out
  const R = rand(4242);
  const twig = (ang, rr, len, spread, droop, stray, fork) => {
    const z0 = BR.bind + 0.005 + R() * 0.03, n = 5, pts = [];
    const wob = (R() - 0.5) * 0.014, twist = (R() - 0.5) * 0.22, bow = (R() - 0.5) * 0.012;
    for (let i = 0; i <= n; i++) {
      const u = i / n, z = z0 + u * len;
      const free = smooth((z - 0.9) / 0.32);                                    // held tight up to the last wrap
      const rad2 = rr * (0.92 + 0.1 * u) + spread * free * (stray ? 1 + 0.5 * u : 1);
      const a = ang + twist * u;
      pts.push([Math.cos(a) * rad2 + wob * u + bow * Math.sin(Math.PI * u), Math.sin(a) * rad2 - droop * u * u, z]);
    }
    const r0 = (stray ? 0.0027 : 0.0034) * (0.85 + 0.3 * R());
    b.tube(pts, (t) => r0 * (1 - 0.68 * t), 3, { caps: false, tipColor: '#8a5c40', tipGlow: 0.14 });
    if (fork) {                                                                  // a side shoot from the last third
      const k = 3, p = pts[k], q = pts[n], da = (R() < 0.5 ? -1 : 1) * (0.25 + 0.2 * R());
      const fl = 0.11 + R() * 0.08, out = [Math.cos(ang + da), Math.sin(ang + da)];
      b.tube([p, [p[0] + out[0] * 0.012, p[1] + out[1] * 0.012, p[2] + fl * 0.45], [q[0] * 0.5 + p[0] * 0.5 + out[0] * 0.03, q[1] * 0.5 + p[1] * 0.5 + out[1] * 0.03, p[2] + fl]],
        (t) => r0 * 0.5 * (1 - 0.7 * t), 3, { caps: false, tipColor: '#8a5c40', tipGlow: 0.14 });
    }
  };
  for (let i = 0; i < 74; i++) {
    const ring = i < 14 ? 0 : i < 38 ? 1 : 2;
    const ang = (i * 2.399963) + R() * 0.3;
    const rr = [0.006, 0.016, 0.0255][ring] + R() * 0.004;
    const len = 0.46 + R() * 0.2 - ring * 0.025;
    const spread = [0.02, 0.045, 0.075][ring] * (0.75 + 0.5 * R());
    const tone = R();
    b.paint(tone < 0.3 ? '#3f241c' : tone < 0.7 ? '#55301f' : '#6a3d29', 0, 0.2);
    twig(ang, rr, len, spread, 0.008 + R() * 0.02, false, ring === 2 && R() < 0.4);
  }
  b.paint('#5f3a28', 0, 0.2);
  for (let i = 0; i < 5; i++) twig(i * 1.27 + 0.3, 0.026, 0.52 + R() * 0.16, 0.085 + R() * 0.03, (R() - 0.3) * 0.04, true, false);
  // ---- three hemp-cord binding wraps (the last one where the bundle starts to splay)
  b.paint('#8d7550', 0, 0.12);
  b.coil([0, 0, BR.bind + 0.03], [0, 0, BR.bind + 0.065], 3.2, 0.0305, 0.0027, { sides: 4, seg: 8 });
  b.coil([0, 0, BR.bind + 0.135], [0, 0, BR.bind + 0.17], 3.2, 0.0322, 0.0027, { sides: 4, seg: 8, phase: 1.3 });
  b.coil([0, 0, BR.bind + 0.25], [0, 0, BR.bind + 0.282], 3, 0.0345, 0.0028, { sides: 4, seg: 8, phase: 2.1 });
  b.paint('#6f5a3c', 0, 0.12).tube([[0.028, 0.012, BR.bind + 0.282], [0.04, 0.008, BR.bind + 0.3], [0.046, -0.006, BR.bind + 0.318]], 0.0022, 4, { smooth: 2 });
}

/** The lantern charm, hook at the origin, hanging along -Y: brass cage, four bars, a glowing heart, cord loop. */
function lantern(b) {
  b.paint('#3a2a1c', 0, 0.2).tube([[0, 0, 0], [0.002, -0.012, 0.001], [0, -0.024, 0]], 0.0011, 4, { smooth: 2 });
  b.paint('#b28b4b', 0, 0.82);
  b.torus(0.0045, 0.0012, [0, -0.027, 0], null, TAU, 10, 4);
  b.add(new THREE.ConeGeometry(0.0145, 0.013, 6, 1, true), [0, -0.038, 0], null);
  b.cyl(0.0145, 0.0145, 0.0025, [0, -0.0455, 0], null, 6);
  for (let i = 0; i < 6; i++) { const a = i / 6 * TAU, c = Math.cos(a) * 0.0128, s = Math.sin(a) * 0.0128; b.rod([c, -0.046, s], [c, -0.08, s], 0.0012, 0.0012, 4); }
  b.cyl(0.0138, 0.012, 0.004, [0, -0.082, 0], null, 6);
  b.cone(0.004, 0.008, [0, -0.088, 0], [Math.PI, 0, 0], 6);
  b.paint('#ffe1a0', 0.15, 0.9).cyl(0.0115, 0.0115, 0.033, [0, -0.063, 0], null, 6, true);     // horn panes
  b.paint('#ffd27a', 1.5, 0.3).sphere(0.0062, [0, -0.064, 0], [1, 1.35, 1], 8, 6);              // the light
}

// the held model: the body first, then the lantern on its hook (the ridden broom draws the two vertex ranges apart)
let _bodyVerts = 0;
const BROOM_MODEL = makeModel((b) => {
  broomBody(b);
  _bodyVerts = b.vertexCount;
  b.frame(BR.hook, null, (bb) => lantern(bb));
});
// ridden instance: the same broom without the lantern (that one swings on its own) + the lantern mesh. Both share the
// held model's vertex buffers (two draw ranges of one non-indexed geometry: nothing is built or uploaded twice; the
// lantern's vertices sit at the hook, LANTERN_AT); without a held model (never equipped here) they are built apart.
let _rideGeo = null, _lanternGeo = null;
const LANTERN_AT = new THREE.Vector3();
function rideGeometry(game) {
  if (_rideGeo) return;
  let held = null;
  try { held = game?.spells?.getModel?.('witch_broom') || null; } catch (e) { held = null; }
  const src = held && held.geometry, n = src?.attributes?.position?.count || 0;
  if (src && !src.index && _bodyVerts > 0 && n > _bodyVerts) {
    const part = (start, count) => {
      const g = new THREE.BufferGeometry();
      for (const k in src.attributes) g.setAttribute(k, src.attributes[k]);
      g.setDrawRange(start, count);
      return g;
    };
    _rideGeo = part(0, _bodyVerts); _lanternGeo = part(_bodyVerts, n - _bodyVerts);
    LANTERN_AT.set(BR.hook[0], BR.hook[1], BR.hook[2]);
    return;
  }
  let b = new ModelBuilder(); broomBody(b); _rideGeo = b.build('broom-ride').geometry;
  b = new ModelBuilder(); lantern(b); _lanternGeo = b.build('broom-lantern').geometry;
  LANTERN_AT.set(0, 0, 0);
}
const _ridePool = [];
function rideAcquire(game) {
  let v = _ridePool.pop();
  if (!v) {
    rideGeometry(game);
    const mesh = new THREE.Mesh(_rideGeo, modelMaterial()), lamp = new THREE.Mesh(_lanternGeo, modelMaterial());
    mesh.name = 'broom-ride'; lamp.name = 'broom-lantern';
    mesh.rotation.order = 'YXZ'; mesh.frustumCulled = false; lamp.frustumCulled = false;
    v = { mesh, lamp, bob: new THREE.Vector3(), bobV: new THREE.Vector3(), hook: new THREE.Vector3(), vel0: new THREE.Vector3() };
  }
  v.k = 0; v.yaw = 0; v.pitch = 0; v.roll = 0; v.turn = 0; v.head = 0; v.hasH = false; v.init = false; v.hid = null; v.spark = 0; v.t = 0;
  v.mesh.visible = v.lamp.visible = true;
  return v;
}
function rideRelease(v) {
  if (v.hid) { v.hid.visible = true; v.hid = null; }
  v.mesh.removeFromParent(); v.lamp.removeFromParent();
  _ridePool.push(v);
}
const SPARK = { dir: new THREE.Vector3(), spread: 0.5, speed: [0.6, 2.2], size: [0.018, 0.035], life: [0.25, 0.6], color: 0xffd78a, colorEnd: 0xff7a2a, gravity: 0.5, drag: 1.2 };
const EMBER = { dir: new THREE.Vector3(), spread: 0.6, speed: [0.2, 0.8], size: [0.03, 0.05], life: [0.6, 1.1], color: 0xffc46a, colorEnd: 0xff5a1a, gravity: -0.05, drag: 2 };
const TWIG_GLOW = new THREE.Color('#ffc978');

// worn visual for flight(): the ridden broom under the seat
const RIDE = {
  create(e) { return rideAcquire(e.ctx?.game); },
  pose(v, e, dt, k) {
    const g = k.game, fr = k.fr, parent = fr.parent || g.scene, s = fr.scale;
    if (parent && v.mesh.parent !== parent) { parent.add(v.mesh); parent.add(v.lamp); }
    v.t += dt;
    v.k = clamp01(v.k + (k.open ? dt / 0.22 : -dt / 0.3));
    // heading / pitch: where the local rider steers; peers: where the flier travels
    const vel = k.vel, sp = vel.length(), hs = Math.hypot(vel.x, vel.z), fl = k.fl;
    let yaw = v.yaw, pitch = 0;
    if (fl && fl.flying) { yaw = Math.atan2(-fl.dir.x, -fl.dir.z); pitch = Math.asin(clamp(fl.dir.y, -1, 1)) * smooth(fl.speed / 3); }
    else if (hs > 1.2) { yaw = Math.atan2(-vel.x, -vel.z); pitch = Math.atan2(vel.y, hs) * smooth((sp - 1) / 4); }
    else if (!v.init) yaw = fr.yaw;
    if (!v.init) { v.yaw = yaw; v.init = true; }
    v.yaw = wrapPi(v.yaw + wrapPi(yaw - v.yaw) * damp(fl ? 10 : 6, dt));
    v.pitch += (clamp(pitch, -0.5, 0.42) - v.pitch) * damp(6, dt);
    // bank: the rider's (local) or from the travel's turn rate (peers)
    let bank = 0;
    if (fl) bank = fl.bank + 0.45 * (fl.lean || 0);
    else if (hs > 1.5 && dt > 0) {
      const h = Math.atan2(-vel.x, -vel.z);
      v.turn += (clamp(v.hasH ? wrapPi(h - v.head) / dt : 0, -5, 5) - v.turn) * damp(5, dt);
      v.head = h; v.hasH = true; bank = clamp(v.turn * hs * 0.04, -0.6, 0.6);
    } else v.hasH = false;
    v.roll += (bank * 0.9 - v.roll) * damp(5, dt);
    // under the seat (the handle between the thighs), grown from the seat point while appearing
    const sc = s * (0.35 + 0.65 * smooth(v.k));
    const m = v.mesh;
    m.rotation.set(v.pitch, v.yaw - (fr.yaw - fr.lyaw), v.roll);
    m.scale.setScalar(sc);
    _a.set(0, 0, BR.seat * sc).applyQuaternion(m.quaternion);
    m.position.copy(fr.lseat).sub(_a);
    m.position.y -= 0.1 * s;
    m.visible = v.k > 0.01;
    m.updateMatrixWorld();
    // the held broom of a peer's avatar hides while it is ridden; the avatar sits astride
    if (!k.local) {
      const av = k.owner.avatar;
      if (av && k.open && typeof av.setAirPose === 'function') av.setAirPose('ride', 0.12 + 0.22 * clamp01(sp / 20));
      const held = k.owner.models?.[k.side] || null;
      if (held !== v.hid) { if (v.hid) v.hid.visible = true; v.hid = held; }
      if (held) held.visible = v.k < 0.5;
    }
    // lantern: a damped pendulum from the hook (parent space; the local rider's own acceleration swings it too)
    _b.set(BR.hook[0], BR.hook[1], BR.hook[2]).multiplyScalar(sc).applyQuaternion(m.quaternion).add(m.position);
    const L = 0.026 * sc;
    if (v.t < 0.05 || v.bob.distanceToSquared(_b) > 0.25) { v.bob.copy(_b).addScaledVector(YAXIS, -L); v.bobV.set(0, 0, 0); v.vel0.copy(vel); }
    if (dt > 0) {
      _c.set(0, -9.8, 0);
      if (fr.parent) _c.addScaledVector(_n.subVectors(vel, v.vel0), -1 / dt * 0.6);
      v.vel0.copy(vel);
      v.bobV.addScaledVector(_c, dt).multiplyScalar(Math.exp(-2.5 * dt));
      v.bob.addScaledVector(v.bobV, dt);
      _c.subVectors(v.bob, _b); const l = _c.length() || 1e-6;
      v.bob.copy(_b).addScaledVector(_c, L / l);
      // keep only the velocity across the cord
      _c.multiplyScalar(1 / l); v.bobV.addScaledVector(_c, -v.bobV.dot(_c));
    }
    _c.subVectors(v.bob, _b).normalize();
    v.lamp.quaternion.setFromUnitVectors(DOWN, _c).multiply(_q2.setFromAxisAngle(YAXIS, m.rotation.y));
    v.lamp.scale.setScalar(sc); v.lamp.visible = m.visible;
    v.lamp.position.copy(_b).sub(_a.copy(LANTERN_AT).multiplyScalar(sc).applyQuaternion(v.lamp.quaternion));
    // twigs glow and shed sparks with speed
    const kS = clamp01(sp / 20) * v.k;
    const spells = g.spells;
    if (spells?.fx?.glows && v.k > 0.05) {
      for (let i = 0; i < 3; i++) {
        _p.set(0, 0, 0.95 + i * 0.13).applyMatrix4(m.matrixWorld);
        const a = (0.1 + 0.45 * kS) * v.k * (1 - i * 0.18);
        spells.fx.glows.add(_p.x, _p.y, _p.z, (0.13 + 0.12 * kS + i * 0.03) * s, TWIG_GLOW.r, TWIG_GLOW.g, TWIG_GLOW.b, a, 0.15);
      }
    }
    const P = g.particles;
    v.spark += dt * (kS > 0.15 ? 4 + 46 * kS : 0);
    if (v.spark >= 1 && P?.emit) {
      const n = Math.min(3, Math.floor(v.spark)); v.spark -= n;
      const z = 1.12 + 0.18 * ((v.t * 5.17) % 1), a = v.t * 23.7;
      _p.set(Math.cos(a) * 0.07, Math.sin(a) * 0.06, z).applyMatrix4(m.matrixWorld);
      _a.set(0, 0, 1).transformDirection(m.matrixWorld); SPARK.dir.copy(_a); EMBER.dir.copy(_a);
      P.emit('spark', _p, n, SPARK);
      if (((v.t * 13.3) % 1) < 0.25) P.emit('ember', _p, 1, EMBER);
    }
    return k.open || v.k > 0;
  },
  release(v) { rideRelease(v); },
};

// ===================================================================================== the defs
// sky_wings: 14 m/s at full reach, eases at 3/s, hovers (grip / hand pulled in), ram > 8 m/s = 10 impact dmg.
const WINGS_CFG = flightCfg({
  maxSpeed: 14, accel: 3, turnRate: 2.4, ceiling: 45, hop: 0.8, steer: 'aim', reach: [0.25, 0.6], desktop: { speed: 9, boost: 14 },
  brakeGrip: true, ram: { speed: 8, damage: 10, shove: 7, up: 0.25, radius: 0.9 }, feather: { time: 3, maxFall: 3 },
});
const skyWings = {
  id: 'sky_wings',
  usesGrip: true,
  ...flight({
    cfg: WINGS_CFG, worn: WINGS, takeoff: 'gust',
    sound: { loop: 'frost_loop', volume: [0.08, 0.42], pitch: [0.42, 0.75] },
    onEquip() { wingsGeometry(); },                                    // built here, not at the first take-off
    onStart(ctx, st) {
      const g = ctx.game, p = g.player;
      if (p.grounded) burst(g, 'dustPuff', p.position, 0.8);
      ctx.haptic(0.5, 60);
      void st;
    },
    onFrame(ctx, dt, st) { if (st.speed01 > 0.6) hapticPulse(ctx, 'wind', 0.12, 0.08 + 0.12 * st.speed01, 18); },
  }),
  model: QUILL_MODEL,
};

// witch_broom: up to 20 m/s along the steering, eases at 1.6/s, min 3 m/s in the air, ram > 10 m/s = 16 dmg and half
// the speed lost, 2.5 s feather-fall.
function broomSteer(ctx, out) {
  out.copy(ctx.hand.aimDir);
  let tw = wrapPi(rollOf(ctx.hand.quat) - (ctx.state.roll0 || 0));
  tw = Math.sign(tw) * Math.max(0, Math.abs(tw) - 0.12);
  tw = clamp(tw, -1, 1);
  if (tw) out.applyAxisAngle(YAXIS, tw * 0.75);                       // + roll = right side up = bank / turn left
  const fl = ctx.state.fl;
  if (fl) fl.lean = tw;                                                // the ridden broom rolls with the wrist
  return out;
}
const BROOM_CFG = flightCfg({
  maxSpeed: 20, accel: 1.6, turnRate: 1.4, minAirSpeed: 3, ceiling: 45, hop: 0.8, steer: broomSteer, reach: [0.25, 0.6],
  desktop: { speed: 14, boost: 20 }, brakeGrip: true, bankGain: 0.04,
  ram: { speed: 10, damage: 16, shove: 11, up: 0.3, radius: 1.0, slow: 0.5 }, feather: { time: 2.5, maxFall: 3 },
});
const BROOM_HOLD = Object.freeze({ rot: Object.freeze([0.62, 0, 0]) });   // carried upright like a staff, the bundle down
const witchBroom = {
  id: 'witch_broom',
  usesGrip: true,
  modelOffset: BROOM_HOLD,
  desktopPitch: -0.75,
  ...flight({
    cfg: BROOM_CFG, worn: RIDE, takeoff: 'whoosh',
    sound: { loop: 'frost_loop', volume: [0.1, 0.5], pitch: [0.5, 0.9] },
    onEquip(ctx) { rideGeometry(ctx.game); },
    onStart(ctx) {
      const g = ctx.game, p = g.player;
      ctx.state.roll0 = desktop(ctx) ? 0 : rollOf(ctx.hand.quat);
      burst(g, 'magicSparkle', ctx.hand.pos, 0.45, null, '#ffd88a');
      if (p.grounded) burst(g, 'dustPuff', p.position, 0.7);
      ctx.haptic(0.45, 50);
    },
    onFrame(ctx, dt, st) { if (st.speed01 > 0.55) hapticPulse(ctx, 'wind', 0.1, 0.06 + 0.16 * st.speed01, 16); },
    // the broom leaves the hand while it is ridden (the ridden one is the worn entity)
    onUpdate(ctx) { if (isLocalPlayer(ctx)) show(ctx, ctx.state.fl?.flying ? 0 : 1); },
  }),
  model: BROOM_MODEL,
};

export default [skyWings, witchBroom];
