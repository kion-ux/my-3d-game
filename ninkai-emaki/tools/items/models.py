"""手に持つ・投げる・食べる品の立体。握り=(0,0,0)、刃や先は -Z、上は +Y。
python3 tools/items/build.py model [名前…] [--sheet 出力.png]"""
import json
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))
from nk.model import ASSETS, Model  # noqa: E402
from nk.paint import *  # noqa: E402,F403
from nk.paint import layer  # noqa: E402
from tools_art import glyph  # noqa: E402

ITEMS, SHOW = {}, {}


def item(show=None):
    """show=持ち方({置き場所: …})。省略した置き場所は NkItemDisplay の既定"""
    def f(fn):
        ITEMS[fn.__name__] = fn
        SHOW[fn.__name__] = show or {}
        return fn
    return f


def P(x, y, z, rx=0, ry=0, rz=0, s=1.0, fit=False):
    d = {'pos': [x, y, z], 'rot': [rx, ry, rz], 'scale': s}
    if fit:
        d['fit'] = True
    return d


def write_display(name):
    d = SHOW[name]
    p = f'{ASSETS}/nk_models/item/{name}.display.json'
    if d:
        with open(p, 'w', encoding='utf-8') as f:
            json.dump(d, f, ensure_ascii=False)
    elif os.path.exists(p):
        os.remove(p)


# 掌にのせて見せる物・つまむ物の既定の持ち方
def palm(s=1.0, y=0.0, yaw=0, ty=None):
    return {'firstperson_righthand': P(-1.6, 1.4 + y, .6, 8, 24 + yaw, 0, s * .8), 'thirdperson_righthand': P(0, 0, -1.2, 90, 0, 0, s * .82),
            'ground': P(0, 2, 0, 0, 0, 0, .5, True), 'fixed': P(0, 0, 0, 20, 30, 0, .9, True)}


@layer
def fine_grain(c, k=.1, f=2.2, seed=0):
    c.tone += (c.n3(f, seed, 2) - .5) * k * 2


@layer
def speck(c, r, amount=.2, f=2.4, seed=0, tone=.5):
    c.fill(r, c.n3(f, seed) > 1 - amount, tone)


# ---------------------------------------------------------------- 忍具
def kunai_body(b, tag=False):
    st = steel(period=6, seed=2, tone=.52)
    # 刃: 菱形断面の葉形。稜線で明暗が割れる
    prof = [(-2.4, .5, .42), (-3.2, .95, .5), (-5.0, 1.85, .52), (-8.4, 1.25, .4), (-13.0, .03, .03)]
    for sx in (1, -1):
        for sy in (1, -1):
            g = [[(0, sy * hy, z), (sx * wx, 0, z)] for z, wx, hy in prof]
            if sx * sy > 0:
                g = [r[::-1] for r in g]
            b.surface(g, st + hem(delta=.34, sides='r' if sx * sy < 0 else 'l', line=False), density=5, two_sided=False, smooth=False, name='blade')
    b.lathe([(.55, 2.7), (.98, 2.45), (1.0, 2.0), (.7, 1.7)], steel('tetsu', tone=.36), axis='z', segs=8, density=4)
    b.lathe([(.62, 1.9), (.70, 1.0), (.60, -1.2), (.66, -3.2)], bandage('shu', width=.95, slant=.5, dirt=.2), axis='z', segs=8, density=5)
    b.lathe([(.6, -3.0), (.78, -3.2), (.78, -3.7), (.5, -3.9)], steel(tone=.4), axis='z', segs=8, density=4)
    b.torus((0, 0, 5.15), 1.35, .36, steel(period=3, tone=.5), axis='y', segs=14, ring=6, density=4)


@item({'gui': 'flat', 'firstperson_righthand': P(-1.6, 1.8, 1.0, 34, 16, 0, .95), 'thirdperson_righthand': P(0, 0, -.6, 0, 0, 0, 1.0), 'fixed': P(0, 0, 0, 0, 90, 45, .95, True)})
def kunai(density=3):
    m = Model('item/kunai', density)
    kunai_body(m.bone('root'))
    return m


def tag_mat(ch='爆', burn=False, ink='enji'):
    rows = glyph(ch, 15)
    def f(c):
        (paper(tone=.62) + hem('shu', .34, sides='btlr', line=False))(c)
        if c.face in ('surf', 'front'):
            art(rows, {'#': 'sumi', '+': ('tone', -.25)}, tone=.18)(c)
    return f


@item({'gui': 'flat', 'firstperson_righthand': P(-1.6, 1.8, 1.0, 34, 16, 0, .95), 'fixed': P(0, 0, 0, 0, 90, 45, .95, True)})
def bakufu_kunai(density=3):
    m = Model('item/bakufu_kunai', density)
    b = m.bone('root')
    kunai_body(b)
    b.lathe([(.86, 1.9), (.92, 1.5), (.86, 1.1)], rope('kin', .5, along='x'), axis='z', segs=8, density=5)
    # 柄に結んだ札。風で後ろへなびく
    rows = glyph('爆', 15)
    prev = 'root'
    for i in range(4):
        z0, z1 = -.9 + i * 1.9, -.9 + (i + 1) * 1.9
        k = m.bone(f'fuda_{i + 1}', prev, (0, -.9, z0), dyn=dict(stiff=.06, damp=.84, grav=.5, drag=.95, limit=[80, 40, 50], wind=1.8))
        w = 1.75

        def mat(c, i=i):
            (paper(tone=.62) + hem('shu', .3, sides='lr' + ('b' if i == 3 else ''), line=False))(c)
            H = len(rows)
            n = c.h
            sub = rows[max(0, i * n - 6):max(0, i * n - 6) + n] if i else [''] * 6 + rows[:max(0, n - 6)]
            pad = [r.center(c.w, '.') if len(r) < c.w else r for r in sub] or ['']
            art(pad, {'#': 'sumi', '+': ('tone', -.25)}, at=(0, 0), tone=.18)(c)
        k.surface([[(-w, -.9, z0), (w, -.9, z0)], [(-w, -.9, z1), (w, -.9, z1)]], mat, density=4.5, smooth=False, name='fuda')
        prev = k.name
    m.locator('fuse', 'fuda_4', (0, -.9, 6.7))
    return m


@item({'gui': 'flat', 'firstperson_righthand': P(-1.4, 2.2, -1.0, 12, 52, 62, 1.0), 'thirdperson_righthand': P(0, 0, -2.2, 0, 0, 90, 1.0), 'fixed': P(0, 0, 0, 90, 0, 20, .95, True),
       'ground': P(0, 1.2, 0, 8, 0, 0, .5, True)})
def shuriken(density=3):
    """四方手裏剣。XZ 平面に寝かせ、中心が原点。各刃は鎬を持ち、片刃に研いである"""
    m = Model('item/shuriken', density)
    b = m.bone('root')
    R0, Rm = 5.4, 1.75
    st = steel(period=5, tone=.50, seed=4)
    for i in range(4):
        a = math.radians(90 * i)
        def rot(p):
            x, y, z = p
            return (x * math.cos(a) + z * math.sin(a), y, -x * math.sin(a) + z * math.cos(a))
        q = math.radians(45)
        L, Rr = (-Rm * math.sin(q), 0, -Rm * math.cos(q)), (Rm * math.sin(q), 0, -Rm * math.cos(q))
        tip = (-.55, 0, -R0)
        for sy in (1, -1):
            c0, c1 = (0, .42 * sy, -.95), (-.2, .30 * sy, -2.7)
            for side, pt in ((-1, L), (1, Rr)):
                g = [[c0, pt], [c1, tuple(np.array(pt) * .5 + np.array(tip) * .5)], [tip, tip]]
                if (side * sy) > 0:
                    g = [r[::-1] for r in g]
                g = [[rot(p) for p in r] for r in g]
                b.surface(g, st + hem(delta=.36, sides='l' if side * sy > 0 else 'r', line=False), density=5, two_sided=False, smooth=False, name='blade')
    b.lathe([(.55, .5), (1.3, .5), (1.45, .3), (1.45, -.3), (1.3, -.5), (.55, -.5), (.55, .5)], steel(tone=.40, period=3), segs=14, density=5, smooth=False)
    return m


@item({'gui': 'flat', 'firstperson_righthand': P(-1.6, 2.0, .4, 30, 18, 0, 1.0), 'fixed': P(0, 0, 0, 0, 90, 45, .95, True)})
def senbon(density=4):
    """手には三本を指に挟む体で束ねる。飛ぶのは needle だけ"""
    m = Model('item/senbon', density)
    b = m.bone('root')
    n = m.bone('needle', 'root')
    ex = m.bone('extra', 'root')
    st = steel('tetsu', tone=.66, period=3)
    def needle(k, x, yaw):
        q = math.radians(yaw)
        f = lambda z: (x + math.sin(q) * -z, 0, math.cos(q) * z)
        k.tube([f(4.6), f(2), f(-6), f(-10.4)], [.05, .20, .19, .02], st, segs=5, n=5, density=5)
        k.tube([f(1.9), f(.2)], [.27, .27], bandage('shu', width=.5, slant=.4, dirt=0), segs=6, n=1, density=5)
    needle(n, 0, 0)
    needle(ex, .75, 7)
    needle(ex, -.75, -7)
    return m


@item({'gui': 'flat', 'firstperson_righthand': P(-2.5, -1.0, -6.0, 6, 62, 74, .82), 'thirdperson_righthand': P(0, 0, -1.0, 0, 0, 90, 1.0), 'fixed': P(0, 0, 0, 90, 0, 0, 1.0, True),
       'ground': P(0, 2, 0, 0, 0, 0, .9, True)})
def oofuusha(density=2):
    """大風車手裏剣。四枚の大刃が軸で重なって畳める。blade_1..4 を Y 軸で開く(畳み=0度)"""
    m = Model('item/oofuusha', density)
    b = m.bone('root')
    L = 17.5
    st = steel(period=9, tone=.46, seed=6)
    for i in range(4):
        y = .72 - i * .48
        k = m.bone(f'blade_{i + 1}', 'root', (0, 0, 0))
        # 反りのある鎌形。前縁は研ぎ、背は黒い焼き
        lead = [(1.2, -.8), (4.1, -4.4), (5.0, -8.8), (3.5, -14.0), (-2.4, -L)]
        back = [(-1.2, -.8), (-1.9, -4.0), (-2.5, -8.2), (-3.1, -13.2), (-2.4, -L)]
        mid = [(.0, -.8), (1.1, -4.2), (1.4, -8.5), (.4, -13.6), (-2.4, -L)]
        for sy in (1, -1):
            g1 = [[(a[0], y + .24 * sy, a[1]), (c[0], y, c[1])] for a, c in zip(mid, lead)]
            g2 = [[(c[0], y + .10 * sy, c[1]), (a[0], y + .24 * sy, a[1])] for a, c in zip(mid, back)]
            if sy > 0:
                g1, g2 = [r[::-1] for r in g1], [r[::-1] for r in g2]
            k.surface(g1, st + hem(delta=.40, sides='l' if sy > 0 else 'r', line=False), density=3, two_sided=False, smooth=False, name='ha')
            k.surface(g2, steel('kuro', tone=.55, period=11, seed=i), density=3, two_sided=False, smooth=False, name='se')
            # 青緑の漆で入れた風の筋
            w = [(-.35, -3.4), (-.45, -6.2), (-.7, -9.4), (-1.3, -12.6)]
            g3 = [[(x - q, y + (.10 + .05) * sy + .05 * sy, z), (x + q, y + .25 * sy, z)] for (x, z), q in zip(w, (.15, .75, .75, .15))]
            if sy < 0:
                g3 = [r[::-1] for r in g3]
            k.surface(g3, lacquer(0x2F7F72, tone=.55), density=4, two_sided=False, smooth=False, name='kaze', occlude=False)
        k.lathe([(1.5, y + .24), (1.75, y + .1), (1.75, y - .1), (1.5, y - .24)], steel(tone=.35, period=4), segs=12, density=3)
    b.lathe([(.7, 1.35), (1.35, 1.3), (1.5, 1.0), (1.5, -1.0), (1.35, -1.3), (.7, -1.35), (.7, 1.35)], gold(tone=.5), segs=14, density=4, smooth=False)
    b.lathe([(.8, .9), (.8, -.9)], bandage('shu', width=.7), segs=10, density=4)
    return m


@item({'gui': 'flat', 'firstperson_righthand': P(-1.4, 4.2, -1.2, -16, 16, 5, .85), 'thirdperson_righthand': P(0, .4, -4, -70, 0, 0, .9), 'fixed': P(0, 0, 0, 0, 0, 0, .95, True)})
def bakufu(density=4):
    """爆符。XY 平面に立ち、文字は +Z を向く。下(-Y)から燃える"""
    m = Model('item/bakufu', density)
    b = m.bone('root')
    rows = glyph('爆', 21)

    def mat(c):
        (paper(tone=.60) + fine_grain(.06, 3))(c)
        # 朱の二重枠と封の印
        ix, iy = c.ix, c.iy
        e = np.minimum(np.minimum(ix, c.w - 1 - ix), np.minimum(iy, c.h - 1 - iy))
        c.fill('shu', (e == 1) | ((e == 3) & ((ix + iy) % 3 != 0)), .52)
        art(rows, {'#': 'sumi', '+': ('tone', -.28)}, at=((c.w - len(rows[0])) / 2 / c.dens, 2.7), tone=.16)(c)
        art(['..#..', '.###.', '##.##', '.###.', '..#..'], {'#': 'shu'}, at=((c.w - 5) / 2 / c.dens, .95), tone=.45)(c)
        art(['#.#.#', '#.#.#', '.###.', '..#..'], {'#': 'shu'}, at=((c.w - 5) / 2 / c.dens, 10.0), tone=.45)(c)
    W, H = 3.2, 6.0
    g = []
    for i in range(5):
        t = i / 4
        y = H - 2 * H * t
        g.append([(-W, y, .05 + .5 * t ** 3), (0, y, .10 + .35 * t ** 3), (W, y, .05 + .65 * t ** 3)])
    b.surface(g, mat, density=4, name='front', two_sided=False, smooth=True)
    b.surface([[(x, y, z - .06) for x, y, z in r[::-1]] for r in g], paper(tone=.44), density=2, two_sided=False, smooth=True, name='back')
    m.locator('fuse', 'root', (0, -H, .4))
    return m


def bomb(name, body, band, cap, density=3):
    m = Model(f'item/{name}', density)
    b = m.bone('root')
    r = 2.7
    prof = [(math.sin(math.pi * i / 10) * r + .001, math.cos(math.pi * i / 10) * r) for i in range(11)]
    b.lathe(prof, body, segs=12, density=4)
    for sc in band:
        sc(b, r)
    b.lathe([(.5, 3.35), (.85, 3.2), (.95, 2.5), (1.15, 2.35)], cap, segs=10, density=4)
    b.tube([(0, 3.2, 0), (.1, 4.4, 0), (.9, 5.0, .2), (1.9, 4.7, .3)], [.26, .24, .2], rope('hotai', .5), segs=5, n=6, density=5)
    m.locator('fuse', 'root', (1.95, 4.7, .3))
    return m


HOLD_BALL = {'gui': 'flat', 'firstperson_righthand': P(-1.6, 2.6, -1.2, 10, 20, -8, 1.0), 'thirdperson_righthand': P(0, .2, -1.6, 90, 0, 0, .95), 'fixed': P(0, 0, 0, 0, 0, 0, .9, True)}


@item(HOLD_BALL)
def kemuridama(density=3):
    def wave(c):
        (cloth('ai', fold=.4, weave=.5) + hem(delta=.2, sides='tb', line=False))(c)
        x = (c.X * 1.1) % 2.4
        c.fill('washi', np.abs(c.Y - (c.hpx / 2 + .42 * np.sin(c.X * 2.1))) < .17, .7)
    return bomb('kemuridama', stone('nezu', tone=.36) + fine_grain(.10, 1.4) + speck('kuro', .16, 2.2, 5, .5), [
        lambda b, r: b.lathe([(r * .965, .95), (r * 1.035, .5), (r * 1.045, -.2), (r * .98, -.75)], wave, segs=12, density=4)], bandage('shu', width=.5))


@item(HOLD_BALL)
def hikaridama(density=3):
    def cord(b, r):
        b.torus((0, 0, 0), r + .04, .22, rope('shu', .6, along='y'), axis='x', segs=16, ring=5, density=4)
        b.torus((0, 0, 0), r + .04, .22, rope('shu', .6, along='y'), axis='z', segs=16, ring=5, density=4)
        b.torus((0, .1, 0), r + .04, .20, rope('kin', .6, along='y'), axis='y', segs=16, ring=5, density=4)

    def star(b, r):
        for z in (-1, 1):
            b.cbox((0, 0, z * (r + .22)), (1.2, 1.2, .3), gold(tone=.7), rot=(0, 0, 45), density=4)
    return bomb('hikaridama', paper('washi', tone=.58) + hem(delta=-.05, sides='', line=False) + fine_grain(.07, 1.2), [cord, star], gold())


def spike(b, c, r, rotq, mat, w=.62):
    """撒菱ひとつ。四本の角が四面体の頂点へ伸びる"""
    dirs = [np.array(v, float) / math.sqrt(3) for v in ((1, 1, 1), (-1, -1, 1), (-1, 1, -1), (1, -1, -1))]
    from nk.mathx import euler
    R = euler(rotq)
    a = R @ dirs[0]
    # 一本を真上へ向ける回転をかける
    up = np.array([0, 1, 0.])
    v, cs = np.cross(a, up), float(a @ up)
    K = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
    A = np.eye(3) + K + K @ K / (1 + cs)
    for d in dirs:
        q = A @ (R @ d) * r
        o = np.array(c, float)
        b.tube([o - q * .10, o + q * .4, o + q], [w, w * .62, .02], mat, segs=4, n=3, smooth=False, cap=False, density=5)


@item({'gui': 'flat', 'firstperson_righthand': P(-1.6, 1.4, -1.0, 6, 24, 0, .9), 'thirdperson_righthand': P(0, .2, -1.4, 90, 0, 0, .8), 'ground': P(0, 1, 0, 0, 0, 0, .5, True), 'fixed': P(0, 0, 0, 40, 20, 0, .9, True)})
def makibishi(density=4):
    """手には三つ。地面に散るのは one だけ(原点=接地面の中心)"""
    m = Model('item/makibishi', density)
    b = m.bone('root')
    st = steel('tetsu', tone=.46, period=3, seed=3)
    o = m.bone('one', 'root')
    spike(o, (0, .88, 0), 2.6, (0, 20, 0), st)
    e = m.bone('extra', 'root')
    spike(e, (3.3, .88, 1.4), 2.4, (0, 70, 0), st)
    spike(e, (-.6, .88, 3.6), 2.4, (0, 130, 0), st)
    return m


def hook(b, z0=0.0):
    st = steel('tetsu', tone=.45, period=4, seed=7)
    for i in range(4):
        a = math.radians(45 + 90 * i)
        c, s = math.cos(a), math.sin(a)
        f = lambda r, z: (c * r, s * r, z0 + z)
        b.tube([f(.25, -2.2), f(.7, -5.6), f(2.7, -6.6), f(3.6, -4.6), f(3.75, -2.9)], [.42, .42, .40, .28, .03], st, segs=5, n=8, density=4)
    b.lathe([(.05, 3.6 - z0), (.55, 3.2 - z0), (.62, 1.4 - z0), (.5, -.6 - z0)], st, axis='z', segs=8, density=4)
    b.lathe([(.8, 2.4 - z0), (.95, 2.1 - z0), (.95, 1.5 - z0), (.8, 1.2 - z0)], gold(tone=.45), axis='z', segs=8, density=4)
    b.torus((0, 0, z0 + 1.25), .75, .24, st, axis='x', segs=10, ring=5, density=4)


@item({'gui': 'flat', 'firstperson_righthand': P(-1.4, 1.2, .6, 26, 18, 0, .9), 'thirdperson_righthand': P(0, 0, -1.4, 0, 0, 0, .95), 'fixed': P(0, 0, 0, 0, 90, 45, 1.0, True)})
def kaginawa(density=3):
    m = Model('item/kaginawa', density)
    b = m.bone('root')
    h = m.bone('hook', 'root')
    hook(h, -1.0)
    r = m.bone('coil', 'root', (0, 0, 1))
    rp = rope('wara', .8, along='y')
    for i, (R, x, t) in enumerate(((2.9, -.55, 4), (3.05, 0, -5), (2.95, .55, 3), (2.75, .05, 10))):
        r.torus((x, -2.6, 1.4), R, .36, rp, axis='x', segs=16, ring=5, density=3, rot=(0, t, t), pivot=(0, -2.6, 1.4))
    r.tube([(0, .2, .3), (.2, .9, 1.6), (0, .3, 2.6)], [.36, .36], rp, segs=5, n=4, density=3)
    r.lathe([(.6, .9), (.78, .6), (.78, -.6), (.6, -.9)], bandage('shu', width=.5), center=(0, .15, 1.5), axis='z', segs=8, density=4)
    t = m.chain('end', 'coil', [(0, -5.4, 2.4), (.1, -7.0, 2.8), (.1, -8.8, 2.9)], dyn='tassel')
    t[0].tube([(0, -5.4, 2.4), (.1, -7.0, 2.8)], [.34, .34], rp, segs=5, n=2, density=3)
    t[1].tube([(.1, -7.0, 2.8), (.1, -8.4, 2.9)], [.34, .5], rp, segs=5, n=2, density=3)
    return m


@item()
def kagi(density=3):
    """飛んでいく鉤だけ。原点=縄の結び目、爪の先が -Z"""
    m = Model('item/kagi', density)
    hook(m.bone('root'), -1.9)
    return m


@item({'gui': 'flat', 'firstperson_righthand': P(-1.6, 2.4, -.8, 20, 30, 20, .95), 'thirdperson_righthand': P(0, .2, -1.4, 0, 0, 90, .9), 'fixed': P(0, 0, 0, 0, 0, 30, .95, True)})
def kousen(density=3):
    m = Model('item/kousen', density)
    b = m.bone('root')
    w = wood('ki', tone=.46)

    def thread(c):
        c.base('tetsu', .6)
        c.tone += np.interp((c.Y * 1.25) % 1, [0, .3, .6, 1], [-.28, .10, .26, -.28]) + .10 * np.sin(c.X * 1.7)
        c.edge = .4
    for y in (3.1, -3.1):
        b.lathe([(.35, y + .62), (2.3, y + .55), (2.6, y + .25), (2.6, y - .25), (2.3, y - .55), (.35, y - .62)], w, segs=12, density=3, smooth=False)
    b.lathe([(.8, 2.6), (1.75, 2.4), (2.05, 0), (1.75, -2.4), (.8, -2.6)], thread, segs=12, density=5)
    b.torus((0, 0, 0), 2.08, .16, flat('shu'), axis='y', segs=12, ring=4, density=4)
    t = m.chain('ito', 'root', [(1.9, -.6, -.9), (2.6, -2.6, -1.2), (2.5, -5.0, -1.2), (2.9, -7.2, -1.0)], dyn='tassel')
    pts = [(1.9, -.6, -.9), (2.6, -2.6, -1.2), (2.5, -5.0, -1.2), (2.9, -7.2, -1.0)]
    for i, k in enumerate(t):
        k.tube([pts[i], pts[i + 1]], [.09, .09], steel(tone=.75), segs=4, n=1, density=4)
    return m


@item({'gui': 'flat', 'firstperson_righthand': P(-1.4, 2.6, -.4, 58, 18, 6, .95), 'thirdperson_righthand': P(0, .4, -3, 90, 0, 0, .9), 'fixed': P(0, 0, 0, 90, 0, 0, .95, True)})
def migawari_fuda(density=4):
    """人形の札。XZ 平面、頭が -Z、+Y が表"""
    m = Model('item/migawari_fuda', density)
    b = m.bone('root')
    rows = glyph('身', 15)
    S = ['....######....', '...########...', '...########...', '...########...', '....######....', '.....####.....', '##############', '##############', '##############', '##############',
         '...########...', '...########...', '...########...', '..##########..', '..##########..', '.############.', '.############.', '######..######', '#####....#####']

    def keep(c):
        j = np.clip((c.V * len(S)).astype(int), 0, len(S) - 1)
        i = np.clip((c.U * 14).astype(int), 0, 13)
        return np.array([[S[j[y, x]][i[y, x]] == '#' for x in range(c.w)] for y in range(c.h)])

    def face(c):
        (paper(tone=.62) + fine_grain(.05, 3))(c)
        art(rows, {'#': 'sumi', '+': ('tone', -.25)}, at=((c.w - len(rows[0])) / 2 / c.dens, 4.4), tone=.18)(c)
        art(['#..#'], {'#': 'sumi'}, at=((c.w - 4) / 2 / c.dens, 1.5), tone=.2)(c)
        art(['.#.', '###', '###'], {'#': 'shu'}, at=((c.w - 3) / 2 / c.dens, 8.7), tone=.5)(c)
        hole(keep)(c)
    W, H = 3.9, 5.4
    g = [[(-W, .3 * math.sin(i * .9) * .4, -H + 2 * H * i / 4), (0, .25, -H + 2 * H * i / 4), (W, .3 * math.sin(i * 1.3 + 1) * .4, -H + 2 * H * i / 4)] for i in range(5)]
    b.surface(g, face, density=4, two_sided=False, name='front')
    b.surface([[(x, y - .05, z) for x, y, z in r[::-1]] for r in g], L_(paper(tone=.42), hole(lambda c: keep(c)[:, ::-1])), density=4, two_sided=False, name='back')
    return m


def L_(*a):
    from nk.paint import L
    return L(*a)


# ---------------------------------------------------------------- 巻物
RANKS = 'edcbas'
SHOW_RANK = ('s', 'katon', 0xE0541E)
SCROLL_HOLD = {'gui': 'flat', 'firstperson_righthand': P(-1.6, 2.0, 0, 30, 34, 58, .92), 'thirdperson_righthand': P(0, 0, -1.0, 0, 90, 0, .9), 'fixed': P(0, 0, 0, 0, 0, 35, .95, True),
               'ground': P(0, 2, 0, 0, 0, 0, .6, True)}


def scroll_mats():
    @layer
    def brocade(c, r, ornament, name, tone=.46):
        cloth(r, fold=.1, weave=.7, tone=tone)(c)
        if name == 'kumo':
            v = np.sin(c.X * 1.1 + np.sin(c.Y * 1.9) * 1.4)
            c.fill(ornament, np.abs(v) < .22, .62)
        elif name == 'maki':
            c.fill(ornament, np.abs(c.Y % 3.2 - 1.6 - .9 * np.sin(c.X * .8)) < .22, .62)
        else:
            wagara(name, ornament, tone=.56)(c)
    return {
        'e': dict(body=straw('wara', axis='x', bind=0, tone=.5), cap=L_(wood(0x9A9440, tone=.5)), cord=rope('wara', .7), r=1.75, kr=.62),
        'd': dict(body=paper('washi', tone=.56) + fine_grain(.08), cap=wood('ki'), cord=rope('ai', .7), r=1.8, kr=.72),
        'c': dict(body=brocade('ai', 'mizu', 'seigaiha'), cap=lacquer('sumi'), cord=rope('shu', .7), r=1.85, kr=.78),
        'b': dict(body=brocade('enji', 'kin', 'shippo'), cap=gold(), cord=rope('hotai', .7), r=1.9, kr=.84),
        'a': dict(body=brocade('fuji', 'kin', 'kumo', .36), cap=gold(), cord=rope('kin', .7), r=1.95, kr=.9),
        's': dict(body=lacquer('kuro', tone=.42) + paint(lambda c: c.fill('kin', np.abs(c.Y % 3.4 - 1.7 - .8 * np.sin(c.X * .7 + c.Y * .2)) < .2, .66)), cap=gold(tone=.58), cord=rope('shu', .7), r=2.05, kr=1.0),
    }


@layer
def spiral(c, r, step=.34):
    """X軸に巻いた紙の小口"""
    c.base(r, .56)
    y, z = c.P[..., 1], c.P[..., 2]
    c.tone += np.where((np.hypot(y, z) / step + np.arctan2(y, z) / 6.283) % 1 < .42, -.24, .08)


def crest_rows(s):
    from crest import CREST
    return CREST[s]


@item(SCROLL_HOLD)
def jutsu_makimono(density=3):
    """忍術の巻物。軸は X。rank_<等級> と crest_<系統> の骨を表示で切り替え、色は tint 'school'"""
    from crest import COLORS, SCHOOLS
    m = Model('item/jutsu_makimono', density)
    m.tints['school'] = 0xFF5A1E
    m.tints['glow'] = 0xFFD36B
    root = m.bone('root')
    H = 5.2
    for ri, r in enumerate(RANKS):
        s = scroll_mats()[r]
        b = m.bone(f'rank_{r}', 'root')
        R = s['r']
        # 巻いた紙の胴。端に渦が見える
        b.lathe([(R, H), (R, -H)], s['body'], axis='x', segs=12, density=4)

        swirl = spiral('washi' if r != 'e' else 'wara')
        for sg in (-1, 1):
            b.lathe([(.01, sg * (H + .02)), (R * .98, sg * (H + .02))][::sg], swirl, axis='x', segs=12, density=4, smooth=False)
            # 系統色の表装
            wd = 1.15 + ri * .07
            a0, a1 = sorted((sg * H * .99, sg * (H - wd)))
            g = cloth('grey', fold=.0, weave=.8, tone=.52) + (hem('kin', .28, sides='tb', line=False) if ri >= 2 else hem(delta=-.2, sides='tb', line=False))
            b.lathe([(R + .10, a1), (R + .12, a0)], g, axis='x', segs=12, density=4, tint='school')
            if ri >= 2:
                e = sg * (H - wd)
                b.torus((e, 0, 0), R + .08, .12, gold(tone=.55), axis='x', segs=12, ring=4, density=4)
            # 軸先
            k = s['kr']
            p = [(k * .8, H), (k, H + .35), (k, H + 1.2), (k * 1.18, H + 1.35), (k * 1.18, H + 1.8), (k * .5, H + 2.05), (.01, H + 2.05)] if ri >= 3 else [(k * .9, H), (k, H + .3), (k * .96, H + 1.3), (.01, H + 1.5)]
            q = [(a, sg * h) for a, h in p]
            b.lathe(q if sg < 0 else q[::-1], s['cap'], axis='x', segs=10, density=4, smooth=ri < 3)
        # 紐と房
        for x in ((-.35, .35) if ri < 4 else (-.8, 0, .8)):
            b.torus((x, 0, 0), R + .16, .22, s['cord'], axis='x', segs=12, ring=5, density=4)
        prev = b.name
        if ri >= 1:
            for sd in (-1, 1):
                prev = b.name
                for i in range(3):
                    y = -R * .5 - i * 1.25
                    z = -R - .25
                    kb = m.bone(f'himo_{r}{"ab"[sd > 0]}{i + 1}', prev, (sd * .4, y, z), dyn=dict(stiff=.06, damp=.84, grav=.7, drag=.9, limit=[80, 60, 80], wind=1.4))
                    if i < 2:
                        kb.tube([(sd * .4, y, z), (sd * .45, y - 1.25, z)], [.19, .19], s['cord'], segs=5, n=1, density=4)
                    else:
                        kb.lathe([(.12, .1), (.34, 0), (.34, -.3)], gold() if ri >= 3 else s['cord'], center=(sd * .45, y, z), segs=7, density=4)
                        kb.lathe([(.26, -.25), (.40, -1.7)], s['cord'], center=(sd * .45, y, z), segs=7, density=4)
                    prev = kb.name
        # 封の座。前(-Z)へ向く
        rim = {0: straw('wara', bind=0), 1: wood('ki'), 2: steel(tone=.55)}.get(ri, gold(tone=.55))
        b.lathe([(1.62, R - .05), (1.95, R + .22), (1.95, R + .42), (1.55, R + .5)], rim, axis='z', segs=14, density=4)
        b.lathe([(.01, R + .46), (1.6, R + .43)], cloth('grey', fold=0, weave=.3, tone=.14) if r != 's' else lacquer('kuro', tone=.35, at=.3), axis='z', segs=14, density=4, tint='school' if r != 's' else None)
    for s in SCHOOLS:
        b = m.bone(f'crest_{s}', 'root')
        rows = crest_rows(s)

        def mk(c, rows=rows):
            c.base('grey', .85)
            c.edge = 0
            art(rows, {'#': ('put', 0xFFFFFF)}, k=1)(c)
            hit = c.rawm.copy()
            c.rawm[:] = False
            c.tone[:] = .95
            c.a[~hit] = 0
            c.glow[hit] = 1.0
            c.ga[hit] = .35
        w = 9 / 7.0
        z = -(2.05 + .56)
        b.surface([[(w, w, z), (-w, w, z)], [(w, -w, z), (-w, -w, z)]], mk, density=4, two_sided=False, smooth=False, name='crest', tint='glow', occlude=False)
    return m


def plain_scroll(name, mats, torn=False, density=3):
    m = Model(f'item/{name}', density)
    b = m.bone('root')
    H, R = 5.0, 1.75
    b.lathe([(R, H), (R, -H)], mats['body'], axis='x', segs=12, density=4)

    swirl = spiral('washi' if not torn else 'wara')
    for sg in (-1, 1):
        b.lathe([(.01, sg * H), (R * .98, sg * H)][::sg], swirl, axis='x', segs=12, density=4, smooth=False)
        q = [(.6, sg * H), (.66, sg * (H + .3)), (.62, sg * (H + 1.3)), (.01, sg * (H + 1.5))]
        if not (torn and sg > 0):
            b.lathe(q if sg < 0 else q[::-1], wood('ki'), axis='x', segs=10, density=4)
    for x in (-.35, .35):
        b.torus((x, 0, 0), R + .1, .2, mats['cord'], axis='x', segs=12, ring=5, density=4)
    return m, b


@item(SCROLL_HOLD)
def hakushi_makimono(density=3):
    m, b = plain_scroll('hakushi_makimono', dict(body=paper('washi', tone=.58) + fine_grain(.08), cord=rope('wara', .7)))
    b.tube([(.2, -.6, -1.95), (.9, -1.5, -2.3), (.6, -2.8, -2.1)], [.18, .16], rope('wara', .7), segs=5, n=5, density=4)
    b.tube([(-.2, -.6, -1.95), (-.8, -1.3, -2.3), (-1.1, -2.4, -2.1)], [.18, .16], rope('wara', .7), segs=5, n=5, density=4)
    return m


@item(SCROLL_HOLD)
def yabure_makimono(density=3):
    m, b = plain_scroll('yabure_makimono', dict(body=paper('wara', tone=.44) + fine_grain(.16, 1.2) + speck('kuri', .10, 1.4, 6, .5), cord=rope('kuri', .7)), True)
    rag = lambda c: c.hpx - c.Y > 1.6 * np.clip(noise(np.stack([c.X, c.X * 0 + 3, c.X * 0], -1), 1.1, 9) * 1.8 - .3, 0, 1.4)

    def sheet(c):
        (paper('wara', tone=.56) + fine_grain(.14, 1.4))(c)
        for i in range(4):
            x = 1.2 + i * 2.0
            n = noise(np.stack([c.X * 1.2, c.Y * 2.2, c.X * 0 + i], -1), 1.2, 5 + i)
            c.fill('sumi', (np.abs(c.X - x) < .55) & (n > .5) & (c.Y > .8), .22)
        hole(rag)(c)
    g = [[(4.4, -1.2, -1.35), (-4.4, -1.2, -1.35)], [(4.4, -2.8, -1.9), (-4.4, -2.8, -1.7)], [(4.3, -4.4, -1.6), (-4.3, -4.6, -1.4)], [(4.3, -6.0, -.9), (-4.3, -6.0, -1.0)]]
    b.surface(g, sheet, density=4, name='sheet')
    return m


@item()
def makimono_open(density=3):
    """読む時の巻物。両手の間に広がる。原点=紙の中心、読み手は +Z。roll_l/roll_r を左右へ、paper を X に伸ばす(束縛は幅14)。
    見た目は jutsu_makimono と同じ等級の部品を rank_* で切り替える"""
    m = Model('item/makimono_open', density)
    m.tints['school'] = 0xFF5A1E
    root = m.bone('root')
    H = 4.6
    pap = m.bone('paper', 'root')
    X = 7.0

    def sheet(c):
        (paper('washi', tone=.60) + fine_grain(.05, 1.6))(c)
        # 天地の金の界線と薄い罫
        c.fill('kin', (np.abs(c.Y - .55) < .13) | (np.abs(c.hpx - c.Y - .55) < .13), .55)
        c.tone[(np.abs(c.X % 2.33) < .13)] -= .08
    n = 10
    g = []
    for y in (H, -H):
        g.append([(-X + 2 * X * i / n, y, .5 * math.sin(math.pi * i / n)) for i in range(n + 1)])
    pap.surface(g, sheet, density=4, two_sided=False, name='front')
    mats = scroll_mats()
    for ri, r in enumerate(RANKS):
        bk = m.bone(f'back_{r}', 'paper')
        bk.surface([[(x, y, z - .08) for x, y, z in row[::-1]] for row in g], mats[r]['body'], density=3, two_sided=False, name='back')
        for sd, nm in ((-1, 'l'), (1, 'r')):
            if f'roll_{nm}' not in m:
                k0 = m.bone(f'roll_{nm}', 'root', (sd * X, 0, 0))
                k0.lathe([(1.25, H), (1.25, -H)], paper('washi', tone=.5), center=(sd * X, 0, 0), segs=12, density=3)
                k0.lathe([(1.32, H), (1.32, H - .9)], cloth('grey', fold=0, weave=.8, tone=.5) + hem('kin', .25, sides='b', line=False), center=(sd * X, 0, 0), segs=12, density=4, tint='school')
                k0.lathe([(1.32, -H + .9), (1.32, -H)], cloth('grey', fold=0, weave=.8, tone=.5) + hem('kin', .25, sides='t', line=False), center=(sd * X, 0, 0), segs=12, density=4, tint='school')
            b = m.bone(f'cap_{nm}_{r}', f'roll_{nm}', (sd * X, 0, 0))
            for sg in (-1, 1):
                k = mats[r]['kr']
                p = [(.01, H + 1.9), (k * 1.1, H + 1.75), (k * 1.1, H + 1.3), (k * .9, H + 1.1), (k * .9, H + .1), (1.24, H + .05)]
                q = [(a, sg * h) for a, h in p]
                b.lathe(q if sg > 0 else q[::-1], mats[r]['cap'], center=(sd * X, 0, 0), segs=10, density=4, smooth=False)
    m.locator('left', 'roll_l', (-X, 0, 0))
    m.locator('right', 'roll_r', (X, 0, 0))
    return m


@item()
def monshou(density=4):
    """系統の紋だけ。儀の締めに大きく浮かぶ。+Z を向く。tint 'ink'"""
    from crest import SCHOOLS
    m = Model('item/monshou', density)
    m.tints['ink'] = 0xFFFFFF
    m.bone('root')
    for s in SCHOOLS:
        rows = crest_rows(s)

        def mk(c, rows=rows):
            c.base('grey', .85)
            c.edge = 0
            art(rows, {'#': ('put', 0xFFFFFF)}, k=2)(c)
            hit = c.rawm.copy()
            c.rawm[:] = False
            c.tone[:] = .92 + (c.n3(.5, 3) - .5) * .2
            c.a[~hit] = 0
            c.glow[hit] = 1.0
            c.ga[hit] = .45
        w = 18 / density / 2
        m.bone(f'crest_{s}', 'root').surface([[(-w, w, 0), (w, w, 0)], [(-w, -w, 0), (w, -w, 0)]], mk, two_sided=True, smooth=False, tint='ink', occlude=False)
    return m


BOOK_HOLD = {'gui': 'flat', 'firstperson_righthand': P(-1.4, 2.4, -.8, 66, 20, 8, .9), 'thirdperson_righthand': P(0, .5, -2.6, 90, 0, 0, .85), 'fixed': P(0, 0, 0, 90, 0, 0, .95, True),
             'ground': P(0, 2, 0, 0, 0, 0, .55, True)}


@item(BOOK_HOLD)
def shinobi_no_sho(density=3):
    """和綴じ本。表紙が +Y、天が -Z、綴じは右(+X… 読み手から見て右)"""
    m = Model('item/shinobi_no_sho', density)
    b = m.bone('root')
    W, H, T = 4.2, 5.6, .75
    cov = cloth('ai', fold=.15, weave=.7, tone=.46) + wagara('asanoha', None, delta=.13) if True else None
    b.box((-W, T, -H), (W, T + .22, H), cov, density=3)
    b.box((-W, -T - .22, -H), (W, -T, H), cloth('ai', fold=.15, tone=.36), density=3)

    def pages(c):
        c.base('washi', .60)
        c.tone += np.where(c.iy % 2 == 0, -.14, .04)
    b.box((-W + .15, -T, -H + .15), (W - .15, T, H - .15), pages, density=4, faces='nsew')
    rows = glyph('忍', 17)

    def lab(c):
        (paper(tone=.64) + hem(delta=-.22, sides='btlr', line=False))(c)
        art(rows, {'#': 'sumi', '+': ('tone', -.25)}, tone=.16)(c)
    b.surface([[(-2.6, T + .26, -4.4), (1.9, T + .26, -4.4)], [(-2.6, T + .26, 1.9), (1.9, T + .26, 1.9)]], lab, density=4, two_sided=False, smooth=False, name='lab')
    b.surface([[(.4, T + .26, 2.7), (1.7, T + .26, 2.7)], [(.4, T + .26, 4.1), (1.7, T + .26, 4.1)]], flat('shu') + art(['#.#', '.#.', '#.#'], {'#': 'washi'}), density=3, two_sided=False, smooth=False, name='han')
    # 綴じ糸
    th = rope('shu', .5, along='x')
    b.box((W - 1.25, T + .2, -H - .02), (W - 1.0, T + .34, H + .02), flat('shu', .55), density=4)
    b.box((W - 1.25, -T - .34, -H - .02), (W - 1.0, -T - .2, H + .02), flat('shu', .4), density=4)
    for z in (-H + .3, -1.9, 1.9, H - .3):
        b.box((W - 1.2, -T - .34, z - .13), (W + .12, T + .34, z + .13), flat('shu', .55), density=4)
    return m


@item(BOOK_HOLD)
def kannoushi(density=4):
    """感応紙。流した気に応じて ink_a / ink_b の色の滲みが現れる(tint 'a' 'b')"""
    m = Model('item/kannoushi', density)
    m.tints.update(a=0xFF5A1E, b=0x3AA0F0)
    b = m.bone('root')
    W = 4.4
    g = [[(-W, .25 * math.sin(i * .8), -W + 2 * W * i / 4), (0, .2, -W + 2 * W * i / 4), (W, .25 * math.sin(i * 1.1 + 1), -W + 2 * W * i / 4)] for i in range(5)]

    def face(c):
        (paper(tone=.62) + fine_grain(.06, 2.4))(c)
        # 五つの質の色を、五行の順に輪へ置く。真ん中は空けておき、気を流すとそこへ滲みが出る
        d = np.hypot(c.U - .5, c.V - .5)
        q = (np.arctan2(c.V - .5, c.U - .5) / (2 * math.pi) + .25) % 1  # 上から時計回りに 0〜1
        # 墨の円相（色の下を通る）: 入りは太く、終わりはかすれて抜ける
        w = .026 * (1 - q) + .013
        c.fill('sumi', (np.abs(d - .315) < w) & ((q < .62) | (noise(c.P * [1, 1, 1], 2.6, 5) > .36)), .25)
        for i, col in enumerate(('shu', 'uguisu', 'fuji', 'kuri', 'ai')):
            t = (i / 5 - .25) * 2 * math.pi
            e = np.hypot(c.U - .5 - .315 * math.cos(t), c.V - .5 - .315 * math.sin(t)) + (noise(c.P * [1, 1, 1], .9, 11 + i) - .5) * .05
            c.fill(col, e < .125, .82)
            c.fill(col, e < .095, .55)
            c.fill(col, e < .045, .34)
    b.surface(g, face, density=4, two_sided=False, name='front')
    b.surface([[(x, y - .05, z) for x, y, z in r[::-1]] for r in g], paper(tone=.44), density=3, two_sided=False, name='back')

    def ink_(side, seed):
        def f(c):
            c.base('grey', .5)
            c.edge = 0
            d = np.hypot((c.U - side) * 1.2, (c.V - .5) * .92)
            n = fbm(c.P * [1, 1, 1], .55, seed, 3)
            v = d + (n - .5) * .55
            c.tone = .30 + v * .7
            c.a[v > .46] = 0
        return f
    for nm, sd in (('a', 0.0), ('b', 1.0)):
        k = m.bone(f'ink_{nm}', 'root')
        k.surface([[(x, y + .03, z) for x, y, z in r] for r in g], ink_(sd, 3 + int(sd * 5)), density=4, two_sided=False, name='ink', tint=nm, occlude=False)
    return m


@item(BOOK_HOLD)
def ninmusho(density=4):
    m = Model('item/ninmusho', density)
    b = m.bone('root')

    def face(c):
        (paper(tone=.62) + fine_grain(.06, 2.4))(c)
        for i in range(5):
            x = .8 + i * .62
            c.fill('sumi', (np.abs(c.X - x) < .16) & (c.Y > 4.8) & (c.Y < 8.9 - (i % 3) * .7) & (noise(np.stack([c.X * 0 + i, c.Y * 2, c.X * 0], -1), 1.4, 3) > .34), .2)
    W, H, T = 2.3, 5.4, .32
    b.box((-W, -T, -H), (W, T, H), {'u': face, '*': paper(tone=.5) + stripe('washi', 0, 0)}, density=4)
    b.taper((-W - .02, T, -H), (W + .02, T + .3, -H + 5.6), paper(tone=.7), top=(1, .96), density=3)
    b.box((-W - .06, -T - .08, .0), (W + .06, T + .1, .7), rope('ai', .6, along='x'), density=4)
    b.lathe([(.01, .72), (.9, .70), (1.15, .5), (1.2, .28)], lacquer('shu', tone=.5) + art(['#.#', '.#.', '#.#'], {'#': 'enji'}), center=(0, 0, -.2), segs=12, density=4)
    return m


@item(SCROLL_HOLD)
def sato_no_chizu(density=3):
    m, b = plain_scroll('sato_no_chizu', dict(body=paper('wara', tone=.55) + fine_grain(.1, 1.2), cord=rope('koke', .7)))

    def sheet(c):
        (paper('wara', tone=.62) + fine_grain(.09, 1.2))(c)
        riv = c.X - (4.6 + 1.6 * np.sin(c.Y * .8))
        c.fill('sometsuke', np.abs(riv) < .3, .6)
        n = c.n3(.7, 8)
        c.fill('koke', (n > .60) & (c.X < 4), .5)
        art(['#.#', '.#.', '#.#'], {'#': 'shu'}, at=(6.6, 2.6))(c)
        hem('kuri', .25, sides='b')(c)
    g = [[(4.6, -1.0, -1.45), (-4.6, -1.0, -1.45)], [(4.6, -2.8, -2.0), (-4.6, -2.8, -1.9)], [(4.6, -5.4, -1.4), (-4.6, -5.4, -1.3)]]
    b.surface(g, sheet, density=4, name='sheet')
    return m


def coin_mat(c):
    steel('doou', tone=.48, period=5, scratch=.5)(c)


def coin_ring(b, c, r=2.6, t=.22, axis='y'):
    x, y, z = c
    b.lathe([(.95, y + t * .6), (r - .45, y + t * .55), (r - .4, y + t), (r, y + t * .9), (r, y - t * .9), (r - .4, y - t), (r - .45, y - t * .55), (.95, y - t * .6), (.95, y + t * .6)], coin_mat, center=(x, 0, z), segs=14, density=4, smooth=False,
            square=0)


@item({'gui': 'flat', **{k: v for k, v in palm(1.0).items()}, 'fixed': P(0, 0, 0, 90, 0, 0, .8, True)})
def mon(density=4):
    m = Model('item/mon', density)
    b = m.bone('root')
    coin_ring(b, (0, 0, 0))
    for dx, dz in ((0, -1.55), (0, 1.55), (-1.55, 0), (1.55, 0)):
        b.box((dx - .34, .1, dz - .34), (dx + .34, .2, dz + .34), steel('doou', tone=.72, period=3), density=4)
    return m


@item({'gui': 'flat', 'firstperson_righthand': P(-1.6, 1.8, 0, 24, 40, 0, .9), 'thirdperson_righthand': P(0, 0, 0, 0, 0, 0, .9), 'fixed': P(0, 0, 0, 0, 90, 30, .95, True)})
def zenisashi(density=3):
    m = Model('item/zenisashi', density)
    b = m.bone('root')
    for i in range(16):
        z = -4.0 + i * .54
        ox, oy = .12 * math.sin(i * 2.3), .12 * math.cos(i * 1.7)
        b.lathe([(.7, .16), (2.0, .16), (2.12, .22), (2.3, .2), (2.3, -.2), (2.12, -.22), (2.0, -.16), (.7, -.16)], coin_mat, center=(ox, oy, z), axis='z', segs=12, density=3, smooth=False)
    b.tube([(0, 0, 4.6), (0, 0, 0), (0, 0, -5.0)], [.4, .4], rope('wara', .7), segs=5, n=2, density=3)
    b.torus((0, 0, -6.1), 1.1, .28, rope('wara', .7), axis='x', segs=10, ring=5, density=3)
    t = m.chain('himo', 'root', [(0, 0, 4.5), (0, -.4, 6.4), (0, -.6, 8.2)], dyn='tassel')
    t[0].tube([(0, 0, 4.5), (0, -.4, 6.4)], [.4, .3], rope('wara', .7), segs=5, n=2, density=3)
    t[1].tube([(0, -.4, 6.4), (0, -.6, 8.2)], [.3, .4], rope('wara', .7), segs=5, n=2, density=3)
    return m


# ---------------------------------------------------------------- 食べ物
@layer
def rice(c, tone=.62):
    c.base('gofun', tone)
    n = noise(c.P * 2.3, 1, 3)
    c.tone += np.where(n > .62, -.22, np.where(n < .34, .10, 0))
    c.edge = .5


@item({'gui': 'flat', 'firstperson_righthand': P(-1.6, 2.2, -.6, 6, 28, 0, .95), 'thirdperson_righthand': P(0, .6, -2.4, 90, 0, 0, .9), 'fixed': P(0, 0, 0, 0, 180, 0, .9, True)})
def onigiri(density=3):
    """三角。a=全体、b=一口目の後、c=二口目の後"""
    m = Model('item/onigiri', density)
    m.bone('root')

    def shape(b, bite):
        W, T = 3.5, 1.45
        rows = []
        for y, w, t in ((3.3, .35, .55), (2.9, 1.05, 1.05), (1.4, 1.95, 1.38), (-.6, 2.95, 1.45), (-2.2, 3.6, 1.45), (-2.9, 3.45, 1.2), (-3.2, 2.9, .8)):
            if bite and y > (1.6 if bite == 1 else -.4):
                continue
            rows.append((y, w, t))
        if bite:
            y, w, t = rows[0]
            rows = [(y - .1, w * .4, t * .4), (y + .35, w * .75, t * .8), (y + .1, w * 1.05, t)] + rows
        g = []
        for y, w, t in rows:
            r = []
            for i in range(17):
                a = 2 * math.pi * i / 16
                cx, cz = -math.sin(a), -math.cos(a)
                q = 3.2
                f = (abs(cx) ** q + abs(cz) ** q) ** (-1 / q)
                r.append((cx * f * w, y + (.18 * math.sin(i * 1.9) if bite and y > .5 else 0), cz * f * t))
            g.append(r)
        g = [[(0, rows[0][0], 0)] * 17] + g + [[(0, -3.2, 0)] * 17]
        b.surface(g, rice(), density=4, two_sided=False, name='gohan')
        # 海苔
        n = []
        for y, w, t in ((-.3 if bite < 2 else -.9, 1.55, 1.50), (-2.2, 1.6, 1.52), (-3.05, 1.55, 1.3)):
            n.append((y, w, t))
        for sg in (-1, 1):
            g = [[(-w * sg, y, sg * t), (w * sg, y, sg * t)] for y, w, t in n]
            b.surface(g, cloth(0x1D3A2C, fold=.3, weave=.9, tone=.42), density=4, two_sided=False, smooth=False, name='nori')
        b.box((-1.55, -3.28, -1.3), (1.55, -3.1, 1.3), cloth(0x1D3A2C, tone=.36), density=4)
        for sx in (-1, 1):
            pass
        if not bite:
            b.lathe([(.01, 1.55), (.5, 1.5), (.62, 1.3)], lacquer('shu'), center=(0, 1.25, 0), axis='z', segs=8, density=4)
    for i, nm in enumerate('abc'):
        shape(m.bone(nm, 'root'), i)
    # 食べ口に梅
    m['b'].lathe([(.01, 2.05), (.6, 1.95), (.8, 1.6)], lacquer('shu'), center=(0, 0, 0), segs=8, density=4)
    return m


def skewer(b, L=(5.5, -9.5), density=4):
    b.tube([(0, 0, L[0]), (0, 0, L[1])], [.24, .22, .10], wood(0xB8A860, axis='y', tone=.55), segs=5, n=3, density=4)


FOOD_STICK = {'gui': 'flat', 'firstperson_righthand': P(-1.4, 1.8, 1.0, 40, 16, 0, .95), 'fixed': P(0, 0, 0, 0, 90, 45, .95, True)}


@item(FOOD_STICK)
def dango(density=3):
    """三色団子。ball_1(桜) ball_2(白) ball_3(蓬) を先から順に食べる"""
    m = Model('item/dango', density)
    b = m.bone('root')
    skewer(b)
    for i, (z, r) in enumerate(((-8.2, 'momo'), (-5.4, 'gofun'), (-2.6, 0x86AE5C))):
        k = m.bone(f'ball_{i + 1}', 'root', (0, 0, z))
        R = 1.62
        prof = [(math.sin(math.pi * j / 8) * R * (1.04 if j in (3, 4, 5) else 1) + .001, math.cos(math.pi * j / 8) * R * .92) for j in range(9)]
        k.lathe(prof, L_(flat(r, .54), fine_grain(.05, 1.2), paint(lambda c: c.fill('kawa', (c.n3(.9, 5) > .70) & (c.P[..., 1] > .5), .62))), center=(0, 0, z), axis='z', segs=12, density=4)
    return m


@item(FOOD_STICK)
def oden(density=3):
    m = Model('item/oden', density)
    b = m.bone('root')
    skewer(b, (5.5, -10.4))
    k = m.bone('ball_1', 'root')
    # こんにゃく
    kn = stone('nezu', tone=.42) + speck('kuro', .18, 2.6, 4, .5)
    k.extrude([(-2.4, 0), (2.4, 0), (.2, 3.4), (-.2, 3.4)], 1.5, kn, origin=(0, 0, -6.6), right=(-1, 0, 0), up=(0, 0, -1), density=3)
    k = m.bone('ball_2', 'root')
    prof = [(math.sin(math.pi * j / 8) * 1.75 + .001, math.cos(math.pi * j / 8) * 2.0) for j in range(9)]
    k.lathe(prof, porcelain(tone=.52) + paint(lambda c: c.fill('wara', np.ones_like(c.U, bool))), center=(0, 0, -4.6), axis='z', segs=12, density=4)
    k = m.bone('ball_3', 'root')

    def chikuwa(c):
        c.base('wara', .62)
        n = c.n3((.9, .9, .25), 3, 2)
        c.fill('kawa', (n > .50) & (np.abs(c.Y - c.hpx / 2) < 1.3), .60)
        c.edge = .8
    k.lathe([(.7, 1.95), (1.35, 1.9), (1.5, 1.6), (1.5, -1.6), (1.35, -1.9), (.7, -1.95)], chikuwa, center=(0, 0, -.6), axis='z', segs=12, density=4)
    m.locator('steam', 'root', (0, 1.6, -4.6))
    return m


def bowl(b, R, H, mat, inner, foot=.45, lift=.0, segs=16, density=3):
    b.lathe([(R, H), (R * .97, H * .55), (R * .80, H * .18), (R * foot, .15), (R * foot, -.55), (R * foot * .8, -.55)], mat, segs=segs, density=density)
    b.lathe([(R * .01, H * .42), (R * .82, H * .5), (R * .92, H)], inner, segs=segs, density=density)
    b.lathe([(R * .91, H), (R, H)], mat, segs=segs, density=density, smooth=False) if False else None


HOLD_BOWL = {'gui': 'flat', 'firstperson_righthand': P(-1.8, 1.6, -1.6, 12, 20, 0, .9), 'thirdperson_righthand': P(0, .4, -2.8, 90, 0, 0, .85), 'fixed': P(0, 0, 0, 30, 0, 0, .9, True), 'ground': P(0, 2, 0, 0, 0, 0, .55, True)}


@item(HOLD_BOWL)
def soba(density=3):
    m = Model('item/soba', density)
    b = m.bone('root')
    lac = lacquer('sumi', tone=.42) + stripe('shu', 1.0, 1.35) + paint(lambda c: None)
    bowl(b, 3.8, 3.2, lac, lacquer('shu', tone=.34))
    b.lathe([(3.72, 3.2), (3.86, 3.34), (3.96, 3.2)], lacquer('shu', tone=.55), segs=16, density=3)
    f = m.bone('full', 'root')
    f.lathe([(.01, 2.62), (3.55, 2.6)], lacquer(0x5C3218, tone=.5), segs=16, density=3, smooth=False)
    for i in range(7):
        z = -1.7 + i * .55
        w = math.sqrt(max(0, 2.9 ** 2 - z * z)) * .9
        pts = [(-w, 2.45, z), (-w * .4, 3.05 + .2 * math.sin(i), z + .35), (w * .3, 2.95 + .2 * math.cos(i * 2), z - .3), (w, 2.45, z)]
        f.tube(pts, [.26, .26], flat(0xA88E74, .5) + fine_grain(.12), segs=5, n=6, density=3)
    f.lathe([(.01, 3.55), (1.0, 3.5), (1.15, 3.15)], flat('gofun', .58) + hem('momo', .35, sides='b', line=False), center=(1.3, 0, 1.0), segs=10, density=4)
    f.box((-2.6, 2.6, 1.0), (-1.0, 5.2, 1.15), cloth(0x1D3A2C, fold=.3, tone=.42), rot=(-14, 24, 6), density=4)
    for x, z in ((-.4, .6), (.3, -1.5), (-1.3, -.6), (.5, .2), (2.0, -.8)):
        f.lathe([(.12, 3.32), (.32, 3.3), (.32, 3.1)], flat(0x86B45C, .6), center=(x, 0, z), segs=6, density=4)
    h = m.bone('hashi', 'root')
    for d in (0, .55):
        h.tube([(1.4 + d * .3, 2.8, -1.2 + d), (5.4, 6.8, -3.4 + d * .4)], [.14, .24], lacquer('enji'), segs=5, n=1, density=3)
    m.locator('steam', 'root', (0, 3.6, 0))
    return m


@item({'gui': 'flat', **palm(1.0, .4), 'thirdperson_righthand': P(0, .4, -2.0, 90, 0, 0, .9)})
def manjuu(density=3):
    m = Model('item/manjuu', density)
    m.bone('root')
    sk = L_(flat(0xC98C4C, .56), fine_grain(.06, .8), grad(-.12))
    a = m.bone('a', 'root')
    prof = [(.01, 1.75), (1.3, 1.6), (2.4, .95), (2.85, 0), (2.6, -.9), (1.9, -1.35), (.01, -1.4)]

    def top(c):
        sk(c)
    a.lathe(prof, sk, segs=14, density=4)
    a.surface([[(-.9, 1.74, -.9), (.9, 1.74, -.9)], [(-.9, 1.74, .9), (.9, 1.74, .9)]], L_(flat('kuri', .5, 0), paint(lambda c: c.a.__setitem__(~((np.abs(np.hypot(c.U - .5, c.V - .5) - .4) < .09) | (np.hypot(c.U - .5, c.V - .5) < .14)), 0))), density=4, two_sided=False, smooth=False, name='yaki', occlude=False)
    b = m.bone('b', 'root')
    b.lathe(prof, sk, segs=10, density=4, arc=(70, 290), two_sided=False)

    def cut(c):
        c.base(0xC98C4C, .8)
        d = np.maximum(np.abs(c.U - .5) * 2.0, np.abs(c.V - .5) * 1.9)
        n = c.n3(1.4, 4, 2)
        c.fill('enji', np.hypot((c.U - .5) * 2.4, (c.V - .52) * 2.3) + (n - .5) * .4 < .86, .20)
        c.tone += (n - .5) * .3
        c.a[np.hypot((c.U - .5) * 2, (c.V - .5) * 2.1) > 1.02] = 0
    s = math.sin(math.radians(70)) * 2.85
    zc = -math.cos(math.radians(70)) * 2.85
    b.surface([[(s, 1.72, zc * .7), (-s, 1.72, zc * .7)], [(s, -1.42, zc * .7), (-s, -1.42, zc * .7)]], cut, density=4, two_sided=True, smooth=False, name='cut')
    return m


@item({'gui': 'flat', 'firstperson_righthand': P(-1.6, 2.4, -.8, 64, 22, 0, .9), 'thirdperson_righthand': P(0, .4, -2.6, 0, 0, 0, .85), 'fixed': P(0, 0, 0, 90, 0, 0, .9, True)})
def senbei(density=3):
    m = Model('item/senbei', density)
    m.bone('root')
    mat = L_(flat('kohaku', .44), fine_grain(.22, .9), speck('kuri', .16, 1.1, 3, .52), speck('wara', .10, 3.0, 9, .8))
    prof = [(.01, .34), (3.0, .36), (3.5, .22), (3.6, 0), (3.5, -.22), (3.0, -.36), (.01, -.34)]
    a = m.bone('a', 'root')
    a.lathe(prof, mat, segs=16, density=4)
    a.box((-1.3, -.46, -3.66), (1.3, .46, 3.66), cloth(0x1D3A2C, fold=.5, weave=.9, tone=.42), density=4, rot=(0, 40, 0))
    b = m.bone('b', 'root')
    b.lathe(prof, mat, segs=11, density=4, arc=(110, 340), two_sided=False)
    b.box((-1.3, -.46, -1.2), (1.3, .46, 3.66), cloth(0x1D3A2C, fold=.5, weave=.9, tone=.42), density=4, rot=(0, 40, 0), pivot=(0, 0, 0))
    return m


@item({'gui': 'flat', **palm(1.0, .3)})
def sakuramochi(density=3):
    m = Model('item/sakuramochi', density)
    b = m.bone('root')
    prof = [(math.sin(math.pi * j / 8) * 2.0 + .001, math.cos(math.pi * j / 8) * 2.6) for j in range(9)]
    b.lathe(prof, L_(flat('momo', .56), paint(lambda c: c.tone.__iadd__(np.where(noise(c.P * 2.1, 1, 3) > .60, -.16, .03)))), axis='x', segs=12, density=4)

    def leaf(c):
        c.base(0x5F8A48, .5)
        c.tone += .10 * np.sin(np.abs(c.U - .5) * 26 + c.V * 14) - .1 * (np.abs(c.U - .5) < .03) + (c.n3(.8, 2) - .5) * .2
        c.fill(0x9FBE78, np.abs(c.U - .5) < .022, .7)
        c.edge = 1.0
    g = []
    for i in range(9):
        a = math.radians(-125 + 250 * i / 8)
        w = 2.5 * math.sin(math.pi * (.08 + .86 * i / 8)) ** .6
        g.append([(-w, -2.14 * math.cos(a) * (1 if True else 0), -2.14 * math.sin(a)), (0, -2.24 * math.cos(a), -2.24 * math.sin(a)), (w, -2.14 * math.cos(a), -2.14 * math.sin(a))])
    b.surface(g, leaf, density=4, two_sided=True, name='leaf')
    return m


@item(HOLD_BOWL)
def matcha(density=3):
    m = Model('item/matcha', density)
    b = m.bone('root')

    def glaze(c):
        stone('kuri', tone=.34)(c)
        n = noise(np.stack([c.X * .8, c.X * 0, c.X * 0], -1), 1, 5)
        m_ = c.Y < 1.0 + n * 2.0
        c.fill(0x8FA27C, m_, .52)
        c.tone[m_] += (c.n3(1.0, 6)[m_] - .5) * .24
        c.tone[(c.Y > .9 + n * 2.0) & m_] += .16
    bowl(b, 3.1, 3.7, glaze, stone('kuri', tone=.3), foot=.52)
    b.lathe([(2.98, 3.7), (3.12, 3.82), (3.2, 3.68)], flat(0xA9B891, .6), segs=16, density=3)
    f = m.bone('full', 'root')

    def tea(c):
        c.base(0x7A9A34, .52)
        d = np.hypot(c.U - .5, c.V - .5)
        q = np.arctan2(c.V - .5, c.U - .5)
        c.tone += .22 * (np.sin(q * 2 + d * 22) > .55) + (c.n3(1.6, 4) - .5) * .2
        c.edge = 0
    f.surface([[(-2.95, 2.95, -2.95), (2.95, 2.95, -2.95)], [(-2.95, 2.95, 2.95), (2.95, 2.95, 2.95)]], L_(tea, paint(lambda c: c.a.__setitem__(np.hypot(c.U - .5, c.V - .5) > .5, 0))), density=4, two_sided=False, smooth=False, name='tea')
    m.locator('steam', 'root', (0, 3.4, 0))
    return m


@item({'gui': 'flat', 'firstperson_righthand': P(-1.6, 1.0, -.8, 6, 20, 0, .9), 'thirdperson_righthand': P(0, .4, -2.6, 90, 0, 0, .8), 'fixed': P(0, 0, 0, 0, 0, 0, .95, True)})
def amazake(density=3):
    m = Model('item/amazake', density)
    b = m.bone('root')

    def som(c):
        porcelain(tone=.58)(c)
        c.fill('sometsuke', (np.abs(c.Y - .35) < .12) | (np.abs(c.hpx - c.Y - .8) < .12) | (np.abs(c.hpx - c.Y - 1.15) < .07), .5)
        for cx in (c.wpx * .25, c.wpx * .75):
            q = np.arctan2(c.Y - 5.2, c.X - cx)
            d = np.hypot(c.X - cx, c.Y - 5.2)
            c.fill('sometsuke', (d < 1.0 + .35 * np.cos(q * 5 + 1.5)) & (d > .3), .52)
    b.lathe([(.75, 7.4), (1.0, 7.5), (1.05, 7.2), (.72, 6.6), (.72, 5.6), (1.6, 4.2), (2.2, 2.4), (2.15, .6), (1.8, -.4), (1.6, -.6), (.01, -.6)], som, segs=14, density=4)
    b.lathe([(.74, 6.9), (.75, 7.4)], flat('sometsuke', .1), segs=10, density=4)
    b.torus((0, 6.1, 0), .78, .2, rope('shu', .5), axis='y', segs=12, ring=5, density=4)
    t = m.chain('himo', 'root', [(0, 6.0, -.9), (.1, 4.8, -1.2), (.1, 3.6, -1.4)], dyn='tassel')
    t[0].tube([(0, 6.0, -.9), (.1, 4.8, -1.2)], [.14, .14], rope('shu', .5), segs=4, n=1, density=4)
    t[1].lathe([(.14, 4.85), (.3, 4.6), (.36, 3.6)], rope('shu', .5), center=(.1, 0, -1.25), segs=6, density=4)
    m.locator('steam', 'root', (0, 7.6, 0))
    return m


# ---------------------------------------------------------------- 薬
@item({'gui': 'flat', **palm(1.0, .2)})
def hyourougan(density=3):
    m = Model('item/hyourougan', density)
    b = m.bone('root')

    def bam(c):
        c.base(0x9C9A4E, .5)
        c.tone += (noise(np.stack([c.X * 2.6, c.Y * .2, c.X * 0], -1), 1, 4) - .5) * .4
    g = [[(-3.0, .5, -2.4), (-1, -.1, -2.7), (1, -.1, -2.7), (3.0, .6, -2.3)], [(-3.6, .3, 0), (-1.2, -.3, 0), (1.2, -.3, 0), (3.6, .4, 0)], [(-3.0, .6, 2.4), (-1, 0, 2.7), (1, 0, 2.7), (3.1, .4, 2.3)]]
    b.surface(g, bam, density=3, name='take')
    for i, (x, z, r) in enumerate(((-1.35, -.5, 1.3), (1.35, -.7, 1.25), (.1, 1.2, 1.35))):
        k = m.bone(f'pill_{i + 1}', 'root', (x, r, z))
        prof = [(math.sin(math.pi * j / 7) * r + .001, math.cos(math.pi * j / 7) * r) for j in range(8)]
        k.lathe(prof, L_(flat('kuri', .5), fine_grain(.22, 1.6, i), speck('wara', .12, 2.6, i, .6)), center=(x, r - .15, z), segs=10, density=4)
    return m


@item({'gui': 'flat', **palm(1.0, .2)})
def nurigusuri(density=3):
    m = Model('item/nurigusuri', density)
    b = m.bone('root')

    def shell_mat(c):
        c.base('suna', .56)
        c.tone += .20 * np.sin(c.V * 17) * .8 + (c.n3(.8, 3) - .5) * .2
        c.fill('kuri', (c.n3(.6, 9) > .68), .56)

    def shell(k, pearl):
        prof = [(3.0, 1.0), (2.8, .3), (2.1, -.5), (1.1, -1.0), (.01, -1.1)]
        k.lathe(prof, shell_mat, segs=14, density=4)
        k.lathe([(.01, -.75), (1.1, -.62), (2.0, -.2), (2.65, .4), (2.95, 1.0)], porcelain(tone=.56) + paint(lambda c: c.fill('fuji', c.n3(.5, 5) > .62, .8)), segs=14, density=3)
    shell(b, True)
    p = m.bone('full', 'root')
    p.lathe([(.01, 1.15), (.8, 1.25), (1.6, .95), (2.35, .85), (2.6, .6)], lacquer(0x5E9A5A, tone=.5) + fine_grain(.1, .9), segs=12, density=4)
    k = m.bone('lid', 'root', (0, 1.0, 2.9), rot=(0, 0, 0))
    prof = [(3.0, 1.0), (2.8, 1.7), (2.1, 2.5), (1.1, 3.0), (.01, 3.1)][::-1]
    k.lathe(prof, shell_mat, segs=14, density=4, rot=(105, 0, 0), pivot=(0, 1.0, 2.9))
    k.lathe([(2.95, 1.0), (2.65, 1.6), (2.0, 2.2), (.01, 2.7)], porcelain(tone=.56), segs=14, density=3, rot=(105, 0, 0), pivot=(0, 1.0, 2.9))
    return m


@item({'gui': 'flat', 'firstperson_righthand': P(-1.6, 1.4, -.6, 6, 24, 0, .95), 'thirdperson_righthand': P(0, .4, -2.4, 90, 0, 0, .85), 'fixed': P(0, 0, 0, 0, 0, 0, .95, True)})
def kitsukegusuri(density=3):
    m = Model('item/kitsukegusuri', density)
    b = m.bone('root')
    n = 3
    for i in range(4):
        k = m.bone('lid', 'root', (0, 4.3, 0)) if i == 3 else b
        y0 = -.6 + i * 1.62

        def mat(c, i=i):
            lacquer('kuro', tone=.40, at=.2)(c)
            # 月と薄の蒔絵(四段を通した一枚の絵)
            Y = c.P[..., 1]
            X = c.P[..., 0]
            front = c.P[..., 2] < 0
            c.fill('kin', front & (np.hypot(X - .8, Y - 4.0) < .95), .62)
            for a, h in ((-1.6, 3.6), (-.9, 4.6), (-.2, 2.9)):
                c.fill('kin', front & (np.abs(X - (a + (Y + .6) * .10 + .035 * (Y + .6) ** 2)) < .10 + .1 * (Y > h - .9)) & (Y < h), .56)
            hem(delta=.22, sides='t', line=False)(c)
        k.lathe([(2.3, y0 + 1.58), (2.42, y0 + 1.35), (2.42, y0 + .15), (2.3, y0)], mat, segs=16, square=.25, density=4)
        k.lathe([(.01, y0 + 1.58), (2.3, y0 + 1.58)], lacquer('kuro', tone=.45), segs=16, square=.25, density=3, smooth=False)
    b.lathe([(2.3, -.6), (.01, -.6)], lacquer('kuro', tone=.3), segs=16, square=.25, density=3, smooth=False)
    cd = rope('shu', .55)
    for s in (-1, 1):
        b.tube([(s * 2.55, -.4, 0), (s * 2.6, 2.4, 0), (s * 2.5, 5.8, 0), (s * .3, 7.6, 0)], [.2, .2], cd, segs=5, n=8, density=4)
    b.lathe([(.01, 8.5), (.55, 8.3), (.7, 7.8), (.5, 7.3)], bone('hone'), segs=9, density=4)
    return m


@item({'gui': 'flat', 'firstperson_righthand': P(-1.6, 2.4, -.6, 14, 40, 20, .95), 'thirdperson_righthand': P(0, .2, -1.8, 0, 0, 0, .85), 'fixed': P(0, 0, 0, 20, 40, 0, .9, True)})
def houtai(density=3):
    m = Model('item/houtai', density)
    b = m.bone('root')

    def side(c):
        c.base('hotai', .70)
        d = np.hypot(c.U - .5, c.V - .5) * 2
        c.tone += np.where((d * 5.2 + np.arctan2(c.V - .5, c.U - .5) / 6.283) % 1 < .4, -.20, .06)
        c.fill('sumi', d < .14, .2)
    R, H = 2.5, 2.1
    b.lathe([(R, H), (R, -H)], cloth('hotai', fold=.25, weave=1.0, tone=.58) + stripe('shu', 1.9, 2.3), axis='x', segs=16, density=4)
    for sg in (-1, 1):
        b.surface([[(sg * H, R, -sg * R), (sg * H, R, sg * R)][::1], [(sg * H, -R, -sg * R), (sg * H, -R, sg * R)]], L_(side, paint(lambda c: c.a.__setitem__(np.hypot(c.U - .5, c.V - .5) > .5, 0))), density=4, two_sided=True, smooth=False, name='side')
    pts = [(-R + .02, -.5), (-R - .1, -2.4), (-R - .9, -4.2), (-R - 1.0, -6.4)]
    prev = 'root'
    for i in range(3):
        k = m.bone(f'nuno_{i + 1}', prev, (0, pts[i][1], pts[i][0]), dyn='tassel')
        (z0, y0), (z1, y1) = pts[i], pts[i + 1]
        k.surface([[(H, y0, z0), (-H, y0, z0)], [(H, y1, z1), (-H, y1, z1)]], cloth('hotai', fold=.3, weave=1.0, tone=.56), density=4, name='nuno')
        prev = k.name
    return m


# ---------------------------------------------------------------- 素材
@item({'gui': 'flat', 'firstperson_righthand': P(-1.4, 1.8, 1.0, 40, 16, 0, .95), 'fixed': P(0, 0, 0, 0, 90, 45, .95, True)})
def fude(density=3):
    m = Model('item/fude', density)
    b = m.bone('root')
    b.lathe([(.46, 1.6), (.5, -2.2), (.46, -2.3)], wood(0x9A9440, axis='y', tone=.5), axis='z', segs=8, density=4)
    b.lathe([(.46, -2.2), (.5, -5.8), (.40, -5.9), (.01, -5.95)], wood(0x9A9440, axis='y', tone=.5), axis='z', segs=8, density=4)
    b.torus((0, 0, 2.25), .5, .09, wood(0x9A9440, tone=.36), axis='z', segs=8, ring=4, density=4)
    b.lathe([(.44, 2.3), (.56, 2.1), (.56, 1.5), (.48, 1.4)], gold(), axis='z', segs=8, density=4)
    def ho(c):
        c.base('hotai', .6)
        c.fill('sumi', c.V < .52 + .1 * np.sin(c.X * 6), .25)
        c.tone += (noise(np.stack([c.X * 5, c.Y * .3, c.X * 0], -1), 1, 2) - .5) * .3
    b.lathe([(.02, 6.2), (.26, 5.2), (.62, 3.9), (.66, 3.0), (.46, 2.25)], ho, axis='z', segs=8, density=5)
    b.torus((0, 0, 6.5), .5, .10, rope('shu', .5), axis='x', segs=8, ring=4, density=4)
    return m


def ingot(name, mat, density=3):
    m = Model(f'item/{name}', density)
    b = m.bone('root')
    b.taper((-1.9, -.9, -4.4), (1.9, .9, 4.4), mat, top=(.76, .88), density=4)
    return m, b


@item({'gui': 'flat', **palm(.9, .6)})
def kikou(density=3):
    def f(c):
        steel(0x3C6E94, tone=.46, period=5)(c)
        n = np.abs(c.n3(.42, 8, 2) - .5)
        g = n < .025
        c.fill(0x7CE4EA, g, .7)
        c.glow[g] = rgb(0x5FD6E6)
        c.ga[g] = .7
    m, b = ingot('kikou', f)
    return m


@item({'gui': 'flat', **palm(.9, .4)})
def tamahagane(density=3):
    m = Model('item/tamahagane', density)
    b = m.bone('root')
    rg = np.random.default_rng(5)
    st = L_(steel(tone=.56, period=6, scratch=1), speck('sabi', .10, .8, 3, .5), speck('ai', .08, .7, 8, .75))
    prof = [(.01, 2.5), (1.7, 2.1), (3.2, .7), (3.0, -.8), (1.8, -1.6), (.01, -1.7)]
    g = []
    seg = 8
    for r, y in prof:
        row = []
        for i in range(seg):
            a = -2 * math.pi * i / seg
            k = r * rg.uniform(.80, 1.16)
            row.append((math.sin(a) * k, y + rg.uniform(-.3, .3) * (r > .1), -math.cos(a) * k * .9))
        g.append(row + [row[0]])
    b.surface(g, st, density=4, two_sided=False, smooth=False, name='tama')
    return m


@item({'gui': 'flat', **palm(.9, .6)})
def kohaku(density=3):
    m = Model('item/kohaku', density)
    b = m.bone('root')
    def amb(c):
        lacquer('kohaku', tone=.46)(c)
        c.tone += .22 * c.V + (c.n3(.5, 3) - .5) * .24
        c.fill('kuri', (c.n3(1.1, 6) > .76), .5)
        c.glow[:] = rgb(0xC87A1C)
        c.ga[:] = .16
    rg = np.random.default_rng(11)
    g = []
    for r, y in [(.01, 3.0), (1.1, 2.7), (2.0, 1.4), (2.4, -.1), (2.0, -1.5), (1.1, -2.1), (.01, -2.2)]:
        row = [(-math.sin(2 * math.pi * i / 9) * r * rg.uniform(.86, 1.12), y + .5 * math.sin(i * .7) * (r > .1), -math.cos(2 * math.pi * i / 9) * r * rg.uniform(.78, 1.0)) for i in range(9)]
        g.append(row + [row[0]])
    b.surface(g, amb, density=4, two_sided=False, name='kohaku')
    return m


@item({'gui': 'flat', **palm(.95, 1.0)})
def youkai_no_akashi(density=3):
    """勾玉。目が開いて脈打つ"""
    m = Model('item/youkai_no_akashi', density)
    b = m.bone('root')
    def mg(c):
        lacquer(0x3E2A66, tone=.42)(c)
        c.tone += (c.n3(.6, 4, 2) - .5) * .3
        g = np.abs(c.n3(.5, 9, 2) - .5) < .02
        c.fill(0x6FC8F0, g, .7)
        c.glow[g] = rgb(0x4FA8E8)
        c.ga[g] = .8
    b.tube([(-.2, 1.9, 0), (1.5, 1.5, 0), (1.9, -.6, 0), (.2, -2.6, 0), (-2.0, -2.9, 0)], [1.0, 1.75, 1.5, .9, .05], mg, segs=10, n=12, density=4, squash=.8)
    b.lathe([(.01, 1.62), (.6, 1.5), (.75, 1.2)], L_(flat('shu', .6), paint(lambda c: (c.fill('kuro', np.abs(c.U - .5) < .06, .2), c.glow.__setitem__(slice(None), rgb(0xE8402C)), c.ga.__setitem__(slice(None), .7)))), center=(.35, 1.35, 0), axis='z', segs=8, density=5)
    b.tube([(-.3, 2.3, 0), (-.6, 3.6, .2), (.6, 4.4, .1), (1.3, 3.2, -.1)], [.16, .16], rope('shu', .5), segs=4, n=6, density=4)
    return m


# 小さな素材: 形が単純な物はまとめて
@item({'gui': 'flat', **palm(.9, .6)})
def sumi(density=3):
    m, b = ingot('sumi', lacquer('sumi', tone=.42))
    m['root'].surface([[(-.8, .93, -3.0), (.8, .93, -3.0)], [(-.8, .93, 3.0), (.8, .93, 3.0)]], L_(lacquer('kuro', tone=.3), hem('kin', .2, sides='btlr', line=False), art(['.#.', '###', '.#.', '#.#', '...', '###', '.#.', '###', '...', '#.#', '.#.', '#.#'], {'#': 'kin'})), density=4, two_sided=False, smooth=False, name='kin')
    return m


@item({'gui': 'flat', **palm(.9, .6)})
def kinzumi(density=3):
    m, b = ingot('kinzumi', gold(tone=.5))
    m['root'].surface([[(-.8, .93, -3.0), (.8, .93, -3.0)], [(-.8, .93, 3.0), (.8, .93, 3.0)]], L_(gold(tone=.36), hem('enji', .2, sides='btlr', line=False), art(['.#.', '###', '.#.', '#.#', '...', '###', '.#.', '###', '...', '#.#', '.#.', '#.#'], {'#': 'enji'})), density=4, two_sided=False, smooth=False, name='kin')
    return m


def sheet_row(m, n, pose=None, hide=(), yaws=(25, 115, 205, 300), size=(230, 200), pitch=24, tints=None):
    """1品を4方向から。地面は品の底に合わせる"""
    from nk.render import Cam, Mesh, bounds, grid, render
    from PIL import ImageDraw
    me = Mesh(m)
    off = set()
    for b in m.order:
        if b in hide or m.bones[b].parent in off:
            off.add(b)
    me.P[np.isin(np.array(me.names)[me.bi], list(off))] = 0
    lo, hi = bounds(me, pose)
    c = (lo + hi) / 2
    d = float(np.linalg.norm(hi - lo)) / 2 / math.tan(math.radians(17)) * .92
    t = grid([render([(me, pose)], Cam(y, p, d, c, 34), size, ground=float(lo[1]) if p > 0 else False, tints=tints) for y, p in zip(yaws, (pitch, pitch, pitch, -20))], 4)
    ImageDraw.Draw(t).text((4, 2), n, fill=(30, 26, 22))
    return t


def build(names, sheet_path=None):
    from PIL import Image
    ims = []
    for n, fn in ITEMS.items():
        if names and n not in names:
            continue
        m = fn()
        m.finish(verbose=False)
        m.save()
        write_display(n)
        if sheet_path:
            pose, tints, hide = None, None, []
            if n in ('jutsu_makimono', 'makimono_open', 'monshou'):
                keep = SHOW_RANK
                hide = [b for b in m.bones if b.split('_')[0] in ('rank', 'crest', 'back', 'cap') and not (b.endswith('_' + keep[0]) or b == 'crest_' + keep[1])]
                tints = dict(school=keep[2])
            if n in ('onigiri', 'manjuu', 'senbei'):
                hide = ['b', 'c']
            if n == 'oofuusha':
                pose = {f'blade_{i + 1}': dict(rot=(0, 90 * i, 0)) for i in range(4)}
            ims.append(sheet_row(m, n, pose, hide, tints=tints))
    if ims:
        c = 1 if len(ims) < 7 else 2
        w, h = ims[0].size
        out = Image.new('RGB', (w * c, h * ((len(ims) + c - 1) // c)))
        for i, t in enumerate(ims):
            out.paste(t, (i % c * w, i // c * h))
        out.save(sheet_path)
    print(f'[items] 模型 {len(ims) or "ok"}')


import hiden_models  # noqa: E402

item({'gui': 'flat', 'firstperson_righthand': P(-1.6, 1.5, 0, 30, 24, 0, .8), 'ground': P(0, 2, 0, 8, 0, 0, .9, True), 'fixed': P(0, 0, 0, 0, 90, 45, 1.25, True)})(hiden_models.oofude)
item({'gui': 'flat', 'firstperson_righthand': P(-1.6, 1.5, 0, 30, 24, 0, .8), 'ground': P(0, 2, 0, 8, 0, 0, .8, True), 'fixed': P(0, 0, 0, 0, 90, 45, 1.1, True)})(hiden_models.hiryuusou)
