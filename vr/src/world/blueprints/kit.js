// Blueprint construction kit: a Builder places destructible pieces in a local frame (origin on the ground,
// +Y up, +Z = "front") that is rotated by a yaw and translated into the world, plus pure geometry helpers
// (prisms, ring sectors, frusta, blobs) that return local-frame point lists for convex pieces.
//
// Support rules of the destruction system that every blueprint obeys (see Pieces.finalizeStructure):
//   - a piece is held up when its bottom is within 0.15 m of the terrain, or when it shares a FACE contact
//     (gap <= 4.5 cm, area >= 30 cm^2) with a piece that is (transitively) held up;
//   - edge / line contacts do not count, so tilted parts either lie on a matching sloped face (roof slabs on
//     gable prisms) or deliberately poke a few centimetres through their support (posts through an awning).
//
// Render detail that costs no body (see the helpers at the bottom): per-piece shader patterns (PAT ids, opts.pattern)
// and render-only decoration triangles on hull pieces (Deco: leaf tufts, limbs, root flares, bough tips, scallops).
import * as THREE from 'three';
import { makeRng, TAU } from '../../core/math.js';
import { SLOT_TRIS } from '../../destruct/Convex.js';
import { PATTERN } from '../../destruct/materials.js';

/** Procedural surface pattern ids (opts.pattern of Builder.box / Builder.hull overrides the material's own). */
export const PAT = PATTERN;

/** Detail level per quality tier (piece granularity; the outer shapes stay the same on every tier). */
export const DETAIL = { low: 0, quest: 1, high: 2 };

const _p = new THREE.Vector3(), _q = new THREE.Quaternion(), _s = new THREE.Vector3(), _iq = new THREE.Quaternion();
// materials whose procedural pattern runs on across neighbouring pieces of a structure (bricks over a chimney,
// plaster mottling over the panels of a wall): pattern origin = the piece centre in the structure frame
const ANCHORED = new Set(['brick', 'plaster', 'stone']);
const _c = new THREE.Color(), _c2 = new THREE.Color(), _hsl = { h: 0, s: 0, l: 0 };
const _X = new THREE.Vector3(1, 0, 0), _Y = new THREE.Vector3(0, 1, 0), _Z = new THREE.Vector3(0, 0, 1);

export const qx = (a) => new THREE.Quaternion().setFromAxisAngle(_X, a);
export const qy = (a) => new THREE.Quaternion().setFromAxisAngle(_Y, a);
export const qz = (a) => new THREE.Quaternion().setFromAxisAngle(_Z, a);
/** Local rotation from Euler angles (order YXZ: yaw, then pitch, then roll). */
export const qe = (x, y, z) => new THREE.Quaternion().setFromEuler(new THREE.Euler(x, y, z, 'YXZ'));

export class Builder {
  /**
   * @param game  the Game (uses game.pieces / game.terrain)
   * @param name  structure name
   * @param pos   world position of the local origin (ground level)
   * @param yaw   rotation about +Y (local +Z maps to world (sin yaw, 0, cos yaw))
   * @param opts  { seed, detail }
   */
  constructor(game, name, pos, yaw = 0, opts = {}) {
    this.game = game;
    this.P = game.pieces;
    this.terrain = game.terrain;
    this.structure = this.P.createStructure(name);
    this.origin = new THREE.Vector3(pos.x, pos.y, pos.z);
    this.root = this.origin;                                   // structure frame origin (shared with child frames)
    this.q = new THREE.Quaternion().setFromAxisAngle(_Y, yaw);
    this.rng = makeRng((opts.seed ?? 1) >>> 0);
    this.detail = opts.detail ?? 1;
    this.stats = { boxes: 0, hulls: 0, failed: 0, tag: '' };   // shared with child frames
  }

  /** Child frame sharing structure / rng / counters: offset in this frame, then yaw, then an optional rotation. */
  frame(x, y, z, yaw = 0, rot = null) {
    const f = Object.create(this);
    f.origin = new THREE.Vector3(x, y, z).applyQuaternion(this.q).add(this.origin);
    f.q = this.q.clone();
    if (yaw) f.q.multiply(qy(yaw));
    if (rot) f.q.multiply(rot);
    return f;
  }

  /** Debug label written on the pieces spawned next (reported when something is left unsupported). */
  tag(name) { this.stats.tag = name; return this; }

  /** Terrain height under a local point, relative to the local origin. */
  groundY(x, z) {
    _p.set(x, 0, z).applyQuaternion(this.q).add(this.origin);
    return this.terrain.heightAt(_p.x, _p.z) - this.origin.y;
  }

  /**
   * Hand-made colour variation: brightness jitter v, hue jitter hv around an sRGB hex.
   * Returns a SHARED temporary colour (the piece copies it) - use it immediately.
   */
  col(hex, v = 0.07, hv = 0.012) {
    _c.setHex(hex);
    const r = this.rng;
    if (hv) { _c.getHSL(_hsl); _c.setHSL((_hsl.h + (r() - 0.5) * 2 * hv + 1) % 1, _hsl.s, _hsl.l); }
    return _c.multiplyScalar(1 + (r() - 0.5) * 2 * v);
  }

  /** col() blended toward a second hex by k (moss, soot, sun-bleaching...). Shared temporary. */
  mix(hex, hex2, k, v = 0.07) {
    this.col(hex, v);
    return _c.lerp(_c2.setHex(hex2), k);
  }

  /** Box centred on local (x, y, z) with full extents (sx, sy, sz); rot = optional local quaternion; pattern = PAT id override. */
  box(x, y, z, sx, sy, sz, mat, color = null, rot = null, pattern = undefined) {
    _p.set(x, y, z).applyQuaternion(this.q).add(this.origin);
    _q.copy(this.q);
    if (rot) _q.multiply(rot);
    _s.set(sx, sy, sz);
    const p = this.P.spawnBox({ pos: _p, quat: _q, size: _s, material: mat, structure: this.structure, color: color || undefined, pattern });
    if (p) {
      this.stats.boxes++; p.tag = this.stats.tag;
      if (ANCHORED.has(mat)) {
        _p.copy(p.position).sub(this.root).applyQuaternion(_iq.copy(p.quaternion).invert());
        this.patternAt(p, _p.x, _p.y, _p.z);
      }
    } else this.stats.failed++;
    return p;
  }

  /**
   * Pattern origin of a piece: its procedural surface pattern is evaluated at (piece-local position + origin) in the
   * piece's own axes, so pieces given consistent origins share one seamless pattern (see PieceRenderer).
   */
  patternAt(p, x, y, z) {
    if (p) this.P.renderer?.setPatternOrigin?.(p, x, y, z);
    return p;
  }

  /** Light-source glow on a piece (halo + ground pool, see PieceRenderer.addGlow). */
  glowAt(p, opts) {
    if (p) this.P.renderer?.addGlow?.(p, opts);
    return p;
  }

  /** Shift a piece's current pattern origin (e.g. align a hull's roof courses to its drip edge). */
  patternShift(p, dx, dy, dz) {
    const o = p && p.patO;
    if (o) this.patternAt(p, o[0] + dx, o[1] + dy, o[2] + dz);
    return p;
  }

  /**
   * Convex piece from local-frame points (flat xyz list).
   * opts: { pattern (PAT id override), deco: render-only triangles - a Deco filled in this builder's local frame, or
   *         a function (shape, D) that fills Deco D in the finished shape's own frame (from shape.pts / shape.tris;
   *         shape.ox / oy / oz = where that frame sits in the builder's),
   *         rooted: set in the soil (a trunk's foot sunk into the ground: falling debris cannot knock the stump loose) }
   */
  hull(pts, mat, color = null, opts = null) {
    const arr = pts instanceof Float32Array ? pts : new Float32Array(pts);
    const od = opts && opts.deco;
    const deco = !od ? undefined : typeof od === 'function' ? (shape) => { const D = new Deco(); od(shape, D); const sp = D.spec(); if (sp) sp.local = true; return sp; } : od.spec();
    const p = this.P.spawnConvex({ points: arr, pos: this.origin, quat: this.q, material: mat, static: true, structure: this.structure, color: color || undefined, pattern: opts ? opts.pattern : undefined, deco, rooted: !!(opts && opts.rooted) });
    if (p) { this.stats.hulls++; p.tag = this.stats.tag; } else this.stats.failed++;
    return p;
  }

  /** Build the support graph. The structure gets .count / .hulls / .loose (pieces left unsupported) / .looseTags. */
  finish() {
    const s = this.structure;
    this.P.finalizeStructure(s);
    let loose = 0, tags = null;
    for (const p of s.pieces) if (p.queued) { loose++; (tags || (tags = {}))[p.tag || '?'] = ((tags[p.tag || '?']) || 0) + 1; }
    s.count = this.stats.boxes + this.stats.hulls;
    s.hulls = this.stats.hulls;
    s.loose = loose;
    s.looseTags = tags;
    return s;
  }
}

// ------------------------------------------------------------------ geometry helpers (local-frame point lists)

/**
 * Prism: 2D polygon [[a, b], ...] extruded along `axis` from c0 to c1.
 * axis 'x': polygon given as (z, y); axis 'z': (x, y); axis 'y': (x, z).
 */
export function prism(poly, axis, c0, c1) {
  const out = [];
  for (let k = 0; k < 2; k++) {
    const c = k ? c1 : c0;
    for (const [a, b] of poly) {
      if (axis === 'x') out.push(c, b, a);
      else if (axis === 'z') out.push(a, b, c);
      else out.push(a, c, b);
    }
  }
  return out;
}

/** n-gon frustum along +Y: radius r0 at y0, r1 at y1 (r1 ~ 0 -> apex). Appends to `out`. */
export function frustum(cx, cz, y0, y1, r0, r1, n = 8, phase = 0, out = []) {
  for (let i = 0; i < n; i++) { const a = phase + (i * TAU) / n; out.push(cx + Math.cos(a) * r0, y0, cz + Math.sin(a) * r0); }
  if (r1 > 1e-3) for (let i = 0; i < n; i++) { const a = phase + (i * TAU) / n; out.push(cx + Math.cos(a) * r1, y1, cz + Math.sin(a) * r1); }
  else out.push(cx, y1, cz);
  return out;
}

/** Masonry block of a round / polygonal wall: angles a0..a1 (from +X toward +Z), inner/outer radius at the bottom and at the top. */
export function sector(a0, a1, y0, y1, ri0, ro0, ri1 = ri0, ro1 = ro0) {
  const out = [];
  for (let k = 0; k < 2; k++) {
    const y = k ? y1 : y0, ri = k ? ri1 : ri0, ro = k ? ro1 : ro0;
    for (let j = 0; j < 2; j++) {
      const a = j ? a1 : a0, c = Math.cos(a), s = Math.sin(a);
      out.push(c * ri, y, s * ri, c * ro, y, s * ro);
    }
  }
  return out;
}

/**
 * Irregular rounded lump (leaf cluster, boulder): n points on a jittered ellipsoid (Fibonacci directions).
 * rough = radial jitter (0..0.4); flat > 0 clips the underside at -flat * ry (stable resting face).
 */
export function blob(rng, cx, cy, cz, rx, ry, rz, n = 16, rough = 0.2, flat = 0) {
  const out = [];
  const ga = Math.PI * (3 - Math.sqrt(5)), ph = rng() * TAU;
  for (let i = 0; i < n; i++) {
    const u = 1 - (2 * (i + 0.5)) / n, r = Math.sqrt(1 - u * u), a = ph + i * ga + (rng() - 0.5) * 0.5;
    const k = 1 - rough * rng();
    let y = u * ry * k;
    if (flat && y < -flat * ry) y = -flat * ry;
    out.push(cx + Math.cos(a) * r * rx * k, cy + y, cz + Math.sin(a) * r * rz * k);
  }
  return out;
}

/**
 * Split [u0, u1] into blocks of about `len`, skipping gaps [[a, b], ...]. `stagger` (-0.4..0.4) shifts the
 * interior joints so consecutive courses do not line up. Returns [[start, end], ...].
 */
export function runs(u0, u1, len, gaps = null, stagger = 0) {
  let segs = [[u0, u1]];
  if (gaps) for (const [g0, g1] of gaps) {
    const next = [];
    for (const [s, e] of segs) {
      if (g1 <= s || g0 >= e) { next.push([s, e]); continue; }
      if (g0 - s > 0.08) next.push([s, g0]);
      if (e - g1 > 0.08) next.push([g1, e]);
    }
    segs = next;
  }
  const out = [];
  for (const [s, e] of segs) {
    const n = Math.max(1, Math.round((e - s) / len)), w = (e - s) / n;
    let a = s;
    for (let i = 0; i < n; i++) {
      const b = i === n - 1 ? e : s + (i + 1) * w + stagger * w;
      out.push([a, b]);
      a = b;
    }
  }
  return out;
}

// ------------------------------------------------------------------ render-only decoration (no body, no draw call)

/** Deterministic 0..1 hash (decoration jitter must not draw from the builder's rng: the tiers would diverge). */
export const h01 = (n) => { const x = Math.sin(n * 127.1 + 311.7) * 43758.5453; return x - Math.floor(x); };

/**
 * Decoration triangles of one hull piece, in the builder's local frame (pass as opts.deco to Builder.hull). Triangles
 * are grouped (one tuft, one limb...): a group stays whole when the piece is cut and follows the half that holds its
 * anchor point. Colour factors multiply the piece colour (1 = the piece colour; > 1 allowed).
 */
export class Deco {
  constructor() { this.p = []; this.c = []; this.ge = []; this.ga = []; this.hide = false; this.round = 0; this.rc = null; this._open = false; }
  /** Rounded shading: blend the flat normals by k (0..1) toward the direction from (x, y, z). */
  rounded(k, x, y, z) { this.round = k; this.rc = [x, y, z]; return this; }
  get tris() { return this.p.length / 9; }
  /** Triangles still free in a render slot next to a hull of `hullTris` faces. */
  room(hullTris) { return SLOT_TRIS - (this.hide ? 0 : hullTris) - this.tris; }
  /** Start a group anchored at (x, y, z): the point of the hull it grows from. */
  group(x, y, z) { this.end(); this.ga.push(x, y, z); this._open = true; return this; }
  end() { if (this._open) { this.ge.push(this.p.length / 9); this._open = false; } return this; }
  /** Triangle a b c ([x, y, z] each, counter-clockwise seen from outside); k = colour factor (number or [r, g, b]) per vertex. */
  tri(a, b, c, ka = 1, kb = ka, kc = ka) {
    this.p.push(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2]);
    for (const k of [ka, kb, kc]) { if (typeof k === 'number') this.c.push(k, k, k); else this.c.push(k[0], k[1], k[2]); }
    return this;
  }
  /** Triangle wound so that it faces away from the point `inside`. */
  triOut(a, b, c, inside, ka = 1, kb = ka, kc = ka) {
    const ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], wx = c[0] - a[0], wy = c[1] - a[1], wz = c[2] - a[2];
    const nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
    const d = nx * (a[0] - inside[0]) + ny * (a[1] - inside[1]) + nz * (a[2] - inside[2]);
    return d >= 0 ? this.tri(a, b, c, ka, kb, kc) : this.tri(a, c, b, ka, kc, kb);
  }
  spec() { this.end(); return this.p.length >= 9 ? { p: this.p, c: this.c, ge: this.ge, ga: this.ga, hide: this.hide, round: this.round, rc: this.rc } : null; }
}

/**
 * Leaf tufts: one pointed tuft on every face of hull h ({ pts, n, tris, t }: a finished shape, see Builder.hull's
 * deco function), covering it completely (deco.hide), so a smooth lump turns into a ragged leaf mass with a dark core
 * and light tips, shaded as one rounded volume. o: { out (tip height as a fraction of the face size), droop (the tip
 * slides down the face: overlapping, drooping sprays), jit, seed, dark, light (colour factors), round (0..1: how far the
 * flat facets are shaded as one rounded volume), rc (its centre in h's frame; default: the hull's centre, lowered by sink) }
 */
export function tufts(D, h, o = {}) {
  const P = h.pts, out = o.out ?? 0.32, droop = o.droop ?? 0.25, jit = o.jit ?? 0.2, seed = o.seed ?? 1;
  const dark = o.dark ?? 0.74, light = o.light ?? 1.2;
  const A = [0, 0, 0], B = [0, 0, 0], C = [0, 0, 0];
  if (h.t * 3 > SLOT_TRIS) return D;                         // too many faces for one slot: leave the hull plain
  for (let f = 0; f < h.t; f++) {
    const ia = h.tris[f * 3] * 3, ib = h.tris[f * 3 + 1] * 3, ic = h.tris[f * 3 + 2] * 3;
    for (let k = 0; k < 3; k++) { A[k] = P[ia + k]; B[k] = P[ib + k]; C[k] = P[ic + k]; }
    const ux = B[0] - A[0], uy = B[1] - A[1], uz = B[2] - A[2], wx = C[0] - A[0], wy = C[1] - A[1], wz = C[2] - A[2];
    let nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
    const ar = Math.sqrt(nx * nx + ny * ny + nz * nz);
    if (ar < 1e-6) continue;
    nx /= ar; ny /= ar; nz /= ar;
    const size = Math.sqrt(ar * 0.5) * 1.5;                 // ~ edge length of the face
    const gx = (A[0] + B[0] + C[0]) / 3, gy = (A[1] + B[1] + C[1]) / 3, gz = (A[2] + B[2] + C[2]) / 3;
    // down-slope direction in the face plane (zero on a level face)
    let tx = ny * nx, ty = ny * ny - 1, tz = ny * nz;
    const r1 = h01(seed + f * 3.1), r2 = h01(seed + f * 7.7 + 2), r3 = h01(seed + f * 5.3 + 4);
    // (undersides stay shallow: no stalactites under a crown)
    const hgt = size * out * (0.7 + 0.6 * r1) * (ny < -0.2 ? Math.max(0.35, 1 + (ny + 0.2) * 0.9) : 1), dr = size * droop * (0.5 + r2);
    const jx = (r2 - 0.5) * jit * size, jz = (r3 - 0.5) * jit * size;
    const T = [gx + nx * hgt + tx * dr + jx, gy + ny * hgt + ty * dr, gz + nz * hgt + tz * dr + jz];
    const lt = light * (0.92 + 0.16 * r3);
    D.group(gx, gy, gz);
    D.tri(A, B, T, dark, dark, lt).tri(B, C, T, dark, dark, lt).tri(C, A, T, dark, dark, lt);
  }
  // every face carries a tuft: the hull's own faces need not be drawn; shade the mass as one rounded volume
  let cx = 0, cy = 0, cz = 0;
  for (let i = 0; i < h.n; i++) { cx += P[i * 3]; cy += P[i * 3 + 1]; cz += P[i * 3 + 2]; }
  D.hide = true;
  if (o.rc) D.rounded(o.round ?? 0.5, o.rc[0], o.rc[1], o.rc[2]);
  else D.rounded(o.round ?? 0.5, cx / h.n, cy / h.n - (o.sink ?? 0), cz / h.n);
  return D.end();
}

/** Perpendicular unit frame of direction (dx, dy, dz): returns [u, v] with v = d x u. */
function perp(dx, dy, dz) {
  const l = Math.hypot(dx, dy, dz) || 1; dx /= l; dy /= l; dz /= l;
  let ux, uy, uz;
  if (Math.abs(dy) < 0.9) { ux = dz; uy = 0; uz = -dx; } else { ux = 0; uy = -dz; uz = dy; }
  const ul = Math.hypot(ux, uy, uz) || 1; ux /= ul; uy /= ul; uz /= ul;
  return [[ux, uy, uz], [dy * uz - dz * uy, dz * ux - dx * uz, dx * uy - dy * ux]];
}

/**
 * Tapered n-sided limb from a (radius ra) to b (radius rb; < 1 cm: a point). No end caps (the base sits in its
 * hull, the tip in the leaves). Appends 2n triangles (n when pointed) to the current group of D.
 */
export function limb(D, a, b, ra, rb, n = 3, ka = 1, kb = ka, ph = 0) {
  const [u, v] = perp(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
  const ring = (c, r, i) => { const t = ph + (i * TAU) / n, cs = Math.cos(t) * r, sn = Math.sin(t) * r; return [c[0] + u[0] * cs + v[0] * sn, c[1] + u[1] * cs + v[1] * sn, c[2] + u[2] * cs + v[2] * sn]; };
  for (let i = 0; i < n; i++) {
    const a0 = ring(a, ra, i), a1 = ring(a, ra, i + 1);
    if (rb < 0.01) { D.tri(a0, a1, b, ka, ka, kb); continue; }
    const b0 = ring(b, rb, i), b1 = ring(b, rb, i + 1);
    D.tri(a0, a1, b0, ka, ka, kb).tri(a1, b1, b0, ka, kb, kb);
  }
  return D;
}

/** The 8 corners of a box (full extents sx, sy, sz) centred on (cx, cy, cz), rotated about that centre by quaternion q. */
export function boxPts(sx, sy, sz, cx = 0, cy = 0, cz = 0, q = null) {
  const out = [];
  for (let i = 0; i < 8; i++) {
    _p.set((i & 1 ? 0.5 : -0.5) * sx, (i & 2 ? 0.5 : -0.5) * sy, (i & 4 ? 0.5 : -0.5) * sz);
    if (q) _p.applyQuaternion(q);
    out.push(cx + _p.x, cy + _p.y, cz + _p.z);
  }
  return out;
}

/** Per-channel colour factor that turns the piece colour `col` (a THREE.Color) into sRGB hex `hex` (decoration in another colour). */
export function kOf(col, hex) {
  const t = new THREE.Color(hex);
  return [t.r / Math.max(col.r, 1e-3), t.g / Math.max(col.g, 1e-3), t.b / Math.max(col.b, 1e-3)];
}

/** Convex polygon [p0, p1, ...] (counter-clockwise seen from its front) as a triangle fan; back = colour factor of a back face (two-sided). */
export function fan(D, poly, k = 1, back = 0) {
  for (let i = 1; i + 1 < poly.length; i++) D.tri(poly[0], poly[i], poly[i + 1], k);
  if (back) for (let i = 1; i + 1 < poly.length; i++) D.tri(poly[0], poly[i + 1], poly[i], back);
  return D;
}

/** Square bar of width w from a to b (no end caps): 8 triangles. */
export function bar(D, a, b, w, k = 1) { return limb(D, a, b, w * 0.7071, w * 0.7071, 4, k, k, Math.PI / 4); }

/** Closed n-sided cylinder of radius r from a to b (side + both end caps): 4n - 4 triangles. */
export function cyl(D, a, b, r, n = 6, k = 1, kc = k) {
  limb(D, a, b, r, r, n, k);
  const [u, v] = perp(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
  const ring = (c, i) => { const t = (i * TAU) / n, cs = Math.cos(t) * r, sn = Math.sin(t) * r; return [c[0] + u[0] * cs + v[0] * sn, c[1] + u[1] * cs + v[1] * sn, c[2] + u[2] * cs + v[2] * sn]; };
  for (let i = 1; i + 1 < n; i++) { D.tri(a, ring(a, i + 1), ring(a, i), kc); D.tri(b, ring(b, i), ring(b, i + 1), kc); }
  return D;
}
