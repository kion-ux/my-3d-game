#!/usr/bin/env python3
"""木遁の絵: 樹皮と葉。どちらも明暗だけを描き、色は季節の色階段（シェーダー mokuton_ki / mokuton_ha）が決める。

    python3 tools/fx/mokuton.py [確認用の一覧.png]

fx_mesh/mokuton/juhi    樹皮。縦に裂けた板が重なる。R=高さ
fx_mesh/mokuton/maku    樹獅子の幕に葺く青葉 8 種と、下地の葉陰。固有の色を持つ
fx_mesh/mokuton/take    竹の稈・筍の皮・切り口・笹の枝。固有の色を持つ
fx_mesh/mokuton/nemu    合歓の木肌・羽の葉・花の刷毛・花の糸。固有の色を持つ
fx_mesh/mokuton/sakura  枝垂れ桜の花の枝・房・花びら・木肌。固有の色を持つ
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


# ------------------------------------------------------------ 獅子の幕
def ramp3(t, c):
    """影・基調・明の三色を通る色"""
    c = np.array([[(v >> s & 255) / 255 for s in (16, 8, 0)] for v in c])
    return np.stack([np.interp(t, np.linspace(0, 1, len(c)), c[:, k]) for k in range(3)], -1)


def yaiba_ha(im, x0, y0, an, L, w, cols, rng):
    """笹の葉を1枚。根元が細くすぼまり、先は針のように尖る。中の筋で裏表に折れて見える"""
    d = ImageDraw.Draw(im)
    dx, dy = math.cos(an), math.sin(an)
    nx, ny = -dy, dx
    bend = rng.uniform(-.10, .16) * L
    P = []
    for i in range(9):
        t = i / 8
        q = w * (math.sin(math.pi * min(1, t * 1.25 + .06) ** .8) if t < .7 else (1 - t) / .3 * .92) * (1 if t > .04 else .3)
        P.append((x0 + dx * L * t, y0 + dy * L * t + bend * t * t, max(0, q)))
    up = [(x + nx * q, y + ny * q) for x, y, q in P]
    dn = [(x - nx * q, y - ny * q) for x, y, q in P]
    mid = [(x, y) for x, y, _ in P]
    a, b, c = cols
    d.polygon(up + mid[::-1], fill=a)
    d.polygon(mid + dn[::-1], fill=b)
    d.line(mid[:-1], fill=c, width=1)


def sasa(seed, kind):
    """笹の一枝 64×64。根元は下の中央"""
    n, S = 64, 4
    rng = np.random.default_rng(seed)
    im = Image.new('RGBA', (n * S, n * S), (60, 104, 36, 0))
    G = [((44, 88, 34), (74, 128, 42), (140, 176, 82)), ((62, 116, 38), (104, 160, 52), (186, 210, 112)), ((86, 142, 44), (142, 190, 66), (220, 232, 146)), ((34, 70, 34), (56, 104, 40), (112, 150, 74))]
    col = lambda k: tuple((*c, 255) for c in G[k])
    d = ImageDraw.Draw(im)
    tw = [(32, 63), (32.6, 48), (31, 34), (33, 20)] if kind < 2 else [(32, 63), (30, 50), (33, 37), (31, 27)]
    d.line([(x * S, y * S) for x, y in tw], fill=(112, 128, 52, 255), width=int(1.3 * S))
    # 枝の節ごとに、指をひらいた手のような四、五枚
    fans = {0: [(.30, 3), (.62, 4), (1, 5)], 1: [(.42, 4), (.80, 4), (1, 4)], 2: [(.2, 3), (.48, 4), (.74, 4), (1, 5)]}[kind]
    for f, (u, m) in enumerate(fans):
        k = u * (len(tw) - 1)
        i = min(len(tw) - 2, int(k))
        x, y = (tw[i][j] + (tw[i + 1][j] - tw[i][j]) * (k - i) for j in (0, 1))
        s = 1 if f % 2 else -1
        for j in range(m):
            q = (j / (m - 1) - .5) if u >= 1 else (j / (m - 1))
            an = -math.pi / 2 + (q * 2.5 if u >= 1 else s * (.55 + 1.5 * q)) + rng.uniform(-.1, .1)
            L = rng.uniform(19, 27) * (1 - .25 * abs(q)) * (.92 if kind == 2 else 1)
            yaiba_ha(im, x * S, y * S, an, L * S, rng.uniform(2.1, 2.9) * S, col([3, 0, 1, 2][(j + f + int(rng.integers(0, 2))) % 4]), rng)
    a = np.asarray(im.convert('RGBA')).astype(float) / 255
    al = a[..., 3:4]
    q = lambda z: z.reshape(n, S, n, S, -1).mean((1, 3))
    A = q(al)
    C = q(a[..., :3] * al) / np.maximum(A, 1e-4)
    C[A[..., 0] < .02] = (.24, .40, .16)
    return np.concatenate([C, (A > .42).astype(float)], -1)


def take():
    """竹。左上=稈(節から節まで、横は一回り) その右=筍の皮と切り口 残り=笹の枝が三つ"""
    n = 128
    out = np.zeros((n, n, 4))
    out[..., :3] = (.30, .46, .18)
    rng = np.random.default_rng(42)
    # 稈: 縦に細い繊維、節の下は白い粉、節は黒い輪
    y, x = np.mgrid[0:64, 0:32].astype(float)
    fib = np.repeat(rng.random((1, 32)), 64, 0) * .5 + np.repeat(np.repeat(rng.random((8, 32)), 8, 0), 1, 1) * .5
    v = .52 + .16 * (fib - .5) + .10 * np.sin(x / 32 * 2 * math.pi + 1) * .4
    v += np.where(rng.random((64, 32)) < .02, -.12, 0)
    g = ramp3(np.clip(v, 0, 1), (0x22461E, 0x5C8E34, 0xB0CC68))
    kona = np.clip(1 - np.abs(y - 6) / 7, 0, 1) * (.55 + .25 * fib)            # 節のすぐ下（絵では上端）の白い粉
    g += (np.array((205, 218, 186)) / 255 - g) * kona[..., None] * .8
    ki = np.clip((y - 40) / 40, 0, 1) * .5                                       # 根元側はやや黄ばむ
    g += (np.array((164, 168, 74)) / 255 - g) * ki[..., None]
    for yy, k in ((0, .42), (1, .70), (62, .74), (63, .34)):
        g[yy] *= k
    out[0:64, 0:32, :3], out[0:64, 0:32, 3] = g, 1
    # 筍の皮: 黒い斑の散った茶の皮が重なる
    y, x = np.mgrid[0:64, 0:16].astype(float)
    v = .5 + .35 * (((y + 4 * np.abs((x % 8) - 4)) % 16) / 16 - .5) + .12 * (rng.random((1, 16)) - .5)
    g = ramp3(np.clip(v, 0, 1), (0x3A241A, 0x865C36, 0xD6B070))
    g[rng.random((64, 16)) < .10] *= .45
    out[0:64, 32:48, :3], out[0:64, 32:48, 3] = g, 1
    # 切り口: 淡い身、外は青い皮、中は空
    y, x = np.mgrid[0:16, 0:16] - 7.5
    r = np.hypot(x, y) / 8
    g = ramp3(np.clip(.95 - .25 * np.abs(r - .72) * 3, 0, 1), (0x786E3C, 0xDED094, 0xFCF4CE))
    g[r < .46] = np.array((70, 62, 38)) / 255
    g[r > .92] = np.array((96, 140, 58)) / 255
    out[0:16, 48:64, :3], out[0:16, 48:64, 3] = g, 1
    out[0:64, 64:128], out[64:128, 64:128], out[64:128, 0:64] = sasa(5, 0), sasa(11, 1), sasa(23, 2)
    im = Image.fromarray((np.clip(out, 0, 1) * 255 + .5).astype(np.uint8), 'RGBA')
    im.save(os.path.join(ROOT, 'take.png'))
    return im


def suji(n, S, lines, lum=1.0):
    """細い糸の束を 1 ドットの線で描く。lines=[(点の並び, 根の色, 先の色, 先の粒の色)]"""
    out = np.zeros((n, n, 4))
    for pts, c0, c1, dot in lines:
        P = np.array(pts, float)
        L = np.concatenate([[0], np.cumsum(np.hypot(*np.diff(P, axis=0).T))])
        for d in np.arange(0, L[-1], .5):
            x, y, t = np.interp(d, L, P[:, 0]), np.interp(d, L, P[:, 1]), d / L[-1]
            if 0 <= int(y) < n and 0 <= int(x) < n:
                out[int(y), int(x)] = (*(np.array(c0) * (1 - t) + np.array(c1) * t) / 255 * lum, 1)
        x, y = P[-1]
        if 0 <= int(y) < n and 0 <= int(x) < n:
            out[int(y), int(x)] = (*np.array(dot) / 255, 1)
    return out


def nemu():
    """合歓。左上=木肌(横は一回り) 右上=羽の葉の一枝(左が付け根) 左下=上から見た花の刷毛 右下=横から見た花の刷毛 中ほど=こぼれた花の糸と蕾"""
    n = 128
    out = np.zeros((n, n, 4))
    out[:64, :, :3], out[64:, :, :3] = (.24, .42, .22), (.97, .66, .74)
    rng = np.random.default_rng(64)
    # 木肌: 灰みの薄い茶。横長の皮目が点々とある
    y, x = np.mgrid[0:64, 0:32].astype(float)
    v = .50 + .22 * (pick(lattice(rng, 8, 3, 64), x * 2, y) - .5) + .14 * (np.repeat(rng.random((1, 32)), 64, 0) - .5)
    for _ in range(34):
        cx, cy, w = rng.integers(0, 32), rng.integers(1, 63), rng.integers(1, 4)
        for k in range(-w, w + 1):
            v[cy, (cx + k) % 32] += .26
            v[cy + 1, (cx + k) % 32] -= .16
    g = ramp3(np.clip(v, 0, 1), (0x3A2E28, 0x84705C, 0xCDBB9C))
    out[:64, :32, :3], out[:64, :32, 3] = g, 1
    # 羽の葉: 細い軸の両側に、鎌の形の小葉が対に並ぶ
    im = np.zeros((24, 96, 4))
    im[..., :3] = (.24, .42, .22)
    PAL = [((38, 84, 52), (70, 128, 66), (142, 188, 96)), ((48, 100, 58), (92, 150, 74), (176, 212, 118))]
    for k in range(23):
        x0 = 3 + 4 * k
        L = 10.4 * math.sin(math.pi * min(1, (k + 2.2) / 25) ** .75) + 1
        for s in (1, -1):
            c = PAL[(k + (s > 0)) % 2]
            for q in range(int(L) + 1):
                yy = 12 + q if s > 0 else 11 - q
                xx = x0 + int(q * q * .022)
                w = 3 if q < L - 2 else 2 if q < L - .6 else 1
                for j in range(w):
                    if 0 <= yy < 24 and xx + j < 96:
                        im[yy, xx + j] = (*np.array(c[2] if j == 0 and s < 0 or j == 0 and q < 3 else c[1] if j < 2 else c[0]) / 255, 1)
    im[11:13, 0:94] = (*np.array((150, 156, 88)) / 255, 1)
    out[0:24, 32:128] = im
    # 花の刷毛: 根は乳白、先へ薄紅、先に金の粒
    WH, PK, RO, KIN = (255, 248, 240), (250, 150, 178), (232, 84, 132), (255, 236, 170)
    lines = []
    for i in range(46):
        a = math.radians(rng.uniform(-82, 82))
        L = min(rng.uniform(40, 54) * (1 - .10 * abs(a)), 30 / max(.2, abs(math.sin(a))))
        b = rng.uniform(-.16, .16)
        lines.append(([(32 + math.sin(a + b * t * t) * L * t, 60 - math.cos(a + b * t * t) * L * t) for t in np.linspace(.05, 1, 7)], WH, RO if i % 3 else PK, KIN))
    out[64:, 64:] = np.where(suji(64, 1, lines)[..., 3:] > 0, suji(64, 1, lines), out[64:, 64:])
    lines = []
    for i in range(54):
        a, b = i * 2.39996, rng.uniform(-.25, .25)
        L = rng.uniform(20, 30)
        lines.append(([(32 + math.cos(a + b * t) * L * t, 32 + math.sin(a + b * t) * L * t) for t in np.linspace(.04, 1, 6)], WH, RO if i % 3 else PK, KIN))
    q = suji(64, 1, lines)
    out[64:, :64] = np.where(q[..., 3:] > 0, q, out[64:, :64])
    # こぼれた糸 32×8 と、蕾 16×16
    q = np.zeros((8, 32, 4))
    q[..., :3] = (.97, .66, .74)
    for x in range(2, 30):
        yy = int(round(4 + 2.4 * math.sin(x * .16 + .4)))
        t = (x - 2) / 27
        q[yy, x] = (*(np.array(WH) * (1 - t) + np.array(RO) * t) / 255, 1)
    q[int(round(4 + 2.4 * math.sin(30 * .16 + .4))) - 1:, 29:31, 3] = q[int(round(4 + 2.4 * math.sin(30 * .16 + .4))) - 1:, 29:31, 3] * 0
    q[3:5, 29:31] = (*np.array(KIN) / 255, 1)
    out[32:40, 32:64] = q
    im = Image.fromarray((np.clip(out, 0, 1) * 255 + .5).astype(np.uint8), 'RGBA')
    im.save(os.path.join(ROOT, 'nemu.png'))
    return im


def ouka(out, cx, cy, r, an, lum, rng, squash=1.0):
    """五弁の桜を一輪。花びらの先は割れ、芯は紅、蕊は黄。lum=明るさ 0..1"""
    H, W = out.shape[:2]
    y, x = np.mgrid[0:H, 0:W].astype(float)
    dx, dy = x - cx, (y - cy) / squash
    d, a = np.hypot(dx, dy) / r, np.arctan2(dy, dx) - an
    k = (a / (2 * math.pi / 5)) % 1 - .5
    edge = (1 - .55 * np.abs(k * 2) ** 2.4) * np.where(np.abs(k) < .10, .84 + 1.6 * np.abs(k), 1)
    m = d < edge
    v = np.clip(lum + .30 * (d - .4) - .5 * np.abs(k) ** 1.5 + .10 * np.cos(np.round(a / (2 * math.pi / 5)) * 1.7) - .10 * dy / r, 0, 1)
    c = ramp3(v, (0xC4557E, 0xF08DAE, 0xFBC3D3, 0xFFEFF3))
    core = np.clip(1 - d / .42, 0, 1)[..., None]
    c = c * (1 - core * .8) + np.array((214, 60, 104)) / 255 * core * .8
    out[m] = np.concatenate([c, np.ones((H, W, 1))], -1)[m]
    if r > 3.4:
        for j in range(5):
            q = an + j * 2 * math.pi / 5 + .6
            X, Y = int(round(cx + math.cos(q) * r * .36)), int(round(cy + math.sin(q) * r * .36 * squash))
            if 0 <= X < W and 0 <= Y < H:
                out[Y, X] = (1, .90, .62, 1)


def sakura():
    """枝垂れ桜。左=花の連なる枝(縦に繰り返せる) 中上=花の房 右上=花びら一枚と花一輪 中下=桜の木肌"""
    n = 128
    out = np.zeros((n, n, 4))
    out[..., :3] = (.95, .62, .72)
    rng = np.random.default_rng(310)
    # 花の連なる枝 32×128。上下がつながるように、三つ重ねて描いて真ん中を取る
    t = np.zeros((384, 32, 4))
    t[..., :3] = (.95, .62, .72)
    for y in range(384):
        x = 16 + 1.6 * math.sin(y * 2 * math.pi / 64)
        t[y, int(x) - 1:int(x) + 1] = (.30, .19, .17, 1)
    F = [(rng.uniform(5.5, 26.5), rng.uniform(0, 128), rng.uniform(3.6, 5.4), rng.uniform(0, 6.28), rng.uniform(.30, .72), rng.uniform(.7, 1)) for _ in range(58)]
    F.sort(key=lambda f: f[4])
    for f in F:
        for k in range(3):
            y0 = f[1] + 128 * k
            a, b = max(0, int(y0 - 8)), min(384, int(y0 + 9))
            ouka(t[a:b], f[0], y0 - a, f[2], f[3], f[4], rng, f[5])
    out[:, :32] = t[128:256]
    # 花の房 64×64
    q = np.zeros((64, 64, 4))
    q[..., :3] = (.95, .62, .72)
    F = []
    for _ in range(74):
        a, r = rng.uniform(0, 6.28), 25 * math.sqrt(rng.random())
        F.append((32 + math.cos(a) * r, 32 + math.sin(a) * r * .86, rng.uniform(4.2, 6.6), rng.uniform(0, 6.28), np.clip(.62 - .012 * math.sin(a) * r * 1.2 + rng.uniform(-.16, .16), .12, .85), rng.uniform(.7, 1)))
    F.sort(key=lambda f: f[4])
    for f in F:
        ouka(q, f[0], f[1], f[2], f[3], f[4], rng, f[5])
    out[:64, 32:96] = q
    # 花びら 16×16、花 32×32
    y, x = np.mgrid[0:16, 0:16] - 7.5
    d = np.hypot(x / 5.6, (y + .4) / 7.2)
    m = (d < 1) & ~((np.abs(x) < 1.3) & (y < -5.0)) & (np.abs(x) < 1.4 + (7.4 - y) * .62)
    c = ramp3(np.clip(.78 - .06 * (y + 2) - .05 * np.abs(x), 0, 1), (0xD8668E, 0xF6A2BC, 0xFFD6E2, 0xFFF6F8))
    p = np.zeros((16, 16, 4))
    p[..., :3] = (.97, .70, .79)
    p[m] = np.concatenate([c, np.ones((16, 16, 1))], -1)[m]
    out[:16, 96:112] = p
    q = np.zeros((32, 32, 4))
    q[..., :3] = (.97, .70, .79)
    ouka(q, 15.5, 15.5, 14.5, -math.pi / 2, .66, rng)
    out[16:48, 96:128] = q
    # 木肌 32×64: 濃い茶に、横へ走る皮目
    y, x = np.mgrid[0:64, 0:32].astype(float)
    v = .42 + .26 * (pick(lattice(rng, 8, 4, 64), x * 2, y) - .5) + .10 * (np.repeat(rng.random((1, 32)), 64, 0) - .5)
    for _ in range(26):
        cx, cy, w = rng.integers(0, 32), rng.integers(1, 63), rng.integers(2, 7)
        for k in range(-w, w + 1):
            v[cy, (cx + k) % 32] += .30
            v[cy + 1, (cx + k) % 32] -= .18
    g = ramp3(np.clip(v, 0, 1), (0x1E1214, 0x553A36, 0xA68478))
    out[64:, 32:64, :3], out[64:, 32:64, 3] = g, 1
    im = Image.fromarray((np.clip(out, 0, 1) * 255 + .5).astype(np.uint8), 'RGBA')
    im.save(os.path.join(ROOT, 'sakura.png'))
    return im


def maku():
    """16×32 の葉が横に 8 枚（縦=付け根→先）。0-2 若葉 3-4 日に透けた葉 5 紅の差した新芽 6 影の葉 7 下地（葉陰。縦にくり返す）"""
    H, W = 32, 16
    sets = [(0x0C2614, 0x1F5A24, 0x3F8E30, 0x86C24A, 0xD2EC86)] * 3 + [(0x143418, 0x3E7E26, 0x7CB838, 0xBFE060, 0xF4FBB4)] * 2 + [(0x3A1410, 0x8A2E1C, 0xC8602C, 0xE8A850, 0xFCE89A), (0x081A10, 0x123A1C, 0x235A26, 0x3E7E30, 0x6EA444)]
    out = []
    y, x = np.mgrid[0:H, 0:W]
    v, u = (y + .5) / H, (x + .5) / W * 2 - 1
    for i, c in enumerate(sets):
        rng = np.random.default_rng(40 + i)
        bend = .10 * math.sin(i * 2.1) * np.sin(v * math.pi)
        q = u - bend
        w = np.interp(v, (0, .08, .30, .55, .80, 1), (.16, .50, .86, .80, .48, .04))
        w = w * (1 - .13 * ((v * 8 + i * .37) % 1))                 # のこぎりの縁
        r = np.where(np.abs(u) > .9, 9, np.abs(q) / np.maximum(w, .02))
        side = np.where(q < 0, .07, -.07)
        vein = ((v * 7.5 - np.abs(q) * 2.0) % 1)
        t = .40 + .20 * v + side - np.where(vein < .22, .15, 0) + np.where((vein >= .22) & (vein < .46), .09, 0)
        t += np.where(np.abs(q) < .11, .26, 0) - .20 * np.exp(-v / .10) - np.where(r > .82, .16, 0)
        t += (rng.random((H, W)) - .5) * .10
        t += np.where((rng.random((H // 4, W // 4)).repeat(4, 0).repeat(4, 1) > .86) & (r < .8), .10, 0)
        rgb = ramp3(np.clip(t, 0, 1), c)
        if i in (1, 4):      # 縁に差す黄
            m = (r > .68) & (v > .5)
            rgb[m] = rgb[m] * .5 + np.array([.90, .82, .34]) * .5
        out.append(np.concatenate([rgb, (r <= 1)[..., None].astype(float)], -1))
    rng = np.random.default_rng(77)
    base = np.zeros((H, W))
    for _ in range(26):      # 葉陰: 重なる暗い葉
        cx, cy, a, tn = rng.uniform(0, W), rng.uniform(0, H), rng.uniform(-.5, .5), rng.uniform(.12, .62)
        for ox in (-W, 0, W):
            for oy in (-H, 0, H):
                X, Y = x + .5 - cx - ox, y + .5 - cy - oy
                p, q = X * math.cos(a) - Y * math.sin(a), X * math.sin(a) + Y * math.cos(a)
                m = np.abs(p) < 3.4 * np.sqrt(np.clip(1 - (q / 7) ** 2, 0, 1))
                base[m] = (tn + np.where(np.abs(p) < .6, .14, 0) + q * .012)[m]
    out.append(np.concatenate([ramp3(base, (0x06140C, 0x0E2C16, 0x1C4820, 0x34702A)), np.ones((H, W, 1))], -1))
    g = np.concatenate(out, 1)
    return save('maku', *(g[..., k] for k in range(4)))


if __name__ == '__main__':
    a, b, m = juhi(), konoha(), maku()
    take(), nemu(), sakura()
    if len(sys.argv) > 1:
        W = Image.new('RGB', (1100, 1120), (120, 150, 180))
        t = Image.merge('RGB', [a.getchannel('R')] * 3)
        for i in range(2):
            for k in range(2):
                W.paste(t.resize((256, 256), 0), (i * 256, k * 256))
        g = Image.merge('RGBA', [b.getchannel('R')] * 3 + [b.getchannel('A')]).resize((1024, 512), 0)
        W.paste(g, (0, 560), g)
        W.save(sys.argv[1])
        W = Image.new('RGB', (1024, 256), (120, 150, 180))
        g = m.resize((1024, 256), 0)
        W.paste(g, (0, 0), g)
        W.save(sys.argv[1].replace('.png', '_maku.png'))
