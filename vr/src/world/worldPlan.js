// The open world as a deterministic pure function of the seed (PLAN WP3, D1 / D6 / D7 / D11, table 1b):
// macro height / region / island grids, the 竜泉峡 gorge and the hub-river tail, Mirror Lake (an authored polygon
// with islands), the POI table with its deterministic site search, roads (MST + loops, A* on a 16 m grid, bridges),
// and the per-sample height / surface functions every runtime system uses (ChunkProvider, far terrain, map view).
// No runtime integration here: nothing reads the game, the terrain, the tier, the call order or the viewer.
// Height code: hash / value noise / sqrt / abs / floor / min / max only, results quantised to 1/256 m, so Chromium and
// node (and both net peers) get the same bits. Layout code (roads, POI yaws, prefab rows) may use trig but quantises.
//
// API (docs: PLAN WP3):
//   buildWorldPlan(seed, extent = 1024, opts = { hubOcc, hubPaths }) -> plan
//   baseHeight(plan, x, z)          pristine height (no hub stamp: WP7 blends it)            quantised to 1/256 m
//   carveHeight(plan, x, z)         river / lake carve surface, +Infinity where none applies (and inside the hub stamp)
//   baseSurface(plan, x, z, out)    { h, soil, grass, tint, wet, scorch, frozen, region, slope }
//   riverNear(plan, x, z, r, out?)  nearest river centre-line point { x, z, hw, dist, river } | null
//   roadDist(plan, x, z)            distance to the nearest road centre line (Infinity beyond 8 m)
//   poiAt(plan, x, z, pad = 0)      POI whose footprint disc (r + pad) holds the point (nearest centre) | null
//   isLand(plan, x, z)  regionAt(plan, x, z)  poiById(plan, id)  planHash(plan)  hubOccFromInstances(list, paths)
import { WORLD } from '../core/config.js';
import { makeRng, hash2, fbm2, smoothstep } from '../core/math.js';
import { REGIONS, REGION_ID, SEA, HUB_REGION, MASK, REF_EXTENT, islandMask, regionWeights, regionInto, profileHeight, salt, ihash, hash01 } from './regions.js';
import { PREFABS, rowRadius, prepRow, FROM_ORIGIN } from './prefabs.js';

// ------------------------------------------------------------------------------------------------ constants
export const BANK = 0.6;          // river bank floor (m)
export const RIVER_BED = -1.5;    // river bed: 0.9 m of water, wading
export const LAKE_BED = -1.9;     // lake bed: 1.3 m of water (r2 C9: the classic SEA_Y shelf depth, head above water)
export const SHELF = -1.9;        // wadeable shelf beyond the coast (island mask 1.0 .. 1.09)
export const DEEP = -6;           // deep sea beyond the push-back current (reachable only by flying)
const BEACH = 0.7;                // beach crest the land fades to before it slopes into the shelf
const FLOOR = 12;                 // m of flat bank floor beyond the channel edge (gorge floor)
const WALL = 0.9;                 // gorge / valley wall slope beyond the floor
const RIVER_REACH = 64;           // m beyond the channel edge where a river carve can still cut (carve >= H_MAX)
const LAKE_REACH = 82;            // m outside the lake polygon where the lake carve can still cut
const ROAD_FLAT = 1.6, ROAD_BLEND = 5.5, ROAD_W = 2.4, ROAD_REACH = 8;
const HQ = 256;                   // height quantum (1/256 m)
const qh = (h) => Math.round(h * HQ) / HQ;
const qp = (v) => Math.round(v * 256) / 256;      // positions: 1/256 m
const qa = (a) => Math.round(a * 4096) / 4096;    // angles: 1/4096 rad
const wl = () => WORLD.waterLevel ?? -0.6;
const now = () => (typeof performance !== 'undefined' ? performance.now() : Date.now());


// ------------------------------------------------------------------------------------------------ POI table (1b)
// anchor in the 1024 m reference frame; r = footprint radius; minor sites (vistas, stones, waystones, camps) only keep
// 60 m from any site, majors keep 120 m from each other and 150 m from the hub centre (D7). modes: WP10 / WP11 hooks.
export const POI_TABLE = [
  { id: 'hub', type: 'hub', x: 0, z: 0, region: 'H', r: 64, name: '灰燼の里', modes: [{ mode: 'title' }, { mode: 'sandbox' }] },
  { id: 'training', type: 'training', x: -160, z: 96, region: 'F', r: 22, name: '修練の野', modes: [{ mode: 'tutorial' }, { mode: 'ch_targets' }] },
  { id: 'colosseum', type: 'arena', x: -96, z: -160, region: 'F', r: 30, name: '黄昏の闘技場', modes: [{ mode: 'duel' }, { mode: 'online' }], arena: true },
  { id: 'shrine_field', type: 'shrine', x: 160, z: -96, region: 'F', r: 18, name: '野の祠', modes: [{ mode: 'pve', opts: { difficulty: 'easy' } }] },
  { id: 'shrine_wood', type: 'shrine', x: -224, z: -224, region: 'W', r: 18, name: '森の祠', modes: [{ mode: 'pve', opts: { difficulty: 'normal' } }] },
  { id: 'shrine_high', type: 'shrine', x: 32, z: -288, region: 'P', r: 18, name: '高地の祠', modes: [{ mode: 'pve', opts: { difficulty: 'hard' } }] },
  { id: 'shrine_ember', type: 'shrine', x: -352, z: -96, region: 'E', r: 18, name: '灼熱の祠', modes: [{ mode: 'pve', opts: { difficulty: 'extreme' } }] },
  { id: 'lair_colossus', type: 'lair', x: -352, z: 32, region: 'E', r: 28, name: '巨像の封印地', modes: [{ mode: 'ch_boss', opts: { boss: 'colossus' } }] },
  { id: 'lair_serpent', type: 'lair', x: 224, z: 96, region: 'L', r: 36, name: '天蛇の島', modes: [{ mode: 'ch_boss', opts: { boss: 'serpent' } }], island: true },
  { id: 'altar', type: 'altar', x: -96, z: -416, region: 'S', r: 16, name: '白嶺の祭壇', modes: [{ mode: 'ch_endless' }] },
  { id: 'hamlet', type: 'hamlet', x: -224, z: -32, region: 'W', r: 30, name: '若葉の集落', modes: [{ mode: 'ch_wrecker', opts: { record: 'wrecker_hamlet' } }] },
  { id: 'keep', type: 'keep', x: 352, z: -96, region: 'R', r: 26, name: '古王の砦', modes: [{ mode: 'online', opts: { rules: 'koth' } }], arena: true },
  { id: 'ruinfield', type: 'ruinfield', x: 224, z: -288, region: 'R', r: 24, name: '崩れた王都', modes: [] },
  { id: 'vista_east', type: 'vista', x: 352, z: -224, region: 'R', r: 10, name: '東の物見塔', modes: [], minor: true, reveals: 'R' },
  { id: 'quarry', type: 'quarry', x: -352, z: -352, region: 'Q', r: 30, name: '赤岩の石切場', modes: [], reveals: 'Q' },
  { id: 'lighthouse', type: 'lighthouse', x: 288, z: 224, region: 'C', r: 12, name: '潮騒の灯台', modes: [], reveals: 'L' },
  { id: 'vista_marsh', type: 'vista', x: -224, z: 160, region: 'M', r: 10, name: '霧沼の物見塔', modes: [], minor: true, reveals: 'M' },
  { id: 'stone_kaze', type: 'stone', x: 96, z: -160, region: 'F', r: 4, name: '試練石・風と念', modes: [{ mode: 'ch_forbidden', opts: { puzzle: 'kaze' } }], minor: true },
  { id: 'stone_hyoukyou', type: 'stone', x: 40, z: -200, region: 'P', r: 4, name: '試練石・氷の橋', modes: [{ mode: 'ch_forbidden', opts: { puzzle: 'hyoukyou' } }], minor: true, gorgeBank: true },
  { id: 'stone_dankai', type: 'stone', x: -96, z: -288, region: 'P', r: 4, name: '試練石・断壁', modes: [{ mode: 'ch_forbidden', opts: { puzzle: 'dankai' } }], minor: true },
  { id: 'stone_rensa', type: 'stone', x: 96, z: 32, region: 'F', r: 4, name: '試練石・炎の連鎖', modes: [{ mode: 'ch_forbidden', opts: { puzzle: 'rensa' } }], minor: true },
  { id: 'stone_juuryoku', type: 'stone', x: -352, z: -224, region: 'Q', r: 4, name: '試練石・引力崩し', modes: [{ mode: 'ch_forbidden', opts: { puzzle: 'juuryoku' } }], minor: true },
  { id: 'stone_raisui', type: 'stone', x: 128, z: 176, region: 'L', r: 4, name: '試練石・雷水', modes: [{ mode: 'ch_forbidden', opts: { puzzle: 'raisui' } }], minor: true },
  { id: 'way_hub', type: 'waystone', x: -26, z: 34, region: 'H', r: 3, name: '里の導石', modes: [], minor: true, inHub: true },
  { id: 'way_west', type: 'waystone', x: -224, z: -128, region: 'W', r: 3, name: '西の導石', modes: [], minor: true },
  { id: 'way_north', type: 'waystone', x: 96, z: -224, region: 'P', r: 3, name: '北の導石', modes: [], minor: true },
  { id: 'way_ember', type: 'waystone', x: -384, z: 96, region: 'E', r: 3, name: '灼土の導石', modes: [], minor: true },
  { id: 'way_east', type: 'waystone', x: 288, z: -160, region: 'R', r: 3, name: '東の導石', modes: [], minor: true },
  { id: 'way_lake', type: 'waystone', x: 160, z: 32, region: 'F', r: 3, name: '湖畔の導石', modes: [], minor: true },
  { id: 'camp_wood', type: 'camp', x: -288, z: -96, region: 'W', r: 14, name: '森の野営地', modes: [], minor: true },
  { id: 'camp_high', type: 'camp', x: 160, z: -288, region: 'P', r: 14, name: '高地の野営地', modes: [], minor: true },
  { id: 'camp_marsh', type: 'camp', x: -288, z: 160, region: 'M', r: 14, name: '沼の野営地', modes: [], minor: true },
  { id: 'camp_east', type: 'camp', x: 288, z: -32, region: 'W', r: 14, name: '東の野営地', modes: [], minor: true },
];
/** Hub gates where the world roads leave the hub stamp (table 1b). */
export const HUB_GATES = [{ id: 'gate_w', x: -58, z: 2 }, { id: 'gate_n', x: 2, z: -58 }, { id: 'gate_e', x: 58, z: -14 }, { id: 'gate_sw', x: -30, z: 58 }];
/** Stone puzzle fan in the stone's local frame (x0, x1, z0, z1): ahead of the player who stands at the stone facing
 *  local +Z (player yaw = poi.yaw + PI); Forbidden.at(fw, rt) = local (-rt, fw); fw 0..16, rt -3..9 (modes.md R5). */
export const STONE_FAN = [-9, 3, 0, 16];

// ------------------------------------------------------------------------------------------------ water features
// gorge 竜泉峡 (tarn -> hub tarn) and the r2 C2 hub-river tail (classic control points 9, 10 + 2 + 2 inside Mirror Lake)
const GORGE = [[40, -400], [60, -300], [45, -200], [30, -120], [22, -43]];
const GORGE_TARN = { x: 40, z: -400, r: 9 };
const TAIL = [[46.5, 59], [48, 72], [51, 90], [55, 110], [66, 128], [86, 138]];
// Mirror Lake: one authored polygon (hub SSE arm -> south channel -> main basin round the serpent island) + islands.
const LAKE_POLY = [
  [24, 54], [40, 48], [58, 50], [72, 64], [80, 86], [88, 108], [112, 118], [140, 116], [160, 112], [170, 100], [170, 80],
  [168, 62], [176, 44], [200, 30], [240, 24], [280, 30], [316, 44], [342, 70], [354, 104], [350, 140], [330, 170],
  [300, 190], [262, 198], [224, 194], [190, 180], [160, 162], [130, 156], [100, 154], [70, 148], [44, 132], [30, 104], [24, 80],
];
const LAKE_ISLANDS = [{ x: 224, z: 96, r: 41, poi: 'lair_serpent' }, { x: 300, z: 148, r: 17 }];
const LAKE_CENTRE = [292, 108];

// ------------------------------------------------------------------------------------------------ helpers
/** Scale an authored reference point by k, except points inside the hub square (the hub stamp never scales). */
const sc = (k, v, hubLocal) => (hubLocal ? v : v * k);
const inHubSq = (x, z) => Math.abs(x) <= 72 && Math.abs(z) <= 72;
/** Superellipse distance of the hub stamp (WorldGen genMap's dw without its noise term). */
export const hubDw = (x, z) => Math.sqrt(Math.sqrt(x * x * x * x + z * z * z * z));

function catmull(cp, sub) {
  const xs = [], zs = [], last = cp.length - 1;
  for (let i = 0; i < last; i++) {
    const p0 = cp[Math.max(i - 1, 0)], p1 = cp[i], p2 = cp[i + 1], p3 = cp[Math.min(i + 2, last)];
    for (let k = 0; k < sub; k++) {
      const t = k / sub, t2 = t * t, t3 = t2 * t;
      xs.push(qp(0.5 * (2 * p1[0] + (-p0[0] + p2[0]) * t + (2 * p0[0] - 5 * p1[0] + 4 * p2[0] - p3[0]) * t2 + (-p0[0] + 3 * p1[0] - 3 * p2[0] + p3[0]) * t3)));
      zs.push(qp(0.5 * (2 * p1[1] + (-p0[1] + p2[1]) * t + (2 * p0[1] - 5 * p1[1] + 4 * p2[1] - p3[1]) * t2 + (-p0[1] + 3 * p1[1] - 3 * p2[1] + p3[1]) * t3)));
    }
  }
  xs.push(cp[last][0]); zs.push(cp[last][1]);
  return { x: xs, z: zs };
}

/** River cross-section: carved surface height for distance e outside the channel edge (negative inside). */
export function riverCarve(e) {
  if (e <= -0.5) return RIVER_BED;
  if (e < 4.5) return RIVER_BED + (BANK - RIVER_BED) * smoothstep(-0.5, 4.5, e);
  if (e < FLOOR) return BANK;
  return BANK + (e - FLOOR) * WALL;
}
/** Lake shore profile: carved surface for signed distance sd inside the water body (negative outside). */
export function lakeCarve(sd) {
  if (sd >= 10) return LAKE_BED;
  if (sd > -6) return 0.9 + (LAKE_BED - 0.9) * smoothstep(-6, 10, sd);
  return 0.9 + (-6 - sd) * 0.6;
}

// segment store: stride 8 = ax, az, bx, bz, kind (0 river, 1 road), feature index, value at a, value at b
// (rivers: half width; roads: surface height)
const SEG = 8;

function buildSegGrid(plan, segs, nseg) {
  const cell = WORLD.tile ?? 32, n = Math.ceil(plan.extent / cell), x0 = -plan.half;
  const counts = new Int32Array(n * n + 1);
  const cellsOf = (i, fn) => {
    const o = i * SEG, kind = segs[o + 4], reach = kind === 0 ? Math.max(segs[o + 6], segs[o + 7]) + RIVER_REACH + 2 : ROAD_REACH + 1;
    const ax = Math.min(segs[o], segs[o + 2]) - reach, bx = Math.max(segs[o], segs[o + 2]) + reach;
    const az = Math.min(segs[o + 1], segs[o + 3]) - reach, bz = Math.max(segs[o + 1], segs[o + 3]) + reach;
    const c0 = Math.max(0, Math.floor((ax - x0) / cell)), c1 = Math.min(n - 1, Math.floor((bx - x0) / cell));
    const r0 = Math.max(0, Math.floor((az - x0) / cell)), r1 = Math.min(n - 1, Math.floor((bz - x0) / cell));
    for (let r = r0; r <= r1; r++) for (let c = c0; c <= c1; c++) {
      // exact reject: the cell is farther than reach from the segment
      const cx = x0 + (c + 0.5) * cell, cz = x0 + (r + 0.5) * cell;
      if (segDist(segs, o, cx, cz) > reach + cell * 0.7072) continue;
      fn(r * n + c);
    }
  };
  for (let i = 0; i < nseg; i++) cellsOf(i, (k) => { counts[k + 1]++; });
  for (let k = 0; k < n * n; k++) counts[k + 1] += counts[k];
  const items = new Int32Array(counts[n * n]), fill = counts.slice(0, n * n);
  for (let i = 0; i < nseg; i++) cellsOf(i, (k) => { items[fill[k]++] = i; });
  return { cell, n, x0, start: counts, items };
}

function segDist(S, o, x, z) {
  const ax = S[o], az = S[o + 1], dx = S[o + 2] - ax, dz = S[o + 3] - az, l2 = dx * dx + dz * dz;
  let t = l2 > 0 ? ((x - ax) * dx + (z - az) * dz) / l2 : 0;
  t = t < 0 ? 0 : t > 1 ? 1 : t;
  const ex = x - ax - dx * t, ez = z - az - dz * t;
  return Math.sqrt(ex * ex + ez * ez);
}

// ------------------------------------------------------------------------------------------------ build
/**
 * Build the world plan. opts.hubOcc: [[x, z, r], ...] occupancy circles of the hub village (`_layout`'s plan, see
 * hubOccFromInstances) so way_hub keeps 4 m from every one of them; without it a fixed list of the hub's
 * seed-independent structures is used (WP7 passes the real one).
 */
export function buildWorldPlan(seed, extent = REF_EXTENT, opts = {}) {
  const t0 = now();
  seed >>>= 0;
  const k = extent / REF_EXTENT, half = extent / 2;
  const plan = {
    version: 1, seed, extent, half, k,
    macro: null, rivers: [], lakes: [], roads: [], bridges: [], pois: [], gates: [], poiGrid: null, segGrid: null,
    segs: null, nseg: 0, stats: {}, _roadsReady: false, _padsReady: false,
  };
  const st = plan.stats;
  let t = now();
  buildMacro(plan);
  st.macroMs = now() - t;
  // --- water features
  t = now();
  const gj = GORGE.map(([x, z], i) => {
    const hub = inHubSq(x, z);
    let jx = 0, jz = 0;
    if (i > 0 && i < GORGE.length - 1 && i !== 2) { jx = (hash01(seed, 101, i) - 0.5) * 10; jz = (hash01(seed, 102, i) - 0.5) * 6; }
    return [sc(k, x, hub) + jx, sc(k, z, hub) + jz];
  });
  // midpoints with a seeded sideways meander (the control points themselves stay put: riverNear finds (45, -200))
  const gcp = [gj[0]];
  for (let i = 1; i < gj.length; i++) {
    const a = gj[i - 1], b = gj[i], dx = b[0] - a[0], dz = b[1] - a[1], l = Math.sqrt(dx * dx + dz * dz) || 1;
    const m = (hash01(seed, 103, i) - 0.5) * 2 * Math.min(7, l * 0.08);
    if (i < gj.length - 1 || l > 40) gcp.push([(a[0] + b[0]) / 2 - (dz / l) * m, (a[1] + b[1]) / 2 + (dx / l) * m]);
    gcp.push(b);
  }
  const gorge = catmull(gcp, 6);
  plan.rivers.push({ id: 'gorge', name: '竜泉峡', x: gorge.x, z: gorge.z, hw: gorge.x.map(() => 3), bed: RIVER_BED,
    tarn: { x: sc(k, GORGE_TARN.x), z: sc(k, GORGE_TARN.z), r: GORGE_TARN.r } });
  const tail = catmull(TAIL.map(([x, z]) => [sc(k, x, inHubSq(x, z)), sc(k, z, inHubSq(x, z))]), 6);
  plan.rivers.push({ id: 'hub_tail', name: '里川', x: tail.x, z: tail.z, hw: tail.x.map(() => 4.3), bed: RIVER_BED, tarn: null });
  const poly = LAKE_POLY.map(([x, z]) => [sc(k, x, inHubSq(x, z)), sc(k, z, inHubSq(x, z))]);
  plan.lakes.push({ id: 'mirror', name: '鏡湖', poly, bed: LAKE_BED, islands: LAKE_ISLANDS.map((i) => ({ x: sc(k, i.x), z: sc(k, i.z), r: i.r, poi: i.poi || null })),
    cx: sc(k, LAKE_CENTRE[0]), cz: sc(k, LAKE_CENTRE[1]) });
  buildLakeField(plan);
  setSegments(plan, []);
  st.waterMs = now() - t;
  // --- POIs (site search on the natural surface: macro + detail + coast + carves; no roads / pads yet)
  t = now();
  placePois(plan, opts);
  plan.poiGrid = buildPoiGrid(plan);
  plan._padsReady = true;
  st.poiMs = now() - t;
  // --- roads (+ bridges), then the segment grid with roads
  t = now();
  buildRoads(plan);
  plan._roadsReady = true;
  st.roadMs = now() - t;
  // --- distance field and POI rows (prefabs)
  t = now();
  buildDistField(plan);
  buildPoiRows(plan);
  st.rowMs = now() - t;
  st.buildMs = now() - t0;
  return plan;
}

// macro grids: H interior height (regional profile blend, no coast / carve / pad), M island mask, R dominant region
// (sea / coast applied), P surface channels [detail amp, grass, tint, scorch, snow, marsh]
function buildMacro(plan) {
  const { seed, extent, half, k } = plan, N = 257, cell = extent / (N - 1), x0 = -half;
  const H = new Float32Array(N * N), M = new Float32Array(N * N), R = new Uint8Array(N * N), P = new Float32Array(N * N * 6);
  const ids = new Uint8Array(4), ws = new Float32Array(4);
  for (let iz = 0; iz < N; iz++) for (let ix = 0; ix < N; ix++) {
    const j = iz * N + ix, x = x0 + ix * cell, z = x0 + iz * cell, xr = x / k, zr = z / k;
    const m = islandMask(seed, x, z, k);
    M[j] = m;
    // deep sea (mask >= 1.16, > 30 m beyond the 1.12 deep line: outside every bicubic footprint that matters): height
    // DEEP, no region work
    if (m >= 1.16) { H[j] = DEEP; R[j] = SEA; continue; }
    const n = regionWeights(seed, x, z, ids, ws, k);
    let h = 0, a = 0, gr = 0, ti = 0, scz = 0, sn = 0, ma = 0, best = 0;
    for (let i = 0; i < n; i++) {
      const id = ids[i], w = ws[i], row = REGIONS[id];
      h += w * profileHeight(id, seed, xr, zr);
      a += w * row.detail; gr += w * row.grass; ti += w * row.tint; scz += w * row.scorch; sn += w * row.snow; ma += w * row.marsh;
      if (w > ws[best]) best = i;
    }
    H[j] = h;
    R[j] = m >= MASK.coast ? SEA : m > 0.97 ? REGION_ID.C : ids[best];
    const o = j * 6;
    P[o] = a; P[o + 1] = gr; P[o + 2] = ti; P[o + 3] = scz; P[o + 4] = sn; P[o + 5] = ma;
  }
  plan.macro = { N, cell, x0, H, M, R, P, D: null };
  levelSites(plan);
}

// Site levelling: every POI anchor (but the hub and the lake island) gets a gentle plateau in the macro heights - the
// mean over r + 6 m, blended in at 75 % and faded out by r + 40 m - so the site search finds a flat pad near the authored
// anchor even in the ridged highlands. Deterministic (macro heights only), before any carve.
function levelSites(plan) {
  const M = plan.macro, N = M.N, H = M.H;
  for (const T of POI_TABLE) {
    if (T.type === 'hub' || T.island || T.inHub || T.r < 8) continue;
    const ax = T.x * plan.k, az = T.z * plan.k, r0 = T.r + 6, r1 = T.r + 40;
    const i0 = Math.max(0, Math.floor((ax - r1 - M.x0) / M.cell)), i1 = Math.min(N - 1, Math.ceil((ax + r1 - M.x0) / M.cell));
    const j0 = Math.max(0, Math.floor((az - r1 - M.x0) / M.cell)), j1 = Math.min(N - 1, Math.ceil((az + r1 - M.x0) / M.cell));
    let sum = 0, n = 0;
    for (let j = j0; j <= j1; j++) for (let i = i0; i <= i1; i++) {
      const dx = M.x0 + i * M.cell - ax, dz = M.x0 + j * M.cell - az;
      if (dx * dx + dz * dz <= r0 * r0) { sum += H[j * N + i]; n++; }
    }
    if (!n) continue;
    const mean = sum / n;
    for (let j = j0; j <= j1; j++) for (let i = i0; i <= i1; i++) {
      const dx = M.x0 + i * M.cell - ax, dz = M.x0 + j * M.cell - az, d = Math.sqrt(dx * dx + dz * dz);
      if (d >= r1) continue;
      const w = 0.75 * (1 - smoothstep(r0, r1, d)), o = j * N + i;
      H[o] += (mean - H[o]) * w;
    }
  }
}

// Lake signed-distance field (4 m nodes, bilinear) over the lake bbox + reach: sd > 0 inside the water body (islands are holes)
function buildLakeField(plan) {
  for (const L of plan.lakes) {
    let x0 = Infinity, z0 = Infinity, x1 = -Infinity, z1 = -Infinity;
    for (const [x, z] of L.poly) { x0 = Math.min(x0, x); z0 = Math.min(z0, z); x1 = Math.max(x1, x); z1 = Math.max(z1, z); }
    const cell = 4, pad = LAKE_REACH + 8;
    x0 = Math.floor((x0 - pad) / cell) * cell; z0 = Math.floor((z0 - pad) / cell) * cell;
    const nx = Math.ceil((x1 + pad - x0) / cell) + 1, nz = Math.ceil((z1 + pad - z0) / cell) + 1;
    const sd = new Float32Array(nx * nz);
    for (let iz = 0; iz < nz; iz++) for (let ix = 0; ix < nx; ix++) sd[iz * nx + ix] = lakeSdExact(L, x0 + ix * cell, z0 + iz * cell);
    L.field = { x0, z0, cell, nx, nz, sd };
  }
}
function lakeSdExact(L, x, z) {
  const P = L.poly, n = P.length;
  let inside = false, best = Infinity;
  for (let i = 0, j = n - 1; i < n; j = i++) {
    const ax = P[j][0], az = P[j][1], bx = P[i][0], bz = P[i][1];
    if ((bz > z) !== (az > z) && x < ((ax - bx) * (z - bz)) / (az - bz) + bx) inside = !inside;
    const dx = bx - ax, dz = bz - az, l2 = dx * dx + dz * dz;
    let t = ((x - ax) * dx + (z - az) * dz) / l2;
    t = t < 0 ? 0 : t > 1 ? 1 : t;
    const ex = x - ax - dx * t, ez = z - az - dz * t, d = ex * ex + ez * ez;
    if (d < best) best = d;
  }
  let sd = inside ? Math.sqrt(best) : -Math.sqrt(best);
  for (const isl of L.islands) { const dx = x - isl.x, dz = z - isl.z; sd = Math.min(sd, Math.sqrt(dx * dx + dz * dz) - isl.r); }
  return sd;
}
/** Signed distance into the nearest lake's water body (bilinear, 4 m field), -Infinity far from every lake. */
export function lakeSd(plan, x, z) {
  let best = -Infinity;
  for (let i = 0; i < plan.lakes.length; i++) {
    const F = plan.lakes[i].field;
    const gx = (x - F.x0) / F.cell, gz = (z - F.z0) / F.cell;
    if (gx < 0 || gz < 0 || gx >= F.nx - 1 || gz >= F.nz - 1) continue;
    const ix = Math.floor(gx), iz = Math.floor(gz), fx = gx - ix, fz = gz - iz, o = iz * F.nx + ix, S = F.sd;
    const v = (S[o] * (1 - fx) + S[o + 1] * fx) * (1 - fz) + (S[o + F.nx] * (1 - fx) + S[o + F.nx + 1] * fx) * fz;
    if (v > best) best = v;
  }
  return best;
}

function setSegments(plan, roads) {
  const list = [];
  plan.rivers.forEach((rv, ri) => {
    if (rv.tarn) list.push([rv.tarn.x, rv.tarn.z, rv.tarn.x, rv.tarn.z, 0, ri, rv.tarn.r, rv.tarn.r]);
    for (let i = 0; i < rv.x.length - 1; i++) list.push([rv.x[i], rv.z[i], rv.x[i + 1], rv.z[i + 1], 0, ri, rv.hw[i], rv.hw[i + 1]]);
  });
  roads.forEach((rd, ri) => { for (let i = 0; i < rd.pts.length - 1; i++) list.push([rd.pts[i][0], rd.pts[i][1], rd.pts[i + 1][0], rd.pts[i + 1][1], 1, ri, rd.h[i], rd.h[i + 1]]); });
  const segs = new Float64Array(list.length * SEG);
  list.forEach((s, i) => segs.set(s, i * SEG));
  plan.segs = segs; plan.nseg = list.length;
  plan.segGrid = buildSegGrid(plan, segs, list.length);
}

// ------------------------------------------------------------------------------------------------ sampling core
// Scratch of the last sample (module level: no allocation per call).
const S = { h: 0, interior: 0, m: 0, roadW: 0, roadD: Infinity, riverE: Infinity, riverWall: false, lake: -Infinity, carve: Infinity, padW: 0, pad: null, gx: 0, gz: 0 };

/** Catmull-Rom weights into w[0..3] (and derivative weights into d[0..3]). */
function crw(t, w, d) {
  const t2 = t * t, t3 = t2 * t;
  w[0] = 0.5 * (-t3 + 2 * t2 - t); w[1] = 0.5 * (3 * t3 - 5 * t2 + 2); w[2] = 0.5 * (-3 * t3 + 4 * t2 + t); w[3] = 0.5 * (t3 - t2);
  if (d) { d[0] = 0.5 * (-3 * t2 + 4 * t - 1); d[1] = 0.5 * (9 * t2 - 10 * t); d[2] = 0.5 * (-9 * t2 + 8 * t + 1); d[3] = 0.5 * (3 * t2 - 2 * t); }
}
const WX = new Float64Array(4), WZ = new Float64Array(4), DX = new Float64Array(4), DZ = new Float64Array(4);
const PV = new Float64Array(6);    // paint channels of the last sample(grad): [-, grass, tint, scorch, snow, marsh]

/** Bicubic macro interior height at (x, z) into S.interior; gradient into S.gx / S.gz when grad. */
function macroH(plan, x, z, grad) {
  const M = plan.macro, N = M.N, gx = (x - M.x0) / M.cell, gz = (z - M.x0) / M.cell;
  let ix = Math.floor(gx), iz = Math.floor(gz);
  if (ix < 0) ix = 0; else if (ix > N - 2) ix = N - 2;
  if (iz < 0) iz = 0; else if (iz > N - 2) iz = N - 2;
  let fx = gx - ix, fz = gz - iz;
  fx = fx < 0 ? 0 : fx > 1 ? 1 : fx; fz = fz < 0 ? 0 : fz > 1 ? 1 : fz;
  crw(fx, WX, grad ? DX : null); crw(fz, WZ, grad ? DZ : null);
  const H = M.H;
  let h = 0, hx = 0, hz = 0;
  for (let j = 0; j < 4; j++) {
    let r = iz - 1 + j; r = r < 0 ? 0 : r > N - 1 ? N - 1 : r;
    const row = r * N;
    let s = 0, sd = 0;
    for (let i = 0; i < 4; i++) {
      let c = ix - 1 + i; c = c < 0 ? 0 : c > N - 1 ? N - 1 : c;
      const v = H[row + c];
      s += WX[i] * v;
      if (grad) sd += DX[i] * v;
    }
    h += WZ[j] * s;
    if (grad) { hx += WZ[j] * sd; hz += DZ[j] * s; }
  }
  if (grad) { S.gx = hx / M.cell; S.gz = hz / M.cell; }
  return h;
}

/**
 * The height pipeline: interior (bicubic macro + region-scaled detail) -> coast (beach, shelf, deep) -> roads (pull to
 * the smoothed road surface) -> river / lake carves (min) -> POI pads. flags: 1 = roads, 2 = pads, 4 = detail.
 * Fills S; returns the (unquantised) height.
 */
function sample(plan, x, z, flags, grad) {
  let h = macroH(plan, x, z, grad);
  // bilinear macro channels: island mask + detail amplitude (+ the 5 paint channels into PV for baseSurface)
  const MC = plan.macro, N = MC.N, gx = (x - MC.x0) / MC.cell, gz = (z - MC.x0) / MC.cell;
  let ix = Math.floor(gx), iz = Math.floor(gz);
  if (ix < 0) ix = 0; else if (ix > N - 2) ix = N - 2;
  if (iz < 0) iz = 0; else if (iz > N - 2) iz = N - 2;
  let fx = gx - ix, fz = gz - iz;
  fx = fx < 0 ? 0 : fx > 1 ? 1 : fx; fz = fz < 0 ? 0 : fz > 1 ? 1 : fz;
  const o = iz * N + ix, w00 = (1 - fx) * (1 - fz), w10 = fx * (1 - fz), w01 = (1 - fx) * fz, w11 = fx * fz, A = MC.M, P = MC.P;
  const o6 = o * 6, o16 = o6 + 6, o26 = o6 + N * 6, o36 = o26 + 6;
  if (grad) for (let c = 1; c < 6; c++) PV[c] = P[o6 + c] * w00 + P[o16 + c] * w10 + P[o26 + c] * w01 + P[o36 + c] * w11;
  if (flags & 4) {
    const amp = P[o6] * w00 + P[o16] * w10 + P[o26] * w01 + P[o36] * w11;
    if (amp > 0.01) h += amp * fbm2(x / 14, z / 14, 3, salt(plan.seed, 30));
  }
  S.interior = h;
  // coast: exact mask near the coast (the bilinear grid is +-0.002 off), bilinear inland
  let m = A[o] * w00 + A[o + 1] * w10 + A[o + N] * w01 + A[o + N + 1] * w11;
  if (m > 0.84 && m < 1.2) m = islandMask(plan.seed, x, z, plan.k);
  S.m = m;
  // the land fades to the beach crest from mask 0.93 (high ground: earlier, over >= ~0.004 mask per metre of height:
  // sea cliffs stay below ~1.2 slope), then into the shelf and the deep
  const c0 = h > 2 ? Math.max(0.85, 0.93 - 0.004 * (h - 2)) : 0.93;
  if (m > c0) {
    h += (BEACH - h) * smoothstep(c0, MASK.beach0, m);
    if (m > MASK.beach0) h += (SHELF - h) * smoothstep(MASK.beach0, MASK.coast, m);
    if (m > MASK.shelf) h += (DEEP - h) * smoothstep(MASK.shelf, MASK.deep, m);
  }
  // segment grid: roads (pull) and rivers (carve)
  S.roadW = 0; S.roadD = Infinity; S.riverE = Infinity; S.riverWall = false; S.carve = Infinity;
  const G = plan.segGrid;
  const c = Math.floor((x - G.x0) / G.cell), r = Math.floor((z - G.x0) / G.cell);
  if (c >= 0 && r >= 0 && c < G.n && r < G.n) {
    const k0 = G.start[r * G.n + c], k1 = G.start[r * G.n + c + 1], SG = plan.segs, items = G.items;
    let rw = 0, rsum = 0, rh = 0;
    for (let q = k0; q < k1; q++) {
      const o = items[q] * SEG, kind = SG[o + 4];
      if (kind === 1 && !(flags & 1)) continue;
      const ax = SG[o], az = SG[o + 1], dx = SG[o + 2] - ax, dz = SG[o + 3] - az, l2 = dx * dx + dz * dz;
      let t = l2 > 0 ? ((x - ax) * dx + (z - az) * dz) / l2 : 0;
      t = t < 0 ? 0 : t > 1 ? 1 : t;
      const ex = x - ax - dx * t, ez = z - az - dz * t, d = Math.sqrt(ex * ex + ez * ez);
      const v = SG[o + 6] + (SG[o + 7] - SG[o + 6]) * t;
      if (kind === 0) {
        const e = d - v;
        if (e < S.riverE) S.riverE = e;
        if (e < RIVER_REACH) { const cv = riverCarve(e); if (cv < S.carve) { S.carve = cv; S.riverWall = e > FLOOR; } }
      } else {
        if (d < S.roadD) S.roadD = d;
        if (d < ROAD_BLEND) {
          const w = 1 - smoothstep(ROAD_FLAT, ROAD_BLEND, d), w2 = w * w + 1e-6;
          if (w > rw) rw = w;
          rsum += w2; rh += w2 * v;
        }
      }
    }
    if (rw > 0) { h += (rh / rsum - h) * rw; S.roadW = rw; }
  }
  // lakes
  const sd = lakeSd(plan, x, z);
  S.lake = sd;
  if (sd > -LAKE_REACH) { const cv = lakeCarve(sd); if (cv < S.carve) { S.carve = cv; S.riverWall = false; } }
  if (S.carve < h) h = S.carve;
  // POI pads
  S.padW = 0; S.pad = null;
  if (flags & 2) {
    const PG = plan.poiGrid;
    const pc = Math.floor((x - PG.x0) / PG.cell), pr = Math.floor((z - PG.x0) / PG.cell);
    if (pc >= 0 && pr >= 0 && pc < PG.n && pr < PG.n) {
      const list = PG.cells[pr * PG.n + pc];
      for (let i = 0; i < list.length; i++) {
        const p = plan.pois[list[i]];
        if (!p.pad) continue;
        const dx = x - p.x, dz = z - p.z, d = Math.sqrt(dx * dx + dz * dz) - p.pad[0], mg = p.pad[2];
        if (d >= mg) continue;
        const w = d <= 0 ? 1 : 1 - smoothstep(0, mg, d);
        h += (p.y - h) * w;
        if (w > S.padW) { S.padW = w; S.pad = p; }
      }
    }
  }
  S.h = h;
  return h;
}

// ------------------------------------------------------------------------------------------------ public queries
/** Pristine height of the open world at (x, z) (no hub stamp), quantised to 1/256 m. */
export function baseHeight(plan, x, z) {
  return qh(sample(plan, x, z, (plan._roadsReady ? 1 : 0) | (plan._padsReady ? 2 : 0) | 4, false));
}

/** Height before roads and pads (macro + detail + coast + carves): the surface the site search and roads read. */
export function naturalHeight(plan, x, z) { return qh(sample(plan, x, z, 4, false)); }

/**
 * River / lake carve surface at (x, z), +Infinity where no carve applies. Inside the hub stamp interior (superellipse
 * distance < 46 m) it is +Infinity too: the classic genMap river and tarn already carve it (WP7 re-applies this as
 * min() over the 46.5..62 m blend band only, r2 C2).
 */
export function carveHeight(plan, x, z) {
  if (hubDw(x, z) < 46) return Infinity;
  sample(plan, x, z, 0, false);
  return S.carve === Infinity ? Infinity : qh(S.carve);
}

const SOIL = { GRASS: 0, DIRT: 1, ROCK: 2, SAND: 3, PATH: 4, RIVERBED: 5 };      // = Terrain.SOIL (no three import here)
const RI = new Uint8Array(4), RW = new Float32Array(4);
/**
 * Height and surface paint at (x, z): out { h, soil, grass, tint, wet, scorch, frozen, region, slope }. Soil follows
 * WorldGen.paintMap's rules (river bed, sand shores, rock on slopes > 0.8, bare paths) plus the regional paint
 * (fields, marsh mud, quarry rock, snow above 24 m on the peak, ash in the ember waste). No allocation.
 */
export function baseSurface(plan, x, z, out) {
  const flags = (plan._roadsReady ? 1 : 0) | (plan._padsReady ? 2 : 0) | 4;
  const h = qh(sample(plan, x, z, flags, true));
  const water = wl();
  const region = regionDither(plan, x, z, hash2(Math.floor(x * 2), Math.floor(z * 2), 913));
  // slope: macro gradient (+ the gorge / valley walls where a river carve shapes the surface)
  let slope = Math.sqrt(S.gx * S.gx + S.gz * S.gz);
  if (S.carve <= S.interior && S.riverWall) slope = Math.max(slope, WALL);
  if (S.padW > 0) slope *= 1 - S.padW;
  if (S.roadW > 0) slope *= 1 - 0.7 * S.roadW;
  const grassK = PV[1], tintB = PV[2], scorch = PV[3], snow = PV[4], marsh = PV[5];
  let soil = SOIL.GRASS, g = grassK * (0.82 + 0.18 * hash2(Math.floor(x), Math.floor(z), 77));
  let tint = hash2(Math.floor(x), Math.floor(z), 7) * 0.5 + fbm2(x * 0.08, z * 0.08, 2, 11) * 0.5 + tintB;
  // regional paint
  if (region === REGION_ID.Q) { soil = hash2(Math.floor(x / 3), Math.floor(z / 3), 51) < 0.55 ? SOIL.ROCK : SOIL.DIRT; g *= 0.4; }
  else if (region === REGION_ID.E) { soil = SOIL.DIRT; }
  else if (region === REGION_ID.C) { soil = SOIL.SAND; g *= 0.3; }
  else if (region === REGION_ID.R && fbm2(x / 22, z / 22, 2, 61) > 0.32) { soil = SOIL.ROCK; g *= 0.2; }
  else if (region === REGION_ID.M) { soil = h < water + 0.5 ? SOIL.DIRT : SOIL.GRASS; }
  else if (region === REGION_ID.F && plan.fields !== false) {
    // farmland fields: grid-aligned wheat / vegetable plots in some 32 m cells (WorldGen.paintMap's field paint)
    const fc = Math.floor(x / 32), fr = Math.floor(z / 32), fh = hash2(fc, fr, salt(plan.seed, 40));
    if (fh < REGIONS[REGION_ID.F].fields) {
      const hx = 6 + 4 * hash2(fc, fr, 41), hz = 4 + 3 * hash2(fc, fr, 42), cx = fc * 32 + 16, cz = fr * 32 + 16;
      if (Math.abs(x - cx) < hx && Math.abs(z - cz) < hz && S.roadW === 0 && S.padW === 0 && slope < 0.25 && h > water + 0.6) {
        const row = (Math.floor(z) & 1) === 0, edge = hx - Math.abs(x - cx) < 1 || hz - Math.abs(z - cz) < 1;
        if (fh < REGIONS[REGION_ID.F].fields * 0.6) { soil = SOIL.GRASS; g = edge ? 0.5 : row ? 1 : 0.7; tint = 1; }
        else { soil = SOIL.DIRT; g = edge || !row ? 0 : 0.95; tint = 0.05; }
      }
    }
  }
  // water, shores, slopes, roads (WorldGen.paintMap order)
  if (h < water - 0.3) { soil = SOIL.RIVERBED; g = 0; }
  else if (h < water + 1.05 && region !== REGION_ID.M && (S.lake > -14 || S.riverE < 8 || S.m > 0.94)) {
    soil = SOIL.SAND; g *= smoothstep(water + 0.35, water + 1.05, h);
  }
  if (h > water) {
    if (slope > 0.8) { soil = SOIL.ROCK; g = 0; } else if (slope > 0.5) g *= 1 - smoothstep(0.5, 0.8, slope);
  }
  if (S.roadD < 2.4) { g *= smoothstep(1.0, 2.4, S.roadD); if (soil === SOIL.GRASS || soil === SOIL.SAND) soil = SOIL.PATH; }
  // bare floors of arenas, camps, lairs, quarries
  if (S.pad && S.padW > 0.5 && S.pad.bare) { g *= 0.25; if (soil === SOIL.GRASS) soil = SOIL.DIRT; }
  let frozen = 0;
  if (snow > 0) frozen = snow * smoothstep(23, 26, h + fbm2(x / 9, z / 9, 2, 71) * 1.5);
  if (frozen > 0.6) g *= 1 - frozen;
  let wet = (water + 0.45 - h) / 0.5;
  wet = wet < 0 ? 0 : wet > 1 ? 1 : wet;
  if (marsh > 0 && marsh * 0.9 > wet) wet = marsh * 0.9;
  out.h = h; out.soil = soil; out.grass = h < water ? 0 : g < 0 ? 0 : g > 1 ? 1 : g; out.tint = tint;
  out.wet = wet; out.scorch = scorch > 0.01 ? scorch * (0.85 + 0.15 * hash2(Math.floor(x / 2), Math.floor(z / 2), 81)) : 0;
  out.frozen = frozen; out.region = region; out.slope = slope;
  return out;
}

/**
 * Region id at (x, z) from the macro R grid (4 m nodes, the warped table + coast band), dithered between the 4 nodes
 * around the point by u in [0, 1): natural, noisy borders at no noise cost (surface paint, scatter).
 */
export function regionDither(plan, x, z, u) {
  const M = plan.macro, N = M.N, gx = (x - M.x0) / M.cell, gz = (z - M.x0) / M.cell;
  let ix = Math.floor(gx), iz = Math.floor(gz);
  if (ix < 0) ix = 0; else if (ix > N - 2) ix = N - 2;
  if (iz < 0) iz = 0; else if (iz > N - 2) iz = N - 2;
  let fx = gx - ix, fz = gz - iz;
  fx = fx < 0 ? 0 : fx > 1 ? 1 : fx; fz = fz < 0 ? 0 : fz > 1 ? 1 : fz;
  const o = iz * N + ix;
  return M.R[u < (1 - fx) * (1 - fz) ? o : u < (1 - fz) ? o + 1 : u < (1 - fz) + (1 - fx) * fz ? o + N : o + N + 1];
}

/** Nearest river centre-line point within r of (x, z): { x, z, hw, dist, river } (into out when given) or null. */
export function riverNear(plan, x, z, r, out = null) {
  const G = plan.segGrid, SG = plan.segs;
  let best = r, bo = -1, bt = 0;
  const c0 = Math.max(0, Math.floor((x - r - G.x0) / G.cell)), c1 = Math.min(G.n - 1, Math.floor((x + r - G.x0) / G.cell));
  const r0 = Math.max(0, Math.floor((z - r - G.x0) / G.cell)), r1 = Math.min(G.n - 1, Math.floor((z + r - G.x0) / G.cell));
  for (let rr = r0; rr <= r1; rr++) for (let cc = c0; cc <= c1; cc++) {
    for (let q = G.start[rr * G.n + cc], q1 = G.start[rr * G.n + cc + 1]; q < q1; q++) {
      const o = G.items[q] * SEG;
      if (SG[o + 4] !== 0 || SG[o] === SG[o + 2] && SG[o + 1] === SG[o + 3]) continue;     // rivers only, not tarns
      const ax = SG[o], az = SG[o + 1], dx = SG[o + 2] - ax, dz = SG[o + 3] - az, l2 = dx * dx + dz * dz;
      let t = ((x - ax) * dx + (z - az) * dz) / l2;
      t = t < 0 ? 0 : t > 1 ? 1 : t;
      const ex = x - ax - dx * t, ez = z - az - dz * t, d = Math.sqrt(ex * ex + ez * ez);
      if (d < best || (d === best && o < bo)) { best = d; bo = o; bt = t; }
    }
  }
  if (bo < 0) return null;
  const o = bo;
  const res = out || {};
  res.x = SG[o] + (SG[o + 2] - SG[o]) * bt; res.z = SG[o + 1] + (SG[o + 3] - SG[o + 1]) * bt;
  res.hw = SG[o + 6] + (SG[o + 7] - SG[o + 6]) * bt; res.dist = best; res.river = plan.rivers[SG[o + 5]].id;
  return res;
}

/** Distance from (x, z) to the nearest road centre line (Infinity when no road is within ~8 m). */
export function roadDist(plan, x, z) {
  const G = plan.segGrid, SG = plan.segs;
  const c = Math.floor((x - G.x0) / G.cell), r = Math.floor((z - G.x0) / G.cell);
  if (c < 0 || r < 0 || c >= G.n || r >= G.n) return Infinity;
  let best = Infinity;
  for (let q = G.start[r * G.n + c], q1 = G.start[r * G.n + c + 1]; q < q1; q++) {
    const o = G.items[q] * SEG;
    if (SG[o + 4] !== 1) continue;
    const d = segDist(SG, o, x, z);
    if (d < best) best = d;
  }
  return best;
}

/** Distance from (x, z) to the nearest river channel EDGE (negative inside the channel; Infinity far away). */
export function riverEdgeDist(plan, x, z) {
  const G = plan.segGrid, SG = plan.segs;
  const c = Math.floor((x - G.x0) / G.cell), r = Math.floor((z - G.x0) / G.cell);
  if (c < 0 || r < 0 || c >= G.n || r >= G.n) return Infinity;
  let best = Infinity;
  for (let q = G.start[r * G.n + c], q1 = G.start[r * G.n + c + 1]; q < q1; q++) {
    const o = G.items[q] * SEG;
    if (SG[o + 4] !== 0) continue;
    const ax = SG[o], az = SG[o + 1], dx = SG[o + 2] - ax, dz = SG[o + 3] - az, l2 = dx * dx + dz * dz;
    let t = l2 > 0 ? ((x - ax) * dx + (z - az) * dz) / l2 : 0;
    t = t < 0 ? 0 : t > 1 ? 1 : t;
    const ex = x - ax - dx * t, ez = z - az - dz * t, e = Math.sqrt(ex * ex + ez * ez) - (SG[o + 6] + (SG[o + 7] - SG[o + 6]) * t);
    if (e < best) best = e;
  }
  return best;
}

/** The POI whose footprint disc (r + pad) contains (x, z), nearest centre first, or null. */
export function poiAt(plan, x, z, pad = 0) {
  const PG = plan.poiGrid;
  const c = Math.floor((x - PG.x0) / PG.cell), r = Math.floor((z - PG.x0) / PG.cell);
  if (c < 0 || r < 0 || c >= PG.n || r >= PG.n) return null;
  const list = PG.cells[r * PG.n + c];
  let best = null, bd = Infinity;
  for (let i = 0; i < list.length; i++) {
    const p = plan.pois[list[i]], dx = x - p.x, dz = z - p.z, d = Math.sqrt(dx * dx + dz * dz);
    if (d <= p.r + pad && d - p.r < bd) { bd = d - p.r; best = p; }
  }
  if (!best && pad > PG.reach) {           // rare: a pad larger than the grid's built-in reach -> scan every POI
    for (const p of plan.pois) { const d = Math.hypot(x - p.x, z - p.z); if (d <= p.r + pad && d - p.r < bd) { bd = d - p.r; best = p; } }
  }
  return best;
}

/** Dry land (above the water plane + 5 cm and inside the coast). */
export function isLand(plan, x, z) { return baseHeight(plan, x, z) > wl() + 0.05 && S.m < MASK.coast; }

const _reg = { id: 0, id2: 0, w: 0 };
/** Region id at (x, z) (REGIONS row index; 0 = sea). */
export function regionAt(plan, x, z) { return regionInto(plan.seed, x, z, _reg, plan.k).id; }

export function poiById(plan, id) { return plan.poiById ? plan.poiById.get(id) || null : plan.pois.find((p) => p.id === id) || null; }

// ------------------------------------------------------------------------------------------------ POIs
function buildPoiGrid(plan) {
  const cell = 64, n = Math.ceil(plan.extent / cell), x0 = -plan.half, reach = 24;
  const cells = [];
  for (let i = 0; i < n * n; i++) cells.push([]);
  plan.pois.forEach((p, i) => {
    const R = p.r + (p.pad ? p.pad[2] : 0) + reach;
    const c0 = Math.max(0, Math.floor((p.x - R - x0) / cell)), c1 = Math.min(n - 1, Math.floor((p.x + R - x0) / cell));
    const r0 = Math.max(0, Math.floor((p.z - R - x0) / cell)), r1 = Math.min(n - 1, Math.floor((p.z + R - x0) / cell));
    for (let r = r0; r <= r1; r++) for (let c = c0; c <= c1; c++) cells[r * n + c].push(i);
  });
  return { cell, n, x0, cells, reach };
}

/** Occupancy circles [x, z, r] of the hub village from WorldGen `_plan` instances (+ path polylines, r 2.4). */
export function hubOccFromInstances(list, paths = null) {
  const R = { tree: 2.4, pine: 1.9, boulder: 1.6, bush: 1.1, lamp: 0.5, crates: 1.4, bench: 1.0, cart: 1.8, sign: 0.5, woodpile: 0.8,
    barrel: 0.5, hay: 1.4, scarecrow: 0.6, fence: 0 };
  const out = [];
  for (const inst of list) {
    if (inst.name === 'fence') {
      const len = inst.opts?.len ?? 8, c = Math.cos(inst.yaw), s = Math.sin(inst.yaw);
      for (let u = 0; u <= len; u += 2) out.push([inst.x + c * u, inst.z - s * u, 0.6]);
      continue;
    }
    if (inst.name === 'bridge') { out.push([inst.x, inst.z, (inst.opts?.len ?? 12) / 2 + 2]); continue; }
    const r = inst.pad ? Math.hypot(inst.pad[0], inst.pad[1]) : R[inst.name] ?? 1.5;
    out.push([inst.x, inst.z, r]);
  }
  if (paths) for (const p of paths) for (let i = 0; i < p.length - 1; i++) {
    const [ax, az] = p[i], [bx, bz] = p[i + 1], l = Math.hypot(bx - ax, bz - az), n = Math.max(1, Math.ceil(l / 2));
    for (let j = 0; j <= n; j++) out.push([ax + ((bx - ax) * j) / n, az + ((bz - az) * j) / n, 2.4]);
  }
  return out;
}
// seed-independent structures of the hub `_layout` (fallback when the caller passes no hubOcc)
const HUB_FIXED_OCC = [
  [0, 0, 12.5], [-38.5, 1, 6.2], [-11, -29, 4.3], [2, -44, 4.5], [46, -16, 8.8], [0, -3, 2.2], [27.5, 5, 9], [-32, 13, 7.6],
  [-30, -12, 6.5], [18.5, 23.6, 3.5], [-24, 21, 3.6], [-14, 34, 3.6], [-2, 29, 3.6], [8, 31, 3.6], [-28, 43, 2], [-44, -10, 3.6],
  ...[8, 37, 72, 195, 236, 281, 318].map((az, i) => { const R = [19.8, 21, 19.6, 19, 21, 19.6, 20.6][i], a = (az * Math.PI) / 180; return [R * Math.sin(a), -R * Math.cos(a), 6.2]; }),
];

const NAT = { h: 0 };
/** Samples on a disc of radius r (centre + 8 at r/2 + 12 at r) of the natural surface: { min, max, mean, dry }. */
function padStats(plan, x, z, r, out, wetBelow = wl() + 0.5) {
  let mn = Infinity, mx = -Infinity, sum = 0, n = 0, wet = 0, maxM = 0;
  const ring = (rad, cnt, ph) => {
    for (let i = 0; i < cnt; i++) {
      const a = ph + (i * 2 * Math.PI) / cnt, px = x + Math.cos(a) * rad, pz = z + Math.sin(a) * rad;
      const h = naturalHeight(plan, px, pz);
      if (h < mn) mn = h; if (h > mx) mx = h; sum += h; n++;
      if (h < wetBelow || S.lake > -3) wet++;
      if (S.m > maxM) maxM = S.m;
    }
  };
  ring(0, 1, 0); ring(r * 0.5, 8, 0.2); ring(r, 12, 0.1);
  if (r > 12) ring(r * 0.75, 12, 0.35);
  out.min = mn; out.max = mx; out.mean = sum / n; out.wet = wet; out.maxM = maxM;
  return out;
}

function placePois(plan, opts) {
  const { seed, k } = plan, pois = plan.pois, ps = { min: 0, max: 0, mean: 0, wet: 0, maxM: 0 }, reg = { id: 0, id2: 0, w: 0 };
  const hubOcc = opts.hubOcc || HUB_FIXED_OCC;
  plan.hubOccDefault = !opts.hubOcc;
  plan.siteFails = [];
  POI_TABLE.forEach((T, index) => {
    const hub = T.type === 'hub', ax = sc(k, T.x, inHubSq(T.x, T.z)), az = sc(k, T.z, inHubSq(T.x, T.z));
    const poi = {
      id: T.id, index, type: T.type, name: T.name, x: ax, z: az, ax, az, yaw: 0, r: T.r, y: 0,
      region: T.region, regionId: REGION_ID[T.region], tier: REGIONS[REGION_ID[T.region]].tier, seed: ihash(seed, index, 0x9017),
      pad: null, minor: !!T.minor, major: !T.minor && !hub, arena: !!T.arena, modes: T.modes, opts: {}, bare: false, moved: 0,
    };
    if (T.reveals) poi.opts.reveals = T.reveals;
    if (hub) { pois.push(poi); return; }
    const margin = Math.max(4, Math.min(12, T.r * 0.4)), marsh = REGIONS[poi.regionId].marsh > 0;
    poi.bare = T.type === 'arena' || T.type === 'camp' || T.type === 'lair' || T.type === 'quarry';
    const baseYaw = Math.atan2(-ax, -az) + (hash01(seed, index, 0x7a3) - 0.5) * 0.4;
    // candidate yaws: stones turn their puzzle fan to the first open direction, everything else faces the hub
    const yaws = T.type === 'stone' ? [0, 1, -1, 2, -2, 3, -3, 4].map((j) => baseYaw + (j * Math.PI) / 4) : [baseYaw];
    const minSep = (q) => {
      if (q.type === 'hub') return T.inHub ? 0 : poi.major ? 150 : 60;
      return poi.major && q.major ? 120 : 60;
    };
    const ok = (x, z, yaw, strict) => {
      for (const q of pois) { const d = Math.hypot(x - q.x, z - q.z); if (d < minSep(q)) return 'spacing ' + q.id; }
      if (T.inHub) {
        for (const [ox, oz, orr] of hubOcc) if (Math.hypot(x - ox, z - oz) < orr + 4 + 1.2) return 'hub occupancy';
        return null;
      }
      if (T.island) return null;
      regionInto(seed, x, z, reg, k);
      if (reg.id !== poi.regionId) return 'region ' + REGIONS[reg.id].key;
      // marsh sites may stand in shallow pools (the pad fills them up to the water line + 0.6); the lighthouse on the beach
      padStats(plan, x, z, T.r, ps, marsh ? wl() - 0.45 : wl() + 0.5);
      if (ps.wet > 0 || ps.maxM > (T.type === 'lighthouse' ? 0.985 : 0.955)) return 'wet';
      if ((ps.max - ps.min) / (2 * T.r) >= (strict ? 0.26 : 0.3)) return 'slope ' + ((ps.max - ps.min) / (2 * T.r)).toFixed(2);
      if (!T.gorgeBank && riverEdgeDist(plan, x, z) < T.r + margin + 6) return 'river';
      if (T.type === 'stone' && !T.gorgeBank) {
        // puzzle fan: dry, gentle, free of other sites
        const c = Math.cos(yaw), s = Math.sin(yaw), f = STONE_FAN;
        let mn = Infinity, mx = -Infinity;
        for (let i = 0; i <= 4; i++) for (let j = 0; j <= 4; j++) {
          const lx = f[0] - 2 + ((f[1] - f[0] + 4) * i) / 4, lz = f[2] - 2 + ((f[3] - f[2] + 4) * j) / 4;
          const px = x + lx * c + lz * s, pz = z - lx * s + lz * c, h = naturalHeight(plan, px, pz);
          if (h < wl() + 0.5 || S.lake > -3 || S.m > 0.95) return 'fan wet';
          if (riverEdgeDist(plan, px, pz) < 4) return 'fan river';
          for (const q of pois) if (q.type !== 'hub' && Math.hypot(px - q.x, pz - q.z) < q.r + 2) return 'fan site';
          if (h < mn) mn = h; if (h > mx) mx = h;
        }
        if ((mx - mn) / 20 >= 0.3) return 'fan slope';
      }
      return null;
    };
    let found = null, why = '';
    const whys = new Map(), note = (r) => { const key = r.split(' ')[0]; whys.set(key, (whys.get(key) || 0) + 1); return r; };
    if (T.island) found = [ax, az, baseYaw];
    else if (T.gorgeBank) {
      // 氷の橋: on the gorge's bank floor near the anchor, facing the river; candidates from the nearest bank point out
      const rv = plan.rivers[0], cands = [];
      for (let i = 0; i < rv.x.length - 1; i++) {
        const dx = rv.x[i + 1] - rv.x[i], dz = rv.z[i + 1] - rv.z[i], l = Math.hypot(dx, dz) || 1;
        for (const side of [1, -1]) {
          const e = rv.hw[i] + 8.2, px = rv.x[i] - (dz / l) * e * side, pz = rv.z[i] + (dx / l) * e * side;
          cands.push([Math.hypot(px - ax, pz - az), px, pz, Math.atan2((dz / l) * side, -(dx / l) * side)]);
        }
      }
      cands.sort((a, b) => a[0] - b[0] || a[1] - b[1]);
      for (const [d, px, pz, yaw] of cands) {
        if (d > 24) break;
        const r = ok(px, pz, yaw, false);
        if (!r) { found = [px, pz, yaw]; break; }
        why = note(r);
      }
    } else {
      const ph = hash01(seed, index, 0x5e1) * Math.PI * 2;
      outer: for (const strict of [true, false]) {
        for (let ring = 0; ring <= 6; ring++) {
          const rad = ring * 4, cnt = ring === 0 ? 1 : 6 + ring * 4;
          for (let i = 0; i < cnt; i++) {
            const a = ph + (i * 2 * Math.PI) / cnt, px = ax + Math.cos(a) * rad, pz = az + Math.sin(a) * rad;
            for (const yaw of yaws) {
              const r = ok(px, pz, yaw, strict);
              if (!r) { found = [px, pz, yaw]; break outer; }
              why = note(r);
            }
          }
        }
      }
    }
    if (!found) { plan.siteFails.push(`${T.id}: ${why} (${[...whys].map(([a, c]) => a + ' ' + c).join(', ')})`); found = [ax, az, baseYaw]; }
    poi.x = qp(found[0]); poi.z = qp(found[1]); poi.yaw = qa(found[2]);
    poi.moved = Math.hypot(poi.x - ax, poi.z - az);
    if (T.island) poi.y = 0.8;
    else if (T.inHub) poi.y = qh(naturalHeight(plan, poi.x, poi.z));
    else { padStats(plan, poi.x, poi.z, T.r, ps); poi.y = qh(Math.max(ps.mean, wl() + 0.6)); }
    // blend margin: wider where the surroundings sit far above / below the pad (the margin band stays below ~1.7 slope)
    let mg = T.island ? 8 : margin;
    if (!T.inHub && !T.island) {
      let dmax = 0;
      for (const e of [3, 7, 11]) for (let i = 0; i < 16; i++) {
        const a = (i * Math.PI) / 8, d = Math.abs(naturalHeight(plan, poi.x + Math.cos(a) * (T.r + e), poi.z + Math.sin(a) * (T.r + e)) - poi.y);
        if (d > dmax) dmax = d;
      }
      mg = Math.round(Math.max(mg, Math.min(16, dmax * 0.9)) * 4) / 4;
    }
    poi.pad = T.inHub ? null : [T.r, T.r, mg];
    if (T.type === 'stone') poi.opts.fan = STONE_FAN.slice();
    if (T.type === 'stone' && !T.gorgeBank) poi.opts.spot = [0, 0.6];
    pois.push(poi);
  });
  plan.poiById = new Map(pois.map((p) => [p.id, p]));
}

// ------------------------------------------------------------------------------------------------ roads
const RG = 16;                     // routing grid (m)
function buildRoads(plan) {
  const { seed, half, pois } = plan, n = Math.floor(plan.extent / RG) + 1, x0 = -half, water = wl();
  // node info (natural height, blocked)
  const NH = new Float32Array(n * n), BL = new Uint8Array(n * n);
  const blockers = pois.filter((p) => p.type !== 'hub');
  for (let iz = 0; iz < n; iz++) for (let ix = 0; ix < n; ix++) {
    const x = x0 + ix * RG, z = x0 + iz * RG, i = iz * n + ix;
    NH[i] = naturalHeight(plan, x, z);
    let b = S.m > 0.94 || hubDw(x, z) < 52 ? 1 : 0;
    if (!b) for (const p of blockers) { const dx = x - p.x, dz = z - p.z, rr = p.r + 3; if (dx * dx + dz * dz < rr * rr) { b = 2 + p.index; break; } }
    BL[i] = b > 255 ? 255 : b;
  }
  const hyou = plan.poiById.get('stone_hyoukyou');
  // lazy step costs: 8 directions, sampled every 4 m (water runs -> bridge cost or blocked)
  const DIRS = [[1, 0], [-1, 0], [0, 1], [0, -1], [1, 1], [1, -1], [-1, 1], [-1, -1]];
  const cost = new Float32Array(n * n * 8).fill(-1);
  const stepCost = (i, d) => {
    const key = i * 8 + d;
    if (cost[key] >= 0) return cost[key];
    const ix = i % n, iz = (i / n) | 0, [ddx, ddz] = DIRS[d], jx = ix + ddx, jz = iz + ddz;
    let c = Infinity;
    if (jx >= 0 && jz >= 0 && jx < n && jz < n) {
      const len = RG * Math.hypot(ddx, ddz), ns = Math.ceil(len / 4);
      let prev = NH[i], run = 0, maxRun = 0, climb = 0, x = 0, z = 0;
      c = 0;
      for (let s = 1; s <= ns; s++) {
        x = x0 + (ix + (ddx * s) / ns) * RG; z = x0 + (iz + (ddz * s) / ns) * RG;
        const h = naturalHeight(plan, x, z);
        if (h < water + 0.15) { run += len / ns; if (run > maxRun) maxRun = run; } else run = 0;
        const sl = Math.abs(h - Math.max(prev, water)) / (len / ns);
        climb += (len / ns) * (sl > 0.06 ? (sl - 0.06) * 14 : 0) + (sl > 0.35 ? (len / ns) * 30 : 0);
        prev = Math.max(h, water);
      }
      c = len + climb;
      if (maxRun > 0) {
        if (maxRun > 12) c = Infinity;
        else if (hyou && Math.hypot(x - hyou.x, z - hyou.z) < 40) c = Infinity;
        else c += 140;
      }
    }
    cost[key] = c;
    return c;
  };
  // A* between two grid nodes; `allow` = POI indices whose blocked cells may be entered (the endpoints)
  const heap = [], gScore = new Float32Array(n * n), from = new Int32Array(n * n), closed = new Uint32Array(n * n);
  let stamp = 0;
  const astar = (s, g, allow) => {
    stamp++;
    heap.length = 0;
    gScore[s] = 0; from[s] = -1;
    const gx = g % n, gz = (g / n) | 0;
    const hf = (i) => RG * Math.hypot((i % n) - gx, ((i / n) | 0) - gz);
    const push = (i, f) => { heap.push([f, i]); let c = heap.length - 1; while (c > 0) { const p = (c - 1) >> 1; if (heap[p][0] <= heap[c][0]) break; [heap[p], heap[c]] = [heap[c], heap[p]]; c = p; } };
    const pop = () => { const top = heap[0], last = heap.pop(); if (heap.length) { heap[0] = last; let c = 0; for (;;) { const l = 2 * c + 1, r = l + 1; let m = c; if (l < heap.length && heap[l][0] < heap[m][0]) m = l; if (r < heap.length && heap[r][0] < heap[m][0]) m = r; if (m === c) break; [heap[m], heap[c]] = [heap[c], heap[m]]; c = m; } } return top; };
    const seen = new Map();
    seen.set(s, 0);
    push(s, hf(s));
    while (heap.length) {
      const [, i] = pop();
      if (closed[i] === stamp) continue;
      closed[i] = stamp;
      if (i === g) break;
      const gi = seen.get(i);
      for (let d = 0; d < 8; d++) {
        const ix = (i % n) + DIRS[d][0], iz = ((i / n) | 0) + DIRS[d][1];
        if (ix < 0 || iz < 0 || ix >= n || iz >= n) continue;
        const j = iz * n + ix;
        if (closed[j] === stamp) continue;
        const b = BL[j];
        if (b === 1 && j !== g) continue;
        if (b >= 2 && !allow.has(b - 2) && j !== g) continue;
        const c = stepCost(i, d);
        if (c === Infinity) continue;
        const ng = gi + c, old = seen.get(j);
        if (old !== undefined && old <= ng) continue;
        seen.set(j, ng); from[j] = i;
        push(j, ng + hf(j));
      }
    }
    if (!seen.has(g)) return null;
    const path = [];
    for (let i = g; i !== -1; i = from[i]) { path.push(i); if (i === s) break; }
    return { cost: seen.get(g), path: path.reverse() };
  };
  const nodeOf = (x, z) => { const ix = Math.max(0, Math.min(n - 1, Math.round((x - x0) / RG))), iz = Math.max(0, Math.min(n - 1, Math.round((z - x0) / RG))); return iz * n + ix; };
  // graph nodes: 4 gates (one component through the hub) + the 16 major sites (incl. the two vistas)
  const sites = pois.filter((p) => p.index >= 1 && p.index <= 16);
  const gates = HUB_GATES.map((g) => ({ id: g.id, x: g.x, z: g.z, gate: true }));
  plan.gates = gates;
  const nodes = [...gates, ...sites];
  // a node's routing point: gates step 14 m outward; sites: the pad edge toward the hub (roads end at the footprint)
  const port = (nd, tx, tz) => {
    if (nd.gate) { const l = Math.hypot(nd.x, nd.z); return [nd.x + (nd.x / l) * 14, nd.z + (nd.z / l) * 14]; }
    const dx = tx - nd.x, dz = tz - nd.z, l = Math.hypot(dx, dz) || 1, e = nd.r + 2;
    return [nd.x + (dx / l) * e, nd.z + (dz / l) * e];
  };
  // edge weights for the MST: straight length x (1 + water / steep penalty sampled every 16 m)
  const W = (a, b) => {
    const l = Math.hypot(b.x - a.x, b.z - a.z), ns = Math.max(2, Math.ceil(l / 16));
    let pen = 0, prev = null;
    for (let s = 0; s <= ns; s++) {
      const x = a.x + ((b.x - a.x) * s) / ns, z = a.z + ((b.z - a.z) * s) / ns, h = naturalHeight(plan, x, z);
      if (h < water + 0.15 || S.m > 0.95) pen += 3;
      if (prev !== null) pen += Math.min(3, Math.abs(h - prev) / (l / ns) * 6);
      prev = h;
    }
    return l * (1 + pen / (ns + 1));
  };
  const NN = nodes.length, inTree = new Uint8Array(NN), edges = [];
  for (let i = 0; i < gates.length; i++) inTree[i] = 1;
  const wcache = new Map(), w = (i, j) => { const key = i < j ? i * 64 + j : j * 64 + i; if (!wcache.has(key)) wcache.set(key, (nodes[i].gate && nodes[j].gate) ? Infinity : W(nodes[i], nodes[j])); return wcache.get(key); };
  for (let added = gates.length; added < NN; added++) {
    let bi = -1, bj = -1, bw = Infinity;
    for (let i = 0; i < NN; i++) if (inTree[i]) for (let j = 0; j < NN; j++) if (!inTree[j]) { const ww = w(i, j); if (ww < bw) { bw = ww; bi = i; bj = j; } }
    if (bj < 0) break;
    inTree[bj] = 1; edges.push([bi, bj]);
  }
  // two loops: the non-tree edges (< 300 m, not gate-gate) that shorten the tree path the most (ratio), deterministic
  const adj = nodes.map(() => []);
  for (const [a, b] of edges) { adj[a].push(b); adj[b].push(a); }
  const treeDist = (a, b) => {
    const dist = new Map([[a, 0]]), q = [a];
    for (let qi = 0; qi < q.length; qi++) { const u = q[qi]; const nbs = nodes[u].gate ? [...adj[u], ...gates.map((_, gi) => gi).filter((gi) => gi !== u)] : adj[u]; for (const v of nbs) if (!dist.has(v)) { dist.set(v, dist.get(u) + (nodes[u].gate && nodes[v].gate ? 0 : Math.hypot(nodes[u].x - nodes[v].x, nodes[u].z - nodes[v].z))); q.push(v); } }
    return dist.get(b) ?? Infinity;
  };
  const loops = [];
  for (let i = 0; i < NN; i++) for (let j = i + 1; j < NN; j++) {
    if (nodes[i].gate && nodes[j].gate) continue;
    if (edges.some(([a, b]) => (a === i && b === j) || (a === j && b === i))) continue;
    const l = Math.hypot(nodes[i].x - nodes[j].x, nodes[i].z - nodes[j].z);
    if (l > 300) continue;
    loops.push([treeDist(i, j) / w(i, j), i, j]);
  }
  loops.sort((a, b) => b[0] - a[0] || a[1] - b[1] || a[2] - b[2]);
  const chosen = [];
  for (const L of loops) {
    if (chosen.length >= 2) break;
    if (chosen.some(([, a, b]) => a === L[1] || b === L[1] || a === L[2] || b === L[2])) continue;
    chosen.push(L);
  }
  for (const [, a, b] of chosen) edges.push([a, b, true]);
  // route every edge
  const roads = [];
  for (const [ai, bi, loop] of edges) {
    const A = nodes[ai], B = nodes[bi];
    const pa = port(A, B.x, B.z), pb = port(B, A.x, A.z);
    const allow = new Set([A.index, B.index].filter((v) => v !== undefined));
    const res = astar(nodeOf(pa[0], pa[1]), nodeOf(pb[0], pb[1]), allow);
    if (!res) { (plan.stats.roadFails || (plan.stats.roadFails = [])).push(`${A.id}-${B.id}`); continue; }
    let pts = [[A.gate ? A.x : pa[0], A.gate ? A.z : pa[1]]];
    if (A.gate) pts.push(pa);
    for (const i of res.path) pts.push([x0 + (i % n) * RG, x0 + ((i / n) | 0) * RG]);
    if (B.gate) pts.push(pb, [B.x, B.z]); else pts.push(pb);
    pts = simplifyPath(plan, pts, stepCost, nodeOf, n);
    pts = chaikin(chaikin(pts));
    pts = resample(pts, 4);
    roads.push({ id: `road_${roads.length}`, a: A.id, b: B.id, loop: !!loop, w: ROAD_W, pts: pts.map(([x, z]) => [qp(x), qp(z)]), h: null });
  }
  // surface heights (natural incl. carves, water runs bridged by the bank heights, 20 m moving average) + bridges
  const bridges = [];
  roads.forEach((rd, ri) => {
    const P = rd.pts, np = P.length, raw = new Float64Array(np), wet = new Uint8Array(np);
    for (let i = 0; i < np; i++) { raw[i] = naturalHeight(plan, P[i][0], P[i][1]); wet[i] = raw[i] < water + 0.1 ? 1 : 0; }
    for (let i = 0; i < np;) {
      if (!wet[i]) { i++; continue; }
      let j = i; while (j < np && wet[j]) j++;
      const a = i > 0 ? raw[i - 1] : water + 0.6, b = j < np ? raw[j] : water + 0.6;
      for (let q = i; q < j; q++) raw[q] = a + ((b - a) * (q - i + 1)) / (j - i + 1);
      // bridge over the run (water length + 2 x 3.3 m abutments, <= 20 m)
      const ia = Math.max(0, i - 1), ib = Math.min(np - 1, j), mx = (P[ia][0] + P[ib][0]) / 2, mz = (P[ia][1] + P[ib][1]) / 2;
      const dx = P[ib][0] - P[ia][0], dz = P[ib][1] - P[ia][1], run = Math.hypot(dx, dz);
      const len = Math.min(20, Math.round((run + 6.6) * 4) / 4);
      // two roads over the same crossing share one bridge
      if (bridges.some((o) => Math.hypot(o.x - mx, o.z - mz) < 12)) { i = j; continue; }
      bridges.push({ id: `b.${ri}.${bridges.length}`, name: 'bridge', x: qp(mx), z: qp(mz), yaw: qa(Math.atan2(-dz, dx)), len, run, road: rd.id, y: 0 });
      i = j;
    }
    const hs = new Float32Array(np);
    for (let i = 0; i < np; i++) {
      let s = 0, c = 0;
      for (let q = Math.max(0, i - 2); q <= Math.min(np - 1, i + 2); q++) { s += raw[q]; c++; }     // +-8 m at 4 m spacing
      hs[i] = qh(Math.max(s / c, water + 0.35));
    }
    rd.h = hs;
  });
  plan.roads = roads;
  setSegments(plan, roads);
  for (const b of bridges) {
    // deck level: the road surface at both abutments
    const c = Math.cos(b.yaw), s = Math.sin(b.yaw), e = b.len / 2;
    b.y = qh(Math.max(baseHeight(plan, b.x - c * e, b.z + s * e), baseHeight(plan, b.x + c * e, b.z - s * e)) + 0.02);
  }
  plan.bridges = bridges;
}

/** Drop path points while the straight shortcut stays cheap (no water, no blocked cells, gentle). */
function simplifyPath(plan, pts, stepCost, nodeOf, n) {
  const out = [pts[0]];
  let i = 0;
  const water = wl();
  const clear = (a, b) => {
    const l = Math.hypot(b[0] - a[0], b[1] - a[1]), ns = Math.max(1, Math.ceil(l / 3));
    let prev = naturalHeight(plan, a[0], a[1]);
    for (let s = 1; s <= ns; s++) {
      const x = a[0] + ((b[0] - a[0]) * s) / ns, z = a[1] + ((b[1] - a[1]) * s) / ns, h = naturalHeight(plan, x, z);
      if (h < water + 0.15 || S.m > 0.94 || hubDw(x, z) < 52 && Math.hypot(x, z) > 1) return false;
      if (Math.abs(h - prev) / (l / ns) > 0.22) return false;
      if (poiNear(plan, x, z, 1.5)) return false;
      prev = h;
    }
    return true;
  };
  while (i < pts.length - 1) {
    let j = Math.min(pts.length - 1, i + 12);
    while (j > i + 1 && !clear(pts[i], pts[j])) j--;
    out.push(pts[j]);
    i = j;
  }
  return out;
}
/** True when (x, z) is within r + pad of a non-hub POI centre (POI grid). */
function poiNear(plan, x, z, pad) {
  const PG = plan.poiGrid, c = Math.floor((x - PG.x0) / PG.cell), r = Math.floor((z - PG.x0) / PG.cell);
  if (c < 0 || r < 0 || c >= PG.n || r >= PG.n) return false;
  const list = PG.cells[r * PG.n + c];
  for (let i = 0; i < list.length; i++) {
    const p = plan.pois[list[i]];
    if (p.type === 'hub') continue;
    const dx = x - p.x, dz = z - p.z, rr = p.r + pad;
    if (dx * dx + dz * dz < rr * rr) return true;
  }
  return false;
}
function chaikin(P) {
  if (P.length < 3) return P;
  const out = [P[0]];
  for (let i = 0; i < P.length - 1; i++) {
    const a = P[i], b = P[i + 1];
    out.push([a[0] * 0.75 + b[0] * 0.25, a[1] * 0.75 + b[1] * 0.25], [a[0] * 0.25 + b[0] * 0.75, a[1] * 0.25 + b[1] * 0.75]);
  }
  out.push(P[P.length - 1]);
  return out;
}
function resample(P, step) {
  const out = [P[0]];
  let carry = 0;
  for (let i = 0; i < P.length - 1; i++) {
    const a = P[i], b = P[i + 1], l = Math.hypot(b[0] - a[0], b[1] - a[1]);
    let u = step - carry;
    while (u < l) { out.push([a[0] + ((b[0] - a[0]) * u) / l, a[1] + ((b[1] - a[1]) * u) / l]); u += step; }
    carry = l - (u - step);
  }
  const last = P[P.length - 1], pl = out[out.length - 1];
  if (Math.hypot(last[0] - pl[0], last[1] - pl[1]) > step * 0.3) out.push(last); else out[out.length - 1] = last;
  return out;
}

// distance field: min(river channel edge distance, road edge distance), capped at 64 m (4 m nodes)
function buildDistField(plan) {
  const M = plan.macro, N = M.N, D = new Float32Array(N * N);
  for (let iz = 0; iz < N; iz++) for (let ix = 0; ix < N; ix++) {
    const x = M.x0 + ix * M.cell, z = M.x0 + iz * M.cell, j = iz * N + ix;
    if (M.M[j] >= MASK.shelf) { D[j] = 64; continue; }
    const e = riverEdgeDist(plan, x, z), rd = roadDist(plan, x, z) - ROAD_W / 2;
    D[j] = Math.min(64, e, rd);
  }
  M.D = D;
}

// ------------------------------------------------------------------------------------------------ POI rows
/**
 * Prefab rows of every POI as planned instances (poi.rows): ids `p.<poiId>.<row>`, seed hash(seed, poiIndex, row), opts
 * prepared (blueprint prep with makeRng(seed ^ 0x51ed), as WorldGen's add), y = pristine baseHeight at the origin, r = own
 * footprint radius, unit / unitR = the POI streaming unit (r2 C10). Rows with opts.lift rest on the row before (on).
 */
function buildPoiRows(plan) {
  for (const poi of plan.pois) {
    const fn = PREFABS[poi.type];
    const rows = fn ? fn(poi, makeRng(ihash(plan.seed, poi.index, 0x7f3))) : [];
    const c = Math.cos(poi.yaw), s = Math.sin(poi.yaw);
    poi.rows = rows.map((row, i) => {
      const [name, lx, lz, ly, opts0, minDetail = 0] = row;
      const seed = ihash(plan.seed, poi.index, i);
      const { opts, pad } = prepRow(name, opts0, makeRng((seed ^ 0x51ed) >>> 0));
      const yaw = qa(poi.yaw + ly), cx = qp(poi.x + lx * c + lz * s), cz = qp(poi.z - lx * s + lz * c);
      let x = cx, z = cz;
      const fo = FROM_ORIGIN[name];
      if (fo) { const half = fo(opts) / 2; x = qp(cx - half * Math.cos(yaw)); z = qp(cz + half * Math.sin(yaw)); }
      const inst = {
        id: `p.${poi.id}.${i}`, name, x, z, yaw, opts, seed, r: rowRadius(name, opts), pad, minDetail, poi: poi.id,
        unit: poi.id, unitR: poi.r, y: baseHeight(plan, x, z), cx, cz, kind: 'poi', on: null,
      };
      if (opts.lift) inst.on = `p.${poi.id}.${i - 1}`;
      return inst;
    });
  }
}

// ------------------------------------------------------------------------------------------------ hash
/** FNV-1a hash (hex) of everything the plan decides: macro grids, water, POIs, roads, bridges, POI rows. */
export function planHash(plan) {
  let h = 0x811c9dc5;
  const u32 = (v) => { h ^= v & 0xff; h = Math.imul(h, 0x01000193); h ^= (v >>> 8) & 0xff; h = Math.imul(h, 0x01000193); h ^= (v >>> 16) & 0xff; h = Math.imul(h, 0x01000193); h ^= v >>> 24; h = Math.imul(h, 0x01000193); };
  const f64 = new Float64Array(1), b32 = new Uint32Array(f64.buffer);
  const num = (v) => { f64[0] = v; u32(b32[0]); u32(b32[1]); };
  const str = (s) => { for (let i = 0; i < s.length; i++) u32(s.charCodeAt(i)); };
  const M = plan.macro;
  for (const A of [M.H, M.M, M.D]) { const U = new Uint32Array(A.buffer, A.byteOffset, A.length); for (let i = 0; i < U.length; i++) u32(U[i]); }
  for (let i = 0; i < M.R.length; i++) u32(M.R[i]);
  for (const rv of plan.rivers) { for (let i = 0; i < rv.x.length; i++) { num(rv.x[i]); num(rv.z[i]); num(rv.hw[i]); } }
  for (const L of plan.lakes) for (const [x, z] of L.poly) { num(x); num(z); }
  for (const p of plan.pois) { str(p.id); num(p.x); num(p.z); num(p.yaw); num(p.y); num(p.r); }
  for (const rd of plan.roads) { str(rd.id); for (let i = 0; i < rd.pts.length; i++) { num(rd.pts[i][0]); num(rd.pts[i][1]); num(rd.h[i]); } }
  for (const b of plan.bridges) { num(b.x); num(b.z); num(b.yaw); num(b.len); num(b.y); }
  for (const p of plan.pois) for (const r of p.rows || []) { str(r.id); str(r.name); num(r.x); num(r.z); num(r.yaw); u32(r.seed); str(JSON.stringify(r.opts)); }
  return (h >>> 0).toString(16).padStart(8, '0');
}

export { REGIONS, REGION_ID, HUB_REGION, SEA, ihash, hash01 };
