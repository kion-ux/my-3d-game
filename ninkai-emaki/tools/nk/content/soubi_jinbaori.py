"""防具その二: 上忍の陣羽織。黒漆の軽い具足の上に、猩々緋の袖無しを羽織る。
腰から下の裾は布の物理（client/item/soubi/JinbaoriSuso.java）が描くので、ここには無い。絵は tools/items/soubi_nuno.py。"""
import math

import numpy as np

from ..model import V
from ..paint import *
from ..paint import rgb
from .soubi_kit import brocade, mail, pleat, wear, worn

U, HI, KIN = 'kurourushi', 'shoujouhi', 'kinran'
GAN = [["#......", "##....#", ".##..##", "..####.", "...###.", "....##.", ".....#."],
       ["......#", "#....##", "##..##.", ".#####.", ".###...", ".##....", ".#....."],
       ["#.....#", "##...##", ".##.##.", "..###..", "..###..", "...#...", "...#..."]]


def rasha(s=1, tone=.5, **q):
    """猩々緋の羅紗。目の詰んだ厚い毛織り"""
    return cloth(HI, fold=.95, weave=.25, seed=s, tone=tone, **q)


def fuchi(w=.5, sides='b'):
    """金襴の縁取り。内側に細い黒"""
    def fn(c):
        n = max(2, int(round(w * c.dens)))
        d = {'b': c.h - 1 - c.iy, 't': c.iy, 'l': c.ix, 'r': c.w - 1 - c.ix}
        e = np.min([d[q] for q in sides], 0)
        c.fill(KIN, e < n, .52)
        c.tone[(e < n) & ((c.ix + c.iy) % 3 == 0)] += .20
        c.tone[e == n - 1] -= .14
        c.fill('kuro', e == n, .4)
        kinshi(c, e < n)
    return L(fn)


def kinshi(c, m):
    """金糸。術を放つと光る（SoubiFx.JINBAORI）"""
    c.glow[m] = (rgb(0xF0B44A) * (.55 + .9 * c.tone[..., None]))[m].clip(0, 1)
    c.ga[m] = .85


def tsukikari(cx=0.0, cy=20.6):
    """背紋。霞の掛かる月を渡る雁三羽"""
    def fn(c):
        if c.face != 's':
            return
        x, y = c.P[..., 0] - cx, c.P[..., 1] - cy
        r = np.hypot(x - .2, y + .1)
        kasumi = ((y < -.55) & (y > -.95)) | ((y < -1.35) & (y > -1.75))
        moon = (r < 2.5) & ~kasumi
        c.fill(KIN, moon, .60)
        c.tone[moon] += (.16 * (c.n3(.9, 5, 2) - .5) - .06 * (r / 2.35))[moon]
        c.tone[(r > 2.5) & (r < 2.75)] -= .16
        kinshi(c, moon)
        for i, (gx, gy) in enumerate(((-1.35, 1.35), (.15, .55), (1.75, .1))):
            g = GAN[i]
            u = np.floor((x - gx) * c.dens + 3.5).astype(int)
            v = np.floor(-(y - gy) * c.dens + 3.5).astype(int)
            for j, row in enumerate(g):
                for i2, ch in enumerate(row):
                    if ch == '#':
                        c.fill('sumi', (u == i2) & (v == j), .22)
                        c.ga[(u == i2) & (v == j)] = 0
    return L(fn)


@wear('jounin_hachigane', density={'n': 4, '*': 3})
def jounin_hachigane(k):
    """無紋の鉢金。黒の鉢巻きに磨いた鋼、耳を鎖で覆い、緋の長い端がなびく"""
    h, m = k.m['head'], k.m
    kuro = cloth('nuregarasu', fold=.6, slant=.05)
    k.wrap('head', 28.7, 31.2, kuro + hem(None, .3, sides='tb', delta=.12), .62, name='hachimaki')
    h.box((-4, 28.9, -4), (4, 30.1, 4), cloth('nuregarasu', fold=.6, seed=3, slant=.05) + hem(None, .3, sides='tb', delta=.1), inflate=.76, rot=(3, 0, -2), name='hachimaki')
    # 額の鋼。五枚を曲げて継ぐ
    face = steel('hagane', angle=76, period=7, bands=1.2) + hem(KIN, .26, sides='tb') + scratches(3, d=.16)
    zs = [(-4.55, -4.30), (-2.7, -5.12), (0, -5.42), (2.7, -5.12), (4.55, -4.30)]
    h.surface([[(x, 31.7 - .06 * abs(x), z + .28) for x, z in zs[::-1]], [(x, 30.3, z) for x, z in zs[::-1]], [(x, 28.9 + .05 * abs(x), z + .10) for x, z in zs[::-1]]], face, smooth=False, two_sided=False, name='itagane')
    h.surface([[(x, 31.7 - .06 * abs(x), z + .7) for x, z in zs], [(x, 31.7 - .06 * abs(x), z + .28) for x, z in zs]][::-1], steel('hagane', tone=.7), smooth=False, name='itagane')
    for x in (-3.7, 3.7):
        for y in (31.0, 29.55):
            h.cbox((x, y, -4.86), (.5, .5, .4), steel(KIN, period=2), name='byou')
    # 真ん中の峰
    h.box((-.22, 28.9, -5.62), (.22, 31.7, -5.2), steel(KIN, angle=88, period=3), rot=(3, 0, 0), pivot=(0, 30.3, -5.4), name='mine')
    # 耳から首の後ろへ垂れる鎖
    k.oval('head', [(4.72, 4.72, 29.0), (4.86, 4.86, 27.4), (5.1, 5.0, 26.2)], mail('tetsu') + hem(KIN, .3, line=False), arc=(74, 286), segs=14, square=.5, name='kusari')
    h.cbox((4.95, 29.0, -1.0), (.5, 1.5, 1.5), steel(KIN, period=3), name='mimi')
    h.cbox((5.2, 29.0, -1.0), (.3, .7, .7), lacquer(U), name='mimi')
    # 結び目と長い端
    kn = V(0, 29.9, 5.1)
    HB = cloth(HI, fold=.7, weave=.25)
    h.cbox(kn, (1.7, 1.7, 1.1), HB, rot=(0, 0, 12), name='knot')
    k.nomirror = True
    h.cbox((-4.95, 29.0, -1.0), (.5, 1.5, 1.5), steel(KIN, period=3), name='mimi')
    h.cbox((-5.2, 29.0, -1.0), (.3, .7, .7), lacquer(U), name='mimi')
    for s in (1, -1):
        h.taper(kn + V(s * .4, -.75, -.4), kn + V(s * 2.6, .85, .35), HB, rot=(0, -s * 16, s * 20), bottom=(1, .8), name='wa')
    k.tails('tail_a', 'head', kn + V(.45, -.5, .35), (.95, -2.3, 1.35), 6, .62, HB + hem(KIN, .22, sides='lr', line=False), end=hem(KIN, .5), grow=.05)
    k.tails('tail_b', 'head', kn + V(-.45, -.5, .25), (-1.05, -2.35, 1.0), 5, .60, HB + hem(KIN, .22, sides='lr', line=False), end=hem(KIN, .5), grow=.05)


def gusoku(k):
    """陣羽織の下の、黒漆の仏胴と籠手"""
    m = k.m
    ch, to, a, f = m['chest'], m['torso'], m['arm_r'], m['forearm_r']
    kuro = cloth('nuregarasu', fold=.9)
    # ---- 具足
    k.wrap('chest', 18, 24.06, kuro, .34, name='under')
    ch.taper((-4.45, 17.9, -2.85), (4.45, 23.3, 2.5), lacquer(U, tone=.52) + L(lambda c: c.fill(KIN, (c.face == 'n') & (np.abs(c.P[..., 1] - 22.75) < .16) | (c.face == 'n') & (np.abs(c.P[..., 1] - 18.5) < .12), .55)), top=(.9, .9), name='hotokedou')
    ch.taper((-.55, 18.0, -3.35), (.55, 22.9, -2.7), lacquer(U, tone=.6), top=(.6, .3), bottom=(.8, .5), name='shinogi')
    to.box((-4.4, 12.0, -2.7), (4.4, 18.1, 2.45), lacquer(U, tone=.50), name='hotokedou')
    for y in (14.2, 16.2):
        to.box((-4.5, y, -2.82), (4.5, y + .3, 2.5), steel(KIN, period=3), name='kinsuji')
    k.oval('chest', [(3.5, 3.6, 25.0), (3.9, 3.7, 24.2), (4.6, 3.2, 23.0)], mail('tetsu') + hem(KIN, .3, line=False), arc=(-62, 62), segs=8, square=.35, name='nodowa')
    # ---- 籠手
    k.puff('arm_r', 17.9, 23.8, kuro, .40, name='kote_sode')
    k.puff('forearm_r', 15.6, 19.4, cloth('nuregarasu', fold=1.0, seed=4), .46, name='kote_sode')
    for i in range(3):
        a.box((8.42 + .06 * i, 21.9 - i * 1.5, -2.5), (8.95 + .06 * i, 23.7 - i * 1.5, 2.5), lacquer(U, tone=.52, seed=i) + hem(KIN, .25, sides='b', line=False), rot=(0, 0, 4), pivot=(8.4, 23.7, 0), name='sode')
    k.puff('forearm_r', 14.4, 17.5, lacquer(U, tone=.5) + hem(KIN, .25, sides='tb', line=False), .56, top=(1.06, 1.08), name='kote')
    f.taper((8.42, 14.0, -1.7), (9.15, 18.4, 1.7), steel('kurogane', angle=82, period=6) + hem(KIN, .25, sides='btlr', line=False), top=(.6, .55), bottom=(.7, .8), shift=(.1, 0), name='kote_ita')
    f.box((9.02, 15.1, -.35), (9.35, 17.0, .35), steel(KIN, period=3), rot=(0, 0, 0), name='kote_suji')
    for y in (14.9, 16.6):
        k.wrap('forearm_r', y, y + .42, cloth(HI, fold=.2), .70, name='himo')
    k.puff('hand_r', 12.7, 14.8, lacquer(U, tone=.5) + hem(KIN, .25, sides='b', line=False), .46, faces='nse', name='tekkou')


@wear('jounin_dou', density=4)
def jounin_dou(k):
    """属性の羽織を重ねた時に、陣羽織を脱いだ姿"""
    gusoku(k)


@wear('jounin_jinbaori', density=4)
def jounin_jinbaori(k):
    """猩々緋の陣羽織。張った肩、折り返した金襴の襟、背に月と雁。下は黒漆の仏胴と籠手"""
    gusoku(k)
    m = k.m
    ch, to = m['chest'], m['torso']
    # ---- 羽織。前は開き、襟が外へ返る

    def front(c):
        if c.face == 'n':
            c.a[np.abs(c.s) < 2.35 + np.clip(20.5 - c.P[..., 1], 0, 9) * .055] = 0
        if c.face == 'u':
            c.a[(np.abs(c.P[..., 0]) < 2.6) & (c.P[..., 2] < 2.2)] = 0
    ch.taper((-4.98, 17.9, -2.98), (4.98, 24.45, 2.98), {'d': None, '*': rasha(1) + L(front) + tsukikari()}, top=(1.04, 1.0), occlude=False, name='jinbaori')
    to.taper((-4.98, 11.7, -2.98), (4.98, 18.25, 2.98), {'d': None, 'u': None, '*': rasha(2) + L(front)}, occlude=False, name='jinbaori')
    # 張った肩。先が少し跳ねる。腕と一緒に動く
    m.bone('sode_kata_r', 'arm_r', (4.6, 23.8, 0))
    sk = m['sode_kata_r']
    sk.taper((3.9, 22.5, -3.15), (9.35, 24.75, 3.15), {'d': None, 'w': None, '*': rasha(4, tone=.53) + fuchi(.45, 'b')}, top=(1.04, .96), rot=(0, 0, 9), pivot=(4.6, 24, 0), name='kata')
    sk.box((4.4, 24.72, -.42), (9.5, 25.0, .42), brocade() + hem(KIN, .25, sides='lr', line=False), rot=(0, 0, 9), pivot=(4.6, 24, 0), name='kata_suji')
    # 立襟。後ろが高く、前で外へ折れて腰まで落ちる
    col = brocade(ground='nuregarasu') + fuchi(.34, 't')
    # 頭(奥行4)の外を回るように、背から一度うしろへ張り出してから立ち上がる
    ne = [(-3.0, 23.6, -3.0), (-4.7, 23.6, -1.2), (-4.7, 23.5, 2.6), (-3.4, 23.0, 3.0), (3.4, 23.0, 3.0), (4.7, 23.5, 2.6), (4.7, 23.6, -1.2), (3.0, 23.6, -3.0)]
    bw = [(-3.0, 24.4, -2.9), (-4.95, 24.6, -1.2), (-5.1, 24.3, 3.0), (-3.7, 24.1, 4.75), (3.7, 24.1, 4.75), (5.1, 24.3, 3.0), (4.95, 24.6, -1.2), (3.0, 24.4, -2.9)]
    tp = [(-3.9, 25.6, -3.9), (-6.1, 26.9, -1.8), (-6.5, 28.0, 4.0), (-4.5, 28.5, 6.35), (4.5, 28.5, 6.35), (6.5, 28.0, 4.0), (6.1, 26.9, -1.8), (3.9, 25.6, -3.9)]
    ch.surface([tp, bw, ne], rasha(7, .54) + fuchi(.4, 't'), smooth=False, two_sided=False, name='eri')
    q = V(.95, 1, .94)
    ch.surface([[V(p) * q for p in tp[::-1]], [V(p) * q for p in bw[::-1]]], brocade(ground='nuregarasu'), smooth=False, two_sided=False, name='eri_ura')
    ch.surface([tp, [V(p) * q for p in tp]], steel(KIN, period=4), smooth=False, two_sided=True, name='eri_fuchi')
    # 折り返し。胸で広く、裾へ細く
    for s in (1, -1):
        for b, lap in ((ch, [[(2.75, 24.6, -3.0), (5.3, 24.5, -3.25)], [(2.35, 21.6, -3.22), (5.0, 21.9, -3.62)], [(2.42, 18.0, -3.16), (4.1, 18.0, -3.42)]]),
                       (to, [[(2.42, 18.1, -3.16), (4.1, 18.1, -3.42)], [(2.62, 14.6, -3.13), (3.6, 14.6, -3.30)], [(2.82, 11.7, -3.11), (3.3, 11.7, -3.2)]])):
            g = np.array(lap) * V(s, 1, 1)
            g = g[:, ::-1] if s > 0 else g
            b.surface(g, brocade(ground='nuregarasu') + fuchi(.3, 'l' if s > 0 else 'r'), smooth=False, name='kaeshi')
    # 腰の後ろの縫い返しと、帯
    k.wrap('torso', 12.0, 13.4, cloth('nuregarasu', fold=.4) + hem(KIN, .25, sides='tb', line=False), .80, faces='n', name='obi')

    def late():
        # 胸紐。金の釦と、房
        for s in (1, -1):
            ch.cbox((s * 2.75, 19.6, -3.6), (.9, .9, .45), steel(KIN, period=3), rot=(0, 0, 45), name='botan')
            ch.tube([(s * 2.6, 19.55, -3.7), (s * 1.3, 18.75, -3.95), (0, 18.6, -3.95)], .22, rope('washi', pitch=.7), segs=5, n=3, smooth=False, name='munahimo')
        ch.cbox((0, 18.6, -4.0), (.95, .95, .6), rope('washi', pitch=.6), rot=(0, 0, 45), name='munahimo')
        k.tassel('fusa_a', 'chest', (.35, 18.3, -4.05), 1.9, .36, 'washi', cord=.7)
        k.tassel('fusa_b', 'chest', (-.35, 18.3, -4.05), 1.9, .36, 'washi', cord=1.2)
    k.late.append(late)


@wear('jounin_hakama')
def jounin_hakama(k):
    """裾を絞った野袴。黒に細い金の縁、膝に漆の板"""
    m = k.m
    lg, sh = m['leg_r'], m['shin_r']
    hk = cloth('nuregarasu', fold=1.0)
    k.wrap('torso', 11.2, 12.5, hk, .44, name='koshi')
    k.puff('leg_r', 5.3, 12.3, hk + pleat(1.4, .10, .20).on(lambda c: c.face in 'nse'), .44, bottom=(1.18, 1.26), name='momo')
    k.puff('shin_r', 3.3, 6.8, cloth('nuregarasu', fold=1.1, seed=3), .74, bottom=(.84, .84), top=(1.02, 1.02), name='hiza')
    for i in range(2):
        lg.taper((.5, 7.3 - i * 1.9, -3.55 - .05 * i), (4.0, 9.6 - i * 1.9, -3.0), lacquer(U, tone=.52, seed=i) + hem(KIN, .28, sides='b', line=False), top=(.96, .7), rot=(-3, 0, 0), pivot=(0, 8, -3), name='haidate')
    lg.box((4.55, 6.4, -.5), (4.85, 11.8, .5), brocade() + hem(KIN, .25, sides='lr', line=False), rot=(0, 0, 4), pivot=(4.6, 11.8, 0), name='suji')
    k.wrap('shin_r', 3.2, 3.75, rope(HI, along='x', pitch=.8), .52, name='himo')


@wear('jounin_tabi')
def jounin_tabi(k):
    """黒漆の臑当に緋の紐。白い鼻緒の草鞋"""
    m = k.m
    k.foot_bone()
    k.tabi('nuregarasu', 'wara', 'washi')
    for e in m['foot_r'].elems:
        if e.name in ('foot', 'toe', 'toes'):
            for p in e.patches:
                p.grid = p.grid + (p.grid - V(1.95, 1.0, -.4)) * V(.07, .10, .06)
    sh = m['shin_r']
    k.puff('shin_r', .8, 4.0, cloth('nuregarasu', fold=.5), .36, name='kyahan')
    sh.taper((.1, 1.1, -3.05), (4.2, 5.3, -2.3), lacquer(U, tone=.52) + hem(KIN, .28, sides='tblr', line=False), top=(.82, .8), bottom=(.9, .8), shift=(0, -.15), name='suneate')
    sh.box((1.85, 1.4, -3.32), (2.4, 5.2, -2.9), steel(KIN, angle=88, period=3), name='mine')
    sh.box((4.12, 1.4, -1.9), (4.55, 4.4, 1.6), lacquer(U, tone=.5, seed=2) + hem(KIN, .25, sides='tb', line=False), name='suneate')
    for y in (1.7, 3.3):
        k.wrap('shin_r', y, y + .45, cloth(HI, fold=.2), .62, name='himo')
