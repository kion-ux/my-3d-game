"""火遁の追加の術だけが使う絵。R=熱 G=加算 B=侵食順 A=濃さ

    python3 tools/fx/katon_plus.py [一覧.png]

hanabi_o     … 花火の尾。粒の火が先(右)ほど密で明るい。6コマで瞬く
hanabi_sen   … 先割れ。星の終わりに乾いた火花が四方へ弾ける。8コマ
susuki_kage  … 丘の芒の影。3株
rousoku      … 地に立つ和蝋燭。上が開き、蝋が垂れる。背の違う4本
rousoku_hi   … 蝋燭の炎。芯の暗い所と、揺れる先。8コマで回る
hinawa_nawa  … 火縄一本。左=握り、右=火のついた先。二本撚りに節が三つ。撚り目の奥が燠火。4コマで息をする
"""
import json
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx')


def save(name, frames, cols, fps=20, loop=False, filt='nearest'):
    h, w = frames[0].shape[:2]
    rows = -(-len(frames) // cols)
    im = np.zeros((h * rows, w * cols, 4))
    for i, f in enumerate(frames):
        im[i // cols * h:(i // cols + 1) * h, i % cols * w:(i % cols + 1) * w] = f
    Image.fromarray((np.clip(im, 0, 1) * 255).astype(np.uint8), 'RGBA').save(os.path.join(OUT, name + '.png'))
    json.dump({'cols': cols, 'rows': rows, 'frames': len(frames), 'fps': fps, 'loop': loop, 'mode': 'ramp', 'filter': filt}, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))
    return frames


def hanabi_o():
    """芯の細い線に、散って瞬く粒を添える。粒は先ほど密、尾は疎らに千切れる"""
    W, H, F = 160, 20, 6
    y, x = np.mgrid[0:H, 0:W] + .5
    out = []
    for f in range(F):
        r = np.random.default_rng(900 + f)
        u, v = x / W, (y / H) * 2 - 1
        # 芯: ところどころ途切れる
        gap = np.interp(np.arange(W), np.linspace(0, W, 40), r.random(40))
        core = np.exp(-(v / (.10 + .20 * u)) ** 2) * np.clip(u * 1.9 - .55 + (gap - .45) * 1.5, 0, 1)
        heat, al = core * (.30 + .70 * u ** 1.4), np.clip(core * 1.5, 0, 1)
        for _ in range(170):
            cx = W * (1 - r.random() ** 1.5 * .97)
            q = cx / W
            cy = H / 2 + r.normal(0, .10 + .24 * (1 - q)) * H / 2 * 1.4
            s = r.uniform(.45, 1.1) * (.7 + .5 * q)
            b = r.uniform(.35, 1) * (.45 + .55 * q)
            g = np.exp(-((x - cx) ** 2 / (1.7 * s) ** 2 + (y - cy) ** 2 / s ** 2))
            heat = np.maximum(heat, g * b)
            al = np.maximum(al, np.clip(g * 1.5 * (.4 + .6 * b), 0, 1))
        order = np.clip(.05 + .80 * u + (r.random((H, W)) - .5) * .30, .02, 1)
        out.append(np.stack([np.clip(heat, 0, 1), np.ones_like(u), order, np.where(al > .06, al, 0)], -1))
    return save('hanabi_o', out, 1, 16, True, 'linear')


def hanabi_sen():
    N, S, F = 64, 4, 8
    r = np.random.default_rng(77)
    rays = []
    for i in range(15):
        an, L, t0 = r.uniform(0, 2 * np.pi), r.uniform(.35, .95), r.uniform(0, .45)
        rays.append((i * 2 * np.pi / 15 + r.uniform(-.22, .22), L, t0 * .7, r.uniform(-.5, .5)))
    out = []
    for f in range(F):
        t = (f + .5) / F
        im = Image.new('L', (N * S, N * S), 0)
        ht = Image.new('L', (N * S, N * S), 0)
        d, dh = ImageDraw.Draw(im), ImageDraw.Draw(ht)
        c = N * S / 2
        for an, L, t0, bend in rays:
            q = (t - t0) / .55
            if q < 0 or q > 1:
                continue
            a0, a1 = L * max(0, q * 1.5 - .5), L * min(1, q * 1.6)
            pts = [(c + np.cos(an + bend * s * .4) * c * s, c + np.sin(an + bend * s * .4) * c * s) for s in np.linspace(a0, a1, 5)]
            w = max(1, int(S * 2.0 * (1 - q * .7)))
            d.line(pts, fill=255, width=w)
            dh.line(pts, fill=int(255 * (1 - .45 * q)), width=w)
            e = pts[-1]
            k = S * 1.9 * (1 - q)
            d.ellipse((e[0] - k, e[1] - k, e[0] + k, e[1] + k), fill=255)
            dh.ellipse((e[0] - k, e[1] - k, e[0] + k, e[1] + k), fill=255)
        if t < .35:
            k = c * .20 * (1 - t / .4)
            for q in (d, dh):
                q.ellipse((c - k, c - k, c + k, c + k), fill=255)
        box = lambda v: (np.asarray(v, float) / 255).reshape(N, S, N, S).mean((1, 3))
        m, h = box(im), box(ht)
        out.append(np.stack([np.clip(h * 1.2, 0, 1), np.ones_like(m), np.full_like(m, .8), np.where(m > .16, np.clip(m * 1.6, 0, 1), 0)], -1))
    return save('hanabi_sen', out, 4, 20)


def susuki():
    """穂のうなだれた芒。根元から細い葉が弧を描く"""
    N, S = 128, 4
    out = []
    for k in range(3):
        r = np.random.default_rng(40 + k)
        im = Image.new('L', (N * S, N * S), 0)
        d = ImageDraw.Draw(im)
        G = N * S
        for i in range(26):                                      # 葉
            x0, h, lean = G * (.5 + r.normal(0, .13)), G * r.uniform(.30, .72), r.normal(0, .55)
            p = [(x0 + lean * h * s ** 2.1, G - h * (s - .32 * abs(lean) * s ** 3)) for s in np.linspace(0, 1, 16)]
            for a, b, s in zip(p, p[1:], np.linspace(1, 0, 15)):
                d.line((a, b), fill=255, width=max(1, int(S * 1.9 * s + 1)))
        for i in range(6 + k):                                   # 茎と穂
            x0, h, lean = G * (.5 + r.normal(0, .12)), G * r.uniform(.66, .93), r.uniform(-.22, .30)
            p = [(x0 + lean * h * s ** 1.8, G - h * s) for s in np.linspace(0, 1, 18)]
            for a, b in zip(p, p[1:]):
                d.line((a, b), fill=255, width=S)
            tx, ty = p[-1]
            side = 1 if lean > -.02 else -1
            for j in range(9):                                   # 穂の房は片側へなびく
                L, q = G * r.uniform(.11, .19), j / 9
                bx, by = p[-1 - int(q * 4)]
                c = [(bx + side * L * s * (.65 + .3 * q), by - L * .22 * s * (1 - q) + L * .75 * s * s * (.5 + q)) for s in np.linspace(0, 1, 9)]
                for a, b, s in zip(c, c[1:], np.linspace(1, .3, 8)):
                    d.line((a, b), fill=255, width=max(1, int(S * 1.5 * s)))
        m = (np.asarray(im, float) / 255).reshape(N, S, N, S).mean((1, 3))
        y = (np.mgrid[0:N, 0:N][0] + .5) / N
        out.append(np.stack([.12 + .5 * (1 - y) ** 2, np.zeros_like(m), np.ones_like(m), np.where(m > .28, 1.0, 0)], -1))
    return save('susuki_kage', out, 3, 1, False, 'nearest')


def rousoku():
    """和蝋燭: 口が朝顔のように開き、左から照らされ、火の近くだけ蝋が透ける"""
    W, H, S = 14, 40, 6
    out = []
    y, x = np.mgrid[0:H * S, 0:W * S] / S
    for k, (h, w, seed) in enumerate(((34, 3.0, 1), (25, 3.5, 2), (18, 3.2, 3), (30, 2.6, 4))):
        r = np.random.default_rng(60 + seed)
        v = (H - y) / h                                          # 0=根元 1=口
        half = w * (.80 + .10 * np.clip(1 - v * 5, 0, 1) + .42 * np.clip((v - .72) / .28, 0, 1) ** 1.6)
        n = (x - W / 2) / half
        m = (np.abs(n) < 1) & (v <= 1) & (v >= 0)
        z = np.sqrt(np.clip(1 - n * n, 0, 1))
        t = .34 + .34 * z - .26 * n + .30 * np.clip((v - .55) / .45, 0, 1) ** 1.5 - .16 * np.clip(1 - v * 2.2, 0, 1)
        t[(v > .955) & m] += .16
        for _ in range(4):                                       # 垂れた蝋
            cx, L, ww = r.uniform(-.75, .75), r.uniform(.14, .5), r.uniform(.8, 1.3)
            q = np.hypot((x - W / 2 - cx * w) / ww, np.maximum(0, (1 - L) - v) * h / ww)
            d = (q < 1) & (v < 1) & (v > 1 - L - .06)
            m |= d
            t = np.where(d, .80 - .22 * ((x - W / 2 - cx * w) / ww), t)
        wick = (np.abs(x - W / 2) < .8) & (y > H - h - 3) & (y <= H - h)
        t, m = np.where(wick, .04, t), m | wick
        cov = m.reshape(H, S, W, S).mean((1, 3))
        tt = (t * m).reshape(H, S, W, S).sum((1, 3)) / np.maximum(m.reshape(H, S, W, S).sum((1, 3)), 1)
        yy = (np.mgrid[0:H, 0:W][0] + .5) / H
        out.append(np.stack([np.clip(tt, .02, 1), np.zeros_like(cov), np.clip(yy, .05, 1), np.where(cov > .45, 1.0, 0)], -1))
    return save('rousoku', out, 4, 1, False, 'nearest')


def rousoku_hi():
    W, H, F = 24, 40, 8
    y, x = np.mgrid[0:H, 0:W] + .5
    out = []
    for f in range(F):
        a = 2 * np.pi * f / F
        v = (H - 2 - y) / (H - 5) / (.90 + .08 * np.sin(a))      # 0=芯 1=先
        q = np.clip(v, 0, 1)
        cx = W / 2 + 1.7 * np.sin(a + 2.2) * q ** 2 + 1.0 * np.sin(2 * a + 5 * q) * q ** 2
        half = 6.3 * np.sin(np.pi * np.clip(q, 0, 1) ** .62) ** 1.0 * (1 - .22 * q) + .2
        n = np.abs(x - cx) / np.maximum(half, .3)
        m = (n < 1) & (v > 0) & (v < 1)
        body = np.clip(1 - n, 0, 1)
        heat = np.where(m, .52 + .46 * body ** .7 * (1 - .55 * q ** 2), 0)
        heat -= np.where(m, .42 * np.exp(-((x - W / 2) / 2.0) ** 2 - ((v - .10) / .10) ** 2), 0)      # 芯のまわりの暗い所
        heat = np.where(m & (v < .16) & (n > .5), .40, heat)
        al = np.where(m, np.clip(.62 + body * 1.4, 0, 1), 0)
        out.append(np.stack([np.clip(heat, 0, 1), np.full_like(heat, .75), np.clip(.15 + .8 * (1 - q), .02, 1), al], -1))
    return save('rousoku_hi', out, 8, 16, True, 'linear')


def hinawa_nawa():
    W, H, F = 128, 20, 4
    y, x = np.mgrid[0:H, 0:W] + .5
    u, v = x / W, (y / H) * 2 - 1
    r = np.random.default_rng(41)
    grain = r.random((H, W)) * .10
    R = np.full((H, W), .40)
    for k, w in ((.30, 1.0), (.60, 1.0), (.88, 1.15)):      # 節
        R = np.maximum(R, .86 * w * np.sqrt(np.clip(1 - ((u - k) / .034) ** 2, 0, 1)))
    knot = R > .46
    out = []
    for f in range(F):
        q = np.clip(v / R, -1, 1)
        round_ = np.sqrt(np.clip(1 - q ** 2, 0, 1))
        tw = (u * 26 + q * .42 * np.where(knot, -1, 1)) % 1        # 撚り目
        seam = np.exp(-(np.minimum(tw, 1 - tw) / .13) ** 2)
        body = .16 + .26 * round_ + grain - .18 * (v > 0) * np.abs(q) - .22 * seam
        breathe = .5 + .5 * np.sin(2 * np.pi * (f / F + u * 3))
        hot = np.clip((u - .10) / .85, 0, 1) ** 1.6
        ember = seam * hot * (.62 + .35 * breathe)
        tip = np.clip((u - .90) / .07, 0, 1)
        heat = np.maximum(np.maximum(body * (1 - .5 * hot), ember), tip * (.75 + .25 * round_))
        a = np.clip((R - np.abs(v)) * H * .5 + .5, 0, 1) * (u < .985)
        out.append(np.stack([np.clip(heat, 0, 1), np.clip(np.maximum(ember * 1.2, tip), 0, 1), np.clip(1 - u * .8 + grain, .05, 1), a], -1))
    return save('hinawa_nawa', out, 1, 6, True)


ALL = [hanabi_o, hanabi_sen, susuki, rousoku, rousoku_hi, hinawa_nawa]

if __name__ == '__main__':
    r = [f() for f in ALL]
    if len(sys.argv) > 1:
        W = 1200
        rows = []
        for fr in r:
            a = np.concatenate([f[..., :1] * f[..., 3:] if f[..., 1].max() > 0 else f[..., 3:] for f in fr[:8]], 1 if fr[0].shape[1] < 150 else 0)[..., 0]
            k = max(1, W // a.shape[1])
            a = a.repeat(k, 0).repeat(k, 1)[:, :W]
            rows.append(np.pad(a, ((0, 8), (0, W - a.shape[1]))))
        Image.fromarray((np.concatenate(rows) * 255).clip(0, 255).astype(np.uint8)).save(sys.argv[1])
