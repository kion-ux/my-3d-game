// STUB (owned by the world-visuals agent): replace with the real implementation per docs/CONTRACTS.md.
import * as THREE from 'three';
export class Sky {
  constructor(game) { this.game = game; this.mood = 'day'; }
  init(scene) {
    this.hemi = new THREE.HemisphereLight(0xcfe6ff, 0x4a5a35, 1.6); scene.add(this.hemi);
    this.sun = new THREE.DirectionalLight(0xfff1d6, 2.2); this.sun.position.set(30, 60, 20); scene.add(this.sun);
  }
  setMood(name, seconds = 2) { this.mood = name; }
  flash(color, intensity = 1) {}
  update(dt) {}
}
