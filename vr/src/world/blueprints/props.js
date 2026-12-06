// Small props that tell the village's little stories: crate stacks, barrels, fences, lamp posts, benches,
// woodpiles, hay bales, a scarecrow, signposts and a hand cart. All physically destructible pieces.
import * as THREE from 'three';
import { TAU } from '../../core/math.js';
import { frustum, blob, qz, qe } from './kit.js';

const LANTERN = new THREE.Color().setRGB(2.8, 1.8, 0.7);     // brighter than white = a light source (emissive, see PieceRenderer)

/** Bulged octagonal barrel points (24 = the convex point cap). */
function barrelPts(cx, cz, y0, h, rad) {
  const out = frustum(cx, cz, y0, y0 + h / 2, rad * 0.84, rad, 8, 0);
  for (let i = 0; i < 8; i++) { const a = (i * TAU) / 8; out.push(cx + Math.cos(a) * rad * 0.84, y0 + h, cz + Math.sin(a) * rad * 0.84); }
  return out;
}

export function buildBarrel(b, o) {
  b.tag('barrel');
  b.hull(barrelPts(0, 0, -0.02, 0.95, 0.36), 'wood', b.col(0x7a5636, 0.1));
}

/** Stack of crates (+ a barrel). o: { count, barrel } */
export function buildCrates(b, o) {
  const r = b.rng, L = b.detail, n = o.count ?? [3, 4, 6][L];
  const base = Math.min(n, n > 4 ? 3 : 2), placed = [];
  let x = -0.8;
  b.tag('crate');
  const crate = (cx, cy, s) => b.frame(cx, cy, r.range(-0.1, 0.1), r.range(-0.3, 0.3)).box(0, 0, 0, s, s, s, 'plank', b.col(0x9a7448, 0.12));
  for (let i = 0; i < base; i++) { const s = r.range(0.62, 0.85); placed.push({ x: x + s / 2, s }); crate(x + s / 2, s / 2 - 0.02, s); x += s + 0.08; }
  for (let i = base; i < Math.min(n, base * 2); i++) { const u = placed[i - base], s = u.s * r.range(0.72, 0.9); crate(u.x, u.s - 0.02 + s / 2, s); }
  if (L > 0 && o.barrel !== false) { b.tag('barrel'); b.hull(barrelPts(x + 0.45, 0.1, -0.02, 0.95, 0.36), 'wood', b.col(0x7a5636, 0.1)); }
}

/** Post-and-rail fence from the origin along +X, following the ground. o: { len } */
export function buildFence(b, o) {
  const L = b.detail, len = o.len ?? 8, n = Math.max(1, Math.round(len / 2.3)), sp = len / n, ys = [];
  for (let i = 0; i <= n; i++) ys.push(b.groundY(i * sp, 0));
  b.tag('fence-post');
  for (let i = 0; i <= n; i++) b.box(i * sp, ys[i] + 0.4, 0, 0.13, 1.3, 0.13, 'wood', b.col(0x6e5238, 0.1));
  b.tag('fence-rail');
  for (let i = 0; i < n; i++) {
    const dy = ys[i + 1] - ys[i], ang = Math.atan2(dy, sp), ln = Math.hypot(sp, dy) * (1 - 0.13 / sp) + 0.04;
    for (const h of L === 0 ? [0.72] : [0.42, 0.86]) b.box((i + 0.5) * sp, (ys[i] + ys[i + 1]) / 2 + h, 0, ln, 0.11, 0.07, 'plank', b.col(0x8a6a48, 0.12), ang ? qz(ang) : null);
  }
}

/** Lamp post with a glowing lantern hanging from an arm (arm points to +Z). */
export function buildLamp(b, o) {
  b.tag('lamp');
  b.box(0, 1.2, 0, 0.14, 2.9, 0.14, 'wood', b.col(0x3a3028, 0.08));
  b.box(0, 2.5, 0.37, 0.08, 0.08, 0.6, 'wood', b.col(0x3a3028, 0.08));
  b.glowAt(b.box(0, 2.32, 0.55, 0.22, 0.28, 0.22, 'crystal', LANTERN), { halo: 1.15, pool: 4.2 });
  if (b.detail > 0) b.box(0, 2.16, 0.55, 0.28, 0.04, 0.28, 'iron', b.col(0x3c3c40, 0.05));
}

export function buildBench(b, o) {
  b.tag('bench');
  for (const s of [-1, 1]) b.box(s * 0.6, 0.2, 0, 0.1, 0.44, 0.4, 'wood', b.col(0x5a4330, 0.1));
  b.box(0, 0.455, 0, 1.6, 0.07, 0.42, 'plank', b.col(0x8a6642, 0.1));
  b.box(0, 0.49 + 0.17, -0.185, 1.6, 0.34, 0.05, 'plank', b.col(0x8a6642, 0.1));
}

export function buildWoodpile(b, o) {
  const rows = b.detail === 0 ? [3, 2] : [4, 3, 2];
  b.tag('log');
  rows.forEach((n, j) => { for (let i = 0; i < n; i++) b.box((i - (n - 1) / 2) * 0.24, 0.1 + j * 0.22, 0, 0.22, 0.22, 0.95, 'wood', b.col(0x7a5a3a, 0.14)); });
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

export function buildSign(b, o) {
  b.tag('sign');
  b.box(0, 0.95, 0, 0.1, 2.3, 0.1, 'wood', b.col(0x5a4330, 0.1));
  b.box(0.3, 1.9, 0.07, 0.8, 0.2, 0.04, 'plank', b.col(0x9a7448, 0.08));
  b.box(-0.3, 1.6, -0.07, 0.8, 0.2, 0.04, 'plank', b.col(0x9a7448, 0.08));
}

/** Hand cart with two wheels and a load of pumpkins. */
export function buildCart(b, o) {
  const r = b.rng;
  b.tag('cart');
  for (const s of [-1, 1]) b.frame(0, 0.42, s * 0.69, 0, qe(Math.PI / 2, 0, 0)).hull(frustum(0, 0, -0.04, 0.04, 0.43, 0.43, 8, Math.PI / 8), 'wood', b.col(0x5a4330, 0.1));
  b.box(0, 0.42, 0, 0.1, 0.1, 1.3, 'wood', b.col(0x4a3828, 0.1));
  b.box(0, 0.51, 0, 1.8, 0.08, 1.0, 'plank', b.col(0x8a6642, 0.1));
  for (const s of [-1, 1]) b.box(0, 0.7, s * 0.475, 1.8, 0.3, 0.05, 'plank', b.col(0x8a6642, 0.1));
  for (const s of [-1, 1]) b.box(1.5, 0.51, s * 0.4, 1.2, 0.06, 0.06, 'wood', b.col(0x4a3828, 0.1));
  for (let i = 0; i < (b.detail === 0 ? 1 : 3); i++) b.hull(blob(r, -0.5 + i * 0.5, 0.55 + 0.095, r.range(-0.15, 0.15), 0.22, 0.19, 0.22, 12, 0.1, 0.5), 'leaves', b.col(0xd9822b, 0.08));
}
