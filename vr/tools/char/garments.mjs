// Fantasy mage attire generated around a morphed body ("tailoring").
//
// Everything is derived from the body itself so each preset's clothes fit its own proportions:
//  * RobeField   horizontal cross-sections of the torso / hips / legs -> convex hulls -> radius r(theta, y) of a
//                loose robe (margin, waist cinch, flare toward the hem, soft pleats). All "tube layers" (robe, open
//                coat, tabard, mantle, cape, belt, collar) are quad grids in (theta, y) on top of this field, so
//                layers never intersect each other.
//  * sleeves     lofted along shoulder -> elbow -> wrist with the arm's own measured thickness + a bell profile.
//  * shells      trousers / boots: faces of a low-poly body proxy pushed out along the normals.
// Skin weights are transferred from the nearest body vertices (then diffused over the garment), so the cloth moves
// with exactly the bones that move the body underneath: covered skin faces are deleted instead of relying on
// offsets, and a leg can never poke through the skirt because the skirt follows the nearest leg.
// UVs are written in glTF convention (v down) into fixed panels of the per-preset cloth texture (see PANELS;
// tools/char/texpaint.js draws the matching texture).
import { PointGrid, vertexNormals } from './meshutil.mjs';
import { writeTop4 } from './rig.mjs';

export const REGION = { head: 0, neck: 1, torso: 2, hips: 3, upperarm: 4, lowerarm: 5, hand: 6, upperleg: 7, lowerleg: 8, foot: 9 };

/** Panels of the 1024 x 1024 cloth texture, in pixels [x0, y0, x1, y1]. */
export const PANELS = {
  robe: [0, 0, 1024, 512], sleeve: [0, 512, 512, 768], layer: [512, 512, 1024, 832],
  leather: [0, 768, 256, 1024], metal: [256, 768, 384, 896], accent: [384, 768, 512, 896],
  trouser: [256, 896, 512, 1024], strip: [512, 832, 1024, 896], cowl: [512, 896, 1024, 1024],
};
const TEX = 1024;
const TAU = Math.PI * 2;
const lerp = (a, b, t) => a + (b - a) * t;
const clamp01 = (t) => (t < 0 ? 0 : t > 1 ? 1 : t);
const smooth = (t) => { t = clamp01(t); return t * t * (3 - 2 * t); };
const panelUV = (p, s, t, inset = 1.5) => [(lerp(p[0] + inset, p[2] - inset, s)) / TEX, (lerp(p[1] + inset, p[3] - inset, t)) / TEX];

// ------------------------------------------------------------------------------------------------ 2D hull helpers
function convexHull(pts) {
  if (pts.length < 3) return pts.slice();
  const p = pts.slice().sort((a, b) => a[0] - b[0] || a[1] - b[1]);
  const cross = (o, a, b) => (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
  const lo = [], up = [];
  for (const q of p) { while (lo.length >= 2 && cross(lo[lo.length - 2], lo[lo.length - 1], q) <= 0) lo.pop(); lo.push(q); }
  for (let i = p.length - 1; i >= 0; i--) { const q = p[i]; while (up.length >= 2 && cross(up[up.length - 2], up[up.length - 1], q) <= 0) up.pop(); up.push(q); }
  lo.pop(); up.pop();
  return lo.concat(up);
}
/** Distance from (cx, cz) to the hull boundary along direction (dx, dz); 0 when the centre is outside / no hit. */
function hullRadius(hull, cx, cz, dx, dz) {
  let best = 0;
  for (let i = 0; i < hull.length; i++) {
    const a = hull[i], b = hull[(i + 1) % hull.length];
    const ex = b[0] - a[0], ez = b[1] - a[1];
    const den = dx * ez - dz * ex;
    if (Math.abs(den) < 1e-12) continue;
    const t = ((a[0] - cx) * ez - (a[1] - cz) * ex) / den;
    const s = ((a[0] - cx) * dz - (a[1] - cz) * dx) / den;
    if (t > 0 && s >= -1e-6 && s <= 1 + 1e-6 && t > best) best = t;
  }
  return best;
}

// ------------------------------------------------------------------------------------------------ generic grid part
/**
 * Quad grid: rows x (cols segments). pos(j, i) -> [x, y, z]; uv(j, i) -> [u, v] (glTF convention), i = 0..cols.
 * wrap: column `cols` reuses the positions of column 0 (closed tube) but has its own UVs.
 */
function gridPart(name, rows, cols, wrap, pos, uv) {
  const pc = wrap ? cols : cols + 1;
  const P = new Float32Array(rows * pc * 3), UV = new Float32Array(rows * (cols + 1) * 2);
  for (let j = 0; j < rows; j++) {
    for (let i = 0; i < pc; i++) { const p = pos(j, i); P.set(p, (j * pc + i) * 3); }
    for (let i = 0; i <= cols; i++) { const t = uv(j, i); UV.set(t, (j * (cols + 1) + i) * 2); }
  }
  const nf = (rows - 1) * cols;
  const faceSizes = new Uint8Array(nf).fill(4), faceVerts = new Uint32Array(nf * 4), faceUVs = new Uint32Array(nf * 4);
  let f = 0;
  for (let j = 0; j < rows - 1; j++) for (let i = 0; i < cols; i++) {
    const i1 = wrap ? (i + 1) % cols : i + 1;
    faceVerts.set([j * pc + i, j * pc + i1, (j + 1) * pc + i1, (j + 1) * pc + i], f * 4);
    faceUVs.set([j * (cols + 1) + i, j * (cols + 1) + i + 1, (j + 1) * (cols + 1) + i + 1, (j + 1) * (cols + 1) + i], f * 4);
    f++;
  }
  return { name, pos: P, faceSizes, faceVerts, faceUVs, uvs: UV, uvGL: true, rows, cols, pc };
}
/** Flip the winding when the faces point toward the axis instead of away from it. */
function orientOutward(part, centre) {
  const p = part.pos;
  let s = 0, o = 0;
  for (let f = 0; f < part.faceSizes.length; f++) {
    const n = part.faceSizes[f];
    const a = part.faceVerts[o] * 3, b = part.faceVerts[o + 1] * 3, c = part.faceVerts[o + 2] * 3;
    const ux = p[b] - p[a], uy = p[b + 1] - p[a + 1], uz = p[b + 2] - p[a + 2], vx = p[c] - p[a], vy = p[c + 1] - p[a + 1], vz = p[c + 2] - p[a + 2];
    const nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
    const ce = centre((p[a] + p[b] + p[c]) / 3, (p[a + 1] + p[b + 1] + p[c + 1]) / 3, (p[a + 2] + p[b + 2] + p[c + 2]) / 3);
    s += nx * ((p[a] + p[b] + p[c]) / 3 - ce[0]) + ny * ((p[a + 1] + p[b + 1] + p[c + 1]) / 3 - ce[1]) + nz * ((p[a + 2] + p[b + 2] + p[c + 2]) / 3 - ce[2]);
    o += n;
  }
  if (s < 0) flip(part);
  return part;
}
function flip(part) {
  let o = 0;
  for (let f = 0; f < part.faceSizes.length; f++) {
    const n = part.faceSizes[f];
    const v = Array.from(part.faceVerts.subarray(o, o + n)).reverse(), t = Array.from(part.faceUVs.subarray(o, o + n)).reverse();
    part.faceVerts.set(v, o); part.faceUVs.set(t, o);
    o += n;
  }
}
/** Join parts that share the cloth material into one (indices rebased). */
export function joinParts(name, parts) {
  const out = { name, uvGL: true };
  const nv = parts.reduce((s, p) => s + p.pos.length / 3, 0), nt = parts.reduce((s, p) => s + p.uvs.length / 2, 0);
  out.pos = new Float32Array(nv * 3); out.uvs = new Float32Array(nt * 2);
  out.skin = { j: new Uint8Array(nv * 4), w: new Float32Array(nv * 4) };
  out.normals = new Float32Array(nv * 3);
  const fs = [], fv = [], fu = [];
  let vo = 0, to = 0;
  for (const p of parts) {
    out.pos.set(p.pos, vo * 3); out.uvs.set(p.uvs, to * 2);
    out.skin.j.set(p.skin.j, vo * 4); out.skin.w.set(p.skin.w, vo * 4);
    out.normals.set(p.normals || vertexNormals(p), vo * 3);
    for (const s of p.faceSizes) fs.push(s);
    for (const v of p.faceVerts) fv.push(v + vo);
    for (const t of p.faceUVs) fu.push(t + to);
    vo += p.pos.length / 3; to += p.uvs.length / 2;
  }
  out.faceSizes = Uint8Array.from(fs); out.faceVerts = Uint32Array.from(fv); out.faceUVs = Uint32Array.from(fu);
  return out;
}

// ------------------------------------------------------------------------------------------------ the tailor
export class Tailor {
  /**
   * ctx: { pos (Float32Array metres, all base vertices), regions (Uint8Array), faceVerts (base quads), skin {j, w},
   *        skel { bones, index }, bodyVerts }
   */
  constructor(ctx) {
    Object.assign(this, ctx);
    this.nb = this.skel.bones.length;
    const B = (n) => this.skel.bones[this.skel.index.get(n)];
    this.B = B;
    const R = REGION, reg = this.regions;
    this.maskTrunk = (v) => reg[v] === R.torso || reg[v] === R.hips || reg[v] === R.upperleg || reg[v] === R.lowerleg || reg[v] === R.neck;
    this.maskTrunkArms = (v) => this.maskTrunk(v) || reg[v] === R.upperarm;
    this.gridTrunk = new PointGrid(this.pos, 0.04, (v) => v < this.bodyVerts && (this.maskTrunk(v) || reg[v] === R.foot));
    this.gridAll = new PointGrid(this.pos, 0.04, (v) => v < this.bodyVerts && reg[v] !== R.head);
    // landmarks
    this.yNeck = B('Neck').head[1]; this.yShoulder = B('LeftArm').head[1]; this.yHip = B('LeftUpLeg').head[1];
    this.yKnee = B('LeftLeg').head[1]; this.yAnkle = B('LeftFoot').head[1]; this.yWaist = lerp(B('Spine').head[1], B('Spine1').head[1], 0.55);
    let crotch = Infinity;
    for (let v = 0; v < this.bodyVerts; v++) if ((reg[v] === R.torso || reg[v] === R.hips) && Math.abs(this.pos[v * 3]) < 0.012) crotch = Math.min(crotch, this.pos[v * 3 + 1]);
    this.yCrotch = crotch;
    this._edges = new Map();
    this.yClav = B('LeftShoulder').head[1];
    // neckline: an ellipse around the neck (x, z), a little wider than the neck itself
    let hw = 0, zf = -Infinity, zb = Infinity;
    for (let v = 0; v < this.bodyVerts; v++) {
      if (reg[v] !== R.neck && reg[v] !== R.torso) continue;
      const x = Math.abs(this.pos[v * 3]), y = this.pos[v * 3 + 1], z = this.pos[v * 3 + 2];
      if (reg[v] === R.neck && y > this.yNeck + 0.01 && y < this.yNeck + 0.04) hw = Math.max(hw, x);
      if (x < 0.02 && y > this.yNeck - 0.04 && y < this.yNeck) zf = Math.max(zf, z);
      if (x < 0.03 && y > this.yNeck - 0.02 && y < this.yNeck + 0.02) zb = Math.min(zb, z);
    }
    if (!(hw > 0.03 && hw < 0.09)) hw = 0.06;
    if (!(zf > zb + 0.06 && zf - zb < 0.2)) { zf = 0.085; zb = -0.03; }
    this.neck = { cz: (zf + zb) / 2, a: hw + 0.03, b: (zf - zb) / 2 + 0.026 };
    /** Neckline radius from (0, neck.cz) in direction theta (0 = front). */
    this.neckRadius = (th) => { const { a, b } = this.neck; return a * b / Math.hypot(b * Math.sin(th), a * Math.cos(th)); };
    // height map (max y per 1.5 cm cell) of the upper trunk incl. the deltoids, WITHOUT the neck column: the yoke
    // of a robe lies on it
    const top = new Map(), C = 0.015;
    for (let v = 0; v < this.bodyVerts; v++) {
      if (!(reg[v] === R.torso || reg[v] === R.upperarm)) continue;
      const x = this.pos[v * 3], y = this.pos[v * 3 + 1], dz = this.pos[v * 3 + 2] - this.neck.cz;
      if (y > this.yNeck + 0.012 || y < this.yShoulder - 0.12) continue;
      if (Math.hypot(x, dz) < 0.8 * this.neckRadius(Math.atan2(x, dz))) continue;
      const k = Math.round(x / C) * 4096 + Math.round(this.pos[v * 3 + 2] / C);
      if (!(top.get(k) >= y)) top.set(k, y);
    }
    this.surfaceTop = (x, z, reach = 1) => {
      let m = -Infinity;
      const ix = Math.round(x / C), iz = Math.round(z / C);
      for (let a = -reach; a <= reach; a++) for (let b = -reach; b <= reach; b++) { const y = top.get((ix + a) * 4096 + iz + b); if (y > m) m = y; }
      return m;
    };

  }

  /** Edges (vertex pairs) of the base faces whose vertices all satisfy mask. */
  edges(key, mask) {
    let e = this._edges.get(key);
    if (e) return e;
    e = [];
    const F = this.faceVerts;
    for (let f = 0; f < F.length; f += 4) {
      if (!(mask(F[f]) && mask(F[f + 1]) && mask(F[f + 2]) && mask(F[f + 3]))) continue;
      for (let k = 0; k < 4; k++) { const a = F[f + k], b = F[f + (k + 1) % 4]; if (a < b) e.push(a, b); else e.push(b, a); }
    }
    this._edges.set(key, e);
    return e;
  }
  /** Convex hull (x, z) of the body cross-section at height y. */
  section(y, key = 'trunk', mask = this.maskTrunk) {
    const e = this.edges(key, mask), p = this.pos, pts = [];
    for (let i = 0; i < e.length; i += 2) {
      const a = e[i] * 3, b = e[i + 1] * 3, ya = p[a + 1], yb = p[b + 1];
      if ((ya - y) * (yb - y) > 0 || ya === yb) continue;
      const t = (y - ya) / (yb - ya);
      pts.push([lerp(p[a], p[b], t), lerp(p[a + 2], p[b + 2], t)]);
    }
    return convexHull(pts);
  }

  /** Skin for arbitrary points: inverse-distance blend of the k nearest body vertices in `grid`. */
  skinFor(pos, grid = this.gridTrunk, k = 4, remap = null) {
    const n = pos.length / 3, dense = new Float32Array(n * this.nb);
    for (let i = 0; i < n; i++) {
      const near = grid.nearest(pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2], k, 10);
      for (const { i: v, d } of near) {
        const w0 = 1 / (d * d + 1e-4);
        for (let q = 0; q < 4; q++) { const w = this.skin.w[v * 4 + q]; if (w) dense[i * this.nb + this.skin.j[v * 4 + q]] += w * w0; }
      }
      if (remap) remap(dense, i * this.nb, pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2]);
    }
    return dense;
  }
  /** Diffuse dense weights over the part's edges, then keep the top 4 per vertex. */
  finishSkin(part, dense, iterations = 3) {
    const n = part.pos.length / 3, nb = this.nb;
    const adj = Array.from({ length: n }, () => new Set());
    let o = 0;
    for (let f = 0; f < part.faceSizes.length; f++) {
      const s = part.faceSizes[f];
      for (let k = 0; k < s; k++) { const a = part.faceVerts[o + k], b = part.faceVerts[o + (k + 1) % s]; adj[a].add(b); adj[b].add(a); }
      o += s;
    }
    let cur = dense;
    for (let it = 0; it < iterations; it++) {
      const next = new Float32Array(cur.length);
      for (let v = 0; v < n; v++) {
        const nbv = adj[v];
        for (let b = 0; b < nb; b++) {
          let s = 0;
          for (const u of nbv) s += cur[u * nb + b];
          next[v * nb + b] = nbv.size ? 0.5 * cur[v * nb + b] + 0.5 * s / nbv.size : cur[v * nb + b];
        }
      }
      cur = next;
    }
    const j = new Uint8Array(n * 4), w = new Float32Array(n * 4), acc = new Map();
    for (let v = 0; v < n; v++) {
      acc.clear();
      for (let b = 0; b < nb; b++) { const x = cur[v * nb + b]; if (x > 0) acc.set(b, x); }
      writeTop4(acc, j, w, v * 4);
    }
    part.skin = { j, w };
    return part;
  }

  // ---------------------------------------------------------------------------------------------- robe field
  /**
   * Sample the robe surface: rings from the collar down to the hem.
   * design: { hem (m above the floor), flare (m per m below the hips), margin (m), waist (cinch 0..1), pleats (m at the hem),
   *           pleatFreq [a, b], shoulderPad }
   * cols: angular resolution; returns { ys[], cz[], r[ring][col], theta[] }.
   */
  robeField(design, cols, ringStep = 1) {
    if (this._field && this._field.key === `${cols}/${ringStep}`) return this._field;
    const d = design;
    const yHem = d.hem;
    // ring heights: the yoke (NY rings following the shoulders from the neckline outwards), then planar rings:
    // medium on the torso, sparse on the skirt
    const NY = ringStep > 2.5 ? 2 : 3;
    const yPlan0 = this.yShoulder + 0.012;
    const ys = [];
    for (let k = 0; k < NY; k++) ys.push(0);
    const push = (a, b, step) => { const n = Math.max(1, Math.round((a - b) / (step * ringStep))); for (let i = 0; i < n; i++) ys.push(lerp(a, b, i / n)); };
    const yArmpit = this.yShoulder - 0.085;
    push(yPlan0, yArmpit, 0.025);
    push(yArmpit, this.yWaist, 0.045);
    push(this.yWaist, this.yCrotch, 0.05);
    push(this.yCrotch, yHem, 0.075);
    ys.push(yHem);
    const theta = Array.from({ length: cols }, (_, i) => -Math.PI + TAU * i / cols);
    const R = [], CZ = [], Y = [], LIFT = [];
    for (let k = 0; k < NY; k++) { R.push(new Float32Array(cols)); CZ.push(0); Y.push(new Float32Array(cols)); LIFT.push(1 - k / NY); }
    let prev = null, prevY = 0;
    for (let k = NY; k < ys.length; k++) {
      const y = ys[k];
      const hull = this.section(Math.max(y, this.yAnkle + 0.02));
      let cz = 0, n = 0;
      for (const p of hull) { cz += p[1]; n++; }
      cz = n ? cz / n : 0;
      const r = new Float32Array(cols);
      // margin profile
      const tW = Math.exp(-(((y - this.yWaist) / 0.09) ** 2));
      let m = d.margin * (1 - 0.55 * d.waist * tW);
      if (y > this.yShoulder - 0.02) m = lerp(m, 0.008, smooth((y - (this.yShoulder - 0.02)) / 0.05));
      for (let i = 0; i < cols; i++) {
        const dx = Math.sin(theta[i]), dz = Math.cos(theta[i]);
        let h = hullRadius(hull, 0, cz, dx, dz);
        if (h <= 0) h = 0.05;
        r[i] = h + m;
      }
      // skirt: never narrower than the ring above + flare; soft pleats growing toward the hem
      if (y < this.yHip && prev) {
        const dy = prevY - y;
        for (let i = 0; i < cols; i++) {
          // re-express the previous ring's point around this ring's centre
          const dx = Math.sin(theta[i]), dz = Math.cos(theta[i]);
          const px = dx * prev.r[i], pz = prev.cz + dz * prev.r[i];
          const pr = Math.hypot(px, pz - cz);
          const side = 0.6 + 0.4 * Math.abs(dz);              // a little more flare front / back than at the sides
          r[i] = Math.max(r[i], pr + d.flare * dy * side);
        }
      }
      R.push(r); CZ.push(cz); Y.push(new Float32Array(cols).fill(y)); LIFT.push(0); prev = { r, cz }; prevY = y;
    }
    // smooth around and along
    for (let pass = 0; pass < 2; pass++) {
      for (let k = 0; k < ys.length; k++) {
        const r = R[k], t = Float32Array.from(r);
        for (let i = 0; i < cols; i++) r[i] = 0.5 * t[i] + 0.25 * (t[(i + 1) % cols] + t[(i + cols - 1) % cols]);
      }
      for (let i = 0; i < cols; i++) for (let k = NY + 1; k < ys.length - 1; k++) {
        if (ys[k] > this.yShoulder - 0.03) continue;           // keep the shoulder line crisp
        R[k][i] = 0.5 * R[k][i] + 0.25 * (R[k - 1][i] + R[k + 1][i]);
      }
    }
    // yoke: from the neckline (ring 0) outwards to the first planar ring, resting on the shoulders
    for (let k = 0; k < NY; k++) {
      const sk = k / NY;
      CZ[k] = lerp(this.neck.cz, CZ[NY], sk);
      for (let i = 0; i < cols; i++) {
        const th = theta[i], r0 = Math.min(this.neckRadius(th), R[NY][i] - 0.012);
        const r = lerp(r0, R[NY][i], sk), x = Math.sin(th) * r, z = CZ[k] + Math.cos(th) * r;
        R[k][i] = r;
        let st = this.surfaceTop(x, z, k ? 2 : 1);
        if (!(st > 0)) st = yPlan0;
        Y[k][i] = Math.max(st + (k ? 0.013 : 0.009), yPlan0 + (1 - sk) * 0.006);
      }
      // smooth the heights around the ring (keeps the cloth above the body: only raise)
      const t = Float32Array.from(Y[k]);
      for (let i = 0; i < cols; i++) Y[k][i] = Math.max(t[i], 0.5 * t[i] + 0.25 * (t[(i + 1) % cols] + t[(i + cols - 1) % cols]));
    }
    // each yoke ring at least as high as the next one (no folds), nominal heights for lookups by y
    for (let k = NY - 1; k >= 0; k--) {
      let m = 0;
      for (let i = 0; i < cols; i++) { Y[k][i] = Math.max(Y[k][i], Y[k + 1][i] + 0.004); m += Y[k][i]; }
      ys[k] = Math.max(m / cols, ys[k + 1] + 0.004);
    }
    this._field = { key: `${cols}/${ringStep}`, ys, cz: CZ, r: R, Y, lift: LIFT, ny: NY, theta, cols, design: d };
    return this._field;
  }
  /** Pleat displacement (m) at angle theta and height y. */
  pleat(d, theta, y) {
    if (y > this.yHip) return 0;
    const t = smooth((this.yHip - y) / Math.max(0.05, this.yHip - d.hem));
    const [fa, fb] = d.pleatFreq || [7, 12];
    return d.pleats * t * (0.6 * Math.sin(fa * theta + 0.6) + 0.4 * Math.sin(fb * theta + 2.1));
  }
  /** Point of the robe field (+ extra offset) at ring k / column i. */
  fieldPoint(F, k, i, extra = 0) {
    const th = F.theta[i % F.cols], y = F.Y[k][i % F.cols];
    const r = F.r[k][i % F.cols] + extra * (1 - 0.6 * F.lift[k]) + this.pleat(F.design, th, y);
    return [Math.sin(th) * r, y + extra * F.lift[k], F.cz[k] + Math.cos(th) * r];
  }
  /** Interpolated field radius / centre at an arbitrary height (for layers with their own ring heights). */
  fieldAt(F, y, i) {
    const ys = F.ys;
    let k = 0;
    while (k < ys.length - 2 && ys[k + 1] > y) k++;
    const t = clamp01((ys[k] - y) / Math.max(1e-6, ys[k] - ys[k + 1]));
    const th = F.theta[i % F.cols];
    const c = i % F.cols;
    const r = lerp(F.r[k][c], F.r[k + 1][c], t) + this.pleat(F.design, th, y);
    // actual height: yoke rings are not planar; above the neckline the surface continues straight up
    const ya = lerp(F.Y[k][c], F.Y[k + 1][c], t) + Math.max(0, y - ys[0]);
    return { r, cz: lerp(F.cz[k], F.cz[k + 1], t), th, y: ya, lift: lerp(F.lift[k], F.lift[k + 1], t) };
  }

  /** The robe itself (closed tube, collar to hem) with a turned-in hem. */
  robe(design, cols, ringStep = 1) {
    const F = this.robeField(design, cols, ringStep), rows = F.ys.length;
    const yTop = F.ys[0], yHem = F.ys[rows - 1];
    const part = gridPart('robe', rows + 1, cols, true,
      (j, i) => {
        if (j < rows) return this.fieldPoint(F, j, i);
        const p = this.fieldPoint(F, rows - 1, i, -0.012); p[1] += 0.02; return p;      // hem lining (inside)
      },
      (j, i) => panelUV(PANELS.robe, i / cols, j < rows ? (yTop - F.ys[j]) / (yTop - yHem) : 0.985));
    orientOutward(part, (x, y, z) => [0, y, 0.02]);
    const dense = this.skinFor(part.pos, this.gridTrunk, 4);
    return this.finishSkin(part, dense, 3);
  }

  /**
   * A layer over the robe: same field + extra margin, angular range [a0, a1] (radians, 0 = front, +-PI = back),
   * height range [yTop, yBottom]. opts: { extra, rows, panel, uvRange [u0, u1], gap (front opening half-angle), flare, name,
   *   skinGrid, edgeDrop(theta) -> metres added to the bottom edge, arms (include the upper arms in the hull) }
   */
  layer(design, cols, opts) {
    const F = this.robeField(design, cols);
    const o = { extra: 0.012, rows: 8, panel: PANELS.layer, a0: -Math.PI, a1: Math.PI, flare: 0, name: 'layer', ...opts };
    const full = o.a1 - o.a0 >= TAU - 1e-6;
    const i0 = Math.round((o.a0 + Math.PI) / TAU * cols), i1 = Math.round((o.a1 + Math.PI) / TAU * cols), n = i1 - i0;
    const armHull = o.arms ? (y) => this.section(y, 'trunkArms', this.maskTrunkArms) : null;
    const part = gridPart(o.name, o.rows, n, full, (j, c) => {
      const i = (i0 + c + cols * 4) % cols, t = j / (o.rows - 1);
      const drop = o.edgeDrop ? o.edgeDrop(F.theta[i]) : 0;
      const y = lerp(o.yTop, o.yBottom - drop, t);
      const f = this.fieldAt(F, y, i);
      let r = f.r + o.extra * (1 - 0.6 * f.lift) + o.flare * t;
      if (armHull && y < this.yShoulder + 0.03) {
        const h = hullRadius(armHull(y), 0, f.cz, Math.sin(f.th), Math.cos(f.th));
        r = Math.max(r, lerp(r, h + o.extra, smooth((this.yShoulder + 0.03 - y) / 0.04)));
      }
      return [Math.sin(f.th) * r, f.y + o.extra * f.lift, f.cz + Math.cos(f.th) * r];
    }, (j, c) => panelUV(o.panel, lerp(o.uvRange ? o.uvRange[0] : 0, o.uvRange ? o.uvRange[1] : 1, c / n), j / (o.rows - 1)));
    orientOutward(part, (x, y, z) => [0, y, 0.02]);
    const dense = this.skinFor(part.pos, o.arms ? this.gridAll : this.gridTrunk, 4, o.remap);
    return this.finishSkin(part, dense, 3);
  }

  // ---------------------------------------------------------------------------------------------- sleeves
  /**
   * Sleeve for one arm. style: { cuff (extra radius at the wrist, m), upper (extra radius at the shoulder), drop (how far the
   * cuff hangs below the arm, m), length (0..1 of the arm, 1 = wrist) }.
   */
  sleeve(sideName, style, cols, rings) {
    const S = this.B(`${sideName}Arm`).head, E = this.B(`${sideName}ForeArm`).head, W = this.B(`${sideName}Hand`).head;
    const sgn = sideName === 'Left' ? 1 : -1;
    const reg = this.regions, p = this.pos;
    // arm thickness along the chain: max distance of arm vertices from the bone segments
    const armVerts = [];
    for (let v = 0; v < this.bodyVerts; v++) if ((reg[v] === REGION.upperarm || reg[v] === REGION.lowerarm) && p[v * 3] * sgn > 0) armVerts.push(v);
    const L1 = Math.hypot(E[0] - S[0], E[1] - S[1], E[2] - S[2]), L2 = Math.hypot(W[0] - E[0], W[1] - E[1], W[2] - E[2]), L = L1 + L2;
    const at = (s) => { const d = s * L; return d <= L1 ? [lerp(S[0], E[0], d / L1), lerp(S[1], E[1], d / L1), lerp(S[2], E[2], d / L1)] : [lerp(E[0], W[0], (d - L1) / L2), lerp(E[1], W[1], (d - L1) / L2), lerp(E[2], W[2], (d - L1) / L2)]; };
    const dirAt = (s) => {
      const a = [(E[0] - S[0]) / L1, (E[1] - S[1]) / L1, (E[2] - S[2]) / L1], b = [(W[0] - E[0]) / L2, (W[1] - E[1]) / L2, (W[2] - E[2]) / L2];
      const t = smooth((s * L - L1 + 0.05) / 0.1);
      const d = [lerp(a[0], b[0], t), lerp(a[1], b[1], t), lerp(a[2], b[2], t)], l = Math.hypot(...d);
      return d.map((x) => x / l);
    };
    const thick = (s) => {
      const c = at(s), d = dirAt(s);
      let r = 0.03;
      for (const v of armVerts) {
        const x = p[v * 3] - c[0], y = p[v * 3 + 1] - c[1], z = p[v * 3 + 2] - c[2];
        const al = x * d[0] + y * d[1] + z * d[2];
        if (Math.abs(al) > 0.03) continue;
        r = Math.max(r, Math.hypot(x - al * d[0], y - al * d[1], z - al * d[2]));
      }
      return r;
    };
    const d0 = -0.03, s0 = d0 / L, s1 = style.length ?? 0.97;
    const rows = rings + 2;                                   // + cuff lining ring + inner ring
    const frames = [];
    const rHole = Math.min(0.082, Math.max(0.058, thick(0.02))) + 0.008;
    const cHole = [S[0] - sgn * 0.034, S[1] - 0.02, S[2]];
    const wArm = (dd) => smooth((dd - d0) / 0.125);          // 0 = armhole (fixed to the chest) .. 1 = arm tube
    for (let j = 0; j < rings; j++) {
      const t = j / (rings - 1), s = lerp(s0, s1, t), dd = s * L, wa = wArm(dd);
      const ca = at(Math.max(0, s)), da = dirAt(Math.max(0, s));
      const c = [lerp(cHole[0], ca[0], wa), lerp(cHole[1], ca[1], wa), lerp(cHole[2], ca[2], wa)];
      let d = [lerp(sgn, da[0], wa), lerp(-0.12, da[1], wa), lerp(0, da[2], wa)];
      const dl = Math.hypot(...d); d = d.map((x) => x / dl);
      // frame: u = "down" (gravity projected), v = d x u
      let u = [0, -1, 0];
      const k = u[0] * d[0] + u[1] * d[1] + u[2] * d[2];
      u = [u[0] - k * d[0], u[1] - k * d[1], u[2] - k * d[2]];
      const ul = Math.hypot(...u); u = u.map((x) => x / ul);
      const v = [d[1] * u[2] - d[2] * u[1], d[2] * u[0] - d[0] * u[2], d[0] * u[1] - d[1] * u[0]];
      const bell = Math.pow(clamp01((t - 0.25) / 0.75), 1.6);
      const tube = Math.min(thick(clamp01(s)), 0.07) + lerp(style.upper, 0.012, smooth(t * 2.2));
      const base = lerp(rHole + style.upper * 0.3, tube, wa);
      const ru = base + style.cuff * bell * 0.85, rv = base * lerp(0.94, 1, wa) + style.cuff * bell * 1.2;     // wider front-to-back: hangs flat against the body
      const drop = style.drop * bell;
      frames.push({ c: [c[0] + u[0] * drop, c[1] + u[1] * drop, c[2] + u[2] * drop], u, v, ru, rv, t });
    }
    const ring = (f, a, shrink = 0, back = 0, dAxis = null) => {
      const cu = Math.cos(a), sv = Math.sin(a);
      const fold = 1 + 0.045 * f.t * Math.sin(5 * a + 1.7 + sgn) * Math.min(1, style.cuff / 0.03);
      const ru = (f.ru - shrink) * fold, rv = (f.rv - shrink) * fold;
      const q = [f.c[0] + f.u[0] * cu * ru + f.v[0] * sv * rv, f.c[1] + f.u[1] * cu * ru + f.v[1] * sv * rv, f.c[2] + f.u[2] * cu * ru + f.v[2] * sv * rv];
      if (back && dAxis) { q[0] -= dAxis[0] * back; q[1] -= dAxis[1] * back; q[2] -= dAxis[2] * back; }
      return q;
    };
    const dEnd = dirAt(s1);
    const part = gridPart(`sleeve${sideName}`, rows, cols, true, (j, i) => {
      const a = TAU * i / cols;
      if (j < rings) return ring(frames[j], a);
      const f = frames[rings - 1];
      return j === rings ? ring(f, a, 0.006, 0.004, dEnd) : ring(f, a, 0.012, 0.05, dEnd);    // lining turned inside
    }, (j, i) => panelUV(PANELS.sleeve, sgn > 0 ? i / cols : 1 - i / cols, j < rings ? 0.02 + 0.9 * j / (rings - 1) : (j === rings ? 0.94 : 0.985)));
    orientOutward(part, (x, y, z) => at(clamp01(((x - S[0]) * (W[0] - S[0]) + (y - S[1]) * (W[1] - S[1]) + (z - S[2]) * (W[2] - S[2])) / (L * L))));
    // weights: by position along the arm (shoulder -> arm -> forearm), independent of the body transfer
    const iSh = this.skel.index.get(`${sideName}Shoulder`), iArm = this.skel.index.get(`${sideName}Arm`), iFore = this.skel.index.get(`${sideName}ForeArm`), iSp = this.skel.index.get('Spine2');
    const n = part.pos.length / 3, dense = new Float32Array(n * this.nb);
    for (let j = 0; j < rows; j++) {
      const t = j < rings ? j / (rings - 1) : 1, d = lerp(s0, s1, t) * L;
      const wFore = smooth((d - L1 + 0.045) / 0.09);
      const wTop = 1 - wArm(d);                                  // armhole: follows the clavicle / chest
      for (let i = 0; i < cols; i++) {
        const o = (j * cols + i) * this.nb;
        dense[o + iFore] = wFore; dense[o + iArm] = (1 - wFore) * (1 - wTop); dense[o + iSh] = (1 - wFore) * wTop * 0.55; dense[o + iSp] = (1 - wFore) * wTop * 0.45;
      }
    }
    return this.finishSkin(part, dense, 1);
  }

  // ---------------------------------------------------------------------------------------------- body-derived shells
  /**
   * Garment made of the faces of a (low-poly) body proxy pushed out along the normals: trousers, boots.
   * proxy: part { pos, faceSizes, faceVerts, skin, region Uint8Array per vertex }; keep(faceRegionList, centroid) -> bool;
   * offset(vertexIndex, y) -> metres; uv(x, y, z, nx, nz) -> [s, t] in the panel.
   */
  shell(name, proxy, keep, offset, panel, uvOf) {
    const normals = vertexNormals(proxy), np = proxy.pos.length / 3;
    const P = new Float32Array(np * 3);
    for (let v = 0; v < np; v++) {
      const o = offset(v, proxy.pos[v * 3 + 1]);
      P[v * 3] = proxy.pos[v * 3] + normals[v * 3] * o; P[v * 3 + 1] = Math.max(0.002, proxy.pos[v * 3 + 1] + normals[v * 3 + 1] * o); P[v * 3 + 2] = proxy.pos[v * 3 + 2] + normals[v * 3 + 2] * o;
    }
    const sizes = [], verts = [], fuv = [], uvs = [];
    let o = 0;
    for (let f = 0; f < proxy.faceSizes.length; f++) {
      const s = proxy.faceSizes[f], c = Array.from(proxy.faceVerts.subarray(o, o + s));
      o += s;
      const cen = [0, 0, 0];
      for (const v of c) { cen[0] += P[v * 3] / s; cen[1] += P[v * 3 + 1] / s; cen[2] += P[v * 3 + 2] / s; }
      if (!keep(c.map((v) => proxy.region[v]), cen, c)) continue;
      let nx = 0, nz = 0;
      for (const v of c) { nx += normals[v * 3]; nz += normals[v * 3 + 2]; }
      sizes.push(s);
      for (const v of c) { verts.push(v); fuv.push(uvs.length / 2); const t = uvOf(P[v * 3], P[v * 3 + 1], P[v * 3 + 2], nx, nz); const q = panelUV(panel, clamp01(t[0]), clamp01(t[1]), 3); uvs.push(q[0], q[1]); }
    }
    return { name, pos: P, faceSizes: Uint8Array.from(sizes), faceVerts: Uint32Array.from(verts), faceUVs: Uint32Array.from(fuv), uvs: Float32Array.from(uvs), uvGL: true, skin: proxy.skin, normals };
  }

  /** Small box (buckle, clasp, gem) centred at c with half sizes h along axes ax (3 unit vectors), rigid on one bone set. */
  box(name, c, ax, h, panel, like) {
    const P = [], sizes = [], verts = [], fuv = [], uvs = [];
    for (let k = 0; k < 8; k++) {
      const s = [(k & 1) ? 1 : -1, (k & 2) ? 1 : -1, (k & 4) ? 1 : -1];
      P.push(c[0] + ax[0][0] * h[0] * s[0] + ax[1][0] * h[1] * s[1] + ax[2][0] * h[2] * s[2], c[1] + ax[0][1] * h[0] * s[0] + ax[1][1] * h[1] * s[1] + ax[2][1] * h[2] * s[2], c[2] + ax[0][2] * h[0] * s[0] + ax[1][2] * h[1] * s[1] + ax[2][2] * h[2] * s[2]);
    }
    const Q = [[0, 1, 3, 2], [4, 6, 7, 5], [0, 4, 5, 1], [2, 3, 7, 6], [0, 2, 6, 4], [1, 5, 7, 3]];
    for (const q of Q) {
      sizes.push(4);
      const st = [[0, 0], [1, 0], [1, 1], [0, 1]];
      q.forEach((v, i) => { verts.push(v); fuv.push(uvs.length / 2); const t = panelUV(panel, st[i][0], st[i][1], 4); uvs.push(t[0], t[1]); });
    }
    const part = { name, pos: Float32Array.from(P), faceSizes: Uint8Array.from(sizes), faceVerts: Uint32Array.from(verts), faceUVs: Uint32Array.from(fuv), uvs: Float32Array.from(uvs), uvGL: true };
    orientOutward(part, () => c);
    // flat-shaded look: per-face normals are not needed for such small parts; reuse smooth normals
    const dense = this.skinFor(Float32Array.from([...c, ...c, ...c, ...c, ...c, ...c, ...c, ...c]), like || this.gridTrunk, 3);
    return this.finishSkin(part, dense, 0);
  }
}

// ------------------------------------------------------------------------------------------------ outfit assembly
/**
 * Build the cloth parts of one outfit. design (see tools/char/cast.mjs) = {
 *   robe: { hem, flare, margin, waist, pleats, pleatFreq }, sleeves: { cuff, upper, drop, length },
 *   coat: { gap (rad), yBottom, extra } | null, tabard: { width (rad), yBottom } | null, mantle: { yBottom, zig } | null,
 *   cape: { width (rad), yBottom } | null, collar: 'band' | 'cowl' | 'high', belt: 'leather' | 'sash' | null }
 * detail: { cols, ringStep, sleeveCols, sleeveRings, proxy (fitted low-poly body part with .region) }.
 * Returns { parts: [...], hide(vertex) -> bool (base skin vertices covered by cloth) }.
 */
export function tailorOutfit(ctx, design, detail) {
  const T = new Tailor(ctx);
  const d = design.robe, cols = detail.cols;
  const parts = [];
  parts.push(T.robe(d, cols, detail.ringStep));
  for (const side of ['Left', 'Right']) parts.push(T.sleeve(side, design.sleeves, detail.sleeveCols, detail.sleeveRings));
  const yTop = T.robeField(d, cols).ys[0];
  // --- collar
  if (design.collar === 'band' || design.collar === 'high') {
    const h = design.collar === 'high' ? 0.055 : 0.03;
    parts.push(T.layer(d, cols, { name: 'collar', yTop: yTop + h, yBottom: yTop - 0.012, rows: 3, extra: 0.004, flare: -0.004, panel: PANELS.strip, uvRange: [0, 1],
      remap: null }));
  } else if (design.collar === 'cowl') {
    // rolled cowl (a hood worn down): a thick roll resting on the shoulders around the neckline, fuller at the back
    const rows = detail.cols >= 24 ? 7 : 4;
    const F = T.robeField(d, cols);
    const part = gridPart('cowl', rows, cols, true, (j, i) => {
      const a = lerp(-2.2, 3.3, j / (rows - 1)), th = F.theta[i];      // around the roll: 0 = outward, PI/2 = up
      const back = 0.5 - 0.5 * Math.cos(th);                             // 0 front .. 1 back
      const f = T.fieldAt(F, yTop, i);
      const tube = 0.019 + 0.017 * back;
      const rc = f.r + 0.012 + tube * 0.5, yc = f.y + tube * 0.75 + 0.002;
      const r = rc + Math.cos(a) * tube * 1.25, y = yc + Math.sin(a) * tube;
      return [Math.sin(th) * r, y, f.cz + Math.cos(th) * r - 0.014 * back];
    }, (j, i) => panelUV(PANELS.cowl, i / cols, j / (rows - 1)));
    orientOutward(part, (x, y, z) => { const l = Math.hypot(x, z) || 1, rr = T.neckRadius(Math.atan2(x, z)) + 0.03; return [x / l * rr, y, z / l * rr]; });
    parts.push(T.finishSkin(part, T.skinFor(part.pos, T.gridTrunk, 4), 2));
  }
  // --- mantle (short shoulder cape over the arms)
  if (design.mantle) {
    const m = design.mantle;
    parts.push(T.layer(d, cols, { name: 'mantle', yTop: yTop - 0.004, yBottom: m.yBottom ?? (T.yShoulder - 0.11), rows: detail.cols >= 24 ? 6 : 4, extra: 0.014, flare: 0.006,
      panel: PANELS.layer, uvRange: [0, 1], edgeDrop: m.zig ? (th) => 0.035 * Math.abs(Math.sin(th * m.zig)) : null }));
  }
  // --- open coat over the robe
  if (design.coat) {
    const c = design.coat;
    parts.push(T.layer(d, cols, { name: 'coat', yTop: yTop - 0.02, yBottom: c.yBottom, rows: detail.cols >= 24 ? 12 : 6, extra: c.extra ?? 0.014, flare: 0.01,
      a0: c.gap, a1: TAU - c.gap, panel: PANELS.layer, uvRange: [0, 1] }));
  }
  // --- tabard: front and back panels
  if (design.tabard) {
    const t = design.tabard;
    for (const [a0, a1, nm] of [[-t.width, t.width, 'tabardF'], [Math.PI - t.width, Math.PI + t.width, 'tabardB']]) {
      parts.push(T.layer(d, cols, { name: nm, yTop: yTop - 0.015, yBottom: t.yBottom, rows: detail.cols >= 24 ? 11 : 5, extra: 0.013, a0, a1, panel: PANELS.layer,
        uvRange: nm === 'tabardF' ? [0.05, 0.45] : [0.55, 0.95] }));
    }
  }
  // --- cape on the back
  if (design.cape) {
    const c = design.cape;
    parts.push(T.layer(d, cols, { name: 'cape', yTop: yTop - 0.01, yBottom: c.yBottom, rows: detail.cols >= 24 ? 12 : 6, extra: 0.03, flare: 0.05, a0: Math.PI - c.width, a1: Math.PI + c.width,
      panel: PANELS.layer, uvRange: [0, 1], arms: true }));
  }
  // --- belt / sash
  if (design.belt) {
    const sash = design.belt === 'sash', h = sash ? 0.085 : 0.05;
    parts.push(T.layer(d, cols, { name: 'belt', yTop: T.yWaist + h / 2, yBottom: T.yWaist - h / 2, rows: 4, extra: (design.coat ? 0.02 : 0.008) + (design.tabard ? 0.008 : 0), panel: sash ? PANELS.accent : PANELS.strip, uvRange: [0, sash ? 1 : 1] }));
    const F = T.robeField(d, cols), i0 = Math.round(cols / 2), f = T.fieldAt(F, T.yWaist, i0);
    const ext = (design.coat ? 0.02 : 0.008) + (design.tabard ? 0.008 : 0);
    if (!sash && detail.cols >= 24) {
      parts.push(T.box('buckle', [0, T.yWaist, f.cz + f.r + ext + 0.004], [[1, 0, 0], [0, 1, 0], [0, 0, 1]], [0.026, 0.032, 0.006], PANELS.metal));
    } else if (sash && detail.cols >= 24) {
      // knot + two hanging tails at the front-left
      const th = 0.55, ik = Math.round((th + Math.PI) / TAU * cols), fk = T.fieldAt(F, T.yWaist, ik);
      const kx = Math.sin(fk.th) * (fk.r + ext + 0.012), kz = fk.cz + Math.cos(fk.th) * (fk.r + ext + 0.012);
      parts.push(T.box('knot', [kx, T.yWaist - 0.005, kz], [[Math.cos(th), 0, -Math.sin(th)], [0, 1, 0], [Math.sin(th), 0, Math.cos(th)]], [0.03, 0.035, 0.016], PANELS.accent));
      for (const [k, len] of [[0, 0.42], [1, 0.33]]) {
        const rows = 6, tail = gridPart(`tail${k}`, rows, 1, false, (j, c) => {
          const t = j / (rows - 1), y = T.yWaist - 0.02 - len * t, a = th + (k ? 0.16 : -0.06) + (c ? 0.12 : -0.0) + 0.02 * Math.sin(t * 5 + k);
          const ia = ((a + Math.PI) / TAU * cols);
          const fa = T.fieldAt(F, y, Math.round(ia)), r = fa.r + ext + 0.006 + 0.01 * t;
          return [Math.sin(a) * r, y, fa.cz + Math.cos(a) * r];
        }, (j, c) => panelUV(PANELS.accent, c ? 0.9 : 0.1, j / (rows - 1)));
        orientOutward(tail, (x, y, z) => [0, y, 0.02]);
        parts.push(T.finishSkin(tail, T.skinFor(tail.pos, T.gridTrunk, 4), 1));
      }
    }
  }
  // --- trousers + boots from the low-poly body proxy
  // (the lowest LOD passes proxyShortOnly: under a long robe the legs are not modelled at all)
  const px = detail.proxy && (!detail.proxyShortOnly || d.hem > T.yAnkle + 0.12) ? detail.proxy : null;
  if (px) {
    const R = REGION, bootTop = Math.min(T.yKnee - 0.05, design.bootTop ?? 0.4);
    const legRegion = (r) => r === R.upperleg || r === R.lowerleg || r === R.foot || r === R.hips;
    const boxUV = (span, y0, y1) => (x, y, z, nx, nz) => [(Math.abs(nz) >= Math.abs(nx) ? x : z) / span + 0.5, 1 - (y - y0) / (y1 - y0)];
    // boots: everything below bootTop
    parts.push(T.shell('boots', px, (regs, cen) => regs.every((r) => r === R.foot || r === R.lowerleg) && cen[1] < bootTop + 0.03,
      (v, y) => (y < 0.03 ? 0.004 : 0.009), PANELS.leather, boxUV(0.62, 0, bootTop + 0.06)));
    if (d.hem > T.yAnkle + 0.12) {
      // trousers visible below a shorter robe
      // (only up to a hand above the hem: higher up they would poke through the robe at the hips)
      const trTop = Math.min(T.yHip + 0.02, d.hem + (detail.proxyShortOnly ? 0.03 : 0.16));
      parts.push(T.shell('trousers', px, (regs, cen) => regs.every(legRegion) && cen[1] > bootTop - 0.04 && cen[1] < trTop,
        () => 0.007, PANELS.trouser, boxUV(0.7, bootTop - 0.06, T.yHip + 0.05)));
    }
  }
  // --- which skin is covered: everything except head, neck, hands, forearms and the skin inside the neckline
  const hide = (r, x, y, z) => {
    if (r === REGION.head || r === REGION.neck || r === REGION.hand || r === REGION.lowerarm) return false;
    if (r === REGION.torso) {
      const dz = z - T.neck.cz, rr = Math.hypot(x, dz);
      return !(rr < T.neckRadius(Math.atan2(x, dz)) + 0.004 && y > T.yClav - 0.05);
    }
    return true;
  };
  return { parts, hide, tailor: T };
}
