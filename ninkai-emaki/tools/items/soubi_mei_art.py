"""銘のある得物五振りの絵。左下が柄、右上が切っ先"""
import numpy as np
from sprite import K, R, YY, Axis, Sprite, ball, cyl, ramp

ITEMS = {}


def item(fn):
    ITEMS[fn.__name__] = fn
    return fn


def ken(s, base, blade, w, sori, tsuka, ito, ji, ha, line=None, tw=2.6, guard=5.4, tsuba=R.DARKSTEEL, hab=R.GOLD, square=False, kissaki=3.2, mune=None, wave=.9, ito_w=1.5, ang=45, hi=.10):
    """刃は地(ji)・刃(ha)・境の光る線(line)の三色。mune(u) で棟の線を削れる"""
    a = Axis(base, ang)
    us = np.linspace(tsuka, tsuka + blade, 60)
    c = lambda u: sori * 4 * ((u - tsuka) / blade) * (1 - (u - tsuka) / blade) - sori * .4 * (u - tsuka) / blade
    cut = mune or (lambda u: 0)
    end = tsuka + blade
    top = [a.p(u, c(u) - w / 2 + cut(u - tsuka)) for u in us]
    low = [a.p(u, c(u) + w / 2) for u in us[us < end - kissaki]]
    m = K.poly(top + [a.p(end + .5, c(end) - w / 2 + .2)] + low[::-1])
    v = (a.V - np.interp(a.U, us, [c(u) for u in us])) / (w / 2)
    ham = hi + .26 * np.sin(a.U * wave) + .12 * np.sin(a.U * wave * 2.3 + 1)
    s.fill(m, ji, np.where(v < -.55, .80, .46 + .10 * np.sin(a.U * .8)), line=.5)
    s.fill(K.both(m, v > ham), ha, .86, inside=True)
    if line is not None:
        s.fill(K.both(m, np.abs(v - ham) < .30), line, .84, inside=True, thr=.35)
    s.fill(a.rib(tsuka - .2, tsuka + 1.5, w + .5).mask, hab, cyl(-a.V / (w * .7), .5), inside=False, line=.3)
    r = a.rib(.4, tsuka - 1.2, tw)
    s.fill(r.mask, R.WASHI, .55 - r.v * .3, line=.55)
    x = (a.U * .62 + np.abs(a.V) * .38) % ito_w
    s.fill(K.both(r.mask, x > .34), ito, cyl(-a.V / (tw * .6), .5) * .9 + .06, inside=True, thr=.42)
    s.fill(a.rib(-.5, 1.1, tw + .7).mask, tsuba, cyl(-a.V / tw, .5), line=.4)
    if square:
        g = a.poly((tsuka - 1.6, -guard / 2), (tsuka, -guard / 2), (tsuka, guard / 2), (tsuka - 1.6, guard / 2))
    else:
        g = a.blob((tsuka - 1.6, -guard / 2 + .8), (tsuka - .7, -guard / 2 - .2), (tsuka + .1, -guard / 2 + .8), (tsuka + .1, guard / 2 - .8), (tsuka - .7, guard / 2 + .2), (tsuka - 1.6, guard / 2 - .8))
    s.fill(g, tsuba, .72 - a.V / guard * .5, line=.6)
    return a


SUMI = ramp('#0a0709 #241a1c #4a3a38 #7a6860')
OKI = ramp('#8a1c08 #f0560e #ffa63a #ffe08c')
SHIO = ramp('#0a2230 #1e5a78 #3e94ac #a8e6ea')
AWA = ramp('#5aa6b8 #a8e2e8 #e6fbfa #ffffff')
WAKABA = ramp('#1e3a30 #4c8a72 #8cc4aa #e2f8ea')
YORU = ramp('#16163a #3a3c78 #6a6eb0 #c4c8f6')
INA = ramp('#6a56e0 #b8acff #f2ecc0 #fffff0')
IWA = ramp('#1e1a18 #5a5048 #8e8272 #c8bca6')
KOKE = ramp('#1e3418 #466a2c #76a040 #b8d670')


@item
def okibi():
    s = Sprite()
    a = ken(s, (2.4, 29.6), 27.2, 3.4, 1.7, 10.2, ramp('#1c0a08 #5a2016 #94442c #d08a62'), SUMI, R.STEEL, OKI, tw=2.7, guard=6.8, tsuba=SUMI, hab=R.COPPER, wave=1.25, hi=.28)
    s.dots([tuple(int(q) for q in a.p(5.2, -.1))], '#ffa63a')
    s.dots([tuple(int(q) for q in a.p(9.2, v)) for v in (-2.3, 0, 2.3)], '#f0560e')
    s.dots([tuple(int(q) for q in a.p(u, v)) for u, v in ((17, -.7), (23.4, -1.0), (30, -1.2))], '#e24a0c')
    return s.edge()


@item
def wasurejio():
    s = Sprite()
    a = ken(s, (7.0, 25.0), 18.0, 3.9, 1.0, 8.4, ramp('#12343c #2e7c84 #5cb0b2 #c2ece6'), SHIO, AWA, None, tw=2.9, guard=6.6, tsuba=R.STEEL, hab=R.STEEL, wave=1.1)
    s.fill(K.disc(a.p(-.6), 1.9), ramp('#8c6a5e #d8b09c #f4dccb #ffffff'), ball(a.p(-.6), 2.0, spec=.4), line=.45)
    # 珊瑚の玉
    s.fill(K.Ribbon([a.p(-.6, .8), (6.6, 29.2)], .8).mask, SHIO, .4, line=0)
    s.fill(K.disc((6.6, 29.0), 1.35), ramp('#7a1c18 #dc5a48 #f48a74 #ffd0c0'), ball((6.6, 29.0), 1.5, spec=.6), line=.4)
    return s.edge()


@item
def nowaki():
    s = Sprite()
    a = Axis((1.4, 30.6), 45)
    r = a.rib(0, 20.4, 2.3)
    s.fill(r.mask, R.WOOD, cyl(-r.v, .42) * .86 + .12, line=.5)
    for u, L in ((5.0, 6.6), (14.6, 5.2)):
        w = a.rib(u, u + L, 2.9)
        s.fill(w.mask, WAKABA, cyl(-a.V / 1.7, .45) * .7 + .24 * (np.floor(a.U * .9 + a.V * .5) % 2), line=.45)
    s.fill(a.rib(-.4, 1.6, 2.7).mask, ramp('#1c2e28 #4c7464 #80a890 #bee0c8'), .6, line=.4)
    m = a.blob((21.0, -1.7, 1), (27.0, -2.0), (32.0, -3.2), (39.6, -7.4, 1), (38.4, -1.6), (33.6, 1.9), (27.4, 2.1), (21.0, 1.7, 1))
    s.fill(m, WAKABA, np.where(a.V > .3 - (a.U - 25) * .26, .97, np.where(a.V < -1.3 - np.maximum(0, a.U - 29) * .42, .84, .42)), line=.5)
    for u, v in ((25.2, -.7), (29.2, -1.0), (33.2, -2.1)):       # 風穴
        s.fill(K.both(a.blob((u - 1.3, v + .3), (u, v - .75), (u + 1.5, v - .2), (u, v + .6)), m), SUMI, .10, inside=True)
    s.fill(a.blob((20.0, -3.0), (20.7, -3.3), (21.3, -3.0), (21.3, 3.0), (20.7, 3.3), (20.0, 3.0)), ramp('#1c2e28 #4c7464 #80a890 #bee0c8'), .66, line=.5)
    s.fill(K.Ribbon([a.p(20.0, 1.4), (19.4, 20.6), (16.8, 24.0), (18.6, 28.6)], [1.4, 2.6, 2.6, 1.4]).mask, ramp('#3e7a66 #7ec0a4 #b4e2cc #f4fff8'), .60 + .2 * np.sin(YY * 1.4), line=.5)
    return s.edge()


@item
def yukiokoshi():
    s = Sprite()
    saw = lambda u: sum(.95 * np.clip((u - q) / .8, 0, 1) - .75 * np.clip((u - q - .8) / 5.2, 0, 1) for q in (7.0, 13.4, 19.6))
    a = ken(s, (2.8, 29.2), 26.4, 3.4, 0, 9.8, ramp('#6a6e90 #a8aeca #d6dcee #ffffff'), YORU, R.STEEL, INA, tw=2.7, guard=9.4, square=True, tsuba=YORU, hab=R.STEEL, mune=saw, wave=1.7, hi=.45)
    s.dots([tuple(int(q) for q in a.p(9.0, v)) for v in (-3.4, 3.4)], '#b8acff')
    # 紙垂
    for i, (x, y) in enumerate(((3.6, 28.8), (5.2, 30.2))):
        s.fill(K.poly([(x, y - .2), (x + 2.2, y - .2), (x + 2.2, y + 1.5), (x, y + 1.5)]), R.WASHI, .82, line=.4)
    return s.edge()


@item
def yamanemuri():
    s = Sprite()
    a = ken(s, (1.7, 30.3), 26.8, 5.0, 1.8, 11.6, ramp('#141a0e #38481f #66803c #a4b878'), IWA, R.STEEL, None, tw=3.1, guard=8.2, tsuba=IWA, hab=R.DARKSTEEL, wave=.62, kissaki=4.4)
    end = 11.6
    us = np.linspace(end, 38, 30)
    s.fill(K.Ribbon([a.p(u, 1.8 * 4 * ((u - end) / 26.8) * (1 - (u - end) / 26.8) - 1.8 * .4 * (u - end) / 26.8 - 2.2 + .35 * np.sin(u * 1.7)) for u in us], 1.7).mask, KOKE, .55 + .25 * np.sin(a.U * 2.1), inside=True, thr=.35)
    for u in (14.6, 16.4):                                      # 注連
        s.fill(a.rib(u - .8, u + .8, 5.9).mask, ramp('#5a4420 #a8863e #d8bc74 #fff0b8'), .55 + .3 * np.sin(a.V * 3 + a.U * 2), line=.45)
    s.fill(K.Ribbon([a.p(15.4, 2.8), (17.6, 23.6), (17.2, 27.0)], [1.3, 1.2, 2.2]).mask, ramp('#5a4420 #a8863e #d8bc74 #fff0b8'), .62, line=.45)
    return s.edge()
