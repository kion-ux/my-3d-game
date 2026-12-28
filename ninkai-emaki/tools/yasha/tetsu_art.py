"""笈の鉄心の、月の大橋の絵: 橋板・欄干・擬宝珠・橋脚・月・流し灯籠・遠山。python3 tools/yasha/tetsu_art.py
textures/yasha/ohashi.png 1024x512（client/yasha/tetsu/Ohashi と置き場を分け合う）:
  (0,0) から 128x24 が 2列8段 = 橋板 / (256,0) から 128x24 が 2列4段 = 折れた橋板（右端が裂けている）
  (256,96) 128x32 = 朱塗りの桁 / (384,96) 128x32 = 低い桁 / (256,128) 256x64 = 石垣
  (512,0) 32x96 = 朱塗りの柱 / (544,0) 32x96 = 親柱（銅の箍）/ (576,0) 64x64 = 擬宝珠の銅 / (640,0) 128x64 = 大桁 / (640,64) 128x64 = 橋脚（縦目、下ほど水の跡）
  (768,0) 64x96 = 灯った釣灯籠 / (832,0) 64x96 = 消えた釣灯籠 / (896,0) 64x64 = 流し灯籠の紙 / (960,0) 64x64 = 流し灯籠の台
  (0,192) 256x256 = 満月 / (256,192) 256x256 = 罅の入った月の罅だけ / (512,128) 512x64 = 近い岸の葦と松 / (512,192) (512,288) 512x96 = 遠山（近・遠）
  (512,384) 64x64 = 光の暈 / (576,384) 32x32 = 白 / (608,384) 64x16 = 水のきらめき / (608,400) 64x16 = 水のきらめき二 / (672,384) 128x32 = 裂けた木っ端が四つ / (0,448) 64x48 = 遠い橋板（四分の一）
textures/yasha/kawa.png 128x128 = 川面のさざ波（繰り返す。a=明るさ）
"""
import math
import os

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
D = os.path.join(HERE, '../../src/main/resources/assets/ninkai/textures/yasha/')
R = np.random.default_rng(707)
A = np.zeros((512, 1024, 4), float)


def noise(h, w, cy, cx, rng=R):
    g = rng.random((cy, cx))
    y, x = np.mgrid[0:h, 0:w]
    u, v = x / w * cx, y / h * cy
    i, j = np.floor(u).astype(int), np.floor(v).astype(int)
    fu, fv = u - i, v - j
    fu, fv = fu * fu * (3 - 2 * fu), fv * fv * (3 - 2 * fv)
    q = lambda b, a: g[b % cy, a % cx]
    return (q(j, i) * (1 - fu) + q(j, i + 1) * fu) * (1 - fv) + (q(j + 1, i) * (1 - fu) + q(j + 1, i + 1) * fu) * fv


def ramp(cols, t, steps=14):
    C = np.array([[int(c[i:i + 2], 16) for i in (1, 3, 5)] for c in cols.split()], float)
    t = np.clip(np.round(np.asarray(t, float) * steps) / steps, 0, 1) * (len(C) - 1)
    i = np.clip(np.floor(t).astype(int), 0, len(C) - 2)
    return C[i] * (1 - (t - i))[..., None] + C[i + 1] * (t - i)[..., None]


def put(x, y, rgb, a=255):
    h, w = rgb.shape[:2]
    A[y:y + h, x:x + w, :3] = rgb
    A[y:y + h, x:x + w, 3] = a


ITA = '#1e1a1c #3a3234 #5e5250 #857468 #ab9a86 #cfc2ac'                       # 雨と足で白茶けた橋板
SHU = '#1c0606 #4a100c #86201a #b83a26 #dc6240 #f0a07c'                       # 朱
DOU = '#0e1614 #24382e #46664e #7c9a72 #b8b87c #ece0a8'                       # 緑青の浮いた銅
KI = '#0e0b0c #251d1a #44352c #6a5442 #927860 #b8a088'                        # 燻した大木
ISHI = '#121419 #2a2e36 #484e58 #6c747e #949ca2 #bcc2c4'


# ---------------------------------------------------------------- 橋板
def ita(seed, ware=False):
    r = np.random.default_rng(seed)
    h, w = 24, 128
    y, x = np.mgrid[0:h, 0:w]
    n = noise(h, w, 6, 4, r)
    g = np.sin((y + 6 * n + r.random() * 9) * (1.1 + .5 * r.random()) + x * .008) * .5 + .5
    f = noise(h, w, 12, 10, r)
    t = .52 + .14 * (r.random() - .5) + .17 * (g - .5) + .14 * (f - .5)
    for _ in range(r.integers(0, 3)):                                          # 節
        cx, cy = 10 + r.random() * (w - 20), 6 + r.random() * 12
        d = np.hypot((x - cx) * .5, y - cy)
        t -= .34 * np.exp(-(d / 1.9) ** 2) - .13 * np.exp(-((d - 3.6) / 1.1) ** 2)
    for _ in range(r.integers(1, 4)):                                          # 割れ目
        x0, y0, l = r.integers(0, w - 20), r.integers(3, h - 3), r.integers(14, 46)
        for i in range(l):
            xx = x0 + i
            if xx < w:
                t[int(np.clip(y0 + math.sin(i * .3) * .8, 0, h - 1)), xx] = .08
    mid = np.exp(-((y - 11) / 8.0) ** 2) * noise(h, w, 1, 5, r)                # 足で磨れた所
    t += .13 * mid
    t[0] = np.minimum(t[0] + .14, .9)
    t[1] += .05
    t[-1] = .02
    t[-2] -= .16
    t[:, 0] = .04
    t[:, -1] = .04
    t[:, 1] += .06
    for cx in (5, w - 7):                                                      # 鉄の大釘
        for cy in (6, 16):
            d = np.hypot(x - cx - .5, y - cy - .5)
            t[d < 2.3] = .10
            t[(d < 2.3) & (y < cy) & (x < cx + 1)] = .30
    c = ramp(ITA, t)
    koke = np.clip(noise(h, w, 4, 7, r) - .66, 0, 1) * 2.0                      # 端に薄い苔
    c = c * (1 - .35 * koke[..., None]) + np.array([46, 66, 44]) * .35 * koke[..., None]
    a = np.full((h, w), 255.)
    if ware:
        e = 62 + 26 * noise(h, 1, 9, 1, r)[:, 0] + 9 * (r.random(h) - .5)
        a[x > e[:, None]] = 0
        k = (x > e[:, None] - 7) & (x <= e[:, None])
        c[k] = ramp('#8a6a44 #c09a66 #e8cc9a', noise(h, w, 16, 40, r))[k]
    return c, a


for i in range(16):
    put(128 * (i % 2), 24 * (i // 2), ita(100 + i)[0])
for i in range(8):
    put(256 + 128 * (i % 2), 24 * (i // 2), *ita(200 + i, True))


# ---------------------------------------------------------------- 朱塗り
def shu(h, w, seed, tate=False, hage=.62):
    r = np.random.default_rng(seed)
    hh, ww = (w, h) if tate else (h, w)
    y, x = np.mgrid[0:hh, 0:ww]
    v = y / (hh - 1)
    t = .62 - .42 * np.abs(v - .30) ** 1.2 + .10 * (noise(hh, ww, 8, 12, r) - .5)
    c = ramp(SHU, t)
    n = noise(hh, ww, 6, 16, r) * .6 + noise(hh, ww, 14, 40, r) * .4
    ha = n > hage                                                              # 剥げて、下の木が出る
    c[ha] = ramp(KI, .50 + .4 * (noise(hh, ww, 12, 6, r) - .5) - .25 * np.abs(v - .3))[ha]
    ed = (np.roll(ha, 1, 0) ^ ha) & ~ha
    c[ed] = c[ed] * .62
    c[0] *= .8
    c[-1] *= .3
    return c.transpose(1, 0, 2) if tate else c


put(256, 96, shu(32, 128, 1))
put(384, 96, shu(32, 128, 2, hage=.56))
put(512, 0, shu(96, 32, 3, True))
c = shu(96, 32, 4, True, .66)
y, x = np.mgrid[0:96, 0:32]
for y0, hh in ((2, 12), (44, 7), (80, 14)):                                    # 銅の箍と鋲
    v = (np.arange(hh) / (hh - 1))[:, None]
    t = .62 - .34 * np.abs(np.arange(32) / 31 - .32)[None] - .24 * np.abs(v - .3) + .22 * (noise(hh, 32, 5, 8) - .5)
    b = ramp(DOU, t)
    for bx in (4, 12, 20, 28):
        b[hh // 2 - 1:hh // 2 + 1, bx - 1:bx + 1] = (236, 224, 168)
        b[hh // 2 + 1, bx - 1:bx + 1] = (20, 30, 26)
    c[y0:y0 + hh] = b
    c[min(95, y0 + hh)] *= .3
put(544, 0, c)
# 擬宝珠: 横に一周、縦に高さ。緑青が筋になって垂れる
y, x = np.mgrid[0:64, 0:64]
tare = np.repeat(noise(1, 64, 1, 20)[0][None], 64, 0)
t = .66 + .20 * np.cos((x - 18) / 64 * 6.28) + .18 * (noise(64, 64, 8, 10) - .5) - .34 * np.clip(tare - .5, 0, 1) * (y / 64)
for yy in (22, 26, 58):
    t[yy] -= .30
    t[yy + 1] += .16
put(576, 0, ramp(DOU, t))
# 大桁と橋脚
y, x = np.mgrid[0:64, 0:128]
g = np.sin((y + 7 * noise(64, 128, 7, 3)) * .9) * .5 + .5
t = .46 + .20 * (g - .5) + .16 * (noise(64, 128, 16, 12) - .5)
t[:3] += .16
t[-5:] -= .22
for x0 in (6, 118):
    t[:, x0:x0 + 4] = .20 + .3 * (y[:, x0:x0 + 4] % 16 < 3)
put(640, 0, ramp(KI, t))
g = np.sin((x + 7 * noise(64, 128, 3, 7)) * .9) * .5 + .5
t = .44 + .20 * (g - .5) + .16 * (noise(64, 128, 12, 16) - .5) - .16 * np.clip((y - 26) / 38, 0, 1)
c = ramp(KI, t)
m = np.clip((y - 40 + 8 * noise(64, 128, 3, 12)) / 12, 0, 1)[..., None] * .55
put(640, 64, c * (1 - m) + np.array([22, 38, 34]) * m)
# 石垣
y, x = np.mgrid[0:64, 0:256]
P = R.random((60, 2)) * (256, 64)
d = np.stack([np.hypot((np.abs(x - p[0]) + 128) % 256 - 128, (y - p[1]) * 1.3) for p in P])
o = np.sort(d, 0)
idx = np.argmin(d, 0)
t = .50 + .26 * (R.random(60)[idx] - .5) + .22 * (noise(64, 256, 16, 60) - .5)
t += np.where((o[1] - o[0]) < 3.5, .10 * np.sign(P[idx][..., 1] - y), 0)
t[(o[1] - o[0]) < 1.4] = .06
put(256, 128, ramp(ISHI, t))


# ---------------------------------------------------------------- 灯り
def tsuri(on):
    """六角の釣灯籠。透かしの月と波"""
    y, x = np.mgrid[0:96, 0:64]
    u = (x - 31.5)
    roof = (y > 12) & (y < 34) & (np.abs(u) < 7 + (y - 12) * 1.08)
    body = (y >= 34) & (y < 74) & (np.abs(u) < 19)
    base = (y >= 74) & (y < 82) & (np.abs(u) < 22)
    foot = (y >= 82) & (y < 88) & (np.abs(np.abs(u) - 16) < 3)
    ring = np.abs(np.hypot(u, y - 6) - 4.5) < 1.7
    t = .50 - .010 * np.abs(u) + .24 * (noise(96, 64, 12, 9) - .5)
    t[roof] += .16 * ((x[roof] % 11) < 2) - .1 * (y[roof] > 31)
    c = ramp(DOU, t)
    mado = body & (np.abs(u) < 16) & (y > 37) & (y < 71) & (np.abs(np.abs(u) - 8) > .8) & (np.abs(u) > .8)
    if on:
        gl = np.exp(-((u / 15) ** 2 + ((y - 56) / 18) ** 2))
        c[mado] = ramp('#8a2c10 #d8701e #ffb848 #ffe49a #fff8dc', .30 + .75 * gl)[mado]
    else:
        c[mado] = ramp('#10141a #2a3038 #565c60', .4 + .3 * (noise(96, 64, 9, 7) - .5))[mado]
    nami = mado & (y > 62) & ((y - 66 + 3 * np.sin(x * .55)) > 0)
    c[nami] = c[nami] * .12
    a = np.where(roof | body | base | foot | ring, 255, 0)
    return c, a


for on, x0 in ((True, 768), (False, 832)):
    put(x0, 0, *tsuri(on))
y, x = np.mgrid[0:64, 0:64]
gl = np.exp(-(((x - 31.5) / 26) ** 2 + ((y - 40) / 26) ** 2))
c = ramp('#a8481c #e88a34 #ffc864 #ffe8a8 #fffae6', .22 + .85 * gl + .05 * (noise(64, 64, 20, 12) - .5))
hone = (np.abs(x - 31.5) > 28) | (y < 4) | (y > 59)
c[hone] = ramp(KI, .5 + .3 * (noise(64, 64, 14, 14) - .5))[hone]
r_ = np.hypot(x - 31.5, y - 30)                                               # 印: 三日月ひとつ
c[(r_ < 13) & (np.hypot(x - 37, y - 27) > 11.5)] *= .42
put(896, 0, c)
put(960, 0, ramp(KI, .46 + .22 * (noise(64, 64, 12, 5) - .5) - .3 * ((x % 21) < 1)))

# ---------------------------------------------------------------- 月
N = 256
y, x = np.mgrid[0:N, 0:N]
u, v = (x - 127.5) / 124, (y - 127.5) / 124
r = np.hypot(u, v)
f = .5 * noise(N, N, 5, 5) + .28 * noise(N, N, 11, 11) + .14 * noise(N, N, 26, 26) + .08 * noise(N, N, 60, 60)
umi = np.zeros((N, N))                                                         # 海の並び（自分で置いた。よくある兎とは違う、橋を渡る人の影に見える形）
for cx, cy, sx, sy, k in ((-.34, -.30, .30, .24, 1), (.02, -.42, .24, .18, .8), (-.46, .10, .18, .30, .9), (.30, -.16, .20, .16, .9), (.12, .20, .15, .30, .7), (-.10, .52, .26, .13, .6), (.46, .22, .13, .17, .7)):
    umi += k * np.exp(-(((u - cx) / sx) ** 2 + ((v - cy) / sy) ** 2) ** 1.5)
t = .86 - .40 * np.clip(umi * (.55 + .9 * f), 0, 1) + .26 * (f - .5)
for _ in range(46):                                                           # 穴
    a_, d_, s_ = R.random() * 6.283, math.sqrt(R.random()) * .92, .012 + .05 * R.random() ** 3
    q = np.hypot(u - d_ * math.cos(a_), v - d_ * math.sin(a_)) / s_
    t += .16 * np.exp(-((q - 1) / .22) ** 2) - .13 * (q < .9)
t *= 1 - .22 * np.clip(r, 0, 1) ** 6
c = ramp('#4c5468 #7c8698 #aeb6c0 #dcdcd4 #f8f2e0 #fffdf4', t, 40)
a = np.clip((1 - r) * 124 + .5, 0, 1) * 255
put(0, 192, c, a)
# 罅
H = np.zeros((N, N))
for i in range(11):
    px, py, an = 150., 104., i / 11 * 6.283 + .4 * R.random()
    for s_ in range(150):
        an += (R.random() - .5) * .55
        px, py = px + math.cos(an) * 1.0, py + math.sin(an) * 1.0
        if 0 <= int(px) < N and 0 <= int(py) < N:
            H[int(py), int(px)] = 1
            if s_ < 60 and int(px) + 1 < N:
                H[int(py), int(px) + 1] = 1
H *= r < 1
put(256, 192, np.repeat((H * 0 + 8)[..., None], 3, 2), H * 255)


# ---------------------------------------------------------------- 岸と山
def yama(h, w, amp, base, cols, seed, matsu=0):
    r = np.random.default_rng(seed)
    x = np.arange(w)
    e = sum(k * np.sin(x / w * 6.283 * n + r.random() * 6.283) for n, k in ((1, .4), (2, .5), (3, .34), (5, .22), (9, .10), (17, .05), (31, .03)))
    e = h - (base + amp * (e - e.min()) / (e.max() - e.min())) * h
    y, xx = np.mgrid[0:h, 0:w]
    a = np.where(y > e[None], 255., 0)
    dep = np.clip((y - e[None]) / (h * .55), 0, 1)
    t = .22 + .20 * (noise(h, w, 12, 50, r) - .5) + .55 * dep
    if matsu:
        for i in range(matsu):                                                # 稜線の松
            px, s = r.integers(0, w), 3 + 5 * r.random()
            ty = e[px]
            for j in range(3):
                d = ((xx - px + w / 2) % w - w / 2) / (s * (1.0 + .5 * j)), (y - ty + s * (1.6 - 1.0 * j) - 1) / (s * .42)
                a[np.hypot(*d) < 1] = 255
            a[(np.abs((xx - px + w / 2) % w - w / 2) < .8) & (y > ty - s * 1.6) & (y < ty + 2)] = 255
    return ramp(cols, t), a


put(512, 192, *yama(96, 512, .52, .20, '#0b1122 #182240 #2c3a60 #485882', 5, 26))
put(512, 288, *yama(96, 512, .60, .28, '#1c2848 #2e3e66 #465a86 #6a7ea8', 6))
h, w = 64, 512
a = np.zeros((h, w))
y, x = np.mgrid[0:h, 0:w]
for i in range(420):                                                          # 葦
    px, l, b = R.random() * w, 14 + 26 * R.random(), (R.random() - .5) * 16
    for s_ in np.linspace(0, 1, int(l * 2)):
        a[int(np.clip(h - 1 - l * s_, 0, h - 1)), int(px + b * s_ * s_) % w] = 255
    if R.random() < .4:
        for s_ in range(7):
            a[int(np.clip(h - 1 - l + s_, 0, h - 1)), int(px + b) % w] = 255
            a[int(np.clip(h - 1 - l + s_, 0, h - 1)), int(px + b + 1) % w] = 255
a[y > h - 7 - 5 * noise(h, w, 1, 30)] = 255
put(512, 128, ramp('#05080c #0e1618 #1c2a28 #33443c', .30 + .5 * noise(h, w, 20, 120) - .2 * (y / h)), a)

# ---------------------------------------------------------------- 小物
y, x = np.mgrid[0:64, 0:64]
d = np.clip(1 - np.hypot(x - 31.5, y - 31.5) / 31.5, 0, 1)
put(512, 384, np.full((64, 64, 3), 255.), 255 * d ** 2.2)
put(576, 384, np.full((32, 32, 3), 255.))
y, x = np.mgrid[0:16, 0:64]
q = np.clip(1 - (np.abs(x - 31.5) / 31.5) ** 1.6, 0, 1) * 6.5
put(608, 384, np.full((16, 64, 3), 255.), np.where(np.abs(y - 7.5) < q, 255, 0))
put(608, 400, np.full((16, 64, 3), 255.), np.where(np.abs(y - 7.5 + 2.4 * np.sin(x * .22)) < q * .55, 255, 0))
for i in range(4):
    c, a = ita(300 + i)
    y, x = np.mgrid[0:24, 0:32]
    e = 9 * np.abs((x - 15.5) / 15.5) ** (1 + i % 3) + 3 * noise(24, 32, 3, 9)
    put(672 + 32 * i, 384, c[:, 40:72] * 1.2, np.where(np.abs(y - 11.5) < 10 - e, 255, 0))

# 遠い橋板（四分の一）。上下を少し混ぜて、釘の点を薄める
q = A[0:192, 0:256].reshape(48, 4, 64, 4, 4).mean((1, 3))
A[448:496, 0:64] = np.dstack([q[..., :3], np.full((48, 64), 255.)])

Image.fromarray(np.clip(A, 0, 255).astype(np.uint8), 'RGBA').save(D + 'ohashi.png')

# ---------------------------------------------------------------- 川面
n = 128
y, x = np.mgrid[0:n, 0:n]
f = np.zeros((n, n))
for k in range(26):
    a_, b_ = R.integers(-3, 4), R.integers(4, 13)
    f += np.sin((x * a_ + y * b_) / n * 6.283 + R.random() * 6.283 + 1.4 * np.sin((x * R.integers(1, 4) + y * R.integers(0, 3)) / n * 6.283)) / b_
f = (f - f.min()) / (f.max() - f.min())
t = np.clip((f - .42) * 2.2, 0, 1)
t = np.round(t * 7) / 7
c = np.stack([150 + 105 * t, 165 + 90 * t, 200 + 55 * t], -1)
Image.fromarray(np.dstack([c, 40 + 215 * t ** 1.5]).clip(0, 255).astype(np.uint8), 'RGBA').save(D + 'kawa.png')
print('ohashi.png kawa.png')
