// Skinned procedural geometry builder used by the arms and the avatars: lofted rings (anatomical cross-sections)
// with per-ring bone weights, colours and a surface family id, plus raw skinned geometry (the hand GLBs).
// Output attributes: position, normal, uv, color, aMG (family id, glove coordinate), aNail, skinIndex, skinWeight.
import * as THREE from 'three';

const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3(), _n = new THREE.Vector3();
const NO_NAIL = [9, 9, -9];

/** Super-ellipse cross-section: returns f(theta) -> [a, b]; pow 2 = ellipse, larger = boxier; back scales b < 0. */
export function ell(rx, ry, pow = 2, back = 1, shift = 0) {
  const e = 2 / pow;
  return (t) => {
    const c = Math.cos(t), s = Math.sin(t);
    const a = Math.sign(c) * Math.pow(Math.abs(c), e) * rx;
    let b = Math.sign(s) * Math.pow(Math.abs(s), e) * ry;
    if (b < 0) b *= back;
    return [a, b + shift];
  };
}

export class MeshBuilder {
  constructor() {
    this.pos = []; this.nrm = []; this.hasN = []; this.uv = []; this.col = []; this.mg = []; this.nail = [];
    this.si = []; this.sw = []; this.idx = []; this.seams = [];
  }
  get count() { return this.pos.length / 3; }

  /** Add one vertex. bones = [index, weight, ...] (up to 4 pairs, normalised here). Returns its index. */
  vert(x, y, z, u, v, color, mat, bones, glove = -1, nail = NO_NAIL) {
    const i = this.count;
    this.pos.push(x, y, z); this.nrm.push(0, 0, 0); this.hasN.push(0); this.uv.push(u, v);
    this.col.push(color[0], color[1], color[2]); this.mg.push(mat, glove); this.nail.push(nail[0], nail[1], nail[2]);
    let sum = 0;
    for (let k = 1; k < bones.length && k < 8; k += 2) sum += bones[k];
    for (let k = 0; k < 4; k++) {
      const has = k * 2 + 1 < bones.length;
      this.si.push(has ? bones[k * 2] : 0); this.sw.push(has ? bones[k * 2 + 1] / (sum || 1) : 0);
    }
    return i;
  }
  tri(a, b, c) { this.idx.push(a, b, c); }

  /**
   * Loft a surface through rings. ring = { c:[x,y,z], u:[x,y,z], v:[x,y,z] (ring-plane axes), f(theta) -> [a,b],
   *   vv (metres along, for the weave), color:[r,g,b] | fn(theta), w: bones | fn(theta) -> bones }.
   * opts: { n = 12 segments, mat, a0 = 0, a1 = 2π (an arc < 2π makes an open strip), thetas (custom angles),
   *   capStart, capEnd (fan caps), band (true: uv.y runs 0..1 across the rings, uv.x metres: trims / straps) }.
   */
  loft(rings, opts = {}) {
    const n = opts.n ?? 12, mat = opts.mat ?? 0;
    const a0 = opts.a0 ?? 0, a1 = opts.a1 ?? Math.PI * 2;
    const closed = opts.closed ?? (Math.abs(a1 - a0 - Math.PI * 2) < 1e-6 && !opts.thetas);
    const cols = n + 1, start = this.count, i0 = this.idx.length;
    const rows = [];
    for (let r = 0; r < rings.length; r++) {
      const R = rings[r], row = this.count; rows.push(row);
      let arc = 0, px = 0, py = 0, pz = 0;
      for (let j = 0; j < cols; j++) {
        const th = opts.thetas ? opts.thetas[j] : a0 + (a1 - a0) * j / n;
        let x, y, z;
        if (R.p) { const q = R.p(th); x = q[0]; y = q[1]; z = q[2]; }       // free-form ring: absolute points
        else { const q = R.f(th); x = R.c[0] + R.u[0] * q[0] + R.v[0] * q[1]; y = R.c[1] + R.u[1] * q[0] + R.v[1] * q[1]; z = R.c[2] + R.u[2] * q[0] + R.v[2] * q[1]; }
        if (j > 0) arc += Math.hypot(x - px, y - py, z - pz);
        px = x; py = y; pz = z;
        const color = typeof R.color === 'function' ? R.color(th) : R.color;
        const w = typeof R.w === 'function' ? R.w(th) : R.w;
        this.vert(x, y, z, arc, opts.band ? r / (rings.length - 1) : (R.vv ?? 0), color, mat, w);
      }
      if (closed) this.seams.push(row, row + n);
    }
    for (let r = 0; r < rings.length - 1; r++) {
      for (let j = 0; j < n; j++) {
        const a = rows[r] + j, b = rows[r] + j + 1, c = rows[r + 1] + j + 1, d = rows[r + 1] + j;
        this.idx.push(a, b, c, a, c, d);
      }
    }
    // caps (triangle fans to the ring centre)
    const cap = (r, flip) => {
      const R = rings[r], color = typeof R.color === 'function' ? R.color(0) : R.color, w = typeof R.w === 'function' ? R.w(0) : R.w;
      let cx = 0, cy = 0, cz = 0;
      for (let j = 0; j < n; j++) { cx += this.pos[(rows[r] + j) * 3] / n; cy += this.pos[(rows[r] + j) * 3 + 1] / n; cz += this.pos[(rows[r] + j) * 3 + 2] / n; }
      const ci = this.vert(cx, cy, cz, 0, R.vv ?? 0, color, mat, w);
      for (let j = 0; j < n; j++) { if (flip) this.idx.push(ci, rows[r] + j + 1, rows[r] + j); else this.idx.push(ci, rows[r] + j, rows[r] + j + 1); }
    };
    if (opts.capStart) cap(0, true);
    if (opts.capEnd) cap(rings.length - 1, false);
    // make the surface face outward (away from the ring centres); flip the whole loft if it does not
    let vote = 0;
    for (let t = i0; t < this.idx.length && t < i0 + 6 * n * Math.max(1, rings.length - 1); t += 3) {
      const ia = this.idx[t], ib = this.idx[t + 1], ic = this.idx[t + 2];
      _a.fromArray(this.pos, ia * 3); _b.fromArray(this.pos, ib * 3); _c.fromArray(this.pos, ic * 3);
      _n.subVectors(_b, _a).cross(_c.sub(_a));
      const r = Math.min(rings.length - 1, Math.floor((ia - start) / cols));
      _b.fromArray(rings[r].c);
      vote += _n.dot(_a.sub(_b));
    }
    if ((vote < 0) !== !!opts.flip) for (let t = i0; t < this.idx.length; t += 3) { const s = this.idx[t + 1]; this.idx[t + 1] = this.idx[t + 2]; this.idx[t + 2] = s; }
    return rows;
  }

  /** Triangle fan (flat patch) facing `face` ([x,y,z]): centre + rim points, each { p:[x,y,z], uv:[u,v] }. */
  fan(center, rim, face, color, mat, bones) {
    const ci = this.vert(center.p[0], center.p[1], center.p[2], center.uv[0], center.uv[1], color, mat, bones);
    const first = this.count;
    for (const r of rim) this.vert(r.p[0], r.p[1], r.p[2], r.uv[0], r.uv[1], color, mat, bones);
    _a.fromArray(rim[0].p).sub(_c.fromArray(center.p)); _b.fromArray(rim[1].p).sub(_c);
    const ccw = _n.crossVectors(_a, _b).dot(_c.fromArray(face)) > 0;
    for (let j = 0; j < rim.length; j++) { const a = first + j, b = first + (j + 1) % rim.length; if (ccw) this.idx.push(ci, a, b); else this.idx.push(ci, b, a); }
  }

  /**
   * Append raw skinned geometry (hand). data: { pos, nrm, uv?, col, glove, nail, si, sw, idx } typed arrays (4 bone
   * influences per vertex, indices local to the hand skeleton). matrix: placement; boneBase: index offset.
   */
  append(data, matrix, boneBase, mat = 0) {
    const base = this.count, nv = data.pos.length / 3;
    const nm = new THREE.Matrix3().getNormalMatrix(matrix);
    for (let i = 0; i < nv; i++) {
      _a.fromArray(data.pos, i * 3).applyMatrix4(matrix); _n.fromArray(data.nrm, i * 3).applyMatrix3(nm).normalize();
      this.pos.push(_a.x, _a.y, _a.z); this.nrm.push(_n.x, _n.y, _n.z); this.hasN.push(1);
      this.uv.push(data.uv ? data.uv[i * 2] : 0, data.uv ? data.uv[i * 2 + 1] : 0);
      this.col.push(data.col[i * 3], data.col[i * 3 + 1], data.col[i * 3 + 2]);
      this.mg.push(mat, data.glove[i]); this.nail.push(data.nail[i * 3], data.nail[i * 3 + 1], data.nail[i * 3 + 2]);
      for (let k = 0; k < 4; k++) { this.si.push(data.si[i * 4 + k] + boneBase); this.sw.push(data.sw[i * 4 + k]); }
    }
    for (let i = 0; i < data.idx.length; i++) this.idx.push(data.idx[i] + base);
    return base;
  }

  build() {
    const g = new THREE.BufferGeometry();
    const nv = this.count;
    g.setAttribute('position', new THREE.BufferAttribute(new Float32Array(this.pos), 3));
    g.setIndex(new THREE.BufferAttribute(nv > 65535 ? new Uint32Array(this.idx) : new Uint16Array(this.idx), 1));
    g.computeVertexNormals();
    const n = g.attributes.normal.array;
    for (let s = 0; s < this.seams.length; s += 2) {                 // smooth the closing seam of every ring
      const a = this.seams[s] * 3, b = this.seams[s + 1] * 3;
      _n.set(n[a] + n[b], n[a + 1] + n[b + 1], n[a + 2] + n[b + 2]).normalize();
      n[a] = n[b] = _n.x; n[a + 1] = n[b + 1] = _n.y; n[a + 2] = n[b + 2] = _n.z;
    }
    for (let i = 0; i < nv; i++) if (this.hasN[i]) { n[i * 3] = this.nrm[i * 3]; n[i * 3 + 1] = this.nrm[i * 3 + 1]; n[i * 3 + 2] = this.nrm[i * 3 + 2]; }
    g.setAttribute('uv', new THREE.BufferAttribute(new Float32Array(this.uv), 2));
    g.setAttribute('color', new THREE.BufferAttribute(new Float32Array(this.col), 3));
    g.setAttribute('aMG', new THREE.BufferAttribute(new Float32Array(this.mg), 2));
    g.setAttribute('aNail', new THREE.BufferAttribute(new Float32Array(this.nail), 3));
    g.setAttribute('skinIndex', new THREE.BufferAttribute(new Uint16Array(this.si), 4));
    g.setAttribute('skinWeight', new THREE.BufferAttribute(new Float32Array(this.sw), 4));
    g.computeBoundingSphere();
    return g;
  }
}

/** sRGB hex -> linear [r, g, b] (vertex colours are linear). */
export function rgb(hex, k = 1) { const c = new THREE.Color(hex); return [c.r * k, c.g * k, c.b * k]; }
