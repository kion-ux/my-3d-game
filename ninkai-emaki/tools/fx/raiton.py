"""雷遁の絵。R=熱 G=加算 B=侵食順 A=濃さ"""
import json
import os

import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx')


def smooth(n, m, seed):
    """粗い乱数をなめらかに拡大した模様 0..1"""
    r = np.random.default_rng(seed).random((m, m))
    im = Image.fromarray((r * 255).astype(np.uint8)).resize((n, n), Image.BICUBIC)
    return np.asarray(im, float) / 255


def center(y, i):
    return (i - 2) * .36 + .045 * np.sin(np.pi * y * (1 + i % 2) + i * 1.7) * np.cos(np.pi * y / 2)


def heat_line(x, y, rough, fine):
    d = np.full_like(x, -1.0)
    for i in range(5):
        w = (.020, .034, .042, .032, .018)[i] * (1 + 2.6 * rough + 1.6 * fine)
        d = np.maximum(d, w - np.abs(x - center(y, i)))
    return d


def raisou_mizo(n=96, s=4):
    """五本の爪が地を裂いた溝。上下がつながり、縁の土がささくれる"""
    y, x = (np.mgrid[0:n * s, 0:n * s] + .5) / (n * s) * 2 - 1
    rough, fine = smooth(n * s, 24, 1) - .5, smooth(n * s, 80, 2) - .5
    a, heat = np.zeros_like(x), np.zeros_like(x)
    for i in range(5):
        c = center(y, i)
        w = (.085, .105, .12, .10, .075)[i] * (1 + 1.1 * rough + .9 * fine)
        d = np.abs(x - c) / np.maximum(w, .02)
        cut = np.clip((1 - d) * 3, 0, 1)
        burnt = np.clip((1.9 + 1.6 * fine - d) * 1.6, 0, 1) * .62  # 焦げてめくれた縁
        a = np.maximum(a, np.maximum(cut, burnt))
        heat = np.maximum(heat, np.clip(1.02 - d * .55, .16, 1) * np.where(d < 1.15, 1, .3))
    box = lambda v: v.reshape(n, s, n, s).mean((1, 3))
    a, heat, order = box(a), box(heat), box(np.clip(.15 + .7 * smooth(n * s, 32, 3) + .15 * heat, .02, 1))
    img = np.stack([heat, np.clip((heat - .6) * 2.4, 0, 1), order, a], -1)
    Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8), 'RGBA').save(os.path.join(OUT, 'raisou_mizo.png'))
    # 溝の底にだけ残る熱。太さがまばらで、ところどころ途切れる
    q = box(np.where(heat_line(x, y, rough, fine) > 0, 1.0, 0.0))
    glow = np.stack([np.clip(q * (.55 + .6 * smooth(n, 20, 5)), 0, 1), np.full_like(q, .7), np.clip(.1 + .85 * smooth(n, 18, 6), .02, 1), np.where(q > .3, q, 0)], -1)
    Image.fromarray((np.clip(glow, 0, 1) * 255).astype(np.uint8), 'RGBA').save(os.path.join(OUT, 'raisou_netsu.png'))
    for name in ('raisou_mizo', 'raisou_netsu'):
        json.dump({'cols': 1, 'rows': 1, 'frames': 1, 'fps': 1, 'loop': True, 'mode': 'ramp', 'filter': 'nearest'}, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))


raisou_mizo()


def _save(name, heat, add, order, a):
    img = np.stack([heat, add, order, a], -1)
    Image.fromarray((np.clip(img, 0, 1) * 255).round().astype(np.uint8), 'RGBA').save(os.path.join(OUT, name + '.png'))
    json.dump({'cols': 1, 'rows': 1, 'frames': 1, 'fps': 1, 'loop': True, 'mode': 'ramp', 'filter': 'nearest'}, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))


def _limb(d, r, p, a, w, step, left, depth, s):
    """雷が木の根のように枝分かれする一本。先へ行くほど細く、折れながら外へ"""
    while left > 0 and w > .35:
        q = (p[0] + np.cos(a) * step * s, p[1] + np.sin(a) * step * s)
        d.line([p, q], fill=int(min(255, 90 + 34 * w)), width=max(1, round(w * s * .62)))
        d.ellipse([q[0] - w * s * .28, q[1] - w * s * .28, q[0] + w * s * .28, q[1] + w * s * .28], fill=int(min(255, 90 + 34 * w)))
        p = q
        left -= step
        a += r.normal(0, .30 if depth else .20)
        w *= .955
        if depth < 3 and r.random() < (.34 if depth else .42):
            side = r.choice((-1, 1))
            _limb(d, r, p, a + side * r.uniform(.45, 1.05), w * r.uniform(.45, .72), step * .85, left * r.uniform(.4, .75), depth + 1, s)


def raijuu_eda(n=160, s=4):
    """落雷が地面へ焼き付ける、羊歯の葉のような枝模様"""
    from PIL import ImageDraw
    r = np.random.default_rng(29)
    im = Image.new('L', (n * s, n * s), 0)
    d = ImageDraw.Draw(im)
    c = n * s / 2
    for i in range(8):
        a = i / 8 * 2 * np.pi + r.uniform(-.25, .25)
        _limb(d, r, (c, c), a, r.uniform(4.2, 6.4), 4.2, n * r.uniform(.33, .47), 0, s)
    d.ellipse([c - 7 * s, c - 7 * s, c + 7 * s, c + 7 * s], fill=255)
    g = np.asarray(im, float).reshape(n, s, n, s).mean((1, 3)) / 255
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
    far = np.sqrt(x * x + y * y)
    _save('raijuu_eda', np.clip(g * 1.15 - .25 * far, 0, 1), np.clip((g - .6) * 2, 0, 1), np.clip(1.02 - far * .85 + .16 * (smooth(n, 30, 7) - .5), .03, 1), np.where(g > .13, np.clip(g * 2.2, 0, 1), 0))


def raijuu_ashi(n=64, s=4):
    """雷獣の足跡: 三つの爪と肉球、縁から小さな放電"""
    from PIL import ImageDraw
    r = np.random.default_rng(8)
    im = Image.new('L', (n * s, n * s), 0)
    d = ImageDraw.Draw(im)
    u = n * s / 64
    for i in range(7):
        a = i / 7 * 2 * np.pi + r.uniform(-.3, .3)
        _limb(d, r, (32 * u, 36 * u), a, 2.4, 2.6, r.uniform(17, 28), 1, s)
    oval = lambda x, y, a, b, v: d.ellipse([(x - a) * u, (y - b) * u, (x + a) * u, (y + b) * u], fill=v)
    oval(32, 41, 9.5, 7.5, 250)
    for x, y, t in ((20.5, 28.5, -3.5), (32, 23.5, 0), (43.5, 28.5, 3.5)):
        oval(x, y, 4.6, 6.2, 235)
        d.polygon([((x - 2.6) * u, (y - 5) * u), ((x + 2.6) * u, (y - 5) * u), ((x + t) * u, (y - 16) * u)], fill=255)
    g = np.asarray(im, float).reshape(n, s, n, s).mean((1, 3)) / 255
    _save('raijuu_ashi', np.clip(g, 0, 1), np.clip((g - .7) * 2, 0, 1), np.clip(.2 + .5 * smooth(n, 16, 9) + .35 * g, .03, 1), np.where(g > .2, np.clip(g * 1.8, 0, 1), 0))


raijuu_eda()
raijuu_ashi()
