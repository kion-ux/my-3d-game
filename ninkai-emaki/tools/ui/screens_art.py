"""忍術絵巻・忍の書の紙・軸・背景。"""
import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage as nd
from ink import noise, norm, rng, ss
from screens_scenes import Canvas, curve, spiral, swell, tail

FUDE = None
JOBS = {}


def job(name, colors=256):
    def deco(fn):
        JOBS[name] = lambda: (fn(), colors)
        return fn
    return deco


def rgb(h):
    return np.array([h >> 16 & 255, h >> 8 & 255, h & 255]) / 255.


def over(d, a, col):
    a = np.clip(a, 0, 1)[..., None]
    d[..., :3] = d[..., :3] * (1 - a) + np.asarray(col) * a
    return d


# ------------------------------------------------------------------ 紙

def fibers(h, w, seed, n, lo, hi, wrap=True):
    r = rng(seed)
    im = np.zeros((h * 2, w * 2))
    layer = Image.new('L', (w * 2, h * 2))
    d = ImageDraw.Draw(layer)
    for _ in range(n):
        x, y, a = r.random() * w * 2, r.random() * h * 2, r.random() * 6.28
        L, k = lo + r.random() ** 2 * hi, r.normal(0, .035)
        p = []
        for _ in range(14):
            p.append((x, y))
            x += np.cos(a) * L / 7
            y += np.sin(a) * L / 7
            a += k + r.normal(0, .06)
        f = int(60 + 150 * r.random())
        for ox in ((0, w * 2, -w * 2) if wrap else (0,)):
            d.line([(q + ox, v) for q, v in p], fill=f, width=int(r.integers(1, 3)))
    im = np.asarray(layer, float)
    return im.reshape(h, 2, w, 2).mean((1, 3)) / 255


def tnoise(h, w, cell, seed, octaves=3, aspect=1.):
    """横に継ぎ目なく並ぶ雑音"""
    out, amp, tot = np.zeros((h, w)), 1., 0.
    r = rng(seed)
    for _ in range(octaves):
        gx = max(2, int(round(w / (cell * aspect))))
        gy = int(np.ceil(h / cell)) + 4
        g = r.random((gy, gx))
        g = np.hstack([g[:, -3:], g, g[:, :4]])
        y, x = np.mgrid[0:h, 0:w]
        out += amp * nd.map_coordinates(g, [y / cell + 1, x / w * gx + 3], order=3)
        tot += amp
        amp *= .5
        cell /= 2
    return np.clip(out / tot, 0, 1)


def washi(h, w, seed, base=0xEADFC6, age=1.):
    b = rgb(base)
    n1, n2 = tnoise(h, w, 90, seed, 4), tnoise(h, w, 9, seed + 1, 2)
    c = b[None, None] * (1 + (n1 - .5) * .10 * age + (n2 - .5) * .04)[..., None]
    c = c - ss(.55, .8, n1)[..., None] * np.array([.012, .024, .045]) * age            # 淡い焼け
    c += fibers(h, w, seed + 2, h * w // 420, 14, 80)[..., None] * np.array([.11, .105, .09])
    c -= fibers(h, w, seed + 12, h * w // 800, 14, 70)[..., None] * np.array([.05, .06, .075])
    c -= fibers(h, w, seed + 3, h * w // 1700, 5, 20)[..., None] * np.array([.10, .14, .20])
    g = nd.gaussian_filter(tnoise(h, w, 2.4, seed + 6, 1), 1)
    return np.clip(c + (np.gradient(g, axis=1) + np.gradient(g, axis=0))[..., None] * .06, 0, 1)


def flakes(h, w, seed, n, y0, y1, gold=0xC79A45):
    """金砂子・切箔"""
    r = rng(seed)
    im = Image.new('L', (w * 2, h * 2))
    d = ImageDraw.Draw(im)
    for _ in range(n):
        x, y = r.random() * w * 2, (y0 + (y1 - y0) * r.random()) * 2
        k = (.8 + 3.6 * r.random() ** 4) * 1.6
        t = r.random() * 6.28
        d.polygon([(x + np.cos(t + q) * k * (1 + .4 * r.random()), y + np.sin(t + q) * k) for q in (0, 1.5, 3.1, 4.7)], fill=int(110 + 145 * r.random()))
    return np.asarray(im, float).reshape(h, 2, w, 2).mean((1, 3)) / 255


def haze(h, w, seed, bands):
    """すやり霞: 端の丸い横長の雲。戻り値は濃さ"""
    y, x = np.mgrid[0:h, 0:w].astype(float)
    a = np.zeros((h, w))
    for cx, cy, L, t in bands:
        for o in (-w, 0, w):
            dx = np.maximum(np.abs(x - cx - o) - L / 2 + t, 0)
            a = np.maximum(a, ss(1.02, .96, np.hypot(dx, y - cy) / t))
    return a


@job('paper')
def _():                                                # 絵巻の本紙。横に継ぎ目なく続く
    h, w = 448, 1024
    c = washi(h, w, 5)
    n = tnoise(h, w, 40, 9, 3)
    y = np.mgrid[0:h, 0:w][0].astype(float)
    e = np.minimum(y, h - 1 - y)
    c *= (1 - .16 * np.exp(-e / 22))[..., None] ** np.array([.6, 1, 1.5])                # 上下の焼け
    top = haze(h, w, 1, [(150, 14, 420, 15), (330, 34, 300, 13), (690, 12, 360, 17), (860, 36, 260, 12), (520, 30, 150, 10)])
    bot = haze(h, w, 1, [(90, h - 12, 330, 15), (270, h - 32, 240, 12), (620, h - 14, 420, 16), (800, h - 36, 260, 12), (980, h - 26, 180, 11)])
    gold = rgb(0xCFA557)
    for a in (top, bot):
        rim = ss(.02, .5, a) * (1 - ss(.5, .98, a))
        over(c, a * (.20 + .10 * n), gold)
        over(c, rim * .30, gold * .62)
    f = np.maximum(flakes(h, w, 3, 520, 0, 74), flakes(h, w, 4, 520, h - 74, h))
    over(c, f * .72, gold * 1.02)
    over(c, flakes(h, w, 7, 60, 60, h - 60) * .5, gold)
    return c


def deckle(h, w, seed, pad, amp):
    """手漉き紙の耳"""
    y, x = np.mgrid[0:h, 0:w].astype(float)
    d = np.full((h, w), 1e9)
    for k, (q, n, ax) in enumerate([(x, h, 0), (w - 1 - x, h, 0), (y, w, 1), (h - 1 - y, w, 1)]):
        e = (noise(2, n, 34, seed + k, 5)[0] - .5) * amp * 2 + (noise(2, n, 3.5, seed + k + 20, 1)[0] - .5) * amp * .5
        d = np.minimum(d, q - pad - (e[:, None] if ax == 0 else e[None, :]))
    return d


def cutout(c, d, shadow=14, off=(9, 5), dark=.62):
    """紙の形に抜いて、焼けた縁と落ち影を焼き込む"""
    a = ss(-.8, .8, d)
    edge = np.exp(-np.maximum(d, 0) / 12)
    c = c * (1 - .20 * edge[..., None] * np.array([.55, .9, 1.35])) + (np.exp(-np.abs(d - 1.8) / 1.2) * .10)[..., None]
    sh = nd.shift(nd.gaussian_filter(a, shadow), off, order=1) * dark
    A = a + sh * (1 - a)
    c = (c * a[..., None] + np.array([.04, .035, .06]) * (sh * (1 - a))[..., None]) / np.maximum(A, 1e-5)[..., None]
    return np.dstack([np.clip(c, 0, 1), A])


@job('sheet')
def _():                                                # 術の詳しい札（1枚の大判）
    h, w = 640, 1152
    c = washi(h, w, 31, 0xEEE4CD)
    over(c, flakes(h, w, 9, 170, 24, 120) * ss(330, 40, np.mgrid[0:h, 0:w][1].astype(float)) * .6, rgb(0xCFA557))
    over(c, flakes(h, w, 10, 220, h - 130, h - 24) * ss(w - 420, w - 60, np.mgrid[0:h, 0:w][1].astype(float)) * .6, rgb(0xCFA557))
    return cutout(c, deckle(h, w, 7, 26, 5))


@job('book')
def _():                                                # 見開きの和綴じ本。表紙は藍の布、綴じ糸は朱
    h, w = 680, 1184
    y, x = np.mgrid[0:h, 0:w].astype(float)
    # 表紙
    weave = .5 + .5 * np.sin(x * 1.57) * np.sin(y * 1.57)
    n = noise(h, w, 60, 3, 4)
    cloth = rgb(0x24355F)[None, None] * (.62 + .24 * weave + .5 * (n - .5))[..., None]
    q = seigaiha(h, w, 34)
    cloth = cloth * (1 + .30 * (q - .5))[..., None]
    d = np.minimum(np.minimum(x - 18, w - 19 - x), np.minimum(y - 18, h - 19 - y))
    cx = np.minimum(x - 18, w - 19 - x)
    cy = np.minimum(y - 18, h - 19 - y)
    corner = np.where((cx < 14) & (cy < 14), 14 - np.hypot(14 - cx, 14 - cy), d)
    d = np.minimum(d, corner)
    cloth = cloth * (1 + .5 * np.exp(-np.abs(d - 2) / 1.4) - .45 * np.exp(-np.maximum(d, 0) / 5))[..., None]
    # 角金具
    for sx in (0, 1):
        for sy in (0, 1):
            X, Y = (cx if (sx == 0) else cx), cy
            m = ss(1.5, -.5, X + Y - 62) * (d > 0) * ((x < w / 2) == (sx == 0)) * ((y < h / 2) == (sy == 0))
            g = rgb(0xC79A45) * (.62 + .5 * noise(h, w, 26, 5, 3) + .55 * np.exp(-np.abs(X + Y - 57) / 2.2) - .28 * np.exp(-np.abs(X + Y - 50) / 2))[..., None]
            cloth = cloth * (1 - m[..., None]) + g * m[..., None]
    out = cloth
    # 頁の重なり（小口）
    r = rng(4)
    for k in range(7, 0, -1):
        i = 24 + 1.9 * (7 - k)
        e = np.minimum(np.minimum(x - i, w - 1 - i - x), np.minimum(y - i - 2, h - 1 - i - y))
        a = ss(-.7, .7, e)[..., None]
        shade = .74 + .035 * (7 - k) + .05 * r.random()
        out = out * (1 - a) + rgb(0xE6D9BC) * shade * a
    pg = washi(h, w, 51, 0xEFE6D0)
    i = 39
    e = np.minimum(np.minimum(x - i, w - 1 - i - x), np.minimum(y - i, h - 1 - i - y))
    pg = pg * (1 - .10 * np.exp(-np.maximum(e, 0) / 16)[..., None] * np.array([.5, .9, 1.4]))
    # のど: 左右の頁が谷へ落ち込む
    f = np.abs(x - w / 2 + .5)
    pg = pg * (1 - .52 * np.exp(-f / 9) - .24 * np.exp(-f / 42) + .055 * np.exp(-((f - 84) / 40) ** 2))[..., None]
    a = ss(-.7, .7, e)[..., None]
    out = out * (1 - a) + pg * a
    for k in range(9):                                  # 綴じ糸
        yy = 70 + k * (h - 140) / 8
        t = np.hypot((x - w / 2 + .5) / 6.5, (y - yy) / 1.0)
        over(out, ss(1.5, .6, np.abs(y - yy - 1.2) / 2.0) * (np.abs(x - w / 2 + .5) < 8) * .35, np.array([.05, .03, .04]))
        over(out, ss(1.2, .7, np.abs(y - yy) / 1.8) * (np.abs(x - w / 2 + .5) < 7), rgb(0xB23A2C) * (.75 + .3 * np.cos((x - w / 2) * 1.1))[..., None])
    A = ss(-.8, .8, d)
    sh = nd.shift(nd.gaussian_filter(A, 12), (7, 3), order=1) * .7
    al = A + sh * (1 - A)
    out = (out * A[..., None] + np.array([.03, .03, .05]) * (sh * (1 - A))[..., None]) / np.maximum(al, 1e-5)[..., None]
    return np.dstack([np.clip(out, 0, 1), al])


# ------------------------------------------------------------------ 織物と軸

def seigaiha(h, w, R):
    """青海波の線の調子 0..1（R で割り切れる幅なら継ぎ目なし）"""
    y, x = np.mgrid[0:h, 0:w].astype(float)
    best = np.zeros((h, w))
    done = np.zeros((h, w), bool)
    rows = int(h / (R / 2)) + 4
    for j in range(rows, -3, -1):
        cy = j * R / 2
        off = 0 if j % 2 else R
        cx = np.round((x - off) / (2 * R)) * 2 * R + off
        r = np.hypot(x - cx, y - cy) / R
        m = (r <= 1.0) & ~done
        v = np.maximum.reduce([np.exp(-((r - q) / .055) ** 2) for q in (.98, .72, .46, .20)])
        best = np.where(m, v, best)
        done |= m
    return best


def brocade(h, w):
    """裂地: 亀甲に花菱。横 w は 48 の倍数"""
    y, x = np.mgrid[0:h, 0:w].astype(float)
    s = 24.
    line = np.full((h, w), 9.)
    # 六角格子までの距離
    best = np.full((h, w), 1e9)
    sec = np.full((h, w), 1e9)
    bx, by = np.zeros((h, w)), np.zeros((h, w))
    rh = s * np.sqrt(3) / 2 * 2
    for j in range(-1, int(h / (s * 1.5)) + 2):
        for i in range(-1, int(w / (s * 2)) + 2):
            cx = i * s * 2 + (s if j % 2 else 0)
            cy = j * s * 1.732
            d = np.hypot(x - cx, y - cy)
            m = d < best
            sec = np.where(m, best, np.minimum(sec, d))
            bx, by = np.where(m, cx, bx), np.where(m, cy, by)
            best = np.minimum(best, d)
    line = (sec - best) / 2
    g = ss(1.9, .9, line) + .75 * ss(1.0, .3, np.abs(line - 3.6))
    dx, dy = np.abs(x - bx), np.abs(y - by)
    for qx, qy in ((0, 5), (0, -5), (6.4, 0), (-6.4, 0)):
        u = np.hypot((x - bx - qx) / (4.4 if qx else 3.0), (y - by - qy) / (3.0 if qx else 3.8))
        g = np.maximum(g, ss(1.08, .86, u) * (1 - .6 * ss(.5, .3, u)))
    g = np.maximum(g, ss(1.6, 1.0, np.hypot(dx, dy)))
    return np.clip(g, 0, 1)


@job('silk')
def _():                                                # 上下の裂地。上半分=地（色を掛ける）、下半分=金糸
    h, w = 72, 960
    y, x = np.mgrid[0:h, 0:w].astype(float)
    n = tnoise(h, w, 20, 4, 3)
    tw = .5 + .5 * np.sin((x + y) * np.pi / 2)
    g = brocade(h, w)
    e = np.minimum(y, h - 1 - y)
    lum = (.70 + .13 * tw + .20 * (n - .5)) * (1 - .35 * np.exp(-e / 3.5))
    band = ss(2.6, 1.6, np.abs(e - 5.5))
    a = np.dstack([np.repeat(lum[..., None], 3, 2), np.ones((h, w))])
    gl = .66 + .22 * tw + .5 * (n - .5)
    b = np.dstack([rgb(0xDDB568)[None, None] * gl[..., None], np.maximum(g * (e > 9) * .92, band)])
    return np.vstack([a, b])


@job('roll')
def _():                                                # 巻かれた裂地（軸の胴）。横に続く。左半分=地、右半分=金糸
    h, w = 448, 480
    n = tnoise(h, w, 30, 14, 3)
    y, x = np.mgrid[0:h, 0:w].astype(float)
    tw = .5 + .5 * np.sin((x + y) * np.pi / 2)
    g = np.zeros((h, w))
    e = np.minimum(y, h - 1 - y)
    k = seigaiha(h, w, 40)
    g = k * (e > 40)
    g = np.maximum(g, brocade(h, w) * (e < 34) * (e > 9))
    for q in (4, 37):
        g = np.maximum(g, ss(3.2, 2.0, np.abs(e - q)))
    lum = (.72 + .12 * tw + .22 * (n - .5))
    a = np.dstack([np.repeat(lum[..., None], 3, 2), np.ones((h, w))])
    b = np.dstack([rgb(0xD9AF60)[None, None] * (.66 + .2 * tw + .5 * (n - .5))[..., None], g * .85])
    return np.hstack([a, b])


@job('rod')
def _():                                                # 軸の端: 黒漆の頭と金の輪。上向き。右は胴に落ちる陰影
    h, w = 160, 128
    y, x = np.mgrid[0:h, 0:w].astype(float)
    out = np.zeros((h, w, 4))
    X = (x - w / 2 + .5)
    lac, gold = rgb(0x4A1512), rgb(0xD2A34C)

    def part(y0, y1, r0, r1, col, spec, bulge=0.):
        t = np.clip((y - y0) / (y1 - y0), 0, 1)
        R = r0 + (r1 - r0) * t + bulge * np.sin(t * np.pi)
        u = X / R
        m = ss(.8, -.8, np.abs(X) - R) * ss(-.8, .8, y - y0) * ss(-.8, .8, y1 - y)
        nx = np.clip(u, -1, 1)
        l = .30 + .75 * np.clip(1 - np.abs(nx + .38) * 1.05, 0, 1) ** 1.3 + .16 * np.clip(nx - .55, 0, 1) * 2
        c = np.asarray(col) * l[..., None] + spec * np.exp(-((nx + .42) / .10) ** 2)[..., None]
        nonlocal out
        out[..., :3] = out[..., :3] * (1 - m[..., None]) + c * m[..., None]
        out[..., 3] = np.maximum(out[..., 3], m)
    part(20, 52, 21, 30, lac, .50, 6)
    part(10, 24, 9, 22, lac, .55, 3)
    part(4, 12, 7, 10, gold, .45, 2)
    part(50, 62, 27, 27, gold, .42, 1.5)
    part(62, 90, 22, 22, lac, .42)
    part(88, 98, 26, 26, gold, .42, 1.5)
    part(98, 160, 21, 21, lac, .4)
    return out


@job('shade', None)
def _():                                                # 胴の丸み。暗い側は黒、照りは白の透ける絵
    h, w = 8, 128
    u = (np.mgrid[0:h, 0:w][1] - w / 2 + .5) / (w / 2)
    l = np.sqrt(np.clip(1 - u ** 2, 0, 1))
    lit = np.clip(l * .78 - u * .42, 0, 1.2)
    dark = np.clip(.95 - lit, 0, 1) ** 1.1 * .92
    hi = np.exp(-((u + .46) / .13) ** 2) * .30
    a = np.maximum(dark, hi)
    c = np.where(hi > dark, 1., .02)
    return np.dstack([c, c * .97, c * .92, a])


@job('cloth')
def _():                                                # 栞の布札（色を掛ける）
    h, w = 160, 200
    y, x = np.mgrid[0:h, 0:w].astype(float)
    n = noise(h, w, 24, 3, 3)
    tw = .5 + .5 * np.sin(x * np.pi / 2) * np.sin(y * np.pi / 2)
    d = np.minimum(np.minimum(y - 8, h - 14 - y), w - 14 - x)
    k = ss(22, 0, w - 14 - x) * 0
    a = ss(-.8, .8, d)
    st = ss(2.0, 1.0, np.abs(d - 9)) * (np.sin((x + y) * .42) > -.2)
    lum = .76 + .12 * tw + .25 * (n - .5) - .25 * np.exp(-np.maximum(d, 0) / 3) + .26 * st
    sh = nd.shift(nd.gaussian_filter(a, 4), (4, 2), order=1) * .55
    A = a + sh * (1 - a)
    c = np.repeat((lum * a / np.maximum(A, 1e-5))[..., None], 3, 2)
    return np.dstack([c, A])


# ------------------------------------------------------------------ 背景

@job('backdrop', 0)
def _():                                                # 夜の山水。月明かりの峰と霧
    h, w = 576, 1024
    y, x = np.mgrid[0:h, 0:w].astype(float)
    n, n2 = noise(h, w, 170, 3, 5), noise(h, w, 30, 13, 4)
    top, bot = rgb(0x14131C), rgb(0x2A2B3C)
    c = top + (bot - top) * (ss(0, h * .9, y) * .9 + (n - .5) * .5)[..., None]
    d = np.hypot(x - 792, y - 118)
    over(c, np.exp(-d / 170) * .42, rgb(0x8C8FA6))
    over(c, ss(47, 45, d) * (.80 - .30 * ss(.42, .70, noise(h, w, 34, 23, 4))), rgb(0xE9DEC4))     # 月の海をうっすら
    cv = Canvas(h, w)
    for base, amp, cell, seed, col, a, fade in ((270, 90, 230, 7, 0x6C7086, .42, 90), (350, 100, 190, 17, 0x454A62, .72, 120), (430, 90, 170, 27, 0x25283A, .95, 200)):
        r = noise(2, w, cell, seed, 5)[0]
        yy = base - (r - .5) * 2 * amp
        q = y - yy[None]
        t = noise(h, w, 26, seed + 3, 4, aspect=.5)
        cv.c[:] = 0
        body = ss(-1.2, 1.2, q)
        over(c, body * a * (.72 + .5 * t), rgb(col))
        over(c, np.exp(-np.maximum(q, 0) / 2.4) * body * .30, rgb(col) * 1.7)
        over(c, ss(20, 170, q) * .60 * (.6 + .6 * n), rgb(0x565A70) * (.62 if base > 400 else 1))      # 谷の霧
    # 近景の松
    cv = Canvas(h, w)
    dk = (0x0E, 0x0D, 0x14)
    trunk = curve((-20, 470), (70, 380), (60, 300), (150, 214), (250, 188), (330, 206))
    cv.brush(trunk, 34, dk, .98, 3, .25, lambda s: 1 - s * .72)
    for p in (curve((66, 330), (130, 320), (200, 334), (262, 326)), curve((128, 232), (110, 170), (150, 120), (210, 104)), curve((60, 360), (20, 300), (-30, 280))):
        cv.brush(p, 14, dk, .96, 4, .25, lambda s: 1 - s * .7)
    r = rng(8)
    for px, py, R in ((330, 200, 62), (252, 182, 52), (212, 100, 60), (160, 124, 44), (264, 322, 56), (190, 330, 40), (14, 286, 56), (300, 226, 40)):
        for i in range(74):                              # 針葉を扇に束ねる
            t = np.radians(-200 + 220 * r.random())
            L = R * (.55 + .5 * r.random())
            ox, oy = px + (r.random() - .5) * R * 1.1, py + 8 + r.random() * 6
            cv.brush([(ox, oy), (ox + np.cos(t) * L * .7, oy + np.sin(t) * L * .52)], 2.8, dk, .85, i, .1, tail)
    m = cv.c
    c = c * (1 - m[..., 3:]) + m[..., :3]
    v = np.hypot((x - w / 2) / (w * .62), (y - h / 2) / (h * .66))
    c *= (1 - .55 * ss(.55, 1.25, v))[..., None]
    c += (noise(h, w, 2, 77, 1) - .5)[..., None] * .012
    return np.clip(c, 0, 1)


@job('mist')
def _():                                                # ゆっくり流す霧。横に続く
    h, w = 224, 1024
    y = np.mgrid[0:h, 0:w][0].astype(float) / h
    n = tnoise(h, w, 74, 5, 4, 3.2)
    a = ss(.42, .85, n) * np.sin(y * np.pi) ** 1.2 * .6
    return np.dstack([np.ones((h, w, 3)) * rgb(0xB9BDCF), a])
