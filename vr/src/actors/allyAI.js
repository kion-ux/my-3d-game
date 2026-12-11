// Shared targeting for summoned allies (wolf, drake, spirit knight).

/**
 * Nearest hostile for a summoned ally: Actor.findTarget semantics (3D distance within def.sight, the current target kept
 * unless another is clearly closer: its distance counts x0.6 squared), but invulnerable combatants are skipped (a player
 * in spawn protection, in the title sandbox or in a duel countdown: hits on them do nothing, and a summon slashing at
 * one ignored the enemy beside it). skip(c, actor) may reject more (module-level function: no per-call closure).
 * Sets actor.target / actor.targetDist (horizontal) and returns the target or null.
 */
export function allyTarget(a, skip = null) {
  const g = a.game, sight = a.def.sight;
  let best = null, bd = sight * sight;
  const list = g.combatants();
  for (let i = 0; i < list.length; i++) {
    const c = list[i];
    if (c === a || !c.alive || c.noTarget || c.invulnerable || !g.isHostile(a, c)) continue;
    if (skip && skip(c, a)) continue;
    let d = c.position.distanceToSquared(a.position);
    if (c === a.target) d *= 0.6;
    if (d < bd) { bd = d; best = c; }
  }
  a.target = best;
  a.targetDist = best ? Math.hypot(best.position.x - a.position.x, best.position.z - a.position.z) : Infinity;
  return best;
}

/** True while c can still be fought (committed attacks keep their prey while this holds). */
export function stillPrey(a, c) {
  return !!(c && c.alive && !c.noTarget && !c.invulnerable && a.game.isHostile(a, c));
}
