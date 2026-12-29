"""瞳術・口寄せ・封印・忍法・体術の、二巡目の道具と生き物の模型。

    python3 tools/nk/content/fx_teiban2.py [名前…] [--view 出力先] [--quick]
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk.content import fx_beasts as B
from nk.content.fx_beasts import Moves
from nk.fxkit import base, by, loft, planes, shade_at
from nk.model import Model, V
from nk.paint import (cloth, dirt, gold, hem, lacquer, layer, paper, rope, stitch, wagara, wood)

IRO = [0, 0x120E0C, .5, 0x9A8468, 1, 0xFFF8E4]


def norm3(v):
    return v / np.linalg.norm(v)


# ================================================================ 枕返し: 箱枕
URUSI = (0x0E0A0C, 0x241A1E, 0x5A444C)
KIN = (0x5A3A0C, 0xC08A28, 0xFFE59A)
BENI = (0x3E0A10, 0x9A2024, 0xE86A50)
KUKURI = (0x3A1030, 0x8A3466, 0xE08AAE)
AI = (0x0E1830, 0x2A4676, 0x7EA8CC)


@layer
def makie(c, seed=0):
    """漆の面に金の蒔絵: 満ちた月、群雲、寄せる波、降るような梨子地"""
    x, y = c.P[..., 0], c.P[..., 1]
    n = c.n3(2.2, seed + 3, 1)
    c.fill(KIN, n > .83, .34)
    d = np.hypot(x + 5.6, y - 5.4)
    c.fill(KIN, d < 1.75, np.clip(.86 - .10 * d, 0, 1))
    c.fill(URUSI, (d < 1.75) & (np.hypot(x + 4.7, y - 5.9) < .95), .42)
    for i, (y0, a, p) in enumerate(((2.9, .55, 0), (2.2, .5, 1.3), (1.5, .45, 2.6))):
        h = y0 + a * np.abs(np.sin(x * .55 + p)) + .15 * np.sin(x * 1.7 + p)
        c.fill(KIN, np.abs(y - h) < .20, .74 - .10 * i)
        k = (y < h - .2) & (y > h - .95) & (((x * 1.4 + y * 1.9 + p) % 1.0) < .26)
        c.fill(KIN, k, .50)
    for x0, y0, w in ((1.6, 6.0, 3.4), (5.4, 4.6, 2.8), (-1.6, 4.6, 2.0)):
        q = np.abs(y - y0 - .22 * np.sin((x - x0) * 1.9)) < .24 * np.clip(1 - ((x - x0) / w) ** 2, 0, 1)
        c.fill(KIN, q, .66)


def hakomakura():
    """漆の箱枕。底は舟形で、上に括り枕と枕紙。両端に房。原点は底の真ん中、長さ 26px(x)、奥行き 11px、高さ 14px"""
    m = Model('jutsu/hakomakura', density=5, seed=101, max_size=1024)
    r = m.bone('root', None, (0, 0, 0))
    ur = lacquer(URUSI, .46, 3)
    xs = np.linspace(-1, 1, 11)
    soko = lambda u: 1.35 * u * u
    # 前と後ろの板
    for s in (-1, 1):
        g = []
        for t in np.linspace(1, 0, 5):
            w = 12.6 - 1.7 * t
            g.append([(u * w * -s, soko(u) * (1 - t) + 7.9 * t, s * (5.3 - .7 * t)) for u in xs])
        r.surface(g, ur + makie(seed=4 + s), name='ita')
    # 左右の板、底、天板
    for s in (-1, 1):
        r.surface([[(s * (12.6 - 1.7 * t), 1.35 * (1 - t) + 7.9 * t, z * (5.3 - .7 * t) * -s) for z in (-1, 0, 1)] for t in (1, .5, 0)], ur + makie(seed=9), name='yoko')
    r.surface([[(u * 12.6, soko(u), z * 5.3) for u in xs] for z in (-1, 1)], ur, two_sided=True, name='soko')
    r.surface([[(u * 10.9, 7.9, z * 4.6) for u in xs] for z in (1, -1)], ur, two_sided=True, name='ten')
    # 縁の金具と朱の玉縁
    for s in (-1, 1):
        r.tube([(-10.9, 7.9, s * 4.6), (0, 7.95, s * 4.65), (10.9, 7.9, s * 4.6)], .42, base(.55, BENI), segs=6, n=8, name='huti')
        r.tube([(s * 10.9, 7.9, -4.6), (s * 10.9, 7.9, 4.6)], .42, base(.55, BENI), segs=6, n=2, name='huti')
        r.tube([(u * 12.6, soko(u) + .15, s * 5.32) for u in np.linspace(-1, 1, 7)], .34, gold(), segs=5, n=16, name='wakugane')
        for q in (-1, 1):
            a, b = V(q * 12.5, 1.5, s * 5.2), V(q * 10.95, 7.7, s * 4.62)
            r.tube([a, b], .40, gold(), segs=5, n=2, name='kado')
            r.box((q * 11.0 - 1.0, 6.0, s * 5.0 - .3), (q * 11.0 + 1.0, 7.9, s * 5.0 + .3), gold(), name='kanagu')
    # 括り枕: そば殻のつまった筒。両端を絞る
    k = m.bone('kukuri', 'root', (0, 8.2, 0))
    nuno = cloth(KUKURI, fold=.5, weave=.6, tone=.50, seed=5) + wagara('asanoha', KUKURI, .74)
    prof = [(.55, -11.4), (1.7, -11.0), (2.9, -10.0), (3.55, -8.0), (3.75, -4.0), (3.55, 0), (3.75, 4.0), (3.55, 8.0), (2.9, 10.0), (1.7, 11.0), (.55, 11.4)]
    k.lathe(prof[::-1], nuno + stitch(KIN), center=(0, 10.9, 0), segs=14, axis='x', name='kukuri')
    # 枕紙: 真ん中を覆う白い紙。端が少しめくれる
    for i, (x0, x1, rr) in enumerate(((-6.0, 6.0, 3.95),)):
        an = np.radians(np.linspace(-98, 98, 11))
        k.surface([[(x, 10.9 + math.cos(t) * rr, math.sin(t) * (rr + (.5 if abs(t) > 1.6 else 0))) for x in np.linspace(x0, x1, 7)] for t in an], paper((0x8C7C64, 0xE2D8C0, 0xFFFDF4), tone=.66, seed=6), two_sided=True, name='kami')
    for x in (-7.2, 7.2):
        k.torus((x, 10.9, 0), 3.85, .34, rope(BENI, .9, .55), segs=16, axis='x', name='himo')
        k.tube([(x, 14.6, 0), (x - .9, 15.6, .4), (x + .1, 15.0, .9)], .30, rope(BENI, .8, .6), segs=5, n=6, name='musubi')
        k.tube([(x, 14.6, 0), (x + .9, 15.7, -.4), (x - .1, 15.0, -.9)], .30, rope(BENI, .8, .6), segs=5, n=6, name='musubi')
    # 房
    for s, nm in ((1, 'r'), (-1, 'l')):
        P = [V(s * 11.5, 10.9, 0), V(s * 13.2, 10.2, 0), V(s * 14.2, 7.6, 0), V(s * 14.5, 4.6, 0)]
        ch = m.chain('fusa_' + nm, 'kukuri', P, dyn='tail')
        ch[0].tube([P[0], P[0] + V(s * 1.0, .3, 0), P[1]], .34, rope(BENI, .8, .6), segs=6, n=4, name='o')
        ch[1].tube([P[1], P[2]], [.36, .8], rope(BENI, .8, .6), segs=7, n=3, name='tama')
        ch[1].torus(tuple(P[2] + V(0, .5, 0)), .75, .30, gold(), segs=9, axis='y', name='wa')
        for i in range(9):
            a = math.tau * i / 9
            o = V(math.cos(a) * .62, 0, math.sin(a) * .62)
            ch[2].tube([P[2] + o * .7, (P[2] + P[3]) / 2 + o * 1.25, P[3] + o * 1.5 + V(0, .5 * (i % 2), 0)], [.24, .22, .12], cloth(BENI, tone=.50 + .05 * (i % 3), seed=i), segs=4, n=3, name='ito')
    m.locator('ue', 'kukuri', (0, 14.8, 0))
    return m


# ================================================================ 枕返し: いたずら小僧
HADA = (0x5A2A20, 0xC4745A, 0xFFC8A4)
HADA_KURAI = (0x3E1A18, 0x8E4438, 0xD08068)
KAMI = (0x0C0A10, 0x26222E, 0x5E5870)
SHIROME = (0xA89A7C, 0xF2EAD2, 0xFFFFF6)


@layer
def warabe(c, seed=0):
    """子どもの妖の肌: 赤らんだ頬と鼻、関節の照り、うっすら浮いた斑"""
    c.base(HADA, .56)
    c.tone += .16 * c.WN[..., 1] - .05 * np.abs(c.WN[..., 0]) + .10 * (c.n3(.35, seed, 2) - .5)
    c.fill(HADA_KURAI, c.n3(.62, seed + 4, 1) > .80, .62)


def komakura():
    """枕返しの小僧。上半身だけが枕の陰からのぞく。原点は腰の下、顔は -Z、立った高さ 21px。頭が大きい"""
    m = Model('jutsu/makurakozou', density=5, seed=107, max_size=1024)
    k = m.bone('karada', None, (0, 0, 0))
    kimono = cloth(AI, fold=.7, weave=.5, tone=.46, seed=11)
    # 胴: つんつるてんの藍の着物、継ぎ当て、縄の帯
    k.lathe([(1.5, 9.0), (2.9, 8.3), (3.3, 6.6), (3.1, 4.6), (3.0, 3.4), (3.7, 1.6), (4.2, -1.2)], kimono, segs=12, name='dou')
    k.torus((0, 3.8, 0), 3.15, .55, rope((0x5A4420, 0xB08E50, 0xE8D090), .9, .5), segs=14, axis='y', name='obi')
    k.tube([(.9, 3.8, -3.2), (1.7, 2.4, -3.9), (1.3, .6, -4.1)], [.42, .40, .25], rope((0x5A4420, 0xB08E50, 0xE8D090), .9, .5), segs=5, n=4, name='obi')
    k.surface([[(x, y, -math.sqrt(max(.1, 3.42 ** 2 - x * x)) - .05) for x in (-.2, -1.2, -2.3)] for y in (7.4, 6.2, 5.0)], cloth(BENI, tone=.52, seed=13) + stitch((0x8A7A60, 0xE8DCC0, 0xFFFFF0)), two_sided=True, name='tugi')
    # 襟
    for s in (-1, 1):
        k.tube([(s * 1.9, 9.2, .9), (s * 2.0, 8.6, -1.6), (-s * .5, 5.6, -3.5)], [.55, .62, .45], cloth((0x6A5A44, 0xC8B896, 0xF4ECD4), tone=.58, seed=15), segs=6, n=6, squash=.6, name='eri')
    kb = m.bone('kubi', 'karada', (0, 9.0, -.2))
    kb.tube([(0, 8.4, -.1), (0, 11.2, -.4)], [1.15, 1.1], warabe(2), segs=8, n=2, name='kubi')
    a = m.bone('atama', 'kubi', (0, 11.0, -.5))
    kao = warabe(5) + shade_at((1.9, 15.6, -4.6), 2.0, -.20) + shade_at((0, 12.6, -4.6), 1.6, -.08) + shade_at((2.8, 13.6, -4.0), 1.5, .10)
    # 頭: 大きなおでこ、すぼまる顎
    loft(a, [(-5.0, 14.2, 1.7, 1.6, 1.5, .1), (-4.4, 14.6, 3.4, 3.2, 2.9, .08), (-3.0, 15.0, 4.6, 4.6, 3.8, .05), (-.8, 15.4, 5.2, 5.4, 4.2, .03), (1.6, 15.6, 5.0, 5.2, 3.9, 0), (3.6, 15.6, 3.8, 3.9, 3.0, 0), (4.9, 15.4, 1.8, 1.9, 1.6, 0)], kao, segs=16, density=6, name='kao')
    # 前髪のひと房と、うしろの盆の窪
    for i, (x, l) in enumerate(((-1.5, 3.0), (-.5, 4.0), (.5, 3.8), (1.4, 2.9))):
        a.petal((x * .7, 20.7, -1.2), (x * 1.25, 20.4 - l * .55, -4.0 - .25 * l), 1.5, base(.42 + .05 * (i % 2), KAMI), normal=(0, .6, -1), curl=-.7, cup=.3, n=5, shape=[(0, .9), (.4, 1), (.8, .55), (1, .06)], name='kami')
    for i in range(7):
        t = math.tau * i / 7
        a.petal((math.cos(t) * .5, 20.4, math.sin(t) * .5), (math.cos(t) * 1.7, 22.3 + .4 * (i % 2), math.sin(t) * 1.6), 1.1, base(.46, KAMI), normal=(math.cos(t), .2, math.sin(t)), curl=.5, n=3, shape=[(0, .8), (.5, 1), (1, .08)], name='kami')
    a.torus((0, 20.6, 0), .75, .28, base(.6, BENI), segs=9, axis='y', name='motoi')
    # 鼻は団子、口は耳まで裂けた笑い
    a.lathe([(.05, .75), (.62, .55), (.88, 0), (.70, -.5), (.1, -.75)], warabe(8) + by(lambda x, y, z: .12), center=(0, 14.5, -5.3), segs=9, name='hana')
    g = []
    for t, dy, dz in ((0, .62, .05), (.5, .1, .10), (1, -.95, .26)):
        g.append([(x * 3.2, 13.05 + .95 * x * x + (dy if abs(x) < .98 else 0) * max(0, 1 - x * x) ** .5, -5.32 + .62 * x * x + dz) for x in np.linspace(1, -1, 9)])
    a.surface(g, base(.18, (0x2A0A0C, 0x6A1A1C, 0xB04038)), two_sided=True, name='kuti')
    for x in (-1.5, -.55, .5, 1.6):
        a.petal((x, 13.72 + .12 * x * x, -5.42 + .07 * x * x), (x, 12.92 + .12 * x * x, -5.44 + .07 * x * x), .72 if x != .5 else .5, base(.72, SHIROME), normal=(x * .1, 0, -1), n=2, shape=[(0, 1), (1, .7)], name='ha')
    # あかんべの舌
    s = m.bone('sita', 'atama', (0, 12.9, -4.7))
    s.surface([[(x * w, y - .12 * (1 - abs(x)), z) for x in (-1, -.5, 0, .5, 1)] for w, y, z in ((1.0, 12.9, -4.8), (1.15, 12.75, -5.75), (1.2, 11.7, -6.2), (1.0, 10.6, -6.2), (.35, 9.95, -6.0))], base(.58, (0x6A1420, 0xD84858, 0xFF9C98)), two_sided=True, name='sita')
    # 目玉・まぶた・眉・耳
    sr = m.bone('side_r', 'atama', (0, 14, 0))
    sr.lathe([(.05, .52), (.85, .42), (1.32, .12), (1.42, -.2)], base(.74, SHIROME), center=(2.05, 16.0, -4.55), segs=12, axis='z', name='me')
    hi = m.bone('hitomi_r', 'side_r', (2.05, 16.0, -5.0))
    hi.lathe([(.05, .10), (.60, .05), (.72, -.10)], base(.55, (0x5A2E08, 0xC07A18, 0xFFD868)), center=(2.0, 15.95, -5.08), segs=10, axis='z', name='hitomi')
    hi.lathe([(.05, .10), (.34, .05), (.38, -.06)], base(.05, KAMI), center=(1.98, 15.95, -5.20), segs=8, axis='z', name='kuro')
    hi.lathe([(.03, .04), (.14, .02)], base(.95, SHIROME), center=(2.22, 16.22, -5.33), segs=6, axis='z', name='hikari')
    mb = m.bone('mabuta_r', 'side_r', (2.05, 16.9, -4.3))
    mb.surface([[(2.05 + 1.62 * math.sin(p) , 16.0 + 1.62 * math.cos(p) * math.cos(q) , -4.35 - 1.30 * math.sin(q)) for p in np.linspace(-1.45, 1.45, 7)] for q in (0, .45, .9)], warabe(17) + by(lambda x, y, z: -.06), two_sided=True, name='mabuta')
    sr.petal((.8, 17.9, -4.9), (3.9, 18.9, -3.6), 1.05, base(.34, KAMI), normal=(.2, .4, -1), curl=-.3, n=4, shape=[(0, .5), (.35, 1), (1, .1)], name='mayu')
    e = m.bone('mimi_r', 'side_r', (4.9, 15.2, -.4))
    e.petal((4.6, 15.0, -.5), (8.2, 17.4, .8), 3.3, warabe(20), normal=(.2, 0, -1), cup=-.7, curl=.35, n=4, shape=[(0, .7), (.35, 1), (.75, .55), (1, .05)], name='mimi')
    e.petal((4.9, 15.1, -.85), (7.2, 16.7, 0), 1.7, base(.42, HADA_KURAI), normal=(.2, 0, -1), cup=-.3, n=3, shape=[(0, .7), (.35, 1), (1, .05)], name='mimi')
    # 腕: 肩・肘・手首。手は大きく、指は四本
    u = m.bone('ude_r', 'karada', (2.7, 7.9, 0))
    u.tube([(2.2, 8.0, 0), (4.0, 7.6, -.5), (5.0, 6.6, -1.0)], [1.45, 1.75, 2.25], kimono + hem(BENI), segs=9, n=4, cap=False, two_sided=True, name='sode')
    u.tube([(2.8, 7.8, -.1), (4.4, 6.6, -1.0), (5.6, 5.4, -1.8)], [.85, .82, .70], warabe(24), segs=7, n=4, name='ude')
    f = m.bone('mae_r', 'ude_r', (5.6, 5.4, -1.8))
    f.tube([(5.6, 5.4, -1.8), (5.7, 5.6, -4.0), (5.5, 6.2, -6.0)], [.72, .82, .58], warabe(26), segs=7, n=4, name='mae')
    t = m.bone('te_r', 'mae_r', (5.5, 6.2, -6.0))
    t.tube([(5.5, 6.2, -5.8), (5.4, 6.6, -7.2), (5.3, 6.7, -8.8)], [.66, 1.35, 1.10], warabe(28), segs=9, n=4, squash=.55, name='tehira')
    for i, (dx, l) in enumerate(((-1.15, 2.4), (-.40, 2.9), (.40, 2.8), (1.10, 2.2))):
        p = V(5.3 + dx * .8, 6.75, -8.6)
        t.tube([p, p + V(dx * .35, .30, -l * .55), p + V(dx * .45, -.55, -l)], [.44, .42, .26], warabe(30 + i), segs=6, n=4, name='yubi')
        t.petal(p + V(dx * .45, -.45, -l * .93), p + V(dx * .5, -1.05, -l * 1.10), .42, base(.62, SHIROME), normal=(0, 1, -.6), n=2, shape=[(0, 1), (1, .15)], name='tume')
    t.tube([(4.5, 6.4, -7.0), (3.6, 6.3, -7.9), (3.5, 5.9, -8.9)], [.46, .42, .26], warabe(35), segs=6, n=4, name='yubi')
    m.mirror()
    return m


def kozou_ugoki():
    """0=しゃがんで隠れている。のぞく(0〜6)、見上げてにやり(〜13)、枕の縁をつかむ(14)、返す(19)、笑い転げる(〜40)、もう一度返す(42)、あかんべ(50〜)、引っこむ(62〜68)"""
    c = Moves('makurakozou/kaesu', 70, 'once', (0, 3))
    Z = (0, 0, 0)
    c.k(0, karada_pos=(0, -17, 0), karada=(0, 0, 0), kubi=(10, 0, 0), atama=(6, 0, 0), sita_scl=(.6, .15, .3), hitomi_r_pos=Z, hitomi_l_pos=Z, mabuta_r_scl=(1, .7, 1), mabuta_l_scl=(1, .7, 1), ude_r=(-30, 0, 0), ude_l=(-30, 0, 0), mae_r=(40, 0, 0), mae_l=(40, 0, 0), te_r=Z, te_l=Z, mimi_r=Z, mimi_l=Z)
    c.k(4, karada_pos=(0, -4, 0), atama=(-6, 0, 0), mimi_r=(0, 20, 10), mimi_l=(0, -20, -10), ease='out_quad')
    c.k(6, karada_pos=(0, -5.4, 0), atama=(0, 0, 0), ease='inout_sine')
    # 上に乗った人を見上げて、きょろり
    c.k(9, atama=(24, 0, 10), hitomi_r_pos=(0, .5, 0), hitomi_l_pos=(0, .5, 0), mabuta_r_scl=(1, .35, 1), mabuta_l_scl=(1, .35, 1), ease='out_quad')
    c.k(12, atama=(20, 0, -10), mabuta_r_scl=(1, .8, 1), mabuta_l_scl=(1, .8, 1), ease='inout_sine')
    # つかむ
    c.k(14.5, karada_pos=(0, -6.5, 0), karada=(-14, 0, 0), atama=(6, 0, 0), ude_r=(26, 0, 0), ude_l=(26, 0, 0), mae_r=(6, 0, 0), mae_l=(6, 0, 0), te_r=(-24, 0, 0), te_l=(-24, 0, 0), hitomi_r_pos=Z, hitomi_l_pos=Z, ease='inout_sine')
    # 返す: ばんざい
    c.k(17, karada_pos=(0, -8.0, 0), karada=(-20, 0, 0), ude_r=(16, 0, 0), ude_l=(16, 0, 0), ease='in_quad')
    c.k(19.5, karada_pos=(0, 1.5, 0), karada=(14, 0, 0), atama=(26, 0, 0), ude_r=(128, 0, 24), ude_l=(128, 0, -24), mae_r=(18, 0, 0), mae_l=(18, 0, 0), te_r=(30, 0, 0), te_l=(30, 0, 0), sita_scl=(1, .5, .7), ease='out_cubic')
    c.k(23, karada_pos=(0, -1.0, 0), atama=(34, 0, 0), ude_r=(118, 0, 30), ude_l=(118, 0, -30), hitomi_r_pos=(0, .5, 0), hitomi_l_pos=(0, .5, 0), ease='inout_sine')
    # 腹をかかえて笑う
    for i, t in enumerate((27, 30, 33, 36)):
        q = 1 if i % 2 else -1
        c.k(t, karada_pos=(0, -3.0 + 1.0 * (i % 2), 0), karada=(-10, 6 * q, 5 * q), atama=(10 + 8 * (i % 2), 0, 8 * q), ude_r=(20, -34, 0), ude_l=(20, 34, 0), mae_r=(30, -50, 0), mae_l=(30, 50, 0), te_r=Z, te_l=Z, hitomi_r_pos=Z, hitomi_l_pos=Z, mabuta_r_scl=(1, 1.35, 1), mabuta_l_scl=(1, 1.35, 1), ease='inout_sine')
    # 二度目
    c.k(39.5, karada_pos=(0, -7.0, 0), karada=(-18, 0, 0), atama=(8, 0, 0), ude_r=(22, 0, 0), ude_l=(22, 0, 0), mae_r=(6, 0, 0), mae_l=(6, 0, 0), te_r=(-24, 0, 0), te_l=(-24, 0, 0), mabuta_r_scl=(1, .8, 1), mabuta_l_scl=(1, .8, 1), ease='inout_sine')
    c.k(42.5, karada_pos=(0, 1.0, 0), karada=(12, 0, 0), atama=(20, 0, 0), ude_r=(126, 0, 24), ude_l=(126, 0, -24), ease='out_cubic')
    # あかんべ: 右手で下まぶたを引く
    c.k(50, karada_pos=(0, -1.5, 0), karada=(-4, 10, 0), atama=(2, 10, 10), ude_r=(74, -30, 0), ude_l=(-8, 0, -10), mae_r=(98, -10, 0), mae_l=(24, 0, 0), te_r=(20, 0, 0), te_l=Z, sita_scl=(1, 1, 1), hitomi_r_pos=(0, .35, 0), hitomi_l_pos=(0, .35, 0), mabuta_r_scl=(1, .3, 1), mabuta_l_scl=(1, 1.4, 1), ease='out_back')
    c.k(54, atama=(4, 12, 16), sita_scl=(1.05, 1.15, 1), ease='inout_sine')
    c.k(58, atama=(2, 8, 8), sita_scl=(1, .95, 1), ease='inout_sine')
    c.k(61, karada_pos=(0, .5, 0), atama=(8, 0, 0), sita_scl=(.6, .15, .3), ude_r=(10, 0, 0), mae_r=(30, 0, 0), mabuta_r_scl=(1, .7, 1), mabuta_l_scl=(1, .7, 1), ease='inout_sine')
    c.k(67, karada_pos=(0, -19, 0), kubi=(16, 0, 0), ease='in_quad')
    c.k(70, karada_pos=(0, -19, 0))
    return [c]


BEASTS = {
    'hakomakura': (hakomakura, lambda: [], None, IRO),
    'makurakozou': (komakura, kozou_ugoki, None, IRO),
}
if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.main(sys.argv[1:])
