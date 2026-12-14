// Unit tests for the procedural human anatomy (src/sever/anatomy.js, gore package G2), on the REAL avatar presets:
// for all 9 presets and both detail levels: budgets, element list, closed 2-manifold elements with outward
// orientation and positive volume (cavities inward), one rig bone per element, containment (part capsules shrunk by
// 6 mm and the real LOD0 body surface: skin + clothes + face), nested organs (brain in the skull cavity, eyes in the
// eyeballs of the face mesh), vessels / bone axes, determinism, build time and memory.
// Run: node tests/unit/anatomy.test.mjs
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { loadPreset, MANIFEST } from './charglb.mjs';
import { buildAnatomy, anatomyBytes, isMouthBag, TISSUE, ANATOMY_BUDGET } from '../../src/sever/anatomy.js';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
let n = 0;
const test = (name, fn) => { fn(); n++; console.log(`ok - ${name}`); };
const PRESETS = MANIFEST.presets.map((p) => p.id);
const PART_PARENT = [1, 2, 3, 4, -1, 2, 5, 6, 2, 8, 9, 4, 11, 12, 4, 14, 15];
const HAND_FOOT = new Set([7, 10, 13, 16]);

const assets = new Map(PRESETS.map((id) => [id, loadPreset(id)]));
const built = new Map();
for (const id of PRESETS) for (const d of ['A', 'B']) built.set(`${id}/${d}`, buildAnatomy(assets.get(id), d));

// ------------------------------------------------------------------------------------------------ helpers
/** Directed / undirected edge census of a triangle range: closed + consistently oriented <=> every directed edge
 *  occurs once and its reverse once. */
function edgeCheck(index, i0, i1) {
  const dir = new Map();
  for (let i = i0; i < i1; i += 3) for (let e = 0; e < 3; e++) {
    const a = index[i + e], b = index[i + ((e + 1) % 3)];
    if (a === b) return 'degenerate triangle';
    const key = a * 65536 + b;
    dir.set(key, (dir.get(key) || 0) + 1);
  }
  for (const [key, c] of dir) {
    if (c !== 1) return `directed edge used ${c} times`;
    const a = Math.floor(key / 65536), b = key % 65536;
    if (dir.get(b * 65536 + a) !== 1) return `edge ${a}-${b} open or inconsistently oriented`;
  }
  return null;
}
/** Connected components (by shared vertices) of a triangle range -> arrays of triangle start offsets. */
function components(index, i0, i1) {
  const parent = new Map(), find = (x) => { while (parent.get(x) !== x) { parent.set(x, parent.get(parent.get(x))); x = parent.get(x); } return x; };
  for (let i = i0; i < i1; i++) if (!parent.has(index[i])) parent.set(index[i], index[i]);
  for (let i = i0; i < i1; i += 3) { const a = find(index[i]); for (let e = 1; e < 3; e++) { const b = find(index[i + e]); if (a !== b) parent.set(b, a); } }
  const groups = new Map();
  for (let i = i0; i < i1; i += 3) { const r = find(index[i]); if (!groups.has(r)) groups.set(r, []); groups.get(r).push(i); }
  return [...groups.values()];
}
function volumeOfTris(P, index, tris) {
  let v = 0;
  for (const i of tris) {
    const a = index[i] * 3, b = index[i + 1] * 3, c = index[i + 2] * 3;
    v += P[a] * (P[b + 1] * P[c + 2] - P[b + 2] * P[c + 1]) - P[a + 1] * (P[b] * P[c + 2] - P[b + 2] * P[c]) + P[a + 2] * (P[b] * P[c + 1] - P[b + 1] * P[c]);
  }
  return v / 6;
}
/** Ray parity point-in-closed-mesh test (ray along a skewed direction). */
function insideTris(P, index, tris, p) {
  const d = [0.5773, 0.5774, 0.5775];
  let hits = 0;
  for (const i of tris) {
    const a = index[i] * 3, b = index[i + 1] * 3, c = index[i + 2] * 3;
    const e1 = [P[b] - P[a], P[b + 1] - P[a + 1], P[b + 2] - P[a + 2]], e2 = [P[c] - P[a], P[c + 1] - P[a + 1], P[c + 2] - P[a + 2]];
    const h = [d[1] * e2[2] - d[2] * e2[1], d[2] * e2[0] - d[0] * e2[2], d[0] * e2[1] - d[1] * e2[0]];
    const det = e1[0] * h[0] + e1[1] * h[1] + e1[2] * h[2];
    if (Math.abs(det) < 1e-14) continue;
    const s = [p[0] - P[a], p[1] - P[a + 1], p[2] - P[a + 2]], f = 1 / det;
    const u = f * (s[0] * h[0] + s[1] * h[1] + s[2] * h[2]); if (u < 0 || u > 1) continue;
    const q = [s[1] * e1[2] - s[2] * e1[1], s[2] * e1[0] - s[0] * e1[2], s[0] * e1[1] - s[1] * e1[0]];
    const v = f * (d[0] * q[0] + d[1] * q[1] + d[2] * q[2]); if (v < 0 || u + v > 1) continue;
    if (f * (e2[0] * q[0] + e2[1] * q[1] + e2[2] * q[2]) > 1e-9) hits++;
  }
  return hits % 2 === 1;
}
/** Capsules of the 17 body parts in bind space. */
function capsules(A) {
  return Array.from({ length: 17 }, (_, p) => {
    const o = p * 8, b = A.partSeg[o], h = [A.head[b * 3], A.head[b * 3 + 1], A.head[b * 3 + 2]];
    return { a: [h[0] + A.partSeg[o + 1], h[1] + A.partSeg[o + 2], h[2] + A.partSeg[o + 3]], b: [h[0] + A.partSeg[o + 4], h[1] + A.partSeg[o + 5], h[2] + A.partSeg[o + 6]], r: A.partSeg[o + 7] };
  });
}
function capsuleDepth(C, p) {               // distance inside the capsule surface (negative = outside)
  const ab = [C.b[0] - C.a[0], C.b[1] - C.a[1], C.b[2] - C.a[2]], ap = [p[0] - C.a[0], p[1] - C.a[1], p[2] - C.a[2]];
  const t = Math.max(0, Math.min(1, (ap[0] * ab[0] + ap[1] * ab[1] + ap[2] * ab[2]) / Math.max(1e-12, ab[0] * ab[0] + ab[1] * ab[1] + ab[2] * ab[2])));
  return C.r - Math.hypot(ap[0] - ab[0] * t, ap[1] - ab[1] * t, ap[2] - ab[2] * t);
}

/** Body surface (skin + clothes + face; without teeth / tongue and the mouth bag, which the slicer fills in every
 *  cut face) with a uniform grid for nearest-triangle queries. */
function bodySurface(A) {
  const tris = [];
  for (const key of ['lod0_skin', 'lod0_cloth', 'lod0_face']) {
    const m = A.meshes[key], P = m.pos, N = m.nrm, I = m.index;
    for (let t = 0; t < I.length; t += 3) {
      const a = I[t], b = I[t + 1], c = I[t + 2];
      if (key === 'lod0_face' && (m.uv[a * 2] >= 0.5 || m.uv[b * 2] >= 0.5 || m.uv[c * 2] >= 0.5)) continue;   // teeth, tongue
      if (key === 'lod0_skin' && [a, b, c].some((v) => isMouthBag(m.uv[v * 2], m.uv[v * 2 + 1], P[v * 3], P[v * 3 + 1], A.mouth, A.eyeMid[1]))) continue;
      const pa = [P[a * 3], P[a * 3 + 1], P[a * 3 + 2]], pb = [P[b * 3], P[b * 3 + 1], P[b * 3 + 2]], pc = [P[c * 3], P[c * 3 + 1], P[c * 3 + 2]];
      const e1 = sub(pb, pa), e2 = sub(pc, pa);
      let nn = cross(e1, e2); const l = Math.hypot(...nn); if (l < 1e-12) continue;
      nn = nn.map((x) => x / l);
      const vn = [N[a * 3] + N[b * 3] + N[c * 3], N[a * 3 + 1] + N[b * 3 + 1] + N[c * 3 + 1], N[a * 3 + 2] + N[b * 3 + 2] + N[c * 3 + 2]];
      if (dot(nn, vn) < 0) tris.push({ pa, pb: pc, pc: pb, n: nn.map((x) => -x) });   // outward = the authored normals' side
      else tris.push({ pa, pb, pc, n: nn });
    }
  }
  const G = 0.025, grid = new Map(), key = (i, j, k) => `${i},${j},${k}`;
  tris.forEach((t, ti) => {
    const lo = [0, 1, 2].map((j) => Math.floor(Math.min(t.pa[j], t.pb[j], t.pc[j]) / G)), hi = [0, 1, 2].map((j) => Math.floor(Math.max(t.pa[j], t.pb[j], t.pc[j]) / G));
    for (let i = lo[0]; i <= hi[0]; i++) for (let j = lo[1]; j <= hi[1]; j++) for (let k = lo[2]; k <= hi[2]; k++) { const kk = key(i, j, k); if (!grid.has(kk)) grid.set(kk, []); grid.get(kk).push(ti); }
  });
  /** Generalized winding number of the whole (overlapping, partly open) surface soup at p (Jacobson et al. 2013):
   *  ~1 inside, ~0 outside; the sleeves / trouser legs that pierce the trunk count as inside too. */
  const winding = (p) => {
    let w = 0;
    for (const t of tris) {
      const a = sub(t.pa, p), b = sub(t.pb, p), c = sub(t.pc, p), la = Math.hypot(...a), lb = Math.hypot(...b), lc = Math.hypot(...c);
      const num = dot(a, cross(b, c)), den = la * lb * lc + dot(a, b) * lc + dot(b, c) * la + dot(c, a) * lb;
      w += 2 * Math.atan2(num, den);
    }
    return w / (4 * Math.PI);
  };
  /** Signed distance of p to the body surface (negative = inside). */
  const signed = (p) => {
    const ci = p.map((x) => Math.floor(x / G));
    let best = Infinity, cand = [];
    for (let r = 0; r < 12; r++) {
      for (let i = -r; i <= r; i++) for (let j = -r; j <= r; j++) for (let k = -r; k <= r; k++) {
        if (Math.max(Math.abs(i), Math.abs(j), Math.abs(k)) !== r) continue;
        const list = grid.get(key(ci[0] + i, ci[1] + j, ci[2] + k)); if (!list) continue;
        for (const ti of list) {
          const t = tris[ti], q = closestOnTri(p, t.pa, t.pb, t.pc), d = Math.hypot(p[0] - q[0], p[1] - q[1], p[2] - q[2]);
          if (d < best - 1e-9) { best = d; cand = [{ t, q }]; } else if (d < best + 1e-9) cand.push({ t, q });
        }
      }
      if (best < r * G) break;
    }
    if (!cand.length) return Infinity;
    // sign: the candidate face that sees p most squarely (edge / vertex ties)
    let s = 0, w = -1;
    for (const { t, q } of cand) { const v = sub(p, q), l = Math.hypot(...v) || 1, dd = dot(v, t.n) / l; if (Math.abs(dd) > w) { w = Math.abs(dd); s = dd; } }
    return s < 0 ? -best : best;
  };
  /** Depth of p inside the body: the signed distance where its sign is clear; where the nearest face says "outside"
   *  (overlapping cloth tubes) the winding number decides, and the margin is checked by 6 probes at `need`. */
  return (p, need) => {
    const d = -signed(p);
    if (d >= need) return d;
    const probes = [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]].map((u) => [p[0] + u[0] * need, p[1] + u[1] * need, p[2] + u[2] * need]);
    if (winding(p) > 0.5 && probes.every((q) => winding(q) > 0.5)) return need;
    return d;
  };
}
function sub(a, b) { return [a[0] - b[0], a[1] - b[1], a[2] - b[2]]; }
function dot(a, b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
function cross(a, b) { return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]; }
function closestOnTri(p, a, b, c) {        // Ericson, Real-Time Collision Detection 5.1.5
  const ab = sub(b, a), ac = sub(c, a), ap = sub(p, a);
  const d1 = dot(ab, ap), d2 = dot(ac, ap); if (d1 <= 0 && d2 <= 0) return a;
  const bp = sub(p, b), d3 = dot(ab, bp), d4 = dot(ac, bp); if (d3 >= 0 && d4 <= d3) return b;
  const vc = d1 * d4 - d3 * d2; if (vc <= 0 && d1 >= 0 && d3 <= 0) { const v = d1 / (d1 - d3); return [a[0] + ab[0] * v, a[1] + ab[1] * v, a[2] + ab[2] * v]; }
  const cp = sub(p, c), d5 = dot(ab, cp), d6 = dot(ac, cp); if (d6 >= 0 && d5 <= d6) return c;
  const vb = d5 * d2 - d1 * d6; if (vb <= 0 && d2 >= 0 && d6 <= 0) { const w = d2 / (d2 - d6); return [a[0] + ac[0] * w, a[1] + ac[1] * w, a[2] + ac[2] * w]; }
  const va = d3 * d6 - d5 * d4; if (va <= 0 && d4 - d3 >= 0 && d5 - d6 >= 0) { const w = (d4 - d3) / (d4 - d3 + (d5 - d6)); return [b[0] + (c[0] - b[0]) * w, b[1] + (c[1] - b[1]) * w, b[2] + (c[2] - b[2]) * w]; }
  const den = 1 / (va + vb + vc), v = vb * den, w = vc * den;
  return [a[0] + ab[0] * v + ac[0] * w, a[1] + ab[1] * v + ac[1] * w, a[2] + ab[2] * v + ac[2] * w];
}

// ------------------------------------------------------------------------------------------------ tests
test('pure module: no three.js (or any) import, no randomness', () => {
  const src = fs.readFileSync(path.join(ROOT, 'src', 'sever', 'anatomy.js'), 'utf8');
  assert.ok(!/^\s*import\s/m.test(src), 'anatomy.js imports nothing');
  assert.ok(!/Math\.random|Date\.now|performance\.now/.test(src), 'no random / time dependent values');
});

const NAMES_A = ['cranium', 'mandible', 'brain.L', 'brain.R', 'cerebellum', 'eye.L', 'eye.R',
  'cervical1', 'cervical2', 'cervical3', ...[1, 2, 3, 4, 5, 6].map((i) => `thoracic${i}`), 'lumbar1', 'lumbar2', 'lumbar3',
  ...[1, 2, 3, 4, 5, 6].flatMap((i) => [`rib${i}.L`, `rib${i}.R`]), 'sternum', 'clavicle.L', 'clavicle.R', 'scapula.L', 'scapula.R',
  'sacrum', 'ilium.L', 'ilium.R', 'pubis.L', 'pubis.R',
  ...['L', 'R'].flatMap((s) => [`humerus.${s}`, `radius.${s}`, `ulna.${s}`, `femur.${s}`, `tibia.${s}`, `fibula.${s}`, `patella.${s}`, `carpals.${s}`, `tarsals.${s}`, `hallux.${s}`, `toes.${s}`,
    ...[1, 2, 3, 4, 5].flatMap((i) => [`metacarpal${i}.${s}`, `phalanx${i}.${s}`]), ...[1, 2, 3].map((i) => `metatarsal${i}.${s}`)]),
  'trachea', 'esophagus', 'heart', 'lung.L', 'lung.R', 'liver', 'stomach', 'spleen', 'kidney.L', 'kidney.R', 'colon', 'small_intestine', 'bladder',
  'aorta.thoracic', 'aorta.abdominal', 'vena_cava'];
const NAMES_B = ['cranium', 'brain', 'cervical', 'thoracic', 'lumbar', 'ribcage', 'clavicle.L', 'clavicle.R', 'pelvis',
  ...['L', 'R'].flatMap((s) => [`humerus.${s}`, `radius.${s}`, `ulna.${s}`, `femur.${s}`, `tibia.${s}`, `fibula.${s}`, `hand.${s}`, `foot.${s}`]),
  'heart', 'lung.L', 'lung.R', 'liver', 'stomach', 'small_intestine'];
const SPILL = new Set(['brain', 'brain.L', 'brain.R', 'cerebellum', 'eye.L', 'eye.R', 'heart', 'lung.L', 'lung.R', 'liver', 'stomach', 'spleen', 'kidney.L', 'kidney.R', 'colon', 'small_intestine', 'bladder']);

test('element list of design 2.3 complete (A) / reduced set (B), spill flags, tissue tags', () => {
  for (const id of PRESETS) {
    for (const [d, names] of [['A', NAMES_A], ['B', NAMES_B]]) {
      const an = built.get(`${id}/${d}`), got = an.elements.map((e) => e.name);
      assert.deepEqual([...got].sort(), [...names].sort(), `${id}/${d}: element names`);
      for (const e of an.elements) {
        assert.equal(e.spill, SPILL.has(e.name), `${id}/${d}: spill flag of ${e.name}`);
        assert.equal(e.closed, true);
        if (e.spill) assert.notEqual(e.tissue, TISSUE.BONE, `${e.name}: a spilling element is not bone`);
        if (/^(rib|thoracic|lumbar|cervical|humerus|femur|tibia|fibula|radius|ulna|cranium|mandible|pelvis|sacrum|ilium|pubis|clavicle|scapula|sternum|patella|carpal|tarsal|meta|phalan|hallux|toes|hand|foot)/.test(e.name)) assert.equal(e.tissue, TISSUE.BONE, `${e.name} is bone`);
      }
    }
  }
});

test('budgets: A <= 4200 triangles and <= 3400 vertices, B <= 1200 triangles; <= 180 KB per preset (A + B)', () => {
  for (const id of PRESETS) {
    const a = built.get(`${id}/A`), b = built.get(`${id}/B`);
    assert.ok(a.index.length / 3 <= ANATOMY_BUDGET.A.tris && ANATOMY_BUDGET.A.tris === 4200, `${id}/A tris ${a.index.length / 3}`);
    assert.ok(a.position.length / 3 <= 3400, `${id}/A verts ${a.position.length / 3}`);
    assert.ok(b.index.length / 3 <= 1200, `${id}/B tris ${b.index.length / 3}`);
    assert.ok(anatomyBytes(a) + anatomyBytes(b) <= 180 * 1024, `${id}: ${((anatomyBytes(a) + anatomyBytes(b)) / 1024).toFixed(1)} KB`);
    assert.ok(a.position.length / 3 < 65536 && a.index instanceof Uint16Array);
  }
  const a = built.get('kai/A'), b = built.get('kai/B');
  console.log(`   kai: A ${a.index.length / 3} tris / ${a.position.length / 3} verts / ${a.elements.length} elements, B ${b.index.length / 3} tris; ${((anatomyBytes(a) + anatomyBytes(b)) / 1024).toFixed(1)} KB`);
});

test('every element is a closed, consistently oriented 2-manifold with positive volume; cavities face inward', () => {
  for (const id of PRESETS) for (const d of ['A', 'B']) {
    const an = built.get(`${id}/${d}`), P = an.position, I = an.index;
    for (const e of an.elements) {
      const err = edgeCheck(I, e.i0, e.i1);
      assert.equal(err, null, `${id}/${d} ${e.name}: ${err}`);
      for (let i = e.i0; i < e.i1; i++) assert.ok(I[i] >= e.v0 && I[i] < e.v1, `${e.name}: index outside its vertex range`);
      assert.ok(e.volume > 0, `${id}/${d} ${e.name}: volume ${e.volume}`);
      const comps = components(I, e.i0, e.i1);
      for (const c of comps) {
        const vol = volumeOfTris(P, I, c);
        const v0 = I[c[0]], probe = [P[v0 * 3], P[v0 * 3 + 1], P[v0 * 3 + 2]];
        const enclosed = comps.some((o) => o !== c && insideTris(P, I, o, probe));
        assert.ok(enclosed ? vol < 0 : vol > 0, `${id}/${d} ${e.name}: component volume ${vol} (enclosed ${enclosed})`);
      }
      if (e.name === 'cranium') assert.equal(comps.length, 2, 'cranium = outer table + cavity (hollow)');
    }
  }
});

test('outward orientation: stepping off a face along its winding normal leaves the element (>= 90 % of faces)', () => {
  for (const id of PRESETS) for (const d of ['A', 'B']) {
    const an = built.get(`${id}/${d}`), P = an.position, N = an.normal, I = an.index;
    for (let i = 0; i < P.length; i++) assert.ok(Number.isFinite(P[i]) && Number.isFinite(N[i]));
    for (let v = 0; v < P.length / 3; v++) assert.ok(Math.abs(Math.hypot(N[v * 3], N[v * 3 + 1], N[v * 3 + 2]) - 1) < 1e-4);
    for (const e of an.elements) {
      const tris = []; for (let i = e.i0; i < e.i1; i += 3) tris.push(i);
      let ok = 0, tot = 0;
      for (const i of tris) {
        const a = I[i] * 3, b = I[i + 1] * 3, c = I[i + 2] * 3;
        const m = [0, 1, 2].map((j) => (P[a + j] + P[b + j] + P[c + j]) / 3);
        const nn = cross([P[b] - P[a], P[b + 1] - P[a + 1], P[b + 2] - P[a + 2]], [P[c] - P[a], P[c + 1] - P[a + 1], P[c + 2] - P[a + 2]]);
        const l = Math.hypot(...nn); if (l < 1e-10) continue;
        const eps = 0.0003, u = nn.map((x) => (x / l) * eps);
        tot++;
        if (!insideTris(P, I, tris, [m[0] + u[0], m[1] + u[1], m[2] + u[2]]) && insideTris(P, I, tris, [m[0] - u[0], m[1] - u[1], m[2] - u[2]])) ok++;
      }
      assert.ok(ok >= tot * 0.9, `${id}/${d} ${e.name}: only ${ok}/${tot} faces face outward`);
    }
  }
});

test('one rig bone per element (rigid binding), part / tissue / uv tags constant per element', () => {
  for (const id of PRESETS) for (const d of ['A', 'B']) {
    const A = assets.get(id), an = built.get(`${id}/${d}`);
    let covered = 0;
    for (const e of an.elements) {
      assert.ok(e.bone >= 0 && e.bone < A.nb, `${e.name}: bone index`);
      assert.equal(e.part, A.part[e.bone], `${e.name}: part = part of its bone`);
      for (let v = e.v0; v < e.v1; v++) {
        assert.equal(an.bone[v], e.bone); assert.equal(an.part[v], e.part);
        assert.equal(an.uv[v * 2], e.tissue + 0.5); assert.ok(an.uv[v * 2 + 1] >= 0 && an.uv[v * 2 + 1] <= 1);
      }
      covered += e.v1 - e.v0;
    }
    assert.equal(covered, an.position.length / 3, 'elements cover all vertices without overlap');
    const names = (n) => an.elements.find((e) => e.name === n);
    if (d === 'A') {
      assert.equal(A.names[names('mandible').bone], 'Jaw');
      assert.equal(A.names[names('humerus.L').bone], 'LeftArm');
      assert.equal(A.names[names('tibia.R').bone], 'RightLeg');
      assert.equal(A.names[names('phalanx2.L').bone], 'LeftHandIndex1');
      assert.equal(A.names[names('hallux.R').bone], 'RightToeBase');
      assert.equal(A.names[names('heart').bone], 'Spine2');
    }
  }
});

// The part capsules (CharAsset.partSeg) of the TRUNK and the HEAD run along the spine / head bones at the back of
// the body and do not contain the front of the chest, the belly or the face (the skin itself sticks out of them by
// several cm), so for parts 0-4 the real body surface test below is the containment criterion; the limb capsules
// fit the limbs and are checked here.
test('containment: limb elements >= 6 mm inside their part capsule or a skeleton-adjacent one (hands / feet 1.5 mm, thumb exempt)', () => {
  let worst = Infinity, where = '';
  for (const id of PRESETS) for (const d of ['A', 'B']) {
    const A = assets.get(id), an = built.get(`${id}/${d}`), C = capsules(A), P = an.position;
    for (const e of an.elements) {
      if (e.part < 5 || /^(metacarpal1|phalanx1)\./.test(e.name)) continue;   // trunk / head: see above; the thumb lies off every capsule
      const near = [e.part, PART_PARENT[e.part], ...PART_PARENT.map((p, i) => (p === e.part ? i : -1)).filter((i) => i >= 0)].filter((p) => p >= 0);
      const need = HAND_FOOT.has(e.part) ? 0.0015 : 0.006;
      for (let v = e.v0; v < e.v1; v++) {
        const p = [P[v * 3], P[v * 3 + 1], P[v * 3 + 2]];
        const depth = Math.max(...near.map((q) => capsuleDepth(C[q], p)));
        if (depth - need < worst) { worst = depth - need; where = `${id}/${d} ${e.name}`; }
        assert.ok(depth >= need, `${id}/${d} ${e.name}: vertex ${(depth * 1000).toFixed(1)} mm inside the capsules (need ${need * 1000})`);
      }
    }
  }
  console.log(`   tightest capsule slack ${(worst * 1000).toFixed(1)} mm (${where})`);
});

test('containment: no element pokes through the real body surface (skin + clothes + face) of any preset', () => {
  const stats = [], fails = new Map();
  for (const id of PRESETS) {
    const A = assets.get(id), sd = bodySurface(A);
    for (const d of ['A', 'B']) {
      const an = built.get(`${id}/${d}`), P = an.position;
      let worst = Infinity, wname = '';
      for (const e of an.elements) {
        if (e.tissue === TISSUE.EYE) continue;     // the eyes sit inside the face's own eyeballs (next test)
        const need = HAND_FOOT.has(e.part) ? 0.0015 : 0.003;
        for (let v = e.v0; v < e.v1; v++) {
          const depth = sd([P[v * 3], P[v * 3 + 1], P[v * 3 + 2]], need);
          if (depth < worst) { worst = depth; wname = e.name; }
          if (depth < need) { const key = `${id}/${d} ${e.name}`; fails.set(key, Math.min(fails.get(key) ?? Infinity, depth)); if (process.env.ANAT_DEBUG && process.env.ANAT_DEBUG === e.name) console.log('   fail', id, d, e.name, v - e.v0, [P[v * 3], P[v * 3 + 1], P[v * 3 + 2]].map((x) => x.toFixed(4)).join(' '), (depth * 1000).toFixed(1)); }
        }
      }
      stats.push(`${id}/${d} ${(worst * 1000).toFixed(1)} mm (${wname})`);
    }
  }
  console.log(`   tightest skin depth per preset: ${stats.join(', ')}`);
  assert.equal(fails.size, 0, `elements closer than the margin to the body surface (min depth, mm): ${[...fails].map(([k, v]) => `${k} ${(v * 1000).toFixed(1)}`).join(', ')}`);
});

test('nesting: brain inside the cranial cavity, eyes inside the eyeballs of the face mesh', () => {
  for (const id of PRESETS) {
    const A = assets.get(id), an = built.get(`${id}/A`), P = an.position, I = an.index;
    const cr = an.elements.find((e) => e.name === 'cranium'), comps = components(I, cr.i0, cr.i1);
    const cavity = comps.find((c) => volumeOfTris(P, I, c) < 0), outer = comps.find((c) => volumeOfTris(P, I, c) > 0);
    for (const name of ['brain.L', 'brain.R', 'cerebellum']) {
      const e = an.elements.find((x) => x.name === name);
      for (let v = e.v0; v < e.v1; v++) assert.ok(insideTris(P, I, cavity, [P[v * 3], P[v * 3 + 1], P[v * 3 + 2]]), `${id}: ${name} vertex outside the skull cavity`);
    }
    for (let i = 0; i < cavity.length; i++) { const v = I[cavity[i]]; assert.ok(insideTris(P, I, outer, [P[v * 3], P[v * 3 + 1], P[v * 3 + 2]]), `${id}: cavity pokes through the skull`); }
    const f = A.meshes.lod0_face;
    for (const [name, s] of [['eye.L', 1], ['eye.R', -1]]) {
      const pts = []; for (let v = 0; v < f.pos.length / 3; v++) if (f.uv[v * 2] < 0.5 && Math.sign(f.pos[v * 3]) === s) pts.push([f.pos[v * 3], f.pos[v * 3 + 1], f.pos[v * 3 + 2]]);
      const j = A.idx[s > 0 ? 'LeftEye' : 'RightEye'], c = [A.head[j * 3], A.head[j * 3 + 1], A.head[j * 3 + 2]];   // eyeball centre = eye joint
      const r = Math.min(...pts.map((p) => Math.hypot(p[0] - c[0], p[1] - c[1], p[2] - c[2])));
      const e = an.elements.find((x) => x.name === name);
      let far = 0;
      for (let v = e.v0; v < e.v1; v++) { const d = Math.hypot(P[v * 3] - c[0], P[v * 3 + 1] - c[1], P[v * 3 + 2] - c[2]); far = Math.max(far, d); assert.ok(d <= r - 0.0004, `${id}: ${name} pokes out of the face eyeball`); }
      assert.ok(far >= 0.009, `${id}: ${name} is a real eyeball (radius ${(far * 1000).toFixed(1)} mm)`);
    }
  }
});

test('vessels (14 segments) and long-bone axes for stumps / cut reports', () => {
  const want = ['carotid.L', 'carotid.R', 'aorta.thoracic', 'aorta.abdominal', 'iliac.L', 'iliac.R', 'brachial.L', 'brachial.R', 'radial.L', 'radial.R', 'femoral.L', 'femoral.R', 'tibial.L', 'tibial.R'];
  for (const id of PRESETS) for (const d of ['A', 'B']) {
    const A = assets.get(id), an = built.get(`${id}/${d}`), C = capsules(A);
    assert.deepEqual(an.vessels.map((v) => v.name).sort(), [...want].sort());
    for (const v of an.vessels) {
      assert.ok(v.radius > 0 && v.flow > 0 && v.flow <= 1 && v.part >= 0 && v.part < 17 && v.bone >= 0 && v.bone < A.nb);
      for (const p of [v.a, v.b]) assert.ok(Math.max(...C.map((c) => capsuleDepth(c, p))) > 0, `${id} ${v.name} inside the body capsules`);
    }
    const parts = an.boneSeg.map((b) => b.part);
    for (const p of [5, 6, 8, 9, 11, 12, 14, 15]) assert.ok(parts.includes(p), `${id}/${d}: bone axis for part ${p}`);
    assert.equal(an.boneSeg.filter((b) => b.part === 6).length, 2, 'forearm: radius + ulna');
    assert.equal(an.boneSeg.filter((b) => b.part === 12).length, 2, 'shin: tibia + fibula');
    for (const b of an.boneSeg) assert.ok(b.element >= 0 && an.elements[b.element] && b.r > 0);
  }
});

test('deterministic: two builds of the same preset are byte-identical', () => {
  for (const id of ['kai', 'shera']) for (const d of ['A', 'B']) {
    const x = buildAnatomy({ ...assets.get(id) }, d), y = buildAnatomy({ ...assets.get(id) }, d);
    for (const k of ['position', 'normal', 'uv', 'bone', 'part', 'index']) assert.deepEqual(Buffer.from(x[k].buffer), Buffer.from(y[k].buffer), `${id}/${d} ${k}`);
    assert.equal(JSON.stringify(x.elements), JSON.stringify(y.elements));
    assert.equal(JSON.stringify(x.vessels), JSON.stringify(y.vessels));
  }
});

test('build time (desktop, after warm-up, medians): first build of a preset <= 16 ms (one-time surface analysis), every later build <= 6 ms', () => {
  for (let i = 0; i < 12; i++) buildAnatomy({ ...assets.get(PRESETS[i % 9]) }, i % 2 ? 'B' : 'A');
  const tF = [], tA = [], tB = [];
  for (let r = 0; r < 3; r++) for (const id of PRESETS) {
    const a = { ...assets.get(id) };                // fresh object: the per-asset analysis (body / limb maps) is redone
    let t0 = performance.now(); buildAnatomy(a, 'A'); tF.push(performance.now() - t0);
    t0 = performance.now(); buildAnatomy(a, 'A'); tA.push(performance.now() - t0);
    t0 = performance.now(); buildAnatomy(a, 'B'); tB.push(performance.now() - t0);
  }
  const med = (a) => [...a].sort((x, y) => x - y)[a.length >> 1];
  console.log(`   median first build ${med(tF).toFixed(2)} ms, later builds A ${med(tA).toFixed(2)} ms, B ${med(tB).toFixed(2)} ms`);
  assert.ok(med(tF) <= 16, `first build ${med(tF).toFixed(2)} ms`);
  assert.ok(med(tA) <= 6, `A build ${med(tA).toFixed(2)} ms`);
  assert.ok(med(tB) <= 6, `B build ${med(tB).toFixed(2)} ms`);
});

console.log(`\n${n} tests passed`);
