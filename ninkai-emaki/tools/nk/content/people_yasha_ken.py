"""七忍夜叉・言霊の硯海。反故の紙を継いだ紙衣（かみこ）、背から長く引く巻紙、穂先を墨に浸けた髭。立っているだけで、書きかけの巻物に見える"""
import math
import os

import numpy as np
from PIL import Image

from ..model import V
from ..paint import *
from ..paint import L
from . import people_face as F
from .people import part
from .people_armor import solo
from .people_yasha import F_, _ring

# ================================================================ 硯海の顔: 笑い皺に沈んだ細い目、書く時だけ見開く。頬に墨の指の跡
F.EYES['ken'] = (['.KK.', 'K..K', '.ss.'], 7)
F.BLINK['ken'] = (['....', 'KKKK', '.ss.'], 7)
F.EYES['ken_aku'] = (['KKKKK', 'KwwwK', 'wKHKw', 'KwKwK', '.tts.'], 6)
F.BROWS['ken'] = ['.bb.']
F.MOUTHS['ken'] = ['.oo.']
F.MOUTHS['ken_warau'] = ['m....m', 'KTTTTK', '.KRRK.']
F.MARKS['ken_shiwa'] = F._m((1, '...ttt....ttt...'), (3, '....tttttttt....'), (7, 't..............t'), (8, 'tt............tt'), (9, '.t..o......o..t.'), (10, '...o........o...'), (11, '..o..........o..'))
F.MARKS['ken_sumi'] = F._m((8, '...........KK...'), (9, '..........KKK...'), (10, '.............K..'), (2, '..K.............'))

_g = {}


def _ji(name='glyph.png', n=128):
    """字の絵（アルファ）。n=一コマの大きさ"""
    if name not in _g:
        p = os.path.join(os.path.dirname(__file__), '../../../src/main/resources/assets/ninkai/textures/fx', name)
        a = np.asarray(Image.open(p).convert('RGBA'), np.float32)[..., 3] / 255
        k = [a[y * n:y * n + n, x * n:x * n + n] for y in range(a.shape[0] // n) for x in range(a.shape[1] // n)]
        _g[name] = [q for q in k if q.mean() > .03]
    return _g[name]


# 5x5 の点で書いた、反故の字
_MOJI = [[r for r in q.split('/')] for q in (
    '#####/#...#/#####/#...#/#####', '..#../#####/#.#.#/#####/..#..', '..#../#####/.###./#.#.#/..#..', '..#../#####/..#../.#.#./#...#', '..#../#.#.#/#.#.#/#.#.#/#####', '#.#.#/#.#.#/#.#.#/#.#.#/#...#',
    '#####/..#../#####/..#../#####', '..#../.###./..#../..#../#####', '#####/#.#.#/#####/#.#.#/#####', '..#../..#../.#.#./.#.#./#...#', '#####/..#../..##./..#../..#..', '.#.../#####/.#.#./#..#./...##',
    '..#../#####/#...#/.###./.#.#.', '#.#.#/.#.#./#####/..#../.#.#.', '#####/#.#../###.#/#.#.#/#.###', '..#../.#.#./#####/..#../#####')]
_MM = np.array([[[ch == '#' for ch in r] for r in q] for q in _MOJI])


def fumi(seed=0, tone=.57, cell=(7, 6), ox=0, **_):
    """反故紙。縦書きの字の列。墨の薄い列、書きさし、朱の丸の直しが混じる。字は点で打つ（ほかの布と同じ粗さ）"""
    def f(c):
        paper('c.cloth', tone=tone, seed=seed)(c)
        s, t = np.floor(c.s + .01).astype(int) + ox, np.floor(c.t + .01).astype(int)
        W, H = cell
        ix, iy, u, v = s // W, t // H, s % W, t % H
        h = (ix * 7919 + iy * 104729 + seed * 1299709) % 9973
        ok = (u < 5) & (v < 5)
        m = np.zeros(s.shape, bool)
        m[ok] = _MM[h[ok] % len(_MM), v[ok], u[ok]]
        m &= ~(((ix * 31 + seed) % 5 == 0) & (iy % 9 > 4))
        pale = (ix * 13 + seed) % 3 == 0
        t_ = c.tone.copy()
        c.fill('#211F26', m, None)
        c.tone[:] = t_
        c.tone[m] = np.where(pale, .66, .44)[m]
        r = ((ix * 17 + iy * 5 + seed) % 29 == 0) & ((u == 6) | (v == 5) & (u < 6))
        c.fill('#B23A26', r, None)
        k = u == 6
        c.tone[k & ~r] -= .05                                                   # 紙の折り筋
    return L(f)


def ooji(ch=0, cx=0., cy=20., size=9., base=None, seed=0):
    """背の大きな一字。ch=kotodama の番号"""
    def f(c):
        (base or fumi(seed=seed))(c)
        G = _ji('kotodama.png', 160)[ch]
        u, v = (c.P[..., 0] - cx) / size + .5, -(c.P[..., 1] - cy) / size + .5
        ok = (u >= 0) & (u < 1) & (v >= 0) & (v < 1)
        m = np.zeros(u.shape, bool)
        m[ok] = G[(v[ok] * 160).astype(int), (u[ok] * 160).astype(int)] > .45
        c.fill('#141318', m, None)
        c.tone[m] = .40
    return L(f)


def sumi_hake(col='c.cloth', y=12., seed=0, tone=.5, base=None):
    """下から墨が吸い上がった布や毛。y より下が黒い"""
    def f(c):
        (base or cloth(col, seed=seed, tone=tone))(c)
        n = c.n3(1.1, seed + 9, 2)
        q = c.P[..., 1] + (n - .5) * 3.2
        m = q < y
        c.fill('#17161B', m, None)
        c.tone[m] = .40 + (n[m] - .5) * .3
        w = (q >= y) & (q < y + 1.1)
        c.tone[w] -= .22
    return L(f)


@part('outer/yasha_kamiko', drop=['nawa_ushiro*'])
def x_kamiko(k):
    """紙衣。反故を継いだ厚い紙の羽織。右の肩は脱いで腰へ垂らし、裾は床へ引く。歩くと、字の列がゆっくり波打つ"""
    m = k.m
    k.nomirror = True
    c = m['chest']
    f = lambda s, **q: fumi(seed=s, **q)
    # 胴: 左の肩は着たまま、右は胸の下まで落ちている
    L_ = lambda y, r, a0, a1, n=12: _ring(y, r, n=n, a0=a0, a1=a1, d=0)
    c.surface([L_(25.2, 3.7, 178, 352), L_(24.4, 5.35, 178, 352), L_(20.4, 5.75, 172, 352), L_(16.2, 5.75, 160, 352)], f(1), smooth=False, name='kamiko')
    c.surface([L_(20.6, 5.35, 10, 178), L_(18.4, 6.0, 10, 178), L_(16.0, 5.9, 10, 170)], f(2), smooth=False, name='kamiko')
    # 落とした右の袖が、腰の後ろから長く垂れる
    b = m.bone('sode_ochi1', 'torso', (4.8, 18.0, 2.8), dyn=dict(stiff=.16, damp=.80, grav=.7, drag=.6, limit=[46, 24, 40]))
    b2 = m.bone('sode_ochi2', b.name, (5.6, 12.2, 3.6), dyn=dict(stiff=.10, damp=.82, grav=.7, drag=.7, limit=[56, 28, 46]))
    b.taper((3.0, 12.0, 1.6), (7.0, 19.4, 4.4), {'u': None, '*': f(3)}, top=(.7, .6), rot=(-8, 0, 6), pivot=(4.8, 18, 2.8), name='sode')
    b2.taper((3.0, 4.6, 2.0), (8.2, 12.6, 5.0), {'d': cloth('c.inner', tone=.4), 'u': None, '*': f(4)}, top=(.82, .84), rot=(-8, 0, 6), pivot=(4.8, 18, 2.8), name='sode')
    # 襟。藍の返しが喉から腹へ、斜めに走る
    c.tube([(-3.7, 25.6, 1.6), (-3.9, 25.6, -1.2), (-2.6, 22.6, -3.9), (.6, 18.8, -4.3), (3.4, 16.4, -3.9)], [.7, .75, .8, .8, .7], cloth('c.inner', fold=.3, tone=.44), segs=4, n=9, squash=.55, smooth=False, name='eri')
    c.tube([(-3.7, 25.6, 1.6), (-1.6, 25.7, 3.6), (1.8, 23.6, 4.0), (4.6, 20.4, 2.6), (4.9, 18.4, -.6), (3.6, 17.0, -3.4)], [.7, .75, .75, .7, .7, .6], cloth('c.inner', fold=.3, tone=.44), segs=4, n=10, squash=.55, smooth=False, name='eri')
    # 裾 七枚。後ろほど長く床を引く
    cuts = ((12, 56), (56, 104), (104, 152), (152, 208), (208, 256), (256, 304), (304, 348))
    for q, (a0, a1) in enumerate(cuts):
        am = math.radians((a0 + a1) / 2)
        long = (4.6, 3.0, 1.0, .35, 1.0, 3.0, 4.6)[q]
        out = (7.0, 7.6, 8.8, 10.4, 8.8, 7.6, 7.0)[q]
        px = lambda r, y, z=.88: V(-r * math.sin(am) * F_(am), y, -r * z * math.cos(am) * F_(am) + .2)
        d = dict(stiff=.17, damp=.82, grav=.55, drag=.70, limit=[46, 14, 26])
        b1 = m.bone(f'kami_{"abcdefg"[q]}_1', 'torso', px(5.6, 16.4), dyn=dict(d))
        b2 = m.bone(f'kami_{"abcdefg"[q]}_2', b1.name, px(6.6, 9.4), dyn=dict(d, stiff=.10, limit=[60, 16, 34]))
        g = lambda y, r, j=0, dd=0.: _ring(y, r, n=4, a0=a0 - 1.5, a1=a1 + 1.5, jit=j, d=dd)
        mt = lambda s: ooji(3 if False else 6, 0, 8.4, 9.6, fumi(seed=20 + q), q) if q == 3 else fumi(seed=20 + q)
        hs = hole(ragged(1.1, 1.7, 40 + q))
        b1.surface([g(17.0, 5.7), g(13.2, 6.15), g(9.2, 6.8)], mt(0), smooth=False, two_sided=False, density=2, name='suso')
        b2.surface([g(9.4, 6.75), g(5.4, 7.5), g(long, out, 1, .5)], mt(1) + hs, smooth=False, two_sided=False, density=2, name='suso')
        r = lambda y, rr, j=0, dd=0.: g(y, rr, j, dd)[::-1]
        b1.surface([r(17.0, 5.58), r(13.2, 6.03), r(9.2, 6.68)], cloth('c.inner', fold=.5, tone=.40, seed=q), smooth=False, two_sided=False, name='ura')
        b2.surface([r(9.4, 6.63), r(5.4, 7.38), r(long + .05, out - .12, 1, .5)], cloth('c.inner', fold=.5, tone=.38, seed=9 + q) + hs, smooth=False, two_sided=False, name='ura')
    # 左の大袖
    a, fa = m['arm_l'], m['forearm_l']
    a.box((-8, 18.2, -2), (-4, 24, 2), fumi(seed=31), inflate=.62, density=2, name='sode')
    fa.taper((-8.6, 13.6, -2.7), (-3.4, 19.0, 3.4), {'u': None, 'd': cloth('c.inner', tone=.30), '*': fumi(seed=32)}, top=(.86, .80), density=2, name='sode')
    s = m.bone('tamoto_l', 'forearm_l', (-6, 15.0, 2.6), dyn=dict(stiff=.16, damp=.80, grav=.8, drag=.55, limit=[50, 14, 30]))
    s.taper((-8.3, 7.4, .6), (-3.7, 15.2, 4.4), {'u': None, 'd': cloth('c.inner', tone=.30), '*': fumi(seed=33)}, top=(1, .7), density=2, name='tamoto')
    # 腰に帯がわりの藍の紐を二重、朱の細紐
    t = m['torso']
    for y in (15.6, 14.5):
        t.lathe([(5.0, .55), (5.35, 0), (5.0, -.55)], rope('c.inner', pitch=.9, along='x'), center=(0, y, .1), segs=16, square=.35, smooth=False, name='himo')
    t.lathe([(5.2, .22), (5.55, 0), (5.2, -.22)], rope('c.accent', pitch=.7, along='x'), center=(0, 15.05, .1), segs=16, square=.35, smooth=False, name='himo')


@part('arm/yasha_sumiude')
def r_sumiude(k):
    """右腕は肩まで素肌。指から肘の上まで、長年の墨が染みて抜けない。二の腕に朱の筆留めの紐"""
    a, f, h = k.m['arm_r'], k.m['forearm_r'], k.m['hand_r']
    ab = lambda lo, s: hole(lambda c: c.P[..., 1] + (c.n3(1.2, s, 2) - .5) * 4.2 < lo)
    f.box((4, 14.95, -2), (8, 19.0, 2), {'u': None, 'd': None, '*': ink(tone=.36, seed=3) + ab(17.6, 5)}, inflate=.05, name='sumi')
    h.box((4, 12.0, -2), (8, 15.0, 2), {'u': None, '*': ink(tone=.32, seed=4)}, inflate=.06, name='sumi')
    a.lathe([(2.35, .5), (2.62, 0), (2.35, -.5)], rope('c.accent', pitch=.7, along='x'), center=(6, 20.8, 0), segs=12, square=.5, smooth=False, name='himo')
    t = k.m.bone('udehimo', 'arm_r', (8.4, 20.8, 0), dyn=dict(stiff=.08, damp=.84, grav=.8, drag=.7, limit=[70, 40, 70]))
    for j in range(2):
        t.tube([(8.5, 20.8, -.3 + j * .6), (9.0, 18.4, -.5 + j), (8.8, 15.8 - j, -.6 + j * 1.3)], [.17, .15, .13], rope('c.accent', pitch=.6), segs=4, n=4, smooth=False, name='himo')
    # 背から右脇へ、藍の下着の肩が残る
    c = k.m['chest']
    c.box((3.6, 16.4, -2.35), (4.45, 23.4, 2.35), cloth('c.inner', tone=.40), inflate=.05, name='shitagi')


@part('feet/yasha_sumiashi')
def f_sumiashi(k):
    """裸足。足の裏から踝の上まで墨。歩けば紙の上に跡が残る"""
    for s, n in ((1, 'shin_r'), (-1, 'shin_l')):
        x0, x1 = sorted((s * 0.02, s * 4.0))
        k.m[n].box((x0, 0, -2), (x1, 4.6, 2), {'u': None, '*': ink(tone=.34, seed=7 + s) + hole(lambda c: c.P[..., 1] + (c.n3(1.1, 8, 2) - .5) * 3.4 < 2.7)}, inflate=.05, name='sumiashi')
        k.m[n].taper((x0 + .1, 0, -3.3), (x1 - .1, 1.25, -1.9), ink(tone=.36, seed=9 + s), top=(.9, .7), name='tsumasaki')


@solo('gear/yasha_makigami')
def g_makigami(k):
    """腰の後ろに横たえた太い巻紙。書きかけの端が背から床へ、長く長く引かれる"""
    m = k.m
    t = m['torso']
    wa = L(lambda c: (paper('c.cloth', tone=.62)(c), c.tone.__iadd__(.16 * ((np.hypot(c.P[..., 1] - 16.6, c.P[..., 2] - 6.8) * 2.3) % 1 > .5) - .06)))
    t.lathe([(2.1, 6.4), (2.35, 6.3), (2.35, -6.3), (2.1, -6.4)], fumi(seed=61), center=(0, 16.6, 6.8), segs=14, axis='x', smooth=False, density=2, name='maki')
    for s in (1, -1):
        t.lathe([(.7, 6.42), (2.3, 6.38)] if s > 0 else [(2.3, -6.38), (.7, -6.42)], wa, center=(0, 16.6, 6.8), segs=14, axis='x', smooth=False, name='maki')
        t.lathe([(.62, s * 6.3), (.62, s * 7.6), (.95, s * 7.7), (.95, s * 8.5), (.05, s * 8.7)][::-s], lacquer('c.accent', tone=.5), center=(0, 16.6, 6.8), segs=8, axis='x', smooth=False, name='jiku')
        t.lathe([(2.5, s * 3.6 + .35), (2.62, s * 3.6), (2.5, s * 3.6 - .35)], rope('c.inner', pitch=.6, along='x'), center=(0, 16.6, 6.8), segs=14, axis='x', smooth=False, name='himo')
        t.tube([(s * 3.6, 18.4, 5.0), (s * 4.0, 17.0, 3.6), (s * 4.4, 15.6, 2.6)], .3, rope('c.inner', pitch=.6), segs=5, n=4, smooth=False, name='himo')
    # 引かれる紙。四節
    P = [(17.6, 9.0), (12.4, 10.6), (6.6, 12.8), (1.4, 16.4), (.5, 23.0), (.35, 30.0)]
    W = (4.6, 4.7, 4.8, 4.9, 4.9, 4.6)
    pa = 'torso'
    for i in range(5):
        b = m.bone(f'nagagami_{i + 1}', pa, (0, P[i][0], P[i][1]), dyn=dict(stiff=(.20, .14, .10, .07, .05)[i], damp=.84, grav=(.5, .5, .4, .2, .12)[i], drag=.85, limit=[(30, 40, 46, 40, 40)[i], 22, 14]))
        pa = b.name
        q = lambda j, u: V(0, P[i][0] + (P[i + 1][0] - P[i][0]) * u, P[i][1] + (P[i + 1][1] - P[i][1]) * u)
        rows = []
        for u in (0, .5, 1.0):
            o = q(i, u)
            w = W[i] + (W[i + 1] - W[i]) * u
            rows.append([(x * w, o[1] + (.10 if j % 2 else 0), o[2] + (.18 if j % 2 else 0)) for j, x in enumerate((-1, -.5, 0, .5, 1))])
        lie = i >= 3
        def mat(sd, back, lie=lie):
            base = fumi(seed=70 + sd)
            return base
        e = hole(ragged(1.4, 1.2, 77)) if i == 4 else None
        fr, bk = mat(i, 0), paper('c.cloth', tone=.60, seed=80 + i)
        # 外（後ろ・上）を向く面に字、内は白い裏
        b.surface(rows, bk + e if e else bk, smooth=False, two_sided=False, occlude=False, name='nagagami')
        b.surface([[(x, y + (.07 if lie else .0), z + (.0 if lie else .07)) for x, y, z in r[::-1]] for r in rows], fr + e if e else fr, smooth=False, two_sided=False, occlude=False, density=2, name='nagagami')


@solo('gear/yasha_inzai')
def g_inzai(k):
    """腰の左前に、拳ほどの朱の落款印。右に墨壺の瓢"""
    m = k.m
    b = m.bone('in', 'torso', (-4.4, 14.6, -3.9), dyn=dict(stiff=.14, damp=.78, grav=.8, drag=.4, limit=[40, 20, 30]))
    b.tube([(-4.4, 14.8, -4.0), (-4.7, 12.6, -4.4)], .2, rope('c.accent', pitch=.6), segs=4, n=3, smooth=False, name='himo')
    b.cbox((-4.8, 10.4, -4.5), (2.7, 3.6, 2.7), stone('#8E9A86', tone=.56, crack=.3), name='in')
    b.taper((-6.1, 12.2, -5.8), (-3.5, 13.4, -3.2), stone('#8E9A86', tone=.60, crack=.2), top=(.5, .5), name='in')
    b.cbox((-4.8, 8.45, -4.5), (2.75, .5, 2.75), flat('c.accent', .52), name='inniku')
    g = m.bone('hisago', 'torso', (4.6, 14.4, -3.6), dyn=dict(stiff=.14, damp=.78, grav=.8, drag=.4, limit=[40, 20, 30]))
    g.lathe([(.05, -6.0), (1.5, -5.4), (1.9, -4.0), (1.4, -2.7), (.8, -2.2), (1.15, -1.5), (1.05, -.7), (.45, -.2), (.45, .4)][::-1], lacquer('c.wood', tone=.46), center=(5.1, 13.4, -4.2), segs=10, smooth=False, name='hisago')
    g.lathe([(.05, 1.25), (.55, 1.1), (.6, .6), (.55, .3)], lacquer('c.accent', tone=.5), center=(5.1, 13.4, -4.2), segs=8, smooth=False, name='sen')
    g.tube([(4.9, 14.8, -3.6), (5.1, 11.6, -4.9), (5.4, 11.5, -3.4)], .18, rope('c.accent', pitch=.6), segs=4, n=5, smooth=False, name='himo')


@solo('beard/yasha_ken')
def h_ken_hige(k):
    """胸まで届く白髭。先は筆の穂そのもので、墨をたっぷり含んでいる。口髭は左右へ長く垂れる"""
    h, m = k.m['head'], k.m
    w = lambda s, d=0.: hair('c.beard', tone=.56 - d, seed=s, flow=.3)
    h.taper((-3.4, 21.2, -5.1), (3.4, 25.2, -3.4), w(1), bottom=(.72, .9), name='hige')
    for s in (1, -1):
        h.taper(tuple(sorted((s * 3.2, s * 4.3)))[0:1] + (22.4, -4.3), tuple(sorted((s * 3.2, s * 4.3)))[1:2] + (28.4, -1.4), w(2 + s, .04), bottom=(.7, .8), name='momiage')
    a = m.bone('hige_1', 'head', (0, 22.0, -4.7), dyn=dict(stiff=.24, damp=.78, grav=.7, drag=.5, limit=[44, 16, 26]))
    a.taper((-2.35, 17.0, -5.9), (2.35, 22.6, -3.9), w(5), top=(.94, .9), bottom=(.92, .95), rot=(6, 0, 0), pivot=(0, 22, -4.7), name='hige')
    b = m.bone('hige_2', a.name, (0, 16.9, -5.4), dyn=dict(stiff=.16, damp=.80, grav=.7, drag=.55, limit=[56, 20, 34]))
    b.taper((-2.15, 13.0, -6.4), (2.15, 17.4, -4.4), w(6, .03), bottom=(1.02, 1.02), rot=(6, 0, 0), pivot=(0, 22, -4.7), name='hige')
    b.taper((-2.2, 9.2, -6.6), (2.2, 13.2, -4.5), sumi_hake(y=11.8, seed=3, base=hair('c.beard', tone=.50, seed=8)), bottom=(.10, .14), rot=(6, 0, 0), pivot=(0, 22, -4.7), name='ho')
    for s in (1, -1):
        c = m.bone('kuchihige_r' if s > 0 else 'kuchihige_l', 'head', (s * .5, 25.4, -4.7), dyn=dict(stiff=.20, damp=.78, grav=.6, drag=.55, limit=[50, 20, 40]))
        c.tube([(s * .3, 25.6, -4.7), (s * 2.2, 25.0, -5.4), (s * 3.9, 22.4, -5.5), (s * 4.2, 18.2, -5.4)], [.62, .75, .5, .08], w(9 + s), segs=5, n=7, smooth=False, name='kuchihige')


@solo('head/yasha_ken', drop=['hair_*', 'topknot*', 'ponytail_1', 'twin_*', 'braid*', 'kanzashi*'])
def h_ken(k):
    """高く結い上げた白髪に、使い古しの筆を三本、かんざし代わりに挿す。眉は目の横まで垂れる"""
    h, m = k.m['head'], k.m
    w = lambda s, d=0.: hair('c.hair', tone=.56 - d, seed=s, flow=.3)
    # 頭の地毛: 額は広く、後ろへなで上げる
    h.taper((-4.35, 29.6, -3.5), (4.35, 32.8, 4.5), {'d': None, '*': w(1)}, top=(.88, .86), shift=(0, .3), name='kami')
    h.taper((-4.4, 24.2, 1.2), (4.4, 30.0, 4.6), {'u': None, '*': w(2, .04)}, bottom=(.9, .8), name='kami')
    for s in (1, -1):
        for j in range(3):
            h.tube([(s * (1.0 + j * 1.3), 31.4 - j * .5, -3.9 + j * .5), (s * (1.3 + j * 1.2), 33.3 - j * .6, -1.4), (s * (.5 + j * .5), 34.4 - j * .3, 1.8)], [.35, .75, .6], w(3 + j + s), segs=4, n=5, smooth=False, name='kami')
    # 髷。太く短い束を、藍の紐で
    h.lathe([(1.5, 1.6), (2.0, .8), (1.7, 0)], w(12), center=(0, 33.0, 2.0), segs=10, smooth=False, name='mage')
    h.lathe([(1.45, .9), (1.62, .45), (1.45, .0)], rope('c.inner', pitch=.6, along='x'), center=(0, 34.4, 2.0), segs=10, smooth=False, name='motoyui')
    b = m.bone('mage', 'head', (0, 35.2, 2.0), dyn=dict(stiff=.30, damp=.70, grav=.5, drag=.5, limit=[24, 14, 24]))
    for j, (x, z, l) in enumerate(((0, 0, 5.0), (1.3, .4, 4.0), (-1.3, .5, 4.2), (.5, 1.5, 3.6), (-.7, -1.0, 3.4))):
        b.tube([(x * .4, 35.0, 2.0 + z * .4), (x * 1.2, 35.0 + l * .55, 2.4 + z), (x * 2.0, 35.0 + l, 4.2 + z * 1.6)], [1.0, .9, .08], w(14 + j), segs=5, n=5, smooth=False, name='mage')
    # 挿した筆 三本
    for j, (a, l, tip) in enumerate(((58, 7.2, 1), (-52, 7.8, 0), (22, 6.4, 1))):
        d = V(math.sin(math.radians(a)), math.cos(math.radians(a)), .12 * (j - 1))
        o = V(0, 34.0, 1.4 + j * .7)
        h.tube([tuple(o - d * 4.4), tuple(o + d * l)], .30, wood('c.wood', tone=.52 + .05 * j), segs=6, n=2, smooth=False, name='fude')
        e = o + d * l
        h.tube([tuple(e - d * .3), tuple(e + d * .5)], .42, lacquer('c.accent' if j == 1 else 'c.lacquer', tone=.5), segs=6, n=2, smooth=False, name='fude')
        h.tube([tuple(e + d * .4), tuple(e + d * 1.5), tuple(e + d * 3.1)], [.46, .58, .04], ink(tone=.34) if tip else hair('c.beard', tone=.6), segs=6, n=4, smooth=False, name='fude')
    # 垂れ眉
    for s in (1, -1):
        c = m.bone('mayu_r' if s > 0 else 'mayu_l', 'head', (s * 2.4, 29.4, -4.3), dyn=dict(stiff=.24, damp=.76, grav=.6, drag=.5, limit=[34, 16, 34]))
        c.tube([(s * .9, 29.6, -4.35), (s * 2.6, 30.1, -4.75), (s * 4.3, 28.9, -4.7), (s * 4.9, 25.6, -4.5)], [.34, .56, .46, .06], w(30 + s), segs=5, n=7, smooth=False, name='mayu')
