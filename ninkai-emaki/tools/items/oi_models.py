"""笈の鉄心の七つ道具。どれも「柄(te)」と「先(saki)」に分かれ、折れると先の骨を隠して、折れ口(ore)を出す。罅は hibi1〜3。
首に巻いた布の色が、形見の持ち主の色（七つの色は IRO）。
python3 tools/items/oi_models.py [名前…] [--view 絵.png]"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.dirname(HERE))
import buki_models as B  # noqa: E402
from buki_models import *  # noqa: E402,F403
from buki_models import P_, Yaiba, _C, _S  # noqa: E402
from nk.mathx import fbm  # noqa: E402
from nk.model import Model, V  # noqa: E402
from nk.paint import *  # noqa: E402,F403
from nk.paint import layer, ramp  # noqa: E402

TETSU_K = (0x14151B, 0x3C3F4A, 0xA4ABBA)
SABI = (0x2A1610, 0x5E3624, 0xA8704C)
TSUKI = (0x5A78B8, 0xCFE2FF, 0xFFFFFF)
IRO = {'naginata': (0x101C48, 0x2E4E9E, 0x86A6E0), 'masakari': (0x4E3008, 0xC08A24, 0xF4D684), 'yari': (0x5A1230, 0xD2507A, 0xFFBCD0), 'kusari': (0x12301C, 0x3E7E4A, 0xA0D89C),
       'sasumata': (0x34205A, 0x8A68C4, 0xDCC8FF), 'kanabou': (0x5A1C08, 0xD0602A, 0xFFB48A), 'yumi': (0x8E8A84, 0xEFECE4, 0xFFFFFF)}


@layer
def tsukihi(c):
    """罅から洩れる、月の光"""
    c.base(TSUKI, .72)
    c.tone += (c.n3(2.2, 5, 2) - .5) * .3
    c.glow[:] = ramp(TSUKI)(c.tone)
    c.ga[:] = 1


@layer
def tsuchime(c, seed=0, sabi=.60):
    """槌目の残る黒鉄。窪みごとに光が変わり、縁に錆が浮く"""
    c.base(TETSU_K, .46)
    q = c.P * .78
    n = c.n3(.95, 11 + seed, 1)
    k = np.abs(((n * 5) % 1) - .5) * 2
    c.tone += (k - .5) * .36 + (c.n3(3.4, 3 + seed) - .5) * .10
    m = (c.n3(.55, 23 + seed, 2) > sabi) & (k < .55)
    c.fill(SABI, m, None)
    c.edge = 1.6


@layer
def kashinoki(c, r=(0x26140C, 0x5E3A22, 0xB4825A), seed=0):
    """手の脂で黒光りする樫の柄。長い木目と、昔の傷"""
    z, a = c.P[..., 2], np.arctan2(c.P[..., 1], c.P[..., 0])
    n = fbm(np.stack([_C(a) * 1.5, _S(a) * 1.5, z * .09], -1), 1.2, 5 + seed, 2)
    c.base(r, .50)
    c.tone += (n - .5) * .60 + .20 * (np.abs(((n * 6) % 1) - .5) < .09)
    k = (c.n3((4.2, 4.2, .9), 31 + seed) > .84)
    c.tone[k] -= .22
    c.edge = 0


def hibi(m, b, *sets):
    """罅三段。sets=三つの、折れ線の組（点は柄の表から少し浮かせて渡す）"""
    for i, lines in enumerate(sets):
        h = m.bone(f'hibi{i + 1}', b.name, (0, 0, 0))
        for p in lines:
            h.tube(p, [.05] + [.15] * max(1, len(p) - 2) + [.05], tsukihi(), segs=4, n=max(3, len(p) * 2), density=6, smooth=False, name='hibi')


def giza(rnd, z, r, l, n=5, ry=None):
    """柄に沿って走る、ぎざぎざの折れ線"""
    a = rnd.rand() * 6.28
    P = []
    for i in range(n):
        q = a + (rnd.rand() - .5) * 1.3
        P.append((r * 1.05 * _C(q), (ry or r) * 1.05 * _S(q), z + l * (i / (n - 1) - .5)))
        a = q
    return P


def oreguchi(m, b, z, r, mat, ry=None, seed=1):
    """折れ口。ささくれた木か鉄が、先へ尖って残る"""
    h = m.bone('ore', b.name, (0, 0, z))
    rnd = np.random.RandomState(seed)
    for i in range(7):
        a = 2 * math.pi * i / 7
        q = r * .62
        l = 1.0 + 2.6 * rnd.rand()
        h.tube([(q * _C(a), (ry or r) * .62 * _S(a), z + .5), (q * .9 * _C(a), (ry or r) * .56 * _S(a), z - l * .6), (q * _C(a) * .8 + .2 * rnd.randn(), (ry or r) * .5 * _S(a) + .2 * rnd.randn(), z - l)], [r * .42, r * .30, .03], mat, segs=4, n=4, density=5, smooth=False, name='sasa')
    h.lathe([(.01, -z + .15), (r * .8, -z)], tsukihi(), axis='z', segs=8, density=4, smooth=False, two_sided=True, name='sasa')


def nuno(m, b, z, r, col, name='nuno', L_=7.0, ry=None, seed=0):
    """首に結んだ、持ち主の布。二筋が長く流れる"""
    name = b.name + '_' + name
    b.lathe([(r * 1.02, -z - .9), (r * 1.34, -z - .6), (r * 1.38, -z + .5), (r * 1.02, -z + .9)], cloth(col, fold=.9, tone=.52, seed=seed), axis='z', segs=10, density=5, smooth=False, name='nuno')
    b.cbox((0, (ry or r) * 1.35, z), (1.5, 1.1, 1.5), cloth(col, fold=.6, tone=.58, seed=seed + 1), rot=(0, 0, 20), density=5, name='musubi')
    for i, s in enumerate((-1, 1)):
        p = V(s * .3, (ry or r) * 1.5, z + .2)
        pr = b.name
        for j in range(3):
            h = m.bone(f'{name}{i}_{j}', pr, tuple(p), dyn=dict(stiff=.06, damp=.86, grav=.55, drag=.95, limit=[80, 50, 60]))
            l = L_ / 3
            q = p + V(s * .22, .15, l)
            w = (.85, .95, .80)[j]
            g = [[tuple(p + V(-w, 0, 0) + (q - p) * u + V(0, .12 * math.sin(u * 3 + j), 0)), tuple(p + V(w, .1, 0) + (q - p) * u + V(0, .12 * math.sin(u * 3 + j + .5), 0))] for u in (0, .5, 1.04 if j < 2 else 1)]
            h.surface(g, cloth(col, fold=1.0, tone=.54, seed=seed + 3 * j + i) + (hole(ragged(1.2, 1.6, 7 + i)) if j == 2 else L_0()), two_sided=True, smooth=False, density=4, name='nuno')
            pr, p = h.name, q


def L_0():
    from nk.paint import L
    return L(lambda c: None)


# ================================================================ 弥平の大薙刀
NAGI_O = Yaiba(18.0, 2.5, 3.5, .74, 4.6, z0=-24.2, kis=5.2, wave='toran', seed=12, shinogi=.32, power=2.1, swell=.55, hi=True)


def naginata_o(m, b, s, lite=False):
    k = kashinoki((0x2A0E0A, 0x6E241A, 0xC86A4C), 1)
    oval(b, [(.88, 1.04, -13.0), (.90, 1.08, -4), (.88, 1.06, 12), (.80, .96, 21.0)], k, segs=10, density=4, name='e')
    oval(s, [(.86, 1.02, -23.6), (.88, 1.04, -13.0)], k, segs=10, density=4, name='e')
    oval(b, [(.94, 1.12, -6.0), (1.05, 1.24, -5.7), (1.05, 1.24, 7.6), (.94, 1.12, 7.9)], rope((0x14101A, 0x35303E, 0x807A90), pitch=1.0, tone=.46, along='y'), segs=10, density=5, name='maki')
    oval(s, [(.96, 1.12, -23.2), (1.08, 1.26, -22.9), (1.08, 1.26, -15.4), (.96, 1.12, -15.0)], rope((0x4A3410, 0xA8823A, 0xF0D890), pitch=.56, tone=.50, along='y'), segs=10, density=5, name='tou')
    for z, h in ((-23.4, s), (-15.0, s), (-6.2, b), (8.2, b), (15.0, b)):
        oval(h, [(.90, 1.06, z - .5), (1.22, 1.40, z - .3), (1.22, 1.40, z + .3), (.90, 1.06, z + .5)], brass(tone=.50), segs=10, density=5, name='kin')
    oval(b, [(.84, 1.0, 20.4), (1.25, 1.45, 20.7), (1.30, 1.50, 22.4), (.9, 1.0, 24.6), (.01, .01, 26.0)], tsuchime(2), segs=8, density=5, smooth=False, name='ishi')
    tsuba(s, -23.6, sq(3, 2.2, 2.7), .42, lambda x, y: (np.hypot(np.abs(x) - 1.28, np.abs(y) - 1.6) < .34), rim=brass(tone=.52), inner=(1.05, 1.25), tone=.44)
    NAGI_O.add(s, 12, density=5 if lite else 6)
    # 棟の鉤: 薙いだ物を引っかける
    s.blade((0, 1.5, -30.4), (0, 5.4, -27.2), 1.7, .55, steel(tone=.58), edge=(0, 0, 1), density=6)
    nuno(m, s, -21.4, 1.06, IRO['naginata'], 'nn', 9.0, 1.24, 1)


# ================================================================ 岩松の大鉞
def masakari_o(m, b, s, lite=False):
    k = kashinoki(seed=3)
    oval(b, [(.98, 1.24, -12.0), (.94, 1.22, -2), (1.00, 1.30, 9), (1.25, 1.62, 13.5), (1.0, 1.3, 14.6)], k, segs=8, density=4, name='e')
    oval(s, [(1.0, 1.28, -24.8), (.98, 1.24, -12.0)], k, segs=8, density=4, name='e')
    oval(b, [(1.02, 1.28, -4.0), (1.14, 1.42, -3.6), (1.14, 1.44, 6.4), (1.04, 1.34, 6.8)], leather((0x2A160C, 0x6A4226, 0xB8845A), tone=.46) + rope((0x2A160C, 0x6A4226, 0xB8845A), pitch=1.3, tone=.46, along='y'), segs=8, density=5, name='kawa')
    # 頭: 分厚い鉄の櫃に、半月の刃と、背の槌
    s.taper((-1.75, -2.4, -24.0), (1.75, 2.4, -17.6), tsuchime(4), top=(.86, 1), density=4, name='hitsu')
    s.taper((-1.5, 2.2, -23.0), (1.5, 6.2, -18.6), tsuchime(5), top=(1.18, 1.12), density=4, name='tsuchi')
    s.taper((-1.85, 6.0, -23.6), (1.85, 7.0, -18.0), steel(TETSU_K, tone=.60), top=(.94, .94), density=4, name='tsuchi')
    N = 13
    th = np.linspace(-1, 1, N)
    out, inn = [], []
    for t in th:                                                            # 刃の弧（z を縦に）と、櫃へ繋がる首
        z = -20.8 + t * 10.6 * (1 - .06 * t * t)
        y = -12.4 + 4.2 * abs(t) ** 2.2
        out.append(V(0, y, z))
        inn.append(V(0, -2.0 - 3.4 * abs(t) ** 1.5 * (1 if abs(t) < .9 else .96), -20.8 + t * (2.6 + 5.6 * abs(t) ** 3)))
    for sd in (1, -1):
        g = []
        for o, i in zip(out, inn):
            a, c = o + (i - o) * .20, o + (i - o) * .55
            g.append([o, a + V(sd * .42, 0, 0), c + V(sd * .92, 0, 0), i + V(sd * 1.35, 0, 0)])
        G = np.array(g, float)
        if np.cross(G[1, 1] - G[0, 1], G[0, 2] - G[0, 1])[0] * sd < 0:
            G = G[:, ::-1]

        @layer
        def ha(c):
            tsuchime(6)(c)
            r = np.hypot(c.P[..., 1] * 1.0 + 2.0, (c.P[..., 2] + 20.8) * .98)
            y = -12.4 + 4.2 * np.abs((c.P[..., 2] + 20.8) / 10.6) ** 2.2
            e = c.P[..., 1] - y
            m_ = e < 2.0 + .5 * _S(c.P[..., 2] * 1.7)
            c.fill((0x7A8698, 0xCED6E2, 0xFFFFFF), m_, .66)
            c.tone[m_] += (.24 * np.clip(1 - e / 2.0, 0, 1))[m_]
            q = np.abs(r - 6.0) < .28                                            # 三日月の彫り
            c.fill((0x3A2A10, 0xB08A3C, 0xF0D88C), q & ~m_, .56)
        s.surface(G, ha(), two_sided=False, smooth=False, density=5, name='ha')
    for z in (-24.6, -17.2):
        oval(s, [(1.05, 1.32, z - .6), (1.45, 1.75, z - .3), (1.45, 1.75, z + .3), (1.05, 1.32, z + .6)], brass(tone=.50), segs=8, density=5, name='kin')
    oval(s, [(.01, .01, -27.4), (.7, .8, -26.6), (1.0, 1.28, -24.6)], tsuchime(7), segs=8, density=5, smooth=False, name='saki')
    for x in (-1, 1):
        for z in (-22.6, -20.8, -19.0):
            s.lathe([(.01, .55), (.40, .40), (.55, 0)], steel(TETSU_K, tone=.72), center=(x * 1.7, 0, z), axis='x', segs=6, density=6, two_sided=True, name='byou')
    b.torus((0, 0, 15.6), 1.1, .28, tsuchime(8), axis='x', segs=10, ring=4, density=5, name='wa')
    nuno(m, s, -15.2, 1.16, IRO['masakari'], 'nn', 7.0, 1.42, 4)


# ================================================================ 小夜の十文字槍
def yari_o(m, b, s, lite=False):
    k = aogai(3)
    rod(b, [(.74, -14.0), (.80, -4), (.80, 12), (.72, 22.0)], k, segs=10, density=4, name='e')
    rod(s, [(.72, -27.4), (.74, -14.0)], k, segs=10, density=4, name='e')
    rod(b, [(.82, -7.0), (.93, -6.7), (.93, 5.6), (.82, 5.9)], rope((0x5A1A2C, 0xB04A64, 0xF0A8B8), pitch=.78, tone=.50, along='y'), segs=10, density=5, name='maki')
    rod(s, [(.80, -27.0), (.94, -26.7), (.94, -21.2), (.80, -20.8)], rope((0x8E8A84, 0xE4E0D6, 0xFFFFFF), pitch=.46, tone=.54, along='y'), segs=10, density=5, name='ito')
    for z, h in ((-27.4, s), (-20.6, s), (-7.2, b), (6.2, b), (14.0, b), (14.6, b)):
        h.torus((0, 0, z), .86, .20, gold(tone=.56), axis='z', segs=10, ring=5, density=5, name='kin')
    rod(b, [(.74, 21.4), (1.05, 21.7), (1.0, 23.0), (.01, 25.6)], tsuchime(9), segs=8, density=5, smooth=False, name='ishi')
    # 穂: 長い両刃と、横へ伸びる月形の枝
    s.lathe([(1.3, 28.4), (1.5, 28.0), (1.3, 27.5), (.8, 27.2)], tsuchime(10), axis='z', segs=8, density=5, smooth=False, name='kuchi')
    H = steel((0x4A5262, 0xB6C0D0, 0xFFFFFF), tone=.66, angle=8)
    prof = [(0, .85), (1.4, .95), (4.6, .70), (8.0, .95), (11.2, .55), (13.0, .02)]
    for ax in (0, 1):                                                         # 断面は菱。二枚の面を十字に組む
        for sd in (1, -1):
            g = []
            for q, w in prof:
                z = -28.4 - q
                t = w * .34
                g.append([(-w, 0, z), (0, sd * t, z), (w, 0, z)] if ax == 0 else [(0, -w * .02, z), (0, 0, z), (0, w * .02, z)])
            if ax == 0:
                s.surface(np.array(g, float) if sd > 0 else np.array(g, float)[:, ::-1], H, two_sided=False, smooth=False, density=6, name='ho')
    for sd in (1, -1):                                                        # 枝刃
        P = [V(sd * x, 0, z) for x, z in ((.6, -29.2), (2.8, -28.9), (5.2, -29.6), (7.2, -31.6), (8.2, -34.2))]
        W = (1.05, 1.0, .86, .60, .02)
        for up in (1, -1):
            g = []
            for i, (p, w) in enumerate(zip(P, W)):
                d = norm((P[min(i + 1, 4)] - P[max(i - 1, 0)]))
                n = V(-d[2], 0, d[0])
                g.append([p - n * w * .62, p + V(0, up * w * .30, 0), p + n * w * .62])
            G = np.array(g, float)
            if np.cross(G[1, 1] - G[0, 1], G[0, 2] - G[0, 1])[1] * up < 0:
                G = G[:, ::-1]
            s.surface(G, H, two_sided=False, smooth=False, density=6, name='eda')
    # 首の白い房と、小さな鈴
    for i in range(6 if lite else 9):
        a = 2 * math.pi * i / (6 if lite else 9)
        d = V(_C(a), _S(a), 0)
        p = V(0, 0, -26.4) + d * .95
        h = m.bone(f'{s.name}_ke{i}', s.name, tuple(p), dyn=dict(stiff=.14, damp=.80, grav=.6, drag=.9, limit=[70, 70, 30]))
        h.tube([tuple(p), tuple(p + d * .8 + V(0, 0, 1.8)), tuple(p + d * .7 + V(0, -.3, 4.6))], [.24, .46, .06], hair((0x9A948A, 0xF2EEE4, 0xFFFFFF) if i % 3 else IRO['yari'], tone=.56), segs=5, n=4, density=4, name='ke')
    nuno(m, s, -18.4, .82, IRO['yari'], 'nn', 9.0, .82, 7)
    p = V(0, -1.2, -20.6)
    h = m.bone(s.name + '_suzu', s.name, tuple(p), dyn=dict(stiff=.06, damp=.86, grav=.9, drag=.4, limit=[85, 40, 85]))
    h.tube([tuple(p), tuple(p + V(0, -1.8, 0))], [.14, .14], rope('shu', pitch=.4), segs=4, n=2, density=4, name='himo')
    h.lathe([(.02, .85), (.6, .6), (.85, 0), (.6, -.6), (.02, -.85)], brass(tone=.64), center=tuple(p + V(0, -2.6, 0)), segs=8, density=6, smooth=False, name='suzu')


# ================================================================ 蓑助の鎖分銅
KAMA_O = Yaiba(13.5, 2.7, 1.3, .62, -4.0, z0=-.6, kis=4.0, wave='gunome', seed=14, shinogi=.42, power=1.8, y0=1.3)


def kusari_o(m, b, s, lite=False):
    k = kashinoki((0x16140E, 0x3E3A28, 0x8E8860), 5)
    oval(b, [(.92, 1.12, -4.4), (.92, 1.14, 0), (1.0, 1.24, 8.4)], k, segs=9, density=4, name='e')
    oval(s, [(.90, 1.10, -12.4), (.92, 1.12, -4.4)], k, segs=9, density=4, name='e')
    oval(b, [(.98, 1.20, -3.2), (1.10, 1.32, -2.9), (1.10, 1.34, 5.4), (1.0, 1.24, 5.7)], rope((0x12301C, 0x386E44, 0x8CC48E), pitch=.94, tone=.48, along='y'), segs=9, density=5, name='maki')
    oval(s, [(.02, .02, -15.4), (.8, .95, -15.0), (1.2, 1.45, -14.2), (1.3, 1.55, -12.8), (1.3, 1.55, -11.2), (1.0, 1.2, -10.8)], tsuchime(12), segs=8, density=5, smooth=False, name='kashira')
    for z, h in ((-10.6, s), (-3.6, b), (6.2, b)):
        oval(h, [(.98, 1.2, z - .4), (1.3, 1.52, z - .2), (1.3, 1.52, z + .2), (.98, 1.2, z + .4)], brass(tone=.52), segs=9, density=5, name='kin')
    h = m.bone(s.name + '_kama', s.name, (0, -1.0, -12.8), rot=(-90, 0, 0))
    old = len(h.elems)
    KAMA_O.add(h, 12, density=6)
    habaki(h, KAMA_O, -.4, 1.7, tsuchime(13))
    for e in h.elems[old:]:
        e.pivot = e.pivot + V(0, -1.0, -12.8)
        for q in e.patches:
            q.grid = q.grid + V(0, -1.0, -12.8)
    s.taper((-.7, 1.1, -14.2), (.7, 3.6, -12.0), tsuchime(14), top=(.5, .3), density=5, name='tome')
    oval(b, [(.98, 1.2, 8.0), (1.35, 1.6, 8.3), (1.35, 1.6, 9.6), (.6, .7, 10.2), (.01, .01, 10.3)], tsuchime(15), segs=8, density=5, smooth=False, name='ishi')
    b.torus((0, 0, 11.2), .95, .26, tsuchime(16), axis='x', segs=10, ring=5, density=5, name='wa')
    # 束ねた鎖と分銅（投げている間は隠し、描く側が張る）
    t = m.bone(b.name + '_taba', b.name, (0, 0, 11.4), dyn=dict(stiff=.10, damp=.84, grav=.8, drag=.4, limit=[60, 40, 60]))
    c = V(0, -4.6, 11.6)
    for j, (r, o) in enumerate(((3.4, 0), (3.0, .55)) if not lite else ((3.2, 0),)):
        N = 15
        P = [c + V(o, r * 1.15 * _C(a), r * .8 * _S(a)) for a in np.linspace(0, 2 * math.pi, N + 1)]
        for i in range(N):
            link(t, P[i], P[i + 1], i, r=.52, w=.19, mat=tsuchime(17 + j, .7))
    for i in range(4):
        link(t, V(0, -8.4 - i * 1.3, 11.6), V(0, -9.7 - i * 1.3, 11.6), i, r=.50, w=.18, mat=tsuchime(19, .7))
    o = V(0, -15.6, 11.6)
    t.lathe([(.4, 2.0), (1.0, 1.6), (1.7, .5), (1.9, -.8), (1.2, -2.1), (.02, -2.6)], tsuchime(20), center=tuple(o), segs=8, density=5, smooth=False, name='omori')
    t.lathe([(1.86, .2), (2.04, 0), (1.98, -.5), (1.9, -.6)], brass(tone=.56), center=tuple(o), segs=8, density=5, smooth=False, name='obi')
    nuno(m, s, -9.4, .98, IRO['kusari'], 'nn', 6.0, 1.2, 9)


# ================================================================ お藤の刺股
def sasumata_o(m, b, s, lite=False):
    k = kashinoki((0x1E1420, 0x4E3850, 0xA080A4), 7)
    rod(b, [(.88, -14.0), (.94, -4), (.92, 12), (.84, 21.6)], k, segs=9, density=4, name='e')
    rod(s, [(.88, -23.4), (.88, -14.0)], k, segs=9, density=4, name='e')
    rod(b, [(.96, -6.4), (1.08, -6.1), (1.08, 5.4), (.96, 5.7)], rope((0x34205A, 0x7858AE, 0xC8B0F0), pitch=.86, tone=.48, along='y'), segs=9, density=5, name='maki')
    rod(b, [(.86, 21.0), (1.25, 21.4), (1.2, 23.2), (.6, 24.8), (.01, 25.0)], tsuchime(21), segs=8, density=5, smooth=False, name='ishi')
    # 袖搦みの棘: 柄の先半分を鉄で巻き、棘を植える
    rod(s, [(.96, -22.8), (1.10, -22.4), (1.10, -16.6), (.96, -16.2)], tsuchime(22), segs=9, density=5, smooth=False, name='tsutsu')
    rnd = np.random.RandomState(5)
    for i in range(12 if lite else 20):
        a, z = i * 2.399, -16.9 - 5.4 * ((i * .618) % 1)
        d = V(_C(a), _S(a), 0)
        s.lathe([(.02, 1.5), (.14, .8), (.30, 0)], steel(TETSU_K, tone=.68), center=(0, 1.02, z), axis='y', segs=5, density=6, smooth=False, rot=(0, 0, math.degrees(a)), pivot=(0, 0, 0), name='toge')
    # 二又: 月の形に開いた大きな叉。内側に返しの棘
    A = [(0, -23.6), (3.4, -24.2), (6.3, -26.6), (7.6, -30.4), (7.0, -34.4), (4.9, -37.6)]
    for sd in (1, -1):
        s.tube([(sd * x, 0, z) for x, z in A], [1.15, 1.10, 1.02, .92, .74, .06], tsuchime(23 + sd), segs=6, n=14, squash=.62, up=(0, 1, 0), density=5, smooth=False, name='mata')
        s.blade((sd * 7.5, 0, -30.8), (sd * 11.0, 0, -33.6), 1.7, .55, steel(tone=.62), edge=(0, 0, 1), density=6)
        for x, z, q in ((5.4, -27.4, 40), (6.4, -30.6, 80), (5.8, -34.2, 110)):
            d = V(-sd * math.sin(math.radians(q)), 0, -_C(math.radians(q)))
            s.tube([(sd * x, 0, z), tuple(V(sd * x, 0, z) + d * 1.0), tuple(V(sd * x, 0, z) + d * 2.0)], [.40, .24, .02], steel(tone=.66), segs=5, n=3, density=6, smooth=False, name='kaeshi')
        s.lathe([(.01, .5), (.45, .34), (.6, 0)], brass(tone=.6), center=(sd * 3.0, .72, -24.1), axis='y', segs=7, density=6, name='byou')
    s.lathe([(1.0, 22.6), (1.7, 23.0), (1.75, 24.6), (.9, 25.6), (.01, 25.8)], tsuchime(26), axis='z', segs=8, density=5, smooth=False, name='kubi')
    nuno(m, s, -15.0, .96, IRO['sasumata'], 'nn', 9.0, .96, 11)


# ================================================================ 源七の金砕棒
def kanabou_o(m, b, s, lite=False):
    rod(b, [(1.10, -6.0), (1.12, 2), (1.16, 9.6)], tsuchime(30), segs=8, density=4, smooth=False, name='e')
    rod(b, [(1.14, -4.4), (1.30, -4.1), (1.26, 2), (1.30, 8.4), (1.18, 8.8)], rope((0x4A1808, 0xA84A22, 0xF0A078), pitch=1.15, tone=.48, along='y'), segs=9, density=5, name='maki')
    rod(b, [(1.2, 9.2), (1.9, 9.6), (2.05, 10.6), (1.5, 11.8), (.01, 12.1)], tsuchime(31), segs=8, density=5, smooth=False, name='kashira')
    b.torus((0, 0, 13.2), 1.25, .32, tsuchime(32), axis='x', segs=10, ring=5, density=5, name='wa')
    R = lambda z: float(np.interp(-z, (6, 10, 20, 31), (1.5, 2.3, 3.3, 3.75)))

    def roku(h, z0, z1, n, mat, k=1.0, name='dou'):
        G = [[(R(z) * k * _C(a), R(z) * k * _S(a), z) for a in np.linspace(0, 2 * math.pi, 7) + math.pi / 6] for z in np.linspace(z0, z1, n)]
        h.surface(outward(np.array(G, float)), mat, smooth=False, density=4, name=name)
    rod(b, [(1.5, -7.2), (2.2, -6.8), (2.2, -5.4), (1.2, -5.0)], brass(tone=.50), segs=10, density=5, name='kubi')
    roku(b, -12.0, -6.4, 3, tsuchime(33))
    roku(s, -31.6, -12.0, 5, tsuchime(34))
    G = [[(q * _C(a), q * _S(a), z) for a in np.linspace(0, 2 * math.pi, 7) + math.pi / 6] for q, z in ((.02, -33.2), (2.2, -32.9), (R(-31.6), -31.6))]
    s.surface(outward(np.array(G, float)), tsuchime(35), smooth=False, density=4, name='saki')
    for z in (-9.0, -16.4, -23.6, -30.4):
        h = b if z > -12 else s
        G = [[(R(z) * q * _C(a), R(z) * q * _S(a), z + d) for a in np.linspace(0, 2 * math.pi, 7) + math.pi / 6] for q, d in ((1.0, -.85), (1.09, -.72), (1.09, .72), (1.0, .85))]
        h.surface(outward(np.array(G, float)), steel(TETSU_K, tone=.60), smooth=False, density=5, name='obi')
    for k_, z in enumerate((-13.6, -19.0, -21.2, -26.0, -28.2)):               # 四角錐の星。六面に互い違い
        for i in range(6):
            if (i + k_) % 2 and not lite or lite and (i + k_) % 2 == 0:
                continue
            r = R(z) * _C(math.pi / 6)
            w = .85 + .15 * (k_ / 4)
            s.lathe([(.03, w * 2.0), (w * .45, w * 1.15), (w, .08), (w * 1.1, -.1)], steel(TETSU_K, tone=.66), center=(0, r, z), axis='y', segs=4, smooth=False, density=5, rot=(0, 0, 60 * i), pivot=(0, 0, 0), name='hoshi')
    for i in range(6):
        a = i * math.pi / 3
        s.lathe([(.03, 1.5), (.4, .9), (.8, .05)], steel(TETSU_K, tone=.64), center=(2.0 * _C(a), 2.0 * _S(a), -32.6), axis='z', segs=4, smooth=False, density=5, rot=(180, 0, 0), pivot=(2.0 * _C(a), 2.0 * _S(a), -32.6), name='hoshi')
    nuno(m, b, -4.9, 1.36, IRO['kanabou'], 'nn', 6.5, 1.36, 13)


# ================================================================ 千代の五人張り
def yumi_line(u):
    """弓の筋。u=-1(下の端)..1(上の端)。弦の側が +Y。上が長い"""
    z = -(u * (27.0 if u > 0 else 19.0))
    a = abs(u)
    y = -1.4 * math.cos(min(a, .62) / .62 * math.pi / 2) - 0 + (3.6 * max(0, a - .30) ** 1.25 * 1.9) - (5.2 * max(0, a - .80) ** 1.6 * 3.2)
    return V(0, y, z)


def yumi_o(m, b, s, lite=False):
    k = lacquer((0x0A0A10, 0x221E2A, 0x7A7488), tone=.42, at=.30)
    U = np.linspace(-1, 1, 25)
    W = lambda u: (1.05 - .45 * abs(u) ** 1.5)

    def ude(h, us):
        h.tube([tuple(yumi_line(u)) for u in us], [W(u) for u in us], k, segs=7, n=len(us) * 2, squash=.72, up=(1, 0, 0), density=4, smooth=False, name='yumi')
    cut_ = .34
    ude(b, [u for u in U if u <= cut_] + [cut_])
    ude(s, [cut_] + [u for u in U if u > cut_])
    for u in (-.92, -.78, -.64, -.50, -.36, -.22, .22, .30, .42, .52, .62, .72, .82, .92):                                                   # 籐
        p, q = yumi_line(u - .012), yumi_line(u + .012)
        (b if u < cut_ else s).tube([tuple(p), tuple(q)], [W(u) * 1.16] * 2, rope((0x5A1410, 0xB43424, 0xF08060) if int(abs(u) * 50) % 3 else (0x9A948A, 0xE8E4DA, 0xFFFFFF), pitch=.3, tone=.54), segs=7, n=2, squash=.76, up=(1, 0, 0), density=5, smooth=False, name='tou')
    b.tube([tuple(yumi_line(-.13)), tuple(yumi_line(0)), tuple(yumi_line(.13))], [1.34, 1.36, 1.34], leather((0x3A2418, 0x8A5C3C, 0xD8A880), tone=.50) + rope((0x3A2418, 0x8A5C3C, 0xD8A880), pitch=.9, tone=.5), segs=8, n=5, squash=.8, up=(1, 0, 0), density=5, smooth=False, name='nigiri')
    for u, h in ((-1, b), (1, s)):                                             # 弭
        p = yumi_line(u)
        h.lathe([(.02, 1.3), (.5, .9), (.62, 0), (.5, -.9), (.02, -1.2)], brass(tone=.60), center=tuple(p), axis='z', segs=7, density=6, smooth=False, name='hazu')
    a, c = yumi_line(-.985), yumi_line(.985)
    t = m.bone(b.name + '_tsuru', b.name, (0, 0, 0))                                      # 弦。引く間は隠して、描く側が張る
    t.tube([tuple(a), tuple((a + c) / 2), tuple(c)], [.12, .15, .12], rope((0x8E8A84, 0xEFECE4, 0xFFFFFF), pitch=.4, tone=.6), segs=4, n=3, density=4, smooth=False, name='tsuru')
    y = m.bone(b.name + '_ya', b.name, (0, 0, 0))                                         # つがえた矢。-Y へ飛ぶ
    ya_o(y, V(0, 5.0, 0), V(0, -1, 0))
    nuno(m, s, tuple(yumi_line(.46))[2], .95, IRO['yumi'], 'nn', 8.0, .95 - yumi_line(.46)[1] * 0, 15)


def ya_o(b, tail, d, L_=26.0):
    """柱ほどもある矢。大きな雁股の鏃と、白い三枚の羽"""
    d = norm(V(d))
    e = tail + d * L_
    b.tube([tuple(tail), tuple(tail + d * L_ * .5), tuple(e)], [.46, .52, .46], kashinoki((0x4A3014, 0x9A7440, 0xE0C48C), 9), segs=6, n=4, density=4, smooth=False, name='no')
    x = V(1, 0, 0)
    n = norm(np.cross(d, x))
    for i in range(3):
        a = 2 * math.pi * i / 3 + .5
        r = x * _C(a) + n * _S(a)
        q = tail + d * 1.4
        g = [[tuple(q + d * u * 6.5 + r * .4), tuple(q + d * (u * 6.5 - 1.2 * (1 - u)) + r * (.4 + 2.1 * (1 - u ** 3)))] for u in (0, .33, .66, 1)]
        b.surface(g, feather((0x8E8A84, 0xF2EEE6, 0xFFFFFF) if i else (0x3A3844, 0x6E6A78, 0xB8B4C0), tone=.56), two_sided=True, smooth=False, density=4, name='hane')
    b.tube([tuple(e - d * 1.6), tuple(e - d * .4)], [.72, .72], rope('shu', pitch=.4), segs=6, n=2, density=5, smooth=False, name='maki')
    for sd in (1, -1):
        P = [e, e + d * 1.6 + x * sd * 1.2, e + d * 4.4 + x * sd * 2.4, e + d * 7.0 + x * sd * 2.1]
        b.tube([tuple(p) for p in P], [.62, .60, .42, .03], steel((0x3A4250, 0xA4AEC0, 0xFFFFFF), tone=.62), segs=5, n=7, density=5, squash=.5, up=tuple(n), smooth=False, name='yajiri')


# ================================================================ 組み立て
TOOLS = {'naginata': (naginata_o, -13.0, .9, 1.08, 38), 'masakari': (masakari_o, -12.0, 1.0, 1.26, 28), 'yari': (yari_o, -14.0, .76, .76, 41), 'kusari': (kusari_o, -4.4, .92, 1.12, 15),
         'sasumata': (sasumata_o, -14.0, .9, .9, 38), 'kanabou': (kanabou_o, -12.0, 2.4, 2.4, 33), 'yumi': (yumi_o, None, 1.0, 1.0, 27)}


def dougu(name):
    fn, z, r, ry, tip = TOOLS[name]
    m = Model('item/dougu_' + name, 3, seed=100 + list(TOOLS).index(name), max_size=1024)
    m.bone('root')
    b = m.bone('te', 'root')                                                              # 手元。隠せば、折れて飛んだ先だけが残る
    s = m.bone('saki', 'root')
    fn(m, b, s)
    rnd = np.random.RandomState(3 + len(name))
    if name == 'yumi':
        p = yumi_line(.34)
        c = lambda u, a: tuple(yumi_line(u) + V(1.0 * _C(a), .8 * _S(a), 0))
        hibi(m, b, [[c(.22, .3), c(.28, .9), c(.34, .4), c(.40, 1.1)]], [[c(.20, 2.6), c(.27, 2.0), c(.33, 2.8), c(.41, 2.2)], [c(.02, 4), c(.08, 4.4), c(.14, 3.9)]], [[c(.30, -.4), c(.36, .1), c(.47, -.5)], [c(-.2, 1), c(-.28, 1.6), c(-.36, .8)]])
        h = m.bone('ore', b.name, tuple(p))
        for i in range(6):
            a = i * 1.05
            h.tube([tuple(p + V(.6 * _C(a), .4 * _S(a), .6)), tuple(p + V(.5 * _C(a), .4 * _S(a) + .3, -1.6 - rnd.rand() * 2.4))], [.36, .03], kashinoki((0x4A3014, 0xA8824A, 0xF0D8A0)), segs=4, n=2, density=5, smooth=False, name='sasa')
    else:
        l = 2.4 if name in ('kusari', 'kanabou') else 3.4
        hibi(m, b, [giza(rnd, z, r, l * 1.2, 5, ry)], [giza(rnd, z - .4, r, l * 1.6, 6, ry), giza(rnd, z + l * .9, r, l, 5, ry)], [giza(rnd, z, r, l * 2, 7, ry), giza(rnd, z + l * 1.4, r, l, 5, ry), giza(rnd, z + .3, r, l * 1.3, 5, ry)])
        oreguchi(m, b, z, r, tsuchime(40) if name == 'kanabou' else kashinoki((0x5A3A1C, 0xB08A54, 0xF4DCA8), 2), ry, 3)
    if name == 'yumi':
        m.locator('tip', 'saki', tuple(yumi_line(.985)))
        m.locator('shita', 'root', tuple(yumi_line(-.985)))
        m.locator('tsugaeru', 'root', (0, 5.0, 0))
        m.locator('saki', 'root', (0, -26.0, 0))
    else:
        t = NAGI_O.at(NAGI_O.L - .2, .3) if name == 'naginata' else V(0, -8.0, -20.8) if name == 'masakari' else V(0, -13.0, -14.6) if name == 'kusari' else V(0, 0, -tip)
        m.locator('tip', 'saki', tuple(t))
        m.locator('naka', 'saki', tuple(V(0, 0, z - 4)))
        m.locator('ishi', 'root', (0, 0, 11.4 if name == 'kusari' else 20))
    m.locator('orekuchi', 'root', (0, 0, z or -9))
    return m


def fundou_o():
    """投げた分銅。先が -Z"""
    m = Model('item/dougu_fundou', 4, seed=120, max_size=256)
    b = m.bone('root')
    b.lathe([(.02, 5.0), (1.2, 4.6), (1.9, 3.2), (1.7, 1.8), (1.0, .7), (.4, .2)], tsuchime(20), axis='z', segs=8, density=5, smooth=False, name='omori')
    b.lathe([(1.9, 2.4), (2.05, 2.7), (2.0, 3.2), (1.9, 3.3)], brass(tone=.56), axis='z', segs=8, density=5, smooth=False, name='obi')
    b.torus((0, 0, .3), .6, .2, tsuchime(16), axis='x', segs=9, ring=4, density=5, name='wa')
    return m


def ya_only():
    m = Model('item/dougu_ya', 3, seed=121, max_size=512)
    ya_o(m.bone('root'), V(0, 0, 0), V(0, 0, -1))
    return m


def keta_o():
    """橋から引き抜いた大木。握る所が原点、先が -Z。長さは Hashi.KETA（9.5）と KETA_NE（1.2）。千切れた板と鎹が付いたまま"""
    m = Model('item/dougu_keta', 2, seed=122, max_size=1024)
    b = m.bone('root')
    M = lambda q: wood((0x2E2018, 0x7A5A40, 0xC8A888), axis='z', tone=.48, seed=q)
    prof = [(2.6, 19.0), (6.4, 16.0), (6.9, -40), (6.7, -100), (7.0, -140), (4.6, -151)]
    rod(b, [(r, z) for r, z in prof[::-1]], M(1), segs=8, density=1.2, smooth=False, name='keta')
    rnd = np.random.RandomState(4)
    for e, z, sg in ((0, 17, 1), (1, -148, -1)):
        for i in range(9):
            a = 2 * math.pi * i / 9
            q = 3.6 + rnd.rand() * 1.6
            l = 6 + 12 * rnd.rand()
            b.tube([(q * _C(a), q * _S(a), z), (q * .9 * _C(a), q * .9 * _S(a), z + sg * l)], [2.2, .1], M(3 + i), segs=4, n=3, density=1.5, smooth=False, name='sasa')
    for z in (-24, -66, -108, -134):
        rod(b, [(7.1, z - 3), (7.9, z - 2.4), (7.9, z + 2.4), (7.1, z + 3)], tsuchime(41), segs=8, density=1.6, smooth=False, name='tagane')
        for i in range(4):
            a = i * math.pi / 2 + .4
            b.cbox((8.0 * _C(a), 8.0 * _S(a), z), (1.8, 1.8, 1.8), steel(TETSU_K, tone=.64), rot=(0, 0, math.degrees(a)), density=2, name='byou')
    for z, a, l in ((-44, .3, 22), (-52, .5, 15), (-88, -.4, 25), (-96, -.2, 18), (-124, 2.6, 16)):            # 引き千切れた橋板
        b.cbox((6 * _C(a), 7.6 + 2, z), (l, 2.4, 6.6), M(20 + int(-z)), rot=(0, 12 * _S(z), math.degrees(a) * .3), density=1.5, name='ita')
    m.locator('tip', 'root', (0, 0, -150))
    return m


# ================================================================ 人が背負う「七つ道具」
def chijimu(m, skip, s):
    """skip 以外の骨の中身を、原点のまわりに s 倍する"""
    for n in m.order:
        if n in skip:
            continue
        b = m.bones[n]
        b.pivot = b.pivot * s
        for e in b.elems:
            e.pivot = e.pivot * s
            if e.frm is not None:
                e.frm, e.to = V(e.frm) * s, V(e.to) * s
                if getattr(e, 'inflate', 0):
                    e.inflate = e.inflate * s
            for q in e.patches:
                q.grid = q.grid * s
                q.dens = min(q.dens / s, 3.2)
                if q.box is not None:
                    q.box = (V(q.box[0]) * s, V(q.box[1]) * s)


#   道具・根元の所・傾き（右が正）・前後の傾き・倍率
SENAKA = (('naginata', (2.4, 21.0, 7.4), 24, 5, .62), ('masakari', (-2.0, 20.0, 8.2), -27, 6, .60), ('yari', (.8, 22.0, 8.0), 6, 4, .60), ('kusari', (4.8, 14.0, 7.8), 150, 0, .60), ('sasumata', (-4.6, 20.4, 7.2), -48, 5, .56), ('kanabou', (3.8, 17.6, 8.2), 47, 7, .52), ('yumi', (-.6, 21.0, 8.6), -9, 3, .62))


def oi_chiisai(m, r):
    """小さく組み直した笈。七本とも、自分の丈に合わせて差してある"""
    WD = lambda s, ax='y', t=.44: wood((0x1E140E, 0x54402E, 0x9C7C58), axis=ax, tone=t, seed=s)
    nawa = rope((0x4E3A1C, 0x9A7A44, 0xDCC088), pitch=.8, tone=.50)
    e = m.bone('oi', r)
    for s in (1, -1):
        e.taper((s * 2.9 - .5, 9.6, 3.4), (s * 2.9 + .5, 27.6, 4.5), WD(1 + s), top=(.86, .86), rot=(0, 0, -s * 5), pivot=(s * 2.9, 16, 4), name='hashira')
        e.tube([(s * 2.3, 13.6, 3.0), (s * 3.1, 14.4, -.6), (s * 2.6, 17.4, -3.0), (s * 2.3, 21.6, -3.1), (s * 2.2, 24.5, -.6), (s * 2.3, 23.6, 3.2)], [.46, .46], nawa, segs=5, n=13, density=4, smooth=False, name='oinawa')
    for y, w in ((11.4, 3.3), (17.6, 3.6), (24.2, 4.2)):
        e.box((-w, y, 3.5), (w, y + .9, 4.4), WD(int(y), 'x', .50), name='yokogi')
        for s in (1, -1):
            e.lathe([(.8, .7), (1.0, .3), (1.0, -.3), (.8, -.7)], rope((0x4E3A1C, 0x9A7A44, 0xDCC088), pitch=.5, along='x', tone=.46), center=(s * (w - .4), y + .45, 3.95), segs=7, density=4, smooth=False, name='nawa')
    e.box((-2.9, 10.8, 3.8), (2.9, 17.4, 7.4), {'*': WD(20, 'y', .40)}, name='hako')
    e.taper((-3.5, 17.2, 3.4), (3.5, 18.5, 8.0), WD(21, 'x', .50), top=(.80, .72), name='yane')
    e.box((-.2, 11.2, 7.3), (.2, 17.0, 7.6), tsuchime(41), name='kanagu')
    for i, n in enumerate(TOOLS):                                              # 七枚の木札
        x = -2.4 + i * .8
        b = m.bone(f'fuda_{i}', 'oi', (x, 17.0, 7.9), dyn=dict(stiff=.07, damp=.86, grav=.8, drag=.5, limit=[60, 20, 40]))
        b.box((x - .30, 13.6 + (i % 3) * .2, 7.8), (x + .30, 16.4, 8.05), wood((0x6A4E30, 0xB89468, 0xE8D0A8), axis='y', tone=.58, seed=i), name='fuda')
        b.box((x - .30, 16.2, 7.78), (x + .30, 16.8, 8.08), cloth(IRO[n], tone=.54, fold=.1), name='himo')
    for i, (n, p, a, f, k) in enumerate(SENAKA):
        o = m.bone(f'oi_{list(TOOLS).index(n)}', r)
        had = set(m.order)
        b = m.bone(f'{o.name}e', o.name)
        q = m.bone(f'{o.name}s', b.name)
        TOOLS[n][0](m, b, q, True)
        if n == 'yumi':
            m.bones[b.name + '_ya'].elems.clear()
        chijimu(m, had, k)
        B.shift(m, had, V(p) + V(0, 0, -2.4))
        t = math.radians(a)
        d = V(math.sin(t), math.cos(t), math.sin(math.radians(f)))
        up = V(-math.cos(t) * (1 if a > 0 else -1), math.sin(t) * (1 if a > 0 else -1), 0) if n != 'yumi' else V(0, 0, -1)
        if n in ('yari', 'sasumata', 'kanabou'):
            up = V(0, 0, 1)
        b.rot = B.aim(d, up)


def nanatsu(kind):
    m = Model('item/nanatsudougu' if kind == 'item' else 'wear/nanatsudougu_' + kind, 2, seed=123, max_size=1024)
    m.bone('root' if kind == 'item' else 'chest', None, (0, 18, 0))
    oi_chiisai(m, 'root' if kind == 'item' else 'chest')
    return m


def oi_shot(m):
    from nk.render import Cam, Mesh, render
    from PIL import Image
    me = Mesh(m)
    o = Image.new('RGB', (1680, 480))
    for i, y in enumerate((160, 210, 270, 20)):
        o.paste(render([(me, None)], Cam(y, 6, 170, (0, 24, 2), 24), (420, 480), ground=False), (i * 420, 0))
    return o


def main(a):
    import json
    from PIL import Image
    from nk.model import ASSETS
    view = None
    if '--view' in a:
        i = a.index('--view')
        view = a[i + 1]
        del a[i:i + 2]
    P = {n: (lambda n=n: dougu(n)) for n in TOOLS}
    P.update(fundou=fundou_o, ya=ya_only, keta=keta_o, nanatsu=lambda: nanatsu('item'))
    ims = []
    for n, f in P.items():
        if a and n not in a:
            continue
        m = f()
        m.finish(verbose=False)
        m.save()
        if n == 'nanatsu':
            m = nanatsu('saya')
            m.finish(verbose=False)
            m.save()
            m = nanatsu('osame')
            m.finish(verbose=False)
            m.save()
            with open(f'{ASSETS}/nk_models/item/nanatsudougu.display.json', 'w', encoding='utf-8') as o:
                json.dump({'gui': 'flat', 'firstperson_righthand': P_(-1.6, 1.0, 0, 30, 24, 0, .62), 'ground': P_(0, 2, 0, 8, 0, 0, .9, True), 'fixed': P_(0, 0, 0, 0, 180, 0, 1.2, True)}, o, ensure_ascii=False)
            print(f'[oi] 笈 {m.count()["elems"]}部品 {m.count()["faces"]}面 絵{m.size}')
            if view:
                ims.append(oi_shot(m))
            continue
        d = {'gui': 'flat' if False else P_(0, 0, 0, 0, 90, 45, 1.2, True), 'firstperson_righthand': P_(-1.6, 1.0, 0, 30, 24, 0, .62), 'ground': P_(0, 2, 0, 8, 0, 90, .8, True), 'fixed': P_(0, 0, 0, 0, 90, 45, 1.2, True)}
        with open(f'{ASSETS}/nk_models/item/dougu_{n}.display.json', 'w', encoding='utf-8') as o:
            json.dump(d, o, ensure_ascii=False)
        k = m.count()
        print(f'[oi] {n} {k["elems"]}部品 {k["faces"]}面 絵{m.size}')
        if view:
            ims.append(B.shots(m, n, size=(560, 230), close=(0, 0, -20)))
    if ims:
        o = Image.new('RGB', (ims[0].width, sum(i.height for i in ims)))
        y = 0
        for i in ims:
            o.paste(i, (0, y))
            y += i.height
        o.save(view)


if __name__ == '__main__':
    main(sys.argv[1:])
