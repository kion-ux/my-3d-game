// Ally orders: what a summoner's creatures do (docs/CONTRACTS.md "Ally orders"). Pure module (no three.js, no game
// imports) so it runs in node unit tests. Read by src/actors/allyAI.js (target choice) and by every summon's AI
// (anchor / leash / slot); the existing summons (wolf, drake, spirit knight) behave exactly as before while no order is
// set ('follow' is the default and changes nothing).
//
//   follow  default: heel near the summoner, fight what the creature would fight anyway
//   hold    keep to a point (the summoner's feet when ordered, or opts.point) and fight only hostiles within
//           opts.radius (default 9 m) of it; return to it when the area is clear
//   stay    like hold with a small zone (3.5 m): stand still, defend only against what comes close
//   guard   stay near the summoner and fight only hostiles within opts.radius (default 7 m) of the summoner
//   focus   attack opts.target (any range, leash ignored) while it can be fought; afterwards behaves as follow
//
// An order is set per summoner (all its creatures) or per actor (setFor: overrides the summoner's order; sandbox squads,
// mods). Setting an order pokes the summoner's creatures (thinkT = 0, focus target assigned) so the switch shows on the
// next frame (< 0.2 s). No allocation after the first order of a summoner / actor.

export const ORDER_KINDS = Object.freeze(['follow', 'hold', 'stay', 'guard', 'focus']);
export const ORDER_RADIUS = Object.freeze({ follow: 0, hold: 9, stay: 3.5, guard: 7, focus: 0 });
/** Follow ring: first 6 creatures at 2.2 m, the next 6 at 3.0 m, then 3.8 m ... (behind the summoner). */
export const SLOT_RING = 2.2, SLOT_STEP = 0.8, SLOT_PER_RING = 6;

const DEFAULT = Object.freeze({ kind: 'follow', target: null, point: null, radius: 0, anchor: null, version: 0 });
const bySummoner = new WeakMap();
const byActor = new WeakMap();
const slotIdx = new WeakMap();
let version = 0;

function makeRec() {
  const point = { x: 0, y: 0, z: 0 };
  // anchor: what the AI follows for hold / stay (looks like a combatant to followTarget code: position + alive)
  return { kind: 'follow', target: null, point, radius: 0, anchor: { position: point, alive: true, isOrderAnchor: true, yaw: 0 }, version: 0, nextSlot: 0, by: null };
}

function fill(rec, kind, opts, who) {
  rec.kind = kind;
  rec.target = kind === 'focus' ? opts.target : null;
  rec.radius = opts.radius ?? ORDER_RADIUS[kind];
  if (kind === 'hold' || kind === 'stay') {
    const p = opts.point || (who && who.position);
    if (p) { rec.point.x = p.x; rec.point.y = p.y; rec.point.z = p.z; }
    rec.anchor.yaw = typeof opts.yaw === 'number' ? opts.yaw : 0;
  }
  rec.version = ++version;
  return rec;
}

function valid(kind, opts) {
  if (!ORDER_KINDS.includes(kind)) return false;
  if (kind === 'focus' && !(opts.target && opts.target.position)) return false;
  return true;
}

/** Creatures of a summoner (alive, not puppets / mounted bodies) from opts.actors or summoner.game.actors.list. */
function eachOwned(summoner, opts, fn) {
  const list = opts.actors || summoner?.game?.actors?.list;
  if (!Array.isArray(list)) return;
  for (let i = 0; i < list.length; i++) {
    const a = list[i];
    if (a && a.summoner === summoner && a.alive && !a.puppet && !a.mounted && !a.morphHost) fn(a);
  }
}

function poke(a, rec) {
  if (!a) return;
  a.thinkT = 0;
  if (rec.kind === 'focus' && rec.target && rec.target.alive !== false && !rec.target.invulnerable && !rec.target.noTarget) {
    a.target = rec.target;
    a.targetDist = Math.hypot(rec.target.position.x - a.position.x, rec.target.position.z - a.position.z);
  } else if (rec.kind !== 'focus' && a.target && rec.radius > 0 && !inZone(a, a.target)) {
    a.target = null; a.targetDist = Infinity;
  }
}

/**
 * Order every creature of `summoner`. kind: ORDER_KINDS; opts: { target (focus), point {x,y,z} (hold / stay; default the
 * summoner's feet), radius (m), yaw, actors (list to poke; default summoner.game.actors.list) }.
 * Returns the order record, or null when the order is invalid (unknown kind, focus without a target).
 */
export function set(summoner, kind, opts = {}) {
  if (!summoner || !valid(kind, opts)) return null;
  let rec = bySummoner.get(summoner);
  if (!rec) { rec = makeRec(); rec.by = summoner; bySummoner.set(summoner, rec); }
  fill(rec, kind, opts, summoner);
  eachOwned(summoner, opts, (a) => { if (!byActor.has(a)) poke(a, rec); });
  return rec;
}

/** Order one creature (overrides its summoner's order until clearFor). Same opts as set (point defaults to the actor). */
export function setFor(actor, kind, opts = {}) {
  if (!actor || !valid(kind, opts)) return null;
  let rec = byActor.get(actor);
  if (!rec) { rec = makeRec(); rec.by = actor.summoner || null; byActor.set(actor, rec); }
  fill(rec, kind, opts, actor);
  poke(actor, rec);
  return rec;
}

/** Back to the default (follow) for the summoner's creatures. */
export function clear(summoner) {
  const rec = bySummoner.get(summoner);
  if (rec) { fill(rec, 'follow', {}, summoner); eachOwned(summoner, {}, (a) => { a.thinkT = 0; }); }
}
export function clearFor(actor) { if (byActor.delete(actor) && actor) actor.thinkT = 0; }

/** The summoner's own order record (or the default). */
export function orderOf(summoner) { return (summoner && bySummoner.get(summoner)) || DEFAULT; }

/**
 * The order an actor obeys: { kind, target, point, radius, anchor, version }. A focus whose target can no longer be
 * fought reverts to follow. Never null (DEFAULT is follow).
 */
export function get(actor) {
  if (!actor) return DEFAULT;
  const rec = byActor.get(actor) || (actor.summoner && bySummoner.get(actor.summoner));
  if (!rec) return DEFAULT;
  if (rec.kind === 'focus') {
    const t = rec.target;
    if (!t || t.alive === false || t.disposed) fill(rec, 'follow', {}, null);
  }
  return rec;
}

/** Kind of the order the actor obeys ('follow' by default). */
export function kindOf(actor) { return get(actor).kind; }

/**
 * What the creature keeps close to: the summoner (follow / guard / focus; null if it is gone) or the order's anchor
 * (hold / stay: { position, alive: true, isOrderAnchor: true }). Drop-in for the summons' followTarget().
 */
export function anchorFor(actor) {
  const o = get(actor);
  if (o.kind === 'hold' || o.kind === 'stay') return o.anchor;
  const s = actor && actor.summoner;
  return s && s.alive !== false && !s.disposed ? s : null;
}

/** Leash (m) for chasing a target, given the type's default: focus ignores it, guard / hold / stay shorten it. */
export function leashFor(actor, def) {
  const o = get(actor);
  if (o.kind === 'focus' && o.target) return Infinity;
  if (o.kind === 'guard') return Math.min(def, o.radius + 2);
  if (o.kind === 'hold' || o.kind === 'stay') return Math.min(def, o.radius + 4);
  return def;
}

/** Engagement zone of the order: center (x, z) + radius, written into out; false when unrestricted (follow / focus). */
export function zoneFor(actor, out) {
  const o = get(actor);
  if (o.kind === 'hold' || o.kind === 'stay') { out.x = o.point.x; out.z = o.point.z; out.r = o.radius; return true; }
  if (o.kind === 'guard') {
    const s = actor.summoner;
    if (!s || !s.position) return false;
    out.x = s.position.x; out.z = s.position.z; out.r = o.radius; return true;
  }
  return false;
}

/** Is c inside the actor's engagement zone (always true without a zone)? */
const _z = { x: 0, z: 0, r: 0 };
export function inZone(actor, c) {
  if (!c || !c.position || !zoneFor(actor, _z)) return true;
  const dx = c.position.x - _z.x, dz = c.position.z - _z.z, r = _z.r + (c.radius || 0.4);
  return dx * dx + dz * dz <= r * r;
}

/** The focus target the actor must attack, or null. */
export function focusOf(actor) {
  const o = get(actor);
  return o.kind === 'focus' ? o.target : null;
}

/**
 * Formation slot of a creature around its anchor, written into out {x, y, z} (returned). Follow / guard / focus: rings
 * behind the summoner (SLOT_RING + SLOT_STEP per ring, SLOT_PER_RING per ring, 0.6 rad apart); hold / stay: a full
 * circle around the point (golden-angle spacing). The index is stable per creature (first come, first served).
 */
export function slotFor(actor, out) {
  const o = get(actor), anchor = anchorFor(actor);
  if (!anchor) { out.x = actor.position.x; out.y = actor.position.y; out.z = actor.position.z; return out; }
  let i = slotIdx.get(actor);
  if (i === undefined) {
    const rec = byActor.get(actor) || (actor.summoner && bySummoner.get(actor.summoner));
    if (rec) i = rec.nextSlot++;
    else { const s = actor.summoner; let r = s && bySummoner.get(s); if (s && !r) { r = makeRec(); r.by = s; bySummoner.set(s, r); } i = r ? r.nextSlot++ : 0; }
    slotIdx.set(actor, i);
  }
  const ring = (i / SLOT_PER_RING) | 0, k = i % SLOT_PER_RING;
  const R = SLOT_RING + SLOT_STEP * ring;
  let a;
  if (o.kind === 'hold' || o.kind === 'stay') a = i * 2.39996 + (o.anchor.yaw || 0);
  else {
    const g = anchor.game, yaw = typeof anchor.yaw === 'number' ? anchor.yaw : (g && g.player === anchor && g.rig ? g.rig.headYaw || 0 : 0);
    // forward of a yaw is (-sin, -cos); behind it is (+sin, +cos) = angle yaw measured like (sin a, cos a)
    a = yaw + (k - (SLOT_PER_RING - 1) / 2) * 0.6 + (ring & 1 ? 0.3 : 0);
  }
  const p = anchor.position;
  out.x = p.x + Math.sin(a) * R; out.y = p.y; out.z = p.z + Math.cos(a) * R;
  return out;
}

/** Monotonic counter of order changes (tests / UI). */
export function orderVersion() { return version; }
