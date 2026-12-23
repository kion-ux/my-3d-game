"""力と自然: 炎・雷・水・煙・風・岩・氷・葉・筆の一振り。"""
import math
import numpy as np
from scipy import ndimage as ndi
from scipy.spatial import cKDTree
from .core import (N, S, W, XX, YY, TAU, Layer, Ribbon, arc, blob, both, crisp, curve, cut, disc, dist_in, dist_out, down,
                   grow, hexrgb, inflate, noise, oval, poly, ramp, spiral, streak, union, warp)
from . import palette as P


# ================================================================ 炎
def lick(u):
    """炎の舌の太さ。根元で少し絞れ、腹がふくらみ、先が針のように尖る。"""
    return (.62 + .38 * min(u * 3.2, 1)) * (1 - u) ** .75


def flame_field(tongues, amp=1.3, cell=7, seed=0, cool=.72, roots=()):
    """炎の温度場 0..1。tongues = [(点列, 太さ), ...]。根元が熱く、先とふちが冷たい。"""
    f = np.zeros((N, N), np.float32)
    for p, w in tongues:
        r = Ribbon(p, lambda u, w=w: max(w * lick(u), .05))
        k = r.mask * (1 - np.abs(r.v) ** 1.7) * (1 - cool * r.u ** 1.15)
        f = (f ** 5 + k ** 5) ** .2
    for c, rad in roots:
        d = np.clip(1 - np.sqrt((XX - c[0]) ** 2 + (YY - c[1]) ** 2) / rad, 0, 1)
        f = np.maximum(f, np.minimum(d * 1.7, 1))
    return warp(f, amp, cell, seed)


def flame(layer, tongues, rmp=P.FIRE, amp=1.3, cell=7, seed=0, cool=.72, roots=(), gain=1.12, gam=.8, cutoff=.05, line=0, alpha=1.):
    """炎を塗る。色の帯がそのまま筆致になる。戻り値は形(光らせる時に使う)。"""
    f = flame_field(tongues, amp, cell, seed, cool, roots)
    m = (f > cutoff).astype(np.float32)
    t = np.clip((f - cutoff) / (1 - cutoff), 0, 1) ** gam * gain
    layer.fill(m, rmp, np.clip(t, 0, .999), line=line, alpha=alpha)
    return m


def fan(base, ang, spread, n, length, width, seed=0, curl=.25, jitter=.3, side=0):
    """1点から扇に広がる炎の舌の束。ang は中心の向き(度、-90=上)。"""
    rng = np.random.default_rng(seed)
    out = []
    for i in range(n):
        k = 0 if n == 1 else i / (n - 1) * 2 - 1
        a = math.radians(ang + k * spread)
        L = length * (1 - abs(k) * .45) * (1 + rng.uniform(-jitter, jitter))
        c = curl * L * (rng.uniform(-1, 1) if side == 0 else side)
        b = np.array(base, float) + np.array([-math.sin(math.radians(ang)), math.cos(math.radians(ang))]) * k * width * .45
        d = np.array([math.cos(a), math.sin(a)])
        q = np.array([-d[1], d[0]])
        out.append(([tuple(b), tuple(b + d * L * .4 + q * c * .5), tuple(b + d * L * .75 + q * c * .1), tuple(b + d * L - q * c * .7)],
                    width * (1 - abs(k) * .3) * rng.uniform(.8, 1.1)))
    return out


def embers(icon, center, r, n=14, ang=-90, spread=60, seed=0, col='#fff0b0', halo='#ff7a20', rmin=.35):
    """火の粉。中心から ang±spread の扇へ散る。"""
    rng = np.random.default_rng(seed)
    q = []
    for _ in range(n):
        a = math.radians(ang + rng.uniform(-spread, spread))
        d = r * rng.uniform(rmin, 1)
        q.append((center[0] + math.cos(a) * d, center[1] + math.sin(a) * d, rng.choice([0, 0, 1, 1, 2])))
    icon.sparks(q, col, halo)


# ================================================================ 雷
def jag(a, b, n=6, amp=5., seed=0, even=.25):
    """a→b のギザギザ。振れは左右交互で、長短が混ざる。"""
    rng = np.random.default_rng(seed)
    a, b = np.array(a, float), np.array(b, float)
    d = b - a
    q = np.array([-d[1], d[0]]) / (np.linalg.norm(d) + 1e-6)
    t = (np.arange(1, n) + rng.uniform(-even, even, n - 1)) / n
    sg = 1 if rng.random() < .5 else -1
    out = [tuple(a)]
    for i, k in enumerate(t):
        out.append(tuple(a + d * k + q * amp * sg * rng.uniform(.45, 1)))
        sg = -sg
    return out + [tuple(b)]


def zig(p, w):
    """折れ線を、角の立った太さの変わる帯にする。w は太さか [始,…,終]。"""
    p = np.asarray(p, float)
    n = len(p)
    wd = np.full(n, w, float) if np.isscalar(w) else np.interp(np.linspace(0, 1, n), np.linspace(0, 1, len(w)), w)
    m = np.zeros((N, N), np.float32)
    nr = []
    for i in range(n):
        a = p[max(i - 1, 0)]
        b = p[min(i + 1, n - 1)]
        d0 = p[i] - a
        d1 = b - p[i]
        d0 = d0 / (np.linalg.norm(d0) + 1e-6)
        d1 = d1 / (np.linalg.norm(d1) + 1e-6)
        t = d0 + d1
        t = t / (np.linalg.norm(t) + 1e-6)
        q = np.array([-t[1], t[0]])
        s = max(abs(q @ np.array([-d1[1], d1[0]])), abs(q @ np.array([-d0[1], d0[0]])), .5)
        nr.append(q * wd[i] / 2 / s)
    for i in range(n - 1):
        m = np.maximum(m, poly([p[i] + nr[i], p[i + 1] + nr[i + 1], p[i + 1] - nr[i + 1], p[i] - nr[i]]))
    return m


def forks(p, n=3, length=11, seed=0, w=1.4, spread=50):
    """主の稲妻 p から枝分かれする細い稲妻 [(点列, 太さ)]。"""
    rng = np.random.default_rng(seed)
    p = np.asarray(p, float)
    out = []
    for k in range(n):
        i = 1 + int((k + rng.uniform(.1, .9)) / n * (len(p) - 2))
        i = min(i, len(p) - 2)
        d = p[-1] - p[0]
        a = math.atan2(d[1], d[0]) + math.radians(rng.choice([-1, 1]) * rng.uniform(.5, 1) * spread)
        L = length * rng.uniform(.6, 1.1)
        e = p[i] + np.array([math.cos(a), math.sin(a)]) * L
        out.append((jag(p[i], e, 3, L * .18, seed * 7 + k), [w, .5]))
    return out


def bolt(icon, bolts, rmp=P.BOLT, glow='#5a5cff', gr=9, gs=.85, halo=1.5, core=True, mid=.5):
    """稲妻を描く。bolts = [(点列, 太さ), ...]。暗い縁→青紫→淡青→白熱の芯。"""
    ms = [zig(p, w) for p, w in bolts]
    m = union(*ms)
    if gr:
        icon.glow(grow(m, .8), glow, gr, gs)
    l = Layer()
    l.fill(grow(m, halo), rmp, .30, thr=.45)
    l.fill(grow(m, mid), rmp, .58, thr=.45)
    if core:
        l.fill(m, rmp, .97, thr=.42)
    icon.put(l)
    return m


def burst(c, r0, r1, n=8, seed=0, rot=0, jitter=.3, thin=.42):
    """放射状のとげの星(当たりの閃光)。r0=谷、r1=先。"""
    rng = np.random.default_rng(seed)
    q = []
    for i in range(n):
        a = math.radians(rot) + i / n * TAU
        r = r1 * (1 - jitter * rng.random() - (.34 if i % 2 else 0))
        q.append((c[0] + math.cos(a) * r, c[1] + math.sin(a) * r))
        b = a + TAU / n / 2
        q.append((c[0] + math.cos(b) * r0 * thin * 2.0, c[1] + math.sin(b) * r0 * thin * 2.0))
    return poly(q)


def flare(icon, c, r, rmp=P.BOLT, n=8, seed=0, rot=10, glow='#7a80ff', gs=.8):
    """閃光を3段の星で描く。"""
    a = burst(c, r * .34, r, n, seed, rot)
    if gs:
        icon.glow(a, glow, r * .9, gs)
    l = Layer()
    l.fill(a, rmp, .5)
    l.fill(burst(c, r * .27, r * .74, n, seed, rot), rmp, .78)
    l.fill(burst(c, r * .2, r * .5, n, seed, rot), rmp, .99)
    icon.put(l)
    return a


# ================================================================ 水
def stream(layer, p, w, rmp=P.WATER, seed=0, lines=3, base=.42, line=.8, gloss=.95, foam=0., v_light=-.45, cap=True, taper=True, alpha=1.):
    """流れる水の帯。流れに沿う明暗の筋と、光の当たる側の白い反射を持つ。"""
    r = Ribbon(p, w, cap=cap)
    wob = (noise(9, seed, 2) - .5) * 1.1
    v = r.v + wob * .35
    t = base + .20 * (1 - np.abs(r.v - v_light)) - .16 * np.clip(r.v, 0, 1)
    for i in range(lines):
        c = -.75 + 1.5 * (i + .5) / lines
        ph = ((r.s / 17 + i * .37 + seed * .13) % 1)
        wd = .13 * np.sin(np.clip(ph / .8, 0, 1) * math.pi)
        t = np.where(np.abs(v - c) < wd, t + (.26 if i % 2 == 0 else -.2), t)
    ph = (r.s / 23 + .2) % 1
    hl = (np.abs(v - v_light) < .12 * np.sin(np.clip(ph / .86, 0, 1) * math.pi))
    t = np.where(hl, gloss, t)
    if foam:
        t = np.where(np.abs(v) > 1 - foam * (.6 + noise(4, seed + 3, 1)), .93, t)
    layer.fill(r.mask, rmp, np.clip(t, 0, .999), line=line, alpha=alpha)
    return r


def claw(c, ang, size, bend=1, w=.42):
    """波頭の爪 1 本。ang へ伸び、bend の向きへ巻く。"""
    a = math.radians(ang)
    q = [(0, 0), (.45, -.10 * bend), (.85, .12 * bend), (1.0, .50 * bend), (.82, .78 * bend)]
    ca, sa = math.cos(a), math.sin(a)
    p = [(c[0] + (x * ca - y * sa) * size, c[1] + (x * sa + y * ca) * size) for x, y in q]
    return Ribbon(p, [size * w, size * w * .95, size * w * .7, size * w * .42, .4]).mask


def crest(layer, path, size=6, n=8, seed=0, bend=1, lean=0, rmp=P.FOAM, line=.7, drops=True, ink='#10386e', out=-90, both_ends=(1, 1)):
    """波頭: path に沿って白い爪を並べ、根元を泡でつなぐ。out は path の向きに対する爪の角度。"""
    rng = np.random.default_rng(seed)
    r = Ribbon(path, 1.)
    ms = []
    dr = []
    for i in range(n):
        u = (i + .5 + rng.uniform(-.2, .2)) / n
        c, t, _ = r.at(u)
        a = math.degrees(math.atan2(t[1], t[0])) + out + lean + rng.uniform(-14, 14)
        k = size * rng.uniform(.75, 1.25) * (both_ends[0] + (both_ends[1] - both_ends[0]) * u)
        ms.append((c, a, k))
        e = np.array(c) + np.array([math.cos(math.radians(a + 18 * bend)), math.sin(math.radians(a + 18 * bend))]) * k * rng.uniform(1.35, 1.8)
        dr.append((e, rng.uniform(.5, .95)))
    root = Ribbon(path, [size * .5 * both_ends[0], size * .75, size * .5 * both_ends[1]]).mask
    bub = union(*[disc(c, k * rng.uniform(.24, .4)) for c, a, k in ms])
    cl = union(*[claw(c, a, k, bend) for c, a, k in ms])
    allm = union(root, bub, cl)
    t = inflate(allm, 2.2, .35, amb=.3) * .95 + .16
    layer.fill(allm, rmp, np.clip(t, 0, .999), line=line, ink=ink)
    if drops:
        d = union(*[disc(e, q) for e, q in dr])
        layer.fill(d, rmp, .85, line=.5, ink=ink)
    return allm


def drops(layer, items, rmp=P.WATER, line=.7, ink='#0a2450'):
    """しずく。items=[(x, y, 大きさ, 向き(度))]。向きの逆へ尾を引く。"""
    for x, y, r, a in items:
        b = math.radians(a)
        d = np.array([math.cos(b), math.sin(b)])
        c = np.array([x, y])
        m = Ribbon([tuple(c + d * r * .2), tuple(c - d * r * 1.2), tuple(c - d * r * 2.8)], [r * 2, r * 1.3, .3]).mask
        layer.fill(m, rmp, inflate(m, r * 1.1, .3) * .7 + .18, line=line, ink=ink)
        if r > 1.2:
            layer.fill(disc((x - r * .35, y - r * .35), r * .34), rmp, .99, thr=.3)


# ================================================================ 煙・風・筆
def smoke(layer, lobes, rmp=P.SMOKE, line=.6, bias=0., puff=7, ink=None, seed=0, soft=.12, size=.46):
    """入道雲のような煙。lobes=[(x, y, 半径[, 明るさ])] を奥から順に。

    1つの塊ごとに小さな瘤(puff 個)を縁へ付け、上を明るく下を暗く塗る。瘤の重なりだけで「もくもく」を見せる。
    """
    rng = np.random.default_rng(seed)
    for i, q in enumerate(lobes):
        x, y, r = q[:3]
        k = (q[3] if len(q) > 3 else 0) + bias
        subs = []
        a0 = rng.random() * TAU
        for j in range(puff if r > 3 else 0):
            a = a0 + j / puff * TAU + rng.uniform(-.25, .25)
            d = r * rng.uniform(.60, .74)
            subs.append((x + math.cos(a) * d, y + math.sin(a) * d, r * size * rng.uniform(.8, 1.2)))
        subs.sort(key=lambda s: s[1] - s[0] * .3)
        parts = subs[:len(subs) // 2] + [(x, y, r * .76)] + subs[len(subs) // 2:]
        m = union(*[disc((px, py), pr) for px, py, pr in parts])
        # まとまり全体の明暗 + 瘤ごとの明暗
        t = np.zeros((N, N), np.float32)
        for px, py, pr in parts:
            dx, dy = (XX - px) / pr, (YY - py) / pr
            o = dx * dx + dy * dy <= 1
            v = .50 - (dx * .20 + dy * .30) + .10 * (1 - dx * dx - dy * dy)
            t = np.where(o, v, t)
        dx, dy = (XX - x) / r, (YY - y) / r
        t = t - (dx * .10 + dy * .17) + (noise(max(r * .6, 2), seed + i, 2) - .5) * soft + k
        layer.fill(m, rmp, np.clip(t, 0, .999), line=line, ink=ink)


def brush(p, w, seed=0, dry=.55, bristles=9, head=.0, raw=False):
    """かすれのある筆の一振り。終わりへ行くほど毛筋に割れる。w は Ribbon と同じ。"""
    r = Ribbon(p, w)
    rng = np.random.default_rng(seed)
    g = rng.random((4, 64)).astype(np.float32)
    vv = np.clip((r.v + 1) / 2, 0, 1) * bristles
    n1 = ndi.map_coordinates(g, [np.zeros_like(vv) + r.u * 1.6, vv + 4], order=1, mode='wrap')
    n2 = noise(5, seed + 5, 2)
    ink = n1 * .75 + n2 * .25
    th = dry * np.clip((r.u - .25) / .75, 0, 1) ** 1.1 + head * np.clip(1 - r.u / .15, 0, 1)
    m = r.mask * (ink > th * 1.05)
    return (m.astype(np.float32), r) if raw else m.astype(np.float32)


def swoosh(icon, p, w, rmp, seed=0, dry=.5, tone=.6, alpha=1., bristles=9):
    """動きの筆線。始点(濃い)→終点(かすれ)。"""
    m, r = brush(p, w, seed, dry, bristles, raw=True)
    t = tone + .25 * (1 - r.u) - .2 * np.abs(r.v)
    icon.fill(m, rmp, np.clip(t, 0, .999), alpha=alpha, thr=.45)
    return m


def gust(layer, p, w, rmp=P.WIND, line=.6, tone=.75, hook=True):
    """風の帯: 三日月状に太って細る筋。"""
    r = Ribbon(p, lambda u: max(w * math.sin(min(max(u, .02), .98) * math.pi) ** .7, .4))
    t = tone + .25 * (-r.v) * .8 - .15 * r.u
    layer.fill(r.mask, rmp, np.clip(t, 0, .999), line=line)
    return r


# ================================================================ 岩・氷・葉
def facets(m, seed=0, cells=9, spread=.34, crack=.55, light=(-.6, -.75), open_=.62):
    """面 m を不揃いな割れ面で刻んだ明るさと、割れ目の線。open_ は割れ目が見える割合。"""
    rng = np.random.default_rng(seed)
    ys, xs = np.nonzero(m > .5)
    if len(xs) == 0:
        return m * 0, m * 0
    q = np.stack([xs, ys], 1)[rng.choice(len(xs), cells * 14)] / S
    R = math.sqrt(len(xs) / S / S / cells)
    keep = [q[0]]
    for c in q[1:]:
        if min(np.linalg.norm(c - o) for o in keep) > R * rng.uniform(.35, 1.0):
            keep.append(c)
    keep = np.array(keep[:int(cells * 1.6)])
    wx = XX + (noise(6, seed + 2, 2) - .5) * 1.8
    wy = YY + (noise(6, seed + 3, 2) - .5) * 1.8
    # 縦横に伸び縮みさせた距離で、細長い面も混ぜる
    a = rng.uniform(0, math.pi)
    ca, sa, k = math.cos(a), math.sin(a), 1.7
    M = np.array([[ca * k, sa * k], [-sa, ca]])
    dd, ii = cKDTree(keep @ M.T).query(np.stack([wx.ravel(), wy.ravel()], 1) @ M.T, k=2)
    i0 = ii[:, 0].reshape(N, N)
    edge = (dd[:, 1] - dd[:, 0]).reshape(N, N)
    c0 = np.array([xs.mean(), ys.mean()]) / S
    rel = (keep - c0) / (math.sqrt(len(xs)) / S * .6)
    l = np.array(light) / np.linalg.norm(light)
    base = .5 + (rel @ l) * spread + rng.uniform(-.14, .14, len(keep))
    t = base[i0]
    tilt = rng.uniform(-.05, .05, (len(keep), 2)) + l * .03
    t = t + (XX - keep[i0, 0]) * tilt[i0, 0] + (YY - keep[i0, 1]) * tilt[i0, 1]
    vis = noise(9, seed + 4, 2) < .5 + (open_ - .5) * .9
    return np.clip(t, .02, .98).astype(np.float32), ((edge < crack * 1.5) * vis * m).astype(np.float32)


def rock(layer, m, rmp=P.STONE, seed=0, cells=9, line=.9, spread=.34, crack=.55, ink=None, bias=0., glow=None):
    """割れ面のある岩。glow にランプを渡すと、割れ目が灼けて光る。"""
    t, c = facets(m, seed, cells, spread, crack)
    t = t + (noise(3, seed + 9, 2) - .5) * .12
    layer.fill(m, rmp, np.clip(t + bias, .02, .98), line=line, ink=ink)
    if glow is None:
        layer.fill(c, rmp, .04, thr=.45)
    else:
        layer.fill(grow(c, .35) * m, glow, .45, thr=.4)
        layer.fill(c, glow, .8, thr=.45)
    e = m * cut(np.ones_like(m), np.roll(np.roll(m, S, 0), S, 1))
    layer.fill(e, rmp, .93, thr=.45)
    return m


def ice(layer, m, seed=0, cells=6, rmp=P.ICE, line=.9, bias=.08, ink='#0e2450'):
    """氷の塊: 硬い面と、面の境の白い稜線、内側の澄んだ暗がり。"""
    t, c = facets(m, seed, cells, .38, .5)
    d = np.clip(dist_in(m) / 5, 0, 1)
    layer.fill(m, rmp, np.clip(t + bias - d * .12, .02, .98), line=line, ink=ink)
    layer.fill(c, rmp, .82, thr=.4)
    e = m * cut(np.ones_like(m), np.roll(np.roll(m, S, 0), S, 1))
    layer.fill(e, rmp, .99, thr=.4)


def crystal(layer, base, tip, w, rmp=P.ICE, line=.9, ink='#0e2450', side=.3, shoulder=.72):
    """六角柱の結晶(氷柱・氷針・黒曜石)。base→tip へ尖る。左上の面が明るい。"""
    b, t = np.array(base, float), np.array(tip, float)
    d = t - b
    L = np.linalg.norm(d)
    d /= L
    q = np.array([-d[1], d[0]])
    if q @ np.array([-.6, -.75]) < 0:
        q = -q
    h = w / 2
    s = b + d * L * shoulder
    o = [b + q * h * .8, s + q * h, t, s - q * h, b - q * h * .8]
    m = poly(o)
    layer.fill(m, rmp, .5, line=line, ink=ink)
    layer.fill(poly([b + q * h * .8, s + q * h, t, s + q * h * side, b + q * h * side]), rmp, .84)
    layer.fill(poly([b - q * h * side, s - q * h * side * 1.1, t, s - q * h, b - q * h * .8]), rmp, .22)
    layer.fill(line_([b + q * h * side, s + q * h * side, t], .55), rmp, .99, thr=.35)
    return m


def line_(p, w):
    return zig(p, w)


def leaf(layer, c, ang, L, w, rmp=P.LEAF, line=.7, vein=True, ink=None):
    """葉 1 枚(先が尖り、中央の筋で明暗が割れる)。"""
    a = math.radians(ang)
    d = np.array([math.cos(a), math.sin(a)])
    b = np.array(c, float) - d * L / 2
    e = np.array(c, float) + d * L / 2
    q = np.array([-d[1], d[0]])
    m_ = (b + e) / 2 + q * L * .06
    r = Ribbon([tuple(b), tuple(m_), tuple(e)], lambda u: max(w * math.sin(min(u * 1.05, 1) ** .8 * math.pi) ** .85, .3))
    s = 1 if (q @ np.array([-.6, -.75])) > 0 else -1
    t = .5 + .24 * np.sign(r.v) * s - .1 * np.abs(r.v)
    layer.fill(r.mask, rmp, t, line=line, ink=ink)
    if vein:
        layer.fill(Ribbon([tuple(b), tuple(m_), tuple(e)], .5).mask, rmp, .9, thr=.42)
    return r.mask


def petal(layer, c, ang, L, w, rmp=P.SAKURA, line=.6, notch=True, ink=None):
    """桜の花びら 1 枚。先の切れ込みつき。"""
    from .core import move
    q = [(-.5, 0, 1), (-.1, -.42), (.34, -.44), (.5, -.14, 1), (.36 if notch else .56, 0, 1), (.5, .14, 1), (.34, .44), (-.1, .42)]
    q = move([(x * L, y * w, *k) for x, y, *k in q], c, ang)
    m = blob(q)
    t = .35 + .5 * inflate(m, w * .5, .3) + .1
    layer.fill(m, rmp, np.clip(t, 0, .99), line=line, ink=ink)
    return m


def bubble(layer, c, r, rmp=P.WATER, line=.6, ink='#0a2450', hollow=True):
    """泡: ふちと左上の反射だけの輪。"""
    m = disc(c, r)
    if hollow:
        layer.fill(cut(m, disc(c, r - max(.75, r * .22))), rmp, .72, thr=.4)
    else:
        layer.fill(m, rmp, .5, line=line, ink=ink)
    if r > 1.4:
        layer.fill(disc((c[0] - r * .4, c[1] - r * .4), r * .28), rmp, .99, thr=.25)
