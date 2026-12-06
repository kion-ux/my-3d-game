// Blueprint construction kit: a Builder places destructible pieces in a local frame (origin on the ground,
// +Y up, +Z = "front") that is rotated by a yaw and translated into the world, plus pure geometry helpers
// (prisms, ring sectors, frusta, blobs) that return local-frame point lists for convex pieces.
//
// Support rules of the destruction system that every blueprint obeys (see Pieces.finalizeStructure):
//   - a piece is held up when its bottom is within 0.15 m of the terrain, or when it shares a FACE contact
//     (gap <= 4.5 cm, area >= 30 cm^2) with a piece that is (transitively) held up;
//   - edge / line contacts do not count, so tilted parts either lie on a matching sloped face (roof slabs on
//     gable prisms) or deliberately poke a few centimetres through their support (posts through an awning).
import * as THREE from 'three';
import { makeRng, TAU } from '../../core/math.js';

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

  /** Box centred on local (x, y, z) with full extents (sx, sy, sz); rot = optional local quaternion. */
  box(x, y, z, sx, sy, sz, mat, color = null, rot = null) {
    _p.set(x, y, z).applyQuaternion(this.q).add(this.origin);
    _q.copy(this.q);
    if (rot) _q.multiply(rot);
    _s.set(sx, sy, sz);
    const p = this.P.spawnBox({ pos: _p, quat: _q, size: _s, material: mat, structure: this.structure, color: color || undefined });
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

  /** Convex piece from local-frame points (flat xyz list). */
  hull(pts, mat, color = null) {
    const arr = pts instanceof Float32Array ? pts : new Float32Array(pts);
    const p = this.P.spawnConvex({ points: arr, pos: this.origin, quat: this.q, material: mat, static: true, structure: this.structure, color: color || undefined });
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
