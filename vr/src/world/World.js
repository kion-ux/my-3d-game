// World system (open world): instance streaming around the player, persistence of edited instances / chunks,
// window guard. Stub registered by WP1 so Game.js wires it once; the streaming itself lands with WP8.
// Contract: init(scene), update(dt) (real dt, runs right after the terrain every frame), clear(), lastMs (CPU ms of
// this frame's streaming work, summed by __game.streamMs()).
export class World {
  constructor(game) {
    this.game = game;
    this.lastMs = 0;
  }

  init() {}

  update(dt) { void dt; }

  /** Forget streamed state (world reset / profile change). */
  clear() {}
}
