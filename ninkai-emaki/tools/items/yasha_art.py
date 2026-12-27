"""七忍夜叉の得物の絵"""
import numpy as np
from soubi_mei_art import ken
from sprite import K, R, XX, YY, Axis, Sprite, cyl, ramp

ITEMS = {}


def item(fn):
    ITEMS[fn.__name__] = fn
    return fn


@item
def amayami():
    s = Sprite()
    a = ken(s, (1.6, 30.4), 30.0, 2.7, 1.3, 9.6, ramp('#0c1420 #25384a #5c8296 #bcdfea'), ramp('#16202e #42586c #8aa8b8 #d4eaf2'), ramp('#8cb4c4 #cfeaf4 #f2fcff #ffffff'), None, tw=2.3, guard=5.6, tsuba=R.DARKSTEEL, hab=R.STEEL, wave=.5, hi=.18)
    # 刃を伝う雨粒と、水浅葱の下げ緒
    s.dots([tuple(int(q) for q in a.p(u, .6)) for u in (17, 24.5, 32)], '#e8fbff')
    s.dots([tuple(int(q) for q in a.p(8.6, v)) for v in (-1.9, 1.9)], '#7fc4d8')
    return s.edge()


@item
def hyakuhachi():
    # 丸太の頭を横に負った大槌。木口は年輪、胴は注連ではなくただの荒縄で巻く
    s = Sprite()
    a = Axis((2.6, 29.4), 45)
    r = a.rib(1.0, 25.0, 2.3)
    s.fill(r.mask, R.WOOD, cyl(-r.v, .5) * .9, line=.5)
    g = a.rib(4.0, 13.0, 2.9)
    s.fill(g.mask, R.HEMP, cyl(-g.v, .5) * .7 + .24 * (np.floor(a.U * .9 - a.V * .5) % 2), line=.5)
    m = a.poly((20.4, -10.6), (30.6, -10.6), (30.6, 10.6), (20.4, 10.6))
    f = (a.U - 25.5) / 5.1
    s.fill(m, R.WOOD, .62 + .30 * f - .10 * f * f + .06 * np.sin(a.V * 1.7 + a.U), line=.6, grain=.10)
    for v in (-8.2, 8.2):
        s.fill(K.both(m, np.abs(a.V - v) < 1.5), R.DARKSTEEL, .46 + .34 * f, line=.4, inside=True)
    for v in (-3.2, -1.0, 1.2, 3.4):
        s.fill(K.both(m, np.abs(a.V - v) < 1.0), R.HEMP, .56 + .34 * f + .14 * (np.floor(a.U * .8 + a.V) % 2), inside=True)
    return s.edge()


# ------------------------------------------------------------ 七星の果たし状
# 星の色（暗, 主, 明）。client/yasha/Hokuto の TINT と同じ並び
HOSHI = {
    'donrou': '#12303e #3e8fae #9fe0ff', 'komon': '#4a3010 #b8842e #ffd08a', 'rokuson': '#4a1424 #b84460 #ff9eb8', 'mongoku': '#2a2050 #7460bc #c8b6ff',
    'rentei': '#54200c #cc5a1e #ffa45c', 'mugoku': '#183c26 #4c9866 #a8e8b8', 'hagun': '#22242e #767c90 #f2f6ff',
}


def letter(star=None):
    """細く折り畳んだ立て文。墨の七つ星のうち、名指した星だけが色を持ち、同じ色の封が結ばれている"""
    s = Sprite()
    i = list(HOSHI).index(star) if star else -1
    c = ramp(HOSHI[star]) if star else ramp('#2a2630 #5c5664 #a8a2ac')
    o = np.array([4.6, 26.2])
    e1, e2 = np.array([20.4, -20.4]), np.array([6.6, 6.6])

    def p(u, v):
        return tuple(o + e1 * u + e2 * (v - .5))
    M = np.linalg.inv(np.stack([e1, e2], 1))
    U = M[0, 0] * (XX - o[0]) + M[0, 1] * (YY - o[1])
    V = M[1, 0] * (XX - o[0]) + M[1, 1] * (YY - o[1]) + .5
    # 立て文: 斜めに巻き込んだ和紙。巻き終わりの縁が端から端へ斜めに走り、上の端は折り返して帯に挟む
    s.fill(K.poly([p(-.05, .30), p(.98, -.08), p(1.07, .62), p(.04, 1.06)]), R.WASHI, .34)
    body = K.poly([p(0, .04), p(1.04, .04), p(1.0, 1), p(-.04, 1)])
    s.fill(body, R.WASHI, .90 - .16 * V + (K.noise(2.4, 11, 2) - .5) * .10, clean=False)
    edge = .16 + .30 * U
    s.fill(K.both(body, (V < edge).astype(np.float32)), R.WASHI, .66, inside=True, thr=.5)
    s.fill(K.both(body, (np.abs(V - edge) < .055).astype(np.float32)), R.WASHI, .24, inside=True, thr=.4)
    # 胴に走る一筆の墨と、七つの星
    q = [(.585, .52), (.61, .86), (.50, .90), (.47, .62), (.36, .56), (.25, .50), (.13, .66)]
    k = K.Ribbon([p(*x) for x in q], [.55] * 7)
    s.fill(k.mask, ramp('#17141e #2c2834 #4a4652'), .35, inside=True, thr=.42)
    for n, x in enumerate(q):
        a = p(*x)
        if n == i:
            s.fill(K.disc(a, 2.1) if hasattr(K, 'disc') else (np.hypot(XX - a[0], YY - a[1]) < 2.0).astype(np.float32), c, .62, inside=True, thr=.4)
            s.dots([(int(a[0]), int(a[1]))], '#ffffff')
        else:
            s.dots([(int(a[0]), int(a[1]))], '#17141e')
    # 封の結び。色は星の色、結び目は朱の印
    for u in (.775, .83):
        s.fill(K.both(body, (np.abs(U - u) < .020).astype(np.float32)), c, .74 - .3 * V, inside=True, thr=.35)
    a = p(.80, .52)
    for d in ((3.4, -1.0), (1.0, 3.4), (4.4, 2.4)):
        r = K.Ribbon([a, (a[0] + d[0] * .6 + .6, a[1] + d[1] * .6 - .5), (a[0] + d[0], a[1] + d[1])], [.9, .8, .4])
        s.fill(r.mask, c, .82, line=.5)
    s.fill((np.hypot(XX - a[0], YY - a[1]) < 2.1).astype(np.float32), R.SHU, .70 - (XX - a[0] + YY - a[1]) * .08, line=.6)
    return s.edge()


ITEMS['hatashijou'] = letter
for _h in HOSHI:
    ITEMS['hatashijou_' + _h] = (lambda h: lambda: letter(h))(_h)
