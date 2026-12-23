"""火: 舌・玉・爆ぜ・息・火の粉"""
import numpy as np

from nkfx import flame, noise, puff, stroke
from nkfx.core import (LV5, bands, compose, erosion, grid, in_pow, lerp, out_pow, pixelate, rank01, sample, sat, smax,
                       smooth, sprite)

FG = (0.10, 0.30, 0.55, 0.70, 0.80)          # 外側の段ほど普通に重ねる（明るい背景でも輪郭が残る）
EDG = (-0.12, 0.14, 0.42, 0.66)
TAU = 2 * np.pi


def cook(h, inside, ss, edges=EDG, lv=LV5, add=FG, cover=0.5, min_px=4, order=None, **kw):
    p = pixelate(bands(h, edges, inside), len(lv), ss, cover, min_px=min_px)
    return compose(p, lv, add, order=order, **kw)


@sprite("fire_tongue", "火", 64, 32, 24, True, use="燃える地面・松明・術の芯。根元が下端")
def fire_tongue():
    X, Y = grid(64)
    fr = []
    for i in range(32):
        t = i / 32
        f = smax(flame.body(X, Y, t, r=0.40, L=1.30), flame.licks(X, Y, t, 5, n=8, width=0.36), 0.06)
        fr.append(cook(flame.heat(f, Y, t, 0.36), f > 0, 4, seed=1, z=t * 4, pz=4))
    return np.array(fr)


@sprite("fire_tongue_b", "火", 64, 32, 24, True, use="火の舌の変化形。隣に並べて繰り返しを隠す")
def fire_tongue_b():
    X, Y = grid(64)
    fr = []
    for i in range(32):
        t = i / 32
        f = flame.body(X, Y, t + 0.4, r=0.34, L=1.05, sway=0.16)
        f = smax(f, flame.licks(-X, Y, t, 23, n=9, width=0.44, size=(0.12, 0.24), long=(0.5, 0.85), rise=1.2), 0.05)
        fr.append(cook(flame.heat(f, Y, t, 0.33, seed=4), f > 0, 4, seed=2, z=t * 4, pz=4))
    return np.array(fr)


@sprite("fire_pillar", "火", 128, 32, 24, True, use="火柱・大火の胴体。根元が下端")
def fire_pillar():
    X, Y = grid(128, 3)
    fr = []
    for i in range(32):
        t = i / 32
        f = flame.body(X, Y, t, base=0.90, r=0.40, L=1.72, sway=0.07)
        f = smax(f, flame.licks(X, Y, t, 41, n=9, base=0.86, width=0.42, size=(0.10, 0.19), long=(0.45, 0.75), rise=1.35,
                                narrow=0.55), 0.05)
        f = smax(f, flame.licks(X, Y, t, 77, n=8, base=0.84, width=0.26, size=(0.10, 0.18), long=(0.5, 0.8), rise=1.5,
                                narrow=0.7, sway=0.12), 0.04)
        h = flame.heat(f, Y, t, 0.34, base=0.88, top=1.9, seed=6, rough=0.30, rise=4)
        fr.append(cook(h, f > 0, 3, min_px=8, seed=3, z=t * 4, pz=4, scale=8))
    return np.array(fr)


@sprite("fire_flicker", "火", 32, 16, 16, True, use="小さなちらつき・蝋燭・指先の火")
def fire_flicker():
    X, Y = grid(32, 6)
    fr = []
    for i in range(16):
        t = i / 16
        f = smax(flame.body(X, Y, t, r=0.42, L=1.35, sway=0.16),
                 flame.licks(X, Y, t, 3, n=4, width=0.36, size=(0.2, 0.28)), 0.08)
        fr.append(cook(flame.heat(f, Y, t, 0.38, rough=0.05), f > 0, 6, min_px=4, seed=1, z=t * 2, pz=2, scale=3))
    return np.array(fr)


@sprite("fire_onibi", "火", 48, 24, 20, True, ramp="onibi", use="鬼火・狐火。丸い芯に長い尾")
def fire_onibi():
    X, Y = grid(48, 5)
    fr = []
    for i in range(24):
        t = i / 24
        bob = 0.03 * np.sin(TAU * t)
        yy = Y - bob
        ball = 0.34 - np.hypot(X, yy - 0.36)
        f = smax(ball, flame.body(X, yy, t, base=0.62, r=0.33, L=1.35, sway=0.17), 0.08)
        f = smax(f, flame.licks(X, yy, t, 9, n=5, base=0.5, width=0.30, size=(0.10, 0.17), long=(0.4, 0.6), rise=1.1), 0.05)
        core = 1.15 - np.hypot(X * 1.05, yy - 0.38) / 0.36
        h = np.maximum(core * 0.9, flame.heat(f, yy, t, 0.55, rough=0.05, cool=0.25) - 0.1)
        fr.append(cook(h, f > 0, 5, seed=1, z=t * 2, pz=2, scale=4))
    return np.array(fr)


def _ball(n, size, ss, seed, core, rs, tail):
    X, Y = grid(size, ss)
    fr = []
    rad, th = np.hypot(X, Y - 0.06), np.arctan2(Y - 0.06, X)
    for i in range(n):
        t = i / n
        r = np.random.default_rng(seed)
        wob = noise.fbm(np.cos(th) * 1.6 + 5, np.sin(th) * 1.6 - t * 3, t * 2, (0, 3, 2), 2, seed=seed) * 0.05
        f = core + wob - rad
        for k in range(18):
            ph = (k * 0.618) % 1
            a = (t * 2 + ph) % 1
            an = np.pi / 2 + (k / 18 + r.uniform(-.03, .03)) * TAU
            # 火先は縁に沿って上へ滑りながら伸びる
            up = np.angle(np.exp(1j * (-np.pi / 2 - an)))
            an2 = an + up * 0.42 * a
            g = np.sin(np.pi * a ** 0.8)
            d = np.angle(np.exp(1j * an2) * 0.55 + np.exp(-1j * np.pi / 2) * (0.35 + a * 0.6))
            ox, oy = np.cos(an2) * core * 0.72, 0.06 + np.sin(an2) * core * 0.72
            f = smax(f, flame.aimed(X, Y, ox, oy, d, r.uniform(*rs) * g + 1e-3, r.uniform(*tail) * (0.3 + 0.7 * g) * (1 - 0.35 * np.sin(an2)),
                                    np.sign(np.cos(an2)) * -0.10), 0.05)
        # 中身: 渦を巻く明暗
        sw = th + 2.4 * rad - t * TAU
        n1 = noise.fbm(np.cos(sw) * rad * 4.5, np.sin(sw) * rad * 4.5, t * 2, (0, 0, 2), 2, seed=seed + 5)
        h = np.minimum(f / 0.34, 1.15 - rad / (core * 1.5)) + n1 * 0.30 - 0.06
        fr.append(cook(h, f > 0, ss, edges=(-0.02, 0.18, 0.42, 0.68), min_px=6, seed=seed, z=t * 3, pz=3, scale=6))
    return np.array(fr)


@sprite("fire_ball", "火", 96, 32, 24, True, use="火球の芯（正面）。大火球は拡大して重ねる")
def fire_ball():
    return _ball(32, 96, 4, 12, 0.46, (0.13, 0.22), (0.34, 0.54))


@sprite("fire_ball_small", "火", 48, 16, 20, True, use="小さな火球・炎の弾")
def fire_ball_small():
    return _ball(16, 48, 5, 31, 0.42, (0.15, 0.24), (0.36, 0.52))


@sprite("fire_burst", "火", 128, 24, 30, use="着弾の爆ぜ。四方へ火の舌が飛び、ちぎれて消える")
def fire_burst():
    X, Y = grid(128, 3)
    rad = np.hypot(X, Y)
    fr = []
    r = np.random.default_rng(7)
    J = [(k * 2.39996 + r.uniform(-.25, .25), r.uniform(0.45, 1.0), r.uniform(.08, .20), r.uniform(-.05, .30), r.uniform(-.25, .25))
         for k in range(30)]
    for i in range(24):
        t = i / 23
        g = out_pow(t * 1.05, 3.2)
        f = np.full(X.shape, -1.0, np.float32)
        for a, sp, w, dl, bend in J:
            s = sat((t - 0.22 - dl) / 0.62)
            ww = w * (0.55 + 0.6 * min(1, t * 4)) * (1 - s ** 1.3)
            if ww < 0.012:
                continue
            q0 = max(0.0, g * 0.66 * sp - 0.10)
            L = (0.22 + 0.40 * np.sin(np.pi * min(1, t * 1.3 + 0.15)) * sp) * (1 - 0.4 * s)
            f = smax(f, flame.aimed(X, Y, np.cos(a) * q0, np.sin(a) * q0 - 0.16 * t * t, a - 0.45 * t * np.cos(a), ww, L, bend, 0.8), 0.045)
        f = smax(f, 0.20 + 0.30 * out_pow(t * 5, 2) - 0.9 * out_pow((t - 0.12) * 1.5, 1.2) - rad, 0.06)
        n = noise.fbm(X * 5, Y * 5 + t * 1.5, t * 3, octaves=2, seed=9)
        f = f - 0.10 * smooth(0.25, 1, t) * (n + 0.4)
        h = 1.30 - 1.15 * t ** 0.7 + n * 0.18 + np.minimum(f, 0.16) * 2.2 - 0.25 * rad
        fr.append(cook(h, f > 0, 3, edges=(0.26, 0.44, 0.66, 0.90), min_px=7, seed=4, z=t * 2, scale=8))
    return np.array(fr)


@sprite("fire_breath", "火", 96, 24, 24, use="吐く炎の一塊。膨らみながら冷え、欠けて消える。連ねて吐息に")
def fire_breath():
    rng = np.random.default_rng(6)
    C = puff.cluster(rng, 11, 0.44, 0.31)
    fr = []
    for i in range(24):
        t = i / 23
        g = 0.30 + 0.70 * out_pow(t * 1.3, 3)
        r2, B = np.random.default_rng(3), []
        for a, q, z, r, ph in C:
            e = sat((t + ph * 0.10 - 0.40) * 1.75)
            B += puff.cauliflower(r2, np.cos(a) * q * g, np.sin(a) * q * g + 0.10 - 0.24 * t ** 1.5, z * g, r * g * (1 - 0.15 * t), 1.0 - 0.10 * ph - 0.5 * q, e,
                                  kids=4, kr=(.4, .62), spread=.7)
        o = puff.render(B, 96, 4, seed=4, radius=0.8, center=(0, 0))
        hot = 1.18 - 1.05 * t ** 0.8 + 0.45 * o["cav"] - 0.42 * (o["lam"] - 0.45) + 0.55 * (o["heat"] - 0.75)
        fr.append(cook(hot, o["mask"], 4, edges=(0.22, 0.42, 0.66, 0.92), min_px=9, seed=5, z=t, scale=6))
    return np.array(fr)


@sprite("fire_wisp", "火", 48, 24, 24, use="ちぎれて昇る火の切れ端")
def fire_wisp():
    X, Y = grid(48, 5)
    fr = []
    for i in range(24):
        t = i / 23
        up = 0.95 * out_pow(t, 1.6)
        gr = min(1, 0.35 + t * 5) * (1 - t ** 3.0)
        sw = 0.22 * np.sin(t * 5.0 + 0.6)
        f = flame.tongue(X, Y, sw * 0.6, 0.80 - up * 0.66, 0.40 * gr + 1e-3, 1.10 * (0.5 + 0.5 * gr), 0.28 * np.sin(t * 7), 0.8, 0.10)
        if 0.3 < t:
            s = sat((t - 0.3) * 2.5)
            f = smax(f, flame.tongue(X, Y, -sw - 0.05, 0.60 - up * 0.98, 0.20 * gr * s + 1e-3, 0.6, -0.2), 0.03)
        bite = noise.fbm(X * 3, Y * 3 + t * 2, t * 2, octaves=2, seed=3)
        f = f - 0.12 * smooth(0.45, 1, t) * (bite + 0.5)
        h = f / 0.32 + 0.42 - 0.75 * t + 0.1 * bite
        fr.append(cook(h, f > 0, 5, edges=(0.10, 0.35, 0.62, 0.95), min_px=4, seed=2, z=t, scale=4))
    return np.array(fr)


@sprite("fire_ember", "火", 32, 16, 16, True, use="火の粉。ゆらめく小さな熾火")
def fire_ember():
    X, Y = grid(32, 8)
    fr = []
    for i in range(16):
        t = i / 16
        a = 0.5 + 0.5 * np.sin(TAU * t) * 0.8
        n = noise.fbm(X * 2.2, Y * 2.2, t * 2, (0, 0, 2), 2, seed=5) * 0.10
        f = 0.30 + 0.10 * a + n - np.hypot(X * (1.05 + 0.2 * np.sin(TAU * t * 2)), Y * 0.92)
        f = smax(f, flame.tongue(X, Y, 0, 0.16, 0.26, 0.75 + 0.2 * a, 0.10 * np.sin(TAU * t), 0.9), 0.06)
        h = f / 0.36 + 0.10 * a
        o = cook(h, f > 0, 8, edges=(0.10, 0.34, 0.60, 0.86), add=(0.5, 0.7, 0.85, 1, 1), min_px=3, seed=1, z=t * 2, pz=2, scale=3)
        fr.append(o)
    return np.array(fr)


@sprite("fire_ring", "火", 128, 24, 30, use="足元から広がる火の輪（真上・正面どちらでも）")
def fire_ring():
    X, Y = grid(128, 3)
    rad, th = np.hypot(X, Y), np.arctan2(Y, X)
    fr = []
    for i in range(24):
        t = i / 23
        R = (0.10 + 0.53 * out_pow(t, 2.6)) * (1 + 0.07 * noise.fbm(np.cos(th) * 1.5, np.sin(th) * 1.5, t, seed=2))
        w = 0.085 * np.sin(np.pi * min(1, t * 0.95 + 0.24)) ** 0.8 * (1 - 0.35 * t) * 1.0
        wm = float(w)
        A = np.linspace(0, TAU, 9)
        Rr = (0.10 + 0.53 * out_pow(t, 2.6)) * (1 + 0.07 * noise.fbm(np.cos(A) * 1.5, np.sin(A) * 1.5, t, seed=2))
        # 角度方向に並ぶ火先。外へ反り、回りながら伸びる
        w = w * np.clip(0.75 + 1.0 * noise.fbm(np.cos(th + t) * 1.7, np.sin(th + t) * 1.7, 4 + t, octaves=2, seed=8) - 0.55 * t, 0.06, 2)
        f = w - np.abs(rad - R)
        r = np.random.default_rng(5)
        for k in range(19):
            a = k / 19 * TAU + r.uniform(-.13, .13) + 0.7 * t
            big = r.uniform(0.35, 1.0) ** 1.4
            L = 0.46 * big * np.sin(np.pi * min(1, t * 0.95 + 0.14)) + 0.05
            q = np.interp(np.mod(a, TAU), np.linspace(0, TAU, 9), Rr) - wm * 0.4
            f = smax(f, flame.aimed(X, Y, np.cos(a) * q, np.sin(a) * q, a + 0.95, wm * (.6 + 1.1 * big) + 1e-3, L + wm, -0.16, 0.85), 0.05)
        n = noise.fbm(X * 5, Y * 5, t * 3, octaves=2, seed=4)
        f = f - 0.13 * smooth(0.55, 1.25, t) * (n + 0.55)
        h = f / 0.09 * 0.42 + 0.62 - 0.72 * t + 0.16 * n
        fr.append(cook(h, f > 0, 3, edges=(0.16, 0.38, 0.62, 0.86), min_px=6, seed=9, z=t * 2, scale=9))
    return np.array(fr)


@sprite("fire_spark", "火", 64, 16, 30, use="線香花火のように枝分かれして爆ぜる火花")
def fire_spark():
    fr = []
    r = np.random.default_rng(8)
    J = []
    for k in range(11):
        a = k / 11 * TAU + r.uniform(-.22, .22)
        L = r.uniform(.45, .80)
        kids = [(a + s * r.uniform(.5, .95), r.uniform(.16, .30)) for s in (-1, 0.15, 1)]
        J.append((a, L, r.uniform(0, .18), kids))
    for i in range(16):
        t = i / 15
        L = stroke.Lines(64, 6)
        for a, ln, dl, kids in J:
            s = sat((t - dl) / 0.85)
            if s <= 0 and i > 0:
                continue
            head = ln * out_pow(s * 1.4 + 0.12, 2.5)
            tail = ln * in_pow(s * 1.12, 1.5)
            if head - tail > 0.02:
                p = np.linspace(tail, head, 8)[:, None] * np.array([[np.cos(a), np.sin(a)]])
                p[:, 1] += 0.16 * (p[:, 0] ** 2 + p[:, 1] ** 2) * t
                L.add(p, np.linspace(0.012, 0.048, 8) * (1 - 0.5 * s))
            if s > 0.42:
                u = (s - 0.42) / 0.58
                bx, by = np.cos(a) * ln * 0.92, np.sin(a) * ln * 0.92 + 0.16 * ln * ln * t
                for ka, kl in kids:
                    h0, h1 = kl * in_pow(u, 1.3), kl * out_pow(u * 1.3 + .15, 2)
                    if h1 - h0 > 0.015:
                        L.add([[bx + np.cos(ka) * h0, by + np.sin(ka) * h0], [bx + np.cos(ka) * h1, by + np.sin(ka) * h1]], 0.030 * (1 - 0.6 * u))
        X, Y = grid(64, 6)
        core = (0.20 + 0.06 * (i % 2)) * (1 - t * 1.6) - np.hypot(X, Y)
        f = np.maximum(1 - L.d, core * 10)
        h = np.where(core > 0, 1.0, 0.95 - 0.55 * t + 0.35 * (1 - L.d) - 0.25 * (1 - L.u))
        fr.append(cook(h, f > 0, 6, edges=(0.25, 0.45, 0.62, 0.86), add=(0.5, 0.7, 0.85, 1, 1), cover=0.32, min_px=2, seed=2, scale=5))
    return np.array(fr)


@sprite("fire_trail", "火", 64, 20, 24, use="飛ぶ火の後ろに置く尾。縮みながら上へ流れる")
def fire_trail():
    X, Y = grid(64, 4)
    fr = []
    for i in range(20):
        t = i / 19
        r = np.random.default_rng(14)
        f = np.full(X.shape, -1.0, np.float32)
        for k in range(9):
            a = r.uniform(0, TAU)
            q = r.uniform(0, .30) * (0.5 + 0.7 * out_pow(t))
            lf = sat(1 - max(0.0, t + r.uniform(-.12, .16)) ** 1.5)
            f = smax(f, flame.aimed(X, Y, np.cos(a) * q, np.sin(a) * q + 0.24 - 0.35 * t, -np.pi / 2 + np.cos(a) * 0.5,
                                    r.uniform(.16, .27) * lf + 1e-3, r.uniform(.45, .75) * (0.45 + 0.55 * lf), r.uniform(-.15, .15), .8), 0.05)
        n = noise.fbm(X * 4, Y * 4 + 2 * t, t * 2, octaves=2, seed=2)
        f = f - 0.10 * smooth(.35, 1, t) * (n + .6)
        fr.append(cook(f / 0.26 + 0.55 - 0.85 * t + 0.15 * n, f > 0, 4, edges=(0.12, 0.36, 0.62, 0.92), min_px=5, seed=3, z=t, scale=5))
    return np.array(fr)


@sprite("fire_carpet", "火", 128, 32, 24, True, use="地面に並ぶ低い炎の帯。左右がつながる", bleed=True)
def fire_carpet():
    X, Y = grid(128, 3)
    fr = []
    r = np.random.default_rng(3)
    J = [(-1 + (k + r.uniform(.2, .8)) / 9 * 2, r.uniform(.12, .19), r.uniform(.6, 1.15), r.uniform(0, 1), r.choice([1, 2])) for k in range(9)]
    for i in range(32):
        t = i / 32
        f = np.full(X.shape, -1.0, np.float32)
        base = 0.80
        for cx, w, L, ph, c in J:
            a = (t * c + ph)
            p = 0.5 + 0.5 * np.sin(TAU * a)
            for o in (-2, 0, 2):
                f = smax(f, flame.tongue(X, Y, cx + o, base, w * 1.25, L * (0.6 + 0.4 * p), 0.12 * np.sin(TAU * a + 2), .8, 0.05 * np.sin(TAU * t)), 0.06)
                b = (a * 1.0) % 1                       # ちぎれて昇る火先
                g = np.sin(np.pi * b) * sat((1 - b) * 2)
                f = smax(f, flame.tongue(X, Y, cx + o + 0.10 * np.sin(b * 6 + ph * 9), base - 0.25 - b * L * 0.9, 0.09 * g + 1e-3, 0.30 * g + .02, 0.08), 0.03)
        f = np.maximum(f, 0.07 + 0.02 * np.sin(X * np.pi * 3 + TAU * t) - np.abs(Y - base))
        h = flame.heat(f, Y, t, 0.20, base=base, top=1.0, seed=3, cool=0.55, rough=0.0)
        n = noise.fbm(X * 5 + 5, Y * 3 + t * 6, t * 2, (10, 6, 2), 2, seed=2)
        fr.append(cook(h + n * 0.14, f > 0, 3, edges=(-0.10, 0.22, 0.55, 0.85), min_px=7, seed=3, z=t * 4, pz=4, scale=8))
    return np.array(fr)
