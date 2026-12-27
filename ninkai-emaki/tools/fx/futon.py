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
kaza_kage   大風車が野に落とす影（二重八枚羽根）
nagi_momiji 紅葉（4種。最後の1枚は斬られた半分）
sagi_hane   白鷺の羽（4種）
rikishi_ato 巨きな裸足の跡（上が爪先）
rikishi_te  巨きな手形（右・左。上が指先）
rikishi_ha  見えない体に貼りつく葉と砂（8種）

    python3 tools/fx/futon.py koi         鯉のぼりの染め布（textures/jutsu/koi/koi.png。色そのままの絵）
    python3 tools/fx/futon.py washi       風車の千代紙だけ（textures/jutsu/washi/ko.png 16枚×256、oo.png 4枚×512。色そのままの絵）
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


def momiji():
    """紅葉（4種。大きさの順に裂けの深さと傾きが違い、最後の1枚は斬られた半分）"""
    F, S = 32, 6
    M = F * S
    out = [np.zeros((F, F * 4)) for _ in range(4)]
    y0, x0 = (np.mgrid[0:M, 0:M] + .5) / M * 2 - 1
    for k in range(4):
        an = (-.12, .22, -.30, .05)[k]
        x, y = x0 * np.cos(an) - y0 * np.sin(an), x0 * np.sin(an) + y0 * np.cos(an)
        cy = .26
        a, r = np.arctan2(x, -(y - cy)), np.hypot(x, y - cy)
        w = a / .60
        q = np.clip(np.round(w), -3, 3)
        f = np.abs(w - q)
        L = (1.18 - .12 * np.abs(q)) * np.where(np.abs(q) > 2.5, .60, 1) * (1 + .06 * np.sin(q * 5 + k * 2))
        e = L + ((.46, .40, .50, .44)[k] * np.where(np.abs(q) > 2.5, .75, 1) - L) * np.clip(f * 2, 0, 1) ** 1.25
        e = np.where(np.abs(w) > 3.45, .13, e)
        e = e + .07 * (np.abs((r * 5 + f) % 1 - .5) * 2 - .5) * smooth(r, .3, .6)
        leaf = r < e
        stem = (np.abs(x + .16 * (y - cy) ** 2) < .035) & (y > cy - .05) & (y < cy + .60)
        vein = (f * r < .035) & (r < e * .86)
        tone = np.clip(.46 + .22 * r + .10 * np.sin(q * 2.3 + k) + .16 * (w < q), 0, 1)
        tone = np.where(vein, .92, np.where(stem & ~leaf, .22, tone))
        al = (leaf | stem).astype(float)
        if k == 3:
            al = al * (y0 < .10 + .12 * x0)
            tone = np.where((y0 > .02 + .12 * x0) & leaf, 1, tone)
        box = lambda v: v.reshape(F, S, F, S).mean((1, 3))
        A = box(al)
        for o, v in zip(out, (box(tone * al) / np.maximum(A, 1e-3), np.zeros((F, F)), np.full((F, F), .9), (A > .42).astype(float))):
            o[:, k * F:(k + 1) * F] = v
    return save('nagi_momiji', *out, {'cols': 4, 'rows': 1, 'frames': 4, 'fps': 1, 'loop': False, 'mode': 'ramp', 'filter': 'nearest'})


def sagi_hane():
    """白鷺の羽（4種。風切・雨覆い・綿羽・飾り羽）。絵の下が軸の根元"""
    F, S = 32, 6
    M = F * S
    out = [np.zeros((F, F * 4)) for _ in range(4)]
    y0, x0 = (np.mgrid[0:M, 0:M] + .5) / M * 2 - 1
    for k in range(4):
        bend = (.16, -.22, .10, .34)[k]
        v = (1 - y0) / 2        # 0=根元 1=先
        x = x0 - bend * (v - .35) ** 2 * 1.6 + bend * .2
        w = (.30, .42, .50, .15)[k] * np.sin(np.pi * np.clip((v - .12) / .88, 0, 1) ** (.62, .55, .60, .80)[k]) ** .8
        side = np.where(x < 0, .72, 1.0)
        e = np.abs(x) / np.maximum(w * side, 1e-3)
        barb = np.abs(((v * (15, 13, 9, 17)[k] - np.abs(x) * 5.5 + k) % 1) - .5) * 2
        gap = (np.sin(v * 21 + k * 3) > .90) & (e > .45) | (e > (.86, .80, .55, .5)[k]) & (barb > (.72, .66, .45, .35)[k])
        vane = (e < 1) & (v > .13) & ~gap
        shaft = (np.abs(x) < .030 - .018 * v) & (v > .02) & (v < .97)
        tone = np.clip(.80 - .24 * e + .10 * (x > 0) - .14 * (barb > .7) - .12 * (1 - v), 0, 1)
        tone = np.where(shaft, .96, tone)
        al = (vane | shaft).astype(float)
        box = lambda q: q.reshape(F, S, F, S).mean((1, 3))
        A = box(al)
        for o, q in zip(out, (box(tone * al) / np.maximum(A, 1e-3), np.zeros((F, F)), np.full((F, F), .9), (A > .40).astype(float))):
            o[:, k * F:(k + 1) * F] = q
    return save('sagi_hane', *out, {'cols': 4, 'rows': 1, 'frames': 4, 'fps': 1, 'loop': False, 'mode': 'ramp', 'filter': 'nearest'})


def _kubomi(d, M, S, rng, deep=1.0):
    """距離 d（内側が負、単位は絵の半分）から、踏み込まれた窪みの明暗を作る。光は左奥から"""
    gy, gx = np.gradient(d * M / 2)
    slope = np.exp(-(d / .055) ** 2)
    light = (gx * .6 + gy * .8) * slope
    tone = np.where(d < 0, .30 - .10 * np.clip(-d / .2, 0, 1) - .24 * light, .66 + .30 * light - 1.2 * np.clip(d - .03, 0, 1))
    al = np.where(d < 0, 1.0, np.clip(1 - d / .10, 0, 1))
    return tone, al


def _capsule(x, y, x0, y0, x1, y1, r0, r1):
    dx, dy = x1 - x0, y1 - y0
    h = np.clip(((x - x0) * dx + (y - y0) * dy) / (dx * dx + dy * dy + 1e-9), 0, 1)
    return np.hypot(x - x0 - dx * h, y - y0 - dy * h) - (r0 + (r1 - r0) * h)


def _dot(v, F, S):
    return v.reshape(F, S, F, S).mean((1, 3))


def rikishi_ato():
    """力士の裸足の跡。絵の上が爪先。五つの指が別々に沈む"""
    F, S = 96, 4
    M = F * S
    y, x = (np.mgrid[0:M, 0:M] + .5) / M * 2 - 1
    y = -y
    rng = np.random.default_rng(4)
    w = sum(np.sin(x * a + p) * np.sin(y * b + q) for a, b, p, q in rng.random((6, 4)) * [22, 22, 6, 6]) * .010
    foot = np.minimum(_capsule(x, y, -.03, -.62, .02, -.10, .25, .24), _capsule(x, y, -.10, .22, .16, .26, .28, .24))
    foot = np.minimum(foot, _capsule(x, y, -.02, -.5, .03, .2, .23, .27))
    toes = np.full_like(x, 9)
    for tx, ty, tr in ((-.30, .70, .125), (-.09, .76, .088), (.075, .735, .080), (.215, .675, .074), (.335, .585, .068)):
        toes = np.minimum(toes, np.hypot(x - tx, (y - ty) * .82) - tr)
    d = np.minimum(foot, toes) + w
    tone, al = _kubomi(d, M, S, rng)
    # 重みで走ったひび
    for k in range(9):
        a = rng.random() * 6.283
        r = np.hypot(x, y * .8)
        an = np.arctan2(y, x)
        line = np.abs(np.angle(np.exp(1j * (an - a - .35 * np.sin(r * 9 + k))))) * r
        crack = (line < .016 * np.clip(1.05 - r, 0, 1)) & (d > .02) & (r < .70 + .28 * rng.random())
        al = np.where(crack, 1, al)
        tone = np.where(crack, .10, tone)
    A = _dot(al, F, S)
    T = _dot(tone * al, F, S) / np.maximum(A, 1e-3)
    n = rng.random((F, F))
    return save('rikishi_ato', T + (n - .5) * .07, np.zeros((F, F)), .25 + .6 * n, (A > .35 + .5 * n * (A < .9)).astype(float), {'cols': 1, 'rows': 1, 'frames': 1, 'fps': 1, 'loop': False, 'mode': 'ramp', 'filter': 'nearest'})


def rikishi_te():
    """力士の手形（右・左）。絵の上が指先"""
    F, S = 96, 4
    M = F * S
    out = [np.zeros((F, F * 2)) for _ in range(4)]
    rng = np.random.default_rng(6)
    for k in range(2):
        y, x = (np.mgrid[0:M, 0:M] + .5) / M * 2 - 1
        y, x = -y * 1.2, x * 1.2
        oya = -1 if k == 0 else 1      # 親指の側
        q = np.hypot(np.maximum(np.abs(x) - .20, 0), np.maximum(np.abs(y + .03) - .20, 0) * .94) - .275
        d = q
        for i, tip in enumerate((.80, 1.0, 1.06, .94)):
            fx = (-.36 + .24 * i) * oya
            d = np.minimum(d, _capsule(x, y, fx, .34, fx + (-.14 + .093 * i) * oya, tip, .100, .088))
        d = np.minimum(d, _capsule(x, y, .40 * oya, -.14, .88 * oya, .30, .125, .095))
        d = d + sum(np.sin(x * a + p) * np.sin(y * b + r) for a, b, p, r in rng.random((6, 4)) * [22, 22, 6, 6]) * .008
        tone, al = _kubomi(d, M, S, rng)
        A = _dot(al, F, S)
        T = _dot(tone * al, F, S) / np.maximum(A, 1e-3)
        n = rng.random((F, F))
        for o, v in zip(out, (T + (n - .5) * .07, np.zeros((F, F)), .25 + .6 * n, (A > .35 + .5 * n * (A < .9)).astype(float))):
            o[:, k * F:(k + 1) * F] = v
    return save('rikishi_te', *out, {'cols': 2, 'rows': 1, 'frames': 2, 'fps': 1, 'loop': False, 'mode': 'ramp', 'filter': 'nearest'})


def rikishi_ha():
    """体に貼りつく葉（樫・柿・笹・枯れて巻いた葉・細い草・楓の欠片・砂の塊・砂粒）。R=明るさ"""
    F, S = 32, 6
    M = F * S
    out = [np.zeros((F * 2, F * 4)) for _ in range(4)]
    y, x = (np.mgrid[0:M, 0:M] + .5) / M * 2 - 1
    v = (1 - y) / 2
    for k in range(8):
        if k < 6:
            w = ((.40, .72), (.60, .62), (.17, .55), (.46, .9), (.085, .7), (.66, .8))[k]
            half = w[0] * np.sin(np.pi * np.clip((v - .10) / .88, 0, 1) ** w[1]) ** .85
            if k == 0:
                half *= 1 + .16 * np.sin(v * 34)
            if k == 3:
                x_ = x - .22 * np.sin(v * 3)
            else:
                x_ = x - (.10, -.08, .05, 0, .22, .1)[k] * (v - .3) ** 2
            if k == 5:
                half *= .55 + .45 * np.abs(np.sin(v * 8.5))
            e = np.abs(x_) / np.maximum(half, 1e-3)
            ins = (e < 1) & (v > .09)
            vein = np.abs(((v * 7 - np.abs(x_) * 2.6) % 1) - .5) > .40
            stem = (np.abs(x_) < .035) & (v > .0) & (v < .96)
            tone = .58 + .16 * (x_ > 0) - .20 * e ** 3 - .13 * vein * (k not in (2, 4))
            if k == 3:
                tone = np.where(x_ > half * .35, .28, tone + .1)      # 巻いた縁の影
            tone = np.where(stem, .84, tone)
            al = (ins | stem).astype(float)
            if k == 1:
                al *= np.hypot(x - .22, y + .1) > .11                 # 虫食い
        else:
            r = np.hypot(x, y) + .06 * np.sin(np.arctan2(y, x) * (3 + k) + k)
            al = (r < (.72 if k == 6 else .52)).astype(float)
            tone = .72 - .30 * (x + y) * .5 - .12 * (r > .4)
        A = _dot(al, F, S)
        r0, c0 = k // 4 * F, k % 4 * F
        for o, q in zip(out, (_dot(tone * al, F, S) / np.maximum(A, 1e-3), np.zeros((F, F)), np.full((F, F), .9), (A > .42).astype(float))):
            o[r0:r0 + F, c0:c0 + F] = q
    return save('rikishi_ha', *out, {'cols': 4, 'rows': 2, 'frames': 8, 'fps': 1, 'loop': False, 'mode': 'ramp', 'filter': 'nearest'})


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


# ---- 風車の千代紙。色階段は使わず、色そのままで描く。偶数=表、奇数=裏。羽根の s+t=1 が紙の切り口

def _hex(h):
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float) / 255


def _line(d, w, aa):
    return np.clip((w - np.abs(d)) / aa + .5, 0, 1)


def _asanoha(x, y, w, aa):
    """麻の葉。x,y は1で一単位。線の濃さを返す"""
    out = np.zeros_like(x)
    q3 = math.sqrt(3)
    for a in (0, 60, 120):                       # 三方向の平行線（正三角形の格子）
        c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
        d = (-s * x + c * y) / (q3 / 2)
        out = np.maximum(out, _line((d - np.round(d)) * q3 / 2, w, aa))
    # 三角の中心から頂点へ: 格子座標に直し、上向き・下向きの三角ごとに重心への線を引く
    v = y / (q3 / 2)
    u = x - v / 2
    fu, fv = u - np.floor(u), v - np.floor(v)
    up = fu + fv < 1
    px, py = fu + fv / 2, fv * q3 / 2
    for tri, sel in ((((0, 0), (1, 0), (.5, q3 / 2)), up), (((1, 0), (1.5, q3 / 2), (.5, q3 / 2)), ~up)):
        gx, gy = sum(p[0] for p in tri) / 3, sum(p[1] for p in tri) / 3
        for ax, ay in tri:
            dx, dy = gx - ax, gy - ay
            L2 = dx * dx + dy * dy
            t = np.clip(((px - ax) * dx + (py - ay) * dy) / L2, 0, 1)
            out = np.where(sel, np.maximum(out, _line(np.hypot(px - ax - t * dx, py - ay - t * dy), w, aa)), out)
    return out


def _seigaiha(x, y, rings=4, w=.055, aa=.02):
    """青海波。(線の濃さ, 鱗の中の外側からの割合)"""
    line, inner = np.zeros_like(x), np.zeros_like(x)
    done = np.zeros(x.shape, bool)
    row0 = np.floor(y * 2)
    for k in range(0, 4):                          # 手前(下)の段から塗る
        row = row0 - 1 + k
        cy = row / 2
        ox = .5 * (row % 2)
        cx = np.round(x - ox) + ox
        r = np.hypot(x - cx, (y - cy)) / .5
        hit = (r <= 1) & ~done & (y >= cy)
        ln = np.zeros_like(x)
        for j in range(rings):
            ln = np.maximum(ln, _line(r - (1 - w) + j / rings, w, aa * 2))
        line = np.where(hit, ln, line)
        inner = np.where(hit, r, inner)
        done |= hit
    return line, inner


def _flower(x, y, n=5, r=.36):
    """格子に置いた小花。(花, 芯)"""
    row = np.round(y)
    ox = .5 * (row % 2)
    cx = np.round(x - ox) + ox
    dx, dy = x - cx, y - row
    a, d = np.arctan2(dy, dx) + row * .4 + cx, np.hypot(dx, dy)
    edge = r * (.62 + .38 * np.abs(np.cos(a * n / 2)))
    return np.clip((edge - d) * 40, 0, 1), np.clip((r * .22 - d) * 60, 0, 1), np.clip((np.abs(np.sin(a * n / 2)) - .93) * 14, 0, 1) * (d < edge)


def _fibre(n, seed):
    """和紙の繊維。長い毛が不揃いに走る。-1..1"""
    rng = np.random.default_rng(seed)
    acc = np.zeros((n, n))
    for _ in range(int(n * n / 260)):
        x, y, a, L = rng.random() * n, rng.random() * n, rng.random() * 6.28, rng.uniform(.02, .10) * n
        k = np.arange(0, L)
        b = a + rng.normal(0, .9) * k / L
        px, py = (x + np.cumsum(np.cos(b))).astype(int) % n, (y + np.cumsum(np.sin(b))).astype(int) % n
        acc[py, px] += rng.choice((-1, 1)) * rng.uniform(.3, 1)
    im = Image.fromarray(((np.clip(acc, -1, 1) * .5 + .5) * 255).astype(np.uint8)).resize((n, n))
    from PIL import ImageFilter
    f = np.asarray(im.filter(ImageFilter.GaussianBlur(.6)), float) / 127.5 - 1
    yy, xx = np.mgrid[0:n, 0:n] / n
    return f * .7 + .5 * fbm(np.random.default_rng(seed + 1), 4, 4, 5, x=xx, y=yy)


def washi():
    d = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'src/main/resources/assets/ninkai/textures/jutsu/washi')
    os.makedirs(d, exist_ok=True)

    def sheet(n, seed, ground, *inks, rough=.05, border=None, big=False):
        yy, xx = (np.mgrid[0:n, 0:n] + .5) / n
        c = np.broadcast_to(_hex(ground), (n, n, 3)).copy()
        for col, m in inks:
            m = np.clip(m, 0, 1)[..., None]
            c = c * (1 - m) + _hex(col) * m
        f = _fibre(n, seed)[..., None]
        c = c * (1 + rough * f)
        if border:                                  # 切り口の細い白と、内側の線
            e = 1 - xx - yy
            m = np.clip(1.5 - np.abs(np.abs(e) - 0) * n * (.055 if not big else .035), 0, 1)[..., None]
            c = c * (1 - m) + _hex(border) * m
        return np.clip(c, 0, 1)

    def grid(n):
        yy, xx = (np.mgrid[0:n, 0:n] + .5) / n
        return xx, yy
    n = 256
    x, y = grid(n)
    aa = 5 / n
    ru = lambda k: (x * k, y * k)
    P = []
    # 0,1 朱に麻の葉
    P.append(sheet(n, 1, 'C4301F', ('A3221A', .5 + .5 * np.sin((x + y) * 9)), ('F6E3BE', _asanoha(*ru(3.4), .030, aa * 1.1)), border='F8EAD0'))
    P.append(sheet(n, 2, 'F1DDB8', ('E7C79A', .35 * _asanoha(*ru(3.4), .03, aa)), border='D9482F'))
    # 2,3 生成りに朱の水玉
    fl, co, _ = _flower(x * 4.2, y * 4.2, 5, .34)
    dots = np.clip((.27 - np.hypot(x * 4.2 - np.round(x * 4.2 - .5 * (np.round(y * 4.2) % 2)) - .5 * (np.round(y * 4.2) % 2), y * 4.2 - np.round(y * 4.2))) * 22, 0, 1)
    P.append(sheet(n, 3, 'F7ECD4', ('CF3B28', dots), border='FFF8E6'))
    P.append(sheet(n, 4, 'D2432E', ('B92F22', .4 * (np.sin((x - y) * 40) > .6)), border='F6D9B0'))
    # 4,5 藍に青海波
    ln, inn = _seigaiha(x * 4, y * 4)
    P.append(sheet(n, 5, '1F3B78', ('16295A', np.clip(1 - inn, 0, 1) * .8), ('E8EEF0', ln), border='F2EEDC'))
    P.append(sheet(n, 6, '8FB6C6', ('A9CBD4', .5 + .5 * np.sin(y * 60)), border='1F3B78'))
    # 6,7 山吹の市松
    ch = ((np.floor(x * 6) + np.floor(y * 6)) % 2)
    fl, co, _ = _flower(x * 6 - .5, y * 6 - .5, 4, .30)
    P.append(sheet(n, 7, 'E9A72E', ('F7E7BC', ch), ('C8541F', fl * (1 - ch)), border='FFF3D2'))
    P.append(sheet(n, 8, 'E27A2C', ('EE9A45', .5 + .5 * np.sin((x + y) * 26)), border='FBE3B4'))
    # 8,9 江戸紫に桜
    fl, co, sl = _flower(x * 3.4, y * 3.4, 5, .42)
    P.append(sheet(n, 9, '5B2E6E', ('F3C9D2', fl), ('C46A8E', sl), ('E9A72E', co), border='F5E2EA'))
    P.append(sheet(n, 10, 'C3A3CF', ('B48FC4', .6 * dots), border='5B2E6E'))
    # 10,11 萌黄の矢絣
    u, v = x * 5, y * 3
    ya = (v + np.abs(u - np.floor(u) - .5) * .9 + .5 * (np.floor(u) % 2)) % 1
    P.append(sheet(n, 11, '5E8A3A', ('F3ECCB', np.clip((ya - .5) * 18, 0, 1)), ('3C6428', _line(u - np.floor(u) - .5, .03, .05)), border='F6F0D8'))
    P.append(sheet(n, 12, 'EFE6C6', ('BFCF92', .5 * np.clip((ya - .5) * 18, 0, 1)), border='5E8A3A'))
    # 12 竹（u=まわり v=長さ）
    b = np.sin(x * math.pi)
    node = np.abs(((y * 2) % 1) - .5)
    P.append(sheet(n, 13, '9C8A48', ('D9C77E', np.clip(b * 1.3 - .3, 0, 1) * .9), ('6E5A2C', _line(node, .012, .01)), ('EFE3AC', _line(node - .035, .016, .01) * .8), ('7A6A34', .35 * (fbm(np.random.default_rng(5), 24, 2, 3, x=x, y=y) > .25)), rough=.03))
    # 13 芯の飾り（金の八重梅）
    a, r = np.arctan2(y - .5, x - .5), np.hypot(x - .5, y - .5) * 2
    e1 = .92 * (.80 + .20 * np.abs(np.cos(a * 4)))
    e2 = .58 * (.78 + .22 * np.abs(np.cos(a * 4 + math.pi / 2)))
    P.append(sheet(n, 14, '7A2A16', ('C8871E', np.clip((e1 - r) * 30, 0, 1)), ('F2CE66', np.clip((e1 - .07 - r) * 14, 0, 1) * np.clip(r * 1.4, 0, 1)), ('A8661A', _line(np.sin(a * 4), .10, .1) * (r > .5)), ('B5331F', np.clip((e2 - r) * 30, 0, 1)),
                   ('E8674A', np.clip((e2 - .10 - r) * 9, 0, 1) * .8), ('FFF0B0', np.clip((.20 - r) * 30, 0, 1)), rough=.03))
    # 14 白い懐紙  15 朱白の縄
    P.append(sheet(n, 15, 'F7F0DF', ('E6D6B6', .4 * (fbm(np.random.default_rng(8), 3, 3, 4, x=x, y=y) > .2)), rough=.09))
    P.append(sheet(n, 16, 'EADFC0', ('C23A2C', (np.sin((x * 1.0 + y * 6) * 2 * math.pi) > .1)), rough=.12))
    W = np.concatenate([np.concatenate(P[i:i + 4], 1) for i in range(0, 16, 4)], 0)
    Image.fromarray((W * 255 + .5).astype(np.uint8)).save(d + '/ko.png', optimize=True)
    small = Image.fromarray((W * 255 + .5).astype(np.uint8))

    # 大風車の紙。何十枚もの和紙を貼り継ぎ、金箔を散らす
    n = 512
    x, y = grid(n)
    aa = 5 / n
    rng = np.random.default_rng(77)
    joint = np.maximum(_line(x * 5 - np.round(x * 5), .016, .012), _line(y * 4 + .5 * (np.floor(x * 5) % 2) - np.round(y * 4 + .5 * (np.floor(x * 5) % 2)), .014, .010))
    tone = rng.random((8, 8))[(np.floor(y * 4 + .5 * (np.floor(x * 5) % 2))).astype(int) % 8, np.floor(x * 5).astype(int)]
    haku = np.zeros((n, n))
    for _ in range(150):                           # 金の切箔
        cx, cy, w, h, a = rng.random(), rng.random() ** 1.5, rng.uniform(.004, .016), rng.uniform(.004, .016), rng.random() * 3
        X1, Y1 = (x - cx) * math.cos(a) + (y - cy) * math.sin(a), -(x - cx) * math.sin(a) + (y - cy) * math.cos(a)
        haku = np.maximum(haku, np.clip((w - np.abs(X1)) * n * .8, 0, 1) * np.clip((h - np.abs(Y1)) * n * .8, 0, 1))
    edge = 1 - x - y
    nami, inn = _seigaiha((x - y) * 7, edge * 7 / .72, 4)
    band = np.clip((.17 - np.abs(edge)) * 60, 0, 1)
    rule = np.maximum(_line(np.abs(edge) - .185, .006, .004), _line(np.abs(edge) - .20, .002, .003))
    Q = []
    Q.append(sheet(n, 31, 'BE2C1D', ('9C1D17', .55 * tone), ('F3D9A6', _asanoha(x * 4.2, y * 4.2, .030, aa) * (1 - band)), ('F2E3C2', band), ('C23A2C', band * nami), ('F0C24E', rule), ('EDBE4A', haku * (1 - band)), ('7C1612', joint * .5), border='FFF4DA', big=True))
    kumo = np.clip((fbm(np.random.default_rng(12), 3, 3, 3, x=x, y=y) + .1) * 6, 0, 1)
    Q.append(sheet(n, 32, 'F0DDB6', ('E4C48E', .5 * tone), ('E9B4A0', .55 * kumo), ('F0C24E', haku), ('B98E58', joint * .5), ('C23A2C', rule), border='C23A2C', big=True))
    ln, inn = _seigaiha(x * 5, y * 5)
    Q.append(sheet(n, 33, '1C356E', ('14254F', np.clip(1 - inn, 0, 1) * .7 + .3 * tone), ('DCE8EE', ln * (1 - band)), ('EFE8D2', band), ('24468A', band * nami), ('F0C24E', rule), ('EDBE4A', haku * .8), ('0C1838', joint * .5), border='FFF8E6', big=True))
    Q.append(sheet(n, 34, 'C9DCDC', ('A8C4CC', .5 * tone), ('7FA6BC', .5 * kumo), ('F0C24E', haku), ('6E8C9C', joint * .5), ('24468A', rule), border='24468A', big=True))
    W = np.concatenate([np.concatenate(Q[:2], 1), np.concatenate(Q[2:], 1)], 0)
    big = Image.fromarray((W * 255 + .5).astype(np.uint8))
    big.save(d + '/oo.png', optimize=True)
    return small, big


def _blade(u, v, L=1.0):
    """正面から見た風車の羽根1枚（根元の折り返しまで含む輪郭）"""
    return (u > 0) & (v > 0) & (v < L) & (u < .42 * L * np.sin(np.pi * np.clip(1 - v / L, 0, 1) ** .62) + .02)


def kaza_kage():
    n = 256
    yy, xx = (np.mgrid[0:n * 2, 0:n * 2] + .5) / n - 1
    m = np.zeros((n * 2, n * 2), bool)
    for k in range(8):
        a = math.radians(k * 45)
        L = .92 if k % 2 == 0 else .80
        v, u = xx * math.cos(a) + yy * math.sin(a), -xx * math.sin(a) + yy * math.cos(a)
        m |= _blade(u, v, L) if k % 2 == 0 else _blade(u, v, L) & (v > .2)
    from PIL import ImageFilter
    im = Image.fromarray((m * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(5)).resize((n, n))
    a = np.asarray(im, float) / 255
    o = np.ones((n, n))
    return save('kaza_kage', o * .25, o * 0, .3 + .7 * a, a, {'mode': 'ramp', 'filter': 'linear'})


def suzu():
    """紐の鈴の色。横=明るさ(暗→照り) 縦の4段= 金 / 赤い紐 / 鳴り口の闇 / 帯の古い金。段をくっきり分けた塗り"""
    d = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'src/main/resources/assets/ninkai/textures/jutsu/washi')
    rows = [[(0, '4A2A12'), (.30, '8A5420'), (.42, 'C88A2E'), (.60, 'EDBE52'), (.78, 'FBE39A'), (.88, 'FFFBEA')],
            [(0, '4E0F14'), (.34, '8E1A1E'), (.52, 'C92E2A'), (.74, 'EE6248'), (.9, 'FFB49A')],
            [(0, '0B0706'), (.6, '1C100B'), (.9, '3A2314')],
            [(0, '3A200E'), (.32, '74441A'), (.46, 'A8701F'), (.64, 'D9A440'), (.82, 'FFE9AE')]]
    im = Image.new('RGBA', (128, 16))
    for j, st in enumerate(rows):
        for i in range(128):
            u, col = (i + .5) / 128, st[0][1]
            for k, (a, h) in enumerate(st):
                if u >= a:
                    col = h
            rgb = tuple(int(col[q:q + 2], 16) for q in (0, 2, 4))
            for y in range(4):
                im.putpixel((i, j * 4 + y), rgb + (255,))
    im.save(os.path.join(d, 'suzu.png'))


def koi():
    """鯉のぼりの染め布（textures/jutsu/koi/koi.png、256 の升を横に3つ。真鯉・緋鯉・藍）。横=頭→尾 縦=背→腹（左右は折り返し）"""
    N_, S = 256, 2
    M = N_ * S
    d = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'src/main/resources/assets/ninkai/textures/jutsu/koi')
    os.makedirs(d, exist_ok=True)
    v, u = (np.mgrid[0:M, 0:M] + .5) / M
    # 布の上の実寸（真鯉: 長さ 6.6、背から腹まで 3.3）
    X_, Y_ = u * 6.6, v * 3.3
    sheet = np.zeros((N_, N_ * 3, 4))
    gofun = _hex('f4ecd8')
    for k, (ko, naka, usu, kin) in enumerate((('0d0f18', '23283a', '5a6480', 'd9a63a'), ('8c1512', 'cf2f1e', 'f08a54', 'f6c860'), ('10265c', '1f56a0', '6fa8d0', 'e8c46a'))):
        ko, naka, usu, kin = map(_hex, (ko, naka, usu, kin))
        mix = lambda a, b, m: a * (1 - np.clip(m, 0, 1)[..., None]) + b * np.clip(m, 0, 1)[..., None]
        c = mix(np.broadcast_to(ko, (M, M, 3)), naka, (v - .02) / .42)
        c = mix(c, usu, (v - .46) / .34)
        c = mix(c, gofun, (v - .74) / .16)
        ln = lambda q, w: np.clip(1.4 - np.abs(q) / w * 1.4, 0, 1)
        # 鱗: 重なる円弧。糊で伏せた白い縁と、内のぼかし
        lx, ly = .46, .44
        body = np.clip((u - .235) / .02, 0, 1) * np.clip((.80 - u) / .03, 0, 1) * np.clip((.80 - v) / .06, 0, 1)
        best = np.full((M, M), 9.)
        shade = np.zeros((M, M))
        rim = np.zeros((M, M))
        for i in range(-1, 14):
            for j in range(-1, 9):
                cx, cy = 1.35 + i * lx, (j + .5 * (i % 2)) * ly
                r = np.hypot((X_ - cx) / .50, (Y_ - cy) / .27)
                ins = (r < 1) & (X_ > cx - .04)
                # 頭側の鱗が上に重なる
                take = ins & (i < best)
                best = np.where(take, i, best)
                shade = np.where(take, r, shade)
                rim = np.where(take, r, rim)
        sc = (best < 9) * body
        c = mix(c, usu if k else _hex('46506c'), sc * .62 * np.clip(shade * 1.3 - .45, 0, 1))
        c = mix(c, ko, sc * .50 * np.clip(.55 - shade, 0, 1) * 1.6)
        c = mix(c, gofun, sc * np.clip((rim - .86) / .05, 0, 1))
        c = mix(c, kin, sc * np.clip(1 - np.abs(rim - .72) / .05, 0, 1) * .85)
        # 頭: えら蓋・頬・口の白
        era = .200 + .035 * np.cos((v - .42) * 5.2) - .02
        head = np.clip((era - u) / .006, 0, 1)
        c = mix(c, naka * .92, head * .9 * np.clip((.70 - v) / .1, 0, 1))
        c = mix(c, usu, head * np.clip((v - .50) / .2, 0, 1) * .8)
        c = mix(c, gofun, head * np.clip((v - .66) / .1, 0, 1))
        c = mix(c, gofun, ln(u - era, .007) * np.clip((.86 - v) / .05, 0, 1))
        c = mix(c, kin, ln(u - era - .016, .005) * np.clip((.80 - v) / .05, 0, 1))
        c = mix(c, gofun, ln(u - (.150 + .02 * np.cos((v - .5) * 8)), .0035) * np.clip((v - .44) / .03, 0, 1) * np.clip((.72 - v) / .03, 0, 1))
        c = mix(c, gofun, np.clip((.026 - u) / .004, 0, 1))
        c = mix(c, _hex('b8281c'), np.clip((.012 - u) / .003, 0, 1))
        # 目: 大きな白、金の輪、黒い瞳、光
        e = np.hypot((X_ - .72) , (Y_ - 1.12))
        c = mix(c, ko, np.clip((.365 - e) / .02, 0, 1))
        c = mix(c, _hex('fffaf0'), np.clip((.325 - e) / .02, 0, 1))
        c = mix(c, kin, np.clip((.215 - e) / .02, 0, 1))
        c = mix(c, _hex('0a0a10'), np.clip((.160 - e) / .02, 0, 1))
        c = mix(c, _hex('ffffff'), np.clip((.055 - np.hypot(X_ - .66, Y_ - 1.04)) / .02, 0, 1))
        # ひげと、口もとの皺
        for a in (.0, .5):
            c = mix(c, gofun, ln(Y_ - 1.62 - a * .4 - .22 * np.sin((X_ - .2) * 3.2), .024) * (X_ > .20) * (X_ < .95 - a * .3))
        # 染めの胸びれ・腹びれ
        for cx, cy, L, w, an in ((1.62, 1.92, 1.05, .34, .30), (3.70, 2.25, .75, .26, .25)):
            dx, dy = X_ - cx, Y_ - cy
            q, t = dx * math.cos(an) + dy * math.sin(an), -dx * math.sin(an) + dy * math.cos(an)
            h = w * np.sqrt(np.clip(q / L, 0, 1)) * np.sqrt(np.clip(1.15 - q / L, 0, 1)) * 1.4
            m = (q > 0) & (np.abs(t) < h)
            c = mix(c, gofun, m * 1.)
            c = mix(c, naka, (m & (np.abs(t) < h - .035) & (q < L * 1.05)) * 1.)
            c = mix(c, usu, (m & (np.abs(t) < h - .035)) * np.clip(q / L - .25, 0, 1) * .9)
            c = mix(c, gofun, (m & (np.abs(((np.arctan2(t, q + .12) * 7) % 1) - .5) > .43)) * .85)
        # 尾: 筋
        tail = np.clip((u - .815) / .02, 0, 1)
        c = mix(c, naka, tail * np.clip(1 - abs(v - .5) * .4, 0, 1))
        c = mix(c, usu, tail * np.clip((u - .86) / .14, 0, 1) * .75)
        ray = np.abs((((v - .5) / (1 + 1.2 * (u - .8)) * 13) % 1) - .5) > .42
        c = mix(c, gofun, tail * ray * .85)
        c = mix(c, gofun, ln(u - .815, .006))
        c = mix(c, kin, ln(u - .800, .004))
        # 尾の切れ込み。先は V に割れる
        end = .895 + .105 * np.clip(np.abs(v - .5) * 2.2, 0, 1) ** .8
        a = np.clip((end - u) / .003, 0, 1)
        c = mix(c, gofun, np.clip((u - end + .012) / .004, 0, 1))
        # 木綿の織り目と、染めむら
        f = _fibre(M, 71 + k)
        c = c * (1 + .05 * f[..., None]) * (1 - .05 * (np.sin(v * M * .8) * np.sin(u * M * .8))[..., None])
        P = np.concatenate([np.clip(c, 0, 1), a[..., None]], -1)
        sheet[:, k * N_:(k + 1) * N_] = P.reshape(N_, S, N_, S, 4).mean((1, 3))
    im = Image.fromarray((np.clip(sheet, 0, 1) * 255 + .5).astype(np.uint8), 'RGBA')
    im.save(os.path.join(d, 'koi.png'))
    return im


def fuurin_e():
    """風鈴の絵（textures/jutsu/fuurin/fuurin.png、256 の升を横3・縦2）。上段=硝子の絵付け（横=ひと回り 縦=てっぺん→口、金魚・朝顔・花火） 下段=短冊（縦=上→下）"""
    from PIL import ImageDraw, ImageFont
    N_, S = 256, 4
    d = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'src/main/resources/assets/ninkai')
    os.makedirs(d + '/textures/jutsu/fuurin', exist_ok=True)
    out = Image.new('RGBA', (N_ * 3, N_ * 2))
    # 硝子の上の実寸に合わせる: 横は縦の 2.35 倍に伸びて貼られるので、絵の側で横を縮める
    KX, KY = N_ * S / 2.35, N_ * S * 1.0

    def cell(paint):
        im = Image.new('RGBA', (N_ * S, N_ * S), (0, 0, 0, 0))
        g = ImageDraw.Draw(im)
        paint(g)
        return im.resize((N_, N_), Image.LANCZOS)

    class Pen:
        """絵の座標（中心 cx、縦 0..1、横も同じ長さの単位）で描く。ひと回りの継ぎ目もまたぐ"""
        def __init__(self, g, cx, cy, an=0., k=1.):
            self.g, self.cx, self.cy, self.c, self.s, self.k = g, cx, cy, math.cos(an), math.sin(an), k

        def at(self, x, y):
            x, y = x * self.k, y * self.k
            return self.cx * N_ * S + (x * self.c - y * self.s) * KX, self.cy * KY + (x * self.s + y * self.c) * KY

        def poly(self, pts, fill):
            q = [self.at(*p) for p in pts]
            for o in (-N_ * S, 0, N_ * S):
                self.g.polygon([(a + o, b) for a, b in q], fill=fill)

        def oval(self, x, y, rx, ry, fill):
            self.poly([(x + rx * math.cos(a), y + ry * math.sin(a)) for a in np.linspace(0, 2 * math.pi, 40)], fill)

        def line(self, pts, w0, w1, fill):
            pts = [np.array(p, float) for p in pts]
            n_, a, b = len(pts), [], []
            for i, p in enumerate(pts):
                t = pts[min(i + 1, n_ - 1)] - pts[max(i - 1, 0)]
                t = np.array([-t[1], t[0]]) / (np.hypot(*t) + 1e-9)
                w = w0 + (w1 - w0) * i / (n_ - 1)
                a.append(p + t * w)
                b.append(p - t * w)
            self.poly(a + b[::-1], fill)

    AKA, DAI, KIN_, SHIRO, AI, MIZU, MIDORI, WAKA, SUMI = (214, 44, 28, 255), (244, 112, 52, 255), (250, 196, 84, 255), (255, 252, 240, 255), (30, 64, 156, 255), (84, 160, 214, 255), (34, 112, 62, 255), (122, 178, 74, 255), (26, 28, 40, 255)

    def kingyo(g):
        # 波の筋
        for k, y in enumerate((.80, .87, .94)):
            for i in range(6):
                q = Pen(g, (i + .5 * (k % 2)) / 6, y)
                q.line([(x, .018 * math.sin(x * 26)) for x in np.linspace(-.16, .16, 16)], .006, .012, MIZU if k % 2 else AI)
        for cx, cy, an, k in ((.18, .52, -.35, 1.), (.62, .60, .42, .86), (.90, .40, 2.7, .62)):
            q = Pen(g, cx, cy, an, k)
            # 尾: 三つに割れて透ける
            for a, L in ((-.55, .25), (0, .29), (.55, .25)):
                tip = [(.10 + L * math.cos(a + e), L * math.sin(a + e) * 1.1) for e in np.linspace(-.30, .30, 8)]
                q.poly([(.08, 0)] + tip, (250, 142, 92, 230))
                q.line([(.09, 0), (.10 + L * .9 * math.cos(a), L * .99 * math.sin(a))], .008, .003, AKA)
            q.poly([(-.05, -.09), (.02, -.19), (.09, -.13), (.08, -.05)], DAI)
            q.poly([(-.04, .07), (.02, .17), (.05, .08)], DAI)
            q.poly([(-.19 * math.cos(a) - .03, (.115 if math.cos(a) > -.2 else .10) * math.sin(a)) for a in np.linspace(0, 2 * math.pi, 40)], AKA)
            q.oval(-.06, .045, .09, .035, (250, 170, 120, 255))
            q.oval(-.145, -.03, .030, .030, SHIRO)
            q.oval(-.150, -.03, .017, .017, SUMI)
        for cx, h in ((.40, .34), (.44, .26), (.78, .30)):
            Pen(g, cx, 1.0).line([(.03 * math.sin(t * 7), -h * t) for t in np.linspace(0, 1, 16)], .016, .002, MIDORI)

    def asagao(g):
        # つる
        for x0 in (0., .5):
            q = Pen(g, x0 + .25, .56)
            q.line([(x, .13 * math.sin(x * 6.0)) for x in np.linspace(-.60, .60, 40)], .009, .009, MIDORI)
            for x, a in ((-.44, -.8), (-.10, 2.3), (.40, .7)):
                p = Pen(g, x0 + .25 + x / 2.35, .56 + .13 * math.sin(x * 6.0), a)
                p.poly([(0, 0), (.05, -.10), (.14, -.12), (.15, -.04), (.25, 0), (.15, .04), (.14, .12), (.05, .10)], MIDORI)
                p.line([(.02, 0), (.21, 0)], .007, .002, WAKA)
            t = Pen(g, x0 + .32, .30)
            t.line([(.05 * (1 - k) * math.cos(k * 15), .05 * (1 - k) * math.sin(k * 15) - .10 * k) for k in np.linspace(0, 1, 40)], .007, .003, WAKA)
        for cx, cy, r, c, c2 in ((.14, .46, .175, AI, MIZU), (.42, .68, .150, (150, 44, 132, 255), (226, 138, 200, 255)), (.66, .42, .165, AI, MIZU), (.90, .66, .140, AKA, (250, 160, 140, 255))):
            q = Pen(g, cx, cy)
            ring = lambda k: [(r * k * (1 + .045 * math.cos(5 * a)) * math.cos(a), r * k * (1 + .045 * math.cos(5 * a)) * math.sin(a)) for a in np.linspace(0, 2 * math.pi, 60)]
            q.poly(ring(1.0), SHIRO)
            q.poly(ring(.90), c)
            q.poly(ring(.55), c2)
            star = []
            for i in range(10):
                a, k = i * math.pi / 5 - math.pi / 2, (.80 if i % 2 == 0 else .17)
                star.append((r * k * math.cos(a), r * k * math.sin(a)))
            q.poly(star, SHIRO)
            q.oval(0, 0, r * .12, r * .12, KIN_)

    def hanabi(g):
        for cx, cy, r, cs in ((.17, .46, .27, (AKA, KIN_)), (.52, .60, .21, (AI, MIZU)), (.80, .42, .24, (DAI, KIN_)), (.36, .84, .10, (MIDORI, WAKA)), (.98, .82, .11, (AKA, DAI))):
            q = Pen(g, cx, cy)
            m = 14 if r > .15 else 9
            for i in range(m):
                a = i * 2 * math.pi / m
                q.line([(k * r * math.cos(a), k * r * math.sin(a) + .10 * r * k * k) for k in np.linspace(.22, .86, 8)], .005, .011, cs[0])
                q.oval(r * 1.0 * math.cos(a), r * math.sin(a) + .10 * r, .017, .017, cs[1])
                if r > .15:
                    b = a + math.pi / m
                    q.line([(k * r * math.cos(b), k * r * math.sin(b)) for k in np.linspace(.16, .50, 6)], .004, .009, cs[1])
            q.oval(0, 0, .020, .020, SHIRO)

    for i, f in enumerate((kingyo, asagao, hanabi)):
        out.paste(cell(f), (i * N_, 0))
    # 短冊: 生漉きの紙。上下の色帯と、筆の一字
    for i, (ch, col) in enumerate((('涼', (196, 40, 30)), ('風', (28, 62, 150)), ('音', (32, 104, 66)))):
        n_ = N_ * 2
        im = Image.new('RGB', (n_, n_), (246, 238, 218))
        g = ImageDraw.Draw(im)
        g.rectangle((0, 0, n_, n_ * .16), fill=col)
        g.rectangle((0, n_ * .185, n_, n_ * .20), fill=(214, 170, 78))
        g.rectangle((0, n_ * .80, n_, n_ * .815), fill=(214, 170, 78))
        g.rectangle((0, n_ * .84, n_, n_), fill=col)
        # 短冊は細長いので、字は縦に潰して書いておく
        f = ImageFont.truetype(d + '/font/fude.ttf', 420)
        t = Image.new('L', (560, 620), 0)
        ImageDraw.Draw(t).text((280, 310), ch, font=f, fill=255, anchor='mm')
        t = t.crop(t.getbbox()).resize((int(n_ * .80), int(n_ * .80 * .27)), Image.LANCZOS)
        im.paste((24, 22, 28), (int(n_ * .10), int(n_ * .50 - t.height / 2)), t)
        a = np.asarray(im.resize((N_, N_), Image.LANCZOS)).astype(float) / 255
        a = a * (1 + .06 * _fibre(N_, 91 + i)[..., None])
        out.paste(Image.fromarray((np.clip(a, 0, 1) * 255).astype(np.uint8)), (i * N_, N_))
    out.save(d + '/textures/jutsu/fuurin/fuurin.png')
    return out


if __name__ == '__main__':
    if sys.argv[1:2] == ['fuurin']:
        im = fuurin_e()
        if len(sys.argv) > 2:
            W = Image.new('RGB', im.size, (120, 170, 190))
            W.paste(im, (0, 0), im)
            W.save(sys.argv[2])
        sys.exit()
    if sys.argv[1:2] == ['koi']:
        im = koi()
        if len(sys.argv) > 2:
            W = Image.new('RGB', im.size, (90, 140, 190))
            W.paste(im, (0, 0), im)
            W.save(sys.argv[2])
        sys.exit()
    if sys.argv[1:] == ['mode']:
        mode_icons()
        sys.exit()
    if sys.argv[1:2] == ['washi']:
        ims = washi()
        suzu()
        kaza_kage()
        if len(sys.argv) > 2:
            W = Image.new('RGB', (2064, 1024))
            W.paste(ims[0], (0, 0))
            W.paste(ims[1], (1040, 0))
            W.save(sys.argv[2])
        sys.exit()
    made = [hana(), fude(), nuno(), kusa(), sakura(), hanabira(), kaishi(), tsuki(), kaza_kage(), momiji(), sagi_hane(), rikishi_ato(), rikishi_te(), rikishi_ha()]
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
