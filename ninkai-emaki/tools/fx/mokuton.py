#!/usr/bin/env python3
"""木遁の絵: 樹皮と葉。どちらも明暗だけを描き、色は季節の色階段（シェーダー mokuton_ki / mokuton_ha）が決める。

    python3 tools/fx/mokuton.py [確認用の一覧.png]

fx_mesh/mokuton/juhi    樹皮。縦に裂けた板が重なる。R=高さ
fx_mesh/mokuton/konoha  葉の房が 4×2。桜 青葉 紅葉 ちぎれた葉 / 合歓の羽 合歓の花 竹の葉 若葉。R=明暗 B=欠ける順 A=形
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx_mesh/mokuton')


def save(name, r, g, b, a):
    im = Image.fromarray((np.clip(np.stack([r, g, b, a], -1), 0, 1) * 255 + .5).astype(np.uint8), 'RGBA')
    im.save(os.path.join(ROOT, name + '.png'))
    return im


# ------------------------------------------------------------ 樹皮

def lattice(rng, gx, gy, n):
    """gx×gy の升目でくり返す、なめらかな乱れ 0..1"""
    g = rng.random((gy, gx))
    y, x = np.mgrid[0:n, 0:n].astype(float)
    return g, gx / n, gy / n


def pick(f, x, y):
    g, kx, ky = f
    u, v = x * kx, y * ky
    i, j = np.floor(u).astype(int), np.floor(v).astype(int)
    a, b = u - i, v - j
    a, b = a * a * (3 - 2 * a), b * b * (3 - 2 * b)
    h, w = g.shape
    q = lambda jj, ii: g[jj % h, ii % w]
    return (q(j, i) * (1 - a) + q(j, i + 1) * a) * (1 - b) + (q(j + 1, i) * (1 - a) + q(j + 1, i + 1) * a) * b


def juhi():
    """縦に長い畝が寄っては離れる、年を経た桜の木肌"""
    n = 128
    rng = np.random.default_rng(77)
    y, x = np.mgrid[0:n, 0:n].astype(float)
    k = 2 * math.pi / n
    xx = x + 3.2 * np.sin(y * k + 1.0) + 2.0 * np.sin(y * k * 2 + 2.1) + (pick(lattice(rng, 8, 8, n), x, y) - .5) * 7
    a, b, c = lattice(rng, 12, 3, n), lattice(rng, 20, 5, n), lattice(rng, 40, 6, n)
    f1, f2 = pick(a, xx, y), pick(b, xx + 31, y + 17)
    ridge = np.clip(np.minimum(np.abs(f1 - .5) * 5.2, np.abs(f2 - .5) * 6.4 + .10), 0, 1)
    v = .10 + .62 * ridge ** .62 + .22 * (pick(c, xx, y) - .5) + .10 * (pick(lattice(rng, 6, 4, n), x, y) - .5)
    # 左上からの光: 畝の右側を落とす
    v += np.clip((np.roll(ridge, -1, 1) - np.roll(ridge, 1, 1)) * .30, -.13, .16) + np.clip((np.roll(ridge, -1, 0) - ridge) * .4, -.08, .10)
    # 板を横に断つ割れ目
    for _ in range(26):
        cy, cx, L = int(rng.integers(0, n)), int(rng.integers(0, n)), int(rng.integers(4, 10))
        for i in range(L):
            q, r = (cx + i) % n, (cy + (i > L // 2)) % n
            if ridge[r, q] > .25:
                v[r, q] -= .26
                v[(r + 1) % n, q] += .09
    v = np.clip(v, .03, 1)
    v = np.floor(v * 10 + .5) / 10
    return save('juhi', v, ridge, np.random.default_rng(1).random((n, n)), np.ones((n, n)))


# ------------------------------------------------------------ 葉の房

S = 64


class Cell:
    """1房。奥の葉から順に、形ごとに塗り重ねる"""

    def __init__(self, seed):
        self.v = np.zeros((S, S))
        self.a = np.zeros((S, S))
        self.e = np.zeros((S, S))
        self.rng = np.random.default_rng(seed)

    def shape(self, poly, shade, edge=.18):
        """poly を塗る。shade(x, y) が明暗。外周の1画素は暗くして、葉どうしを分ける"""
        im = Image.new('L', (S * 4, S * 4), 0)
        ImageDraw.Draw(im).polygon([(px * 4, py * 4) for px, py in poly], fill=255)
        m = np.asarray(im.resize((S, S), Image.BOX), float) / 255 > .45
        y, x = np.mgrid[0:S, 0:S].astype(float) + .5
        inner = m & np.roll(m, 1, 0) & np.roll(m, -1, 0) & np.roll(m, 1, 1) & np.roll(m, -1, 1)
        val = shade(x, y) - edge * (m & ~inner)
        self.v = np.where(m, val, self.v)
        self.a = np.where(m, 1, self.a)
        self.e = np.where(m, self.rng.uniform(.1, 1), self.e)

    def out(self):
        # 縁の外へも色をにじませ、縮めた時に黒く縁取られないようにする
        v, a = self.v.copy(), self.a > 0
        for _ in range(6):
            s, c = np.zeros_like(v), np.zeros_like(v)
            for d in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                s += np.roll(v * a, d, (0, 1))
                c += np.roll(a * 1.0, d, (0, 1))
            g = ~a & (c > 0)
            v = np.where(g, s / np.maximum(c, 1), v)
            a = a | g
        return np.clip(np.floor(v * 10 + .5) / 10, 0, 1), self.e, self.a


def rot(pts, an, cx, cy):
    c, s = math.cos(an), math.sin(an)
    return [(cx + x * c - y * s, cy + x * s + y * c) for x, y in pts]


def petal5(c, cx, cy, r, an, lum):
    """五弁の桜。先に切れ込み、付け根が紅い"""
    for k in range(5):
        a = an + k * math.tau / 5
        p = [(0, 0), (r * .30, -r * .34), (r * .72, -r * .42), (r * 1.0, -r * .20), (r * .86, 0), (r * 1.0, r * .20), (r * .72, r * .42), (r * .30, r * .34)]
        c.shape(rot(p, a, cx, cy), lambda x, y: lum - .50 * np.clip(1 - np.hypot(x - cx, y - cy) / (r * .55), 0, 1) + .07 * math.sin(a), .20)


def oval(c, cx, cy, L, w, an, lum, tip=1.0):
    """中ほどが膨らみ先の尖った葉。片側が明るい"""
    p = [(-L * .5, 0), (-L * .28, -w * .42), (0, -w * .5), (L * .26, -w * .34), (L * .5 * tip, 0), (L * .26, w * .34), (0, w * .5), (-L * .28, w * .42)]
    s, co = math.sin(an), math.cos(an)

    def shade(x, y):
        across = -(x - cx) * s + (y - cy) * co
        along = (x - cx) * co + (y - cy) * s
        vein = .22 * (np.abs(across) < .7) + .07 * (np.floor((along + np.abs(across) * 1.1) / 2.6) % 2 == 0)
        return lum + np.where(across < 0, .12, -.10) + vein
    c.shape(rot(p, an, cx, cy), shade)


def maple(c, cx, cy, r, an, lum):
    """七つに裂けた、いろは紅葉"""
    pts = []
    lobes = [(-2.35, .52), (-1.50, .78), (-.74, .95), (0, 1.08), (.74, .95), (1.50, .78), (2.35, .52)]
    pts.append((-r * .16, 0))
    for i, (a, l) in enumerate(lobes):
        for da, f in ((-.36, .44), (-.24, .74), (0, 1), (.24, .74), (.36, .44)):
            pts.append((math.cos(a + da) * r * l * f, math.sin(a + da) * r * l * f))
        if i < 6:
            m = (a + lobes[i + 1][0]) / 2
            pts.append((math.cos(m) * r * .34, math.sin(m) * r * .34))

    def shade(x, y):
        dx, dy = x - cx, y - cy
        ang = np.arctan2(-dx * math.sin(an) + dy * math.cos(an), dx * math.cos(an) + dy * math.sin(an))
        vein = np.zeros_like(x)
        for a, _ in lobes:
            vein = np.maximum(vein, (np.abs(np.angle(np.exp(1j * (ang - a)))) * np.hypot(dx, dy) < .7) * .24)
        return lum + vein + .10 * np.sign(np.sin(ang * 3.7 + 1)) - .16 * np.clip(1 - np.hypot(dx, dy) / r, 0, 1)
    c.shape(rot(pts, an, cx, cy), shade)


def konoha():
    cells = []
    # 桜
    c = Cell(1)
    order = list(range(12))
    c.rng.shuffle(order)
    for n, i in enumerate(order):
        a, d = i * 2.4, 22 * math.sqrt((i + .5) / 12)
        petal5(c, 32 + math.cos(a) * d, 32 + math.sin(a) * d, c.rng.uniform(9.0, 11.5), c.rng.uniform(0, 6), .56 + .38 * n / 12)
    cells.append(c)
    # 青葉
    c = Cell(2)
    for i in range(24):
        a, d = i * 2.4, 21 * (1 - i / 26)
        oval(c, 32 + math.cos(a) * d, 32 + math.sin(a) * d, c.rng.uniform(16, 21), c.rng.uniform(8.5, 11), c.rng.uniform(0, 6.28), .20 + .46 * i / 24)
    cells.append(c)
    # 紅葉
    c = Cell(3)
    for i in range(11):
        a, d = i * 2.4 + .5, 20 * (1 - i / 12)
        maple(c, 32 + math.cos(a) * d, 32 + math.sin(a) * d, c.rng.uniform(12.5, 15.5), a + c.rng.uniform(-.6, .6), .30 + .42 * i / 11)
    cells.append(c)
    # ちぎれた葉
    c = Cell(4)
    maple(c, 19, 20, 17, .4, .62)
    maple(c, 45, 42, 18, 2.2, .50)
    oval(c, 46, 14, 20, 9, .9, .58)
    oval(c, 16, 50, 18, 8, -.5, .46)
    cells.append(c)
    # 合歓の羽: 軸の左右に小葉が対に並ぶ（1枚。u=軸の向き）
    c = Cell(5)
    c.shape([(0, 31), (64, 31.2), (64, 32.8), (0, 33)], lambda x, y: x * 0 + .34, 0)
    for i in range(12):
        x0 = 4 + i * 4.9
        L = 29 * math.sin(math.pi * (i + 1.4) / 14.2) ** .6
        for s in (-1, 1):
            c.shape([(x0, 32 + s), (x0 + 1.0, 32 + s * L * .4), (x0 + 3.4, 32 + s * L), (x0 + 4.6, 32 + s * L * .96), (x0 + 4.4, 32 + s * L * .4), (x0 + 3.2, 32 + s)], lambda x, y, s=s, i=i: .50 + (.12 if s < 0 else -.06) + .10 * (i % 2) + .18 * np.abs(y - 32) / 30, .14)
    cells.append(c)
    # 合歓の花: 紅の絹糸が刷毛のように開く。根元は白い
    c = Cell(6)
    for i in range(58):
        a = -math.pi / 2 + (i / 57 - .5) * 2.9 + c.rng.uniform(-.03, .03)
        L = c.rng.uniform(38, 50)
        x0, y0 = 32, 56
        x1, y1 = x0 + math.cos(a) * L * .72, y0 + math.sin(a) * L
        n = np.array([-(y1 - y0), x1 - x0]) / L
        w = .62
        c.shape([(x0 + n[0] * w, y0 + n[1] * w), (x1 + n[0] * w * .8, y1 + n[1] * w * .8), (x1 - n[0] * w * .8, y1 - n[1] * w * .8), (x0 - n[0] * w, y0 - n[1] * w)], lambda x, y: .95 - .75 * np.clip(np.hypot(x - 32, y - 56) / 46, 0, 1), 0)
        c.shape([(x1 - 1, y1 - 1), (x1 + 1, y1 - 1), (x1 + 1, y1 + 1), (x1 - 1, y1 + 1)], lambda x, y: x * 0 + .55, 0)
    cells.append(c)
    # 竹の葉
    c = Cell(7)
    for i in range(9):
        a = math.pi / 2 + (c.rng.uniform(-1.25, 1.25))
        L = c.rng.uniform(26, 38)
        cx, cy = 32 + c.rng.uniform(-14, 14), 14 + c.rng.uniform(-6, 12)
        oval(c, cx + math.cos(a) * L * .5, cy + math.sin(a) * L * .5, L, c.rng.uniform(5.0, 6.6), a, .28 + .05 * i, 1.0)
    cells.append(c)
    # 若葉
    c = Cell(8)
    for i in range(13):
        a, d = i * 2.4, 19 * (1 - i / 14)
        oval(c, 32 + math.cos(a) * d, 32 + math.sin(a) * d, c.rng.uniform(13, 18), c.rng.uniform(8, 10), a + c.rng.uniform(-.5, .5), .34 + .40 * i / 13)
    cells.append(c)
    out = [x.out() for x in cells]
    rows = [[np.concatenate([out[r * 4 + k][ch] for k in range(4)], 1) for ch in range(3)] for r in range(2)]
    v, e, a = (np.concatenate([rows[0][ch], rows[1][ch]], 0) for ch in range(3))
    return save('konoha', v, v * 0, e, a)


if __name__ == '__main__':
    a, b = juhi(), konoha()
    if len(sys.argv) > 1:
        W = Image.new('RGB', (1100, 1120), (120, 150, 180))
        t = Image.merge('RGB', [a.getchannel('R')] * 3)
        for i in range(2):
            for k in range(2):
                W.paste(t.resize((256, 256), 0), (i * 256, k * 256))
        g = Image.merge('RGBA', [b.getchannel('R')] * 3 + [b.getchannel('A')]).resize((1024, 512), 0)
        W.paste(g, (0, 560), g)
        W.save(sys.argv[1])
