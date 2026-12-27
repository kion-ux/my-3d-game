"""木遁の模型: 樹獅子（獅子頭・根の足）。固有の色を持つので FxModel#plain で描く。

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


MONO = {'jujishi': (jujishi, jujishi_clips), 'jujishi_ashi': (jujishi_ashi, ashi_clips)}


def view(name, out, quick=False):
    build, clips = MONO[name]
    m = build()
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
