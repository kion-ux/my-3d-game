"""忍の手甲と肌のテクスチャ描画。座標は px 単位で受け取り、階調は少数の色へ丸めて「画素絵」に見せる。"""
import numpy as np


def hexrgb(s):
    return np.array([int(s[i:i + 2], 16) / 255 for i in (0, 2, 4)])


def ramp(*cols):
    return np.array([hexrgb(c) for c in cols])


# 影は青紫へ、明部は黄へ寄せた階調
SKIN = np.array([[.40, .25, .29], [.55, .37, .38], [.69, .51, .49], [.80, .64, .59], [.89, .76, .70], [.95, .86, .79], [1, .95, .89]])
NAIL = np.array([[.60, .42, .43], [.80, .63, .60], [.93, .79, .75], [.99, .88, .84], [1, .96, .93], [1, 1, .98]])
NAVY = ramp('0D0F1C', '161A2E', '202743', '2D375A', '3D4A73', '53648F', '7285AC')
STEEL = ramp('191C27', '2A2F3C', '434A59', '626B7B', '858F9D', 'AAB3BD', 'CDD4D8', 'F0F3EE')
LEATHER = ramp('1E1118', '34201C', '4F3022', '6E4527', '8E5E36', 'AD7C4B', 'CDA070')
WRAP = ramp('5B5057', '7F7268', 'A3957F', 'C1B499', 'D8CEB4', 'E9E2CB', 'F8F4E6')
CORD = ramp('2B0B14', '55131B', '821F22', 'AE3529', 'D05A3E')
BRASS = ramp('3A2314', '6B4720', '9A6E2E', 'C79A45', 'E6C36E', 'FBE9AE')
CLOTH = np.array([[.34, .32, .42], [.48, .46, .56], [.62, .60, .68], [.76, .74, .79], [.88, .87, .88], [1, 1, .97]])


def grid(r, w_px, h_px):
    """rect の画素中心を px 座標にした (U, V)。U=横, V=下向き"""
    _, _, w, h = r
    u = (np.arange(w) + .5) / w * w_px
    v = (np.arange(h) + .5) / h * h_px
    return np.meshgrid(u, v)


def shade(level, cols):
    """level 0..1 → 階調の色"""
    n = len(cols)
    i = np.clip(np.round(level * (n - 1)), 0, n - 1).astype(int)
    return cols[i]


def bump(d, w):
    """|d|<w で 1 に盛り上がる滑らかな山"""
    return np.clip(1 - np.abs(d) / w, 0, 1)


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def fnoise(u, v, seed, fu, fv):
    """滑らかな低周波のむら（値 -1..1）"""
    r = np.random.default_rng(seed)
    out = np.zeros_like(u)
    for k in range(4):
        a, b, p = r.uniform(.5, 1.6), r.uniform(.5, 1.6), r.uniform(0, 6.28)
        out += np.sin(u * fu * a * (k % 2 * 2 - 1) + v * fv * b + p)
    return out / 4


def skin_finger(r, L, joints, circ, thumb=False):
    """指の肌。横=周(0.5=甲側), 縦=付け根→先。joints=関節の位置px"""
    a, s = grid(r, 1.0, L)
    d = np.abs(a - .5) * 2            # 0=甲 1=掌
    lv = .80 - .16 * np.exp(-((d - .5) / .2) ** 2)          # 指の側面は隣の影
    lv += .07 * (d < .25)
    red = np.zeros_like(lv)
    for i, j in enumerate(joints):
        k = s - j
        # 甲側: 関節の皺を2〜3本、上下に明るい膨らみ
        dors = smooth(.52, .30, d)
        lv += dors * (.10 * np.exp(-((k + .16) / .10) ** 2) + .08 * np.exp(-((k - .17) / .09) ** 2))
        for off, amp in ((-.05, .24), (.05, .20)) if i == 0 else ((0.0, .20),):
            lv -= amp * dors * (np.abs(k - off - .05 * d) < .032)
        red += .5 * dors * np.exp(-(k / .24) ** 2)
        # 掌側: 折れ目が1本ぐるり
        lv -= .20 * smooth(.62, .80, d) * (np.abs(k) < .035)
    red += .55 * smooth(L - .75, L - .1, s)
    lv += .05 * fnoise(a * 6.283, s, 3, 1, 3.1)
    c = shade(lv, SKIN)
    red = np.round(np.clip(red, 0, 1) * 3)[..., None] / 3
    return c * (1 - red * np.array([.0, .11, .10]))


def nail(r):
    u, v = grid(r, 1, 1)                   # v: 付け根→先
    lv = .60 + .22 * bump(u - .34, .15) + .10 * v
    lv = np.where((v < .34) & (((u - .5) / .34) ** 2 + ((v - .04) / .28) ** 2 < 1), .82, lv)   # 半月
    lv = np.where(v > .86, 1.0, lv)        # 白い先
    lv = np.where((np.abs(u - .5) > .42) | (v < .08), .16, lv)        # 甘皮と脇の影
    return shade(lv, NAIL)


def twill(u, v, d):
    """綾織り。d=テクセル密度"""
    return (((np.floor(u * d) + np.floor(v * d)) % 4) < 2) * 1.0


def glove(r, w, h, d, seed=1, base=.42):
    u, v = grid(r, w, h)
    return u, v, base + .045 * (twill(u, v, d) - .5) + .05 * fnoise(u, v, seed, 2.1, 1.3)


def stitch(dist, along, d, on=.17, off=.11):
    """dist=縫い線からの距離, along=線に沿う座標。戻り値: (糸の画素, 溝の画素)"""
    thread = (np.abs(dist) < .55 / d) & ((along % (on + off)) < on)
    groove = np.abs(dist) < 1.6 / d
    return thread, groove & ~thread


def glove_palm(r, w, h, d):
    """掌〜甲の布。横=周(0.5=甲側)、縦=手首→指の付け根"""
    u, v, lv = glove(r, w, h, d, 5, .43)
    a = u / w
    dd = np.abs(a - .5) * 2
    # 手首の皺・指の付け根の皺
    for y0, amp in ((.18, .10), (.42, .07), (2.28, .08)):
        lv -= amp * bump(v - y0 - .05 * np.sin(a * 14), .06)
        lv += amp * .7 * bump(v - y0 - .10 - .05 * np.sin(a * 14), .06)
    lv -= .07 * bump(dd - .5, .18)
    c = shade(lv, NAVY)
    # 掌の革当て
    pad = (dd > .60) & (v > .62) & (v < 2.34)
    edge = pad & ~((dd > .60 + 1.3 / (d * w / 2)) & (v > .62 + 1.3 / d) & (v < 2.34 - 1.3 / d))
    pl = .40 + .08 * fnoise(u, v, 9, 1.7, 1.9)
    for y0, k, amp in ((1.25, .35, .22), (1.78, -.25, .20)):       # 掌の皺
        pl -= amp * (np.abs(v - y0 - k * np.sin((dd - .6) * 5) * .4) < .05)
    c = np.where(pad[..., None], shade(np.where(edge, .22, pl), LEATHER), c)
    # 側面の縫い目（朱の糸）
    for a0 in (.215, .785):
        t, g = stitch(u - a0 * w, v, d)
        c = np.where(g[..., None], shade(np.full_like(lv, .18), NAVY), c)
        c = np.where(t[..., None], CORD[3], c)
    return c


def glove_finger(r, w, h, d, seed):
    """指の付け根の覆い。先端は折り返しの縁"""
    u, v, lv = glove(r, w, h, d, seed, .43)
    a = u / w; dd = np.abs(a - .5) * 2
    lv -= .12 * bump(dd - .55, .22)
    lv -= .10 * bump(v - h * .30, .06); lv += .07 * bump(v - h * .30 - .09, .06)
    hem = v > h - .24
    lv = np.where(hem, .56 + .08 * (dd < .3), lv)
    lv = np.where(np.abs(v - (h - .25)) < .6 / d, .16, lv)
    c = shade(lv, NAVY)
    t, _ = stitch(v - (h - .13), u, d, .14, .10)
    return np.where(t[..., None], CORD[3], c)


def steel(u, v, seed=2, base=.56):
    """磨き鋼: 帯状の映り込みと細い研ぎ目"""
    band = np.sin((u * .9 + v * 1.25) * 2.3 + .7 * np.sin(v * 1.1 + seed)) * .5 + .5
    lv = base - .16 + .34 * band ** 1.6
    r = np.random.default_rng(seed)
    row = r.uniform(-1, 1, 4096)
    idx = np.floor((u - v) * 9).astype(int) % 4096
    return lv + .035 * row[idx]


def star(x, y, R, k=.30, pts=4, rot=0.0):
    """手裏剣形の符号付き量（負=内側）。k=谷の深さ"""
    th = np.arctan2(y, x) + rot
    rr = np.hypot(x, y)
    p = np.pi / pts
    t = np.abs(((th + p) % (2 * p)) - p) / p     # 0=尖端 1=谷
    edge = R * k / (k + (1 - k) * (1 - t) ** 0.01) if False else R * (k ** (t ** .62))
    return rr - edge


def plate(r, w, h):
    """手の甲の鋼板。紋は「巻物に重なる十字手裏剣」（渦は使わない）"""
    u, v = grid(r, w, h)
    d = r[2] / w
    x, y = u - w / 2, v - h / 2
    lv = steel(u, v, 4, .60)
    # 面取り
    e = np.minimum(np.minimum(u, w - u), np.minimum(v, h - v))
    lv = np.where((e < 1.4 / d), np.where((u < v * w / h) & (u + v * w / h < w) | ((v < h / 2) & (np.abs(x) < y * -w / h)), .97, .30), lv)
    inner = np.abs(e - .115) < .75 / d
    lv = np.where(inner, .22, lv)
    lv = np.where(np.abs(e - .115 - 1.4 / d) < .7 / d, .86, lv)

    # 彫り: 図形ごとに (内側の量) を作り、輪郭を暗く右下を明るく
    def engrave(sd, lv, fill=None):
        line = np.abs(sd) < .85 / d
        lite = np.roll(np.roll(line, 1, 0), 1, 1) & ~line
        if fill is not None:
            lv = np.where(sd < 0, fill(lv), lv)
        return np.where(line, .06, np.where(lite, .98, lv))

    S = min(w, h)
    # 巻物: 横に開いた紙と、左右の軸
    band = np.maximum(np.abs(x) - .30 * S, np.abs(y) - .17 * S)
    lv = np.where(band < 0, .24, lv)
    lv = engrave(band, lv)
    for sgn in (-1, 1):
        rod = np.maximum(np.abs(x - sgn * .315 * S) - .050 * S, np.abs(y) - .27 * S)
        lv = engrave(rod, lv, lambda l: np.clip(.62 - (x - sgn * .315 * S) * 4.2 / S, 0, 1))
        cap = np.maximum(np.abs(x - sgn * .315 * S) - .026 * S, np.abs(np.abs(y) - .295 * S) - .035 * S)
        lv = np.where(cap < 0, .18, lv)
    # 十字手裏剣: 刃は対角へ向ける
    rot = np.radians(45)
    st = star(x, y, .43 * S, .30, 4, rot)
    lv = np.where((st < 1.9 / d) & (st > 0), .05, lv)
    th = np.arctan2(y, x) + rot
    half = ((th + np.pi / 4) % (np.pi / 2)) - np.pi / 4       # 刃の鎬の左右で明暗を分ける
    lv = np.where(st < 0, np.where(half > 0, .90, .62), lv)
    lv = np.where((st < 0) & (st > -1.0 / d), np.where(half > 0, 1.0, .46), lv)
    hub = np.hypot(x, y)
    lv = np.where(hub < .105 * S, .74, lv)
    lv = np.where(np.abs(hub - .105 * S) < .6 / d, .30, lv)
    lv = np.where(hub < .055 * S, .04, lv)
    # 使い込んだ擦り傷
    for (x0, y0, dx, dy, n) in ((.12, .30, .5, .2, 9), (.70, .72, .4, -.3, 7), (.16, .82, .5, -.1, 6)):
        for i in range(n):
            px, py = int((x0 * w) * d + i * dx * 2), int((y0 * h) * d + i * dy * 2)
            if 0 <= py < lv.shape[0] and 0 <= px < lv.shape[1] and lv[py, px] > .3:
                lv[py, px] = min(1, lv[py, px] + .22)
    return shade(lv, STEEL)


def plain_steel(r, w, h, seed=7, edge=True, base=.56):
    u, v = grid(r, w, h); d = r[2] / w
    lv = steel(u, v, seed, base)
    if edge:
        lv = np.where((u < 1.1 / d) | (v < 1.1 / d), .95, lv)
        lv = np.where((u > w - 1.1 / d) | (v > h - 1.1 / d), .28, lv)
    return shade(lv, STEEL)


def guard(r, w, h):
    """前腕の細い鋼。中央に鎬、両脇に溝"""
    u, v = grid(r, w, h); d = r[2] / w
    x = u - w / 2
    lv = steel(u * .7, v, 11, .54) + np.where(x < 0, .12, -.10)
    lv = np.where(np.abs(x) < .6 / d, 1.0, lv)
    e = w / 2 - np.abs(x)
    lv = np.where(e < 1.1 / d, np.where(x < 0, .92, .24), lv)
    groove = np.abs(e - .17) < .6 / d
    lv = np.where(groove & (v > .5) & (v < h - .35), .14, lv)
    # 矢羽の刻み
    for y0 in np.arange(1.0, h - 1.0, 1.55):
        for k in range(3):
            q = np.abs(v - (y0 + k * .13) + np.abs(x) * .8) < .55 / d
            lv = np.where(q & (np.abs(x) < .20) & (np.abs(x) > .5 / d), .18, lv)
    return shade(lv, STEEL)


def leather(r, w, h, seed=3, holes=False, base=.46):
    """革帯。縁を焼き、縁に沿って縫い目"""
    u, v = grid(r, w, h); d = h and r[3] / h
    lv = base + .08 * fnoise(u, v, seed, 1.9, 4.0) + .05 * np.sin(u * 3.1)
    e = np.minimum(v, h - v)
    lv = np.where(e < 1.1 / d, np.where(v < h / 2, .80, .20), lv)
    c = shade(lv, LEATHER)
    if h > .4:
        t, _ = stitch(e - 2.1 / d, u, d, .16, .12)
        c = np.where(t[..., None], WRAP[2], c)
    if holes:
        hole = np.hypot((u % .42) - .21, v - h / 2) < .055
        c = np.where(hole[..., None], LEATHER[0], c)
    return c


def bandage(r, w, h, pitch):
    """巻いた包帯。一周で1段ずれる螺旋"""
    a, s = grid(r, 1.0, h)
    d = r[3] / h
    q = (s + a * pitch) / pitch
    f = q - np.floor(q)                       # 0=上に重なる縁(手首側) → 1
    k = np.floor(q).astype(int)
    rg = np.random.default_rng(12)
    tone = rg.uniform(-.06, .06, 64)[k % 64]
    lv = .74 + tone + .10 * np.sin(f * np.pi) - .05
    # 布目: 横糸を細く
    lv += .045 * ((np.floor(s * d) + np.floor(a * r[2] / 2)) % 2) - .02
    # 皺（帯に沿って斜めに走る）
    lv -= .10 * (bump(((a * 7.0 + k * .37 + f * .35) % 1) - .5, .07) * bump(f - .5, .42))
    lv += .07 * (bump(((a * 7.0 + k * .37 + f * .35 + .10) % 1) - .5, .07) * bump(f - .5, .42))
    dors = np.abs(a - .5) * 2
    lv -= .10 * smooth(.35, .75, dors)
    lv = np.where(f < 1.15 / (pitch * d), .98, lv)
    lv = np.where(f > 1 - 1.4 / (pitch * d), .10, lv)
    lv = np.where((f > 1 - 3.2 / (pitch * d)) & (f <= 1 - 1.4 / (pitch * d)), lv - .24, lv)
    return shade(lv, WRAP)


def cord(r):
    u, v = grid(r, 1, 1)
    n = r[3]
    lv = .55 + .32 * (((np.floor(v * n) + np.floor(u * r[2])) % 4) < 2) - .25 * np.abs(u - .5) * 2
    return shade(lv, CORD)


def sleeve(r, w, h):
    a, s = grid(r, 1.0, h)
    d = r[3] / h
    lv = .62 + .06 * (twill(a * w, s, d) - .5) + .14 * fnoise(a * 6.283, s, 21, 1.0, 1.4)
    for y0, ph, amp in ((1.2, 0, .20), (2.0, 2, .16), (2.9, 4, .18)):
        q = s - y0 - .22 * np.sin(a * 6.283 * 2 + ph)
        lv -= amp * bump(q, .10); lv += amp * .8 * bump(q - .16, .10)
    lv = np.where(s < .42, .80, lv)
    lv = np.where(np.abs(s - .43) < .7 / d, .12, lv)
    c = shade(lv, CLOTH)
    t, _ = stitch(s - .30, a * w, d, .2, .14)
    return np.where(t[..., None], np.array([1, 1, .97]), c)


def brass(r, base=.55):
    u, v = grid(r, 1, 1)
    lv = base + .25 * np.sin(u * 5 + v * 4)
    lv = np.where((u < .2) | (v < .2), .95, np.where((u > .8) | (v > .8), .2, lv))
    return shade(lv, BRASS)
