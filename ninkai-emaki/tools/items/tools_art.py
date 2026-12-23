"""忍具の絵。"""
import math

import numpy as np
from sprite import K, N, R, S, W, XX, YY, Axis, Sprite, ball, cyl, stripes

ITEMS = {}


def item(fn):
    ITEMS[fn.__name__] = fn
    return fn


def glyph(ch, size, font='midashi', thr=165):
    """筆文字を小さな画素の並びにする。"""
    import os
    from PIL import Image, ImageDraw, ImageFont
    from sprite import ROOT
    f = ImageFont.truetype(os.path.join(ROOT, f'src/main/resources/assets/ninkai/font/{font}.ttf'), size)
    im = Image.new('L', (size * 2, size * 2))
    ImageDraw.Draw(im).text((size // 2, size // 3), ch, fill=255, font=f)
    a = np.asarray(im)
    ys, xs = np.nonzero(a > thr)
    a = a[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    return [''.join('#' if v > thr else ('+' if v > thr * .55 else '.') for v in r) for r in a]


def wrap(s, ax, u0, u1, w, rmp, n=5, spec=.12):
    """布や紐を斜めに巻いた柄。"""
    r = ax.rib(u0, u1, w)
    t = cyl(r.v, spec)
    f = ((ax.U - u0) / (u1 - u0) * n + r.v * .28) % 1
    t = t * .86 + .10 - np.where(f < .22, .34, np.where(f > .78, -.10, 0))
    s.fill(r.mask, rmp, t, line=.6)
    return r


def kunai_at(s, ax, tail=None, blade=(12.4, 33.5), wide=4.3):
    """クナイ1本。輪 → 巻き柄 → 鍔元 → 菱の刃。"""
    a = ax
    o = a.p(-.4)
    ring = K.cut(K.disc(o, 3.75), K.disc(o, 1.75))
    s.fill(ring, R.STEEL, ball(o, 4.0, spec=.2) * .72 + .02)
    s.fill(K.both(ring, K.cut(K.disc(o, 3.75), K.disc((o[0] + .7, o[1] + .7), 3.6))), R.STEEL, .86, inside=True, thr=.4)
    wrap(s, a, 3.2, 10.6, 3.5, R.SHU, 3.4)
    if tail:
        tail(s)
    col = a.poly((9.2, -1.9), (11.4, -2.3), (11.4, 2.3), (9.2, 1.9))
    s.fill(col, R.DARKSTEEL, cyl(a.V / 2.2, .3), line=.6)
    b0, b1 = blade
    k = b0 + 4.6
    m = a.poly((b0 - 1.4, -1.5), (b0 + .4, -1.7), (k, -wide), (b1, 0), (k, wide), (b0 + .4, 1.7), (b0 - 1.4, 1.5))
    V, U = a.V, a.U
    # 鎬(中央の稜線)で光る面と影の面に分かれ、刃先だけ研ぎが白い
    half = np.interp(U, [b0, k, b1], [1.7, wide, 0])
    e = np.abs(V) / np.maximum(half, .3)
    t = np.where(V < 0, .66 + .12 * np.sin(U * .55 + 1), .30 + .10 * np.sin(U * .5))
    t = np.where(np.abs(V) < .42, np.where(V < 0, .97, .52), t)
    t = np.where((e > .74) & (V < 0), .93, np.where((e > .74) & (V > 0), .60, t))
    s.fill(m, R.STEEL, t, line=.6, clean=False)
    s.light(a.poly((k + 3, -2.4), (k + 7, -1.6), (k + 7.6, -.4), (k + 4, -1)), .55, '#ffffff')


@item
def kunai():
    s = Sprite()
    kunai_at(s, Axis((5.4, 26.6), 45), wide=4.3, blade=(12.4, 32.4))
    return s.edge()


def paper_tag(s, pts, ch=None, size=11, at=(0, 0), burn=False, ink='#a01c1c', sig=True):
    """札。繊維のある和紙に、朱の縁取りと筆の字。"""
    m = K.blob(pts)
    t = .72 + .10 * (1 - (XX + YY) / 64) + (K.streak(70, 14, .9, 5) - .5) * .16
    s.fill(m, R.WASHI, t, line=.6)
    if sig:
        inner = K.cut(K.grow(m, -1.6), K.grow(m, -2.35))
        s.fill(inner, R.SHU, .58, inside=True, alpha=.85, thr=.42)
    if ch:
        s.bits(glyph(ch, size), at, ink)
    return m


@item
def bakufu():
    s = Sprite()
    # 風になびいて裾がめくれた札
    p = [(9.0, 1.8, 1), (17, 4.0), (26.6, 2.6, 1), (25.2, 11), (22.8, 19), (24.0, 28.6, 1), (16.4, 30.2), (6.8, 27.4, 1), (6.6, 18), (8.8, 10)]
    paper_tag(s, p, None)
    s.shade(K.blob([(20.5, 24), (24, 22), (24, 30), (18, 30)]), .28)
    s.bits(glyph('爆', 14), (9, 9), '#1c1016')
    s.bits(['#...#', '.#.#.', '..#..'], (13, 23), '#1c1016', .85)
    s.bits(['.#.#.#.', '#######'], (12, 5), '#1c1016', .85)
    # 天地の封の点と、焦げて火の回り始めた角
    c = K.disc((8.0, 27.2), 4.4) * K.warp(np.ones((N, N), np.float32), 1)
    s.fill(K.disc((8.6, 26.8), 3.9), R.BROWN, .20, inside=True)
    s.a = s.a * (1 - (K.down(K.disc((6.9, 28.0), 3.6)) > .5))
    s.hi = K.cut(s.hi, K.disc((6.9, 28.0), 3.6))
    s.fill(K.cut(K.disc((6.9, 28.0), 4.5), K.disc((6.9, 28.0), 3.6)), R.EMBER, .72, inside=True, thr=.4)
    s.edge()
    for q in ((5, 26), (4, 23), (7, 30)):
        s.dots([q], '#ffb648')
    s.dots([(5, 25), (3, 21)], '#f47c22')
    return s


@item
def bakufu_kunai():
    s = Sprite()
    a = Axis((4.8, 27.2), 45)
    kunai_at(s, a, wide=4.1, blade=(12.6, 32.8))
    # 札は柄に巻いて結び、風に流れる
    p = [(12.0, 15.8, 1), (18.6, 20.8, 1), (18.2, 24.4), (21.8, 29.8, 1), (15.6, 30.6), (11.2, 28.6, 1), (10.2, 23.6)]
    m = K.blob(p)
    s.contact(m)
    paper_tag(s, p, None, sig=False)
    s.bits(['#####', '#.#.#', '#####', '.#.#.', '#####'], (12, 20), '#1c1016', .9)
    s.bits(['.##.', '####', '####', '.##.'], (14, 26), '#b32a22')
    s.fill(a.rib(6.0, 8.6, 4.6).mask, R.GOLD, cyl(a.V / 2.3, .3), line=.5)
    return s.edge()


@item
def shuriken():
    s = Sprite()
    c = (16, 16)
    # 四方手裏剣: 中央へえぐれた四枚の刃。わずかに傾けて回転を感じさせる
    m = np.zeros((N, N), np.float32)
    rot = 18
    for i in range(4):
        a = math.radians(rot + i * 90 - 90)
        d, n = np.array([math.cos(a), math.sin(a)]), np.array([-math.sin(a), math.cos(a)])
        q = [(0, 0), (1.5, -4.6), (4.6, -3.9), (8.4, -1.9), (14.6, 1.6), (8.2, 3.4), (4.4, 4.0), (1.5, 4.6)]
        m = np.maximum(m, K.poly([tuple(np.array(c) + d * u + n * v) for u, v in q]))
    ang = (np.degrees(np.arctan2(YY - c[1], XX - c[0])) - rot + 90) % 90
    r = np.hypot(XX - c[0], YY - c[1])
    world = np.degrees(np.arctan2(YY - c[1], XX - c[0]))
    side = np.where((ang < 6) | (ang > 45), 1, 0)       # 稜線で明暗が割れる
    lit = np.cos(np.radians(world + 128))
    t = .44 + .20 * lit + np.where(side, .14, -.16) + .03 * np.sin(r * 1.7)
    s.fill(m, R.STEEL, t, clean=False)
    rim = K.cut(m, K.grow(m, -.85))
    s.fill(rim, R.STEEL, .60 + .36 * lit, inside=True, thr=.42, clean=False)
    hub = K.disc(c, 4.4)
    s.fill(hub, R.DARKSTEEL, ball(c, 5.4, spec=.2) * .9, line=.5)
    s.fill(K.cut(K.disc(c, 2.7), K.disc(c, 1.7)), R.STEEL, 1 - ball(c, 2.8, spec=0) * .8, inside=True, thr=.4)
    hole = K.disc(c, 1.75)
    s.a = np.where(K.down(hole) > .5, 0, s.a)
    s.edge()
    return s


@item
def senbon():
    s = Sprite()
    # 五本を扇に開き、朱の糸で束ねる
    o = (5.2, 27.2)
    for i, a in enumerate((25, 35, 45, 55, 65)):
        x = Axis(o, a)
        L = (25.4, 27.6, 30.6, 27.6, 25.4)[i]
        r = x.rib(0, L, [1.75, 1.7, 1.5, 1.2, .8])
        s.fill(r.mask, R.STEEL, np.clip(cyl(r.v, .35) * .9 + .12 + .10 * (x.U / L), 0, .99), line=.45, thr=.40)
    x = Axis(o, 45)
    band = x.poly((4.2, -3.2), (8.0, -4.6), (8.0, 4.6), (4.2, 3.2))
    f = stripes(x.U + x.V * .15, 1.5, .4)
    s.fill(band, R.SHU, cyl(x.V / 4.4, .15) - f * .20, line=.5)
    s.fill(K.Ribbon([x.p(6, 3.6), x.p(3.6, 7.4), x.p(5.4, 9.8)], 1.3).mask, R.SHU, .55, line=.4)
    s.fill(K.Ribbon([x.p(6, 3.8), x.p(7.6, 7.2), x.p(5.8, 11.2)], 1.3).mask, R.SHU, .72, line=.4)
    return s.edge()


@item
def oofuusha():
    s = Sprite()
    c = (16, 16)
    rot = -32
    for i in range(4):
        a = math.radians(rot + i * 90)
        d, n = np.array([math.cos(a), math.sin(a)]), np.array([-math.sin(a), math.cos(a)])

        def P(*q):
            return [tuple(np.array(c) + d * z[0] + n * z[1]) + tuple(z[2:]) for z in q]
        m = K.blob(P((2.2, -2.4, 1), (7, -3.9), (12, -4.0), (16.0, -1.4, 1), (12.6, 1.0), (8.4, 2.4), (2.6, 2.2, 1)))
        u = (XX - c[0]) * d[0] + (YY - c[1]) * d[1]
        v = (XX - c[0]) * n[0] + (YY - c[1]) * n[1]
        lit = d @ np.array([-.6, -.8]) * .10 + n @ np.array([.6, .8]) * .16
        t = .42 + lit + np.where(v < -.6, .12, -.08) + .05 * np.sin(u * 1.1 - v)
        s.fill(m, R.DARKSTEEL, t, line=.7)
        edge = K.cut(m, K.blob(P((2.2, -1.2, 1), (7, -2.4), (12, -2.4), (14.6, -.6, 1), (12.6, 1.6), (8.4, 3.2), (2.4, 3.0, 1))))
        s.fill(edge, R.STEEL, .82 + lit, inside=True, thr=.42)
        # 青緑の漆で風の筋を一本
        s.fill(K.Ribbon(P((5.2, .8), (8.8, .6), (11.6, -.6)), [.9, 1.3, .5]).mask, K.ramp('#123a3c #1e6460 #3a9a88 #8ad4b8'), .55 + lit, inside=True, thr=.4)
    s.fill(K.disc(c, 4.1), R.DARKSTEEL, ball(c, 4.6, spec=.3), line=.8)
    s.fill(K.cut(K.disc(c, 3.0), K.disc(c, 1.9)), R.GOLD, ball(c, 3.3, spec=.5), inside=True)
    s.fill(K.disc(c, 1.2), R.INK, .3, inside=True)
    return s.edge()


def bomb(s, c, r, rmp, band, cord):
    m = K.disc(c, r)
    s.fill(m, rmp, ball(c, r, spec=.30))
    return m


@item
def kemuridama():
    s = Sprite()
    c = (15.2, 18.6)
    r = 10.4
    m = K.disc(c, r)
    t = ball(c, r, spec=.12)
    # 紙を貼り重ねた張り子の玉
    lon = np.arctan2(XX - c[0], (YY - c[1]) * .4 + 6)
    seam = np.zeros((N, N), np.float32)
    for k in (-.95, -.32, .32, .95):
        cx = c[0] + math.sin(k) * r
        e = np.abs(XX - (c[0] + math.sin(k) * np.sqrt(np.clip(r * r - (YY - c[1]) ** 2, 0, None))))
        seam = np.maximum(seam, (e < .42).astype(np.float32))
    s.fill(m, K.ramp('#1c1a2c #302e42 #4a4a5a #6a6a74 #92908e #bcb6a8 #e2dcc8'), t * .92 - seam * .13 + (K.noise(5, 3, 2) - .5) * .10)
    # 藍の帯に白い雲
    b = K.both(m, (np.abs((YY - c[1]) - 1.0 - (((XX - c[0]) / r) ** 2) * 1.6) < 3.1).astype(np.float32))
    s.fill(b, R.AI, t * .85 + .06, inside=True, line=.0)
    s.bits(['..##....##', '.####..###', '##..####..', '......#...'], (10, 18), '#e6dcc6')
    # 口金と導火線
    s.fill(K.blob([(11.6, 8.8, 1), (18.8, 8.8, 1), (18.2, 11.4), (12.2, 11.4)]), R.SHU, cyl((XX - 15.2) / 3.6, .2), line=.7)
    s.fill(K.Ribbon([(15.2, 9), (15.8, 6.4), (18.8, 4.4), (21.8, 5.4)], 1.7).mask, R.HEMP, .62 + .25 * stripes(XX + YY, 2.0), line=.4)
    s.edge()
    s.dots([(23, 4), (24, 5), (23, 5)], '#ffe894')
    s.dots([(24, 4), (22, 4), (23, 6), (25, 5)], '#ff9a30')
    s.dots([(25, 3), (26, 6), (23, 2)], '#d0421a')
    return s


@item
def hikaridama():
    s = Sprite()
    c = (15.6, 18.4)
    r = 9.9
    m = K.disc(c, r)
    t = ball(c, r, spec=.40)
    s.fill(m, K.ramp('#4a2a34 #7c4c3a #b08048 #d8b468 #f2dc98 #fff6d2 #ffffff'), t * .95 + .03)
    # 赤い封蝋の筋(十字)と、割れ目から洩れる光
    for k, ph in ((0, 0),):
        e = np.abs(XX - (c[0] + .28 * np.sqrt(np.clip(r * r - (YY - c[1]) ** 2, 0, None))))
        s.fill(K.both(m, (e < 1.5).astype(np.float32)), R.SHU, t * .9, inside=True, line=.0)
        e = np.abs((YY - c[1]) + 1.4 - .24 * np.sqrt(np.clip(r * r - (XX - c[0]) ** 2, 0, None)))
        s.fill(K.both(m, (e < 1.5).astype(np.float32)), R.SHU, t * .9 + .04, inside=True)
    s.bits(['..#..', '.###.', '#####', '.###.', '..#..'], (16, 17), '#f8e69c')
    s.bits(['.....', '..#..', '.###.', '..#..'], (16, 17), '#ffffff')
    s.fill(K.blob([(12.4, 8.6, 1), (18.8, 8.6, 1), (18.2, 10.8), (13, 10.8)]), R.GOLD, cyl((XX - 15.6) / 3.2, .4), line=.7)
    s.fill(K.Ribbon([(15.6, 8.6), (15.4, 5.6), (17.6, 3.0)], 1.6).mask, R.HEMP, .62 + .25 * stripes(YY + XX * .5, 2.0), line=.4)
    s.edge()
    return s


def tetsubishi(s, c, r, legs, w=.24):
    """鉄菱。legs=[(角度, 長さ, 手前か)…] 奥から順に描く。"""
    cc = np.array(c, float)
    for a, k, near in legs:
        q = math.radians(a)
        d, n = np.array([math.cos(q), math.sin(q)]), np.array([-math.sin(q), math.cos(q)])
        tip, bk = cc + d * r * k, cc - d * r * .10
        m = K.blob([tuple(bk + n * r * w) + (1,), tuple(cc + d * r * k * .45 + n * r * w * .62), tuple(tip) + (1,), tuple(cc + d * r * k * .45 - n * r * w * .62), tuple(bk - n * r * w) + (1,)])
        v = (XX - cc[0]) * n[0] + (YY - cc[1]) * n[1]
        u = ((XX - cc[0]) * d[0] + (YY - cc[1]) * d[1]) / (r * k)
        side = np.where(v * (n @ np.array([-.55, -.8])) > 0, 1, 0)
        t = np.where(side, .74, .34) + u * .20 - (0 if near else .10)
        s.fill(m, R.STEEL, t, line=.7, clean=False)
        s.fill(K.disc(tip - d * .6, .8), R.STEEL, .97, inside=True, thr=.35)


@item
def makibishi():
    s = Sprite()
    tetsubishi(s, (21.6, 11.4), 9.6, [(-70, 1.0, 0), (196, .9, 1), (24, .9, 1), (100, .8, 1)], .27)
    tetsubishi(s, (12.4, 20.4), 11.4, [(-104, 1.0, 0), (164, .98, 1), (28, 1.05, 1), (98, .86, 1)], .27)
    return s.edge()


@item
def kaginawa():
    s = Sprite()

    def rope(p, w, dense=False):
        rb = K.Ribbon(p, w, dense=dense)
        f = (rb.s / 2.0 + rb.v * .45) % 1
        s.fill(rb.mask, R.HEMP, cyl(rb.v, .12) * .80 + .12 - np.where(f < .34, .26, 0), line=.7)
    c = (10.6, 22.0)
    for r, dx, dy in ((7.6, 0, 0), (6.4, 1.2, -.4), (5.2, .2, .8)):
        rope(K.arc((c[0] + dx, c[1] + dy), r, 0, 360, 80, ry=r * .86, rot=-30), 2.7, True)
    rope([(4.2, 24.4), (9.4, 27.4), (15.8, 24.2)], 2.3)
    a = Axis((14.2, 17.4), 45)
    rope([(11.8, 17.2), (13.0, 19.2), (14.8, 17.2)], 2.4)
    # 三本爪: 両脇が大きく開いて返り、中の1本が手前を向く
    for sg in (-1, 1):
        rb = K.Ribbon([a.p(5.0, 0), a.p(9.2, sg * 1.6), a.p(14.6, sg * 6.6), a.p(13.4, sg * 10.2), a.p(8.8, sg * 9.6)], [2.6, 2.8, 2.7, 2.0, .7])
        s.fill(rb.mask, R.STEEL, np.clip(cyl(-rb.v * sg if sg > 0 else rb.v, .45), .08, .99), line=.7, thr=.42)
    rb = K.Ribbon([a.p(6, 0), a.p(12, .2), a.p(17.0, .6), a.p(18.4, 1.8)], [2.8, 3.0, 2.2, .7])
    s.fill(rb.mask, R.STEEL, np.clip(cyl(rb.v, .5) + .04, .1, .99), line=.8, thr=.42)
    rb = a.rib(1.0, 7.6, 3.6)
    s.fill(rb.mask, R.DARKSTEEL, cyl(rb.v, .4) + .06, line=.6)
    s.fill(a.rib(5.6, 7.6, 4.4).mask, R.GOLD, cyl(a.V / 2.2, .4), line=.4)
    s.fill(K.cut(K.disc(a.p(-.6), 2.9), K.disc(a.p(-.6), 1.2)), R.STEEL, ball(a.p(-.6), 3.1, spec=.3), line=.5)
    return s.edge()


@item
def kousen():
    s = Sprite()
    a = Axis((16, 16), 45)
    # 木の糸巻き(両端の鍔)に、光る鋼の糸
    def flange(u, k):
        m = K.oval(a.p(u), 8.4, 2.5, 45)
        s.fill(m, R.DWOOD, .30 + .5 * K.grad(a.p(u, 8), a.p(u, -8)) + k, line=.8)
        m2 = K.oval(a.p(u + 1.1), 7.4, 1.9, 45)
        s.fill(m2, R.DWOOD, .48 + .45 * K.grad(a.p(u, 8), a.p(u, -8)) + k, inside=True)
    flange(-6.6, 0)
    body = a.poly((-6.2, -5.6), (5.0, -5.6), (5.0, 5.6), (-6.2, 5.6))
    bulge = 5.7 + .9 * np.cos(a.U / 7 * 1.5)
    f = ((a.U + a.V * .10) / 1.42) % 1
    t = cyl(a.V / bulge, .55) * .94 + .03 - np.where(f < .36, .30, 0)
    s.fill(body, R.STEEL, t, line=.6, clean=False)
    flange(6.0, .06)
    s.fill(K.oval(a.p(7.2), 2.2, .9, 45), R.INK, .4, inside=True)
    # ほどけた糸の先
    rb = K.Ribbon([a.p(-3.6, 5.4), (17.2, 25.0), (23.8, 23.2), (27.4, 25.8), (25.0, 29.4), (20.8, 28.4)], 1.05)
    s.fill(rb.mask, R.STEEL, .70 + .25 * np.sin(rb.u * 14), thr=.36, clean=False)
    return s.edge()


@item
def migawari_fuda():
    s = Sprite()
    # 人の形に切り抜いた紙
    p = [(16, 2.0), (19.8, 3.4), (20.2, 7.2), (18.2, 9.6, 1), (20.0, 10.8, 1), (28.6, 10.0, 1), (29.4, 15.4, 1), (21.6, 17.0, 1), (22.0, 21), (24.6, 29.2, 1),
         (17.6, 29.8, 1), (16.2, 24.4, 1), (14.4, 29.8, 1), (7.4, 28.6, 1), (10.2, 21), (10.6, 17.0, 1), (2.8, 14.6, 1), (4.0, 9.4, 1), (12.2, 10.8, 1), (13.8, 9.6, 1), (11.8, 7.2), (12.2, 3.4)]
    m = K.blob(p)
    t = .76 + .14 * (1 - (XX + YY) / 60) + (K.streak(64, 14, .9, 9) - .5) * .18
    s.fill(m, R.WASHI, t)
    s.shade(K.both(m, K.half((16, 18), 63)), .13)
    s.shade(K.Ribbon([(6.6, 9), (7.4, 16.6)], .9).mask, .22)       # 折り目
    s.bits(glyph('身', 13), (11, 12), '#1c1016')
    s.dots([(14, 6), (18, 6)], '#1c1016')
    s.bits(['.###.', '#####', '#####', '.###.'], (14, 26 - 1), '#b32a22', only=True)
    s.edge()
    return s
