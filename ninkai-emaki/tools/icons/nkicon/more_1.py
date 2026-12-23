"""風・岩・木・花・氷の追加部品(風遁/土遁/木遁/氷遁のアイコンで使う)。

    from nkicon import *
    from nkicon.more_1 import *

元の絵具箱は変えずに足すだけ。座標と明かりの約束は core.py と同じ(左上から光)。
"""
import math
import numpy as np
from scipy import ndimage as ndi
from .core import (N, S, W, XX, YY, TAU, Layer, Ribbon, arc, blob, both, curve, cut, disc, dist_in, grad, grow, half, hexrgb, inflate, move, noise,
                   oval, poly, ramp, shift, streak, union, warp)
from . import palette as P
from .energy import facets, leaf, line_, zig

# ---------------------------------------------------------------- 色
GALE = ramp('#0c3a40 #14625e #2a9a88 #62d0b4 #a8f0d8 #e2fff4 #ffffff')      # 風(芯が白い)
STORM = ramp('#0e1624 #1a2838 #2c4252 #486470 #6e8e94 #a2bfbe #dcf0e8')     # 嵐雲
CLAY = ramp('#241318 #43241e #6c4027 #9a6535 #c48e4c #e6bd78 #fbe6b0')      # 日の当たる土
ROCKY = ramp('#1d1820 #362d32 #564a48 #7c6c60 #a69480 #cdbb9c #efe3c4')     # 岩(暖かい灰)
MUD = ramp('#1a0e12 #301a18 #4c2b1e #6d4227 #8f5f36 #b98a55 #e8c890')
BARK = ramp('#1c0f16 #38201c #5a3622 #80522e #a87642 #cfa364 #efd09a')
YOUNG = ramp('#0e2a20 #1a5028 #34802e #62b03a #a0d850 #dcf488 #fbffd8')     # 若葉
BAMBOO = ramp('#0c2c24 #164a30 #2a7440 #4fa24c #8cca62 #cdec92 #f8ffd6')
BLOSSOM = ramp('#4c1a40 #8a2f62 #c8588a #ee88ac #fbb8cc #fee0e6 #ffffff')
FROST = ramp('#122a5a #23528e #3f86c0 #74bfe6 #aee6f8 #defaff #ffffff')
GLACIER = ramp('#0f2350 #1c4680 #2f78b0 #58aed4 #94dbea #d0f6f8 #ffffff')


# ---------------------------------------------------------------- 流れに沿う模様
def flow(r, seed=0, across=4., along=16., octaves=2):
    """帯 r の流れに沿って伸びた筋の雑音 0..1。across=横に並ぶ筋の数、along=筋の長さ(画素)。"""
    g = np.random.default_rng(seed).random((64, 64)).astype(np.float32)
    v = np.clip(r.v, -1, 1)
    o = ndi.map_coordinates(g, [v * across + 20, r.s / along + 9], order=3, mode='wrap')
    if octaves > 1:
        o = o * .66 + .34 * ndi.map_coordinates(g[::-1], [v * across * 2.1 + 31, r.s / along * 2 + 5], order=3, mode='wrap')
    return np.clip((o - .5) * 1.6 + .5, 0, 1).astype(np.float32)


# ================================================================ 風
def wind(l, p, w, rmp=GALE, seed=0, tone=.60, line=.8, dry=.45, across=3.2, along=18., lead=-1, ink=None, alpha=1., swell=True):
    """風の帯。lead 側のふちが白く立ち、反対側は筆のかすれでほどける。w は数値(中ほどが太い)か並び。"""
    wd = (lambda u: max(w * math.sin(min(max(u * .96 + .03, .02), .985) * math.pi) ** .75, .35)) if (np.isscalar(w) and swell) else w
    r = Ribbon(p, wd)
    v = r.v * lead
    f = flow(r, seed, across, along)
    t = tone + .26 * v + (f - .5) * .44
    t = np.where(v > .62, .97, t)
    m = r.mask * (f > dry * np.clip(-v * .7 + .15 + .55 * r.u ** 2, 0, 1)).astype(np.float32)
    l.fill(m, rmp, .50, line=line, ink=ink, alpha=alpha, thr=.34)      # 白いふちが灰色に濁らないための下塗り
    l.fill(m, rmp, np.clip(t, .03, .99), alpha=alpha, thr=.5)
    return r


def curl(l, c, r, a0, turns, w, rmp=GALE, seed=0, **k):
    """先が渦に巻く風(絵巻の風の描き方)。外から内へ。"""
    t = np.linspace(0, 1, 70)
    a = np.radians(a0) + t * turns * TAU
    q = r * (1 - t) ** .8 + r * .10
    p = np.stack([c[0] + np.cos(a) * q, c[1] + np.sin(a) * q], 1)
    return wind(l, [tuple(v) for v in p[::3]], w, rmp, seed, **k)


def windblade(l, c, ang, R, rmp=GALE, seed=0, open_=.60, span=1., line=1., ink=None):
    """三日月の風刃。ang=飛ぶ向き。外側の刃先が白熱し、内側へ筋になってほどける。"""
    a = math.radians(ang)
    d = np.array([math.cos(a), math.sin(a)])
    q = np.array([-d[1], d[0]])
    al = (XX - c[0]) * d[0] + (YY - c[1]) * d[1]
    ac = ((XX - c[0]) * q[0] + (YY - c[1]) * q[1]) / span
    ro = np.sqrt(al ** 2 + ac ** 2)
    ri = np.sqrt((al + R * open_) ** 2 + ac ** 2)
    th = np.arctan2(ac, al)
    f = streak_polar(th, ro, seed, 26, 1.6)
    Ri = R * 1.10
    m = ((ro < R) & (ri > Ri)).astype(np.float32)
    e = (R - ro) / (R * .42)                      # 0=刃先
    t = 1.02 - e * .66 + (f - .5) * .34
    l.fill(m, rmp, np.clip(t, .08, .99), line=line, ink=ink, thr=.42)
    l.fill(m * (R - ro < max(1.1, R * .07)), rmp, .99, thr=.4)
    return m


def streak_polar(th, r, seed=0, long=20, fine=1.6):
    """中心を回る筋の雑音 0..1。"""
    g = np.random.default_rng(seed).random((96, 96)).astype(np.float32)
    o = ndi.map_coordinates(g, [r / fine + 11, (th / TAU % 1) * 96 / long * 6], order=3, mode='wrap')
    return np.clip((o - .5) * 1.7 + .5, 0, 1).astype(np.float32)


def funnel(l, spine, radii, k=.26, rmp=GALE, seed=0, tone=.50, line=1.1, ink=None, slope=7., fine=1.5, shelf=.14, pitch=6.5, top=True, contrast=.6, white=.80, gap=.10):
    """竜巻。spine=上から下への軸の点列(y が増えていくこと)、radii=半径の並び。

    k=輪の傾き(大きいほど見下ろし)、slope=筋の巻き上がり、shelf/pitch=縁の段々。戻り値は形。
    """
    c = curve(spine)
    n = len(c)
    ys = c[:, 1]
    Rs = np.interp(np.linspace(0, 1, n), np.linspace(0, 1, len(radii)), radii)
    rng = np.random.default_rng(seed)
    jit = rng.uniform(.6, 1.3, 40)

    def at(y):
        x = np.interp(y, ys, c[:, 0])
        R = np.interp(y, ys, Rs)
        ph = (y - ys[0]) / pitch
        i = np.clip(np.floor(ph).astype(int), 0, 39)
        saw = 1 - (ph % 1)
        return x, R * (1 - shelf * .5 + shelf * saw * jit[i])
    y0 = YY.copy()
    for _ in range(7):
        x, R = at(y0)
        q = np.clip((XX - x) / R, -1, 1)
        y0 = YY - k * R * np.sqrt(1 - q * q) * .999
    x, R = at(y0)
    q = (XX - x) / R
    m = ((np.abs(q) <= 1) & (y0 >= ys[0]) & (y0 <= ys[-1])).astype(np.float32)
    phi = np.arcsin(np.clip(q, -1, 1))
    g = rng.random((128, 64)).astype(np.float32)
    row = (y0 - phi * slope * .5) / fine
    f = ndi.map_coordinates(g, [row + 16, phi * .9 + y0 * .04 + 8], order=3, mode='wrap')
    f = f * .7 + .3 * ndi.map_coordinates(g, [row * .37 + 50, phi * .7 + 20], order=3, mode='wrap')
    f = np.clip((f - .5) * 1.8 + .5, 0, 1)
    ph = ((y0 - ys[0]) / pitch) % 1
    t = tone + (f - .5) * contrast - .26 * (q + .35) * np.abs(q + .35) - .20 * ph ** 2 + .12 * (ph < .22)
    t = np.where((f > white) & (q < .75), .97, t)
    t = np.where(f < gap, .08, t)
    if top:
        x, R = at(np.float32(ys[0]))
        o = oval((float(x), float(ys[0])), float(R), float(R) * k)
        l.fill(o, rmp, .06, line=line, ink=ink)
        for s, tt in ((.86, .30), (.62, .18), (.36, .10)):
            l.fill(cut(oval((float(x) , float(ys[0]) - .4), float(R) * s, float(R) * k * s), oval((float(x) + .6, float(ys[0]) + .5), float(R) * s * .86, float(R) * k * s * .80)), rmp, tt + .14)
    l.fill(m, rmp, np.clip(t, .04, .99), line=line, ink=ink, thr=.46)
    return m


# ================================================================ 岩
def chunk(l, c, r, seed=0, rmp=ROCKY, n=7, line=.9, ink=None, bias=0., squash=1., rot=None, cracks=1):
    """角ばった石ころ。面ごとの明暗がはっきりしていて、小さくしても石に見える。"""
    rng = np.random.default_rng(seed)
    a0 = rng.uniform(0, TAU) if rot is None else math.radians(rot)
    A = [a0 + (i + rng.uniform(-.28, .28)) / n * TAU for i in range(n)]
    out = [np.array([c[0] + math.cos(a) * r * k, c[1] + math.sin(a) * r * k * squash]) for a, k in zip(A, rng.uniform(.80, 1.08, n))]
    ctr = np.array(c, float)
    # 内側の面(こちらを向いた平ら)
    if r > 7:
        inn = [ctr + (p - ctr) * rng.uniform(.34, .66) + np.array([-.17, -.20]) * r for p in out]
    else:
        inn = [ctr + (p - ctr) * rng.uniform(.40, .62) + np.array([-.06, -.10]) * r for p in out]
    m = poly(out)
    l.fill(m, rmp, .4, line=line, ink=ink)
    L = np.array([-.62, -.78])
    for i in range(n):
        j = (i + 1) % n
        mid = (out[i] + out[j]) / 2 - ctr
        nn = mid / (np.linalg.norm(mid) + 1e-6)
        t = .46 + .40 * float(nn @ L) + rng.uniform(-.05, .05) + bias
        l.fill(poly([out[i], out[j], inn[j], inn[i]]), rmp, np.clip(t, .04, .97))
    g = .62 + bias - .03 * ((XX - c[0]) + (YY - c[1])) / max(r, 1) * 2 + (noise(max(r * .5, 2), seed, 2) - .5) * .16
    l.fill(poly(inn), rmp, np.clip(g, .05, .95))
    if r > 5 and cracks:
        for k in range(cracks):
            i = int(rng.integers(n))
            p0 = inn[i]
            p1 = ctr + (p0 - ctr) * .1 + rng.uniform(-.2, .2, 2) * r
            q = (p0 + p1) / 2 + rng.uniform(-.16, .16, 2) * r
            l.fill(zig([out[i], p0, q, p1], [.9, 1.1, .4]) * m, rmp, .05, thr=.45)
    # 左上の稜の明線
    if r > 7:
        # 正面の面を二つに割り、割れ口に小さな欠け
        k = int(rng.integers(n))
        half_ = [inn[(k + i) % n] for i in range(n // 2 + 1)]
        l.fill(poly(half_), rmp, np.clip(.74 + bias, 0, .97))
        l.fill(zig([half_[0], half_[-1]], .9), rmp, np.clip(.36 + bias, 0, .97), thr=.45)
        l.fill(zig([inn[(k + 1) % n], inn[(k + 2) % n]], .8), rmp, .97, thr=.45)
        q = ctr + np.array([.30, .34]) * r
        l.fill(poly([q, q + np.array([.26, .04]) * r, q + np.array([.10, .22]) * r]), rmp, .10)
        return m
    for i in range(n):
        j = (i + 1) % n
        mid = (inn[i] + inn[j]) / 2 - ctr
        if mid @ L > 0 and r > 3:
            l.fill(zig([inn[i], inn[j]], .8), rmp, .95, thr=.45)
    return m


def spike(l, base, tip, w, seed=0, rmp=CLAY, line=1., ink=None, bias=0., notch=2, side=.12):
    """大地から突き出す岩の槍。左の明るい面・右の暗い面・欠け・割れ目を持つ。"""
    rng = np.random.default_rng(seed)
    b, t = np.array(base, float), np.array(tip, float)
    d = t - b
    L = np.linalg.norm(d)
    d = d / L
    q = np.array([-d[1], d[0]])
    if q @ np.array([-.8, -.5]) < 0:
        q = -q                                   # q は光の来る側
    h = w / 2

    def edge(s):
        us = [0, .22, .40, .58, .76, .90]
        o = []
        for i, u in enumerate(us):
            k = (1 - u) ** .82
            o.append(b + d * L * u + q * s * h * (k * rng.uniform(.88, 1.12)))
            if 0 < i < 4 and rng.random() < notch / 3:      # 欠け
                o.append(b + d * L * (u + .035) + q * s * h * k * .74)
        return o
    lt, rt = edge(1), edge(-1)
    m = poly(lt + [t] + rt[::-1])
    ridge = [b - q * h * side, b + d * L * .34 + q * h * .12, b + d * L * .62 - q * h * .10, t]
    lit = poly(lt + [t] + ridge[::-1])
    l.fill(m, rmp, .30, line=line, ink=ink)
    s = (XX - b[0]) * d[0] + (YY - b[1]) * d[1]
    f = noise(5, seed + 3, 2)
    band = ((s + f * 3) / (L * .19)) % 1
    l.fill(m * (1 - lit), rmp, np.clip(.26 + .16 * s / L + (band < .16) * -.13 + (f - .5) * .16 + bias, .03, .95))
    l.fill(m * lit, rmp, np.clip(.62 + .24 * s / L + (band < .14) * -.20 + (f - .5) * .16 + bias, .05, .97))
    l.fill(m * zig(ridge, [.9, .9, .6]), rmp, .97, thr=.42)
    p = b + d * L * rng.uniform(.18, .34) - q * h * rng.uniform(.1, .4)
    l.fill(m * zig([p, p + d * L * .13 - q * h * .20, p + d * L * .22 + q * h * .14], [1.0, .9, .3]), rmp, .04, thr=.45)
    return m


# ================================================================ 木
def branch(l, p, w, rmp=BARK, seed=0, line=.9, ink=None, bias=0., grain=.20, knots=0, cap=True, across=2.6, along=13.):
    """樹皮のある幹・枝・根。繊維の溝が流れに沿う。"""
    r = Ribbon(p, w, cap=cap)
    mw = float(np.max(r.wd))
    f = flow(r, seed, max(across, mw * .32), along)
    t = inflate(r.mask, mw * .5, .4, amb=.08) * .82 + .02 + bias + (f - .5) * 2 * grain
    t = np.where(f < .20, t - .22, t)
    l.fill(r.mask, rmp, np.clip(t, .03, .98), line=line, ink=ink, thr=.44)
    rng = np.random.default_rng(seed + 5)
    for _ in range(knots):
        c, tg, wd = r.at(rng.uniform(.2, .75))
        a = math.degrees(math.atan2(tg[1], tg[0]))
        l.fill(oval(c, wd * .30, wd * .19, a), rmp, .10, thr=.45)
        l.fill(cut(oval(c, wd * .30, wd * .19, a), oval((c[0] + .5, c[1] + .6), wd * .24, wd * .15, a)), rmp, .80 + bias, thr=.45)
        l.fill(oval(c, wd * .10, wd * .06, a), rmp, .55, thr=.4)
    return r


def spear(l, p, w, rmp=BARK, seed=0, tip=.80, **k):
    """先を削いだ木の槍。削いだ所は白木の色。"""
    r = branch(l, p, lambda u: max(w * (1 - .35 * u) * (1 if u < tip else ((1 - u) / (1 - tip)) ** .85), .35), rmp, seed, **k)
    v = r.v * (1 if (np.array([-r.t[-1][1], r.t[-1][0]]) @ np.array([.6, .7])) > 0 else -1)   # v>0 が影の側
    zz = tip - .05 + .05 * np.abs(((r.v + 1) * 1.6) % 1 - .5) * 2
    m = r.mask * (r.u > zz)
    l.fill(m, ramp('#7a4a2c #b98a52 #e6c486 #fbecc0 #fffdf0'), np.clip(.66 - .52 * v, .05, .99), thr=.42)
    return r


def leafy(l, p, n, L, w=None, rmp=YOUNG, seed=0, spread=48, u0=.15, u1=.98, line=.7, ink=None, tip=True, jitter=.25):
    """枝や蔓 p(点列) に沿って葉を互い違いに付ける。"""
    r = Ribbon(p, 1.)
    rng = np.random.default_rng(seed)
    for i in range(n):
        u = u0 + (u1 - u0) * i / max(n - 1, 1)
        c, t, _ = r.at(u)
        sg = 1 if i % 2 else -1
        a = math.degrees(math.atan2(t[1], t[0])) + (sg * spread * rng.uniform(.8, 1.2) if (i < n - 1 or not tip) else 0)
        k = L * rng.uniform(1 - jitter, 1 + jitter)
        q = (c[0] + math.cos(math.radians(a)) * k * .5, c[1] + math.sin(math.radians(a)) * k * .5)
        leaf(l, q, a, k, (w or L * .46) * k / L, rmp, line=line, ink=ink)
    return r


def foliage(l, c, r, rmp=YOUNG, seed=0, line=.9, ink=None, bias=0., n=11, amp=1.5, dab=1.):
    """こんもりした葉の塊。葉の粒を筆で置いたように、明るい粒は左上、暗い粒は右下。"""
    rng = np.random.default_rng(seed)
    m = warp(disc(c, r), amp, max(r * .5, 2.4), seed)
    t = inflate(m, r * .8, .5) * .74 + .04 + bias
    l.fill(m, rmp, np.clip(t, .03, .92), line=line, ink=ink)
    for i in range(n):
        a = rng.uniform(0, TAU)
        d = r * math.sqrt(rng.uniform(.04, .80))
        x, y = c[0] + math.cos(a) * d, c[1] + math.sin(a) * d
        k = -(math.cos(a) * .6 + math.sin(a) * .75) * d / r
        s = rng.uniform(.9, 1.5) * dab
        o = Ribbon([(x - s * 1.3, y + s * .3), (x, y - s * .5), (x + s * 1.3, y + s * .3)], [.4, s * 1.2, .4]).mask
        l.fill(both(o, m), rmp, np.clip(.56 + k * .52 + bias, .05, .98), thr=.42)
    return m


def bamboo(l, base, tip, w, seed=0, rmp=BAMBOO, seg=11., line=.9, ink=None, bias=0., cutang=44, hollow=True, phase=0.):
    """竹。節の白い粉の輪、斜めに削いだ鋭い口。"""
    b, t = np.array(base, float), np.array(tip, float)
    d = t - b
    L = np.linalg.norm(d)
    d = d / L
    q = np.array([-d[1], d[0]])
    if q[0] > 0:
        q = -q                                   # q=左
    h = w / 2
    sl = math.tan(math.radians(cutang)) * h
    s = (XX - b[0]) * d[0] + (YY - b[1]) * d[1]
    v = ((XX - b[0]) * q[0] + (YY - b[1]) * q[1]) / h   # +1=左(明)
    top = L - sl + v * -sl                       # 右が高い切り口
    x = ((s + phase) / seg) % 1
    bul = 1 + .10 * np.exp(-((np.minimum(x, 1 - x)) / .07) ** 2)
    m = ((np.abs(v) < bul) & (s > 0) & (s < top)).astype(np.float32)
    tn = .46 + .30 * np.cos((v - .42) * 1.5) - .16 + bias - .10 * x + (noise(6, seed, 2) - .5) * .06
    tn = np.where((v > .42) & (v < .66) & (x > .14) & (x < .84), .96 + bias, tn)
    tn = np.where(v < -.62, tn - .18, tn)
    l.fill(m, rmp, np.clip(tn, .03, .99), line=line, ink=ink)
    nk = m * (np.minimum(x, 1 - x) * seg < .62)
    l.fill(nk, rmp, .06, thr=.42)
    l.fill(m * (x * seg > .62) * (x * seg < 1.7), rmp, np.clip(.88 + .1 * v + bias, 0, .99), thr=.45)
    if hollow:
        e = b + d * (L - sl)
        rr = math.hypot(h, sl)
        a = math.degrees(math.atan2(*( (d * -sl + q * h)[::-1])))
        o = oval(e, rr * 1.0, h * .50, a)
        l.fill(o, ramp('#6f9a4a #b8d884 #eefabc #ffffe8'), .72, line=line * .7, ink=ink)
        l.fill(oval(e + d * .3, rr * .62, h * .24, a), rmp, .05, thr=.45)
    return m


# ================================================================ 花
def bloom(l, c, R, n=8, rows=3, rmp=BLOSSOM, squash=1., rot=0, line=.8, ink=None, seed=0, core=P.GOLDEN, notch=False, point=.0, width=1.25, bias=0., front=.0, vein=True):
    """幾重もの花弁が開いた花。squash<1 で斜めから見た形、point=花びらの先の尖り、front=手前の花弁の起き上がり。"""
    rng = np.random.default_rng(seed)
    for j in range(rows):
        k = 1 - j / rows * .72
        order = sorted(range(n), key=lambda i: math.sin(math.radians(rot + (i + .5 * (j % 2)) * 360 / n)))
        for i in order:
            a = math.radians(rot + (i + .5 * (j % 2)) * 360 / n + rng.uniform(-3, 3))
            L = R * k * rng.uniform(.94, 1.06)
            wd = L * width * math.pi / n * (1 + .22 * j)
            p = [(.06, 0, 1), (.30, -.36), (.66, -.50), (.92, -.30), (1.0 + point, 0, 1), (.92, .30), (.66, .50), (.30, .36)]
            if notch:
                p[4] = (.90, 0, 1)
            q = []
            for u, v, *z in p:
                x, y = u * L, v * wd
                X = x * math.cos(a) - y * math.sin(a)
                Y = (x * math.sin(a) + y * math.cos(a)) * squash
                if math.sin(a) > 0:
                    Y -= front * u * u * L * math.sin(a)
                q.append((c[0] + X, c[1] + Y - j * R * .05 * (1 - squash), *z))
            m = blob(q)
            dd = np.hypot(XX - c[0], (YY - c[1]) / max(squash, .35)) / L
            lit = -(math.cos(a) * .6 + math.sin(a) * .7)
            t = .34 + .34 * np.clip(dd, 0, 1.1) + .13 * lit + .05 * j + bias
            ac = np.abs(-(XX - c[0]) * math.sin(a) + (YY - c[1]) / max(squash, .35) * math.cos(a)) / max(wd, 1)
            t = t - .24 * np.clip(ac - .22, 0, 1)
            l.fill(m, rmp, np.clip(t, .03, .99), line=line, ink=ink)
            if vein and L > 9:
                e = [(c[0] + math.cos(a) * L * u, c[1] + math.sin(a) * L * u * squash - (front * u * u * L * math.sin(a) if math.sin(a) > 0 else 0) - j * R * .05 * (1 - squash)) for u in (.34, .56, .80)]
                l.fill(both(m, Ribbon(e, [.4, .9, .4]).mask), rmp, np.clip(.93 + bias, 0, .99), thr=.42)
    if core is not None:
        cr = R * .20
        cc = (c[0], c[1] - rows * R * .05 * (1 - squash))
        o = oval(cc, cr, cr * max(squash, .6))
        l.fill(o, core, np.clip(inflate(o, cr * .8, .3) * .8 + .1, 0, .99), line=line * .8, ink=ink)
        for i in range(9):
            a = i / 9 * TAU + .2
            l.fill(disc((cc[0] + math.cos(a) * cr * 1.25, cc[1] + math.sin(a) * cr * 1.25 * squash), max(.55, R * .035)), core, .86, line=.4, ink=ink, thr=.42)


def vine(l, p, w, seed=0, rmp=YOUNG, line=.9, ink=None, bias=0., leaves=4, L=8., spread=60, u0=.2, u1=.95):
    """節のある蔓。葉つき。"""
    r = Ribbon(p, w)
    mw = float(np.max(r.wd))
    t = inflate(r.mask, mw * .5, .35, amb=.1) * .72 + .02 + bias
    t = np.where((r.s / (mw * 1.9)) % 1 < .14, t - .24, t)
    t = np.where(np.abs(r.v + .1) < .10, t + .10, t)
    l.fill(r.mask, rmp, np.clip(t, .03, .95), line=line, ink=ink, thr=.44)
    if leaves:
        leafy(l, p, leaves, L, rmp=rmp, seed=seed, spread=spread, u0=u0, u1=u1, line=line * .8, ink=ink, tip=False)
    return r


# ================================================================ 氷・雪
def shard(l, p, hub, rmp=FROST, line=.9, ink='#0a1c44', bias=0., rng=None, light=(-.6, -.78), edge=True, spread=.42):
    """宝石のように面取りした氷片。p=外周の点列、hub=面が集まる点(複数なら最寄りへ)。面の向きで明暗が決まる。"""
    p = [np.array(q[:2], float) for q in p]
    m = poly(p)
    l.fill(m, rmp, .5, line=line, ink=ink)
    c = sum(p) / len(p)
    L = np.array(light)
    hubs = [np.array(h, float) for h in (hub if isinstance(hub[0], (tuple, list, np.ndarray)) else [hub])]
    for i in range(len(p)):
        a, b = p[i], p[(i + 1) % len(p)]
        mid = (a + b) / 2
        h = min(hubs, key=lambda z: np.linalg.norm(z - mid))
        e = b - a
        nn = np.array([e[1], -e[0]])
        nn = nn / (np.linalg.norm(nn) + 1e-6)
        if nn @ (mid - h) < 0:
            nn = -nn
        t = .50 + spread * float(nn @ L) + ((i * 37) % 7 - 3) * .022 + bias
        l.fill(poly([a, b, h]), rmp, np.clip(t, .05, .98))
    if edge:
        for i in range(len(p)):
            h = min(hubs, key=lambda z: np.linalg.norm(z - p[i]))
            l.fill(zig([p[i], h], [.4, .75]) * m, rmp, .97, thr=.42)
    return m


def facet_poly(l, tris, rmp=FROST, line=.9, ink='#0a1c44', edge=.55, et=.96):
    """手で割った面の並び [(点列, 明るさ), ...]。獣など複雑な結晶に。面の境に細い稜線が光る。"""
    m = union(*[poly(p) for p, _ in tris])
    l.fill(grow(m, .15), rmp, .4, line=line, ink=ink)
    for p, t in tris:
        q = poly(p)
        c = np.mean([v[:2] for v in p], 0)
        l.fill(q, rmp, np.clip(t - .010 * ((XX - c[0]) + (YY - c[1])), .02, .99))
    if edge:
        for p, t in tris:
            for i in range(len(p)):
                a, b = np.array(p[i][:2], float), np.array(p[(i + 1) % len(p)][:2], float)
                n = b - a
                if t > .5 and (n[0] * .78 - n[1] * .6) != 0:
                    l.fill(zig([a, b], edge) * m, rmp, min(t + .22, et), thr=.45)
    return m


def snowflake(l, c, R, rot=0, w=1.8, rmp=FROST, tone=.97, line=.8, ink='#0a1c44', squash=1., arms=2):
    """六花。小さく置く雪の結晶。"""
    ms = []
    for k in range(6):
        a = math.radians(rot + k * 60)
        d = np.array([math.cos(a), math.sin(a) * squash])
        ms.append(zig([c, tuple(np.array(c) + d * R)], [w, w * .7]))
        for j in range(arms):
            u = .45 + .30 * j
            b = np.array(c) + d * R * u
            for s in (-1, 1):
                e = a + s * math.radians(58)
                ms.append(zig([tuple(b), tuple(b + np.array([math.cos(e), math.sin(e) * squash]) * R * (.36 - .10 * j))], [w * .8, w * .5]))
    m = union(*ms)
    l.fill(m, rmp, tone, line=line, ink=ink, thr=.38)
    return m


def snowcap(l, m, h=2.6, rmp=P.SNOW, seed=0, line=.0):
    """形 m の上面に積もった雪。"""
    up = m * (1 - shift(m, 0, h))
    s = warp(up, .7, 3, seed)
    s = both(union(s, up), union(m, shift(m, 0, -.6)))
    l.fill(s, rmp, np.clip(.86 - .03 * (XX - 32) * .4, .4, .99), line=line, thr=.42)
    return s


def dust(l, lobes, rmp=P.SMOKE, seed=0, line=.9, ink=None, bias=0., puff=6):
    """小さな土ぼこり・雪煙。外側だけ縁取り、内側は瘤の明暗だけでつなぐ(smoke を小さく使うと石に見えるため)。"""
    from .energy import smoke
    k = Layer()
    smoke(k, lobes, rmp, line=0, bias=bias, puff=puff, seed=seed, size=.52)
    ik = hexrgb(ink) if ink is not None else rmp[0] * .45
    l.fill(k.hi, np.stack([ik, ik]), .5, line=line, ink=ik)
    l._over(k.rgb, k.a)


def slab(l, p, inset=1.8, rmp=ROCKY, seed=0, line=.9, ink=None, bias=0., crack=0, face=.60, k=.34, grain=.10, rot=0.):
    """面取りした石板・岩の塊。p=外周の点列(凸に近い形)。ふちの面が光の向きで明暗に割れ、表に割れ目が入る。"""
    rng = np.random.default_rng(seed)
    p = [np.array(q[:2], float) for q in p]
    m = poly(p)
    c = sum(p) / len(p)
    inn = []
    for q in p:
        d = c - q
        L = np.linalg.norm(d)
        inn.append(q + d / (L + 1e-6) * min(inset * rng.uniform(.8, 1.35), L * .6))
    lt = np.array([-.62, -.78])
    l.fill(m, rmp, .4, line=line, ink=ink)
    n = len(p)
    for i in range(n):
        j = (i + 1) % n
        e = p[j] - p[i]
        nn = np.array([e[1], -e[0]]) / (np.linalg.norm(e) + 1e-6)
        if nn @ ((p[i] + p[j]) / 2 - c) < 0:
            nn = -nn
        l.fill(poly([p[i], p[j], inn[j], inn[i]]), rmp, np.clip(.50 + k * 1.15 * float(nn @ lt) + bias, .04, .97))
    size = math.sqrt(max(float(m.sum()) / S / S, 1))
    f = noise(max(size * .4, 2), seed + 3, 2)
    t = face + bias - .20 * ((XX - c[0]) * .6 + (YY - c[1]) * .8) / size + (f - .5) * 2 * grain
    l.fill(poly(inn), rmp, np.clip(t, .05, .95))
    for i in range(crack):
        a = inn[int(rng.integers(n))]
        b = c + rng.uniform(-.22, .22, 2) * size
        q = (a + b) / 2 + rng.uniform(-.10, .10, 2) * size
        l.fill(zig([a, q, b], [1.2, .9, .3]) * m, rmp, .06, thr=.45)
        l.fill(shift(zig([a, q, b], [1.2, .9, .3]), .8, .8) * poly(inn) * (1 - zig([a, q, b], [1.4, 1.0, .4])), rmp, np.clip(.84 + bias, 0, .98), thr=.5)
    return m


def quad(c, w, h, rot=0, seed=0, jit=.10, n=4):
    """slab 用の、少しいびつな四角(または n 角)。"""
    rng = np.random.default_rng(seed)
    q = [(-.5, -.5), (.5, -.5), (.5, .5), (-.5, .5)] if n == 4 else \
        [(-.5, -.30), (-.28, -.5), (.30, -.5), (.5, -.26), (.5, .30), (.26, .5), (-.32, .5), (-.5, .24)]
    return move([((x + rng.uniform(-jit, jit)) * w, (y + rng.uniform(-jit, jit)) * h) for x, y in q], c, rot)


def oni_face(l, c, s=1., rmp=ROCKY, eye=('#7a1408', '#ff9a30', '#fff0a0'), line=.9, ink=None, bias=0.):
    """鬼瓦の顔(正面)。つの・怒り眉・大きな鼻・牙。幅およそ 34*s。"""
    T = lambda p, f=False: move(p, c, 0, s, f)

    def part(p, r, b=0., f=False, ln=line):
        m = blob(T(p, f))
        l.fill(m, rmp, np.clip(inflate(m, r * s, .4, amb=.08) * .86 + .04 + b + bias, .03, .98), line=ln, ink=ink)
        return m
    for f in (False, True):
        # つの・耳の巻き毛
        part([(-6, -9, 1), (-9, -15), (-15, -20, 1), (-15.4, -13), (-12, -7), (-8, -5, 1)], 3, .08, f)
        part([(-11, -3), (-16.6, -5), (-18, 0), (-15, 2.4), (-18, 6), (-14, 9.6), (-10, 7)], 2.6, -.06, f)
    part([(0, -10.6), (-8, -9), (-13, -3), (-13.4, 5), (-10, 11.6), (-4, 15), (0, 15.6), (4, 15), (10, 11.6), (13.4, 5), (13, -3), (8, -9)], 5, -.05)
    # 目のくぼみと眼光
    for f in (False, True):
        l.fill(blob(T([(-1.8, 0, 1), (-5, -4), (-11, -4.6), (-12, -.6), (-8, 3), (-3, 2.6)], f)), rmp, .03)
        e = blob(T([(-2.8, .6, 1), (-6, -1.8), (-10.4, -2.4, 1), (-8.6, 1.4), (-5, 2.2)], f))
        l.fill(e, ramp(*eye), .5, line=.4)
        l.fill(disc(T([(-6.6, .2)], f)[0], 1.2 * s), ramp(*eye), .95, thr=.42)
    # 口
    l.fill(blob(T([(-9, 7.4, 1), (-4, 5.8), (0, 6.6), (4, 5.8), (9, 7.4, 1), (7, 12), (0, 13.4), (-7, 12)])), rmp, .02, line=.5, ink=ink)
    for x in (-3.4, -1.1, 1.1, 3.4):
        l.fill(poly(T([(x - 1.0, 6.4), (x + 1.0, 6.4), (x + .8, 9.2), (x - .8, 9.2)])), P.BONE, .72, thr=.45)
    for f in (False, True):
        for x, y0, y1, w in ((-6.4, 6.0, 12.4, 3.0), (-3.8, 13.0, 8.6, 2.4)):
            l.fill(poly(T([(x - w / 2, y0), (x + w / 2, y0), (x + .1, y1)], f)), P.BONE, .84 if not f else .70, line=.5, ink=ink)
        # 眉・頬
        part([(-1, -2.6, 1), (-4, -7), (-10, -9.4), (-15, -8, 1), (-12, -4.6), (-7, -3.6)], 2, .12, f, line * .8)
        part([(-8, 4.6), (-12, 3.4), (-12.6, 7.4), (-10, 9.6), (-8, 7.4)], 2, .05, f, line * .6)
    part([(0, -4), (-2.4, 1), (-4.8, 3.4), (-3.4, 6), (0, 5.4), (3.4, 6), (4.8, 3.4), (2.4, 1)], 2.4, .10, ln=line * .8)
    for sx in (-2.2, 2.2):
        l.fill(oval(T([(sx, 4.6)])[0], 1.0 * s, .7 * s), rmp, .02, thr=.42)


def rope(l, p, w, rmp=BARK, seed=0, pitch=7., line=1., ink=None, bias=0., grain=.14, hand_=1, leaves=0):
    """よじれ合わさった木(根・樹龍の胴)。より目に沿って明暗が巻く。"""
    r = Ribbon(p, w)
    mw = float(np.max(r.wd))
    x = (r.s / pitch + hand_ * r.v * .62 + (noise(6, seed + 1, 2) - .5) * .25) % 1
    b = inflate(r.mask, mw * .5, .4, amb=.08) * .72 + .04
    f = flow(r, seed, max(2.4, mw * .3), 9)
    t = b + .20 * np.sin(np.clip((x - .10) / .9, 0, 1) * math.pi) - .08 + (f - .5) * 2 * grain + bias
    t = np.where(x < .13, .06, t)
    t = np.where((x > .24) & (x < .36) & (r.v * 1. < .5), t + .12, t)
    l.fill(r.mask, rmp, np.clip(t, .03, .98), line=line, ink=ink, thr=.46)
    return r


def portrait(l, c=(32, 32), s=1., cloth=P.CLOTH, skin=P.SKIN, plate=P.IRON, band=P.NAVY, ink=None, line=.9, eyes=None, grain=None, clip=None):
    """正面の忍びの胸像(頭巾・覆面・額当て)。grain を渡すと全体に木目などの模様を足す。clip で半面だけ描ける。"""
    k = Layer()
    T = lambda p: [(c[0] + q[0] * s, c[1] + q[1] * s, *q[2:]) for q in p]

    def part(p, rmp, r, b=0., ln=line, gr=1.):
        m = blob(T(p))
        t = inflate(m, r * s, .6) * .82 + .02 + b
        if grain is not None:
            t = t + (grain - .5) * .5 * gr
        k.fill(m, rmp, np.clip(t, .02, .98), line=ln, ink=ink)
        return m
    part([(-25, 35, 1), (-23, 23), (-15, 16), (-6, 13), (0, 14), (6, 13), (15, 16), (23, 23), (25, 35, 1)], cloth, 9)
    for sg in (-1, 1):
        k.fill(Ribbon(T([(sg * 9, 14), (sg * 4, 22), (-sg * 3, 32)]), 2.6 * s).mask, cloth, .86, line=.6, ink=ink)
    part([(0, -20), (-9, -17.6), (-13.4, -9), (-12.6, 2), (-9, 10), (-4, 15), (0, 16), (4, 15), (9, 10), (12.6, 2), (13.4, -9), (9, -17.6)], cloth, 8, .03)
    part([(-9.6, -5), (0, -7), (9.6, -5), (9, 2.4), (0, 4), (-9, 2.4)], skin, 6, .06, .7, .6)
    part([(-10.6, 1.8, 1), (-5, .4), (0, -.4), (5, .4), (10.6, 1.8, 1), (9, 8), (4.6, 13), (0, 14.4), (-4.6, 13), (-9, 8)], cloth, 7, .05, .7)
    for sg in (-1, 1):
        e = blob(T([(sg * 1.8, -.8, 1), (sg * 4, -2.8), (sg * 7.8, -3.8, 1), (sg * 7, -.6), (sg * 4.2, .4)]))
        if eyes is None:
            k.fill(e, '#ffffff', .9, line=.5, ink='#120a14')
            k.fill(disc(T([(sg * 4.6, -1.5)])[0], 1.15 * s), P.INK, .1, thr=.4)
        else:
            k.fill(e, ramp(eyes, '#ffffff'), .4, line=.5, ink='#0a1408')
        k.fill(Ribbon(T([(sg * 1.6, -2.8), (sg * 5, -4.6), (sg * 8.6, -5.4)]), 1.3 * s).mask, P.INK, .2, thr=.42)
    hb = Ribbon(T([(-13.6, -8.6), (0, -11.6), (13.6, -8.6)]), 5.4 * s)
    k.fill(hb.mask, band, np.clip(.55 - .2 * hb.v + (0 if grain is None else (grain - .5) * .5), 0, .95), line=.7, ink=ink)
    k.fill(poly(T([(-6.6, -14), (6.6, -14), (7.2, -8.2), (-7.2, -8.2)])), plate, np.clip(.56 + (.34 * np.sin((XX - YY * .6) * .5) if grain is None else (grain - .5) * .6), 0, .98), line=.6, ink=ink)
    if clip is not None:
        k.clip(clip)
    l._over(k.rgb, k.a)
    l.hi = np.maximum(l.hi, k.hi)
    return k
