"""系統の紋・里の紋・小さな印の図形。すべて 100x100 の箱に自作の線で描く。"""
import math
import numpy as np
from scipy import ndimage as nd
from ink import *

N = 112


def blank(n=N):
    m = np.zeros((n, n, 4))
    m[..., 0] = .5
    return m


def shade(cov, up=.12, down=.16, n=None):
    """左上から光を受けた調子（0.5中心）"""
    h, w = cov.shape
    y, x = np.mgrid[0:h, 0:w] / float(h)
    d = nd.distance_transform_edt(cov > .5) / h
    t = .5 + up * (1 - (x * .4 + y * .6) * 2) + .05 * (noise(h, w, h * .12, 77, 3) - .5)
    t -= down * (1 - ss(0, .045, d)) * (x * .4 + y * .6)
    return np.clip(t, .2, .8)


def layer(m, d, tone=None, rough=.35, seed=1, rot=0, n=N):
    c = fill(d, n, rough=rough, seed=seed, rot=rot)
    over(m, c, shade(c) if tone is None else (shade(c) + tone - .5 if np.isscalar(tone) else tone))
    return c


def dry(m, seed, amt=.5, ang=25, start=.55):
    """塗りの終わり側に筆の掠れを入れる"""
    h, w = m.shape[:2]
    y, x = np.mgrid[0:h, 0:w].astype(float)
    a = math.radians(ang)
    u, v = x * math.cos(a) + y * math.sin(a), -x * math.sin(a) + y * math.cos(a)
    t = noise(h * 2, w * 2, 3.2, seed, 2, aspect=16)
    s = nd.map_coordinates(t, [np.clip(v + h * .6, 0, 2 * h - 1), np.clip(u, 0, 2 * w - 1)], order=1)
    k = amt * ss(start, 1.0, u / (w * (math.cos(a) + math.sin(a))))
    m[..., 3] *= ss(k - .08, k + .05, s + .02)
    return m


def line(m, pts, width, seed, tone=.5, dryv=.35, prof=None, n=N, wob=.10):
    pts = [(x * n / 100, y * n / 100) for x, y in pts]
    c, s = path_stroke(n, n, pts, width * n / 100, seed, dryv, prof or (lambda q: (.35 + .65 * ss(0, .16, q)) * (1 - .72 * ss(.62, 1, q))), wob=wob)
    over(m, c, tone)
    return m


def P(d):
    return parse(d)[0]


def flame(m, dx=0, dy=0, k=1.0):
    def t(d):
        return [[((x - 50) * k + 50 + dx, (y - 50) * k + 50 + dy) for x, y in p] for p in parse(d)]
    layer(m, t("M53 2 C56 20 78 32 82 55 C85 74 73 96 49 97 C26 97 14 80 17 61 C19 49 29 43 30 29 C38 35 42 43 41 52 C50 41 56 22 53 2 Z"), None)
    layer(m, t("M76 14 C75 24 90 32 88 46 C82 41 72 32 76 14 Z M20 24 C22 31 15 36 15 44 C10 38 14 30 20 24 Z"), None)
    layer(m, t("M53 40 C55 54 69 59 68 75 C67 87 58 93 49 93 C38 93 31 85 32 75 C33 66 41 63 42 53 C47 56 49 60 49 64 C54 57 55 49 53 40 Z"), .74, rough=.2)
    layer(m, t("M50 66 C52 73 59 76 58 83 C57 89 53 92 49 92 C44 92 41 88 42 83 C43 78 48 75 50 66 Z"), .92, rough=.1)


def i_katon():
    m = blank()
    flame(m)
    return m


def spiral(cx, cy, r0, r1, a0, a1, n=40):
    return [(cx + (r0 + (r1 - r0) * t) * math.cos(math.radians(a0 + (a1 - a0) * t)),
             cy + (r0 + (r1 - r0) * t) * math.sin(math.radians(a0 + (a1 - a0) * t))) for t in np.linspace(0, 1, n)]


def i_futon():
    m = blank()
    w = lambda q: (.30 + .70 * ss(0, .35, q)) * (1 - .55 * ss(.72, 1, q))
    a = P("M5 40 C24 27 44 45 63 41") + spiral(66, 25, 16, 6, 90, -190)[1:]
    b = P("M3 59 C26 46 48 66 74 58") + spiral(77, 41, 17, 7, 85, -170)[1:]
    c = P("M16 76 C34 66 46 80 58 76") + spiral(60, 87, 11, 5, -95, 150)[1:]
    line(m, b, 12, 5, .56, .25, w)
    line(m, a, 10.5, 8, .68, .25, w)
    line(m, c, 9, 11, .45, .25, w)
    return m


def i_raiton():
    m = blank()
    layer(m, "M62 1 L20 55 L45 53 L31 99 L82 38 L56 40 L80 1 Z", None, rough=.25)
    layer(m, "M62 1 L20 55 L45 53 L31 99 L50 46 L33 48 Z", .74, rough=.15)
    layer(m, "M12 20 L24 10 L20 24 L30 22 L14 40 L18 27 L8 30 Z M80 62 L92 54 L88 66 L97 65 L80 86 L85 73 L75 76 Z", .62, rough=.2)
    return m


def i_doton():
    m = blank()
    layer(m, "M2 88 L22 48 L33 56 L52 14 L68 40 L76 34 L98 88 Z", None, rough=.6)
    layer(m, "M52 14 L68 40 L60 52 L70 70 L62 88 L98 88 L76 34 L68 40 Z", .30, rough=.5)
    layer(m, "M52 14 L42 40 L50 50 L44 70 L36 60 L33 56 Z M22 48 L16 66 L24 74 L12 88 L2 88 Z", .70, rough=.4)
    line(m, [(3, 94), (40, 92), (97, 95)], 7, 4, .42, .5)
    return m


def i_suiton():
    m = blank()
    layer(m, "M51 2 C60 24 84 42 84 66 C84 85 69 98 50 98 C31 98 16 85 16 66 C16 42 42 24 51 2 Z", None, rough=.2)
    c = fill("M17 62 C30 52 38 72 52 66 C64 60 58 48 48 52 C58 38 78 48 84 68 C82 86 69 98 50 98 C31 98 16 85 17 62 Z", N, rough=.2)
    over(m, c * m[..., 3], .32)
    line(m, P("M20 63 C31 54 38 73 52 67 C64 61 59 47 48 52"), 6, 3, .93, .1)
    layer(m, "M42 26 C34 36 28 44 26 53 C32 46 40 38 42 26 Z", .92, rough=.1)
    return m


def i_kuchiyose():
    """獣の足跡"""
    m = blank()
    layer(m, "M50 47 C66 47 80 64 80 77 C80 88 71 92 63 89 C55 86 45 86 37 89 C29 92 20 88 20 77 C20 64 34 47 50 47 Z", None)
    for x, y, a, s in ((14, 47, -22, .9), (35, 26, -7, 1.08), (65, 26, 7, 1.08), (86, 47, 22, .9)):
        t = np.linspace(0, 2 * np.pi, 30)
        c, sn = math.cos(math.radians(a)), math.sin(math.radians(a))
        e = [(x + (9.5 * s * math.cos(q)) * c - (13.5 * s * math.sin(q)) * sn, y + (9.5 * s * math.cos(q)) * sn + (13.5 * s * math.sin(q)) * c) for q in t]
        layer(m, [e], None)
        k = [(-3.6, -14.5), (0, -25), (3.6, -14.5)]
        layer(m, [[(x + (px * c - py * sn) * s, y + (px * sn + py * c) * s) for px, py in k]], .74, rough=.1)
    layer(m, "M38 60 C44 54 56 54 62 60 C56 59 44 59 38 60 Z", .86, rough=.1)
    return m


def i_mokuton():
    m = blank()
    line(m, P("M50 98 C48 80 53 66 50 46"), 9, 3, .34, .2, lambda q: 1 - .45 * q)
    layer(m, "M50 52 C46 26 28 10 4 12 C6 38 24 54 50 52 Z", None, rough=.3)
    layer(m, "M52 46 C54 20 74 4 97 5 C96 30 78 48 52 46 Z", .60, rough=.3)
    layer(m, "M50 52 C46 26 28 10 4 12 C24 22 38 34 50 52 Z", .30, rough=.1)
    layer(m, "M52 46 C60 28 78 14 97 5 C96 30 78 48 52 46 Z", .44, rough=.1)
    line(m, [(48, 50), (30, 28), (10, 15)], 3.2, 6, .84, .1)
    line(m, [(54, 44), (70, 26), (92, 9)], 3.2, 7, .88, .1)
    layer(m, "M50 78 C58 66 72 64 82 70 C76 82 62 86 50 80 Z", .52, rough=.3)
    return m


def i_taijutsu():
    """正面へ突き出した拳"""
    m = blank()
    def rr(x, y, w, h, r):
        pts = []
        for cx, cy, a in ((x + w - r, y + r, -90), (x + w - r, y + h - r, 0), (x + r, y + h - r, 90), (x + r, y + r, 180)):
            pts += [(cx + r * math.cos(math.radians(a + q)), cy + r * math.sin(math.radians(a + q))) for q in range(0, 91, 15)]
        return [pts]
    layer(m, "M22 62 L80 62 L74 97 L30 97 Z", .32, rough=.3)
    for i, (x, y, h) in enumerate(((12, 20, 40), (31.5, 13, 45), (51, 14, 44), (70.5, 21, 38))):
        layer(m, rr(x, y, 18, h, 8), .52 + (.05 if i in (1, 2) else 0), rough=.3, seed=i)
        layer(m, rr(x + 3.5, y + 3, 9, 7, 3.4), .80, rough=.1)
    layer(m, "M12 50 C20 45 50 47 63 52 C71 56 70 67 61 68 C48 70 38 68 30 72 C18 72 10 62 12 50 Z", .62, rough=.3)
    layer(m, "M14 52 C24 48 48 50 60 54 C48 55 26 54 14 56 Z", .85, rough=.1)
    for y in (77, 85, 93):
        line(m, [(29, y + 2), (52, y - 2), (77, y)], 4.4, y, .80, .2)
    return m


def i_eiton():
    """三日月と、そこから剥がれ落ちる影"""
    m = blank()
    layer(m, "M66 4 C36 2 10 24 10 52 C10 80 34 98 60 96 C76 95 88 86 94 74 C78 84 48 78 42 54 C37 34 46 14 66 4 Z", None, rough=.4)
    layer(m, "M66 4 C36 2 10 24 10 52 C10 62 13 70 18 78 C14 50 28 18 66 4 Z", .76, rough=.2)
    layer(m, "M58 30 C70 24 84 30 94 22 C90 36 76 38 66 40 C78 44 88 42 97 44 C86 54 68 52 58 48 C52 42 52 34 58 30 Z", .40, rough=.6)
    layer(m, "M64 58 C72 56 80 60 88 57 C82 66 72 67 64 65 Z", .48, rough=.4)
    return m


def i_hyoton():
    m = blank()
    flat = lambda q: np.ones_like(q)
    for k in range(6):
        a = math.radians(60 * k - 90)
        ux, uy = math.cos(a), math.sin(a)
        line(m, [(50, 50), (50 + 46 * ux, 50 + 46 * uy)], 8.2, k + 2, .52, .0, lambda q: 1 - .55 * ss(.5, 1, q), wob=.05)
        for r, L in ((22, 15), (34, 10)):
            for s in (-1, 1):
                b = a + s * math.radians(58)
                line(m, [(50 + r * ux, 50 + r * uy), (50 + r * ux + L * math.cos(b), 50 + r * uy + L * math.sin(b))], 6.0, k * 7 + r, .60, .0,
                     lambda q: 1 - .5 * q, wob=.05)
    hexa = [[(50 + 13 * math.cos(math.radians(60 * k)), 50 + 13 * math.sin(math.radians(60 * k))) for k in range(6)]]
    layer(m, hexa, .80, rough=.1)
    for k in range(6):
        a = math.radians(60 * k - 90)
        line(m, [(50 + 8 * math.cos(a), 50 + 8 * math.sin(a)), (50 + 36 * math.cos(a), 50 + 36 * math.sin(a))], 2.6, k, .97, .0, flat, wob=.0)
    return m


def i_saton():
    """砂時計"""
    m = blank()
    layer(m, "M24 13 C24 34 42 42 46 50 C42 58 24 66 24 87 L76 87 C76 66 58 58 54 50 C58 42 76 34 76 13 Z", .26, rough=.2)
    layer(m, "M31 28 C40 24 58 31 69 26 C66 37 55 43 51 49 L51 70 C60 72 70 78 71 86 L29 86 C30 78 40 72 49 70 L49 49 C45 43 34 37 31 28 Z", .66, rough=.3)
    layer(m, "M36 80 C42 74 47 72 50 71 C47 77 42 82 34 85 Z M34 29 C40 26 48 28 54 29 C48 32 40 32 34 29 Z", .92, rough=.1)
    for y in (3, 86):
        layer(m, [[(14, y), (86, y), (86, y + 11), (14, y + 11)]], .52, rough=.4, seed=y)
        layer(m, [[(16, y + 1), (84, y + 1), (84, y + 4), (16, y + 4)]], .78, rough=.2, seed=y)
    line(m, P("M20 14 C20 34 38 42 41 50 C38 58 20 66 20 86"), 4.4, 5, .60, .1, lambda q: np.ones_like(q))
    line(m, P("M80 14 C80 34 62 42 59 50 C62 58 80 66 80 86"), 4.4, 6, .44, .1, lambda q: np.ones_like(q))
    return m


def i_fuuin():
    """封じ札"""
    m = blank()
    layer(m, "M29 10 L45 4 L55 10 L71 4 L74 90 L64 96 L50 90 L36 97 L26 91 Z", .80, rough=.5)
    layer(m, "M26 91 L27 60 L74 58 L74 90 L64 96 L50 90 L36 97 Z", .64, rough=.4)
    line(m, [(37, 23), (63, 21)], 6, 2, .20, .1)
    line(m, [(50, 14), (50, 50)], 6, 3, .20, .1)
    line(m, [(35, 36), (65, 34)], 6, 4, .20, .1)
    line(m, P("M40 46 C35 60 40 74 50 76 C62 77 66 64 59 57 C52 52 45 58 48 66"), 6, 5, .16, .1)
    line(m, [(50, 80), (50, 90)], 5, 6, .24, .1)
    line(m, P("M6 34 C16 28 24 36 30 32"), 6, 9, .46, .3)
    line(m, P("M94 62 C84 68 78 60 70 64"), 6, 10, .46, .3)
    return m


def i_yoton():
    """噴き上がる熔岩"""
    m = blank()
    layer(m, "M4 96 C18 82 28 66 35 48 C42 54 58 54 65 48 C72 66 82 82 96 96 Z", .30, rough=.7)
    layer(m, "M35 48 C42 54 58 54 65 48 C67 54 70 59 72 63 C68 62 66 68 67 76 C67 82 62 81 61 74 C60 66 56 64 54 72 C53 86 52 93 48 92 C43 90 47 76 43 68 C40 62 37 68 36 76 C34 81 30 78 31 72 C32 64 30 62 29 62 C32 57 33 53 35 48 Z", .62, rough=.3)
    layer(m, "M39 46 C40 34 34 26 38 12 C42 18 44 22 46 24 C46 14 50 8 54 2 C55 12 58 18 57 26 C60 22 62 18 66 14 C66 28 60 34 61 46 C56 51 44 51 39 46 Z", .58, rough=.3)
    layer(m, "M44 45 C45 38 43 33 45 28 C48 32 49 30 51 24 C53 32 55 38 55 45 C52 48 47 48 44 45 Z", .94, rough=.1)
    for x, y, r in ((20, 34, 5.5), (80, 30, 6), (28, 16, 3.6), (76, 12, 3.8), (88, 50, 3.6), (11, 54, 3.4)):
        layer(m, [[(x + r * math.cos(q), y + r * 1.2 * math.sin(q)) for q in np.linspace(0, 6.28, 16)]], .66, rough=.4, seed=int(x))
    return m


def star4(R, r, w, a0=0.0):
    p = []
    for k in range(4):
        a = math.radians(90 * k + a0)
        p.append((50 + R * math.cos(a), 50 + R * math.sin(a)))
        b = a + math.radians(45)
        p.append((50 + r * math.cos(b), 50 + r * math.sin(b)))
    return p


def i_ninpo():
    """四方手裏剣"""
    m = blank()
    t = np.linspace(0, 2 * np.pi, 40)
    hole = [(50 + 8.5 * math.cos(q), 50 + 8.5 * math.sin(q)) for q in t]
    base = star4(49, 17, 0, -90)
    layer(m, [base, hole], .50, rough=.15)
    for k in range(4):                                    # 刃ごとに片面を影にして立体に見せる
        a = math.radians(90 * k - 90)
        tip = (50 + 49 * math.cos(a), 50 + 49 * math.sin(a))
        b = a - math.radians(45)
        side = (50 + 17 * math.cos(b), 50 + 17 * math.sin(b))
        inn = (50 + 9 * math.cos(a), 50 + 9 * math.sin(a))
        inn2 = (50 + 9 * math.cos(b), 50 + 9 * math.sin(b))
        layer(m, [[tip, side, inn2, inn]], (.88, .80, .30, .66)[k], rough=.05)
        b = a + math.radians(45)
        side = (50 + 17 * math.cos(b), 50 + 17 * math.sin(b))
        inn2 = (50 + 9 * math.cos(b), 50 + 9 * math.sin(b))
        layer(m, [[tip, side, inn2, inn]], (.42, .26, .52, .34)[k], rough=.05)
    ring = [[(50 + 13 * math.cos(q), 50 + 13 * math.sin(q)) for q in t], hole]
    layer(m, ring, .62, rough=.1)
    m[..., 3] *= 1 - fill([hole], N, rough=.0)
    return m


def i_doujutsu():
    """花弁の虹彩を持つ瞳"""
    m = blank()
    layer(m, "M2 54 C18 28 36 19 52 19 C70 19 86 32 98 48 C86 70 68 81 50 81 C32 81 14 72 2 54 Z", .90, rough=.3)
    t = np.linspace(0, 2 * np.pi, 48)
    layer(m, [[(50 + 25 * math.cos(q), 50 + 25 * math.sin(q)) for q in t]], .30, rough=.1)
    for k in range(6):
        a = math.radians(60 * k + 30)
        p = [(50 + 14.5 * math.cos(a) + (8.2 * math.cos(q)) * math.cos(a) - (5.2 * math.sin(q)) * math.sin(a),
              50 + 14.5 * math.sin(a) + (8.2 * math.cos(q)) * math.sin(a) + (5.2 * math.sin(q)) * math.cos(a)) for q in t]
        layer(m, [p], .62, rough=.1, seed=k)
    layer(m, [[(50 + 7.5 * math.cos(q), 50 + 7.5 * math.sin(q)) for q in t]], .06, rough=.1)
    layer(m, [[(41 + 5 * math.cos(q), 39 + 4 * math.sin(q)) for q in t]], 1.1, rough=.05)
    line(m, P("M1 55 C18 26 36 17 52 17 C70 17 88 30 99 47"), 10, 4, .34, .15, lambda q: .30 + .7 * np.sin(np.clip(q, 0, 1) * 3.14) ** .6)
    line(m, P("M8 62 C24 80 40 84 52 84 C68 84 82 74 92 62"), 4.5, 6, .40, .4)
    for x, y, x2, y2 in ((18, 30, 9, 18), (34, 20, 28, 7), (70, 21, 77, 8), (86, 32, 95, 21)):
        line(m, [(x, y), (x2, y2)], 6, x, .36, .1, lambda q: 1 - .8 * q)
    return m


def i_hiden():
    """結び文。人に見せない文を、細く折って結んだ形"""
    m = blank()
    layer(m, "M4 10 L22 2 C31 18 41 31 53 40 L41 53 C25 42 12 28 4 10 Z", .56, rough=.25, seed=3)            # 左上の端
    layer(m, "M96 8 L79 1 C70 17 58 31 43 43 L55 55 C73 43 88 27 96 8 Z", .74, rough=.25, seed=5)           # 右上の端
    layer(m, "M12 50 C22 38 36 32 50 32 C66 32 80 39 89 51 C79 64 66 71 50 71 C34 71 21 63 12 50 Z", .84, rough=.2, seed=7)
    layer(m, "M12 50 C24 54 36 60 47 71 C33 71 21 63 12 50 Z", .34, rough=.1, seed=2)                       # 折り返しの影
    layer(m, "M89 51 C76 53 64 59 54 71 C67 70 80 63 89 51 Z", .46, rough=.1, seed=4)
    layer(m, "M35 34 C44 43 57 48 71 37 C62 58 40 60 35 34 Z", .30, rough=.1, seed=6)                       # 結び目の奥
    layer(m, "M40 66 L50 58 L61 66 L69 97 L51 88 L33 97 Z", .62, rough=.25, seed=9)                         # 下へ抜けた端
    layer(m, "M50 58 L61 66 L69 97 L51 88 Z", .42, rough=.1, seed=11)
    line(m, [(24, 47), (38, 41), (52, 40)], 3.4, 8, .52, .3)
    line(m, [(9, 12), (22, 27), (36, 40)], 2.6, 9, .74, .3)
    line(m, [(90, 11), (78, 26), (64, 38)], 2.6, 10, .92, .3)
    return m


def i_kenjutsu():
    """抜き身の一振り。反りのある刀身、丸い鍔、菱に巻いた柄"""
    m = blank()
    layer(m, "M36 62 C52 48 72 30 96 3 C95 24 78 46 44 71 Z", .62, rough=.18)
    layer(m, "M37 64 C54 52 74 34 96 3 C86 30 70 48 41 68 Z", .90, rough=.08)
    layer(m, "M24 60 C22 52 28 46 35 50 L52 68 C56 75 50 82 42 79 Z", .36, rough=.25)
    layer(m, "M30 58 C30 55 32 54 35 56 L47 69 C48 72 46 74 43 73 Z", .80, rough=.1)
    layer(m, "M30 66 L39 75 L15 98 L5 88 Z", .44, rough=.25)
    for q in range(3):
        x, y = 28 - q * 7.6, 72 + q * 7.4
        layer(m, f"M{x} {y - 3.6} L{x + 4.4} {y + .6} L{x} {y + 4.6} L{x - 4.2} {y + .4} Z", .84, rough=.1)
    line(m, [(12, 22), (30, 17), (52, 20)], 2.6, 4, .50, .3)
    line(m, [(62, 92), (78, 84), (92, 70)], 2.6, 5, .50, .3)
    return m


SCHOOLS = {k: globals()['i_' + k] for k in
           'katon futon raiton doton suiton kuchiyose mokuton taijutsu eiton hyoton saton fuuin yoton ninpo doujutsu kenjutsu hiden'.split()}

# ------------------------------------------------------------------ 里の紋（192px）

CN = 192


def ringd(r0, r1):
    t = np.linspace(0, 2 * np.pi, 90)
    return [[(50 + r0 * math.cos(q), 50 + r0 * math.sin(q)) for q in t], [(50 + r1 * math.cos(q), 50 + r1 * math.sin(q)) for q in t]]


def crest(name):
    m = blank(CN)
    L = lambda d, tone=None, **k: layer(m, d, tone, rough=.22, n=CN, **k)
    if name == 'homura':                                  # 提灯に炎
        L("M50 1 C52 9 60 12 60 20 L40 20 C40 14 49 11 50 1 Z")
        L("M30 20 L70 20 L70 27 L30 27 Z M30 80 L70 80 L70 87 L30 87 Z")
        L("M30 30 C14 38 14 69 30 77 L70 77 C86 69 86 38 70 30 Z M52 35 C54 44 66 49 66 60 C66 69 59 73 50 73 C41 73 34 69 35 60 C36 53 42 51 43 45 C46 48 48 50 48 53 C52 48 53 42 52 35 Z")
        L("M46 89 L54 89 L53 99 L47 99 Z M36 89 L40 89 L39 95 L37 95 Z M60 89 L64 89 L63 95 L61 95 Z")
        L("M50 56 C52 61 57 62 56 67 C55 71 45 71 44 67 C44 63 49 62 50 56 Z")
    elif name == 'hayate':                                # 三枚羽の風車
        for k in range(3):
            L("M50 47 C40 34 40 14 56 3 C74 -2 88 12 86 28 C76 20 64 24 60 34 C58 40 55 44 53 48 Z", rot=120 * k, seed=k + 1)
        L([ringd(8.5, 3.5)[0], ringd(8.5, 3.5)[1]])
    elif name == 'ikazuchi':                              # 菱に稲妻
        L("M50 1 L99 50 L50 99 L1 50 Z M50 13 L87 50 L50 87 L13 50 Z")
        L("M57 17 L30 53 L46 52 L39 82 L71 44 L54 45 L64 25 Z")
    elif name == 'iwao':                                  # 亀甲に山
        h = lambda r: [(50 + r * math.cos(math.radians(60 * k - 90)), 50 + r * math.sin(math.radians(60 * k - 90))) for k in range(6)]
        L([h(49), h(40)])
        L("M20 66 L36 40 L43 49 L54 28 L80 66 Z M54 38 L47 52 L53 57 L48 62 L70 62 Z")
        L("M22 70 L78 70 L76 75 L24 75 Z")
    elif name == 'mio':                                   # 波に澪標
        L("M46.5 1 L53.5 1 L53.5 60 L46.5 60 Z")
        L("M22 44 L72 9 L78 15 L28 50 Z M78 44 L28 9 L22 15 L72 50 Z")
        L("M43 1 L57 1 L57 7 L43 7 Z", .62)
        for i, (y, r) in enumerate(((56, 0), (72, 1), (88, 2))):
            line(m, P(f"M3 {y + 6} C13 {y - 12} 23 {y - 10} 27 {y + 1} C31 {y + 11} 42 {y + 9} 50 {y - 3} C57 {y - 12} 68 {y - 9} 72 {y + 1} C77 {y + 10} 88 {y + 8} 97 {y - 6}"),
                 8.2 - i * .7, i + 3, .5, .15, lambda q: .55 + .45 * np.sin(np.clip(q, 0, 1) * 3.14), n=CN)
    return m


CRESTS = 'homura hayate ikazuchi iwao mio'.split()
