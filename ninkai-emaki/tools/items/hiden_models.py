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
    grip, d = V(5.6, 14.6, 4.6), norm(V(-.60, .80, .05))
    oofude(model=m, parent='chest')
    for n in m.order:                       # 握りの位置へずらし、根の骨だけを傾ける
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
    x = norm(np.cross(V(0, 0, 1), d))       # -Z を d へ
    m.bones['jiku'].rot = V(to_euler(np.stack([norm(np.cross(np.cross(-d, x), -d)), np.cross(-d, x), -d], 1), V(0, 0, 0)))
    c = m.bones['chest']
    f = rope('shu', pitch=.9, tone=.5)
    c.tube([(4.35, 13.6, 2.0), (4.7, 13.0, 0), (3.6, 14.2, -2.5), (0, 17.9, -2.75), (-3.2, 21.8, -2.6), (-4.0, 24.2, -1.6), (-3.8, 24.5, 1.6), (-2.6, 23.4, 3.0)], [.42, .42], f, segs=6, n=22, density=4, name='himo')
    for q in ((.2, 17.8, -3.0),):
        c.lathe([(.02, 1.0), (.8, .65), (.95, 0), (.8, -.65), (.02, -1.0)], f, center=q, segs=8, density=4)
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
            b = m.bone(f'nuno_{tag}{i + 1}', prev, pts[i], dyn=dict(stiff=.15 - .06 * soft, damp=.86, grav=.34, drag=1.0, limit=[95 if i == 0 else 48, 40, 30]))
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
    for k in (sumi_no_kubimaki(), oofude_back()):
        k.finish()
        k.save()
        if len(sys.argv) > 2:
            turntable(k, f'{sys.argv[2]}_{k.path.split("/")[-1]}.png', n=4, cols=4)
