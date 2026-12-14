// Wounds on living bodies (package G6, design gore.md 2.8): 'slash' | 'stab' | 'burn' | 'bruise' | smear, uniform slots
// evaluated in the avatar shader in bind space; blood on held weapons (bloodyWeapon) and the blood flick.
// STUB created by G1: documented no-ops. G6 fills this file in; keep the signatures (game.gore delegates to them and
// already checks cfg.wound / cfg.blood before calling).
export class Wounds {
  constructor(game, gore) { this.game = game; this.gore = gore; }
  init(gore) {}
  update(dt) {}
  /** Returns true when a wound was placed on target (a combatant with an avatar). */
  wound(target, kind, worldPoint, worldDir, size) { return false; }
  /** Blood on one body part of target (e.g. the hands after a close cut). */
  smear(target, part, amount) {}
  /** amount 0..1 added to the held model's blood level (model.userData.blood). */
  bloodyWeapon(model, amount) {}
  clear(what) {}
  /** Add out.wounds (wound slots in use). */
  stats(out) {}
  setLevel(level, prev) {}
}
