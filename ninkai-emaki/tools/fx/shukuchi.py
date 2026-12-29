"""忍法・縮地・標: 畳まれる土地の裏に張られた金屏風（六扇、同じ道の四季）と、省いた道のりを隠す源氏雲。
  textures/fx_mesh/shukuchi/byoubu.png  288x192 (96x96 が 3x2)。横=道の幅、縦=道のり。上が遠い方
  textures/fx_mesh/shukuchi/kumo.png    256x192 (256x64 が 3段)。雲の一切れ
  py.sh tools/fx/shukuchi.py [見本.png]"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/ninkai/textures/fx_mesh/shukuchi/')
S = 4


def rgb(h):
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], float)


def kinpaku(w, h, seed):
    """金箔。四角い箔の継ぎ目と、かすかな剥げ"""
    r = np.random.default_rng(seed)
    y, x = np.mgrid[0:h, 0:w]
    k = 15
    t = r.uniform(-.09, .09, (h // k + 2, w // k + 2))[(y // k), (x // k)]
    t += .05 * np.sin(x * .11 + 2 * np.sin(y * .05)) + r.normal(0, .025, (h, w))
    edge = ((x % k) == 0) | ((y % k) == 0)
    t = .60 + t + .10 * edge
    a, b, c, d = rgb(0x8A5A14), rgb(0xC8942C), rgb(0xE8C45C), rgb(0xFFF0B0)
    u = np.clip(t, 0, 1)[..., None]
    o = np.where(u < .45, a + (b - a) * u / .45, np.where(u < .75, b + (c - b) * (u - .45) / .30, c + (d - c) * (u - .75) / .25))
    hage = r.random((h // 3 + 1, w // 3 + 1))[(y // 3), (x // 3)] > .993
    o[hage] = rgb(0x6A3A1C)
    return o


class E_:
    """高い解像度で描いて縮める一枚"""

    def __init__(s, w, h, seed):
        s.w, s.h = w, h
        s.a = kinpaku(w, h, seed)
        s.r = np.random.default_rng(seed + 100)

    def men(s, f, iro, tone=None, k=None):
        m = Image.new('L', (s.w * S, s.h * S), 0)
        f(ImageDraw.Draw(m))
        m = np.asarray(m.resize((s.w, s.h), Image.BOX), float) / 255
        m = np.where(m > .5, 1.0, np.where(m > .25, .35, 0))[..., None]
        if isinstance(iro, tuple):
            Y, X = np.mgrid[0:s.h, 0:s.w]
            t = np.clip(tone(X, Y) if tone else np.full(X.shape, .5), 0, .999)
            c = np.array([rgb(q) for q in iro])[(t * len(iro)).astype(int)]
        else:
            c = rgb(iro)
        s.a = s.a * (1 - m) + c * m

    def poly(s, p, iro, tone=None):
        s.men(lambda d: d.polygon([(x * S, y * S) for x, y in p], fill=255), iro, tone)

    def maru(s, x, y, rx, ry, iro, tone=None):
        s.men(lambda d: d.ellipse([(x - rx) * S, (y - ry) * S, (x + rx) * S, (y + ry) * S], fill=255), iro, tone)

    def sen(s, p, w, iro):
        s.men(lambda d: (d.line([(x * S, y * S) for x, y in p], fill=255, width=max(1, int(w * S)), joint='curve')), iro)


def miti(e, x0=48, seed=0, w0=15, w1=6):
    """同じ一本の道。下（手前）から上（遠く）へうねる"""
    P = [(x0 + 15 * math.sin(t * 5.2 + seed) * t + 4 * math.sin(t * 9), 96 - 92 * t, w0 + (w1 - w0) * t) for t in np.linspace(0, 1, 40)]
    for d, c in ((1.6, 0x6A4418), (0, 0xF2E2BC)):
        e.poly([(x - w - d, y) for x, y, w in P] + [(x + w + d, y) for x, y, w in P[::-1]], c)
    for i in range(5, 38, 5):
        x, y, w = P[i]
        e.sen([(x - w * .5, y), (x - w * .1, y + .6)], .8, 0xC8A870)
        e.sen([(x + w * .2, y + 2), (x + w * .6, y + 2.4)], .8, 0xC8A870)


def matu(e, x, y, k=1.0, muki=1):
    """松。幹のうねりと、雲形の葉の段"""
    e.sen([(x, y), (x + 2 * muki * k, y - 8 * k), (x - 1 * muki * k, y - 16 * k), (x + 3 * muki * k, y - 25 * k)], 3.2 * k, 0x3A2214)
    e.sen([(x - .8 * k, y - 1), (x + 1.2 * muki * k, y - 8 * k), (x - 1.8 * muki * k, y - 16 * k)], 1.0 * k, 0x8A5C34)
    for dx, dy, w in ((9, -13, 9), (-8, -18, 8.5), (3, -27, 10), (10, -22, 6)):
        cx, cy = x + dx * muki * k, y + dy * k
        for ox, oy, r in ((-.55, .1, .55), (0, -.12, .7), (.55, .1, .5)):
            e.maru(cx + ox * w * k, cy + oy * w * k, r * w * k, r * w * k * .62, 0x0C2416)
        for ox, oy, r in ((-.55, .0, .45), (0, -.26, .58), (.55, .0, .40)):
            e.maru(cx + ox * w * k, cy + oy * w * k, r * w * k, r * w * k * .48, (0x1E4A2A, 0x2E6E3C, 0x6AA45A), lambda X, Y, cy=cy, w=w: .5 - (Y - cy + 1) / (w * k) + .10 * ((X + Y) % 3 == 0))


def yama(e, x, y, w, h, iro):
    p = [(x - w, y)] + [(x - w + 2 * w * t, y - h * (math.exp(-((t - .5) / .20) ** 2) * .8 + .2 * math.sin(math.pi * t)) - 1.2 * math.sin(t * 40)) for t in np.linspace(0, 1, 40)] + [(x + w, y)]
    e.poly([(a, b - 1.2) for a, b in p], 0x101A28)
    e.poly(p, iro, lambda X, Y: .15 + (Y - (y - h)) / h * .9 + .10 * np.sin(X * .8 + Y * .3))


def nami(e, y0, y1, seed=0):
    """青海の水。帯と波頭"""
    e.poly([(0, y0)] + [(x, y0 + 2.5 * math.sin(x * .13 + seed)) for x in range(0, 97, 3)] + [(96, y1), (0, y1)], (0x12306A, 0x1C4C94, 0x2C70BC), lambda X, Y: .5 + .5 * np.sin(Y * .55 + 1.6 * np.sin(X * .10 + seed)))
    for i in range(int((y1 - y0) / 6)):
        y = y0 + 4 + 6 * i
        P = [(x, y + 2.0 * math.sin(x * .20 + i * 1.9 + seed)) for x in range(int(3 + 9 * (i % 3)), int(94 - 13 * ((i + 1) % 3)), 3)]
        e.sen(P, .9, 0xE4F2F4)


def kumo_e(e, x, y, w, seed=0):
    """絵の中の金雲"""
    for d, c in ((1.1, 0x8A5A14), (0, 0xF4D880)):
        for i, (ox, oy, r) in enumerate(((-.8, .2, .34), (-.35, -.05, .46), (.15, .12, .42), (.62, -.08, .40), (.95, .2, .26))):
            e.maru(x + ox * w, y + oy * w * .5, r * w * .75 + d, r * w * .30 + d, c)
    e.sen([(x - .7 * w, y + .06 * w), (x - .2 * w, y - .06 * w), (x + .4 * w, y + .02 * w)], .8, 0xFFFBE0)


def ougi(i):
    """六扇。春の桜、夏の川と橋、松並木、秋の紅葉、芒と月、雪の山"""
    e = E_(96, 96, 40 + i)
    if i == 0:
        yama(e, 70, 30, 40, 22, (0x9CC0C8, 0x5E92A8, 0x3E7094))
        miti(e, 44, .4)
        for x, y, k in ((16, 62, 1.0), (80, 84, 1.25), (74, 44, .6)):
            e.sen([(x, y), (x + 3 * k, y - 11 * k), (x - 2 * k, y - 22 * k)], 3.4 * k, 0x3A2018)
            e.sen([(x + 2 * k, y - 10 * k), (x + 12 * k, y - 18 * k)], 1.8 * k, 0x3A2018)
            for j in range(26):
                a, r = e.r.uniform(0, 6.28), math.sqrt(e.r.random()) * 15 * k
                e.maru(x + 2 * k + r * math.cos(a), y - 23 * k + r * .62 * math.sin(a), 3.6 * k, 3.0 * k, (0xB8486C, 0xEE9CB4, 0xFFE4EA)[j % 3 if j > 6 else 0])
        for j in range(16):
            e.maru(e.r.uniform(4, 92), e.r.uniform(40, 94), 1.0, .8, 0xFFE4EA)
        kumo_e(e, 20, 14, 22)
    elif i == 1:
        miti(e, 48, 2.0)
        nami(e, 36, 64, 1)
        # 太鼓橋
        A = [(48 + 13 * math.sin(t * 5.2 + 2) * t * 0 + 0, 0) for t in (0,)]
        for q in (-1, 1):
            e.sen([(48 + q * 13 + 1, 72), (48 + q * 12, 58), (48 + q * 11, 42), (48 + q * 11, 28)], 3.0, 0x4A0E0C)
        e.poly([(35, 72), (36.5, 50), (37.5, 28), (58.5, 28), (59.5, 50), (61, 72)], (0x8A5A34, 0xC08A54, 0xE4BC84), lambda X, Y: ((Y * .5) % 2) / 2 * .6 + .2)
        for y in range(30, 73, 3):
            e.sen([(36, y), (60, y)], .7, 0x5A3418)
        for q in (-1, 1):
            e.sen([(48 + q * 13, 73), (48 + q * 12, 52), (48 + q * 10.6, 28)], 2.0, 0xD0341E)
            for y in (74, 58, 43, 29):
                e.maru(48 + q * (13 - (74 - y) * .05), y - 3, 2.0, 3.0, 0x1A1410)
                e.maru(48 + q * (13 - (74 - y) * .05), y - 5.2, 1.6, 1.4, 0xF4D060)
        for x, y in ((10, 30), (84, 78)):
            for j in range(9):
                e.sen([(x, y), (x + (j - 4) * 2.2, y - 14 + abs(j - 4) * 1.2)], 1.2, (0x2E6E3C, 0x6AA45A)[j % 2])
            for j in range(3):
                e.maru(x + (j - 1) * 5, y - 14 - (j % 2) * 3, 2.4, 2.8, 0x3A3CA8)
                e.maru(x + (j - 1) * 5, y - 13 - (j % 2) * 3, 1.0, 1.2, 0xF8E070)
        kumo_e(e, 78, 14, 20)
    elif i == 2:
        yama(e, 24, 26, 34, 17, (0x8AA8B8, 0x4E7890, 0x2E5474))
        miti(e, 48, 3.6)
        for x, y, k, q in ((84, 96, 1.25, -1), (12, 84, 1.15, 1), (80, 58, .8, -1), (20, 50, .7, 1), (68, 34, .45, -1)):
            matu(e, x, y, k, q)
        kumo_e(e, 72, 10, 22)
    elif i == 3:
        nami(e, 78, 97, 3)
        yama(e, 60, 34, 50, 24, (0xD8A860, 0xB4703C, 0x7C4028))
        miti(e, 46, 5.0)
        for x, y, k in ((82, 72, 1.15), (14, 90, 1.2), (18, 44, .65)):
            e.sen([(x, y), (x - 2 * k, y - 12 * k), (x + 3 * k, y - 24 * k)], 3.0 * k, 0x2E1A14)
            for j in range(30):
                a, r = e.r.uniform(0, 6.28), math.sqrt(e.r.random()) * 14 * k
                e.maru(x + r * math.cos(a), y - 24 * k + r * .66 * math.sin(a), 2.9 * k, 2.4 * k, (0x7A1410, 0xC82C1A, 0xF0702C, 0xF8B44C)[j % 4 if j > 8 else 0])
        for j in range(18):
            e.maru(e.r.uniform(4, 92), e.r.uniform(40, 94), 1.2, .9, (0xC82C1A, 0xF0702C)[j % 2])
        kumo_e(e, 22, 12, 20)
    elif i == 4:
        e.maru(66, 24, 17.5, 17.5, 0x5A5850)
        e.maru(66, 24, 16.3, 16.3, (0xA8A89C, 0xD8D8CC, 0xF8F8F0), lambda X, Y: 1.05 - np.hypot(X - 60, Y - 18) / 26)
        yama(e, 30, 44, 40, 14, (0x6E7CA0, 0x46527C, 0x2A3258))
        miti(e, 46, .9)
        for x in range(2, 96, 4):
            for q in range(2):
                y = 96 - (x * 7 % 9) - 26 * q * (abs(x - 48) > 24)
                if abs(x - 46) < 15 and y > 70:
                    continue
                b = 5 * math.sin(x * .9 + q)
                h = 22 + 8 * math.sin(x * 1.7)
                e.sen([(x, y), (x + b * .4, y - h * .6), (x + b, y - h)], 1.0, 0x5A5A22)
                e.sen([(x + b, y - h), (x + b + 3, y - h - 5), (x + b + 6, y - h - 6)], 1.8, 0xF6EEDA)
        kumo_e(e, 20, 20, 22)
    else:
        yama(e, 50, 50, 52, 40, (0xFFFFFF, 0xDCE8F4, 0x90A8C8))
        miti(e, 48, 2.7)
        for x, y, k, q in ((14, 82, 1.1, 1), (84, 90, 1.1, -1), (76, 56, .6, -1)):
            matu(e, x, y, k, q)
            for dx, dy, w in ((9, -13, 9), (-8, -18, 8.5), (3, -27, 10), (10, -22, 6)):
                e.maru(x + dx * q * k, y + (dy - 3.4) * k, w * .95 * k, 2.4 * k, 0xF8FCFF)
        for j in range(34):
            e.maru(e.r.uniform(2, 94), e.r.uniform(4, 94), .9, .9, 0xFFFFFF)
        kumo_e(e, 74, 12, 20)
    a = e.a
    # 縁: 朱の錦と、黒塗りの框、角の金具
    Y, X = np.mgrid[0:96, 0:96]
    d = np.minimum(np.minimum(X, 95 - X), np.minimum(Y, 95 - Y))
    nis = np.where(((X + Y) // 2 % 2 == 0)[..., None], rgb(0xA8281E), rgb(0x7A1614))
    nis = np.where((((X - Y) % 6 == 0) & ((X + Y) % 6 == 0))[..., None], rgb(0xE8B848), nis)
    a = np.where((d < 7)[..., None], nis, a)
    a = np.where((d == 7)[..., None], rgb(0xE8C45C), a)
    a = np.where((d == 8)[..., None], rgb(0x3A1C10), a)
    a = np.where((d < 3)[..., None], rgb(0x140E10), a)
    a = np.where((d == 1)[..., None], rgb(0x4A3438), a)
    kado = (np.minimum(X, 95 - X) < 11) & (d < 4) & (np.minimum(Y, 95 - Y) < 11)
    a = np.where(kado[..., None], np.where((d == 1)[..., None], rgb(0xFFF0B0), np.where((d == 3)[..., None], rgb(0x7A4C14), rgb(0xD8A83C))), a)
    return a


def kumo(seed):
    """源氏雲の一切れ。平たい底と、丸い指のような縁。箔の上に盛り上げの線"""
    r = np.random.default_rng(seed)
    w, h = 256, 64
    m = Image.new('L', (w * S, h * S), 0)
    d = ImageDraw.Draw(m)
    y0 = 0
    rows = []
    n = 5
    for i in range(n):
        y = h * (.18 + .64 * i / (n - 1))
        q = 1 - abs(i - 2) / 2.6
        o = r.uniform(-.17, .17) * (1 - abs(i - 2) * .1) * (i != 2)
        a, b = w * (.5 + o - .46 * q * r.uniform(.66, 1.0)), w * (.5 + o + .46 * q * r.uniform(.66, 1.0))
        a, b = max(6, a), min(w - 6, b)
        k = h * .125 * r.uniform(.95, 1.25)
        rows.append((a, b, y, k))
        d.rounded_rectangle([a * S, (y - k) * S, b * S, (y + k) * S], radius=k * S, fill=255)
    g = np.asarray(m.filter(ImageFilter.GaussianBlur(2.2 * S)), float) / 255
    m = g > .5
    sm = np.asarray(Image.fromarray((m * 255).astype('u1')).resize((w, h), Image.BOX), float) / 255
    ue = np.asarray(Image.fromarray((np.clip(g, 0, 1) * 255).astype('u1')).filter(ImageFilter.GaussianBlur(3 * S)).resize((w, h), Image.BOX), float) / 255
    gy, gx = np.gradient(ue)
    a = kinpaku(w, h, seed)
    lit = np.clip(1 + (gy * 6.5 + gx * 2.5), .55, 1.45)[..., None]
    a = np.clip(a * lit, 0, 255)
    # 盛り上げの輪郭（二重）と散らし
    fu = (sm > .5)
    hi = Image.fromarray((fu * 255).astype('u1'))
    e1 = np.asarray(hi.filter(ImageFilter.MinFilter(3))) > 128
    e2 = np.asarray(hi.filter(ImageFilter.MinFilter(9))) > 128
    e3 = np.asarray(hi.filter(ImageFilter.MinFilter(11))) > 128
    a[fu & ~e1] = rgb(0x7A4C14)
    a[e2 & ~e3] = rgb(0xFFF6C8)
    for _ in range(50):
        x, y = int(r.uniform(2, w - 5)), int(r.uniform(2, h - 5))
        if e3[y, x]:
            a[y:y + 2, x:x + 2] = rgb(0xFFFBE4)
    return np.dstack([a, np.where(fu, 255, 0)])


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    b = np.zeros((192, 288, 3))
    for i in range(6):
        b[i // 3 * 96:i // 3 * 96 + 96, i % 3 * 96:i % 3 * 96 + 96] = ougi(i)
    B = Image.fromarray(np.clip(b, 0, 255).astype('u1')).convert('RGBA')
    B.save(OUT + 'byoubu.png', optimize=True)
    K = Image.fromarray(np.vstack([kumo(300 + i) for i in range(3)]).astype('u1'), 'RGBA')
    K.save(OUT + 'kumo.png', optimize=True)
    if len(sys.argv) > 1:
        W = Image.new('RGBA', (288 * 3 + 256 * 3 + 20, 576), (60, 70, 80, 255))
        W.alpha_composite(B.resize((864, 576), 0), (0, 0))
        k = K.resize((768, 576), 0)
        W.alpha_composite(k, (884, 0))
        W.convert('RGB').save(sys.argv[1])
