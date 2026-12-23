"""岩・氷・砂・熔岩: 固い物は面で塗った立体を回し、地面の痕は広がる順番をBに持たせる"""
import numpy as np
from scipy import ndimage as ndi

from nkfx import noise, poly, puff, stroke
from nkfx.core import (bands, compose, grid, in_pow, lerp, out_pow, pixelate, rank01, sat, smax, smooth, sprite)

TAU = 2 * np.pi
R = np.random.default_rng
LV = (0.10, 0.32, 0.54, 0.76, 1.0)


def solid(o, ss, seed=0, z=0.0, tex=None, edges=(.30, .46, .62, .80), lv=LV, add=0.0, alpha=1.0, rim=True, min_px=3, scale=3):
    """面の明るさを段に。面の境に明るい稜線を1本入れて欠けた角を見せる"""
    L = o["lum"].copy()
    if tex is not None:
        L = L + tex * o["mask"]
    b = np.digitize(L, edges).astype(np.int16)
    if rim:
        f = o["fid"]
        k = max(1, ss // 2)
        N = o["N"][np.maximum(f, 0)]
        fx = np.roll(f, -k, 0)
        diff = (np.abs(N - o["N"][np.maximum(fx, 0)]).sum(-1) > .35) & (fx >= 0) & o["mask"]
        b[diff & (o["lum"] > .50)] = np.minimum(b[diff & (o["lum"] > .50)] + 1, 4)
    b[~o["mask"]] = -1
    return compose(pixelate(b, 5, ss, .5, keep=2, min_px=min_px), lv, add, alpha, seed=seed, z=z, scale=scale)


def _chip(seed, squash, size=48, r=.80, n=13):
    rng = R(seed)
    V, F = poly.rock(rng, n, squash, .30)
    V = V / np.abs(V).max() * r * .92
    ax = rng.normal(size=3)
    X, Y = grid(size, 6)
    fr = []
    for i in range(16):
        P = V @ (poly.spin(ax, 360 * i / 16) @ poly.rot(20, 30, 10)).T
        P = P / max(1, np.abs(P[:, :2]).max() / .86)
        o = poly.draw(P, F, size, 6, persp=.15)
        fr.append(solid(o, 6, seed, tex=noise.fbm(X * 4, Y * 4, 3 + 0 * i, octaves=2, seed=seed) * .07))
    return np.array(fr)


for _i, (_sd, _sq) in enumerate(((3, (1, .8, .7)), (8, (.7, 1.1, .6)), (15, (1.1, .55, .8)), (22, (.9, .9, .9)))):
    def _f(sd=_sd, sq=_sq):
        return _chip(sd, sq)
    sprite(f"rock_chip_{_i + 1}", "土", 48, 16, 20, True, ramp="earth", use="回りながら飛ぶ岩の欠片")(_f)


@sprite("rock_pebble", "土", 32, 8, 16, True, ramp="earth", use="小石。大量に散らす")
def rock_pebble():
    return _chip(31, (1, .85, .8), 32, .62, 10)[::2]


@sprite("rock_burst", "土", 128, 24, 30, ramp="earth", use="岩が砕けて飛び散る。岩拳・土壁の崩れ")
def rock_burst():
    rng = R(44)
    J = []
    for k in range(26):
        V, F = poly.rock(rng, 10, rng.uniform(.6, 1.1, 3), .3)
        a = rng.uniform(0, TAU)
        J.append((V, F, a, rng.uniform(.35, 1.0), rng.uniform(.06, .19) * (1.25 if k < 7 else .8), rng.normal(size=3), rng.uniform(200, 620)))
    fr = []
    for i in range(24):
        t = i / 23
        g = out_pow(t * 1.05 + .05, 2.6)
        VV, FF, n = [], [], 0
        for V, F, a, sp, r, ax, w in J:
            q = g * .82 * sp
            s = r * (1 - sat((t - .55) / .52) ** 1.8) * min(1, .6 + t * 5)
            if s < .012:
                continue
            P = V @ poly.spin(ax, w * t).T * s
            P = P + np.array([np.cos(a) * q, np.sin(a) * q * .9 + .25 * t - .52 * t * t, (1 - sp) * .3])
            VV.append(P)
            FF.append(F + n)
            n += len(P)
        if not VV:
            fr.append(np.zeros((128, 128, 4), np.float32))
            continue
        o = poly.draw(np.vstack(VV), np.vstack(FF), 128, 4, persp=.1)
        fr.append(solid(o, 4, 3, t, scale=8))
    return np.array(fr)


def crack_paths(rng, arms, reach, depth=2):
    """中心から枝分かれする亀裂。(点列, 太さ, 始まりの遠さ)"""
    out = []

    def grow(p, a, ln, w, d, start):
        n = max(3, int(ln / .06))
        pts, q = [np.array(p, float)], np.array(p, float)
        for _ in range(n):
            a2 = a + rng.normal(0, .42)
            q = q + ln / n * np.array([np.cos(a2), np.sin(a2)])
            pts.append(q.copy())
            if d and rng.random() < .13:
                grow(q, a + rng.choice([-1, 1]) * rng.uniform(.5, 1.1), ln * rng.uniform(.25, .5), w * .6, d - 1, start + np.hypot(*(q - p)))
        out.append((np.array(pts), w, start))
    for k in range(arms):
        a = (k + rng.uniform(-.28, .28)) / arms * TAU
        grow((0, 0), a, reach * rng.uniform(.6, 1.05), rng.uniform(.018, .036), depth, 0)
    return out


def _crack(seed, arms, slab):
    """地割れの痕。Bは中心から外へ育つ順（小さいほど外側=先に消える）。12コマで走る"""
    size, ss = 128, 4
    X, Y = grid(size, ss)
    rad = np.hypot(X, Y)
    C = crack_paths(R(seed), arms, .80)
    L = stroke.Lines(size, ss)
    for p, w, s0 in C:
        n = len(p)
        q = np.clip(np.hypot(p[:, 0], p[:, 1]), 0, .90)
        p = p * np.minimum(1, .90 / np.maximum(np.hypot(p[:, 0], p[:, 1]), 1e-6))[:, None]
        L.add(p, np.maximum(w * (1 - .85 * np.linspace(0, 1, n) ** 1.2) * np.clip(.35 + q * 3, 0, 1), .004), u=q + np.arange(n) * 1e-4 + 0, pad=.05)
    # 欠けた板: 亀裂の間の面に明暗を付ける
    f1, f2, c = noise.worley(X * 3.4 + 9, Y * 3.4 + 9, .5, seed=seed)
    fr = []
    n = noise.fbm(X * 6, Y * 6, .5, octaves=2, seed=seed)
    for i in range(12):
        t = i / 11
        g = .10 + .86 * out_pow(t * 1.05, 2.2)
        on = (rad < g * (1 + .15 * n)) & (L.d < 1) 
        lip = (rad < g) & (L.d >= 1) & (L.d * L.w < L.w + .022 * (1.2 - rad)) & (L.s > 0)       # 光の当たる縁
        lip2 = (rad < g) & (L.d >= 1) & (L.d * L.w < L.w + .014 * (1.2 - rad)) & (L.s < 0)
        b = np.full(X.shape, -1, np.int16)
        if slab:
            e = slab * (.75 + .5 * c) * min(1, g * 1.2) - rad
            pl = e > 0                                   # 浮いた板。1枚ごとに傾きが違う
            sl = (np.sin(c * 40) * X + np.cos(c * 40) * Y) * 2.2 + (c - .5) * .9
            b[pl] = 1
            b[pl & (sl > .05)] = 2
            b[pl & (f2 - f1 < .16) & (f1 * 0 + sl > .10)] = 3
            b[pl & (f2 - f1 < .075)] = 0
        b[lip] = 3
        b[lip2] = 1
        b[on] = 0
        p = pixelate(b, 4, ss, .40, keep=1, min_px=4)
        m = p >= 0
        r1 = rad[ss // 2::ss, ss // 2::ss]
        o = rank01(-r1 + .10 * n[ss // 2::ss, ss // 2::ss], m)
        fr.append(compose(p, (0.02, .30, .52, .80), 0, (1, .85, .75, .9), order=o))
    return np.array(fr)


for _i, (_sd, _a, _s) in enumerate(((2, 7, .34), (9, 5, 0), (17, 9, .55))):
    def _f(sd=_sd, a=_a, s=_s):
        return _crack(sd, a, s)
    sprite(f"rock_crack_{_i + 1}", "土", 128, 12, 30, ramp="earth", use="地面の亀裂の痕（最後のコマで止める。Bを上げると外から消える）")(_f)


# ---------------------------------------------------------------- 氷
ICE_LV = (0.14, 0.40, 0.62, 0.84, 1.0)


def shard_mesh(rng, h=1.0, r=.30, sides=6):
    a = np.arange(sides) / sides * TAU + rng.uniform(-.2, .2, sides)
    q = r * rng.uniform(.75, 1.1, sides)
    y0, y1 = -h * .42, h * .28
    lo = np.stack([np.cos(a) * q, np.full(sides, y0) + rng.uniform(-.08, .08, sides), np.sin(a) * q], -1)
    hi = np.stack([np.cos(a) * q * .92, np.full(sides, y1) + rng.uniform(-.10, .10, sides), np.sin(a) * q * .92], -1)
    V = np.vstack([lo, hi, [[.03, h, 0]], [[-.04, -h * .78, 0]]])
    F = []
    for i in range(sides):
        j = (i + 1) % sides
        F += [[i, j, sides + j], [i, sides + j, sides + i], [sides + i, sides + j, 2 * sides], [j, i, 2 * sides + 1]]
    F = np.array(F)
    c = V.mean(0)
    for i, f in enumerate(F):
        a_, b_, d_ = V[f]
        if np.dot(np.cross(b_ - a_, d_ - a_), (a_ + b_ + d_) / 3 - c) < 0:
            F[i] = f[::-1]
    return V, F


def icy(o, ss, seed, z=0.0, size=48, min_px=2, scale=3):
    """氷の塗り: 面ごとに強い明暗、稜線は白、奥の面が透ける斜めの照り"""
    X, Y = grid(size, ss)
    f = np.maximum(o["fid"], 0)
    L = o["lum"] + .16 * np.sin(f * 2.4 + seed) + .10 * (np.sin((X * .8 + Y) * 14 + f) > .55)
    b = np.digitize(L, (.40, .60, .76, .93)).astype(np.int16)
    k = max(1, ss // 2)
    for ax in (0, 1):
        g = np.roll(o["fid"], -k, ax)
        N = o["N"]
        e = (np.abs(N[f] - N[np.maximum(g, 0)]).sum(-1) > .30) & o["mask"]
        b[e] = 4
    b[~o["mask"]] = -1
    return compose(pixelate(b, 5, ss, .45, keep=1, min_px=min_px), ICE_LV, (.05, .10, .2, .35, .5), (.92, .86, .88, .95, 1), seed=seed, z=z, scale=scale)


@sprite("ice_shard", "氷", 48, 16, 20, True, ramp="ice", use="回る氷の欠片・氷柱の破片")
def ice_shard():
    V, F = shard_mesh(R(4), 1.0, .34)
    V = V * .80
    return np.array([icy(poly.draw(V @ (poly.rot(0, 0, 24) @ poly.rot(0, 360 * i / 16, 0)).T, F, 48, 6, persp=.1), 6, 3) for i in range(16)])


@sprite("ice_needle", "氷", 64, 8, 16, True, ramp="ice", use="氷の針・氷針の弾。右向き")
def ice_needle():
    V, F = shard_mesh(R(9), 1.0, .13, 5)
    V = V * np.array([1, .86, 1])
    return np.array([icy(poly.draw(V @ (poly.rot(0, 0, -90) @ poly.rot(0, 360 * i / 8, 0)).T, F, 64, 5, persp=.05), 5, 3, size=64) for i in range(8)])


@sprite("ice_bloom", "氷", 128, 24, 28, ramp="ice", use="地面から突き出す氷の花（横から。接地は下から1/8）")
def ice_bloom():
    rng = R(6)
    J = []
    for k in range(15):
        x = (k - 7) / 7
        tilt = -x * 48 + rng.uniform(-7, 7)
        J.append((x * .31 + rng.uniform(-.03, .03), tilt, rng.uniform(.72, 1.0) * (1.0 - .42 * abs(x)), rng.uniform(.14, .22), rng.uniform(-.3, .3), abs(x) * .22, shard_mesh(rng, 1, 1)))
    fr = []
    for i in range(24):
        t = i / 23
        VV, FF, n = [], [], 0
        for x, tilt, h, r, z, dl, (V, F) in J:
            s = sat((t - dl * .5) / .26)
            g = 1 - (1 - s) ** 3 + .16 * np.sin(np.pi * s) * (s < 1)
            if g < .03:
                g = .03
            P = (V + [0, .55, 0]) * np.array([r, h * .92 * g, r])
            P = P @ poly.rot(0, 0, tilt).T + np.array([x, -.78, z])
            VV.append(P)
            FF.append(F + n)
            n += len(P)
        o = poly.draw(np.vstack(VV), np.vstack(FF), 128, 4, persp=.05)
        f = icy(o, 4, 2, 0, 128, 3, 8)
        yy = (np.arange(128) + .5) / 64 - 1
        f[yy > .79] = 0
        # 最後は欠けて散る（描画側の侵食に頼らず絵としても閉じる）
        e = smooth(.72, 1.0, t) * 1.02
        f[(f[..., 2] < e) & (e > .02)] = 0
        fr.append(f)
    return np.array(fr)


def _flake(X, Y, seed, r=.86, w=.05):
    """六花。枝の形は種で変わる"""
    rng = R(seed)
    th = np.arctan2(Y, X)
    q = np.hypot(X, Y)
    a = np.abs((th + np.pi / 6) % (np.pi / 3) - np.pi / 6)
    u, v = q * np.cos(a), q * np.sin(a)
    f = np.where(u < r, w - v, -1)
    for k in range(4):
        p = rng.uniform(.25, .85) if k else .5
        ln = rng.uniform(.16, .36) * (1.1 - p * .6)
        uu, vv = u - p * r, v
        s = uu * np.cos(np.pi / 3) + vv * np.sin(np.pi / 3)
        d = np.abs(-uu * np.sin(np.pi / 3) + vv * np.cos(np.pi / 3))
        f = np.maximum(f, np.where((s > 0) & (s < ln), w * .8 - d, -1))
    f = np.maximum(f, w * 1.0 - np.abs(u - r * .30))
    return f


@sprite("ice_snowflake", "氷", 48, 16, 14, True, ramp="ice", use="ひらひら回る六花の雪")
def ice_snowflake():
    X, Y = grid(48, 6)
    fr = []
    for i in range(16):
        t = i / 16
        c = np.cos(TAU * t)
        c = np.sign(c + 1e-6) * max(.14, abs(c))
        a = np.pi / 3 * t
        x, y = X / c, Y
        x, y = x * np.cos(a) - y * np.sin(a), x * np.sin(a) + y * np.cos(a)
        f = _flake(x, y, 5, .84, .062)
        b = np.full(X.shape, -1, np.int16)
        b[f > 0] = 3
        b[f > .026] = 4
        b[(f > 0) & (X * .5 + Y > .30)] = 2
        fr.append(compose(pixelate(b, 5, 6, .42, keep=1, min_px=2), ICE_LV, (.1, .2, .3, .4, .5), seed=2, scale=3))
    return np.array(fr)


@sprite("ice_dust", "氷", 32, 16, 16, True, ramp="ice", use="細氷（ダイヤモンドダスト）。瞬く光の粒")
def ice_dust():
    X, Y = grid(32, 8)
    fr = []
    for i in range(16):
        t = i / 16
        s = (.5 + .5 * np.cos(TAU * t)) ** 2 * .72 + .16
        f = np.maximum(.10 - np.abs(X) * 1.0 * (1 + 9 * np.abs(Y) / s) + 0 * Y, .10 - np.abs(Y) * (1 + 9 * np.abs(X) / s))
        on = f > 0
        d = .20 * (.5 + s) - (np.abs(X) + np.abs(Y))
        b = np.full(X.shape, -1, np.int16)
        b[on] = 2
        b[d > 0] = 3
        b[d > .06] = 4
        fr.append(compose(pixelate(b, 5, 8, .30, keep=0, min_px=1), ICE_LV, (.5, .7, .8, .9, 1), seed=2, scale=3))
    return np.array(fr)


@sprite("ice_frost", "氷", 128, 16, 24, ramp="ice", use="地面・壁を覆う霜の模様。中心から羽のように育つ")
def ice_frost():
    size, ss = 128, 4
    rng = R(12)
    L = stroke.Lines(size, ss)

    def fern(p, a, ln, w, d, u0):
        n = 12
        q, pts = np.array(p, float), [np.array(p, float)]
        cv = rng.uniform(-.05, .05)
        for k in range(n):
            a2 = a + cv * k
            q = q + ln / n * np.array([np.cos(a2), np.sin(a2)])
            pts.append(q.copy())
            if d and k > 1 and (k % 2 == 0 or d < 2):
                for s in (-1, 1):
                    fern(q, a2 + s * 1.0, ln * (.40 if d == 2 else .26) * (1 - k / n * .8), w * .70, d - 1, u0 + ln * k / n)
        pts = np.array(pts)
        r = np.hypot(pts[:, 0], pts[:, 1])
        pts = pts * np.minimum(1, .92 / np.maximum(r, 1e-6))[:, None]
        L.add(pts, w * np.linspace(1, .35, n + 1), u=u0 + np.linspace(0, ln, n + 1), pad=.02)
    for k in range(6):
        fern((0, 0), k / 6 * TAU + rng.uniform(-.2, .2), rng.uniform(.74, .92), .013, 2, 0)
    X, Y = grid(size, ss)
    rad = np.hypot(X, Y)
    n = noise.fbm(X * 4, Y * 4, 0, octaves=3, seed=4)
    fr = []
    for i in range(16):
        g = 1.02 * out_pow(i / 15 * 1.02 + .06, 2.0)
        b = np.full(X.shape, -1, np.int16)
        veil = (rad < g * .74 * (1 + .30 * n)) & (rad < .92)
        b[veil] = 1
        b[veil & (n > .16)] = 2
        on = (L.d < 1) & (L.u < g)
        b[on] = 3
        b[on & (L.w > .0095)] = 4
        b[on & (L.u > g - .12) & (i < 14)] = 4
        p = pixelate(b, 5, ss, .30, keep=0, min_px=3)
        o = rank01(-L.u[2::ss, 2::ss] * .5 - rad[2::ss, 2::ss] * .5 + .1 * n[2::ss, 2::ss], p >= 0)
        fr.append(compose(p, ICE_LV, (0, .02, .05, .15, .3), (.3, .38, .5, .85, 1), order=o))
    return np.array(fr)


@sprite("ice_shatter", "氷", 128, 24, 30, ramp="ice", use="凍った物が砕ける。三角の破片が飛ぶ")
def ice_shatter():
    rng = R(15)
    from scipy.spatial import Delaunay
    P = [np.zeros(2)]                    # いびつな氷塊の形に、間隔をあけて割れ点を置く
    while len(P) < 40:
        a = rng.uniform(0, TAU)
        q = np.array([np.cos(a) * .50, np.sin(a) * .62]) * (1.0 if len(P) < 13 else rng.uniform(0, .9)) * (1 + .12 * np.sin(a * 3 + 1))
        if min(np.hypot(*(q - o)) for o in P) > (.22 if len(P) < 13 else .10):
            P.append(q)
    P = np.array(P)
    T = Delaunay(P).simplices
    J = []
    for f in T:
        q = P[f]
        c = q.mean(0)
        J.append((np.c_[q - c, np.zeros(3)], c, rng.normal(size=3), rng.uniform(150, 620), rng.uniform(.6, 1.4)))
    fr = []
    for i in range(24):
        t = i / 23
        g = 0 if i == 0 else out_pow(t * 1.1, 2.4)
        VV, FF = [], []
        for k, (q, c, ax, w, sp) in enumerate(J):
            s = 1 - sat((t - .45) / .55) ** 1.4
            s *= 1 - .12 * min(1, t * 8)
            V = q @ poly.spin(ax, w * t).T * s
            p = c * (1 + .72 * g * sp * (.45 + .55 * min(1, np.hypot(*c) / .4)))
            p = np.array([p[0], p[1] - .75 * t * t + .12 * t, .2 * sp * g])
            m = np.abs(p[:2]).max() + np.abs(V[:, :2]).max()
            VV.append(V * (1 if m < .95 else 0) + p)
            FF.append(np.arange(3) + 3 * k)
        o = poly.draw(np.vstack(VV), np.array(FF), 128, 4, persp=.15, two_sided=True)
        X, Y = grid(128, 4)
        L = o["lum"] * .8 + .28 * np.sin(np.maximum(o["fid"], 0) * 3.7) + .12
        b = np.digitize(L, (.22, .45, .72, .92)).astype(np.int16)
        e = np.zeros_like(o["mask"])
        for ax in (0, 1):
            for sh in (-2, 2):
                e |= np.roll(o["fid"], sh, ax) != o["fid"]
        b[e] = 4
        if i == 0:
            b[~e] = np.minimum(b[~e], 2)
        b[~o["mask"]] = -1
        fr.append(compose(pixelate(b, 5, 4, .45, keep=1, min_px=3), ICE_LV, (.05, .1, .2, .35, .6), (.9, .85, .9, .95, 1), seed=4, z=t, scale=8))
    return np.array(fr)
