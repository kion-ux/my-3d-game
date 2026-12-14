// Rope / chain / whip meshes (design weapons.md W6): a tube swept along a node polyline (flexcore.js state), drawn as
// ONE mesh = 1 draw call. The node polyline is smoothed with Catmull-Rom (`sub` rings per segment), rings are
// oriented with parallel-transport frames (no twist, no candy-wrapper pinch), and the surface pattern is drawn in the
// fragment shader from the arc length (braid helix, oval links, twisted strands with wraps, or plain) so it stays
// crisp at 6 sides. Positions / normals are rewritten on the CPU each frame (<= ~400 vertices per rope: one small
// buffer upload) -- no skinning, no bone texture (deviation from "skinned tube", recorded in the WB notes).
//
//   const tube = ropeTube({ nodes: 16, sides: 6, sub: 3, r0: 0.011, r1: 0.003, style: 'braid', colorA: '#8a5a2e',
//                           colorB: '#3a2412', period: 0.05, glow: 0 });
//   scene.add(tube.mesh);  ...  tube.update(st.pos, st.n);  ...  tube.dispose()
//   styles: 'plain' | 'braid' (two-tone helix) | 'links' (oval links, dark joints, metal) | 'twist' (3 strands, colorB
//           wrap every `period` m) ; tube.setGlow(0..2, css?) tints the whole rope (imbued / charged)
//
//   const batch = ropeBatch({ max: 8, nodes: 16, sides: 6, sub: 2 });       // all tethers of the game: 1 draw call
//   batch.begin(); batch.add(pos, count, radius, colorA, colorB, style); ... batch.end();
//
// Materials: one Phong program shared by every rope (vertex colours A/B + pattern attribute); not the held-model
// material, whose object-space noise would swim along a moving rope.
import * as THREE from 'three';

const STYLE = { plain: 0, braid: 1, links: 2, twist: 3 };
let _material = null;
/** The shared rope material (1 program for every rope / chain / tether). */
export function ropeMaterial() {
  if (_material) return _material;
  const m = new THREE.MeshPhongMaterial({ vertexColors: true, shininess: 40, specular: new THREE.Color(0.08, 0.08, 0.08) });
  m.onBeforeCompile = (sh) => {
    sh.vertexShader = sh.vertexShader
      .replace('#include <common>', '#include <common>\nattribute vec4 aRope;\nattribute vec3 aColB;\nvarying vec4 vRope;\nvarying vec3 vColB;')
      .replace('#include <begin_vertex>', '#include <begin_vertex>\nvRope = aRope;\nvColB = aColB;');
    sh.fragmentShader = sh.fragmentShader
      .replace('#include <common>', '#include <common>\nvarying vec4 vRope;\nvarying vec3 vColB;')
      .replace('#include <color_fragment>', `#include <color_fragment>
float rpS = vRope.x, rpA = vRope.y, rpStyle = vRope.z;
float rpShade = 1.0;
if (rpStyle > 0.5 && rpStyle < 1.5) {
  float h = fract(rpS + rpA);
  float h2 = fract(rpS - rpA);
  float b = step(0.5, fract(h * 2.0)) * 0.5 + step(0.5, fract(h2 * 2.0)) * 0.5;
  diffuseColor.rgb = mix(diffuseColor.rgb, vColB, b);
  rpShade = 0.82 + 0.18 * sin(6.2831853 * h * 2.0);
} else if (rpStyle > 1.5 && rpStyle < 2.5) {
  float l = fract(rpS);
  float joint = smoothstep(0.0, 0.12, l) * smoothstep(1.0, 0.88, l);
  float facing = abs(sin(3.14159265 * (rpA * 2.0 + floor(rpS) * 0.5)));
  rpShade = mix(0.35, 1.0, joint) * (0.8 + 0.2 * facing);
  diffuseColor.rgb = mix(vColB, diffuseColor.rgb, joint);
} else if (rpStyle > 2.5) {
  float h = fract(rpS * 6.0 + rpA * 3.0);
  rpShade = 0.72 + 0.28 * sin(3.14159265 * h);
  float wrap = step(0.9, fract(rpS));
  diffuseColor.rgb = mix(diffuseColor.rgb, vColB, wrap);
}
diffuseColor.rgb *= rpShade;`)
      .replace('#include <emissivemap_fragment>', '#include <emissivemap_fragment>\ntotalEmissiveRadiance += diffuseColor.rgb * vRope.w;');
  };
  m.customProgramCacheKey = () => 'mf-rope-v1';
  _material = m;
  return m;
}

const _c = new THREE.Color();
// scratch (module level, sized for the largest rope)
let _pts = new Float64Array(3 * 256), _tan = new Float64Array(3 * 256), _len = new Float64Array(256);

function ensureScratch(rings) {
  if (_len.length >= rings) return;
  _pts = new Float64Array(3 * rings); _tan = new Float64Array(3 * rings); _len = new Float64Array(rings);
}

/** Catmull-Rom resample of `count` nodes into rings = (count-1)*sub+1 points (+ tangents, arc length). */
function resample(src, count, sub) {
  const rings = (count - 1) * sub + 1;
  ensureScratch(rings);
  let r = 0;
  for (let i = 0; i < count - 1; i++) {
    const i0 = Math.max(0, i - 1) * 3, i1 = i * 3, i2 = (i + 1) * 3, i3 = Math.min(count - 1, i + 2) * 3;
    for (let s = 0; s < sub; s++) {
      const t = s / sub, t2 = t * t, t3 = t2 * t;
      for (let c = 0; c < 3; c++) {
        const p0 = src[i0 + c], p1 = src[i1 + c], p2 = src[i2 + c], p3 = src[i3 + c];
        _pts[r * 3 + c] = 0.5 * (2 * p1 + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 + (-p0 + 3 * p1 - 3 * p2 + p3) * t3);
      }
      r++;
    }
  }
  const l = (count - 1) * 3;
  _pts[r * 3] = src[l]; _pts[r * 3 + 1] = src[l + 1]; _pts[r * 3 + 2] = src[l + 2]; r++;
  // tangents (central differences) + arc length
  let acc = 0; _len[0] = 0;
  for (let i = 0; i < rings; i++) {
    const a = Math.max(0, i - 1) * 3, b = Math.min(rings - 1, i + 1) * 3;
    let tx = _pts[b] - _pts[a], ty = _pts[b + 1] - _pts[a + 1], tz = _pts[b + 2] - _pts[a + 2];
    const tl = Math.hypot(tx, ty, tz);
    if (tl > 1e-9) { tx /= tl; ty /= tl; tz /= tl; } else if (i > 0) { tx = _tan[i * 3 - 3]; ty = _tan[i * 3 - 2]; tz = _tan[i * 3 - 1]; } else { tx = 0; ty = -1; tz = 0; }
    _tan[i * 3] = tx; _tan[i * 3 + 1] = ty; _tan[i * 3 + 2] = tz;
    if (i > 0) { const k = i * 3; acc += Math.hypot(_pts[k] - _pts[k - 3], _pts[k + 1] - _pts[k - 2], _pts[k + 2] - _pts[k - 1]); _len[i] = acc; }
  }
  return rings;
}

/**
 * Write one tube into position / normal / aRope arrays starting at vertex `v0`. ringsCap rings are written: rings past
 * the polyline collapse onto its end point (degenerate, invisible). (rx, ry, rz) = reference direction for the first
 * frame (keeps the pattern from spinning as the rope swings); radius(t) via r0 -> r1 taper.
 */
function writeTube(P, N, R, v0, ringsCap, sides, src, count, sub, r0, r1, style, period, glow, rx, ry, rz) {
  const rings = resample(src, Math.max(2, count), sub);
  const total = _len[rings - 1] || 1;
  // first frame normal: reference projected off the tangent
  let tx = _tan[0], ty = _tan[1], tz = _tan[2];
  let nx = rx - tx * (rx * tx + ry * ty + rz * tz), ny = ry - ty * (rx * tx + ry * ty + rz * tz), nz = rz - tz * (rx * tx + ry * ty + rz * tz);
  let nl = Math.hypot(nx, ny, nz);
  if (nl < 1e-4) { nx = 1 - tx * tx; ny = -tx * ty; nz = -tx * tz; nl = Math.hypot(nx, ny, nz) || 1; }
  nx /= nl; ny /= nl; nz /= nl;
  const per = sides + 1;
  for (let i = 0; i < ringsCap; i++) {
    const ri = Math.min(i, rings - 1);
    if (i > 0 && i < rings) {
      // parallel transport: remove the new tangent's component from the previous normal
      tx = _tan[ri * 3]; ty = _tan[ri * 3 + 1]; tz = _tan[ri * 3 + 2];
      const d = nx * tx + ny * ty + nz * tz;
      nx -= tx * d; ny -= ty * d; nz -= tz * d;
      nl = Math.hypot(nx, ny, nz);
      if (nl < 1e-6) { nx = 1 - tx * tx; ny = -tx * ty; nz = -tx * tz; nl = Math.hypot(nx, ny, nz) || 1; }
      nx /= nl; ny /= nl; nz /= nl;
    }
    // binormal b = t x n
    const bx = ty * nz - tz * ny, by = tz * nx - tx * nz, bz = tx * ny - ty * nx;
    const u = _len[ri] / total;
    const rad = i < rings ? r0 + (r1 - r0) * u : 0;
    const cx = _pts[ri * 3], cy = _pts[ri * 3 + 1], cz = _pts[ri * 3 + 2];
    const s = _len[ri] / period;
    for (let k = 0; k <= sides; k++) {
      const a = (k / sides) * Math.PI * 2, ca = Math.cos(a), sa = Math.sin(a);
      const ox = nx * ca + bx * sa, oy = ny * ca + by * sa, oz = nz * ca + bz * sa;
      const v = v0 + i * per + k, o = v * 3;
      P[o] = cx + ox * rad; P[o + 1] = cy + oy * rad; P[o + 2] = cz + oz * rad;
      N[o] = ox; N[o + 1] = oy; N[o + 2] = oz;
      const q = v * 4;
      R[q] = s; R[q + 1] = k / sides; R[q + 2] = style; R[q + 3] = glow;
    }
  }
}

function tubeIndex(index, i0, v0, ringsCap, sides) {
  const per = sides + 1;
  let o = i0;
  for (let i = 0; i < ringsCap - 1; i++) {
    for (let k = 0; k < sides; k++) {
      const a = v0 + i * per + k, b = a + 1, c = a + per, d = c + 1;
      index[o++] = a; index[o++] = c; index[o++] = b;
      index[o++] = b; index[o++] = c; index[o++] = d;
    }
  }
  return o;
}

function makeGeometry(verts, indexCount) {
  const g = new THREE.BufferGeometry();
  const pos = new THREE.BufferAttribute(new Float32Array(verts * 3), 3).setUsage(THREE.DynamicDrawUsage);
  const nrm = new THREE.BufferAttribute(new Float32Array(verts * 3), 3).setUsage(THREE.DynamicDrawUsage);
  const rope = new THREE.BufferAttribute(new Float32Array(verts * 4), 4).setUsage(THREE.DynamicDrawUsage);
  g.setAttribute('position', pos); g.setAttribute('normal', nrm); g.setAttribute('aRope', rope);
  g.setAttribute('color', new THREE.BufferAttribute(new Float32Array(verts * 3), 3));
  g.setAttribute('aColB', new THREE.BufferAttribute(new Float32Array(verts * 3), 3));
  const idx = verts > 65535 ? new Uint32Array(indexCount) : new Uint16Array(indexCount);
  g.setIndex(new THREE.BufferAttribute(idx, 1));
  g.boundingSphere = new THREE.Sphere(new THREE.Vector3(), 1e5);
  return g;
}
function fillColors(g, v0, n, a, b) {
  const A = g.attributes.color.array, B = g.attributes.aColB.array;
  _c.set(a ?? '#888888'); const ar = _c.r, ag = _c.g, ab = _c.b;
  _c.set(b ?? a ?? '#444444');
  for (let v = v0; v < v0 + n; v++) { A[v * 3] = ar; A[v * 3 + 1] = ag; A[v * 3 + 2] = ab; B[v * 3] = _c.r; B[v * 3 + 1] = _c.g; B[v * 3 + 2] = _c.b; }
  g.attributes.color.needsUpdate = true; g.attributes.aColB.needsUpdate = true;
}

/** One rope / chain / whip thong (1 draw call). See the file header. */
export class RopeTube {
  constructor(o = {}) {
    this.nodes = Math.max(2, o.nodes | 0 || 16);
    this.sides = Math.max(3, o.sides | 0 || 6);
    this.sub = Math.max(1, o.sub | 0 || 3);
    this.r0 = o.r0 ?? 0.012; this.r1 = o.r1 ?? this.r0;
    this.style = STYLE[o.style] ?? (typeof o.style === 'number' ? o.style : 1);
    this.period = o.period ?? (this.style === 2 ? (o.r0 ?? 0.012) * 5 : 0.06);
    this.glow = o.glow ?? 0;
    this.rings = (this.nodes - 1) * this.sub + 1;
    const verts = this.rings * (this.sides + 1);
    const g = makeGeometry(verts, (this.rings - 1) * this.sides * 6);
    tubeIndex(g.index.array, 0, 0, this.rings, this.sides);
    fillColors(g, 0, verts, o.colorA ?? '#8a6a48', o.colorB ?? '#3a2a1a');
    this.colorA = o.colorA ?? '#8a6a48'; this.colorB = o.colorB ?? '#3a2a1a';
    this.mesh = new THREE.Mesh(g, ropeMaterial());
    this.mesh.frustumCulled = false;
    this.mesh.matrixAutoUpdate = false;
    this.mesh.name = o.name || 'rope';
    this.mesh.castShadow = false;
    this.ref = [0, 1, 0];
  }
  /** Rewrite the tube from a node polyline (flat xyz array, `count` nodes; defaults to this.nodes). */
  update(pos, count = this.nodes) {
    const g = this.mesh.geometry, a = g.attributes;
    writeTube(a.position.array, a.normal.array, a.aRope.array, 0, this.rings, this.sides, pos, Math.min(count, this.nodes), this.sub,
      this.r0, this.r1, this.style, this.period, this.glow, this.ref[0], this.ref[1], this.ref[2]);
    a.position.needsUpdate = true; a.normal.needsUpdate = true; a.aRope.needsUpdate = true;
  }
  /** Reference direction for the first ring's frame (e.g. the hand's +X), so the pattern turns with the handle. */
  setRef(x, y, z) { this.ref[0] = x; this.ref[1] = y; this.ref[2] = z; }
  setGlow(g, css) {
    this.glow = g;
    if (css) { const g2 = this.mesh.geometry; fillColors(g2, 0, g2.attributes.color.count, css, this.colorB); this._tinted = true; }
    else if (this._tinted) { const g2 = this.mesh.geometry; fillColors(g2, 0, g2.attributes.color.count, this.colorA, this.colorB); this._tinted = false; }
  }
  setColors(a, b) { this.colorA = a; this.colorB = b; const g = this.mesh.geometry; fillColors(g, 0, g.attributes.color.count, a, b); }
  setVisible(v) { this.mesh.visible = !!v; }
  dispose() { this.mesh.removeFromParent(); this.mesh.geometry.dispose(); }
}
export function ropeTube(o) { return new RopeTube(o); }

/** Many ropes in one draw call (tethers, nets): fixed slots of `nodes` nodes each. */
export class RopeBatch {
  constructor(o = {}) {
    this.max = Math.max(1, o.max | 0 || 8);
    this.nodes = Math.max(2, o.nodes | 0 || 16);
    this.sides = Math.max(3, o.sides | 0 || 6);
    this.sub = Math.max(1, o.sub | 0 || 2);
    this.rings = (this.nodes - 1) * this.sub + 1;
    this.per = this.rings * (this.sides + 1);
    this.perIdx = (this.rings - 1) * this.sides * 6;
    const g = makeGeometry(this.per * this.max, this.perIdx * this.max);
    for (let s = 0; s < this.max; s++) tubeIndex(g.index.array, s * this.perIdx, s * this.per, this.rings, this.sides);
    g.setDrawRange(0, 0);
    this.mesh = new THREE.Mesh(g, ropeMaterial());
    this.mesh.frustumCulled = false; this.mesh.matrixAutoUpdate = false; this.mesh.name = o.name || 'rope-batch';
    this.count = 0;
    this._cols = new Array(this.max).fill('');
  }
  begin() { this.count = 0; }
  /** Add one rope (flat xyz node array, `count` <= nodes). Returns false when the batch is full. */
  add(pos, count, radius = 0.007, colorA = '#c8b48a', colorB = '#7a5a3a', style = 'twist', glow = 0, period = 0.5) {
    if (this.count >= this.max) return false;
    const s = this.count++, g = this.mesh.geometry, a = g.attributes, v0 = s * this.per;
    const key = colorA + colorB;
    if (this._cols[s] !== key) { fillColors(g, v0, this.per, colorA, colorB); this._cols[s] = key; }
    writeTube(a.position.array, a.normal.array, a.aRope.array, v0, this.rings, this.sides, pos, Math.min(count, this.nodes), this.sub,
      radius, radius, STYLE[style] ?? 3, period, glow, 0, 1, 0);
    return true;
  }
  end() {
    const g = this.mesh.geometry, a = g.attributes;
    g.setDrawRange(0, this.count * this.perIdx);
    if (this.count) { a.position.needsUpdate = true; a.normal.needsUpdate = true; a.aRope.needsUpdate = true; }
    this.mesh.visible = this.count > 0;
  }
  dispose() { this.mesh.removeFromParent(); this.mesh.geometry.dispose(); }
}
export function ropeBatch(o) { return new RopeBatch(o); }
