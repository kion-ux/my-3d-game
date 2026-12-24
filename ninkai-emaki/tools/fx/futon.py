#!/usr/bin/env python3
"""風遁の絵筆。R=熱 G=加算 B=侵食順 A=濃さ

    python3 tools/fx/futon.py [確認用の一覧.png]

tile/hana   桜の花びらを敷き詰めた流れ。すき間は抜けている。u, v とも継ぎ目なし
tile/fude   乾いた大筆の払い。u=筆の走る向き。毛の筋ごとに掠れて欠ける
tile/nuno   風をはらんだ薄絹。v 方向の襞と、裾の波模様（v=1 が裾）
kusa        風に伏した草の株（4種）。絵の左が根元、右が穂先
sakura      正面を向いた一重の桜（4段階に散る）
hanabira    桜の花びら1枚を大きく（4種。絵の下が根元、上に切れ込み）。FxDraw#mesh で折って使う
kaishi      風に飛ぶ懐紙（4種。白紙・走り書き・絵・破れ）
tsuki       満ちてゆく月（8コマ。三日月→満月）
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image

from tiles import N, X, Y, even, fbm, norm, smooth

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx')


def save(name, r, g, b, a, meta):
    im = Image.fromarray((np.clip(np.stack([r, g, b, a], -1), 0, 1) * 255 + .5).astype(np.uint8), 'RGBA')
    im.save(os.path.join(ROOT, name + '.png'))
    json.dump(meta, open(os.path.join(ROOT, name + '.json'), 'w'), separators=(',', ':'))
    return name, im


def tile(name, r, g, b, a):
    return save('tile/' + name, r, g, b, a, {'tile': True, 'mode': 'ramp', 'filter': 'linear'})


def petal_field(x, y):
    """桜の花びら1枚。x=幅 y=長さ（根元 -1 → 先 1）。(内側か, 明るさ) を返す"""
    t = np.clip((y + 1) / 2, 0, 1)
    w = .88 * np.sin(np.pi * t ** .72) ** .8 + .02
    tip = 1 - .30 * np.exp(-(x / .13) ** 2) - .16 * (x / .6) ** 2      # 先の切れ込み
    ins = (np.abs(x) < w) & (y > -1) & (y < tip)
    tone = .84 - .34 * (1 - t) ** 1.6 + .10 * np.sign(x) * np.minimum(1, np.abs(x) * 3) - .16 * np.exp(-(x / .05) ** 2) * (1 - t) - .10 * (np.abs(x) > w - .10)
    return ins, tone


def hana():
    S = 3
    M = N * S
    rng = np.random.default_rng(315)
    r, b, a = np.full((M, M), .5), np.zeros((M, M)), np.zeros((M, M))
    count = 118
    for k in range(count):
        cx, cy, an = rng.random() * M, rng.random() * M, rng.normal(0, .75) + (np.pi if rng.random() < .5 else 0) + np.pi / 2
        size = rng.uniform(.040, .072) * M
        flat = rng.uniform(.35, 1)      # 傾いて細く見える花びら
        R = int(size * 1.3)
        yy, xx = np.mgrid[-R:R + 1, -R:R + 1].astype(float) / size
        ca, sa = np.cos(an), np.sin(an)
        px, py = (xx * ca + yy * sa) / flat, -xx * sa + yy * ca
        ins, tone = petal_field(px, py)
        sh = petal_field(px + .10, py + .14)[0]
        iy, ix = (np.arange(-R, R + 1) + int(cy)) % M, (np.arange(-R, R + 1) + int(cx)) % M
        g = np.ix_(iy, ix)
        shade = rng.uniform(-.17, .12) * (1 if k > count * .4 else 2)
        r[g] = np.where(sh & (a[g] > 0) & ~ins, r[g] * .80, r[g])        # 重なりの影
        r[g] = np.where(ins, tone + shade, r[g])
        b[g] = np.where(ins, .10 + .88 * ((k * .618) % 1), b[g])
        a[g] = np.where(ins, 1, a[g])
    box = lambda v: v.reshape(N, S, N, S).mean((1, 3))
    A = box(a)
    return tile('hana', box(r * a) / np.maximum(A, 1e-3), np.zeros((N, N)), np.where(A > .02, box(b * a) / np.maximum(A, 1e-3), 0), smooth(A, .25, .75))


def fude():
    """毛の1本ごとに墨の含みが違う。乾いた毛から先に掠れる"""
    rng = np.random.default_rng(88)
    hair = even(fbm(rng, 1, 46, 3, .6) + .30 * fbm(rng, 2, 12, 2))
    pool = norm(fbm(rng, 2, 5, 3))
    skip = norm(fbm(rng, 5, 34, 3))
    tone = .30 + .46 * pool + .24 * (hair - .5) + .10 * (skip - .5)
    order = np.clip(.55 * even(.75 * hair + .55 * skip) + .45 * even(hair), .02, 1)
    return tile('fude', tone, smooth(tone, .8, 1), order, np.ones((N, N)))


def nuno():
    """張った薄絹。縦の襞、織りの細い横糸、裾に青海波"""
    rng = np.random.default_rng(5)
    warp = fbm(rng, 2, 2, 3) * .035
    fold = .5 + .5 * np.cos(2 * np.pi * (X * 5 + warp * 6 + .25 * np.sin(2 * np.pi * X)))
    tone = .52 + .26 * fold ** 1.4 - .10 * (1 - fold) ** 3 + .06 * norm(fbm(rng, 3, 5, 3)) + .025 * np.cos(2 * np.pi * Y * 64)
    # 裾の文様: 二重の線と青海波
    n = 12
    band = (Y > .70) & (Y < .93)
    q = (Y - .70) / .23 * 3
    row = np.floor(q)
    best = np.full_like(X, .0)
    for dr in (1, 0):
        rr = row + dr
        fx = X * n + (rr % 2) * .5
        dx, dy = (fx - np.floor(fx) - .5) * 2, rr - q + 0
        rad = np.hypot(dx, dy * 1.0)
        ins = rad < 1.02
        ring = (np.abs(rad - .96) < .10) | (np.abs(rad - .62) < .08) | (np.abs(rad - .30) < .08)
        best = np.where(ins, np.where(ring, 1.0, .25), best)
    tone = np.where(band, tone * .60 + .30 * (best > .5), tone)
    line = (np.abs(Y - .685) < .010) | (np.abs(Y - .945) < .012) | (np.abs(Y - .660) < .004)
    tone = np.where(line, .95, tone)
    order = np.clip(.60 * even(fbm(rng, 6, 6, 4)) + .40 * fold, .02, 1)
    return tile('nuno', tone, np.where(line, .6, 0), order, np.ones_like(X))


def kusa():
    F, S = 64, 4
    M = F * S
    out = [np.zeros((F, F * 4)) for _ in range(4)]
    for k in range(4):
        rng = np.random.default_rng(40 + k)
        r, b, a = np.zeros((M, M)), np.zeros((M, M)), np.zeros((M, M))
        yy, xx = np.mgrid[0:M, 0:M] / M
        for i in range(8 + k % 2 * 2):
            y0, L, lift = .80 + rng.uniform(-.05, .05), rng.uniform(.55, .92), rng.uniform(.10, .56)
            w, sh = rng.uniform(.022, .038), rng.uniform(-.10, .14)
            for t in np.linspace(0, 1, 90):
                px, py = .04 + rng.uniform(0, 1e-6) + L * t ** .92, y0 - lift * (1.7 * t - 1.25 * t * t) + .02 * np.sin(t * 6 + i)
                ww = w * (1 - t) ** .7 + .003
                m = np.hypot(xx - px, yy - py) < ww
                r[m], a[m], b[m] = np.clip(.26 + .55 * t + sh + .12 * ((yy[m] - py) < 0), 0, 1), 1, .15 + .75 * rng.random() * .3 + .5 * (1 - t)
        box = lambda v: v.reshape(F, S, F, S).mean((1, 3))
        A = box(a)
        for o, v in zip(out, (box(r) / np.maximum(A, 1e-3), np.zeros((F, F)), box(b) / np.maximum(A, 1e-3), (A > .4).astype(float))):
            o[:, k * F:(k + 1) * F] = v
    return save('kusa', *out, {'cols': 4, 'rows': 1, 'frames': 4, 'fps': 1, 'loop': False, 'mode': 'ramp', 'filter': 'nearest'})


def sakura():
    F, S = 64, 4
    M = F * S
    out = [np.zeros((F, F * 4)) for _ in range(4)]
    y, x = (np.mgrid[0:M, 0:M] + .5) / M * 2 - 1
    for k in range(4):
        r, b, a = np.full((M, M), .5), np.zeros((M, M)), np.zeros((M, M))
        for i in range(5):
            if (k == 2 and i in (1,)) or (k == 3 and i in (1, 3, 4)):
                continue
            an = i * 2 * np.pi / 5 + (.05 * i if k else 0)
            L, off = .47, .46 + .05 * k
            cx, cy = np.sin(an) * off, -np.cos(an) * off
            u, v = x - cx, y - cy
            px, py = u * np.cos(an) + v * np.sin(an), u * np.sin(an) - v * np.cos(an)
            ins, tone = petal_field(px / (L * .92), py / L)
            r = np.where(ins, tone + .05 * (i % 2), r)
            b = np.where(ins, .95 - .15 * i, b)
            a = np.where(ins, 1, a)
        rad, th = np.hypot(x, y), np.arctan2(y, x)
        if k < 3:
            st = (rad < .34) & (np.abs(((th / (2 * np.pi) * 15) % 1) - .5) < .10) | (np.abs(rad - .34) < .035) & (np.abs(((th / (2 * np.pi) * 15) % 1) - .5) < .22)
            r = np.where(st & (a > 0), .16, r)
            r = np.where(rad < .09, .10, r)
        box = lambda v: v.reshape(F, S, F, S).mean((1, 3))
        A = box(a)
        for o, v in zip(out, (box(r * a) / np.maximum(A, 1e-3), np.zeros((F, F)), box(b * a) / np.maximum(A, 1e-3), (A > .5).astype(float))):
            o[:, k * F:(k + 1) * F] = v
    return save('sakura', *out, {'cols': 4, 'rows': 1, 'frames': 4, 'fps': 1, 'loop': False, 'mode': 'ramp', 'filter': 'nearest'})


def hanabira():
    F, S = 32, 8
    M = F * S
    out = [np.zeros((F, F * 4)) for _ in range(4)]
    y, x = (np.mgrid[0:M, 0:M] + .5) / M * 2 - 1
    for k in range(4):
        rng = np.random.default_rng(60 + k)
        wid, lean = (1.0, .86, .94, .74)[k], (0, .10, -.08, .05)[k]
        px, py = (x - lean * (1 - y * y)) / wid, -y / .97
        ins, _ = petal_field(px, py)
        t = (py + 1) / 2
        an = np.arctan2(px, t + .25)
        vein = np.abs(((an * 5.2 + .5) % 1) - .5) < .07
        tone = .34 + .60 * t ** .8 - .10 * vein * t - .12 * (np.abs(px) < .045) * (1 - t) + .06 * np.sign(px) - .30 * np.exp(-(t / .16) ** 2)
        order = np.clip(.25 + .5 * t + .2 * rng.random(), 0, 1)
        box = lambda v: v.reshape(F, S, F, S).mean((1, 3))
        A = box(ins.astype(float))
        for o, v in zip(out, (np.round(box(tone * ins) / np.maximum(A, 1e-3) * 14) / 14, np.zeros((F, F)), box(order * ins) / np.maximum(A, 1e-3), (A > .5).astype(float))):
            o[:, k * F:(k + 1) * F] = v
    return save('hanabira', *out, {'cols': 4, 'rows': 1, 'frames': 4, 'fps': 1, 'loop': False, 'mode': 'ramp', 'filter': 'nearest'})


def kaishi():
    """薄い和紙。漉きむらと折り目、走り書きの墨"""
    F = 48
    out = [np.zeros((F, F * 4)) for _ in range(4)]
    y, x = (np.mgrid[0:F, 0:F] + .5) / F
    for k in range(4):
        rng = np.random.default_rng(70 + k)
        fib = np.zeros((F, F))
        for _ in range(40):
            cx, cy, an = rng.random(), rng.random(), rng.random() * 3.1
            d = np.abs((x - cx) * np.sin(an) - (y - cy) * np.cos(an)) + .8 * np.maximum(0, np.abs((x - cx) * np.cos(an) + (y - cy) * np.sin(an)) - .06)
            fib = np.maximum(fib, d < .012)
        tone = .86 - .05 * fib + .05 * (y < .5) - .10 * (np.abs(y - .5) < .013) - .06 * (np.abs(x - .5) < .013)
        mask = (x > .04) & (x < .96) & (y > .04) & (y < .96)
        if k in (1, 3):          # 縦書きの草書
            for c in range(4):
                cx, yy = .80 - .19 * c, .16
                end = rng.uniform(.62, .90)
                while yy < end:
                    w = .035 + .03 * rng.random()
                    wob = cx + .035 * np.sin((y - yy) * 60 + c) * rng.uniform(.4, 1.2)
                    h = rng.uniform(.05, .13)
                    tone = np.where((np.abs(x - wob) < w * .5) & (y > yy) & (y < yy + h), .10, tone)
                    tone = np.where((np.abs(y - yy - h * .4) < .012) & (np.abs(x - cx) < w * 1.5), .16, tone)
                    yy += h + rng.uniform(.02, .05)
        if k == 2:               # 墨絵の山と朱印のあたり
            r1 = y > .62 - .30 * np.exp(-((x - .42) / .20) ** 2) - .12 * np.exp(-((x - .75) / .12) ** 2)
            tone = np.where(r1 & (y < .72), .16 + 1.6 * np.clip(y - .40, 0, .3), tone)
            tone = np.where((np.hypot(x - .72, y - .22) < .09) & (np.hypot(x - .72, y - .22) > .06), .30, tone)
        if k == 3:
            mask &= (x + y * .5 + .05 * np.sin(y * 40)) < 1.18
        for o, v in zip(out, (tone, np.zeros((F, F)), np.clip(norm(fbm_small(rng, F)) * .9 + .05, 0, 1), mask.astype(float))):
            o[:, k * F:(k + 1) * F] = v
    return save('kaishi', *out, {'cols': 4, 'rows': 1, 'frames': 4, 'fps': 1, 'loop': False, 'mode': 'ramp', 'filter': 'nearest'})


def tsuki():
    """満ちてゆく月。8コマで三日月から満月へ。欠けた側は細い輪だけ残す"""
    F = 64
    out = [np.zeros((F, F * 8)) for _ in range(4)]
    y, x = (np.mgrid[0:F, 0:F] + .5) / F * 2 - 1
    y = -y
    a = math.radians(24)
    u, v = x * math.cos(a) - y * math.sin(a), x * math.sin(a) + y * math.cos(a)
    R = .90
    d = np.hypot(x, y)
    sea = norm(fbm_small(np.random.default_rng(12), F))
    for k in range(8):
        phase = (k + .7) / 7.7                      # 1 で満月
        c = math.cos(math.pi * phase)               # 明暗境界の楕円
        lit = (d < R) & (u > c * np.sqrt(np.clip(R * R - v * v, 0, None)) - (.02 if k < 7 else 9))
        ring = (d < R) & (d > R - .045)
        tone = .90 - .30 * (sea > .58) * (d < .78) - .10 * (sea > .74) + .08 * (d > R - .10)
        tone = np.where(ring & ~lit, .52, tone)
        for o, w in zip(out, (tone, np.zeros((F, F)), np.clip(sea * .9 + .05, 0, 1), (lit | ring).astype(float))):
            o[:, k * F:(k + 1) * F] = w
    return save('tsuki', *out, {'cols': 8, 'rows': 1, 'frames': 8, 'fps': 1, 'loop': False, 'mode': 'ramp', 'filter': 'nearest'})


def fbm_small(rng, F):
    v = np.zeros((F, F))
    for f in (3, 6, 12):
        g = rng.random((f + 1, f + 1))
        i = np.linspace(0, f - 1e-6, F)
        a, b = i.astype(int), i % 1
        v += (g[np.ix_(a, a)] * np.outer(1 - b, 1 - b) + g[np.ix_(a, a + 1)] * np.outer(1 - b, b) + g[np.ix_(a + 1, a)] * np.outer(b, 1 - b) + g[np.ix_(a + 1, a + 1)] * np.outer(b, b)) / f
    return v


def mode_icons():
    """術装・大扇の三つの技のしるし（HUD のスロット用）。扇の折り目がそのまま風になる"""
    sys.path.insert(0, os.path.join(os.path.dirname(HERE), 'icons'))
    from nkicon import P, Icon, Layer, Ribbon, XX, YY, arc, disc, ink, poly, ramp
    from nkicon.more_1 import wind
    INKC = '#04161a'
    WIND = ramp('#14204a #35548e #7fa3c4 #c6d8dc #f3f2e6 #ffffff')
    PAPER = ramp('#3a0a1c #6e1424 #a42428 #cc3e2e #e86848 #ffa078')
    LIGHT = ramp('#b8a494 #e6dccc #fffaf0 #ffffff')

    def fan(l, pv, r0, r1, a0, a1, n, rmp, tone=.62, gold=True):
        x, y = XX - pv[0], YY - pv[1]
        r, th = np.hypot(x, y), np.degrees(np.arctan2(y, x))
        th = (th - a0) % 360 + a0
        k = (th - a0) / (a1 - a0) * n
        fr = k - np.floor(k)
        edge = r1 + 1.4 * np.where(fr < .5, fr * 2, 2 - fr * 2)
        m = ((th > a0) & (th < a1) & (r > r0) & (r < edge)).astype(np.float32)
        l.fill(m, rmp, np.clip(tone + np.where(fr < .5, .17, -.17) + .2 * (r - r0) / (r1 - r0), .04, .97), line=1.1, ink='#0a0a1e')
        if gold:
            l.fill(m * (r > edge - 2.2), P.GOLD, .72, thr=.45)
        return m

    def crescent(l, c, q, rot=0):
        o = (c[0] + math.cos(math.radians(rot)) * q * .55, c[1] + math.sin(math.radians(rot)) * q * .55)
        l.fill(np.clip(disc(c, q) - disc(o, q * .92), 0, 1), LIGHT, .8, line=.7, ink='#0a1230')

    def nagi():
        ic = Icon(ink('futon', 71, (32, 34), 'slash', -8, power=1.1))
        l = Layer()
        fan(l, (32, 66), 34, 52, -152, -28, 15, WIND, .60, False)
        fan(l, (32, 66), 12, 28, -146, -34, 11, PAPER)
        l.fill(disc((32, 62), 3.4), P.GOLD, .7, line=.9, ink='#16060e')
        crescent(l, (32, 23), 5.4, -40)
        l.outline('#0a0a10', 1.2)
        ic.put(l)
        f = Layer()
        wind(f, [(4, 40), (14, 18), (34, 8), (58, 16)], 4.4, seed=3, line=.9, ink=INKC, tone=.85)
        ic.put(f)
        return ic

    def ren():
        ic = Icon(ink('futon', 72, (32, 32), 'slash', -35, power=1.1))
        l = Layer()
        ax = np.array([.80, -.60])
        nm = np.array([.60, .80])
        for i in range(6):
            c = np.array([13., 48.]) + ax * i * 8.6
            w = 19 - i * 3.0
            p = [tuple(c + nm * w * math.cos(t) + ax * w * .42 * math.sin(t)) for t in np.linspace(-.25, math.pi + .5, 14)]
            wind(l, p, 7.2 - i * .75, rmp=WIND, seed=20 + i, line=1., ink=INKC, tone=.44 + .09 * i)
        l.fill(poly([(63, 5), (52, 11), (56, 18)]), WIND, .9, line=.9, ink=INKC)
        crescent(l, (17, 25), 5.2, 20)
        crescent(l, (40, 52), 4.4, 60)
        l.outline('#0a0a10', 1.2)
        ic.put(l)
        return ic

    def oroshi():
        ic = Icon(ink('futon', 73, (32, 40), 'splash', 0, power=1.1))
        l = Layer()
        fan(l, (32, -4), 14, 34, 22, 158, 13, PAPER, .58)
        for i, (x, w) in enumerate(((18, 5.5), (32, 7.5), (46, 5.5))):
            wind(l, [(x, 30), (32 + (x - 32) * 1.05, 42), (32 + (x - 32) * 1.35, 55)], w, rmp=WIND, seed=30 + i, line=1., ink=INKC, tone=.72)
        l.fill(disc((32, 19), 5.2), LIGHT, .8, line=.7, ink='#0a1230')
        for s in (-1, 1):
            wind(l, [(32 + s * 6, 58), (32 + s * 18, 60), (32 + s * 27, 54), (32 + s * 24, 47)], 5.4, rmp=WIND, seed=36 + s, line=1., ink=INKC, tone=.66)
        l.outline('#0a0a10', 1.2)
        ic.put(l)
        return ic
    d = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'src/main/resources/assets/ninkai/textures/jutsu/mode')
    os.makedirs(d, exist_ok=True)
    out = []
    for i, f in enumerate((nagi, ren, oroshi)):
        im = f().image()
        im.save(f'{d}/ohougi_{i + 1}.png')
        out.append(im)
    return out


if __name__ == '__main__':
    if sys.argv[1:] == ['mode']:
        mode_icons()
        sys.exit()
    made = [hana(), fude(), nuno(), kusa(), sakura(), hanabira(), kaishi(), tsuki()]
    if len(sys.argv) > 1:
        W = Image.new('RGB', (1300, 800), (70, 100, 70))
        x = y = 0
        for n, im in made:
            r, g, b, a = im.split()
            q = Image.merge('RGBA', (r, r, r, a))
            if q.width == q.height:
                q = q.resize((420, 420))
            else:
                q = q.resize((q.width * 2, q.height * 2), Image.NEAREST)
            if x + q.width > 1300:
                x, y = 0, y + 430
            W.paste(q, (x, y), q)
            x += q.width + 10
        W.save(sys.argv[1])
