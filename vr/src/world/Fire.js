// STUB (world-visuals agent).
export class Fire {
  constructor(game) { this.game = game; this.enabled = true; this.burningCount = 0; }
  init(scene) {}
  ignite(pos, radius, intensity = 1, owner = null) {}
  extinguish(pos, radius) {}
  intensityAt(x, z) { return 0; }
  clear() {}
  update(dt) {}
}
