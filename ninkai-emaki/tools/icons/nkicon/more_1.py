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


def bamboo(l, base, tip, w, seed=0, rmp=BAMBOO, seg=11., line=.9, ink=None, bias=0., cutang=52, hollow=True, phase=0.):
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
