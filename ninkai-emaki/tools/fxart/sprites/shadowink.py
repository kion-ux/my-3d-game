"""影と墨。影はやわらかく伸びる黒、墨は筆と飛沫の実物らしさを大事にする"""
import numpy as np
from scipy import ndimage as ndi

from nkfx import flame, fluid, noise, stroke
from nkfx.core import (bands, compose, erosion, grid, in_pow, lerp, out_pow, pixelate, rank01, sat, shrink, smax, smooth, sprite)

TAU = 2 * np.pi
R = np.random.default_rng
LV = (0.04, 0.22, 0.48, 0.74, 1.0)
AD = (0, 0, .15, .35, .55)


@sprite("shadow_flame", "影", 64, 32, 20, True, ramp="blackfire", use="消えない黒炎。中身は黒く、縁だけ妖しく光る")
def shadow_flame():
    X, Y = grid(64)
    fr = []
    for i in range(32):
        t = i / 32
        f = flame.body(X, Y, t, r=0.42, L=1.28, sway=.13)
        f = smax(f, flame.licks(X, Y, t, 17, n=9, width=0.40, size=(.12, .22), long=(.5, .85), rise=1.2), .045)
        n = noise.fbm(X * 3, Y * 2 + t * 4, t * 2, (0, 4, 2), 2, seed=3)
        inner = noise.ridged(X * 2.2, Y * 1.5 + t * 4, t * 2, (0, 4, 2), 2, seed=8)
        b = np.zeros(X.shape, np.int16)
        b[f < .115 + .03 * n] = 1
        b[f < .075 + .03 * n] = 2
        b[f < .040] = 3
        b[(f < .055) & (n > .22)] = 4
        b[(f > .12) & (inner > .90)] = 2
        b[f <= 0] = -1
        fr.append(compose(pixelate(b, 5, 4, .5, min_px=4), LV, (0, 0, .2, .5, .7), seed=1, z=t * 4, pz=4, scale=4))
    return np.array(fr)


@sprite("shadow_tendril", "影", 128, 24, 24, ramp="shadow", use="足元から伸びて掴む影の手足。下端中央から生える")
def shadow_tendril():
    X, Y = grid(128, 3)
    rng = R(9)
    A = []
    for k in range(7):
        x0 = (k - 3) * .085
        s = np.linspace(0, 1, 60)
        dirx = (k - 3) / 3 * .75 + rng.uniform(-.1, .1)
        A.append((x0, dirx, rng.uniform(1.05, 1.55), rng.uniform(.050, .085), rng.uniform(0, TAU), rng.uniform(0, .16), np.sign(dirx) or 1))
    fr = []
    for i in range(24):
        t = i / 23
        L = stroke.Lines(128, 3)
        for x0, dx, ln, w, ph, dl, sd in A:
            u = sat((t - dl) / .42)
            g = 1 - (1 - u) ** 3
            back = smooth(.68, 1.0, t - dl * .4)
            g = max(.05, g * (1 - .75 * back))
            n = 60
            s = np.linspace(0, 1, n) * g
            x = x0 + dx * s ** 1.3 + .10 * np.sin(s * 6 + ph - t * 7) * s
            y = .94 - ln * s * (1 - .16 * s * abs(dx))
            c = np.maximum(s - .74, 0)                          # 先端が鉤に曲がる
            x = x + sd * c * 1.3
            y = y + c * c * 7
            L.add(np.stack([np.clip(x, -.92, .92), np.clip(y, -.92, 1)], -1), np.maximum(w * (1 - (s / g) ** 1.4 * .96) * (1 - .6 * back), .003), pad=.05)
        pud = 1 - np.hypot(X / (.44 * out_pow(t * 3, 2) * (1 - .8 * smooth(.8, 1, t)) + 1e-3), (Y - .93) / .10)
        b = np.full(X.shape, -1, np.int16)
        on = L.d < 1
        b[on] = 0
        b[on & (L.s < -.15)] = 1
        b[on & (L.s < -.62)] = 3
        b[(L.d >= 1) & (L.d * L.w < L.w + .016) & (L.w > .010)] = 2
        b[pud > 0] = np.where(pud > .25, 0, 1)[pud > 0]
        f = compose(pixelate(b, 5, 3, .42, keep=1, min_px=6), LV, AD, seed=1, z=t, scale=8)
        f[-1] = 0
        fr.append(f)
    return np.array(fr)


@sprite("shadow_wisp", "影", 64, 24, 20, ramp="shadow", use="影のほつれ。身を溶かす・分身が消える時")
def shadow_wisp():
    X, Y = grid(64, 4)
    rng = R(4)
    J = [(rng.uniform(-.34, .34), rng.uniform(-.1, .42), rng.uniform(.12, .22), rng.uniform(.5, .9), rng.uniform(0, TAU), rng.uniform(0, .25)) for _ in range(11)]
    fr = []
    for i in range(24):
        t = i / 23
        f = np.full(X.shape, -1.0)
        for x, y, r, ln, ph, dl in J:
            u = sat((t - dl) / (1 - dl))
            g = (1 - u ** 2.2) * min(1, .55 + 2 * t)
            if g < .06:
                continue
            f = smax(f, flame.tongue(X, Y, x * (1 + .5 * t) + .12 * np.sin(u * 5 + ph) * u, y - .85 * u ** 1.3 + .22, r * g, ln * (.5 + .5 * g),
                                     .22 * np.sin(ph + u * 5), .8, .14 * np.cos(ph + u * 4)), .05)
        n = noise.fbm(X * 3.2, Y * 3.2 + 2.2 * t, t * 2, octaves=2, seed=6)
        f = f - .10 * smooth(.25, 1, t) * (n + .5)
        b = np.zeros(X.shape, np.int16)
        b[f < .075] = 1
        b[f < .045] = 2
        b[(f < .024)] = 3
        b[f <= 0] = -1
        fr.append(compose(pixelate(b, 5, 4, .45, min_px=4), LV, AD, seed=5, z=t, scale=5))
    return np.array(fr)


@sprite("ink_cloud", "墨", 128, 40, 20, ramp="ink", use="水に落とした墨がほどける雲。墨絵・封術・影の下地に")
def ink_cloud():
    """流体計算の見せ場。渦の筋を残したまま4段に塗り分ける"""
    n = 224
    F = fluid.Fluid(n, 2, vort=.12, buoy=-.012, visc_drag=.006)
    k = n / 2
    x, y = F.xx / k - 1, F.yy / k - 1
    F.q["T"] = sat((.30 + .10 * noise.fbm(x * 3, y * 3, 1, octaves=2, seed=3) - np.hypot(x * .9, y + .34)) / .10).astype(np.float32)
    a = noise.fbm(x * 1.7, y * 1.7, 2.0, octaves=2, seed=12)
    F.u, F.v = (np.gradient(a, axis=0) * 34).astype(np.float32), (-np.gradient(a, axis=1) * 34 + .10).astype(np.float32)
    from nkfx.core import sample
    X, Y = grid(128, 3)
    fr = []
    for i in range(40):
        t = i / 39
        T = sample(ndi.gaussian_filter(F.q["T"], .8), X * .92, Y * .92)
        lo = .085 + .30 * smooth(.45, 1.0, t)
        b = np.digitize(T, (lo, lo + .09, lo + .22, lo + .38)).astype(np.int16)
        b = np.array([-1, 3, 2, 1, 0], np.int16)[b]
        b[np.maximum(np.abs(X), np.abs(Y)) > .95] = -1
        fr.append(compose(pixelate(b, 4, 3, .45, min_px=6), INK, 0, (1, .92, .74, .48), seed=5, z=t, scale=7, edge=.8))
        for _ in range(3):
            F.step(1.0, cool={"T": (.9985, .0001)})
    return np.array(fr)


@sprite("shadow_claw", "影", 128, 16, 30, ramp="shadow", use="影の爪の一振り。四本の爪跡が左上から右下へ走る")
def shadow_claw():
    fr = []
    for i in range(16):
        t = i / 15
        L = stroke.Lines(128, 4)
        for k in range(4):
            o = (k - 1.5) * .26
            p = stroke.bezier([(-.62 + o * .72, -.70 - o * .55), (.22 + o, -.42 - o * .3), (.52 + o * .55, .74 - abs(k - 1.4) * .10)], 60)
            u = np.linspace(0, 1, 60)
            head = sat((t * 3.2 - k * .10) + .22)
            tail = sat((t - .34 - k * .03) / .66) ** 1.3
            m = (u <= head) & (u >= tail)
            if m.sum() < 3:
                continue
            uu = (u[m] - u[m][0]) / max(1e-6, u[m][-1] - u[m][0])
            w = (.072 if k in (1, 2) else .052) * np.sin(np.pi * np.clip(uu * .82 + .12, 0, 1)) ** 1.2 * (1 - .55 * t)
            L.add(p[m], w, u=u[m], pad=.05)
        b = np.full(L.d.shape, -1, np.int16)
        on = L.d < 1
        b[on] = 0
        b[on & (L.s > -.05)] = 1
        b[on & (L.s > .40)] = 3
        b[on & (L.s > .72)] = 4
        b[(L.d >= 1) & (L.d < 1.45) & (L.w > .012)] = 2
        fr.append(compose(pixelate(b, 5, 4, .40, keep=1, min_px=4), LV, AD, seed=2, z=t, scale=8))
    return np.array(fr)


@sprite("shadow_pool", "影", 128, 32, 14, True, ramp="shadow", use="地面に広がる影だまり（真上から）。影渡り・影喰いの口")
def shadow_pool():
    X, Y = grid(128, 3)
    rad, th = np.hypot(X, Y), np.arctan2(Y, X)
    fr = []
    for i in range(32):
        t = i / 32
        arm = noise.ridged(np.cos(th) * 1.9 + 3, np.sin(th) * 1.9 + 3, t * 2, (0, 0, 2), 2, seed=4)
        e = .54 + .34 * sat(arm - .35) ** 1.3 + .04 * np.sin(th * 3 + TAU * t) - rad
        n = noise.fbm(X * 2.6, Y * 2.6, t * 2 + rad * 2, (0, 0, 2), 3, seed=9)
        b = np.zeros(X.shape, np.int16)
        b[(e < .09 + .06 * n)] = 1
        b[(np.abs(n) < .035) & (e > .10)] = 1
        b[e < .045] = 2
        b[e < .022] = 3
        b[e < 0] = -1
        fr.append(compose(pixelate(b, 5, 3, min_px=8), LV, AD, seed=3, z=t * 3, pz=3, scale=7))
    return np.array(fr)


# ---------------------------------------------------------------- 墨
INK = (0.05, 0.36, 0.62, 0.86)
IA = (1, .94, .80, .55)


def ink_tone(d, tex, wetness=.5):
    """d=縁からの深さ。縁に溜まる濃い墨、内側のにじみ、掠れ"""
    b = np.zeros(d.shape, np.int16)
    b[(d > .035) & (tex > .62 - .2 * wetness)] = 1
    b[(d > .035) & (tex > .82 - .2 * wetness)] = 2
    b[d <= 0] = -1
    return b


def splat_field(X, Y, rng, core, nray, reach, t=1.0, lump=.12, dirs=None, thin=1.0):
    """飛沫の形: いびつな本体＋細い首でつながる滴＋離れた滴。t で外へ走る"""
    th, rad = np.arctan2(Y, X), np.hypot(X, Y)
    sd = int(rng.integers(1 << 20))
    f = core * (1 + lump * 1.6 * noise.fbm(np.cos(th) * 1.8, np.sin(th) * 1.8, .5, octaves=3, seed=sd)) * out_pow(t * 1.6 + .25, 2) - rad
    for k in range(nray):
        a = rng.uniform(0, TAU) if dirs is None else rng.normal(*dirs)
        ln = reach * rng.uniform(.45, 1.0) * out_pow(t * 1.25 + .1, 2.6)
        r = rng.uniform(.020, .058) * thin
        c, s = np.cos(a), np.sin(a)
        p, q = X * c + Y * s, -X * s + Y * c
        q = q - .06 * rng.uniform(-1, 1) * p * p
        neck = rng.random() < .6
        if neck:
            w = np.where((p > 0) & (p < ln), r * (.22 + 1.6 * np.clip(1 - p / (core * 2.1), 0, 1) ** 2), -1)
            f = smax(f, w - np.abs(q), .025)
        f = smax(f, r - np.hypot((p - ln) * .72, q), .018)
        if rng.random() < .55:
            l2 = ln + r * 3.2
            f = np.maximum(f, r * .48 - np.hypot(p - l2, q))
    return f


def _splash(seed, core, nray, reach, dirs=None, thin=1.0, mode_frames=12):
    X, Y = grid(96, 5)
    tex = noise.fbm(X * 4, Y * 4, .3, octaves=3, seed=seed + 40) * .5 + .5
    fr = []
    for i in range(mode_frames):
        t = i / (mode_frames - 1)
        f = splat_field(X, Y, R(seed), core, nray, reach, min(1, t * 1.7 + .05), dirs=dirs, thin=thin)
        b = ink_tone(f, tex, .3 + .5 * t)
        p = pixelate(b, 4, 5, .45, keep=1, min_px=2)
        fr.append(compose(p, INK, 0, IA, seed=seed, scale=5, edge=.7))
    return np.array(fr)


for _i, (_a, _u) in enumerate((((3, .30, 15, .80), "丸く弾ける墨"), ((14, .20, 22, .86, None, .8), "細かく散る墨"), ((25, .26, 13, .84, (0.0, .45), 1.1), "右へ飛ぶ墨"),
                               ((36, .36, 9, .76, None, 1.4), "重く落ちた墨"), ((47, .14, 18, .84, (-1.57, .55), .9), "上へ跳ねる墨"))):
    def _f(a=_a):
        return _splash(*a)
    sprite(f"ink_splash_{_i + 1}", "墨", 96, 12, 30, ramp="ink", use=_u + "（最後のコマで止めて染みにできる）")(_f)


@sprite("ink_hit", "墨", 96, 16, 30, ramp="ink", use="斬撃の手応え。血の代わりに一筋の墨が抜ける（左→右）")
def ink_hit():
    X, Y = grid(96, 5)
    tex = noise.fbm(X * 4, Y * 4, .3, octaves=3, seed=9) * .5 + .5
    fr = []
    for i in range(16):
        t = i / 15
        rng = R(8)
        f = np.full(X.shape, -1.0)
        for k in range(26):
            a = rng.normal(-.06, .24)
            v = rng.uniform(.35, 1.0)
            g = out_pow(t * 1.2 + .10, 3)
            x, y = -.70 + 1.38 * v * g * np.cos(a), .10 + 1.45 * v * g * np.sin(a) + .42 * t * t * v
            r = rng.uniform(.022, .070) * (1.15 - .4 * v) * (1 - sat((t - .5 - .2 * rng.random()) / .4) ** 1.3)
            if r < .012:
                continue
            ln = .62 * (1 - t) ** 1.2 * v + .04
            dx, dy = np.cos(a), np.sin(a) + .5 * t * t
            p, q = (X - x) * dx + (Y - y) * dy, -(X - x) * dy + (Y - y) * dx
            f = smax(f, np.where(p < 0, np.where(p > -ln, r * np.clip(1 + p / ln, 0, 1) - np.abs(q), -1), r - np.hypot(p, q)), .02)
        b = ink_tone(f, tex, .3)
        fr.append(compose(pixelate(b, 4, 5, .42, keep=1, min_px=2), INK, 0, IA, seed=3, z=t, scale=5))
    return np.array(fr)


@sprite("ink_drip", "墨", 48, 16, 14, ramp="ink", use="縁から垂れる墨（上端が接点）")
def ink_drip():
    X, Y = grid(48, 6)
    rng = R(5)
    J = [(x, rng.uniform(.6, 1.5), rng.uniform(.05, .10), rng.uniform(0, .2)) for x in (-.55, -.24, .08, .36, .62)]
    fr = []
    for i in range(16):
        t = i / 15
        f = .10 + .05 * np.sin(X * 6 + 1) - np.abs(Y + .84)
        f = np.where(np.abs(X) < .82, f, -1)
        f = np.where(Y < -.93, -1, f)
        for x, ln, w, dl in J:
            u = in_pow(sat((t - dl) / .9), 1.25) * ln
            y1 = -.80 + u
            f = smax(f, np.where((Y > -.9) & (Y < y1), w * (.55 + .3 * np.exp(-(Y + .8) * 5)) - np.abs(X - x), -1), .08)
            f = smax(f, w * 1.15 - np.hypot(X - x, (Y - y1) * .8), .05)
        b = np.zeros(X.shape, np.int16)
        b[(f > .03) & (X * 9 % 1 > .75)] = 1
        b[(f > .02) & (np.abs(X * 1.0 % .3 - .1) < .012)] = 2
        b[(f <= 0) | (Y > .9)] = -1
        fr.append(compose(pixelate(b, 4, 6, .45, min_px=3), INK, 0, IA, seed=1, scale=4))
    return np.array(fr)


def brush(L, seed, dry=.55, along=4.5, across=7.0, bleed=.10, start=.0):
    """筆の一画。毛筋が流れ、進むほど・縁ほど掠れる。返り値 (段, 線に沿った位置)"""
    br = stroke.bristle(L.u, L.s, seed, along, across)
    rag = noise.fbm(L.u * 26, L.s * 1.4, .5, octaves=2, seed=seed + 2) * bleed
    on = L.d < 1 + rag - .06
    ink = 1.16 - dry * (1.35 * smooth(start, 1.0, L.u) + .45 * L.d ** 3)
    lack = br > ink
    b = np.zeros(L.d.shape, np.int16)
    b[br > ink - .24] = 1
    b[br > ink - .11] = 2
    b[br > ink - .035] = 3
    b[~on | lack] = -1
    return b


STROKES = (
    ("横一文字", [(-.86, .06), (-.3, -.06), (.3, -.02), (.86, -.08)], .20, .62, (.06, .22)),
    ("右下がりの払い", [(-.72, -.70), (-.10, -.42), (.42, .20), (.80, .76)], .19, .50, (.05, .55)),
    ("弧", [(-.80, .42), (-.62, -.62), (.40, -.92), (.82, .10)], .16, .58, (.10, .40)),
    ("波", [(-.86, .10), (-.42, -.62), (.30, .72), (.86, -.18)], .17, .60, (.08, .35)),
    ("縦の止め", [(.02, -.86), (-.05, -.2), (.06, .3), (0, .82)], .21, .48, (.05, .10)),
)


def _reveal(L, b, ss, frames, seed, min_px=4, hold=0.0):
    fr = []
    p0 = pixelate(b, 4, ss, .45, keep=1, min_px=min_px)
    m = p0 >= 0
    u = L.u[ss // 2::ss, ss // 2::ss] + .035 * noise.fbm(L.s[ss // 2::ss, ss // 2::ss] * 3, 0 * L.s[ss // 2::ss, ss // 2::ss], .5, octaves=2, seed=seed)
    # B: 書き始めほど大きい。erode を 1→0 に動かすと書き順に現れ、0→1 で逆に消える
    o = rank01(u, m)
    for i in range(frames):
        g = out_pow((i + 1) / frames, 1.7) if frames > 1 else 1
        p = np.where(o <= g, p0, -1)
        fr.append(compose(p, INK, 0, IA, order=np.where(p >= 0, 1.03 - o, 0)))
    return np.array(fr)


for _i, (_n, _p, _w, _d, _t) in enumerate(STROKES):
    def _f(p=_p, w=_w, d=_d, t=_t, sd=_i):
        L = stroke.Lines(128, 4)
        L.add(stroke.bezier(p, 80), w * stroke.taper(80, *t, .16) * (1 + .10 * np.sin(np.linspace(0, 5, 80) + sd)), pad=.05)
        return _reveal(L, brush(L, 11 + sd * 5, d), 4, 16, sd)
    sprite(f"ink_stroke_{_i + 1}", "墨", 128, 16, 30, ramp="ink", use=f"筆の一画（{_n}）。16コマで描かれる")(_f)


@sprite("ink_stroke_6", "墨", 128, 24, 30, ramp="ink", use="筆の円相（一筆の輪）。24コマで描かれる")
def ink_stroke_6():
    L = stroke.Lines(128, 4)
    a = np.linspace(-2.2, -2.2 + TAU * .955, 140)
    q = .66 + .05 * np.sin(a * 1.3) + np.linspace(0, .05, 140)
    L.add(np.stack([np.cos(a) * q, np.sin(a) * q], -1), .155 * stroke.taper(140, .04, .55, .30), pad=.05)
    return _reveal(L, brush(L, 71, .62, along=7, across=8), 4, 24, 3)


@sprite("ink_trail", "墨", 128, 1, 1, ramp="ink", use="筆の掠れの帯（左が濃く右へ掠れる）。軌跡リボンに貼る。左右は端まで続く", bleed=True)
def ink_trail():
    L = stroke.Lines(128, 4)
    L.add([(-1.2, 0), (1.2, 0)], .80, u=[0, 1], pad=.05)
    b = brush(L, 33, .74, along=3.2, across=9, start=.05)
    p = pixelate(b, 4, 4, .45, keep=1, min_px=4)
    o = rank01(-L.u[2::4, 2::4] + .1 * noise.fbm(L.u[2::4, 2::4] * 6, L.s[2::4, 2::4] * 8, .5, octaves=2, seed=4), p >= 0)
    return compose(p, INK, 0, IA, order=o)


@sprite("ink_blot", "墨", 128, 16, 20, ramp="ink", use="紙や地面に滲んで広がる墨だまり（痕）")
def ink_blot():
    X, Y = grid(128, 4)
    rad = np.hypot(X, Y)
    n = noise.fbm(X * 2.4, Y * 2.4, .5, octaves=4, seed=6)
    fine = noise.fbm(X * 11, Y * 11, .5, octaves=2, seed=7)
    tex = noise.fbm(X * 5, Y * 5, .5, octaves=3, seed=8) * .5 + .5
    d0 = splat_field(X, Y, R(77), .34, 10, .78, 1, lump=.16, thin=1.1)
    fr = []
    for i in range(16):
        t = i / 15
        g = out_pow(t * 1.0 + .12, 2.2)
        e = .62 * g + .16 * n * (.4 + g) - rad
        e = np.maximum(e, d0 - (1 - g) * .3)
        ragged = e + .035 * fine * g
        b = np.full(X.shape, -1, np.int16)
        b[ragged > -.055 * g] = 3
        b[ragged > -.018] = 2
        b[e > .035] = 1
        b[(e > .10) | ((e > .035) & (tex < .55))] = 0
        b[(e > .12) & (tex > .74)] = 1
        fr.append(compose(pixelate(b, 4, 4, min_px=6), INK, 0, IA, seed=2, scale=7, edge=.75))
    return np.array(fr)
