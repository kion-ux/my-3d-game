// STUB (modes agent).
export class Modes {
  constructor(game) { this.game = game; this.current = null; }
  init() {}
  start(id, opts = {}) { this.current = { id }; this.game.events.emit('mode:start', { mode: this.current }); }
  update(dt) {}
  allowsAutoRespawn() { return true; }
  spawnPointFor(c) { return null; }
}
