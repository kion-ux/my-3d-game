// Strikes (package G6, design gore.md 2.7): how a weapon / blade hit reaches a body: contact part, edge alignment,
// cut plane, outcome table (limb off / death cut / wound / stab / bruise).
// STUB created by G1. G6 fills strike(); game.gore.strike(target, opts) resets the reused result object `out`
// ({ cut, lethal, parts: number[], wound, point }) and passes it here. Thresholds live in Gore.js TUNE.strike
// (gore.tune.strike).
export class Strike {
  constructor(game, gore) { this.game = game; this.gore = gore; }
  init(gore) {}
  /** opts: { kind 'slash'|'stab'|'blunt', a, b, pa, pb, dir, speed, axis, flat, sharp, damage, owner, authority, model } */
  strike(target, opts, out) {}
}
