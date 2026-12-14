// Flesh creature kit (gore G9, design gore.md 2.12 / D7): bones and viscera for ORGANIC chunk-rig creatures (body
// class 'flesh': beasts, beast transformation forms, mods that register a type as 'flesh'). Stone constructs, wood
// and spirits are never touched (D8).
//
//   applyFleshKit(actor)            at build time (Actor.init after build()): chunks become 'flesh' debris (MEAT cut
//                                   faces), every limb bone gets a hidden BONE CORE chunk running to the next joint
//                                   and 6 cm past it
//   revealStump(actor, limb, k)     after a limb was cut at chain depth k: the core that ends at the cut joint is
//                                   shown (a bone stub sticking out of the stump; it becomes 'bone' debris at death)
//   spawnViscera(game, center, n, opts)  2-4 organ pieces + 2 rib bones (convex library, <= 24 hull points each) via
//                                   pieces.spawnConvex (the existing piece batches: no new draw call); live viscera
//                                   are capped by gore.caps.organMax (oldest removed first)
// Nothing here runs per frame. Shapes are built once on first use.
import * as THREE from 'three';
import { bodyKey } from './creatures.js';
import { gen } from '../actors/chunks.js';
import { MAT } from '../actors/ChunkRender.js';

export const KIT = {
  coreKey: 'gore.boneCore',
  coreR: 0.075,          // core radius / length (unit prism, scaled by the bone length)
  coreMinR: 0.022,       // m: thinnest core (very long bones get a fixed radius through a smaller scale)
  past: 0.06,            // m: the core runs this far past the next joint (the stub that shows at a stump)
  tint: 0xe6dcc4,        // ivory
  organs: [2, 4],        // organ pieces per lethal cut / blast death
  ribs: 2,
};

const _q = new THREE.Quaternion(), _e = new THREE.Euler(0, 0, 0, 'YXZ'), _d = new THREE.Vector3(), _dn = new THREE.Vector3(0, -1, 0);
const _p = new THREE.Vector3(), _lin = new THREE.Vector3(), _col = new THREE.Color();

/** True when the actor is an organic chunk-rig creature (body class 'flesh'). */
export function isFlesh(actor) { return !!(actor && actor.rig && !actor.avatar && bodyKey(actor) === 'flesh'); }

/** Chunk library entry of the bone core (unit length, along -Y from the joint). */
function coreEntry(lib) {
  return lib.define(KIT.coreKey, () => gen.prism(1, KIT.coreR, KIT.coreR * 0.8, { seed: 7, sides: 7, jitter: 0.04, cap: 0.5 }), { rough: 0.012, round: 0.7 });
}

/** Build-time kit (see header). Returns the number of cores added. */
export function applyFleshKit(actor) {
  if (!isFlesh(actor) || actor._fleshKit) return 0;
  actor._fleshKit = true;
  const rig = actor.rig;
  for (const c of rig.chunks) if (c.layer === 0 && (!c.piece || c.piece === 'stone')) c.piece = 'flesh';
  let limbs = [];
  try { limbs = actor.limbs?.() || []; } catch (e) { limbs = []; }
  if (!limbs.length || !rig.lib) return 0;
  let entry;
  try { entry = coreEntry(rig.lib); } catch (e) { return 0; }
  if (!entry) return 0;
  let n = 0;
  for (const limb of limbs) {
    if (limb.kind === 'shield' || limb.kind === 'horn') continue;
    const ch = limb.chain;
    // the bone that holds each joint of the chain: root joint from its parent bone, then chain[i] -> chain[i + 1]
    for (let i = -1; i < ch.length - 1; i++) {
      const from = i < 0 ? ch[0].parent : ch[i], to = ch[i + 1];
      if (!from || !to) continue;
      _d.copy(to.rest);
      const len = _d.length();
      if (len < 0.08) continue;
      _d.multiplyScalar(1 / len);
      const L = len + KIT.past;
      // rotation taking the prism's -Y onto the bone direction, as rig.add Euler (YXZ)
      _q.setFromUnitVectors(_dn, _d);
      _e.setFromQuaternion(_q, 'YXZ');
      const c = rig.add(from, KIT.coreKey, 0, 0, 0, _e.x, _e.y, _e.z, { s: L, tint: KIT.tint, mat: MAT.CARVED, moss: 0, glow: 0, piece: 'bone', tag: 'core' });
      c.core = true; c.coreLimb = limb.name; c.coreDepth = i;     // -1 = the limb's root joint
      rig.setVisible(c, false);
      n++;
    }
  }
  actor._fleshCores = n;
  return n;
}

/** A limb was cut at chain depth k (chunks of depth >= k fell): show the core that ends at that joint. */
export function revealStump(actor, limb, k) {
  if (!actor || !actor._fleshKit || !limb) return null;
  const rig = actor.rig;
  // the deepest surviving core of that limb that ends at or before the cut joint (the bone left in the stump)
  let best = null;
  for (const c of rig.chunks) {
    if (!c.core || !c.alive || c.coreLimb !== limb.name || c.coreDepth > k - 1) continue;
    if (!best || c.coreDepth > best.coreDepth) best = c;
  }
  if (!best) return null;
  rig.setVisible(best, true);
  rig.dirty = true;
  return best;
}

// ------------------------------------------------------------------ viscera library
const SHAPES = { organs: null, bones: null };
function ellipsoid(rx, ry, rz, n, seed, bend = 0) {
  const out = [];
  let s = seed * 9301 + 49297;
  const rnd = () => { s = (s * 9301 + 49297) % 233280; return s / 233280; };
  for (let i = 0; i < n; i++) {
    const y = 1 - (2 * (i + 0.5)) / n, r = Math.sqrt(1 - y * y), a = i * 2.399963;
    const k = 1 + 0.12 * (rnd() * 2 - 1);
    const x = rx * r * Math.cos(a) * k, z = rz * r * Math.sin(a) * k;
    out.push(x, ry * y * k + bend * x * x, z);
  }
  return new Float32Array(out);
}
function rod(len, r, n = 6, arc = 0) {
  const out = [];
  for (const t of [-0.5, 0, 0.5]) for (let i = 0; i < n; i++) {
    const a = (i / n) * Math.PI * 2;
    out.push(t * len, Math.cos(a) * r + arc * (0.25 - t * t), Math.sin(a) * r);
  }
  return new Float32Array(out);
}
/** 5 viscera shapes (heart, liver lobe, kidney, gut coil, lung) and 3 bone shapes (rib arc, long bone, vertebra). */
export function visceraShapes() {
  if (!SHAPES.organs) {
    SHAPES.organs = [
      ellipsoid(0.06, 0.075, 0.055, 20, 1),            // heart
      ellipsoid(0.12, 0.045, 0.08, 22, 2, 0.6),        // liver lobe
      ellipsoid(0.035, 0.055, 0.03, 18, 3),            // kidney
      ellipsoid(0.09, 0.06, 0.09, 24, 4),              // gut coil
      ellipsoid(0.07, 0.11, 0.05, 22, 5),              // lung
    ];
    SHAPES.bones = [rod(0.26, 0.012, 6, 0.05), rod(0.3, 0.02, 6), ellipsoid(0.03, 0.025, 0.035, 16, 6)];
  }
  return SHAPES;
}

const ORGAN_COLORS = [0x6e1a1c, 0x4a1210, 0x5c1a18, 0x9a5a52, 0x8a4a4c];

/**
 * Spawn n organ pieces + KIT.ribs rib bones at center (world), flung along dir (optional). opts: { owner, vel,
 * list (array that tracks live viscera, for the cap), cap }. Returns the pieces.
 */
export function spawnViscera(game, center, n, opts = {}) {
  const pcs = game.pieces;
  if (!pcs || typeof pcs.spawnConvex !== 'function' || !center) return [];
  const S = visceraShapes(), out = [];
  const list = opts.list || null, cap = opts.cap ?? 12;
  const total = n + (opts.ribs ?? KIT.ribs);
  for (let i = 0; i < total; i++) {
    const bone = i >= n;
    const pts = bone ? S.bones[i % 2 === 0 ? 0 : (i % 3 === 0 ? 2 : 0)] : S.organs[(i + (opts.seed | 0)) % S.organs.length];
    _p.set(center.x + (Math.random() - 0.5) * 0.2, center.y + (Math.random() - 0.5) * 0.15, center.z + (Math.random() - 0.5) * 0.2);
    _q.setFromEuler(_e.set(Math.random() * 6.28, Math.random() * 6.28, Math.random() * 6.28, 'YXZ'));
    _lin.set((Math.random() - 0.5) * 2.2, 0.6 + Math.random() * 1.4, (Math.random() - 0.5) * 2.2);
    if (opts.vel) _lin.add(opts.vel);
    if (opts.dir) _lin.addScaledVector(opts.dir, 1.2);
    _col.setHex(bone ? KIT.tint : ORGAN_COLORS[i % ORGAN_COLORS.length]);
    let p = null;
    try {
      p = pcs.spawnConvex({ points: pts, pos: _p, quat: _q, material: bone ? 'bone' : 'organ', static: false, linvel: _lin,
        angvel: { x: (Math.random() - 0.5) * 6, y: (Math.random() - 0.5) * 6, z: (Math.random() - 0.5) * 6 }, color: _col });
    } catch (e) { game.reportError?.('gore.viscera', e); p = null; }
    if (!p || typeof p !== 'object') continue;
    p.viscera = true;
    if (opts.owner) p.thrower = opts.owner;
    out.push(p);
    if (list) {
      list.push(p);
      for (let j = 0; j < list.length && list.length > cap; j++) {
        const q = list[j];
        if (!q.alive) { list.splice(j--, 1); continue; }
        pcs.remove(q); list.splice(j--, 1);
      }
    }
  }
  return out;
}

// ------------------------------------------------------------------ gore module 'fleshkit' (registered by Gore.js)
export class FleshKit {
  constructor(game, gore) { this.game = game; this.gore = gore; this.viscera = []; this.counters = { kits: 0, stumps: 0, viscera: 0 }; }
  init(gore) {}
  /** Actor.init (after build): bone cores + flesh debris for 'flesh' bodies. Gameplay-free, at every gore level. */
  fleshKit(actor) { const n = applyFleshKit(actor); if (n) this.counters.kits++; return n; }
  /** Actor._severLimbs: limb lost at chain depth k -> bone stub (standard / max; 'magic' / 'off' show no bone). */
  onStump(actor, limb, k) {
    if (!isFlesh(actor) || !this.gore.cfg.anat) return null;
    const c = revealStump(actor, limb, k);
    this.lastStump = { limb: limb?.name, k, shown: !!c };
    if (c) {
      this.counters.stumps++;
      if (this.gore.cfg.blood) { _p.copy(c.sp || actor.center); this.gore.bleedAt(_p, null, 0.8, 'red'); }
    }
    return c;
  }
  /** Actor._shatter: a lethal cut / blast death of a flesh body spills 2-4 organs + 2 rib bones (standard / max). */
  onDeath(actor, plane) {
    if (!isFlesh(actor) || !this.gore.cfg.anat) return 0;
    const t = actor.deathType;
    if (!plane && t !== 'cut' && t !== 'blast') return 0;
    const caps = this.gore.caps || {};
    const cap = caps.organMax | 0;
    if (cap <= 0) return 0;
    for (let i = this.viscera.length - 1; i >= 0; i--) if (!this.viscera[i].alive) this.viscera.splice(i, 1);
    const [lo, hi] = KIT.organs;
    const n = this.gore.level === 'max' ? hi : lo + ((Math.random() * (hi - lo + 1)) | 0);
    const out = spawnViscera(this.game, actor.center || actor.position, Math.min(n, Math.max(0, cap - KIT.ribs)), {
      owner: actor.killer || null, list: this.viscera, cap, dir: plane ? plane.normal : null, seed: actor.id | 0 });
    this.counters.viscera += out.length;
    if (out.length && this.gore.cfg.blood) this.gore.bleedAt(actor.center || actor.position, null, 1.4, 'red');
    return out.length;
  }
  clear(what) {
    if (what !== 'all' && what !== 'pieces') return;
    const pcs = this.game.pieces;
    for (const p of this.viscera) if (p.alive) pcs?.remove?.(p);
    this.viscera.length = 0;
  }
  stats(out) { let n = 0; for (const p of this.viscera) if (p.alive) n++; out.viscera = n; out.fleshKit = this.counters; }
}
