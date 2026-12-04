// STUB (music agent). Adaptive procedural soundtrack.
export class Music {
  constructor(game) { this.game = game; this.intensity = 0; }
  init() {}
  setScene(name, opts = {}) {}
  setIntensity(v) { this.intensity = v; }
  stinger(name) {}
  update(dt) {}
}
