"""水: 飛沫・波・泡・波紋・雨"""
import numpy as np
from scipy import ndimage as ndi

from nkfx import noise, puff, stroke
from nkfx.core import (bands, compose, grid, in_pow, lerp, out_pow, pixelate, sat, smax, smooth, soft, sprite)

TAU = 2 * np.pi
R = np.random.default_rng
LV = (0.16, 0.42, 0.70, 1.0)
AD = (0.05, 0.10, 0.25, 0.45)
AL = (0.90, 0.86, 0.92, 1.0)      # 基調の段だけ少し透ける


def wet(b, ss, seed=0, z=0.0, pz=0, min_px=3, cover=.42, scale=6, alpha=AL, **kw):
    return compose(pixelate(b, 4, ss, cover, min_px=min_px), LV, AD, alpha, seed=seed, z=z, pz=pz, scale=scale, **kw)


def crown(size, frames, ss, seed, base, wide, high, nf=17, drops=16, thick=1.0, flat=0.32):
    """王冠のしぶき: 円周の幕が立ち上がり、先が指になり、玉になって落ちる"""
    rng = R(seed)
    J = [((k + rng.uniform(-.25, .25)) / nf * TAU, rng.uniform(.65, 1.15), rng.uniform(.8, 1.2)) for k in range(nf)]
    D = [(rng.uniform(0, TAU), rng.uniform(.5, 1.45), rng.uniform(.75, 1.35), rng.uniform(.6, 1.2), rng.uniform(0, .08)) for _ in range(drops)]
    fr = []
    for i in range(frames):
        t = i / (frames - 1)
        B = []
        rad = wide * (0.30 + 0.70 * out_pow(t * 1.15, 2.4))
        rise = 4 * t * 1.12 * (1 - t * 0.98)                    # 幕の高さ（放物）
        rise = max(0.0, 4 * (t + .06) * 1.0 * (1.0 - (t + .06)) if t < .5 else 4 * t * (1 - t)) ** .9
        for a, h, w in J:
            hh = high * h * rise
            for s in range(3):
                aa = a + s / 3 * TAU / nf
                f = (1.0, .70, .70)[s]
                m = 9
                for j in range(m):
                    u = j / (m - 1)
                    if s and u > .8:
                        continue
                    q = rad * (0.72 + 0.34 * u ** 1.4)
                    y = base - hh * f * u + flat * np.sin(aa) * q
                    thin = (0.060 * (1 - .45 * u) + (.024 if (s == 0 and j == m - 1) else 0)) * w * thick
                    # 崩れ: 終わりに向けて幕に隙間が開き、根元から細る
                    thin *= 1 - sat((t - .45) / .5 + (.25 if s else 0) * (t > .45)) ** 1.5 * (1 - .55 * (u > .85))
                    if thin > .012:
                        B.append((np.cos(aa) * q, y, np.sin(aa) * .5, thin, 0, 0))
        for a, v, h, r, dl in D:
            u = t - dl
            if u < .04:
                continue
            q = wide * (.55 + .75 * v * u * 1.1)
            y = base - 4.4 * high * h * u * (1 - u * 1.05) + flat * np.sin(a) * q
            rr = .046 * r * thick * (1 - .6 * sat((u - .6) / .4))
            if y < base + flat * .9 and rr > .014:
                B.append((np.cos(a) * q, y, .6, rr, 0, 0))
                B.append((np.cos(a) * q * .985, y + (.03 if u > .5 else -.03) * -1, .6, rr * .62, 0, 0))
        # 足元の盛り上がり
        rr = .075 * (1 - t) ** .7 * thick
        for k in range(30):
            a = k / 30 * TAU
            B.append((np.cos(a) * rad * .74, base + flat * np.sin(a) * rad * .74, 0, rr + 1e-3, 0, 0))
        b, _ = puff.liquid(B, size, ss, blur=.022 if size > 64 else .028)
        fr.append(wet(b, ss, seed, t, min_px=2, cover=.36))
    return np.array(fr)


@sprite("water_crown", "水", 128, 24, 30, ramp="water", use="着水の王冠。幕が立ち、指になり、玉になって落ちる")
def water_crown():
    return crown(128, 24, 4, 5, .42, .60, .62)


@sprite("water_crown_small", "水", 64, 16, 30, ramp="water", use="小さな着水・雨の大粒・足音")
def water_crown_small():
    return crown(64, 16, 6, 9, .42, .52, .60, nf=9, drops=8, thick=1.5)


@sprite("water_burst", "水", 128, 20, 30, ramp="water", use="水弾の着弾。放射状に砕ける水")
def water_burst():
    rng = R(4)
    J = [(k * 2.39996 + rng.uniform(-.2, .2), rng.uniform(.4, 1.0), rng.uniform(.7, 1.3), rng.uniform(-.06, .1)) for k in range(34)]
    fr = []
    for i in range(20):
        t = i / 19
        g = out_pow(t * 1.1 + .06, 3)
        B = []
        for a, sp, w, dl in J:
            s = sat((t - .24 - dl) / .80)
            for j in range(8):
                u = j / 7
                q = g * .80 * sp * (s * .85 + (1 - s * .85) * u)
                r = (.026 + .050 * u ** 2) * w * (1 - s ** 1.4) * (.7 + .5 * (1 - t))
                B.append((np.cos(a) * q, np.sin(a) * q + .30 * t * t * u, .3 * (1 - sp), r, 0, 0))
        r0 = .32 * (1 - t * 2.6)
        if r0 > .02:
            B.append((0, 0, .3, r0, 0, 0))
        b, _ = puff.liquid(B, 128, 3, blur=.020)
        fr.append(wet(b, 3, 2, t, min_px=3, cover=.4, scale=8))
    return np.array(fr)


@sprite("water_droplet", "水", 32, 8, 16, True, ramp="water", use="水の粒。ぷるぷる揺れる")
def water_droplet():
    X, Y = grid(32, 8)
    fr = []
    for i in range(8):
        a = TAU * i / 8
        s = 1 + .10 * np.sin(a)
        d = .56 - np.hypot(X * s, Y / s + .02)
        d = smax(d, .30 - np.hypot(X * 1.4, (Y + .42) * .9), .16)
        b = np.full(X.shape, 1, np.int16)
        b[(X * .5 + Y) > .16] = 0
        b[(np.hypot(X - .06, Y - .22) < .20)] = 2                     # 底に抜けた光
        b[d < .10] = 2
        b[np.hypot((X + .18) * 1.0, (Y + .16) * .72) < .11] = 3
        b[np.hypot(X + .05, Y + .36) < .06] = 3
        b[d <= 0] = -1
        fr.append(wet(b, 8, 1, i / 8, 1, scale=3))
    return np.array(fr)


@sprite("water_spray", "水", 64, 16, 30, ramp="water", use="細かい飛沫。放水・波頭・着弾の添え物")
def water_spray():
    rng = R(3)
    J = [(rng.uniform(-2.5, -.6), rng.uniform(.35, 1.0), rng.uniform(.5, 1.3), rng.uniform(0, .10)) for _ in range(26)]
    fr = []
    for i in range(16):
        t = i / 15
        B = []
        for a, v, r, dl in J:
            u = max(0, t - dl)
            if u <= 0 and i:
                continue
            x, y = np.cos(a) * v * u * 1.5, .52 + np.sin(a) * v * u * 2.3 + 1.7 * u * u
            rr = .085 * r * (1 - sat((u - .45) / .5) ** 1.5)
            if rr > .02 and y < .84 and abs(x) < .88:
                vx, vy = np.cos(a) * v * 1.5, np.sin(a) * v * 2.3 + 3.4 * u
                for j in range(3):
                    B.append((x - vx * .035 * j, y - vy * .035 * j, 0, rr * (1 - .28 * j), 0, 0))
        if not B:
            B = [(0, .5, 0, .10, 0, 0)]
        b, _ = puff.liquid(B, 64, 6, blur=.012)
        fr.append(wet(b, 6, 1, t, min_px=1, cover=.40))
    return np.array(fr)


@sprite("water_foam", "水", 96, 32, 16, True, ramp="water", use="水面の泡。円形にちぎれた泡の網（真上から）")
def water_foam():
    X, Y = grid(96, 4)
    fr = []
    for i in range(32):
        t = i / 32
        wx = X + .07 * noise.fbm(X * 2, Y * 2, t * 2, (0, 0, 2), 2, seed=2)
        wy = Y + .07 * noise.fbm(X * 2, Y * 2, t * 2 + .5, (0, 0, 2), 2, seed=3)
        e = np.hypot(X, Y) + .16 * noise.fbm(X * 2.6, Y * 2.6, t * 2, (0, 0, 2), 3, seed=5)
        # 泡の面に丸い穴を大小あける
        f = np.full(X.shape, 1.0)
        for s, sd, lo, hi in ((3.4, 8, .30, .62), (6.5, 18, .22, .60), (12, 28, .10, .52)):
            f1, _, c = noise.worley(wx * s, wy * s, t * 2 * (1 if s < 6 else 2), (0, 0, 2 if s < 6 else 4), sd, .9)
            f = np.minimum(f, (f1 - (lo + (hi - lo) * sat(e * 1.25) * (.55 + .45 * c))) / s * 4)
        f = np.minimum(f, (.83 - e) * 2)
        b = np.where(f > .10, 3, np.where(f > 0, 2, -1)).astype(np.int16)
        hole = (f <= 0) & (e < .62)
        b[hole] = 0
        fr.append(wet(b, 4, 4, t * 3, 3, min_px=4, cover=.5, alpha=(.28, .7, .85, 1)))
    return np.array(fr)


@sprite("water_ripple", "水", 96, 24, 24, ramp="water", use="波紋（真上から）。水面歩行・雨・水鏡")
def water_ripple():
    X, Y = grid(96, 4)
    rad, th = np.hypot(X, Y), np.arctan2(Y, X)
    fr = []
    for i in range(24):
        t = i / 23
        b = np.full(X.shape, -1, np.int16)
        for k, dl in enumerate((0, .16, .34)):
            u = (t - dl) / (1 - dl)
            if u < 0 or (i == 0 and k):
                continue
            r0 = .06 + (.84 - .16 * k) * out_pow(u, 1.8)
            w = (.075 - .016 * k) * (1 - u) ** .75
            brk = noise.fbm(np.cos(th) * 2.2 + k * 5, np.sin(th) * 2.2, u * 1.4, octaves=2, seed=k)
            w = w * np.clip(1.15 - 1.5 * sat(u - .30) * (1.0 + brk * 2.2), 0, 1.4)
            d = rad - r0
            on = np.abs(d) < w
            b[on] = 1
            b[on & (d > w * .1)] = 2
            b[on & (np.sin(th * 1 + 2.4) > -.1) & (np.abs(d - w * .3) < w * .40)] = 3
            b[(d < -w) & (d > -w * 2.1) & (b < 0) & (w > .02)] = 0
        if i < 3:
            b[rad < .10 - .02 * i] = 3
        fr.append(wet(b, 4, 2, t, min_px=3, cover=.40, alpha=(.45, .75, .9, 1)))
    return np.array(fr)


@sprite("water_ball", "水", 96, 32, 20, True, ramp="water", use="水の珠・水弾。中で流れが渦を巻く")
def water_ball():
    X, Y = grid(96, 4)
    fr = []
    for i in range(32):
        t = i / 32
        th = np.arctan2(Y, X)
        r0 = .74 + .022 * np.sin(3 * th + TAU * t) + .010 * np.sin(5 * th - TAU * 2 * t) + .028 * np.sin(2 * th + 1 - TAU * t)
        rad = np.hypot(X, Y) / r0
        z = np.sqrt(np.clip(1 - rad ** 2, 0, 1))
        # 球面に貼った流れの筋
        lon = np.arctan2(X / r0, z + 1e-3) + t * TAU * .0
        lat = np.arcsin(np.clip(Y / r0, -1, 1))
        n = noise.fbm(lon * 1.1 + 3 + t * 4, lat * 2.6 + .5 * np.sin(lon * 2 + TAU * t), t * 2, (4, 0, 2), 3, seed=6)
        s = noise.ridged(lon * 1.0 + 9 + t * 4, lat * 2.2 + .4 * np.sin(lon * 1.7 - TAU * t), t * 2, (4, 0, 2), 2, seed=12)
        b = np.full(X.shape, 1, np.int16)
        b[(n < -.18) | (rad > .80) & (Y + X * .3 > .15)] = 0
        b[(s > .72)] = 2
        b[(s > .86)] = 3
        b[(rad > .93)] = 2
        b[(rad > .88) & (rad < .93) & (Y > .2)] = 1
        hl = np.hypot((X + .30) * .9 + (Y + .36) * .5, (Y + .36) * 1.5 - (X + .30) * .7)
        b[hl < .15] = 3
        b[np.hypot(X - .34, Y - .40) < .07] = 3
        b[rad > 1] = -1
        fr.append(wet(b, 4, 3, t * 3, 3, min_px=6, alpha=(.92, .85, .92, 1)))
    return np.array(fr)


@sprite("water_bubble", "水", 32, 16, 20, ramp="water", use="泡。昇って最後に弾ける")
def water_bubble():
    X, Y = grid(32, 8)
    fr = []
    for i in range(16):
        t = i / 15
        b = np.full(X.shape, -1, np.int16)
        if i < 12:
            a = TAU * i / 12
            r = .30 + .32 * out_pow(t * 1.8, 2)
            d = np.hypot(X * (1 + .06 * np.sin(a * 2)), Y * (1 - .06 * np.sin(a * 2)))
            b[d < r] = 0
            b[(d < r) & (d > r - .14)] = 1
            b[(d < r) & (d > r - .13) & (X + Y < -.1)] = 2
            b[np.hypot(X + r * .38, Y + r * .42) < .10] = 3
            b[np.hypot(X - r * .40, Y - r * .45) < .065] = 2
            al = (.22, .75, .95, 1)
        else:
            u = (i - 12) / 3
            for k in range(8):
                q = k / 8 * TAU + .3
                c = .60 + .24 * u
                b[np.hypot(X - np.cos(q) * c, Y - np.sin(q) * c) < .11 * (1 - u * .75)] = 3
            al = (.2, .7, .9, 1)
        fr.append(wet(b, 8, 1, t, min_px=1, alpha=al, scale=3))
    return np.array(fr)


@sprite("water_crest", "水", 128, 32, 20, True, ramp="water", use="押し寄せる波頭の側面。左右がつながる。下は無地の水", bleed=True)
def water_crest():
    X, Y = grid(128, 3)
    fr = []
    for i in range(32):
        t = i / 32
        P = TAU / 2          # x方向の周期2
        ph = P * X - TAU * t
        top = -.30 - .13 * np.sin(ph + .45 * np.sin(ph)) - .05 * np.sin(2 * ph + 1.3 - TAU * t)
        d = Y - top
        b = np.full(X.shape, 1, np.int16)
        # 吸い上げられて前へ折れる流れの筋
        c = noise.ridged(X * 2 + .55 * np.sin(Y * 3) - t * 4, Y * 1.1 + t * 2, t * 2, (4, 2, 2), 2, seed=7)
        b[c < .50] = 0
        b[c > .80] = 2
        b[c > .92] = 3
        # 波頭の泡: 丸い房が並び、爪のように垂れる
        r = R(6)
        fo = np.full(X.shape, -1.0)
        for k in range(30):
            x0 = -1 + (k + r.uniform(-.3, .3)) / 15 + 2 * t * (1 if k % 3 else 2)
            x0 = (x0 + 1) % 2 - 1
            p0 = P * x0 - TAU * t
            y0 = -.30 - .13 * np.sin(p0 + .45 * np.sin(p0)) - .05 * np.sin(2 * p0 + 1.3 - TAU * t)
            rr = r.uniform(.045, .115) * (1 + .25 * np.sin(TAU * t * 2 + k * 1.7))
            dy = r.uniform(-.02, .10)
            L = r.uniform(.0, .30)
            for o in (-2, 0, 2):
                fo = np.maximum(fo, rr - np.hypot(X - x0 - o, Y - y0 - dy))
                if L > .14:
                    yy = Y - y0 - dy
                    w = rr * .55 * np.sqrt(np.clip(1 - yy / L, 0, 1))
                    fo = np.maximum(fo, np.where((yy > 0) & (yy < L), w - np.abs(X - x0 - o + .25 * yy), -1))
        inside = (d > 0) | (fo > 0)
        b[fo > -.022] = 2
        b[fo > 0] = 3
        b[(fo > 0) & (fo < .022) & (d > .05)] = 2
        b[~inside] = -1
        # 飛び散る粒
        g1, _, gc = noise.worley(X * 7 - t * 14, Y * 7, t * 2, (14, 0, 2), 21)
        sp = (g1 < .24 * sat(1 + d * 3.2)) & (d < 0) & (gc > .55)
        b[sp] = 3
        f = wet(b, 3, 5, t * 4, 4, min_px=3, cover=.45, scale=7)
        fr.append(f)
    return np.array(fr)


@sprite("water_mist", "水", 96, 24, 20, ramp="water", filter="linear", use="水煙。滝・激流・着弾のあとに漂う")
def water_mist():
    X, Y = grid(96, 2)
    fr = []
    for i in range(24):
        t = i / 23
        s = lerp(1.9, 1.0, out_pow(t, 2))
        x, y = X * s, (Y + .10 * t) * s
        n = noise.fbm(x * 2 + 3, y * 2.2, t * 1.2, octaves=4, seed=8)
        d = 1 - np.hypot(x, y * 1.12) / .86
        a = smooth(0, .8, d + n * .55) * (1 - t ** 1.8) * smooth(1.0, .84, np.maximum(abs(X), abs(Y)))
        a = np.round(a * 5) / 5 * .5 + a * .5
        a = a.reshape(96, 2, 96, 2).mean((1, 3))
        fr.append(soft(sat(.62 + .4 * a), .15, sat(a * 1.2), a * .75))
    return np.array(fr)


@sprite("water_rain", "水", 64, 8, 24, True, ramp="water", use="雨の筋1本（縦）。伸ばして使う")
def water_rain():
    X, Y = grid(64, 6)
    fr = []
    for i in range(8):
        t = i / 8
        w = .040 * np.clip(np.sin(np.pi * np.clip((Y + .92) / 1.84, 0, 1)), 0, 1) ** .6 * (1 + .35 * np.sin(Y * 7 + TAU * t))
        w = w * np.where(Y > .45, 1.9, 1.0)
        d = w - np.abs(X)
        b = bands(d, [.012, .03], (d > 0) & (np.abs(Y) < .92))
        b = np.where(b >= 0, b + 1, -1).astype(np.int16)
        b[(np.sin(Y * 9 + TAU * t) < -.75) & (Y < .2)] = -1
        fr.append(wet(b, 6, 1, t, 1, min_px=2, cover=.3, alpha=(.5, .55, .8, 1)))
    return np.array(fr)


@sprite("water_jet", "水", 128, 16, 30, True, ramp="water", use="圧した水の線・放水の胴。左右がつながる帯", bleed=True)
def water_jet():
    X, Y = grid(128, 3)
    fr = []
    for i in range(16):
        t = i / 16
        x = X - t * 2
        edge = .40 + .05 * noise.fbm(x * 4 + 8, 1.5, t * 2, (8, 0, 2), 2, seed=2) + .05 * noise.fbm(x * 4 + 8, np.sign(Y) * 3 + 6.5, t * 2, (8, 0, 2), 3, seed=3)
        d = edge - np.abs(Y)
        n = noise.ridged(x * 1 + 4, Y * 4.0 + .35 * np.sin(np.pi * x * 2), t * 2, (2, 0, 2), 3, seed=5)
        b = np.full(X.shape, 1, np.int16)
        b[n < .48] = 0
        b[(n > .76) | (d < .07)] = 2
        b[(n > .90) | (np.abs(Y + .03 * np.sin(np.pi * x * 2)) < .06 + .03 * np.sin(np.pi * x * 4))] = 3
        b[d < 0] = -1
        g1, _, gc = noise.worley(x * 6 + 12, Y * 6, t * 2, (12, 0, 2), 6)
        b[(d < 0) & (d > -.20) & (g1 < .28) & (gc > .5)] = 2
        fr.append(wet(b, 3, 3, t * 2, 2, min_px=4, cover=.45, scale=7))
    return np.array(fr)


@sprite("water_whirl", "水", 128, 32, 20, True, ramp="water", use="渦潮（真上から）。中心へ巻き込む腕")
def water_whirl():
    X, Y = grid(128, 3)
    rad, th = np.hypot(X, Y), np.arctan2(Y, X)
    fr = []
    for i in range(32):
        t = i / 32
        sp = th + 3.6 * np.log(rad + .10) + TAU * t / 1 * 1
        u = sp / TAU * 5
        n = noise.fbm(np.cos(sp) * 1.6 + 4, np.sin(sp) * 1.6, rad * 3 + 9 + t * 0, octaves=3, seed=4) * .8
        s = np.sin(sp * 5 + n * 5) * .5 + .5
        e = .90 + .05 * noise.fbm(np.cos(th - TAU * 0) * 2.4, np.sin(th) * 2.4, t * 2, (0, 0, 2), 2, seed=8) - rad
        b = np.full(X.shape, 1, np.int16)
        b[(s < .28) | (rad < .17)] = 0
        b[s > .66] = 2
        b[(s > .93) & (rad > .10) & (n > -.12)] = 3
        b[(e < .06) & (s > .30)] = 3
        b[(e < 0) | ((e < .13) & (s < .22))] = -1
        fr.append(wet(b, 3, 3, t * 3, 3, min_px=6, scale=8))
    return np.array(fr)
