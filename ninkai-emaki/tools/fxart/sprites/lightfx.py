"""光・打撃・気: 閃光、斬撃、衝撃、チャクラ"""
import numpy as np

from nkfx import flame, noise, puff, stroke
from nkfx.core import (bands, compose, grid, in_pow, lerp, out_pow, pixelate, rank01, sat, shrink, smax, smooth, soft, sprite)
from sprites.blast import star

TAU = 2 * np.pi
R = np.random.default_rng


def lin(size, ss, fn, frames=1):
    """なめらかな光。fn(X,Y,i)->(熱, 濃さ)。端は必ず0に落とす"""
    X, Y = grid(size, ss)
    e = smooth(1.0, .86, np.maximum(np.abs(X), np.abs(Y)))
    fr = []
    for i in range(frames):
        h, a = fn(X, Y, i)
        a = shrink(sat(a) * e, ss)
        h = shrink(sat(h), ss)
        f = soft(h, 1.0, sat(.05 + a), a)
        f[a < .006] = 0
        fr.append(f)
    return np.array(fr)


@sprite("light_glow", "光", 64, 1, 1, ramp="light", filter="linear", use="やわらかい丸い光。何にでも添える下地")
def light_glow():
    def f(X, Y, i):
        r = np.hypot(X, Y)
        a = np.exp(-(r / .34) ** 2) * .75 + .25 * sat(1 - r) ** 2
        return .25 + .75 * np.exp(-(r / .24) ** 2), a
    return lin(64, 4, f)


@sprite("light_core", "光", 64, 1, 1, ramp="light", filter="linear", use="芯の強い光の玉。弾や掌の中心")
def light_core():
    def f(X, Y, i):
        r = np.hypot(X, Y)
        return .35 + .65 * smooth(.42, .20, r), smooth(.44, .30, r) + .55 * np.exp(-(r / .45) ** 2)
    return lin(64, 4, f)


@sprite("light_flare", "光", 128, 16, 30, ramp="light", filter="linear", use="閃きの星。十字の長い光が伸びて縮む")
def light_flare():
    def f(X, Y, i):
        t = i / 15
        s = min(1, t * 5 + .35) * (1 - t) ** 1.2 + .02
        r = np.hypot(X, Y)
        a = np.exp(-(r / (.16 * s + .02)) ** 2)
        for an, ln, w in ((.0, .95, .026), (np.pi / 2, .62, .022), (.62, .34, .012), (-.62, .34, .012)):
            p, q = X * np.cos(an) + Y * np.sin(an), -X * np.sin(an) + Y * np.cos(an)
            a = a + np.exp(-np.abs(p) / (ln * .42 * s + 1e-3)) * np.exp(-(q / (w * (.5 + s))) ** 2)
        a = a + .35 * s * np.exp(-(r / .30) ** 2)
        return .3 + .8 * a, a
    return lin(128, 3, f, 16)


@sprite("light_spokes", "光", 128, 32, 24, True, ramp="light", use="合掌の玉の後ろに回る放射状の光。長短の筋が入れ替わる")
def light_spokes():
    X, Y = grid(128, 4)
    rad, th = np.hypot(X, Y), np.arctan2(Y, X)
    rng = R(4)
    J = [(k / 34 * TAU + rng.uniform(-.06, .06), (.92, .52, .72, .60)[k % 4] * rng.uniform(.9, 1), (.050, .030, .042, .026)[k % 4], rng.uniform(0, 1), (1, 2)[k % 2]) for k in range(34)]
    D = [np.abs(np.angle(np.exp(1j * (th - a)))).astype(np.float32) * np.maximum(rad, .3) for a, *_ in J]
    fr = []
    for i in range(32):
        t = i / 32
        b = np.full(X.shape, -1, np.int16)
        v = np.full(X.shape, -1.0)
        for (a, ln, w, ph, c), d in zip(J, D):
            g = .5 + .5 * np.sin(TAU * (t * c + ph))
            q = ln * (.55 + .45 * g)
            # 根元は細く、中ほどで膨らみ、先で尖る
            u = sat((rad - .20) / (q - .20))
            ww = w * (.05 + 1.8 * np.sin(np.pi * np.clip(u * 1.08 - .08, 0, 1) ** .7)) * (rad > .20) * (rad < q) * (.45 + .55 * g)
            v = np.maximum(v, np.where((rad > .20) & (rad < q), ww * .52 - d, -1))
        b[v > 0] = 1
        b[v > .005] = 2
        b[v > .011] = 3
        rr = np.abs(rad - .22 - .015 * np.sin(TAU * t * 2))
        b[(rr < .017)] = 2
        b[(rr < .009)] = 3
        fr.append(compose(pixelate(b, 4, 4, .36, keep=1, min_px=3), (.25, .45, .72, 1), (.7, .8, .9, 1), (.6, .75, .9, 1), seed=2, z=t * 3, pz=3, scale=9))
    return np.array(fr)


def _ring(w, seed):
    def f(X, Y, i):
        t = i / 15
        r = np.hypot(X, Y)
        q = .08 + .74 * out_pow(t, 2.6)
        ww = w * (1 - .75 * t) + .008
        a = np.exp(-((r - q) / ww) ** 2) + .45 * np.exp(-np.abs(r - q) / (ww * 3)) * (r < q)
        a = a * (1 - t) ** .7
        return .3 + .75 * np.exp(-((r - q) / (ww * .6)) ** 2) * (1 - .5 * t), a
    return lin(128, 3, f, 16)


sprite("light_ring_thin", "光", 128, 16, 30, ramp="light", filter="linear", use="細い光の輪が広がる")(lambda: _ring(.030, 1))
sprite("light_ring_thick", "光", 128, 16, 30, ramp="light", filter="linear", use="太い光の輪が広がる。衝撃の下地")(lambda: _ring(.105, 2))


@sprite("light_streak", "光", 128, 1, 1, ramp="light", filter="linear", use="横長のレンズの筋。閃光に重ねる")
def light_streak():
    def f(X, Y, i):
        a = np.exp(-(X / .38) ** 2) * np.exp(-(Y / (.016 + .030 * np.exp(-(X / .22) ** 2))) ** 2)
        a = a + .30 * np.exp(-(X / .55) ** 2) * np.exp(-(Y / .10) ** 2)
        return .25 + .9 * a, a
    return lin(128, 3, f)


@sprite("light_rays", "光", 128, 32, 16, True, ramp="light", filter="linear", use="背後から差す光の筋（後光）。ゆっくり揺れる")
def light_rays():
    def f(X, Y, i):
        t = i / 32
        r, th = np.hypot(X, Y), np.arctan2(Y, X)
        n = noise.fbm(np.cos(th) * 4.2 + 6.37, np.sin(th) * 4.2 + 6.61, t * 2, (0, 0, 2), 3, seed=3)
        m = noise.fbm(np.cos(th) * 9 + 9.43, np.sin(th) * 9 + 9.71, t * 2, (0, 0, 2), 2, seed=9)
        a = sat(n * 1.5 + .35 + .5 * m) * np.exp(-r * 1.9) * smooth(.02, .22, r) * 1.7 + 1.3 * np.exp(-(r / .13) ** 2)
        return .25 + .7 * a, a * .95 * smooth(1.0, .55, r)
    return lin(128, 2, f, 32)


@sprite("light_sparkle", "光", 48, 16, 24, ramp="light", use="きらめき。四つ角の星が開いて閉じる")
def light_sparkle():
    X, Y = grid(48, 6)
    fr = []
    for i in range(16):
        t = i / 15
        s = np.sin(np.pi * min(1, t * .92 + .10)) ** .7
        a = .4 * t
        x, y = X * np.cos(a) - Y * np.sin(a), X * np.sin(a) + Y * np.cos(a)
        r = .90 * s
        f = r - (np.abs(x) ** .52 + np.abs(y) ** .52) ** (1 / .52) * 1.0
        b = np.full(X.shape, -1, np.int16)
        b[f > 0] = 1
        b[f > .16 * r] = 2
        b[f > .40 * r] = 3
        if t > .3:
            for k in range(4):
                an = k * np.pi / 2 + np.pi / 4 + a
                q = .30 + .40 * out_pow((t - .3) / .7)
                d = .07 * (1 - t) * 1.6 - (np.abs(X - np.cos(an) * q) + np.abs(Y - np.sin(an) * q))
                b[d > 0] = 3
        fr.append(compose(pixelate(b, 4, 6, .34, keep=0, min_px=1), (.3, .5, .76, 1), (.7, .8, .9, 1), seed=2, scale=4))
    return np.array(fr)


# ---------------------------------------------------------------- 打撃
HV = (0.20, 0.46, 0.74, 1.0)
HA = (.35, .50, .65, .75)


@sprite("hit_light", "打撃", 96, 10, 30, ramp="light", use="軽い打撃の星。最初のコマが最大")
def hit_light():
    X, Y = grid(96, 5)
    rng = R(6)
    P = [(k / 9 * TAU + rng.uniform(-.2, .2), rng.uniform(.6, 1)) for k in range(9)]
    fr = []
    for i in range(10):
        t = i / 9
        b = np.full(X.shape, -1, np.int16)
        if i < 5:
            r = (.70, .82, .74, .58, .40)[i]
            d = (.50, .32, .20, .10, .04)[i]
            for k, m in ((0, 1.16), (2, 1.0), (3, .74)):
                b[star(X, Y, r * m, 8, 11, d, .2)] = k
        L = stroke.Lines(96, 5)
        for a, v in P:
            q1 = .86 * v * out_pow(t * 1.2 + .25, 2.4)
            q0 = q1 - (.30 * (1 - t) ** 1.2 + .02)
            if q0 > .1 and i < 9 and i > 0:
                c, s = np.cos(a), np.sin(a)
                L.add([(c * q0, s * q0), (c * q1, s * q1)], [.004, .034 * (1 - t) + .006], pad=.01)
        on = L.d < 1
        b[on] = np.maximum(b[on], 2)
        b[on & (L.u > .5)] = 3
        fr.append(compose(pixelate(b, 4, 5, .34, keep=1, min_px=2), HV, HA, seed=1, z=t, scale=6))
    f = np.array(fr)
    f[-1] = np.where(f[-1][..., 3:] > 0, f[-1], 0)
    return f


@sprite("hit_heavy", "打撃", 128, 14, 30, ramp="light", use="重い打撃。裂けた閃光→衝撃の輪→飛ぶ欠片")
def hit_heavy():
    X, Y = grid(128, 4)
    rad, th = np.hypot(X, Y), np.arctan2(Y, X)
    rng = R(16)
    P = [(k / 16 * TAU + rng.uniform(-.15, .15), rng.uniform(.55, 1), rng.uniform(.6, 1.3)) for k in range(16)]
    fr = []
    for i in range(14):
        t = i / 13
        b = np.full(X.shape, -1, np.int16)
        if i > 1:
            q = .22 + .58 * out_pow((i - 1) / 12, 2.4)
            n = noise.fbm(np.cos(th) * 2.4, np.sin(th) * 2.4, t * 2, octaves=2, seed=3)
            w = .085 * (1 - t) ** 1.2 * (1 + .6 * n) * np.clip(1.2 - 1.5 * sat(t - .35) * (1 + 2 * n), 0, 1)
            on = (np.abs(rad - q) < w) & (w > .010)
            b[on] = 1
            b[on & (rad > q - w * .1)] = 2
            b[on & (rad > q + w * .45)] = 3
        if i < 6:
            r = (.62, .74, .74, .68, .58, .44, .28)[i]
            d = (.55, .38, .26, .10, .05, .03, .02)[i]
            for k, m in ((0, 1.18), (1, 1.10), (2, 1.0), (3, .76)):
                s = star(X, Y * (1 + .12 * (i % 2)), r * m, 13, 21 + (i // 3), d, .1)
                b[s] = np.maximum(b[s], k)
        L = stroke.Lines(128, 4)
        for a, v, w in P:
            q1 = .90 * v * out_pow(t * 1.15 + .18, 2.6)
            q0 = q1 - (.34 * (1 - t) ** 1.3 + .02)
            if q0 > .12 + .25 * t and i > 0:
                c, s = np.cos(a), np.sin(a)
                L.add([(c * q0, s * q0), (c * q1, s * q1)], [.004, (.030 * (1 - t) + .004) * w], pad=.01)
        on = L.d < 1
        b[on] = np.maximum(b[on], 2)
        b[on & (L.u > .45)] = 3
        fr.append(compose(pixelate(b, 4, 4, .36, keep=1, min_px=3), HV, HA, seed=1, z=t, scale=8))
    return np.array(fr)


def _slash(kind):
    """斬撃の弧。刃先が走り、尾が細く残る（右回り）"""
    X, Y = grid(128, 4)
    x, y, a0, span, R0, thick, sq = kind
    px, py = X - x, (Y - y) / sq
    r, th = np.hypot(px, py), np.arctan2(py, px)
    u = ((th - a0) % TAU) / span                    # 0=振り始め 1=振り終わり
    n = noise.fbm(u * 3, r * 16, .5, octaves=3, seed=5)
    m = noise.fbm(u * 1.6, r * 30, 3.5, octaves=2, seed=6)
    fr = []
    N = 12
    for i in range(N):
        t = i / (N - 1)
        head = sat(out_pow(t * 2.2 + .22, 2.2)) * 1.0
        tail = in_pow(sat((t - .12) / .88), 1.35) * .98
        s = (u - tail) / max(1e-3, head - tail)
        on = (s > 0) & (s < 1) & (u < 1)
        env = np.clip(np.sin(np.pi * np.clip(s, 0, 1) ** 1.9), 0, 1) ** .75 * np.sin(np.pi * np.clip(u * .90 + .05, 0, 1)) ** .5
        w = thick * env * (1 - .72 * t ** 1.2)
        v = (R0 - r) / np.maximum(w, 1e-4)                 # 0=外の刃 1=内側
        on &= (v > 0) & (v < 1) & (w > .006)
        gone = m > 1.15 - 1.4 * t * (1 + .5 * v)
        b = np.full(X.shape, -1, np.int16)
        b[on] = 0
        b[on & (v < .78 + .35 * n)] = 1
        b[on & (v < .46 + .30 * n)] = 2
        b[on & (v < (.24 + .16 * n) * (1 - .4 * t))] = 3
        b[gone & (v > .14)] = -1
        # 刃から散る筋
        fly = (v < 0) & (v > -.45) & (s > .35) & (s < 1) & (m > .55) & (w > .03) & (t < .6)
        b[fly] = 2
        fr.append(compose(pixelate(b, 4, 4, .40, keep=1, min_px=4), HV, HA, (.7, .85, 1, 1), order=None, seed=2, z=t, scale=8))
    return np.array(fr)


for _i, (_k, _u) in enumerate((((0, .10, np.radians(170), np.radians(200), .84, .40, .92), "水平の薙ぎ（上弧）"),
                               ((-.10, .06, np.radians(-115), np.radians(190), .86, .30, 1.0), "縦の斬り下ろし（右弧）"),
                               ((0, .30, np.radians(182), np.radians(176), .88, .20, .46), "低く平たい払い"),
                               ((0, 0, np.radians(100), np.radians(330), .82, .34, 1.0), "一回転の大斬り"))):
    sprite(f"slash_{_i + 1}", "打撃", 128, 12, 30, ramp="steel", use=_u + "。右回り。左右反転で逆の振り")(lambda k=_k: _slash(k))


@sprite("slash_thrust", "打撃", 128, 10, 30, ramp="steel", use="突き。右へ一直線に走る光")
def slash_thrust():
    X, Y = grid(128, 4)
    fr = []
    for i in range(10):
        t = i / 9
        h = -.80 + 1.68 * sat(out_pow(t * 2.4 + .25, 2))
        q = -.80 + 1.60 * in_pow(sat(t * 1.05 - .05), 1.6)
        L = max(.05, h - q)
        u = (X - q) / L
        w = .15 * (1 - t) ** .9 * np.where(u < .82, sat(u / .82) ** 1.3, sat((1 - u) / .18) ** .9)
        n = noise.fbm(X * 2 - t * 3, Y * 14, .5, octaves=2, seed=3)
        f = w - np.abs(Y) * (1 + .5 * n * (1 - u))
        on = (f > 0) & (u > 0) & (u < 1)
        b = np.full(X.shape, -1, np.int16)
        b[on] = 1
        b[on & (f > w * .35)] = 2
        b[on & (f > w * .62)] = 3
        for s in (-1, 1):
            d = (.020 * (1 - t)) - np.abs(Y - s * (.10 + .20 * sat((X - q) / L) * t))
            b[(d > 0) & (u > .25) & (u < .8) & (b < 0)] = 1
        fr.append(compose(pixelate(b, 4, 4, .36, keep=1, min_px=3), HV, HA, seed=2, z=t, scale=8))
    return np.array(fr)


@sprite("shock_ring", "打撃", 128, 16, 30, ramp="light", use="衝撃波の輪（絵筆の掠れつき）")
def shock_ring():
    X, Y = grid(128, 4)
    rad, th = np.hypot(X, Y), np.arctan2(Y, X)
    fr = []
    for i in range(16):
        t = i / 15
        q = .14 + .72 * out_pow(t, 3.0)
        n = noise.fbm(th / TAU * 6, rad * 3 - t, .5, (6, 0, 0), 3, seed=6)
        s = noise.fbm(th / TAU * 40, rad * 2.4, t, (40, 0, 0), 2, seed=8)
        w = (.20 * (1 - t) ** 1.4 + .016) * (1 + .5 * n)
        v = (q - rad) / w
        on = (v > 0) & (v < 1 + .7 * s) & (rad > .03)
        on &= s < 1.05 - 1.15 * sat(t - .25) * (1.0 + v)
        b = np.full(X.shape, -1, np.int16)
        b[on] = 0
        b[on & (v < .75 + .4 * s)] = 1
        b[on & (v < .44 + .3 * s)] = 2
        b[on & (v < .20)] = 3
        fr.append(compose(pixelate(b, 4, 4, .42, keep=1, min_px=4), HV, HA, (.55, .75, .95, 1), seed=1, z=t, scale=9))
    return np.array(fr)


@sprite("speed_lines", "打撃", 128, 12, 24, True, ramp="light", use="集中線の弾け。中央が空く。2コマごとに入れ替わる", snap=True)
def speed_lines():
    X, Y = grid(128, 4)
    fr = []
    for i in range(12):
        rng = R(40 + i // 2)
        L = stroke.Lines(128, 4)
        for k in range(40):
            a = k / 40 * TAU + rng.uniform(-.07, .07)
            q0 = rng.uniform(.36, .62) + (.03 if i % 2 else 0)
            c, s = np.cos(a), np.sin(a)
            q1 = .93 * rng.uniform(.86, 1)
            L.add([(c * q0, s * q0), (c * q1 * .8 + c * q0 * .2, s * q1 * .8 + s * q0 * .2), (c * q1, s * q1)], np.array([.002, .020, .006]) * rng.uniform(.5, 1.5), pad=.01)
        b = np.full(X.shape, -1, np.int16)
        on = L.d < 1
        b[on] = 2
        b[on & (L.u > .35)] = 3
        b[on & (L.u > .88)] = 1
        fr.append(compose(pixelate(b, 4, 4, .34, keep=0, min_px=3), HV, HA, seed=1, scale=9))
    return np.array(fr)


@sprite("cross_cut", "打撃", 128, 14, 30, ramp="steel", use="十文字の斬り。一太刀目→二太刀目→閃き")
def cross_cut():
    X, Y = grid(128, 4)
    fr = []
    for i in range(14):
        t = i / 13
        L = stroke.Lines(128, 4)
        for k, (a, dl) in enumerate(((.62, 0), (-.62 + np.pi, .16))):
            u = sat((t - dl) / (1 - dl))
            if t < dl:
                continue
            h = sat(out_pow(u * 3.0 + .28, 2))
            q = .30 * in_pow(sat((u - .30) / .70), 1.5)
            h = h - .30 * in_pow(sat((u - .45) / .55), 1.5)
            if h - q < .03:
                continue
            c, s = np.cos(a), np.sin(a)
            z = np.linspace(q, h, 40)
            p = np.stack([c * (z * 2 - 1) * .88, s * (z * 2 - 1) * .88 + .05 * np.sin(z * np.pi)], -1)
            L.add(p, .092 * (1 - u) ** .9 * np.sin(np.pi * np.clip((z - q) / (h - q), .01, .99) ** 1.5) + 1e-3, u=z, pad=.03)
        b = np.full(X.shape, -1, np.int16)
        b[(L.d < 1.55) & (L.w > .01)] = 0
        b[L.d < 1.18] = 1
        b[L.d < .86] = 2
        b[L.d < .52] = 3
        if .2 < t < .75:
            g = sat(1 - (t - .2) / .55)
            for k, m in ((1, 1.2), (3, .85)):
                b[star(X, Y, .34 * g * m, 8, 3, .18, .39)] = k
        fr.append(compose(pixelate(b, 4, 4, .36, keep=1, min_px=4), HV, HA, (.6, .8, 1, 1), seed=1, z=t, scale=8))
    return np.array(fr)


# ---------------------------------------------------------------- 気
CV = (0.18, 0.40, 0.66, 1.0)
CA = (.45, .60, .75, .90)


@sprite("chakra_aura", "気", 96, 32, 24, True, ramp="chakra", use="体を包んで立ち昇る気。中央は薄く、縁が炎のように揺れる。足元が下端")
def chakra_aura():
    X, Y = grid(96, 4)
    fr = []
    for i in range(32):
        t = i / 32
        f = np.full(X.shape, -1.0)
        for k, (cx, r, ln) in enumerate(((-.42, .20, 1.05), (-.22, .24, 1.45), (.02, .26, 1.66), (.24, .24, 1.38), (.43, .20, 1.0))):
            p = TAU * (t * (1 + k % 2) + k * .37)
            f = smax(f, flame.tongue(X, Y, cx + .03 * np.sin(p), .84, r, ln * (1 + .09 * np.sin(p + 1)), .10 * np.sin(p) - cx * .25, .55, .05 * np.cos(p)), .10)
        f = smax(f, .30 - np.hypot(X * .52, Y - .60), .12)
        f = smax(f, flame.licks(X, Y, t, 61, n=9, base=.80, width=.60, size=(.08, .14), long=(.40, .65), rise=1.35, narrow=.45), .04)
        n = noise.ridged(X * 2.4, Y * 1.0 + t * 3, t * 2, (0, 3, 2), 2, seed=5)
        b = np.full(X.shape, -1, np.int16)
        on = f > 0
        rim = f + .05 * n
        b[on & (rim < .22)] = 0
        b[on & (rim < .150)] = 1
        b[on & (rim < .092)] = 2
        b[on & (f < .032)] = 3
        b[on & (n > .86) & (Y < .7)] = np.maximum(b, 0)[on & (n > .86) & (Y < .7)]
        b[on & (n > .93) & (Y < .7)] = np.maximum(b, 1)[on & (n > .93) & (Y < .7)]
        fr.append(compose(pixelate(b, 4, 4, .45, min_px=4), CV, CA, (.40, .62, .85, 1), seed=2, z=t * 4, pz=4, scale=6))
    return np.array(fr)


@sprite("chakra_thread", "気", 128, 16, 20, True, ramp="chakra", use="気の糸。左右がつながる。糸操り・結界の線", bleed=True)
def chakra_thread():
    X, Y = grid(128, 4)
    fr = []
    for i in range(16):
        t = i / 16
        b = np.full(X.shape, -1, np.int16)
        for k, (am, fq, w, sp) in enumerate(((.10, 1, .034, 1), (.16, 2, .018, -1), (.13, 3, .013, 2))):
            y = am * np.sin(np.pi * fq * X + TAU * sp * t + k * 2)
            d = np.abs(Y - y) / np.sqrt(1 + (am * np.pi * fq * np.cos(np.pi * fq * X + TAU * sp * t + k * 2)) ** 2)
            pu = 1 + .6 * np.sin(np.pi * 2 * X - TAU * t * 2 + k)
            b[d < w * 2.4 * pu] = np.maximum(b, 0)[d < w * 2.4 * pu]
            b[d < w * 1.3 * pu] = np.maximum(b, 1 if k else 2)[d < w * 1.3 * pu]
            b[d < w * .6 * pu] = 3
        fr.append(compose(pixelate(b, 4, 4, .36, keep=1, min_px=3), CV, CA, (.4, .7, .9, 1), seed=2, scale=9))
    return np.array(fr)


@sprite("chakra_mote", "気", 32, 16, 20, True, ramp="chakra", use="集まる気の粒。尾を引いて小さく回る")
def chakra_mote():
    X, Y = grid(32, 8)
    fr = []
    for i in range(16):
        a = TAU * i / 16
        L = stroke.Lines(32, 8)
        s = np.linspace(0, 1, 24)
        an = a - 2.6 * (1 - s)
        L.add(np.stack([np.cos(an) * .44, np.sin(an) * .44], -1), .19 * s ** 1.4 + .004, pad=.05)
        hx, hy = np.cos(a) * .44, np.sin(a) * .44
        d = np.hypot(X - hx, Y - hy)
        b = np.full(X.shape, -1, np.int16)
        on = L.d < 1
        b[on] = 1
        b[on & (L.u < .45)] = 0
        b[on & (L.d < .6) & (L.u > .6)] = 2
        b[d < .26] = np.maximum(b, 1)[d < .26]
        b[d < .20] = 2
        b[d < .13] = 3
        fr.append(compose(pixelate(b, 4, 8, .38, keep=1, min_px=2), CV, CA, seed=2, scale=3))
    return np.array(fr)


@sprite("chakra_orb", "気", 96, 32, 30, True, ramp="chakra", use="渦玉。幾筋もの流れが球の中で絡んで回る")
def chakra_orb():
    X, Y = grid(96, 4)
    rad = np.hypot(X, Y) / .76
    z = np.sqrt(np.clip(1 - rad ** 2, 0, 1))
    P = np.stack([X / .76, Y / .76, z], -1)
    from nkfx.poly import rot
    fr = []
    for i in range(32):
        t = i / 32
        b = np.full(X.shape, 0, np.int16)
        v = np.zeros(X.shape)
        for k, (ax, ay, n, sp) in enumerate(((20, 10, 3, 1), (-55, 40, 3, 1), (70, -30, 2, 2), (10, 80, 2, 1), (-20, -60, 3, 1))):
            Q = P @ rot(ax, ay, 0)
            lon, lat = np.arctan2(Q[..., 1], Q[..., 0]), np.arcsin(np.clip(Q[..., 2], -1, 1))
            w = .5 * noise.fbm(Q[..., 0] * 1.6 + 5, Q[..., 1] * 1.6, Q[..., 2] * 1.6 + k * 7, octaves=2, seed=k)
            s = np.sin(lon * n + lat * 5.0 + w * 2 + TAU * t * sp + k * 2)
            v = np.maximum(v, (.5 + .5 * s) ** 1.5 * np.clip(1.15 - np.abs(lat) / 1.35, 0, 1) ** .7)
        th = np.arctan2(Y, X)
        v = v + .42 * np.exp(-(rad / .34) ** 2)
        b[v > .50] = 1
        b[v > .76] = 2
        b[v > .90] = 3
        b[(rad > .93) & (b < 2)] = 2
        c = rad + .05 * np.sin(th * 3 - TAU * t * 2)
        b[(c < .30) & (b < 2)] = 2
        b[c < .20] = 3
        b[rad > 1] = -1
        fr.append(compose(pixelate(b, 4, 4, .5, keep=2, min_px=5), CV, CA, (.62, .75, .92, 1), seed=2, z=t * 3, pz=3, scale=6))
    return np.array(fr)


@sprite("chakra_gather", "気", 128, 24, 24, True, ramp="chakra", use="四方から中心へ吸い寄せられる気の筋")
def chakra_gather():
    X, Y = grid(128, 4)
    rng = R(9)
    n = 22
    J = [(k / n * TAU + rng.uniform(-.12, .12), rng.permutation(n)[0] / n, rng.uniform(.6, 1.2), rng.uniform(.5, 1.0)) for k in range(n)]
    fr = []
    for i in range(24):
        t = i / 24
        L = stroke.Lines(128, 4)
        for a, ph, w, tw in J:
            u = (t + ph) % 1
            q0 = .88 * (1 - in_pow(u, 1.5)) + .10
            q1 = min(.92, q0 + .46 * np.sin(np.pi * u) ** .7 + .03)
            s = np.linspace(0, 1, 20)
            q = lerp(q1, q0, s)
            an = a + tw * (.9 - q)
            L.add(np.stack([np.cos(an) * q, np.sin(an) * q], -1), .040 * w * np.sin(np.pi * min(1, u * .95 + .05)) ** .6 * s ** .8 + 1e-3, pad=.02)
        b = np.full(X.shape, -1, np.int16)
        on = L.d < 1
        b[on] = 1
        b[on & (L.u < .4)] = 0
        b[on & (L.u > .65)] = 2
        b[on & (L.u > .82) & (L.d < .7)] = 3
        fr.append(compose(pixelate(b, 4, 4, .34, keep=1, min_px=2), CV, CA, seed=2, z=t * 3, pz=3, scale=8))
    return np.array(fr)
