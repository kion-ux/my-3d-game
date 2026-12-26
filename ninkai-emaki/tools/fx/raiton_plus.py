"""雷遁の追加の術の絵。R=熱 G=加算 B=侵食順(大きいほど最後まで残る) A=濃さ

    python3 tools/fx/raiton_plus.py [名前…]
"""
import json
import os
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


FNS = dict(tengen_ban=tengen_ban, tengen_kaya=tengen_kaya, tengen_yake=tengen_yake, tengen_shida=tengen_shida)
if __name__ == '__main__':
    for k in sys.argv[1:] or FNS:
        FNS[k]()
        print(k)
