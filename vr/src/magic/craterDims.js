// Crater size of a blast from its radius, the spell's requested depth, the cast power and the soil (pure, no three.js).
// Used by WorldFX.explode; unit test: tests/unit/crater-dims.test.mjs. Design: sandbox.md 2.7.1.
//   power -> linear size s = cbrt(power) clamped to 0.7..1.26 (blast energy grows with the cube of the size)
//   r     = blastR * 0.75 * s                      (0.5..12 m; 12 = wire clamp of the 'e' radius)
//   depth = max(want, 0.22 r) * s * soilK          (0.1..3 m; 3 = wire clamp of a crater depth)
//   rim   = 0.25 + 0.1 (soilK - 1)                 (loose soil piles a higher rim)
// Soil ids match Terrain.SOIL (GRASS 0, DIRT 1, ROCK 2, SAND 3, PATH 4, RIVERBED 5, SUBSOIL 6).

const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);

/** Soil factor per Terrain.SOIL id (index). */
export const SOIL_K = Object.freeze([1.0, 1.1, 0.6, 1.25, 1.0, 0.9, 1.05]);

/** Soil factor of one cell: soil id, frozen 0..1, wet 0..1. */
export function soilFactor(soil, frozen = 0, wet = 0) {
  let k = SOIL_K[soil] ?? 1;
  if (frozen > 0.5) k *= 0.7;
  else if (wet > 0.5) k *= 1.1;
  return k;
}

/** blastR = explosion radius (m), want = requested depth (m), power = cast power (0.3..2, default 1),
 *  soilK = soilFactor at the centre. out = { r, depth, rim } (reused, returned). */
export function craterDims(blastR, want, power = 1, soilK = 1, out = { r: 0, depth: 0, rim: 0 }) {
  const p = power > 0 ? power : 1;
  const s = clamp(Math.cbrt(p), 0.7, 1.26);
  out.r = clamp((blastR > 0 ? blastR : 0) * 0.75 * s, 0.5, 12);
  out.depth = clamp(Math.max(want > 0 ? want : 0, 0.22 * out.r) * s * soilK, 0.1, 3);
  out.rim = clamp(0.25 + 0.1 * (soilK - 1), 0.1, 0.4);
  return out;
}
