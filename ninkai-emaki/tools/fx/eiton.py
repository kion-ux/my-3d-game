"""影遁の術だけが使う絵。R=熱 G=加算 B=侵食順 A=濃さ

asahi_obi  … 岩戸の隙間から差す朝日の帯（縁は刃のように立ち、芯が明るい。中に塵）
tori_kage  … 鶏の影絵（一番鶏。1=首を伸ばす前 2=鳴く）
kage_ha    … 影刃（反りのある黒い刀身。刃文だけが紫に光る。切先が上）
kage_shuriken … 影手裏剣（鉤形の四枚刃。紙の薄さで描く）
"""
import json
import os

import numpy as np
from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/ninkai/textures/fx')


def save(name, frames, cols=1, fps=20, loop=False, filt='nearest'):
    h, w = frames[0].shape[:2]
    rows = -(-len(frames) // cols)
    im = np.zeros((h * rows, w * cols, 4))
    for i, f in enumerate(frames):
        im[i // cols * h:(i // cols + 1) * h, i % cols * w:(i % cols + 1) * w] = f
    Image.fromarray((np.clip(im, 0, 1) * 255).astype(np.uint8), 'RGBA').save(os.path.join(OUT, name + '.png'))
    json.dump({'cols': cols, 'rows': rows, 'frames': len(frames), 'fps': fps, 'loop': loop, 'mode': 'ramp', 'filter': filt}, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))


def obi():
    H, W = 512, 64
    y, x = (np.mgrid[0:H, 0:W] + .5)
    u, v = np.abs(x / W * 2 - 1), y / H
    rng = np.random.default_rng(5)
    row = np.interp(np.arange(H), np.linspace(0, H, 44), rng.random(44))[:, None]      # 縁のむら
    e = .90 - .05 * row
    heat = np.select([u < .30, u < .62, u < .82], [1.0, .80, .60], .40)
    dust = rng.random((H, W)) > .985
    heat = np.clip(heat + dust * .25, 0, 1)
    a = (u < e) * np.clip(np.minimum(v, 1 - v) * 9, 0, 1) * np.select([u < .62, u < .82], [1.0, .82], .55)
    return np.stack([heat, np.where(u < .30, .75, .35), 1 - u * .8, a], -1)


def tori(naku):
    S = 4
    N = 160
    im = Image.new('L', (N * S, N * S), 0)
    d = ImageDraw.Draw(im)
    P = lambda *q: [(a * S, b * S) for a, b in q]
    def taba(b0, mid, b1, w):
        """鎌の形に反る尾羽"""
        b0, mid, b1 = map(lambda q: np.array(q, float), (b0, mid, b1))
        for t in np.linspace(0, 1, 40):
            c = (1 - t) ** 2 * b0 + 2 * t * (1 - t) * mid + t * t * b1
            r = w * (np.sin(np.pi * min(1, t * .8 + .22)) ** .8) * (1 - t) ** .25 + .5
            d.ellipse([(c[0] - r) * S, (c[1] - r) * S, (c[0] + r) * S, (c[1] + r) * S], fill=255)

    def maru(pts):
        """閉じたなめらかな輪郭"""
        q = np.array(pts, float)
        n = len(q)
        o = []
        for i in range(n):
            p0, p1, p2, p3 = q[i - 1], q[i], q[(i + 1) % n], q[(i + 2) % n]
            for t in np.linspace(0, 1, 10, endpoint=False):
                o.append(.5 * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (3 * p1 - p0 - 3 * p2 + p3) * t ** 3))
        d.polygon([(x * S, y * S) for x, y in o], fill=255)
    for mid, tip, w in (((30, 8), (4, 62), 6.5), ((14, 20), (2, 88), 6), ((44, 2), (16, 38), 6), ((14, 50), (10, 108), 5.5), ((30, 60), (24, 118), 5)):
        taba((60, 94), mid, tip, w)
    if naku:
        maru(((108, 20), (120, 22), (123, 32), (117, 42), (122, 58), (130, 78), (126, 98), (110, 116), (88, 122), (66, 114), (52, 98), (56, 84), (74, 82), (88, 70), (94, 50), (98, 30)))
        for q in (((117, 21), (142, 6), (124, 30)), ((122, 27), (146, 20), (122, 37))):                # 天を向いて開いた嘴
            d.polygon(P(*q), fill=255)
        comb = ((100, 22, 4), (103, 15, 5), (109, 10, 5.5), (116, 11, 5))
        wat = ((123, 43, 4.5), (122, 49, 4))
    else:
        maru(((108, 36), (120, 38), (124, 48), (119, 57), (126, 72), (130, 86), (126, 102), (110, 116), (88, 122), (66, 114), (52, 98), (56, 86), (74, 84), (88, 76), (94, 60), (98, 44)))
        d.polygon(P((121, 41), (142, 48), (121, 54)), fill=255)
        comb = ((100, 37, 4), (104, 30, 5), (111, 26, 5.5), (118, 29, 5))
        wat = ((121, 59, 4.5), (121, 65, 4))
    for cx, cy, r in (*comb, *wat):
        d.ellipse([(cx - r) * S, (cy - r) * S, (cx + r) * S, (cy + r) * S], fill=255)
    for x0 in (82, 98):                                                                    # 腿と足、蹴爪
        d.polygon(P((x0 - 9, 112), (x0 + 11, 112), (x0 + 4, 134), (x0 - 2, 134)), fill=255)
        d.line(P((x0, 130), (x0 + 3, 152)), fill=255, width=6 * S)
        for dx in (-10, 9, 14):
            d.line(P((x0 + 3, 151), (x0 + 3 + dx, 156)), fill=255, width=5 * S)
    a = np.asarray(im.resize((N, N), Image.BOX), float) / 255
    a = (a > .5) * 1.0
    y, x = (np.mgrid[0:N, 0:N] + .5) / N
    # 縁だけが朝日で金に
    from PIL import ImageFilter
    er = np.asarray(Image.fromarray((a * 255).astype(np.uint8)).filter(ImageFilter.MinFilter(3)), float) / 255
    rim = (a > .5) & (er < .5)
    return np.stack([np.where(rim, .85, .06), np.where(rim, .8, 0), 1 - np.hypot(x - .5, y - .5), a], -1)


def ha():
    H, W = 256, 80
    y, x = np.mgrid[0:H, 0:W] + .5
    v = 1 - y / H                                             # 0=根元 1=切先
    mid = W * (.30 + .34 * v ** 1.7)                           # 反り
    wid = W * .25 * np.where(v < .80, 1.0, np.clip((1 - v) / .20, 0, 1) ** .62) * (1 - .12 * v)
    q = (x - (mid - wid)) / np.maximum(2 * wid, .001)          # 0=棟 1=刃
    a = (q > 0) * (q < 1) * (v > .004)
    rng = np.random.default_rng(12)
    nami = np.interp(v[:, 0], np.linspace(0, 1, 26), rng.random(26))[:, None]
    hamon = .60 + .13 * nami + .05 * np.sin(v * 46)            # 刃文の波
    r = np.select([q > .955, q > hamon + .05, q > hamon, (q > .30) & (q < .34), q < .05], [1.0, .62, .88, .34, .30], .06 + .08 * nami)
    g = np.select([q > .955, (q > hamon) & (q < hamon + .05)], [.8, .6], 0)
    return np.stack([r, g, np.clip(v * .8 + .2 * nami, 0, 1), a.astype(float)], -1)


def shuriken():
    N, S = 128, 4
    im = Image.new('L', (N * S, N * S), 0)
    d = ImageDraw.Draw(im)
    c = N * S / 2
    for k in range(4):
        b = k * np.pi / 2
        pts = []
        for t in np.linspace(0, 1, 18):                        # 外へ膨らむ刃の背
            an, q = b + .10 + 1.02 * t, (.20 + .78 * t ** .8) * c
            pts.append((c + q * np.cos(an), c + q * np.sin(an)))
        for t in np.linspace(1, 0, 18):                        # えぐれた腹
            an, q = b + .10 + 1.02 * t + .95 * (1 - t) ** 1.25, (.24 + .74 * t ** 1.7) * c
            pts.append((c + q * np.cos(an), c + q * np.sin(an)))
        d.polygon(pts, fill=255)
    d.ellipse([c * .68, c * .68, c * 1.32, c * 1.32], fill=255)
    d.ellipse([c * .87, c * .87, c * 1.13, c * 1.13], fill=0)
    from PIL import ImageFilter
    a = np.asarray(im.resize((N, N), Image.BOX), float) / 255 > .5
    er = np.asarray(Image.fromarray((a * 255).astype(np.uint8)).filter(ImageFilter.MinFilter(5)), float) > 127
    y, x = (np.mgrid[0:N, 0:N] + .5) / N * 2 - 1
    r = np.hypot(x, y)
    rim = a & ~er
    return np.stack([np.select([rim & (r > .36), rim, r < .32], [.95, .55, .30], .10 + .12 * (r > .6)), np.where(rim & (r > .36), .6, 0), np.clip(1.1 - r, 0, 1), a.astype(float)], -1)


def neko_me():
    """影の中で開く猫の目。縦の瞳"""
    N = 64
    y, x = (np.mgrid[0:N, 0:N] + .5) / N * 2 - 1
    d = np.abs(y) - .80 * (1 - np.abs(x) ** 1.8)               # 目尻の尖った形
    pu = (x / .17) ** 2 + (y / .74) ** 2 < 1
    hi = np.hypot(x + .32, y + .30) < .13
    a = d < 0
    return np.stack([np.select([hi, pu, d > -.10], [1.0, .02, .30], .86 - .40 * np.abs(x)), np.where(a & ~pu, .7, 0), np.clip(1 - np.hypot(x, y), 0, 1), a.astype(float)], -1)


def neko_ashi():
    """墨の足跡: 掌球ひとつと指が四つ"""
    N = 64
    y, x = (np.mgrid[0:N, 0:N] + .5) / N * 2 - 1
    def maru(cx, cy, rx, ry, rot=0.0):
        c, s = np.cos(rot), np.sin(rot)
        u, v = (x - cx) * c + (y - cy) * s, (y - cy) * c - (x - cx) * s
        return (u / rx) ** 2 + (v / ry) ** 2
    k = np.minimum.reduce([maru(0, .36, .46, .34), maru(-.24, .50, .26, .26), maru(.24, .50, .26, .26), maru(-.62, -.08, .17, .25, -.4), maru(-.23, -.44, .18, .28, -.12), maru(.23, -.44, .18, .28, .12), maru(.62, -.08, .17, .25, .4)])
    return np.stack([.10 + .25 * (k > .72), np.zeros_like(k), np.clip(1.2 - k, 0, 1), (k < 1).astype(float)], -1)


if __name__ == '__main__':
    save('neko_me', [neko_me()])
    save('neko_ashi', [neko_ashi()])
    save('kage_ha', [ha()])
    save('kage_shuriken', [shuriken()])
    save('asahi_obi', [obi()], filt='linear')
    save('tori_kage', [tori(False), tori(True)], 2)
