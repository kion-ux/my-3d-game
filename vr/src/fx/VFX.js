// STUB (fx agent).
export class VFX {
  constructor(game) { this.game = game; }
  init(scene) {}
  beam(from, to, opts = {}) {}
  trail(opts = {}) { return { push() {}, end() {}, alive: false }; }
  ring(pos, normal, opts = {}) {}
  runeCircle(pos, normal, radius, life = 1, color = 0xff5040) { return { kill() {} }; }
  flash(pos, color, radius = 1, life = 0.2) {}
  light(pos, color, intensity = 20, life = 0.3) {}
  telegraph(pos, radius, life = 1, color = 0xff3020) { return { kill() {} }; }
  floatText(pos, text, color = '#fff', size = 0.25) {}
  clear() {}
  update(dt, realDt) {}
}
