// Extra point-cloud generators and compound helpers for the finely sculpted creatures (Wolf, Drake, SpiritKnight).
// Everything returns plain number[] xyz point clouds for ChunkLibrary.define / defineCompound (src/actors/chunks.js):
// a chunk is always the convex hull of its points (<= 24 points survive), so shapes with a waist, a brow or a row of
// teeth are built as COMPOUNDS of several convex parts (lib.defineCompound: one instance, one matrix, one hull).
//
//   loft(sections, o)        cross-section rings along Z (creature forward = -Z): skulls, muzzles, ribcages, helms
//   sheet(outline, t, o)     thin plate from a convex 2D outline in the XY plane: ears, wing membranes, blades, shields
//   place(points, at, rot, s) rotate (Euler YXZ) / scale / move a point cloud
//   part(pts, at, rot, o)    one entry of a defineCompound parts list
//   mirrorParts(parts)       left <-> right variant of a parts list (mirror across the YZ plane)
//   toY(x, y, z) / toNegY    Euler [rx, ry, rz] that turns a generator's +Y (shards) / -Y (prisms) toward a direction
//   aim(dir, out)            same with a roll: +Y toward dir, the -Z face (keel of a lock, bow of a plate) toward out
//   lock(len, w, t, o)       flat keeled leaf pointing +Y: fur locks, feathers, scales, plate tongues
//   fan(n, fn)               n parts from fn(i, t) (rows of teeth, fur rings, dorsal spines)
// Pure data: usable from Node tests.
import * as THREE from 'three';
import { makeRng } from '../core/math.js';

const _e = new THREE.Euler(0, 0, 0, 'YXZ'), _q = new THREE.Quaternion(), _v = new THREE.Vector3();
const _m = new THREE.Matrix4(), _ax = new THREE.Vector3(), _ay = new THREE.Vector3(), _az = new THREE.Vector3();

/**
 * Loft along the Z axis: the convex hull of a few cross-section rings.
 * sections: [{ z, x = 0, y = 0, w, h (half extents), n = 6 (ring points), pow = 2 (2 ellipse .. 5 boxy), top = 1, bot = 1
 *              (scale of the upper / lower half), flat (no ridge vertex on the centre line: flat top and bottom) }]
 * o: { jitter = 0.03 (fraction of the half extents), seed, capF, capB (m: extra nose / tail point beyond the first /
 *      last ring, at that ring's centre) }.  Keep the total at <= 24 points.
 */
export function loft(sections, o = {}) {
  const rng = makeRng(o.seed ?? 1), jit = o.jitter ?? 0.03, out = [];
  for (let k = 0; k < sections.length; k++) {
    const s = sections[k], n = s.n ?? 6, pw = 2 / (s.pow ?? 2), cx = s.x ?? 0, cy = s.y ?? 0;
    const a0 = Math.PI / 2 + (s.flat ? Math.PI / n : 0);
    for (let i = 0; i < n; i++) {
      const a = a0 + (i / n) * Math.PI * 2, c = Math.cos(a), sn = Math.sin(a);
      const x = Math.sign(c) * Math.pow(Math.abs(c), pw) * s.w, y = Math.sign(sn) * Math.pow(Math.abs(sn), pw) * s.h * (sn > 0 ? s.top ?? 1 : s.bot ?? 1);
      out.push(cx + x * (1 + jit * (rng() * 2 - 1)), cy + y * (1 + jit * (rng() * 2 - 1)), s.z + (rng() * 2 - 1) * jit * Math.min(s.w, s.h));
    }
  }
  const f = sections[0], b = sections[sections.length - 1];
  if (o.capF) out.push(f.x ?? 0, (f.y ?? 0) + (o.capFy ?? 0), f.z - Math.sign(b.z - f.z || 1) * o.capF);
  if (o.capB) out.push(b.x ?? 0, (b.y ?? 0) + (o.capBy ?? 0), b.z + Math.sign(b.z - f.z || 1) * o.capB);
  return out;
}

/**
 * Thin plate: a convex 2D outline [[x, y], ...] in the XY plane, thickness t along Z (centred on z = 0).
 * o: { bow (m: the edges at max |x| bend toward +Z, so the convex face looks along -Z), bowY (same along y),
 *      edge = 1 (thickness scale at the outline: < 1 thins the rim to a blade edge) }.  <= 12 outline points.
 */
export function sheet(outline, t, o = {}) {
  const out = [], bow = o.bow ?? 0, bowY = o.bowY ?? 0, edge = o.edge ?? 1;
  let mx = 1e-6, my = 1e-6, cx = 0, cy = 0;
  for (const p of outline) { mx = Math.max(mx, Math.abs(p[0])); my = Math.max(my, Math.abs(p[1])); cx += p[0] / outline.length; cy += p[1] / outline.length; }
  for (const p of outline) {
    const zc = bow * (p[0] / mx) * (p[0] / mx) + bowY * (p[1] / my) * (p[1] / my);
    out.push(p[0], p[1], zc - t * 0.5 * edge, p[0], p[1], zc + t * 0.5 * edge);
  }
  if (edge < 1) out.push(cx, cy, -t * 0.5, cx, cy, t * 0.5);          // full thickness at the centre only
  return out;
}

/** Rotate (Euler YXZ, radians), scale and move a point cloud (returns a new list). */
export function place(points, at = null, rot = null, s = 1) {
  const o = new Array(points.length);
  if (rot) _q.setFromEuler(_e.set(rot[0], rot[1], rot[2])); else _q.identity();
  for (let i = 0; i < points.length; i += 3) {
    _v.set(points[i], points[i + 1], points[i + 2]).multiplyScalar(s).applyQuaternion(_q);
    o[i] = _v.x + (at ? at[0] : 0); o[i + 1] = _v.y + (at ? at[1] : 0); o[i + 2] = _v.z + (at ? at[2] : 0);
  }
  return o;
}

/** One entry of a defineCompound parts list. o: { s, shade, detail, round, rough, soft, freq, seed }. */
export function part(pts, at = null, rot = null, o = null) { return { pts, at: at || [0, 0, 0], rot: rot || [0, 0, 0], ...o }; }

/** Mirror a parts list across the YZ plane (x -> -x): the other side's variant of a compound. */
export function mirrorParts(parts) {
  return parts.map((p) => {
    const src = typeof p.pts === 'function' ? p.pts() : p.pts, pts = src.slice();
    for (let i = 0; i < pts.length; i += 3) pts[i] = -pts[i];
    return { ...p, pts, at: [-p.at[0], p.at[1], p.at[2]], rot: [p.rot[0], -p.rot[1], -p.rot[2]] };
  });
}

/** Euler [rx, ry, 0] (YXZ) that turns the generator axis +Y (shards) toward (x, y, z). */
export function toY(x, y, z) {
  const l = Math.hypot(x, y, z) || 1;
  return [Math.acos(Math.max(-1, Math.min(1, y / l))), Math.atan2(x, z), 0];
}
/** Same for generators that extend along -Y (prisms). */
export function toNegY(x, y, z) { return toY(-x, -y, -z); }

/** Euler [rx, ry, rz] (YXZ): generator +Y toward dir [x, y, z], its -Z face toward out [x, y, z] (made perpendicular). */
export function aim(dir, out) {
  _ay.set(dir[0], dir[1], dir[2]).normalize();
  _az.set(-out[0], -out[1], -out[2]);
  _az.addScaledVector(_ay, -_az.dot(_ay));
  if (_az.lengthSq() < 1e-8) { _az.set(0, 0, 1); _az.addScaledVector(_ay, -_az.dot(_ay)); if (_az.lengthSq() < 1e-8) _az.set(1, 0, 0); }
  _az.normalize();
  _ax.crossVectors(_ay, _az);
  _e.setFromRotationMatrix(_m.makeBasis(_ax, _ay, _az), 'YXZ');
  return [_e.x, _e.y, _e.z];
}

/**
 * Flat keeled leaf pointing +Y from the origin (widest at `belly` of its length, keel ridge on the -Z face):
 * fur locks, feathers, scales. w = half width, t = half thickness. o: { belly = 0.36, lean = 0, jitter = 0.1, seed }
 */
export function lock(len, w, t, o = {}) {
  const rng = makeRng(o.seed ?? 1), j = o.jitter ?? 0.1, y1 = len * (o.belly ?? 0.36), r = () => 1 + j * (rng() * 2 - 1);
  return [
    -0.55 * w * r(), 0, 0, 0.55 * w * r(), 0, 0, 0, 0, -0.55 * t, 0, 0, 0.45 * t,
    -w * r(), y1 * r(), 0, w * r(), y1 * r(), 0, 0, y1, -t * r(), 0, y1, 0.6 * t,
    (o.lean ?? 0) * len, len, 0, 0, -0.08 * len, 0,
  ];
}

/** n parts from fn(i, t = i / (n - 1)). */
export function fan(n, fn) { const out = []; for (let i = 0; i < n; i++) { const p = fn(i, n > 1 ? i / (n - 1) : 0); if (p) out.push(p); } return out; }
