// STUB (world-visuals agent).
export class Water {
  constructor(game) { this.game = game; }
  init(scene) {}
  isWater(x, z) { return this.game.terrain.isWater(x, z); }
  levelAt(x, z) { return this.isWater(x, z) ? this.game.terrain.waterLevel : -Infinity; }
  freeze(pos, radius, owner) {}
  melt(pos, radius) {}
  splash(pos, size = 1) {}
  disturb(pos, radius) {}
  update(dt) {}
}
