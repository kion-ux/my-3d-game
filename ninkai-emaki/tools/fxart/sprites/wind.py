"""風: 三日月の刃・筋・渦・輪・舞う葉。線の束で空気の速さを描く"""
import numpy as np

from nkfx import noise, stroke
from nkfx.core import (bands, compose, grid, in_pow, lerp, out_pow, pixelate, sat, smooth, sprite)

TAU = 2 * np.pi
R = np.random.default_rng
LV = (0.22, 0.48, 0.76, 1.0)
AD = (.25, .35, .50, .60)
AL = (.55, .75, .92, 1)


def gust(b, ss, seed=0, z=0.0, pz=0, min_px=4, cover=.42, scale=6, alpha=AL, **kw):
    return compose(pixelate(b, 4, ss, cover, min_px=min_px), LV, AD, alpha, seed=seed, z=z, pz=pz, scale=scale, **kw)


def crescent(X, Y, R0, thick, span, cx=0.0, squash=1.0):
    """右を向いた三日月。値 v: 0=後ろの縁 1=刃先、th=角度/span（外は |th|>1）"""
    x, y = X - cx, Y / squash
    r, th = np.hypot(x, y), np.arctan2(y, x)
    u = np.abs(th) / span
    w = thick * np.clip(1 - u ** 2.2, 0, 1)
    v = (r - (R0 - w)) / np.maximum(w, 1e-4)
    return v, th / span, w


@sprite("wind_crescent", "風", 96, 12, 24, True, ramp="wind", use="飛ぶ風刃。右向き。後ろに筋が流れる")
def wind_crescent():
    X, Y = grid(96, 5)
    fr = []
    for i in range(12):
        t = i / 12
        v, th, w = crescent(X, Y, .84, .34, 1.30, cx=-.06, squash=1.0)
        n = noise.fbm(X * 1.2 + t * 4 + 8, Y * 7, t * 2, (4, 0, 2), 2, seed=3)
        tail = noise.fbm(X * .9 + t * 3 + 8, Y * 7, t * 1, (3, 0, 1), 2, seed=6)
        b = np.full(X.shape, -1, np.int16)
        on = (v > 0) & (v < 1) & (w > .012)
        b[on] = 1
        b[on & (v < .30 + .25 * n)] = 0
        b[on & (v > .58 + .20 * n)] = 2
        b[on & (v > .84)] = 3
        # 刃の後ろへ千切れる筋
        lag = (X < .55) & (v <= 0) & (np.abs(Y) < .76) & (X > -.86)
        far = sat((.45 - X) / 1.25)
        b[lag & (tail > .10 + .62 * far)] = 0
        b[lag & (tail > .24 + .62 * far)] = 1
        b[lag & (tail > .42 + .62 * far)] = 2
        fr.append(gust(b, 5, 1, t * 2, 2, min_px=4))
    return np.array(fr)


@sprite("wind_streak", "風", 96, 14, 28, ramp="wind", use="吹き抜ける風の筋（右へ）")
def wind_streak():
    rng = R(9)
    J = [(rng.uniform(-.62, .62), rng.uniform(.55, 1.1), rng.uniform(.018, .050), rng.uniform(0, .25), rng.uniform(-.10, .10)) for _ in range(11)]
    fr = []
    for i in range(14):
        t = i / 13
        L = stroke.Lines(96, 5)
        for y, ln, w, dl, bend in J:
            u = sat((t - dl) / .75)
            if u >= 1 or (u <= 0 and i > 0):
                continue
            h = -.88 + 1.74 * out_pow(u * .95 + .08, 2)
            q = -.88 + 1.74 * in_pow(u, 1.6)
            q = max(q, h - ln)
            if h - q < .05:
                continue
            x = np.linspace(q, h, 24)
            L.add(np.stack([x, y + bend * np.sin(x * 2.4 + 1)], -1), w * stroke.taper(24, .7, .12, .05), pad=.02)
        b = np.full(L.d.shape, -1, np.int16)
        b[L.d < 1] = 1
        b[(L.d < 1) & (L.u > .45)] = 2
        b[(L.d < .62) & (L.u > .62)] = 3
        b[(L.d < 1) & (L.u < .20)] = 0
        fr.append(gust(b, 5, 2, t, min_px=2, cover=.30))
    return np.array(fr)


def _spiral(L, rng, n, t, cyc, r0, r1, turns, w, cx=0, cy=0, squash=1.0, pad=.02):
    """回りながら吸い込まれる(cyc>0)／吐き出される弧の束"""
    P = rng.permutation(n)
    for k in range(n):
        ph = (t * cyc + (P[k] + .5) / n) % 1       # 角度と位相の並びをばらして、偏りをなくす
        a0 = k * 2.39996 + rng.uniform(-.2, .2) + TAU * t * 1
        rr = lerp(r0, r1, ph) * rng.uniform(.88, 1.1)
        ln = turns * rng.uniform(.6, 1.1)
        s = np.linspace(0, 1, 40)
        an = a0 + s * ln * TAU
        q = rr * (1 + .10 * s)
        g = np.sin(np.pi * ph) ** .7
        L.add(np.stack([cx + np.cos(an) * q, cy + np.sin(an) * q * squash], -1), np.maximum(w * rng.uniform(.6, 1.3) * g * stroke.taper(40, .75, .10), 1e-4), pad=pad)


def _whirl_bands(L):
    b = np.full(L.d.shape, -1, np.int16)
    on = L.d < 1
    b[on] = 1
    b[on & (L.u < .28)] = 0
    b[on & (L.u > .55)] = 2
    b[(L.d < .60) & (L.u > .70)] = 3
    return b


@sprite("wind_swirl", "風", 96, 24, 24, True, ramp="wind", use="渦（正面・真上）。掌の風・真空・足場の風")
def wind_swirl():
    fr = []
    for i in range(24):
        L = stroke.Lines(96, 5)
        _spiral(L, R(3), 15, i / 24, 1, .84, .10, .42, .050)
        fr.append(gust(_whirl_bands(L), 5, 3, i / 24 * 3, 3, min_px=3, cover=.36))
    return np.array(fr)


@sprite("wind_vortex", "風", 128, 24, 24, True, ramp="wind", use="竜巻の胴（横から）。上へ広がる輪の重なり")
def wind_vortex():
    fr = []
    for i in range(24):
        t = i / 24
        L = stroke.Lines(128, 4)
        rng = R(12)
        for k in range(20):
            h = (k * .618 + t) % 1                 # 下から上へ昇る
            y = .82 - 1.62 * h
            q = .12 + .62 * h ** 1.25
            x0 = .07 * np.sin(TAU * (t - h * 1.2)) * (1 - h * .3)
            a0 = rng.uniform(0, TAU) + TAU * t * 2
            ln = rng.uniform(.45, .8)
            s = np.linspace(0, 1, 40)
            an = a0 + s * ln * TAU
            g = min(1, h * 6, (1 - h) * 5)
            front = .55 + .45 * np.sin(an)       # 奥側は細く
            L.add(np.stack([x0 + np.cos(an) * q, y + np.sin(an) * q * .20], -1), np.maximum((.016 + .030 * h) * rng.uniform(.7, 1.3) * g * front * stroke.taper(40, .7, .12), 1e-4), pad=.02)
        fr.append(gust(_whirl_bands(L), 4, 4, t * 3, 3, min_px=3, cover=.36))
    return np.array(fr)


@sprite("wind_ring", "風", 128, 16, 30, ramp="wind", use="突風の輪。衝撃・跳躍・着地で広がる")
def wind_ring():
    X, Y = grid(128, 4)
    rad, th = np.hypot(X, Y), np.arctan2(Y, X)
    fr = []
    for i in range(16):
        t = i / 15
        q = .10 + .74 * out_pow(t, 2.8)
        n = noise.fbm(np.cos(th + t) * 2.2, np.sin(th + t) * 2.2, rad * 1.5 - t * 2, octaves=3, seed=5)
        w = (.17 * (1 - t) ** 1.1 + .012) * (1 + .5 * n) * np.clip(1.15 - 1.7 * sat(t - .45) * (1 + 1.6 * n), 0, 1)
        v = (rad - (q - w)) / np.maximum(w, 1e-3)
        swirl = noise.fbm((th / TAU * 14 + rad * 6 + t * 3), rad * 5, 1.5, (14, 0, 0), 2, seed=2)
        b = np.full(X.shape, -1, np.int16)
        on = (v > 0) & (v < 1) & (w > .010)
        b[on] = 1
        b[on & (v < .34 + .3 * swirl)] = 0
        b[on & (v > .60 + .2 * swirl)] = 2
        b[on & (v > .84)] = 3
        tail = (v <= 0) & (rad > .06) & (v > -2.2) & (swirl > .30 - .16 * v * (1 + t))
        b[tail] = 0
        fr.append(gust(b, 4, 6, t, min_px=4))
    return np.array(fr)


def leaf_shape(X, Y, x, y, a, s, flip):
    """小さな葉1枚。flip(-1..1) でひらりと裏返る"""
    c, q = np.cos(a), np.sin(a)
    u = ((X - x) * c + (Y - y) * q) / s
    v = (-(X - x) * q + (Y - y) * c) / (s * max(.16, abs(flip)))
    w = .46 * np.clip(1 - u * u, 0, 1) * (1 - .25 * u)
    return np.where(np.abs(u) < 1, w - np.abs(v), -1), v


@sprite("wind_leaf", "風", 128, 32, 24, True, ramp="wind", use="葉を巻き上げる旋風。葉隠れ・大風")
def wind_leaf():
    X, Y = grid(128, 4)
    fr = []
    for i in range(32):
        t = i / 32
        L = stroke.Lines(128, 4)
        _spiral(L, R(8), 11, t, 1, .22, .84, .34, .026, squash=.72)
        b = _whirl_bands(L)
        rng = R(21)
        P = rng.permutation(17)
        for k in range(17):
            ph = (t + P[k] / 17) % 1
            a = k * 2.39996 + TAU * (t * 1 + .5 * 0) + 1.5 * ph
            q = lerp(.18, .78, ph ** .8)
            g = min(1, ph * 7, (1 - ph) * 6)
            f, v = leaf_shape(X, Y, np.cos(a) * q, np.sin(a) * q * .66 + .12 - .22 * ph, a + 1.4 + np.sin(TAU * (t * 2 + k * .3)) * .8,
                              .115 * g * rng.uniform(.8, 1.25) + 1e-3, np.sin(TAU * (t * 2 + k * .37)))
            on = f > 0
            b[on] = 2 if k % 3 else 1
            b[on & (v > .06)] = 1 if k % 3 else 0
            b[on & (f < .12)] = 3 if k % 3 else 2
        fr.append(gust(b, 4, 5, t * 4, 4, min_px=4, cover=.42, alpha=(.7, .9, 1, 1)))
    return np.array(fr)


@sprite("wind_puff", "風", 64, 16, 28, ramp="wind", use="掌底・空弾の圧。押し出された空気の輪切り（右へ）")
def wind_puff():
    X, Y = grid(64, 6)
    fr = []
    for i in range(16):
        t = i / 15
        b = np.full(X.shape, -1, np.int16)
        for k, dl in enumerate((0, .12, .24)):
            u = sat((t - dl) / (1 - dl))
            if u <= 0 and not (i == 0 and k == 0):
                continue
            v, th, w = crescent(X, Y, .30 + .50 * out_pow(u + .05, 2) - .10 * k, (.22 - .05 * k) * (1 - u) + .01, 1.15, cx=-.42 + .55 * out_pow(u, 2) - .10 * k)
            n = noise.fbm(X * 3, Y * 6, t * 2 + k, octaves=2, seed=k)
            on = (v > 0) & (v < 1) & (w > .014) & (w > .10 * sat(u - .4) * (n + .8))
            b[on] = 1
            b[on & (v > .5)] = 2
            b[on & (v > .8) & (k < 2)] = 3
            b[on & (v < .25)] = 0
        fr.append(gust(b, 6, 3, t, min_px=3))
    return np.array(fr)
