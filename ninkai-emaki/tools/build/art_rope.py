#!/usr/bin/env python3
"""引き綱(hikizuna)の絵を描く: 提灯3色・旗3色・綱・鉤。→ textures/entity/hikizuna.png, textures/block/hikizuna.png"""
import os

import numpy as np
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "src/main/resources/assets/ninkai/textures"))
RAMP = {  # 暗→明 6段(影は紫、明部は黄へ寄せる)
    "aka": ["5a1418", "8f1f1c", "c23322", "e4552d", "f98a48", "ffd08a"],
    "shiro": ["8a6236", "bd8c4c", "e2b96e", "f5d998", "fdeec2", "fffbe8"],
    "ki": ["8a4a12", "c1701a", "ea9c26", "fbc344", "ffe07c", "fff6c8"],
}


def rgb(h): return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def lantern(ramp, mark):
    """16x20: 縦に竹ひごの節、中央が明るい紙の胴"""
    a = np.zeros((20, 16, 4), np.uint8)
    for y in range(20):
        for x in range(16):
            u = (x + .5) / 16 * 2 - 1
            v = (y + .5) / 20 * 2 - 1
            lum = 1.02 - .55 * u * u - .30 * v * v
            rib = y % 4
            lum += {0: -.24, 1: .07, 2: .04, 3: -.05}[rib]
            k = max(0, min(5, int(lum * 5.6)))
            a[y, x] = (*rgb(ramp[k]), 255)
    ink = rgb("2a1512")
    for y, row in enumerate(mark):
        for x, ch in enumerate(row):
            if ch == "#":
                yy, xx = 5 + y, 4 + x
                c = a[yy, xx, :3].astype(float)
                a[yy, xx, :3] = (c * .18 + np.array(ink) * .82).astype(np.uint8)
    return a


HI = ["...##...", "...##..#", "#..##.##", "##.##.#.", ".#.##...", "..####..", "..#..#..", ".##..##.", "##....##"]      # 炎を思わせる筆の印
WA = ["..####..", ".#....#.", "#......#", "#..##..#", "#..##..#", "#......#", ".#....#.", "..####..", "........"]      # 二重の輪
TE = ["........", ".######.", "...##...", ".######.", "...##...", "..#..#..", ".##..##.", "##....##", "........"]


def main():
    im = np.zeros((64, 64, 4), np.uint8)
    for i, (k, m) in enumerate((("aka", HI), ("shiro", WA), ("ki", TE))):
        im[0:20, i * 16:i * 16 + 16] = lantern(RAMP[k], m)
        r = RAMP[k]
        for y in range(10):                                   # 上下の面(中央が明るい)
            for x in range(16):
                d = max(abs(x - 7.5) / 8, abs(y - 4.5) / 5)
                im[20 + y, i * 16 + x] = (*rgb(r[int((1 - d) * 4) + 1]), 255)
    wood = [rgb(c) for c in ("1a1216", "2c1d1e", "42292a", "5c3a33", "7b5344")]
    for y in range(4):
        for x in range(16):
            im[30 + y, x] = (*wood[[3, 2, 1, 0][y] + (1 if x in (3, 4, 11) and y < 2 else 0)], 255)
    straw = [rgb(c) for c in ("4a3622", "6b5031", "8d6d43", "b08d5a", "ceb07c")]
    for y in range(4):
        for x in range(32):
            im[34 + y, x] = (*straw[max(0, min(4, 2 + (1 if (x + y) % 4 == 0 else -1 if (x + y) % 4 == 2 else 0) + (1 if y == 0 else -1 if y == 3 else 0)))], 255)
    flags = {"r": ["5c1719", "8a2320", "b53327", "d1523a"], "b": ["141d38", "1e2f5a", "2f4a86", "5476b4"], "y": ["7a4d18", "b27a26", "dba53a", "f3cf72"]}
    for i, k in enumerate("rby"):
        r = [rgb(c) for c in flags[k]]
        for y in range(18):
            for x in range(14):
                fold = [2, 2, 3, 2, 1, 2, 2, 3, 3, 2, 1, 1, 2, 2][x]
                t = fold - (1 if y < 2 or y > 15 else 0)
                if y in (3, 13): t = 3
                if y == 17 and x % 4 == 3: continue
                dx, dy = abs(x - 6.5), abs(y - 8)
                if 2.2 < dx + dy < 4.6 or dx + dy < 1.2: t = 3 if k != "y" else 0
                im[40 + y, i * 16 + x] = (*r[max(0, min(3, t))], 255)
    os.makedirs(os.path.join(ROOT, "entity"), exist_ok=True); os.makedirs(os.path.join(ROOT, "block"), exist_ok=True)
    Image.fromarray(im).save(os.path.join(ROOT, "entity", "hikizuna.png"))
    iron = [rgb(c) for c in ("1c1f26", "2f343d", "4a515c", "6f7885", "a3acb8")]
    b = np.zeros((16, 16, 4), np.uint8)
    for y in range(16):
        for x in range(16):
            b[y, x] = (*iron[max(0, min(4, [3, 2, 2, 1][x % 4] + (1 if (y + x // 4) % 7 == 0 else 0) - (1 if y % 5 == 4 else 0)))], 255)
    Image.fromarray(b).save(os.path.join(ROOT, "block", "hikizuna.png"))


main()
