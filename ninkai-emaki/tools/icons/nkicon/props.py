"""忍具と小物: 刃・クナイ・手裏剣・鎖・札・巻物・瞳・鏡・布。"""
import math
import numpy as np
from .core import (N, S, XX, YY, TAU, Layer, Ribbon, arc, blob, both, cut, disc, dist_in, grow, half, inflate, move, noise, oval, poly, ramp, streak, union, warp)
from . import palette as P


def blade(l, base, tip, w=5., rmp=P.IRON, curve_=.06, line=.8, edge=True, hamon=True, bias=0.):
    """反りのある刀身。base→tip。刃は曲がりの外側。"""
    b, t = np.array(base, float), np.array(tip, float)
    d = t - b
    q = np.array([-d[1], d[0]])
    p = [tuple(b), tuple(b + d * .5 + q * curve_), tuple(t)]
    r = Ribbon(p, lambda u: w if u < .84 else max(w * max(1 - (u - .84) / .16, 0) ** .8, .3), cap=False)
    s = -1 if curve_ >= 0 else 1
    v = r.v * s
    tn = np.where(v < -.1, .86, .40) + .10 * np.sin(r.s * .35) + bias
    if hamon:
        wv = -.18 + .22 * np.sin(r.s * 1.1) * .5
        tn = np.where((v < wv), .97, tn)
        tn = np.where((v >= wv) & (v < wv + .28), .62, tn)
    l.fill(r.mask, rmp, np.clip(tn, 0, .99), line=line)
    return r


def hilt(l, at, ang, L=16, w=5, wrap=P.NAVY, guard=P.GOLD, line=.8):
    """柄巻きと鍔。at=鍔の位置、ang=柄の伸びる向き。"""
    a = math.radians(ang)
    d = np.array([math.cos(a), math.sin(a)])
    e = np.array(at) + d * L
    r = Ribbon([tuple(at), tuple(e)], w, cap=False)
    t = inflate(r.mask, w * .5, .3) * .8
    x = np.abs(((r.s / (w * .8)) % 1) - .5) * 2
    dia = np.abs(r.v) < (1 - x) * .8
    l.fill(r.mask, wrap, np.clip(t, 0, .99), line=line)
    l.fill(r.mask * dia, P.WASHI, np.clip(t + .1, 0, .99), thr=.5)
    l.fill(Ribbon([tuple(e - d * .8), tuple(e + d * 1.4)], w * 1.1).mask, guard, .7, line=line)
    q = np.array([-d[1], d[0]])
    l.fill(Ribbon([tuple(np.array(at) - q * w * .95), tuple(np.array(at) + q * w * .95)], w * .52).mask, guard, .72 - .02 * (XX - at[0]), line=line)


def kunai(l, at, ang, scale=1., line=.8, wrap=P.BANDAGE):
    """クナイ。at=中心、ang=切っ先の向き。長さおよそ 26。"""
    T = lambda p: move(p, at, ang, scale)
    s = scale
    l.fill(cut(disc(T([(-12.4, 0)])[0], 3 * s), disc(T([(-12.4, 0)])[0], 1.5 * s)), P.IRON, .55, line=line)
    r = Ribbon(T([(-10, 0), (-1, 0)]), 3 * s)
    l.fill(r.mask, wrap, np.clip(.62 - .25 * r.v - .3 * ((r.s / 2.2) % 1 < .3), 0, .99), line=line)
    up = poly(T([(-1.4, 0), (1, -4.2), (15, 0)]))
    lo = poly(T([(-1.4, 0), (1, 4.2), (15, 0)]))
    l.fill(union(up, lo), P.IRON, .4, line=line)
    a = math.radians(ang)
    lit = (math.sin(a) * -.6 + -math.cos(a) * -.75) > 0
    l.fill(up, P.IRON, .86 if lit else .34)
    l.fill(lo, P.IRON, .34 if lit else .86)


def shuriken(l, c, R, rot=0, n=4, rmp=P.IRON, hole=True, line=.8, sweep=.34, bias=0., thin=.30):
    """手裏剣。n=刃の数、sweep=刃のねじれ。各刃は明暗の 2 面。"""
    for i in range(n):
        a = math.radians(rot) + i / n * TAU
        P_ = lambda r, t: (c[0] + math.cos(a + t) * r, c[1] + math.sin(a + t) * r)
        h = TAU / n / 2
        tip = P_(R, sweep)
        f1 = poly([c, P_(R * thin, -h), tip])
        f2 = poly([c, P_(R * thin, h), tip])
        l.fill(union(f1, f2), rmp, .5, line=line)
        lit = math.cos(a) * -.6 + math.sin(a) * -.75
        l.fill(f1, rmp, np.clip(.62 + .3 * lit + bias, .05, .99))
        l.fill(f2, rmp, np.clip(.36 + .2 * lit + bias, .02, .99))
    l.fill(disc(c, R * .27), rmp, inflate(disc(c, R * .27), R * .2, .3) * .8 + bias, line=line * .7)
    if hole:
        l.fill(disc(c, R * .13), rmp, .02, thr=.42)


def chain(l, p, size=4.6, rmp=P.IRON, line=.7, bias=0.):
    """鎖。輪の正面と側面を交互に。"""
    r = Ribbon(p, 1.)
    step = size * 1.18
    n = max(2, int(r.length / step))
    for pas in (1, 0):
        for i in range(n):
            if i % 2 != pas:
                continue
            c, t, _ = r.at((i + .5) / n)
            a = math.degrees(math.atan2(t[1], t[0]))
            if pas == 0:
                m = cut(oval(c, size * .86, size * .56, a), oval(c, size * .46, size * .2, a))
            else:
                m = Ribbon([tuple(np.array(c) - np.array(t) * size * .72), tuple(np.array(c) + np.array(t) * size * .72)], size * .44).mask
            l.fill(m, rmp, np.clip(inflate(m, size * .2, .2) * .85 + bias, 0, .99), line=line, thr=.45)


def talisman(l, at, ang=0, w=14, h=26, rmp=P.WASHI, ink=P.RED, glyph=None, line=.9, curl=.0, border=True, bias=0., glow=False):
    """封じ札。glyph は f(T, s) → 図形(札の中央に朱か墨で刷る)。無ければ抽象の封の式。"""
    def T(p):
        q = []
        for x, y, *k in p:
            q.append((x * w / 2 + curl * math.sin((y + 1) * 1.6) * 3, y * h / 2, *k))
        return move(q, at, ang)
    m = blob(T([(-1, -1, 1), (0, -1.02), (1, -1, 1), (1.02, 0), (1, 1, 1), (0, 1.03), (-1, 1, 1), (-1.02, 0)]))
    a = math.radians(ang)
    u = ((XX - at[0]) * math.cos(a) + (YY - at[1]) * math.sin(a)) / w
    v = (-(XX - at[0]) * math.sin(a) + (YY - at[1]) * math.cos(a)) / h
    t = .74 - .16 * u - .16 * v + .10 * (streak(ang + 90, 14, 1.4, 5) - .5) + bias
    l.fill(m, rmp, np.clip(t, 0, .99), line=line)
    if border:
        k = .80
        fr = cut(blob(T([(-k, -.90, 1), (k, -.90, 1), (k, .90, 1), (-k, .90, 1)])), blob(T([(-k + .16, -.90 + .09, 1), (k - .16, -.90 + .09, 1), (k - .16, .90 - .09, 1), (-k + .16, .90 - .09, 1)])))
        l.fill(fr, ink, .5, thr=.42)
    g = glyph(T, min(w, h) / 14) if glyph else seal_sign(T, min(w, h) / 14)
    l.fill(g, ink, .62 if not glow else .95, thr=.42)
    return m


def seal_sign(T, s):
    """本作の封の式: 天地の太い棒、二重の菱、四隅の点。文字でも人形でもない幾何の意匠。"""
    dia = lambda k, w: Ribbon(T([(0, -.46 * k, 1), (.56 * k, 0, 1), (0, .46 * k, 1), (-.56 * k, 0, 1), (0, -.46 * k, 1)]), w * s).mask
    return union(dia(1, 1.5), blob(T([(0, -.18, 1), (.22, 0, 1), (0, .18, 1), (-.22, 0, 1)])),
                 Ribbon(T([(-.52, -.68), (.52, -.70)]), [1.9 * s, 1.5 * s, 1.0 * s]).mask, Ribbon(T([(-.52, .70), (.52, .68)]), [1.9 * s, 1.5 * s, 1.0 * s]).mask,
                 *[disc(T([(x, y)])[0], .85 * s) for x in (-.46, .46) for y in (-.42, .42)])


def scroll(l, a, b, w=10, rmp=P.WASHI, rod=P.WOOD, cap=P.GOLD, band=P.RED, line=.9):
    """巻いた巻物。a→b が軸。"""
    a, b = np.array(a, float), np.array(b, float)
    d = (b - a) / np.linalg.norm(b - a)
    for e, s in ((a, -1), (b, 1)):
        l.fill(Ribbon([tuple(e), tuple(e + d * s * 5)], w * .42).mask, rod, .55, line=line)
        l.fill(Ribbon([tuple(e + d * s * 4), tuple(e + d * s * 6)], w * .6).mask, cap, .72, line=line)
    r = Ribbon([tuple(a), tuple(b)], w, cap=False)
    l.fill(r.mask, rmp, np.clip(inflate(r.mask, w * .5, .5) * .85, 0, .99), line=line)
    m = r.mask * (np.abs(r.u - .5) < 1.6 / r.length * 1.6)
    l.fill(m, band, np.clip(inflate(r.mask, w * .5, .5) * .85, 0, .99), line=.4)
    return r


def big_eye(l, c, r, iris, ang=0, open_=.62, pupil='round', white=P.BONE, line=1., lash=True, skin=None):
    """見開いた瞳(瞳術の主役)。iris は虹彩のランプ(暗→明)。pupil: round slit ring none。"""
    p = [(-r * 1.35, .12 * r, 1), (-.7 * r, -open_ * .85 * r), (.1 * r, -open_ * 1.12 * r), (.9 * r, -open_ * .6 * r), (1.4 * r, -.12 * r, 1), (.7 * r, open_ * .82 * r), (-.1 * r, open_ * .95 * r), (-.8 * r, open_ * .6 * r)]
    m = blob(move(p, c, ang))
    d = np.hypot(XX - c[0], YY - c[1])
    l.fill(m, white, np.clip(.86 - .5 * np.clip((c[1] - YY) / (r * open_), 0, 1) ** 1.5 - .12 * d / r, 0, .99), line=line)
    ir = both(m, disc(c, r * .66))
    th = np.arctan2(YY - c[1], XX - c[0])
    t = .30 + .42 * np.clip((YY - c[1]) / (r * .66), -1, 1) + .12 * np.sin(th * 22) * (d > r * .3) + .1
    l.fill(ir, iris, np.clip(t, .02, .92), line=.8)
    l.fill(both(ir, cut(disc(c, r * .66), disc(c, r * .56))), iris, .06, thr=.45)
    if pupil == 'round':
        l.fill(both(m, disc(c, r * .25)), P.INK, .1)
    elif pupil == 'slit':
        l.fill(both(m, oval(c, r * .12, r * .52, ang)), P.INK, .1)
    elif pupil == 'ring':
        l.fill(both(m, cut(disc(c, r * .34), disc(c, r * .2))), P.INK, .1)
    l.fill(both(m, disc((c[0] - r * .24, c[1] - r * .24), r * .15)), ramp('#ffffff'), .9, thr=.4)
    if lash:
        u = Ribbon(move([(-r * 1.5, .22 * r), (-.7 * r, -open_ * .92 * r), (.1 * r, -open_ * 1.2 * r), (.9 * r, -open_ * .7 * r), (1.62 * r, -.34 * r)], c, ang), [r * .10, r * .26, r * .30, r * .26, .5])
        l.fill(u.mask, P.INK, .5 - .3 * u.v, line=.5)
    return m


def cloth_strip(l, p, w, rmp, line=.8, folds=3, bias=0., seed=0):
    """はためく布・帯・旗。折り目の明暗が流れに沿って入る。"""
    r = Ribbon(p, w)
    t = .55 + .22 * np.sin(r.u * folds * TAU + r.v * 1.4 + seed) - .16 * r.v + bias
    l.fill(r.mask, rmp, np.clip(t, 0, .99), line=line)
    return r


def torii(l, at, w=30, h=30, rmp=P.RED, line=.8):
    """鳥居。at=足元の中央。"""
    x, y = at
    for sg in (-1, 1):
        r = Ribbon([(x + sg * w * .34, y), (x + sg * w * .29, y - h * .86)], w * .10, cap=False)
        l.fill(r.mask, rmp, np.clip(.66 - .35 * r.v, 0, .99), line=line)
    l.fill(Ribbon([(x - w * .42, y - h * .60), (x + w * .42, y - h * .60)], h * .09, cap=False).mask, rmp, .6, line=line)
    k = blob([(x - w * .56, y - h * 1.0, 1), (x, y - h * .90), (x + w * .56, y - h * 1.0, 1), (x + w * .50, y - h * .80, 1), (x, y - h * .77), (x - w * .50, y - h * .80, 1)])
    l.fill(k, rmp, np.clip(.72 - .4 * grad_y(y - h, y - h * .78), 0, .99), line=line)
    l.fill(both(k, half((x, y - h * .90), 180)), P.CLOTH, .5)


def grad_y(y0, y1):
    return np.clip((YY - y0) / (y1 - y0), 0, 1)


def moon(icon, c, r, col='#ffe8b0', glow='#8060c0', crescent=None):
    """月。crescent=(dx, dy) で三日月に欠けさせる。"""
    m = disc(c, r)
    if crescent:
        m = cut(m, disc((c[0] + crescent[0], c[1] + crescent[1]), r * .94))
    icon.glow(m, glow, r * 1.1, .7)
    icon.fill(m, ramp(np.array(_mixc(col, .78)), col, '#ffffff'), .52 + .3 * (noise(5, 4, 2) - .3) + .1 * ((XX - c[0]) + (YY - c[1]) < 0))
    return m


def _mixc(col, k):
    from .core import hexrgb
    return hexrgb(col) * k
