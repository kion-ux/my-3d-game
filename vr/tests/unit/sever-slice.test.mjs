// Unit tests for src/sever/slice.js (mesh slicer for dismemberment). Run: timeout 120 node tests/unit/sever-slice.test.mjs
import * as THREE from 'three';
import { sliceMesh, meshVolume } from '../../src/sever/slice.js';

let failed = 0, passed = 0;
function check(cond, msg) { if (cond) passed++; else { failed++; console.error('  FAIL:', msg); } }
function section(name) { console.log(`- ${name}`); }
function mulberry(seed) {
  let s = seed >>> 0;
  return () => { s = (s + 0x6d2b79f5) >>> 0; let t = s; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; };
}

/** three.js geometry -> slicer mesh (non-indexed geometries get a trivial index; groups kept). */
function meshOf(geo) {
  const p = geo.attributes.position.array, n = geo.attributes.normal?.array, uv = geo.attributes.uv?.array;
  const count = geo.attributes.position.count;
  let idx = geo.index ? geo.index.array : null;
  if (!idx) { idx = new Uint32Array(count); for (let i = 0; i < count; i++) idx[i] = i; }
  return { positions: new Float32Array(p), normals: n ? new Float32Array(n) : null, uvs: uv ? new Float32Array(uv) : null,
    indices: new Uint32Array(idx), parts: new Uint8Array(count), groups: geo.groups.length ? geo.groups.map((g) => ({ ...g })) : null };
}

/** Closed + consistently oriented: after welding positions, every directed edge has exactly one opposite twin. */
function closedManifold(c, tol = 1e-4) {
  const P = c.positions, I = c.indices, inv = 1 / tol, ids = new Map(), w = new Int32Array(P.length / 3);
  for (let i = 0; i < w.length; i++) {
    const k = Math.round(P[i * 3] * inv) + ',' + Math.round(P[i * 3 + 1] * inv) + ',' + Math.round(P[i * 3 + 2] * inv);
    let id = ids.get(k); if (id === undefined) { id = ids.size; ids.set(k, id); } w[i] = id;
  }
  const E = new Map();
  for (let t = 0; t < I.length; t += 3) {
    const a = w[I[t]], b = w[I[t + 1]], d = w[I[t + 2]];
    if (a === b || b === d || a === d) continue;                 // welded slivers
    for (const [x, y] of [[a, b], [b, d], [d, a]]) { const k = x * 1e7 + y; E.set(k, (E.get(k) || 0) + 1); }
  }
  let bad = 0;
  for (const [k, cnt] of E) {
    const x = Math.floor(k / 1e7), y = k - x * 1e7;
    if ((E.get(y * 1e7 + x) || 0) !== cnt) bad++;
  }
  return bad;
}
function finite(c) {
  for (const arr of [c.positions, c.normals, c.uvs]) for (let i = 0; i < arr.length; i++) if (!Number.isFinite(arr[i])) return false;
  for (const v of c.centroid) if (!Number.isFinite(v)) return false;
  return Number.isFinite(c.volume);
}
const plane = (nx, ny, nz, px, py, pz) => { const l = Math.hypot(nx, ny, nz); nx /= l; ny /= l; nz /= l; return { nx, ny, nz, d: -(nx * px + ny * py + nz * pz) }; };
const sumVol = (r) => [...r.pos, ...r.neg].reduce((s, c) => s + c.volume, 0);

function testCut(name, mesh, pl, expPos, expNeg, opts) {
  const V0 = Math.abs(meshVolume(mesh.positions, mesh.indices));
  const r = sliceMesh(mesh, pl, opts);
  if (expPos != null) check(r.pos.length === expPos, `${name}: pos components ${r.pos.length} != ${expPos}`);
  if (expNeg != null) check(r.neg.length === expNeg, `${name}: neg components ${r.neg.length} != ${expNeg}`);
  for (const c of [...r.pos, ...r.neg]) {
    const bad = closedManifold(c);
    check(bad === 0, `${name}: side ${c.side} component not closed (${bad} unmatched edges, ${c.tris} tris)`);
    check(finite(c), `${name}: NaN in output`);
    check(c.hullPoints.length >= 12, `${name}: hull points`);
    for (const g of c.groups) check(g.start % 3 === 0 && g.count % 3 === 0 && g.start + g.count <= c.indices.length, `${name}: bad group`);
  }
  const err = Math.abs(sumVol(r) - V0) / V0;
  check(err < 0.01, `${name}: volume ${sumVol(r).toFixed(5)} vs ${V0.toFixed(5)} (${(err * 100).toFixed(2)} %)`);
  return r;
}

// ------------------------------------------------------------------ convex
section('convex: box and sphere');
{
  const box = meshOf(new THREE.BoxGeometry(1, 2, 0.5));
  const r = testCut('box', box, plane(0.3, 1, 0.2, 0, 0.1, 0), 1, 1);
  check(r.pos[0].capTris > 0 && r.neg[0].capTris > 0, 'box: caps present on both sides');
  const capG = r.pos[0].groups.find((g) => g.materialIndex === 6);
  check(!!capG, 'box: cap material group = max material + 1 (6)');
  const sph = meshOf(new THREE.SphereGeometry(0.5, 32, 24));
  testCut('sphere', sph, plane(1, 0.2, 0, 0.1, 0, 0), 1, 1);
  testCut('sphere-miss', sph, plane(0, 1, 0, 0, 2, 0), 0, 1);
  // cap normals point away from each part
  const rs = sliceMesh(sph, plane(0, 1, 0, 0, 0, 0));
  const c = rs.pos[0]; let ok = true;
  const g = c.groups.find((q) => q.materialIndex === 1);
  for (let k = g.start; k < g.start + g.count; k++) if (c.normals[c.indices[k] * 3 + 1] > -0.99) ok = false;
  check(ok, 'positive cap normals = -n');
}

// ------------------------------------------------------------------ concave
section('concave: star prism, torus (2 loops / annulus), two-legged arch (2 components)');
{
  const star = new THREE.Shape();
  for (let i = 0; i < 10; i++) { const a = (i / 10) * Math.PI * 2, r = i % 2 ? 0.2 : 0.5; i ? star.lineTo(Math.cos(a) * r, Math.sin(a) * r) : star.moveTo(r, 0); }
  const starMesh = meshOf(new THREE.ExtrudeGeometry(star, { depth: 0.4, bevelEnabled: false }));
  testCut('star-across', starMesh, plane(0, 0, 1, 0, 0, 0.2), 1, 1);
  testCut('star-arms', starMesh, plane(1, 0, 0, 0.3, 0, 0), null, 1);   // cuts through the arms: several pos pieces
  const torus = meshOf(new THREE.TorusGeometry(0.5, 0.15, 16, 48));
  const rt = testCut('torus-annulus', torus, plane(0, 0, 1, 0, 0, 0), 1, 1);
  check(rt.loops === 2, `torus annulus: 2 cap loops (got ${rt.loops})`);
  const rt2 = testCut('torus-two-loops', torus, plane(1, 0, 0, 0, 0, 0), 1, 1);
  check(rt2.loops === 2, `torus x-cut: 2 cap loops (got ${rt2.loops})`);
  testCut('torus-tip', torus, plane(1, 0, 0, 0.5, 0, 0), 1, 1);
  // arch: two legs joined at the top; a horizontal cut below the bridge gives two leg components
  const arch = new THREE.Shape();
  arch.moveTo(-0.5, 0); arch.lineTo(-0.2, 0); arch.lineTo(-0.2, 0.7); arch.lineTo(0.2, 0.7); arch.lineTo(0.2, 0);
  arch.lineTo(0.5, 0); arch.lineTo(0.5, 1); arch.lineTo(-0.5, 1); arch.lineTo(-0.5, 0);
  const archMesh = meshOf(new THREE.ExtrudeGeometry(arch, { depth: 0.3, bevelEnabled: false }));
  testCut('arch-legs', archMesh, plane(0, 1, 0, 0, 0.4, 0), 1, 2);
  testCut('arch-legs-oblique', archMesh, plane(0.2, 1, 0.1, 0, 0.4, 0.15), 1, 2);
  // nested: torus inside a hollow? -> sphere with an inner (inverted) sphere = shell: annulus cap (hole)
  const outer = new THREE.SphereGeometry(0.5, 24, 16), inner = new THREE.SphereGeometry(0.3, 24, 16);
  const ip = inner.index.array; for (let i = 0; i < ip.length; i += 3) { const t = ip[i + 1]; ip[i + 1] = ip[i + 2]; ip[i + 2] = t; }
  const mo = meshOf(outer), mi = meshOf(inner);
  const shell = {
    positions: new Float32Array([...mo.positions, ...mi.positions]), normals: new Float32Array([...mo.normals, ...mi.normals]),
    uvs: new Float32Array([...mo.uvs, ...mi.uvs]), parts: new Uint8Array(mo.parts.length + mi.parts.length),
    indices: new Uint32Array([...mo.indices, ...Array.from(mi.indices, (v) => v + mo.positions.length / 3)]), groups: null,
  };
  const rsh = testCut('hollow-shell', shell, plane(0, 1, 0, 0, 0.05, 0), 1, 1, { mergeContained: false });
  check(rsh.loops === 2, 'hollow shell: outer + hole loops');
}

// ------------------------------------------------------------------ fuzz
section('fuzz: 300 random planes over sphere / torus / arch / box');
{
  const rnd = mulberry(1234);
  const meshes = [
    meshOf(new THREE.SphereGeometry(0.4, 20, 14)), meshOf(new THREE.TorusGeometry(0.4, 0.12, 12, 32)),
    meshOf(new THREE.BoxGeometry(0.6, 1.2, 0.3)), meshOf(new THREE.CapsuleGeometry(0.15, 0.6, 6, 12)),
  ];
  let nanFree = true, closed = true, volOk = true, worst = 0;
  for (let i = 0; i < 300; i++) {
    const m = meshes[i % meshes.length];
    const pl = plane(rnd() - 0.5, rnd() - 0.5, rnd() - 0.5, (rnd() - 0.5) * 0.6, (rnd() - 0.5) * 0.6, (rnd() - 0.5) * 0.6);
    const r = sliceMesh(m, pl);
    const V0 = Math.abs(meshVolume(m.positions, m.indices));
    for (const c of [...r.pos, ...r.neg]) {
      if (!finite(c)) nanFree = false;
      if (closedManifold(c) !== 0) closed = false;
    }
    const e = Math.abs(sumVol(r) - V0) / V0; worst = Math.max(worst, e);
    if (e > 0.01) volOk = false;
  }
  check(nanFree, 'fuzz: no NaN');
  check(closed, 'fuzz: all components closed');
  check(volOk, `fuzz: volume within 1 % (worst ${(worst * 100).toFixed(3)} %)`);
}

// ------------------------------------------------------------------ re-cut chain (pieces of pieces)
section('re-cut: 6 successive cuts of the pieces stay closed');
{
  const rnd = mulberry(99);
  let parts = [meshOf(new THREE.CapsuleGeometry(0.2, 1.0, 8, 16))];
  const V0 = Math.abs(meshVolume(parts[0].positions, parts[0].indices));
  for (let k = 0; k < 6; k++) {
    const next = [];
    for (const p of parts) {
      const c = [p.positions[0], 0, 0];
      const r = sliceMesh(p, plane(rnd() - 0.5, rnd() - 0.5, rnd() - 0.5, (rnd() - 0.5) * 0.3, (rnd() - 0.5) * 0.8, (rnd() - 0.5) * 0.3), { capMaterial: 1 });
      for (const q of [...r.pos, ...r.neg]) { check(closedManifold(q) === 0, `re-cut ${k}: closed`); next.push(q); }
    }
    parts = next;
  }
  const V = parts.reduce((s, c) => s + c.volume, 0);
  check(Math.abs(V - V0) / V0 < 0.01, `re-cut: volume kept (${parts.length} pieces, ${(100 * Math.abs(V - V0) / V0).toFixed(3)} %)`);
}

// ------------------------------------------------------------------ timing
section('timing');
{
  const big = meshOf(new THREE.SphereGeometry(0.5, 124, 122));        // ~30k triangles
  const T = big.indices.length / 3;
  sliceMesh(big, plane(0.2, 1, 0.1, 0, 0.01, 0));                    // warm-up (JIT + weld cache)
  const times = [];
  for (let i = 0; i < 9; i++) times.push(sliceMesh(big, plane(Math.sin(i), 1, Math.cos(i), 0, 0.02 * i - 0.08, 0)).ms);
  times.sort((a, b) => a - b);
  console.log(`  ${T} triangles: median ${times[4].toFixed(2)} ms, max ${times[8].toFixed(2)} ms`);
  check(times[4] < 16, `30k-tri slice median ${times[4].toFixed(2)} ms (target <= ~8 ms)`);
}

console.log(`\n${passed} passed, ${failed} failed`);
process.exit(failed ? 1 : 0);
