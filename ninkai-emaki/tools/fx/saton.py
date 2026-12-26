"""砂遁の画像。使い方: python3 tools/fx/saton.py [名前…]

karesansui / karesansui_b … 石庭の砂紋（地面へ投影する。ramp 形式。B は熊手が通る順。_b は逆順）
niwa     … 同じ砂紋の濃淡だけの絵（地面から浮き上がる砂の面に貼る）
sunanami … 砂の大波の面に刻まれた筋と渦（濃淡だけの絵。FxStyle.ghost で色階段に染める）
sunazume … 波頭の渦の爪の面
"""
import json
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


ALL = dict(karesansui=karesansui, sunanami=sunanami, sunazume=sunazume)
if __name__ == '__main__':
    for n in sys.argv[1:] or ALL:
        ALL[n]()
        print(n)
