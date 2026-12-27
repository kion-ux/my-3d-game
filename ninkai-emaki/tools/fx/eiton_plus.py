"""影遁の新しい術だけが使う絵。R=熱 G=加算 B=侵食順 A=濃さ

hyakume_shiro  … 白目（1枚。血の筋と、上まぶたの落とす影）
hyakume_hitomi … 瞳 6種: 猫(縦) 山羊(横) 烏賊(波) 守宮(四つの孔) 梟(丸) 蟇(ひし形)
hyakume_futa   … 墨のまぶた 8こま。0=閉じた一本の線 7=見ひらく。白目と瞳の上に重ね、穴から覗かせる
hyakume_ookii_* … 最後に開くひとつだけの大目（同じ描き方で細かく）
"""
import math
import sys

import numpy as np

from eiton import save


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def vnoise(x, y, seed, oct_=3):
    """なめらかな雑音 0..1"""
    out, amp, tot = 0, 1, 0
    for o in range(oct_):
        r = np.random.default_rng(seed + o * 101)
        g = r.random((64, 64))
        xi, yi = np.floor(x).astype(int), np.floor(y).astype(int)
        fx, fy = x - xi, y - yi
        fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
        G = lambda i, j: g[j % 64, i % 64]
        out = out + amp * ((G(xi, yi) * (1 - fx) + G(xi + 1, yi) * fx) * (1 - fy) + (G(xi, yi + 1) * (1 - fx) + G(xi + 1, yi + 1) * fx) * fy)
        tot += amp
        amp *= .5
        x, y = x * 2.03, y * 2.03
    return out / tot


def grid(N):
    y, x = (np.mgrid[0:N, 0:N] + .5) / N * 2 - 1
    return x, -y                                              # y は上が正


def lids(x, o):
    """上まぶたと下まぶたの高さ。目尻(右)が少し上がる"""
    w = .74
    t = np.clip(1 - np.abs(x / w) ** 2.0, 0, 1)
    base = .10 * x
    return base + o * .46 * t ** .62 * (1 + .16 * x) - .02, base - o * .27 * t ** .85 - .02, np.abs(x) < w


def shiro(N):
    x, y = grid(N)
    d = np.hypot(x / .92, y / .66)
    n = vnoise(x * 5 + 9, y * 5 + 9, 3)
    heat = .97 - .16 * smooth(.35, .95, d) - .22 * smooth(.10, .50, y)       # 上は、まぶたの影
    # 目頭と目尻から這う血の筋
    a = np.arctan2(y, np.abs(x) - 1.0)
    vein = np.abs(np.sin(a * 9 + 5 * (n - .5) + 3 * np.sign(x))) < .13 + .05 * n
    heat = np.where(vein & (np.abs(x) > .34 + .22 * n), .56, heat)
    al = (d < 1).astype(float)
    return np.stack([np.clip(heat, 0, 1), np.full_like(x, .15), np.clip(d, 0, 1), al], -1)


def hitomi(N, k):
    x, y = grid(N)
    r, a = np.hypot(x, y), np.arctan2(y, x)
    fib = vnoise(a * 9 + 40, r * 3 + 5, 20 + k, 2)
    heat = .52 + .26 * (fib - .5) * 2 + .16 * smooth(.35, .75, r) * (y < .1) - .10 * smooth(.0, .7, y)
    heat = np.where(np.abs(r - .60) < .035, heat + .14, heat)
    ring = r > .84
    heat = np.where(ring, .12, heat)
    if k == 0:                                                # 猫: 縦の刃
        p = (np.abs(x) < .20 * np.sqrt(np.clip(1 - (y / .74) ** 2, 0, 1)))
    elif k == 1:                                              # 山羊: 横に寝た角棒
        p = (np.abs(x) < .60) & (np.abs(y + .03 * np.cos(x * 5)) < .17 - .05 * (np.abs(x) > .48))
    elif k == 2:                                              # 烏賊: 波の形
        c = -.10 + .20 * np.cos(x * 7.0)
        p = (np.abs(x) < .62) & (np.abs(y - c) < .13 * np.sqrt(np.clip(1 - (x / .64) ** 2, 0, 1)) + .03)
    elif k == 3:                                              # 守宮: 縦の筋に並ぶ四つの孔
        p = np.abs(x) < .035 * (np.abs(y) < .66)
        for c in (-.51, -.17, .17, .51):
            p = p | (np.hypot(x, (y - c)) < .115)
    elif k == 4:                                              # 梟: 大きな丸
        p = r < .47
    else:                                                     # 蟇: 横長のひし形
        p = np.abs(x) / .62 + np.abs(y) / .30 < 1
    heat = np.where(p, .02, heat)
    gl = (np.hypot(x + .30, y - .34) < .13) | (np.hypot(x - .26, y + .36) < .06)
    heat = np.where(gl, 1.0, heat)
    al = (r < .95).astype(float)
    return np.stack([np.clip(heat, 0, 1), np.where(gl, .8, np.where(p | ring, 0, .30)), np.clip(r, 0, 1), al], -1)


def futa(N, o, seed=5, fine=1.0):
    x, y = grid(N)
    up, lo, inside = lids(x, o)
    hole = inside & (y < up) & (y > lo)
    # 墨だまりの外形。筆でちぎれた縁と、下へ垂れる雫
    a = np.arctan2(y, x)
    n = vnoise(np.cos(a) * 2.2 + 7, np.sin(a) * 2.2 + 7, seed, 4)
    dry = vnoise(x * 3 + y * 1.2 + 5, y * 16 * fine + 3, seed + 7, 2)
    d = np.hypot(x / .96, (y - .02) / .66)
    edge = .80 + .34 * (n - .5)
    al = np.where(d < edge - .10, 1.0, (dry > smooth(edge - .10, edge + .12, d)).astype(float))
    for k, (cx, ln) in enumerate(((-.36, .30), (.10, .42), (.42, .22))):
        yy = -.44 + .02 * k
        w = .055 * (1 - .55 * np.clip((yy - y) / ln, 0, 1)) + .03 * np.exp(-((y - yy + ln) / .05) ** 2)
        al = np.maximum(al, ((np.abs(x - cx - .02 * np.sin(y * 9)) < w) & (y < yy + .1) & (y > yy - ln)).astype(float))
    heat = .06 + .05 * dry
    # まぶたの皺（上に三本、下に二本）。濃い墨の上の、薄い墨の線
    for i, k in enumerate((.075, .16, .26)):
        c = up + k * (1 + .3 * o) + .012 * np.sin(x * 11 + i)
        heat = np.where((np.abs(y - c) < .012 + .010 * (1 - np.abs(x))) & (np.abs(x) < .66 - .08 * i), .34 - .06 * i, heat)
    for i, k in enumerate((.07, .15)):
        c = lo - k
        heat = np.where((np.abs(y - c) < .011) & (np.abs(x) < .50 - .10 * i), .28 - .05 * i, heat)
    # 目の縁: 濡れて光る細い線
    rim = inside & ((np.abs(y - lo) < .020) | (np.abs(y - up) < .012)) & (o > .05)
    heat = np.where(rim, .50, heat)
    if o <= .05:                                               # 閉じ目: 弓なりの明るい一本
        c = .10 * x - .02 - .11 * np.clip(1 - (x / .74) ** 2, 0, 1)
        heat = np.where((np.abs(y - c) < .020) & inside, .56, np.where((np.abs(y - c - .10) < .012) & (np.abs(x) < .6), .30, heat))
    al = np.where(hole & ~rim, 0, al)
    # まつげ: 上まぶたから外へ払う筆
    for i in range(9):
        t = -.62 + i * .155
        u0 = np.interp(t, x[0], (up if o > .05 else c)[0])
        ang = math.pi / 2 - t * 1.15
        dx, dy = math.cos(ang), math.sin(ang) * (1 if o > .05 else -.8)
        L = .15 + .05 * ((i * 5) % 3)
        px, py = x - t, y - u0
        s, q = px * dx + py * dy, np.abs(px * -dy + py * dx)
        al = np.where((s > -.02) & (s < L) & (q < .020 * (1 - s / L) + .003), 1, al)
        heat = np.where((s > .0) & (s < L) & (q < .020 * (1 - s / L) + .003), .02, heat)
    return np.stack([np.clip(heat, 0, 1), np.where(heat > .45, .3, 0), np.clip(d * .8 + .2 * dry, 0, 1), al], -1)


HIRAKI = (0, .14, .32, .52, .70, .86, 1.0, 1.14)

if __name__ == '__main__':
    save('hyakume_shiro', [shiro(80)])
    save('hyakume_hitomi', [hitomi(56, k) for k in range(6)], 3)
    save('hyakume_futa', [futa(112, o) for o in HIRAKI], 4)
    save('hyakume_ookii_shiro', [shiro(256)])
    save('hyakume_ookii_hitomi', [hitomi(224, 0)])
    save('hyakume_ookii_futa', [futa(320, o, 9, 2.0) for o in HIRAKI], 4)
    if len(sys.argv) > 1:                                      # 確かめ: 組み合わせた姿
        from PIL import Image
        N = 224
        big = lambda a: np.asarray(Image.fromarray((np.clip(a, 0, 1) * 255).astype(np.uint8), 'RGBA').resize((N, N), 0), float) / 255
        R0 = np.array([[14, 10, 22], [60, 44, 72], [150, 70, 60], [214, 190, 160], [250, 244, 226]], float) / 255
        IR = [np.array(c, float) / 255 for c in ([[8, 6, 14], [110, 30, 14], [220, 90, 30], [255, 236, 200]], [[8, 6, 14], [90, 66, 14], [214, 164, 44], [255, 246, 210]], [[8, 6, 14], [16, 66, 74], [70, 170, 150], [236, 255, 240]])]
        ramp = lambda R, h: np.stack([np.interp(h, np.linspace(0, 1, len(R)), R[:, i]) for i in range(3)], -1)
        W = np.zeros((N * 2, N * 8, 3)) + np.array([.74, .66, .52])
        def put(px, py, im, R, s=1.0, ox=0, oy=0):
            M = int(N * s)
            q = np.asarray(Image.fromarray((np.clip(im, 0, 1) * 255).astype(np.uint8), 'RGBA').resize((M, M), 0), float) / 255
            x0, y0 = px + (N - M) // 2 + ox, py + (N - M) // 2 + oy
            W[y0:y0 + M, x0:x0 + M] = W[y0:y0 + M, x0:x0 + M] * (1 - q[..., 3:]) + ramp(R, q[..., 0]) * q[..., 3:]
        for i in range(16):
            px, py = i % 8 * N, i // 8 * N
            o = HIRAKI[i] if i < 8 else 1.0
            put(px, py, shiro(80), R0, .80)
            put(px, py, hitomi(56, i % 6), IR[i % 3], .42, 14, -4)
            put(px, py, futa(112, o), R0)
        Image.fromarray((np.clip(W, 0, 1) * 255).astype(np.uint8)).save(sys.argv[1])
