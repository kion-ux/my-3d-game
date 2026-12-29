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
from nk.content.clips_gama import ohgama_clips
from nk.mathx import to_euler
from nk.content.fx_beasts import Moves
from nk.fxkit import Form, base, by, loft, planes, scale3, shade_at, strokes
from nk.model import Model, V
from nk.paint import fbm
from nk.paint import (cloth, dirt, gold, hem, lacquer, layer, paper, rope, steel, stitch, stone, wagara, wood)

IRO = [0, 0x120E0C, .5, 0x9A8468, 1, 0xFFF8E4]


def norm3(v):
    return v / np.linalg.norm(v)


# ================================================================ 枕返し: 箱枕
URUSI = (0x0E0A0C, 0x241A1E, 0x5A444C)
KIN = (0x5A3A0C, 0xC08A28, 0xFFE59A)
BENI = (0x3E0A10, 0x9A2024, 0xE86A50)
IRO_SUMI = (0x050408, 0x17131C, 0x4A444E)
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


# ================================================================ 逆さ井戸
ISI = (0x23262A, 0x6E7270, 0xBDBCAE)
ISI_KURAI = (0x0A0C10, 0x24282C, 0x565A5A)
KOKE = (0x0E1609, 0x36481E, 0x7C8C46)
KI = (0x2A1C12, 0x6E5236, 0xB89A6E)
WARA = (0x5A4824, 0xB2935A, 0xEBD8A0)


@layer
def kokemusu(c, seed=0, ue=1.0):
    """苔むす: 上を向いた面と、石の継ぎ目の窪みに"""
    n = c.n3(.30, seed, 3)
    m = np.clip(c.WN[..., 1] * .34 * ue + (n - .5) * 1.7, 0, 1)
    c.fill(KOKE, m > .36, np.clip(.24 + .9 * m + .18 * (c.n3(1.6, seed + 5, 2) - .5), .1, .95))


def isigumi(b, a0, a1, r0, r1, y0, y1, seed):
    """井戸の石ひとつ。輪の a0..a1、内 r0 外 r1、下 y0 上 y1。角の丸い座布団のような形"""
    R = np.random.default_rng(seed)
    ym, h, rm, w = (y0 + y1) / 2, (y1 - y0) / 2, (r0 + r1) / 2, (r1 - r0) / 2
    dan = [(-1, -.62), (-.62, -1), (.62, -1), (1, -.62), (1, .62), (.62, 1), (-.62, 1), (-1, .62), (-1, -.62)]   # (半径, 高さ)
    yu = [R.uniform(-.10, .10) for _ in dan]
    yu[-1] = yu[0]
    g = []
    for t, k in ((0, .60), (.10, .92), (.36, 1.02), (.64, 1.0), (.90, .92), (1, .60)):
        a = a0 + (a1 - a0) * (.012 + .976 * t)
        g.append([((rm + w * x * k * (1 + q)) * math.cos(a), ym + h * y * k * (1 + q * .6), (rm + w * x * k * (1 + q)) * math.sin(a)) for (x, y), q in zip(dan[::-1], yu)])
    b.surface(g, stone(ISI, tone=.50 + R.uniform(-.09, .09), seed=seed, crack=.5) + kokemusu(seed), two_sided=False, name='isi')


def sakasaido():
    """井戸。口が上の、ふつうの向きで作る（描く時に天地を返す）。原点は口の真ん中、口の外 r=22px、深さ 26px。二倍に描く"""
    m = Model('jutsu/sakasaido', density=3.2, seed=131, max_size=2048)
    m.bone('root', None, (0, 0, 0))
    n = 11
    for d in range(5):
        b = m.bone('dan%d' % d, 'root', (0, -5.2 * d - 2.6, 0))
        nn = n + (d % 2)
        for i in range(nn):
            a0 = math.tau * (i + .5 * (d % 2) + .13 * math.sin(i * 2.1 + d)) / nn
            a1 = math.tau * (i + 1 + .5 * (d % 2) + .13 * math.sin((i + 1) * 2.1 + d) * (i + 1 < nn or 1)) / nn
            if i == nn - 1:
                a1 = math.tau * (1 + (.5 * (d % 2) + .13 * math.sin(d)) / nn)
            o = 1.1 * math.sin(i * 3.7 + d * 1.9)
            isigumi(b, a0, a1, 16.2, 21.8 + .5 * o, -5.2 * (d + 1) + .15, -5.2 * d - .10 + .35 * math.sin(i * 5 + d) * (d == 0), 200 + d * 20 + i)
        # 目地
        y0, y1 = -5.2 * (d + 1) - .2, -5.2 * d - .7
        b.surface([[(16.75 * math.cos(a), y, 16.75 * math.sin(a)) for a in np.linspace(0, math.tau, 23)] for y in (y0, y1)], stone(ISI_KURAI, tone=.34, seed=4 + d), two_sided=True, name='meji')
        b.surface([[(21.0 * math.cos(a), y, 21.0 * math.sin(a)) for a in np.linspace(0, math.tau, 23)] for y in (y1, y0)], stone(ISI_KURAI, tone=.34, seed=9 + d), two_sided=True, name='meji')
    b = m['dan0']
    for i in range(20):   # 石の間の苔と羊歯
        a = math.tau * i / 20 + .3 * math.sin(i * 7)
        r = 21.6 if i % 3 else 16.6
        p = V(r * math.cos(a), -.8 - 3.0 * (i % 2), r * math.sin(a))
        so = V(math.cos(a), 0, math.sin(a)) * (1 if i % 3 else -1)
        for k in range(3):
            s0 = V(-math.sin(a), 0, math.cos(a)) * (k - 1) * .9
            b.petal(p + s0 * .5, p + so * (1.5 + .5 * (k == 1)) + s0 * 1.5 + V(0, -2.0 - 1.4 * (k == 1), 0), 1.25, base(.50 + .08 * (k == 1), KOKE), normal=tuple(so + V(0, .6, 0)), curl=-.8, n=4, shape=[(0, .5), (.35, 1), (.75, .62), (1, .05)], name='sida')
    # 井桁: 組んだ四本の角材
    g = m.bone('igeta', 'root', (0, 1, 0))
    ke = lambda ax, sd: wood(KI, axis=ax, tone=.50, seed=sd, grain=1.2) + kokemusu(60 + sd, .7) + dirt((0x1A120C, 0x3A2A1C, 0x5A4430), height=1.2, amount=.5, seed=sd)
    for q in (-1, 1):
        g.box((-27, .1, q * 19.2 - 2.1), (27, 4.1, q * 19.2 + 2.1), ke('x', 3 + q), name='keta')
        g.box((q * 19.2 - 2.1, 1.7, -27), (q * 19.2 + 2.1, 5.7, 27), ke('z', 8 + q), name='keta')
        for z in (-1, 1):   # かすがい
            g.tube([(q * 19.2 - 3.0, 4.0, z * 22.4), (q * 19.2 - 3.0, 6.1, z * 22.4), (q * 19.2 + 3.0, 6.1, z * 22.4), (q * 19.2 + 3.0, 4.0, z * 22.4)], .38, steel((0x1A1210, 0x5A3A2A, 0x9A7458), tone=.42), segs=5, n=6, name='kasugai')
    # 柱と梁、滑車
    h = m.bone('hasira', 'root', (0, 4, 0))
    for q in (-1, 1):
        h.box((q * 24.6 - 1.7, -1.0, -1.7), (q * 24.6 + 1.7, 29.0, 1.7), ke('y', 14 + q), name='hasira')
        h.tube([(q * 24.6, 18.5, 0), (q * 17.0, 26.4, 0)], .95, ke('y', 18 + q), segs=6, n=2, name='hoozue')
        h.torus((q * 24.6, 4.4, 0), 2.7, .55, rope(WARA, .8, .55), segs=12, axis='y', name='nawa')
        h.torus((q * 24.6, 5.4, 0), 2.7, .55, rope(WARA, .8, .5), segs=12, axis='y', name='nawa')
    h.box((-28.5, 26.0, -1.9), (28.5, 29.6, 1.9), ke('x', 22), name='hari')
    h.tube([(0, 26.2, 0), (0, 23.6, 0)], .7, steel((0x1A1210, 0x5A3A2A, 0x9A7458), tone=.42), segs=6, n=2, name='turi')
    for q in (-1, 1):
        h.box((-.9, 17.6, q * 1.7 - .28), (.9, 24.2, q * 1.7 + .28), ke('y', 25 + q), name='wakuita')
    k = m.bone('kassha', 'hasira', (0, 19.6, 0))
    k.lathe([(.2, 1.15), (4.7, 1.15), (4.7, .72), (3.7, 0), (4.7, -.72), (4.7, -1.15), (.2, -1.15)], wood(KI, axis='z', tone=.56, seed=31), center=(0, 19.6, 0), segs=18, axis='z', name='kuruma')
    for i in range(5):
        a = math.tau * i / 5
        for z in (-1.2, 1.2):
            k.tube([(math.cos(a) * 1.2, 19.6 + math.sin(a) * 1.2, z), (math.cos(a) * 3.5, 19.6 + math.sin(a) * 3.5, z)], .34, base(.22, KI), segs=4, n=2, name='ya')
    k.tube([(0, 19.6, -2.3), (0, 19.6, 2.3)], .62, steel((0x1A1210, 0x5A3A2A, 0x9A7458), tone=.5), segs=7, n=2, name='jiku')
    # 注連縄と紙垂。この井戸の「下」へ垂れる
    w = m.bone('sime', 'root', (0, -3, 0))
    w.torus((0, -2.7, 0), 23.0, 1.05, rope(WARA, .55, .60), segs=40, ring=7, axis='y', name='sime')
    for i in range(6):
        a = math.tau * (i + .5) / 6
        o, u, y = V(24.2 * math.cos(a), 0, 24.2 * math.sin(a)), V(-math.sin(a), 0, math.cos(a)), -3.4
        for j in range(4):
            x = (j % 2) * 1.5 - .75
            w.surface([[tuple(o + u * (x + q * 1.0) + V(0, y - 2.1 * t, 0) + V(math.cos(a), 0, math.sin(a)) * (.25 * j)) for q in (-1, 1)] for t in (0, 1)], paper((0x8C8878, 0xE6E2D2, 0xFFFFF6), tone=.70, seed=40 + j), two_sided=True, name='side')
            y -= 1.85
    m.locator('kuti', 'root', (0, 0, 0))
    m.locator('kassha', 'hasira', (0, 19.6, 0))
    return m


def ido_ugoki():
    """aku: 闇の奥から石の段が一つずつ回りながら降りてきて組み上がり、井桁がはまり、柱が伸びる(14)"""
    c = Moves('sakasaido/aku', 16, 'once', (0, 0))
    t0 = {'dan4': 0, 'dan3': 1.5, 'dan2': 3, 'dan1': 4.5, 'dan0': 6, 'sime': 7.5, 'igeta': 8, 'hasira': 9.5}
    for i, (b, t) in enumerate(t0.items()):
        q = 1 if i % 2 else -1
        y = 8.0 if b == 'hasira' else -9.0
        for u, s, p, r in ((0, .02, y, 110 * q), (t + .01, .02, y, 110 * q), (t + 3.4, 1.05, .9, -5 * q), (t + 4.8, .99, -.3, 1.5 * q), (t + 6.0, 1, 0, 0)):
            c.k(min(u, 16), **{b + '_scl': (s, s, s), b + '_pos': (0, p, 0), b: (0, r, 0)}, ease='out_quad' if s > .5 else 'linear')
    c.k(9.5, kassha=(0, 0, 0))
    c.k(16, kassha=(0, 0, 460), ease='out_quad')
    return [c]


def turube():
    """釣瓶の桶。縄を結ぶ所が原点で、桶は下へ。口の r=4.4px"""
    m = Model('jutsu/turube', density=5, seed=137, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    r.lathe([(4.5, -5.6), (4.3, -8.4), (3.75, -12.4), (3.3, -12.4), (.1, -12.2)], wood(KI, axis='y', tone=.54, seed=3, grain=1.5) + stripe_(12), segs=16, name='oke')
    r.lathe([(.1, -11.2), (3.2, -11.2), (3.9, -5.6), (4.5, -5.6)], wood((0x140E0A, 0x3A2A1C, 0x6E5438), axis='y', tone=.40, seed=5), segs=16, name='naka')
    for y, q in ((-7.0, 4.46), (-11.0, 3.98)):
        r.torus((0, y, 0), q, .34, rope((0x3A3012, 0x8A7434, 0xCDB868), .7, .5), segs=18, axis='y', name='taga')
    r.box((-5.0, -3.2, -.6), (5.0, -2.1, .6), wood(KI, axis='x', tone=.50, seed=7), name='te')
    for q in (-1, 1):
        r.box((q * 4.35 - .5, -7.4, -.9), (q * 4.35 + .5, -1.6, .9), wood(KI, axis='y', tone=.46, seed=9 + q), name='mimi')
    for i in range(3):
        r.torus((0, -2.1 + .45 * i - .5, 0), 1.0, .42, rope(WARA, .8, .55), segs=9, axis='x' if i % 2 else 'z', name='musubi')
    r.tube([(0, -2.0, 0), (0, .4, 0)], .55, rope(WARA, .8, .55), segs=7, n=2, name='nawa')
    return m


@layer
def stripe_(c, n=12):
    """桶の側板の継ぎ目"""
    a = np.arctan2(c.P[..., 0], c.P[..., 2]) / math.tau * n
    f = np.abs(a - np.round(a))
    c.tone -= .22 * (f < .05)


# ================================================================ 縛鎖陣: 鎖の輪と、先の分銅
TETU = (0x0C0C10, 0x3A3C42, 0x9A9C9E)
SABI = (0x2A120A, 0x7A3A1C, 0xC87A40)


@layer
def sabita(c, seed=0, ryou=.62):
    """黒鉄に浮いた錆と、擦れて光る角"""
    n = c.n3(.55, seed, 3)
    c.fill(SABI, n > ryou, np.clip(.30 + 1.3 * (n - ryou), .1, .9))
    c.tone += .10 * c.WN[..., 1] + .08 * (c.n3(2.4, seed + 3, 1) - .5)


def _tetu(seed, ryou=.62):
    return steel(TETU, tone=.46, scratch=.8, seed=seed) + sabita(seed, ryou)


def kusari_wa():
    """鎖の輪ひとつ。長さ 16px(z)、幅 10px(x)。原点は真ん中。二百は並べるので面を惜しむ"""
    m = Model('jutsu/kusari_wa', density=4, seed=151, max_size=256)
    r = m.bone('root', None, (0, 0, 0))
    P = []
    for i in range(13):
        a = math.tau * i / 12
        x, z = math.cos(a), math.sin(a)
        P.append((3.7 * (abs(x) ** .8) * (1 if x > 0 else -1), 0, 4.9 * z + (1.6 if z > .2 else -1.6 if z < -.2 else 0)))
    r.tube(P, [1.45, 1.40, 1.5, 1.45, 1.40, 1.5, 1.45], _tetu(3), segs=6, n=12, up=(0, 1, 0), cap=False, name='wa')
    return m


def kusari_kasira():
    """鎖の先。爪の四本ある分銅に、朱書きの札が巻いてある。根元の環が原点、先は -Z へ 22px"""
    m = Model('jutsu/kusari_kasira', density=4, seed=157, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    r.torus((0, 0, -1.5), 3.0, 1.15, _tetu(7), segs=14, axis='x', name='kan')
    r.lathe([(.05, 22.0), (.6, 21.8), (2.5, 15.4), (3.5, 13.0), (3.5, 7.0), (2.5, 4.8), (.8, 4.0)], _tetu(9, .68), center=(0, 0, 0), segs=8, axis='z', smooth=False, name='omori')
    for z in (-6.6, -13.6):
        r.torus((0, 0, z), 3.45, .52, _tetu(12, .5), segs=12, axis='z', name='taga')
    for i in range(4):
        a = math.tau * (i + .5) / 4
        o = V(math.cos(a), math.sin(a), 0)
        r.tube([tuple(o * 2.6 + V(0, 0, -14.4)), tuple(o * 6.4 + V(0, 0, -15.6)), tuple(o * 7.4 + V(0, 0, -11.4)), tuple(o * 6.2 + V(0, 0, -8.0))], [1.35, 1.10, .72, .10], _tetu(14 + i, .66), segs=6, name='tume')
    r.lathe([(3.66, 12.4), (3.62, 8.0)], paper((0x8A7A5A, 0xE2D2A8, 0xFFF8E0), tone=.62, seed=16) + akaji(), center=(0, 0, 0), segs=12, axis='z', name='huda')
    r.petal((3.4, 1.0, -9.0), (6.4, 2.6, -4.6), 3.2, paper((0x8A7A5A, 0xE2D2A8, 0xFFF8E0), tone=.62, seed=17) + akaji(), normal=(.3, 1, 0), curl=.8, n=4, shape=[(0, 1), (.5, 1), (1, .9)], name='huda')
    return m


@layer
def akaji(c):
    """札の朱書き"""
    a, z = np.arctan2(c.P[..., 0], c.P[..., 1]), c.P[..., 2]
    q = (np.abs(((a * 2.2) % 1.0) - .5) < .13) | ((np.abs(((z * .62) % 1.0) - .5) < .12) & (np.sin(a * 6.6) > -.2))
    c.fill((0x5A0C0A, 0xB4261C, 0xE86A48), q & (c.n3(3.0, 5, 1) > .22), .52)


# ================================================================ 鉄山: 背負う山
KUROGANE = (0x07080C, 0x363A46, 0xE4DAC4)
MATUBA = (0x05070A, 0x26332F, 0x748272)


@layer
def syun(c, seed=0, H=100.0, f=1.0):
    """斧で割ったような皴(しわ)。上から下へ引いた筆の跡、尾根の照り、岩棚の下の濃い墨"""
    y = np.clip(c.P[..., 1] / H, 0, 1)
    P = c.P * f
    u = c.n3(.10, seed, 2) - .5
    k = fbm(P * np.array([1, .16, 1]) + u[..., None] * 5, .30, c.seed_mat + seed + 3, 3)
    h = fbm(P * np.array([1, .28, 1]), .95, c.seed_mat + seed + 9, 2)
    c.tone += (k - .5) * 1.25 + (h - .5) * .35 + .16 * y + .02
    c.tone[(np.abs(k - .47) < .020 + .012 * h)] -= .34
    c.tone[(k > .63) & (h > .52)] += .20
    c.relief((k + .5 * h) * 2.2 / c.dens)
    c.edge = 1.7
    c.W = c.W + c.WN * 1.7 / f   # 反った面が自分の影で真っ黒にならないように


def iwamine(b, x, z, H, R, seed, lean=(0, 0), n=9, m=11, tone=.33, ff=1.0):
    """岩の峰ひとつ。段になった棚と、割れた稜線"""
    r = np.random.default_rng(seed)
    ph = r.uniform(0, 6.28, 3)
    a = np.linspace(0, math.tau, m + 1)
    g = []
    for j in range(n + 1):
        t = j / n
        y = -8 + (H + 8) * t ** .94
        k = (1 - t) ** .88 * (1 + .055 * ((j % 3) - 1)) + .018
        f = 1 + .20 * np.sin(3 * a + ph[0] + .5 * t) + .13 * np.sin(5 * a + ph[1] - t) + .07 * np.sin(2 * a + ph[2])
        q = r.uniform(-.085, .085, m + 1)
        q[-1] = q[0]
        yy = r.uniform(-.030, .030, m + 1) * H * (0 < j < n)
        yy[-1] = yy[0]
        c = np.array([x + lean[0] * t * t, z + lean[1] * t * t])
        g.append([(c[0] + math.cos(e) * R * k * (w + v), y + dy, c[1] + math.sin(e) * R * k * (w + v)) for e, w, v, dy in zip(a, f, q, yy)])
    b.surface(g, base(tone, KUROGANE) + syun(seed, H, ff), two_sided=False, smooth=False, name='mine')
    return g


def tetuzan():
    """墨絵の鉄の山。原点は麓の真ん中、-Z が前。主峰 104px、脇の峰は前ほど低い"""
    m = Model('jutsu/tetuzan', density=1.7, seed=149, max_size=2048)
    r = m.bone('root', None, (0, 0, 0))
    g = [iwamine(r, 0, 6, 104, 33, 3, (3, -9), n=12, m=13, tone=.33)]
    for x, z, H, R, sd, ln in ((-30, 8, 74, 23, 5, (-3, -4)), (29, 11, 66, 22, 7, (4, -3)), (-15, -12, 58, 18, 9, (-2, -5)), (17, -13, 47, 17, 12, (2, -5)), (-45, 2, 40, 16, 14, (-3, -2)), (45, 3, 34, 15, 17, (3, -2)), (0, -23, 27, 14, 19, (0, -4)), (-29, -17, 24, 12, 23, (-1, -3)), (32, -15, 20, 11, 27, (1, -3)), (8, 30, 60, 20, 31, (1, 4)), (-20, 28, 42, 17, 33, (-2, 4))):
        g.append(iwamine(r, x, z, H, R, sd, ln))
    # 岩棚の松
    q = np.random.default_rng(8)
    n = 0
    for i, k in enumerate(g):
        for _ in range(5 if i < 5 else 2):
            j, e = int(q.integers(3, len(k) - 2)), int(q.integers(0, len(k[0]) - 1))
            p = V(*k[j][e])
            o = V(p[0] - k[-1][0][0], 0, p[2] - k[-1][0][2])
            o = o / (np.linalg.norm(o) + 1e-6)
            if o[2] > .35:
                continue
            s = V(-o[2], 0, o[0])
            L = q.uniform(7.5, 11.5)
            path = [p - o * 1.2, p + o * L * .35 + V(0, L * .25, 0), p + o * L * .62 + s * .8 + V(0, L * .72, 0), p + o * L * .95 + V(0, L * 1.05, 0)]
            r.tube([tuple(v) for v in path], [1.1, .8, .55, .25], base(.18, KUROGANE), segs=5, occlude=False, name='miki')
            for f, w in ((.50, 1.0), (.78, .82), (1.0, .60)):
                c = p + o * L * f * .95 + V(0, L * f * 1.05, 0)
                for h in range(5):
                    t = math.tau * h / 5 + n
                    v = o * math.cos(t) + s * math.sin(t)
                    r.petal(tuple(c), tuple(c + v * 4.6 * w + V(0, -.8, 0)), 3.6 * w, base(.34 + .16 * (h % 2), MATUBA), normal=(0, 1, 0), curl=-.5, n=3, shape=[(0, .3), (.4, 1), (.8, .7), (1, .1)], occlude=False, name='matu')
                n += 1
    m.locator('mine', 'root', (3, 100, -3))
    return m


def tetuzan_ko():
    """波になって走る、墨の山ひとつ。原点は麓。高さ 34px。-Z へ少しのめる"""
    m = Model('jutsu/tetuzan_ko', density=2.6, seed=151, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    for x, z, H, R, sd, ln in ((0, 2, 34, 9.5, 3, (.5, -6)), (-8, 0, 21, 6.8, 5, (-2, -4)), (8, 1, 17, 6.2, 8, (2, -3)), (1, -7, 11, 5.5, 11, (0, -3))):
        iwamine(r, x, z, H, R, sd, ln, n=6, m=8, tone=.36, ff=2.5)
    return m


def tubute():
    """重みで浮く石くれ。原点は芯、差し渡し 7px"""
    m = Model('jutsu/tubute', density=5, seed=157, max_size=128)
    r = m.bone('root', None, (0, 0, 0))
    q = np.random.default_rng(4)
    a = np.linspace(0, math.tau, 8)
    g = []
    for j in range(6):
        t = math.pi * (j / 5 - .5)
        k = q.uniform(.78, 1.16, 8)
        k[-1] = k[0]
        if j in (0, 5):
            k[:] = 1
        g.append([(3.6 * math.cos(t) * math.cos(e) * w + .02 * math.cos(e), 2.9 * math.sin(t) * (w if j not in (0, 5) else 1), 3.1 * math.cos(t) * math.sin(e) * w + .02 * math.sin(e)) for e, w in zip(a, k)])
    r.surface(g, stone((0x1A1512, 0x5E5348, 0xBCAE98), tone=.50, seed=3), two_sided=False, smooth=False, occlude=False, name='isi')
    return m


@layer
def iro_sima(c):
    """地層の縞。上ほど明るい土"""
    y = c.P[..., 1]
    c.tone += .012 * (y - 8) + .10 * (np.sin(y * .9 + 1.5 * np.sin(c.P[..., 0] * .4)) > .5)


# ================================================================ 天墜: めくれ上がる地の板
def iwaita():
    """割れて起き上がる地面の板。根もとが原点、+Y へ起きる。色は足もとの土の階段で塗るので灰だけ。幅 22px、高さ 26px、厚み 6px"""
    m = Model('jutsu/iwaita', density=3.2, seed=163, max_size=256)
    r = m.bone('root', None, (0, 0, 0))
    q = np.random.default_rng(6)
    xs = np.linspace(-1, 1, 7)
    ue = [26 + 0, 21, 25.5, 19, 23.5, 16, 19.5]
    f, b = [], []
    for j in range(5):
        t = j / 4
        rf, rb = [], []
        for i, x in enumerate(xs):
            y = -6 + (ue[i] + 6) * t
            w = 11 * x * (1 - .10 * t + .05 * math.sin(3 * t + i))
            rf.append((w, y, -3.0 + 1.1 * t + q.uniform(-.5, .5)))
            rb.append((w, y, 3.2 - 1.6 * t + q.uniform(-.5, .5)))
        f.append(rf)
        b.append(rb)
    tuti = stone(tone=.46, seed=2, crack=1.2) + iro_sima()
    r.surface([row[::-1] for row in f], tuti, two_sided=False, smooth=False, occlude=False, name='omote')
    r.surface(b, tuti, two_sided=False, smooth=False, occlude=False, name='ura')
    r.surface([f[-1][::-1], b[-1][::-1]], base(.78), two_sided=True, smooth=False, occlude=False, name='waremei')
    for i in (0, -1):
        r.surface([[row[i], bow[i]] for row, bow in zip(f, b)], base(.40), two_sided=True, smooth=False, occlude=False, name='waki')
    return m


# ================================================================ 青行灯: 行灯と、語り終えると来るもの
AOGAMI = (0x0C2046, 0x3E7CC4, 0xD8F4FF)
KURONURI = (0x07070B, 0x1A1A22, 0x5A5A6A)
GOFUN = (0x56587A, 0xCFCCDC, 0xFFFFFF)
KUROKAMI = (0x030307, 0x12121C, 0x5A6486)
OHAGURO = (0x020204, 0x0C0A12, 0x6A6480)
SIRO = (0x6A6E88, 0xC8CCDA, 0xFFFFFF)
KINDEI = (0x5A3206, 0xD89A20, 0xFFF2A0)
KUTIBENI = (0x2A0410, 0x9A1428, 0xE8505A)
TUNO = (0x2A2018, 0x9A8464, 0xF4E8CC)


@layer
def aoe(c):
    """行灯の青い紙: 柳としだれ、痩せた月、紙の継ぎ目"""
    x, y = c.P[..., 0] + c.P[..., 2], c.P[..., 1]
    c.base(AOGAMI, .60)
    c.tone += .22 * np.exp(-((y - 7.6) / 3.0) ** 2) + .10 * (c.n3(.9, 5, 2) - .5) - .06 * (np.abs((y % 4.2) - 2.1) > 2.0)
    for k in range(5):
        x0 = -2.6 + 1.05 * k
        w = x0 + .35 * np.sin(y * .55 + k) - (13.4 - y) * .05
        c.fill(AOGAMI, (np.abs(x - w) < .13) & (y > 5.0 + 1.1 * (k * 7 % 4)), .12)
        for j in range(6):
            yy = 12.4 - 1.15 * j - .3 * (k % 2)
            if yy > 5.0 + 1.1 * (k * 7 % 4):
                c.fill(AOGAMI, np.hypot((x - w - .32 * (1 if (j + k) % 2 else -1)) / .30, (y - yy) / .55) < 1, .16)
    c.fill(AOGAMI, (np.hypot(x - 1.9, y - 10.6) < 1.25) & (np.hypot(x - 1.45, y - 10.9) > 1.08), .98)


def andon():
    """行灯の骨: 黒漆の角の枠、足、提げ手、油皿と灯心。高さ 17px"""
    m = Model('jutsu/andon', density=5, seed=171, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    ur = lacquer(KURONURI, .44, 3)
    r.box((-4.4, .5, -4.4), (4.4, 1.5, 4.4), ur, name='dai')
    for sx in (-1, 1):
        for sz in (-1, 1):
            r.box((sx * 3.6 - .42, 0, sz * 3.6 - .42), (sx * 3.6 + .42, 14.3, sz * 3.6 + .42), ur, name='hasira')
            r.box((sx * 3.9 - .7, 0, sz * 3.9 - .7), (sx * 3.9 + .7, .8, sz * 3.9 + .7), ur, name='asi')
    for y in (2.3, 13.5):
        for q in (-1, 1):
            r.box((-3.4, y - .32, q * 3.6 - .32), (3.4, y + .32, q * 3.6 + .32), ur, name='san')
            r.box((q * 3.6 - .32, y - .32, -3.4), (q * 3.6 + .32, y + .32, 3.4), ur, name='san')
    for q in (-1, 1):
        r.box((-.16, 2.6, q * 3.62 - .16), (.16, 13.2, q * 3.62 + .16), ur, name='kumiko')
        r.box((q * 3.62 - .16, 2.6, -.16), (q * 3.62 + .16, 13.2, .16), ur, name='kumiko')
    r.tube([(-3.6, 14.0, 0), (-3.5, 16.0, 0), (-1.6, 17.2, 0), (1.6, 17.2, 0), (3.5, 16.0, 0), (3.6, 14.0, 0)], .36, ur, segs=6, n=12, name='te')
    r.lathe([(.1, 4.4), (1.5, 4.5), (1.9, 5.3), (1.7, 5.3), (1.3, 4.8), (.1, 4.8)], steel((0x2A1A10, 0x8A5A30, 0xE0B070), tone=.5), segs=12, name='sara')
    r.tube([(0, 1.4, 0), (0, 4.5, 0)], .34, ur, segs=6, n=2, name='jiku')
    r.tube([(.2, 4.9, 0), (.9, 5.4, .2), (1.2, 6.1, .2)], [.16, .16, .13], base(.80, GOFUN), segs=5, n=3, name='sin')
    m.locator('hi', 'root', (1.2, 6.4, .2))
    return m


def andon_kami():
    """行灯の紙。四方。内から照らされる"""
    m = Model('jutsu/andon_kami', density=6, seed=173, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    for sx, sz, dx, dz in ((0, -1, 1, 0), (0, 1, -1, 0), (1, 0, 0, 1), (-1, 0, 0, -1)):
        r.surface([[(sx * 3.45 - dx * 3.3 * q, y, sz * 3.45 - dz * 3.3 * q) for q in (-1, 0, 1)] for y in (13.4, 7.9, 2.4)], aoe(), two_sided=True, occlude=False, name='kami')
    return m


def kage_onna():
    """灯が一つ消えるたびに増える影。長い髪の、顔の無い立ち姿。高さ 29px"""
    m = Model('jutsu/kage_onna', density=2.4, seed=177, max_size=256)
    r = m.bone('root', None, (0, 0, 0))
    g = []
    for y, w, z in ((22.5, 1.6, 0), (20.5, 4.4, 0), (16, 4.9, .3), (10, 4.4, .4), (4, 5.2, .6), (0, 6.6, 1.2)):
        g.append([(w * math.cos(a) * (1 + .05 * math.sin(5 * a)), y, z + w * .72 * math.sin(a) * (1 + .05 * math.sin(5 * a))) for a in np.linspace(0, math.tau, 13)])
    r.surface(g[::-1], base(.30, KUROKAMI) + strokes(6, .10), two_sided=False, occlude=False, name='kimono')
    a = m.bone('atama', 'root', (0, 21, 0))
    k = [(29.2, .3, 0), (28.6, 2.0, .1), (26.6, 3.0, .2), (24, 3.05, .3), (20.5, 3.7, .5), (15, 4.2, 1.0), (8, 3.6, 1.6), (2.5, 2.4, 2.0)]
    a.surface([[(w * math.cos(t) * (1 + .07 * math.sin(9 * t + y)), y, z + w * .86 * math.sin(t)) for t in np.linspace(0, math.tau, 17)] for y, w, z in k[::-1]], base(.22, KUROKAMI) + strokes(9, .16), two_sided=False, occlude=False, name='kami')
    a.petal((-.3, 27.6, -2.7), (-.8, 20.4, -4.0), 2.6, base(.55, GOFUN), normal=(0, 0, -1), n=4, shape=[(0, .2), (.3, .8), (.7, .7), (1, .1)], occlude=False, name='kao')
    for q in (-1, 1):
        r.tube([(q * 4.0, 19.8, -.6), (q * 4.8, 15.5, -2.4), (q * 3.2, 12.6, -5.2)], [1.3, 1.6, 2.4], base(.28, KUROKAMI), segs=7, n=4, cap=False, two_sided=True, occlude=False, name='sode')
        r.petal((q * 3.2, 12.8, -5.0), (q * 2.8, 9.6, -6.6), 1.3, base(.60, GOFUN), normal=(0, .5, -1), n=3, occlude=False, name='te')
    return m


# 鬼女の顔。横 t(-1..1)、縦 y(px 0=顎 30=生え際)
_KY = [0, 2, 4.5, 7.5, 11, 14.5, 18, 22, 26, 30, 33]
_KW = [2.0, 4.3, 6.4, 8.3, 9.7, 10.5, 10.9, 10.8, 10.2, 8.8, 6.6]
_KD = [9.0, 10.0, 10.2, 10.5, 10.5, 10.1, 9.5, 10.0, 9.9, 8.6, 6.4]


def kijo_men(t, y):
    """能面のように静かで、骨の張った顔の面"""
    w, d = np.interp(y, _KY, _KW), np.interp(y, _KY, _KD)
    a = t * math.radians(86)
    x, z = w * math.sin(a), -d * max(0.0, math.cos(a)) ** .80
    G = lambda x0, y0, sx, sy: math.exp(-((abs(x) - x0) / sx) ** 2 - ((y - y0) / sy) ** 2)
    k = 0.0
    hana = np.interp(y, [9.6, 10.4, 11.6, 14, 18, 20.5], [0, 2.4, 2.9, 2.0, 1.0, 0])
    k += hana * math.exp(-(x / np.interp(y, [10, 12, 18], [1.55, 1.15, 1.0])) ** 2)      # 鼻すじ
    k += 1.0 * G(1.75, 11.2, .75, .8)                                                      # 小鼻
    k -= 1.75 * G(4.4, 16.6, 2.2, 1.7)                                                     # 眼窩
    k += .95 * G(4.6, 20.0, 2.6, 1.2) * (1 + .5 * (x / 6) ** 2)                            # 眉の骨
    k -= .55 * G(0, 20.2, .9, 1.5)                                                         # 眉間の皺
    k += .85 * G(6.6, 13.2, 1.9, 1.7)                                                      # 頬骨
    k -= 1.05 * G(6.2, 8.4, 1.9, 2.6)                                                      # こけた頬
    k += .75 * G(0, 7.9, 2.7, .75) + .70 * G(0, 5.9, 2.3, .75) - .55 * G(0, 6.9, 3.0, .35) # 唇
    k += .55 * G(0, 2.2, 2.0, 1.5)                                                         # 顎先
    n = np.array([math.sin(a) * .7, 0, -max(.15, math.cos(a))])
    return tuple(np.array([x, y, z]) + n / np.linalg.norm(n) * k)


@layer
def kesyou(c, sita=False):
    """胡粉の肌: 眼のまわりの墨と朱、置き眉、こめかみの青い筋、紅"""
    x, y = c.P[..., 0], c.P[..., 1]
    ax = np.abs(x)
    c.base(GOFUN, .70)
    c.tone += .05 * (c.n3(.5, 3, 3) - .5) - .16 * np.exp(-((ax - 6.2) / 2.2) ** 2 - ((y - 8.6) / 3.0) ** 2) - .10 * (y > 28)
    d = np.hypot((ax - 4.4) / 3.3, (y - 16.5 - .12 * (ax - 4.4)) / 1.75)
    c.fill(KUTIBENI, (d < 1.25) & (d > .8) & (ax > 4.8), np.clip(.55 - .5 * (d - .8), .1, .9))
    c.fill(KUROKAMI, d < .95, np.clip(.45 - .4 * (1 - d), .05, .5))
    m = np.hypot((ax - 4.6) / 2.1, (y - 23.6 - .22 * (ax - 4.6)) / 1.05)                   # 置き眉
    q = np.clip((1.15 - m) * 2.2, 0, 1)
    c.fill(KUROKAMI, q > c.n3(2.4, 9, 1) * .9 + .12, .28)
    for k, (x0, y0) in enumerate(((8.4, 25.5), (9.2, 21.6), (7.6, 28.0))):                 # 青筋
        w = x0 + .9 * np.sin((y - y0) * .9 + k) + .22 * (y - y0)
        c.fill((0x3A4A7E, 0x8A9AC8, 0xC8D0EE), (np.abs(ax - w) < .16) & (np.abs(y - y0) < 2.4), .52)
    c.fill(KUROKAMI, (np.abs(ax - .55 - .10 * (y - 20)) < .15) & (np.abs(y - 20.3) < 1.5), .55)
    k = np.hypot(x / (2.6 if not sita else 2.2), (y - (7.75 if not sita else 6.0)) / .95)
    c.fill(KUTIBENI, k < 1, np.clip(.62 - .25 * k, .1, .9))
    c.fill(KUTIBENI, (np.abs(y - 6.9 - .035 * x * x) < .22) & (ax < 7.6) & (ax > 2.2), .30)  # 耳まで裂けた口の筋
    c.edge = .6
    c.W = c.W + c.WN * .8


def _kao_side(b, y0, y1, n, mat, name):
    """口の筋(反り上がる)を境に、上あごと下あごに分ける"""
    ts = np.linspace(-1, 1, 35)
    g = []
    for v in np.linspace(0, 1, n):
        row = []
        for t in ts:
            x = np.interp(6.9, _KY, _KW) * math.sin(t * math.radians(86))
            sakai = 6.9 + .035 * min(64, x * x)
            lo, hi = (y0, sakai) if y0 < 6 else (sakai, y1)
            row.append(kijo_men(t, lo + (hi - lo) * v))
        g.append(row)
    b.surface(g, mat, two_sided=False, name=name)


@layer
def sodeiro(c):
    """白い袖。奥ほど青い闇に沈む"""
    c.tone += .022 * (c.P[..., 1] - 6) + .05 * (c.n3(.35, 7, 3) - .5)
    c.fill((0x0C1430, 0x26386E, 0x5A78B8), c.P[..., 1] < -1.5 + 4 * (c.n3(.5, 12, 2) - .5), .42)
    c.W = c.W + c.WN * 1.6


def _yubi(m, te, s, i, root, dirs, L, r0):
    """節のある長い指。根もと・中の二つの骨と、反った爪"""
    p = V(*root)
    a = m.bone('yubi%d_%s' % (i, s), te, tuple(p))
    q = p + dirs[0] * L * .46
    a.tube([tuple(p), tuple(p + dirs[0] * L * .23), tuple(q)], [r0, r0 * .78, r0 * .88], base(.66, GOFUN) + by(lambda x, y, z: 0), segs=7, n=4, name='yubi')
    b = m.bone('saki%d_%s' % (i, s), 'yubi%d_%s' % (i, s), tuple(q))
    e = q + dirs[1] * L * .40
    b.tube([tuple(q), tuple(q + dirs[1] * L * .18), tuple(e)], [r0 * .88, r0 * .62, r0 * .40], base(.68, GOFUN), segs=7, n=4, name='yubi')
    n = np.cross(dirs[1], V(1, 0, 0))
    b.petal(tuple(e - dirs[1] * .5 + n * .2), tuple(e + dirs[1] * L * .34), r0 * 1.05, lacquer(KURONURI, .5, 3), normal=tuple(n), curl=-.35, cup=-.5, n=4, shape=[(0, .9), (.4, 1), (.8, .5), (1, .06)], name='tume')


def kijo():
    """語り終えると来るもの。大きな顔と両の手だけが闇から出る。原点は攫われる者の足もと、顔は +Z 側の後ろから -Z を向く。二倍に描く"""
    m = Model('jutsu/kijo', density=3.4, seed=181, max_size=2048)
    m.bone('root', None, (0, 0, 0))
    m.bone('kubi', 'root', (0, 12, 14))
    # 顔は原点に作って、あとで置く
    A = m.bone('kao', 'kubi', (0, 14, 16))
    O = V(0, 13, 20)
    keep = []

    class Oku:
        """顔の部品を O だけずらして貼る"""
        def __init__(self, bone):
            self.b = bone

        def surface(self, g, mat, **k):
            self.b.surface([[tuple(V(*p) + O) for p in r] for r in g], sura(mat), **k)

    def sura(mat):
        @layer
        def f(c):
            c.P = c.P - np.array(O)
        return f() + mat
    a = Oku(A)
    _kao_side(a, 6.9, 33, 26, kesyou(), 'ue')
    J = m.bone('ago', 'kao', tuple(V(0, 11.0, -1.0) + O))
    _kao_side(Oku(J), 0, 6.9, 9, kesyou(True), 'sita')
    # 口の中: 奥の闇、上下のお歯黒、舌
    P = lambda x, y, z: tuple(V(x, y, z) + O)
    A.surface([[P(8.2 * x, 7.4 + 1.9 * x * x + 5.0 * v * (1 - x * x), -9.6 * math.sqrt(max(.02, 1 - .86 * x * x)) + 6.5 * v) for x in np.linspace(1, -1, 11)] for v in (0, .5, 1)], base(.20, KUTIBENI), two_sided=True, name='uwaago')
    J.surface([[P(8.0 * x, 6.4 + 1.9 * x * x - 4.0 * v * (1 - x * x), -9.4 * math.sqrt(max(.02, 1 - .86 * x * x)) + 6.5 * v) for x in np.linspace(1, -1, 11)] for v in (0, .5, 1)], base(.16, KUTIBENI), two_sided=True, name='sitaago')
    A.surface([[P(8.6 * x, y, -3.0 + 2.0 * x * x) for x in np.linspace(1, -1, 7)] for y in (13, 6, -3)], base(.04, KUTIBENI), two_sided=True, name='oku')
    for i in range(12):
        x = -6.0 + 12.0 * i / 11
        z = -9.7 * math.sqrt(max(.05, 1 - .0135 * x * x))
        w = 1.15 - .035 * abs(x)
        kiba = i in (3, 8)
        A.petal(P(x, 7.5 + .035 * x * x, z), P(x * .97, (3.9 if kiba else 5.8) + .035 * x * x, z + .35), w, lacquer(OHAGURO, .5, 3), normal=(x * .08, 0, -1), cup=.35, n=3, shape=[(0, 1), (.6, .92), (1, .12 if kiba else .70)], name='ha')
        J.petal(P(x * .96, 6.3 + .035 * x * x, z + .3), P(x * .94, (9.2 if kiba else 7.8) + .035 * x * x, z + .7), w * .92, lacquer(OHAGURO, .46, 3), normal=(x * .08, 0, -1), cup=.35, n=3, shape=[(0, 1), (.6, .92), (1, .12 if kiba else .70)], name='ha')
    # 目: 金泥の白目に小さな瞳、まぶたは骨
    for q, s in ((1, 'r'), (-1, 'l')):
        e = m.bone('me_' + s, 'kao', P(q * 4.4, 16.5, -6.4))
        e.lathe([(.05, 2.2), (1.05, 1.95), (1.75, 1.35), (2.2, .45), (2.25, -.4)], base(.66, KINDEI) + by(lambda x, y, z: 0), center=P(q * 4.4, 16.5, -6.2), segs=16, axis='z', name='me')
        h = m.bone('hitomi_' + s, 'me_' + s, P(q * 4.4, 16.5, -6.4))
        h.lathe([(.05, .12), (.52, .08), (.62, -.12)], base(.03, OHAGURO), center=P(q * 4.3, 16.5, -8.42), segs=10, axis='z', name='kuro')
        h.lathe([(.03, .04), (.17, .02)], base(.97, SIRO), center=P(q * 4.3 + .26, 16.86, -8.56), segs=6, axis='z', name='hikari')
        for nm, sg in (('uwa', 1), ('sita', -1)):
            b = m.bone('%smabuta_%s' % (nm, s), 'kao', P(q * 4.4, 16.5, -6.2))
            b.surface([[P(q * 4.4 + 2.75 * math.sin(p), 16.5 + sg * (2.55 * math.cos(p) * math.cos(r)) + .12 * q * 2.75 * math.sin(p), -6.2 - 2.62 * math.sin(r) * (.55 + .45 * math.cos(p))) for p in np.linspace(-1.5, 1.5, 9)][::-sg * 1] for r in (0, .5, 1.0, 1.32)], base(.60, GOFUN) + by(lambda x, y, z: 0), two_sided=True, name='mabuta')
            b.tube([P(q * 4.4 + 2.75 * math.sin(p), 16.5 + sg * (2.55 * math.cos(p) * math.cos(1.32)) + .12 * q * 2.75 * math.sin(p), -6.25 - 2.62 * math.sin(1.32) * (.55 + .45 * math.cos(p))) for p in np.linspace(-1.5, 1.5, 7)], .20 if sg > 0 else .12, base(.10, KUROKAMI), segs=5, n=9, name='matuge')
    # 角
    for q in (-1, 1):
        A.tube([P(q * 4.3, 28.4, -7.2), P(q * 5.2, 32.2, -8.4), P(q * 5.4, 36.4, -7.6), P(q * 4.4, 40.4, -5.2)], [1.75, 1.45, .95, .12], base(.52, TUNO) + scale3(1.4, 1.1, .10, 5), segs=9, n=11, name='tuno')
        A.torus(P(q * 4.2, 28.6, -7.0), 1.7, .5, base(.42, GOFUN), segs=11, ring=5, axis='y', name='tunone')
    # 髪: 真ん中で分けて、顔の両わきへ流れ落ちる頭の覆い
    kami = base(.30, KUROKAMI) + strokes(16, .20, 1.3)
    for q in (-1, 1):
        g = []
        for v in np.linspace(0, 1, 9):
            row = []
            for u in np.linspace(0, 1, 11):
                th = math.radians(4 + 176 * u)                        # 額の分け目 → 後ろ
                yy = np.interp(v, [0, .16, .34, .55, .78, 1], [36.6, 35.4, 31.4, 22, 9, -6])
                ww = np.interp(v, [0, .16, .34, .55, .78, 1], [.4, 8.8, 11.9, 12.7, 13.0, 13.6])
                fr = np.interp(v, [0, .16, .34, .55, .78, 1], [0, 0, 5, 36, 48, 52])   # 前を開ける角度
                an = math.radians(fr) + th * (1 - fr / 180)
                x, z = ww * math.sin(an), -ww * .92 * math.cos(an) + .7
                w2 = 1 + .035 * math.sin(an * 17 + v * 3)
                row.append(P(q * x * w2, yy, z * w2))
            g.append(row)
        A.surface(g if q > 0 else [r[::-1] for r in g], kami, two_sided=True, name='kami')
        for i in range(7):   # 額にかかる後れ毛
            t = i / 6
            A.petal(P(q * (.6 + 4.6 * t), 33.2 - 2.0 * t, -7.6 - .6 * (1 - t)), P(q * (4.2 + 6.4 * t), 21.0 - 7 * t + 2 * (i % 2), -9.8 + 3.4 * t), 1.25, base(.24 + .08 * (i % 2), KUROKAMI), normal=(q * .4, .1, -1), curl=-.25, n=6, shape=[(0, .6), (.3, 1), (.7, .6), (1, .05)], name='okure')
    # 両の手: 白い袖口から。右手が +X
    for q, s in ((1, 'r'), (-1, 'l')):
        w = V(q * 15, 13, 3)
        u = m.bone('ude_' + s, 'root', (q * 19, 6, 11))
        u.tube([(q * 22, -4, 15), (q * 19.4, 5, 11), (q * 15.6, 12, 4)], [2.6, 2.3, 1.7], base(.64, GOFUN), segs=9, n=7, name='ude')
        g = []
        for v, (cx, cy, cz, rr) in enumerate(((22.6, -6, 16, 4.2), (20.6, 1, 13, 5.4), (18.6, 6.6, 9.2, 7.2), (17.4, 9.4, 6.6, 8.6))):
            ax = V(-.55, .72, -.55)
            ax /= np.linalg.norm(ax)
            e1 = np.cross(ax, V(0, 0, 1))
            e1 /= np.linalg.norm(e1)
            e2 = np.cross(ax, e1)
            g.append([tuple(V(cx, cy, cz) * V(q, 1, 1) + (e1 * math.cos(b) * V(q, 1, 1) + e2 * math.sin(b) * V(q, 1, 1)) * rr * (1 + .08 * math.sin(6 * b + v)) * (1.35 if v > 1 and math.sin(b) < 0 else 1)) for b in np.linspace(0, math.tau, 15)])
        u.surface(g, base(.62, SIRO) + strokes(7, .12) + sodeiro(), two_sided=True, name='sode')
        u.tube([g[-1][k] for k in range(15)], .42, base(.55, (0x1A2A5A, 0x4A6AB8, 0xA8C4F0)), segs=5, n=28, name='sodeguti')
        t = m.bone('te_' + s, 'ude_' + s, tuple(w))
        t.tube([(q * 15.8, 11.6, 4.2), (q * 14.2, 14.4, 1.8), (q * 12.8, 17.2, .4)], [1.6, 2.5, 2.2], base(.66, GOFUN) + by(lambda x, y, z: 0), segs=10, n=6, squash=.62, name='tehira')
        d1, d2 = V(-q * .36, .92, -.16), V(-q * .72, .66, -.20)
        for i, (dz, L, dd) in enumerate(((-2.3, 8.0, -.10), (-.9, 9.6, -.03), (.6, 9.4, .04), (2.0, 8.0, .12))):
            a1, a2 = d1 + V(0, 0, dd * 2), d2 + V(0, 0, dd * 2)
            _yubi(m, 'te_' + s, s, i + 1, (q * (12.6 + .25 * abs(i - 1.5)), 17.2 - .3 * abs(i - 1.5), .4 + dz), (a1 / np.linalg.norm(a1), a2 / np.linalg.norm(a2)), L, 1.02)
        a1, a2 = V(-q * .62, .30, -.72), V(-q * .90, .34, -.30)
        _yubi(m, 'te_' + s, s, 0, (q * 14.4, 13.4, -.6), (a1 / np.linalg.norm(a1), a2 / np.linalg.norm(a2)), 7.6, 1.15)
    m.locator('kuti', 'kao', P(0, 6.9, -9.5))
    m.locator('hitai', 'kao', P(0, 33, -4))
    return m


def kijo_ugoki():
    """sarau: 額だけのぞく(10)、目をひらく(12)、せり上がる(19)、首をかしげて笑う(24)、口をひらく(28)、両手ごと覆って閉じる(31)、闇へ引きずり込む(48)"""
    c = Moves('kijo/sarau', 50, 'once', (0, 0))
    Z = (0, 0, 0)

    def te(kaku, hiraki, yubi, saki):
        """両手。kaku=腕の傾き(内へ) hiraki=手首 yubi/saki=指の曲がり"""
        o = {}
        for q, s in ((1, 'r'), (-1, 'l')):
            o['ude_' + s] = (kaku[0], 0, q * kaku[1])
            o['te_' + s] = (hiraki[0], 0, q * hiraki[1])
            for i in range(5):
                k = 1 + .10 * math.sin(i * 2.4)
                o['yubi%d_%s' % (i, s)] = (0, 0, q * yubi * k)
                o['saki%d_%s' % (i, s)] = (0, 0, q * saki * k)
        return o
    H = te((0, -34), (0, -14), -16, -22)          # ひらいて待つ
    M = lambda ue, sita: dict(uwamabuta_r=(ue, 0, 0), uwamabuta_l=(ue, 0, 0), sitamabuta_r=(sita, 0, 0), sitamabuta_l=(sita, 0, 0))
    HI = lambda x, y: dict(hitomi_r_pos=(x, y, 0), hitomi_l_pos=(x, y, 0))
    c.k(0, root_pos=(0, -52, 0), kubi=(6, 0, 0), kubi_pos=Z, kao=(-6, 0, 0), ago=Z, ude_r_pos=(0, -30, 0), ude_l_pos=(0, -30, 0), **M(-34, 8), **HI(0, 0), **H)
    c.k(9, root_pos=(0, -26, 0), kao=(-8, 0, 0), **M(-34, 8), ease='out_cubic')
    c.k(12, root_pos=(0, -26.5, 0), **M(24, -16), **HI(0, -.5), ease='out_quad')
    c.k(14, root_pos=(0, -27, 0), **HI(0, -.6), ease='linear')
    c.k(19, root_pos=(0, 0, 0), kubi=(4, 0, 0), kao=(-14, 0, 0), ude_r_pos=(0, 0, 0), ude_l_pos=(0, 0, 0), ago=(-3, 0, 0), **M(20, -12), **H, ease='out_cubic')
    c.k(24, root_pos=(0, -1, 0), kubi=(2, 0, 7), kao=(-16, 0, 17), ago=(-8, 0, 0), **M(6, 14), **HI(0, -.45), **te((0, -28), (0, -20), -10, -10), ease='inout_sine')
    c.k(28, root_pos=(0, 1.5, 1.5), kubi=(16, 0, 0), kao=(4, 0, 0), ago=(-44, 0, 0), **M(30, -22), **HI(0, -.7), **te((0, -44), (0, -26), -22, -30), ease='out_cubic')
    c.k(30.6, root_pos=(0, -4, -3), kubi=(-46, 0, 0), kubi_pos=(0, -3, -8), kao=(-12, 0, 0), ago=(-50, 0, 0), **M(26, -20), **te((0, 16), (0, 14), 22, 30), ease='in_cubic')
    c.k(32, root_pos=(0, -6, -3), kubi=(-52, 0, 0), kubi_pos=(0, -5, -9), kao=(-14, 0, 0), ago=(-6, 0, 0), **M(-30, 14), **te((0, 24), (0, 22), 34, 46), ease='out_quad')
    c.k(35, root_pos=(0, -5, -3), kubi=(-49, 0, 3), ease='inout_sine')
    c.k(38, root_pos=(0, -9, -2), kubi=(-52, 0, -3), ease='inout_sine')
    c.k(48, root_pos=(0, -66, 0), ease='in_quad')
    c.k(50, root_pos=(0, -68, 0))
    return [c]


# ================================================================ 四方結界: 柱、注連縄、鈴
TAN = (0x4A0E08, 0xB8341C, 0xF08858)
WARA = (0x4A3414, 0xB08C48, 0xF2DE9E)


@layer
def hage(c, seed=0, ryou=.68):
    """丹塗りの剥げ: 角と下のほうから白木がのぞき、縁に影"""
    y = c.P[..., 1]
    n = c.n3(.55, seed, 3) + .10 * np.clip(1 - y / 26, 0, 1) + .05 * np.sin(y * 1.9)
    m = n > ryou
    c.fill((0x5A4430, 0xA88C66, 0xE6D2AC), m, .46)
    c.tone += np.where(m, .16 * np.sin(c.P[..., 0] * 5 + c.P[..., 2] * 5), 0)
    c.fill((0x2A0604, 0x6A1810, 0xA83C20), (n > ryou - .018) & ~m, .34)


@layer
def yogore(c, seed=0):
    """土から抜けてきたばかりの、根元の土"""
    y = c.P[..., 1]
    c.fill((0x1E140C, 0x4E3824, 0x8A6A44), c.n3(.9, seed + 4, 2) > .20 + .075 * y, .42)


def kekkai_hasira():
    """丹塗りの八角柱。黒鉄の根巻と飾り金具、頭に擬宝珠。注連縄を三巻き。地から突き抜けた石を抱く。原点は地面、高さ 88px、根は -14px まで"""
    m = Model('jutsu/kekkai_hasira', density=3.6, seed=231, max_size=1024)
    r = m.bone('root', None, (0, 0, 0))
    ur, tetu = lacquer(TAN, .52, 5, at=.30) + hage(7) + yogore(3), steel((0x0C0C10, 0x34343E, 0x8A8E9C), tone=.42, scratch=.7, seed=9)
    r.lathe([(4.3, 76), (4.45, 50), (4.75, 20), (4.9, 0), (4.9, -14)], ur, segs=8, smooth=False, name='hasira')
    for y0, y1, w in ((0.5, 9.0, 5.35), (72.0, 76.6, 4.95), (49.4, 51.2, 4.85)):
        r.lathe([(w - .5, y1), (w, y1 - .4), (w + (.25 if y0 < 5 else 0), y0 + .4), (w - .5, y0)], tetu + dirt(amount=.4) if y0 < 5 else tetu, segs=8, smooth=False, name='kanagu')
    g = gold(tone=.52, seed=4)
    for y in (2.6, 7.0, 74.3):
        for i in range(8):
            a = math.tau * i / 8
            k = (5.45 if y < 9 else 4.95) * .955
            r.box((k * math.cos(a) - .5, y - .5, k * math.sin(a) - .5), (k * math.cos(a) + .5, y + .5, k * math.sin(a) + .5), g, rot=(0, 45 - math.degrees(a), 0), pivot=(k * math.cos(a), y, k * math.sin(a)), occlude=False, name="byou")
    # 擬宝珠
    r.lathe([(.05, 88.4), (.35, 87.4), (1.3, 86.2), (3.2, 84.6), (4.05, 82.4), (3.7, 80.4), (2.3, 79.2), (2.2, 78.6), (3.3, 78.2), (3.3, 77.4), (4.3, 77.0), (4.3, 76.2)], g + dirt(amount=.35), segs=14, name='gibosi')
    # 注連縄の三巻き。前で結んで二本垂らす
    w = rope(WARA, pitch=1.5, tone=.52)
    for i, y in enumerate((63.2, 65.6, 68.0)):
        r.torus((0, y, 0), 5.5 + .12 * (i == 1), 1.42, w, axis='y', segs=18, ring=7, name='maki')
    q = np.random.default_rng(9)
    for i in range(4):                                       # 四方へ垂れる藁の房
        a = math.tau * (i + .5) / 4
        o = V(math.cos(a), 0, math.sin(a))
        r.tube([tuple(o * 6.2 + V(0, 63.4, 0)), tuple(o * 7.1 + V(0, 61.0, 0)), tuple(o * 6.9 + V(0, 57.6, 0))], [1.0, 1.05, .8], w, segs=6, n=4, name='fusa')
        for _ in range(7):
            d = V(*(q.uniform(-1.3, 1.3, 3) * (1, .3, 1)))
            r.tube([tuple(o * 6.9 + V(0, 58.0, 0) + d * .3), tuple(o * 7.0 + V(0, 53.4 + q.uniform(-1, 1), 0) + d)], [.24, .10], base(q.uniform(.4, .75), WARA), segs=4, n=2, occlude=False, name='wara')
    # 割れて抱き上げた石と土
    is_ = stone((0x26241F, 0x6A665A, 0xB8B4A0), tone=.48, seed=3, crack=.8)
    for i in range(9):
        a, k = math.tau * (i + q.uniform(-.25, .25)) / 9, q.uniform(6.2, 9.4)
        h = q.uniform(3.6, 7.5) * (1.15 - .06 * k)
        o, t = V(math.cos(a), 0, math.sin(a)), V(-math.sin(a), 0, math.cos(a))
        rows = []
        for v, sc in ((-3.0, 1.2), (0, 1.12), (h * .62, .85), (h, .34)):
            rows.append([tuple(o * (k + v * .28) + V(0, v, 0) + (o * math.cos(b) * 2.1 + t * math.sin(b) * 2.9) * sc * (1 + .16 * math.sin(b * 3 + i))) for b in np.linspace(0, math.tau, 7)])
        r.surface(rows, is_, name='isi')
        r.surface([rows[-1], [tuple(o * (k + h * .30) + V(0, h + .25, 0))] * 7], is_, name='isi')
    m.locator('nawa', 'root', (0, 65.6, 0))
    return m


def nawa_fusi():
    """注連縄の一節。三本縒り。長さ 10px(z)、太さ 5px。並べると継ぎ目なくつながる"""
    m = Model('jutsu/nawa_fusi', density=5, seed=233, max_size=256)
    r = m.bone('root', None, (0, 0, 0))
    w = rope(WARA, pitch=1.1, tone=.54)
    for k in range(3):
        P = []
        for j in range(8):
            a = math.tau * (k + j / 7) / 3
            P.append((1.18 * math.cos(a), 1.18 * math.sin(a), -5.1 + 10.2 * j / 7))
        r.tube(P, 1.34, w, segs=6, n=7, cap=False, name='yori')
    q = np.random.default_rng(4)
    for _ in range(6):                                       # ほつれた藁
        a, z = q.uniform(0, 6.28), q.uniform(-4, 3)
        o = V(math.cos(a), math.sin(a), 0)
        r.tube([tuple(o * 2.2 + V(0, 0, z)), tuple(o * 3.7 + V(0, 0, z + q.uniform(1, 2.6)))], [.16, .05], base(.7, WARA), segs=3, n=2, occlude=False, name='wara')
    return m


def kekkai_suzu():
    """真ん中に吊られる大きな本坪鈴。割れ目の口、朱の緒の房。原点は吊り環、下へ 20px"""
    m = Model('jutsu/kekkai_suzu', density=5, seed=237, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    g = gold(tone=.54, seed=6) + dirt(amount=.4)
    r.torus((0, -1.2, 0), 1.7, .5, g, axis='x', segs=12, ring=6, name='kan')
    r.lathe([(.6, -2.6), (2.0, -3.0), (4.6, -4.2), (6.6, -6.6), (7.1, -8.9), (7.6, -9.2), (7.6, -10.2), (7.1, -10.5), (6.5, -12.8), (4.5, -15.2), (2.0, -16.4), (.1, -16.6)], g, segs=20, name='suzu')
    k = base(.06, (0x050302, 0x181008, 0x3A2A14))
    r.box((-6.4, -13.4, -.42), (6.4, -10.8, .42), k, name='kuti')
    r.lathe([(.05, 1.3), (.9, .9), (1.3, 0), (.9, -.9), (.05, -1.3)], steel((0x1A1A20, 0x50505C, 0xB0B4C0), tone=.5), center=(0, -13.2, 0), segs=8, name="tama")
    w = rope((0x5A0A0A, 0xB8241C, 0xF08070), pitch=1.0, tone=.52)
    r.tube([(0, -2.6, 0), (0, 1.0, 0)], .8, w, segs=6, n=2, name='o')
    for i in range(5):                                       # 緒の房
        a = math.tau * i / 5
        r.tube([(0, -1.0, 0), (1.9 * math.cos(a), -2.2, 1.9 * math.sin(a)), (2.7 * math.cos(a), -4.6, 2.7 * math.sin(a))], [.55, .5, .12], w, segs=5, n=4, name='husa')
    return m


# ================================================================ 百裂掌: 残像の腕
@layer
def fude_nagare(c, seed=0):
    """筆で一息に引いた腕。肩へ向かって掠れる毛の筋"""
    z = -c.P[..., 2]
    n = c.n3((3.2, 3.2, .22), seed, 2)
    c.tone += (n - .5) * .5 + .012 * (z - 12)
    c.tone[c.n3((2.6, 2.6, .16), seed + 5, 2) > .62 + .012 * z] = .98


def zan_ude():
    """肩から掌底まで。掌は起こして相手へ向ける。原点は肩、-Z へ 20px。筆の墨で塗る"""
    m = Model('jutsu/zan_ude', density=4, seed=241, max_size=256)
    r = m.bone('root', None, (0, 0, 0))
    k = base(.34, IRO_SUMI) + fude_nagare(3)
    r.tube([(0, 0, 0), (.3, -.5, -4.5), (.2, -.8, -8.4), (0, -.5, -12.4), (0, 0, -15.6)], [2.5, 2.35, 1.75, 2.0, 1.25], k, segs=8, n=9, occlude=False, name='ude')
    # 掌底
    r.surface([[(1.9 * math.sin(a) * w, y, -15.9 - 1.0 * d - .75 * math.cos(a) * t) for a in np.linspace(0, math.tau, 11)] for y, w, d, t in ((-2.2, .55, .5, .8), (-1.4, .95, .7, 1.25), (.4, 1.08, .3, 1.0), (2.2, 1.12, .1, .9), (2.9, .9, 0, .5))], k, occlude=False, name='tenohira')
    for i, (x, l, b) in enumerate(((-1.62, 3.3, -.10), (-.56, 4.0, -.03), (.52, 3.8, .04), (1.55, 3.0, .12))):
        r.tube([(x, 2.3, -16.0), (x * 1.08 + b * 2, 2.6 + l * .5, -16.25), (x * 1.12 + b * 4, 2.6 + l, -15.7)], [.56, .52, .36], k, segs=5, n=3, occlude=False, name='yubi')
    r.tube([(1.5, -1.0, -16.2), (2.7, .1, -16.5), (3.2, 1.6, -16.3)], [.72, .62, .42], k, segs=5, n=3, occlude=False, name='oya')
    return m


# ================================================================ 口寄せ: 蓮池の大蝦蟇
GAMA = (0x1A1E10, 0x4E5A2C, 0x98A45C)
GAMA2 = (0x20160C, 0x5E4626, 0xA8844C)
HARA = (0x5A4A30, 0xC8B486, 0xF8ECC8)
IBO = (0x2A1A0E, 0x7A5630, 0xD0A468)
HASU = (0x12301C, 0x3A7440, 0xA4D088)
HASUURA = (0x24402C, 0x6E9A66, 0xD0E8B0)
SUIREN = (0x8A2A50, 0xE88AAE, 0xFFF0F4)
MIZU = (0x0C2830, 0x2E6E78, 0xB4E4E0)
AMAGAERU = (0x1E5A18, 0x6EC03C, 0xDCF6A0)


@layer
def gama_hada(c, seed=0, hara=True, ue=0.0):
    """蝦蟇の肌: 背は苔色、脇に茶のまだら、腹は枯れ色。細かい粒立ちと、背筋の淡い一本"""
    x, y = c.P[..., 0], c.P[..., 1]
    n, m = c.n3(.16, seed, 3), c.n3(.42, seed + 3, 2)
    c.fill(GAMA2, n + .10 * m > .56, np.clip(.42 + .5 * (n - .5) + .20 * (m - .5), .06, .9))
    c.fill((0x0E100A, 0x2A2E1A, 0x5A6038), np.abs(n + .10 * m - .56) < .016, .36)
    if hara:
        k = -c.WN[..., 1] * .9 + (c.n3(.30, seed + 9, 2) - .5) * .5 + ue
        c.fill(HARA, k > .34, np.clip(.50 + .34 * (m - .5) + .30 * (k - .5), .10, .92))
        c.fill(GAMA2, (k > .30) & (k <= .34), .40)
    g = c.n3(1.5, seed + 5, 2)
    c.tone += .26 * (g - .5) + .10 * c.WN[..., 1]
    c.relief(g * .5)
    c.edge, c.ao = .25, .40


def ibo_(b, p, n, r, h, mat, segs=7, name='ibo'):
    """面 p に、向き n の丸い疣ひとつ"""
    n = norm3(V(*n))
    u = norm3(np.cross(n, V(0, 0, 1) if abs(n[2]) < .8 else V(1, 0, 0)))
    v = np.cross(n, u)
    rows = []
    for q, k in ((1.12, -.30), (.98, .28), (.62, .78), (.02, 1.0)):
        rows.append([tuple(V(*p) + (u * math.cos(a) + v * math.sin(a)) * r * q + n * h * k) for a in np.linspace(0, math.tau, segs + 1)])
    b.surface(rows[::-1], mat, two_sided=False, occlude=False, name=name)


def ibo_maki(b, form, kazu, seed, z0, z1, a0, a1, rmin, rmax, mat, yokeru=()):
    """面いちめんに疣を撒く。大きいのから、重ならないように"""
    g = np.random.default_rng(seed)
    oita = []
    for i in range(kazu * 14):
        if len(oita) >= kazu:
            break
        z, a = g.uniform(z0, z1), g.uniform(a0, a1)
        r = rmin + (rmax - rmin) * (1 - i / (kazu * 14)) ** 1.6 * g.uniform(.6, 1)
        p = form.at(z, a)
        if any(np.linalg.norm(p - q) < (r + s) * 1.15 for q, s in oita) or any(np.linalg.norm(p - V(*q)) < s for q, s in yokeru):
            continue
        oita.append((p, r))
        ibo_(b, p, form.n(z, a), r, r * g.uniform(.45, .62), mat(i))


def kero(b, P, muki, s, k, seed):
    """小さな雨蛙。P=座る所、muki=向き(度)、s=大きさ。喉は別の骨 k"""
    c, n = math.cos(math.radians(muki)), math.sin(math.radians(muki))
    T = lambda x, y, z: (P[0] + (x * c + z * n) * s, P[1] + y * s, P[2] + (-x * n + z * c) * s)
    ao = base(.56, AMAGAERU) + by(lambda x, y, z: (y - P[1]) * .05) + scale3(1.2, 1.2, .06, seed)
    def tama(bone, cx, cy, cz, rx, ry, rz, mat, m=7, w=9, name='kero'):
        bone.surface([[T(cx + rx * math.sin(p) * math.cos(t), cy + ry * math.cos(p), cz + rz * math.sin(p) * math.sin(t)) for t in np.linspace(0, math.tau, w)] for p in np.linspace(.05, math.pi - .05, m)], mat, two_sided=True, occlude=False, name=name)
    tama(b, 0, 2.1, .8, 2.1, 1.9, 2.9, ao)
    tama(b, 0, 2.9, -1.6, 1.9, 1.25, 1.7, ao)
    for q in (-1, 1):
        tama(b, q * 1.25, 4.0, -1.9, .72, .72, .72, base(.86, KIN), 5, 7)
        tama(b, q * 1.46, 4.05, -2.25, .34, .48, .34, base(.04, URUSI), 4, 6)
        b.tube([T(q * 1.6, 1.8, 2.2), T(q * 3.2, 2.4, 1.0), T(q * 2.9, .5, 2.6), T(q * 3.4, .2, .2)], [.95 * s, .8 * s, .5 * s, .4 * s], ao, segs=5, n=6, occlude=False, name='asi')
        b.tube([T(q * 1.3, 1.6, -1.2), T(q * 2.1, .9, -1.6), T(q * 2.2, .15, -2.4)], [.5 * s, .42 * s, .4 * s], ao, segs=5, n=3, occlude=False, name='te')
        b.tube([T(q * .8, 3.1, -3.0), T(q * 1.9, 3.0, -1.4), T(q * 2.0, 2.4, .8)], [.16 * s, .22 * s, .1 * s], base(.16, GAMA2), segs=4, n=4, occlude=False, name='suji')
    tama(k, 0, 1.9, -2.3, 1.35, 1.05, 1.15, base(.80, HARA), 5, 8, 'nodo')


def ohgama():
    """蓮の傘を差した大蝦蟇。頭は小さな蓮池で、雨蛙が三匹。原点は地面、顔は -Z、目の高さ 58px、傘の上 106px"""
    m = Model('jutsu/ohgama', density=1.9, seed=251, max_size=2048)
    m.bone('root', None, (0, 0, 0))
    K = m.bone('karada', 'root', (0, 14, 14))
    hada = lambda q=0, **k: base(.44, GAMA) + gama_hada(q, **k)
    ibm = lambda i: base(.42 + .08 * (i % 3), IBO) + by(lambda x, y, z: 0) + scale3(1.1, 1.1, .10, i % 5)
    do = Form([(-29, 27, 12, 12, 13, .1), (-22, 27, 23, 18, 20, .12), (-9, 26, 30, 22, 24, .12), (5, 23, 32, 23, 21.5, .1), (18, 18, 28.5, 20, 17, .08), (28, 14, 19, 13, 12.6, .05), (34, 11.5, 8, 6.5, 8, 0)])
    do.loft(K, hada(1), segs=22, smooth=True, name='do')
    ibo_maki(K, do, 58, 3, -10, 30, 108, 252, 1.0, 3.1, ibm)
    for q in (-1, 1):                                        # 背の両わきに並ぶ大きな疣の筋
        for i in range(6):
            z = -8 + 6.6 * i
            ibo_(K, do.at(z, 180 + q * 34), do.n(z, 180 + q * 34), 3.0 - .22 * i, 1.9 - .12 * i, ibm(i), 9)
    # 苔の鞍
    g = do.patch(-6, 24, 146, 214, lift=.55, nz=7, na=8, narrow=(.8, .55))
    K.surface(g, base(.46, KOKE) + scale3(1.6, 1.6, .20, 3) + kokemusu(5, 1.2), two_sided=True, occlude=False, name='koke')
    # 頭
    A = m.bone('kao', 'karada', (0, 36, -14))
    ka = Form([(-52, 43.5, 7, 3.4, 3.4, .1), (-47.5, 44.5, 18, 7.5, 5.4, .15), (-38, 45.5, 27, 11.5, 6.6, .16), (-25, 45.5, 30.5, 14.5, 7.6, .13), (-12, 43, 28, 15, 11, .1), (-1, 39, 19, 10, 11, 0)])
    ka.loft(A, hada(7, ue=-.25), segs=22, smooth=True, name='kao')
    ibo_maki(A, ka, 40, 9, -44, -5, 100, 260, .8, 2.3, ibm, [((q * 17, 57, -30), 10.5) for q in (-1, 1)] + [((0, 60, -22), 14)])
    for q in (-1, 1):                                        # 目の後ろの耳腺。大きな瘤
        ibo_(A, (q * 22.5, 49.5, -13), (q * .8, .62, .1), 7.6, 5.4, hada(11, hara=False), 11, 'jisen')
        A.tube([(q * 3.2, 47.6, -50.6), (q * 4.6, 48.8, -49.2)], [1.1, .5], base(.05, URUSI), segs=6, n=2, occlude=False, name='hana')
    kuti = lambda f, y, dz, k: [tuple(V(0, y, 0) + V(1, 0, 1) * f.at(z, a)) if False else tuple(f.at(z, a) + V(0, y, dz)) for z, a in k]
    # 上唇の縁
    R = [(-3, 62), (-12, 62), (-25, 66), (-38, 68), (-47, 68), (-51.4, 70)]
    pts = [tuple(ka.at(z, a, .2)) for z, a in R] + [(0, 41.6, -53.2)] + [tuple(ka.at(z, 360 - a, .2)) for z, a in R[::-1]]
    A.tube(pts, [1.0, 1.5, 1.8, 1.8, 1.7, 1.6, 1.6, 1.6, 1.7, 1.8, 1.8, 1.5, 1.0], base(.36, GAMA2) + scale3(1.2, 1.2, .14, 7), segs=7, n=34, name='uwakutibiru')
    # 口の中（開いた時だけ見える）: 上あごの襞と、喉へ落ちる暗がり
    kuti = (0x2A060E, 0xA23C50, 0xF0A0A0)

    @layer
    def kutinaka(c, f=1):
        z = c.P[..., 2]
        c.tone += .10 * np.sin(c.P[..., 0] * 1.1 + 1.5 * np.sin(z * .3)) - .018 * np.clip(z + 34, 0, 40) + .16 * (c.n3(.4, 6, 2) - .5)
        c.tone[np.abs((z + 60) % 7.0 - 3.5) < .45] -= .12 * f
        c.ao = .25
    A.surface(ka.patch(-49.5, -9, -66, 66, lift=.35, nz=7, na=8, narrow=(.92, .96)), base(.56, kuti) + kutinaka(), two_sided=True, occlude=False, name='uwaago')
    # 目
    for q, s in ((1, 'r'), (-1, 'l')):
        O = V(q * 17.5, 56.5, -30)
        f = norm3(V(q * .62, .16, -.77))
        e = m.bone('me_' + s, 'kao', tuple(O))
        u = norm3(np.cross(f, V(0, 1, 0)))
        v = np.cross(u, f)
        S = lambda p, t, r: tuple(O + (f * math.cos(p) + (u * math.cos(t) + v * math.sin(t)) * math.sin(p)) * r)

        @layer
        def hitomi(c, f=f, u=u, v=v, O=O):
            """金の虹彩に、横長の黒い瞳。まわりに黒い細かな筋"""
            d = c.P - O
            a, b, w = d @ u, d @ v, d @ f
            th = np.arctan2(b, a)
            r = np.hypot(a, b)
            c.fill((0x3A2408, 0xC88A20, 0xFFE488), (w > 0) & (r < 6.0), np.clip(.62 - .05 * r + .16 * np.sin(th * 23 + r) + .10 * np.sin(th * 41), .08, .95))
            c.fill((0x050302, 0x120C06, 0x2A1C0C), (w > 0) & ((a / 4.4) ** 2 + (b / 1.75) ** 2 < 1), .2)
            c.fill((0x3A2408, 0xFFE488, 0xFFF8D8), (w > 0) & (np.abs((a / 4.4) ** 2 + (b / 1.75) ** 2 - 1.12) < .13), .8)
            c.fill(SIRO, (w > 0) & (np.hypot(a + q * 1.5, b - 2.7) < 1.0), .95)
        e.surface([[S(p, t, 7.0) for t in np.linspace(0, math.tau, 19)] for p in np.linspace(.03, 2.4, 9)], base(.20, GAMA2) + hitomi(), two_sided=True, occlude=False, density=4, name='me')
        for nm, sg in (('uwa', 1), ('sita', -1)):            # まぶた。上は半眼まで下りている
            b = m.bone('%smabuta_%s' % (nm, s), 'kao', tuple(O))
            lo = .50 if sg > 0 else -.66
            b.surface([[tuple(O + (f * math.cos(h) * math.cos(l) + u * math.sin(l) * math.cos(h) + v * math.sin(h)) * 7.75) for l in np.linspace(-1.56, 1.56, 13)] for h in (np.linspace(2.6, lo, 9) if sg > 0 else np.linspace(lo, -1.6, 7))], hada(13 + sg, hara=False), two_sided=True, name='mabuta')
            b.tube([tuple(O + (f * math.cos(lo) * math.cos(l) + u * math.sin(l) * math.cos(lo) + v * math.sin(lo)) * 7.9) for l in np.linspace(-1.5, 1.5, 9)], .72, base(.30, GAMA2), segs=5, n=14, occlude=False, name='mabuti')
    # 下あごと喉袋
    J = m.bone('ago', 'kao', (0, 37, -8))
    ag = Form([(-51.5, 39.4, 6, 1.6, 3.2, .1), (-47, 39, 17, 1.8, 6.4, .12), (-37, 38.6, 26, 2.0, 11, .14), (-24, 38.2, 29, 2.2, 14, .12), (-10, 37, 25.5, 3, 15, .1), (0, 35, 14, 3, 10, 0)])
    ag.loft(J, hada(17, ue=.55), segs=22, smooth=True, name='ago')
    pts = [tuple(ag.at(z, a, .1)) for z, a in ((-4, 104), (-12, 102), (-25, 100), (-38, 100), (-47, 100), (-51, 100))]
    J.tube(pts + [(0, 40.4, -52.8)] + [(-x, y, z) for x, y, z in pts[::-1]], [.8, 1.3, 1.5, 1.5, 1.4, 1.3, 1.3, 1.3, 1.4, 1.5, 1.5, 1.3, .8], base(.40, HARA) + scale3(1.2, 1.2, .14, 9), segs=6, n=34, name='sitakutibiru')
    J.surface(ag.patch(-49, -9, 112, 248, lift=.35, nz=7, na=8, narrow=(.92, .96)), base(.52, kuti) + kutinaka(0), two_sided=True, occlude=False, name='sitaago')
    J.surface([[(7.6 * math.sin(p) * math.cos(t) * (1 + .22 * math.cos(p)), 41.4 + 2.6 * math.sin(p) * math.sin(t), -31 - 14.5 * math.cos(p)) for t in np.linspace(0, math.tau, 13)] for p in np.linspace(.05, math.pi - .05, 9)], base(.66, (0x5A1420, 0xD05A6A, 0xFFC8C4)) + scale3(1.6, 1.6, .12, 3) + strokes(6, .08), two_sided=True, occlude=False, name='sita')
    N = m.bone('nodo', 'ago', (0, 31, -22))
    N.surface([[(15.5 * math.sin(p) * math.cos(t), 27.5 + 9.5 * math.cos(p), -30 + 14.5 * math.sin(p) * math.sin(t)) for t in np.linspace(0, math.tau, 19)] for p in np.linspace(.06, math.pi - .06, 10)], base(.62, HARA) + scale3(.5, .5, .10, 3) + strokes(7, .10, .6, 's'), two_sided=True, occlude=False, name='nodo')
    # 頭の上の蓮池
    I = m.bone('ike', 'kao', (0, 59, -22))
    I.surface([[((11.5 + dr) * math.cos(t) * (1 + .06 * math.sin(3 * t)), 58.6 + dy + .5 * math.sin(5 * t), -20.5 + (11.0 + dr) * .92 * math.sin(t)) for t in np.linspace(0, math.tau, 21)] for dr, dy in ((3.6, -2.4), (2.4, .8), (.6, 2.2), (-1.4, 2.0), (-2.2, .2))], base(.44, KOKE) + scale3(1.6, 1.6, .20, 3) + kokemusu(11, 1.1), two_sided=True, occlude=False, name='huti')

    @layer
    def minamo(c):
        x, z = c.P[..., 0], c.P[..., 2] + 20.5
        r = np.hypot(x, z)
        c.tone += .10 * np.sin(r * 2.1) - .02 * r
        c.tone[np.abs(np.hypot(x - 3, z + 2) - 3.4) < .34] = .92
        c.tone[np.abs(np.hypot(x + 4, z - 3) - 2.0) < .3] = .86
        c.tone[(np.abs(x * .8 + z - 5) < .5) & (r < 9)] = .95
    I.surface([[(r * math.cos(t), 59.6, -20.5 + r * .92 * math.sin(t)) for t in np.linspace(0, math.tau, 17)] for r in (.1, 5.5, 10.6)], base(.46, MIZU) + minamo(), two_sided=True, occlude=False, name='mizu')
    for x, z, r, t0 in ((4.6, -26, 2.9, .5), (-6.0, -19, 3.4, 2.2), (2.6, -14.6, 2.4, 4.0)):
        I.surface([[(x + r * k * math.cos(t), 59.9 + .3 * k, z + r * k * math.sin(t)) for t in np.linspace(t0 + .22, t0 + math.tau - .22, 11)] for k in (.05, .6, 1)], base(.58, HASU) + strokes(6, .10), two_sided=True, occlude=False, name='ukiha')
    for i in range(12):                                      # 睡蓮の花
        k, rr, h = i % 2, (2.2, 3.4)[i % 2], (3.2, 2.0)[i % 2]
        t = math.tau * i / 12
        I.petal((-1.4, 60.0, -24.6), (-1.4 + rr * math.cos(t), 60.0 + h, -24.6 + rr * math.sin(t)), 1.5, base(.66, SUIREN) + by(lambda x, y, z: (y - 60) * .08), normal=(-math.cos(t) * .6, 1, -math.sin(t) * .6), cup=.4, n=3, shape=[(0, .5), (.5, 1), (1, .1)], occlude=False, name='suiren')
    I.lathe([(.05, 1.9), (.7, 1.6), (.8, .3)], base(.86, KIN), center=(-1.4, 60.0, -24.6), segs=7, name='sibe')
    for i, (P, mk, sz) in enumerate((((1.0, 60.6, -33.0), -6, 1.0), ((-12.2, 60.4, -17.5), 48, .86), ((11.6, 60.4, -14.6), -58, .92))):
        kb = m.bone('kero%d' % (i + 1), 'ike', P)
        kero(kb, P, mk, sz, m.bone('kero_nodo%d' % (i + 1), 'kero%d' % (i + 1), (P[0], P[1] + 1.9 * sz, P[2])), 3 + i)
    # 前足。右は地につき、左は傘の茎を握る
    def yubi(b, O, muki, n, l, w, mat, mizu=False):
        P = []
        for i in range(n):
            t = math.radians(muki + (i - (n - 1) / 2) * (26 if not mizu else 21))
            ll = l * (1 - .13 * abs(i - (n - 1) / 2))
            e = (O[0] + ll * math.sin(t), max(.9, O[1] - 1.2), O[2] - ll * math.cos(t))
            b.tube([O, ((O[0] + e[0]) / 2, O[1] + .4, (O[2] + e[2]) / 2), e], [w, w * .72, w * .62], mat, segs=6, n=4, occlude=False, name='yubi')
            ibo_(b, (e[0], e[1] - .2, e[2]), (0, 1, 0), w * 1.0, w * .8, mat, 7, 'yubisaki')
            P.append(e)
        if mizu:
            for i in range(n - 1):
                a, c = P[i], P[i + 1]
                mid = ((a[0] + c[0]) / 2 * .8 + O[0] * .2, 1.0, (a[2] + c[2]) / 2 * .8 + O[2] * .2)
                b.surface([[O, O], [((O[0] + a[0]) / 2, 1.6, (O[2] + a[2]) / 2), ((O[0] + c[0]) / 2, 1.6, (O[2] + c[2]) / 2)], [a, mid], [mid, c]][:3], base(.58, GAMA2), two_sided=True, occlude=False, name='mizukaki')
    ude = hada(19, hara=False)
    T = m.bone('te_r', 'karada', (23, 29, -17))
    T.tube([(20, 31, -14), (27, 27, -17), (34, 19, -16)], [9.5, 8.6, 6.2], ude, segs=11, n=6, name='ude')
    H = m.bone('hiji_r', 'te_r', (34, 18, -16))
    H.tube([(34.5, 20, -15.5), (34, 12, -19), (31, 4, -24)], [6.4, 6.0, 4.2], ude, segs=11, n=6, name='hiji')
    W = m.bone('tekubi_r', 'hiji_r', (31, 4, -24))
    yubi(W, (31, 2.9, -25), 8, 4, 12.5, 2.3, base(.40, GAMA) + gama_hada(23, hara=False))
    T = m.bone('te_l', 'karada', (-23, 29, -17))
    T.tube([(-20, 31, -14), (-28, 27, -18), (-36, 21, -24)], [9.5, 8.4, 6.0], ude, segs=11, n=6, name='ude')
    H = m.bone('hiji_l', 'te_l', (-36, 20.5, -24))
    H.tube([(-36.5, 19.5, -23), (-38.5, 27, -31), (-37.5, 34, -37)], [6.0, 5.4, 3.8], ude, segs=11, n=6, name='hiji')
    W = m.bone('tekubi_l', 'hiji_l', (-37.5, 34, -37))
    for i in range(4):
        y = 31.5 + 2.7 * i
        W.tube([(-38.5, y - .6, -36.5), (-35.6, y, -41.6), (-31.8, y + .2, -40.4), (-32.0, y, -37.6)], [2.0, 1.8, 1.6, 1.5], base(.40, GAMA) + gama_hada(25, hara=False), segs=6, n=7, occlude=False, name='nigiri')
    # 蓮の傘
    U = m.bone('kasa', 'tekubi_l', (-34.4, 36, -38.8))
    kuki = base(.44, HASU) + scale3(2.2, 2.2, .16, 5)
    U.tube([(-35.5, 12, -40.5), (-34.4, 36, -38.8), (-33.4, 60, -36.5), (-24, 86, -28), (-6, 101, -17.5)], [1.5, 1.7, 1.6, 1.4, 1.2], kuki, segs=8, n=20, name='kuki')
    g_ = np.random.default_rng(12)
    for i in range(34):
        t = g_.uniform(.05, .92)
        q = V(np.interp(t, [0, .25, .5, .78, 1], [-35.5, -34.4, -33.4, -24, -6]), np.interp(t, [0, .25, .5, .78, 1], [12, 36, 60, 86, 101]), np.interp(t, [0, .25, .5, .78, 1], [-40.5, -38.8, -36.5, -28, -17.5]))
        d = norm3(g_.normal(size=3) * (1, .3, 1))
        U.tube([tuple(q + d * 1.2), tuple(q + d * 2.6 + V(0, .5, 0))], [.32, .05], base(.70, HASU), segs=4, n=1, occlude=False, name='toge')
    L = m.bone('ha', 'kasa', (-4, 102, -16))
    CX, CY, CZ = -4, 102, -16

    @layer
    def hamyaku(c, ura=False):
        """蓮の葉脈。真ん中から放射に二十二本、先で二股に分かれる"""
        x, z = c.P[..., 0] - CX, c.P[..., 2] - CZ
        r, t = np.hypot(x, z), np.arctan2(z, x)
        k = np.abs(((t * 22 / math.tau) % 1) - .5) * math.tau / 22 * r
        k2 = np.abs(((t * 44 / math.tau) % 1) - .5) * math.tau / 44 * r
        c.tone += .16 * (c.n3(.12, 4, 3) - .5) + .10 * np.sin(r * .22)
        c.tone[(k < .55 + .010 * (54 - r)) & (r > 3)] = .84 if not ura else .92
        c.tone[(k2 < .42) & (r > 30)] = .76
        c.tone[r < 4.5] = .90
        c.fill((0x3A2A10, 0x8A6A2C, 0xD8BC6A), (r > 50.2 + 1.2 * np.sin(t * 9) + 3 * (c.n3(.3, 8, 2) - .5)), .46 + .10 * np.sin(t * 60))
    def ha_(lift, y0=0):
        rows = []
        for k in (0, .10, .28, .50, .72, .90, 1.0):
            row = []
            for t in np.linspace(0, math.tau, 67):
                R_ = 52 * (1 + .035 * math.sin(3 * t + 1) + .02 * math.sin(7 * t))
                nami = 1.0 * math.sin(11 * t) * k ** 3 * 2.6 + 3.0 * math.sin(4 * t + .7) * k ** 2
                y = -3.4 * (1 - min(1, k / .2)) + 2.6 * math.sin(math.pi * min(1, k * 1.15)) - 15.5 * k ** 3.2 + nami
                row.append((CX + R_ * k * math.cos(t), CY + y + lift, CZ + R_ * k * math.sin(t)))
            rows.append(row)
        return rows
    L.surface(ha_(.25), base(.44, HASU) + hamyaku(), two_sided=False, occlude=False, name='ha')
    L.surface([r[::-1] for r in ha_(-.25)], base(.50, HASUURA) + hamyaku(True), two_sided=False, occlude=False, name='ha_ura')
    for i in range(16):                                      # 葉の上を転がる水玉
        t, k = g_.uniform(0, 6.28), g_.uniform(.12, .82)
        y = 2.6 * math.sin(math.pi * min(1, k * 1.15)) - 15.5 * k ** 3.2 + 3.0 * math.sin(4 * t + .7) * k ** 2
        ibo_(L, (CX + 52 * k * math.cos(t), CY + y + .3, CZ + 52 * k * math.sin(t)), (0, 1, 0), g_.uniform(.7, 1.8), g_.uniform(.8, 1.5), base(.80, MIZU) + by(lambda x, y, z: 0), 8, 'tuyu')
    # 後ろ足: 折りたたんだ大きな腿
    for q, s in ((1, 'r'), (-1, 'l')):
        A_ = m.bone('momo_' + s, 'karada', (q * 20, 15, 20))
        A_.tube([(q * 17, 14, 23), (q * 29, 17.5, 18), (q * 39, 19.5, 6), (q * 41, 18.5, -1)], [10, 12.6, 9.6, 6.6], hada(29, hara=False), segs=12, n=9, name='momo')
        for i in range(7):
            t = .18 + .11 * i
            p = V(np.interp(t, [0, .4, .8, 1], [17, 29, 39, 41]) * q, np.interp(t, [0, .4, .8, 1], [14, 17.5, 19.5, 18.5]) + np.interp(t, [0, .4, .8, 1], [9, 12, 9, 6]) * .93, np.interp(t, [0, .4, .8, 1], [23, 18, 6, -1]) + 3 * math.sin(i * 2.4))
            ibo_(A_, tuple(p), (q * .3, 1, 0), 1.3 + .8 * ((i * 5) % 3) / 2, 1.0, ibm(i))
        B_ = m.bone('sune_' + s, 'momo_' + s, (q * 41, 18.5, -1))
        B_.tube([(q * 41, 19.5, -2.5), (q * 43, 11, 8), (q * 38, 4.6, 21)], [6.6, 6.4, 4.6], hada(31, hara=False), segs=11, n=7, name='sune')
        C_ = m.bone('asi_' + s, 'sune_' + s, (q * 38, 4.4, 21))
        C_.tube([(q * 38, 4.4, 22), (q * 41, 3.2, 10), (q * 43.5, 2.6, 2)], [4.4, 3.8, 3.2], hada(33, hara=False), segs=9, n=5, name='asi')
        yubi(C_, (q * 43.5, 2.6, 2), q * 16, 5, 16.5, 2.2, base(.40, GAMA) + gama_hada(35, hara=False), True)
    m.locator('kuti', 'kao', (0, 40, -52))
    m.locator('kasa_naka', 'ha', (CX, CY, CZ))
    m.locator('nodo', 'nodo', (0, 26, -44))
    m.locator('seki', 'karada', (0, 48, 4))
    return m


def hasu():
    """蝦蟇の足もとにひらく蓮。水から茎が伸びて、葉がほどけ、花がひらく。原点は水面、花の高さ 21px"""
    m = Model('jutsu/hasu', density=4, seed=261)
    m.bone('root', None, (0, 0, 0))
    ku = base(.42, HASU) + scale3(2.4, 2.4, .16, 3)
    K = m.bone('kuki', 'root', (0, 0, 0))
    K.tube([(0, -3, 0), (.8, 6, .4), (.3, 13, -.3), (0, 19, 0)], [.62, .55, .50, .46], ku, segs=7, n=9, name='kuki')
    H = m.bone('hana', 'kuki', (0, 19, 0))
    H.lathe([(.1, -.6), (1.1, .1), (1.5, 1.5), (1.45, 2.3), (.1, 2.4)], base(.70, KIN) + by(lambda x, y, z: -.18 * (np.hypot(x, z) > 1.2)), center=(0, 19, 0), segs=11, name='daiza')
    for i in range(22):
        t = math.tau * i / 22
        H.tube([(1.5 * math.cos(t), 19.6, 1.5 * math.sin(t)), (1.75 * math.cos(t), 21.6 + .3 * (i % 3), 1.75 * math.sin(t))], [.11, .20], base(.86, KIN), segs=4, n=1, occlude=False, name='sibe')
    for w, (n, r, L, wd, f0) in enumerate(((8, 2.0, 6.6, 3.6, .1), (7, 1.8, 6.4, 3.2, .5), (5, 1.6, 5.6, 2.8, .2))):
        for i in range(n):
            t = math.tau * (i + f0) / n
            c, z = math.cos(t), math.sin(t)
            b = m.bone('hanabira_%d_%d' % (w, i), 'hana', (r * c, 19.2 + .25 * w, r * z))
            b.petal((r * c, 19.2 + .25 * w, r * z), ((r + .7) * c, 19.2 + .25 * w + L, (r + .7) * z), wd, base(.70 - .04 * w, SUIREN) + by(lambda x, y, z: .040 * (y - 22.5)) + strokes(9, .06), normal=(-c, .1, -z), cup=.42, curl=-.12, n=6, shape=[(0, .30), (.35, .92), (.62, 1), (.86, .62), (1, .06)], occlude=False, name='hanabira')
    S = m.bone('hakuki', 'root', (3.4, 0, 1.0))
    S.tube([(3.4, -3, 1.0), (5.6, 5, 2.2), (7.6, 11.4, 3.2)], [.55, .48, .42], ku, segs=7, n=7, name='kuki')
    A = m.bone('ha', 'hakuki', (7.6, 11.4, 3.2))

    @layer
    def myaku(c, ura=False):
        x, z = c.P[..., 0] - 7.6, c.P[..., 2] - 3.2
        r, t = np.hypot(x, z), np.arctan2(z, x)
        k = np.abs(((t * 14 / math.tau) % 1) - .5) * math.tau / 14 * r
        c.tone += .14 * (c.n3(.5, 4, 2) - .5) + .02 * r
        c.tone[(k < .26) & (r > .8)] = .86
        c.tone[r < 1] = .92
        c.fill((0x3A2A10, 0x8A6A2C, 0xD8BC6A), r > 7.7 + .4 * np.sin(t * 7), .5)

    def ita(up):
        return [[(7.6 + 8.4 * k * math.cos(t) * (1 + .04 * math.sin(3 * t)), 11.4 + up + 1.9 * k * k - .9 * k ** 4 + .55 * k * k * math.sin(5 * t + 1), 3.2 + 8.4 * k * math.sin(t)) for t in np.linspace(0, math.tau, 27)] for k in (0, .2, .5, .8, 1)]
    A.surface(ita(.06), base(.48, HASU) + myaku(), two_sided=False, occlude=False, name='ha')
    A.surface([r[::-1] for r in ita(-.06)], base(.52, HASUURA) + myaku(True), two_sided=False, occlude=False, name='ha_ura')
    for x, z, r in ((9.4, 1.4, .55), (5.4, 5.2, .8), (8.2, 6.4, .42)):
        ibo_(A, (x, 11.75 + .5, z), (0, 1, 0), r, r * .9, base(.86, MIZU), 7, 'tuyu')
    return m


def hasu_clips():
    """ひらく: 茎が伸び(0〜10)、葉がほどけ(4〜14)、花が外の輪から順にひらく(9〜24)。しまう: 花びらが垂れて、水へ沈む"""
    def hira(c, t, w, n, f0, deg, ease='smooth'):
        for i in range(n):
            a = math.tau * (i + f0) / n
            x, z = math.sin(a), -math.cos(a)                    # 接線を軸に、外へ倒す
            th = math.radians(deg)
            X = np.array([[0, -z, 0], [z, 0, -x], [0, x, 0]])
            c.k(t, ease, **{'hanabira_%d_%d' % (w, i): to_euler(np.eye(3) + math.sin(th) * X + (1 - math.cos(th)) * X @ X, (0, 0, 0))})
    W = ((8, .1, 74), (7, .5, 50), (5, .2, 26))
    c = Moves('hasu/hiraku', 120, 'once', (0, 0))
    c.k(0, kuki_scl=(1, .02, 1), hakuki_scl=(1, .02, 1), hana_scl=(.4, .4, .4), ha_scl=(.10, 1, .10), ha=(0, -60, 0), hana=(0, -90, 0)).k(9, 'out_cubic', kuki_scl=(1, 1.08, 1)).k(12, kuki_scl=(1, 1, 1)).k(3, hakuki_scl=(1, .02, 1), ha_scl=(.10, 1, .10), ha=(0, -60, 0)).k(12, 'out_cubic', hakuki_scl=(1, 1.06, 1)).k(16, hakuki_scl=(1, 1, 1)).k(15, 'out_back', ha_scl=(1, 1, 1), ha=(0, 0, 0))
    c.k(8, hana_scl=(.7, .8, .7)).k(20, 'out_back', hana_scl=(1, 1, 1), hana=(0, 0, 0))
    for w, (n, f0, deg) in enumerate(W):
        t0 = 9 + 3 * w
        hira(c, 0, w, n, f0, -7)
        hira(c, t0, w, n, f0, -7)
        hira(c, t0 + 9, w, n, f0, deg + 6, 'out_cubic')
        hira(c, t0 + 15, w, n, f0, deg)
        hira(c, 92, w, n, f0, deg)
        hira(c, 108, w, n, f0, min(112, deg + 46), 'in_quad')
    c.k(24, ha=(0, 0, 0), kuki=(0, 0, 0)).k(50, 'inout_sine', ha=(3, 0, -4), kuki=(2, 0, -3)).k(76, 'inout_sine', ha=(-3, 0, 4), kuki=(-2, 0, 3)).k(96, 'inout_sine', ha=(0, 0, 0), kuki=(0, 0, 0), root_pos=(0, 0, 0)).k(120, 'in_quad', root_pos=(0, -30, 0), kuki=(0, 0, 12), hana_scl=(.8, .8, .8))
    return [c]


# ================================================================ 縮地・標: 石の道しるべ
def kaku_(b, dan, mat, seed, n=40, naka=None, name='isi', at=(0, 0)):
    """角の丸い石柱。dan=[(y, 半幅x, 半幅z, 角の丸み)] を下から。naka(x,y,z)->z で正面を彫る。欠けは角ほど多い"""
    R = np.random.default_rng(seed)
    ph = R.uniform(0, 6.28, 6)
    g = []
    for y, wx, wz, p in dan:
        r = []
        for i in range(n + 1):
            a = math.tau * (i % n) / n
            c, z = math.cos(a), math.sin(a)
            q = (abs(c) ** p + abs(z) ** p) ** (-1 / p)
            kado = max(0, q - 1.0) / .414
            f = 1 + .012 * math.sin(3 * a + y * .7 + ph[0]) + .010 * math.sin(7 * a - y * 1.3 + ph[1]) - .055 * kado * max(0, math.sin(y * 1.15 + 2.1 * round(a / (math.pi / 2)) + ph[2])) ** 3
            x, zz = wx * q * c * f, wz * q * z * f
            if naka:
                zz = naka(x, y, zz)
            r.append((x + at[0], y, zz + at[1]))
        g.append(r)
    b.surface(g, mat, two_sided=False, name=name)


def shirube():
    """縮地の標。苔むした角の石柱に、行き先を指す手の浮き彫り。赤い緒に鈴ひとつ、根もとに踏み石と羊歯。正面 -Z、高さ 21px。原点は地面"""
    m = Model('jutsu/shirube', density=6, seed=281, max_size=1024)
    m.bone('root', None, (0, 0, 0))
    H = m.bone('hasira', 'root', (0, 0, 0))

    def naka(x, y, z):
        if z > 0:
            return z
        k = np.clip((2.95 - abs(x)) / .28, 0, 1) * np.clip((y - 8.0) / .3, 0, 1) * np.clip((15.6 - y) / .3, 0, 1)
        return z + .62 * k

    Y = [-3, -1, .4, 1.6, 2.8, 4.2, 5.6, 6.8, 7.7, 8.05, 8.32, 9.4, 10.6, 11.8, 13.0, 14.2, 15.28, 15.55, 16.2, 17.0, 17.5]
    D = [(y, 4.25 - .030 * y - .30 * max(0, y - 16.9), 4.10 - .030 * y - .30 * max(0, y - 16.9), 7) for y in Y] + [(18.2, 3.35, 3.25, 6), (19.6, 2.1, 2.05, 5), (20.7, .95, .92, 4), (21.1, .05, .05, 3)]

    @layer
    def nagare(c):
        """雨の筋と、彫りの奥の古い朱"""
        x, y, z = c.P[..., 0], c.P[..., 1], c.P[..., 2]
        c.tone += .10 * (c.n3(.9, 11, 3) - .5) - .10 * np.clip(1 - y / 5, 0, 1) - .12 * (np.sin(x * 2.3 + 1.2 * np.sin(y * .22)) > .82) * (np.abs(c.WN[..., 1]) < .5)
        o = (z < 0) & (np.abs(x) < 2.72) & (y > 8.3) & (y < 15.3) & (z > -3.45)
        c.fill((0x35100C, 0x7E2C20, 0xB45A40), o & (c.n3(1.3, 17, 3) > .40), .36 + .3 * (c.n3(2.0, 18, 2) - .5))

    kaku_(H, D, stone(ISI, tone=.55, seed=5, crack=.55) + nagare() + kokemusu(3, 1.15), 5, naka=naka)
    # 浮き彫りの手（人さし指を立てずに、横を指す）
    te = stone((0x3A3C3A, 0x8E908A, 0xD6D4C6), tone=.66, seed=8, crack=.2)
    z = -3.42
    H.lathe([(.05, 1.0), (.8, .85), (1.35, .3), (1.4, -.4), (1.0, -.95), (.05, -1.05)], te, center=(-.75, 12.0, z), segs=14, axis='z', name='kobusi')
    H.tube([(-.6, 12.75, z - .22), (.6, 12.86, z - .28), (1.6, 12.82, z - .24), (2.35, 12.74, z - .12)], [.52, .47, .42, .28], te, segs=8, n=7, name='yubi')
    for i in range(3):
        H.tube([(-.35, 12.05 - .62 * i, z - .20), (.50 - .08 * i, 12.05 - .62 * i, z - .62), (.42 - .08 * i, 11.95 - .62 * i, z - .22)], [.36, .38, .28], te, segs=7, n=5, name='yubi')
    H.tube([(-1.1, 12.9, z - .30), (-.3, 13.45, z - .50), (.45, 13.35, z - .42)], [.44, .42, .28], te, segs=7, n=5, name='yubi')
    H.tube([(-1.5, 11.6, z + .05), (-2.55, 11.45, z + .15)], [.98, 1.12], te, segs=9, n=3, name='ude')
    H.box((-2.62, 10.35, z - .30), (-2.05, 12.6, z + .30), te, name='sode')
    # 手の下の、道のしるし（うねる一本の線と、終わりの点）
    H.tube([(-1.9, 9.25, z + .02), (-.8, 9.75, z - .02), (.2, 9.05, z - .02), (1.3, 9.5, z + .02)], .21, te, segs=5, n=10, name='miti')
    H.lathe([(.05, .42), (.34, .3), (.42, 0), (.34, -.3), (.05, -.42)], te, center=(2.0, 9.42, z - .02), segs=8, name='miti')
    # 赤い緒と鈴
    o = rope((0x4E0C0A, 0xB42A1E, 0xEE8468), pitch=.8, tone=.52)
    H.tube([(x * 4.12, 16.55 + .12 * math.sin(i * 1.7), zz * 4.02) for i, (x, zz) in enumerate(((1, -.2), (1, .85), (.85, 1), (-.85, 1), (-1, .85), (-1, -.85), (-.85, -1), (.85, -1), (1, -.85), (1, -.2)))], .42, o, segs=6, n=30, name='o')
    H.lathe([(.05, .75), (.62, .55), (.85, 0), (.62, -.55), (.05, -.75)], o, center=(4.35, 16.45, -3.3), segs=9, name='musubi')
    for q in (-1, 1):
        H.tube([(4.4, 16.45, -3.3), (4.75, 16.95 + .2 * q, -3.3 + q * 1.25), (4.75, 16.15, -3.3 + q * 1.45), (4.4, 16.35, -3.3)], .25, o, segs=5, n=9, name='wa')
    S = m.bone('suzu', 'hasira', (5.0, 16.0, -3.3))
    S.tube([(4.8, 16.1, -3.3), (5.6, 14.6, -3.3)], .22, o, segs=5, n=3, name='o')
    kin = gold(tone=.56, seed=4) + dirt(amount=.30)
    S.lathe([(.05, .2), (.45, .1), (.95, -.35), (1.28, -1.05), (1.38, -1.3), (1.38, -1.55), (1.25, -1.8), (.9, -2.35), (.05, -2.62)], kin, center=(5.6, 14.6, -3.3), segs=14, name='suzu')
    S.box((5.49, 12.62, -4.35), (5.71, 12.88, -2.25), base(.06, (0x050302, 0x181008, 0x3A2A14)), name='kuti')
    S.tube([(5.6, 12.0, -3.3), (5.7, 10.8, -3.4), (5.8, 9.9, -3.2)], [.14, .34, .10], o, segs=5, n=4, name='husa')
    # 根もと: 踏み石、苔の盛り、羊歯
    N = m.bone('nemoto', 'root', (0, 0, 0))
    for i, (a, r, w, h) in enumerate(((.5, 6.6, 2.3, 1.5), (1.7, 6.2, 1.7, 1.2), (2.6, 6.9, 2.6, 1.8), (3.8, 6.3, 1.6, 1.1), (4.75, 6.8, 2.5, 1.3), (5.6, 6.4, 1.8, 1.4))):
        cx, cz = r * math.cos(a), r * math.sin(a)
        kaku_(N, [(yy, w * k * (1 + .12 * math.sin(i)), w * k * .84, 3.2) for yy, k in ((-.8, .9), (0, 1.02), (h * .5, 1.0), (h * .85, .80), (h, .42), (h + .04, .02))], stone(ISI, tone=.50 + .03 * (i % 3), seed=40 + i, crack=.3) + kokemusu(50 + i, 1.2), 60 + i, n=16, name='koisi', at=(cx, cz))
    for i in range(5):   # 羊歯
        a = 1.1 + 1.27 * i
        o, u = V(math.cos(a), 0, math.sin(a)), V(-math.sin(a), 0, math.cos(a))
        P0 = V(4.6 * math.cos(a), .2, 4.6 * math.sin(a))
        for k in range(3):
            q = (k - 1) * .75
            N.petal(P0 + u * q, P0 + o * (2.6 - .4 * abs(k - 1)) + u * q * 3.0 + V(0, 3.0 - .8 * abs(k - 1) - .3 * (i % 2), 0), 1.15, base(.52 + .08 * (k == 1), KOKE), normal=tuple(V(0, 1, 0) - o * .6), curl=1.3, n=6)
    return m


def shirube_clips():
    """tatu: 土から石がせり上がり、行きすぎて沈み、鈴がひと揺れ(16)。naru: 鈴が鳴る(12)。idle: 風で鈴がかすかに揺れる"""
    a = Moves('shirube/tatu', 16, 'once', (0, 0))
    for t, y, r, e in ((0, -24, 5, 'linear'), (4.5, 1.8, -2.5, 'out_quad'), (6.5, -.5, 1.2, 'inout_sine'), (8.5, 0, 0, 'inout_sine'), (16, 0, 0, 'linear')):
        a.k(t, hasira_pos=(0, y, 0), hasira=(r, 0, r * .6), ease=e)
    for t, k, e in ((0, .02, 'linear'), (2.5, .02, 'linear'), (5.5, 1.12, 'out_quad'), (8, 1, 'inout_sine'), (16, 1, 'linear')):
        a.k(t, nemoto_scl=(k, k, k), ease=e)
    for t, r in ((0, 0), (4.5, -46), (7, 34), (9.5, -22), (12, 12), (14, -5), (16, 0)):
        a.k(t, suzu=(r, 0, r * .5), ease='inout_sine')
    b = Moves('shirube/naru', 12, 'loop', (0, 0))
    for t, r in ((0, 0), (1.5, 34), (3, -34), (4.5, 30), (6, -26), (7.5, 22), (9, -16), (10.5, 9), (12, 0)):
        b.k(t, suzu=(r * .4, 0, r), ease='inout_sine')
    c = Moves('shirube/idle', 80, 'loop', (0, 0))
    for t, r in ((0, 0), (20, 4), (40, -1), (60, -4), (80, 0)):
        c.k(t, suzu=(r * .6, 0, r), ease='inout_sine')
    return [a, b, c]


# ================================================================ 微塵隠れ: 焦げた笠と火薬玉
SUGE = (0x4A3616, 0xB4924E, 0xF0DCA0)


def mijin_kasa():
    """焦げて端の欠けた菅笠。原点は縁の高さの真ん中、頂きは上へ 6.6px、縁の半径 10.5px"""
    m = Model('jutsu/mijin_kasa', density=6, seed=291, max_size=1024)
    r = m.bone('root', None, (0, 0, 0))
    n = 64

    def kake(a):
        """欠け: a=0.6 のまわりが大きく焼け落ち、ほかに小さい焦げ穴二つ"""
        o = 0
        for c0, w, d in ((.6, .62, 4.4), (2.9, .22, 1.7), (4.6, .15, 1.1)):
            q = abs((a - c0 + math.pi) % math.tau - math.pi) / w
            o = max(o, d * max(0, 1 - q * q))
        return o * (1 + .22 * math.sin(a * 37) + .16 * math.sin(a * 61 + 1))

    @layer
    def suge(c, ura=False):
        x, y, z = c.P[..., 0], c.P[..., 1], c.P[..., 2]
        t, R = np.arctan2(z, x), np.hypot(x, z)
        c.tone += .13 * np.sin(t * 72 + .8 * np.sin(R * 1.3)) * np.clip(R / 6, .2, 1) + .10 * (c.n3(.7, 5, 2) - .5) - .16 * ((R * .62 + .06 * np.sin(t * 6)) % 1 > .86)
        # 焦げ: 欠けの縁から黒く、その手前は茶、縁には熾火
        d = np.full(R.shape, 9.)
        for c0, w, dp in ((.6, .62, 4.4), (2.9, .22, 1.7), (4.6, .15, 1.1)):
            q = np.abs((t - c0 + math.pi) % math.tau - math.pi) / w
            d = np.minimum(d, (10.5 - dp * np.clip(1 - q * q, 0, 1)) - R + 6 * np.clip(q - 1, 0, 9))
        k = d + 1.7 * (c.n3(.9, 9, 3) - .5)
        c.fill((0x2A1608, 0x6A3C18, 0x9A6430), k < 3.0, np.clip(.25 + .22 * k, 0, 1))
        c.fill((0x080504, 0x1A100C, 0x3A2A22), k < 1.75, np.clip(.2 + .4 * k, 0, 1))
        c.fill((0xB02A08, 0xFF7A1C, 0xFFE08A), (k < .55) & (c.n3(.6, 13, 2) > .46), .6)

    def ita(up, k=1.0):
        g = []
        for R in np.linspace(.05, 1, 15):
            q = []
            for i in range(n + 1):
                a = math.tau * (i % n) / n
                e = 10.5 - kake(a)
                rr = min(R * 10.5, e) if R < 1 else e
                q.append((rr * math.cos(a), 6.6 * (1 - (rr / 10.5)) ** .86 + up + .10 * math.sin(a * 5) * rr / 10, rr * math.sin(a)))
            g.append(q)
        return g

    r.surface(ita(.10), base(.60, SUGE) + suge(), two_sided=False, occlude=False, name='kasa')
    r.surface([q[::-1] for q in ita(-.22)], base(.38, SUGE) + suge(True), two_sided=False, occlude=False, name='ura')
    take = base(.46, (0x2E2210, 0x7A5C2C, 0xC8A45C))
    for i in range(8):   # 骨
        a = math.tau * (i + .5) / 8
        e = 10.3 - kake(a)
        r.tube([(R * math.cos(a), 6.6 * (1 - R / 10.5) ** .86 - .42, R * math.sin(a)) for R in np.linspace(.6, e, 6)], [.22] * 6, take, segs=5, n=6, occlude=False, name='hone')
    for R in (3.4, 6.6):
        r.tube([(R * math.cos(a), 6.6 * (1 - R / 10.5) ** .86 - .36, R * math.sin(a)) for a in np.linspace(0, math.tau, 20)], .17, take, segs=4, n=30, occlude=False, name='wa')
    r.tube([((10.45 - kake(a)) * math.cos(a), 6.6 * max(0, 1 - (10.45 - kake(a)) / 10.5) ** .86 - .05, (10.45 - kake(a)) * math.sin(a)) for a in np.linspace(1.35, .6 + math.tau - .75, 44)], .34, base(.50, SUGE) + suge(), segs=6, n=80, name='huti')
    r.lathe([(.05, .75), (.55, .55), (.85, .1), (.7, -.2), (.05, -.25)], base(.42, SUGE), center=(0, 6.75, 0), segs=9, name='itadaki')
    o = rope((0x3A0C0A, 0x9A2A20, 0xE07A60), pitch=.7, tone=.5)
    r.tube([(5.8, 2.2, 0), (6.6, -.8, 1.4), (4.6, -2.3, 2.8), (1.2, -1.9, 3.3)], [.26, .26, .24, .10], o, segs=5, n=12, name='himo')
    r.tube([(-5.8, 2.2, 0), (-6.0, .2, 1.0), (-5.0, -.9, 2.4)], [.26, .25, .09], o, segs=5, n=8, name='himo')
    return m


def mijin_tama():
    """火薬玉。渋紙を貼り重ねた黒い玉に、麻縄の十文字と短い導火線。原点は真ん中、半径 2.4px"""
    m = Model('jutsu/mijin_tama', density=8, seed=297, max_size=512)
    r = m.bone('root', None, (0, 0, 0))

    @layer
    def kami(c):
        a = np.arctan2(c.P[..., 2], c.P[..., 0])
        c.tone += .10 * (np.sin(a * 5 + c.P[..., 1] * 1.6) > .3) + .12 * (c.n3(.5, 3, 2) - .5)
        c.fill((0x6A1410, 0xB8321E, 0xF07A50), (np.abs(c.P[..., 1]) < .62) & (np.sin(a * 12) > -.2) & (c.P[..., 2] < 0), .55)

    r.lathe([(2.4 * math.sin(math.pi * i / 14) + .02, 2.4 * math.cos(math.pi * i / 14)) for i in range(15)], base(.34, (0x0C0A0E, 0x2C2830, 0x6A6470)) + kami(), segs=22, name='tama')
    o = rope((0x4A3A1C, 0xA88C54, 0xE8D49C), pitch=.6, tone=.55)
    r.torus((0, 0, 0), 2.45, .22, o, axis='x', segs=22, ring=5, name='nawa')
    r.torus((0, 0, 0), 2.45, .22, o, axis='z', segs=22, ring=5, name='nawa')
    r.lathe([(.05, .35), (.55, .25), (.62, -.1), (.05, -.2)], o, center=(0, 2.6, 0), segs=8, name='musubi')
    r.tube([(0, 2.7, 0), (.2, 3.5, .1), (.9, 4.1, .1)], [.17, .15, .13], base(.58, (0x3A2A20, 0x8A7460, 0xE0D0B8)), segs=5, n=6, name='hi')
    m.locator('hi', 'root', (.9, 4.1, .1))
    return m


# ================================================================ 巻物納め
@layer
def nisiki(c, seed=0):
    """紺地に金の七宝と、朱の細い縁"""
    a = np.arctan2(c.P[..., 2], c.P[..., 0]) * 2.6
    y = c.P[..., 1] * 1.0
    k = 2.7
    u, v = (a / k) % 1 - .5, (y / k) % 1 - .5
    d1 = np.abs(np.hypot(u, v) - .5)
    d2 = np.abs(np.hypot(np.abs(u) - .5, np.abs(v) - .5) - .5)
    c.fill((0x6A4210, 0xCC9834, 0xFFE89A), np.minimum(d1, d2) < .055, .62)
    c.tone += .06 * (c.n3(.3, 4 + seed, 1) - .5)


KAMI_ = (0x9A8A68, 0xE4D8B8, 0xFFFAE8)


def maki_jiku():
    """ひらいた巻物の端の巻き。立てて使う。原点は真ん中、高さ 18px（軸先まで 21.6px）、巻きの半径 1.5px"""
    m = Model('jutsu/maki_jiku', density=8, seed=301, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    r.lathe([(1.5, 9.0), (1.62, 8.4), (1.62, -8.4), (1.5, -9.0)], base(.52, (0x0C1636, 0x20386E, 0x4E72B4)) + nisiki(), segs=20, name='maki')
    for q in (-1, 1):
        # 小口: 紙の渦
        r.lathe([(.05, 9.02), (1.5, 9.0)] if q > 0 else [(1.5, -9.0), (.05, -9.02)], base(.66, KAMI_) + by(lambda x, y, z: .16 * np.sin(np.hypot(x, z) * 17 + np.arctan2(z, x))), segs=20, name='koguti')
        z = [(.62, 9.0), (.62, 9.6), (.98, 9.8), (1.12, 10.3), (.98, 10.8), (.55, 11.0), (.05, 11.05)]
        r.lathe([(a, b) for a, b in z[::-1]] if q > 0 else [(a, -b) for a, b in z], base(.40, (0x3A0808, 0x9A1C16, 0xF0745C)) + by(lambda x, y, z: .30 * (np.abs(np.abs(y) - 10.3) < .16)), segs=14, name='jikusaki')
        r.torus((0, 8.55 * q, 0), 1.60, .13, gold(tone=.62, seed=3), axis='y', segs=20, ring=5, name='kin')
    return m


def maki_tojita():
    """巻いて紐を結んだ巻物。横に寝かせる（長さは X 方向 10px、半径 1.75px）。原点は真ん中"""
    m = Model('jutsu/maki_tojita', density=10, seed=303, max_size=512)
    r = m.bone('root', None, (0, 0, 0))

    @layer
    def nis(c):
        a = np.arctan2(c.P[..., 2], c.P[..., 1]) * 2.9
        x = c.P[..., 0]
        k = 2.7
        u, v = (a / k) % 1 - .5, (x / k) % 1 - .5
        d = np.minimum(np.abs(np.hypot(u, v) - .5), np.abs(np.hypot(np.abs(u) - .5, np.abs(v) - .5) - .5))
        c.fill((0x6A4210, 0xCC9834, 0xFFE89A), (d < .055) & (np.abs(x) < 4.5), .62)

    r.lathe([(1.6, 5.0), (1.78, 4.6), (1.78, -4.6), (1.6, -5.0)], base(.52, (0x0C1636, 0x20386E, 0x4E72B4)) + nis(), axis='x', segs=18, name='maki')
    for q in (-1, 1):
        z = [(1.6, 5.0), (.6, 5.05), (.6, 5.6), (.95, 5.8), (1.05, 6.2), (.9, 6.7), (.05, 6.85)]
        r.lathe([(a, b) for a, b in z[::-1]] if q > 0 else [(a, -b) for a, b in z], base(.42, (0x3A0808, 0x9A1C16, 0xF0745C)), axis='x', segs=12, name='jikusaki')
    # 題簽と、朱の紐
    r.surface([[(x, 1.84 * math.cos(a), 1.84 * math.sin(a)) for x in (-3.8, 1.6)] for a in np.linspace(-.42, .42, 5)], paper(KAMI_, tone=.72, seed=2), two_sided=True, occlude=False, name='daisen')
    for a in ([(-3.2, 1.90, -.3), (-2.4, 1.92, .25), (-1.9, 1.92, -.2)], [(-1.5, 1.92, .3), (-1.1, 1.92, -.35), (-.5, 1.92, .1)], [(-.1, 1.92, -.3), (.4, 1.92, .3), (1.0, 1.92, .05)]):
        r.tube(a, .10, base(.1, (0x0A0A10, 0x1C1C24, 0x3A3A44)), segs=4, n=6, occlude=False, name='moji')
    o = rope((0x5A0A0A, 0xC02A1E, 0xF88468), pitch=.6, tone=.55)
    for x in (2.55, 3.0):
        r.torus((x, 0, 0), 1.86, .20, o, axis='x', segs=18, ring=5, name='himo')
    r.lathe([(.05, .4), (.42, .28), (.5, 0), (.42, -.28), (.05, -.4)], o, center=(2.8, 2.05, 0), segs=8, name='musubi')
    for q in (-1, 1):
        r.tube([(2.8, 2.1, 0), (2.8 + .3 * q, 2.6, 1.0 * q), (2.8, 2.15, 1.5 * q), (2.8, 2.05, .2 * q)], .14, o, segs=5, n=8, name='wa')
        r.tube([(2.8, 2.0, .1 * q), (3.2, 1.2, 1.9 * q), (3.3, -.6, 2.3 * q)], [.15, .15, .22], o, segs=5, n=7, name='o')
    return m


# ================================================================ 糸車
def ito_wa():
    """糸車の骨組み。上下二つの輪（外径 34px）と八本の輻、輪をつなぐ八本の糸掛け棒。真ん中は人が立つので、轂は輪だけ。原点は足もと、回転軸は Y。下の輪 y=6.7 上の輪 y=28.5"""
    m = Model('jutsu/ito_wa', density=4, seed=311, max_size=1024)
    r = m.bone('root', None, (0, 0, 0))
    ki = lambda ax, sd: wood((0x2A1A10, 0x7A5430, 0xD0A46C), axis=ax, tone=.54, seed=sd, grain=1.1)
    for y, sd in ((6.7, 3), (28.5, 7)):
        g = r
        n = 48
        for q, (r0, r1, h) in enumerate(((31.0, 34.0, 1.3), (6.2, 7.6, 1.0))):
            g.surface([[(R * math.cos(math.tau * i / n), y + yy, R * math.sin(math.tau * i / n)) for i in range(n + 1)] for R, yy in ((r0, -h), (r1, -h), (r1, h), (r0, h), (r0, -h))][::-1], ki('x', sd + q), two_sided=False, name='wa')
        for i in range(8):
            a = math.tau * i / 8
            c, s = math.cos(a), math.sin(a)
            g.tube([(R * c, y, R * s) for R in (7.0, 12, 20, 31.5)], [.95, 1.25, 1.05, .85], ki('x', sd + 10 + i), segs=7, n=6, name='ya')
            g.torus((12.4 * c, y, 12.4 * s), 1.35, .22, base(.60, (0x4A2A0C, 0xB07A28, 0xF4D88C)), axis='x', segs=9, ring=4, name='kazari') if i % 2 == 0 else None
    for i in range(8):
        a = math.tau * (i + .5) / 8
        c, s = math.cos(a), math.sin(a)
        r.tube([(32.6 * c, y, 32.6 * s) for y in (4.6, 12, 22, 30.6)], [.7, .85, .85, .7], ki('y', 30 + i), segs=7, n=5, name='bou')
        for y in (4.6, 30.6):
            r.lathe([(.05, 1.1), (.8, .75), (1.1, 0), (.8, -.75), (.05, -1.1)], base(.42, (0x3A0A0A, 0x9A2018, 0xF07858)), center=(32.6 * c, y, 32.6 * s), segs=9, name='tama')
    return m


# ================================================================ 経絡断ち: 体の中の灯
def kei_hi():
    """小さな丸提灯。原点は真ん中、紙の半径 1.75px、上下の口輪まで 4.4px。中の火は別に描く"""
    m = Model('jutsu/kei_hi', density=11, seed=321, max_size=512)
    r = m.bone('root', None, (0, 0, 0))
    n = 13
    P = []
    for i in range(n * 2 + 1):
        a = math.pi * (.13 + .74 * i / (n * 2))
        P.append(((1.75 if i % 2 else 1.60) * math.sin(a), 1.72 * math.cos(a)))

    @layer
    def hone(c):
        """竹の骨と、和紙の継ぎ目、墨の三つの点"""
        y, a = c.P[..., 1], np.arctan2(c.P[..., 2], c.P[..., 0])
        c.tone += .16 * np.sin(y * 11.5) + .05 * np.sin(a * 8) - .10 * (np.abs(((a * 8 / math.tau) % 1) - .5) > .46)
        c.tone += .10 * (1 - np.abs(y) / 1.7)
        for q in range(3):
            t = -math.pi / 2 + math.tau * q / 3
            d = np.hypot((a - t + math.pi) % math.tau - math.pi, y * .62)
            c.fill((0x3A0A08, 0x8A1C14, 0xC8402C), d < .24, .5)

    r.lathe(P, base(.66, (0xC87A20, 0xF6C860, 0xFFF6D0)) + hone(), segs=18, name='kami')
    for q in (-1, 1):
        z = [(.05, 1.55), (.82, 1.55), (.92, 1.70), (.92, 2.05), (.78, 2.20), (.05, 2.20)]
        r.lathe([(a, b) for a, b in z[::-1]] if q > 0 else [(a, -b) for a, b in z], base(.24, (0x07050A, 0x1E161C, 0x5A4A48)) + by(lambda x, y, z: .3 * (np.abs(np.abs(y) - 1.88) < .07)), segs=14, name='wa')
    o = rope((0x5A0A0A, 0xC02A1E, 0xF88468), pitch=.5, tone=.55)
    r.tube([(0, 2.2, 0), (.05, 2.9, 0)], .13, o, segs=5, n=3, name='o')
    r.tube([(0, -2.2, 0), (.04, -2.7, 0), (0, -3.5, .03)], [.12, .24, .08], o, segs=5, n=5, name='husa')
    return m


# ================================================================ 空蝉: 着物を着た丸太と、蝉
_HE = {}


def henohe():
    """へのへのもへじ。筆の字を顔の形に並べた一枚（1=墨）。縦 128 横 112"""
    if 'a' not in _HE:
        from PIL import Image, ImageDraw, ImageFont
        q = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../../src/main/resources/assets/ninkai/font/fude.ttf')
        im = Image.new('L', (448, 512), 0)
        d = ImageDraw.Draw(im)
        for ch, x, y, z, a in (('へ', 140, 92, 168, 6), ('へ', 306, 92, 168, -6), ('の', 146, 176, 138, 0), ('の', 300, 176, 138, 0), ('も', 224, 270, 150, 0), ('へ', 224, 376, 190, 0)):
            t = Image.new('L', (260, 260), 0)
            ImageDraw.Draw(t).text((130, 130), ch, font=ImageFont.truetype(q, z), fill=255, stroke_width=5, stroke_fill=255, anchor='mm')
            t = t.rotate(a, Image.BICUBIC)
            im.paste(255, (x - 130, y - 130), t)
        # 「じ」が顔の輪郭になる。頬から顎へひと筆、右の額に濁点
        P_ = [(44, 30, 9), (36, 150, 13), (38, 290, 15), (66, 400, 16), (130, 468, 18), (220, 490, 17), (310, 466, 14), (372, 408, 9), (398, 350, 4)]
        for (x0, y0, r0), (x1, y1, r1) in zip(P_, P_[1:]):
            for k in np.linspace(0, 1, 60):
                x, y, r = x0 + (x1 - x0) * k, y0 + (y1 - y0) * k, r0 + (r1 - r0) * k
                d.ellipse((x - r, y - r, x + r, y + r), fill=255)
        for x0, y0 in ((388, 36), (420, 74)):
            for k in np.linspace(0, 1, 30):
                x, y, r = x0 - 10 + 22 * k, y0 + 40 * k, 5 + 9 * k
                d.ellipse((x - r, y - r, x + r, y + r), fill=255)
        _HE['a'] = np.array(im.resize((112, 128), Image.LANCZOS), float) / 255
    return _HE['a']


def utsusemi_maruta():
    """人の丈ほどの丸太。藍の上着を着せ、赤い帯で締め、顔の所にへのへのもへじの紙。斜めにひと太刀の跡。原点は真ん中、上下 12px"""
    m = Model('jutsu/utsusemi_maruta', density=4, seed=341, max_size=1024)
    r = m.bone('root', None, (0, 0, 0))
    n = 22
    KIZU = lambda x, y: y - 1.6 - .78 * x                       # 太刀筋。左上から右下へ
    fu = np.random.default_rng(7).uniform(-1, 1, 64)

    def hankei(a, y):
        k = .16 * math.sin(a * 5 + .3 * y) + .12 * math.sin(a * 11 + 2) + .10 * fu[int(a * 9) % 64]
        if y < -9:
            k += .12 * (-9 - y) * (1 + .6 * math.sin(a * 3 + 1))         # 根もとは少し張る
        z = -math.sin(a)
        if z > -.1:
            k -= 1.15 * max(0, 1 - abs(KIZU(4 * math.cos(a), y)) / .62) * min(1, z + .5)
        return 4.15 + k

    @layer
    def kawa_(c):
        x, y, z = c.P[..., 0], c.P[..., 1], c.P[..., 2]
        a = np.arctan2(z, x)
        k = (fbm(np.stack([a * 3.2, y * .14, a * 0], -1), 1, 5, 3) * 5) % 1
        c.base((0x1A100C, 0x553A28, 0xA67E58), .46)
        c.tone += (np.abs(k - .5) - .25) * .95 + .10 * (c.n3(1.2, 4, 2) - .5)
        c.tone[k < .10] -= .20
        c.fill((0x1C3A16, 0x4F8232, 0xA6CC5A), (c.n3(1.9, 9, 2) > .66) & (y < -3), .5)
        q = np.abs(y - 1.6 - .78 * x)
        f = z < .6
        c.fill((0x8A5A2C, 0xE0B070, 0xFFF0C8), f & (q < .74), np.clip(.92 - .55 * q + .12 * np.sin(x * 7), 0, 1))
        c.fill((0x1A0C06, 0x3A2010, 0x6A4424), f & (q < .13), .2)
        c.edge = .6

    @layer
    def kiri_(c):
        x, z = c.P[..., 0], c.P[..., 2]
        a = np.arctan2(z, x)
        d = np.hypot(x, z) / 4.2 + (c.n3(1.4, 3, 1) - .5) * .10
        c.base((0x7A4A22, 0xD09A58, 0xFFE4A8), .62)
        c.tone += np.where((d * 6.0) % 1 < .32, -.26, .05)
        c.fill((0x2A170C, 0x4A2C18, 0x6A4628), (np.abs(np.sin(a * 2.5 + 1)) > .985) & (d > .12), .3)
        c.fill((0x1A100C, 0x4C3422, 0x86623E), d > .93, .42)

    ys = [-12, -11.2, -10, -8, -5, -2, -.6, .2, .8, 1.4, 2.0, 2.6, 3.4, 4.6, 6.4, 8.6, 10.4, 11.6, 12]
    g = []
    for y in ys[::-1]:
        e = .28 if abs(y) == 12 else 0
        g.append([((hankei(math.tau * (i % n) / n, y) - e) * math.cos(-math.tau * i / n), y, (hankei(math.tau * (i % n) / n, y) - e) * math.sin(-math.tau * i / n)) for i in range(n + 1)])
    r.surface(g, kawa_(), two_sided=False, name='miki')
    for q in (1, -1):
        ring = lambda R, up: [((hankei(math.tau * (i % n) / n, 12 * q) - .28) * R * math.cos(-math.tau * i / n * q), 12 * q + up, (hankei(math.tau * (i % n) / n, 12 * q) - .28) * R * math.sin(-math.tau * i / n * q)) for i in range(n + 1)]
        r.surface([ring(.02, .10 * q), ring(.5, .10 * q), ring(1, 0)], kiri_(), two_sided=False, name='koguchi')
    # 切り落とした枝の跡、二つ
    for a, y, L in ((.5, 8.2, 2.6), (2.7, -7.6, 1.7)):
        u = np.array([math.cos(a), .42, math.sin(a)])
        p0 = np.array([3.4 * math.cos(a), y, 3.4 * math.sin(a)])
        r.tube([tuple(p0), tuple(p0 + u * L * .6), tuple(p0 + u * L)], [1.25, .98, .92], kawa_(), segs=8, n=4, cap=False, name='eda')
        c0 = p0 + u * L
        t = np.cross(u, (0, 1, 0)); t /= np.linalg.norm(t); w = np.cross(t, u / np.linalg.norm(u))
        r.surface([[tuple(c0 + (t * math.cos(b) + w * math.sin(b)) * R) for b in np.linspace(0, math.tau, 9)] for R in (.02, .92)], base(.66, (0x7A4A22, 0xD09A58, 0xFFE4A8)), name='eda_kuchi')

    # ---- 上着: 藍の木綿、白い衿、裾のほつれ
    @layer
    def hanten(c):
        x, y, z = c.P[..., 0], c.P[..., 1], c.P[..., 2]
        a = np.arctan2(z, x)
        c.base((0x0A1026, 0x243A70, 0x6C90C8), .50)
        c.tone += .13 * np.sin(a * 9 + .5 * np.sin(y * .7)) + .05 * np.sin(y * 9) * np.sin(a * 60)
        # 麻の葉の刺し子
        u, v = a * 4.6, y
        for t in (0, math.pi / 3, -math.pi / 3):
            h = (u * math.cos(t) + v * math.sin(t)) / 2.1
            c.fill((0x6C86B4, 0xB8CCE8, 0xF4FAFF), (np.abs(h % 1 - .5) < .055) & (((u * -math.sin(t) + v * math.cos(t)) * 3.1) % 1 < .62), .52)
        eri = np.abs(np.abs(x) - 1.35 - .10 * (y + 8)) < .62
        c.fill((0x5A5048, 0xD8CCB4, 0xFFFBEC), (z < -1) & eri & (y > -7.6), .70)
        hotu = -7.6 + .8 * np.sin(a * 13) * np.sin(a * 5 + 1)
        c.a[y < hotu] = 0
        c.a[(z < .8) & (np.abs(y - 1.6 - .78 * x) < .42 + .16 * np.sin(x * 9))] = 0
        c.a[(z < -1) & (np.abs(x) < 1.35 + .10 * (y + 8) - .62)] = 0
        c.edge = .5

    G = []
    for j, y in enumerate((5.6, 5.0, 3.2, 1.2, -.6, -2.2, -2.9, -3.6, -5.2, -7.0, -8.6)):
        R = (4.55, 4.95, 5.05, 5.0, 4.85, 4.62, 4.55, 4.75, 5.35, 6.0, 6.5)[j]
        G.append([((R + (.16 + .05 * j) * math.sin(math.tau * i / 30 * 7 + j * .2) * min(1, j / 4)) * math.cos(-math.tau * i / 30), y, (R + (.16 + .05 * j) * math.sin(math.tau * i / 30 * 7 + j * .2) * min(1, j / 4)) * math.sin(-math.tau * i / 30)) for i in range(31)])
    r.surface(G, hanten(), occlude=False, name='uwagi')
    # 帯
    r.lathe([(4.70, -3.7), (4.95, -3.3), (4.95, -2.3), (4.70, -1.9)], rope((0x4A0A0A, 0xB8281C, 0xF48468), pitch=1.1, tone=.55), segs=22, occlude=False, name='obi')
    o = rope((0x4A0A0A, 0xB8281C, 0xF48468), pitch=.8, tone=.55)
    r.tube([(.6, -2.6, -5.0), (2.0, -1.6, -5.9), (2.6, -2.8, -5.8), (.9, -2.9, -5.2)], .36, o, segs=6, n=12, occlude=False, name='obi')
    r.tube([(-.4, -2.6, -5.0), (-1.9, -1.8, -5.8), (-2.2, -3.0, -5.6), (-.6, -2.9, -5.2)], .36, o, segs=6, n=12, occlude=False, name='obi')
    for k, L in ((1, 5.0), (-1, 4.0)):
        r.tube([(.3 * k, -2.9, -5.2), (1.1 * k, -4.6, -5.9), (1.5 * k, -2.9 - L, -6.4)], [.34, .32, .22], o, segs=6, n=8, occlude=False, name='obi')
    # 空っぽの袖。両側に垂れる
    for k, nm in ((1, 'sode_r'), (-1, 'sode_l')):
        b = m.bone(nm, 'root', (4.6 * k, 4.6, 0))

        @layer
        def sode(c, k=k):
            y = c.P[..., 1]
            c.base((0x0A1026, 0x243A70, 0x6C90C8), .46)
            c.tone += .16 * np.sin(c.P[..., 2] * 2.6 + y * .5) + .04 * np.sin(y * 9)
            c.fill((0x5A5048, 0xD8CCB4, 0xFFFBEC), y < -5.4, .62)
            c.a[y < -6.4 + .35 * np.sin(c.P[..., 2] * 6)] = 0

        q = []
        for j, (t, w, d) in enumerate(((0, 1.5, .9), (.25, 2.0, .9), (.55, 2.5, .8), (.85, 3.0, .75), (1.0, 3.2, .8))):
            cx, cy = (4.5 + 2.3 * math.sin(t * 1.5)) * k, 4.7 - 11.4 * t
            q.append([(cx + d * math.cos(a) * k, cy + .25 * math.sin(a * 2), w * math.sin(a)) for a in np.linspace(0, math.tau, 13)])
        b.surface(q, sode(), occlude=False, name='sode')

    # 顔の紙
    HE = henohe()

    @layer
    def kao(c):
        x, y = c.P[..., 0], c.P[..., 1]
        u, v = (x / 5.4 + .5), (9.9 - y) / 6.4
        c.base((0x8A7A5C, 0xE4D8B8, 0xFFFCEC), .72)
        c.tone += .07 * (c.n3(.8, 3, 2) - .5) - .10 * (np.abs(v * 4 % 1 - .5) < .03)
        # 正面から見て右左が合うように、-Z の面では x を返す
        i, j = np.clip((v * 128).astype(int), 0, 127), np.clip(((1 - u) * 112).astype(int), 0, 111)
        c.fill((0x08060A, 0x1A161C, 0x4A444C), HE[i, j] > .42, .34)
        c.a[(u < .03) | (u > .97)] = 0
        c.edge = .3

    r.surface([[(-2.7 + 5.4 * i / 8, 9.9 - 6.4 * j / 5, -math.sqrt(max(0, 4.75 ** 2 - (-2.7 + 5.4 * i / 8) ** 2)) - (.35 * (j / 5) ** 2)) for i in range(9)][::-1] for j in range(6)], kao(), occlude=False, density=14, name='kao')
    r.box((-.35, 9.2, -5.35), (.35, 9.9, -4.6), base(.5, (0x2A2A30, 0x6A6A74, 0xD0D0DA)), name='kugi')
    return m


def utsusemi_semi():
    """にいにい蝉ほどの小さな蝉。原点は胸、頭は -Z。翅は二枚ずつ、別の骨"""
    m = Model('jutsu/utsusemi_semi', density=16, seed=351, max_size=512)
    r = m.bone('root', None, (0, 0, 0))

    @layer
    def dou(c):
        x, y, z = c.P[..., 0], c.P[..., 1], c.P[..., 2]
        c.base((0x120C08, 0x4A3A20, 0xA8925A), .46)
        c.fill((0x1A3410, 0x5A8A34, 0xC0E080), (c.n3(.35, 3, 2) > .52) & (z < .8), .52)
        c.tone += .20 * (((z * 3.0) % 1) < .30) * (z > .6) - .25 * (y < -.25)
        c.fill((0x0A0806, 0x1E1810, 0x4A4030), (np.abs(x) < .10) & (z < .4) & (y > 0), .4)
        c.edge = .4

    r.tube([(0, 0, -1.55), (0, .05, -1.15), (0, .08, -.4), (0, .05, .3), (0, -.02, 1.1), (0, -.10, 1.9)], [.42, .64, .72, .66, .50, .10], dou(), segs=12, n=14, squash=.86, name='dou')
    for k in (-1, 1):
        r.lathe([(.02, .24), (.17, .17), (.24, 0), (.17, -.17), (.02, -.24)], base(.6, (0x3A0A06, 0xA83418, 0xFFB890)), center=(.56 * k, .16, -1.42), segs=8, name='me')
        for j, (z0, d) in enumerate(((-.9, -.5), (-.3, .1), (.2, .7))):
            r.tube([(.45 * k, -.40, z0), (.85 * k, -.62, z0 + d * .5), (.72 * k, -1.02, z0 + d)], [.08, .07, .04], base(.4, (0x120C08, 0x4A3A20, 0xA8925A)), segs=4, n=4, name='asi')

    @layer
    def hane(c, L=3.0):
        u, v = c.U, c.V
        c.base((0x9A8450, 0xE8D8A0, 0xFFFFF0), .80)
        w = np.minimum(np.abs((u * 3.2 + v * 1.1) % 1 - .5), np.abs((v * 4.2 - u * .8) % 1 - .5))
        e = np.minimum(np.minimum(u, 1 - u) * 1.0, np.minimum(v, 1 - v) * 1.6)
        k = (w < .065) | (e < .07)
        c.a[~k] = .34
        c.fill((0x1E1408, 0x5A4420, 0xA88C50), k, .5)
        c.edge = 0

    for k, nm in ((1, 'hane_r'), (-1, 'hane_l')):
        b = m.bone(nm, 'root', (.42 * k, .46, -.55))
        for (z0, z1, W, y) in ((-.75, 3.1, 1.55, .50), (-.35, 2.0, 1.15, .42)):
            g = []
            for j in range(9):
                t = j / 8
                w = W * math.sin(math.pi * min(1, .16 + .86 * t) ** .8)
                z = z0 + (z1 - z0) * t
                g.append([((.36 + .10 * t + w * i / 3) * k, y - .16 * i / 3 - .10 * t, z + .12 * i) for i in range(4)][::k])
            b.surface(g, hane(), occlude=False, name='hane')
    return m


BEASTS = {
    'utsusemi_maruta': (utsusemi_maruta, lambda: [], None, IRO),
    'utsusemi_semi': (utsusemi_semi, lambda: [], None, IRO),
    'kei_hi': (kei_hi, lambda: [], None, IRO),
    'ito_wa': (ito_wa, lambda: [], None, IRO),
    'maki_jiku': (maki_jiku, lambda: [], None, IRO),
    'maki_tojita': (maki_tojita, lambda: [], None, IRO),
    'mijin_kasa': (mijin_kasa, lambda: [], None, IRO),
    'mijin_tama': (mijin_tama, lambda: [], None, IRO),
    'shirube': (shirube, shirube_clips, None, IRO),
    'hakomakura': (hakomakura, lambda: [], None, IRO),
    'makurakozou': (komakura, kozou_ugoki, None, IRO),
    'sakasaido': (sakasaido, ido_ugoki, None, IRO),
    'turube': (turube, lambda: [], None, IRO),
    'kusari_wa': (kusari_wa, lambda: [], None, IRO),
    'kusari_kasira': (kusari_kasira, lambda: [], None, IRO),
    'andon': (andon, lambda: [], None, IRO),
    'andon_kami': (andon_kami, lambda: [], None, IRO),
    'kage_onna': (kage_onna, lambda: [], None, IRO),
    'kijo': (kijo, kijo_ugoki, None, IRO),
    'iwaita': (iwaita, lambda: [], None, IRO),
    'tubute': (tubute, lambda: [], None, IRO),
    'hasu': (hasu, hasu_clips, None, IRO),
    'ohgama': (ohgama, ohgama_clips, None, IRO),
    'zan_ude': (zan_ude, lambda: [], None, IRO),
    'kekkai_hasira': (kekkai_hasira, lambda: [], None, IRO),
    'nawa_fusi': (nawa_fusi, lambda: [], None, IRO),
    'kekkai_suzu': (kekkai_suzu, lambda: [], None, IRO),
    'tetuzan': (tetuzan, lambda: [], None, IRO),
    'tetuzan_ko': (tetuzan_ko, lambda: [], None, IRO),
}
if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.main(sys.argv[1:])
