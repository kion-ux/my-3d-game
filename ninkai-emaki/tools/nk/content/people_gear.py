"""身に着ける道具: 忍具入れ・巻物・刀・荷・数珠・縄。刀の骨は sword_sheath / sword_hilt（抜いた時に visible で消す）。"""
import math

import numpy as np

from ..model import V
from ..paint import *
from .people import part
from .people_armor import solo

LE, FI, CO = 'c.leather', 'c.fitting', 'c.cord'

part('gear/pouch')(lambda k: k.pouch(1, LE, 'hip', LE))
part('gear/pouch_back')(lambda k: k.pouch(1, LE, 'back', LE))
part('gear/holster')(lambda k: k.pouch(1, LE, 'thigh', LE))
part('gear/scroll')(lambda k: k.scroll('back', 'c.inner', 'c.lacquer', CO))
part('gear/scroll_big')(lambda k: k.scroll('shoulder', 'c.inner', 'c.lacquer', CO))
part('gear/scroll_belt')(lambda k: k.scroll('belt', 'c.inner', 'c.lacquer', CO))
part('gear/sword_back')(lambda k: k.sword('back', 'c.lacquer', CO, FI, cord=LE))
part('gear/sword_waist')(lambda k: k.sword('waist', 'c.lacquer', CO, FI, straight=False))
part('gear/beads')(lambda k: k.beads('c.wood'))
part('gear/backpack')(lambda k: k.backpack('c.wood', 'c.accent'))
solo('gear/ropes')(lambda k: k.rope_wrap(CO))


def saya(b, base, rot, L1, hilt, cord=CO, r='c.lacquer', w=.62, d=.42, curve=.0):
    """鞘と柄。base=鯉口の位置。b=(鞘の骨, 柄の骨)"""
    s, h = b
    x, y, z = base
    kk = dict(rot=rot, pivot=base)
    n = 3
    for i in range(n):
        y1 = y - L1 * i / n
        s.box((x - w, y1 - L1 / n - .1, z - d + curve * i * i), (x + w, y1, z + d + curve * i * i), lacquer(r, tone=.46), name='saya', **kk)
    e = curve * (n - 1) ** 2
    s.box((x - w - .12, y - L1 - .5, z - d - .12 + e), (x + w + .12, y - L1 + .8, z + d + .12 + e), steel(FI, period=4), name='kojiri', **kk)
    s.box((x - w - .1, y - .8, z - d - .1), (x + w + .1, y + .02, z + d + .1), steel(FI, period=4), name='koiguchi', **kk)
    s.box((x - w - .12, y - 2.9, z - d - .14), (x + w + .12, y - 2.0, z + d + .14), rope(cord, along='x'), name='sageo', **kk)
    h.box((x - 1.2, y + .05, z - .9), (x + 1.2, y + .42, z + .9), steel(FI, period=3), name='tsuba', **kk)

    def ito(c):
        a, q = (c.si + c.ti) % 4, (c.si - c.ti) % 4
        c.base(cord, .42)
        c.tone[(a == 0) | (q == 0)] += .14
        c.fill('hone', (a == 2) & (q == 2), .6)
    h.box((x - .5, y + .42, z - .36), (x + .5, y + hilt, z + .36), L(ito), name='tsuka', **kk)
    h.box((x - .6, y + hilt - .1, z - .46), (x + .6, y + hilt + .45, z + .46), steel(FI, period=3), name='kashira', **kk)


@solo('gear/sword_pair')
def g_pair(k):
    """大小二本差し"""
    m = k.m
    for i, (nm, L1, hh, r) in enumerate((('sword', 13, 4.2, 112), ('kodachi', 8.5, 3.2, 100))):
        base = V(-4.95 - .1 * i, 13.6 - i * .5, -2.4 + i * 1.5)
        b = (m.bone(nm + '_sheath', 'torso', base), m.bone(nm + '_hilt', 'torso', base))
        saya(b, base, (r, 0, -6), L1, hh, curve=.12)


@solo('gear/kodachi_back')
def g_kodachi(k):
    """腰の後ろに横たえた小太刀。柄は右手側"""
    m, base = k.m, V(3.2, 13.4, 3.4)
    b = (m.bone('sword_sheath', 'torso', base), m.bone('sword_hilt', 'torso', base))
    saya(b, base, (0, 0, -78), 8.6, 3.4, w=.5, d=.55)


@solo('gear/swords_cross')
def g_cross(k):
    """背で交差させた二本の忍刀"""
    m = k.m
    for i, s in enumerate((1, -1)):
        base = V(s * 3.4, 24.6, 3.1 + i * .95)
        nm = ('sword', 'kodachi')[i]
        saya((m.bone(nm + '_sheath', 'chest', base), m.bone(nm + '_hilt', 'chest', base)), base, (0, 0, s * -36), 12, 4.0)
        m['chest'].box((-.5, 15.4, -2.78 - .12 * i), (.5, 25.4, -2.6 - .12 * i), leather(LE, tone=.4) + stitch(None, .25, 'lr'), rot=(0, 0, s * 38), pivot=(0, 20.4, 0), name='strap')


@solo('gear/oodachi')
def g_oodachi(k):
    """背負いの大太刀"""
    base = V(3.4, 25.2, 3.3)
    m = k.m
    saya((m.bone('sword_sheath', 'chest', base), m.bone('sword_hilt', 'chest', base)), base, (0, 0, -30), 20, 6.4, w=.8, d=.5)
    m['chest'].box((-.6, 15.2, -2.85), (.6, 25.4, -2.6), leather(LE) + stitch(None, .25, 'lr'), rot=(0, 0, -38), pivot=(0, 20.4, 0), name='strap')


@solo('gear/basket')
def g_basket(k):
    """背負い籠。青菜がのぞく"""
    b = k.m['chest']

    def ami(c):
        c.tone[(c.si // 1 + (c.ti // 2)) % 2 == 0] -= .12
        c.tone[c.ti % 2 == 0] += .06
        c.tone[c.ti % 6 == 5] -= .16
    mt = L(lambda c: c.base('c.straw', .5)) + L(ami)
    b.taper((-3.7, 13.8, 2.7), (3.7, 22.6, 7.6), {'u': None, '*': mt + hem(LE, .5, sides='t')}, bottom=(.78, .78), name='kago')
    b.box((-3.5, 21.6, 2.9), (3.5, 21.8, 7.4), {'u': cloth('koke', fold=.9, tone=.4), '*': None}, name='naka')
    rng = np.random.default_rng(5)
    for q in range(9):
        x, z = rng.uniform(-2.7, 2.7), rng.uniform(3.6, 6.7)
        b.petal((x, 21.6, z), (x + rng.uniform(-1.4, 1.4), 24.4 + rng.uniform(-.6, 1.2), z + rng.uniform(-.8, 1.2)), 1.5, cloth('uguisu' if q % 3 else 'koke', fold=.8, tone=.55), n=3, name='na')
    for s in (1, -1):
        b.box((s * 2.3, 17.4, -2.85), (s * 3.2, 24.6, -2.6), rope('c.straw', pitch=1.6), name='strap')
        b.box((s * 2.3, 24.3, -2.8), (s * 3.2, 24.65, 2.9), rope('c.straw', pitch=1.6), name='strap')


@solo('gear/firewood')
def g_firewood(k):
    """背負子に積んだ薪"""
    b = k.m['chest']
    for s in (1, -1):
        b.box((s * 2.3, 13.2, 2.7), (s * 2.9, 26.4, 3.3), wood('c.wood'), name='shoiko')
        b.box((s * 2.3, 17.4, -2.85), (s * 3.2, 24.6, -2.6), rope('c.straw', pitch=1.6), name='strap')
        b.box((s * 2.3, 24.3, -2.8), (s * 3.2, 24.65, 2.9), rope('c.straw', pitch=1.6), name='strap')
    b.box((-3.4, 14.0, 3.2), (3.4, 14.6, 7.0), wood('c.wood', axis='x'), name='shoiko')
    rng = np.random.default_rng(3)
    end = L(lambda c: c.base('c.wood', .72), lambda c: c.tone.__setitem__(np.hypot(c.U - .5, c.V - .5) > .36, .40))
    for r in range(5):
        for q in range(2 if r % 2 else 3):
            w = 5.2 + rng.uniform(-.7, .9)
            y, z = 15.5 + r * 1.75, 4.1 + q * 1.35 + (.65 if r % 2 else 0)
            b.box((-w + rng.uniform(-.4, .4), y - .8, z - .62), (w, y + .8, z + .62), {'ew': end, '*': wood('kuri' if (r + q) % 3 else 'c.wood', axis='x', seed=r * 3 + q)}, rot=(rng.uniform(-14, 14), 0, 0), name='maki')
    for x in (-2.8, 2.8):
        b.box((x - .35, 14.4, 3.1), (x + .35, 24.2, 7.6), rope('c.straw', pitch=1.6), name='nawa')


@solo('gear/furoshiki')
def g_furoshiki(k):
    """斜めに背負った風呂敷包み"""
    b = k.m['chest']
    mt = cloth('c.accent', fold=1.0, slant=.8)
    b.taper((-3.6, 16.6, 2.5), (3.6, 21.4, 5.9), mt, top=(.8, .8), bottom=(.8, .7), rot=(0, 0, 26), name='fukuro')
    b.taper((-2.6, 16.0, 3.0), (2.6, 22.0, 5.6), mt, top=(.7, .7), bottom=(.7, .7), rot=(0, 0, 26), name='fukuro')
    for z, r in ((-2.8, -36), (2.5, 36)):
        b.box((-.75, 15.0, z - .15), (.75, 25.5, z + .15), mt, rot=(0, 0, r if z < 0 else -36), pivot=(0, 20.2, 0), name='obi')
    b.cbox((-1.6, 21.6, -3.05), (1.8, 1.5, .8), mt, rot=(0, 0, 36), name='knot')
    for s in (1, -1):
        b.taper((-1.6 + s * .4, 20.9, -3.3), (-1.6 + s * 2.2, 22.6, -2.95), mt, rot=(0, 0, 36 + s * 14), name='knot')


@solo('gear/gourd')
def g_gourd(k):
    """腰の瓢箪"""
    m = k.m
    p = V(4.9, 12.0, -.6)
    b = m.bone('gourd_1', 'torso', p + V(0, 1.0, 0), dyn='pouch')
    b.lathe([(.35, 1.5), (.45, .9), (1.0, .3), (.95, -.4), (.7, -.9), (1.35, -1.7), (1.5, -2.6), (1.1, -3.5), (.3, -3.8)], lacquer(LE, tone=.6), center=p, segs=8, smooth=True, name='hyoutan')
    b.lathe([(.32, 2.0), (.32, 1.4)], wood('c.wood'), center=p, segs=6, caps=(wood('c.wood'), False), name='sen')
    b.lathe([(.78, -.55), (.86, -.8), (.78, -1.05)], rope(CO, along='x'), center=p, segs=8, name='himo')
    b.tube([p + V(0, .9, .3), p + V(-.4, 1.5, .5), p + V(-.7, 1.7, .2)], .14, rope(CO), segs=4, n=3, name='himo')


@solo('gear/quiver')
def g_quiver(k):
    """矢筒"""
    b = k.m['chest']
    kk = dict(rot=(0, 0, 24), pivot=(-1.5, 19, 4.2))
    b.taper((-3.0, 12.6, 2.9), (0, 23.2, 5.3), leather(LE) + hem(FI, .5, sides='tb') + stitch(None, .5, 'lr'), top=(1.08, 1.05), bottom=(.85, .85), name='yazutsu', **kk)
    rng = np.random.default_rng(2)
    for q in range(6):
        x, z, h = -2.6 + (q % 3) * 1.05, 3.5 + (q // 3) * 1.1, 26.4 + rng.uniform(-.6, .8)
        b.box((x - .14, 22.5, z - .14), (x + .14, h, z + .14), wood('c.wood', tone=.6), name='ya', **kk)
        for r in (0, 90):
            b.box((x - .5, h - 2.3, z - .02), (x + .5, h - .3, z + .02), feather('c.accent' if q % 2 else 'c.inner', w=1.0, l=1.0), faces='ns', rot=(0, r, 24), pivot=(-1.5, 19, 4.2) if r == 0 else (x, h - 1, z), name='hane') if r == 0 else None
    b.box((-.55, 15.0, -2.9), (.55, 25.4, -2.65), leather(LE) + stitch(None, .25, 'lr'), rot=(0, 0, 38), pivot=(0, 20.4, 0), name='strap')


@solo('gear/umbrella')
def g_umbrella(k):
    """背に差した閉じた番傘"""
    b = k.m['chest']
    kk = dict(rot=(0, 0, 34), pivot=(0, 19, 3.4))
    rib = L(lambda c: c.tone.__setitem__(c.ix % 2 == 0, c.tone[c.ix % 2 == 0] - .14))
    b.lathe([(.35, 8.6), (.95, 7.6), (1.25, 1.0), (1.05, -3.4)], cloth('c.accent', fold=.2) + rib + hem('c.lacquer', .5, sides='tb'), center=(0, 19, 3.6), segs=8, smooth=False, name='kasa', **kk)
    b.box((-.25, 12.0, 3.35), (.25, 16.2, 3.85), wood('c.wood'), name='e', **kk)
    b.lathe([(1.35, 2.2), (1.4, 1.6)], rope(CO, along='x'), center=(0, 19, 3.6), segs=8, name='himo', **kk)


@solo('gear/ofuda')
def g_ofuda(k):
    """腰に下げた札の束"""
    m = k.m

    def moji(c):
        x, y = c.ix - c.w // 2, c.iy
        c.fill('c.accent', (np.abs(x) <= 0) & (y > 1) & (y < c.h - 2), .5)
        c.fill('c.accent', (np.abs(x) <= 1) & (y % 3 == 2) & (y < c.h - 2), .5)
        c.fill('c.accent', (y == 0), .4)
    for q, (x, z, r) in enumerate(((4.75, -1.6, 90), (4.8, -.1, 90), (4.75, 1.4, 90))):
        b = m.bone(f'fuda_{"abc"[q]}', 'torso', (x, 12.4, z), dyn='cloth')
        b.surface([[(x + .02 * j, 12.5 - j * 1.4, z + .62), (x + .02 * j, 12.5 - j * 1.4, z - .62)] for j in range(4 - q % 2)], paper('c.inner') + L(moji), smooth=False, name='fuda')


@solo('gear/kiseru')
def g_kiseru(k):
    """帯に挟んだ煙管と煙草入れ"""
    b = k.m['torso']
    kk = dict(rot=(0, 0, 38), pivot=(1.8, 13.6, -2.9))
    b.box((1.6, 12.0, -3.05), (2.0, 15.4, -2.7), wood('c.wood'), name='rao', **kk)
    b.box((1.5, 15.2, -3.1), (2.1, 16.4, -2.65), steel(FI, period=3), name='gankubi', **kk)
    b.cbox((1.8, 16.4, -3.2), (.8, .5, .7), steel(FI, period=3), name='hizara', **kk)
    p = k.m.bone('tabako_1', 'torso', (3.0, 12.4, -2.9), dyn='pouch')
    p.box((2.2, 10.0, -3.4), (4.0, 12.0, -2.75), leather(LE) + hem(None, .5, sides='t') + rivets([(.8, .8)], FI), name='ire')


@solo('gear/tools')
def g_tools(k):
    """大工・鍛冶の道具。玄能と鑿を帯に差す"""
    b = k.m['torso']
    kk = dict(rot=(0, 0, 10), pivot=(4.6, 12, 0))
    b.box((4.5, 8.4, -.3), (5.0, 14.4, .3), wood('c.wood'), name='e', **kk)
    b.box((4.2, 13.8, -1.5), (5.3, 15.2, 1.5), steel('c.plate', period=5), name='gennou', **kk)
    for i in range(2):
        z = 2.95
        x = -1.6 + i * 1.5
        b.box((x, 13.2, z), (x + .6, 16.4, z + .6), wood('c.wood', tone=.6), name='nomi')
        b.box((x + .1, 9.8, z + .1), (x + .5, 13.2, z + .45), steel('c.blade', period=4), name='nomi')


@solo('gear/chain')
def g_chain(k):
    """肩から腰へ渡した鎖と分銅"""
    k.chain_drape((3.6, 24.4, -2.95), (-3.8, 14.8, -2.95), 'chest', sag=.4, n=13, r='c.plate')
    k.chain_drape((3.6, 24.4, 2.95), (-3.8, 14.8, 2.95), 'chest', sag=.4, n=13, r='c.plate')
    p = V(-4.5, 13.0, -1.4)
    for i, b in enumerate(k.m.chain('fundou', 'torso', [p + V(0, -i * 1.5, 0) for i in range(4)], 'chain')):
        for j in range(2):
            b.cbox(p + V(0, -i * 1.5 - .4 - j * .75, 0), (.3, .95, .7) if j else (.7, .95, .3), steel('c.plate', period=2), name='kusari')
        if i == 2:
            b.taper(p + V(-.7, -6.6, -.7), p + V(.7, -4.6, .7), steel('c.plate', period=4), top=(.4, .4), name='fundou')


@solo('gear/insect_cage')
def g_cage(k):
    """蟲籠。腰で揺れる竹籠の中に赤い眼"""
    p = V(4.9, 12.2, .4)
    b = k.m.bone('cage_1', 'torso', p, dyn='pouch')
    b.box(p + V(-.8, -4.0, -1.1), p + V(.9, -.7, 1.1), L(lambda c: c.base('c.lacquer', .18), lambda c: c.fill('c.accent', (c.iy % 4 == 2) & (c.ix % 3 == 1), .7), lambda c: c.fill('c.straw', c.ix % 2 == 0, .45)), name='kago')
    for y in (-4.2, -.8):
        b.box(p + V(-1.0, y, -1.3), p + V(1.1, y + .45, 1.3), wood('c.wood', axis='x'), name='waku')
    b.tube([p + V(0, -.5, -.7), p + V(0, .4, 0), p + V(0, -.5, .7)], .14, rope(CO), segs=4, n=4, name='tsuru')


@solo('gear/kurowana')
def g_kurowana(k):
    """黒縄衆の印。左肩から右腰へ斜めに掛けた朱の太縄。遠目にも一本の線として読める太さ"""
    m = k.m
    rp = rope(CO, pitch=2.2)
    m['chest'].tube([(-3.3, 25.0, 1.2), (-3.4, 25.3, -.6), (-2.9, 23.9, -3.0), (-.8, 20.6, -3.75), (1.3, 17.6, -3.7)], .78, rp, segs=6, n=12, smooth=True, cap=False, name='nawa')
    m['torso'].tube([(1.1, 17.9, -3.72), (3.3, 14.9, -3.2), (4.75, 13.2, -1.6), (5.0, 12.8, .4)], .78, rp, segs=6, n=8, smooth=True, cap=False, name='nawa')
    # 背の半分は、合羽や外套を着れば下に隠れる（それらの drop で消える）
    lo, up = m.bone('nawa_ushiro_a', 'torso', (0, 12, 0)), m.bone('nawa_ushiro_b', 'chest', (0, 18, 0))
    lo.tube([(5.0, 12.8, .4), (4.3, 13.4, 2.6), (2.6, 15.4, 3.5), (.9, 17.8, 3.7)], .78, rp, segs=6, n=8, smooth=True, cap=False, name='nawa')
    up.tube([(1.1, 17.5, 3.72), (-.9, 20.6, 3.75), (-2.8, 23.8, 3.0), (-3.3, 25.1, 1.0)], .78, rp, segs=6, n=10, smooth=True, cap=False, name='nawa')
    # 右腰の結び目と、短く垂れた二本の端。胸には一本の線だけを残す
    kn = V(4.55, 13.4, -2.9)
    m['torso'].cbox(kn, (1.9, 2.2, 1.9), rope(CO, pitch=1.6), rot=(0, 20, 28), name='musubi')
    m['torso'].cbox(kn + V(0, 0, -.2), (1.1, 2.6, 1.7), rope(CO, pitch=1.6, along='x'), rot=(0, 20, 28), name='musubi')
    for t in range(2):
        pts = [kn + V(-.5 + t * 1.1, -1.0 - j * 1.35, -.55 + t * .5) for j in range(3)]
        bs = m.chain('nawajiri' + 'ab'[t], 'torso', pts, 'tassel')
        for j, b in enumerate(bs):
            b.box(pts[j] + V(-.42, -1.45, -.42), pts[j] + V(.42, .1, .42), rope(CO, pitch=1.6), name='nawajiri')
            if j == len(bs) - 1:
                b.taper(pts[j] + V(-.7, -2.8, -.7), pts[j] + V(.7, -1.35, .7), fur(CO, length=1.0) + hole(ragged(.8, 1.4)), top=(.55, .55), name='nawajiri')
