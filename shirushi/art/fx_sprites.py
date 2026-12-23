"""
粒子シートを組む。各スプライトは (コマ数, 高さ, 幅, 4) の配列 0..1 を返す関数。
  R = 階調表の横位置（炎なら熱、煙なら明るさ）
  G = 侵食の地図（小さい所から先に千切れて消える）
  B = 光る芯（1で約2.6倍明るい）
  A = 形
コマの外周は必ず透明にする（縮小時に隣が滲むため）。
"""
import json
import sys
import numpy as np
from PIL import Image
from kit import noise as N
from kit.paths import out, ROOT

SIZE = 2048
BUILDERS = {}


def sprite(name, cols, rows):
    def deco(fn):
        BUILDERS[name] = (cols, rows, fn)
        return fn
    return deco


def grid(s):
    """-1..1 の座標（yは下向き）"""
    y, x = np.mgrid[0:s, 0:s]
    return (x + 0.5) / s * 2 - 1, (y + 0.5) / s * 2 - 1


def pack(r, g, b, a):
    a = np.clip(a, 0, 1)
    return np.stack([np.clip(np.broadcast_to(v, a.shape), 0, 1) for v in (r, g, b, a)], -1)


# ---- 単発の形 ----

@sprite('dot', 1, 1)
def dot():
    x, y = grid(64)
    r = np.hypot(x, y)
    a = np.clip(1 - r, 0, 1) ** 2.2
    return [pack(1, 1 - r, a ** 2, a)]


@sprite('glow', 1, 1)
def glow():
    x, y = grid(128)
    r = np.hypot(x, y)
    a = np.clip(np.exp(-r * r * 5.5) - 0.004, 0, 1) * N.smooth(1, 0.8, r)
    return [pack(a, a, 0, a)]


@sprite('spark', 1, 1)
def spark():
    x, y = grid(64)
    w = 0.16 * (1 - np.abs(y)) ** 0.7 + 1e-3
    a = np.clip(1 - np.abs(x) / w, 0, 1) * (np.abs(y) < 0.97)
    return [pack(0.6 + 0.4 * a, 1 - np.abs(y), a ** 3, a ** 0.8)]


@sprite('flare', 1, 1)
def flare():
    x, y = grid(128)
    r = np.hypot(x, y)
    c = np.exp(-np.abs(x) * 26) * np.exp(-np.abs(y) * 2.6) + np.exp(-np.abs(y) * 26) * np.exp(-np.abs(x) * 2.6)
    a = np.clip(c + np.exp(-r * r * 40), 0, 1) * N.smooth(1, 0.75, r)
    return [pack(a, a, a ** 2, a)]


@sprite('ember', 4, 1)
def ember():
    fr = []
    for i in range(4):
        x, y = grid(32)
        n = N.fbm(x * 1.6 + i * 9, y * 1.6, 0, 3, 3)
        d = np.abs(x) * (1 + 0.2 * i) + np.abs(y) * 1.1 + n * 0.5
        a = N.smooth(0.62, 0.5, d)
        fr.append(pack(1 - d * 0.6, 1 - d, a * 0.7, a))
    return fr


@sprite('droplet', 1, 1)
def droplet():
    x, y = grid(64)
    yy = y * 1.05
    w = 0.42 * np.sqrt(np.clip(1 - ((yy - 0.25) / 0.72) ** 2, 0, 1)) * np.clip((yy + 0.95) / 1.0, 0, 1) ** 0.6
    a = N.smooth(0.03, -0.03, np.abs(x) - w)
    rim = N.smooth(-0.16, 0.0, np.abs(x) - w)
    hi = np.exp(-((x + 0.13) ** 2 * 70 + (y - 0.05) ** 2 * 14))
    return [pack(0.55 + 0.35 * rim + hi * 0.6, 1 - np.abs(y), hi * 0.6, a * (0.55 + 0.45 * rim))]


@sprite('ring', 1, 1)
def ring():
    x, y = grid(256)
    r, t = np.hypot(x, y), np.arctan2(y, x) / (2 * np.pi)
    n = N.fbm(t * 24, r * 3, 0, 4, 5, 24)
    d = np.abs(r - 0.82 + n * 0.03)
    a = np.clip(1 - d / 0.12, 0, 1) ** 1.6 * N.smooth(0.99, 0.93, r)
    return [pack(a, 0.5 + 0.5 * N.norm(n), a ** 3, a)]


# ---- 連番 ----

def puff(frames, seed, spread, detail, hot):
    """膨らみながら渦巻く塊。hot=True で中心に熱を残す。"""
    s = 128
    x, y = grid(s)
    out_ = []
    for i in range(frames):
        t = i / (frames - 1)
        rad = 0.30 + spread * (1 - (1 - t) ** 2.2)
        wx = N.fbm(x * 1.7, y * 1.7 + t * 0.7, t * 1.1, 4, seed) * 0.34
        wy = N.fbm(x * 1.7 + 5, y * 1.7 + t * 0.7, t * 1.1, 4, seed + 1) * 0.34
        px, py = x + wx, y + wy + t * 0.05
        cells = N.worley((px / rad) * detail + 20, (py / rad) * detail + 20, seed + 2)
        r = np.hypot(px, py) / rad
        h = np.clip(1 - r, 0, 1) ** 0.6 * (1.1 - 0.55 * cells)       # 高さ
        gy, gx = np.gradient(np.pad(h, 1, mode='edge'))
        nx, ny = gx[1:-1, 1:-1] * 16, gy[1:-1, 1:-1] * 16
        lit = np.clip((0.55 + nx * 0.42 + ny * 0.62) / np.sqrt(1 + nx * nx + ny * ny) + h * 0.25, 0, 1)
        a = N.smooth(0.05, 0.28, h) * N.smooth(1.0, 0.86, np.hypot(x, y))
        er = np.clip(h * 0.8 + (1 - cells) * 0.35, 0, 1)
        if hot:
            heat = np.clip(h * (1.55 - 1.5 * t) + (1 - cells) * 0.25 * (1 - t), 0, 1)
            out_.append(pack(heat, er, np.clip(heat - 0.6, 0, 1) * (1 - t), a))
        else:
            out_.append(pack(0.15 + lit * 0.85, er, 0, a))
    return out_


@sprite('smoke_puff', 6, 6)
def smoke_puff(): return puff(36, 41, 0.50, 2.4, False)


@sprite('fire_puff', 6, 6)
def fire_puff(): return puff(36, 77, 0.52, 2.8, True)


@sprite('ink_puff', 6, 6)
def ink_puff():
    s = 128
    x, y = grid(s)
    fr = []
    for i in range(36):
        t = i / 35
        rad = 0.22 + 0.62 * (1 - (1 - t) ** 2.6)
        a1 = N.fbm(x * 1.3, y * 1.3, t * 0.8, 5, 90) * (0.25 + t * 0.5)
        b1 = N.fbm(x * 1.3 + 7, y * 1.3, t * 0.8, 5, 91) * (0.25 + t * 0.5)
        r = np.hypot(x + a1, y + b1) / rad
        fil = N.ridged(x * 1.6 + a1 * 1.8, y * 1.6 + b1 * 1.8, t * 0.6, 4, 92)
        d = np.clip(1.15 - r, 0, 1) * (0.45 + 0.75 * fil)
        a = N.smooth(0.10, 0.34, d) * N.smooth(1.0, 0.85, np.hypot(x, y))
        fr.append(pack(np.clip(d * 1.3, 0, 1), np.clip(d, 0, 1), 0, a))
    return fr


@sprite('flame', 8, 4)
def flame():
    """立ちのぼる炎の舌（輪）。"""
    s = 128
    x, y = grid(s)
    v = (1 - y) / 2  # 下0→上1
    fr = []
    for i in range(32):
        t = i / 32
        # 輪になるよう二つの位相を混ぜる
        def f(tt, sd):
            return N.fbm(x * 1.9, v * 2.4 - tt * 3.2, tt * 0.8, 4, sd)
        n = f(t, 13) * (1 - t) + f(t - 1, 13) * t
        m = f(t, 17) * (1 - t) + f(t - 1, 17) * t
        w = 0.52 * (1 - v) ** 0.75 * N.smooth(0.0, 0.10, v) + 0.02
        d = 1 - np.abs(x + n * 0.55 * v ** 0.8) / np.maximum(w, 1e-3) + m * 0.75 * v
        heat = np.clip(d * (1.25 - v * 0.75), 0, 1)
        a = N.smooth(0.05, 0.22, d) * N.smooth(1.0, 0.86, v) * N.smooth(1, 0.9, np.abs(x))
        fr.append(pack(heat, np.clip(d * 0.8 + 0.2 * (1 - v), 0, 1), np.clip(heat - 0.55, 0, 1), a))
    return fr


@sprite('leaf', 4, 2)
def leaf():
    fr = []
    for i in range(8):
        x, y = grid(64)
        rnd = np.random.default_rng(i)
        c = rnd.uniform(-0.3, 0.3)
        xx = x + c * (y * y - 0.3)
        w = 0.36 * np.sqrt(np.clip(1 - (y / 0.88) ** 2, 0, 1)) * (0.75 + 0.25 * np.clip(1 - y, 0, 1))
        a = N.smooth(0.03, -0.03, np.abs(xx) - w)
        vein = np.exp(-np.abs(xx) * 30) + 0.5 * np.exp(-np.abs(np.mod((y + np.abs(xx) * 0.9) * 5, 1) - 0.5) * 14)
        fr.append(pack(0.45 + 0.25 * (x < 0) + rnd.uniform(-.1, .2) + vein * 0.18, 1 - np.hypot(x, y), 0, a))
    return fr


@sprite('chip', 4, 2)
def chip():
    fr = []
    for i in range(8):
        x, y = grid(64)
        rnd = np.random.default_rng(50 + i)
        ang = np.sort(rnd.uniform(0, 2 * np.pi, 6))
        d = np.full(x.shape, 9.0)
        for a in ang:
            d = np.minimum(d, rnd.uniform(.45, .8) - (x * np.cos(a) + y * np.sin(a)))
        lit = 0.45 + 0.35 * (-x * 0.6 - y * 0.8) + 0.2 * (N.worley(x * 2 + 9, y * 2 + 9, i, k=2) > 0.25)
        fr.append(pack(lit, np.clip(d * 1.5, 0, 1), 0, N.smooth(0, 0.05, d)))
    return fr


def build(preview=None):
    items = [(n, c, r, np.stack(fn())) for n, (c, r, fn) in BUILDERS.items()]
    items.sort(key=lambda t: -(t[3].shape[1] * t[2]))
    atlas = np.zeros((SIZE, SIZE, 4), np.float32)
    idx, x, y, shelf = {}, 0, 0, 0
    for n, c, r, fr in items:
        h, w = fr.shape[1:3]
        W, H = w * c, h * r
        if x + W > SIZE:
            x, y, shelf = 0, y + shelf, 0
        if y + H > SIZE:
            sys.exit(f'シートに入りきりません: {n}')
        for i, f in enumerate(fr):
            cx, cy = x + (i % c) * w, y + (i // c) * h
            atlas[cy:cy + h, cx:cx + w] = f
        idx[n] = dict(x=x, y=y, w=W, h=H, cols=c, rows=r, frames=len(fr))
        x += W
        shelf = max(shelf, H)
    # 透明部のRGBを0にしない（縮小時の黒ずみ防止）ため、形の外にも色を残してある
    Image.fromarray((np.clip(atlas, 0, 1) * 255).round().astype(np.uint8), 'RGBA').save(out('textures/fx/sprites.png'))
    out('textures/fx/sprites.json').write_text(json.dumps({'size': SIZE, 'sprites': idx}, indent=1))
    print(len(idx), '種 / 使用高さ', y + shelf)


if __name__ == '__main__':
    build()
