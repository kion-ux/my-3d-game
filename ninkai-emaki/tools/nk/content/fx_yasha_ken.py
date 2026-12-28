"""硯海の「山水」で地から立つ三つの山 yasha/yama_a・yama_b・yama_c。紙に描いた水墨の山が、そのまま厚みを持って立ち上がった物。

    python3 tools/nk/content/fx_yasha_ken.py [yama_a …] [--view 出力先] [--quick]

原点は麓の真ん中。16 = 1 ブロック（高さは五つ半ほど）。横一文字で断たれるので、斜めの面で上下に分けてある:
骨 shita=麓 ue=頂（滑り落ちる方）。松と小さな祠は ue に付く。locator は kiri（断ち口の真ん中）。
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
from nk.mathx import fbm, noise  # noqa: E402
from nk.model import Model, V  # noqa: E402
from nk.paint import flat, layer  # noqa: E402

TAU = 2 * math.pi
SUMI = (0x0B0A10, 0x77747E, 0xF6F1E4)                                      # 濃墨・薄墨・紙の白
KOIZUMI = (0x050408, 0x16141C, 0x4A4654)
MATSU = (0x060609, 0x1C1B22, 0x5C5964)
SHU = (0x5A0E10, 0xB4261E, 0xF0704A)


@layer
def sumi_iwa(c, seed=0, top=88., foot=0.):
    """水墨の岩。頂と稜は濃く、麓は霧で紙の白に抜ける。皴の筆が、谷へ向かって落ちる"""
    c.base(SUMI, .74)
    p = c.P
    s = c.seed_mat + seed
    u = np.clip((p[..., 1] - foot) / (top - foot), 0, 1)
    c.tone = .97 - .46 * u ** 1.3 + (fbm(p * np.array([.05, .035, .05]), 1, s, 3) - .5) * .42 * (.35 + u)
    w = p + (np.stack([noise(p * .10, 1, s + 1), noise(p * .10, 1, s + 2), noise(p * .10, 1, s + 3)], -1) - .5) * 9
    a = noise(w * np.array([.30, .045, .30]), 1, s + 11)                     # 披麻皴
    b = noise(w * np.array([.62, .085, .62]), 1, s + 12)
    k = .30 + .70 * u
    c.tone = np.where(np.abs(a - .5) < .030 + .030 * u, c.tone - .52 * k, c.tone)
    c.tone = np.where(np.abs(b - .5) < .034, c.tone - .26 * k, c.tone)
    g = noise(p * np.array([.42, .30, .42]), 1, s + 21)                      # 点苔
    c.tone = np.where(g > .905 - .055 * u, .08, c.tone)
    d = noise(p * 1.4, 1, s + 31)                                            # 掠れ
    c.tone += (d - .5) * .12
    c.edge = 1.0


@layer
def kirikuchi(c, seed=0):
    """断ち口。紙の白に、墨の筋が年輪のように入る"""
    c.base(SUMI, .93)
    p = c.P
    n = noise(p * .12, 1, c.seed_mat + seed)
    d = np.hypot(p[..., 0], p[..., 2]) + 7 * (n - .5)
    c.tone = np.where(np.sin(d * .92) > .86, c.tone - .44, c.tone)
    c.tone += (noise(p * .7, 1, c.seed_mat + 5) - .5) * .14


@layer
def ha(c, seed=0):
    c.base(MATSU, .40)
    n = noise(c.P * np.array([1.6, .8, 1.6]), 1, c.seed_mat + seed)
    c.tone += (n - .5) * .7 + .25 * np.clip(c.N[..., 1], -1, 1)
    e = np.minimum(np.minimum(c.U, 1 - c.U), np.minimum(c.V, 1 - c.V))
    c.a = np.where(e < .02 + .16 * noise(c.P * 1.9, 1, c.seed_mat + 7), 0., c.a)


def hashira(m, sb, ub, cx, cz, r, h, seed, cut, foot=1.35):
    """一本の岩の柱。cut(x,z)=断たれる高さ"""
    rnd = np.random.RandomState(seed)
    ph = rnd.rand(6) * TAU
    N = 22

    def R(u, a):
        """u=高さの割合。上は丸く閉じ、裾は広がる"""
        k = (1 - max(0, (u - .80) / .20) ** 2.2) ** .5 if u > .80 else 1.0
        k *= 1 + (foot - 1) * (1 - min(1, u / .34)) ** 2
        k *= 1 - .16 * u
        q = 1 + .13 * math.sin(3 * a + ph[0] + 2.2 * u) + .08 * math.sin(5 * a + ph[1] - 3 * u) + .055 * math.sin(9 * a + ph[2] + 6 * u)
        q *= 1 + .07 * math.sin(u * 17 + ph[3] + 2 * math.sin(a + ph[4]))
        return max(.02, r * k * q)

    def P(y, a):
        u = min(1, max(0, y / h))
        q = R(u, a)
        lean = 2.4 * math.sin(u * 2.4 + ph[5])
        return (cx + lean + math.sin(a) * q, y, cz + math.cos(a) * q)
    A = [TAU * j / N for j in range(N + 1)]

    def edge(a):
        y = cut(cx, cz)
        for _ in range(5):
            p = P(min(h, y), a)
            y = cut(p[0], p[2])
        return min(h * .999, max(1, y))
    E = [edge(a) for a in A[:-1]]
    E.append(E[0])
    sp = sumi_iwa(seed, 96)
    g = [[P(-3 + (e + 3) * v, a) for a, e in zip(A, E)] for v in np.linspace(0, 1, 9)][::-1]
    sb.surface(np.array(g), sp, two_sided=False, occlude=False, name='iwa')
    if max(E) >= h * .99:
        return
    g = [[P(e + (h - e) * v, a) for a, e in zip(A, E)] for v in np.linspace(0, 1, 11)][::-1]
    ub.surface(np.array(g), sp, two_sided=False, occlude=False, name='iwa')
    ring = [P(e, a) for a, e in zip(A, E)]
    o = tuple(np.mean(np.array(ring[:-1]), 0))
    for b, f in ((sb, 1), (ub, -1)):                                         # 断ち口の蓋
        rr = ring if f > 0 else ring[::-1]
        b.surface(np.array([[o] * (N + 1), [tuple((np.array(q) + np.array(o)) / 2) for q in rr], rr]), kirikuchi(seed), two_sided=True, occlude=False, name='kiri')


def matsu(b, o, s, seed, lean=(.5, .1)):
    """岩に生えた松"""
    r = np.random.RandomState(seed)
    p, d = V(*o), V(lean[0], 1, lean[1])
    P = [tuple(p)]
    for i in range(6):
        d = d + V((r.rand() - .5) * .9 - d[0] * .35, .14, (r.rand() - .5) * .9 - d[2] * .35)
        d /= np.linalg.norm(d)
        p = p + d * s * .19
        P.append(tuple(p))
    b.tube(P, [s * .052, s * .046, s * .040, s * .032, s * .024, s * .016, s * .006], flat(KOIZUMI, .55), segs=6, n=9, name='miki')
    for i, l in ((2, .62), (3, .74), (4, .62), (5, .52), (6, .40)):
        a = r.rand() * TAU
        for k in range(1 if i == 6 else 2):
            a += 2.6 + r.rand()
            q = V(*P[i])
            e = q + V(math.cos(a), .08, math.sin(a)) * s * l * (.42 if i < 6 else .02)
            if i < 6:
                b.tube([tuple(q), tuple((q + e) / 2 + V(0, -s * .02, 0)), tuple(e)], [s * .018, s * .013, s * .008], flat(KOIZUMI, .5), segs=4, n=3, name='eda')
            w = s * l * .44
            for j in range(3):                                               # 葉の棚: 傾けた三枚
                t = a + j * 1.05
                x, z = V(math.cos(t), (r.rand() - .5) * .28, math.sin(t)), V(-math.sin(t), (r.rand() - .5) * .28, math.cos(t))
                c = e + V(0, s * (.02 + .035 * j), 0)
                g = [[tuple(c + x * w * u * (1 - .10 * j) + z * w * .74 * v * (1 - .10 * j) + V(0, s * .055 * (1 - u * u) * (1 - v * v), 0)) for u in (-1, -.5, 0, .5, 1)] for v in (-1, -.4, .4, 1)]
                b.surface(np.array(g), ha(seed + j), two_sided=True, smooth=False, name='ha')


def hokora(b, o, s):
    """頂の、朱の小さな祠"""
    x, y, z = o
    b.box((x - s, y - s * .4, z - s * .8), (x + s, y + s * .1, z + s * .8), flat(SUMI, .55), name='dai')
    for i in (-1, 1):
        for k in (-1, 1):
            b.box((x + i * s * .72 - s * .1, y, z + k * s * .5 - s * .1), (x + i * s * .72 + s * .1, y + s * 1.25, z + k * s * .5 + s * .1), flat(SHU, .55), name='hashira')
    b.box((x - s * .55, y, z - s * .4), (x + s * .55, y + s * 1.2, z + s * .4), flat(SUMI, .80), name='ita')
    g = [[(x + u * s * 1.35, y + s * (1.22 + .85 * (1 - abs(v)) ** 1.5 + .16 * u * u), z + v * s * 1.25) for u in (-1, -.5, 0, .5, 1)] for v in (-1, -.6, -.2, 0, .2, .6, 1)]
    b.surface(np.array(g), flat(KOIZUMI, .5), two_sided=True, name='yane')


def yama(name, seed, pillars, yc, slope, trees, shrine=None):
    m = Model('yasha/' + name, density=1.55, seed=seed, max_size=1024)
    s = m.bone('shita', None, (0, 0, 0))
    u = m.bone('ue', None, (0, yc, 0))
    cut = lambda x, z: yc + slope * x
    for i, (cx, cz, r, h) in enumerate(pillars):
        hashira(m, s, u, cx, cz, r, h, seed * 10 + i, cut)
    for i, (o, k, ln) in enumerate(trees):
        matsu(u if o[1] > cut(o[0], o[2]) else s, o, k, seed * 3 + i, ln)
    if shrine:
        hokora(u, *shrine)
    r = np.random.RandomState(seed)
    for i in range(9):                                                       # 麓の岩
        a, d, q = TAU * (i + r.rand() * .6) / 9, 25 + 6 * r.rand(), 4 + 5 * r.rand()
        x, z = math.cos(a) * d, math.sin(a) * d
        g = [[(x + math.sin(t) * q * w * (1 + .2 * math.sin(3 * t + i)), y * q * 1.1 - 1.5, z + math.cos(t) * q * w * (1 + .2 * math.cos(2 * t + i))) for t in np.linspace(0, TAU, 10)] for y, w in ((1.25, .04), (1.12, .5), (.72, .86), (.2, 1.06), (-.2, 1.1))]
        s.surface(np.array(g), sumi_iwa(seed + i, 26, -4), two_sided=False, occlude=False, name='ishi')
    m.locator('kiri', 'shita', (0, yc, 0))
    return m


def clips(n):
    return lambda: [Moves(n + '/kiru', 40, 'loop', (4, 4)).k(0, ue=(0, 0, 0)).k(30, 'in_quad', ue=(0, 0, -24)).k(40, 'inout_sine', ue=(0, 0, 0))]


YAMA = {
    'yama_a': lambda: yama('yama_a', 41, [(0, 0, 19, 92), (17, 7, 11.5, 60), (-15, 9, 11, 47), (-6, -15, 10, 38)], 41, .24, [((3, 88, 0), 30, (.6, .1)), ((17, 57, 8), 20, (.7, .3)), ((-15, 44, 10), 17, (-.7, .3))]),
    'yama_b': lambda: yama('yama_b', 42, [(-6, 0, 16, 84), (13, -3, 14, 97), (2, 14, 11, 52), (-20, 6, 8.5, 40)], 43, -.22, [((12, 94, -2), 26, (.5, -.2)), ((-8, 80, 0), 24, (-.8, .2)), ((3, 49, 15), 18, (.3, .8))]),
    'yama_c': lambda: yama('yama_c', 43, [(0, 0, 21, 78), (-17, -4, 12, 90), (18, 5, 10.5, 50), (4, 16, 9.5, 36)], 40, .20, [((-18, 87, -4), 27, (-.6, 0)), ((18, 47, 6), 20, (.8, .2)), ((-8, 74, 8), 18, (-.2, .8))], ((6, 77.5, 0), 5.4)),
}
IRO = [0, 0x08070C, .35, 0x4A4654, .7, 0xB8B2AC, 1, 0xFFFDF6]
BEASTS = {k: (f, clips(k), None, IRO) for k, f in YAMA.items()}
if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.main(sys.argv[1:])
