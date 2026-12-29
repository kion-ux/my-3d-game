"""名無の舞台の台紙（星・習いの字・輪・筋）。白と透けだけで描き、色は頂点で付ける。
python3 tools/yasha/nana_art.py [見本.png]"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/ninkai/')
W, H = 512, 256
NARAI = '弾跳瞬滑術受押'


def yx(w, h):
    y, x = np.mgrid[0:h, 0:w].astype(float)
    return (x + .5) / w * 2 - 1, (y + .5) / h * 2 - 1


def noise(w, h, f, seed):
    """端まで続く、ゆるい雑音"""
    r = np.random.default_rng(seed)
    o = np.zeros((h, w))
    k, t = 1., 0.
    while f <= min(w, h) / 2:
        g = r.random((max(2, int(f * h / w) + 2), int(f) + 2))
        o += k * np.asarray(Image.fromarray((g * 255).astype('u1')).resize((w, h), Image.BICUBIC), float) / 255
        t += k
        k *= .55
        f *= 2
    return o / t


def main():
    a = np.zeros((H, W))

    def put(x, y, m):
        a[y:y + m.shape[0], x:x + m.shape[1]] = np.clip(m, 0, 1)
    x, y = yx(64, 64)
    r = np.hypot(x, y)
    fuchi = np.clip((1 - r) * 5, 0, 1)
    put(0, 0, (np.exp(-(r / .16) ** 2) + .34 * np.exp(-(r / .42) ** 2)) * fuchi)                       # 小さな星
    ray = lambda u, v, l, t: np.exp(-(v / (t * np.clip(1 - np.abs(u) / l, .02, 1))) ** 2) * np.clip(1 - np.abs(u) / l, 0, 1) ** 1.3
    d1, d2 = (x + y) * .7071, (x - y) * .7071
    put(64, 0, np.exp(-(r / .11) ** 2) * 1.2 + .30 * np.exp(-(r / .34) ** 2) * fuchi + ray(x, y, .97, .045) + ray(y, x, .97, .045) + .34 * ray(d1, d2, .5, .05) + .34 * ray(d2, d1, .5, .05))   # 瞬く星
    x, y = yx(128, 32)
    u = (x + 1) / 2
    put(128, 0, np.clip(u, 0, 1) ** 1.6 * np.exp(-(y / (.18 + .22 * u)) ** 2) * np.clip((1 - u) * 14, 0, 1))      # 尾を引く筋（右が頭）
    put(128, 32, np.exp(-(y / .20) ** 2) * .9 + .25 * np.exp(-(y / .5) ** 2) * np.clip((1 - np.abs(y)) * 4, 0, 1))   # 星と星を結ぶ線
    for q in (0, 1):                                                                                       # 天の川のもや
        x, y = yx(128, 64)
        n = noise(128, 64, 4, 5 + q)
        put(256 + 128 * q, 0, np.clip((n - .36) * 2.2, 0, 1) * np.exp(-(x / .55) ** 2 - (y / .52) ** 2) * np.clip((1 - np.maximum(np.abs(x), np.abs(y))) * 5, 0, 1))
    f = ImageFont.truetype(A + 'font/fude.ttf', 60 * 4)
    for q, ch in enumerate(NARAI):                                                                           # 七つの習いの字。水に滲む
        t = Image.new('L', (256, 256))
        d = ImageDraw.Draw(t)
        b = d.textbbox((0, 0), ch, font=f)
        d.text(((256 - b[2] - b[0]) / 2, (256 - b[3] - b[1]) / 2), ch, font=f, fill=255)
        s = np.asarray(t.resize((64, 64), Image.LANCZOS), float) / 255
        g = np.asarray(t.filter(ImageFilter.GaussianBlur(14)).resize((64, 64), Image.LANCZOS), float) / 255
        put(64 * q, 64, s * .92 + g * .5)
    x, y = yx(128, 128)
    r, an = np.hypot(x, y), np.arctan2(y, x)
    put(0, 128, np.exp(-((r - .86) / .035) ** 2) + .30 * np.exp(-((r - .80) / .10) ** 2))                  # 輪
    n = noise(128, 128, 4, 11)
    put(128, 128, np.clip((.80 - r) * 9, 0, 1) * (.86 + .14 * n))                                           # 消えた星の、暗い穴
    fuchi = np.clip((1 - r) * 5, 0, 1)
    big = np.exp(-(r / .09) ** 2) * 1.3 + .42 * np.exp(-(r / .26) ** 2) + .14 * np.exp(-(r / .55) ** 2) * fuchi
    big += ray(x, y, .99, .022) + ray(y, x, .99, .022) + .42 * ray((x + y) * .7071, (x - y) * .7071, .62, .025) + .42 * ray((x - y) * .7071, (x + y) * .7071, .62, .025)
    put(256, 128, big)                                                                                      # 大星
    # 水の面を走る、三日月の飛沫の縁
    put(384, 128, np.exp(-((r - .80 + .06 * np.cos(an)) / (.02 + .07 * np.clip(np.cos(an), 0, 1))) ** 2) * np.clip(np.cos(an) * 1.5 + .15, 0, 1) * (.62 + .55 * n))
    im = Image.fromarray(np.dstack([np.full((H, W, 3), 255, 'u1'), (a * 255 + .5).astype('u1')]), 'RGBA')
    im.save(A + 'textures/yasha/hoshizora.png', optimize=True)
    if len(sys.argv) > 1:
        o = Image.new('RGBA', (W, H), (14, 20, 44, 255))
        o.alpha_composite(im)
        o.resize((W * 3, H * 3), Image.NEAREST).convert('RGB').save(sys.argv[1])


def moyou(preview=None):
    """敷き詰め模様を二枚。yozora=星を縫い込んだ夜の布、hikarimaku=縦に垂れる光の糸（u=横、v=下→上）"""
    import json, pathlib, sys as _s
    _s.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / 'fx'))
    import tiles as K
    X, Y, N = K.X, K.Y, K.N
    r = np.random.default_rng(707)
    kumo = K.norm(K.fbm(r, 3, 3, 5) + .55 * K.fbm(r, 2, 4, 4, ridge=True))
    netsu, hikari = .16 + .30 * kumo ** 1.6, np.zeros((N, N))
    # 北斗を二度、ほかはまばらに
    ten = [(x, y, z) for x, y, z in zip(r.random(150), r.random(150), r.random(150) ** 5)]
    H = [(1.75, 2.08), (2.25, -.75), (-1.58, -1.75), (-2.42, .42), (-5.58, 1.08), (-8.25, 1.92), (-11.25, .08)]
    for ox, oy, k, w in ((.72, .30, .038, .5), (.30, .78, .030, 2.7)):
        for a, b in H:
            ten.append(((ox + k * (a * np.cos(w) - b * np.sin(w))) % 1, (oy + k * (a * np.sin(w) + b * np.cos(w))) % 1, .92))
    for x, y, z in ten:
        dx, dy = np.abs((X - x + .5) % 1 - .5) * N, np.abs((Y - y + .5) % 1 - .5) * N
        g = np.exp(-(dx ** 2 + dy ** 2) / (.55 + 1.5 * z) ** 2) * (.45 + .75 * z)
        if z > .45:
            for p, q in ((dx, dy), (dy, dx)):
                g = np.maximum(g, np.exp(-(p / .75) ** 2) * np.clip(1 - q / (5 + 9 * z), 0, 1) ** 2 * .9)
            g = np.maximum(g, .30 * np.exp(-(dx ** 2 + dy ** 2) / 26))
        netsu, hikari = np.maximum(netsu, np.clip(.35 + g, 0, 1) * (g > .08)), np.maximum(hikari, np.clip(g, 0, 1))
    yozora = (netsu, hikari, K.even(K.fbm(r, 4, 4, 5) + .3 * kumo), np.ones((N, N)))
    netsu, jun = np.zeros((N, N)), np.zeros((N, N))
    for x, w, h, k in zip(r.random(74), r.random(74), r.random(74), r.random(74)):
        d = np.abs((X - x + .5) % 1 - .5) * N
        w = .7 + 2.6 * w ** 3
        s = np.exp(-(d / w) ** 2) * (.45 + .55 * k) * (.72 + .28 * np.sin((Y + h) * 2 * np.pi * (1 + int(k * 3))))
        netsu = np.maximum(netsu, s)
    netsu = np.clip(netsu + .10 * K.norm(K.fbm(r, 6, 2, 4)), 0, 1)
    jun = K.even(-netsu + .25 * K.fbm(r, 8, 2, 4))
    maku = (netsu, np.clip(netsu * 1.4 - .55, 0, 1), jun, np.clip(netsu * 1.7, .0, 1))
    for name, c in (('yozora', yozora), ('hikarimaku', maku)):
        img = (np.clip(np.dstack(c), 0, 1) * 255).round().astype('u1')
        Image.fromarray(img, 'RGBA').save(K.OUT / f'{name}.png', optimize=True)
        (K.OUT / f'{name}.json').write_text(json.dumps({'tile': True, 'mode': 'ramp', 'filter': 'linear'}))
        if preview:
            Image.fromarray(np.hstack([img[..., k] for k in range(4)])).save(preview.replace('.png', f'_{name}.png'))


if __name__ == '__main__':
    main()
    moyou(sys.argv[1] if len(sys.argv) > 1 else None)
