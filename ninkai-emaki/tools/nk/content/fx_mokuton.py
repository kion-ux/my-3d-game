"""木遁の模型: 樹獅子（獅子頭・根の足）、木人（鉈彫りの木像）、木霊（切り株の子）、五重塔（一層の四分の一と心柱）。固有の色を持つので FxModel#plain で描く。

    tools/dev/heavy.sh python3 tools/nk/content/fx_mokuton.py [名前…] [--view 出力先] [--quick]
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk import paint as P
from nk import render as R
from nk.content.fx_beasts import Moves
from nk.fxkit import dome, loft, spiral, tuft
from nk.mathx import fbm, noise, norm, smoothstep
from nk.model import Model, V
from nk.paint import layer

HA = (0x0F2C18, 0x3C8232, 0xBEE070)       # 若葉
HA2 = (0x16361A, 0x5A9C34, 0xDCEE88)      # 日に透けた葉
SHU = (0x5A1012, 0xC22A1E, 0xF27A52)      # 朱漆
KURO = (0x0B0A0E, 0x211C22, 0x5C5058)     # 黒漆
KIN = (0x7A4A12, 0xD79E2E, 0xFFE89A)      # 金箔
KI = (0x3A2416, 0x80552F, 0xC79A62)       # 木地


# ---------------------------------------------------------------- 塗り
@layer
def urushi(c, r=SHU, tone=.46, seed=0, chip=.5, gloss=1.0):
    """木彫りに漆。鑿の面がうっすら出て、角と所々で漆が剥げて木地がのぞく"""
    c.base(r, tone)
    q = c.P * np.array([1, 1, 1])
    c.tone += (np.floor(noise(q * .34, 1, c.seed_mat + seed) * 5) / 5 - .4) * .22      # 鑿の面
    c.tone += .10 * (1 - c.V)
    hi = noise(np.stack([c.s * .25, c.t * .9, c.s * 0 + seed], -1), 1, c.seed_mat + 3)
    c.tone[hi > .74] += .16 * gloss
    n = fbm(q, .30, c.seed_mat + seed + 9, 3)
    m = n > .80 - .16 * chip
    if m.any():
        g = noise(np.stack([c.s * 1.8, c.t * .3, c.s * 0], -1), 1, c.seed_mat + 5)
        c.fill(KI, m, .42 + (g - .5) * .55)
        rim = (n > .77 - .16 * chip) & ~m
        c.tone[rim] -= .20
    c.edge = 1.1


@layer
def haku(c, tone=.52, seed=0):
    """金箔: 細かな箔の継ぎと、柔らかな照り"""
    c.base(KIN, tone)
    c.tone += .20 * (1 - c.V) + (noise(c.P * .7, 1, c.seed_mat + seed) - .5) * .34
    c.tone[noise(c.P * .45 + 7, 1, c.seed_mat + seed) > .80] -= .20
    c.edge = 1.2


@layer
def happa(c, r=HA, tone=.5, seed=0, saw=.10):
    """葉1枚。縦=付け根→先。葉脈と、のこぎりの縁"""
    x, t = c.U * 2 - 1, c.V
    c.base(r, tone)
    c.tone[:] = tone - .16 + .30 * t + .05 * np.sign(x)
    v = ((t * 7 - np.abs(x) * 1.6) % 1)
    c.tone[v < .20] -= .12
    c.tone[np.abs(x) < .10] += .24
    c.tone += (noise(np.stack([c.X * .8, c.Y * .8, c.X * 0 + seed], -1), 1, c.seed + seed) - .5) * .20
    c.a[np.abs(x) > 1 - saw * (1 + ((t * 9) % 1))] = 0
    c.edge, c.ao = 0, .5


@layer
def juhi(c, tone=.46, seed=0, moss=.4, axis='v'):
    """樹皮: 縦の深い溝と苔"""
    a, b = (c.V * c.hpx, c.U * c.wpx) if axis == 'v' else (c.U * c.wpx, c.V * c.hpx)
    c.base((0x20140E, 0x5C3F2A, 0xA47C54), tone)
    n = fbm(np.stack([b * .9, a * .16, a * 0 + seed], -1), 1, c.seed_mat + seed, 3)
    k = (n * 5) % 1
    c.tone += (np.abs(k - .5) - .25) * .9
    c.tone[k < .10] -= .18
    if moss:
        m = noise(np.stack([b * .4, a * .22, a * 0 + 5 + seed], -1), 1, c.seed_mat) > 1 - .42 * moss
        c.fill((0x1C3A16, 0x4F8232, 0xA6CC5A), m)
    c.edge = .6


@layer
def me_iri(c, look=(0, .05)):
    """金の目玉に、黒い瞳と赤い縁"""
    x, y = c.U * 2 - 1, c.V * 2 - 1
    r = np.hypot(x, y)
    c.base(KIN, .62)
    c.tone += .22 * (1 - c.V) - .2 * smoothstep(.6, 1, r)
    k = np.hypot(x - look[0], y - look[1])
    c.put(0x8E1210, (k > .40) & (k < .52))
    c.put(0x0A080A, k < .40)
    c.put(0xFFF6D8, np.hypot(x - look[0] + .14, y - look[1] + .16) < .11)
    c.glow_ok = True
    P.glow(0xFFD060, lambda c: (k >= .52) & (r < .9), .35).fns[0](c)


@layer
def nenrin(c, r=.9):
    """年輪"""
    x, y = c.U * 2 - 1, c.V * 2 - 1
    d = np.hypot(x * 1.05 + .08, y - .06) + (noise(np.stack([np.arctan2(y, x) * 1.2, x * 0, x * 0], -1), 1, c.seed) - .5) * .12
    c.base((0x5A3418, 0xC08A4C, 0xF2D090), .56)
    c.tone += np.where((d * 6.5) % 1 < .34, -.26, .04) - .25 * smoothstep(.8, 1, d)
    c.edge = .4


# ---------------------------------------------------------------- 樹獅子の頭
def jujishi():
    """原点=首の付け根。正面 -Z。幅およそ 40px、奥行き 42px"""
    m = Model('jutsu/jujishi', density=2, seed=11, max_size=1024)
    root = m.bone('root', None, (0, 0, 0))
    h = m.bone('head', 'root', (0, 0, 0))
    # ---- 上顎と額: 角の立った木彫り
    up = [(-37, 3.0, 9.0, 4.6, 4.0, .55), (-35.6, 3.4, 12.6, 6.6, 5.2, .55), (-29, 3.6, 14.2, 7.6, 5.6, .50), (-23.5, 3.8, 15.0, 9.0, 5.8, .45), (-20.5, 4.0, 17.0, 14.5, 6.0, .42), (-15, 4.0, 18.8, 19.0, 6.0, .40), (-7, 4.0, 19.0, 21.0, 6.0, .38), (1, 4.0, 17.0, 19.6, 6.0, .32), (7, 4.0, 11.0, 13.0, 5.0, .2)]
    skin = urushi(chip=.55)
    loft(h, up, skin, segs=20, density=2)
    # 鼻: 大きな団子鼻に黒い鼻の穴、金の縁
    for s in (1, -1):
        dome(h, (5.2 * s, 6.4, -35.6), (.30 * s, .30, -1), 5.8, 5.0, urushi(chip=.2, tone=.52), bulge=5.2, seg=6, density=3)
        dome(h, (5.6 * s, 4.2, -39.4), (.22 * s, -.25, -1), 2.3, 1.7, P.flat(KURO, .16), bulge=.5, seg=3, density=3)
        h.torus((5.6 * s, 4.2, -39.7), 2.5, .55, haku(), segs=10, ring=4, squash=.76, density=3)
    h.tube([(0, 9.6, -36.5), (0, 13.0, -30), (0, 14.4, -24), (0, 17.0, -20.5)], [2.4, 3.2, 3.0, 3.6], urushi(chip=.3, tone=.54), segs=7, n=7, density=2)     # 鼻筋
    for i, z in enumerate((-33.4, -30.6, -27.8)):      # 鼻の皺
        h.tube([(-9.5 + i, 7.6, z), (-5, 11.4 + .5 * i, z - .6), (0, 12.8 + .7 * i, z - .8), (5, 11.4 + .5 * i, z - .6), (9.5 - i, 7.6, z)], [.5, 1.0, 1.1, 1.0, .5], P.flat(KURO, .34), segs=5, n=10, density=2)
    # 唇: 黒漆の太い縁
    lip = lambda y, r: h.tube([(17.4, y + 1.0, -8), (17.0, y, -20), (14.6, y - .4, -31), (8.4, y - .2, -37.4), (0, y, -38.6), (-8.4, y - .2, -37.4), (-14.6, y - .4, -31), (-17.0, y, -20), (-17.4, y + 1.0, -8)], r, urushi(KURO, chip=.25, tone=.40), segs=6, n=30, density=2)
    lip(-2.6, 1.9)
    # 金の歯（上）
    ring = [(17.0, -8), (16.6, -20), (14.2, -31), (8.2, -36.6), (0, -37.8), (-8.2, -36.6), (-14.2, -31), (-16.6, -20), (-17.0, -8)]

    def along(pts, k):
        q = np.array(pts, float)
        l = np.r_[0, np.cumsum(np.linalg.norm(np.diff(q, axis=0), axis=1))]
        at = l[-1] * k
        p = np.array([np.interp(at, l, q[:, j]) for j in (0, 1)])
        e = np.array([np.interp(min(l[-1], at + .5), l, q[:, j]) - np.interp(max(0, at - .5), l, q[:, j]) for j in (0, 1)])
        return p, math.degrees(math.atan2(e[1], -e[0]))

    def teeth(b, n, y0, y1, inset, fang):
        for i in range(n):
            (x, z), a = along([(p[0] * inset, p[1] * inset - (1 - inset) * 8) for p in ring], (i + .5) / n)
            f = i in fang
            lo, hi = min(y0, y1), max(y0, y1)
            ext = (hi - lo) * (.75 if f else 0)
            if y1 < y0: lo -= ext
            else: hi += ext
            t = .62 if f else .90
            b.taper((x - 1.75, lo, z - 1.3), (x + 1.75, hi, z + 1.3), haku(tone=.60 if f else .54, seed=i), rot=(0, a, 0), density=3, **(dict(bottom=(t * .5 if f else t, t), top=(1, 1)) if y1 < y0 else dict(top=(t * .5 if f else t, t), bottom=(1, 1))))
    teeth(h, 24, -2.8, -7.4, .985, (8, 15))
    h.surface([[(-15, -3.0, -7), (15, -3.0, -7)], [(-15, -3.0, -20), (15, -3.0, -20)], [(-12.5, -3.0, -31), (12.5, -3.0, -31)], [(-5, -3.0, -36.4), (5, -3.0, -36.4)]], urushi((0x3A0708, 0x8E1614, 0xD0483A), chip=0, tone=.36), smooth=False)     # 上顎の内
    # 目: 金の大目玉。黒い縁取り
    for s in (1, -1):
        e = m.bone('me_r' if s > 0 else 'me_l', 'head', (9.4 * s, 14.6, -20.5))
        n = V(.36 * s, .10, -1)
        dome(e, V(9.4 * s, 14.6, -20.4), n, 6.0, 5.6, me_iri(look=(-.10 * s, .10)), bulge=4.6, seg=8, density=4)
        h.torus((9.4 * s, 14.6, -20.8), 6.4, 1.3, urushi(KURO, chip=.1), segs=16, ring=6, squash=.94, rot=(0, -20 * s, 0), pivot=(9.4 * s, 14.6, -20.8), density=2)
        h.torus((9.4 * s, 14.6, -20.2), 8.0, .7, haku(), segs=16, ring=5, squash=.94, rot=(0, -20 * s, 0), pivot=(9.4 * s, 14.6, -20.2), density=2)
        # 眉: 渦を巻く金の三筋
        for i, (dx, dy, ln) in enumerate(((2.5, 7.0, 9), (8.0, 7.6, 11), (13.2, 5.0, 9))):
            b0 = V((3.0 + dx * .62) * s, 19.6 + (1 - abs(i - 1)) * 1.2, -20.6 + i * 1.6)
            tip = b0 + V((2.2 + i * 2.6) * s, ln * .72, 1.5 + i * .8)
            h.tube([b0, b0 + V((3.0 + i) * s, 2.2, -2.8), tip + V(1.6 * s, -.6, -1.6), tip, tip + V(-1.9 * s, .3, -.3), tip + V(-1.5 * s, -1.6, -.5)], [2.5, 2.4, 1.7, 1.2, .8, .4], haku(tone=.54, seed=i), segs=6, n=13, density=2)
        # 頬: 渦の盛り上げ
        c = V(17.6 * s, 4.4, -18)
        sp = [(c[0] + .9 * s, p[1], p[2]) for p in spiral(tuple(c), 4.4, 1.7, 20, 'x')]
        h.tube(sp, [1.3] * 12 + [1.0, .8, .6], haku(tone=.50), segs=5, n=22, density=2)
        # 頬髭のように出る若枝
        for i in range(3):
            tuft(h, (17.2 * s, 2.5 + 3 * i, -13 + 2 * i), ((25 - i) * s, 3 + 6.5 * i, -14 + 5 * i), 4.6, happa(HA2 if i % 2 else HA, seed=i), normal=(0, .3, -1), curl=2, n=4, density=3)
        # 耳: 葉の形の漆の耳
        ear = m.bone('mimi_r' if s > 0 else 'mimi_l', 'head', (16.5 * s, 19, -5), dyn=dict(stiff=.40, damp=.76, grav=.02, drag=.55, limit=[34, 24, 34]))
        for mt, off in ((urushi(KURO, chip=.3), .55), (urushi(chip=.25, tone=.5), -.55)):
            ear.petal((16.0 * s, 18.4, -5 + off), (30 * s, 25.5, -3 + off), 11, mt, normal=(.18 * s, 0, 1 if off > 0 else -1), curl=1.4, cup=1.0, n=6, shape=[(0, .42), (.3, 1), (.65, .86), (1, .05)], density=2)
        # 鈴
        t = m.chain('suzu_' + ('r' if s > 0 else 'l'), 'head', [(18.6 * s, 10.5, -8), (19.4 * s, 4.5, -8), (19.6 * s, -1, -8)], 'tassel')
        t[0].tube([(18.6 * s, 10.5, -8), (19.4 * s, 4.5, -8)], [.55, .55], P.rope('shu'), segs=5, density=3)
        t[1].lathe([(.4, 1.6), (2.0, .9), (2.7, -.6), (2.3, -2.2), (.5, -3.0)], haku(tone=.6), center=(19.5 * s, 2.6, -8), segs=9, density=3)
        t[1].box((19.5 * s - 2.2, 1.9, -8.35), (19.5 * s + 2.2, 2.3, -7.65), P.flat(KURO, .2), density=3)
    # 額の木瘤: 年輪の宝珠。根が抱き、芽が一枝
    dome(h, (0, 20.8, -20.4), (0, .42, -1), 4.8, 4.8, nenrin(), bulge=2.6, seg=7, density=4)
    h.torus((0, 20.8, -20.6), 5.2, 1.2, juhi(moss=.9), segs=14, ring=5, rot=(22, 0, 0), pivot=(0, 20.8, -20.6), density=2)
    eda = m.bone('eda', 'head', (0, 25.5, -13), dyn=dict(stiff=.36, damp=.80, grav=0, drag=.5, limit=[30, 20, 30]))
    eda.tube([(0, 24, -12), (.6, 30, -13), (-.8, 35, -11.5), (1.0, 40, -9)], [1.7, 1.3, .9, .3], juhi(moss=.5), segs=6, n=8, density=2)
    for i, (a, b, w) in enumerate((((.4, 30, -13), (7.5, 34, -15.5), 4.6), ((-.4, 33, -12), (-8, 38, -13), 5.0), ((.2, 36, -11), (6.8, 42, -10), 4.4), ((1.0, 39.6, -9), (-1.8, 48, -7), 5.0))):
        tuft(eda, a, b, w, happa(HA2, seed=20 + i), normal=(0, .5, -1), curl=2.0, n=5, density=3)
    # ---- 下顎
    j = m.bone('jaw', 'head', (0, -1.0, -5))
    loft(j, [(-34.6, -7.0, 8.0, 1.6, 2.4, .5), (-32, -7.2, 11.6, 2.0, 4.0, .5), (-24, -7.4, 14.4, 2.2, 4.8, .45), (-14, -6.8, 15.6, 2.4, 5.0, .4), (-5, -5.4, 15.4, 2.6, 4.4, .35)], urushi(KURO, chip=.45, tone=.42), segs=16, density=2)
    j.tube([(16.0, -4.4, -8), (15.6, -5.4, -20), (13.2, -5.8, -30), (7.6, -5.6, -34.8), (0, -5.4, -35.8), (-7.6, -5.6, -34.8), (-13.2, -5.8, -30), (-15.6, -5.4, -20), (-16.0, -4.4, -8)], 1.5, urushi(chip=.2, tone=.52), segs=6, n=28, density=2)
    teeth(j, 22, -5.4, -1.6, .91, (6, 15))
    # 舌
    sh = m.bone('shita', 'jaw', (0, -4.6, -10))
    sh.surface([[(-6, -4.4, -10), (0, -5.0, -10), (6, -4.4, -10)], [(-6.4, -3.4, -18), (0, -4.4, -18), (6.4, -3.4, -18)], [(-5.6, -2.6, -26), (0, -3.8, -26.6), (5.6, -2.6, -26)], [(-2.6, -2.8, -31), (0, -3.6, -31.8), (2.6, -2.8, -31)]], P.flat((0x7A1420, 0xD84A50, 0xFFA898), .5), density=2)
    # 顎髭: 垂れる若葉
    for i in range(9):
        x = (i - 4) * 2.9
        b = m.bone(f'hige_{i}', 'jaw', (x, -10.5, -31 + abs(i - 4) * 1.6), dyn=dict(stiff=.20, damp=.82, grav=.25, drag=.7, limit=[50, 20, 40]))
        for q in range(2):
            tuft(b, (x + q, -9.6, -31 + abs(i - 4) * 1.6 + q * 1.5), (x * 1.25 + (q - .5) * 2, -22 - 3 * ((i * 5) % 3) - 2 * q, -32 + abs(i - 4) * 1.6 + 3 * q), 4.4, happa(HA2 if (i + q) % 3 == 0 else HA, seed=30 + i), normal=(0, 0, -1), curl=2.4, sway=.8, n=5, density=3)
    # ---- たてがみ: 青葉の房が二重に
    rows = ((0, 13, 0.0, 13, 17, 9.5, 8.0), (1, 12, .5, 20, 16, 10.5, 9.5))
    for r, n, off, z0, rad, ln, wd in rows:
        for i in range(n):
            a = math.radians(-128 + 256 * (i + off) / (n - 1 + off * 2))
            o = V(math.sin(a), math.cos(a), 0)
            base = V(0, 5.0, -8 + 8 * r) + o * V(19.0 - 1.5 * r, 20.0 - 2 * r, 0) * (1 if math.cos(a) > -.3 else .85)
            d1 = norm(o * (1.0 - .15 * r) + V(0, 0, .75 + .35 * r))
            p1, p2 = base + d1 * ln, base + d1 * ln * 2.1 + V(0, -1.6, 4)
            c = m.chain(f'tate{r}_{i}', 'head', [base, p1, p2], dyn=dict(stiff=.24, damp=.82, grav=.10, drag=.75, limit=[46, 34, 40]))
            nr = norm(o * .8 + V(0, 0, -.7))
            rg = np.random.default_rng(r * 40 + i)
            for q, (b, s0, s1) in enumerate(((c[0], base, p1), (c[1], p1, p2))):
                ax = s1 - s0
                sd = norm(np.cross(ax, nr))
                for w in range(3):
                    k = (w - 1)
                    st = s0 + ax * (.0 if q == 0 else -.12) + sd * k * 1.6 - nr * .5 * abs(k)
                    tuft(b, st, s0 + ax * (1.28 if k == 0 else 1.05) + sd * k * (4.2 + rg.uniform(-1, 1)) + nr * rg.uniform(.2, 2.0), wd * (1 if q == 0 else .84), happa(HA2 if (i + w + q) % 3 == 0 else HA, tone=.46 + .08 * q, seed=60 + i * 3 + w), normal=nr, curl=2.6, sway=1.0 * k, n=5, density=2)
    m.locator('mouth', 'head', (0, -4, -34))
    m.locator('nodo', 'head', (0, -3, -10))
    m.locator('hitai', 'head', (0, 21, -23))
    m.locator('me_r', 'head', (9.4, 14.6, -26))
    m.locator('me_l', 'head', (-9.4, 14.6, -26))
    return m


def jujishi_clips():
    P_ = 'jujishi/'
    # かちかち: 開いて、溜めて、噛む。hit=5
    k = Moves(P_ + 'kamu', 14, 'hold', (1, 2))
    k.k(0, head=(0, 0, 0), jaw=(-6, 0, 0), shita=(0, 0, 0))
    k.k(3.0, 'out_cubic', head=(20, 0, 0), jaw=(-46, 0, 0), shita=(14, 0, 0))
    k.k(4.0, 'linear', head=(22, 0, 0), jaw=(-49, 0, 0), shita=(16, 0, 0))
    k.k(5.0, 'in_cubic', head=(-9, 0, 0), jaw=(2, 0, 0), shita=(0, 0, 0))
    k.k(6.2, 'out_quad', head=(-5, 0, 0), jaw=(-7, 0, 0))
    k.k(7.4, 'in_quad', head=(-7, 0, 0), jaw=(1, 0, 0))
    k.k(14, head=(0, 0, 0), jaw=(-6, 0, 0))
    k.e([5, 'event:kamu'])
    # 走る間: 首を振り、顎が小さく鳴る
    r = Moves(P_ + 'mau', 16, 'loop', (3, 3))
    r.wave('head', (6, 0, 7), 1, 0, (3, 0, 0), harm=.25)
    r.wave('jaw', (5, 0, 0), 2, .1, (-9, 0, 0), harm=.4)
    r.wave('mimi_r', (0, 0, 12), 2, .2)
    r.wave('mimi_l', (0, 0, -12), 2, .3)
    # 起き上がる: 地を割って口を開け、術者の頭をそっと噛む(11)
    d = Moves(P_ + 'deru', 20, 'hold', (0, 3))
    d.k(0, head=(-26, 0, 0), jaw=(0, 0, 0), shita=(0, 0, 0))
    d.k(3.5, 'out_cubic', head=(30, 0, -14), jaw=(-30, 0, 0), shita=(8, 0, 0))
    d.k(7, head=(20, 0, 12), jaw=(-46, 0, 0), shita=(14, 0, 0))
    d.k(9, head=(14, 0, 2), jaw=(-48, 0, 0), shita=(16, 0, 0))
    d.k(11, 'in_quad', head=(0, 0, 0), jaw=(-13, 0, 0), shita=(2, 0, 0))
    d.k(13, 'out_quad', head=(3, 0, 0), jaw=(-26, 0, 0))
    d.k(20, head=(6, 0, 0), jaw=(-20, 0, 0))
    # 見得: 首を三段に振って(2,6,10)、ぴたり(14)。目玉が寄る
    e = Moves(P_ + 'mie', 40, 'hold', (3, 3))
    e.k(0, head=(0, 0, 0), jaw=(-6, 0, 0), me_r=(0, 0, 0), me_l=(0, 0, 0))
    e.k(4, 'out_cubic', head=(10, 24, -16), jaw=(-20, 0, 0))
    e.k(8, 'inout_cubic', head=(8, -26, 18), jaw=(-26, 0, 0))
    e.k(12, 'inout_cubic', head=(16, 14, -20), jaw=(-40, 0, 0), me_r=(0, 0, 0), me_l=(0, 0, 0))
    e.k(14, 'in_cubic', head=(-10, 0, 9), jaw=(3, 0, 0), me_r=(-10, 14, 0), me_l=(-10, -14, 0))
    e.k(15.5, 'out_quad', head=(-7, 0, 8), jaw=(-3, 0, 0))
    e.k(17, 'in_quad', head=(-8, 0, 8), jaw=(2, 0, 0))
    e.k(40, 'linear', head=(-6, 0, 7), jaw=(2, 0, 0), me_r=(-10, 14, 0), me_l=(-10, -14, 0))
    return [k, r, d, e]


# ---------------------------------------------------------------- 根の足
def jujishi_ashi():
    """根が撚り合わさった一本の足。原点=股、足先は y=-30。前(-Z)へ走る"""
    m = Model('jutsu/jujishi_ashi', density=2, seed=12, max_size=512)
    m.bone('root', None, (0, 0, 0))
    a = m.bone('momo', 'root', (0, 0, 0))
    b = m.bone('sune', 'momo', (0, -14, -1.5))
    f = m.bone('ashi', 'sune', (0, -26, 1.0))

    def twist(bone, p0, p1, r0, r1, n, seed, turns=.8, bulge=1.2):
        ax = V(p1) - V(p0)
        for i in range(n):
            pts, rad = [], []
            for q in range(8):
                t = q / 7
                w = 2 * math.pi * (i / n + turns * t)
                o = (r0 + (r1 - r0) * t) * (.62 + .1 * math.sin(3 * t + i))
                pts.append(V(p0) + ax * t + V(math.cos(w) * o, 0, math.sin(w) * o) + V(0, 0, -bulge * math.sin(math.pi * t)))
                rad.append((r0 + (r1 - r0) * t) * (.62 - .10 * (i % 2)))
            bone.tube(pts, rad, juhi(seed=seed + i, moss=.35, axis='u'), segs=6, n=9, density=2)
    twist(a, (0, 2, 0), (0, -15, -1.5), 3.6, 2.6, 4, 0)
    twist(b, (0, -13, -1.5), (0, -27, 1.0), 2.6, 1.7, 3, 7, -.7, -.8)
    for i, w in enumerate((-46, -14, 18, 50, 180)):
        r = math.radians(w)
        o = V(math.sin(r), 0, -math.cos(r))
        k = 1 if i < 4 else .7
        f.tube([V(0, -25.6, 1), V(0, -27.6, 1) + o * 2.6 * k, V(0, -29.2, 1) + o * 6.0 * k, V(0, -30.4, 1) + o * 9.4 * k], [1.7, 1.5, 1.0, .25], juhi(seed=20 + i, moss=.2, axis='u'), segs=5, n=7, density=2)
    for i in range(3):
        tuft(a, (1.8 * (i - 1), -4 - 2 * i, -3), (5.0 * (i - 1), -1 - 4 * i, -8.5), 3.6, happa(HA2 if i == 1 else HA, seed=90 + i), normal=(0, 1, -.4), curl=1.6, n=4, density=3)
    m.locator('tsume', 'ashi', (0, -30, -4))
    return m


def ashi_clips():
    c = Moves('jujishi_ashi/hashiru', 10, 'loop', (2, 2))
    c.cyc('momo', [(0, 46, 0, 0), (.22, 28, 0, 0), (.45, -26, 0, 0), (.62, -34, 0, 0), (.85, 30, 0, 0)])
    c.cyc('sune', [(0, -14, 0, 0), (.22, -22, 0, 0), (.45, -10, 0, 0), (.62, -62, 0, 0), (.85, -78, 0, 0)])
    c.cyc('ashi', [(0, -16, 0, 0), (.22, 0, 0, 0), (.45, 30, 0, 0), (.62, 38, 0, 0), (.85, 6, 0, 0)])
    t = Moves('jujishi_ashi/tatsu', 40, 'loop', (4, 4))
    t.wave('momo', (2, 0, 0), 1, 0, (10, 0, 0))
    t.wave('sune', (3, 0, 0), 1, .1, (-20, 0, 0))
    t.wave('ashi', (2, 0, 0), 1, .1, (10, 0, 0))
    return [c, t]


# ---------------------------------------------------------------- 木人: 鉈で割り出した木像
SHIRA = (0x4C2E18, 0xAE7A48, 0xEFCF98)     # 割りたての木肌


@layer
def nata(c, tone=.52, seed=0, ware=.5, r=SHIRA):
    """鉈の割り肌: 木目に沿った細い筋、面ごとの明るさ、深い干割れ"""
    c.base(r, tone)
    x, y, z = c.P[..., 0], c.P[..., 1], c.P[..., 2]
    q = np.stack([x * .9 + z * .5, y * .07, z * .9 - x * .3 + seed], -1)
    n = fbm(q, .55, c.seed_mat + seed, 3)
    k = (n * 9) % 1
    c.tone += (np.abs(k - .5) - .25) * .30
    c.tone[k < .09] -= .12
    # 鉈の刃の跡: 斜めに走る浅い段
    e = (y * .16 + (x + z) * .05 + noise(c.P * .08, 1, c.seed_mat + seed) * 1.6) % 1
    c.tone[e < .10] += .13
    c.tone[(e > .10) & (e < .18)] -= .12
    if ware:
        u = (x * .075 + z * .075 + .55 * noise(np.stack([x * 0 + seed, y * .11, z * 0], -1), 1, c.seed_mat + seed + 4)) % 1
        on = noise(np.stack([x * .10, y * .05, z * .10 + seed], -1), 1, c.seed_mat + seed + 6) > .52
        c.fill((0x1E1009, 0x3A2212, 0x5A3820), on & (np.abs(u - .5) < .034 * ware), .4)
    c.edge = 1.5


@layer
def koguchi(c, center=(0, 0), axes=(0, 2), rad=20.0, seed=0, kawa=.10):
    """小口: 切り口の年輪。縁に樹皮が残る"""
    x, y = c.P[..., axes[0]] - center[0], c.P[..., axes[1]] - center[1]
    a = np.arctan2(y, x)
    d = np.hypot(x * 1.04, y) / rad + (noise(np.stack([np.cos(a) * 1.3, np.sin(a) * 1.3, x * 0 + seed], -1), 1, c.seed_mat) - .5) * .10
    c.base(SHIRA, .66)
    c.tone += np.where((d * 6.2) % 1 < .30, -.24, .05) - .10 * smoothstep(.6, 1, d)
    ray = noise(np.stack([a * 5, d * .2, x * 0 + 3], -1), 1, c.seed_mat + seed)
    c.fill((0x2A170C, 0x4A2C18, 0x6A4628), (ray > .84) & (d > .15) & (d < .9), .35)      # 放射の割れ
    if kawa:
        c.fill((0x20140E, 0x4C3422, 0x86623E), d > 1 - kawa, .42)
    c.edge = .8


@layer
def mokuzou_kao(c):
    """浅く彫った顔。弓なりに伏せた目、三角の鼻の影、口もとの笑み"""
    x, y = c.P[..., 0], c.P[..., 1]
    ax = np.abs(x)
    dark = (0x140A06, 0x2C180E, 0x5E3A20)
    f = c.P[..., 2] < -2
    c.tone[f & (y < 70.4)] += .05                        # 帽子の陰でも顔が沈まないように
    eye = 65.4 - .10 * (ax - 4.7) ** 2                  # 笑った目は、上へふくらむ弧
    c.fill(dark, f & (ax > 1.8) & (ax < 7.6) & (np.abs(y - eye) < .80), .22)
    c.tone[f & (ax > 1.6) & (ax < 7.9) & (y - eye > .80) & (y - eye < 1.8)] += .22
    c.tone[f & (ax > 1.4) & (ax < 8.0) & (np.abs(y - eye - 3.5) < .60)] -= .26         # 眉の段
    lip = 57.9 + .070 * ax ** 2
    c.fill(dark, f & (ax < 5.0) & (np.abs(y - lip) < .72), .26)
    c.tone[f & (ax < 3.0) & (y < lip - .9) & (y > lip - 2.0)] += .16
    c.tone[f & (np.abs(ax - 6.2 + (y - 58) * .25) < .5) & (y > 57) & (y < 61.5)] -= .16   # 頬の線


@layer
def akarui(c, ao=.12):
    """隙間の陰りを弱める"""
    c.ao = ao


def kezuri(b, rows, mat, segs=8, seed=0, jit=.06, turn=0.0, caps=(None, None), density=None, name='kezuri'):
    """鉈で面取りした塊。rows=[(高さ, 幅の半分, 奥行の半分, x, z)] を上から下へ。頂点を少しずつ乱し、面を平らに残す"""
    r = np.random.default_rng(seed)
    ja = r.uniform(-1, 1, (len(rows), segs)) * jit
    g = []
    for i, (y, w, d, cx, cz) in enumerate(rows):
        row = []
        for q in range(segs + 1):
            a = 2 * math.pi * (q + turn) / segs
            k = 1 + ja[i, q % segs]
            # 角丸の四角へ寄せる
            m = max(abs(math.cos(a)), abs(math.sin(a)))
            k *= 1 + .16 * (1 / m - 1)
            row.append(V(cx + math.cos(a) * w * k, y + r.uniform(-1, 1) * .0, cz - math.sin(a) * d * k))
        g.append(row)
    b.surface(np.array(g), mat + akarui(.22), two_sided=False, smooth=False, density=density, name=name)
    for cap, row, flip in ((caps[0], g[0], False), (caps[1], g[-1], True)):
        if cap is None:
            continue
        c = np.mean(np.array(row[:-1]), axis=0)
        ring = np.array(row)
        inner = np.array([c + (p - c) * .02 for p in ring])
        b.surface(np.array([ring, inner]) if flip else np.array([inner, ring]), cap, two_sided=False, smooth=False, density=density, name=name + '_cap')
    return g


MARUTA_R, MARUTA_H = 27.0, 86.0


def mokuzou():
    """背丈 77px（描く時に半分にする=2.4ブロック）。原点=足もと、正面 -Z。kawa_1〜3 は彫り出す前の丸太の殻、soto_1〜4 は削れて落ちる厚み"""
    m = Model('jutsu/mokuzou', density=1.4, seed=71, max_size=1024)
    root = m.bone('root', None, (0, 0, 0))
    hips = m.bone('hips', 'root', (0, 15, 0))
    # 足: 短い切り株ふたつ
    for s, q in ((1, 'r'), (-1, 'l')):
        g = m.bone('leg_' + q, 'hips', (7.4 * s, 16, 0))
        kezuri(g, [(19, 6.6, 7.6, 7.4 * s, .4), (10, 6.0, 7.0, 7.6 * s, 0), (3.6, 6.6, 7.6, 7.8 * s, -.4)], nata(.46, 3 + s), segs=7, seed=5 + s)
        g.taper((7.8 * s - 7.2, 0, -13.5), (7.8 * s + 7.2, 5.4, 7.6), {'*': nata(.50, 8 + s), 'n': koguchi((7.8 * s, 2.4), (0, 1), 7.6, 4, 0)}, top=(.80, .80), shift=(0, .8))
        for i in (-1, 0, 1):
            g.taper((7.8 * s + 4.2 * i - 1.9, 0, -15.6), (7.8 * s + 4.2 * i + 1.9, 3.6, -11), nata(.58, 12 + i, 0), top=(.7, .6))
    # 腰: 衣の裾を大きな面で割ってある
    kezuri(hips, [(36, 13.4, 10.6, 0, 0), (27, 15.0, 11.8, 0, -.2), (18, 16.6, 13.0, 0, -.6), (12.6, 15.4, 11.8, 0, -.4)], nata(.50, 21), segs=9, seed=22, caps=(None, P.flat(SHIRA, .18)))
    for i, (x, t) in enumerate(((-9.5, .16), (-3.4, .05), (3.6, -.05), (9.8, -.16))):       # 裾の襞
        hips.taper((x - 2.4, 13.4, -15.0 + abs(x) * .22), (x + 2.4, 33, -9.4 + abs(x) * .18), nata(.60 - .05 * (i % 2), 26 + i), top=(.35, .5), shift=(-x * .22, 1.2), rot=(0, 0, 0))
    hips.torus((0, 35.0, 0), 13.4, 1.7, nata(.40, 29, 0), segs=9, ring=4, axis='y', squash=1)
    # 胴
    t = m.bone('torso', 'hips', (0, 34, 0))
    kezuri(t, [(57.5, 7.8, 7.0, 0, .4), (55, 16.4, 9.4, 0, .6), (49, 18.0, 11.4, 0, .2), (41, 15.4, 11.4, 0, -.4), (34, 13.0, 10.4, 0, 0)], nata(.55, 31), segs=9, seed=33, caps=(nata(.6, 30, 0), None))
    # 衿: 斜めに打ち割った厚い板を、胸で合わせる
    for i, s in enumerate((1, -1)):
        for j in range(3):
            y = 50.6 - 5.0 * j
            t.taper((-8.8, y - 2.0, -13.4 + .4 * j - .7 * i), (8.8, y + 2.0, -8.0), nata(.64 - .06 * j, 40 + 3 * j + i), top=(1, .5), rot=(0, 0, 30 * s), pivot=(0, y, -10)) if j < 2 or i == 0 else None
    # 背中には樹皮が帯に残る
    g = []
    for y, w in ((56, 8), (50, 11.5), (42, 12.5), (35, 11.0), (27, 12.5), (17, 11.5)):
        g.append([V(-w, y, 9.6), V(-w * .5, y, 12.6), V(0, y, 13.6), V(w * .5, y, 12.6), V(w, y, 9.6)])
    t.surface(np.array(g[:4]), juhi(.44, 50, .5) + akarui(.3), smooth=False, two_sided=True, name='senaka')
    hips.surface(np.array(g[3:]), juhi(.44, 51, .5) + akarui(.3), smooth=False, two_sided=True, name='senaka')
    # 頭: 丸太のてっぺんが帽子のように残る
    h = m.bone('head', 'torso', (0, 56, 0))
    kezuri(h, [(72, 9.6, 9.4, 0, 0), (66, 10.2, 9.9, 0, 0), (60, 9.6, 9.4, 0, -.3), (54.6, 6.0, 6.4, 0, -.8)], nata(.62, 61, .25) + mokuzou_kao(), segs=10, seed=63, jit=.03, turn=.5, caps=(None, P.flat(SHIRA, .24)), density=2.4)
    h.taper((-1.8, 60.4, -12.2), (1.8, 66.4, -8.6), nata(.70, 65, 0), top=(.34, .30), shift=(0, 1.6), density=2.4)
    kezuri(h, [(78.2, 11.4, 11.2, 0, 0), (74.5, 12.0, 11.8, 0, 0), (70.6, 11.6, 11.4, 0, 0)], juhi(.46, 66, .55), segs=11, seed=67, jit=.05, caps=(koguchi((0, 0), (0, 2), 11.8, 5, .08), P.flat(SHIRA, .22)))
    for s in (1, -1):
        h.taper((9.4 * s - 1.2, 56.8, -1.6), (9.4 * s + 1.4, 67.4, 2.8), nata(.56, 68 + s, 0), top=(.7, 1.1))
    h.tube([(8.2, 77.6, 5.0), (10.4, 81.6, 6.2), (10.2, 84.6, 7.8)], [1.9, 1.5, 1.1], juhi(.5, 69, .2, 'u'), segs=5, n=5)          # 払い残した枝
    tuft(h, (10.2, 84.0, 7.6), (15.0, 87.4, 5.0), 3.6, happa(HA2, seed=70), normal=(0, 1, -.2), curl=1.0, n=4, density=3)
    # 頭に出る双葉。倒れた時だけ見せる
    f = m.bone('futaba', 'head', (0, 78, 0))
    f.tube([(0, 77.6, 0), (.6, 82, -.4), (0, 86.4, 0)], [1.0, .9, .7], happa(HA, .62, 72, 0), segs=5, n=6)
    for s in (1, -1):
        tuft(f, (.2 * s, 86.0, 0), (10.6 * s, 91.4, -2.4), 7.6, happa(HA2, .60, 73 + s, .02), normal=(0, 1, -.35), curl=2.4, n=6, density=3)
    # 腕: 節のある丸太。拳の面は年輪
    for s, q in ((1, 'r'), (-1, 'l')):
        a = m.bone('arm_' + q, 'torso', (17.0 * s, 52, 0))
        x = 20.4 * s
        kezuri(a, [(56.5, 4.6, 5.4, x - 1.2 * s, 0), (52, 6.4, 6.8, x, 0), (45, 5.8, 6.2, x + .4 * s, 0), (38.5, 5.2, 5.6, x + .4 * s, 0)], nata(.50, 80 + s), segs=7, seed=82 + s, caps=(nata(.6, 84, 0), P.flat(SHIRA, .2)))
        a.tube([(x + 5.4 * s, 47, 1), (x + 8.4 * s, 48.6, 1.6)], [1.9, 1.5], juhi(.5, 86, .1, 'u'), segs=6, n=3)       # 枝の付け根
        e = m.bone('forearm_' + q, 'arm_' + q, (x + .4 * s, 39, 0))
        kezuri(e, [(40.5, 5.0, 5.4, x + .4 * s, 0), (33, 6.2, 6.6, x + .4 * s, -.2), (28, 6.8, 7.4, x + .4 * s, -.4)], juhi(.48, 88 + s, .45), segs=8, seed=89 + s, jit=.05)
        kezuri(e, [(28.6, 7.4, 8.0, x + .4 * s, -.4), (20.6, 8.0, 8.4, x + .4 * s, -.4), (17.6, 7.2, 7.6, x + .4 * s, -.4)], nata(.58, 91 + s), segs=8, seed=92 + s, jit=.05, caps=(nata(.5, 90, 0), koguchi((x + .4 * s, -.4), (0, 2), 8.2, 6 + s, .06)))
        for i in range(3):      # 握った指は、面に入れた段だけ
            e.taper((x - 6.6, 18.4 + 3.2 * i, -10.6), (x + 7.0, 21.0 + 3.2 * i, -7.6), nata(.64 - .05 * i, 95 + i, 0), top=(.94, .7))
        m.locator('kobushi_' + q, 'forearm_' + q, (x + .4 * s, 17, -.4))
    # 削れて落ちる厚み: 右肩・左肩・胸・背
    for n, parent, c, size, r in (('soto_1', 'torso', (15.5, 56.0, .6), (15, 8, 17), (0, 6, -17)), ('soto_2', 'torso', (-15.5, 56.0, .6), (15, 8, 17), (0, -6, 17)), ('soto_3', 'torso', (0, 43.5, 13.6), (23, 21, 6), (-3, 0, 0)), ('soto_4', 'hips', (0, 25, 13.0), (24, 17, 7), (4, 0, 0))):
        b = m.bone(n, parent, c)
        o, z = V(c), V(size) / 2
        b.taper(o - z, o + z, {'*': nata(.56, 100 + len(n)), 'u': juhi(.46, 101, .5, 'u'), 's': juhi(.46, 102, .5)}, top=(.82, .80), bottom=(.96, .96), rot=r)
    # 彫り出す前の丸太。三つの殻
    R0, H = MARUTA_R, MARUTA_H
    for n, a0, a1, piv in (('kawa_1', -96, 42, (R0 - 2, 0, 0)), ('kawa_2', 138, 264, (-R0 + 2, 0, 0)), ('kawa_3', 42, 138, (0, 0, -R0 + 2))):
        b = m.bone(n, 'root', piv)
        N = max(4, int((a1 - a0) / 15))
        an = [math.radians(a0 + (a1 - a0) * i / N) for i in range(N + 1)]
        rr = lambda a, y: R0 * (1 + .035 * math.sin(3 * a + 1) + .03 * math.sin(5 * a + y * .05) + .10 * max(0, 1 - y / 12))
        P0 = lambda a, y, k: V(math.cos(a) * k, y, -math.sin(a) * k)
        ys = [H, 64, 42, 20, 0]
        b.surface(np.array([[P0(a, y, rr(a, y)) for a in an] for y in ys]), juhi(.46, 110, .55) + akarui(0), two_sided=False, smooth=True, density=1, occlude=False, name='kawa')
        b.surface(np.array([[P0(a, y, rr(a, y) - 4.6) for a in an[::-1]] for y in ys]), nata(.62, 112) + akarui(.3), two_sided=False, smooth=False, density=.8, occlude=False, name='uchi')
        b.surface(np.array([[P0(a, H, .3) for a in an], [P0(a, H, rr(a, H)) for a in an]]), koguchi((0, 0), (0, 2), R0, 8, .10) + akarui(), two_sided=True, smooth=False, density=1, occlude=False, name='koguchi')
        for a, flip in ((an[0], True), (an[-1], False)):
            e = [[P0(a, y, rr(a, y)), P0(a, y, rr(a, y) - 4.6)] for y in ys]
            b.surface(np.array([r[::-1] for r in e] if flip else e), nata(.66, 114), two_sided=True, smooth=False, density=.8, occlude=False, name='wareme')
    m['kawa_1'].tube([(R0 - 1, 52, 4), (R0 + 6, 55, 5), (R0 + 10, 60, 5)], [3.0, 2.4, 1.8], juhi(.5, 116, .2, 'u'), segs=6, n=4)
    return m


def mokuzou_clips():
    out = []
    Z = (0, 0, 0)

    def mv(name, n, loop='once', fade=(2, 6)):
        c = Moves('mokuzou/' + name, n, loop, fade)
        out.append(c)
        return c
    A, F = (6, 0, 9), (22, 0, 0)       # 立ち姿の腕
    REST = lambda c, t, e='inout_sine': c.k(t, e, torso=Z, head=Z, hips=Z, hips_pos=Z, root_pos=Z).s(t, e, arm=A, forearm=F, leg=Z)
    # 丸太が立ち(0-9)、三打ちで割れ(13・19・25)、胸を張って起きる
    c = mv('okiru', 52, 'once', (0, 6))
    c.k(0, root_pos=(0, -92, 0), root=Z, torso=Z, head=(-12, 0, 0), hips=Z, hips_pos=Z).k(7, 'out_cubic', root_pos=(0, 4, 0)).k(9, 'in_quad', root_pos=Z).k(13, root=Z, root_pos=Z)
    c.s(0, arm=(0, 0, -15), arm_pos=(-6.4, 0, 0), forearm=Z, leg=Z).s(26, arm=(0, 0, -15), arm_pos=(-6.4, 0, 0), forearm=Z).s(31, 'inout_sine', arm_pos=Z)
    for t, r in ((13, (0, 0, 2.6)), (19, (0, 0, -2.6)), (25, (2.4, 0, 0))):
        c.k(t, root=Z).k(t + 1.2, 'out_quad', root=r).k(t + 3, 'inout_sine', root=tuple(-.4 * q for q in r)).k(t + 5, 'inout_sine', root=Z)
    for n, t, r, p in (('kawa_1', 13, (0, 0, -1), (1, 0, 0)), ('kawa_2', 19, (0, 0, 1), (-1, 0, 0)), ('kawa_3', 25, (-1, 0, 0), (0, 0, -1))):
        q = lambda a: tuple(a * v for v in r)
        o = lambda k, y: tuple(k * a + b for a, b in zip(p, (0, y, 0)))
        c.k(0, **{n: Z, n + '_pos': Z, n + '_scl': (1, 1, 1)}).k(t, **{n: Z, n + '_pos': Z}).k(t + 1.2, 'out_quad', **{n: q(9), n + '_pos': o(5, 0)}).k(t + 8, 'in_quad', **{n: q(86), n + '_pos': o(9, 3)})
        c.k(t + 10, 'out_quad', **{n: q(80), n + '_pos': o(10, 4)}).k(t + 12, 'in_quad', **{n: q(87), n + '_pos': o(10, 3)}).k(t + 17, **{n: q(87), n + '_pos': o(10, 3), n + '_scl': (1, 1, 1)}).k(t + 24, 'in_quad', **{n + '_pos': o(10, -8), n + '_scl': (.9, .8, .9)})
    c.k(26, torso=Z, head=(-12, 0, 0), hips_pos=(0, 0, 0)).k(30, 'inout_sine', torso=(-12, 0, 0), head=(-16, 0, 0), hips_pos=(0, -5, 0)).k(35, 'out_back', torso=(12, 0, 0), head=(8, 0, 0), hips_pos=(0, 1, 0)).s(30, 'inout_sine', arm=(30, 0, 2), forearm=(110, -20, 0)).s(35, 'out_back', arm=(-14, 0, 58), forearm=(24, 0, 0))
    c.k(39, torso=(8, 0, 0), head=(2, 0, 0)).s(39, arm=(-10, 0, 50), forearm=(26, 0, 0)).k(43, 'in_quad', torso=(-4, 0, 0), head=(-4, 0, 0)).s(43, 'in_quad', arm=(52, -26, 6), forearm=(74, 0, 0)).s(45, arm=(50, -22, 8), forearm=(76, 0, 0))
    REST(c, 52)
    # 立ち姿: 木が鳴るほどゆっくり
    c = mv('idle', 90, 'loop', (6, 6))
    c.wave('torso', (1.2, 1.6, 0), 1).wave('head', (1.0, 3.5, 2.0), 1, .2).wave('arm_r', (2, 0, 1.4), 1, .1, A).wave('arm_l', (2, 0, -1.4), 1, .1, (A[0], 0, -A[2])).wave('forearm_r', (3, 0, 0), 1, .2, F).wave('forearm_l', (3, 0, 0), 1, .2, F)
    # 歩み: 膝がないので、体ごと左右へ
    c = mv('walk', 26, 'loop', (4, 4))
    c.cyc('leg_r', [(0, 27, 0, 0), (.25, 4, 0, 0), (.5, -25, 0, 0), (.75, 10, 0, 5)]).cyc('leg_l', [(0, 27, 0, 0), (.25, 4, 0, 0), (.5, -25, 0, 0), (.75, 10, 0, -5)], .5)
    c.cyc('hips', [(0, -5, -7, 0), (.22, -4, 0, -8), (.5, -5, 7, 0), (.72, -4, 0, 8)]).cyc('hips_pos', [(0, 0, -2.4, 0), (.08, 0, -3.0, 0), (.25, 1.6, 0, 0), (.5, 0, -2.4, 0), (.58, 0, -3.0, 0), (.75, -1.6, 0, 0)])
    c.cyc('torso', [(0, -5, 11, 0), (.25, -3, 0, 5), (.5, -5, -11, 0), (.75, -3, 0, -5)]).cyc('head', [(0, 6, -5, 0), (.25, 4, 0, 4), (.5, 6, 5, 0), (.75, 4, 0, -4)])
    c.cyc('arm_r', [(0, -26, 0, 10), (.5, 30, 0, 10)], .04).cyc('arm_l', [(0, 30, 0, -10), (.5, -26, 0, -10)], .04).cyc('forearm_r', [(0, 18, 0, 0), (.5, 46, 0, 0)], .08).cyc('forearm_l', [(0, 46, 0, 0), (.5, 18, 0, 0)], .08)
    # 年輪の拳: 当たり 8
    for s, n in ((1, 'naguru'), (-1, 'naguru_l')):
        c = mv(n, 24)
        R_, L_ = ('_r', '_l') if s > 0 else ('_l', '_r')
        g = lambda t, e, to, hd, hp, hpos, a1, f1, a2, f2, l1, l2: c.k(t, e, torso=(to[0], to[1] * s, to[2] * s), head=(hd[0], hd[1] * s, hd[2] * s), hips=(hp[0], hp[1] * s, hp[2] * s), hips_pos=(hpos[0] * s, hpos[1], hpos[2]), **{
            'arm' + R_: (a1[0], a1[1] * s, a1[2] * s), 'forearm' + R_: (f1, 0, 0), 'arm' + L_: (a2[0], -a2[1] * s, -a2[2] * s), 'forearm' + L_: (f2, 0, 0), 'leg' + R_: l1, 'leg' + L_: l2})
        g(0, 'smooth', Z, Z, Z, Z, A, 22, A, 22, Z, Z)
        g(5, 'out_cubic', (4, -46, 0), (0, 38, 0), (2, -16, 0), (0, -2, 3), (-34, 0, 26), 96, (42, 0, 18), 40, (-10, 0, 0), (10, 0, 0))
        g(8, 'in_quad', (-16, 40, 0), (4, -34, 0), (-10, 22, 0), (0, -5, -9), (84, 14, 4), 4, (-24, 0, 30), 50, (22, 0, 0), (-20, 0, 0))
        g(10, 'out_quad', (-19, 50, 0), (4, -42, 0), (-11, 26, 0), (0, -6, -10), (80, 22, 2), 8, (-30, 0, 32), 52, (24, 0, 0), (-21, 0, 0))
        g(14, 'smooth', (-15, 40, 0), (4, -32, 0), (-9, 22, 0), (0, -5, -8), (74, 18, 4), 14, (-22, 0, 28), 46, (20, 0, 0), (-18, 0, 0))
        g(24, 'inout_sine', Z, Z, Z, Z, A, 22, A, 22, Z, Z)
    # 両の拳を振り下ろす: 当たり 12
    c = mv('furu', 34)
    REST(c, 0, 'smooth')
    c.s(7, 'out_cubic', arm=(166, 0, -4), forearm=(34, 0, 0), leg=(-6, 0, 3)).k(7, 'out_cubic', torso=(16, 0, 0), head=(6, 0, 0), hips=(6, 0, 0), hips_pos=(0, 2, 3)).s(9.4, arm=(174, 0, -4), forearm=(44, 0, 0)).k(9.4, torso=(19, 0, 0), hips_pos=(0, 2.4, 3.6))
    c.s(12, 'in_cubic', arm=(62, 0, -8), forearm=(4, 0, 0), leg=(28, 0, 8)).k(12, 'in_cubic', torso=(-44, 0, 0), head=(30, 0, 0), hips=(-26, 0, 0), hips_pos=(0, -7, -5))
    c.s(14, 'out_quad', arm=(56, 0, -6), forearm=(8, 0, 0), leg=(30, 0, 9)).k(14, 'out_quad', torso=(-47, 0, 0), head=(26, 0, 0), hips=(-28, 0, 0), hips_pos=(0, -8, -5)).s(20, arm=(58, 0, -6), forearm=(8, 0, 0), leg=(29, 0, 9)).k(20, torso=(-45, 0, 0), head=(32, 0, 0), hips=(-27, 0, 0), hips_pos=(0, -7.6, -5))
    REST(c, 34)
    # 両手を広げて盾になる
    c = mv('tate', 46, 'once', (2, 6))
    REST(c, 0, 'smooth')
    c.k(5, 'out_back', torso=(6, 0, 0), head=(-6, 0, 0), hips=(-6, 0, 0), hips_pos=(0, -4, 0)).s(5, 'out_back', arm=(20, 0, 92), forearm=(12, 0, 0), leg=(8, 0, 14))
    for i, t in enumerate((10, 16, 22, 28, 34)):
        q = 1 if i % 2 else -1
        c.k(t, torso=(5, 1.6 * q, 0), head=(-6, -1.6 * q, 0), hips=(-6, 0, 0), hips_pos=(0, -4.6, 0)).s(t, arm=(20 + 2 * q, 0, 90 + 2 * q), forearm=(14, 0, 0), leg=(8, 0, 14))
    REST(c, 46)
    # 根を張る: 膝の力が抜けるように沈み、腕を地へ伸ばし、微笑んだまま止まる。双葉が出る(16)。最後は土へ
    c = mv('death', 84, 'hold', (3, 0))
    REST(c, 0, 'smooth')
    c.k(0, futaba_scl=(.01, .01, .01)).k(14, futaba_scl=(.01, .01, .01)).k(21, 'out_back', futaba_scl=(1, 1, 1)).k(24, futaba=Z).k(32, 'inout_sine', futaba=(0, 0, 7)).k(42, 'inout_sine', futaba=(0, 0, -7)).k(52, 'inout_sine', futaba=(0, 0, 5)).k(62, 'inout_sine', futaba=Z)
    c.k(4, 'out_quad', torso=(12, 0, 0), head=(16, 0, 0)).k(10, 'in_quad', torso=(-14, 0, 0), head=(-14, 0, 0), hips=(-4, 0, 0), root_pos=(0, -7, 0)).k(13, 'out_quad', torso=(-10, 0, 0), head=(-18, 0, 0)).k(62, torso=(-10, 0, 0), head=(-18, 0, 4), root_pos=(0, -9, 0), hips=(-4, 0, 0)).k(82, 'in_quad', root_pos=(0, -96, 0), torso=(-6, 0, 0), head=(-14, 0, 6))
    c.s(4, 'out_quad', arm=(10, 0, 40), forearm=(30, 0, 0)).s(10, 'in_quad', arm=(8, 0, 24), forearm=(4, 0, 0), leg=(6, 0, 12)).s(62, arm=(8, 0, 25), forearm=(4, 0, 0), leg=(6, 0, 12))
    return out


# ---------------------------------------------------------------- 木霊: 切り株の子
KAKI = .85        # 切り口の傾き（奥へ1pxで上がる高さ）


@layer
def kiri_kao(c, y0=12.4):
    """斜めに断った切り口が、そのまま顔。芯が鼻、節が目、割れ目が口"""
    q = math.hypot(1, KAKI)
    x, w = c.P[..., 0], c.P[..., 2] * q
    a = np.arctan2(w, x)
    d = np.hypot(x / 6.0, w / (6.0 * q)) + (noise(np.stack([np.cos(a) * 1.3, np.sin(a) * 1.3, x * 0 + 4], -1), 1, c.seed_mat) - .5) * .10
    c.base(SHIRA, .74)
    c.tone += np.where((d * 4.6 + .25) % 1 < .26, -.20, .04) - .08 * smoothstep(.55, 1, d)
    c.fill((0x20140E, 0x4C3422, 0x86623E), d > .90, .46)
    dark = (0x140B07, 0x2A170D, 0x5A3820)
    ax = np.abs(x)
    e = np.hypot((ax - 2.35) / .98, (w - 1.5) / 1.28)                # 節の目: 輪を一つ巻いて、芯が黒い
    c.tone[(e < 1.95) & (e >= 1.45)] -= .20
    c.fill(dark, e < 1.12, .26)
    c.fill((0xC8A070, 0xF4E2B4, 0xFFFFF0), np.hypot(ax - 2.0, w - 2.05) < .40, .8)
    c.fill((0x6A2E1C, 0xC86A48, 0xF0A078), np.hypot((ax - 3.7) / 1.05, (w + .9) / .62) < 1, .56)      # ほんのり赤い頬
    m = -2.25 + .15 * x ** 2
    c.fill(dark, (ax < 1.75) & (w < m + .60) & (w > m - .55 * (1 - (ax / 1.75) ** 2) - .1), .30)
    c.edge, c.ao = .4, .15


def kodama():
    """丈 1 ブロックの、切り株の子。原点=足もと、正面 -Z。頭の芽は top_ha / top_hana / top_kinoko から一つだけ見せる"""
    m = Model('jutsu/kodama', density=3, seed=83, max_size=512)
    m.bone('root', None, (0, 0, 0))
    k = m.bone('karada', 'root', (0, 2, 0))
    N, y0 = 14, 11.6
    r = np.random.default_rng(5)
    bump = [1 + .055 * math.sin(3 * i * 2 * math.pi / N + 1) + r.uniform(-.02, .02) for i in range(N)]
    at = lambda i, k_: (math.cos(2 * math.pi * i / N) * 6.0 * bump[i % N] * k_, -math.sin(2 * math.pi * i / N) * 6.0 * bump[i % N] * k_)
    g = []
    for u, w in ((1, .97), (.72, 1.0), (.36, 1.03), (0, 1.13)):
        row = []
        for i in range(N + 1):
            x, z = at(i, w)
            top = y0 + KAKI * z
            row.append(V(x, 1.4 + (top - 1.4) * u, z))
        g.append(row)
    k.surface(np.array(g), juhi(.50, 120, .42) + akarui(.2), two_sided=False, smooth=True, density=3, name='kawa')
    face = [[V(at(i, q)[0], y0 + KAKI * at(i, q)[1] + .02, at(i, q)[1]) for i in range(N + 1)] for q in (.02, .55, .985)]
    k.surface(np.array(face), kiri_kao(), two_sided=False, smooth=False, density=6, occlude=False, name='kao')
    k.surface(np.array([[V(x, 1.4, z) for x, z in (at(i, 1.13) for i in range(N + 1))], [V(x, 1.5, z) for x, z in (at(i, .05) for i in range(N + 1))]]), juhi(.3, 121, 0), two_sided=True, smooth=False, density=1, name='soko')
    # 根の足: 前へ投げ出した二本と、後ろのつっかい
    for s, q in ((1, 'r'), (-1, 'l')):
        a = m.bone('ashi_' + q, 'root', (3.0 * s, 2.2, -4.0))
        a.tube([(3.0 * s, 2.6, -3.4), (3.8 * s, 1.7, -6.8), (4.6 * s, 1.5, -9.4), (5.0 * s, 2.6, -10.6)], [1.9, 1.6, 1.3, .7], juhi(.48, 124 + s, .2, 'u'), segs=6, n=7)
    k.tube([(0, 3.4, 5.0), (.6, 1.4, 8.0), (1.4, .4, 10.4)], [1.7, 1.2, .3], juhi(.44, 127, .2, 'u'), segs=5, n=5)
    # 小枝の腕。先は丸く切った木口で、打ち合わせると鳴る
    for s, q in ((1, 'r'), (-1, 'l')):
        a = m.bone('te_' + q, 'karada', (5.7 * s, 8.2, -1.0))
        a.tube([(5.0 * s, 8.4, -.8), (8.0 * s, 7.2, -3.2), (8.6 * s, 7.6, -6.2)], [1.0, .85, .95], juhi(.52, 130 + s, .1, 'u'), segs=6, n=6)
        a.lathe([(.05, 6.0), (1.75, 6.0), (1.85, 8.4), (1.75, 9.0), (.05, 9.0)], nata(.70, 133 + s, 0), axis='z', center=(8.6 * s, 7.6, 0), segs=8, density=3)
        tuft(a, (8.2 * s, 7.6, -4.2), (11.2 * s, 10.2, -4.6), 2.2, happa(HA2, .6, 135 + s), normal=(0, 0, -1), curl=.6, n=3, density=4)
    top = (0, y0 + KAKI * 4.6, 4.6)
    X, Y, Z_ = top
    # 若葉
    b = m.bone('top_ha', 'karada', top)
    b.tube([(X, Y - 1, Z_), (.6, Y + 2.6, Z_ + .2), (.2, Y + 5.4, Z_ - .6)], [.85, .65, .5], happa(HA, .60, 140, 0), segs=5, n=5)
    for s, (dx, dy, dz, w) in ((1, (6.6, 9.4, -2.2, 4.6)), (-1, (-5.4, 8.0, -1.0, 3.8))):
        tuft(b, (.2 * s, Y + 5.0, Z_ - .5), (dx, Y + dy, Z_ + dz), w, happa(HA2, .62, 142 + s, .02), normal=(0, 1, -.4), curl=1.6, n=5, density=4)
    # 五弁の花
    b = m.bone('top_hana', 'karada', top)
    b.tube([(X, Y - 1, Z_), (-.6, Y + 2.8, Z_ + .3), (-.2, Y + 6.2, Z_ - 1.0)], [.75, .6, .5], happa(HA, .60, 150, 0), segs=5, n=5)
    tuft(b, (-.4, Y + 2.0, Z_ + .2), (4.4, Y + 4.0, Z_ - .4), 2.6, happa(HA2, .55, 151), normal=(0, 1, 0), curl=1.0, n=4, density=4)
    o = V(-.2, Y + 6.6, Z_ - 1.4)
    for i in range(5):
        a_ = math.radians(90 + 72 * i)
        u = V(math.cos(a_), math.sin(a_) * .82, -math.sin(a_) * .10 - .18)
        tuft(b, tuple(o + u * .5), tuple(o + u * 4.7), 3.6, happa((0xB04A6A, 0xF6A8BC, 0xFFF4F0), .66, 152 + i, .0), normal=(0, .3, -1), curl=.7, n=4, density=4)
    b.lathe([(.05, -.3), (.7, -.2), (1.15, .6), (.8, 1.3), (.05, 1.5)], P.flat((0x9A5A10, 0xEEB430, 0xFFF0A0), .6), axis='z', center=(float(o[0]), float(o[1]) + .1, float(o[2])), segs=7, density=4)
    # 茸ふたつ
    b = m.bone('top_kinoko', 'karada', top)
    for x, z, h, w in ((-1.0, 0, 4.8, 3.6), (3.2, .9, 2.6, 2.4)):
        b.tube([(X + x, Y - 1.2, Z_ + z), (X + x * 1.15, Y + h - .4, Z_ + z)], [w * .30, w * .24], P.flat((0x8A7458, 0xE0D0AC, 0xFFF8E4), .6), segs=6, n=3)
        b.lathe([(.05, h + w * .74), (w * .50, h + w * .62), (w * .90, h + w * .28), (w, h - .1), (w * .55, h - .5), (.05, h - .4)], kasa(seed=160), axis='y', center=(X + x * 1.15, Y, Z_ + z), segs=9, density=4)
    m.locator('kuchi', 'karada', (0, 9.6, -3.2))
    return m


@layer
def kasa(c, seed=0):
    """茸の笠: 柿色に、白い斑"""
    c.base((0x5E2410, 0xC8602A, 0xF2A862), .56)
    c.tone += .22 * (1 - c.V) - .1
    c.fill((0xB8A080, 0xF4E8CC, 0xFFFFF4), noise(c.P * .85, 1, c.seed_mat + seed) > .70, .7)
    c.edge = .6


def kodama_clips():
    out = []
    Z, I = (0, 0, 0), (1, 1, 1)

    def mv(name, n, loop='once', fade=(2, 5)):
        c = Moves('kodama/' + name, n, loop, fade)
        out.append(c)
        return c
    OPEN = (0, -34, 10)          # 腕をひらいた形（右）
    KON = (6, 27, -4)            # 打ち合わせ
    TOPS = ('top_ha', 'top_hana', 'top_kinoko')
    tops = lambda v: {t: v for t in TOPS}
    # 土から芽が先に出て、ぽんと跳ね出て座る
    c = mv('deru', 20, 'once', (0, 5))
    c.k(0, root_pos=(0, -17, 0), root_scl=(.8, 1, .8), karada=Z, **tops((0, 0, 0))).k(3, 'out_quad', root_pos=(0, -13, 0)).k(5, root_pos=(0, -14, 0), karada=(0, 0, 8), **tops((0, 0, -20))).k(7, root_pos=(0, -14, 0), root_scl=(1.12, .8, 1.12), karada=(0, 0, -8), **tops((0, 0, 20)))
    c.k(10, 'out_quad', root_pos=(0, 7, 0), root_scl=(.88, 1.18, .88), karada=(-8, 0, 0), root=(0, 180, 0), **tops((26, 0, 0))).k(0, root=Z).k(7, root=Z).k(14, 'in_quad', root_pos=Z, root_scl=I, root=(0, 360, 0), karada=Z).k(15.2, 'out_quad', root_scl=(1.18, .76, 1.18), karada=(6, 0, 0), **tops((-30, 0, 0))).k(17.4, root_scl=(.95, 1.07, .95), karada=(-3, 0, 0), **tops((14, 0, 0))).k(20, root_scl=I, root=(0, 360, 0), root_pos=Z, karada=Z, **tops(Z))
    c.s(0, te=(-70, 0, 0), ashi=(50, 0, 0)).s(8, te=(-60, 0, 0), ashi=(50, 0, 0)).s(11, 'out_quad', te=(30, -40, 60), ashi=(-40, 0, 0)).s(15, 'in_quad', te=(0, -30, -10), ashi=(-8, 0, 0)).s(20, te=OPEN, ashi=Z)
    # うたう: 拍ごとに小枝を打ち合わせ、体を左右へ。打つのは 4 と 24・28
    c = mv('utau', 40, 'loop', (4, 5))
    for t, w, p in ((0, 1, OPEN), (4, 0, KON), (6, 0, (4, 12, 0)), (12, 0, OPEN), (20, 0, (0, -40, 14)), (24, 0, KON), (26, 0, (2, 4, 2)), (28, 0, KON), (30, 0, (4, 12, 0)), (36, 0, OPEN), (40, 0, OPEN)):
        c.s(t, 'in_quad' if p == KON else 'out_quad', te=p)
    c.cyc('karada', [(0, 2, 6, 7), (.10, -5, 3, 4), (.25, 1, 0, -3), (.5, 2, -6, -8), (.60, -5, -4, -5), (.70, -5, -2, -2), (.82, 1, 2, 4)])
    c.cyc('root_scl', [(0, 1.03, .96, 1.03), (.10, .97, 1.05, .97), (.25, 1, 1, 1), (.5, 1.03, .96, 1.03), (.60, .97, 1.05, .97), (.70, .98, 1.04, .98), (.85, 1, 1, 1)])
    for t in TOPS:
        c.cyc(t, [(0, 4, 0, -12), (.14, -10, 0, -4), (.3, 4, 0, 8), (.5, 4, 0, 14), (.64, -10, 0, 6), (.74, -8, 0, 2), (.86, 4, 0, -8)])
    c.cyc('ashi_r', [(0, 0, 0, 0), (.10, 16, 0, 0), (.25, 0, 0, 0), (.6, 4, 0, 0)]).cyc('ashi_l', [(0, 0, 0, 0), (.10, 4, 0, 0), (.6, 16, 0, 0), (.8, 0, 0, 0)])
    # 手を振って、土へ帰る
    c = mv('kaeru', 26, 'hold', (3, 0))
    c.s(0, te=OPEN, ashi=Z).k(5, 'out_quad', te_r=(-10, -10, 96), karada=(4, 0, -6)).k(8, te_r=(-10, -10, 66)).k(11, te_r=(-10, -10, 100)).k(14, te_r=(-10, -10, 70), karada=(4, 0, -4)).k(0, karada=Z, root_pos=Z, root_scl=I, root=Z).k(14, root_pos=Z, root_scl=I).k(16.5, 'out_quad', root_pos=(0, 3, 0), root_scl=(.92, 1.12, .92)).k(24, 'in_quad', root_pos=(0, -21, 0), root_scl=(.84, 1, .84)).k(26, root_pos=(0, -21, 0))
    c.k(0, **tops(Z)).k(8, **tops((0, 0, 10))).k(14, **tops((0, 0, -10))).k(18, **tops((-20, 0, 0))).k(24, **tops((30, 0, 0)))
    return out


# ---------------------------------------------------------------- 五重塔: 一層の四分の一と、心柱
TAN = (0x54100E, 0xB8301C, 0xF0805A)       # 丹塗り
SHIKKUI = (0x8C8474, 0xE4DCC8, 0xFFFBF0)   # 漆喰
RENJI = (0x0E3326, 0x2E7C58, 0x86C89A)     # 連子の緑
HIWADA = (0x1E1310, 0x4C3428, 0x8C6A50)    # 檜皮
KARA = (0x3A2A14, 0x9C7430, 0xF4D888)      # 唐金


@layer
def ninuri(c, tone=.5, seed=0, axis=None):
    """丹塗りの木: 刷毛の筋と、角の擦れ"""
    c.base(TAN, tone)
    q = c.P * np.array([.9, .12, .9] if axis is None else axis)
    c.tone += (fbm(q, .9, c.seed_mat + seed, 2) - .5) * .30 + .07 * (1 - c.V)
    c.edge = 1.3


@layer
def shiraki(c, tone=.5, seed=0, axis=(.12, .9, .9), r=None):
    """白木: 細い柾目"""
    c.base(r or SHIRA, tone)
    n = fbm(c.P * np.array(axis) + seed, .8, c.seed_mat + seed, 2)
    c.tone += (np.abs((n * 7) % 1 - .5) - .25) * .36
    c.edge = 1.2


def tou_kabe(c):
    """一層の表: 中の間は鋲を打った扉、脇の間は白壁に連子窓"""
    x, y = c.P[..., 0], c.P[..., 1]
    ax = np.abs(x)
    door = ax < 13
    c.fill(TAN, door, .36)
    c.tone[door & (ax < .6)] -= .28
    c.tone[door & (np.abs((ax - 6.5)) < 5.2) & ((np.abs(y - 4.6) < .5) | (np.abs(y - 16) < .5))] -= .16
    c.fill(KIN, door & (np.hypot((ax - 1.2) % 3.6 - 1.8, (y - 3.9) % 4.4 - 2.2) < .85) & (ax > 1.2) & (ax < 12), .62)
    mado = (ax > 17.5) & (ax < 32.5) & (y > 5.6) & (y < 14.8)
    waku = (ax > 16) & (ax < 34) & (y > 4.2) & (y < 16.2) & ~mado
    c.fill(TAN, waku, .5)
    c.fill(RENJI, mado, .52)
    b = (ax - 17.5) % 2.5
    c.fill((0x06100C, 0x0C1E18, 0x1C3A2C), mado & (b > 1.5), .3)
    c.tone[mado & (b < .7)] += .16


def tou_men():
    """五重塔の一層、その四分の一（正面 -Z の一辺と、左の隅）。90度ずつ回して四つ並べる。16px=1ブロック、柱の芯は 38px、軒は 73px"""
    m = Model('jutsu/tou_men', density=1, seed=91, max_size=512)
    m.bone('root', None, (0, 0, 0))
    B, N, E_ = 37.0, 31.0, 73.0
    # 基壇
    k = m.bone('kidan', 'root', (0, 0, -46))
    ISHI = (0x4A4A44, 0x8C8A7E, 0xC6C3B2)

    @layer
    def ishi(c, tone=.5, seed=0):
        """切石積み: 段ごとにずれる目地"""
        c.base(ISHI, tone)
        yy = np.floor((c.P[..., 1] + 11.01) / 3.7)
        xx = (c.P[..., 0] + yy * 6.5) / 13
        c.tone += (noise(np.stack([np.floor(xx) * 7.3, yy * 5.1, xx * 0 + seed], -1), 1, 3) - .5) * .34 + (noise(c.P * .9, 1, c.seed_mat) - .5) * .12
        c.tone[((c.P[..., 1] + 11.01) % 3.7 < .75) | (np.abs(xx % 1 - .5) > .47)] -= .22
        c.edge = .8
    k.surface([[(54, 0, -54), (-54, 0, -54)], [(54, -11, -54), (-54, -11, -54)]], ishi(.52, 1), two_sided=False, smooth=False)
    k.surface([[(34, 0, -34), (-34, 0, -34)], [(54, 0, -54), (-54, 0, -54)]], P.flat(ISHI, .60), two_sided=False, smooth=False)
    k.surface([[(-34, 0, -34), (34, 0, -34)], [(-34, -11, -34), (34, -11, -34)]], ishi(.36, 3), two_sided=False, smooth=False)
    for i in range(3):
        k.box((-12, -11, -54 - 4 * (3 - i)), (12, -8.2 + 2.8 * i, -53 - 4 * (2 - i)), P.flat(ISHI, .52 + .05 * i), faces='newu')
    # 床と天井の格子（下から見上げる面）
    y = m.bone('yuka', 'root', (0, 0, -30))

    @layer
    def goutenjou(c):
        """格天井: 朱の格子に、緑の地と金の花"""
        c.base(RENJI, .40)
        u, w = (c.U * 9 % 1) - .5, (c.V * 2 % 1) - .5
        g = (np.abs(u) > .38) | (np.abs(w) > .38)
        c.fill(KIN, np.hypot(u, w) < .20, .62)
        c.fill(TAN, g, .52)
        c.edge = .4
    y.surface([[(-21, -1.4, -21), (21, -1.4, -21)], [(-37, -1.4, -37), (37, -1.4, -37)]], goutenjou(), two_sided=False, smooth=False)
    y.surface([[(21, 0, -21), (-21, 0, -21)], [(37, 0, -37), (-37, 0, -37)]], shiraki(.5, 5), two_sided=False, smooth=False)
    y.surface([[(-21, 0, -21), (21, 0, -21)], [(-21, -1.4, -21), (21, -1.4, -21)]], ninuri(.55), two_sided=False, smooth=False)
    # 縁と高欄
    r = m.bone('koran', 'root', (0, 0, -42))
    r.surface([[(37, .2, -37), (-37, .2, -37)], [(47, .2, -47), (-47, .2, -47)]], shiraki(.56, 6), two_sided=False, smooth=False)
    r.surface([[(47, .2, -47), (-47, .2, -47)], [(46.5, -2.4, -46.5), (-46.5, -2.4, -46.5)]], ninuri(.46), two_sided=False, smooth=False)
    for x in (-45, -27, -9, 9, 27):
        r.cbox((x, 4.6, -45.4), (1.8, 9.2, 1.8), {'u': P.flat(KIN, .6), '*': ninuri(.52)}, faces='nsewu')
    r.box((-48.6, 7.0, -46.2), (48.6, 8.6, -44.6), {'e': P.flat(KIN, .6), 'w': P.flat(KIN, .6), '*': ninuri(.56, axis=(.1, .9, .9))}, faces='nsewud')
    r.box((-45, 3.8, -45.9), (45, 4.9, -44.9), ninuri(.50, axis=(.1, .9, .9)), faces='nsu')
    # 柱と貫
    h = m.bone('hashira', 'root', (0, 0, -37))
    for x, rr in ((-37, 3.7), (-13, 2.9), (13, 2.9)):
        h.lathe([(rr * .92, 25.4), (rr, 17), (rr, 6), (rr * .96, -.6)], ninuri(.52, 7), center=(x, 0, -37), segs=8)
    for y0, y1, o in ((-.4, 2.8, 2.0), (17.6, 20.2, 1.8), (22.6, 25.4, 2.2)):
        h.box((-37, y0, -37 - o), (37, y1, -37 + o), ninuri(.47, 8, (.1, .9, .9)), faces='nsud')
    # 壁
    w = m.bone('kabe', 'root', (0, 0, -37))
    w.box((-37, 2, -37.8), (37, 18, -36.4), {'n': P.flat(SHIKKUI, .56, .6) + tou_kabe, 's': shiraki(.44, 9, (.9, .10, .9))}, faces='ns')
    w.box((-37, 20, -37.6), (37, 23, -36.6), {'n': P.flat(SHIKKUI, .60, .6), 's': shiraki(.38, 10)}, faces='ns')
    # 内の井桁
    g = m.bone('igeta', 'root', (0, 34, -18))
    g.box((-36, 30, -20.5), (36, 35, -15.5), shiraki(.52, 11), faces='nsud')
    g.box((-36, 9, -29.0), (36, 12, -26.0), shiraki(.46, 12), faces='nsud')
    # 軒: 組物・桁・垂木・屋根。壁の上の線でまとめて折れる
    n = m.bone('noki', 'root', (0, 41, -37))

    def yn(z):       # 垂木の下端
        return 40.2 - (-z - 54) * .19

    def masu(b, x, y, z, s=4.8, h=2.2, rot=0, piv=None):
        b.taper((x - s / 2, y, z - s / 2), (x + s / 2, y + h, z + s / 2), {'*': ninuri(.58, 13)}, bottom=(.68, .68), faces='nsewd', rot=(0, rot, 0), pivot=piv or (x, y, z))

    def kumi(b, x, corner=False):
        masu(b, x, 25.4, -37, 7.6, 3.2)
        b.box((x - 11, 28.6, -38.6), (x + 11, 31.2, -35.4), {'e': P.flat(KIN, .5), 'w': P.flat(KIN, .5), '*': ninuri(.48, 14, (.1, .9, .9))}, faces='newd')
        for d in (-9, 9):
            masu(b, x + d, 31.2, -37)
        if not corner:
            b.box((x - 1.6, 28.4, -47.5), (x + 1.6, 31.2, -37), {'n': P.flat(KIN, .56), '*': ninuri(.52, 15, (.9, .9, .1))}, faces='newd')
            masu(b, x, 31.2, -45.4)
            b.box((x - 1.6, 33.4, -57), (x + 1.6, 36, -37), {'n': P.flat(KIN, .60), '*': ninuri(.50, 16, (.9, .9, .1))}, faces='newd')
            b.box((x - 9.5, 33.4, -47), (x + 9.5, 36, -44), {'e': P.flat(KIN, .5), 'w': P.flat(KIN, .5), '*': ninuri(.46, 17, (.1, .9, .9))}, faces='nsewd')
            for d in (-7.5, 0, 7.5):
                masu(b, x + d, 36, -54, 4.2, 2.0) if d == 0 else masu(b, x + d, 36, -45.5, 4.0, 2.0)
        else:
            piv = (-37, 30, -37)
            for y0, L in ((28.4, 15), (33.4, 29)):
                b.box((-39, y0, -37 - L), (-35, y0 + 2.8, -37), {'n': P.flat(KIN, .60), '*': ninuri(.52, 18, (.9, .9, .1))}, faces='newd', rot=(0, 45, 0), pivot=piv)
            masu(b, -37, 31.2, -49, 5.2, 2.2, 45, piv)
            masu(b, -37, 36.2, -61, 5.2, 2.2, 45, piv)
    for i, x in enumerate((-37, -13, 13)):
        kumi(m.bone(f'kumi_{i}', 'noki', (x, 26, -37)), x, i == 0)
    t = m.bone('taruki', 'noki', (0, 41, -40))
    t.box((-56, 38.0, -55.6), (56, 40.6, -52.4), ninuri(.54, 19, (.1, .9, .9)), faces='nsd')
    for i in range(13):
        x = (i - 6) * 9.6
        z0 = -max(36.5, abs(x) + 1.5)
        if -z0 > 66:
            continue
        L = 70.5 + z0
        a = math.degrees(math.atan(.19))
        c = V(x, yn(-70.5), -70.5)
        t.box((x - 1.4, c[1], -70.5), (x + 1.4, c[1] + 2.4, -70.5 + L), {'n': P.flat(KIN, .66), '*': ninuri(.56, 20, (.9, .9, .1))}, faces='newd', rot=(-a, 0, 0), pivot=tuple(c))
    # 隅木
    t.box((-39.2, yn(-54) + .4, -37 - 50), (-34.8, yn(-54) + 4.6, -37), {'n': P.flat(KIN, .66), '*': ninuri(.50, 21, (.9, .9, .1))}, faces='newd', rot=(-5.2, 45, 0), pivot=(-37, 41, -37), occlude=False)
    # 屋根
    ya = m.bone('yane', 'noki', (0, 52, -34))

    def men(u, s, dy=0.0):
        z = N + (E_ - N) * u
        k_ = abs(s) ** 4 * u * u
        z2 = z + 2.6 * k_
        return V(-s * z2, 41.4 + 12.6 * (1 - u) ** 1.55 + 5.6 * k_ + dy, -z2)

    @layer
    def hiwada(c, seed=0):
        """檜皮葺: 重ねの段と、所々の苔"""
        c.base(HIWADA, .5)
        d = c.V * 20 + noise(np.stack([c.s * .10, c.t * 0, c.s * 0 + seed], -1), 1, c.seed_mat) * .8
        c.tone += .24 * (d % 1) - .14
        c.tone += (noise(np.stack([c.s * 1.1, np.floor(d) * 3.1, c.s * 0], -1), 1, c.seed_mat + 2) - .5) * .30
        k = fbm(np.stack([c.s * .07, c.t * .09, c.s * 0 + 3], -1), 1, c.seed_mat + 4, 3) + .08 * c.V + (noise(np.stack([c.s * .9, c.t * .9, c.s * 0 + 8], -1), 1, c.seed_mat + 5) - .5) * .16
        t0 = c.tone.copy()
        c.fill((0x1A2C14, 0x44602C, 0x86A050), k > .68, .46)
        c.tone[k > .68] += (t0[k > .68] - .5) * .9
        c.edge = .5
    US, SS = (0, .22, .44, .66, .84, 1), np.linspace(-1, 1, 9)
    ya.surface([[men(u, s) for s in SS] for u in US], hiwada(), two_sided=False, occlude=False)

    @layer
    def noki_tsuke(c):
        """軒付け: 檜皮の厚い切り口"""
        c.base(HIWADA, .62)
        c.tone += np.where((c.V * 4) % 1 < .3, -.22, .06) + (noise(c.P * .8, 1, c.seed_mat) - .5) * .2
    ya.surface([[men(1, s) for s in SS], [men(1, s, -3.4) + V(0, 0, 1.0) for s in SS]], noki_tsuke(), two_sided=False, smooth=False)

    @layer
    def noki_ura(c):
        """軒裏: 朱の板に、白木の小舞が扇に開く"""
        c.base(TAN, .40)
        g = (c.U * 24) % 1
        c.fill((0x9A8A6A, 0xE6D2A6, 0xFFF4D8), g > .52, .46)
        c.tone[(g > .44) & (g < .52)] -= .20
        c.tone += .16 * (c.V - .5)
        c.edge = .4
    ya.surface([[men(1, s, -3.4) + V(0, 0, 1.0) for s in SS], [V(-q * 36.5, 43.6, -36.5) for q in SS]], noki_ura(), two_sided=False, smooth=False)
    # 隅棟と鬼
    hip = [men(u, 1) + V(0, 1.0, 0) for u in (0, .3, .6, .85, 1.0)]
    ya.tube(hip, 2.0, P.flat(HIWADA, .34) + P.stripe(HIWADA, .40, .60, .7), segs=5, n=6)
    e = hip[-1]
    ya.taper((e[0] - 2.6, e[1] - 1.4, e[2] - 2), (e[0] + 2.6, e[1] + 5.4, e[2] + 1.6), P.flat(KIN, .56), top=(.4, .7), shift=(0, -1.8), rot=(0, 45, 0))
    # 風鐸
    su = m.bone('suzu', 'noki', (-73.5, 43.6, -73.5))
    c = (-73.5, 0, -73.5)
    su.cbox((-73.5, 42.4, -73.5), (.7, 3.2, .7), P.flat(KARA, .4), faces='nsew')
    su.lathe([(.7, 41.4), (2.4, 40.4), (2.7, 37.4), (3.6, 34.4)], P.flat(KARA, .60) + P.stripe(KARA, .40, .54, .34), center=c, segs=6, smooth=False, two_sided=True)
    su.cbox((-73.5, 33.4, -73.5), (.6, 5, .6), P.flat(KARA, .4), faces='nsew')
    su.plane((-76, 31.4, -73.5), (-71, 31.4, -73.5), (-76, 27.2, -73.5), P.flat(KARA, .66))
    # 五層目だけの頂
    it = m.bone('itadaki', 'noki', (0, 54, -30))
    it.surface([[V(-s * 3, 64.5, -3) for s in SS[::2]], [V(-s * 15, 59.0, -15) for s in SS[::2]], [V(-s * N, 54, -N) for s in SS[::2]]], hiwada(seed=4), two_sided=False)
    it.surface([[V(-s * N, 53.4, -N) for s in SS[::4]], [V(-s * 6, 62, -6) for s in SS[::4]]], noki_ura(), two_sided=False, smooth=False)
    m.locator('suzu', 'suzu', (-73.5, 37, -73.5))
    m.locator('noki', 'yane', (0, 41, -73))
    return m


def tou_men_clips():
    Z, ONE = (0, 0, 0), (1, 1, 1)
    c = Moves('tou_men/kumu', 26, 'hold', (0, 4))

    def kuru(b, t0, t1, frm, rot=Z, hop=1.6, ax=1):
        """遠くから飛んできて、t1 にかちりと嵌まる"""
        c.k(0, 'linear', **{b + '_scl': (.02, .02, .02), b + '_pos': frm, b: rot}).k(max(t0, .01), 'linear', **{b + '_scl': (.02, .02, .02), b + '_pos': frm, b: rot})
        c.k(t0 + (t1 - t0) * .4, 'out_quad', **{b + '_scl': ONE}).k(t0 + (t1 - t0) * .55, 'out_quad', **{b + '_pos': tuple(q * .52 + (6 if i == 1 else 0) for i, q in enumerate(frm)), b: tuple(q * .5 for q in rot)})
        c.k(t1, 'in_cubic', **{b + '_pos': Z, b: Z})
        d = [0, 0, 0]
        d[ax] = hop
        c.k(t1 + .9, 'out_quad', **{b + '_pos': tuple(d)}).k(t1 + 1.9, 'in_quad', **{b + '_pos': Z})
    kuru('kidan', 0, 2.4, (0, -26, -30), hop=.8)
    kuru('yuka', 0, 2.8, (30, 40, -90), (0, 50, 0))
    kuru('hashira', 0, 3.4, (0, 96, -10), (0, 0, 0), 2.2)
    kuru('koran', .6, 4.2, (-70, 20, -80), (0, -60, 30))
    kuru('kabe', 1.2, 4.8, (0, 24, -130), (60, 0, 0), 1.6, 2)
    kuru('igeta', 1.6, 5.2, (100, 30, 0), (0, 0, 60), 2, 0)
    for i, x in enumerate((-60, -20, 50)):
        kuru(f'kumi_{i}', 2.4 + .6 * i, 5.8 + .7 * i, (x, 40 + 12 * i, -100), (120, 80 - 60 * i, 90))
    kuru('taruki', 4.6, 8.4, (0, 60, -110), (-70, 0, 0), 1.4)
    kuru('yane', 5.4, 10, (0, 130, -40), (34, 0, 0), 2.4)
    kuru('itadaki', 6.2, 11, (0, 120, 0), Z, 2.0)
    c.k(0, 'linear', suzu_scl=(.02, .02, .02)).k(9.2, 'linear', suzu_scl=(.02, .02, .02), suzu=(60, 0, -60)).k(10, 'out_quad', suzu_scl=ONE, suzu=(40, 0, -40))
    for i in range(1, 7):
        a = 34 * .66 ** i * (-1) ** i
        c.k(10 + 2.5 * i, 'inout_sine', suzu=(a, 0, -a))
    # 花が開く: 軒が起き上がって、壁の先へ続く花びらになる。組物と高欄は畳まれる
    h = Moves('tou_men/hiraku', 14, 'hold', (1, 2))
    h.k(0, noki=Z, noki_pos=Z, yane=Z, koran=Z, suzu=Z, igeta=Z, igeta_scl=ONE).k(2.5, 'out_quad', noki=(-6, 0, 0))
    h.k(10, 'out_cubic', noki=(66, 0, 0), noki_pos=(0, -4, 6), yane=(4, 0, 0), koran=(-60, 0, 0), suzu=(-50, 0, 0), igeta_scl=(.02, .02, .02)).k(14, 'inout_sine', noki=(60, 0, 0))
    return [c, h]


def tou_hanabira():
    """塔がほどけて咲く、木の蓮の花びら。原点=付け根、先は +Y へ 84px、外側は -Z。白木の柾目が先で朱に染まり、縁に金の筋"""
    m = Model('jutsu/tou_hanabira', density=1, seed=95, max_size=256)
    b = m.bone('root', None, (0, 0, 0))

    @layer
    def hana(c):
        t, x = 1 - c.V, c.U * 2 - 1
        c.base((0x8A5A3C, 0xE2BE92, 0xFFF6E0), .58)
        n = noise(np.stack([x * 9 * (1.15 - t * .5), t * 1.4, x * 0], -1), 1, 5)
        c.tone += (np.abs((n * 6) % 1 - .5) - .25) * .34
        saki = smoothstep(.34, .96, t + .10 * np.abs(x) + .10 * (noise(np.stack([x * 11, t * 0, x * 0 + 3], -1), 1, 6) - .5))
        k = saki > noise(np.stack([c.X * .9, c.Y * .9, x * 0], -1), 1, 7) * .8 + .12
        c.fill((0x7A1614, 0xD0402C, 0xFF9A74), k, .52)
        c.tone += np.where(k, (n - .5) * .3 + .10 * t, 0)
        c.tone[np.abs(x) < .035] -= .16
        c.tone += .10 * (1 - np.abs(x)) - .10 * smoothstep(.30, 0, t)
        c.fill(KIN, (np.abs(x) > .90) & (t > .14), .60)
        c.edge = 0
    G = []
    for i in range(9):
        t = 1 - i / 8
        w = 27 * (math.sin(math.pi * min(1, .16 + .84 * t) ** 1.12) ** .72 if t < 1 else .02) * (1 if t > .02 else .9)
        z0 = -13 * math.sin(t * math.pi * .72) + 16 * max(0, t - .62) ** 1.5 * -1.6
        G.append([V(-x * w, 84 * t - 5 * x * x * t, z0 + 9 * x * x * (.35 + .65 * math.sin(math.pi * t))) for x in np.linspace(-1, 1, 7)])
    b.surface(np.array(G), hana(), two_sided=True)
    return m


HASHIRA_L = 150.0


def tou_shinbashira():
    """心柱と相輪。原点=柱の下の切り口、上へ 150px の柱、その上に相輪（骨 sourin）"""
    m = Model('jutsu/tou_shinbashira', density=1.4, seed=93, max_size=512)
    m.bone('root', None, (0, 0, 0))
    b = m.bone('hashira', 'root', (0, 0, 0))
    L = HASHIRA_L
    b.lathe([(7.4, L), (7.8, L * .75), (8.4, L * .5), (9.0, L * .25), (9.4, 2.0), (8.4, 0)], nata(.54, 3, .9), segs=8, smooth=False, caps=(P.flat(SHIRA, .5), False))

    @layer
    def kiriguchi(c):
        """下の切り口: 年輪と、墨の十字"""
        x, z = c.P[..., 0], c.P[..., 2]
        d = np.hypot(x * 1.04 + .5, z - .4) + (noise(np.stack([np.arctan2(z, x) * 1.4, x * 0, x * 0], -1), 1, c.seed) - .5) * .9
        c.base(SHIRA, .60)
        c.tone += np.where((d * .85) % 1 < .34, -.26, .05) - .16 * smoothstep(6.5, 8.4, d)
        c.fill((0x0C0806, 0x20140E, 0x4A3020), (np.minimum(np.abs(x), np.abs(z)) < .55) & (d < 7), .3)
        c.edge = 1.2
    ring = [V(-8.4 * math.sin(a), 0, -8.4 * math.cos(a)) for a in np.linspace(0, 2 * math.pi, 9)]
    b._disc(np.array(ring), kiriguchi(), flip=True, density=2.4)
    for y, r in ((9, 9.6), (15, 9.5), (62, 8.9), (112, 8.3)):
        b.lathe([(r - .8, y + 2), (r, y + 1.6), (r, y - 1.6), (r - .8, y - 2)], P.steel('tetsu', tone=.42), segs=8, smooth=False)
    b.torus((0, 26, 0), 9.6, 1.9, P.rope('wara', pitch=1.4), segs=12, ring=5, axis='y', density=1)
    b.torus((0, 29.4, 0), 9.4, 1.7, P.rope('wara', pitch=1.4, seed=3), segs=12, ring=5, axis='y', density=1)
    for i in range(4):
        a = math.radians(45 + 90 * i)
        x, z = math.sin(a) * 10.6, math.cos(a) * 10.6
        g = m.bone(f'shide_{i}', 'hashira', (x, 25, z), dyn=dict(stiff=.16, damp=.86, grav=.20, drag=.8, limit=[70, 20, 60]))
        o = V(math.cos(a), 0, -math.sin(a))
        p = V(x, 25, z)
        for q in range(3):
            s0 = p + o * (-1.6 + 1.9 * (q % 2)) + V(0, -5.2 * q, 0)
            g.surface([[s0 - o * 1.7, s0 + o * 1.7], [s0 - o * 1.7 + V(0, -6, 0), s0 + o * 1.7 + V(0, -6, 0)]], P.flat((0xB0A894, 0xF4EEDC, 0xFFFFFF), .6), density=1)
    s = m.bone('sourin', 'root', (0, L, 0))
    KM = lambda t=.56: haku(t)
    s.taper((-9, L - 2, -9), (9, L + 5, 9), P.flat(KARA, .52) + P.line(y=L + 3.4), top=(.86, .86), faces='nsewu')
    s.lathe([(1.5, L + 13), (6.4, L + 11), (8, L + 7.4), (8, L + 5)], P.flat(KARA, .60), segs=10)
    s.lathe([(8.6, L + 16.2), (5.2, L + 13.8), (2.4, L + 12.6)], KM(.58), segs=10, two_sided=True)
    s.lathe([(1.3, L + 74), (1.6, L + 40), (2.0, L + 12)], P.flat(KARA, .46), segs=6)
    for i in range(9):
        y, R_ = L + 19.5 + 4.6 * i, 8.4 - .46 * i
        s.torus((0, y, 0), R_, .95, KM(.60 - .02 * (i % 2)), segs=12, ring=4, axis='y')
        for a in (0, 90):
            s.cbox((0, y, 0), (R_ * 2, .8, .8), P.flat(KARA, .5), faces='nsud', rot=(0, a + 45, 0))
    # 水煙: 透かしの炎
    fl = [(1.4, 0), (4.2, 1.0), (8.2, 4.4), (7.0, 5.2), (9.4, 9.0), (6.8, 8.8), (7.2, 13.2), (4.2, 11.4), (2.2, 16.0), (1.2, 14)]
    for a in range(4):
        yy = L + 60
        g = np.array([[V(0, yy + fy, -1.2), V(0, yy + fy, -fx)] for fx, fy in [(1.4, 16), (2.2, 15.6), (4.2, 11.4), (7.2, 13.0), (6.8, 8.8), (9.4, 8.6), (7.0, 5.2), (8.2, 4.4), (4.2, 1.0), (1.4, 0)]])
        s.surface(g, KM(.66), smooth=False, rot=(0, 90 * a, 0), pivot=(0, yy, 0), density=2)
    s.lathe([(.3, L + 80), (2.6, L + 77.6), (2.6, L + 75.6), (.8, L + 74)], KM(.62), segs=8)
    s.lathe([(.15, L + 90), (1.6, L + 86.4), (3.0, L + 83.4), (2.2, L + 80.6), (.4, L + 79.8)], KM(.70), segs=8)
    m.locator('saki', 'sourin', (0, L + 86, 0))
    return m


def tou_shinbashira_clips():
    c = Moves('tou_shinbashira/noru', 16, 'hold', (0, 3))
    c.k(0, 'linear', sourin_pos=(0, 150, 0), sourin=(0, 300, 0), sourin_scl=(.02, .02, .02)).k(2.4, 'out_quad', sourin_scl=(1, 1, 1)).k(5, 'in_cubic', sourin_pos=(0, 0, 0), sourin=(0, 0, 0)).k(6, 'out_quad', sourin_pos=(0, 3, 0)).k(7.2, 'in_quad', sourin_pos=(0, 0, 0)).k(16, sourin_pos=(0, 0, 0))
    return [c]


# ---------------------------------------------------------------- 高下駄
KIRI = (0x6A4426, 0xD8AC74, 0xFFEFC8)     # 桐の白木


@layer
def masame(c, r=KIRI, tone=.56, axis='v', seed=0, yake=0.0):
    """柾目: まっすぐで細い木目。yake=下の端の焼き印の濃さ"""
    a, b = (c.V * c.hpx, c.U * c.wpx) if axis == 'v' else (c.U * c.wpx, c.V * c.hpx)
    c.base(r, tone)
    n = noise(np.stack([b * .9, a * .05, a * 0 + seed], -1), 1, c.seed_mat + seed)
    c.tone += (np.abs((n * 5) % 1 - .5) - .25) * .42
    if yake:
        c.tone -= yake * smoothstep(.55, 1, c.V)
    c.edge = 1.0


def takageta():
    """一本歯の下駄の台と鼻緒。原点=足の裏の真ん中（台の上の面）、前は -Z。歯は別の模型"""
    m = Model('jutsu/takageta', density=2, seed=96, max_size=128)
    b = m.bone('root', None, (0, 0, 0))
    ki = masame(axis='u')
    b.taper((-2.9, -1.7, -5.6), (2.9, 0, 4.6), masame(axis='v', tone=.60), top=(1, 1), bottom=(.84, .84))
    b.taper((-2.4, -3.0, -1.5), (2.4, -1.5, 1.5), ki, top=(1, 1), bottom=(1.06, 1.1))
    O = urushi(SHU, .56, 2, 0, .6)
    for s in (1, -1):
        b.tube([(0, .0, -3.4), (s * 1.3, 1.5, -2.2), (s * 2.6, 1.5, .2), (s * 2.6, -.2, 2.2)], .52, O, segs=5, n=6)
    b.cbox((0, .5, -3.5), (.9, 1.5, .9), P.flat(KURO, .5))
    # 台の横に漆の一筋
    for s in (1, -1):
        b.cbox((s * 2.78, -.9, -.5), (.30, .5, 8.6), P.flat(SHU, .55))
    return m


def takageta_ha():
    """入れ子の歯の一節。原点=上の端、下へ 9px。継ぎ目に朱の帯。下駄の下にも、地から起きる輪にも使う"""
    m = Model('jutsu/takageta_ha', density=2, seed=97, max_size=128)
    b = m.bone('root', None, (0, 0, 0))
    b.taper((-2.5, -9, -1.25), (2.5, 0, 1.25), masame(axis='v', tone=.54, yake=.16), top=(.96, .92), bottom=(1.04, 1.06))
    b.box((-2.75, -8.9, -1.5), (2.75, -7.5, 1.5), P.flat(SHU, .54) + P.line(y=-8.2))
    b.box((-2.62, -1.0, -1.38), (2.62, -.4, 1.38), P.flat(KURO, .5))
    return m


MONO = {'takageta': (takageta, lambda: []), 'takageta_ha': (takageta_ha, lambda: []), 'jujishi': (jujishi, jujishi_clips), 'jujishi_ashi': (jujishi_ashi, ashi_clips), 'mokuzou': (mokuzou, mokuzou_clips), 'kodama': (kodama, kodama_clips), 'tou_men': (tou_men, tou_men_clips), 'tou_hanabira': (tou_hanabira, lambda: []), 'tou_shinbashira': (tou_shinbashira, tou_shinbashira_clips)}


def view(name, out, quick=False):
    build, clips = MONO[name]
    m = build()
    if name == 'mokuzou' and quick:      # 殻と厚みを外した姿
        for b in ('kawa_1', 'kawa_2', 'kawa_3'):
            m[b].elems.clear()
    if name == 'kodama':
        for b in ('top_ha', 'top_kinoko') if quick else ('top_hana', 'top_kinoko'):
            m[b].elems.clear()
    m.finish()
    os.makedirs(out, exist_ok=True)
    me = R.Mesh(m)
    lo, hi = R.bounds(me)
    c, r = (lo + hi) / 2, np.linalg.norm(hi - lo) / 2
    d = r / math.tan(math.radians(17)) * .74
    ims = [R.render([(me,)], R.Cam(y, p, d, c, 34), (620, 520), ground=False) for y, p in ((0, 2), (35, 10), (90, 4), (150, 14), (20, -28), (-40, 45))]
    R.grid(ims, 3, f'{out}/{name}_turn.png')
    R.texture_view(m, f'{out}/{name}_tex.png', 1)
    print(name, m.count(), m.size)
    if quick:
        return
    for k in clips():
        js = k.clip()
        n = 8
        ts = [js.length * i / (n if js.to_json()['loop'] == 'loop' else n - 1) for i in range(n)]
        me2, ps, _ = R._frames(me, js, ts)
        R.grid([R.label(R.render([(me2, p)], R.Cam(40, 8, d * 1.1, c, 34), (360, 300), ground=False), f't={t:.1f}', fill=(40, 30, 20)) for t, p in zip(ts, ps)], 4, f'{out}/{name}_{k.path.split("/")[-1]}.png')


def main(a):
    quick = '--quick' in a
    if quick:
        a.remove('--quick')
    out = None
    if '--view' in a:
        i = a.index('--view')
        out = a[i + 1]
        a = a[:i] + a[i + 2:]
    for n in a or list(MONO):
        if out:
            view(n, out, quick)
            continue
        build, clips = MONO[n]
        build().save()
        for c in clips():
            c.clip().save()


if __name__ == '__main__':
    main(sys.argv[1:])
