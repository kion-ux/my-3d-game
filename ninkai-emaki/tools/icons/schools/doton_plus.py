"""土遁の追加の術"""
import math

from nkicon import *
from nkicon.more_1 import *

SC = 'doton'
INKC = '#0e0709'
WARA = ramp('#2c1608 #6e4520 #b98840 #e8c67c #fff2c8')
UMI = ramp('#061418 #0e2c33 #1c4a50 #4c8482 #a7c9bc #f4f0de')
KASUMI = ramp('#4b6e74 #88a8a6 #c6d3c8 #efe9d8 #fffaec')


@icon('doton/kunibiki')
def kunibiki():
    # 霧の海を割って来る岬と、手前へ伸びる太い綱
    ic = Icon(ink(SC, 301, (32, 26), 'splash', power=1.15))
    sun = Layer()
    sun.fill(disc((47, 15), 10.5), '#8a2c18 #d8542e #ff9a5c #ffd8a0', np.clip(.80 - .03 * (YY - 8), .1, .95))
    ic.put(sun)
    l = Layer()
    # 岬の影: 舳先は左下を向く
    m = poly([(6, 41), (9, 29), (13, 22), (18, 25), (22, 18), (28, 16), (33, 9), (39, 13), (45, 21), (52, 24), (59, 34), (61, 43)])
    slab(l, [(6, 43), (9, 29), (13, 22), (18, 25), (22, 18), (28, 16), (33, 9), (39, 13), (45, 21), (52, 24), (59, 34), (61, 45)], 2.0, ROCKY, 5, 1.3, INKC, bias=-.04, face=.44)
    for a, b, c_, tn in (((6, 43), (9, 29), (14, 43), .78), ((9, 29), (13, 22), (14, 43), .92), ((13, 22), (18, 25), (22, 43), .50), ((13, 22), (14, 43), (22, 43), .66), ((18, 25), (28, 16), (30, 43), .40), ((18, 25), (22, 43), (30, 43), .30), ((28, 16), (33, 9), (40, 43), .56), ((33, 9), (45, 21), (46, 43), .30), ((45, 21), (59, 34), (60, 44), .18)):
        l.fill(poly([a, b, c_]) * m, ROCKY, np.clip(tn + (noise(4, 6, 2) - .5) * .16, .04, .97))
    # 草の背と松
    g = blob([(20, 21), (28, 14.6), (33, 7.6, 1), (40, 12), (46, 19.6), (53, 23), (58, 31, 1), (50, 28), (44, 25), (38, 18), (32, 15), (26, 20)])
    l.fill(g, P.LEAF, np.clip(inflate(g, 2.4, .4) * .8 + .04, .05, .9), line=.9, ink=INKC)
    for x, y, s_ in ((25, 17, .9), (49, 24, 1.15), (41, 14, .95)):
        l.fill(Ribbon([(x, y + 2 * s_), (x + .6 * s_, y - 3 * s_), (x - .4 * s_, y - 8 * s_)], [1.8 * s_, 1.4 * s_, .9 * s_]).mask, P.WOOD, .45, line=.7, ink=INKC)
        for dx, dy, w in ((-1.6, -3, 7), (1.6, -6, 6), (-.4, -9, 4.6)):
            o = oval((x + dx * s_, y + dy * s_), w * .5 * s_, 1.6 * s_)
            l.fill(o, P.LEAF, np.clip(.50 - .22 * (YY - y - dy * s_) / (1.7 * s_), .1, .85), line=.7, ink=INKC)
    # 灯台
    l.fill(poly([(31, 11), (32, 5), (35.4, 5), (36.4, 11)]), '#8a8478 #d8d0c0 #fffaf0', .8, line=.8, ink=INKC)
    l.fill(poly([(30, 5.8), (33.7, .8), (37.4, 5.8)]), P.ROOF, .5, line=.8, ink=INKC)
    l.fill(disc((33.7, 7.4), 1.3), '#ffb040 #fff0b0', .9)
    l.rim('#fff0cc', .5)
    l.outline(INKC, 1.4)
    ic.put(l, shadow=.3)
    # 海と波頭
    w = Layer()
    sea = blob([(-3, 45, 1), (6, 42), (14, 45), (24, 42.6), (36, 45), (48, 42), (58, 44.6), (67, 42, 1), (67, 67, 1), (-3, 67, 1)])
    w.fill(sea, UMI, np.clip(.46 - .012 * (YY - 44) + (noise(4, 7, 2) - .5) * .3, .06, .8), line=1.1, ink=INKC)
    for x, y, r in ((3, 44, 5.0), (12, 41, 6.4), (21, 45.4, 4.6)):
        w.fill(blob([(x - r, y + 3, 1), (x - r * .9, y - r * .5), (x, y - r * .95), (x + r * .95, y - r * .2), (x + r * .5, y + r * .2, 1), (x + r * .2, y - r * .1), (x, y + r * .5, 1)]), KASUMI, np.clip(.8 - .05 * (YY - y + r), .2, 1), line=.9, ink=INKC)
    for x, y, a, t in ((44, 49, 16, 3.0), (32, 56, 20, 2.8), (56, 57, 13, 2.6)):
        b = oval((x, y), a, t * .8)
        w.fill(b, KASUMI, np.clip(.72 - .1 * (YY - y), .3, .95), line=.7, ink='#1c4a50')
    ic.put(w)
    # 綱: 岩の角から手前の右下へ、太くなりながら
    k = Layer()
    P0 = [(14, 25), (24, 34), (39, 46), (58, 60), (68, 67)]
    rb = Ribbon(P0, [1.6, 2.6, 4.2, 6.6, 8.0])
    k.fill(rb.mask, WARA, .52, line=1.4, ink=INKC)
    for i in range(15):
        t = i / 14
        t = t ** .72
        n_ = len(P0) - 1
        j = min(n_ - 1, int(t * n_)); f = t * n_ - j
        x = P0[j][0] * (1 - f) + P0[j + 1][0] * f; y = P0[j][1] * (1 - f) + P0[j + 1][1] * f
        r = 1.5 + 6.6 * t
        k.fill(line([(x - r * .25, y - r * .95), (x + r * .55, y + r * .85)], .5 + .9 * t) * rb.mask, WARA, .06, inside=True)
        k.fill(line([(x - r * .25 + .3 + .9 * t, y - r * .95), (x + r * .55 + .3 + .9 * t, y + r * .5)], .4 + .8 * t) * rb.mask, WARA, .93, inside=True)
    k.fill(np.clip(disc((14, 24.6), 3.6) - disc((14, 24.6), 1.8), 0, 1), WARA, .6, line=1.0, ink=INKC)
    k.rim('#fff6d8', .5)
    ic.put(k, shadow=.35)
    # 鴎
    for x, y, r in ((13, 10, 4.2), (6, 16, 3.0), (54, 8, 3.2)):
        ic.fill(line([(x - r, y - r * .35), (x - r * .4, y - r * .6), (x, y), (x + r * .4, y - r * .6), (x + r, y - r * .35)], 1.3), '#ffffff', 1)
    return ic


KOMA = ramp('#4a2e16 #8a5f30 #c79a58 #ecca8c #fff0c8')


def koma(l, base, h, lean, ch=None, tone=0., red=False):
    """将棋の駒を横から少し見た形。base=下の真ん中 lean=傾き（度、右へ倒れる）"""
    a = math.radians(lean)
    X, Y = (math.cos(a), math.sin(a)), (math.sin(a), -math.cos(a))
    P = lambda x, y: (base[0] + X[0] * x * h + Y[0] * y * h, base[1] + X[1] * x * h + Y[1] * y * h)
    d = .13
    # 厚み（左の側面）と表
    l.fill(poly([P(-.40 - d, .03), P(-.40, 0), P(-.31, .80), P(-.31 - d * .7, .82)]), KOMA, .16 + tone, line=1.2, ink=INKC)
    l.fill(poly([P(-.31 - d * .7, .82), P(-.31, .80), P(0, 1.0), P(-d * .7, 1.02)]), KOMA, .98, line=1.0, ink=INKC)
    f = poly([P(-.40, 0), P(.40, 0), P(.31, .80), P(0, 1.0), P(-.31, .80)])
    l.fill(f, KOMA, np.clip(.66 + tone + (noise(4, 7, 2) - .5) * .16 - .004 * (YY - base[1] + h), .05, .97), line=1.2, ink=INKC)
    if ch:
        for s_, w in ch:
            q = [P(x, y) for x, y in s_]
            l.fill(line([(x + .8, y + .8) for x, y in q], w), KOMA, 1.0)
            l.fill(line(q, w), '#a02412 #e0502c' if red else '#180c08 #3a2416', .3)


OU = [([(-.17, .76), (.17, .76)], 2.6), ([(-.15, .49), (.15, .49)], 2.4), ([(-.22, .20), (.22, .20)], 2.8), ([(0, .76), (0, .20)], 2.6)]
FU = [([(0, .82), (0, .52)], 2.0), ([(0, .70), (.14, .70)], 1.8), ([(-.20, .52), (.20, .52)], 2.0), ([(.12, .44), (-.14, .14)], 2.0), ([(-.12, .42), (-.16, .32)], 1.6)]


@icon('doton/shougidaoshi')
def shougidaoshi():
    # 左から順に大きくなる駒が右へ倒れ、王にのしかかる
    ic = Icon(ink(SC, 302, (44, 26), 'splash', power=1.15))
    g = Layer()
    g.fill(blob([(-3, 57, 1), (12, 54.6), (32, 55.6), (52, 54), (67, 57, 1), (67, 67, 1), (-3, 67, 1)]), CLAY, np.clip(.40 - .02 * (YY - 54), .06, .9), line=1.0, ink=INKC)
    ic.put(g)
    l = Layer()
    koma(l, (43.5, 58), 54, 4, OU, .06, True)
    l.rim('#fff6dc', .5)
    l.outline(INKC, 1.3)
    ic.put(l, shadow=.35)
    k = Layer()
    for x, h, a, t in ((19.5, 25, 40, .0), (9.5, 19, 56, -.05), (2.0, 14, 72, -.10)):
        koma(k, (x, 58), h, a, FU if h > 22 else None, t)
    k.rim('#fff0cc', .5)
    k.outline(INKC, 1.3)
    ic.put(k, shadow=.35)
    d = Layer()
    for x, y, r in ((8, 59, 3.6), (22, 60, 4.2), (36, 60.6, 4.0), (56, 60, 3.4)):
        d.fill(blob([(x - r * 1.5, y + r * .5, 1), (x - r, y - r * .5), (x, y - r * .8), (x + r, y - r * .4), (x + r * 1.5, y + r * .5, 1)]), P.SAND, np.clip(.75 - .09 * (YY - y), .2, .95), line=.8, ink=INKC)
    ic.put(d)
    # 倒れる勢い
    for p, w in (([(6, 17), (14, 18), (21, 25)], 2.0), ([(1, 29), (7, 30), (12, 36)], 1.6)):
        ic.fill(Ribbon(p, [.4, w, .4]).mask, P.SAND, .95)
    return ic


TUTIY = ramp('#3a2416 #6e4a2c #a87c4e #d2ab78 #f0d8a8')


@icon('doton/dohyou')
def dohyou():
    # 俵の輪の真ん中に、振り下ろされた大きな足。上に紫の幕と、赤と白の房
    ic = Icon(ink(SC, 311, (32, 30), 'splash', power=1.15))
    r = Layer()
    r.fill(oval((32, 50), 31, 13.5), TUTIY, .20, line=1.2, ink=INKC)
    r.fill(oval((32, 46.5), 30, 12.5), TUTIY, np.clip(.72 - .018 * (YY - 36), .3, .95), line=1.0, ink=INKC)
    for i in range(18):
        a = math.radians(i * 20 + 6)
        x, y = 32 + 27 * math.cos(a), 46.5 + 10.4 * math.sin(a)
        dx, dy = -math.sin(a) * 4.0, math.cos(a) * 1.7
        r.fill(line([(x - dx, y - dy), (x + dx, y + dy)], 4.6), WARA, np.clip(.62 - .05 * (YY - y), .2, .95), line=1.0, ink=INKC)
    r.outline(INKC, 1.2)
    ic.put(r, shadow=.3)
    # 踏んだ衝撃: 床の割れ目
    c = Layer()
    for p in ([(32, 47), (22, 45), (15, 47)], [(33, 48), (44, 50), (50, 48)], [(31, 48), (27, 53), (20, 54)], [(34, 47), (41, 43), (48, 43)]):
        c.fill(line(p, 1.5), '#1c0e08 #3a2010', .2)
    ic.put(c)
    f = Layer()
    f.fill(poly([(25, -3), (41, -3), (40.4, 18), (39.6, 36), (26, 36), (24.6, 18)]), '#141a2c #26304c #46567c #7888ac', np.clip(.55 - .035 * abs(XX - 30) + .10 * np.sin(YY * .7 + XX * .3), .05, .95), line=1.2, ink=INKC)
    for y in (24, 28.6, 33.2):
        f.fill(line([(25.4, y), (40, y - 2.2)], 2.6), '#8c8468 #cfc6a8 #f4eed8', np.clip(.8 - .05 * (XX - 25), .2, 1), line=.7, ink=INKC)
    f.fill(poly([(24.4, 36), (41, 36), (45.6, 42), (47.4, 46.6), (45.6, 48.4), (22.6, 48.4), (21.6, 44)]), '#141a2c #26304c #46567c #7888ac', np.clip(.75 - .06 * (YY - 36), .1, .95), line=1.2, ink=INKC)
    f.rim('#c6d4f0', .5)
    f.outline(INKC, 1.4)
    ic.put(f, shadow=.4)
    m = Layer()
    m.fill(blob([(-2, -2, 1), (66, -2, 1), (66, 13, 1), (56, 8.6), (45, 6.4, 1), (45, 6.4, 1), (32, 12.6), (19, 6.4, 1), (19, 6.4, 1), (8, 8.6), (-2, 13, 1)]), '#24103c #4a2474 #7e4ca8 #b890d4', np.clip(.55 + .25 * np.sin(XX * .85), .05, .95), line=1.2, ink=INKC)
    ic.put(m, shadow=.3)
    t = Layer()
    for x, col in ((8, '#5c0e0c #b02418 #e86038 #ffc098'), (56, '#8c8676 #cfc8b6 #f2eede #ffffff')):
        t.fill(poly([(x - 1.6, 4), (x + 1.6, 4), (x + 4.6, 30), (x - 4.6, 30)]), col, np.clip(.6 - .10 * (XX - x) + .12 * np.sin(XX * 2.4), .05, .97), line=1.0, ink=INKC)
        t.fill(oval((x, 6), 2.8, 2.6), col, .8, line=.9, ink=INKC)
    t.outline(INKC, 1.2)
    ic.put(t, shadow=.3)
    for p, w in (([(20, 40), (13, 34), (11, 36)], 2.0), ([(48, 40), (54, 35), (56, 37)], 2.0)):
        ic.fill(Ribbon(p, [.4, w, .4]).mask, P.SAND, .95)
    return ic
