// game.avatars — realistic human avatars (WIP step a: minimal loader proving the asset route).
import * as THREE from 'three';
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js';

const BASE = `${import.meta.env.BASE_URL}models/char/`;

export class Avatars {
  constructor(game) { this.game = game; this.list = []; this.presets = []; }
  init(scene) { this.scene = scene; }
  async _loadTest() {
    const gltf = await new GLTFLoader().loadAsync(`${BASE}test.glb`);
    const tl = new THREE.TextureLoader();
    const tex = (f, srgb = true) => { const t = tl.load(`${BASE}tex/${f}`); t.flipY = false; if (srgb) t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = 4; return t; };
    const mats = {
      skin: new THREE.MeshLambertMaterial({ map: tex('skin.jpg') }),
      cloth: new THREE.MeshLambertMaterial({ map: tex('cloth.jpg') }),
      eyes: new THREE.MeshLambertMaterial({ map: tex('eyes.png') }),
      hair: new THREE.MeshLambertMaterial({ map: tex('hair.png'), alphaTest: 0.4, side: THREE.DoubleSide }),
      brows: new THREE.MeshLambertMaterial({ map: tex('brows.png'), alphaTest: 0.3, side: THREE.DoubleSide }),
      lashes: new THREE.MeshLambertMaterial({ map: tex('lashes.png'), alphaTest: 0.3, side: THREE.DoubleSide }),
      teeth: new THREE.MeshLambertMaterial({ map: tex('teeth.png'), alphaTest: 0.3 }),
      tongue: new THREE.MeshLambertMaterial({ map: tex('tongue.jpg') }),
    };
    gltf.scene.traverse((o) => { if (o.isSkinnedMesh) { o.material = mats[o.name] || mats.skin; o.frustumCulled = false; } });
    return gltf.scene;
  }
  create(opts = {}) { return null; }
  update(dt, gdt) {}
}
