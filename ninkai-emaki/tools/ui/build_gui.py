#!/usr/bin/env python3
"""UIの絵をすべて描き、1枚のアトラス textures/gui/kit.png と一覧 kit.json にまとめる。

usage: build_gui.py [--sheet 確認用.png] [--only 名前の一部]
"""
import argparse, json, os, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy import ndimage as nd

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from ink import *
import icons
from icons import blank, line, layer, P, shade

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../..'))
OUT = os.path.join(ROOT, 'src/main/resources/assets/ninkai/textures/gui')
FUDE = os.path.join(ROOT, 'src/main/resources/assets/ninkai/font/fude.ttf')
MIDASHI = os.path.join(ROOT, 'src/main/resources/assets/ninkai/font/midashi.ttf')
FUDE_L = os.path.join(ROOT, 'src/main/resources/assets/ninkai/font/fude_latin.ttf')
SPR, META = {}, {}
ONLY = None


def sprite(name, slice=None, color=False):
    """slice=[左,上,右,下] は GUI 単位（1=4画素）の9分割の縁"""
    def deco(fn):
        if ONLY and ONLY not in name:
            return fn
        SPR[name] = np.clip(fn(), 0, 1)
        META[name] = {'c': int(color)}
        if slice:
            META[name]['s'] = slice
        return fn
    return deco


# ------------------------------------------------------------------ 下地

@sprite('panel_ink', [14, 14, 14, 14])
def _():                                                # 墨の滲みの面（9分割）
    c, t, o = wash(288, 288, 11, 40, edge=.30, base=.97)
    return mask(c, t, o)


@sprite('panel_soft', [22, 14, 22, 14])
def _():                                                # もっと柔らかい滲み（HUDの文字の下）
    c, t, o = wash(192, 320, 23, 82, edge=.55, base=.92, power=2.2)
    return mask(c, t, o)


@sprite('smudge')
def _():                                                # 横に掃いた薄墨
    h, w = 96, 448
    y, x = np.mgrid[0:h, 0:w].astype(float)
    s, v = x / w, (y - h / 2) / (h / 2)
    n = noise(h, w, 14, 5, 3, aspect=9)
    e = noise(h, w, 40, 6, 3, aspect=3)
    a = ss(1.0, .25, np.abs(v) + (e - .5) * .5) * ss(0, .14, s) * ss(1, .52, s + (n - .5) * .5)
    return mask(a * (.82 + .18 * n), .5, np.clip(s + (n - .5) * .2, 0, 1))


def fibers(h, w, seed, n, col, lo=8, hi=46):
    """和紙の繊維。長い楮の筋と短いちり"""
    r = rng(seed)
    im = Image.new('L', (w * 2, h * 2))
    d = ImageDraw.Draw(im)
    for _ in range(n):
        x, y, a = r.random() * w * 2, r.random() * h * 2, r.random() * 6.28
        L, k = lo + r.random() ** 2 * hi, r.normal(0, .035)
        pts = []
        for _ in range(14):
            pts.append((x, y))
            x += np.cos(a) * L / 7
            y += np.sin(a) * L / 7
            a += k + r.normal(0, .06)
        d.line(pts, fill=int(60 + 150 * r.random()), width=int(r.integers(1, 3)))
    return np.asarray(im, float).reshape(h, 2, w, 2).mean((1, 3)) / 255


def washi(h, w, seed, base=(0xEA, 0xDF, 0xC6)):
    b = np.array(base) / 255
    n1, n2 = noise(h, w, 70, seed, 4), noise(h, w, 9, seed + 1, 2)
    t = 1 + (n1 - .5) * .10 + (n2 - .5) * .045
    c = b[None, None] * t[..., None]
    c += fibers(h, w, seed + 2, h * w // 330, None, 14, 70)[..., None] * np.array([.13, .125, .10])
    c -= fibers(h, w, seed + 12, h * w // 700, None, 14, 60)[..., None] * np.array([.05, .06, .075])
    c -= fibers(h, w, seed + 3, h * w // 1500, None, 5, 20)[..., None] * np.array([.10, .14, .20])
    gr = noise(h, w, 2.2, seed + 6, 1)                   # 漉き目のわずかな凹凸
    gx = np.gradient(nd.gaussian_filter(gr, 1.0), axis=1) + np.gradient(nd.gaussian_filter(gr, 1.0), axis=0)
    return np.clip(c + gx[..., None] * .07, 0, 1)


def torn(h, w, seed, pad, amp, sides='lrtb'):
    """ちぎった紙の縁。戻り値は (紙の中か, 縁までの距離px)"""
    y, x = np.mgrid[0:h, 0:w].astype(float)
    d = np.full((h, w), 1e9)
    k = 0
    for s in 'lrtb':
        k += 1
        n = h if s in 'lr' else w
        e = noise(2, n, 34, seed + k, 5)[0] - .5
        e = e * amp * 2 + (noise(2, n, 3.5, seed + k + 20, 1)[0] - .5) * amp * .5
        if s not in sides:
            e = e * 0.12
        q = {'l': x, 'r': w - 1 - x, 't': y, 'b': h - 1 - y}[s]
        d = np.minimum(d, q - pad - (e[:, None] if s in 'lr' else e[None, :]))
    return d


def paper(h, w, seed, pad=7, amp=4, sides='lrtb', shadow=True, base=(0xEA, 0xDF, 0xC6)):
    c = washi(h, w, seed, base)
    d = torn(h, w, seed + 40, pad, amp, sides)
    a = ss(-.8, .8, d)
    edge = np.exp(-np.maximum(d, 0) / 9)
    c = c * (1 - .20 * edge[..., None] * np.array([.55, .9, 1.35]))         # 縁の焼け
    c = c + (np.exp(-np.abs(d - 1.6) / 1.1) * .10)[..., None]               # けば立った明るい縁
    if shadow:                                                               # 落ち影は同じ絵に焼き込む
        sh = nd.shift(nd.gaussian_filter(a, 3.4), (3, 2), order=1) * .50
        A = a + sh * (1 - a)
        c = (c * a[..., None] + np.array([.05, .04, .07]) * (sh * (1 - a))[..., None]) / np.maximum(A, 1e-5)[..., None]
        a = A
    return np.dstack([np.clip(c, 0, 1), a])


@sprite('washi', [12, 12, 12, 12], color=True)
def _():
    return paper(384, 384, 3, 9, 5)


@sprite('washi_dark', [12, 12, 12, 12], color=True)
def _():                                                # 墨で染めた紙（GUIの暗い面）
    return paper(320, 320, 9, 9, 5, base=(0x35, 0x31, 0x3A))


@sprite('slip', [12, 6, 14, 6], color=True)
def _():                                                # 知らせ用の細長い札。右だけ大きくちぎれる
    return paper(136, 480, 15, 9, 6)


@sprite('tag', color=True)
def _():                                                # 印1つぶんの小札
    return paper(84, 72, 21, 6, 2.2)


@sprite('scroll_rod', [7, 0, 7, 0], color=True)
def _():                                                # 巻物の軸（横向き）。両端に金の軸先
    h, w = 40, 400
    y, x = np.mgrid[0:h, 0:w].astype(float)
    c = np.zeros((h, w, 3))
    a = np.zeros((h, w))
    v = (y - h / 2 + .5) / (h / 2)
    # 軸木と巻いた紙
    body = np.abs(v) < .74
    lit = np.clip(1 - np.abs(v + .30) * 1.05, 0, 1)
    wood = np.array([0x5A, 0x2A, 0x24]) / 255
    g = noise(h, w, 4, 5, 3, aspect=20)
    col = wood[None, None] * (.35 + .95 * lit + (g - .5) * .3)[..., None]
    in_b = (x > 26) & (x < w - 26)
    c[body & in_b] = col[body & in_b]
    a[body & in_b] = 1
    gold = np.array([0xC7, 0x9A, 0x45]) / 255
    for x0, x1, r in ((18, 30, .92), (w - 30, w - 18, .92), (4, 18, .70), (w - 18, w - 4, .70)):
        m = (x >= x0) & (x < x1) & (np.abs(v) < r)
        l = np.clip(1.25 - np.abs(v + .34) * 1.5, .18, 1.5)
        cc = np.clip(gold[None, None] * l[..., None] + np.maximum(l - 1.05, 0)[..., None] * 1.2, 0, 1)
        e = (np.abs(x - x0) < 1.5) | (np.abs(x - x1 + 1) < 1.5)
        cc = np.where(e[..., None], cc * .5, cc)
        c[m] = cc[m]
        a[m] = 1
    aa = nd.gaussian_filter(a, .6)
    sh = nd.shift(nd.gaussian_filter(a, 3), (3, 0)) * .45
    A = aa + sh * (1 - aa)
    idx = nd.distance_transform_edt(a < .5, return_distances=False, return_indices=True)
    cf = c[idx[0], idx[1]]
    cf = (cf * aa[..., None] + np.array([.04, .03, .06]) * (sh * (1 - aa))[..., None]) / np.maximum(A, 1e-5)[..., None]
    return np.dstack([np.clip(cf, 0, 1), A])


# ------------------------------------------------------------------ 筆の線

@sprite('stroke_bar')
def _():                                                # 値の棒（満ち引きは「順番」で表す）
    c, s, v = hstroke(512, 40, 31, .34, pad=3, taper=(.015, .05), wob=.10)
    t = .5 + .20 * ss(.2, -.7, v) - .14 * ss(.1, .9, v) + (noise(40, 512, 5, 8, 2, aspect=18) - .5) * .22
    return mask(c, t, s)


@sprite('stroke_bar_bg')
def _():
    c, s, v = hstroke(512, 48, 37, .12, pad=0, taper=(.02, .03), wob=.14)
    return mask(c * (.86 + .14 * noise(48, 512, 6, 2, 2, aspect=14)), .5, s)


@sprite('stroke_line')
def _():                                                # 区切りの細筆
    c, s, v = hstroke(512, 20, 43, .55, pad=4, taper=(.05, .35), wob=.22, bristle=12)
    return mask(c, .5, s)


@sprite('stroke_div')
def _():                                                # 中央が太く両端が消える区切り。順番は中央から
    h, w = 20, 512
    y, x = np.mgrid[0:h, 0:w].astype(float)
    s, v = x / w, (y - h / 2 + .5) / (h / 2)
    p = .16 + .72 * np.sin(np.pi * s) ** 2.2
    n = noise(h, w, 3, 4, 2, aspect=22)
    c = ss(p, p * .55, np.abs(v) + (noise(h, w, 26, 7, 2) - .5) * .12) * ss(.0, .10, s) * ss(1, .90, s)
    c *= ss(.10, .28, n + np.sin(np.pi * s) * .5 - .1)
    return mask(c, .5, np.abs(s - .5) * 2)


def swash(w, h, seed, dry):
    c, s, v = hstroke(w, h, seed, dry, pad=6, taper=(.03, .08), wob=.16, bristle=34)
    t = .5 + (noise(h, w, 7, seed + 9, 2, aspect=16) - .5) * .22 - .10 * ss(.4, .95, np.abs(v))
    return mask(c, t, s)


@sprite('stroke_fat')
def _():                                                # 太筆の一掃き（選択中・見出しの下地）
    return swash(560, 104, 53, .62)


@sprite('stroke_fat2')
def _():
    return swash(560, 104, 71, .45)


@sprite('stroke_tick')
def _():                                                # 短い縦の点画（区切り、照準の腕）
    c, s, v = hstroke(56, 18, 61, .12, pad=2, taper=(.10, .5), wob=.12, bristle=10)
    return mask(c, .5, s)


# ------------------------------------------------------------------ 輪

@sprite('enso')
def _():                                                # 円相（溜めの輪、里名の後ろ）
    c, s, r = ring_field(320, 132, 5, 40, .62, start=-100, sweep=348, wob=.16, bristle=30)
    return mask(c, .5 + (noise(320, 320, 12, 3, 2) - .5) * .2, s)


@sprite('ring_brush')
def _():                                                # 受付時間などの細い輪
    c, s, r = ring_field(192, 82, 9, 16, .10, start=-90, sweep=360, taper=(.0, .0), wob=.10, bristle=12)
    return mask(c, .5, s)


@sprite('ring_track')
def _():
    n = 192
    y, x = np.mgrid[0:n, 0:n] - n / 2 + .5
    r = np.hypot(x, y)
    a = np.degrees(np.arctan2(y, x)) % 360
    return mask(ss(5.0, 3.6, np.abs(r - 82)), .5, ((a + 90) % 360) / 360)


@sprite('glow')
def _():
    n = 128
    y, x = np.mgrid[0:n, 0:n] - n / 2 + .5
    r = np.hypot(x, y) / (n / 2)
    a = np.clip(1 - r, 0, 1) ** 2.2
    return mask(a, .5, r, 1.0)


@sprite('halo')
def _():                                                # 輪状の光（選択中のアイコンの外側）
    n = 192
    y, x = np.mgrid[0:n, 0:n] - n / 2 + .5
    r = np.hypot(x, y) / (n / 2)
    a = np.exp(-((r - .66) / .055) ** 2) * .9 + np.exp(-(np.maximum(r - .66, 0) / .12) ** 2) * (r > .66) * .5 + np.exp(-((r - .66) / .02) ** 2) * .5
    return mask(np.clip(a, 0, 1) * ss(1, .86, r), .5 + .35 * np.exp(-((r - .66) / .02) ** 2), r, 1.0)


@sprite('disc')
def _():                                                # アイコンの地。漆のような墨の丸
    n = 144
    y, x = np.mgrid[0:n, 0:n] - n / 2 + .5
    r = np.hypot(x, y) / (n / 2)
    e = noise(n, n, 20, 14, 3)
    a = ss(.93, .87, r + (e - .5) * .035)
    l = np.clip(1 - np.hypot(x + n * .13, y + n * .20) / (n * .62), 0, 1)
    t = .42 + .20 * l + (noise(n, n, 9, 4, 3) - .5) * .06 - .12 * ss(.7, .92, r)
    return mask(a, t, r)


@sprite('ring_thin')
def _():                                                # ふだんのアイコンの縁。細い二重線
    n = 144
    y, x = np.mgrid[0:n, 0:n] - n / 2 + .5
    r = np.hypot(x, y)
    a = ss(2.4, 1.3, np.abs(r - 64)) + ss(1.3, .5, np.abs(r - 58.5)) * .55
    ang = np.degrees(np.arctan2(y, x)) % 360
    t = .5 + .22 * np.cos(np.radians(ang - 235))
    return mask(np.clip(a, 0, 1), t, ((ang + 90) % 360) / 360)


def frame(kind):
    """系統ごとの飾り枠。色が見分けられなくても輪郭で系統が分かる"""
    n = 208
    y, x = np.mgrid[0:n, 0:n] - n / 2 + .5
    r = np.hypot(x, y)
    th = np.arctan2(y, x)
    R = 72.0
    ang = (np.degrees(th) + 90) % 360
    u = lambda k, ph=0.0: ((np.degrees(th) + 90 + ph) % (360 / k)) / (360 / k)     # 0..1 の繰り返し
    out = R + 4
    if kind == 'katon':                                  # 炎の舌
        q = u(9)
        out = R + 4 + 20 * np.where(q < .72, (q / .72) ** 2.2, ((1 - q) / .28) ** .8) * (.7 + .3 * np.sin(th * 2 + 1))
    elif kind == 'futon':                                # 風切り羽
        q = u(3)
        out = R + 3 + 20 * (q ** 1.7) * ss(1, .93, q)
    elif kind == 'raiton':                               # 稲妻の折れ
        q = u(12)
        out = R + 4 + 15 * np.abs(q * 2 - 1) * (np.floor(((ang) % 360) / 30) % 2 * .7 + .3)
    elif kind == 'doton':                                # 岩の六角
        q = u(6)
        out = (R + 14) * np.cos(np.pi / 6) / np.cos((q - .5) * np.pi / 3) * 1.02
    elif kind == 'suiton':                               # 波頭
        q = u(8)
        out = R + 4 + 12 * np.sin(np.pi * q) ** .7
    elif kind == 'kuchiyose':                            # 数珠
        q = u(18)
        d = np.hypot((q - .5) * 2 * np.pi * (R + 7) / 18, r - (R + 7))
        out = R + 1 + 30 * ss(10.4, 9.4, d) * (r > R)
        out = np.where(d < 9.8, 999, R + 1)
    elif kind == 'mokuton':                              # 葉
        q = u(8)
        out = R + 3 + 19 * np.clip(1 - np.abs(q - .5) * 3.6, 0, 1) ** .62
    elif kind == 'taijutsu':                             # 晒しの巻き
        q = u(12)
        out = R + 9 + 6 * (q > .16)
    elif kind == 'eiton':                                # 欠けた月
        out = R + 3 + 16 * np.clip(np.cos(th - 2.3), 0, 1) ** 1.5
    elif kind == 'hyoton':                               # 氷柱
        q = u(6)
        out = R + 4 + 22 * np.clip(1 - np.abs(q - .5) * 7, 0, 1) + 10 * np.clip(1 - np.abs((q + .5) % 1 - .5) * 9, 0, 1)
    elif kind == 'saton':                                # 風紋（粒）
        q = u(30)
        d = np.hypot((q - .5) * 2 * np.pi * (R + 9) / 30, r - (R + 9 + 3 * np.sin(th * 3)))
        out = np.where(d < 4.8, 999, R + 2)
    elif kind == 'fuuin':                                # 四方の札
        q = u(4, 45)
        out = R + 3 + 17 * (np.abs(q - .5) < .115)
    elif kind == 'yoton':                                # 割れた岩殻
        q = u(7)
        out = R + 7 + 10 * ss(.03, .10, q) * ss(.97, .90, q) - 4 * q
    elif kind == 'ninpo':                                # 四方手裏剣
        q = u(4, 45)
        out = R + 3 + 25 * np.clip(1 - np.abs(q - .5) * 4.2, 0, 1) ** 1.25
    elif kind == 'doujutsu':                             # 瞼
        out = R + 2 + 26 * np.abs(np.cos(th)) ** 7 + 2
    elif kind == 'kenjutsu':                             # 木瓜形の鍔。四つの膨らみと、切り羽の小さな欠け
        out = R + 5 + 15 * np.abs(np.sin(2 * th)) ** .55
        q = u(4, 45)
        d = np.hypot((q - .5) * 2 * np.pi * (R + 10) / 4, r - (R + 11))
        out = np.where((d < 4.6) & (r > R + 3), -999, out)
    elif kind == 'hiden':                                # 組紐。左右に撚れ、下で結んで房を垂らす
        q = u(20)
        out = R + 7.5 + 3.6 * np.abs(np.sin(np.pi * q)) ** .6
        for s in (-1, 1):                                # 結びの輪と房
            dx, dy = x - s * 13, y - (R + 13)
            ring = np.abs(np.hypot(dx * np.cos(.5 * s) + dy * np.sin(.5 * s), (dy * np.cos(.5 * s) - dx * np.sin(.5 * s)) * 1.7) - 11)
            out = np.where((ring < 3.4) & (r > R), 999, out)
            tx = np.abs(x - s * (6 + .34 * (y - R - 6)))
            out = np.where((tx < 2.2 + .10 * (y - R)) & (y > R + 6) & (y < R + 29 + 2 * np.sin(x * 2.2)), 999, out)
        out = np.where(np.hypot(x, y - R - 9) < 6.4, 999, out)
    wob = (noise(n, n, 16, len(kind) * 7 + ord(kind[0]), 3) - .5) * 2.4
    a = ss(out + .9, out - .9, r + wob) * ss(R - 5.6, R - 4.2, r + wob * .4)
    gap = 1 - ss(1.8, .8, np.abs(r - (R + 1.4) + wob * .3)) * (.80 if kind not in ('taijutsu',) else .3)  # 内輪と飾りの間の細い隙間
    a *= gap
    t = .5 + .20 * np.cos(th + 2.2) + (noise(n, n, 8, 3, 2) - .5) * .12
    if kind == 'taijutsu':
        t += np.where(np.abs(u(12) - .16) < .05, -.3, 0)
    if kind == 'hiden':                                  # 撚りの目
        t = t + .16 * np.sign(np.sin(np.pi * 2 * (u(40) + (r - R) / 13))) * (r > R)
    if kind == 'yoton':
        t = t - .15
    return mask(a, t, ang / 360)


for k in icons.SCHOOLS:
    sprite('frame_' + k)(lambda k=k: frame(k))
    sprite('school_' + k)(lambda k=k: icons.SCHOOLS[k]())
for k in icons.CRESTS:
    def _c(k=k):
        m = icons.crest(k)
        h = m.shape[0]
        m[..., 1] = np.clip(np.mgrid[0:h, 0:h][0] / h * .6 + noise(h, h, 14, 5, 3) * .4, 0, 1)
        return icons.dry(m, len(k), .34)
    sprite('crest_' + k)(_c)


# ------------------------------------------------------------------ 飛沫

for i, (seed, n, f, b, d) in enumerate(((3, 384, 22, .17, 40), (12, 320, 14, .20, 26), (29, 256, 26, .13, 34))):
    def _s(seed=seed, n=n, f=f, b=b, d=d):
        c, t, o = splash(n, seed, f, b, d)
        return mask(c, t, o)
    sprite(f'splash_{i + 1}')(_s)


@sprite('splash_wide')
def _():                                                # 術名の後ろの横長の飛沫（一掃き＋飛沫）
    h, w = 208, 640
    y, x = np.mgrid[0:h, 0:w].astype(float)
    s = (x - 26) / (w - 60)
    cy = h * .5 + np.sin(s * 2.4) * 8
    c = stroke_field(s, (y - cy) / (h * .33), w, h * .66, 91, .66, taper=(.05, .12), wob=.20, bristle=40)
    r = rng(8)
    im = Image.new('L', (w * 2, h * 2))
    dr = ImageDraw.Draw(im)
    for _ in range(90):
        px = r.random() ** .8 * w * 2
        q = r.normal(0, .25)
        py = h * (1 + np.clip(q + np.sign(q) * .52, -.93, .93))
        k = 1.5 + 11 * r.random() ** 3.2
        L = k * (1 + 2.6 * r.random())
        dr.ellipse([px - L, py - k, px + L, py + k], fill=255)
    dd = np.asarray(im, float).reshape(h, 2, w, 2).mean((1, 3)) / 255
    c = np.maximum(c, ss(.35, .6, nd.gaussian_filter(dd, 1.0)))
    c *= ss(0, 10, y) * ss(0, 10, h - 1 - y) * ss(0, 8, w - 1 - x)
    return mask(c, .5 + (noise(h, w, 10, 5, 2, aspect=12) - .5) * .18, np.clip(s, 0, 1))


@sprite('blot')
def _():                                                # 印が捺された時の小さな飛び
    c, t, o = splash(144, 51, 12, .24, 14, reach=.42)
    return mask(c, t, o)


for i in range(3):
    def _f(i=i):                                        # 金箔・火の粉の小片
        r = rng(i + 5)
        a = np.sort(r.random(6)) * 6.28
        return mask(fill([[(50 + (26 + 22 * r.random()) * np.cos(q), 50 + (18 + 26 * r.random()) * np.sin(q)) for q in a]], 24), .55 + .2 * np.eye(24)[::-1] * 0, 0)
    sprite(f'flake_{i + 1}')(_f)


# ------------------------------------------------------------------ 印章

def seal_body(n, seed, round_=False, wear=.5):
    y, x = np.mgrid[0:n, 0:n].astype(float)
    e = noise(n, n, n * .14, seed, 4)
    e2 = noise(n, n, n * .03, seed + 1, 2)
    if round_:
        d = n * .47 - np.hypot(x - n / 2 + .5, y - n / 2 + .5)
    else:
        q = np.maximum(np.abs(x - n / 2 + .5), np.abs(y - n / 2 + .5))
        k = np.hypot(np.maximum(np.abs(x - n / 2 + .5) - n * .36, 0), np.maximum(np.abs(y - n / 2 + .5) - n * .36, 0))
        d = np.where(k > 0, n * .11 - k, n * .47 - q)
    a = ss(-.8, .8, d - (e - .35) * n * .055)
    a *= 1 - ss(.74, .82, e2) * wear * ss(n * .2, 0, d) - ss(.80, .86, e2) * wear * .7   # 朱肉の乗りむら
    return np.clip(a, 0, 1), .5 + (e - .5) * .22, d


@sprite('seal', [4, 4, 4, 4])
def _():
    a, t, d = seal_body(96, 4, wear=.35)
    fr = ss(1.0, .3, np.abs(d - 8.0) - .9)
    return mask(a * (1 - fr * .9), t, .3 + noise(96, 96, 18, 2, 2) * .5)


@sprite('seal_round')
def _():
    a, t, d = seal_body(112, 14, True, .45)
    return mask(a, t, .2 + noise(112, 112, 18, 2, 2) * .6)


def glyph(n, ch, font, size, dy=0.0):
    im = Image.new('L', (n * 4, n * 4))
    d = ImageDraw.Draw(im)
    f = ImageFont.truetype(font, int(size * n * 4))
    b = d.textbbox((0, 0), ch, font=f)
    d.text((n * 2 - (b[0] + b[2]) / 2, n * 2 - (b[1] + b[3]) / 2 + dy * n * 4), ch, font=f, fill=255)
    return np.asarray(im, float).reshape(n, 4, n, 4).mean((1, 3)) / 255


for ch in 'EDCBAS':
    def _r(ch=ch):                                      # 等級印。角印に白抜き。S/A は形も変える
        n = 104
        a, t, d = seal_body(n, ord(ch), False, .30)
        g = glyph(n, ch, FUDE_L, .78)
        rim = ss(1.2, .2, np.abs(d - 7.5) - 1.0)
        if ch in 'AS':
            y, x = np.mgrid[0:n, 0:n] - n / 2 + .5
            k = np.maximum(np.abs(x) + np.abs(y) * .0, np.abs(y))
            dd = n * .66 - (np.abs(x) + np.abs(y))       # 角を落とした八角
            a *= ss(-.8, .8, dd)
            rim = np.maximum(rim * (dd > 8), ss(1.2, .2, np.abs(dd - 9) - 1.0) * (d > 8))
        return mask(a * (1 - np.maximum(g, rim * .9)), t, .3 + noise(n, n, 18, 2, 2) * .5)
    sprite('rank_' + ch.lower())(_r)


# ------------------------------------------------------------------ 部品

@sprite('keycap', [3, 3, 3, 4])
def _():                                                # キーの札。下辺に厚み
    n = 56
    y, x = np.mgrid[0:n, 0:n].astype(float)
    def rr(x0, y0, x1, y1, r):
        cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
        qx, qy = np.abs(x - cx) - (x1 - x0) / 2 + r, np.abs(y - cy) - (y1 - y0) / 2 + r
        return r - np.hypot(np.maximum(qx, 0), np.maximum(qy, 0)) - np.minimum(np.maximum(qx, qy), 0) * 1.0 if False else -(np.hypot(np.maximum(qx, 0), np.maximum(qy, 0)) + np.minimum(np.maximum(qx, qy), 0) - r)
    o = rr(2, 2, n - 3, n - 3, 9)
    i = rr(5, 5, n - 6, n - 10, 7)
    a = ss(-.7, .7, o)
    t = np.where(i > 0, .42 + .10 * (1 - y / n), .24)
    rim = ss(1.6, .6, np.abs(o - 1.6))
    t = np.where(rim > .4, .78 - .22 * y / n, t)
    return mask(a, t, .0)


@sprite('keycap_on', [3, 3, 3, 4])
def _():                                                # 押せる/選択中の札（地が明るい）
    n = 56
    y, x = np.mgrid[0:n, 0:n].astype(float)
    qx, qy = np.abs(x - 27) - 25.5 + 9, np.abs(y - 27) - 25.5 + 9
    o = -(np.hypot(np.maximum(qx, 0), np.maximum(qy, 0)) + np.minimum(np.maximum(qx, qy), 0) - 9)
    a = ss(-.7, .7, o)
    t = np.where(y > n - 10, .30, .74 - .14 * y / n)
    t = np.where(np.abs(o - 1.2) < 1.2, .92 - .5 * y / n, t)
    return mask(a, t, .0)


def mouse(part):
    n = 88
    m = blank(n)
    L = lambda d, t, **k: layer(m, d, t, rough=.0, n=n, **k)
    L("M50 3 C74 3 84 20 84 42 L84 62 C84 84 70 97 50 97 C30 97 16 84 16 62 L16 42 C16 20 26 3 50 3 Z", .80)
    L("M50 10 C70 10 77 24 77 42 L77 62 C77 80 66 90 50 90 C34 90 23 80 23 62 L23 42 C23 24 30 10 50 10 Z", .24)
    if part == 'l':
        L("M46 10 C30 11 23 25 23 42 L23 46 L46 46 Z", .96)
    if part == 'r':
        L("M54 10 C70 11 77 25 77 42 L77 46 L54 46 Z", .96)
    if part == 'm':
        L("M50 14 C58 14 59 20 59 27 C59 36 58 41 50 41 C42 41 41 36 41 27 C41 20 42 14 50 14 Z", .96)
    else:
        L("M48 8 L52 8 L52 46 L48 46 Z", .80)
    L("M23 46 L77 46 L77 50 L23 50 Z", .80)
    return m


for p in 'lrm':
    sprite('mouse_' + p)(lambda p=p: mouse(p))


@sprite('dot')
def _():
    n = 32
    y, x = np.mgrid[0:n, 0:n] - n / 2 + .5
    return mask(ss(13.4, 12, np.hypot(x, y)), .5, 0)


@sprite('bead')
def _():                                                # 残弾の玉。艶のある珠
    n = 64
    y, x = np.mgrid[0:n, 0:n] - n / 2 + .5
    r = np.hypot(x, y) / 28
    l = np.clip(1 - np.hypot(x + 9, y + 11) / 34, 0, 1)
    t = .24 + .50 * l + .30 * ss(.30, .06, np.hypot((x + 9) / 28, (y + 12) / 22)) + .16 * ss(.8, .95, r) * (y > 6)
    return mask(ss(1.02, .96, r), t, r)


@sprite('bead_ring')
def _():
    n = 64
    y, x = np.mgrid[0:n, 0:n] - n / 2 + .5
    r = np.hypot(x, y)
    return mask(ss(27.5, 26, np.abs(r - 0)) * ss(21.5, 23, r) + .22 * (r < 23), .5, 0)


@sprite('bracket')
def _():                                                # 照準固定の爪（左上の四半）。弧の中央から苦無の切っ先が内を向く
    n = 104
    y, x = np.mgrid[0:n, 0:n].astype(float)
    r = np.hypot(x - n, y - n)
    a = np.degrees(np.arctan2(n - y, n - x))
    s = (a - 12) / 66
    c = ss(4.6, 3.2, np.abs(r - 84) - 2.6 * np.sin(np.clip(s, 0, 1) * np.pi)) * ss(0, .06, s) * ss(1, .94, s)
    u, v = ((n - x) + (n - y)) / 2 ** .5, ((n - x) - (n - y)) / 2 ** .5
    k = np.where(u > 76, (92 - u) / 16, (u - 44) / 32) * 9.5
    tip = ss(-.8, .8, k - np.abs(v)) * ((u > 44) & (u < 92))
    return mask(np.maximum(c, tip), np.where((tip > .3) & (v > 0), .40, .62), s)


@sprite('chevron')
def _():                                                # 方角の矢印（上向き）
    m = blank(80)
    layer(m, "M50 6 L88 84 L50 64 L12 84 Z", .62, rough=.4, n=80)
    layer(m, "M50 6 L50 64 L12 84 Z", .84, rough=.2, n=80)
    return m


@sprite('chakra')
def _():                                                # チャクラ: 渦を巻く気の珠
    m = blank(96)
    f = lambda q: (.25 + .75 * ss(0, .5, q)) * (1 - .3 * ss(.9, 1, q))
    for k, t in ((0, .60), (120, .74), (240, .46)):
        line(m, icons.spiral(50, 50, 46, 7, k, k + 215), 17, k + 3, t, .10, f, n=96)
    layer(m, [[(50 + 9 * np.cos(q), 50 + 9 * np.sin(q)) for q in np.linspace(0, 6.28, 24)]], .95, rough=.1, n=96)
    return m


@sprite('stamina')
def _():                                                # スタミナ: 駆ける足袋
    m = blank(96)
    layer(m, "M42 4 L70 10 C66 28 66 40 72 52 C82 62 96 66 96 78 L95 86 L18 86 C10 84 8 74 14 68 C28 62 38 40 42 4 Z", None, n=96)
    layer(m, "M42 4 L70 10 L68 24 L39 20 Z", .80, rough=.2, n=96)
    layer(m, "M12 86 L96 86 L94 95 L18 95 Z", .30, rough=.2, n=96)
    line(m, [(74, 56), (70, 66), (75, 84)], 4.5, 4, .24, .0, n=96)
    line(m, [(44, 34), (62, 38)], 4, 5, .78, .0, n=96)
    line(m, [(2, 34), (26, 32)], 6, 6, .62, .3, n=96)
    line(m, [(0, 50), (20, 49)], 6, 7, .62, .3, n=96)
    return m


@sprite('mon', color=True)
def _():                                                # 一文銭
    n = 80
    y, x = np.mgrid[0:n, 0:n] - n / 2 + .5
    r = np.hypot(x, y)
    q = np.maximum(np.abs(x), np.abs(y))
    a = ss(37.5, 36, r) * ss(9.5, 11, q)
    rim = ss(4, 2.6, np.abs(r - 33.5)) + ss(3, 1.8, np.abs(q - 13))
    l = .62 + .34 * np.clip(rim, 0, 1) + .20 * (-(x + y) / n) + (noise(n, n, 8, 3, 3) - .5) * .22
    for dx, dy in ((0, -23), (0, 23), (-23, 0), (23, 0)):  # 四方の文字の気配
        l += .26 * ss(1, .4, np.hypot((x - dx) / (6 if dx == 0 else 4), (y - dy) / (4 if dx == 0 else 6)))
    c = np.array([0xC7, 0x9A, 0x45]) / 255 * l[..., None] * 1.05
    return np.dstack([np.clip(c, 0, 1), a])


@sprite('skull')
def _():                                                # 敵のしるし: 鬼面
    m = blank(80)
    layer(m, "M50 20 C74 20 82 38 80 56 C78 78 64 94 50 96 C36 94 22 78 20 56 C18 38 26 20 50 20 Z", None, n=80)
    layer(m, "M28 30 C18 24 14 12 18 2 C26 10 34 16 38 22 Z M72 30 C82 24 86 12 82 2 C74 10 66 16 62 22 Z", .80, n=80)
    layer(m, "M26 46 L46 54 L44 62 C36 64 28 58 26 46 Z M74 46 L54 54 L56 62 C64 64 72 58 74 46 Z", .10, rough=.1, n=80)
    layer(m, "M34 76 C44 70 56 70 66 76 L62 80 L58 90 L54 79 L46 79 L42 90 L38 80 Z", .12, rough=.1, n=80)
    return m


@sprite('scroll_icon')
def _():                                                # 任務: 紐で結んだ巻物
    m = blank(96)
    R = lambda d, t: layer(m, d, t, rough=.25, n=96, rot=-32)
    R("M10 34 L90 34 L90 66 L10 66 Z", .66)
    R("M10 34 L90 34 L90 42 L10 42 Z", .88)
    R("M10 58 L90 58 L90 66 L10 66 Z", .40)
    R("M2 38 L10 38 L10 62 L2 62 Z M90 38 L98 38 L98 62 L90 62 Z", .28)
    R("M42 32 L58 32 L58 68 L42 68 Z", .30)
    R("M50 50 L70 74 L62 76 L50 60 L38 76 L30 72 Z", .24)
    return m


@sprite('check')
def _():
    m = blank(64)
    line(m, [(10, 52), (36, 82), (92, 14)], 20, 3, .5, .25, n=64)
    return m


@sprite('cross')
def _():                                                # 失敗の×（二画）
    n = 80
    m = blank(n)
    line(m, [(14, 12), (50, 52), (88, 90)], 19, 3, .5, .25, n=n)
    b = blank(n)
    line(b, [(88, 10), (52, 48), (10, 88)], 17, 8, .5, .35, n=n)
    o = np.where(b[..., 3] > .02, .55, .0)
    over(m, b[..., 3], .5)
    m[..., 1] = o
    return m


@sprite('knob', color=True)
def _():                                                # つまみ（スクロールバー・スライダー）: 朱塗りの玉
    n = 64
    y, x = np.mgrid[0:n, 0:n] - n / 2 + .5
    r = np.hypot(x, y) / 28
    l = np.clip(1.15 - np.hypot(x + 8, y + 10) / 30, 0, 1.2)
    c = np.array([0xC2, 0x3A, 0x2C]) / 255 * (.42 + .85 * l)[..., None] + (ss(.30, .05, np.hypot((x + 9) / 28, (y + 11) / 24)) * .6)[..., None]
    g = np.array([0xC7, 0x9A, 0x45]) / 255 * (.7 + .5 * l)[..., None]
    c = np.where((r > .80)[..., None], g, c)
    return np.dstack([np.clip(c, 0, 1), ss(1.0, .94, r)])


@sprite('tab', [5, 5, 5, 3])
def _():                                                # 巻物の題箋のような見出し札（上が丸い）
    h, w = 88, 160
    y, x = np.mgrid[0:h, 0:w].astype(float)
    e = noise(h, w, 18, 6, 3)
    d = np.minimum(np.minimum(x - 4, w - 5 - x), y - 4)
    k = 16
    cx = np.where(x < 4 + k, 4 + k - x, np.where(x > w - 5 - k, x - (w - 5 - k), 0))
    cy = np.where(y < 4 + k, 4 + k - y, 0)
    d = np.where((cx > 0) & (cy > 0), k - np.hypot(cx, cy), d)
    a = ss(-.8, .8, d - (e - .4) * 3)
    t = .5 + .16 * ss(4.5, 1.0, np.abs(d - 3)) + (noise(h, w, 9, 4, 3) - .5) * .10 - .10 * y / h
    return mask(a, t, y / h)


@sprite('shine')
def _():                                                # 掃いていく光
    h, w = 96, 160
    y, x = np.mgrid[0:h, 0:w].astype(float)
    q = (x - w / 2 + (y - h / 2) * .55) / (w * .26)
    a = np.exp(-(q * 1.6) ** 2) * ss(0, 12, x) * ss(0, 12, w - 1 - x)
    return mask(a, .85, 0, 1.0)


@sprite('white')
def _():                                                # 塗りつぶし用
    return mask(np.ones((16, 16)), .5, 0)


@sprite('grad_v')
def _():
    y = np.mgrid[0:64, 0:16][0] / 63.
    return mask(1 - y, .5, y)


@sprite('noise')
def _():                                                # 画面側で使う雑音（掠れと滲みの不規則さ）
    n = 256
    r = noise(n, n, 26, 3, 4)
    a = noise(n, n, 5, 9, 3, aspect=12)
    b = noise(n, n, 9, 19, 3)
    return np.dstack([norm(r), norm(a), norm(b), np.ones((n, n))])


# ------------------------------------------------------------------ 詰め込み

def pack(size=2048, pad=10):
    names = sorted(SPR, key=lambda k: (-SPR[k].shape[0], -SPR[k].shape[1]))
    x = y = row = pad
    atlas = np.zeros((size, size, 4))
    shelves = []                                         # (y, 高さ, 次のx)
    for k in names:
        h, w = SPR[k].shape[:2]
        for sh in shelves:
            if h <= sh[1] and sh[2] + w + pad <= size and h > sh[1] * .55:
                break
        else:
            y0 = shelves[-1][0] + shelves[-1][1] + pad if shelves else pad
            sh = [y0, h, pad]
            shelves.append(sh)
            assert y0 + h + pad <= size, f'アトラスが足りない: {k}'
        x0, y0 = sh[2], sh[0]
        sh[2] += w + pad
        s = SPR[k].copy()
        # 透明な所へ近い色を広げ、縮小時に縁が黒ずむのを防ぐ
        p = pad // 2
        big = np.zeros((h + 2 * p, w + 2 * p, 4))
        big[p:-p, p:-p] = s
        solid = big[..., 3] > 1 / 255
        if solid.any():
            idx = nd.distance_transform_edt(~solid, return_distances=False, return_indices=True)
            big[..., :3] = big[idx[0], idx[1], :3]
        atlas[y0 - p:y0 + h + p, x0 - p:x0 + w + p] = big
        META[k].update(x=x0, y=y0, w=w, h=h)
    used = shelves[-1][0] + shelves[-1][1] + pad
    return atlas, used


def main():
    global ONLY
    atlas, used = pack()
    os.makedirs(OUT, exist_ok=True)
    Image.fromarray((atlas * 255 + .5).astype(np.uint8), 'RGBA').save(os.path.join(OUT, 'kit.png'), optimize=True)
    with open(os.path.join(OUT, 'kit.json'), 'w') as f:
        json.dump({'size': 2048, 'sprites': dict(sorted(META.items()))}, f, separators=(',', ':'))
    print(f'{len(SPR)}枚 使用高さ {used}/2048', os.path.getsize(os.path.join(OUT, 'kit.png')) // 1024, 'KB')


ap = argparse.ArgumentParser()
ap.add_argument('--sheet')
args = ap.parse_args()
if __name__ == '__main__':
    main()
    if args.sheet:
        import preview
        preview.sheet(SPR, META, args.sheet)
