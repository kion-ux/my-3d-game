"""七忍夜叉・笈の鉄心。頭より高い笈に七つの得物を扇のように挿し、七人の仲間の鎧の切れを継いで着ている大男。
草摺の威し糸も、編んだ髭の玉も、笈に下がる木札も、同じ七つの色。立っているだけで、背に七人いるように見える"""
import math
import os
import sys

import numpy as np

from ..model import V
from ..paint import *
from ..paint import L
from . import people_face as F
from .people import part
from .people_armor import solo
from .people_yasha import F_, _ring

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', 'items')))

# ================================================================ 顔: 岩を彫ったような額、奥に沈んだ静かな目、鼻筋を横切る古い傷、結んだ口
F.EYES['tetsu'] = (['KKKKK', 'xKwHx', '.tIt.', 'qttt.'], 6)
F.BLINK['tetsu'] = (['KKKKK', 'xsssx', '.KKK.', 'qttt.'], 6)
F.EYES['tetsu_aku'] = (['KKKKK', 'KwHwK', '.tIt.', 'qttt.'], 6)
F.BROWS['tetsu'] = ['BBBBB', 'bBBBB', '..bbB']
F.MOUTHS['tetsu'] = ['oMMMMo', '.s..s.']
F.MARKS['tetsu_kizu'] = F._m((7, '..oo............'), (8, '...oox..........'), (9, '....xooxoo......'), (10, '.......xxoox....'), (11, '..........xo....'))
F.MARKS['tetsu_shiwa'] = F._m((1, '..tt..tttt..tt..'), (2, '......t..t......'), (4, '.......oo.......'), (5, '.......oo.......'), (11, 't...o......o...t'), (12, 'tt..o......o..tt'), (13, 'st...o....o...ts'))

NANAIRO = ('#3A62B8', '#C89030', '#D2507A', '#4E9258', '#8A68C4', '#D0602A', '#E8E4DA')       # 弥平 岩松 小夜 蓑助 お藤 源七 千代


def sane(col, seed=0, pitch=1.7, tone=.46):
    """黒鉄の小札を、色の糸で威した札。糸は擦り切れて、ところどころ抜けている"""
    def f(c):
        steel('c.metal', tone=tone, seed=seed)(c)
        r = c.t / pitch
        row, v = np.floor(r), r - np.floor(r)
        i = np.floor(c.s / .95 + .5 * (row % 2))
        u = (c.s / .95 + .5 * (row % 2)) % 1
        c.tone += .10 * np.cos(u * 6.28) - .30 * (v > .93) - .12 * (u < .14)
        h = np.abs(np.sin(row * 12.9 + i * 78.2 + seed * 3.1) * 43758.5) % 1
        m = (v > .30) & (v < .92) & (u > .22) & (u < .80) & (h > .13)
        c.fill(col, m, None)
        c.tone[m] = (.44 + .18 * np.sin(v * 3.1) + (h - .5) * .16)[m]
        s = c.n3(1.0, seed + 40, 2) > .74                                   # 錆と泥
        c.fill('#4A2C1C', s & ~m, None)
    return L(f)


def sabigane(seed=0, tone=.44):
    """錆の浮いた厚い鉄。槌の跡"""
    def f(c):
        steel('c.metal', tone=tone, seed=seed, scratch=.9)(c)
        n = c.n3(.9, seed + 7, 1)
        c.tone += (np.abs(((n * 5) % 1) - .5) * 2 - .5) * .26
        m = c.n3(.6, seed + 19, 2) > .62
        c.fill('#5E3624', m, None)
        c.tone[m] = .42 + (n[m] - .5) * .3
    return L(f)


@part('outer/yasha_yosegi', drop=['nawa_ushiro*'])
def x_yosegi(k):
    """寄せ継ぎの鎧。胴は四人分の札を革紐で縫い合わせ、右の肩に朱の大袖、左の肩に割れた鉄の丸。草摺は七枚、七色"""
    m = k.m
    k.nomirror = True
    c = m['chest']
    N = NANAIRO
    for (a0, a1, col, s) in ((2, 92, N[0], 1), (92, 182, N[5], 2), (178, 272, N[1], 3), (268, 358, N[3], 4)):
        c.surface([_ring(24.2 if s in (2, 3) else 23.2, 5.0, n=6, a0=a0, a1=a1, d=0), _ring(20.4, 5.9, n=6, a0=a0, a1=a1, d=0), _ring(15.6, 5.6, n=6, a0=a0, a1=a1, d=0)], sane(col, s), smooth=False, two_sided=True, name='dou')
    # 継ぎ目の革紐
    for a in (2, 92, 180, 270):
        q = math.radians(a)
        for y in (23.0, 21.2, 19.4, 17.6, 16.2):
            r = 5.75 + .2 * (y < 22)
            p = V(-r * math.sin(q) * F_(q), y, -r * .88 * math.cos(q) * F_(q) + .2)
            c.cbox(tuple(p), (1.5, .42, 1.5), leather('c.leather', tone=.56), rot=(0, 0, 24 if int(y * 10) % 4 else -24), name='himo')
    # 肩の綿噛: 太い革と鉄
    for s in (1, -1):
        c.tube([(s * 3.1, 21.6, -5.0), (s * 3.4, 24.6, -3.6), (s * 3.5, 25.7, 0), (s * 3.4, 24.8, 3.4), (s * 3.0, 21.8, 5.2)], [1.0, 1.15, 1.25, 1.15, 1.0], leather('c.leather', tone=.46, wear=.9), segs=5, n=9, squash=.5, smooth=False, name='watagami')
        c.cbox((s * 3.3, 23.2, -4.5), (1.7, 1.2, .9), brass(tone=.50), rot=(-20, 0, 0), name='kohaze')
    # 右: 朱の大袖。五段の札が、腕の動きに遅れて揺れる
    pr = 'arm_r'
    for j in range(3):
        b = m.bone(f'osode_{j}', pr, (7.4 + j * .5, 24.8 - j * 3.3, 0), dyn=dict(stiff=.34, damp=.72, grav=.5, drag=.4, limit=[14, 10, 26]))
        pr = b.name
        x = 8.9 + j * .75
        b.surface([[(x - 1.0 + .5 * abs(z) * -.12, 26.0 - j * 3.3, z) for z in (-4.9, -2.5, 0, 2.5, 4.9)][::-1], [(x + .55 - .12 * abs(z), 22.2 - j * 3.3, z * 1.05) for z in (-4.9, -2.5, 0, 2.5, 4.9)][::-1]], sane(N[5] if j != 1 else N[2], 10 + j), smooth=False, two_sided=True, name='osode')
    m['arm_r'].taper((4.6, 24.0, -3.6), (9.4, 26.6, 3.6), sabigane(3), top=(.62, .74), shift=(-.6, 0), name='kanmuri')
    # 左: 割れた鉄の丸い肩当て。藤色の布で縛ってある
    a = m['arm_l']
    a.lathe([(.05, 27.2), (2.4, 26.9), (3.8, 25.6), (4.4, 23.6), (4.5, 21.8)], sabigane(5) + hole(ragged(1.6, .9, 3)), center=(-6.4, 0, 0), segs=9, square=.3, smooth=False, two_sided=True, name='kataate')
    a.lathe([(4.15, 22.9), (4.62, 22.5), (4.62, 21.6), (4.15, 21.2)], cloth(N[4], fold=.9, tone=.50), center=(-6.4, 0, 0), segs=9, square=.3, smooth=False, name='nuno')
    t = m.bone('fuji_0', 'arm_l', (-10.6, 22.0, .6), dyn=dict(stiff=.08, damp=.82, grav=.6, drag=.9, limit=[70, 40, 60]))
    t.surface([[(-10.7, 22.4, -.4), (-10.6, 22.4, 1.5)], [(-11.3, 19.0, -.2), (-11.1, 19.0, 1.9)], [(-11.4, 15.2, .4), (-11.0, 15.6, 2.2)]], cloth(N[4], fold=1.0, tone=.52, seed=4) + hole(ragged(1.4, 1.2, 9)), smooth=False, two_sided=True, name='nuno')
    # 腰: 荒縄の太帯と、草摺七枚
    T = m['torso']
    for y, r in ((14.2, 1.15), (12.6, 1.0)):
        T.lathe([(4.9, y - r), (4.9 + r * .9, y - r * .5), (4.9 + r * .9, y + r * .5), (4.9, y + r)], rope('c.straw', along='x', pitch=1.7, tone=.48), segs=14, square=.5, smooth=False, name='nawa')
    for q in range(7):
        a0, a1 = 8 + q * 49.2, 8 + (q + 1) * 49.2 - 2
        am = math.radians((a0 + a1) / 2)
        px = lambda r, y: V(-r * math.sin(am) * F_(am), y, -r * .88 * math.cos(am) * F_(am) + .2)
        d = dict(stiff=.24, damp=.76, grav=.6, drag=.45, limit=[44, 12, 24])
        b1 = m.bone(f'kusazuri_{q}_1', 'torso', px(5.6, 12.6), dyn=dict(d))
        b2 = m.bone(f'kusazuri_{q}_2', b1.name, px(6.6, 8.6), dyn=dict(d, stiff=.17, limit=[54, 14, 30]))
        g = lambda y, r: _ring(y, r, n=3, a0=a0, a1=a1, d=0)
        b1.surface([g(12.9, 5.7), g(8.4, 6.8)], sane(N[q], 20 + q), smooth=False, two_sided=True, name='kusazuri')
        b2.surface([g(8.7, 6.75), g(4.0 + (q % 2) * .6, 7.8)], sane(N[q], 30 + q) + hole(ragged(.7, .9, 30 + q)), smooth=False, two_sided=True, name='kusazuri')
    # 腹に下げた、鉄の鍔をひとつ
    T.torus((1.4, 13.4, -6.1), 1.35, .42, sabigane(9), axis='z', segs=8, ring=4, name='tsuba')


@part('arm/yasha_tekken')
def r_tekken(k):
    """鉄の拳。前腕に厚い鉄の筒、拳は晒でぐるぐる巻き。素手になった時、いちばん怖い"""
    f, h = k.m['forearm_r'], k.m['hand_r']
    f.taper((3.5, 13.8, -2.6), (8.5, 18.8, 2.6), {'u': None, 'd': None, '*': sabigane(11)}, top=(1.06, 1.06), name='kote')
    for y in (14.2, 16.2, 18.2):
        f.lathe([(3.0, .42), (3.36, .2), (3.36, -.2), (3.0, -.42)], sabigane(12, .56), center=(6, y, 0), segs=12, square=.55, smooth=False, name='wa')
    for y in (15.2, 17.2):
        for z in (-1.4, 1.4):
            f.lathe([(.02, .7), (.4, .46), (.62, 0)], brass(tone=.52), center=(8.4, y, z), axis='x', segs=6, name='byou')
    h.box((4, 12, -2), (8, 14.2, 2), {'u': None, '*': bandage('c.wrap', tone=.50, dirt=.9, seed=7)}, inflate=.34, name='sarashi')
    h.box((4.2, 12.2, -2.5), (7.8, 13.6, -1.8), bandage('c.wrap', tone=.44, dirt=1, seed=8), name='sarashi')


@part('feet/yasha_tetsugeta')
def e_geta(k):
    """鉄の下駄。歩くたび、橋が鳴る"""
    b = k.m['shin_r']
    b.box((-.6, .15, -3.5), (4.6, 1.15, 3.1), {'*': sabigane(21, .46)}, name='geta')
    for z in (-2.2, 1.3):
        b.box((-.3, -.05, z - .45), (4.3, .35, z + .75), sabigane(22, .36), name='ha')
    for s in (1, -1):
        b.tube([(2.0, 1.2, -2.5), (2.0 + s * 1.1, 2.3, -1.4), (2.0 + s * 2.3, 1.3, .6)], .42, rope('c.cord', pitch=.8), segs=5, n=5, smooth=False, name='hanao')
    b.box((0, 1.1, -2.4), (4, 3.4, 2), {'u': None, '*': bandage('c.wrap', tone=.44, dirt=1, seed=3)}, inflate=.16, name='sarashi')


@solo('head/yasha_tetsu', drop=['hair_*', 'topknot*', 'ponytail_1', 'twin_*', 'braid*', 'kanzashi*'])
def h_tetsu(k):
    """灰色の鬣。額に錆びた鉄の輪を嵌め、後ろは荒縄で一度括って、背まで剛く落ちる"""
    h, m = k.m['head'], k.m
    w = lambda s, d=0.: hair('c.hair', tone=.50 - d, seed=s, flow=.5)
    h.taper((-4.4, 28.8, -3.9), (4.4, 32.6, 4.5), {'d': None, '*': w(1)}, top=(.84, .86), shift=(0, .3), name='kami')
    h.taper((-4.7, 23.6, .4), (4.7, 29.6, 5.0), {'u': None, '*': w(2, .05)}, bottom=(.86, .8), name='kami')
    h.lathe([(4.35, 29.4), (4.95, 29.6), (4.95, 31.0), (4.35, 31.2)], sabigane(31, .50), center=(0, 0, .1), segs=16, square=.62, smooth=False, name='kanawa')
    h.taper((-1.2, 29.2, -5.6), (1.2, 32.4, -4.6), sabigane(32, .58), top=(.4, .7), name='kanawa')
    rnd = np.random.RandomState(8)
    for i in range(13):                                                       # 逆立って後ろへ流れる太い束
        a = math.radians(-96 + i * 16)
        r = 3.3 + rnd.rand()
        p = V(math.sin(a) * r, 31.6 + math.cos(a) * .9, -2.6 + abs(math.sin(a)) * 2.2)
        q = p + V(math.sin(a) * 2.0, 1.6 + 1.4 * math.cos(a) + rnd.rand(), 2.0)
        e = q + V(math.sin(a) * 1.6, -.6 - 1.2 * abs(math.sin(a)) + rnd.rand(), 3.2 + rnd.rand() * 1.6)
        h.tube([tuple(p), tuple(q), tuple(e)], [1.05, 1.0, .06], w(5 + i, .03 * (i % 3)), segs=5, n=5, smooth=False, name='tategami')
    for s in (1, -1):                                                          # 鬢
        b = m.bone('bin_r' if s > 0 else 'bin_l', 'head', (s * 4.5, 28.2, -2.6), dyn=dict(stiff=.22, damp=.78, grav=.6, drag=.55, limit=[34, 18, 30]))
        b.tube([(s * 4.5, 28.6, -2.8), (s * 5.3, 25.4, -3.2), (s * 5.0, 20.8, -2.8)], [1.1, 1.05, .08], w(30 + s), segs=5, n=5, smooth=False, name='bin')
    pr, P = 'head', [V(0, 29.0, 5.0), V(0, 25.4, 6.9), V(0, 20.2, 7.4), V(0, 14.6, 7.2)]
    R = (3.0, 2.6, 3.4, .3)
    for j in range(3):
        b = m.bone(f'tategami_{j}', pr, tuple(P[j]), dyn=dict(stiff=(.34, .22, .16)[j], damp=.76, grav=.6, drag=.55, limit=[26, 22, 16]))
        pr = b.name
        b.tube([tuple(P[j]), tuple((P[j] + P[j + 1]) / 2 + V(0, 0, .3)), tuple(P[j + 1] + (P[j + 1] - P[j]) * .06)], [R[j], (R[j] + R[j + 1]) / 2 + .3, R[j + 1]], w(40 + j), segs=8, n=5, squash=.8, up=(1, 0, 0), smooth=False, name='tategami')
        for s in (1, -1):
            o = (P[j] + P[j + 1]) / 2
            b.tube([tuple(o + V(s * R[j] * .7, .6, 0)), tuple(o + V(s * (R[j] + 1.0), -1.6, .5)), tuple(o + V(s * (R[j] + .8), -4.4, .9))], [1.1, .9, .05], w(50 + j * 2 + s, .04), segs=4, n=4, smooth=False, name='tategami')
    m['tategami_1'].lathe([(2.5, .9), (3.1, .4), (3.1, -.4), (2.5, -.9)], rope('c.straw', pitch=.9, along='x'), center=(0, 24.6, 6.9), segs=10, smooth=False, name='nawa')


@solo('beard/yasha_tetsu')
def b_tetsu(k):
    """腹まで届く一本の編み髭。節ごとに、仲間の色の玉が七つ"""
    m = k.m
    h = lambda i, d=0.: hair('c.beard', .48 - d + .04 * (i % 3), seed=70 + i, flow=.35)
    b = m['head']
    b.taper((-4.6, 22.0, -5.6), (4.6, 25.0, -2.0), h(1), top=(.97, .86), bottom=(.62, .62), name='beard')
    for s in (1, -1):
        b.box((min(s * 3.4, s * 4.7), 24.2, -4.6), (max(s * 3.4, s * 4.7), 29.0, -.8), h(3 + s), name='whisker')
        b.tube([(s * .2, 26.0, -4.4), (s * 1.9, 25.7, -4.9), (s * 3.4, 23.6, -5.3), (s * 3.9, 20.4, -5.5)], [.34, .66, .58, .05], h(5 + s), segs=5, n=6, smooth=False, name='mustache')
    P = [V(0, 23.4 - i * 2.4, -5.4 - 2.4 * min(1, i / 2) - .3 * math.sin(i * .9)) for i in range(8)]
    pr = 'head'
    for i in range(7):
        if i % 2 == 0:
            q = m.bone(f'hige_{i // 2}', pr, tuple(P[i]), dyn=dict(stiff=(.24, .16, .12, .10)[i // 2], damp=.78, grav=.7, drag=.45, limit=[44, 26, 30]))
            pr = q.name
        r = 1.75 - .15 * i
        p, e = P[i], P[i + 1]
        for s in (1, -1):                                                      # 二筋が互い違いに重なる編み目
            q.tube([tuple(p + V(s * r * .7, .3, 0)), tuple((p + e) / 2 + V(-s * r * .25, 0, -.5 * (1 if (i % 2) ^ (s > 0) else -1))), tuple(e + V(-s * r * .6, -.1, 0))], [r * .55, r * .66, r * .5], h(20 + i * 2 + (s > 0), .03 * (s > 0)), segs=6, n=5, smooth=False, name='beard')
        q.lathe([(.02, .85), (.75, .62), (1.05, 0), (.75, -.62), (.02, -.85)], lacquer(NANAIRO[i], tone=.52), center=tuple(e + V(0, .1, -.9 - r * .4)), segs=8, smooth=False, name='tama')
    q.tube([tuple(P[7] + V(0, .3, 0)), tuple(P[7] + V(0, -2.6, .2))], [.95, .08], h(40), segs=5, n=3, smooth=False, name='beard')


# ================================================================ 笈
FUDA = 7


@solo('gear/yasha_oi')
def g_oi(k):
    """身の丈を超える笈。燻した角材を荒縄で組み、下の箱には七人の木札。得物は七本、扇に挿す（骨 oi_0〜oi_6 で一本ずつ隠せる）"""
    m = k.m
    c = m['chest']
    e = m.bone('oi', 'chest', (0, 18, 4.0))
    WD = lambda s, ax='y', t=.44: wood('c.wood', axis=ax, tone=t, seed=s)
    # 肩の負い縄
    for s in (1, -1):
        e.tube([(s * 3.9, 15.8, 5.0), (s * 5.2, 16.6, .4), (s * 4.4, 19.0, -5.6), (s * 3.6, 23.4, -5.7), (s * 3.4, 26.6, -1.4), (s * 3.6, 26.4, 3.0), (s * 3.9, 24.4, 6.0)], [.85, .85], rope('c.straw', pitch=1.3, tone=.50), segs=6, n=17, smooth=False, name='oinawa')
    # 枠
    for s in (1, -1):
        e.taper((s * 5.0 - .85, 5.0, 6.0), (s * 5.0 + .85, 39.0, 7.7), WD(1 + s), top=(.86, .86), rot=(0, 0, -s * 5), pivot=(s * 5, 18, 6.8), name='hashira')
        e.taper((s * 4.4 - .7, 5.0, 11.6), (s * 4.4 + .7, 27.0, 13.0), WD(4 + s), rot=(0, 0, -s * 3), pivot=(s * 4.4, 18, 12), name='hashira')
        e.tube([(s * 5.9, 32.6, 7.0), (s * 5.4, 26.6, 12.4)], .7, WD(7 + s), segs=5, n=2, smooth=False, name='sujikai')
    for y, w in ((8.4, 5.4), (19.0, 6.0), (26.4, 6.4), (33.6, 7.2)):
        e.box((-w, y, 6.2), (w, y + 1.4, 7.5), WD(int(y), 'x', .50), name='yokogi')
        for s in (1, -1):
            e.lathe([(1.3, 1.1), (1.62, .5), (1.62, -.5), (1.3, -1.1)], rope('c.straw', pitch=.8, along='x', tone=.46), center=(s * (w - .7), y + .7, 6.85), segs=8, smooth=False, name='nawa')
    # 下の箱。観音開きの扉の前に、七枚の木札が下がる
    e.box((-4.9, 7.4, 6.6), (4.9, 18.6, 13.4), {'*': WD(20, 'y', .40)}, name='hako')
    e.taper((-5.9, 18.4, 5.9), (5.9, 20.6, 14.4), WD(21, 'x', .50), top=(.80, .72), name='yane')
    e.box((-.25, 8.0, 13.3), (.25, 18.0, 13.75), sabigane(41), name='kanagu')
    for y in (9.4, 16.4):
        e.box((-5.1, y, 6.4), (5.1, y + .9, 13.65), sabigane(42 + int(y)), name='kanagu')
    for i in range(FUDA):
        x = -4.2 + i * 1.4
        b = m.bone(f'fuda_{i}', 'oi', (x, 18.0, 14.2), dyn=dict(stiff=.07, damp=.86, grav=.8, drag=.5, limit=[60, 20, 40]))
        b.tube([(x, 18.2, 14.2), (x, 16.6, 14.3)], .13, rope(NANAIRO[i], pitch=.4), segs=4, n=2, smooth=False, name='himo')

        def fuda(q, col=NANAIRO[i], s=i):
            wood('#B89468', axis='y', tone=.58, seed=s)(q)
            y = q.P[..., 1]
            u = q.P[..., 0] - x
            g = (np.abs(u) < .30) & (y < 15.7) & (y > 12.0) & (((np.floor(y * 2.0) * 7 + s * 5 + np.floor(u * 3.4)) % 5) > 1) & ((y * 1.1) % 1 > .18)
            q.fill('#1C1A20', g, None)
            t = y > 16.0
            q.fill(col, t, None)
        b.box((x - .58, 11.6 + (i % 3) * .3, 14.1), (x + .58, 16.8, 14.5), L(fuda), name='fuda')
    # 上の段: 巻いた莚と、凹んだ椀と瓢箪
    e.tube([(-6.6, 22.6, 10.2), (6.6, 22.6, 10.2)], 2.1, straw('c.straw', axis='x', bind=3.0, tone=.50), segs=8, n=2, smooth=False, name='mushiro')
    g = m.bone('hyoutan', 'oi', (-6.8, 19.4, 12.0), dyn=dict(stiff=.07, damp=.86, grav=.9, drag=.4, limit=[60, 40, 60]))
    g.tube([(-6.8, 19.6, 12.0), (-6.9, 17.4, 12.0)], .16, rope('c.cord', pitch=.5), segs=4, n=2, smooth=False, name='himo')
    g.lathe([(.05, 3.6), (.42, 3.4), (.46, 2.5), (1.15, 1.7), (1.2, .9), (.85, .2), (1.7, -1.0), (1.8, -2.2), (1.1, -3.4), (.05, -3.7)], lacquer('#B4702E', tone=.54), center=(-6.9, 13.8, 12.0), segs=9, smooth=False, name='hyoutan')


#   道具・根元の所・傾き（右が正）・前後の傾き
DOKO = ((0, (4.2, 28.0, 12.4), 27, 5), (1, (-2.8, 25.0, 13.8), -30, 6), (2, (1.4, 29.0, 13.2), 8, 4), (3, (7.4, 19.0, 13.4), 146, 0), (4, (-7.4, 26.4, 12.2), -52, 5), (5, (6.0, 22.0, 13.8), 50, 7), (6, (-.9, 28.0, 14.6), -10, 3))


def dougu_sasu(k, which, dens=2.0):
    """得物を笈に挿す。骨 oi_<番号> の下に、柄と先がまとまる"""
    import oi_models as O
    import buki_models as B
    m = k.m
    for i, p, a, f in DOKO:
        if i not in which:
            continue
        n = list(O.TOOLS)[i]
        p = V(p) + V(0, 0, -4.0)
        o = m.bone(f'oi_{i}', 'chest', (0, 18, 4.0))
        had = set(m.order)
        b = m.bone(f'oi_{i}e', o.name, (0, 0, 0))
        s = m.bone(f'oi_{i}s', b.name, (0, 0, 0))
        O.TOOLS[n][0](m, b, s, True)
        if n == 'yumi':
            m.bones[b.name + '_ya'].elems.clear()
        for h in m.order:                                                     # 背の物は、絵を粗くして数を抑える
            if h not in had:
                for x_ in m.bones[h].elems:
                    for q_ in x_.patches:
                        q_.dens = min(q_.dens, dens)
        B.shift(m, had, p)
        q = math.radians(a)
        d = V(math.sin(q), math.cos(q), math.sin(math.radians(f)))
        # 刃を外へ向ける。棟(+Y)が内
        up = V(-math.cos(q) * (1 if a > 0 else -1), math.sin(q) * (1 if a > 0 else -1), 0) if n != 'yumi' else V(0, 0, -1)
        if n in ('yari', 'sasumata', 'kanabou'):
            up = V(0, 0, 1)
        b.rot = B.aim(d, up)


@solo('gear/yasha_oi_a')
def g_oi_a(k):
    """笈の得物: 薙刀・鉞・槍"""
    dougu_sasu(k, (0, 1, 2))


@solo('gear/yasha_oi_b')
def g_oi_b(k):
    """笈の得物: 刺股・金砕棒"""
    dougu_sasu(k, (4, 5))


@solo('gear/yasha_oi_c')
def g_oi_c(k):
    """笈の得物: 鎖鎌・弓"""
    dougu_sasu(k, (3, 6))
