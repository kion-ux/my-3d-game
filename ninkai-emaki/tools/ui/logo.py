#!/usr/bin/env python3
"""題字ロゴを作る。usage: logo.py → src/main/resources/ninkai_logo.png（MOD一覧に出る。透過・横長）"""
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../..'))
FONT = os.path.join(ROOT, 'src/main/resources/assets/ninkai/font/')
W, H, Z = 960, 300, 2
WASHI, SUMI, SHU, KIN = (246, 238, 219), (20, 17, 24), (190, 46, 38), (214, 170, 92)


def stroke(w, h, seed):
    """朱の一刷け。入りは太く、右へかすれる"""
    r = np.random.default_rng(seed)
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    u, v = x / w, y / h
    hair = np.convolve(r.random(h + 16), np.hanning(9) / np.hanning(9).sum(), 'same')[8:8 + h]
    fine = np.convolve(r.random(h + 16), np.ones(2) / 2, 'same')[8:8 + h]
    top = .16 + .05 * np.sin(u * 7 + 1) + .02 * np.sin(u * 31)
    bot = .86 + .04 * np.sin(u * 5 + 3) + .02 * np.sin(u * 27 + 2)
    body = np.clip((v - top) * h / 5, 0, 1) * np.clip((bot - v) * h / 5, 0, 1)
    head = np.clip((u - .015 - .03 * hair[y.astype(int)]) * w / 8, 0, 1)
    dry = np.clip((u - .52 - .50 * hair[y.astype(int)]) * 9, 0, 1) * (.35 + .65 * (fine[y.astype(int)] > .45))
    tail = np.clip((.985 - .10 * fine[y.astype(int)] - u) * w / 10, 0, 1)
    a = body * head * (1 - dry) * tail
    shade = 1 - .22 * hair[y.astype(int)] - .12 * v
    im = np.zeros((h, w, 4), np.uint8)
    for i in range(3):
        im[..., i] = np.clip(SHU[i] * shade, 0, 255)
    im[..., 3] = (a * 255).astype(np.uint8)
    return Image.fromarray(im, 'RGBA').filter(ImageFilter.GaussianBlur(.8))


def main():
    w, h = W * Z, H * Z
    im = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    im.alpha_composite(stroke(int(w * .97), int(h * .66), 7), (int(w * .015), int(h * .20)))
    big = ImageFont.truetype(FONT + 'fude.ttf', 190 * Z)
    small = ImageFont.truetype(FONT + 'fude_latin.ttf', 34 * Z)
    d = ImageDraw.Draw(im)
    x, glyphs = 64 * Z, []
    for i, c in enumerate('忍界絵巻'):
        glyphs.append((c, x, h * (.43 + (.012 if i % 2 else -.012))))
        x += int(d.textlength(c, big) * .985)
    halo = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    hd = ImageDraw.Draw(halo)
    for c, gx, gy in glyphs:
        hd.text((gx, gy), c, font=big, fill=SUMI + (255,), anchor='lm', stroke_width=7 * Z, stroke_fill=SUMI + (255,))
    im.alpha_composite(halo.filter(ImageFilter.GaussianBlur(7)), (0, 5 * Z))
    im.alpha_composite(halo)
    d = ImageDraw.Draw(im)
    for c, gx, gy in glyphs:
        d.text((gx, gy), c, font=big, fill=WASHI, anchor='lm')
    # 英字
    s, sx = 'NINKAI EMAKI', 78 * Z
    for c in s:
        d.text((sx, h * .855), c, font=small, fill=WASHI, anchor='lm', stroke_width=3 * Z, stroke_fill=SUMI)
        sx += d.textlength(c, small) + 9 * Z
    d.line([(sx + 14 * Z, h * .855), (w - 92 * Z, h * .855)], fill=KIN + (255,), width=2 * Z)
    # 落款
    q = 58 * Z
    seal = Image.new('RGBA', (q, q), (0, 0, 0, 0))
    sd = ImageDraw.Draw(seal)
    sd.rounded_rectangle([0, 0, q - 1, q - 1], 8 * Z, fill=(168, 34, 30, 255))
    sd.rounded_rectangle([4 * Z, 4 * Z, q - 1 - 4 * Z, q - 1 - 4 * Z], 5 * Z, outline=WASHI, width=2 * Z)
    sd.text((q / 2, q / 2), '忍', font=ImageFont.truetype(FONT + 'midashi.ttf', 38 * Z), fill=WASHI, anchor='mm')
    im.alpha_composite(seal.rotate(-4, Image.BICUBIC, expand=True), (w - 88 * Z, int(h * .70)))
    im = im.resize((W, H), Image.LANCZOS)
    out = os.path.join(ROOT, 'src/main/resources/ninkai_logo.png')
    im.save(out, optimize=True)
    print(out, os.path.getsize(out))
    return im


if __name__ == '__main__':
    main()
