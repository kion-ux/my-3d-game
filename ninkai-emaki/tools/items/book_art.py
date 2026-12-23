"""書物・銭・忍術の巻物の絵。"""
import math

import numpy as np
from sprite import K, N, R, S, W, XX, YY, Axis, Sprite, ball, cyl, stripes
from tools_art import glyph

ITEMS = {}


def item(fn):
    ITEMS[fn.__name__] = fn
    return fn


@item
def shinobi_no_sho():
    s = Sprite()
    # 藍の和綴じ本。朱の糸、題簽に「忍」
    o = (2.4, 2.2)
    cov = [(5.0, 6.6, 1), (22.6, 2.8, 1), (27.0, 23.6, 1), (9.6, 28.0, 1)]
    back = [(x + o[0], y + o[1]) for x, y, _ in cov]
    s.fill(K.poly(back), R.AI, .22)
    for i in range(4):          # 小口の紙
        k = .85 - i * .22
        s.fill(K.poly([(x + o[0] * k, y + o[1] * k) for x, y, _ in cov]), R.WASHI, .82 - (i % 2) * .30)
    m = K.poly(cov)
    e1, e2 = np.array([17.6, -3.8]), np.array([4.6, 21.4])
    M = np.linalg.inv(np.stack([e1, e2], 1))
    U = M[0, 0] * (XX - 5) + M[0, 1] * (YY - 6.6)
    V = M[1, 0] * (XX - 5) + M[1, 1] * (YY - 6.6)
    # 布表紙に麻の葉を織り出す
    f = np.minimum.reduce([np.abs(((U * 5 + V * 3 * k) % 1) - .5) for k in (-1, 1)] + [np.abs(((V * 6) % 1) - .5) * 1.0])
    s.fill(m, R.AI, .46 + .24 * (1 - (U + V) / 2) + (f < .09) * .13, clean=False)
    s.fill(K.both(m, ((U < .035) | (V < .03)).astype(np.float32)), R.AI, .86, inside=True, thr=.4)
    # 綴じ
    sp = K.both(m, (np.abs(U - .165) < .03).astype(np.float32))
    s.fill(sp, R.SHU, .74, inside=True, thr=.38)
    for v in (.06, .34, .62, .92):
        s.fill(K.both(m, ((np.abs(V - v) < .028) & (U < .18)).astype(np.float32)), R.SHU, .80, inside=True, thr=.36)
    # 題簽
    lab = K.both(m, ((U > .42) & (U < .90) & (V > .12) & (V < .72)).astype(np.float32))
    s.fill(lab, R.WASHI, .84 - .12 * V, inside=True, line=.6)
    s.bits(glyph('忍', 13), (14, 8), '#17141e')
    s.bits(['###', '###', '##.'], (22, 21), '#c23a2c')
    return s.edge()


@item
def kannoushi():
    s = Sprite()
    # 気に感じる紙。握った者の質が五方の角から滲み出る
    p = [(12.0, 2.0, 1), (20.6, 5.0), (30.0, 9.6, 1), (26.0, 18.0), (21.0, 29.8, 1), (11.0, 25.6), (2.2, 22.6, 1), (6.6, 13.0)]
    m = K.blob(p)
    s.fill(m, R.WASHI, .72 + .16 * K.grad((22, 28), (12, 4)) + (K.streak(66, 12, .9, 4) - .5) * .16)
    for c, r, rm in (((12.4, 3.6), 7.6, '#5a1a18 #b8432a #e08a58'), ((28.6, 10.2), 7.2, '#2c2c5e #5660a4 #98a4d0'), ((20.8, 28.0), 7.4, '#1c3860 #3c78ac #88b8d0'), ((3.8, 22.0), 7.2, '#4c3420 #98703c #cca468')):
        q = K.ramp(rm)
        n = K.noise(4.4, int(c[0] * 3), 2)
        d = np.hypot(XX - c[0], YY - c[1]) / r + (n - .5) * .85
        s.fill(K.both(m, (d < 1).astype(np.float32)), q, np.clip(.97 - (1 - d) * .50, 0, .99), inside=True, alpha=.62)
        s.fill(K.both(m, (d < .62).astype(np.float32)), q, np.clip(.66 - (1 - d) * .45, 0, .99), inside=True, alpha=.88)
    q = K.ramp('#1c4a44 #3a8c78 #8ecab0')
    s.fill(K.Ribbon(K.spiral((16.2, 16.0), .4, 6.0, 40, 1.6), [1.0, 1.9, 2.1, .6], dense=True).mask, q, .50 + .35 * K.grad((20, 20), (11, 11)), inside=True, thr=.42)
    s.dots([(15, 15), (16, 15), (15, 16), (16, 16)], '#17141e')
    s.fill(K.blob([(21.0, 29.8, 1), (15.8, 27.8, 1), (18.6, 24.0), (23.2, 24.4, 1)]), R.WASHI, .36 + .5 * K.grad((22, 29), (18, 24)), line=.6)
    return s.edge()


@item
def ninmusho():
    s = Sprite()
    # 折り畳んだ任務の書状。封じ紐と封蝋
    a = Axis((16, 16), 45)
    body = a.poly((-13.6, -6.2), (13.6, -6.2), (13.6, 6.2), (-13.6, 6.2))
    s.fill(body, R.WASHI, .66 + .2 * K.grad(a.p(0, 6), a.p(0, -6)) + (K.streak(-45, 12, .9, 7) - .5) * .12)
    for v in (-2.2, 2.0):
        s.fill(K.both(body, a.poly((-14, v), (14, v), (14, v + .9), (-14, v + .9))), R.WASHI, .32, inside=True, thr=.42)
    fl = a.poly((13.6, -6.2), (13.6, 6.2), (5.4, 5.0), (3.6, 0), (5.4, -5.0))
    s.contact(fl, -.9, .9, .3)
    s.fill(fl, R.WASHI, .90 - .16 * K.grad(a.p(4), a.p(14)), line=.6)
    # 黒い縁取りの帯に筆の字
    for u in (-10.6, -8.2, -5.8, -3.4):
        s.fill(K.Ribbon([a.p(u, -3.6 + (u % 1.3)), a.p(u + .2, 3.2 - (u % 1.7))], 1.2).mask, R.INK, .30, inside=True, thr=.42)
    cd = a.poly((-.6, -6.6), (1.2, -6.6), (1.2, 6.6), (-.6, 6.6))
    s.fill(cd, R.AI, .6 + .25 * stripes(a.V, 2.0), line=.5)
    c = a.p(3.4)
    s.fill(K.warp(K.disc(c, 3.9), .8, 4, 2), R.SHU, ball(c, 4.4, spec=.35) * .9 + .04, line=.6)
    s.bits(['#.#', '.#.', '#.#'], (int(c[0]) - 1, int(c[1]) - 1), '#651522')
    return s.edge()


@item
def sato_no_chizu():
    s = Sprite()
    # 半ば開いた地図。山と川と朱の印
    m = K.blob([(4.4, 6.6, 1), (15.6, 8.6), (27.8, 5.4, 1), (27.2, 16), (28.0, 25.2, 1), (16.0, 27.2), (4.0, 25.0, 1), (4.8, 16)])
    s.fill(m, R.STRAWP, .66 + .16 * K.grad((28, 28), (4, 6)) + .09 * np.sin(XX * .52 + .8) + (K.noise(7, 4, 2) - .5) * .16)
    riv = K.Ribbon([(24.6, 6.0), (21.4, 11.4), (15.6, 13.4), (14.6, 18.4), (8.4, 20.8), (6.0, 26.6)], [1.4, 1.6, 2.0, 2.0, 2.4, 2.6])
    s.fill(riv.mask, K.ramp('#24386a #3c64a0 #7ca4cc'), .55 + .3 * (riv.v < 0), inside=True, thr=.42)
    for x, y, h in ((8.4, 13.6, 4.2), (12.0, 12.4, 3.2), (6.8, 17.0, 2.8)):
        s.fill(K.poly([(x - h * .75, y + h * .4), (x, y - h), (x + h * .8, y + h * .4)]), R.GREEN, np.where(XX < x, .62, .30), inside=True, line=.35)
    for x, y in ((21.4, 15.4), (24.0, 17.2), (20.4, 18.6)):
        s.fill(K.poly([(x - 1.8, y), (x, y - 1.8), (x + 1.8, y)]), R.DWOOD, .4, inside=True, thr=.42)
        s.fill(K.poly([(x - 1.2, y), (x + 1.2, y), (x + 1.2, y + 1.2), (x - 1.2, y + 1.2)]), R.WASHI, .85, inside=True, thr=.42)
    p = K.curve([(10.4, 23.4), (14.6, 22.4), (18.0, 21.6), (20.6, 20.8)])
    for i in range(0, len(p), 11):
        s.dots([(int(p[i][0]), int(p[i][1]))], '#7a1e1c')
    s.bits(['#.#', '.#.', '#.#'], (21, 21), '#c23a2c')
    # 上下の軸
    for y, k in ((5.6, 0), (26.2, 0)):
        rb = K.Ribbon([(2.6, y), (16.0, y + 1.9), (29.6, y - 1.2)], 3.4)
        s.contact(rb.mask, .2, 1.4, .35)
        s.fill(rb.mask, R.WOOD, cyl(rb.v * 1, .3), line=.6)
    for x, y in ((2.4, 5.6), (29.6, 4.4), (2.4, 26.2), (29.6, 25.0)):
        s.fill(K.disc((x, y), 1.9), R.GOLD, ball((x, y), 2.1, spec=.4), line=.3)
    return s.edge()


def coin(s, c, r, sq=.0, rot=0, rmp=None, ry=None):
    rmp = R.COPPER if rmp is None else rmp
    ry = ry or r
    m = K.oval(c, r, ry, rot)
    s.fill(m, rmp, ball(c, r * 1.3, ry * 1.3, spec=.2) * .8 + .08, line=.7)
    s.fill(K.cut(m, K.oval(c, r - 1.1, ry - 1.1 * ry / r, rot)), rmp, .82 - .5 * K.grad((c[0] - r * .7, c[1] - ry * .7), (c[0] + r * .7, c[1] + ry * .7)), inside=True, thr=.42)
    return m


@item
def mon():
    s = Sprite()
    c = (16, 16)
    r = 12.6
    m = K.disc(c, r)
    s.fill(K.disc((17.2, 17.4), r), R.COPPER, .14)
    s.fill(m, R.COPPER, ball(c, 17, spec=.0) * .62 + .10 + (K.noise(4, 8, 2) - .5) * .16)
    ang = (XX - c[0]) * -.6 + (YY - c[1]) * -.75
    rim = K.cut(m, K.disc(c, r - 2.1))
    s.fill(rim, R.COPPER, .62 + ang / r * .36, inside=True)
    s.fill(K.cut(K.disc(c, r - 2.1), K.disc(c, r - 2.9)), R.COPPER, .16, inside=True, thr=.4)
    # 四方の字(自作の紋): 上=忍び 下=界 左右=筋
    s.bits(['.#.#.', '#####', '..#..', '.###.'], (14, 5), '#f8cc94')
    s.bits(['#####', '..#..', '#.#.#', '.###.'], (14, 22), '#f8cc94')
    s.bits(['.#.', '###', '.#.', '###', '#.#'], (6, 13), '#f8cc94')
    s.bits(['###', '.#.', '###', '.#.', '#.#'], (23, 13), '#f8cc94')
    q = K.poly([(12.0, 12.0), (20.0, 12.0), (20.0, 20.0), (12.0, 20.0)])
    s.fill(q, R.COPPER, .86 - .6 * K.grad((12, 12), (20, 20)), inside=True, line=.6)
    h = K.poly([(13.1, 13.1), (18.9, 13.1), (18.9, 18.9), (13.1, 18.9)])
    s.a = np.where(K.down(h) > .5, 0, s.a)
    # 緑青
    s.tint(K.disc((23.6, 22.4), 3.4) * (s.hi > .5), '#5a9a84', .5)
    s.tint(K.disc((8.4, 9.6), 2.2) * (s.hi > .5), '#5a9a84', .35)
    return s.edge()


@item
def zenisashi():
    s = Sprite()
    # 麻紐に通した銭。一枚ずつ重なり、手前の一枚は四角い穴が見える
    s.fill(K.Ribbon([(9.0, 24.4), (5.0, 27.4), (3.4, 30.0)], 1.8).mask, R.HEMP, .62 + .2 * stripes(XX + YY, 2), thr=.42)
    s.fill(K.Ribbon([(9.0, 24.4), (8.6, 28.0), (10.8, 30.4)], 1.6).mask, R.HEMP, .5 + .2 * stripes(XX + YY, 2), thr=.42, line=.4)
    a = Axis((9.4, 22.6), 45)
    s.fill(K.Ribbon([a.p(16), a.p(21.6, -.6), (28.4, 3.4), (30.0, 6.6), (27.0, 8.2)], 1.8).mask, R.HEMP, .70 + .2 * stripes(XX - YY, 2), thr=.42)
    us = [18.0, 14.6, 11.2, 7.8, 4.4, .8]
    for i, u in enumerate(us):
        c = a.p(u, math.sin(i * 2.3) * .6)
        r, w = 7.6, 5.0
        s.contact(K.oval(c, r, w, 45), -.8, 1.0, .35)
        s.fill(K.oval((c[0] + 1.1, c[1] - 1.1), r, w, 45), R.COPPER, .20 + .2 * K.grad(a.p(u, 7), a.p(u, -7)), line=.6)
        coin(s, c, r, rot=45, ry=w)
        if i in (1, 4):
            s.tint(K.oval(a.p(u, 5.0), 2.4, 2.0, 45) * (s.hi > .5), '#5a9a84', .55)
    c = a.p(us[-1], math.sin(5 * 2.3) * .6)
    A2 = Axis(c, 45)
    s.fill(A2.poly((-1.7, 0), (0, -2.6), (1.7, 0), (0, 2.6)), R.COPPER, .06, inside=True, thr=.45)
    s.fill(K.Ribbon([c, (c[0] - 2.2, c[1] + 2.2), (5.4, 27.0)], 1.5).mask, R.HEMP, .8, line=.4, thr=.42)
    return s.edge()


# ---- 忍術の巻物 ----------------------------------------------------------
RANK = {  # 紙(巻き), 表装の布, 軸, 紐
    'e': dict(paper=R.STRAWP, cap=R.BAMBOO, cord=R.HEMP),
    'd': dict(paper=R.WASHI, cap=R.WOOD, cord=R.AI),
    'c': dict(paper=K.ramp('#141c34 #22325c #37508a #5a7cb0 #8cacd0 #c4dcec'), cap=R.LACQ, cord=R.SHU),
    'b': dict(paper=K.ramp('#2e0e1c #5a1626 #8a2430 #b4403c #d87858 #f6b48c'), cap=R.GOLD, cord=R.BANDAGE),
    'a': dict(paper=K.ramp('#1c1030 #342050 #543474 #7c549c #aa84c0 #dcc0e2'), cap=R.GOLD, cord=R.GOLD),
    's': dict(paper=R.LACQ, cap=R.GOLD, cord=R.SHU),
}


def makimono(rank, school):
    from crest import COLORS, CREST
    s = Sprite()
    k = RANK[rank]
    dk, mn, br = COLORS[school]
    h = lambda c: f'#{c:06x}'
    sc = np.stack([K.hexrgb(dk) * .55, K.hexrgb(dk), K.mix(dk, mn, .55), K.hexrgb(mn) * .92, K.mix(mn, br, .45), K.hexrgb(br)])
    fancy = 'edcbas'.index(rank)
    a = Axis((7.0, 25.0), 45)
    L, w = 25.4, 11.6
    # 軸先
    kw = (4.2, 5.0, 5.6, 6.0, 6.4, 7.0)[fancy]
    for sg, u in ((-1, 0), (1, L)):
        u1 = u + sg * (3.0 + fancy * .16)
        s.fill(a.rib(min(u, u1), max(u, u1), kw).mask, k['cap'], cyl(a.V / (kw / 2), .5))
        if fancy >= 3:
            s.fill(a.rib(min(u1, u1 - sg * 1.2), max(u1, u1 - sg * 1.2), kw + 1.4).mask, k['cap'], cyl(a.V / (kw / 2 + .7), .5), line=.4)
    r = a.rib(0, L, w)
    t = cyl(r.v, .24 if fancy in (2, 3, 4) else .55 if rank == 's' else .10) * .84 + .10
    if fancy < 2:
        t = t + (K.streak(-45, 9, .9, 6) - .5) * (.30 if rank == 'e' else .12)
    s.fill(r.mask, k['paper'], t, line=.6, clean=rank != 'e')
    if rank == 'c':       # 青海波ふうの地紋
        s.fill(K.both(r.mask, ((np.sin(a.U * 2.1) * np.cos(a.V * 2.0)) > .55).astype(np.float32)), k['paper'], t + .16, inside=True, thr=.5)
    if rank == 'b':       # 菱
        s.fill(K.both(r.mask, (((np.abs((a.U % 4.2) - 2.1) + np.abs(((a.V + 1) % 4.2) - 2.1)) % 2.1) < .5).astype(np.float32)), R.GOLD, t, inside=True, thr=.45, alpha=.75)
    if rank == 'a':       # 金の雲
        s.fill(K.both(r.mask, (np.abs(np.sin(a.U * .75 + np.sin(a.V * 1.1) * 1.3)) < .20).astype(np.float32)), R.GOLD, t + .1, inside=True, thr=.45, alpha=.85)
    if rank == 's':       # 金の蒔絵
        s.fill(K.both(r.mask, (np.abs(a.V - 2.6 * np.sin(a.U * .55 + 1.0)) < .55).astype(np.float32)), R.GOLD, cyl(r.v, .2), inside=True, thr=.42)
    # 紙端の見える側
    e = K.both(r.mask, a.poly((-1, 2.9), (L + 1, 2.9), (L + 1, 3.7), (-1, 3.7)))
    s.fill(e, k['paper'], .10, inside=True, thr=.45)
    # 両端の表装(系統の色)
    bw = 2.6 + fancy * .22
    for u in (0, L - bw):
        b = K.both(r.mask, a.poly((u, -8), (u + bw, -8), (u + bw, 8), (u, 8)))
        s.fill(b, sc, cyl(r.v, .25) * .88 + .06, inside=True, line=.35)
        if fancy >= 2:
            g = u + (bw if u == 0 else 0) - .4
            s.fill(K.both(r.mask, a.poly((g, -8), (g + .9, -8), (g + .9, 8), (g, 8))), R.GOLD, cyl(r.v, .4), inside=True, thr=.42)
    # 紐
    mid = L / 2
    c = a.p(mid, -.3)
    cw = 1.9 if fancy < 4 else 3.4
    cb = K.both(K.grow(r.mask, .5), a.poly((mid - cw / 2, -8), (mid + cw / 2, -8), (mid + cw / 2, 8), (mid - cw / 2, 8)))
    s.contact(cb, .7, .7, .3)
    s.fill(cb, k['cord'], cyl(r.v, .2) - .18 * stripes(a.V + a.U * .3, 1.6, .4) + .06, line=.45)
    if fancy >= 1:        # 結び余りと房
        for q in ([a.p(mid, 3.4), a.p(mid - 3.2, 6.6), a.p(mid - 2.0, 10.6)], [a.p(mid, 3.4), a.p(mid + 2.4, 7.2), a.p(mid + .4, 11.4)]):
            rb = K.Ribbon(q, [1.5, 1.5, 1.4 if fancy < 3 else 2.8])
            s.fill(rb.mask, k['cord'], .64 + .18 * stripes(rb.s, 1.8) - .10 * rb.v, line=.45, thr=.42)
    # 紋の封
    R0 = 6.5
    s.contact(K.disc(c, R0), .8, 1.0, .4)
    rim = {'e': R.HEMP, 'd': R.WOOD, 'c': R.STEEL, 'b': R.GOLD, 'a': R.GOLD, 's': R.GOLD}[rank]
    s.fill(K.disc(c, R0), rim, ball(c, R0 * 1.5, spec=.1) * .95 + .05, line=.7)
    s.fill(K.disc(c, R0 - .95), sc if rank != 's' else K.ramp('#0c0a12 #17141e #24212c #363240'), (.26 if rank != 's' else .55) + .26 * K.grad((c[0] + 5, c[1] + 5), (c[0] - 5, c[1] - 5)), inside=True)
    x, y = int(round(c[0] - 4.5)), int(round(c[1] - 4.5))
    s.bits(CREST[school], (x + 1, y + 1), h(dk), .55)
    s.bits(CREST[school], (x, y), h(br))
    s.edge()
    if rank == 's':       # 封が光り、気が漏れる
        g = np.asarray(s.a > .5)
        for (dx, dy, kk) in ((-10, -4, 0), (-8, -8, 1), (9, 7, 1), (11, 2, 0), (-4, -11, 0), (5, 11, 0)):
            X, Y = int(c[0] + dx), int(c[1] + dy)
            if not g[Y, X]:
                s.dots([(X, Y)], h(br if kk else mn))
                if kk:
                    s.dots([(X + 1, Y), (X - 1, Y), (X, Y + 1), (X, Y - 1)], h(mn), .75)
    return s


def makimono_all():
    from crest import RANKS, SCHOOLS
    return {f'makimono/{r}_{c}': (lambda r=r, c=c: makimono(r, c)) for c in SCHOOLS for r in RANKS}


ITEMS.update(makimono_all())
