"""封印・巻物納め: ひらいた巻物の紙（表・裏）と、納めた術の絵。
  textures/fx_mesh/makimono/kami.png 256x160 (上 256x80 表の無地、下 256x80 裏の錦)
  textures/fx_mesh/makimono/e.png 256x192 (64x64 が 4x3)。火 岩 水 雷 / 風 氷 砂 木 / 熔岩 矢 手裏剣 渦
  py.sh tools/fx/makimono.py [見本.png]"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/ninkai/textures/fx_mesh/makimono/')
S = 6


def rgb(h):
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], float)


def kami():
    w, h = 256, 80
    r = np.random.default_rng(7)
    Y, X = np.mgrid[0:h, 0:w]
    f = np.asarray(Image.fromarray((r.random((h, w)) * 255).astype('u1')).filter(ImageFilter.GaussianBlur(1.1)), float) / 255 - .5
    c = rgb(0xF0E6C8) + (f * 46 + 5 * np.sin(X * .05) + 4 * np.sin(Y * .11 + X * .02))[..., None]
    for _ in range(60):     # 漉き込んだ繊維
        x, y, a = r.uniform(0, w), r.uniform(14, h - 14), r.uniform(0, 3.14)
        for t in range(int(r.uniform(4, 11))):
            i, j = int(y + math.sin(a) * t + .8 * math.sin(t * .6)), int(x + math.cos(a) * t)
            if 0 <= i < h and 0 <= j < w:
                c[i, j] = c[i, j] * .86 + rgb(0xA88C58) * .12
    c -= (12 * np.clip((np.abs(Y - 39.5) - 22) / 8, 0, 1))[..., None] * np.array([.8, 1, 1.4])
    # 天地: 錦の帯と金の細線
    d = np.minimum(Y, h - 1 - Y)
    u, v = (X / 12) % 1 - .5, (Y / 12) % 1 - .5
    q = np.minimum(np.abs(np.hypot(u, v) - .5), np.abs(np.hypot(np.abs(u) - .5, np.abs(v) - .5) - .5)) < .045
    b = np.where(q[..., None], rgb(0xD8A640), rgb(0x1E3468))
    c = np.where((d < 9)[..., None], b, c)
    c = np.where((d == 9)[..., None], rgb(0xF4D47A), c)
    c = np.where((d == 10)[..., None], rgb(0x7A2418), c)
    c = np.where((d == 0)[..., None], rgb(0x8A5A1C), c)
    # 界線
    for y in (15, h - 16):
        c[y] = c[y] * .5 + rgb(0x8A3A28) * .5
    ura = np.where(q[..., None], rgb(0xC8963A), rgb(0x1A2E5E)) + (f * 22)[..., None]
    ura = np.where((d < 3)[..., None], rgb(0x8A5A1C), ura)
    return np.dstack([np.clip(np.vstack([c, ura]), 0, 255), np.full((160, 256), 255.)])


class E:
    """透ける紙の上の絵。墨の輪郭、平らな彩色、金の線"""

    def __init__(s, seed):
        s.c = np.zeros((64, 64, 3))
        s.a = np.zeros((64, 64))
        s.r = np.random.default_rng(seed)
        s.Y, s.X = np.mgrid[0:64, 0:64] + .5

    def men(s, f, iro, tone=None, sumi=1.6):
        m = Image.new('L', (64 * S, 64 * S), 0)
        f(ImageDraw.Draw(m))
        if sumi:
            k = np.asarray(m.filter(ImageFilter.MaxFilter(2 * int(sumi * S / 2) + 1)).resize((64, 64), Image.BOX), float) / 255 > .45
            s.c[k] = rgb(0x14101A)
            s.a[k] = 255
        k = np.asarray(m.resize((64, 64), Image.BOX), float) / 255 > .5
        t = np.clip(tone(s.X, s.Y) if tone else np.full((64, 64), .5), 0, .999)
        c = np.array([rgb(q) for q in iro])[(t * len(iro)).astype(int)]
        s.c[k] = c[k]
        s.a[k] = 255

    def poly(s, p, iro, tone=None, sumi=1.6):
        s.men(lambda d: d.polygon([(x * S, y * S) for x, y in p], fill=255), iro, tone, sumi)

    def maru(s, x, y, rx, ry, iro, tone=None, sumi=1.6):
        s.men(lambda d: d.ellipse([(x - rx) * S, (y - ry) * S, (x + rx) * S, (y + ry) * S], fill=255), iro, tone, sumi)

    def sen(s, p, w, iro, sumi=0):
        def f(d):
            d.line([(x * S, y * S) for x, y in p], fill=255, width=max(1, int(w * S)), joint='curve')
            for x, y in (p[0], p[-1]):
                d.ellipse([(x - w / 2) * S, (y - w / 2) * S, (x + w / 2) * S, (y + w / 2) * S], fill=255)
        s.men(f, iro if isinstance(iro, tuple) else (iro,), None, sumi)

    def uzu(s, x, y, r, w, iro, turns=2, a0=0, sumi=0):
        s.sen([(x + r * (1 - t) * math.cos(a0 + math.tau * turns * t), y + r * (1 - t) * math.sin(a0 + math.tau * turns * t)) for t in np.linspace(0, .94, 60)], w, iro, sumi)


def hono(e, cx, cy, k, iro):
    """絵巻の炎。巻いた舌が右へなびく"""
    for dx, dy, L, w, b in ((-2, 6, 27, 8, -.55), (0, -4, 31, 9, -.25), (2, 12, 23, 7, -.05), (-4, -12, 25, 7, -.75), (4, 2, 26, 8, .12)):
        P, Q = [], []
        for t in np.linspace(0, 1, 16):
            x, y = cx + dx * k + L * k * t * math.cos(b), cy + dy * k + L * k * t * math.sin(b) + 4.5 * k * math.sin(t * 6 + dx)
            ww = w * k * (1 - t) ** .8 * (.8 + .5 * math.sin(math.pi * min(1, t * 1.6)))
            P.append((x, y - ww * .55))
            Q.append((x, y + ww * .55))
        e.poly(P + Q[::-1], iro, lambda X, Y: 1.0 - (X - cx + 8) / (34 * k) + .10 * np.sin(Y * .8))


def hi(e):
    F = (0x9A1C10, 0xD83E1A, 0xF4822A, 0xFFC656)
    hono(e, 27, 30, 1.18, F)
    e.maru(22, 32, 15, 15, F, lambda X, Y: 1.05 - np.hypot(X - 18, Y - 28) / 21)
    e.uzu(22, 32, 10.5, 2.0, 0xFFF0B0, 1.7, 2)
    e.uzu(22, 32, 10.5, .8, 0xB03A14, 1.7, 2.4)


def iwa(e):
    G = (0x3A3634, 0x5C5650, 0x8A8276, 0xBCB2A0)
    P = [(12, 24), (22, 11), (38, 9), (51, 18), (55, 34), (47, 49), (31, 55), (15, 47), (8, 36)]
    e.poly(P, G, lambda X, Y: 1.12 - (X * .35 + Y * .95) / 62)
    for p in ([(22, 11), (27, 25), (12, 24)], [(27, 25), (44, 28), (51, 18)], [(27, 25), (24, 41), (15, 47)], [(44, 28), (47, 49)], [(24, 41), (31, 55)], [(24, 41), (44, 28)]):
        e.sen(p, 1.5, 0x18141A)
    e.sen([(18, 20), (24, 14), (34, 12)], 1.4, 0xE8E0CC)
    for x, y in ((8, 14), (57, 48), (5, 50), (57, 12)):
        e.poly([(x - 3, y), (x, y - 3), (x + 3, y + 1), (x, y + 3)], G, lambda X, Y: .6 + 0 * X, 1.2)


def mizu(e):
    B = (0x14316E, 0x2458A4, 0x4A8ED2, 0xA8D8F0)
    e.poly([(6, 50), (8, 32), (18, 17), (34, 10), (49, 15), (56, 27), (51, 38), (42, 36), (45, 28), (39, 23), (30, 27), (28, 38), (36, 47), (52, 49), (59, 44), (57, 55), (34, 58), (14, 57)], B, lambda X, Y: 1.05 - (Y - 8) / 52 + .10 * np.sin(X * .5))
    for k in (0, 1, 2):
        e.sen([(11 + 4 * k, 48 - k), (13 + 4 * k, 33 + k), (21 + 3.4 * k, 22 + 2 * k), (33 + 1.5 * k, 16 + 2.6 * k), (45, 20 + 2 * k)], 1.3, 0xF4FCFF)
    for x, y, q in ((56, 24, 4), (52, 15, 3.4), (46, 34, 3.2), (43, 11, 3), (58, 31, 3), (38, 6, 2.4), (54, 7, 2.2), (60, 16, 2)):
        e.maru(x, y, q, q, (0xD8EEF8, 0xFFFFFF), lambda X, Y: 1 - (Y - y + q) / (2 * q), 1.2)


def kami_nari(e):
    e.maru(30, 32, 23, 23, (0x3A2A78, 0x5C48AC, 0x8A78DC), lambda X, Y: 1.0 - np.hypot(X - 26, Y - 26) / 32, 1.6)
    e.uzu(30, 32, 20, 1.5, 0xC8BCFA, 2.2, 1)
    e.poly([(40, 3), (20, 32), (31, 32), (18, 61), (50, 25), (37, 26), (52, 6)], (0xE0A018, 0xFAD84A, 0xFFF8C0), lambda X, Y: 1.05 - (X - 16) / 40, 2.0)


def kaze(e):
    for y, r, x0, x1, c in ((20, 9, 4, 44, 0x6EB49A), (33, 11, 2, 48, 0x9ED8BC), (47, 8, 8, 38, 0x6EB49A)):
        P = [(x0, y + r), (x0 + 12, y + r + 1.5), (x1 - 8, y + r)] + [(x1 + r * .95 * math.cos(a) * (1 - t * .75), y + r * math.sin(a) * (1 - t * .75)) for t, a in ((t, math.pi / 2 - math.tau * 1.35 * t) for t in np.linspace(0, 1, 30))]
        e.sen(P, 5.0, 0x14101A)
        e.sen(P, 3.2, c)
        e.sen(P[:18], 1.0, 0xF2FFF6)
    for x, y, a in ((52, 10, .6), (12, 12, 2.2), (57, 55, 1.2)):
        e.poly([(x, y), (x + 5 * math.cos(a), y + 5 * math.sin(a)), (x + 9 * math.cos(a + .25), y + 9 * math.sin(a + .25)), (x + 5 * math.cos(a + .6), y + 5 * math.sin(a + .6))], (0x4E8A3A, 0x9CC860), lambda X, Y: .3 + .05 * (X - x), 1.1)


def koori(e):
    C = (0x3A74B4, 0x7AB8E0, 0xC4ECF8, 0xFFFFFF)
    for a, L, w in ((-.9, 30, 7), (0, 33, 8.5), (.95, 28, 6.5), (2.2, 22, 6), (3.3, 25, 6.5), (4.3, 24, 6)):
        c, s = math.cos(a), math.sin(a)
        q = lambda u, v: (29 + c * u - s * v, 33 + s * u + c * v)
        e.poly([q(0, -w * .55), q(L * .72, -w * .6), q(L, 0), q(L * .72, w * .6), q(0, w * .55)], C, lambda X, Y: .95 - ((X - 29) * -s + (Y - 33) * c) / (w * 1.6) * .6 - .25)
        e.sen([q(2, 0), q(L * .72, 0), q(L, 0)], .9, 0x2E6AA8)
        e.sen([q(3, -w * .32), q(L * .66, -w * .36)], 1.0, 0xFFFFFF)


def suna(e):
    T = (0x7A5424, 0xB48844, 0xDCB874, 0xF6E4B4)
    e.poly([(4, 40), (12, 27), (26, 21), (42, 24), (59, 17), (54, 30), (59, 42), (46, 47), (32, 55), (17, 51)], T, lambda X, Y: 1.05 - (Y - 16) / 42 + .12 * np.sin(X * .45 + Y * .2))
    for k in range(4):
        e.sen([(10 + 3 * k, 38 + 3 * k), (22 + 2 * k, 29 + 5 * k), (38, 31 + 4.5 * k), (52 - k, 25 + 6 * k)], 1.1, (0x7A5424, 0xFFF4D0)[k % 2])
    for i in range(26):
        x, y = e.r.uniform(4, 60), e.r.uniform(5, 60)
        if e.a[int(y), int(x)] == 0:
            e.maru(x, y, 1.2, 1.2, T, lambda X, Y: .6 + 0 * X, .9)


def ko_no_ha(e):
    e.sen([(8, 56), (20, 42), (34, 34), (54, 12)], 4.6, 0x14101A)
    e.sen([(8, 56), (20, 42), (34, 34), (54, 12)], 2.8, 0x8A5C30)
    for x, y, a, L in ((20, 42, -2.2, 19), (22, 41, .5, 18), (32, 35, -1.9, 20), (35, 33, .7, 20), (46, 21, -2.4, 16), (47, 20, .2, 13), (54, 12, -.9, 11)):
        c, s = math.cos(a), math.sin(a)
        q = lambda u, v: (x + c * u - s * v, y + s * u + c * v)
        e.poly([q(0, 0), q(L * .3, -L * .24), q(L * .7, -L * .19), q(L, 0), q(L * .7, L * .19), q(L * .3, L * .24)], (0x2A5A24, 0x4E8A34, 0x8CBC50), lambda X, Y: .75 - ((X - x) * -s + (Y - y) * c) / (L * .5), 1.3)
        e.sen([q(1, 0), q(L * .85, 0)], .8, 0xD8EC98)


def yougan(e):
    hono(e, 22, 30, .92, (0x6A0E08, 0xB02A10, 0xE86420, 0xFFB040))
    P = [(8, 30), (14, 18), (28, 14), (40, 22), (42, 36), (33, 48), (18, 48), (9, 40)]
    e.poly(P, (0x140C0E, 0x2A1C1C, 0x4A3230), lambda X, Y: 1.0 - (Y - 12) / 40)
    for p in ([(14, 18), (22, 28), (18, 48)], [(22, 28), (33, 26), (40, 22)], [(33, 26), (36, 38), (33, 48)], [(22, 28), (9, 34)]):
        e.sen(p, 2.6, 0xE8541A)
        e.sen(p, 1.0, 0xFFE07A)


def ya(e):
    for k, (dx, dy) in enumerate(((-7, -11), (0, 0), (-5, 12))):
        a = (4 + dx + 6, 40 + dy)
        b = (56 + dx, 24 + dy)
        e.sen([a, b], 3.0, 0x14101A)
        e.sen([a, b], 1.6, 0xC89A5C)
        u = np.array([b[0] - a[0], b[1] - a[1]], float)
        u /= np.hypot(*u)
        v = np.array([-u[1], u[0]])
        q = lambda s, t: tuple(np.array(b) + u * s + v * t)
        e.poly([q(8, 0), q(-3, -3.4), q(-1, 0), q(-3, 3.4)], (0x5A6472, 0xA8B4C0, 0xF0F6FA), lambda X, Y: .8 - .03 * (Y - b[1] + 6) * 3, 1.2)
        q = lambda s, t: tuple(np.array(a) + u * s + v * t)
        for z in (-1, 1):
            e.poly([q(0, 0), q(-3, 4.4 * z), q(8, 4.4 * z), q(12, 0)], ((0xE8E0D0, 0xFFFFFF) if k != 1 else (0xA8281C, 0xE0543C)), lambda X, Y: .6 + 0 * X, 1.1)


def syuriken(e):
    T = (0x20242E, 0x4A5262, 0x8E98A8, 0xE4ECF2)
    P = []
    for i in range(4):
        a = .35 + math.pi / 2 * i
        P += [(31 + 27 * math.cos(a), 32 + 27 * math.sin(a)), (31 + 9 * math.cos(a + .62), 32 + 9 * math.sin(a + .62))]
    e.poly(P, T, lambda X, Y: .55 + .4 * np.sin(np.arctan2(Y - 32, X - 31) * 4 - .4) - .004 * (Y - 32))
    for i in range(4):
        a = .35 + math.pi / 2 * i
        e.sen([(31 + 7 * math.cos(a), 32 + 7 * math.sin(a)), (31 + 25 * math.cos(a), 32 + 25 * math.sin(a))], .9, 0x14101A)
    e.maru(31, 32, 4.4, 4.4, (0x14101A,), None, 0)
    e.maru(31, 32, 2.6, 2.6, (0xF0E6C8,), None, 0)
    for r, a0 in ((30, 1.2), (30, 3.0), (30, 4.6)):
        e.sen([(31 + r * math.cos(a0 + t), 32 + r * math.sin(a0 + t)) for t in np.linspace(0, .55, 8)], 1.3, 0x4A5262)


def uzu(e):
    e.maru(31, 32, 24, 24, (0x3A1A56, 0x6A3A94, 0xA46CC8, 0xE4C0F0), lambda X, Y: 1.0 - np.hypot(X - 26, Y - 26) / 34)
    e.uzu(31, 32, 21, 3.4, 0x14101A, 2.6, .6)
    e.uzu(31, 32, 20.5, 1.6, 0xF8E8FF, 2.6, .5)
    for i in range(7):
        a = math.tau * i / 7
        e.sen([(31 + 25 * math.cos(a), 32 + 25 * math.sin(a)), (31 + 30 * math.cos(a + .28), 32 + 30 * math.sin(a + .28))], 2.0, 0x4A2468)


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    K = Image.fromarray(kami().astype('u1'), 'RGBA')
    K.save(OUT + 'kami.png', optimize=True)
    a = np.zeros((192, 256, 4))
    for i, f in enumerate((hi, iwa, mizu, kami_nari, kaze, koori, suna, ko_no_ha, yougan, ya, syuriken, uzu)):
        e = E(i)
        f(e)
        a[i // 4 * 64:i // 4 * 64 + 64, i % 4 * 64:i % 4 * 64 + 64] = np.dstack([np.clip(e.c, 0, 255), e.a])
    A = Image.fromarray(a.astype('u1'), 'RGBA')
    A.save(OUT + 'e.png', optimize=True)
    if len(sys.argv) > 1:
        W = Image.new('RGBA', (1024 + 768, 768), (228, 216, 184, 255))
        W.alpha_composite(A.resize((1024, 768), 0), (0, 0))
        W.alpha_composite(K.resize((768, 480), 0), (1024, 0))
        W.convert('RGB').save(sys.argv[1])
