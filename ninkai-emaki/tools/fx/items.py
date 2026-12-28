"""忍具と巻物の効果の絵。R=熱 G=加算 B=侵食順 A=濃さ
item_mon   : 16系統の紋（School の並び）。HUD の紋と同じ絵を、光と墨で描ける濃淡に直した物
item_scrap : 焼けて舞う紙片。縁が焦げ、くるくる回る 4種×8コマ
item_log   : 身代わりの丸太の木口
"""
import json
import pathlib
import sys

import numpy as np
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[2]
TEX = ROOT / 'src/main/resources/assets/ninkai/textures'
OUT = TEX / 'fx'
sys.path.insert(0, str(ROOT / 'tools/items'))
from crest import SCHOOLS  # noqa: E402


def save(name, arr, cols, rows, frames, fps, loop):
    Image.fromarray((np.clip(arr, 0, 1) * 255).astype(np.uint8), 'RGBA').save(OUT / f'{name}.png', optimize=True)
    json.dump({'cols': cols, 'rows': rows, 'frames': frames, 'fps': fps, 'loop': loop, 'mode': 'ramp', 'filter': 'nearest'}, open(OUT / f'{name}.json', 'w'), separators=(',', ':'))


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def noise(h, w, cell, rng, wrap=True):
    g = rng.random((max(2, int(np.ceil(h / cell)) + 1), max(2, int(np.ceil(w / cell)) + 1)))
    y, x = np.mgrid[0:h, 0:w] / cell
    i, j = y.astype(int), x.astype(int)
    u, v = y - i, x - j
    u, v = u * u * (3 - 2 * u), v * v * (3 - 2 * v)
    return (g[i, j] * (1 - v) + g[i, j + 1] * v) * (1 - u) + (g[i + 1, j] * (1 - v) + g[i + 1, j + 1] * v) * u


def mon():
    n, rng = 64, np.random.default_rng(5)
    sheet = np.zeros((n * 4, n * 4, 4))
    for i, s in enumerate(x for x in SCHOOLS if x != 'hiden'):
        im = np.asarray(Image.open(ROOT / f'src/main/resources/assets/ninkai/textures/jutsu/school/{s}.png').convert('RGBA').resize((n, n), Image.LANCZOS)).astype(float) / 255
        rgb, a = im[..., :3], im[..., 3]
        v = rgb.max(-1) * .65 + rgb.mean(-1) * .35
        y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
        r = np.hypot(x, y)
        lo, hi = np.percentile(v[r > .92], 60), np.percentile(v, 97)
        m = smooth(.16, .42, (v - lo) / (hi - lo)) * a * smooth(1.0, .94, r)
        heat = np.clip((v - lo) / (hi - lo), 0, 1) * .75 + .22
        order = np.clip(.12 + .55 * noise(n, n, 9, rng) + .35 * (1 - r), .02, 1)
        sheet[i // 4 * n:i // 4 * n + n, i % 4 * n:i % 4 * n + n] = np.stack([heat, .3 + .7 * smooth(.6, .95, heat), order, m], -1)
    save('item_mon', sheet, 4, 4, 16, 1, True)


def scrap():
    n, k = 24, 6
    sheet = np.zeros((n * 4, n * 8, 4))
    for kind in range(4):
        rng = np.random.default_rng(kind + 41)
        ang = np.sort(rng.random(9) * 2 * np.pi)
        rad = .62 + .34 * rng.random(9)
        big = n * k
        y, x = (np.mgrid[0:big, 0:big] + .5) / big * 2 - 1
        rag = noise(big, big, 9, rng)
        ink = noise(big, big, 20, rng)
        for f in range(8):
            t = f / 8 * 2 * np.pi
            sq, sk = np.cos(t), .35 * np.sin(t)
            w = .16 + .84 * abs(sq)
            c, s = np.cos(t * .5 + kind), np.sin(t * .5 + kind)
            px, py = x * c + y * s, -x * s + y * c
            py = (py + sk * px * px * 1.2) / w
            r, a = np.hypot(px, py), np.arctan2(py, px) % (2 * np.pi)
            edge = np.interp(a, ang, rad, period=2 * np.pi) * .92 + (rag - .5) * .30
            inn = edge - r
            m = inn > 0
            char = smooth(.26, .02, inn)                      # 縁へ向けて焦げる
            stroke = (ink > .60) & (inn > .2)                  # 残った筆の跡
            fold = .5 + .5 * np.sin(px * 5 + kind)
            heat = np.where(stroke, .22, .78 + .14 * fold * (1 if sq > 0 else .4) - .12 * (sq < 0)) * (1 - char) + .06 * char
            heat = np.where(m & (inn < .045), .40, heat)       # 灰の細い縁
            cell = np.stack([heat, np.zeros_like(heat), np.clip(inn * 1.3 + .1, .02, 1), m.astype(float)], -1)
            cell[..., :3] *= cell[..., 3:]
            v = cell.reshape(n, k, n, k, 4).mean((1, 3))
            al = v[..., 3:]
            v[..., :3] = np.where(al > 0, v[..., :3] / np.maximum(al, 1e-6), 0)
            v[..., 3] = al[..., 0] > .42
            sheet[kind * n:kind * n + n, f * n:f * n + n] = v
    save('item_scrap', sheet, 8, 4, 32, 14, True)


def log():
    n, k = 32, 5
    big = n * k
    rng = np.random.default_rng(8)
    y, x = (np.mgrid[0:big, 0:big] + .5) / big * 2 - 1
    r = np.hypot(x + .08, y - .05) + (noise(big, big, 60, rng) - .5) * .16
    ringv = .5 + .5 * np.sin(r * 38)
    a = np.arctan2(y, x)
    heat = .66 + .16 * ringv - .18 * r
    for c0, l in ((.6, .7), (2.7, .5), (4.4, .62)):           # 乾いた割れ
        d = np.abs((a - c0 + np.pi) % (2 * np.pi) - np.pi) * r
        heat = np.where((d < .035 * (r / .5)) & (r < l + .2) & (r > .06), .20, heat)
    R = np.hypot(x, y)
    heat = np.where(R > .86, .24 + .10 * noise(big, big, 12, rng), heat)
    m = R < .985
    v = np.stack([heat * m, 0 * R, np.clip(1 - R * .8, .02, 1), m.astype(float)], -1).reshape(n, k, n, k, 4).mean((1, 3))
    v[..., 0] /= np.maximum(v[..., 3], 1e-3)
    v[..., 3] = v[..., 3] > .5
    save('item_log', v, 1, 1, 1, 1, True)


if __name__ == '__main__':
    mon()
    scrap()
    log()
