"""忍法・微塵隠れ: 飛び散る欠片（紙吹雪・木っ端・黒い布・藁）と、最後の「残念」の札。
  textures/fx_mesh/mijin/kakera.png 256x64 (32x32 が 8x2)
  textures/fx_mesh/mijin/zannen.png 48x96
  py.sh tools/fx/mijin.py [見本.png]"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bakusa import FUDE

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/ninkai/textures/fx_mesh/mijin/')
S = 6


def rgb(h):
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], float)


def kakera(kind, seed):
    r = np.random.default_rng(seed)
    n = 32
    m = Image.new('L', (n * S, n * S), 0)
    d = ImageDraw.Draw(m)
    q = lambda p: [(x * S, y * S) for x, y in p]
    if kind == 'kami':        # 切り紙の四角。角が一つ破れている
        a = r.uniform(-.25, .25)
        P = [(16 + 13.5 * math.cos(a + math.pi / 4 + math.pi / 2 * i) * r.uniform(.86, 1.05), 16 + 13.5 * math.sin(a + math.pi / 4 + math.pi / 2 * i) * r.uniform(.86, 1.05)) for i in range(4)]
        P.insert(1, ((P[0][0] + P[1][0]) / 2 + r.uniform(-2, 2), (P[0][1] + P[1][1]) / 2 - 3))
        d.polygon(q(P), fill=255)
    elif kind == 'ki':        # 裂けた木っ端。両端が尖る
        x0 = 16 + r.uniform(-1, 1)
        L = [(x0 - 4.2 + 1.2 * math.sin(y * .9 + seed), y) for y in range(5, 28, 3)]
        R = [(x0 + 4.0 + 1.3 * math.sin(y * 1.1 + seed * 2), y) for y in range(4, 27, 3)]
        d.polygon(q([(x0 - 2.5, 1.5), (x0 - .6, 6), (x0 + 1.4, .8)] + R + [(x0 + 1.8, 31), (x0 + .2, 26), (x0 - 2.0, 30.5)] + L[::-1]), fill=255)
    elif kind == 'nuno':      # 裂けた黒い布。縁がほつれる
        P = []
        for i in range(26):
            a = math.tau * i / 26
            P.append((16 + (11.5 + 3.2 * math.sin(a * 2 + seed) + r.uniform(-1.6, 1.6)) * math.cos(a), 16 + (10 + 2.5 * math.cos(a * 3 + seed) + r.uniform(-1.6, 1.6)) * math.sin(a)))
        d.polygon(q(P), fill=255)
        for i in range(7):
            x, y = P[(i * 4) % 26]
            d.line(q([(x, y), (x + r.uniform(-3, 3), y + r.uniform(-3, 3))]), fill=255, width=int(.8 * S))
    else:                     # 藁しべ
        for i in range(3):
            x = 11 + 5 * i
            d.line(q([(x, 2 + 2 * i), (x + r.uniform(-3, 3), 16), (x + r.uniform(-4, 4), 30 - 2 * i)]), fill=255, width=int(1.7 * S), joint='curve')
    g = np.asarray(m.resize((n, n), Image.BOX), float) / 255
    a = g > .5
    Y, X = np.mgrid[0:n, 0:n]
    if kind == 'kami':
        c0, c1, c2 = [(0xC8BEA8, 0xF2ECDC, 0xFFFFFA), (0x8A1610, 0xD2342A, 0xF87A5C), (0x9A6A18, 0xE2B040, 0xFFF0B0), (0x2A4A8A, 0x4A86CC, 0xA8D8F4)][seed % 4]
        t = .55 + .018 * (X - Y) + .10 * (np.abs(X - Y * .4 - 9) < 1) + r.normal(0, .04, (n, n))
    elif kind == 'ki':
        c0, c1, c2 = (0x3A2010, 0x9A6A3C, 0xE8C48C)
        t = .55 + .22 * np.sin(X * 2.2 + .5 * np.sin(Y * .4)) + .02 * (16 - X) - .5 * (Y > 26) - .35 * (Y < 6)
    elif kind == 'nuno':
        c0, c1, c2 = (0x07070C, 0x1C1C28, 0x44465C)
        t = .45 + .16 * ((X + Y) % 2 == 0) + .25 * np.sin(X * .35 + Y * .2 + seed)
    else:
        c0, c1, c2 = (0x5A4018, 0xB48C44, 0xF4DC98)
        t = .55 + .2 * np.sin(Y * 1.1 + X)
    t = np.clip(t, 0, 1)[..., None]
    c = np.where(t < .5, rgb(c0) + (rgb(c1) - rgb(c0)) * t * 2, rgb(c1) + (rgb(c2) - rgb(c1)) * (t * 2 - 1))
    # 焦げた縁
    e = a & ~(np.asarray(Image.fromarray((a * 255).astype('u1')).filter(ImageFilter.MinFilter(5))) > 128)
    k = e & (np.sin(np.arctan2(Y - 16, X - 16) * 2 + seed) > (.1 if kind != 'nuno' else .5))
    c[k] = c[k] * .18 + rgb(0x2A1206) * .8
    h = k & (r.random((n, n)) > .80)
    c[h] = rgb(0xFF8A2A)
    return np.dstack([np.clip(c, 0, 255), a * 255])


def zannen():
    """縦長の札。細い朱の枠に、筆の「残念」。角がすこし焦げている"""
    w, h = 48, 96
    s = 8
    r = np.random.default_rng(3)
    Y, X = np.mgrid[0:h, 0:w]
    c = rgb(0xF0E4C4) + (r.normal(0, 5, (h, w)) + 7 * np.sin(Y * .35 + 2 * np.sin(X * .1)))[..., None]
    c -= (np.hypot((X - 24) / 24, (Y - 48) / 48) ** 4)[..., None] * np.array([26, 34, 48])
    m = Image.new('L', (w * s, h * s), 0)
    d = ImageDraw.Draw(m)
    for q in (3.2, 5.0):
        d.rectangle([q * s, q * s, (w - q) * s, (h - q) * s], outline=255, width=int((1.1 if q < 4 else .55) * s))
    k = np.asarray(m.resize((w, h), Image.BOX), float)[..., None] / 255
    c = c * (1 - k * .9) + rgb(0xB8281C) * k * .9
    m = Image.new('L', (w * s, h * s), 0)
    d = ImageDraw.Draw(m)
    f = ImageFont.truetype(FUDE, 35 * s)
    d.text((24 * s, 28 * s), '残', font=f, fill=255, anchor='mm', stroke_width=int(.35 * s))
    d.text((24 * s, 64 * s), '念', font=f, fill=255, anchor='mm', stroke_width=int(.35 * s))
    k = np.asarray(m.resize((w, h), Image.BOX), float)[..., None] / 255
    c = c * (1 - k) + rgb(0x141016) * k
    a = np.ones((h, w))
    for (x, y), q in (((48, 0), 11), ((0, 96), 7)):
        z = np.hypot(X - x, Y - y) + 2.2 * np.sin(X * .9 + Y * .7)
        a[z < q] = 0
        c[(z >= q) & (z < q + 2)] = rgb(0x1C0E08)
        g = (z >= q + 2) & (z < q + 5)
        c[g] = c[g] * .55 + rgb(0x6A3C18) * .4
    return np.dstack([np.clip(c, 0, 255), a * 255])


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    L = [('kami', 0), ('kami', 1), ('kami', 2), ('kami', 3), ('kami', 4), ('kami', 5), ('ki', 11), ('ki', 12), ('ki', 13), ('ki', 14), ('nuno', 21), ('nuno', 22), ('nuno', 23), ('nuno', 24), ('wara', 31), ('wara', 32)]
    a = np.zeros((64, 256, 4))
    for i, (k, s) in enumerate(L):
        a[i // 8 * 32:i // 8 * 32 + 32, i % 8 * 32:i % 8 * 32 + 32] = kakera(k, s)
    A = Image.fromarray(a.astype('u1'), 'RGBA')
    A.save(OUT + 'kakera.png', optimize=True)
    Z = Image.fromarray(zannen().astype('u1'), 'RGBA')
    Z.save(OUT + 'zannen.png', optimize=True)
    if len(sys.argv) > 1:
        W = Image.new('RGBA', (256 * 4 + 200, 384), (90, 120, 90, 255))
        W.alpha_composite(A.resize((1024, 256), 0), (0, 0))
        W.alpha_composite(Z.resize((192, 384), 0), (1028, 0))
        W.convert('RGB').save(sys.argv[1])
