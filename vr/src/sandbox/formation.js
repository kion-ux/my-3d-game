// Formation offsets for multi-unit placements (pure, no imports; unit-tested in tests/unit/sandbox-registry.test.mjs).
//
//   formationOffsets(n, kind, spacing, heading, out) -> n
//     writes n (x, z) world offsets from the placement centre into out (Float32Array or array, length >= 2 n).
//     heading = direction the group faces (atan2(dx, dz) of the facing vector, i.e. 0 = +Z).
//     cluster: Vogel (sunflower) spiral, neighbour distance ~ spacing; line: perpendicular to the heading,
//     centred; ring: radius max(2, n * spacing / 2 pi).

const GOLDEN = Math.PI * (3 - Math.sqrt(5));

export function formationOffsets(n, kind, spacing, heading, out) {
  n = Math.max(0, Math.min(n | 0, (out.length / 2) | 0));
  if (n === 1) { out[0] = 0; out[1] = 0; return 1; }
  const s = Math.max(0.1, spacing);
  if (kind === 'line') {
    // right vector of the heading: facing (sin h, cos h) -> right (cos h, -sin h)
    const rx = Math.cos(heading), rz = -Math.sin(heading);
    for (let i = 0; i < n; i++) { const k = (i - (n - 1) / 2) * s; out[2 * i] = rx * k; out[2 * i + 1] = rz * k; }
    return n;
  }
  if (kind === 'ring') {
    const R = Math.max(2, (n * s) / (2 * Math.PI));
    for (let i = 0; i < n; i++) { const a = heading + (2 * Math.PI * i) / n; out[2 * i] = Math.sin(a) * R; out[2 * i + 1] = Math.cos(a) * R; }
    return n;
  }
  // cluster
  for (let i = 0; i < n; i++) {
    const r = s * Math.sqrt(i), a = heading + i * GOLDEN;
    out[2 * i] = Math.sin(a) * r; out[2 * i + 1] = Math.cos(a) * r;
  }
  return n;
}

/** Snap an angle (radians) to a step (radians); step <= 0 returns the angle unchanged. */
export function snapAngle(a, step) { return step > 0 ? Math.round(a / step) * step : a; }
