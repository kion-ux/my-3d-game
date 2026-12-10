// Small props that tell the village's little stories: crate stacks, barrels, fences, lamp posts, benches,
// woodpiles, hay bales, a scarecrow, signposts and a hand cart. All physically destructible pieces.
// Detail is drawn, not modelled with extra bodies: shader patterns per piece (PAT: BOARDS, CRATE, BARREL, WHEEL, BARK,
// FLUTED...) and render-only decoration on a few hull pieces (kit.Deco: knee braces, a lantern cap, a post cap and
// sign struts, wheel hubs, pumpkin stems). The piece count per prop is the same as a plain box build.
import * as THREE from 'three';
import { TAU } from '../../core/math.js';
import { frustum, blob, qx, qz, qe, Deco, limb, h01, PAT, boxPts, kOf, bar, cyl } from './kit.js';

const LANTERN = new THREE.Color().setRGB(2.8, 1.8, 0.7);     // brighter than white = a light source (emissive, see PieceRenderer)

/** Bulged octagonal barrel points (24 = the convex point cap). */
function barrelPts(cx, cz, y0, h, rad) {
  const out = frustum(cx, cz, y0, y0 + h / 2, rad * 0.84, rad, 8, 0);
  for (let i = 0; i < 8; i++) { const a = (i * TAU) / 8; out.push(cx + Math.cos(a) * rad * 0.84, y0 + h, cz + Math.sin(a) * rad * 0.84); }
  return out;
}

/** Barrel at (cx, cz): staves, iron hoops and a boarded lid drawn by the BARREL pattern around its own axis. */
function barrel(b, cx, cz) {
  const p = b.hull(barrelPts(cx, cz, -0.02, 0.95, 0.36), 'wood', b.col(0x7a5636, 0.1), { pattern: PAT.BARREL });
  return b.patternShift(p, -cx, 0, -cz);
}

export function buildBarrel(b, o) {
  b.tag('barrel');
  barrel(b, 0, 0);
}

/** Stack of crates (+ a barrel). Crate faces: framed panels, diagonal braces, corner irons (CRATE pattern). o: { count, barrel } */
export function buildCrates(b, o) {
  const r = b.rng, L = b.detail, n = o.count ?? [3, 4, 6][L];
  const base = Math.min(n, n > 4 ? 3 : 2), placed = [];
  let x = -0.8;
  b.tag('crate');
  const crate = (cx, cy, s) => b.frame(cx, cy, r.range(-0.1, 0.1), r.range(-0.3, 0.3)).box(0, 0, 0, s, s, s, 'plank', b.col(0x9a7448, 0.12), null, PAT.CRATE);
  for (let i = 0; i < base; i++) { const s = r.range(0.62, 0.85); placed.push({ x: x + s / 2, s }); crate(x + s / 2, s / 2 - 0.02, s); x += s + 0.08; }
  for (let i = base; i < Math.min(n, base * 2); i++) { const u = placed[i - base], s = u.s * r.range(0.72, 0.9); crate(u.x, u.s - 0.02 + s / 2, s); }
  if (L > 0 && o.barrel !== false) { b.tag('barrel'); barrel(b, x + 0.45, 0.1); }
}

/**
 * Post-and-rail fence from the origin along +X, following the ground. Posts are hulls with a pyramid cap (the rain
 * runs off); rails are boards with nail heads at their ends (BOARDS). o: { len }
 */
export function buildFence(b, o) {
  const L = b.detail, len = o.len ?? 8, n = Math.max(1, Math.round(len / 2.3)), sp = len / n, ys = [];
  for (let i = 0; i <= n; i++) ys.push(b.groundY(i * sp, 0));
  b.tag('fence-post');
  for (let i = 0; i <= n; i++) {
    const x = i * sp, y0 = ys[i] - 0.25, y1 = ys[i] + 1.05, w = 0.065, pts = [];
    for (const y of [y0, y1 - 0.05]) for (const [u, v] of [[-1, -1], [1, -1], [1, 1], [-1, 1]]) pts.push(x + u * w, y, v * w);
    pts.push(x, y1 + 0.035, 0);
    b.hull(pts, 'wood', b.col(0x6e5238, 0.1));
  }
  b.tag('fence-rail');
  for (let i = 0; i < n; i++) {
    const dy = ys[i + 1] - ys[i], ang = Math.atan2(dy, sp), ln = Math.hypot(sp, dy) * (1 - 0.13 / sp) + 0.04;
    for (const h of L === 0 ? [0.72] : [0.42, 0.86]) b.box((i + 0.5) * sp, (ys[i] + ys[i + 1]) / 2 + h, 0, ln, 0.11, 0.07, 'plank', b.col(0x8a6a48, 0.12), ang ? qz(ang) : null, PAT.BOARDS);
  }
}

/**
 * Lamp post with a glowing lantern hanging from an arm (arm points to +Z). The arm carries a knee brace down to the
 * post; the lantern has glazing bars (shader) and, from the quest tier up, a pyramid iron cap with a ring.
 */
export function buildLamp(b, o) {
  b.tag('lamp');
  b.box(0, 1.2, 0, 0.14, 2.9, 0.14, 'wood', b.col(0x3a3028, 0.08));
  const ac = b.col(0x3a3028, 0.08).clone(), D = new Deco();
  D.group(0, 2.47, 0.12);
  bar(D, [0, 2.06, 0.085], [0, 2.47, 0.44], 0.05, 0.95);                 // knee brace: post face -> under the arm
  bar(D, [0, 2.2, 0.085], [0, 2.47, 0.2], 0.04, 0.9);                   // short upper strut
  b.hull(boxPts(0.08, 0.08, 0.6, 0, 2.5, 0.37), 'wood', ac, { deco: D });
  b.glowAt(b.box(0, 2.32, 0.55, 0.22, 0.28, 0.22, 'crystal', LANTERN), { halo: 1.15, pool: 4.2 });
  if (b.detail > 0) {
    // iron cap over the lantern: a low skirt, a pyramid roof and a ring on top (the arm runs through it)
    const ic = b.col(0x3c3c40, 0.05).clone(), w = 0.145, pts = [], C = new Deco();
    for (const y of [2.46, 2.495]) for (const [u, v] of [[-1, -1], [1, -1], [1, 1], [-1, 1]]) pts.push(u * w, y, 0.55 + v * w);
    pts.push(0, 2.6, 0.55);
    C.group(0, 2.6, 0.55);
    limb(C, [0, 2.585, 0.55], [0, 2.66, 0.55], 0.018, 0.012, 4, 1.1);
    b.hull(pts, 'iron', ic, { deco: C });
  }
}

/** Bench: seat and back of separate boards, board-built trestle legs (BOARDS). */
export function buildBench(b, o) {
  b.tag('bench');
  for (const s of [-1, 1]) b.box(s * 0.6, 0.2, 0, 0.1, 0.44, 0.4, 'wood', b.col(0x5a4330, 0.1), null, PAT.BOARDS);
  b.box(0, 0.455, 0, 1.6, 0.07, 0.42, 'plank', b.col(0x8a6642, 0.1), null, PAT.BOARDS);
  b.box(0, 0.49 + 0.17, -0.185, 1.6, 0.34, 0.05, 'plank', b.col(0x8a6642, 0.1), null, PAT.BOARDS);
}

/**
 * Woodpile: hexagonal logs in a honeycomb stack (every log rests on two slanted faces below: real face contacts for
 * the support graph), bark around the log axis and growth rings on the sawn ends (BARK).
 */
export function buildWoodpile(b, o) {
  const rows = b.detail === 0 ? [3, 2] : [4, 3, 2];
  const a = 0.112, R = a / Math.cos(Math.PI / 6);            // apothem / corner radius of a log's hexagon
  b.tag('log');
  let k = 0;
  rows.forEach((n, j) => {
    for (let i = 0; i < n; i++, k++) {
      const f = b.frame((i - (n - 1) / 2) * 2 * a, R - 0.015 + j * 1.5 * R, 0, 0, qx(Math.PI / 2));   // local +Y = the log axis
      const len = 0.95 * (0.95 + 0.1 * h01(k * 3.7 + 1)), dz = 0.05 * (h01(k * 5.3 + 2) - 0.5), pts = [];
      for (const y of [dz - len / 2, dz + len / 2]) for (let m = 0; m < 6; m++) { const t = Math.PI / 6 + (m * Math.PI) / 3; pts.push(Math.cos(t) * R, y, Math.sin(t) * R); }
      f.patternShift(f.hull(pts, 'wood', b.col(0x6a4e34, 0.14), { pattern: PAT.BARK }), 0, 2, 0);   // (no trunk-foot moss)
    }
  });
}

export function buildHay(b, o) {
  const r = b.rng;
  b.tag('hay');
  b.box(0, 0.3, 0, 1.15, 0.64, 0.62, 'thatch', b.col(0xcaa64a, 0.08));
  if (o.stack ?? r() < 0.5) { b.box(0.95, 0.3, 0.1, 0.62, 0.64, 1.1, 'thatch', b.col(0xcaa64a, 0.08)); b.frame(0.3, 0.62, 0, 0.3).box(0, 0.3, 0, 1.1, 0.6, 0.6, 'thatch', b.col(0xcaa64a, 0.08)); }
}

export function buildScarecrow(b, o) {
  const r = b.rng;
  b.tag('scarecrow');
  b.box(0, 0.8, 0, 0.09, 2.0, 0.09, 'wood', b.col(0x5a4330, 0.1));
  b.box(0, 1.35, 0.08, 1.3, 0.07, 0.07, 'wood', b.col(0x5a4330, 0.1));
  b.box(0, 1.3, 0, 0.5, 0.62, 0.2, 'thatch', b.col(0x9a4a3a, 0.08));
  b.hull(blob(r, 0, 1.93, 0, 0.2, 0.22, 0.2, 10, 0.1), 'thatch', b.col(0xcdb27a, 0.05));
  b.hull(frustum(0, 0, 2.05, 2.4, 0.42, 0.001, 8, 0), 'thatch', b.col(0x6b5a3a, 0.08));
}

/** Signpost: a post with a little pitched cap and a diagonal strut under each framed board (CRATE on a long face: frame, no brace). */
export function buildSign(b, o) {
  b.tag('sign');
  const pc = b.col(0x5a4330, 0.1).clone(), D = new Deco();
  // pitched cap on the post top (y 2.1): ridge along z, eaves 3 cm proud of the post
  const e = 0.08, yt = 2.1, yr = 2.19, ez = 0.08;
  const ins = [0, yt - 0.05, 0], R0 = [0, yr, ez], R1 = [0, yr, -ez], E = (x, z) => [x, yt - 0.01, z];
  D.group(0, yt, 0);
  D.triOut(R0, E(-e, ez), E(-e, -ez), ins, 0.8).triOut(R0, E(-e, -ez), R1, ins, 0.8);
  D.triOut(R0, E(e, ez), E(e, -ez), ins, 0.8).triOut(R0, E(e, -ez), R1, ins, 0.8);
  D.triOut(R0, E(-e, ez), E(e, ez), ins, 0.9).triOut(R1, E(-e, -ez), E(e, -ez), ins, 0.9);
  // struts: from the post's side up under the outer half of each board
  D.group(0.05, 1.55, 0.03);
  bar(D, [0.04, 1.52, 0.03], [0.46, 1.8, 0.03], 0.035, 0.9);
  D.group(-0.05, 1.25, -0.03);
  bar(D, [-0.04, 1.22, -0.03], [-0.46, 1.5, -0.03], 0.035, 0.9);
  b.hull(boxPts(0.1, 2.3, 0.1, 0, 0.95, 0), 'wood', pc, { deco: D });
  b.box(0.3, 1.9, 0.07, 0.8, 0.2, 0.04, 'plank', b.col(0x9a7448, 0.08), null, PAT.CRATE);
  b.box(-0.3, 1.6, -0.07, 0.8, 0.2, 0.04, 'plank', b.col(0x9a7448, 0.08), null, PAT.CRATE);
}

/** Hand cart: two spoked wheels with iron tyres and hubs (WHEEL), a boarded bed, shafts and a load of ribbed pumpkins. */
export function buildCart(b, o) {
  const r = b.rng;
  b.tag('cart');
  for (const s of [-1, 1]) {
    const wc = b.col(0x5a4330, 0.1).clone(), D = new Deco();
    D.group(0, 0, 0);
    cyl(D, [0, -0.1, 0], [0, 0.1, 0], 0.075, 6, 0.9, 0.8);                   // hub through the wheel (local Y = the axle)
    b.frame(0, 0.42, s * 0.69, 0, qe(Math.PI / 2, 0, 0)).hull(frustum(0, 0, -0.04, 0.04, 0.43, 0.43, 12, Math.PI / 12), 'wood', wc, { pattern: PAT.WHEEL, deco: D });
  }
  b.box(0, 0.42, 0, 0.1, 0.1, 1.3, 'wood', b.col(0x4a3828, 0.1));
  b.box(0, 0.51, 0, 1.8, 0.08, 1.0, 'plank', b.col(0x8a6642, 0.1), null, PAT.BOARDS);
  for (const s of [-1, 1]) b.box(0, 0.7, s * 0.475, 1.8, 0.3, 0.05, 'plank', b.col(0x8a6642, 0.1), null, PAT.BOARDS);
  for (const s of [-1, 1]) b.box(1.5, 0.51, s * 0.4, 1.2, 0.06, 0.06, 'wood', b.col(0x4a3828, 0.1));
  for (let i = 0; i < (b.detail === 0 ? 1 : 3); i++) {
    const cx = -0.5 + i * 0.5, cz = r.range(-0.15, 0.15), f = b.frame(cx, 0.645, cz);
    const pts = blob(r, 0, 0, 0, 0.22, 0.19, 0.22, 12, 0.1, 0.5), pc = b.col(0xd9822b, 0.08).clone(), D = new Deco();
    D.group(0, 0.16, 0);
    limb(D, [0, 0.13, 0], [0.025, 0.24, 0.015], 0.028, 0.014, 3, kOf(pc, 0x5b5a2c));   // stem
    f.hull(pts, 'leaves', pc, { pattern: PAT.FLUTED, deco: D });
  }
}
