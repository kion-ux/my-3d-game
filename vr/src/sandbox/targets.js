// 試し斬り TARGETS (design sandbox.md 2.8.1): cutting targets built from destructible pieces (0 extra draw calls: they
// live in the piece batches). Cuttable bodies are tagged piece.tame = Target, piece.cutRadius / cutLock (the arsenal
// melee cut and kit.meleeBlade read them: a practice cut slices only the touched target, a sweep cuts the next one at
// once) and piece.tameAx (unit body axis, world). Pieces.js copies the tags to both halves of a cut and emits
// 'piece:cut' for tagged pieces only. The stand / frame pieces are not tagged.
//
//   TARGETS                         [TargetDef] { id, name, glyph, desc, kind, footprint, axis?, cutRadius?, cutLock?, build(B, T) }
//   buildTarget(game, t)            (re)build the structure of a Target at its socket
//   class Target                    { kind: 'tameTarget', def, pos, yaw, structure, state 'fresh'|'cut'|'down', cuts, tCut,
//                                     tRespawn, socket, alive, removed, axis (Vector3), sockets? }
//   tameEntries(registerFn)         spawn-book entries 'core:tame.<id>' (cat 'target', sub 'tame' / 'shoot')
// The anatomical practice body 'tame.body' (稽古体) is not pieces: a human avatar (Rival) that the gore system cuts
// (design 2.8.2); it is spawned by tameshigiri.js.
import * as THREE from 'three';
import { Builder, PAT, frustum } from '../world/blueprints/kit.js';

const TAU = Math.PI * 2;
const _Y = new THREE.Vector3(0, 1, 0);

/** n-gon prism points standing on y0 (axis +Y), radius r, height h, centred on (cx, cz). */
function upPrism(cx, cz, y0, h, r, n, phase = 0) { return frustum(cx, cz, y0, y0 + h, r, r, n, phase); }

/** n-gon plate in the local XY plane (facing local +Z), centre (cx, cy), thickness t; a flat edge on top. */
function plate(cx, cy, r, t, n = 8) {
  const out = [], ph = Math.PI / 2 - Math.PI / n;
  for (const z of [-t / 2, t / 2]) for (let i = 0; i < n; i++) { const a = ph + (i * TAU) / n; out.push(cx + Math.cos(a) * r, cy + Math.sin(a) * r, z); }
  return out;
}

const STAND = 0x6a4a2e, MAT = 0xc9ad68, BAMBOO = 0x6f9a4a, LOG = 0x7a5534, ROPE = 0xb89a5c, FRAME = 0x5a3e26;

/** Target definitions (id without the 'core:' namespace). */
export const TARGETS = [
  {
    id: 'tame.mat', name: '巻藁', glyph: '藁', kind: 'mat', desc: '台に立てた巻藁（太さ20 cm）。どの角度でも斬れる基本の的',
    footprint: { shape: 'disc', r: 0.25, h: 1.4 },
    build(B, T) {
      B.tag('stand'); B.box(0, 0.25, 0, 0.3, 0.5, 0.3, 'wood', B.col(STAND, 0.05), null, PAT.BOARDS);
      B.tag('mat'); T.cut(B.hull(upPrism(0, 0, 0.5, 0.9, 0.1, 12), 'reed', B.col(MAT, 0.05), { pattern: PAT.REED }));
    },
  },
  {
    id: 'tame.mat3', name: '巻藁（三本束）', glyph: '束', kind: 'mat', cutRadius: 0.4, desc: '細い巻藁を三本まとめて立てた的。一太刀で三本を断て',
    footprint: { shape: 'disc', r: 0.3, h: 1.4 },
    build(B, T) {
      B.tag('stand'); B.box(0, 0.25, 0, 0.5, 0.5, 0.5, 'wood', B.col(STAND, 0.05), null, PAT.BOARDS);
      B.tag('mat');
      for (let i = 0; i < 3; i++) {
        const a = (i * TAU) / 3 + Math.PI / 2, rr = 0.19 / Math.sqrt(3);
        T.cut(B.hull(upPrism(Math.cos(a) * rr, Math.sin(a) * rr, 0.5, 0.9, 0.085, 12), 'reed', B.col(MAT, 0.06), { pattern: PAT.REED }));
      }
    },
  },
  {
    id: 'tame.matwide', name: '太巻き', glyph: '太', kind: 'mat', desc: '太さ32 cmの巻藁。二太刀で三つに斬り分けよう',
    footprint: { shape: 'disc', r: 0.3, h: 1.4 },
    build(B, T) {
      B.tag('stand'); B.box(0, 0.25, 0, 0.45, 0.5, 0.45, 'wood', B.col(STAND, 0.05), null, PAT.BOARDS);
      B.tag('mat'); T.cut(B.hull(upPrism(0, 0, 0.5, 0.9, 0.16, 12), 'reed', B.col(MAT, 0.05), { pattern: PAT.REED }));
    },
  },
  {
    id: 'tame.bamboo', name: '青竹', glyph: '竹', kind: 'bamboo', desc: '地面に立てた青竹（高さ1.9 m）。速い太刀でないと斬れ味が落ちる',
    footprint: { shape: 'disc', r: 0.15, h: 1.9 },
    build(B, T) {
      B.tag('bamboo'); T.cut(B.hull(upPrism(0, 0, 0, 1.9, 0.045, 10), 'wood', B.col(BAMBOO, 0.06), { pattern: PAT.BARK, rooted: true }));
    },
  },
  {
    id: 'tame.bamboo5', name: '竹垣（五本）', glyph: '垣', kind: 'bamboo', cutLock: 0.03, desc: '青竹を0.45 mおきに五本並べた。横一文字で五本抜き',
    footprint: { shape: 'box', sx: 2.1, sz: 0.3, h: 1.9 },
    build(B, T) {
      B.tag('bamboo');
      for (let i = 0; i < 5; i++) T.cut(B.hull(upPrism((i - 2) * 0.45, 0, 0, 1.9, 0.045, 10), 'wood', B.col(BAMBOO, 0.07), { pattern: PAT.BARK, rooted: true }));
    },
  },
  {
    id: 'tame.rope', name: '吊り縄の的', glyph: '縄', kind: 'rope', desc: '木枠から縄で吊った板の的。縄だけを斬れば的が落ちる',
    footprint: { shape: 'box', sx: 1.1, sz: 0.3, h: 2.3 },
    build(B, T) {
      B.tag('frame');
      for (const s of [-1, 1]) B.box(s * 0.45, 1.1, 0, 0.1, 2.2, 0.1, 'wood', B.col(FRAME, 0.05));
      B.box(0, 2.25, 0, 1.0, 0.1, 0.1, 'wood', B.col(FRAME, 0.05));
      B.tag('rope'); T.cut(B.hull(upPrism(0, 0, 1.3, 0.9, 0.05, 6), 'reed', B.col(ROPE, 0.04), { pattern: PAT.ROPE }), { role: 'rope' });
      B.tag('disc'); T.cut(B.hull(plate(0, 1.3 - 0.22 * Math.cos(Math.PI / 8), 0.22, 0.05), 'plank', B.col(0xd8c8a0, 0.04), { pattern: PAT.BOARDS }), { role: 'disc', axis: [0, 0, 1] });
    },
  },
  {
    id: 'tame.log', name: '丸太', glyph: '丸', kind: 'wood', desc: '平石に立てた丸太（太さ26 cm）。重い刃で',
    footprint: { shape: 'disc', r: 0.3, h: 1.65 },
    build(B, T) {
      B.tag('stone'); B.box(0, 0.075, 0, 0.5, 0.15, 0.5, 'stone', B.col(0x8f897f, 0.05), null, PAT.STONE);
      B.tag('log'); T.cut(B.hull(upPrism(0, 0, 0.15, 1.5, 0.13, 8), 'wood', B.col(LOG, 0.06), { pattern: PAT.BARK }));
    },
  },
  {
    id: 'tame.ice', name: '氷柱', glyph: '氷', kind: 'hard', desc: '氷の柱。斬ると透きとおった切り口が見える',
    footprint: { shape: 'disc', r: 0.3, h: 1.7 },
    build(B, T) {
      B.tag('base'); B.box(0, 0.05, 0, 0.42, 0.1, 0.42, 'stone', B.col(0x8f897f, 0.05), null, PAT.STONE);
      B.tag('ice'); T.cut(B.hull(upPrism(0, 0, 0.1, 1.6, 0.15, 8), 'ice', B.col(0xa9dcf0, 0.03), { pattern: PAT.ICE }));
    },
  },
  {
    id: 'tame.stone', name: '石柱', glyph: '石', kind: 'hard', desc: '石の柱。魔法の刃や重い太刀で',
    footprint: { shape: 'disc', r: 0.3, h: 1.7 },
    build(B, T) {
      B.tag('base'); B.box(0, 0.05, 0, 0.46, 0.1, 0.46, 'stone', B.col(0x7f7a72, 0.05), null, PAT.STONE);
      B.tag('pillar'); T.cut(B.hull(upPrism(0, 0, 0.1, 1.6, 0.18, 8), 'stone', B.col(0x9a948a, 0.04), { pattern: PAT.FLUTED }));
    },
  },
  {
    id: 'tame.figure', name: '藁人形', glyph: '人', kind: 'mat', desc: '藁で編んだ人形（1.75 m）。頭・胴・腕・脚を斬り分けられる',
    footprint: { shape: 'disc', r: 0.6, h: 1.75 },
    build(B, T) {
      B.tag('stand'); B.box(0, 0.15, 0, 0.4, 0.3, 0.4, 'wood', B.col(STAND, 0.05), null, PAT.BOARDS);
      B.tag('legs');
      for (const s of [-1, 1]) T.cut(B.hull(upPrism(s * 0.09, 0, 0.3, 0.65, 0.06, 8), 'reed', B.col(MAT, 0.06), { pattern: PAT.REED }));
      B.tag('belly'); T.cut(B.box(0, 1.075, 0, 0.34, 0.25, 0.2, 'thatch', B.col(MAT, 0.05), null, PAT.THATCH));
      B.tag('chest'); T.cut(B.box(0, 1.35, 0, 0.4, 0.3, 0.22, 'thatch', B.col(MAT, 0.05), null, PAT.THATCH));
      B.tag('head'); T.cut(B.hull(upPrism(0, 0, 1.5, 0.25, 0.11, 8), 'thatch', B.col(0xd8be7a, 0.04), { pattern: PAT.THATCH }));
      B.tag('arms');
      for (const s of [-1, 1]) {
        T.cut(B.box(s * 0.325, 1.42, 0, 0.25, 0.09, 0.09, 'reed', B.col(MAT, 0.06), null, PAT.REED), { axis: [1, 0, 0] });
        T.cut(B.box(s * 0.575, 1.42, 0, 0.25, 0.08, 0.08, 'reed', B.col(MAT, 0.06), null, PAT.REED), { axis: [1, 0, 0] });
      }
    },
  },
  {
    id: 'shoot.board', name: '丸的', glyph: '的', kind: 'board', sub: 'shoot', desc: '杭に立てた板の丸的（弓・銃・魔法の的当て）',
    footprint: { shape: 'disc', r: 0.35, h: 1.75 },
    build(B, T) {
      B.tag('post'); B.box(0, 0.7, 0, 0.1, 1.4, 0.1, 'wood', B.col(FRAME, 0.05));
      B.tag('board'); T.cut(B.hull(plate(0, 1.4 + 0.3 * Math.cos(Math.PI / 8), 0.3, 0.05), 'plank', B.col(0xe0d0a8, 0.04), { pattern: PAT.BOARDS }), { axis: [0, 0, 1] });
    },
  },
];
export const TARGET_DEFS = new Map(TARGETS.map((d) => [d.id, d]));

/** A placed target (one socket; rebuilt in place by respawn). */
export class Target {
  constructor(def, pos, yaw, opts = {}) {
    this.kind = 'tameTarget';
    this.def = def;
    this.pos = new THREE.Vector3().copy(pos);
    this.yaw = yaw;
    this.socket = opts.socket ?? null;
    this.respawn = opts.respawn ?? true;
    this.structure = null;
    this.state = 'fresh';
    this.cuts = 0; this.tCut = -1e9; this.tRespawn = -1; this.tSpawn = 0;
    this.removed = false;
    this.cuttable = 0;                  // tagged pieces at build time
    this.axis = new THREE.Vector3(0, 1, 0);
    this.axes = [];                     // per-piece axis vectors (shared by halves)
    this.ropeCut = false; this.discHit = false;
    this.batch = opts.batch ?? 0;
  }
  get alive() { return !this.removed; }
  ownsStructure(id) { return !!this.structure && this.structure.id === id; }
}

/**
 * (Re)build a Target's pieces at its position. Returns the structure (or null when the piece budget is full).
 * Tagged pieces get tame = target, cutRadius, cutLock, tameAx (world axis), tameRole.
 */
export function buildTarget(game, t, seed = 1) {
  const g = game, def = t.def;
  const B = new Builder(g, `tame:${def.id}`, t.pos, t.yaw, { seed: seed >>> 0, detail: g.qualityName === 'high' ? 2 : 1 });
  const q = new THREE.Quaternion().setFromAxisAngle(_Y, t.yaw);
  const axUp = new THREE.Vector3(0, 1, 0);
  const cache = new Map();
  t.axes.length = 0;
  t.cuttable = 0;
  const T = {
    cut(p, o = null) {
      if (!p) return p;
      const a = o && o.axis;
      let ax = axUp;
      if (a) {
        const key = a.join(',');
        ax = cache.get(key);
        if (!ax) { ax = new THREE.Vector3(a[0], a[1], a[2]).applyQuaternion(q).normalize(); cache.set(key, ax); t.axes.push(ax); }
      }
      p.tame = t;
      p.tameAx = ax;
      p.tameRole = (o && o.role) || null;
      p.cutRadius = def.cutRadius ?? 0.3;
      p.cutLock = def.cutLock ?? 0.05;
      t.cuttable++;
      return p;
    },
  };
  def.build(B, T);
  t.axis.copy(axUp);
  const st = B.finish();
  // stands / frames: a blade that runs on into them cuts with the small practice radius too (never the neighbours)
  for (const p of st.pieces) if (!p.tame) { p.cutRadius = 0.3; p.cutLock = 0.3; }
  // halves inherit tame / cutRadius / cutLock / tameAx (Pieces._slicePiece); tameRole stays on the original piece
  // ('piece:cut' reports the parent piece, so the first cut of the rope / the disc is known)
  t.structure = st;
  t.state = 'fresh'; t.cuts = 0; t.tCut = -1e9; t.tRespawn = -1; t.ropeCut = false; t.discHit = false;
  t.tSpawn = g.time?.now ?? 0;
  return st;
}
