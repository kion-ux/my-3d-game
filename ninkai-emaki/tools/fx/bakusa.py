"""封印・縛鎖陣: 地面に筆で書かれる封印式。外の輪・内の星・真ん中の字の三枚。b に書き順を入れてあり、erode を 1→0 にすると一画ずつ書かれていく。
  py.sh tools/fx/bakusa.py [見本.png]"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from teiban import ASSETS, sprite

FUDE = ASSETS + '/font/fude.ttf'
SOTO = '鉄鎖八方地脈為根縛足止影封息禁動重如山岳堅如金剛一歩不出万力不破'
UTI = '我書一字汝繋百年鎖鳴三度其罪即眠'
SS = 3
rnd = np.random.default_rng(5)


class Fude:
    """筆で描く面。k=濃さ、j=書いた順 0..1"""

    def __init__(s, n):
        s.n, s.N = n, n * SS
        s.k, s.j = np.zeros((s.N, s.N)), np.ones((s.N, s.N))
        s.y, s.x = np.mgrid[-1:1:s.N * 1j, -1:1:s.N * 1j]

    def oku(s, m, junjo):
        u = m > s.k
        s.j = np.where((m > .08) & (u | (s.j > .999)), junjo, s.j)
        s.k = np.maximum(s.k, m)

    def wa(s, r, futo, j0, j1, seed, hajime=-90.0):
        """一筆の輪。入りは太く、払うほどかすれる"""
        d, a = np.hypot(s.x, s.y), (np.degrees(np.arctan2(s.y, s.x)) - hajime) % 360 / 360
        q = np.random.default_rng(seed)
        w = futo * (1.25 - .75 * a ** 1.6) * (1 + .16 * np.sin(a * 23 + seed) + .10 * np.sin(a * 61))
        e = (d - r * (1 + .006 * np.sin(a * 2 * math.pi * 3 + seed))) / w
        m = np.clip((1 - np.abs(e)) * 6, 0, 1)
        ke = q.random(64)[np.clip(((e + 1) * 32).astype(int), 0, 63)]          # 穂先の割れ
        m *= np.where(ke < np.clip((a - .35) * 1.15, 0, .85), 0, 1)
        s.oku(m, j0 + (j1 - j0) * a)

    def suji(s, p, q, futo, j0, j1, seed):
        p, q = np.array(p, float), np.array(q, float)
        v = q - p
        L = np.hypot(*v)
        v /= L
        t, c = (s.x - p[0]) * v[0] + (s.y - p[1]) * v[1], -(s.x - p[0]) * v[1] + (s.y - p[1]) * v[0]
        u = np.clip(t / L, 0, 1)
        w = futo * (1.3 - .8 * u) * (1 + .12 * np.sin(u * 19 + seed))
        e = c / w
        m = np.clip((1 - np.abs(e)) * 5, 0, 1) * (t > -futo * .4) * (t < L)
        ke = np.random.default_rng(seed).random(40)[np.clip(((e + 1) * 20).astype(int), 0, 39)]
        m = m * np.where(ke < np.clip((u - .45) * 1.2, 0, .8), 0, 1)
        s.oku(m * (np.hypot(s.x, s.y) > .605), j0 + (j1 - j0) * u)          # 字の輪には入らない

    def ji(s, ch, cx, cy, px, rot, j0, j1, seed):
        P = int(px * s.N)
        f = ImageFont.truetype(FUDE, P)
        im = Image.new('L', (P * 2, P * 2), 0)
        ImageDraw.Draw(im).text((P, P), ch, font=f, fill=255, anchor='mm')
        im = im.rotate(-rot, Image.BICUBIC)
        a = np.array(im, float) / 255
        q = np.random.default_rng(seed)
        a = a * np.where(q.random((a.shape[0], 1)) > .80, .72, 1)
        x0, y0 = int((cx + 1) / 2 * s.N) - P, int((cy + 1) / 2 * s.N) - P
        yy, xx = np.mgrid[0:P * 2, 0:P * 2]
        th = math.radians(rot)
        u = ((xx - P) * math.cos(th) + (yy - P) * math.sin(th)) / P, (-(xx - P) * math.sin(th) + (yy - P) * math.cos(th)) / P
        jun = np.clip(.5 + .62 * (u[1] * .8 + u[0] * .45), 0, 1)               # 左上から右下へ
        M, J = np.zeros((s.N, s.N)), np.ones((s.N, s.N))
        ax, ay, bx, by = max(0, x0), max(0, y0), min(s.N, x0 + P * 2), min(s.N, y0 + P * 2)
        M[ay:by, ax:bx] = a[ay - y0:by - y0, ax - x0:bx - x0]
        J[ay:by, ax:bx] = jun[ay - y0:by - y0, ax - x0:bx - x0]
        s.oku(M, j0 + (j1 - j0) * J)

    def tobasi(s, n, r0, r1, seed):
        """飛び散った墨"""
        q = np.random.default_rng(seed)
        for _ in range(n):
            a, r, w = q.uniform(0, 6.283), q.uniform(r0, r1), .002 + .008 * q.random() ** 3
            d = np.hypot(s.x - r * math.cos(a), s.y - r * math.sin(a))
            s.oku(np.clip((w - d) / w * 4, 0, 1), min(1, (a + 1.57) % 6.283 / 6.283 + .02))

    def dasu(s, name):
        f = lambda a: np.array(Image.fromarray((np.clip(a, 0, 1) * 255).astype('u1')).resize((s.n, s.n), Image.BOX), float) / 255
        k = f(s.k)
        nijimi = np.array(Image.fromarray((k * 255).astype('u1')).filter(ImageFilter.GaussianBlur(1.6)), float) / 255
        g = np.random.default_rng(3).random((s.n, s.n))
        a = np.where(k > .42, 1, np.where(nijimi > .30, .55, 0))
        # 明るさ: 墨だまりは黒く、かすれは灰に
        r = np.clip(.30 + .34 * (1 - k) + .12 * (g > .86) - .10 * (g < .10), 0, 1)
        sprite(name, r, 0, 1 - np.clip(f(s.j) * .94 + .03, 0, 1), a)
        return np.where(a > 0, a, 0), r


def main():
    A = Fude(512)
    A.wa(.955, .022, 0, .55, 1)
    A.wa(.745, .013, .25, .75, 2, 90)
    for i, ch in enumerate(SOTO):
        t = i / 32 * 2 * math.pi - math.pi / 2
        A.ji(ch, .850 * math.cos(t), .850 * math.sin(t), .074, math.degrees(t) + 90, .12 + .80 * i / 32, .18 + .80 * i / 32, i)
    A.tobasi(70, .70, .99, 9)
    B = Fude(512)
    ten = [(.93 * math.cos(math.radians(22.5 + 45 * i)), .93 * math.sin(math.radians(22.5 + 45 * i))) for i in range(8)]
    for i in range(8):                                        # 八つの点を三つおきに結ぶ星
        B.suji(ten[i * 3 % 8], ten[(i * 3 + 3) % 8], .016, i / 8 * .62, (i + 1) / 8 * .62, 20 + i)
    for i, (x, y) in enumerate(ten):                          # 鎖の出る穴
        d = np.hypot(B.x - x * .985, B.y - y * .985)
        B.oku(np.clip((.060 - d) / .060 * 7, 0, 1), .02 + i / 8 * .6)
    B.wa(.60, .012, .40, .80, 5, 0)
    B.wa(.40, .018, .50, .90, 6, 180)
    for i, ch in enumerate(UTI):
        t = i / 16 * 2 * math.pi - math.pi / 2
        B.ji(ch, .502 * math.cos(t), .502 * math.sin(t), .072, math.degrees(t) + 90, .55 + .40 * i / 16, .60 + .40 * i / 16, 40 + i)
    B.tobasi(40, .3, .95, 10)
    C = Fude(256)
    C.ji('縛', 0, 0, .86, 0, 0, 1, 77)
    C.tobasi(24, .5, .95, 11)
    o = [x.dasu(n) for x, n in ((A, 'baku_soto'), (B, 'baku_uti'), (C, 'baku_ji'))]
    if len(sys.argv) > 1:
        im = [np.array(Image.fromarray(((.72 - (.72 - r * .4) * a) * 255).astype('u1')).resize((512, 512), Image.NEAREST)) for a, r in o]
        Image.fromarray(np.concatenate(im, 1)).save(sys.argv[1])


if __name__ == '__main__':
    main()
