"""火遁の術だけが使う絵。R=熱 G=加算 B=侵食順 A=濃さ

shiranui_mon … 不知火の焼き印（宝珠を五つの火が巡る紋）
matsuba      … 線香花火の松葉（枝分かれする火花。12コマ）
"""
import json
import os

import numpy as np
from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx')


def save(name, frames, cols, fps=20, loop=False, filt='nearest'):
    h, w = frames[0].shape[:2]
    rows = -(-len(frames) // cols)
    im = np.zeros((h * rows, w * cols, 4))
    for i, f in enumerate(frames):
        im[i // cols * h:(i // cols + 1) * h, i % cols * w:(i % cols + 1) * w] = f
    Image.fromarray((np.clip(im, 0, 1) * 255).astype(np.uint8), 'RGBA').save(os.path.join(OUT, name + '.png'))
    json.dump({'cols': cols, 'rows': rows, 'frames': len(frames), 'fps': fps, 'loop': loop, 'mode': 'ramp', 'filter': filt}, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))


def mon():
    N, S = 128, 5
    y, x = (np.mgrid[0:N * S, 0:N * S] + .5) / (N * S) * 2 - 1
    r = np.hypot(x, y)
    rng = np.random.default_rng(8)
    # 焼き鏝の押しむら: 縁をわずかに揺らす
    a = np.arctan2(y, x)
    wob = sum(np.sin(a * k + rng.random() * 7) * .006 for k in (3, 5, 9, 14, 23))
    d = np.full_like(r, 9.0)
    for k in range(5):
        t0 = k * 2 * np.pi / 5 - np.pi / 2
        for s in np.linspace(0, 1, 70):  # 根元が太く、先が外へ巻く火
            an, q, w = t0 + .95 * s ** 1.5, .33 + .36 * s ** .85, .105 * (1 - s) ** .8 + .006
            d = np.minimum(d, np.hypot(x - q * np.cos(an), y - q * np.sin(an)) - w)
        for s in np.linspace(0, 1, 40):  # 脇の小さな舌
            an, q, w = t0 - .16 + .62 * s ** 1.4, .36 + .20 * s, .062 * (1 - s) + .004
            d = np.minimum(d, np.hypot(x - q * np.cos(an + .55), y - q * np.sin(an + .55)) - w)
    ring = np.minimum(np.abs(r - .84) - .042, np.abs(r - .955) - .014)
    gem = np.maximum(r - .185, -(np.abs(r - .125) - .018))
    shape = np.minimum(np.minimum(d, ring), gem) + wob < 0
    box = lambda v: v.reshape(N, S, N, S).mean((1, 3))
    m, rr = box(shape.astype(float)), box(r)
    g = rng.random((N // 4 + 1, N // 4 + 1))
    n = np.array(Image.fromarray((g * 255).astype(np.uint8)).resize((N, N), Image.BICUBIC)) / 255
    order = np.clip(.30 + .55 * n + .15 * (1 - rr), .03, 1)
    return np.stack([.55 + .45 * (1 - rr) * .8 + .12 * n, np.ones_like(m), order, np.where(m > .4, 1, 0)], -1)


def matsuba():
    """中心から伸びた線の先が割れ、さらに割れて、先から順に消える"""
    N, S, F = 96, 4, 12
    rng = np.random.default_rng(21)
    lines = []

    def grow(p, an, L, t, depth):
        q = p
        bend = rng.uniform(-.25, .25)
        for k in range(4):
            n = (q[0] + np.cos(an + bend * k) * L / 4, q[1] + np.sin(an + bend * k) * L / 4)
            lines.append((q, n, t + k * .035, depth))
            q = n
        if depth < 2:
            for s in (-1, 0, 1) if depth == 0 else (-1, 1):
                grow(q, an + s * rng.uniform(.45, .8) + rng.uniform(-.12, .12), L * rng.uniform(.42, .62), t + .16, depth + 1)

    for i in range(9):
        grow((0, 0), i * 2 * np.pi / 9 + rng.uniform(-.2, .2), rng.uniform(.34, .5), rng.uniform(0, .08), 0)
    out = []
    for f in range(F):
        T = .06 + f / (F - 1) * .95
        im = Image.new('L', (N * S, N * S))
        hot = Image.new('L', (N * S, N * S))
        d, e = ImageDraw.Draw(im), ImageDraw.Draw(hot)
        for (p, q, t, dep) in lines:
            age = T - t
            life = .34 + .12 * dep
            if 0 <= age < life:
                w = int(round((3.2 - dep * .7) * S * .5 * (1 - (age / life) ** 2 * .5)))
                c = [((v[0] * .92 + 1) * N * S / 2, (v[1] * .92 + 1) * N * S / 2) for v in (p, q)]
                d.line(c, fill=255, width=max(2, w))
                e.line(c, fill=int(255 * (1 - age / life * .75)), width=max(2, w))
        box = lambda v: (np.asarray(v, float) / 255).reshape(N, S, N, S).mean((1, 3))
        m, h = box(im), box(hot)
        a = np.where(m > .22, 1.0, 0)
        out.append(np.stack([np.where(a > 0, .3 + .7 * h / np.maximum(m, .05), 0), np.ones_like(m), np.full_like(m, .6), a], -1))
    return out


if __name__ == '__main__':
    save('shiranui_mon', [mon()], 1, 1)
    save('matsuba', matsuba(), 6, 24)
