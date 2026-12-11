// Nature blueprints: broad-leaved trees, dark layered pines, boulders and bushes.
// Collision stays simple (PvP cover, identical on every tier): a tapered trunk of 7-sided hull segments that pokes
// into the crown (overlap = support, so a cut trunk drops the crown), convex leaf masses, convex rocks. The detail is
// render-only decoration on those hulls (kit.Deco: no bodies, no draw calls) plus shader patterns (PAT ids):
//   tree   root flares + limbs forking into the crown (on the trunk segments), leaf masses on several levels with
//          gaps between them, each one covered in ragged tufts (dark core, light tips)
//   pine   branch stubs on the bare bole, tiers of drooping bough tips around every skirt (star outline)
//   bush   a tufted mound with bare twigs poking out;  boulder: rock (ROCK pattern) with pebbles and chips at its foot
import { TAU } from '../../core/math.js';
import { blob, frustum, Deco, tufts, limb, h01, kOf, PAT } from './kit.js';

const LEAF = [0x4c8a34, 0x5a9638, 0x3f7f3c, 0x6b9a36, 0x4a8c4a];
const AUTUMN = [0xc9982e, 0xb9742a, 0xd0a83a];
const BARK = [0x5a4230, 0x664a33, 0x4f3c2e];
const PINE = [0x2f5a3c, 0x2a5044, 0x356238, 0x274a3a];

/**
 * Tapered trunk as stacked convex segments: rings [[y, r], ...] from the bottom up (each segment shares its rings
 * with its neighbours: no width step). The axis leans linearly toward (lx, lz) at the top ring. No rng draws: the
 * collidable scatter must come out identical on every quality tier. decos[k] = decoration of segment k (or null).
 * The bottom segment is rooted (its foot is sunk 0.3 m into the soil): a cut trunk leaves a standing stump that the
 * falling top and crown cannot knock loose.
 */
function trunk(b, rings, lx, lz, col, n = 7, ph = 0.4, decos = null) {
  const y0 = rings[0][0], yt = rings[rings.length - 1][0];
  for (let k = 0; k + 1 < rings.length; k++) {
    const pts = [];
    for (const [y, rad] of [rings[k], rings[k + 1]]) {
      const t = (y - y0) / (yt - y0), cx = lx * t, cz = lz * t;
      for (let i = 0; i < n; i++) { const a = ph + (i * TAU) / n; pts.push(cx + Math.cos(a) * rad, y, cz + Math.sin(a) * rad); }
    }
    b.hull(pts, 'wood', col, { pattern: PAT.BARK, deco: decos ? decos[k] : null, rooted: k === 0 });
  }
}

/**
 * Root flares: `n` buttress ridges running from the bole (radius r1 at height h) out to the ground at radius r0 * reach.
 * Anchored at the foot: a low cut leaves them on the stump, clipped flush with its cut face (Convex splitDeco).
 */
function roots(D, n, r0, r1, h, reach, seed, y0 = -0.3) {
  for (let i = 0; i < n; i++) {
    const a = seed + (i * TAU) / n + (h01(seed + i * 9.1) - 0.5) * 0.7, w = 0.42 + 0.2 * h01(seed + i * 3.3);
    const ca = Math.cos(a), sa = Math.sin(a), k = reach * (0.8 + 0.5 * h01(seed + i * 5.7));
    const top = [ca * r1 * 0.92, h * (0.75 + 0.4 * h01(seed + i)), sa * r1 * 0.92];
    const tip = [ca * r0 * k, y0, sa * r0 * k];
    const L = [Math.cos(a - w) * r0 * 0.96, y0, Math.sin(a - w) * r0 * 0.96], R = [Math.cos(a + w) * r0 * 0.96, y0, Math.sin(a + w) * r0 * 0.96];
    const mid = [(top[0] + tip[0]) * 0.5, (top[1] + y0) * 0.5 - 0.08, (top[2] + tip[2]) * 0.5];
    D.group(ca * r0 * 0.9, y0 + 0.2, sa * r0 * 0.9);
    D.triOut(top, L, tip, mid, 1, 0.9, 0.82).triOut(top, tip, R, mid, 1, 0.82, 0.9);
  }
  return D.end();
}

/**
 * Pull leaf mass m toward the mass p it grows from until the two ellipsoids overlap deeply along their centre line
 * (the jittered hulls then always share a real contact patch: the support graph needs it).
 */
function seat(m, p) {
  const dx = m.x - p.x, dy = m.y - p.y, dz = m.z - p.z, d = Math.hypot(dx, dy, dz) || 1e-6;
  const ux = dx / d, uy = dy / d, uz = dz / d;
  const er = (e) => 1 / Math.sqrt((ux / e.rx) ** 2 + (uy / e.ry) ** 2 + (uz / e.rz) ** 2);
  const dmax = 0.62 * (er(p) + er(m)) - 0.12;
  if (d > dmax) { m.x = p.x + ux * dmax; m.y = p.y + uy * dmax; m.z = p.z + uz * dmax; }
  return m;
}

/** Broad-leaved tree. o: { scale, autumn } */
export function buildTree(b, o) {
  const r = b.rng, L = b.detail, s = o.scale ?? r.range(0.85, 1.25);
  const isAutumn = o.autumn ?? r() < 0.14;
  const leaf = isAutumn ? r.pick(AUTUMN) : r.pick(LEAF), bark = r.pick(BARK);
  const th = r.range(2.5, 3.4) * s;
  const la = s * 41.3, lean = 0.07 * s, col = b.col(bark, 0.08).clone();
  const lx = Math.cos(la) * lean, lz = Math.sin(la) * lean;
  const R = r.range(1.7, 2.2) * s, seed = s * 91.7 + th;
  // ---- crown plan (collidable leaf masses, 3 / 4 / 6 per tier): a core on the trunk top, a cap, side masses on
  // different levels and a low outer mass hanging from one of them; every mass overlaps the one it grows from (support)
  const nSide = [2, 2, 3][L], masses = [];
  masses.push({ x: lx, y: th + R * 0.42, z: lz, rx: R * 0.78, ry: R * 0.6, rz: R * 0.78, lvl: 0.5 });
  const a0 = r() * TAU;
  if (L > 0) masses.push(seat({ x: lx + Math.cos(a0 + 1.4) * R * 0.3, y: th + R * r.range(1.0, 1.14), z: lz + Math.sin(a0 + 1.4) * R * 0.3, rx: R * 0.62, ry: R * 0.46, rz: R * 0.62, lvl: 1, a: a0 + 1.4, limb: true }, masses[0]));
  for (let i = 0; i < nSide; i++) {
    const a = a0 + (i / nSide) * TAU + r.range(-0.4, 0.4), d = R * r.range(0.86, 1.08), rr = R * r.range(0.58, 0.76);
    const y = th + R * (i % 2 ? r.range(0.5, 0.76) : r.range(0.06, 0.28));
    masses.push(seat({ x: lx + Math.cos(a) * d, y, z: lz + Math.sin(a) * d, rx: rr, ry: rr * r.range(0.64, 0.8), rz: rr * r.range(0.85, 1), lvl: i % 2 ? 0.6 : 0.3, a, limb: true }, masses[0]));
  }
  if (L > 1) {
    const m = masses[2], a = m.a + r.range(-0.5, 0.5), rr = R * r.range(0.4, 0.5);
    masses.push(seat({ x: m.x + Math.cos(a) * m.rx * 0.8, y: m.y - m.ry * 0.75, z: m.z + Math.sin(a) * m.rx * 0.8, rx: rr, ry: rr * 0.74, rz: rr, lvl: 0 }, m));
  }
  // ---- trunk: one tapered hull (two on the high tier) carrying the root flares and the limbs that fork into the crown
  b.tag('trunk');
  const top = [th + 0.05, 0.15 * s];
  const rings = L < 2 ? [[-0.3, 0.29 * s], top] : [[-0.3, 0.33 * s], [0.9 * s, 0.215 * s], top];
  const decos = rings.slice(1).map(() => new Deco());
  roots(decos[0], L === 0 ? 4 : 5, rings[0][1], rings[0][1] * 0.86, 0.6 * s, 1.8, seed);
  const DL = decos[decos.length - 1];
  const fy = th * 0.76, ft = (fy + 0.3) / (th + 0.35), fork = [lx * ft, fy, lz * ft];
  for (const m of masses) {
    if (!m.limb || DL.room(24) < 12) continue;
    // a limb in two bends from the fork into the heart of its leaf mass
    const end = [m.x - Math.cos(m.a) * m.rx * 0.2, m.y - m.ry * 0.25, m.z - Math.sin(m.a) * m.rx * 0.2];
    const k = 0.45, sag = 0.22 * s;
    const mid = [fork[0] + (end[0] - fork[0]) * k, fork[1] + (end[1] - fork[1]) * k + sag, fork[2] + (end[2] - fork[2]) * k];
    DL.group(fork[0], fork[1], fork[2]);
    limb(DL, [fork[0], fork[1] - 0.25 * s, fork[2]], mid, 0.105 * s, 0.075 * s, 3, 0.95, 0.9, m.a);
    limb(DL, mid, end, 0.075 * s, 0.03 * s, 3, 0.9, 0.85, m.a + 0.5);
  }
  DL.end();
  trunk(b, rings, lx, lz, col, 7, 0.4, decos);
  // ---- leaf masses: sunlit (lighter) at the top, deeper below; each one covered in tufts
  b.tag('leaves');
  masses.forEach((m, i) => {
    const pts = blob(r, m.x, m.y, m.z, m.rx, m.ry, m.rz, i === 0 ? 10 : 13, 0.24);
    // the core mass sits like a socket over the trunk top (a flat face contact: the crown's support)
    if (i === 0) for (let k = 0; k < 4; k++) pts.push(lx + Math.cos((k * TAU) / 4) * 0.3 * s, th - 0.3 * s, lz + Math.sin((k * TAU) / 4) * 0.3 * s);
    const c = b.col(leaf, 0.07, 0.02);
    c.multiplyScalar(0.84 + 0.26 * m.lvl);
    // shaded as one soft crown (normals lean away from the crown's heart): light top, dark underside, no hard facets
    b.hull(pts, 'leaves', c, { deco: (sh, D) => tufts(D, sh, { seed: seed + i * 17.3, out: 0.4, droop: 0.36, round: 0.72, rc: [lx - sh.ox, th + R * 0.35 - sh.oy, lz - sh.oz] }) });
  });
}

/** Dark pine: bare bole with branch stubs, tiers of drooping boughs. o: { scale } */
export function buildPine(b, o) {
  const r = b.rng, L = b.detail, s = o.scale ?? r.range(0.85, 1.3);
  const nT = [2, 3, 4][L], H = (3.0 + nT * 1.35) * s, bare = 1.3 * s, hex = r.pick(PINE), seed = s * 63.1;
  b.tag('trunk');
  const top = [H * 0.84, 0.075 * s], col = b.col(0x4a3728, 0.08).clone();
  const rings = L < 2 ? [[-0.3, 0.21 * s], top] : [[-0.3, 0.26 * s], [0.45 * s, 0.17 * s], top];
  const decos = rings.slice(1).map(() => new Deco());
  roots(decos[0], 4, rings[0][1], rings[0][1] * 0.86, 0.45 * s, 1.7, seed);
  // snapped-off branch stubs on the bare bole
  const DS = decos[decos.length - 1];
  for (let i = 0; i < (L === 0 ? 2 : 4); i++) {
    const a = seed + i * 2.4, y = (0.55 + 0.2 * i + 0.1 * h01(seed + i)) * s, rad = 0.16 * s, len = (0.22 + 0.2 * h01(seed + i * 3)) * s;
    const p0 = [Math.cos(a) * rad * 0.6, y, Math.sin(a) * rad * 0.6], p1 = [Math.cos(a) * (rad + len), y + len * 0.35, Math.sin(a) * (rad + len)];
    DS.group(p0[0], p0[1], p0[2]);
    limb(DS, p0, p1, 0.04 * s, 0, 3, 0.9, 0.75, a);
  }
  DS.end();
  trunk(b, rings, 0, 0, col, 7, s * 5.1, decos);
  b.tag('needles');
  for (let k = 0; k < nT; k++) {
    const f = k / nT, last = k === nT - 1;
    const y0 = bare + (H - bare) * f * 0.92, y1 = last ? H : bare + (H - bare) * Math.min(1, (k + 1.45) / nT);
    const r0 = (2.0 - 1.25 * f) * s * (0.9 + 0.2 * r()), ph = r() * TAU, yw = y0 + 0.3 * s, rt = last ? 0 : r0 * 0.32;
    const pts = frustum(0, 0, y0, yw, r0 * 0.78, r0, 6, ph);
    if (last) pts.push(0, y1, 0); else frustum(0, 0, y1, y1, rt, 0.001, 6, ph, pts);
    // bough tips: a star of drooping teeth around the skirt's rim
    const D = new Deco(), nB = L === 0 ? 8 : 10, ts = seed + k * 11.3;
    for (let j = 0; j < nB; j++) {
      const a = ph + ((j + 0.5 * (k & 1)) * TAU) / nB + (h01(ts + j) - 0.5) * 0.25, hw = (Math.PI / nB) * 1.05;
      const ca = Math.cos(a), sa = Math.sin(a), ext = r0 * (1.2 + 0.16 * h01(ts + j * 3.7)), drop = (0.22 + 0.16 * h01(ts + j * 5.1)) * s;
      const u = 0.4, rs = r0 + (rt - r0) * u + 0.03, ys = yw + (y1 - yw) * u + 0.03;
      const S = [ca * rs, ys, sa * rs], T = [ca * ext, yw - drop, sa * ext];
      const Lp = [Math.cos(a - hw) * r0 * 0.9, yw, Math.sin(a - hw) * r0 * 0.9], Rp = [Math.cos(a + hw) * r0 * 0.9, yw, Math.sin(a + hw) * r0 * 0.9];
      const B = [ca * r0 * 0.7, y0 - 0.02, sa * r0 * 0.7];
      const mid = [(S[0] + T[0] + B[0]) / 3, (S[1] + T[1] + B[1]) / 3, (S[2] + T[2] + B[2]) / 3];
      D.group(ca * r0 * 0.85, yw, sa * r0 * 0.85);
      D.triOut(S, Lp, T, mid, 0.85, 0.82, 1.22).triOut(S, T, Rp, mid, 0.85, 1.22, 0.82);
      D.triOut(B, T, Lp, mid, 0.55, 0.9, 0.62).triOut(B, Rp, T, mid, 0.55, 0.62, 0.9);
    }
    D.rounded(0.35, 0, y0 - 0.4 * s, 0);
    b.hull(pts, 'leaves', b.col(hex, 0.1, 0.02), { pattern: PAT.NEEDLES, deco: D });
  }
}

/** One to three half-buried boulders. o: { scale, count } */
export function buildBoulder(b, o) {
  const r = b.rng, s = o.scale ?? 1, n = o.count ?? (r() < 0.4 ? 2 : 1);
  let prev = 0;
  for (let i = 0; i < n; i++) {
    const rx = (i === 0 ? r.range(0.8, 1.5) : r.range(0.4, 0.75)) * s, ry = rx * r.range(0.55, 0.8), rz = rx * r.range(0.7, 1.0);
    const a = r() * TAU, d = i === 0 ? 0 : prev + rx * 0.9, x = Math.cos(a) * d, z = Math.sin(a) * d;
    const f = b.frame(x, b.groundY(x, z), z, r() * TAU);
    f.tag('boulder');
    const col = f.mix(0x8d8a82, 0x6f7b55, r() < 0.4 ? 0.3 : 0, 0.1);
    // a few pebbles and chips at its foot, each anchored on the rock's lowest vertex in its direction (a pebble stays
    // with the half of a cut rock that keeps that foot)
    const sd = rx * 71.3 + i * 5.1, np = i === 0 ? 4 : 2;
    const pebbles = (sh, D) => {
      const P = sh.pts, gy = -sh.oy;                           // ground level in the shape's frame
      for (let k = 0; k < np; k++) {
        const a = sd + k * 2.1 + h01(sd + k) * 0.8, ca = Math.cos(a), sa = Math.sin(a);
        let best = -1, bs = -Infinity;                         // foot vertex: far out in direction a, low down
        for (let v = 0; v < sh.n; v++) { const sc = P[v * 3] * ca + P[v * 3 + 2] * sa - 2.5 * (P[v * 3 + 1] - gy); if (sc > bs) { bs = sc; best = v; } }
        const fx = P[best * 3], fz = P[best * 3 + 2], fl = Math.hypot(fx, fz) || 1;
        const pr = (0.06 + 0.07 * h01(sd + k * 3.9)) * Math.min(1, rx), off = pr * (1.1 + 0.8 * h01(sd + k * 7.3));
        const cx = fx + (fx / fl) * off, cz = fz + (fz / fl) * off, ph = h01(sd + k * 9.7) * TAU;
        const base = [0, 1, 2].map((j) => [cx + Math.cos(ph + (j * TAU) / 3) * pr, gy - 0.03, cz + Math.sin(ph + (j * TAU) / 3) * pr]);
        const tip = [cx + pr * 0.15, gy + pr * 0.75, cz - pr * 0.1], kk = 0.82 + 0.3 * h01(sd + k * 1.7);
        D.group(fx * 0.9, P[best * 3 + 1], fz * 0.9);
        for (let j = 0; j < 3; j++) D.triOut(base[j], base[(j + 1) % 3], tip, [cx, gy - 0.2, cz], kk * 0.85, kk * 0.85, kk);
      }
    };
    f.hull(blob(r, 0, ry * 0.45, 0, rx, ry, rz, 14, 0.22, 0.55), 'stone', col, { pattern: PAT.ROCK, deco: pebbles });
    if (i === 0) prev = rx;
  }
}

/** Low bush. o: { scale } */
export function buildBush(b, o) {
  const r = b.rng, s = o.scale ?? r.range(0.7, 1.1);
  b.tag('bush');
  const col = b.col(r.pick(LEAF), 0.1, 0.03);
  const pts = blob(r, 0, 0.45 * s, 0, 0.9 * s, 0.6 * s, 0.8 * s, 12, 0.2, 0.7);
  const sd = s * 37.7, tk = kOf(col, 0x4b3a2b);
  b.hull(pts, 'leaves', col, {
    deco: (sh, D) => {
      tufts(D, sh, { seed: sd, out: 0.44, droop: 0.28, round: 0.66, rc: [-sh.ox, 0.05 * s - sh.oy, -sh.oz] });
      // bare twigs poking out of the foliage (dark: colour factor on the leaf colour)
      for (let k = 0; k < 3 && D.room(0) >= 3; k++) {
        const a = sd + k * 2.3 + h01(sd + k) * 0.9, ca = Math.cos(a), sa = Math.sin(a), up = 0.5 + 0.3 * h01(sd + k * 4.1);
        D.group(ca * 0.3 * s - sh.ox, 0.4 * s - sh.oy, sa * 0.3 * s - sh.oz);
        limb(D, [ca * 0.3 * s - sh.ox, 0.4 * s - sh.oy, sa * 0.3 * s - sh.oz], [ca * 0.98 * s - sh.ox, (0.4 + up) * s - sh.oy, sa * 0.86 * s - sh.oz], 0.022 * s, 0, 3, tk, [tk[0] * 1.3, tk[1] * 1.3, tk[2] * 1.3], a);
      }
    },
  });
}
