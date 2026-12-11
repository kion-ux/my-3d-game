// Unit tests for the render-only decoration of convex shapes (src/destruct/Convex.js: setDeco, sliceShape's split,
// renderVerts / writeRender). Run: timeout 60 node tests/unit/deco.test.mjs
import { makeShape, sliceShape, shatterShape, setDeco, renderVerts, writeRender, SLOT_TRIS, MAX_VERTS } from '../../src/destruct/Convex.js';

let failed = 0, passed = 0;
function check(cond, msg) {
  if (cond) passed++;
  else { failed++; console.error('  FAIL:', msg); }
}
function section(name) { console.log(`- ${name}`); }

/** n-sided prism (a trunk): radius r, from y0 to y1, around the Y axis. */
function prism(n, r, y0, y1) {
  const out = [];
  for (const y of [y0, y1]) for (let i = 0; i < n; i++) { const a = (i * 2 * Math.PI) / n; out.push(Math.cos(a) * r, y, Math.sin(a) * r); }
  return out;
}

/** Decoration spec: `ng` groups of `per` triangles; group g is a spike anchored on the foot at angle a, reaching up to `top`. */
function spikes(ng, per, r, top, foot = 0) {
  const p = [], c = [], ge = [], ga = [];
  for (let g = 0; g < ng; g++) {
    const a = (g * 2 * Math.PI) / ng, ca = Math.cos(a), sa = Math.sin(a);
    for (let k = 0; k < per; k++) {
      const w = 0.05 + 0.01 * k;
      p.push(ca * r - sa * w, foot, sa * r + ca * w, ca * (r + 0.3), foot, sa * (r + 0.3), ca * r * 0.95, top, sa * r * 0.95);
      c.push(1, 1, 1, 0.8, 0.8, 0.8, 1.2, 1.2, 1.2);
    }
    ge.push(p.length / 9);
    ga.push(ca * r * 0.9, foot + 0.1, sa * r * 0.9);
  }
  return { p, c, ge, ga };
}

/** Every drawn decoration vertex of `sh` (in its own frame) on the kept side of plane (n, d) given in the parent frame. */
function maxAcross(sh, n, d, sg) {
  let worst = -Infinity;
  const D = sh.deco;
  if (!D) return worst;
  const own = !sh.k;                                             // an uncut shape: its own frame is the parent frame
  for (let i = 0; i < D.m * 3; i++) {
    const x = D.p[i * 3] + (own ? 0 : sh.ox), y = D.p[i * 3 + 1] + (own ? 0 : sh.oy), z = D.p[i * 3 + 2] + (own ? 0 : sh.oz);
    worst = Math.max(worst, -sg * (n[0] * x + n[1] * y + n[2] * z + d));
  }
  return worst;
}

section('a low cut clips the root flares at the stump top');
{
  const trunk = makeShape(prism(7, 0.3, -0.3, 3.0), 14);
  setDeco(trunk, spikes(5, 2, 0.3, 0.7, -0.3));
  check(trunk.deco && trunk.deco.m === 10 && trunk.deco.ng === 5, 'deco attached');
  const dc = -(0.3 - trunk.oy);                                 // plane y = 0.3 m (build frame) in the shape's frame
  check(maxAcross(trunk, [0, 1, 0], dc, -1) > 0.3, 'uncut flares reach above the cut height');
  const res = sliceShape(trunk, 0, 1, 0, dc);
  check(res.pos && res.neg, 'trunk cut in two');
  const low = res.neg, up = res.pos;
  check(low.deco && low.deco.ng === 5, `stump keeps the 5 flare groups (got ${low.deco && low.deco.ng})`);
  check(maxAcross(low, [0, 1, 0], dc, -1) <= 1e-4, `stump decoration ends at the cut (top ${maxAcross(low, [0, 1, 0], dc, -1).toFixed(4)} above)`);
  check(!up.deco, 'the upper half gets no flare (anchors below the cut)');
  // clipped groups stay contiguous and consistent
  const D = low.deco;
  check(D.ge[D.ng - 1] === D.m && D.p.length === D.m * 9 && D.c.length === D.m * 9, 'group ends / buffers consistent');
  // colour factors interpolate inside the original range
  let cmin = Infinity, cmax = -Infinity;
  for (let i = 0; i < D.m * 9; i++) { cmin = Math.min(cmin, D.c[i]); cmax = Math.max(cmax, D.c[i]); }
  check(cmin >= 0.8 - 1e-6 && cmax <= 1.2 + 1e-6, 'clipped colour factors interpolated');
  // the winding of a clipped triangle matches its parent: normals still point away from the trunk axis
  let inward = 0;
  for (let f = 0; f < D.m; f++) {
    const a = f * 9, P = D.p;
    const ux = P[a + 3] - P[a], uy = P[a + 4] - P[a + 1], uz = P[a + 5] - P[a + 2], wx = P[a + 6] - P[a], wy = P[a + 7] - P[a + 1], wz = P[a + 8] - P[a + 2];
    const nx = uy * wz - uz * wy, nz = ux * wy - uy * wx, l = Math.hypot(nx, uz * wx - ux * wz, nz);
    if (l < 1e-9) continue;
    const gx = (P[a] + P[a + 3] + P[a + 6]) / 3 + low.ox, gz = (P[a + 2] + P[a + 5] + P[a + 8]) / 3 + low.oz;
    if (nx * gx + nz * gz < -1e-9) inward++;
  }
  check(inward === 0 || inward === D.m, 'winding preserved (one consistent orientation)');
}

section('a cut above the decoration keeps it whole');
{
  const trunk = makeShape(prism(7, 0.3, -0.3, 3.0), 14);
  setDeco(trunk, spikes(5, 2, 0.3, 0.7, -0.3));
  const res = sliceShape(trunk, 0, 1, 0, -(1.1 - trunk.oy));
  check(res.neg && res.neg.deco && res.neg.deco.m === 10, `stump below a 1.1 m cut keeps all 10 flare triangles (got ${res.neg && res.neg.deco && res.neg.deco.m})`);
}

section('cut halves never overflow the render slot, and never draw a group in part');
{
  // a leaf mass: many faces, one 3-triangle group per face (hide: the hull is not drawn while uncut)
  const pts = [];
  const n = 22;
  for (let i = 0; i < n; i++) { const u = 1 - (2 * (i + 0.5)) / n, r = Math.sqrt(1 - u * u), a = i * 2.39996; pts.push(Math.cos(a) * r * 1.4, u * 1.0, Math.sin(a) * r * 1.3); }
  const mass = makeShape(pts, n);
  const p = [], ge = [], ga = [];
  for (let f = 0; f < mass.t && (f + 1) * 3 <= SLOT_TRIS; f++) {
    const ia = mass.tris[f * 3] * 3, ib = mass.tris[f * 3 + 1] * 3, ic = mass.tris[f * 3 + 2] * 3, P = mass.pts;
    const gx = (P[ia] + P[ib] + P[ic]) / 3, gy = (P[ia + 1] + P[ib + 1] + P[ic + 1]) / 3, gz = (P[ia + 2] + P[ib + 2] + P[ic + 2]) / 3;
    const T = [gx * 1.25, gy * 1.25, gz * 1.25];
    const A = [P[ia], P[ia + 1], P[ia + 2]], B = [P[ib], P[ib + 1], P[ib + 2]], C = [P[ic], P[ic + 1], P[ic + 2]];
    p.push(...A, ...B, ...T, ...B, ...C, ...T, ...C, ...A, ...T);
    ge.push(p.length / 9); ga.push(gx, gy, gz);
  }
  setDeco(mass, { p, ge, ga, hide: true, local: true });
  check(renderVerts(mass) === mass.deco.m * 3, 'uncut hidden hull: only the tufts are drawn');
  let halves = 0, over = 0, partial = 0;
  for (let k = 0; k < 24; k++) {
    const a = k * 0.7, b = k * 1.3;
    const nx = Math.cos(a) * Math.sin(b + 0.3), ny = Math.cos(b + 0.3), nz = Math.sin(a) * Math.sin(b + 0.3), d = 0.25 * Math.sin(k);
    const res = sliceShape(mass, nx, ny, nz, d);
    for (const sh of [res.pos, res.neg]) {
      if (!sh) continue;
      halves++;
      if (sh.deco && sh.t + sh.deco.m > SLOT_TRIS) over++;
      const v = renderVerts(sh);
      if (v > MAX_VERTS) over++;
      // drawn decoration ends on a group boundary
      if (sh.deco) {
        const dm = v / 3 - sh.t;
        let onB = dm === 0;
        for (let g = 0; g < sh.deco.ng; g++) if (sh.deco.ge[g] === dm) onB = true;
        if (!onB) partial++;
        const pos = new Float32Array(MAX_VERTS * 3), nrm = new Float32Array(MAX_VERTS * 3), col = new Float32Array(MAX_VERTS * 3);
        if (writeRender(sh, 1, 1, 1, pos, nrm, col) !== v) over++;
      }
    }
  }
  check(halves >= 40, `halves made (${halves})`);
  check(over === 0, `no half overflows its slot (${over})`);
  check(partial === 0, `no group drawn in part (${partial})`);
}

section('an overfull uncut shape draws whole groups only');
{
  const box = makeShape([-1, -1, -1, 1, -1, -1, -1, 1, -1, 1, 1, -1, -1, -1, 1, 1, -1, 1, -1, 1, 1, 1, 1, 1], 8);
  setDeco(box, spikes(16, 4, 1.0, 1.4, -1));                   // 64 triangles + 12 hull faces > slot
  const v = renderVerts(box) / 3 - box.t;
  check(v === 60, `drawn decoration = 15 whole groups of 4 (got ${v})`);
}

section('shatter fragments: decoration on the fragment side of every cut');
{
  const trunk = makeShape(prism(7, 0.3, -0.3, 1.2), 14);
  setDeco(trunk, spikes(6, 2, 0.3, 0.9, -0.3));
  let rs = 7;
  const rng = () => { rs = (rs * 16807) % 2147483647; return rs / 2147483647; };
  const frags = shatterShape(trunk, [0, 0, 0], 5, rng);
  let ok = true, total = 0;
  for (const f of frags) {
    if (!f.deco) continue;
    total += f.deco.m;
    for (let j = 0; j < f.k; j++) {
      const n = [f.cuts[j * 4], f.cuts[j * 4 + 1], f.cuts[j * 4 + 2]], d = f.cuts[j * 4 + 3];
      // cut planes are stored in the fragment's own frame (centroid at the origin: its side is sign(d)); every
      // decoration vertex must lie on the fragment's side
      const sg = d >= 0 ? 1 : -1;
      for (let i = 0; i < f.deco.m * 3; i++) {
        const s = n[0] * f.deco.p[i * 3] + n[1] * f.deco.p[i * 3 + 1] + n[2] * f.deco.p[i * 3 + 2] + d;
        if (sg * s < -2e-3) ok = false;
      }
    }
  }
  check(frags.length >= 3, `fragments (${frags.length})`);
  check(ok, 'no fragment decoration crosses one of its cut planes');
  check(total > 0, `some decoration survives (${total} tris)`);
}

console.log(`deco: ${passed} passed, ${failed} failed`);
process.exit(failed ? 1 : 0);
