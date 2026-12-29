"""封印・言霊: 宙に書かれる大きな「止」（四画、書き順つき）と、朱の落款、敵に付く小さな「止」。
  筆の道 MICHI は client/jutsu/teiban/KotodamaFx.java の MICHI と同じ。
  py.sh tools/fx/kotodama.py [見本.png]"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bakusa import FUDE
from teiban import sprite

# 四画。(x, y) は字の枠 -1..1（y は上が正）と、そこでの筆の太さ
MICHI = [
    [(.08, .92, .10), (.13, .80, .125), (.10, .40, .092), (.09, .00, .096), (.11, -.46, .118), (.10, -.60, .10)],
    [(.10, .26, .07), (.24, .28, .085), (.46, .31, .070), (.66, .37, .098), (.74, .33, .07)],
    [(-.50, .34, .085), (-.45, .24, .108), (-.47, -.10, .080), (-.46, -.44, .104), (-.47, -.58, .08)],
    [(-.94, -.60, .085), (-.82, -.55, .118), (-.40, -.565, .080), (.10, -.55, .078), (.56, -.52, .094), (.84, -.50, .128), (.95, -.585, .07)],
]


def spl(P, n):
    """通る点をなめらかに（Catmull-Rom）"""
    P = np.array(P, float)
    P = np.vstack([2 * P[0] - P[1], P, 2 * P[-1] - P[-2]])
    o = []
    for i in range(1, len(P) - 2):
        t = np.linspace(0, 1, n, endpoint=i == len(P) - 3)[:, None]
        a, b, c, d = P[i - 1:i + 3]
        o.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    return np.vstack(o)


def moji(N, S=2, kasure=1.0, keta=.95):
    W = N * S
    Y, X = np.mgrid[1:-1:W * 1j, -1:1:W * 1j] * 1.0
    K, J, C = np.zeros((W, W)), np.ones((W, W)), np.zeros((W, W))
    for k, m in enumerate(MICHI):
        p = spl(m, 40) * keta
        L = np.concatenate([[0], np.cumsum(np.hypot(*np.diff(p[:, :2], axis=0).T))])
        L /= L[-1]
        g = np.random.default_rng(40 + k)
        x0, x1, y0, y1 = p[:, 0].min() - .2, p[:, 0].max() + .2, p[:, 1].min() - .2, p[:, 1].max() + .2
        q = (X > x0) & (X < x1) & (Y > y0) & (Y < y1)
        A = np.stack([X[q], Y[q]], -1)
        d2 = ((A[:, None, :] - p[None, :, :2]) ** 2).sum(-1)
        i = d2.argmin(1)
        t = L[i]
        tn = np.gradient(p[:, :2], axis=0)
        tn /= np.linalg.norm(tn, axis=1, keepdims=True)
        side = (A[:, 0] - p[i, 0]) * -tn[i, 1] + (A[:, 1] - p[i, 1]) * tn[i, 0]
        wd = p[i, 2]
        a = np.sqrt(d2.min(1))
        # 縁のにじみと毛羽
        n1 = np.interp(t * 60 + (side > 0) * 31, np.arange(140), g.random(140))
        n2 = np.interp(t * 170 + (side > 0) * 87, np.arange(400), g.random(400))
        w = wd * (.93 + .10 * n1 + .05 * n2)
        e = side / w
        m_ = np.clip((1 - a / w) * w * W * .5, 0, 1)
        # かすれ: 画の後ろ半分で、穂の筋が割れる
        ke = g.random(46)
        ke = np.clip(np.interp((e + 1) * 22.5, np.arange(46), ke) + .10 * (np.interp(t * 90, np.arange(100), g.random(100)) - .5), 0, 1)
        kas = np.clip((t - (.42 if k != 3 else .34)) * 1.5, 0, .62) * np.clip(1.25 - np.abs(t - .80) * 2.2, 0, 1) * kasure
        m_ = m_ * np.where(ke < kas, 0, 1)
        o0, o1 = k * .25 + .01, k * .25 + .24
        jn = o0 + (o1 - o0) * np.clip(t + .05 * np.abs(e) - .02, 0, 1)
        cur = K[q]
        up = m_ > cur
        Jq, Cq = J[q], C[q]
        J[q] = np.where(up, jn, Jq)
        C[q] = np.where(up, .30 + .30 * np.interp((e + 1) * 22.5, np.arange(46), g.random(46)) * (.3 + t) - .16 * np.exp(-((t - .02) / .10) ** 2) - .14 * np.exp(-((t - 1) / .08) ** 2), Cq)
        K[q] = np.maximum(cur, m_)
        # はね飛んだ墨
        for _ in range(26):
            c = p[g.integers(0, len(p))]
            an, r, w0 = g.uniform(0, 6.28), g.uniform(.10, .24), .004 + .016 * g.random() ** 3
            d = np.hypot(X - c[0] - r * math.cos(an), Y - c[1] - r * math.sin(an))
            m2 = np.clip((w0 - d) * W * .5, 0, 1)
            u = m2 > K
            J = np.where(u, o0 + (o1 - o0) * g.random(), J)
            C = np.where(u, .2, C)
            K = np.maximum(K, m2)
    f = lambda a: np.array(Image.fromarray((np.clip(a, 0, 1) * 255).astype('u1')).resize((N, N), Image.BOX), float) / 255
    k = f(K)
    return np.clip(f(C), 0, 1), np.clip(1 - f(J), .01, 1), np.where(k > .45, 1, np.where(k > .20, .5, 0))


def rakkan():
    """朱の落款。白抜きの「封」。欠けた縁"""
    n, s = 48, 5
    im = Image.new('L', (n * s, n * s), 0)
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([3 * s, 3 * s, (n - 3) * s, (n - 3) * s], 4 * s, fill=255)
    d.text((n * s * .5, n * s * .50), '封', font=ImageFont.truetype(FUDE, 35 * s), fill=0, anchor='mm', stroke_width=int(.4 * s), stroke_fill=0)
    d.rounded_rectangle([5.2 * s, 5.2 * s, (n - 5.2) * s, (n - 5.2) * s], 3 * s, outline=0, width=int(1.1 * s))
    a = np.array(im.resize((n, n), Image.BOX), float) / 255
    g = np.random.default_rng(8)
    z = np.array(Image.fromarray((g.random((12, 12)) * 255).astype('u1')).resize((n, n), Image.BICUBIC), float) / 255
    a = a * (z > .13) * (g.random((n, n)) > .012)
    sprite('kotodama_in', np.clip(.42 + .22 * z + .10 * g.random((n, n)), 0, 1), 0, np.clip(.2 + .8 * z, .02, 1), (a > .5) * 1.0)
    return .5 * np.ones_like(a), (a > .5) * 1.0


def main():
    r, b, a = moji(224)
    sprite('kotodama_si', r, 0, b, a)
    r2, b2, a2 = moji(48, 4, .0, .92)
    sprite('kotodama_ko', r2, 0, b2, a2)
    q = rakkan()
    if len(sys.argv) > 1:
        S = Image.new('RGB', (1000, 680), (214, 204, 178))
        for (R, A), x, y, z in (((r, a), 4, 4, 3), ((r2, a2), 690, 4, 5), (q, 690, 260, 6), ((b, a), 690, 560, .5)):
            i = Image.fromarray((np.dstack([R] * 3) * 255).astype('u1'))
            sz = (int(i.width * z), int(i.height * z))
            S.paste(i.resize(sz, 0), (x, y), Image.fromarray((A * 255).astype('u1')).resize(sz, 0))
        S.save(sys.argv[1])


if __name__ == '__main__':
    main()
