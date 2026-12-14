// Shared targeting for summoned allies (wolf, drake, spirit knight, and every newer summon), order-aware
// (src/actors/allyOrders.js), plus the DECOY registry read by every actor's target choice (Actor.findTarget).
import { get as orderGet, zoneFor } from './allyOrders.js';

/**
 * Decoys: things that are not combatants but that hostile actors pick as targets like one (mirror doubles, lures).
 * A decoy is any object { position (x,y,z), alive, team, noTarget?, invulnerable?, radius?, lure? (distance factor, < 1 =
 * more attractive; default 1), center?, getAimPoint?(out), damage?(amount, type, source, point, dir), applyImpulse?(v) }.
 * Register with addDecoy / removeDecoy (dead decoys are skipped; remove them when they end).
 */
export const decoys = [];
export function addDecoy(d) { if (d && !decoys.includes(d)) decoys.push(d); return d; }
export function removeDecoy(d) { const i = decoys.indexOf(d); if (i >= 0) decoys.splice(i, 1); }

const _zone = { x: 0, z: 0, r: 0 };

/**
 * Nearest hostile for a summoned ally: Actor.findTarget semantics (3D distance within def.sight, the current target kept
 * unless another is clearly closer: its distance counts x0.6 squared), but invulnerable combatants are skipped (a player
 * in spawn protection, in the title sandbox or in a duel countdown: hits on them do nothing, and a summon slashing at
 * one ignored the enemy beside it). skip(c, actor) may reject more (module-level function: no per-call closure).
 * Orders (allyOrders.js): focus returns the ordered target while it can be fought (and skip does not reject it);
 * hold / stay / guard only consider hostiles inside the order's zone. Without an order the result is unchanged.
 * Sets actor.target / actor.targetDist (horizontal) and returns the target or null.
 */
export function allyTarget(a, skip = null) {
  const g = a.game, sight = a.def.sight;
  const o = orderGet(a);
  if (o.kind === 'focus') {
    const f = o.target;
    if (stillPrey(a, f) && !(skip && skip(f, a))) {
      a.target = f;
      a.targetDist = Math.hypot(f.position.x - a.position.x, f.position.z - a.position.z);
      return f;
    }
  }
  const zoned = o.kind !== 'follow' && o.kind !== 'focus' && zoneFor(a, _zone);
  let best = null, bd = sight * sight;
  const list = g.combatants();
  for (let i = 0, n = list.length + decoys.length; i < n; i++) {
    const c = i < list.length ? list[i] : decoys[i - list.length];
    if (c === a || !c.alive || c.noTarget || c.invulnerable || !g.isHostile(a, c)) continue;
    if (skip && skip(c, a)) continue;
    if (zoned) {
      const zx = c.position.x - _zone.x, zz = c.position.z - _zone.z, zr = _zone.r + (c.radius || 0.4);
      if (zx * zx + zz * zz > zr * zr) continue;
    }
    let d = c.position.distanceToSquared ? c.position.distanceToSquared(a.position) : dist2(c.position, a.position);
    if ((c.status && c.status.veil > 0 && d > 16) || (a.status && a.status.blind > 0 && d > 9)) continue;   // spell veil 4 m / blind 3 m
    if (c === a.target) d *= 0.6;
    if (i >= list.length) d *= c.lure ?? 1;
    if (d < bd) { bd = d; best = c; }
  }
  a.target = best;
  a.targetDist = best ? Math.hypot(best.position.x - a.position.x, best.position.z - a.position.z) : Infinity;
  return best;
}
/** Alias named after the design (allyOrders "targetFor"): order-aware target choice for an ally. */
export const targetFor = allyTarget;

function dist2(p, q) { const x = p.x - q.x, y = p.y - q.y, z = p.z - q.z; return x * x + y * y + z * z; }

/** True while c can still be fought (committed attacks keep their prey while this holds). */
export function stillPrey(a, c) {
  return !!(c && c.alive && !c.noTarget && !c.invulnerable && a.game.isHostile(a, c));
}

/** May a committed attack keep its prey c under the current order (false when a different focus target was ordered)? */
export function keepPrey(a, c) {
  const o = orderGet(a);
  if (o.kind === 'focus' && o.target && o.target !== c && stillPrey(a, o.target)) return false;
  return stillPrey(a, c);
}
