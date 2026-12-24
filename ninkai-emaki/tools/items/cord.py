"""鉤縄の縄と鋼糸の絵。縦が長さの向きで、繰り返して貼る。python3 tools/items/build.py cord"""
import os

import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '../../src/main/resources/assets/ninkai/textures/entity')
ROPE = [0x3E2A18, 0x5E4226, 0x85623A, 0xA98350, 0xC9A670]
WIRE = [0x3A4048, 0x6C7680, 0xA3AFB8, 0xDCE6EA]


def rgb(h):
    return h >> 16 & 255, h >> 8 & 255, h & 255


def rope():
    """三つ撚り: 斜めの縞が一周で繋がる。縞ごとに山の明暗を付け、毛羽を散らす"""
    r = np.random.default_rng(7)
    a = np.zeros((24, 8, 4), np.uint8)
    for y in range(24):
        for x in range(8):
            u = ((y + x * 1.5) % 6) / 6                 # 0=撚りの谷
            k = [0, 2, 3, 4, 3, 1][int(u * 6)]
            if r.random() < .10:
                k = max(0, min(4, k + r.choice([-1, 1])))
            a[y, x] = *rgb(ROPE[k]), 255
    return a


def wire():
    a = np.zeros((16, 4, 4), np.uint8)
    for y in range(16):
        for x in range(4):
            a[y, x] = *rgb(WIRE[[1, 3, 2, 1][(x + y // 2) % 4]]), 255
    return a


def main():
    os.makedirs(OUT, exist_ok=True)
    Image.fromarray(rope()).save(os.path.join(OUT, 'rope.png'))
    Image.fromarray(wire()).save(os.path.join(OUT, 'wire.png'))
    print('[items] 縄と糸')
