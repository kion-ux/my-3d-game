// World layout registry (sandbox design 2.1.1): a layout is one map of the classic 128 m window - its terrain
// (genMap), its blueprint instances (populate) and its spawn data (points). WorldGen.build(seed) builds the layout
// named by worldgen.layout; worldgen.setLayout(id) selects one ('village' is registered by WorldGen.js itself, the
// colosseum 'arena' by ./arena.js; mods register '<modId>:<name>').
//
// WorldLayout = {
//   id:      'village' | 'arena' | '<modId>:<name>'   (<= 24 chars of [a-z0-9_:.-])
//   name:    Japanese display name ('はじまりの村', '闘技場')       glyph: one kanji for cards ('村', '闘')
//   genMap(seed, N, half) -> map   { N, half, H (Float32Array heights), S (Uint8Array soil ids), G (grass 0..1),
//                                    T (tint, -1 = keep the terrain's own) } on the (N x N) vertex grid, x = ix - half
//   populate(gen, map)             fill gen.instances (+ gen._plan, gen.anchors, gen.info); may edit map (pads, paint)
//   points(gen, P) -> LayoutPoints P(x, z, yaw) = a Vector3 on the built terrain with .yaw
//   info:    { buildings: boolean, water: boolean, floorY: number, maxDig: number }
// }
// LayoutPoints = { player, duel: [2], pveEnemy: [], online: [], gates: [], center, floorR, dojo | null, title | null }
// (every point a Vector3 with .yaw; yaw 0 looks toward -Z).
export const LAYOUTS = new Map();

const ID_RE = /^[a-z0-9_:.-]{1,24}$/;

/** Register (or replace) a layout. Returns true when accepted. */
export function registerLayout(def) {
  if (!def || typeof def !== 'object' || !ID_RE.test(def.id || '')) { console.warn('[layouts] bad layout id', def && def.id); return false; }
  for (const k of ['genMap', 'populate', 'points']) {
    if (typeof def[k] !== 'function') { console.warn(`[layouts] ${def.id}: ${k} must be a function`); return false; }
  }
  def.name = String(def.name || def.id);
  def.glyph = String(def.glyph || def.name.charAt(0));
  def.info = Object.assign({ buildings: true, water: true, floorY: 0, maxDig: 1.2 }, def.info || {});
  LAYOUTS.set(def.id, def);
  return true;
}

export function getLayout(id) { return LAYOUTS.get(id) || null; }

/** Ids of the registered layouts, in registration order. */
export function layoutIds() { const ids = [...LAYOUTS.keys()]; ids.sort((a, b) => (b === 'village') - (a === 'village')); return ids; }

/** Remove a layout (mods unloading). The built-in ones cannot be removed. */
export function unregisterLayout(id) { return id !== 'village' && id !== 'arena' ? LAYOUTS.delete(id) : false; }
