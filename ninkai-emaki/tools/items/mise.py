"""店の画面の舞台と小道具、くじ巻物、商人の卵。
    python3 tools/items/mise.py [名前…] [--sheet 出力.png]

舞台は部材で書き出し、並べる場所は client/mise/Stage が画面の広さから決める（狭い窓では棚が詰まる）。座標は px(1/16ブロック)、客は +Z から見る。
  kabe 奥の板壁 / tanaita 棚板 / hashira 棚の柱 / dai 勘定台 / mado 丸窓 / soroban 算盤（珠は骨） / bon 銭受け / zeni 銭 / sashi 銭差し / andon / kazari_<商い> 商いごとの飾り（店主の立つ所が原点）
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.dirname(HERE))
from nk.content.mise_mon import mon  # noqa: E402
from nk.model import ASSETS, Model, V  # noqa: E402
from nk.paint import *  # noqa: E402,F403
from nk.paint import layer  # noqa: E402
from souzou import P, brush, icon, stamp_mask  # noqa: E402

STAGE, ITEMS, SHOW = {}, {}, {}
KOGE = (0x1A0F0B, 0x4A2E1E, 0x8A5C38)          # 煤けた柱
TANA = (0x2A1810, 0x6E4527, 0xB07C48)          # 棚板
DAI = (0x2E1A10, 0x7C4E2A, 0xC58F55)           # 使い込んだ勘定台
KURO = (0x0B090F, 0x1D1A24, 0x6A6478)
TAKE = (0x4E4A1E, 0xA59A55, 0xDDD49A)


def stage(fn):
    STAGE[fn.__name__] = fn
    return fn


@layer
def seal(c, name, r, cx, cy, size, tone=.6, only=False, face=None):
    if face is not None and c.face not in tuple(face):
        return
    n = max(8, int(round(size * c.dens)))
    g = mon(name, n)
    x, y = np.floor((c.X - cx + size / 2) * c.dens).astype(int), np.floor((c.Y - cy + size / 2) * c.dens).astype(int)
    ok = (x >= 0) & (y >= 0) & (x < n) & (y < n)
    m = np.zeros_like(ok)
    m[ok] = g[y[ok], x[ok]] > .5
    if only:
        c.a[~m] = 0
    c.fill(r, m, tone)


@layer
def ita(c, r, w=8.0, axis='x', tone=.5, seed=0):
    """板を並べた面。継ぎ目の影と、板ごとの明るさの違い"""
    wood(r, axis=axis, tone=tone, seed=seed)(c)
    q = c.Y if axis == 'x' else c.X
    i = np.floor(q / w)
    c.tone += np.array([0, .07, -.05, .03, -.08, .05, -.02, .06])[(i.astype(int) * 5 + seed) % 8]
    f = q % w
    c.tone[f < .5] -= .24
    c.tone[(f >= .5) & (f < 1.0)] += .07


@layer
def shade(c, top=0.0, bottom=0.0):
    c.tone += top * (1 - c.V) + bottom * c.V


# ---------------------------------------------------------------- 舞台

@stage
def kabe():
    m = Model('mise/kabe', 2)
    b = m.bone('root')
    b.box((-64, 0, -1), (64, 60, 0), {'s': ita(KOGE, 7.5, 'x', .40, 1) + shade(-.10, .02)}, name='ita')
    b.box((-64, 46.5, 0), (64, 49.5, 1.4), {'s': wood(KOGE, axis='x', tone=.56), 'd': wood(KOGE, axis='x', tone=.34)}, name='nageshi')
    return m


@stage
def tanaita():
    """棚板。前の小口に、値札を挟む細い竹"""
    m = Model('mise/tanaita', 2)
    b = m.bone('root')
    b.box((-56, -1.4, 0), (56, 0, 6.6), {'u': wood(TANA, axis='x', tone=.60) + shade(-.28, .05), 's': wood(TANA, axis='x', tone=.64) + hem(None, .4, sides='t', delta=.14), 'd': wood(TANA, axis='x', tone=.3)}, name='ita')
    b.box((-56, -1.15, 6.6), (56, -.55, 6.95), {'s': wood(TAKE, axis='x', tone=.5), 'u': wood(TAKE, axis='x', tone=.6), 'd': wood(TAKE, axis='x', tone=.3)}, name='take')
    return m


@stage
def hashira():
    m = Model('mise/hashira', 2)
    b = m.bone('root')
    b.box((-1.1, 0, 0), (1.1, 60, 7.4), {'s': wood(KOGE, tone=.62) + hem(None, .4, sides='lr', delta=.10), 'e': wood(KOGE, tone=.46), 'w': wood(KOGE, tone=.46)}, name='hashira')
    return m


@stage
def dai():
    """勘定台。手の当たる所ほど飴色に光る"""
    m = Model('mise/dai', 2)
    b = m.bone('root')

    def top(c):
        ita(DAI, 5.6, 'x', .50, 3)(c)
        c.tone += .13 * np.exp(-((c.V - .55) / .28) ** 2) - .10 * (c.V < .04)
        n = noise(np.stack([c.X * .16, c.Y * .5, c.X * 0], -1), 1.0, 7)
        c.tone += (n - .5) * .10
    b.box((-64, -2.2, -8), (64, 0, 9), {'u': top, 's': wood(DAI, axis='x', tone=.6) + hem(None, .5, sides='t', delta=.16), 'n': wood(DAI, axis='x', tone=.3)}, name='ten')
    b.box((-64, -14, 7), (64, -2.2, 8), {'s': ita(KOGE, 6.5, 'y', .46, 2) + shade(-.2, 0)}, name='mae')
    return m


@stage
def shikimono():
    """品を載せて見せる裂。房つき"""
    m = Model('mise/shikimono', 3)
    m.tints['cloth'] = 0x7A2430
    b = m.bone('root')
    b.box((-9, 0, -4.2), (9, .22, 4.2), {'*': cloth('grey', fold=.10, weave=.9, tone=.56) + hem('kin', .5, sides='tblr', line=False)}, tint='cloth', name='nuno')
    for s in (1, -1):
        for i in range(9):
            b.box((s * 9, .02, -3.9 + i * .92), (s * 10.2, .14, -3.55 + i * .92), rope('kin', along='x', pitch=.7), name='fusa')
    return m


@stage
def furoshiki():
    """客の持ち物を広げる大風呂敷。唐草ではなく、墨の流れ紋"""
    m = Model('mise/furoshiki', 2)
    m.tints['cloth'] = 0x2F4A5E
    b = m.bone('root')

    def nagare(c):
        cloth('grey', fold=.22, weave=.8, tone=.52)(c)
        u, v = c.X - c.wpx / 2, c.Y - c.hpx / 2
        for k in range(-7, 8):
            y = v - k * 3.1 - 1.1 * np.sin(u * .34 + k * .9) - .5 * np.sin(u * .9 + k)
            c.tone[(np.abs(y) < .34) & (np.sin(u * .21 + k * 2.1) > -.35)] += .16
        hem(None, .9, sides='tblr', delta=.18, line=False)(c)
    n = 9
    b.surface([[(-26 + 52 * i / 12, .18 + .10 * math.sin(i * 1.7 + j), -7.8 + 15.4 * j / (n - 1)) for i in range(13)] for j in range(n)], nagare, tint='cloth', smooth=True, name='nuno')
    return m


@stage
def mado():
    """丸窓。骨と、向こうの灯りを透かす紙"""
    m = Model('mise/mado', 2)
    b = m.bone('root')

    def kami(c):
        paper('washi', tone=.66)(c)
        u, v = c.X - c.wpx / 2, c.Y - c.hpx / 2
        r = np.hypot(u, v)
        # 竹の影
        for k, (x, s) in enumerate(((-6.0, .10), (-3.2, -.06), (5.0, .08))):
            c.tone[np.abs(u - x - v * s) < .5] -= .20
            for j in range(4):
                yy = -8 + j * 4.6 + k
                w = (np.abs((v - yy) - (u - x) * (.5 if j % 2 else -.45)) < .55 * (1 - np.abs(u - x) / 5)) & (np.abs(u - x) < 5)
                c.tone[w] -= .22
        c.glow[:] = rgb(0xFFD9A0)
        c.ga[:] = np.clip(.62 - r * .018, .2, .62)
        c.a[r > 12.6] = 0
    b.surface([[(-13, 13, .2), (13, 13, .2)], [(-13, -13, .2), (13, -13, .2)]], kami, smooth=False, two_sided=False, occlude=False, name='kami')
    b.torus((0, 0, .7), 12.9, .95, lacquer(KURO, tone=.5), segs=28, ring=6, name='wa')
    for x in (-7.2, -2.4, 2.4, 7.2):
        h = math.sqrt(12.6 ** 2 - x * x)
        b.box((x - .28, -h, .3), (x + .28, h, .85), wood(KOGE, tone=.5), name='kumiko')
    for y in (-6, 0, 6):
        h = math.sqrt(12.6 ** 2 - y * y)
        b.box((-h, y - .28, .35), (h, y + .28, .95), wood(KOGE, axis='x', tone=.55), name='kumiko')
    return m


KETA = 11


@stage
def soroban():
    """大算盤。桁ごとに 珠 k<桁>_5（五の珠）と k<桁>_1..4（一の珠）。上の桟を朱の駒が走る（値切り）。手前(+Z)を起こして置く"""
    m = Model('mise/soroban', 4)
    b = m.bone('root')
    W, H = 19.0, 7.4
    x0, z0 = -W / 2, -H / 2
    b.box((x0 + .3, -.5, z0 + .3), (-x0 - .3, -.25, -z0 - .3), wood('kuri', axis='x', tone=.26), name='soko')
    for a in ((x0, z0 - 1.2, -x0, z0), (x0, -z0 - .9, -x0, -z0), (x0, z0 - 1.2, x0 + .9, -z0), (-x0 - .9, z0 - 1.2, -x0, -z0)):
        b.box((a[0], -.6, a[1]), (a[2], .95, a[3]), lacquer(KURO, tone=.48) + hem(None, .2, sides='tb', delta=.12), name='waku')
    hz = z0 + 2.35
    b.box((x0 + .9, -.2, hz - .22), (-x0 - .9, .85, hz + .22), lacquer(KURO, tone=.55), name='hari')
    for sx in (1, -1):
        for sz in (z0 - .6, -z0 - .45):
            b.box((sx * (W / 2 - 1.0), .85, sz - .42), (sx * (W / 2 + .12), 1.05, sz + .42), brass(period=4), name='kanagu')
    # 値切りの桟: 朱の間（幅は骨の伸び縮み）と駒
    b.box((x0 + 1.0, .95, z0 - .85), (-x0 - 1.0, 1.05, z0 - .35), steel('shinchu', period=6, tone=.42), name='sao')
    a = m.bone('ma', 'root', (0, 1.0, z0 - .6))
    a.box((-1, .96, z0 - 1.05), (1, 1.14, z0 - .15), L(lambda c: (c.base('shu', .62), c.glow.__setitem__(slice(None), rgb(0xE0442A)), c.ga.__setitem__(slice(None), .35))), name='ma')
    k = m.bone('koma', 'root', (0, 1.0, z0 - .6))
    k.lathe([(.05, .62), (.62, .06), (.62, -.06), (.05, -.62)], gold(tone=.6), center=(0, 1.35, z0 - .6), axis='x', segs=8, smooth=False, name='koma')
    k.box((-.09, 1.0, z0 - 1.35), (.09, 2.35, z0 - 1.15), gold(), name='hari')
    for i in range(KETA):
        x = x0 + 1.95 + i * (W - 3.9) / (KETA - 1)
        b.box((x - .11, .15, z0), (x + .11, .37, -z0), wood(TAKE, axis='z', tone=.42), name='jiku')
        prof = [(.12, .30), (.66, .05), (.66, -.05), (.12, -.30)]
        for j in range(5):
            z = hz - .60 - .62 if j == 0 else -z0 - .42 - (4 - j) * .66
            t = m.bone(f'k{i}_{5 if j == 0 else j}', 'root', (x, .26, z))
            t.lathe([(r * 1.0, -h) for r, h in prof][::-1], wood(TANA, tone=.60 if (i + j) % 2 else .54) + tone(.02), center=(x, .26, z), axis='z', segs=8, smooth=False, name='tama')
        if (KETA - 1 - i) % 3 == 0:
            b.cbox((x, .87, hz), (.3, .1, .3), flat('shiro', .9), name='ten')
    return m


@stage
def bon():
    """銭受け。黒塗りに朱の内、銭の滑る音のために底へ薄い革"""
    m = Model('mise/bon', 4)
    b = m.bone('root')
    b.box((-6, 0, -4), (6, .35, 4), {'u': leather('kawa', tone=.40) + hem('shu', .5, sides='tblr', line=False), '*': lacquer(KURO, tone=.45)}, name='soko')
    for a in ((-6.4, -4.4, 6.4, -3.8), (-6.4, 3.8, 6.4, 4.4), (-6.4, -4.4, -5.8, 4.4), (5.8, -4.4, 6.4, 4.4)):
        b.box((a[0], 0, a[1]), (a[2], 1.15, a[3]), lacquer(KURO, tone=.5) + hem('shu', .22, sides='t', line=False), name='fuchi')
    for sx in (1, -1):
        for sz in (1, -1):
            b.cbox((sx * 6.1, .62, sz * 4.1), (.9, 1.3, .9), brass(period=3), name='kado')
    return m


def dou(tone_=.5):
    return steel((0x4A2C12, 0xA66C2E, 0xE8BC6A), period=5, tone=tone_)


@stage
def zeni():
    """一文銭。円に四角の穴。中心が原点、面は ±Z"""
    m = Model('mise/zeni', 8)
    b = m.bone('root')
    R, h, t = 1.0, .30, .11

    def men(c):
        dou(.55)(c)
        u, v = c.X - c.wpx / 2, c.Y - c.hpx / 2
        r, q = np.hypot(u, v), np.maximum(np.abs(u), np.abs(v))
        c.tone[r > R - .16] += .20
        c.tone[(r > R - .27) & (r <= R - .16)] -= .20
        c.tone[(q < h + .14)] += .18
        for a, s in ((0, 1), (1, .8), (2, 1.1), (3, .9)):         # 四文字の気配
            x, y = (0, -.62, 0, .62)[a], (-.62, 0, .62, 0)[a]
            d = (np.abs(u - x) < .13) & (np.abs(v - y) < .13 * s)
            c.tone[d & ((c.ix + c.iy) % 2 == 0)] += .22
        c.a[(r > R) | (q < h)] = 0
    for s in (1, -1):
        b.surface([[(-R * s, R, s * t), (R * s, R, s * t)], [(-R * s, -R, s * t), (R * s, -R, s * t)]], men, smooth=False, two_sided=False, occlude=False, name='men')
    b.lathe([(R, t), (R, -t)], dou(.45), axis='z', segs=16, smooth=False, density=6, name='fuchi')
    b.lathe([(h * 1.2, -t), (h * 1.2, t)], dou(.3), axis='z', segs=4, smooth=False, density=6, name='ana')
    return m


@stage
def sashi():
    """銭差し。百文を縄に通して結ぶ。横たえて長さ約9"""
    m = Model('mise/sashi', 5)
    b = m.bone('root')

    def kasane(c):
        dou(.5)(c)
        k = c.V if c.hpx > c.wpx else c.U
        q = (k * 42) % 1
        c.tone[q < .22] -= .26
        c.tone[(q > .4) & (q < .7)] += .10
    b.lathe([(1.0, 4.4), (1.0, -4.4)], kasane, axis='x', segs=12, smooth=False, name='zeni')
    for s in (1, -1):
        b.lathe([(.05, 4.42), (1.0, 4.42)][::1 if s > 0 else 1], dou(.6), axis='x', segs=12, smooth=False, two_sided=True, center=(0 if s > 0 else -8.84, 0, 0), name='hashi')
    b.tube([(-6.4, .3, .5), (-4.4, 0, 0), (4.4, 0, 0), (5.6, .1, -.3), (6.6, -.6, .5)], .24, rope('wara', pitch=.8), segs=5, n=16, name='nawa')
    b.cbox((4.9, .0, 0), (.8, .8, .8), rope('wara', pitch=.6), rot=(20, 30, 0), name='musubi')
    return m


@stage
def andon():
    """勘定台の置き行灯"""
    m = Model('mise/andon', 3)
    b = m.bone('root')

    def kami(c):
        paper('washi', tone=.7)(c)
        c.glow[:] = rgb(0xFFC878)
        c.ga[:] = .55 + .3 * np.exp(-((c.V - .7) / .35) ** 2)
        c.tone += .10 * c.V
    b.box((-2.6, 1.2, -2.6), (2.6, 9.6, 2.6), {'u': None, 'd': None, '*': kami}, occlude=False, name='kami')
    for sx in (1, -1):
        for sz in (1, -1):
            b.box((sx * 2.4, 0, sz * 2.4), (sx * 3.0, 10.4, sz * 3.0), lacquer(KURO, tone=.5), name='hashira')
    for y in (.8, 5.2, 9.6):
        for a in ((-3, 2.45, 3, 2.95), (-3, -2.95, 3, -2.45), (-2.95, -3, -2.45, 3), (2.45, -3, 2.95, 3)):
            b.box((a[0], y, a[1]), (a[2], y + (.6 if y != 5.2 else .3), a[3]), lacquer(KURO, tone=.55), name='san')
    b.torus((0, 11.2, 0), 1.5, .2, brass(period=3), segs=12, ring=5, arc=(0, 180), name='te')
    return m


# ---------------------------------------------------------------- 商いごとの飾り。原点=店主の足元、壁は z=-15

def maki(b, a, z, r, L=5.0, col='washi', cap=None, axis='z', cord='shu', c=None, segs=8):
    """巻物を1本。(a)=中心 x,y。小口がこちらを向く(axis z) か、横たわる(axis x)"""
    c = c or ('matsu', 'enji', 'konjo', 'fuji', 'kuri', 'daidai')[int(abs(a[0] * 7 + a[1] * 13 + z * 3)) % 6]
    cap = cap or wood('kuri', tone=.5)
    p = V(a[0], a[1], z)
    if axis == 'z':
        b.lathe([(r, L / 2), (r, -L / 2)][::-1], cloth(c, fold=.1, tone=.5) + wagara('shippo', 'kin', .5), center=p, axis='z', segs=segs, smooth=False, name='maki')

        def uzu(cc):
            paper('washi', tone=.6)(cc)
            u, v = cc.X - cc.wpx / 2, cc.Y - cc.hpx / 2
            q = (np.hypot(u, v) / .42 - np.arctan2(v, u) / math.tau) % 1
            cc.tone[q < .34] -= .26
        b.surface([[p + V(-r, r, L / 2 + .02), p + V(r, r, L / 2 + .02)], [p + V(-r, -r, L / 2 + .02), p + V(r, -r, L / 2 + .02)]],
                  L_(uzu, lambda cc: cc.a.__setitem__(np.hypot(cc.X - cc.wpx / 2, cc.Y - cc.hpx / 2) > r * .99, 0)), smooth=False, two_sided=False, name='koguchi')
        b.cbox(p + V(0, 0, L / 2 + .5), (r * .62, r * .62, 1.0), cap, name='jiku')
    else:
        b.lathe([(r, L / 2), (r, -L / 2)], cloth(c, fold=.1, tone=.52) + wagara('kikko', 'kin', .5), center=p, axis='x', segs=segs, smooth=False, name='maki')
        for s in (1, -1):
            b.lathe([(r * 1.02, s * (L / 2 - .9)), (r * 1.02, s * (L / 2))][::s and 1], paper('washi', tone=.62), center=p, axis='x', segs=segs, smooth=False, two_sided=True, name='kami')
            b.cbox(p + V(s * (L / 2 + .5), 0, 0), (1.1, r * .7, r * .7), cap, name='jiku')
        b.torus(p, r + .08, .16, rope(cord, pitch=.6), axis='x', segs=segs, ring=4, name='himo')


def L_(*fs):
    def f(c):
        for g in fs:
            g(c)
    return f


@stage
def kazari_makimono():
    """巻物屋: 店主の両脇に積み上がった巻物の塔、壁に垂れた読みさしの大巻、文机の筆と硯、封じ札の箱"""
    m = Model('mise/kazari_makimono', 2)
    b = m.bone('root')
    rng = np.random.default_rng(5)
    # 左の塔: 低い台の上に、小口をこちらへ向けて俵積み
    b.box((-26, 0, -14), (-9.5, 9, -4), ita(TANA, 4.5, 'x', .46, 1), name='dai')
    y = 9
    for row, n in enumerate((6, 5, 4, 3, 2)):
        r = 1.42
        for i in range(n):
            maki(b, (-17.8 + (i - (n - 1) / 2) * r * 2.02, y + r), -8.6 + rng.uniform(-.7, .5), r, 7.0)
        y += r * 1.76
    # 右の塔: 横たえた太い巻物の段々
    b.box((9.5, 0, -14), (19, 7, -5), ita(TANA, 3.5, 'x', .42, 2), name='dai')
    y = 7
    for i, (r, L) in enumerate(((1.9, 8.2), (1.7, 7.6), (1.6, 8.4), (1.45, 7.0), (1.3, 7.4), (1.1, 6.2))):
        maki(b, (14.2 + (i % 2) * .7 - .3, y + r), -9.2, r, L, axis='x')
        y += r * 1.92
    # 掛けた大巻: 墨の山水と、縦の一行
    g = brush(['風は紙に書けず', '火は紙を選ばず'], 44, 150, 17, 1.06)

    def e(c):
        paper('washi', tone=.60)(c)
        for k in range(3):
            yy = c.hpx * (.80 + k * .055) - (2.8 - k * .5) * np.abs(np.sin(c.X * (.34 + k * .1) + k * 1.4)) ** 1.5
            c.fill('sumi', (c.Y > yy) & (c.Y < yy + 1.0 + k * .3), .40 + k * .12)
        c.fill('shu', (np.abs(c.X - 1.8) < .8) & (np.abs(c.Y - c.hpx * .72) < .8), .5)
        stamp_mask(g, lambda q: (q.X - 1.1) / (q.wpx - 2.2), lambda q: (q.Y - 1.0) / (q.hpx * .70), 'sumi', .26)(c)
    b.surface([[(-9.2, 40.5, -13.9), (1.0, 40.5, -13.9)], [(-9.2, 21, -13.7), (1.0, 21, -13.7)]], e, smooth=False, name='kakejiku')
    for yy in (40.8, 20.6):
        b.tube([(-10.2, yy, -13.7), (2.0, yy, -13.7)], .62, lacquer(KURO), segs=6, n=1, smooth=False, name='jiku')
    # 紐で下げた札と、棚から垂れる一巻
    for i, x in enumerate((-24.5, -21.0, -15.4, -11.8)):
        f = m.bone(f'fuda_{i}', 'root', (x, 44, -9), dyn='cloth')
        f.box((x - .12, 38.5, -9.1), (x + .12, 45, -8.9), rope('shu'), name='himo')

        def fu(c, i=i):
            paper('washi', tone=.6)(c)
            seal(('makimono', 'dougu', 'kusuri', 'gyoushou')[i], 'shu' if i % 2 else 'sumi', c.wpx / 2, 2.0, 2.6, .42)(c)
            c.fill('sumi', (np.abs(c.X - c.wpx / 2) < .3) & (c.Y > 4) & (np.sin(c.Y * 4 + i) > -.3) & (c.Y < c.hpx - .8), .3)
        f.surface([[(x - 1.6, 38.8, -9), (x + 1.6, 38.8, -9)], [(x - 1.6, 31.4 - i % 2, -8.8), (x + 1.6, 31.4 - i % 2, -8.8)]], fu, smooth=False, name='fuda')
    return m


# ---------------------------------------------------------------- くじ巻物

def item(show):
    def f(fn):
        ITEMS[fn.__name__] = fn
        SHOW[fn.__name__] = show
        return fn
    return f


HOLD = {'thirdperson_righthand': P(0, 2.5, 1, 0, 90, 0, .62), 'firstperson_righthand': P(1.1, 3.4, 1, 0, 100, 10, .7), 'ground': P(0, 2, 0, 0, 0, 0, .5),
        'fixed': P(0, 0, 0, 0, 180, 0, 1.0, True), 'gui': P(0, 0, 0, 25, 215, 18, 1.0, True)}


@item(HOLD)
def kuji_makimono():
    """渋紙で包み、三方を縒り紐で縛った巻物。封に「?」の代わりの問い札、墨の手形。何が出るかは破るまで分からない"""
    m = Model('item/kuji_makimono', 4)
    b = m.bone('root')
    SHIBU = (0x4E2E18, 0xA06A38, 0xD8A868)

    def kami(c):
        paper(SHIBU, tone=.52)(c)
        n = noise(np.stack([c.X * .9, c.Y * .9, c.X * 0], -1), 1.0, 11)
        c.tone += (n - .5) * .34                         # 揉み紙の皺
        c.tone[np.abs((c.X * 1.7 + c.Y * .8) % 5 - 2.5) < .22] -= .14
    b.lathe([(1.5, 5.4), (2.35, 4.2), (2.35, -4.2), (1.5, -5.4)], kami, axis='x', segs=10, smooth=False, name='tsutsumi')
    for s in (1, -1):                                    # 絞った端
        pr = [(1.25, s * 7.0), (1.75, s * 6.8), (.75, s * 5.5), (1.52, s * 5.0)]
        b.lathe(pr if s > 0 else pr[::-1], kami, axis='x', segs=10, smooth=False, two_sided=True, name='shibori')
        b.torus((s * 5.5, 0, 0), .86, .26, rope('shu', pitch=.7), axis='x', segs=10, ring=5, name='himo')
    for x in (-1.9, 1.9):
        b.torus((x, 0, 0), 2.45, .2, rope('shu', pitch=.7), axis='x', segs=12, ring=5, name='himo')

    def fuda(c):
        paper('washi', tone=.66)(c)
        g = brush(['籤'], 26, 26, 24)
        stamp_mask(g, lambda q: q.X / q.wpx, lambda q: q.Y / q.hpx, 'sumi', .2)(c)
        hem('shu', .28, sides='tblr', line=False)(c)
    b.surface([[(1.65, 1.6, -2.62), (-1.65, 1.6, -2.62)], [(1.65, -1.6, -2.62), (-1.65, -1.6, -2.62)]], fuda, smooth=False, density=8, two_sided=False, name='fuda')
    b.surface([[(-1.65, 1.6, 2.62), (1.65, 1.6, 2.62)], [(-1.65, -1.6, 2.62), (1.65, -1.6, 2.62)]], fuda, smooth=False, density=8, two_sided=False, name='fuda')
    return m


# ---------------------------------------------------------------- 卵（32x32）

def eggs():
    """卵の形に、商いの色と印"""
    col = dict(makimono=0x5B3A6E, buki=0x8A2E22, dougu=0x2F4A6E, yorozu=0x9A6A2A, kusuri=0x4F7048, chaya=0xA85A2C, gofuku=0xB23A52, gyoushou=0x5C6A62)
    for n, c in col.items():
        y, x = np.mgrid[0:32, 0:32] + .5
        cy = 17.5
        ry = np.where(y < cy, 14.5, 12.5)
        d = ((x - 16) / 10.8) ** 2 + ((y - cy) / ry) ** 2
        a = d <= 1
        base = np.array([c >> 16, c >> 8 & 255, c & 255], float)
        lit = np.floor(np.clip(1.62 - np.hypot((x - 11) / 13, (y - 11) / 15) * .72, .5, 1.6) * 7) / 7
        im = np.zeros((32, 32, 4))
        im[..., :3] = base * lit[..., None] + 18 * (lit[..., None] > 1.1)
        g = mon(n, 16)
        mk = np.zeros((32, 32), bool)
        mk[10:26, 8:24] = g > .5
        im[mk & a, :3] = (240, 230, 206)
        edge = a & ~(np.roll(a, 1, 0) & np.roll(a, -1, 0) & np.roll(a, 1, 1) & np.roll(a, -1, 1))
        im[edge, :3] = im[edge, :3] * .42
        im[..., 3] = a * 255
        Image.fromarray(im.clip(0, 255).astype('uint8'), 'RGBA').save(f'{ASSETS}/textures/item/shounin_{n}_spawn_egg.png')
        with open(f'{ASSETS}/models/item/shounin_{n}_spawn_egg.json', 'w', encoding='utf-8') as f:
            f.write(json.dumps({'parent': 'item/generated', 'textures': {'layer0': f'ninkai:item/shounin_{n}_spawn_egg'}}, indent=1) + '\n')


def build(names, sheet=None):
    from models import sheet_row
    rows = []
    for n, fn in {**ITEMS, **STAGE}.items():
        if names and n not in names:
            continue
        m = fn()
        m.finish(verbose=False)
        m.save()
        print(f'[mise] {n}: 絵 {m.image.size}')
        if n in ITEMS:
            with open(f'{ASSETS}/nk_models/item/{n}.display.json', 'w', encoding='utf-8') as f:
                json.dump(SHOW[n], f, ensure_ascii=False)
            icon(m, n, f'{ASSETS}/textures/item/{n}.png')
            with open(f'{ASSETS}/models/item/{n}.json', 'w', encoding='utf-8') as f:
                f.write(json.dumps({'parent': 'item/generated', 'textures': {'layer0': f'ninkai:item/{n}'}}, indent=1) + '\n')
        if sheet:
            rows.append(sheet_row(m, n, None, [], size=(360, 320)))
    if rows:
        w, h = rows[0].size
        out = Image.new('RGB', (w, h * len(rows)))
        for i, t in enumerate(rows):
            out.paste(t, (0, i * h))
        out.save(sheet)


if __name__ == '__main__':
    a, out = sys.argv[1:], None
    if '--sheet' in a:
        i = a.index('--sheet')
        out = a[i + 1]
        del a[i:i + 2]
    if not a or 'eggs' in a:
        eggs()
    if a != ['eggs']:
        build(a, out)
