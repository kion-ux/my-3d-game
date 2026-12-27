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
