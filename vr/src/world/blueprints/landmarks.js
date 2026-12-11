// Open-world landmarks (PLAN WP3): waystone (obelisk + glowing crystal, fast-travel marker), menhir (trial stone),
// brazier (shrine / altar fire, lighthouse beacon), tent and campfire (camps), seal (the flat rune slab of a boss lair).
// Boxes and hulls only, at most 14 pieces each, every piece held up (grounded or face contact) on every tier.
// Tier rule (kit.js): pieces that exist on every tier draw from the builder's rng first and in the same order; the
// tier-gated extras come last and jitter with h01 only, so the shared pieces are identical on every tier.
import * as THREE from 'three';
import { TAU } from '../../core/math.js';
import { frustum, Deco, h01, PAT, bar } from './kit.js';

// light sources (brighter than white = emissive, see PieceRenderer)
const RUNE_CYAN = new THREE.Color().setRGB(0.75, 2.1, 2.5);
const EMBER = new THREE.Color().setRGB(3.0, 1.25, 0.32);
const FLAME = new THREE.Color().setRGB(3.2, 1.7, 0.45);
const SEAL_VIOLET = new THREE.Color().setRGB(1.6, 0.9, 2.6);
const COLD_COALS = 0x2c2622;

/** Irregular stone lump (h01 jitter): n points on a squashed ring at three heights, flat underside at y0. */
function lump(sd, cx, cz, y0, rx, ry, rz, n = 7) {
  const out = [];
  for (let i = 0; i < n; i++) {
    const a = (i * TAU) / n + (h01(sd + i * 1.7) - 0.5) * 0.5, k = 0.85 + 0.3 * h01(sd + i * 2.9);
    out.push(cx + Math.cos(a) * rx * k, y0, cz + Math.sin(a) * rz * k);
    out.push(cx + Math.cos(a + 0.4) * rx * k * 0.8, y0 + ry * (0.55 + 0.2 * h01(sd + i * 4.1)), cz + Math.sin(a + 0.4) * rz * k * 0.8);
  }
  out.push(cx + (h01(sd + 9.1) - 0.5) * rx * 0.3, y0 + ry, cz + (h01(sd + 9.7) - 0.5) * rz * 0.3);
  return out;
}

/** Carved rune marks (render-only, colour factor k) on a face z = zf(y) of the builder frame, between heights y0..y1. */
function runes(D, sd, x0, x1, y0, y1, zf, k = 0.5, n = 4) {
  const step = (y1 - y0) / n;
  for (let i = 0; i < n; i++) {
    const yc = y0 + (i + 0.5) * step, w = (x1 - x0) * (0.25 + 0.25 * h01(sd + i)), xc = (x0 + x1) / 2 + (h01(sd + i * 3.3) - 0.5) * (x1 - x0 - w) * 0.6;
    const hgt = step * 0.55, z0 = zf(yc - hgt / 2) + 0.004, z1 = zf(yc + hgt / 2) + 0.004, sl = (h01(sd + i * 5.1) - 0.5) * 0.6;
    // a slanted stroke and a short cross bar
    D.group(xc, yc, z0);
    D.tri([xc - w / 2, yc - hgt / 2, z0], [xc - w / 2 + 0.025, yc - hgt / 2, z0], [xc + w / 2 * sl + 0.025, yc + hgt / 2, z1], k);
    D.tri([xc - w / 2, yc - hgt / 2, z0], [xc + w / 2 * sl + 0.025, yc + hgt / 2, z1], [xc + w / 2 * sl, yc + hgt / 2, z1], k);
    const yb = yc + (h01(sd + i * 7.7) - 0.5) * hgt * 0.5, zb = zf(yb) + 0.005;
    D.tri([xc - w / 2, yb - 0.012, zb], [xc + w / 2, yb - 0.012, zb], [xc + w / 2, yb + 0.012, zb], k);
    D.tri([xc - w / 2, yb - 0.012, zb], [xc + w / 2, yb + 0.012, zb], [xc - w / 2, yb + 0.012, zb], k);
  }
  return D;
}

// ================================================================== waystone
/**
 * Waystone (導石): a two-step plinth, a tapering four-sided obelisk with carved runes and a glowing crystal on top (glowAt);
 * from the quest tier two small rune stones lean at its foot. 4 pieces / 2 hulls (low), 6 / 4 (quest, high).
 */
export function buildWaystone(b, o) {
  const L = b.detail, sd = b.rng() * 1000;
  b.tag('waystone');
  b.box(0, -0.03, 0, 1.6, 0.46, 1.6, 'stone', b.col(0x8f8a80, 0.06), null, PAT.MASONRY);
  b.box(0, 0.325, 0, 1.15, 0.25, 1.15, 'stone', b.col(0x9a948a, 0.06), null, PAT.MASONRY);
  // obelisk: square frustum (corners on the diagonals -> faces toward +-X / +-Z), runes carved on the front face
  const y0 = 0.45, y1 = 2.75, r0 = 0.42, r1 = 0.26, zf = (y) => ((r0 + ((r1 - r0) * (y - y0)) / (y1 - y0)) * Math.SQRT1_2);
  const D = new Deco();
  runes(D, sd, -0.16, 0.16, 0.95, 2.35, zf, 0.45, 4);
  b.hull(frustum(0, 0, y0, y1, r0, r1, 4, Math.PI / 4), 'stone', b.col(0x8a8680, 0.05), { deco: D });
  // crystal: flat hexagonal foot on the obelisk top, widening, then a point
  const cr = [];
  frustum(0, 0, y1, y1 + 0.25, 0.17, 0.24, 6, 0, cr);
  cr.push(0, y1 + 0.85, 0);
  b.glowAt(b.hull(cr, 'crystal', RUNE_CYAN), { halo: 1.0, pool: 4.0, strength: 0.9 });
  if (L > 0) {
    // two small standing stones at the foot (grounded)
    for (const s of [-1, 1]) {
      const x = s * 1.12, z = 0.45 + 0.1 * h01(sd + s);
      b.hull(lump(sd + 20 * s, x, z, -0.08, 0.17, 0.62, 0.12, 5), 'stone', b.col(0x85817a, 0.06), { pattern: PAT.ROCK });
    }
  }
}

// ================================================================== menhir
/**
 * Menhir (試練石): a tall irregular standing stone sunk into a flat footing stone; opts.runes = carved runes on its face.
 * From the quest tier a chock stone leans at its foot. 2 pieces (low), 3 (quest, high).
 */
export function buildMenhir(b, o) {
  const L = b.detail, sd = b.rng() * 1000;
  b.tag('menhir');
  const foot = [];
  for (let i = 0; i < 7; i++) {
    const a = (i * TAU) / 7 + (h01(sd + i * 1.3) - 0.5) * 0.4, k = 0.95 + 0.1 * h01(sd + i * 2.1);
    foot.push(Math.cos(a) * 0.7 * k, -0.12, Math.sin(a) * 0.56 * k, Math.cos(a) * 0.62 * k, 0.1, Math.sin(a) * 0.5 * k);
  }
  b.hull(foot, 'stone', b.mix(0x8a857a, 0x6f7b55, 0.25, 0.06), { pattern: PAT.ROCK });
  // standing stone: its bottom face on the footing's flat top (y 0.1), slanted top
  const yb = 0.1, ht = 2.5 + 0.3 * h01(sd + 1), pts = [];
  const bw = 0.36, bd = 0.24, tw = 0.24, td = 0.17, lean = 0.06 * (h01(sd + 2) - 0.5);
  for (const [u, v] of [[-1, -1], [1, -1], [1, 1], [-1, 1], [0, -1.15], [0, 1.15]]) pts.push(u * bw * (0.92 + 0.16 * h01(sd + u * 3 + v)), yb, v * bd);
  for (const [u, v] of [[-1, -1], [1, -1], [1, 1], [-1, 1]]) pts.push(lean + u * tw, ht - (u + 1) * 0.12 - (v + 1) * 0.03, v * td);
  pts.push(lean - 0.05, ht + 0.12, 0);
  let D = null;
  if (o.runes) { D = new Deco(); runes(D, sd, -0.14, 0.14, 0.8, ht - 0.5, (y) => bd + ((td - bd) * (y - yb)) / (ht - yb), 0.5, 4); }
  b.hull(pts, 'stone', b.mix(0x8f8a80, 0x6f7b55, 0.12, 0.06), D ? { deco: D, pattern: PAT.ROCK } : { pattern: PAT.ROCK });
  if (L > 0) b.hull(lump(sd + 7, 0.86, 0.5, -0.06, 0.18, 0.34, 0.15, 5), 'stone', b.mix(0x857f75, 0x6f7b55, 0.3, 0.06), { pattern: PAT.ROCK });
}

// ================================================================== brazier
/**
 * Brazier: a stone pedestal, an iron bowl and a heap of coals (glowing when lit, glowAt) with render-only flame tongues.
 * opts: { lit = true, lift = 0 (stands on another structure at this height: the lighthouse deck), beacon (bigger bowl) }.
 * From the quest tier a stone step under the pedestal (ground only). 3 pieces (low), 4 (quest, high on the ground).
 */
export function buildBrazier(b, o) {
  const L = b.detail, lit = o.lit !== false, y0 = o.lift || 0, big = o.beacon ? 1.35 : 1, step = !o.lift && L > 0;
  const sd = b.rng() * 1000;
  b.tag('brazier');
  const bottom = o.lift ? y0 : step ? 0.12 : -0.15;           // on the deck / on the step / sunk into the ground
  b.hull(frustum(0, 0, bottom, y0 + 0.72, 0.3 * big, 0.24 * big, 8, Math.PI / 8), 'stone', b.col(0x8f8a80, 0.06), { pattern: PAT.MASONRY });
  b.hull(frustum(0, 0, y0 + 0.72, y0 + 0.98, 0.26 * big, 0.5 * big, 8, Math.PI / 8), 'iron', b.col(0x3c3a3a, 0.05));
  // coals: a low dome on the bowl's rim plane, with flame tongues (deco) when lit
  const cr = frustum(0, 0, y0 + 0.98, y0 + 1.1, 0.44 * big, 0.3 * big, 8, 0);
  cr.push(0, y0 + 1.18, 0);
  let D = null;
  if (lit) {
    D = new Deco();
    for (let i = 0; i < 5; i++) {
      const a = (i * TAU) / 5 + h01(sd + i) * 0.8, rr = (i === 0 ? 0 : 0.18) * big, cx = Math.cos(a) * rr, cz = Math.sin(a) * rr;
      const hh = (i === 0 ? 0.75 : 0.42 + 0.2 * h01(sd + i * 3)) * (o.beacon ? 1.2 : 1), w = (i === 0 ? 0.16 : 0.1) * big, top = [cx * 0.6, y0 + 1.1 + hh, cz * 0.6];
      D.group(cx, y0 + 1.12, cz);
      for (let k = 0; k < 3; k++) {
        const t0 = a + (k * TAU) / 3, t1 = a + ((k + 1) * TAU) / 3;
        D.tri([cx + Math.cos(t0) * w, y0 + 1.08, cz + Math.sin(t0) * w], [cx + Math.cos(t1) * w, y0 + 1.08, cz + Math.sin(t1) * w], top, 0.8, 0.8, 1.15);
      }
    }
  }
  const coals = b.hull(cr, 'stone', lit ? EMBER : b.col(COLD_COALS, 0.05), D ? { deco: D, pattern: PAT.NONE } : { pattern: PAT.ROCK });
  if (lit) b.glowAt(coals, { halo: o.beacon ? 1.8 : 1.25, pool: o.beacon ? 7 : 4.5, strength: o.beacon ? 1.4 : 1.1 });
  if (step) b.box(0, -0.04, 0, 0.9 * big, 0.32, 0.9 * big, 'stone', b.col(0x928c82, 0.05), null, PAT.MASONRY);
}

// ================================================================== tent
/**
 * A-frame tent: a canvas prism (CLOTH) along local Z, a pole at each end and a ridge pole resting on the pole tops; from
 * the quest tier two stones on the guy-rope pegs. Guy ropes are drawn on the canvas (render-only). 4 pieces (low), 6.
 */
export function buildTent(b, o) {
  const L = b.detail, sd = b.rng() * 1000;
  const hw = 1.3, hl = 1.55, ht = 1.85;
  b.tag('tent');
  const D = new Deco(), rope = 0.012;
  for (const s of [-1, 1]) {
    // guy ropes: from the ridge end out and down to a peg 1 m beyond the end
    D.group(0, ht - 0.05, s * hl);
    bar(D, [0, ht - 0.04, s * (hl + 0.005)], [0, 0.04, s * (hl + 1.05)], rope, 0.7);
    // door seam and a tie-back on the front end
    if (s > 0) { D.group(0, 0.6, hl); bar(D, [0, ht - 0.12, hl + 0.006], [0, 0.02, hl + 0.006], 0.02, 0.55); }
  }
  const canvas = [];
  for (const z of [-hl, hl]) canvas.push(-hw, -0.05, z, hw, -0.05, z, 0, ht, z);
  b.hull(canvas, 'thatch', b.col(0xcfc2a0, 0.06), { pattern: PAT.CLOTH, deco: D });
  const wood = () => b.col(0x5a4330, 0.1);
  for (const s of [-1, 1]) b.box(0, (ht - 0.01) / 2, s * (hl + 0.045), 0.08, ht + 0.15, 0.08, 'wood', wood());     // -0.08 .. ht + 0.07
  b.box(0, ht + 0.105, 0, 0.07, 0.07, 2 * hl + 0.24, 'wood', wood(), null, PAT.BARK);                          // rests on the pole tops
  if (L > 0) for (const s of [-1, 1]) b.hull(lump(sd + 11 * s, 0, s * (hl + 1.05), -0.05, 0.16, 0.16, 0.13, 5), 'stone', b.col(0x87827a, 0.06), { pattern: PAT.ROCK });
}

// ================================================================== campfire
/**
 * Campfire: a glowing ember bed with a flame (glowAt), three logs radiating from it and a ring of stones.
 * 9 pieces (low: 4 stones), 11 (quest: 6), 13 (high: 8).
 */
export function buildCampfire(b, o) {
  const L = b.detail, lit = o.lit !== false, sd = b.rng() * 1000;
  b.tag('campfire');
  b.hull(frustum(0, 0, -0.04, 0.06, 0.32, 0.26, 8, 0), 'stone', lit ? EMBER : b.col(COLD_COALS, 0.05), { pattern: lit ? PAT.NONE : PAT.ROCK });
  b.tag('log');
  for (let i = 0; i < 3; i++) {
    const a = (i * TAU) / 3 + 0.3, ca = Math.cos(a), sa = Math.sin(a), R = 0.075, pts = [];
    // hexagonal log lying on the ground from r 0.36 to r 0.95, its inner end a little raised toward the fire
    for (const [rr, lift] of [[0.36, 0.05], [0.95, 0]]) {
      for (let m = 0; m < 6; m++) {
        const t = (m * TAU) / 6, u = Math.cos(t) * R, v = Math.sin(t) * R + R - 0.01 + lift;
        pts.push(ca * rr - sa * u, v, sa * rr + ca * u);
      }
    }
    b.hull(pts, 'wood', b.col(0x5e4430, 0.12), { pattern: PAT.BARK });
  }
  if (lit) {
    const fl = frustum(0, 0, 0.06, 0.3, 0.2, 0.12, 6, 0);
    fl.push(0.02, 0.78, -0.01);
    b.glowAt(b.hull(fl, 'crystal', FLAME, { pattern: PAT.NONE }), { halo: 1.1, pool: 4.5, strength: 1.0 });
  }
  b.tag('ring');
  const ns = [4, 6, 8][L];
  for (let i = 0; i < ns; i++) {
    // stones in the three gaps between the logs (log angles 0.3 + k * TAU / 3, kept 0.45 rad clear)
    const sec = i % 3, j = (i / 3) | 0, cnt = Math.ceil((ns - sec) / 3), span = TAU / 3 - 0.9;
    const a = 0.3 + (sec * TAU) / 3 + 0.45 + (span * (j + 0.5)) / cnt + (h01(sd + i) - 0.5) * 0.08, rr = 0.7 + 0.04 * h01(sd + i * 2.3);
    b.hull(lump(sd + i * 13, Math.cos(a) * rr, Math.sin(a) * rr, -0.04, 0.11, 0.16, 0.1, 5), 'stone', b.col(0x7f7a72, 0.08), { pattern: PAT.ROCK });
  }
}

// ================================================================== seal
/**
 * Boss seal (封印): an octagonal stone slab with a glowing rune disc (glowAt) and four rune posts on its corners;
 * from the quest tier a crystal stud tops every post. 6 pieces (low), 10 (quest, high).
 */
export function buildSeal(b, o) {
  const L = b.detail, sd = b.rng() * 1000;
  b.tag('seal');
  b.hull(frustum(0, 0, -0.12, 0.15, 1.85, 1.75, 8, Math.PI / 8), 'stone', b.col(0x6d6a66, 0.05), { pattern: PAT.MASONRY });
  // rune disc: a thin crystal octagon with a ring of rune ticks (render-only, brighter)
  const D = new Deco();
  for (let i = 0; i < 12; i++) {
    const a = (i * TAU) / 12 + h01(sd + i) * 0.1, r0 = 0.78, r1 = 1.02, w = 0.05, c = Math.cos(a), s = Math.sin(a), y = 0.2 + 0.003;
    D.group(c * r0, y, s * r0);
    D.tri([c * r0 - s * w, y, s * r0 + c * w], [c * r1 + s * w, y, s * r1 - c * w], [c * r0 + s * w, y, s * r0 - c * w], 1.3);
    D.tri([c * r0 - s * w, y, s * r0 + c * w], [c * r1 - s * w, y, s * r1 + c * w], [c * r1 + s * w, y, s * r1 - c * w], 1.3);
  }
  b.glowAt(b.hull(frustum(0, 0, 0.15, 0.2, 1.1, 1.08, 8, Math.PI / 8), 'crystal', SEAL_VIOLET, { deco: D, pattern: PAT.CRYSTAL }), { halo: 0.8, pool: 5, strength: 0.8 });
  const posts = [];
  for (let i = 0; i < 4; i++) {
    const a = Math.PI / 4 + (i * Math.PI) / 2, x = Math.cos(a) * 2.15, z = Math.sin(a) * 2.15;
    posts.push([x, z, a]);
    b.frame(x, 0, z, -a).box(0, 0.33, 0, 0.3, 1.0, 0.3, 'stone', b.col(0x7a766f, 0.05));
  }
  if (L > 0) for (const [x, z, a] of posts) b.frame(x, 0, z, -a).box(0, 0.9, 0, 0.15, 0.14, 0.15, 'crystal', SEAL_VIOLET, null, PAT.CRYSTAL);
}

/** Registry rows (appended to BLUEPRINTS in index.js). */
export const LANDMARKS = {
  waystone: { build: buildWaystone, pad: () => [1.2, 1.2, 1] },
  menhir: { build: buildMenhir, pad: () => [0.8, 0.7, 1] },
  brazier: { build: buildBrazier, pad: (o) => (o.lift ? null : [0.6, 0.6, 1]) },
  tent: { build: buildTent, pad: () => [1.6, 2.0, 1], bare: true },
  campfire: { build: buildCampfire, pad: () => [1.0, 1.0, 0.8], bare: true },
  seal: { build: buildSeal, pad: () => [2.4, 2.4, 1.5], bare: true },
};
