"""七忍夜叉・破軍の名無。目も口も無い白面、どこにでもある旅の合羽、短い直刀。動くまでは、ただの旅の者に見える。
合羽の裏だけが、星空。鞘には六人から預かった六色の紐と、まだ誰にも渡していない白い紐が一本"""
import math

import numpy as np

from ..model import V
from ..paint import *
from ..paint import L
from .people import part
from .people_armor import solo
from .people_yasha import F_, _ring

# 七人の星の色（篠突・大鐘坊・繰音・硯海・玉緒・鉄心・名無）
HOSHI = ('#9FE0FF', '#FFD08A', '#FF9EB8', '#C8B6FF', '#FFA45C', '#A8E8B8', '#F2F6FF')


def yozora(seed=0, tone=.42, y0=6., y1=24.):
    """合羽の裏の星空。上は藍、裾ほど暗い。斜めに天の川が流れ、大小の星が散る"""
    def f(c):
        cloth('#1B2548', fold=.35, weave=.2, seed=seed, tone=tone)(c)
        x, y, z = c.P[..., 0], c.P[..., 1], c.P[..., 2]
        c.tone[:] = np.clip(c.tone + (y - (y0 + y1) / 2) * .008, .16, .8)
        n, n2 = c.n3(.42, 91, 3), c.n3(1.3, 92, 2)
        kawa = np.abs(y - 14.5 - x * .55 + z * .35 + (n - .5) * 5)
        m = kawa < 2.6 - n2 * 1.8
        c.fill('#4A5C9C', m, None)
        c.tone[m] = .40 + (n[m] - .3) * .5
        h = np.sin(np.floor(c.s * 2 + .01) * 12.9898 + np.floor(c.t * 2 + .01) * 78.233 + seed * 37.719) * 43758.5453
        h = h - np.floor(h)
        c.put('#8FA6E8', h > np.where(m, .90, .955))
        c.put('#F4F8FF', h > np.where(m, .965, .986))
    return L(f)


def tabi(seed=0, tone=.5):
    """旅塵にまみれた合羽の表。藍がすっかり抜けた鼠色。裾ほど白く埃を被る"""
    def f(c):
        cloth('c.haori', fold=.55, weave=.22, drape=.75, freq=.40, seed=seed, tone=tone)(c)
        y, n = c.P[..., 1], c.n3(.35, 60, 2)
        c.tone[:] = np.clip(c.tone + np.clip((11 - y) * .020, 0, .15) + (n - .5) * .16, 0, 1)
        # 旅の者の縞。細い二本が、肩から裾まで。洗いざらして、ほとんど見えない
        a = np.degrees(np.arctan2(c.P[..., 0], -c.P[..., 2] / .88)) % 15
        c.tone[(a < 1.3) | (a > 3.0) & (a < 4.0)] += .085
        # 裾に染みた泥と、乾いた水の跡
        q = y + (c.n3(1.2, 71, 2) - .5) * 3.4
        c.tone[(q < 8.4) & (q > 7.7)] -= .12
    return L(f)


@solo('mask/yasha_shiromen', drop=['hair_bangs'])
def m_shiromen(k):
    """白面。目も口も鼻も彫っていない、卵の殻のような一枚。額から顎へゆるく反り、縁だけが薄い。頬に、磨いた跡の光"""
    m, h = k.m, k.m['head']
    b = m.bone('men', 'head', (0, 28.2, -4.4))

    def shiro(c):
        c.base('#F1F2F6', .60)
        x, y = c.P[..., 0], c.P[..., 1]
        n = c.n3(.8, 31, 2)
        # 正面はほとんど陰らない。縁へ向かって、青く沈む
        r = np.hypot(x / 4.3, (y - 28.0) / 4.9)
        c.tone[:] = .66 + (n - .5) * .035 - np.clip(r - .62, 0, 1) * .40
        if c.face == 'n':
            c.tone[np.abs(np.hypot(x - 1.9, (y - 30.4) * .8) - 1.25) < .30] += .07
            c.tone[(np.abs(x) < .32) & (y < 29.4) & (y > 25.4)] += .035
        elif c.face in 'ew':
            c.tone[:] -= .10
    s = L(shiro)
    # 三枚で反りを作る。額・頬・顎
    b.taper((-4.25, 27.2, -5.55), (4.25, 31.0, -4.15), s, top=(.96, .8), density={'n': 5, '*': 2}, name='men')
    b.taper((-4.08, 30.9, -5.42), (4.08, 32.6, -4.15), s, top=(.80, .62), density={'n': 5, '*': 2}, name='men')
    b.taper((-4.25, 24.6, -5.55), (4.25, 27.3, -4.15), s, bottom=(.74, .72), density={'n': 5, '*': 2}, name='men')
    b.taper((-3.1, 23.55, -5.28), (3.1, 24.7, -4.2), s, bottom=(.60, .55), density={'n': 5, '*': 2}, name='men')
    # 罅。はじめは隠れている（見せる側が、面の様子で出す）
    for q, pts in enumerate((((1.2, 32.2), (.5, 30.6), (1.3, 29.2), (.2, 27.6)), ((.2, 27.6), (-1.1, 26.4), (-.6, 25.2), (-1.6, 24.0)), ((.5, 30.6), (-1.0, 30.0), (-2.2, 28.5), (-3.9, 28.2)), ((1.3, 29.2), (2.7, 28.2), (3.0, 26.6), (4.0, 25.9)))):
        w = m.bone(f'ware_{1 if q < 2 else 2}_{q}', 'men', (0, 28, -5.5))
        for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
            w.tube([(x0, y0, -5.60), ((x0 + x1) / 2 + .12, (y0 + y1) / 2, -5.63), (x1, y1, -5.60)], [.11, .15, .10], flat('#1A2140', .5), segs=4, n=3, smooth=False, occlude=False, name='ware')
    # 面の紐。耳の上を回り、後ろで結んで長く垂れる
    for sx in (1, -1):
        b.tube([(sx * 4.2, 28.8, -4.7), (sx * 4.75, 28.9, -2.2), (sx * 4.8, 28.8, 1.6), (sx * 3.3, 28.5, 4.9), (0, 28.3, 5.35)], .20, rope('c.cord', pitch=.55), segs=5, n=9, smooth=False, name='menhimo')
        t = m.bone(f'menhimo_{"r" if sx > 0 else "l"}', 'men', (sx * .3, 28.2, 5.4), dyn=dict(stiff=.10, damp=.83, grav=.7, drag=.7, limit=[70, 40, 60]))
        t.tube([(sx * .2, 28.3, 5.4), (sx * .9, 25.6, 5.9), (sx * .7, 22.6, 5.8), (sx * 1.3, 19.4 - sx, 6.0)], [.20, .19, .18, .16], rope('c.cord', pitch=.55), segs=4, n=7, smooth=False, name='menhimo')
        t.lathe([(.05, -.7), (.34, -.4), (.24, .1), (.05, .2)][::-1], rope('c.cord', pitch=.5), center=(sx * 1.3, 19.4 - sx, 6.0), segs=5, smooth=False, name='fusa')
    b.cbox((0, 28.3, 5.5), (1.0, .7, .55), rope('c.cord', pitch=.5), name='musubi')


@solo('head/yasha_nana', drop=['hair_*', 'topknot*', 'ponytail_1', 'twin_*', 'braid*', 'kanzashi*'])
def h_nana(k):
    """黒髪を首の後ろで一つに束ねる。長い旅で毛先が跳ね、こめかみに一筋の白"""
    h, m = k.m['head'], k.m
    w = lambda s, d=0.: hair('c.hair', tone=.52 - d, seed=s, flow=.3)
    siro = hair('#D8DCE8', tone=.55, seed=9, flow=.3)
    h.taper((-4.4, 30.2, -4.1), (4.4, 33.1, 4.6), {'d': None, '*': w(1)}, top=(.84, .84), shift=(0, .2), name='kami')
    h.taper((-4.5, 23.8, .4), (4.5, 30.6, 4.75), {'u': None, '*': w(2, .03)}, bottom=(.82, .74), name='kami')
    for sx in (1, -1):
        h.taper((3.7, 25.2, -3.3) if sx > 0 else (-4.55, 25.2, -3.3), (4.55, 31.0, 1.0) if sx > 0 else (-3.7, 31.0, 1.0), {'u': None, '*': w(5 + sx, .02) + hole(ragged(2.2, 1.6, 12 + sx))}, bottom=(1, .8), name='kami')
    # 房。頭の丸みに沿って、後ろへ流す
    for j in range(9):
        a = (j - 4) / 4
        h.tube([(a * 3.4, 32.2 - abs(a) * .9, -4.0 + abs(a) * .5), (a * 4.2, 33.6 - abs(a) * 1.3, -1.2), (a * 4.3, 32.6 - abs(a) * 1.2, 2.4), (a * 2.6, 28.8, 5.0)], [.35, .85, .95, .5], w(20 + j, .02 * (j % 3)), segs=5, n=7, smooth=False, name='kami')
    # 額と耳の前へ落ちる毛。面の縁に掛かる
    for sx in (1, -1):
        for q, (x0, x1, y1, r) in enumerate(((.7, 1.9, 29.2, .50), (2.3, 3.9, 27.6, .56), (3.9, 5.0, 23.2, .55))):
            b = m.bone(f'maegami_{"r" if sx > 0 else "l"}{q}', 'head', (sx * x0, 32.4 - q * .5, -4.2 + q * .6), dyn=dict(stiff=.30, damp=.72, grav=.5, drag=.5, limit=[26, 16, 26]))
            mt = siro if (sx > 0 and q == 1) else w(40 + q + sx)
            b.tube([(sx * x0 * .8, 33.3 - q * .5, -2.6 + q * .5), (sx * x0, 33.5 - q * .5, -4.8 + q * .4), (sx * (x0 * .6 + x1 * .4), 32.0 - q * .7, -6.05 + q * .35), (sx * x1, y1, -5.85 + q * .75)], [r, r * 1.3, r, .05], mt, segs=5, n=8, squash=.6, smooth=False, name='maegami')
    # 束ね
    h.lathe([(1.25, .7), (1.5, 0), (1.25, -.7)], rope('c.trim', pitch=.55, along='x'), center=(0, 27.2, 5.2), segs=8, axis='z', smooth=False, name='motoyui')
    pa, P = 'head', [(27.0, 5.6), (22.6, 6.6), (18.2, 6.9), (14.2, 7.1)]
    for i in range(3):
        b = m.bone(f'tabane_{i + 1}', pa, (0, P[i][0], P[i][1]), dyn=dict(stiff=(.20, .14, .10)[i], damp=.80, grav=.6, drag=.55, limit=[(40, 48, 56)[i], 26, 40]))
        pa = b.name
        for j in range(4 if i < 2 else 5):
            a = (j - 1.5) * (.42 if i < 2 else .5)
            y0, z0, y1, z1 = *P[i], *P[i + 1]
            r = (1.0, .95, .75)[i]
            b.tube([(a * (1.4 + i * .2), y0 + .5, z0), (a * (1.9 + i * .3), (y0 + y1) / 2, (z0 + z1) / 2 + .35 * (j % 2)), (a * (1.8 + i * .6), y1 - (.4 if i < 2 else j % 3 * .9), z1)], [r, r * 1.1, r * .85 if i < 2 else .06], w(60 + i * 5 + j), segs=5, n=5, smooth=False, name='tabane')


@part('outer/yasha_hoshigappa', drop=['nawa_ushiro*'])
def x_hoshigappa(k):
    """旅の合羽。表は埃をかぶった鼠色で、擦り切れた裾。裏は一面の星空。立ち止まっていれば、裏は見えない"""
    m = k.m
    k.nomirror = True
    c = m['chest']
    omote, ura = tabi(1), yozora(3)
    # 肩から胸。襟を立てる
    c.surface([_ring(25.4, 3.75, n=20, a0=16, a1=344, d=0), _ring(24.5, 5.3, n=20, a0=14, a1=346, d=0), _ring(22.6, 7.0, n=20, a0=12, a1=348, d=0), _ring(20.0, 8.02, n=20, a0=11, a1=349, jit=1, d=.35)], omote, smooth=False, two_sided=False, name='kata')
    c.surface([_ring(r_[0], r_[1] - .14, n=20, a0=12, a1=348, d=0)[::-1] for r_ in ((25.4, 3.75), (24.5, 5.3), (22.6, 7.0), (20.3, 7.95))], ura, smooth=False, two_sided=False, occlude=False, name='ura')
    eri = [_ring(24.9, 4.4, n=16, a0=26, a1=334, d=0), _ring(26.4, 4.75, z=.92, n=16, a0=34, a1=326, d=0), _ring(27.5, 5.05, z=.92, n=16, a0=44, a1=316, d=0)]
    c.surface(eri, tabi(2, .54) + hem('c.trim', .35, line=False), smooth=False, two_sided=False, name='eri')
    c.surface([[(x * .97, y + .02, z * .97) for x, y, z in r[::-1]] for r in eri], ura, smooth=False, two_sided=False, occlude=False, name='ura')
    # 継ぎ当て。長い旅の跡
    for q, (a, y, s) in enumerate(((58, 21.9, 1.5), (252, 22.0, 1.8), (300, 21.4, 1.3))):
        am = math.radians(a)
        r = 7.32 * F_(am)
        c.cbox((-r * math.sin(am), y, -r * .88 * math.cos(am) + .2), (s, s * .9, .16), cloth('c.cloth2', fold=.2, seed=q) + stitch('c.trim', inset=.2, every=2), rot=(0, -a if a < 180 else 360 - a, 8 * (q - 1)), name='tsugi')
    # 裾 八枚。前は開き、後ろは踵まで。裏の星空が、めくれた時だけ覗く
    cuts = ((12, 52), (52, 94), (94, 136), (136, 180), (180, 224), (224, 266), (266, 308), (308, 348))
    for q, (a0, a1) in enumerate(cuts):
        am = math.radians((a0 + a1) / 2)
        long = (9.4, 8.2, 6.4, 4.6, 4.6, 6.4, 8.2, 9.4)[q]
        px = lambda r, y: V(-r * math.sin(am) * F_(am), y, -r * .88 * math.cos(am) * F_(am) + .2)
        b1 = m.bone(f'gappa_{"abcdefgh"[q]}_1', 'chest', px(7.6, 20.8), dyn=dict(stiff=.24, damp=.76, grav=.5, drag=.60, limit=[44, 12, 34]))
        b2 = m.bone(f'gappa_{"abcdefgh"[q]}_2', b1.name, px(8.2, 14.6), dyn=dict(stiff=.16, damp=.79, grav=.5, drag=.65, limit=[56, 14, 42]))
        g = lambda y, r, j=0, dd=0.: _ring(y, r, n=4, a0=a0 - 1.8, a1=a1 + 1.8, jit=j, d=dd)
        hs = hole(ragged(1.3, 1.5, 90 + q))
        b1.surface([g(20.7, 7.36), g(17.8, 7.95), g(14.4, 8.35)], tabi(4 + q), smooth=False, two_sided=False, name='suso')
        b2.surface([g(14.6, 8.32), g(10.6, 8.7), g(long, 9.2, 1, .5)], tabi(14 + q) + stitch('c.trim', inset=1.9, sides='b', every=2) + hs, smooth=False, two_sided=False, name='suso')
        r = lambda y, rr, j=0, dd=0.: g(y, rr, j, dd)[::-1]
        b1.surface([r(20.7, 7.22), r(17.8, 7.81), r(14.4, 8.21)], yozora(30 + q), smooth=False, two_sided=False, occlude=False, name='ura')
        b2.surface([r(14.6, 8.18), r(10.6, 8.56), r(long + .05, 9.06, 1, .5)], yozora(40 + q) + hs, smooth=False, two_sided=False, occlude=False, name='ura')
    # 襟元の留め紐と、角の小はぜ
    c.tube([(-2.6, 24.6, -4.6), (-.6, 23.9, -5.4), (1.4, 24.2, -5.2), (2.7, 24.7, -4.5)], .22, rope('c.cord', pitch=.5), segs=5, n=7, smooth=False, name='himo')
    c.cbox((-.2, 23.95, -5.5), (.9, .5, .45), bone('c.trim', tone=.55), rot=(0, 0, 12), name='kohaze')


@solo('gear/yasha_nanamusubi')
def g_nanamusubi(k):
    """腰の後ろに横たえた短い直刀の鞘。六色の紐の結び目が六つと、まだ結ばれていない白い紐が一本"""
    m = k.m
    t = m['torso']
    s = m.bone('saya', 'torso', (0, 15.4, 8.4))
    c0, d = V(-.6, 14.4, 9.1), V(math.cos(math.radians(17)), math.sin(math.radians(17)), 0)
    P = lambda u, dy=0., dz=0.: tuple(c0 + d * u + V(0, dy, dz))
    s.tube([P(-9.6), P(-4), P(2), P(6.2)], [.78, .86, .90, .92], lacquer('c.lacquer', tone=.36), segs=6, n=5, squash=.62, smooth=False, name='saya')
    s.tube([P(-10.3), P(-9.4)], [.80, .92], steel('c.metal', tone=.46), segs=6, n=2, squash=.62, smooth=False, name='kojiri')
    s.tube([P(5.8), P(6.7)], [1.02, 1.02], steel('c.metal', tone=.50), segs=6, n=2, squash=.62, smooth=False, name='koiguchi')
    # 帯へ吊る下げ緒
    for u in (-3.2, 3.4):
        s.tube([P(u, .2, -.9), P(u, 1.1, -.2), P(u, .4, .75), P(u, -.8, .3), P(u, -.5, -.9)], .22, rope('c.cord', pitch=.5), segs=4, n=9, smooth=False, name='sageo')
    # 左の肩から右の腰へ、合羽の上を斜めに負う紐
    m['chest'].tube([P(5.2, 0, -.6), (7.6, 17.6, 4.2), (6.6, 19.6, -3.0), (2.4, 21.9, -7.0), (-2.4, 24.2, -5.5), (-4.6, 25.4, -.6), (-5.2, 23.2, 5.4), (-6.6, 17.6, 8.0), P(-6.4, 0, -.6)], [.30] * 9, rope('c.cord', pitch=.6, tone=.44), segs=5, n=26, squash=.7, smooth=False, name='oihimo')
    # 六つの結び目。それぞれの星の色で染めた、違う結び
    for q in range(7):
        u = -8.2 + q * 1.32 + (.9 if q > 2 else 0)
        col, e = rope(HOSHI[q], pitch=.45), P(u, 0, .55)
        if q < 6:
            s.tube([P(u, .6, -.4), P(u, .55, .55), P(u, -.5, .55), P(u, -.6, -.3)], .20, col, segs=4, n=6, smooth=False, name='musubi')
            s.cbox(e, (.62, .55, .42), col, rot=(0, 0, 14 + q * 17), name='musubi')
        b = m.bone(f'himo_{q}', 'saya', e, dyn=dict(stiff=.08, damp=.84, grav=.8, drag=.65, limit=[70, 40, 70]))
        L0 = 3.0 + (q * 7 % 5) * .35 if q < 6 else 7.4
        for j in range(2 if q < 6 else 1):
            x, y, z = e
            sx = (j - .5) * .5 if q < 6 else 0
            b.tube([(x + sx * .3, y, z), (x + sx, y - L0 * .5, z + .35), (x + sx * 1.5, y - L0 + j * .5, z + .25)], [.15, .15, .12], col, segs=4, n=5, smooth=False, name='himo')
    # 柄。抜いている間は消える
    h = m.bone('sword_hilt', 'saya', P(6.8))
    h.tube([P(6.75), P(7.05)], [1.55, 1.55], steel('c.metal', tone=.44), segs=4, n=2, smooth=False, name='tsuba')
    h.tube([P(7.0), P(9), P(11.4)], [.72, .66, .72], rope('c.cord', pitch=.7), segs=6, n=5, squash=.7, smooth=False, name='tsuka')
    h.tube([P(11.3), P(11.9)], [.80, .70], steel('c.metal', tone=.5), segs=6, n=2, squash=.7, smooth=False, name='kashira')
