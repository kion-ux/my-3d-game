"""生き物と紙: 蝶・折鶴・羽・札・眼。立体を回して描く"""
import numpy as np

from nkfx import noise, poly, stroke
from nkfx.core import compose, grid, in_pow, lerp, out_pow, pixelate, sat, smooth, sprite

TAU = 2 * np.pi
LV = (0.08, 0.32, 0.56, 0.80, 1.0)


def merge(layers):
    """[(段, 奥行き)] を手前優先で重ねる"""
    b = np.full(layers[0][0].shape, -1, np.int16)
    zb = np.full(b.shape, -1e9)
    for s, z in layers:
        m = (s >= 0) & (z > zb)
        b[m] = s[m]
        zb[m] = z[m]
    return b


def wing_fore(u, v):
    """前翅。付け根が左(-1), 先が右上"""
    r, a = np.hypot(u + 1, v + .55), np.arctan2(v + .55, u + 1)
    e = 1.95 * np.clip(np.sin(np.pi * np.clip((a + .20) / 1.55, 0, 1)), 0, 1) ** .55 * (1 + .03 * np.sin(a * 22))
    s = np.where((r < e) & (a > -.20) & (a < 1.35), 2, -1)
    s[(s >= 0) & (np.abs((a * 5.2) % 1 - .5) < .10)] = 1
    s[(s >= 0) & (r > e * .86)] = 0
    s[(s >= 0) & (r > e * .70) & (r < e * .80) & (np.abs((a * 6) % 1 - .5) < .26)] = 4
    s[(s >= 0) & (r < e * .30)] = 3
    return s


def wing_hind(u, v):
    r, a = np.hypot(u + 1, v - .60), np.arctan2(-(v - .60), u + 1)
    e = 1.45 * np.clip(np.sin(np.pi * np.clip((a + .15) / 1.75, 0, 1)), 0, 1) ** .6 * (1 + .05 * np.sin(a * 14)) + .35 * np.exp(-((a - 1.05) / .13) ** 2)
    s = np.where((r < e) & (a > -.15) & (a < 1.6), 2, -1)
    s[(s >= 0) & (r > e * .82)] = 0
    s[(s >= 0) & (np.hypot(r - e * .60, (a - .7) * .9) < .16)] = 4
    s[(s >= 0) & (r < e * .34)] = 3
    return s


@sprite("butterfly", "生き物", 48, 16, 20, True, ramp="eye", use="羽ばたく蝶。胡蝶の夢・惑わし（向きは左上）")
def butterfly():
    fr = []
    ss = 6
    X, Y = grid(48, ss)
    for i in range(16):
        t = i / 16
        fl = np.sin(TAU * t * 2)
        ang = 34 + 46 * fl                                  # 翅の開き
        bob = -.05 * np.sin(TAU * t * 2 + 1)
        B = poly.rot(-52, 0, 0)
        B = poly.rot(0, 0, 24 + 5 * np.sin(TAU * t)) @ poly.rot(0, 24, 0) @ B
        lay = []
        for sd in (-1, 1):
            for shp, w, h, lag in ((wing_hind, .36, .36, .3), (wing_fore, .43, .40, 0)):
                a = 34 + 46 * np.sin(TAU * t * 2 - lag)
                S = np.diag([sd, 1, 1]).astype(float)
                H = B @ S @ poly.rot(0, -a, 0)
                off = H @ np.array([w, .20 if shp is wing_fore else -.24, 0]) + np.array([0, bob, 0])
                s, back, lum, z = poly.sheet(shp, 48, H, ss, w, h, None, 4, .2, off)
                s = np.where((s > 0) & (lum < .42), np.maximum(s - 1, 0), s)
                lay.append((s, z))
        b = merge(lay)
        d0, d1 = B @ np.array([0, .26, 0]), B @ np.array([0, -.30, 0])
        L = stroke.Lines(48, ss)
        L.add([(d0[0], -d0[1] - bob), (d1[0], -d1[1] - bob)], [.055, .030], pad=.02)
        for sd in (-1, 1):
            e = B @ np.array([sd * .20, .56, .10])
            m = B @ np.array([sd * .07, .42, .12])
            L.add([(d0[0], -d0[1] - bob), (m[0], -m[1] - bob), (e[0], -e[1] - bob)], .016, pad=.02)
        b[L.d < 1] = 0
        fr.append(compose(pixelate(b, 5, ss, .38, keep=1, min_px=2), LV, (.05, .15, .25, .4, .5), seed=2, scale=4))
    return np.array(fr)


@sprite("butterfly_burst", "生き物", 128, 32, 24, ramp="eye", use="蝶の群れが渦を巻いて飛び散る。幻術の解け・移り")
def butterfly_burst():
    from nkfx import core
    src = butterfly()
    rng = np.random.default_rng(5)
    J = [(k * 2.39996, rng.uniform(.35, 1), rng.integers(0, 16), rng.uniform(.8, 1.3), rng.uniform(0, .16) * (k > 7), rng.integers(0, 4)) for k in range(18)]
    fr = np.zeros((32, 128, 128, 4), np.float32)
    small = [None] * 16
    for k in range(16):                                    # 半分の大きさの蝶（段を保って間引く）
        small[k] = src[k][::2, ::2]
    for i in range(32):
        t = i / 31
        for a, v, ph, w, dl, rt in J:
            u = sat((t - dl) / (1 - dl))
            if (t < dl) or u >= .97:
                continue
            q = (.16 + .60 * v * out_pow(u, 1.7)) * 64
            an = a + 1.6 * u * w
            cx, cy = 64 + np.cos(an) * q, 64 + np.sin(an) * q - 10 * u * u
            s = small[(ph + i) % 16]
            s = np.rot90(s, rt)
            x, y = int(cx) - 12, int(cy) - 12
            if x < 1 or y < 1 or x > 102 or y > 102:
                continue
            c = s.copy()
            c[c[..., 2] < smooth(.62, .97, u) * 1.02] = 0
            fr[i, y:y + 24, x:x + 24] = core.over(fr[i, y:y + 24, x:x + 24], c)
    return fr


def crane_mesh(flap, k=1.0):
    """折鶴。flap(度)で翼が上がる。k は折り上がりの度合い"""
    c, s = np.cos(np.radians(flap)), np.sin(np.radians(flap))
    V = np.array([
        [0, .10, .30], [0, .10, -.30], [0, -.26, 0], [.13, -.04, 0], [-.13, -.04, 0],          # 0-4 胴
        [.90 * c, .10 + .90 * s, .02], [-.90 * c, .10 + .90 * s, .02],                              # 5,6 翼の先
        [0, .62 * k, .74], [0, .50 * k, .98],                                                     # 7 首の上, 8 くちばし
        [0, .66 * k, -.92],                                                                        # 9 尾
        [.07, -.02, .26], [-.07, -.02, .26], [.06, .0, -.28], [-.06, .0, -.28],
    ], float)
    F = [(0, 3, 2), (0, 2, 4), (1, 2, 3), (1, 4, 2),
         (0, 1, 5), (0, 6, 1), (3, 0, 5), (3, 5, 1), (4, 6, 0), (4, 1, 6),
         (10, 7, 0), (11, 0, 7), (10, 2, 7), (11, 7, 2), (7, 8, 0), (7, 0, 8),
         (12, 1, 9), (13, 9, 1), (12, 9, 2), (13, 2, 9)]
    return V, np.array(F)


def paper(V, F, M, size, ss, seed=1, z=0.0, edges=(.34, .52, .68, .86), zoom=1.0):
    o = poly.draw(V @ M.T * zoom, F, size, ss, persp=.18, two_sided=True)
    b = np.digitize(o["lum"], edges).astype(np.int16)
    k = max(1, ss // 2)
    for ax in (0, 1):
        g = np.roll(o["fid"], k, ax)
        f = np.maximum(o["fid"], 0)
        e = (np.abs(o["N"][f] - o["N"][np.maximum(g, 0)]).sum(-1) > .25) & o["mask"] & (g >= 0)
        b[e] = np.minimum(b[e] + 1, 4)
    b[~o["mask"]] = -1
    return compose(pixelate(b, 5, ss, .42, keep=1, min_px=2), LV, 0, seed=seed, z=z, scale=4)


@sprite("paper_crane", "生き物", 48, 16, 16, True, ramp="paper", use="羽ばたいて飛ぶ折鶴（斜め前から）")
def paper_crane():
    fr = []
    for i in range(16):
        a = TAU * i / 16
        V, F = crane_mesh(18 + 38 * np.sin(a))
        V = V + [0, -.18 - .06 * np.sin(a), 0]
        fr.append(paper(V, F, poly.rot(22, -52, 0), 48, 6, zoom=.92))
    return np.array(fr)


@sprite("paper_fold", "生き物", 64, 24, 20, ramp="paper", use="一枚の紙が折られて鶴になる。折り鶴の術の出だし（最後のコマから paper_crane へ）")
def paper_fold():
    fr = []
    sq = np.array([[-.62, 0, -.62], [.62, 0, -.62], [.62, 0, .62], [-.62, 0, .62]])
    for i in range(24):
        t = i / 23
        turn = poly.rot(26 + 34 * (1 - sat(t * 1.4)), -52 + 150 * (1 - out_pow(t, 2)), 0)
        if t < .18:                                              # 正方形がはためく
            u = t / .18
            n = 6
            g = np.linspace(-.62, .62, n + 1)
            Gx, Gz = np.meshgrid(g, g)
            V = np.stack([Gx.ravel(), (.10 * np.sin(Gx * 5 + u * 6) * (1 - u)).ravel(), Gz.ravel()], -1)
            F = [(j * (n + 1) + k, j * (n + 1) + k + 1, (j + 1) * (n + 1) + k + e) for j in range(n) for k in range(n) for e in (0,)]
            F += [(j * (n + 1) + k + 1, (j + 1) * (n + 1) + k + 1, (j + 1) * (n + 1) + k) for j in range(n) for k in range(n)]
            F = np.array(F)
        elif t < .40:                                            # 対角線で三角に折る
            u = smooth(.18, .40, t)
            a = np.radians(172 * u)
            d = np.array([1, 0, 1]) / np.sqrt(2)                 # 折り線 0-2
            P = sq.copy()
            P[3] = poly.spin(d, np.degrees(a)) @ sq[3]
            V, F = P, np.array([(0, 1, 2), (0, 2, 3)])
        elif t < .60:                                            # 菱形へ畳む
            u = smooth(.40, .60, t)
            V = np.array([[-.62, 0, -.62], [.62, .06, -.62], [.62, 0, .62], [.55, .10, -.55], [0, 0, 0]]) * (1 - .25 * u)
            V = np.vstack([V, [[0, .30 * u, .60 * u], [0, .30 * u, -.60 * u]]])
            F = np.array([(0, 1, 4), (1, 2, 4), (0, 4, 3), (4, 2, 3), (0, 5, 4), (4, 5, 2), (0, 4, 6), (4, 2, 6)])
        else:                                                    # 翼と首が開く
            u = smooth(.60, .95, t)
            V, F = crane_mesh(82 - 64 * u + 10 * np.sin(u * np.pi), .25 + .75 * smooth(.62, .85, t))
            V = V * (.86 + .06 * u) + [0, -.16 * u, 0]
        fr.append(paper(V, F, turn, 64, 5, zoom=.90))
    return np.array(fr)


def feather_shape(u, v):
    c = .10 * np.sin(v * 1.8)
    x = u - c
    w = .74 * np.clip(1 - ((v - .10) / .90) ** 2, 0, 1) ** .55
    wl = w * np.where(x < 0, .62, 1.0)
    s = np.where((np.abs(x) < wl) & (v > -.72), 1, -1)
    barb = ((np.abs(x) * .8 - v) * 6.5) % 1
    s[(s >= 0) & (barb < .26)] = 2
    s[(s >= 0) & (np.abs(x) > wl * .82) & (barb > .70)] = -1               # 羽枝の割れ
    s[(s >= 0) & (v > -.1) & (v < .02 + .3 * np.abs(x)) & (x > w * .5)] = -1
    s[(s >= 0) & (x < -wl * .5)] = 0
    s[(np.abs(x) < .055) & (v > -.98) & (v < .86)] = 3
    return s


@sprite("feather", "生き物", 48, 24, 16, True, ramp="ink", use="鴉の黒い羽根。ゆらゆら落ちる（白い色階段なら鷹・天狗の羽）")
def feather():
    fr = []
    for i in range(24):
        a = TAU * i / 24
        M = poly.rot(0, 0, 58 * np.sin(a)) @ poly.rot(14 + 16 * np.cos(a * 2), 40 * np.cos(a), 0) @ poly.rot(0, 0, 32)
        s, back, lum, _ = poly.sheet(feather_shape, 48, M, 6, .30, .84, lambda x, y: .28 * y * y + .5 * x * x, 10, .2, (.10 * np.sin(a), .05 * np.cos(2 * a), 0))
        b = np.where(s >= 0, np.clip(s + (lum > .82).astype(int), 0, 4), -1).astype(np.int16)
        fr.append(compose(pixelate(b, 5, 6, .36, keep=1, min_px=3), (.05, .28, .52, .80, 1), 0, seed=2, scale=4))
    return np.array(fr)


@sprite("eye_open", "生き物", 128, 32, 24, ramp="eye", use="開く瞳（瞳術の象徴）。閉じた線→見開く→菊の虹彩が咲く。最後のコマで止める")
def eye_open():
    X, Y = grid(128, 4)
    fr = []
    n1 = noise.fbm(X * 7, Y * 2, .5, octaves=3, seed=4)
    for i in range(32):
        t = i / 31
        op = sat((t - .06) / .34)
        op = 1 - (1 - op) ** 3
        op = op + .10 * np.sin(np.pi * sat((t - .22) / .26))
        W = .90
        x = X / W
        # 上まぶたは高い弧、下は浅い弧。目頭(左)が下がり目尻(右)が跳ねる
        sl = -.10 * x
        env = np.clip(1 - np.abs(x + .04) ** 2.3, 0, 1)
        up = sl - .60 * op * env ** .80
        lo = sl + .34 * op * env ** .95
        inn = (Y > up) & (Y < lo) & (np.abs(x) < 1)
        b = np.full(X.shape, -1, np.int16)
        b[inn] = 3
        b[inn & (Y < up + .10 * op)] = 1                            # 上まぶたの影
        cx, cy = -.02, sl[0, 256] * 0 - .06
        g = 1 - (1 - sat((t - .16) / .30)) ** 3
        R0 = .44 * (.55 + .45 * g)
        r, th = np.hypot(X - cx, Y - cy), np.arctan2(Y - cy, X - cx)
        ir = inn & (r < R0)
        b[ir] = 2
        spin = 1.6 * (1 - out_pow(sat((t - .30) / .6), 2.5))
        k = out_pow(sat((t - .34) / .40), 2)
        # 菊花の虹彩: 16弁が二重に開く
        for ring, (n, q, w) in enumerate(((16, .92, .40), (16, .62, .40))):
            a = ((th + spin * (1 - 2 * ring) + ring * np.pi / 16) * n / TAU) % 1 - .5
            pr = r / (R0 * q * (.45 + .55 * k))
            pet = ir & (pr > .34) & (pr < 1 - .55 * np.abs(a) ** 1.6 * 2) & (np.abs(a) < w)
            b[pet] = 3 if ring else 1
            b[pet & (np.abs(a) < .10)] = 4 if ring else 2
        b[ir & (r > R0 * .93)] = 0
        pup = R0 * (.42 - .20 * k)
        b[ir & (r < pup * 1.30)] = 4 if t > .34 else 1
        b[ir & (r < pup)] = 0
        b[inn & (np.hypot(X - cx + .15, Y - cy + .16) < .062 * g)] = 4         # 光
        b[inn & (np.hypot(X - cx - .12, Y - cy - .15) < .030 * g)] = 4
        # 筆で引いたまぶた
        thick = .050 + .045 * env * (.5 + .5 * op) + .02 * n1
        lid = (np.abs(x) < 1.03) & (Y < up + .02) & (Y > up - thick * np.clip(1.25 - np.abs(x) ** 6, 0, 1))
        b[lid] = 0
        ll = (np.abs(x) < .93) & (Y > lo - .010) & (Y < lo + .026 + .015 * n1) & (n1 > -.55)
        b[ll] = 0
        # 目尻の払い
        for q0, q1, w in (((.80, -.10), (.96, -.30 * op - .08), .030), ((.72, -.22 * op - .06), (.88, -.42 * op - .08), .022)):
            px, py = q1[0] - q0[0], q1[1] - q0[1]
            u = np.clip(((X - q0[0]) * px + (Y - q0[1]) * py) / (px * px + py * py), 0, 1)
            d = np.hypot(X - q0[0] - u * px, Y - q0[1] - u * py)
            b[d < w * (1 - .85 * u)] = 0
        b[np.maximum(np.abs(X), np.abs(Y)) > .95] = -1
        f = compose(pixelate(b, 5, 4, .45, keep=1, min_px=4), LV, (0, .1, .25, .15, .55), seed=3, scale=8, edge=.8)
        fr.append(f)
    return np.array(fr)
