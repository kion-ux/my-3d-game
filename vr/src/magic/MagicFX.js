// Pooled, immediate-mode visuals shared by every magic system (spells, projectiles, telekinesis,
// weapons). Everything here is ONE draw call per family and allocation-free per frame:
//   Glows    – additive camera-facing soft sprites with a white-hot core (halos, charge orbs, sparks)
//   Ribbons  – additive camera-facing polyline strips (lightning, trails, tethers, swing arcs)
//   Blades   – instanced glowing crescents (rift blades and other energy slashes)
//   Wards    – instanced hexagonal barrier discs
//   Blocks   – instanced lit stone blocks (earth eruption before they become real pieces)
// Immediate families (glows, ribbons) are cleared by begin() at the start of spells.update and
// filled by every system during the frame; flush() uploads the used range (called by each magic
// system after it wrote, the last call of the frame wins).
import * as THREE from 'three';

export const RENDER_ORDER = { blocks: 0, wards: 11, blades: 12, ribbons: 13, glows: 14 };

const HEADER = '#include <common>\n';

// ------------------------------------------------------------------------------------ Glows
// Two kinds of sprite share one draw call:
//   billboard (aAxis.xyz = 0): camera-facing. Near the eye its apparent radius is capped (and dimmed with it) so a
//     halo at the hand never fills the view. Big billboards near the ground carry the ground height (aAxis.w) and
//     fade to nothing at it, so the terrain no longer slices them along a hard straight line.
//   disc (aAxis.xyz = normal): a world-space glow lying in the plane normal to aAxis (pools of light on the ground,
//     accretion discs).
const GLOW_VS = `${HEADER}
attribute vec4 aPosSize;
attribute vec4 aCol;
attribute float aCore;
attribute vec4 aAxis;      // xyz disc normal (0 = billboard), w ground height for the floor fade (< -1e4: none)
varying vec4 vCol;
varying vec2 vUv;
varying float vCore;
varying float vFloor;      // height above the ground in fade bands (>= 1: untouched)
void main() {
  vCol = aCol; vCore = aCore; vUv = position.xy;
  float size = aPosSize.w;
  vec4 mv;
  float wy;
  if (dot(aAxis.xyz, aAxis.xyz) > 0.25) {
    vec3 n = normalize(aAxis.xyz);
    vec3 t = normalize(cross(n, abs(n.y) < 0.95 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0)));
    vec3 w = aPosSize.xyz + (t * position.x + cross(n, t) * position.y) * size;
    mv = modelViewMatrix * vec4(w, 1.0);
    wy = w.y;
  } else {
    mv = modelViewMatrix * vec4(aPosSize.xyz, 1.0);
    float s = min(size, 0.5 * length(mv.xyz));
    vCol.a *= sqrt(s / max(size, 1e-4));
    mv.xy += position.xy * s;
    // world y of this corner (the mesh sits at the origin: view rows give the camera right/up in world space)
    wy = aPosSize.y + (modelViewMatrix[1][0] * position.x + modelViewMatrix[1][1] * position.y) * s;
  }
  vFloor = aAxis.w < -1e4 ? 2.0 : (wy - aAxis.w) / clamp(size * 0.5, 0.2, 2.5);
  gl_Position = projectionMatrix * mv;
}`;
const GLOW_FS = `${HEADER}
varying vec4 vCol;
varying vec2 vUv;
varying float vCore;
varying float vFloor;
void main() {
  float r2 = dot(vUv, vUv);
  if (r2 > 1.0 || vFloor <= 0.0) discard;
  float halo = 1.0 - r2; halo *= halo;
  float glow = exp(-r2 * 7.0) * 0.8 + halo * 0.22;
  float core = exp(-r2 * 30.0) * vCore;
  vec3 c = vCol.rgb * glow + vec3(core);
  float fl = clamp(vFloor, 0.0, 1.0);
  gl_FragColor = vec4(c * vCol.a * fl * fl * (3.0 - 2.0 * fl), 1.0);
  #include <colorspace_fragment>
}`;
const NO_FLOOR = -1e5;
const FLOOR_MIN_SIZE = 0.4;     // billboards at least this big get the ground fade (when groundOf is set)

export class Glows {
  constructor(max = 1024) {
    this.max = max;
    const g = new THREE.InstancedBufferGeometry();
    g.setAttribute('position', new THREE.Float32BufferAttribute([-1, -1, 0, 1, -1, 0, 1, 1, 0, -1, 1, 0], 3));
    g.setIndex([0, 1, 2, 0, 2, 3]);
    this.aPos = new THREE.InstancedBufferAttribute(new Float32Array(max * 4), 4).setUsage(THREE.DynamicDrawUsage);
    this.aCol = new THREE.InstancedBufferAttribute(new Float32Array(max * 4), 4).setUsage(THREE.DynamicDrawUsage);
    this.aCore = new THREE.InstancedBufferAttribute(new Float32Array(max), 1).setUsage(THREE.DynamicDrawUsage);
    this.aAxis = new THREE.InstancedBufferAttribute(new Float32Array(max * 4), 4).setUsage(THREE.DynamicDrawUsage);
    g.setAttribute('aPosSize', this.aPos); g.setAttribute('aCol', this.aCol); g.setAttribute('aCore', this.aCore);
    g.setAttribute('aAxis', this.aAxis);
    g.instanceCount = 0;
    this.geometry = g;
    this.material = new THREE.ShaderMaterial({
      vertexShader: GLOW_VS, fragmentShader: GLOW_FS, transparent: true, depthWrite: false, depthTest: true,
      blending: THREE.AdditiveBlending, premultipliedAlpha: true, fog: false, toneMapped: false,
    });
    this.mesh = new THREE.Mesh(g, this.material);
    this.mesh.name = 'magic-glows';
    this.mesh.frustumCulled = false;
    this.mesh.renderOrder = RENDER_ORDER.glows;
    this.mesh.matrixAutoUpdate = false;
    this.n = 0;
    this.dirty = false;
    /** Optional (x, z) -> ground height (or NaN): big billboards fade out at the ground instead of being cut by it. */
    this.groundOf = null;
  }
  begin() { this.n = 0; this.dirty = true; }
  /** Add one glow sprite. size = radius (m); r,g,b linear (may exceed 1); a = intensity; core = white-hot core 0..1. */
  add(x, y, z, size, r, g, b, a = 1, core = 0) {
    if (this.n >= this.max || a <= 0.002 || size <= 0) return;
    const i = this.n++, p = this.aPos.array, c = this.aCol.array, ax = this.aAxis.array;
    p[i * 4] = x; p[i * 4 + 1] = y; p[i * 4 + 2] = z; p[i * 4 + 3] = size;
    c[i * 4] = r; c[i * 4 + 1] = g; c[i * 4 + 2] = b; c[i * 4 + 3] = a;
    this.aCore.array[i] = core;
    let floor = NO_FLOOR;
    if (size >= FLOOR_MIN_SIZE && this.groundOf) {
      const h = this.groundOf(x, z);
      if (h === h && y - h < size * 1.5) floor = h;          // NaN-safe; only glows that reach the ground
    }
    ax[i * 4] = 0; ax[i * 4 + 1] = 0; ax[i * 4 + 2] = 0; ax[i * 4 + 3] = floor;
    this.dirty = true;
  }
  /** World-space glow disc of radius `size` in the plane normal to (nx, ny, nz) (unit), e.g. a pool of light on the ground. */
  addFlat(x, y, z, nx, ny, nz, size, r, g, b, a = 1, core = 0) {
    if (this.n >= this.max || a <= 0.002 || size <= 0) return;
    const i = this.n++, p = this.aPos.array, c = this.aCol.array, ax = this.aAxis.array;
    p[i * 4] = x; p[i * 4 + 1] = y; p[i * 4 + 2] = z; p[i * 4 + 3] = size;
    c[i * 4] = r; c[i * 4 + 1] = g; c[i * 4 + 2] = b; c[i * 4 + 3] = a;
    this.aCore.array[i] = core;
    ax[i * 4] = nx; ax[i * 4 + 1] = ny; ax[i * 4 + 2] = nz; ax[i * 4 + 3] = NO_FLOOR;
    this.dirty = true;
  }
  /** Convenience: Vector3 + THREE.Color. */
  addV(v, size, col, a = 1, core = 0) { this.add(v.x, v.y, v.z, size, col.r, col.g, col.b, a, core); }
  flush() {
    if (!this.dirty) return;
    this.dirty = false;
    const n = this.n;
    this.geometry.instanceCount = n;
    this.mesh.visible = n > 0;
    if (n > 0) {
      for (const at of [this.aPos, this.aCol, this.aAxis]) { at.clearUpdateRanges(); at.addUpdateRange(0, n * 4); at.needsUpdate = true; }
      this.aCore.clearUpdateRanges(); this.aCore.addUpdateRange(0, n); this.aCore.needsUpdate = true;
    }
  }
}

/**
 * Pool of light on the ground around (x, z): a glow disc fitted to the terrain's local slope (4 samples at 0.6 r)
 * and lifted just above the highest sample, so bumps do not poke through it. Falls back to a horizontal disc at
 * `y` when there is no terrain or the point is well above it (a roof, a pillar top).
 */
export function groundGlow(glows, terrain, x, y, z, size, r, g, b, a = 1, core = 0) {
  if (!terrain || !terrain.inside(x, z)) { glows.addFlat(x, y + 0.06, z, 0, 1, 0, size, r, g, b, a, core); return; }
  const hc = terrain.heightAt(x, z);
  if (Math.abs(hc - y) > 0.6) { glows.addFlat(x, y + 0.06, z, 0, 1, 0, size, r, g, b, a, core); return; }
  const e = Math.max(0.5, size * 0.6);
  const hl = terrain.heightAt(x - e, z), hr = terrain.heightAt(x + e, z), hd = terrain.heightAt(x, z - e), hu = terrain.heightAt(x, z + e);
  let nx = (hl - hr), ny = 2 * e, nz = (hd - hu);
  const l = Math.hypot(nx, ny, nz); nx /= l; ny /= l; nz /= l;
  const mid = (hl + hr + hd + hu) * 0.25;
  glows.addFlat(x, Math.max(hc, mid) + 0.07, z, nx, ny, nz, size, r, g, b, a, core);
}

// ------------------------------------------------------------------------------------ Ribbons
const RIB_VS = `${HEADER}
attribute vec3 aPrev;
attribute vec3 aNext;
attribute vec3 aSW;      // side (-1/+1), half width (m), core
attribute vec4 aCol;
varying vec4 vCol;
varying float vSide;
varying float vCore;
void main() {
  vec4 p = modelViewMatrix * vec4(position, 1.0);
  vec3 pr = (modelViewMatrix * vec4(aPrev, 1.0)).xyz;
  vec3 nx = (modelViewMatrix * vec4(aNext, 1.0)).xyz;
  vec3 t = nx - pr;
  if (dot(t, t) < 1e-12) t = vec3(1.0, 0.0, 0.0);
  vec3 sd = cross(t, p.xyz);
  float l = length(sd);
  sd = l > 1e-9 ? sd / l : vec3(0.0, 1.0, 0.0);
  p.xyz += sd * aSW.x * aSW.y;
  vSide = aSW.x; vCol = aCol; vCore = aSW.z;
  gl_Position = projectionMatrix * p;
}`;
const RIB_FS = `${HEADER}
varying vec4 vCol;
varying float vSide;
varying float vCore;
void main() {
  float v2 = vSide * vSide;
  float glow = 1.0 - v2; glow *= glow;
  float core = exp(-v2 * 16.0) * vCore;
  vec3 c = vCol.rgb * glow + vec3(core);
  gl_FragColor = vec4(c * vCol.a, 1.0);
  #include <colorspace_fragment>
}`;

export class Ribbons {
  constructor(maxPoints = 2400) {
    this.max = maxPoints;
    const nv = maxPoints * 2;
    const g = new THREE.BufferGeometry();
    const mk = (k) => new THREE.BufferAttribute(new Float32Array(nv * k), k).setUsage(THREE.DynamicDrawUsage);
    this.aP = mk(3); this.aPrev = mk(3); this.aNext = mk(3); this.aSW = mk(3); this.aCol = mk(4);
    g.setAttribute('position', this.aP); g.setAttribute('aPrev', this.aPrev); g.setAttribute('aNext', this.aNext);
    g.setAttribute('aSW', this.aSW); g.setAttribute('aCol', this.aCol);
    this.index = new THREE.BufferAttribute(new Uint16Array(maxPoints * 6), 1).setUsage(THREE.DynamicDrawUsage);
    g.setIndex(this.index);
    g.setDrawRange(0, 0);
    g.boundingSphere = new THREE.Sphere(new THREE.Vector3(), 1e6);
    this.geometry = g;
    this.material = new THREE.ShaderMaterial({
      vertexShader: RIB_VS, fragmentShader: RIB_FS, transparent: true, depthWrite: false, depthTest: true,
      blending: THREE.AdditiveBlending, premultipliedAlpha: true, fog: false, toneMapped: false, side: THREE.DoubleSide,
    });
    this.mesh = new THREE.Mesh(g, this.material);
    this.mesh.name = 'magic-ribbons';
    this.mesh.frustumCulled = false;
    this.mesh.renderOrder = RENDER_ORDER.ribbons;
    this.mesh.matrixAutoUpdate = false;
    this.np = 0; this.ni = 0; this.first = -1; this.dirty = false;
  }
  begin() { this.np = 0; this.ni = 0; this.first = -1; this.dirty = true; }
  /** Start a new strip (subsequent point() calls connect to each other). */
  start() { this.first = this.np; }
  /** Append a point to the current strip. w = half width (m); core = white core 0..1. Returns false when full. */
  point(x, y, z, w, r, g, b, a = 1, core = 0) {
    if (this.np >= this.max) return false;
    const i = this.np++, v0 = i * 2;
    const P = this.aP.array, PR = this.aPrev.array, NX = this.aNext.array, SW = this.aSW.array, C = this.aCol.array;
    const hasPrev = this.first >= 0 && i > this.first;
    for (let s = 0; s < 2; s++) {
      const v = v0 + s, o = v * 3;
      P[o] = x; P[o + 1] = y; P[o + 2] = z;
      NX[o] = x; NX[o + 1] = y; NX[o + 2] = z;
      if (hasPrev) { const q = (v0 - 2 + s) * 3; PR[o] = P[q]; PR[o + 1] = P[q + 1]; PR[o + 2] = P[q + 2]; }
      else { PR[o] = x; PR[o + 1] = y; PR[o + 2] = z; }
      SW[o] = s === 0 ? -1 : 1; SW[o + 1] = w; SW[o + 2] = core;
      const oc = v * 4; C[oc] = r; C[oc + 1] = g; C[oc + 2] = b; C[oc + 3] = a;
    }
    if (hasPrev) {
      // previous point's "next" is this point
      for (let s = 0; s < 2; s++) { const q = (v0 - 2 + s) * 3; NX[q] = x; NX[q + 1] = y; NX[q + 2] = z; }
      const a0 = v0 - 2, a1 = v0 - 1, b0 = v0, b1 = v0 + 1, I = this.index.array;
      I[this.ni++] = a0; I[this.ni++] = b0; I[this.ni++] = a1;
      I[this.ni++] = a1; I[this.ni++] = b0; I[this.ni++] = b1;
    } else if (this.first < 0) this.first = i;
    this.dirty = true;
    return true;
  }
  pointV(v, w, col, a = 1, core = 0) { return this.point(v.x, v.y, v.z, w, col.r, col.g, col.b, a, core); }
  end() { this.first = -1; }
  flush() {
    if (!this.dirty) return;
    this.dirty = false;
    const nv = this.np * 2;
    this.geometry.setDrawRange(0, this.ni);
    this.mesh.visible = this.ni > 0;
    if (this.ni > 0) {
      for (const at of [this.aP, this.aPrev, this.aNext, this.aSW]) { at.clearUpdateRanges(); at.addUpdateRange(0, nv * 3); at.needsUpdate = true; }
      this.aCol.clearUpdateRanges(); this.aCol.addUpdateRange(0, nv * 4); this.aCol.needsUpdate = true;
      this.index.clearUpdateRanges(); this.index.addUpdateRange(0, this.ni); this.index.needsUpdate = true;
    }
  }
}

// ------------------------------------------------------------------------------------ Blades
/** Unit crescent in local space: span along X (tips at x = ±0.94), bulging toward -Z (travel
 *  direction), thin along Y (the cut-plane normal). uv.x along the arc, uv.y inner (0) -> leading edge (1). */
export function crescentGeometry(segments = 48) {
  const pos = [], uv = [], idx = [];
  const thO = 70 * Math.PI / 180, Ro = 1.0;
  const tipX = Math.sin(thO) * Ro, tipZ = -Math.cos(thO) * Ro;
  // inner circle through both tips and through (0, -0.76): centre (0, 0, d), radius Ri
  const innerMid = -0.76;
  const d = (tipX * tipX + tipZ * tipZ - innerMid * innerMid) / (2 * (innerMid - tipZ)) * -1;
  const Ri = Math.abs(innerMid - d);
  const phM = Math.asin(Math.min(1, tipX / Ri));
  const rows = 3;  // inner, middle (slightly raised ridge), outer
  for (let i = 0; i <= segments; i++) {
    const u = i / segments;
    const th = -thO + 2 * thO * u, ph = -phM + 2 * phM * u;
    const ox = Math.sin(th) * Ro, oz = -Math.cos(th) * Ro;
    const ix = Math.sin(ph) * Ri, iz = d - Math.cos(ph) * Ri;
    for (let r = 0; r < rows; r++) {
      const v = r / (rows - 1);
      const x = ix + (ox - ix) * v, z = iz + (oz - iz) * v;
      const ridge = r === 1 ? 0.025 * Math.sin(Math.PI * u) : 0;
      pos.push(x, ridge, z);
      uv.push(u, v);
    }
  }
  for (let i = 0; i < segments; i++) {
    for (let r = 0; r < rows - 1; r++) {
      const a = i * rows + r, b = (i + 1) * rows + r;
      idx.push(a, b, a + 1, a + 1, b, b + 1);
    }
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
  g.setAttribute('uv', new THREE.Float32BufferAttribute(uv, 2));
  g.setIndex(idx);
  return g;
}

const BLADE_VS = `${HEADER}
attribute vec4 aTint;
varying vec2 vUv;
varying vec4 vTint;
void main() {
  vUv = uv; vTint = aTint;
  vec4 mv = modelViewMatrix * instanceMatrix * vec4(position, 1.0);
  gl_Position = projectionMatrix * mv;
}`;
const BLADE_FS = `${HEADER}
uniform float uTime;
varying vec2 vUv;
varying vec4 vTint;
void main() {
  float u = vUv.x, v = vUv.y;
  float tip = pow(max(sin(3.14159265 * u), 0.0), 0.65);
  float body = smoothstep(0.0, 0.6, v);
  float edge = smoothstep(0.80, 0.985, v);
  float streak = 0.72 + 0.28 * sin(u * 70.0 - uTime * 46.0 + v * 11.0);
  float shimmer = 0.85 + 0.15 * sin(u * 23.0 + uTime * 17.0);
  vec3 gold = vec3(1.0, 0.74, 0.32);
  vec3 col = mix(vTint.rgb, gold, smoothstep(0.5, 0.97, v)) * body * streak * shimmer * 1.35;
  col += vec3(1.0, 0.96, 0.88) * edge * 1.6;
  float a = tip * vTint.a;
  gl_FragColor = vec4(col * a, 1.0);
  #include <colorspace_fragment>
}`;

export class Blades {
  constructor(max = 32, timeUniform) {
    this.max = max;
    const g = crescentGeometry(48);
    this.aTint = new THREE.InstancedBufferAttribute(new Float32Array(max * 4), 4).setUsage(THREE.DynamicDrawUsage);
    g.setAttribute('aTint', this.aTint);
    this.material = new THREE.ShaderMaterial({
      vertexShader: BLADE_VS, fragmentShader: BLADE_FS, uniforms: { uTime: timeUniform },
      transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, premultipliedAlpha: true,
      side: THREE.DoubleSide, fog: false, toneMapped: false,
    });
    this.mesh = new THREE.InstancedMesh(g, this.material, max);
    this.mesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    this.mesh.frustumCulled = false; this.mesh.renderOrder = RENDER_ORDER.blades; this.mesh.name = 'magic-blades';
    this.mesh.count = 0; this.mesh.visible = false;
    this.n = 0; this.dirty = false;
  }
  begin() { this.n = 0; this.dirty = true; }
  /** matrix: Matrix4 (local X = span, local -Z = travel, local Y = plane normal, scale = half width). */
  add(matrix, r, g, b, a) {
    if (this.n >= this.max) return;
    const i = this.n++;
    this.mesh.setMatrixAt(i, matrix);
    const t = this.aTint.array; t[i * 4] = r; t[i * 4 + 1] = g; t[i * 4 + 2] = b; t[i * 4 + 3] = a;
    this.dirty = true;
  }
  flush() {
    if (!this.dirty) return;
    this.dirty = false;
    this.mesh.count = this.n; this.mesh.visible = this.n > 0;
    if (this.n) { this.mesh.instanceMatrix.needsUpdate = true; this.aTint.needsUpdate = true; }
  }
}

// ------------------------------------------------------------------------------------ Wards
// A see-through barrier: a bright rim, a faint honeycomb that thickens toward the edge and an almost clear
// interior (it is held 0.6-0.9 m from the eyes and must not bleach what it blocks). Hits light the rim and send a
// ripple ring out from the impact point instead of flashing the whole disc. The interior fades further when the
// ward is very close to the eye.
const WARD_VS = `${HEADER}
attribute vec4 aTint;
attribute vec4 aFx;      // flash, seed, hit point (disc space, -1..1)
varying vec2 vP;
varying vec4 vTint;
varying vec4 vFx;
varying float vNear;
void main() {
  vP = position.xy; vTint = aTint; vFx = aFx;
  vec4 mv = modelViewMatrix * instanceMatrix * vec4(position, 1.0);
  vNear = smoothstep(0.45, 1.6, length(mv.xyz));
  gl_Position = projectionMatrix * mv;
}`;
const WARD_FS = `${HEADER}
uniform float uTime;
varying vec2 vP;
varying vec4 vTint;
varying vec4 vFx;
varying float vNear;
void main() {
  vec2 q = abs(vP);
  float d = max(q.y, q.x * 0.8660254 + q.y * 0.5) / 0.8660254;     // 1 at the hexagon boundary
  // inner honeycomb
  vec2 p = vP * 5.2 + vec2(0.0, uTime * 0.25);
  const vec2 s = vec2(1.0, 1.7320508);
  vec4 hc = floor(vec4(p, p - vec2(0.5, 1.0)) / s.xyxy) + 0.5;
  vec4 h = vec4(p - hc.xy * s, p - (hc.zw + 0.5) * s);
  vec2 cell = dot(h.xy, h.xy) < dot(h.zw, h.zw) ? h.xy : h.zw;
  vec2 cq = abs(cell);
  float hd = max(dot(cq, s * 0.5), cq.x);
  float line = smoothstep(0.43, 0.49, hd);
  float rim = smoothstep(0.84, 0.97, d) * (1.0 - smoothstep(0.985, 1.0, d) * 0.6);
  float ripple = 0.5 + 0.5 * sin(d * 18.0 - uTime * 7.0 + vFx.y * 6.0);
  float flash = vFx.x;
  // impact: a ring running out from the hit point + a small hot spot on it
  float hr = length(vP - vFx.zw);
  float ringR = (1.0 - min(flash, 1.0)) * 0.85 + 0.12;
  float ring = exp(-(hr - ringR) * (hr - ringR) * 320.0) * min(flash, 1.0);
  float spot = exp(-hr * hr * 60.0) * flash;
  float inner = (0.022 + 0.022 * ripple + line * (0.035 + 0.05 * ripple) * (0.25 + 0.75 * d * d)) * mix(0.4, 1.0, vNear);
  float a = inner + rim * (0.95 + 1.2 * flash) + ring * 0.55 + spot * 0.3;
  vec3 col = vTint.rgb * a + vec3(1.0) * (rim * (0.12 + 0.3 * flash) + ring * 0.12 + spot * 0.1);
  // premultiplied (One, OneMinusSrcAlpha): the rim and the ripple dim what is behind them a little, so they stay
  // golden over a bright sky instead of clipping to white; the clear interior stays purely additive
  gl_FragColor = vec4(col * vTint.a, clamp(rim * 0.5 + ring * 0.3, 0.0, 0.6) * vTint.a);
  #include <colorspace_fragment>
}`;

export class Wards {
  constructor(max = 16, timeUniform) {
    this.max = max;
    const g = new THREE.CircleGeometry(1, 6);
    this.aTint = new THREE.InstancedBufferAttribute(new Float32Array(max * 4), 4).setUsage(THREE.DynamicDrawUsage);
    this.aFx = new THREE.InstancedBufferAttribute(new Float32Array(max * 4), 4).setUsage(THREE.DynamicDrawUsage);
    g.setAttribute('aTint', this.aTint); g.setAttribute('aFx', this.aFx);
    this.material = new THREE.ShaderMaterial({
      vertexShader: WARD_VS, fragmentShader: WARD_FS, uniforms: { uTime: timeUniform },
      transparent: true, depthWrite: false, blending: THREE.CustomBlending, blendEquation: THREE.AddEquation,
      blendSrc: THREE.OneFactor, blendDst: THREE.OneMinusSrcAlphaFactor, premultipliedAlpha: true,
      side: THREE.DoubleSide, fog: false, toneMapped: false,
    });
    this.mesh = new THREE.InstancedMesh(g, this.material, max);
    this.mesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    this.mesh.frustumCulled = false; this.mesh.renderOrder = RENDER_ORDER.wards; this.mesh.name = 'magic-wards';
    this.mesh.count = 0; this.mesh.visible = false;
    this.n = 0; this.dirty = false;
  }
  begin() { this.n = 0; this.dirty = true; }
  /** hitU/hitV: last impact point in disc space (-1..1 across the radius); the flash ripples out from it. */
  add(matrix, r, g, b, a, flash = 0, seed = 0, hitU = 0, hitV = 0) {
    if (this.n >= this.max) return;
    const i = this.n++;
    this.mesh.setMatrixAt(i, matrix);
    const t = this.aTint.array; t[i * 4] = r; t[i * 4 + 1] = g; t[i * 4 + 2] = b; t[i * 4 + 3] = a;
    const f = this.aFx.array; f[i * 4] = flash; f[i * 4 + 1] = seed; f[i * 4 + 2] = hitU; f[i * 4 + 3] = hitV;
    this.dirty = true;
  }
  flush() {
    if (!this.dirty) return;
    this.dirty = false;
    this.mesh.count = this.n; this.mesh.visible = this.n > 0;
    if (this.n) { this.mesh.instanceMatrix.needsUpdate = true; this.aTint.needsUpdate = true; this.aFx.needsUpdate = true; }
  }
}

// ------------------------------------------------------------------------------------ Blocks
/** Chamfered box (unit cube centred on the origin) with darker lower vertices for a grounded look. */
function stoneBlockGeometry() {
  const g = new THREE.BoxGeometry(1, 1, 1, 2, 2, 2).toNonIndexed();
  const p = g.attributes.position;
  const col = new Float32Array(p.count * 3);
  for (let i = 0; i < p.count; i++) {
    let x = p.getX(i), y = p.getY(i), z = p.getZ(i);
    // pull edge/corner vertices inward a little: chamfered silhouette
    const ex = Math.abs(x) > 0.49, ey = Math.abs(y) > 0.49, ez = Math.abs(z) > 0.49;
    const edges = (ex ? 1 : 0) + (ey ? 1 : 0) + (ez ? 1 : 0);
    if (edges >= 2) { const k = edges === 3 ? 0.9 : 0.94; x *= k; y = y * (0.98 + 0.02 * k); z *= k; }
    p.setXYZ(i, x, y, z);
    const shade = 0.72 + 0.28 * (y + 0.5);
    col[i * 3] = shade; col[i * 3 + 1] = shade * 0.97; col[i * 3 + 2] = shade * 0.92;
  }
  g.setAttribute('color', new THREE.BufferAttribute(col, 3));
  g.computeVertexNormals();
  return g;
}

export class Blocks {
  constructor(max = 48) {
    this.max = max;
    const g = stoneBlockGeometry();
    this.aGlow = new THREE.InstancedBufferAttribute(new Float32Array(max), 1).setUsage(THREE.DynamicDrawUsage);
    g.setAttribute('aGlow', this.aGlow);
    this.material = new THREE.MeshLambertMaterial({ vertexColors: true, flatShading: true });
    this.material.onBeforeCompile = (shader) => {
      shader.vertexShader = shader.vertexShader
        .replace('#include <common>', '#include <common>\nattribute float aGlow;\nvarying float vGlow;')
        .replace('#include <begin_vertex>', '#include <begin_vertex>\nvGlow = aGlow;');
      shader.fragmentShader = shader.fragmentShader
        .replace('#include <common>', '#include <common>\nvarying float vGlow;')
        .replace('#include <emissivemap_fragment>', '#include <emissivemap_fragment>\ntotalEmissiveRadiance += vec3(1.0, 0.5, 0.16) * vGlow;');
    };
    this.material.customProgramCacheKey = () => 'magic-blocks-v1';
    this.mesh = new THREE.InstancedMesh(g, this.material, max);
    this.mesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    this.mesh.setColorAt(0, new THREE.Color(1, 1, 1));           // create instanceColor once (program variant)
    this.mesh.instanceColor.setUsage(THREE.DynamicDrawUsage);
    this.mesh.frustumCulled = false; this.mesh.renderOrder = RENDER_ORDER.blocks; this.mesh.name = 'magic-blocks';
    this.mesh.count = 0; this.mesh.visible = false;
    this.n = 0; this.dirty = false;
  }
  begin() { this.n = 0; this.dirty = true; }
  add(matrix, color, glow = 0) {
    if (this.n >= this.max) return;
    const i = this.n++;
    this.mesh.setMatrixAt(i, matrix);
    this.mesh.setColorAt(i, color);
    this.aGlow.array[i] = glow;
    this.dirty = true;
  }
  flush() {
    if (!this.dirty) return;
    this.dirty = false;
    this.mesh.count = this.n; this.mesh.visible = this.n > 0;
    if (this.n) { this.mesh.instanceMatrix.needsUpdate = true; this.mesh.instanceColor.needsUpdate = true; this.aGlow.needsUpdate = true; }
  }
}

// ------------------------------------------------------------------------------------ container
/** All magic visual families + a shared time uniform. Owned by game.spells (spells.fx). */
export class MagicFX {
  constructor() {
    this.time = { value: 0 };
    this.glows = new Glows(1400);
    this.ribbons = new Ribbons(2400);
    this.blades = new Blades(32, this.time);
    this.wards = new Wards(16, this.time);
    this.blocks = new Blocks(64);
    this.families = [this.glows, this.ribbons, this.blades, this.wards, this.blocks];
  }
  init(scene) { for (const f of this.families) scene.add(f.mesh); }
  /** Start of the magic frame (spells.update): clear immediate-mode families. */
  begin(t) { this.time.value = t; for (const f of this.families) f.begin(); }
  flush() { for (const f of this.families) f.flush(); }
  stats() { return { glows: this.glows.n, ribbonPts: this.ribbons.np, blades: this.blades.n, wards: this.wards.n, blocks: this.blocks.n }; }
}
