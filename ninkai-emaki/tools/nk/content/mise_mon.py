"""店の印（看板・暖簾・前掛け・画面で共通）。mon('makimono', 32) → 0..1 の濃さの配列（上が 0 行目）。
どれも品物の形から起こした、この作品だけの印。家紋や実在の屋号は使わない。

makimono 開いた巻物と一筋の墨 / buki 火床の上の刃 / dougu 縄をくぐった苦無の輪 / yorozu 四つの升 / kusuri 葉と雫 / chaya 串と湯気 / gofuku 袖と糸 / gyoushou 道と笈
"""
import numpy as np


class G:
    def __init__(self, n, ss=6):
        self.n, self.ss = n, ss
        a = (np.arange(n * ss) + .5) / (n * ss) * 32
        self.x, self.y = np.meshgrid(a, a)
        self.m = np.zeros_like(self.x, bool)

    def put(self, w):
        self.m |= w
        return self

    def cut(self, w):
        self.m &= ~w
        return self

    def disc(self, x, y, r):
        return (self.x - x) ** 2 + (self.y - y) ** 2 <= r * r

    def ring(self, x, y, r, w):
        return np.abs(np.hypot(self.x - x, self.y - y) - r) <= w / 2

    def rect(self, x0, y0, x1, y1):
        return (self.x >= x0) & (self.x <= x1) & (self.y >= y0) & (self.y <= y1)

    def seg(self, x0, y0, x1, y1, w):
        dx, dy = x1 - x0, y1 - y0
        t = np.clip(((self.x - x0) * dx + (self.y - y0) * dy) / (dx * dx + dy * dy), 0, 1)
        return np.hypot(self.x - x0 - t * dx, self.y - y0 - t * dy) <= w / 2

    def path(self, pts, w):
        o = np.zeros_like(self.m)
        for a, b in zip(pts, pts[1:]):
            o |= self.seg(*a, *b, w)
        return o

    def poly(self, pts):
        o = np.zeros_like(self.m)
        j = len(pts) - 1
        for i in range(len(pts)):
            (xi, yi), (xj, yj) = pts[i], pts[j]
            c = ((yi > self.y) != (yj > self.y)) & (self.x < (xj - xi) * (self.y - yi) / ((yj - yi) or 1e-9) + xi)
            o ^= c
            j = i
        return o

    def out(self):
        return self.m.reshape(self.n, self.ss, self.n, self.ss).mean((1, 3))


def makimono(g):
    for y in (6, 26):
        g.put(g.rect(5, y - 2.2, 27, y + 2.2)).put(g.rect(2, y - 1.1, 30, y + 1.1))
    g.put(g.rect(8, 8, 24, 24)).cut(g.rect(9.8, 9.6, 22.2, 22.4))
    pts = [(12.4 + 4.4 * np.sin(i / 14 * 2 * np.pi * .95) + i * .26, 11.3 + i * .72) for i in range(15)]
    g.put(g.path(pts, 2.5))


def buki(g):
    g.put(g.poly([(16, 1.5), (19.6, 8), (18.6, 19), (13.4, 19), (12.4, 8)])).cut(g.rect(15.5, 6, 16.5, 17))
    g.put(g.rect(9.5, 20, 22.5, 22.2))
    for x, h in ((5.5, 5.5), (10.7, 8), (21.3, 8), (26.5, 5.5)):          # 炎
        g.put(g.poly([(x - 2.9, 30), (x - 2.4, 30 - h * .55), (x + .5, 30 - h), (x + 1.5, 30 - h * .5), (x + 2.9, 30)]))
    g.put(g.rect(2.6, 28.6, 29.4, 30.6)).put(g.rect(14.8, 22, 17.2, 29))


def dougu(g):
    g.put(g.ring(16, 7.5, 5, 2.8)).put(g.rect(14.6, 12, 17.4, 18))
    g.put(g.poly([(16, 31), (11.5, 19.5), (16, 16.5), (20.5, 19.5)])).cut(g.seg(16, 19.5, 16, 27, .9))
    wave = [(2 + i * 1.0, 9.5 + 3.6 * np.sin(i / 28 * 2 * np.pi)) for i in range(29)]
    g.cut(g.path(wave, 5.2)).put(g.path(wave, 2.8))


def yorozu(g):
    for i, (x, y) in enumerate(((9, 9), (23, 9), (9, 23), (23, 23))):
        g.put(g.rect(x - 5.6, y - 5.6, x + 5.6, y + 5.6)).cut(g.rect(x - 3.5, y - 3.5, x + 3.5, y + 3.5))
        g.put([g.disc(x, y, 1.9), g.seg(x - 2.1, y + 2.1, x + 2.1, y - 2.1, 1.9), g.rect(x - 2.2, y - .9, x + 2.2, y + .9), g.rect(x - 1.6, y - 1.6, x + 1.6, y + 1.6)][i])


def kusuri(g):
    a = g.disc(9.5, 17, 11.5) & g.disc(20, 9, 11.5)
    b = g.disc(22.5, 17, 11.5) & g.disc(12, 9, 11.5)
    g.put(a | b).cut(g.seg(16, 4, 16, 19, 1.3))
    g.cut(g.seg(6, 5, 15, 15, .9) | g.seg(26, 5, 17, 15, .9))
    g.put(g.disc(16, 26, 4)).put(g.poly([(16, 17.6), (12.7, 24), (19.3, 24)]))


def chaya(g):
    for i, (x, y) in enumerate(((22, 7.5), (16, 13.5), (10, 19.5))):
        g.put(g.disc(x, y, 4.4))
        if i != 1:
            g.cut(g.disc(x, y, 1.9))
    g.put(g.seg(5.5, 24, 2.5, 27, 2)).put(g.seg(25.4, 4.1, 28.5, 1, 2))
    for x in (17, 23, 29):
        g.put(g.path([(x + 1.3 * np.sin(i * .8), 20 + i * 1.15) for i in range(9)], 1.9))


def gofuku(g):
    g.put(g.poly([(3, 5), (29, 5), (29, 13), (22.5, 13), (22.5, 29), (9.5, 29), (9.5, 13), (3, 13)]))
    g.cut(g.poly([(12, 4), (20, 4), (16.7, 14)])).cut(g.seg(16, 13, 12.5, 30, 1.2))
    g.cut(g.rect(5, 9.4, 9, 10.6) | g.rect(23, 9.4, 27, 10.6))
    for i in range(3):
        g.cut(g.disc(19.5 - .4 * i, 18 + i * 4, 1.15))


def gyoushou(g):
    g.put(g.rect(9, 3, 23, 19)).cut(g.rect(11, 6.5, 21, 10.5)).cut(g.rect(11, 12.3, 21, 13.6)).cut(g.rect(11, 15.4, 21, 16.7))
    g.put(g.rect(7, 1.6, 25, 4.2)).put(g.rect(8.6, 18, 10.8, 22.5) | g.rect(21.2, 18, 23.4, 22.5))
    g.put(g.path([(2 + i, 27 + 2.0 * np.sin(i / 28 * 2 * np.pi * 1.5)) for i in range(29)], 2.6))


ALL = dict(makimono=makimono, buki=buki, dougu=dougu, yorozu=yorozu, kusuri=kusuri, chaya=chaya, gofuku=gofuku, gyoushou=gyoushou)


def mon(name, n):
    g = G(n)
    ALL[name](g)
    return g.out()


if __name__ == '__main__':
    import sys

    from PIL import Image
    im = Image.new('L', (8 * 104, 104 + 60), 235)
    for i, k in enumerate(ALL):
        im.paste(Image.fromarray((255 - mon(k, 96) * 235).astype('uint8')), (i * 104 + 4, 4))
        im.paste(Image.fromarray((255 - mon(k, 16) * 235).astype('uint8')).resize((48, 48), 0), (i * 104 + 28, 108))
    im.save(sys.argv[1])
