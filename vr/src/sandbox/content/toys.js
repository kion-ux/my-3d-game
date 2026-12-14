// Spawn-book 遊具 (physics toys, design sandbox.md 2.3.3): small structures and loose bodies built from destructible
// pieces (0 extra draw calls: they live in the piece batches). Every toy is one SpawnEntry 'core:toy.<id>' in
// cat 'object', sub 'toy'. A toy that is all static returns its structure (the sandbox tracks it like a blueprint);
// toys with loose (dynamic) bodies return a PieceGroup { kind: 'sbxGroup', st, dyn[] } that is alive while any of
// its pieces is, and is removed by removeToy (also used by explosives.js).
//
//   registerToys(registry)          idempotent (override)
//   TOYS                            [{ id, name, glyph, desc, footprint, build(b, ctx, pos, yaw) }]
//   spawnToy(def) -> SpawnEntry.spawn       removeToy(ctx, ref)       sphere(r, n) -> point list
import * as THREE from 'three';
import { Builder, PAT, frustum, qe, qz } from '../../world/blueprints/kit.js';
import { S } from '../../ui/strings.js';

const TAU = Math.PI * 2;
const _v = new THREE.Vector3(), _p2 = new THREE.Vector3(), _q = new THREE.Quaternion(), _s = new THREE.Vector3(), _Y = new THREE.Vector3(0, 1, 0);

/** Fibonacci sphere of n points, radius r (centred on the origin). Built once per (r, n). */
const _spheres = new Map();
export function sphere(r, n = 24) {
  const key = `${r}|${n}`;
  let a = _spheres.get(key);
  if (a) return a;
  a = new Float32Array(n * 3);
  const ga = Math.PI * (3 - Math.sqrt(5));
  for (let i = 0; i < n; i++) {
    const y = 1 - (2 * (i + 0.5)) / n, rr = Math.sqrt(1 - y * y), th = ga * i;
    a[3 * i] = Math.cos(th) * rr * r; a[3 * i + 1] = y * r; a[3 * i + 2] = Math.sin(th) * rr * r;
  }
  _spheres.set(key, a);
  return a;
}

/** Group of a structure (static part, may be null) and loose bodies. */
export class PieceGroup {
  constructor(st) { this.kind = 'sbxGroup'; this.st = st; this.dyn = []; }
  get alive() {
    if (this.st && this.st.pieces.size > 0) return true;
    for (const p of this.dyn) if (p.alive) return true;
    return false;
  }
}

/** World pose helper for loose bodies of a toy: local (x, y, z) in the toy frame -> world. */
function local(pos, yaw, x, y, z, out = _v) { return out.set(x, y, z).applyAxisAngle(_Y, yaw).add(pos); }

/** Highest ground under a disc of radius r around (x, z), relative to y0 (loose bodies must not start inside the terrain). */
function groundLift(ctx, pos, r) {
  const t = ctx.game.terrain;
  if (!t) return 0;
  let hi = -Infinity;
  for (let i = 0; i < 9; i++) {
    const a = (i * TAU) / 8, k = i === 8 ? 0 : r;
    hi = Math.max(hi, t.heightAt(pos.x + Math.cos(a) * k, pos.z + Math.sin(a) * k));
  }
  return Math.max(0, hi - pos.y);
}

/** Loose (dynamic) box in the toy frame. */
function dynBox(ctx, grp, pos, yaw, x, y, z, sx, sy, sz, material, color, pattern, rot = null) {
  const P = ctx.game.pieces;
  _q.setFromAxisAngle(_Y, yaw); if (rot) _q.multiply(rot);
  const p = P.spawnBox({ pos: local(pos, yaw, x, y, z), quat: _q, size: _s.set(sx, sy, sz), material, static: false, color, pattern });
  if (p) { p.sbx = ctx.batch; grp.dyn.push(p); }
  return p;
}

/** Loose (dynamic) convex hull, points around its own centre, placed at local (x, y, z). */
function dynHull(ctx, grp, pos, yaw, x, y, z, pts, material, color, pattern, hp) {
  const P = ctx.game.pieces;
  _q.setFromAxisAngle(_Y, yaw);
  const p = P.spawnConvex({ points: pts, pos: local(pos, yaw, x, y, z), quat: _q, material, static: false, color, pattern, hp });
  if (p) { p.sbx = ctx.batch; grp.dyn.push(p); }
  return p;
}

function builder(ctx, name, pos, yaw) {
  const g = ctx.game;
  return new Builder(g, name, pos, yaw, { seed: (ctx.batch * 7919 + 13) >>> 0, detail: g.qualityName === 'high' ? 2 : 1 });
}

/** Standing barrel hull points (8 staves, bulged), bottom at y0. */
export function barrelPts(y0, h, rad) {
  const out = frustum(0, 0, y0, y0 + h / 2, rad * 0.84, rad, 8, 0);
  for (let i = 0; i < 8; i++) { const a = (i * TAU) / 8; out.push(Math.cos(a) * rad * 0.84, y0 + h, Math.sin(a) * rad * 0.84); }
  return out;
}

/** Triangular prism (wedge) points: run along +z from 0 to len, rise h at z = len, width w (x). */
function wedgePts(w, h, len, z0 = 0) {
  const x = w / 2;
  return [-x, 0, z0, x, 0, z0, -x, 0, z0 + len, x, 0, z0 + len, -x, h, z0 + len, x, h, z0 + len];
}

// ------------------------------------------------------------------------------------------------ the toys
export const TOYS = [
  {
    id: 'blocks', name: '積み木の塔', glyph: '積', desc: '木の積み木を6段に積んだ塔。押すと崩れる',
    footprint: { shape: 'box', sx: 1.6, sz: 1.6, h: 3.1 },
    build(ctx, pos, yaw) {
      const b = builder(ctx, 'sbx.toy.blocks', pos, yaw), s = 0.5, gap = 0.01;
      b.tag('block');
      for (let k = 0; k < 6; k++) for (let i = 0; i < 3; i++) for (let j = 0; j < 3; j++) {
        const tint = (i + j + k) % 3 === 0 ? 0xc89a5a : (i + j + k) % 3 === 1 ? 0xa8743e : 0xd8b070;
        b.box((i - 1) * (s + gap), k * s + s / 2, (j - 1) * (s + gap), s, s, s, 'wood', b.col(tint, 0.06), null, PAT.BOARDS);
      }
      b.tag('roof');
      for (let i = 0; i < 6; i++) b.box(0, 6 * s + 0.04, (i - 2.5) * 0.27, 1.7, 0.08, 0.25, 'plank', b.col(0x8a5a32, 0.08), null, PAT.BOARDS);
      return b.finish();
    },
  },
  {
    id: 'ball', name: '石の球', glyph: '球', desc: '転がる石の球（半径0.5 m）',
    footprint: { shape: 'disc', r: 0.5, h: 1 },
    build(ctx, pos, yaw) {
      const grp = new PieceGroup(null);
      dynHull(ctx, grp, pos, yaw, 0, 0.52 + groundLift(ctx, pos, 0.5), 0, sphere(0.5, 24), 'stone', 0x9a948a, PAT.ROCK, 900);
      return grp.dyn.length ? grp : null;
    },
  },
  {
    id: 'bigball', name: '大岩玉', glyph: '岩', desc: '半径1 mの重い岩の球。坂の上から転がそう',
    footprint: { shape: 'disc', r: 1, h: 2 },
    build(ctx, pos, yaw) {
      const grp = new PieceGroup(null);
      dynHull(ctx, grp, pos, yaw, 0, 1.03 + groundLift(ctx, pos, 1.0), 0, sphere(1.0, 24), 'stone', 0x857f74, PAT.ROCK, 3000);
      return grp.dyn.length ? grp : null;
    },
  },
  {
    id: 'ramp', name: '坂台', glyph: '坂', desc: '長さ4 m・幅2 m・20度の木の坂',
    footprint: { shape: 'box', sx: 2.2, sz: 4.2, h: 1.5 },
    build(ctx, pos, yaw) {
      const b = builder(ctx, 'sbx.toy.ramp', pos, yaw), len = 4, ang = (20 * Math.PI) / 180, h = Math.tan(ang) * len;
      b.tag('ramp-body');
      b.hull(wedgePts(1.9, h - 0.07, len, -len / 2), 'wood', b.col(0x6e4a2c, 0.06), { pattern: PAT.WOOD });
      b.tag('ramp-board');
      const L = len / Math.cos(ang) + 0.05;
      for (let i = 0; i < 5; i++) {
        const x = (i - 2) * 0.39;
        b.box(x, h / 2 - 0.01, 0, 0.37, 0.06, L, 'plank', b.col(0x9a6f45, 0.1), qe(-ang, 0, 0), PAT.BOARDS);
      }
      return b.finish();
    },
  },
  {
    id: 'seesaw', name: 'シーソー', glyph: '揺', desc: '石の台に4 mの板を渡しただけのシーソー',
    footprint: { shape: 'box', sx: 1, sz: 4.2, h: 1 },
    build(ctx, pos, yaw) {
      const b = builder(ctx, 'sbx.toy.seesaw', pos, yaw);
      b.tag('fulcrum');
      // triangular stone block: ridge along x at 0.55 m
      b.hull([-0.45, 0, -0.4, 0.45, 0, -0.4, -0.45, 0, 0.4, 0.45, 0, 0.4, -0.45, 0.55, 0, 0.45, 0.55, 0], 'stone', b.col(0x8f897f, 0.05), { pattern: PAT.STONE });
      const st = b.finish(), grp = new PieceGroup(st);
      dynBox(ctx, grp, pos, yaw, 0, 0.62, 0, 0.5, 0.08, 4, 'plank', 0x9a6f45, PAT.BOARDS);
      dynBox(ctx, grp, pos, yaw, 0, 1.0, 1.6, 0.5, 0.5, 0.5, 'plank', 0x9a7448, PAT.CRATE);
      return grp;
    },
  },
  {
    id: 'domino', name: 'ドミノ', glyph: '倒', desc: '20枚の板を0.55 m おきに並べた。最初の1枚を押そう',
    footprint: { shape: 'box', sx: 0.6, sz: 11, h: 0.9 },
    build(ctx, pos, yaw) {
      const grp = new PieceGroup(null);
      for (let i = 0; i < 20; i++) {
        const z = (i - 9.5) * 0.55;
        local(pos, yaw, 0, 0, z, _p2);
        const gy = groundLift(ctx, _p2.setY(pos.y), 0.25);
        dynBox(ctx, grp, pos, yaw, 0, gy + 0.435, z, 0.45, 0.86, 0.14, 'wood', i % 2 ? 0xd8c0a0 : 0x3a3a40, PAT.BOARDS);
      }
      return grp.dyn.length ? grp : null;
    },
  },
  {
    id: 'crates', name: '木箱の壁', glyph: '箱', desc: '木箱を横4・縦3に積んだ壁',
    footprint: { shape: 'box', sx: 3.4, sz: 0.9, h: 2.5 },
    build(ctx, pos, yaw) {
      const b = builder(ctx, 'sbx.toy.crates', pos, yaw), s = 0.8;
      b.tag('crate');
      for (let k = 0; k < 3; k++) for (let i = 0; i < 4; i++) b.box((i - 1.5) * (s + 0.02), k * s + s / 2, 0, s, s, s, 'plank', b.col(0x9a7448, 0.12), null, PAT.CRATE);
      return b.finish();
    },
  },
  {
    id: 'barrels', name: '樽の山', glyph: '樽', desc: '4・3・2・1段に積んだ樽',
    footprint: { shape: 'box', sx: 3.2, sz: 0.9, h: 3.9 },
    build(ctx, pos, yaw) {
      const b = builder(ctx, 'sbx.toy.barrels', pos, yaw), h = 0.95, r = 0.36, dx = 0.76;
      b.tag('barrel');
      for (let k = 0; k < 4; k++) {
        const n = 4 - k;
        for (let i = 0; i < n; i++) {
          const x = (i - (n - 1) / 2) * dx;
          const f = b.frame(x, k * h, 0);
          const p = f.hull(barrelPts(0, h, r), 'wood', f.col(0x7a5636, 0.1), { pattern: PAT.BARREL });
          f.patternShift(p, 0, 0, 0);
        }
      }
      return b.finish();
    },
  },
  {
    id: 'pillar_ice', name: '氷の柱', glyph: '氷', desc: '氷の円柱を4段に積んだ高さ3 mの柱',
    footprint: { shape: 'disc', r: 0.45, h: 3 },
    build(ctx, pos, yaw) {
      const b = builder(ctx, 'sbx.toy.ice', pos, yaw), dh = 0.75;
      b.tag('ice-drum');
      for (let k = 0; k < 4; k++) b.hull(frustum(0, 0, k * dh, (k + 1) * dh - 0.01, 0.4, 0.4, 8, (k * Math.PI) / 8), 'ice', b.col(0xa9dcf0, 0.04), { pattern: PAT.ICE });
      return b.finish();
    },
  },
  {
    id: 'pillar_crystal', name: '水晶柱', glyph: '晶', desc: '紫の水晶が3本そそり立つ',
    footprint: { shape: 'disc', r: 0.8, h: 2.6 },
    build(ctx, pos, yaw) {
      const b = builder(ctx, 'sbx.toy.crystal', pos, yaw);
      b.tag('crystal');
      const spec = [[0, 0, 0.28, 2.5, 0], [0.5, 0.15, 0.2, 1.7, 0.25], [-0.35, -0.35, 0.18, 1.3, -0.3]];
      for (const [x, z, r, h, lean] of spec) {
        const pts = [];
        for (let i = 0; i < 6; i++) { const a = (i * TAU) / 6; pts.push(Math.cos(a) * r, -0.15, Math.sin(a) * r, Math.cos(a) * r * 0.9, h * 0.8, Math.sin(a) * r * 0.9); }
        pts.push(0, h, 0);
        const f = b.frame(x, 0, z, 0, lean ? qz(lean) : null);
        f.hull(pts, 'crystal', f.col(0x8f6fd6, 0.08), { pattern: PAT.CRYSTAL });
      }
      return b.finish();
    },
  },
  {
    id: 'plate', name: '鉄板', glyph: '鉄', desc: '2 m 四方・厚さ10 cmの鉄板（盾の実験に）',
    footprint: { shape: 'box', sx: 2, sz: 0.5, h: 2 },
    build(ctx, pos, yaw) {
      const b = builder(ctx, 'sbx.toy.plate', pos, yaw);
      b.tag('iron-plate');
      b.box(0, 1.0, 0, 2, 2, 0.1, 'iron', b.col(0x5a5f66, 0.03), null, PAT.IRON);
      return b.finish();
    },
  },
  {
    id: 'wall_brick', name: '煉瓦の壁', glyph: '壁', desc: '幅6 m・高さ2.4 mの煉瓦の壁（8段）',
    footprint: { shape: 'box', sx: 6.2, sz: 0.6, h: 2.4 },
    build(ctx, pos, yaw) {
      const b = builder(ctx, 'sbx.toy.wall', pos, yaw), ch = 0.3, d = 0.4;
      b.tag('brick');
      for (let k = 0; k < 8; k++) {
        const y = k * ch + ch / 2;
        if (k % 2 === 0) for (let i = 0; i < 6; i++) b.box(-2.5 + i, y, 0, 0.99, ch - 0.01, d, 'brick', b.col(0xa5583b, 0.08));
        else {
          b.box(-2.75, y, 0, 0.49, ch - 0.01, d, 'brick', b.col(0xa5583b, 0.08));
          for (let i = 0; i < 5; i++) b.box(-2 + i, y, 0, 0.99, ch - 0.01, d, 'brick', b.col(0xa5583b, 0.08));
          b.box(2.75, y, 0, 0.49, ch - 0.01, d, 'brick', b.col(0xa5583b, 0.08));
        }
      }
      return b.finish();
    },
  },
];

/** Remove a toy / explosive ref (structure, PieceGroup or a single piece). */
export function removeToy(ctx, ref) {
  const P = ctx.game.pieces;
  if (!P || P.__null || !ref) return;
  if (ref.pieces instanceof Set) { P.removeStructure?.(ref); return; }
  if (ref.kind === 'sbxGroup') {
    if (ref.st) P.removeStructure?.(ref.st);
    for (const p of ref.dyn) if (p.alive) P.remove(p);
    return;
  }
  if (ref.kind === 'piece' && ref.alive) P.remove(ref);
}

export function spawnToy(def) {
  return (ctx, pos, yaw) => {
    const P = ctx.game.pieces;
    if (!P || P.__null || typeof P.spawnBox !== 'function') return null;
    const r = def.build(ctx, pos, yaw);
    if (!r) return null;
    if (r.pieces instanceof Set) { r.sbx = ctx.batch; if (!r.pieces.size) { P.structures.delete(r); return null; } }
    return r;
  };
}

/** Register the 12 toys (idempotent). */
export function registerToys(reg) {
  const names = S.sbx?.subs?.object;
  void names;
  for (const d of TOYS) {
    if (reg.get(`core:toy.${d.id}`)) continue;
    reg.register({
      id: `core:toy.${d.id}`, cat: 'object', sub: 'toy', name: d.name, glyph: d.glyph, desc: d.desc, source: 'custom',
      footprint: d.footprint, cost: { pieces: 60 },
      place: { snap: 'ground', face: 'away', front: '+z', pad: 'nature', maxCount: 6 },
      uses: ['count'], spawn: spawnToy(d), remove: removeToy, net: 'pieces', override: true,
    });
  }
}
