"""笠と被り物: 編笠・三度笠・山岡頭巾・鉢金。面と同じ枠(頭の飾り)へ着ける"""
import math

import numpy as np

from ..model import V
from ..paint import *
from . import soubi_kit as K
from .soubi_kit import P, layer, wear, worn

P.PALETTE['suge'] = (0x5E4526, 0xB08E50, 0xF0DCA0)        # 菅の葉
P.PALETTE['suge_furu'] = (0x4A3722, 0x8E7244, 0xD6BC80)    # 雨と日に焼けた菅
P.PALETTE['yatsure'] = (0x14182A, 0x343C58, 0x77809C)      # 旅でやつれた紺


@layer
def ajiro(c, r='suge', step=5, tone=.52, seed=0):
    """網代編み。縦横の竹ひごが、二つずつずれて越え合う"""
    c.base(r, tone)
    a, b = c.si // 1, c.ti // 1
    q = (a // 2 + b // 2 * 2) % 4
    warp = q < 2
    c.tone += np.where(warp, .09, -.10)
    c.tone[warp & (a % 2 == 0)] += .07
    c.tone[~warp & (b % 2 == 0)] += .06
    c.tone[((a // 2 + b // 2 * 2) % 4 == 1) & (a % 2 == 1)] -= .14
    c.tone += (c.n3(.35, seed, 3) - .5) * .28
    c.edge = .1


@layer
def suge(c, r='suge_furu', rings=1.7, blades=1, tone=.52, seed=0):
    """菅を放射に並べ、糸で輪に縫い留める。c.s は周り、c.t は頂から縁へ"""
    c.base(r, tone)
    h = np.sin(np.floor(c.si / blades) * 12.9898 + seed) * 43758.5453
    h = h - np.floor(h)
    c.tone += (h - .5) * .30
    h2 = np.sin(np.floor(c.si / blades) * 78.233 + np.floor(c.t / 2.6) * 3.7 + seed) * 43758.5453
    c.tone += ((h2 - np.floor(h2)) - .5) * .16
    ring = (c.t % rings) < .22
    c.tone[ring] -= .20
    c.tone[((c.t % rings) >= .22) & ((c.t % rings) < .50)] += .09
    c.tone += (c.n3(.25, seed + 3, 3) - .5) * .30
    c.edge = .1


@wear('amigasa', density=4, max_size=1024, kind='kasa')
def amigasa(k):
    """編笠。目もとまで深く沈む、網代の笠。顔は中から見え、外からは見えない"""
    h = k.m['head']
    pro = [(.30, 37.0), (2.6, 36.45), (5.0, 35.0), (6.9, 32.7), (8.15, 30.2), (8.9, 27.6)]
    m = ajiro('suge', seed=2) + grad(-.16, 0, 1)
    h.lathe(pro, m, segs=16, square=.12, smooth=False, two_sided=False, name='kasa')
    h.lathe([(r - .30, y - .30) for r, y in pro[::-1]], ajiro('suge_furu', tone=.30, seed=5), segs=16, square=.12, smooth=False, two_sided=False, density=3, name='kasa_ura')
    h.lathe([(8.98, 27.95), (9.12, 27.55), (8.75, 27.2), (8.5, 27.5)], rope('suge_furu', pitch=.8, along='x'), segs=16, square=.12, smooth=False, two_sided=True, name='fuchi')
    # 頂の飾り編みと、紺の押さえ布
    h.lathe([(.05, 37.7), (.75, 37.45), (.95, 36.95), (.55, 36.65)], rope('suge_furu', pitch=.6), segs=8, smooth=False, name='itadaki')
    h.lathe([(5.12, 35.05), (5.95, 34.02)], cloth('kon' if 'kon' in P.PALETTE else 'ai', fold=.3) + hem(None, .25, sides='tb', delta=.12), segs=16, square=.12, smooth=False, two_sided=False, name='nuno')
    # 顎紐
    for s in (1, -1):
        h.tube([(s * 5.2, 29.4, -.8), (s * 4.75, 26.6, -1.6), (s * 2.7, 23.6, -3.6), (s * .3, 23.0, -4.5)], .20, rope('shu', pitch=.7), segs=4, n=6, smooth=False, name='himo')
    h.cbox((0, 23.0, -4.55), (.8, .8, .6), rope('shu', pitch=.6), rot=(0, 0, 45), name='musubi')
    k.tassel('fusa_a', 'head', (.3, 22.7, -4.6), 1.6, .32, 'shu', cord=.6)
    k.tassel('fusa_b', 'head', (-.3, 22.7, -4.6), 1.6, .32, 'shu', cord=1.1)


def tare(k):
    """品の絵のための、裂けた布の垂れ。前だけ開いて顔が見える"""
    m = k.m
    rnd = np.random.default_rng(7)
    n = 15
    for i in range(n):
        a = 48 + (360 - 96) * i / (n - 1) + rnd.uniform(-3, 3)
        t = math.radians(a)
        d, sd = V(math.sin(t), 0, -math.cos(t)), V(math.cos(t), 0, math.sin(t))
        back = .5 - .5 * math.cos(t)
        ln = rnd.uniform(4.2, 6.2) + 3.4 * back
        cut = i % 4 == 2
        ln *= .52 if cut else 1
        seg_n = 2 if ln < 5 else 3
        w = rnd.uniform(1.25, 1.75)
        pts = [d * (12.35 - .10 * j) + V(0, 30.55 - ln * j / seg_n, 0) for j in range(seg_n + 1)]
        bs = m.chain(f'tare{i}', 'head', pts, 'scarf')
        sh = rnd.uniform(-.08, .08)
        for j, b in enumerate(bs):
            last = j == seg_n - 1
            mt = cloth('yatsure', fold=.8, tone=.50 + sh, seed=i * 5 + j)
            if last:
                mt = mt + ragged(1.9, 1.1, seed=i)
            if i % 3 == 1 and j == 0:
                mt = mt + hole(lambda c: np.hypot((c.s - .3) / .45, (c.t - c.hpx * .62) / .8) > 1)
            e = w * (.82 if last else 1.04)
            b.surface([[pts[j] + sd * w, pts[j] - sd * w], [pts[j + 1] + sd * e, pts[j + 1] - sd * e]], mt, smooth=False, name='tare')
            w = e


@wear('sandogasa', density=4, max_size=1024, kind='kasa')
def sandogasa(k):
    """三度笠。日に焼けた広い菅笠。縁に縫い付けた布は、長い旅で裂けて垂れる"""
    h, m = k.m['head'], k.m
    pro = [(.4, 36.6), (3.4, 35.75), (6.6, 34.3), (9.8, 32.5), (12.6, 30.7)]
    h.lathe(pro, suge(seed=4) + dirt('kuri', 0, .0) if False else suge(seed=4), segs=20, smooth=False, two_sided=False, name='kasa')
    h.lathe([(r - .12, y - .42) for r, y in pro[::-1]], suge('suge_furu', tone=.27, seed=8), segs=20, smooth=False, two_sided=False, density=3, name='kasa_ura')
    h.lathe([(12.5, 31.0), (12.85, 30.65), (12.5, 30.25)], rope('kogecha', pitch=.9, along='x'), segs=20, smooth=False, two_sided=True, name='fuchi')
    for a in range(0, 360, 45):                      # 裏の竹の骨
        t = math.radians(a + 22.5)
        d = V(math.sin(t), 0, -math.cos(t))
        h.tube([V(0, 35.6, 0) + d * 1.5, V(0, 32.9, 0) + d * 7.6, V(0, 30.25, 0) + d * 12.2], .14, wood('take' if 'take' in P.PALETTE else 'ki', tone=.45), segs=4, n=3, smooth=False, name='hone')
    h.lathe([(.05, 37.35), (.85, 37.05), (1.15, 36.5), (.8, 36.1)], leather('kogecha'), segs=8, smooth=False, name='itadaki')
    # 継ぎ当て。破れを紺の布で塞いだ跡
    for a, r0, r1, w, col in ((118, 5.2, 8.6, 2.4, 'yatsure'), (250, 7.8, 10.6, 2.0, 'kogecha')):
        t = math.radians(a)
        d, sd = V(math.sin(t), 0, -math.cos(t)), V(math.cos(t), 0, math.sin(t))
        y = lambda r: float(np.interp(r, [p[0] for p in pro], [p[1] for p in pro])) + .14
        g = [[d * r + sd * w / 2 + V(0, y(r), 0), d * r - sd * w / 2 + V(0, y(r), 0)] for r in (r0, r1)]
        h.surface(g, cloth(col, fold=.3) + stitch('washi', .3, every=3), smooth=False, name='tsugi')
    if K.ICON:                                        # 着た時の垂れ布は、布の物理(client/item/soubi/KasaTare.java)が描く
        tare(k)
    for s in (1, -1):
        h.tube([(s * 5.4, 31.2, -.6), (s * 4.75, 27.0, -1.4), (s * 2.7, 23.6, -3.6), (s * .3, 23.0, -4.5)], .20, rope('yatsure', pitch=.7), segs=4, n=6, smooth=False, name='himo')
    h.cbox((0, 23.0, -4.55), (.8, .8, .6), rope('yatsure', pitch=.6), rot=(0, 0, 45), name='musubi')
    k.tails('himo_a', 'head', (.35, 22.8, -4.7), (.12, -1.3, 0), 2, .22, cloth('yatsure', fold=.4))
    k.tails('himo_b', 'head', (-.35, 22.8, -4.7), (-.12, -1.1, 0), 2, .22, cloth('yatsure', fold=.4))


@wear('yamaoka_zukin', density=4, kind='kasa')
def yamaoka_zukin(k):
    """山岡頭巾。頭から肩までをひと続きの布で包み、とがった頂が後ろへ折れる。口もとを隠した端が胸へ垂れる"""
    m, h = k.m, k.m['head']
    su, ura = cloth('sumi', fold=.95, weave=.6, tone=.54, seed=1), cloth('budou' if 'budou' in P.PALETTE else 'murasaki' if 'murasaki' in P.PALETTE else 'enji', fold=.6, tone=.42)

    def face(c):
        """顔の窓。目もとだけ開ける"""
        if c.face == 'n':
            c.a[(np.abs(c.P[..., 0]) < 3.75) & (c.P[..., 1] < 29.35) & (c.P[..., 1] > 26.35)] = 0
    h.box((-4, 24.0, -4), (4, 31.6, 4), su + L(face), inflate=.74, occlude=False, name='zukin')
    # 窓の縁。裏地がのぞく
    for y, r in ((29.3, 6), (26.35, -5)):
        h.box((-4.15, y - .22, -5.05), (4.15, y + .26, -4.45), ura, rot=(r, 0, 0), name='ura')
    h.taper((-4.5, 32.0, -4.3), (4.5, 34.3, 4.6), {'d': None, '*': su}, top=(.60, .56), shift=(0, 1.2), name='zukin')
    h.taper((-2.45, 34.0, -1.2), (2.45, 35.7, 4.4), {'d': None, '*': su}, top=(.30, .42), shift=(.5, 1.9), rot=(-14, 0, 0), pivot=(0, 34, 1), name='tongari')
    # 折れた頂の先。揺れる
    b = m.chain('saki', 'head', [V(.4, 35.0, 4.4), V(.9, 34.0, 6.2), V(1.0, 32.0, 6.9)], 'tassel')
    b[0].tube([(.4, 35.0, 3.6), (.9, 34.6, 5.4), (.9, 33.9, 6.3)], [1.15, .85, .62], su, segs=6, n=3, smooth=False, name='saki')
    b[1].tube([(.9, 34.0, 6.2), (1.0, 32.9, 6.8), (1.0, 31.7, 6.9)], [.62, .5, .12], su, segs=6, n=3, smooth=False, name='saki')
    # 口もとの重ね
    h.taper((-4.95, 23.2, -5.25), (4.95, 26.5, -3.0), cloth('sumi', fold=1.0, tone=.57, slant=.5, seed=5) + hem(None, .3, sides='t', delta=.12), top=(1, 1), bottom=(.92, .92), rot=(0, 0, 2), faces='nsewu', name='fukumen')
    # 首と肩の覆い。胸の骨に載せるので、首を回してもよじれない
    k.oval('chest', [(4.9, 4.7, 25.2), (6.6, 4.4, 24.75), (9.3, 4.5, 24.35), (10.2, 4.9, 21.0), (9.8, 5.0, 19.3)], cloth('sumi', fold=1.3, weave=.6, tone=.52, seed=9) + hem('enji', .3, sides='b', line=True), segs=16, square=.35, wave=.45, waves=6, name='kata')
    # 胸へ垂れる二本の端
    for s, l in ((1, 1.75), (-1, 1.45)):
        k.tails(f'hashi_{"a" if s > 0 else "b"}', 'chest', (s * 1.5, 23.4, -5.1), (s * .16, -l, -.06), 4, .95, cloth('sumi', fold=.7, tone=.58, seed=3 + s) + hem(None, .25, sides='lr', delta=.12), dyn='scarf', end=hem('enji', .55))


@wear('hachigane', density={'n': 5, '*': 4}, kind='hachi')
def hachigane(k):
    """鉢金。無地の鋼の板を白い鉢巻きに縫い付けた物。刃を受けた傷だけが模様"""
    h, m = k.m['head'], k.m
    shiro = cloth('gofun' if 'gofun' in P.PALETTE else 'washi', fold=.7, slant=.04, tone=.55)
    k.wrap('head', 28.6, 31.0, shiro + hem(None, .3, sides='tb', delta=.14), .66, name='hachimaki')
    h.box((-4, 29.2, -4), (4, 30.2, 4), cloth('washi', fold=.6, seed=3, slant=.05, tone=.60), inflate=.80, rot=(-2, 0, 2.5), name='hachimaki')
    st = steel('hagane', angle=80, period=8, bands=1.1, seed=4, tone=.62)
    xs, zs = (3.55, 2.1, .72, -.72, -2.1, -3.55), (4.86, 5.38, 5.62, 5.62, 5.38, 4.86)
    top = [(x * .96, 31.25 - abs(x) * .05, -z + .14) for x, z in zip(xs, zs)]
    mid = [(x, 29.9, -z - .10) for x, z in zip(xs, zs)]
    bot = [(x * .97, 28.55 + abs(x) * .05, -z + .10) for x, z in zip(xs, zs)]

    def kizu(c):
        x, y = c.P[..., 0], c.P[..., 1]
        for a, b, w in (((-2.9, 30.9), (-.6, 29.1), .10), ((1.0, 30.7), (2.4, 30.2), .08), ((1.7, 29.2), (3.0, 29.6), .07)):
            dx, dy = b[0] - a[0], b[1] - a[1]
            t = np.clip(((x - a[0]) * dx + (y - a[1]) * dy) / (dx * dx + dy * dy), 0, 1)
            d = np.hypot(x - a[0] - t * dx, y - a[1] - t * dy)
            c.tone[d < w] -= .26
            c.tone[(d >= w) & (d < w + .16) & (y > a[1] + t * dy)] += .16
    h.surface([top, mid, bot], st + L(kizu) + hem('tetsu', .24, sides='tblr', line=False), smooth=False, two_sided=False, name='ita')
    for a in (top, bot[::-1]):
        h.surface([[V(p) + V(0, 0, .5) for p in a], a], steel('tetsu', tone=.42), smooth=False, two_sided=True, name='ita_fuchi')
    for s in (1, -1):
        h.box((s * 3.4, 28.75, -4.95), (s * 3.75, 31.05, -4.3), steel('tetsu', tone=.45), name='ita_waki')
        h.cbox((s * 4.72, 29.8, -2.2), (.35, 1.3, 1.6), leather('kogecha'), name='tome')
        for y in (30.8, 29.0):
            h.cbox((s * 3.05, y, -5.12), (.42, .42, .32), brass(period=3), rot=(0, s * 18, 0), name='byou')
    h.cbox((0, 29.8, 5.1), (1.7, 1.5, 1.0), shiro, name='musubi')
    for s in (1, -1):
        h.box((s * .5, 29.4, 4.75), (s * 2.6, 30.7, 5.35), shiro, rot=(0, 0, s * 18), name='wa')
    k.tails('hashi_a', 'head', (.55, 29.2, 5.35), (.50, -1.9, .35), 4, .85, shiro, end=ragged(1.2, 1.2, seed=2))
    k.tails('hashi_b', 'head', (-.45, 29.2, 5.4), (-.20, -2.2, .30), 4, .85, cloth('washi', fold=.7, seed=9, tone=.52), end=ragged(1.4, 1.1, seed=6))
