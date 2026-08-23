// ============================================================
// ポストエフェクト自前パイプライン
//  scene -> HDR RT -> 輝度抽出 -> 3段ダウンサンプル・ブラー -> 合成
//  合成時: ACES風トーンマップ / 集中線ラジアルブラー / 色収差 / 粒状ノイズ / 周辺減光
// ============================================================
import * as THREE from 'three';
import { clamp01, lerp } from '../core/util.js';

const VERT = /* glsl */`
varying vec2 vUv;
void main(){ vUv = uv; gl_Position = vec4(position.xy, 0.0, 1.0); }
`;

const BRIGHT_FRAG = /* glsl */`
precision highp float;
varying vec2 vUv;
uniform sampler2D tDiffuse;
uniform float threshold, softness, intensity;
void main(){
  vec3 c = texture2D(tDiffuse, vUv).rgb;
  float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
  float k = smoothstep(threshold, threshold + softness, l);
  gl_FragColor = vec4(c * k * intensity, 1.0);
}
`;

// 13タップ ダウンサンプル (Call of Duty 方式) — ファイアフライに強い
const DOWN_FRAG = /* glsl */`
precision highp float;
varying vec2 vUv;
uniform sampler2D tDiffuse;
uniform vec2 texel;
vec3 T(vec2 o){ return texture2D(tDiffuse, vUv + o * texel).rgb; }
void main(){
  vec3 a = T(vec2(-2.0, 2.0)), b = T(vec2(0.0, 2.0)), c = T(vec2(2.0, 2.0));
  vec3 d = T(vec2(-2.0, 0.0)), e = T(vec2(0.0, 0.0)), f = T(vec2(2.0, 0.0));
  vec3 g = T(vec2(-2.0,-2.0)), h = T(vec2(0.0,-2.0)), i = T(vec2(2.0,-2.0));
  vec3 j = T(vec2(-1.0, 1.0)), k = T(vec2(1.0, 1.0));
  vec3 l = T(vec2(-1.0,-1.0)), m = T(vec2(1.0,-1.0));
  vec3 o = e * 0.125;
  o += (a + c + g + i) * 0.03125;
  o += (b + d + f + h) * 0.0625;
  o += (j + k + l + m) * 0.125;
  gl_FragColor = vec4(o, 1.0);
}
`;

// 9タップ テントフィルタ アップサンプル
const UP_FRAG = /* glsl */`
precision highp float;
varying vec2 vUv;
uniform sampler2D tDiffuse;
uniform sampler2D tPrev;
uniform vec2 texel;
uniform float radius;
vec3 T(vec2 o){ return texture2D(tDiffuse, vUv + o * texel * radius).rgb; }
void main(){
  vec3 s = T(vec2(-1.0, 1.0)) + T(vec2(0.0, 1.0)) * 2.0 + T(vec2(1.0, 1.0))
         + T(vec2(-1.0, 0.0)) * 2.0 + T(vec2(0.0,0.0)) * 4.0 + T(vec2(1.0, 0.0)) * 2.0
         + T(vec2(-1.0,-1.0)) + T(vec2(0.0,-1.0)) * 2.0 + T(vec2(1.0,-1.0));
  gl_FragColor = vec4(s / 16.0 + texture2D(tPrev, vUv).rgb, 1.0);
}
`;

const COMPOSITE_FRAG = /* glsl */`
precision highp float;
varying vec2 vUv;
uniform sampler2D tDiffuse;
uniform sampler2D tBloom;
uniform float uBloom;      // ブルーム強度
uniform float uExposure;
uniform float uRadial;     // 集中線ブラー量
uniform vec2  uRadialCenter;
uniform float uCA;         // 色収差
uniform float uVignette;
uniform float uGrain;
uniform float uTime;
uniform float uSat;
uniform vec3  uTint;
uniform float uTintAmt;
uniform float uDesat;      // 瀕死時のモノクロ寄せ
uniform vec2  uInvert;     // x: 反転量 (被弾/居合演出)

// ACES filmic (Narkowicz 近似)
vec3 aces(vec3 x){
  const float a = 2.51, b = 0.03, c = 2.43, d = 0.59, e = 0.14;
  return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}
float hash(vec2 p){ return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }

void main(){
  vec2 uv = vUv;
  vec2 dir = uv - uRadialCenter;
  float distC = length(dir);

  // --- 色収差: 画面端ほど強く ---
  float ca = uCA * (0.25 + distC * distC * 2.2);
  vec2 caOff = dir * ca * 0.02;

  vec3 col;
  if (uRadial > 0.001) {
    // --- ラジアル(集中線)ブラー: 中心から放射状に 8 タップ ---
    vec3 acc = vec3(0.0);
    float wsum = 0.0;
    for (int i = 0; i < 8; i++) {
      float t = float(i) / 7.0;
      float s = 1.0 - t * uRadial * 0.14 * min(1.0, distC * 2.2);
      vec2 suv = uRadialCenter + dir * s;
      float w = 1.0 - t * 0.55;
      acc.r += texture2D(tDiffuse, suv + caOff).r * w;
      acc.g += texture2D(tDiffuse, suv).g * w;
      acc.b += texture2D(tDiffuse, suv - caOff).b * w;
      wsum += w;
    }
    col = acc / wsum;
  } else {
    col.r = texture2D(tDiffuse, uv + caOff).r;
    col.g = texture2D(tDiffuse, uv).g;
    col.b = texture2D(tDiffuse, uv - caOff).b;
  }

  col += texture2D(tBloom, uv).rgb * uBloom;
  col *= uExposure;
  col = aces(col);

  // 彩度
  float lum = dot(col, vec3(0.2126, 0.7152, 0.0722));
  col = mix(vec3(lum), col, uSat);
  col = mix(col, vec3(lum), uDesat);
  col = mix(col, col * uTint, uTintAmt);

  // 周辺減光
  float v = smoothstep(0.92, 0.24, distC);
  col *= mix(1.0, v, uVignette);

  // フィルムグレイン
  float g = hash(uv * 1024.0 + fract(uTime) * 91.7) - 0.5;
  col += g * uGrain;

  // 反転フラッシュ (奥義発動の一瞬)
  col = mix(col, vec3(1.0) - col, uInvert.x);

  gl_FragColor = vec4(col, 1.0);
}
`;

export class PostFX {
  constructor(renderer, quality = 'mid') {
    this.renderer = renderer;
    this.quality = quality;
    this.enabled = true;
    this.levels = quality === 'high' ? 5 : quality === 'mid' ? 4 : 3;

    this.scene = new THREE.Scene();
    this.camera = new THREE.OrthographicCamera(-1, 1, 1, -1, 0, 1);
    const geo = new THREE.BufferGeometry();
    geo.setAttribute('position', new THREE.BufferAttribute(new Float32Array([-1, -1, 0, 3, -1, 0, -1, 3, 0]), 3));
    geo.setAttribute('uv', new THREE.BufferAttribute(new Float32Array([0, 0, 2, 0, 0, 2]), 2));
    this.quad = new THREE.Mesh(geo, null);
    this.quad.frustumCulled = false;
    this.scene.add(this.quad);

    const fmt = { minFilter: THREE.LinearFilter, magFilter: THREE.LinearFilter, format: THREE.RGBAFormat, type: THREE.HalfFloatType, depthBuffer: false };
    this.rtScene = new THREE.WebGLRenderTarget(1, 1, {
      minFilter: THREE.LinearFilter, magFilter: THREE.LinearFilter,
      type: THREE.HalfFloatType, samples: quality === 'high' ? 4 : quality === 'mid' ? 2 : 0,
    });
    this.rtScene.depthTexture = null;
    this.chain = [];   // ダウンサンプル段
    this.up = [];      // アップサンプル合成段
    for (let i = 0; i < this.levels; i++) {
      this.chain.push(new THREE.WebGLRenderTarget(1, 1, fmt));
      if (i < this.levels - 1) this.up.push(new THREE.WebGLRenderTarget(1, 1, fmt));
    }
    this.rtBright = new THREE.WebGLRenderTarget(1, 1, fmt);

    this.matBright = new THREE.ShaderMaterial({
      vertexShader: VERT, fragmentShader: BRIGHT_FRAG, depthTest: false, depthWrite: false,
      uniforms: { tDiffuse: { value: null }, threshold: { value: 0.85 }, softness: { value: 0.45 }, intensity: { value: 1.0 } },
    });
    this.matDown = new THREE.ShaderMaterial({
      vertexShader: VERT, fragmentShader: DOWN_FRAG, depthTest: false, depthWrite: false,
      uniforms: { tDiffuse: { value: null }, texel: { value: new THREE.Vector2() } },
    });
    this.matUp = new THREE.ShaderMaterial({
      vertexShader: VERT, fragmentShader: UP_FRAG, depthTest: false, depthWrite: false,
      uniforms: { tDiffuse: { value: null }, tPrev: { value: null }, texel: { value: new THREE.Vector2() }, radius: { value: 1.0 } },
    });
    this.matComposite = new THREE.ShaderMaterial({
      vertexShader: VERT, fragmentShader: COMPOSITE_FRAG, depthTest: false, depthWrite: false,
      uniforms: {
        tDiffuse: { value: null }, tBloom: { value: null },
        uBloom: { value: 0.72 }, uExposure: { value: 1.06 },
        uRadial: { value: 0 }, uRadialCenter: { value: new THREE.Vector2(0.5, 0.5) },
        uCA: { value: 0.35 }, uVignette: { value: 0.55 }, uGrain: { value: 0.028 },
        uTime: { value: 0 }, uSat: { value: 1.06 },
        uTint: { value: new THREE.Color(1, 1, 1) }, uTintAmt: { value: 0 },
        uDesat: { value: 0 }, uInvert: { value: new THREE.Vector2(0, 0) },
      },
    });
    this._size = new THREE.Vector2(1, 1);
  }

  setSize(w, h, dpr) {
    const W = Math.max(2, Math.floor(w * dpr)), H = Math.max(2, Math.floor(h * dpr));
    this._size.set(W, H);
    this.rtScene.setSize(W, H);
    this.rtBright.setSize(Math.max(2, W >> 1), Math.max(2, H >> 1));
    for (let i = 0; i < this.chain.length; i++) {
      const w = Math.max(2, W >> (i + 2)), h = Math.max(2, H >> (i + 2));
      this.chain[i].setSize(w, h);
      if (i < this.up.length) this.up[i].setSize(w, h);
    }
  }

  setQuality(q) {
    this.quality = q;
    const u = this.matComposite.uniforms;
    u.uGrain.value = q === 'low' ? 0.014 : 0.028;
    u.uCA.value = q === 'low' ? 0.16 : 0.35;
  }

  get target() { return this.rtScene; }

  _blit(mat, target) {
    this.quad.material = mat;
    this.renderer.setRenderTarget(target);
    this.renderer.render(this.scene, this.camera);
  }

  render(time) {
    const u = this.matComposite.uniforms;
    u.uTime.value = time;

    if (!this.enabled || u.uBloom.value <= 0.001) {
      // ブルームを飛ばして合成のみ (uBloom は破壊せず一時的に 0 で描く)
      const keep = u.uBloom.value;
      u.tDiffuse.value = this.rtScene.texture;
      u.tBloom.value = this.chain[0].texture;
      u.uBloom.value = 0;
      this._blit(this.matComposite, null);
      u.uBloom.value = keep;
      return;
    }

    // 輝度抽出 (半解像度)
    this.matBright.uniforms.tDiffuse.value = this.rtScene.texture;
    this._blit(this.matBright, this.rtBright);

    // ダウンサンプル連鎖
    let src = this.rtBright;
    for (let i = 0; i < this.chain.length; i++) {
      this.matDown.uniforms.tDiffuse.value = src.texture;
      this.matDown.uniforms.texel.value.set(1 / src.width, 1 / src.height);
      this._blit(this.matDown, this.chain[i]);
      src = this.chain[i];
    }

    // アップサンプル連鎖 (テントフィルタ + 一段上の結果を加算)
    let lo = this.chain[this.chain.length - 1];
    for (let i = this.up.length - 1; i >= 0; i--) {
      this.matUp.uniforms.tDiffuse.value = lo.texture;   // 下位(ぼけ)
      this.matUp.uniforms.tPrev.value = this.chain[i].texture; // 同解像度の元
      this.matUp.uniforms.texel.value.set(1 / lo.width, 1 / lo.height);
      this._blit(this.matUp, this.up[i]);
      lo = this.up[i];
    }

    u.tDiffuse.value = this.rtScene.texture;
    u.tBloom.value = lo.texture;
    this._blit(this.matComposite, null);
  }

  // --- 演出フック ---
  set bloom(v) { this.matComposite.uniforms.uBloom.value = v; }
  get bloom() { return this.matComposite.uniforms.uBloom.value; }
  set radial(v) { this.matComposite.uniforms.uRadial.value = clamp01(v); }
  get radial() { return this.matComposite.uniforms.uRadial.value; }
  set exposure(v) { this.matComposite.uniforms.uExposure.value = v; }
  get exposure() { return this.matComposite.uniforms.uExposure.value; }
  set desat(v) { this.matComposite.uniforms.uDesat.value = clamp01(v); }
  get desat() { return this.matComposite.uniforms.uDesat.value; }
  set invert(v) { this.matComposite.uniforms.uInvert.value.x = clamp01(v); }
  get invert() { return this.matComposite.uniforms.uInvert.value.x; }
  set chroma(v) { this.matComposite.uniforms.uCA.value = v; }
  get chroma() { return this.matComposite.uniforms.uCA.value; }
  setTint(color, amount) {
    this.matComposite.uniforms.uTint.value.set(color);
    this.matComposite.uniforms.uTintAmt.value = amount;
  }
  setRadialCenter(x, y) { this.matComposite.uniforms.uRadialCenter.value.set(x, y); }

  dispose() {
    this.rtScene.dispose(); this.rtBright.dispose();
    this.chain.forEach((t) => t.dispose());
    this.up.forEach((t) => t.dispose());
    [this.matBright, this.matDown, this.matUp, this.matComposite].forEach((m) => m.dispose());
    this.quad.geometry.dispose();
  }
}
