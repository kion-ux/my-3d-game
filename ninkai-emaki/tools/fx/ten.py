"""天墜の空: 一枚の絹に描いた夜空。藍の地に天の川、金箔の三日月、すやり霞、縁は金襴。踵に引っかけて落とす。
四角い UV を円に写す（FxDraw 側と同じ式）ので、絵は円の上で描く。
  py.sh tools/fx/ten.py [見本.png]"""
import math
import os
import sys

import numpy as np
from PIL import Image

N, K = 640, 2
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/ninkai/textures/fx_mesh/ten')


def noise(X, Y, f, seed, octaves=4):
    r = np.random.default_rng(seed)
    o, a, t = np.zeros(X.shape), 1.0, 0
    for k in range(octaves):
        m = int(4 * f) + 3
        g = r.random((m, m))
        u, v = (X + 1.5) * f, (Y + 1.5) * f
        i, j = np.clip(u.astype(int), 0, m - 2), np.clip(v.astype(int), 0, m - 2)
        p, q = u - i, v - j
        p, q = p * p * (3 - 2 * p), q * q * (3 - 2 * q)
        o += a * ((g[j, i] * (1 - p) + g[j, i + 1] * p) * (1 - q) + (g[j + 1, i] * (1 - p) + g[j + 1, i + 1] * p) * q)
        t += a
        a *= .55
        f *= 2
    return o / t


def hexc(h):
    return np.array([int(h[i:i + 2], 16) / 255 for i in (1, 3, 5)])


def main():
    n = N * K
    y, x = np.mgrid[-1:1:n * 1j, -1:1:n * 1j]
    X, Y = x * np.sqrt(1 - y * y / 2), y * np.sqrt(1 - x * x / 2)
    d, th = np.hypot(X, Y), np.arctan2(Y, X)
    w = noise(X, Y, 3, 5, 5)
    t = np.clip(d * 1.05 + (w - .5) * .30, 0, 1)[..., None]
    c = hexc('#35509e') * (1 - t) ** 1.4 + hexc('#0b1034') * (1 - (1 - t) ** 1.4)
    # 天の川
    q = (X * .55 + Y * .84) + .16 * np.sin(X * 2.4 - Y * 1.3) + (w - .5) * .22
    kawa = np.exp(-(q / .20) ** 2)
    m1, m2 = noise(X, Y, 7, 11, 5), noise(X, Y, 26, 12, 3)
    c += (kawa * np.clip(m1 * 1.5 - .35, 0, 1))[..., None] * np.array([.42, .44, .66]) * .85
    c -= (kawa * np.clip((noise(X, Y, 5, 15, 5) - .56) * 5, 0, 1))[..., None] * .13
    c += (np.clip((m2 - .60) * 6, 0, 1) * kawa)[..., None] * np.array([.55, .46, .24]) * .6      # 金砂子
    # 星
    r = np.random.default_rng(7)

    def hosi(cx, cy, s, col, kira=0.0):
        R = s * (9 if kira else 4)
        i0, i1 = [int(np.clip((v + 1) / 2 * n, 0, n)) for v in (cy - R - .30, cy + R + .30)]
        j0, j1 = [int(np.clip((v + 1) / 2 * n, 0, n)) for v in (cx - R - .30, cx + R + .30)]
        sl = np.s_[i0:i1, j0:j1]
        a, b = X[sl] - cx, Y[sl] - cy
        g = np.exp(-(a * a + b * b) / (s * s))
        if kira:
            g = np.maximum(g, kira * np.maximum(np.exp(-np.abs(a) / (s * 3)) * np.exp(-(b / (s * .32)) ** 2), np.exp(-np.abs(b) / (s * 3)) * np.exp(-(a / (s * .32)) ** 2)))
        c[sl] = c[sl] * (1 - g[..., None]) + col * g[..., None]
    for i in range(620):
        a, l = r.uniform(0, 6.283), math.sqrt(r.random()) * .92
        cx, cy = l * math.cos(a), l * math.sin(a)
        if i % 2 and abs(cx * .55 + cy * .84) > .30:
            continue
        hosi(cx, cy, r.uniform(.0020, .0046), hexc(('#fff8e0', '#cfe0ff', '#ffe2a0')[i % 3]))
    for i in range(46):
        a, l = r.uniform(0, 6.283), math.sqrt(r.random()) * .86
        hosi(l * math.cos(a), l * math.sin(a), r.uniform(.0055, .0090), hexc(('#fffdf0', '#ffe9b0')[i % 2]), .85)
    # 金箔の三日月
    mx, my, R = -.36, -.34, .150
    f = noise(X, Y, 16, 31, 4)
    tuki = np.clip((R - np.hypot(X - mx, Y - my)) * 300, 0, 1) * np.clip((np.hypot(X - mx - .062, Y - my + .040) - R * .90) * 300, 0, 1)
    kasa = np.exp(-np.clip(np.hypot(X - mx, Y - my) - R * .6, 0, 9) * 7) * .30
    c += kasa[..., None] * np.array([.70, .62, .42])
    kin = (hexc('#8a5a14') + (hexc('#fff0b4') - hexc('#8a5a14')) * np.clip(.62 + (f - .5) * 1.5 + (Y - my) * -1.2, 0, 1)[..., None])
    c = c * (1 - tuki[..., None]) + kin * tuki[..., None]
    # すやり霞: 縁に沿って重なる、丸い端の帯。金の輪郭
    fill, rim = np.full(X.shape, 9.0), []
    for i in range(11):
        a0 = i * 2 * math.pi / 11 + r.uniform(-.1, .1)
        for k in range(4):
            rr, hw, th0 = .84 - .062 * k + r.uniform(-.008, .008), (.30, .23, .17, .10)[k] * r.uniform(.85, 1.15), .026
            aa = a0 + r.uniform(-.13, .13)
            u = (th - aa + math.pi) % (2 * math.pi) - math.pi
            dd = np.hypot(np.maximum(np.abs(u) - hw, 0) * rr, d - rr) - th0 - .006 * (k == 0)
            fill = np.minimum(fill, dd)
    ka = np.clip(-fill * 260, 0, 1)
    fu = np.clip((d - .60) / .30, 0, 1)
    kc = hexc('#5c78b8') * (1 - fu[..., None]) + hexc('#e8ecf4') * fu[..., None]
    kc = kc * (.80 + .28 * noise(X, Y, 9, 44, 4))[..., None]
    c = c * (1 - ka[..., None] * .86) + kc * ka[..., None] * .86
    e = np.exp(-(fill / .0042) ** 2)[..., None]
    c = c * (1 - e) + (hexc('#c8962e') * (.7 + .8 * f[..., None])) * e
    e2 = np.exp(-((fill + .012) / .0022) ** 2)[..., None] * .5
    c = c * (1 - e2) + hexc('#fff6d8') * e2
    # 金襴の縁
    b = np.clip((d - .930) * 300, 0, 1)
    p = th / (2 * math.pi) * 96
    tri = np.abs((p % 1) - .5) * 2
    v = (d - .930) / .070
    g = hexc('#4a1020')[None, None] * (.8 + .4 * f[..., None])
    kn = hexc('#f0c860') * (.60 + .75 * f[..., None])
    on = ((v < .12) | (v > .88) | (np.abs(v - .5 - (tri - .5) * .52) < .09) | (np.hypot((p % 1 - .5) * .70, v - .30) < .10) | (np.hypot(((p + .5) % 1 - .5) * .70, v - .70) < .10))[..., None]
    c = c * (1 - b[..., None]) + np.where(on, kn, g) * b[..., None]
    # 絹の織り目
    s = .035 * np.sin(x * n * math.pi / (3.0 * K)) * np.sin(y * n * math.pi / (3.0 * K))
    c = np.clip(c * (1 + s[..., None]) + (noise(X, Y, 5, 61, 3) - .5)[..., None] * .05, 0, 1)
    im = Image.fromarray((c * 255).astype(np.uint8)).resize((N, N), Image.LANCZOS)
    os.makedirs(OUT, exist_ok=True)
    im.quantize(256, method=Image.Quantize.MAXCOVERAGE, dither=Image.Dither.FLOYDSTEINBERG).convert('RGBA').save(OUT + '/sora.png', optimize=True)
    print(os.path.getsize(OUT + '/sora.png') // 1024, 'KB')
    if len(sys.argv) > 1:
        im.save(sys.argv[1])


main()
