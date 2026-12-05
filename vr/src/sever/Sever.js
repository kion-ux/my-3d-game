// STUB (SEVER engineer replaces this). Dismemberment system: slices baked character meshes and chunk actors like buildings.
// API: docs/CONTRACTS.md §15.
export class Sever {
  constructor(game) { this.game = game; }
  init() {}
  cutBaked() { return []; }
  cutAvatar() { return []; }
  severLimb() { return null; }
  cutAt() { return 0; }
  handleCut() { return null; }
  clear() {}
  stats() { return { pieces: 0, tris: 0, drawCalls: 0, ms: 0 }; }
  update() {}
  postStep() {}
}
