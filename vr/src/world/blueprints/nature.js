// Nature blueprints: round deciduous trees, dark layered pines, boulders and bushes. Leaf clusters and rocks are
// convex lumps; trunks are boxes that poke into the crown (overlap = support), so a cut trunk drops the crown.
import { TAU } from '../../core/math.js';
import { blob, frustum } from './kit.js';

const LEAF = [0x4c8a34, 0x5a9638, 0x3f7f3c, 0x6b9a36, 0x4a8c4a];
const AUTUMN = [0xc9982e, 0xb9742a, 0xd0a83a];
const BARK = [0x5a4230, 0x664a33, 0x4f3c2e];
const PINE = [0x2f5a3c, 0x2a5044, 0x356238, 0x274a3a];

/** Round deciduous tree. o: { scale, autumn } */
export function buildTree(b, o) {
  const r = b.rng, L = b.detail, s = o.scale ?? r.range(0.85, 1.25);
  const leaf = (o.autumn ?? r() < 0.14) ? r.pick(AUTUMN) : r.pick(LEAF), bark = r.pick(BARK);
  const th = r.range(2.5, 3.4) * s, tw = 0.46 * s;
  b.tag('trunk');
  if (L === 0) b.box(0, th / 2 - 0.15, 0, tw * 0.85, th + 0.3, tw * 0.85, 'wood', b.col(bark, 0.08));
  else {
    b.box(0, th * 0.25 - 0.15, 0, tw, th * 0.5 + 0.3, tw, 'wood', b.col(bark, 0.08));
    b.box(0, th * 0.75, 0, tw * 0.74, th * 0.5, tw * 0.74, 'wood', b.col(bark, 0.08));
  }
  const R = r.range(1.7, 2.2) * s, cy = th + R * 0.55, nSat = [2, 3, 5][L];
  b.tag('leaves');
  b.hull(blob(r, 0, cy, 0, R, R * 0.8, R, 16, 0.18), 'leaves', b.col(leaf, 0.08, 0.02));
  for (let i = 0; i < nSat; i++) {
    const a = (i / nSat) * TAU + r() * 0.8, d = R * r.range(0.55, 0.8), rr = R * r.range(0.55, 0.72);
    b.hull(blob(r, Math.cos(a) * d, cy + r.range(-0.5, 0.35) * R * 0.6, Math.sin(a) * d, rr, rr * 0.8, rr, 14, 0.2), 'leaves', b.col(leaf, 0.12, 0.03));
  }
}

/** Dark pine: trunk + stacked hexagonal skirts. o: { scale } */
export function buildPine(b, o) {
  const r = b.rng, L = b.detail, s = o.scale ?? r.range(0.85, 1.3);
  const nT = [2, 3, 4][L], H = (3.0 + nT * 1.35) * s, bare = 1.3 * s, hex = r.pick(PINE);
  b.tag('trunk');
  b.box(0, H * 0.42 - 0.15, 0, 0.34 * s, H * 0.84 + 0.3, 0.34 * s, 'wood', b.col(0x4a3728, 0.08));
  b.tag('needles');
  for (let k = 0; k < nT; k++) {
    const f = k / nT, last = k === nT - 1;
    const y0 = bare + (H - bare) * f * 0.92, y1 = last ? H : bare + (H - bare) * Math.min(1, (k + 1.45) / nT);
    const r0 = (2.0 - 1.25 * f) * s * (0.9 + 0.2 * r()), ph = r() * TAU;
    const pts = frustum(0, 0, y0, y0 + 0.3 * s, r0 * 0.78, r0, 6, ph);
    if (last) pts.push(0, y1, 0); else frustum(0, 0, y1, y1, r0 * 0.32, 0.001, 6, ph, pts);
    b.hull(pts, 'leaves', b.col(hex, 0.1, 0.02));
  }
}

/** One to three half-buried boulders. o: { scale, count } */
export function buildBoulder(b, o) {
  const r = b.rng, s = o.scale ?? 1, n = o.count ?? (r() < 0.4 ? 2 : 1);
  let prev = 0;
  for (let i = 0; i < n; i++) {
    const rx = (i === 0 ? r.range(0.8, 1.5) : r.range(0.4, 0.75)) * s, ry = rx * r.range(0.55, 0.8), rz = rx * r.range(0.7, 1.0);
    const a = r() * TAU, d = i === 0 ? 0 : prev + rx * 0.9, x = Math.cos(a) * d, z = Math.sin(a) * d;
    const f = b.frame(x, b.groundY(x, z), z, r() * TAU);
    f.tag('boulder');
    f.hull(blob(r, 0, ry * 0.45, 0, rx, ry, rz, 14, 0.22, 0.55), 'stone', f.mix(0x8d8a82, 0x6f7b55, r() < 0.4 ? 0.3 : 0, 0.1));
    if (i === 0) prev = rx;
  }
}

/** Low bush (one leaf lump). o: { scale } */
export function buildBush(b, o) {
  const r = b.rng, s = o.scale ?? r.range(0.7, 1.1);
  b.tag('bush');
  b.hull(blob(r, 0, 0.45 * s, 0, 0.9 * s, 0.6 * s, 0.8 * s, 12, 0.2, 0.7), 'leaves', b.col(r.pick(LEAF), 0.1, 0.03));
}
