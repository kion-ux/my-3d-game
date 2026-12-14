// The colosseum (闘技場, sandbox design 2.1.2): a building-free arena map of the classic 128 m window. A flat sand floor
// (y 6.00, r <= 24) ringed by a destructible limestone podium wall with four gates, a terraced earth bank (the stands,
// terrain: deformable) up to a grassy crest at 9.6 m with banner poles, a bare outer slope down to the beach and the sea.
// The floor stands 6.6 m above the water table, so blasts dig deep craters (bedrock limit info.maxDig = 5 m below the
// original surface) without ever reaching water. Deterministic for a seed: the seed varies only the outer slope noise
// and the blocks' colour jitter; the floor is always exactly 6.00.
//
// arenaRows(kind) is the shared piece layout: 'full' = this map (20 wall arcs, 4 gates, 12 poles, 8 braziers, the dojo
// deck, 2 signs; about 570 pieces), 'poi' = the reduced colosseum POI of the open world (PREFABS.arena: 8 wall arcs,
// 4 lamps, 2 signs). Rows are [blueprint, lx, lz, yaw, opts, minDetail] in the local frame of prefabs.js (polar angle
// a = 0 -> local +Z); in this map local = world.
import * as THREE from 'three';
import { lerp, smoothstep, fbm2, DEG } from '../../core/math.js';
import { SOIL } from '../Terrain.js';
import { BANNER_COLORS } from '../blueprints/arena.js';
import { registerLayout } from './index.js';

export const ARENA = Object.freeze({
  floorY: 6.0,          // sand floor height (m)
  floorR: 24,           // radius of the exactly flat fighting floor (m)
  flatR: 25.2,          // the floor level runs on under the wall to here
  wallR: 24.6,          // ring wall centre line (m)
  arc: 15.6,            // deg per wall arc (5 arcs per quadrant)
  gap: 12,              // deg per gate gap
  tiers: [[26.0, 7.2], [28.3, 8.4], [30.6, 9.6]],   // [radius where the tier top starts, height]
  crestR: 32,           // outer edge of the crest
  slopeR: 50,           // the outer slope reaches the beach here (y 1.2)
  beachY: 1.2,
  shoreR: 61.5,
  gateHW: 2.6,          // half width of the gate corridors through the bank (flat part)
  gateBlend: 1.6,
  maxDig: 5,
});
const SEA_Y = -1.9, DEEP_Y = -3.5;

const polar = (R, aDeg) => [R * Math.sin(aDeg * DEG), R * Math.cos(aDeg * DEG)];
const faceIn = (x, z) => Math.atan2(-x, -z);          // blueprint yaw turning local +Z toward the centre

/** Shared piece rows of the colosseum ('full' map or the open world's 'poi'). */
export function arenaRows(kind = 'full') {
  const rows = [], A = ARENA;
  if (kind === 'poi') {
    for (let k = 0; k < 8; k++) { const a = k * 45 + 22.5, [x, z] = polar(A.wallR, a); rows.push(['arena_wall', x, z, faceIn(x, z), { R: A.wallR, arc: A.arc }, 0]); }
    for (let k = 0; k < 4; k++) { const a = k * 90 + 45, [x, z] = polar(27, a); rows.push(['lamp', x, z, (a * Math.PI) / 180 + Math.PI, {}, 0]); }
    rows.push(['sign', 2.2, 10, 0, {}, 0], ['sign', -2.2, -10, Math.PI, {}, 0]);
    return rows;
  }
  for (let q = 0; q < 4; q++) {
    for (let j = 0; j < 5; j++) {
      const a = q * 90 + A.gap / 2 + A.arc * (j + 0.5), [x, z] = polar(A.wallR, a);
      rows.push(['arena_wall', x, z, faceIn(x, z), { R: A.wallR, arc: A.arc }, 0]);
    }
    const [gx, gz] = polar(A.wallR, q * 90);
    rows.push(['arena_gate', gx, gz, faceIn(gx, gz), { R: A.wallR }, 0]);
  }
  for (let k = 0; k < 12; k++) { const a = 15 + k * 30, [x, z] = polar(31.2, a); rows.push(['banner_pole', x, z, faceIn(x, z), { color: BANNER_COLORS[k % 3] }, 0]); }
  for (let k = 0; k < 8; k++) { const a = 22.5 + k * 45, [x, z] = polar(22.9, a); rows.push(['brazier', x, z, faceIn(x, z), { lit: true }, 0]); }
  rows.push(['dojo_deck', -17, 0, Math.PI / 2, {}, 0]);
  rows.push(['sign', 2.2, 10, 0, {}, 0], ['sign', -2.2, -10, Math.PI, {}, 0]);
  return rows;
}

/** Height and soil of the colosseum at (x, z) (no noise); returns [h, soil, grass]. Exported for the unit test. */
export function arenaProfile(x, z, noise = 0) {
  const A = ARENA, r = Math.hypot(x, z);
  let h, soil, grass = 0;
  if (r <= A.flatR) { h = A.floorY; soil = SOIL.SAND; }
  else if (r <= A.crestR) {
    // terraced bank: smooth risers (about 0.8 m wide) between flat tier tops
    h = A.floorY;
    for (let k = 0; k < A.tiers.length; k++) {
      const [tr, th] = A.tiers[k], lo = k === 0 ? A.floorY : A.tiers[k - 1][1];
      h += (th - lo) * smoothstep(tr - 0.8, tr, r);
    }
    const top = r > A.tiers[2][0] - 0.05;
    soil = top ? SOIL.GRASS : riser(r) ? SOIL.ROCK : SOIL.PATH;
    grass = top ? 0.55 : 0;
  } else if (r <= A.slopeR) {
    const t = smoothstep(A.crestR, A.slopeR, r);
    h = lerp(A.tiers[2][1], A.beachY, t) + noise * smoothstep(A.crestR, A.crestR + 4, r);
    soil = SOIL.GRASS; grass = 0.8;
  } else {
    h = lerp(A.beachY + noise * (1 - smoothstep(A.slopeR, A.slopeR + 4, r)), SEA_Y, smoothstep(A.slopeR, A.shoreR, r));
    soil = SOIL.SAND; grass = 0;
  }
  // gate corridors through the bank (compass axes): floor level to the crest, then a ramp down to the beach
  if (r > A.floorR) {
    const ax = Math.abs(x), az = Math.abs(z), lat = Math.min(ax, az), along = Math.max(ax, az);
    const w = 1 - smoothstep(A.gateHW, A.gateHW + A.gateBlend, lat);
    if (w > 0) {
      const ramp = along <= A.crestR ? A.floorY : lerp(A.floorY, A.beachY, smoothstep(A.crestR, A.slopeR + 2, along));
      if (ramp < h) {
        h = lerp(h, ramp, w);
        if (w > 0.5 && r <= A.slopeR) { soil = SOIL.PATH; grass = 0; }
      }
    }
  }
  return [h, soil, grass];
}

/** On a riser of the terraced bank (rock face), not on a tier top. */
function riser(r) { for (const [tr] of ARENA.tiers) if (r > tr - 0.85 && r < tr + 0.05) return true; return false; }

/** Height map of the colosseum on the terrain grid (same GenMap shape as WorldGen's village genMap). */
export function genArenaMap(seed, N, half) {
  const n = N * N, H = new Float32Array(n), S = new Uint8Array(n), G = new Float32Array(n), T = new Float32Array(n).fill(-1);
  const sn = (k) => ((seed ^ Math.imul(k, 0x9e3779b1)) >>> 0) % 100003;
  for (let iz = 0; iz < N; iz++) for (let ix = 0; ix < N; ix++) {
    const i = iz * N + ix, x = ix - half, z = iz - half, r = Math.hypot(x, z);
    const noise = fbm2(x * 0.07 + 3.1, z * 0.07 - 1.7, 3, sn(1)) * 0.55;
    let [h, soil, grass] = arenaProfile(x, z, noise);
    // the mesh border always ends under water (as in the village)
    const bd = Math.max(Math.abs(x), Math.abs(z)), seaY = lerp(SEA_Y, DEEP_Y, smoothstep(51, 62, bd));
    if (r > ARENA.slopeR) h = Math.min(h, lerp(h, seaY, smoothstep(ARENA.shoreR - 4, ARENA.shoreR + 2, r)));
    h = lerp(h, seaY, smoothstep(61.5, 63.6, bd));
    if (h < -0.9) { soil = SOIL.RIVERBED; grass = 0; }
    H[i] = h; S[i] = soil; G[i] = grass;
    // raked sand: broad soft bands of tint on the floor; slight variation on the bank
    if (r <= ARENA.flatR) T[i] = 0.42 + 0.16 * fbm2(x * 0.11, z * 0.11, 2, sn(2));
    else if (r <= ARENA.crestR) T[i] = 0.45 + 0.2 * fbm2(x * 0.3, z * 0.3, 2, sn(3));
  }
  return { N, half, seed, H, S, G, T };
}

/** populate: the shared rows as stored instances (no pads: the floor is flat by construction). */
function populate(gen, map) {
  const seed = gen.seed;
  let n = 0;
  gen.instances = []; gen._plan = gen.instances; gen.anchors = {};
  for (const [name, x, z, yaw, opts, minDetail] of arenaRows('full')) {
    if ((minDetail || 0) > gen.detail) { n++; continue; }
    const inst = { name, x, z, yaw, opts: { ...opts }, seed: (seed + 7919 * ++n) >>> 0, structure: null, y: undefined, pad: null };
    gen.instances.push(inst);
  }
  void map;
  gen.anchors.center = new THREE.Vector3(0, ARENA.floorY, 0);
  gen.anchors.dojo = new THREE.Vector3(-17, ARENA.floorY, 0);
}

/** Spawn data (see LayoutPoints in ./index.js). */
function points(gen, P) {
  const look = (x, z, tx = 0, tz = 0) => Math.atan2(x - tx, z - tz);           // yaw looking from (x, z) toward (tx, tz)
  const out = {};
  out.center = P(0, 0, 0);
  out.floorR = ARENA.floorR;
  out.player = P(0, 15, look(0, 15));
  out.duel = [P(0, 10, look(0, 10)), P(0, -10, look(0, -10))];
  out.pveEnemy = [];
  for (let k = 0; k < 8; k++) { const a = k * 45; if (a === 270) continue; const [x, z] = polar(18, a + 22.5); out.pveEnemy.push(P(x, z, look(x, z))); }
  out.gates = [[0, -23], [23, 0], [0, 23]].map(([x, z]) => P(x, z, look(x, z)));
  out.online = [];
  for (let k = 0; k < 8; k++) { const [x, z] = polar(12, k * 45 + 22.5); out.online.push(P(x, z, look(x, z))); }
  out.dojo = P(-13.5, 0, Math.PI / 2);          // on the deck's arena edge, looking west across the deck (toward -X)
  out.dojo.y += 0.12;
  out.title = null;
  return out;
}

export const ARENA_LAYOUT = {
  id: 'arena',
  name: '闘技場',
  glyph: '闘',
  genMap: genArenaMap,
  populate,
  points,
  info: { buildings: false, water: true, floorY: ARENA.floorY, maxDig: ARENA.maxDig },
};

registerLayout(ARENA_LAYOUT);
