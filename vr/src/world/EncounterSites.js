// Encounter sites (open world roam): shrines, colosseum, lairs, stones... start their encounter when the player
// walks in; discovery and region lookup. A persistent system (survives mode changes). Stub registered by WP1 so
// Game.js wires it once; the behaviour lands with WP11.
// Contract: init(scene), update(gdt) (game time, after the modes), clear(), lastMs.
export class EncounterSites {
  constructor(game) {
    this.game = game;
    this.lastMs = 0;
  }

  init() {}

  update(dt) { void dt; }

  clear() {}
}
