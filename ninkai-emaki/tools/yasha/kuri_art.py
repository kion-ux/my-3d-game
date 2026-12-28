"""繰音の芝居小屋の絵: 檜の床・奈落・提灯・定式幕・書割三枚・傀儡の影。python3 tools/yasha/kuri_art.py
一枚 512x512 の台紙（client/yasha/kurine/Hinoki と、置き場を分け合う）:
  (0,0) (96,0) (192,0) 96x96 = 檜の床板（一枚 3m、板六枚ずつ） / (288,0) 96x64 = 奈落の壁 / (288,64) 32x32 = 黒漆 / (320,64) 32x32 = 金の縁 / (352,64) 32x32 = 白木
  (384,0) 48x64 = 灯った提灯 / (432,0) 48x64 = 消えた提灯 / (384,64) 128x32 = 桟（幕の竹と環）
  (0,96) 96x128 = 定式幕（横に繰り返す） / (96,96) から 48x64 が六つ = 傀儡の影 / (96,160) 32x64 = 燭台の紙灯り / (128,160) 64x64 = 桜と紙吹雪（16x16 が 16）
  (384,96) 16x16 = 白 / (400,96) 16x64 = 下から立つ光 / (416,96) 64x64 = 灯りの暈
  (0,224) (0,320) (0,416) 384x96 = 書割: 老松・夜の町・糸の北斗
  (384,224) (448,224) 64x64 = 格天井の一間が二つ / (384,288) 64x64 = 指が突き抜いた床の穴 / (448,288) から 16x16 が 16 = 木っ端と金箔
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '../../src/main/resources/assets/ninkai/textures/yasha/butai.png')
R = np.random.default_rng(310)
S = 512
A = np.zeros((S, S, 4), float)


def noise(h, w, cy, cx, tile=True):
    g = R.random((cy, cx))
    y, x = np.mgrid[0:h, 0:w]
    u, v = x / w * cx, y / h * cy
    i, j = np.floor(u).astype(int), np.floor(v).astype(int)
    fu, fv = u - i, v - j
    fu, fv = fu * fu * (3 - 2 * fu), fv * fv * (3 - 2 * fv)
    q = lambda b, a: g[b % cy, a % cx]
    return (q(j, i) * (1 - fu) + q(j, i + 1) * fu) * (1 - fv) + (q(j + 1, i) * (1 - fu) + q(j + 1, i + 1) * fu) * fv


def ramp(cols, t, steps=12):
    C = np.array([[int(c[i:i + 2], 16) for i in (1, 3, 5)] for c in cols.split()], float)
    t = np.clip(np.round(np.asarray(t) * steps) / steps, 0, 1) * (len(C) - 1)
    i = np.clip(np.floor(t).astype(int), 0, len(C) - 2)
    return C[i] * (1 - (t - i))[..., None] + C[i + 1] * (t - i)[..., None]


def put(x, y, rgb, a=255):
    h, w = rgb.shape[:2]
    A[y:y + h, x:x + w, :3] = rgb
    A[y:y + h, x:x + w, 3] = a


HINOKI = '#3a2413 #6b4526 #95673a #b98a54 #d6ac74 #ecca98'
KURO = '#050407 #121018 #221e2a #3c3646 #6e6680'
KIN = '#3c260a #7a5316 #b5842a #dfb452 #f7dd92 #fff6d0'


# ---------------------------------------------------------------- 床
def yuka(seed):
    t = np.zeros((96, 96))
    for i in range(6):
        y0 = i * 16
        cut = 24 + int(48 * R.random())                                       # 板の継ぎ目
        for a, b in ((0, cut), (cut, 96)):
            w = b - a
            y, x = np.mgrid[0:16, 0:w]
            n = noise(16, max(w, 1), 5, 3)
            g = np.sin((y + 5 * n + R.random() * 9) * (1.5 + R.random()) + x * .015) * .5 + .5
            f = noise(16, max(w, 1), 8, max(2, w // 10))
            q = .60 + .16 * (R.random() - .5) + .13 * (g - .5) + .12 * (f - .5)
            if R.random() < .5 and w > 30:                                     # 節
                cx, cy = 8 + R.random() * (w - 16), 5 + R.random() * 6
                d = np.hypot((x - cx) * .55, y - cy)
                q -= .30 * np.exp(-(d / 1.6) ** 2) - .10 * np.exp(-((d - 3) / 1.0) ** 2)
            t[y0:y0 + 16, a:b] = q
        t[y0, :] += .10
        t[y0 + 15, :] = .06
        t[y0:y0 + 15, cut] = .10
        for x in (3, cut - 4, cut + 4, 92):                                    # 釘
            t[y0 + 7:y0 + 9, x:x + 2] = .16
            t[y0 + 7, x] = .74
    t[:, 0] = np.minimum(t[:, 0], .16)
    t[:, 95] = np.minimum(t[:, 95], .12)
    return ramp(HINOKI, t)


for i in range(3):
    put(96 * i, 0, yuka(i))

# ---------------------------------------------------------------- 奈落の壁: 柱と筋交い。下ほど暗く、底から赤い灯り
y, x = np.mgrid[0:64, 0:96]
t = .30 + .16 * (noise(64, 96, 20, 8) - .5)
post = (np.abs(x % 32 - 4) < 4)
beam = (np.abs(y - 12) < 3) | (np.abs(y - 40) < 3)
br = np.abs((x % 32 - 8) * 1.0 - (y - 15) * .95) < 2.2
t = np.where(br & (y > 14) & (y < 38), .44, t)
t = np.where(beam, .50 + .1 * ((y % 28) < 12), t)
t = np.where(post, .54 - .05 * np.abs(x % 32 - 3), t)
t *= np.clip(1.08 - y / 62, .10, 1)
c = ramp('#040305 #150d0c #33211a #5c3d28 #8c6440', t)
red = np.clip((y - 34) / 30, 0, 1)[..., None] ** 1.6 * (.6 + .5 * noise(64, 96, 3, 7))[..., None]
c = c + red * np.array([150, 26, 16])
put(288, 0, np.clip(c, 0, 255))
t = .30 + .5 * np.exp(-((np.mgrid[0:32, 0:32][0] - 7) / 3.0) ** 2) + .08 * (noise(32, 32, 6, 6) - .5)
put(288, 64, ramp(KURO, t))
y, x = np.mgrid[0:32, 0:32]
t = .52 + .30 * np.cos((y - 6) / 32 * 6.28) + .16 * (noise(32, 32, 8, 8) - .5)
t[((x + y) % 8 == 0) | ((x - y) % 8 == 0)] -= .10
put(320, 64, ramp(KIN, t))
put(352, 64, ramp(HINOKI, .72 + .20 * (noise(32, 32, 3, 16) - .5) + .1 * np.sin(x * .9)))


# ---------------------------------------------------------------- 提灯
def chouchin(on):
    y, x = np.mgrid[0:64, 0:48]
    u, v = (x - 23.5) / 21, (y - 32) / 26
    body = (np.abs(v) < 1) & (np.abs(u) < np.sqrt(np.clip(1 - np.abs(v) ** 3.4, 0, 1)) * .98)
    hone = (y % 5 == 0)
    if on:
        d = np.hypot(u * .9, v * .8)
        c = ramp('#a63a14 #e0762a #f8b24c #ffe08a #fff6cf', 1.05 - .80 * d ** 1.5 - .16 * hone + .05 * (noise(64, 48, 12, 9) - .5))
    else:
        c = ramp('#1c1418 #3c2e2e #66524a #8e7a68', .72 - .34 * u ** 2 - .28 * hone + .25 * (-u) * .5)
    cap = ((y < 8) | (y > 56)) & (np.abs(u) < .56)
    c[cap] = ramp(KURO, .55 - .3 * np.abs(u))[cap]
    ink = np.array([150, 20, 18]) if on else np.array([60, 14, 16])
    # 胴の印: 糸巻き（自作の紋。四つ手の枠と、巻いた糸の輪）
    p, q = x - 23.5, y - 32
    r = np.hypot(p, q)
    mon = (np.abs(np.abs(p) - np.abs(q)) < 1.7) & (r < 13.5) | (np.abs(r - 8.5) < 1.5) | (r < 2.6)
    c[mon & body] = c[mon & body] * .18 + ink * .82
    a = np.where(body | cap, 255, 0)
    return c, a


for on, x0 in ((True, 384), (False, 432)):
    c, a = chouchin(on)
    put(x0, 0, c, a)
# 桟: 竹と、幕を吊る環
y, x = np.mgrid[0:32, 0:128]
t = .84 - np.abs(y - 6) * .11
t[(x % 40 < 2) & (y < 13)] = .22
c = ramp('#2a2a14 #5e6a2c #9aa24c #d0cc86', t)
a = np.where(y < 13, 255, 0)
rr = np.hypot((x % 16) - 7.5, (y - 15) * .9)
ring = np.abs(rr - 6) < 1.3
c[ring] = ramp(KIN, .8 - .05 * (y - 10))[ring]
a[ring] = 255
put(384, 64, c, a)

# ---------------------------------------------------------------- 定式幕。黒・柿・萌葱が 32px ずつ。縦のひだと、裾の重り
y, x = np.mgrid[0:128, 0:96]
col = [np.array(v, float) for v in ((26, 23, 30), (186, 88, 44), (46, 88, 60))]
base = np.zeros((128, 96, 3))
for i in range(3):
    base[:, i * 32:(i + 1) * 32] = col[i]
fold = np.zeros((128, 96))
for k, (f, ph, am) in enumerate(((3, .3, .5), (6, 1.9, .34), (12, .8, .20))):
    fold += am * np.sin(x / 96 * 2 * math.pi * f + ph + .5 * np.sin(y / 128 * 3 + k))
lit = 1.0 + .30 * fold + .10 * (noise(128, 96, 32, 24) - .5) - .16 * (y / 128) ** 2
lit = np.round(lit * 14) / 14
c = base * lit[..., None] + 14 * np.clip(fold, 0, 1)[..., None]
seam = (x % 32 == 0)
c[seam] *= .55
c[(y % 3 == 0) & (x % 2 == 0)] *= .94
for yy in (120, 121):
    c[yy] *= .6
c[122:] = c[122:] * .8
put(0, 96, np.clip(c, 0, 255))


# ---------------------------------------------------------------- 書割の道具
def canvas(rgb):
    return Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8)).convert('RGB').resize((1536, 384), 0)


def done(im, y0):
    q = np.asarray(im.resize((384, 96), Image.LANCZOS)).astype(float)
    q = np.round(q / 9) * 9
    q += (R.random((96, 384, 1)) - .5) * 8                                       # 絹の目
    q[::2] *= .985
    for i in range(1, 9):                                                     # 九枚の板の継ぎ目
        X = round(384 * i / 9)
        q[:, X] *= .62
        q[:, min(383, X + 1)] *= 1.08
    put(0, y0, np.clip(q, 0, 255))


def kinpaku():
    """金箔。一尺ずつの箔の継ぎ目と、むら"""
    y, x = np.mgrid[0:96, 0:384]
    t = .60 + .20 * (noise(96, 384, 5, 18) - .5) + .10 * (noise(96, 384, 30, 110) - .5)
    t += .07 * ((np.floor(x / 14) * 7.13 + np.floor(y / 14) * 3.7) % 1 - .5)
    t[(x % 14 == 0) | (y % 14 == 0)] -= .07
    t -= .22 * np.clip((y - 60) / 60, 0, 1)
    return ramp(KIN, t, 18)


def curve(p, n=40):
    p = [np.array(q, float) for q in p]
    out = []
    for i in range(len(p) - 1):
        a, b, c, d = p[max(0, i - 1)], p[i], p[i + 1], p[min(len(p) - 1, i + 2)]
        for t in np.linspace(0, 1, n, endpoint=False):
            out.append(.5 * ((2 * b) + (-a + c) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (-a + 3 * b - 3 * c + d) * t ** 3))
    out.append(p[-1])
    return out


def limb(d, pts, w0, w1, seed, cols=((44, 26, 18), (92, 58, 36), (138, 96, 62))):
    P = curve(pts)
    n = len(P)
    r = np.random.default_rng(seed)
    for k, (c, s, off) in enumerate(zip(cols, (1.0, .78, .40), (0, -.10, -.26))):
        for i, q in enumerate(P):
            w = (w0 + (w1 - w0) * i / n) * s * (1 + .10 * math.sin(i * .5 + k))
            ox = off * w
            d.ellipse([q[0] - w + ox, q[1] - w, q[0] + w + ox, q[1] + w], fill=c)
    for _ in range(n // 2):                                                   # 亀甲の樹皮と、緑の苔
        i = int(r.random() * n)
        w = (w0 + (w1 - w0) * i / n)
        q = P[i] + np.array([(r.random() - .5) * w * 1.5, (r.random() - .5) * w])
        s = 2 + r.random() * w * .22
        d.arc([q[0] - s, q[1] - s, q[0] + s, q[1] + s], 20, 230, fill=(34, 20, 14), width=3)
        if r.random() < .30:
            d.ellipse([q[0] - s * .8, q[1] - s * .5, q[0] + s * .8, q[1] + s * .5], fill=(96, 138, 92))


def matsuba(d, x, y, w, h, seed):
    """松の葉の一塊。濃い緑の雲に、上から明るい葉を扇に重ねる"""
    r = np.random.default_rng(seed)
    d.ellipse([x - w, y - h * .72, x + w, y + h * .86], fill=(16, 38, 30))
    d.ellipse([x - w * .95, y - h, x + w * .95, y + h * .55], fill=(26, 66, 46))
    for j in range(int(w * .9)):
        a = r.random() * math.pi * 2
        q = math.sqrt(r.random())
        cx, cy = x + math.cos(a) * w * .84 * q, y - h * .22 + math.sin(a) * h * .66 * q
        up = (y - cy) / h
        c = [(34, 88, 58), (54, 122, 74), (96, 164, 96), (150, 200, 122)][min(3, max(0, int(1.4 + up * 2.0 + r.random())))]
        for k in range(7):
            g = math.radians(-162 + 24 * k + r.random() * 8)
            L = 15 + 9 * r.random()
            d.line([cx, cy, cx + math.cos(g) * L, cy + math.sin(g) * L * .8], fill=c, width=2)


# ---------------------------------------------------------------- 書割 一: 老松
im = canvas(kinpaku())
d = ImageDraw.Draw(im)
for k, (y0, amp, c) in enumerate(((330, 16, (110, 132, 70)), (350, 12, (72, 104, 58)), (366, 8, (40, 72, 46)))):
    d.polygon([(0, 384)] + [(x, y0 + amp * math.sin(x / 210 + k * 1.7) + 6 * math.sin(x / 61 + k)) for x in range(0, 1540, 12)] + [(1536, 384)], fill=c)
limb(d, [(850, 392), (812, 330), (846, 262), (792, 206), (742, 158), (764, 96), (736, 40)], 50, 15, 1)
limb(d, [(832, 262), (920, 236), (1010, 250), (1110, 206), (1240, 214)], 24, 7, 2)
limb(d, [(790, 204), (690, 214), (590, 178), (470, 200), (360, 176)], 24, 7, 3)
limb(d, [(754, 122), (850, 92), (950, 112), (1050, 76)], 17, 6, 4)
limb(d, [(746, 80), (650, 74), (560, 92)], 14, 5, 5)
for i, (x, y, w, h) in enumerate(((1240, 190, 120, 46), (1110, 172, 100, 40), (1000, 220, 90, 36), (360, 156, 126, 46), (480, 172, 108, 42), (600, 146, 96, 38), (1050, 56, 118, 40), (940, 84, 92, 36), (560, 66, 116, 40), (670, 48, 92, 36), (740, 24, 128, 38), (840, 62, 84, 32), (1330, 236, 80, 32), (270, 210, 78, 32))):
    matsuba(d, x, y, w, h, 20 + i)
for side in (0, 1):                                                       # 両の端に竹
    for j in range(5):
        x = 40 + 34 * j if side == 0 else 1496 - 34 * j
        d.line([x, 384, x + (8 if side == 0 else -8), 0], fill=(52, 92, 54), width=13)
        d.line([x - 3, 384, x + (5 if side == 0 else -11), 0], fill=(122, 162, 84), width=4)
        for y in range(20 + 17 * j, 384, 74):
            d.line([x - 7, y, x + 11, y], fill=(28, 52, 34), width=4)
done(im, 224)

# ---------------------------------------------------------------- 書割 二: 夜の町。大きな月、瓦の波、窓の灯り、散る花
y, x = np.mgrid[0:96, 0:384]
sky = ramp('#0a0c22 #141a3e #263064 #4a4c86 #8a6a92 #c88a86', np.clip(y / 96 * 1.05 + .10 * (noise(96, 384, 4, 12) - .5), 0, 1), 22)
im = canvas(sky)
d = ImageDraw.Draw(im)
for r_, c in ((112, (66, 66, 116)), (98, (122, 112, 150)), (86, (244, 232, 196)), (80, (255, 246, 216))):
    d.ellipse([1060 - r_, 118 - r_, 1060 + r_, 118 + r_], fill=c)
for x0, y0, w in ((1000, 100, 190), (1090, 146, 240), (300, 70, 260), (420, 104, 180)):   # 霞
    d.rounded_rectangle([x0 - w / 2, y0 - 7, x0 + w / 2, y0 + 7], 7, fill=(120, 96, 140))
    d.rounded_rectangle([x0 - w / 2 + 40, y0 + 8, x0 + w / 2 + 30, y0 + 17], 5, fill=(88, 76, 124))
rr = np.random.default_rng(5)
for row, (yb, h, wall, roof, edge, win) in enumerate(((286, 60, (44, 36, 66), (30, 28, 56), (84, 78, 124), .30), (330, 72, (34, 26, 46), (20, 18, 38), (70, 62, 100), .5), (392, 88, (24, 18, 30), (12, 10, 22), (56, 48, 78), .7))):
    x = -40 - 30 * row
    while x < 1560:
        w = 110 + rr.random() * 110 + 20 * row
        top = yb - h - rr.random() * 34
        d.rectangle([x + 14, top + 26, x + w - 14, 384], fill=wall)
        for k in range(int((w - 40) // 26)):                                    # 障子の窓
            if rr.random() < win:
                X = x + 24 + 26 * k
                g = rr.random()
                d.rectangle([X, top + 38, X + 17, top + 62], fill=(int(236 + 18 * g), int(150 + 60 * g), int(70 + 40 * g)))
                d.line([X + 8, top + 38, X + 8, top + 62], fill=(120, 60, 30), width=2)
                d.line([X, top + 50, X + 17, top + 50], fill=(120, 60, 30), width=2)
        a, b = x - 10, x + w + 10
        pts = [(a, top + 32)] + [(a + (b - a) * t, top + 32 - 44 * math.sin(math.pi * t) ** .8 + 10 * abs(2 * t - 1) ** 3 * -1) for t in np.linspace(0, 1, 17)] + [(b, top + 32)]
        d.polygon(pts, fill=roof)
        for t in np.linspace(.06, .94, int(w / 11)):
            yy = top + 32 - 44 * math.sin(math.pi * t) ** .8
            d.line([a + (b - a) * t, yy + 2, a + (b - a) * (.5 + (t - .5) * 1.06), top + 32], fill=tuple(int(v * .8 + 10) for v in roof), width=2)
        d.line(pts[1:-1], fill=edge, width=4)
        if rr.random() < .55:                                                 # 軒の赤い提灯
            X = x + 20 + rr.random() * (w - 40)
            d.ellipse([X - 8, top + 34, X + 8, top + 56], fill=(226, 74, 40))
            d.ellipse([X - 4, top + 38, X + 4, top + 50], fill=(255, 190, 110))
        x += w * .92
P = np.random.default_rng(9)
limb(d, [(-20, 60), (90, 74), (190, 40), (330, 58), (440, 30)], 20, 5, 7, ((24, 14, 24), (54, 34, 46), (90, 62, 74)))
limb(d, [(150, 52), (230, 104), (330, 112)], 10, 4, 8, ((24, 14, 24), (54, 34, 46), (90, 62, 74)))
for _ in range(420):                                                      # 夜桜
    t = P.random()
    cx, cy = (P.random() * 470, 36 + P.normal() * 26) if t < .72 else (150 + P.random() * 220, 92 + P.normal() * 20)
    s = 5 + P.random() * 8
    c = [(176, 110, 146), (226, 160, 184), (250, 206, 216), (255, 236, 238)][int(P.random() * 4)]
    d.ellipse([cx - s, cy - s * .8, cx + s, cy + s * .8], fill=c)
for _ in range(120):
    cx, cy, s = P.random() * 1536, P.random() * 330, 2.5 + P.random() * 3
    d.ellipse([cx - s, cy - s * .6, cx + s, cy + s * .6], fill=(250, 206, 216))
done(im, 320)

# ---------------------------------------------------------------- 書割 三: 糸の北斗。黒地に赤い糸が幾重にも張られ、七つの金の結び目が星になる
y, x = np.mgrid[0:96, 0:384]
im = canvas(ramp('#060409 #0e0a16 #1a1226 #2a1c38', .5 + .5 * (noise(96, 384, 4, 14) - .5) + .25 * np.exp(-((x - 192) / 120) ** 2 - ((y - 40) / 40) ** 2), 16))
d = ImageDraw.Draw(im)
HOSHI = [(520, 96), (560, 226), (742, 254), (770, 142), (930, 128), (1060, 150), (1190, 92)]
q = np.random.default_rng(77)
for k in range(150):                                                      # 奥の暗い糸
    a, b = q.random() * 1536, q.random() * 1536
    v = int(60 + 50 * q.random())
    d.line([a, 0, b, 384], fill=(v, int(v * .18), int(v * .24)), width=2)
for k in range(46):                                                       # 手前の張った糸。どれも、いずれかの星を通る
    s = HOSHI[k % 7]
    g = math.radians(8 + 164 * q.random())
    L = 1700
    v = int(150 + 90 * q.random())
    d.line([s[0] - math.cos(g) * L, s[1] - math.sin(g) * L, s[0] + math.cos(g) * L, s[1] + math.sin(g) * L], fill=(v, int(v * .16), int(v * .17)), width=3 if k % 5 else 5)
for i in range(6):
    d.line([HOSHI[i], HOSHI[i + 1]], fill=(240, 190, 90), width=5)
for i, (X, Y) in enumerate(HOSHI):
    big = i == 2                                                          # 三つ目、禄存
    for r_, c in ((26, (150, 60, 30)), (18, (214, 140, 50)), (11, (255, 224, 140)), (6, (255, 252, 230))):
        r_ = r_ * (1.6 if big else 1)
        d.polygon([(X + math.cos(math.radians(45 * j)) * (r_ if j % 2 == 0 else r_ * .52), Y + math.sin(math.radians(45 * j)) * (r_ if j % 2 == 0 else r_ * .52)) for j in range(8)], fill=c)
done(im, 416)

# ---------------------------------------------------------------- 影・紙灯り・紙吹雪
k = np.asarray(Image.open(os.path.join(HERE, 'kuri_kage.png')).convert('L')).astype(float)   # tools/yasha/kuri_kage.py
put(96, 96, np.zeros((64, 288, 3)), k)
put(384, 96, np.full((16, 16, 3), 255.))                                      # 白
y, x = np.mgrid[0:64, 0:16]
put(400, 96, np.full((64, 16, 3), 255.), np.round((y / 63) ** 1.8 * 17) / 17 * 255)   # 下から立つ光
y, x = np.mgrid[0:64, 0:64] - 31.5
put(416, 96, np.full((64, 64, 3), 255.), np.round(np.clip(1 - np.hypot(x, y) / 31, 0, 1) ** 1.9 * 22) / 22 * 255)   # 灯りの暈
y, x = np.mgrid[0:64, 0:32]
u = (x - 15.5) / (9 + 5 * (1 - y / 64))
c = ramp('#8a2e10 #dc7a2c #f9bc5a #ffe9a8 #fffbe2', 1.0 - .5 * u ** 2 - .45 * np.abs(y - 34) / 32 - .10 * (y % 8 == 0))
c[(np.abs(u) > .88) | (y < 3) | (y > 60)] = (40, 20, 18)
put(96, 160, c, np.where(np.abs(u) < 1, 255, 0))
for i in range(16):
    yy, xx = np.mgrid[0:16, 0:16] - 7.5
    g = i * .7
    u, v = xx * math.cos(g) + yy * math.sin(g), -xx * math.sin(g) + yy * math.cos(g)
    if i < 8:                                                             # 花びら
        m = ((u / 6.6) ** 2 + (v / (4.0 - .8 * (i % 3))) ** 2 < 1) & ~((u > 4.4) & (np.abs(v) < (u - 4.0) * .7))
        c = ramp('#b0607e #e096ac #f8c8d2 #fff0f0', .55 + .06 * u + .04 * v)
    else:                                                                 # 三角と四角の紙
        m = (np.abs(u) < 5.0) & (np.abs(v) < 3.6) if i % 2 else (v > -4) & (v < 4.6 - 1.7 * np.abs(u))
        c = ramp('#a8a0a8 #dcd6d4 #f8f4ea #ffffff', .6 + .05 * u)
    put(128 + 16 * (i % 4), 160 + 16 * (i // 4), c, np.where(m, 255, 0))



# ---------------------------------------------------------------- 格天井と、突き抜かれた床
def goutenjou(kind):
    y, x = np.mgrid[0:64, 0:64] - 31.5
    r, a = np.hypot(x, y), np.arctan2(y, x)
    n = noise(64, 64, 9, 9) * .5 + noise(64, 64, 21, 21) * .5
    c = ramp('#1a0c06 #3a1c0c #6a3412 #a8641e #d8a04a #f6dc98', .58 + .22 * (n - .5) - .10 * (r / 45))          # 金地
    if kind == 0:                                                            # 丸に五弁の花
        k = 13 + 7.5 * np.abs(np.cos(a * 2.5))
        c[(r < k + 1.5)] = (28, 10, 14)
        p = ramp('#4a0a14 #8e1a26 #cc3a3a #f08a72', .35 + .5 * r / 21 + .2 * (n - .5))
        c[r < k] = p[r < k]
        c[(np.abs(np.sin(a * 2.5)) < .10) & (r < k - 2) & (r > 5)] = (70, 10, 18)
        c[r < 5] = (232, 184, 84)
        c[(r < 5) & (n > .55)] = (120, 74, 20)
    else:                                                                    # 雲と、七つの点
        q = np.sin(x * .17 + 3 * noise(64, 64, 4, 4)) + np.sin(y * .23 + x * .05)
        p = ramp('#0a1626 #16324a #2c5e78 #70a8b0', .45 + .3 * q / 2 + .3 * (n - .5))
        m = (np.abs(q) < .9) & (r < 25)
        c[m] = p[m]
        for sx, sy in ((-15, 5), (-9, 0), (-3, 2), (3, 6), (5, 13), (14, 15), (17, 7)):
            c[np.hypot(x - sx, y + 8 - sy) < 2.3] = (246, 214, 130)
    m = (np.abs(r - 26.5) < 1.1)
    c[m] = (92, 44, 14)
    e = np.maximum(np.abs(x), np.abs(y))                                     # 黒漆の格縁と、辻の金具
    w = ramp(KURO, .42 + .25 * ((np.abs(x) > np.abs(y)) * np.sign(x) * .4 - (np.abs(x) <= np.abs(y)) * np.sign(y) * .4) + .10 * (n - .5))
    c[e > 27] = w[e > 27]
    c[(e > 26) & (e < 27.5)] = (12, 8, 12)
    c[(e > 29.5) & (e < 30.5)] = (150, 108, 40)
    g = (np.abs(x) > 24) & (np.abs(y) > 24)
    q = ramp(KIN, .62 + .3 * (n - .5) - .02 * (r - 40))
    c[g] = q[g]
    return c


put(384, 224, goutenjou(0))
put(448, 224, goutenjou(1))
y, x = np.mgrid[0:64, 0:64] - 31.5
r, a = np.hypot(x, y), np.arctan2(y, x)
sp = np.array([R.random() for _ in range(18)])
i = ((a / (2 * math.pi) + .5) * 18).astype(int) % 18
fr = ((a / (2 * math.pi) + .5) * 18) % 1
edge = 15 + 11 * sp[i] * (1 - np.abs(fr - .5) * 1.5) + 2 * np.abs(np.sin(y * 1.1))
d = r - edge
c = np.zeros((64, 64, 3))
al = np.where(d < 0, 255, 0)
c[:] = (8, 4, 4)
m = (d > -4.5) & (d < 0)
q = ramp(HINOKI, .25 + .6 * (d + 4.5) / 4.5 + .2 * (noise(64, 64, 20, 20) - .5))   # 折れた板の、白い木口
c[m] = q[m]
crack = (np.abs(fr - .5) < .055 * np.clip(2.2 - d / 11, 0, 1)) & (d >= 0) & (sp[i] > .35) & (d < 16 * sp[i])
al = np.where(crack, 210, al)
c[crack] = (26, 12, 8)
put(384, 288, c, al)
for k in range(16):
    yy, xx = np.mgrid[0:16, 0:16] - 7.5
    g = k * 1.1 + .3
    u, v = xx * math.cos(g) + yy * math.sin(g), -xx * math.sin(g) + yy * math.cos(g)
    if k < 10:                                                               # 木っ端: 尖った板きれ
        m = (np.abs(u) < 7) & (np.abs(v) < (2.6 - .8 * (k % 3) * .5) * (1 - np.clip((np.abs(u) - 3) / 4.5, 0, 1)) + .3)
        c = ramp(HINOKI, .62 + .18 * np.sin(v * 2.2 + k) - .02 * u)
    else:                                                                    # 金箔
        m = (np.hypot(u, v * 1.3) < 5.5 + 1.6 * np.sin(np.arctan2(v, u) * 3 + k))
        c = ramp(KIN, .70 + .05 * u + .05 * v)
    put(448 + 16 * (k % 4), 288 + 16 * (k // 4), c, np.where(m, 255, 0))

Image.fromarray(np.clip(A, 0, 255).astype(np.uint8), 'RGBA').save(OUT, optimize=True)
print('[yasha] butai.png', os.path.getsize(OUT) // 1024, 'KB')
