// Far view (open world): far terrain from the macro map, landmark proxies, far tree impostors. Stub registered by
// WP1 so Game.js wires it once; the content lands with WP9.
// Contract: init(scene), update(dt) (real dt, right after the terrain and the world system), clear(), lastMs.
export class Far {
  constructor(game) {
    this.game = game;
    this.lastMs = 0;
  }

  init() {}

  update(dt) { void dt; }

  clear() {}
}
