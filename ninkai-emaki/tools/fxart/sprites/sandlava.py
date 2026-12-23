"""砂と熔岩"""
import numpy as np

from nkfx import noise, puff, stroke
from nkfx.core import (bands, compose, grid, in_pow, lerp, out_pow, pixelate, sat, smax, smooth, sprite)
from sprites.smoke import cloud
from sprites.wind import _spiral

TAU = 2 * np.pi
R = np.random.default_rng
LV = (0.12, 0.36, 0.60, 0.82, 1.0)


def grains(f, P, size):
    """画素の砂粒を直接打つ。P: (x,y,段,幅,高)"""
    for x, y, b, w, h in P:
        i, j = int((x + 1) * size / 2), int((y + 1) * size / 2)
        if 1 <= i < size - 2 and 1 <= j < size - 2:
            f[j:j + h, i:i + w] = b
    return f


@sprite("sand_burst", "砂", 96, 20, 30, ramp="sand", use="砂弾の着弾。粒が扇に散り、薄い砂煙が残る")
def sand_burst():
    rng = R(4)
    J = [(rng.uniform(0, TAU), rng.uniform(.25, 1) ** .7, rng.integers(1, 5), rng.integers(1, 4), rng.integers(1, 3), rng.uniform(0, .25)) for _ in range(230)]
    base = cloud(96, 20, 4, 3, puff.cluster(rng, 9, .34, .25), kids=5, rise=.04, hold=.10, grow=2.0, min_px=5, lv=(.28, .46, .66, .86), alpha=(.9, .88, .85, .85), veil=.5)
    fr = []
    for i in range(20):
        t = i / 19
        g = out_pow(t * 1.1 + .06, 2.8)
        p = np.full((96, 96), -1, np.int16)
        P = []
        for a, v, b, w, h, dl in J:
            if t > .55 + .45 * (1 - dl * 2) and t > .5 + dl:
                continue
            q = .84 * v * g
            s = 1 if t > .6 else 0
            P.append((np.cos(a) * q, np.sin(a) * q + .30 * t * t, b, max(1, w - s), max(1, h - s)))
        o = compose(grains(p, P, 96), LV, 0, seed=i, scale=5)
        f = base[i].copy()
        m = o[..., 3] > 0
        f[m] = o[m]
        fr.append(f)
    return np.array(fr)


def sand_band(X, Y, t, edge, seed, per=2):
    """流れる砂の帯の塗り。粒と筋が横へ走る"""
    n = noise.ridged(X * 1 - t * per * 1.0 + 8, Y * 5 + .4 * np.sin(X * np.pi * 1 - TAU * t), t * 2, (per, 0, 2), 3, seed=seed)
    b = np.full(X.shape, 2, np.int16)
    b[n < .52] = 1
    b[n < .36] = 0
    b[n > .74] = 3
    b[n > .88] = 4
    return b


@sprite("sand_stream", "砂", 128, 24, 24, True, ramp="sand", use="流れる砂の帯。左右がつながる。砂の腕・流砂・砂時計", bleed=True)
def sand_stream():
    X, Y = grid(128, 3)
    rng = R(8)
    G = [(rng.uniform(-1, 1), rng.uniform(-.72, .72), rng.integers(1, 5), rng.integers(1, 4), rng.integers(1, 3)) for _ in range(150)]
    fr = []
    for i in range(24):
        t = i / 24
        e = .44 + .07 * noise.fbm(X * 3 - t * 6 + 9, np.sign(Y) * 4 + 5.5, t * 2, (6, 0, 2), 3, seed=2) - np.abs(Y)
        b = sand_band(X, Y, t, e, 4)
        b[(e < .05)] = 3
        b[e < 0] = -1
        p = pixelate(b, 5, 3, min_px=8)
        P = [(((x + 1 + 2 * t) % 2) - 1, y + .02 * np.sin(TAU * t + x * 9), c, w + 1, h) for x, y, c, w, h in G]
        fr.append(compose(grains(p, P, 128), LV, 0, seed=3, z=t * 3, pz=3, scale=8))
    return np.array(fr)


@sprite("sand_swirl", "砂", 128, 32, 20, True, ramp="sand", use="渦巻く砂（真上から）。流砂・砂の盾")
def sand_swirl():
    X, Y = grid(128, 3)
    rad, th = np.hypot(X, Y), np.arctan2(Y, X)
    rng = R(6)
    G = [(rng.uniform(0, TAU), rng.uniform(.06, .92), rng.integers(1, 5), rng.integers(1, 4), rng.integers(1, 3), rng.integers(1, 3)) for _ in range(260)]
    fr = []
    for i in range(32):
        t = i / 32
        sp = th + 2.6 * np.log(rad + .12) + TAU * t
        n = noise.ridged(np.cos(sp) * 1.8 + 5, np.sin(sp) * 1.8 + 5, rad * 5 + 3, octaves=3, seed=3)
        e = .84 + .06 * noise.fbm(np.cos(th) * 3, np.sin(th) * 3, t * 2, (0, 0, 2), 3, seed=8) - rad
        b = np.digitize(n - .22 * (rad < .24) - .10 * smooth(.45, .1, rad), (.36, .52, .74, .88)).astype(np.int16)
        b[(rad < .11)] = 0
        # 縁は筋ごとにほつれる
        b[(e < 0) | ((e < .16) & (n < .52))] = -1
        p = pixelate(b, 5, 3, min_px=6)
        P = [(np.cos(a + TAU * t * s) * q, np.sin(a + TAU * t * s) * q, c, w, h) for a, q, c, w, h, s in G]
        fr.append(compose(grains(p, P, 128), LV, 0, seed=3, z=t * 3, pz=3, scale=8))
    return np.array(fr)


@sprite("sand_grain", "砂", 32, 8, 16, True, ramp="sand", use="数粒の砂。大量に撒く最小単位")
def sand_grain():
    rng = R(5)
    J = [(rng.uniform(0, TAU), rng.uniform(.15, .62), rng.integers(1, 5), rng.integers(1, 4), rng.integers(1, 3)) for _ in range(9)]
    fr = []
    for i in range(8):
        a0 = TAU * i / 8
        p = np.full((32, 32), -1, np.int16)
        fr.append(compose(grains(p, [(np.cos(a + a0) * q, np.sin(a + a0) * q * .8, c, w, h) for a, q, c, w, h in J], 32), LV, 0, seed=2, scale=3))
    return np.array(fr)


# ---------------------------------------------------------------- 熔岩: 黒い殻と、割れ目の光
LAV = (0.05, 0.18, 0.40, 0.60, 0.82, 1.0)
LAD = (0, 0, .30, .50, .70, .80)


def crusty(X, Y, z, seed, hot, scale=3.6, lam=None, pz=0):
    """殻の塗り。hot(0..1) が大きいほど割れ目が広い"""
    wx = X * scale + .3 * noise.fbm(X * 3, Y * 3, z, (0, 0, pz), 2, seed=seed)
    wy = Y * scale + .3 * noise.fbm(X * 3 + 7, Y * 3, z, (0, 0, pz), 2, seed=seed + 1)
    f1, f2, c = noise.worley(wx, wy, z, (0, 0, pz), seed + 2)
    e = f2 - f1
    h = hot + (c - .5) * .35 * (hot > .02)
    b = np.zeros(X.shape, np.int16)
    if lam is not None:
        b[(lam > .62) & (e > .2)] = 1
    b[e < .05 + .55 * h] = 2
    b[e < .02 + .42 * h] = 3
    b[e < -.05 + .32 * h] = 4
    b[e < -.12 + .24 * h] = 5
    return b


@sprite("lava_blob", "熔", 64, 24, 20, True, ramp="lava", use="熔岩弾。黒い殻の割れ目が光り、縁から滴る")
def lava_blob():
    X, Y = grid(64, 5)
    fr = []
    for i in range(24):
        t = i / 24
        th = np.arctan2(Y, X)
        r = .60 + .05 * np.sin(2 * th + TAU * t) + .04 * np.sin(3 * th - TAU * t * 2)
        f = r - np.hypot(X, Y)
        for k in range(4):                                       # 垂れて離れる滴
            a = (t + k * .25) % 1
            x0 = (-.32, .18, .40, -.08)[k]
            f = smax(f, (.13 * (1 - a) + .02) - np.hypot(X - x0, (Y - .42 - .46 * a) * (1 - .3 * a)), .10)
        z = np.sqrt(np.clip(1 - (np.hypot(X, Y) / .66) ** 2, 0, 1))
        lam = (-X * .5 - Y * .7) / .66 * .5 + z * .5 + .3
        px, py = X / (.6 + .5 * z), Y / (.6 + .5 * z)              # 球面らしく端を詰める
        b = crusty(px + .22 * np.cos(TAU * t), py + .22 * np.sin(TAU * t), t * 2, 4, .52, 3.2, lam, 2)
        b[(f < .06) & (Y > .1)] = 4
        b[(f < .035) & (Y <= .1)] = 3
        b[(Y > .60) & (f > 0)] = 5
        b[(Y > .60) & (f < .05)] = 4
        b[f <= 0] = -1
        fr.append(compose(pixelate(b, 6, 5, .5, min_px=2), LAV, LAD, seed=2, z=t * 3, pz=3, scale=4))
    return np.array(fr)


def molten(B, size, ss, cool, seed, z, blur=.024, min_px=3):
    """とけた塊の塗り。cool で白熱→橙→黒い殻へ"""
    b, i = puff.liquid(B, size, ss, blur=blur, rim=0)
    X, Y = grid(size, ss)
    n = noise.fbm(X * 6, Y * 6, z, octaves=2, seed=seed)
    h = 1.12 - 1.05 * cool + .30 * n - .28 * np.clip(i["lam"], 0, 1) * cool * 1.4 + np.clip(i["d"], 0, .08) * 2.2 - .12
    q = np.digitize(h, (.12, .30, .48, .68, .90)).astype(np.int16)
    q[(q <= 0) & (i["lam"] > .72)] = 1
    q[~i["inside"]] = -1
    return compose(pixelate(q, 6, ss, .42, min_px=min_px), LAV, LAD, seed=seed, z=z, scale=6)


@sprite("lava_splash", "熔", 128, 24, 28, ramp="lava", use="熔岩の着弾。粘って伸び、飛びながら黒く固まる")
def lava_splash():
    rng = R(14)
    J = [(-np.pi / 2 + (k - 6.5) / 6.5 * 1.15 + rng.normal(0, .10), rng.uniform(.55, 1.05), rng.uniform(.6, 1.35), rng.uniform(0, .06)) for k in range(14)]
    fr = []
    for i in range(24):
        t = i / 23
        B = []
        for a, v, w, dl in J:
            u = max(0, t - dl) + .03
            for j in range(7):
                s = j / 6
                uu = u * (.35 + .65 * s) if t < .55 else u * (1 - .10 * (1 - s))
                x = np.cos(a) * v * uu * 1.45
                y = .56 + np.sin(a) * v * uu * 2.9 + 2.55 * uu * uu
                r = (.022 + .056 * s ** 1.5) * w * (1 - sat((t - .60) / .48) ** 1.6)
                if y < .70 and r > .012:
                    B.append((x, y, .2 * s, r, 0, 0))
        for k in range(9):
            x = (k - 4) / 4
            B.append((x * (.20 + .42 * out_pow(t, 2)), .66, 0, (.13 - .05 * abs(x)) * (1 - t ** 2.2) + 1e-3, 0, 0))
        f = molten(B, 128, 3, .12 + .88 * t ** .9, 5, t)
        yy = (np.arange(128) + .5) / 64 - 1
        f[yy > .76] = 0
        fr.append(f)
    return np.array(fr)


@sprite("lava_drip", "熔", 32, 16, 20, True, ramp="lava", use="滴る熔岩。伸びて切れて落ちる")
def lava_drip():
    X, Y = grid(32, 8)
    fr = []
    for i in range(16):
        t = i / 16
        f = .24 - np.hypot(X, (Y + .72) * 1.5)
        L = .9 * in_pow(min(t * 1.35, 1), 1.6)
        if t < .74:
            y1 = -.60 + L
            f = smax(f, np.where((Y < y1) & (Y > -.75), .085 * (1 - .5 * t) - np.abs(X), -1), .05)
            f = smax(f, .14 + .06 * t - np.hypot(X, Y - y1), .10)
        else:
            u = (t - .74) / .26
            f = np.maximum(f, .19 * (1 - u * .35) - np.hypot(X, (Y - .30 - .38 * u) * .8))
            f = smax(f, .10 * (1 - u) - np.hypot(X, (Y + .45 - .1 * u) * .6), .10)
        h = f * 5 + .5 - .28 * (Y + .7)
        b = np.digitize(h, (.36, .60, .95)).astype(np.int16) + 2
        b[(f < .05) & (X + Y * .3 > .05)] = 1
        b[f <= 0] = -1
        fr.append(compose(pixelate(b, 6, 8, .42, min_px=2), LAV, LAD, seed=1, scale=3))
    return np.array(fr)


@sprite("lava_bubble", "熔", 64, 20, 20, ramp="lava", use="熔岩の面で膨れて弾ける泡（横から。接地は下から1/6）")
def lava_bubble():
    X, Y = grid(64, 5)
    rng = R(3)
    D = [(rng.uniform(-2.5, -.6), rng.uniform(.5, 1.1), rng.uniform(.05, .10)) for _ in range(10)]
    fr = []
    for i in range(20):
        t = i / 19
        base = .66
        q = np.full(X.shape, -1, np.int16)
        pool = 1 - np.hypot(X / (.62 + .1 * t), (Y - base) / .15)
        fade = 1 - sat((t - .72) / .28)
        q[(pool > 1 - fade)] = 3
        q[(pool > 1 - fade * .8) & (pool > .3)] = 4
        if t < .55:
            u = t / .55
            r = .14 + .40 * out_pow(u, 1.8)
            wob = 1 + .05 * np.sin(u * 16)
            d = r - np.hypot(X * wob, (Y - base + .02) / wob * (1.05 if u < .8 else 1.05 - .15 * (u - .8)))
            on = (d > 0) & (Y < base + .03)
            c = crusty(X * .9, (Y - base) * .9, .5, 7, .20 + .55 * u, 3.4, (-X * .5 - (Y - base) * .8) / r)
            q[on] = c[on]
            q[on & (d < .045)] = 4
            q[on & (np.hypot(X + r * .4, Y - base + r * .55) < .07 + .06 * u)] = 5
        else:
            u = (t - .55) / .45
            for k, (a, v, r) in enumerate(D):
                x, y = np.cos(a) * v * u * .95, base - .34 + np.sin(a) * v * u * 1.0 + 1.0 * u * u
                q[(r * 1.5 * (1 - u ** 2) - np.hypot(X - x, Y - y) > 0) & (Y < base + .05)] = 5 if u < .35 else (4 if u < .65 else 2)
            # 破れた膜の縁
            for s in (-1, 1):
                d = .05 * (1 - u) - np.abs(np.hypot(X - s * .06, Y - base) - .50 - .12 * u)
                q[(d > 0) & (s * X > .10 + .35 * u) & (Y < base)] = 4
        fr.append(compose(pixelate(q, 6, 5, .45, min_px=2), LAV, LAD, seed=1, z=t, scale=4))
    return np.array(fr)


@sprite("lava_crawl", "熔", 128, 32, 12, True, ramp="lava", use="流れる熔岩の床（真上から、縁がちぎれた円）")
def lava_crawl():
    X, Y = grid(128, 3)
    fr = []
    for i in range(32):
        t = i / 32
        rad = np.hypot(X, Y)
        e = .84 + .16 * noise.fbm(X * 2.4, Y * 2.4, t * 1, (0, 0, 1), 3, seed=5) - rad
        b = crusty(X + .10 * np.cos(TAU * t), Y + .10 * np.sin(TAU * t), t * 2, 9, .30 + .18 * sat(1 - rad), 4.4, noise.fbm(X * 5, Y * 5, 1, octaves=2, seed=2) * .5 + .5, 2)
        b[e < .055] = 4
        b[e < .025] = 3
        b[e < 0] = -1
        fr.append(compose(pixelate(b, 6, 3, min_px=8), LAV, LAD, seed=4, z=t * 2, pz=2, scale=8))
    return np.array(fr)
