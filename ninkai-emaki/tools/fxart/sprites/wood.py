"""木・花: 葉と花びらは反った薄板を立体で回す"""
import numpy as np

from nkfx import noise, poly, stroke
from nkfx.core import bands, compose, grid, in_pow, lerp, out_pow, pixelate, sat, smooth, sprite

TAU = 2 * np.pi
R = np.random.default_rng
LV = (0.12, 0.34, 0.56, 0.78, 1.0)


def tumble(shape, bend, seed, size=32, frames=16, w=.62, h=.82, sway=.10, tilt=24, turns=1, light=.55, ss=8, min_px=2):
    """薄板のひらひら回転。裏は1段暗く、光の角度で全体の段が動く"""
    rng = R(seed)
    ph = rng.uniform(0, TAU)
    fr = []
    for i in range(frames):
        a = TAU * i / frames
        M = poly.rot(38 * np.sin(a + ph), 360 * i / frames * turns, tilt * np.sin(a) + rng.uniform(0, 0)) @ poly.rot(-12, 0, 20 * np.cos(a + 1))
        s, back, lum, _ = poly.sheet(shape, size, M, ss, w, h, bend, shift=(sway * np.sin(a), .04 * np.cos(2 * a), 0))
        d = np.where(lum > .80, 1, np.where(lum < .46, -1, 0)) - back.astype(int)
        b = np.where(s >= 0, np.clip(s + d, 0, 4), -1).astype(np.int16)
        fr.append(compose(pixelate(b, 5, ss, .30, keep=1, min_px=min_px), LV, 0, seed=seed, scale=3))
    return np.array(fr)


def oval(u, v):
    w = .74 * np.clip(1 - v * v, 0, 1) ** .75 * (1 - .22 * v)
    s = np.where(np.abs(u) < w, 2, -1)
    vein = (np.abs(u) < .07) | (np.abs((np.abs(u) * .9 - v * 1.0) * 3.2 % 1 - .5) > .42)
    s[(s >= 0) & (u > 0)] = 1
    s[(s >= 0) & vein] += 1
    s[(np.abs(u) < .07) & (v < -.80)] = 1
    return s


def bamboo(u, v):
    w = .80 * np.clip((1 - v) / 2, 0, 1) ** .8 * np.clip((v + 1) * 4, 0, 1) ** .5
    s = np.where(np.abs(u) < w, 2, -1)
    s[(s >= 0) & (u > .02)] = 1
    s[(np.abs(u) < .10) & (s >= 0)] = 3
    return s


def maple(u, v):
    x, y = u, v + .35
    r, a = np.hypot(x, y), np.arctan2(x, y)
    f = np.zeros_like(u)
    for k, (c, ln) in enumerate(((0, 1.30), (.62, 1.16), (-.62, 1.16), (1.30, .98), (-1.30, .98), (2.0, .56), (-2.0, .56))):
        d = np.abs(np.angle(np.exp(1j * (a - c))))
        f = np.maximum(f, ln * (1 - d / .40) ** 1 * (d < .40) + .0)
    s = np.where(r < np.maximum(f, .26), 2, -1)
    near = np.min([np.abs(np.angle(np.exp(1j * (a - c)))) for c in (0, .62, -.62, 1.30, -1.30)], 0)
    s[(s >= 0) & (near * r < .045) & (r > .1)] = 3
    s[(s >= 0) & (r > f * .72)] = 1
    s[(np.abs(x) < .06) & (y < 0) & (y > -.62)] = 1
    return s


def ginkgo(u, v):
    x, y = u, v + .55
    r, a = np.hypot(x, y), np.arctan2(x, y)
    edge = 1.28 + .07 * np.cos(a * 13) - .30 * np.exp(-(a / .10) ** 2)
    s = np.where((r < edge) & (np.abs(a) < 1.02), 2, -1)
    s[(s >= 0) & (np.abs((a * 5.5) % 1 - .5) > .38)] = 1
    s[(s >= 0) & (r > edge - .16)] = 3
    s[(np.abs(x) < .06) & (y < .1) & (y > -.45)] = 1
    return s


def cup(k):
    return lambda x, y: k * (x * x * .8 + y * y * .35)


for _n, _f, _b, _sd, _w, _h, _r, _u in (
        (1, oval, cup(.30), 3, .52, .84, "wood", "木の葉"), (2, bamboo, cup(.16), 5, .26, .90, "wood", "笹の葉・竹の葉"),
        (3, maple, cup(.22), 8, .80, .80, "maple", "紅葉"), (4, ginkgo, cup(.26), 11, .82, .78, "gold", "銀杏の葉")):
    def _g(f=_f, b=_b, sd=_sd, w=_w, h=_h):
        return tumble(f, b, sd, w=w, h=h)
    sprite(f"leaf_{_n}", "木", 32, 16, 14, True, ramp=_r, use=_u + "。ひらひら回って落ちる")(_g)


def sakura(u, v):
    w = .80 * np.sqrt(np.clip(1 - ((v - .12) / 1.02) ** 2, 0, 1)) * np.clip((v + 1.05) * 1.1, 0, 1) ** .6
    s = np.where(np.abs(u) < w, 3, -1)
    s[(v > .62) & (np.abs(u) < (v - .62) * .75)] = -1
    s[(s >= 0) & (v < -.35)] = 2
    s[(s >= 0) & (v < -.68)] = 1
    s[(s >= 0) & (np.abs(u) < .06) & (v < .2)] = 2
    s[(s >= 0) & (u < -w * .55)] = 4
    return s


def plum(u, v):
    s = np.where(np.hypot(u * 1.05, v * .98 - .02) < .92, 3, -1)
    s[(s >= 0) & (v < -.45)] = 2
    s[(s >= 0) & (np.hypot(u + .3, v - .35) < .34)] = 4
    return s


def slim(u, v):
    w = .62 * np.clip(1 - v * v, 0, 1) ** .6 * (1 + .2 * v)
    s = np.where(np.abs(u) < w, 3, -1)
    s[(s >= 0) & (np.abs(u) < .10)] = 2
    s[(s >= 0) & (v < -.5)] = 1
    s[(s >= 0) & (v > .55)] = 4
    return s


for _n, _f, _b, _sd, _w, _h, _u in ((1, sakura, cup(.34), 2, .60, .74, "桜の花びら"), (2, sakura, lambda x, y: .42 * x * x - .30 * y * np.abs(y), 13, .54, .72, "反りの強い桜の花びら"),
                                    (3, plum, cup(.44), 17, .62, .62, "丸い花びら（椿・梅）"), (4, slim, cup(.30), 23, .30, .84, "細い花びら（菊・彼岸花）")):
    def _g(f=_f, b=_b, sd=_sd, w=_w, h=_h):
        return tumble(f, b, sd, w=w, h=h, turns=1, tilt=34)
    sprite(f"petal_{_n}", "木", 32, 16, 14, True, ramp="petal", use=_u)(_g)


@sprite("vine_tip", "木", 64, 24, 24, ramp="wood", use="伸びて巻く蔓の先。下端中央から生える")
def vine_tip():
    X, Y = grid(64, 5)
    # 根元はゆるいS字、先は巻き込む
    s = np.linspace(0, 1, 90)
    an = -np.pi / 2 + .55 * np.sin(s * 4.2) + np.maximum(s - .45, 0) ** 1.7 * 17
    st = np.stack([np.cos(an), np.sin(an)], -1) * (.036 * (1 - s[:, None] * .62))
    P = np.cumsum(st, 0) + np.array([-.10, .92])
    fr = []
    for i in range(24):
        t = i / 23
        g = out_pow(t * 1.05 + .06, 1.9)
        n = max(3, int(90 * min(1, g)))
        L = stroke.Lines(64, 5)
        w = .105 * (1 - s[:n] * .80) * np.minimum(1, (g - s[:n]) * 4 + .25)
        L.add(P[:n], w, u=s[:n])
        b = np.full(X.shape, -1, np.int16)
        on = L.d < 1
        b[on] = 2
        b[on & (L.s > .30)] = 1
        b[on & (L.s > .70)] = 0
        b[on & (L.s < -.45)] = 3
        b[on & (np.sin(L.u * 70 + L.s * 1.2) > .90)] = 1
        for k, (u, side) in enumerate(((.16, 1), (.27, -1), (.38, 1), (.50, -1), (.62, 1))):
            q = sat((g - u) * 5)
            if q <= .05:
                continue
            j = int(u * 90)
            a = an[j] + side * 1.05
            ln = (.36 - .20 * u) * q
            c = P[j] + np.array([np.cos(a), np.sin(a)]) * ln * .55
            x, y = X - c[0], Y - c[1]
            p, r = (x * np.cos(a) + y * np.sin(a)) / (ln * .62), (-x * np.sin(a) + y * np.cos(a)) / (ln * .62)
            f = .46 * np.clip(1 - p * p, 0, 1) ** .8 - np.abs(r)
            lf = (f > 0) & (np.abs(p) < 1)
            b[lf] = 3
            b[lf & (r * side > 0)] = 2
            b[lf & (np.abs(r) < .07)] = 1
        fr.append(compose(pixelate(b, 5, 5, .42, keep=1, min_px=3), LV, 0, seed=1, scale=4))
    f = np.array(fr)
    f[:, -1] = 0
    return f


@sprite("pollen", "木", 32, 16, 12, True, ramp="gold", filter="linear", use="花粉。光を帯びた綿毛の粒")
def pollen():
    X, Y = grid(32, 4)
    fr = []
    for i in range(16):
        a = TAU * i / 16
        r = np.hypot(X, Y)
        th = np.arctan2(Y, X) + .35 * np.sin(a)
        core = sat(1 - r / .24) ** .6
        hair = sat(1 - r / (.62 + .08 * np.sin(a))) * sat((np.cos(th * 7) - .55) * 2.4)
        g = np.exp(-(r / .42) ** 2) * (.45 + .15 * np.sin(a))
        A = sat(core + hair * .8 + g)
        A = A * smooth(1, .8, r)
        o = np.stack([sat(.45 + .55 * core + .25 * hair), .55 + .4 * core, sat(1 - r), A], -1)
        fr.append(o.reshape(32, 4, 32, 4, 4).mean((1, 3)))
    f = np.array(fr, np.float32)
    f[f[..., 3] < .01] = 0
    return f


@sprite("spore", "木", 32, 16, 14, True, ramp="wood", use="胞子・木霊の光の粒。ふわりと脈打つ")
def spore():
    X, Y = grid(32, 8)
    fr = []
    for i in range(16):
        a = TAU * i / 16
        y0 = .06 * np.sin(a)
        r = np.hypot(X, Y - y0)
        q = .36 + .05 * np.sin(a * 2)
        b = np.full(X.shape, -1, np.int16)
        b[np.abs(r - q - .24) < .045 * (np.sin(np.arctan2(Y - y0, X) * 6 + a) > -.2)] = 1
        b[r < q] = 2
        b[r < q * .78] = 3
        b[np.hypot(X + .08, Y - y0 + .10) < q * .42] = 4
        fr.append(compose(pixelate(b, 5, 8, .4, keep=1, min_px=1), LV, (.3, .5, .6, .7, .8), (.5, .6, .85, 1, 1), seed=1, scale=3))
    return np.array(fr)


@sprite("flower_bloom", "木", 64, 24, 20, ramp="petal", use="つぼみから咲く花（正面）。種子爆弾・惑い花")
def flower_bloom():
    X, Y = grid(64, 5)
    fr = []
    for i in range(24):
        t = i / 23
        b = np.full(X.shape, -1, np.int16)
        for ring, (n, r0, dl) in enumerate(((7, .84, 0), (6, .60, .12), (5, .36, .24))):
            u = sat((t - dl) / .55)
            g = (1 - (1 - u) ** 3) * (1 + .10 * np.sin(np.pi * u))
            r1 = r0 * (.16 + .84 * g)
            for k in range(n):
                a = (k + ring * .5) / n * TAU - np.pi / 2 + (1 - g) * 1.4
                x = X * np.cos(a) + Y * np.sin(a)
                y = -X * np.sin(a) + Y * np.cos(a)
                p = x / r1
                w = r1 * .50 * (.30 + .70 * g) * np.sqrt(np.clip(1 - ((p - .58) / .44) ** 2, 0, 1)) * (p > .1)
                w = np.maximum(w, r1 * .10 * ((p > 0) & (p < .5)))
                on = (np.abs(y) < w) & (p < 1.0) & ~((p > .90) & (np.abs(y) < (p - .90) * r1 * 1.3))
                b[on] = 3
                b[on & (p < .52)] = 2
                b[on & (p < .34)] = 1
                b[on & (np.abs(np.abs(y) - w) < .035) & (y > 0)] = 1
                b[on & (y < -w * .45) & (p > .55)] = 4
        r = np.hypot(X, Y)
        g = sat((t - .45) / .3)
        for k in range(9):
            a = k / 9 * TAU + .2
            q = .22 * g
            b[np.hypot(X - np.cos(a) * q, Y - np.sin(a) * q) < .035 * g] = 4
        b[r < .08 * g] = 0
        fr.append(compose(pixelate(b, 5, 5, .45, keep=1, min_px=3), LV, 0, seed=3, scale=5))
    return np.array(fr)
