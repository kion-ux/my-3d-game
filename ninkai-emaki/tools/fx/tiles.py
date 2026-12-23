#!/usr/bin/env python3
"""エンジン標準の敷き詰め模様（textures/fx/tile/*.png、256x256、上下左右で継ぎ目なし）。

FORMATS.md §5 の ramp 形式。R=熱 G=加算 B=侵食の順番 A=濃さ。
R と B は値の分布をならしてあるので、erode=0.3 なら「およそ3割が欠ける」と読める。
u は流れ・円周・長さの向き、v は高さ・幅の向き。
"""
import json
import pathlib
import sys

import numpy as np
from PIL import Image

OUT = pathlib.Path(__file__).resolve().parents[2] / "src/main/resources/assets/ninkai/textures/fx/tile"
N = 256
Y, X = np.mgrid[0:N, 0:N] / N


def perlin(rng, fx, fy, x=X, y=Y):
    g = rng.uniform(0, 2 * np.pi, (fy, fx))
    gx, gy = np.cos(g), np.sin(g)
    px, py = x * fx, y * fy
    i, j = np.floor(px).astype(int), np.floor(py).astype(int)
    u, v = px - i, py - j

    def dot(di, dj):
        a, b = (j + dj) % fy, (i + di) % fx
        return gx[a, b] * (u - di) + gy[a, b] * (v - dj)
    s = lambda t: t * t * t * (t * (t * 6 - 15) + 10)
    top = dot(0, 0) + (dot(1, 0) - dot(0, 0)) * s(u)
    bot = dot(0, 1) + (dot(1, 1) - dot(0, 1)) * s(u)
    return (top + (bot - top) * s(v)) * 1.4


def fbm(rng, fx, fy, octaves=5, gain=0.55, x=X, y=Y, ridge=False):
    out, a = 0, 1.0
    for k in range(octaves):
        # 段ごとにずらす。格子の点が重なると横縞が見える
        n = perlin(rng, fx << k, fy << k, x + rng.random(), y + rng.random())
        out = out + a * ((1 - 2 * np.abs(n)) if ridge else n)
        a *= gain
    return out


def worley(rng, n, jitter=0.9, x=X, y=Y, sx=1, sy=1):
    """最寄り2点までの距離と、最寄りの点の番号・相対位置"""
    ox, oy = rng.random((n * sy, n * sx)), rng.random((n * sy, n * sx))
    nx, ny = n * sx, n * sy
    px, py = x * nx, y * ny
    i, j = np.floor(px).astype(int), np.floor(py).astype(int)
    f1, f2 = np.full(x.shape, 9.0), np.full(x.shape, 9.0)
    ident, rx, ry = np.zeros(x.shape, int), np.zeros(x.shape), np.zeros(x.shape)
    for dj in range(-2, 3):
        for di in range(-2, 3):
            a, b = (j + dj) % ny, (i + di) % nx
            dx = i + di + 0.5 + (ox[a, b] - 0.5) * jitter - px
            dy = j + dj + 0.5 + (oy[a, b] - 0.5) * jitter - py
            d = np.hypot(dx, dy)
            near = d < f1
            f2 = np.where(near, f1, np.minimum(f2, d))
            f1 = np.where(near, d, f1)
            ident = np.where(near, a * nx + b, ident)
            rx, ry = np.where(near, dx, rx), np.where(near, dy, ry)
    return f1, f2, ident, rx, ry


def even(a):
    """値の順位に置き換えて 0..1 に均等に分布させる"""
    r = np.empty(a.size)
    r[np.argsort(a, axis=None, kind="stable")] = np.linspace(0, 1, a.size)
    return r.reshape(a.shape)


def norm(a, lo=1, hi=99):
    p, q = np.percentile(a, [lo, hi])
    return np.clip((a - p) / (q - p), 0, 1)


def smooth(t, a, b):
    t = np.clip((t - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


T = {}


def tile(f):
    T[f.__name__] = f
    return f


@tile
def noise(r):
    """何にでも使う雲状のむら"""
    w = fbm(r, 3, 3, 3)
    a = fbm(r, 4, 4, 6, 0.56, X + w * 0.06, Y + w * 0.06)
    return even(a), 0, even(a * 0.7 + fbm(r, 6, 6, 4) * 0.5), 1


@tile
def flow(r):
    """渦を巻く筋。エネルギーの表面・球殻"""
    x, y = X, Y
    for k in range(3):
        a, b = fbm(r, 3, 3, 3), fbm(r, 3, 3, 3)
        x, y = x + a * 0.055, y + b * 0.055
    f = fbm(r, 4, 5, 4, 0.5, x, y, ridge=True)
    fine = fbm(r, 9, 12, 3, 0.5, x + y * 0.0, y, ridge=True)
    h = norm(f + 0.35 * fine) ** 1.7
    return np.clip(h * 0.95 + 0.05, 0, 1), 0, even(f), 0.55 + 0.45 * h


@tile
def flame(r):
    """上へ伸びる炎の舌。v が下から上"""
    y = 1 - Y
    w = fbm(r, 3, 2, 3)
    x = X + w * 0.05 + np.sin((y * 2 + 0.3) * 2 * np.pi) * 0.012
    a = fbm(r, 6, 2, 5, 0.52, x, Y + fbm(r, 4, 3, 3) * 0.04, ridge=True)
    b = fbm(r, 5, 2, 4, 0.5, x, Y)
    f = norm(a * 0.75 + b)
    # 筋の芯を白く、間を暗い赤に。階段で面に分け、作画の炎に寄せる
    s = np.floor(f * 6) / 5.5 * 0.55 + f * 0.45
    return np.clip(s ** 1.35, 0, 1), 0, even(b + 0.5 * a), 0.8 + 0.2 * smooth(f, 0.1, 0.4)


@tile
def water(r):
    """水面の光の網と深い所の暗がり"""
    x, y = X + fbm(r, 4, 4, 3) * 0.035, Y + fbm(r, 4, 4, 3) * 0.035
    f1, f2, *_ = worley(r, 7, 1, x, y)
    g1, g2, *_ = worley(r, 13, 1, x, y)
    net = np.exp(-((f2 - f1) / 0.10) ** 1.2) + 0.45 * np.exp(-((g2 - g1) / 0.12) ** 1.2)
    deep = norm(fbm(r, 3, 3, 4))
    h = 0.22 + 0.33 * deep + 0.55 * np.clip(net, 0, 1)
    return np.clip(h, 0, 1), 0, even(deep + 0.7 * net), 0.75 + 0.25 * np.clip(net, 0, 1)


@tile
def foam(r):
    """泡。大小の丸い穴が抜けた白"""
    x, y = X + fbm(r, 5, 5, 3) * 0.02, Y + fbm(r, 5, 5, 3) * 0.02
    f1, f2, ident, *_ = worley(r, 9, 1, x, y)
    g1, g2, *_ = worley(r, 21, 1, x, y)
    size = r.random(9 * 9 * 1)[ident % 81]
    hole = smooth(f1, 0.16 + 0.26 * size, 0.24 + 0.28 * size)
    small = smooth(g1, 0.14, 0.32)
    a = hole * (0.55 + 0.45 * small)
    big = fbm(r, 3, 3, 4)
    return np.clip(0.45 + 0.55 * norm(f1 + 0.4 * g1 + 0.2 * big), 0, 1) * (0.7 + 0.3 * hole), 0, even(big + 0.45 * hole + 0.2 * small), np.clip(a * 1.15, 0, 1)


@tile
def wind(r):
    """長くたなびく筋。u が流れの向き"""
    y = Y + fbm(r, 2, 3, 2) * 0.03
    a = fbm(r, 2, 14, 4, 0.6, X, y)
    b = fbm(r, 3, 40, 2, 0.5, X, y)
    s = norm(a + 0.35 * b)
    line = smooth(s, 0.45, 0.85)
    return np.clip(0.25 + 0.75 * line, 0, 1), 0, even(a + 0.3 * b), 0.12 + 0.88 * line


@tile
def slash(r):
    """斬撃。u が軌跡の向き、v=1 が刃先側。刃先は鋭く明るく、内側は掠れた筆"""
    v = 1 - Y
    # 上下は刃の内外なので継がなくてよい。筋だけ継がせる
    a = fbm(r, 2, 26, 3, 0.6, X, Y + 0.015 * np.sin(2 * np.pi * X))
    b = fbm(r, 3, 70, 2, 0.5)
    hair = norm(a + 0.5 * b)
    edge = np.exp(-((v - 0.90) / 0.055) ** 2)
    body = smooth(v, 0.02, 0.85)
    tip = 1 - smooth(v, 0.94, 0.995)
    alpha = np.clip(edge * 1.2 + body * (0.25 + 0.75 * smooth(hair, 0.35, 0.65)), 0, 1) * tip
    heat = np.clip(edge * 1.1 + body ** 1.6 * (0.35 + 0.5 * hair), 0.05, 1)
    return heat, 0, np.clip(0.12 + 0.55 * body * (0.35 + 0.65 * hair) + 0.45 * edge, 0, 1), alpha


@tile
def smoke(r):
    """もくもくした煙の面。上から光が当たる"""
    h = 0
    x, y = X + fbm(r, 4, 4, 3) * 0.03, Y + fbm(r, 4, 4, 3) * 0.03
    for n, w in ((5, 1.0), (10, 0.5), (20, 0.22)):
        f1, *_ = worley(r, n, 1, x, y)
        h = h + w * np.sqrt(np.clip(1 - (f1 / 0.85) ** 2, 0, 1))
    dy, dx = np.roll(h, -2, 0) - np.roll(h, 2, 0), np.roll(h, -2, 1) - np.roll(h, 2, 1)
    light = norm(dy * 3.2 + dx * 1.6 + h * 0.9)
    s = np.floor(light * 5) / 4.6 * 0.5 + light * 0.5
    return np.clip(0.12 + 0.88 * s, 0, 1), 0, even(h + 0.3 * fbm(r, 3, 3, 3)), 1


@tile
def crack(r):
    """割れ目の網。熔岩の皮・地割れ・氷のひび"""
    x, y = X + fbm(r, 6, 6, 4) * 0.02, Y + fbm(r, 6, 6, 4) * 0.02
    f1, f2, ident, *_ = worley(r, 6, 1, x, y)
    g1, g2, *_ = worley(r, 14, 1, x, y)
    net = np.exp(-((f2 - f1) / 0.07)) + 0.5 * np.exp(-((g2 - g1) / 0.07)) * smooth(f2 - f1, 0, 0.3)
    plate = r.random(36)[ident % 36]
    h = np.clip(0.10 + 0.16 * plate + 0.08 * norm(fbm(r, 12, 12, 3)) + 0.85 * net, 0, 1)
    return h, 0, even(net + 0.3 * plate + 0.15 * fbm(r, 5, 5, 3)), 1


@tile
def scales(r):
    """龍の鱗。u が胴の長さ（頭→尾）、v が胴まわり"""
    nu, nv = 14, 10
    best = np.zeros((N, N))
    order = np.full((N, N), -99.0)
    edge = np.zeros((N, N))
    ident = np.zeros((N, N), int)
    for k in range(-2, nu + 2):
        cu = (k + 0.5) / nu
        row = k % nu
        yy = Y * nv + (0.5 if row % 2 else 0)
        i = np.floor(yy)
        v = (yy - i - 0.5) * 2
        u = (X - cu) * nu
        # 半円の鱗が後ろの列へ重なる
        d = np.sqrt((np.clip(u, 0, None) / 1.25) ** 2 + (v / 0.98) ** 2)
        inside = (u > -0.9) & (d < 1)
        up = inside & (-k > order)
        sh = np.clip(1 - d, 0, 1)
        best = np.where(up, 0.30 + 0.55 * np.clip(1 - np.abs(v + 0.25) * 0.9, 0, 1) * (0.45 + 0.55 * np.clip(u + 0.3, 0, 1)), best)
        edge = np.where(up, sh, edge)
        order = np.where(up, -k, order)
        ident = np.where(up, row * nv + (i.astype(int) % nv), ident)
    lum = r.random(nu * nv + nv)[ident]
    rim = np.exp(-((edge - 0.05) / 0.07) ** 2)
    h = np.clip(best * (0.75 + 0.35 * lum) + 0.0, 0, 1) * smooth(edge, 0.0, 0.10) + rim * 0.22
    return np.clip(h, 0.02, 1), 0, even(lum + 0.4 * edge + 0.5 * fbm(r, 4, 4, 3)), 1


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    prev = []
    for i, (name, f) in enumerate(T.items()):
        a = np.zeros((N, N, 4))
        for c, v in enumerate(f(np.random.default_rng(100 + i))):
            a[..., c] = v
        img = (np.clip(a, 0, 1) * 255).round().astype(np.uint8)
        Image.fromarray(img).save(OUT / f"{name}.png", optimize=True)
        (OUT / f"{name}.json").write_text(json.dumps({"tile": True, "mode": "ramp", "filter": "linear"}))
        prev.append(np.hstack([np.tile(img[..., c], (2, 2))[::2, ::2] for c in (0, 2, 3)]))
    if len(sys.argv) > 1:
        rows = [np.hstack(prev[i:i + 3]) for i in range(0, len(prev), 3)]
        w = max(q.shape[1] for q in rows)
        Image.fromarray(np.vstack([np.pad(q, ((0, 6), (0, w - q.shape[1]))) for q in rows])).save(sys.argv[1])


if __name__ == "__main__":
    main()
