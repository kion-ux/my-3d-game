"""体術の絵。jiware_1..2 = 拳の落ちた所から走る折れ線の地割れ。R=熱 G=加算 B=侵食順 A=濃さ

溝は R=0（黒）、縁は R=0.6〜0.8（系統の色。熱を下げると冷えて沈む）。B は中心ほど大きいので、
erode を 1→0 にすると内から外へ走り、0→1 で外から塞がる。
"""
import json
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx')


def run(d, r, p, a, w, left, total, n, s, depth=0):
    """折れ線。長い辺を少しだけ、角は鋭く。所々で細い枝が分かれる"""
    turn = r.choice((-1, 1))
    while left > 0:
        step = r.uniform(.055, .135) * n * (1 if depth == 0 else .75)
        q = (p[0] + np.cos(a) * step * s, p[1] + np.sin(a) * step * s)
        w2 = w * max(.16, 1 - step / max(left, step) * .55) if left < step * 3 else w * r.uniform(.66, 1.05)
        nx, ny = -np.sin(a), np.cos(a)
        d.polygon([(p[0] + nx * w * s / 2, p[1] + ny * w * s / 2), (q[0] + nx * w2 * s / 2, q[1] + ny * w2 * s / 2),
                   (q[0] - nx * w2 * s / 2, q[1] - ny * w2 * s / 2), (p[0] - nx * w * s / 2, p[1] - ny * w * s / 2)], fill=255)
        d.ellipse([q[0] - w2 * s / 2, q[1] - w2 * s / 2, q[0] + w2 * s / 2, q[1] + w2 * s / 2], fill=255)
        if depth < 2 and r.random() < (.34 if depth == 0 else .15):
            run(d, r, q, a - turn * r.uniform(.7, 1.3), w2 * r.uniform(.34, .55), left * r.uniform(.2, .45), total, n, s, depth + 1)
        p, w = q, w2
        left -= step
        a += turn * r.uniform(.45, 1.15)
        turn = -turn


def jiware(name, seed, n=256, s=4):
    r = np.random.default_rng(seed)
    im = Image.new('L', (n * s, n * s), 0)
    d = ImageDraw.Draw(im)
    c = n * s / 2
    k = 5 + seed % 2
    for i in range(k):
        a = (i + r.uniform(-.28, .28)) / k * 2 * np.pi
        run(d, r, (c, c), a, r.uniform(3.6, 6.0), n * r.uniform(.40, .62), 1, n, s)
    # 拳の当たった所は、角の立った穴
    m = 13
    d.polygon([(c + np.cos(j / m * 2 * np.pi) * q, c + np.sin(j / m * 2 * np.pi) * q) for j, q in enumerate(r.uniform(5, 13, m) * s)], fill=255)
    groove = np.asarray(im, float).reshape(n, s, n, s).mean((1, 3)) / 255
    wide = im.filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(3))
    lip = np.asarray(wide, float).reshape(n, s, n, s).mean((1, 3)) / 255
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
    rad = np.hypot(x, y)
    noise = np.asarray(Image.fromarray((r.random((40, 40)) * 255).astype(np.uint8)).resize((n, n), Image.BICUBIC), float) / 255
    grain = r.random((n, n))
    lipa = np.clip(lip * 1.25 - .15 - .55 * noise * (rad + .3), 0, 1)
    cut = groove > .42
    heat = np.where(cut, .02 + .10 * grain, np.clip(.40 + .42 * lip - .16 * grain, 0, .82))
    a = np.where(cut, 1, np.where(lipa > .22, np.clip(lipa * 1.05, 0, .92), 0))
    order = np.clip(1.02 - rad * .98 + .06 * (noise - .5), .03, 1)
    img = np.stack([heat, np.where(cut, 0, .55 * lipa), order, a * (rad < .985)], -1)
    Image.fromarray((np.clip(img, 0, 1) * 255).round().astype(np.uint8), 'RGBA').save(os.path.join(OUT, name + '.png'))
    json.dump({'cols': 1, 'rows': 1, 'frames': 1, 'fps': 1, 'loop': True, 'mode': 'ramp', 'filter': 'nearest'}, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))
    return img


if __name__ == '__main__':
    jiware('jiware_1', 11)
    jiware('jiware_2', 24)
