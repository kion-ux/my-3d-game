"""大鐘坊の境内の絵: 石畳・灯籠・銀杏の葉・雪。python3 tools/yasha/dai_art.py
一枚 128x128 の台紙: 左上 64x64=敷石の面 / 右上 64x32=石の側面 / 右上の下段 64x32=灯籠の火袋（左半分は灯る前、右半分は灯った後）
下段 y=64..: 銀杏の葉 32x32 を四枚、その下に雪の塊 16x16 を四つと白 16x16"""
import math
import os

import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '../../src/main/resources/assets/ninkai/textures/yasha')
R = np.random.default_rng(108)


def smooth(h, w, cells, tile=True):
    g = R.random((cells, cells))
    y, x = np.mgrid[0:h, 0:w]
    u, v = x / w * cells, y / h * cells
    i, j = np.floor(u).astype(int), np.floor(v).astype(int)
    fu, fv = u - i, v - j
    fu, fv = fu * fu * (3 - 2 * fu), fv * fv * (3 - 2 * fv)
    q = lambda a, b: g[a % cells, b % cells]
    return (q(j, i) * (1 - fu) + q(j, i + 1) * fu) * (1 - fv) + (q(j + 1, i) * (1 - fu) + q(j + 1, i + 1) * fu) * fv


RAMP = np.array([[46, 42, 40], [78, 72, 66], [112, 104, 94], [146, 137, 122], [178, 168, 148], [204, 194, 172]], float)


def ramp(t, steps=11):
    t = np.clip(np.round(t * steps) / steps, 0, 1) * (len(RAMP) - 1)
    i = np.clip(np.floor(t).astype(int), 0, len(RAMP) - 2)
    return RAMP[i] * (1 - (t - i))[..., None] + RAMP[i + 1] * (t - i)[..., None]


def stone(h, w):
    t = .50 + .34 * (smooth(h, w, 4) - .5) + .26 * (smooth(h, w, 9) - .5) + .30 * (R.random((h, w)) - .5)
    pits = R.random((h, w)) < .035
    t[pits] -= .24
    c = ramp(t)
    moss = np.clip(smooth(h, w, 5) - .66, 0, 1) * 5 + .3 * (R.random((h, w)) - .5)
    m = moss > .45
    c[m] = c[m] * .55 + np.array([70, 84, 44]) * .5
    return c


a = np.zeros((128, 128, 4), float)
a[:64, :64, :3] = stone(64, 64)
side = stone(32, 64) * np.linspace(.92, .50, 32)[:, None, None]
a[:32, 64:, :3] = side
a[:64, :, 3] = 255
# 火袋
for lit, x0 in ((0, 64), (1, 96)):
    y, x = np.mgrid[0:32, 0:32]
    frame = (np.abs(x - 15.5) > 12.5) | (np.abs(y - 15.5) > 12.5) | (np.abs(x - 15.5) < 1.2) | (np.abs(y - 15.5) < 1.2)
    d = np.hypot(x - 15.5, y - 19) / 17
    f = np.array([255, 236, 176]) * np.clip(1.25 - d, 0, 1)[..., None] + np.array([236, 138, 52]) * np.clip(d, 0, 1)[..., None]
    c = f if lit else np.full((32, 32, 3), 34.) + smooth(32, 32, 6)[..., None] * 14
    c[frame] = stone(32, 32)[frame] * (.8 if lit else .6)
    a[32:64, x0:x0 + 32, :3] = c
# 銀杏の葉
G = np.array([[150, 92, 20], [204, 140, 26], [238, 184, 44], [252, 220, 96]], float)
for k in range(4):
    y, x = np.mgrid[0:32, 0:32]
    dx, dy = x - 15.5, 27 - y
    ang, r = np.degrees(np.arctan2(dx, dy)), np.hypot(dx, dy)
    half = 62 - 5 * k
    edge = 21 + 1.6 * np.sin(np.radians(ang * 9 + 40 * k)) + 1.0 * np.sin(np.radians(ang * 17 + 90 * k))
    split = np.abs(ang - (4 - 3 * k)) < (1.2 + np.clip(r - (11 + k), 0, 99) * .75)
    leaf = (np.abs(ang) < half) & (r < edge) & (r > 2) & ~(split & (r > 11 + k))
    stem = (np.abs(dx + .10 * (y - 27)) < .9) & (y >= 25)
    t = .42 + .34 * (r / 22) + .16 * np.cos(np.radians(ang * 14)) + .2 * (R.random((32, 32)) - .5)
    t = np.clip(t, 0, 1) * 3
    i = np.clip(np.floor(t).astype(int), 0, 2)
    c = G[i] * (1 - (t - i))[..., None] + G[i + 1] * (t - i)[..., None]
    rim = leaf & (r > edge - 1.6)
    c[rim] = c[rim] * .72
    c[stem] = G[0]
    a[64:96, 32 * k:32 * k + 32, :3] = c
    a[64:96, 32 * k:32 * k + 32, 3] = np.where(leaf | stem, 255, 0)
# 雪
for k in range(4):
    y, x = np.mgrid[0:16, 0:16]
    d = np.hypot((x - 7.5) / (6.4 - .5 * k), (y - 8) / (5.6 + .3 * k)) + .22 * (smooth(16, 16, 4) - .5)
    c = np.array([226, 234, 246]) * (1 - .22 * np.clip((y - 6) / 9, 0, 1))[..., None]
    a[96:112, 16 * k:16 * k + 16, :3] = c
    a[96:112, 16 * k:16 * k + 16, 3] = np.where(d < 1, 255, 0)
a[96:112, 64:80] = 255
os.makedirs(OUT, exist_ok=True)
Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), 'RGBA').save(f'{OUT}/keidai.png')
print('keidai.png')
