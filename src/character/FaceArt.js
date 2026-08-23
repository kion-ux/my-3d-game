// ============================================================
// 顔テクスチャ生成
//   頭部ローカル 3D 座標 → 球面 UV へ投影して描画するため、
//   極付近の歪みを自動的に補正できる。
//   眉 / 睫毛 / 二重の線 / 唇 / 鼻の陰影 / 輪郭のコントゥア / 傷跡 を描く。
// ============================================================
import * as THREE from 'three';
import { mkCanvas, shade, overlayNoise, heightToNormal, toGray, blur, toTexture, hsl } from '../gfx/CanvasKit.js';
import { hslToRgb } from '../gfx/Textures.js';
import { makeNoise2D, makeRNG, clamp, clamp01, lerp, smoothstep, TAU } from '../core/util.js';

/** 頭部ジオメトリの基準 (Body.js と共有) */
export const HEAD = {
  center: [0, 1.660, 0.004],
  radius: 0.098,
  scale: [0.790, 1.175, 1.000],   // x(幅=155mm) y(高=230mm) z(奥行=196mm)
};

/** 顔の基準寸法 (すべて頭部楕円体の表面座標で指定する) */
export const FACE = {
  eyeY: 1.6585,        // 目の中心の高さ
  browY: 1.6870,       // 眉
  noseTipY: 1.6225,    // 鼻先
  noseBaseY: 1.6155,   // 小鼻の下
  mouthY: 1.5905,      // 口裂
  chinY: 1.5460,       // 顎先
  crownY: 1.7700,
  eyeInnerX: 0.0125,
  eyeOuterX: 0.0450,
  browInnerX: 0.0120,
  browOuterX: 0.0510,
  noseHalfW: 0.0170,
  mouthHalfW: 0.0240,
  hairlineY: 1.7130,
};

/** 頭部楕円体の前面 (z>0) の表面点を返す。x,y はワールド座標。 */
export function surfacePoint(x, y, head = HEAD) {
  const dx = (x - head.center[0]) / head.scale[0];
  const dy = (y - head.center[1]) / head.scale[1];
  const rem = head.radius * head.radius - dx * dx - dy * dy;
  const dz = Math.sqrt(Math.max(1e-6, rem));
  return [x, y, head.center[2] + dz * head.scale[2]];
}
/** 表面点を法線方向へ少しオフセット */
export function surfaceOffset(x, y, d, head = HEAD) {
  const p = surfacePoint(x, y, head);
  const nx = (p[0] - head.center[0]) / (head.scale[0] * head.scale[0]);
  const ny = (p[1] - head.center[1]) / (head.scale[1] * head.scale[1]);
  const nz = (p[2] - head.center[2]) / (head.scale[2] * head.scale[2]);
  const l = Math.hypot(nx, ny, nz) || 1;
  return [p[0] + nx / l * d, p[1] + ny / l * d, p[2] + nz / l * d];
}

/** 頭部ローカル座標 (ワールド) → キャンバス座標 */
export function makeProjector(W, H, head = HEAD) {
  return (x, y, z) => {
    const dx = (x - head.center[0]) / head.scale[0];
    const dy = (y - head.center[1]) / head.scale[1];
    const dz = (z - head.center[2]) / head.scale[2];
    const len = Math.hypot(dx, dy, dz) || 1e-6;
    const nx = dx / len, ny = dy / len, nz = dz / len;
    const theta = Math.acos(clamp(ny, -1, 1));
    let phi = Math.atan2(nz, -nx);
    if (phi < 0) phi += TAU;
    return [(phi / TAU) * W, (theta / Math.PI) * H];
  };
}

/** 3D 点列をキャンバスのパスへ */
function path3(ctx, P, pts, close = false) {
  ctx.beginPath();
  for (let i = 0; i < pts.length; i++) {
    const [x, y] = P(pts[i][0], pts[i][1], pts[i][2]);
    if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
  }
  if (close) ctx.closePath();
}

/** 3D の楕円弧を点列にする (顔面の球に貼り付く) */
function arc3(cx, cy, cz, rx, ry, a0, a1, steps = 24, bow = 0) {
  const out = [];
  for (let i = 0; i <= steps; i++) {
    const t = i / steps;
    const a = lerp(a0, a1, t);
    const b = Math.sin(t * Math.PI) * bow;
    out.push([cx + Math.cos(a) * rx, cy + Math.sin(a) * ry + b, cz]);
  }
  return out;
}

/**
 * 顔テクスチャを生成する。
 * @param {Object} o
 *   skin: {hue,sat,light}
 *   brow: 眉の色・太さ・角度
 *   scar: 傷跡を入れるか
 *   lipTone, eyeShadow, gender, age
 */
export function faceMaps(o = {}) {
  const {
    size = 1024,
    skin = { hue: 26, sat: 36, light: 66 },
    browColor = '#161013', browThick = 1.0, browRaise = 0, browLen = 1.0,
    lashStrength = 1.0, lipTone = '#a1585a', lipStrength = 0.5,
    scar = 0, stubble = 0, seed = 5, sharp = 1.0, eyeSocket = 1.0,
    warPaint = null, marks = null, pale = 0, F = FACE,
  } = o;
  const W = size, H = size;
  const P3 = makeProjector(W, H);
  /** 表面座標 (x,y) → キャンバス座標 */
  const P = (x, y, off = 0) => { const p = off ? surfaceOffset(x, y, off) : surfacePoint(x, y); return P3(p[0], p[1], p[2]); };
  const n = makeNoise2D(seed);
  const n2 = makeNoise2D(seed + 33);

  // ── 下地: 肌 ──
  const p = shade(W, H, (u, v, out) => {
    const macro = n.fbm(u * 3.4, v * 3.4, 5) * 0.5 + 0.5;
    const meso = n2.fbm(u * 13, v * 13, 4) * 0.5 + 0.5;
    const micro = n.fbm(u * 70, v * 70, 2) * 0.5 + 0.5;
    const blood = smoothstep((macro - 0.44) * 2.4);
    const L = skin.light + (meso - .5) * 5 + (micro - .5) * 2.5 - blood * 1.8 - pale * 8;
    const Hh = skin.hue + (blood - .5) * 7 - (meso - .5) * 3;
    const S = skin.sat + blood * 7 - pale * 10;
    const c = hslToRgb(Hh / 360, clamp01(S / 100), clamp01(L / 100));
    out[0] = c[0]; out[1] = c[1]; out[2] = c[2];
  });
  const { ctx } = p;
  ctx.lineCap = 'round'; ctx.lineJoin = 'round';

  const shadow = mkCanvas(W, H);
  const sc = shadow.ctx;
  sc.lineCap = 'round'; sc.lineJoin = 'round';

  const EY = F.eyeY;

  /** 目の開口カーブ (上/下) を表面座標で作る */
  const eyeCurve = (side, upper) => {
    const pts = [];
    const N = 26;
    for (let i = 0; i <= N; i++) {
      const t = i / N;
      const x = side * lerp(F.eyeInnerX, F.eyeOuterX, t);
      const bow = upper
        ? Math.sin(Math.pow(t, 0.82) * Math.PI) * 0.0090 * sharp
        : -Math.sin(Math.pow(t, 1.10) * Math.PI) * 0.0056;
      // 目尻がわずかに上がる
      const rise = t * 0.0026 * sharp;
      pts.push([x, EY + bow + rise + (upper ? 0.0012 : -0.0010)]);
    }
    return pts;
  };

  // ── 眼窩の陰 ──
  for (const side of [1, -1]) {
    const [cx, cy] = P(side * 0.030, EY + 0.006);
    const g = sc.createRadialGradient(cx, cy, 2, cx, cy, 58);
    g.addColorStop(0, `rgba(66,36,32,${0.44 * eyeSocket})`);
    g.addColorStop(0.55, `rgba(66,36,32,${0.20 * eyeSocket})`);
    g.addColorStop(1, 'rgba(74,42,38,0)');
    sc.fillStyle = g; sc.beginPath(); sc.arc(cx, cy, 58, 0, TAU); sc.fill();
  }

  // ── 眉 ──
  for (const side of [1, -1]) {
    const y0 = F.browY + browRaise;
    const spine = [];
    for (let i = 0; i <= 22; i++) {
      const t = i / 22;
      const x = side * lerp(F.browInnerX, F.browOuterX * browLen, t);
      // 眉山は t≈0.62
      const y = y0 + Math.sin(Math.pow(t, 0.9) * Math.PI) * 0.0052 - t * t * 0.0090;
      spine.push([x, y]);
    }
    const rng = makeRNG(seed + (side > 0 ? 1 : 2));
    for (let k = 0; k < 420; k++) {
      const t = Math.pow(rng(), 0.9);
      const i = Math.min(spine.length - 2, Math.floor(t * (spine.length - 1)));
      const f = t * (spine.length - 1) - i;
      const bx = lerp(spine[i][0], spine[i + 1][0], f);
      const by = lerp(spine[i][1], spine[i + 1][1], f);
      const thick = (1 - Math.pow(t, 1.8)) * 0.0050 * browThick + 0.0012;
      const off = rng.range(-thick, thick * 0.9);
      const dx = side * rng.range(0.0018, 0.0070) * (0.35 + t);
      const dy = rng.range(0.0012, 0.0040) * (1 - t * 0.55);
      const [x0, y0c] = P(bx, by + off);
      const [x1, y1c] = P(bx + dx, by + off + dy);
      ctx.strokeStyle = browColor;
      ctx.globalAlpha = rng.range(0.42, 0.98) * (1 - t * 0.16);
      ctx.lineWidth = rng.range(1.4, 3.2);
      ctx.beginPath(); ctx.moveTo(x0, y0c); ctx.lineTo(x1, y1c); ctx.stroke();
    }
    ctx.globalAlpha = 1;
  }

  // ── 上瞼のライン(睫毛) ──
  for (const side of [1, -1]) {
    const up = eyeCurve(side, true);
    ctx.strokeStyle = '#150a0d';
    for (let i = 0; i < up.length - 1; i++) {
      const t = i / (up.length - 1);
      const [x0, y0] = P(up[i][0], up[i][1]);
      const [x1, y1] = P(up[i + 1][0], up[i + 1][1]);
      ctx.lineWidth = lerp(2.0, 5.0, Math.pow(t, 1.4)) * lashStrength;
      ctx.globalAlpha = lerp(0.68, 1, t);
      ctx.beginPath(); ctx.moveTo(x0, y0); ctx.lineTo(x1, y1); ctx.stroke();
    }
    // 目尻の跳ね
    const tip = up[up.length - 1];
    const [tx, ty] = P(tip[0], tip[1]);
    const [ex, ey] = P(tip[0] + side * 0.0075, tip[1] + 0.0042);
    ctx.lineWidth = 3.0 * lashStrength; ctx.globalAlpha = 0.92;
    ctx.beginPath(); ctx.moveTo(tx, ty); ctx.quadraticCurveTo((tx + ex) / 2, ty - 1.5, ex, ey); ctx.stroke();
    // 睫毛
    const rng = makeRNG(seed + 40 + (side > 0 ? 0 : 1));
    for (let k = 0; k < 38; k++) {
      const t = 0.12 + rng() * 0.84;
      const i = Math.floor(t * (up.length - 1));
      const [ax, ay] = P(up[i][0], up[i][1]);
      const [bx2, by2] = P(up[i][0] + side * 0.0032 * rng.range(.4, 1.5), up[i][1] + 0.0048 * rng.range(.5, 1.4));
      ctx.lineWidth = rng.range(0.7, 1.7); ctx.globalAlpha = rng.range(.35, .85);
      ctx.beginPath(); ctx.moveTo(ax, ay); ctx.lineTo(bx2, by2); ctx.stroke();
    }
    ctx.globalAlpha = 1;

    // 二重の線
    sc.strokeStyle = 'rgba(98,58,52,0.40)'; sc.lineWidth = 2.4;
    sc.beginPath();
    up.forEach(([x, y], i) => { const [a, b] = P(x * 1.02, y + 0.0058); i ? sc.lineTo(a, b) : sc.moveTo(a, b); });
    sc.stroke();

    // 下瞼
    const low = eyeCurve(side, false);
    ctx.strokeStyle = 'rgba(76,42,40,0.60)'; ctx.lineWidth = 1.6;
    ctx.beginPath();
    low.forEach(([x, y], i) => { const [a, b] = P(x, y); i ? ctx.lineTo(a, b) : ctx.moveTo(a, b); });
    ctx.stroke();
    // 涙袋
    sc.strokeStyle = 'rgba(255,226,208,0.18)'; sc.lineWidth = 5;
    sc.beginPath();
    low.forEach(([x, y], i) => { const [a, b] = P(x, y - 0.0034); i ? sc.lineTo(a, b) : sc.moveTo(a, b); });
    sc.stroke();
  }

  // ── 鼻 ──
  {
    // 鼻筋のハイライト
    sc.strokeStyle = 'rgba(255,238,216,0.22)'; sc.lineWidth = 8;
    sc.beginPath();
    [[0, EY + 0.014], [0, F.noseTipY + 0.014], [0, F.noseTipY + 0.002]].forEach(([x, y], i) => {
      const [a, b] = P(x, y); i ? sc.lineTo(a, b) : sc.moveTo(a, b);
    });
    sc.stroke();
    for (const side of [1, -1]) {
      // 鼻の側面の陰
      sc.strokeStyle = 'rgba(88,46,40,0.30)'; sc.lineWidth = 6;
      sc.beginPath();
      [[side * 0.0068, EY + 0.008], [side * 0.0100, F.noseTipY + 0.012],
       [side * 0.0150, F.noseBaseY + 0.004], [side * 0.0140, F.noseBaseY - 0.004]].forEach(([x, y], i) => {
        const [a, b] = P(x, y); i ? sc.lineTo(a, b) : sc.moveTo(a, b);
      });
      sc.stroke();
      // 鼻孔
      ctx.fillStyle = 'rgba(48,22,20,0.78)';
      ctx.beginPath();
      for (let i = 0; i <= 16; i++) {
        const a2 = (i / 16) * TAU;
        const [ax, ay] = P(side * 0.0088 + Math.cos(a2) * 0.0035, F.noseBaseY - 0.0022 + Math.sin(a2) * 0.0018);
        i ? ctx.lineTo(ax, ay) : ctx.moveTo(ax, ay);
      }
      ctx.closePath(); ctx.fill();
    }
    // 鼻の下の影
    sc.strokeStyle = 'rgba(82,44,38,0.24)'; sc.lineWidth = 7;
    sc.beginPath();
    [[-0.012, F.noseBaseY - 0.004], [0, F.noseBaseY - 0.006], [0.012, F.noseBaseY - 0.004]].forEach(([x, y], i) => {
      const [a, b] = P(x, y); i ? sc.lineTo(a, b) : sc.moveTo(a, b);
    });
    sc.stroke();
  }

  // ── 唇 ──
  {
    const MY = F.mouthY, HW = F.mouthHalfW;
    const upper = [], lower = [], mid = [];
    for (let i = 0; i <= 26; i++) {
      const t = i / 26, x = lerp(-HW, HW, t);
      const k = Math.cos((t - 0.5) * Math.PI);
      const cupid = Math.max(0, 1 - Math.abs(t - 0.5) * 7) * 0.0014;
      upper.push([x, MY + k * 0.0044 + cupid]);
      lower.push([x, MY - k * 0.0072]);
      mid.push([x, MY + k * 0.0004]);
    }
    ctx.save();
    ctx.globalAlpha = lipStrength;
    ctx.fillStyle = lipTone;
    ctx.beginPath();
    upper.forEach(([x, y], i) => { const [a, b] = P(x, y); i ? ctx.lineTo(a, b) : ctx.moveTo(a, b); });
    for (let i = lower.length - 1; i >= 0; i--) { const [a, b] = P(lower[i][0], lower[i][1]); ctx.lineTo(a, b); }
    ctx.closePath();
    ctx.filter = 'blur(5px)'; ctx.fill(); ctx.filter = 'none';
    ctx.restore();
    ctx.strokeStyle = 'rgba(56,24,26,0.80)'; ctx.lineWidth = 2.4; ctx.globalAlpha = 1;
    ctx.beginPath();
    mid.forEach(([x, y], i) => { const [a, b] = P(x, y); i ? ctx.lineTo(a, b) : ctx.moveTo(a, b); });
    ctx.stroke();
    sc.strokeStyle = 'rgba(255,232,216,0.22)'; sc.lineWidth = 5;
    sc.beginPath();
    lower.forEach(([x, y], i) => { const [a, b] = P(x * 0.68, y + 0.0014); i ? sc.lineTo(a, b) : sc.moveTo(a, b); });
    sc.stroke();
    for (const side of [1, -1]) {
      const [cx, cy] = P(side * (HW + 0.0008), MY);
      const g = sc.createRadialGradient(cx, cy, 1, cx, cy, 18);
      g.addColorStop(0, 'rgba(70,34,32,0.44)'); g.addColorStop(1, 'rgba(70,34,32,0)');
      sc.fillStyle = g; sc.beginPath(); sc.arc(cx, cy, 18, 0, TAU); sc.fill();
    }
    // オトガイ溝
    sc.strokeStyle = 'rgba(92,52,44,0.14)'; sc.lineWidth = 11;
    sc.beginPath();
    [[-0.009, MY - 0.017], [0.009, MY - 0.017]].forEach(([x, y], i) => { const [a, b] = P(x, y); i ? sc.lineTo(a, b) : sc.moveTo(a, b); });
    sc.stroke();
  }

  // ── 輪郭 ──
  for (const side of [1, -1]) {
    // 頬骨ハイライト
    const [cx, cy] = P(side * 0.050, EY - 0.014);
    const g = sc.createRadialGradient(cx, cy, 2, cx, cy, 52);
    g.addColorStop(0, 'rgba(255,228,206,0.22)'); g.addColorStop(1, 'rgba(255,228,206,0)');
    sc.fillStyle = g; sc.beginPath(); sc.arc(cx, cy, 52, 0, TAU); sc.fill();
    // 頬のこけ
    sc.strokeStyle = 'rgba(96,52,44,0.20)'; sc.lineWidth = 18;
    sc.beginPath();
    [[side * 0.058, EY - 0.024], [side * 0.048, EY - 0.050], [side * 0.034, EY - 0.070]].forEach(([x, y], i) => {
      const [a, b] = P(x, y); i ? sc.lineTo(a, b) : sc.moveTo(a, b);
    });
    sc.stroke();
    // 法令線
    sc.strokeStyle = 'rgba(94,52,46,0.16)'; sc.lineWidth = 5;
    sc.beginPath();
    [[side * 0.0165, F.noseBaseY + 0.002], [side * 0.0250, F.mouthY + 0.010], [side * 0.0270, F.mouthY - 0.006]].forEach(([x, y], i) => {
      const [a, b] = P(x, y); i ? sc.lineTo(a, b) : sc.moveTo(a, b);
    });
    sc.stroke();
    // こめかみの陰
    sc.strokeStyle = 'rgba(86,48,42,0.14)'; sc.lineWidth = 22;
    sc.beginPath();
    [[side * 0.060, EY + 0.040], [side * 0.066, EY + 0.006]].forEach(([x, y], i) => { const [a, b] = P(x, y); i ? sc.lineTo(a, b) : sc.moveTo(a, b); });
    sc.stroke();
    // 顎ライン
    sc.strokeStyle = 'rgba(70,38,34,0.20)'; sc.lineWidth = 13;
    sc.beginPath();
    [[side * 0.056, EY - 0.056], [side * 0.046, EY - 0.084], [side * 0.022, F.chinY + 0.006]].forEach(([x, y], i) => {
      const [a, b] = P(x, y); i ? sc.lineTo(a, b) : sc.moveTo(a, b);
    });
    sc.stroke();
  }
  {
    const [fx, fy] = P(0, EY + 0.050);
    const fg = sc.createRadialGradient(fx, fy, 4, fx, fy, 100);
    fg.addColorStop(0, 'rgba(255,234,212,0.18)'); fg.addColorStop(1, 'rgba(255,234,212,0)');
    sc.fillStyle = fg; sc.beginPath(); sc.arc(fx, fy, 100, 0, TAU); sc.fill();
    // 眉間の縦じわ
    sc.strokeStyle = 'rgba(92,52,46,0.14)'; sc.lineWidth = 3;
    for (const side of [1, -1]) {
      sc.beginPath();
      [[side * 0.005, EY + 0.024], [side * 0.007, EY + 0.040]].forEach(([x, y], i) => { const [a, b] = P(x, y); i ? sc.lineTo(a, b) : sc.moveTo(a, b); });
      sc.stroke();
    }
  }

  // ── 無精髭 ──
  if (stubble > 0) {
    const rng = makeRNG(seed + 71);
    ctx.fillStyle = `rgba(30,24,26,${0.5 * stubble})`;
    for (let i = 0; i < 6000; i++) {
      const a = rng.range(-1, 1), b = rng.range(-1, 1);
      if (Math.hypot(a, b * 1.35) > 1) continue;
      const [px, py] = P(a * 0.050, F.mouthY - 0.020 + b * 0.030);
      ctx.fillRect(px, py, rng.range(1, 2.2), rng.range(1, 2.2));
    }
  }

  // ── 傷跡 (左目の上から頬へ) ──
  if (scar > 0) {
    const pts = [];
    for (let i = 0; i <= 20; i++) {
      const t = i / 20;
      pts.push([lerp(-0.026, -0.058, t), lerp(F.browY + 0.014, EY - 0.030, t) + Math.sin(t * 6) * 0.0014]);
    }
    const draw = (c, style, w, dx = 0, dy = 0) => {
      c.strokeStyle = style; c.lineWidth = w;
      c.beginPath();
      pts.forEach(([x, y], i) => { const [a, b] = P(x + dx, y + dy); i ? c.lineTo(a, b) : c.moveTo(a, b); });
      c.stroke();
    };
    draw(ctx, `rgba(198,136,124,${0.55 * scar})`, 3.2);
    draw(ctx, `rgba(142,80,74,${0.40 * scar})`, 1.3, 0.0008, 0.0008);
    draw(sc, `rgba(255,222,208,${0.20 * scar})`, 6, -0.0016, -0.0016);
  }

  if (warPaint) {
    ctx.save();
    ctx.globalAlpha = warPaint.alpha ?? 0.85;
    ctx.strokeStyle = warPaint.color ?? '#8c1420';
    ctx.lineWidth = warPaint.width ?? 14;
    for (const side of [1, -1]) {
      ctx.beginPath();
      [[side * 0.010, EY + 0.048], [side * 0.026, EY + 0.008],
       [side * 0.042, EY - 0.038], [side * 0.036, EY - 0.072]].forEach(([x, y], i) => {
        const [a, b] = P(x, y); i ? ctx.lineTo(a, b) : ctx.moveTo(a, b);
      });
      ctx.stroke();
    }
    ctx.restore();
  }
  if (marks) marks(ctx, P, F);

  const softShadow = blur(shadow, 7);
  ctx.save(); ctx.globalAlpha = 0.95; ctx.drawImage(softShadow.c, 0, 0); ctx.restore();
  overlayNoise(p, { scale: 90, amount: 0.045, seed: seed + 5, mode: 'overlay' });

  // ── 法線・粗さ ──
  const height = shade(W, H, (u, v, out) => {
    let h = 0.5 + n2.fbm(u * 45, v * 45, 3) * 0.06;
    const pore = n.fbm(u * 170, v * 170, 2);
    h += pore > 0.34 ? -(pore - 0.34) * 0.34 : 0;
    out[0] = out[1] = out[2] = clamp01(h);
  });
  {
    const hc = height.ctx;
    hc.save(); hc.filter = 'blur(3px)';
    hc.strokeStyle = 'rgba(255,255,255,0.5)'; hc.lineWidth = 13;
    hc.beginPath();
    [[-0.019, F.mouthY + 0.002], [0, F.mouthY + 0.003], [0.019, F.mouthY + 0.002]].forEach(([x, y], i) => {
      const [a, b] = P(x, y); i ? hc.lineTo(a, b) : hc.moveTo(a, b);
    });
    hc.stroke();
    hc.strokeStyle = 'rgba(0,0,0,0.55)'; hc.lineWidth = 4;
    hc.beginPath();
    [[-0.022, F.mouthY], [0, F.mouthY], [0.022, F.mouthY]].forEach(([x, y], i) => {
      const [a, b] = P(x, y); i ? hc.lineTo(a, b) : hc.moveTo(a, b);
    });
    hc.stroke();
    hc.filter = 'none'; hc.restore();
  }
  const nrm = heightToNormal(height, 0.55);
  const rough = shade(W, H, (u, v, out) => {
    const base = 0.55 + (n2.fbm(u * 10, v * 10, 3) * .5 + .5) * 0.16;
    out[0] = out[1] = out[2] = clamp01(base);
  });
  {
    const rc = rough.ctx;
    rc.save(); rc.filter = 'blur(24px)';
    rc.fillStyle = 'rgba(64,64,64,0.72)';
    const oily = [[0, EY + 0.048, 72], [0, F.noseTipY + 0.008, 30], [0.046, EY - 0.014, 40], [-0.046, EY - 0.014, 40]];
    for (const [x, y, r] of oily) { const [a, b] = P(x, y); rc.beginPath(); rc.arc(a, b, r, 0, TAU); rc.fill(); }
    rc.filter = 'none'; rc.restore();
  }

  return {
    map: toTexture(p, { srgb: true, aniso: 8, wrap: THREE.ClampToEdgeWrapping }),
    normalMap: toTexture(nrm, { aniso: 8, wrap: THREE.ClampToEdgeWrapping }),
    roughnessMap: toTexture(rough, { aniso: 8, wrap: THREE.ClampToEdgeWrapping }),
  };
}

/** 虹彩テクスチャ (眼球用) */
export function irisMap(o = {}) {
  const { color = '#3c2a1e', ring = '#0d0a08', size = 256, seed = 3, pupil = 0.30, glow = 0 } = o;
  const S = size;
  const p = mkCanvas(S, S);
  const { ctx } = p;
  const c = S / 2;
  ctx.fillStyle = '#f4efe6'; ctx.fillRect(0, 0, S, S);   // 強膜
  // 強膜の血管
  const rng = makeRNG(seed + 12);
  ctx.lineCap = 'round';
  for (let i = 0; i < 26; i++) {
    const a = rng() * TAU, r0 = c * rng.range(0.62, 0.98);
    ctx.strokeStyle = `rgba(196,92,86,${rng.range(0.08, 0.26)})`;
    ctx.lineWidth = rng.range(0.5, 1.5);
    ctx.beginPath();
    let x = c + Math.cos(a) * r0, y = c + Math.sin(a) * r0;
    ctx.moveTo(x, y);
    for (let k = 0; k < 4; k++) {
      x += Math.cos(a + Math.PI + rng.range(-.7, .7)) * rng.range(4, 12);
      y += Math.sin(a + Math.PI + rng.range(-.7, .7)) * rng.range(4, 12);
      ctx.lineTo(x, y);
    }
    ctx.stroke();
  }
  // 虹彩
  const irisR = c * 0.52;
  const g = ctx.createRadialGradient(c, c, irisR * pupil, c, c, irisR);
  g.addColorStop(0, ring);
  g.addColorStop(0.28, color);
  g.addColorStop(0.82, color);
  g.addColorStop(1, ring);
  ctx.fillStyle = g;
  ctx.beginPath(); ctx.arc(c, c, irisR, 0, TAU); ctx.fill();
  // 虹彩の繊維
  const rng2 = makeRNG(seed);
  for (let i = 0; i < 260; i++) {
    const a = rng2() * TAU;
    const r0 = irisR * rng2.range(pupil, 0.55);
    const r1 = irisR * rng2.range(0.72, 1.0);
    ctx.strokeStyle = rng2() > 0.5
      ? `rgba(255,240,210,${rng2.range(0.05, 0.28)})`
      : `rgba(10,6,4,${rng2.range(0.08, 0.34)})`;
    ctx.lineWidth = rng2.range(0.6, 2.0);
    ctx.beginPath();
    ctx.moveTo(c + Math.cos(a) * r0, c + Math.sin(a) * r0);
    ctx.lineTo(c + Math.cos(a + rng2.range(-.08, .08)) * r1, c + Math.sin(a + rng2.range(-.08, .08)) * r1);
    ctx.stroke();
  }
  // 瞳孔
  ctx.fillStyle = '#050405';
  ctx.beginPath(); ctx.arc(c, c, irisR * pupil, 0, TAU); ctx.fill();
  // 縁の暗環
  ctx.strokeStyle = 'rgba(6,4,4,0.85)'; ctx.lineWidth = irisR * 0.10;
  ctx.beginPath(); ctx.arc(c, c, irisR * 0.97, 0, TAU); ctx.stroke();
  // 上部の落ち影 (瞼)
  const sg = ctx.createLinearGradient(0, 0, 0, S);
  sg.addColorStop(0, 'rgba(0,0,0,0.42)');
  sg.addColorStop(0.42, 'rgba(0,0,0,0.06)');
  sg.addColorStop(1, 'rgba(0,0,0,0)');
  ctx.fillStyle = sg; ctx.fillRect(0, 0, S, S);
  if (glow > 0) {
    ctx.globalCompositeOperation = 'lighter';
    const gg = ctx.createRadialGradient(c, c, 0, c, c, irisR * 1.2);
    gg.addColorStop(0, `rgba(255,90,60,${glow})`);
    gg.addColorStop(1, 'rgba(255,90,60,0)');
    ctx.fillStyle = gg; ctx.fillRect(0, 0, S, S);
    ctx.globalCompositeOperation = 'source-over';
  }
  return toTexture(p, { srgb: true, aniso: 4, wrap: THREE.ClampToEdgeWrapping });
}
