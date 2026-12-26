"""面。木を彫って胡粉と漆を掛けた物。顔の面は骨 men に置き、上げると client/item/soubi/MenClient が頭の横へ回す。
彫りは「正面から見た高さ」の関数(relief)で作る。座標は頭の px（足元が原点、目は y=27.5 x=±2、前は -Z）。"""
import math

import numpy as np

from ..model import V
from ..paint import *
from ..paint import rgb
from .soubi_kit import P, wear

P.PALETTE['gofun'] = (0x8E8494, 0xDDD5CC, 0xFFFDF4)      # 胡粉の白
P.PALETTE['bengara'] = (0x4A0F14, 0x9C2A22, 0xE07050)      # 弁柄の赤
P.PALETTE['nikuiro'] = (0x8A5A4A, 0xD9A583, 0xFBE3C4)      # 肉色の胡粉
P.PALETTE['furuki'] = (0x6A4C34, 0xC29C6C, 0xF0DDB0)       # 古びた檜の肌
P.PALETTE['zouge'] = (0x6E5A48, 0xCDB993, 0xFBF3DA)        # 象牙

US = (1, .95, .84, .70, .56, .42, .30, .18, .07)
US = US + (0,) + tuple(-u for u in US[::-1])


# ---- 彫り -------------------------------------------------------------------
def g(x, y, cx, cy, rx, ry, h, p=2.0):
    """なだらかな盛り上がり"""
    return h * np.exp(-(np.abs((x - cx) / rx) ** p + np.abs((y - cy) / ry) ** p))


def two(x, y, cx, cy, rx, ry, h, p=2.0):
    return g(np.abs(x), y, cx, cy, rx, ry, h, p)


def seg(x, y, a, b):
    """線分までの距離と、線分上の位置(0..1)"""
    ax, ay, bx, by = *a, *b
    dx, dy = bx - ax, by - ay
    t = np.clip(((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy + 1e-9), 0, 1)
    return np.hypot(x - ax - t * dx, y - ay - t * dy), t


def ridge(x, y, a, b, w, h):
    d, _ = seg(x, y, a, b)
    return h * np.exp(-(d / w) ** 2)


def stroke(x, y, pts, w0, w1=None):
    """筆の線。pts を通り、太さが w0→w1"""
    m = np.zeros(x.shape, bool)
    n = len(pts) - 1
    w1 = w0 if w1 is None else w1
    for i in range(n):
        d, t = seg(x, y, pts[i], pts[i + 1])
        m |= d < w0 + (w1 - w0) * (i + t) / n
    return m


def shell(b, half, top, bot, relief, mat, vs=None, base=4.62, bulge=.75, sag=1.0, thick=.34, inner='furuki', us=US, name='men', smooth=True):
    """面の本体。half(v)=高さごとの半幅、relief(x,y)=彫りの高さ。表・裏・縁を作る"""
    vs = np.linspace(0, 1, 15) if vs is None else np.asarray(vs)
    front, back = [], []
    for v in vs:
        y = top + (bot - top) * v
        w = half(v)
        row, rb = [], []
        for u in us:
            x = u * w
            e = max(abs(u) ** 3.2, abs(2 * v - 1) ** 5)
            z = base + bulge * (1 - e) + float(relief(np.float64(x), np.float64(y))) * (1 - max(abs(u) ** 9, abs(2 * v - 1) ** 14)) - sag * .0
            row.append((x, y, -z))
            rb.append((x * .97, y, -min(z - thick, base + bulge * (1 - e) * .8)))
        front.append(row)
        back.append(rb)
    f, k = np.array(front), np.array(back)
    b.surface(f, mat, smooth=smooth, two_sided=False, name=name)
    b.surface(k[:, ::-1], wood(inner, tone=.30), smooth=False, two_sided=False, density=2, name=name + '_ura')
    # 縁の木口
    ring = [(i, 0) for i in range(len(vs))] + [(len(vs) - 1, j) for j in range(1, len(us))] + [(i, len(us) - 1) for i in range(len(vs) - 2, -1, -1)] + [(0, j) for j in range(len(us) - 2, -1, -1)]
    fr, bk = np.array([f[i, j] for i, j in ring]), np.array([k[i, j] for i, j in ring])
    b.surface([bk, fr], wood(inner, tone=.42), smooth=False, two_sided=True, density=3, name=name + '_fuchi')
    return f


def at(relief, x, y, base=4.62, bulge=.75):
    """彫りの表の奥行(z)。目や角を載せる位置決めに"""
    return -(base + bulge * .8 + float(relief(np.float64(x), np.float64(y))))


# ---- 漆と時代 ---------------------------------------------------------------
def urushi(r, tone=.50, gloss=.20, seed=0, aged=.5):
    """塗り。面に沿った柔らかな照りと、筆むら、時代の擦れ"""
    def fn(c):
        c.base(r, tone)
        n = c.n3(.45, seed, 3)
        c.tone += (n - .5) * .13 * aged
        c.tone += (c.n3(2.6, seed + 4, 1) - .5) * .05
        up = np.clip(c.N[..., 1] if hasattr(c, 'N') and c.N is not None else 0, -1, 1)
        c.tone += up * gloss
        c.edge = .08
    return L(fn)


def crack(paths, w=.07, r='kuri', light=.10):
    """漆の罅。細い暗線の片側に光"""
    def fn(c):
        x, y = c.P[..., 0], c.P[..., 1]
        for p in paths:
            m = stroke(x, y, p, w, w * .5)
            c.fill(r, m, .16)
            c.tone[stroke(x + .16, y - .14, p, w, w * .4) & ~m] += light
    return L(fn)


def draw(fn):
    return L(lambda c: fn(c, c.P[..., 0], c.P[..., 1]))


def himo(k, y=28.7, r='bengara', tint=None, tassel=True, at_z=-.6, fusa=None):
    """面を留める紐。頭をひと巻きし、耳のうしろで結んで房を垂らす"""
    k.wrap('head', y, y + .5, rope(r, pitch=.9, along='x'), .66, faces='nsew', name='himo')
    h = k.m['head']
    for s, n in ((1, 'a'), (-1, 'b')):
        h.torus((s * 4.86, y + .25, at_z), .42, .17, rope(r, pitch=.7), segs=8, ring=4, axis='x', name='musubi')
        h.box((s * 4.62, y - .15, at_z - .3), (s * 5.05, y + .55, at_z + .3), rope(r, pitch=.7), name='musubi')
        if tassel:
            k.tassel(f'fusa_{n}', 'head', (s * 4.95, y - .05, at_z + (.0 if s > 0 else .2)), 2.0, .40, mat=fusa or r, cord=1.5 if s > 0 else 2.1)


def men(k):
    return k.m.bone('men', 'head', (0, 28, 0))


def eyes(c, x, y, pts, r='sumi', w=.0):
    """左右対称に多角形を塗る（|x| で評価）"""
    ax = np.abs(x)
    m = np.ones(x.shape, bool)
    n = len(pts)
    for i in range(n):
        (x0, y0), (x1, y1) = pts[i], pts[(i + 1) % n]
        m &= (x1 - x0) * (y - y0) - (y1 - y0) * (ax - x0) >= -w
    return m


def lit(c, m, col, a=1.0):
    c.glow[m] = rgb(col)
    c.ga[m] = a


# ---- 狐面 -------------------------------------------------------------------
@wear('kitsune_men', density=5, max_size=1024)
def kitsune_men(k):
    """狐面。白い胡粉に弁柄の隈取り。額に火の紋、耳の内は朱、口もとだけが笑っている"""
    b = men(k)

    def rel(x, y):
        r = g(x, y, 0, 25.9, 1.45, 1.5, 2.5, 2.4) + g(x, y, 0, 27.6, .95, 2.4, 1.15)            # 鼻面と鼻筋
        r += two(x, y, 2.75, 26.4, 1.5, 1.1, .62) + two(x, y, 2.3, 29.3, 1.8, .8, .55) - two(x, y, 2.15, 27.75, 1.0, .55, .70)
        return r - g(x, y, 0, 24.75, 2.0, .35, .75) + g(x, y, 0, 24.1, .9, .6, .85) + g(x, y, 0, 30.4, 1.2, 1.4, .3)

    def half(v):
        return float(np.interp(v, [0, .08, .25, .45, .62, .78, .92, 1], [3.1, 4.05, 4.45, 4.35, 3.75, 2.65, 1.6, 1.0]))

    def paint(c, x, y):
        ax = np.abs(x)
        c.tone += .08 * np.clip((y - 25) / 6, 0, 1)
        # 目: 吊った細い目。周りに朱、目尻が跳ねる
        kuma = stroke(ax, y, [(1.05, 27.05), (2.0, 27.75), (3.1, 28.55), (3.75, 29.45)], .50, .22)
        c.fill('bengara', kuma, .52)
        eye = eyes(c, x, y, [(.98, 27.18), (2.1, 27.30), (3.15, 28.42), (1.9, 28.02)])
        c.fill('sumi', eye, .14)
        c.fill('kin', stroke(ax, y, [(1.6, 27.62), (2.35, 27.98)], .13) & eye, .74)
        lit(c, stroke(ax, y, [(1.6, 27.62), (2.35, 27.98)], .13) & eye, 0xFFC45A)
        c.fill('sumi', stroke(ax, y, [(.90, 27.10), (1.55, 27.86), (2.4, 28.25), (3.35, 28.75)], .10, .05), .2)
        # 眉・額の火の紋
        c.fill('bengara', stroke(ax, y, [(1.15, 29.55), (1.75, 30.05), (2.35, 29.95)], .30, .12), .5)
        for q, w0 in (([(0, 29.4), (0, 31.1)], .30), ([(.42, 29.6), (.80, 30.7)], .20)):
            c.fill('bengara', stroke(ax, y, q, w0, .05), .54)
        c.fill('kin', np.hypot(x, y - 29.1) < .26, .62)
        # 鼻と口、頬の髭
        c.fill('sumi', (ax < .55 - (25.95 - y) * .5) & (y < 26.35) & (y > 25.55), .22)
        c.fill('sumi', stroke(ax, y, [(0, 25.6), (0, 25.05), (.75, 24.92), (1.75, 25.45), (2.15, 25.95)], .11, .06), .2)
        c.fill('bengara', stroke(ax, y, [(.2, 24.72), (1.05, 24.80)], .16, .08), .5)
        for i in range(3):
            c.fill('bengara', stroke(ax, y, [(2.15, 26.35 - i * .42), (3.55 - i * .35, 26.75 - i * .62)], .15, .04), .5)
        for i in range(3):
            c.fill('sumi', np.hypot(ax - 1.25 - .32 * (i % 2), y - 25.85 + i * .22) < .10, .3)
    shell(b, half, 31.6, 23.6, rel, urushi('gofun', .60, .16, 3) + crack([[(-2.9, 31.0), (-2.4, 30.2), (-2.65, 29.7), (-2.1, 29.1)], [(3.2, 26.3), (2.7, 25.9), (2.8, 25.5)], [(-3.6, 27.2), (-3.1, 26.9)]]) + draw(paint))
    for s in (1, -1):
        # 耳: 表は胡粉、内は朱
        o = V(s * 2.75, 31.0, -4.75)
        tip = V(s * 3.75, 35.2, -4.55)
        gd = [[tip, tip], [o * .42 + tip * .58 + V(s * -.70, 0, -.10), o * .42 + tip * .58 + V(s * .62, 0, .25)], [o + V(s * -1.45, .15, -.30), o + V(s * 1.45, -.45, .55)]]
        gd = [r[::-1] if s > 0 else r for r in gd]
        b.surface(gd, urushi('gofun', .60, .1, 5) + draw(lambda c, x, y: (c.fill('bengara', (np.abs(c.s) < c.wpx * (.34 - .10 * (1 - c.t / c.hpx))) & (c.t > .9) & (c.t < c.hpx - .7), .46), c.fill('sumi', c.t < .7, .3))), smooth=False, two_sided=False, name='mimi')
        b.surface([r[::-1] for r in np.array(gd) + V(0, 0, .42)], urushi('gofun', .42, .1, 6), smooth=False, two_sided=False, name='mimi_ura')
        for a, q in (([gd[0][0], gd[1][0], gd[2][0]], 0), ([gd[0][1], gd[1][1], gd[2][1]], 1)):
            b.surface([[V(p), V(p) + V(0, 0, .42)] for p in a], urushi('gofun', .5), smooth=False, name='mimi_fuchi')
    himo(k)
    for s in (1, -1):
        k.m['head'].lathe([(.10, .36), (.34, .12), (.38, -.12), (.22, -.36)], gold(), center=(s * 4.95, 27.2, -.6), segs=6, smooth=False, name='suzu')


# ---- 鬼面 -------------------------------------------------------------------
@wear('oni_men', density=5, max_size=1024)
def oni_men(k):
    """鬼面。弁柄の漆に、金の目。二本の角は象牙、牙は上下で四本。額に古い刀傷"""
    b = men(k)

    def rel(x, y):
        r = g(x, y, 0, 26.75, 1.05, .85, 1.75) + g(x, y, 0, 28.0, .6, 1.3, .85) + two(x, y, .95, 26.55, .55, .5, .62)     # 鼻と小鼻
        r += ridge(np.abs(x), y, (.75, 28.55), (2.9, 29.75), .62, 1.55) + g(x, y, 0, 28.95, .55, .55, .7)          # 怒り眉
        r += two(x, y, 2.75, 26.55, 1.15, .75, 1.05) - two(x, y, 1.95, 27.75, .95, .60, .75)
        r += ridge(np.abs(x), y, (1.25, 26.3), (2.45, 24.7), .38, .55) + g(x, y, 0, 25.65, 2.0, .35, .65) - g(x, y, 0, 24.75, 1.8, .55, .95)
        return r + g(x, y, 0, 23.65, 1.7, .55, 1.15) + two(x, y, 1.6, 30.8, 1.0, .8, .75)

    def half(v):
        return float(np.interp(v, [0, .1, .3, .55, .75, .9, 1], [3.6, 4.3, 4.65, 4.6, 4.3, 3.4, 2.5]))

    def paint(c, x, y):
        ax = np.abs(x)
        c.tone += .05 * np.clip((y - 25) / 6, 0, 1)
        c.tone[stroke(ax, y, [(.75, 28.25), (2.0, 28.75), (3.2, 29.35)], .28)] -= .16
        # 眉の毛
        mayu = stroke(ax, y, [(.85, 28.8), (1.9, 29.35), (3.0, 30.05)], .34, .16)
        c.fill('sumi', mayu, .30)
        c.tone[mayu & ((np.floor((ax * 1.3 + y * 3.1) * 2) % 2) == 0)] += .14
        # 金の眼
        eye = np.hypot((ax - 1.95) / 1.02, (y - 27.72 - (ax - 1.95) * .28) / .52) < 1
        c.fill('sumi', np.hypot((ax - 1.95) / 1.28, (y - 27.74 - (ax - 1.95) * .28) / .74) < 1, .16)
        c.fill('kin', eye, .60)
        c.tone[eye & (y > 27.95)] -= .16
        lit(c, eye, 0xFFB038)
        pu = np.hypot(ax - 1.72, y - 27.66) < .27
        c.fill('sumi', pu, .06)
        c.ga[pu] = 0
        # 口: 牙の奥は暗く、舌の赤
        mouth = np.hypot(x / 2.25, (y - 24.92 - .10 * ax) / .62) < 1
        c.fill('sumi', mouth, .10)
        c.fill('bengara', mouth & (y < 24.72) & (ax < 1.1), .36)
        teeth = mouth & (y > 25.05 + .1 * ax) & (ax < 1.75)
        c.fill('zouge', teeth, .58)
        c.fill('sumi', teeth & (np.floor(ax / .42 + .5) % 1 == 0) & (np.abs(ax / .42 - np.round(ax / .42)) < .16), .2)
        c.fill('sumi', two(x, y, .95, 26.32, .26, .16, 1) > .45, .12)
        # 頬と額の皺
        for q in ([(1.35, 26.6), (2.5, 25.4)], [(3.1, 27.3), (3.9, 27.7)], [(3.0, 26.9), (3.95, 27.0)]):
            c.tone[stroke(ax, y, q, .13, .05)] -= .20
        c.fill('kin', stroke(ax, y, [(1.1, 23.95), (1.9, 24.2)], .12, .05), .5)
    shell(b, half, 32.0, 23.0, rel, urushi('bengara', .47, .26, 11, .8) + crack([[(-1.2, 31.7), (-1.7, 30.6), (-1.5, 30.0), (-2.3, 28.9)], [(3.7, 26.2), (3.2, 25.4), (3.35, 24.9)]], .09) + draw(paint))
    for s in (1, -1):
        b.horn([(s * 2.2, 30.7, -5.1), (s * 3.3, 32.6, -6.1), (s * 3.6, 34.8, -5.6), (s * 2.9, 36.6, -4.4)], .92,
               L(lambda c: (c.base('zouge', .60), c.tone.__iadd__(np.where((c.t % 1.15) < .24, -.20, 0) - .34 * np.clip(1 - c.t / 1.6, 0, 1) if False else np.where((c.t % 1.15) < .24, -.20, 0)))), segs=7, n=7, smooth=True, name='tsuno')
        b.lathe([(1.02, .35), (1.18, 0), (1.02, -.35)], gold(), center=(s * 2.25, 30.85, -5.2), segs=8, smooth=False, name='tsuno_wa')
        for x, y0, y1 in ((1.62, 25.35, 24.05), (1.12, 24.2, 25.25)):
            b.horn([(s * x, y0, -5.75), (s * (x + .08), (y0 + y1) / 2, -6.15), (s * (x + .02), y1, -6.0)], .26, flat('zouge', .66), segs=5, n=3, name='kiba')
        # 頭の横に逆立つ黒髪
        for i, (x, y, l) in enumerate(((3.9, 31.2, 2.2), (4.4, 29.9, 1.9), (4.55, 28.6, 1.5))):
            b.petal((s * x, y, -4.4), (s * (x + l * .62), y + l * .9, -3.4 + .2 * i), .62, hair('sumi', tone=.36, seed=i), normal=(s * .5, 0, -1), n=3, name='kami')
    himo(k, r='kuro', fusa='bengara')


# ---- 天狗面 -----------------------------------------------------------------
@wear('tengu_men', density=5, max_size=1024)
def tengu_men(k):
    """天狗面。長い鼻、白い眉と髭。額に小さな頭襟を結ぶ"""
    b = men(k)

    def rel(x, y):
        r = g(x, y, 0, 27.0, .85, .85, 1.2) + g(x, y, 0, 28.3, .55, 1.1, .7) + ridge(np.abs(x), y, (.7, 28.75), (2.9, 29.5), .55, 1.2)
        r += two(x, y, 2.55, 26.5, 1.1, .8, .95) - two(x, y, 1.95, 27.75, .95, .5, .6) + ridge(np.abs(x), y, (1.1, 26.4), (2.2, 25.0), .35, .42)
        return r + g(x, y, 0, 25.35, 1.7, .4, .55) - g(x, y, 0, 24.75, 1.5, .28, .5) + g(x, y, 0, 24.0, 1.2, .6, .8)

    def half(v):
        return float(np.interp(v, [0, .1, .3, .55, .75, .9, 1], [3.5, 4.15, 4.5, 4.4, 3.95, 3.0, 2.1]))

    def paint(c, x, y):
        ax = np.abs(x)
        eye = np.hypot((ax - 1.95) / .92, (y - 27.72 - (ax - 1.95) * .20) / .40) < 1
        c.fill('sumi', np.hypot((ax - 1.95) / 1.12, (y - 27.74 - (ax - 1.95) * .2) / .60) < 1, .18)
        c.fill('kin', eye, .66)
        c.fill('sumi', np.hypot(ax - 1.8, y - 27.68) < .25, .08)
        c.fill('bengara', np.hypot(x / 1.55, (y - 24.95 - .06 * ax) / .30) < 1, .22)
        c.fill('sumi', stroke(ax, y, [(0, 24.98), (1.6, 25.12), (2.0, 24.8)], .09, .05), .15)
        for q in ([(0.5, 29.9), (1.6, 30.25), (2.7, 30.0)], [(.4, 30.5), (1.5, 30.85), (2.4, 30.7)], [(1.15, 26.5), (2.3, 25.2)], [(3.0, 27.2), (3.9, 27.45)]):
            c.tone[stroke(ax, y, q, .12, .05)] -= .18
        c.tone[g(ax, y, 2.6, 26.6, 1.0, .7, 1) > .5] += .05
    shell(b, half, 31.9, 23.2, rel, urushi('shu', .50, .28, 21, .7) + crack([[(2.6, 31.4), (2.2, 30.6), (2.5, 30.1)], [(-3.4, 25.9), (-2.9, 25.5), (-3.0, 24.9)]]) + draw(paint))
    b.tube([(0, 27.05, -5.9), (0, 27.0, -7.6), (0, 27.35, -9.6), (0, 28.0, -11.4)], [.98, .80, .72, .86, .30], urushi('shu', .54, .25, 23), segs=9, n=8, smooth=True, name='hana')
    fr = fur('shiro', tone=.62, length=1.2)
    for s in (1, -1):
        for i, (x, y, l) in enumerate(((.95, 29.0, 1.5), (1.75, 29.35, 2.0), (2.6, 29.75, 2.5))):
            b.petal((s * x, y, -6.4 + .25 * i), (s * (x + l * .75), y + l * .72, -6.0 + .6 * i), .85, hair('shiro', tone=.62, seed=i), normal=(s * .25, .1, -1), n=3, curl=.3, name='mayu')
        b.petal((s * .25, 25.75, -6.0), (s * 2.6, 24.4, -5.7), .8, hair('shiro', tone=.60, seed=7), normal=(0, .2, -1), n=3, curl=-.2, name='hige')
    for i, (x, l) in enumerate(((0, 3.6), (.95, 2.9), (-.95, 2.9))):
        bs = k.m.chain(f'hige{i}', 'men', [V(x, 23.9, -5.4 + abs(x) * .3), V(x * 1.1, 23.9 - l * .5, -5.7 + abs(x) * .3), V(x * 1.05, 23.9 - l, -5.5)], 'hair')
        for j, q in enumerate(bs):
            a, e = V(x * (1 + .05 * j), 23.95 - l * .5 * j, -5.45), V(x * (1 + .05 * j), 23.9 - l * .5 * (j + 1), -5.55)
            w0, w1 = (.75, .62) if j == 0 else (.62, .06)
            for dz, r in ((0, .62), (.28, .50)):
                q.surface([[a + V(w0, 0, dz), a + V(-w0, 0, dz)], [e + V(w1, 0, dz), e + V(-w1, 0, dz)]], hair('shiro', tone=r, seed=i * 3 + j), smooth=False, name='hige')
    # 頭襟
    h = k.m['head']
    h.lathe([(.05, 1.35), (.75, 1.15), (1.25, .35), (1.42, -.35)], urushi('kurourushi', .46, .3, 3) + L(lambda c: c.tone.__iadd__(np.where((c.si % max(1, c.w // 6)) == 0, -.2, 0))), center=(0, 32.2, -4.2), segs=6, square=.1, smooth=False, name='tokin')
    himo(k, 31.4, r='shiro', tassel=False)
    himo(k, 28.5, r='kin', fusa='shiro')


# ---- 翁面 -------------------------------------------------------------------
@wear('okina_men', density=5, max_size=1024)
def okina_men(k):
    """翁面。切り離した顎を紐で吊り、眉は綿、長い白髭。笑った目の皺に、いく百の祭りの煤"""
    b = men(k)

    def rel(x, y):
        r = g(x, y, 0, 26.7, .85, .75, 1.45) + g(x, y, 0, 27.9, .5, 1.2, .7) + two(x, y, .72, 26.45, .42, .4, .4)
        r += two(x, y, 2.55, 26.35, 1.25, .95, 1.15) + two(x, y, 2.0, 28.9, 1.2, .5, .5) - two(x, y, 2.0, 27.75, .95, .42, .45)
        return r + g(x, y, 0, 25.45, 1.6, .4, .5) + g(x, y, 0, 30.6, 2.6, 1.2, .55)

    def half(v):
        return float(np.interp(v, [0, .1, .35, .62, .82, 1], [3.3, 4.05, 4.45, 4.4, 4.0, 3.5]))

    def paint(c, x, y):
        ax = np.abs(x)
        c.tone += .16 * (c.n3(.7, 33, 3) - .55)
        # 笑う目
        c.fill('sumi', stroke(ax, y, [(1.0, 27.45), (1.55, 27.92), (2.2, 27.98), (2.95, 27.40)], .17, .10), .12)
        for i in range(4):
            c.tone[stroke(ax, y, [(3.0, 27.45 - i * .10), (3.75, 27.95 - i * .42), (4.2, 28.0 - i * .62)], .10, .05)] -= .24
        for i in range(4):
            yy = 29.35 + i * .52
            c.tone[stroke(ax, y, [(0, yy - .12), (1.2, yy + .16), (2.4, yy + .02), (3.3 - i * .15, yy - .4)], .11, .05)] -= .22
            c.tone[stroke(ax, y - .16, [(0, yy - .12), (1.2, yy + .16), (2.4, yy + .02), (3.3 - i * .15, yy - .4)], .08, .03)] += .10
        for q in ([(1.0, 26.45), (1.75, 25.6), (1.85, 24.9)], [(1.5, 26.75), (2.6, 25.45), (2.75, 24.8)], [(1.3, 27.05), (2.4, 26.95), (3.3, 26.3)]):
            c.tone[stroke(ax, y, q, .13, .06)] -= .22
        c.fill('bengara', stroke(ax, y, [(0, 25.02), (1.0, 25.12), (1.7, 25.5)], .17, .08), .36)
        c.fill('sumi', stroke(ax, y, [(0, 24.82), (1.1, 24.92), (1.9, 25.35)], .10, .05), .14)
        c.fill('sumi', two(x, y, .62, 26.18, .2, .12, 1) > .5, .2)
    shell(b, half, 32.0, 24.65, rel, urushi('furuki', .60, .2, 31, 1.2) + crack([[(1.0, 31.9), (.7, 30.9), (1.1, 30.2)]], .08) + draw(paint), vs=np.linspace(0, 1, 13))
    # 切り顎。紐の骨で揺れる
    ago = k.m.bone('ago', 'men', (0, 24.6, -4.9), dyn='tassel')

    def rel2(x, y):
        return g(x, y, 0, 23.6, 1.5, .8, .95) + .3
    shell(ago, lambda v: float(np.interp(v, [0, .4, 1], [2.55, 2.5, 1.5])), 24.55, 22.95, rel2, urushi('furuki', .56, .2, 35, 1.2)
          + draw(lambda c, x, y: (c.fill('bengara', stroke(np.abs(x), y, [(0, 24.32), (1.3, 24.42)], .15, .08), .34), c.tone.__isub__(np.where(stroke(np.abs(x), y, [(0, 23.75), (.9, 23.9)], .10), .2, 0)))),
          vs=np.linspace(0, 1, 6), us=(1, .7, .4, 0, -.4, -.7, -1), name='ago')
    for s in (1, -1):
        b.tube([(s * 2.35, 24.95, -5.15), (s * 2.40, 24.2, -5.2)], .11, flat('shiro', .5), segs=4, n=1, name='ago_himo')
        # 綿の眉。筆のように毛先が下へ流れる
        for i, (dx, dy, l) in enumerate(((-.45, .10, 1.25), (.10, .25, 1.55), (.62, .12, 1.45))):
            b.petal((s * (1.95 + dx * .8), 29.75 + dy, -5.35), (s * (1.95 + dx * 1.7), 29.75 + dy - l, -6.35), .95, hair('shiro', tone=.66 - .04 * i, seed=i + 40), normal=(s * .15 * i, .55, -1), n=3, curl=-.35, name='mayu')
    for i, (x, l) in enumerate(((0, 6.4), (.62, 5.4), (-.62, 5.2))):
        n = 3
        bs = k.m.chain(f'hige{i}', 'ago', [V(x, 23.1 - l / n * j, -5.6 + .1 * j) for j in range(n + 1)], 'hair')
        for j, q in enumerate(bs):
            w0, w1 = np.interp([j / n, (j + 1) / n], [0, .4, 1], [.62, .74, .08])
            a, e = V(x, 23.15 - l / n * j, -5.6 + .1 * j), V(x, 23.1 - l / n * (j + 1), -5.5 + .1 * j)
            for dz, t in ((0, .64), (.3, .50)):
                q.surface([[a + V(w0, 0, dz), a + V(-w0, 0, dz)], [e + V(w1, 0, dz), e + V(-w1, 0, dz)]], hair('shiro', tone=t, seed=i * 5 + j), smooth=False, name='hige')
    himo(k, r='murasaki' if 'murasaki' in P.PALETTE else 'ai', fusa='shiro')


# ---- 火男面 -----------------------------------------------------------------
@wear('hyottoko_men', density=5, max_size=1024)
def hyottoko_men(k):
    """火男面。竈の火を吹き続けて、口が曲がったまま戻らなくなった男。豆絞りの手拭いを被る"""
    b = men(k)
    mx, my = 1.05, 25.0      # 尖った口の位置

    def rel(x, y):
        r = g(x, y, 0, 26.9, .75, .65, 1.15) + g(x, y, 0, 27.8, .45, 1.0, .45) + g(x, y, 2.75, 26.3, 1.1, .9, .75) + g(x, y, -2.6, 26.4, 1.35, 1.1, 1.15)
        r += g(x, y, 1.9, 29.25, 1.1, .45, .55) + g(x, y, -1.9, 28.75, 1.1, .45, .75) - two(x, y, 1.95, 27.75, .8, .5, .4)
        return r + g(x, y, mx, my, 1.05, .8, 1.5) + g(x, y, 0, 23.9, 1.2, .55, .5)

    def half(v):
        return float(np.interp(v, [0, .1, .3, .6, .8, .93, 1], [3.5, 4.1, 4.35, 4.4, 3.9, 2.9, 2.1]))

    def paint(c, x, y):
        for s, h in ((-1, .85), (1, .8)):
            c.fill('bengara', (np.hypot((x - s * 2.85) / 1.0, (y - 26.25) / .78) < 1) & ((c.ix + c.iy) % 2 == 0), .60)
            c.fill('bengara', np.hypot((x - s * 2.85) / .7, (y - 26.25) / .52) < 1, .62)
        for x0, r, dy in ((1.95, .78, .10), (-1.95, .56, -.12)):          # 大きさの違うどんぐり眼
            d = np.hypot((x - x0) / r, (y - 27.72 - dy) / (r * .82))
            c.fill('sumi', d < 1.18, .20)
            c.fill('gofun', d < .94, .72)
            c.fill('sumi', np.hypot(x - x0 + .16, y - 27.66 - dy) < r * .42, .08)
            c.fill('gofun', np.hypot(x - x0 - .02, y - 27.86 - dy) < .12, .9)
        c.fill('sumi', stroke(x, y, [(1.1, 29.1), (1.9, 29.75), (2.8, 29.45)], .24, .10), .22)
        c.fill('sumi', stroke(x, y, [(-1.0, 28.65), (-1.9, 28.95), (-2.8, 28.45)], .24, .10), .22)
        c.fill('sumi', np.hypot(x + 1.45, y - 24.75) < .16, .25)
        for q in ([(2.0, 25.9), (2.35, 25.0), (2.0, 24.3)], [(-.2, 25.9), (-.5, 25.2)], [(.2, 24.3), (.9, 24.0)]):
            c.tone[stroke(x, y, q, .12, .05)] -= .20
        for i in range(3):
            c.fill('sumi', stroke(x, y, [(mx - .5 + i * .5, 24.05), (mx - .6 + i * .55, 23.65)], .06), .3)
    shell(b, half, 31.6, 23.3, rel, urushi('nikuiro', .58, .20, 41, .7) + crack([[(-3.0, 30.8), (-2.5, 30.2), (-2.8, 29.6)]]) + draw(paint))
    b.tube([(mx - .05, my, -6.4), (mx + .35, my - .05, -7.6), (mx + .95, my + .12, -8.5)], [.78, .52, .60, .66], urushi('nikuiro', .56, .2, 43) + L(lambda c: c.fill('bengara', c.t > c.hpx - .75, .50)), segs=8, n=5, cap=False, name='kuchi')
    b.lathe([(.62, .06), (.40, 0), (.05, .25)], flat('sumi', .12), center=(mx + .95, my + .12, -8.52), axis='z', segs=8, smooth=False, name='kuchi_oku')
    # 豆絞りの手拭い
    h = k.m['head']

    def mame(c):
        q = 1.45
        a, e = (c.s / q + 40) % 1 - .5, ((c.t / q) + .5 * (np.floor(c.s / q + 40) % 2) + 40) % 1 - .5
        c.fill('ai', np.hypot(a, e) < .27, .46)
    tn = cloth('gofun', fold=.7, weave=.35, tone=.58) + L(mame)
    k.wrap('head', 30.7, 32.0, tn + hem(None, .3, sides='b', delta=.12), .72, faces='nsew', name='tenugui')
    h.taper((-4.7, 32.0, -4.7), (4.7, 33.0, 4.7), tn, top=(.90, .90), faces='nsewu', name='tenugui')
    for s in (1, -1):
        h.taper((s * 4.05, 24.2, -3.0), (s * 4.80, 30.9, 4.6), tn + hem(None, .3, sides='l' if s > 0 else 'r', delta=.12), bottom=(1, .72), faces='nsew', name='tenugui')
        h.box((s * 3.4, 23.2, -3.4), (s * 4.55, 24.5, 1.6), tn, rot=(0, 0, s * 28), name='tenugui')
    h.box((-4.2, 24.6, 4.0), (4.2, 32.0, 4.78), tn, faces='s', name='tenugui')
    h.cbox((0, 22.95, -3.6), (1.5, 1.0, 1.1), tn, name='musubi')
    for s in (1, -1):
        k.tails(f'hashi_{"a" if s > 0 else "b"}', 'head', (s * .55, 22.7, -3.9), (s * .35, -1.05, -.05), 2, .62, cloth('gofun', fold=.6, tone=.58) + L(mame))


# ---- 烏面 -------------------------------------------------------------------
@wear('karasu_men', density=5, max_size=1024)
def karasu_men(k):
    """烏面。黒漆の嘴に金の線。こめかみから濡羽がそそけ立つ"""
    b = men(k)

    def rel(x, y):
        r = g(x, y, 0, 26.6, 1.5, 1.3, 1.5) + g(x, y, 0, 28.4, .8, 1.2, .8) + ridge(np.abs(x), y, (.8, 28.7), (3.4, 29.55), .5, 1.0)
        return r + two(x, y, 2.9, 26.7, 1.0, .9, .45) - two(x, y, 2.1, 27.8, .9, .55, .65)

    def half(v):
        return float(np.interp(v, [0, .12, .35, .6, .82, 1], [3.2, 4.1, 4.55, 4.2, 3.0, 1.9]))

    def paint(c, x, y):
        ax = np.abs(x)
        c.fill('kin', np.hypot(ax - 2.1, y - 27.78) < 1.02, .58)
        c.fill('sumi', np.hypot(ax - 2.1, y - 27.78) < .84, .10)
        c.fill('bengara', np.hypot(ax - 2.05, y - 27.74) < .48, .56)
        lit(c, np.hypot(ax - 2.05, y - 27.74) < .48, 0xFF5A30, .9)
        pu = (np.hypot((ax - 2.0) / .20, (y - 27.74) / .42) < 1)
        c.fill('sumi', pu, .05)
        c.ga[pu] = 0
        c.fill('kin', stroke(ax, y, [(.55, 28.75), (1.9, 29.45), (3.7, 29.95)], .11, .05), .56)
        c.fill('kin', stroke(ax, y, [(0, 30.9), (.5, 30.2), (0, 29.5)], .10), .56)
        c.fill('kin', stroke(ax, y, [(1.5, 25.3), (2.6, 26.1), (3.7, 26.3)], .09, .05), .5)
        k2 = (np.floor(ax * 1.6 + 9) + np.floor(y * 1.6)) % 2 == 0
        c.tone[k2 & (y > 29.8)] += .05
    shell(b, half, 31.7, 24.3, rel, urushi('kurourushi', .46, .30, 51, .8) + crack([[(-2.4, 31.2), (-2.0, 30.5), (-2.3, 30.1)], [(3.0, 25.8), (2.6, 25.4)]], r='kuri', light=.16) + draw(paint), vs=np.linspace(0, 1, 13))
    # 嘴。上下に分かれ、上が鉤に曲がる
    kuchi = urushi('kurourushi', .50, .32, 53)
    up = [[(-1.55, 27.6, -5.6), (0, 28.35, -6.4), (1.55, 27.6, -5.6)], [(-1.15, 27.0, -7.6), (0, 27.75, -8.0), (1.15, 27.0, -7.6)], [(-.66, 26.1, -9.6), (0, 26.75, -9.9), (.66, 26.1, -9.6)], [(-.10, 24.55, -10.9), (0, 24.75, -11.1), (.10, 24.55, -10.9)]]
    lo = [[(-1.55, 26.2, -5.6), (0, 26.0, -5.9), (1.55, 26.2, -5.6)], [(-1.12, 26.1, -7.6), (0, 25.95, -7.6), (1.12, 26.1, -7.6)], [(-.60, 25.6, -9.4), (0, 25.55, -9.4), (.60, 25.6, -9.4)], [(-.08, 24.5, -10.85), (0, 24.5, -10.85), (.08, 24.5, -10.85)]]
    b.surface([r[::-1] for r in up], kuchi + L(lambda c: c.fill('kin', np.abs(c.t - 1.1) < .14, .56)), smooth=False, two_sided=True, name='hashi_ue')
    for s in (0, 2):
        q = [[u[s], l[s]] for u, l in zip(up, lo)]
        b.surface([r if s == 0 else r[::-1] for r in q], kuchi + L(lambda c: c.fill('kin', np.abs(c.s) < .10, .5)), smooth=False, two_sided=True, name='hashi_yoko')
    b.surface(lo, kuchi + tone(-.12), smooth=False, two_sided=True, name='hashi_shita')
    b.surface([r[::-1] for r in np.array(lo)[:3] * V(.86, 1, .97) + V(0, -.62, 0)], kuchi + tone(-.05), smooth=False, two_sided=True, name='hashi_ago')
    fe = feather('nuregarasu', tone=.44, w=1.2, l=1.8)
    for s in (1, -1):
        for i, (x, y, z, l, a) in enumerate(((2.7, 31.2, -4.9, 3.4, 62), (3.5, 30.5, -4.7, 3.8, 44), (4.1, 29.6, -4.5, 3.7, 26), (4.35, 28.6, -4.3, 3.2, 8), (4.2, 27.6, -4.2, 2.6, -12))):
            d = V(s * math.cos(math.radians(a)), math.sin(math.radians(a)), .42)
            b.petal((s * x, y, z), V(s * x, y, z) + d * l, 1.15, feather('nuregarasu', tone=.40 + .04 * (i % 2), w=1.1, l=1.6, seed=i), normal=(s * .45, 0, -1), n=3, curl=.35, name='hane')
    himo(k, r='bengara', fusa='sumi')
