"""忍術絵巻の下絵。系統ごとに1場面、薄墨と顔料1色で描く（文字が乗るので中ほどは淡く、見せ場は下と左右に置く）。"""
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy import ndimage as nd
from ink import noise, norm, rng, ss, stroke_field, path_field, splash

W, H = 1024, 384
SUMI = (0x2A, 0x26, 0x30)
FUDE = None                                             # screens.py が筆文字フォントの場所を入れる
SCENES = {}


def scene(name):
    def deco(fn):
        SCENES[name] = fn
        return fn
    return deco


class Canvas:
    """RGBA(乗算済み)に重ね塗りする紙"""
    def __init__(self, h=H, w=W):
        self.h, self.w = h, w
        self.c = np.zeros((h, w, 4))
        self.y, self.x = np.mgrid[0:h, 0:w].astype(float)

    def lay(self, a, col, box=None):
        a = np.clip(a, 0, 1)
        c = np.array(col) / 255. if max(np.ravel(col)) > 1 else np.asarray(col, float)
        t = self.c if box is None else self.c[box[0]:box[1], box[2]:box[3]]
        t[..., :3] = t[..., :3] * (1 - a[..., None]) + c * a[..., None]
        t[..., 3] = t[..., 3] * (1 - a) + a

    def cut(self, keep):
        self.c *= np.clip(keep, 0, 1)[..., None]

    def brush(self, pts, width, col=SUMI, a=.5, seed=1, dry=.4, prof=None, soft=0):
        """筆の一画。pts=折れ線、prof(s)=太さの変化"""
        p = np.asarray(pts, float)
        m = width + soft * 3 + 4
        x0, x1 = int(max(0, p[:, 0].min() - m)), int(min(self.w, p[:, 0].max() + m))
        y0, y1 = int(max(0, p[:, 1].min() - m)), int(min(self.h, p[:, 1].max() + m))
        if x1 - x0 < 3 or y1 - y0 < 3:
            return
        d, s, side, ln = path_field(y1 - y0, x1 - x0, p - [x0, y0])
        k = prof(s) if prof else 1.0
        v = d * side / (width / 2 * np.maximum(k, 1e-3))
        c = stroke_field(np.clip(s, .02, .98), v, max(ln, 1), width, seed, dry, taper=(0, 0))
        if soft:
            c = nd.gaussian_filter(c, soft)
        self.lay(c * a, col, (y0, y1, x0, x1))

    def poly(self, pts, col, a, soft=.8):
        im = Image.new('L', (self.w * 2, self.h * 2))
        ImageDraw.Draw(im).polygon([(x * 2, y * 2) for x, y in pts], fill=255)
        c = np.asarray(im, float).reshape(self.h, 2, self.w, 2).mean((1, 3)) / 255
        self.lay(nd.gaussian_filter(c, soft) * a, col)
        return c

    def ridge(self, base, amp, cell, seed, col=SUMI, a=.4, fade=90, crisp=.35, tex=.5):
        """遠山。稜線は濃く、裾は霧に溶ける"""
        n = noise(2, self.w, cell, seed, 5)[0]
        r = base - (n - .5) * 2 * amp
        d = self.y - r[None]
        t = noise(self.h, self.w, 22, seed + 7, 4, aspect=.6)
        body = ss(-1.2, 1.2, d) * np.exp(-np.maximum(d, 0) / fade) * (1 - tex + tex * 1.4 * t)
        line = np.exp(-(np.maximum(d, 0) / 2.6)) * ss(-1.2, .8, d) * crisp * (.5 + noise(2, self.w, 30, seed + 9, 3)[0][None])
        self.lay(body * a + line * a, col)
        return r

    def wash(self, cx, cy, rx, ry, col=SUMI, a=.3, seed=1, rag=.6):
        n = noise(self.h, self.w, 46, seed, 4)
        r = np.hypot((self.x - cx) / rx, (self.y - cy) / ry) + (n - .5) * rag * 2
        edge = np.exp(-((r - .92) / .05) ** 2) * .35
        self.lay((ss(1.0, .55, r) * (.7 + .3 * n) + edge * (r < 1.05)) * a, col)

    def drops(self, n, box, seed, col=SUMI, a=.5, r0=1, r1=4):
        r = rng(seed)
        im = Image.new('L', (self.w * 2, self.h * 2))
        d = ImageDraw.Draw(im)
        for _ in range(n):
            x, y = box[0] + r.random() * (box[2] - box[0]), box[1] + r.random() * (box[3] - box[1])
            k = r0 + (r1 - r0) * r.random() ** 3
            d.ellipse([(x - k) * 2, (y - k) * 2, (x + k) * 2, (y + k) * 2], fill=int(120 + 135 * r.random()))
        self.lay(np.asarray(im, float).reshape(self.h, 2, self.w, 2).mean((1, 3)) / 255 * a, col)

    def splat(self, cx, cy, size, seed, col=SUMI, a=.5):
        n = int(size)
        b, _, _ = splash(n, seed)
        x0, y0 = int(cx - n / 2), int(cy - n / 2)
        X0, Y0, X1, Y1 = max(0, x0), max(0, y0), min(self.w, x0 + n), min(self.h, y0 + n)
        if X1 > X0 and Y1 > Y0:
            self.lay(b[Y0 - y0:Y1 - y0, X0 - x0:X1 - x0] * a, col, (Y0, Y1, X0, X1))

    def text(self, s, cx, cy, size, col=SUMI, a=.5, rot=0):
        f = ImageFont.truetype(FUDE, size * 2)
        im = Image.new('L', (size * 4, size * 4))
        ImageDraw.Draw(im).text((size * 2, size * 2), s, font=f, fill=255, anchor='mm')
        im = im.rotate(rot, Image.BICUBIC).resize((size * 2, size * 2), Image.LANCZOS)
        b = np.asarray(im, float) / 255
        n = size * 2
        x0, y0 = int(cx - size), int(cy - size)
        X0, Y0, X1, Y1 = max(0, x0), max(0, y0), min(self.w, x0 + n), min(self.h, y0 + n)
        if X1 > X0 and Y1 > Y0:
            self.lay(b[Y0 - y0:Y1 - y0, X0 - x0:X1 - x0] * a, col, (Y0, Y1, X0, X1))


def curve(*p, n=40):
    """制御点を通るなめらかな線 (Catmull-Rom)"""
    p = np.asarray(p, float)
    q = np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]])
    out = []
    per = max(6, n // (len(p) - 1))
    for i in range(len(p) - 1):
        a, b, c, d = q[i:i + 4]
        t = np.linspace(0, 1, per, endpoint=False)[:, None]
        out.append(.5 * ((2 * b) + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t ** 2 + (3 * b - a - 3 * c + d) * t ** 3))
    return np.vstack(out + [p[-1:]])


def spiral(cx, cy, r, turns, start=0., flip=1, r1=.1, n=46):
    t = np.linspace(0, 1, n)
    a = np.radians(start) + flip * t * turns * 2 * np.pi
    k = r * (1 - t) ** .8 + r * r1 * t
    return np.stack([cx + np.cos(a) * k, cy + np.sin(a) * k], 1)


swell = lambda s: np.sin(np.clip(s, 0, 1) * np.pi) ** .6 * .9 + .1
tail = lambda s: (1 - s) ** .7 * .92 + .08
head = lambda s: np.clip(s * 6, .15, 1) * (1 - s * .75)


# ------------------------------------------------------------------ 五行

def flame(c, x, y, h, w, lean, seed, col, a, line=True):
    """絵巻の炎。根元が太く、先で巻き返す舌"""
    p = curve((x, y), (x + lean * .15 - w * .22, y - h * .30), (x + lean * .55 + w * .24, y - h * .62), (x + lean * 1.0 - w * .10, y - h * .88), (x + lean * 1.35 + w * .22, y - h))
    c.brush(p, w, col, a, seed, .25, lambda s: (1 - s) ** .85 * (1 + .25 * np.sin(s * 7)) + .03, .7)
    if line:
        off = np.array([w * .30, 0])
        c.brush(p[4:] - off * np.linspace(1, 0, len(p) - 4)[:, None], w * .10 + 1.5, (0x6A, 0x16, 0x0C), a * 1.0, seed + 5, .55, swell)


@scene('katon')
def _(c):
    c.wash(180, 330, 420, 120, (0xE0, 0x6A, 0x2E), .30, 4)
    c.wash(860, 300, 330, 150, (0xE0, 0x6A, 0x2E), .28, 5)
    r = rng(3)
    for lay, (n, hh, a) in enumerate([(13, 150, .22), (12, 110, .38), (14, 74, .55)]):
        for i in range(n):
            x = (i + r.random()) / n * W
            k = .45 + .75 * abs(x / W - .5) * 2                 # 両端ほど高く燃える
            col = [(0xE8, 0x8A, 0x3C), (0xD6, 0x52, 0x24), (0xB4, 0x2A, 0x18)][lay]
            flame(c, x, H + 10, hh * k * (1 + .5 * r.random()), 34 + 26 * r.random(), 30 * (r.random() - .3), 20 * lay + i, col, a)
    for i in range(9):                                          # 立ち昇る煙
        x = r.random() * W
        c.brush(spiral(x, 60 + 70 * r.random(), 26 + 26 * r.random(), 1.2, 200 * r.random(), 1 if i % 2 else -1), 5, SUMI, .16, i + 50, .7, swell)
    c.drops(110, (0, 60, W, H), 6, (0xC8, 0x3A, 0x18), .55, .8, 3.4)


@scene('futon')
def _(c):
    c.ridge(330, 30, 210, 5, (0x3E, 0x6E, 0x68), .34, 60)
    r = rng(8)
    for i in range(24):                                         # 流れる風の筋。端で渦を巻く
        y = 30 + r.random() * 330
        x, ln = r.random() * W * .8 - 60, 260 + 340 * r.random()
        am = 12 + 22 * r.random()
        p = curve((x, y), (x + ln * .3, y - am), (x + ln * .62, y + am * .6), (x + ln, y - am * .5))
        if r.random() < .6:
            f = -1
            R = 14 + 20 * r.random()
            s = spiral(p[-1][0], p[-1][1] - R, R, 1.25, 90, f)
            p = np.vstack([p[:-1], s])
        edge = abs(y / H - .5) * 2
        c.brush(p, 3 + 6 * r.random(), (0x2E, 0x7E, 0x72) if i % 3 else SUMI, (.16 + .34 * edge), i + 3, .75, swell)
    for i in range(34):                                         # 舞う葉
        x, y, t = r.random() * W, r.random() * H, r.random() * 6.28
        L = 7 + 7 * r.random()
        p = curve((x, y), (x + np.cos(t) * L * .5 - np.sin(t) * 2, y + np.sin(t) * L * .5 + np.cos(t) * 2), (x + np.cos(t) * L, y + np.sin(t) * L), n=8)
        c.brush(p, 4.5, (0x4C, 0x8E, 0x6A), .5, i, .1, swell)


@scene('raiton')
def _(c):
    r = rng(5)
    for i in range(26):                                         # 雷雲: 巻く縁の重なり
        x, y = r.random() * W, 18 + 62 * r.random() ** 1.3 + (18 if i % 2 else 0)
        R = 24 + 34 * r.random()
        c.wash(x, y, R * 1.9, R, SUMI, .26, i + 9, .35)
        c.brush(spiral(x, y, R, 1.3, 150 + 60 * r.random(), 1 if i % 2 else -1, .15), 5, (0x22, 0x1E, 0x40), .42, i, .5, swell)
    for k, (x0, x1, n, wd) in enumerate([(120, 40, 7, 9), (930, 985, 7, 10), (330, 260, 6, 5), (720, 780, 6, 5), (560, 520, 5, 3.4)]):
        p = [(x0, 70)]
        for i in range(1, n + 1):
            t = i / n
            p.append((x0 + (x1 - x0) * t + (34 if i % 2 else -34) * (1 - t * .5), 70 + t * (H - 80 if k < 2 else 190)))
        a = .62 if k < 2 else .34
        c.brush(p, wd * 3.4, (0x7C, 0x8C, 0xE8), a * .45, k, .1, tail, 5)
        c.brush(p, wd, (0x34, 0x34, 0x86), a, k + 3, .45, tail)
        for b in (2, 4):
            q = p[min(b, len(p) - 1)]
            s = 1 if k % 2 else -1
            c.brush([q, (q[0] + 26 * s, q[1] + 24), (q[0] + 22 * s, q[1] + 44), (q[0] + 54 * s, q[1] + 74)], wd * .5, (0x34, 0x34, 0x86), a * .8, k + b, .5, tail)
    c.ridge(368, 16, 90, 12, SUMI, .5, 30)


@scene('doton')
def _(c):
    c.ridge(190, 70, 210, 3, (0x8A, 0x6C, 0x46), .16, 80, .2)
    c.ridge(260, 70, 170, 21, (0x7A, 0x58, 0x32), .30, 100)
    r = rng(4)
    for side in (0, 1):                                         # 左右に切り立つ岩山。斧で割ったような皴
        for i in range(6):
            x = (i * 34 + 10 + 16 * r.random()) if side == 0 else W - (i * 34 + 10 + 16 * r.random())
            top = 120 + i * 34 + 30 * r.random()
            wd = 40 + 16 * r.random()
            p = [(x - wd, H + 5), (x - wd * .8, top + 60), (x - wd * .35, top + 10), (x, top), (x + wd * .4, top + 22), (x + wd * .6, top + 90), (x + wd, H + 5)]
            c.poly(p, (0x6A, 0x4C, 0x2C), .30, 1.2)
            for j in range(7):
                sx, sy = x - wd * .5 + wd * r.random(), top + 18 + (H - top) * r.random() * .7
                c.brush([(sx, sy), (sx + 8 - 5 * r.random(), sy + 20 + 26 * r.random())], 7, (0x38, 0x28, 0x1E), .42, i * 9 + j, .9, tail)
            c.brush(p[1:6], 5, (0x30, 0x22, 0x1A), .55, i + 60 * side, .5, swell)
    c.ridge(362, 20, 70, 31, (0x4E, 0x38, 0x26), .6, 40)
    c.drops(60, (0, 250, W, H), 9, (0x4E, 0x38, 0x26), .5, 1, 5)


def wave(c, x, y, R, seed, f=1, a=.6):
    """波頭: 巻き込む弧と、爪のように砕ける先"""
    ink, blue = (0x18, 0x34, 0x58), (0x3C, 0x7E, 0xB4)
    p = np.array([(np.cos(t) * R * (1.0 - .28 * k), -np.sin(t) * R * (1.0 - .30 * k)) for k, t in zip(np.linspace(0, 1, 30), np.linspace(np.pi * 1.02, -np.pi * .30, 30))])
    p[:, 0] *= f
    q = p + [x, y]
    body = np.vstack([q, [(x - f * R * .1, y + R * .30)], [(x - f * R * 1.0, y + R * .9)]])
    c.poly(body, blue, a * .34, 2)
    for k in range(5):
        z = p * (1 - .13 * k) + [x - f * k * 1.5, y + k * R * .07]
        c.brush(z, 5.5 - k * .7, ink if k == 0 else blue, a * (1 - k * .13), seed + k, .45, swell)
    r = rng(seed)
    for i in range(9):
        t = .60 + .40 * i / 8
        b = q[int(t * 29)]
        s = spiral(b[0] + f * 5, b[1] + 6, 7 + 4 * r.random(), .8, 200 if f > 0 else -20, f)
        c.brush(s, 3.2, ink, a * .9, seed + 40 + i, .3, tail)
    c.drops(16, (x - R * 1.1, y - R * 1.45, x + R * 1.1, y - R * .5), seed + 3, blue, a, .9, 3.2)


@scene('suiton')
def _(c):
    c.wash(500, 330, 700, 90, (0x4A, 0x90, 0xC0), .24, 3)
    r = rng(6)
    for i in range(16):
        y = 252 + i * 8
        x0 = -20
        p = curve(*[(x0 + k * 96, y + 7 * np.sin(k * 1.25 + i * .9) + (y - 250) * .1) for k in range(12)], n=90)
        c.brush(p, 3 + i * .25, (0x24, 0x56, 0x8C), .18 + .016 * i, i, .75, None)
    wave(c, 96, 262, 104, 11, 1, .72)
    wave(c, 930, 250, 112, 21, -1, .72)
    wave(c, 262, 330, 62, 31, 1, .60)
    wave(c, 770, 334, 60, 41, -1, .60)
    wave(c, 470, 372, 44, 51, 1, .5)
    c.drops(40, (0, 60, W, 240), 7, (0x3C, 0x7E, 0xB4), .4, .8, 3)


# ------------------------------------------------------------------ 生と体

def crow(c, x, y, k, seed, f=1, a=.65):
    for s, d in ((1, 0), (-1, 1)):
        p = curve((x, y), (x + f * s * k * .42, y - k * (.44 - .12 * d)), (x + f * s * k * .98, y - k * (.12 - .34 * d)))
        c.brush(p, k * .34, (0x1E, 0x1B, 0x24), a, seed + d, .55, tail)
    c.brush([(x - f * k * .26, y + k * .12), (x + f * k * .30, y - k * .06)], k * .18, (0x1E, 0x1B, 0x24), a, seed + 3, .1, swell)


def paw(c, x, y, k, rot, col, a, seed):
    ca, sa = np.cos(rot), np.sin(rot)
    n = noise(H, W, 14, seed, 2)
    for dx, dy, r in ((0, .18, .46), (-.52, -.26, .19), (-.19, -.56, .20), (.19, -.56, .20), (.52, -.26, .19)):
        X, Y = x + (dx * ca - dy * sa) * k, y + (dx * sa + dy * ca) * k
        c.lay(ss(1.06, .92, np.hypot((c.x - X) / (r * k * (1.15 if dx == 0 else 1)), (c.y - Y) / (r * k)) + (n - .5) * .3) * a * (.7 + .5 * n), col)


@scene('kuchiyose')
def _(c):
    col = (0x9C, 0x6A, 0x26)
    r = rng(9)
    for i in range(30):                                         # 口寄せの煙がもくもくと湧く
        x = (r.random() ** 1.5 * .32) * W if i % 2 else W - (r.random() ** 1.5 * .32) * W
        y = H - 10 - 170 * r.random() * (1 - abs(min(x, W - x)) / (W * .42))
        R = 24 + 30 * r.random()
        c.wash(x, y, R * 1.5, R * 1.1, (0xC4, 0xA0, 0x68), .22, i, .3)
        c.brush(spiral(x, y, R, 1.15, 360 * r.random(), 1 if i % 3 else -1, .2), 4.5, (0x5C, 0x42, 0x24), .40, i + 5, .6, swell)
    for i, (x, y, k) in enumerate([(300, 60, 40), (372, 104, 26), (236, 118, 22), (700, 48, 34), (772, 92, 24), (640, 96, 18), (842, 40, 20)]):
        crow(c, x, y, k, i * 7, 1 if x < 512 else -1, .5)
    for i, (x, y) in enumerate([(384, 352), (450, 318), (520, 350), (586, 316), (652, 350)]):
        paw(c, x, y, 26, .5, col, .34, i)


def bamboo(c, x, w, lean, seed, col, a):
    r = rng(seed)
    y, n = H + 10., 0
    while y > -30:
        L = 58 + 22 * r.random()
        X = x + lean * (H - y) / H
        X2 = x + lean * (H - y + L) / H
        c.brush([(X, y), (X2, y - L + 4)], w, col, a, seed + n, .30, None)
        c.brush([(X2 - w * .62, y - L + 2), (X2 + w * .62, y - L + 2)], 3.4, (0x1E, 0x2E, 0x1C), a * 1.1, seed + n + 9, .2, swell)
        if r.random() < .8:
            s = 1 if r.random() < .5 else -1
            for k in range(4):
                t = -.25 + .42 * k + .2 * r.random()
                q = 34 + 26 * r.random()
                c.brush(curve((X2, y - L), (X2 + s * np.cos(t) * q * .5, y - L + np.sin(t) * q * .5 - 5), (X2 + s * np.cos(t) * q, y - L + np.sin(t) * q)), 9, (0x36, 0x56, 0x2A), a, seed + n * 5 + k, .25, tail)
        y -= L
        n += 1


@scene('mokuton')
def _(c):
    c.ridge(300, 40, 160, 15, (0x5A, 0x7A, 0x48), .24, 70, .2)
    for i, (x, w, l, a) in enumerate([(210, 9, 16, .20), (300, 8, -12, .16), (746, 8, 12, .16), (820, 9, -10, .20), (30, 20, 26, .52), (92, 16, 12, .44), (980, 20, -26, .52), (912, 15, -8, .44)]):
        bamboo(c, x, w, l, i * 31 + 5, (0x5C, 0x84, 0x42), a)
    r = rng(2)
    for i in range(70):                                         # 下草
        x = r.random() * W
        h = 16 + 34 * r.random() * (.5 + abs(x / W - .5))
        c.brush(curve((x, H + 4), (x + 5, H - h * .6), (x + 22 * (r.random() - .5) * 2, H - h)), 4.5, (0x38, 0x54, 0x2C), .46, i, .3, tail)


@scene('taijutsu')
def _(c):
    col = (0xB0, 0x52, 0x34)
    c.brush(spiral(150, 210, 150, .93, -70, 1, .98, 90), 46, SUMI, .30, 4, 1.0, lambda s: 1 - s * .4)
    c.brush(spiral(890, 196, 140, .93, 110, 1, .98, 90), 42, col, .34, 14, 1.0, lambda s: 1 - s * .4)
    c.splat(150, 224, 190, 5, SUMI, .26)
    c.splat(894, 206, 170, 8, col, .34)
    r = rng(5)
    for i in range(30):                                         # 踏み込みの土煙と、突きの筋
        s = -1 if i % 2 else 1
        x, y = (150 if s > 0 else 890), 110 + 200 * r.random()
        L = 150 + 200 * r.random()
        c.brush([(x + s * 90, y), (x + s * (90 + L), y + 12 * (r.random() - .5))], 3 + 7 * r.random(), SUMI if i % 3 else col, .15, i, 1.1, head)
    c.ridge(366, 14, 60, 9, (0x6E, 0x4A, 0x38), .5, 26)
    c.drops(80, (0, 280, W, H), 3, (0x5C, 0x3A, 0x2C), .5, .8, 4)


@scene('kenjutsu')
def _(c):
    steel = (0x5E, 0x72, 0x8A)
    d = np.hypot(c.x - 836, c.y - 104)
    n = noise(H, W, 30, 4, 9)
    c.lay(ss(210, 70, d + (n - .5) * 70) * .20, steel)
    c.lay(ss(62, 59, d) * .60, (0xF2, 0xEA, 0xD2))
    r = rng(17)
    cut = lambda x: 250 - (x - 512) * .19                       # 一太刀の筋。竹はそこから上だけが、ずれて落ちる
    for i in range(17):
        q = r.random() ** 1.25 * .37
        x = q * W if i % 2 else W - q * W
        w, a = 9 + 13 * r.random(), .20 + .30 * r.random()
        y1, gone = cut(x), 26 + 34 * r.random()
        lean = (r.random() - .5) * 26
        c.brush([(x, H + 6), (x + lean * .2, y1 + 4)], w, SUMI if i % 3 else steel, a, i, .5)
        c.brush([(x + gone * .55, y1 - 6 + gone * .20), (x + gone * .55 + lean + 16, -8)], w * .94, SUMI if i % 3 else steel, a * .80, i + 30, .6)
        for k in range(5):                                      # 節
            y = H - 20 - 62 * k - 20 * r.random()
            s = 0 if y > y1 else gone * .55 + (y1 - y) * .05
            c.brush([(x + s - w * .8, y), (x + s + w * .8, y - 1)], 3.4, SUMI, a * 1.2, i + k, .3)
    c.brush([(40, cut(40)), (512, cut(512)), (990, cut(990))], 5, (0xF6, 0xF8, 0xFA), .95, 3, .10, swell)
    c.brush([(20, cut(20) + 5), (512, cut(512) + 5), (1004, cut(1004) + 5)], 3, SUMI, .55, 4, .4, swell)
    for i in range(26):                                         # 舞う笹
        x, y = W * r.random(), 70 + 270 * r.random()
        t = r.random() * 3.14
        c.brush(curve((x, y), (x + 9 * np.cos(t), y + 9 * np.sin(t)), (x + 22 * np.cos(t + .3), y + 22 * np.sin(t + .3))), 5, steel if i % 2 else SUMI, .34, i, .2, swell)
    c.ridge(368, 10, 80, 21, (0x3C, 0x46, 0x54), .5, 24)


# ------------------------------------------------------------------ 陰と派生

@scene('eiton')
def _(c):
    d = np.hypot(c.x - 860, c.y - 120)
    d2 = np.hypot(c.x - 834, c.y - 108)
    n = noise(H, W, 30, 4, 4)
    c.lay(ss(300, 90, d + (n - .5) * 80) * .34, (0x3A, 0x2A, 0x5C))
    c.lay(ss(80, 77, d) * .62, (0xEF, 0xE4, 0xC4))
    c.lay(ss(80, 77, d) * ss(72, 76, d2) * .34, (0x8A, 0x6C, 0xAE))
    r = rng(3)
    for i in range(20):                                         # 地から這い上がる影の腕
        x = (r.random() ** 1.4 * .36) * W if i % 2 else W - (r.random() ** 1.4 * .36) * W
        h = 80 + 200 * r.random() * (1 - min(x, W - x) / (W * .5))
        l = 40 * (r.random() - .5)
        c.brush(curve((x, H + 8), (x + l, H - h * .4), (x - l * .6, H - h * .75), (x + l * 1.4, H - h)), 26 + 14 * r.random(), (0x20, 0x16, 0x34), .40, i, .35, tail)
    y0 = 330 + (noise(2, W, 90, 8, 4)[0] - .5) * 60
    c.lay(ss(-10, 34, c.y - y0[None]) * .55 * (.7 + .5 * n), (0x1E, 0x16, 0x30))
    for i in range(7):
        x, y = 640 + 60 * i + 20 * r.random(), 60 + 90 * r.random()
        crow(c, x, y, 13 + 7 * r.random(), i, 1, .55)


@scene('hyoton')
def _(c):
    blue = (0x5C, 0x9C, 0xC0)
    c.ridge(230, 60, 190, 6, blue, .22, 110, .5)
    c.ridge(300, 60, 150, 16, (0x3E, 0x78, 0xA0), .26, 80, .6)
    r = rng(7)
    for i in range(16):                                         # 氷柱のように立つ結晶
        x = (r.random() ** 1.3 * .30) * W if i % 2 else W - (r.random() ** 1.3 * .30) * W
        h = (70 + 190 * r.random()) * (1 - min(x, W - x) / (W * .42))
        w, l = 9 + 12 * r.random(), 60 * (r.random() - .5)
        tip = (x + l, H - h)
        c.poly([(x - w, H + 4), (x - w * .8 + l * .7, H - h * .72), tip, (x + w * .8 + l * .7, H - h * .66), (x + w, H + 4)], blue, .30, .8)
        c.poly([(x, H + 4), (x + l * .7, H - h * .7), tip, (x + w * .8 + l * .7, H - h * .66), (x + w, H + 4)], (0x28, 0x5C, 0x88), .26, .8)
        for q in ((x - w, x - w * .8 + l * .7, .72), (x, x + l * .7, .7), (x + w, x + w * .8 + l * .7, .66)):
            c.brush([(q[0], H + 4), (q[1], H - h * q[2]), tip], 2.6, (0x1E, 0x46, 0x6C), .55, i, .5, None)
    for i in range(15):                                         # 六花
        x, y, R = r.random() * W, 20 + 230 * r.random(), 7 + 15 * r.random() ** 2
        for k in range(6):
            t = np.radians(k * 60 + 15)
            e = np.array([np.cos(t), np.sin(t)])
            o = np.array([x, y])
            c.brush([o, o + e * R], 2.0, blue, .55, i, .2, None)
            for q in (.5, .75):
                for s in (-1, 1):
                    u = t + s * np.pi / 3
                    c.brush([o + e * R * q, o + e * R * q + np.array([np.cos(u), np.sin(u)]) * R * .28], 1.5, blue, .5, i, .2, None)


@scene('saton')
def _(c):
    r = rng(8)
    d = np.hypot(c.x - 820, c.y - 92)
    c.lay(ss(58, 55, d) * .42, (0xD8, 0x7A, 0x3A))
    for i, (b, am, ce, a) in enumerate([(210, 46, 300, .20), (268, 50, 250, .30), (318, 44, 280, .40), (362, 26, 210, .55)]):
        n = noise(2, W, ce, 40 + i, 2)[0]
        y = b - (n - .5) * 2 * am
        q = c.y - y[None]
        g = np.gradient(nd.gaussian_filter(y, 8))[None]
        c.lay(ss(-1, 1.5, q) * np.exp(-np.maximum(q, 0) / 90) * a * (1 + np.clip(g * 1.4, -.5, .5)), (0xC0, 0x92, 0x50))
        c.brush(np.stack([np.arange(0, W, 12), y[::12]], 1), 3.4, (0x6E, 0x4E, 0x28), a * 1.2, i, .7, None)
        for k in range(9):                                      # 風紋
            x0 = int(r.random() * (W - 260))
            xs = np.arange(x0, x0 + 90 + int(150 * r.random()), 10)
            c.brush(np.stack([xs, y[np.minimum(xs, W - 1)] + 9 + 24 * r.random() + 2 * np.sin(xs * .06)], 1), 2.2, (0x7A, 0x58, 0x30), a * .9, k + i * 9, .8, swell)
    for i in range(16):                                         # 吹き上がる砂
        x, y = r.random() * W, 60 + 200 * r.random()
        L = 120 + 200 * r.random()
        c.brush(curve((x, y), (x + L * .5, y - 14), (x + L, y + 6)), 3 + 5 * r.random(), (0xB4, 0x88, 0x4A), .24, i, 1.1, swell)
    c.drops(160, (0, 40, W, 330), 5, (0x9A, 0x70, 0x38), .5, .6, 1.8)


@scene('fuuin')
def _(c):
    red = (0xA8, 0x2A, 0x22)
    for cx, cy, R, col, a in ((130, 206, 150, red, .46), (900, 190, 160, SUMI, .36)):   # 封印式: 筆の環と真言めいた字の輪
        for k, (q, w) in enumerate([(1, 7), (.80, 3), (.46, 5)]):
            c.brush(spiral(cx, cy, R * q, .985, 40 * k, 1, .995, 100), w, col, a, k + 2, .5, None)
        for i, s in enumerate('子丑寅卯辰巳午未申酉戌亥'):
            t = np.radians(i * 30 - 90)
            c.text(s, cx + np.cos(t) * R * .90, cy + np.sin(t) * R * .90, 19, col, a * 1.2, -i * 30)
        for i in range(8):
            t = np.radians(i * 45 + 22)
            c.brush([(cx + np.cos(t) * R * .48, cy + np.sin(t) * R * .48), (cx + np.cos(t) * R * .78, cy + np.sin(t) * R * .78)], 3.6, col, a, i, .6, swell)
        c.text('封', cx, cy, int(R * .62), col, a * 1.3)
    r = rng(4)
    for i in range(9):                                          # 舞う札
        x, y, t = 290 + 470 * (i + r.random() * .6) / 9, (40 if i % 2 else 336) + 24 * (r.random() - .5), (r.random() - .5) * 1.2
        e, f = np.array([np.cos(t), np.sin(t)]) * 9, np.array([-np.sin(t), np.cos(t)]) * 21
        o = np.array([x, y])
        P = [o - e - f, o + e - f, o + e + f, o - e + f]
        c.poly(P, (0xF6, 0xEC, 0xD2), .8, .6)
        c.brush(P + P[:1], 1.8, (0x5A, 0x40, 0x34), .55, i, .3, None)
        c.brush([o - f * .7, o + f * .1, o - e * .4 + f * .4, o + e * .4 + f * .7], 3, red, .7, i, .3, None)


@scene('yoton')
def _(c):
    r = rng(3)
    hot, dk = (0xE0, 0x5A, 0x1C), (0x3A, 0x22, 0x1E)
    for cx, h, w, a in ((880, 250, 250, .62), (110, 190, 210, .55), (560, 110, 260, .22)):
        t = np.abs(c.x - cx) / w
        n = noise(2, W, 34, int(cx), 4)[0][None]
        y = H - h * np.clip(1 - t, 0, 1) ** 1.35 - (n - .5) * 26 + (t < .11) * (0.11 - t) * 160
        q = c.y - y
        tx = noise(H, W, 20, int(cx) + 1, 4, aspect=.5)
        c.lay(ss(-1, 1.5, q) * np.exp(-np.maximum(q, 0) / 160) * a * (.55 + .7 * tx) * (t < 1), dk)
        c.wash(cx, H - h - 6, 90, 40, hot, a * .7, int(cx), .5)
        for k in range(5):                                      # 流れ落ちる熔岩
            x = cx + (k - 2) * 10
            s = (k - 2) * .5 + (r.random() - .5) * .4
            L = h * (.5 + .45 * r.random())
            c.brush(curve((x, H - h + 8), (x + s * 30, H - h + L * .4), (x + s * 74 - 8, H - h + L * .7), (x + s * 112, H - h + L)), 9 + 5 * r.random(), hot, a, k, .25, swell)
        for k in range(12):                                     # 噴煙
            R = 16 + 5 * k * .6
            c.brush(spiral(cx + 30 * np.sin(k) + k * 7, H - h - 14 - k * 13, R, 1.1, 90 * k, 1 if k % 2 else -1, .2), 5, dk, a * .42 * (1 - k / 14), k, .7, swell)
    c.drops(90, (0, 40, W, 330), 5, hot, .7, .8, 3.6)
    c.ridge(368, 14, 60, 9, dk, .6, 26)


def roof(c, x, y, w, col, a, seed):
    c.poly(list(curve((x - w, y), (x - w * .5, y - w * .16), (x, y - w * .46))) + list(curve((x, y - w * .46), (x + w * .5, y - w * .16), (x + w, y))) + [(x + w * .7, y + 7), (x - w * .7, y + 7)], col, a)
    c.poly([(x - w * .62, y + 4), (x + w * .62, y + 4), (x + w * .56, y + w * .44), (x - w * .56, y + w * .44)], col, a * .8)


@scene('ninpo')
def _(c):
    r = rng(12)
    d = np.hypot(c.x - 186, c.y - 110)
    n = noise(H, W, 24, 3, 4)
    c.lay(ss(74, 71, d) * (.26 + .16 * n), (0xC8, 0xAE, 0x6A))
    c.ridge(300, 40, 200, 4, SUMI, .22, 70)
    dk = (0x26, 0x22, 0x2C)
    for i, (x, y, w) in enumerate([(900, 352, 112), (900, 298, 82), (900, 250, 56), (900, 210, 34), (92, 372, 80), (250, 384, 60), (770, 382, 62)]):
        roof(c, x, y, w, dk, .50 if x == 900 else .42, i)
    c.brush([(900, 196), (900, 164)], 4, dk, .55, 3, .1, tail)
    for i, (x, y, R, t) in enumerate([(420, 70, 26, 10), (520, 44, 18, 40), (610, 96, 22, 65), (700, 54, 14, 20), (330, 300, 16, 30), (600, 320, 18, 5)]):  # 手裏剣と軌跡
        c.brush(curve((x - 120, y + 34), (x - 60, y + 14), (x, y)), 3.4, SUMI, .26, i, 1.0, lambda s: s)
        for k in range(4):
            q = np.radians(k * 90 + t)
            e, f = np.array([np.cos(q), np.sin(q)]), np.array([-np.sin(q), np.cos(q)])
            o = np.array([x, y])
            c.poly([o + f * R * .22, o + e * R, o - f * R * .22], dk, .55, .6)
            c.poly([o, o + e * R, o - f * R * .22], (0x7A, 0x78, 0x82), .5, .5)
    c.brush(curve((330, 366), (450, 352), (560, 370), (680, 356)), 30, SUMI, .12, 5, .9, swell)


@scene('doujutsu')
def _(c):
    col = (0x9A, 0x2E, 0x72)
    for cx, cy, k, a in ((150, 200, 1.0, .5), (880, 186, 1.08, .55)):
        for i in range(6):                                      # 水面のように広がる眼差し
            R = (92 + i * 26) * k
            c.brush(spiral(cx, cy, R, .97, 70 * i, 1, .99, 90), 3.2, col if i % 2 else SUMI, a * (.55 - .075 * i), i, .8, None)
        up = curve((cx - 116 * k, cy + 12), (cx - 60 * k, cy - 42 * k), (cx + 14 * k, cy - 54 * k), (cx + 82 * k, cy - 18 * k), (cx + 122 * k, cy + 20 * k))
        lo = curve((cx - 116 * k, cy + 12), (cx - 40 * k, cy + 46 * k), (cx + 40 * k, cy + 46 * k), (cx + 122 * k, cy + 20 * k))
        c.poly(list(up) + list(lo[::-1]), (0xF6, 0xEC, 0xDC), a * .9, 1)
        c.brush(up, 17 * k, (0x24, 0x18, 0x28), a * 1.3, 4, .4, swell)
        c.brush(lo, 6 * k, (0x24, 0x18, 0x28), a, 5, .6, swell)
        o = np.hypot(c.x - cx, c.y - cy + 2)
        c.lay(ss(44 * k, 42 * k, o) * a * .9, col)
        c.lay(ss(16 * k, 14 * k, o) * a * 1.6, (0x20, 0x10, 0x20))
        for i in range(6):
            t = np.radians(i * 60 + 15)
            c.brush(curve((cx + np.cos(t) * 17 * k, cy - 2 + np.sin(t) * 17 * k), (cx + np.cos(t + .35) * 28 * k, cy - 2 + np.sin(t + .35) * 28 * k), (cx + np.cos(t + .4) * 39 * k, cy - 2 + np.sin(t + .4) * 39 * k)), 8 * k, (0x20, 0x10, 0x20), a * 1.1, i, .1, tail)
        c.lay(ss(6 * k, 4 * k, np.hypot(c.x - cx + 14 * k, c.y - cy + 16 * k)), (0xFF, 0xF6, 0xF0))
    r = rng(2)
    for i in range(10):
        x = 300 + 440 * r.random()
        c.brush(curve((x, 330 + 40 * r.random()), (x + 60, 326 + 30 * r.random()), (x + 150, 340 + 30 * r.random())), 5, col, .20, i, 1, swell)
    c.wash(520, 380, 360, 40, col, .2, 8)


@scene('hiden')
def _(c):
    """水の原に三つの得物。大筆の円相、刻針、鏡の欠片"""
    dk, red, gold = (0x1E, 0x1A, 0x24), (0xA8, 0x2A, 0x2A), (0xA8, 0x7E, 0x36)
    r = rng(21)
    c.ridge(316, 26, 150, 3, dk, .20, 40)
    for i, (x, k) in enumerate(((452, .52), (548, .74), (690, 1.12))):               # 遠くから手前へ並ぶ鳥居
        b, h, w = 336 + 26 * k, 128 * k, 62 * k
        a = .30 + .30 * k
        for s in (-1, 1):
            c.poly([(x + s * w * .80 - 4 * k, b), (x + s * w * .80 + 4 * k, b), (x + s * w * .70 + 3.4 * k, b - h), (x + s * w * .70 - 3.4 * k, b - h)], red, a)
        c.poly([(x - w, b - h * .74), (x + w, b - h * .74), (x + w, b - h * .66), (x - w, b - h * .66)], red, a)
        c.poly(list(curve((x - w * 1.34, b - h * 1.10), (x, b - h * .98), (x + w * 1.34, b - h * 1.10))) + [(x + w * 1.2, b - h * .92), (x, b - h * .87), (x - w * 1.2, b - h * .92)], red, a)
        c.poly(list(curve((x - w * 1.44, b - h * 1.18), (x, b - h * 1.04), (x + w * 1.44, b - h * 1.18))) + [(x + w * 1.34, b - h * 1.09), (x, b - h * .97), (x - w * 1.34, b - h * 1.09)], dk, a)
        for q in range(4):                                                            # 水の映り込み
            c.brush([(x - w * (.9 - q * .1), b + 6 + q * 7 * k), (x + w * (.8 - q * .12), b + 7 + q * 7 * k)], 3.2 * k, red, a * .5 / (1 + q * .6), q, 1, swell)
    c.brush(spiral(168, 196, 128, .985, -58, 1, .93, 90), 34, dk, .56, 6, .95, lambda s: .35 + .65 * np.sin(np.clip(s * 1.1, 0, 1) * 3.0) ** .5)
    c.brush(spiral(168, 196, 118, .99, -40, 1, .84, 90), 9, dk, .30, 9, 1.2, swell)
    c.drops(46, (40, 60, 330, 330), 4, dk, .5, .8, 3.2)
    p, e = np.array([236., 330.]), np.array([.42, -.907])                             # 円相に立つ大筆
    f = np.array([-e[1], e[0]])
    c.poly([p + e * 78 - f * 5, p + e * 78 + f * 5, p + e * 300 + f * 4, p + e * 300 - f * 4], dk, .9, 1)
    for q in (80, 96, 292):
        c.poly([p + e * q - f * 9, p + e * q + f * 9, p + e * (q + 8) + f * 9, p + e * (q + 8) - f * 9], red, .85, 1)
    c.poly([p + e * 78 - f * 10, p + e * 46 - f * 17, p + e * 14 - f * 9, p - e * 14, p + e * 14 + f * 9, p + e * 46 + f * 17, p + e * 78 + f * 10], dk, .85, 1)
    for i in range(12):                                                               # 時の目盛りと二本の針
        q = np.radians(i * 30)
        o, d = np.array([872., 176.]), np.array([np.cos(q), np.sin(q)])
        c.brush([o + d * 104, o + d * (122 if i % 3 else 134)], 6 if i % 3 else 9, gold, .55, i, .3, None)
    c.brush(spiral(872, 176, 96, 1, 0, 1, .99, 80), 4, gold, .42, 3, .6, None)
    c.brush([(872, 196), (872, 60)], 9, dk, .62, 4, .2, tail)
    c.brush([(860, 186), (936, 214)], 11, dk, .62, 5, .2, tail)
    for i in range(16):                                                               # 鏡の欠片
        x, y, s, q = 560 + 230 * r.random(), 40 + 150 * r.random(), 7 + 17 * r.random() ** 2, 6.28 * r.random()
        k = [(x + s * m * np.cos(q + a), y + s * m * np.sin(q + a)) for a, m in ((0, 1.7), (1.9, .7), (3.3, 1.2), (4.7, .6))]
        c.poly(k, (0x5C, 0x7A, 0x88), .30, .6)
        c.poly([k[0], k[1], k[2]], (0xEE, 0xF4, 0xF4), .55, .6)


def paint(name):
    c = Canvas()
    SCENES[name](c)
    a = c.c[..., 3:4]
    rgb = np.where(a > 1e-4, c.c[..., :3] / np.maximum(a, 1e-4), .15)
    return np.dstack([rgb, a[..., 0]])
