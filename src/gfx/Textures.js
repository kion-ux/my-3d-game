// ============================================================
// 手続きテクスチャ・ライブラリ
//   肌 / 髪 / 絹 (羽織) / 綾織 (袴) / 革 / 柄巻 / 鋼(刃文) /
//   石畳 / 木 / 畳 / 瓦 / 土 / 苔 / 金属板 / VFX スプライト
//   すべてキャンバスから生成し、法線・粗さマップも同時に出力する
// ============================================================
import * as THREE from 'three';
import {
  mkCanvas, shade, overlayNoise, heightToNormal, toGray, blur, tint,
  gradFill, radialFill, toTexture, hsl, rgb, scratches, inkStroke,
} from './CanvasKit.js';
import { makeNoise2D, makeRNG, clamp, clamp01, lerp, smoothstep, TAU } from '../core/util.js';

const cache = new Map();
function memo(key, fn) {
  if (!cache.has(key)) cache.set(key, fn());
  return cache.get(key);
}
export function clearTextureCache() {
  for (const v of cache.values()) {
    if (v?.dispose) v.dispose();
    else if (v && typeof v === 'object') Object.values(v).forEach((t) => t?.dispose?.());
  }
  cache.clear();
}

let ANISO = 4;
export function setTextureAniso(a) { ANISO = a; }

// ────────────────────────────────────────────────
// 肌
// ────────────────────────────────────────────────
export function skinMaps(opts = {}) {
  const { hue = 26, sat = 38, light = 68, seed = 11, size = 512, tone = 1 } = opts;
  return memo(`skin${hue}_${sat}_${light}_${seed}_${tone}`, () => {
    const S = size;
    const n = makeNoise2D(seed);
    const n2 = makeNoise2D(seed + 91);
    // --- アルベド: 真皮の斑 + 血色のむら ---
    const alb = shade(S, S, (u, v, o) => {
      const macro = n.fbm(u * 3.2, v * 3.2, 5) * 0.5 + 0.5;      // 大きな色ムラ
      const meso = n2.fbm(u * 11, v * 11, 4) * 0.5 + 0.5;        // 中域
      const micro = n.fbm(u * 64, v * 64, 2) * 0.5 + 0.5;        // 微細
      const blood = smoothstep((macro - 0.42) * 2.6);            // 血色の濃い所
      const L = light + (meso - 0.5) * 7 + (micro - 0.5) * 4 - blood * 2.4;
      const H = hue + (blood - 0.5) * 7 - (meso - 0.5) * 3;
      const Sa = sat + blood * 9 - (micro - .5) * 5;
      const c = hslToRgb(H / 360, clamp01(Sa / 100), clamp01((L * tone) / 100));
      o[0] = c[0]; o[1] = c[1]; o[2] = c[2];
    });
    // 微細な毛穴の凹凸 (高さ場)
    const height = shade(S, S, (u, v, o) => {
      let h = n2.fbm(u * 42, v * 42, 3) * 0.5 + 0.5;
      // 毛穴: 高周波の点状くぼみ
      const p = n.fbm(u * 150, v * 150, 2);
      h += (p > 0.34 ? -(p - 0.34) * 0.45 : 0);
      // しわ状の筋
      h += (n.ridge(u * 7, v * 7, 3) - 0.5) * 0.14;
      o[0] = o[1] = o[2] = clamp01(h);
    });
    const nrm = heightToNormal(height, 0.85);
    const rough = shade(S, S, (u, v, o) => {
      const base = 0.52 + (n2.fbm(u * 9, v * 9, 3) * 0.5 + 0.5) * 0.2;
      const pore = (n.fbm(u * 110, v * 110, 2) * 0.5 + 0.5) * 0.14;
      o[0] = o[1] = o[2] = clamp01(base + pore - 0.07);
    });
    return {
      map: toTexture(alb, { srgb: true, aniso: ANISO }),
      normalMap: toTexture(nrm, { aniso: ANISO }),
      roughnessMap: toTexture(rough, { aniso: ANISO }),
    };
  });
}

// ────────────────────────────────────────────────
// 髪 — 房(カード)用の異方性ストランド + アルファ
// ────────────────────────────────────────────────
export function hairMaps(opts = {}) {
  const { base = '#1a1416', hi = '#4a3a3e', seed = 5, strands = 190, size = 256 } = opts;
  return memo(`hair${base}${hi}${seed}${strands}`, () => {
    const W = size, H = size;
    const p = mkCanvas(W, H);
    const { ctx } = p;
    ctx.fillStyle = base; ctx.fillRect(0, 0, W, H);
    const rng = makeRNG(seed);
    // 一本一本の毛の流れ (縦方向)
    for (let i = 0; i < strands; i++) {
      const x = rng() * W;
      const sway = rng.range(-9, 9);
      const light = rng();
      const col = light > 0.86 ? hi : light > 0.6 ? '#2b2124' : light > 0.3 ? '#120e10' : '#080608';
      ctx.strokeStyle = col;
      ctx.globalAlpha = rng.range(0.25, 0.95);
      ctx.lineWidth = rng.range(0.5, 2.4);
      ctx.beginPath();
      ctx.moveTo(x, -4);
      for (let s = 0; s <= 8; s++) {
        const t = s / 8;
        ctx.lineTo(x + Math.sin(t * 2.6 + i) * sway * t, t * (H + 8) - 4);
      }
      ctx.stroke();
    }
    ctx.globalAlpha = 1;
    // 艶(ハイライト帯) — 房の中ほどに柔らかい光の輪
    const g = ctx.createLinearGradient(0, H * 0.14, 0, H * 0.46);
    g.addColorStop(0, 'rgba(120,124,140,0)');
    g.addColorStop(0.5, 'rgba(132,136,152,0.20)');
    g.addColorStop(1, 'rgba(120,124,140,0)');
    ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);

    // アルファ: 1枚の房カード = 1本の房。
    //   幅方向(u)は中央が不透明・両端が羽毛状、長さ方向(v)は先端へ細く抜ける。
    const alpha = shade(W, H, (u, v, out) => {
      // 幅方向: 中央 70% は不透明、端はソフトに
      let a = smoothstep((0.5 - Math.abs(u - 0.5)) / 0.16);
      // 長さ方向: v=0.55 から細り始め、房の輪郭は毛先へ収束
      const narrow = clamp01((v - 0.68) / 0.32);
      const halfW = lerp(0.5, 0.17, Math.pow(narrow, 0.9));
      a *= smoothstep((halfW - Math.abs(u - 0.5)) / 0.10);
      // 毛先のばらけ
      a *= 1 - smoothstep((v - 0.90) / 0.14);
      out[0] = out[1] = out[2] = clamp01(a);
    });
    {
      // 毛先に数本の細い毛を伸ばす
      const ac = alpha.ctx;
      const rngT = makeRNG(seed + 3);
      ac.globalCompositeOperation = 'lighter';
      for (let i = 0; i < 14; i++) {
        const x0 = W * rngT.range(0.30, 0.70);
        const endY = H * rngT.range(0.90, 1.16);
        const gg = ac.createLinearGradient(0, H * 0.55, 0, endY);
        gg.addColorStop(0, 'rgba(255,255,255,0.85)');
        gg.addColorStop(1, 'rgba(0,0,0,0)');
        ac.strokeStyle = gg; ac.lineWidth = rngT.range(1.5, 4.0);
        ac.beginPath(); ac.moveTo(x0, H * 0.55);
        ac.quadraticCurveTo(x0 + rngT.range(-10, 10), H * 0.8, x0 + rngT.range(-18, 18), endY);
        ac.stroke();
      }
      ac.globalCompositeOperation = 'source-over';
    }

    const heightP = mkCanvas(W, H);
    heightP.ctx.drawImage(p.c, 0, 0);
    const nrm = heightToNormal(toGray(heightP), 1.5);

    // 頭皮キャップ用アルファ: 幅方向は不透明、生え際 (v=1) だけ羽毛状に抜ける
    const capAlpha = shade(W, H, (u, v, out) => {
      let a = 1 - smoothstep((v - 0.72) / 0.30);
      out[0] = out[1] = out[2] = clamp01(a);
    });
    {
      const cc = capAlpha.ctx;
      const rngC = makeRNG(seed + 21);
      cc.globalCompositeOperation = 'lighter';
      for (let i = 0; i < 70; i++) {
        const x0 = rngC() * W;
        const endY = H * rngC.range(0.86, 1.10);
        const gg = cc.createLinearGradient(0, H * 0.62, 0, endY);
        gg.addColorStop(0, 'rgba(255,255,255,0.9)');
        gg.addColorStop(1, 'rgba(0,0,0,0)');
        cc.strokeStyle = gg; cc.lineWidth = rngC.range(1.2, 4.5);
        cc.beginPath(); cc.moveTo(x0, H * 0.62);
        cc.quadraticCurveTo(x0 + rngC.range(-6, 6), H * 0.85, x0 + rngC.range(-12, 12), endY);
        cc.stroke();
      }
      cc.globalCompositeOperation = 'source-over';
    }

    return {
      map: toTexture(p, { srgb: true, aniso: ANISO }),
      alphaMap: toTexture(alpha, { aniso: ANISO }),
      capAlphaMap: toTexture(capAlpha, { aniso: ANISO, wrap: THREE.RepeatWrapping }),
      normalMap: toTexture(nrm, { aniso: ANISO }),
    };
  });
}

// ────────────────────────────────────────────────
// 和柄パターン
// ────────────────────────────────────────────────
const PATTERNS = {
  /** 麻の葉 */
  asanoha(ctx, W, H, color, scale = 6) {
    const s = W / scale;
    ctx.strokeStyle = color; ctx.lineWidth = Math.max(0.8, s * 0.028);
    ctx.lineCap = 'round';
    const hh = s * Math.sqrt(3) / 2;
    for (let row = -1; row * hh < H + s; row++) {
      for (let col = -1; col * s < W + s; col++) {
        const cx = col * s + (row % 2 ? s / 2 : 0), cy = row * hh;
        ctx.beginPath();
        for (let k = 0; k < 6; k++) {
          const a = k * Math.PI / 3, a2 = (k + 1) * Math.PI / 3;
          ctx.moveTo(cx, cy);
          ctx.lineTo(cx + Math.cos(a) * s * 0.5, cy + Math.sin(a) * s * 0.5);
          ctx.moveTo(cx + Math.cos(a) * s * 0.5, cy + Math.sin(a) * s * 0.5);
          ctx.lineTo(cx + Math.cos(a2) * s * 0.5, cy + Math.sin(a2) * s * 0.5);
          ctx.moveTo(cx + (Math.cos(a) + Math.cos(a2)) * s * 0.25, cy + (Math.sin(a) + Math.sin(a2)) * s * 0.25);
          ctx.lineTo(cx, cy);
        }
        ctx.stroke();
      }
    }
  },
  /** 青海波 */
  seigaiha(ctx, W, H, color, scale = 7) {
    const s = W / scale;
    ctx.strokeStyle = color; ctx.lineWidth = Math.max(0.7, s * 0.035);
    for (let row = -1; row * s * 0.5 < H + s; row++) {
      for (let col = -1; col * s < W + s; col++) {
        const cx = col * s + (row % 2 ? s / 2 : 0), cy = row * s * 0.5;
        for (let k = 1; k <= 4; k++) {
          ctx.beginPath();
          ctx.arc(cx, cy, s * 0.5 * (k / 4), Math.PI, 0);
          ctx.stroke();
        }
      }
    }
  },
  /** 鱗 */
  uroko(ctx, W, H, color, scale = 9) {
    const s = W / scale;
    ctx.fillStyle = color;
    for (let row = -1; row * s * 0.62 < H + s; row++) {
      for (let col = -1; col * s < W + s; col++) {
        const cx = col * s + (row % 2 ? s / 2 : 0), cy = row * s * 0.62;
        ctx.beginPath();
        ctx.moveTo(cx, cy - s * 0.34);
        ctx.lineTo(cx + s * 0.42, cy + s * 0.3);
        ctx.lineTo(cx - s * 0.42, cy + s * 0.3);
        ctx.closePath(); ctx.fill();
      }
    }
  },
  /** 雲取り (墨のたなびき) */
  kumo(ctx, W, H, color, scale = 3, seed = 4) {
    const rng = makeRNG(seed);
    ctx.fillStyle = color;
    for (let i = 0; i < 14; i++) {
      const y = rng() * H, x = rng() * W;
      const w = W / scale * rng.range(0.5, 1.4), h = w * rng.range(0.12, 0.24);
      ctx.beginPath();
      for (let k = 0; k <= 22; k++) {
        const t = k / 22, ang = t * Math.PI * 2;
        const rr = 1 + Math.sin(ang * 3 + i) * 0.22 + Math.sin(ang * 7 + i * 2) * 0.09;
        ctx.lineTo(x + Math.cos(ang) * w * 0.5 * rr, y + Math.sin(ang) * h * rr);
      }
      ctx.closePath(); ctx.globalAlpha = rng.range(0.2, 0.55); ctx.fill();
    }
    ctx.globalAlpha = 1;
  },
  /** 七宝 */
  shippou(ctx, W, H, color, scale = 6) {
    const s = W / scale;
    ctx.strokeStyle = color; ctx.lineWidth = Math.max(0.7, s * 0.03);
    for (let row = -1; row * s * 0.5 < H + s; row++)
      for (let col = -1; col * s * 0.5 < W + s; col++) {
        ctx.beginPath();
        ctx.arc(col * s * 0.5, row * s * 0.5, s * 0.354, 0, TAU);
        ctx.stroke();
      }
  },
  none() { },
};

// ────────────────────────────────────────────────
// 絹 (羽織) — 織り目 + 和柄 + 落ち影
// ────────────────────────────────────────────────
export function silkMaps(opts = {}) {
  const {
    color = '#171a22', accent = 'rgba(200,170,110,0.30)',
    pattern = 'asanoha', patScale = 7, seed = 21, size = 512, sheen = 0.24,
  } = opts;
  return memo(`silk${color}${accent}${pattern}${patScale}${seed}${sheen}`, () => {
    const S = size;
    const p = mkCanvas(S, S);
    const { ctx } = p;
    ctx.fillStyle = color; ctx.fillRect(0, 0, S, S);
    // 微妙な染めムラ
    overlayNoise(p, { scale: 3, octaves: 5, amount: 0.22, seed, mode: 'overlay' });
    // 和柄
    ctx.save();
    (PATTERNS[pattern] || PATTERNS.none)(ctx, S, S, accent, patScale, seed);
    ctx.restore();
    // 絹の縦横織り目
    const weave = mkCanvas(S, S);
    const wc = weave.ctx;
    wc.fillStyle = '#808080'; wc.fillRect(0, 0, S, S);
    const step = 6;
    for (let x = 0; x < S; x += step) {
      wc.fillStyle = 'rgba(255,255,255,0.22)';
      wc.fillRect(x, 0, step * 0.5, S);
      wc.fillStyle = 'rgba(0,0,0,0.16)';
      wc.fillRect(x + step * 0.5, 0, step * 0.5, S);
    }
    for (let y = 0; y < S; y += step) {
      wc.fillStyle = 'rgba(255,255,255,0.14)';
      wc.fillRect(0, y, S, step * 0.5);
      wc.fillStyle = 'rgba(0,0,0,0.12)';
      wc.fillRect(0, y + step * 0.5, S, step * 0.5);
    }
    ctx.save(); ctx.globalAlpha = 0.18; ctx.globalCompositeOperation = 'overlay';
    ctx.drawImage(weave.c, 0, 0); ctx.restore();

    // 布のたるみ影 (大きなうねり)
    const n = makeNoise2D(seed + 3);
    const fold = shade(S, S, (u, v, o) => {
      const f = n.ridge(u * 2.2, v * 3.4, 4);
      const g = n.fbm(u * 5, v * 7, 3) * 0.5 + 0.5;
      o[0] = o[1] = o[2] = clamp01(f * 0.72 + g * 0.28);
    });
    ctx.save(); ctx.globalAlpha = 0.30; ctx.globalCompositeOperation = 'multiply';
    ctx.drawImage(fold.c, 0, 0); ctx.restore();

    const heightSrc = mkCanvas(S, S);
    heightSrc.ctx.drawImage(weave.c, 0, 0);
    heightSrc.ctx.globalAlpha = 0.75;
    heightSrc.ctx.drawImage(fold.c, 0, 0);
    const nrm = heightToNormal(toGray(heightSrc), 1.15);

    const rough = shade(S, S, (u, v, o) => {
      const f = n.fbm(u * 6, v * 6, 3) * 0.5 + 0.5;
      o[0] = o[1] = o[2] = clamp01(0.62 - sheen * 0.5 + f * 0.16);
    });
    return {
      map: toTexture(p, { srgb: true, aniso: ANISO }),
      normalMap: toTexture(nrm, { aniso: ANISO }),
      roughnessMap: toTexture(rough, { aniso: ANISO }),
    };
  });
}

// ────────────────────────────────────────────────
// 綾織 (袴・野袴) — 斜めの畝
// ────────────────────────────────────────────────
export function twillMaps(opts = {}) {
  const { color = '#0e1016', seed = 33, size = 512, ribs = 96, contrast = 0.24 } = opts;
  return memo(`twill${color}${seed}${ribs}${contrast}`, () => {
    const S = size;
    const p = mkCanvas(S, S);
    const { ctx } = p;
    ctx.fillStyle = color; ctx.fillRect(0, 0, S, S);
    const height = mkCanvas(S, S);
    const hc = height.ctx;
    hc.fillStyle = '#7a7a7a'; hc.fillRect(0, 0, S, S);
    // 斜め綾 (2/1 twill)
    hc.save();
    hc.translate(S / 2, S / 2); hc.rotate(-Math.PI / 5); hc.translate(-S, -S);
    const step = S / ribs;
    for (let i = 0; i < ribs * 3; i++) {
      const y = i * step;
      hc.fillStyle = 'rgba(255,255,255,0.42)';
      hc.fillRect(0, y, S * 3, step * 0.42);
      hc.fillStyle = 'rgba(0,0,0,0.34)';
      hc.fillRect(0, y + step * 0.5, S * 3, step * 0.34);
    }
    hc.restore();
    const n = makeNoise2D(seed);
    // 大きなドレープ
    const drape = shade(S, S, (u, v, o) => {
      const d = n.ridge(u * 1.6, v * 4.5, 4) * 0.7 + (n.fbm(u * 4, v * 9, 3) * .5 + .5) * 0.3;
      o[0] = o[1] = o[2] = clamp01(d);
    });
    hc.globalAlpha = 0.55; hc.drawImage(drape.c, 0, 0); hc.globalAlpha = 1;

    ctx.save(); ctx.globalAlpha = contrast; ctx.globalCompositeOperation = 'overlay';
    ctx.drawImage(height.c, 0, 0); ctx.restore();
    overlayNoise(p, { scale: 60, amount: 0.10, seed: seed + 4, mode: 'overlay' });

    const nrm = heightToNormal(toGray(height), 1.5);
    const rough = shade(S, S, (u, v, o) => {
      o[0] = o[1] = o[2] = clamp01(0.78 + (n.fbm(u * 8, v * 8, 3) * .5 + .5) * 0.14);
    });
    return {
      map: toTexture(p, { srgb: true, aniso: ANISO }),
      normalMap: toTexture(nrm, { aniso: ANISO }),
      roughnessMap: toTexture(rough, { aniso: ANISO }),
    };
  });
}

// ────────────────────────────────────────────────
// 革 (帯・鞘の下地・防具)
// ────────────────────────────────────────────────
export function leatherMaps(opts = {}) {
  const { color = '#2a1c14', seed = 47, size = 512, cellScale = 26 } = opts;
  return memo(`leather${color}${seed}${cellScale}`, () => {
    const S = size;
    const n = makeNoise2D(seed);
    const n2 = makeNoise2D(seed + 12);
    // ボロノイ風の革シボ
    const height = shade(S, S, (u, v, o) => {
      const x = u * cellScale, y = v * cellScale;
      const wx = x + n.fbm(x * .3, y * .3, 3) * 1.4;
      const wy = y + n2.fbm(x * .3, y * .3, 3) * 1.4;
      const fx = Math.floor(wx), fy = Math.floor(wy);
      let best = 9, best2 = 9;
      for (let j = -1; j <= 1; j++) for (let i = -1; i <= 1; i++) {
        const gx = fx + i, gy = fy + j;
        const px = gx + (Math.sin(gx * 127.1 + gy * 311.7) * 43758.5453 % 1 + 1) % 1;
        const py = gy + (Math.sin(gx * 269.5 + gy * 183.3) * 43758.5453 % 1 + 1) % 1;
        const d = Math.hypot(px - wx, py - wy);
        if (d < best) { best2 = best; best = d; } else if (d < best2) best2 = d;
      }
      const edge = clamp01((best2 - best) * 1.7);
      o[0] = o[1] = o[2] = clamp01(0.32 + edge * 0.6 + (n.fbm(u * 40, v * 40, 2) * .5 + .5) * 0.12);
    });
    const p = mkCanvas(S, S);
    p.ctx.fillStyle = color; p.ctx.fillRect(0, 0, S, S);
    p.ctx.save(); p.ctx.globalAlpha = 0.42; p.ctx.globalCompositeOperation = 'overlay';
    p.ctx.drawImage(height.c, 0, 0); p.ctx.restore();
    overlayNoise(p, { scale: 4, amount: 0.20, seed: seed + 7, mode: 'multiply' });
    const nrm = heightToNormal(height, 1.9);
    const rough = toGray(blur(height, 1), (g) => clamp01(0.86 - g * 0.30));
    return {
      map: toTexture(p, { srgb: true, aniso: ANISO }),
      normalMap: toTexture(nrm, { aniso: ANISO }),
      roughnessMap: toTexture(rough, { aniso: ANISO }),
    };
  });
}

// ────────────────────────────────────────────────
// 柄巻 (つかいと) — 菱形の交差巻き
// ────────────────────────────────────────────────
export function tsukaitoMaps(opts = {}) {
  const { color = '#101418', under = '#c8c2b0', seed = 9, size = 256, rows = 9 } = opts;
  return memo(`tsuka${color}${under}${rows}`, () => {
    const W = size, H = size;
    const p = mkCanvas(W, H);
    const { ctx } = p;
    // 下地: 鮫皮 (白い粒)
    ctx.fillStyle = under; ctx.fillRect(0, 0, W, H);
    const rng = makeRNG(seed);
    for (let i = 0; i < 2600; i++) {
      const r = rng.range(0.8, 2.6);
      ctx.fillStyle = `rgba(255,255,255,${rng.range(.3, .95)})`;
      ctx.beginPath(); ctx.arc(rng() * W, rng() * H, r, 0, TAU); ctx.fill();
      ctx.fillStyle = `rgba(120,116,106,${rng.range(.1, .4)})`;
      ctx.beginPath(); ctx.arc(rng() * W, rng() * H, r * 1.4, 0, TAU); ctx.fill();
    }
    // 巻きひも: 斜め帯を2方向
    const height = mkCanvas(W, H);
    const hc = height.ctx;
    hc.fillStyle = '#606060'; hc.fillRect(0, 0, W, H);
    const bw = H / rows;
    const drawBands = (dir) => {
      for (let i = -rows; i < rows * 2; i++) {
        ctx.save(); hc.save();
        const y = i * bw;
        const grad = ctx.createLinearGradient(0, y, 0, y + bw * 0.62);
        grad.addColorStop(0, 'rgba(255,255,255,0.16)');
        grad.addColorStop(0.4, color);
        grad.addColorStop(1, 'rgba(0,0,0,0.42)');
        ctx.translate(W / 2, H / 2); ctx.rotate(dir * 0.62); ctx.translate(-W / 2, -H / 2);
        hc.translate(W / 2, H / 2); hc.rotate(dir * 0.62); hc.translate(-W / 2, -H / 2);
        ctx.fillStyle = color; ctx.fillRect(-W, y, W * 3, bw * 0.60);
        ctx.fillStyle = grad; ctx.fillRect(-W, y, W * 3, bw * 0.60);
        const hg = hc.createLinearGradient(0, y, 0, y + bw * 0.60);
        hg.addColorStop(0, '#3a3a3a'); hg.addColorStop(0.45, '#f0f0f0'); hg.addColorStop(1, '#2a2a2a');
        hc.fillStyle = hg; hc.fillRect(-W, y, W * 3, bw * 0.60);
        ctx.restore(); hc.restore();
      }
    };
    drawBands(1); drawBands(-1);
    const nrm = heightToNormal(toGray(height), 2.6);
    const rough = toGray(height, (g) => clamp01(0.80 - g * 0.16));
    return {
      map: toTexture(p, { srgb: true, aniso: ANISO }),
      normalMap: toTexture(nrm, { aniso: ANISO }),
      roughnessMap: toTexture(rough, { aniso: ANISO }),
    };
  });
}

// ────────────────────────────────────────────────
// 鋼 — 刀身 (刃文・地肌・研ぎ目)
//   UV: u = 峰(0)→刃(1)、v = 茎(0)→切先(1) を想定
// ────────────────────────────────────────────────
export function bladeMaps(opts = {}) {
  const { seed = 77, size = 512, hamonStyle = 'notare', tintColor = null } = opts;
  return memo(`blade${seed}${hamonStyle}${tintColor}`, () => {
    const W = 256, H = 1024;   // 縦長 = 刀身の長さ方向
    const n = makeNoise2D(seed);
    const n2 = makeNoise2D(seed + 61);

    const hamonAt = (v) => {
      // 刃文の境界位置 (u 座標)。刃(u=1)から どのくらい上がるか
      switch (hamonStyle) {
        case 'suguha': return 0.70 + n.fbm(v * 6, 0.5, 3) * 0.03;
        case 'gunome': return 0.62 + Math.abs(Math.sin(v * 34)) * 0.16 + n.fbm(v * 9, 1.5, 3) * 0.05;
        case 'choji': return 0.58 + Math.pow(Math.abs(Math.sin(v * 21)), 0.45) * 0.24 + n.fbm(v * 12, 2.5, 3) * 0.05;
        default: return 0.60 + Math.sin(v * 13.5) * 0.11 + Math.sin(v * 5.1 + 1.3) * 0.06 + n.fbm(v * 8, 3.5, 4) * 0.06;
      }
    };

    const alb = shade(W, H, (u, v, o) => {
      // 基本の鋼色: 峰側やや暗く、鎬(u≈0.55)で明るい稜線
      const shinogi = Math.exp(-Math.pow((u - 0.54) / 0.055, 2)) * 0.28;
      let base = 0.46 + u * 0.16 + shinogi;
      // 地肌 (板目肌) — 木目状の層
      const grain = n.fbm(u * 3 + v * 1.2, v * 26, 4);
      base += grain * 0.055;
      // 刃文
      const hb = hamonAt(v);
      const edgeD = u - hb;
      // 匂い口: 境界のもや
      const nioi = Math.exp(-Math.pow(edgeD / 0.055, 2));
      const hardened = smoothstep(edgeD * 26);     // 刃側 = 焼き入れ部 (白い)
      base += hardened * 0.30 + nioi * 0.22;
      // 沸 (にえ) の粒
      if (edgeD > -0.05) {
        const sparkle = n2.fbm(u * 180, v * 180, 2);
        base += Math.max(0, sparkle - 0.28) * 0.85 * clamp01(1 - Math.abs(edgeD) * 5);
      }
      // 刃先の極細い明線
      base += Math.exp(-Math.pow((u - 0.985) / 0.012, 2)) * 0.32;
      // 切先付近の帽子
      if (v > 0.93) base += (v - 0.93) * 2.0 * 0.14;
      // 茎(なかご)は錆びた黒
      if (v < 0.055) {
        const t = smoothstep((0.055 - v) / 0.03);
        base = lerp(base, 0.16 + n.fbm(u * 20, v * 60, 3) * 0.09, t);
      }
      base = clamp01(base);
      let r = base, g = base, b = base;
      // わずかに青みがかった鋼
      r *= 0.965; g *= 0.985; b *= 1.03;
      if (tintColor) { r *= tintColor[0]; g *= tintColor[1]; b *= tintColor[2]; }
      o[0] = r; o[1] = g; o[2] = b;
    });
    // 研ぎ目 (縦方向の極細スクラッチ)
    scratches(alb, { count: 520, color: 'rgba(255,255,255,0.055)', angle: Math.PI / 2, len: [0.05, 0.35], width: [0.35, 0.9], seed: seed + 2 });
    scratches(alb, { count: 220, color: 'rgba(0,0,0,0.05)', angle: Math.PI / 2, len: [0.04, 0.22], width: [0.3, 0.7], seed: seed + 5 });

    // 法線: 断面形状はジオメトリ側で作るので、ここは微細な研ぎ目のみ
    const height = shade(W, H, (u, v, o) => {
      let h = 0.5;
      h += (n2.fbm(u * 60, v * 240, 2)) * 0.055;          // 縦方向の研ぎ筋
      h += (n.fbm(u * 6 + v * 1.2, v * 30, 3)) * 0.030;   // 地肌のうねり
      // 鎬筋のごく細いエッジ強調
      h += Math.exp(-Math.pow((u - 0.54) / 0.012, 2)) * 0.05;
      if (v < 0.055) h -= 0.10 + n.fbm(u * 30, v * 90, 3) * 0.06;  // 茎の鑢目
      o[0] = o[1] = o[2] = clamp01(h);
    });
    const nrm = heightToNormal(height, 1.4, false);

    const rough = shade(W, H, (u, v, o) => {
      const hb = hamonAt(v);
      const hardened = smoothstep((u - hb) * 22);
      // 焼き入れ部は白く粗く、地は鏡面
      let r = 0.085 + hardened * 0.20 + (n.fbm(u * 40, v * 90, 3) * .5 + .5) * 0.045;
      if (v < 0.055) r = 0.72;
      o[0] = o[1] = o[2] = clamp01(r);
    });
    const metal = shade(W, H, (u, v, o) => {
      o[0] = o[1] = o[2] = v < 0.055 ? 0.55 : 1.0;
    });
    return {
      map: toTexture(alb, { srgb: true, aniso: 16, wrap: THREE.ClampToEdgeWrapping }),
      normalMap: toTexture(nrm, { aniso: 16, wrap: THREE.ClampToEdgeWrapping }),
      roughnessMap: toTexture(rough, { aniso: 16, wrap: THREE.ClampToEdgeWrapping }),
      metalnessMap: toTexture(metal, { aniso: 4, wrap: THREE.ClampToEdgeWrapping }),
    };
  });
}

// ────────────────────────────────────────────────
// 漆 (鞘) — 深い黒に微細な梨地
// ────────────────────────────────────────────────
export function lacquerMaps(opts = {}) {
  const { color = '#07080b', fleck = 'rgba(190,160,90,0.5)', flecks = 0, seed = 3, size = 256 } = opts;
  return memo(`lacq${color}${flecks}${seed}`, () => {
    const S = size;
    const p = mkCanvas(S, S);
    p.ctx.fillStyle = color; p.ctx.fillRect(0, 0, S, S);
    const rng = makeRNG(seed);
    for (let i = 0; i < flecks; i++) {
      p.ctx.fillStyle = fleck;
      p.ctx.globalAlpha = rng.range(0.15, 0.75);
      p.ctx.beginPath(); p.ctx.arc(rng() * S, rng() * S, rng.range(0.5, 1.7), 0, TAU); p.ctx.fill();
    }
    p.ctx.globalAlpha = 1;
    overlayNoise(p, { scale: 90, amount: 0.06, seed: seed + 1, mode: 'overlay' });
    const n = makeNoise2D(seed + 5);
    const height = shade(S, S, (u, v, o) => {
      o[0] = o[1] = o[2] = clamp01(0.5 + n.fbm(u * 70, v * 70, 3) * 0.18);
    });
    const rough = shade(S, S, (u, v, o) => {
      o[0] = o[1] = o[2] = clamp01(0.10 + (n.fbm(u * 12, v * 12, 3) * .5 + .5) * 0.09);
    });
    return {
      map: toTexture(p, { srgb: true, aniso: ANISO }),
      normalMap: toTexture(heightToNormal(height, 0.5), { aniso: ANISO }),
      roughnessMap: toTexture(rough, { aniso: ANISO }),
    };
  });
}

// ────────────────────────────────────────────────
// 金属板 (敵の防具・武器)
// ────────────────────────────────────────────────
export function metalMaps(opts = {}) {
  const { color = '#6a6f78', seed = 55, size = 512, rust = 0.25, brushed = true } = opts;
  return memo(`metal${color}${seed}${rust}${brushed}`, () => {
    const S = size;
    const n = makeNoise2D(seed);
    const p = mkCanvas(S, S);
    p.ctx.fillStyle = color; p.ctx.fillRect(0, 0, S, S);
    if (brushed) scratches(p, { count: 900, color: 'rgba(255,255,255,0.05)', angle: 0, len: [0.1, 0.7], width: [0.3, 1.1], seed: seed + 1 });
    // 錆・汚れ
    const rustP = shade(S, S, (u, v, o) => {
      const m = n.fbm(u * 4, v * 4, 5) * 0.5 + 0.5;
      const a = clamp01((m - (1 - rust)) * 3.2);
      o[0] = 0.42 + m * 0.22; o[1] = 0.20 + m * 0.14; o[2] = 0.09 + m * 0.07; o[3] = a;
    });
    p.ctx.drawImage(rustP.c, 0, 0);
    const height = shade(S, S, (u, v, o) => {
      const dent = n.fbm(u * 7, v * 7, 4) * 0.5 + 0.5;
      const m = n.fbm(u * 4, v * 4, 5) * 0.5 + 0.5;
      o[0] = o[1] = o[2] = clamp01(0.55 + dent * 0.2 - clamp01((m - (1 - rust)) * 3) * 0.25);
    });
    const rough = shade(S, S, (u, v, o) => {
      const m = n.fbm(u * 4, v * 4, 5) * 0.5 + 0.5;
      const r = clamp01((m - (1 - rust)) * 3.2);
      o[0] = o[1] = o[2] = clamp01(0.28 + r * 0.55 + (n.fbm(u * 30, v * 30, 2) * .5 + .5) * 0.10);
    });
    const met = shade(S, S, (u, v, o) => {
      const m = n.fbm(u * 4, v * 4, 5) * 0.5 + 0.5;
      o[0] = o[1] = o[2] = clamp01(1 - clamp01((m - (1 - rust)) * 3.2) * 0.75);
    });
    return {
      map: toTexture(p, { srgb: true, aniso: ANISO }),
      normalMap: toTexture(heightToNormal(height, 1.1), { aniso: ANISO }),
      roughnessMap: toTexture(rough, { aniso: ANISO }),
      metalnessMap: toTexture(met, { aniso: ANISO }),
    };
  });
}

// ────────────────────────────────────────────────
// 環境: 石畳 / 木 / 畳 / 土 / 瓦
// ────────────────────────────────────────────────
export function stoneMaps(opts = {}) {
  const { seed = 101, size = 512, cols = 6, rows = 6, base = '#4a4b50', grout = '#22242a', mossy = 0 } = opts;
  return memo(`stone${seed}${cols}${rows}${base}${mossy}`, () => {
    const S = size;
    const rng = makeRNG(seed);
    const n = makeNoise2D(seed);
    const p = mkCanvas(S, S);
    const height = mkCanvas(S, S);
    p.ctx.fillStyle = grout; p.ctx.fillRect(0, 0, S, S);
    height.ctx.fillStyle = '#2a2a2a'; height.ctx.fillRect(0, 0, S, S);
    const cw = S / cols, ch = S / rows;
    for (let r = 0; r < rows; r++) {
      for (let c = 0; c < cols; c++) {
        const off = (r % 2) * cw * 0.5;
        const x = c * cw + off, y = r * ch;
        const inset = rng.range(1.5, 3.5);
        const l = rng.range(38, 62);
        for (const dx of [-S, 0, S]) {
          p.ctx.fillStyle = hsl(rng.range(200, 235), rng.range(2, 8), l * 0.34 + 16);
          p.ctx.fillRect(x + inset + dx, y + inset, cw - inset * 2, ch - inset * 2);
          height.ctx.fillStyle = `rgb(${(190 + rng.range(-22, 22)) | 0},${190},${190})`;
          height.ctx.fillRect(x + inset + dx, y + inset, cw - inset * 2, ch - inset * 2);
        }
      }
    }
    // 石の粒感と汚れ
    overlayNoise(p, { scale: 22, octaves: 5, amount: 0.35, seed: seed + 2, mode: 'overlay' });
    overlayNoise(p, { scale: 3, octaves: 4, amount: 0.30, seed: seed + 9, mode: 'multiply' });
    const hn = shade(S, S, (u, v, o) => {
      o[0] = o[1] = o[2] = clamp01(0.5 + n.fbm(u * 26, v * 26, 4) * 0.5);
    });
    height.ctx.globalAlpha = 0.5; height.ctx.drawImage(hn.c, 0, 0); height.ctx.globalAlpha = 1;
    if (mossy > 0) {
      const moss = shade(S, S, (u, v, o) => {
        const m = n.fbm(u * 5 + 13, v * 5, 4) * 0.5 + 0.5;
        o[0] = 0.22 + m * 0.16; o[1] = 0.32 + m * 0.20; o[2] = 0.13 + m * 0.08;
        o[3] = clamp01((m - (1 - mossy)) * 3);
      });
      p.ctx.drawImage(moss.c, 0, 0);
    }
    const rough = toGray(blur(p, 2), (g) => clamp01(0.94 - g * 0.22));
    return {
      map: toTexture(p, { srgb: true, aniso: ANISO }),
      normalMap: toTexture(heightToNormal(toGray(blur(height, 1)), 1.5), { aniso: ANISO }),
      roughnessMap: toTexture(rough, { aniso: ANISO }),
    };
  });
}

export function woodMaps(opts = {}) {
  const { seed = 203, size = 512, base = [58, 34, 20], rings = 16, dark = 0.5 } = opts;
  return memo(`wood${seed}${base.join()}${rings}${dark}`, () => {
    const S = size;
    const n = makeNoise2D(seed);
    const p = shade(S, S, (u, v, o) => {
      const warp = n.fbm(u * 3, v * 0.7, 4) * 0.28;
      const r = (v + warp) * rings;
      let g = Math.abs(Math.sin(r * Math.PI));
      g = Math.pow(g, 0.42);
      const fine = n.fbm(u * 12, v * 130, 3) * 0.5 + 0.5;
      const k = clamp01(g * 0.62 + fine * 0.38);
      const shadeV = lerp(1 - dark, 1.12, k);
      o[0] = (base[0] / 255) * shadeV; o[1] = (base[1] / 255) * shadeV; o[2] = (base[2] / 255) * shadeV;
    });
    // 節
    const rng = makeRNG(seed + 4);
    for (let i = 0; i < 3; i++) {
      const kx = rng() * S, ky = rng() * S, kr = rng.range(6, 16);
      const g = p.ctx.createRadialGradient(kx, ky, 1, kx, ky, kr * 2.4);
      g.addColorStop(0, 'rgba(28,14,7,0.95)');
      g.addColorStop(0.34, 'rgba(48,26,14,0.6)');
      g.addColorStop(1, 'rgba(48,26,14,0)');
      p.ctx.fillStyle = g; p.ctx.beginPath(); p.ctx.arc(kx, ky, kr * 2.4, 0, TAU); p.ctx.fill();
    }
    const height = shade(S, S, (u, v, o) => {
      const warp = n.fbm(u * 3, v * 0.7, 4) * 0.28;
      const g = Math.abs(Math.sin((v + warp) * rings * Math.PI));
      o[0] = o[1] = o[2] = clamp01(0.42 + Math.pow(g, .5) * 0.3 + (n.fbm(u * 10, v * 160, 2) * .5 + .5) * 0.2);
    });
    const rough = toGray(height, (g) => clamp01(0.66 + g * 0.22));
    return {
      map: toTexture(p, { srgb: true, aniso: ANISO }),
      normalMap: toTexture(heightToNormal(height, 0.85), { aniso: ANISO }),
      roughnessMap: toTexture(rough, { aniso: ANISO }),
    };
  });
}

export function tatamiMaps(opts = {}) {
  const { seed = 311, size = 512 } = opts;
  return memo(`tatami${seed}`, () => {
    const S = size;
    const n = makeNoise2D(seed);
    const p = shade(S, S, (u, v, o) => {
      const strand = Math.sin(v * S * 0.75) * 0.5 + 0.5;
      const fibre = n.fbm(u * 90, v * 8, 3) * 0.5 + 0.5;
      const k = 0.62 + strand * 0.10 + fibre * 0.22;
      o[0] = 0.72 * k; o[1] = 0.70 * k; o[2] = 0.42 * k;
    });
    // 縁 (へり) の黒帯
    p.ctx.fillStyle = '#14161c';
    p.ctx.fillRect(0, 0, S, S * 0.045); p.ctx.fillRect(0, S * 0.955, S, S * 0.045);
    const height = shade(S, S, (u, v, o) => {
      o[0] = o[1] = o[2] = clamp01(0.5 + Math.sin(v * S * 0.75) * 0.22 + (n.fbm(u * 60, v * 6, 2) * .5 + .5) * 0.16);
    });
    return {
      map: toTexture(p, { srgb: true, aniso: ANISO }),
      normalMap: toTexture(heightToNormal(height, 1.0), { aniso: ANISO }),
      roughnessMap: toTexture(toGray(height, (g) => clamp01(0.80 + g * 0.14)), { aniso: ANISO }),
    };
  });
}

export function dirtMaps(opts = {}) {
  const { seed = 407, size = 512, base = [42, 34, 26], pebbles = 260 } = opts;
  return memo(`dirt${seed}${base.join()}`, () => {
    const S = size;
    const n = makeNoise2D(seed);
    const p = shade(S, S, (u, v, o) => {
      const m = n.fbm(u * 6, v * 6, 5) * 0.5 + 0.5;
      const f = n.fbm(u * 40, v * 40, 3) * 0.5 + 0.5;
      const k = 0.65 + m * 0.4 + f * 0.22;
      o[0] = (base[0] / 255) * k; o[1] = (base[1] / 255) * k; o[2] = (base[2] / 255) * k;
    });
    const rng = makeRNG(seed + 1);
    for (let i = 0; i < pebbles; i++) {
      const x = rng() * S, y = rng() * S, r = rng.range(1, 4.2);
      const l = rng.range(28, 62);
      p.ctx.fillStyle = hsl(rng.range(24, 40), 8, l);
      p.ctx.beginPath(); p.ctx.ellipse(x, y, r, r * rng.range(.6, 1), rng() * TAU, 0, TAU); p.ctx.fill();
    }
    const height = shade(S, S, (u, v, o) => {
      o[0] = o[1] = o[2] = clamp01(0.45 + n.fbm(u * 14, v * 14, 5) * 0.45 + (n.fbm(u * 70, v * 70, 2) * .5 + .5) * 0.15);
    });
    return {
      map: toTexture(p, { srgb: true, aniso: ANISO }),
      normalMap: toTexture(heightToNormal(height, 1.7), { aniso: ANISO }),
      roughnessMap: toTexture(toGray(height, (g) => clamp01(0.88 - g * 0.10)), { aniso: ANISO }),
    };
  });
}

export function roofTileMaps(opts = {}) {
  const { seed = 509, size = 512, base = '#2b2f38', cols = 10, rows = 14 } = opts;
  return memo(`roof${seed}${base}${cols}${rows}`, () => {
    const S = size;
    const n = makeNoise2D(seed);
    const p = mkCanvas(S, S);
    p.ctx.fillStyle = base; p.ctx.fillRect(0, 0, S, S);
    const height = shade(S, S, (u, v, o) => {
      const cw = 1 / cols;
      const fx = (u % cw) / cw;
      const wave = Math.sin(fx * Math.PI);
      const rh = 1 / rows;
      const fy = (v % rh) / rh;
      const lip = smoothstep(fy * 6) * (1 - smoothstep((fy - 0.86) * 8));
      o[0] = o[1] = o[2] = clamp01(0.25 + wave * 0.55 * lip + (n.fbm(u * 30, v * 30, 3) * .5 + .5) * 0.10);
    });
    p.ctx.save(); p.ctx.globalAlpha = 0.45; p.ctx.globalCompositeOperation = 'overlay';
    p.ctx.drawImage(height.c, 0, 0); p.ctx.restore();
    overlayNoise(p, { scale: 5, amount: 0.24, seed: seed + 3, mode: 'multiply' });
    return {
      map: toTexture(p, { srgb: true, aniso: ANISO }),
      normalMap: toTexture(heightToNormal(height, 2.0), { aniso: ANISO }),
      roughnessMap: toTexture(toGray(height, (g) => clamp01(0.72 - g * 0.15)), { aniso: ANISO }),
    };
  });
}

export function paperMaps(opts = {}) {
  const { seed = 601, size = 256, base = '#e6dcc4' } = opts;
  return memo(`paper${seed}${base}`, () => {
    const S = size;
    const n = makeNoise2D(seed);
    const p = mkCanvas(S, S);
    p.ctx.fillStyle = base; p.ctx.fillRect(0, 0, S, S);
    // 和紙の繊維
    const rng = makeRNG(seed);
    for (let i = 0; i < 700; i++) {
      const x = rng() * S, y = rng() * S, a = rng() * TAU, l = rng.range(3, 22);
      p.ctx.strokeStyle = `rgba(255,255,255,${rng.range(.05, .2)})`;
      p.ctx.lineWidth = rng.range(.4, 1.1);
      p.ctx.beginPath(); p.ctx.moveTo(x, y); p.ctx.lineTo(x + Math.cos(a) * l, y + Math.sin(a) * l); p.ctx.stroke();
    }
    overlayNoise(p, { scale: 8, amount: 0.10, seed: seed + 1, mode: 'multiply' });
    const height = shade(S, S, (u, v, o) => {
      o[0] = o[1] = o[2] = clamp01(0.5 + n.fbm(u * 50, v * 50, 3) * 0.2);
    });
    return {
      map: toTexture(p, { srgb: true, aniso: ANISO }),
      normalMap: toTexture(heightToNormal(height, 0.5), { aniso: ANISO }),
    };
  });
}

// ────────────────────────────────────────────────
// VFX スプライト
// ────────────────────────────────────────────────
export function sprite(kind) {
  return memo(`sprite_${kind}`, () => {
    const S = 128;
    const p = mkCanvas(S, S);
    const { ctx } = p;
    const cx = S / 2, cy = S / 2;
    switch (kind) {
      case 'glow': {
        const g = ctx.createRadialGradient(cx, cy, 0, cx, cy, cx);
        g.addColorStop(0, 'rgba(255,255,255,1)');
        g.addColorStop(0.16, 'rgba(255,255,255,0.72)');
        g.addColorStop(0.42, 'rgba(255,255,255,0.20)');
        g.addColorStop(1, 'rgba(255,255,255,0)');
        ctx.fillStyle = g; ctx.fillRect(0, 0, S, S);
        break;
      }
      case 'spark': {
        // 中心の芯 + 十字の光条
        const g = ctx.createRadialGradient(cx, cy, 0, cx, cy, cx * 0.34);
        g.addColorStop(0, 'rgba(255,255,255,1)');
        g.addColorStop(0.5, 'rgba(255,240,200,0.5)');
        g.addColorStop(1, 'rgba(255,200,120,0)');
        ctx.fillStyle = g; ctx.fillRect(0, 0, S, S);
        ctx.globalCompositeOperation = 'lighter';
        for (const ang of [0, Math.PI / 2, Math.PI / 4, -Math.PI / 4]) {
          const len = ang % (Math.PI / 2) === 0 ? cx * 0.98 : cx * 0.5;
          const lg = ctx.createLinearGradient(cx - Math.cos(ang) * len, cy - Math.sin(ang) * len, cx + Math.cos(ang) * len, cy + Math.sin(ang) * len);
          lg.addColorStop(0, 'rgba(255,220,150,0)');
          lg.addColorStop(0.5, 'rgba(255,250,230,0.85)');
          lg.addColorStop(1, 'rgba(255,220,150,0)');
          ctx.strokeStyle = lg; ctx.lineWidth = ang % (Math.PI / 2) === 0 ? 2.4 : 1.2;
          ctx.beginPath();
          ctx.moveTo(cx - Math.cos(ang) * len, cy - Math.sin(ang) * len);
          ctx.lineTo(cx + Math.cos(ang) * len, cy + Math.sin(ang) * len);
          ctx.stroke();
        }
        break;
      }
      case 'smoke': {
        const n = makeNoise2D(9);
        const img = ctx.createImageData(S, S);
        for (let y = 0; y < S; y++) for (let x = 0; x < S; x++) {
          const u = x / S, v = y / S;
          const d = Math.hypot(u - .5, v - .5) * 2;
          const f = n.fbm(u * 4, v * 4, 5) * 0.5 + 0.5;
          const a = clamp01((1 - d) * 1.25) * clamp01(f * 1.5) ;
          const i = (y * S + x) * 4;
          img.data[i] = img.data[i + 1] = img.data[i + 2] = 255;
          img.data[i + 3] = a * a * 255;
        }
        ctx.putImageData(img, 0, 0);
        break;
      }
      case 'ring': {
        ctx.globalCompositeOperation = 'lighter';
        for (let i = 0; i < 3; i++) {
          const r = cx * (0.72 + i * 0.08);
          ctx.strokeStyle = `rgba(255,255,255,${0.5 - i * 0.14})`;
          ctx.lineWidth = 6 - i * 1.6;
          ctx.beginPath(); ctx.arc(cx, cy, r, 0, TAU); ctx.stroke();
        }
        ctx.filter = 'blur(2px)';
        ctx.drawImage(p.c, 0, 0);
        ctx.filter = 'none';
        break;
      }
      case 'slash': {
        // 三日月型の斬撃マスク
        const g = ctx.createLinearGradient(0, 0, S, 0);
        g.addColorStop(0, 'rgba(255,255,255,0)');
        g.addColorStop(0.22, 'rgba(255,255,255,0.55)');
        g.addColorStop(0.62, 'rgba(255,255,255,1)');
        g.addColorStop(1, 'rgba(255,255,255,0)');
        ctx.fillStyle = g;
        ctx.beginPath();
        ctx.moveTo(0, cy);
        ctx.quadraticCurveTo(cx, cy - S * 0.46, S, cy);
        ctx.quadraticCurveTo(cx, cy - S * 0.16, 0, cy);
        ctx.closePath(); ctx.fill();
        break;
      }
      case 'petal': {
        // 桜の花びら
        ctx.translate(cx, cy);
        const g = ctx.createLinearGradient(0, -cy * .8, 0, cy * .8);
        g.addColorStop(0, 'rgba(255,236,244,1)');
        g.addColorStop(0.6, 'rgba(255,196,216,1)');
        g.addColorStop(1, 'rgba(240,150,180,0.9)');
        ctx.fillStyle = g;
        ctx.beginPath();
        ctx.moveTo(0, -cy * 0.82);
        ctx.bezierCurveTo(cx * 0.62, -cy * 0.44, cx * 0.5, cy * 0.5, 0, cy * 0.8);
        ctx.bezierCurveTo(-cx * 0.5, cy * 0.5, -cx * 0.62, -cy * 0.44, 0, -cy * 0.82);
        ctx.fill();
        // 先端の切れ込み
        ctx.globalCompositeOperation = 'destination-out';
        ctx.beginPath();
        ctx.moveTo(0, -cy * 0.86); ctx.lineTo(cx * 0.13, -cy * 0.6); ctx.lineTo(-cx * 0.13, -cy * 0.6);
        ctx.closePath(); ctx.fill();
        break;
      }
      case 'leaf': {
        ctx.translate(cx, cy);
        ctx.fillStyle = '#4a7a34';
        ctx.beginPath();
        ctx.moveTo(0, -cy * 0.9);
        ctx.quadraticCurveTo(cx * 0.34, 0, 0, cy * 0.9);
        ctx.quadraticCurveTo(-cx * 0.34, 0, 0, -cy * 0.9);
        ctx.fill();
        ctx.strokeStyle = 'rgba(30,60,20,0.6)'; ctx.lineWidth = 1.6;
        ctx.beginPath(); ctx.moveTo(0, -cy * 0.85); ctx.lineTo(0, cy * 0.85); ctx.stroke();
        break;
      }
      case 'blood': {
        const n = makeNoise2D(21);
        const img = ctx.createImageData(S, S);
        for (let y = 0; y < S; y++) for (let x = 0; x < S; x++) {
          const u = x / S, v = y / S;
          const d = Math.hypot(u - .5, v - .5) * 2;
          const f = n.fbm(u * 6, v * 6, 4) * 0.5 + 0.5;
          const a = clamp01((1 - d * (0.7 + f * 0.6)) * 1.6);
          const i = (y * S + x) * 4;
          img.data[i] = 190; img.data[i + 1] = 22; img.data[i + 2] = 26;
          img.data[i + 3] = a * a * 255;
        }
        ctx.putImageData(img, 0, 0);
        break;
      }
      case 'dust': {
        const g = ctx.createRadialGradient(cx, cy, 0, cx, cy, cx);
        g.addColorStop(0, 'rgba(220,210,190,0.55)');
        g.addColorStop(0.5, 'rgba(200,190,170,0.20)');
        g.addColorStop(1, 'rgba(190,180,160,0)');
        ctx.fillStyle = g; ctx.fillRect(0, 0, S, S);
        overlayNoise(p, { scale: 5, amount: 0.5, seed: 12, mode: 'destination-in' });
        break;
      }
      case 'shard': {
        ctx.fillStyle = '#ffffff';
        ctx.beginPath();
        ctx.moveTo(cx, 4); ctx.lineTo(S - 10, cy * 1.2); ctx.lineTo(cx * 0.9, S - 6); ctx.lineTo(8, cy);
        ctx.closePath(); ctx.fill();
        break;
      }
      default: {
        ctx.fillStyle = '#fff'; ctx.fillRect(0, 0, S, S);
      }
    }
    return toTexture(p, { srgb: true, aniso: 2, wrap: THREE.ClampToEdgeWrapping });
  });
}

// ────────────────────────────────────────────────
// 環境マップ (簡易 HDR 風): 空 + 地面のグラデ球
// ────────────────────────────────────────────────
export function makeEnvTexture(renderer, opts = {}) {
  const {
    top = '#1a2740', horizon = '#3d4256', bottom = '#0a0b0e',
    sun = '#ffd9a0', sunDir = [0.4, 0.6, 0.3], sunSize = 0.06, sunIntensity = 2.4,
  } = opts;
  const S = 256;
  const p = shade(S * 2, S, (u, v, o) => {
    const th = (1 - v) * Math.PI;      // 0=top
    const ph = u * TAU;
    const y = Math.cos(th);
    const c = y > 0
      ? mixHex(horizon, top, Math.pow(y, 0.62))
      : mixHex(horizon, bottom, Math.pow(-y, 0.5));
    // 太陽
    const dx = Math.sin(th) * Math.cos(ph), dy = y, dz = Math.sin(th) * Math.sin(ph);
    const sl = Math.hypot(sunDir[0], sunDir[1], sunDir[2]) || 1;
    const dot = (dx * sunDir[0] + dy * sunDir[1] + dz * sunDir[2]) / sl;
    const s = Math.pow(clamp01((dot - (1 - sunSize)) / sunSize), 1.4) * sunIntensity;
    const sc = hexToRgb(sun);
    o[0] = c[0] / 255 + sc[0] / 255 * s;
    o[1] = c[1] / 255 + sc[1] / 255 * s;
    o[2] = c[2] / 255 + sc[2] / 255 * s;
  });
  const tex = toTexture(p, { srgb: true, aniso: 1, wrap: THREE.RepeatWrapping });
  tex.mapping = THREE.EquirectangularReflectionMapping;
  const pmrem = new THREE.PMREMGenerator(renderer);
  pmrem.compileEquirectangularShader();
  const env = pmrem.fromEquirectangular(tex).texture;
  pmrem.dispose();
  tex.dispose();
  return env;
}

// ── 色ユーティリティ ──
export function hexToRgb(h) {
  h = h.replace('#', '');
  if (h.length === 3) h = h.split('').map((c) => c + c).join('');
  const v = parseInt(h, 16);
  return [(v >> 16) & 255, (v >> 8) & 255, v & 255];
}
function mixHex(a, b, t) {
  const A = hexToRgb(a), B = hexToRgb(b);
  return [lerp(A[0], B[0], t), lerp(A[1], B[1], t), lerp(A[2], B[2], t)];
}
export function hslToRgb(h, s, l) {
  if (s === 0) return [l, l, l];
  const q = l < 0.5 ? l * (1 + s) : l + s - l * s;
  const p = 2 * l - q;
  const f = (t) => {
    if (t < 0) t += 1; if (t > 1) t -= 1;
    if (t < 1 / 6) return p + (q - p) * 6 * t;
    if (t < 1 / 2) return q;
    if (t < 2 / 3) return p + (q - p) * (2 / 3 - t) * 6;
    return p;
  };
  return [f(h + 1 / 3), f(h), f(h - 1 / 3)];
}
