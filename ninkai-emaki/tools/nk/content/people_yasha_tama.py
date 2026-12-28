"""七忍夜叉・宵花火の玉緒。火の粉で裾の焦げた印半纏を片肌脱ぎ、腰に花火玉を鈴なりに提げ、背の筒に火矢を挿した花火師の姐さん。
結い上げた髪は毛先ほど火の色で、走ると火の粉のように散る。立っているだけで、もうすぐ何か上がりそうに見える"""
import math

import numpy as np

from ..model import V
from ..paint import *
from ..paint import L
from . import people_face as F
from .people import part
from .people_armor import solo
from .people_yasha import F_, _ring

# ================================================================ 顔: よく光る大きな目、上がった眉、歯を見せて笑う。鼻の頭と頬に煤
F.EYES['tama'] = (['KKKKK', '.WHDK', '.WDDw', '.WIiw', '..tt.'], 6)
F.BLINK['tama'] = (['.....', '.....', 'K...K', '.KKK.'], 6)
F.EYES['tama_warau'] = (['.....', '.KKK.', 'K...K', '.....', '..uu.'], 6)
F.BROWS['tama'] = ['...BBb', '.BBB..']
F.MOUTHS['tama'] = ['K....K', '.KTTTK', '..KRK.']
F.MARKS['tama_susu'] = F._m((9, '.......ss.......'), (10, '......stt.......'), (11, '...........xs...'), (12, '..........sxt...'), (13, '...........t....'), (5, '..s.............'))
F.MARKS['tama_beni'] = F._m((8, 'p..............p'), (9, 'pp............pp'), (11, '..uu........uu..'))

HI = (0x7A1408, 0xF0601A, 0xFFE27A)                      # 火
AKA = (0x5A0F10, 0xC8301E, 0xFF8A4A)
KON = (0x0A0F26, 0x1E2C5E, 0x5A74B8)


def hanabi_gara(cx, cy, r, base, seed=0, col=('#FFF2C0', '#F6B53A', '#E8562A', '#C23A6A')):
    """背に染め抜いた、開いた菊花火。芯から四重に色が変わり、筋の先が丸く光る"""
    def f(c):
        base(c)
        x, y = c.P[..., 0] - cx, c.P[..., 1] - cy
        d = np.hypot(x, y) / r
        a = np.arctan2(x, y)
        n = 18
        k = np.abs(((a / (2 * np.pi) * n + (np.floor(d * 4) % 2) * .5) % 1) - .5) * 2 * np.pi * d * r / n
        for i, h in enumerate(col):
            lo, hi = i / 4, (i + 1) / 4
            m = (c.P[..., 2] > .5) & (d >= lo) & (d < hi) & ((k < .30) | (d < .10) | ((d > hi - .09) & (k < .62)))
            c.fill(h, m, None)
            c.tone[m] = .56
    return L(f)


def kogashi(col='c.cloth', y=8., seed=0, tone=.46):
    """裾が火の粉で焦げた布。縁は炭、その内に橙の火がまだ生きている"""
    def f(c):
        cloth(col, fold=.6, seed=seed, tone=tone, slant=.3)(c)
        n = c.n3(.9, seed + 5, 3)
        q = c.P[..., 1] + (n - .5) * 5.0
        m = q < y
        c.fill('#17120F', m, None)
        c.tone[m] = .34
        e = (q >= y - .5) & (q < y + .7)
        glow(HI[1], None)(c) if False else None
        c.fill('#F0641A', e, None)
        c.tone[e] = .62
        w = (q >= y + .7) & (q < y + 2.0)
        c.fill('#7A2A12', w, None)
        c.tone[w] = .5
        s = c.n3(3.0, seed + 11, 1) > .90                                     # 火の粉の穴
        k = s & (q < y + 9) & ~m
        c.fill('#1A1210', k, None)
    return L(f)


@part('outer/yasha_hanten', drop=['nawa_ushiro*'])
def x_hanten(k):
    """片肌を脱いだ印半纏。紺地に朱の衿、背に開いた菊花火。裾は火の粉で焦げ、いつも後ろへ流れている"""
    m = k.m
    k.nomirror = True
    c = m['chest']
    co = lambda s, t=.46: cloth('c.cloth', fold=.6, seed=s, tone=t, slant=.25)
    L_ = lambda y, r, a0, a1, n=12: _ring(y, r, n=n, a0=a0, a1=a1, d=0)
    se = hanabi_gara(-.4, 18.8, 5.6, co(1))
    c.surface([L_(25.2, 3.6, 176, 344), L_(24.5, 5.2, 176, 344), L_(20.6, 5.6, 170, 344), L_(16.0, 5.5, 160, 344)], se, smooth=False, name='hanten')
    c.surface([L_(20.4, 5.2, 12, 176), L_(18.2, 5.9, 12, 176), L_(15.8, 5.8, 12, 168)], se, smooth=False, name='hanten')
    # 朱の衿。左の肩から、右の脇へ斜めに落ちる。白く「玉」の字の代わりに、火の筋
    er = stripe('c.trim', .30, .45, .62) if False else cloth('c.accent', fold=.3, tone=.50)
    c.tube([(-3.4, 25.6, 1.8), (-3.8, 25.5, -1.2), (-2.6, 22.4, -3.8), (-1.6, 18.4, -4.1), (-1.4, 15.8, -3.9)], [.75, .8, .85, .85, .75], er, segs=4, n=9, squash=.5, smooth=False, name='eri')
    c.tube([(-3.4, 25.6, 1.8), (-1.2, 25.4, 3.5), (2.2, 22.8, 4.1), (4.9, 20.2, 2.4), (5.2, 19.0, -.8), (3.8, 17.8, -3.6), (2.2, 15.8, -3.9)], [.75, .8, .8, .75, .75, .75, .7], er, segs=4, n=12, squash=.5, smooth=False, name='eri')
    # 脱いだ右の袖が、腰の横から後ろへ垂れて踊る
    b = m.bone('sode_ochi1', 'torso', (5.0, 17.6, 1.6), dyn=dict(stiff=.12, damp=.80, grav=.55, drag=.8, limit=[60, 30, 50]))
    b2 = m.bone('sode_ochi2', b.name, (6.0, 12.4, 2.6), dyn=dict(stiff=.08, damp=.82, grav=.5, drag=.9, limit=[70, 34, 60]))
    b.taper((3.6, 12.2, .2), (7.0, 18.8, 3.4), {'u': None, '*': co(3)}, top=(.65, .6), rot=(-6, 0, 10), pivot=(5, 17.6, 1.6), name='sode')
    b2.taper((3.4, 6.2, .3), (7.6, 12.8, 3.8), {'d': cloth('c.accent', tone=.42), 'u': None, '*': kogashi('c.cloth', 8.2, 4)}, top=(.8, .8), rot=(-6, 0, 10), pivot=(5, 17.6, 1.6), name='sode')
    # 裾 六枚。前は開き、後ろへ向かって長い
    cuts = ((26, 74), (74, 126), (126, 180), (180, 234), (234, 286), (286, 334))
    for q, (a0, a1) in enumerate(cuts):
        am = math.radians((a0 + a1) / 2)
        long = (8.4, 6.6, 4.2, 4.2, 6.6, 8.4)[q]
        out = (7.0, 8.0, 9.6, 9.6, 8.0, 7.0)[q]
        px = lambda r, y, z=.88: V(-r * math.sin(am) * F_(am), y, -r * z * math.cos(am) * F_(am) + .2)
        d = dict(stiff=.13, damp=.82, grav=.45, drag=.85, limit=[60, 16, 32])
        b1 = m.bone(f'han_{"abcdef"[q]}_1', 'torso', px(5.6, 16.2), dyn=dict(d))
        b2 = m.bone(f'han_{"abcdef"[q]}_2', b1.name, px(6.4, 11.4), dyn=dict(d, stiff=.08, limit=[74, 18, 40]))
        g = lambda y, r, j=0, dd=0.: _ring(y, r, n=4, a0=a0 - 1.5, a1=a1 + 1.5, jit=j, d=dd)
        hs = hole(ragged(1.5, 1.8, 50 + q))
        b1.surface([g(16.8, 5.55), g(14.2, 5.95), g(11.2, 6.5)], co(10 + q), smooth=False, two_sided=False, name='suso')
        b2.surface([g(11.4, 6.45), g((11.4 + long) / 2, 7.2), g(long, out, 1, .7)], kogashi('c.cloth', long + 1.5, 20 + q) + hs, smooth=False, two_sided=False, name='suso')
        r = lambda y, rr, j=0, dd=0.: g(y, rr, j, dd)[::-1]
        b1.surface([r(16.8, 5.43), r(14.2, 5.83), r(11.2, 6.38)], cloth('c.accent', fold=.5, tone=.44, seed=q), smooth=False, two_sided=False, name='ura')
        b2.surface([r(11.4, 6.33), r((11.4 + long) / 2, 7.08), r(long + .05, out - .12, 1, .7)], kogashi('c.accent', long + 1.2, 30 + q, .42) + hs, smooth=False, two_sided=False, name='ura')
    # 左の筒袖。肘で折り返して朱が出る
    a, fa = m['arm_l'], m['forearm_l']
    a.box((-8, 18.0, -2), (-4, 24, 2), co(31), inflate=.60, name='sode')
    fa.taper((-8.5, 16.4, -2.6), (-3.5, 19.6, 2.7), {'u': None, 'd': cloth('c.accent', tone=.34), '*': cloth('c.accent', fold=.5, tone=.48, seed=5)}, top=(.88, .88), name='sode')
    # 白と朱の、太い襷綱。左の肩から右の腰へ
    c.tube([(-3.9, 24.8, -2.6), (-1.2, 22.2, -4.6), (2.6, 18.2, -4.9), (4.8, 15.6, -3.2)], .62, rope('c.wrap', pitch=1.1), segs=6, n=9, smooth=False, name='tsuna')
    c.tube([(-3.9, 24.8, 2.6), (-1.2, 21.8, 5.0), (2.6, 18.0, 5.2), (4.8, 15.6, 3.2)], .62, rope('c.wrap', pitch=1.1), segs=6, n=9, smooth=False, name='tsuna')
    c.tube([(-3.9, 24.8, 2.6), (-4.4, 25.6, 0), (-3.9, 24.8, -2.6)], .62, rope('c.wrap', pitch=1.1), segs=6, n=5, smooth=False, name='tsuna')


def tama_(b, c, r, col, seed=0, obi=True):
    """花火玉ひとつ。藁紙を重ね貼りした玉に、色の帯と、頭の導火線"""
    x, y, z = c
    pr = [(.02, r)] + [(r * math.sin(a), r * math.cos(a)) for a in np.radians((28, 56, 90, 124, 152))] + [(.02, -r)]
    kami = L(lambda q: (paper('c.straw', tone=.50, seed=seed)(q), q.tone.__iadd__(-.13 * (np.abs(((q.P[..., 1] - y) * .9 + (q.P[..., 0] - x) * .5) % 1.1) < .16))))
    b.lathe(pr, kami, center=c, segs=10, smooth=False, name='tama')
    if obi:
        b.lathe([(r * 1.0, r * .26), (r * 1.06, 0), (r * 1.0, -r * .26)], cloth(col, tone=.52, fold=.1), center=c, segs=10, smooth=False, name='obi')
    b.lathe([(.05, r * 1.42), (r * .24, r * 1.34), (r * .30, r * .94)], lacquer('c.accent', tone=.46), center=c, segs=6, smooth=False, name='ryuzu')


@solo('gear/yasha_tamaobi')
def g_tamaobi(k):
    """腰に、花火玉を鈴なりに。左右に三つずつ、後ろの腰には綱で縛った尺玉をひとつ背負う"""
    m = k.m
    t = m['torso']
    for y in (15.2, 14.0):
        t.lathe([(4.9, .62), (5.35, 0), (4.9, -.62)], rope('c.wrap', pitch=1.0, along='x'), center=(0, y, .1), segs=16, square=.35, smooth=False, name='obi')
    COL = ('c.accent', 'c.fitting', 'c.trim', 'c.accent', 'c.trim', 'c.fitting')
    for i, (a, r, ln) in enumerate(((52, 1.45, 3.0), (84, 1.7, 4.4), (116, 1.4, 3.2), (-52, 1.5, 3.6), (-84, 1.7, 2.8), (-116, 1.4, 4.0))):
        q = math.radians(a)
        o = V(5.3 * math.sin(q) * F_(q), 14.4, -4.9 * math.cos(q) * F_(q))
        b = m.bone(f'tama_{i}', 'torso', tuple(o), dyn=dict(stiff=.10, damp=.80, grav=.8, drag=.45, limit=[46, 24, 46]))
        e = o + V(.9 * math.sin(q), -ln, -.8 * math.cos(q))
        b.tube([tuple(o), tuple((o + e) / 2 + V(.3 * math.sin(q), 0, 0)), tuple(e + V(0, r * 1.2, 0))], .16, rope('c.accent', pitch=.6), segs=4, n=4, smooth=False, name='himo')
        tama_(b, tuple(e), r, COL[i], i)
    # 後ろの尺玉
    b = m.bone('shakudama', 'torso', (0, 16.0, 4.4), dyn=dict(stiff=.24, damp=.74, grav=.6, drag=.3, limit=[16, 10, 14]))
    c = (0, 15.2, 8.0)
    tama_(b, c, 3.5, 'c.accent', 9, False)
    for ax in (('x', 0), ('z', 0), ('y', 0)):
        b.torus(c, 3.62, .34, rope('c.wrap', pitch=.8), axis=ax[0], segs=16, ring=4, name='shimenawa')
    for s in (1, -1):
        b.tube([(s * 1.6, 18.2, 6.6), (s * 3.2, 17.0, 4.6), (s * 4.4, 15.2, 2.6)], .3, rope('c.wrap', pitch=.8), segs=5, n=5, smooth=False, name='himo')
    # 前に垂らした綱の端と、火打ちの袋
    h = m.bone('tsunahashi', 'torso', (1.2, 14.0, -4.6), dyn=dict(stiff=.10, damp=.80, grav=.8, drag=.6, limit=[60, 24, 40]))
    for j, x in enumerate((.6, 1.9)):
        h.tube([(x, 14.2, -4.9), (x + .2, 11.4, -5.3), (x + .1, 8.6 - j * 1.4, -5.1)], [.42, .40, .36], rope('c.wrap', pitch=.8), segs=5, n=4, smooth=False, name='tsuna')
        h.taper((x - .55, 5.8 - j * 1.4, -5.7), (x + .75, 8.8 - j * 1.4, -4.5), hair('c.wrap', tone=.58), top=(.6, .6), name='fusa')


@solo('gear/yasha_hiya')
def g_hiya(k):
    """背に斜めの竹筒。龍勢（尾の長い火矢）を五本挿し、導火線がまとめて垂れる"""
    m = k.m
    c = m['chest']
    R = (0, 0, -24)
    pv = (-1.0, 21, 5.4)
    c.lathe([(.05, -6.4), (1.9, -6.2), (2.05, -5.6), (1.95, 5.0), (2.15, 5.4), (2.15, 6.0), (1.7, 6.0), (1.7, 3.0), (.05, 2.9)][::-1], wood('c.wood', tone=.50), center=(-1.0, 19.6, 6.0), segs=10, rot=R, pivot=pv, smooth=False, name='tsutsu')
    for y in (-3.6, 2.8):
        c.lathe([(2.05, .5), (2.32, 0), (2.05, -.5)], rope('c.accent', pitch=.6, along='x'), center=(-1.0, 19.6 + y, 6.0), segs=10, rot=R, pivot=pv, smooth=False, name='maki')
    for i, (x, z, h, a) in enumerate(((-.7, .3, 6.0, -5), (.6, -.5, 7.8, 3), (.1, .7, 9.2, 0), (-.5, -.7, 4.8, -9), (.9, .5, 5.4, 9))):
        g = dict(rot=(0, 0, -24 + a), pivot=(-1.0, 24.0, 6.0))
        o = (-1.0 + x, 24.6 + h, 6.0 + z)
        c.tube([(o[0], 22.6, o[2]), (o[0], o[1] - 3.0, o[2])], .17, wood('c.straw', tone=.56), segs=4, n=2, smooth=False, name='ya', **g)
        c.lathe([(.04, 2.2), (.5, 1.2), (.66, .6), (.66, -2.6), (.40, -2.8)], cloth(('c.accent', 'c.trim', 'c.fitting', 'c.accent', 'c.trim')[i], tone=.52, fold=.1), center=o, segs=7, smooth=False, name='yazutsu', **g)
        c.lathe([(.70, .3), (.74, 0), (.70, -.3)], flat('c.wrap', .56), center=(o[0], o[1] - .4, o[2]), segs=7, smooth=False, name='yaobi', **g)
    b = m.bone('hinawa', 'chest', (1.4, 26.4, 6.4), dyn=dict(stiff=.08, damp=.84, grav=.8, drag=.6, limit=[80, 40, 80]))
    for j in range(3):
        b.tube([(1.2 + j * .3, 26.6, 6.6), (2.6 + j * .4, 24.0 - j, 7.4), (2.4 + j * .6, 20.6 - j * 1.4, 7.6)], .13, rope('c.wrap', pitch=.5), segs=4, n=5, smooth=False, name='hinawa')


@part('arm/yasha_hibuse')
def r_hibuse(k):
    """右腕は素肌に晒を巻き、前腕に焦げた革の小手。左は手甲。指先は煤で黒い"""
    k.nomirror = True
    a, f, h = k.m['arm_r'], k.m['forearm_r'], k.m['hand_r']
    a.box((4, 18.4, -2), (8, 21.4, 2), {'u': None, 'd': None, '*': bandage('c.wrap', tone=.58, seed=2)}, inflate=.14, name='sarashi')
    f.box((4, 15.0, -2), (8, 19.2, 2), {'u': None, 'd': None, '*': leather('c.leather', tone=.44, wear=.9)}, inflate=.42, name='kote')
    for y in (15.8, 17.2, 18.6):
        f.lathe([(2.5, .26), (2.72, 0), (2.5, -.26)], rope('c.accent', pitch=.6, along='x'), center=(6, y, 0), segs=12, square=.5, smooth=False, name='himo')
    for x, n in ((6, 'hand_r'), (-6, 'hand_l')):
        k.m[n].box((x - 2, 12.0, -2), (x + 2, 13.4, 2), ink(tone=.34, seed=4) + hole(lambda c: c.P[..., 1] + (c.n3(1.2, 8, 2) - .5) * 2 < 13.2), inflate=.05, name='susu')
    f = k.m['forearm_l']
    f.box((-8, 14.0, -2), (-4, 16.6, 2), {'u': None, 'd': None, '*': cloth('c.cloth2', tone=.44, fold=.3)}, inflate=.30, name='tekkou')


@solo('head/yasha_tama', drop=['hair_*', 'topknot*', 'ponytail_1', 'twin_*', 'braid*', 'kanzashi*'])
def h_tama(k):
    """豆絞りの捻り鉢巻。高く結い上げた髪は、根元の煤色から毛先の火の色へ変わり、松明のように後ろへ燃え上がる。簪は、小さな花火玉"""
    h, m = k.m['head'], k.m

    def w(s, d=0., y0=None, y1=None):
        """毛先へ向かって火の色へ。y0=根元 y1=先（後ろへ流れる束は z で測る）"""
        base = hair('c.hair', tone=.50 - d, seed=s, flow=.3)
        if y0 is None:
            return base
        def f(c):
            base(c)
            q = np.clip((c.P[..., 2] - y0) / (y1 - y0), 0, 1) + (c.n3((3, .8, .8), s + 3, 2) - .5) * .5
            t = c.tone.copy()
            c.fill('#C23A18', q > .34, None)
            c.fill('#F07A22', q > .58, None)
            c.fill('#FFD060', q > .82, None)
            c.tone[:] = np.where(q > .34, .40 + (t - .5) * .8 + .22 * np.clip(q, 0, 1), t)
        return L(f)
    h.taper((-4.35, 29.4, -3.6), (4.35, 32.8, 4.5), {'d': None, '*': w(1)}, top=(.88, .88), shift=(0, .2), name='kami')
    h.taper((-4.45, 24.0, 1.0), (4.45, 30.0, 4.65), {'u': None, '*': w(2, .04)}, bottom=(.80, .75), name='kami')
    # 前髪: 真ん中で跳ね、左へ流れる太い束と、右の短い束
    for x0, x1, y1, r, z in ((-.6, 1.8, 28.8, -16, -4.55), (1.4, 3.4, 28.0, -10, -4.5), (3.0, 4.6, 25.6, -5, -4.3), (-2.2, .2, 29.4, 14, -4.6), (-3.8, -1.6, 28.4, 18, -4.5), (-4.6, -3.1, 25.0, 6, -4.3)):
        h.taper((x0, y1, z - .45), (x1, 32.6, z + .55), w(5 + int(x0 * 3)), bottom=(.22, .6), rot=(0, 0, r * .5), pivot=((x0 + x1) / 2, 32, z), name='maegami')
    for s in (1, -1):                                                          # 逆立つ頭の毛
        for j in range(3):
            h.tube([(s * (.8 + j * 1.3), 32.0 - j * .4, -3.0 + j * .9), (s * (1.0 + j * 1.3), 33.5 - j * .5, -.8 + j), (s * (1.2 + j * 1.5), 33.9 - j * .7, 2.6 + j * 1.0)], [.6, .8, .06], w(9 + j + 3 * s), segs=4, n=4, smooth=False, name='tatsuge')
        b = m.bone('bin_r' if s > 0 else 'bin_l', 'head', (s * 4.2, 28.4, -3.6), dyn=dict(stiff=.16, damp=.80, grav=.5, drag=.7, limit=[44, 20, 34]))
        b.taper((s * 4.2 - .6, 21.6, -4.1), (s * 4.2 + .6, 28.8, -2.9), hair('c.hair', tone=.48, seed=20 + s, tip=.4, tipc='#F07A22'), bottom=(.12, .3), name='bin')
    # 捻り鉢巻。右の額で結んで、端が二本跳ねる
    P = [V(4.75 * math.sin(a) * F_(a), 30.0 + .5 * math.cos(a), -4.75 * math.cos(a) * F_(a)) for a in np.radians(np.linspace(0, 360, 21))]
    def mame(c):
        rope('c.wrap', pitch=1.3, along='y')(c)
        q = (c.n3(2.4, 7, 1) > .74)
        c.fill('#2A3E7A', q, None)
    h.tube([tuple(p) for p in P], .78, L(mame), segs=6, n=21, smooth=False, name='hachimaki')
    kn = V(3.2, 30.4, -5.2)
    h.cbox(tuple(kn), (1.7, 1.7, 1.2), L(mame), rot=(0, 0, 35), name='hachimaki')
    for j, (dx, dy) in enumerate(((3.2, 2.6), (3.8, .2))):
        b = m.bone(f'hachi_{j}', 'head', tuple(kn), dyn=dict(stiff=.22, damp=.74, grav=.4, drag=.6, limit=[40, 30, 40]))
        b.taper((kn[0] + .2, kn[1] - .7, kn[2] - .35), (kn[0] + 4.0, kn[1] + .7, kn[2] + .35), L(mame), rot=(0, 0, math.degrees(math.atan2(dy, dx))), pivot=tuple(kn), name='hachimaki')
    # 簪の花火玉
    h.tube([(-6.4, 34.6, 1.6), (4.6, 33.4, 2.4)], .20, brass(tone=.58), segs=5, n=2, smooth=False, name='kanzashi')
    tama_(h, (-7.0, 34.7, 1.5), 1.15, 'c.accent', 40)
    kb = m.bone('kanzashi_fusa', 'head', (-7.0, 33.6, 1.5), dyn=dict(stiff=.08, damp=.82, grav=.8, drag=.6, limit=[70, 40, 70]))
    for j in range(3):
        kb.tube([(-7.3 + j * .3, 33.6, 1.3 + j * .2), (-7.4 + j * .4, 30.6 - j * .5, 1.5)], .11, flat('c.fitting', .6), segs=3, n=2, smooth=False, name='fusa')
    # 結い上げた束: 太い綱で根を縛り、四節で燃え上がる
    h.lathe([(1.9, 1.2), (2.35, .6), (2.2, -.6), (1.7, -1.1)], rope('c.accent', pitch=.8, along='x'), center=(0, 33.0, 3.6), segs=10, rot=(38, 0, 0), pivot=(0, 33, 3.6), smooth=False, name='motoyui')
    N = [(34.0, 4.6, 2.0), (36.6, 7.4, 3.2), (36.8, 11.6, 3.1), (34.6, 15.6, 2.3), (31.8, 19.4, .10)]
    pa = 'head'
    for i in range(4):
        b = m.bone(f'taimatsu_{i + 1}', pa, (0, N[i][0], N[i][1]), dyn=dict(stiff=(.30, .20, .14, .10)[i], damp=.78, grav=(.10, .16, .22, .26)[i], drag=.85, limit=[(26, 36, 44, 52)[i], (26, 34, 40, 46)[i], 20]))
        pa = b.name
        p, q = V(0, N[i][0], N[i][1]), V(0, N[i + 1][0], N[i + 1][1])
        e = q + (q - p) * .08 if i < 3 else q
        b.tube([tuple(p), tuple((p + e) / 2 + V(0, .5, 0)), tuple(e)], [N[i][2], (N[i][2] + N[i + 1][2]) / 2 + .35, N[i + 1][2]], w(50 + i, 0, 6.0, 19.0), segs=8, n=5, smooth=False, name='taba')
        for s in (1, -1) if i else ():                                         # 横へ割れる炎の毛束
            o = (p + q) / 2 + V(s * N[i][2] * .55, .3, 0)
            d = (q - p) / np.linalg.norm(q - p)
            t = m.bone(f'taimatsu_{i + 1}{"r" if s > 0 else "l"}', b.name, tuple(o), dyn=dict(stiff=.16, damp=.78, grav=.14, drag=.9, limit=[40, 36, 30]))
            t.tube([tuple(o), tuple(o + d * 2.6 + V(s * 1.5, 1.0, 0)), tuple(o + d * 5.6 + V(s * 2.2, 2.6 - i * .5, 0))], [1.1, 1.0, .06], w(60 + i * 2 + s, .02, 6.0, 18.0), segs=5, n=5, smooth=False, name='taba')
