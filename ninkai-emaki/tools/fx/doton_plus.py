"""土遁の追加の術の絵。R=熱 G=加算 B=侵食順(大きいほど最後まで残る) A=濃さ

    python3 tools/fx/doton_plus.py [名前…]
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx')


def fbm(n, m, seed, oct=3):
    """継ぎ目のない雑音"""
    out, amp = np.zeros((n, n)), 0
    for o in range(oct):
        k = m << o
        r = np.random.default_rng(seed + o).random((k, k))
        r = np.pad(r, 2, mode='wrap')
        s = n // k
        im = np.asarray(Image.fromarray((r * 255).astype(np.uint8)).resize(((k + 4) * s, (k + 4) * s), Image.BICUBIC), float) / 255
        out += im[2 * s:2 * s + n, 2 * s:2 * s + n] * .5 ** o
        amp += .5 ** o
    return out / amp


def save(name, heat, add, order, a, cols=1, rows=1, filt='nearest', fps=1, loop=True):
    img = np.stack(np.broadcast_arrays(heat, add, order, a), -1)
    os.makedirs(os.path.dirname(os.path.join(OUT, name)), exist_ok=True)
    Image.fromarray((np.clip(img, 0, 1) * 255).round().astype(np.uint8), 'RGBA').save(os.path.join(OUT, name + '.png'))
    json.dump({'cols': cols, 'rows': rows, 'frames': cols * rows, 'fps': fps, 'loop': loop, 'mode': 'ramp', 'filter': filt}, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))


def tile(name, heat, order, a=1.0):
    img = np.stack(np.broadcast_arrays(heat, np.zeros_like(heat), order, a), -1)
    Image.fromarray((np.clip(img, 0, 1) * 255).round().astype(np.uint8), 'RGBA').save(os.path.join(OUT, 'tile', name + '.png'))


def tsuna(n=128):
    """三つ撚りの太い藁綱。横=長さ 縦=周。斜めに撚れた三本、その上を藁の筋"""
    y, x = np.mgrid[0:n, 0:n] / n
    p = (x + y) * 3 % 1
    body = np.sin(np.pi * p) ** .55
    q = (x * 2.0 - y * 1.0)
    fib = .5 + .5 * np.sin(2 * np.pi * (y * 26 - x * 6 + 1.6 * fbm(n, 8, 4)))
    dash = fbm(n, 16, 9, 2)
    h = .16 + .62 * body - .20 * (p > .86) + .16 * (fib - .5) * body + .22 * (dash - .5)
    # 光の当たる肩
    h += .16 * np.exp(-((p - .36) / .12) ** 2)
    tile('tsuna', np.round(np.clip(h, .03, 1) * 14) / 14, fbm(n, 8, 21))


NAMES = {'tsuna': tsuna}

if __name__ == '__main__':
    for k in sys.argv[1:] or NAMES:
        NAMES[k]()
        print(k)
