"""手引きの挿絵。墨と朱と藍で、箱の体の忍を北斎漫画ふうに描く。"""
import numpy as np
from ink import noise, rng, ss
from screens_scenes import Canvas, SUMI, curve, flame, head, spiral, swell, tail, wave

GUIDE = {}
W, H = 640, 320
SHU, AI, KIN = (0xB2, 0x3A, 0x2A), (0x2C, 0x4C, 0x7C), (0xB8, 0x8A, 0x3C)
CLOTH, SKIN, BAND = np.array([.20, .20, .30]), np.array([.86, .68, .52]), np.array([.80, .75, .63])


def pic(name):
    def deco(fn):
        GUIDE[name] = fn
        return fn
    return deco


def rot(ax, d):
    a = np.radians(d)
    c, s = np.cos(a), np.sin(a)
    return np.array({'x': [[1, 0, 0], [0, c, -s], [0, s, c]], 'y': [[c, 0, s], [0, 1, 0], [-s, 0, c]], 'z': [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[ax], float)


def ninja(c, x, y, s, yaw=35, pitch=0, roll=0, lean=0, look=(0, 0), ra=(0, 0, 0), la=(0, 0, 0), rl=(0, 0, 0), ll=(0, 0, 0), scarf=1, seed=1, a=1., tilt=12, spin=0):
    """足元の中心が (x,y)。手足は (前へ振る, 開く, 曲げ)。正面 z、上 y、本人の右手 -x"""
    view = rot('z', spin) @ rot('x', tilt) @ rot('y', yaw)
    whole = rot('z', roll) @ rot('x', pitch)
    faces = []

    def box(m, o, lo, hi, col, kind=''):
        lo, hi = np.array(lo, float), np.array(hi, float)
        p = lambda i, j, k: np.array([(lo, hi)[i][0], (lo, hi)[j][1], (lo, hi)[k][2]])
        for n, q, tone in (((0, 0, 1), [(0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1)], 1.0), ((0, 0, -1), [(1, 0, 0), (0, 0, 0), (0, 1, 0), (1, 1, 0)], .72),
                           ((1, 0, 0), [(1, 0, 1), (1, 0, 0), (1, 1, 0), (1, 1, 1)], .78), ((-1, 0, 0), [(0, 0, 0), (0, 0, 1), (0, 1, 1), (0, 1, 0)], .86),
                           ((0, 1, 0), [(0, 1, 1), (1, 1, 1), (1, 1, 0), (0, 1, 0)], 1.35), ((0, -1, 0), [(0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1)], .55)):
            nn = view @ whole @ m @ np.array(n, float)
            if nn[2] <= .02:
                continue
            w = [view @ (whole @ (m @ p(*v) + o)) for v in q]
            faces.append((np.mean([v[2] for v in w]) + (.4 if kind else 0), w, np.clip(np.asarray(col) * tone, 0, 1), kind, n))

    up = rot('x', lean)
    hip = np.array([0, 12., 0])
    at = lambda v: hip + up @ np.array(v, float)
    box(up, hip, (-4, 0, -2), (4, 12, 2), CLOTH)
    box(up, hip, (-4.3, 0, -2.3), (4.3, 2, 2.3), np.array(SHU) / 255)
    hm = up @ rot('y', look[0]) @ rot('x', look[1] - lean * .7)
    neck = at((0, 12, 0))
    box(hm, neck, (-4, 0, -4), (4, 8, 4), CLOTH * .9)
    box(hm, neck, (-3.6, 3, 4.02), (3.6, 5.2, 4.1), SKIN, 'eye')
    box(hm, neck, (-4.3, 5.4, -4.3), (4.3, 7.2, 4.3), BAND * .8, 'band')
    for sx, (sw, sp, bend), arm in ((-1, ra, 1), (1, la, 1), (-1, rl, 0), (1, ll, 0)):
        o = at((sx * 6, 10, 0)) if arm else np.array([sx * 2., 12, 0])
        m = (up if arm else np.eye(3)) @ rot('x', -sw) @ rot('z', sx * sp)
        t = 2 if arm else 0
        box(m, o, (-2, t - 6, -2), (2, t, 2), CLOTH * 1.12)
        k = o + m @ np.array([0, t - 6., 0])
        m2 = m @ rot('x', -bend if arm else bend)
        box(m2, k, (-1.95, -6, -1.95), (1.95, .3, 1.95), BAND)
        box(m2, k, (-2, -6.2, -2), (2, -4, 2), SKIN if arm else CLOTH * .8)
    P = lambda v: (x + v[0] * s, y - v[1] * s)
    if scarf:                                           # 朱の襟巻が後ろへ流れる
        n = P(view @ (whole @ (neck + up @ np.array([0, .4, -2.]))))
        d = -scarf
        for i, (l, dy, w) in enumerate(((22, 5, 3.4), (17, -2, 2.6))):
            c.brush(curve(n, (n[0] + d * l * .3 * s, n[1] - (dy + 2) * s * .5), (n[0] + d * l * .65 * s, n[1] - dy * s * .1), (n[0] + d * l * s, n[1] - dy * s)), w * s, SHU, .95 * a, seed + i, .25, lambda q: .5 + .5 * np.sin(np.clip(q * 1.15, 0, 1) * np.pi) ** .5)
    r = rng(seed)
    for _, w, col, kind, n in sorted(faces, key=lambda f: f[0]):
        q = [P(v) for v in w]
        c.poly(q, tuple(col), a, .55)
        g = noise(c.h, c.w, 9, seed + int(r.integers(99)), 3)
        if kind == 'eye':
            mid = lambda u, v: tuple(np.array(q[0]) * (1 - u) * (1 - v) + np.array(q[1]) * u * (1 - v) + np.array(q[2]) * u * v + np.array(q[3]) * (1 - u) * v)
            for u in (.10, .66):
                c.poly([mid(u, .18), mid(u + .24, .18), mid(u + .24, .86), mid(u, .86)], (.10, .08, .12), a, .35)
            continue
        for i in range(4):
            c.brush([q[i], q[(i + 1) % 4]], max(1.3, s * .34), SUMI, .85 * a, seed + i, .35)


def ground(c, y, seed, a=.5):
    c.brush(curve((20, y + 4), (W * .3, y - 2), (W * .65, y + 5), (W - 20, y)), 9, SUMI, a, seed, .9, swell)
    c.wash(W * .5, y + 16, W * .46, 20, (0x5A, 0x52, 0x50), .28, seed)


def speed(c, x0, x1, y0, y1, n, seed, a=.4, col=SUMI):
    r = rng(seed)
    for i in range(n):
        yy = y0 + (y1 - y0) * (i + r.random()) / n
        L = (x1 - x0) * (.35 + .6 * r.random())
        xx = x0 + (x1 - x0 - L) * r.random()
        c.brush([(xx, yy), (xx + L, yy + 3 * (r.random() - .5))], 2 + 4 * r.random(), col, a, i + seed, 1., swell)


def slip(c, x, y, w, h, deg, seed):
    m = rot('z', deg)[:2, :2]
    q = [tuple(np.array([x, y]) + m @ np.array(v)) for v in ((-w / 2, -h / 2), (w / 2, -h / 2), (w / 2, h / 2), (-w / 2, h / 2))]
    c.poly([(a + 4, b + 6) for a, b in q], (.2, .16, .14), .25, 3)
    c.poly(q, (.97, .94, .86), 1, .6)
    for i in range(4):
        c.brush([q[i], q[(i + 1) % 4]], 2.2, SUMI, .8, seed + i, .4)


@pic('start')
def _(c):
    ground(c, 284, 3)
    c.brush(spiral(320, 150, 128, .93, 200, 1, .98, 90), 26, SUMI, .22, 4, 1., lambda s: 1 - s * .5)
    ninja(c, 320, 286, 6.1, 22, lean=6, look=(4, 14), ra=(72, -14, 24), la=(72, -14, 24), rl=(6, 3, 0), ll=(-6, 3, 0), scarf=1, seed=5)
    slip(c, 178, 132, 66, 92, -9, 11)
    slip(c, 470, 126, 66, 92, 8, 21)
    for i, (dx, h) in enumerate(((-12, 34), (0, 52), (12, 30))):
        flame(c, 178 + dx, 168, h, 15, 3, 40 + i, (0xC8, 0x44, 0x22), .95, False)
    for i in range(3):
        c.brush(curve((442, 112 + i * 17), (456, 104 + i * 17), (470, 113 + i * 17), (484, 104 + i * 17), (497, 111 + i * 17)), 7, AI, .9, 50 + i, .3, swell)
    c.drops(26, (440, 160, 505, 260), 6, AI, .7, 1, 4)
    c.drops(26, (140, 60, 220, 130), 7, SHU, .7, 1, 3.4)


@pic('cast')
def _(c):
    ground(c, 288, 6)
    for i in range(9):
        t = i / 9 * 2 * np.pi
        flame(c, 456 + np.cos(t) * 40, 158 + np.sin(t) * 40, 84, 44, -70 + 20 * np.sin(i), 60 + i, (0xD8, 0x62, 0x26) if i % 2 else (0xC0, 0x36, 0x1C), .75, False)
    c.wash(456, 152, 82, 78, (0xE8, 0x92, 0x34), .85, 9, .22)
    c.wash(462, 148, 44, 42, (0xFA, 0xDC, 0x8C), .95, 19, .2)
    c.brush(spiral(458, 152, 74, 1.35, 30, 1, .15, 70), 9, (0x86, 0x20, 0x10), .8, 23, .4, swell)
    speed(c, 214, 372, 126, 190, 7, 12, .5, SHU)
    ninja(c, 168, 290, 6.4, 74, lean=-8, look=(0, -4), ra=(98, 4, 18), la=(84, 0, 30), rl=(-26, 6, 12), ll=(30, 6, 22), scarf=1, seed=9)
    c.drops(60, (330, 60, 620, 290), 8, SHU, .7, 1, 5)


@pic('weave')
def _(c):
    c.wash(320, 176, 190, 130, (0x6A, 0x62, 0x6A), .20, 4)
    ground(c, 292, 8, .4)
    ninja(c, 320, 296, 8.2, 0, lean=2, look=(0, 6), ra=(74, -34, 34), la=(74, -34, 34), rl=(0, 7, 0), ll=(0, 7, 0), scarf=0, seed=13, tilt=8)
    for k, x, y, z in (('子', 86, 196, 0), ('卯', 170, 78, 0), ('辰', 470, 78, 0), ('寅', 554, 196, 1)):
        col = SHU if z else SUMI
        c.brush(spiral(x, y, 46, .95, -80, 1, .98, 60), 9, col, .75, int(x), .8, lambda s: 1 - s * .5)
        c.text(k, x, y, 58, col, .95)
    for x0, y0, x1, y1 in ((110, 146, 134, 112), (222, 58, 418, 58), (508, 112, 530, 146)):
        c.brush(curve((x0, y0), ((x0 + x1) / 2, min(y0, y1) - 10), (x1, y1)), 4, KIN, .85, x0, .7, swell)


@pic('guard')
def _(c):
    ground(c, 288, 11)
    for i, (x, y, r) in enumerate(((150, 206, 74), (206, 250, 58), (92, 246, 60), (150, 150, 46), (214, 176, 40))):
        c.wash(x, y, r, r * .8, (0x8A, 0x84, 0x88), .42, 30 + i, .35)
        c.brush(spiral(x, y, r * .8, .9, 40 * i, 1, .3, 50), 3, SUMI, .4, 80 + i, .8, swell)
    q = [(116, 128), (178, 114), (196, 274), (134, 288)]          # 身代わりの丸太
    c.poly(q, (.52, .35, .22), 1, .8)
    for i in range(6):
        t = i / 5
        c.brush([(116 + 62 * t, 128 - 14 * t), (134 + 62 * t, 288 - 14 * t)], 3 if i % 5 else 5, (0x3A, 0x22, 0x14), .8, 50 + i, .6)
    c.wash(147, 121, 32, 11, (0xE0, 0xC0, 0x90), 1, 5, .05)
    c.brush(spiral(147, 121, 20, 1.6, 0, 1, .2, 40) * [1, .42] + [0, 121 * .58], 2.4, (0x6A, 0x44, 0x26), .9, 7, .3)
    speed(c, 250, 470, 120, 262, 13, 5, .42)
    ninja(c, 500, 250, 5.9, 62, pitch=22, lean=26, look=(-14, -20), ra=(-70, 14, 14), la=(-52, 12, 20), rl=(62, 4, 70), ll=(-34, 4, 46), scarf=1, seed=17)
    for x, y in ((66, 92), (30, 138)):                              # 空を切った手裏剣
        for k in range(4):
            t = np.radians(k * 90 + x)
            c.poly([(x + np.cos(t) * 22, y + np.sin(t) * 22), (x + np.cos(t + .8) * 7, y + np.sin(t + .8) * 7), (x + np.cos(t - .8) * 7, y + np.sin(t - .8) * 7)], (.25, .27, .32), .95, .5)


@pic('clash')
def _(c):
    ground(c, 290, 19)
    ninja(c, 214, 288, 6.3, 66, lean=8, look=(-14, -6), ra=(96, 10, 44), la=(48, 6, 74), rl=(30, 5, 28), ll=(-30, 5, 8), scarf=1.1, seed=41)
    ninja(c, 438, 288, 6.3, -66, lean=-15, look=(12, 8), ra=(150, 22, 20), la=(-24, 34, 30), rl=(-24, 5, 10), ll=(26, 5, 30), scarf=0, seed=47)
    x, y = 326, 146                                                  # 刃と刃のぶつかる所
    for a, b, w in (((254, 214), (352, 96), 7), ((452, 86), (330, 150), 7)):
        c.brush([a, ((a[0] + b[0]) / 2 + 3, (a[1] + b[1]) / 2 - 2), b], w + 4, SUMI, .95, int(a[0]), .1, lambda s: 1 - s * .5)
        c.brush([a, ((a[0] + b[0]) / 2 + 3, (a[1] + b[1]) / 2 - 2), b], w - 2, (0xDD, 0xE2, 0xE6), 1, int(b[0]), .1, lambda s: 1 - s * .4)
    c.brush(curve((404, 44), (330, 34), (262, 92)), 26, (0xF4, 0xF0, 0xE4), .95, 5, .35, swell)
    c.brush(curve((404, 40), (330, 28), (256, 90)), 4, SUMI, .55, 6, .6, swell)
    c.wash(x, y, 46, 40, KIN, .55, 9, .5)
    r = rng(12)
    for i in range(26):                                              # 散る火花
        t = np.radians(360 * i / 26 + 9 * r.random())
        l0, l1 = 14 + 8 * r.random(), 34 + 62 * r.random() ** 1.6
        p0, p1 = np.array([np.cos(t), np.sin(t) * .8]) * l0, np.array([np.cos(t), np.sin(t) * .8]) * l1
        c.brush([(x + p0[0], y + p0[1]), (x + (p0[0] + p1[0]) / 2, y + (p0[1] + p1[1]) / 2 + 2), (x + p1[0], y + p1[1] + l1 * .12)], 5 if i % 3 else 7, SHU if i % 2 else (0xD8, 0x7A, 0x2A), .95, 60 + i, .2, tail)
    for q in (0, 90, 45, 135):
        k = 30 if q % 90 == 0 else 16
        t = np.radians(q + 8)
        c.brush([(x - np.cos(t) * k, y - np.sin(t) * k), (x, y), (x + np.cos(t) * k, y + np.sin(t) * k)], 9, (0xFF, 0xFA, 0xEC), 1, q, .05, swell)
    for xs, d in ((120, -1), (536, 1)):                              # 踏ん張る足の土煙
        for k in range(3):
            c.brush(spiral(xs + d * k * 22, 280 - k * 5, 17 - k * 3, .9, 90, d, .3, 40), 3, SUMI, .4, 90 + k, .8, swell)


@pic('move')
def _(c):
    for i in range(6):                                              # 右の石垣
        for j in range(4):
            x, y = 520 + j * 42 - (i % 2) * 20, 6 + i * 50
            c.poly([(x, y), (x + 38, y + 2), (x + 39, y + 45), (x + 1, y + 46)], (.52, .50, .50), .55, 1.2)
            c.brush([(x, y + 46), (x + 1, y), (x + 38, y + 2)], 3, SUMI, .55, i * 7 + j, .6)
    for i in range(3):
        c.brush(curve((10, 268 + i * 17), (130, 258 + i * 17), (260, 270 + i * 17), (390, 260 + i * 17), (510, 270 + i * 17)), 12 - i * 2, AI, .60 - i * .12, 90 + i, .7, swell)
    c.wash(230, 288, 270, 34, AI, .40, 7)
    for x, h in ((96, 40), (138, 58), (176, 34)):                   # 蹴立てる水しぶき
        c.brush(curve((x + 40, 262), (x + 14, 262 - h * .7), (x - 16, 262 - h)), 11, AI, .7, x, .5, tail)
    c.drops(60, (50, 180, 200, 262), 5, AI, .8, 1, 4.5)
    speed(c, 20, 170, 110, 220, 8, 6, .35)
    ninja(c, 236, 262, 5.3, 74, lean=34, look=(0, -26), ra=(-78, 8, 10), la=(-66, 8, 10), rl=(52, 3, 48), ll=(-46, 3, 34), scarf=1.2, seed=21)
    ninja(c, 506, 176, 4.5, 78, lean=26, look=(0, -20), ra=(-70, 8, 10), la=(-60, 8, 14), rl=(52, 3, 48), ll=(-44, 3, 34), scarf=.0, seed=25, tilt=8, spin=88)
    c.brush(curve((410, 186), (402, 210), (414, 240), (402, 270)), 13, SHU, .95, 26, .25, lambda q: .5 + .5 * np.sin(np.clip(q * 1.15, 0, 1) * np.pi) ** .5)
    r = rng(8)
    for i in range(6):                                              # 駆け上がる筋
        x = 420 + 88 * r.random()
        c.brush([(x, 300), (x + 4, 300 - 40 - 70 * r.random())], 3 + 3 * r.random(), SUMI, .4, 70 + i, 1., swell)


@pic('combo')
def _(c):
    ground(c, 288, 14)
    c.wash(438, 286, 120, 16, AI, .65, 5, .3)
    ninja(c, 438, 288, 5.8, -40, lean=-14, look=(0, -16), ra=(-20, 34, 10), la=(20, 36, 10), rl=(8, 8, 0), ll=(-10, 8, 14), scarf=0, seed=33)
    c.drops(70, (380, 90, 500, 290), 9, AI, .9, 1.4, 5)
    for k, col, w, a in ((0, (0x5A, 0x62, 0xB0), 22, .55), (0, (0x2E, 0x34, 0x78), 11, .95), (0, (0xF4, 0xF2, 0xE4), 4.5, 1.)):
        c.brush([(470, 6), (430, 58), (462, 70), (416, 128), (450, 138), (424, 186)], w, col, a, 3, .15, lambda s: 1 - s * .55)
    for x0, y0, x1, y1 in ((404, 214, 350, 246), (474, 214, 540, 240), (410, 270, 340, 284), (470, 270, 560, 284)):
        c.brush([(x0, y0), ((x0 + x1) / 2, y0 + 6), ((x0 + x1) / 2 - 8, y1 - 8), (x1, y1)], 6, (0x3A, 0x42, 0x8E), .85, x0, .3, tail)
    ninja(c, 150, 290, 5.8, 62, lean=8, look=(0, -8), ra=(150, 6, 8), la=(-24, 14, 30), rl=(-22, 6, 10), ll=(26, 6, 20), scarf=1, seed=35)
    c.wash(438, 24, 150, 34, (0x4A, 0x46, 0x56), .65, 15, .4)
    for x in (360, 420, 480, 520):
        c.brush(spiral(x, 26, 30, 1.1, x, 1, .2, 40), 4, SUMI, .6, x, .6, swell)


@pic('scroll')
def _(c):
    ground(c, 290, 17)
    c.wash(500, 110, 110, 84, KIN, .22, 5)
    # 広げた巻物
    c.poly([(66, 118), (356, 98), (366, 226), (76, 250)], (.2, .16, .14), .25, 6)
    c.poly([(60, 110), (350, 90), (360, 216), (70, 240)], (.95, .90, .78), 1, .8)
    for a, b in (((60, 110), (350, 90)), ((70, 240), (360, 216))):
        c.brush([a, b], 9, SHU, .95, 3, .25)
        c.brush([a, b], 2.4, KIN, .95, 4, .3)
    for x, y in ((64, 174), (355, 153)):
        c.brush([(x - 5, y - 82), (x + 6, y + 84)], 26, (0x7A, 0x1E, 0x1C), 1, int(x), .1)
        c.brush([(x - 10, y - 76), (x + 1, y + 76)], 5, (0xE8, 0x9A, 0x80), .7, int(x) + 1, .4)
        for e in (-1, 1):
            c.brush([(x + e * 7 - 1, y + e * 82), (x + e * 8, y + e * 96)], 15, (0x24, 0x18, 0x18), 1, int(x) + 3, .1)
    c.text('秘', 146, 168, 62, SUMI, .95, 4)
    c.text('伝', 218, 163, 62, SUMI, .95, 4)
    c.text('術', 290, 158, 62, SHU, .95, 4)
    # 箱
    x, y = 446, 176
    c.poly([(x, y), (x + 124, y - 6), (x + 128, y + 108), (x + 4, y + 114)], (.50, .33, .20), 1, .8)
    c.poly([(x - 4, y - 34), (x + 20, y - 84), (x + 134, y - 90), (x + 124, y - 6), (x, y)], (.62, .43, .26), 1, .8)
    c.poly([(x + 10, y - 8), (x + 26, y - 66), (x + 122, y - 71), (x + 116, y - 13)], (.18, .12, .10), 1, .8)
    c.wash(x + 66, y - 22, 52, 30, (0xF6, 0xD8, 0x86), .8, 25, .3)
    for i in range(5):
        c.brush([(x + 2, y + 4 + i * 26), (x + 128, y - 2 + i * 26)], 3, (0x3A, 0x22, 0x14), .75, i, .5)
    c.brush([(x + 60, y - 4), (x + 62, y + 22)], 16, (0x3A, 0x3E, 0x46), 1, 9, .1)
    for i in range(3):
        c.brush([(x + 34 + i * 26, y - 6), (x + 24 + i * 30, y - 54 - i * 7)], 14, (0xEC, 0xDF, 0xC0), 1, 40 + i, .1)
        c.brush([(x + 30 + i * 28, y - 26 - i * 3), (x + 30 + i * 28 + 1, y - 32 - i * 3)], 15, SHU, 1, 50 + i, .1)
    c.drops(40, (430, 40, 620, 150), 4, KIN, .9, 1, 3.4)


def paint(name):
    c = Canvas(H, W)
    GUIDE[name](c)
    a = c.c[..., 3:4]
    rgb = np.where(a > 1e-4, c.c[..., :3] / np.maximum(a, 1e-4), .15)
    return np.dstack([rgb, a[..., 0]])
