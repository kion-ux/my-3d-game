// ============================================================
// キャンバス描画キット — 手続きテクスチャ生成の下地
//   ノイズ充填 / 高さ→法線変換 / 各種フィルタ
// ============================================================
import * as THREE from 'three';
import { makeNoise2D, makeRNG, clamp, clamp01, lerp, TAU } from '../core/util.js';

export function mkCanvas(w, h = w) {
  const c = (typeof OffscreenCanvas !== 'undefined' && !CanvasKit.forceDOM)
    ? new OffscreenCanvas(w, h)
    : Object.assign(document.createElement('canvas'), { width: w, height: h });
  c.width = w; c.height = h;
  const ctx = c.getContext('2d', { willReadFrequently: true });
  return { c, ctx, w, h };
}

export const CanvasKit = { forceDOM: false };

/** ImageData を直接いじるピクセルシェーダ風ヘルパ */
export function shade(w, h, fn) {
  const { c, ctx } = mkCanvas(w, h);
  const img = ctx.createImageData(w, h);
  const d = img.data;
  const out = [0, 0, 0, 255];
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      fn(x / w, y / h, out, x, y);
      const i = (y * w + x) * 4;
      d[i] = clamp(out[0] * 255, 0, 255);
      d[i + 1] = clamp(out[1] * 255, 0, 255);
      d[i + 2] = clamp(out[2] * 255, 0, 255);
      d[i + 3] = clamp(out[3] === undefined ? 255 : out[3] * 255, 0, 255);
      out[3] = 1;
    }
  }
  ctx.putImageData(img, 0, 0);
  return { c, ctx, w, h };
}

/** 既存キャンバスへ乗算/加算などでノイズを重ねる */
export function overlayNoise(pack, { scale = 8, octaves = 4, amount = 0.1, seed = 1, mode = 'soft-light', mono = true } = {}) {
  const n = makeNoise2D(seed);
  const { w, h, ctx } = pack;
  const tmp = mkCanvas(w, h);
  const img = tmp.ctx.createImageData(w, h);
  const d = img.data;
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const v = n.fbm((x / w) * scale, (y / h) * scale, octaves) * 0.5 + 0.5;
    const i = (y * w + x) * 4;
    const c = clamp(v * 255, 0, 255);
    d[i] = c; d[i + 1] = mono ? c : clamp((n.fbm((x / w) * scale + 31, (y / h) * scale, octaves) * .5 + .5) * 255, 0, 255);
    d[i + 2] = mono ? c : clamp((n.fbm((x / w) * scale, (y / h) * scale + 57, octaves) * .5 + .5) * 255, 0, 255);
    d[i + 3] = 255;
  }
  tmp.ctx.putImageData(img, 0, 0);
  ctx.save();
  ctx.globalAlpha = amount;
  ctx.globalCompositeOperation = mode;
  ctx.drawImage(tmp.c, 0, 0);
  ctx.restore();
  return pack;
}

/** 高さ場(グレースケール)から法線マップを生成 (Sobel) */
export function heightToNormal(pack, strength = 2.0, tileable = true) {
  const { w, h, ctx } = pack;
  const src = ctx.getImageData(0, 0, w, h).data;
  const out = mkCanvas(w, h);
  const img = out.ctx.createImageData(w, h);
  const d = img.data;
  const at = (x, y) => {
    if (tileable) { x = (x + w) % w; y = (y + h) % h; }
    else { x = clamp(x, 0, w - 1); y = clamp(y, 0, h - 1); }
    const i = ((y | 0) * w + (x | 0)) * 4;
    return (src[i] * 0.299 + src[i + 1] * 0.587 + src[i + 2] * 0.114) / 255;
  };
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const tl = at(x - 1, y - 1), t = at(x, y - 1), tr = at(x + 1, y - 1);
      const l = at(x - 1, y), r = at(x + 1, y);
      const bl = at(x - 1, y + 1), b = at(x, y + 1), br = at(x + 1, y + 1);
      const dx = (tr + 2 * r + br) - (tl + 2 * l + bl);
      const dy = (bl + 2 * b + br) - (tl + 2 * t + tr);
      let nx = -dx * strength, ny = -dy * strength, nz = 1;
      const len = Math.hypot(nx, ny, nz) || 1;
      nx /= len; ny /= len; nz /= len;
      const i = (y * w + x) * 4;
      d[i] = (nx * 0.5 + 0.5) * 255;
      d[i + 1] = (ny * 0.5 + 0.5) * 255;
      d[i + 2] = (nz * 0.5 + 0.5) * 255;
      d[i + 3] = 255;
    }
  }
  out.ctx.putImageData(img, 0, 0);
  return out;
}

/** チャンネル抽出してグレースケール化 (roughness/metalness マップ用) */
export function toGray(pack, curve = (v) => v) {
  const { w, h, ctx } = pack;
  const src = ctx.getImageData(0, 0, w, h);
  const d = src.data;
  for (let i = 0; i < d.length; i += 4) {
    const g = clamp01(curve((d[i] * 0.299 + d[i + 1] * 0.587 + d[i + 2] * 0.114) / 255)) * 255;
    d[i] = d[i + 1] = d[i + 2] = g; d[i + 3] = 255;
  }
  const out = mkCanvas(w, h);
  out.ctx.putImageData(src, 0, 0);
  return out;
}

export function blur(pack, radius = 2) {
  const { w, h } = pack;
  const out = mkCanvas(w, h);
  out.ctx.filter = `blur(${radius}px)`;
  out.ctx.drawImage(pack.c, 0, 0);
  out.ctx.filter = 'none';
  return out;
}

export function tint(pack, color, amount = 1, mode = 'multiply') {
  const { w, h, ctx } = pack;
  ctx.save();
  ctx.globalCompositeOperation = mode;
  ctx.globalAlpha = amount;
  ctx.fillStyle = color;
  ctx.fillRect(0, 0, w, h);
  ctx.restore();
  return pack;
}

/** 線形グラデーション塗り */
export function gradFill(pack, stops, x0 = 0, y0 = 0, x1 = 0, y1 = null) {
  const { w, h, ctx } = pack;
  const g = ctx.createLinearGradient(x0, y0, x1 || 0, y1 === null ? h : y1);
  stops.forEach(([o, c]) => g.addColorStop(o, c));
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, w, h);
  return pack;
}

export function radialFill(pack, stops, cx, cy, r0, r1) {
  const { ctx } = pack;
  const g = ctx.createRadialGradient(cx, cy, r0, cx, cy, r1);
  stops.forEach(([o, c]) => g.addColorStop(o, c));
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, pack.w, pack.h);
  return pack;
}

/** 手描き風のブレを持つ線 */
export function inkStroke(ctx, pts, { width = 3, color = '#000', jitter = 0.6, taper = true, seed = 1 } = {}) {
  const rng = makeRNG(seed);
  ctx.save();
  ctx.strokeStyle = color;
  ctx.lineCap = 'round';
  ctx.lineJoin = 'round';
  const n = pts.length;
  for (let i = 0; i < n - 1; i++) {
    const t = i / (n - 1);
    const wgt = taper ? Math.sin(t * Math.PI) ** 0.55 : 1;
    ctx.lineWidth = Math.max(0.4, width * wgt);
    ctx.globalAlpha = 0.65 + 0.35 * wgt;
    ctx.beginPath();
    ctx.moveTo(pts[i][0] + rng.range(-jitter, jitter), pts[i][1] + rng.range(-jitter, jitter));
    ctx.lineTo(pts[i + 1][0] + rng.range(-jitter, jitter), pts[i + 1][1] + rng.range(-jitter, jitter));
    ctx.stroke();
  }
  ctx.restore();
}

/** テクスチャ化 */
export function toTexture(pack, {
  repeat = [1, 1], srgb = false, aniso = 4, flipY = true, wrap = THREE.RepeatWrapping, mips = true,
} = {}) {
  const tex = new THREE.CanvasTexture(pack.c);
  tex.wrapS = tex.wrapT = wrap;
  tex.repeat.set(repeat[0], repeat[1]);
  tex.anisotropy = aniso;
  tex.flipY = flipY;
  tex.colorSpace = srgb ? THREE.SRGBColorSpace : THREE.NoColorSpace;
  tex.generateMipmaps = mips;
  tex.minFilter = mips ? THREE.LinearMipmapLinearFilter : THREE.LinearFilter;
  tex.magFilter = THREE.LinearFilter;
  tex.needsUpdate = true;
  return tex;
}

/** HSL 文字列ヘルパ */
export const hsl = (h, s, l, a = 1) => `hsla(${h},${s}%,${l}%,${a})`;
export const rgb = (r, g, b, a = 1) => `rgba(${r | 0},${g | 0},${b | 0},${a})`;

/** 色を少し揺らす */
export function jitterColor(hue, sat, light, rng, hj = 6, sj = 6, lj = 6) {
  return hsl(hue + rng.range(-hj, hj), clamp(sat + rng.range(-sj, sj), 0, 100), clamp(light + rng.range(-lj, lj), 0, 100));
}

/** 繰り返しタイル可能なスクラッチ線群 (金属の研ぎ目など) */
export function scratches(pack, { count = 240, color = 'rgba(255,255,255,0.06)', angle = 0, len = [0.2, 0.9], width = [0.4, 1.4], seed = 7 } = {}) {
  const { ctx, w, h } = pack;
  const rng = makeRNG(seed);
  ctx.save();
  ctx.strokeStyle = color;
  ctx.lineCap = 'round';
  for (let i = 0; i < count; i++) {
    const x = rng() * w, y = rng() * h;
    const a = angle + rng.range(-0.09, 0.09);
    const l = rng.range(len[0], len[1]) * w;
    ctx.lineWidth = rng.range(width[0], width[1]);
    ctx.globalAlpha = rng.range(0.25, 1);
    ctx.beginPath();
    ctx.moveTo(x - Math.cos(a) * l / 2, y - Math.sin(a) * l / 2);
    ctx.lineTo(x + Math.cos(a) * l / 2, y + Math.sin(a) * l / 2);
    ctx.stroke();
  }
  ctx.restore();
  return pack;
}
