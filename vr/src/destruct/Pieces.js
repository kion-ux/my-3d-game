// STUB (destruction agent).
export class Pieces {
  constructor(game) { this.game = game; this.list = []; this.burning = new Set(); }
  init(scene) {}
  createStructure(name) { return { id: 0, name, pieces: new Set() }; }
  finalizeStructure(s) {}
  spawnBox(opts) { return null; }
  spawnConvex(opts) { return null; }
  makeDynamic(piece) {}
  applyImpulseSphere(center, radius, impulse, opts = {}) { return 0; }
  pullSphere(center, radius, strength, dt) {}
  slice(plane, center, radius, opts = {}) { return 0; }
  shatter(piece, point, energy) { return []; }
  damagePiece(piece, amount, type, point) {}
  heatSphere(center, radius, amount) {}
  coldSphere(center, radius, amount) {}
  forEachInSphere(center, radius, cb) {}
  remove(piece) {}
  clearAll() {}
  postStep(dt) {}
  stats() { return { total: 0, dynamic: 0, static: 0 }; }
}
