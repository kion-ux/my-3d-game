// Baked ground shading for the terrain and the grass: contact / ambient occlusion and soft sun shadows of every
// static destructible piece (houses, trees, rocks, props, settled rubble), rasterised on the CPU into one
// 256 x 256 RG8 texture over the terrain's live window (classic: the 128 m map, 0.5 m texels): R = sun visibility,
// G = ambient occlusion (255 = open). The window (x0, z0, span) is per instance; SHARED.uShadeO carries it.
// GPU cost: one texture fetch in the terrain fragment shader and the grass vertex shader, nothing else.
//
// Model
//  - sun: every piece's convex outline is projected along the sun direction onto the ground plane at its foot;
//    the projected 2D hull is drawn with a penumbra that widens with the distance from the caster (foliage casts
//    a softer, slightly translucent shadow) and fades along its length (sky fill). The sun elevation used for the
//    projection is clamped to >= 30 deg: only the ground receives these shadows, so a setting sun must not drop the
//    whole plaza into the shadow of the houses while the props standing on it stay sunlit.
//  - ambient: footprints of ground-standing pieces build "columns" (pieces resting on a column extend it upwards,
//    so a wall made of stacked blocks counts at its full height); occupancy and height-weighted occupancy are box
//    blurred (1 m and 2.5 m reach) into soft contact darkening that grows with the height of what stands there.
//    Raised pieces (tree crowns, roofs, awnings) add an overhead term under and around their outline.
// Sync
//  - full synchronous bake on 'world:built' / 'world:reset' (the world was just rebuilt anyway);
//  - every few frames a scan finds pieces that stopped being static (collapse, cut, removed, picked up) or became
//    static (settled rubble, sandbox spawns, rebuildNear) and re-bakes only the touched area, a band of rows per
//    frame under a time budget; terrain height edits re-bake their area too;
//  - a new sun direction (sky mood) re-bakes the sun channel while SHARED.uShadeK fades the shadows out and back in.
import * as THREE from 'three';
import { SHARED } from './skyShared.js';

const S = 256;                    // texels per side
const BAND = 16;                  // texel rows per work unit
const SUN_BAND = 4;               // texel rows per work unit of a sun-only re-bake
const MRG = 6;                    // raster margin (texels) around a band: reach of the large AO blur
const RS = 2, RL = 5;             // box blur radii (texels): contact, height-weighted
const SCAN_EVERY = 6;             // frames between piece scans
const BUDGET_MS = 1.0;            // per-frame time budget of incremental re-bakes
const MIN_ELEV = 30 * Math.PI / 180;   // shadows <= 1.7 x the caster height (only the ground receives them)
const COS_REBAKE = Math.cos(0.6 * Math.PI / 180);
const COS_FADE0 = Math.cos(7 * Math.PI / 180), COS_FADE1 = Math.cos(2 * Math.PI / 180);
const MAXP = 64;                  // max outline points per piece

// scratch (module level: no per-frame allocation)
const _pts = new Float64Array(MAXP * 3);
const _xy = new Float64Array(MAXP * 2);
const _hull = new Float64Array(MAXP * 2 + 4);
const _idx = new Int32Array(MAXP);
const _gather = [];
const W = S + 2 * MRG;
const _sumA = new Float32Array(W * W), _sumB = new Float32Array(W * W);

const smooth = (a, b, x) => { const t = Math.min(1, Math.max(0, (x - a) / (b - a))); return t * t * (3 - 2 * t); };

/** World-space outline points of a piece into _pts (box corners or hull vertices); returns the count. */
function piecePoints(p) {
  const q = p.quaternion, P = p.position, qx = q.x, qy = q.y, qz = q.z, qw = q.w;
  let n = 0;
  const put = (x, y, z) => {
    const tx = 2 * (qy * z - qz * y), ty = 2 * (qz * x - qx * z), tz = 2 * (qx * y - qy * x);
    _pts[n * 3] = x + qw * tx + (qy * tz - qz * ty) + P.x;
    _pts[n * 3 + 1] = y + qw * ty + (qz * tx - qx * tz) + P.y;
    _pts[n * 3 + 2] = z + qw * tz + (qx * ty - qy * tx) + P.z;
    n++;
  };
  if (p.shapeKind === 'hull' && p.shape && p.shape.pts) {
    const s = p.shape, pts = s.pts, m = Math.min(s.n, MAXP);
    for (let i = 0; i < m; i++) put(pts[i * 3], pts[i * 3 + 1], pts[i * 3 + 2]);
  } else if (p.size) {
    const hx = p.size.x / 2, hy = p.size.y / 2, hz = p.size.z / 2;
    for (let i = 0; i < 8; i++) put(i & 1 ? hx : -hx, i & 2 ? hy : -hy, i & 4 ? hz : -hz);
  }
  return n;
}

/** 2D convex hull (monotone chain) of m points in _xy into _hull (CCW in x/z); returns the vertex count. */
function hull2(m) {
  for (let i = 0; i < m; i++) _idx[i] = i;
  const idx = _idx.subarray(0, m);
  idx.sort((a, b) => (_xy[a * 2] - _xy[b * 2]) || (_xy[a * 2 + 1] - _xy[b * 2 + 1]));
  const H = _hull;
  let k = 0;
  const cross = (o, a, b) => (H[a * 2] - H[o * 2]) * (_xy[b * 2 + 1] - H[o * 2 + 1]) - (H[a * 2 + 1] - H[o * 2 + 1]) * (_xy[b * 2] - H[o * 2]);
  for (let j = 0; j < m; j++) {
    const i = idx[j];
    while (k >= 2 && cross(k - 2, k - 1, i) <= 1e-9) k--;
    H[k * 2] = _xy[i * 2]; H[k * 2 + 1] = _xy[i * 2 + 1]; k++;
  }
  for (let j = m - 2, lo = k + 1; j >= 0; j--) {
    const i = idx[j];
    while (k >= lo && cross(k - 2, k - 1, i) <= 1e-9) k--;
    H[k * 2] = _xy[i * 2]; H[k * 2 + 1] = _xy[i * 2 + 1]; k++;
  }
  return Math.max(0, k - 1);           // last point repeats the first
}

/**
 * Edge functions of the hull in _hull (k vertices) into a new Float32Array [nx, nz, c] per edge:
 * d = nx * x + nz * z - c is the outward distance from that edge; max over edges ~ signed distance (<= 0 inside).
 * Degenerate hulls (a thin piece seen edge-on) are inflated to a 0.05 m sliver. Returns { e, n, area, x0.. }.
 */
function edges(k, out) {
  let area = 0, x0 = Infinity, z0 = Infinity, x1 = -Infinity, z1 = -Infinity, cx = 0, cz = 0;
  for (let i = 0; i < k; i++) {
    const ax = _hull[i * 2], az = _hull[i * 2 + 1], j = (i + 1) % k, bx = _hull[j * 2], bz = _hull[j * 2 + 1];
    area += ax * bz - bx * az;
    if (ax < x0) x0 = ax; if (ax > x1) x1 = ax; if (az < z0) z0 = az; if (az > z1) z1 = az;
    cx += ax; cz += az;
  }
  area *= 0.5;
  cx /= Math.max(1, k); cz /= Math.max(1, k);
  const e = out && out.length >= k * 3 ? out : new Float32Array(Math.max(k, 3) * 3);
  let n = 0;
  if (k >= 3 && area > 1e-4) {
    const sg = area > 0 ? 1 : -1;
    for (let i = 0; i < k; i++) {
      const ax = _hull[i * 2], az = _hull[i * 2 + 1], j = (i + 1) % k;
      let nx = (_hull[j * 2 + 1] - az) * sg, nz = -(_hull[j * 2] - ax) * sg;
      const l = Math.hypot(nx, nz);
      if (l < 1e-6) continue;
      nx /= l; nz /= l;
      e[n * 3] = nx; e[n * 3 + 1] = nz; e[n * 3 + 2] = nx * ax + nz * az; n++;
    }
  }
  return { e, n, area: Math.abs(area), x0, z0, x1, z1, cx, cz };
}

export class TerrainShade {
  constructor(game, terrain) {
    this.game = game;
    this.terrain = terrain;
    this.size = S;
    // shaded window (world m): the terrain's live window; tx = texel size (classic 0.5 m)
    this.x0 = terrain.ox; this.z0 = terrain.oz; this.span = terrain.size; this.tx = this.span / S;
    SHARED.uShadeO.value.set(this.x0, this.z0, this.span);
    this.data = new Uint8Array(S * S * 2).fill(255);
    this.tex = new THREE.DataTexture(this.data, S, S, THREE.RGFormat, THREE.UnsignedByteType);
    this.tex.magFilter = this.tex.minFilter = THREE.LinearFilter;
    this.tex.wrapS = this.tex.wrapT = THREE.ClampToEdgeWrapping;
    this.tex.generateMipmaps = false;
    this.tex.flipY = false;
    this.tex.needsUpdate = true;
    SHARED.uShadeTex.value = this.tex;
    // working planes over the band + margin (indexed like the full map; only the touched area is used)
    this.colTop = new Float32Array(S * S);  // column top above the ground (m)
    this.occ = new Float32Array(S * S);     // footprint coverage of ground-standing pieces
    this.occH = new Float32Array(S * S);    // ... weighted by column height
    this.over = new Float32Array(S * S);    // overhead sky visibility (crowns, roofs)
    this.sun = new Float32Array(S * S);     // sun visibility
    this.records = [];
    this.map = new Map();                   // piece -> record
    this.L = new THREE.Vector3(-0.5, 0.25, -0.8).normalize();   // sun direction the shadows are drawn for
    this.Lp = new THREE.Vector3();          // ... with the clamped elevation (projection)
    this.baked = new THREE.Vector3(0, 1, 0); // sun direction of the shadows currently in the texture
    this.sunSeq = 1;
    this.queue = [];                        // pending bands [z0, z1, x0, x1] (texels, inclusive)
    this.fullLeft = 0;                      // bands left of a full (sun) re-bake
    this.k = 0;                             // shadow fade
    this.frame = 0;
    this.dirty = null;                      // texel rows re-baked since the last upload [z0, z1]
    this.stats = { records: 0, bakeMs: 0, bands: 0, lastFullMs: 0 };
    this._setSun(SHARED.uSunDir.value);
    const ev = game.events;
    if (ev && typeof ev.on === 'function') {
      ev.on('world:built', () => this.rebuild());
      ev.on('world:reset', () => this.rebuild());
    }
  }

  // ---------------------------------------------------------------- public
  /** Re-read every static piece and bake the whole map now (synchronous). */
  rebuild() {
    const t0 = performance.now();
    const tgt = this.game.sky?.sunTarget;
    if (tgt) this._setSun(tgt);
    this.records.length = 0; this.map.clear();
    const P = this.game.pieces;
    if (P && !P.__null && Array.isArray(P.list)) for (const p of P.list) if (p.alive && p.static && !p.combatant) this._add(p);
    this.queue.length = 0; this.fullLeft = 0;
    for (let z = 0; z < S; z += BAND) this._band(z, Math.min(S - 1, z + BAND - 1), 0, S - 1);
    this.baked.copy(this.L);
    this._upload();
    this.stats.lastFullMs = performance.now() - t0;
    this.stats.records = this.records.length;
  }

  /** Terrain heights changed in the vertex rect: re-read the ground under the pieces there and re-bake. */
  onTerrain(ix0, iz0, ix1, iz1) {
    const t = this.terrain, x0 = t.xOf(ix0) - 1, x1 = t.xOf(ix1) + 1, z0 = t.zOf(iz0) - 1, z1 = t.zOf(iz1) + 1;
    let any = false;
    for (const r of this.records) {
      if (r.x1 < x0 || r.x0 > x1 || r.z1 < z0 || r.z0 > z1) continue;
      r.yg = t.heightAt(r.cx, r.cz); r.seq = 0; any = true;
    }
    if (any) this._dirtyWorld(x0, z0, x1, z1);
  }

  /** Bilinear sample (0..1) of ambient occlusion / sun visibility at world (x, z). */
  sample(x, z, channel = 1) {
    const TX = this.tx;
    const fx = Math.min(S - 1.001, Math.max(0, (x - this.x0) / TX - 0.5)), fz = Math.min(S - 1.001, Math.max(0, (z - this.z0) / TX - 0.5));
    const ix = Math.floor(fx), iz = Math.floor(fz), u = fx - ix, v = fz - iz, D = this.data, c = channel;
    const a = D[(iz * S + ix) * 2 + c], b = D[(iz * S + ix + 1) * 2 + c], d = D[((iz + 1) * S + ix) * 2 + c], e = D[((iz + 1) * S + ix + 1) * 2 + c];
    return ((a + (b - a) * u) * (1 - v) + (d + (e - d) * u) * v) / 255;
  }

  /** Per frame (from Terrain.update): scan for piece changes, follow the sun, run queued bands, upload. */
  update() {
    const g = this.game;
    this.frame++;
    if (this.frame % SCAN_EVERY === 0) this._scan();
    const tgt = g.sky?.sunTarget;
    if (tgt && tgt.lengthSq() > 0.5 && tgt.dot(this.L) < COS_REBAKE) {
      this._setSun(tgt);
      // the sun channel only (the ambient term does not depend on the sun): thin bands, no margin, no blur.
      // Pending area re-bakes stay queued behind it (they write both channels).
      const pend = this.queue.splice(0);
      for (let z = 0; z < S; z += SUN_BAND) this.queue.push([z, Math.min(S - 1, z + SUN_BAND - 1), 0, S - 1, 1]);
      this.fullLeft = this.queue.length;
      for (const b of pend) if (!b[4]) this.queue.push(b);
    }
    if (this.queue.length) {
      const t0 = performance.now();
      do {
        const b = this.queue.shift();
        if (b[4]) this._sunBand(b[0], b[1]); else this._band(b[0], b[1], b[2], b[3]);
        if (this.fullLeft > 0 && --this.fullLeft === 0) this.baked.copy(this.L);
      } while (this.queue.length && performance.now() - t0 < BUDGET_MS);
      this.stats.bakeMs = performance.now() - t0;
    }
    // upload when a burst of re-bakes is done (or every few frames while a long one runs)
    if (this.dirty && (!this.queue.length || this.frame % 4 === 0)) this._upload();
    // shadows fade out while the sun moves away from the baked direction (or a re-bake runs) and back in
    const cur = SHARED.uSunDir.value;
    const want = this.fullLeft > 0 ? 0 : smooth(COS_FADE0, COS_FADE1, cur.dot(this.baked));
    this.k += (want - this.k) * 0.12;
    if (Math.abs(want - this.k) < 0.002) this.k = want;
    SHARED.uShadeK.value = this.k;
  }

  // ---------------------------------------------------------------- records
  _setSun(dir) {
    this.L.copy(dir).normalize();
    const el = Math.max(MIN_ELEV, Math.asin(Math.min(1, Math.max(-1, this.L.y))));
    const h = Math.hypot(this.L.x, this.L.z) || 1;
    this.Lp.set((this.L.x / h) * Math.cos(el), Math.sin(el), (this.L.z / h) * Math.cos(el));
    this.sunSeq++;
  }

  _add(p) {
    const n = piecePoints(p);
    if (n < 3) return null;
    let bot = Infinity, top = -Infinity;
    for (let i = 0; i < n; i++) { _xy[i * 2] = _pts[i * 3]; _xy[i * 2 + 1] = _pts[i * 3 + 2]; const y = _pts[i * 3 + 1]; if (y < bot) bot = y; if (y > top) top = y; }
    const k = hull2(n);
    const f = edges(k, null);
    if (f.n < 3 || top - bot < 0.02) return null;
    const pts = new Float32Array(n * 3);
    for (let i = 0; i < n * 3; i++) pts[i] = _pts[i];
    const r = {
      p, id: p.id, px: p.position.x, py: p.position.y, pz: p.position.z, pts, np: n,
      foot: f.e, nf: f.n, area: f.area, cx: (f.x0 + f.x1) / 2, cz: (f.z0 + f.z1) / 2,
      x0: f.x0, z0: f.z0, x1: f.x1, z1: f.z1, bot, top, yg: 0,
      leaf: p.material?.name === 'leaves',
      sh: null, ns: 0, sx0: 0, sz0: 0, sx1: 0, sz1: 0, seq: 0, reach: 0,
    };
    r.yg = this.terrain.heightAt(r.cx, r.cz);
    this._shadow(r);
    this.records.push(r);
    this.map.set(p, r);
    return r;
  }

  /** Projected sun outline of a record for the current sun (cached per sun sequence). */
  _shadow(r) {
    if (r.seq === this.sunSeq) return;
    r.seq = this.sunSeq;
    const L = this.Lp, n = r.np, P = r.pts, yg = r.yg, ky = 1 / Math.max(0.05, L.y);
    for (let i = 0; i < n; i++) {
      const y = P[i * 3 + 1], s = Math.max(-0.2, y - yg) * ky;
      _xy[i * 2] = P[i * 3] - L.x * s; _xy[i * 2 + 1] = P[i * 3 + 2] - L.z * s;
    }
    const k = hull2(n);
    const e = edges(k, r.sh);
    r.sh = e.e; r.ns = e.n;
    // bounds of the shadow incl. its widest penumbra
    const len = Math.hypot(e.x1 - e.x0, e.z1 - e.z0);
    const pen = 0.25 + 0.06 * len + (r.leaf ? 0.3 : 0);
    r.sx0 = e.x0 - pen; r.sz0 = e.z0 - pen; r.sx1 = e.x1 + pen; r.sz1 = e.z1 + pen;
    // AO reach around the footprint (overhead penumbra of raised pieces)
    r.reach = 0.6 + 0.3 * Math.max(0, r.bot - r.yg);
    r.bx0 = Math.min(r.sx0, r.x0 - r.reach); r.bz0 = Math.min(r.sz0, r.z0 - r.reach);
    r.bx1 = Math.max(r.sx1, r.x1 + r.reach); r.bz1 = Math.max(r.sz1, r.z1 + r.reach);
  }

  /** Find pieces that stopped / started being static since the last scan and queue their area. */
  _scan() {
    const P = this.game.pieces;
    if (!P || P.__null || !Array.isArray(P.list)) return;
    const R = this.records;
    for (let k = R.length - 1; k >= 0; k--) {
      const r = R[k], p = r.p;
      if (p.alive && p.static && p.id === r.id && p.position.x === r.px && p.position.y === r.py && p.position.z === r.pz) continue;
      this._dirtyWorld(r.bx0, r.bz0, r.bx1, r.bz1);
      this.map.delete(p);
      R[k] = R[R.length - 1]; R.pop();
    }
    const list = P.list;
    for (let i = 0; i < list.length; i++) {
      const p = list[i];
      if (!p.static || !p.alive || p.combatant || this.map.has(p)) continue;
      const r = this._add(p);
      if (r) this._dirtyWorld(r.bx0, r.bz0, r.bx1, r.bz1);
      else this.map.set(p, null);            // degenerate: never look again
    }
    this.stats.records = R.length;
    this._flushDirty();
  }

  _dirtyWorld(x0, z0, x1, z1) {
    const d = this._d || (this._d = [Infinity, Infinity, -Infinity, -Infinity]);
    if (x0 < d[0]) d[0] = x0; if (z0 < d[1]) d[1] = z0; if (x1 > d[2]) d[2] = x1; if (z1 > d[3]) d[3] = z1;
  }

  _flushDirty() {
    const d = this._d, X0 = this.x0, Z0 = this.z0, TX = this.tx;
    if (!d || d[0] > d[2]) return;
    // + the reach of the large ambient blur: a footprint changes the occlusion up to RL texels around it
    const g = RL + 1;
    const tx0 = Math.max(0, Math.floor((d[0] - X0) / TX) - g), tx1 = Math.min(S - 1, Math.ceil((d[2] - X0) / TX) + g);
    const tz0 = Math.max(0, Math.floor((d[1] - Z0) / TX) - g), tz1 = Math.min(S - 1, Math.ceil((d[3] - Z0) / TX) + g);
    d[0] = d[1] = Infinity; d[2] = d[3] = -Infinity;
    if (tx1 < tx0 || tz1 < tz0) return;
    // tiles of BAND x BAND texels: one work unit stays short however wide the touched area is
    for (let z = tz0; z <= tz1; z += BAND) for (let x = tx0; x <= tx1; x += BAND) this.queue.push([z, Math.min(tz1, z + BAND - 1), x, Math.min(tx1, x + BAND - 1)]);
  }

  // ---------------------------------------------------------------- baking
  /** Re-bake texel rows z0..z1, columns x0..x1 (inclusive) into the texture data. */
  _band(z0, z1, x0, x1) {
    const X0 = this.x0, Z0 = this.z0, TX = this.tx;
    const rz0 = Math.max(0, z0 - MRG), rz1 = Math.min(S - 1, z1 + MRG), rx0 = Math.max(0, x0 - MRG), rx1 = Math.min(S - 1, x1 + MRG);
    const wx0 = X0 + rx0 * TX, wx1 = X0 + (rx1 + 1) * TX, wz0 = Z0 + rz0 * TX, wz1 = Z0 + (rz1 + 1) * TX;
    const colTop = this.colTop, occ = this.occ, occH = this.occH, over = this.over, sun = this.sun;
    for (let z = rz0; z <= rz1; z++) {
      const o = z * S;
      colTop.fill(0, o + rx0, o + rx1 + 1); occ.fill(0, o + rx0, o + rx1 + 1); occH.fill(0, o + rx0, o + rx1 + 1);
      over.fill(1, o + rx0, o + rx1 + 1); sun.fill(1, o + rx0, o + rx1 + 1);
    }
    // records touching the area, lowest first (stacking)
    const G = _gather; G.length = 0;
    for (const r of this.records) {
      if (r.seq !== this.sunSeq) this._shadow(r);
      if (r.bx1 < wx0 || r.bx0 > wx1 || r.bz1 < wz0 || r.bz0 > wz1) continue;
      G.push(r);
    }
    G.sort((a, b) => (a.bot - a.yg) - (b.bot - b.yg));
    const sx0 = X0 + x0 * TX, sx1 = X0 + (x1 + 1) * TX, sz0 = Z0 + z0 * TX, sz1 = Z0 + (z1 + 1) * TX;
    for (const r of G) {
      this._rasterFoot(r, rx0, rz0, rx1, rz1);
      if (r.sx1 >= sx0 && r.sx0 <= sx1 && r.sz1 >= sz0 && r.sz0 <= sz1) this._rasterSun(r, x0, z0, x1, z1);
    }
    G.length = 0;
    // box blurs of the occupancy planes over the margin area (summed-area tables of the work rect)
    const w = rx1 - rx0 + 1, h = rz1 - rz0 + 1;
    const A = _sumA, B = _sumB;
    for (let i = 0; i <= w; i++) { A[i] = 0; B[i] = 0; }
    for (let j = 0; j < h; j++) {
      let ra = 0, rb = 0;
      const o = (rz0 + j) * S + rx0, so = (j + 1) * (w + 1);
      A[so] = 0; B[so] = 0;
      for (let i = 0; i < w; i++) {
        ra += occ[o + i]; rb += occH[o + i];
        A[so + i + 1] = A[so - (w + 1) + i + 1] + ra;
        B[so + i + 1] = B[so - (w + 1) + i + 1] + rb;
      }
    }
    const box = (T, cx, cz, r) => {
      const a0 = Math.max(0, cx - r), a1 = Math.min(w - 1, cx + r), b0 = Math.max(0, cz - r), b1 = Math.min(h - 1, cz + r);
      const W1 = w + 1;
      return (T[(b1 + 1) * W1 + a1 + 1] - T[b0 * W1 + a1 + 1] - T[(b1 + 1) * W1 + a0] + T[b0 * W1 + a0]) / ((2 * r + 1) * (2 * r + 1));
    };
    const D = this.data;
    for (let z = z0; z <= z1; z++) {
      for (let x = x0; x <= x1; x++) {
        const i = z * S + x, cx = x - rx0, cz = z - rz0;
        const bs = box(A, cx, cz, RS), bl = box(B, cx, cz, RL);
        let ao = 1 - Math.min(0.74, bs * 1.25 + bl * 1.15);
        ao *= Math.max(0.42, over[i]);
        D[i * 2] = Math.round(Math.max(0, Math.min(1, sun[i])) * 255);
        D[i * 2 + 1] = Math.round(Math.max(0, Math.min(1, ao)) * 255);
      }
    }
    const d = this.dirty || (this.dirty = [S, -1]);
    if (z0 < d[0]) d[0] = z0; if (z1 > d[1]) d[1] = z1;
    this.stats.bands++;
  }

  /** Re-bake only the sun channel of full-width texel rows z0..z1 (a new sun direction). */
  _sunBand(z0, z1) {
    const sun = this.sun, Z0 = this.z0, TX = this.tx;
    sun.fill(1, z0 * S, (z1 + 1) * S);
    const sz0 = Z0 + z0 * TX, sz1 = Z0 + (z1 + 1) * TX;
    const L = this.Lp, kz = Math.abs(L.z / L.y), kx = Math.abs(L.x / L.y);
    for (let k = 0, R = this.records; k < R.length; k++) {
      const r = R[k];
      if (r.seq !== this.sunSeq) {
        // project only records whose shadow can reach these rows (conservative bound): spreads the cost
        const hh = Math.max(0, r.top - r.yg) + 0.2, dz = kz * hh;
        const m = dz + 0.55 + 0.06 * (r.x1 - r.x0 + r.z1 - r.z0 + (kx + kz) * hh);
        if (r.z1 + m < sz0 || r.z0 - m > sz1) continue;
        this._shadow(r);
      }
      if (r.sz1 >= sz0 && r.sz0 <= sz1) this._rasterSun(r, 0, z0, S - 1, z1);
    }
    const D = this.data;
    for (let i = z0 * S, e = (z1 + 1) * S; i < e; i++) D[i * 2] = Math.round(Math.max(0, Math.min(1, sun[i])) * 255);
    const d = this.dirty || (this.dirty = [S, -1]);
    if (z0 < d[0]) d[0] = z0; if (z1 > d[1]) d[1] = z1;
    this.stats.bands++;
  }

  /** Footprint of a record into the column / occupancy / overhead planes (texel rect rx0..rx1, rz0..rz1). */
  _rasterFoot(r, rx0, rz0, rx1, rz1) {
    const X0 = this.x0, Z0 = this.z0, TX = this.tx;
    const hb = r.bot - r.yg, ht = r.top - r.yg, raised = hb > 0.35;
    const reach = raised ? r.reach : 0.3;
    const ax0 = Math.max(rx0, Math.floor((r.x0 - reach - X0) / TX)), ax1 = Math.min(rx1, Math.ceil((r.x1 + reach - X0) / TX));
    const az0 = Math.max(rz0, Math.floor((r.z0 - reach - Z0) / TX)), az1 = Math.min(rz1, Math.ceil((r.z1 + reach - Z0) / TX));
    if (ax1 < ax0 || az1 < az0) return;
    const E = r.foot, ne = r.nf, colTop = this.colTop, occ = this.occ, occH = this.occH, over = this.over;
    // overhead strength: a disc of equivalent radius re at height hb hides ~ re^2 / (re^2 + hb^2) of the sky
    const re2 = r.area / Math.PI;
    const kO = raised ? Math.min(0.5, (0.62 * re2) / (re2 + 0.55 * hb * hb)) * (r.leaf ? 0.85 : 1) : 0;
    for (let z = az0; z <= az1; z++) {
      const wz = Z0 + (z + 0.5) * TX;
      for (let x = ax0; x <= ax1; x++) {
        const wx = X0 + (x + 0.5) * TX;
        let dist = -Infinity;
        for (let e = 0; e < ne; e++) { const v = E[e * 3] * wx + E[e * 3 + 1] * wz - E[e * 3 + 2]; if (v > dist) dist = v; }
        const i = z * S + x;
        if (dist < TX) {
          const cov = Math.min(1, Math.max(0, 0.5 - dist / TX));
          if (cov > 0 && hb <= colTop[i] + 0.35) {
            if (cov > 0.4 && ht > colTop[i]) colTop[i] = ht;
            if (cov > occ[i]) occ[i] = cov;
            const hv = cov * Math.min(1, colTop[i] / 4.5);
            if (hv > occH[i]) occH[i] = hv;
            continue;
          }
        }
        if (kO > 0 && dist < reach) {
          const f = 1 - smooth(-0.5 * reach, reach, dist);
          over[i] *= 1 - kO * f;
        }
      }
    }
  }

  /** Projected sun outline of a record into the sun plane (texel rect x0..x1, z0..z1). */
  _rasterSun(r, x0, z0, x1, z1) {
    const X0 = this.x0, Z0 = this.z0, TX = this.tx;
    const ax0 = Math.max(x0, Math.floor((r.sx0 - X0) / TX)), ax1 = Math.min(x1, Math.ceil((r.sx1 - X0) / TX));
    const az0 = Math.max(z0, Math.floor((r.sz0 - Z0) / TX)), az1 = Math.min(z1, Math.ceil((r.sz1 - Z0) / TX));
    if (ax1 < ax0 || az1 < az0) return;
    const E = r.sh, ne = r.ns, sun = this.sun, L = this.Lp;
    const lh = Math.hypot(L.x, L.z) || 1, dx = -L.x / lh, dz = -L.z / lh;     // shadow direction on the ground
    const pen0 = r.leaf ? 0.32 : 0.13, opa = r.leaf ? 0.82 : 1;
    const cx = r.cx, cz = r.cz;
    for (let z = az0; z <= az1; z++) {
      const wz = Z0 + (z + 0.5) * TX;
      for (let x = ax0; x <= ax1; x++) {
        const wx = X0 + (x + 0.5) * TX;
        let dist = -Infinity;
        for (let e = 0; e < ne; e++) { const v = E[e * 3] * wx + E[e * 3 + 1] * wz - E[e * 3 + 2]; if (v > dist) dist = v; }
        // penumbra widens with the distance from the caster along the shadow
        const along = Math.max(0, (wx - cx) * dx + (wz - cz) * dz);
        const pen = pen0 + 0.045 * along;
        if (dist > pen) continue;
        const cov = 1 - smooth(-pen, pen, dist);
        const v = 1 - cov * opa * (1 - 0.55 * smooth(2.5, 14, along));
        const i = z * S + x;
        if (v < sun[i]) sun[i] = v;
      }
    }
  }

  /** Whole-texture upload (128 KB; three's partial texture updates only handle RGBA rows). */
  _upload() {
    this.dirty = null;
    this.tex.needsUpdate = true;
  }
}
