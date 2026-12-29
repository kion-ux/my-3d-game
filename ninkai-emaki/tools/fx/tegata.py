"""体術・百裂掌: 朱の手形と、打点に咲く気の花。
  py.sh tools/fx/tegata.py [見本.png]"""
import math
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from teiban import sprite


def cap(X, Y, a, b, r0, r1):
    """太さの変わる棒までの、内側へ正の深さ"""
    vx, vy = b[0] - a[0], b[1] - a[1]
    t = np.clip(((X - a[0]) * vx + (Y - a[1]) * vy) / (vx * vx + vy * vy), 0, 1)
    return (r0 + (r1 - r0) * t) - np.hypot(X - a[0] - t * vx, Y - a[1] - t * vy)


def tegata():
    """右の手形 40×40 を三種。指の節が抜け、掌の真ん中が薄い"""
    n = 40
    R, A, B = np.zeros((n, n * 3)), np.zeros((n, n * 3)), np.zeros((n, n * 3))
    Y, X = np.mgrid[0:n, 0:n] + .5
    for i in range(3):
        g = np.random.default_rng(20 + i)
        j = lambda s: g.uniform(-s, s)
        d = np.full((n, n), -9.)
        d = np.maximum(d, np.minimum(cap(X, Y, (17.5, 24), (22.5, 24.5), 7.0, 6.6), 99))
        d = np.maximum(d, cap(X, Y, (18, 31), (22, 31.5), 5.4, 5.0))
        yubi = [((12.6, 19), (8.8 + j(.6), 8.6 + j(.7)), 2.15, 1.75), ((17.4, 17.5), (16.0 + j(.5), 4.8 + j(.6)), 2.3, 1.85), ((22.2, 17.5), (23.0 + j(.5), 4.2 + j(.6)), 2.3, 1.85), ((26.6, 19), (30.0 + j(.6), 7.6 + j(.7)), 2.2, 1.8), ((27.0, 28.0), (35.0 + j(.6), 19.4 + j(.6)), 2.7, 2.1)]
        kire = np.zeros((n, n))
        for a, b, r0, r1 in yubi:
            d = np.maximum(d, cap(X, Y, a, b, r0, r1))
            for t in (.18, .52):                                  # 節の線
                q = (a[0] + (b[0] - a[0]) * (t + .22), a[1] + (b[1] - a[1]) * (t + .22))
                v = np.array([b[0] - a[0], b[1] - a[1]])
                v = v / np.hypot(*v)
                l = (X - q[0]) * v[0] + (Y - q[1]) * v[1]
                w = np.abs(-(X - q[0]) * v[1] + (Y - q[1]) * v[0])
                kire = np.maximum(kire, (np.abs(l) < .62) & (w < 3))
        # 掌の筋
        for (cx, cy, r, a0, a1) in ((29, 30, 10.5, 2.5, 3.9), (18, 11, 12.5, .9, 2.1), (20, 14.5, 13.8, .85, 1.8)):
            an = np.arctan2(Y - cy, X - cx) % (2 * math.pi)
            kire = np.maximum(kire, (np.abs(np.hypot(X - cx, Y - cy) - r) < .55) & (an > a0) & (an < a1))
        z = np.array(Image.fromarray((g.random((9, 9)) * 255).astype('u1')).resize((n, n), Image.BICUBIC), float) / 255
        ku = np.clip(1 - np.hypot(X - 20.5, Y - 26) / 4.2, 0, 1)      # 掌のくぼみは朱が付かない
        on = (d > 0) & (kire < .5) & (z + .35 * np.clip(d, 0, 1.6) - .55 * ku > .30) & (g.random((n, n)) > .04)
        s = slice(i * n, (i + 1) * n)
        R[:, s] = np.clip(.40 + .24 * z + .20 * (d < 1.1) - .12 * ku, 0, 1)
        A[:, s] = on
        B[:, s] = np.clip(.15 + .85 * (z * .6 + .4 * g.random((n, n))), .02, 1)
    sprite('tegata', R, 0, B, A, cols=3, rows=1, frames=3)
    return R, A


def hana():
    """気の花。八重の花が、筆の一刷けの花弁で"""
    n = 48
    Y, X = np.mgrid[0:n, 0:n] + .5 - n / 2
    r, a = np.hypot(X, Y) / (n / 2), np.arctan2(Y, X)
    R, A, B = np.zeros((n, n)), np.zeros((n, n)), np.zeros((n, n))
    g = np.random.default_rng(3)
    for k, (m, r0, r1, w, of) in enumerate(((8, .30, .97, .30, 0), (8, .16, .70, .30, .39), (6, .05, .42, .36, .1))):
        for i in range(m):
            t = of + i * 2 * math.pi / m + g.uniform(-.06, .06)
            u, v = (X * np.cos(t) + Y * np.sin(t)) / (n / 2), (-X * np.sin(t) + Y * np.cos(t)) / (n / 2)
            s = np.clip((u - r0) / (r1 - r0), 0, 1)
            h = w * .52 * np.sin(np.pi * np.clip(s, 0, 1) ** .75) ** .8 * (r1 - r0 + .25)
            on = (u > r0) & (u < r1) & (np.abs(v) < h)
            e = np.abs(v) / np.maximum(h, 1e-3)
            suji = np.abs(((v / np.maximum(h, 1e-3)) * 2.5) % 1 - .5) < .13
            R = np.where(on, np.clip(.34 + .50 * s + .18 * (e > .78) - .16 * suji * (s < .8), 0, 1), R)
            A = np.where(on, 1, A)
            B = np.where(on, np.clip(1 - s * .75 - .2 * g.random((n, n)), .02, 1), B)
    sprite('ki_hana', R, np.clip(R - .75, 0, 1), B, A)
    return R, A


def main():
    q = [tegata(), hana()]
    if len(sys.argv) > 1:
        S = Image.new('RGB', (1000, 340), (90, 110, 150))
        x = 4
        for r, a in q:
            z = 5 if r.shape[0] == 40 else 7
            c = np.dstack([np.interp(r, [0, .3, .6, .85, 1], v) for v in ([90, 168, 217, 242, 255], [15, 38, 67, 130, 226], [18, 30, 46, 90, 190])])
            i = Image.fromarray(c.astype('u1')).resize((r.shape[1] * z, r.shape[0] * z), 0)
            S.paste(i, (x, 4), Image.fromarray((a * 255).astype('u1')).resize(i.size, 0))
            x += i.width + 10
        S.save(sys.argv[1])


if __name__ == '__main__':
    main()
