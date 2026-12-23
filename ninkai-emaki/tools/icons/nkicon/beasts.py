"""獣・鳥・龍・魚。頭は横顔で右向き、原点=頭の中心、幅およそ 36 画素。

配色はランプで渡す。同じ龍の頭を炎・水・樹で使い回せるが、たてがみ・髭・牙など属性ごとの差は必ず足すこと。
"""
import math
import numpy as np
from .core import (S, XX, YY, Layer, Ribbon, arc, blob, both, cut, disc, dist_in, grow, half, hexrgb, inflate, move, noise, oval, poly, ramp, union, curve)
from . import palette as P
from .energy import lick, zig


def _T(at, rot, scale, flip):
    return lambda p: move(p, at, rot, scale, flip)


def _shape(l, p, rmp, r, line, bias=0., grain=.0, gang=0, amb=.1, k=.9, seed=0):
    m = blob(p)
    l.fill(m, rmp, np.clip(inflate(m, r, .5, amb=amb) * k + bias, 0, .99), line=line, grain=grain, gang=gang, gseed=seed)
    return m


def eye(l, c, r, rmp, ang=0, slit=True, white=None, line=.7, open_=.62, ink='#120810'):
    """獣の目: 吊り上がった杏形、縦の瞳、左上の光。rmp は虹彩のランプ(暗→明)。"""
    a = math.radians(ang)
    p = [(-r, .1 * r, 1), (-.3 * r, -open_ * r), (.45 * r, -open_ * .8 * r), (r, -.2 * r, 1), (.3 * r, open_ * .8 * r), (-.4 * r, open_ * .7 * r)]
    m = blob(move(p, c, ang))
    l.fill(m, white if white is not None else rmp, .74 if white is None else .8, line=line, ink=ink)
    if white is not None:
        l.fill(both(m, disc(c, r * .62)), rmp, .45 + .5 * (YY > c[1]))
    if slit:
        l.fill(both(m, oval(c, max(r * .2, .55), r * .62, ang)), ramp(ink), .1, thr=.4)
    else:
        l.fill(both(m, disc(c, r * .3)), ramp(ink), .1, thr=.4)
    if r > 1.8:
        l.fill(disc((c[0] - r * .32, c[1] - r * .3), max(.55, r * .2)), ramp('#ffffff'), .9, thr=.35)
    return m


def fang(l, base, tip, w, rmp=P.BONE, line=.5):
    b, t = np.array(base, float), np.array(tip, float)
    d = t - b
    q = np.array([-d[1], d[0]]) / (np.linalg.norm(d) + 1e-6)
    m = Ribbon([tuple(b), tuple((b + t) / 2 + q * w * .12), tuple(t)], [w, w * .8, .3]).mask
    l.fill(m, rmp, .86, line=line, thr=.42)


# ================================================================ 龍
def dragon_head(l, at=(32, 32), scale=1., rot=0, flip=False, rmp=P.FIRE, horn=P.BONE, eye_c=('#ffd040', '#fffbe0'), mouth=P.RED, mane=None, line=.8,
                bias=0., jaw=0., whisk=True, teeth=P.BONE, neck=True, scales=True):
    """角・髭・たてがみのある東洋の龍(口を開けた横顔)。jaw=顎をさらに開く角度。戻り値: 口の奥・目の位置。"""
    T = _T(at, rot, scale, flip)
    s = scale
    mane = rmp if mane is None else mane
    J = lambda p: T(move(p, (-3, 4.5), jaw, 1, False, (-3, 4.5)))
    # 首の後ろの毛
    for i, (x, y, a, L, w) in enumerate([(-10, 9, 158, 19, 6.4), (-11, 4, 176, 22, 7), (-11, -1, 192, 22, 7), (-9, -5, 208, 19, 6)]):
        r_ = math.radians(a)
        d = np.array([math.cos(r_), math.sin(r_)])
        q = np.array([-d[1], d[0]])
        b = np.array([x, y])
        p = [tuple(b), tuple(b + d * L * .45 + q * 2.6), tuple(b + d * L * .8 + q * .4), tuple(b + d * L - q * 3.4)]
        R = Ribbon(T(p), lambda u, w=w: max(w * s * lick(u), .3))
        l.fill(R.mask, mane, np.clip(.62 - .34 * R.u - .2 * R.v + bias, 0, .99), line=line)
    # 奥の角
    for k, (dx, dy, b) in enumerate([(3.4, -.6, -.22), (0, 0, 0)]):
        R = Ribbon(T([(-6 + dx, -9 + dy), (-13 + dx, -14.6 + dy), (-19 + dx, -16 + dy), (-25 + dx, -22.5 + dy)]), [5 * s, 4.2 * s, 3 * s, .4])
        t = .66 - .28 * R.v + b - .2 * ((R.s / (3.2 * s)) % 1 < .22)
        l.fill(R.mask, horn, np.clip(t, 0, .99), line=line)
        R = Ribbon(T([(-13 + dx, -14 + dy), (-15 + dx, -19 + dy), (-14 + dx, -23.4 + dy)]), [2.8 * s, 2.2 * s, .4])
        l.fill(R.mask, horn, np.clip(.62 + b, 0, .99), line=line * .8)
    # 下顎
    jw = _shape(l, J([(-9, 5), (-2, 6, 1), (4, 9.4), (10, 10.6), (15.4, 8.2), (17.4, 9.4, 1), (15, 13.4), (8, 15.6), (-1, 15), (-9, 12)]), rmp, 4 * s, line, bias - .1)
    for x, y, a in ((2, 15, 150), (-3, 14.6, 140), (6, 15.4, 120)):
        r_ = math.radians(a - 30)
        R = Ribbon(J([(x, y - 1), (x + math.cos(r_) * 4, y + math.sin(r_) * 4), (x + math.cos(r_ + .5) * 8, y + math.sin(r_ + .5) * 8)]), [3 * s, 2.2 * s, .3])
        l.fill(R.mask, mane, .55 + bias, line=line * .7)
    # 口の中
    ms = poly(T([(-5, 3), (4, 1), (13, 1)]) + J([(13.6, 9), (6, 10.4), (-4, 8)]))
    l.fill(ms, mouth, grad_like(T, s))
    tg = Ribbon(J([(-2, 8.2), (5, 7.6), (10.6, 6.4), (13, 3.8)]), [4 * s, 3.4 * s, 2.4 * s, .4])
    l.fill(tg.mask, mouth, .86, line=.5)
    for x, y, L in ((13.4, 9, 5.2), (9.6, 10.2, 3), (6, 9.8, 2.6)):
        q = J([(x, y + .6), (x - .4, y - L)])
        fang(l, q[0], q[1], 2.3 * s, teeth)
    # 上顎・頭
    up = _shape(l, T([(-14, 8), (-13, -3), (-9, -9), (-3, -11.4), (2.4, -9), (7, -6.4), (11.6, -8.6), (16.2, -8), (19, -4), (18.4, .4), (16, 2.6, 1), (11, 1), (4.4, 1.8), (-.6, 4.4), (-4, 8), (-8, 11)]),
                rmp, 5.5 * s, line, bias, amb=.12)
    for x, y, L in ((15.6, 1.4, 6.4), (11.6, .6, 3.4), (8, .8, 3), (4.8, 1.6, 2.6)):
        q = T([(x, y - .6), (x - .3, y + L)])
        fang(l, q[0], q[1], 2.5 * s, teeth)
    if scales:
        for x, y in ((-10, 2), (-8, 5.4), (-6.4, .8), (-11.4, 6)):
            R = Ribbon(T(arc((x, y), 1.9, -60, 120, 12)), .7 * s)
            l.fill(R.mask, rmp, .2 + bias, thr=.4)
    # 鼻・眉・頬のひれ
    l.fill(oval(T([(15.6, -5)])[0], 1.3 * s, .9 * s, rot), rmp, .04, thr=.4)
    l.fill(Ribbon(T([(12.6, -6.8), (15.4, -7.4), (17.6, -5.4)]), 1.1 * s).mask, rmp, .95 + bias, thr=.42)
    l.fill(Ribbon(T([(3, .2), (9, -1.8), (15, -1.6)]), .8 * s).mask, rmp, .24 + bias, thr=.42)
    ec = T([(1.4, -4.4)])[0]
    ea = rot + (-14 if not flip else 14)
    l.fill(oval(ec, 4.2 * s, 2.8 * s, ea), rmp, .08)
    eye(l, ec, 3.0 * s, ramp(*eye_c), ea if not flip else 180 + ea)
    R = Ribbon(T([(7, -5.2), (2, -8.6), (-4, -9.4), (-9, -13)]), [1.6 * s, 3.6 * s, 3.2 * s, .4])
    l.fill(R.mask, mane, np.clip(.86 - .1 * R.u - .2 * R.v + bias, 0, .99), line=line * .8)
    for k in range(3):
        a = 150 + k * 22
        r_ = math.radians(a)
        b = np.array([-8, 3 + k * 2.4])
        R = Ribbon(T([tuple(b), tuple(b + np.array([math.cos(r_), math.sin(r_)]) * 5 + [0, 1]), tuple(b + np.array([math.cos(r_), math.sin(r_)]) * 9.5)]), [3.6 * s, 2.8 * s, .3])
        l.fill(R.mask, mane, np.clip(.8 - .4 * R.u + bias, 0, .99), line=line * .8)
    if whisk:
        for p in ([(17, -1), (22, -1.6), (25.4, -7), (23, -12.6)], [(15.6, 1.2), (21, 4), (26, 2.6), (29, 6)]):
            R = Ribbon(T(p), [2.2 * s, 1.7 * s, 1.2 * s, .4])
            l.fill(R.mask, mane, .88 + bias, line=line * .7, thr=.4)
    return dict(mouth=T([(6, 5)])[0], front=T([(19, 5)])[0], eye=ec)


def grad_like(T, s):
    c = T([(12, 5)])[0]
    d = np.sqrt((XX - c[0]) ** 2 + (YY - c[1]) ** 2)
    return np.clip(.08 + .34 * (1 - d / (18 * s)), 0, .5)


def scaled_body(l, p, w, rmp, line=.8, belly=None, bias=0., pitch=4.4, fin=None, side=1, rows=3, seed=0):
    """龍・蛇の胴。鱗の列と腹板、背びれ付き。p=背骨の点列、side=腹のある側(+1 は進む向きの右手側)。"""
    r = Ribbon(p, w)
    mw = float(np.max(r.wd))
    if fin is not None:
        n = max(2, int(r.length / (mw * .62)))
        for i in range(n):
            u = (i + .5) / n
            c, t, wd = r.at(u)
            q = np.array([-t[1], t[0]]) * -side
            b = np.array(c) + q * wd * .36
            e = b + q * wd * .52 + np.array(t) * wd * .42
            l.fill(Ribbon([tuple(b), tuple((b + e) / 2 + q * wd * .08), tuple(e)], [wd * .56, wd * .36, .3]).mask, fin, .66 + bias, line=line * .8, thr=.42)
    v = r.v * side
    t = inflate(r.mask, mw * .5, .4) * .74 + .04 + bias
    l.fill(r.mask, rmp, np.clip(t, 0, .99), line=line)
    # 鱗: 互い違いの弧の影と、その内側の照り
    f = (v + 1) / 1.45 * rows
    row = np.floor(f)
    q = (r.s / pitch + .5 * (row % 2)) % 1 - .5
    g = f % 1 - .5
    e = q + g * g * 1.3
    back = r.mask * (v < .45)
    l.fill(back * (np.abs(e - .22) < .13), rmp, np.clip(t - .24, 0, .99), thr=.5)
    l.fill(back * (np.abs(e + .10) < .10) * (np.abs(g) < .3), rmp, np.clip(t + .17, 0, .99), thr=.5)
    if belly is not None:
        bm = r.mask * (v > .45)
        l.fill(bm, belly, np.clip(.50 + .32 * t - .30 * ((r.s / pitch) % 1 < .22), 0, .99), thr=.45)
    return r


# ================================================================ 蛇
def snake_head(l, at=(32, 32), scale=1., rot=0, flip=False, rmp=P.FIRE, eye_c=('#ffd040', '#fffbe0'), mouth=P.RED, line=.8, bias=0., open_=1., tongue=True, teeth=P.BONE):
    """牙をむく蛇の横顔(右向き)。"""
    T = _T(at, rot, scale, flip)
    s = scale
    J = lambda p: T(move(p, (-5, 3), 0, 1, False, (-5, 3)))
    o = open_
    _shape(l, J([(-13, 2), (-6, 3, 1), (2, 5 + 3 * o), (9, 7 + 5 * o), (13, 7.6 + 5.6 * o), (11, 11 + 5.4 * o), (3, 11 + 3.4 * o), (-7, 9.6), (-14, 8)]), rmp, 3.6 * s, line, bias - .08)
    m = poly(T([(-6, 3), (4, -.4), (13.4, 1.4)]) + J([(12.6, 8 + 5.4 * o), (4, 6 + 3.4 * o)]))
    l.fill(m, mouth, .3 + .25 * (YY > at[1] + 5 * s))
    if tongue:
        R = Ribbon(T([(1, 7 + 2 * o), (9, 6 + 2 * o), (15, 5 + 2 * o), (19, 7.4 + 2 * o)]), [2 * s, 1.6 * s, 1.3 * s, .7 * s])
        l.fill(R.mask, mouth, .75, line=.5)
        l.fill(Ribbon(T([(14.4, 5 + 2 * o), (18, 3.6 + 2 * o), (20.6, 1 + 2 * o)]), [1.3 * s, .9 * s, .4]).mask, mouth, .75, line=.5, thr=.4)
    _shape(l, T([(-15, 4), (-14.6, -5), (-9, -9.4), (-2, -9.8), (5, -7.6), (11, -5), (15, -1.8), (14.6, 1.6), (12, 2.8, 1), (5, .8), (-3, 3.2), (-9, 7)]), rmp, 5 * s, line, bias, amb=.12)
    for x, y, L in ((12, 1.8, 7.4), (8.6, 1.2, 4.2)):
        q = T([(x, y - .8), (x - 1.8, y + L)])
        fang(l, q[0], q[1], 2.1 * s, teeth)
    for x, y in ((-10, -2), (-7, -5.6), (-6.6, 1.4), (-11, 2), (-3.6, -7)):
        R = Ribbon(T(arc((x, y), 1.8, -70, 110, 10)), .65 * s)
        l.fill(R.mask, rmp, .22 + bias, thr=.4)
    l.fill(oval(T([(12.4, -2.4)])[0], 1.1 * s, .65 * s, rot + (20 if not flip else -20)), rmp, .05, thr=.4)
    ec = T([(2.4, -3.6)])[0]
    ea = rot + (18 if not flip else -18)
    l.fill(oval(ec, 4 * s, 2.7 * s, ea), rmp, .1)
    eye(l, ec, 2.9 * s, ramp(*eye_c), ea if not flip else 180 + ea)
    R = Ribbon(T([(-3, -7.4), (2, -6.8), (7.4, -3.6)]), [1 * s, 2.4 * s, 1 * s])
    l.fill(R.mask, rmp, .84 + bias, line=line * .7)
    return dict(eye=ec, mouth=T([(4, 5)])[0])


# ================================================================ 狼・狐
def wolf_head(l, at=(32, 32), scale=1., rot=0, flip=False, rmp=P.FURW, eye_c=('#f0b030', '#fff4b0'), mouth=P.RED, line=.8, bias=0., spikes=1., nose=P.INK, teeth=P.BONE, fox=False):
    """唸る狼の横顔(右向き)。spikes でたてがみの逆立ち。fox=True で細い鼻先と大きな耳の狐。"""
    T = _T(at, rot, scale, flip)
    s = scale
    for i, (x, y, a, L, w) in enumerate([(-6, 12, 122, 14, 7), (-9, 8, 146, 17, 7.6), (-10, 3, 166, 19, 8), (-10, -2, 186, 19, 8), (-8, -6, 206, 17, 7)]):
        r_ = math.radians(a)
        d = np.array([math.cos(r_), math.sin(r_)])
        q = np.array([-d[1], d[0]])
        b = np.array([x, y])
        L = L * spikes
        R = Ribbon(T([tuple(b), tuple(b + d * L * .5 + q * 1.4), tuple(b + d * L - q * 1.6)]), lambda u, w=w: max(w * s * (1 - u) ** .8, .3))
        l.fill(R.mask, rmp, np.clip(.60 - .30 * R.u - .2 * R.v + bias, 0, .99), line=line)
    eh = 1.22 if fox else 1.
    for dx, dy, b in ((6.4 if fox else 5, -.4, -.24), (0, 0, 0)):
        e = [(-9 - fox + dx, -5 + dy, 1), (-9.4 - fox * 2 + dx, -13 * eh + dy), (-6.6 - fox * 2 + dx, -19 * eh + dy, 1), (-1.2 + dx, -13 * eh + dy), (.6 + fox + dx, -7 + dy, 1)]
        _shape(l, T(e), rmp, 3 * s, line, bias + b)
        l.fill(blob(T([(-6.6 - fox + dx, -8 + dy, 1), (-6.8 - fox * 1.6 + dx, -13 * eh + dy), (-5.4 - fox * 1.6 + dx, -16 * eh + dy, 1), (-2.4 + dx, -12 * eh + dy), (-1.6 + dx, -8 + dy, 1)])), rmp, .16 + bias)
    L = 3.2 if fox else 0
    # 下顎
    _shape(l, T([(-7, 5), (0, 6, 1), (6, 8.2), (11.4 + L, 9.6), (13.6 + L, 9.2, 1), (12 + L, 12.6), (5, 13.4), (-3, 13), (-8, 11)]), rmp, 3 * s, line, bias - .1)
    l.fill(poly(T([(-3, 4), (5, 2.6), (15 + L, 2), (13 + L, 9.8), (5, 9.4), (-1, 7.6)])), mouth, .26)
    l.fill(Ribbon(T([(0, 8), (6, 8), (11 + L, 6.6)]), [3 * s, 2.6 * s, 1 * s]).mask, mouth, .82, line=.4)
    for x, y, k in ((11.6 + L, 9.6, 4.4), (8.4, 9.2, 2.4), (5.4, 8.8, 2.2)):
        q = T([(x, y + .4), (x + .2, y - k)])
        fang(l, q[0], q[1], 1.9 * s, teeth)
    sn = .8 if fox else 0
    _shape(l, T([(-13, 9), (-13, -1), (-8.4, -8), (-2, -9.6), (3.4, -7), (8 + L * .6, -3.8 + sn), (14 + L, -3 + sn), (17 + L, -1.2 + sn), (16.4 + L, 2), (12 + L, 3.6), (6, 3.4), (1, 5.4), (-3, 9.4), (-8, 13)]), rmp, 5 * s, line, bias, amb=.12)
    # 頬の毛・口まわりの明るい毛
    for x, y, a, k in ((-3, 6, 128, 8), (-5.6, 3, 150, 8.6), (-7, -.6, 168, 8)):
        r_ = math.radians(a)
        R = Ribbon(T([(x, y), (x + math.cos(r_) * k, y + math.sin(r_) * k)]), [4 * s, .3])
        l.fill(R.mask, rmp, np.clip(.92 - .3 * R.u + bias, 0, .99), line=line * .6)
    l.fill(blob(T([(6, 1), (12 + L, .6), (15.6 + L, 1.4), (12 + L, 3.4), (6, 3.2), (2.6, 4.4)])), rmp, .93 + bias)
    for x, y, k in ((13.8 + L, 2.6, 5.2), (10, 3, 2.8), (7, 3, 2.4), (4.2, 3.6, 2)):
        q = T([(x, y - .6), (x - .2, y + k)])
        fang(l, q[0], q[1], 2 * s, teeth)
    l.fill(oval(T([(16.4 + L, -1 + sn)])[0], 2 * s, 1.6 * s, rot), nose, .5, line=.4)
    for k in range(2):
        l.fill(Ribbon(T([(7 + k * 2.6 + L * .5, -2.4 + sn), (8.4 + k * 2.6 + L * .5, -.2), (7.6 + k * 2.6 + L * .5, 1)]), .7 * s).mask, rmp, .3 + bias, thr=.42)
    ec = T([(1.8, -2.6)])[0]
    ea = rot + (16 if not flip else -16)
    l.fill(oval(ec, 3.7 * s, 2.4 * s, ea), rmp, .06)
    eye(l, ec, 2.7 * s, ramp(*eye_c), ea if not flip else 180 + ea, slit=fox)
    R = Ribbon(T([(-3.4, -5.6), (1.6, -5.4), (6, -2)]), [1 * s, 2.3 * s, .8 * s])
    l.fill(R.mask, rmp, .9 + bias, line=line * .6)
    return dict(eye=ec, mouth=T([(8, 6)])[0], nose=T([(17, -1)])[0])


def fox_head(l, **k):
    k.setdefault('rmp', P.FURW)
    return wolf_head(l, fox=True, **k)


# ================================================================ 鳥
def hawk_head(l, at=(32, 32), scale=1., rot=0, flip=False, rmp=P.WOOD, breast=P.BONE, beak=P.GOLD, eye_c=('#e08a10', '#ffe060'), line=.8, bias=0., crow=False, open_=.0):
    """猛禽の横顔(右向き)。crow=True で直線的な嘴の鴉。"""
    T = _T(at, rot, scale, flip)
    s = scale
    for i, (x, y, a, L, w) in enumerate([(-4, 10, 112, 14, 9), (-8, 7, 136, 17, 9), (-10, 2, 158, 18, 8.6), (-10, -3, 180, 17, 8), (-8, -7, 202, 14, 6.6)]):
        r_ = math.radians(a)
        d = np.array([math.cos(r_), math.sin(r_)])
        q = np.array([-d[1], d[0]])
        b = np.array([x, y])
        R = Ribbon(T([tuple(b), tuple(b + d * L * .5 + q), tuple(b + d * L - q * 1.2)]), lambda u, w=w: max(w * s * (1 - u ** 1.6) ** .8, .3))
        l.fill(R.mask, rmp, np.clip(.56 - .25 * R.u - .2 * R.v + bias, 0, .99), line=line)
    if crow:
        bl = [(6, 2.4, 1), (12, 3.4 + open_ * 2), (20, 5.4 + open_ * 5, 1), (12, 6.4 + open_ * 3), (5, 6.2)]
        bu = [(5, -4.4), (11, -4.4), (17.4, -1.8), (22.4, 3.2, 1), (16, 2.8), (9, 2.6), (4, 3.4)]
    else:
        bl = [(5, 3, 1), (10, 3.8 + open_ * 2), (14.6, 5 + open_ * 4, 1), (11, 7.4 + open_ * 3), (5, 7)]
        bu = [(4.6, -5), (10, -6), (15.6, -3.6), (18.4, 1.6), (17, 8, 1), (14.6, 4.6), (10.6, 3), (4, 3.6)]
    _shape(l, T(bl), beak, 2.4 * s, line, -.12)
    if open_:
        l.fill(poly(T([(3, 2.6), (13, 3), (13, 4 + open_ * 3), (4, 6)])), P.RED, .4)
    hd = _shape(l, T([(-13, 6), (-12.6, -4), (-7, -10), (0, -11), (5.4, -7.6), (7.4, -2), (6, 5), (2.4, 10.4), (-4, 13), (-10, 11)]), rmp, 6 * s, line, bias, amb=.12)
    if breast is not None:
        l.fill(both(hd, blob(T([(5, 2), (2, 1.6), (-3, 4), (-6, 9), (-4, 14), (3, 11), (7, 5)]))), breast, .7 + .1 * noise(3, 3))
        for k in range(4):
            x, y = [(-1, 6), (1.6, 8.6), (-3, 9.6), (2.4, 5)][k]
            l.fill(Ribbon(T([(x, y), (x - 1.4, y + 2)]), 1.2 * s).mask, rmp, .3, thr=.42)
    _shape(l, T(bu), beak, 3.4 * s, line * .8, .06)
    l.fill(oval(T([(8.4, -2.6)])[0], 1.1 * s, .7 * s), beak, .02, thr=.4)
    ec = T([(1.4, -3.2)])[0]
    ea = rot + (16 if not flip else -16)
    l.fill(oval(ec, 4.1 * s, 3 * s, ea), rmp, .06)
    eye(l, ec, 2.9 * s, ramp(*eye_c), ea if not flip else 180 + ea, slit=False, open_=.8)
    R = Ribbon(T([(-5, -6.6), (1, -6.8), (6.4, -3)]), [1 * s, 2.8 * s, 1 * s])
    l.fill(R.mask, rmp, .86 + bias, line=line * .7)
    return dict(eye=ec, beak=T([(17, 3)])[0])


def crow_head(l, **k):
    k.setdefault('rmp', ramp('#0b0a16 #17162a #262644 #3c3e66 #5c6494 #8e9cc8'))
    k.setdefault('beak', P.CLOTH)
    k.setdefault('eye_c', ('#c02020', '#ff9070'))
    return hawk_head(l, crow=True, breast=None, **k)


def feather(l, base, tip, w, rmp, bend=.12, line=.7, bias=0., barb=True, tipc=None):
    """羽根 1 枚。軸を境に明暗が割れ、先は丸く尖る。tipc=先端の色ランプ。"""
    b, t = np.array(base, float), np.array(tip, float)
    d = t - b
    q = np.array([-d[1], d[0]])
    p = [tuple(b), tuple(b + d * .55 + q * bend), tuple(t)]
    r = Ribbon(p, lambda u: max(w * (.45 + .55 * min(u * 2., 1)) * (1 - max(u - .62, 0) / .38) ** .55, .4))
    s = 1 if q @ np.array([-.6, -.75]) > 0 else -1
    t_ = .58 + .15 * np.sign(r.v) * s - .10 * r.u + bias
    if barb:
        t_ = t_ - .12 * (((r.s + np.abs(r.v) * 2.4) / 5.2) % 1 < .2) * (r.u > .45)
    l.fill(r.mask, rmp, np.clip(t_, 0, .99), line=line)
    if tipc is not None:
        l.fill(r.mask * (r.u + np.abs(r.v) * .06 > .74), tipc, np.clip(t_, 0, .99))
    return r


def wing(l, root, ang, span, rmp, n=7, sweep=70, line=.7, flip=False, bias=0., w=None, curl=.10, tipc=None, rows=(1., .66, .42)):
    """広げた翼。root=付け根、ang=前縁の向き(度)、sweep=羽根が開く角度、flip で鏡写し。

    風切羽・雨覆・小雨覆の 3 列(rows=長さの比)。羽根は太く、数を絞るほど遠目に効く。
    """
    w = w or span * .26
    sg = -1 if flip else 1
    lead = np.array([math.cos(math.radians(ang)), math.sin(math.radians(ang))])
    R0 = np.array(root, float)
    for j, k_len in enumerate(rows):
        m = max(3, n - j * 2)
        for i in range(m - 1, -1, -1):
            k = i / (m - 1)
            a = math.radians(ang + sg * sweep * k ** .9)
            L = span * k_len * (1 - .36 * k ** 1.3)
            b = R0 + lead * span * k_len * .42 * (1 - k)
            e = R0 + lead * span * .10 * (1 - k) + np.array([math.cos(a), math.sin(a)]) * L
            feather(l, b, e, w * (1 - .12 * j), rmp, -curl * sg, line * (1 - .12 * j), bias - .10 * k + .13 * j, barb=j == 0, tipc=tipc if j == 0 else None)
    e = R0 + lead * span * .72
    up = np.array([lead[1], -lead[0]]) * sg
    r = Ribbon([tuple(R0), tuple((R0 + e) / 2 + up * span * .05), tuple(e)], [w * .8, w * .62, .5])
    l.fill(r.mask, rmp, np.clip(.93 + bias - .12 * r.u, 0, .99), line=line * .7)


# ================================================================ 蝦蟇・鯱
def toad_head(l, at=(32, 34), scale=1., rmp=P.EARTH, belly=P.BONE, line=.8, bias=0., eye_c=('#d88010', '#ffe070')):
    """正面を向いた大蝦蟇。横長の口と飛び出した目、いぼ。"""
    T = _T(at, 0, scale, False)
    s = scale
    bd = _shape(l, T([(-21, 12), (-19, 1), (-14, -6), (-6, -9), (0, -9.4), (6, -9), (14, -6), (19, 1), (21, 12), (15, 19), (0, 21), (-15, 19)]), rmp, 8 * s, line, bias)
    l.fill(blob(T([(-16, 10), (-8, 7.6), (0, 8.4), (8, 7.6), (16, 10), (12, 18.4), (0, 21), (-12, 18.4)])), belly, .6 - .3 * grad_like(T, s) + .1)
    l.fill(Ribbon(T([(-18.6, 4.4), (-12, 8), (0, 6.6), (12, 8), (18.6, 4.4)]), [1 * s, 2 * s, 2.4 * s, 2 * s, 1 * s]).mask, rmp, .02)
    l.fill(Ribbon(T([(-18, 3), (-12, 6), (0, 4.6), (12, 6), (18, 3)]), 1.1 * s).mask, rmp, .86 + bias, thr=.42)
    ey = []
    for sd in (-1, 1):
        c = T([(sd * 11.4, -9)])[0]
        m = disc(c, 6 * s)
        l.fill(m, rmp, np.clip(inflate(m, 4.6 * s, .4) * .9 + bias, 0, .99), line=line)
        c2 = (c[0] + sd * .4 * s, c[1] - .2 * s)
        eye(l, c2, 4.2 * s, ramp(*eye_c), 0 if sd < 0 else 180, slit=False, open_=.75)
        l.fill(both(disc(c2, 4 * s), oval(c2, 2.4 * s, 1.0 * s)), P.INK, .1, thr=.45)
        l.fill(Ribbon(T([(sd * 5.4, -9.6), (sd * 11, -13.4), (sd * 17, -11)]), [1.4 * s, 2.8 * s, 1.2 * s]).mask, rmp, .8 + bias - (.1 if sd > 0 else 0), line=line * .7)
        l.fill(oval(T([(sd * 2.4, -2.6)])[0], 1 * s, .7 * s), rmp, .05, thr=.4)
        ey.append(c)
    for x, y, r in ((-14, 0, 1.6), (-9, -1.4, 1.2), (13.6, -.4, 1.6), (8.4, 0, 1.1), (0, -6.4, 1.3), (-17, 6, 1.2), (17.4, 5.4, 1.2), (4, -5, .9)):
        m = disc(T([(x, y)])[0], r * s)
        l.fill(m, rmp, inflate(m, r * s, .2) * .6 + .38 + bias, thr=.42)
    return dict(eyes=ey, mouth=T([(0, 7)])[0])


def orca(l, at=(32, 32), scale=1., rot=0, flip=False, rmp=P.DEEP, white=P.FOAM, line=.8, bias=0., open_=True, eye_glow=None):
    """跳ね上がる鯱。頭が右、体長およそ 50。背びれが上。"""
    T = _T(at, rot, scale, flip)
    s = scale
    # 尾
    for p in ([(-20, 5), (-26, 1), (-31, -5), (-33, -9.4)], [(-20, 6), (-26, 9), (-30.4, 14), (-31, 18)]):
        R = Ribbon(T(p), [4 * s, 7 * s, 5 * s, .4])
        l.fill(R.mask, rmp, np.clip(.5 - .3 * R.v + bias, 0, .99), line=line)
    # 背びれ
    _shape(l, T([(-4, -9, 1), (-5.4, -16), (-10, -23.4, 1), (-.6, -20), (5, -13), (7, -9, 1)]), rmp, 3.4 * s, line, bias + .04)
    # 奥の胸びれ
    R = Ribbon(T([(9, 8), (12, 15), (10.4, 21)]), [6 * s, 6 * s, 1 * s])
    l.fill(R.mask, rmp, .2 + bias, line=line)
    body = [(-22, 4), (-15, -2), (-6, -8.6), (4, -11), (14, -9.4), (21, -5), (25, .4), (24, 3, 1), (17, 3.6), (12, 5.6, 1), (17, 8), (21, 8.6, 1), (17, 12), (8, 12.6), (-3, 11.4), (-13, 9), (-21, 7.4)]
    bm = _shape(l, T(body), rmp, 7 * s, line, bias, amb=.08)
    wh = both(bm, blob(T([(-14, 9), (-5, 6.6), (4, 7.6), (12, 6), (17, 7.6), (22, 8.6), (18, 14), (6, 15), (-6, 13)])))
    l.fill(wh, white, inflate(bm, 6 * s, .5) * .6 + .34)
    l.fill(both(bm, blob(T([(-13, 5), (-8, 1.4), (-4, 1.6), (-6, 5), (-11, 7.4)]))), white, .6)
    l.fill(oval(T([(10.6, -4.2)])[0], 4.6 * s, 2.3 * s, rot + (-14 if not flip else 14)), white, .92)
    if open_:
        l.fill(poly(T([(12, 5), (18, 3), (24.4, 2.6), (21.6, 8.4), (16, 8)])), P.RED, .45)
        for x in (16, 18.4, 20.8, 23):
            q = T([(x, 2.6), (x + .1, 5)])
            fang(l, q[0], q[1], 1.5 * s, P.BONE, 0)
        for x in (16, 18.2, 20.2):
            q = T([(x, 8.2), (x + .2, 6.2)])
            fang(l, q[0], q[1], 1.4 * s, P.BONE, 0)
    ec = T([(15.4, -1.2)])[0]
    l.fill(oval(ec, 1.5 * s, 1.1 * s), ramp(eye_glow) if eye_glow else P.INK, .1, thr=.4)
    l.fill(disc((ec[0] - .4 * s, ec[1] - .4 * s), .5 * s), P.FOAM, .99, thr=.3)
    # 手前の胸びれ
    R = Ribbon(T([(4, 8), (3, 15), (-2.6, 21.6)]), [6.4 * s, 7 * s, 1 * s])
    l.fill(R.mask, rmp, np.clip(.56 - .25 * R.v + bias, 0, .99), line=line)
    return dict(eye=ec, mouth=T([(20, 5)])[0])
