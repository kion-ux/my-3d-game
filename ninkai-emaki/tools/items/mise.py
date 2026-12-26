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
COL = dict(makimono=0x5B3A6E, buki=0x8A2E22, dougu=0x2F4A6E, yorozu=0x9A6A2A, kusuri=0x4F7048, chaya=0xA85A2C, gofuku=0xB23A52, gyoushou=0x5C6A62)   # mise.Trade と同じ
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
    b.box((-64, 0, -1), (64, 60, 0), {'s': ita(KOGE, 7.5, 'x', .54, 1) + shade(-.08, .02)}, name='ita')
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
        ita(DAI, 8.5, 'x', .50, 3)(c)
        c.tone += .13 * np.exp(-((c.V - .38) / .22) ** 2) - .10 * (c.V < .03)
        n = noise(np.stack([c.X * .16, c.Y * .5, c.X * 0], -1), 1.0, 7)
        c.tone += (n - .5) * .10
    b.box((-72, -2.2, -8), (72, 0, 26), {'u': top, 's': wood(DAI, axis='x', tone=.6) + hem(None, .5, sides='t', delta=.16), 'n': wood(DAI, axis='x', tone=.3)}, name='ten')
    return m


@stage
def shikimono():
    """品を載せて見せる裂。房つき"""
    m = Model('mise/shikimono', 3)
    b = m.bone('root')
    b.box((-9, 0, -4.2), (9, .22, 4.2), {'*': cloth('enji', fold=.10, weave=.9, tone=.56) + hem('kin', .5, sides='tblr', line=False)}, name='nuno')
    for s in (1, -1):
        for i in range(9):
            b.box((s * 9, .02, -3.9 + i * .92), (s * 10.2, .14, -3.55 + i * .92), rope('kin', along='x', pitch=.7), name='fusa')
    return m


@stage
def furoshiki():
    """客の持ち物を広げる大風呂敷。唐草ではなく、墨の流れ紋"""
    m = Model('mise/furoshiki', 2)
    b = m.bone('root')

    def nagare(c):
        cloth((0x14222E, 0x2F4A5E, 0x6E8EA2), fold=.22, weave=.8, tone=.50)(c)
        u, v = c.X - c.wpx / 2, c.Y - c.hpx / 2
        for k in range(-7, 8):
            y = v - k * 3.1 - 1.1 * np.sin(u * .34 + k * .9) - .5 * np.sin(u * .9 + k)
            c.tone[(np.abs(y) < .34) & (np.sin(u * .21 + k * 2.1) > -.35)] += .16
        hem(None, .9, sides='tblr', delta=.18, line=False)(c)
    n = 9
    b.surface([[(-26 + 52 * i / 12, .18 + .10 * math.sin(i * 1.7 + j), -7.8 + 15.4 * j / (n - 1)) for i in range(13)] for j in range(n)], nagare, smooth=True, name='nuno')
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
    """巻物屋: 主の背に迫る巻物の塔が二つ。左は俵積み、右は横たえた大巻の段々。塔のてっぺんから読みさしの一巻が垂れる"""
    m = Model('mise/kazari_makimono', 2)
    b = m.bone('root')
    rng = np.random.default_rng(5)
    b.box((-15.5, 0, -14), (-4.5, 13, -6), ita(TANA, 4.5, 'x', .46, 1), name='dai')
    y = 13
    for row, n in enumerate((4, 3, 4, 3, 2)):
        r = 1.32
        for i in range(n):
            maki(b, (-10 + (i - (n - 1) / 2) * r * 2.02, y + r), -9.6 + rng.uniform(-.7, .5), r, 7.0)
        y += r * (1.76 if row != 1 else 2.0)
    b.box((4.5, 0, -14), (15.5, 10, -6), ita(TANA, 3.5, 'x', .42, 2), name='dai')
    y = 10
    for i, (r, L) in enumerate(((2.0, 9.0), (1.9, 8.2), (1.7, 8.8), (1.6, 7.6), (1.45, 8.2), (1.3, 6.8), (1.1, 6.2))):
        maki(b, (10 + (i % 2) * .8 - .4, y + r), -10.0, r, L, axis='x')
        y += r * 1.92

    def e(c):                                             # 塔から垂れた本紙
        paper('washi', tone=.60)(c)
        k = (np.abs((c.X % 1.9) - .95) < .42) & (np.sin(c.Y * 2.6 + np.floor(c.X / 1.9) * 2) > -.25) & (c.Y > 1) & (c.Y < c.hpx - 1.2)
        c.fill('sumi', k, .32)
        c.fill('shu', (np.abs(c.X - 1.4) < .7) & (np.abs(c.Y - c.hpx + 2) < .7), .5)
    b.surface([[(7.4, y - 1.2, -8.9), (13.0, y - 1.2, -8.9)], [(7.4, y - 2.6, -8.0), (13.0, y - 2.6, -8.0)], [(7.4, y - 12, -7.6), (13.0, y - 12, -7.6)]], e, smooth=False, name='honshi')
    for i, x in enumerate((-13.6, -9.0, 9.5, 13.8)):
        f = m.bone(f'fuda_{i}', 'root', (x, 44, -9), dyn='cloth')
        f.box((x - .12, 36.5 + i % 2, -9.1), (x + .12, 47, -8.9), rope('shu'), name='himo')

        def fu(c, i=i):
            paper('washi', tone=.6)(c)
            seal(('makimono', 'dougu', 'kusuri', 'gyoushou')[i], 'shu' if i % 2 else 'sumi', c.wpx / 2, 2.0, 2.6, .42)(c)
            c.fill('sumi', (np.abs(c.X - c.wpx / 2) < .3) & (c.Y > 4) & (np.sin(c.Y * 4 + i) > -.3) & (c.Y < c.hpx - .8), .3)
        f.surface([[(x - 1.6, 37 + i % 2, -9), (x + 1.6, 37 + i % 2, -9)], [(x - 1.6, 30, -8.8), (x + 1.6, 30, -8.8)]], fu, smooth=False, name='fuda')
    return m


def uchi(b, p, L, axis='x', ito='enji', saya=None, k=1.0, rot=(0, 0, 0)):
    """飾りの一振り。p=鍔の中心。刃は +axis へ L、柄は反対へ。saya を渡すと鞘に納める"""
    p = V(*p)
    i = 'xyz'.index(axis)

    def bx(a0, a1, h, t, mat, name):
        lo, hi = [-t / 2] * 3, [t / 2] * 3
        lo[i], hi[i] = a0, a1
        j = 1 if i == 0 else 0
        lo[j], hi[j] = -h / 2, h / 2
        b.box(p + V(*lo), p + V(*hi), mat, name=name, rot=rot, pivot=p)
    if saya:
        bx(.4, L, 1.7 * k, .9 * k, lacquer(saya, tone=.42), 'saya')
        bx(L * .16, L * .16 + 1.2, 2.0 * k, 1.2 * k, rope(ito, pitch=.6), 'sageo')
        bx(L, L + .7, 1.9 * k, 1.1 * k, gold(tone=.5), 'kojiri')
    else:
        def ha(c):
            steel(tone=.56)(c)
            q = c.V if i == 0 else c.U
            c.tone[q > .55 + .10 * np.sin((c.X if i == 0 else c.Y) * 1.7)] += .22
            c.tone[q < .16] -= .18
        bx(.4, L, 1.6 * k, .5 * k, ha, 'ha')
        bx(.3, 1.4, 1.8 * k, .8 * k, gold(tone=.56), 'habaki')
    bx(-.25, .25, 3.6 * k, 2.6 * k, brass(tone=.46), 'tsuba')

    def tk(c):
        cloth(ito, weave=.7, tone=.5)(c)
        q = (c.X if i == 0 else c.Y) % 2.2 - 1.1
        r_ = ((c.Y - c.hpx / 2) if i == 0 else (c.X - c.wpx / 2))
        c.fill('washi', np.abs(np.abs(q) - np.abs(r_)) < .28, .6)
    bx(-6.4 * k, -.2, 1.5 * k, 1.1 * k, tk, 'tsuka')
    bx(-6.9 * k, -6.2 * k, 1.7 * k, 1.3 * k, gold(tone=.5), 'kashira')


@stage
def kazari_buki():
    """武器屋: 左に火の入った炉、右に立て掛けた長物、頭の上に渡した掛け刀"""
    m = Model('mise/kazari_buki', 2)
    b = m.bone('root')

    def renga(c):
        stone('sabi', tone=.36, crack=.3)(c)
        r_ = np.floor(c.Y / 2.0)
        c.tone[(c.Y % 2.0) < .4] -= .20
        c.tone[((c.X + (r_ % 2) * 2.2) % 4.4) < .4] -= .20
        c.tone += .10 * np.sin(r_ * 3.1 + np.floor((c.X + (r_ % 2) * 2.2) / 4.4) * 2.3)
        c.tone -= .16 * (1 - c.V)

    def hi(c):
        ember(tone=.62, amount=1.2)(c)
        e = np.hypot((c.X - c.wpx / 2) / (c.wpx / 2), (c.Y - c.hpx) / c.hpx)
        c.tone += .26 - e * .40
    b.box((-16, 0, -15), (-4.6, 15, -7), renga, name='ro')
    b.box((-13.4, 15, -14.4), (-7.4, 15.5, -8), hi, name='hi')
    b.box((-13.2, 15.5, -9.4), (-7.6, 16.6, -8.2), stone('sumi', tone=.3), name='fuchi')
    for i, (x, z, r_) in enumerate(((-12, -12, 1.5), (-9.4, -11.4, 1.7), (-10.8, -9.9, 1.3), (-8.6, -13, 1.2))):
        b.cbox((x, 16.0, z), (r_, r_, r_), hi if i % 2 else stone('sumi', tone=.22), rot=(i * 25, i * 40, 10), name='sumi')
    b.taper((-15.4, 27, -15), (-5.2, 35, -8), renga, top=(.42, .5), shift=(0, -1.4), name='hisashi')
    b.box((-12.6, 35, -14.8), (-8, 48, -11.2), renga, name='entotsu')
    # 焼けた鉄を鋏で挟んで炉に
    b.box((-10.6, 16.4, -10.2), (-9.8, 17.1, -3.8), steel('kuro', tone=.4), rot=(9, 14, 0), name='yattoko')
    # 右: 長物の架
    b.box((4.6, 0, -14.6), (16, 2.6, -8), ita(TANA, 2.6, 'x', .42, 3), name='dai')
    for y in (15.5, 31):
        b.box((4.4, y, -14.4), (16.4, y + 1.5, -12.6), ita(TANA, 1.5, 'x', .5, 1), name='yoko')
    for i, (x, kind) in enumerate(((6.4, 'yari'), (9.2, 'naginata'), (12.0, 'saibou'), (14.8, 'yari'))):
        r_ = lacquer(('enji', 'sumi', 'kuri', 'konjo')[i], tone=.44)
        b.box((x - .5, 2.6, -12.6), (x + .5, 36 if kind != 'saibou' else 20, -11.6), r_, name='e')
        if kind == 'yari':
            b.box((x - .8, 35, -12.9), (x + .8, 36.6, -11.3), gold(tone=.5), name='kuchi')
            b.taper((x - .9, 36.6, -12.4), (x + .9, 43, -11.8), steel(tone=.62), top=(.08, .6), name='ho')
        elif kind == 'naginata':
            b.box((x - .8, 35, -12.9), (x + .8, 36.4, -11.3), gold(tone=.5), name='kuchi')
            b.box((x - .9, 36.2, -12.4), (x + .9, 41, -11.8), steel(tone=.62), name='ho')
            b.taper((x - .3, 40.6, -12.4), (x + 1.7, 45, -11.8), steel(tone=.68), top=(.1, .6), shift=(.8, 0), name='ho2')
        else:
            b.box((x - 1.5, 20, -13.6), (x + 1.5, 40, -10.6), steel('kuro', tone=.38) + rivets([(1.5, 2), (1.5, 6), (1.5, 10), (1.5, 14), (1.5, 18)], 'tetsu', 2), name='kanabou')
    # 頭上の掛け刀
    for i, (y, ito, sy) in enumerate(((49.5, 'enji', None), (45.2, 'konjo', 'sumi'))):
        for x in (-1.8, 9.2):
            b.box((x, y - 2.0, -15), (x + 1, y - .9, -11.4), wood('kuri', tone=.42), name='kake')
        uchi(b, (-3.0, y, -12.4), 19 - i * 2, 'x', ito, sy)
    return m


@stage
def kazari_dougu():
    """道具屋: 左に小引出しの箪笥、右に束ねた縄と吊るした鉤縄、煙玉の籠"""
    m = Model('mise/kazari_dougu', 2)
    b = m.bone('root')

    def hiki(c):
        wood(TANA, axis='x', tone=.50)(c)
        w, h = 3.8, 3.4
        u, v = c.X % w, c.Y % h
        k = np.floor(c.X / w) * 5 + np.floor(c.Y / h) * 3
        c.tone += .05 * np.sin(k * 2.1)
        c.tone[(u < .5) | (v < .5)] -= .30
        c.tone[((u >= .5) & (u < .9)) | ((v >= .5) & (v < .9))] += .10
        f = (np.abs(u - w / 2 - .25) < .95) & (np.abs(v - 1.45) < .5) & (k % 2 == 0)
        c.fill('washi', f, .62)
        c.fill('shinchu', (np.abs(u - w / 2 - .25) < .5) & (np.abs(v - 2.5) < .28), .66)
    b.box((-16, 0, -15), (-4.6, 30.6, -9), {'s': hiki, '*': ita(TANA, 4, 'y', .42, 2)}, name='tansu')
    b.box((-16.4, 30.6, -15), (-4.2, 32, -8.4), ita(TANA, 2, 'x', .56, 1), name='ue')
    for i, x in enumerate((-14.6, -11.6)):                         # 縄の束
        b.torus((x + i, 33.2 + i * 1.6, -11.6), 2.6, .75, rope('wara', pitch=.8), axis='y', segs=10, ring=5, name='nawa')
    b.torus((-13.8, 36.4, -11.6), 2.1, .7, rope('wara', pitch=.8), axis='y', segs=10, ring=5, name='nawa')
    for i, x in enumerate((-8.4, -6.0)):                              # 竹筒
        b.lathe([(1.1, 5.2 + i), (1.1, 0)], wood(TAKE, tone=.52), center=(x, 32, -11.5 + i), axis='y', segs=8, smooth=False, caps=(True, True), name='tsutsu')
        b.lathe([(.7, 6.2 + i), (.7, 5.2 + i)], wood('kuri', tone=.36), center=(x, 32, -11.5 + i), axis='y', segs=6, smooth=False, name='sen')
    # 右: 横木に下げた道具
    b.box((4.4, 41, -13.4), (16.4, 42.4, -12), ita(TANA, 1.4, 'x', .5, 1), name='sao')
    b.torus((7.4, 35.2, -11.8), 3.4, .8, rope('wara', pitch=.8), axis='z', segs=14, ring=5, name='kaginawa')
    b.torus((7.4, 34.8, -10.6), 3.0, .75, rope('wara', pitch=.8), axis='z', segs=14, ring=5, name='kaginawa')
    b.box((7.0, 38, -13), (7.8, 42, -11.4), rope('shu'), name='himo')
    for i, x in enumerate((12.2, 14.6)):                              # 吊るした苦無
        b.box((x - .2, 38.6, -12.2), (x + .2, 41.2, -11.8), rope('shu' if i else 'sumi'), name='himo')
        b.torus((x, 37.9, -12), .9, .28, steel('kuro', tone=.46), axis='z', segs=8, ring=4, name='wa')
        b.box((x - .45, 33.6, -12.4), (x + .45, 37.2, -11.6), bandage(tone=.5), name='e')
        b.taper((x - 1.3, 27.4, -12.35), (x + 1.3, 33.6, -11.65), steel('kuro', tone=.5), bottom=(.06, .5), name='ho')
    b.box((4.6, 0, -15), (16.2, 14, -7), ita(TANA, 4.5, 'x', .46, 3), name='dai')
    for i, x in enumerate((7.4, 13.0)):                               # 籠と中身
        b.lathe([(2.5, 5), (2.1, 0)], straw('wara', tone=.44, bind=1.3), center=(x, 14, -10.6), axis='y', segs=10, smooth=False, two_sided=True, name='kago')
        for k in range(5):
            a = k * 1.26
            b.cbox((x + math.cos(a) * 1.1, 18.4 + (k == 4) * 1.1, -10.6 + math.sin(a) * 1.1), 1.7, paper('sumi' if i == 0 else 'hai', tone=.44) if i == 0 else cloth('enji', weave=.6, tone=.5), rot=(k * 31, k * 47, 0), name='tama')
    return m


@stage
def kazari_yorozu():
    """よろず屋: 左に積んだ籠と壺、右に箒と笠と福瓢。梁から提灯と干し柿"""
    m = Model('mise/kazari_yorozu', 2)
    b = m.bone('root')
    b.box((-16, 0, -15), (-4.6, 11, -7), ita(TANA, 3.7, 'x', .46, 3), name='dai')
    b.box((-16, 23, -15), (-4.6, 24.2, -9), ita(TANA, 3, 'x', .54, 1), name='tana')

    def tsubo(x, y, z, r, h, c_, g):
        def yu(c):
            stone(c_, tone=.52, crack=.1)(c)
            c.fill(g, c.V < .34 + .10 * np.sin(c.X * .9 + x), .50)
            c.tone += .10 * np.sin(c.X * .7)
        b.lathe([(r * .62, h), (r * .55, h * .86), (r, h * .58), (r * .94, h * .3), (r * .62, 0)], yu, center=(x, y, z), axis='y', segs=10, smooth=True, two_sided=True, name='tsubo')
    tsubo(-13.2, 11, -10.8, 2.6, 8.6, 'kuri', 'sumi')
    tsubo(-7.8, 11, -10.6, 2.9, 7.0, 'washi', 'konjo')
    tsubo(-13.6, 24.2, -12, 1.8, 5.4, 'ishi', 'matsu')
    for i, (r_, y) in enumerate(((3.0, 24.2), (2.7, 27.4), (2.4, 30.4))):
        b.lathe([(r_, 3.0), (r_ * .84, 0)], straw('wara', tone=.50 - i * .03, bind=1.1), center=(-8.6, y, -12), axis='y', segs=10, smooth=False, two_sided=True, name='kago')
    # 右: 立て掛けた箒、笠、福瓢
    b.box((4.6, 0, -15), (16.2, 9, -8), ita(TANA, 3, 'x', .44, 2), name='dai2')
    for i, x in enumerate((6.4, 8.8)):
        b.box((x - .4, 9, -13.4), (x + .4, 30, -12.6), wood(TAKE, tone=.5), rot=(0, 0, 3 - i * 5), pivot=(x, 9, -13), name='e')
        b.taper((x - 1.9, 30, -13.8), (x + 1.9, 38, -12.2), straw('wara', tone=.52, bind=2.0), bottom=(.3, .7), rot=(0, 0, 3 - i * 5), pivot=(x, 9, -13), name='houki')
    b.lathe([(5.4, 0), (3.0, 1.9), (.2, 3.2)], straw('wara', tone=.56, bind=1.5), center=(12.4, 33, -14.0), axis='z', segs=14, smooth=False, two_sided=True, name='kasa')

    def hyou(c):
        wood((0x5A3412, 0xB07A34, 0xE6BF7A), axis='y', tone=.52, grain=.3)(c)
        c.tone += .08 * np.sin(c.X * .8)
    b.lathe([(.5, 12.4), (.7, 11), (1.9, 9.4), (2.0, 8.2), (1.1, 6.6), (2.6, 4.4), (3.1, 2.6), (2.2, .4), (.2, 0)], hyou, center=(12.6, 9, -10.8), axis='y', segs=12, smooth=True, name='hyoutan')
    b.torus((12.6, 15.6, -10.8), 1.3, .34, rope('shu', pitch=.6), axis='y', segs=10, ring=4, name='himo')
    for i, x in enumerate((-14.4, -5.6, 5.4)):                        # 干し柿と唐辛子の連
        f = m.bone(f'ren_{i}', 'root', (x, 50, -10), dyn='cloth')
        f.box((x - .15, 34, -10.15), (x + .15, 50, -9.85), rope('wara'), name='himo')
        for k in range(5):
            f.cbox((x, 47 - k * 2.9, -10), (2.0, 1.9, 2.0), cloth((0x6E2A0C, 0xC4601E, 0xF0A050), weave=.2, fold=.1, tone=.46 + .04 * (k % 2)), rot=(0, k * 38, 0), name='kaki')
            f.cbox((x, 48.1 - k * 2.9, -10), (1.2, .4, 1.2), cloth('matsu', weave=.2, tone=.36), rot=(0, k * 38, 0), name='heta')
    return m


@stage
def kazari_kusuri():
    """薬屋: 左に百味箪笥、右に薬壺の棚と薬研。梁に吊るして干した薬草"""
    m = Model('mise/kazari_kusuri', 2)
    b = m.bone('root')

    def hiki(c):
        wood(KOGE, axis='x', tone=.56)(c)
        w, h = 2.85, 2.7
        u, v = c.X % w, c.Y % h
        k = np.floor(c.X / w) * 5 + np.floor(c.Y / h) * 3
        c.tone[(u < .5) | (v < .5)] -= .30
        c.fill('washi', (np.abs(u - w / 2 - .2) < .8) & (np.abs(v - 1.2) < .55), .62 + .05 * np.sin(k))
        c.fill('sumi', (np.abs(u - w / 2 - .2) < .3) & (np.abs(v - 1.2) < .3), .3)
        c.fill('shinchu', (np.abs(u - w / 2 - .2) < .3) & (np.abs(v - 2.25) < .28), .66)
    b.box((-16, 0, -15), (-4.6, 32.4, -9), {'s': hiki, '*': ita(KOGE, 4, 'y', .46, 2)}, name='tansu')
    b.box((-16.4, 32.4, -15), (-4.2, 33.6, -8.4), ita(TANA, 2, 'x', .5, 1), name='ue')

    def tsubo(x, y, z, r, h, g, fu):
        def yu(c):
            porcelain(tone=.58)(c)
            c.fill(g, np.abs(c.V - .60) < .16, .5)
            c.fill('washi', (np.abs(c.V - .60) < .10) & (np.sin(c.X / r) > .55), .6)
        b.lathe([(r * .72, h), (r, h * .8), (r, h * .3), (r * .78, 0)], yu, center=(x, y, z), axis='y', segs=10, smooth=True, name='tsubo')
        b.lathe([(.2, h + 1.0), (r * .8, h + .5), (r * .9, h - .5)], cloth(fu, weave=.4, tone=.5), center=(x, y, z), axis='y', segs=10, smooth=False, name='futa')
        b.torus((x, y + h - .3, z), r * .82, .2, rope('washi', pitch=.6), axis='y', segs=10, ring=4, name='himo')
    for i, (x, r_, h, g, fu) in enumerate(((-13.6, 1.9, 4.6, 'matsu', 'enji'), (-10.2, 1.5, 6.0, 'konjo', 'fuji'), (-7.0, 1.8, 4.2, 'enji', 'matsu'))):
        tsubo(x, 33.6, -11.8, r_, h, g, fu)
    b.box((4.6, 0, -15), (16.2, 14, -7), ita(TANA, 4.5, 'x', .46, 3), name='dai')
    b.box((4.6, 26, -15), (16.2, 27.2, -9.6), ita(TANA, 3, 'x', .52, 1), name='tana')
    for x, r_, h, g, fu in ((6.8, 1.7, 5.4, 'enji', 'konjo'), (10.6, 2.0, 4.4, 'matsu', 'daidai'), (14.2, 1.6, 6.2, 'fuji', 'enji')):
        tsubo(x, 27.2, -12.2, r_, h, g, fu)
    # 薬研
    b.taper((6.2, 14, -12.6), (15.4, 17.0, -8.8), stone('nezu', tone=.44), bottom=(.62, .7), name='fune')
    b.box((7.2, 16.6, -11.2), (14.4, 17.05, -10.2), stone('kuro', tone=.4), name='mizo')
    b.lathe([(3.0, .5), (3.0, -.5)], steel('nezu', tone=.4), center=(10.6, 19.6, -10.7), axis='z', segs=14, smooth=False, caps=(True, True), name='wa')
    b.box((10.1, 19.1, -14), (11.1, 20.1, -7.4), wood('kuri', tone=.5), name='jiku')
    # 干した薬草
    b.box((-16, 46.4, -10.6), (16.4, 47.4, -9.6), wood(TAKE, tone=.46), name='sao')
    for i, (x, r_, L) in enumerate(((-13.6, 'uguisu', 10), (-9.4, 'enji', 8), (-5.4, 'koke', 11), (5.6, 'fuji', 9), (9.6, 'uguisu', 11), (14.0, 'daidai', 8))):
        f = m.bone(f'kusa_{i}', 'root', (x, 46.5, -10), dyn='cloth')
        f.box((x - .5, 44, -10.5), (x + .5, 46.6, -9.5), rope('wara', pitch=.6), name='himo')

        def ha(c, r_=r_, i=i):
            hair(r_, tone=.46, seed=i, flow=.5, tip=.2)(c)
            e = c.V + .16 * np.sin(c.X * 3.1 + i) + .10 * np.sin(c.X * 7.3)
            c.a[e > .96] = 0
        f.taper((x - 1.9, 46 - L, -11.6), (x + 1.9, 44.2, -8.4), ha, top=(.36, .4), name='taba')
    return m


@stage
def kazari_chaya():
    """茶屋・団子屋: 左に湯気の立つ茶釜と竈、右に蒸籠と三色団子の皿、上に湯呑みの棚"""
    m = Model('mise/kazari_chaya', 2)
    b = m.bone('root')

    def nuri(c):
        stone('tsuchi', tone=.46, crack=.1)(c)
        c.tone -= .22 * (1 - c.V) * (np.abs(c.U - .5) < .3)
    b.box((-16, 0, -15), (-4.6, 14, -6), nuri, name='kamado')

    def hi(c):
        e = np.hypot((c.X - c.wpx / 2) / (c.wpx / 2), (c.Y - c.hpx) / c.hpx)
        c.base((0x7A1E0C, 0xF0701C, 0xFFE08A), .5)
        ember(tone=.6, amount=1.2)(c)
        c.a[e > 1] = 0
    b.box((-13, 1, -5.98), (-7.6, 7.4, -5.9), hi, faces='s', name='hi')

    def tetsu(c):
        steel('kuro', tone=.42)(c)
        c.tone += .12 * (((c.X // 1.0) + (c.Y // 1.0)) % 2 == 0) * (np.abs(c.V - .45) < .22)
    b.lathe([(2.2, 8.0), (2.6, 7.4), (4.2, 5.6), (4.7, 3.4), (4.2, 1.2), (3.0, 0)], tetsu, center=(-10.3, 14, -10.4), axis='y', segs=14, smooth=True, name='kama')
    b.lathe([(5.4, 3.6), (5.4, 3.0)], steel('kuro', tone=.5), center=(-10.3, 14, -10.4), axis='y', segs=14, smooth=False, two_sided=True, name='tsuba')
    b.lathe([(.5, 9.6), (.7, 9.0), (.4, 8.6), (2.3, 8.2), (2.4, 7.8)], wood('kuri', tone=.5), center=(-10.3, 14, -10.4), axis='y', segs=12, smooth=False, name='futa')
    b.box((-16.2, 30, -15), (-4.4, 31.2, -9.6), ita(TANA, 3, 'x', .52, 1), name='tana')
    for i in range(4):
        x = -14.4 + i * 2.75
        g = ('matsu', 'enji', 'konjo', 'daidai')[i]

        def yu(c, g=g):
            porcelain(tone=.56)(c)
            c.fill(g, c.V < .42 + .08 * np.sin(c.X * 1.3), .5)
        b.lathe([(1.15, 2.6), (1.1, .8), (.7, 0)], yu, center=(x, 31.2, -12), axis='y', segs=8, smooth=False, two_sided=True, name='yunomi')
        if i % 2:
            b.lathe([(1.15, 2.6), (1.1, .8), (.7, 0)], yu, center=(x - 1.3, 33.8, -12.2), axis='y', segs=8, smooth=False, two_sided=True, name='yunomi')
    # 右: 蒸籠と団子
    b.box((4.6, 0, -15), (16.2, 15, -7), ita(TANA, 4.5, 'x', .46, 3), name='dai')
    for k in range(3):
        b.lathe([(3.5, 3.0), (3.5, 0)], wood(TAKE, axis='x', tone=.50 + .04 * (k % 2)), center=(8.4, 15 + k * 3.1, -11), axis='y', segs=14, smooth=False, caps=(True, True), name='seirou')
        b.torus((8.4, 15.4 + k * 3.1, -11), 3.6, .3, wood('kuri', tone=.46), axis='y', segs=14, ring=4, name='taga')
    b.lathe([(.2, 1.4), (2.0, 1.1), (3.6, .1)], straw('wara', tone=.5, bind=1), center=(8.4, 24.3, -11), axis='y', segs=14, smooth=False, name='futa')
    b.lathe([(2.7, 1.0), (1.4, 0)], lacquer('enji', tone=.44), center=(14.0, 15, -9.6), axis='y', segs=10, smooth=False, two_sided=True, name='sara')
    for k in range(3):
        z = -10.8 + k * 1.2
        b.box((11.0, 16.4, z - .1), (17.0, 16.6, z + .1), wood(TAKE, tone=.6), name='kushi')
        for j, r_ in enumerate(('momo', 'gofun', 'uguisu')):
            b.cbox((12.4 + j * 1.45, 16.6, z), 1.3, cloth(r_, weave=.1, fold=.05, tone=.56), rot=(20, 30, 0), name='dango')
    for i, x in enumerate((6.6, 10.6, 14.6)):                         # 品書きの短冊
        f = m.bone(f'fuda_{i}', 'root', (x, 46, -10), dyn='cloth')
        f.box((x - .12, 42, -10.1), (x + .12, 47, -9.9), rope('shu'), name='himo')

        def fu(c, i=i):
            paper('washi', tone=.6)(c)
            seal(('chaya', 'yorozu', 'chaya')[i], 'shu', c.wpx / 2, 1.8, 2.2, .46)(c)
            c.fill('sumi', (np.abs(c.X - c.wpx / 2) < .45) & (c.Y > 3.6) & (np.sin(c.Y * 3 + i * 2) > -.4) & (c.Y < c.hpx - .8), .3)
        f.surface([[(x - 1.5, 42.4, -10), (x + 1.5, 42.4, -10)], [(x - 1.5, 32.4, -9.8), (x + 1.5, 32.4, -9.8)]], fu, smooth=False, name='fuda')
    return m


@stage
def kazari_gofuku():
    """装束屋: 左に反物の棚、右に衣桁に掛けた大袖、手前に針山と鋏"""
    m = Model('mise/kazari_gofuku', 2)
    b = m.bone('root')
    b.box((-16, 0, -15), (-15, 42, -8), wood(TANA, tone=.44), name='waku')
    b.box((-5.6, 0, -15), (-4.6, 42, -8), wood(TANA, tone=.44), name='waku')
    cols = ('enji', 'konjo', 'uguisu', 'fuji', 'daidai', 'momo', 'matsu', 'washi', 'kohaku', 'sometsuke')
    pats = ('seigaiha', 'shippo', 'kikko', 'asanoha', 'shippo', 'kikko')
    for row in range(5):
        y = row * 8.4
        b.box((-15.2, y, -15), (-5.4, y + 1.1, -8), ita(TANA, 3, 'x', .5, row), name='tana')
        for i in range(3):
            for j in range(2):
                k = (row * 7 + i * 3 + j * 5) % 10
                x = -13.4 + i * 3.1
                b.lathe([(1.4, 3.2), (1.4, -3.2)][::-1], cloth(cols[k], fold=.1, tone=.52) + wagara(pats[(k + row) % 6], 'washi' if k != 7 else 'enji', .6), center=(x + j * .1, y + 2.6 + j * 2.7, -11.4), axis='z', segs=8, smooth=False, name='tanmono')

                def uzu(c, k=k):
                    cloth(cols[k], fold=.0, tone=.5)(c)
                    u, v = c.X - c.wpx / 2, c.Y - c.hpx / 2
                    q = (np.hypot(u, v) / .44 - np.arctan2(v, u) / math.tau) % 1
                    c.tone[q < .4] -= .2
                    c.fill('ki', np.hypot(u, v) < .45, .66)
                    c.a[np.hypot(u, v) > 1.42] = 0
                P0 = V(x + j * .1, y + 2.6 + j * 2.7, -8.16)
                b.surface([[P0 + V(-1.45, 1.45, 0), P0 + V(1.45, 1.45, 0)], [P0 + V(-1.45, -1.45, 0), P0 + V(1.45, -1.45, 0)]], uzu, smooth=False, two_sided=False, name='koguchi')
    # 衣桁
    b.box((3.6, 41, -12.6), (17.4, 42.4, -11.4), lacquer('sumi', tone=.42), name='sao')
    for x in (3.6, 16.6):
        b.box((x, 0, -12.6), (x + .9, 46, -11.4), lacquer('sumi', tone=.42), name='ashi')
        b.box((x - .3, 45.4, -12.9), (x + 1.2, 46.6, -11.1), gold(tone=.5), name='saki')

    def kinu(c):
        cloth('konjo', fold=.35, weave=.4, tone=.50)(c)
        w = c.wpx / 2
        u = np.abs(c.X - w)
        for i, (cx, cy, r_) in enumerate(((w - 3.4, 20, 1.9), (w + 2.6, 24.5, 2.2), (w + 4.6, 5.4, 1.6), (w - 4.8, 6.4, 1.5), (w + 1.0, 15.6, 1.3))):
            d, a_ = np.hypot(c.X - cx, c.Y - cy), np.arctan2(c.Y - cy, c.X - cx)
            c.fill('kohaku' if i % 2 else 'washi', (d < r_ * (.78 + .22 * np.abs(np.cos(a_ * 4)))) & (d > r_ * .3), .6)
            c.fill('daidai', d <= r_ * .3, .56)
        for k in range(5):
            q = np.abs(c.Y - 22 - k * 1.7 - .7 * np.sin(c.X * .9 + k))
            c.fill('mizu', (q < .22) & (np.sin(c.X * .5 + k * 2.2) > -.2), .6)
        c.fill('enji', (u < w * .47) & (c.Y > 11.4) & (c.Y < 14.6), .5)
        c.fill('washi', (np.abs(u - 1.9 + c.Y * .14) < .6) & (c.Y < 11.4), .64)
        c.tone[np.abs(u - w * .50) < .22] -= .2
        c.a[(u > w * .52) & (c.Y > 13)] = 0
        c.a[(u < 1.3 - c.Y * .14) & (c.Y < 9)] = 0
    b.surface([[(4.2, 41.9, -11.2), (10.5, 42.6, -11.0), (16.8, 41.9, -11.2)], [(4.2, 28, -10.9), (10.5, 28, -10.3), (16.8, 28, -10.9)], [(4.2, 11, -10.6), (10.5, 11, -9.9), (16.8, 11, -10.6)]], kinu, smooth=False, name='kinu')
    return m


@stage
def kazari_gyoushou():
    """旅の行商人: 背負子を下ろして店開き。葛籠を積み、傘を差し、風車と面と小間物を下げる"""
    m = Model('mise/kazari_gyoushou', 2)
    b = m.bone('root')
    for x in (-15.4, -5.6):
        b.box((x, 0, -14), (x + .9, 47, -12.8), wood('kuri', tone=.46), name='waku')
    for y in (10, 24, 38):
        b.box((-15.8, y, -14.2), (-4.4, y + 1, -12.6), wood('kuri', tone=.5), name='waku')
    for i, (y, h, r_) in enumerate(((0, 9.6, 'wara'), (11, 12, 'wara'), (25, 8, 'enji'))):
        b.box((-15 + i * .5, y, -12.6), (-5.4 - i * .5, y + h, -6.6 - i * .5), straw(r_, tone=.44, bind=1.4) if i < 2 else cloth('enji', fold=.3, tone=.5) + wagara('shippo', 'washi', .5), name='tsuzura')
        b.box((-15.2 + i * .5, y + h - 2.6, -12.8), (-5.2 - i * .5, y + h + .3, -6.3 - i * .5), straw('wara', tone=.52, bind=1.0) if i < 2 else cloth('enji', fold=.3, tone=.56), name='futa')
        b.box((-10.9, y - .1, -12.9), (-9.7, y + h + .5, -6.1 - i * .5), rope('shu', pitch=1), name='himo')
    # 番傘
    b.box((9.8, 0, -12.6), (10.6, 50, -11.8), wood(TAKE, tone=.44), name='e')

    def kasa(c):
        paper('enji', tone=.52)(c)
        c.tone[(c.U * 16 % 1) < .10] -= .22
        c.fill('washi', np.abs(c.V - .52) < .09, .6)
    b.lathe([(.4, 7.4), (6.0, 5.0), (12.5, 0)], kasa, center=(10.2, 43, -12.2), axis='y', segs=16, smooth=False, two_sided=True, name='kasa')
    # 筵の上の小間物と下げ物
    b.box((4.2, 0, -14), (17, 8, -7), straw('wara', tone=.48, bind=2.2), name='tawara')
    for i, (x, y) in enumerate(((6.2, 30), (14.4, 32))):              # 風車
        b.box((x - .2, 8, -9.6), (x + .2, y, -9.2), wood(TAKE, tone=.5), name='jiku')
        f = m.bone(f'kaza_{i}', 'root', (x, y, -8.9), dyn=None)
        for k in range(4):
            a = k * math.pi / 2 + .4 * i
            q = lambda r_, d: V(x + math.cos(a + d) * r_, y + math.sin(a + d) * r_, -8.9)
            f.surface([[q(.2, 0), q(3.2, 0)], [q(.3, .8), q(3.0, .62) + V(0, 0, 1.0)]], paper(('enji', 'mizu', 'kohaku', 'momo')[(k + i) % 4], tone=.56), smooth=False, name='hane')
        f.cbox((x, y, -8.4), .8, gold(tone=.56), name='naka')
    for i, x in enumerate((8.6, 12.2)):
        b.lathe([(1.3, 3.0), (1.6, 1.6), (1.0, 0)], cloth(('matsu', 'fuji')[i], fold=.3, tone=.5), center=(x, 8, -9.6), axis='y', segs=8, smooth=False, name='fukuro')
        b.lathe([(1.2, 1.2), (.5, 0)], cloth(('matsu', 'fuji')[i], fold=.3, tone=.58), center=(x, 11, -9.6), axis='y', segs=8, smooth=False, two_sided=True, name='kuchi')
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
        pr = [(.05, s * 6.3), (1.3, s * 6.9), (1.75, s * 6.8), (.75, s * 5.5), (1.52, s * 5.0)]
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
    for n, c in COL.items():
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


def gui():
    """入る時に分かれる暖簾(1024x640、中央で二枚に分かれる)と、吹き出しの和紙(64x80: 上64が札、下16が口元の角)"""
    os.makedirs(f'{ASSETS}/textures/gui/mise', exist_ok=True)
    W, H = 1024, 640
    y, x = np.mgrid[0:H, 0:W] + .5
    for n, c in COL.items():
        rgb_ = np.array([c >> 16, c >> 8 & 255, c & 255], float)
        t = np.ones((H, W))
        half = np.where(x < W / 2, x, x - W / 2) / (W / 2)
        # 布の垂れ: 裾ほど大きい縦の襞、上は棹に寄る
        fold = np.sin(half * math.tau * 3.1 + .7 * np.sin(y / 170) + (x > W / 2) * 1.3) * .5 + np.sin(half * math.tau * 7.3 + 1.1) * .22
        t += fold * (.05 + .16 * (y / H))
        t += ((x.astype(int) // 2 + y.astype(int) // 2) % 2) * .035 + ((x.astype(int) // 2) % 2) * .03
        rng = np.random.default_rng(3)
        t += np.repeat(rng.normal(0, .035, (H // 2, 1)), 2, 0) + np.repeat(rng.normal(0, .025, (1, W // 2)), 2, 1)
        t *= 1 - .38 * np.clip(1 - y / 90, 0, 1)
        im = rgb_[None, None] * t[..., None] * .92
        g = mon(n, 330)
        cy, cx = 300, W // 2
        m = np.zeros((H, W))
        m[cy - 165:cy + 165, cx - 165:cx + 165] = g
        m *= np.clip(.93 + .14 * fold, .7, 1)
        im = im * (1 - m[..., None]) + np.array([238, 228, 204]) * (t[..., None] * .3 + .68) * m[..., None]
        band = ((y > H - 54) & (y < H - 44)) | ((y > H - 38) & (y < H - 34))
        im[band] = im[band] * .35 + np.array([238, 228, 204]) * .6
        a = np.ones((H, W))
        a[np.abs(x - W / 2) < 2.5 + 3 * (y / H)] = 0                    # 割れ目
        wav = H - 6 + 4 * np.sin(half * math.tau * 3.1 + 1.3 * (x > W / 2))
        a[y > wav] = 0
        shade_ = np.clip(np.abs(x - W / 2) / 26, 0, 1)
        im *= (.62 + .38 * shade_)[..., None]
        Image.fromarray(np.dstack([im.clip(0, 255), a * 255]).astype('uint8'), 'RGBA').save(f'{ASSETS}/textures/gui/mise/noren_{n}.png')
    im = np.zeros((80, 64, 4))
    y, x = np.mgrid[0:80, 0:64] + .5
    rng = np.random.default_rng(9)
    kizu = np.repeat(np.repeat(rng.normal(0, 3.5, (40, 32)), 2, 0), 2, 1)
    im[..., :3] = np.array([244, 235, 214]) + kizu[..., None]
    d = np.hypot(np.maximum(np.abs(x - 32) - 24, 0), np.maximum(np.abs(y - 32) - 24, 0))
    a = (y < 64) & (d < 7.6)
    e = a & (d > 5.2) | a & ((np.abs(x - 32) > 29.6) | (np.abs(y - 32) > 29.6))
    im[e, :3] = (92, 66, 52)
    tail = (y >= 64) & (x < 20) & (x > 1 + (y - 64) * .15) & (x < 19 - (y - 64) * 1.05)
    im[tail & ((x < 3.2 + (y - 64) * .15) | (x > 16.8 - (y - 64) * 1.05)), :3] = (92, 66, 52)
    im[..., 3] = (a | tail) * 255
    Image.fromarray(im.clip(0, 255).astype('uint8'), 'RGBA').save(f'{ASSETS}/textures/gui/mise/fukidashi.png')


def tidy(path):
    """品の絵から、いちばん大きなひと続きの外にある画素(背景の縁)を消す"""
    from scipy.ndimage import label
    a = np.asarray(Image.open(path).convert('RGBA')).copy()
    sat = a[..., :3].max(-1).astype(int) - a[..., :3].min(-1)
    lb, n = label((a[..., 3] > 0) & ~((sat < 26) & (np.arange(32)[None, :] > 22)))
    if n:
        a[lb != 1 + np.argmax(np.bincount(lb.ravel())[1:])] = 0
    Image.fromarray(a).save(path)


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
            tidy(f'{ASSETS}/textures/item/{n}.png')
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
        gui()
    if a != ['eggs']:
        build(a, out)
