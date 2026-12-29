"""瞳術・胡蝶の夢: 蝶の翅を四種。一枚の絵は片側の翅（前翅と後翅）で、左が付け根、上が前。textures/fx_mesh/kochou/hane.png
  py.sh tools/fx/kochou.py [見本.png]"""
import math
import os
import sys

import numpy as np
from PIL import Image

N, S = 72, 3
M = N * S
Y, X = (np.mgrid[0:M, 0:M] + .5) / M
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/ninkai/textures/fx_mesh/kochou/hane.png')


def rgb(h):
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], float)


def nami(P, n=26):
    """点列を滑らかな輪に"""
    P = np.array(P, float)
    k = len(P)
    o = []
    for i in range(k):
        a, b, c, d = P[i - 1], P[i], P[(i + 1) % k], P[(i + 2) % k]
        for t in np.linspace(0, 1, n, endpoint=False):
            o.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    return np.array(o)


def naka(P):
    """輪の内側か、縁までの距離"""
    x0, y0 = P[:, 0], P[:, 1]
    x1, y1 = np.roll(x0, -1), np.roll(y0, -1)
    ins = np.zeros(X.shape, bool)
    d = np.full(X.shape, 9.)
    for a, b, c, e in zip(x0, y0, x1, y1):
        ins ^= ((b > Y) != (e > Y)) & (X < (c - a) * (Y - b) / (e - b + 1e-12) + a)
        vx, vy = c - a, e - b
        t = np.clip(((X - a) * vx + (Y - b) * vy) / (vx * vx + vy * vy + 1e-12), 0, 1)
        d = np.minimum(d, np.hypot(X - a - t * vx, Y - b - t * vy))
    return ins, d


MAE = nami([(.02, .44), (.20, .24), (.52, .08), (.86, .035), (.975, .10), (.93, .27), (.80, .44), (.60, .545), (.30, .54), (.06, .49)])
USIRO = nami([(.02, .47), (.24, .49), (.50, .53), (.69, .62), (.715, .75), (.62, .88), (.47, .965), (.30, .93), (.15, .76), (.05, .57)])


def hane(moto, naka_, saki, kuro, suji, ten, kind):
    """moto/naka_/saki=付け根から先への色、kuro=縁、suji=翅脈の濃さ、ten=点の色"""
    im = np.zeros((M, M, 4))
    for P, sei, no in ((USIRO, 1, 1), (MAE, 0, 0)):
        ins, d = naka(P)
        r = np.hypot(X - .03, Y - .47)
        L = r / (.98 if no == 0 else .82)
        c = np.where(L[..., None] < .45, rgb(moto) + (rgb(naka_) - rgb(moto)) * (L[..., None] / .45), rgb(naka_) + (rgb(saki) - rgb(naka_)) * np.clip((L[..., None] - .45) / .5, 0, 1))
        th = np.arctan2(Y - .47, X - .03)
        # 翅脈: 付け根から扇に広がり、中ほどの室で一度分かれる
        n, a0, a1 = (8, -.60, .10) if no == 0 else (7, .08, 1.18)
        f = (th - a0) / (a1 - a0) * n + .22 * np.sin(L * 5 + no)
        v = np.abs((f % 1) - .5) * (a1 - a0) / n * r
        myaku = np.clip(1 - v / (.0068 + .004 * (1 - L)), 0, 1) * (L > .16)
        situ = np.abs(L - (.46 + .05 * np.sin(th * 7)))
        myaku = np.maximum(myaku, np.clip(1 - situ / .010, 0, 1) * (np.abs(th - (a0 + a1) / 2) < (a1 - a0) * .36))
        c = c * (1 - .25 * np.clip(1 - v / .03, 0, 1)[..., None] * (L > .2)[..., None])
        # 縁の帯。先ほど太く、点が並ぶ
        w = (.030 + .085 * np.clip((X - .45) / .5, 0, 1)) if no == 0 else (.028 + .052 * np.clip((Y - .55) / .4, 0, 1))
        huti = np.clip((w - d) / .010 + .5, 0, 1)
        c = c * (1 - huti[..., None]) + rgb(kuro) * huti[..., None]
        c = c * (1 - suji * myaku[..., None]) + rgb(kuro) * suji * myaku[..., None]
        k = len(P)
        for i in range(0, k, 13 if no == 0 else 15):
            p = P[i]
            if p[0] < (.55 if no == 0 else .36):
                continue
            q = p + (np.array([.05, .47]) - p) / np.linalg.norm(np.array([.05, .47]) - p) * (.028 if no == 0 else .026)
            m = np.clip((.0125 - np.hypot(X - q[0], Y - q[1])) / .004 + .5, 0, 1)
            c = c * (1 - m[..., None]) + rgb(ten) * m[..., None]
        if kind == 1 and no == 1:                                   # 後翅の目玉
            for q, R in (((.52, .74), .070), ((.36, .82), .046)):
                e = np.hypot(X - q[0], Y - q[1]) / R
                for a, h in ((1.0, kuro), (.80, 0xF6D27A), (.56, 0x3A2A6A), (.26, 0xFFFFFF)):
                    m = np.clip((a - e) * R / .006 + .5, 0, 1)
                    c = c * (1 - m[..., None]) + rgb(h) * m[..., None]
        if kind == 2 and no == 0:                                   # 前翅の先の紋
            e = np.abs((X - .70) * .8 + (Y - .20) * .9)
            m = np.clip((.030 - e) / .006 + .5, 0, 1) * (d > w) * (X > .5)
            c = c * (1 - .85 * m[..., None]) + rgb(ten) * .85 * m[..., None]
        # 鱗粉の光
        g = np.random.default_rng(41 + no).random(X.shape)
        c = np.clip(c * (.94 + .12 * g[..., None]), 0, 255)
        a = np.clip(.5 + np.where(ins, d, -d) / .004, 0, 1)
        sukasi = .80 if kind == 0 else 1.0
        al = a * np.where(huti + myaku > .4, 1, sukasi + (1 - sukasi) * np.clip(.35 - L, 0, 1) * 2)
        im[..., :3] = im[..., :3] * (1 - a[..., None]) + c * a[..., None]
        im[..., 3] = np.maximum(im[..., 3] * (1 - a), al)
    # 縮める
    q = im.reshape(N, S, N, S, 4)
    al = q[..., 3:].sum((1, 3))
    o = np.concatenate([(q[..., :3] * q[..., 3:]).sum((1, 3)) / np.maximum(al, 1e-6), al / S / S * 255], -1)
    o[..., 3] = np.where(o[..., 3] < 90, 0, np.where(o[..., 3] > 200, 255, o[..., 3]))
    return np.clip(o, 0, 255).astype('u1')


if __name__ == '__main__':
    W = np.concatenate([
        hane(0xE8FFFA, 0xA8EEF0, 0x5AB8D8, 0x1E2A4A, .85, 0xF4FFFF, 0),      # 浅葱
        hane(0xF6E8FF, 0xC49AF0, 0x7A54CC, 0x24123E, .75, 0xFFE9F8, 1),      # 藤
        hane(0xFFFFF4, 0xFFF0C0, 0xF6CC74, 0x5A3A1A, .60, 0xFFFFFF, 2),      # 月
        hane(0xFFF0F4, 0xFFB4CC, 0xE86A9C, 0x4A1430, .70, 0xFFF6E0, 2)], 1)  # 桜
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    Image.fromarray(W, 'RGBA').save(OUT)
    print(W.shape, os.path.getsize(OUT))
    if len(sys.argv) > 1:
        b = Image.new('RGBA', (W.shape[1] * 5, N * 5), (40, 44, 70, 255))
        b.alpha_composite(Image.fromarray(W, 'RGBA').resize(b.size, 0))
        b.convert('RGB').save(sys.argv[1])
