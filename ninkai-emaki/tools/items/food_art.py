"""食べ物と薬の絵。"""
import math

import numpy as np
from sprite import K, N, R, S, W, XX, YY, Axis, Sprite, ball, cyl, stripes
from tools_art import glyph

ITEMS = {}


def item(fn):
    ITEMS[fn.__name__] = fn
    return fn


def puff(s, pts, col='#f2ecdc', k=.62):
    """湯気。1画素ずつの細い揺れ。"""
    s.dots(pts, col, k)


@item
def onigiri():
    s = Sprite()
    # 竹皮の上の握り飯
    p = [(1.6, 25.6, 1), (13, 22.0), (30.4, 23.6, 1), (28.4, 28.0), (17.6, 30.4), (5.2, 29.2)]
    s.fill(K.blob(p), R.BAMBOO, .40 + .24 * K.grad((28, 30), (4, 23)) + (K.streak(4, 14, .9, 3) - .5) * .26)
    side = K.blob([(16.6, 3.2), (21.6, 6.0), (29.4, 20.8), (28.6, 26.2), (22.0, 27.8), (12.0, 27.6), (17.0, 14.0)])
    s.fill(side, R.RICE, .34)
    m = K.blob([(13.8, 3.0), (17.8, 4.6), (22.0, 12.6), (26.0, 21.6), (24.4, 26.4), (14.4, 27.8), (4.8, 26.6), (3.0, 22.4), (6.4, 14.4), (10.2, 5.4)])
    d = np.minimum(K.dist_in(m) / 4.4, 1)
    t = K.inflate(m, 5.0, .5) * .62 + .30
    g = K.noise(1.9, 12, 1)
    t = t - (g > .66) * .13 + (g < .30) * .07
    s.fill(m, R.RICE, t, line=.0, clean=False)
    # 海苔
    n = K.both(K.blob([(8.6, 18.0, 1), (19.8, 17.2, 1), (21.4, 28.6, 1), (8.4, 29.0, 1)]), np.maximum(m, side))
    s.fill(n, R.NORI, .42 + .30 * K.grad((20, 28), (9, 18)) + (K.streak(88, 5, 1.2, 8) - .5) * .30, inside=True, line=.5)
    s.fill(K.both(np.maximum(m, side), K.poly([(19.8, 17.2), (24.0, 15.2), (26.8, 26.6), (21.4, 28.6)])), R.NORI, .16, inside=True)
    # 梅
    s.fill(K.disc((14.0, 12.2), 2.5), R.SHU, ball((14, 12.2), 2.6, spec=.5), inside=True)
    return s.edge()


@item
def dango():
    s = Sprite()
    a = Axis((3.4, 28.6), 45)
    s.fill(a.rib(0, 35.6, 1.7).mask, R.BAMBOO, cyl(a.V / .9, .2), thr=.42)
    cols = (K.ramp('#1c3a22 #355c2a #5c8838 #8cb454 #bcd884 #e8f4c0'), R.RICE, R.MOCHI_P)
    for i, u in enumerate((12.4, 20.0, 27.6)):
        c = a.p(u)
        m = K.oval(c, 5.1, 4.7, -45)
        s.contact(m, .5, .9, .3)
        s.fill(m, cols[i], ball(c, 5.4, 5.2, spec=.55) * .92 + .06, line=.6)
        # 炭火の焼き目
        s.fill(K.both(m, K.Ribbon([(c[0] - 3.2, c[1] + 2.9), (c[0] + 1.0, c[1] + 3.2), (c[0] + 3.4, c[1] + 1.4)], [.4, 1.3, .4]).mask), cols[i], .10, inside=True, alpha=.5, thr=.42)
    return s.edge()


def bowl(s, c, rx, ry, h, rmp, foot=.42, spec=.4):
    """正面からやや見下ろした碗。口の楕円は後で描く。"""
    x, y = c
    m = K.blob([(x - rx, y, 1), (x + rx, y, 1), (x + rx * .86, y + h * .52), (x + rx * foot * 1.15, y + h * .96, 1), (x + rx * foot * 1.1, y + h * 1.14, 1),
                (x - rx * foot * 1.1, y + h * 1.14, 1), (x - rx * foot * 1.15, y + h * .96, 1), (x - rx * .86, y + h * .52)])
    s.fill(m, rmp, cyl((XX - x) / rx, spec) * .94 - .10 * K.grad((x, y), (x, y + h * 1.2)), line=.8)
    s.fill(K.oval(c, rx + .3, ry + .3), rmp, .74 + .20 * K.grad((x + rx, y), (x - rx, y)), line=.0)
    s.fill(K.oval((x, y + .2), rx - .9, ry - .7), rmp, .20, inside=True)
    return m


@item
def soba():
    s = Sprite()
    c = (15.6, 16.2)
    m = bowl(s, c, 13.0, 5.2, 11.6, R.LACQ, .46)
    # 外の朱の帯と波
    b = K.both(m, (np.abs(YY - 23.0 + .012 * (XX - 15.6) ** 2) < 1.0).astype(np.float32))
    s.fill(b, R.SHU, cyl((XX - 15.6) / 13, .3), inside=True)
    s.fill(K.oval((c[0], c[1] + .1), 11.6, 4.2), K.ramp('#2a1218 #4c241c #743c20 #a05c2c'), .42 + .3 * K.grad((26, 19), (6, 13)), inside=True)
    # 蕎麦の束
    ns = K.ramp('#4c3630 #76584a #a08468 #c8ae88 #e6d4ac')
    for i in range(6):
        y = 13.6 + i * .95
        w = 9.6 - abs(i - 2.4) * .9
        rb = K.Ribbon(K.wiggle((c[0] - w, y + 1.4), (c[0] + w * .45, y + .2), .9, 1.4, i * 1.3), 1.25)
        s.fill(rb.mask, ns, cyl(rb.v, .1) * .8 + .16, inside=True, thr=.42, line=.35)
    # 葱・蒲鉾・海苔
    s.fill(K.poly([(19.6, 13.6), (22.4, 5.4), (27.4, 8.4), (24.6, 16.6)]), R.NORI, .36 + .3 * K.grad((27, 16), (20, 6)), line=.6)
    k = K.blob([(8.4, 16.6, 1), (8.0, 12.8), (11.4, 10.6), (14.8, 12.8), (14.8, 16.8, 1)])
    s.fill(k, R.MOCHI_P, .62, line=.6)
    s.fill(K.blob([(9.6, 16.2, 1), (9.4, 13.4), (11.5, 12.0), (13.6, 13.6), (13.6, 16.6, 1)]), R.RICE, .86, inside=True)
    s.fill(K.Ribbon([(10.4, 15.2), (11.6, 14.0), (12.6, 15.2)], .8).mask, R.MOCHI_P, .5, inside=True, thr=.4)
    s.dots([(17, 17), (18, 18), (20, 17), (16, 18)], '#8cb454')
    s.dots([(17, 18), (19, 17)], '#e8f4c0')
    # 箸
    for o in (0, 2.0):
        rb = K.Ribbon([(14.6 + o, 12.4), (27.8 + o * .5, 1.6 + o)], [1.0, 1.5])
        s.fill(rb.mask, R.SHU, cyl(rb.v, .4), thr=.38, line=.3)
    s.edge()
    puff(s, [(5, 9), (5, 8), (6, 7), (6, 6), (5, 5), (4, 4), (11, 7), (12, 6), (12, 5), (11, 4), (11, 3), (12, 2)])
    return s


@item
def manjuu():
    s = Sprite()
    c = (16.8, 14.0)
    back = K.blob([(9.4, 16.6), (10.4, 9.0), (17.4, 4.6), (25.6, 7.6), (28.2, 14.8), (25.8, 20.0), (15.8, 21.0)])
    s.fill(back, R.MANJU, ball((18.6, 13.6), 10.4, 9.4, spec=.25))
    # 手前は半分に割れて餡が見える
    m = K.blob([(2.6, 23.0), (4.2, 16.4), (11.2, 12.8), (18.6, 15.0), (21.8, 21.6), (19.4, 27.4), (11.8, 29.2), (4.6, 27.6)])
    s.contact(m, 1, .4, .35)
    s.fill(m, R.MANJU, ball((12, 21), 10.2, 9.0, spec=.35), line=.8)
    cutm = K.blob([(9.6, 28.6, 1), (8.6, 21.8), (13.0, 16.6), (18.8, 15.4, 1), (21.6, 21.6), (19.4, 27.2)])
    s.fill(cutm, R.MANJU, .92, inside=True)
    an = K.blob([(11.2, 26.8), (10.6, 22.4), (14.2, 18.6), (18.6, 18.0), (19.8, 21.8), (17.8, 26.0)])
    s.fill(an, R.ANKO, .52 + (K.noise(2.4, 6, 1) - .5) * .9, inside=True, clean=False)
    # 焼き印
    s.bits(['.###.', '#...#', '#.#.#', '#...#', '.###.'], (18, 7), '#6a3820', .85)
    return s.edge()


@item
def senbei():
    s = Sprite()
    c = (15.4, 15.8)
    m = K.warp(K.disc(c, 12.4), .7, 6, 3)
    t = ball(c, 15, spec=.12) * .72 + .16 + (K.noise(4.6, 9, 2) - .5) * .42
    s.fill(m, R.BROWN, t)
    s.fill(K.cut(m, K.grow(m, -1.5)), R.BROWN, ball(c, 15, spec=0) * .5 + .12, inside=True, thr=.42)
    # 気泡のふくらみ
    for x, y, r in ((9.6, 9.4, 2.1), (19.8, 8.2, 1.6), (9.0, 20.0, 1.7), (18.6, 23.6, 1.8)):
        s.fill(K.disc((x, y), r), R.BROWN, ball((x, y), r, spec=.5) * .5 + .44, inside=True)
    # 斜めに巻いた海苔
    a = Axis(c, 45)
    n = K.both(K.grow(m, .3), a.poly((-3.9, -20), (4.2, -20), (4.2, 20), (-3.9, 20)))
    s.contact(n, .8, .6, .35)
    s.fill(n, R.NORI, .40 + .34 * K.grad((22, 22), (8, 8)) + (K.streak(-45, 5, 1.1, 8) - .5) * .28, line=.4)
    s.edge()
    s.dots([(6, 13), (8, 17), (23, 13), (24, 18), (21, 22), (12, 26)], '#fff2d0')
    return s


@item
def oden():
    s = Sprite()
    a = Axis((3.6, 28.4), 45)
    s.fill(a.rib(0, 36.0, 1.8).mask, R.BAMBOO, cyl(a.V / .9, .2), thr=.42)
    # 竹輪 / 玉子 / 三角のこんにゃく(下から)
    r = a.rib(7.0, 14.6, 7.4)
    s.fill(r.mask, R.MANJU, cyl(r.v, .2) * .85 + .14 - stripes(a.U + 1.2, 2.6, .46) * .30, line=.0)
    s.fill(K.oval(a.p(7.0), 3.6, 1.5, 45), R.MANJU, .60)
    c = a.p(20.2)
    m = K.oval(c, 5.9, 5.0, 45)
    s.contact(m, .4, .8, .35)
    s.fill(m, K.ramp('#5a3626 #966038 #d0a064 #f0d49c #fcf0cc #fffcee'), ball(c, 6.0, spec=.55), line=.8)
    d = a.poly((26.2, -7.4), (36.0, 0), (26.2, 7.4))
    kn = K.ramp('#1c1826 #35303e #524c56 #787076 #a49c98 #d0c8be')
    s.contact(d, -.6, .6, .3)
    s.fill(d, kn, .40 + .42 * K.grad(a.p(27, 7), a.p(31, -5)), line=.8)
    s.fill(a.poly((26.2, -7.4), (27.2, -6.6), (27.2, 6.6), (26.2, 7.4)), kn, .86, inside=True, thr=.4)
    for q in ((28.6, -3.0), (30.6, 1.0), (28.6, 3.4), (32.6, -.6)):
        x, y = a.p(*q)
        s.dots([(int(x), int(y))], '#35303e')
    return s.edge()


@item
def sakuramochi():
    s = Sprite()
    c = (15.6, 15.0)
    m = K.blob([(3.4, 17.6), (5.4, 9.2), (14.2, 5.2), (24.0, 7.0), (28.8, 14.6), (27.0, 21.6), (16.0, 24.4), (6.2, 22.8)])
    g = K.noise(1.8, 5, 1)
    s.fill(m, R.MOCHI_P, ball(c, 13.4, 10.6, spec=.25) * .82 + .14 - (g > .66) * .12 + (g < .3) * .08, clean=False)
    # 塩漬けの桜の葉でくるむ
    l = K.blob([(1.8, 20.0, 1), (6.6, 16.4), (13.0, 17.0), (19.6, 13.0), (26.4, 14.0), (30.4, 18.6, 1), (26.8, 25.4), (17.2, 29.2), (7.2, 27.4)])
    s.contact(l, 0, -1.2, .35)
    s.fill(l, R.LEAF, .46 + .36 * K.grad((22, 30), (12, 14)), line=.6)
    s.fill(K.Ribbon([(2.6, 20.4), (12.4, 21.6), (22.0, 19.4), (29.6, 18.6)], [1.3, 1.1, .9, .5]).mask, R.LEAF, .92, inside=True, thr=.4)
    for a, b in (((8, 21.2), (10.4, 27.4)), ((13.4, 21.6), (17.4, 27.6)), ((19.2, 20.2), (24.0, 24.6)), ((10.8, 21.4), (14.0, 17.6)), ((17.6, 20.6), (20.8, 15.0)), ((23.6, 19.2), (26.0, 15.4))):
        s.fill(K.Ribbon([a, b], .8).mask, R.LEAF, .26, inside=True, thr=.42)
    # 添えた桜
    f = np.array([22.6, 7.2])
    for i in range(5):
        q = math.radians(-90 + i * 72)
        dd = np.array([math.cos(q), math.sin(q)])
        s.fill(K.disc(tuple(f + dd * 2.7), 2.0), K.ramp('#c0587c #e48aa4 #fcc8d4 #fff0f2'), .55 + .3 * (dd @ np.array([-.6, -.8])) + .2, line=.4)
    s.fill(K.disc(tuple(f), 1.2), R.GOLD, .8)
    return s.edge()


@item
def matcha():
    s = Sprite()
    c = (15.6, 14.8)
    m = bowl(s, c, 12.6, 5.0, 13.0, R.TEABOWL, .50, .3)
    # 黒楽の碗に流れる釉
    g = K.both(m, K.blob([(2, 12, 1), (30, 12, 1), (29, 19), (25.6, 23.6), (22.6, 19.4), (18.4, 25.0), (14.4, 20.0), (10.6, 23.0), (6.0, 19.0), (3, 20)]))
    s.fill(g, K.ramp('#2a3a3a #4c6458 #7a9478 #aebf98 #dfe4c0'), cyl((XX - 15.6) / 12.6, .45) * .9, inside=True)
    s.fill(K.oval(c, 12.9, 5.3), K.ramp('#2a3a3a #4c6458 #7a9478 #aebf98 #dfe4c0'), .70 + .25 * K.grad((28, 15), (4, 15)), inside=True)
    s.fill(K.oval((c[0], c[1] + .2), 11.6, 4.2), R.TEABOWL, .16, inside=True)
    s.fill(K.oval((c[0], c[1] + .8), 10.8, 3.5), R.MATCHA, .48 + .30 * K.grad((25, 18), (6, 12)), inside=True)
    # 泡の渦
    for r, k in ((8.4, .88), (5.0, .94)):
        s.fill(K.Ribbon(K.arc((c[0], c[1] + .8), r, 150, 400, 60, ry=r * .31), [.4, 1.2, .3], dense=True).mask, R.MATCHA, k, inside=True, thr=.40)
    s.edge()
    puff(s, [(12, 8), (12, 7), (13, 6), (13, 5), (12, 4), (11, 3), (11, 2), (19, 7), (20, 6), (20, 5), (19, 4), (19, 3), (20, 2)])
    return s


@item
def amazake():
    s = Sprite()
    # 徳利と盃
    m = K.blob([(9.6, 3.4, 1), (16.4, 3.4, 1), (15.4, 8.8), (20.4, 14.8), (21.0, 23.6), (18.4, 28.6, 1), (7.2, 28.6, 1), (4.8, 23.6), (5.4, 14.8), (10.6, 8.8)])
    s.fill(m, R.BLUEW, cyl((XX - 13) / 8.4, .35) * .94 + .06)
    s.fill(K.oval((13, 3.4), 3.6, 1.5), R.BLUEW, .95, line=.0)
    s.fill(K.oval((13, 3.6), 2.5, .8), R.BLUEW, .10, inside=True, thr=.4)
    s.fill(K.both(m, (np.abs(YY - 9.4) < .7).astype(np.float32)), R.SHU, cyl((XX - 13) / 4.2, .2), inside=True)
    # 染付の梅
    for i in range(5):
        q = math.radians(-90 + i * 72)
        s.fill(K.disc((12.2 + math.cos(q) * 2.7, 18.4 + math.sin(q) * 2.7), 1.55), R.BLUEW, .30, inside=True)
    s.dots([(12, 18)], '#fafcfa')
    s.fill(K.both(m, (np.abs(YY - 25.6) < .55).astype(np.float32)), R.BLUEW, .28, inside=True, thr=.4)
    # 朱塗りの盃に白い甘酒
    c = (22.0, 23.0)
    b = K.blob([(14.4, 22.8, 1), (29.8, 22.8, 1), (27.0, 26.8), (24.2, 28.4, 1), (24.4, 30.0, 1), (19.6, 30.0, 1), (19.8, 28.4, 1), (17.0, 26.8)])
    s.contact(b, -.6, .3, .35)
    s.fill(b, R.SHU, cyl((XX - 22) / 7.7, .4), line=.7)
    s.fill(K.oval(c, 7.7, 2.7), R.SHU, .84)
    s.fill(K.oval((c[0], c[1] + .2), 6.4, 1.9), R.SAKE, .66 + .3 * K.grad((28, 24), (16, 22)), inside=True)
    s.dots([(20, 23), (24, 23), (22, 24)], '#ffffff')
    s.edge()
    return s


# ---- 薬 -------------------------------------------------------------
@item
def hyourougan():
    s = Sprite()
    # 竹皮の包みにのせた丸薬
    p = [(2.0, 21.6, 1), (10.6, 17.6), (30.0, 16.0, 1), (29.0, 23.8), (20.0, 29.6, 1), (6.4, 28.8)]
    lf = K.blob(p)
    s.fill(lf, R.BAMBOO, .46 + .28 * K.grad((26, 30), (8, 17)) + (K.streak(-8, 14, .9, 3) - .5) * .28)
    s.fill(K.Ribbon([(2.4, 22.4), (12.0, 27.4), (20.0, 29.0)], .9).mask, R.BAMBOO, .92, inside=True, thr=.4)
    rm = K.ramp('#1c1210 #3a2418 #5e3e20 #86602c #b48c48 #e2c480')
    for x, y, r in ((20.6, 13.0, 5.4), (10.4, 15.6, 5.6), (18.6, 21.4, 5.9)):
        c = (x, y)
        m = K.disc(c, r)
        s.contact(m, .7, 1.3, .4)
        s.fill(m, rm, ball(c, r, spec=.40) * .92 + (K.noise(1.7, int(x), 1) - .5) * .20, line=.7, clean=False)
    s.edge()
    s.dots([(8, 14), (17, 19), (19, 11)], '#f4e0a4')
    return s


@item
def nurigusuri():
    s = Sprite()
    # 蛤の貝殻に詰めた膏薬
    sh = K.ramp('#4a3440 #7c5c58 #b08c74 #dcc09c #f4e4c6 #fffaea')

    def shell(c, r, rot, flip=1):
        m = K.blob([tuple(np.array(c) + np.array([math.cos(q + rot), math.sin(q + rot) * .86]) * r * k) for q, k in
                    ((-math.pi / 2, 1.0), (-2.2, .98), (-2.8, .96), (2.9, .90), (2.3, .74), (math.pi / 2, .70), (.85, .74), (.25, .90), (-.35, .96), (-.95, .98))])
        return m
    b = shell((20.4, 10.8), 10.0, .55)
    d = np.hypot(XX - 16.4, YY - 16.6)
    s.fill(b, sh, ball((19, 9), 11, spec=.2) * .8 + .10 + np.sin(d * 2.4) * .11, clean=False)
    m = shell((13.2, 20.0), 11.2, -.12)
    s.contact(m, .4, -.8, .4)
    s.fill(m, sh, .40 + .50 * K.grad((22, 28), (4, 14)), line=.8)
    inn = K.grow(m, -1.7)
    s.fill(inn, K.ramp('#8a6a88 #c4a4b4 #ecd8d8 #fff8f0'), .5 + .3 * K.grad((22, 28), (4, 14)), inside=True)
    pst = K.blob([(4.8, 19.4), (8.0, 14.4), (13.0, 14.8), (17.4, 12.8), (21.4, 17.4), (20.4, 22.8), (14.4, 25.4), (7.6, 24.2)])
    s.fill(pst, R.GREEN, K.inflate(pst, 4.6, .6) * .86 + .10, inside=True, line=.4)
    s.fill(K.Ribbon([(8.4, 20.6), (11.2, 17.2), (15.4, 17.6), (17.0, 20.2), (13.6, 21.8)], [.6, 1.3, 1.1, .6]).mask, R.GREEN, .98, inside=True, thr=.40)
    return s.edge()


@item
def kitsukegusuri():
    s = Sprite()
    # 印籠。黒漆に金の蒔絵、朱の組紐と根付
    s.fill(K.Ribbon([(13.4, 6.8), (14.2, 3.0), (20.0, 2.2), (25.4, 5.6), (27.0, 11.0)], 1.5).mask, R.SHU, .6 + .2 * stripes(XX + YY, 2), line=.0)
    s.fill(K.Ribbon([(19.4, 6.8), (21.6, 4.8), (24.4, 7.0), (26.4, 11.0)], 1.4).mask, R.SHU, .45 + .2 * stripes(XX + YY, 2), line=.4)
    s.fill(K.disc((27.2, 13.0), 2.7), K.ramp('#6a4a48 #a8806c #dcbe98 #f8ecd0'), ball((27.2, 13), 2.9, spec=.4), line=.5)
    s.fill(K.disc((22.8, 5.2), 1.5), R.GOLD, .8, line=.4)
    m = K.blob([(7.6, 7.6, 1), (16.0, 6.0), (24.0, 7.6, 1), (25.4, 17.0), (24.0, 27.8, 1), (15.8, 30.0), (7.4, 27.8, 1), (6.0, 17.0)])
    t = cyl((XX - 15.7) / 10, .42) * .84 + .02
    s.fill(m, R.LACQ, t, line=.7)
    for y in (12.6, 18.2, 23.6):
        yy = YY - y + .012 * (XX - 15.7) ** 2 * -1
        s.fill(K.both(m, (np.abs(yy) < .5).astype(np.float32)), R.LACQ, .02, inside=True, thr=.4)
        s.fill(K.both(m, (np.abs(yy - .95) < .45).astype(np.float32)), R.LACQ, t * .6 + .34, inside=True, thr=.4)
    # 蒔絵: 月と薄
    s.fill(K.disc((12.4, 13.6), 3.5), R.GOLD, ball((12.4, 13.6), 4.4, spec=.3) * .9 + .08, inside=True)
    for a, b, c in (((19.6, 28.0), (18.8, 21.0), (15.4, 16.6)), ((20.4, 28.0), (21.2, 21.6), (20.6, 15.8)), ((18.6, 28.2), (15.6, 23.4), (11.0, 21.0))):
        s.fill(K.Ribbon([a, b, c], [.9, .9, 1.6]).mask, R.GOLD, .62 + .3 * K.grad(a, c), inside=True, thr=.40)
    return s.edge()


@item
def houtai():
    s = Sprite()
    # 巻き包帯。手前の口に巻きの渦が見え、端が前へほどける
    c = (12.4, 16.6)
    L = (12.0, -6.6)
    d = np.array(L) / np.hypot(*L)
    n = np.array([-d[1], d[0]])
    rx, ry = 5.0, 9.0
    rot = math.degrees(math.atan2(d[1], d[0]))
    tail = K.blob([(9.0, 24.0, 1), (13.4, 25.8), (20.2, 24.6), (29.4, 25.8, 1), (28.0, 30.4, 1), (18.0, 29.8), (8.6, 30.0), (4.6, 27.0), (5.2, 23.4, 1)])
    s.fill(tail, R.BANDAGE, .50 + .34 * K.grad((26, 31), (8, 23)) + (stripes(XX, 1.9) - .5) * .10)
    e0, e1 = K.oval(c, rx, ry, rot), K.oval((c[0] + L[0], c[1] + L[1]), rx, ry, rot)
    P = lambda k, q: (c[0] + L[0] * k + n[0] * q * ry, c[1] + L[1] * k + n[1] * q * ry)
    body = np.maximum.reduce([e0, e1, K.poly([P(0, -1), P(1, -1), P(1, 1), P(0, 1)])])
    v = ((XX - c[0]) * n[0] + (YY - c[1]) * n[1]) / ry
    u = (XX - c[0]) * d[0] + (YY - c[1]) * d[1]
    sd = np.sign(n[1])
    s.fill(body, R.BANDAGE, cyl(v * sd, .10) * .74 + .18 + (stripes(u, 1.6) - .5) * .10, line=.7, clean=False)
    # 織りの端が重なる線
    s.fill(K.both(body, (np.abs(v * sd - .18) < .07).astype(np.float32)), R.BANDAGE, .34, inside=True, thr=.4)
    s.fill(e0, R.BANDAGE, .90, line=.5)
    q = np.hypot(((XX - c[0]) * d[0] + (YY - c[1]) * d[1]) / rx, ((XX - c[0]) * n[0] + (YY - c[1]) * n[1]) / ry)
    s.fill(K.both(e0, (q < .97).astype(np.float32)), R.BANDAGE, np.where((q * 4.0) % 1 < .42, .38, .84), inside=True, clean=False)
    s.fill(K.oval(c, 1.0, 1.9, rot), R.BANDAGE, .06, inside=True)
    # 朱の紐
    s.fill(K.both(body, (np.abs(u - 8.6 - .06 * (v * 4) ** 2) < .85).astype(np.float32)), R.SHU, cyl(v * sd, .2), inside=True)
    return s.edge()
