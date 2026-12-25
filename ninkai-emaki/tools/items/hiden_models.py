"""秘伝の得物と身に着ける物の立体。握り=(0,0,0)、穂先は -Z。
python3 tools/items/build.py model oofude [--sheet 出力.png] / python3 tools/items/hiden_models.py wear 出力.png"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))
from nk.mathx import norm, to_euler  # noqa: E402
from nk.model import Model, V  # noqa: E402
from nk.paint import *  # noqa: E402,F403
from nk.paint import layer  # noqa: E402

SHIROGE = (0x9C8F80, 0xE9DDC6, 0xFFFBF0)       # 白い穂
SUMIGE = (0x07060B, 0x17151F, 0x6E6A82)        # 墨を含んだ穂。照りは濡れた光
SHU_U = (0x6E1410, 0xC2341F, 0xF08050)          # 朱漆
KURO_U = (0x0B090F, 0x1D1A24, 0x7A748C)         # 黒漆


# ---------------------------------------------------------------- 大筆
# 墨の減り具合ごとの穂。値は「ここより先が黒い」境目の z
CUTS = (0, -26.6, -24.0, -20.6, 99)


def ho(cut, seed=0):
    """穂の毛。根元から先へ流れる筋。cut より先は墨に染まり、境目は毛の束ごとにばらつく"""
    @layer
    def f(c):
        z = c.P[..., 2]
        a = np.arctan2(c.P[..., 1], c.P[..., 0])
        q = np.stack([np.cos(a) * 3.1, np.sin(a) * 3.1, z * .10 + seed], -1)
        n, fine = noise(q, 1, 5 + seed), noise(q * [2.6, 2.6, 1], 1, 9 + seed)
        c.base(SHIROGE, .56)
        k = (n - .5) * .55 + (fine - .5) * .34
        c.tone += k + .10 * np.clip((-z - 17) / 6, 0, 1)
        c.tone[np.abs(n - .5) < .045] -= .16
        c.tone -= .22 * np.clip(1 - (-z - 16) / 2.2, 0, 1)
        # 使い込んで少し染み残った先
        c.fill(SUMIGE, (z < -27.2 + (n - .5) * 3), .62 + k * .4)
        if cut:
            edge = cut + (n - .5) * 5.2 + (fine - .5) * 2.6
            wet = z < edge
            c.fill(SUMIGE, wet, None)
            t = .30 + k * .55
            t = np.where(np.abs(np.cos(a - 1.25)) > .90, t + .34 * (fine > .42), t)     # 濡れた照り
            c.tone = np.where(wet, t, c.tone)
            bleed = (z >= edge) & (z < edge + 1.0)
            c.fill((0x3A3640, 0x77707A, 0xB8AEB0), bleed, .5 + k * .5)
        c.edge = 0
    return f()


def oofude(density=3, model=None, parent=None):
    m = model or Model('item/oofude', density, seed=11, max_size=1024)
    ax0 = 'jiku' if parent else 'root'         # 体に重ねる時、体の骨 root と同じ名だと腰でなく足元へ付く
    b = m.bone(ax0, parent)
    kuro, shu = lacquer(KURO_U, tone=.44, at=.3), lacquer(SHU_U, tone=.52, at=.3)
    ax = dict(axis='z', segs=12, density=4)
    # 軸: 握りは細く、先へ向かって太る。身の丈より長い
    prof = lambda *p: [(r, -z) for r, z in sorted(p, key=lambda q: q[1])]
    b.lathe(prof((1.55, -13.8), (1.36, -9), (1.20, -2), (1.16, 4), (1.10, 11.2)), kuro, name='shaft', **ax)
    for z, r, w in ((-11.6, 1.62, 1.5), (-5.6, 1.42, 1.0), (7.6, 1.36, 1.0)):       # 朱の輪が三つ
        b.lathe(prof((r - .32, z - w - .28), (r, z - w), (r + .10, z), (r, z + w), (r - .32, z + w + .28)), shu, name='wa', **ax)
        for s in (-1, 1):
            b.lathe(prof((r - .02, z + s * (w + .55) - .16), (r - .02, z + s * (w + .55) + .16)), gold(tone=.52), name='kin', **ax)
    # 握りは黒い糸を巻く
    b.lathe(prof((1.36, -3.6), (1.42, -3.2), (1.36, 4.4), (1.28, 4.8)), rope((0x17141C, 0x2E2A36, 0x5A5464), pitch=.8, tone=.46, along='y'), name='maki', **ax)
    # 石突きと紐
    b.lathe(prof((1.05, 11.0), (1.45, 11.5), (1.55, 12.3), (1.15, 13.2), (.45, 13.5), (.02, 13.55)), gold(tone=.46), name='ishi', **ax)
    b.torus((0, 0, 13.9), .72, .16, gold(tone=.5), axis='x', segs=8, ring=4, density=4)
    dy = dict(stiff=.07, damp=.88, grav=.75, drag=.65, limit=[85, 40, 85])
    pts = [V(0, -.6, 14.2), V(0, -3.0, 14.6), V(0, -5.2, 14.8)]
    h1 = m.bone('himo1', ax0, pts[0], dyn=dict(dy))
    h1.tube([pts[0] + V(0, .3, 0), pts[1]], [.26, .24], rope('shu', .55), segs=5, n=3, density=4)
    h2 = m.bone('himo2', 'himo1', pts[1], dyn=dict(dy))
    h2.lathe([(.36, -2.7), (.52, -3.1), (.40, -3.6)], gold(), center=(0, 0, 14.6), segs=8, density=4)
    h2.lathe([(.38, -3.5), (.62, -4.4), (.78, -7.4), (.5, -7.7)], hair('shu', tone=.52), center=(0, 0, 14.7), segs=8, density=4)
    # 首: 穂を受ける口。黒漆に朱の内縁
    b.lathe(prof((1.5, -13.4), (2.0, -14.0), (2.5, -15.0), (2.75, -16.2), (2.62, -16.7), (2.2, -16.9)), kuro, name='kubi', **ax)
    b.lathe(prof((2.50, -14.7), (2.66, -14.9), (2.78, -15.4), (2.72, -15.7)), gold(tone=.5), name='kubi_kin', **ax)
    b.lathe(prof((2.20, -16.4), (2.36, -17.3), (2.18, -17.6)), shu, name='kubi_shu', **ax)

    # 穂: 太い芯を三つの骨で曲げ、外側の毛束は一本ずつ揺れる
    core = dict(stiff=.42, damp=.70, grav=.05, drag=.75, limit=[30, 30, 12])
    z = [-16.6, -20.6, -24.4]
    R = lambda q: float(np.interp(-q, (16.4, 17.6, 19.6, 21.6, 23.6, 25.6, 27.4, 28.9), (2.0, 2.65, 3.15, 3.1, 2.55, 1.75, .85, .05)))
    prev = ax0
    sub = {}
    for i in range(3):
        n = f'ho_{i + 1}'
        m.bone(n, prev, (0, 0, z[i]), dyn={**core, 'stiff': core['stiff'] - .09 * i})
        prev = n
        for k in range(len(CUTS)):
            sub[i, k] = m.bone(f'{n}_s{k}', n, (0, 0, z[i]))
    locks = []
    rnd = np.random.RandomState(4)
    for j in range(9):
        a = 2 * math.pi * (j + .3 * rnd.rand()) / 9
        locks.append((0, a, -17.2, 9.4 + 1.6 * rnd.rand(), 3.1))
    for j in range(7):
        a = 2 * math.pi * (j + .5 + .3 * rnd.rand()) / 7
        locks.append((1, a, -20.8, 7.6 + 1.6 * rnd.rand(), 2.5))
    for j, (i, a, z0, L, w) in enumerate(locks):
        r = R(z0) - .1
        p = V(math.cos(a) * r, math.sin(a) * r, z0)
        m.bone(f'fusa_{j}', f'ho_{i + 1}', p, dyn=dict(stiff=.30 - .05 * i + .04 * rnd.rand(), damp=.72, grav=.08, drag=.9, limit=[34, 34, 10]))
        for k in range(len(CUTS)):
            sub[f'f{j}', k] = m.bone(f'fusa_{j}_s{k}', f'fusa_{j}', p)
    for k, cut in enumerate(CUTS):
        for i in range(3):
            lo = (z[i + 1] - 1.0) if i < 2 else -28.9
            hi = z[i] + (0 if i == 0 else .4)
            zs = np.linspace(hi, lo, 5 if i < 2 else 6)
            g = [(R(q) * (.93 if i else 1) - (.10 if q == lo and i < 2 else 0), -q) for q in zs]
            sub[i, k].lathe(g[::-1], ho(cut, i), axis='z', segs=12, density=4, smooth=True, name=f'ho{i}')
        for j, (i, a, z0, L, w) in enumerate(locks):
            d = V(math.cos(a), math.sin(a), 0)
            side = V(-math.sin(a), math.cos(a), 0)
            g = []
            for q in np.linspace(0, 1, 6):
                zz = z0 - L * q
                r = max(R(zz) + .28 + .5 * math.sin(q * 3.1) * (.6 if i == 0 else .3), .25) if zz > -28.6 else .2
                ww = w / 2 * float(np.interp(q, (0, .2, .55, .85, 1), (.72, 1, .86, .42, .03)))
                c = d * r + V(0, 0, zz) + side * .5 * math.sin(q * 2.4 + j)
                g.append([c - side * ww - d * .12 * ww, c + d * .16, c + side * ww - d * .12 * ww])
            sub[f'f{j}', k].surface(g, ho(cut, j % 3), density=4, two_sided=True, smooth=True, name='fusa')
    m.locator('tip', 'ho_3', (0, 0, -28.6))
    m.locator('kubi', ax0, (0, 0, -16))
    return m


def oofude_back():
    """背に斜めに負った姿。穂は左の肩の上、石突きは右の腰。朱の組紐で胸に留める"""
    m = Model('wear/oofude_back', 3, seed=11, max_size=1024)
    m.bone('chest', None, (0, 18, 0))
    K, grip, d = .85, V(5.2, 12.6, 4.4), norm(V(-.83, .55, .05))    # 穂先は肩の高さ、石突きは膝。頭と手もとを隠さない
    oofude(model=m, parent='chest')
    for n in m.order:                       # 握りの位置へずらし、根の骨だけを傾ける
        if n == 'chest':
            continue
        b = m.bones[n]
        b.pivot = b.pivot * K + grip
        for e in b.elems:
            e.pivot = e.pivot * K + grip
            for q in e.patches:
                q.grid = q.grid * K + grip
                if q.box is not None:
                    q.box = (V(q.box[0]) * K + grip, V(q.box[1]) * K + grip)
    for k in m.locators.values():
        k['pos'] = [a * K + b for a, b in zip(k['pos'], grip)]
    x = norm(np.cross(V(0, 0, 1), d))       # -Z を d へ
    m.bones['jiku'].rot = V(to_euler(np.stack([norm(np.cross(np.cross(-d, x), -d)), np.cross(-d, x), -d], 1), V(0, 0, 0)))
    c = m.bones['chest']
    f = rope('shu', pitch=.9, tone=.5)
    c.tube([(4.35, 13.6, 2.0), (4.7, 13.0, 0), (3.6, 14.2, -2.5), (0, 17.9, -2.75), (-3.2, 21.8, -2.6), (-4.0, 24.2, -1.6), (-3.8, 24.5, 1.6), (-2.6, 23.4, 3.0)], [.42, .42], f, segs=6, n=22, density=4, name='himo')
    for q in ((.2, 17.8, -3.0),):
        c.lathe([(.02, 1.0), (.8, .65), (.95, 0), (.8, -.65), (.02, -1.0)], f, center=q, segs=8, density=4)
    return m


# ---------------------------------------------------------------- 緋龍槍
HI_NUNO = (0x4E0810, 0xB4141C, 0xF2603A)        # 緋の絹
HAGANE = (0x3A3E4C, 0x9AA4B4, 0xF6F8FA)


@layer
def hamon(c, seed=0):
    """刃: 地は青黒い鋼、刃先は白い焼き。境目は炎のように立つ乱れ刃"""
    x = np.abs(c.U * 2 - 1)                         # 1=刃先
    t = c.t
    wave = .50 + .13 * np.sin(t * 2.4 + seed) + .09 * np.sin(t * 5.3 + seed * 2) - .10 * (((t * .62 + seed * .3) % 1) < .22)
    c.base(HAGANE, .40)
    c.tone += .10 * np.sin(x * 5 + t * .5) + (c.n3(1.2, 3) - .5) * .10
    c.tone = np.where(x > wave, .80 + .08 * (x > .86), c.tone)
    c.tone = np.where(np.abs(x - wave) < .07, .97, c.tone)
    c.tone = np.where(x < .10, .74, c.tone)         # 鎬の照り
    c.edge, c.ao = 0, .5


def ha(b, path, width, thick, mat, normal=(1, 0, 0), n=10, **k):
    """両刃の刃。path に沿い、幅は normal に直角。鎬が立つ菱形の断面"""
    from nk.mathx import bezier
    Q = bezier([V(p) for p in path], n)
    nr = norm(V(normal))
    ts = np.linspace(0, 1, len(Q))
    for s in (1, -1):
        g = []
        for i, (q, t) in enumerate(zip(Q, ts)):
            ax = norm(Q[min(i + 1, len(Q) - 1)] - Q[max(i - 1, 0)])
            sd = np.cross(ax, nr)
            w, h = float(np.interp(t, *width)) / 2, thick / 2 * float(np.interp(t, (0, .7, 1), (1, .8, .08)))
            g.append([q - sd * w, q + nr * s * h, q + sd * w])
        G = np.array(g)
        if np.cross(G[1, 0] - G[0, 0], G[0, -1] - G[0, 0]) @ (nr * s) < 0:
            G = G[:, ::-1]
        b.surface(G, mat, two_sided=False, smooth=False, density=k.get('density', 5), name=k.get('name', 'ha'))


@layer
def fukinagashi(c, end=False, seed=0):
    """緋の絹。両の縁に金、地に薄く雲。先は燕の尾に裂ける"""
    x = np.abs(c.U * 2 - 1)
    q = np.stack([c.P[..., 2] * .30, c.P[..., 0] * .8 + c.P[..., 1] * .5, c.P[..., 2] * 0 + seed], -1)
    n = noise(q, 1, 21 + seed)
    c.base(HI_NUNO, .50)
    c.tone += (n - .5) * .34 + .08 * np.sin(c.U * 9 + n * 5)
    c.tone[np.abs(n - .56) < .035] += .20
    c.fill((0x8A4A12, 0xE2A436, 0xFFE9A0), x > .80, .58 + .2 * (n > .5))
    c.tone[(x > .70) & (x < .80)] -= .16
    if end:
        c.a[(x < (c.V - .30) * 1.15)] = 0
    c.edge, c.ao = 0, .3


def hiryuusou(density=3, model=None, parent=None, cloth_=True):
    """緋龍槍。黒漆の長柄、金の石突、翼のように三枚ずつ反った十文字の穂、首に緋の吹き流しが三本（1.6 ブロック）"""
    m = model or Model('item/hiryuusou', density, seed=23, max_size=1024)
    ax0 = 'e' if parent else 'root'
    b = m.bone(ax0, parent)
    kuro, shu = lacquer(KURO_U, tone=.42, at=.3), lacquer((0x4A0810, 0xA8161A, 0xF0603C), tone=.52, at=.3)
    ax = dict(axis='z', segs=10, density=4)
    prof = lambda *p: [(r, -z) for r, z in sorted(p, key=lambda q: q[1])]
    b.lathe(prof((1.02, -17.6), (.98, -8), (.98, 6), (1.04, 15.4)), kuro, name='shaft', **ax)
    # 巻き: 握りの前後。朱の糸を菱に
    b.lathe(prof((1.12, -5.4), (1.20, -5.0), (1.16, 9.6), (1.08, 10.0)), rope((0x3A0A10, 0x8E1A1C, 0xD84A30), pitch=.9, tone=.44, along='y'), name='maki', **ax)
    for z in (-15.2, -12.4, -9.6, -6.0, 10.6, 13.2):
        b.lathe(prof((1.04, z - .55), (1.28, z - .35), (1.34, z), (1.28, z + .35), (1.04, z + .55)), gold(tone=.52), name='kin', **ax)
    for z in (-13.8, -11.0):
        b.lathe(prof((1.03, z - .9), (1.09, z - .8), (1.09, z + .8), (1.03, z + .9)), shu, name='shu', **ax)
    # 石突: 金の龍の爪が玉を掴む
    b.lathe(prof((1.1, 14.6), (1.5, 15.0), (1.58, 16.0), (1.25, 17.0), (.9, 17.4)), gold(tone=.48), name='ishi', **ax)
    b.lathe(prof((.02, 16.9), (.92, 17.3), (1.18, 18.2), (.9, 19.1), (.02, 19.4)), shu, name='tama', axis='z', segs=8, density=4)
    for i in range(4):
        a = math.pi / 4 + i * math.pi / 2
        d = V(math.cos(a), math.sin(a), 0)
        b.horn([d * 1.2 + V(0, 0, 16.6), d * 1.65 + V(0, 0, 18.2), d * .55 + V(0, 0, 20.4)], .36, gold(tone=.58), segs=4, n=4, density=4, name='tsume')
    # 首: 逆立つ金の鱗が三段、朱の環
    b.lathe(prof((1.05, -17.0), (1.9, -17.6), (2.05, -18.3), (1.7, -19.0)), shu, name='kubi', **ax)
    b.torus((0, 0, -17.5), 1.75, .34, gold(tone=.56), segs=12, ring=5, density=4)
    b.lathe(prof((1.75, -18.8), (1.55, -20.2), (1.25, -21.8), (.8, -22.6)), gold(tone=.42), name='habaki', **ax)
    for r, (z, R_, l) in enumerate(((-18.7, 1.75, 2.2), (-19.9, 1.55, 2.0), (-21.0, 1.32, 1.8))):
        for i in range(6):
            a = (i + .5 * (r % 2)) * math.pi / 3
            d = V(math.cos(a), math.sin(a), 0)
            b.petal(d * (R_ - .1) + V(0, 0, z), d * (R_ + .12) + V(0, 0, z - l), 1.6, gold(tone=.50 + .05 * r) + hem((0x5A2A08, 0xB87820, 0xFFE9A0), .3, sides='tlr', line=False), normal=d, curl=.10, cup=-.3, n=3, density=4, name='uroko')
    # 穂: 中央の直刃と、左右に三枚ずつの羽の刃。面は YZ
    ha(b, [(0, 0, -21.6), (0, 0, -25.4), (0, 0, -29.4), (0, 0, -34.0)], ((0, .10, .30, .62, .86, 1), (1.5, 2.3, 1.7, 2.3, 1.5, .02)), 1.0, hamon(0), n=12)
    for s in (1, -1):
        for i, (path, w, th) in enumerate((
                ([(0, .7, -20.8), (0, 3.6, -20.2), (0, 7.0, -22.4), (0, 8.8, -28.6)], ((0, .25, .6, .85, 1), (1.8, 3.1, 2.8, 1.7, .02)), .85),
                ([(0, .8, -20.0), (0, 4.0, -18.8), (0, 7.6, -19.4), (0, 10.6, -23.0)], ((0, .3, .7, 1), (1.6, 2.7, 2.1, .02)), .66),
                ([(0, .9, -19.2), (0, 3.4, -17.6), (0, 6.4, -17.0), (0, 9.4, -18.2)], ((0, .3, .7, 1), (1.3, 2.2, 1.6, .02)), .52))):
            ha(b, [(x + .02 * i, y * s, z) for x, y, z in path], w, th, hamon(i + 1), n=8, name='hane')
        b.horn([(0, .9 * s, -19.0), (0, 2.6 * s, -18.6), (0, 4.4 * s, -19.6)], .62, gold(tone=.55), segs=5, n=5, density=4, name='kin')
    b.lathe([(.02, .9), (.85, .6), (1.0, 0), (.85, -.6), (.02, -.9)], lacquer((0x7A0A10, 0xE02A1E, 0xFFB07A), tone=.6, at=.35), center=(0, 0, -21.7), axis='x', segs=8, density=5, name='gyoku')
    m.locator('tip', ax0, (0, 0, -33.6))
    m.locator('kubi', ax0, (0, 0, -18))
    m.locator('ishi', ax0, (0, 0, 19.6))
    if not cloth_:
        return m
    # 吹き流し: 根は環に結ばれ、柄に沿って後ろへ流れる。節ごとに遅れて揺れる
    n, L_ = 11, 25.6
    for j, (a, bend, w0) in enumerate(((90, .30, 3.5), (208, -.34, 3.0), (332, .30, 3.0))):
        d = V(math.cos(math.radians(a)), math.sin(math.radians(a)), 0)
        sd = V(-d[1], d[0], 0)
        b.torus(d * 1.95 + V(0, 0, -17.4), .42, .17, gold(tone=.55), segs=7, ring=4, axis='z', density=4)
        P_ = [d * 2.1 + V(0, 0, -17.2)]
        for i in range(n):
            t = i / (n - 1)
            e = norm(d * (.75 * (1 - t) ** 2 + .10) + sd * bend * math.sin(t * 5 + j) + V(0, -.22 * t, 1))
            P_.append(P_[-1] + e * L_ / n)
        prev, G = ax0, []
        for i, p in enumerate(P_):
            t = i / n
            tw = .9 * math.sin(t * 4.2 + j * 2) * t          # 帯の面がゆるく捻れる
            ws = sd * math.cos(tw) + d * math.sin(tw)
            ww = w0 / 2 * float(np.interp(t, (0, .08, .5, 1), (.30, .85, 1.0, 1.18)))
            G.append([p - ws * ww, p + d * .22 * math.cos(tw), p + ws * ww])
        for i in range(n):
            s = i / n
            bb = m.bone(f'nagare_{j}_{i}', prev, P_[i], dyn=dict(stiff=.10 - .05 * s, damp=.88, grav=.26, drag=1.0, limit=[100 if i == 0 else 42, 100 if i == 0 else 42, 24]))
            prev = bb.name
            a0, a1 = np.array(G[i]), np.array(G[i + 1])
            if i < n - 1:
                a1 = a1 + (a1 - a0) * .06
            bb.surface([a0, (a0 + a1) / 2, a1], fukinagashi(end=i == n - 1, seed=j), density=4, two_sided=True, smooth=True, name='nuno')
        m.locator(f'nagare_{j}', prev, P_[-1])
    return m


def hiryuusou_back():
    """背に斜めに負った姿。穂は右の肩の上、石突きは左の腰"""
    m = Model('wear/hiryuusou_back', 3, seed=23, max_size=1024)
    m.bone('chest', None, (0, 18, 0))
    grip, d = V(-1.0, 14.6, 4.2), norm(V(.52, .85, .04))
    hiryuusou(model=m, parent='chest')
    for n in m.order:
        if n == 'chest':
            continue
        b = m.bones[n]
        b.pivot = b.pivot + grip
        for e in b.elems:
            e.pivot = e.pivot + grip
            for q in e.patches:
                q.grid = q.grid + grip
                if q.box is not None:
                    q.box = (V(q.box[0]) + grip, V(q.box[1]) + grip)
    for k in m.locators.values():
        k['pos'] = [a + b for a, b in zip(k['pos'], grip)]
    x = norm(np.cross(V(0, 0, 1), d))
    m.bones['e'].rot = V(to_euler(np.stack([norm(np.cross(np.cross(-d, x), -d)), np.cross(-d, x), -d], 1), V(0, 0, 0)))
    f = rope('shu', pitch=.9, tone=.5)
    m.bones['chest'].tube([(-4.35, 13.6, 2.0), (-4.7, 13.0, 0), (-3.6, 14.2, -2.5), (0, 17.9, -2.75), (3.2, 21.8, -2.6), (4.0, 24.2, -1.6), (3.8, 24.5, 1.6), (2.6, 23.4, 3.0)], [.42, .42], f, segs=6, n=22, density=4, name='himo')
    m.bones['chest'].lathe([(.02, 1.0), (.8, .65), (.95, 0), (.8, -.65), (.02, -1.0)], gold(tone=.5), center=(-.2, 17.8, -3.0), segs=8, density=4)
    return m


# ---------------------------------------------------------------- 墨の首巻
def kubi_cloth(edge='btlr'):
    f = cloth((0x0C0A10, 0x201C26, 0x4A4454), fold=.28, weave=.6, tone=.5)
    return f + hem((0x7A1812, 0xC2341F, 0xF0774A), .55, sides=edge, line=False)


def sumi_no_kubimaki(density=3):
    """首に二重に巻き、背へ二本垂らす。長いほうは 2.5 ブロック"""
    m = Model('wear/sumi_no_kubimaki', density, seed=5, max_size=512)
    c = m.bone('chest', None, (0, 18, 0))
    f = kubi_cloth('tb')
    # 襟元: ずれて重なる三つの輪
    for y, r, h, tilt, sq in ((23.4, 4.55, 1.35, (6, 0, 4), .35), (24.4, 4.3, 1.25, (-5, 0, -5), .3), (22.7, 4.35, 1.1, (9, 8, -3), .4)):
        c.lathe([(r - .55, y + h * .7), (r + .1, y + h * .35), (r + .25, y - h * .2), (r - .1, y - h * .6), (r - .7, y - h * .7)], f, segs=14, square=sq, rot=tilt, pivot=(0, y, 0), density=4, two_sided=True, name='wa')
    # 前の結び目がわりの折り込み
    c.surface([[(-2.2, 23.9, -5.15), (.2, 24.3, -5.6), (2.4, 23.5, -5.0)], [(-1.4, 22.4, -5.1), (.5, 22.2, -5.7), (2.2, 22.0, -4.9)], [(-.4, 21.0, -4.0), (.9, 20.6, -4.4), (1.9, 20.8, -3.7)]], kubi_cloth('lrb'), density=4, two_sided=True)
    for tag, x, segs, L, w, lean in (('a', 1.7, 8, 40.0, 5.2, .06), ('b', -2.0, 6, 27.0, 4.4, -.10)):
        n = segs
        # 立っていても裾は後ろへ流れる（束縛姿勢＝重さと風が釣り合った形）
        pts = [V(x, 23.2, 4.4)]
        for i in range(n):
            a = math.radians(8 + (74 if tag == 'a' else 52) * smoothstep(0, 1, i / (n - 1)))
            pts.append(pts[-1] + V(lean, -math.cos(a), math.sin(a)) * (L / n) + V(.3 * math.sin(i * 1.3), 0, 0))
        prev = 'chest'
        G = []
        for i, p in enumerate(pts):
            q = i / n
            ww = w / 2 * float(np.interp(q, (0, .12, .6, 1), (.55, .92, 1.0, 1.16)))
            G.append([p + V(-ww, 0, 0), p + V(-ww * .33, 0, .35 * (1 if i % 2 else -1)), p + V(ww * .33, 0, -.35 * (1 if i % 2 else -1)), p + V(ww, 0, 0)])
        for i in range(n):
            soft = i / n
            b = m.bone(f'nuno_{tag}{i + 1}', prev, pts[i], dyn=dict(stiff=.15 - .06 * soft, damp=.86, grav=.34, drag=1.0, air=.42, limit=[95 if i == 0 else 48, 40, 30]))
            prev = b.name
            a, z = np.array(G[i]), np.array(G[i + 1])
            if i < n - 1:
                z = z + (np.array(G[i + 1]) - a) * .03
            rows = [a + (z - a) * t for t in (0, .5, 1)]
            if i == n - 1:       # 端は斜めに裁つ
                rows[-1] = rows[-1] + np.array([[0, 2.2, 0], [0, .8, 0], [0, -.8, 0], [0, -2.2, 0]])
            b.surface(rows, kubi_cloth('lrb' if i == n - 1 else 'lr'), density=4, two_sided=True, smooth=True, name='nuno')
        m.locator(f'tip_{tag}', prev, pts[-1])
    return m


if __name__ == '__main__':
    from nk.render import turntable
    for k in (sumi_no_kubimaki(), oofude_back(), hiryuusou_back()):
        k.finish()
        k.save()
        if len(sys.argv) > 2:
            turntable(k, f'{sys.argv[2]}_{k.path.split("/")[-1]}.png', n=4, cols=4)
