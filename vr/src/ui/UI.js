// STUB (ui agent).
export class UI {
  constructor(game) { this.game = game; }
  init(scene) {}
  isMenuOpen() { return false; }
  toast(text, seconds = 2) {}
  banner(title, subtitle = '', seconds = 2.5) {}
  setObjective(text) {}
  showMainMenu() {}
  hideMenu() {}
  update(dt) {}
  lateUpdate(dt) {}
}
