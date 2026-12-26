"""緋扇の後に染めた四つの衣と道具の絵。道具立て（Cloth・文様）は keshin_nui.py。こちらから直接は動かさない

道具の絵（_ougi.png 1024x640）の割り付けは一柱ごと。client/keshin の Suzu・Kasa・Taiko・Ishido と同じ。
"""
import math

import numpy as np
from scipy import ndimage

K = None                                    # keshin_nui が自分を渡す


def line(c, y, w, color, gold=1, glow=None):
    c.put(K.smooth(w, w * .3, np.abs(c.Y - y)), K.rgb(color), gold=gold, glow=glow, silk=.1)


def robe(body, sleeve, mo, lining, obi, collar, cord, tare, edge, metal, glow=(.70, .22), weave=40):
    """衣ひと揃い。body/sleeve/mo = (色の段, 絵を描く関数)。edge=縁の色 metal=縁の金銀"""
    rgb, smooth, Cloth, vnoise = K.rgb, K.smooth, K.Cloth, K.vnoise
    b = Cloth(1024, 512, .62, True)
    t = b.Y / b.h + .05 * vnoise(b.w, b.h, 90, 60, 3, True) + .03 * np.sin(b.X / b.w * math.tau * 3)
    b.put(np.ones((b.h, b.w)), b.ramp(t, body[0]), glow=0)
    b.mat[..., 1] = glow[1] * smooth(glow[0], 1, t)
    body[1](b)
    for x0 in (0, b.w):
        e = np.abs(b.X - x0)
        b.put(smooth(17, 15.5, e), rgb(edge), silk=.1, glow=0)
        b.put(smooth(1.2, .2, np.abs(e - 13)), rgb(metal), gold=1)
    b.put(smooth(494, 495.5, b.Y), rgb(edge), glow=0, silk=.1)
    line(b, 497, 1.4, metal)
    K.weave(b, weave)
    s = Cloth(512, 384, .62)
    low = 1 - np.abs(s.Y - 192) / 192
    t = .55 * low + .45 * s.X / s.w + .06 * vnoise(s.w, s.h, 70, 60, 9)
    s.put(np.ones((s.h, s.w)), s.ramp(t, sleeve[0]))
    half = Cloth(512, 192, .62)
    half.col, half.mat = s.col[:192].copy(), s.mat[:192].copy()
    sleeve[1](half)
    s.col[:192], s.mat[:192] = half.col, half.mat
    s.col[192:], s.mat[192:] = half.col[::-1], half.mat[::-1]
    s.put(smooth(478, 480, s.X), rgb(edge), glow=0, silk=.1)
    for x, w in ((482, 1.6), (500, 1.2)):
        s.put(smooth(w, w * .3, np.abs(s.X - x)), rgb(metal), gold=1)
    K.weave(s, weave + 20)
    m = Cloth(512, 256, .75)
    m.put(np.ones((m.h, m.w)), m.ramp(m.Y / m.h, mo[0]))
    mo[1](m)
    p = (m.X / 32) % 1
    m.shade((np.abs(p - .5) - .25) * .5)
    m.put(smooth(1.0, .2, np.abs(p - .5) * 32) * .5, rgb(metal), gold=.8)
    m.put(smooth(242, 243.5, m.Y), rgb(edge), glow=0, silk=.1)
    line(m, 245, 1.4, metal)
    K.weave(m, weave + 40)
    u = Cloth(256, 128, .9, True)
    lining(u)
    o = Cloth(256, 64, .1, True)
    obi(o)
    K.weave(o, 5)
    e = Cloth(256, 32, .3, True)
    collar(e)
    h = Cloth(256, 32, .3, True)
    h.put(np.ones((32, 256)), rgb(cord[0]))
    h.shade((((h.X + h.Y * 1.3) % 12) / 12 - .4) * .8)
    h.put(((h.X + h.Y * 1.3) % 24 < 3) * 1.0, rgb(cord[1]), gold=1)
    v = Cloth(256, 128, .35)
    tare(v)
    v.put(((v.X > 228) & ((v.Y % 6) < 2.6)) * 1.0, rgb(edge))
    K.weave(v, 6)
    return b, s, m, u, o, e, h, v


def plain(color, stripes=(), dots=None):
    """帯・襟・垂れの無地に、横の筋"""
    def f(c):
        c.put(np.ones((c.h, c.w)), K.rgb(color))
        for y0, y1, col, gold in stripes:
            c.put(((c.Y / c.h >= y0) & (c.Y / c.h < y1)) * 1.0, K.rgb(col), gold=gold)
        if dots:
            dots(c)
    return f


def glowing(stops, art=None, g=.45):
    def f(u):
        u.put(np.ones((u.h, u.w)), u.ramp(.5 + .4 * K.vnoise(u.w, u.h, 32, 32, 4, True), stops), glow=g)
        if art:
            art(u)
    return f


# ---- 文様 --------------------------------------------------------------------
def strokes(c, lines, w, color, gold=None, glow=None, amount=1.0):
    c.put(c.poly([], lines, w) * amount, K.rgb(color), gold=gold, glow=glow)


def willow(c, n, seed, long=300, blow=70, tones=(0x2f7f6a, 0x63b48f, 0xa9dcb6), y0=-10):
    """肩から垂れて、風に流される柳"""
    r = np.random.default_rng(seed)
    for k, tone in enumerate(tones):
        stems, leaves = [], []
        for i in range(n):
            x = (i + r.uniform(.1, .9)) * c.w / n
            L = long * r.uniform(.55, 1.1) * (1 - .12 * k)
            s = blow * r.uniform(.5, 1.3)
            p = K.bez([(x, y0), (x + s * .05, y0 + L * .4), (x + s * .3, y0 + L * .75), (x + s, y0 + L)], 26)
            stems.append(p)
            for j in range(3, len(p), 1):
                q, d = p[j], p[j] - p[j - 1]
                d = d / max(np.hypot(*d), 1e-6)
                e = 1 if j % 2 else -1
                a = math.atan2(d[1], d[0]) + e * r.uniform(.35, .7)
                l = r.uniform(11, 19) * (1.1 - .5 * j / len(p))
                u = np.array([math.cos(a), math.sin(a)])
                nrm = np.array([-u[1], u[0]]) * l * .13
                leaves.append([q, q + u * l * .4 + nrm, q + u * l, q + u * l * .4 - nrm])
        strokes(c, stems, 1.3, tone, amount=.9)
        c.put(c.poly(leaves), K.rgb(tone))
        c.put(c.poly([], [[a[0], a[2]] for a in leaves], .6) * .6, K.rgb(0xe9f7ea), gold=.4)


def wind(c, ys, seed, color=0xc9d8d6, w=1.6, gold=.9, long=(160, 330)):
    """風の筋。先がくるりと巻く"""
    r = np.random.default_rng(seed)
    L = []
    for y in ys:
        x, l, s = r.uniform(0, c.w), r.uniform(*long), r.choice([-1, 1])
        a = r.uniform(8, 20)
        p = K.bez([(x, y), (x + l * .3, y - a), (x + l * .6, y + a), (x + l, y)], 20)
        rr = r.uniform(12, 24)
        th = np.linspace(0, math.tau * 1.35, 34)
        p += [np.array([x + l + math.sin(t) * rr * (1 - t / 12), y - s * rr + s * math.cos(t) * rr * (1 - t / 12)]) for t in th]
        L.append(p)
        for o in (6, 12):
            q = K.bez([(x + 40 + o * 4, y + o), (x + l * .3, y - a + o), (x + l * .6, y + a + o), (x + l * r.uniform(.8, .95), y + o)], 16)
            L.append(q)
    strokes(c, L, w, color, gold=gold)


def kazaguruma(c, cx, cy, r, rot, cols, seed=0):
    """紙の風車。五枚の羽根が片側だけ反る"""
    c.put(np.clip(1 - (np.hypot(c.X - cx, c.Y - cy) - r * .95) / (r * .12), 0, 1) * .25, K.rgb(0x0c2a30))
    n = len(cols)
    for i in range(n):
        a = math.radians(rot + i * 360 / n)
        P = lambda q, d: (cx + math.sin(a + q) * d * r, cy - math.cos(a + q) * d * r)
        w = math.tau / n
        full = K.bez([(cx, cy), P(-.1, .3), P(-.05, .8), P(.02, 1.0), P(w * .45, 1.05), P(w * .80, .86), P(w * .88, .62), P(w * .70, .50), P(w * .5, .25), (cx, cy)], 12)
        fold = K.bez([(cx, cy), P(w * .20, .35), P(w * .45, .62), P(w * .88, .62), P(w * .72, .42), P(w * .6, .22), (cx, cy)], 12)
        m = c.poly([full])
        c.put(m, K.rgb(cols[i]), silk=.4)
        c.shade(m * (np.hypot(c.X - cx, c.Y - cy) / r - .6) * .35)
        c.put(c.poly([fold]), np.clip(K.rgb(cols[i]) * .62 + .30, 0, 1), silk=.4)
        c.put(c.poly([], [full, fold], max(1.0, r * .018)), K.rgb(0xd8e6e4), gold=1)
    d = np.hypot(c.X - cx, c.Y - cy) / r
    c.put(np.clip((.085 - d) * r, 0, 1), K.rgb(0xf3f7f4), gold=1)


def wave(x, y, h, w, s=1):
    """波頭ひとつ。s=巻く向き。戻り値 = 外形, 背の線"""
    f = lambda a, b: (x + s * a * w, y - b * h)
    back = [f(-1.5, 0), f(-.70, .10), f(-.55, .92), f(.18, 1.0)]
    tip = [f(.80, 1.02), f(1.0, .60), f(.62, .50)]
    under = [f(.72, .70), f(.36, .84), f(.20, .60)]
    down = [f(.02, .34), f(.55, .08), f(1.4, 0)]
    return K.bez(back + tip + under + down, 14), K.bez(back + tip, 14)


def sea(c, y0, tall, wide, seed, tones, counts, foam=0xf6ffff, silver=0xd8ecf2):
    """重なる波。奥から手前へ低く明るく"""
    r = np.random.default_rng(seed)
    for k, (tone, n) in enumerate(zip(tones, counts)):
        t = tall * (1 - .24 * k)
        shapes, backs = [], []
        for i in range(n):
            x = (i + r.uniform(.25, .75)) * c.w / n
            q = r.uniform(.65, 1.15)
            a, b = wave(x, y0 + 6, t * q, wide * r.uniform(.85, 1.2) * (1 - .1 * k), 1)
            shapes.append(a)
            backs.append(b)
        shapes.append([(-40, y0 + 8), (-40, y0 - t * .22), (c.w + 40, y0 - t * .22), (c.w + 40, y0 + 8)])
        m = c.poly(shapes)
        c.put(ndimage.gaussian_filter(m, 4) * .4, K.rgb(0x04101e))
        g = K.smooth(y0 - t, y0, c.Y)
        c.put(m, np.clip(K.rgb(tone) * (1.18 - .40 * g)[..., None], 0, 1), glow=.06 + .05 * k, silk=.6)
        inner = []
        for b in backs:                                    # 背に沿う筋
            p = np.array(b)
            c0 = p[-1] * [1, 0] + [0, y0]
            for s in (.86, .72, .58, .44):
                inner.append([tuple(q * s + (c0 * .8 + p[0] * .2) * (1 - s)) for q in p[: int(len(p) * .80)]])
        c.put(m * c.poly([], inner, 1.2) * .75, K.rgb(silver), gold=.5)
        strokes(c, K.closed(shapes[:-1]), 1.7, silver, gold=.9)
        dots = np.zeros((c.h, c.w))
        for b in backs:                                    # 泡の指
            p = np.array(b)
            for j in range(int(len(p) * .55), len(p)):
                for _ in range(2):
                    o = r.normal(0, 5, 2) + (3, 2)
                    rad = r.uniform(1.6, 5.2)
                    X = ((c.X - p[j][0] - o[0]) + c.w / 2) % c.w - c.w / 2 if c.wrap else c.X - p[j][0] - o[0]
                    if abs(p[j][0] - c.w / 2) < c.w:
                        y1, y2 = int(max(0, p[j][1] + o[1] - rad - 2)), int(min(c.h, p[j][1] + o[1] + rad + 2))
                        if y2 > y1:
                            dots[y1:y2] = np.maximum(dots[y1:y2], np.clip(rad + .5 - np.hypot(X[y1:y2], c.Y[y1:y2] - p[j][1] - o[1]), 0, 1))
        c.put(dots, K.rgb(foam), glow=.25, silk=.3)


def seigaiha(c, size, amount):
    row = np.floor(c.Y / (size * .25))
    best, done = np.zeros((c.h, c.w)), np.zeros((c.h, c.w), bool)
    for k in range(4, -1, -1):                             # 手前（下）の輪が上に重なる
        cy = (row + k) * size * .25
        x = (c.X + ((row + k) % 2) * size / 2) % size - size / 2
        d = np.hypot(x, c.Y - cy) / (size / 2)
        m = (d < 1) & (c.Y <= cy) & ~done
        v = np.maximum.reduce([(np.abs(d - e) < .055) * 1.0 for e in (.94, .68, .42)])
        best[m] = v[m]
        done |= m
    c.shade(best * amount - amount * .35)


def bolt(p0, p1, n, amp, seed, w0, w1=0.6):
    """稲妻の帯。折れるたびに少し戻る"""
    r = np.random.default_rng(seed)
    p0, p1 = np.array(p0, float), np.array(p1, float)
    d = p1 - p0
    nrm = np.array([-d[1], d[0]]) / np.hypot(*d)
    mid = [p0]
    for i in range(1, n):
        e = 1 if i % 2 else -1
        mid.append(p0 + d * (i / n + e * .035) + nrm * amp * e * r.uniform(.6, 1.2))
    mid.append(p1)
    mid = np.array(mid)
    w = np.linspace(w0, w1, len(mid))
    L, R = [], []
    for i, q in enumerate(mid):
        a = mid[min(i + 1, len(mid) - 1)] - mid[max(i - 1, 0)]
        m = np.array([-a[1], a[0]]) / max(np.hypot(*a), 1e-6)
        L.append(q + m * w[i])
        R.append(q - m * w[i])
    return L + R[::-1]


def bolts(c, items, fill, metal, glow=.7):
    P = [bolt(*i) for i in items]
    m = c.poly(P)
    c.put(ndimage.gaussian_filter(m, 7) * .55, K.rgb(fill), glow=.35)
    c.put(m, K.rgb(fill), glow=glow, silk=.3)
    strokes(c, K.closed(P), 1.6, metal, gold=1)


def curl_clouds(c, y, seed, n, size, tones, metal):
    """渦を抱いた黒雲。丸を寄せ集め、縁に金、中に渦"""
    r = np.random.default_rng(seed)
    for k, tone in enumerate(tones):
        blobs, arcs = np.full((c.h, c.w), 9e9), []
        for i in range(n):
            cx = (i + r.uniform(.2, .8)) * c.w / n
            for j in range(5):
                x, yy, q = cx + r.normal(0, size * .9), y + k * size * .7 + r.normal(0, size * .28), size * r.uniform(.45, .95)
                X = np.abs(((c.X - x) + c.w / 2) % c.w - c.w / 2) if c.wrap else np.abs(c.X - x)
                blobs = np.minimum(blobs, np.hypot(X, c.Y - yy) - q)
                if j < 3:
                    s = r.choice([-1, 1])
                    arcs.append([(x + s * math.sin(t) * q * (.78 - t * .075), yy - math.cos(t) * q * (.78 - t * .075)) for t in np.linspace(.2, 8.2, 44)])
        m = np.clip(.5 - blobs, 0, 1)
        c.put(ndimage.gaussian_filter(m, 5) * .5, K.rgb(0x05030a))
        c.put(m, np.clip(K.rgb(tone) * (1 + .5 * np.exp(blobs / (size * .3)))[..., None], 0, 1), silk=.35, glow=0)
        c.put(m * c.poly([], arcs, 1.5) * .8, K.rgb(metal), gold=.9)
        c.put(K.smooth(2.0, .8, np.abs(blobs)), K.rgb(metal), gold=1)


def hills(c, y0, tall, seed, tones, metal, pines=True):
    """重なる山なみ。奥は霞み、手前に松"""
    r = np.random.default_rng(seed)
    for k, tone in enumerate(tones):
        base = y0 - tall * (1 - k / len(tones))
        e = np.zeros(c.w)
        x = np.arange(c.w) / c.w * math.tau
        for q in range(1, 7):
            e += math.sin(1.3 * q + k) * np.sin(x * (q + k) + r.uniform(0, 6)) / q ** .8
        ridge = base - tall * .16 * e - tall * .10 * np.abs(np.sin(x * (3 + k) + k))
        d = c.Y - ridge[None]
        m = np.clip(d + .5, 0, 1)
        c.put(ndimage.gaussian_filter(m, 6) * .4, K.rgb(0x0d0a08))
        t = np.clip(d / (tall * .55), 0, 1)
        c.put(m, np.clip(K.rgb(tone) * (1.18 - .30 * t)[..., None], 0, 1), silk=.3)
        for o in (7, 15, 24, 34):                          # 襞の筋
            c.put(m * K.smooth(1.1, .3, np.abs(d - o - 3 * np.sin(c.X / 19 + k))) * (.5 - o / 90), K.rgb(metal), gold=.7)
        c.put(K.smooth(1.7, .6, np.abs(d)), K.rgb(metal), gold=1)
        if pines and k >= len(tones) - 2:
            for i in range(9):
                x0 = r.uniform(0, c.w)
                pine(c, x0, ridge[int(x0)] + 6, r.uniform(16, 26) * (1 + .4 * (k == len(tones) - 1)), metal, r)


def pine(c, x, y, s, metal, r):
    strokes(c, [[(x, y), (x + s * .12, y - s * .7), (x - s * .05, y - s * 1.2)]], s * .13, 0x3a2418)
    for a, b, q in ((-.45, -.75, .55), (.5, -.95, .5), (0, -1.35, .55), (-.2, -1.05, .4)):
        X = (c.X - x - a * s)
        if c.wrap:
            X = (X + c.w / 2) % c.w - c.w / 2
        d = np.hypot(X / (q * s), (c.Y - y - b * s) / (q * s * .52))
        m = np.clip((1 - d) * q * s * .6, 0, 1) * (c.Y < y + b * s + q * s * .25)
        c.put(m, K.rgb(0x2f4a22))
        c.put(m * K.smooth(.75, .95, d), K.rgb(0x86a446), gold=.3)
    del metal, r


def kikkou(c, size, amount):
    """亀甲"""
    best = np.full((c.h, c.w), 9.0)
    h = size * math.sqrt(3)
    for ox, oy in ((0, 0), (size * 1.5, h / 2)):
        X = (c.X + ox) % (size * 3) - size * 1.5
        Y = (c.Y + oy) % h - h / 2
        d = np.maximum(np.abs(Y), np.abs(X) * math.sqrt(3) / 2 + np.abs(Y) / 2)
        best = np.minimum(best, np.abs(d - h / 2 * .93) / size * 6)
        best = np.minimum(best, np.abs(d - h / 2 * .55) / size * 9)
    c.shade((best < .45) * amount - amount * .3)


# ---- 千早 --------------------------------------------------------------------
GOSHIKI = (0x2f8f7e, 0xd9b64a, 0xc44a34, 0xf4f4ec, 0x5a4490)


def chihaya():
    def body(b):
        wind(b, [60, 120, 170, 230, 300, 350], 3)
        willow(b, 15, 11, 330, 90)
        # 背の風車と、散った小さな風車
        kazaguruma(b, 512, 262, 118, 12, GOSHIKI)
        for x, y, r, q in ((190, 300, 40, 40), (836, 296, 40, -20), (330, 392, 26, 5), (696, 388, 26, 50), (84, 214, 24, 30), (944, 214, 24, 0)):
            kazaguruma(b, x, y, r, q, GOSHIKI)
        wind(b, [420, 440, 462, 478], 8, 0xe9fff6, 1.8, .7, (200, 420))

    def sleeve(s):
        wind(s, [40, 90, 140], 5)
        willow(s, 7, 23, 190, 60)
        kazaguruma(s, 330, 118, 48, 20, GOSHIKI)
        kazaguruma(s, 160, 86, 26, 50, GOSHIKI)

    def mo(m):
        wind(m, [70, 110, 150, 190, 215], 9, 0xf2fffa, 1.6, .8, (120, 260))
    return robe(([(0, 0xfbfcf6), (.34, 0xf1f8ef), (.55, 0xc6e6d6), (.74, 0x6fbfa8), (.90, 0x1f7f78), (1, 0x0b4a52)], body),
                ([(0, 0xfcfdf8), (.4, 0xeef7ee), (.7, 0xaadccb), (1, 0x2f9384)], sleeve),
                ([(0, 0xf7faf2), (.4, 0xbfe5d6), (.75, 0x3f9f92), (1, 0x0d4e55)], mo),
                glowing([(0, 0x9fe6cf), (.5, 0xc8f7e4), (1, 0xf2fff6)], lambda u: K.asanoha(u, 32, K.rgb(0xffffff), .4), .35),
                plain(0x0f4a4e, ((0, .1, 0xf4f4ec, 0), (.9, 1, 0xf4f4ec, 0), (.46, .54, 0xd8e6e4, 1)), lambda c: K.uroko(c, 21.33, K.rgb(0xc7d9d6), .8)),
                plain(0xfbfbf4, ((.28, .62, 0xd8482e, 0), (.66, 1, 0x0f4a4e, 0))), (0xd8482e, 0xe8eeec),
                plain(0xf4f7ef, tuple((i / 5, (i + 1) / 5, q, 0) for i, q in enumerate(GOSHIKI))), 0x0f3c44, 0xd8e6e4)


def chihaya_props():
    """上 320 段: 緒が五色（64 段ずつ）。320-448: 鈴（左 512 が胴の丸、右が柄の白木）。448-640: 金具の銀と房"""
    c = K.Cloth(1024, 640, .75)
    for i, q in enumerate(GOSHIKI):
        y = i * 64
        m = ((c.Y >= y) & (c.Y < y + 64)) * 1.0
        c.put(m, K.rgb(q), glow=.06)
        v = (c.Y - y) / 64
        c.shade(m * (np.sin(c.X / 1024 * 60) * .05 + .10 * (np.abs(v - .5) < .30)))
        c.put(m * (K.smooth(.10, .07, v) + K.smooth(.90, .93, v)), K.rgb(0xe6d59a), gold=1)
        d = np.abs(((c.X / 32) % 1) - .5) + np.abs(v - .5) * 1.4
        c.put(m * K.smooth(.05, .02, np.abs(d - .30)) * .75, K.rgb(0xfff6d8), gold=.8)
        c.put(m * (c.X > 960) * (((c.Y % 5) < 2)), K.rgb(0x20302e))
    b = (c.Y >= 320) & (c.Y < 448) & (c.X < 512)
    v = (c.Y - 320) / 128
    n = K.vnoise(1024, 640, 14, 10, 8)
    c.put(b * 1.0, c.ramp(np.clip(.55 + .30 * np.sin(v * math.pi) + .10 * n, 0, 1), [(0, 0x5a3a10), (.4, 0xb98a2e), (.7, 0xecc964), (1, 0xfff6cc)]), gold=1, silk=.05)
    c.put(b * (np.abs(v - .55) < .035), K.rgb(0x6a4614), gold=1)
    c.put(b * (np.abs(v - .49) < .012), K.rgb(0xfff2b8), gold=1)
    c.put(b * (v > .74) * (np.abs(((c.X / 128) % 1) - .5) < .035), K.rgb(0x140c06), gold=0)          # 鈴の口
    c.put(b * (v > .68) * (v < .76) * (np.hypot(((c.X / 128) % 1 - .5) * 128, (v - .72) * 128) < 7), K.rgb(0x140c06), gold=0)
    w = (c.Y >= 320) & (c.Y < 448) & (c.X >= 512)
    c.put(w * 1.0, c.ramp(np.clip(.6 + .25 * K.vnoise(1024, 640, 60, 3, 5) + .15 * n, 0, 1), [(0, 0x9a744a), (.5, 0xdcc096), (1, 0xfbf1d8)]), gold=.05, silk=.05)
    k = c.Y >= 448
    c.put(k * 1.0, c.ramp(np.clip(.6 + .3 * n, 0, 1), [(0, 0x51626a), (.5, 0xb5c6c8), (1, 0xffffff)]), gold=1, silk=.05)
    return (c,)


# ---- 澪 ----------------------------------------------------------------------
def moon(c, x, y, r):
    d = np.hypot(c.X - x, c.Y - y)
    c.put(np.clip(1 - (d - r) / (r * .5), 0, 1) * .35, K.rgb(0x9fd6ec), glow=.15)
    c.put(np.clip(r - d, 0, 1), c.ramp(np.clip(.6 + .35 * K.vnoise(c.w, c.h, 30, 22, 6), 0, 1), [(0, 0xa9c8d8), (.6, 0xe9f6fa), (1, 0xffffff)]), gold=.75, glow=.18)
    m = np.zeros((c.h, c.w))                               # 水に映って横に千切れる
    for k in range(7):
        yy = y + r * (.18 + .13 * k)
        m = np.maximum(m, K.smooth(1.8 + k * .5, .6, np.abs(c.Y - yy - 2.2 * np.sin(c.X / (13 + k) + k))) * (d < r * 1.6))
    c.put(m, K.rgb(0x143a63))


def mio():
    def body(b):
        seigaiha(b, 48, .10)
        moon(b, 512, 210, 92)
        K.clouds(b, 120, 8, 6, spread=34, color=0xb9d3de, thick=8)
        sea(b, 500, 230, 62, 5, (0x123a66, 0x1b5f92, 0x3a96bd, 0x86cfdc), (7, 8, 10, 13))

    def sleeve(s):
        seigaiha(s, 48, .10)
        K.clouds(s, 56, 13, 3, spread=16, color=0xb9d3de, thick=8)
        sea(s, 192, 120, 44, 31, (0x174a7a, 0x2a7dab, 0x7cc8da), (5, 6, 8))

    def mo(m):
        sea(m, 244, 110, 36, 77, (0x1b5f92, 0x3a96bd, 0xa6dfe6), (7, 9, 11))
    dots = lambda c: seigaiha(c, 32, .5)
    return robe(([(0, 0x081426), (.18, 0x0d2342), (.40, 0x143a63), (.62, 0x1d5f8d), (.82, 0x3f9fbf), (1, 0xb5e8ea)], body),
                ([(0, 0x0b1d38), (.3, 0x143a63), (.6, 0x1f6b98), (.85, 0x55b3cb), (1, 0xb9ebec)], sleeve),
                ([(0, 0xeef8fa), (.3, 0xbfe3ec), (.65, 0x4fa6c6), (1, 0x123a66)], mo),
                glowing([(0, 0x2f9fc4), (.5, 0x6fd0e0), (1, 0xd0fbf6)], dots, .45),
                plain(0xe9f2f4, ((0, .1, 0x143a63, 0), (.9, 1, 0x143a63, 0), (.45, .55, 0x24407a, 0)), dots),
                plain(0xf4fafb, ((.28, .62, 0x6fb7d2, 0), (.66, 1, 0x0c1c36, 0))), (0x24407a, 0xe6f2f6),
                plain(0xe9f2f4, ((0, .07, 0x143a63, 0), (.93, 1, 0x143a63, 0)), dots), 0x0a1730, 0xdcebf0, (.62, .30))


def mio_props():
    """0-256: 傘の表（横がひと回り、上が天辺）。256-448: 裏。448-544: 骨と柄の竹・漆。544-640: 糸飾りと銀"""
    c = K.Cloth(1024, 640, .85)
    v = c.Y / 256
    top = c.Y < 256
    t = v + .03 * K.vnoise(1024, 640, 60, 40, 3)
    c.put(top * 1.0, c.ramp(t, [(0, 0x0b1a34), (.34, 0x12305a), (.40, 0x12305a), (.405, 0xf2f8f8), (.62, 0xe2f1f4), (.625, 0x1b5f92), (.85, 0x143a63), (1, 0x0c1c36)]), glow=.04)
    half = K.Cloth(1024, 256, .85, True)                    # 縁に小さな波
    half.col, half.mat = c.col[:256].copy(), c.mat[:256].copy()
    sea(half, 262, 62, 22, 9, (0x2a7dab, 0x86cfdc), (18, 24))
    c.col[:256], c.mat[:256] = half.col, half.mat
    for y, w in ((3, 3), (102, 1.6), (160, 1.6), (252, 2.4)):
        c.put(K.smooth(w, w * .4, np.abs(c.Y - y)), K.rgb(0xe6f2f6), gold=1)
    rib = np.abs(((c.X / 1024 * 28) % 1) - .5)
    c.shade(top * (rib - .25) * .30)
    u = (c.Y >= 256) & (c.Y < 448)
    c.put(u * 1.0, c.ramp((c.Y - 256) / 192, [(0, 0x5fa9c4), (.4, 0xcdeef0), (.7, 0x9cd3de), (1, 0x4f9fc0)]), glow=.22)
    c.put(u * K.smooth(.10, .05, .5 - rib), K.rgb(0x6d4a26))
    c.put(u * (np.abs((c.Y - 256) / 192 - .45) < .02), K.rgb(0xd8482e))
    n = K.vnoise(1024, 640, 60, 4, 5)
    b = (c.Y >= 448) & (c.Y < 544)
    c.put(b * 1.0, c.ramp(np.clip(.55 + .3 * n, 0, 1), [(0, 0x5a3a1c), (.5, 0xb98a4e), (1, 0xf0d8a0)]), gold=.1, silk=.05)
    c.put(b * (c.X > 512), K.rgb(0x0c1424), gold=.45)
    c.put(b * (c.X > 512) * ((c.X / 24 % 1) < .12), K.rgb(0xdcebf0), gold=1)
    k = c.Y >= 544
    c.put(k * 1.0, c.ramp(np.clip(.6 + .3 * n, 0, 1), [(0, 0x51626a), (.5, 0xb5c6d0), (1, 0xffffff)]), gold=1, silk=.05)
    c.put(k * (c.X > 512), K.rgb(0x24407a), gold=0, silk=.4)
    c.shade(k * (c.X > 512) * (((c.X % 7) < 2.4) * -.35))
    return (c,)


# ---- 遠鳴 --------------------------------------------------------------------
def toonari():
    def body(b):
        bolts(b, [((512, 20), (520, 470), 7, 34, 4, 15), ((560, 150), (720, 330), 5, 16, 5, 7), ((476, 220), (330, 400), 5, 16, 6, 7), ((110, 40), (150, 400), 6, 22, 7, 8), ((914, 40), (874, 400), 6, 22, 8, 8)], 0xffe88a, 0xf2c65e)
        curl_clouds(b, 150, 3, 6, 26, (0x251a4a, 0x140d2c), 0xc9a24a)
        curl_clouds(b, 424, 9, 9, 32, (0x35246c, 0x1f1546, 0x0d0820), 0xe2b85a)

    def sleeve(s):
        bolts(s, [((230, 0), (330, 175), 5, 20, 14, 10), ((90, 10), (150, 150), 4, 12, 15, 6), ((420, 0), (440, 150), 4, 12, 16, 6)], 0xffe88a, 0xf2c65e)
        curl_clouds(s, 150, 21, 5, 24, (0x35246c, 0x1f1546), 0xe2b85a)

    def mo(m):
        bolts(m, [((x, 0), (x + 20, 236), 6, 12, 30 + i, 7) for i, x in enumerate((60, 180, 300, 420))], 0xffe88a, 0xf2c65e)
    zig = lambda c: c.put(K.smooth(.16, .10, np.abs((c.Y / c.h - .5) * 2.2 - (np.abs((c.X / 32 % 1) - .5) * 4 - 1) * .6)), K.rgb(0xffe08a), gold=.9, glow=.2)
    return robe(([(0, 0x07050f), (.22, 0x0f0a22), (.48, 0x1c1240), (.72, 0x3a2480), (.90, 0x7a55d8), (1, 0xd8c4ff)], body),
                ([(0, 0x0a0716), (.4, 0x1c1240), (.75, 0x452c96), (1, 0x9a78ee)], sleeve),
                ([(0, 0xf0e4b8), (.25, 0xc9a24a), (.55, 0x3a2480), (1, 0x0d0820)], mo),
                glowing([(0, 0x6a45d8), (.5, 0xa98af6), (1, 0xfff0b0)], zig, .55),
                plain(0xe2b84e, ((0, .1, 0x0d0820, 0), (.9, 1, 0x0d0820, 0)), lambda c: c.put(K.smooth(.16, .10, np.abs((c.Y / c.h - .5) * 2.2 - (np.abs((c.X / 32 % 1) - .5) * 4 - 1) * .6)), K.rgb(0x140d2c), gold=.2)),
                plain(0xf4eecb, ((.28, .62, 0x6a45d8, 0), (.66, 1, 0x0d0820, 0))), (0xe2b84e, 0x140d2c),
                plain(0x140d2c, ((0, .07, 0xe2b84e, .9), (.93, 1, 0xe2b84e, .9)), zig), 0x07050f, 0xf2c65e, (.66, .32))


def toonari_props():
    """左上 512 四方: 太鼓の皮（円）。右上 512x256: 縁の漆と鋲。右 256-384: 桴の木 384-512: 金。下 128 段: 締め緒"""
    c = K.Cloth(1024, 640, .55)
    d = np.hypot(c.X - 256, c.Y - 256) / 250
    an = np.degrees(np.arctan2(c.X - 256, 256 - c.Y))
    n = K.vnoise(1024, 640, 40, 40, 3) * .6 + K.vnoise(1024, 640, 9, 9, 4) * .4
    A = (c.X < 512) & (c.Y < 512)
    c.put(A * 1.0, c.ramp(np.clip(1 - d * .75 + .12 * n, 0, 1), [(0, 0x7a5a34), (.4, 0xcfae78), (1, 0xf6e6bf)]), glow=.10)
    c.put(A * K.smooth(.012, .006, np.abs(d - .80)), K.rgb(0x140d2c))
    c.put(A * K.smooth(.030, .024, np.abs(d - .72)), K.rgb(0x2a1a5c))
    # 皮に描いた、渦と稲妻が互い違いに走る輪
    zig = .50 + .10 * (np.abs(((an / 45) % 1) - .5) * 4 - 1)
    c.put(A * K.smooth(.055, .045, np.abs(d - zig)), K.rgb(0x2a1a5c))
    c.put(A * K.smooth(.022, .014, np.abs(d - zig)), K.rgb(0xf2c65e), gold=1, glow=.3)
    c.put(A * K.smooth(.20, .19, d), K.rgb(0x2a1a5c))
    c.put(A * K.smooth(.13, .12, d), K.rgb(0xf2c65e), gold=1, glow=.3)
    c.put(A * K.smooth(.92, .94, d), K.rgb(0x0d0820), gold=.4)
    c.put(A * (np.hypot((an / 15 % 1 - .5) * 15 * math.pi / 180 * .955 * 250, (d - .955) * 250) < 5), K.rgb(0xf2c65e), gold=1)
    B = (c.X >= 512) & (c.Y < 256)
    c.put(B * 1.0, c.ramp(np.clip(.5 + .4 * n, 0, 1), [(0, 0x0a0618), (.6, 0x231650), (1, 0x5a3fb0)]), gold=.6)
    for y in (18, 238):
        c.put(B * K.smooth(3, 1, np.abs(c.Y - y)), K.rgb(0xf2c65e), gold=1)
    c.put(B * (np.hypot((c.X / 32 % 1 - .5) * 32, c.Y - 44) < 9), K.rgb(0xf2c65e), gold=1)
    c.put(B * (np.hypot((c.X / 32 % 1 - .5) * 32, c.Y - 212) < 9), K.rgb(0xf2c65e), gold=1)
    W = (c.X >= 512) & (c.Y >= 256) & (c.Y < 384)
    c.put(W * 1.0, c.ramp(np.clip(.55 + .3 * K.vnoise(1024, 640, 70, 4, 5), 0, 1), [(0, 0x6a4522), (.5, 0xc79a60), (1, 0xf6dfae)]), gold=.05, silk=.05)
    G = (c.X >= 512) & (c.Y >= 384) & (c.Y < 512)
    c.put(G * 1.0, c.ramp(np.clip(.6 + .3 * n, 0, 1), [(0, 0x5a3a10), (.5, 0xd9a23c), (1, 0xfff2b8)]), gold=1, silk=.05)
    R = c.Y >= 512
    c.put(R * 1.0, K.rgb(0xe2b84e), silk=.2)
    c.shade(R * ((((c.X + c.Y * 1.3) % 14) / 14 - .4) * .8))
    return (c,)


# ---- 磐戸 --------------------------------------------------------------------
def iwato():
    def body(b):
        kikkou(b, 17, .12)
        # 背: 山の端から差す金の光。扉の隙間のように真っ直ぐ
        for i, (x, w, a) in enumerate(((512, 7, 1), (478, 3, .8), (546, 3, .8), (452, 1.6, .6), (572, 1.6, .6))):
            b.put(K.smooth(w, w * .6, np.abs(b.X - x)) * K.smooth(20, 70, b.Y) * a, K.rgb(0xf2cf74), gold=1, glow=.3 if i == 0 else 0)
        d = np.hypot(b.X - 512, b.Y - 250)
        b.put(np.clip(78 - d, 0, 1), b.ramp(np.clip(1 - d / 90, 0, 1), [(0, 0xb9702a), (1, 0xf2cf74)]), gold=.6, glow=.12)
        K.clouds(b, 130, 8, 6, spread=36, color=0xc79a4a, thick=9)
        hills(b, 500, 250, 5, (0x8d7a5a, 0x6f5a3c, 0x51452c, 0x3a4424), 0xd8b25e)

    def sleeve(s):
        kikkou(s, 17, .12)
        K.clouds(s, 50, 13, 3, spread=16, color=0xc79a4a, thick=9)
        hills(s, 192, 120, 31, (0x7a6646, 0x51452c, 0x3a4424), 0xd8b25e)

    def mo(m):
        hills(m, 244, 130, 77, (0x8d7a5a, 0x5e4c32, 0x3a4424), 0xd8b25e)
    rope = lambda c: c.shade((((c.X + c.Y * 1.1) % 22) / 22 - .45) * 1.0)
    return robe(([(0, 0x2a1c12), (.2, 0x4a3220), (.45, 0x7a5330), (.65, 0x9a6f3e), (.85, 0x6a6a34), (1, 0x2f3d1e)], body),
                ([(0, 0x38261a), (.35, 0x634226), (.7, 0x94693a), (1, 0x5c6630)], sleeve),
                ([(0, 0xe6d6ae), (.35, 0xb9945a), (.7, 0x6a5a34), (1, 0x2f3d1e)], mo),
                glowing([(0, 0xb9702a), (.5, 0xdc9a44), (1, 0xf6d88a)], lambda u: kikkou(u, 11, .4), .30),
                plain(0xd9c08a, (), rope), plain(0xefe4c8, ((.28, .62, 0x8d6a34, 0), (.66, 1, 0x2a1c12, 0))), (0xa02a1e, 0xe2c27a),
                plain(0xd9c08a, (), rope), 0x231811, 0xe0b95e, (.80, .10))


def iwato_props():
    """0-512 四方: 扉の石の表。512-1024 x 0-512: 裏の荒い石。下 128 段: 左=割れ口、右=縄・鉄"""
    c = K.Cloth(1024, 640, .05)
    vn = K.vnoise
    n = vn(1024, 640, 60, 60, 3) * .5 + vn(1024, 640, 16, 16, 4) * .35 + vn(1024, 640, 5, 5, 5) * .25
    c.put(np.ones((640, 1024)), c.ramp(np.clip(.52 + .42 * n, 0, 1), [(0, 0x2e2a28), (.35, 0x5e5850), (.65, 0x938b7c), (1, 0xd6cfbc)]), gold=0)
    A = (c.X < 512) & (c.Y < 512)
    h = np.zeros((640, 1024))
    for q, w in ((26, 5), (40, 2.5)):                      # 二重の框
        e = np.minimum.reduce([c.X, 512 - c.X, c.Y, 512 - c.Y])
        h += A * K.smooth(w, w * .5, np.abs(e - q))
    # 彫り: 波のような岩の襞が、扉の合わせ目（右の辺）へ向かって寄る。真ん中に大きな渦
    for i in range(9):
        r = 40 + i * 26
        d = np.hypot(c.X - 512, c.Y - 256) + 10 * np.sin(np.arctan2(c.Y - 256, c.X - 512) * 9 + i * 1.3)
        h += A * K.smooth(3.6, 1.6, np.abs(d - r)) * (r < 210) * (np.minimum(c.X, 512) > 44)
    for i in range(5):
        y = 392 + i * 16
        h += A * K.smooth(3.2, 1.4, np.abs(c.Y - y - 7 * np.sin(c.X / 34 + i * 1.9))) * (c.X > 48) * (np.hypot(c.X - 512, c.Y - 256) > 214)
    h = np.clip(h, 0, 1)
    c.shade(-h * .62)
    c.shade(np.clip(np.roll(h, (2, 2), (0, 1)) - h, 0, 1) * .45)
    sun = A * np.clip(34 - np.hypot(c.X - 512, c.Y - 256), 0, 1)
    c.put(sun, K.rgb(0xe2b452), gold=1, glow=.35)
    crack = np.abs(vn(1024, 640, 120, 120, 17)) + .5 * np.abs(vn(1024, 640, 40, 40, 18))
    c.shade(-K.smooth(.030, .008, crack) * .6)
    side = np.where(c.X < 512, c.X, c.X - 512)
    m = K.smooth(.10, .40, vn(1024, 640, 70, 70, 21) + .5 * vn(1024, 640, 18, 18, 22) + .9 * K.smooth(150, 0, c.Y) - .35 + .5 * K.smooth(80, 0, side))
    moss = c.ramp(np.clip(.5 + .45 * vn(1024, 640, 5, 5, 23) + .25 * vn(1024, 640, 14, 14, 24), 0, 1), [(0, 0x16240e), (.4, 0x3a5a1e), (.75, 0x74942f), (1, 0xbccb62)])
    c.put(m * (c.Y < 512) * (1 - sun), moss, gold=0)
    L = (c.Y >= 512) & (c.X < 512)
    c.shade(L * (.2 + .25 * vn(1024, 640, 30, 9, 31)))
    R = (c.Y >= 512) & (c.X >= 512) & (c.X < 768)
    c.put(R * 1.0, K.rgb(0xd9c08a), silk=.1)
    c.shade(R * ((((c.X + c.Y * 1.1) % 26) / 26 - .45) * 1.1))
    F = (c.Y >= 512) & (c.X >= 768)
    c.put(F * 1.0, c.ramp(np.clip(.5 + .4 * n, 0, 1), [(0, 0x15110f), (.6, 0x3c3532), (1, 0x8a6a4a)]), gold=.45)
    return (c,)


ROBES = {'chihaya': chihaya, 'mio': mio, 'toonari': toonari, 'iwato': iwato}
PROPS = {'chihaya': chihaya_props, 'mio': mio_props, 'toonari': toonari_props, 'iwato': iwato_props}
