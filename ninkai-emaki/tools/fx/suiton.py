#!/usr/bin/env python3
"""水遁の絵筆: 浮世絵の波から起こした模様と絵。R=熱 G=加算 B=侵食順 A=濃さ

    python3 tools/fx/suiton.py [確認用の一覧.png]

tile/nami   波の胴を走る藍の縞。u=流れの向き
tile/tsume  波頭の泡の爪。v=0 が根元の泡、v=1 が爪の先。u 方向に継ぎ目なし
mizu_hikari 水玉の窓の照り返し
suyari      すやり霞の帯が縦に3種。指のように丸く伸びた端（絵巻の霞）
matsukage   霧の奥の松の影が横に3本。立てた筆で掃いた墨の濃淡
mizu_kire   壁に残る濡れた切り筋（横一文字。下へ滴る）
"""
import json
import os
import sys

import numpy as np
from PIL import Image

from tiles import N, X, Y, even, fbm, norm, smooth

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx')


def save(name, r, g, b, a, meta):
    im = Image.fromarray((np.clip(np.stack([r, g, b, a], -1), 0, 1) * 255 + .5).astype(np.uint8), 'RGBA')
    im.save(os.path.join(ROOT, name + '.png'))
    json.dump(meta, open(os.path.join(ROOT, name + '.json'), 'w'), separators=(',', ':'))
    return name, im


def tile(name, r, g, b, a):
    return save('tile/' + name, r, g, b, a, {'tile': True, 'mode': 'ramp', 'filter': 'linear'})


def nami():
    """太い藍と細い白が、寄っては分かれて流れる"""
    rng = np.random.default_rng(1831)
    warp = fbm(rng, 2, 3, 3) * .085 + fbm(rng, 4, 8, 2) * .018
    fat = norm(fbm(rng, 2, 5, 3))
    p = (Y + warp) * 7
    f, k = p - np.floor(p), np.floor(p).astype(int) % 7
    tone = np.array([0, .07, -.03, .05, -.05, .03, -.02])[k]
    w0, w1 = .26 + .34 * fat, .50 + .34 * fat  # 藍の帯の幅、淡い帯の終わり
    s = .035
    deep = 1 - smooth(f, w0 - s, w0 + s)
    pale = smooth(f, w0 - s, w0 + s) * (1 - smooth(f, w1 - s, w1 + s))
    white = smooth(f, w1 - s, w1 + s) * smooth(1 - f, 0, .10)
    taper = smooth(norm(fbm(rng, 3, 6, 3)), .20, .55)
    ink = 1 - smooth(np.minimum(f, 1 - f), 0, .045)
    r = deep * (.24 + tone) + pale * (.50 + tone) + white * (.62 + .36 * taper)
    r = r + (1 - deep - pale - white).clip(0) * .30 - ink * .16 * (1 - white)
    r *= .93 + .10 * norm(fbm(rng, 6, 10, 3))
    # 侵食では藍の帯から先に抜け、白い筋が最後まで残る
    order = np.clip(white * (.55 + .45 * taper) + pale * .34 + deep * .10 + .22 * norm(fbm(rng, 4, 7, 4)), .02, 1)
    return tile('nami', r, white * taper, order, np.ones_like(r))


def claw(out, x, y, a, L, r0, curl, depth, rng, n=90):
    """1本の泡の爪。(x,y) から角度 a で伸び、curl だけ巻き込む。背に小さな爪が並ぶ"""
    kids = {0: (20, 38, 54, 68, 80), 1: (36, 62)}.get(depth, ())
    for i in range(n + 1):
        s = i / n
        t = a - curl * s ** 1.7
        x += np.cos(t) * L / n
        y += np.sin(t) * L / n
        out.append((x, y, r0 * (1 - s ** 1.4) ** .9 + .0015, s, depth))
        if i in kids:
            q = 1 - .45 * s
            claw(out, x + np.cos(t + 1.57) * r0 * (1 - s) * .5, y + np.sin(t + 1.57) * r0 * (1 - s) * .5, t + .80, L * (.40 if depth == 0 else .5) * q, r0 * .50 * q + .003, 1.9, depth + 1, rng, 90)


def tsume():
    S = 3
    n = N * S
    yy, xx = (np.mgrid[0:n, 0:n] + .5) / n
    rng = np.random.default_rng(36)
    P = []
    for u, L, tall, r0 in ((.02, .66, .16, .088), (.20, .40, .20, .058), (.36, .56, .16, .076), (.53, .36, .22, .052), (.68, .74, .14, .094), (.88, .42, .20, .060)):
        claw(P, u, tall, 1.85 + rng.uniform(-.10, .10), L, r0, 2.7 + rng.uniform(-.2, .2), 0, rng)
    for i in range(20):  # 根元のもくもくした泡
        P.append((i / 20 + rng.uniform(-.015, .015), .14 + rng.uniform(-.02, .09), rng.uniform(.045, .075), 0, 0))
    for i in range(26):  # 爪の先から離れた雫
        P.append((rng.random(), rng.uniform(.60, .93), rng.uniform(.009, .019), 1, 3))
    d = np.full((n, n), 9.0)
    lum = np.zeros((n, n))
    for x, y, r, s, dep in P:
        m = int((r + .03) * n) + 2
        cx, cy = int(x * n), int(y * n)
        ys = np.arange(max(0, cy - m), min(n, cy + m))
        if not len(ys):
            continue
        xs = np.arange(cx - m, cx + m)
        gx, gy = np.meshgrid((xs + .5) / n - x, (ys + .5) / n - y)
        q = np.hypot(gx, gy) - r
        ix = np.ix_(ys, xs % n)
        old = d[ix]
        near = q < old
        d[ix] = np.where(near, q, old)
        lum[ix] = np.where(near, (gy - gx * .8) / (r + 1e-6), lum[ix])  # 巻いた内側は影、背は白
    d = np.minimum(d, yy - .14)
    body = d < 0
    h = np.where(lum > -.18, .95, np.where(lum > -.62, .74, .60))
    h = np.where(yy < .14, .90, h)
    h = np.where((np.abs(d + .026) < .0045) & (yy > .15), np.minimum(h, .52), h)
    h = np.where((d > -.0105) & body & (yy > .15), .17, h)
    box = lambda v: v.reshape(N, S, N, S).mean((1, 3))
    a = box(body.astype(float))
    r = box(h * body) / np.maximum(a, 1e-3)
    noise = norm(fbm(np.random.default_rng(5), 5, 5, 4))
    order = np.clip((1.02 - Y) * .72 + .34 * noise, .03, 1)
    return tile('tsume', r, np.where(r > .8, .5, 0), order, a)


def hikari():
    n, S = 64, 6
    y, x = ((np.mgrid[0:n * S, 0:n * S] + .5) / (n * S) * 2 - 1)
    r, an = np.hypot(x, y), np.degrees(np.arctan2(-y, x))
    win = (r > .54) & (r < .80) & (an > 112) & (an < 160)
    bar = (np.abs(an - 134) < 2.2) & (r > .5) & (r < .84)
    dot = np.hypot(x + .20, y + .66) < .075
    low = (r > .74) & (r < .86) & (an < -28) & (an > -78)
    box = lambda v: v.reshape(n, S, n, S).mean((1, 3))
    a = box(((win & ~bar) | dot).astype(float) + low * .55)
    return save('mizu_hikari', np.full((n, n), .97), a, np.full((n, n), .9), a, {'cols': 1, 'rows': 1, 'frames': 1, 'fps': 1, 'loop': True, 'mode': 'ramp', 'filter': 'nearest'})


def kire():
    n = 96
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
    rng = np.random.default_rng(12)
    wet = np.exp(-(y / .20) ** 2) * (np.abs(x) < .98)
    drip = np.zeros((n, n))
    for i in range(11):
        c, L, w = rng.uniform(-.92, .92), rng.uniform(.25, .92), rng.uniform(.022, .05)
        drip = np.maximum(drip, (np.abs(x - c) < w * (1.1 - .5 * y / L)) * (y > 0) * (y < L) * (1 - .5 * y / L))
    cut = np.abs(y) < .035
    lip = (np.abs(y + .07) < .025)
    a = np.clip(np.maximum(wet * .62, drip * .72), 0, 1)
    a = np.where(cut, 1, np.where(lip, .85, a))
    r = np.where(cut, .02, np.where(lip, .86, .20 + .10 * drip))
    b = np.clip(.95 - np.abs(y) * .8 + rng.random((n, n)) * .1, .05, 1)
    return save('mizu_kire', r, np.zeros((n, n)), b, a, {'cols': 1, 'rows': 1, 'frames': 1, 'fps': 1, 'loop': True, 'mode': 'ramp', 'filter': 'nearest'})


def suyari():
    """横に長い丸棒を何段か重ね、隣どうしのくびれを丸くつなぐ。上は白く、下へ青鼠が溜まる"""
    W, H, S = 384, 128, 2
    y, x = (np.mgrid[0:H * S, 0:W * S] + .5) / (H * S)  # y 0..1, x 0..3
    rows = [
        [(.20, .85, 2.20, .085), (.37, .30, 2.62, .095), (.55, .62, 2.86, .095), (.72, .16, 1.95, .085), (.86, .95, 2.35, .060)],
        [(.24, .20, 1.70, .090), (.41, .55, 2.80, .100), (.60, .14, 2.45, .100), (.78, 1.05, 2.84, .085)],
        [(.18, 1.25, 2.50, .070), (.33, .45, 2.84, .090), (.51, .85, 2.30, .095), (.68, .14, 2.66, .090), (.84, .50, 1.60, .070)],
    ]
    out = []
    for i, bars in enumerate(rows):
        d = np.full_like(x, 9.0)
        for cy, x0, x1, r in bars:
            r += .022
            q = np.hypot(np.maximum(np.maximum(x0 + r - x, x - x1 + r), 0), y - cy) - r
            h = np.clip(.5 + .5 * (d - q) / .055, 0, 1)
            d = d * (1 - h) + q * h - .055 * h * (1 - h)  # くびれを丸める
        rng = np.random.default_rng(700 + i)
        n = norm(np.kron(fbm(rng, 4, 4, 4), np.ones((S, S)))) if N == 128 else norm(np.asarray(Image.fromarray(fbm(rng, 4, 4, 4).astype(np.float32)).resize((W * S, H * S), Image.BICUBIC)))
        body = 1 - smooth(d, -.012, .004)
        deep = np.clip(-d / .09, 0, 1)
        r = .90 - .30 * smooth(y, .25, .95) - .12 * deep + .10 * (n - .5)
        r = np.where((d > -.024) & (d < -.008), .10, r)   # 縁の細い墨
        r = np.where((d > -.044) & (d <= -.024), .98, r)  # その内側の胡粉
        a = body * (.80 + .20 * (1 - deep)) * (.86 + .14 * n)
        end = np.clip(np.minimum(x, 3 - x) / 1.2, 0, 1)
        order = np.clip(.12 + .55 * end + .33 * n, .03, 1)
        box = lambda v: v.reshape(H, S, W, S).mean((1, 3))
        out.append([box(v) for v in (r, order, a)])
    r, b, a = (np.concatenate([o[k] for o in out], 0) for k in range(3))
    return save('suyari', r, np.zeros_like(r), b, a, {'cols': 1, 'rows': 3, 'frames': 3, 'fps': 1, 'loop': True, 'mode': 'ramp', 'filter': 'linear'})


def matsukage():
    """霧の奥の松: 傾いた細い幹に、下から上へ掃いた筆の束が何段も重なる。墨が薄い所から先に消える"""
    from PIL import ImageDraw
    W, H, S = 128, 160, 4
    out = []
    for i, (lean, tall, seed) in enumerate(((.16, .82, 3), (-.22, .72, 8), (.05, .80, 21))):
        rng = np.random.default_rng(seed)
        dark = np.zeros((H * S, W * S))

        def stroke(im, x, y, a, L, w, v):
            # 入りが太く、抜けが細い一筆
            nx, ny = -np.sin(a), np.cos(a)
            tip = (x + np.cos(a) * L, y + np.sin(a) * L)
            im.polygon([((x + nx * w) * S, (y + ny * w) * S), (tip[0] * S, tip[1] * S), ((x - nx * w) * S, (y - ny * w) * S)], fill=v)
        x0 = W * (.5 - lean * .5)
        spine = lambda t: (x0 + W * lean * t + 5 * np.sin(t * 5 + seed), H * (1 - .03 - tall * t))
        layers = []
        im = Image.new('L', (W * S, H * S)); dr = ImageDraw.Draw(im)
        for q in np.linspace(0, .97, 60):
            (x, y), (x2, y2) = spine(q), spine(q + .02)
            dr.line([x * S, y * S, x2 * S, y2 * S], fill=170, width=int((3.4 * (1 - q) + .9) * S))
        for c in np.linspace(.40, 1.0, 6):  # 葉の段
            cx, cy = spine(c)
            r = (30 * (1 - (c - .36) / .64 * .62)) * rng.uniform(.8, 1.15)
            for sgn in (-1, 1):
                if rng.random() < .22 and c < .9:
                    continue
                ox = sgn * r * rng.uniform(.45, 1.15) * (1 if c < .95 else .3)
                dr.line([cx * S, (cy + 5) * S, (cx + ox) * S, (cy + 1) * S], fill=150, width=int(1.4 * S))
                tone = int(rng.uniform(120, 250))
                for _ in range(46):
                    px = cx + ox + rng.normal(0, r * .34)
                    py = cy + abs(px - cx - ox) * .22 + rng.normal(2, 2.4)
                    stroke(dr, px, py, -np.pi / 2 + (px - cx - ox) / r * .9 + rng.normal(0, .16), rng.uniform(6, 14) * (.6 + r / 60), rng.uniform(.6, 1.3), max(60, int(tone * rng.uniform(.6, 1))))
        for _ in range(26):  # 根元の下草
            stroke(dr, x0 + rng.normal(0, 16), H * .975, -np.pi / 2 + rng.normal(0, .5), rng.uniform(5, 13), .9, int(rng.uniform(70, 160)))
        v = np.asarray(im).astype(float) / 255
        v = v.reshape(H, S, W, S).mean((1, 3))
        y, x = np.mgrid[0:H, 0:W] / np.array([H, W]).reshape(2, 1, 1)
        n = norm(fbm(rng, 6, 6, 4))
        n = np.asarray(Image.fromarray(n.astype(np.float32)).resize((W, H), Image.BICUBIC))
        a = np.clip(v * 1.25, 0, 1) * (.55 + .45 * n) * (1 - .55 * smooth(y, .72, 1))
        out.append((np.clip(.75 - v * .75, 0, 1), np.clip(.10 + .55 * v + .35 * n, .03, 1), a))
    r, b, a = (np.concatenate([o[k] for o in out], 1) for k in range(3))
    return save('matsukage', r, np.zeros_like(r), b, a, {'cols': 3, 'rows': 1, 'frames': 3, 'fps': 1, 'loop': True, 'mode': 'ramp', 'filter': 'linear'})


AI = [(0, 0x050D24), (.16, 0x0C2350), (.34, 0x1A4C8C), (.52, 0x3A86B8), (.68, 0x84C6D8), (.84, 0xDDF0EA), (1, 0xFFFDF4)]


def preview(items, path):
    """藍の階段で染めて並べる"""
    W = Image.new('RGB', (528 * len(items), 528), (96, 128, 84))
    lut = np.stack([np.interp(np.linspace(0, 1, 256), [p for p, _ in AI], [c >> s & 255 for _, c in AI]) for s in (16, 8, 0)], -1)
    for i, (_, im) in enumerate(items):
        q = np.asarray(im)
        rgb = Image.fromarray(np.concatenate([lut[q[..., 0]], q[..., 3:]], -1).astype(np.uint8), 'RGBA')
        rep = 2 if im.width == 256 else 1
        big = Image.new('RGBA', (im.width * rep, im.height * rep))
        for a in range(rep):
            for b in range(rep):
                big.paste(rgb, (a * im.width, b * im.height))
        big = big.resize((512, 512), Image.NEAREST)
        W.paste(big, (i * 528 + 8, 8), big)
    W.save(path)


if __name__ == '__main__':
    out = [nami(), tsume(), hikari(), kire(), suyari(), matsukage()]
    if len(sys.argv) > 1:
        preview(out, sys.argv[1])
