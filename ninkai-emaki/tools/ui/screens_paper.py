"""感応紙が質に応えて変わる様。1系統 12 コマ（6×2）。火=燃える 水=濡れる 風=裂ける 土=ひび割れる 雷=しわが走る。"""
import numpy as np
from scipy import ndimage as nd
from ink import noise, rng, ss

PAPER = {}
H, W, N = 264, 192, 12


def react(name):
    def deco(fn):
        PAPER[name] = fn
        return fn
    return deco


def rgb(h):
    return np.array([h >> 16, h >> 8 & 255, h & 255]) / 255.


def base(seed):
    from screens_art import washi, deckle
    c = washi(H, W, seed, 0xF1E8D2)
    return c, deckle(H, W, seed, 16, 2.4)


def shade(c, a, d, off=5):
    """縁の焼けと落ち影"""
    edge = np.exp(-np.maximum(d, 0) / 6)[..., None]
    c = np.clip(c * (1 - .16 * edge * np.array([.5, .9, 1.4])), 0, 1)
    s = nd.shift(nd.gaussian_filter(a, 6), (off, off * .5), order=1) * .55 * (1 - a)
    A = a + s
    return np.dstack([(c * a[..., None] + np.array([.03, .03, .05]) * s[..., None]) / np.maximum(A, 1e-5)[..., None], A])


y, x = np.mgrid[0:H, 0:W].astype(float)


def cells(seed, n, jitter=.0):
    """割れ目。返り値: 欠片の番号, 縁までの距離, 欠片の中心"""
    r = rng(seed)
    p = np.stack([r.random(n) * (H + 40) - 20, r.random(n) * (W + 40) - 20], 1)
    wy, wx = (noise(H, W, 26, seed + 1, 3) - .5) * 26, (noise(H, W, 26, seed + 2, 3) - .5) * 26
    d = np.stack([np.hypot(y + wy - a, x + wx - b) for a, b in p])
    o = np.argsort(d, 0)[:2]
    d1, d2 = np.take_along_axis(d, o[:1], 0)[0], np.take_along_axis(d, o[1:], 0)[0]
    return o[0], (d2 - d1) / 2, p


@react('katon')
def _(t):
    c, d = base(3)
    n = noise(H, W, 44, 5, 5) * .75 + noise(H, W, 8, 6, 2) * .25
    # 上と右下の角から焼けていく
    f = np.minimum(np.hypot(x - W * .96, y - 4) / 250, np.hypot(x - 6, y - H * .99) / 250) + (n - .5) * .5
    q = (f - (t * .52 - .16)) * 170                                 # 0 が焼け際、正が残った紙
    flick = .75 + .25 * np.sin(t * 40 + n * 20)
    scorch = np.exp(-np.maximum(q, 0) / 26)[..., None]
    c = c * (1 - scorch * np.array([.30, .52, .74]))
    char = ss(7, 1, q)[..., None]
    c = c * (1 - char) + np.array([.07, .05, .05]) * char
    glow = (np.exp(-((q - 1.2) / 1.9) ** 2) * flick * (1 if t > .02 else 0))[..., None]
    c = c * (1 - glow) + np.array([1., .52, .14]) * glow
    c += (np.exp(-((q - .3) / 1.) ** 2) * flick)[..., None] * np.array([.3, .42, .3]) * (t > .02)
    a = ss(-.8, .8, d) * ss(-1.6, .3, q)
    return shade(c, a, np.minimum(d, 40))


@react('suiton')
def _(t):
    c, d = base(13)
    n = noise(H, W, 40, 15, 5) * .8 + noise(H, W, 7, 16, 2) * .2
    f = np.hypot((x - W * .5) / .82, y - H * .34) / 230 + (n - .5) * .42
    q = (t * 1.12 - .10 - f) * 150                                   # 正が濡れた所
    wet = ss(-1, 5, q)[..., None]
    pool = noise(H, W, 34, 18, 4)
    blue = np.array([.46, .60, .68]) * (.84 + .3 * pool[..., None])
    c = c * (1 - wet * (1 - blue))
    c *= 1 - (np.exp(-((q - 1.5) / 2.4) ** 2) * .30)[..., None]       # 染みの縁
    gx = np.gradient(nd.gaussian_filter(pool, 3), axis=0) - np.gradient(nd.gaussian_filter(pool, 3), axis=1)
    c += (np.clip(gx * 13, 0, .22) * wet[..., 0])[..., None] * np.array([.8, .95, 1.])
    r = rng(4)
    drop = np.zeros((H, W))
    for i in range(15):                                             # 下へ伝う滴
        X, Y0, sp = 22 + (W - 44) * r.random(), H * (.3 + .3 * r.random()), .5 + r.random()
        k = max(0, t - .22 - .3 * r.random()) * sp
        Y = min(Y0 + k * 330, H - 8)
        if k > 0:
            drop = np.maximum(drop, ss(3.6, 2.2, np.hypot(x - X, (y - Y) * .8)))
            drop = np.maximum(drop, ss(1.8, .8, np.abs(x - X)) * (y < Y) * (y > Y0) * .5)
    c = c * (1 - drop[..., None] * .45) + drop[..., None] * np.array([.36, .62, .80]) * .45
    c += nd.shift(ss(.6, 1, drop), (-1.4, -1.2), order=1)[..., None] * .28
    c = np.clip(c, 0, 1)
    dd = d + np.sin(x / 13.) * 4 * t * (y > H * .7) * (y - H * .7) / (H * .3)
    a = np.maximum(ss(-.8, .8, dd), drop * (y > H - 24) * .9)
    return shade(c, a, dd)


@react('futon')
def _(t):
    c, d = base(23)
    out = np.zeros((H, W, 4))
    wob = (noise(H, W, 20, 25, 3) - .5) * 9 + (noise(H, W, 3, 26, 1) - .5) * 2
    cuts = [-150, -62, 6, 74, 170]
    s = (x - W / 2) * .56 + (y - H / 2) * .83 + wob                 # 斜めの裂け目
    order = [0, 3, 1, 2]
    for i in range(4):
        k = np.clip(t * 1.5 - .12 * abs(i - 1.5), 0, 1) ** .7
        g = (i - 1.5)
        m = np.minimum(s - cuts[i], cuts[i + 1] - s)
        a = np.minimum(ss(-.7, .7, m), ss(-.8, .8, d))
        torn = np.exp(-np.maximum(m, 0) / 2.2)[..., None] * min(1, t * 5)
        cc = np.clip(c + torn * .10, 0, 1)
        cc = cc * (1 - np.exp(-np.maximum(m - 3, 0) / 9)[..., None] * .16 * min(1, t * 4))
        im = np.dstack([cc, a])
        ang = g * 3.0 * k * (1 if i % 2 else -1.25)
        th = np.radians(ang)
        M = np.array([[np.cos(th), np.sin(th)], [-np.sin(th), np.cos(th)]])
        ctr = np.array([H / 2 + g * 46, W / 2 + g * 28])
        mv = np.array([g * 5.2 * k, g * 3.4 * k + (3 if i % 2 else -3) * k])
        off = ctr - M @ (ctr + mv)
        pm = np.dstack([im[..., :3] * im[..., 3:], im[..., 3]])
        r = np.dstack([nd.affine_transform(pm[..., q], M, off, order=1) for q in range(4)])
        sh = nd.shift(nd.gaussian_filter(r[..., 3], 5), (5, 3), order=1) * .5
        out = out * (1 - sh[..., None]) + np.dstack([np.zeros((H, W, 3)) + .03 * sh[..., None], sh])
        out = out * (1 - r[..., 3:]) + r
    return np.dstack([out[..., :3] / np.maximum(out[..., 3:], 1e-5), out[..., 3]])


@react('doton')
def _(t):
    c, d = base(33)
    ids, e, p = cells(35, 34)
    reach = np.hypot(x - W * .5, y - H * .75) / 230 + (noise(H, W, 40, 36, 4) - .5) * .5
    k = np.clip((t * 1.35 - reach) * 2.2, 0, 1)                       # 土に変わった度合い
    n = noise(H, W, 13, 37, 4)
    clay = (np.array([.62, .44, .27]) * (.74 + .5 * n[..., None]))
    lit = rng(9).random(len(p))[ids]
    clay = clay * (.84 + .30 * lit[..., None])
    c = c * (1 - k[..., None]) + clay * k[..., None]
    width = 3.4 * k
    crack = ss(width + .9, width - .6, e) * ss(.02, .25, k)
    c = c * (1 - crack[..., None]) + np.array([.12, .08, .06]) * crack[..., None]
    bevel = np.exp(-((e - width - 2) / 1.4) ** 2) * k
    c += (bevel * .22)[..., None] * np.array([1, .9, .7])
    a = ss(-.8, .8, d)
    r = rng(12)
    fall = np.zeros((H, W))
    keep = np.ones((H, W))
    for i in range(len(p)):                                          # 縁の欠片が欠けて落ちる
        rim = min(p[i][1], W - p[i][1], H - p[i][0])
        if rim < 34 and p[i][0] > H * .36 and r.random() < .75:
            kk = np.clip((t - .45 - .3 * r.random()) * 2.4, 0, 1)
            if kk > 0:
                keep[ids == i] = 0
                m = nd.shift(((ids == i) & (e > 2.5)).astype(float) * a, (kk ** 2 * 70, 0), order=1) * (1 - kk)
                fall = np.maximum(fall, m)
    a = np.maximum(a * nd.gaussian_filter(keep, .8), fall)
    c = np.where((keep < .5)[..., None], np.array([.50, .35, .22]) * (.7 + .5 * n[..., None]), c)
    return shade(np.clip(c, 0, 1), a, d)


@react('raiton')
def _(t):
    c, d = base(43)
    ids, e, p = cells(45, 46)
    r = rng(46)
    th = r.random(len(p)) * 6.283
    g = np.stack([np.sin(th), np.cos(th)], 1) * (.4 + .6 * r.random(len(p)))[:, None]
    k = np.clip(t * 1.25, 0, 1) ** .6
    f = g[ids]
    slope = (y - p[ids][..., 0]) * f[..., 0] + (x - p[ids][..., 1]) * f[..., 1]
    light = np.clip(1 + (f[..., 0] * -.24 + f[..., 1] * -.15 + slope * .0022) * k, .5, 1.10)
    c = c * (1 - .10 * k) * light[..., None]
    c = c * (1 - (np.exp(-e / 1.1) * .34 * k)[..., None])
    c += (np.exp(-((e - 1.8) / 1.) ** 2) * .09 * k)[..., None]
    # 紙を縮めて輪郭をくしゃくしゃに
    z = 1 + .16 * k
    crump = (noise(H, W, 24, 47, 3) - .5) * 26 * k
    yy, xx = (y - H / 2) * z + H / 2 + crump, (x - W / 2) * z * 1.03 + W / 2 + np.roll(crump, 31, 1)
    c = np.dstack([nd.map_coordinates(c[..., i], [yy, xx], order=1, mode='nearest') for i in range(3)])
    d = nd.map_coordinates(d, [yy, xx], order=1, mode='constant', cval=-20)
    e2 = nd.map_coordinates(e, [yy, xx], order=1, mode='nearest')
    path = noise(H, W, 30, 48, 3)
    live = (.5 + .5 * np.sin(t * 60)) * .6 + .4
    spark = np.exp(-(e2 / 1.5) ** 2) * ss(.56, .66, path) * min(1, t * 6) * live
    c = c * (1 - spark[..., None]) + np.array([.55, .62, 1.]) * spark[..., None]
    c += (np.exp(-(e2 / .7) ** 2) * ss(.58, .68, path) * min(1, t * 6) * live)[..., None] * .5
    return shade(np.clip(c, 0, 1), ss(-.8, .8, d), d)


def paint(name):
    out = np.zeros((H * 2, W * 6, 4))
    for i in range(N):
        f = PAPER[name](i / (N - 1))
        out[i // 6 * H:(i // 6 + 1) * H, i % 6 * W:(i % 6 + 1) * W] = f
    return out
