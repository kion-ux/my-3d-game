"""手・腕・忍びの人影。手は手首が原点、指先が上(-y)、長さおよそ 37 画素。"""
import math
import numpy as np
from .core import (S, XX, YY, Layer, Ribbon, arc, blob, both, cut, disc, dist_in, grow, half, inflate, move, noise, oval, poly, ramp, union)
from . import palette as P

# 指ごとの関節: (根元, 中, 先), 太さ。右手の甲/左手の掌の並び(親指が左)
_OPEN = dict(index=[(-6.4, -16), (-9.6, -25), (-11.6, -33)], middle=[(-2, -18), (-2.8, -28), (-3.2, -37.5)],
             ring=[(2.6, -17.6), (4.4, -26.5), (5.8, -34.5)], pinky=[(6.6, -15), (10.4, -21.5), (13, -28)],
             thumb=[(-5, -4), (-12.4, -8.6), (-17.6, -16)])
_CLAW = dict(index=[(-6.4, -15), (-13.4, -23), (-12.6, -32)], middle=[(-2, -17), (-5.2, -28), (-1.6, -36)],
             ring=[(2.6, -17), (4.8, -27.5), (8.6, -34)], pinky=[(6.6, -14.4), (13, -21), (17.4, -27)],
             thumb=[(-5, -4), (-14.6, -5.4), (-19.4, -14)])
_POINT = dict(index=[(-5.6, -15), (-6.2, -25.5), (-6.6, -36)])
_SEAL = dict(index=[(-5.4, -15), (-4.8, -26), (-4.2, -36)], middle=[(-1, -16), (-.4, -28), (-.2, -39)])
_SPREAD = dict(_OPEN, index=[(-6.4, -16), (-12.4, -24), (-16.6, -31)], pinky=[(6.6, -15), (12.4, -19.5), (17.4, -24.5)],
               ring=[(2.6, -17.6), (5.8, -26.5), (8.6, -34)], thumb=[(-5, -4), (-14, -6.4), (-21, -11.6)])
GESTURES = dict(open=_OPEN, claw=_CLAW, point=_POINT, seal=_SEAL, spread=_SPREAD)
FW = dict(index=5.0, middle=5.2, ring=4.9, pinky=4.3, thumb=5.6)
PALM = [(-6.6, 1), (-7.6, -5), (-9, -11), (-8.8, -16), (-5, -19), (0, -20), (5, -19), (9, -16), (8.8, -9), (7, -3), (6, 1)]


def _finger(l, p, w, rmp, line, bias=0., nail=None, crease=True):
    r = Ribbon(p, [w * 1.02, w * 1.0, w * .97, w * .8])
    t = inflate(r.mask, w * .5, .35, amb=.1) * .92 + bias
    l.fill(r.mask, rmp, np.clip(t, 0, .99), line=line)
    if crease:
        for u in (.46, .74):
            k = r.mask * (np.abs(r.s - u * r.length) < .42) * (np.abs(r.v) < .62)
            l.fill(k, rmp, .22, thr=.42)
    if nail is not None:
        c, t_, _ = r.at(.93)
        l.fill(oval(c, w * .34, w * .24, math.degrees(math.atan2(t_[1], t_[0]))), rmp, .97, thr=.4)
    return r


def _glove_finger(l, r, upto, rmp, line=.0):
    m = r.mask * (r.u < upto)
    t = inflate(r.mask, r.wd.max() * .5, .35) * .85
    l.fill(m, rmp, t, line=0)
    l.fill(r.mask * (np.abs(r.s - upto * r.length) < .55), rmp, .9, thr=.4)


def _wrap(l, p, w, rmp=P.BANDAGE, line=.8, pitch=4.2, slant=1.5, bias=0.):
    """包帯を巻いた腕・脚。"""
    r = Ribbon(p, w, cap=False)
    t = inflate(r.mask, np.max(r.wd) * .55, .6, amb=.05) * .95 + bias
    q = (r.s + r.v * slant) / pitch % 1
    t = t + (q - .5) * .16
    l.fill(r.mask, rmp, np.clip(t, 0, .99), line=line)
    l.fill(r.mask * (q < .17), rmp, .2, thr=.4)
    return r


def forearm(l, p, w, kind='bandage', line=.8, bias=0.):
    """前腕。kind: bandage(包帯) / sleeve(装束の袖) / armor(鉄の籠手) / skin。p は手首→肘。"""
    if kind == 'bandage':
        return _wrap(l, p, w, bias=bias, line=line)
    if kind == 'armor':
        r = _wrap(l, p, w, P.NAVY, line, bias=bias)
        for k in range(3):
            v = (k - 1) * .52
            m = r.mask * (np.abs(r.v - v) < .2) * (r.u > .06) * (r.u < .9)
            l.fill(m, P.IRON, .72 - .2 * k, line=.4, thr=.45)
        return r
    rm = dict(sleeve=P.CLOTH, skin=P.SKIN).get(kind, kind)
    r = Ribbon(p, w, cap=False)
    l.fill(r.mask, rm, np.clip(inflate(r.mask, np.max(r.wd) * .5, .6) * .9 + bias, 0, .99), line=line)
    return r


def hand(l, kind='open', at=(32, 44), rot=0, scale=1., flip=False, view='back', skin=P.SKIN, glove=P.NAVY, arm='bandage',
         elbow=0, arm_len=34, line=.75, bias=0., plate=True, holding=None):
    """手を描く。kind: open spread claw point seal fist punch cup grip。

    at=手首の位置、rot=指先の向き(0=上、時計回り)、flip=左右反転、view=back(手の甲、鉄板つき)/palm(掌)。
    glove=None で素手。arm=None で前腕なし。elbow=前腕の折れ角(度)。
    holding は grip/punch で「手のひらと指の間」に描く関数 f(layer)(柄・針など)。
    戻り値: 指先などの位置の辞書(光らせる場所に使う)。
    """
    def T(p):
        return move(p, at, rot, scale, flip)
    s = scale
    tips = {}
    if arm:
        a = math.radians(elbow)
        q = [(0, -1.5), (math.sin(-a) * arm_len * .4, arm_len * .4), (math.sin(-a) * arm_len, arm_len * math.cos(a))]
        forearm(l, T(q), [11.5 * s, 13 * s, 16 * s], arm, line + .1, bias=bias)
    pr = glove if glove is not None else skin
    if kind in ('fist', 'punch', 'grip'):
        return _fist(l, kind, T, s, view, skin, glove, line, bias, holding, plate)
    if kind == 'cup':
        return _cup(l, T, s, skin, glove, line, bias)
    g = GESTURES[kind]
    order = ['pinky', 'ring', 'middle', 'index'] if view == 'back' else ['pinky', 'ring', 'middle', 'index']
    rs = {}
    if view == 'back' and 'thumb' in g:
        rs['thumb'] = _finger(l, T(g['thumb']), FW['thumb'] * s, skin, line, bias, True if glove is None or True else None)
    for f in order:
        if f in g:
            rs[f] = _finger(l, T(g[f]), FW[f] * s, skin, line, bias, True if view == 'back' else None)
    if glove is not None:
        for f, r in rs.items():
            _glove_finger(l, r, .5 if f != 'thumb' else .58, glove)
    pm = blob(T(PALM))
    t = inflate(pm, 7 * s, 1., amb=.1) * .82 + bias
    l.fill(pm, pr, np.clip(t, 0, .99), line=0)
    # 指の股の影
    if kind in ('point', 'seal'):
        _folded(l, kind, T, s, view, skin, glove, line, bias)
    if view == 'palm':
        if 'thumb' in g:
            rs['thumb'] = _finger(l, T(g['thumb']), FW['thumb'] * s, skin, line * .7, bias)
            if glove is not None:
                _glove_finger(l, rs['thumb'], .58, glove)
            th = blob(T([(-7, 0), (-8.4, -5), (-6.4, -10), (-2, -9.4), (0, -4), (-2, 1)]))
            l.fill(th, pr, np.clip(inflate(th, 4 * s, .8) * .9 + bias + .06, 0, .99))
        l.fill(Ribbon(T([(-6.5, -13.5), (-1, -11), (6.6, -13)]), .55 * s).mask, pr, .1, thr=.42)
        l.fill(Ribbon(T([(-1, -2), (-.4, -7), (3.4, -9.6)]), .5 * s).mask, pr, .1, thr=.42)
    else:
        for f in ('index', 'middle', 'ring', 'pinky'):
            if f in g and kind not in ('point', 'seal'):
                b = T([(g[f][0][0] * .98, g[f][0][1] + .6)])[0]
                l.fill(disc(b, 1.9 * s), pr, inflate(disc(b, 1.9 * s), 1.8 * s, .3) * .8 + .2)
        if plate and glove is not None and kind not in ('point', 'seal'):
            hand_plate(l, T, s)
    if arm and glove is not None:
        cf = Ribbon(T([(-6.8, -.6), (0, .8), (6.4, -.6)]), 3.0 * s)
        l.fill(cf.mask, P.LEATHER, .5 - .25 * cf.v, line=.5)
        l.fill(poly(T([(-1.6, -1.4), (1.6, -1.4), (1.6, 2.4), (-1.6, 2.4)])), P.GOLD, .75, line=.3)
    for f, r in rs.items():
        tips[f] = tuple(r.c[-1])
    tips['palm'] = T([(0, -10)])[0]
    return tips


def hand_plate(l, T, s, dy=0):
    pl = blob(T([(-5.6, -13.6 + dy, 1), (0, -15.6 + dy), (5.8, -13.4 + dy, 1), (4.8, -5 + dy, 1), (0, -3.6 + dy), (-4.6, -5 + dy, 1)]))
    c = T([(0, -10 + dy)])[0]
    band = ((XX - c[0]) * .8 + (YY - c[1])) / (7 * s)
    t = .62 + .22 * np.cos(band * 3.0 + 1.2) - .1 * band
    l.fill(pl, P.IRON, np.clip(t, .1, .99), line=.7)
    for x, y in ((-3.6, -12), (3.8, -12), (0, -5.8)):
        l.fill(disc(T([(x, y + dy)])[0], .75 * s), P.IRON, .12, thr=.35)


def _folded(l, kind, T, s, view, skin, glove, line, bias):
    """人差し指(と中指)を立てた時の、畳んだ指と親指。"""
    fs = [(-.6, 4.8), (3.4, 4.7), (6.9, 4.2)] if kind == 'point' else [(3.0, 4.8), (6.9, 4.4)]
    for x, w in reversed(fs):
        p = T([(x + .3, -18.6), (x, -13.6), (x - .5, -10.4)])
        r = Ribbon(p, [w * s, w * 1.02 * s, w * .9 * s])
        l.fill(r.mask, skin, np.clip(inflate(r.mask, w * .5 * s, .35) * .92 + bias, 0, .99), line=line)
        if glove is not None:
            l.fill(r.mask * (r.u < .42), glove, inflate(r.mask, w * .5 * s, .35) * .9)
    p = T([(-6.4, -4), (-3, -9.4), (4.4, -11.2)])
    r = Ribbon(p, [6.4 * s, 5.8 * s, 4.6 * s])
    l.fill(r.mask, skin, np.clip(inflate(r.mask, 2.7 * s, .4) * .92 + bias, 0, .99), line=line)
    if glove is not None:
        l.fill(r.mask * (r.u < .5), glove, inflate(r.mask, 2.7 * s, .4) * .9)
        l.fill(r.mask * (np.abs(r.s - .5 * r.length) < .5), glove, .9, thr=.4)


def _fist(l, kind, T, s, view, skin, glove, line, bias, holding, plate):
    """punch=こちらへ突き出す正面の拳、fist/grip=横に並ぶ指が見える握り。"""
    pr = glove if glove is not None else skin
    back = blob(T([(-7, 1), (-9.6, -7), (-9.4, -15.6), (-4, -18.8), (4, -18.6), (9.2, -15.4), (9.4, -7), (6.8, 1)]))
    l.fill(back, pr, np.clip(inflate(back, 6 * s, .8) * .85 + bias, 0, .99), line=line)
    if holding:
        holding(l)
    tips = {}
    xs = [(-6.7, 5.0), (-2.2, 5.1), (2.3, 4.9), (6.5, 4.4)]
    for i, (x, w) in enumerate(xs):
        top = -17.6 + abs(i - 1.2) * .7
        p = T([(x * 1.02, top), (x, top + 5), (x * .96, top + 10.2)])
        r = Ribbon(p, [w * .96 * s, w * 1.04 * s, w * .92 * s])
        l.fill(r.mask, skin, np.clip(inflate(r.mask, w * .52 * s, .35) * .92 + bias, 0, .99), line=line)
        if glove is not None:
            l.fill(r.mask * (r.u < .40), glove, inflate(r.mask, w * .52 * s, .35) * .95, thr=.5)
            l.fill(r.mask * (np.abs(r.u - .42) < .05), glove, .9, thr=.4)
        tips[['index', 'middle', 'ring', 'pinky'][i]] = r.at(0)[0]
    p = T([(-8.6, -4.6), (-4, -3.4), (3.4, -5.6)])
    r = Ribbon(p, [6 * s, 5.8 * s, 4.8 * s])
    l.fill(r.mask, skin, np.clip(inflate(r.mask, 2.7 * s, .4) * .92 + bias + .04, 0, .99), line=line)
    if glove is not None:
        l.fill(r.mask * (r.u < .42), glove, inflate(r.mask, 2.7 * s, .4) * .9)
    tips['palm'] = T([(0, -9)])[0]
    tips['thumb'] = r.at(1)[0]
    return tips


def _cup(l, T, s, skin, glove, line, bias):
    """掌を上に向けて受ける手(横から)。指先が右、手首が左下。原点=手首。"""
    pr = glove if glove is not None else skin
    for k, (dx, dy) in enumerate([(2.6, -3.2), (1.6, -2.0), (.8, -.9), (0, .2)]):
        p = T([(12 + dx * .4, 1 + dy), (20 + dx, 1.2 + dy), (27 + dx, -3.6 + dy)])
        r = _finger(l, p, 4.9 * s, skin, line, bias + (k - 3) * .05, None, True)
        if glove is not None:
            _glove_finger(l, r, .42, glove)
    pm = blob(T([(-3, -4), (4, -5), (12, -3.4), (16, -1), (15, 4.6), (8, 6.8), (0, 6), (-3, 5)]))
    l.fill(pm, pr, np.clip(inflate(pm, 5 * s, .8) * .85 + bias, 0, .99), line=line)
    r = _finger(l, T([(3, -2), (8.6, -7), (14, -9.6)]), 5.2 * s, skin, line, bias + .03, None, False)
    if glove is not None:
        _glove_finger(l, r, .5, glove)
    return dict(palm=T([(14, -8)])[0], middle=T([(28, -5)])[0])


def gassho(l, at=(32, 50), scale=1., glove=P.NAVY, skin=P.SKIN, arm='bandage', line=.75, spread=34):
    """合掌(正面)。at=手首のあいだ。前腕は左右へ開く。"""
    s = scale
    for side in (1, -1):
        fl = side < 0
        b = -.10 if side > 0 else .02
        T = lambda p: move(p, at, 0, s, fl)
        a = math.radians(spread)
        if arm:
            forearm(l, T([(3.4, -2), (3.4 + math.sin(a) * 14, math.cos(a) * 14), (3.4 + math.sin(a) * 34, math.cos(a) * 34)]), [9 * s, 12 * s, 15 * s], arm, line + .1, bias=b)
        for i, (x0, x1, top) in enumerate([(6.2, 5.4, -30), (4.6, 3.9, -34.5), (2.6, 2.2, -37)]):
            _finger(l, T([(x0, -14), (x0 * .98, -24), (x1, top)]), 4.4 * s, skin, line, b - .03 * (2 - i), None, True)
        pm = blob(T([(.1, 0, 1), (.1, -18, 1), (4, -19.6), (8.4, -16), (8.6, -8), (6.4, 0)]))
        l.fill(pm, glove if glove is not None else skin, np.clip(inflate(pm, 5 * s, .7) * .85 + b, 0, .99), line=line * .8)
        th = _finger(l, T([(6.6, -7), (3.6, -13), (1.8, -20.5)]), 4.6 * s, skin, line, b + .06, None, False)
        if glove is not None:
            _glove_finger(l, th, .5, glove)
    return dict(tip=(at[0], at[1] - 38 * s), palm=(at[0], at[1] - 18 * s))


# ================================================================ 忍びの人影
# 関節: 頭 首 腰 / 左右の 肘 手 膝 足。原点=腰、身長およそ 34、右向き
POSES = {
    'stand': dict(head=(1, -17.5), neck=(0, -13), hip=(0, 0), el=(-4.5, -8), hl=(-3.5, -2), er=(4.5, -8), hr=(5, -2), kl=(-2.6, 7), fl=(-3.6, 15), kr=(3, 7), fr=(3.6, 15)),
    'seal': dict(head=(1, -17.5), neck=(0, -13), hip=(0, 0), el=(-3.4, -6.5), hl=(4.6, -10.5), er=(4.4, -6), hr=(5.6, -11), kl=(-4, 6.6), fl=(-6.4, 15), kr=(4, 6.6), fr=(5.4, 15)),
    'breath': dict(head=(4.6, -16), neck=(1.4, -12.6), hip=(-1, 0), el=(-4.6, -8.6), hl=(-8.4, -4), er=(5.4, -8.4), hr=(8, -13), kl=(-5.4, 6), fl=(-9.6, 14.6), kr=(5.4, 5.6), fr=(6.4, 14.6)),
    'run': dict(head=(9.4, -12), neck=(6.4, -9), hip=(-2, 0), el=(-1.4, -8.4), hl=(-9.6, -9.6), er=(.6, -5.6), hr=(-8, -4.6), kl=(-8.6, 4.4), fl=(-16.4, 2), kr=(5.4, 4.6), fr=(3, 13)),
    'dash': dict(head=(12, -8), neck=(8.6, -6), hip=(-1, 0), el=(12, -1.4), hl=(17.4, 2.4), er=(1.4, -9), hr=(-6, -11), kl=(-9.4, 2.8), fl=(-18, 4.6), kr=(6, 5), fr=(-1.4, 10.4)),
    'surf': dict(head=(4, -15), neck=(2.6, -10.6), hip=(-2, 0), el=(-5.4, -9), hl=(-11.4, -11.6), er=(8.6, -8), hr=(14, -5.6), kl=(-7.6, 3.6), fl=(-9.4, 10.4), kr=(5, 2.6), fr=(8, 9.4)),
    'leap': dict(head=(5, -15), neck=(3, -11), hip=(-1, 0), el=(-4, -14), hl=(-3, -20.6), er=(8.4, -7), hr=(12, -2), kl=(-8, 1), fl=(-12, 7.6), kr=(6, -1.6), fr=(5, 6)),
    'raise': dict(head=(.4, -17), neck=(0, -12.8), hip=(0, 0), el=(-6.6, -15), hl=(-6.8, -23), er=(6.6, -15), hr=(6.8, -23), kl=(-4, 7), fl=(-6, 15), kr=(4, 7), fr=(6, 15)),
    'kneel': dict(head=(5.4, -12.6), neck=(3, -9), hip=(-2.4, 0), el=(7, -3.4), hl=(9, 5), er=(-1, -3.6), hr=(3.4, 2), kl=(4.6, .4), fl=(4.4, 7.4), kr=(-3, 7), fr=(-10, 7.6)),
    'float': dict(head=(3.4, -13.6), neck=(1.4, -10), hip=(0, 0), el=(-5.6, -11), hl=(-10.4, -14), er=(6.6, -6), hr=(12, -9), kl=(5.4, 4), fl=(1, 10.6), kr=(-3.4, 6), fr=(-8.6, 11.6)),
    'bound': dict(head=(.6, -17), neck=(0, -13), hip=(0, 0), el=(-4, -7), hl=(-1.6, -3), er=(4, -7), hr=(1.6, -3), kl=(-1.6, 7), fl=(-1.6, 15), kr=(1.6, 7), fr=(1.8, 15)),
    'throw': dict(head=(3.6, -16), neck=(2, -12), hip=(-1, 0), el=(9, -13.4), hl=(16, -14), er=(-5.6, -11), hr=(-9, -5.4), kl=(6.6, 5.4), fl=(8, 14.6), kr=(-6, 6.6), fr=(-10.6, 14)),
}


def ninja(l, pose='stand', at=(32, 40), scale=1., rot=0, flip=False, rmp=P.CLOTH, line=.6, scarf=P.RED, scarf_dir=(-1, -.15), eyes=None, bias=0., skin=True, band=True):
    """忍びの全身。scale=1 で身長およそ 34 画素。遠景は .4〜.6、主役は 1.0 以上。eyes に色を渡すと目が光る。"""
    q = {k: move([v], at, rot, scale, flip)[0] for k, v in (POSES[pose] if isinstance(pose, str) else pose).items()}
    s = scale
    ln = line * min(1, s + .2)

    def limb(a, b, c, w, k):
        r = Ribbon([q[a], q[b], q[c]], [w * s, w * .92 * s, w * .6 * s])
        l.fill(r.mask, rmp, np.clip(inflate(r.mask, w * .5 * s, .4) * .8 + k + bias, 0, .99), line=ln, thr=.42)
        return r
    if scarf is not None:
        d = np.array([scarf_dir[0] * (-1 if flip else 1), scarf_dir[1]], float)
        n = np.array(q['neck']) + np.array([0, -1 * s])
        o = np.array([-d[1], d[0]])
        for sg, L in ((1, 17), (-.5, 13)):
            p = [tuple(n), tuple(n + d * L * .35 * s + o * 2.4 * sg * s), tuple(n + d * L * .7 * s - o * 1.0 * sg * s), tuple(n + d * L * s + o * 2.6 * sg * s)]
            r = Ribbon(p, [2.6 * s, 3.4 * s, 3.2 * s, 1.0 * s])
            l.fill(r.mask, scarf, np.clip(.62 - .3 * r.v * sg + .15 * np.sin(r.s * .8 / s), 0, .99), line=ln, thr=.42)
    sh = np.array(q['neck']) * .82 + np.array(q['hip']) * .18
    q['sh'] = tuple(sh)
    hp = q['hip']
    q['sl'] = q['sr'] = q['sh']
    q['hpl'] = q['hpr'] = hp
    side = -1 if flip else 1
    fwd = np.array(move([(1, 0)], (0, 0), rot, 1, flip)[0])

    def arm(e, h, k):
        limb('sh', e, h, 4.2, k)
        r = Ribbon([tuple(np.array(q[e]) * .72 + np.array(q[h]) * .28), q[h]], [3.4 * s, 2.7 * s])
        l.fill(r.mask, P.BANDAGE if skin else rmp, np.clip(inflate(r.mask, 1.7 * s, .3) * .8 + k + bias, 0, .99), thr=.45)
        l.fill(disc(q[h], 1.35 * s), P.SKIN if skin else rmp, .62 + k, thr=.4)

    def leg(k_, f_, k):
        # 膝から下は脚絆、足先は足袋
        a, b = np.array(q[k_]), np.array(q[f_])
        d = (b - a) / (np.linalg.norm(b - a) + 1e-6)
        toe = fwd if abs(d @ fwd) < .75 else d
        r = Ribbon([tuple(b - toe * .8 * s), tuple(b + toe * 2.6 * s)], [2.9 * s, 1.7 * s])
        l.fill(r.mask, rmp, np.clip(.34 + k + bias, 0, .99), line=ln, thr=.42)
        r = Ribbon([tuple(a), tuple(a * .5 + b * .5), tuple(b)], [4.0 * s, 3.5 * s, 2.5 * s])
        l.fill(r.mask, P.BANDAGE if skin else rmp, np.clip(inflate(r.mask, 2 * s, .3) * .72 + k + bias - .04, 0, .99), line=ln, thr=.42)
        r = Ribbon([hp, tuple(np.array(hp) * .5 + a * .5 + fwd * .4 * s), tuple(a + d * .9 * s)], [5.2 * s, 5.8 * s, 4.6 * s])
        l.fill(r.mask, rmp, np.clip(inflate(r.mask, 2.8 * s, .4) * .85 + k + bias, 0, .99), line=ln, thr=.42)
    arm('el', 'hl', -.16)
    leg('kl', 'fl', -.14)
    leg('kr', 'fr', .06)
    nk, hv = np.array(q['neck']), np.array(hp)
    ax = (hv - nk) / (np.linalg.norm(hv - nk) + 1e-6)
    pv = np.array([-ax[1], ax[0]])
    ps = [nk - ax * 1.2 * s + pv * 2 * s, nk + ax * 1.2 * s + pv * 4.3 * s, nk + ax * 6 * s + pv * 3.6 * s, hv + ax * 1.2 * s + pv * 3.2 * s,
          hv + ax * 1.2 * s - pv * 3.2 * s, nk + ax * 6 * s - pv * 3.6 * s, nk + ax * 1.2 * s - pv * 4.3 * s, nk - ax * 1.2 * s - pv * 2 * s]
    tm = blob([tuple(v) for v in ps])
    l.fill(tm, rmp, np.clip(inflate(tm, 3.6 * s, .5) * .85 + .04 + bias, 0, .99), line=ln)
    if s > .7:
        # 襟の合わせ
        e = nk + ax * 5.4 * s
        for sg in (1, -1):
            l.fill(tm * Ribbon([tuple(nk + pv * 2.6 * s * sg - ax * s), tuple(e - pv * .8 * s * sg)], .9 * s).mask, rmp, .93 + bias, thr=.45)
    if band:
        c = hv - ax * .4 * s
        b = tm * Ribbon([tuple(c - pv * 5 * s), tuple(c + pv * 5 * s)], 2.5 * s).mask
        l.fill(b, scarf if scarf is not None else P.LEATHER, .55, thr=.45)
    arm('er', 'hr', .06)
    # 頭: 頭巾・額当て・目
    h = np.array(q['head'])
    up = np.array(q['head']) - np.array(q['neck'])
    up = up / (np.linalg.norm(up) + 1e-6)
    fw = np.array([-up[1], up[0]]) * side
    hm = blob([tuple(h + fw * x * s + up * y * s) for x, y in
               [(3.6, .6), (3.0, -2.6), (.6, -4.2), (-2.6, -3.4), (-3.9, -.2), (-3.4, 3.0), (-.4, 4.5), (2.8, 3.4)]])
    if band and s > .5:
        for a_ in (.2, -.5):
            t0 = h - fw * 3.4 * s + up * 1.4 * s
            l.fill(Ribbon([tuple(t0), tuple(t0 - fw * 3 * s + up * a_ * 2 * s), tuple(t0 - fw * 6.4 * s + up * (a_ * 5 - .6) * s)], [1.6 * s, 1.7 * s, .5]).mask,
                   P.NAVY, .6 + a_ * .3, line=ln * .7, thr=.4)
    l.fill(hm, rmp, np.clip(inflate(hm, 3.4 * s, .4) * .85 + .05 + bias, 0, .99), line=ln)
    f = h + fw * 1.5 * s
    m = both(hm, oval(f + up * .1 * s, 2.7 * s, 1.35 * s, math.degrees(math.atan2(fw[1], fw[0]))))
    if skin:
        l.fill(m, P.SKIN, .72, thr=.45)
    if s > .5 or eyes is not None:
        e = f + fw * .9 * s - up * .1 * s
        if eyes is not None:
            l.fill(oval(e, max(1.2 * s, .7), max(.6 * s, .5), math.degrees(math.atan2(fw[1], fw[0]))), ramp(eyes, '#ffffff'), .3, thr=.3)
        elif s > .8:
            l.fill(disc(e, .62 * s), P.INK, .1, thr=.35)
    if band and s > .6:
        c = h + up * 1.9 * s
        bm = both(hm, Ribbon([tuple(c - fw * 5 * s), tuple(c + fw * 5 * s)], 1.7 * s).mask)
        l.fill(bm, P.IRON, .66, thr=.45)
    return q
