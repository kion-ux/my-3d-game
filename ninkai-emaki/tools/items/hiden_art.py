"""秘伝の得物と装束の絵。"""
import numpy as np
from sprite import K, R, YY, Axis, Sprite, cyl

ITEMS = {}


def item(fn):
    ITEMS[fn.__name__] = fn
    return fn


@item
def oofude():
    s = Sprite()
    a = Axis((29.4, 2.6), 225)       # 右上=柄の尻、左下=穂先
    # 房
    s.fill(K.Ribbon([a.p(.4), (30.4, 5.4), (29.4, 8.4), (30.6, 11.2)], [1.2, 1.0, 1.4, 2.2]).mask, R.SHU, .58 + .2 * K.grad((26, 0), (32, 12)), thr=.4)
    r = a.rib(-.6, 21.4, 3.0)
    t = cyl(-r.v, .42)
    s.fill(r.mask, R.LACQ, t * .82 + .06, line=.5)
    for u, w in ((.4, 1.3), (6.2, 1.7), (13.2, 1.7)):       # 朱漆の輪
        s.fill(a.rib(u, u + w, 3.5).mask, R.SHU, cyl(-a.V / 1.75, .42), inside=False, line=0)
    s.fill(a.rib(18.6, 22.0, 5.2).mask, R.LACQ, cyl(-a.V / 2.6, .48), line=.5)
    s.fill(a.rib(19.6, 20.6, 5.2).mask, R.GOLD, cyl(-a.V / 2.6, .45), inside=True)
    tip = a.blob((21.6, -2.6, 1), (25.2, -4.5), (30.0, -4.0), (34.4, -1.2), (37.6, .9, 1), (33.0, 3.4), (28.2, 4.5), (24.4, 3.9), (21.6, 2.6, 1))
    hair = cyl(-a.V / 4.6, .25) * .82 + .14 + (K.streak(135, 9, .9, 4) - .5) * .34
    s.fill(tip, R.SILK, hair, line=.6, clean=False)
    ink = a.blob((28.6, -5.4, 1), (26.6, -2.0), (29.4, -.6), (26.0, 1.6), (28.2, 5.4, 1), (40, 5, 1), (40, -5, 1))
    s.fill(K.both(tip, ink), R.INK, hair * .85 + .12, inside=True)
    s.edge()
    s.dots([(5, 29), (2, 27)], '#1a1822')
    return s


@item
def sumi_no_kubimaki():
    s = Sprite()
    st = (K.streak(20, 8, 1.0, 5) - .5) * .22
    # 風に流れる二本の端
    for p, w, d in (([(22, 15), (27, 18), (27.4, 23), (30.6, 28)], [5.4, 5.6, 5.0, 5.4], -.10), ([(18.6, 16), (21, 22), (18.8, 26), (22.6, 31)], [5.6, 6.2, 5.6, 6.2], .02)):
        r = K.Ribbon(p, w)
        s.fill(r.mask, R.INK, .56 + d - r.v * .22 + st, line=.6)
        s.fill(K.both(r.mask, r.u > .86), R.SHU, .62 - r.v * .2, inside=True, thr=.4)
        s.fill(K.both(r.mask, r.v > .62), R.SHU, .50, inside=True, thr=.45)
    # 首を巻く二重の輪
    for y, h, k in ((11.6, 6.8, .02), (17.0, 7.4, .12)):
        m = K.blob([(2.6, y), (8.0, y - h * .5), (17.0, y - h * .62), (25.4, y - h * .3), (27.0, y + 1.6), (22.0, y + h * .52), (12.6, y + h * .66), (5.0, y + h * .44)])
        s.fill(m, R.INK, .46 + k - (YY - y) / h * .46 + st, line=.7)
        e = K.Ribbon([(3.4, y + 2.0), (12.8, y + h * .50), (22.0, y + h * .34), (26.4, y + .8)], [.8, 1.5, 1.5, .8])
        s.fill(K.both(m, e.mask), R.SHU, .66, inside=True, thr=.4)
    # 首を通す穴。奥の布の裏が朱にのぞく
    h = K.blob([(6.4, 10.0), (10.4, 7.6), (17.0, 7.0), (22.6, 8.2), (24.2, 10.4), (19.0, 12.2), (12.0, 12.6), (7.6, 11.8)])
    s.fill(h, R.SHU, .26 + (YY - 9.0) * -.13, inside=True)
    s.fill(K.both(h, YY > 9.6), R.INK, .02, inside=True)
    s.edge()
    return s
