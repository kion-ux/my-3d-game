// Tool helpers: placement ghosts (one shared translucent instanced box mesh = 1 draw call for every ghost),
// edge outlines, grid snapping, build structures, safe box placement, throttled terrain edits, ropes/cords,
// and grab-point queries. Ghost drawing is immediate-mode: call ghostBox() every frame you want it visible
// (from hold/update/entity update); the arsenal ticker uploads and resets the batch once per frame.
import * as THREE from 'three';
import { kit, ready, isLocalPlayer } from './core.js';
import { snap1, boxesOverlap } from './pure.js';

const MAX_GHOSTS = 12;
const _m = new THREE.Matrix4(), _q = new THREE.Quaternion(), _s = new THREE.Vector3(), _c = new THREE.Color();
const _a = new THREE.Vector3(), _b = new THREE.Vector3(), _p = new THREE.Vector3(), _ps = new THREE.Vector3();
const _corners = Array.from({ length: 8 }, () => new THREE.Vector3());
const EDGES = [[0, 1], [1, 3], [3, 2], [2, 0], [4, 5], [5, 7], [7, 6], [6, 4], [0, 4], [1, 5], [2, 6], [3, 7]];

/** Shared ghost renderer (created by the Arsenal at init; game.arsenal.ghosts). */
export class Ghosts {
  constructor() { this.mesh = null; this.n = 0; }
  init(scene) {
    const mat = new THREE.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.3, depthWrite: false, fog: false, toneMapped: false });
    const mesh = new THREE.InstancedMesh(new THREE.BoxGeometry(1, 1, 1), mat, MAX_GHOSTS);
    mesh.instanceColor = new THREE.InstancedBufferAttribute(new Float32Array(MAX_GHOSTS * 3), 3);
    mesh.frustumCulled = false; mesh.renderOrder = 10; mesh.count = 0; mesh.name = 'arsenal-ghosts';
    mesh.matrixAutoUpdate = false;
    scene.add(mesh);
    this.mesh = mesh;
  }
  /** Queue one ghost box this frame (centre, full size, quaternion|null, THREE.Color|css). */
  box(center, size, quat, color) {
    if (!this.mesh || this.n >= MAX_GHOSTS) return;
    _m.compose(center, quat || _q.identity(), size);
    this.mesh.setMatrixAt(this.n, _m);
    if (color && color.isColor) _c.copy(color); else _c.set(color ?? '#ffffff');
    this.mesh.setColorAt(this.n, _c);
    this.n++;
  }
  flush() {
    const m = this.mesh; if (!m) return;
    m.count = this.n;
    if (this.n) { m.instanceMatrix.needsUpdate = true; if (m.instanceColor) m.instanceColor.needsUpdate = true; }
    this.n = 0;
  }
  reset() { this.n = 0; if (this.mesh) this.mesh.count = 0; }
}

/** Draw a translucent ghost box + glowing edges this frame. */
export function ghostBox(ctx, center, size, quat, color) {
  ctx.game.arsenal?.ghosts?.box?.(center, size, quat, color);
  boxEdges(ctx, center, size, quat, color);
}
/** 12 glowing edges of a box on the shared ribbon batch. */
export function boxEdges(ctx, center, size, quat, color, width = 0.012, alpha = 0.85) {
  const rib = ctx.spells?.fx?.ribbons; if (!rib) return;
  if (color && color.isColor) _c.copy(color); else _c.set(color ?? '#ffffff');
  for (let i = 0; i < 8; i++) {
    _corners[i].set((i & 1 ? 0.5 : -0.5) * size.x, (i & 2 ? 0.5 : -0.5) * size.y, (i & 4 ? 0.5 : -0.5) * size.z);
    if (quat) _corners[i].applyQuaternion(quat);
    _corners[i].add(center);
  }
  for (const [i, j] of EDGES) {
    rib.start();
    rib.point(_corners[i].x, _corners[i].y, _corners[i].z, width, _c.r, _c.g, _c.b, alpha, 0.4);
    rib.point(_corners[j].x, _corners[j].y, _corners[j].z, width, _c.r, _c.g, _c.b, alpha, 0.4);
    rib.end();
  }
}

/** Snap a point to a grid (in place). */
export function snapPoint(v, grid = 0.5) { return v.set(snap1(v.x, grid), snap1(v.y, grid), snap1(v.z, grid)); }

// ------------------------------------------------------------------------------------ building
/** This hand's build structure (created on demand; a new one after the old pieces are gone / world reset). */
export function buildStructure(ctx, name) {
  const P = ctx.game.pieces, st = ctx.state;
  if (!P?.createStructure) return null;
  if (!st.build || !P.structures?.has?.(st.build) || (st.build.pieces.size === 0 && st.buildUsed)) {
    st.build = P.createStructure(name || `${ctx.def?.id || 'build'}-${ctx.side}`);
    st.buildUsed = false;
  }
  return st.build;
}
const _pc = new THREE.Vector3(), _psz = new THREE.Vector3();
/** Would a box (centre, full size) intersect the local player's capsule (with margin)? */
export function overlapsPlayer(game, center, size, margin = 0.05) {
  const p = game.player; if (!p || !p.alive) return false;
  _pc.set(p.position.x, p.position.y + (p.height || 1.7) / 2, p.position.z);
  _psz.set((p.radius || 0.35) * 2, p.height || 1.7, (p.radius || 0.35) * 2);
  return boxesOverlap(center, size, _pc, _psz, margin);
}
/**
 * Place a static box piece safely: refuses overlaps with the player and full piece capacity.
 * opts: {pos, size, quat?, material, structure?, color?, finalize=true}. Returns the piece or null.
 */
export function placeBox(ctx, opts) {
  const g = ctx.game, P = g.pieces;
  if (!P?.spawnBox) return null;
  if (overlapsPlayer(g, opts.pos, opts.size)) return null;
  const piece = P.spawnBox({ pos: opts.pos.clone(), quat: opts.quat ? opts.quat.clone() : undefined, size: opts.size.clone(), material: opts.material || 'stone', static: opts.static !== false, structure: opts.structure || undefined, color: opts.color });
  if (piece && opts.structure) { ctx.state.buildUsed = true; if (opts.finalize !== false) P.finalizeStructure?.(opts.structure); }
  return piece;
}
/** Material colour (THREE.Color) of a piece material name. */
export function materialColor(game, name, out = _c) {
  const m = game.pieces?.materials?.[name];
  return m?.color ? out.copy(m.color) : out.set('#a0a0a0');
}
/** Impact sound for a material ('stone'|'wood'|'glass'|'earth'|'leaf' families). */
export function materialSound(game, name) {
  const s = game.pieces?.materials?.[name]?.sound;
  return s === 'wood' || s === 'leaf' ? 'wood_hit' : s === 'glass' ? 'glass_break' : 'stone_hit';
}

// ------------------------------------------------------------------------------------ terrain
let _tWin = -1, _tN = 0;
/**
 * Throttle for expensive terrain edits (crater/raise/trench/paint rebuild colliders + meshes): true when this hand
 * may edit now — per hand at most `hz` per second AND globally at most 8 edits per second for the whole arsenal.
 */
export function terrainEdit(ctx, hz = 4) {
  const t = ctx.game.time.now;
  const win = Math.floor(t * 4);
  if (win !== _tWin) { _tWin = win; _tN = 0; }
  if (_tN >= 2) return false;
  if (!ready(ctx, '_terrain', 1 / Math.min(4, hz))) return false;
  _tN++;
  return true;
}

// ------------------------------------------------------------------------------------ ropes / cords
/** Taut or sagging glowing cord between two points (shared ribbon batch, 0 extra draw calls). */
export function rope(ctx, a, b, color, { width = 0.012, sag = 0, segs = 10, alpha = 0.9, core = 0.5, wobble = 0 } = {}) {
  const rib = ctx.spells?.fx?.ribbons; if (!rib) return;
  if (color && color.isColor) _c.copy(color); else _c.set(color ?? '#ffffff');
  const t0 = ctx.game.time.real;
  rib.start();
  for (let i = 0; i <= segs; i++) {
    const t = i / segs;
    _p.lerpVectors(a, b, t);
    const bell = 4 * t * (1 - t);
    if (sag) _p.y -= sag * bell;
    if (wobble) { _p.x += Math.sin(t0 * 31 + i * 1.7) * wobble * bell; _p.y += Math.sin(t0 * 27 + i * 2.3) * wobble * bell; }
    rib.point(_p.x, _p.y, _p.z, width, _c.r, _c.g, _c.b, alpha, core);
  }
  rib.end();
}

// ------------------------------------------------------------------------------------ grab-point queries
const _pick = { kind: 'none', point: new THREE.Vector3(), normal: new THREE.Vector3(), piece: null, combatant: null, owner: null, distance: 0 };
/**
 * What the hand points at within range: REUSED {kind:'piece'|'combatant'|'terrain'|'other', point, normal, piece,
 * combatant, owner, distance} or null. Includes actor bodies; ignores the caster's own colliders and wards.
 */
export function pickTarget(ctx, range = 30) {
  const h = ctx.hand, g = ctx.game;
  const desk = ctx.local && !g.rig?.isXR && g.rig;
  const o = desk ? g.rig.head : h.aimPos, d = desk ? g.rig.headForward : h.aimDir;
  const hit = kit.raycast(g, o, d, range, kit.Q.solid, ctx.owner);
  if (!hit) return null;
  const r = _pick;
  r.point.copy(hit.point); r.normal.copy(hit.normal); r.distance = hit.distance; r.owner = hit.owner || null;
  r.piece = hit.owner && hit.owner.kind === 'piece' && hit.owner.alive !== false ? hit.owner : null;
  r.combatant = g.worldFX?.combatantOf?.(hit.owner) || null;
  r.kind = r.piece ? 'piece' : r.combatant ? 'combatant' : hit.owner && hit.owner.kind === 'terrain' ? 'terrain' : 'other';
  return r;
}
/** Is a piece still usable (not removed / sliced away)? */
export const pieceAlive = (p) => !!p && p.alive !== false && !!p.body;

export { isLocalPlayer };
