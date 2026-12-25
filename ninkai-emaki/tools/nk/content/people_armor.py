"""頭に被る物・面・鎧・手足の守り・履物。色は c.plate(鉄板) c.lacquer(漆) c.fitting(金具) c.wrap(包帯) c.leather c.fur c.cord c.straw。

drop=[…] は、その部品を着けた時に消す骨（'hair_*' のように頭だけの指定もできる）。笠なら頭頂のふくらみと髷、頭巾なら髪の全部。
"""
import math

import numpy as np

from ..kit.gear import EMBLEMS
from ..model import V
from ..paint import *
from .people import part
from .people_top import wound

TOP = ['hair_crown', 'hair_top', 'ponytail_1']
LOOSE = ['hair_[!cl]*', 'hair_crown', 'ears', 'ponytail_1', 'twin_*', 'braid*', 'kanzashi*']      # 地肌の髪と低い結びだけ残す
ALL = ['hair_*', 'ears', 'ponytail_1', 'twin_*', 'braid*', 'kanzashi*']
A, PL, LA, FI = 'c.accent', 'c.plate', 'c.lacquer', 'c.fitting'


def solo(name, **info):
    """左右で違ってよい物（自動の鏡写しをしない）"""
    def deco(f):
        def g(k):
            k.nomirror = True
            f(k)
        part(name, **info)(g)
        return f
    return deco


# ---- 頭 ---------------------------------------------------------------------
@solo('head/hachimaki')
def h_hachimaki(k):
    k.headband(A, None, tails=2)


for _n in ('homura', 'hayate', 'ikazuchi', 'iwao', 'mio'):
    solo('head/hitaiate_' + _n)(lambda k, n=_n: k.headband('c.accent', n, PL, tails=2))


@solo('head/hachigane')
def h_hachigane(k):
    """鉢金。鉄板を三枚はいだ額当てと、頬へ垂れる鎖"""
    h = k.m['head']
    h.box((-4.5, 28.7, -4.5), (4.5, 30.5, 4.5), cloth(A, fold=.4) + hem(None, .5, sides='tb'), name='band')
    for q, (x0, x1) in enumerate(((-4.0, -1.4), (-1.35, 1.35), (1.4, 4.0))):
        h.box((x0, 28.4, -5.0), (x1, 31.0, -4.45), steel(PL, angle=75, seed=q, period=6) + rivets([(.3, .3), (x1 - x0 - .6, .3), (.3, 1.9), (x1 - x0 - .6, 1.9)], FI), rot=(-3, 0, 0), name='plate')
    for s in (1, -1):
        h.box((s * 4.45, 26.2, -2.6), (s * 4.75, 29.0, 2.2), chainmail(PL, LA), name='mail')
        b = k.m.bone('band' + 'ab'[s < 0] + '_1', 'head', (s * .5, 29.4, 5.0), dyn='scarf')
        b.surface([[(s * .5 - .7, 29.6 - j * 1.6, 5.0 + j * .4), (s * .5 + .7, 29.6 - j * 1.6, 5.0 + j * .4)] for j in range(4)], cloth(A, fold=.5) + hem(None, .5), smooth=False, name='tail')
    h.cbox((0, 29.6, 4.8), (1.5, 1.4, .9), cloth(A, fold=.6), name='knot')


@solo('head/nejiri')
def h_nejiri(k):
    """捩り鉢巻き"""
    h = k.m['head']
    f = lambda a: (abs(math.sin(a)) ** 6 + abs(math.cos(a)) ** 6) ** (-1 / 6)
    pts = [(-math.sin(a) * f(a) * 4.75, 30.0 + .25 * math.cos(a), -math.cos(a) * f(a) * 4.75) for a in np.radians(np.linspace(40, 400, 17))]
    h.tube(pts, .62, rope(A, pitch=1.6, along='y'), segs=5, n=24, smooth=True, cap=False, up=(0, 1, 0), name='nejiri')
    x, z = pts[0][0], pts[0][2]
    h.cbox((x, 30.3, z - .2), (1.5, 1.2, 1.2), cloth(A, fold=.8), rot=(0, 0, 30), name='knot')
    h.taper((x - 1.8, 30.6, z - .7), (x - .2, 32.4, z + .1), cloth(A, fold=.7), bottom=(.5, 1), rot=(0, 0, 28), name='knot')
    h.taper((x + .1, 30.6, z - .7), (x + 1.7, 32.2, z + .1), cloth(A, fold=.7), bottom=(.5, 1), rot=(0, 0, -24), name='knot')


@solo('head/hokkamuri', drop=LOOSE)
def h_hokkamuri(k):
    """頬被り。手拭いを被って顎で結ぶ"""
    h, i = k.m['head'], .62
    mt = lambda s: cloth(A, fold=.8, seed=s, slant=.5)
    h.box((-4, 29.4, -4), (4, 32, 4), {'d': None, '*': mt(1)}, inflate=i, name='cloth')
    h.taper((-3.9, 32.5, -3.9), (3.9, 33.5, 3.9), {'d': None, '*': mt(2)}, top=(.72, .72), name='cloth')
    h.box((-4 - i, 24.4, 1.0), (4 + i, 29.0, 4 + i), {'u': None, '*': mt(1)}, name='cloth')
    for s in (1, -1):
        h.taper((s * 3.7, 24.2, -3.6), (s * (4 + i), 29.0, 1.2), {'u': None, '*': mt(3)}, bottom=(.8, .72), shift=(0, 0), name='cloth')
        h.taper((s * .2, 23.2, -4.9), (s * 4.3, 24.5, -3.4), mt(4), rot=(0, 0, s * 14), name='chin')
        h.box((s * .2, 22.0, -4.9), (s * 1.3, 23.6, -4.5), mt(5) + hem(None, .5), rot=(0, 0, s * 16), name='chintail')
    h.taper((-4.8, 28.9, -5.05), (4.8, 30.0, -4.4), mt(6) + tone(.07), top=(.98, .6), shift=(0, .2), name='fold')
    h.cbox((0, 23.6, -4.8), (1.2, 1.2, .8), mt(7), name='knot')


@solo('head/anesan', drop=TOP)
def h_anesan(k):
    """姉さん被り。手拭いを額で折り返す"""
    h, i = k.m['head'], .60
    mt = lambda s: cloth(A, fold=.7, seed=s)
    h.taper((-4 - i, 29.8, -4 - i), (4 + i, 33.2, 4 + i), {'d': None, '*': mt(1)}, top=(.86, .86), name='cloth')
    h.box((-4.8, 29.5, -4.85), (4.8, 30.7, 1.8), {'d': None, 's': None, '*': mt(2) + tone(.06) + hem(None, .5)}, name='fold')
    b = k.m.bone('anesan_1', 'head', (0, 30.4, 4.4), dyn='cloth')
    b.surface([[(-4.2 + .3 * j, 30.8 - j * 1.6, 4.65 + j * .35), (0, 30.8 - j * 1.6, 4.9 + j * .5), (4.2 - .3 * j, 30.8 - j * 1.6, 4.65 + j * .35)] for j in range(4)], mt(3) + hem(None, .5), smooth=False, name='cloth')


@solo('head/zukin', drop=ALL)
def h_zukin(k):
    """忍び頭巾。目元だけ開く"""
    k.hood('c.cloth2')


@solo('head/cowl', drop=TOP + ['hair_*', 'ears', 'twin_*', 'braid*'])
def h_cowl(k):
    """深い頭巾。顔は出る（修験・旅人・白い僧兵にも）"""
    h, i, r = k.m['head'], .66, A
    mt = lambda s: cloth(r, fold=.9, seed=s, slant=.4)
    h.box((-4, 24.0, -3.0), (4, 32, 4), {'n': None, 'd': None, '*': mt(1)}, inflate=i, name='cowl')
    h.taper((-4.7, 31.2, -5.2), (4.7, 32.75, -3.0), mt(2) + tone(.03), top=(.95, .8), shift=(0, .3), name='cowl')
    h.taper((-3.7, 32.3, -3.2), (3.7, 33.7, 4.2), {'d': None, '*': mt(3)}, top=(.6, .7), shift=(0, .5), name='cowl')
    for s in (1, -1):
        h.taper((s * 4.05, 24.0, -4.95), (s * 4.72, 31.6, -3.4), mt(4) + hem(None, .5, sides='lr', delta=.05), name='cowl')
    b = k.m.bone('cowl_1', 'head', (0, 30.5, 4.6), dyn='cloth')
    b.taper((-3.3, 24.6, 4.3), (3.3, 32.4, 6.0), mt(5), bottom=(.9, .5), top=(.65, .45), name='cowl')
    k.m['chest'].lathe([(4.4, 25.2), (5.2, 24.5), (6.4, 23.0), (7.0, 21.6)], mt(6) + hem(None, .5), center=(0, 0, .2), segs=14, square=.32, smooth=True, two_sided=True, name='cowlneck')


@solo('head/sohei', drop=ALL)
def h_sohei(k):
    """裹頭。白布で頭と顎を包む僧兵"""
    h, i = k.m['head'], .60
    mt = lambda s: wound('c.wrap')
    h.box((-4, 29.3, -4), (4, 32, 4), {'d': None, '*': cloth('c.wrap', fold=.8, seed=1)}, inflate=i, name='wrap')
    h.box((-4, 24, -1.8), (4, 29.3, 4), {'n': None, 'u': None, '*': cloth('c.wrap', fold=.8, seed=1, slant=.6)}, inflate=i, name='wrap')
    h.box((-4.6, 23.4, -4.7), (4.6, 25.4, -1.2), {'s': None, '*': mt(2)}, name='wrap')
    for s in (1, -1):
        h.box((s * 4.05, 25.2, -4.4), (s * 4.62, 29.0, -1.2), cloth('c.wrap', fold=.6, seed=3), name='wrap')
    h.taper((-4.0, 32.5, -4.0), (4.0, 33.6, 4.0), {'d': None, '*': cloth('c.wrap', fold=.8, seed=2)}, top=(.7, .75), name='wrap')
    h.lathe([(4.6, 24.9), (5.2, 23.9), (4.4, 22.8)], wound('c.wrap'), center=(0, 0, 0), segs=14, square=.35, name='wrap')


def weave(c):
    k = (c.iy % 3 == 2)
    c.tone[k] -= .16
    c.tone[(c.ix + (c.iy // 3) * 2) % 4 == 0] -= .08


def hat(k, prof, r='c.straw', under=None, band=A, cord='c.cord', rim=LA, lacq=False, segs=12, seed=0):
    h = k.m['head']
    top = (lacquer(r, tone=.46) if lacq else L(lambda c: c.base(r, .54)) + L(weave)) + hem(rim, .5, line=False)
    h.lathe(prof, top, segs=segs, smooth=False, name='hat', center=(0, 0, .2))
    w, y = prof[-1]
    y1 = prof[-2][1] if len(prof) > 1 else y + 2
    h.lathe([(w, y), (w - .12, y - .42), (min(4.7, w * .6), y1 - 1.1), (3.6, y1 - .6)], (lacquer(under or r, tone=.34) if lacq else straw(under or r, tone=.34, bind=1.4)), segs=segs, smooth=False, name='hatunder', center=(0, 0, .2))
    if band:
        a, b = prof[-3] if len(prof) > 2 else prof[0], prof[-2]
        p = lambda t: (a[0] + (b[0] - a[0]) * t + .10, a[1] + (b[1] - a[1]) * t + .06)
        h.lathe([p(.60), p(.92)], cloth(band, fold=.2), segs=segs, smooth=False, name='hatband', center=(0, 0, .2))
    if cord:
        for s in (1, -1):
            h.tube([(s * 4.6, y1 - .6, -.6), (s * 4.55, 27.5, -1.2), (s * 3.2, 24.2, -3.2), (s * .3, 23.5, -4.2)], .18, rope(cord), segs=4, n=6, smooth=False, name='hatcord')
        h.cbox((0, 23.3, -4.3), (.8, .8, .5), rope(cord), name='hatcord')


@solo('head/kasa', drop=TOP)
def h_kasa(k):
    """菅笠"""
    hat(k, [(.25, 36.6), (1.5, 36.0), (5.2, 33.8), (8.7, 31.0)])


@solo('head/kasa_deep', drop=LOOSE[:2] + ['ponytail_1'])
def h_kasa_deep(k):
    """目深にかぶる深編笠。目元が影に沈む"""
    hat(k, [(.25, 37.6), (1.8, 37.0), (5.6, 34.2), (8.3, 29.5)], seed=2)


@solo('head/sando', drop=TOP)
def h_sando(k):
    """三度笠。平たく広い渡世人の笠"""
    hat(k, [(.3, 35.2), (3.4, 34.8), (6.8, 33.0), (9.6, 30.5)], band=None)


@solo('head/jingasa', drop=TOP)
def h_jingasa(k):
    """陣笠。漆塗りに金の印"""
    hat(k, [(.4, 36.0), (2.6, 35.4), (5.6, 33.6), (8.0, 31.6)], r=LA, under=A, band=None, rim=FI, lacq=True)
    k.m['head'].cbox((0, 34.3, -5.0), (1.9, 1.9, .3), steel(FI, period=3), rot=(-36, 0, 45), name='mon')


@solo('head/tengai', drop=ALL)
def h_tengai(k):
    """天蓋。顔をすっぽり隠す虚無僧の編み笠"""
    h = k.m['head']

    def slit(c):
        z = np.abs(c.P[..., 0]) < 3.0
        m = z & (c.P[..., 2] < 0) & (np.abs(c.P[..., 1] - 28.0) < 1.0)
        c.tone[m] -= .22
        c.fill('c.lacquer', m & (c.ix % 2 == 0), .25)
    h.lathe([(.4, 34.6), (3.4, 34.3), (5.0, 33.2), (5.3, 28.0), (5.5, 23.8)], L(lambda c: c.base('c.straw', .52)) + L(weave, slit) + hem(LA, .5, line=False), segs=14, square=.12, smooth=False, name='tengai', center=(0, 0, 0))
    h.lathe([(5.5, 23.8), (5.1, 23.8), (4.9, 28), (4.6, 32)], straw('c.straw', tone=.24, bind=1.5), segs=14, square=.12, smooth=False, name='tengaiin', center=(0, 0, 0))


@solo('head/eboshi', drop=TOP + ['hair_bangs'])
def h_eboshi(k):
    """烏帽子（神主・公家崩れ）"""
    h = k.m['head']
    h.box((-4.35, 30.9, -4.35), (4.35, 32.3, 4.35), {'d': None, '*': lacquer(LA) + tone(.05)}, name='eboshi')
    h.taper((-4.0, 32.2, -3.6), (4.0, 36.6, 4.3), {'d': None, '*': lacquer(LA) + wagara('hishi', delta=.05)}, top=(.80, .86), shift=(0, .5), name='eboshi')
    h.taper((-3.3, 36.0, -2.4), (3.3, 37.6, 4.6), lacquer(LA, tone=.5), top=(.62, .50), shift=(0, 1.0), rot=(-8, 0, 0), name='eboshi')
    for s in (1, -1):
        h.tube([(s * 3.7, 32.4, 0), (s * 4.4, 28, -1.0), (s * 3.2, 24.3, -3.2), (s * .2, 23.6, -4.2)], .17, rope('c.cord'), segs=4, n=6, smooth=False, name='cord')


@solo('head/kabuto', drop=ALL)
def h_kabuto(k):
    """兜。筋鉢・眉庇・錣・鍬形"""
    h = k.m['head']

    def suji(c):
        c.tone[c.ix % 4 == 0] += .16
        c.tone[c.ix % 4 == 1] -= .10
    h.lathe([(.5, 35.4), (2.5, 35.0), (4.5, 33.7), (5.1, 31.8), (5.15, 30.0)], lacquer(LA, tone=.46) + L(suji) + hem(FI, .5, line=False), center=(0, 0, .1), segs=16, square=.40, smooth=False, name='hachi')
    h.lathe([(.9, 35.6), (.9, 34.9)], steel(FI, period=3), center=(0, 0, .2), segs=8, smooth=False, caps=(steel(FI), False), name='tehen')
    h.taper((-4.4, 29.4, -6.6), (4.4, 30.5, -4.3), lacquer(LA) + hem(FI, .5), top=(.95, .55), shift=(0, .5), name='mabizashi')

    def lame(c):
        c.fill('c.cord', (c.iy % 3 == 1) & (c.ix % 3 < 2), .5)
        c.tone[c.iy % 3 == 2] -= .18
    for q in range(3):
        r0, r1, y = 5.0 + q * .75, 5.7 + q * .8, 30.3 - q * 1.55
        h.lathe([(r0, y), (r1, y - 1.9)], lacquer(LA, tone=.44) + L(lame), center=(0, 0, .1), segs=16, arc=(56 + q * 4, 304 - q * 4), square=.36 - .04 * q, smooth=False, two_sided=True, name='shikoro')
    for s in (1, -1):
        h.taper((s * 4.2, 28.4, -4.4), (s * 6.4, 31.0, -3.9), lacquer(LA) + hem(FI, .5, sides='lr'), rot=(0, s * -28, 0), name='fukigaeshi')
        h.tube([(s * .8, 31.4, -5.4), (s * 2.6, 33.0, -6.0), (s * 3.9, 36.0, -5.6), (s * 3.3, 39.4, -4.6)], [.5, .75, .7, .05], steel(FI, period=5), segs=4, n=7, squash=.35, smooth=False, up=(0, 0, 1), name='kuwagata')
        h.tube([(s * 4.7, 29.6, -1), (s * 4.5, 27, -2), (s * 3.0, 24.2, -3.4), (s * .3, 23.4, -4.3)], .24, rope('c.cord'), segs=4, n=6, smooth=False, name='cord')
    h.cbox((0, 31.9, -5.4), (1.9, 1.9, .5), steel(FI, period=3), rot=(-10, 0, 45), name='maedate')


# ---- 面 ---------------------------------------------------------------------
@solo('mask/cloth')
def m_cloth(k):
    """口元を隠す布"""
    k.mask('cloth', 'c.cloth2')


@solo('mask/fukumen')
def m_fukumen(k):
    """鼻まで巻き上げた覆面。後ろで結ぶ"""
    h = k.m['head']
    h.box((-4.3, 23.8, -4.4), (4.3, 27.0, 4.3), {'u': None, 'd': None, '*': wound('c.cloth2')}, name='wrap')
    h.box((-4.42, 23.6, -4.55), (4.42, 25.2, 4.42), {'u': None, '*': wound('c.cloth2') + tone(-.05)}, rot=(0, 0, 2), name='wrap')
    h.taper((-1.0, 25.6, -4.95), (1.0, 27.4, -4.3), cloth('c.cloth2', fold=.5), top=(.55, .3), shift=(0, .25), name='nose')
    h.cbox((1.2, 25.6, 4.7), (1.5, 1.4, .9), cloth('c.cloth2', fold=.7), rot=(0, 0, 14), name='knot')
    for t in range(2):
        pts = [V(1.2 + t * .8 + j * .2, 25.4 - j * 1.8, 5.0 + j * .5) for j in range(4)]
        for j, b in enumerate(k.m.chain('fuku' + 'ab'[t], 'head', pts, 'scarf')):
            b.surface([[pts[j] + V(-.55, 0, 0), pts[j] + V(.55, 0, 0)], [pts[j + 1] + V(-.6, 0, 0), pts[j + 1] + V(.6, 0, 0)]], cloth('c.cloth2', fold=.6) + (hem(None, .5) if j == 2 else L()), smooth=False, name='tail')


solo('mask/half')(lambda k: k.mask('half', PL, A))
solo('mask/kitsune', drop=['hair_bangs'])(lambda k: k.mask('fox', accent=A))
solo('mask/oni', drop=['hair_bangs'])(lambda k: k.mask('oni', A))
solo('mask/mushi', drop=['hair_bangs'])(lambda k: k.mask('insect', 'c.inner', A))


@solo('mask/kitsune_side')
def m_kitsune_side(k):
    """頭の横に掛けた小さな狐面"""
    h = k.m['head']
    w = porcelain()

    def f(c):
        if c.face == 'e':
            z, y = np.abs(c.P[..., 2] + .8), c.P[..., 1]
            c.fill(A, (np.abs(y - 30.0 - (z - 1) * .4) < .5) & (np.abs(z - 1.1) < .8), .5)
            c.put('#120e14', (np.abs(y - 30.0 - (z - 1) * .4) < .26) & (np.abs(z - 1.1) < .55))
            c.fill(A, (y > 31.4) & (z < .4), .5)
    h.taper((4.45, 27.2, -3.3), (5.2, 32.4, 1.7), w + L(f), bottom=(.8, .5), top=(.8, .92), density={'e': 4, '*': 2}, rot=(8, 0, -6), name='men')
    h.taper((5.0, 27.9, -1.5), (6.2, 29.4, -.1), w, top=(.4, .7), bottom=(.7, .7), shift=(-.3, 0), rot=(8, 0, -6), name='men')
    for z in (-2.7, 1.1):
        h.taper((4.5, 32.0, z - .8), (5.1, 34.2, z + .8), w, top=(.5, .1), shift=(0, .3 if z < 0 else -.3), name='mimi')
    h.box((-4.5, 30.4, -4.5), (4.5, 30.8, 4.5), {'u': None, 'd': None, '*': rope('c.cord', along='x')}, rot=(8, 0, 0), name='himo')


@solo('mask/eyepatch')
def m_eyepatch(k):
    """眼帯。刀の鍔を紐で留める"""
    h = k.m['head']
    h.box((-4.45, 28.2, -4.45), (4.45, 28.75, 4.45), {'u': None, 'd': None, '*': cloth('c.leather', fold=.2, tone=.4)}, rot=(0, 0, -17), name='strap')
    h.cbox((-2.1, 27.7, -4.35), (2.5, 2.5, .45), steel('c.leather', period=5, tone=.42) + rivets([(1.0, 1.0)], FI, 1), rot=(0, 0, 45), name='patch')


@solo('mask/blind')
def m_blind(k):
    """両目を塞ぐ布（盲目の者・術者）"""
    h = k.m['head']
    h.box((-4.42, 26.6, -4.42), (4.42, 29.1, 4.42), {'u': None, 'd': None, '*': wound('c.wrap')}, name='cloth')
    b = k.m.bone('mekakushi_1', 'head', (.4, 27.8, 4.6), dyn='scarf')
    h.cbox((.2, 27.8, 4.6), (1.4, 1.3, .8), cloth('c.wrap', fold=.8), rot=(0, 0, 20), name='knot')
    for q in range(2):
        b.surface([[(.4 + q * .8 - .55, 27.8 - j * 1.7, 4.9 + j * .5), (.4 + q * .8 + .55, 27.8 - j * 1.7, 4.9 + j * .5)] for j in range(4 - q)], cloth('c.wrap', fold=.6) + hem(None, .5), smooth=False, name='tail')


@solo('mask/bandage')
def m_bandage(k):
    """片目と額に巻いた包帯"""
    h = k.m['head']
    for q, (y, r, i) in enumerate(((29.0, -14, .40), (28.4, 9, .46), (30.2, -4, .43))):
        h.box((-4 - i, y, -4 - i), (4 + i, y + 1.35, 4 + i), {'u': None, 'd': None, '*': bandage('c.wrap', width=1.4, slant=0, seed=q)}, rot=(0, 0, r), name='wrap')


# ---- 鎧 ---------------------------------------------------------------------
def lame(c):
    """小札を威糸で綴じた段"""
    k = c.ti % 4
    c.tone[k == 3] -= .22
    c.tone[k == 0] += .12
    c.fill('c.cord', (k == 2) & (c.si % 4 < 2), .5)


LAME = lacquer('c.lacquer', tone=.42) + L(lame)


@part('armor/dou')
def a_dou(k):
    """胴丸。小札の胴と草摺七間"""
    m = k.m
    m['chest'].box((-4, 18, -2), (4, 22.9, 2), LAME + hem(FI, .5, sides='t', line=False), inflate=.68, name='dou')
    m['torso'].box((-3.9, 13.4, -2), (3.9, 18.5, 2), LAME + hem(FI, .5, line=False), inflate=.63, name='dou')
    m['chest'].taper((-3.2, 22.4, -2.95), (3.2, 24.3, -2.2), steel(LA, period=6) + hem(FI, .5, sides='tlr'), top=(.86, .6), shift=(0, .2), name='munaita')
    m['chest'].box((2.4, 23.9, -2.7), (3.7, 24.75, 2.8), leather('c.leather') + stitch(None, .25, 'lr'), name='watagami')
    m['chest'].cbox((3.0, 23.4, -2.95), (.9, .9, .4), steel(FI, period=3), name='kohaze')
    for x0, x1 in ((.1, 2.1), (2.2, 4.4)):
        for z, s in ((-2.75, 1), (2.45, -1)):
            m['leg_r'].box((x0, 8.2, z), (x1, 12.6, z + .3), LAME + hem(FI, .5, line=False), rot=(6 * s, 0, 0), pivot=(x0, 12.6, z), name='kusazuri')
    m['leg_r'].box((4.1, 8.2, -1.9), (4.4, 12.6, 1.9), LAME + hem(FI, .5, line=False), rot=(0, 0, 7), pivot=(4, 12.6, 0), name='kusazuri')


@part('armor/dou_iron')
def a_dou_iron(k):
    """桶側胴。横に矧いだ鉄板と鋲"""
    m = k.m

    def haga(c):
        k = c.ti % 5
        c.tone[k == 4] -= .24
        c.tone[k == 0] += .14
        c.fill(FI, (k == 2) & (c.si % 6 == 0), .6)
    mt = steel(PL, angle=78, period=9, tone=.46) + L(haga)
    m['chest'].taper((-4.1, 17.9, -2.95), (4.1, 23.4, 2.65), mt + hem(FI, .5, sides='t', line=False), top=(.94, .93), name='dou')
    m['chest'].taper((-1.0, 18.1, -3.35), (1.0, 23.0, -2.8), mt + tone(.05), top=(.3, .3), bottom=(.5, .8), name='shinogi')
    m['torso'].taper((-4.1, 13.2, -2.95), (4.1, 18.2, 2.65), mt + hem(FI, .5, line=False), bottom=(.94, .92), name='dou')
    m['chest'].box((2.2, 23.2, -2.7), (3.6, 24.8, 2.8), leather('c.leather'), name='watagami')
    for x0, x1 in ((.1, 2.1), (2.2, 4.4)):
        for z, s in ((-2.75, 1), (2.45, -1)):
            for q in range(2):
                m['leg_r'].box((x0, 10.3 - q * 2.0, z - s * .10 * q), (x1, 12.6 - q * 2.0, z + .3 - s * .10 * q), steel(PL, angle=70, seed=q, period=6) + hem(FI, .5, line=False), rot=(7 * s, 0, 0), pivot=(x0, 12.6, z), name='kusazuri')


@part('armor/plate_half')
def a_half(k):
    """片当て。革帯で留めた左胸の鉄板（旅の忍・抜け忍）"""
    m = k.m

    def late():
        m['chest'].taper((-4.4, 19.2, -3.0), (-.4, 23.3, -2.4), steel(PL, angle=70, period=8) + rivets([(.4, .4), (3.0, .4), (.4, 3.2), (3.0, 3.2)], FI) + hem(None, .5, sides='btlr', delta=-.12, line=False), top=(.86, .7), rot=(-3, 0, 0), name='muneate')
        m['chest'].taper((-4.2, 17.9, -2.95), (-.7, 19.5, -2.5), steel(PL, angle=70, seed=2, period=8), bottom=(.85, .8), name='muneate')
        for z, r in ((-2.75, 34), (2.6, 34)):
            m['chest'].box((-.55, 14.6, z - .12), (.55, 25.2, z + .12), leather('c.leather') + stitch(None, .25, 'lr'), rot=(0, 0, r), pivot=(0, 20.2, 0), name='strap')
        for i in range(3):
            m['arm_l'].box((-8.85 + .12 * i, 21.9 - i * 1.5, -2.4), (-8.25, 24.4 - i * 1.5, 2.4), steel(PL, angle=80, seed=i, period=6) + hem(None, .5, line=False) + rivets([(.4, .4), (3.9, .4)], FI), rot=(0, 0, 10 + 2 * i), pivot=(-8.2, 24.4 - i * 1.5, 0), name='sode')
    k.late.append(late)


@part('armor/kusari')
def a_kusari(k):
    """鎖帷子の袖無し"""
    m = k.m
    mt = chainmail(PL, LA)
    m['chest'].box((-4, 18, -2), (4, 24, 2), mt + hem('c.leather', .5, sides='t', line=False), inflate=.40, name='kusari')
    m['torso'].box((-3.9, 12, -2), (3.9, 18.3, 2), mt, inflate=.37, name='kusari')
    m['arm_r'].box((4.2, 21.3, -2), (8, 24, 2), mt + hem(None, .5), inflate=.36, name='kusari')
    m['leg_r'].taper((.02, 9.8, -2.35), (4.3, 12.4, 2.35), mt + hole(lambda c: (c.hpx - c.Y > .5) | (c.si % 3 != 0)), faces='nse', bottom=(1.06, 1.14), minx=.02, name='kusari')


@part('armor/sode')
def a_sode(k):
    """肩の袖板"""
    k.shoulders(PL, 'c.cloth2', FI)


@part('armor/oosode')
def a_oosode(k):
    """大袖。威した大きな盾板"""
    b = k.m['arm_r']
    b.box((8.5, 17.8, -2.9), (8.95, 24.9, 2.9), LAME + hem(FI, .5, sides='btlr', line=False), rot=(0, 0, 8), pivot=(8.4, 24.9, 0), name='oosode')
    b.taper((6.2, 24.3, -2.7), (9.0, 25.5, 2.7), lacquer(LA) + hem(FI, .5, sides='tb', line=False), top=(.7, .92), shift=(-.4, 0), rot=(0, 0, -5), name='kanmuri')
    b.cbox((7.4, 25.5, 0), (1.0, .6, 1.4), rope('c.cord', along='x'), name='himo')


@part('armor/shell')
def a_shell(k):
    """蟲の甲。背から肩へ重なる殻（骸蟲）"""
    m = k.m
    mt = lambda s: scales(LA, w=2.4, l=1.6, seed=s, tone=.48) + hem(FI, .5, line=False)
    for q in range(4):
        y = 24.4 - q * 2.5
        bn = 'chest' if q < 2 else 'torso'
        for s in (1, -1):
            m[bn].taper((s * .05, y - 3.0, 2.3), (s * (4.9 - .35 * q), y, 4.6 - .3 * q), {'n': None, '*': mt(q)}, top=(.8, .55), bottom=(1.0, .75), shift=(s * -.2, -.6), rot=(0, 0, s * 2), name='kou')
    for q in range(3):
        m['arm_r'].taper((6.0 - .1 * q, 22.4 - 1.5 * q, -2.6), (9.3 - .25 * q, 25.0 - 1.5 * q, 2.6), mt(5 + q), top=(.55, .7), bottom=(1, 1), shift=(-.4, 0), rot=(0, 0, -10), name='kata')
    m['arm_r'].horn([(8.2, 24.4, 0), (10.0, 25.4, .3), (10.9, 27.4, .5)], .6, bone('c.fitting'), segs=5, n=4, smooth=False, name='toge')


# ---- 腕 ---------------------------------------------------------------------
@part('arm/tekkou', covers=[])
def r_tekkou(k):
    """手甲。布に鉄板三枚"""
    k.arm_guards('c.cloth2', PL, 'c.cord')


@part('arm/kote')
def r_kote(k):
    """籠手。鎖の袖に篠を並べる"""
    f, h = k.m['forearm_r'], k.m['hand_r']
    f.box((4, 15.0, -2), (8, 18.4, 2), chainmail(PL, LA), inflate=.27, name='kote')
    for q in range(4):
        f.box((8.2, 15.1, -1.95 + q * 1.0), (8.55, 18.7, -1.25 + q * 1.0), steel(PL, angle=88, seed=q, period=4), rot=(0, 0, -3), name='shino')
    for y in (15.2, 17.6):
        f.box((4, y, -2), (8, y + .7, 2), leather('c.leather'), inflate=.62, name='strap')
    h.box((8.02, 12.4, -1.7), (8.4, 15.1, 1.7), steel(PL, angle=80, period=5) + rivets([(.3, .3), (2.6, .3)], FI), name='handplate')
    h.box((4, 13.5, -2), (8, 14.1, 2), leather('c.leather'), inflate=.08, name='strap')


@part('arm/wrap')
def r_wrap(k):
    """腕の包帯。解けた端が揺れる"""
    k.m['forearm_r'].box((4, 14.95, -2), (8, 19.4, 2), bandage('c.wrap'), inflate=.13, name='wrap')

    def late():
        b = k.m.bone('wrapend_1', 'forearm_r', (8.1, 15.8, 1.6), dyn='scarf')
        b.surface([[(8.2, 15.9 - j * 1.3, 1.9 + j * .2), (8.2, 15.9 - j * 1.3, 1.0 + j * .2)] for j in range(4)], bandage('c.wrap', slant=0), smooth=False, name='wrapend')
    k.late.append(late)


@part('arm/gloves')
def r_gloves(k):
    """指先を出した手袋と革の当て"""
    k.m['hand_r'].box((4, 12.9, -2), (8, 15.4, 2), cloth('c.cloth2', fold=.3) + hem(None, .5), inflate=.13, name='glove')
    k.m['hand_r'].box((8.05, 13.2, -1.2), (8.35, 14.8, 1.2), leather('c.leather') + rivets([(.5, .5), (1.5, .5)], FI), name='pad')


@part('arm/fur')
def r_fur(k):
    """毛皮の腕巻き"""
    k.m['forearm_r'].taper((3.6, 15.2, -2.4), (8.4, 18.6, 2.4), fur('c.fur', length=1.2) + hole(ragged(1.0, 2.0)), bottom=(1.1, 1.1), name='fur')
    for y in (16.0, 17.5):
        k.m['forearm_r'].box((3.5, y, -2.5), (8.5, y + .5, 2.5), leather('c.leather'), name='strap')


@part('arm/ring')
def r_ring(k):
    """腕輪と数珠"""
    k.m['forearm_r'].box((4, 15.3, -2), (8, 15.9, 2), steel(FI, period=4), inflate=.22, name='ring')
    for q in range(10):
        a = 2 * math.pi * q / 10
        f = (abs(math.sin(a)) ** 6 + abs(math.cos(a)) ** 6) ** (-1 / 6)
        k.m['forearm_r'].cbox((6 + math.sin(a) * f * 2.35, 16.6, math.cos(a) * f * 2.35), (.95, .95, .95), lacquer('c.wood' if q else A), rot=(0, 45, 0), name='bead')


# ---- 脛 ---------------------------------------------------------------------
@part('leg/kyahan')
def l_kyahan(k):
    """布の脚絆。上下を紐で縛る"""
    k.leggings('c.cloth', 'cloth', 'c.cord')


part('leg/bandage')(lambda k: k.leggings('c.wrap', 'bandage', None))


@part('leg/suneate')
def l_suneate(k):
    """脛当て。鉄の篠を並べ、膝に立挙"""
    b, g = k.m['shin_r'], 1.95
    b.taper((.02, 1.0, -g), (3.9, 5.6, g), leather('c.leather', tone=.42), inflate=0, bottom=(.96, .96), minx=.02, name='suneate') if False else b.box((.03, 1.0, -2), (3.9, 5.6, 2), {'*': leather('c.leather', tone=.42)}, inflate=.10, name='suneate')
    for q in range(3):
        b.box((.45 + q * 1.12, 1.1, -2.62 + .1 * abs(q - 1)), (1.4 + q * 1.12, 6.0, -2.1), steel(PL, angle=86, seed=q, period=5) + hem(None, .5, sides='tb', line=False), name='shino')
    b.taper((.3, 5.8, -2.9), (3.65, 8.0, -2.2), steel(PL, angle=60, seed=5, period=6) + rivets([(1.5, .9)], FI), top=(.7, .7), shift=(0, .1), name='tateage')
    for y in (2.0, 4.6):
        b.box((.03, y, -2), (3.9, y + .5, 2), rope('c.cord', along='x'), inflate=.20, name='cord')


@part('leg/fur')
def l_fur(k):
    """毛皮の脛巻き"""
    k.m['shin_r'].taper((.02, 1.0, -2.45), (4.35, 5.6, 2.45), fur('c.fur', length=1.4) + hole(ragged(1.0, 2.0)), bottom=(1.08, 1.1), minx=.02, name='fur')
    for y in (2.2, 4.4):
        k.m['shin_r'].box((.02, y, -2.55), (4.45, y + .5, 2.55), leather('c.leather'), name='strap')


# ---- 履物 -------------------------------------------------------------------
@part('feet/tabi', covers=['feet'])
def f_tabi(k):
    """足袋に草鞋"""
    k.tabi('c.cloth2', 'c.straw', 'c.cord')
    k.m['shin_r'].box((.03, .4, -2), (3.9, 2.4, 2), cloth('c.cloth2', fold=.4), inflate=.06, name='tabi')


@part('feet/shiro', covers=['feet'])
def f_shiro(k):
    """白足袋に草履"""
    k.tabi('c.inner', 'c.lacquer', 'c.accent')
    k.m['shin_r'].box((.03, .4, -2), (3.9, 2.4, 2), cloth('c.inner', fold=.4), inflate=.06, name='tabi')


@part('feet/waraji', covers=[])
def f_waraji(k):
    """素足に草鞋"""
    b = k.m['foot_r']
    b.box((-.05 + .06, -.02, -3.0), (4.0, .32, 2.1), {'*': straw('c.straw', axis='y', bind=1.5)}, name='waraji')
    for z in (-1.2, .8):
        b.box((.02, .3, z), (3.95, 1.85, z + .5), rope('c.straw', along='x', pitch=1.5), inflate=.10, name='strap')
    k.m['shin_r'].box((.03, 1.9, -2), (3.9, 2.5, 2), rope('c.straw', along='x', pitch=1.5), inflate=.10, name='strap')


@part('feet/geta', covers=['feet'])
def f_geta(k):
    """下駄"""
    k.skin_r = 'c.skin'
    k.geta('c.accent')


@part('feet/kegutsu', covers=['feet'])
def f_kegutsu(k):
    """毛沓（山の者）"""
    b = k.m['foot_r']
    b.box((.02, 0, -2.1), (4.05, 1.9, 2.15), leather('c.leather'), name='kutsu')
    b.taper((.1, 0, -3.3), (3.95, 1.5, -1.9), leather('c.leather') + line(y=.9), top=(.9, .55), shift=(0, .3), name='kutsu')
    k.m['shin_r'].taper((.02, 1.4, -2.5), (4.4, 3.4, 2.5), fur('c.fur', length=1.2) + hole(ragged(.9, 2.2)), top=(.96, .96), minx=.02, name='fur')
