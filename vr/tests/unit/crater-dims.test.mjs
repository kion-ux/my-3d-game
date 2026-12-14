// Node unit test for src/magic/craterDims.js (sandbox.md 2.7.1): table of (blastR, want, power, soil) -> (r, depth),
// clamps 12 / 3, monotonic in power, soil factors.
// Run: node tests/unit/crater-dims.test.mjs
import { craterDims, soilFactor, SOIL_K } from '../../src/magic/craterDims.js';

let fails = 0, passes = 0;
const ok = (c, m) => { if (c) passes++; else { fails++; console.log(`FAIL ${m}`); } };
const near = (a, b, e = 1e-3) => Math.abs(a - b) <= e;
const o = { r: 0, depth: 0, rim: 0 };

// table (soil ids: GRASS 0, DIRT 1, ROCK 2, SAND 3, PATH 4, RIVERBED 5, SUBSOIL 6)
const T = [
  // blastR, want, power, soil, r, depth
  [4, 0.4, 1, 0, 3, 0.66],        // fireball on grass
  [8, 2.2, 1, 0, 6, 2.2],         // meteor on grass
  [8, 2.2, 1, 3, 6, 2.75],        // meteor on sand (arena floor)
  [8, 2.2, 2, 0, 6 * Math.cbrt(2), 2.2 * Math.cbrt(2)],   // 2x charged meteor
  [1, 0.05, 1, 0, 0.75, 0.165],   // small blast: depth from 0.22 r
  [0.2, 0, 1, 0, 0.5, 0.11],      // minimum radius 0.5
  [30, 9, 2, 3, 12, 3],           // clamps 12 / 3
  [4, 0.4, 1, 2, 3, 0.396],       // rock: x0.6
];
for (const [R, w, p, s, r, d] of T) {
  craterDims(R, w, p, SOIL_K[s], o);
  ok(near(o.r, r, 2e-3) && near(o.depth, d, 2e-3), `craterDims(${R}, ${w}, ${p}, soil ${s}) = r ${o.r.toFixed(3)} d ${o.depth.toFixed(3)} (want ${r.toFixed(3)} / ${d.toFixed(3)})`);
}
// clamps on extreme inputs
craterDims(1e6, 1e6, 1e6, 10, o); ok(o.r === 12 && o.depth === 3, 'upper clamps 12 / 3');
craterDims(0, 0, 0, 0.1, o); ok(o.r === 0.5 && o.depth === 0.1, 'lower clamps 0.5 / 0.1 (power 0 = default 1)');
craterDims(NaN, NaN, 1, 1, o); ok(o.r === 0.5 && o.depth >= 0.1 && Number.isFinite(o.depth), 'NaN inputs stay finite');
// monotonic in power (non-decreasing), strictly between 0.343 and 2.0
let prevR = 0, prevD = 0, mono = true;
for (let p = 0.1; p <= 3; p += 0.05) {
  craterDims(6, 1, p, 1, o);
  if (o.r < prevR - 1e-9 || o.depth < prevD - 1e-9) mono = false;
  prevR = o.r; prevD = o.depth;
}
ok(mono, 'r and depth are non-decreasing in power');
craterDims(6, 1, 0.3, 1, o); const lo = o.depth; craterDims(6, 1, 2, 1, o); ok(o.depth > lo * 1.7, 'power 2 digs much deeper than power 0.3');
// rim: loose soil piles more
craterDims(4, 0.4, 1, SOIL_K[3], o); const sandRim = o.rim; craterDims(4, 0.4, 1, SOIL_K[2], o);
ok(sandRim > o.rim && near(sandRim, 0.275), `rim sand ${sandRim} > rock ${o.rim}`);
// soil factor modifiers
ok(near(soilFactor(3), 1.25) && near(soilFactor(2), 0.6) && near(soilFactor(0, 0.8, 0), 0.7) && near(soilFactor(1, 0, 0.9), 1.21), 'soilFactor frozen x0.7 / wet x1.1');
ok(soilFactor(99) === 1, 'unknown soil = 1');
// reuses out, allocation-free default
ok(craterDims(4, 0.4, 1, 1, o) === o, 'returns the given out object');

console.log(`crater-dims: ${passes} passed, ${fails} failed`);
process.exit(fails ? 1 : 0);
