// ============================================================
// レンダラ管理: WebGL 設定 / 品質ティア / リサイズ
// ============================================================
import * as THREE from 'three';
import { PostFX } from './PostFX.js';

export const QUALITY = {
  high: { dpr: 1.75, shadow: 2048, shadowType: THREE.PCFSoftShadowMap, particles: 1.0, aniso: 8, cascades: true },
  mid: { dpr: 1.25, shadow: 1536, shadowType: THREE.PCFShadowMap, particles: 0.7, aniso: 4, cascades: false },
  low: { dpr: 0.9, shadow: 1024, shadowType: THREE.BasicShadowMap, particles: 0.4, aniso: 1, cascades: false },
};

export class Renderer {
  constructor(canvas, quality = 'mid') {
    this.canvas = canvas;
    this.quality = quality;
    const gl = new THREE.WebGLRenderer({
      canvas, antialias: false, alpha: false, powerPreference: 'high-performance',
      stencil: false, depth: true,
    });
    gl.outputColorSpace = THREE.SRGBColorSpace;
    gl.toneMapping = THREE.NoToneMapping;  // 合成シェーダ側で ACES を掛ける
    gl.shadowMap.enabled = true;
    gl.shadowMap.type = QUALITY[quality].shadowType;
    gl.shadowMap.autoUpdate = true;
    gl.setClearColor(0x05060a, 1);
    gl.debug.checkShaderErrors = true;
    this.gl = gl;
    this.maxAniso = gl.capabilities.getMaxAnisotropy();

    this.post = new PostFX(gl, quality);
    this.size = new THREE.Vector2();
    this._resize();
    window.addEventListener('resize', () => this._resize());
    this._frames = 0; this._acc = 0; this.fps = 60;
    this._autoScale = true;
    this._dprScale = 1;
  }

  get preset() { return QUALITY[this.quality]; }

  setQuality(q) {
    if (!QUALITY[q]) return;
    this.quality = q;
    this.gl.shadowMap.type = QUALITY[q].shadowType;
    this.gl.shadowMap.needsUpdate = true;
    this.post.setQuality(q);
    this._dprScale = 1;
    this._resize();
  }

  _resize() {
    const w = window.innerWidth, h = window.innerHeight;
    const dpr = Math.min(window.devicePixelRatio || 1, this.preset.dpr) * this._dprScale;
    this.size.set(w, h);
    this.gl.setPixelRatio(dpr);
    this.gl.setSize(w, h, false);
    this.post.setSize(w, h, dpr);
    this.onResize?.(w, h);
  }

  /** 動的解像度: 重い時は自動で下げる */
  _adapt(dt) {
    if (!this._autoScale) return;
    this._acc += dt; this._frames++;
    if (this._acc < 1.2) return;
    this.fps = this._frames / this._acc;
    this._acc = 0; this._frames = 0;
    let changed = false;
    if (this.fps < 42 && this._dprScale > 0.62) { this._dprScale = Math.max(0.62, this._dprScale - 0.14); changed = true; }
    else if (this.fps > 58 && this._dprScale < 1) { this._dprScale = Math.min(1, this._dprScale + 0.07); changed = true; }
    if (changed) this._resize();
  }

  render(scene, camera, time, dt) {
    this.gl.setRenderTarget(this.post.target);
    this.gl.clear();
    this.gl.render(scene, camera);
    this.post.render(time);
    this.gl.setRenderTarget(null);
    this._adapt(dt);
  }
}
