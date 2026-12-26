"""土遁の画像。使い方: python3 tools/fx/doton.py （術装・浮岩群の技のしるしを書き出す）"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(os.path.dirname(HERE), 'icons'))
from nkicon import *  # noqa: E402
from nkicon.more_1 import *  # noqa: E402

INKC = '#0e0709'


def turf(l, x, y, r, seed):
    g = blob([(x - r * .86, y - r * .34, 1), (x - r * .5, y - r * .96), (x + r * .1, y - r * 1.12), (x + r * .66, y - r * .8), (x + r * .84, y - r * .30, 1), (x + r * .5, y - r * .42), (x + r * .3, y - r * .10, 1), (x, y - r * .46), (x - r * .3, y - r * .06, 1), (x - r * .56, y - r * .44)])
    l.fill(g, P.LEAF, np.clip(inflate(g, 2.4, .4) * .8 + .06, .05, .95), line=.9, ink=INKC)


def tobi():
    """飛岩: まっすぐ撃ち抜く"""
    ic = Icon(ink('doton', 171, (38, 30), 'slash', -28, power=1.1))
    d, q = np.array([.88, -.47]), np.array([.47, .88])
    c = np.array([41., 25.])
    for o, w, k in ((-.75, 4, 40), (-.1, 7, 52), (.7, 4.4, 38)):
        swoosh(ic, [tuple(c + q * 13 * o), tuple(c + q * 13 * o * .9 - d * k * .5), tuple(c + q * 13 * o * .6 - d * k)], [w, w * .8, .4], P.SAND, 3 + int(w), .62, .45)
    l = Layer()
    chunk(l, tuple(c), 15.5, 12, ROCKY, 8, line=1.2, ink=INKC, bias=.04, cracks=3)
    turf(l, 39, 24, 14, 1)
    l.rim('#fff2d0', .5)
    l.outline(INKC, 1.3)
    ic.put(l, shadow=.35)
    k = Layer()
    for i, (x, y, r) in enumerate(((17, 24, 2.4), (24, 50, 2.8), (10, 46, 1.8), (34, 48, 1.8))):
        chunk(k, (x, y), r, 20 + i, CLAY, 6, line=.8, ink=INKC, cracks=0)
    ic.put(k)
    return ic


def otoshi():
    """落岩: 真上から叩き落とす"""
    ic = Icon(ink('doton', 172, (32, 44), 'burst', power=1.1))
    for x, w, y in ((19, 4, 6), (32, 7, 1), (45, 4, 6)):
        swoosh(ic, [(32 + (x - 32) * .8, 30), (x, 16), (32 + (x - 32) * 1.1, y)], [w, w * .8, .4], P.SAND, x, .62, .45)
    l = Layer()
    chunk(l, (32, 30), 15, 15, ROCKY, 8, line=1.2, ink=INKC, bias=.03, cracks=3)
    turf(l, 32, 28, 13.5, 2)
    l.rim('#fff2d0', .5)
    l.outline(INKC, 1.3)
    ic.put(l, shadow=.35)
    g = Layer()
    for s in (-1, 1):
        for i, (x, h) in enumerate(((9, 10), (17, 15), (25, 9))):
            g.fill(poly([(32 + s * (x - 4), 60), (32 + s * (x + 5), 60 - h), (32 + s * (x + 5.5), 61)]), CLAY, .62 - .1 * i, line=1., ink=INKC)
    g.fill(oval((32, 60), 24, 3.2), CLAY, .28, line=1., ink=INKC)
    ic.put(g)
    return ic


if __name__ == '__main__':
    d = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'src/main/resources/assets/ninkai/textures/jutsu/mode')
    os.makedirs(d, exist_ok=True)
    for i, f in enumerate((tobi, otoshi)):
        f().image().save(f'{d}/fugangun_{i + 1}.png')
