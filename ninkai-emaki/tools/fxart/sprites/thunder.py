"""雷: 折れ線の稲妻。白い芯・明るい縁・紫の残光の3段で、1〜2コマごとに形が入れ替わる"""
import numpy as np

from nkfx import noise, stroke
from nkfx.core import compose, grid, lerp, out_pow, pixelate, sat, sprite
from sprites.blast import star

TAU = 2 * np.pi
R = np.random.default_rng
LV = (0.22, 0.46, 0.74, 1.0)
AD = (.45, .60, .80, .90)
AL = (.55, .80, 1, 1)


def bolt(L, ss, core=.42, glow=1.0, seed=0, z=0.0, min_px=2, dim=0.0, scale=7, pz=0, extra=None):
    """Lines → 4段。d は半幅で割った距離なので 1 が芯の縁"""
    d = L.d
    b = np.full(d.shape, -1, np.int16)
    b[d < 2.7 * glow] = 0
    b[d < 1.75 * glow] = 1
    b[d < 1.12] = 2
    b[d < core + .28] = 3
    if extra is not None:
        b = np.maximum(b, extra)
    p = pixelate(b, 4, ss, .34, keep=1, min_px=min_px)
    lv = np.array(LV) * (1 - .45 * dim)
    return compose(p, lv, AD, AL, seed=seed, z=z, pz=pz, scale=scale)


def fork(L, rng, a, b, w, rough=.20, depth=4, kids=3, kid_len=(.25, .5), level=0, taper=True):
    """幹と枝"""
    p = stroke.jag(rng, a, b, rough, depth)
    n = len(p)
    ww = w * (1 - .75 * np.linspace(0, 1, n) ** 1.3) if taper else w * np.minimum(1, .25 + 5 * np.minimum(np.linspace(0, 1, n), np.linspace(1, 0, n)))
    L.add(p, np.maximum(ww, .004), pad=.10)
    if level < 2:
        d = np.asarray(b, float) - np.asarray(a, float)
        ln = np.hypot(*d)
        an = np.arctan2(d[1], d[0])
        for _ in range(kids):
            i = int(rng.uniform(.12, .85) * n)
            t = an + rng.choice([-1, 1]) * rng.uniform(.45, 1.05)
            q = ln * rng.uniform(*kid_len) * (1 - .4 * i / n)
            e = p[i] + q * np.array([np.cos(t), np.sin(t)])
            e = np.clip(e, -.88, .88)
            fork(L, rng, p[i], e, w * .55, rough * 1.05, max(2, depth - 1), max(1, kids - 2), kid_len, level + 1)
    return p


def _arc(seed, a, b, rough, kids):
    """放電1本: 2コマで現れ、形を変えながら細って途切れる（10コマ）"""
    fr = []
    for i in range(10):
        rng = R(seed + (0, 0, 1, 1, 2, 2, 3, 3, 3, 3)[i])
        w = (.030, .046, .036, .030, .034, .024, .022, .015, .010, .007)[i]
        L = stroke.Lines(128, 4)
        e = np.asarray(b, float)
        if i == 0:
            e = lerp(np.asarray(a, float), e, .62)
        p = fork(L, rng, a, e, w, rough, 4, kids if i < 6 else 1, taper=False)
        if i >= 7:        # 途切れ
            x = L.u * 9
            L.d[(np.sin(x * TAU / 2 + seed) > 1.2 - .5 * (i - 6)) & (L.w > 0)] = 99
        fr.append(bolt(L, 4, seed=seed, z=i * .1, dim=max(0, i - 5) / 5, glow=1 if i < 7 else .8, min_px=3))
    return np.array(fr)


for _i, (_s, _r, _k) in enumerate(((11, .11, 4), (24, .16, 3), (37, .08, 5), (52, .20, 3))):
    def _f(s=_s, r=_r, k=_k):
        return _arc(s * 7, (-.90, 0), (.90, 0), r, k)
    sprite(f"bolt_arc_{_i + 1}", "雷", 128, 10, 30, ramp="lightning", use="横一文字の放電。両端が左右の中央。2点間に張って使う")(_f)


@sprite("bolt_branch", "雷", 128, 12, 30, ramp="lightning", use="落雷・枝分かれ。上端中央から下端中央へ")
def bolt_branch():
    fr = []
    for i in range(12):
        rng = R(91 + (0, 0, 0, 1, 1, 1, 2, 2, 2, 2, 2, 2)[i])
        w = (.026, .040, .060, .050, .040, .042, .030, .024, .018, .012, .008, .005)[i]
        L = stroke.Lines(128, 4)
        end = (0, (-.15, .45, .86)[i] if i < 3 else .86)
        fork(L, rng, (0, -.92), end, w, .13, 5, 6 if i < 8 else 3, (.30, .55), taper=False)
        ex = None
        if 2 <= i < 7:
            X, Y = grid(128, 4)
            r = np.hypot(X, (Y - .84) * 2.6)
            ex = np.where(r < .12, 3, np.where(r < .24, 1, -1)).astype(np.int16)
        if i >= 9:
            L.d[np.sin(L.u * 34 + 1) > 1.1 - .45 * (i - 8)] = 99
        fr.append(bolt(L, 4, seed=3, z=i * .1, dim=max(0, i - 6) / 6, extra=ex, min_px=3))
    return np.array(fr)


@sprite("bolt_spark", "雷", 96, 12, 30, ramp="lightning", use="着雷・感電の弾け。短い稲妻が四方へ")
def bolt_spark():
    X, Y = grid(96, 5)
    fr = []
    for i in range(12):
        t = i / 11
        rng = R(5 + i // 2)
        base = R(77)
        L = stroke.Lines(96, 5)
        g = out_pow(t * 1.3 + .12, 2.6)
        for k in range(10):
            a = k / 10 * TAU + base.uniform(-.25, .25)
            q = .84 * g * base.uniform(.55, 1)
            q0 = q * sat(t * 1.15 - .10) ** 1.1 * .95
            if q - q0 < .035:
                continue
            c, s = np.cos(a), np.sin(a)
            fork(L, rng, (c * q0, s * q0), (c * q, s * q), .040 * (1 - t) + .008, .20, 3, 2 if i < 7 else 0, (.35, .6))
        r = np.hypot(X, Y)
        c = .62 * (1 - t * 2.4)
        ex = None
        if c > 0:
            a, bb = (star(X, Y, c * m, 11, 4 + i // 2, .42) for m in (1.0, 1.35))
            ex = np.where(a, 3, np.where(bb, 1, -1)).astype(np.int16)
        fr.append(bolt(L, 5, seed=2, z=t, dim=t * .7, extra=ex))
    return np.array(fr)


@sprite("bolt_orb", "雷", 96, 16, 24, True, ramp="lightning", use="掌の雷玉。芯のまわりで放電がはぜる")
def bolt_orb():
    X, Y = grid(96, 4)
    r = np.hypot(X, Y)
    fr = []
    for i in range(16):
        t = i / 16
        L = stroke.Lines(96, 4)
        for k in range(9):
            rng = R(100 + k * 31 + ((i + k) // 2 % 8))       # 2コマごとに別の形
            a = rng.uniform(0, TAU)
            if k < 6:
                b = a + rng.uniform(.7, 1.9) * rng.choice([-1, 1])
                n = 9
                q = .40 + .16 * np.sin(np.linspace(0, np.pi, n)) + rng.uniform(-.055, .055, n)
                an = np.linspace(a, b, n)
                p = np.stack([np.cos(an) * q, np.sin(an) * q], -1)
                L.add(p, .020, pad=.09)
            else:
                e = rng.uniform(.70, .86)
                fork(L, rng, (np.cos(a) * .36, np.sin(a) * .36), (np.cos(a) * e, np.sin(a) * e), .024, .24, 4, 1, (.3, .5))
        n = noise.fbm(X * 4, Y * 4, t * 4, (0, 0, 4), 2, seed=3) * .06
        c = .36 + .025 * np.sin(TAU * t * 4) + n
        ex = np.where(r < c * .72, 3, np.where(r < c, 2, np.where(r < c * 1.22, 1, np.where(r < c * 1.45, 0, -1)))).astype(np.int16)
        fr.append(bolt(L, 4, seed=5, z=t * 4, pz=4, extra=ex, glow=.8))
    return np.array(fr)


@sprite("bolt_crawl", "雷", 128, 16, 24, True, ramp="lightning", use="地面・水面を這う電気（真上から）。帯電の床")
def bolt_crawl():
    fr = []
    for i in range(16):
        L = stroke.Lines(128, 4)
        for k in range(8):
            m = (i + k * 2) % 16 // 3                   # 線ごとにずらして貼り替える
            rng = R(300 + k * 17 + m * 5)
            life = ((i + k * 2) % 16 % 3)
            a = rng.uniform(0, TAU)
            q = rng.uniform(.05, .45)
            s = np.array([np.cos(a) * q, np.sin(a) * q])
            b = a + rng.uniform(-1.2, 1.2)
            e = s + rng.uniform(.45, .75) * np.array([np.cos(b), np.sin(b)])
            h = np.hypot(*e)
            if h > .80:
                e *= .80 / h
            fork(L, rng, s, e, (.020, .026, .012)[life], .20, 5, 2, (.3, .6), taper=True)
        fr.append(bolt(L, 4, seed=7, z=i / 16 * 4, pz=4, glow=.85, min_px=3))
    return np.array(fr)


@sprite("bolt_ring", "雷", 128, 16, 30, ramp="lightning", use="放電の輪。広がりながらちぎれる")
def bolt_ring():
    fr = []
    for i in range(16):
        t = i / 15
        L = stroke.Lines(128, 4)
        q = .12 + .62 * out_pow(t, 2.4)
        for j, (w, off, sd) in enumerate(((.030, 0, 1), (.014, .06, 2))):
            rng = R(40 + i // 2 * 3 + sd)
            n = 60
            an = np.linspace(0, TAU, n + 1)
            rr = q + off * np.sin(an * 3 + i) * .8 + rng.uniform(-1, 1, n + 1) * (.035 + .02 * t)
            rr[-1] = rr[0]
            p = np.stack([np.cos(an) * rr, np.sin(an) * rr], -1)
            cut = noise.fbm(np.cos(an) * 2.3, np.sin(an) * 2.3, i // 2 * .6 + sd, octaves=2, seed=9)
            ww = w * (1 - .6 * t) * np.clip(1.2 - 2.0 * sat(t - .25) * (1 + 1.8 * cut), 0, 1)
            on = ww > .003
            for s in np.split(np.arange(n + 1), np.where(np.diff(on.astype(int)) != 0)[0] + 1):
                if len(s) > 1 and on[s[0]]:
                    L.add(p[s], ww[s], pad=.10)
        rng = R(60 + i // 2)
        for k in range(9 if i < 11 else 3):
            a = rng.uniform(0, TAU)
            c, s = np.cos(a), np.sin(a)
            fork(L, rng, (c * q, s * q), (c * min(.88, q + .2), s * min(.88, q + .2)), .018 * (1 - t) + .003, .25, 3, 0)
        fr.append(bolt(L, 4, seed=8, z=t, dim=t * .7, min_px=3))
    return np.array(fr)


@sprite("bolt_stream", "雷", 128, 16, 30, True, ramp="lightning", use="流れ続ける太い雷の帯。左右がつながる", bleed=True)
def bolt_stream():
    fr = []
    for i in range(16):
        L = stroke.Lines(128, 4)
        for k in range(4):
            rng = R(500 + k * 13 + (i + k) // 2 % 8)
            n = 7 if k == 0 else 9
            y = rng.uniform(-1, 1, n + 1) * (.12 if k == 0 else .34)
            y[-1] = y[0]
            x = np.linspace(-1, 1, n + 1) + np.r_[0, rng.uniform(-.09, .09, n - 1), 0]
            xx = np.r_[x[:-1] - 2, x[:-1], x + 2]
            yy = np.r_[y[:-1], y[:-1], y]
            p = np.stack([xx, yy], -1)
            L.add(p, (.055, .020, .016, .013)[k], pad=.18 if k == 0 else .08)
        fr.append(bolt(L, 4, seed=8, z=i / 16 * 4, pz=4, min_px=3, core=.45))
    return np.array(fr)
