// Unit tests for src/destruct/Convex.js (pure geometry). Run: timeout 60 node tests/unit/convex.test.mjs
import {
  hull, makeShape, boxShape, sliceShape, shatterShape, volumeCentroid, minWidth, writeRender, countCutFaces,
  MAX_POINTS, MAX_VERTS, MIN_THICKNESS,
} from '../../src/destruct/Convex.js';

let failed = 0, passed = 0;
function check(cond, msg) {
  if (cond) passed++;
  else { failed++; console.error('  FAIL:', msg); }
}
function section(name) { console.log(`- ${name}`); }

function mulberry(seed) {
  let s = seed >>> 0;
  return () => {
    s = (s + 0x6d2b79f5) >>> 0; let t = s;
    t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

/** Every vertex must lie behind (or on) every face plane: the hull is convex and outward oriented. */
function isConvex(shape, tol = 1e-3) {
  const { pts, n, tris, t } = shape;
  for (let f = 0; f < t; f++) {
    const a = tris[f * 3] * 3, b = tris[f * 3 + 1] * 3, c = tris[f * 3 + 2] * 3;
    const ux = pts[b] - pts[a], uy = pts[b + 1] - pts[a + 1], uz = pts[b + 2] - pts[a + 2];
    const vx = pts[c] - pts[a], vy = pts[c + 1] - pts[a + 1], vz = pts[c + 2] - pts[a + 2];
    let nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
    const l = Math.hypot(nx, ny, nz);
    if (l < 1e-12) continue;
    nx /= l; ny /= l; nz /= l;
    for (let i = 0; i < n; i++) {
      const d = nx * (pts[i * 3] - pts[a]) + ny * (pts[i * 3 + 1] - pts[a + 1]) + nz * (pts[i * 3 + 2] - pts[a + 2]);
      if (d > tol) return false;
    }
  }
  return true;
}

/** Signed distance range of a shape's points (in the parent frame, using its offset) to a plane. */
function sideRange(shape, nx, ny, nz, d) {
  let lo = Infinity, hi = -Infinity;
  for (let i = 0; i < shape.n; i++) {
    const x = shape.pts[i * 3] + shape.ox, y = shape.pts[i * 3 + 1] + shape.oy, z = shape.pts[i * 3 + 2] + shape.oz;
    const s = nx * x + ny * y + nz * z + d;
    lo = Math.min(lo, s); hi = Math.max(hi, s);
  }
  return [lo, hi];
}

const t0 = performance.now();

section('hull basics');
{
  const cube = boxShape(2, 1, 0.5);
  check(cube && cube.n === 8 && cube.t === 12, `box hull 8 verts / 12 tris (got ${cube?.n}/${cube?.t})`);
  check(Math.abs(cube.volume - 1) < 1e-9, `box volume 1 (got ${cube.volume})`);
  check(isConvex(cube), 'box convex');
  check(Math.abs(minWidth(cube) - 0.5) < 1e-6, 'box min width 0.5');
  // interior + duplicate points are dropped
  const pts = [];
  for (const p of [[0, 0, 0], [1, 0, 0], [0, 1, 0], [0, 0, 1], [0.1, 0.1, 0.1], [0.2, 0.2, 0.2], [1, 0, 0], [1.00001, 0, 0]]) pts.push(...p);
  const h = hull(pts);
  check(h && h.n === 4 && h.t === 4, `tetra hull with interior/duplicate points (got ${h?.n}/${h?.t})`);
  check(hull([0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 1, 0]) === null, 'flat point set -> null');
  check(hull([0, 0, 0, 1, 1, 1, 2, 2, 2, 3, 3, 3]) === null, 'collinear point set -> null');
  // random clouds
  const rng = mulberry(7);
  let okAll = true;
  for (let k = 0; k < 200; k++) {
    const n = 4 + Math.floor(rng() * 60), arr = [];
    for (let i = 0; i < n; i++) arr.push(rng() * 2 - 1, rng() * 2 - 1, rng() * 2 - 1);
    const hh = hull(arr);
    if (!hh) continue;
    const s = { pts: hh.pts, n: hh.n, tris: hh.tris, t: hh.t };
    if (!isConvex(s) || hh.t !== 2 * hh.n - 4) okAll = false;
    // every input point inside
    for (let i = 0; i < n && okAll; i++) {
      for (let f = 0; f < hh.t; f++) {
        const a = hh.tris[f * 3] * 3, b = hh.tris[f * 3 + 1] * 3, c = hh.tris[f * 3 + 2] * 3, P = hh.pts;
        const ux = P[b] - P[a], uy = P[b + 1] - P[a + 1], uz = P[b + 2] - P[a + 2];
        const vx = P[c] - P[a], vy = P[c + 1] - P[a + 1], vz = P[c + 2] - P[a + 2];
        let nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx; const l = Math.hypot(nx, ny, nz); nx /= l; ny /= l; nz /= l;
        if (nx * (arr[i * 3] - P[a]) + ny * (arr[i * 3 + 1] - P[a + 1]) + nz * (arr[i * 3 + 2] - P[a + 2]) > 1e-3) { okAll = false; break; }
      }
    }
  }
  check(okAll, 'random clouds: convex, closed (F = 2V - 4), contain all inputs');
}

section('slice: volume conservation, sides, convexity, cut faces');
{
  const rng = mulberry(42);
  let worst = 0, sidesOk = true, convexOk = true, cutsOk = true, n = 0;
  for (let k = 0; k < 300; k++) {
    const s = boxShape(0.5 + rng() * 2, 0.5 + rng() * 2, 0.2 + rng());
    const nx = rng() * 2 - 1, ny = rng() * 2 - 1, nz = rng() * 2 - 1, l = Math.hypot(nx, ny, nz);
    const d = (rng() - 0.5) * 0.4;
    const r = sliceShape(s, nx / l, ny / l, nz / l, d);
    if (!r.cut || !r.pos || !r.neg) continue;
    n++;
    const err = Math.abs(r.pos.volume + r.neg.volume - s.volume) / s.volume;
    worst = Math.max(worst, err);
    const [plo] = sideRange(r.pos, nx / l, ny / l, nz / l, d);
    const [, nhi] = sideRange(r.neg, nx / l, ny / l, nz / l, d);
    if (plo < -1e-4 || nhi > 1e-4) sidesOk = false;
    if (!isConvex(r.pos) || !isConvex(r.neg)) convexOk = false;
    if (countCutFaces(r.pos) < 1 || countCutFaces(r.neg) < 1) cutsOk = false;
  }
  check(n > 200, `enough valid slices (${n})`);
  check(worst < 0.01, `volume conserved within 1% (worst ${(worst * 100).toFixed(4)}%)`);
  check(sidesOk, 'each half on the correct side of the plane');
  check(convexOk, 'both halves convex');
  check(cutsOk, 'each half has at least one cut face');
  // centroid: recentred
  const s = boxShape(1, 1, 1);
  const r = sliceShape(s, 0, 1, 0, -0.1);
  const c = [0, 0, 0];
  volumeCentroid(r.pos.pts, r.pos.n, r.pos.tris, r.pos.t, c);
  check(Math.hypot(...c) < 1e-6, 'half recentred on its centroid');
  check(Math.abs(r.pos.oy - 0.3) < 1e-6 && Math.abs(r.neg.oy + 0.2) < 1e-6, `half offsets (${r.pos.oy.toFixed(4)}, ${r.neg.oy.toFixed(4)})`);
  check(r.pos.k === 1 && r.neg.k === 1, 'cut plane recorded on both halves');
  // a plane missing the body
  const miss = sliceShape(s, 0, 1, 0, -2);
  check(!miss.cut, 'plane outside the body -> no cut');
}

section('repeated slicing keeps point caps and cut faces');
{
  const rng = mulberry(3);
  let shape = boxShape(1.5, 1.2, 1.0);
  let maxN = 0, maxV = 0, cutFaceOk = true, slices = 0, vol0 = shape.volume, removed = 0;
  for (let k = 0; k < 120; k++) {
    const nx = rng() * 2 - 1, ny = rng() * 2 - 1, nz = rng() * 2 - 1, l = Math.hypot(nx, ny, nz);
    const d = (rng() - 0.5) * shape.radius * 0.5;
    const r = sliceShape(shape, nx / l, ny / l, nz / l, d);
    if (!r.cut || !r.pos || !r.neg) continue;
    slices++;
    const keep = r.pos.volume > r.neg.volume ? r.pos : r.neg;
    removed += (r.pos.volume > r.neg.volume ? r.neg : r.pos).volume;
    maxN = Math.max(maxN, r.pos.n, r.neg.n);
    maxV = Math.max(maxV, r.pos.t * 3, r.neg.t * 3);
    if (countCutFaces(keep) < 1) cutFaceOk = false;
    shape = keep;
    if (shape.volume < 0.02) break;
  }
  check(slices > 10, `many successive slices (${slices})`);
  check(maxN <= MAX_POINTS, `point count capped at ${MAX_POINTS} (max seen ${maxN})`);
  check(maxV <= MAX_VERTS, `render vertices fit the slot (${maxV} <= ${MAX_VERTS})`);
  check(cutFaceOk, 'cut faces survive repeated slicing');
  check(Math.abs(shape.volume + removed - vol0) / vol0 < 0.03, `total volume conserved through ${slices} slices within 3% (${((shape.volume + removed) / vol0 * 100).toFixed(2)}%)`);
  check(isConvex(shape, 2e-3), 'still convex after repeated slicing');
}

section('slivers');
{
  const s = boxShape(1, 1, 1);
  const r = sliceShape(s, 0, 1, 0, -0.49);        // 1 cm slab on top
  check(r.cut && r.pos === null && r.posThin && r.neg !== null, 'thin side (1 cm) -> null + flagged thin, other side valid');
  const r2 = sliceShape(boxShape(0.1, 0.1, 0.1), 1, 0, 0, 0);   // two 0.0005 m^3 halves
  check(r2.cut && !r2.pos && !r2.neg, 'tiny volumes -> both null (particle burst)');
  const r3 = sliceShape(s, 0, 1, 0, -0.5 + MIN_THICKNESS * 1.5);
  check(r3.pos && r3.neg, 'slice 3 cm from the face is kept (thicker than MIN_THICKNESS, big enough volume)');
}

section('shatter');
{
  const rng = mulberry(11);
  let worst = 0, allConvex = true, minCount = 99;
  for (let k = 0; k < 40; k++) {
    const s = boxShape(0.6 + rng(), 0.6 + rng(), 0.4 + rng());
    const frags = shatterShape(s, [0.1, 0.05, 0], 6, rng);
    minCount = Math.min(minCount, frags.length);
    const sum = frags.reduce((a, f) => a + f.volume, 0);
    worst = Math.max(worst, Math.abs(sum - s.volume) / s.volume);
    for (const f of frags) if (!isConvex(f, 2e-3)) allConvex = false;
    // fragments placed inside the original box
    for (const f of frags) for (let i = 0; i < f.n; i++) {
      const x = f.pts[i * 3] + f.ox;
      if (Math.abs(x) > s.radius + 1e-3) allConvex = false;
    }
  }
  check(minCount >= 4, `shatter produces several fragments (min ${minCount})`);
  check(worst < 0.02, `fragment volumes sum to the original within 2% (worst ${(worst * 100).toFixed(3)}%)`);
  check(allConvex, 'fragments convex and inside the original');
}

section('render data');
{
  const s = boxShape(1, 1, 1);
  const r = sliceShape(s, 0.3, 1, 0.2, 0.05);
  const n = r.pos.t * 3, pos = new Float32Array(n * 3), nrm = new Float32Array(n * 3), col = new Float32Array(n * 3);
  const v = writeRender(r.pos, 1.5, 1.4, 1.3, pos, nrm, col);
  check(v === n, 'vertex count = 3 * triangles');
  let cutTris = 0;
  for (let i = 0; i < v; i += 3) if (col[i * 3] === 1.5) cutTris++;
  check(cutTris >= 1, `cut face triangles coloured (${cutTris})`);
  let unit = true;
  for (let i = 0; i < v; i++) if (Math.abs(Math.hypot(nrm[i * 3], nrm[i * 3 + 1], nrm[i * 3 + 2]) - 1) > 1e-4) unit = false;
  check(unit, 'unit flat normals');
}

section('performance');
{
  const rng = mulberry(5);
  const shapes = [];
  for (let i = 0; i < 50; i++) shapes.push(boxShape(0.5 + rng(), 0.5 + rng(), 0.5 + rng()));
  const ta = performance.now();
  let cnt = 0;
  for (let it = 0; it < 4; it++) for (const s of shapes) {
    const nx = rng() * 2 - 1, ny = rng() * 2 - 1, nz = rng() * 2 - 1, l = Math.hypot(nx, ny, nz);
    const r = sliceShape(s, nx / l, ny / l, nz / l, (rng() - 0.5) * 0.2);
    if (r.pos && r.neg) { const r2 = sliceShape(r.pos, ny / l, nz / l, nx / l, 0); cnt += r2.cut ? 2 : 1; }
  }
  const ms = (performance.now() - ta) / cnt;
  console.log(`  ${ms.toFixed(3)} ms per slice (warm, Node)`);
  check(ms < 0.5, 'slice under 0.5 ms');
}

console.log(`${failed ? 'FAIL' : 'PASS'} convex unit tests: ${passed} passed, ${failed} failed (${(performance.now() - t0).toFixed(0)} ms)`);
process.exit(failed ? 1 : 0);
