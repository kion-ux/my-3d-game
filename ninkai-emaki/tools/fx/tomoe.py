"""三つ巴の光紋（雷神の太鼓の皮に浮かぶ）。R=熱 G=加算 B=侵食順 A=濃さ"""
import json
import os

import numpy as np
from PIL import Image

N, S = 96, 5
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx')
y, x = (np.mgrid[0:N * S, 0:N * S] + .5) / (N * S) * 2 - 1
r = np.hypot(x, y)
d = np.full_like(r, 9.0)  # 巴の形への符号つき距離
for k in range(3):
    t0 = k * 2 * np.pi / 3
    for s in np.linspace(0, 1, 60):
        a, q, w = t0 + s * 1.95, .345 + .275 * s ** .8, .190 * (1 - s) ** 1.3 + .008
        d = np.minimum(d, np.hypot(x - q * np.cos(a), y - q * np.sin(a)) - w)
ring = np.minimum(np.abs(r - .77) - .028, 9)
stud = np.full_like(r, 9.0)
for i in range(18):
    a = i * 2 * np.pi / 18
    stud = np.minimum(stud, np.hypot(x - .90 * np.cos(a), y - .90 * np.sin(a)) - .042)
shape = np.minimum(np.minimum(d, ring), stud) < 0
skin = r < .985
box = lambda v: v.reshape(N, S, N, S).mean((1, 3))
a_mark, a_skin = box(shape.astype(float)), box(skin.astype(float))
rr = box(r)
heat = np.where(a_mark > .45, .82 + .18 * (1 - rr), .16 + .14 * (1 - rr) ** 2)
rng = np.random.default_rng(3)
order = np.clip(.35 + .45 * (1 - rr) + rng.random((N, N)) * .25, .02, 1)
img = np.stack([heat, np.where(a_mark > .45, 1, .35), order, a_skin * np.where(a_mark > .45, 1, .82)], -1)
Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8), 'RGBA').save(os.path.join(OUT, 'drum_tomoe.png'))
json.dump({'cols': 1, 'rows': 1, 'frames': 1, 'fps': 1, 'loop': True, 'mode': 'ramp', 'filter': 'nearest'}, open(os.path.join(OUT, 'drum_tomoe.json'), 'w'), separators=(',', ':'))
