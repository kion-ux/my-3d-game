// STUB (fx agent).
const NULL_HANDLE = { stop() {}, setPosition() {}, setVolume() {}, setPitch() {} };
export class Audio {
  constructor(game) { this.game = game; }
  init() {}
  unlock() {}
  play(name, pos = null, opts = {}) { return NULL_HANDLE; }
  setMasterVolume(v) {}
  update(dt) {}
}
