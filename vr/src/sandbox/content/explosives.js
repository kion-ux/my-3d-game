// Spawn-book 爆発物 (design sandbox.md 2.3.3): 火薬樽 (powder keg), 爆ぜ石 (blast stone) and 火薬樽の列 (6 kegs in a row).
// Each charge is ONE static piece in its own structure (0 extra draw calls). The Explosives system
// (game.sandbox.explosives) watches the live charges (<= 48, a few float compares per frame):
//   - the piece is set on fire (burning), loses >= 40 % of its hp, or is destroyed by damage / a cut   -> fuse
//   - an 'explosion' reaches it (inside 0.9 x the blast radius)                                          -> fuse
// A fuse burns 0.15 s (+ up to 0.1 s jitter), then worldFX.explode at the charge and the piece is removed. Chain
// reactions go through a FIFO of 32 charges and at most 4 explosions per frame (no allocation: ring buffers).
// A charge removed by the sandbox (undo / clear / reset / mode change) never explodes.
//
//   sandbox.explosives.count       live charges        .detonated  total explosions        .maxPerFrame (stat)
//   sandbox.explosives.ignite(piece)    arm a charge's fuse now (tests, mods)
//   registerExplosives(registry, sandbox)
import * as THREE from 'three';
import { Builder, PAT } from '../../world/blueprints/kit.js';
import { sphere, barrelPts, removeToy } from './toys.js';
import { S } from '../../ui/strings.js';
import { SBX, capsFor } from '../tune.js';

const T = S.sbx;
const RING = 32, PER_FRAME = 4;
export const CHARGES = {
  keg: { radius: 3.5, damage: 60, crater: 1.0, power: 1, force: 11, fire: 0.6 },
  stone: { radius: 6, damage: 90, crater: 1.6, power: 1.6, force: 14, fire: 0 },
};
const KEG_TINT = 0x7a2a1a;
const STONE_GLOW = new THREE.Color().setRGB(1.9, 0.75, 0.35);     // brighter than white = emissive in PieceRenderer
const _p = new THREE.Vector3();

export class Explosives {
  constructor(game, sandbox) {
    this.game = game;
    this.sb = sandbox;
    this.list = [];                         // { piece, type, fuse (s, -1 = idle), pos (last known), done }
    this._ring = new Array(RING).fill(null);
    this._head = 0; this._len = 0;
    this.detonated = 0;
    this.maxPerFrame = 0;                   // most explosions in one frame (tests)
    this._frameN = 0;
  }

  init() {
    const ev = this.game.events;
    ev?.on?.('explosion', (e) => this._onExplosion(e));
    // the world was rebuilt / reset / the mode changed: the charges are gone without exploding
    for (const name of ['world:built', 'world:reset', 'mode:end', 'mode:start']) ev?.on?.(name, () => this.forget());
  }

  get count() { let n = 0; for (const c of this.list) if (!c.done && c.piece.alive) n++; return n; }
  /** Live charges of a type (caps). */
  countOf(type) { let n = 0; for (const c of this.list) if (!c.done && c.type === type && c.piece.alive) n++; return n; }

  add(piece, type) {
    const c = { piece, type, fuse: -1, pos: new THREE.Vector3().copy(piece.position), done: false, hp0: piece.maxHp };
    piece.sbxCharge = c;
    this.list.push(c);
    return c;
  }

  /** Forget a charge without exploding (sandbox removal). */
  disarm(piece) {
    const c = piece && piece.sbxCharge;
    if (c) { c.done = true; c.fuse = -1; }
  }

  forget() { for (const c of this.list) c.done = true; this.list.length = 0; this._len = 0; this._ring.fill(null); }

  /** Arm a charge's fuse (no-op when already burning). */
  ignite(piece, delay = 0.15) {
    const c = piece && piece.sbxCharge;
    if (!c || c.done || c.fuse >= 0) return false;
    c.fuse = delay + Math.random() * 0.1;
    return true;
  }

  _onExplosion(e) {
    if (!e || !e.pos || !this.list.length) return;
    const r = (e.radius || 3) * 0.9;
    for (const c of this.list) {
      if (c.done || c.fuse >= 0) continue;
      const pos = c.piece.alive ? c.piece.position : c.pos;
      if (pos.distanceToSquared(e.pos) <= r * r) c.fuse = 0.15 + Math.random() * 0.1;
    }
  }

  _queue(c) {
    if (c.queued) return;
    if (this._len >= RING) { this._explode(c); return; }      // full ring: no waiting (never drops a charge)
    c.queued = true;
    this._ring[(this._head + this._len) % RING] = c;
    this._len++;
  }

  update(dt) {
    const L = this.list;
    this._frameN = 0;
    if (!L.length) return;
    for (let i = L.length - 1; i >= 0; i--) {
      const c = L[i];
      if (c.done) { if (!c.queued) { L[i] = L[L.length - 1]; L.pop(); } continue; }
      const p = c.piece;
      if (p.alive) {
        c.pos.copy(p.position);
        if (c.fuse < 0 && (p.burning > 0 || p.hp < c.hp0 * 0.6)) c.fuse = 0.15 + Math.random() * 0.1;
      } else if (c.fuse < 0) {
        // shattered / cut / crumbled by damage: goes off at once. Removed without a hit (debris clear, eviction): quiet
        if (p.hp < c.hp0 || p.cutStamp > 0 || p.burning > 0 || this.game.time.now - p.lastImpactT < 0.5) c.fuse = 0.05;
        else { c.done = true; continue; }
      }
      if (c.fuse >= 0 && !c.queued) { c.fuse -= dt; if (c.fuse <= 0) this._queue(c); }
    }
    let k = PER_FRAME;
    while (this._len > 0 && k-- > 0) {
      const c = this._ring[this._head];
      this._ring[this._head] = null;
      this._head = (this._head + 1) % RING; this._len--;
      this._explode(c);
    }
  }

  _explode(c) {
    c.queued = false;
    if (c.done) return;
    c.done = true;
    const g = this.game, P = g.pieces, cfg = CHARGES[c.type] || CHARGES.keg, p = c.piece;
    _p.copy(p.alive ? p.position : c.pos);
    const owner = p.thrower || null;
    if (p.alive) { p.sbxCharge = null; P?.remove?.(p); }
    this.detonated++;
    this._frameN++;
    if (this._frameN > this.maxPerFrame) this.maxPerFrame = this._frameN;
    try {
      g.worldFX?.explode?.(_p, { radius: cfg.radius, damage: cfg.damage, force: cfg.force, crater: cfg.crater, power: cfg.power, owner, fire: cfg.fire || 0 });
    } catch (e) { g.reportError?.('sandbox.explosive', e); }
  }
}

// ------------------------------------------------------------------------------------------------ entries
function chargePiece(ctx, pos, yaw, type) {
  const g = ctx.game, P = g.pieces;
  if (!P || P.__null || typeof P.spawnConvex !== 'function') return null;
  const ex = ctx.sandbox?.explosives;
  const cap = capsFor(ctx.sandbox?.tier).kegs, capStone = 6;
  if (ex && (type === 'stone' ? ex.countOf('stone') >= capStone : ex.count >= cap)) {
    ctx.say?.(T.refused(type === 'stone' ? `爆ぜ石は${capStone}個まで` : `爆発物は${cap}個まで`));
    return null;
  }
  const b = new Builder(g, `sbx.${type}`, pos, yaw, { seed: (ctx.batch * 31 + 7) >>> 0, detail: 1 });
  let p;
  if (type === 'stone') {
    b.tag('blast-stone');
    const pts = sphere(0.45, 20), arr = new Float32Array(pts.length);
    for (let i = 0; i < pts.length; i += 3) { arr[i] = pts[i]; arr[i + 1] = pts[i + 1] * 0.8 + 0.37; arr[i + 2] = pts[i + 2]; }
    p = b.hull(arr, 'stone', STONE_GLOW, { pattern: PAT.CRYSTAL });
    if (p) b.glowAt(p, { halo: 0.7, pool: 1.6, strength: 0.6 });
  } else {
    b.tag('powder-keg');
    p = b.hull(barrelPts(0, 0.95, 0.36), 'wood', b.col(KEG_TINT, 0.05), { pattern: PAT.BARREL });
  }
  const st = b.finish();
  if (!p) { P.removeStructure?.(st); return null; }
  p.hp = p.maxHp = type === 'stone' ? 70 : 45;          // a solid hit, a cut, a fire or a nearby blast sets it off
  st.sbx = ctx.batch;
  ex?.add(p, type);
  return st;
}

function removeCharge(ctx, ref) {
  const ex = ctx.sandbox?.explosives;
  if (ex && ref && ref.pieces instanceof Set) for (const p of ref.pieces) ex.disarm(p);
  removeToy(ctx, ref);
}

const _row = new THREE.Vector3();
export function registerExplosives(reg) {
  if (reg.get('core:exp.row')) return;
  const common = { cat: 'object', sub: 'explosive', source: 'custom', uses: ['count'], net: 'pieces', override: true, remove: removeCharge };
  reg.register({
    ...common, id: 'core:exp.keg', name: '火薬樽', glyph: '爆', desc: '叩く・斬る・燃やす・近くの爆発で爆発する樽',
    footprint: { shape: 'disc', r: 0.4, h: 1 }, cost: { pieces: 1 },
    place: { snap: 'ground', face: 'away', front: '+z', pad: 'nature', maxCount: 6 },
    spawn: (ctx, pos, yaw) => chargePiece(ctx, pos, yaw, 'keg'),
  });
  reg.register({
    ...common, id: 'core:exp.stone', name: '爆ぜ石', glyph: '炸', desc: '赤く光る石。大きな爆発で地面をえぐる',
    footprint: { shape: 'disc', r: 0.45, h: 0.8 }, cost: { pieces: 1 },
    place: { snap: 'ground', face: 'away', front: '+z', pad: 'nature', maxCount: 6 },
    spawn: (ctx, pos, yaw) => chargePiece(ctx, pos, yaw, 'stone'),
  });
  reg.register({
    ...common, id: 'core:exp.row', name: '火薬樽の列', glyph: '連', desc: '火薬樽6つを1.6 m おきに一列に並べる',
    footprint: { shape: 'box', sx: 0.8, sz: 8.8, h: 1 }, cost: { pieces: 6 },
    place: { snap: 'ground', face: 'away', front: '+z', pad: 'nature', maxCount: 4 },
    spawn: (ctx, pos, yaw) => {
      const t = ctx.game.terrain, out = [];
      for (let i = 0; i < 6; i++) {
        const z = (i - 2.5) * 1.6;
        _row.set(Math.sin(yaw) * z + pos.x, pos.y, Math.cos(yaw) * z + pos.z);
        if (t) { if (!t.inside(_row.x, _row.z) || t.isWater(_row.x, _row.z)) continue; _row.y = t.heightAt(_row.x, _row.z); }
        const st = chargePiece(ctx, _row, yaw, 'keg');
        if (st) out.push(st);
      }
      return out.length ? out : null;
    },
  });
}
void SBX;
