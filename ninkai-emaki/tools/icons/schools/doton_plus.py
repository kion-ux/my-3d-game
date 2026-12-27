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
