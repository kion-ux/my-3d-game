// Per-tile instance planning of the open world (PLAN WP3 / D4): everything that stands in one WORLD.tile (32 m) square,
// as a pure function of (plan, tx, tz) - the same instances whatever order tiles are planned in, on every tier and peer.
//   POI rows   p.<poiId>.<row>   from plan.pois[].rows (prefabs), tile = the row's footprint centre (cx, cz)
//   bridges    b.<road>.<k>      from plan.bridges
//   scatter    s.<cx>.<cz>       one jittered 8 m grid (odd rows offset 4 m, jitter +-1.6 m); region table density / mix
//   props      q.<cx>.<cz>       small farm props on a 16 m grid (golden fields only, minDetail 1), own salt
// Instance = { id, name, x, z, yaw, opts, seed, r, pad, minDetail, poi, unit, unitR, y, cx, cz, kind, on }:
//   x / z / yaw / opts / seed / pad = what Builder + the blueprint get (opts prepared like WorldGen's add); y = pristine
//   baseHeight at the origin; r = own footprint radius (spacing / scatter streaming); unit / unitR = the POI streaming unit
//   and its radius (r2 C10: a POI loads / unloads as one unit); minDetail = lowest DETAIL tier that spawns it; on = the row
//   id a stacked row rests on (spawn after it); kind 'poi' | 'bridge' | 'scatter' | 'prop'.
// Scatter masks: dry (h > water + 0.35), slope < 0.7, road distance > max(2.6, 0.7 r + 1.2), river channel edge > 6.5,
// lake water > 4 m away, outside every POI disc (r + r_i + 1) and stone puzzle fan, clear of bridges; inside the hub square
// (|x|, |z| < 64) no scatter at all (the hub village is WorldGen._layout's). Overlaps are resolved by a per-cell priority
// hash against every neighbour candidate that passes its masks (order independent).
import { WORLD } from '../core/config.js';
import { makeRng, valueNoise2 } from '../core/math.js';
import { REGIONS, REGION_ID, SEA, ihash, hash01, salt } from './regions.js';
import { baseHeight, roadDist, riverEdgeDist, lakeSd, regionDither } from './worldPlan.js';
import { rowRadius, prepRow } from './prefabs.js';

export const SCATTER_CELL = 8;
export const PROP_CELL = 16;
const JIT = 1.6;
const HUB_SKIP = 64;
const SALT_S = 0x5ca7, SALT_Q = 0x9e0b, SALT_P = 0x7a1d, SALT_R = 0x3e91;
const wl = () => WORLD.waterLevel ?? -0.6;
const tileSize = () => WORLD.tile ?? 32;
const qp = (v) => Math.round(v * 256) / 256;
const qa = (a) => Math.round(a * 4096) / 4096;

/** Numeric key of tile (tx, tz) (|tx|, |tz| < 32768). */
export function tileKey(tx, tz) { return (tx + 32768) * 65536 + (tz + 32768); }
/** Tile coordinate of a world coordinate. */
export function tileOf(v) { return Math.floor(v / tileSize()); }

/** Call cb(tx, tz) for every tile whose square intersects the disc (x, z, r). No allocation. */
export function tilesInDisc(x, z, r, cb) {
  const T = tileSize(), t0x = Math.floor((x - r) / T), t1x = Math.floor((x + r) / T), t0z = Math.floor((z - r) / T), t1z = Math.floor((z + r) / T);
  for (let tz = t0z; tz <= t1z; tz++) {
    const z0 = tz * T, dz = z < z0 ? z0 - z : z > z0 + T ? z - z0 - T : 0;
    for (let tx = t0x; tx <= t1x; tx++) {
      const x0 = tx * T, dx = x < x0 ? x0 - x : x > x0 + T ? x - x0 - T : 0;
      if (dx * dx + dz * dz <= r * r) cb(tx, tz);
    }
  }
}

/** POI streaming units (r2 C10): [{ id, x, z, r, rows }] (cached on the plan). The hub unit has no rows (its village is WorldGen's). */
export function poiUnits(plan) {
  if (!plan._units) plan._units = plan.pois.map((p) => ({ id: p.id, x: p.x, z: p.z, r: p.r, rows: p.rows || [] }));
  return plan._units;
}

// POI rows and bridges by tile (built once per plan, independent of the order tiles are asked for)
function fixedIndex(plan) {
  if (plan._tileFixed) return plan._tileFixed;
  const T = tileSize(), map = new Map();
  const put = (inst) => { const k = tileKey(Math.floor(inst.cx / T), Math.floor(inst.cz / T)); let l = map.get(k); if (!l) map.set(k, (l = [])); l.push(inst); };
  for (const p of plan.pois) for (const r of p.rows || []) put(r);
  plan.bridges.forEach((b, k) => {
    const len = b.len, c = Math.cos(b.yaw), s = Math.sin(b.yaw), e = len / 2 + 1;
    put({
      id: b.id, name: 'bridge', x: b.x, z: b.z, yaw: b.yaw, opts: { len }, seed: ihash(plan.seed, 0xb41d, k), r: len / 2, pad: null,
      minDetail: 0, poi: null, unit: null, unitR: 0, y: b.y, cx: b.x, cz: b.z, kind: 'bridge', on: null,
      ends: [[qp(b.x - c * e), qp(b.z + s * e)], [qp(b.x + c * e), qp(b.z - s * e)]],
    });
  });
  plan._tileFixed = map;
  return map;
}

// ---------------------------------------------------------------------------------------------- scatter candidates
// A candidate: { cx, cz, x, z, name, opts, r, pri, ok } - ok = passes its own masks (computed lazily, memoised per call).
function scatterRaw(plan, cx, cz) {
  const seed = plan.seed;
  const h0 = hash01(seed, cx, cz, SALT_S);
  if (h0 >= 0.3) return null;                                           // max density of every region (W / P 0.3)
  const x = (cx + 0.5) * SCATTER_CELL + ((cz & 1) ? 4 : 0) + (hash01(seed, cx, cz, SALT_S + 1) - 0.5) * 2 * JIT;
  const z = (cz + 0.5) * SCATTER_CELL + (hash01(seed, cx, cz, SALT_S + 2) - 0.5) * 2 * JIT;
  if (Math.abs(x) < HUB_SKIP && Math.abs(z) < HUB_SKIP) return null;
  if (Math.abs(x) > plan.half - 2 || Math.abs(z) > plan.half - 2) return null;
  const id = regionDither(plan, x, z, hash01(seed, cx, cz, SALT_S + 3));
  if (id === SEA) return null;
  const row = REGIONS[id], sc = row.scatter;
  if (!sc || !sc.p) return null;
  // clumping: density modulated by a 56 m value noise (mean factor 1)
  const clump = 0.35 + 1.3 * 0.5 * (valueNoise2(x / 56, z / 56, salt(seed, 50)) + 1);
  if (h0 >= sc.p * clump) return null;
  let u = hash01(seed, cx, cz, SALT_S + 4) * sc.mix.reduce((a, m) => a + m[1], 0), pick = sc.mix[0];
  for (const m of sc.mix) { if (u < m[1]) { pick = m; break; } u -= m[1]; }
  const name = pick[0], v = hash01(seed, cx, cz, SALT_S + 5);
  const opts = { ...(pick[2] || {}) };
  const s0 = opts.scale ?? 1;
  if (name === 'tree') opts.scale = 0.85 + 0.4 * v;
  else if (name === 'pine') opts.scale = 0.85 + 0.45 * v;
  else if (name === 'bush') opts.scale = 0.7 + 0.4 * v;
  else if (name === 'boulder') { opts.scale = s0 * (0.8 + 0.5 * v); opts.count = hash01(seed, cx, cz, SALT_S + 6) < 0.4 ? 2 : 1; }
  return { cx, cz, x: qp(x), z: qp(z), name, opts, r: rowRadius(name, opts), pri: hash01(seed, cx, cz, SALT_P), ok: -1, y: 0, regionId: id };
}

/** Masks shared by scatter and props: returns the pristine height when the spot is free, NaN otherwise. */
function spotFree(plan, x, z, r) {
  // POI discs and stone puzzle fans
  const PG = plan.poiGrid, pc = Math.floor((x - PG.x0) / PG.cell), pr = Math.floor((z - PG.x0) / PG.cell);
  if (pc >= 0 && pr >= 0 && pc < PG.n && pr < PG.n) {
    const list = PG.cells[pr * PG.n + pc];
    for (let i = 0; i < list.length; i++) {
      const p = plan.pois[list[i]], dx = x - p.x, dz = z - p.z;
      if (dx * dx + dz * dz < (p.r + r + 1) * (p.r + r + 1)) return NaN;
      if (p.opts.fan) {
        // stone-local point: local +X = (cos yaw, -sin yaw), local +Z = (sin yaw, cos yaw)
        const c = Math.cos(p.yaw), s = Math.sin(p.yaw), lx = dx * c - dz * s, lz = dx * s + dz * c, f = p.opts.fan, m = r + 1;
        if (lx > f[0] - m && lx < f[1] + m && lz > f[2] - m && lz < f[3] + m) return NaN;
      }
    }
  }
  for (const b of plan.bridges) { const dx = x - b.x, dz = z - b.z, R = b.len / 2 + r + 2; if (dx * dx + dz * dz < R * R) return NaN; }
  if (roadDist(plan, x, z) <= Math.max(2.6, 0.7 * r + 1.2)) return NaN;
  if (riverEdgeDist(plan, x, z) <= 6.5) return NaN;
  if (lakeSd(plan, x, z) > -4) return NaN;
  const h = baseHeight(plan, x, z), water = wl();
  if (h <= water + 0.35) return NaN;
  const hx = baseHeight(plan, x + 1, z), hz = baseHeight(plan, x, z + 1);
  if ((hx - h) * (hx - h) + (hz - h) * (hz - h) >= 0.49) return NaN;
  if (hx <= water + 0.35 || hz <= water + 0.35) return NaN;
  return h;
}

function candOk(plan, c) {
  if (c.ok < 0) { const h = spotFree(plan, c.x, c.z, c.r); c.ok = Number.isNaN(h) ? 0 : 1; c.y = h; }
  return c.ok === 1;
}

/** Scatter candidate of cell (cx, cz) through a per-call memo (Map keyed by cell). */
function candAt(plan, memo, cx, cz) {
  const k = (cx + 32768) * 65536 + (cz + 32768);
  let c = memo.get(k);
  if (c === undefined) { c = scatterRaw(plan, cx, cz); memo.set(k, c); }
  return c;
}

// largest scatter radius (boulders of the quarry mix: 2.6 x 1.8 x 1.3) -> neighbour reach in cells
const R_MAX = 6.2, REACH = Math.ceil((0.8 * 2 * R_MAX + JIT * 2 + 4) / SCATTER_CELL);

/** A passing candidate loses to any higher-priority passing neighbour closer than 0.8 (ri + rj) (+ 2 cm). */
function survives(plan, memo, c) {
  if (!candOk(plan, c)) return false;
  for (let dz = -REACH; dz <= REACH; dz++) for (let dx = -REACH; dx <= REACH; dx++) {
    if (!dx && !dz) continue;
    const o = candAt(plan, memo, c.cx + dx, c.cz + dz);
    if (!o || o.pri < c.pri || (o.pri === c.pri && (o.cz < c.cz || (o.cz === c.cz && o.cx < c.cx)))) continue;
    const lim = 0.8 * (c.r + o.r) + 0.02, ddx = o.x - c.x, ddz = o.z - c.z;
    if (ddx * ddx + ddz * ddz >= lim * lim) continue;
    if (candOk(plan, o)) return false;
  }
  return true;
}

function scatterInstance(plan, c, kind, idp, saltK) {
  const seed = ihash(plan.seed, c.cx, c.cz, saltK);
  const { opts, pad } = prepRow(c.name, c.opts, makeRng((seed ^ 0x51ed) >>> 0));
  return {
    id: `${idp}.${c.cx}.${c.cz}`, name: c.name, x: c.x, z: c.z, yaw: qa(hash01(plan.seed, c.cx, c.cz, SALT_R + saltK) * Math.PI * 2), opts, seed,
    r: c.r, pad, minDetail: kind === 'prop' ? 1 : 0, poi: null, unit: null, unitR: 0, y: c.y, cx: c.x, cz: c.z, kind, on: null,
  };
}

// ---------------------------------------------------------------------------------------------- props (16 m grid)
function propRaw(plan, qx, qz) {
  const seed = plan.seed, h0 = hash01(seed, qx, qz, SALT_Q);
  const F = REGIONS[REGION_ID.F], P = F.props;
  if (h0 >= P.p) return null;
  const x = (qx + 0.5) * PROP_CELL + (hash01(seed, qx, qz, SALT_Q + 1) - 0.5) * 6, z = (qz + 0.5) * PROP_CELL + (hash01(seed, qx, qz, SALT_Q + 2) - 0.5) * 6;
  if (Math.abs(x) < HUB_SKIP && Math.abs(z) < HUB_SKIP) return null;
  if (regionDither(plan, x, z, hash01(seed, qx, qz, SALT_Q + 3)) !== F.id) return null;
  let u = hash01(seed, qx, qz, SALT_Q + 4) * P.mix.reduce((a, m) => a + m[1], 0), pick = P.mix[0];
  for (const m of P.mix) { if (u < m[1]) { pick = m; break; } u -= m[1]; }
  const name = pick[0], opts = { ...(pick[2] || {}) };
  if (name === 'fence') opts.len = 6;
  return { cx: qx, cz: qz, x: qp(x), z: qp(z), name, opts, r: rowRadius(name, opts), pri: 0, ok: -1, y: 0 };
}

/**
 * Instances of tile (tx, tz), APPENDED to out (returned). Pure: depends only on the plan and (tx, tz).
 * Order inside a tile: POI rows (row order: stacked rows after their support), bridges, scatter (cell order), props.
 */
export function planTile(plan, tx, tz, out = []) {
  const T = tileSize(), x0 = tx * T, z0 = tz * T, x1 = x0 + T, z1 = z0 + T;
  const fixed = fixedIndex(plan).get(tileKey(tx, tz));
  if (fixed) for (const inst of fixed) out.push(inst);
  const memo = new Map();
  const C = SCATTER_CELL;
  // scatter: cells whose jittered point can fall in the tile (odd rows shift 4 m)
  const c0 = Math.floor((x0 - 4 - JIT) / C) - 1, c1 = Math.floor((x1 + JIT) / C);
  const r0 = Math.floor((z0 - JIT) / C) - 1, r1 = Math.floor((z1 + JIT) / C);
  for (let cz = r0; cz <= r1; cz++) for (let cx = c0; cx <= c1; cx++) {
    const c = candAt(plan, memo, cx, cz);
    if (!c || c.x < x0 || c.x >= x1 || c.z < z0 || c.z >= z1) continue;
    if (survives(plan, memo, c)) out.push(scatterInstance(plan, c, 'scatter', 's', SALT_S));
  }
  // props: 16 m grid, golden fields only, never next to a passing scatter candidate
  const P = PROP_CELL;
  for (let qz = Math.floor((z0 - 3) / P); qz <= Math.floor((z1 + 3) / P); qz++) for (let qx = Math.floor((x0 - 3) / P); qx <= Math.floor((x1 + 3) / P); qx++) {
    const q = propRaw(plan, qx, qz);
    if (!q || q.x < x0 || q.x >= x1 || q.z < z0 || q.z >= z1) continue;
    if (!candOk(plan, q)) continue;
    let clear = true;
    const scx = Math.floor((q.x - 4) / C), scz = Math.floor(q.z / C), reach = REACH + 1;
    for (let dz = -reach; dz <= reach && clear; dz++) for (let dx = -reach; dx <= reach; dx++) {
      const o = candAt(plan, memo, scx + dx, scz + dz);
      if (!o) continue;
      const lim = 0.8 * (q.r + o.r) + 0.02, ddx = o.x - q.x, ddz = o.z - q.z;
      if (ddx * ddx + ddz * ddz < lim * lim && candOk(plan, o)) { clear = false; break; }
    }
    if (clear) out.push(scatterInstance(plan, q, 'prop', 'q', SALT_Q));
  }
  return out;
}

/** Every planned instance of the world (all tiles), e.g. for budget proofs and the map view. */
export function planAll(plan, out = []) {
  const T = tileSize(), n = Math.ceil(plan.half / T);
  for (let tz = -n; tz < n; tz++) for (let tx = -n; tx < n; tx++) planTile(plan, tx, tz, out);
  return out;
}
