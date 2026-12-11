// POI prefabs (PLAN WP3, table 1b): every POI type's layout as rows [blueprint, lx, lz, yaw, opts, minDetail] in the
// POI's local frame (origin = the POI centre on its flat pad; local +Z = the POI yaw = toward the hub; local +X = world
// (cos yaw, -sin yaw), the Builder convention). Rows stay inside the POI radius r so they all stand on the flat pad.
// Rows are spawned in array order: a row with opts.lift rests on the row before it (lighthouse lantern on the tower deck).
// Layout code: trig allowed, positions quantised by worldPlan (1/256 m). The rng is per POI (seed, POI index): layouts may
// jitter decoration angles, nothing else depends on it. Footprint radii (rowRadius) feed the spacing / streaming rules.
import { BLUEPRINTS } from './blueprints/index.js';

const TAU = Math.PI * 2;
/** Point at polar (R, a) of the local frame: a = 0 -> local +Z, a = 90 deg -> local +X. */
const polar = (R, aDeg) => [R * Math.sin((aDeg * Math.PI) / 180), R * Math.cos((aDeg * Math.PI) / 180)];
/** yaw that turns a blueprint's local +Z toward the local point (tx, tz) from (x, z). */
const face = (x, z, tx, tz) => Math.atan2(tx - x, tz - z);

/** The tower deck height (buildTower: Hs 7.8 + beams 0.22 + deck 0.1, every tier). */
export const TOWER_DECK = 8.12;

/**
 * Layouts. Each returns rows [blueprint, lx, lz, yaw, opts, minDetail = 0]. poi = the placed POI (id, type, r, opts),
 * rng = makeRng(hash(seed, poiIndex, 0x7f3)).
 */
export const PREFABS = {
  hub: () => [],                      // the hub village is WorldGen._layout's (WP7 / WP8); the plan only reserves the unit
  // 修練の野: a fenced practice lane. The player spot is on the hub side facing inward (poi.opts.spot / fan): props keep out
  // of the 20 m x +-1.2 rad target fan; the low walls at the far end are the backstop beyond it.
  training: () => [
    ['menhir', 2.4, 14.5, 0.3, {}, 0],
    ['sign', -2.4, 14.8, Math.PI, {}, 0],
    ['fence', 7.5, 16.5, 0, { len: 6 }, 0],
    ['fence', -7.5, 16.5, 0, { len: 6 }, 0],
    ['fence', 15.5, 10, Math.PI / 2, { len: 6 }, 0],
    ['fence', -15.5, 10, Math.PI / 2, { len: 6 }, 0],
    ['crates', 3, 19.8, 0.4, {}, 1],
    ['wall', 4, -10.5, 0, { len: 4, h: 1.5 }, 0],
    ['wall', -4, -10.5, 0, { len: 4, h: 1.5 }, 0],
  ],
  // 黄昏の闘技場: 8 low walls on a broken ring R 24 (gaps every 45 deg incl. the hub side), 4 lamps outside it at R 27,
  // 2 signs beside the duel marks (0, +-10).
  arena: () => {
    const rows = [];
    for (let k = 0; k < 8; k++) { const a = k * 45 + 22.5, [x, z] = polar(24, a); rows.push(['wall', x, z, (a * Math.PI) / 180, { len: 6, h: 2.2 }, 0]); }
    for (let k = 0; k < 4; k++) { const a = k * 90 + 45, [x, z] = polar(27, a); rows.push(['lamp', x, z, (a * Math.PI) / 180 + Math.PI, {}, 0]); }
    rows.push(['sign', 2.2, 10, 0, {}, 0], ['sign', -2.2, -10, Math.PI, {}, 0]);
    return rows;
  },
  // 祠: a ruined altar, a brazier in front of it (the player arrives at (0, 8)), 4 lamps, 4 short walls on the diagonals.
  shrine: () => [
    ['ruins', 0, -4, 0, {}, 0],
    ['brazier', 0, 4, 0, { lit: true }, 0],
    ['lamp', 7.5, 7.5, -Math.PI / 4 * 3, {}, 0],
    ['lamp', -7.5, 7.5, Math.PI / 4 * 3, {}, 0],
    ['lamp', 6.5, -11, -Math.PI / 4, {}, 1],
    ['lamp', -6.5, -11, Math.PI / 4, {}, 1],
    ...[45, 135, 225, 315].map((a) => { const [x, z] = polar(15, a); return ['wall', x, z, (a * Math.PI) / 180, { len: 4, h: 1.5 }, 0]; }),
  ],
  // 封印地: the rune seal at the centre (boss spawn), a ring of big boulders, 3 broken wall fragments.
  lair: (poi, rng) => {
    const island = poi.id === 'lair_serpent';
    const rows = [['seal', 0, 0, 0, {}, 0]];
    const R = island ? 32 : 22, sc = island ? 1.5 : 2, n = 8;
    for (let k = 0; k < n; k++) { const a = (k * 360) / n + 22.5 + (rng() - 0.5) * 8, [x, z] = polar(R, a); rows.push(['boulder', x, z, rng() * TAU, { scale: sc, count: island ? 2 : 3 }, 0]); }
    for (const a of [60, 180, 300]) { const [x, z] = polar(14, a + (rng() - 0.5) * 10); rows.push(['wall', x, z, (a * Math.PI) / 180 + (rng() - 0.5) * 0.3, { len: 4, h: 2 }, 0]); }
    return rows;
  },
  // 白嶺の祭壇: ruins, a lit brazier in front, 4 low walls on the diagonals.
  altar: () => [
    ['ruins', 0, -3.5, 0, {}, 0],
    ['brazier', 0, 5, 0, { lit: true }, 0],
    ...[45, 135, 225, 315].map((a) => { const [x, z] = polar(12.5, a); return ['wall', x, z, (a * Math.PI) / 180, { len: 4, h: 1.5 }, 0]; }),
  ],
  // 若葉の集落: two small one-storey cottages and a barn round a well, fences, woodpile, crates, bench, hay and a
  // scarecrow (small footprints: the hamlet shares the loaded set with the hub and the colosseum, see the budget proof).
  hamlet: () => {
    const rows = [];
    const H = [[-10, -7, { storeys: 1, w: 5.6, d: 4.4 }], [11, -6, { storeys: 1, w: 5.4, d: 4.4 }], [-1, 13, { style: 'barn', w: 6.0, d: 4.8 }]];
    for (const [x, z, o] of H) rows.push(['house', x, z, face(x, z, 0, 0), o, 0]);
    rows.push(
      ['well', 0, 0, 0.6, {}, 0],
      ['fence', -20, 4, Math.PI / 2, { len: 8 }, 0],
      ['fence', 19, 7, Math.PI / 2, { len: 8 }, 0],
      ['woodpile', -15, -2, 1.2, {}, 0],
      ['crates', 14, 3, -0.7, {}, 0],
      ['bench', 4, 5, -0.9, {}, 1],
      ['hay', -12, 12, 0.4, {}, 1],
      ['scarecrow', -17, 17, 0.8, {}, 1],
    );
    return rows;
  },
  // 古王の砦: a watchtower inside a broken hexagon of 3 m walls (gaps at the corners).
  keep: () => {
    const rows = [['tower', 0, 0, 0, { banner: 0x2f4f8a }, 0]];
    for (let k = 0; k < 6; k++) { const a = 30 + k * 60, [x, z] = polar(13.5, a); rows.push(['wall', x, z, (a * Math.PI) / 180, { len: 10 }, 0]); }
    return rows;
  },
  // 崩れた王都: ruins, 3 broken walls, 4 boulders.
  ruinfield: (poi, rng) => {
    const rows = [['ruins', 0, 0, rng() * TAU, {}, 0]];
    for (const a of [40, 160, 280]) { const aj = a + (rng() - 0.5) * 12, [x, z] = polar(15, aj); rows.push(['wall', x, z, (aj * Math.PI) / 180, { len: 6 }, 0]); }
    for (const a of [0, 100, 200, 300]) { const [x, z] = polar(19, a); rows.push(['boulder', x, z, rng() * TAU, { scale: 1.5, count: 2 }, 0]); }
    return rows;
  },
  vista: () => [['tower', 0, 0, 0, {}, 0], ['crates', 5.2, 2, 0.5, {}, 0]],
  // 赤岩の石切場: a lookout tower, cut-stone walls, crates and a cart among big boulders.
  quarry: () => {
    const rows = [
      ['tower', -14, -14, 0.25, { banner: 0x8a4a2f }, 0],
      ['wall', 10, -16, 0.2, { len: 6, h: 2 }, 0],
      ['wall', 19, 4, 1.5, { len: 6, h: 2 }, 0],
      ['wall', -20, 7, -1.4, { len: 6, h: 2 }, 0],
      ['crates', 5, 12, 0.3, {}, 0],
      ['crates', 10, 15, -0.5, {}, 1],
      ['crates', -7, 16, 1.1, {}, 1],
      ['crates', 13, -6, 0.9, {}, 0],
      ['cart', 0, 18, 0.5, {}, 1],
    ];
    for (const a of [25, 50, 105, 125, 180, 255, 320, 345]) { const [x, z] = polar(25.5, a); rows.push(['boulder', x, z, a * 0.7, { scale: 2, count: 1 }, 0]); }
    return rows;
  },
  // 潮騒の灯台: a tower with a lit beacon on its deck (stacked row: spawned after the tower, rests on its deck).
  lighthouse: () => [
    ['tower', 0, 0, 0, { banner: 0xe0e0d0 }, 0],
    ['brazier', 0, 0, 0, { lit: true, lift: TOWER_DECK, beacon: true }, 0],
    ['crates', 5.5, 3, 0.4, {}, 0],
  ],
  // 試練石: the trial menhir behind the player spot (0, 0.6) with a signpost; the puzzle fan opens along local +Z.
  stone: () => [['menhir', 0, -1.2, 0, { runes: true }, 0], ['sign', 1.7, -1.5, 0.2, {}, 0]],
  waystone: () => [['waystone', 0, 0, 0, {}, 0]],
  // 野営地: tent, campfire, crates, two woodpiles and a fence.
  camp: () => [
    ['tent', -4, -4, 0.5, {}, 0],
    ['campfire', 0, 2, 0, { lit: true }, 0],
    ['crates', 5, -4, -0.3, {}, 0],
    ['woodpile', 4, 4.5, 0.9, {}, 0],
    ['woodpile', -5.5, 4, -0.6, {}, 1],
    ['fence', 0, -9.5, 0, { len: 8 }, 1],
  ],
};

/**
 * Footprint radius (m) of a blueprint instance with prepared opts: spacing (0.8 x (ri + rj)), scatter masks and
 * streaming radii use it. Measured bounding extents (ow/tools/count.mjs), boulders ~90 % of the random cluster's max.
 */
export function rowRadius(name, o = {}) {
  switch (name) {
    case 'house': return Math.hypot((o.w ?? 7.4) / 2 + 1, (o.d ?? 5.4) / 2 + 1 + (o.jetty || 0));
    case 'tower': return 4.3;
    case 'windmill': return 4.7;
    case 'well': return 2.1;
    case 'stall': return 2.2;
    case 'ruins': return 8.8;
    case 'wall': return (o.len ?? 6) / 2 + 0.3;
    case 'bridge': return (o.len ?? 12) / 2;
    case 'tree': return 2.4 * (o.scale ?? 1.25);
    case 'pine': return 1.9 * (o.scale ?? 1.3);
    case 'boulder': { const s = o.scale ?? 1, n = o.count ?? 2; return s * (n === 1 ? 1.5 : 2.6); }
    case 'bush': return 1.1 * (o.scale ?? 1.1);
    case 'crates': return 1.4;
    case 'barrel': return 0.5;
    case 'fence': return (o.len ?? 8) / 2 + 0.2;
    case 'lamp': return 0.6;
    case 'bench': return 0.9;
    case 'woodpile': return 0.8;
    case 'hay': return 1.2;
    case 'scarecrow': return 0.7;
    case 'sign': return 0.6;
    case 'cart': return 1.8;
    case 'waystone': return 1.2;
    case 'menhir': return 0.9;
    case 'brazier': return 0.6;
    case 'tent': return 2.2;
    case 'campfire': return 1.0;
    case 'seal': return 2.4;
    default: return 1.5;
  }
}

/** Prepared copy of a row's opts (blueprint prep with the instance rng) and its terrain pad (or null). */
export function prepRow(name, opts, rng) {
  const o = { ...opts }, bp = BLUEPRINTS[name];
  if (!bp) throw new Error(`prefab: unknown blueprint ${name}`);
  bp.prep?.(o, rng);
  return { opts: o, pad: bp.pad ? bp.pad(o) : null, bare: !!bp.bare };
}

/** Blueprints that build from their origin along local +X (the row gives the centre; the instance origin moves). */
export const FROM_ORIGIN = { fence: (o) => (o.len ?? 8) };
