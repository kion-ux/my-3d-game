// H5 — world queries for spells (pieces by material, projectiles in range, "is it metal?") + the resonance table.
//
//   forEachPiece(game, pos, r, cb(piece, dist), { material, dynamic = true, static = true, max = Infinity, metal })
//        -> count visited. material: a name ('iron'), an array / Set of names, or a predicate(materialName, piece).
//        metal: true = only metal pieces (metalOf). Nearest first is NOT guaranteed (spatial hash order); with `max`
//        the first max matches are visited. cb may return false to stop. No allocation per call.
//   forEachProjectile(game, pos, r, cb(p, dist), { owner (skip this owner's), hostileTo (combatant: only projectiles
//        whose owner is hostile to it), parked = false }) -> count. Uses projectiles.list (live).
//   metalOf(thing) -> true for iron pieces that are not rusted, pieces flagged piece.metal, combatants flagged
//        c.metal / def.metal (armoured knights) or with the 'magnet' status (H3) or an 'iron_skin' buff flag
//        (c.ironSkin), projectiles flagged p.metal / p.data.metal. A rusted piece (piece.rusted) never counts.
//   MATERIAL_PITCH { ice 1, glass 2, crystal 2, stone 3, brick 4, plaster 5, wood 6, reed 6, thatch 6, plank 7, iron 8 }
//   pitchOf(materialOrPiece) -> 1..8 (0 = no pitch: leaves / earth / unknown)
//   pitchMatch(note, materialOrPiece, tol = 0) -> true when the material's pitch is within tol of note
// Pure parts (pitchOf, pitchMatch, metalOf, matchMaterial) are unit tested.
export const MATERIAL_PITCH = Object.freeze({ ice: 1, glass: 2, crystal: 2, stone: 3, slate: 3, brick: 4, tile: 4, plaster: 5, wood: 6, reed: 6, thatch: 6, shingle: 6, plank: 7, iron: 8 });

function matName(m) { return typeof m === 'string' ? m : m?.material?.name ?? m?.name ?? null; }

export function pitchOf(m) { const n = matName(m); return (n && MATERIAL_PITCH[n]) || 0; }
export function pitchMatch(note, m, tol = 0) { const p = pitchOf(m); return p > 0 && Math.abs(p - note) <= tol; }

/** Material filter test (string | array | Set | predicate | null). */
export function matchMaterial(filter, piece) {
  if (!filter) return true;
  const n = piece.material?.name;
  if (typeof filter === 'string') return n === filter;
  if (typeof filter === 'function') return !!filter(n, piece);
  if (filter instanceof Set) return filter.has(n);
  if (Array.isArray(filter)) return filter.indexOf(n) >= 0;
  return true;
}

export function metalOf(t) {
  if (!t) return false;
  if (t.kind === 'piece') return !t.rusted && (t.metal === true || t.material?.name === 'iron');
  if (t.rusted) return false;
  if (t.metal === true || t.ironSkin === true || t.def?.metal === true) return true;
  if (t.status && t.status.magnet > 0) return true;
  if (t.data && t.data.metal === true) return true;
  return false;
}

// forEachInSphere wraps the callback; keep one stable callback per call depth (no closure per call)
const _stack = [];
let _depth = 0;
function frame() {
  let f = _stack[_depth];
  if (!f) {
    f = { cb: null, o: null, n: 0, max: Infinity, stop: false };
    f.visit = (p, d) => {
      if (f.stop || f.n >= f.max || !p.alive) return;
      const o = f.o;
      if (o) {
        if (p.static ? o.static === false : o.dynamic === false) return;
        if (o.material && !matchMaterial(o.material, p)) return;
        if (o.metal && !metalOf(p)) return;
      }
      f.n++;
      if (f.cb(p, d) === false) f.stop = true;
    };
    _stack[_depth] = f;
  }
  return f;
}

export function forEachPiece(game, pos, r, cb, o = null) {
  const pcs = game?.pieces;
  if (!pcs || typeof pcs.forEachInSphere !== 'function') return 0;
  const f = frame(); _depth++;
  f.cb = cb; f.o = o; f.n = 0; f.max = o?.max ?? Infinity; f.stop = false;
  try { pcs.forEachInSphere(pos, r, f.visit); } finally { _depth--; f.cb = null; f.o = null; }
  return f.n;
}

export function forEachProjectile(game, pos, r, cb, o = null) {
  const list = game?.projectiles?.list;
  if (!list) return 0;
  const r2 = r * r;
  let n = 0;
  for (let i = list.length - 1; i >= 0; i--) {
    const p = list[i];
    if (!p || !p.alive) continue;
    if (p.parked && !(o && o.parked)) continue;
    if (o) {
      if (o.owner && p.owner === o.owner) continue;
      if (o.hostileTo && !(p.owner && game.isHostile?.(o.hostileTo, p.owner))) continue;
    }
    const dx = p.pos.x - pos.x, dy = p.pos.y - pos.y, dz = p.pos.z - pos.z, d2 = dx * dx + dy * dy + dz * dz;
    if (d2 > r2) continue;
    n++;
    if (cb(p, Math.sqrt(d2)) === false) break;
  }
  return n;
}
