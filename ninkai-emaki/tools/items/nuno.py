"""布の物理（client/cloth）で揺れる帯の画像: 墨の首巻の垂れ二本。
python3 tools/items/nuno.py [一覧.png]

1px あたり3画素。左から 長い垂れの表・裏、短い垂れの表・裏。透明にした所がそのまま破れになる。"""
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from gaitou import noise, rgb, smooth  # noqa: E402

OUT = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'src/main/resources/assets/ninkai/textures/nk/wear')
INK = [rgb(h) for h in ('08070d', '121019', '1d1925', '2b2635', '3f394b', '5d5668', '878091')]
RED = [rgb(h) for h in ('4a0f16', '7a1a18', 'ab2a1d', 'cf4527', 'ee7a4c')]


def ramp(cols, t):
    i = np.clip(np.round(t * (len(cols) - 1)), 0, len(cols) - 1).astype(int)
    return np.array(cols)[i]


def tail(w, h, seed, back):
    """一本ぶん。幅 w・丈 h 画素"""
    Y, X = np.mgrid[0:h, 0:w]
    u, v = (X + .5) / w, (Y + .5) / h
    g = np.random.default_rng(seed)
    # 縦に長い折り目と、斜めの綾織り
    fold = noise(w, h, 5.5, 34, seed) * .5 + noise(w, h, 3.2, 60, seed + 1) * .35
    weave = np.where((X + Y * 2) % 4 == 0, .055, 0) - np.where((X * 2 - Y) % 5 == 0, .045, 0)
    worn = smooth(.45, 1, v) * .10
    t = .33 + fold * .46 + weave + worn - .12 * np.abs(u - .5) + (.02 if back else .06) * np.cos(u * np.pi * 2)
    im = ramp(INK, np.clip(t, 0, 1))
    # 端の近くに、筆で引いた三本筋。太さも掠れもそろえない
    if not back:
        wob = noise(w, h, 4.0, 200, seed + 5) * .9 + (X - w / 2) * (.10 if seed % 2 else -.10)
        dry = noise(w, h, 2.4, 1.0, seed + 9)
        for y0, half, gap in ((h * .70, 2.6, .30), (h * .76, 1.1, .1), (h * .80, .7, -.05)):
            d = np.abs(Y - y0 - wob)
            on = (d < half) & (dry > -1.05 + gap * smooth(.3, 1, u) * 2 + .5 * d / half)
            im[on] = ramp(RED, np.clip(.46 + fold * .7 - .10 * d / half, 0, 1))[on]
    # 縁の縫い返しと、一目おきの糸
    edge = np.minimum(X, w - 1 - X)
    im[edge == 0] = ramp(RED, np.clip(.50 + fold * .5, 0, 1))[edge == 0]
    im[edge == 1] = im[edge == 1] * .62
    st = (edge == 2) & (Y % 5 < 3)
    im[st] = ramp(INK, np.clip(.80 + fold * .3, 0, 1))[st]
    # 端: 斜めに裂け、糸がほつれる
    cut = h - 3 - (u if seed % 2 else 1 - u) * 11 - 3.5 * np.abs(noise(w, 1, 2.0, 1, seed + 7)[0])[None, :]
    slit = int(w * (.36 if seed % 2 else .62))
    cut[:, slit] -= 12
    cut[:, slit + 1] -= 6
    solid = Y < cut
    for k in range(5):  # 残った糸
        x = int(g.integers(1, w - 1))
        solid[int(cut[0, x]) - 1:min(h, int(cut[0, x]) + int(g.integers(3, 7))), x] = True
    near = np.zeros_like(solid)
    for d in (1, 2):
        near |= solid & ~np.roll(np.vstack([solid, np.zeros((d, w), bool)]), -d, 0)[:h]
    im[near] = ramp(RED, np.clip(.36 + fold * .7, 0, .85))[near]
    # 横にほつれて欠けた所
    for k in range(4):
        y, s = int(g.uniform(.45, .92) * h), int(g.integers(0, 2))
        for q in range(int(g.integers(1, 3))):
            solid[y:y + 2 - q, (w - 1 - q) if s else q] = False
    out = np.zeros((h, w, 4), np.uint8)
    out[..., :3] = np.clip(im, 0, 255)
    out[..., 3] = solid * 255
    return out


def kubimaki():
    A, B = (16, 120), (14, 84)
    im = np.zeros((128, 64, 4), np.uint8)
    x = 0
    for (w, h), seed in ((A, 3), (B, 8)):
        front, back = tail(w, h, seed, False), tail(w, h, seed, True)
        back[..., 3] = front[..., 3]
        for t in (front, back):
            im[:h, x:x + w] = t
            x += w
    return Image.fromarray(im)


if __name__ == '__main__':
    k = kubimaki()
    k.save(os.path.join(OUT, 'kubimaki_nuno.png'))
    if len(sys.argv) > 1:
        b = Image.new('RGBA', k.size, (120, 130, 140, 255))
        b.alpha_composite(k)
        b.resize((k.width * 9, k.height * 9), 0).save(sys.argv[1])
