"""七忍夜叉の得物の絵"""
import numpy as np
from soubi_mei_art import ken
from sprite import K, R, XX, YY, Axis, Sprite, cyl, ramp

ITEMS = {}


def item(fn):
    ITEMS[fn.__name__] = fn
    return fn


@item
def amayami():
    s = Sprite()
    a = ken(s, (1.6, 30.4), 30.0, 2.7, 1.3, 9.6, ramp('#0c1420 #25384a #5c8296 #bcdfea'), ramp('#16202e #42586c #8aa8b8 #d4eaf2'), ramp('#8cb4c4 #cfeaf4 #f2fcff #ffffff'), None, tw=2.3, guard=5.6, tsuba=R.DARKSTEEL, hab=R.STEEL, wave=.5, hi=.18)
    # 刃を伝う雨粒と、水浅葱の下げ緒
    s.dots([tuple(int(q) for q in a.p(u, .6)) for u in (17, 24.5, 32)], '#e8fbff')
    s.dots([tuple(int(q) for q in a.p(8.6, v)) for v in (-1.9, 1.9)], '#7fc4d8')
    return s.edge()


@item
def hyakuhachi():
    # 丸太の頭を横に負った大槌。木口は年輪、胴は注連ではなくただの荒縄で巻く
    s = Sprite()
    a = Axis((2.6, 29.4), 45)
    r = a.rib(1.0, 25.0, 2.3)
    s.fill(r.mask, R.WOOD, cyl(-r.v, .5) * .9, line=.5)
    g = a.rib(4.0, 13.0, 2.9)
    s.fill(g.mask, R.HEMP, cyl(-g.v, .5) * .7 + .24 * (np.floor(a.U * .9 - a.V * .5) % 2), line=.5)
    m = a.poly((20.4, -10.6), (30.6, -10.6), (30.6, 10.6), (20.4, 10.6))
    f = (a.U - 25.5) / 5.1
    s.fill(m, R.WOOD, .62 + .30 * f - .10 * f * f + .06 * np.sin(a.V * 1.7 + a.U), line=.6, grain=.10)
    for v in (-8.2, 8.2):
        s.fill(K.both(m, np.abs(a.V - v) < 1.5), R.DARKSTEEL, .46 + .34 * f, line=.4, inside=True)
    for v in (-3.2, -1.0, 1.2, 3.4):
        s.fill(K.both(m, np.abs(a.V - v) < 1.0), R.HEMP, .56 + .34 * f + .14 * (np.floor(a.U * .8 + a.V) % 2), inside=True)
    return s.edge()


@item
def jusshi():
    # 開いた右手。黒い手甲に朱と藤の糸を巻き、指の先は金の針。針から細い糸が垂れる
    s = Sprite()
    SHU, FUJI, KIN, KURO = ramp('#4a0c10 #a82a24 #e8604a #ffb49a'), ramp('#2c2046 #7a66a4 #b8a6dc #efe6ff'), ramp('#5a3a10 #b08430 #ecc864 #fff6c8'), ramp('#0a080e #26222e #5a5468 #b6aec4')
    YB = (((9.6, 15.4), (5.2, 13.2), (1.6, 12.6)), ((11.4, 12.2), (8.6, 7.0), (6.8, 1.8)), ((14.4, 11.4), (14.6, 5.2), (15.0, .4)), ((17.4, 12.4), (20.0, 7.4), (22.6, 3.0)), ((19.4, 14.8), (24.0, 11.8), (28.2, 9.6)))
    for q, (_, _, (x, y)) in enumerate(YB):                     # 針の先から垂れる糸
        n = (15, 9, 0, 13, 17)[q]
        if n:
            d = -1 if q < 2 else 1
            s.fill(K.Ribbon([(x, y), (x + d * .8, y + n * .5), (x + d * .2, y + n)], [.56, .56, .46]).mask, FUJI if q % 2 else SHU, .74, thr=.24)
    for q, (p0, p1, p2) in enumerate(YB):
        s.fill(K.Ribbon([p0, ((p0[0] + p1[0]) / 2, (p0[1] + p1[1]) / 2), p1], [1.75, 1.6, 1.4]).mask, KURO, .60 + .05 * q, line=.55)
        s.fill(K.Ribbon([p1, ((p1[0] + p2[0]) / 2, (p1[1] + p2[1]) / 2), p2], [1.35, .95, .16]).mask, KIN, .82, line=.45)
    te = K.blob([(9.6, 13.0), (15, 11.0), (19.6, 13.0), (20.4, 18.0), (18.6, 21.0, 1), (11.0, 21.0, 1), (9.0, 18.0)])
    s.fill(te, KURO, .78 - (YY - 12) * .035, line=.6)
    ude = K.poly([(10.8, 20.4), (18.8, 20.4), (20.0, 31.4), (9.8, 31.4)])
    s.fill(ude, KURO, .56 - np.abs(XX - 14.6) * .04, line=.6)
    for i, y in enumerate((21.6, 23.8, 26.0, 28.2)):
        s.fill(K.both(ude, (np.abs(YY - y) < .95).astype(np.float32)), FUJI if i % 2 else SHU, .72 - np.abs(XX - 14) * .05 + .10 * (np.floor(XX * .5 + i) % 2), inside=True, thr=.4)
    s.fill(K.both(ude, (YY > 30).astype(np.float32)), KIN, .62, inside=True, thr=.4)
    d = np.hypot(XX - 14.8, YY - 16.2)                          # 甲の糸巻き
    s.fill(K.both(te, ((d < 3.0) & (d > 1.5)).astype(np.float32)), SHU, .70 - (XX + YY - 31) * .05, inside=True, thr=.4)
    s.fill(K.both(te, (d < 1.35).astype(np.float32)), KIN, .84, inside=True, thr=.4)
    return s.edge()


@item
def kenkai():
    # 右上に尻、左下に穂。煤竹の軸に藍の握り、古い真鍮の口。羊毛の穂は先の七分まで墨
    s = Sprite()
    TAKE, KIN, AI, KE, SUMI = ramp('#4a3416 #a8823e #d8b868 #f6e8b4'), ramp('#3c2a10 #8a6a2c #d0a850 #fbe8a0'), ramp('#101628 #2b3a60 #5a70a4 #a8bce0'), ramp('#7c7464 #c8c0ae #ece6d8 #fffdf4'), ramp('#050508 #1a1920 #45434f #8a8798')
    a = Axis((29.6, 2.4), 225)
    s.fill(K.Ribbon([a.p(.6), (31.0, 6.0), (30.2, 9.6)], [.8, .7, .7]).mask, R.SHU, .6, thr=.3)
    s.fill(K.poly([(28.6, 9.0), (31.8, 9.0), (31.8, 13.0), (28.6, 13.0)]), ramp('#3c5a4a #8fb09a #c8e2cc #eefaf0'), .62 - (YY - 9) * .05, line=.5)
    s.fill(K.poly([(29.2, 13.4), (31.4, 13.4), (31.0, 17.4), (29.4, 17.4)]), R.SHU, .56, line=.4)
    r = a.rib(-.4, 20.6, 2.7)
    s.fill(r.mask, TAKE, cyl(-r.v, .42) * .86 + .06, line=.5)
    for u in (3.2, 12.4, 17.6):
        s.fill(a.rib(u, u + .9, 3.2).mask, TAKE, cyl(-a.V / 1.6, .42) * .7, line=.3)
    s.fill(a.rib(6.4, 10.8, 3.0).mask, AI, cyl(-a.V / 1.5, .45) * .8 + .16 * (np.floor(a.U * 1.1 - a.V * .6) % 2), line=.4)
    s.dots([tuple(int(q) for q in a.p(u, .1)) for u in (13.8, 15.0, 16.2)], '#1a1920')
    tip = a.blob((19.6, -2.8, 1), (23.0, -5.4), (28.4, -5.6), (33.6, -2.6), (38.2, .6, 1), (33.0, 4.2), (27.6, 5.8), (23.0, 5.0), (19.6, 2.8, 1))
    ke = cyl(-a.V / 5.4, .28) * .80 + .16 + (K.streak(135, 9, .9, 4) - .5) * .36
    s.fill(tip, KE, ke, line=.6, clean=False)
    ink = a.blob((25.6, -6.4, 1), (23.6, -3.0), (26.4, -1.0), (22.8, 1.0), (26.0, 3.0), (24.6, 6.6, 1), (41, 6, 1), (41, -6, 1))
    s.fill(K.both(tip, ink), SUMI, ke * .92 + .06, inside=True)
    k = a.poly((17.8, -2.0), (21.2, -3.6), (21.2, 3.6), (17.8, 2.0))
    s.fill(k, KIN, cyl(-a.V / 3.2, .45) * .9, line=.5)
    s.fill(K.both(k, (np.abs(a.U - 18.4) < .6).astype(np.float32)), R.SHU, .62, inside=True, thr=.4)
    return s.edge()


@item
def yoihanabi():
    # 右上に柄、左下に口。孟宗竹に荒縄を二か所、裂けた鉄の口から火の粉がこぼれる
    s = Sprite()
    TAKE, NAWA, TETSU, HI, KIN = ramp('#4e3a12 #b08a34 #dcc060 #f6eaa8'), ramp('#6a4c22 #b89050 #e0c088 #f8e8c0'), ramp('#0c0c10 #35343c #6a6876 #b4b2c0'), ramp('#7a1408 #f0601a #ffb03c #fff4b0'), ramp('#5a3a08 #d89a20 #ffd058 #fff4c0')
    a = Axis((30.0, 2.0), 225)
    s.fill(K.Ribbon([a.p(-.6), (31.2, 5.4), (30.6, 9.0)], [.8, .7, .7]).mask, ramp('#9a8e78 #eee6d2 #ffffff #ffffff'), .5, thr=.3)
    d = np.hypot(XX - 30.4, YY - 11.0)
    s.fill((d < 2.1).astype(np.float32), ramp('#4a3618 #b08a4e #e0c48c #f8ecc8'), .8 - d * .16, line=.4)
    s.fill(K.both((d < 2.1).astype(np.float32), (np.abs(YY - 11) < .8).astype(np.float32)), R.SHU, .6, inside=True, thr=.4)
    s.fill(a.rib(-1.0, 1.0, 2.6).mask, KIN, cyl(-a.V / 1.6, .42) * .9, line=.4)
    s.fill(a.rib(.6, 8.6, 2.1).mask, R.SHU, cyl(-a.V / 1.2, .45) * .8 + .16 * (np.floor(a.U * 1.1 - a.V * .7) % 2), line=.5)
    s.fill(a.poly((8.2, -1.6), (10.0, -4.4), (28.0, -4.4), (28.0, 4.4), (10.0, 4.4), (8.2, 1.6)), TAKE, cyl(-a.V / 4.4, .36) * .88 + .06, line=.6)
    for u in (10.8, 19.2):
        s.fill(a.rib(u, u + 5.4, 9.8).mask, NAWA, cyl(-a.V / 4.9, .38) * .84 + .14 * (np.floor(a.U * .9 - a.V * .55) % 2), line=.5)
    for u in (17.2, 25.4):
        s.fill(a.rib(u, u + 1.2, 10.0).mask, R.SHU, cyl(-a.V / 5.0, .40) * .9, line=.4)
    hi = a.blob((28.6, -3.4), (34.0, -5.6), (40.4, -2.0), (43.0, .4, 1), (39.6, 2.6), (34.4, 5.8), (28.6, 3.4))
    s.fill(hi, HI, .95 - np.abs(a.V) * .10 - (a.U - 29) * .025, thr=.35)
    for q, w in ((-5.6, 1.0), (-2.4, .8), (.8, .8), (3.8, .9)):
        s.fill(a.poly((27.2, q - .4), (32.6, q * 1.45 + .4), (27.2, q + 2.6)), TETSU, .62 - (a.V - q) * .10, line=.5)
    s.fill(a.rib(26.8, 28.8, 10.4).mask, TETSU, cyl(-a.V / 5.2, .42) * .9, line=.5)
    s.dots([(2, 25), (5, 29), (1, 30), (8, 31), (3, 21)], '#ffd058')
    s.dots([(4, 27), (7, 27)], '#fff4b0')
    return s.edge()


@item
def nanatsudougu():
    # 笈の背に、七つの得物が扇のように開く。木札は七枚、持ち主の色
    s = Sprite()
    KI, NAWA, HA, KANE, YUMI = ramp('#1c0f0a #4e2e1c #8a5a36 #cf9c66'), ramp('#6a4c22 #b89050 #e0c088 #f8e8c0'), ramp('#34424e #8aa2b0 #d4e4ec #ffffff'), ramp('#0c0c12 #34343e #6c6c7c #b8b8c8'), ramp('#0c1a14 #1e4a38 #4c8c68 #a8dcb4')
    e = lambda c: ramp(c)
    c0 = (16.0, 22.0)
    # 弓（左の下へ）
    y = Axis(c0, 164)
    s.fill(K.Ribbon([y.p(-1, 1.0), y.p(6, 3.2), y.p(10.6, 2.2), y.p(14.6, -1.4)], [.95, 1.0, .95, .6]).mask, YUMI, .74, line=.5)
    s.fill(K.Ribbon([y.p(-1, 1.0), y.p(14.4, -1.6)], [.42, .42]).mask, ramp('#c8c0ae #f4ecd8'), .8, thr=.3)
    # 金砕棒
    a = Axis(c0, 138)
    s.fill(a.rib(0, 9, 2.2).mask, e('#4a1c0c #a8481e #e08848 #ffcc98'), cyl(-a.V / 1.1, .45) * .8, line=.45)
    s.fill(a.poly((7.0, -1.8), (18.0, -2.9), (19.0, 0), (18.0, 2.9), (7.0, 1.8)), KANE, cyl(-a.V / 2.9, .42) * .86, line=.5)
    s.dots([tuple(int(q) for q in a.p(u, v)) for u, v in ((9.6, -.8), (12, 1.2), (14.2, -1.2), (16.4, 1.2))], '#dfe2ee')
    # 刺股
    a = Axis(c0, 32)
    s.fill(a.rib(0, 11.4, 1.7).mask, e('#24123c #5c3a8c #9a76cc #dcc8f8'), cyl(-a.V, .45) * .85, line=.45)
    s.fill(K.Ribbon([a.p(16.4, -4.0), a.p(13.6, -4.4), a.p(11.4, -2.2), a.p(11.0, 0), a.p(11.4, 2.2), a.p(13.6, 4.4), a.p(16.4, 4.0)], [.45, .95, 1.1, 1.1, 1.1, .95, .45]).mask, KANE, .82, line=.5)
    # 薙刀
    a = Axis(c0, 113)
    s.fill(a.rib(0, 11.4, 1.8).mask, R.SHU, cyl(-a.V, .45) * .85, line=.45)
    s.fill(a.rib(10.6, 11.8, 3.4).mask, e('#5a3a10 #b08430 #ecc864 #fff6c8'), .75, line=.3)
    s.fill(a.poly((11.8, -1.2), (17.4, -1.9), (22.6, -4.6), (21.0, -.6), (17.6, 1.5), (11.8, 1.2)), HA, .70 - a.V * .13, line=.5)
    # 鉞
    a = Axis(c0, 66)
    s.fill(a.rib(0, 19.4, 1.9).mask, e('#3c2408 #8c5e22 #cf9e50 #f8dc9c'), cyl(-a.V, .45) * .85, line=.45)
    s.fill(a.poly((12.2, .6), (10.4, 5.0), (12.6, 6.6), (16.4, 6.6), (19.6, 4.6), (17.4, .6)), HA, .40 + a.V * .09, line=.5)
    s.fill(a.poly((12.6, -.9), (12.4, -3.4), (16.8, -3.4), (17.0, -.9)), KANE, .6, line=.4)
    # 十文字槍。真ん中に、いちばん高く
    a = Axis(c0, 90)
    s.fill(a.rib(0, 13.4, 1.7).mask, e('#4a1430 #a83a70 #e080ac #ffd0e4'), cyl(-a.V, .45) * .85, line=.45)
    s.fill(a.poly((12.6, -.9), (20.4, -1.0), (22.6, 0, 1), (20.4, 1.0), (12.6, .9)), HA, .72 - a.V * .18, line=.5)
    s.fill(K.Ribbon([a.p(17.4, -4.6), a.p(14.6, -2.6), a.p(13.8, 0), a.p(14.6, 2.6), a.p(17.4, 4.6)], [.25, .8, .95, .8, .25]).mask, HA, .84, line=.45)
    # 鎖と分銅が、箱の脇に垂れる
    for i, (x, yy) in enumerate(((24.0, 21.0), (25.0, 22.8), (25.6, 24.8), (25.8, 26.8))):
        s.fill((np.hypot(XX - x, YY - yy) < 1.05).astype(np.float32), KANE, .95 if i % 2 else .7, line=.2)
    s.fill((np.hypot(XX - 25.8, YY - 29.0) < 1.8).astype(np.float32), KANE, .72 - (XX - 25.8 + YY - 29) * .12, line=.5)
    # 笈
    for x in (9.4, 22.6):
        s.fill(K.poly([(x - 1.0, 14.6), (x + 1.0, 14.6), (x + 1.0, 31.4), (x - 1.0, 31.4)]), KI, .66 - (XX - x) * .2, line=.5)
    s.fill(K.poly([(8.6, 15.6), (23.4, 15.6), (23.4, 17.4), (8.6, 17.4)]), KI, .78 - (YY - 16.5) * .2, line=.5)
    box = K.poly([(9.8, 19.4), (22.2, 19.4), (22.2, 30.0), (9.8, 30.0)])
    s.fill(box, KI, .60 - (YY - 19.4) * .028 + .06 * (np.floor(YY / 3) % 2), line=.6, grain=.08)
    s.fill(K.poly([(8.8, 18.4), (23.2, 18.4), (22.4, 20.6), (9.6, 20.6)]), KI, .84 - (YY - 18.4) * .1, line=.5)
    for x in (9.4, 22.6):
        s.fill((np.hypot(XX - x, YY - 16.6) < 1.7).astype(np.float32), NAWA, .72 - (XX - x + YY - 16.6) * .1, line=.35)
    for i, col in enumerate(('#4a86d8', '#e0b038', '#d8568c', '#4cb478', '#9468d0', '#e07a34', '#e8eef8')):
        x = 10.9 + 1.72 * i
        s.fill(K.poly([(x, 21.8), (x + 1.25, 21.8), (x + 1.25, 26.6), (x, 26.6)]), ramp('#8a6a3c #d8b478 #f4dcac'), .62 - (YY - 21.8) * .04, line=.0, inside=True, thr=.4)
        s.dots([(int(x + .6), 22), (int(x + .6), 23)], col)
    return s.edge()


@item
def nanashi():
    # 短い直刀。地金は星の散る夜の水。柄の尻に七色の紐、白い一本だけが長い
    s = Sprite()
    a = ken(s, (4.2, 27.8), 27.4, 3.0, .15, 10.0, ramp('#1c1d26 #4a4d5c #8c92a6 #ccd2e2'), ramp('#0c1020 #26304e #5a6ea4 #a8baf0'), ramp('#93a2cc #d6def4 #f6f9ff #ffffff'), None, tw=2.5, guard=6.4, tsuba=R.DARKSTEEL, hab=R.STEEL, wave=.2, hi=0)
    s.dots([tuple(int(q) for q in a.p(u, v)) for u, v in ((14.5, -.7), (18, -.2), (21.5, -.8), (25.0, -.3))], '#f4f8ff')
    s.dots([tuple(int(q) for q in a.p(u, v)) for u, v in ((16.2, -.2), (23, -.1), (27.5, -.6))], '#8fa8f0')
    for q, c in enumerate(('#9fe0ff', '#ffd08a', '#ff9eb8', '#c8b6ff', '#ffa45c', '#a8e8b8')):
        x = 1 + q % 3
        s.dots([(x + (q > 2), 27 + q % 2 + (q > 2)), (x + (q > 2), 28 + q % 2 + (q > 2))], c)
    s.fill(K.Ribbon([(3.6, 28.2), (5.4, 30.0), (8.6, 30.6), (10.4, 29.4)], [.6, .55, .5, .4]).mask, ramp('#8c92a6 #dfe4f0 #ffffff #ffffff'), .8, thr=.3)
    return s.edge()


# ------------------------------------------------------------ 七星の果たし状
# 星の色（暗, 主, 明）。client/yasha/Hokuto の TINT と同じ並び
HOSHI = {
    'donrou': '#12303e #3e8fae #9fe0ff', 'komon': '#4a3010 #b8842e #ffd08a', 'rokuson': '#4a1424 #b84460 #ff9eb8', 'mongoku': '#2a2050 #7460bc #c8b6ff',
    'rentei': '#54200c #cc5a1e #ffa45c', 'mugoku': '#183c26 #4c9866 #a8e8b8', 'hagun': '#22242e #767c90 #f2f6ff',
}


# 夜叉ごとの一通。紙・胴の墨・紐の色と、封に結んだ品（七人の持ち物から一つ）
FUMI = {
    None: ('#8f7d63 #c9b995 #e9dfc4 #fbf6e6', '#17141e', '#2a2630 #5c5664 #a8a2ac', None),
    'donrou': ('#3b5262 #6f8fa0 #a9c4ce #dcebee', '#16303e', '#0f2638 #24587a #7fc4d8', 'tsuba'),
    'komon': ('#7a5524 #b98a45 #dfba78 #f6dfae', '#3a2410', '#4c351a #9a7440 #d9b983', 'kane'),
    'rokuson': ('#a08f93 #d8cbcc #f3ecea #ffffff', '#5a1020', '#6a0c1c #c8203a #ff7a86', 'ito'),
    'mongoku': ('#0d0b14 #1d1a2a #322c48 #514770', '#e6b84c', '#2a2050 #7460bc #c8b6ff', 'fude'),
    'rentei': ('#7c1f12 #c2401c #ec7a2c #ffc36a', '#3a0c0a', '#3a2a1c #8a6a44 #dcbc88', 'tama'),
    'mugoku': ('#1f3026 #3a5a44 #64866a #9ab694', '#0e1a14', '#1a1d22 #4a525c #a4b0ba', 'byou'),
    'hagun': ('#6d6a70 #b4b0b4 #e4e2e4 #ffffff', '#0c0c10', '#050507 #1c1c24 #4c4c5a', 'kogare'),
}


def letter(star=None):
    """細く折り畳んだ立て文。夜叉ごとに紙も紐も違い、封には、その人の持ち物がひとつ結んである。胴の七つ星のうち、名指した星だけが光る"""
    s = Sprite()
    i = list(HOSHI).index(star) if star else -1
    paper, ink, cord, charm = FUMI[star]
    P, C = ramp(paper), ramp(cord)
    c = ramp(HOSHI[star]) if star else C
    o = np.array([3.6, 27.2])
    e1, e2 = np.array([20.4, -20.4]), np.array([6.6, 6.6])

    def p(u, v):
        return tuple(o + e1 * u + e2 * (v - .5))

    def disc(a, r):
        return (np.hypot(XX - a[0], YY - a[1]) < r).astype(np.float32)
    M = np.linalg.inv(np.stack([e1, e2], 1))
    U = M[0, 0] * (XX - o[0]) + M[0, 1] * (YY - o[1])
    V = M[1, 0] * (XX - o[0]) + M[1, 1] * (YY - o[1]) + .5
    # 立て文: 斜めに巻き込んだ紙。巻き終わりの縁が端から端へ斜めに走り、上の端は折り返して帯に挟む
    back, body = K.poly([p(-.05, .30), p(.98, -.08), p(1.07, .62), p(.04, 1.06)]), K.poly([p(0, .04), p(1.04, .04), p(1.0, 1), p(-.04, 1)])
    if star == 'hagun':
        # 端から焦げて、もう短い
        left = (U > .16 + .22 * K.noise(2.2, 5, 2)).astype(np.float32)
        back, body = K.both(back, left), K.both(body, left)
    s.fill(back, P, .34)
    s.fill(body, P, .90 - .16 * V + (K.noise(2.4, 11, 2) - .5) * .10, clean=False)
    edge = .16 + .30 * U
    s.fill(K.both(body, (V < edge).astype(np.float32)), P, .66, inside=True, thr=.5)
    s.fill(K.both(body, (np.abs(V - edge) < .055).astype(np.float32)), P, .24, inside=True, thr=.4)
    if star == 'hagun':
        s.fill(K.both(body, (U < .34 + .10 * K.noise(2.0, 9, 2)).astype(np.float32)), ramp('#050507 #1a1412 #5a2a14 #d8662a'), .15 + 1.2 * np.clip(U - .30, 0, .2), inside=True, thr=.5)
    if star == 'donrou':
        # 雨の染み
        for n, (u, v) in enumerate(((.14, .50), (.30, .82), (.44, .44), (.60, .76))):
            a = p(u, v)
            s.fill(K.both(body, K.Ribbon([(a[0], a[1] - 1.8), (a[0], a[1] + 1.8)], [.5, .5]).mask), P, .30, inside=True, thr=.35)
    if star == 'mugoku':
        # 鉄の帯が二本、鋲で留めてある
        for u in (.16, .46):
            s.fill(K.both(body, (np.abs(U - u) < .045).astype(np.float32)), R.DARKSTEEL, .72 - .3 * V, inside=True, thr=.4)
            for v in (.30, .78):
                s.dots([tuple(int(q) for q in p(u, v))], '#dfe8ee')
    if star == 'rokuson':
        # 赤い糸が、胴をぐるぐると巻く
        for u in (.06, .18, .30, .42, .54, .66):
            s.fill(K.both(body, (np.abs(U - u - .16 * (V - .5)) < .016).astype(np.float32)), C, .60, inside=True, thr=.35)
    # 胴に走る七つの星。黒い紙には金泥で打つ
    q = [(.585, .52), (.61, .86), (.50, .90), (.47, .62), (.36, .56), (.25, .50), (.13, .66)]
    for n, x in enumerate(q):
        a = p(*x)
        if star == 'hagun' and x[0] < .4:
            # 焼け落ちた先の星。名は封にだけ残る
            continue
        if n == i:
            s.fill(disc(a, 1.7), c, .75, inside=True, thr=.4)
            s.dots([(int(a[0]), int(a[1]))], '#ffffff')
        else:
            s.dots([(int(a[0]), int(a[1]))], ink)
    # 紐
    for u in (.775, .83):
        s.fill(K.both(body, (np.abs(U - u) < .024).astype(np.float32)), C, .78 - .3 * V, inside=True, thr=.35)
    a = p(.80, .52)

    def tail(*d, w=.9):
        r = K.Ribbon([a, (a[0] + d[0] * .55 + .5, a[1] + d[1] * .55 - .4), (a[0] + d[0], a[1] + d[1])], [w, w, w * .55])
        s.fill(r.mask, C, .80, line=.5)
    if charm != 'kogare':
        tail(4.6, .6)
        tail(1.2, 5.2)
    m = (a[0] + 2.6, a[1] + 5.4)
    if charm == 'tsuba':
        s.fill(K.both(disc(m, 3.7), 1 - disc(m, 1.35)), R.DARKSTEEL, .62 - (XX - m[0] + YY - m[1]) * .09, line=.6)
    elif charm == 'kane':
        g = K.poly([(m[0] - 1.5, m[1] - 3.8), (m[0] + 1.5, m[1] - 3.8), (m[0] + 2.7, m[1] + 3.2), (m[0] - 2.7, m[1] + 3.2)])
        s.fill(g, ramp('#16302a #2f6a58 #6fae90 #cfe8c8'), .60 - (XX - m[0]) * .13, line=.6)
        s.fill(K.both(g, (np.abs(YY - m[1] - 1.6) < .6).astype(np.float32)), ramp('#16302a #2f6a58 #6fae90 #cfe8c8'), .18, inside=True, thr=.4)
    elif charm == 'ito':
        s.fill(disc(m, 2.8), ramp('#6a4410 #b8862a #f0cc62 #fff4c0'), .66 - (XX - m[0] + YY - m[1]) * .10, line=.6)
        s.fill(K.both(disc(m, 2.8), (np.abs(YY - m[1] - .9) < .5).astype(np.float32)), ramp('#3a2408 #6a4410'), .2, inside=True, thr=.4)
    elif charm == 'fude':
        r = K.Ribbon([(m[0] + 1.6, m[1] - 5.0), (m[0] + .4, m[1] + 1.4)], [1.15, 1.15])
        s.fill(r.mask, ramp('#3a2408 #8a5c20 #d8a24a #ffe6a0'), .66, line=.6)
        r = K.Ribbon([(m[0] + .4, m[1] + 1.4), (m[0] - .4, m[1] + 6.0)], [1.9, .3])
        s.fill(r.mask, ramp('#0a0812 #2a2438 #b8aeb0 #f4eee0'), np.clip(1 - (YY - m[1] - 1.0) / 4.0, 0, 1), line=.6)
    elif charm == 'tama':
        s.fill(disc(m, 3.4), ramp('#3a1c10 #7a4420 #c88a44 #f4cf8c'), .66 - (XX - m[0] + YY - m[1]) * .10, line=.6)
        s.fill(K.both(disc(m, 3.4), (np.abs(XX - m[0] - .4 * (YY - m[1])) < .8).astype(np.float32)), ramp('#a81c1c #e8402a #ff9a50'), .55, inside=True, thr=.4)
        s.dots([(int(m[0] + 3), int(m[1] - 4)), (int(m[0] + 4), int(m[1] - 5))], '#fff3b0')
    elif charm == 'byou':
        s.fill(K.poly([(m[0] - 2.9, m[1] - 2.6), (m[0] + 2.9, m[1] - 2.6), (m[0] + 2.9, m[1] + 2.8), (m[0] - 2.9, m[1] + 2.8)]), R.DARKSTEEL, .70 - (XX - m[0] + YY - m[1]) * .07, line=.6)
        s.dots([(int(m[0] - 1.5), int(m[1] - 1.2)), (int(m[0] + 1.6), int(m[1] - 1.2)), (int(m[0] - 1.5), int(m[1] + 1.7)), (int(m[0] + 1.6), int(m[1] + 1.7))], '#e8f0f4')
    if charm == 'kogare':
        s.fill(disc(a, 2.7), ramp('#050507 #16161e #3a3a48 #8a8a9c'), .62 - (XX - a[0] + YY - a[1]) * .08, line=.6)
        s.dots([(int(a[0]), int(a[1]))], '#f2f6ff')
    else:
        s.fill(disc(a, 1.7), R.SHU, .70 - (XX - a[0] + YY - a[1]) * .08, line=.6)
    return s.edge()


ITEMS['hatashijou'] = letter
for _h in HOSHI:
    ITEMS['hatashijou_' + _h] = (lambda h: lambda: letter(h))(_h)
