"""武具尽くし: 巻物の帯と、武具の名の墨の字。 python3 tools/fx/bugu_ji.py [--sheet 出力.png]"""
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

R = os.path.abspath(os.path.join(os.path.dirname(__file__), '../../src/main/resources/assets/ninkai'))
OUT = R + '/textures/fx_mesh/bugu'
JI = '刀槍斧鎌薙太'
rnd = np.random.default_rng(77)


def ji(ch, px, seed):
    """筆の字。縁のかすれと、墨だまり。返り値は濃さ 0..1"""
    f = ImageFont.truetype(R + '/font/fude.ttf', px * 4)
    m = Image.new('L', (px * 4 + 16,) * 2, 0)
    ImageDraw.Draw(m).text((px * 2 + 8, px * 2 + 8), ch, font=f, fill=255, anchor='mm')
    a = np.array(m.resize((px, px), Image.LANCZOS), float) / 255
    r = np.random.default_rng(seed)
    kasu = r.random((px, px))
    yoko = np.repeat(r.random((px, 1)), px, 1)
    return np.clip(a * 1.25 - .30 * (kasu > .80) - .16 * (yoko > .78), 0, 1)


def washi(w, h, seed):
    r = np.random.default_rng(seed)
    b = np.full((h, w, 3), (236., 226., 200.))
    b += r.normal(0, 4, (h, w, 1))
    for _ in range(w * h // 90):  # 繊維
        x, y, n = r.integers(0, w), r.integers(0, h), r.integers(2, 6)
        dx, dy = r.integers(-1, 2), r.integers(-1, 2)
        for i in range(n):
            b[(y + dy * i) % h, (x + dx * i) % w] += (10, 8, -6) if i % 2 else (-16, -18, -22)
    return b


def main():
    os.makedirs(OUT, exist_ok=True)
    W, H = 32, 192
    b = washi(W, H, 3)
    b[:, :2] = b[:, -2:] = (150, 40, 34)      # 朱の縁
    b[:, 2] = b[:, -3] = (214, 176, 92)       # 金の罫
    sumi = np.array([22., 18., 24.])
    for i, ch in enumerate(JI):
        a = ji(ch, 24, 20 + i)[..., None]
        y = i * 32 + 4
        b[y:y + 24, 4:28] = b[y:y + 24, 4:28] * (1 - a) + sumi * a
    Image.fromarray(np.clip(b, 0, 255).astype('u1')).convert('RGBA').save(OUT + '/obi.png', optimize=True)
    ims = []
    for i, ch in enumerate(JI):
        a = ji(ch, 32, 40 + i)
        q = np.zeros((32, 32, 4))
        q[..., :3] = sumi + 26 * rnd.random((32, 32, 1))
        q[..., 3] = np.where(a > .38, 255, 0)
        im = Image.fromarray(q.astype('u1'))
        im.save(OUT + f'/ji_{i}.png', optimize=True)
        ims.append(im)
    if '--sheet' in sys.argv:
        S = Image.new('RGBA', (6 * 200, 420), (120, 140, 160, 255))
        for i, im in enumerate(ims):
            t = im.resize((192, 192), 0)
            S.paste(t, (i * 200, 4), t)
        o = Image.open(OUT + '/obi.png').transpose(Image.ROTATE_90).resize((1152, 192), 0)
        S.paste(o, (4, 210))
        S.save(sys.argv[sys.argv.index('--sheet') + 1])


main()
