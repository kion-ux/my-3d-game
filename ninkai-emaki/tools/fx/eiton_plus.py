"""影遁の新しい術だけが使う絵。R=熱 G=加算 B=侵食順 A=濃さ

hyakume_shiro  … 白目（1枚。血の筋と、上まぶたの落とす影）
hyakume_hitomi … 瞳 6種: 猫(縦) 山羊(横) 烏賊(波) 守宮(四つの孔) 梟(丸) 蟇(ひし形)
hyakume_futa   … 墨のまぶた 8こま。0=閉じた一本の線 7=見ひらく。白目と瞳の上に重ね、穴から覗かせる
tokei_hari / tokei_kizami … 日時計の影の針と、地の刻み
shouji_washi / shouji_kire … 障子の紙と、紙を裂いた太刀筋 3種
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


# ================================================================ 障子影
def washi(N=256):
    """漉いた紙。長い繊維が絡み、ところどころ濃い"""
    r = np.random.default_rng(71)
    y, x = (np.mgrid[0:N, 0:N] + .5)
    h = .52 + .20 * (vnoise(x / 34, y / 34, 72, 3) - .5) + .08 * (vnoise(x / 5, y / 5, 73, 2) - .5)
    for _ in range(150):
        px, py, a, L = r.random() * N, r.random() * N, r.random() * math.pi, 14 + 40 * r.random()
        b, g = (r.random() - .5) * .05, .07 + .10 * r.random()
        for i in range(int(L * 1.4)):
            px, py, a = px + .7 * math.cos(a), py + .7 * math.sin(a), a + b
            h[int(py) % N, int(px) % N] += g
    return np.stack([np.clip(h, 0, 1), np.full((N, N), .2), vnoise(x / 20, y / 20, 74, 3), np.ones((N, N))], -1)


def kire(W=384, H=64, k=0):
    """紙を裂いた太刀筋。灯の漏れる細い口と、めくれた紙の縁"""
    x, y = np.meshgrid((np.arange(W) + .5) / W, (np.arange(H) + .5) / H * 2 - 1)
    t = np.clip(np.sin(np.pi * x) ** .55 * (1 - .35 * x), 0, 1)
    j = .10 * (vnoise(x * 26, y * 0 + 3, 80 + k, 2) - .5)
    c = .10 * np.sin(x * 3.0 + k)
    d = np.abs(y - c)
    kuchi = .34 * t + j * t
    mekure = kuchi + (.20 + .40 * vnoise(x * 18, y * 0 + 9 + (y > c) * 7, 84 + k, 2)) * t
    heat = np.where(d < kuchi, 1.0 - .25 * d / np.maximum(kuchi, 1e-3), .34 + .28 * np.clip((d - kuchi) / np.maximum(mekure - kuchi, 1e-3), 0, 1))
    al = (d < mekure) & (t > .02)
    return np.stack([heat, np.where(d < kuchi, .8, 0), np.clip(d / np.maximum(mekure, 1e-3), 0, 1), al.astype(float)], -1)


# ================================================================ 影時計
def hari(W=72, H=576):
    """影の針。足もとは人の影、さし上げた両腕が細く長く伸び、先は柳の葉。v=0 が足もと、1 が先"""
    x, v = np.meshgrid((np.arange(W) + .5) / W * 2 - 1, (np.arange(H) + .5) / H)
    y = v * 9.0                                                                       # ブロック
    j = .035 * (vnoise(np.sign(x) * 3 + 6, y * 5.5, 91, 2) - .5)
    ue = np.interp(y, [0, .05, .5, .95, 1.10, 1.45, 1.62, 1.70, 2.3, 4.5, 6.6, 7.2, 7.75, 8.3, 9.0], [.22, .26, .22, .20, .34, .42, .30, .17, .12, .082, .060, .080, .25, .17, .0])
    atama = np.sqrt(np.clip(.23 ** 2 - (y - 1.92) ** 2, 0, None))
    w = np.maximum(ue, atama) / .5 + j * (ue > .03)                                    # 半幅 .5 ブロックを 1 とする
    d = np.abs(x) / np.maximum(w, 1e-3)
    mata = (y < .92) & (np.abs(x) < .10)                                               # 股の隙間
    al = (np.abs(x) < w) & ~mata
    kasure = vnoise(x * 5 + 4, y * 2.2, 93, 3)
    heat = np.where((w - np.abs(x)) < .055, .56, .10 + .10 * kasure)
    shin = (np.abs(x) < .030 + .055 * smooth(7.1, 7.7, y) * (1 - smooth(8.2, 8.9, y))) & (y > 2.3)
    heat = np.where(shin, .90, heat)
    return np.stack([heat, np.where(shin, .5, 0), np.clip(d, 0, 1), al.astype(float)], -1)


def kizami(W=48, H=128, k=0):
    """地に彫られた刻み。打ち込みが太く、払いが細い"""
    x, y = np.meshgrid((np.arange(W) + .5) / W * 2 - 1, (np.arange(H) + .5) / H)
    w = (.62 * (1 - y) ** .55 + .10) * smooth(0, .05, y) * smooth(1.0, .92, y) + .16 * (vnoise(x * 0 + 2 + k * 5, y * 14, 96 + k, 2) - .5)
    d = np.abs(x + .10 * np.sin(y * 3 + k)) / np.maximum(w, 1e-3)
    al = (d < 1) & (vnoise(x * 7 + 3, y * 3 + k * 9, 98, 2) > .20 * y)
    heat = np.where(d > .72, .52, .16 + .16 * vnoise(x * 4, y * 9, 99 + k, 2))
    return np.stack([heat, np.zeros_like(heat), np.clip(d, 0, 1), al.astype(float)], -1)


HIRAKI = (0, .14, .32, .52, .70, .86, 1.0, 1.14)

if __name__ == '__main__':
    save('hyakume_shiro', [shiro(80)])
    save('hyakume_hitomi', [hitomi(56, k) for k in range(6)], 3)
    save('hyakume_futa', [futa(112, o) for o in HIRAKI], 4)
    save('hyakume_ookii_shiro', [shiro(256)])
    save('hyakume_ookii_hitomi', [hitomi(224, 0)])
    save('hyakume_ookii_futa', [futa(320, o, 9, 2.0) for o in HIRAKI], 4)
    save('shouji_washi', [washi()])
    save('shouji_kire', [kire(k=k) for k in range(3)], 1)
    save('tokei_hari', [hari()])
    save('tokei_kizami', [kizami(k=k) for k in range(3)], 3)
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
