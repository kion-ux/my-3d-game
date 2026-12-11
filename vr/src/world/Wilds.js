// Wild camps (open world roam): roaming enemy packs living at camps, with cooldowns and leash state that survive
// mode changes (a persistent system, not a mode member). Stub registered by WP1 so Game.js wires it once; the
// behaviour lands with WP11 (host-only online with WP13).
// Contract: init(scene), update(gdt) (game time, after the modes), clear(), lastMs.
export class Wilds {
  constructor(game) {
    this.game = game;
    this.lastMs = 0;
  }

  init() {}

  update(dt) { void dt; }

  clear() {}
}
