"""素材の絵。"""
import math

import numpy as np
from sprite import K, N, R, S, W, XX, YY, Axis, Sprite, ball, cyl, stripes
from tools_art import glyph

ITEMS = {}


def item(fn):
    ITEMS[fn.__name__] = fn
    return fn


def heap(s, c, w, h, rmp, seed, grains=70, spark=None):
    """粉の山。粒の列が斜面に沿って流れる。"""
    x0, y0 = c
    m = K.blob([(x0 - w, y0, 1), (x0 - w * .62, y0 - h * .42), (x0 - w * .20, y0 - h * .92), (x0 + w * .10, y0 - h), (x0 + w * .50, y0 - h * .56), (x0 + w, y0, 1), (x0 + w * .4, y0 + h * .20), (x0 - w * .5, y0 + h * .18)])
    x = (XX - x0) / w
    ridge = .12 + .20 * np.sin((YY - y0) * .5)
    t = .58 - (x - ridge * .3) * .62 + (YY - y0) / h * .10
    t = np.where(x > ridge * .6, t - .12, t + .06)
    g = K.noise(2.2, seed, 1)
    t = t + (g - .5) * .30
    s.fill(m, rmp, t, line=.6, clean=False)
    return m


@item
def satetsu():
    s = Sprite()
    # 楮紙に受けた黒い砂。重い砂は波を打って鈍く光る
    p = [(3.0, 20.0, 1), (15.8, 14.6), (29.0, 18.8, 1), (27.2, 25.8), (17.8, 29.6, 1), (6.4, 27.0)]
    s.fill(K.blob(p), R.STRAWP, .62 + .3 * K.grad((28, 30), (4, 14)) + (K.streak(20, 10, .9, 3) - .5) * .16)
    heap(s, (16, 25.0), 11.6, 17.6, R.SAND, 5)
    for a, b in (((8.6, 20.6), (13.6, 17.8)), ((12.4, 24.6), (21.4, 21.6)), ((12.6, 13.6), (15.6, 11.2))):
        r = K.Ribbon([a, ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2 - 1.2), b], [.3, 1.0, .3])
        s.fill(r.mask, R.SAND, .92, inside=True, thr=.4)
    s.edge()
    s.dots([(11, 15), (18, 18), (14, 21), (9, 23), (21, 24)], '#c8d4e6')
    s.dots([(16, 9), (20, 19)], '#ffffff')
    return s


def ingot(s, rmp, c=(16, 17), seed=1, broken=True):
    """鋼の塊。割れ肌の面を持つ。"""
    return None


@item
def tamahagane():
    s = Sprite()
    # 割り肌の鋼。面ごとに向きが違い、ところどころに虹の焼き色
    v = dict(a=(3.2, 21.0), b=(7.4, 9.0), c=(18.6, 3.0), d=(25.4, 9.8), e=(29.6, 18.6), f=(21.4, 27.6), g=(9.4, 28.4), h=(12.4, 15.6), i=(21.0, 13.2), j=(17.0, 21.8))
    faces = [('abh', .66), ('bch', .93), ('chi', .80), ('cdi', .58), ('dei', .40), ('eji', .52), ('efj', .22), ('fgj', .14), ('gjh', .44), ('gah', .32), ('hij', .70)]
    for f, t in faces:
        q = [v[k] for k in f]
        cx = np.mean([p[0] for p in q])
        s.fill(K.poly(q), R.TAMA, t + ((XX - cx) * -.018 + (YY - 16) * -.006) + (K.streak(30 + ord(f[1]) * 17, 7, 1.2, ord(f[0])) - .5) * .18, clean=False)
    for f in ('ah', 'bh', 'ch', 'hi', 'ci', 'ij', 'hj', 'di', 'ej', 'gj'):
        s.fill(K.Ribbon([v[f[0]], v[f[1]]], .8).mask, R.TAMA, .98 if f in ('bh', 'hi', 'ch', 'ci') else .60, inside=True, thr=.42)
    for c, r, col in (((11.0, 22.0), 3.4, '#c88a3a'), ((23.4, 19.0), 3.2, '#4a6ab0'), ((18.6, 9.0), 2.2, '#d8b070')):
        s.tint(K.disc(c, r) * (s.hi > .5), col, .42)
    s.edge()
    s.dots([(16, 9), (14, 13)], '#ffffff')
    return s


@item
def kikou():
    s = Sprite()
    # 打ち延べて重ねた延べ棒。墨流しの地肌に、気の通る筋が一本光る
    top = [(3.6, 17.0, 1), (18.4, 6.2, 1), (28.6, 10.6, 1), (13.8, 21.8, 1)]
    s.fill(K.poly([(3.6, 17), (13.8, 21.8), (13.8, 27.4), (3.6, 22.4)]), R.KIKOU, .26 + .1 * K.grad((13, 27), (3, 17)))
    s.fill(K.poly([(13.8, 21.8), (28.6, 10.6), (28.6, 16.0), (13.8, 27.4)]), R.KIKOU, .10 + .10 * K.grad((13, 27), (28, 10)))
    m = K.poly(top)
    u = (XX - 3.6) * .807 - (YY - 17) * .59
    f = (K.warp(((YY + XX * .73) / 2.7) % 1, 2.2, 9, 4))
    s.fill(m, R.KIKOU, .34 + .14 * K.grad((22, 20), (8, 8)) + (f - .5) * .30, clean=False)
    for q in (((3.6, 17), (18.4, 6.2)), ((3.6, 17), (13.8, 21.8)), ((13.8, 21.8), (28.6, 10.6))):
        s.fill(K.Ribbon(q, .9).mask, R.KIKOU, .90, inside=True, thr=.42)
    s.fill(K.Ribbon([(8.4, 18.6), (14.0, 14.6), (17.6, 13.8), (24.0, 9.0)], [.7, 1.8, 1.7, .7]).mask, K.ramp('#2aa0c8 #7ce4ea #e6fffa'), .62, inside=True, thr=.4)
    # 側面の折り返し鍛錬の層
    for k in (1.8, 3.6):
        s.fill(K.Ribbon([(3.6, 17 + k), (13.8, 21.8 + k), (28.6, 10.6 + k)], .7).mask, R.KIKOU, .36, inside=True, thr=.45)
    s.edge()
    s.dots([(15, 13), (16, 14)], '#ffffff')
    s.dots([(26, 5), (26, 7), (25, 6), (27, 6), (5, 11)], '#82e0ea')
    s.dots([(26, 6)], '#ffffff')
    return s


@item
def washi():
    s = Sprite()
    # 重ねた手漉き紙。縁は耳付きでけば立ち、一枚の角がめくれる
    for i in range(3):
        o = (2 - i) * 2.2
        p = [(4.2 + o * .3, 9.4 + o, 1), (18.6 + o * .3, 3.4 + o, 1), (28.4, 18.6 + o, 1), (12.6, 25.0 + o, 1)]
        m = K.warp(K.poly(p), .28, 2.2, 7 + i)
        s.fill(m, R.WASHI, .58 + .16 * i / 2 + .22 * K.grad((26, 24), (6, 6)) + (K.streak(-22, 9, .8, 9 + i) - .5) * .22, line=.7)
    # 漉き込んだ楮の繊維と、赤と緑の落葉
    for a, b, c in (((9, 10), (12, 11.4), (13.6, 9.6)), ((17.4, 14.8), (20.4, 14), (22.4, 15.8)), ((13.0, 18.4), (15, 20), (18, 19.4)), ((16.6, 7.6), (18.4, 9.4), (18, 11))):
        s.fill(K.Ribbon([a, b, c], .75).mask, R.WASHI, .34, inside=True, thr=.40)
    s.fill(K.blob([(20.6, 19.6, 1), (22.0, 17.4), (24.6, 17.6, 1), (23.2, 19.8)]), R.SHU, .62, inside=True)
    # めくれた角
    c = K.blob([(4.2, 9.4, 1), (9.6, 7.0, 1), (10.4, 11.0), (7.6, 14.6, 1)])
    s.a = np.where(K.down(K.poly([(2, 6), (9.6, 7.0), (7.6, 14.6), (2, 12)])) > .5, 0, s.a)
    s.fill(K.blob([(9.6, 7.0, 1), (12.4, 11.6), (7.6, 14.6, 1), (8.4, 10.6)]), R.WASHI, .42 + .5 * K.grad((12.4, 12), (8, 9)), line=.7)
    return s.edge()


def inkstick(s, rmp, band, ch, leaf=None, seed=1):
    """墨の棒。角を落とした直方体に金の銘。"""
    a = Axis((7.2, 25.0), 45)
    L, w, d = 24.0, 4.6, 3.6
    # 前面 / 右側面 / 端面
    o = (d * .62, d * .52)
    f = [a.p(0, -w), a.p(L, -w), a.p(L, w), a.p(0, w)]
    side = [a.p(0, w), a.p(L, w), (a.p(L, w)[0] + o[0], a.p(L, w)[1] + o[1]), (a.p(0, w)[0] + o[0], a.p(0, w)[1] + o[1])]
    end = [a.p(0, -w), a.p(0, w), (a.p(0, w)[0] + o[0], a.p(0, w)[1] + o[1]), (a.p(0, -w)[0] + o[0], a.p(0, -w)[1] + o[1])]
    s.fill(K.poly(side), rmp, .20)
    s.fill(K.poly(end), rmp, .30)
    m = K.poly(f)
    t = .46 + .10 * np.sin(a.U * .22 + .4) + np.where(np.abs(a.U - 17 - a.V * .5) < 1.7, .26, 0) + np.where(np.abs(a.U - 13.6 - a.V * .5) < .6, .14, 0)
    s.fill(m, rmp, t, clean=False)
    s.fill(K.cut(m, a.poly((.9, -w + .9), (L - .9, -w + .9), (L + 9, w + 9), (.9, w + 9))), rmp, .80, inside=True, thr=.42)
    # 金泥の枠と銘
    fr = K.cut(a.poly((5.4, -2.9), (20.4, -2.9), (20.4, 2.9), (5.4, 2.9)), a.poly((6.3, -2.0), (19.5, -2.0), (19.5, 2.0), (6.3, 2.0)))
    s.fill(fr, band, .66 + .2 * np.sin(a.U * .8), inside=True, thr=.45)
    for u in (8.6, 11.2, 13.8, 16.6):
        s.fill(a.poly((u, -1.2), (u + 1.3, -1.2), (u + 1.3, 1.2), (u, 1.2)), band, .74, inside=True, thr=.42)
    # 磨り減った端(下)が濡れて光る
    s.fill(K.Ribbon([a.p(0.5, -w + .6), a.p(.5, w - .6)], .9).mask, rmp, .95, inside=True, thr=.4)
    return a


@item
def sumi():
    s = Sprite()
    inkstick(s, K.ramp('#07060c #12101a #201d2a #34303e #57505e #9a94a0'), R.GOLD, None)
    s.edge()
    return s


@item
def shuniku():
    s = Sprite()
    # 白磁の印合に盛った朱の練り。蓋は脇に立てかける
    s.fill(K.oval((21.4, 11.6), 9.0, 7.6, 18), R.BLUEW, .42 + .5 * K.radial((18, 8), 12))
    s.fill(K.cut(K.oval((21.4, 11.6), 7.2, 5.9, 18), K.oval((21.4, 11.6), 6.2, 5.0, 18)), R.BLUEW, .28, inside=True)
    s.bits(['..#..', '#.#.#', '.###.', '#.#.#', '..#..'], (20, 9), '#2c428a', .9)
    body = K.blob([(3.2, 19.0, 1), (24.2, 19.0, 1), (22.8, 26.6), (18.6, 29.2, 1), (8.8, 29.2, 1), (4.6, 26.6)])
    s.fill(body, R.BLUEW, cyl((XX - 13.7) / 10.6, .30) * .92 + .06, line=.8)
    s.fill(K.both(body, (np.abs(YY - 23.6 - .006 * (XX - 13.7) ** 2 * -1) < .9).astype(np.float32)), R.BLUEW, .20, inside=True)
    s.bits(['#..#..#..#..#..#', '.##..##..##..##.'], (6, 25), '#4a68b8', .8)
    s.fill(K.oval((13.7, 19.0), 10.5, 4.0), R.BLUEW, .95, line=.5)
    s.fill(K.oval((13.7, 19.2), 9.0, 3.1), R.SHU, .24, inside=True)
    paste = K.blob([(5.4, 19.4), (7.4, 15.6), (11.0, 16.0), (13.6, 12.8), (16.6, 14.8), (19.6, 15.4), (21.8, 19.2), (17.4, 21.6), (9.8, 21.6)])
    s.fill(paste, R.SHU, K.inflate(paste, 4.2, .5) * .86 + .06, line=.4)
    s.edge()
    s.dots([(11, 16), (12, 15), (17, 16)], '#ffd2a8')
    return s


@item
def kinzumi():
    s = Sprite()
    inkstick(s, K.ramp('#3a1c18 #6e3e1a #a26c24 #cc9a3c #ecca66 #fff2b4'), K.ramp('#3a0d1c #651522 #94231f #c23a2c'), None)
    s.edge()
    s.dots([(26, 24), (26, 26), (25, 25), (27, 25)], '#f8e69c')
    s.dots([(26, 25), (6, 9)], '#fffbe0')
    s.dots([(5, 9), (7, 9), (6, 8), (6, 10)], '#c79a45')
    return s


@item
def fude():
    s = Sprite()
    a = Axis((26.6, 5.2), 225)       # 右上=軸の尻、左下=穂先
    s.fill(K.Ribbon([a.p(-.4), (28.6, 2.4), (30.0, 5.0), (28.0, 6.2)], .9).mask, R.SHU, .6, thr=.4)
    r = a.rib(0, 18.4, 3.5)
    t = cyl(-r.v, .35)
    s.fill(r.mask, R.BAMBOO, t * .9 + .05, line=0)
    for u in (1.2, 7.2, 13.0):       # 竹の節
        s.fill(a.poly((u, -2.0), (u + .9, -2.0), (u + .9, 2.0), (u, 2.0)), R.BAMBOO, t * .5, inside=True, thr=.42)
    s.fill(a.rib(16.2, 19.6, 4.4).mask, R.LACQ, cyl(-a.V / 2.2, .5), line=.5)
    s.fill(a.rib(17.2, 18.1, 4.4).mask, R.GOLD, cyl(-a.V / 2.2, .4), inside=True)
    tip = a.blob((19.4, -2.0, 1), (22.6, -3.0), (26.4, -2.0), (31.0, .6, 1), (26.0, 2.5), (22.4, 2.9), (19.4, 2.0, 1))
    hair = cyl(-a.V / 3.0, .2) * .85 + .10 + (K.streak(135, 9, .9, 4) - .5) * .30
    s.fill(tip, R.SILK, hair, line=.5, clean=False)
    ink = a.blob((24.2 , -3.4, 1), (23.2, -.4), (25.0, .6), (23.8, 3.6, 1), (33, 3, 1), (33, -3, 1))
    s.fill(K.both(tip, ink), R.INK, hair * .85 + .10, inside=True)
    s.edge()
    return s


def roll(s, a, L, w, paper, knob, cord, crest=None, side=0):
    """巻いた巻物(斜め)。"""
    for u, sg in ((-1.6, -1), (L + 1.6, 1)):
        s.fill(a.rib(min(u, u - sg * 3.4), max(u, u - sg * 3.4) + 0, w * .52).mask, knob, cyl(a.V / (w * .26), .5))
    r = a.rib(0, L, w)
    t = cyl(r.v, .10) * .86 + .10 + (K.streak(-45, 9, .9, 6) - .5) * .10
    s.fill(r.mask, paper, t, line=.6)
    return r, t


@item
def hakushi_makimono():
    s = Sprite()
    a = Axis((6.0, 26.0), 45)
    r, t = roll(s, a, 28.2, 9.6, R.WASHI, R.WOOD, None)
    for u in (1.0, 26.2):
        s.fill(K.both(r.mask, a.poly((u, -9), (u + 1.1, -9), (u + 1.1, 9), (u, 9))), R.WASHI, t * .62, inside=True)
    # 紙の重なりの端
    s.fill(a.poly((1.0, 2.3), (27.4, 2.3), (27.4, 3.0), (1.0, 3.0)), R.WASHI, .22, inside=True, thr=.45)
    c = a.poly((12.2, -4.9), (15.6, -4.9), (15.6, 4.9), (12.2, 4.9))
    s.contact(c, .6, .8, .3)
    f = ((a.V + a.U * .3) / 1.5) % 1
    s.fill(K.both(r.mask, c), R.HEMP, cyl(a.V / 4.8, .15) - np.where(f < .4, .22, 0) + .08, inside=True, line=.4)
    s.fill(K.Ribbon([a.p(13.9, .5), a.p(16.8, 2.8), a.p(16.4, 7.2)], 1.3).mask, R.HEMP, .7, line=.5, thr=.42)
    s.fill(K.Ribbon([a.p(13.9, .5), a.p(11.4, 3.2), a.p(12.0, 8.2)], 1.3).mask, R.HEMP, .58, line=.5, thr=.42)
    s.fill(K.disc(a.p(13.9, .4), 1.7), R.HEMP, ball(a.p(13.9, .4), 1.9, spec=.2), line=.5)
    return s.edge()


@item
def yabure_makimono():
    s = Sprite()
    a = Axis((5.0, 22.0), 38)
    r, t = roll(s, a, 24.0, 8.2, R.STRAWP, R.DWOOD, None)
    # 解けた紙が裂けて垂れる
    p = [a.p(3.2, 2.6, 1), a.p(20.0, 2.6, 1), a.p(19.2, 9.6), a.p(20.4, 13.4, 1), a.p(17.0, 11.6, 1), a.p(15.0, 15.4, 1), a.p(12.6, 12.0, 1), a.p(9.4, 14.0, 1), a.p(7.6, 9.6, 1), a.p(5.0, 10.4, 1)]
    m = K.blob(p)
    s.fill(m, R.STRAWP, .50 + .36 * K.grad(a.p(12, 12), a.p(12, 3)) + (K.streak(-38, 10, .9, 2) - .5) * .18, line=.7)
    for i, u in enumerate((6.6, 9.4, 12.2, 15.0, 17.4)):
        L = (2.6, 5.0, 6.4, 4.0, 5.2)[i]
        for k in np.arange(0, L, 1.7):
            q = a.p(u + math.sin(i * 3 + k) * .25, 4.4 + k)
            s.fill(K.Ribbon([(q[0] - .7, q[1]), (q[0] + .7, q[1] + .1)], 1.0).mask, R.INK, .3, inside=True, thr=.36)
    # 焦げた穴
    h = a.p(17.0, -.6)
    s.fill(K.disc(h, 2.7), R.BROWN, .16, inside=True)
    s.fill(K.disc(h, 1.5), R.INK, .1, inside=True)
    s.shade(K.both(r.mask, a.poly((0, 2.0), (24, 2.0), (24, 5), (0, 5))), .25)
    return s.edge()


@item
def kinuito():
    s = Sprite()
    # 絹の綛。ねじって束ね、朱の紙帯で留める
    a = Axis((16, 16), 45)
    for sg in (1, -1):
        p = [a.p(-13.4, 0), a.p(-9.4, sg * 5.2), a.p(0, sg * 2.6), a.p(9.4, sg * 5.4), a.p(13.4, 0)]
        rb = K.Ribbon(p, [3.0, 6.0, 5.0, 6.2, 3.0])
        f = np.sin(rb.v * 7.5 + rb.u * 9 * sg)
        s.fill(rb.mask, R.SILK, np.clip(cyl(rb.v * sg * -1 if sg < 0 else rb.v, .15) * .72 + .22 + f * .13, 0, .99), line=.7, clean=False)
    b = a.poly((-2.0, -6.4), (2.4, -6.4), (2.4, 6.4), (-2.0, 6.4))
    s.contact(b, .7, .9, .4)
    s.fill(b, R.SHU, cyl(a.V / 5.6, .15), line=.6)
    s.fill(a.poly((-.6, -2.4), (1.0, -2.4), (1.0, 2.4), (-.6, 2.4)), R.GOLD, .7, inside=True, thr=.42)
    rb = K.Ribbon([a.p(-12.6, .6), (4.6, 28.4), (9.4, 29.4), (12.2, 27.2)], .95)
    s.fill(rb.mask, R.SILK, .72, thr=.36, clean=False)
    return s.edge()


@item
def aizome():
    s = Sprite()
    # 畳んだ藍染め。青海波の抜き染め
    top = [(3.0, 13.8), (16.4, 5.2), (29.2, 10.6), (15.4, 20.2)]
    for i, dy in enumerate((7.4, 3.8, 0)):
        q = [(x, y + dy) for x, y in top]
        l = K.poly([q[0], q[3], (q[3][0], q[3][1] + 3.6), (q[0][0], q[0][1] + 3.6)])
        rr = K.poly([q[3], q[2], (q[2][0], q[2][1] + 3.6), (q[3][0], q[3][1] + 3.6)])
        l = np.maximum(l, K.disc((q[0][0] + .6, q[0][1] + 1.8), 1.8))
        s.fill(l, R.AI, .48 + .12 * K.grad((16, 24), (3, 14)) - .04 * i * 0, line=.6)
        s.fill(rr, R.AI, .26, line=.0)
        s.fill(K.Ribbon([(q[0][0], q[0][1] + 3.2), (q[3][0], q[3][1] + 3.2), (q[2][0], q[2][1] + 3.2)], .8).mask, R.AI, .12, inside=True, thr=.4)
    m = K.poly(top)
    s.fill(m, R.AI, .58 + .14 * K.grad((26, 18), (8, 8)))
    # 菱の面に沿った波
    e1, e2 = np.array([12.4, 6.4]) / 13.9, np.array([13.4, -8.6]) / 15.9
    M = np.linalg.inv(np.stack([e1, e2], 1))
    U = M[0, 0] * (XX - 3) + M[0, 1] * (YY - 13.8)
    V = M[1, 0] * (XX - 3) + M[1, 1] * (YY - 13.8)
    pat = np.zeros((N, N), np.float32)
    for row in range(-1, 6):
        for col in range(-1, 7):
            cx, cy = col * 4.6 + (row % 2) * 2.3, row * 2.6 + 2.6
            d = np.hypot(U - cx, (V - cy) * 1.0)
            on = (V > cy - 2.7) & (V <= cy + .1)
            pat = np.where((V <= cy) & (d < 2.4), 0, pat)
            pat = np.where((V <= cy) & (((d < 2.3) & (d > 1.6)) | (d < .7)), 1, pat)
    s.fill(K.both(m, pat), R.AI, .93, inside=True, thr=.45, clean=False)
    for q in ((top[0], top[1]), (top[0], top[3])):
        s.fill(K.Ribbon(q, .8).mask, R.AI, .74, inside=True, thr=.4)
    return s.edge()


@item
def aranawa():
    s = Sprite()

    def rope(p, w, dense=False):
        rb = K.Ribbon(p, w, dense=dense)
        f = (rb.s / 2.9 + rb.v * .42) % 1
        t = cyl(rb.v, .10) * .74 + .18 + np.interp(f, [0, .16, .45, .8, 1], [-.34, .02, .16, 0, -.34])
        s.fill(rb.mask, R.HEMP, t, line=.8, clean=False)
    c = (16, 15.6)
    rope(K.arc(c, 10.6, 30, 390, 90, ry=9.0, rot=-20), 4.0, True)
    rope(K.arc((16.4, 15.2), 7.2, 60, 420, 80, ry=5.9, rot=-20), 3.7, True)
    rope([(6.0, 20.4), (12.4, 26.0), (20.6, 25.4), (28.0, 28.6)], 3.7)
    rope([(20.2, 7.0), (15.0, 15.4), (10.4, 25.6)], 3.7)
    for a, b in (((28, 28.6), (30.2, 27.4)), ((28, 28.8), (30.4, 29.6)), ((27.4, 29), (28.8, 30.8)), ((10.4, 25.4), (8.4, 28.6)), ((10.4, 25.6), (11.2, 29.0)), ((9.8, 25.4), (6.4, 27.2))):
        s.fill(K.Ribbon([a, b], .9).mask, R.HEMP, .76, thr=.34)
    return s.edge()


@item
def kohaku():
    s = Sprite()
    p = [(16.4, 2.4), (22.8, 7.6), (26.6, 16.0), (24.6, 24.6), (17.6, 29.2), (9.4, 27.2), (5.2, 19.6), (8.0, 11.6), (12.6, 7.0)]
    m = K.blob(p)
    d = np.minimum(K.dist_in(m) / 9.0, 1)
    # 光が抜ける樹脂: 縁は暗く、右下の内側が最も明るい
    t = .20 + .44 * d + .34 * K.radial((19.4, 21.0), 11) + .05 * K.noise(6, 4, 2) - .10 * K.radial((9, 10), 9)
    s.fill(m, R.KOHAKU, t)
    s.fill(K.Ribbon([(10.4, 14.6), (15.6, 12.0), (21.8, 14.6)], [.4, 1.2, .3]).mask, R.KOHAKU, .34, inside=True, thr=.4)
    # 閉じ込められた楓の葉
    lc = np.array([15.6, 19.0])
    leaf = np.zeros((N, N), np.float32)
    for a, L in ((-95, 6.2), (-45, 5.2), (-145, 5.2), (0, 4.0), (180, 4.0)):
        q = math.radians(a)
        dd, nn = np.array([math.cos(q), math.sin(q)]), np.array([-math.sin(q), math.cos(q)])
        leaf = np.maximum(leaf, K.blob([tuple(lc - dd * .6) + (1,), tuple(lc + dd * L * .45 + nn * 1.5), tuple(lc + dd * L) + (1,), tuple(lc + dd * L * .45 - nn * 1.5)]))
    s.fill(leaf, K.ramp('#4a1410 #7c2414 #a84018'), .55, inside=True)
    s.fill(K.Ribbon([(15.6, 19.0), (15.0, 24.8)], .9).mask, K.ramp('#4a1410 #7c2414 #a84018'), .3, inside=True, thr=.4)
    s.fill(K.blob([(10.2, 10.6), (14.2, 6.6), (15.6, 7.6), (11.8, 11.8), (9.4, 15.6), (8.6, 14.6)]), R.KOHAKU, .98, inside=True)
    s.dots([(20, 25), (22, 22), (21, 10)], '#fffbd6')
    s.edge()
    return s


@item
def youkai_no_akashi():
    s = Sprite()
    # 黒い勾玉に鬼火が宿る。朱の組紐
    s.fill(K.Ribbon([(20.6, 9.0), (24.6, 3.4), (28.4, 5.4), (25.2, 9.2)], 1.5).mask, R.SHU, .6 + .2 * stripes(XX - YY, 2), line=.4)
    s.fill(K.Ribbon([(21, 8.8), (27.4, 11.4), (28.8, 16.8)], [1.5, 1.5, 1.8]).mask, R.SHU, .5 + .2 * stripes(XX + YY, 2), line=.4)
    p = [(14.0, 4.6), (20.8, 4.6), (25.0, 9.6), (24.8, 16.8), (20.6, 23.8), (12.6, 28.4), (4.2, 27.2, 1), (10.4, 23.4), (13.6, 19.2), (11.6, 16.6), (8.0, 13.2), (9.2, 8.0)]
    m = K.blob(p)
    t = K.inflate(m, 6.0, .6)
    s.fill(m, K.ramp('#0c0818 #1a1030 #2c1a48 #463068 #6c54924 #a898c8'.replace('6c54924', '6c5492')), t * .88 + .02, line=.6)
    s.fill(K.blob([(12.0, 9.8), (15.4, 6.6), (17.0, 7.4), (13.0, 11.4)]), R.SILK, .92, inside=True)
    hole = K.disc((19.0, 10.6), 2.0)
    s.fill(K.disc((19.0, 10.6), 2.9), K.ramp('#0c0818 #1a1030 #2c1a48 #463068'), .8, inside=True)
    s.fill(hole, R.SHU, .35, inside=True)
    # 内に燃える青い火
    fl = K.blob([(20.4, 20.4), (16.6, 24.0), (13.0, 23.6), (15.2, 20.4), (15.8, 16.0, 1), (17.6, 18.4), (19.4, 13.8, 1), (21.2, 17.4)])
    s.fill(fl, K.ramp('#1c3c8c #2f7cd0 #6cd0f0 #d8fff8'), .30 + .9 * K.radial((16.8, 21.6), 5.4), inside=True)
    s.edge()
    return s
