"""雷遁の追加の術の絵。R=熱 G=加算 B=侵食順(大きいほど最後まで残る) A=濃さ

    python3 tools/fx/raiton_plus.py [名前…]
"""
import json
import os
import math
import sys

import numpy as np
from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx')


def smooth(n, m, seed):
    r = np.random.default_rng(seed).random((m, m))
    return np.asarray(Image.fromarray((r * 255).astype(np.uint8)).resize((n, n), Image.BICUBIC), float) / 255


def save(name, heat, add, order, a, cols=1, rows=1, filt='nearest', fps=1):
    img = np.stack([heat, add, order, a], -1)
    Image.fromarray((np.clip(img, 0, 1) * 255).round().astype(np.uint8), 'RGBA').save(os.path.join(OUT, name + '.png'))
    json.dump({'cols': cols, 'rows': rows, 'frames': cols * rows, 'fps': fps, 'loop': True, 'mode': 'ramp', 'filter': filt}, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))


def box(v, n, s):
    return v.reshape(n, s, n, s).mean((1, 3))


# ---------------------------------------------------------------- 天元
# 盤の絵の一辺 = 20.4 ブロックの半分。路の間隔 2.1、十九路。局所の +y(絵の下) が術者から見た奥
PITCH, HALF = 2.1, 20.4


def ban_axes(n, s):
    y, x = (np.mgrid[0:n * s, 0:n * s] + .5) / (n * s) * 2 - 1
    return x * HALF, y * HALF


def arrive(x, y):
    """手前の縁から、縦の路が奥へ走り、通り過ぎた所から横の路が左右へ開く。その着く時刻 0..1"""
    v = (y + 18.9) / 37.8
    tate = .06 + .50 * v + .10 * np.abs(x) / 18.9
    yoko = .12 + .50 * v + .34 * np.abs(x) / 18.9
    return tate, yoko


def tengen_ban(n=1024, s=2):
    x, y = ban_axes(n, s)
    inside = (np.abs(x) < 18.96) & (np.abs(y) < 18.96)
    dx, dy = np.abs((x / PITCH + 100.5) % 1 - .5) * PITCH, np.abs((y / PITCH + 100.5) % 1 - .5) * PITCH
    edge = lambda q: np.where(np.abs(np.abs(q) - 18.9) < .3, 1.9, 1.0)
    w = .040 * (1 + .5 * (smooth(n * s, 220, 3) - .5))
    t0, t1 = arrive(x, y)
    a, heat, order, add = (np.zeros_like(x) for _ in range(4))
    for d, q, t in ((dy, y, t1), (dx, x, t0)):
        k = d / (w * edge(q))
        core, halo = np.clip(1.6 - k, 0, 1) * inside, np.exp(-(d / .20) ** 1.3) * .40 * (np.abs(x) < 19.2) * (np.abs(y) < 19.2)
        v = np.maximum(core, halo)
        up = v > a
        a, heat, order, add = np.where(up, v, a), np.where(up, np.maximum(.95 * core, .40 * (core <= 0)), heat), np.where(up, 1 - t, order), np.where(up, np.where(core > .3, .9, .7), add)
    # 星: 九つの点
    for i in (-6, 0, 6):
        for j in (-6, 0, 6):
            r = np.hypot(x - i * PITCH, y - j * PITCH)
            big = .36 if i or j else .44
            m = r < big
            a = np.where(m, 1, np.maximum(a, np.exp(-np.maximum(0, r - big) / .28) * .55))
            heat = np.where(m, 1, heat)
            order = np.where(r < 1.1, np.minimum(order, 1 - (.70 + .02 * (i + j) / 6)), order)
    save('tengen_ban', *(box(v, n, s) for v in (heat, add, np.clip(order, .02, 1), a)))


def tengen_kaya(n=512, s=2):
    """榧の盤面。柾目が手前から奥へまっすぐ流れる。四辺は面取りの暗い縁"""
    x, y = ban_axes(n, s)
    r = np.random.default_rng(5)
    col = np.interp(np.arange(n * s) / s, np.arange(0, n + 1, 2.3), np.cumsum(r.normal(0, 1, len(np.arange(0, n + 1, 2.3)))))
    wob = (smooth(n * s, 10, 8) - .5) * 2.4
    u = (x + wob * .5) * 2.7 + np.sin(x * .4 + 2) * 1.7
    grain = np.abs((u % 1) - .5) * 2
    late = np.clip((grain - .62) * 3, 0, 1)
    fine = np.asarray(Image.fromarray((np.random.default_rng(6).random((24, n * s // 3)) * 255).astype(np.uint8)).resize((n * s, n * s), Image.BICUBIC), float) / 255
    heat = .56 - .16 * late + .13 * (fine - .5) + .10 * (smooth(n * s, 6, 9) - .5)
    e = np.maximum(np.abs(x), np.abs(y))
    on = e < 20.1
    heat = np.where(e > 19.75, .18, heat)
    t0, t1 = arrive(x, y)
    order = 1 - np.clip(np.minimum(t0, t1) + .10 + .10 * (smooth(n * s, 60, 4) - .5), 0, .98)
    a = np.where(on, .86, 0)
    save('tengen_kaya', *(box(v, n, s) for v in (heat, np.zeros_like(x) + .25, order, a)))


def tengen_yake(n=1024, s=2):
    """局の跡: 路の形に焼けた地面。交点ほど黒く、途中は途切れる"""
    x, y = ban_axes(n, s)
    nz, nf = smooth(n * s, 90, 11), smooth(n * s, 340, 12)
    a, heat = np.zeros_like(x), np.zeros_like(x)
    dx, dy = np.abs((x / PITCH + 100.5) % 1 - .5) * PITCH, np.abs((y / PITCH + 100.5) % 1 - .5) * PITCH
    node = np.exp(-(np.hypot(dx, dy) / .55) ** 2)
    for d in (dx, dy):
        w = .10 + .10 * node + .10 * (nf - .5)
        a = np.maximum(a, np.clip((w - d) * 14, 0, 1) * np.clip((nz - .30 + .5 * node) * 4, 0, 1))
        a = np.maximum(a, np.clip((w * 2.6 - d) * 5, 0, 1) * np.clip((nz - .30) * 3, 0, 1) * .45)
    for i in (-6, 0, 6):
        for j in (-6, 0, 6):
            r = np.hypot(x - i * PITCH, y - j * PITCH) * (1 + .3 * (nf - .5))
            a = np.maximum(a, np.clip((.5 - r) * 6, 0, 1))
    a *= (np.maximum(np.abs(x), np.abs(y)) < 19.2)
    cen = np.hypot(x, y) / 26
    heat = np.clip(.10 + .5 * (nf - .55), 0, 1)
    order = np.clip(.12 + .55 * (1 - cen) + .33 * nz, .02, 1)
    save('tengen_yake', *(box(v, n, s) for v in (heat, np.zeros_like(x), order, a * .92)))


def tengen_shida(n=256, s=4):
    """落ちた石のまわりに焼き付く、直角にだけ折れる稲妻の枝"""
    N = n * s
    im, od = Image.new('L', (N, N)), Image.new('F', (N, N), 9.0)
    d, e = ImageDraw.Draw(im), ImageDraw.Draw(od)
    r = np.random.default_rng(21)

    def go(px, py, a, w, left, t, depth):
        while left > 0 and w > .5:
            l = r.uniform(5, 13) * (1 if depth else 1.35)
            q = (px + [1, 0, -1, 0][a] * l * s, py + [0, 1, 0, -1][a] * l * s)
            d.line([(px, py), q], fill=int(min(255, 120 + 30 * w)), width=max(1, round(w * s)))
            d.rectangle([q[0] - w * s / 2, q[1] - w * s / 2, q[0] + w * s / 2, q[1] + w * s / 2], fill=int(min(255, 120 + 30 * w)))
            e.line([(px, py), q], fill=t, width=max(1, round(w * s) + 2))
            px, py = q
            t += l
            left -= l
            if depth < 4 and r.random() < .72:
                go(px, py, (a + r.choice((1, 3))) % 4, w * r.uniform(.5, .75), left * r.uniform(.35, .7), t, depth + 1)
            if r.random() < .30:
                side = (a + r.choice((1, 3))) % 4
                l2 = r.uniform(3, 7)
                q = (px + [1, 0, -1, 0][side] * l2 * s, py + [0, 1, 0, -1][side] * l2 * s)
                d.line([(px, py), q], fill=int(min(255, 120 + 30 * w)), width=max(1, round(w * s)))
                e.line([(px, py), q], fill=t, width=max(1, round(w * s) + 2))
                px, py = q
                t += l2
            w *= .90
    for a in range(4):
        go(N / 2, N / 2, a, 3.6, 104, 0, 0)
    m, t = np.asarray(im, float) / 255, np.asarray(od, float)
    a = box(m, n, s)
    q = t.reshape(n, s, n, s).min((1, 3))
    save('tengen_shida', np.clip(a * 1.05, 0, 1), np.clip(a, 0, 1), np.clip(1 - q / 118, .03, .97), np.clip(a * 1.6, 0, 1))


def paint_out(name, rgb, a, folder='jutsu'):
    """そのままの色で貼る絵（FxStyle.texture 用）"""
    d = os.path.join(OUT, '..', folder)
    Image.fromarray((np.clip(np.concatenate([rgb, a[..., None]], -1), 0, 1) * 255).round().astype(np.uint8), 'RGBA').save(os.path.join(d, name + '.png'))


def hexc(h):
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], float) / 255


def tengen_sensu(w=240, h=96):
    """棋士の扇。横=開く向き 縦=要(上)から先(下)。藍の地に銀の雲、碁盤の目、黒と白の石をひとつずつ"""
    y, x = np.mgrid[0:h, 0:w]
    v, u = (y + .5) / h, (x + .5) / w
    ribs = 14
    q = (u * ribs) % 1
    rgb, a = np.zeros((h, w, 3)), np.zeros((h, w))
    paper = v > .40
    # 竹の骨: 地紙の下だけに見える
    bone = (np.abs(q - .5) < .20 + .10 * (.4 - np.minimum(v, .4))) & ~paper
    rgb[bone] = hexc(0x5A2E22)
    rgb[bone & (q < .45)] = hexc(0x8E4A30)
    a[bone] = 1
    g = np.clip((v - .40) / .60, 0, 1)[..., None]
    base = hexc(0x1A2456) * (1 - g) + hexc(0x3A56A8) * g
    cloud = np.asarray(Image.fromarray((np.random.default_rng(4).random((5, 9)) * 255).astype(np.uint8)).resize((w, h), Image.BICUBIC), float) / 255
    band = (np.floor(cloud * 6) % 2 == 0) & (cloud > .52)
    col = np.where(band[..., None], hexc(0xAFC2EE), base)
    # 盤の目: 右半分に金の細い線
    gx, gy = np.abs(((u * w) % 13) - 6.5) < .6, np.abs(((v * h) % 10) - 5) < .6
    col = np.where(((gx | gy) & (u > .30))[..., None], hexc(0xD9B25C), col)
    for cx, cy, dark in ((.52, .70, False), (.74, .72, True)):
        d = np.hypot((u - cx) * w, (v - cy) * h * 1.15)
        m = d < 13
        c0, c1 = (hexc(0x0C0E1C), hexc(0x3A4468)) if dark else (hexc(0xB9BCD6), hexc(0xFFFFFF))
        lit = np.clip(1 - np.hypot((u - cx) * w + 5, (v - cy) * h * 1.15 + 5) / 12, 0, 1)[..., None]
        col = np.where(m[..., None], c0 * (1 - lit) + c1 * lit, col)
        col = np.where(((d >= 13) & (d < 14.4))[..., None], hexc(0x0A0E24), col)
    # 折り目の明暗、天の金縁
    col = col * np.where(q < .5, 1.10, .74)[..., None]
    col = np.where((v > .955)[..., None], hexc(0xF2D88A), col)
    col = np.where(((v > .40) & (v < .425))[..., None], hexc(0xC79A45), col)
    rgb = np.where(paper[..., None], col, rgb)
    a = np.where(paper, 1, a)
    paint_out('tengen_sensu', rgb, a)


def kinpaku(n=16):
    """千切れた金箔。四枚"""
    out = [np.zeros((n, n * 4)) for _ in range(4)]
    r = np.random.default_rng(12)
    for k in range(4):
        y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
        t = r.uniform(0, 1.5)
        X, Y = x * np.cos(t) + y * np.sin(t), -x * np.sin(t) + y * np.cos(t)
        w, h = r.uniform(.45, .75), r.uniform(.4, .7)
        m = (np.abs(X) < w + .14 * np.sin(Y * 7 + k)) & (np.abs(Y) < h + .14 * np.sin(X * 6 + 2 * k)) & (X + Y < .9 * (w + h) - .2)
        fold = X > (r.uniform(-.1, .3) + .3 * Y)
        s = np.s_[:, k * n:(k + 1) * n]
        out[0][s], out[1][s] = np.where(fold, .88, .62) + .1 * (np.abs(X - Y) < .12), .25
        out[2][s], out[3][s] = np.clip(1 - np.hypot(x, y), .05, 1), m
    save('kinpaku', *out, cols=4)


# ---------------------------------------------------------------- 雷鳥居・千里矢
def senri_wa(n=128, s=4):
    """くぐった輪: 鋸のように折れながら輪を描く一本の雷。外へ棘、内へ細い返り。四枚、だんだん千切れる"""
    out = [np.zeros((n, n * 4)) for _ in range(4)]
    r = np.random.default_rng(31)
    N = 30
    th = (np.arange(N) + r.uniform(-.28, .28, N)) / N * 2 * np.pi
    rad = np.where(np.arange(N) % 2 == 0, .60, .73) + r.uniform(-.035, .035, N)
    toge = [(i, r.uniform(.12, .24), r.uniform(-.10, .10)) for i in range(1, N, 2) if r.random() < .75]
    for k in range(4):
        ims = [Image.new('L', (n * s, n * s)) for _ in range(2)]
        q = lambda a, b: ((1 + np.cos(a) * b) * n * s / 2, (1 + np.sin(a) * b) * n * s / 2)
        for im, w0 in zip(ims, (.062, .026)):
            d = ImageDraw.Draw(im)
            for i in range(N):
                if k and r.random() < .12 * k and w0 > .05:
                    pass
                j = (i + 1) % N
                g = .5 + .5 * np.sin(th[i] * 2 + 1.3 * k + .7)
                w = w0 * n * s / 2 * (1.35 - .25 * k) * (.55 + .75 * g)
                a, b = q(th[i], rad[i] + .02 * k), q(th[j], rad[j] + .02 * k)
                L = np.hypot(b[0] - a[0], b[1] - a[1])
                u = ((b[1] - a[1]) / L * w, -(b[0] - a[0]) / L * w)
                d.polygon([(a[0] + u[0], a[1] + u[1]), (b[0] + u[0], b[1] + u[1]), (b[0] - u[0], b[1] - u[1]), (a[0] - u[0], a[1] - u[1])], fill=255)
                d.ellipse([a[0] - w * .92, a[1] - w * .92, a[0] + w * .92, a[1] + w * .92], fill=255)
            for i, l, t in toge:
                w = w0 * n * s / 2 * (1.0 - .18 * k)
                a, e = q(th[i], rad[i]), q(th[i] + t, rad[i] + l * (1 + .15 * k))
                m = q(th[i] + t * 1.6, rad[i] + l * .5)
                d.line([a, m], fill=255, width=int(max(2, w * 1.3)))
                d.line([m, e], fill=255, width=int(max(2, w * .7)))
        body, core = (box(np.asarray(im, float) / 255, n, s) for im in ims)
        y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
        ang = np.arctan2(y, x)
        sl = np.s_[:, k * n:(k + 1) * n]
        out[0][sl], out[1][sl] = np.where(core > .4, .98, .34 + .22 * body), np.where(core > .4, .9, .25)
        out[2][sl], out[3][sl] = np.clip(.5 + .28 * np.sin(ang * 3 + 1) + .34 * (smooth(n, 14, 5 + k) - .5), .05, 1), np.clip(body * 1.6, 0, 1)
    save('senri_wa', *out, cols=4, fps=1)


def senri_sakure(n=256, s=2):
    """矢の下で地が裂けた跡。絵の縦が進む向き。真ん中に一本、左右へ斜め前にだけ枝が走る（矢羽の形）"""
    im = [Image.new('L', (n * s, n * s)) for _ in range(2)]
    r = np.random.default_rng(8)
    X = lambda x, y: ((x + 1) * n * s / 2, (y + 1) * n * s / 2)
    def zig(d, a, b, k, amp, w0, w1):
        a, b = np.array(a, float), np.array(b, float)
        v = b - a
        o = np.array([-v[1], v[0]]) / (np.hypot(*v) + 1e-6)
        ps = [a + v * (i + (r.uniform(-.25, .25) if 0 < i < k else 0)) / k + o * ((1 if i % 2 else -1) * amp * r.uniform(.4, 1) if 0 < i < k else 0) for i in range(k + 1)]
        for i in range(k):
            d.line([X(*ps[i]), X(*ps[i + 1])], fill=255, width=max(1, int((w0 + (w1 - w0) * i / k) * n * s / 2)))
            q, e = X(*ps[i]), (w0 + (w1 - w0) * i / k) * n * s / 4
            d.ellipse([q[0] - e, q[1] - e, q[0] + e, q[1] + e], fill=255)
        return ps
    d0, d1 = (ImageDraw.Draw(i) for i in im)
    ps = zig(d0, (0, -.97), (0, .97), 17, .06, .07, .10)
    for i in range(1, 17):
        for sg in (-1, 1):
            if r.random() < .22:
                continue
            l = r.uniform(.30, .78)
            zig(d0, ps[i], (ps[i][0] + sg * l, ps[i][1] + l * .85), 5, .035, .042, .006)
    a = box(np.asarray(im[0], float) / 255, n, s)
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
    save('senri_sakure', .30 + .62 * np.exp(-(np.abs(x) / .10) ** 1.2) * a, np.full_like(a, .2), np.clip(1 - np.abs(x) * .8 - .25 * smooth(n, 20, 3), .05, 1), np.clip(a * 1.4, 0, 1) * np.clip((1 - np.abs(y)) * 8, 0, 1), filt='linear')


def senri_shide(n=24):
    """千切れた紙垂。稲妻に折った和紙の切れはし。四枚"""
    out = [np.zeros((n, n * 4)) for _ in range(4)]
    for k, (cut, m) in enumerate(((3, 1), (2, 1), (2, -1), (1, 1))):
        s = 6
        im, sh = Image.new('L', (n * s, n * s)), Image.new('L', (n * s, n * s))
        d, e = ImageDraw.Draw(im), ImageDraw.Draw(sh)
        w, h = .42, .52
        y0 = -h * cut / 2 - .1
        for j in range(cut):
            x0 = m * (j - (cut - 1) / 2) * .30
            q = [(x0 - w / 2, y0 + j * h), (x0 + w / 2, y0 + j * h), (x0 + w / 2 + m * .12, y0 + (j + 1.12) * h), (x0 - w / 2 + m * .12, y0 + (j + 1.12) * h)]
            q = [((a + 1) * n * s / 2, (b + 1) * n * s / 2) for a, b in q]
            d.polygon(q, fill=255)
            e.polygon(q, fill=255 if j % 2 == 0 else 170)
            e.line([q[0], q[1]], fill=110, width=s)
        a, t = (box(np.asarray(i, float) / 255, n, s) for i in (im, sh))
        y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
        c = np.s_[:, k * n:(k + 1) * n]
        out[0][c], out[1][c], out[2][c], out[3][c] = .25 + .70 * t, 0, np.clip(1 - np.hypot(x, y) * .8, .05, 1), a > .45
    save('senri_shide', *out, cols=4)


# ---------------------------------------------------------------- 雷受け傘
def raigasa_tama(n=64, s=4):
    """骨の先の玉: 藍の縁、青白い殻、中に閉じこめられた折れ線。左上に濡れた照り。四枚、中の雷だけが動く"""
    out = [np.zeros((n, n * 4)) for _ in range(4)]
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
    r = np.random.default_rng(71)
    for k in range(4):
        w = 1 + .035 * np.sin(np.arctan2(y, x) * 3 + k * 1.57)
        d = np.hypot(x, y * 1.02) / (.80 * w)
        im = Image.new('L', (n * s, n * s)); g = ImageDraw.Draw(im)
        for a0 in np.arange(4) * 1.5708 + .4 + k * .7 + r.uniform(-.25, .25, 4):
            q = [(0, 0)]
            for j in range(1, 5):
                a = a0 + r.uniform(-.75, .75); q.append((np.cos(a) * .16 * j, np.sin(a) * .16 * j))
            P_ = [((1 + u) * n * s / 2, (1 + v) * n * s / 2) for u, v in q]
            for j in range(4):
                g.line([P_[j], P_[j + 1]], fill=255, width=int((.17 - .035 * j) * n * s / 2))
        b = box(np.asarray(im, float) / 255, n, s)
        v = .72 - .30 * np.clip(d, 0, 1) ** 1.6                       # 殻: 芯ほど白く、縁へ向かって藍へ沈む
        v = np.where(d > .84, .16, v)                                 # 輪郭の藍
        v = np.maximum(v, b * 1.0)
        teri = (np.abs(np.hypot(x, y) - .60) < .055) & (np.abs(np.arctan2(y, x) + 2.3) < .52)      # 三日月の照り
        v = np.where(teri, .98, v)
        al = np.clip((1 - d) * n * .40, 0, 1)
        for ch, m in enumerate((np.clip(v, .05, .98), np.clip(.12 + b * .8, 0, 1), .3 + .5 * smooth(n, 10, 9 + k), al)):
            out[ch][:, n * k:n * k + n] = m
    save('raigasa_tama', *out, cols=4, fps=1)


# ---------------------------------------------------------------- 稲妻車
def _jizu(name, polys, n, s, lines=()):
    """地面に残る焦げ: 黒い芯と、縁のほつれた褐色の焼け"""
    im = Image.new('L', (n * s, n * s)); g = ImageDraw.Draw(im)
    X = lambda q: [((x + 1) * n * s / 2, (y + 1) * n * s / 2) for x, y in q]
    for q in polys:
        g.polygon(X(q), fill=255)
    for q, w0, w1 in lines:
        P_ = X(q)
        for i in range(len(P_) - 1):
            w = max(1, int((w0 + (w1 - w0) * i / max(1, len(P_) - 2)) * n * s / 2))
            g.line([P_[i], P_[i + 1]], fill=255, width=w)
            g.ellipse([P_[i][0] - w / 2, P_[i][1] - w / 2, P_[i][0] + w / 2, P_[i][1] + w / 2], fill=255)
    core = box(np.asarray(im, float) / 255, n, s)
    from scipy.ndimage import gaussian_filter
    yake = np.clip(gaussian_filter(core, n / 34) * 1.7 + (smooth(n, 9, 41) - .5) * .5, 0, 1)
    v = np.where(core > .45, .06, .20 + .16 * smooth(n, 12, 42))
    al = np.clip(np.maximum(core * 1.5, np.where(yake > .42, .62, 0)), 0, 1)
    save(name, np.clip(v, .03, .98), np.zeros((n, n)), .25 + .55 * smooth(n, 9, 43), al)


def guruma_wadachi(n=96, s=4):
    """轍: 矢羽の歯が噛んだ山形の跡。絵の縦が進む向き"""
    ps = []
    for y in (-.62, .02, .66):
        ps.append([(-.72, y + .34), (-.30, y + .02), (0, y - .26), (.34, y + .04), (.70, y + .30), (.34, y + .22), (.02, y - .02), (-.32, y + .20)])
    _jizu('guruma_wadachi', ps, n, s, [([(-.52, -.95), (-.46, -.4), (-.56, .1), (-.48, .5), (-.55, .95)], .035, .035), ([(.52, -.95), (.56, -.45), (.47, 0), (.55, .5), (.49, .95)], .035, .035)])


def guruma_kakato(n=256, s=3):
    """踵の跡: 前へ長く裂けた、枝のある割れ。真ん中に馬蹄形のくぼみ"""
    r = np.random.default_rng(97)
    L = []
    for i in range(9):
        a = (i - 4) * .62 + r.uniform(-.12, .12); l = (.96 if i == 4 else .80 - .10 * abs(i - 4)) * r.uniform(.9, 1.05)
        q = [(0, 0)]
        for j in range(1, 7):
            b = a + r.uniform(-.24, .24); q.append((math.sin(b) * l * j / 6, -math.cos(b) * l * j / 6))
        L.append((q, .050, .010))
        for j in (2, 4):
            b = a + r.choice([-1, 1]) * r.uniform(.5, .9); m = l * r.uniform(.16, .28)
            L.append(([q[j], (q[j][0] + math.sin(b) * m * .5, q[j][1] - math.cos(b) * m * .5), (q[j][0] + math.sin(b * 1.15) * m, q[j][1] - math.cos(b * 1.15) * m)], .022, .006))
    um = [(.13 * math.cos(t), .15 * math.sin(t)) for t in np.linspace(0, 6.28, 12)]
    _jizu('guruma_kakato', [um], n, s, L)


FNS = dict(guruma_wadachi=guruma_wadachi, guruma_kakato=guruma_kakato, raigasa_tama=raigasa_tama, senri_shide=senri_shide, senri_wa=senri_wa, senri_sakure=senri_sakure, tengen_sensu=tengen_sensu, kinpaku=kinpaku, tengen_ban=tengen_ban, tengen_kaya=tengen_kaya, tengen_yake=tengen_yake, tengen_shida=tengen_shida)
if __name__ == '__main__':
    for k in sys.argv[1:] or FNS:
        FNS[k]()
        print(k)
