"""大絵巻の紙（横に継ぎ目なく続く）と、空に押す「皆伝」の大印。textures/souzou/ へ"""
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

from nk.model import ASSETS
from nk.paint import fbm, noise

OUT = f'{ASSETS}/textures/souzou'
FUDE = f'{ASSETS}/font/fude.ttf'


def ring(w, h, k):
    """横に継ぎ目の無い雑音の座標"""
    a = np.arange(w) / w * 2 * np.pi
    y = np.arange(h)
    A, Y = np.meshgrid(a, y)
    r = w / (2 * np.pi)
    return np.stack([np.cos(A) * r * k, Y * k, np.sin(A) * r * k], -1)


def washi(w=1024, h=256):
    rng = np.random.default_rng(7)
    p = ring(w, h, 1)
    base = np.array([240, 220, 172.])
    shade = (fbm(p, .012, 3, 3) - .5) * 34 + (noise(p, .35, 9) - .5) * 9
    im = base + shade[..., None] * np.array([1, 1.02, 1.12])
    # 楮の繊維: 長くしなった明暗の筋
    fib = Image.new('L', (w * 3, h), 128)
    d = ImageDraw.Draw(fib)
    for _ in range(620):
        x, y, a, c = rng.uniform(w, 2 * w), rng.uniform(0, h), rng.uniform(0, 6.28), int(rng.choice([70, 84, 170, 190, 205]))
        q = [(x, y)]
        for _ in range(int(rng.integers(5, 16))):
            a += rng.normal(0, .28)
            x, y = x + 4.5 * np.cos(a), y + 4.5 * np.sin(a)
            q.append((x, y))
        for ox in (-w, 0, w):
            d.line([(i + ox, j) for i, j in q], fill=c, width=1)
    f = np.asarray(fib.crop((w, 0, 2 * w, h)).filter(ImageFilter.GaussianBlur(.6)), float) - 128
    im += f[..., None] * .55
    gold = lambda t: np.array([146, 98, 30]) * (1 - t[..., None]) + np.array([246, 214, 128]) * t[..., None]
    g = gold(np.clip(.5 + (noise(p, .09, 5) - .5) * 1.8, 0, 1))
    # 雲形の金泥と砂子、切箔。字の通る中ほどは控えめに
    yy = np.abs(np.arange(h) / h - .5)[:, None] * 2
    mist = fbm(p * np.array([1, 1.9, 1]), .017, 21, 3) + (yy - .74) * .62
    m = np.clip((mist - .60) * 26, 0, 1) * .82
    im = im * (1 - m[..., None]) + g * m[..., None]
    sp = (noise(p, .75, 31) > .84 - .10 * yy) & (mist > .46)
    im[sp] = g[sp]
    for _ in range(150):
        x, y, s = int(rng.uniform(0, w)), int(rng.uniform(14, h - 18)), int(rng.integers(3, 7))
        if rng.uniform() < .55 and .22 < y / h < .78:
            continue
        xs = np.arange(x, x + s) % w
        im[np.ix_(np.arange(y, y + s), xs)] = g[np.ix_(np.arange(y, y + s), xs)] * 1.05
    # 天地: 藍の細い界線と、金襴の縁
    for y0, y1, c in ((0, 9, None), (h - 9, h, None), (11, 13, (38, 52, 92)), (h - 13, h - 11, (38, 52, 92))):
        im[y0:y1] = g[y0:y1] if c is None else np.array(c) + shade[y0:y1, :, None] * .5
    x = np.arange(w)
    for y0 in (0, h - 9):
        for y in range(9):
            on = np.abs((x + 0) % 16 - 8) + np.abs(y - 4) == 5
            im[y0 + y, on] = (112, 38, 26)
    os.makedirs(OUT, exist_ok=True)
    Image.fromarray(im.clip(0, 255).astype('uint8')).save(f'{OUT}/washi.png')
    return im


def kaiden(n=512):
    """朱の方印。明るさ .15〜.6=朱の濃淡、1=抜いた字。色は塗る側の階段が決める"""
    k = 2
    N = n * k
    plate = Image.new('L', (N, N))
    d = ImageDraw.Draw(plate)
    d.rounded_rectangle([N * .06, N * .06, N * .94, N * .94], N * .07, fill=255)
    cut = Image.new('L', (N, N))
    c = ImageDraw.Draw(cut)
    c.rounded_rectangle([N * .115, N * .115, N * .885, N * .885], N * .035, outline=255, width=int(N * .016))
    f = ImageFont.truetype(FUDE, int(N * .40))
    for i, ch in enumerate('皆伝'):
        c.text((N * .5, N * (.31 + .37 * i)), ch, 255, font=f, anchor='mm', stroke_width=int(N * .006), stroke_fill=255)
    # 四隅の小さな巴ならぬ、雲の返し
    for sx in (0, 1):
        for sy in (0, 1):
            x, y = N * (.17 if sx == 0 else .83), N * (.17 if sy == 0 else .83)
            c.arc([x - N * .035, y - N * .035, x + N * .035, y + N * .035], 0, 300, fill=255, width=int(N * .010))
    g = np.indices((n, n)).transpose(1, 2, 0).astype(float)
    q = np.dstack([g, np.zeros((n, n))])
    warp = noise(q, .045, 3) - .5
    P = np.asarray(plate.resize((n, n), Image.LANCZOS).filter(ImageFilter.GaussianBlur(2.2)), float) / 255
    C = np.asarray(cut.resize((n, n), Image.LANCZOS), float) / 255
    edge = np.clip((P - .5 + warp * .55 + (noise(q, .16, 8) - .5) * .28) * 7, 0, 1)
    blot = fbm(q, .02, 5, 3)
    lum = .30 + (blot - .5) * .55 + (noise(q, .5, 6) - .5) * .10
    lum = np.clip(lum, .12, .60)
    C = np.clip((C - .5) * 3 + .5 + warp * .25, 0, 1)
    lum = lum * (1 - C) + C
    # 朱の乗りのかすれ
    worn = np.clip((fbm(q, .055, 77, 3) - .30) * 14, 0, 1) * .75 + .25
    a = edge * (worn * (1 - C) + C)
    im = np.dstack([np.repeat(lum[..., None], 3, -1), a])
    Image.fromarray((im * 255).clip(0, 255).astype('uint8'), 'RGBA').save(f'{OUT}/kaiden.png')
    return lum, a


def daiji(ch, name, n=256):
    """宙に立つ一字。中は濃く、縁へにじむ。色は塗る側の階段が決める"""
    k = 3
    N = n * k
    im = Image.new('L', (N, N))
    f = ImageFont.truetype(FUDE, int(N * .86))
    ImageDraw.Draw(im).text((N * .5, N * .5), ch, 255, font=f, anchor='mm', stroke_width=int(N * .010), stroke_fill=255)
    P = np.asarray(im.resize((n, n), Image.LANCZOS), float) / 255
    B = np.asarray(im.resize((n, n), Image.LANCZOS).filter(ImageFilter.GaussianBlur(3.2)), float) / 255
    g = np.indices((n, n)).transpose(1, 2, 0).astype(float)
    q = np.dstack([g, np.zeros((n, n))])
    warp = (noise(q, .09, 4) - .5) * .45 + (noise(q, .3, 9) - .5) * .2
    a = np.clip((B - .34 + warp * .5) * 7, 0, 1)
    # かすれ: 筆の走る斜めの筋
    dry = np.clip((noise(np.dstack([(g[..., 0] + g[..., 1]) * .035, (g[..., 0] - g[..., 1]) * .35, g[..., 0] * 0]), 1.0, 6) - .24) * 9, 0, 1)
    lum = np.clip(.30 + .62 * P * (.72 + .28 * dry) + warp * .15, 0, 1)
    out = np.dstack([np.repeat(lum[..., None], 3, -1), a * (.45 + .55 * dry)])
    Image.fromarray((out * 255).clip(0, 255).astype('uint8'), 'RGBA').save(f'{OUT}/{name}.png')


def main():
    daiji('昇', 'ji_noboru')
    daiji('降', 'ji_kudaru')
    w = washi()
    l, a = kaiden()
    print('[souzou] 紙と印 ok')
    return w, l, a
