// Flexible bodies, PURE part (no three.js, unit tested in Node: tests/unit/flex.test.mjs).
// A node chain (rope / chain / whip thong / tether) integrated with time-corrected Verlet on fixed-size sub-steps
// and projected position constraints (PBD). Used by the chain / tether archetypes in flex.js and by FlexView
// (remote peers). Design: weapons.md W5 / 2.2 "chain".
//
//   const st = createFlex({ nodes: 16, length: 3.2, mass: { root: 0.15, tip: 0.02, last: 0.005, end: 0 },
//                           stiffness: 0.9, damping: 0.3, iters: 6, bend: 0, rigid: [[i, j, len]], radius: 0.02,
//                           rope: true, elastic: 0, sub: 1 / 144, gravity: 9.81, vmax: 60 });
//     mass: number | number[] (per node) | { root, tip (linear taper), last (overrides the last node: a whip's cracker),
//           end (extra mass on the last node: a weight, an anchor) };  damping: velocity loss rate in 1/s;
//     elastic 0..1: share of the kinetic energy lost in the (inelastic) projection that is given back to the moving nodes
//           (whips 1: the fold running down the tapered thong speeds the tip up -> crack; chains 0-0.3)
//   flexReset(st, ax, ay, az, dx, dy, dz)        lay the chain straight from the anchor along (dx, dy, dz)
//   flexStep(st, ax, ay, az, dt, env)            node 0 follows the anchor (interpolated over the sub-steps)
//   flexPin(st, i, x, y, z) / flexUnpin(st, i)   pin any node (wraps, tether ends); flexKick(st, i, vx, vy, vz)
//   flexSetLength(st, L)                         reel: scales every rest length (total length L)
//   flexTipSpeed(st) / flexNodeVel(st, i, out3)  m/s     flexStretch(st) max segment length / rest (tension)
//   flexEnergy(st, g)                            kinetic + potential (J) of the free nodes (tests)
//   createFlexEnv(maxBoxes = 8, maxCaps = 8)     collision input: env.ground (number | (x, z) => y | null),
//     env.boxes Float64Array(10 / box: cx cy cz hx hy hz qx qy qz qw) + env.nBoxes,
//     env.caps Float64Array(7 / capsule: ax ay az bx by bz r) + env.nCaps, env.friction 0..1
//   After a step: st.touch[i] = -1 | capsule index the segment i..i+1 touched (wrap detection),
//   st.boxTouch[i] = -1 | box index node i touched, st.ground[i] = 1 when node i lies on the ground.
//
// Rules: no allocation in flexStep; node speed clamped (vmax 60 m/s); sub-step <= 1/144 s; a frame longer than 1/15 s
// is simulated as 1/15 s (a hitch never explodes the chain). Rope constraints act only when stretched (a chain folds
// freely); `rigid` links hold their length both ways (three-section staff); `bend` 0..1 resists folding (i, i+2).

const SUB = 1 / 144, MAX_DT = 1 / 15, MAX_SUB = 48;

/** @returns flex state (plain object of typed arrays). */
export function createFlex(o = {}) {
  const n = Math.max(2, o.nodes | 0 || 16);
  const len = o.length ?? (o.seg ? o.seg * (n - 1) : 2);
  const st = {
    n, length: len, scale: 1,
    pos: new Float64Array(n * 3), prev: new Float64Array(n * 3), pin: new Float64Array(n * 3),
    inv: new Float64Array(n), mass: new Float64Array(n), pinned: new Uint8Array(n),
    rest: new Float64Array(n - 1), restBase: new Float64Array(n - 1), cum: new Float64Array(n),
    touch: new Int8Array(n), boxTouch: new Int8Array(n), ground: new Uint8Array(n),
    stiffness: o.stiffness ?? 0.9, damping: o.damping ?? 0.3, iters: Math.max(1, o.iters ?? 6), bend: o.bend ?? 0,
    radius: o.radius ?? 0.02, rope: o.rope !== false, gravity: o.gravity ?? 9.81, vmax: o.vmax ?? 60,
    rigid: null, nRigid: 0,
    sub: o.sub ?? SUB, elastic: o.elastic ?? 0, boost: o.boost ?? 1.5,
    ax: 0, ay: 0, az: 0, has: false, h: SUB, hPrev: SUB, time: 0, steps: 0, tipSpeed: 0, stretch: 1,
  };
  // segment rest lengths (uniform unless o.segs is given)
  const segs = o.segs;
  let total = 0;
  for (let i = 0; i < n - 1; i++) { const r = segs ? segs[i] : len / (n - 1); st.restBase[i] = r; total += r; }
  st.length = total;
  for (let i = 0; i < n - 1; i++) st.rest[i] = st.restBase[i];
  cumulate(st);
  // masses
  const m = o.mass;
  for (let i = 0; i < n; i++) {
    let mi;
    if (Array.isArray(m) || ArrayBuffer.isView(m)) mi = m[Math.min(i, m.length - 1)];
    else if (m && typeof m === 'object') { const t = i / (n - 1); mi = (m.root ?? 0.1) + ((m.tip ?? m.root ?? 0.1) - (m.root ?? 0.1)) * t; if (i === n - 1) { if (m.last !== undefined) mi = m.last; mi += m.end ?? 0; } }
    else mi = typeof m === 'number' ? m : 0.1;
    st.mass[i] = Math.max(1e-4, mi);
    st.inv[i] = 1 / st.mass[i];
  }
  st.pinned[0] = 1;
  if (o.rigid && o.rigid.length) {
    st.rigid = new Float64Array(o.rigid.length * 3); st.nRigid = o.rigid.length;
    for (let k = 0; k < o.rigid.length; k++) { const r = o.rigid[k]; st.rigid[k * 3] = r[0]; st.rigid[k * 3 + 1] = r[1]; st.rigid[k * 3 + 2] = r[2]; }
  }
  st.touch.fill(-1); st.boxTouch.fill(-1);
  return st;
}

/** Collision input (reused every frame by the caller). */
export function createFlexEnv(maxBoxes = 8, maxCaps = 8) {
  return { ground: null, boxes: new Float64Array(maxBoxes * 10), nBoxes: 0, maxBoxes, caps: new Float64Array(maxCaps * 7), nCaps: 0, maxCaps, friction: 0.5 };
}

/** Lay the chain straight from (ax, ay, az) along direction (dx, dy, dz) (normalised here), at rest. */
export function flexReset(st, ax, ay, az, dx = 0, dy = -1, dz = 0) {
  const l = Math.hypot(dx, dy, dz) || 1; dx /= l; dy /= l; dz /= l;
  let s = 0;
  for (let i = 0; i < st.n; i++) {
    if (i > 0) s += st.rest[i - 1];
    const k = i * 3;
    st.pos[k] = st.prev[k] = ax + dx * s; st.pos[k + 1] = st.prev[k + 1] = ay + dy * s; st.pos[k + 2] = st.prev[k + 2] = az + dz * s;
  }
  st.ax = ax; st.ay = ay; st.az = az; st.has = true; st.h = st.hPrev = SUB; st.tipSpeed = 0; st.stretch = 1;
  st.touch.fill(-1); st.boxTouch.fill(-1); st.ground.fill(0);
}

export function flexPin(st, i, x, y, z) { const k = i * 3; st.pinned[i] = 1; st.pin[k] = x; st.pin[k + 1] = y; st.pin[k + 2] = z; }
export function flexUnpin(st, i) { if (i > 0) st.pinned[i] = 0; }
/** Add a velocity (m/s) to node i. */
export function flexKick(st, i, vx, vy, vz) { const k = i * 3, h = st.h; st.prev[k] -= vx * h; st.prev[k + 1] -= vy * h; st.prev[k + 2] -= vz * h; }
/** Reel: total length L (every rest length scaled). */
export function flexSetLength(st, L) {
  let base = 0; for (let i = 0; i < st.n - 1; i++) base += st.restBase[i];
  st.scale = Math.max(1e-3, L / base);
  for (let i = 0; i < st.n - 1; i++) st.rest[i] = st.restBase[i] * st.scale;
  st.length = L;
  cumulate(st);
}
function cumulate(st) { let c = 0; st.cum[0] = 0; for (let i = 1; i < st.n; i++) { c += st.rest[i - 1]; st.cum[i] = c; } }
export function flexNodeVel(st, i, out) {
  const k = i * 3, h = st.h || SUB;
  out[0] = (st.pos[k] - st.prev[k]) / h; out[1] = (st.pos[k + 1] - st.prev[k + 1]) / h; out[2] = (st.pos[k + 2] - st.prev[k + 2]) / h;
  return out;
}
export function flexTipSpeed(st) { return st.tipSpeed; }
export function flexStretch(st) { return st.stretch; }
export function flexEnergy(st, g = st.gravity) {
  let e = 0; const h = st.h || SUB;
  for (let i = 0; i < st.n; i++) {
    if (st.pinned[i]) continue;
    const k = i * 3, vx = (st.pos[k] - st.prev[k]) / h, vy = (st.pos[k + 1] - st.prev[k + 1]) / h, vz = (st.pos[k + 2] - st.prev[k + 2]) / h;
    e += st.mass[i] * (0.5 * (vx * vx + vy * vy + vz * vz) + g * st.pos[k + 1]);
  }
  return e;
}

/**
 * Advance dt seconds. Node 0 moves linearly from the last anchor to (ax, ay, az) over the sub-steps; other pinned nodes
 * sit on their pin targets. env (createFlexEnv) may be null. Returns the number of sub-steps run.
 */
export function flexStep(st, ax, ay, az, dt, env = null) {
  if (!st.has) flexReset(st, ax, ay, az);
  if (!(dt > 0)) return 0;
  if (dt > MAX_DT) dt = MAX_DT;
  const N = Math.min(MAX_SUB, Math.max(1, Math.ceil(dt / st.sub - 1e-6)));
  const h = dt / N;
  const x0 = st.ax, y0 = st.ay, z0 = st.az;
  for (let s = 1; s <= N; s++) {
    const f = s / N;
    substep(st, x0 + (ax - x0) * f, y0 + (ay - y0) * f, z0 + (az - z0) * f, h, env);
  }
  st.ax = ax; st.ay = ay; st.az = az; st.time += dt; st.steps += N;
  // tip speed + tension
  const n = st.n, k = (n - 1) * 3, P = st.pos, Q = st.prev;
  st.tipSpeed = Math.hypot(P[k] - Q[k], P[k + 1] - Q[k + 1], P[k + 2] - Q[k + 2]) / h;
  let mx = 0;
  for (let i = 0; i < n - 1; i++) {
    const a = i * 3, b = a + 3, d = Math.hypot(P[b] - P[a], P[b + 1] - P[a + 1], P[b + 2] - P[a + 2]) / st.rest[i];
    if (d > mx) mx = d;
  }
  st.stretch = mx;
  return N;
}

function substep(st, ax, ay, az, h, env) {
  const n = st.n, P = st.pos, Q = st.prev, inv = st.inv, pinned = st.pinned, PIN = st.pin;
  const ratio = h / (st.h || h);
  st.hPrev = st.h; st.h = h;
  const keep = Math.exp(-st.damping * h);                               // damping: velocity loss rate (1/s)
  const gdd = -st.gravity * h * h, vmaxH = st.vmax * h;
  let ke0 = 0, my0 = 0;
  // integrate
  for (let i = 0; i < n; i++) {
    const k = i * 3;
    if (pinned[i]) {
      const x = i === 0 ? ax : PIN[k], y = i === 0 ? ay : PIN[k + 1], z = i === 0 ? az : PIN[k + 2];
      Q[k] = P[k]; Q[k + 1] = P[k + 1]; Q[k + 2] = P[k + 2];
      P[k] = x; P[k + 1] = y; P[k + 2] = z;
      continue;
    }
    let vx = (P[k] - Q[k]) * ratio * keep, vy = (P[k + 1] - Q[k + 1]) * ratio * keep, vz = (P[k + 2] - Q[k + 2]) * ratio * keep;
    const v = Math.hypot(vx, vy, vz);
    if (v > vmaxH) { const c = vmaxH / v; vx *= c; vy *= c; vz *= c; }
    if (!(v === v)) { vx = vy = vz = 0; }                                   // NaN guard
    const m = st.mass[i], wy = vy + gdd;
    ke0 += m * (vx * vx + wy * wy + vz * vz);
    Q[k] = P[k]; Q[k + 1] = P[k + 1]; Q[k + 2] = P[k + 2];
    P[k] += vx; P[k + 1] += wy; P[k + 2] += vz;
    my0 += m * P[k + 1];
  }
  // constraints
  const kst = st.stiffness, rope = st.rope, rest = st.rest, bend = st.bend;
  for (let it = 0; it < st.iters; it++) {
    for (let i = 0; i < n - 1; i++) {
      const a = i * 3, b = a + 3;
      const wa = pinned[i] ? 0 : inv[i], wb = pinned[i + 1] ? 0 : inv[i + 1], w = wa + wb;
      if (w <= 0) continue;
      const dx = P[b] - P[a], dy = P[b + 1] - P[a + 1], dz = P[b + 2] - P[a + 2];
      const d = Math.sqrt(dx * dx + dy * dy + dz * dz);
      const r = rest[i];
      if (d < 1e-9 || (rope && d <= r)) continue;
      const c = kst * (d - r) / (d * w);
      P[a] += dx * c * wa; P[a + 1] += dy * c * wa; P[a + 2] += dz * c * wa;
      P[b] -= dx * c * wb; P[b + 1] -= dy * c * wb; P[b + 2] -= dz * c * wb;
    }
    if (bend > 0) {
      for (let i = 0; i < n - 2; i++) {
        const a = i * 3, b = a + 6;
        const wa = pinned[i] ? 0 : inv[i], wb = pinned[i + 2] ? 0 : inv[i + 2], w = wa + wb;
        if (w <= 0) continue;
        const dx = P[b] - P[a], dy = P[b + 1] - P[a + 1], dz = P[b + 2] - P[a + 2];
        const d = Math.sqrt(dx * dx + dy * dy + dz * dz), r = rest[i] + rest[i + 1];
        if (d < 1e-9 || d >= r) continue;
        const c = bend * 0.5 * (d - r) / (d * w);
        P[a] += dx * c * wa; P[a + 1] += dy * c * wa; P[a + 2] += dz * c * wa;
        P[b] -= dx * c * wb; P[b + 1] -= dy * c * wb; P[b + 2] -= dz * c * wb;
      }
    }
    if (st.nRigid) {
      const R = st.rigid;
      for (let q = 0; q < st.nRigid; q++) {
        const i = R[q * 3], j = R[q * 3 + 1], r = R[q * 3 + 2] * st.scale, a = i * 3, b = j * 3;
        const wa = pinned[i] ? 0 : inv[i], wb = pinned[j] ? 0 : inv[j], w = wa + wb;
        if (w <= 0) continue;
        const dx = P[b] - P[a], dy = P[b + 1] - P[a + 1], dz = P[b + 2] - P[a + 2];
        const d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d < 1e-9) continue;
        const c = (d - r) / (d * w);
        P[a] += dx * c * wa; P[a + 1] += dy * c * wa; P[a + 2] += dz * c * wa;
        P[b] -= dx * c * wb; P[b + 1] -= dy * c * wb; P[b + 2] -= dz * c * wb;
      }
    }
    // long-range attachment: no node farther from the anchor than its arc length (inextensible with few iterations)
    if (pinned[0]) {
      const x0 = P[0], y0 = P[1], z0 = P[2], cum = st.cum;
      for (let i = 2; i < n; i++) {
        if (pinned[i]) continue;
        const k = i * 3, dx = P[k] - x0, dy = P[k + 1] - y0, dz = P[k + 2] - z0, L = cum[i];
        const d2 = dx * dx + dy * dy + dz * dz;
        if (d2 <= L * L) continue;
        const f = L / Math.sqrt(d2);
        P[k] = x0 + dx * f; P[k + 1] = y0 + dy * f; P[k + 2] = z0 + dz * f;
      }
    }
  }
  // elastic rope: give back a fraction of the kinetic energy the (inelastic) projection removed, to the nodes that still
  // move (a fold running down a tapered whip speeds the free end up instead of eating its energy). Never more than the
  // energy before the projection, so the total never grows.
  // Energy bookkeeping in m*|dx|^2 units (= 2 h^2 J): the projection's loss is ke0 - ke1 minus the potential energy it
  // added (lifting nodes), so lifting a pendulum bob back onto its circle is not mistaken for a loss.
  if (st.elastic > 0 && ke0 > 1e-14) {
    let ke1 = 0, my1 = 0;
    for (let i = 0; i < n; i++) {
      if (pinned[i]) continue;
      const k = i * 3, vx = P[k] - Q[k], vy = P[k + 1] - Q[k + 1], vz = P[k + 2] - Q[k + 2];
      ke1 += st.mass[i] * (vx * vx + vy * vy + vz * vz);
      my1 += st.mass[i] * P[k + 1];
    }
    const lost = ke0 - ke1 - 2 * h * h * st.gravity * (my1 - my0);
    if (ke1 > ke0 * 0.05 && lost > 0) {
      const sc = Math.min(st.boost, Math.sqrt((ke1 + lost * st.elastic) / ke1));
      for (let i = 0; i < n; i++) {
        if (pinned[i]) continue;
        const k = i * 3;
        Q[k] = P[k] - (P[k] - Q[k]) * sc; Q[k + 1] = P[k + 1] - (P[k + 1] - Q[k + 1]) * sc; Q[k + 2] = P[k + 2] - (P[k + 2] - Q[k + 2]) * sc;
      }
    }
  }
  // speed clamp after the projection too (a hard yank never launches a node faster than vmax)
  for (let i = 0; i < n; i++) {
    if (pinned[i]) continue;
    const k = i * 3, vx = P[k] - Q[k], vy = P[k + 1] - Q[k + 1], vz = P[k + 2] - Q[k + 2];
    const v2 = vx * vx + vy * vy + vz * vz;
    if (v2 > vmaxH * vmaxH) { const c = vmaxH / Math.sqrt(v2); Q[k] = P[k] - vx * c; Q[k + 1] = P[k + 1] - vy * c; Q[k + 2] = P[k + 2] - vz * c; }
  }
  if (env) collide(st, env);
  else { st.touch.fill(-1); st.boxTouch.fill(-1); st.ground.fill(0); }
}

const _q = new Float64Array(3);
function collide(st, env) {
  const n = st.n, P = st.pos, Q = st.prev, inv = st.inv, pinned = st.pinned, rad = st.radius, fr = env.friction ?? 0.5;
  st.touch.fill(-1); st.boxTouch.fill(-1); st.ground.fill(0);
  // chain bounds (broad phase)
  let x0 = Infinity, y0 = Infinity, z0 = Infinity, x1 = -Infinity, y1 = -Infinity, z1 = -Infinity;
  for (let i = 0; i < n; i++) {
    const k = i * 3, x = P[k], y = P[k + 1], z = P[k + 2];
    if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; if (z < z0) z0 = z; if (z > z1) z1 = z;
  }
  // capsules: segment vs capsule axis
  const C = env.caps;
  for (let c = 0; c < env.nCaps; c++) {
    const o = c * 7, Ax = C[o], Ay = C[o + 1], Az = C[o + 2], Bx = C[o + 3], By = C[o + 4], Bz = C[o + 5], R = C[o + 6] + rad;
    if (Math.min(Ax, Bx) - R > x1 || Math.max(Ax, Bx) + R < x0 || Math.min(Ay, By) - R > y1 || Math.max(Ay, By) + R < y0 || Math.min(Az, Bz) - R > z1 || Math.max(Az, Bz) + R < z0) continue;
    for (let i = 0; i < n - 1; i++) {
      const a = i * 3, b = a + 3;
      const wa = pinned[i] ? 0 : inv[i], wb = pinned[i + 1] ? 0 : inv[i + 1];
      if (wa + wb <= 0) continue;
      const d = segSeg(P[a], P[a + 1], P[a + 2], P[b], P[b + 1], P[b + 2], Ax, Ay, Az, Bx, By, Bz);
      if (d >= R) continue;
      const s = _ss;
      let nx = _cx, ny = _cy, nz = _cz;                       // from axis point to segment point
      if (d > 1e-6) { nx /= d; ny /= d; nz /= d; } else { nx = 0; ny = 1; nz = 0; }
      const pen = R - d, ca = (1 - s) * wa, cb = s * wb, den = (1 - s) * ca + s * cb;
      if (den <= 1e-12) continue;
      const lam = pen / den;
      P[a] += nx * lam * ca; P[a + 1] += ny * lam * ca; P[a + 2] += nz * lam * ca;
      P[b] += nx * lam * cb; P[b + 1] += ny * lam * cb; P[b + 2] += nz * lam * cb;
      st.touch[i] = c;
      // friction: damp the tangential motion of the touching nodes
      if (fr > 0) { frictionNode(P, Q, a, nx, ny, nz, fr * (1 - s)); frictionNode(P, Q, b, nx, ny, nz, fr * s); }
    }
  }
  // boxes: nodes vs oriented boxes
  const B = env.boxes;
  for (let c = 0; c < env.nBoxes; c++) {
    const o = c * 10, cx = B[o], cy = B[o + 1], cz = B[o + 2], hx = B[o + 3] + rad, hy = B[o + 4] + rad, hz = B[o + 5] + rad;
    const qx = B[o + 6], qy = B[o + 7], qz = B[o + 8], qw = B[o + 9];
    const br = Math.hypot(hx, hy, hz);
    if (cx - br > x1 || cx + br < x0 || cy - br > y1 || cy + br < y0 || cz - br > z1 || cz + br < z0) continue;
    for (let i = 0; i < n; i++) {
      if (pinned[i]) continue;
      const k = i * 3;
      rot(-qx, -qy, -qz, qw, P[k] - cx, P[k + 1] - cy, P[k + 2] - cz, _q);
      const lx = _q[0], ly = _q[1], lz = _q[2];
      const px = hx - Math.abs(lx), py = hy - Math.abs(ly), pz = hz - Math.abs(lz);
      if (px <= 0 || py <= 0 || pz <= 0) continue;
      // exit through the face the node came in by (its previous position, box local); a node that was already inside
      // leaves by the shallowest face that does not point down (a crate standing on the ground never pushes a node
      // under the terrain, where the ground would push it back inside)
      rot(-qx, -qy, -qz, qw, Q[k] - cx, Q[k + 1] - cy, Q[k + 2] - cz, _q);
      const ox = Math.abs(_q[0]) - hx, oy = Math.abs(_q[1]) - hy, oz = Math.abs(_q[2]) - hz;
      let axis = -1;
      if (ox > 0 || oy > 0 || oz > 0) axis = ox >= oy && ox >= oz ? 0 : oy >= oz ? 1 : 2;
      else {
        // world up of the box's local axes: y component of R * e_axis
        const upX = 2 * (qx * qy + qw * qz), upY = 1 - 2 * (qx * qx + qz * qz), upZ = 2 * (qy * qz - qw * qx);
        let best = Infinity;
        if (px < best && (lx < 0 ? -upX : upX) > -0.7) { best = px; axis = 0; }
        if (py < best && (ly < 0 ? -upY : upY) > -0.7) { best = py; axis = 1; }
        if (pz < best && (lz < 0 ? -upZ : upZ) > -0.7) { best = pz; axis = 2; }
        if (axis < 0) axis = px <= py && px <= pz ? 0 : py <= pz ? 1 : 2;
      }
      let ex = 0, ey = 0, ez = 0;
      if (axis === 0) ex = lx < 0 ? -px : px; else if (axis === 1) ey = ly < 0 ? -py : py; else ez = lz < 0 ? -pz : pz;
      rot(qx, qy, qz, qw, ex, ey, ez, _q);
      const l = Math.hypot(_q[0], _q[1], _q[2]) || 1;
      P[k] += _q[0]; P[k + 1] += _q[1]; P[k + 2] += _q[2];
      st.boxTouch[i] = c;
      if (fr > 0) frictionNode(P, Q, k, _q[0] / l, _q[1] / l, _q[2] / l, fr);
    }
  }
  // ground
  const G = env.ground;
  if (G !== null && G !== undefined) {
    const isFn = typeof G === 'function';
    for (let i = 0; i < n; i++) {
      if (pinned[i]) continue;
      const k = i * 3;
      const gy = (isFn ? G(P[k], P[k + 2]) : G) + rad;
      if (!(P[k + 1] < gy)) continue;
      P[k + 1] = gy;
      if (Q[k + 1] < gy) Q[k + 1] = gy;                                      // no bounce
      Q[k] += (P[k] - Q[k]) * fr; Q[k + 2] += (P[k + 2] - Q[k + 2]) * fr;   // ground friction
      st.ground[i] = 1;
    }
  }
}
function frictionNode(P, Q, k, nx, ny, nz, f) {
  // remove the fraction f of the tangential velocity (prev moves toward pos along the tangent)
  const vx = P[k] - Q[k], vy = P[k + 1] - Q[k + 1], vz = P[k + 2] - Q[k + 2];
  const vn = vx * nx + vy * ny + vz * nz;
  const tx = vx - vn * nx, ty = vy - vn * ny, tz = vz - vn * nz;
  Q[k] += tx * f; Q[k + 1] += ty * f; Q[k + 2] += tz * f;
  if (vn < 0) { Q[k] += vn * nx; Q[k + 1] += vn * ny; Q[k + 2] += vn * nz; }   // no velocity into the surface
}
function rot(qx, qy, qz, qw, x, y, z, out) {
  const tx = 2 * (qy * z - qz * y), ty = 2 * (qz * x - qx * z), tz = 2 * (qx * y - qy * x);
  out[0] = x + qw * tx + (qy * tz - qz * ty); out[1] = y + qw * ty + (qz * tx - qx * tz); out[2] = z + qw * tz + (qx * ty - qy * tx);
}
// closest points between segments p0-p1 and q0-q1: returns the distance; _ss = param on p; (_cx,_cy,_cz) = p(s) - q(t)
let _ss = 0, _cx = 0, _cy = 0, _cz = 0;
function segSeg(p0x, p0y, p0z, p1x, p1y, p1z, q0x, q0y, q0z, q1x, q1y, q1z) {
  const d1x = p1x - p0x, d1y = p1y - p0y, d1z = p1z - p0z, d2x = q1x - q0x, d2y = q1y - q0y, d2z = q1z - q0z;
  const rx = p0x - q0x, ry = p0y - q0y, rz = p0z - q0z;
  const a = d1x * d1x + d1y * d1y + d1z * d1z, e = d2x * d2x + d2y * d2y + d2z * d2z, f = d2x * rx + d2y * ry + d2z * rz;
  let s, t;
  if (a <= 1e-12 && e <= 1e-12) { s = 0; t = 0; }
  else if (a <= 1e-12) { s = 0; t = cl01(f / e); }
  else {
    const c = d1x * rx + d1y * ry + d1z * rz;
    if (e <= 1e-12) { t = 0; s = cl01(-c / a); }
    else {
      const b = d1x * d2x + d1y * d2y + d1z * d2z, den = a * e - b * b;
      s = den > 1e-12 ? cl01((b * f - c * e) / den) : 0;
      t = (b * s + f) / e;
      if (t < 0) { t = 0; s = cl01(-c / a); } else if (t > 1) { t = 1; s = cl01((b - c) / a); }
    }
  }
  _ss = s;
  _cx = rx + d1x * s - d2x * t; _cy = ry + d1y * s - d2y * t; _cz = rz + d1z * s - d2z * t;
  return Math.sqrt(_cx * _cx + _cy * _cy + _cz * _cz);
}
function cl01(v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

/** Arc length of the polyline (tests, reel logic). */
export function flexPathLength(st) {
  let l = 0; const P = st.pos;
  for (let i = 0; i < st.n - 1; i++) { const a = i * 3, b = a + 3; l += Math.hypot(P[b] - P[a], P[b + 1] - P[a + 1], P[b + 2] - P[a + 2]); }
  return l;
}
