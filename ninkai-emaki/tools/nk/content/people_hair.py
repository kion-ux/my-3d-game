"""髪と髭。色は 'c.hair' / 'c.beard'、結い紐は 'c.cord'。

骨: hair_cap(頭皮の地) hair_crown(頭頂のふくらみ) hair_bangs(前髪) hair_top/hair_back…(揺れる束)。
笠や頭巾は、邪魔になる骨だけを drop で消す（people_armor.py）。
"""
import math

import numpy as np

from ..model import V
from ..paint import *
from .people import part

H = 'c.hair'
CORD = lambda pitch=.8: rope('c.cord', along='x', pitch=pitch)


def sort_bones(k):
    """頭の骨に置いた毛束を、笠の下で消せるよう 地・頭頂・前髪 の骨へ分ける"""
    m = k.m
    hd = m['head']
    todo = [e for e in hd.elems if e.name != 'ghost']
    if not todo:
        return
    for n in ('hair_cap', 'hair_crown', 'hair_bangs'):
        if n not in m:
            m.bone(n, 'head', (0, 24, 0))
    for e in todo:
        pts = np.concatenate([e.world(p.grid.reshape(-1, 3)) for p in e.patches])
        lo, hi = pts.min(0), pts.max(0)
        # 笠の屋根（people_armor の kasa / kasa_deep）を突き抜ける毛束は頭頂と一緒に消える
        r = np.hypot(pts[:, 0], pts[:, 2])
        poke = not e.name.startswith('cap') and (pts[:, 1] > np.interp(r, [1.8, 5.2, 6.5, 8.3], [35.6, 33.6, 32.5, 29.4])).any()
        if poke or e.name in ('crown',) or lo[1] > 31.2 or (e.name == 'lock' and hi[1] > 32.4) or (e.name.startswith('lock') and hi[1] > 30.4 and lo[2] > -4.55 and max(-lo[0], hi[0], hi[2]) > 5.0):
            t = 'hair_crown'
        elif e.name in ('lock', 'bang') and lo[2] < -4.55 and hi[2] < 0:
            t = 'hair_bangs'
        else:
            t = 'hair_cap'
        e.bone = m[t]
        m[t].elems.append(e)
        hd.elems.remove(e)
    for n in ('hair_cap', 'hair_crown', 'hair_bangs'):
        if not m[n].elems:
            m.order.remove(n)
            del m.bones[n]


def fringe(k, y, infl=.38, side=None, seed=300, amp=1.0):
    """襟足の毛先。後ろの下端 y（と横の下端 side）を、長さの違う束で切り崩す"""
    rng = np.random.default_rng(seed)
    b, z, w = k.m['head'], 4 + infl, 4 + infl
    n = 6
    for q in range(n):
        x0, x1 = -w + 2 * w * q / n, -w + 2 * w * (q + 1) / n
        L = amp * rng.uniform(.5, 1.7)
        b.taper((x0 - .05, y - L, z - 1.1), (x1 + .05, y + 1.0, z + .10), {'u': None, '*': hair(H, .42, seed=seed + q)}, bottom=(.45, .45), rot=(-4, 0, rng.uniform(-5, 5)), name='lockb')
    if side is not None:
        for s in (1, -1):
            for q in range(2):
                z0 = -1.9 + q * 1.4
                b.taper((s * (w - .8), side - amp * rng.uniform(.4, 1.1), z0), (s * (w + .08), side + .9, z0 + 1.5), {'u': None, '*': hair(H, .42, seed=seed + 20 + q + s)}, bottom=(.6, .4), name='lockb')


FRINGE = {'crop': (25.6, .32, 27.4), 'spiky': (24.6, .38, None), 'swept': (24.6, .38, 26.4), 'bob': (24.2, .5, None), 'topknot': (25.4, .30, None), 'afro': (25, .38, 27), 'mussy': (25.2, .34, 26.9),
          'sougami': (25.6, .32, 26.4), 'okappa': (26.0, .44, 26.2), 'bun': (25.4, .38, 26.4), 'ponytail': (25.6, .38, None), 'twintail': (25.4, .38, None), 'chonmage': (25.2, .36, None)}


def style(name, seed=1, **info):
    def deco(f):
        def g(k):
            k.nomirror = True
            k.hair_r, k.hair_t, k.bang_mode = H, None, 'full'
            f(k)
            if name in FRINGE:
                y, i, sd = FRINGE[name]
                fringe(k, y, i, sd, 300 + seed, .6 if name in ('ponytail', 'twintail', 'bun', 'topknot', 'chonmage') else .8 if name == 'bob' else 1)
            sort_bones(k)
        part('hair/' + name, seed=seed, **info)(g)
        return f
    return deco


for i, n in enumerate(('crop', 'spiky', 'wild', 'swept', 'topknot', 'long', 'braids', 'braid', 'bob', 'mohawk', 'elder', 'afro')):
    style(n, seed=3 + i)(lambda k, n=n: getattr(k, 'hair_' + n)())
style('ponytail', 21)(lambda k: k.hair_ponytail('c.cord'))
style('lowtail', 22)(lambda k: k.hair_lowtail('c.cord'))
style('twintail', 23)(lambda k: k.hair_twintail('c.cord'))
style('bun', 24)(lambda k: k.hair_bun())


@style('shaved')
def shaved(k):
    """剃髪。青く残る剃り跡"""
    k.m['head'].box((-4, 28.4, -4), (4, 32, 4), {'d': None, 'n': None, '*': skin('c.skin') + tone(-.04)+ tone(-.05).on(lambda c: (c.face != 'u') & (c.P[..., 1] > 29.0))}, inflate=.03, name='scalp')


@style('chonmage', 31)
def chonmage(k):
    """月代を剃り、髷を前へ倒す"""
    b, i = k.m['head'], .36
    h = lambda s, r=None, t=.44: hair(H, t, seed=s, ring=r)
    b.box((-4, 30, -4), (4, 32, 4), {'d': None, 'n': None, '*': skin('c.skin') + tone(-.05)}, inflate=.04, name='pate')
    for s in (1, -1):
        b.taper((s * 3.3, 27.0, -2.3), (s * (4 + i), 31.6, 1.2), {'d': h(3), '*': h(1, 30)}, top=(.75, 1), shift=(-s * .0, 0), name='side')
        b.box((s * 3.95, 25.9, -1.7), (s * 4.3, 27.2, -.6), h(4), name='side')
        k.lock('head', [(s * 4.1, 31.0, -2.2), (s * 4.3, 31.6, -.2), (s * 3.4, 32.2, 1.8)], .75, .6, seed=8 + s, n=3)
    b.box((-4 - i, 25.2, 1.0), (4 + i, 31.4, 4 + i), h(2, 29.6), name='back')
    b.taper((-3.9, 31.2, 1.6), (3.9, 32.7, 4.3), h(5, None, .5), top=(.72, .6), shift=(0, -.3), name='back')
    t = k._hbone('hair_top', (0, 32.4, 2.2))
    k.m[t].taper((-1.1, 31.9, 1.9), (1.1, 33.7, 4.0), h(6, 33.0, .46), top=(.8, .7), shift=(0, -.3), name='mage')
    k.m[t].cbox((0, 33.0, 2.2), (1.9, 1.5, .7), rope('c.trim', along='y'), name='motoyui')
    k.m[t].taper((-.82, 32.35, -1.9), (.82, 33.75, 2.4), {'u': hair(H, .54, seed=9), '*': h(7, None, .46)}, bottom=(.85, 1), rot=(3, 0, 0), name='mage')
    k.m[t].taper((-1.0, 32.2, -3.0), (1.0, 33.55, -1.7), h(8, None, .5), bottom=(.8, .9), rot=(3, 0, 0), pivot=(0, 33, .4), name='mage')


@style('mussy', 32)
def mussy(k):
    """町の男。無造作に伸びた短い髪"""
    k.cap(back=25.2, side=26.9, infl=.34)
    k.crown(.9, locks=False)
    rng = np.random.default_rng(4)
    for r, (n, rad, y0, L) in enumerate(((5, 1.2, 33.6, 2.6), (9, 2.9, 33.2, 3.0))):
        for q in range(n):
            a = 2 * math.pi * (q + r * .5) / n + rng.uniform(-.2, .2)
            x, z = math.sin(a), -math.cos(a)
            k.lock('head', [(x * rad * .5, y0, z * rad * .5), (x * (rad + .9), y0 + .2 + rng.uniform(-.1, .5), z * (rad + .9)), (x * (rad + L * .8), y0 - L * .55 - r * .4, z * (rad + L * .8))], 1.25, .5, seed=20 + q + r * 9, n=3)
    k.bangs([(3.2, 4.2, 1.0), (1.8, 2.8, .8), (.3, 1.2, .95), (-1.2, -.7, .7), (-2.6, -2.0, 1.0), (-3.6, -4.5, .9)], r=.95)


@style('sougami', 33)
def sougami(k):
    """総髪。撫で上げて後ろの高い所で束ねた短い房（忍に多い）"""
    k.cap(front=30.2, back=25.6, infl=.32)
    k.crown(.8, locks=False)
    for q, x in enumerate((-3.2, -1.9, -.6, .7, 2.0, 3.3)):
        k.lock('head', [(x, 30.5, -4.3), (x * .9, 32.9, -3.4), (x * .55, 33.5, .4), (x * .2, 33.2, 3.2)], .95, .5, seed=10 + q, n=4, mid=1.0, tip=.4)
    t = k._hbone('hair_top', (0, 32.8, 3.4), dyn='hair_long')
    k.m[t].cbox((0, 33.0, 3.9), (1.9, 1.6, 1.2), CORD(), rot=(25, 0, 0), name='tie')
    for q, (dx, dy, dz) in enumerate(((0, 3.0, 3.4), (1.9, 2.2, 3.0), (-1.9, 2.3, 3.0), (1.2, .2, 4.2), (-1.1, .1, 4.3), (0, 1.4, 4.4))):
        k.lock(t, [(dx * .15, 33.1, 4.2), (dx * .7, 33.4 + dy * .7, 4.4 + dz * .55), (dx * 1.25, 32.8 + dy, 4.2 + dz)], 1.05, .7, seed=30 + q, n=3, up=(1, 0, 0))
    for s in (1, -1):
        k.lock('head', [(s * 4.0, 30.4, -3.0), (s * 4.7, 28.6, -3.5), (s * 4.4, 26.2, -3.5)], .7, .45, seed=60 + s, n=3)


@style('halfup', 34)
def halfup(k):
    """上半分だけ結った長い髪"""
    k.hair_long()
    b = k._hbone('hair_top', (0, 32.4, 3.0))
    k.m[b].lathe([(.3, 35.0), (1.25, 34.6), (1.6, 33.7), (1.2, 32.7), (.7, 32.2)], hair(H, .48, ring=0, seed=3), center=(0, 0, 3.2), segs=8, smooth=False)
    k.m[b].cbox((0, 32.7, 3.2), (2.2, .6, 2.2), CORD(), name='tie')
    for s in (1, -1):
        k.lock('head', [(s * 4.2, 30.4, -2.4), (s * 4.7, 30.9, .8), (s * 2.0, 32.0, 4.6)], .8, .45, seed=60 + s, n=4, mid=1, tip=.4)


@style('hime', 35)
def hime(k):
    """姫切り。揃えた前髪と、頬で切った横髪"""
    k.cap(back=24.4)
    k.crown(1.1, locks=False)
    k.hair_t = None
    for q in range(8):
        x = -3.5 + q
        k.m['head'].taper((x - .52, 28.7 - .12 * (q % 2), -4.85), (x + .52, 31.8, -4.4), hair(H, .45, seed=q, ring=30.6), bottom=(.92, .6), name='bang')
    for s in (1, -1):
        k.m['head'].taper((s * 3.55, 24.6, -4.75), (s * 4.75, 31.2, -2.7), hair(H, .43, seed=11 + s, ring=29.5), bottom=(.95, .9), name='side')
    pts = [(0, 28, 4.1), (0, 23.6, 4.5), (0, 19.0, 4.7), (0, 14.4, 4.8)]
    for i, b in enumerate(k.m.chain('hair_back', 'head', pts, 'hair_long')):
        y0, y1, w = pts[i][1], pts[i + 1][1], (4.3, 4.2, 4.0)[i]
        for q in range(4):
            x = (q - 1.5) * w * .5
            b.taper((x - w * .27, y1 - .1, 3.9 + .15 * i), (x + w * .27, y0 + .5, 5.2 + .1 * i), hair(H, .43, seed=90 + q + i * 7, ring=26 if i == 0 else None), bottom=(1.0, .85 if i == 2 else 1), name='longhair')


@style('shimada', 36)
def shimada(k):
    """町娘の結い髪。張り出した鬢、髱、髷に櫛と簪"""
    b, h = k.m['head'], lambda s, r=None, t=.42: hair(H, t, seed=s, ring=r)
    k.cap(front=30.3, side=28.4, back=26.2, infl=.30)
    b.taper((-3.9, 30.9, -5.0), (3.9, 33.5, -1.2), h(1, 32.2), top=(.80, .60), bottom=(1.0, .82), shift=(0, .5), name='crown')
    for s in (1, -1):
        b.taper((s * 3.6, 27.5, -3.0), (s * 5.7, 31.6, 1.9), h(4 + s, 30.0), top=(.45, .75), bottom=(.72, .8), shift=(-s * .5, 0), name='bin')
    b.taper((-2.9, 25.2, 3.4), (2.9, 30.4, 6.3), h(7, 28.6), top=(.85, .45), bottom=(.62, .55), shift=(0, -.7), name='tabo')
    t = k._hbone('hair_top', (0, 32.6, 1.0))
    q = k.m[t]
    q.taper((-1.9, 32.5, -.8), (1.9, 35.9, 3.6), h(8, 34.6), top=(.9, .72), bottom=(.62, .72), name='mage')
    q.taper((-2.2, 34.4, .4), (2.2, 36.4, 4.7), h(9, 35.7, .48), top=(.85, .7), name='mage')
    q.cbox((0, 33.6, 1.2), (3.1, .9, 3.6), cloth('c.accent', fold=.6), name='tegara')
    q.taper((-1.8, 33.1, -2.1), (1.8, 34.5, -1.6), lacquer('c.lacquer') + hem('kin', .5, sides='t', line=False), top=(.72, .8), rot=(-16, 0, 0), name='kushi')
    q.box((-4.4, 33.3, .8), (4.4, 33.65, 1.15), gold(), rot=(0, 0, 5), name='kanzashi')
    q.cbox((-4.5, 33.0, 1.0), (1.1, 1.1, .8), lacquer('c.accent'), rot=(0, 0, 45), name='tama')
    f = k.m.bone('kanzashi_1', t, (-4.5, 32.6, 1.0), dyn='tassel')
    f.box((-4.72, 30.6, .8), (-4.28, 32.7, 1.2), rope('c.accent', pitch=.8), name='tassel')


@style('lowbun', 37)
def lowbun(k):
    """うなじで丸めた髪。女房・薬師"""
    k.cap(back=24.9)
    k.crown(.8, locks=False)
    for s in (1, -1):
        for q in range(3):
            k.lock('head', [(s * .3, 32.7 - q * .1, -4.2 + q * 1.5), (s * 2.9, 32.6, -4.9 + q * 2.0), (s * 4.75, 29.4 - q * .6, -2.9 + q * 2.1), (s * 3.2, 26.3, 3.6)], 1.15, .42, seed=10 + q + s, n=5, mid=1, tip=.35)
    b = k._hbone('hair_low', (0, 26.8, 4.6))
    k.m[b].lathe([(.3, 28.6), (1.6, 28.1), (2.15, 26.8), (1.7, 25.5), (.3, 24.9)], hair(H, .46, ring=0, seed=3), center=(0, 0, 5.2), segs=8, smooth=False)
    k.m[b].box((-2.9, 26.9, 5.0), (2.9, 27.25, 5.35), wood('c.wood', axis='x'), rot=(0, 0, 24), name='kanzashi')


@style('undercut', 38)
def undercut(k):
    """横を刈り、上だけ長く後ろへ流す"""
    b = k.m['head']
    b.box((-4.1, 26.8, -2.2), (4.1, 31, 4.1), {'u': None, 'd': None, 'n': None, '*': hair(H, .36, seed=2)}, name='shaved')
    k.cap(front=30.4, side=30.2, back=29.4, infl=.34, sideburn=False)
    t = k._hbone('hair_top', (0, 32, 1))
    for q, x in enumerate((-3.3, -2.0, -.7, .6, 1.9, 3.2)):
        k.lock(t if abs(x) < 2.5 else 'head', [(x, 30.7, -4.2), (x * 1.02, 33.9 + .4 * (q % 2), -4.0), (x * 1.0, 34.3, -.4), (x * .9, 32.6 - .5 * (q % 3), 5.6)], 1.3, .5, seed=20 + q, n=4, mid=1.0)
    for q, x in enumerate((-2.6, -.9, .9, 2.6)):
        k.lock(t, [(x, 32.6, 1.6), (x, 32.3, 4.6), (x * 1.1, 29.4 - .6 * (q % 2), 5.8)], 1.2, .5, seed=40 + q, n=3)


@style('tuft', 39)
def tuft(k):
    """幼子の髪。頭頂と耳の上だけ残す"""
    k.m['head'].box((-4, 28.4, -4), (4, 32, 4), {'d': None, 'n': None, '*': skin('c.skin') + tone(-.04)}, inflate=.03, name='scalp')
    b = k._hbone('hair_top', (0, 32, 0))
    k.m[b].box((-2.0, 31.6, -2.4), (2.0, 32.5, 1.6), hair(H, .46, seed=1), name='cap')
    k.m[b].cbox((0, 32.9, -.2), (1.3, .7, 1.3), CORD(), name='tie')
    for q, (x, z) in enumerate(((0, -1.6), (1.4, .1), (-1.4, .2), (.2, 1.5))):
        k.lock(b, [(x * .2, 32.9, z * .2 - .2), (x * .7, 34.4, z * .7 - .2), (x * 1.3, 34.9, z * 1.3 - .2)], .8, .7, seed=5 + q, n=2)
    for s in (1, -1):
        k.m['head'].taper((s * 3.7, 27.6, -1.6), (s * 4.4, 30.4, .8), hair(H, .44, seed=7 + s), bottom=(.9, .6), name='side')


@style('okappa', 40)
def okappa(k):
    """里の子のおかっぱ。短い横髪と丸い後ろ頭"""
    k.cap(front=29.6, side=26.2, back=26.0, infl=.44)
    k.crown(1.3, locks=False)
    for q in range(7):
        x = -3.6 + q * 1.2
        k.m['head'].taper((x - .62, 28.8 - .2 * (q % 2), -4.95), (x + .62, 32.0, -4.42), hair(H, .45, seed=q, ring=30.6), bottom=(.75, .5), name='bang')
    k.lock('head', [(.2, 33.4, .2), (.7, 35.0, -.4), (2.0, 35.3, -.9)], .55, .6, seed=9, n=3)


@style('tied_long', 41)
def tied_long(k):
    """腰まで届く髪を背の中ほどで束ねる（上忍・武家の女）"""
    k.cap(back=24.6)
    k.crown()
    k.bangs([(3.4, 4.6, 2.0), (2.4, 3.8, 1.4), (1.0, 2.6, .9), (-1.0, -2.6, .9), (-2.4, -3.8, 1.4), (-3.4, -4.6, 2.0)], r=.9)
    pts = [(0, 28, 4.1), (0, 23.4, 4.6), (0, 18.6, 4.8), (0, 13.8, 4.8), (0, 9.4, 4.9)]
    for i, b in enumerate(k.m.chain('hair_back', 'head', pts, 'hair_long')):
        y0, y1 = pts[i][1], pts[i + 1][1]
        if i == 0:
            for q in range(5):
                x = (q - 2) * 1.55
                b.tube([(x, y0 + .9, 3.9 - abs(x) * .16), (x * .9, (y0 + y1) / 2, 4.7 - abs(x) * .14), (x * .48, y1 - .1, 4.7)], [1.2, 1.15, .9], hair(H, .43, seed=90 + q, ring=26), segs=4, n=2, squash=.62, smooth=False, up=(0, 0, 1), name='longhair')
        else:
            w = (1.75, 1.95, 1.5)[i - 1]
            b.taper((-w, y1 - (.05 if i < 3 else 1.2), 4.1), (w, y0 + .1, 5.7), hair(H, .43, seed=70 + i), top=((.72, .9) if i == 1 else (1, 1)), bottom=((1, 1) if i < 3 else (.25, .4)), name='longhair')
    k.m['hair_back_2'].cbox((0, 23.0, 4.9), (2.5, 1.4, 1.8), cloth('c.cord', fold=.5), name='tie')
    for s in (1, -1):
        k.m['hair_back_2'].taper((s * .5, 20.4, 5.7), (s * 1.3, 23.0, 6.0), cloth('c.cord', fold=.5) + hem(None, .5), rot=(0, 0, s * 9), name='tie')


# ---- 髭 --------------------------------------------------------------------
def beard(name):
    def f(k):
        k.nomirror, k.hair_r, k.hair_t = True, 'c.beard', None
        k.beard(name, 'c.beard')
    part('beard/' + name, seed=5)(f)


for _n in ('long', 'goatee', 'full', 'mustache'):
    beard(_n)
