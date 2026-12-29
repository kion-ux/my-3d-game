"""封印・四方結界: 壁の麻の葉、地面の式、紙垂、方角の札、散る麻の葉。
  py.sh tools/fx/sihou.py [見本.png]"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bakusa import FUDE, Fude
from teiban import sprite

UTI, SOTO = '内清浄外不浄一歩不入固四方', '風火水地天不破金剛結封'


def asanoha():
    """麻の葉 2×1 周期。葉の輪郭がいちばん残り、次に葉脈、面は最初に欠ける。葉の半分ずつで明るさを変えて折り紙のように"""
    W, H, a, h = 80, 70, 40.0, 35.0
    Y, X = np.mgrid[0:H, 0:W] + .5
    P = [(i * a + (j % 2) * a / 2, j * h) for j in range(-1, 4) for i in range(-1, 4)]

    def seg(p, q):
        vx, vy = q[0] - p[0], q[1] - p[1]
        t = np.clip(((X - p[0]) * vx + (Y - p[1]) * vy) / (vx * vx + vy * vy), 0, 1)
        return np.hypot(X - p[0] - t * vx, Y - p[1] - t * vy), t

    rin, myaku, tane = np.full((H, W), 99.0), np.full((H, W), 99.0), np.zeros((H, W))
    best = np.full((H, W), 99.0)
    for x, y in P:
        for tri in (((0, 0), (a, 0), (a / 2, h)), ((0, 0), (a, 0), (a / 2, -h))):
            V = [(x + u, y + v) for u, v in tri]
            c = (sum(v[0] for v in V) / 3, sum(v[1] for v in V) / 3)
            for k in range(3):
                rin = np.minimum(rin, seg(V[k], c)[0])
                myaku = np.minimum(myaku, seg(V[k], V[(k + 1) % 3])[0])
                # この三角（辺 k と重心）の中か
                A, B = np.array(V[k]), np.array(V[(k + 1) % 3])
                s = lambda p, q: (q[0] - p[0]) * (Y - p[1]) - (q[1] - p[1]) * (X - p[0])
                q = np.stack([s(A, B), s(B, c), s(c, A)])
                on = (q >= 0).all(0) | (q <= 0).all(0)
                tane = np.where(on, .5 + .5 * math.sin(math.atan2(B[1] - A[1], B[0] - A[0]) * 2 + (1.3 if tri[2][1] > 0 else -.6)), tane)
    g = np.random.default_rng(3).random((H, W))
    m1, m2 = rin < 1.05, myaku < .62
    r = np.where(m1, .92, np.where(m2, .66, .16 + .26 * np.round(tane * 4) / 4 + .05 * (g > .8)))
    fuku = np.clip(1 - np.minimum(rin, myaku) / 7, 0, 1)
    b = np.where(m1, .84 + .14 * g, np.where(m2, .60 + .18 * g, .06 + .40 * fuku + .10 * g))
    a_ = np.where(m1, 1, np.where(m2, .85, np.where(rin < 2.1, .56, .28)))
    sprite('sihou_asanoha', r, np.where(m1, .35, 0), b, a_)
    return r, a_


def ha():
    """麻の葉が一枚。菱の葉"""
    n = 32
    Y, X = (np.mgrid[0:n, 0:n] + .5 - n / 2) / (n / 2)
    d = np.abs(X) / .95 + np.abs(Y) / .55
    m = d < 1
    r = np.where(d > .84, .95, np.where(np.abs(Y) < .06, .72, np.where(Y < 0, .44, .24)))
    sprite('sihou_ha', r, np.where(d > .84, .4, 0), np.clip(1 - d * .8 + .1 * np.sin(X * 9), .02, 1), m * 1.0)
    return r, m * 1.0


def side():
    """紙垂。四つ折れの稲妻の紙"""
    w, h = 32, 80
    im = Image.new('L', (w * 4, h * 4), 0)
    to = Image.new('L', (w * 4, h * 4), 0)
    d, t = ImageDraw.Draw(im), ImageDraw.Draw(to)
    for i in range(4):
        x, y = (10 if i % 2 == 0 else 5) + i * 1.6 - 2, 1 + i * 18.6
        q = [(x, y + (2.5 if i else 0)), (x + 15, y), (x + 15, y + 21), (x, y + 23.5)]
        q = [(a * 4, b * 4) for a, b in q]
        d.polygon(q, fill=255)
        t.polygon(q, fill=[235, 190, 226, 178][i])
        t.line([q[0], q[1]], fill=110, width=5)
        t.line([q[3], q[2]], fill=255, width=4)
    f = lambda i: np.array(i.resize((w, h), Image.BOX), float) / 255
    a, r = f(im), f(to)
    a = (a > .5) * 1.0
    Y, X = np.mgrid[0:h, 0:w]
    sprite('sihou_side', np.clip(r + .05 * np.sin(X * 1.3 + Y * .4), 0, 1) * a, 0, np.clip(.95 - Y / h * .8, 0, 1), a)
    return r, a


def huda():
    """方角の札 四枚。墨の一字、上に三つ点、下に式の線"""
    w, h = 24, 64
    R, A, B = np.zeros((h, w * 4)), np.zeros((h, w * 4)), np.zeros((h, w * 4))
    for i, ch in enumerate('東南西北'):
        s = 4
        im = Image.new('L', (w * s, h * s), 0)
        d = ImageDraw.Draw(im)
        d.text((w * s / 2, h * s * .46), ch, font=ImageFont.truetype(FUDE, 21 * s), fill=255, anchor='mm')
        for k in range(3):
            d.ellipse([(6 + 6 * k - 1.4) * s, 7 * s, (6 + 6 * k + 1.4) * s, 9.8 * s], fill=255)
        for k in range(3):
            d.line([(5 * s, (47 + 4 * k) * s), ((19 - 2 * k) * s, (46.4 + 4 * k) * s)], fill=255, width=int(1.4 * s))
        d.rectangle([1.6 * s, 1.6 * s, (w - 1.6) * s, (h - 1.6) * s], outline=170, width=int(.9 * s))
        k = np.array(im.resize((w, h), Image.BOX), float) / 255
        Y, X = np.mgrid[0:h, 0:w]
        g = np.random.default_rng(i).random((h, w))
        a = np.ones((h, w))
        a[0, 0] = a[0, -1] = a[-1, 0] = a[-1, -1] = 0
        a[-1, g[-1] > .6] = 0
        R[:, i * w:(i + 1) * w] = np.clip(.88 + .06 * (g - .5) - .10 * (X == 0) - .06 * (X == w - 1) - k * .86, .02, 1)
        A[:, i * w:(i + 1) * w], B[:, i * w:(i + 1) * w] = a, np.clip(1 - Y / h * .7 - .25 * g, .02, 1)
    sprite('sihou_huda', R, 0, B, A, cols=4, rows=1, frames=4)
    return R, A


def siki():
    """地面の式。四角の二重枠を角から一筆ずつ、辺に沿う文字、四隅の丸、真ん中の輪に「界」"""
    F = Fude(320)

    def suji(p, q, futo, j0, j1, seed):
        p, q = np.array(p, float), np.array(q, float)
        v = q - p
        L = np.hypot(*v)
        v /= L
        t, c = (F.x - p[0]) * v[0] + (F.y - p[1]) * v[1], -(F.x - p[0]) * v[1] + (F.y - p[1]) * v[0]
        u = np.clip(t / L, 0, 1)
        e = c / (futo * (1.35 - .85 * u) * (1 + .12 * np.sin(u * 23 + seed)))
        m = np.clip((1 - np.abs(e)) * 5, 0, 1) * (t > -futo * .6) * (t < L)
        ke = np.random.default_rng(seed).random(40)[np.clip(((e + 1) * 20).astype(int), 0, 39)]
        F.oku(m * np.where(ke < np.clip((u - .5) * 1.3, 0, .8), 0, 1), j0 + (j1 - j0) * u)

    for K, futo, o in ((.965, .020, 0), (.775, .012, .12)):
        q = [(-K, -K), (K, -K), (K, K), (-K, K)]
        for i in range(4):
            suji(q[i], q[(i + 1) % 4], futo, o + i * .10, o + i * .10 + .16, 3 + i)
    for i in range(4):
        th = i * math.pi / 2
        R = lambda x, y: (x * math.cos(th) - y * math.sin(th), x * math.sin(th) + y * math.cos(th))
        n = len(SOTO)
        for k, ch in enumerate(SOTO):
            x, y = R(-.70 + 1.40 * k / (n - 1), -.870)
            F.ji(SOTO[(k + 3 * i) % n], x, y, .066, math.degrees(th), .20 + .1 * i + .2 * k / n, .26 + .1 * i + .2 * k / n, 10 * i + k)
        x, y = R(-.870, -.870)
        d = np.hypot(F.x - x, F.y - y)
        F.oku(np.clip((.052 - np.abs(d - .010)) / .02, 0, 1), .05 + .1 * i)
        suji(R(-.765, -.765), R(-.40, -.40), .016, .42 + .05 * i, .60 + .05 * i, 30 + i)
        x, y = R(0, -.605)
        F.ji('北東南西'[i], x, y, .155, math.degrees(th), .55 + .06 * i, .64 + .06 * i, 50 + i)
    F.wa(.44, .020, .55, .85, 5, 40)
    F.wa(.36, .010, .62, .90, 8, 200)
    F.ji('界', 0, 0, .33, 0, .82, 1, 77)
    F.tobasi(46, .3, 1.25, 9)
    return F.dasu('sihou_siki')


def main():
    t = [asanoha(), ha(), side(), huda(), siki()[::-1]]
    if len(sys.argv) > 1:
        S = Image.new('RGB', (980, 660), (120, 140, 110))
        x = 4
        for r, a in t:
            z = 2 if r.shape[0] >= 300 else 4
            c = np.interp(np.asarray(r)[..., None], [0, 1], [0, 255]).repeat(3, -1)
            i = Image.fromarray(c.astype('u1')).resize((r.shape[1] * z, r.shape[0] * z), 0)
            m = Image.fromarray((np.asarray(a) * 255).astype('u1')).resize(i.size, 0)
            if x + i.width > 980 and z == 4:
                x = 4
            S.paste(i, (x, 4), m) if r.shape != (64, 96) and z == 4 else S.paste(i.resize((330, 330)) if z == 2 else i, (640 if z == 2 else 4, 324), m.resize((330, 330)) if z == 2 else m)
            x += i.width + 6
        S.save(sys.argv[1])


if __name__ == '__main__':
    main()
