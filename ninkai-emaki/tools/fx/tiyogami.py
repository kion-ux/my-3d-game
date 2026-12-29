"""忍法・折鶴の舞: 千代紙の柄を六枚。r=濃さだけで描き、色は Java の六つの色帯が付ける。
  py.sh tools/fx/tiyogami.py [見本.png]"""
import math
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from teiban import sprite

N = 48
Y, X = np.mgrid[0:N, 0:N] + .5
IRO = [(0x4A0614, 0xB01E38, 0xF4A8B0, 0xFFF8F0), (0x081434, 0x1E4A8A, 0x9CC4E4, 0xF8FCFF), (0x5A1408, 0xD04A20, 0xFFC890, 0xFFF6E0), (0x102C18, 0x34743C, 0xB0D890, 0xFAFFE8), (0x260C3C, 0x64348A, 0xCFA4DC, 0xFFF4FF), (0x4A2A08, 0xB87A20, 0xF4D070, 0xFFFBE4)]
JI, ME, SIRO, SUMI = .36, .72, .96, .08


def sakura():
    r = np.full((N, N), JI)
    r[(np.sin(X * .5 + 2 * np.sin(Y * .13)) > .93)] = .26
    for cx, cy, R, t0 in ((12, 13, 9.5, .2), (35, 9, 6.5, .9), (31, 33, 11, .5), (8, 38, 6.0, 1.3), (47, 24, 5.0, .1), (20, 49, 5, .4)):
        dx, dy = X - cx, Y - cy
        d, a = np.hypot(dx, dy), np.arctan2(dy, dx) + t0
        k = np.abs(((a * 5 / math.tau) % 1) - .5) * 2                   # 花弁の間 0、真ん中 1
        w = R * (.62 + .38 * np.sqrt(np.clip(1 - (1 - k) ** 2, 0, 1)) - .16 * (k > .90))
        r = np.where(d < w, np.where(d > w - 1.2, ME, SIRO - .10 * (k < .16)), r)
        r = np.where((d < R * .5) & (np.abs(((a * 10 / math.tau) % 1) - .5) < .10), .58, r)
        r = np.where(d < 1.5, .55, r)
    return r


def seigaiha():
    r = np.full((N, N), JI)
    R = 12
    for j in range(-1, 10):
        for i in range(-1, 4):
            cx, cy = i * 2 * R + (j % 2) * R, j * R / 2 + 6
            d = np.hypot(X - cx, Y - cy)
            m = (d < R) & (Y <= cy + .5)
            q = np.select([d > R - 1.6, d > R - 4, d > R - 5.6, d > R - 8, d > R - 9.4], [SIRO, JI, ME, JI, SIRO], .5)
            r = np.where(m, q, r)
    return r


def asanoha():
    r = np.full((N, N), JI)
    a, h = 24.0, 24 * math.sqrt(3) / 2 * (24 / 20.785)
    best = np.full((N, N), 99.)
    for j in range(-1, 4):
        for i in range(-1, 4):
            x, y = i * a + (j % 2) * a / 2, j * h
            for tri in (((0, 0), (a, 0), (a / 2, h)), ((0, 0), (a, 0), (a / 2, -h))):
                V = [(x + u, y + v) for u, v in tri]
                c = (sum(v[0] for v in V) / 3, sum(v[1] for v in V) / 3)
                for k in range(3):
                    for p, q in ((V[k], c), (V[k], V[(k + 1) % 3])):
                        vx, vy = q[0] - p[0], q[1] - p[1]
                        t = np.clip(((X - p[0]) * vx + (Y - p[1]) * vy) / (vx * vx + vy * vy), 0, 1)
                        best = np.minimum(best, np.hypot(X - p[0] - t * vx, Y - p[1] - t * vy))
    return np.where(best < .8, SIRO, np.where(best < 1.7, .5, r))


def yagasuri():
    u = (X / 12) % 2
    k = np.abs((X % 12) - 6)
    v = ((Y + k * np.where(u < 1, 1, -1) * 1.0) / 24 + (u >= 1) * .5) % 1
    r = np.where(v < .5, SIRO, JI)
    r = np.where((v > .06) & (v < .44) & (np.abs((Y + k) % 3 - 1.5) < .5), .8, r)
    return np.where(k < .6, ME, r)


def sippou():
    r = np.full((N, N), JI)
    R = 12
    for j in range(-1, 4):
        for i in range(-1, 4):
            for o in (0, 1):
                d = np.hypot(X - (i * 2 * R + o * R), Y - (j * 2 * R + o * R))
                r = np.where(np.abs(d - R) < .9, SIRO, r)
    for j in range(5):
        for i in range(5):
            d = np.abs(X - i * R) + np.abs(Y - j * R)
            if (i + j) % 2:
                r = np.where(d < 3.4, ME, r)
                r = np.where(d < 1.6, SIRO, r)
    return r


def kiku():
    ita = (((X // 12) + (Y // 12)) % 2) == 0
    r = np.where(ita, JI, .52)
    for j in range(4):
        for i in range(4):
            if (i + j) % 2 == 0:
                dx, dy = X - i * 12 - 6, Y - j * 12 - 6
                d, a = np.hypot(dx, dy), np.arctan2(dy, dx)
                r = np.where(d < 5.0 + .5 * np.cos(a * 12), np.where(np.cos(a * 12) > -.55, SIRO, ME), r)
                r = np.where(d < 1.5, .55, r)
    return r


def main():
    g = np.random.default_rng(1)
    R, B = np.zeros((N * 2, N * 3)), np.zeros((N * 2, N * 3))
    for i, f in enumerate((sakura, seigaiha, asanoha, yagasuri, sippou, kiku)):
        y, x = i // 3 * N, i % 3 * N
        r = np.clip(f() + (g.random((N, N)) - .5) * .05, 0, 1)
        e = np.minimum(np.minimum(X, N - X), np.minimum(Y, N - Y))      # 紙の縁は白く残る
        r = np.where(e < 1, .90, r)
        R[y:y + N, x:x + N], B[y:y + N, x:x + N] = r, np.clip(.25 + .5 * g.random((N, N)) + .02 * e, .02, 1)
    sprite('tiyogami', R, 0, B, np.ones_like(R), cols=3, rows=2, frames=6)
    if len(sys.argv) > 1:
        S = np.zeros((N * 2, N * 3, 3))
        for i in range(6):
            y, x = i // 3 * N, i % 3 * N
            c = np.array([[(h >> s) & 255 for s in (16, 8, 0)] for h in IRO[i]], float)
            for k in range(3):
                S[y:y + N, x:x + N, k] = np.interp(R[y:y + N, x:x + N], [0, .35, .75, 1], c[:, k])
        Image.fromarray(S.astype('u1')).resize((N * 3 * 6, N * 2 * 6), 0).save(sys.argv[1])


if __name__ == '__main__':
    main()
