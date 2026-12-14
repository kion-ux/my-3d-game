// Gore G4: assembly of a body slice WITH anatomy (pure, no three.js; tests/unit/sever-assemble.test.mjs).
//
// sliceMesh (slice.js, cap role 'inner') returns per side: body components (skin / cloth / caps) and ~100 small
// INNER components (one per connected piece of one anatomy element: bone, organ, vessel; with their own tagged caps).
// assemble() turns that into the meshes of the flesh pieces to spawn:
//  - every inner component joins the body piece of its side that contains it (bounds, then body part), so bones
//    always stay inside their flesh piece; its SURFACE is kept CPU-side only (never drawn, needed for recuts) and its
//    CAP is drawn with the body's cap material (tissue tag in the cap normal length, slice.js);
//  - soft organs (anatomy element.spill) that were cut by the plane may SPILL: up to ctx.spillMax per cut become their
//    own pieces (drawn with the anatomy material); the host keeps a copy of the organ's cap re-tagged CAVITY (15), so
//    the cut face shows the dark, wet hollow the organ left;
//  - a side that has no body component (recut of a spilled organ) turns each inner component into an organ piece.
// Output meshes have two group lists:
//   groups       (for the next slice) : body groups..., [bodyCap, capIndex], [cavities, cavIndex], [inner caps +
//                                       inner surfaces, anatIndex]   (capRoles: cavIndex 'none', anatIndex 'inner')
//   renderGroups (for drawing)        : body groups..., [bodyCap + cavities + inner caps, capIndex]
// Index layout keeps both contiguous: body groups | bodyCap | cavities | inner caps | inner surfaces.

export const CAVITY_TAG = 15;
const CAV_LEN = 2 + 2 * CAVITY_TAG;          // cap normal length of a cavity triangle (decode t = 15)

/**
 * res: sliceMesh result. ctx: {
 *   anat (anatomy record: elements[], tags), capIndex, anatIndex, cavIndex,
 *   plane {nx, ny, nz, d} (the cut plane in the mesh frame), spillMax (organs allowed to spill in this cut),
 *   near (bool: also spill uncut organs whose centre is within 9 cm of the plane), minSpillVolume (m³),
 *   keepTissue (tissue ids that never spill in this cut, e.g. [2, 10] brain / eyes at 'standard'),
 *   merge (bodyComps -> merged bodyComps: Sever.mergeBySkeleton) }
 * Returns { bodies: [mesh], organs: [mesh], stats: { inner, bones, organs, spilled, cavities, innerCapTris } }
 * Every returned array is freshly allocated (inputs may be views into the slicer's shared buffers).
 */
export function assemble(res, ctx) {
  const A = ctx.anat, els = A ? A.elements : null;
  const stats = { inner: 0, bones: 0, organs: 0, spilled: 0, cavities: 0, innerCapTris: 0 };
  const sides = [];
  const cands = [];
  for (const list of [res.pos, res.neg]) {
    const bodyComps = [], inners = [];
    for (const c of list) (c.inner ? inners : bodyComps).push(c);
    const bodies = ctx.merge ? ctx.merge(bodyComps) : bodyComps;
    const side = { bodies, hosts: bodies.map(() => ({ inners: [], cavs: [] })), loose: [] };
    for (const c of inners) {
      stats.inner++;
      const el = els ? els[c.elements[0]] : null;
      const capTris = capTriCount(c, ctx.capIndex);
      stats.innerCapTris += capTris;
      if (!bodies.length) { if (el && el.spill) side.loose.push(c); continue; }
      const h = hostOf(bodies, c, el);
      const rec = { c, el, host: h, cut: capTris > 0, side, dist: 0 };
      if (el && el.spill && ctx.spillMax > 0 && !(ctx.keepTissue && ctx.keepTissue.includes(el.tissue)) && (c.volume || 0) >= (ctx.minSpillVolume ?? 2e-6)) {
        const pl = ctx.plane, cc = c.centroid;
        rec.dist = Math.abs(pl.nx * cc[0] + pl.ny * cc[1] + pl.nz * cc[2] + pl.d);
        if (rec.cut || (ctx.near && rec.dist < 0.09)) { cands.push(rec); continue; }
      }
      side.hosts[h].inners.push(c);
    }
    sides.push(side);
  }
  // spill: the organs closest to the plane first (cut ones before merely nearby ones)
  cands.sort((a, b) => (a.cut === b.cut ? a.dist - b.dist : a.cut ? -1 : 1));
  const organs = [];
  for (let i = 0; i < cands.length; i++) {
    const r = cands[i];
    if (i < ctx.spillMax) {
      organs.push(organMesh(r.c, ctx));
      if (r.cut) { r.side.hosts[r.host].cavs.push(r.c); stats.cavities++; }
      stats.spilled++;
    } else r.side.hosts[r.host].inners.push(r.c);
  }
  for (const s of sides) for (const c of s.loose) { organs.push(organMesh(c, ctx)); stats.spilled++; }
  const bodies = [];
  for (const s of sides) {
    for (let i = 0; i < s.bodies.length; i++) {
      const h = s.hosts[i];
      for (const c of h.inners) {
        const el = els ? els[c.elements[0]] : null;
        if (el && capTriCount(c, ctx.capIndex) > 0) { if (el.tissue === 0) stats.bones++; else if (el.tissue !== 9 && el.tissue !== 1) stats.organs++; }
      }
      bodies.push(compose(s.bodies[i], h.inners, h.cavs, ctx));
    }
  }
  for (const r of cands) if (r.cut && r.el && r.el.tissue !== 0) stats.organs++;
  return { bodies, organs, stats };
}

function capTriCount(c, capIndex) {
  let n = 0;
  for (const g of c.groups) if (g.materialIndex === capIndex) n += g.count / 3;
  return n;
}

/** Index of the body component that holds inner component c (bounds containment, then the element's body part). */
function hostOf(bodies, c, el) {
  if (bodies.length === 1) return 0;
  const p = c.centroid;
  let best = -1, bestScore = Infinity;
  for (let i = 0; i < bodies.length; i++) {
    const b = bodies[i];
    let out = 0;
    for (let k = 0; k < 3; k++) { const lo = b.min[k] - p[k], hi = p[k] - b.max[k]; if (lo > 0) out += lo * lo; if (hi > 0) out += hi * hi; }
    let score = Math.sqrt(out);
    if (score < 0.01 && el && b.parts && !hasPart(b, el.part)) score += 0.005;
    if (score < 0.01) score -= 1e-6 * (b.volume || 0);      // ties: the bigger body
    if (score < bestScore) { bestScore = score; best = i; }
  }
  return best < 0 ? 0 : best;
}

function hasPart(b, part) {
  const P = b.parts;
  for (let i = 0; i < P.length; i += 5) if (P[i] === part) return true;
  return false;
}

/** A body piece mesh: body + attached inner components (+ cavity copies of the caps of spilled organs). */
function compose(body, inners, cavs, ctx) {
  const ci = ctx.capIndex, ai = ctx.anatIndex, vi = ctx.cavIndex;
  const nonCap = [], bodyCap = [], oldCav = [];
  for (const g of body.groups) (g.materialIndex === ci ? bodyCap : g.materialIndex === vi ? oldCav : g.materialIndex === ai ? nonCap : nonCap).push(g);
  // vertex count
  const nb = body.positions.length / 3;
  let nv = nb;
  for (const c of inners) nv += c.positions.length / 3;
  const cavMaps = [];
  for (const c of cavs) {
    const m = new Int32Array(c.positions.length / 3).fill(-1);
    let k = 0;
    for (const g of c.groups) if (g.materialIndex === ci) for (let j = g.start; j < g.start + g.count; j++) if (m[c.indices[j]] < 0) m[c.indices[j]] = k++;
    cavMaps.push(m); nv += k;
  }
  let ni = 0;
  for (const g of body.groups) ni += g.count;
  for (const c of inners) ni += c.indices.length;
  for (const c of cavs) for (const g of c.groups) if (g.materialIndex === ci) ni += g.count;
  const P = new Float32Array(nv * 3), N = new Float32Array(nv * 3), U = new Float32Array(nv * 2), PA = new Uint8Array(nv), E = new Uint16Array(nv);
  const I = new Uint32Array(ni);
  P.set(body.positions); N.set(body.normals); U.set(body.uvs); if (body.parts) PA.set(body.parts);
  if (body.elementOf && body.elementOf.length === nb) E.set(body.elementOf);
  let vo = nb, io = 0;
  const groups = [], renderGroups = [];
  const copyGroup = (g, base) => { for (let j = g.start; j < g.start + g.count; j++) I[io++] = body.indices[j] + base; };
  for (const g of nonCap) { const s = io; copyGroup(g, 0); groups.push({ start: s, count: io - s, materialIndex: g.materialIndex }); renderGroups.push({ start: s, count: io - s, materialIndex: g.materialIndex }); }
  const capStart = io;
  for (const g of bodyCap) copyGroup(g, 0);
  if (io > capStart) groups.push({ start: capStart, count: io - capStart, materialIndex: ci });
  const cavStart = io;
  for (const g of oldCav) copyGroup(g, 0);
  cavs.forEach((c, k) => {
    const m = cavMaps[k], base = vo;
    let n = 0;
    for (let v = 0; v < m.length; v++) {
      const r = m[v];
      if (r < 0) continue;
      n++;
      const o = (base + r) * 3;
      P[o] = c.positions[v * 3]; P[o + 1] = c.positions[v * 3 + 1]; P[o + 2] = c.positions[v * 3 + 2];
      const x = c.normals[v * 3], y = c.normals[v * 3 + 1], z = c.normals[v * 3 + 2], l = CAV_LEN / (Math.hypot(x, y, z) || 1);
      N[o] = x * l; N[o + 1] = y * l; N[o + 2] = z * l;
      U[(base + r) * 2] = c.uvs[v * 2]; U[(base + r) * 2 + 1] = c.uvs[v * 2 + 1];
    }
    for (const g of c.groups) if (g.materialIndex === ci) for (let j = g.start; j < g.start + g.count; j++) I[io++] = m[c.indices[j]] + base;
    vo += n;
  });
  if (io > cavStart) groups.push({ start: cavStart, count: io - cavStart, materialIndex: vi });
  // inner components: vertices, then all their cap triangles, then all their surface triangles
  const innerBase = [];
  for (const c of inners) {
    innerBase.push(vo);
    const n = c.positions.length / 3;
    P.set(c.positions, vo * 3); N.set(c.normals, vo * 3); U.set(c.uvs, vo * 2);
    if (c.parts) PA.set(c.parts, vo);
    if (c.elementOf) E.set(c.elementOf, vo);
    vo += n;
  }
  const icapStart = io;
  inners.forEach((c, k) => { for (const g of c.groups) if (g.materialIndex === ci) for (let j = g.start; j < g.start + g.count; j++) I[io++] = c.indices[j] + innerBase[k]; });
  const renderCapEnd = io;
  inners.forEach((c, k) => { for (const g of c.groups) if (g.materialIndex !== ci) for (let j = g.start; j < g.start + g.count; j++) I[io++] = c.indices[j] + innerBase[k]; });
  if (io > icapStart) groups.push({ start: icapStart, count: io - icapStart, materialIndex: ai });
  if (renderCapEnd > capStart) renderGroups.push({ start: capStart, count: renderCapEnd - capStart, materialIndex: ci });
  return {
    positions: P, normals: N, uvs: U, parts: PA, elementOf: E, indices: io === ni ? I : I.subarray(0, io), groups, renderGroups,
    centroid: body.centroid, hullPoints: body.hullPoints, volume: body.volume, min: body.min, max: body.max, side: body.side,
    tris: renderCapEnd / 3, verts: vo, innerVerts: vo - nb, innerN: inners.length, inner: false,
  };
}

/** A spilled organ: a fresh copy of the inner component (drawn: surface with the anatomy material, caps with the cap material). */
function organMesh(c, ctx) {
  const ci = ctx.capIndex, ai = ctx.anatIndex;
  const n = c.positions.length / 3, ni = c.indices.length;
  const I = new Uint32Array(ni);
  let io = 0;
  for (const g of c.groups) if (g.materialIndex !== ci) for (let j = g.start; j < g.start + g.count; j++) I[io++] = c.indices[j];
  const surf = io;
  for (const g of c.groups) if (g.materialIndex === ci) for (let j = g.start; j < g.start + g.count; j++) I[io++] = c.indices[j];
  const renderGroups = [];
  if (surf > 0) renderGroups.push({ start: 0, count: surf, materialIndex: ai });
  if (io > surf) renderGroups.push({ start: surf, count: io - surf, materialIndex: ci });
  return {
    positions: Float32Array.from(c.positions), normals: Float32Array.from(c.normals), uvs: Float32Array.from(c.uvs),
    parts: c.parts ? Uint8Array.from(c.parts) : new Uint8Array(n), elementOf: Uint16Array.from(c.elementOf || new Uint16Array(n)),
    indices: I, groups: [{ start: 0, count: io, materialIndex: ai }], renderGroups,
    centroid: c.centroid.slice(), hullPoints: Float32Array.from(c.hullPoints), volume: Math.abs(c.volume || 0), min: c.min.slice(), max: c.max.slice(),
    side: c.side, tris: io / 3, verts: n, inner: true, organ: true, elements: c.elements.slice(),
  };
}
