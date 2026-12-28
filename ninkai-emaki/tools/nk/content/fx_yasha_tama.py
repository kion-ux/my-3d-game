"""玉緒の大道具 yasha/tako・tama_*・shakudama・yonshakudama・nezumi・ryuusei・itomaki・tsutsu_*・tourou・yatai_*・nobori。

    python3 tools/nk/content/fx_yasha_tama.py [tako …] [--view 出力先] [--quick]

16 = 1 ブロック。凧は水平に寝かせた板で、+Z が頭。絵は下（-Y）を向き、玉緒は骨組みのある上に立つ。
凧の骨: k00〜k21=張ってある紙 y00〜y21=破れた紙（描く側がどちらかを隠す） hone=竹の骨 unari=唸り弓。
玉は原点が真ん中。locator hi=導火線の先。
"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(HERE, '../..')))

from nk.content import fx_beasts as B  # noqa: E402
from nk.content.fx_beasts import Moves  # noqa: E402
from nk.model import Model, V  # noqa: E402
from nk.paint import L, cloth, flat, hair, hole, lacquer, layer, leather, paper, rope, steel, straw, wood  # noqa: E402

TAU = 2 * math.pi
WASHI = (0x8C7C5C, 0xE8DCBC, 0xFFFBEA)
KRAFT = (0x4A3618, 0xB08A4E, 0xE8CC94)
KON = (0x060A1E, 0x1B2A62, 0x5674C4)
SHU = (0x5A0E0C, 0xCC3418, 0xFF8850)
SHIRO = (0x8E8674, 0xEDE6D2, 0xFFFFF6)
KIN = (0x5A3A08, 0xD89A20, 0xFFE68A)
TAKE = (0x5C4418, 0xB8923E, 0xF0DC94)
KURO = (0x060507, 0x1C191E, 0x57505C)
AO = (0x0A2038, 0x2A6CA8, 0x90D8F8)
GIN = (0x3A4048, 0xA4B0BC, 0xF6FCFF)
MOMO = (0x5A1030, 0xD84878, 0xFFA8C4)
IRO = {'kiku': KIN, 'botan': SHU, 'yanagi': GIN, 'hachi': AO}
W, D = 32.0, 42.0


def sori(x, z):
    """風をはらんだ反り。左右の縁が上がる"""
    return 5.0 * (x / W) ** 2 - 1.2 * math.cos(z / D * 1.4)


def tako_e(torn=0, seed=0):
    """凧絵。藍の夜空に、四重に開いた菊花火。裾は青海波、縁は朱。torn>0 なら破れて穴が空く"""
    def f(c):
        paper(WASHI, tone=.60, seed=2)(c)
        x, z = c.P[..., 0], c.P[..., 2]
        n = c.n3(.16, 5, 3)
        c.fill(KON, np.ones(x.shape, bool), None)
        c.tone[:] = .34 + .20 * np.clip((-z - 6) / 36, 0, 1) + (n - .5) * .22
        # 青海波
        w = z < -22 + 1.5 * np.sin(x * .3)
        r = np.full(x.shape, 9.)
        for q in range(-1, 5):                                                # 手前の波ほど上に重なる
            cz = -47 + q * 5.0
            cx = np.round((x - (q % 2) * 6) / 12) * 12 + (q % 2) * 6
            d = np.hypot(x - cx, z - cz)
            m = w & (d < 7.2) & (z >= cz)
            r = np.where(m & (r > 8), d, r) if q else np.where(m, d, r)
        k = w & (r < 7.2)
        c.fill(SHIRO, k & ((r % 2.4) < 1.0), None)
        c.tone[k & ((r % 2.4) < 1.0)] = .62
        c.fill(AO, k & ((r % 2.4) >= 1.0), None)
        c.tone[k & ((r % 2.4) >= 1.0)] = .40
        # 菊花火
        ox, oz = 0., 8.
        d = np.hypot(x - ox, z - oz) / 27
        a = np.arctan2(x - ox, z - oz)
        N = 22
        for i, col in enumerate((SHIRO, KIN, SHU, MOMO)):
            lo, hi = i / 4, (i + 1) / 4
            of = (i % 2) * .5
            t = np.abs(((a / TAU * N + of) % 1) - .5) * 2                    # 0=筋の真ん中
            wid = np.abs(t) * np.pi * d * 27 / N
            m = (d >= lo + .015) & (d < hi) & ((wid < .62 + .5 * (d - lo) * 4) | ((d > hi - .055) & (wid < 1.9)))
            m &= ~(k)
            c.fill(col, m, None)
            c.tone[m] = (.50 + .30 * (d - lo) * 4)[m]
        # 縁
        e = np.minimum(W - np.abs(x), D - np.abs(z))
        m = e < 3.2
        c.fill(SHU, m, None)
        c.tone[m] = .48
        m = (e >= 3.2) & (e < 4.2)
        c.fill(SHIRO, m, None)
        c.tone[m] = .62
        c.tone += (c.n3(.5, 9, 2) - .5) * .10
        if torn:
            q = c.n3(.13, 40 + seed, 3)
            c.a = np.where(q > .47, 0., c.a) if c.a is not None else np.where(q > .47, 0., 1.)
            g = (q > .43) & (q <= .47)
            c.fill((0x1A0C06, 0x6A3014, 0xF09040), g, None)
            c.tone[g] = .5
    return L(f)


def tako():
    m = Model('yasha/tako', 3, seed=71, max_size=1024)
    X, Z = (-W, 0, W), (-D, -D / 3, D / 3, D)
    for r in range(3):
        for c in range(2):
            x0, x1, z0, z1 = X[c], X[c + 1], Z[r], Z[r + 1]
            g = [[(x, sori(x, z), z) for x in np.linspace(x0, x1, 6)] for z in np.linspace(z1, z0, 5)]
            for nm, t in (('k', 0), ('y', 1)):
                b = m.bone(f'{nm}{r}{c}', None, (0, 0, 0))
                b.surface(np.array(g), tako_e(t, r * 2 + c), two_sided=True, smooth=False, occlude=False, name='kami')
    h = m.bone('hone', None, (0, 0, 0))
    tk = wood(TAKE, axis='z', tone=.52)
    up = lambda x, z, o=.9: (x, sori(x, z) + o, z)
    for x in (-W + .6, -W / 2, 0, W / 2, W - .6):
        h.tube([up(x, z) for z in np.linspace(-D, D + (6 if abs(x) < 1 else 0), 7)], .72 if x else .95, tk, segs=5, n=7, smooth=False, name='take')
    for z in (-D + .6, -D / 3, D / 3, D - .6):
        h.tube([up(x, z, 1.7) for x in np.linspace(-W - 2, W + 2, 9)], .70, tk, segs=5, n=9, smooth=False, name='take')
    for s in (1, -1):
        h.tube([up(s * q * W, q * D, 2.3) for q in np.linspace(-1, 1, 9)], .62, tk, segs=5, n=9, smooth=False, name='take')
    for x in (-W / 2, 0, W / 2):                                              # 骨の合わせ目を縛る
        for z in (-D / 3, D / 3):
            h.cbox(up(x, z, 1.4), (2.6, 2.0, 2.6), rope(SHU, pitch=.7, tone=.5), name='musubi')
    # 足を掛ける綱の輪、前と後ろ
    for z, s in ((9, 1), (-9, -1)):
        h.tube([up(-6, z, 1.6), up(-3.5, z, 4.4), up(0, z, 5.2), up(3.5, z, 4.4), up(6, z, 1.6)], .75, rope(SHIRO, pitch=.9, tone=.56), segs=6, n=9, smooth=False, name='ashikake')
    # 頭の唸り弓: 張った籐が風で鳴る
    u = m.bone('unari', None, (0, 3, D + 3))
    u.tube([(x, 7.5 - 6.5 * (x / 30) ** 2 + 1.0, D + 4.5) for x in np.linspace(-30, 30, 11)], .80, lacquer(SHU, tone=.46), segs=6, n=11, smooth=False, name='yumi')
    u.surface(np.array([[(x, 2.4 + dy, D + 4.5) for x in np.linspace(-29, 29, 9)] for dy in (.8, -.8)]), paper(WASHI, tone=.62), two_sided=True, smooth=False, name='tou')
    for s in (1, -1):                                                          # 角の房
        u.taper((s * 31 - 1.6, -5.4, D - .8), (s * 31 + 1.6, 3.2, D + 2.4), hair(SHU, tone=.52), top=(.4, .4), name='fusa')
    for n, p in (('ito_l', (-W * .6, -.5, D * .5)), ('ito_r', (W * .6, -.5, D * .5)), ('ito_s', (0, -.5, -D * .5)), ('o_l', (-W + 2, 3, -D)), ('o_c', (0, 0, -D)), ('o_r', (W - 2, 3, -D))):
        m.locator(n, 'hone', p)
    return m


@layer
def harigami(c, r=6., seed=0):
    """紙を幾重にも貼った玉の肌。貼り目の筋と、糊のむら"""
    c.base(KRAFT, .54)
    p = c.P
    s = c.seed_mat + seed
    q = p @ np.array([[.7, .3, .6], [.4, -.8, .5], [-.5, .5, .7]]).T
    e = np.min(np.abs(((q / (r * .46)) % 1) - .5), axis=-1)
    c.tone -= .20 * (e < .045)
    c.tone += (c.n3(.30 * 6 / r, s, 3) - .5) * .34


def tama(name, r, iro, seed, naw=False, yon=False):
    m = Model('yasha/' + name, 5 if r < 12 else 3, seed=seed, max_size=512)
    b = m.bone('tama', None, (0, 0, 0))
    n = 14 if r > 7 else 10
    b.lathe([(.02, r)] + [(r * math.sin(a), r * math.cos(a)) for a in np.radians(np.linspace(18, 162, 9))] + [(.02, -r)], harigami(r, seed), segs=n, smooth=r > 7, name='tama')
    b.lathe([(r * 1.0, r * .30), (r * 1.035, r * .20), (r * 1.035, -r * .20), (r * 1.0, -r * .30)], cloth(iro, tone=.54, fold=.15), segs=n, smooth=r > 7, name='obi')
    for y in (.33, -.33):
        q = math.sqrt(1 - y * y) * r
        b.lathe([(q * 1.0, y * r + r * .035), (q * 1.05, y * r), (q * 1.0, y * r - r * .035)], cloth(SHIRO, tone=.60, fold=.1), segs=n, smooth=False, name='obi')
    if naw:                                                                   # 注連縄を十文字に
        for ax in 'xz':
            b.torus((0, 0, 0), r * 1.05, r * .075, rope(SHIRO, pitch=.9, tone=.58), axis=ax, segs=18, ring=5, name='nawa')
        b.torus((0, 0, 0), r * 1.09, r * .085, rope(SHU, pitch=.9, tone=.50), axis='y', segs=18, ring=5, name='nawa')
    if yon:                                                                   # 紙垂と、四方の朱の札
        for i in range(4):
            a = TAU * i / 4 + TAU / 8
            d, s = V(math.sin(a), 0, math.cos(a)), V(math.cos(a), 0, -math.sin(a))
            o = d * r * 1.12
            for j in range(3):
                k = o + V(0, -r * (.10 + .20 * j), 0) + d * r * .02 + s * r * .07 * (j % 2 * 2 - 1)
                b.plane(tuple(k - s * r * .09), tuple(k + s * r * .09), tuple(k - s * r * .09 - V(0, r * .20, 0)), paper(SHIRO, tone=.66), name='shide')
    t = m.bone('ryuzu', 'tama', (0, r, 0))
    t.lathe([(.02, r * 1.44), (r * .13, r * 1.42), (r * .20, r * 1.30), (r * .26, r * 1.02), (r * .30, r * .92)], lacquer(SHU, tone=.46), segs=8, smooth=False, name='ryuzu')
    t.tube([(0, r * 1.40, 0), (r * .10, r * 1.62, r * .05), (-r * .05, r * 1.84, 0)], max(.35, r * .045), rope(SHIRO, pitch=.5, tone=.56), segs=5, n=5, smooth=False, name='hinawa')
    m.locator('hi', 'ryuzu', (-r * .05, r * 1.86, 0))
    return m


def nezumi():
    m = Model('yasha/nezumi', 6, seed=77, max_size=256)
    b = m.bone('wa', None, (0, 0, 0))
    b.torus((0, 0, 0), 2.6, .85, cloth(SHU, tone=.54, fold=.1), axis='y', segs=14, ring=6, smooth=False, name='wa')
    for i in range(7):
        a = TAU * i / 7
        b.cbox((2.6 * math.sin(a), 0, 2.6 * math.cos(a)), (.7, 1.95, 1.95), cloth(KIN if i % 2 else SHIRO, tone=.58, fold=.1), rot=(0, math.degrees(a) + 90, 0), name='maki')
    b.tube([(2.6, 0, .4), (3.6, .4, 1.6), (4.6, .2, 2.0)], .28, rope(SHIRO, pitch=.5), segs=4, n=4, smooth=False, name='hinawa')
    m.locator('hi', 'wa', (4.6, .2, 2.0))
    return m


def ryuusei():
    """龍勢。-Z へ飛ぶ。長い竹の尾に、朱の火薬筒"""
    m = Model('yasha/ryuusei', 5, seed=78, max_size=256)
    b = m.bone('ya', None, (0, 0, 0))
    b.lathe([(.02, -9.5), (1.0, -6.4), (1.55, -4.8), (1.55, 5.2), (1.1, 5.6)][::-1], cloth(SHU, tone=.54, fold=.15), axis='z', segs=8, smooth=False, name='tsutsu')
    for z in (-4.0, 0, 4.4):
        b.lathe([(1.58, .5), (1.80, 0), (1.58, -.5)], cloth(KIN if z else SHIRO, tone=.60, fold=.1), center=(0, 0, z), axis='z', segs=8, smooth=False, name='obi')
    b.tube([(0, -1.7, -3), (0, -1.7, 12), (0, -1.5, 27)], .36, wood(TAKE, axis='z', tone=.56), segs=5, n=3, smooth=False, name='sao')
    for i in range(3):
        a = TAU * i / 3
        b.taper((-.12, 1.3, 1.6), (.12, 3.8, 5.6), paper(SHIRO, tone=.62), top=(1, .5), rot=(0, 0, math.degrees(a)), pivot=(0, 0, 0), name='hane')
    m.locator('hi', 'ya', (0, 0, 5.8))
    return m


def itomaki():
    """凧糸の糸枠。四本柱の枠に、朱の太糸を幾重にも巻いた、膝ほどの大きさ。底は橇"""
    m = Model('yasha/itomaki', 4, seed=79, max_size=512)
    b = m.bone('waku', None, (0, 0, 0))
    w = lambda ax='y': wood((0x3A2410, 0x8A5A2C, 0xD8A868), axis=ax, tone=.50)
    b.lathe([(5.4, 11.6), (6.6, 10.6), (6.9, 8), (6.6, 5.4), (5.4, 4.4)], rope(SHU, pitch=.7, tone=.52, along='x'), segs=12, smooth=False, name='ito')
    for i in range(4):
        a = TAU * i / 4 + TAU / 8
        b.cbox((5.4 * math.sin(a), 8, 5.4 * math.cos(a)), (1.5, 13.4, 1.5), w(), rot=(0, math.degrees(a), 0), name='hashira')
    for y in (2.2, 13.8):
        for r in (0, 90):
            b.cbox((0, y, 0), (14.6, 1.4, 2.0), w('x'), rot=(0, 45 + r, 0), name='waku')
    b.tube([(0, -.2, 0), (0, 17.6, 0)], .85, w(), segs=6, n=2, smooth=False, name='jiku')
    b.tube([(0, 17.0, 0), (4.4, 17.2, 0), (4.4, 20.0, 0)], .6, w('x'), segs=6, n=4, smooth=False, name='totte')
    for s in (1, -1):
        b.tube([(s * 4.4, 1.6, -9.6), (s * 4.4, -.1, -7), (s * 4.4, -.2, 0), (s * 4.4, -.1, 7), (s * 4.4, 1.8, 10)], .75, w('z'), segs=5, n=8, smooth=False, name='sori')
        b.lathe([(.02, 1.1), (.8, .8), (1.05, 0), (.7, -.7), (.02, -.9)], steel(KIN, tone=.6), center=(s * 7.2, 3.6, 0), segs=8, smooth=False, name='suzu')
    m.locator('ito', 'waku', (0, 9, 0))
    return m


def tsutsu(name, aka):
    """地に据えた打ち上げ筒。白は揚げ薬、赤は玉。竹に縄を巻き、口に札"""
    m = Model('yasha/' + name, 4, seed=80 + aka, max_size=512)
    b = m.bone('tsutsu', None, (0, 0, 0))
    c = SHU if aka else SHIRO
    b.lathe([(6.4, 17), (6.9, 16.4), (6.4, 15.6), (6.0, 14.8), (6.0, 1.5), (6.6, .8), (6.6, -3)], wood(TAKE, tone=.50), segs=12, smooth=False, name='take')
    b.lathe([(5.0, 4), (5.0, 17), (6.4, 17)][::1], flat(KURO, .34), segs=12, smooth=False, name='ana')
    b.lathe([(.02, 4.6), (5.0, 4.6)], flat(c, .60), segs=12, smooth=False, name='kusuri')
    for y in (3.0, 7.6, 12.4):
        b.lathe([(6.1, y + 1.1), (6.75, y), (6.1, y - 1.1)], rope(c, pitch=.9, along='x', tone=.54), segs=12, smooth=False, name='nawa')
    b.plane((-2.6, 13.8, 6.95), (2.6, 13.8, 6.95), (-2.6, 5.4, 6.95), paper(WASHI, tone=.64), name='fuda')
    b.cbox((0, 9.6, 7.1), (2.4, 4.6, .2), flat(c if aka else KON, .5), name='fuda')
    for i in range(3):                                                         # 支えの杭
        a = TAU * i / 3 + .5
        b.tube([(7.0 * math.sin(a), 9.6, 7.0 * math.cos(a)), (10.6 * math.sin(a), -1.0, 10.6 * math.cos(a))], .8, wood((0x3A2410, 0x7A4E28, 0xC89860), tone=.5), segs=5, n=2, smooth=False, name='kui')
    m.locator('kuchi', 'tsutsu', (0, 17, 0))
    return m


def tourou():
    """昇り灯籠。人が乗れる大きさの、四角い紙の灯籠。上は竹の簀子、下に火皿"""
    m = Model('yasha/tourou', 3, seed=82, max_size=512)
    b = m.bone('waku', None, (0, 0, 0))
    k = lambda ax='x': wood((0x2E1A0C, 0x6E431E, 0xC08A50), axis=ax, tone=.48)
    for s in (1, -1):
        for t in (1, -1):
            b.cbox((s * 14.6, -10, t * 14.6), (1.8, 20, 1.8), k('y'), name='hashira')
        for y in (-1.0, -19.4):
            b.cbox((0, y, s * 14.6), (31, 1.8, 1.8), k('x'), name='waku')
            b.cbox((s * 14.6, y, 0), (1.8, 1.8, 31), k('z'), name='waku')
    for i in range(9):                                                         # 乗れる簀子
        b.cbox((0, -.2, -13 + i * 3.25), (28.4, .9, 2.5), wood(TAKE, axis='x', tone=.54, seed=i), name='su')
    p = m.bone('kami', None, (0, 0, 0))

    def hari(seed):
        def f(c):
            paper((0xC87818, 0xFFC860, 0xFFF8D0), tone=.62, seed=seed)(c)
            y = c.P[..., 1]
            q = c.P[..., 0] if abs(c.N.reshape(-1, 3).mean(0)[2]) > .5 else c.P[..., 2]
            c.tone += .28 * np.clip(1 - np.hypot(q / 13, (y + 15) / 13), 0, 1) - .10
            a = np.arctan2(q, y + 10)
            d = np.hypot(q, y + 10)
            i = seed % 4                                                       # 面ごとに小さな花火の切り絵
            t = np.abs(((a / TAU * (9 + i)) % 1) - .5) * 2 * np.pi * d / (9 + i)
            m_ = (d > 1.6) & (d < 6.8) & (t < .5) | (d < .9)
            c.fill((0x5A140A, 0xC8381A, 0xFF9050), m_, .5)
        return L(f)
    for i, (n, x) in enumerate((((0, 0, 1), (1, 0, 0)), ((1, 0, 0), (0, 0, -1)), ((0, 0, -1), (-1, 0, 0)), ((-1, 0, 0), (0, 0, 1)))):
        o, d = V(*n) * 14.4, V(*x) * 13.8
        p.surface(np.array([[tuple(o - d + V(0, y, 0)), tuple(o + V(0, y, 0)), tuple(o + d + V(0, y, 0))] for y in (-1.6, -10, -18.6)]), hari(i), two_sided=True, smooth=False, occlude=False, name='kami')
    b.lathe([(3.4, -17.2), (4.4, -18.2), (3.0, -20.4), (.02, -20.6)], steel(KURO, tone=.5), segs=10, smooth=False, name='hizara')
    for i in range(4):
        a = TAU * i / 4
        b.taper((13.4 * math.sin(a) - .9, -28, 13.4 * math.cos(a) - .9), (13.4 * math.sin(a) + .9, -20, 13.4 * math.cos(a) + .9), hair(SHU, tone=.52), top=(.6, .6), name='fusa')
    m.locator('hi', 'waku', (0, -15, 0))
    return m


def yatai(name, kind):
    """祭りの屋台。朱と白の縞の屋根、暖簾、吊り提灯。kind 0=面と風車 1=金魚と飴"""
    m = Model('yasha/' + name, 2, seed=84 + kind, max_size=512)
    b = m.bone('yatai', None, (0, 0, 0))
    k = lambda ax='x': wood((0x2E1A0C, 0x7A4A22, 0xC89258), axis=ax, tone=.48)
    A, C_ = (SHU, SHIRO) if kind == 0 else (KON, SHIRO)

    def shima(c):
        cloth(SHIRO, tone=.62, fold=.35)(c)
        q = np.floor((c.P[..., 0] + 40) / 8) % 2 == 0
        t = c.tone.copy()
        c.fill(A, q, None)
        c.tone[q] = t[q] - .12
    for s in (1, -1):
        b.cbox((s * 29, 24, -13), (2.4, 48, 2.4), k('y'), name='hashira')
        b.cbox((s * 29, 27, 13), (2.4, 54, 2.4), k('y'), name='hashira')
        for y in (14, 46):
            b.cbox((s * 29, y, 0), (1.8, 1.8, 28), k('z'), name='keta')
    b.cbox((0, 8, 12), (58, 14, 2), k('x'), name='maeita')
    b.cbox((0, 16, 4), (62, 2, 22), k('x'), name='dai')
    b.cbox((0, 28, -13.4), (56, 36, 1.2), k('y'), name='ushiro')
    b.surface(np.array([[(x, 57 - .0 * x, 20) for x in np.linspace(-34, 34, 9)], [(x, 61, 2) for x in np.linspace(-34, 34, 9)], [(x, 50, -18) for x in np.linspace(-34, 34, 9)]]), L(shima), two_sided=True, smooth=False, name='yane')
    g = [[(x, 57 - y - (1.6 if (i % 2) and y > 4 else 0), 20.4 + .3 * (i % 2)) for i, x in enumerate(np.linspace(-34, 34, 17))] for y in (0, 5, 9.5)]
    b.surface(np.array(g), L(shima), two_sided=True, smooth=False, name='noren')
    for i in range(5):                                                         # 吊り提灯
        c = (-26 + i * 13, 42.5, 21)
        b.lathe([(1.4, 5.2), (2.0, 4.8), (3.6, 2.6), (3.9, 0), (3.6, -2.6), (2.0, -4.8), (1.4, -5.2)], paper((0xB8481A, 0xFFA83C, 0xFFF4B8), tone=.62, seed=i), center=c, segs=8, smooth=False, name='chouchin')
        for y in (5.4, -5.4):
            b.lathe([(1.7, .5), (1.7, -.5)], lacquer(KURO, tone=.4), center=(c[0], c[1] + y, c[2]), segs=8, smooth=False, name='chouchin')
    r = np.random.RandomState(5 + kind)
    if kind == 0:
        for j in range(3):                                                     # 面を三段
            for i in range(6):
                o = (-23 + i * 9.2, 23 + j * 8.2, -11.8)
                b.lathe([(3.2, 0), (2.2, 1.2), (.02, 1.8)], flat((SHIRO, SHU, KIN, (0x2A4A2A, 0x5A9A5A, 0xB8E8A8), MOMO)[(i * 2 + j) % 5], .58), center=o, axis='z', segs=8, smooth=False, name='men')
                for s in (1, -1):
                    b.cbox((o[0] + s * 1.1, o[1] + .5, o[2] + 1.5), (.7, .7, .5), flat(KURO, .3), name='men')
                    if (i + j) % 2:
                        b.taper((o[0] + s * 2.0 - .7, o[1] + 2.2, o[2] - .2), (o[0] + s * 2.0 + .7, o[1] + 4.6, o[2] + .8), flat(SHIRO if (i + j) % 3 else SHU, .55), top=(.2, .6), name='men')
        for i in range(7):                                                     # 風車
            x = -24 + i * 8
            b.tube([(x, 17, 8), (x, 27, 9)], .3, wood(TAKE, tone=.5), segs=4, n=2, smooth=False, name='kaza')
            for q in range(4):
                b.taper((x - .2, 27, 9.4), (x + 2.6, 30, 9.9), paper((SHU, KIN, AO, MOMO)[(i + q) % 4], tone=.6), top=(.3, 1), rot=(0, 0, 90 * q + 15 * i), pivot=(x, 27, 9.6), name='kaza')
    else:
        b.cbox((-14, 18.6, 5), (28, 3.6, 14), lacquer(AO, tone=.44), name='tarai')
        b.plane((-26.6, 20.6, -1), (-1.4, 20.6, -1), (-26.6, 20.6, 11), flat((0x0E3A5A, 0x3E9AC8, 0xC8F4FF), .60), name='mizu')
        for i in range(9):
            x, z = -25 + r.rand() * 22, 0 + r.rand() * 10
            b.taper((x, 20.7, z), (x + 2.4, 21.4, z + 1.1), flat(SHU if i % 3 else SHIRO, .6), top=(.4, .5), rot=(0, r.rand() * 360, 0), pivot=(x + 1.2, 21, z + .5), name='kingyo')
        for i in range(8):                                                     # 林檎飴
            x, z = 4 + (i % 4) * 6.4, 1 + (i // 4) * 6.5
            b.tube([(x, 17, z), (x, 21.4, z)], .3, wood(TAKE, tone=.6), segs=4, n=2, smooth=False, name='ame')
            b.lathe([(.02, 2.2), (1.7, 1.4), (2.1, 0), (1.5, -1.5), (.02, -2.0)], lacquer(SHU, tone=.56, at=.3), center=(x, 23, z), segs=8, smooth=False, name='ame')
    m.locator('hi', 'yatai', (0, 42, 21))
    return m


def nobori():
    """幟。竹竿に、縦長の染め布。上に小さな提灯"""
    m = Model('yasha/nobori', 2, seed=88, max_size=512)
    b = m.bone('sao', None, (0, 0, 0))
    b.tube([(0, 0, 0), (0, 92, 0)], 1.1, wood(TAKE, tone=.5), segs=6, n=2, smooth=False, name='sao')
    b.tube([(0, 88, 0), (18, 88, 0)], .7, wood(TAKE, axis='x', tone=.5), segs=5, n=2, smooth=False, name='sao')
    b.lathe([(.02, 97), (1.8, 95), (1.4, 92), (1.0, 91)], lacquer(SHU, tone=.5), segs=8, smooth=False, name='kashira')

    def some(c):
        cloth(SHU, tone=.50, fold=.5)(c)
        y = c.P[..., 1]
        x = c.P[..., 0] - 9
        m_ = ((y > 78) | (y < 26))
        c.fill(KON, m_, None)
        c.tone[m_] = .44
        for q, cy in enumerate((66, 50, 34)):                                  # 白い花火を三つ
            d, a = np.hypot(x, y - cy), np.arctan2(x, y - cy)
            t = np.abs(((a / TAU * 12) % 1) - .5) * 2 * np.pi * d / 12
            k = (d < 7) & (d > 1.4) & (t < .55) | (d < 1.0)
            c.fill(SHIRO, k, .62)
    n = m.bone('nuno', 'sao', (1, 87, 0))
    n.surface(np.array([[(x, y, .8 * math.sin(y * .12 + x * .1)) for x in np.linspace(1.4, 17, 4)] for y in np.linspace(87, 18, 9)]), L(some), two_sided=True, smooth=False, occlude=False, name='nuno')
    return m


IRO_ = [0, 0x120A08, .35, 0x7A3A18, .7, 0xE8A848, 1, 0xFFF8E0]
none = lambda: []
KATA = {
    'tako': tako, 'nezumi': nezumi, 'ryuusei': ryuusei, 'itomaki': itomaki, 'tourou': tourou, 'nobori': nobori,
    'tsutsu_shiro': lambda: tsutsu('tsutsu_shiro', 0), 'tsutsu_aka': lambda: tsutsu('tsutsu_aka', 1),
    'yatai_a': lambda: yatai('yatai_a', 0), 'yatai_b': lambda: yatai('yatai_b', 1),
    'shakudama': lambda: tama('shakudama', 9.6, SHU, 91, True), 'yonshakudama': lambda: tama('yonshakudama', 21, KON, 92, True, True),
    **{'tama_' + k: (lambda k=k, i=i: tama('tama_' + k, 5.2, v_(k), 93 + i)) for i, k in enumerate(IRO)},
}


def v_(k):
    return IRO[k]


BEASTS = {k: (f, none, None, IRO_) for k, f in KATA.items()}
if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.main(sys.argv[1:])
