// Open-world regions (PLAN D6, table 1b): the authored 16 x 16 macro table of 64 m cells, the island mask, the warped
// region lookup with 24 m blending, and every region's parameters (height profile, surface, scatter, mood).
// The map is authored, the seed only changes details (noise phases): every seed has the same regions in the same places.
// Pure functions of (seed, x, z). Height code uses hash / value noise / sqrt / abs / floor / min / max only (no sin,
// cos or pow: every engine and every peer must produce the same bits); the per-sample helpers never allocate.
// Coordinates are world metres of the 1024 m reference world; an optional k = extent / 1024 scales them (D1).
import { valueNoise2, fbm2, smoothstep } from '../core/math.js';

/** Reference world extent (m) the table, the island and every authored coordinate are written for. */
export const REF_EXTENT = 1024;
export const MACRO_N = 16;
export const MACRO_CELL = 64;

// North = -z (row 0 is the far north). Column c -> x0 = -512 + 64 c, row r -> z0 = -512 + 64 r.
export const MACRO_TABLE = [
  '~~~~~~~~~~~~~~~~',
  '~QQPPSSSSSPPPP~~',
  '~QQPPSSSSSPPRR~~',
  '~QQQPPPSPPPRRRR~',
  '~EQQWWPPPPWRRRR~',
  '~EEWWWFFFFWWRRR~',
  '~EEWWFFFFFFWRRR~',
  '~EEEWFFHHFFFWRR~',
  '~EEEWFFHHFFLLLL~',
  '~EEMMFFFLLLLLLL~',
  '~~MMMMFFLLLLL~~~',
  '~~MMMMCCCLLLC~~~',
  '~~~~~~~~~~~~~~~~',
  '~~~~~~~~~~~~~~~~',
  '~~~~~~~~~~~~~~~~',
  '~~~~~~~~~~~~~~~~',
];

/**
 * Region rows (index = numeric region id, stored in plan.macro.R). h: macro height profile (see profileHeight),
 * detail: amplitude (m) of the fine fbm detail added per sample, grass: grass density, tint: tint bias, scorch /
 * snow / marsh: surface weights, scatter: { p (probability per 8 m cell), mix [[blueprint, weight, opts?]] },
 * props: tier-gated small props on the 16 m prop grid (minDetail 1), mood / moodWeight: sky bias (WP9 / WP11),
 * color: map colour (worldmap tool, MapView).
 */
export const REGIONS = [
  { id: 0, key: '~', name: '外海', en: 'Open Sea', tier: 0, detail: 0.1, grass: 0, tint: 0, scorch: 0, snow: 0, marsh: 0,
    scatter: { p: 0, mix: [] }, props: null, mood: null, moodWeight: 0, color: 0x2b5d80 },
  { id: 1, key: 'H', name: '灰燼の里', en: 'Emberfall (hub)', tier: 0, hub: true, detail: 0.35, grass: 0.85, tint: 0, scorch: 0, snow: 0, marsh: 0,
    scatter: { p: 0, mix: [] }, props: null, mood: null, moodWeight: 0, color: 0xc9a36a },
  { id: 2, key: 'F', name: '黄金野', en: 'Golden Fields', tier: 1, detail: 0.35, grass: 0.85, tint: 0.12, scorch: 0, snow: 0, marsh: 0,
    scatter: { p: 0.04, mix: [['tree', 0.5], ['bush', 0.3], ['boulder', 0.2]] },
    props: { p: 0.16, mix: [['fence', 0.45], ['hay', 0.4], ['scarecrow', 0.15]] }, fields: 0.2, mood: 'day', moodWeight: 0.4, color: 0xb9b45a },
  { id: 3, key: 'W', name: '若葉の森', en: 'Greenleaf Woods', tier: 2, detail: 0.7, grass: 0.95, tint: -0.22, scorch: 0, snow: 0, marsh: 0,
    scatter: { p: 0.3, mix: [['tree', 0.5], ['pine', 0.2], ['bush', 0.2], ['boulder', 0.1]] }, props: null, mood: 'day', moodWeight: 0.4, color: 0x3f7d3a },
  { id: 4, key: 'L', name: '鏡湖', en: 'Mirror Lake', tier: 2, detail: 0.25, grass: 0.8, tint: -0.08, scorch: 0, snow: 0, marsh: 0,
    scatter: { p: 0.1, mix: [['bush', 0.5], ['tree', 0.3], ['boulder', 0.2]] }, props: null, mood: 'day', moodWeight: 0.4, color: 0x7fb7a0 },
  { id: 5, key: 'M', name: '霧沼', en: 'Mist Marsh', tier: 2, detail: 0.12, grass: 0.55, tint: -0.15, scorch: 0, snow: 0, marsh: 1,
    scatter: { p: 0.12, mix: [['bush', 0.5], ['tree', 0.3, { autumn: true }], ['boulder', 0.2]] }, props: null, mood: 'storm', moodWeight: 0.7, color: 0x5f6b4a },
  { id: 6, key: 'P', name: '松籟高地', en: 'Pinewind Highlands', tier: 3, detail: 1.1, grass: 0.6, tint: 0.05, scorch: 0, snow: 0, marsh: 0,
    scatter: { p: 0.3, mix: [['pine', 0.7], ['boulder', 0.2], ['bush', 0.1]] }, props: null, mood: 'day', moodWeight: 0.4, color: 0x2f5b45 },
  { id: 7, key: 'R', name: '古王の廃墟', en: 'Old King\'s Ruins', tier: 3, detail: 0.6, grass: 0.55, tint: 0.2, scorch: 0, snow: 0, marsh: 0,
    scatter: { p: 0.06, mix: [['boulder', 0.6], ['bush', 0.4]] }, props: null, rockPatches: 0.35, mood: 'dusk', moodWeight: 0.5, color: 0xa79a7c },
  { id: 8, key: 'Q', name: '赤岩の採石場', en: 'Red Rock Quarry', tier: 3, detail: 0.5, grass: 0.15, tint: 0.3, scorch: 0, snow: 0, marsh: 0,
    scatter: { p: 0.1, mix: [['boulder', 0.8, { scale: 1.8 }], ['bush', 0.2]] }, props: null, mood: 'dusk', moodWeight: 0.5, color: 0xa4573e },
  { id: 9, key: 'S', name: '白嶺', en: 'White Peak', tier: 4, detail: 1.4, grass: 0.4, tint: 0.1, scorch: 0, snow: 1, marsh: 0,
    scatter: { p: 0.08, mix: [['pine', 0.6], ['boulder', 0.4]] }, props: null, mood: 'day', moodWeight: 0.4, color: 0xdde6ea },
  { id: 10, key: 'E', name: '灼土', en: 'Ember Waste', tier: 4, detail: 0.5, grass: 0.05, tint: 0.25, scorch: 0.9, snow: 0, marsh: 0,
    scatter: { p: 0.06, mix: [['boulder', 0.7], ['tree', 0.3, { autumn: true }]] }, props: null, mood: 'ember', moodWeight: 0.8, color: 0x5e3a2e },
  { id: 11, key: 'C', name: '浜', en: 'Shore', tier: 1, detail: 0.15, grass: 0.1, tint: 0.1, scorch: 0, snow: 0, marsh: 0,
    scatter: { p: 0.04, mix: [['boulder', 1.0]] }, props: null, mood: null, moodFrom: 'neighbour', moodWeight: 0, color: 0xd9c690 },
];
export const SEA = 0;
export const REGION_ID = Object.fromEntries(REGIONS.map((r) => [r.key, r.id]));
export const HUB_REGION = REGION_ID.H;
export const COAST_REGION = REGION_ID.C;

// table with every '~' cell replaced by the nearest land cell's region (cells inside the island mask that the table
// marks as sea take the nearest land region, table 1b); ties broken by scan order -> fixed, seed independent
const FILLED = new Uint8Array(MACRO_N * MACRO_N);
{
  const land = [];
  for (let r = 0; r < MACRO_N; r++) for (let c = 0; c < MACRO_N; c++) { const ch = MACRO_TABLE[r][c]; if (ch !== '~') land.push([c, r, REGION_ID[ch]]); }
  for (let r = 0; r < MACRO_N; r++) for (let c = 0; c < MACRO_N; c++) {
    const ch = MACRO_TABLE[r][c];
    if (ch !== '~') { FILLED[r * MACRO_N + c] = REGION_ID[ch]; continue; }
    let best = 1e9, id = REGION_ID.C;
    for (const [lc, lr, lid] of land) { const d = (lc - c) * (lc - c) + (lr - r) * (lr - r); if (d < best) { best = d; id = lid; } }
    FILLED[r * MACRO_N + c] = id;
  }
}
/** Region id of macro cell (c, r) with sea cells filled by the nearest land region (clamped to the table). */
export function cellRegion(c, r) {
  c = c < 0 ? 0 : c > MACRO_N - 1 ? MACRO_N - 1 : c;
  r = r < 0 ? 0 : r > MACRO_N - 1 ? MACRO_N - 1 : r;
  return FILLED[r * MACRO_N + c];
}
/** Raw table region of cell (c, r) (0 = sea as authored). */
export function tableRegion(c, r) {
  if (c < 0 || r < 0 || c >= MACRO_N || r >= MACRO_N) return SEA;
  return REGION_ID[MACRO_TABLE[r][c]];
}

/** uint32 hash of up to 4 ints (order-independent of any call sequence: planning is stateless). */
export function ihash(a, b = 0, c = 0, d = 0) {
  let h = Math.imul((a | 0) ^ 0x2545f491, 0x9e3779b1);
  h = Math.imul(h ^ (b | 0) ^ (h >>> 15), 0x85ebca6b);
  h = Math.imul(h ^ (c | 0) ^ (h >>> 13), 0xc2b2ae35);
  h = Math.imul(h ^ (d | 0) ^ (h >>> 16), 0x27d4eb2f);
  h ^= h >>> 15;
  return h >>> 0;
}
/** [0, 1) hash of up to 4 ints. */
export const hash01 = (a, b, c, d) => ihash(a, b, c, d) / 4294967296;

/** Integer noise seed for channel k of a world seed (same mixing as WorldGen's genMap). */
export const salt = (seed, k) => ((seed ^ Math.imul(k + 1, 0x9e3779b1)) >>> 0) % 100003;

// ---------------------------------------------------------------------------------------------- island mask
export const MASK = { beach0: 0.97, coast: 1.0, shelf: 1.09, deep: 1.12, currentFrom: 1.05, currentTo: 1.09 };
/**
 * Island mask (table 1b): m = ((x / 440)^4 + ((z + 100) / 350)^4)^(1/4) + fbm2(x / 180, z / 180) * 0.055. Land where m < 1;
 * beach m 0.97..1.0, wadeable shelf 1.0..1.09, slope to the deep sea 1.09..1.12. Works in world metres, k = extent / 1024.
 */
export function islandMask(seed, x, z, k = 1) {
  const u = x / (440 * k), v = (z + 100 * k) / (350 * k);
  const u2 = u * u, v2 = v * v;
  return Math.sqrt(Math.sqrt(u2 * u2 + v2 * v2)) + fbm2(x / (180 * k), z / (180 * k), 3, salt(seed, 1)) * 0.055;
}

// ---------------------------------------------------------------------------------------------- region lookup
const BLEND = 12 / MACRO_CELL;            // half of the 24 m blend band, in cells
const WARP = 46;                           // border warp amplitude: 3-octave fbm (p10..p90 +-0.42) -> +-20 m typical (D6)
const _ids = new Uint8Array(4), _ws = new Float32Array(4);

/**
 * The (up to 4) region weights at (x, z): a partition of unity over the warped table cells, blended over 24 m at
 * every border. Writes ids / ws (length >= 4) and returns the count of distinct regions (weights sum to 1).
 */
export function regionWeights(seed, x, z, ids, ws, k = 1) {
  const s2 = salt(seed, 2), s3 = salt(seed, 3);
  const xr = x / k, zr = z / k;
  const u = (xr + WARP * fbm2(xr / 110, zr / 110, 3, s2) + 512) / MACRO_CELL;
  const v = (zr + WARP * fbm2(xr / 110 + 31.4, zr / 110 - 17.9, 3, s3) + 512) / MACRO_CELL;
  const c = Math.floor(u), r = Math.floor(v), fu = u - c, fv = v - r;
  let c2, wu, r2, wv;
  if (fu < 0.5) { c2 = c - 1; wu = 1 - smoothstep(-BLEND, BLEND, fu); } else { c2 = c + 1; wu = 1 - smoothstep(-BLEND, BLEND, 1 - fu); }
  if (fv < 0.5) { r2 = r - 1; wv = 1 - smoothstep(-BLEND, BLEND, fv); } else { r2 = r + 1; wv = 1 - smoothstep(-BLEND, BLEND, 1 - fv); }
  let n = addW(ids, ws, 0, cellRegion(c, r), (1 - wu) * (1 - wv));
  n = addW(ids, ws, n, cellRegion(c2, r), wu * (1 - wv));
  n = addW(ids, ws, n, cellRegion(c, r2), (1 - wu) * wv);
  return addW(ids, ws, n, cellRegion(c2, r2), wu * wv);
}
function addW(ids, ws, n, id, w) {
  if (w <= 0) return n;
  for (let i = 0; i < n; i++) if (ids[i] === id) { ws[i] += w; return n; }
  ids[n] = id; ws[n] = w;
  return n + 1;
}

/**
 * Region at (x, z) into out { id, id2, w }: id = dominant region, id2 = the runner-up (id when there is none), w = the
 * runner-up's weight (0..0.5). The beach band (island mask 0.955..0.985) turns into region C, the sea beyond the coast
 * (mask >= 1) is region 0. No allocation.
 */
export function regionInto(seed, x, z, out, k = 1) {
  const n = regionWeights(seed, x, z, _ids, _ws, k);
  let a = 0;
  for (let i = 1; i < n; i++) if (_ws[i] > _ws[a]) a = i;
  let b = -1;
  for (let i = 0; i < n; i++) if (i !== a && (b < 0 || _ws[i] > _ws[b])) b = i;
  let id = _ids[a], id2 = b >= 0 ? _ids[b] : id, w = b >= 0 ? _ws[b] : 0;
  const m = islandMask(seed, x, z, k);
  if (m >= MASK.coast) { id2 = id; id = SEA; w = 0; }
  else if (m > 0.955 && id !== COAST_REGION) {
    const cw = smoothstep(0.955, 0.985, m);
    if (cw >= 0.5) { id2 = id; id = COAST_REGION; w = 1 - cw; } else { id2 = COAST_REGION; w = cw; }
  }
  out.id = id; out.id2 = id2; out.w = w;
  return out;
}

// ---------------------------------------------------------------------------------------------- height profiles
// Snow peak dome centre (m, reference frame).
const PEAK_X = -30, PEAK_Z = -392, PEAK_R = 200;

/**
 * Macro height profile of region `id` at (x, z) (reference metres; before the coast, carves, pads and the fine
 * detail noise). Low frequencies only (>= 25 m features): plan.macro samples it every 4 m and interpolates bicubically.
 */
export function profileHeight(id, seed, x, z) {
  switch (id) {
    case 1: case 2: // hub underlay (r2 C2) and farmland: 1..3 m, gentle
      return 2.0 + 1.0 * fbm2(x / 96, z / 96, 2, salt(seed, 10));
    case 3: // woods: 2..6 m rolling
      return 4.0 + 2.2 * fbm2(x / 72, z / 72, 3, salt(seed, 11));
    case 4: // lake shores 0.5..1.5 m (the basin itself is the authored lake carve)
      return 1.0 + 0.5 * fbm2(x / 60, z / 60, 2, salt(seed, 12));
    case 5: { // marsh: -0.35 +- 0.3 with pools below the water line
      const pool = Math.max(0, valueNoise2(x / 26, z / 26, salt(seed, 14)) - 0.45);
      return -0.3 + 0.3 * fbm2(x / 48, z / 48, 2, salt(seed, 13)) - 0.9 * pool;
    }
    case 6: { // pine highlands: 8..22 m ridges
      const rg = 1 - Math.abs(valueNoise2(x / 120, z / 120, salt(seed, 15)));
      return 8.5 + 12.5 * rg * rg + 2.0 * fbm2(x / 50, z / 50, 2, salt(seed, 16));
    }
    case 7: // ruin fields: 3..8 m low hills
      return 5.5 + 2.6 * fbm2(x / 80, z / 80, 3, salt(seed, 17));
    case 8: { // quarry: 6..14 m with terraced pits (continuous terraces: risers over 35 % of each 3 m step)
      const pit = 7 * Math.max(0, valueNoise2(x / 56, z / 56, salt(seed, 19)) - 0.3);
      const b = 11 + 3.5 * fbm2(x / 100, z / 100, 2, salt(seed, 18)) - pit;
      const t = b / 3, ft = Math.floor(t);
      return (ft + smoothstep(0.65, 1, t - ft)) * 3;
    }
    case 9: { // snow peak: 22..40 m (<= H_MAX 45)
      const dx = x - PEAK_X, dz = z - PEAK_Z, dome = Math.max(0, 1 - Math.sqrt(dx * dx + dz * dz) / PEAK_R);
      const rg = 1 - Math.abs(valueNoise2(x / 90, z / 90, salt(seed, 20)));
      return 21 + 15 * dome * (0.55 + 0.45 * rg) + 2.5 * fbm2(x / 45, z / 45, 2, salt(seed, 21));
    }
    case 10: { // ember waste: 2..8 m with crater bowls
      const cr = Math.max(0, valueNoise2(x / 40, z / 40, salt(seed, 23)) - 0.4);
      return 5.6 + 2.4 * fbm2(x / 70, z / 70, 2, salt(seed, 22)) - 6 * cr;
    }
    case 11: // coast: 0.2..1.0 m beach
      return 0.6 + 0.4 * fbm2(x / 40, z / 40, 2, salt(seed, 24));
    default:
      return -1.9;
  }
}
