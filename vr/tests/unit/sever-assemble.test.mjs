// Gore G4: body cut WITH the procedural anatomy (src/sever/assemble.js + slice.js role 'inner' + anatomy.js), on the
// real avatar preset in bind pose: true cross-sections per cut (arm, leg, neck, head, torso horizontal / diagonal),
// bones stay inside their flesh piece, organ spill under the budget with cavity caps, recut of a piece shows the
// sections again, time of slice + assemble vs the body-only slice.
// Run: node tests/unit/sever-assemble.test.mjs
import { loadPreset } from './charglb.mjs';
import { buildAnatomy } from '../../src/sever/anatomy.js';
import { sliceMesh, mergeComponents } from '../../src/sever/slice.js';
import { assemble, CAVITY_TAG } from '../../src/sever/assemble.js';

let passed = 0, failed = 0;
const check = (ok, msg) => { if (ok) passed++; else { failed++; console.log('  FAIL ' + msg); } };
const section = (s) => console.log('# ' + s);

const PARTS = ['head', 'neck', 'chest', 'abdomen', 'pelvis', 'upperArmL', 'forearmL', 'handL', 'upperArmR', 'forearmR', 'handR', 'thighL', 'shinL', 'footL', 'thighR', 'shinR', 'footR'];
const SKIN = 0, CLOTH = 1, FACE = 2, HAIR = 3, ANAT = 4, CAP = 5, CAV = 6;
const ROLES = [null, 'shell', null, 'none', 'inner', null, 'none'];

const asset = loadPreset('kai');
const A = buildAnatomy(asset, 'A');
A.tags = new Uint8Array(A.elements.length); for (const e of A.elements) A.tags[e.id] = e.tissue;

// ---- the body (skin, cloth, face, hair) + the anatomy as one mesh, like bake.js appendAnatomy (bind pose)
function bodyMesh(withAnat) {
  const geos = [asset.geo.skin, asset.geo.cloth, asset.geo.face, asset.geo.hair];
  let n = 0, ni = 0;
  for (const g of geos) { n += g.attributes.position.array.length / 3; ni += g.index.array.length; }
  const na = withAnat ? A.position.length / 3 : 0, nai = withAnat ? A.index.length : 0;
  const P = new Float32Array((n + na) * 3), N = new Float32Array((n + na) * 3), U = new Float32Array((n + na) * 2), PA = new Uint8Array(n + na), E = new Uint16Array(n + na);
  const I = new Uint32Array(ni + nai), groups = [];
  let vo = 0, io = 0;
  geos.forEach((g, gi) => {
    const a = g.attributes, c = a.position.array.length / 3;
    P.set(a.position.array, vo * 3); N.set(a.normal.array, vo * 3); U.set(a.uv.array.subarray(0, c * 2), vo * 2);
    const pa = (a._part || a._PART)?.array; if (pa) PA.set(pa.subarray(0, c), vo);
    const s = io; for (const k of g.index.array) I[io++] = k + vo;
    groups.push({ start: s, count: io - s, materialIndex: gi });
    vo += c;
  });
  if (withAnat) {
    P.set(A.position, vo * 3); N.set(A.normal, vo * 3); U.set(A.uv, vo * 2); PA.set(A.part, vo);
    for (const e of A.elements) E.fill(e.id, vo + e.v0, vo + e.v1);
    const s = io; for (const k of A.index) I[io++] = k + vo;
    groups.push({ start: s, count: io - s, materialIndex: ANAT });
  }
  return { positions: P, normals: N, uvs: U, parts: PA, indices: I, groups, elementOf: withAnat ? E : undefined };
}
const MESH = bodyMesh(true), BODY = bodyMesh(false);
const OPTS = (m) => ({ capMaterial: CAP, capDist: true, fillHoles: true, minVolume: 1e-7, capRoles: ROLES, elementOf: m.elementOf, innerTag: A.tags });
const OPTS0 = { capMaterial: CAP, capDist: true, fillHoles: true, minVolume: 1e-7, capRoles: [null, 'shell', null, 'none'] };

// ---- planes from the part capsules (bind space): through the middle of a part, normal along / across it
function seg(part) {
  const p = PARTS.indexOf(part), o = p * 8, b = asset.partSeg[o] * 3, H = asset.head;
  const a = [H[b] + asset.partSeg[o + 1], H[b + 1] + asset.partSeg[o + 2], H[b + 2] + asset.partSeg[o + 3]];
  const c = [H[b] + asset.partSeg[o + 4], H[b + 1] + asset.partSeg[o + 5], H[b + 2] + asset.partSeg[o + 6]];
  return { a, b: c, mid: [(a[0] + c[0]) / 2, (a[1] + c[1]) / 2, (a[2] + c[2]) / 2], r: asset.partSeg[o + 7] };
}
function plane(n, p) { const l = Math.hypot(n[0], n[1], n[2]); const nx = n[0] / l, ny = n[1] / l, nz = n[2] / l; return { nx, ny, nz, d: -(nx * p[0] + ny * p[1] + nz * p[2]) }; }
const along = (s, f = 0.5) => [s.a[0] + (s.b[0] - s.a[0]) * f, s.a[1] + (s.b[1] - s.a[1]) * f, s.a[2] + (s.b[2] - s.a[2]) * f];
const axis = (s) => [s.b[0] - s.a[0], s.b[1] - s.a[1], s.b[2] - s.a[2]];

const CUTS = [
  { name: 'forearm', pl: plane(axis(seg('forearmL')), along(seg('forearmL'), 0.45)), need: { bone: 2 } },
  { name: 'upper arm', pl: plane(axis(seg('upperArmL')), along(seg('upperArmL'), 0.5)), need: { bone: 1 } },
  { name: 'shin', pl: plane(axis(seg('shinL')), along(seg('shinL'), 0.45)), need: { bone: 2 } },
  { name: 'thigh', pl: plane(axis(seg('thighL')), along(seg('thighL'), 0.5)), need: { bone: 1 } },
  { name: 'neck', pl: plane([0, 1, 0.05], along(seg('neck'), 0.5)), need: { bone: 1 } },
  { name: 'head', pl: plane([0, 1, 0], along(seg('head'), 0.4)), need: { bone: 1, brain: 1 } },
  { name: 'chest horizontal', pl: plane([0, 1, 0], along(seg('chest'), 0.55)), need: { bone: 3, lung: 1 } },
  { name: 'chest diagonal', pl: plane([0.55, 1, 0.15], along(seg('chest'), 0.5)), need: { bone: 3, organ: 2 } },
  { name: 'abdomen', pl: plane([0, 1, -0.1], along(seg('abdomen'), 0.5)), need: { bone: 1, organ: 1 } },
];
const T = { bone: 0, cartilage: 1, brain: 2, heart: 3, lung: 4 };

// the skeleton-aware merge of Sever.js (mergeBySkeleton), same rule
const PARENT = { head: 'neck', neck: 'chest', chest: 'abdomen', abdomen: 'pelvis', pelvis: null, upperArmL: 'chest', forearmL: 'upperArmL', handL: 'forearmL', upperArmR: 'chest', forearmR: 'upperArmR', handR: 'forearmR', thighL: 'pelvis', shinL: 'thighL', footL: 'shinL', thighR: 'pelvis', shinR: 'thighR', footR: 'shinR' };
function merge(comps) {
  if (comps.length < 2) return comps;
  const sets = comps.map((c) => { const s = new Set(); for (let i = 0; i < c.parts.length; i += 7) s.add(c.parts[i]); return s; });
  const adj = (a, b) => a === b || PARENT[PARTS[a]] === PARTS[b] || PARENT[PARTS[b]] === PARTS[a];
  const par = comps.map((_, i) => i), find = (i) => { while (par[i] !== i) i = par[i] = par[par[i]]; return i; };
  for (let i = 0; i < comps.length; i++) for (let j = i + 1; j < comps.length; j++) {
    const a = comps[i], b = comps[j];
    let touch = true;
    for (let k = 0; k < 3 && touch; k++) touch = a.min[k] <= b.max[k] + 0.02 && b.min[k] <= a.max[k] + 0.02;
    if (!touch) continue;
    let linked = false;
    for (const x of sets[i]) { for (const y of sets[j]) if (adj(x, y)) { linked = true; break; } if (linked) break; }
    if (linked) par[find(i)] = find(j);
  }
  const g = new Map(); comps.forEach((c, i) => { const r = find(i); if (!g.has(r)) g.set(r, []); g.get(r).push(c); });
  return [...g.values()].map((l) => mergeComponents(l));
}
function ctxOf(pl, spillMax, near = false) { return { anat: A, capIndex: CAP, anatIndex: ANAT, cavIndex: CAV, plane: pl, spillMax, near, merge }; }
const sideOf = (pl, x, y, z) => pl.nx * x + pl.ny * y + pl.nz * z + pl.d;

section('true cross-sections of the cuts (inner caps per tissue)');
const results = {};
for (const C of CUTS) {
  const r = sliceMesh(MESH, C.pl, OPTS(MESH));
  const tis = new Array(16).fill(0);
  r.caps.tags.forEach((t) => { if (t > 0) tis[t - 1]++; });
  const organs = tis.slice(2, 11).reduce((a, b) => a + b, 0);
  console.log(`  ${C.name}: body caps ${r.caps.tags.filter((t) => t === 0).length}, inner caps bone ${tis[0]} cart ${tis[1]} brain ${tis[2]} heart ${tis[3]} lung ${tis[4]} liver ${tis[5]} stom ${tis[6]} gut ${tis[7]} kid ${tis[8]} vessel ${tis[9]}, stray ${r.stray}`);
  for (const [k, v] of Object.entries(C.need)) {
    const have = k === 'organ' ? organs : tis[T[k]];
    check(have >= v, `${C.name}: >= ${v} ${k} sections (${have})`);
  }
  results[C.name] = r;
}

section('assemble: bones stay in their piece, organ spill budget, cavities, render / slice groups');
for (const C of CUTS) for (const spillMax of [0, 2, 6]) {
  const r = sliceMesh(MESH, C.pl, OPTS(MESH));
  const asm = assemble(r, ctxOf(C.pl, spillMax, spillMax === 6));
  check(asm.stats.spilled <= spillMax, `${C.name}/${spillMax}: spilled ${asm.stats.spilled} <= ${spillMax}`);
  check(asm.organs.length === asm.stats.spilled, `${C.name}/${spillMax}: organ meshes = spilled`);
  check(asm.bodies.length >= 2, `${C.name}/${spillMax}: >= 2 body pieces (${asm.bodies.length})`);
  let wrongSide = 0, badGroups = 0, cav = 0, innerCaps = 0, boneVerts = 0;
  for (const b of asm.bodies) {
    // every anatomy vertex of a piece lies on the piece's side of the plane (inner caps are offset 0.4 mm outward)
    const P = b.positions;
    for (const g of b.groups) if (g.materialIndex === ANAT) for (let j = g.start; j < g.start + g.count; j++) {
      const v = b.indices[j], s = sideOf(C.pl, P[v * 3], P[v * 3 + 1], P[v * 3 + 2]) * b.side;
      if (s < -0.002) wrongSide++;
      if (A.tags[b.elementOf[v]] === 0) boneVerts++;
    }
    // groups: contiguous, cover every index exactly once; render cap group = body caps + cavities + inner caps
    const cover = new Uint8Array(b.indices.length);
    for (const g of b.groups) for (let j = g.start; j < g.start + g.count; j++) cover[j]++;
    for (let j = 0; j < cover.length; j++) if (cover[j] !== 1) { badGroups++; break; }
    const rc = b.renderGroups.find((g) => g.materialIndex === CAP);
    if (rc) for (let j = rc.start; j < rc.start + rc.count; j += 3) {
      const l = Math.hypot(b.normals[b.indices[j] * 3], b.normals[b.indices[j] * 3 + 1], b.normals[b.indices[j] * 3 + 2]);
      const t = Math.floor((l - 2) / 2 + 0.01);
      if (t === CAVITY_TAG) cav++; else if (t > 0) innerCaps++;
    }
    for (const g of b.renderGroups) if (g.materialIndex === ANAT || g.materialIndex === CAV) badGroups++;
  }
  check(wrongSide === 0, `${C.name}/${spillMax}: anatomy stays on its piece's side (${wrongSide} vertices off)`);
  check(badGroups === 0, `${C.name}/${spillMax}: slice groups cover the mesh once, nothing inner drawn`);
  check(boneVerts > 0, `${C.name}/${spillMax}: the pieces keep their bones (${boneVerts} bone vertex refs)`);
  check(innerCaps > 0, `${C.name}/${spillMax}: inner caps drawn with the cap group (${innerCaps})`);
  if (spillMax > 0 && asm.stats.cavities > 0) check(cav > 0, `${C.name}/${spillMax}: cavity caps on the host (${cav})`);
  for (const o of asm.organs) {
    let open = 0;
    const E = new Map();
    for (let j = 0; j < o.indices.length; j += 3) for (let k = 0; k < 3; k++) {
      const a = o.indices[j + k], c = o.indices[j + (k + 1) % 3], key = a < c ? a * 1e6 + c : c * 1e6 + a;
      E.set(key, (E.get(key) || 0) + 1);
    }
    // vertices are not welded across the cap rim: compare by position
    const pk = (v) => `${o.positions[v * 3].toFixed(5)},${o.positions[v * 3 + 1].toFixed(5)},${o.positions[v * 3 + 2].toFixed(5)}`;
    const E2 = new Map();
    for (let j = 0; j < o.indices.length; j += 3) for (let k = 0; k < 3; k++) {
      const a = pk(o.indices[j + k]), c = pk(o.indices[j + (k + 1) % 3]), key = a < c ? a + '|' + c : c + '|' + a;
      E2.set(key, (E2.get(key) || 0) + 1);
    }
    for (const v of E2.values()) if (v !== 2) open++;
    check(open === 0, `${C.name}/${spillMax}: spilled organ ${A.elements[o.elements[0]].name} closed (${open} open edges)`);
    check(A.elements[o.elements[0]].spill, `${C.name}/${spillMax}: only soft organs spill (${A.elements[o.elements[0]].name})`);
  }
  if (spillMax === 2) console.log(`  ${C.name}: pieces ${asm.bodies.length}, spilled ${asm.stats.spilled} (${asm.organs.map((o) => A.elements[o.elements[0]].name).join(', ')}), cavities ${asm.stats.cavities}, bones ${asm.stats.bones}, organs ${asm.stats.organs}`);
}
{
  const r = sliceMesh(MESH, CUTS[6].pl, OPTS(MESH));
  const asm = assemble(r, ctxOf(CUTS[6].pl, 2));
  check(asm.stats.spilled >= 1, `chest cut at standard spills >= 1 organ (${asm.stats.spilled})`);
  const r6 = sliceMesh(MESH, CUTS[6].pl, OPTS(MESH));
  const asm6 = assemble(r6, ctxOf(CUTS[6].pl, 6, true));
  check(asm6.stats.spilled > asm.stats.spilled, `max spills more (${asm6.stats.spilled} > ${asm.stats.spilled})`);
}

section('recut of a piece with anatomy (true sections again), recut of a spilled organ');
{
  const C = CUTS[6];
  const r = sliceMesh(MESH, C.pl, OPTS(MESH));
  const asm = assemble(r, ctxOf(C.pl, 2));
  let big = asm.bodies[0]; for (const b of asm.bodies) if (b.volume > big.volume) big = b;
  if (process.env.DBG > 1) console.log('big', big.volume, big.innerN, big.innerVerts, JSON.stringify(big.groups), big.elementOf.length, big.positions.length / 3);
  // a vertical cut through the upper body piece
  const c = big.centroid;
  // (a plane exactly through the mirror seam of the skin at x = 0 gives degenerate body loops: offset 3 cm)
  for (const [nm, n, off] of [['sagittal', [1, 0, 0.1], [0.03, 0, 0]], ['transverse', [0.2, 1, 0.1], [0, -0.1, 0]]]) {
    const pl = plane(n, [c[0] + off[0], c[1] + off[1], c[2] + off[2]]);
    const r2 = sliceMesh(big, pl, OPTS(big));
    const tis = new Array(16).fill(0); r2.caps.tags.forEach((t) => { if (t > 0) tis[t - 1]++; });
    const a2 = assemble(r2, ctxOf(pl, 2));
    if (process.env.DBG > 1) console.log('dbg', nm, 'stray', r2.stray, r2.strayDropped, 'tags', r2.caps.tags.length, JSON.stringify(r2.caps.tags), 'inner comps', [...r2.pos, ...r2.neg].filter((x) => x.inner).length, 'centroid', c.map((x) => x.toFixed(2)));
    console.log(`  recut ${nm}: pieces ${a2.bodies.length}, inner caps bone ${tis[0]} lung ${tis[4]} heart ${tis[3]} liver ${tis[5]} gut ${tis[7]}, spilled ${a2.stats.spilled}`);
    check(a2.bodies.length >= 2, `recut ${nm}: >= 2 pieces`);
    check(tis[0] >= 2, `recut ${nm}: bone sections again (${tis[0]})`);
    if (nm === 'sagittal') check(tis.slice(2, 11).reduce((x, y) => x + y, 0) >= 1, `recut ${nm}: organ sections again`);
    // second generation recut keeps working
    let b2 = a2.bodies[0]; for (const b of a2.bodies) if (b.volume > b2.volume) b2 = b;
    const pl3 = plane([0.3, 1, 0], b2.centroid);
    const r3 = sliceMesh(b2, pl3, OPTS(b2));
    const ok3 = r3.pos.length && r3.neg.length ? assemble(r3, ctxOf(pl3, 0)).bodies.length >= 2 : true;
    check(ok3, `recut ${nm}: third generation recut assembles`);
  }
  const R6 = sliceMesh(MESH, CUTS[6].pl, OPTS(MESH));
  const asm6 = assemble(R6, ctxOf(CUTS[6].pl, 6, true));
  const o = asm6.organs.find((x) => x.volume > 1e-5);
  if (o) {
    const pl = plane([1, 0.2, 0], o.centroid);
    const r4 = sliceMesh(o, pl, OPTS(o));
    const a4 = assemble(r4, { ...ctxOf(pl, 0), merge: null });
    check(a4.bodies.length === 0 && a4.organs.length >= 2, `recut of a spilled organ: 2 organ halves (${a4.organs.length})`);
    check(r4.caps.tags.some((t) => t > 2), 'recut of a spilled organ: tagged organ caps');
  } else check(false, 'a spilled organ with volume > 10 cm3 exists');
}

section('time: slice + assemble with anatomy vs the body-only slice (median of 15 runs per cut)');
{
  const pls = CUTS.map((c) => c.pl);
  for (let w = 0; w < 3; w++) for (const p of pls) { assemble(sliceMesh(MESH, p, OPTS(MESH)), ctxOf(p, 2)); sliceMesh(BODY, p, OPTS0); }
  let best = Infinity, bm = 0, am = 0;
  for (let blk = 0; blk < 3; blk++) {
    const ta = [], tb = [];
    for (let k = 0; k < 15; k++) for (const p of [pls[6], pls[7], pls[4]]) {
      let t0 = performance.now(); { const rb = sliceMesh(BODY, p, OPTS0); merge(rb.pos); merge(rb.neg); } tb.push(performance.now() - t0);
      t0 = performance.now(); assemble(sliceMesh(MESH, p, OPTS(MESH)), ctxOf(p, 2)); ta.push(performance.now() - t0);
    }
    ta.sort((x, y) => x - y); tb.sort((x, y) => x - y);
    const m = ta.length >> 1;
    if (ta[m] / tb[m] < best) { best = ta[m] / tb[m]; am = ta[m]; bm = tb[m]; }
  }
  { let sa = 0, ss = 0; for (let k = 0; k < 20; k++) for (const p of [pls[6], pls[7], pls[4]]) { let t0 = performance.now(); const r = sliceMesh(MESH, p, OPTS(MESH)); ss += performance.now() - t0; t0 = performance.now(); assemble(r, ctxOf(p, 2)); sa += performance.now() - t0; } console.log(`  per cut: slice with anatomy ${(ss / 60).toFixed(2)} ms, assemble (incl. merge) ${(sa / 60).toFixed(2)} ms`); }
  { let sa = 0; for (let k = 0; k < 20; k++) for (const p of [pls[6], pls[7], pls[4]]) { const r = sliceMesh(MESH, p, OPTS(MESH)); const t0 = performance.now(); assemble(r, ctxOf(p, 6, true)); sa += performance.now() - t0; } console.log(`  assemble at max (spill 6, near): ${(sa / 60).toFixed(2)} ms`); }
  console.log(`  body slice ${bm.toFixed(2)} ms, body + anatomy slice + assemble ${am.toFixed(2)} ms, ratio ${best.toFixed(3)}`);
  check(best <= 1.4, `slice + assemble ratio ${best.toFixed(3)} <= 1.4 vs slice + merge (the whole cut frame adds bake + spawn; measured in tests/gore.cjs)`);
}

console.log(`\n${passed} passed, ${failed} failed`);
process.exit(failed ? 1 : 0);
