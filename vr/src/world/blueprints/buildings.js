// Building blueprints of the Ember-dusk village: timber-framed houses (and the barn), the stone watchtower,
// the windmill, the well, market stalls, the plank bridge, the hill-top ruins and a plain stone wall.
// Every function receives a Builder (local frame: origin on the ground, +Y up, +Z = front) and an options
// object; it only spawns pieces - the caller finalises the structure. All randomness comes from b.rng.
import * as THREE from 'three';
import { DEG, TAU, lerp, clamp } from '../../core/math.js';
import { prism, frustum, sector, runs, qx, qy, qz, qe, Deco, PAT, limb, h01, boxPts, kOf, fan, bar, cyl } from './kit.js';

// ------------------------------------------------------------------ shared palette (sRGB hex)
const PS = 0.24;            // timber post / plate section
const PT = 0.16;            // plaster panel thickness
const PLATE = 0.2;          // wall plate height
const PLINTH_TOP = 0.35;
const PLASTER = [0xe9dcc2, 0xefe6d4, 0xe4d2ab, 0xe8d6c0, 0xddccae];
const TIMBER = [0x4a3524, 0x3f2d20, 0x58402a, 0x4a3a2c];
const ACCENT = [0x3f7a78, 0x5d7c3a, 0x9a3b2e, 0x35527c, 0xc19333, 0x6d4c7c];
const FLOWERS = [0xd9486a, 0xe8c23a, 0xc8372f, 0xece6e2, 0x8a5fc0];
const STONE = 0x928c80, MOSS = 0x6f7a58, DARK_WOOD = 0x3d2f24;
// roof coverings: tile / shingle / reed draw their courses in the shader (moss and weathering too, continuous over
// the whole roof side); slabs are cut on whole courses so slab joints vanish among the course lines
const ROOFS = {
  tile: { mat: 'tile', hex: 0xb5573a, t: 0.1, pitch: [44, 49], oe: 0.45, og: 0.32 },
  slate: { mat: 'shingle', hex: 0x4f5b69, t: 0.09, pitch: [46, 51], oe: 0.42, og: 0.3 },
  thatch: { mat: 'reed', hex: 0xb7954a, t: 0.26, pitch: [50, 54], oe: 0.55, og: 0.4 },
  plank: { mat: 'plank', hex: 0x7b5a3c, t: 0.07, pitch: [38, 43], oe: 0.4, og: 0.3 },
};
// course height along the slope per covering material: MUST match ROW in PieceRenderer's roof shader
const ROOF_ROW = { tile: 0.24, shingle: 0.22, reed: 0.32 };
// window glass: lit panes are brighter than white = light sources (emissive, stronger at dusk / night; see PieceRenderer)
const GLASS_LIT = new THREE.Color().setRGB(2.5, 1.55, 0.6);
const GLASS_DARK = new THREE.Color(0x33475a);
const CRIMSON = 0xa32b2b, GOLD = 0xd9a93a;

// ================================================================== house
/** Fill in the random parameters that the terrain pad depends on (called before pad / build). */
export function prepHouse(o, r) {
  o.style = o.style || 'timber';
  o.w = o.w ?? r.range(5.8, 7.4);
  o.d = o.d ?? r.range(4.6, 5.4);
  o.storeys = o.storeys ?? (o.style === 'barn' ? 1 : r() < 0.3 ? 2 : 1);
  o.roof = o.roof || (o.style === 'barn' ? 'thatch' : r.pick(['tile', 'tile', 'slate', 'thatch']));
  o.jetty = o.storeys > 1 ? (o.jetty ?? 0.35) : 0;
}

/**
 * Plaster-and-timber house: stone plinth, plank floor, timber frame (posts, plates, rails, braces) with plaster
 * panels, glazed windows with shutters and flower boxes, plank door, optional jettied upper storey, gable
 * prisms, ridge beam, roof slabs lying on the gables, brick chimney on one gable end.
 * o: { w, d, storeys, roof: 'tile'|'slate'|'thatch'|'plank', style: 'timber'|'barn', jetty, plaster, timber, accent, chimney: -1|0|1, lit }
 */
export function buildHouse(b, o) {
  const r = b.rng, L = b.detail;
  const W = o.w, D = o.d, barn = o.style === 'barn';
  const roof = ROOFS[o.roof] || ROOFS.tile;
  const jetty = o.storeys > 1 ? o.jetty : 0;
  const pal = {
    plaster: o.plaster ?? (barn ? r.pick([0x7a4a34, 0x6b5038, 0x80583a]) : r.pick(PLASTER)),
    timber: o.timber ?? r.pick(TIMBER),
    accent: o.accent ?? r.pick(ACCENT),
  };
  pal.door = barn ? 0x5a4632 : (r() < 0.5 ? pal.accent : 0x6b4a30);
  const chim = barn ? 0 : (o.chimney ?? r.sign());
  const xc = W / 2 - 0.17, zc = D / 2 - 0.17;
  const H1 = barn ? 2.8 : 2.45, H2 = 2.25;
  const cfg = { pal, barn, chim, lit: o.lit ?? 0.4, shutters: !barn && r() < 0.85, flowers: !barn && L >= 1 ? r.range(0.3, 0.9) : 0 };

  // --- stone plinth (sunk 25 cm) and plank floor
  b.tag('plinth');
  const pl = [3.4, 1.6, 1.15][L];
  const pcol = () => b.mix(STONE, MOSS, r() < 0.25 ? 0.35 : 0, 0.09);
  for (const s of [1, -1]) {
    for (const [a, c] of runs(-W / 2, W / 2, pl, null, s * 0.12)) b.box((a + c) / 2, 0.05, s * zc, c - a, 0.6, 0.34, 'stone', pcol());
    for (const [a, c] of runs(-zc + 0.17, zc - 0.17, pl, null, -s * 0.12)) b.box(s * xc, 0.05, (a + c) / 2, 0.34, 0.6, c - a, 'stone', pcol());
  }
  b.tag('floor');
  const nb = L === 0 ? 2 : 4, fz = D - 0.68, fw = fz / nb;
  for (let i = 0; i < nb; i++) b.box(0, 0.15, -fz / 2 + (i + 0.5) * fw, W - 0.68, 0.1, fw, 'plank', b.col(0x8a6642, 0.08), null, PAT.BOARDS);

  // --- storeys
  const doorU = storey(b, { ...cfg, y0: PLINTH_TOP, H: H1, xc, zc, level: 0 });
  let ye = PLINTH_TOP + H1, zoff = 0, zcTop = zc;
  if (o.storeys > 1) {
    b.tag('floor2');
    const n2 = [2, 4, 5][L], fx = 2 * xc + PS, bw = fx / n2, z0 = -zc - PS / 2, z1 = zc + jetty + PS / 2;
    for (let i = 0; i < n2; i++) b.box(-fx / 2 + (i + 0.5) * bw, ye + 0.06, (z0 + z1) / 2, bw, 0.12, z1 - z0, 'wood', b.col(pal.timber, 0.1));
    zoff = jetty / 2; zcTop = zc + jetty / 2;
    storey(b.frame(0, 0, zoff), { ...cfg, y0: ye + 0.12, H: H2, xc, zc: zcTop, level: 1 });
    ye += 0.12 + H2;
  }
  if (!barn) { b.tag('step'); b.box(doorU, 0.03, D / 2 + 0.3, 1.25, 0.3, 0.6, 'stone', b.col(STONE, 0.06)); }

  // --- gables, ridge, roof, chimney (frame follows the jetty)
  const phi = (o.pitch ?? r.range(roof.pitch[0], roof.pitch[1])) * DEG;
  const og = [chim < 0 ? 0 : roof.og, chim > 0 ? 0 : roof.og];
  roofAndGables(b.frame(0, 0, zoff), { ye, xc, zc: zcTop, W, roof, phi, og, pal, barn, chim });
}

/** One storey of timber frame; returns the door's x position (front wall). */
function storey(f, c) {
  const { xc, zc, level, barn, chim } = c, r = f.rng;
  const nx = Math.max(2, Math.round((2 * xc) / 1.27)), nz = Math.max(2, Math.round((2 * zc) / 1.27));
  const mid = nx >> 1;
  const front = [], back = [];
  for (let i = 0; i < nx; i++) {
    const k = Math.abs(i - mid);
    if (barn) { front.push(level === 0 && (i === mid || i === mid - 1) ? 'door' : 'plain'); back.push('plain'); continue; }
    front.push(level === 0 && i === mid ? 'door' : k % 2 === 1 ? 'window' : 'plain');
    back.push(k % 2 === 0 && r() < 0.6 ? 'window' : 'plain');
  }
  const side = (s) => {
    const t = [];
    for (let i = 0; i < nz; i++) t.push(!barn && chim !== s && i % 2 === 1 && r() < 0.75 ? 'window' : 'plain');
    return t;
  };
  // walls: yaw, distance of the centreline from the house axis, half length, cell types, owns the corner posts
  wall(f.frame(0, 0, zc, 0), xc, nx, front, true, { ...c, braces: true, front: true });
  wall(f.frame(xc, 0, 0, Math.PI / 2), zc, nz, side(1), false, { ...c, braces: false });
  wall(f.frame(0, 0, -zc, Math.PI), xc, nx, back, true, { ...c, braces: true, shutters: false, flowers: 0, simple: true });
  wall(f.frame(-xc, 0, 0, -Math.PI / 2), zc, nz, side(-1), false, { ...c, braces: false });
  return -xc + (mid + 0.5) * ((2 * xc) / nx);
}

/** One wall in its own frame: u along +X, outward = +Z, centreline at z = 0. */
function wall(w, half, n, types, corners, c) {
  const { y0, H, pal } = c;
  const hp = H - PLATE, pitch = (2 * half) / n, cw = pitch - PS;
  w.tag('post');
  for (let i = corners ? 0 : 1; i <= (corners ? n : n - 1); i++) w.box(-half + i * pitch, y0 + hp / 2, 0, PS, hp, PS, 'wood', w.col(pal.timber, 0.1));
  w.tag('plate');
  w.box(0, y0 + hp + PLATE / 2, 0, 2 * half + (corners ? PS : -PS), PLATE, PS, 'wood', w.col(pal.timber, 0.1));
  for (let i = 0; i < n; i++) cell(w, -half + (i + 0.5) * pitch, cw, types[i], i, n, c);
}

/** One frame cell (between two posts): plain panel(s), window or door. */
function cell(w, u, cw, type, i, n, c) {
  const { y0, H, pal, barn } = c, L = w.detail, r = w.rng, hp = H - PLATE;
  const panel = (yc, h) => {
    w.tag('panel');
    w.box(u, yc, 0, cw, h, PT, barn ? 'plank' : 'plaster', barn ? w.col(pal.plaster, 0.1) : w.mix(pal.plaster, 0x9a8f78, r() < 0.16 ? 0.22 : 0, 0.04), null, barn ? PAT.BOARDS : undefined);
  };
  if (type === 'door') {
    const dh = Math.min(barn ? 2.3 : 1.98, hp - 0.2);
    w.tag('door'); w.box(u, y0 + dh / 2, 0, cw, dh, 0.07, 'plank', w.col(pal.door, 0.06), null, PAT.CRATE);
    panel(y0 + dh + (hp - dh) / 2, hp - dh);
    return;
  }
  if (type === 'window') {
    const sill = 0.9, wh = 0.95, top = sill + wh;
    if (L === 0) panel(y0 + sill / 2, sill);
    else {
      panel(y0 + (sill - 0.08) / 2, sill - 0.08);
      w.tag('sill'); w.box(u, y0 + sill - 0.04, 0.04, cw, 0.08, PS + 0.08, 'wood', w.col(pal.timber, 0.1));
    }
    panel(y0 + top + (hp - top) / 2, hp - top);
    w.tag('glass'); w.box(u, y0 + sill + wh / 2, 0, cw, wh, 0.03, 'crystal', r() < c.lit ? GLASS_LIT : GLASS_DARK);
    if (L >= 2) {                                           // mullion cross in front of the pane
      w.tag('mullion');
      w.box(u, y0 + sill + wh / 2, 0.04, 0.05, wh, 0.05, 'wood', w.col(pal.timber, 0.1));
      w.box(u, y0 + sill + wh * 0.55, 0.04, cw, 0.05, 0.05, 'wood', w.col(pal.timber, 0.1));
    }
    if (c.shutters && L >= 1) {
      w.tag('shutter');
      for (const s of [-1, 1]) w.box(u + s * (cw / 2 + PS / 2), y0 + sill + wh / 2, PS / 2 + 0.018, 0.36, wh, 0.035, 'plank', w.col(pal.accent, 0.08), null, PAT.BOARDS);
    }
    if (c.flowers && c.level === 0 && r() < c.flowers) {    // flower box hanging under the sill
      w.tag('flowerbox');
      w.box(u, y0 + sill - 0.08 - 0.08, 0.2, cw * 0.92, 0.16, 0.24, 'plank', w.col(0x6b4a30, 0.1), null, PAT.BOARDS);
      w.box(u, y0 + sill - 0.08 + 0.07, 0.265, cw * 0.84, 0.14, 0.11, 'leaves', w.col(r.pick(FLOWERS), 0.1, 0.02));
    }
    return;
  }
  if (L === 0 || barn || (c.simple && L === 1)) { panel(y0 + hp / 2, hp); return; }
  // plain cell: two panels with a mid rail, diagonal brace inlaid in the end cells
  const rail = 0.12, ph = (hp - rail) / 2;
  panel(y0 + ph / 2, ph);
  w.tag('rail'); w.box(u, y0 + ph + rail / 2, 0, cw, rail, PS, 'wood', w.col(pal.timber, 0.1));
  panel(y0 + ph + rail + ph / 2, ph);
  if (c.braces && (i === 0 || i === n - 1)) {
    const dir = i === 0 ? 1 : -1, low = c.level === 0;
    w.tag('brace');
    w.box(u, y0 + (low ? ph / 2 : ph + rail + ph / 2), PT / 2 + 0.02, Math.hypot(cw, ph) * 0.84, 0.1, 0.04, 'wood', w.col(pal.timber, 0.1), qz(dir * (low ? 1 : -1) * Math.atan2(ph, cw)));
  }
}

/** Gable prisms on both ends, ridge beam on their flat tops, roof slabs lying on the gable slopes, chimney. */
function roofAndGables(f, c) {
  const { ye, xc, zc, W, roof, phi, og, pal, barn, chim } = c, L = f.detail, r = f.rng;
  const zg = zc + PS / 2, tan = Math.tan(phi), cos = Math.cos(phi), sin = Math.sin(phi);
  const ya = ye + zg * tan, yt = ya - 0.12 * tan;           // virtual apex / flat top carrying the ridge beam
  const zw = (y) => zg - (y - ye) / tan;                    // half width of the gable at height y
  const gcol = () => (barn ? f.col(pal.plaster, 0.1) : f.col(pal.plaster, 0.04));
  const tcol = () => f.col(pal.timber, 0.1);
  for (const s of [-1, 1]) {
    const x0 = s * xc - PT / 2, x1 = s * xc + PT / 2, gm = barn ? 'plank' : 'plaster';
    f.tag('gable');
    if (L === 0) f.hull(prism([[-zg, ye], [zg, ye], [0.12, yt], [-0.12, yt]], 'x', x0, x1), gm, gcol());
    else {
      const y1 = ye + (yt - ye) * 0.42, y2 = y1 + 0.14;
      f.hull(prism([[-zg, ye], [zg, ye], [zw(y1), y1], [-zw(y1), y1]], 'x', x0, x1), gm, gcol());
      f.hull(prism([[-zw(y1), y1], [zw(y1), y1], [zw(y2), y2], [-zw(y2), y2]], 'x', s * xc - PS / 2, s * xc + PS / 2), 'wood', tcol());
      f.hull(prism([[-zw(y2), y2], [zw(y2), y2], [0.12, yt], [-0.12, yt]], 'x', x0, x1), gm, gcol());
      if (og[s < 0 ? 0 : 1] > 0.1) {                          // barge boards under the roof verge
        f.tag('barge');
        for (const sz of [-1, 1]) {
          const lb = (zg - 0.16) / cos, zm = (sz * (zg + 0.16)) / 2, ym = ye + (zg - Math.abs(zm)) * tan;
          f.box(s * (xc + PT / 2 + 0.03), ym - cos * 0.09, zm - sz * sin * 0.09, 0.05, 0.16, lb, 'wood', tcol(), qx(sz * phi));
        }
      }
    }
  }
  const xL = -(W / 2 + og[0]), xR = W / 2 + og[1];
  f.tag('ridge');
  const nr = L === 0 ? 1 : 2;
  for (let i = 0; i < nr; i++) {
    const a = xL + ((xR - xL) * i) / nr, e = xL + ((xR - xL) * (i + 1)) / nr;
    f.box((a + e) / 2, yt + 0.1, 0, e - a, 0.2, 0.24, 'wood', tcol());
  }
  // roof slabs: bottom faces lie in the plane through the eave line (z = +-zg, y = ye) rising at phi
  const tr = roof.t, ext = tr * tan * 0.6, row = ROOF_ROW[roof.mat] || 0;
  let oe = roof.oe, Ls = (zg - 0.12) / cos + oe + ext;
  let nRows = 0;
  if (row) { nRows = Math.max(1, Math.round(Ls / row)); oe += nRows * row - Ls; Ls = nRows * row; }   // whole courses (overhang moves < row / 2)
  const nu = Math.max(2, Math.round((xR - xL) / [2.7, 1.6, 1.08][L])), nv = Math.max(1, Math.min(nRows || 99, Math.round(Ls / [2.3, 1.3, 0.98][L])));
  const wu = (xR - xL) / nu;
  const lens = [];
  for (let j = 0; j < nv; j++) lens.push(row ? (Math.round((nRows * (j + 1)) / nv) - Math.round((nRows * j) / nv)) * row : Ls / nv);
  f.tag('roof');
  for (const s of [1, -1]) {
    // slab axes: x along the courses, +z DOWN the slope, +y = weather side (the back side is turned half round)
    const rq = s > 0 ? qx(phi) : qx(-phi).multiply(qy(Math.PI));
    let v0 = -oe;
    for (let j = 0; j < nv; j++) {
      const lv = lens[j], v = v0 + lv / 2;                  // slab centre: distance up the slope from the eave line
      for (let i = 0; i < nu; i++) {
        const col = f.col(roof.hex, 0.015, 0.004);           // per-slab tint stays tiny: no patchwork at slab joints
        const xc = xL + (i + 0.5) * wu;
        const p = f.box(xc, ye + sin * v + (cos * tr) / 2, s * (zg - cos * v + (sin * tr) / 2), wu, tr, lv, roof.mat, col, rq);
        // one pattern frame per roof side: x from the verge along the courses, z = -(distance up from the drip edge)
        f.patternAt(p, s > 0 ? xc - xL : xR - xc, 0, -(v + oe));
      }
      v0 += lv;
    }
  }
  if (chim) {
    const x = chim * (W / 2 + 0.36), ytop = ya + 0.8;
    const n = Math.max(2, Math.round((ytop + 0.25) / [1.6, 0.85, 0.6][L])), h = (ytop + 0.25) / n;
    f.tag('chimney');
    for (let i = 0; i < n; i++) {
      const yc = -0.25 + (i + 0.5) * h, wide = yc + h / 2 < ye - 0.1;
      f.box(x, yc, 0, 0.72, h, wide ? 1.05 : 0.64, 'brick', f.mix(0xa25a3e, 0x4a3a34, i >= n - 2 ? 0.3 : 0, 0.1));
    }
    f.box(x, ytop + 0.05, 0, 0.84, 0.1, 0.76, 'stone', f.col(STONE, 0.06));
  }
}

// ================================================================== watchtower
/** Square stone watchtower (~13 m): flared base, door, arrow slits, timber hoarding with parapet, slate spire, banner. */
export function buildTower(b, o) {
  const r = b.rng, L = b.detail;
  const S = 4.4, t = 0.6, ch = L === 0 ? 0.78 : 0.6, nC = L === 0 ? 10 : 13, Hs = nC * ch;
  const len = [2.3, 1.55, 1.12][L];
  const kd = Math.round(2.25 / ch);                        // door height in courses
  const stone = (k) => b.mix(0x989286, MOSS, k < 3 && r() < 0.3 ? 0.4 : 0, 0.09);
  const wood = () => b.col(DARK_WOOD, 0.1);
  const slits = (w) => (w % 2 === 0 ? [kd + 3] : L === 0 ? [kd + 1] : [kd + 1, kd + 6]);
  b.tag('course');
  for (let k = 0; k < nC; k++) {
    const yb = k === 0 ? -0.3 : k * ch, yt = (k + 1) * ch, flare = k === 0 ? 0.14 : 0;
    for (let w = 0; w < 4; w++) {
      const full = (w % 2 === 0) === (k % 2 === 0);
      const f = b.frame(0, 0, 0, (w * Math.PI) / 2);
      const u1 = full ? S / 2 + flare : S / 2 - t, u0 = -u1;
      let gaps = null, lintel = 0;
      if (w === 0 && k < kd) gaps = [[-0.55, 0.55]];
      else if (w === 0 && k === kd) lintel = 0.95;
      for (const s0 of slits(w)) {
        if (k === s0 || k === s0 + 1) gaps = [[-0.13, 0.13]];
        else if (k === s0 + 2) lintel = 0.7;
      }
      const segs = lintel ? [...runs(u0, -lintel, len), [-lintel, lintel], ...runs(lintel, u1, len)]
        : runs(u0, u1, len, gaps, (k >> 1) & 1 ? 0.16 : -0.16);
      for (const [a, c] of segs) f.box((a + c) / 2, (yb + yt) / 2, S / 2 - t / 2 + flare / 2, c - a, yt - yb, t + flare, 'stone', stone(k));
    }
  }
  b.tag('tdoor');
  b.box(0, (kd * ch - 0.05) / 2, S / 2 - t / 2, 1.1, kd * ch + 0.05, 0.1, 'plank', b.col(0x4f3b2a, 0.06), null, PAT.CRATE);
  // --- hoarding: beams across the wall tops, plank deck, posts, parapet, ring beams
  const Sd = S + 1.5, yd = Hs + 0.32, e = Sd / 2 - 0.09, ph = 2.0;
  b.tag('beam');
  for (const x of [-1.5, 0, 1.5]) b.box(x, Hs + 0.11, 0, 0.24, 0.22, Sd, 'wood', wood());
  b.tag('deck');
  const np = L === 0 ? 3 : 6;
  for (let i = 0; i < np; i++) b.box(0, Hs + 0.27, -Sd / 2 + ((i + 0.5) * Sd) / np, Sd, 0.1, Sd / np, 'plank', b.col(0x8a6a47, 0.09), null, PAT.BOARDS);
  b.tag('tpost');
  const posts = [[-e, -e], [e, -e], [e, e], [-e, e]];
  if (L > 0) posts.push([0, -e], [e, 0], [0, e], [-e, 0]);
  for (const [x, z] of posts) b.box(x, yd + ph / 2, z, 0.18, ph, 0.18, 'wood', wood());
  b.tag('parapet');
  for (let w = 0; w < 4; w++) {
    const f = b.frame(0, 0, 0, (w * Math.PI) / 2);
    const spans = L === 0 ? [[-e + 0.09, e - 0.09]] : [[-e + 0.09, -0.09], [0.09, e - 0.09]];
    for (const [a, c] of spans) f.box((a + c) / 2, yd + 0.45, Sd / 2 - 0.03, c - a, 0.9, 0.06, 'plank', f.col(0x7d5c3d, 0.1), null, PAT.BOARDS);
  }
  b.tag('ring');
  for (const s of [-1, 1]) {
    b.box(0, yd + ph + 0.09, s * e, Sd, 0.18, 0.2, 'wood', wood());
    b.box(s * e, yd + ph + 0.09, 0, 0.2, 0.18, Sd - 0.38, 'wood', wood());
  }
  // --- spire: four slate sectors (split in two tiers) + finial with a pennant
  const rb = Sd / 2 + 0.35, yr = yd + ph + 0.18, ap = yr + 3.3, ym = yr + 1.65;
  const C = [[-rb, -rb], [rb, -rb], [rb, rb], [-rb, rb]];
  const slate = () => b.col(0x46535f, 0.09, 0.015);
  b.tag('spire');
  for (let i = 0; i < 4; i++) {
    const [ax, az] = C[i], [bx, bz] = C[(i + 1) % 4];
    if (L === 0) b.hull([0, yr, 0, ax, yr, az, bx, yr, bz, 0, ap, 0], 'slate', slate());
    else {
      b.hull([0, yr, 0, ax, yr, az, bx, yr, bz, 0, ym, 0, ax / 2, ym, az / 2, bx / 2, ym, bz / 2], 'slate', slate());
      b.hull([0, ym, 0, ax / 2, ym, az / 2, bx / 2, ym, bz / 2, 0, ap, 0], 'slate', slate());
    }
  }
  b.tag('finial');
  b.box(0, ap + 0.3, 0, 0.1, 1.3, 0.1, 'iron', b.col(0x4a4a4e, 0.05));
  b.box(0.4, ap + 0.72, 0, 0.7, 0.4, 0.03, 'thatch', b.col(o.banner ?? CRIMSON, 0.05));
  b.tag('banner');
  b.box(0, yd - 0.2, Sd / 2 + 0.02, 1.0, 2.2, 0.04, 'thatch', b.col(o.banner ?? CRIMSON, 0.05));
  if (L > 0) b.box(0, yd - 0.3, Sd / 2 + 0.05, 0.42, 0.42, 0.02, 'thatch', b.col(GOLD, 0.04), qz(Math.PI / 4));
}

// ================================================================== windmill
/** Octagonal tapered tower mill: stone base rings, whitewashed upper rings, timber cap, tilted windshaft with four sails. */
export function buildWindmill(b, o) {
  const r = b.rng, L = b.detail;
  const Ht = 7.4, nR = L === 0 ? 4 : 6, R0 = 2.75, R1 = 1.8, tw = 0.55;
  const da = TAU / 8, a0 = Math.PI / 8, c8 = Math.cos(Math.PI / 8);
  const Rat = (y) => lerp(R0, R1, clamp(y / Ht, 0, 1));
  b.tag('mill-wall');
  for (let k = 0; k < nR; k++) {
    const yb = k === 0 ? -0.3 : (k * Ht) / nR, yt = ((k + 1) * Ht) / nR;
    const stoneRing = k < (L === 0 ? 1 : 2);
    const rb = Rat(Math.max(0, yb)), rt = Rat(yt);
    for (let i = 0; i < 8; i++) {
      const A0 = a0 + i * da;
      b.hull(sector(A0, A0 + da, yb, yt, rb - tw, rb, rt - tw, rt), stoneRing ? 'stone' : 'plaster',
        stoneRing ? b.mix(0x8f897d, MOSS, r() < 0.25 ? 0.3 : 0, 0.08) : b.mix(0xece4d2, 0xb9ab8c, r() < 0.2 ? 0.3 : 0, 0.035));
    }
  }
  // door and shutters lie on the battered faces (frame +Z = face normal)
  const beta = Math.atan(((R0 - R1) * c8) / Ht), ap = (y) => Rat(y) * c8;
  const lean = qx(-beta);
  b.tag('mill-door');
  b.box(0, 1.02, ap(1.02) + 0.045, 1.0, 2.1, 0.08, 'plank', b.col(0x5a4330, 0.06), lean, PAT.CRATE);
  if (L > 0) {
    const acc = o.accent ?? r.pick(ACCENT);
    for (const [th, y] of [[90, 4.7], [0, 3.3], [180, 5.4]]) {
      const f = b.frame(0, 0, 0, Math.PI / 2 - th * DEG);
      f.box(0, y, ap(y) + 0.035, 0.55, 0.8, 0.06, 'plank', f.col(acc, 0.06), lean, PAT.BOARDS);
    }
  }
  // cap: domed timber sectors resting on the top ring
  const Rc = R1 + 0.3, capH = 2.2, nc = L === 0 ? 4 : 8, dc = TAU / nc;
  b.tag('mill-cap');
  for (let i = 0; i < nc; i++) {
    const pts = [0, Ht, 0, 0, Ht + capH, 0];
    for (let j = 0; j <= (nc === 4 ? 2 : 1); j++) {
      const a = a0 + i * dc + j * da, cs = Math.cos(a), sn = Math.sin(a);
      pts.push(cs * Rc, Ht, sn * Rc, cs * Rc * 0.72, Ht + capH * 0.55, sn * Rc * 0.72);
    }
    b.hull(pts, 'plank', b.col(0x5b4532, 0.1));
  }
  // windshaft, hub and four sails (spar + cloth-coloured lattice board)
  const tilt = 9 * DEG, qs = qx(-tilt), sl = 2.3, AL = 5.0, bw = 1.0, bl = 3.9;
  const zdir = new THREE.Vector3(0, Math.sin(tilt), Math.cos(tilt));
  const sc = new THREE.Vector3(0, Ht + 0.85, Rc * 0.55);
  const hc = sc.clone().addScaledVector(zdir, sl / 2 + 0.18);
  const psi0 = (o.sailAngle ?? 22) * DEG, v = new THREE.Vector3();
  b.tag('mill-shaft');
  b.box(sc.x, sc.y, sc.z, 0.32, 0.32, sl, 'wood', b.col(DARK_WOOD, 0.08), qs);
  b.box(hc.x, hc.y, hc.z, 0.5, 0.5, 0.4, 'wood', b.col(DARK_WOOD, 0.08), qs.clone().multiply(qz(psi0)));
  for (let k = 0; k < 4; k++) {
    const qa = qs.clone().multiply(qz(psi0 + (k * Math.PI) / 2));
    b.tag('mill-spar');
    v.set(0, 0.25 + AL / 2, 0).applyQuaternion(qa).add(hc);
    b.box(v.x, v.y, v.z, 0.14, AL, 0.12, 'wood', b.col(DARK_WOOD, 0.1), qa);
    b.tag('mill-sail');
    v.set(0.07 + bw / 2, 0.25 + AL - bl / 2 - 0.08, 0).applyQuaternion(qa).add(hc);
    b.box(v.x, v.y, v.z, bw, bl, 0.04, 'plank', b.col(0xe6dcc3, 0.05), qa);
    if (L >= 2) {
      v.set(-0.07 - 0.17, 0.25 + AL - bl / 2 - 0.08, 0).applyQuaternion(qa).add(hc);
      b.box(v.x, v.y, v.z, 0.34, bl, 0.04, 'plank', b.col(0xd9cdb0, 0.05), qa);
    }
  }
}

// ================================================================== well
/** Round stone well with a little roof; the caller digs the shaft so the water plane shows inside. */
/**
 * Village well: a ring of coursed rubble with capstones (MASONRY around the shaft), two posts carrying a windlass
 * (an octagonal drum with the rope coiled on it and an iron crank through one post), the rope (ROPE), a bucket with
 * staves, hoops and a bail handle (BARREL), and a wooden-shingle roof (SHINGLE courses) with a ridge board and barge
 * boards. Same pieces as a plain build: the drum, bucket and roof sides are hulls that carry the decoration.
 */
export function buildWell(b, o) {
  const r = b.rng, L = b.detail;
  const ro = 1.05, ri = 0.68, top = 0.72, da = TAU / 8, nC = L === 0 ? 1 : 2;
  b.tag('well-ring');
  for (let k = 0; k < nC; k++) {
    const yb = k === 0 ? -0.2 : top / 2, yt = k === nC - 1 ? top : top / 2;
    for (let i = 0; i < 8; i++) {
      const A0 = Math.PI / 8 + i * da + (k ? da / 2 : 0);
      b.hull(sector(A0, A0 + da, yb, yt, ri, ro), 'stone', b.mix(0x9a948a, MOSS, r() < 0.3 ? 0.35 : 0, 0.08), { pattern: PAT.MASONRY });
    }
  }
  const px = 0.87, yr = top + 1.7, yc = top + 1.2;
  b.tag('well-frame');
  for (const s of [-1, 1]) b.box(s * px, top + 0.85, 0, 0.14, 1.7, 0.14, 'wood', b.col(DARK_WOOD, 0.1));
  {
    // windlass drum: local +Y = +X (grain and end rings run along the axle), flat bottom face for the rope
    const dc = b.col(0x5a4330, 0.1).clone(), D = new Deco(), ra = 0.065 / Math.cos(Math.PI / 8), hl = px - 0.07, pts = [];
    for (const y of [-hl, hl]) for (let i = 0; i < 8; i++) { const a = Math.PI / 8 + (i * TAU) / 8; pts.push(Math.cos(a) * ra, y, Math.sin(a) * ra); }
    D.group(0, -0.25, 0);
    limb(D, [0, -0.37, 0], [0, -0.13, 0], 0.083, 0.083, 8, kOf(dc, 0xa48c60));             // rope coiled on the drum
    D.group(0, hl - 0.02, 0);                                                              // crank (local +X = down)
    cyl(D, [0, hl - 0.02, 0], [0, hl + 0.2, 0], 0.024, 4, kOf(dc, 0x34343a));
    bar(D, [0, hl + 0.19, 0], [0.22, hl + 0.19, 0], 0.035, kOf(dc, 0x34343a));
    bar(D, [0.22, hl + 0.19, 0], [0.22, hl + 0.33, 0], 0.03, 0.95);
    b.frame(0, yc, 0, 0, qz(-Math.PI / 2)).hull(pts, 'wood', dc, { deco: D });
  }
  if (L > 0) b.box(-0.25, yc - 0.065 - 0.55, 0, 0.07, 1.1, 0.07, 'thatch', b.col(0xb8a070, 0.06), null, PAT.ROPE);
  b.tag('well-roof');
  const sl = Math.hypot(0.85, 0.62), uy = -0.62 / sl, uz = 0.85 / sl, ny = 0.85 / sl, nz = 0.62 / sl;
  const P = (x, d, off) => [x, yr + 0.62 + uy * d + ny * off, uz * d + nz * off];   // on the slope: d down from the ridge, off above it
  for (const s of [-1, 1]) {                               // shingle courses: frame turned so that +z runs down the slope
    const f = s > 0 ? b : b.frame(0, 0, 0, Math.PI), rc = f.col(0x7d6a55, 0.05).clone(), D = new Deco();
    const ins = [0, yr + 0.15, 0.2];
    D.group(0, yr + 0.5, 0.06);                            // ridge board (the other side's half closes the V)
    D.triOut(P(-1.27, -0.03, 0.03), P(1.27, -0.03, 0.03), P(1.27, 0.12, 0.025), ins, 0.78).triOut(P(-1.27, -0.03, 0.03), P(1.27, 0.12, 0.025), P(-1.27, 0.12, 0.025), ins, 0.78);
    const apex = P(0, -0.3, 0);
    D.triOut(P(-1.27, 0.12, 0.025), P(1.27, 0.12, 0.025), P(1.27, 0.12, -0.005), apex, 0.6).triOut(P(-1.27, 0.12, 0.025), P(1.27, 0.12, -0.005), P(-1.27, 0.12, -0.005), apex, 0.6);
    for (const e of [-1, 1]) {                             // barge boards along both gable edges
      const xo = e * 1.215, xi = e * 1.2, d0 = -0.02, d1 = sl + 0.05;
      D.group(e * 1.18, yr + 0.25, 0.3);
      D.triOut(P(xo, d0, 0.02), P(xo, d1, 0.02), P(xo, d1, -0.12), [0, yr, 0.3], 0.72).triOut(P(xo, d0, 0.02), P(xo, d1, -0.12), P(xo, d0, -0.12), [0, yr, 0.3], 0.72);
      const below = P(e * 1.207, sl / 2, -0.3);
      D.triOut(P(xi, d0, 0.02), P(xo, d0, 0.02), P(xo, d1, 0.02), below, 0.85).triOut(P(xi, d0, 0.02), P(xo, d1, 0.02), P(xi, d1, 0.02), below, 0.85);
    }
    f.patternShift(f.hull(prism([[0, yr], [0.85, yr], [0, yr + 0.62]], 'x', -1.2, 1.2), 'plank', rc, { pattern: PAT.SHINGLE, deco: D }), 0, 0, -0.85);
  }
  b.tag('bucket');
  {
    const fb = b.frame(0.15, top, 0.86, 0.4), bc = b.col(0x7b5a3c, 0.08).clone(), H = new Deco(), ik = kOf(bc, 0x2e2e32);
    const arc = [[-0.165, 0.24, 0], [-0.125, 0.37, 0], [0, 0.425, 0], [0.125, 0.37, 0], [0.165, 0.24, 0]];
    H.group(0, 0.27, 0);
    for (let i = 0; i + 1 < arc.length; i++) bar(H, arc[i], arc[i + 1], 0.018, ik);      // bail handle
    fb.hull(frustum(0, 0, 0, 0.3, 0.13, 0.155, 8, Math.PI / 8), 'plank', bc, { pattern: PAT.BARREL, deco: H });
  }
}

/** Octahedral fruit of radius rad at c (8 triangles) in colour factor k (rounded look comes from its lit top). */
function fruit(D, c, rad, k) {
  const X = [[rad, 0, 0], [-rad, 0, 0]], Y = [[0, rad, 0], [0, -rad, 0]], Z = [[0, 0, rad], [0, 0, -rad]];
  const at = (v) => [c[0] + v[0], c[1] + v[1], c[2] + v[2]];
  const top = [k[0] * 1.12, k[1] * 1.12, k[2] * 1.12], low = [k[0] * 0.7, k[1] * 0.7, k[2] * 0.7];
  for (const x of X) for (const y of Y) for (const z of Z) D.triOut(at(x), at(y), at(z), c, k, y[1] > 0 ? top : low, k);
  return D;
}

/**
 * Market stall: braced posts, a striped canvas awning (CLOTH) with a scalloped valance along its front edge, a
 * boarded counter (BOARDS), crates of goods (CRATE) and baskets heaped with fruit. Same pieces as a plain build: the
 * awning stripes and the baskets are hulls that carry the decoration.
 */
export function buildStall(b, o) {
  const r = b.rng, L = b.detail;
  const stripe = o.color ?? r.pick([0xb53a32, 0x2f6f7a, 0xc48a2c, 0x5d7c3a]), cream = 0xe9dfc8;
  b.tag('stall-post');
  for (const sx of [-1, 1]) {
    b.box(sx * 1.2, 0.95, 0.75, 0.1, 2.1, 0.1, 'wood', b.col(0x5a4330, 0.1));     // front: top at 2.0
    b.box(sx * 1.2, 1.2, -0.75, 0.1, 2.6, 0.1, 'wood', b.col(0x5a4330, 0.1));     // back: top at 2.5
  }
  // awning plane: y = 1.95 at z = 0.75 rising to 2.45 at z = -0.75 (posts poke 5 cm through)
  const g = Math.atan2(0.5, 1.5), zf = 1.15, zb = -1.0, zm = (zf + zb) / 2, ln = (zf - zb) / Math.cos(g);
  const qa = qx(g), cy = 1.95 + (0.75 - zm) / 3, wv = new THREE.Vector3();
  const W = (cx, x, y, z) => { wv.set(x, y, z).applyQuaternion(qa); return [cx + wv.x, cy + wv.y, zm + wv.z]; };   // stripe-local -> stall frame
  const yAw = (z) => 1.95 + (0.75 - z) / 3 - 0.027;                                   // underside of the canvas
  b.tag('awning');
  for (let i = 0; i < 4; i++) {
    const cx = -1.05 + i * 0.7, col = b.col(i % 2 ? cream : stripe, 0.05).clone(), D = new Deco();
    const TL = W(cx, -0.35, 0, ln / 2), TR = W(cx, 0.35, 0, ln / 2);
    for (let k = 0; k < 3; k++) {                          // valance: three scallops per stripe, two-sided
      const t0 = k / 3, t1 = (k + 1) / 3, Q = (t, h) => [TL[0] + (TR[0] - TL[0]) * t, TL[1] - h, TL[2]];
      const tm = (t0 + t1) / 2, w = t1 - t0;
      D.group(Q(tm, 0)[0], TL[1] + 0.005, TL[2] - 0.04);
      fan(D, [Q(t0, 0), Q(t0, 0.075), Q(t0 + 0.15 * w, 0.115), Q(tm, 0.135), Q(t1 - 0.15 * w, 0.115), Q(t1, 0.075), Q(t1, 0)], 0.97, 0.72);
    }
    if (i === 0 || i === 3) {                              // knee braces from the posts up under the canvas
      const px = i === 0 ? -1.2 : 1.2, bk = kOf(col, 0x5a4330);
      for (const zp of [0.75, -0.75]) {
        const sg = Math.sign(zp), zt = zp - sg * 0.42;
        D.group(px, yAw(zt) + 0.012, zt);
        bar(D, [px, yAw(zp) - 0.44, zp - sg * 0.06], [px, yAw(zt) + 0.012, zt], 0.06, bk);
      }
    }
    b.hull(boxPts(0.7, 0.05, ln, cx, cy, zm, qa), 'thatch', col, { pattern: PAT.CLOTH, deco: D });
  }
  b.tag('counter');
  for (const sx of [-1, 1]) b.box(sx * 0.95, 0.42, 0.35, 0.1, 0.89, 0.6, 'wood', b.col(0x5a4330, 0.1), null, PAT.BOARDS);
  b.box(0, 0.9, 0.35, 2.3, 0.07, 0.72, 'plank', b.col(0x9a7448, 0.08), null, PAT.BOARDS);
  b.tag('goods');
  const goods = [0xd9822b, 0xb8332c, 0x6f9a3a, 0xe2c24a, 0x8a4a2a];
  const ng = [1, 3, 5][L];
  for (let i = 0; i < ng; i++) {
    const x = -0.9 + ((i + 0.5) * 1.8) / ng;
    if (i % 2 === 0) b.box(x, 0.935 + 0.1, 0.35, 0.36, 0.2, 0.3, 'plank', b.col(0x8a6642, 0.1), qe(0, r.range(-0.2, 0.2), 0), PAT.CRATE);
    else {
      // a wicker basket heaped with fruit (one 'leaves' piece: it burns)
      const fc = b.col(r.pick(goods), 0.08).clone(), f = b.frame(x, 0.935, 0.35, r.range(-0.4, 0.4)), bc = f.col(0x8a6a3e, 0.08).clone();
      const D = new Deco(), k = [fc.r / bc.r, fc.g / bc.g, fc.b / bc.b], sd = x * 13.7 + i;
      const at = [[-0.055, 0.13, -0.03], [0.055, 0.13, 0.03], [-0.02, 0.13, 0.065], [0.035, 0.13, -0.06], [0.004, 0.175, 0.004]];
      at.forEach((c, j) => { const v = 0.86 + 0.28 * h01(sd + j * 3.1); D.group(c[0] * 0.6, 0.1, c[2] * 0.6); fruit(D, c, 0.05, [k[0] * v, k[1] * v, k[2] * v]); });
      f.hull(frustum(0, 0, 0, 0.12, 0.1, 0.13, 8, Math.PI / 8), 'leaves', bc, { pattern: PAT.NONE, deco: D });
    }
  }
  if (L > 0) { const s = r.range(0.55, 0.7); b.box(-0.7, s / 2 - 0.02, -0.5, s, s, s, 'plank', b.col(0x9a7448, 0.12), qe(0, r.range(-0.3, 0.3), 0), PAT.CRATE); }
}

export function buildBridge(b, o) {
  const L = b.detail, Lb = o.len ?? 12, Wd = 2.4;
  const wood = () => b.col(0x5a4330, 0.1);
  const nb = Lb > 9.5 ? 3 : 2, xs = [];
  for (let j = 0; j < nb; j++) xs.push(-Lb / 2 + (Lb * (j + 1)) / (nb + 1));
  b.tag('abutment');
  for (const s of [-1, 1]) b.box(s * (Lb / 2 - 0.3), -0.3, 0, 0.6, 0.84, Wd + 0.3, 'stone', b.mix(STONE, MOSS, 0.2, 0.08));
  b.tag('bent');
  for (const x of xs) {
    for (const s of [-1, 1]) {
      const y0 = Math.min(b.groundY(x, s * 0.95), -0.5) - 0.35;
      b.box(x, (y0 - 0.08) / 2, s * 0.95, 0.22, -0.08 - y0, 0.22, 'wood', wood());
    }
    b.box(x, 0.02, 0, 0.24, 0.2, Wd + 0.2, 'wood', wood());
  }
  b.tag('stringer');
  const sup = [-(Lb / 2 - 0.3), ...xs, Lb / 2 - 0.3];
  for (let j = 0; j < sup.length - 1; j++) for (const s of [-1, 1]) b.box((sup[j] + sup[j + 1]) / 2, 0.19, s * 0.8, sup[j + 1] - sup[j], 0.14, 0.16, 'wood', wood());
  b.tag('deck');
  const np = Math.round(Lb / (L === 0 ? 1.0 : 0.5)), w = Lb / np;
  for (let i = 0; i < np; i++) b.box(-Lb / 2 + (i + 0.5) * w, 0.3, 0, w, 0.08, Wd, 'plank', b.col(0x8d6b46, 0.12), null, PAT.BOARDS);
  b.tag('ramp');
  for (const s of [-1, 1]) b.box(s * (Lb / 2 + 0.56), 0.14, 0, 1.2, 0.07, Wd, 'plank', b.col(0x8d6b46, 0.1), qz(-s * Math.atan2(0.33, 1.15)), PAT.BOARDS);
  if (L > 0) {
    const m = L === 1 ? 4 : 5, z = Wd / 2 - 0.07, sp = (Lb - 0.6) / m;
    b.tag('rail');
    for (const s of [-1, 1]) for (let j = 0; j <= m; j++) {
      const x = -Lb / 2 + 0.3 + j * sp;
      b.box(x, 0.34 + 0.5, s * z, 0.1, 1.0, 0.1, 'wood', wood());
      if (j < m) b.box(x + sp / 2, 0.34 + 0.9, s * z, sp - 0.1, 0.08, 0.07, 'plank', b.col(0x7d5c3d, 0.1), null, PAT.BOARDS);
    }
  }
}

// ================================================================== ruins
/** Pale stone ruin: paving, a broken colonnade with one surviving architrave, an arch, an altar with crystals, rubble. */
export function buildRuins(b, o) {
  const r = b.rng, L = b.detail;
  const pale = (k = 0) => b.mix(0xcbc4b3, 0x8e9670, k, 0.08);
  const mossy = () => (r() < 0.3 ? 0.3 : 0);
  // paving on a jittered grid (no overlaps)
  b.tag('paving');
  for (let gx = -1; gx <= 1; gx++) for (let gz = -1; gz <= 1; gz++) {
    if (r() > [0.45, 0.7, 0.95][L]) continue;
    const f = b.frame(gx * 1.9 + r.range(-0.1, 0.1), 0, gz * 1.9 + 1.2 + r.range(-0.1, 0.1), r.range(-0.12, 0.12));
    f.box(0, 0, 0, r.range(1.3, 1.6), 0.2, r.range(1.2, 1.55), 'stone', pale(mossy()));
  }
  // colonnade: half circle behind the altar; columns 0 and 1 stand to full height and carry an architrave
  const nCol = [5, 6, 8][L], Rr = 4.5, dh = L === 0 ? 1.64 : 0.82, full = L === 0 ? 2 : 4;
  const pattern = [full, full, 2, 1, 3, 0, 2, 1];
  const tops = [];
  for (let i = 0; i < nCol; i++) {
    const a = (100 + (i * 160) / (nCol - 1)) * DEG, x = Math.sin(a) * Rr, z = Math.cos(a) * Rr;
    const f = b.frame(x, 0, z, a + Math.PI);
    const nd = Math.min(full, i < 2 ? full : Math.round((pattern[i] * full) / 4 + (r() < 0.3 ? 1 : 0)));
    f.tag('col-base'); f.box(0, 0.1, 0, 0.95, 0.3, 0.95, 'stone', pale(mossy()));
    f.tag('col-drum');
    for (let k = 0; k < nd; k++) {
      const y0 = 0.25 + k * dh, y1 = y0 + dh, broken = k === nd - 1 && nd < full;
      const pts = frustum(0, 0, y0, y1, 0.39, 0.39, 8, Math.PI / 8);
      if (broken) { const tl = r.range(0.15, 0.4), ph = r() * TAU; for (let j = 0; j < 8; j++) pts[(8 + j) * 3 + 1] -= tl * (1 + Math.cos(ph + (j * TAU) / 8)); }
      f.hull(pts, 'stone', pale(k === 0 ? mossy() : 0), { pattern: PAT.FLUTED });     // flutes around the drum axis
    }
    if (nd === full) { f.tag('capital'); f.box(0, 0.25 + full * dh + 0.13, 0, 1.0, 0.26, 1.0, 'stone', pale()); tops.push([x, z]); }
  }
  if (tops.length >= 2) {
    const [ax, az] = tops[0], [bx, bz] = tops[1], dx = bx - ax, dz = bz - az;
    const f = b.frame((ax + bx) / 2, 0, (az + bz) / 2, Math.atan2(-dz, dx));
    f.tag('architrave'); f.box(0, 0.25 + full * dh + 0.26 + 0.22, 0, Math.hypot(dx, dz) + 0.9, 0.44, 0.7, 'stone', pale());
  }
  // arch at the front: two piers and a ring of voussoirs
  const za = 4.1, ri = 0.95, ro = 1.75, yp = 1.95, nV = [3, 5, 7][L];
  b.tag('pier');
  for (const s of [-1, 1]) for (let k = 0; k < 2; k++) b.box(s * 1.35, -0.05 + 0.5 + k, za, 0.8, 1.0, 0.8, 'stone', pale(k === 0 ? mossy() : 0));
  b.tag('voussoir');
  for (let i = 0; i < nV; i++) {
    const pts = [];
    for (const a of [(i * Math.PI) / nV, ((i + 1) * Math.PI) / nV]) for (const rad of [ri, ro]) for (const z of [za - 0.4, za + 0.4]) pts.push(Math.cos(a) * rad, yp + Math.sin(a) * rad, z);
    b.hull(pts, 'stone', pale(i === nV >> 1 ? 0 : mossy() * 0.5));
  }
  // altar with crystal shards (a small mystery to poke at)
  b.tag('altar');
  b.box(0, 0.4, -0.8, 1.5, 0.9, 0.9, 'stone', pale());
  b.box(0, 0.93, -0.8, 1.72, 0.16, 1.06, 'stone', pale());
  b.tag('crystal');
  for (let i = 0; i < [1, 3, 3][L]; i++) {
    const cx = -0.45 + i * 0.45, cz = -0.8 + r.range(-0.15, 0.15), h = r.range(0.6, 1.1), y0 = 1.01;
    const pts = frustum(cx, cz, y0, y0 + h * 0.4, 0.13, 0.19, 6, r() * TAU);
    pts.push(cx + r.range(-0.12, 0.12), y0 + h, cz + r.range(-0.12, 0.12));
    b.hull(pts, 'crystal', b.col(0x9a86ff, 0.1, 0.04).multiplyScalar(1.5));
  }
  // stepped wall fragment
  const fw = b.frame(4.9, 0, 2.2, 100 * DEG);
  fw.tag('wall-frag');
  const rows = L === 0 ? [3, 2] : [4, 3, 1];
  rows.forEach((n, j) => { for (let i = 0; i < n; i++) fw.box(-2 + i + 0.5 + j * 0.5, -0.05 + 0.275 + j * 0.55, 0, 1.0, 0.55, 0.6, 'stone', pale(j === 0 ? mossy() : 0)); });
  // fallen drums and scattered blocks (partly buried)
  b.tag('fallen');
  for (let i = 0; i < [2, 3, 4][L]; i++) {
    const a = (200 + i * 47 + r.range(-10, 10)) * DEG, d = r.range(5.6, 7.2), x = Math.sin(a) * d, z = Math.cos(a) * d;
    const f = b.frame(x, b.groundY(x, z) + 0.3, z, r() * TAU, qz(Math.PI / 2));
    f.hull(frustum(0, 0, -0.41, 0.41, 0.39, 0.39, 8, Math.PI / 8), 'stone', pale(mossy()), { pattern: PAT.FLUTED });
  }
  b.tag('rubble');
  for (let i = 0; i < [4, 7, 11][L]; i++) {
    const a = r() * TAU, d = r() < 0.5 ? r.range(1.9, 3.2) : r.range(5.6, 7.4), x = Math.sin(a) * d, z = Math.cos(a) * d - (d < 4 ? 0 : 0);
    if (d < 4 && z < 0.4) continue;                         // keep the altar clear
    const sy = r.range(0.3, 0.6);
    const f = b.frame(x, b.groundY(x, z), z, r() * TAU, qe(r.range(-0.3, 0.3), 0, r.range(-0.3, 0.3)));
    f.box(0, sy * 0.2, 0, r.range(0.45, 0.95), sy, r.range(0.4, 0.8), 'stone', pale(mossy()));
  }
}

// ================================================================== plain wall (sandbox spawn)
/** Free-standing stone wall with staggered courses and merlons. o: { len = 6, h = 3 } */
export function buildWall(b, o) {
  const r = b.rng, L = b.detail, len = o.len ?? 6, h = o.h ?? 3, t = 0.6, ch = 0.5;
  const nC = Math.max(1, Math.round(h / ch));
  b.tag('wall');
  for (let k = 0; k < nC; k++) {
    const yb = k === 0 ? -0.25 : k * ch, yt = (k + 1) * ch;
    for (const [a, c] of runs(-len / 2, len / 2, [1.5, 1.0, 0.8][L], null, k % 2 ? 0.25 : -0.25)) {
      b.box((a + c) / 2, (yb + yt) / 2, 0, c - a, yt - yb, t, 'stone', b.mix(0x989286, MOSS, k < 2 && r() < 0.3 ? 0.35 : 0, 0.09));
    }
  }
  if (h >= 2) {
    const nm = Math.max(2, Math.round(len / 1.5));
    for (let i = 0; i < nm; i++) b.box(-len / 2 + ((i + 0.5) * len) / nm, nC * ch + 0.25, 0, (len / nm) * 0.55, 0.5, t, 'stone', b.col(0x989286, 0.09));
  }
}
