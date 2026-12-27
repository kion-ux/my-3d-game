"""砂遁の画像。使い方: python3 tools/fx/saton.py [名前…]

karesansui / karesansui_b … 石庭の砂紋（地面へ投影する。ramp 形式。B は熊手が通る順。_b は逆順）
niwa     … 同じ砂紋の濃淡だけの絵（地面から浮き上がる砂の面に貼る）
sunanami … 砂の大波の面に刻まれた筋と渦（濃淡だけの絵。FxStyle.ghost で色階段に染める）
sunazume … 波頭の渦の爪の面
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'src/main/resources/assets/ninkai')
FX = os.path.join(ASSETS, 'textures/fx')
TEX = os.path.join(ASSETS, 'textures/jutsu/saton')


def q8(a):
    return (np.clip(a, 0, 1) * 255 + .5).astype(np.uint8)


def smooth(t, a, b):
    t = np.clip((t - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def vnoise(x, y, seed=0):
    """格子の値をなめらかにつないだ雑音 0..1"""
    r = np.random.default_rng(seed).random((257, 257))
    i, j = np.floor(x).astype(int), np.floor(y).astype(int)
    u, v = x - i, y - j
    u, v = u * u * (3 - 2 * u), v * v * (3 - 2 * v)
    g = lambda a, b: r[(j + b) % 256, (i + a) % 256]
    return (g(0, 0) * (1 - u) + g(1, 0) * u) * (1 - v) + (g(0, 1) * (1 - u) + g(1, 1) * u) * v


def fbm(x, y, seed=0, o=4):
    s, a, t = 0, 1.0, 0
    for k in range(o):
        s, t, a = s + a * vnoise(x * 2 ** k, y * 2 ** k, seed + k), t + a, a * .5
    return s / t


def sprite(name, r, g, b, a, **meta):
    Image.fromarray(np.dstack([q8(np.broadcast_to(v, np.shape(r))) for v in (r, g, b, a)]), 'RGBA').save(os.path.join(FX, name + '.png'), optimize=True)
    json.dump({'cols': 1, 'rows': 1, 'frames': 1, 'fps': 1, 'loop': False, 'mode': 'ramp', 'filter': 'nearest', **meta}, open(os.path.join(FX, name + '.json'), 'w'), separators=(',', ':'))


def grey(name, lum, a=None, blur=False):
    os.makedirs(TEX, exist_ok=True)
    g = q8(lum)
    Image.fromarray(np.dstack([g, g, g, q8(np.ones(lum.shape) if a is None else a)]), 'RGBA').save(os.path.join(TEX, name + '.png'), optimize=True)
    if blur:
        json.dump({'texture': {'blur': True, 'clamp': False}}, open(os.path.join(TEX, name + '.png.mcmeta'), 'w'))


def furrow(psi, px, py, light=(-.7, .7), sharp=1.0):
    """熊手の筋の浮き彫り。psi=1 ごとに 1 本。明暗 -1..1 と、溝の深さ 0..1 を返す"""
    f = psi - np.floor(psi)
    h = 1 - np.abs(f * 2 - 1) ** 1.6                      # 0=溝 1=峰
    # 高さは周期ごとに切れ目が無いので、そのまま微分してよい
    gx = (np.roll(h, -1, 1) - np.roll(h, 1, 1)) * .5 * px
    gy = (np.roll(h, 1, 0) - np.roll(h, -1, 0)) * .5 * py
    s = -(gx * light[0] + gy * light[1])
    return np.clip(s * .30 * sharp, -1, 1), 1 - h


# ---- 石庭 -------------------------------------------------------------------
# 島（右, 前, 半径）。サーバーの SunaTsunami.ISLANDS と同じ数
ISLANDS = [[(-9.5, 9.5, 1.5), (-7.4, 10.6, 1.0), (-10.6, 11.6, .8)], [(9.0, 19.0, 1.8), (11.4, 18.0, 1.1), (7.2, 20.6, .9), (10.2, 21.2, .8)], [(-6.0, 30.0, 1.6), (-3.8, 31.2, .9)]]
HALF, BACK, AHEAD, GAP = 20.0, 14.0, 44.0, .78


def karesansui():
    k = 18
    w, h = int(HALF * 2 * k), int((BACK + AHEAD) * k)
    X = (np.arange(w) + .5) / k - HALF
    Z = AHEAD - (np.arange(h) + .5) / k
    X, Z = np.meshgrid(X, Z)
    # 直線の筋。わずかに揺れて、手で引いた線になる
    psi = (X + .10 * np.sin(Z * .35 + X * .2) + .05 * np.sin(Z * 1.1 + 2)) / GAP
    psi = psi + .0
    edge = np.zeros_like(X)
    for grp in ISLANDS + [[(0, 0, .55)]]:
        d = -np.log(sum(np.exp(-(np.hypot(X - a, Z - b) - r) * 1.1) for a, b, r in grp)) / 1.1
        R = 4.62 * GAP if len(grp) > 1 else 3.62 * GAP
        on = d < R
        psi = np.where(on, d / GAP + .38, psi)
        edge = np.maximum(edge, np.exp(-((d - R) / .10) ** 2))
    s, deep = furrow(psi, k, k)
    grain = fbm(X * 9, Z * 9, 3, 3) - .5
    fine = np.random.default_rng(5).random(X.shape) - .5
    big = fbm(X * .22, Z * .22, 9, 3) - .5
    lum = .66 + .34 * s - .30 * deep ** 2.2 + .12 * grain + .10 * fine + .10 * big - .26 * edge
    lum = np.round(lum * 22) / 22
    # 端は点々とほどける
    out = np.minimum(HALF - np.abs(X), np.minimum(Z + BACK, AHEAD - Z))
    a = smooth(out + (fbm(X * 1.3, Z * 1.3, 21, 3) - .5) * 4.2 + fine * 1.2, .3, 1.6)
    tine = np.random.default_rng(8).random(400)[np.clip(np.floor(X / GAP + 200).astype(int), 0, 399)]
    go = (Z + BACK + (tine - .5) * 1.8) / (BACK + AHEAD)     # 0=手前 1=奥
    b = .06 + .88 * np.clip(go, 0, 1)
    sprite('karesansui', lum, 0, 1 - b, a)
    sprite('karesansui_b', lum, 0, b, a)
    grey('niwa', lum, np.where(a > .5, 1, 0), blur=True)


# ---- 砂の大波 ---------------------------------------------------------------
def whorls(X, Y, gap, spots, seed=0, drift=None):
    """上へ流れる筋と、筋が避けて通る渦。spots=(x, y, 半径, 向き±1, 腕の数)"""
    psi = X + (0 if drift is None else drift)
    for x, y, r, s, m in spots:
        d2 = (X - x) ** 2 + (Y - y) ** 2
        psi = psi - np.where(d2 > r * r * .8, r * r * (X - x) / np.maximum(d2, 1e-6), 0) * .92
    psi = psi / gap
    rim = np.zeros_like(X)
    for x, y, r, s, m in spots:
        d = np.hypot(X - x, Y - y)
        th = np.arctan2(Y - y, X - x) / (2 * np.pi)
        on = d < r
        psi = np.where(on, d / (gap * .92) + s * m * th + .2, psi)
        rim = np.maximum(np.where(on, 0, rim), np.exp(-((d - r) / .13) ** 2))
    return psi, rim


def sunanami():
    W, L, n, m = 44.0, 60.0, 1024, 1280
    X, Y = np.meshgrid((np.arange(n) + .5) / n * W, (np.arange(m) + .5) / m * L)
    g = np.random.default_rng(12)
    spots = []

    def scatter(y0, y1, count, r0, r1, pad=.55):
        t = 0
        while count and t < 4000:
            t += 1
            r = g.uniform(r0, r1)
            x, y = g.uniform(1, W - 1), g.uniform(y0, y1)
            if all(np.hypot(x - a, y - b) > (r + c) * (1 + pad * .3) + pad for a, b, c, *_ in spots):
                spots.append((x, y, r, g.choice([-1, 1]), int(g.integers(1, 3))))
                count -= 1
    # v: 0=尾 … .47=峰 … .60=垂れる先 … .74=洞の奥 … 1=裾
    scatter(17, 25, 6, 1.7, 2.8)
    scatter(39, 47, 7, 2.0, 3.3)
    scatter(47, 57, 9, 1.1, 2.2)
    scatter(26, 33, 8, .9, 1.5)
    drift = 1.5 * np.sin(Y * .16 + X * .11) + .8 * np.sin(Y * .33 + X * .23 + 1.7) + 1.1 * (fbm(X * .10, Y * .08, 4, 2) - .5) * 4
    psi, rim = whorls(X, Y, .66, spots, drift=drift)
    s, deep = furrow(psi, n / W, m / L, light=(-.8, .6))
    fine = g.random(X.shape) - .5
    grain = fbm(X * 6, Y * 6, 31, 3) - .5
    lum = .54 + .17 * s - .19 * deep ** 2.6 + .05 * (1 - deep) ** 3 + .13 * grain + .10 * fine - .12 * rim
    # 筋の束ごとの濃淡。遠目にも流れが読める
    band = np.random.default_rng(3).random(4096)[(np.floor(psi / 3).astype(int)) % 4096]
    lum = lum * (.88 + .24 * band)
    lum = np.round(np.clip(lum, .04, .96) * 24) / 24
    grey('sunanami', lum, blur=True)


def sunazume():
    """渦の爪。u=幅 v=根元→先。三本の筋と、明るい縁"""
    n, m = 64, 256
    U, T = np.meshgrid((np.arange(n) + .5) / n, (np.arange(m) + .5) / m)
    f = (U * 4 + .06 * np.sin(T * 9)) % 1
    h = 1 - np.abs(f * 2 - 1) ** 1.6
    s = np.where(f < .5, 1, -1) * np.abs(f * 2 - 1) ** .8
    lum = .60 + .16 * s - .30 * (1 - h) ** 2 + .14 * smooth(np.abs(U - .5), .36, .47) - .34 * smooth(np.abs(U - .5), .46, .5)
    lum += (fbm(U * 14, T * 40, 6, 3) - .5) * .14 + (np.random.default_rng(1).random(U.shape) - .5) * .06
    grey('sunazume', np.round(np.clip(lum, .05, .95) * 22) / 22, blur=True)


def tegata():
    """体に残る砂の手形。右手。ramp 形式（B は上から崩れる順）"""
    n = 96
    X, Y = np.meshgrid((np.arange(n) + .5) / n * 2 - 1, 1 - (np.arange(n) + .5) / n * 2)
    d = np.full((n, n), 9.0)

    def cap(ax, ay, bx, by, ra, rb):
        nonlocal d
        vx, vy = bx - ax, by - ay
        t = np.clip(((X - ax) * vx + (Y - ay) * vy) / (vx * vx + vy * vy), 0, 1)
        d = np.minimum(d, np.hypot(X - ax - vx * t, Y - ay - vy * t) - (ra + (rb - ra) * t))
    cap(-.02, -.62, .0, -.12, .30, .40)
    for (x0, x1, y1, r) in ((-.32, -.46, .52, .105), (-.10, -.14, .76, .115), (.13, .17, .80, .115), (.34, .46, .60, .10)):
        cap(x0, .02, (x0 + x1) / 2, y1 * .52, r * 1.05, r)
        cap((x0 + x1) / 2, y1 * .52 + .05, x1, y1, r, r * .92)
    cap(.28, -.42, .74, .04, .15, .11)
    w = fbm(X * 5 + 9, Y * 5 + 9, 3, 3)
    e = d + (w - .5) * .10
    a = np.where(e < 0, 1, 0) * (fbm(X * 11 + 30, Y * 11 + 30, 8, 2) > .24)
    lum = .56 + .20 * np.clip(-e / .10, 0, 1) - .10 + (fbm(X * 16 + 40, Y * 16 + 40, 5, 2) - .5) * .30
    # 掌の皺
    for cx, cy, r, lo in ((.44, -.62, .44, -.2), (-.10, .46, .60, -.6), (.10, .56, .62, -.4)):
        q = np.abs(np.hypot(X - cx, Y - cy) - r)
        lum = np.where((q < .022) & (Y < .04), .22, lum)
    b = np.clip(.15 + .55 * (1 - (Y + 1) / 2) * 0 + .55 * (Y + 1) / 2 + .35 * w, .05, .95)
    sprite('suna_tegata', np.clip(lum, .05, .95), np.zeros((n, n)), b, a)


def hane():
    """薄羽蜉蝣の羽。根もとが左。網の目の脈と、うすい膜。ramp 形式"""
    w, h = 192, 48
    U, V = np.meshgrid((np.arange(w) + .5) / w, (np.arange(h) + .5) / h * 2 - 1)
    half = .10 + .86 * np.sin(np.clip(U, 0, 1) ** .72 * math.pi * .93) ** .75
    half = np.where(U > .97, half * np.sqrt(np.clip((1 - U) / .03, 0, 1)), half)
    e = np.abs(V + .06) / np.maximum(half, 1e-3)
    ins = e < 1
    vein = np.abs(V + .06) < .035
    # 縦に通る脈と、斜めの細かい枝
    for k in (-.62, -.32, .30, .60):
        vein |= np.abs(V + .06 - k * half) < .030
    q = (U * 30 + np.abs(V + .06) * 6) % 1
    vein |= q < .13
    vein |= e > .90
    lum = np.where(vein, .80, .52) + .16 * (U > .80) * (e > .55) - .3 * ((U > .84) & (U < .89) & (V < -.35 * half))
    a = np.where(ins, np.where(vein, .95, .30), 0)
    sprite('kagerou_hane', np.clip(lum, .05, 1), np.zeros((h, w)), np.clip(U * .7 + .2, .05, .95), a)


def byoubu():
    """六曲屏風の絵: 老松と、寄せる波。風紋で描く。横 6 枚 × 縦 4 こま（波だけが動く）。frame = 枚 + 6 * こま"""
    pw, h, K = 48, 144, 4
    w = pw * 6
    X, Y = np.meshgrid(np.arange(w) + .5, h - (np.arange(h) + .5))          # Y は下が 0
    n = fbm(X * .05, Y * .05, 11, 4)
    base = .66 + .05 * np.sin(Y * .62 + 3 * fbm(X * .02, Y * .03, 5, 2) * 6) + (fbm(X * .5, Y * .5, 9, 2) - .5) * .10
    # 霞の帯
    kasumi = smooth(np.sin(Y * .058 + 1.2 + .5 * np.sin(X * .021)) + .35 * np.sin(X * .045 + Y * .02), .55, .95)
    base = base + .14 * kasumi
    # 日輪
    d = np.hypot(X - 236, Y - 112)
    base = np.where(d < 17, .93, np.where(d < 19, .42, base))
    dark = np.zeros((h, w))

    def stroke(pts, r0, r1, v):
        """太さの変わる曲がった幹・枝。v=濃さ"""
        nonlocal base, dark
        P = np.array(pts, float)
        t = np.linspace(0, 1, 90)
        cx = np.interp(t, np.linspace(0, 1, len(P)), P[:, 0])
        cy = np.interp(t, np.linspace(0, 1, len(P)), P[:, 1])
        for _ in range(6):
            cx[1:-1] = (cx[:-2] + 2 * cx[1:-1] + cx[2:]) / 4
            cy[1:-1] = (cy[:-2] + 2 * cy[1:-1] + cy[2:]) / 4
        for x, y, q in zip(cx, cy, t):
            r = r0 + (r1 - r0) * q
            e = np.hypot(X - x, Y - y)
            m = e < r
            bark = v + .14 * np.sin((X - x) * 1.1 + Y * .55) * (r > 3) + .20 * ((X - x) / max(r, 1) < -.45)
            base = np.where(m, bark, base)
            dark = np.maximum(dark, m)

    def ha(cx, cy, rx, ry, seed):
        """松葉のかたまり。平たい雲形に、扇に開く針"""
        nonlocal base, dark
        r = np.random.default_rng(seed)
        e = ((X - cx) / rx) ** 2 + ((Y - cy) / (ry * np.where(Y > cy, 1, .55))) ** 2
        e = e + .22 * np.sin(X * .55 + seed) + .10 * np.sin(X * 1.3 + seed * 2)
        a = np.arctan2(Y - cy + ry * .5, (X - cx))
        hari = np.sin(a * 34 + seed) * .11
        m = e < 1
        base = np.where(m, np.where(e > .82, .20, .34 + hari + .16 * np.clip((Y - cy) / ry, -.6, 1)), base)
        dark = np.maximum(dark, m)
    stroke([(40, 0), (52, 20), (38, 44), (62, 66), (96, 78), (128, 74)], 9.5, 3.2, .22)
    stroke([(58, 60), (42, 82), (54, 104)], 5, 2, .22)
    stroke([(96, 78), (118, 96), (150, 100)], 3.6, 1.6, .22)
    stroke([(46, 34), (20, 48), (8, 46)], 4, 1.6, .22)
    stroke([(128, 74), (160, 66), (184, 70)], 3, 1.4, .22)
    for i, q in enumerate(((54, 114, 26, 11), (28, 100, 17, 8), (12, 56, 16, 8), (90, 94, 24, 10), (150, 108, 25, 10), (122, 84, 18, 7), (182, 77, 22, 9), (152, 73, 14, 6))):
        ha(*q, 21 + i)
    out = []
    for f in range(K):
        L = base.copy()
        ph = f / K * 2 * np.pi
        # 波: 右から左へ寄せる三段。頭が巻いて、下に筋が流れる
        for k, (y0, A, q) in enumerate(((34, 7, .052), (22, 6, .067), (10, 5, .088))):
            u = X * q + ph + k * 1.9
            tb = u + .55 * np.sin(u)                                         # 前のめりの波形
            top = y0 + A * np.sin(tb) + 1.2 * np.sin(X * .31 + ph * 2)
            m = Y < top
            dd = top - Y
            suji = np.sin(dd * 1.25 + 2.2 * np.sin(tb) + k)
            body = .50 + .15 * suji - .05 * k + .10 * np.sin(tb)
            L = np.where(m & (X > 74 + 26 * k * 0 + 10 * np.sin(Y * .2)), np.where(dd < 1.8, .95, np.where(dd < 3.4, .26, body)), L)
            # 渦の頭
            for c0 in np.arange(-1, 6):
                xc = ((np.pi / 2 + 2 * np.pi * c0) - ph - k * 1.9 - .55) / q
                if not 88 < xc < w + 8:
                    continue
                yc = y0 + A - 2.5
                rr, aa = np.hypot(X - xc, Y - yc), np.arctan2(Y - yc, X - xc)
                uzu = np.sin(rr * 1.9 - aa)
                L = np.where((rr < 5.4) & (Y > yc - 5), np.where(uzu > .15, .92, .30), L)
        out.append(L)
    lum = np.concatenate(out, 0)
    lum = np.round(np.clip(lum, .06, .97) * 26) / 26
    b = np.tile(np.clip(.12 + .80 * fbm(X * .07 + 40, Y * .05, 31, 4) + .12 * (1 - Y / h) - .10 * dark, .04, .98), (K, 1))
    sprite('byoubu_e', lum, np.zeros(lum.shape), b, np.ones(lum.shape), cols=6, rows=K, frames=6 * K, fps=1)


def ho():
    """砂帆の帆: 縦に五枚はぎ合わせた布、はぎ目の紐かがり、布目の風紋、真ん中に青海波を抜いた丸紋。裾から崩れる"""
    w, h = 120, 92
    X, Y = np.meshgrid(np.arange(w) + .5, np.arange(h) + .5)
    p = X / 24
    i, x = np.floor(p), (p % 1) * 24                                        # 何枚目か・その中の位置
    n = fbm(X * .06, Y * .03, 71, 4)
    L = .60 + .05 * np.sin(Y * .52 + 2.4 * np.sin(X * .07 + i) + 5 * n) + (fbm(X * .7, Y * .25, 73, 2) - .5) * .16 + .035 * ((i % 2) * 2 - 1)
    # 横桟のように走る畳み皺
    for y0 in (22, 45, 68):
        d = Y - y0 - 1.3 * np.sin(X * .11 + y0)
        L = np.where(np.abs(d) < .8, L - .16, np.where((d > .8) & (d < 2.2), L + .10, L))
    # 丸紋
    r = np.hypot(X - 60, Y - 44)
    inside = r < 27
    best = np.full(L.shape, -1.0)
    for row in range(-1, 14):                                              # 青海波: 下の段が上に重なる
        cy = row * 8.4 + 14
        off = 9 * (row % 2)
        cx = np.round((X - 60 - off) / 18) * 18 + 60 + off
        q = np.hypot(X - cx, Y - cy)
        m = (q < 10.4) & (Y < cy)
        best = np.where(m, np.where((q > 8.0) & (q < 10.0) | (q > 4.0) & (q < 5.8), .93, .20), best)
    L = np.where(inside, np.where(best >= 0, best, .20), L)
    L = np.where((r >= 25.2) & (r < 27), .14, np.where((r >= 27) & (r < 28.6), .82, L))
    # はぎ目: 細い隙間を、斜めの紐でかがる
    e = np.minimum(x, 24 - x)
    seam = (e < 1.4) & (X > 3) & (X < w - 3)
    kagari = ((Y + (x if False else X)) % 6) < 2.2
    L = np.where(seam, np.where(kagari, .92, .10), L)
    # 縁取りと、上下の太い縁
    fuchi = (X < 2.6) | (X > w - 2.6) | (Y < 3) | (Y > h - 4)
    L = np.where(fuchi, .84 - .3 * ((X + Y) % 5 < 1.2), L)
    L = np.round(np.clip(L, .06, .97) * 26) / 26
    b = np.clip(.08 + .70 * fbm(X * .09 + 9, Y * .09, 75, 4) + .28 * (1 - Y / h), .04, .98)
    a = np.where((Y > h - 1.5 - 1.5 * np.abs(np.sin(X * .13))) , 0, 1)
    sprite('sunaho_ho', L, np.zeros(L.shape), b, a)


def mode_icons():
    """術装のスロット絵: 食いこむ砂の錨 / 突風をはらむ帆"""
    sys.path.insert(0, os.path.join(os.path.dirname(HERE), 'icons'))
    import nkicon as K
    P, C = K.P, '#120b0a'
    d = os.path.join(ASSETS, 'textures/jutsu/mode')
    os.makedirs(d, exist_ok=True)
    # 錨: 右下へ食いこむ四つ爪と、弧を描く縄
    ic = K.Icon(K.ink('saton', 281, (40, 40), 'slash', 40, power=1.1))
    for r, w in ((27, 5), (20, 3.4)):
        K.swoosh(ic, K.arc((30, 34), r, 160, 330), [.4, w, w * .7], P.SAND, r, .55, .42)
    l = K.Layer()
    l.fill(K.brush(K.curve([(5, 12), (14, 9), (24, 14), (31, 24)]), 3.0, 3, dry=0), P.SAND, .80, line=.9, ink=C)
    l.fill(K.line_(K.curve([(30, 22), (38, 34), (45, 45)]), [3.4, 4.2, 5.0]), P.SAND, .58, line=1.1, ink=C)
    for a, b, c0 in (((45, 45), (33, 53), (25, 45)), ((45, 45), (54, 36), (49, 25)), ((45, 45), (44, 57), (36, 60)), ((45, 45), (57, 46), (60, 38))):
        l.fill(K.line_(K.curve([a, b, c0]), [5.0, 4.2, .6]), P.SAND, .66, line=1.1, ink=C)
    l.fill(K.cut(K.disc((29, 21), 5.6), K.disc((29, 21), 2.6)), P.SAND, .86, line=1., ink=C)
    l.rim('#fff2d0', .55)
    l.outline(C, 1.3)
    ic.put(l, shadow=.35)
    ic.image().save(d + '/sunaho_1.png')
    # 追い風: 大きくはらんだ帆を横から。後ろから風の筋
    ic = K.Icon(K.ink('saton', 282, (30, 32), 'slash', 4, power=1.1))
    for y, w in ((14, 3), (30, 6), (46, 3.4)):
        K.swoosh(ic, [(4, y + 3), (18, y), (34, y + 1)], [.4, w, w * .6], P.SAND, y, .60, .42)
    l = K.Layer()
    l.fill(K.line_(K.curve([(22, 58), (25, 32), (27, 5)]), [3.4, 3.0, 2.0]), P.SAND, .42, line=1., ink=C)
    sail = K.poly(np.concatenate([K.curve([(25, 9), (44, 13), (55, 27), (52, 43), (27, 50)]), K.curve([(27, 50), (34, 38), (35, 24), (25, 9)])]))
    l.fill(sail, P.SAND, np.clip(K.inflate(sail, 8, .5) * .75 + .22, .05, .95), line=1.2, ink=C)
    for k in (.25, .5, .75):
        l.fill(K.both(sail, K.line_(K.curve([(26 + 2 * k, 10 + 38 * k), (42 + 9 * k, 12 + 33 * k), (54, 22 + 24 * k)]), 1.0)), P.SAND, .22)
    l.fill(K.line_([(17, 59), (48, 57)], [2.2, 3.4]), P.SAND, .60, line=1., ink=C)
    l.rim('#fff2d0', .55)
    l.outline(C, 1.3)
    ic.put(l, shadow=.35)
    ic.image().save(d + '/sunaho_2.png')


def satetsu():
    """tile/satetsu … 紙の上で磁石に並ぶ砂鉄。短い毛が v の向きへ揃い、ところどころで房になる。satetsu_u は u の向き。継ぎ目なし"""
    N = 128
    r = np.random.default_rng(83)
    Y, X = np.mgrid[0:N, 0:N].astype(float)
    L, A, O = np.zeros((N, N)), np.zeros((N, N)), np.ones((N, N)) * .5
    for i in range(620):
        cx, cy, ln, w, a = r.uniform(0, N), r.uniform(0, N), r.uniform(4, 13), r.uniform(.8, 1.9), r.normal(0, .26)
        dx, dy = (X - cx + N / 2) % N - N / 2, (Y - cy + N / 2) % N - N / 2
        s, q = dx * math.sin(a) + dy * math.cos(a), dx * math.cos(a) - dy * math.sin(a)
        k = np.abs(q) - w * np.clip(1 - np.abs(s) / ln, 0, 1) ** .6
        m = (np.abs(s) < ln) & (k < 0)
        tone = r.uniform(.14, .50)
        L = np.where(m, tone + .40 * (q < -.15 * w) * r.uniform(.5, 1.2), L)
        O = np.where(m, r.uniform(.15, .95), O)
        A = np.maximum(A, m)
    d = os.path.join(FX, 'tile')
    for n, f in (('satetsu', lambda a: a), ('satetsu_u', np.transpose)):
        Image.fromarray(np.dstack([q8(f(v)) for v in (L, L * 0, O, A)]), 'RGBA').save(os.path.join(d, n + '.png'), optimize=True)
        json.dump({'tile': True, 'mode': 'ramp', 'filter': 'nearest'}, open(os.path.join(d, n + '.json'), 'w'), separators=(',', ':'))


def jikai_ban():
    """方位盤の面: 外の輪に十二支（子が上=北）、内に二十四の目盛りと、磁力の輪"""
    from PIL import ImageDraw, ImageFont
    n, K = 208, 4
    im = Image.new('L', (n * K, n * K), 0)
    font = ImageFont.truetype(os.path.join(ASSETS, 'font/fude.ttf'), 27 * K)
    c = n * K / 2
    for i, ch in enumerate('子丑寅卯辰巳午未申酉戌亥'):
        t = Image.new('L', (40 * K, 40 * K), 0)
        ImageDraw.Draw(t).text((20 * K, 20 * K), ch, font=font, fill=255, anchor='mm')
        t = t.rotate(-30 * i, Image.BICUBIC)
        a = math.radians(30 * i)
        im.paste(255, (int(c + math.sin(a) * 82 * K - 20 * K), int(c - math.cos(a) * 82 * K - 20 * K)), t)
    ji = np.asarray(im.resize((n, n), Image.LANCZOS)) / 255
    X, Y = np.meshgrid(np.arange(n) + .5 - n / 2, np.arange(n) + .5 - n / 2)
    r, a = np.hypot(X, Y), np.arctan2(X, -Y)
    g = fbm(X * .05 + 20, Y * .05 + 20, 87, 4)
    L = .20 + .10 * g + .03 * np.sin(r * 1.7) + (fbm(X * .6 + 90, Y * .6 + 90, 89, 2) - .5) * .08
    ring = lambda q, w: np.abs(r - q) < w
    deg = np.degrees(a) % 360
    # 十二の間の仕切り、二十四の目盛り、七十二の細目
    sep = np.abs(((deg + 15) % 30) - 15) > 14.45
    L = np.where((r > 66) & (r < 99) & (np.abs((deg % 30) - 15) * math.pi / 180 * r < .8), .62, L)
    L = np.where((r > 52) & (r < 62), .12, L)
    L = np.where((r > 53) & (r < 61) & (np.abs(((deg + 7.5) % 15) - 7.5) * math.pi / 180 * r < 1.1), .80, L)
    L = np.where((r > 57) & (r < 61) & (np.abs(((deg + 2.5) % 5) - 2.5) * math.pi / 180 * r < .6), .60, L)
    # 内: 双極の筋（両極から出て閉じる輪）
    th = np.abs(a)
    f = r / np.maximum(np.sin(th) ** 2, 1e-3)
    inn = r < 50
    L = np.where(inn & (np.abs(((np.log(np.maximum(f, 1)) * 5.2) % 1) - .5) > .37) & (np.sin(th) > .12), .46, L)
    for q, w in ((101, 1.6), (65, .9), (51, 1.0), (15, 1.4)):
        L = np.where(ring(q, w), .72, L)
    L = np.where(ji > .5, .96, np.where(ji > .12, np.minimum(L, .10), L))
    L = np.where((ji > .5) & (np.abs(X) < 16) & (Y < 0), 1, L)
    L = np.round(np.clip(L, .05, 1) * 26) / 26
    b = np.clip(.08 + .84 * fbm(X * .07 + 40, Y * .07 + 40, 91, 4) + .1 * (1 - r / 104), .04, .98)
    sprite('jikai_ban', L, np.zeros(L.shape), b, (r < 103.5) * 1.0)


# ---- 玻璃の原 ---------------------------------------------------------------
def _tri(X, Y, pts):
    """凸な多角形の内側までの深さ（px）。外は負"""
    d = np.full(X.shape, 1e9)
    n = len(pts)
    area = sum(pts[i][0] * pts[(i + 1) % n][1] - pts[(i + 1) % n][0] * pts[i][1] for i in range(n))
    for i in range(n):
        (x0, y0), (x1, y1) = pts[i], pts[(i + 1) % n]
        l = math.hypot(x1 - x0, y1 - y0)
        d = np.minimum(d, ((x1 - x0) * (Y - y0) - (y1 - y0) * (X - x0)) / l * (1 if area > 0 else -1))
    return d


def hari_kakera():
    """割れた硝子の欠片 8 種。面は淡く、縁が光る"""
    S, rg = 16, np.random.default_rng(12)
    r, g, b, a = (np.zeros((S * 2, S * 4)) for _ in range(4))
    Y, X = np.mgrid[0:S, 0:S] + .5
    for k in range(8):
        n = 3 + k % 3
        an = np.sort((np.arange(n) + rg.uniform(-.28, .28, n)) / n * 2 * math.pi + rg.uniform(0, 6))
        q = rg.uniform(4.0, 7.4, n)
        pts = [(8 + math.cos(t) * u, 8 + math.sin(t) * u * (.62 if k % 2 else 1)) for t, u in zip(an, q)]
        d = _tri(X, Y, pts)
        on = d > 0
        rim = d < 1.15
        cut = np.abs((X - 8) * math.cos(k) + (Y - 8) * math.sin(k)) < .55
        v = np.where(rim, 1.0, np.where(cut, .85, .42 + .22 * ((X - 8) * math.cos(k + 1) + (Y - 8) * math.sin(k + 1) > 0)))
        i, j = (k // 4) * S, (k % 4) * S
        r[i:i + S, j:j + S], g[i:i + S, j:j + S] = v * on, np.where(rim | cut, .7, .25) * on
        b[i:i + S, j:j + S], a[i:i + S, j:j + S] = np.clip(1 - d / 6, 0, 1), np.where(rim, 1, .72) * on
    sprite('hari_kakera', r, g, b, a, cols=4, rows=2, frames=8, fps=16, loop=True)


def hari_hikari():
    """降る光の粒 4 種: 四つ角、長い一筋、点、斜めのきらめき"""
    S = 16
    r, a = np.zeros((S, S * 4)), np.zeros((S, S * 4))
    Y, X = np.abs(np.mgrid[0:S, 0:S] + .5 - 8)
    y, x = np.mgrid[0:S, 0:S] + .5 - 8
    f = [np.clip(1.25 - (X ** .62 + Y ** .62) / 3.1, 0, 1), np.clip(1.2 - (X / 1.1) ** .9 - Y / 7, 0, 1), np.clip(1.3 - np.hypot(X, Y) / 2.6, 0, 1), np.clip(1.25 - (np.abs(x + y) ** .62 + np.abs(x - y) ** .62) / 3.4, 0, 1)]
    for k, v in enumerate(f):
        v = np.floor(np.clip(v, 0, 1) * 4 + .3) / 4
        r[:, k * S:k * S + S], a[:, k * S:k * S + S] = .35 + .65 * v, v
    sprite('hari_hikari', r, np.ones_like(r), 1 - a, a, cols=4, rows=1, frames=4, fps=8, loop=True)


def hari_hibi():
    """大鏡が割れる一瞬の、放射のひび"""
    S = 160
    Y, X = np.mgrid[0:S, 0:S] + .5
    q, t = np.hypot(X - S / 2, Y - S / 2) / (S / 2), np.arctan2(Y - S / 2, X - S / 2)
    rg, a = np.random.default_rng(31), np.zeros((S, S))
    for k in range(17):
        w = (k + rg.uniform(-.3, .3)) / 17 * 2 * math.pi
        bend = np.interp(q, np.linspace(0, 1, 7), np.cumsum(rg.uniform(-.09, .09, 7)))
        d = np.abs((t - w - bend + math.pi) % (2 * math.pi) - math.pi) * q * S / 2
        a = np.maximum(a, (d < 1.5 * (1 - q) + .5) * (q < rg.uniform(.6, 1)))
        for rr in rg.uniform(.15, .85, 2):
            a = np.maximum(a, (np.abs(q - rr - .05 * np.sin(t * 9)) * S / 2 < .7) * (np.abs((t - w - .18 + math.pi) % (2 * math.pi) - math.pi) < .19))
    sprite('hari_hibi', .6 + .4 * a, a, q, a * np.clip((1 - q) * 6, 0, 1))


def hari_hana():
    """硝子の花の置物と、持ち物の絵（どちらも 16×16）"""
    t = np.zeros((16, 16, 4), np.uint8)
    c = lambda h, al=255: [int(h[i:i + 2], 16) for i in (0, 2, 4)] + [al]
    # 0..2 茎 / 4..8 花びら / 10..12 芯 / 4..10×9..12 葉（モデルの uv と同じ升目）
    for y in range(8):
        t[y, 0:2] = c('9fd4ce', 190) if y % 3 else c('e6fbf4', 230)
    for y in range(8):
        for x in range(4, 8):
            t[y, x] = c('dfe4ff', 245) if x in (4, 7) or y == 0 else c('7f86e4' if y > 4 else 'a2a8f4', 185)
    t[0:2, 10:12] = c('fff6dc')
    t[9:12, 4:10] = c('8fc8c0', 170)
    t[9, 4:10] = c('e6fbf4', 230)
    d = os.path.join(ASSETS, 'textures')
    Image.fromarray(t, 'RGBA').save(os.path.join(d, 'block/hari_no_hana.png'))
    art = ['................', '...o........o...', '..owo..oo..owo..', '..oabo.ow.obao..', '...oabooaobao...', '.oooabbyybbaooo.', 'owaabbbyybbbaawo', '.ooaabbcbbbaaoo.', '...ooaabbaaoo...', '.....oodcoo.....', '.......dc.......', '...gg..dc.......', '..gwhg.dc.gg....', '...ghhgdcghwg...', '....gggdchgg....', '.......dc.......']
    pal = {'o': '4a5aa8', 'w': 'ffffff', 'a': 'c6ccf8', 'b': '9aa2ea', 'y': 'fff0c0', 'c': 'bfe8e2', 'd': '5f9c98', 'g': '3e7c78', 'h': '9fd4ce'}
    im = np.zeros((16, 16, 4), np.uint8)
    for y, row in enumerate(art):
        for x, ch in enumerate(row):
            if ch != '.':
                im[y, x] = c(pal[ch], 255 if ch in 'odgwy' else 225)
    Image.fromarray(im, 'RGBA').save(os.path.join(d, 'item/hari_no_hana.png'))


def bessel(n, x):
    """第一種ベッセル関数（円い膜の揺れ方）を積分の形で"""
    t = np.linspace(0, math.pi, 120)
    return np.mean(np.cos(n * t - x[..., None] * np.sin(t)), -1)


def kane_mon():
    """鐘の音で地面の砂鉄が踊って描く紋様 3 種。円い板の、揺れない線にだけ砂が残る。音が大きいほど込み入る"""
    S = 144
    Y, X = np.mgrid[0:S, 0:S] + .5
    q, t = np.hypot(X - S / 2, Y - S / 2) / (S / 2), np.arctan2(Y - S / 2, X - S / 2)
    out = []
    for i, terms in enumerate((((6, 13.5, 1), (0, 14.0, .55)), ((8, 22.0, 1), (4, 25.0, .8), (0, 19.0, .5)), ((12, 32, 1), (6, 36.0, .9), (0, 30.0, .7)))):
        f = sum(a * bessel(n, k * q) * np.cos(n * t + .4 * j) for j, (n, k, a) in enumerate(terms))
        gy, gx = np.gradient(f)
        d = np.abs(f) / (np.hypot(gx, gy) + .012)                            # 零の線からの遠さ（画素）
        g = fbm(X * .45, Y * .45, 60 + i, 2)
        a = np.clip(1.9 - d * .85 - (g - .5) * 1.5, 0, 1) * smooth(1 - q, .0, .10)
        a = np.floor(a * 3 + .4) / 3 * (vnoise(X * .9, Y * .9, 70 + i) > .20)
        out.append((np.clip(.30 + .55 * g + .25 * (d < .8), 0, 1), a, q))
    r, a, b = (np.concatenate([o[j] for o in out], 1) for j in range(3))
    sprite('kane_mon', r, np.zeros_like(r), 1 - b * .8, a, cols=3, rows=1, frames=3, fps=1)


def kane_nawa():
    """鐘を吊る太い綱（くり返し）。三つ撚りに、砂鉄の黒い筋が一本"""
    H, W = 24, 32
    y, x = np.mgrid[0:H, 0:W]
    p = (x / W * 1 + y / H * 1) % 1 * 3
    k = np.floor(p).astype(int)
    u = p - k
    fib = vnoise((x + y * 1.4) * .8 % 64, y * .5, 81)
    g = .30 + .50 * np.sin(np.pi * u) ** .7 + .16 * (fib - .5)
    g = np.where(u < .12, .10, g)
    g = np.where(k == 1, g * .42, g)
    grey('kane_nawa', np.floor(np.clip(g, 0, 1) * 9) / 9)


# ---------------------------------------------------------------- 砂絵・払い
E_AO, E_SHU, E_KI, E_SHIRO, E_SUMI, E_SHITA = '2f7f88', 'cc4630', 'e9b23c', 'f6ecd6', '37284a', 'd9c39a'


class Suna:
    """円い砂絵。中心 0、半径 1 の座標で描く。色を重ね、縁に下地の細い線を残す"""

    def __init__(self, S=320, k=4):
        from PIL import ImageDraw
        self.S, self.n = S, S * k
        self.im = Image.new('RGBA', (self.n, self.n), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)

    def p(self, q):
        return [((x * .985 + 1) * self.n / 2, (y * .985 + 1) * self.n / 2) for x, y in q]

    @staticmethod
    def c(h):
        return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)

    def disc(self, x, y, r, col):
        self.poly([(x + r * math.cos(a), y + r * math.sin(a)) for a in np.linspace(0, 2 * math.pi, 72)], col)

    def poly(self, q, col, line=None, w=.008):
        self.d.polygon(self.p(q), fill=self.c(col))
        if line:
            self.line(list(q) + [q[0]], line, w)

    def line(self, q, col, w):
        """w が列なら先細りの線"""
        q = np.array(q, float)
        z = np.concatenate([[0], np.cumsum(np.hypot(*np.diff(q, axis=0).T))])
        t = np.linspace(0, z[-1], max(2, int(z[-1] / .004)))
        q = np.stack([np.interp(t, z, q[:, 0]), np.interp(t, z, q[:, 1])], 1)
        ws = np.interp(np.linspace(0, 1, len(q)), np.linspace(0, 1, np.size(w)), np.atleast_1d(w))
        for (x, y), r in zip(q, ws):
            a, b = self.p([(x - r / 2, y - r / 2), (x + r / 2, y + r / 2)])
            self.d.ellipse([a, b], fill=self.c(col))
        if np.ptp(ws) < 1e-6:
            self.d.line(self.p(q), fill=self.c(col), width=max(1, int(ws[0] * self.n / 2)))

    def turn(self, n, f, off=0.0):
        """同じ形を n 回まわして描く。f(R) は点の列を回す関数を受け取る"""
        for i in range(n):
            a = 2 * math.pi * (i + off) / n
            f(lambda q, a=a: [(x * math.cos(a) - y * math.sin(a), x * math.sin(a) + y * math.cos(a)) for x, y in q], i)

    def save(self, name, seed):
        S = self.S
        t = np.asarray(self.im.resize((S, S), Image.NEAREST)).astype(float)
        r = np.random.default_rng(seed)
        # 砂の粒: 一粒ごとの明暗と、隣の色がわずかに混じる縁
        dx, dy = r.integers(-1, 2, (S, S)) * (r.random((S, S)) < .34), r.integers(-1, 2, (S, S)) * (r.random((S, S)) < .34)
        Y, X = np.mgrid[0:S, 0:S]
        t = t[np.clip(Y + dy, 0, S - 1), np.clip(X + dx, 0, S - 1)]
        g = 1 + (r.random((S, S)) - .5) * .20 + (fbm(X * .10, Y * .10, seed, 3) - .5) * .22
        t[..., :3] = np.clip(t[..., :3] * g[..., None], 0, 255)
        t[..., 3] = np.where(t[..., 3] > 128, 255, 0)
        Image.fromarray(t.astype(np.uint8), 'RGBA').quantize(64, method=Image.Quantize.FASTOCTREE).save(os.path.join(TEX, name + '.png'), optimize=True)


def arc(x, y, r, a0, a1, n=24, sy=1.0):
    return [(x + r * math.cos(a), y + r * sy * math.sin(a)) for a in np.linspace(math.radians(a0), math.radians(a1), n)]


def bez(*q, n=26):
    q = [np.array(v, float) for v in q]
    out = []
    for t in np.linspace(0, 1, n):
        w = q
        while len(w) > 1:
            w = [a + (b - a) * t for a, b in zip(w, w[1:])]
        out.append(tuple(w[0]))
    return out


def fuchi(e, a, b, c, n):
    """共通の外周。色の組と山の数を変える"""
    e.disc(0, 0, 1.0, E_SUMI)
    e.disc(0, 0, .975, a)
    e.turn(n, lambda R, i: e.poly(R([(.975, 0), (.90, .045), (.86, 0), (.90, -.045)]), b, E_SHIRO, .006))
    e.turn(n, lambda R, i: e.disc(*R([(.945, 0)])[0], .013, c), .5)
    e.disc(0, 0, .845, E_SHIRO)
    e.disc(0, 0, .83, E_SUMI)
    e.disc(0, 0, .815, E_SHITA)


def sunae():
    """五色の砂の円い絵 4 種（1 画素 = 5cm）"""
    os.makedirs(TEX, exist_ok=True)
    # 一: 尾の長い鳥が三羽、風の渦を追う
    e = Suna()
    fuchi(e, E_AO, E_KI, E_SHU, 36)
    e.disc(0, 0, .80, 'e7d3a8')
    e.turn(12, lambda R, i: e.line(R(bez((.10, 0), (.40, .10), (.55, .40), (.60, .52))), E_AO if i % 2 else E_SHIRO, [.05, .03, .006]))

    def tori(R, i):
        body, wing = (E_SHU, E_KI, E_SUMI)[i], (E_KI, E_AO, E_SHU)[i]
        for k, (b, w) in enumerate(((.10, .07), (.0, .06), (-.10, .05))):           # 長い尾
            q = bez((-.02, -.52), (-.26, -.60 - b * .5), (-.46, -.44 - b), (-.62, -.12 - b * 1.6))
            e.line(R(q), E_SHIRO, [w + .02, w * .8 + .02, .03])
            e.line(R(q), wing if k == 1 else body, [w, w * .8, .012])
            e.disc(*R([q[-1]])[0], .032, E_SHIRO)
            e.disc(*R([q[-1]])[0], .022, body)
        for s, L in ((-1, .30), (1, .36)):                                          # 翼: 羽根を一枚ずつ
            for j in range(6):
                a = math.radians(-100 * s + s * -14 * j if s > 0 else 78 + 13 * j)
                r0, l = (.10 + .012 * j), L * (1 - .10 * j)
                x, y = .06 - .03 * j, -.53
                tip = (x + l * math.cos(a), y + l * math.sin(a) * .8)
                e.line(R(bez((x, y), ((x + tip[0]) / 2 + .03, (y + tip[1]) / 2), tip)), E_SHIRO, [.05, .066, .012])
                e.line(R(bez((x, y), ((x + tip[0]) / 2 + .03, (y + tip[1]) / 2), tip)), wing if j % 2 else body, [.035, .050, .004])
        e.line(R(bez((-.10, -.52), (.06, -.60), (.20, -.54), (.27, -.46))), E_SHIRO, [.05, .13, .10, .07])
        e.line(R(bez((-.10, -.52), (.06, -.60), (.20, -.54), (.27, -.46))), body, [.03, .11, .08, .055])
        e.poly(R([(.27, -.475), (.345, -.415), (.262, -.432)]), E_KI, E_SUMI, .005)
        e.disc(*R([(.262, -.466)])[0], .012, E_SHIRO)
        for k in range(3):                                                          # 冠羽
            e.line(R(bez((.25, -.49), (.23 - .03 * k, -.56), (.17 - .05 * k, -.585))), wing, [.012, .016, .010])
    e.turn(3, tori)
    e.disc(0, 0, .185, E_SHIRO)
    e.disc(0, 0, .17, E_SUMI)
    e.turn(5, lambda R, i: e.line(R(bez((.0, 0), (.08, .02), (.13, .07), (.11, .13))), (E_KI, E_SHU, E_SHIRO, E_AO, E_KI)[i], [.05, .035, .012]))
    e.save('sunae_tori', 91)

    # 二: 波が八方から巻き、間に小舟と月
    e = Suna()
    fuchi(e, E_SUMI, E_AO, E_KI, 28)
    e.disc(0, 0, .80, E_KI)
    e.disc(0, 0, .74, 'f0d9a0')

    def nami(R0, W, H, body, suji, n, off):
        """外から内へ立つ波の輪。W=幅（周に沿う） H=高さ（中心へ向かう）"""
        def at(q):
            return [((R0 - v * H) * math.cos(u * W / R0), (R0 - v * H) * math.sin(u * W / R0)) for u, v in q]
        back = bez((-.62, -.10), (-.20, .05), (-.02, .62), (.10, 1.0), (.42, 1.02), n=30)
        curl = bez((.42, 1.02), (.74, 1.00), (.80, .62), (.54, .58), (.46, .74), n=22)
        face = bez((.50, .66), (.22, .70), (.16, .30), (.50, -.02), (.78, -.10), n=26)

        def f(R, i):
            e.poly(R(at(back + curl[:12] + face)), body)
            for k in range(3):
                q = [(x + .10 * (k + 1), y - .16 * (k + 1)) for x, y in back[6:27 - 3 * k]]
                e.line(R(at(q)), suji if k % 2 else E_SHIRO, [.004, .013, .005])
            e.line(R(at(back + curl)), E_SHIRO, [.010, .030, .042, .034, .014])
            e.line(R(at(face)), E_SUMI, [.010, .012, .004])
            for x, y, r in ((.62, 1.20, .016), (.84, 1.02, .013), (.90, .78, .010), (.40, 1.26, .011)):
                e.disc(*R(at([(x, y)]))[0], r + .006, E_SUMI)
                e.disc(*R(at([(x, y)]))[0], r, E_SHIRO)
        e.turn(n, f, off)
    nami(.80, .42, .30, E_SUMI, E_AO, 12, 0)
    nami(.70, .38, .27, E_AO, E_SUMI, 11, .3)
    nami(.55, .34, .23, '58a7a4', E_AO, 9, .1)
    e.line(arc(0, 0, .81, 0, 360, 90), E_SUMI, .02)
    e.disc(0, 0, .17, E_SUMI)
    e.disc(0, 0, .155, E_SHU)
    e.disc(0, 0, .11, E_KI)
    e.disc(0, 0, .07, E_SHIRO)
    e.save('sunae_nami', 92)

    # 三: 花。重なる花弁を、色を替えて五重に
    e = Suna()
    fuchi(e, E_SHU, E_SHIRO, E_SUMI, 32)
    e.disc(0, 0, .80, E_AO)
    e.turn(24, lambda R, i: e.line(R([(.60, 0), (.80, 0)]), '3f9a98' if i % 2 else E_SUMI, [.02, .04]))

    def hana(n, r0, r1, w, col, vein, off):
        def f(R, i):
            q = bez((r0, 0), (r0 + .06, w), (r1 - .10, w * 1.35), (r1, w * .30), (r1 - .045, 0))
            q = q + [(x, -y) for x, y in q[::-1]]
            e.poly(R(q), col, E_SHIRO, .014)
            for k in (-1, 0, 1):
                e.line(R([(r0 + .05, k * w * .22), (r1 - .09, k * w * .52)]), vein, [.016, .006])
        e.turn(n, f, off)
    e.turn(8, lambda R, i: (e.poly(R(bez((.40, 0), (.56, .16), (.70, .13), (.795, 0)) + bez((.795, 0), (.70, -.13), (.56, -.16), (.40, 0))), '2d6a52', E_SHIRO, .010), e.line(R([(.45, 0), (.77, 0)]), E_KI, [.018, .006])), .5)
    hana(8, .20, .745, .17, E_SHU, 'f08a5a', 0)
    hana(8, .16, .56, .13, E_KI, E_SHU, .5)
    hana(8, .12, .41, .095, E_SHIRO, E_SHU, 0)
    hana(8, .08, .275, .062, E_SUMI, E_KI, .5)
    e.disc(0, 0, .125, E_SHIRO)
    e.disc(0, 0, .112, E_KI)
    e.turn(13, lambda R, i: e.disc(*R([(.075, 0)])[0], .013, E_SHU))
    e.disc(0, 0, .035, E_SUMI)
    e.save('sunae_hana', 93)

    # 四: 月と、灯に寄る蛾の輪
    e = Suna()
    fuchi(e, E_KI, E_SUMI, E_SHU, 24)
    e.disc(0, 0, .80, E_SUMI)
    rg = np.random.default_rng(7)
    for k in range(70):                                                             # 星
        a, r = rg.uniform(0, 6.283), rg.uniform(.28, .79)
        e.disc(r * math.cos(a), r * math.sin(a), rg.choice([.005, .008, .012]), rg.choice([E_SHIRO, E_KI, E_AO]))

    def ga(R, i):
        a, b = ((E_SHU, E_KI), (E_AO, E_SHIRO))[i % 2]
        for s in (-1, 1):
            up = bez((.55, 0), (.60, s * .16), (.74, s * .30), (.80, s * .33), n=14) + bez((.80, s * .33), (.74, s * .40), (.62, s * .37), (.565, s * .32), n=10) + bez((.565, s * .32), (.55, s * .18), (.53, s * .08), (.50, 0), n=12)
            lo = bez((.53, 0), (.52, s * .12), (.53, s * .24), (.48, s * .29), n=14) + bez((.48, s * .29), (.36, s * .33), (.29, s * .22), (.36, s * .16), n=12) + bez((.36, s * .16), (.40, s * .08), (.44, s * .04), (.46, 0), n=10)
            for q, col in ((lo, b), (up, a)):
                e.poly(R(q), col, E_SHIRO, .012)
            for k in range(3):
                e.line(R(bez((.565, s * .04), (.61 + .03 * k, s * .16), (.60 + .075 * k, s * (.335 - .005 * k)))), b, [.006, .016, .012])
                e.line(R(bez((.49, s * .04), (.46 - .02 * k, s * .14), (.475 - .055 * k, s * (.27 - .012 * k)))), a, [.006, .014, .010])
            e.disc(*R([(.665, s * .215)])[0], .046, E_SHIRO)                       # 羽に小さな月
            e.disc(*R([(.665, s * .215)])[0], .036, E_SUMI)
            e.disc(*R([(.675, s * .222)])[0], .024, E_KI)
            e.line(R(bez((.585, s * .01), (.64, s * .025), (.68, s * .06))), E_SHIRO, [.008, .006])
        e.line(R([(.40, 0), (.59, 0)]), E_SHIRO, [.02, .066, .05])
        e.line(R([(.41, 0), (.585, 0)]), E_SUMI if i % 2 else 'a83420', [.008, .046, .034])
    e.turn(6, ga)
    e.turn(6, lambda R, i: e.line(R(arc(0, 0, .285, -22, 22)), E_KI, [.004, .022, .004]), .5)
    e.disc(0, 0, .225, E_SHIRO)
    e.disc(0, 0, .205, E_KI)
    e.disc(.055, -.02, .165, E_SUMI)
    e.disc(.075, -.02, .06, E_SHU)
    e.save('sunae_tsuki', 94)


def sunadaki_ana():
    """空の穴を下から見た絵: 崩れた砂の縁の奥に、砂時計のくびれ。藍の闇へ金の砂が巻き落ちていく"""
    n = 128
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
    r, a = np.hypot(x, y), np.arctan2(y, x)
    rim = .90 + .05 * fbm(a * 2.2 + 9, a * 0 + 1, 3) + .03 * np.sin(a * 5 + 1)
    pal = lambda *h: np.array([[int(q[i:i + 2], 16) / 255 for i in (0, 2, 4)] for q in h])
    kin, yami = pal('5a3410', 'a06a22', 'dfa63e', 'fad983', 'fffbe4'), pal('05060f', '0b1030', '1a2258', '3a3a86', '6a5aa8')
    pick = lambda p, t: p[np.clip((t * len(p)).astype(int), 0, len(p) - 1)]
    k = np.clip(r / rim, 0, 1)
    uzu = .5 + .5 * np.sin(a * 5 + 9.5 * np.log(k + .06) + 1.4 * fbm(x * 3 + 5, y * 3 + 5, 8))
    # 外 = 漏斗の斜面を流れる砂、奥 = 夜の色。境はちぎれて混じる
    fuka = smooth(k + .16 * (fbm(x * 5 + 3, y * 5 + 3, 21) - .5), .34, .62)
    suna = pick(kin, np.clip(.18 + .62 * k ** 1.6 + .28 * (uzu - .5) + .12 * (fbm(x * 14 + 9, y * 14 + 9, 5) - .5), 0, .999))
    yoru = pick(yami, np.clip(.10 + .55 * k + .26 * (uzu - .5), 0, .999))
    img = suna * fuka[..., None] + yoru * (1 - fuka[..., None])
    hoshi = np.random.default_rng(4).random((n, n)) > .992
    img[hoshi & (fuka < .3)] = (.98, .93, .78)
    suji = (np.abs(((a * 3 / math.pi + 3.2 * np.log(k + .06)) % 1) - .5) < .07) & (k > .10) & (fuka < .8)
    img[suji] = kin[3]
    al = (r < rim).astype(float)
    Image.fromarray(np.dstack([q8(img[..., 0]), q8(img[..., 1]), q8(img[..., 2]), q8(al)]), 'RGBA').save(os.path.join(TEX, 'sunadaki_ana.png'), optimize=True)


ALL = dict(sunadaki_ana=sunadaki_ana, sunae=sunae, kane_mon=kane_mon, kane_nawa=kane_nawa, satetsu=satetsu, jikai_ban=jikai_ban, ho=ho, mode_icons=mode_icons, byoubu=byoubu, hane=hane, tegata=tegata, karesansui=karesansui, sunanami=sunanami, sunazume=sunazume, hari_kakera=hari_kakera, hari_hikari=hari_hikari, hari_hibi=hari_hibi, hari_hana=hari_hana)
if __name__ == '__main__':
    for n in sys.argv[1:] or ALL:
        ALL[n]()
        print(n)
