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


def raisou_mizo(n=96, s=4):
    """五本の爪が地を裂いた溝。上下がつながり、縁の土がささくれる"""
    y, x = (np.mgrid[0:n * s, 0:n * s] + .5) / (n * s) * 2 - 1
    rough, fine = smooth(n * s, 24, 1) - .5, smooth(n * s, 80, 2) - .5
    a, heat = np.zeros_like(x), np.zeros_like(x)
    for i in range(5):
        c = (i - 2) * .36 + .045 * np.sin(np.pi * y * (1 + i % 2) + i * 1.7) * np.cos(np.pi * y / 2)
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
    json.dump({'cols': 1, 'rows': 1, 'frames': 1, 'fps': 1, 'loop': True, 'mode': 'ramp', 'filter': 'nearest'}, open(os.path.join(OUT, 'raisou_mizo.json'), 'w'), separators=(',', ':'))


raisou_mizo()
