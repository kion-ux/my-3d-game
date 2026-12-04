// STUB (worldgen agent).
export class WorldGen {
  constructor(game) { this.game = game; this.spawnPoints = []; }
  init() {}
  async build(seed) { const t = this.game.terrain; t.generate(t.defaultGenerator(seed)); }
  spawnBlueprint(name, pos, yaw = 0, opts = {}) { return null; }
  reset() {}
}
