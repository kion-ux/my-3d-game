"""篠突の雨の絵: shizuku.png(左=止まった雫 右=降る筋) と tobari.png(遠くの雨の帳。縦にくり返す)。python3 tools/yasha/ame_art.py"""
import os

import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/ninkai/textures/yasha')


def save(name, rgb, a):
    os.makedirs(OUT, exist_ok=True)
    Image.fromarray((np.clip(np.dstack([rgb, a]), 0, 1) * 255).astype(np.uint8)).save(os.path.join(OUT, name + '.png'))


def lerp(a, b, k):
    return np.asarray(a) + (np.asarray(b) - np.asarray(a)) * k[..., None]


def shizuku(n=32):
    y, x = np.mgrid[0:n, 0:n]
    x, y = (x + .5) / n * 2 - 1, (y + .5) / n * 2 - 1
    # 雫: 上がわずかに尖った玉。縁は暗く、下に空の照り、左上に白い窓
    r = np.hypot(x * (1.28 + .10 * y), y * 1.18 - .06) / .92
    A, D, M, L, W = (.10, .16, .24), (.16, .27, .38), (.44, .62, .72), (.76, .90, .96), (1., 1., 1.)
    c = lerp(M, D, np.clip((r - .30) / .5, 0, 1))
    c = np.where((r > .80)[..., None], A, c)
    under = (np.hypot(x * 1.2 - .10, y + .16) > .72) & (y > .08) & (r < .80)
    c = np.where(under[..., None], L, c)
    c = np.where((np.hypot(x + .26, (y + .30) * .9) < .22)[..., None], W, c)
    a = (r < .98) * np.where(r > .80, .85, .80)
    # 筋: 上が細く消え、下の先が明るい
    v = (y + 1) / 2
    w = .10 + .26 * v ** 1.6
    k = np.abs(x) / w
    s = lerp(M, L, np.clip(v * 1.3 - .3, 0, 1))
    s = np.where(((k < .4) & (v > .55))[..., None], W, s)
    sa = (k < 1) * v ** 1.3 * .85
    save('shizuku', np.concatenate([c, s], 1), np.concatenate([a, sa], 1))


def tobari(w=128, h=128):
    r = np.random.default_rng(7)
    a = np.zeros((h, w))
    c = np.zeros((h, w))
    for _ in range(150):
        x, y, n, k = r.integers(w), r.integers(h), int(r.integers(14, 52)), r.uniform(.25, .9)
        for i in range(n):
            q = (y + i) % h
            v = i / n
            a[q, x] = max(a[q, x], k * v ** 1.2)
            c[q, x] = max(c[q, x], v)
    save('tobari', lerp((.42, .56, .66), (.86, .94, .98), c), a * .8)


shizuku()
tobari()


def hoshi(n=64):
    """星: 芯と、筆で払ったような四筋の光"""
    y, x = np.mgrid[0:n, 0:n]
    x, y = (x + .5) / n * 2 - 1, (y + .5) / n * 2 - 1
    r = np.hypot(x, y)
    ray = lambda u, v, w: np.exp(-np.abs(v) / (w * np.clip(1 - np.abs(u), 0, 1) + 1e-4) * 2.2) * np.clip(1 - np.abs(u), 0, 1) ** 1.4
    a = np.exp(-(r / .11) ** 2) + .42 * np.exp(-(r / .30) ** 2) * (r < 1) + .8 * ray(y, x, .045) + .55 * ray(x, y, .040)
    a = np.clip(a, 0, 1) * np.clip((1 - r) / .15, 0, 1)
    save('hoshi', np.ones((n, n, 3)), a)


hoshi()


def susuki(n=96):
    """芒の株が二つ。細い葉が弓なりに分かれ、上に穂が三、四本、片側へなびく"""
    rng = np.random.default_rng(9)
    img = np.zeros((n, n * 2, 4))
    yy, xx = np.mgrid[0:n, 0:n]
    for k in range(2):
        cell = img[:, k * n:(k + 1) * n]
        def stroke(p0, p1, p2, w0, w1, col, a=1.):
            t = np.linspace(0, 1, 160)[:, None]
            pts = (1 - t) ** 2 * np.array(p0) + 2 * t * (1 - t) * np.array(p1) + t ** 2 * np.array(p2)
            for (x, y), u in zip(pts, t[:, 0]):
                w = w0 + (w1 - w0) * u
                m = np.hypot(xx - x, yy - y) <= max(.55, w)
                cell[m, :3] = np.array(col) * (.72 + .28 * u)
                cell[m, 3] = a
        for i in range(17):
            s = rng.uniform(-1, 1)
            h = rng.uniform(.35, .72)
            x0 = n * (.5 + s * .10)
            stroke((x0, n), (x0 + s * n * .10, n * (1 - h * 1.15)), (n * (.5 + s * .47), n * (1 - h * rng.uniform(.55, .95))), 1.5, .5, (.62, .74, .60) if i % 3 else (.80, .80, .62))
        for i in range(5):
            s = rng.uniform(-.75, .75)
            x0, top = n * (.5 + s * .10), rng.uniform(.06, .24) * n
            x1, lean = n * (.5 + s * .24), 5 + 5 * s
            stroke((x0, n), (x0 + s * 3, n * .5), (x1, top + n * .20), .8, .6, (.66, .66, .52))
            # 穂: 細い房が何十本も、先ほど長く、片側へしだれる。隙間から向こうが透ける
            for q in range(26):
                u = rng.random()
                sx, sy = x1 + lean * u * u, top + n * .24 * (1 - u)
                dx, dy = (7 + 7 * (1 - u)) * rng.uniform(.5, 1), rng.uniform(1, 9) * (1.1 - u)
                g = rng.uniform(.66, 1.)
                stroke((sx, sy), (sx + dx * .45, sy - 4), (sx + dx, sy + dy), .55, .35, (.98 * g, .97 * g, .95 * g))
    a = img[..., 3]
    save('susuki', img[..., :3], a)


susuki()


def gin(w=64, h=256):
    """銀竹。左 0-23=幹（縦にくり返す） 中 24-47=切っ先(0-95)と鋼の葉(96-159) 右 48-63=水に落ちる影(0-15)"""
    rgb, a = np.zeros((h, w, 3)), np.zeros((h, w))
    K, D, M, L, W = (.06, .09, .13), (.17, .25, .33), (.40, .53, .62), (.74, .87, .93), (1., 1., 1.)
    rg = np.random.default_rng(11)

    def shade(x):
        """刃の断面: 縁の暗がり・地・鎬の光・平・刃先の白"""
        s = [(-1.0, K), (-.82, D), (-.42, M), (-.12, D), (.0, L), (.10, W), (.20, M), (.62, L), (.86, W), (1.0, M)]
        xs = [p for p, _ in s]
        return np.stack([np.interp(x, xs, [c[i] for _, c in s]) for i in range(3)], -1)

    x = (np.arange(24) + .5) / 12 - 1
    for y in range(h):
        n = y % 64
        k = .70 + (.10 if n < 4 or n > 60 else 0)
        c = shade(np.clip(x / k, -1, 1))
        c = c * (.80 + .20 * np.sin(n / 64 * np.pi)) * (.97 + .06 * rg.random())
        if n in (0, 1):
            c = np.where((np.abs(x) < k)[:, None], np.asarray(W) * .96, c)
        if n in (2, 3):
            c = c * .42
        rgb[y, :24], a[y, :24] = np.clip(c, 0, 1), np.abs(x) < k
    for y in range(96):
        v = (y + .5) / 96
        k = .72 * min(1, v ** .62 * 1.02)
        c = shade(np.clip((x + .10 * (1 - v)) / max(k, .02), -1, 1)) * (1.10 - .16 * v)
        rgb[y, 24:48], a[y, 24:48] = np.clip(c, 0, 1), np.abs(x + .10 * (1 - v)) < k
    yy, xx = np.mgrid[0:64, 0:24]
    for ang, ln, ox in ((-24, 40, 11), (22, 42, 13), (-13, 52, 11.5), (11, 50, 12.5), (-1, 60, 12)):
        t = np.radians(ang)
        dx, dy = xx + .5 - ox, yy + .5 - 3
        u, v = dx * np.sin(t) + dy * np.cos(t), dx * np.cos(t) - dy * np.sin(t)
        k = 2.9 * np.sin(np.clip(u / ln, 0, 1) ** .7 * np.pi)
        m = (u > 0) & (u < ln) & (np.abs(v) < k)
        c = lerp(M, L, np.clip(.5 + v / 4, 0, 1))
        c = np.where((np.abs(v) < .55)[..., None], W, c)
        rgb[96:160, 24:48] = np.where(m[..., None], c * (.72 + .28 * (u / ln)[..., None]), rgb[96:160, 24:48])
        a[96:160, 24:48] = np.maximum(a[96:160, 24:48], m)
    yy, xx = np.mgrid[0:16, 0:16]
    r = np.hypot((xx + .5) / 8 - 1, (yy + .5) / 8 - 1)
    rgb[:16, 48:] = (.01, .02, .04)
    a[:16, 48:] = np.clip((1 - r) / .55, 0, 1) * .9
    save('gin', rgb, a)


gin()
