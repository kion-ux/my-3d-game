// Procedural held models: a tiny builder that MERGES primitives into ONE BufferGeometry (position, normal,
// vertex colour, aMat = (glow, shine)) drawn with ONE shared Phong material (vertex colours, per-vertex
// emissive glow and specular strength). Every arsenal model is therefore exactly 1 mesh / 1 draw call and
// all models share the same shader program.
//
// Conventions (same as XR grip space): metres, grip (centre of the fist) at the origin, −Z forward (the
// blade / barrel / shaft direction), +Y up (thumb side). Real proportions: a katana blade is ~0.75–1.0 m,
// a pistol ~0.22 m long, a potion flask ~0.14 m tall.
//
// Usage in a def:   model: makeModel((b) => { b.color('#3a3a44').grip({ length: 0.26 }); b.color('#d0d8e0').shine(0.9).blade({...}); })
// Builder state: color(css|[r,g,b]) glow(0..2) shine(0..1) — sticky until changed; every primitive takes
// at = [x,y,z] (position) and rot = [x,y,z] (Euler XYZ radians) and returns the builder (chainable).
import * as THREE from 'three';

let _material = null;
/** The one shared material of every arsenal held model. */
export function modelMaterial() {
  if (_material) return _material;
  // DoubleSide: builders never have to worry about winding (no extra draw call; Phong flips back-face normals)
  const m = new THREE.MeshPhongMaterial({ vertexColors: true, shininess: 60, specular: new THREE.Color(0.55, 0.55, 0.55), side: THREE.DoubleSide });
  m.onBeforeCompile = (sh) => {
    sh.vertexShader = sh.vertexShader
      .replace('#include <common>', '#include <common>\nattribute vec2 aMat;\nvarying vec2 vMat;')
      .replace('#include <begin_vertex>', '#include <begin_vertex>\nvMat = aMat;');
    sh.fragmentShader = sh.fragmentShader
      .replace('#include <common>', '#include <common>\nvarying vec2 vMat;')
      .replace('#include <specularmap_fragment>', '#include <specularmap_fragment>\nspecularStrength = vMat.y;')
      .replace('#include <emissivemap_fragment>', `#include <emissivemap_fragment>
{
  float rim = pow(1.0 - abs(dot(normalize(vViewPosition), normal)), 3.0);
  totalEmissiveRadiance += vColor.rgb * (vMat.x * 1.6 + rim * (0.1 + vMat.y * 0.25));
}`);
  };
  m.customProgramCacheKey = () => 'arsenal-model-v1';
  return m;
}

const _m = new THREE.Matrix4(), _q = new THREE.Quaternion(), _e = new THREE.Euler(), _s = new THREE.Vector3(), _p = new THREE.Vector3();
const _v = new THREE.Vector3(), _w = new THREE.Vector3(), _up = new THREE.Vector3(0, 1, 0);
const _col = new THREE.Color();

function toRGB(c) {
  if (Array.isArray(c)) return c;
  _col.set(c);
  return [_col.r, _col.g, _col.b];
}

export class ModelBuilder {
  constructor() { this.pos = []; this.nrm = []; this.col = []; this.mat = []; this._c = [0.6, 0.6, 0.6]; this._g = 0; this._sh = 0.3; }
  /** Current colour (css string, hex number or [r,g,b] linear). */
  color(c) { this._c = toRGB(c); return this; }
  /** Current emissive glow (0 = none, 1 = bright). */
  glow(g) { this._g = g; return this; }
  /** Current specular strength (0 = matte leather/wood, 1 = polished metal). */
  shine(s) { this._sh = s; return this; }
  /** Shortcut: color + glow + shine at once. */
  paint(c, glow = 0, shine = 0.3) { return this.color(c).glow(glow).shine(shine); }

  /** Add any THREE geometry with a transform. at=[x,y,z], rot=[x,y,z] Euler, scale=[x,y,z]|number. */
  add(geo, at, rot, scale) {
    _q.setFromEuler(_e.set(rot ? rot[0] : 0, rot ? rot[1] : 0, rot ? rot[2] : 0));
    _p.set(at ? at[0] : 0, at ? at[1] : 0, at ? at[2] : 0);
    if (Array.isArray(scale)) _s.set(scale[0], scale[1], scale[2]); else _s.setScalar(scale ?? 1);
    _m.compose(_p, _q, _s);
    const g = geo.index ? geo.toNonIndexed() : geo;
    if (!g.attributes.normal) g.computeVertexNormals();
    g.applyMatrix4(_m);
    const P = g.attributes.position, N = g.attributes.normal;
    const [r, gg, b] = this._c;
    for (let i = 0; i < P.count; i++) {
      this.pos.push(P.getX(i), P.getY(i), P.getZ(i));
      this.nrm.push(N.getX(i), N.getY(i), N.getZ(i));
      this.col.push(r, gg, b); this.mat.push(this._g, this._sh);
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
    const N = g.attributes.normal;
    for (let i = 0; i < P.length / 3; i++) {
      this.pos.push(P[i * 3], P[i * 3 + 1], P[i * 3 + 2]);
      this.nrm.push(N.getX(i), N.getY(i), N.getZ(i));
      this.col.push(C[i * 3], C[i * 3 + 1], C[i * 3 + 2]); this.mat.push(M[i * 2], M[i * 2 + 1]);
    }
    g.dispose();
    return this;
  }
  /**
   * Bow stave standing along ±Y through the grip, limbs bending back toward the archer (+Z) with recurved tips:
   * {height=1.5, depth=0.12 (limb sweep), r=0.016, tipR=0.008, tipColor}. Returns limb tip positions in
   * this.bowTips = {top:[x,y,z], bottom:[x,y,z]} (use them for the dynamic string).
   */
  bow({ height = 1.5, depth = 0.12, r = 0.017, tipR = 0.008, tipColor = null, segs = 7 } = {}) {
    const half = height / 2, tips = {};
    for (const sy of [1, -1]) {
      const pts = [];
      for (let i = 0; i <= segs; i++) {
        const s = i / segs, y = sy * (0.07 + s * (half - 0.07));
        const z = depth * s * s - (s > 0.85 ? (s - 0.85) * 0.5 : 0);     // bend back, then recurve
        pts.push([0, y, z]);
      }
      this.path(pts, r, tipR * 1.4, 8);
      const last = pts[pts.length - 1];
      if (tipColor) { const k = this._c, g = this._g, sh = this._sh; this.color(tipColor).shine(0.8); this.cone(tipR * 1.6, 0.05, [0, last[1] + sy * 0.02, last[2]], sy > 0 ? null : [Math.PI, 0, 0], 8); this._c = k; this._g = g; this._sh = sh; }
      tips[sy > 0 ? 'top' : 'bottom'] = [0, last[1], last[2]];
    }
    this.cyl(r * 1.35, r * 1.35, 0.16, [0, 0, 0], null, 10);                  // riser / grip
    this.bowTips = tips;
    return this;
  }
  /** Round potion flask standing on +Y above the grip: {r=0.045, h=0.13, liquid, liquidGlow, cork}. */
  flask({ r = 0.045, h = 0.13, y = 0.02, liquid = '#7fe08a', liquidGlow = 0.5, glass = '#d8f0ff', cork = '#8a6a44' } = {}) {
    const k = this._c, g = this._g, sh = this._sh;
    this.color(liquid).glow(liquidGlow).shine(0.9);
    this.lathe([[0.001, 0], [r * 0.7, 0.004], [r, r * 0.6], [r * 1.02, r * 1.05], [r * 0.75, r * 1.75], [r * 0.32, h * 0.72]], [0, y, 0]);
    this.color(glass).glow(0.1).shine(1);
    this.lathe([[r * 0.33, h * 0.7], [r * 0.3, h * 0.92], [r * 0.38, h * 0.97]], [0, y, 0], null, 10);
    this.color(cork).glow(0).shine(0.1);
    this.cyl(r * 0.3, r * 0.27, 0.03, [0, y + h * 0.98, 0], null, 8);
    this._c = k; this._g = g; this._sh = sh;
    return this;
  }
  /** Scroll: a roll across X at the grip with knobs, and an unrolled sheet hanging down (−Y): {w, r, sheet, paper, knob}. */
  scroll({ w = 0.2, r = 0.022, sheet = 0.12, paper = '#efe2c0', knob = '#8a5a2a', ink = null } = {}) {
    const k = this._c, g = this._g, sh = this._sh;
    this.color(paper).glow(0).shine(0.05);
    this.cyl(r, r, w, [0, 0.03, -0.02], [0, 0, Math.PI / 2], 14);
    if (sheet > 0) this.box(w * 0.94, sheet, 0.003, [0, 0.03 - sheet / 2, -0.02 - r]);
    this.color(knob).shine(0.5);
    for (const sx of [-1, 1]) this.sphere(r * 0.75, [sx * (w / 2 + r * 0.5), 0.03, -0.02]);
    if (ink && sheet > 0) { this.color(ink).glow(0.9); for (let i = 0; i < 3; i++) this.box(w * 0.6, 0.006, 0.002, [0, 0.03 - sheet * (0.3 + i * 0.22), -0.022 - r]); }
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

/** def.model factory: makeModel((b, def) => { ... }) -> (THREE, def) => Mesh (built once, cached by Spells). */
export function makeModel(fn) {
  return function model(T, def) {
    const b = new ModelBuilder();
    fn(b, def);
    return b.build(`arsenal-${def?.id || 'model'}`);
  };
}
