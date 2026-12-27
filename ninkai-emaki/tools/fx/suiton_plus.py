#!/usr/bin/env python3
"""水遁の追加の術の絵。R=熱 G=加算 B=侵食順(大きいほど最後まで残る) A=濃さ

    python3 tools/fx/suiton_plus.py [名前…]

tile/umi_ami    海割り: 水を通った日の光の網（継ぎ目なし）
tile/umi_kabe   海割り: 立った海の面。上から下へ落ちる水の襞と、途中で切れる白い筋（v=高さ）
umi_uo          海割り: 群れの魚。横向き、頭は左(u=0)
umi_hizashi     海割り: 水を貫く日の筋の束
tile/kurage_kasa  海月の衣: 傘の一片。真ん中の太い管から縁へ枝分かれする細い管と、散る斑（v=0 縁 → 1 頂）
tile/kurage_fude  海月の衣: 口腕。芯の筋から両側へ、縮れたひだが広がる（u=長さ v=幅）
"""
import json
import os
import sys

import numpy as np
from PIL import Image

from tiles import X, Y, fbm, norm, smooth, worley

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx')


def write(name, r, g, b, a, meta):
    img = np.clip(np.stack([r, g, b, a], -1), 0, 1)
    Image.fromarray((img * 255).round().astype(np.uint8), 'RGBA').save(os.path.join(OUT, name + '.png'))
    json.dump(meta, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))


def tile(name, r, g, b, a=None, n=256):
    s = 256 // n
    box = lambda v: v.reshape(n, s, n, s).mean((1, 3)) if s > 1 else v
    write('tile/' + name, box(r), box(g), box(b), box(np.ones_like(r) if a is None else a), {'tile': True, 'mode': 'ramp', 'filter': 'linear'})


def sprite(name, r, g, b, a, cols=1, rows=1, filt='nearest', fps=1):
    write(name, r, g, b, a, {'cols': cols, 'rows': rows, 'frames': cols * rows, 'fps': fps, 'loop': True, 'mode': 'ramp', 'filter': filt})


def shrink(v, s):
    h, w = v.shape
    return v.reshape(h // s, s, w // s, s).mean((1, 3))


def rank(v):
    """値の分布をならして侵食の順番にする"""
    return np.argsort(np.argsort(v.ravel())).reshape(v.shape) / v.size


# ---------------------------------------------------------------- 海割り
def umi_ami():
    """二枚の細胞の縁が重なる光の網。結び目が明るい"""
    r = np.random.default_rng(7)
    wx, wy = X + .035 * fbm(r, 3, 3, 3), Y + .035 * fbm(r, 3, 3, 3)
    v = 0
    for n, k in ((5, 1.0), (8, .55)):
        f1, f2 = worley(np.random.default_rng(n), n, .95, wx % 1, wy % 1)[:2]
        e = f2 - f1
        v = v + k * (np.exp(-(e / .050) ** 1.2) + .38 * np.exp(-(e / .20) ** 1.4))
    v = norm(v) ** 1.05
    tile('umi_ami', v, v * .8, np.clip(.05 + .95 * rank(v), 0, 1), np.clip(v * 1.5, 0, 1))


def umi_kabe():
    """縦に落ちる襞。太い山と細い谷が寄っては離れ、山の背にだけ白い筋が途切れ途切れに乗る"""
    r = np.random.default_rng(1802)
    warp = fbm(r, 3, 2, 3) * .075 + fbm(r, 7, 3, 2) * .016
    p = (X + warp) * 6
    f = p - np.floor(p)
    k = np.floor(p).astype(int) % 6
    lift = np.array([0, .09, -.05, .05, -.07, .03])[k]
    fold = .5 - .5 * np.cos(2 * np.pi * f)
    body = .26 + .30 * fold ** 1.4 + lift
    fine = norm(fbm(r, 22, 3, 3))
    body += (fine - .5) * .12
    run = norm(fbm(r, 5, 7, 3))
    line = np.exp(-((f - .56 - .10 * fbm(r, 4, 4, 2)) / (.030 + .055 * run)) ** 2) * smooth(run, .42, .70)
    thin = np.exp(-((f - .30) / .020) ** 2) * smooth(norm(fbm(r, 6, 9, 3)), .60, .80)
    white = np.clip(line + .7 * thin, 0, 1)
    v = body * (1 - white) + white * .96 - .10 * np.exp(-((f - .02) / .05) ** 2)
    tile('umi_kabe', v, white * .8, np.clip(.04 + .52 * rank(body + .3 * fine) + .5 * white, 0, 1))


def umi_uo(n=48, s=6):
    """鰯の群れの一匹。細い体、割れた尾、銀の腹"""
    y, x = (np.mgrid[0:n // 2 * s, 0:n * s] + .5) / (n * s)
    x, y = x * 2 - 1, (y - .25) * 2                                      # x -1..1  y -.5..5
    t = np.clip((x + .92) / 1.42, 0, 1)
    h = .27 * np.sin(np.pi * t ** .62) ** .9 * (t > 0) * (t < 1) + .035 * (x > .3) * (x < .56)
    body = (np.abs(y + .02) < h) & (x > -.92) & (x < .56)
    u = (x - .44) / .50
    tail = (u > 0) & (u < 1) & (np.abs(y) < .05 + .36 * u) & (np.abs(y) > .30 * (u - .42))
    fin = (np.abs(x + .02 - .5 * (-y - .2)) < .13) & (y < -.18) & (y > -.40)
    fin |= (np.abs(x - .05 - .6 * (y - .18)) < .08) & (y > .16) & (y < .34)
    a = (body | tail | fin).astype(float)
    heat = np.where(body, np.interp(y / np.maximum(h, .02), (-1, -.35, -.2, .3, 1), (.16, .24, .55, .80, .66)), .34)
    heat = np.where(body & (np.abs(y + .015 + .02 * np.sin(x * 9)) < .018), .95, heat)
    eye = np.hypot(x + .70, y + .05)
    heat = np.where(eye < .075, .97, heat); heat = np.where(eye < .042, .03, heat)
    heat = np.where(body & (np.abs(x + .50 + .5 * y * y) < .018), .2, heat)
    al = shrink(a, s)
    sprite('umi_uo', shrink(heat * a, s) / np.maximum(al, 1e-3), np.zeros_like(al), np.full_like(al, .9), (al > .45).astype(float))


def umi_hizashi(n=128, s=2):
    """上から差す日の筋。根元(上)で束になり、下へほどけて薄れる"""
    y, x = (np.mgrid[0:n * s, 0:n * s] + .5) / (n * s)
    r = np.random.default_rng(3)
    v = np.zeros_like(x)
    for i in range(13):
        c, w, k, l = r.uniform(.12, .88), r.uniform(.010, .045), r.uniform(.35, 1), r.uniform(.65, 1.05)
        c2 = .5 + (c - .5) * (1 + .35 * y)
        v += k * np.exp(-((x - c2) / (w * (1 + .9 * y))) ** 2) * smooth(l - y, 0, .55)
    v *= smooth(y, 0, .10) * smooth(np.minimum(x, 1 - x), 0, .16)
    v = np.clip(v / 1.3, 0, 1)
    v = shrink(v, s)
    sprite('umi_hizashi', .45 + .55 * v, v, np.clip(.1 + .9 * v, 0, 1), v, filt='linear')


# ---------------------------------------------------------------- 海月の衣
def kurage_kasa():
    """傘の一片。横は一周でつながる。Y=0 が縁"""
    r = np.random.default_rng(41)
    v = Y
    line = np.zeros_like(X)

    def canal(x0, y0, x1, y1, w0, w1, bow):
        t = np.clip((v - y0) / (y1 - y0), 0, 1)
        c = x0 + (x1 - x0) * t ** 1.3 + bow * np.sin(np.pi * t)
        d = np.abs((X - c + .5) % 1 - .5)
        w = w0 + (w1 - w0) * t
        return np.exp(-(d / w) ** 2.2) * smooth(v, y0 - .02, y0 + .02) * smooth(y1 - v, -.01, .03)
    line = np.maximum(line, canal(.5, .0, .5, 1.0, .010, .034, .008))
    line = np.maximum(line, .8 * canal(.0, .0, .0, 1.0, .008, .024, -.008))
    for x, y0, y1, to in ((.32, .0, .62, .5), (.68, .0, .56, .5), (.18, .0, .50, .0), (.82, .0, .54, 1.0), (.41, .0, .34, .5), (.60, .0, .30, .5), (.25, .0, .30, .32), (.76, .0, .26, .68), (.09, .0, .30, .0), (.92, .0, .27, 1.0)):
        line = np.maximum(line, .72 * canal(x, y0, to, y1, .007, .014, r.uniform(-.02, .02)))
    f1 = worley(np.random.default_rng(5), 11, .9, X, Y)[0]
    spot = np.exp(-(f1 / .020) ** 2) * smooth(v, .10, .30) * (norm(fbm(r, 5, 5, 2)) > .45)
    soft = norm(fbm(r, 3, 3, 4))
    body = .34 + .16 * soft + .26 * np.exp(-((v - .02) / .10) ** 2) + .10 * np.cos(2 * np.pi * X) ** 2 * (1 - v)
    val = np.clip(body + .46 * line + .30 * spot, 0, 1)
    al = np.clip(.42 + .16 * soft + .55 * line + .40 * spot + .55 * np.exp(-((v - .02) / .07) ** 2), 0, 1)
    tile('kurage_kasa', val, np.clip(line * .8 + spot, 0, 1), np.clip(.08 + .55 * rank(soft + .4 * line) + .34 * line, 0, 1), al)


def kurage_fude():
    """縮れたひだの帯。端は波打ち、所々に穴があく"""
    r = np.random.default_rng(23)
    c = np.abs(Y - .5) * 2                                                 # 0 芯 → 1 端
    wob = fbm(r, 6, 2, 3)
    edge = .70 + .16 * np.sin(2 * np.pi * (5 * X + .18 * np.sign(Y - .5))) + .10 * np.sin(2 * np.pi * (13 * X + .3)) + .10 * wob
    frill = .5 + .5 * np.sin(2 * np.pi * (9 * X + .85 * c * c + .25 * wob) + np.sign(Y - .5) * 1.1)
    f1, f2 = worley(np.random.default_rng(9), 9, .95, X, Y)[:2]
    lace = np.exp(-((f2 - f1) / .045) ** 1.4)
    rib = np.exp(-(c / .13) ** 2)
    al = np.clip(smooth(edge - c, -.02, .06) * (.45 + .40 * frill + .35 * lace) + rib, 0, 1)
    rim = np.exp(-((edge - c - .03) / .035) ** 2)
    val = np.clip(.26 + .34 * frill * (1 - rib) + .40 * rib + .30 * lace * c + .40 * rim, 0, 1)
    tile('kurage_fude', val, np.clip(rim * .7 + .4 * rib, 0, 1), np.clip(.05 + .6 * rank(frill + lace) * (1 - .6 * c) + .35 * rib, 0, 1), al, 128)


FNS = dict(kurage_kasa=kurage_kasa, kurage_fude=kurage_fude, umi_ami=umi_ami, umi_kabe=umi_kabe, umi_uo=umi_uo, umi_hizashi=umi_hizashi)
if __name__ == '__main__':
    for k in sys.argv[1:] or FNS:
        FNS[k]()
        print(k)
