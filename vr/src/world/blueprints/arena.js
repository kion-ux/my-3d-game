// Colosseum (闘技場) blueprints: the destructible ring wall (arena_wall: one arc of the podium wall), the four gates
// (arena_gate), the banner poles on the bank crest (banner_pole) and the practice deck of the dojo corner (dojo_deck).
// Boxes only, except the fluted gate drums (hulls). Every piece is held up (grounded or face contact) on every tier;
// the arena has no buildings: everything here is a wall, a post or a floor.
// Local frames (kit.js): origin on the ground, +Z = front. arena_wall / arena_gate: origin = the arc / gap middle on the
// ring, +Z toward the ring centre, which lies at local (0, 0, R).
import { DEG } from '../../core/math.js';
import { frustum, qy, PAT } from './kit.js';

const LIME = 0xbcae90;          // warm limestone of the podium wall
const LIME_DARK = 0xa3967a;
const COPING = 0xd3c8ad;
const BRICK_BAND = 0xa35a3e;
const TIMBER = 0x5a4029;
const DECK = 0x9c7448;
/** Banner cloth colours (sRGB): crimson, deep blue, ochre. */
export const BANNER_COLORS = [0x9e2a2b, 0x2f4f86, 0xc79a34];

/** Wall height (m): three courses of 0.7 m and a 0.3 m coping. */
export const WALL_H = 2.4;
/** Wall thickness (m). */
export const WALL_T = 0.7;

/** Local position + yaw of the ring point at angle phi (rad) from the arc middle, radius R (see the header). */
function ringAt(R, phi) { return [-R * Math.sin(phi), R - R * Math.cos(phi)]; }

/**
 * One arc of the podium wall. opts: { arc = 15.6 (deg), R = 24.6 (ring radius of the wall centre line) }.
 * Courses 0 and 2: 5 limestone blocks, course 1: a brick band laid half a block off (4 + 2 halves), coping: 5 stones
 * 0.15 m wider than the wall. 21 boxes.
 */
export function buildArenaWall(b, o) {
  const R = o.R ?? 24.6, A = (o.arc ?? 15.6) * DEG, n = 5, step = A / n;
  const ch = 0.7, gap = 0.012;
  b.tag('arena_wall');
  const block = (p0, p1, y0, y1, t, mat, color, pattern) => {
    const pm = (p0 + p1) / 2, [x, z] = ringAt(R, pm), len = 2 * R * Math.sin((p1 - p0) / 2) - gap;
    return b.box(x, (y0 + y1) / 2, z, len, y1 - y0, t, mat, color, qy(pm), pattern);
  };
  for (let k = 0; k < 3; k++) {
    const y0 = k === 0 ? -0.2 : k * ch, y1 = (k + 1) * ch;
    if (k === 1) {
      // brick band, half a block off: two half blocks at the arc ends
      const cuts = [-A / 2, -A / 2 + step / 2];
      for (let i = 1; i < n; i++) cuts.push(-A / 2 + step / 2 + i * step);
      cuts.push(A / 2);
      for (let i = 0; i + 1 < cuts.length; i++) block(cuts[i], cuts[i + 1], y0, y1, WALL_T, 'brick', b.col(BRICK_BAND, 0.08));
    } else {
      for (let i = 0; i < n; i++) block(-A / 2 + i * step, -A / 2 + (i + 1) * step, y0, y1, WALL_T, 'stone', b.mix(LIME, LIME_DARK, k === 0 ? 0.45 : 0.1, 0.06));
    }
  }
  for (let i = 0; i < n; i++) block(-A / 2 + i * step, -A / 2 + (i + 1) * step, 3 * ch, WALL_H, WALL_T + 0.15, 'stone', b.col(COPING, 0.05));
}

/**
 * A gate in a gap of the ring wall. opts: { R = 24.6, open = 3.4 (passage width between the pillars, m) }.
 * Two pillars of three fluted drums, a lintel, a crest stone on it and two door leaves of three planks swung open
 * into the arena. 14 pieces (6 hulls).
 */
export function buildArenaGate(b, o) {
  const open = o.open ?? 3.4, pr = 0.45, px = open / 2 + pr, top = 2.95;
  b.tag('arena_gate');
  const ys = [-0.15, 0.95, 1.95, top];
  for (const s of [-1, 1]) {
    for (let k = 0; k < 3; k++) {
      const p = b.hull(frustum(s * px, 0, ys[k], ys[k + 1], pr, pr * (k === 2 ? 0.94 : 0.97), 8, Math.PI / 8), 'stone', b.mix(LIME, LIME_DARK, k === 0 ? 0.4 : 0.1, 0.05), { pattern: PAT.FLUTED });
      b.patternAt(p, 0, ys[k] + 0.5, 0);
    }
  }
  const lw = 2 * px + 2 * pr * 0.9;
  b.box(0, top + 0.25, 0, lw, 0.5, 0.95, 'stone', b.col(COPING, 0.04));
  b.box(0, top + 0.72, 0, 1.3, 0.44, 0.7, 'stone', b.col(LIME, 0.05));
  // door leaves: hinged at the inner side of each pillar, swung open ~80 deg into the arena
  const leaf = 1.65, pw = leaf / 3, th = 0.09, hgt = 2.3;
  for (const s of [-1, 1]) {
    const hx = s * (open / 2 + 0.06), hz = pr + 0.06, a = s * 10 * DEG;       // leaf direction: +Z splayed outward
    const dx = Math.sin(a), dz = Math.cos(a);
    for (let k = 0; k < 3; k++) {
      const c = (k + 0.5) * pw;
      b.box(hx + dx * c, hgt / 2 - 0.02, hz + dz * c, th, hgt, pw - 0.015, 'plank', b.col(TIMBER, 0.08), qy(a), PAT.BOARDS);
    }
  }
}

/**
 * Banner pole on the bank crest: a square post, a crossbar on its top and a hanging cloth (thatch with the CLOTH pattern)
 * facing local +Z. opts: { color (sRGB hex of the cloth), h = 4.6 }. 3 boxes.
 */
export function buildBannerPole(b, o) {
  const H = o.h ?? 4.6, color = o.color ?? BANNER_COLORS[0];
  b.tag('banner_pole');
  b.box(0, (H - 0.4) / 2 - 0.2, 0, 0.14, H, 0.14, 'wood', b.col(TIMBER, 0.06));
  const yb = H - 0.4;                                  // post top
  b.box(0, yb + 0.04, 0.05, 1.3, 0.08, 0.14, 'wood', b.col(TIMBER, 0.06));
  b.box(0, yb - 1.0, 0.1, 1.0, 2.0, 0.03, 'thatch', b.col(color, 0.05), null, PAT.CLOTH);
}

/**
 * Practice deck of the dojo corner (稽古場): 6 x 8 m plank floor (12 planks, local Z = the long axis, +Z toward the
 * arena), two low rails along the long sides, a weapon rack frame at the back end (local -Z) and the post of the
 * readout board. 26 boxes.
 */
export function buildDojoDeck(b) {
  const W = 6, L = 8, T = 0.12, np = 12, pw = W / np;
  b.tag('dojo_deck');
  for (let i = 0; i < np; i++) b.box(-W / 2 + (i + 0.5) * pw, T / 2, 0, pw - 0.012, T, L, 'plank', b.col(DECK, 0.07), null, PAT.BOARDS);
  // rails: 3 posts standing on the outermost planks, a rail bar on top
  for (const s of [-1, 1]) {
    const x = s * (W / 2 - pw / 2);
    for (const z of [-L / 2 + 0.3, 0, L / 2 - 0.3]) b.box(x, T + 0.3, z, 0.12, 0.6, 0.12, 'wood', b.col(TIMBER, 0.06));
    b.box(x, T + 0.64, 0, 0.12, 0.08, L - 0.4, 'wood', b.col(TIMBER, 0.06));
  }
  // weapon rack at the back: two uprights, a top bar on them, a lower bar against their front faces
  const rz = -L / 2 + 0.5;
  for (const s of [-1, 1]) b.box(s * 1.0, T + 0.7, rz, 0.1, 1.4, 0.1, 'wood', b.col(TIMBER, 0.06));
  b.box(0, T + 1.44, rz, 2.3, 0.08, 0.1, 'wood', b.col(TIMBER, 0.06));
  b.box(0, T + 0.8, rz + 0.08, 2.3, 0.06, 0.06, 'wood', b.col(TIMBER, 0.06));
  // readout board: a post near the back corner, the board resting on its top
  b.box(W / 2 - 1.0, T + 0.8, -L / 2 + 1.6, 0.12, 1.6, 0.12, 'wood', b.col(TIMBER, 0.06));
  b.box(W / 2 - 1.0, T + 1.9, -L / 2 + 1.6, 0.9, 0.6, 0.06, 'plank', b.col(0x6b4a2e, 0.05), qy(Math.PI / 2), PAT.BOARDS);
}

/** Registry rows (merged into BLUEPRINTS by blueprints/index.js). No pads: the arena floor is flat by construction. */
export const ARENA_BLUEPRINTS = {
  arena_wall: { build: buildArenaWall },
  arena_gate: { build: buildArenaGate },
  banner_pole: { build: buildBannerPole },
  dojo_deck: { build: buildDojoDeck },
};
