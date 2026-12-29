"""忍者物の定番の型（5系統に4つずつ）。それぞれ、その術の道具ひとつを大きく。"""
import os

from nkicon import *
from nkicon.more_1 import *

INK = '#120c0c'
KAKI = ramp('#2e1608 #6e2a0c #b0501a #dc7e2a #f4b050 #fde6a0')
KE = ramp('#1a100c #3e281a #6c472c #9a6c44 #c89c68 #ecd0a0')
KEMURI = ramp('#6a6258 #978c7c #bdb29e #dcd2be #f2ebdb #fffdf6')


def ha(l, c, ang, L, w, rmp=KAKI, holes=()):
    """柿の葉: 丸く張って、先だけ尖る。中肋と側脈"""
    a = np.radians(ang)
    d, n = np.array((np.cos(a), np.sin(a))), np.array((-np.sin(a), np.cos(a)))
    t = np.linspace(0, 1, 15)
    wd = np.interp(t, (0, .15, .42, .7, .9, 1), (.06, .66, 1, .74, .26, 0)) * w / 2
    P0 = np.array(c) - d * L / 2
    e = [P0 + d * L * x + n * y for x, y in zip(t, wd)] + [P0 + d * L * x - n * y for x, y in zip(t[::-1], wd[::-1])]
    m = blob([tuple(p) for p in e])
    for x, y, r in holes:
        m = cut(m, disc(tuple(P0 + d * L * x + n * w * y), r))
    u = ((XX - P0[0]) * d[0] + (YY - P0[1]) * d[1]) / L
    v = ((XX - P0[0]) * n[0] + (YY - P0[1]) * n[1]) / (w / 2)
    vein = ((u * 5.4 - np.abs(v) ** 1.3 * 1.1) % 1) < .13
    tone = .56 + .16 * np.sign(-v) * .5 - .20 * np.abs(v) ** 2 + np.where(vein, .20, 0) + .10 * (noise(9, 4) - .5)
    l.fill(m, rmp, np.clip(np.where(np.abs(v) < .07, .95, tone), 0, 1), line=1.1, ink=INK)
    l.fill(line_([tuple(P0 - d * L * .22 + n * 1.2), tuple(P0 + d * 1.5)], [2.2, 1.6]), KE, .4, line=.8, ink=INK)


def shift_(m, dx, dy):
    """形を (dx, dy) 升だけずらす。縁の光を切り出すのに使う"""
    k = m.shape[0] / 64
    return np.roll(m, (int(round(dy * k)), int(round(dx * k))), (0, 1))


@icon('ninpo/henge')
def henge():
    ic = Icon(ink('ninpo', 5, (30, 22), 'wash', -40, power=1.2))
    k = Layer()
    smoke(k, [(12, 46, 11), (52, 47, 12), (32, 54, 13), (10, 30, 7), (55, 31, 8)], KEMURI, line=.7, ink='#5a5248', seed=4)
    ic.put(k)
    l = Layer()
    # 煙から出た狸の顔（隈取り・丸い耳・黒い鼻）
    for x in (17, 47):
        e = disc((x, 24), 7.4)
        l.fill(e, KE, inflate(e, 5) * .7, line=1.1, ink=INK)
        l.fill(disc((x, 25), 4), KE, .10)
    f = blob([(32, 18), (46, 22), (53, 36), (47, 47), (32, 52), (17, 47), (11, 36), (18, 22)])
    l.fill(f, KE, np.clip(inflate(f, 13) * .75 + .22, 0, 1), line=1.2, ink=INK)
    l.fill(blob([(32, 31), (40, 40), (38, 48), (32, 50), (26, 48), (24, 40)]), KEMURI, .82)
    for s in (-1, 1):
        l.fill(blob([(32 + s * 5, 32), (32 + s * 13, 30), (32 + s * 18, 38), (32 + s * 13, 43), (32 + s * 7, 39)]), KE, .06)
        l.fill(oval((32 + s * 10.5, 36.2), 3.6, 3.4), KEMURI, .95)
        l.fill(disc((32 + s * 10, 36.6), 2.1), KE, .0)
        l.fill(disc((32 + s * 10 - .8, 35.6), .8), KEMURI, 1)
    l.fill(oval((32, 41), 3.4, 2.4), KE, .02)
    l.fill(oval((31, 40.2), 1.1, .6), KEMURI, .7)
    l.outline(INK, 1.1)
    ic.put(l, shadow=.35)
    h = Layer()
    ha(h, (33, 16), 12, 34, 21, holes=((.66, -.24, 1.7), (.34, .26, 1.3)))
    h.outline(INK, 1.2)
    ic.put(h, shadow=.4)
    ic.sparks([(54, 14, 2), (9, 16, 1)], '#ffffff', '#ffd890')
    return ic


SHU = ramp('#4a120a #82261a #b8402a #de6a48 #f4a884 #fde6d4')
AIIRO = ramp('#0c1630 #1c3468 #34609c #5c90c0 #a0c4dc #e6f2f6')
KOKU = ramp('#120a0a #2a1814 #4a2c20 #74503a #a47c5c #dcb890')
TSUGE = ramp('#4a2a10 #7a4c20 #a87438 #d0a058 #ecc988 #fff2cc')


def hito(l, x, y, k, rmp, line=1.0):
    """右へ駆ける忍びの影絵: 前のめりの胴、後ろへ伸ばした両腕、なびく鉢巻、大きな歩幅"""
    P = lambda *q: [(x + a * k, y + b * k) for a, b in q]
    l.fill(line_(P((-1.5, -4.5), (-6, -5.5), (-10, -8.5)), [2.0 * k, 1.7 * k, 1.1 * k]), rmp, .22, line=line, ink=INK)
    l.fill(line_(P((-2.5, 2), (-6.5, 5.5), (-11, 3.5)), [2.8 * k, 2.2 * k, 1.3 * k]), rmp, .24, line=line, ink=INK)
    l.fill(line_(P((3.6, -6.5), (-2.4, 2)), [4.8 * k, 3.6 * k]), rmp, .46, line=line, ink=INK)
    l.fill(line_(P((-2, 2), (4.6, 3.4), (5.6, 8.6)), [3.2 * k, 2.5 * k, 1.6 * k]), rmp, .52, line=line, ink=INK)
    l.fill(line_(P((1.6, -6.4), (-3.4, -4.2), (-8.4, -4.6)), [2.2 * k, 1.9 * k, 1.1 * k]), rmp, .62, line=line, ink=INK)
    l.fill(line_(P((4, -11.4), (-2.6, -13.4), (-7, -11.8)), [1.5 * k, 1.1 * k, .4 * k]), rmp, .95)
    l.fill(disc((x + 6.0 * k, y - 10.6 * k), 3.0 * k), rmp, .50, line=line, ink=INK)
    l.fill(line_(P((3.4, -11.6), (8.8, -11.2)), [1.1 * k, 1.0 * k]), rmp, .97)


@icon('ninpo/nezumizan')
def nezumizan():
    ic = Icon(ink('ninpo', 11, (32, 26), 'wash', 20, power=1.1))
    # 大算盤: 弾かれた玉が、右へゆくほど倍になる
    s = Layer()
    for i in range(5):
        x = 13.5 + i * 9.2
        s.fill(line_([(x, 8), (x, 33)], [1.3, 1.3]), TSUGE, .62, line=.6, ink=INK)
        for j in range((0, 1, 2, 3, 4)[i] or 1):
            y = 29.2 - j * 5.2
            b = blob([(x - 4.4, y), (x - 1.6, y - 2.4), (x + 1.6, y - 2.4), (x + 4.4, y), (x + 1.6, y + 2.4), (x - 1.6, y + 2.4)])
            s.fill(b, SHU, np.clip(.62 - (YY - y) * .13 - (XX - x) * .03, 0, 1), line=.8, ink=INK)
    for y in (6.4, 34.6):
        s.fill(line_([(6, y), (58, y)], [4.4, 4.4]), KOKU, np.clip(.55 - (YY - y) * .14, 0, 1), line=1, ink=INK)
    for x in (6.8, 57.2):
        s.fill(line_([(x, 6), (x, 35)], [3.6, 3.6]), KOKU, .5, line=1, ink=INK)
        for y in (6.4, 34.6):
            s.fill(disc((x, y), 2.6), TSUGE, .8, line=.8, ink=INK)
    s.outline(INK, 1.2)
    ic.put(s, shadow=.35)
    # 版ずれの三人: 朱、藍、そして墨の本人
    a = Layer()
    hito(a, 14, 50, .95, AIIRO)
    hito(a, 52, 50, .95, SHU)
    a.outline(INK, 1)
    ic.put(a, shadow=.3)
    h = Layer()
    hito(h, 33, 49, 1.45, ramp('#0c0a0a #2a2428 #4a424c #746a78 #b0a8b4 #f8f2ea'))
    h.outline('#f4ead4', 1)
    h.outline(INK, 1)
    ic.put(h, shadow=.45)
    return ic


IGUSA = ramp('#33361a #585c28 #858a42 #b0b060 #d6d28c #f4eec4')
KON = ramp('#0a1022 #182446 #2a3e70 #4a68a4 #8caad0 #dce8f4')


@icon('ninpo/tatamigaeshi')
def tatamigaeshi():
    ic = Icon(ink('ninpo', 13, (34, 30), 'wash', -10, power=1.1))
    # 奥の一枚と、手前へしなって立つ一枚
    for ox, oy, k, t0 in ((13, -4, .82, -.14), (-3, 2, 1.0, 0)):
        l = Layer()
        P = lambda x, y: (32 + ox + (x * 1.0 + (1 - y) * 5) * k, 58 + oy - (y * 48 + x * .16) * k)
        q = [P(-14, 0), P(-14, 1), P(14, 1), P(14, 0)]
        l.fill(poly([P(14, 0), P(14, 1), P(17.4, .97), P(17.4, .02)]), ramp('#2a2010 #4c3a1c #7a6030 #a88a4c #d0b478 #ecdcac'), .4 + t0, line=1, ink=INK)
        m = poly(q)
        l.fill(m, IGUSA, np.clip(.60 + t0 + .11 * np.sign(np.sin(YY * 1.9)) + .10 * (noise(7, 3) - .5) + (32 - XX) * .006, 0, 1), line=1.2, ink=INK)
        for a, b in ((-14, -10), (10, 14)):
            l.fill(poly([P(a, 0), P(a, 1), P(b, 1), P(b, 0)]), KON, np.clip(.44 + t0 + .22 * ((YY * .5).astype(int) % 3 == 0), 0, 1), line=.8, ink=INK)
        l.outline(INK, 1.2)
        ic.put(l, shadow=.4)
    # 刺さった矢
    a = Layer()
    a.fill(line_([(4, 17), (25, 27)], [1.7, 1.7]), TSUGE, .75, line=1, ink=INK)
    for d in (-1, 1):
        a.fill(blob([(3, 16.6), (12, 20.8), (10.6 - d * 1.4, 20.6 + d * 4.6), (1.4 - d * 1.2, 16.4 + d * 4.4)]), KEMURI, .8 if d < 0 else .55, line=.9, ink=INK)
    a.outline(INK, 1)
    ic.put(a, shadow=.4)
    b = Layer()
    smoke(b, [(9, 58, 7), (22, 60, 6), (47, 60, 8), (59, 57, 6)], KEMURI, line=.7, ink='#5a5248', seed=9)
    ic.put(b)
    ic.sparks([(28, 24, 2), (31, 32, 1)], '#fffbe0', '#e8dc9c')
    return ic


KAZE = ramp('#2c4650 #4a7278 #7eaca4 #b4d6c2 #e0f0da #fcfff4')


@icon('taijutsu/izunaotoshi')
def izunaotoshi():
    """逆さに落ちる二人と、巻きつく管狐"""
    ic = Icon(ink('taijutsu', 17, (32, 34), 'wash', 80, power=1.2))
    def maki(l, a, b, front):
        t = np.linspace(a, b, 26)
        r = 24 - 13 * t
        x, y = 32 + r * np.cos(t * 11.5 + .5), 6 + 46 * t
        l.fill(line_(list(zip(x, y + 4 * np.sin(t * 11.5 + .5))), list(np.interp(t, (0, .2, .8, 1), (1.0, 3.4, 4.4, 3.8)))), KAZE, .74 if front else .34, line=1, ink=INK)
    b = Layer()
    maki(b, .02, .27, False)
    maki(b, .62, .86, False)
    ic.put(b, shadow=.3)
    l = Layer()
    n = ramp('#0c0a0a #2a2428 #4a424c #746a78 #b0a8b4 #f8f2ea')
    # 落とされる者（朱）と、背から抱える者（墨）
    l.fill(line_([(38, 12), (36, 24), (34, 38)], [3.4, 5.6, 6.4]), SHU, .46, line=1.1, ink=INK)
    l.fill(line_([(40, 4), (39, 13)], [2.2, 3.0]), SHU, .32, line=1, ink=INK)
    l.fill(disc((34, 46.4), 5.4), SHU, .58, line=1.1, ink=INK)
    l.fill(line_([(26, 10), (25, 22), (26, 34)], [3.4, 5.4, 5.8]), n, .42, line=1.1, ink=INK)
    l.fill(line_([(22, 4), (25.6, 11)], [2.0, 3.0]), n, .3, line=1, ink=INK)
    l.fill(line_([(26, 32), (33, 35), (39, 31)], [2.8, 2.6, 2.2]), n, .62, line=1, ink=INK)
    l.fill(disc((25.4, 42), 4.8), n, .5, line=1.1, ink=INK)
    l.fill(line_([(21.4, 40.6), (29.4, 41.4)], [1.6, 1.6]), n, .97)
    l.outline(INK, 1.2)
    ic.put(l, shadow=.45)
    f = Layer()
    maki(f, .27, .55, True)
    # 先頭の一匹の顔
    hx, hy = 47, 37
    f.fill(poly([(hx - 5, hy - 5), (hx + 5, hy - 5), (hx + 6, hy + 2), (hx + 1.5, hy + 12), (hx - 2, hy + 12), (hx - 6, hy + 2)]), KAZE, np.clip(.86 - (XX - hx) * .03, 0, 1), line=1, ink=INK)
    for d in (-1, 1):
        f.fill(poly([(hx + d * 2, hy - 4), (hx + d * 9, hy - 9), (hx + d * 6, hy + 1)]), KAZE, .55, line=1, ink=INK)
        f.fill(line_([(hx + d * 1.8, hy + 3.4), (hx + d * 4, hy + 1.6)], [1.5, 1.2]), KE, 0)
    f.fill(disc((hx - .2, hy + 11), 1.3), KE, 0)
    f.outline(INK, 1)
    ic.put(f, shadow=.35)
    g = Layer()
    for x, h in ((8, 6), (17, 4), (52, 5), (59, 7)):
        g.fill(poly([(x - 4, 64), (x - 1, 64 - h), (x + 4, 64)]), KOKU, .55, line=1, ink=INK)
    ic.put(g)
    return ic


def _kasumi(l, bands, rmp, tone=.80):
    """すやり霞。(x0, x1, y, 太さ)"""
    for x0, x1, y, w in bands:
        l.fill(line_([(x0, y), (x1, y)], [w, w]), rmp, np.clip(tone - (YY - y) * .05, 0, 1), line=1, ink=INK)


def _matu(l, x, y, h, k=1.0):
    n = ramp('#0c1a16 #1c382a #34603e #6a9054 #b4c47a')
    l.fill(line_([(x, y), (x + h * .06, y - h * .6)], [h * .09, h * .05]), ramp('#1a100c #4a3022 #7e5a3c'), .5, line=.8, ink=INK)
    for q, w in ((.42, .34), (.66, .27), (.88, .18)):
        l.fill(oval((x + (.08 if q == .66 else -.05) * h, y - h * q), h * w * k, h * .105), n, np.clip(.62 - (YY - (y - h * q)) * .07, 0, 1), line=.8, ink=INK)


WARAJI = ramp('#1c1208 #4e3a1c #8a6c38 #b8984e #e4cc88 #fbf0c4')


@icon('taijutsu/daidara')
def daidara():
    """雲を抜ける巨人が、松林をまたぐ。手前に下りてくる大きな草鞋"""
    ic = Icon(ink('taijutsu', 41, (34, 22), 'wash', -70, power=1.1))
    koke = ramp('#10140c #26301c #44522e #76803e #b0ac5c #e6dc98')
    hada = ramp('#1e100c #54301e #925e3c #c8926a #f0c89c')
    b = Layer()
    # 奥の脚と、蓑をまとった胴。上へ行くほど小さい
    b.fill(poly([(23, 30), (32, 30), (30, 58), (17, 58)]), hada, np.clip(.52 - (XX - 22) * .03, 0, 1), line=1.1, ink=INK)
    for y in (45, 49, 53):
        b.fill(line_([(18, y + 1), (31, y)], [2.0, 2.0]), WARAJI, .62, line=.8, ink=INK)
    b.fill(poly([(21, 13), (43, 13), (51, 35), (45, 33), (43, 38), (38, 34), (34, 39), (29, 35), (24, 39), (21, 34), (14, 37)]), WARAJI, np.clip(.60 - (YY - 14) * .013 + .13 * (((XX - 32) * (1.4 - YY * .016)) % 3.4 < 1.2), 0, 1), line=1.2, ink=INK)
    b.fill(poly([(21, 13), (43, 13), (46, 20), (38, 18), (33, 21), (26, 18), (18, 21)]), koke, np.clip(.66 - (YY - 13) * .03, 0, 1), line=.9, ink=INK)
    b.fill(disc((32, 8.6), 5.2), hada, np.clip(.66 - (XX - 30) * .05, 0, 1), line=1.1, ink=INK)
    b.fill(poly([(26.4, 8), (27, 3.4), (32, 1.6), (37, 3.4), (37.6, 8), (34, 5.8), (30, 5.8)]), KOKU, .4, line=.8, ink=INK)
    _matu(b, 21, 14, 12)
    b.fill(poly([(38, 13), (47, 13), (46, 9.4), (39, 9.4)]), ramp('#2a1a10 #7a5636 #c89c64'), .55, line=.8, ink=INK)
    b.fill(poly([(36.4, 10), (42.5, 4.6), (48.6, 10)]), WARAJI, .72, line=.9, ink=INK)
    b.outline(INK, 1.1)
    ic.put(b, shadow=.4)
    g = Layer()
    _kasumi(g, ((2, 24, 24, 5.0), (8, 30, 28.6, 4.2), (44, 62, 17.5, 4.4), (50, 63, 21.6, 3.6)), ramp('#6e8a90 #a8bcb4 #e0dcc4 #fff8e4'), .78)
    ic.put(g, shadow=.25)
    # 手前の脚: 画面へせり出す草鞋の裏
    f = Layer()
    f.fill(poly([(35, 32), (45, 32), (54, 45), (40, 48)]), hada, np.clip(.62 - (XX - 40) * .02, 0, 1), line=1.2, ink=INK)
    for q in (0, .5, 1):
        f.fill(line_([(36.6 + 3 * q, 36.5 + 6 * q), (48 + 4.4 * q, 35 + 6 * q)], [2.2, 2.2]), WARAJI, .66, line=.8, ink=INK)
    sole = oval((46.5, 51.5), 14.5, 7.6, 12)
    f.fill(sole, WARAJI, np.clip(.60 + .16 * (((XX + YY * .3) % 3.2) < 1.3) - (YY - 50) * .02, 0, 1), line=1.4, ink=INK)
    f.fill(line_(arc((46.5, 51.5), 12.0, 0, 360, ry=5.4, rot=12), [1.3] * 40), WARAJI, .28)
    f.outline(INK, 1.3)
    ic.put(f, shadow=.55)
    k = Layer()
    for x, y, h in ((6, 62, 15), (15, 64, 12), (25, 63.5, 9), (60, 64, 9)):
        _matu(k, x, y, h, 1.1)
    k.outline(INK, .9)
    ic.put(k, shadow=.3)
    return ic


@icon('fuuin/senmaitsudzuri')
def senmaitsudzuri():
    """螺旋に巻き上がる札の帯。下から火が回り、天辺へ燃え上がる"""
    ic = Icon(ink('fuuin', 23, (32, 38), 'wash', 84, power=1.2))
    kami = ramp('#3a2414 #8a6a44 #c8ac7c #e8d6ae #f8ecce #fffaea')
    hi = ramp('#4a0e10 #a82818 #e0561e #f8923a #ffd070 #fff4c8')
    sumi = ramp('#120c0c #1c1414 #2a2020 #3a2c2c #4c3c3a #6a5852')
    kai, N = 2.35, 21

    def fuda(l, t):
        a = t * kai * 2 * np.pi + 2.9
        x, y, f = 32 + 19 * np.cos(a), 54 - 41 * t, np.sin(a)
        w, h, k = 1.4 + 3.6 * abs(f), 7.2, 1.4 * np.cos(a)
        yaku = t < .30
        q = lambda u, v: (x + u * w, y + v * h + k * u)
        l.fill(poly([q(-1, -1), q(1, -1), q(1, 1), q(-1, 1)]), hi if yaku else kami, (np.clip(.92 - (y + h - YY) * .045, 0, 1) if yaku else .80 if f > 0 else .26), line=1, ink=INK)
        if f > .4 and not yaku:
            l.fill(poly([q(-.45, -.80), q(.45, -.80), q(.45, -.42), q(-.45, -.42)]), SHU, .46)
            l.fill(line_([q(-.62, -.08), q(.62, -.16), q(-.40, .22), q(.62, .24), q(-.55, .62)], [1.5, 1.2, 1.3, 1.5, .9]), sumi, .2)
    b, f = Layer(), Layer()
    for i in range(N):
        t = i / (N - 1)
        fuda(f if np.sin(t * kai * 2 * np.pi + 2.9) > 0 else b, t)
    b.outline(INK, 1)
    ic.put(b, shadow=.3)
    m = Layer()
    m.fill(blob([(20, 62), (17, 50), (23, 41), (25, 30), (30, 36), (33, 17), (38, 33), (43, 30), (43, 42), (48, 50), (44, 62)]), hi, np.clip((YY - 14) / 50, .12, 1), line=1.2, ink=INK)
    m.fill(blob([(26, 62), (26, 50), (32, 37), (37, 50), (38, 62)]), hi, .98)
    ic.glow(m.hi, '#ff8a30', 8, .55)
    ic.put(m)
    f.outline(INK, 1.2)
    ic.put(f, shadow=.4)
    return ic


@icon('doujutsu/nemurineko')
def nemurineko():
    """丸くなった三毛の木彫り。大あくびと牡丹"""
    ic = Icon(ink('doujutsu', 31, (32, 36), 'wash', 80, power=1.2))
    gohun = ramp('#5a4e46 #a89a88 #d8ccb4 #efe6d2 #fbf5e6 #fffdf4')
    beni = ramp('#4a1a0c #8e4218 #c06a2c #e09a54 #f0bc80 #fbe0b8')
    kuro = ramp('#0e0c10 #201c22 #38323a #544c58 #787080 #a8a0b0')
    momo = ramp('#4a1428 #8e2c4c #c4527a #e888a4 #f8bcc8 #ffe6ea')
    ha = ramp('#12261c #204232 #3a6a4c #64966a #9cc08c #d0e2b0')
    ki = ramp('#24140a #4a2c16 #7c5230 #ac7c4a #d4a870 #f0d4a0')
    l = Layer()
    l.fill(blob([(5, 55), (16, 50), (32, 52), (49, 50), (60, 55), (50, 61), (32, 62), (14, 61)]), ki, np.clip(.62 - (YY - 50) * .03, 0, 1), line=1.2, ink=INK)
    # 胴
    l.fill(blob([(14, 50), (12, 38), (20, 26), (34, 21), (49, 26), (56, 38), (54, 51), (34, 55)]), gohun, np.clip(.86 - (YY - 22) * .012, 0, 1), line=1.3, ink=INK)
    l.fill(blob([(36, 21.6), (48, 25.6), (55, 35), (50, 42), (41, 36)]), beni, np.clip(.72 - (YY - 22) * .012, 0, 1))
    l.fill(blob([(50, 40), (55.4, 40), (54, 51), (45, 53), (44, 46)]), kuro, .55)
    # 尾
    l.fill(line_([(56, 47), (52, 55), (40, 57), (30, 56)], [3.6, 3.8, 3.4, 2.4]), kuro, .62, line=1.2, ink=INK)
    l.outline(INK, 1.2)
    ic.put(l, shadow=.4)
    # 顔: 天を向いた大あくび
    f = Layer()
    f.fill(poly([(11, 31), (9, 17), (20, 24)]), kuro, .5, line=1.1, ink=INK)
    f.fill(poly([(29, 22), (37, 13), (37, 28)]), beni, .6, line=1.1, ink=INK)
    f.fill(poly([(12.4, 28), (11.4, 20.6), (17, 24.6)]), momo, .55)
    f.fill(blob([(9, 38), (11, 27), (22, 21), (34, 25), (38, 36), (34, 49), (22, 54), (12, 49)]), gohun, np.clip(.92 - (YY - 22) * .010, 0, 1), line=1.3, ink=INK)
    f.fill(blob([(10, 36), (12, 27), (19, 23), (20, 30), (15, 36)]), kuro, .56)
    # 閉じた目
    f.fill(line_([(13, 33.6), (16, 31.4), (19.6, 33.4)], [1.4, 1.9, 1.2]), kuro, .1)
    f.fill(line_([(27.4, 32.6), (31, 30.8), (34, 33.4)], [1.4, 1.9, 1.2]), kuro, .1)
    f.fill(blob([(16, 40), (23.6, 37), (31.4, 39.6), (30, 48), (23.6, 51.4), (17.6, 48.4)]), momo, .10, line=1, ink=INK)
    f.fill(blob([(19, 46.6), (23.6, 43.6), (28.6, 46.2), (26.6, 49.8), (21, 50)]), momo, .62)
    f.fill(poly([(18.6, 39.4), (21.4, 38.6), (20.4, 43.4)]), gohun, .98)
    f.fill(poly([(26, 38.4), (29, 39.2), (27.2, 43.2)]), gohun, .98)
    f.fill(poly([(21.6, 34.8), (25.6, 34.8), (23.6, 37.4)]), momo, .5)
    f.outline(INK, 1.2)
    ic.put(f, shadow=.4)
    # 牡丹
    b = Layer()
    b.fill(line_([(44, 54), (54, 50), (61, 53)], [1.6, 3.6, .8]), ha, .62, line=1, ink=INK)
    for i, (x, y, r) in enumerate(((49, 52, 4.2), (57, 51, 4.2), (50, 45.6, 4.2), (57, 45, 4.0), (53.4, 49, 4.0))):
        b.fill(disc((x, y), r), momo, np.clip((.55, .5, .7, .66, .86)[i] - (YY - y) * .04, 0, 1), line=1, ink=INK)
    b.fill(disc((53.4, 48.6), 1.4), KE, 0)
    b.outline(INK, 1)
    ic.put(b, shadow=.35)
    return ic


@icon('kuchiyose/shouryouuma')
def shouryouuma():
    """割り箸の脚の胡瓜の馬。黄色い花をくわえ、背に小さな旗指物。うしろは迎え火の夕焼け"""
    ic = Icon(ink('kuchiyose', 37, (32, 34), 'wash', 80, power=1.2))
    yuu = ramp('#3a1420 #7c2c2c #c4582e #ee9440 #fcc870 #fff0b8')
    mi = ramp('#0a2012 #174222 #2c6a30 #56943e #94c25a #d8ee9c')
    hana = ramp('#7a4a0c #c08418 #f0b82c #fcdc5c #fff0a0 #fffce0')
    hasi = ramp('#3e2814 #7a5630 #b48a54 #dcb87e #f2d8a6 #fff2d0')
    nawa = ramp('#4a3416 #7e5e2c #b48c4a #dcb872 #f2dca0 #fff6d4')
    hata = ramp('#141c34 #26406a #4c78a4 #8cb4cc #c8e2e6 #f8fffa')
    # 夕日
    s_ = Layer()
    s_.fill(disc((36, 31), 21), yuu, np.clip(.94 - (YY - 12) * .020, 0, 1))
    for y, x0, x1 in ((33, 13, 30), (39, 40, 58), (45, 15, 33)):
        s_.fill(line_([(x0, y), ((x0 + x1) / 2, y - .8), (x1, y)], [.4, 1.5, .4]), yuu, .22)
    ic.put(s_, shadow=0)
    ic.glow(disc((36, 31), 21), '#f8a850', 6, .5)
    l = Layer()
    # 脚
    for (x0, y0), (x1, y1), v in (((26, 42), (22, 59), .46), ((46, 41), (50, 58), .46), ((20, 42), (13, 58), .74), ((40, 43), (40, 60), .74)):
        l.fill(line_([(x0, y0), (x1, y1)], [3.0, 2.6]), hasi, v, line=1.1, ink=INK)
        l.fill(line_([((x0 + x1 * 2) / 3 - 1.4, (y0 + y1 * 2) / 3), ((x0 + x1 * 2) / 3 + 1.4, (y0 + y1 * 2) / 3 + .4)], [2.0, 2.0]), ramp('#5a1014 #9c1e20 #d23c30 #ee6c50 #f8a084 #fcd4c0'), .55)
    # 尾: 枯れた蔓
    l.fill(line_([(12, 34), (6, 35), (4, 43), (6, 50)], [1.4, 2.6, 2.4, .8]), nawa, .28, line=1, ink=INK)
    # 旗
    l.fill(line_([(25, 32), (22, 8)], [1.6, 1.4]), hasi, .6, line=1, ink=INK)
    l.fill(poly([(22, 8), (9, 10.5), (12.4, 15), (10.4, 21.6), (23.4, 20)]), hata, np.clip(.9 - (XX - 9) * -.004 - (YY - 8) * .03, 0, 1), line=1.1, ink=INK)
    l.fill(line_([(12, 13.6), (22.6, 12)], [1.2, 1.2]), hata, .22)
    # 胴と首と頭: 反った一本の胡瓜
    kei = line_([(10, 36), (20, 39), (33, 39), (42, 34), (46, 25), (51, 19), (59, 21)], [7, 12.5, 14, 13.5, 11, 9.6, 6])
    l.fill(kei, mi, np.clip(.78 - (YY - 14) * .020 + .10 * np.sin((YY * .9 - XX * .25) * 1.5), 0, 1), line=1.4, ink=INK)
    l.fill(line_([(14, 34.4), (26, 35.6), (36, 33.4), (42, 26), (48, 17.6)], [.6, 2.0, 2.2, 1.8, .6]), mi, .92)
    for x, y in ((17, 40.4), (24, 42.4), (31, 42), (38, 39), (30, 38.4), (22, 38.2), (44, 31), (47.6, 25)):
        l.fill(disc((x, y), 1.0), mi, .98)
    # 耳と鬣の蔓
    l.fill(poly([(46.6, 16.4), (45, 7.6), (51.2, 14.4)]), mi, .62, line=1.1, ink=INK)
    l.fill(line_([(43, 21), (38, 17), (36, 20.6), (39, 22)], [1.4, 1.7, 1.4, .8]), mi, .74, line=.9, ink=INK)
    l.fill(line_([(39, 28), (33, 24.6), (31.6, 28.4), (34.6, 29.6)], [1.4, 1.7, 1.4, .8]), mi, .74, line=.9, ink=INK)
    # 縄の手綱と鞍
    l.fill(line_([(55, 16.6), (54.4, 24)], [1.8, 1.8]), nawa, .66, line=.9, ink=INK)
    l.fill(line_([(54.6, 23.4), (46, 32), (30, 33.4)], [1.3, 1.3, 1.3]), nawa, .74, line=.9, ink=INK)
    l.fill(poly([(20, 32), (33, 32.4), (34, 41.6), (20.4, 41)]), hata, np.clip(.72 - (YY - 32) * .03, 0, 1), line=1.1, ink=INK)
    l.fill(line_([(20.6, 39), (34, 39.6)], [1.4, 1.4]), hata, .95)
    # 目
    l.fill(disc((51, 19.6), 1.5), KE, 0)
    l.fill(disc((50.6, 19), .6), hana, 1)
    # 口の花
    for a in (-70, 0, 70, 140, 215):
        r = np.radians(a)
        l.fill(blob([(59 + 1.0 * np.cos(r - 1.2), 23.4 + 1.0 * np.sin(r - 1.2)), (59 + 4.6 * np.cos(r - .3), 23.4 + 4.6 * np.sin(r - .3)), (59 + 4.6 * np.cos(r + .3), 23.4 + 4.6 * np.sin(r + .3)), (59 + 1.0 * np.cos(r + 1.2), 23.4 + 1.0 * np.sin(r + 1.2))]), hana, .66, line=.8, ink=INK)
    l.fill(disc((59, 23.4), 1.3), hana, .2)
    l.outline(INK, 1.3)
    ic.put(l, shadow=.45)
    return ic


@icon('fuuin/ajisai')
def ajisai():
    """掌の薬包から立つ煙が、青と赤紫の花の玉になって咲く"""
    ic = Icon(ink('fuuin', 47, (32, 26), 'wash', -80, power=1.1))
    ao, aka = ramp('#141c40 #2c4682 #5a86c4 #9cc4ea #eaf6fa'), ramp('#3c0e2a #862c56 #cc6088 #f2a4b8 #ffeae6')
    ha_ = ramp('#0c1c16 #24483a #4e7e48 #96b862 #d8e49c')
    k = Layer()
    smoke(k, [(20, 58, 5), (26, 53, 5.6), (33, 51, 6.4), (41, 53, 5)], ramp('#5e6a6c #98a6a4 #ccd4cc #f6f4e8'), line=.8, ink=INK)
    ic.put(k, shadow=.3)
    b = Layer()
    for a, x, y, L in ((205, 14, 45, 17), (-25, 50, 47, 17), (160, 12, 30, 13), (15, 54, 31, 12)):
        leaf(b, (x, y), a, L, 9, ha_, line=1, ink=INK)
    ic.put(b, shadow=.35)
    def tama(l, cx, cy, r, m, seed):
        g = np.random.default_rng(seed)
        l.fill(disc((cx, cy), r), m, .22, line=1.2, ink=INK)
        P = [(cx, cy)] + [(cx + r * .52 * np.cos(q), cy + r * .52 * np.sin(q)) for q in np.arange(5) * 1.2566 + g.uniform(0, 1)] + [(cx + r * .92 * np.cos(q), cy + r * .92 * np.sin(q)) for q in np.arange(9) * .698 + g.uniform(0, 1)]
        for x, y in reversed(P):
            a0, z = g.uniform(0, 1.57), 2.5
            t = np.clip(.72 - .030 * ((x - cx) + (y - cy)), .3, .95)
            for q in range(4):
                a = a0 + q * 1.5708
                l.fill(disc((x + np.cos(a) * z * .80, y + np.sin(a) * z * .80), z * .80), m, t + .05 * (q % 2), line=.6, ink=INK)
            l.fill(disc((x, y), .9), m, .99)
    l = Layer()
    tama(l, 21, 33, 9.4, ao, 3)
    tama(l, 45, 35, 8.8, aka, 5)
    l.outline(INK, 1.1)
    ic.put(l, shadow=.45)
    f = Layer()
    tama(f, 33, 18, 11, ao, 8)
    f.outline(INK, 1.1)
    ic.put(f, shadow=.45)
    h = Layer()
    for x, y in ((11, 54), (52, 57), (47, 50)):
        h.fill(disc((x, y), 1.7), ao, .8, line=.8, ink=INK)
    ic.put(h)
    return ic


@icon('doujutsu/soumatou')
def soumatou():
    """大きな走馬灯。灯った紙に、逆さに駆ける自分の影"""
    ic = Icon(ink('doujutsu', 47, (32, 34), 'wash', 120, power=1.15))
    kami = ramp('#5a2410 #a85a1c #e89a34 #ffc860 #ffe9a4 #fffbe4')
    shu = ramp('#2a0a0a #5e1410 #a02a1c #d04a30 #ec7a54 #ffc09a')
    yane = ramp('#0c0c18 #1c2036 #343c5a #56628a #8a98bc #cdd6ea')
    kin = ramp('#3a2408 #7a5214 #b88424 #e2b248 #f8dc84 #fff8d0')
    kage = ramp('#120706 #1c0c09 #3a1a10')
    ic.glow(oval((32, 38), 25, 20), '#ffb046', 16, .95)
    l = Layer()
    # 紙: 正面と、両脇の斜めの面
    mado = poly([(20, 24), (44, 24), (44, 54), (20, 54)])
    waki = union(poly([(8, 26.6), (18.4, 24), (18.4, 54), (8, 50.6)]), poly([(45.6, 24), (56, 26.6), (56, 50.6), (45.6, 54)]))
    hikari = np.clip(1.02 - .020 * np.hypot((XX - 32) * .9, YY - 42), .2, .98)
    l.fill(waki, kami, hikari - .16, line=1.0, ink=INK)
    l.fill(mado, kami, hikari, line=1.0, ink=INK)
    # 月と芒
    l.fill(disc((39, 30.4), 3.4), kami, .99)
    for x, h in ((41.4, 8), (42.6, 5.6), (10.4, 7), (12, 9), (53, 8)):
        l.fill(line_([(x, 53.4 if 19 < x < 45 else 51), (x - .3, 53 - h * .6), (x - 1.9, 53 - h)], [1.1, .9, .7]), kage, .3)
    # 後ろ向きに駆ける影の人
    g = Layer()
    g.fill(disc((29, 32.6), 3.3), kage, .3)
    g.fill(poly([(26.6, 30.6), (22.4, 28.4), (25, 33.4)]), kage, .3)
    g.fill(line_([(28.8, 36), (30.2, 40), (31, 44)], [4.4, 5.4, 4.6]), kage, .3)
    g.fill(line_([(28.6, 37), (24.8, 39.6), (22.6, 37)], [2.6, 2.2, 1.6]), kage, .3)
    g.fill(line_([(30, 37), (34.4, 40), (37.4, 37.4)], [2.6, 2.2, 1.6]), kage, .3)
    g.fill(line_([(30.6, 44), (26.2, 46.4), (25.6, 52)], [3.4, 2.8, 2.0]), kage, .3)
    g.fill(line_([(31.4, 44), (36.2, 46.8), (39.6, 51)], [3.4, 2.8, 2.0]), kage, .3)
    g.fill(line_([(29.4, 35.4), (34.6, 33.4), (39, 35.4)], [2.0, 1.8, .6]), kage, .9)
    # 隣の面にも、少し前の自分が小さく
    for x in (13.2, 50.8):
        g.fill(disc((x, 34), 1.8), kage, .3)
        g.fill(line_([(x, 36), (x + .6, 41), (x - 2, 46.4)], [3.0, 3.2, 1.4]), kage, .3)
        g.fill(line_([(x + .6, 41), (x + 2.8, 46)], [2.4, 1.3]), kage, .3)
    f = Layer()
    # 柱と桟
    for x, w, a, b in ((6.8, 2.6, 25, 53), (19.2, 2.8, 22, 57), (44.8, 2.8, 22, 57), (57.2, 2.6, 25, 53)):
        f.fill(line_([(x, a), (x, b)], [w, w]), shu, np.clip(.62 - .12 * (XX - x), .1, .9), line=1.0, ink=INK)
    f.fill(poly([(5.6, 50.6), (19.2, 54), (44.8, 54), (58.4, 50.6), (58.4, 54.4), (44.8, 58.2), (19.2, 58.2), (5.6, 54.4)]), shu, np.clip(.60 - .06 * (YY - 52), .1, .9), line=1.1, ink=INK)
    f.fill(poly([(5.6, 23.4), (19.2, 21), (44.8, 21), (58.4, 23.4), (58.4, 26.4), (44.8, 24.6), (19.2, 24.6), (5.6, 26.4)]), shu, .5, line=1.0, ink=INK)
    # 反り屋根と宝珠
    f.fill(blob([(1.4, 17.4, 1), (9, 19.4), (19, 17), (27, 10), (32, 6.4, 1), (37, 10), (45, 17), (55, 19.4), (62.6, 17.4, 1), (58, 24), (45, 23.4), (32, 23.4), (19, 23.4), (6, 24)]), yane, np.clip(.78 - .035 * (YY - 8) + .02 * np.abs(XX - 32) * .4, .1, .9), line=1.2, ink=INK)
    for q in (-1, 1):
        f.fill(line_([(32, 7.4), (32 + 9.6 * q, 15.4), (32 + 13 * q, 22.4)], [1.2, 1.3, 1.5]), kin, .62)
        f.fill(line_([(32 + 13 * q, 23), (32 + 25 * q, 22.6), (32 + 30.6 * q, 16)], [1.5, 1.6, 1.0]), kin, .66, line=.8, ink=INK)
        f.fill(disc((32 + 27 * q, 27), 1.7), kin, .8, line=.8, ink=INK)
    f.fill(union(disc((32, 4.6), 2.5), poly([(30.4, 4), (32, .2), (33.6, 4)])), kin, np.clip(.9 - .1 * (YY - 2), .2, 1), line=1.0, ink=INK)
    f.outline(INK, 1.1)
    ic.put(l, shadow=.35)
    ic.put(g)
    ic.put(f)
    ic.sparks([(4, 36, 1), (60, 40, 1), (51, 9, 1), (12, 10, 1)], '#fff4c8', '#ffb050')
    return ic


@icon('doujutsu/makuragaeshi')
def makuragaeshi():
    """ひっくり返る箱枕の上で、人が空へ落ちていく。枕の陰から、舌を出した小僧"""
    ic = Icon(ink('doujutsu', 53, (32, 34), 'wash', 40, power=1.15))
    uru = ramp('#08060a #17101a #2e2230 #54424e #8c7480')
    kin = ramp('#3a2408 #7a5214 #b88424 #e2b248 #f8dc84 #fff8d0')
    nuno = ramp('#1e0820 #4c1642 #8a3466 #c4648c #eea8bc #ffe6ea')
    beni = ramp('#2a0a0a #6a1418 #a82a26 #dc5a44 #ffa88a')
    hada = ramp('#34140e #6e3424 #a85e44 #d8906c #f6c8a4 #fff0dc')
    kami = ramp('#6a5c4c #b0a288 #e4dac2 #fffdf4')
    kuro = ramp('#08060c #1a1420 #362c44')
    # 上へ昇る筋
    w = Layer()
    for x, a, b, t in ((8, 40, 8, 1.6), (15, 26, 3, 1.2), (49, 34, 5, 1.5), (56, 46, 14, 1.8), (43, 20, 2, 1.0)):
        w.fill(line_([(x, a), (x, (a + b) / 2), (x, b)], [.4, t, .4]), ramp('#4a3450 #9a7a9c #e6d4e2 #ffffff'), np.clip(.9 - .012 * (YY - b), .3, 1), thr=.45)
    ic.put(w)
    # 小僧の顔（枕のうしろ）
    g = Layer()
    g.fill(blob([(42, 34), (43, 25), (49, 21.5), (55.4, 24), (58, 31), (57, 38), (50, 42), (44, 40)]), hada, np.clip(.86 - .035 * (YY - 24) - .02 * (XX - 46), .1, .97), line=1.1, ink=INK)
    g.fill(poly([(56.4, 28), (63, 23.4), (59.6, 33)]), hada, .55, line=1.0, ink=INK)
    for x0, x1, y1 in ((49, 46.4, 15.6), (50, 50.4, 14.2), (51.4, 54.6, 15.8)):
        g.fill(line_([(x0, 22.6), ((x0 + x1) / 2, 18), (x1, y1)], [2.0, 1.6, .5]), kuro, .7)
    g.fill(blob([(43.8, 34.2), (50, 36.4), (56.4, 33.2), (54.6, 38.6), (50, 40.4), (45.6, 38.8)]), beni, .10, line=.9, ink=INK)
    g.fill(blob([(48, 37.2), (52.6, 37), (53.4, 43), (50.8, 46.4), (48, 43)]), beni, np.clip(.92 - .05 * (YY - 37), .4, .95), line=.9, ink=INK)
    for x in (47, 53.6):
        g.fill(disc((x, 29.4), 2.9), kami, .95, line=1.0, ink=INK)
        g.fill(disc((x - .5, 28.6), 1.2), kuro, .1)
    g.fill(disc((50, 32.6), 1.5), hada, .92, line=.8, ink=INK)
    g.outline(INK, 1.2)
    ic.put(g, shadow=.4)
    # 箱枕: 右の端が跳ね上がって、返る途中
    A, u = np.array([28.0, 45.4]), np.array([math.cos(-.42), math.sin(-.42)])
    v = np.array([-u[1], u[0]])
    al, ac = (XX - A[0]) * u[0] + (YY - A[1]) * u[1], (XX - A[0]) * v[0] + (YY - A[1]) * v[1]
    P = lambda a, c: tuple(A + u * a + v * c)
    m = Layer()
    m.fill(blob([P(-21, 1.4), P(-19.5, -7), P(-13, -10.2), P(0, -10.8), P(13, -10.2), P(19.5, -7), P(21, 1.4)]), nuno, np.clip(.60 - .055 * (ac + 5) + .10 * (np.sin(al * 1.05) * np.sin(ac * 1.05) > .25), .08, .97), line=1.1, ink=INK)
    m.fill(poly([P(-8, 1.0), P(-8, -10.8), P(9, -10.8), P(9, 1.0)]), kami, np.clip(.80 - .05 * (ac + 5), .2, .98), line=.9, ink=INK)
    for q in (-12.4, 13.4):
        m.fill(line_([P(q, 1), P(q + (.8 if q > 0 else -.8), -5), P(q, -11)], [1.9, 1.9, 1.9]), beni, np.clip(.62 - .06 * (ac + 5), .1, .95), line=.7, ink=INK)
    m.fill(poly([P(-20, .4), P(20, .4), P(23, 11), P(12, 13.4), P(0, 14.2), P(-12, 13.4), P(-23, 11)]), uru, np.clip(.50 - .03 * ac + .03 * np.sin(al), .05, .9), line=1.2, ink=INK)
    m.fill(line_([P(-20, .8), P(20, .8)], [2.0, 2.0]), beni, .62)
    m.fill(line_([P(-22.6, 11.2), P(-12, 13.2), P(0, 13.9), P(12, 13.2), P(22.6, 11.2)], [1.7] * 5), kin, np.clip(.66 - .02 * al, .2, .95))
    d = np.hypot(al + 10.5, ac - 6)
    m.fill((d < 3.0) & (np.hypot(al + 8.9, ac - 5.2) > 2.3), kin, .92)
    for i in range(2):
        m.fill(np.clip(1.15 - np.abs(ac - 9.4 - 1.7 * i + 1.2 * np.abs(np.sin(al * .34 + i))), 0, 1) * (np.abs(al) < 20), kin, .60 - .1 * i, thr=.5)
    m.outline(INK, 1.3)
    ic.put(m, shadow=.45)
    # 空へ真っ逆さまの人影
    h = Layer()
    ai = ramp('#0a1020 #1c2c4a #365078 #6c90b0 #b8d4dc')
    h.fill(disc((27.4, 24.2), 3.7), kuro, .80, line=1.0, ink=INK)
    h.fill(line_([(24.8, 23.4), (30, 22.6)], [2.0, 2.0]), hada, .80)
    h.fill(line_([(24.8, 20.8), (30, 20.2)], [1.4, 1.4]), beni, .6)
    h.fill(line_([(26.6, 20.6), (25, 15.6), (24.6, 11)], [6.4, 7.0, 5.6]), ai, np.clip(.62 - .10 * (XX - 25), .1, .95), line=1.0, ink=INK)
    h.fill(line_([(23.8, 11), (20, 7.6), (21.6, 2.4)], [3.8, 3.2, 2.4]), ai, .56, line=1.0, ink=INK)
    h.fill(line_([(26, 11), (30.6, 8), (34.6, 3.4)], [3.8, 3.2, 2.4]), ai, .46, line=1.0, ink=INK)
    h.fill(line_([(28.8, 19), (34, 21), (38.6, 18)], [2.9, 2.5, 1.9]), ai, .58, line=1.0, ink=INK)
    h.fill(line_([(23, 19), (17.4, 22.4), (12.4, 21)], [2.9, 2.5, 1.9]), ai, .66, line=1.0, ink=INK)
    h.fill(line_([(21.6, 13.6), (28.6, 12.6)], [1.7, 1.7]), beni, .66)
    h.outline(INK, 1.2)
    ic.put(h, shadow=.4)
    return ic


@icon('kuchiyose/bugudzukushi')
def bugudzukushi():
    """巻物の帯が渦を巻き、背に刀・槍・斧・薙刀が扇に開く。いちばん手前の太刀だけ、まだ半分が墨の字"""
    ic = Icon(ink('kuchiyose', 59, (32, 34), 'wash', -20, power=1.15))
    ha = ramp('#2a323c #56646f #93a5ae #cfdde0 #ffffff')
    kuro = ramp('#0a080c #201820 #40323e #705c68')
    beni = ramp('#3a0a0e #8a1c20 #cc4030 #ff9468')
    kin = ramp('#4a2c08 #9a6a18 #dca838 #ffe89c')
    ki = ramp('#2c180c #5e3a1e #96683a #cfa468')
    kami = ramp('#6a5c44 #b4a27c #e8dab6 #fffcee')
    sumi = ramp('#050407 #15121a #2c2632')
    O = np.array([32.0, 50.0])

    def jiku(deg):
        a = math.radians(deg)
        u = np.array([math.sin(a), -math.cos(a)])
        v = np.array([-u[1], u[0]])
        al, ac = (XX - O[0]) * u[0] + (YY - O[1]) * u[1], (XX - O[0]) * v[0] + (YY - O[1]) * v[1]
        return al, ac, lambda x, y: tuple(O + u * x + v * y)

    ic.glow(oval((32, 30), 26, 24), '#c04a30', 14, .55)
    # うしろの列: 槍と薙刀
    for deg, k in ((-56, 'n'), (56, 'y'), (-29, 'y'), (29, 'n')):
        al, ac, P = jiku(deg)
        l = Layer()
        l.fill(line_([P(8, 0), P(33, 0)], [2.3, 2.3]), kuro if k == 'y' else beni, np.clip(.6 - .2 * ac, .1, .9), line=.9, ink=INK)
        l.fill(line_([P(29, 0), P(32.6, 0)], [3.2, 3.2]), kin, .7, line=.8, ink=INK)
        if k == 'y':
            l.fill(poly([P(33, -1.8), P(36.5, -3.4), P(47.5, 0), P(36.5, 3.4), P(33, 1.8)]), ha, np.clip(.62 - .22 * ac, .1, .98), line=1.0, ink=INK)
        else:
            l.fill(poly([P(33, -1.8), P(40, -2.4), P(47.5, -6.4), P(45, 0), P(40, 3.0), P(33, 2.2)]), ha, np.clip(.66 - .20 * ac, .1, .98), line=1.0, ink=INK)
        l.outline(INK, 1.2)
        ic.put(l, shadow=.35)
    # 両端の斧: 柄が短く、刃は外へ張り出す
    for q in (-1, 1):
        al, ac, P = jiku(80 * q)
        l = Layer()
        l.fill(line_([P(6, 0), P(27, 0)], [2.6, 2.6]), ki, np.clip(.6 - .2 * ac, .1, .9), line=.9, ink=INK)
        l.fill(poly([P(18.6, -2.4 * q), P(20.6, -5.0 * q), P(16.4, -11.6 * q), P(22, -13.4 * q), P(29.2, -11.0 * q), P(26.0, -5.0 * q), P(27.4, -2.4 * q)]), kuro, np.clip(.34 + .05 * np.abs(ac), .1, .9), line=1.0, ink=INK)
        l.fill(poly([P(16.4, -11.6 * q), P(22, -13.4 * q), P(29.2, -11.0 * q), P(27.6, -8.6 * q), P(22, -10.2 * q), P(18.4, -8.8 * q)]), ha, .92)
        l.fill(poly([P(18.6, -2.6 * q), P(27.4, -2.6 * q), P(27.4, 2.4 * q), P(18.6, 2.4 * q)]), kin, .55, line=.8, ink=INK)
        l.outline(INK, 1.2)
        ic.put(l, shadow=.35)
    # 真ん中の太刀
    al, ac, P = jiku(0)
    l = Layer()
    l.fill(poly([P(16, -3.4), P(40, -3.2), P(48.4, 1.8), P(40, 3.0), P(16, 3.4)]), ha, np.clip(.60 - .16 * ac + .02 * al * 0, .05, .98), line=1.1, ink=INK)
    l.fill((np.abs(ac + .3 + .5 * np.sin(al * 1.1)) < .55) & (al > 17) & (al < 42), ha, .98)
    l.fill(oval((32, 35.2), 7.0, 2.6), kin, np.clip(.8 - .06 * (XX - 30), .2, .95), line=1.0, ink=INK)
    l.fill(line_([P(13.6, 0), P(1, 0)], [4.6, 4.6]), beni, .42 + .24 * (np.sin(al * 2.1 + np.abs(ac) * 1.4) > 0), line=1.0, ink=INK)
    l.outline(INK, 1.3)
    ic.put(l, shadow=.45)
    # 帯: 手前を大きく横切る渦
    b = Layer()
    for y0, h, a0, x0, w0 in ((50.5, 6.2, 5.6, 32, 29),):
        t = np.clip((XX - (x0 - w0)) / (2 * w0), 0, 1)
        y = y0 + a0 * np.sin(t * math.pi) - 3.4 * (t - .5)
        m = (np.abs(YY - y) < h) & (np.abs(XX - x0) < w0)
        hi = np.clip(.86 - 1.1 * np.abs(t - .42) ** 1.6 * 2.0, .10, .97)
        b.fill(m, kami, hi, line=1.1, ink=INK)
        b.fill((np.abs(np.abs(YY - y) - h + 1.0) < .75) & (np.abs(XX - x0) < w0 - .5), beni, np.clip(hi - .1, .2, .9))
        for i, u in enumerate(np.linspace(.12, .88, 5 if w0 > 20 else 3)):  # 墨の字のつもりの筆あと
            cx, cy = x0 - w0 + 2 * w0 * u, y0 + a0 * math.sin(u * math.pi) - 3.4 * (u - .5)
            s = h * .52
            for (x1, y1, x2, y2) in (((-1, -.7, 1, -.7), (0, -1, -.9, 1), (.1, -.1, 1, .9)), ((-1, -.2, 1, -.4), (0, -1, 0, 1), (-.8, .8, .9, .7)), ((-.9, -.9, -.2, 0), (.9, -.9, .1, 0), (0, -.2, 0, 1)))[i % 3]:
                b.fill(line_([(cx + x1 * s, cy + y1 * s), (cx + x2 * s, cy + y2 * s)], [1.5, 1.1]), sumi, .3)
    b.outline(INK, 1.2)
    ic.put(b, shadow=.45)
    return ic


@icon('ninpo/senshi_temari')
def senshi_temari():
    """大きな手毬がひとつ。表に菊のかがりが三つ、ほどけた五色の糸が下から巻いて昇る"""
    ic = Icon(ink('ninpo', 61, (32, 32), 'wash', 24, power=1.1))
    fuji = ramp('#12061e #301040 #54206a #7c3c94')
    kin = ramp('#5a3408 #b87c1c #f0c04a #fff2b8')
    siro = ramp('#8a7c6a #d8ccb0 #fff6e0 #ffffff')
    momo = ramp('#5a0a22 #b01e40 #e8546c #ffc0c4')
    ao = ramp('#0a2438 #1e6080 #48a8a8 #b8ece0')
    dai = ramp('#5a200a #b8501c #f49a3c #ffe0a0')
    C, R = np.array([33.0, 30.0]), 20.5
    ic.glow(oval((33, 31), 27, 26), '#a83c5a', 12, .55)

    def nami(y0, y1, w0, w1, ph, a, n=60):
        """毬の下をひと巻きして、上へ抜ける糸"""
        P = []
        for i in range(n):
            u = i / (n - 1)
            an = ph + u * a
            P.append((33 + math.cos(an) * (w0 + (w1 - w0) * u), y0 + (y1 - y0) * u + math.sin(an) * 5.0, math.sin(an)))
        return P

    ITO = [(nami(50, 44, 25, 28, 3.4, -4.4), siro), (nami(55, 51, 20, 27, 3.2, -4.6), momo), (nami(59, 58, 14, 24, 3.3, -4.5), kin), (nami(16, 3, 27, 20, 3.0, 3.6), ao), (nami(24, 6, 29, 26, .2, -3.4), dai)]

    def hiku(mae):
        l = Layer()
        for P, c in ITO:
            seg = []
            for x, y, z in P + [(0, 0, -9)]:
                if (z >= 0) == mae and z > -5:
                    seg.append((x, y))
                else:
                    if len(seg) > 1:
                        l.fill(line_(seg, [2.3 if mae else 1.7] * len(seg)), c, .80 if mae else .42, line=.8, ink=INK)
                    seg = []
        ic.put(l, shadow=.35 if mae else .1)

    hiku(False)
    x, y = (XX - C[0]) / R, (YY - C[1]) / R
    z = np.sqrt(np.clip(1 - x * x - y * y, 0, 1))
    li = np.clip(.10 + .62 * (x * -.45 + y * -.62 + z * .64) + .22 * z, .03, .98)
    m = x * x + y * y < 1
    b = Layer()
    b.fill(m, fuji, np.clip(li * .9 + .05 * np.sin((x * .4 + y) * 34), .02, .95), line=1.3, ink=INK)
    # かがり: 正面の大きな菊と、縁にのぞく三つ
    def hana(cx, cy, n0, uchi, sida, dan, iro):
        c0 = np.array([cx, cy, math.sqrt(max(0, 1 - cx * cx - cy * cy))])
        e1 = np.cross(c0, [0, 1, .001])
        e1 /= np.linalg.norm(e1)
        e2 = np.cross(c0, e1)
        th = np.arccos(np.clip(x * c0[0] + y * c0[1] + z * c0[2], -1, 1))
        ph = np.arctan2(x * e2[0] + y * e2[1] + z * e2[2], x * e1[0] + y * e1[1] + z * e1[2])
        for g in (.5, 0):
            q = np.abs(((ph / (2 * math.pi) * n0 + g) % 1) - .5) * 2
            t = th - sida * (1 - q)
            for k in range(len(iro[0]) - 1, -1, -1):
                b.fill(m & (t < uchi + dan * (k + 1)), iro[0 if g else 1][k], np.clip(li * .80 + (.10 if k else -.06), .04, .92))
        b.fill(m & (th < uchi * .62), kin, np.clip(li + .22, .3, .98))

    hana(.92, -.22, 5, .10, .26, .10, ((dai, siro), (dai, siro)))
    hana(-.84, .46, 5, .10, .26, .10, ((ao, siro), (ao, siro)))
    hana(-.48, -.84, 5, .10, .26, .10, ((dai, siro), (dai, siro)))
    hana(.50, .82, 5, .10, .26, .10, ((ao, siro), (ao, siro)))
    hana(-.06, -.04, 6, .16, .44, .11, ((fuji, ao, kin, fuji), (momo, siro, momo, siro)))
    b.outline(INK, 1.4)
    ic.put(b, shadow=.5)
    hiku(True)
    return ic


@icon('doujutsu/sakasaido')
def sakasaido():
    """見上げた井戸。画面いっぱいの石の輪の底に月。綱が一本、手前へ下りてきて釣瓶が大きく揺れる"""
    ic = Icon(ink('doujutsu', 67, (32, 28), 'wash', 10, power=1.0))
    isi = ramp('#14161a #3c4246 #7c827c #ccccb8')
    yoru = ramp('#020308 #060c1c #12243e #35587a')
    tuki = ramp('#6a6a58 #b8b090 #f0e6bc #fffdf0')
    ki = ramp('#22140a #5c3c1e #9c6c38 #dcb070')
    wara = ramp('#4a3410 #947028 #dcb85c #fff0b4')
    koke = ramp('#0e1a08 #2e4a18 #6a8c30 #b8cc68')
    C = np.array([32.0, 25.0])
    x, y = XX - C[0], (YY - C[1]) / .94
    d, a = np.hypot(x, y), np.arctan2(y, x)
    ic.glow(oval((32, 25), 27, 26), '#8fb4c8', 10, .35)
    l = Layer()
    # 石の輪: 手前と奥の二段
    for r0, r1, n, o, tn in ((20.5, 27.5, 13, .1, .62), (15.6, 20.7, 11, .35, .34)):
        q = (a / (2 * math.pi) * n + o) % 1
        k = np.floor(a / (2 * math.pi) * n + o)
        m = (d > r0) & (d < r1)
        me = (np.minimum(q, 1 - q) * (2 * math.pi * d / n) < .75) | (d < r0 + .7)
        h = np.sin(k * 12.9898 + r0) * 43758.547
        h -= np.floor(h)
        l.fill(m, isi, np.clip(tn + .18 * (h - .5) + .22 * np.cos(a + 2.2) + .05 * (r1 - d) / (r1 - r0), .04, .97), line=1.1, ink=INK)
        l.fill(m & me, INK, .1)
        l.fill(m & ~me & (np.sin(a * 5 + r0) + .6 * np.sin(a * 13 + 1) > .95), koke, np.clip(tn + .15, .1, .9))
    l.fill(d < 15.8, yoru, np.clip(.24 + .02 * (15 - d) + .10 * (np.abs(d - 12.6) < .6) + .06 * np.sin(y * 1.5), .02, .8), line=1.0, ink=INK)
    # 月: 欠けた月と、さざ波でちぎれた下の端
    sx = x + 1.1 * np.sin(y * 1.35) * np.clip((y + 1) / 7, 0, 1)
    mm = (np.hypot(sx - 1.2, y + .8) < 8.4)
    kake = np.clip((sx - 1.2) * .10 + .72 - .05 * (y + 1), 0, 1)
    l.fill(mm & (kake > .22) & ~((y > 3.4) & (np.sin(y * 2.7) > .55)), tuki, np.clip(kake + .10 * np.sin(sx * 1.1 + y * .7) - .22 * (np.hypot(sx - 3.4, y + 2.6) < 2.0) - .18 * (np.hypot(sx - .6, y - 1.6) < 1.5), .05, .98))
    ic.put(l, shadow=.4)
    # 綱と釣瓶
    t = Layer()
    P = [(33, 24), (36, 31), (40, 37), (45, 42)]
    t.fill(line_(P, [1.4, 2.0, 2.7, 3.4]), wara, .55 + .25 * (np.sin((XX + YY * 1.6) * 1.6) > 0), line=1.0, ink=INK)
    t.outline(INK, 1.2)
    ic.put(t, shadow=.5)
    b = Layer()
    c, s = math.cos(math.radians(-24)), math.sin(math.radians(-24))
    u, v = (XX - 47) * c + (YY - 50) * s, -(XX - 47) * s + (YY - 50) * c
    b.fill((np.abs(u) < 9.2 - .20 * (v + 5)) & (v > -5.5) & (v < 9.5), ki, np.clip(.66 - .055 * u - .16 * (np.abs((u / 2.7) % 1 - .5) > .38), .06, .96), line=1.2, ink=INK)
    b.fill((u / 9.4) ** 2 + ((v + 5.5) / 3.0) ** 2 < 1, ki, .16, line=1.1, ink=INK)
    b.fill((u / 7.2) ** 2 + ((v + 5.0) / 2.0) ** 2 < 1, yoru, .72)
    for q in (0, 6.2):
        b.fill((np.abs(v - q - .012 * u * u * -1) < 1.05) & (np.abs(u) < 9.6 - .2 * (q + 5)), wara, np.clip(.64 - .05 * u, .1, .95), line=.9, ink=INK)
    b.fill(line_([(39.5, 48.5), (45, 42), (52.5, 43.5)], [2.2, 2.4, 2.2]), ki, .62, line=1.0, ink=INK)
    b.outline(INK, 1.4)
    ic.put(b, shadow=.6)
    # 上へ落ちる滴
    w = Layer()
    for px, py, r in ((52, 33, 1.5), (43, 26, 1.1), (56, 40, 1.0)):
        w.fill(oval((px, py), r * .8, r * 1.5), tuki, .85, line=.8, ink=INK)
    ic.put(w, shadow=.2)
    return ic


@icon('fuuin/bakusajin')
def bakusajin():
    """朱に灼けた封印式を真上から。四隅の墨の穴から太い鎖が×に張り、真ん中で錠のように組み合う"""
    ic = Icon(ink('fuuin', 71, (32, 32), 'wash', 0, power=1.0))
    tetu = ramp('#0c0c12 #34363e #7c8088 #dfe4e6')
    sabi = ramp('#2a100a #743418 #b86a34 #f0b878')
    shu = ramp('#4a0a08 #b02a1a #f06a3c #ffd49c')
    kami = ramp('#6a5a40 #c8b48a #f4e6c0 #fffcee')
    C = np.array([32.0, 32.0])
    x, y = XX - C[0], YY - C[1]
    d, a = np.hypot(x, y), np.arctan2(y, x)
    ic.glow(oval((32, 32), 28, 28), '#d84a24', 12, .7)
    l = Layer()
    for r, w in ((28.2, 1.7), (20.6, 1.0), (11.8, 1.2)):
        l.fill(np.abs(d - r) < w * (1.15 - .35 * ((a + 2) % 6.283) / 6.283), shu, .62, line=.9, ink=INK)
    # 輪の中の字: 筆あとだけ
    for i in range(16):
        t = i / 16 * 2 * math.pi + .1
        c, s = math.cos(t), math.sin(t)
        P = lambda u, v: (32 + c * (24.4 + u) - s * v, 32 + s * (24.4 + u) + c * v)
        for q in (((1.7, -1.6), (1.7, 1.6)), ((-.2, -1.9), (-.2, 1.9)), ((2.2, 0), (-2.2, .2)), ((-.4, -.4), (-2.1, -1.8 + i % 2)))[: 3 + i % 2]:
            l.fill(line_([P(*q[0]), P(*q[1])], [1.05, .85]), shu, .80)
    ic.put(l, shadow=.2)
    # 鎖
    def kusari(p, q, n, w, tn):
        p, q = np.array(p, float), np.array(q, float)
        v = q - p
        L = np.hypot(*v)
        v /= L
        for i in range(n):
            c = p + v * L * (i + .5) / n
            k = Layer()
            al, ac = (XX - c[0]) * v[0] + (YY - c[1]) * v[1], -(XX - c[0]) * v[1] + (YY - c[1]) * v[0]
            h = L / n * .74
            if i % 2 == 0:
                e = np.maximum(np.abs(al) - (h - w), 0)
                g = np.hypot(e, ac)
                m = np.abs(g - w * .72) < w * .36
                k.fill(m, tetu, np.clip(tn + .10 * (-(XX - c[0]) - (YY - c[1])) / w, .05, .97), line=1.0, ink=INK)
                k.fill(m & (np.sin(al * 1.7 + i * 2.1) + np.sin(ac * 2.3 + i) > 1.05), sabi, tn)
            else:
                m = (np.abs(ac) < w * .40) & (np.abs(al) < h)
                k.fill(m, tetu, np.clip(tn + .12 - .16 * ac / w, .05, .97), line=1.0, ink=INK)
            k.outline(INK, 1.1)
            ic.put(k, shadow=.3)

    for sx, sy in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
        o = Layer()
        o.fill(oval((32 + sx * 23, 32 + sy * 23), 6.6, 5.6), ramp('#000000 #08060a #181018'), .4)
        ic.put(o, shadow=.4)
    kusari((9, 9), (55, 55), 7, 6.4, .52)
    kusari((55, 9), (9, 55), 7, 6.4, .62)
    # 真ん中: 朱書きの札で封じる
    f = Layer()
    c, s = math.cos(math.radians(-9)), math.sin(math.radians(-9))
    u, v = x * c + y * s, -x * s + y * c
    f.fill((np.abs(u) < 7.2) & (np.abs(v) < 12.4), kami, np.clip(.72 - .02 * u - .02 * v, .1, .97), line=1.3, ink=INK)
    f.fill((np.abs(np.abs(u) - 5.8) < .55) & (np.abs(v) < 11.2) | (np.abs(np.abs(v) - 10.8) < .55) & (np.abs(u) < 6.2), shu, .42)
    R = lambda p: (32 + p[0] * c - p[1] * s, 32 + p[0] * s + p[1] * c)
    # 「止」を太い筆で
    for P, w in ((((.4, -8), (.2, 6.6)), 2.7), (((.6, -1.8), (4.2, -2.4)), 2.2), (((-3.2, -2.6), (-3.0, 6.6)), 2.3), (((-5.0, 6.9), (5.2, 6.4)), 2.7)):
        f.fill(line_([R(p) for p in P], [w, w * .82]), shu, .30)
    f.outline(INK, 1.4)
    ic.put(f, shadow=.6)
    return ic


@icon('taijutsu/tetsuzan')
def tetsuzan():
    """墨の鉄の山が、のめりながら右へぶつかる。当たった所に朱の火花、足もとから砕けた岩。左へ風の筆あと"""
    ic = Icon(ink('taijutsu', 73, (30, 34), 'wash', 0, power=1.0))
    iwa = ramp('#07080c #20232c #565c6a #c8c4b4 #fff8e6')
    shu = ramp('#4a0c0a #c0301c #ff7a3c #ffe2a4 #fffdf0')
    kaze = ramp('#6a6458 #c8bfa8 #fff8e4')
    tuti = ramp('#1c120c #5a4028 #a88458 #e6cc9c')
    # 風: 山の尾
    l = Layer()
    for (x0, y0, x1, y1, w, t) in ((1, 20, 26, 15, 1.7, .7), (0, 30, 22, 27, 2.3, .85), (2, 40, 18, 39, 1.8, .7), (1, 49, 14, 50, 2.4, .8)):
        l.fill(line_([(x0, y0), ((x0 + x1) / 2, (y0 + y1) / 2 - 1.4), (x1, y1)], [.3, w, w * .5]), kaze, t)
    ic.put(l, shadow=.3)
    # 火花
    f = Layer()
    c = (52.5, 33)
    n = 13
    pts = []
    for i in range(n * 2):
        a = i * math.pi / n + .1
        r = (15.5 if i % 4 == 0 else 11) if i % 2 == 0 else 5.4
        pts.append((c[0] + r * math.cos(a), c[1] + r * math.sin(a)))
    m = poly(pts)
    d = np.hypot(XX - c[0], YY - c[1])
    f.fill(m, shu, np.clip(1.05 - d / 15, .12, .97), line=1.2, ink='#3a0a08')
    f.outline(INK, 1.1)
    ic.put(f, shadow=.3)
    ic.glow(oval(c, 11, 11), '#ff7030', 9, .8)
    # 山: 奥の峰、手前の峰、主峰。どれも右へのめる
    def mine(base0, base1, top, seed, tn, kowa=3.2):
        r = np.random.default_rng(seed)
        b0, b1, t = np.array(base0, float), np.array(base1, float), np.array(top, float)
        L = [b0 + (t - b0) * u + np.array([-1, -.3]) * r.uniform(-.3, 1) * kowa * math.sin(math.pi * u) for u in np.linspace(0, 1, 6)]
        R = [t + (b1 - t) * u + np.array([1, .2]) * r.uniform(-.3, 1) * kowa * math.sin(math.pi * u) for u in np.linspace(0, 1, 6)]
        k = Layer()
        m = poly([tuple(p) for p in L + R[1:]])
        # 皴: 頂から麓へ流れる筋
        ax = (b0 + b1) / 2 - t
        ln = np.hypot(*ax)
        ax = ax / ln
        al = (XX - t[0]) * ax[0] + (YY - t[1]) * ax[1]
        ac = (-(XX - t[0]) * ax[1] + (YY - t[1]) * ax[0]) / np.maximum(1.5, al * np.hypot(*(b1 - b0)) / (2 * ln))
        s = np.sin(ac * 9 + seed + .22 * al + 1.2 * np.sin(al * .35 + seed)) * .5 + .5
        tone = tn + .42 * (s - .5) + .24 * ac - .002 * al
        k.fill(m, iwa, np.clip(tone, .03, .97), line=1.2, ink=INK)
        k.fill((m > .5) & (np.abs(ac + .12 + .10 * np.sin(al * .5 + seed)) < .10) & (al < ln * .62), iwa, .97)
        k.fill((m > .5) & (np.abs(ac - .55 - .08 * np.sin(al * .6)) < .10) & (al > ln * .25) & (al < ln * .85), iwa, .80)
        k.outline(INK, 1.5)
        ic.put(k, shadow=.45)
    mine((3, 58), (27, 60), (20, 24), 5, .34)
    mine((32, 60), (52, 58), (49, 27), 9, .40)
    mine((11, 61), (45, 61), (42, 4), 3, .42, 4.0)
    mine((4, 62), (22, 62), (15, 42), 12, .36, 2.0)
    mine((36, 62), (54, 62), (50, 44), 17, .38, 2.0)
    # 砕けた岩
    g = Layer()
    for x, y, r, a in ((57, 50, 3.0, .3), (60, 42, 2.0, .9), (54, 56, 2.4, 1.4), (61, 57, 1.9, .2), (58, 20, 1.8, .6), (61, 28, 1.5, 1.1)):
        q = [(x + r * k * math.cos(a + i * 1.05), y + r * k * math.sin(a + i * 1.05)) for i, k in enumerate((1, .8, 1.1, .9, 1.05, .75))]
        g.fill(poly(q), tuti, np.clip(.62 - .14 * ((XX - x) + (YY - y)) / r, .05, .97), line=1.0, ink=INK)
    g.outline(INK, 1.0)
    ic.put(g, shadow=.4)
    return ic


@icon('taijutsu/tentsui')
def tentsui():
    """夜空の絹が漏斗に絞られ、その先で踵が朱に灼けて落ちてくる。上は金襴の縁と三日月、下は割れて跳ねた地"""
    ic = Icon(ink('taijutsu', 79, (32, 24), 'wash', 0, power=1.0))
    ao = ramp('#070a22 #16225c #3a58ac #8fb0ea #f0f6ff')
    kin = ramp('#5a340a #c08a24 #f6d26a #fff8d8')
    beni = ramp('#2a0810 #6a1626 #b03a48')
    shu = ramp('#4a0c0a #c8341c #ff8040 #ffe2a4 #fffdf0')
    tuti = ramp('#1c120c #5a4028 #a88458 #e6cc9c')
    kumo = ramp('#5c78b8 #b8c8e8 #f4f8ff')
    X, Y = XX, YY
    # 漏斗: 高さごとの中心と半径
    y0, y1 = 9.0, 47.0
    t = np.clip((Y - y0) / (y1 - y0), 0, 1)
    cx = 30 + 6.5 * t ** 1.5
    hw = 27.5 * (1 - t) ** 1.9 + 2.0
    u = (X - cx) / hw
    l = Layer()
    m = (np.abs(u) < 1) & (Y > y0) & (Y < y1)
    hida = np.sin(u * 7.5 + 2.2 * t) * .5 + .5
    l.fill(m, ao, np.clip(.30 + .36 * (hida - .5) + .34 * t - .22 * np.abs(u) ** 3, .03, .95), line=1.2, ink=INK)
    r = np.random.default_rng(5)
    for i in range(34):
        tt, uu = r.uniform(.06, .80), r.uniform(-.85, .85)
        sx, sy = 30 + 6.5 * tt ** 1.5 + uu * (27.5 * (1 - tt) ** 1.9 + 2), y0 + tt * (y1 - y0)
        q = r.choice([.55, .75, 1.0], p=[.5, .35, .15])
        l.fill(np.hypot(X - sx, Y - sy) < q, kin if i % 3 else kumo, .97)
    for tt, a, b in ((.13, -.72, -.18), (.17, .20, .74), (.23, -.52, .02), (.27, .30, .62)):
        l.fill(m & (np.abs(t - tt) < .026) & (u > a) & (u < b), kumo, np.clip(.72 + .3 * (hida - .5), .1, .97), line=.8, ink='#c08a24')
    l.outline(INK, 1.5)
    ic.put(l, shadow=.4)
    # 口: 上から覗く内側と金襴の縁
    k = Layer()
    e = np.hypot((X - 30) / 29.2, (Y - 9.2) / 6.6)
    k.fill(e < 1, beni, np.clip(.62 + .1 * np.sin(np.arctan2(Y - 9.2, X - 30) * 30), .05, .97), line=1.2, ink=INK)
    k.fill((e < 1) & (np.abs(e - .92 - .035 * np.sign(np.sin(np.arctan2((Y - 9.2) * 4.4, X - 30) * 22))) < .035), kin, .72)
    k.fill(e < .82, ao, np.clip(.10 + .22 * (Y - 4) / 12, .02, .6), line=1.0, ink='#c08a24')
    k.outline(INK, 1.4)
    ic.put(k, shadow=.35)
    # 三日月
    g = Layer()
    g.fill((np.hypot(X - 24, Y - 21) < 5.0) & (np.hypot(X - 26.4, Y - 19.7) > 4.4), kin, np.clip(.85 - .05 * (X - 21), .3, .97), line=1.0, ink=INK)
    ic.put(g, shadow=.3)
    # 踵: 朱に灼けた一点と、押しのけられた火の羽
    c = (38.5, 49.5)
    ic.glow(oval(c, 12, 10), '#ff6a2c', 11, .95)
    f = Layer()
    for a, L, w in ((-150, 17, 3.4), (-128, 13, 2.6), (-52, 13, 2.6), (-28, 17, 3.4), (180, 12, 2.6), (0, 12, 2.6)):
        q = math.radians(a)
        p = [(c[0] + math.cos(q) * L * v, c[1] + math.sin(q) * L * v * .75 - 3 * v * v) for v in (0, .5, 1)]
        f.fill(line_(p, [w, w * .7, .3]), shu, np.clip(.95 - np.hypot(X - c[0], Y - c[1]) / 20, .12, .97), line=.9, ink='#3a0a08')
    f.fill(oval(c, 4.6, 5.4), shu, np.clip(1.05 - np.hypot(X - c[0], Y - c[1]) / 9, .3, .99), line=1.0, ink='#3a0a08')
    f.outline(INK, 1.1)
    ic.put(f, shadow=.3)
    # 跳ねる地
    j = Layer()
    for x, y, w, h, a in ((13, 58, 8, 5, -28), (24, 60, 6, 6, -12), (51, 60, 7, 6, 16), (60, 55, 5, 6, 34), (6, 50, 3, 3, -40), (58, 45, 2.6, 2.6, 20)):
        q = math.radians(a)
        P = [(x + (sx * w * math.cos(q) - sy * h * math.sin(q)) * .62, y + (sx * w * math.sin(q) + sy * h * math.cos(q)) * .62) for sx, sy in ((-1, -.7), (.2, -1.1), (1, -.6), (.9, .8), (-.8, .9))]
        j.fill(poly(P), tuti, np.clip(.62 - .07 * (Y - y) - .03 * (X - x), .06, .97), line=1.0, ink=INK)
    j.outline(INK, 1.2)
    ic.put(j, shadow=.5)
    return ic


@icon('doujutsu/aoandon')
def aoandon():
    """闇から額だけ出した鬼女の、金の目。手前に青い行灯が一つ、消えた行灯がひとつ。黒髪が左右へ流れる"""
    ic = Icon(ink('doujutsu', 83, (32, 30), 'wash', 0, power=.8))
    sir = ramp('#4a4e74 #a8a8c8 #e8e8f4 #ffffff')
    kuro = ramp('#020206 #0c0e1a #2a3252 #6a7aa4')
    kin = ramp('#4a2604 #c07a14 #ffd24a #fffbd0')
    beni = ramp('#2a0410 #8a1428 #d84050')
    tuno = ramp('#2a2018 #8a7454 #d8c8a4 #fffbe8')
    ao = ramp('#0a1c44 #2c66b8 #86c8f4 #f0fcff')
    uru = ramp('#050509 #161620 #4a4a5c')
    X, Y = XX, YY
    ic.glow(oval((32, 34), 24, 18), '#2a5cb0', 14, .6)
    # 髪のかたまり
    k = Layer()
    m = (np.hypot((X - 32) / 25.5, (Y - 34) / 26) < 1) & (Y < 47) | (np.abs(X - 32) < 25.5) & (Y >= 33) & (Y < 47)
    k.fill(m, kuro, np.clip(.26 + .30 * (np.sin((X - 32) * 1.15 + .02 * (Y - 10) * (X - 32)) * .5 + .5) - .10 * np.abs(X - 32) / 25, .02, .8), line=1.3, ink=INK)
    k.outline(INK, 1.6)
    ic.put(k, shadow=.5)
    # 顔: 分け目から開く額
    f = Layer()
    w = np.interp(Y, [13, 20, 28, 36, 47], [.5, 6.5, 12.5, 17, 18.5])
    m = (np.abs(X - 32) < w) & (Y > 13) & (Y < 47)
    f.fill(m, sir, np.clip(.78 - .022 * np.abs(X - 32) - .010 * (Y - 20), .05, .97), line=1.2, ink=INK)
    for q in (-1, 1):
        a = (X - 32) * q
        f.fill(m & (np.hypot((a - 7.2) / 4.0, (Y - 25.5 + .32 * (a - 7)) / 1.9) < 1), kuro, .18)                       # 置き眉
        f.fill(m & (np.abs(a - 1.6 - .12 * (Y - 30)) < .55) & (np.abs(Y - 31) < 3), kuro, .25)                          # 眉間
        e = np.hypot((a - 9.0) / 7.4, (Y - 38.6 + .20 * (a - 9)) / 4.9)
        f.fill(m & (e < 1.22) & (a > 6), beni, .55)
        f.fill(m & (e < 1), kuro, .06)
        g = np.hypot((a - 9.0) / 5.9, (Y - 38.6 + .20 * (a - 9)) / 3.7)
        f.fill(m & (g < 1), kin, np.clip(.90 - .30 * g - .03 * (Y - 38), .1, .97), line=.8, ink=INK)
        f.fill(m & (np.hypot(a - 8.4, Y - 39.6) < 1.7), kuro, .02)
        f.fill(m & (np.hypot(a - 8.4 - .7 * q, Y - 38.8) < .62), sir, .98)
    ic.put(f, shadow=.3)
    # 角
    for q in (-1, 1):
        h = Layer()
        h.fill(line_([(32 + q * 9, 17), (32 + q * 12.5, 9.5), (32 + q * 11.5, 2)], [5.4, 3.8, .6]), tuno, np.clip(.62 - .07 * (X - 32 - q * 10) + .10 * np.sin(Y * 1.6), .06, .97), line=1.0, ink=INK)
        h.outline(INK, 1.2)
        ic.put(h, shadow=.35)
    # 闇の縁
    y = Layer()
    y.fill(Y > 46.5 + 1.3 * np.sin(X * .33) + .8 * np.sin(X * .81 + 1), kuro, np.clip(.10 + .12 * np.sin(X * .5 + Y * .9), .0, .4), line=1.2, ink='#3a5ca8')
    ic.put(y, shadow=.4)
    # 行灯: 灯っているのが左、消えたのが右
    def and_(cx, cy, s, hi):
        l = Layer()
        b = lambda x0, y0, x1, y1: (X > cx + x0 * s) & (X < cx + x1 * s) & (Y > cy + y0 * s) & (Y < cy + y1 * s)
        l.fill(b(-5, -14, 5, -.5), ao, np.clip((.95 if hi else .20) - .012 * ((X - cx) ** 2 + (Y - cy + 6 * s) ** 2) * (.7 if hi else .1), .04, .98))
        for x0, y0, x1, y1 in ((-6, -15, -4.6, 1), (4.6, -15, 6, 1), (-6, -15, 6, -13.6), (-7, -.8, 7, 1.4), (-.5, -14, .5, 0)):
            l.fill(b(x0, y0, x1, y1), uru, .55 if hi else .35)
        l.fill(line_([(cx - 4 * s, cy - 15 * s), (cx, cy - 19 * s), (cx + 4 * s, cy - 15 * s)], [.8 * s] * 3), uru, .5)
        l.outline(INK, 1.3)
        if hi:
            ic.glow(oval((cx, cy - 7 * s), 9 * s, 10 * s), '#5ab4ff', 10, 1.0)
        ic.put(l, shadow=.5)
    and_(52, 61, .86, False)
    and_(14, 61.5, 1.12, True)
    return ic


@icon('fuuin/shihou_kekkai')
def shihou_kekkai():
    """丹塗りの柱が二本、間に注連縄と紙垂。向こうに麻の葉の朱い壁が灯り、真ん中の一輪が白く光る"""
    ic = Icon(ink('fuuin', 91, (32, 34), 'wash', 0, power=.8))
    tan = ramp('#3a0a06 #a42a16 #e8603a #ffc8a0')
    tetu = ramp('#08080c #2a2a34 #6a6e80 #c8ccdc')
    kin = ramp('#4a2604 #b87818 #ffd860 #fffbe0')
    wara = ramp('#3a260c #967034 #e0c070 #fff8d8')
    kami = ramp('#6a7090 #b4bcd4 #f0f4fc #ffffff')
    ha = ramp('#5a0a0a #c8301c #ff8a54 #fff0d0')
    X, Y = XX, YY
    ic.glow(oval((32, 38), 26, 22), '#e04020', 12, .75)
    # 麻の葉: 中心から六方の菱と、まわりの線
    a = 13.5
    d1 = np.full(X.shape, 99.)
    d2 = np.full(X.shape, 99.)
    def seg(p, q):
        vx, vy = q[0] - p[0], q[1] - p[1]
        t = np.clip(((X - p[0]) * vx + (Y - p[1]) * vy) / (vx * vx + vy * vy), 0, 1)
        return np.hypot(X - p[0] - t * vx, Y - p[1] - t * vy)
    cx, cy, h = 32.0, 41.0, a * 1.7320508 / 2
    pts = [(cx + (i + (j % 2) * .5) * 2 * h, cy + j * a * 1.5) for j in range(-2, 3) for i in range(-2, 3)]
    for x, y in pts:
        for k in range(6):
            t = math.radians(60 * k + 30)
            g = (x + a * math.cos(t), y + a * math.sin(t))
            d1 = np.minimum(d1, seg((x, y), g))
            u = math.radians(60 * k)
            d2 = np.minimum(d2, seg((x, y), (x + 2 * h * math.cos(u), y + 2 * h * math.sin(u))))
    r = np.hypot(X - cx, Y - cy)
    waku = (Y > 17) & (Y < 61) & (X > 7) & (X < 57)
    l = Layer()
    l.fill(waku, ha, np.clip(.20 + .10 * (d1 < 3.2) - .004 * r, .04, .5), line=0)
    l.fill(waku & (d2 < .55) & (r < 24), ha, np.clip(.62 - .012 * r, .1, .9))
    l.fill(waku & (d1 < 1.05), ha, np.clip(1.08 - .026 * r, .34, .99))
    ic.put(l, shadow=0)
    ic.glow((d1 < 1.05) & (r < 13.5), '#ff9050', 7, .95)
    # 柱
    for q in (-1, 1):
        x0 = 32 + q * 24.5
        p = Layer()
        p.fill((np.abs(X - x0) < 4.6) & (Y > 11) & (Y < 62), tan, np.clip(.66 - .13 * (X - x0) * 1.0, .06, .97), line=1.2, ink=INK)
        for y0, y1 in ((11, 15.5), (53, 62)):
            p.fill((np.abs(X - x0) < 5.4) & (Y > y0) & (Y < y1), tetu, np.clip(.58 - .12 * (X - x0), .06, .95), line=1.0, ink=INK)
        for y in (55.5, 59.5):
            p.fill(np.hypot(X - x0 + 1.4, Y - y) < 1.0, kin, .8)
        p.fill((np.hypot((X - x0) / 4.4, (Y - 7.6) / 3.9) < 1) | (np.abs(X - x0) < np.clip((Y - .6) * .62, 0, 2.2)) & (Y < 6) & (Y > .6), kin, np.clip(.72 - .12 * (X - x0) - .05 * (Y - 7), .08, .98), line=1.1, ink=INK)
        p.outline(INK, 1.5)
        ic.put(p, shadow=.45)
    # 注連縄: 真ん中が太く、縒り目
    m = Layer()
    yy = 18.5 + 3.4 * (1 - ((X - 32) / 28) ** 2)
    w = 2.7 + 1.5 * np.clip(1 - ((X - 32) / 28) ** 2, 0, 1)
    v = (Y - yy) / w
    m.fill((np.abs(v) < 1) & (X > 2.5) & (X < 61.5), wara, np.clip(.62 - .30 * v + .26 * np.sin((X + (Y - yy) * 1.1) * 1.05), .05, .97), line=1.2, ink=INK)
    m.outline(INK, 1.5)
    # 紙垂
    for x0, s in ((17.5, 1), (46.5, 1)):
        y = 18.5 + 3.4 * (1 - ((x0 - 32) / 28) ** 2) + 4
        for i in range(4):
            ox = x0 + (-1.5 if i % 2 else 1.5) * s
            pp = poly([(ox - 2.8, y + 5.2 * i + 1.4 - 2), (ox + 2.8, y + 5.2 * i - 2), (ox + 2.8, y + 5.2 * i + 3.6), (ox - 2.8, y + 5.2 * i + 5)]) > .5
            m.fill(pp, kami, .92 if i % 2 == 0 else .55, line=.9, ink=INK)
    ic.put(m, shadow=.5)
    return ic


def _oru_turu(tubasa=14):
    """OrizuruFx の Origami.java と同じ三十三点の鶴。面=(点4つ, 陰)、紙の上の場所つき"""
    K = [(0, 1), (1, 0), (0, -1), (-1, 0)]
    M = [(.5, .5), (.5, -.5), (-.5, -.5), (-.5, .5)]
    uv = [(0, 0)] + M
    P = [(0, .27, 0)] + [(math.copysign(.075, a), -.20, math.copysign(.20, b)) for a, b in M]
    H = [[(0, .52, 1.08), (0, .13, .34), (0, .76, .80), (-.042, -.03, .42), (.042, -.03, .42), (-.034, .66, .88), (.034, .66, .88)],
         [(1.32, .34, -.10), (.40, .25, .02), (.90, .36, -.02), (.36, .10, .25), (.36, .09, -.24), (.88, .26, .13), (.88, .24, -.17)],
         [(0, .86, -1.12), (0, .12, -.32), (0, .56, -.82), (.04, -.03, -.38), (-.04, -.03, -.38), (.03, .48, -.86), (-.03, .48, -.86)],
         [(-1.32, .34, -.10), (-.40, .25, .02), (-.90, .36, -.02), (-.36, .09, -.24), (-.36, .10, .25), (-.88, .24, -.17), (-.88, .26, .13)]]
    lerp = lambda t, a, b: (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t)
    F = []
    for q in range(4):
        k, a, b = K[q], M[(q + 3) % 4], M[q]
        uv += [k, (k[0] * .45, k[1] * .45), (k[0] * .8, k[1] * .8), lerp(.4, a, k), lerp(.4, b, k), lerp(.75, a, k), lerp(.75, b, k)]
        h = H[q]
        if q % 2:
            s = 1 if q == 1 else -1
            c, n = math.cos(math.radians(tubasa * s)), math.sin(math.radians(tubasa * s))
            h = [((x - s * .075) * c - (y - .06) * n + s * .075, (x - s * .075) * n + (y - .06) * c + .06, z) for x, y, z in h]
        P += h
        o = 5 + q * 7
        m1, m2 = 1 + (q + 3) % 4, 1 + q
        F += [((0, m1, o + 3, o + 1), 1.0), ((0, o + 1, o + 4, m2), .86), ((o + 1, o + 3, o + 5, o + 2), .97), ((o + 1, o + 2, o + 6, o + 4), .84), ((o + 2, o + 5, o, o), 1.0), ((o + 2, o, o, o + 6), .88)]
    return np.array(P), np.array(uv, float), F


def _turu_kaku(ic, cx, cy, size, yaw, pitch, roll, gara, iro, tubasa, line=1.2):
    """鶴を一羽、柄つきで描く"""
    P, uv, F = _oru_turu(tubasa)
    a, b, g = math.radians(yaw), math.radians(pitch), math.radians(roll)
    R = np.array([[1, 0, 0], [0, math.cos(b), -math.sin(b)], [0, math.sin(b), math.cos(b)]]) @ np.array([[math.cos(a), 0, math.sin(a)], [0, 1, 0], [-math.sin(a), 0, math.cos(a)]]) @ np.array([[math.cos(g), -math.sin(g), 0], [math.sin(g), math.cos(g), 0], [0, 0, 1]])
    Q = P @ R.T
    sx, sy = cx + Q[:, 0] * size, cy - Q[:, 1] * size
    T_ = []
    for f, k in F:
        for t in ((f[0], f[1], f[2]), (f[0], f[2], f[3])):
            if len(set(t)) == 3:
                T_.append((np.mean(Q[list(t), 2]), t, k))
    l = Layer()
    n = gara.shape[0]
    for _, t, k in sorted(T_, key=lambda q: q[0]):
        x, y = sx[list(t)], sy[list(t)]
        d = (y[1] - y[2]) * (x[0] - x[2]) + (x[2] - x[1]) * (y[0] - y[2])
        if abs(d) < 1e-6:
            continue
        w0 = ((y[1] - y[2]) * (XX - x[2]) + (x[2] - x[1]) * (YY - y[2])) / d
        w1 = ((y[2] - y[0]) * (XX - x[2]) + (x[0] - x[2]) * (YY - y[2])) / d
        w2 = 1 - w0 - w1
        m = (w0 >= -.02) & (w1 >= -.02) & (w2 >= -.02)
        if not m.any():
            continue
        U = w0 * uv[t[0]][0] + w1 * uv[t[1]][0] + w2 * uv[t[2]][0]
        V = w0 * uv[t[0]][1] + w1 * uv[t[1]][1] + w2 * uv[t[2]][1]
        gx, gy = np.clip(((1 + U + V) / 2 * n).astype(int), 0, n - 1), np.clip(((1 + U - V) / 2 * n).astype(int), 0, n - 1)
        nn = np.cross(Q[t[1]] - Q[t[0]], Q[t[2]] - Q[t[0]])
        nn = nn / (np.linalg.norm(nn) + 1e-9)
        hi = .74 + .30 * abs(nn @ np.array([-.45, .72, .53]))
        l.fill(m, iro, np.clip(gara[gy, gx] * k * hi, .03, .98))
    l.outline(INK, line)
    ic.put(l, shadow=.5)


@icon('ninpo/orizuru')
def orizuru():
    """折鶴。手前に桜の千代紙の鶴が大きく翼をひらき、奥に藍と萌黄の鶴。折りかけの紙が一枚舞う"""
    import importlib.util, os
    sp = importlib.util.spec_from_file_location('tiyogami', os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../fx/tiyogami.py'))
    t = importlib.util.module_from_spec(sp)
    import sys
    sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../fx'))
    sp.loader.exec_module(t)
    ic = Icon(ink('ninpo', 97, (32, 32), 'wash', 0, power=.85))
    iro = [ramp(' '.join('#%06x' % h for h in q)) for q in t.IRO]
    ic.glow(oval((32, 34), 26, 20), '#e8b0a8', 13, .45)
    _turu_kaku(ic, 50, 14.5, 12.5, -62, 40, 6, t.seigaiha(), iro[1], 24, 1.0)
    _turu_kaku(ic, 12.5, 52, 11.0, -58, 44, -8, t.yagasuri(), iro[3], 14, 1.0)
    # 折りかけの紙
    k = Layer()
    m = poly([(45, 53), (60, 48.5), (57.5, 62)]) > .5
    k.fill(m, iro[5], np.clip(t.kiku()[(YY * .75).astype(int) % 48, (XX * .75).astype(int) % 48] * .95, .05, .98))
    m = poly([(45, 53), (57.5, 62), (47.5, 63)]) > .5
    k.fill(m, iro[5], np.clip(t.kiku()[(YY * .75).astype(int) % 48, (XX * .75 + 9).astype(int) % 48] * .62, .05, .9))
    k.outline(INK, 1.0)
    ic.put(k, shadow=.4)
    _turu_kaku(ic, 31, 36, 28.5, -60, 48, 2, t.sakura(), iro[0], 12, 1.5)
    return ic


@icon('fuuin/kotodama_shi')
def kotodama_shi():
    """破れた和紙に、大筆の「止」。右上に朱の印。墨の粒が宙に止まっている"""
    import os
    from PIL import Image
    fx = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../../src/main/resources/assets/ninkai/textures/fx/')
    ic = Icon(ink('fuuin', 103, (32, 32), 'wash', 0, power=.8))
    kami = ramp('#6a5e4c #b4a68a #e6dcc2 #fffaea')
    sumi = ramp('#030206 #0e0b12 #2a2630 #5e5866')
    shu = ramp('#5a0806 #c02414 #ff6040 #ffd0b8')
    ic.glow(oval((32, 32), 27, 26), '#e8dcc0', 10, .35)
    g = np.random.default_rng(6)
    n = [np.interp(np.arange(-1, 80), np.arange(-1, 80, 2.0), g.uniform(-1.6, 1.6, 41)) for _ in range(4)]
    at = lambda q, v: np.interp(v, np.arange(-1, 80), q)
    m = XX > 5.5 + at(n[0], YY)
    m = m & (XX < 58.5 + at(n[1], YY)) & (YY > 4.5 + at(n[2], XX)) & (YY < 59.5 + at(n[3], XX))
    p = Layer()
    p.fill(m, kami, np.clip(.72 + .07 * np.sin(XX * .7 + YY * .23) * np.sin(YY * .9) - .006 * (np.abs(XX - 32) + np.abs(YY - 32)), .1, .95), line=1.1, ink=INK)
    p.outline(INK, 1.4)
    ic.put(p, shadow=.5)
    a = np.array(Image.open(fx + 'kotodama_si.png'), float) / 255
    def utusu(tex, cx, cy, w):
        u, v = (XX - cx) / w + .5, (YY - cy) / w + .5
        k = tex.shape[0]
        i, j = np.clip((v * k).astype(int), 0, k - 1), np.clip((u * k).astype(int), 0, k - 1)
        on = (u > 0) & (u < 1) & (v > 0) & (v < 1)
        return on & (tex[i, j, 3] > .5), tex[i, j, 0]
    m, r = utusu(a, 29.5, 36.5, 50)
    q = Layer()
    q.fill(m, sumi, np.clip(r * 1.25 - .05, .02, .9))
    ic.put(q, shadow=.12)
    m, r = utusu(np.array(Image.open(fx + 'kotodama_in.png'), float) / 255, 48.5, 14.5, 17)
    q = Layer()
    q.fill(m, shu, np.clip(.16 + .36 * r, .1, .9))
    ic.put(q, shadow=.1)
    q = Layer()
    for x, y, w in ((12, 11, 1.5), (18, 15, .8), (10, 27, 1.0), (53, 30, 1.2), (47, 26, .7), (55, 41, .8), (36, 9, .9), (24, 8, .6), (14, 57, 1.0), (50, 56, .8)):
        q.fill(np.hypot(XX - x, YY - y) < w, sumi, .1)
    ic.put(q, shadow=.1)
    return ic


@icon('taijutsu/hyakuretsushou')
def hyakuretsushou():
    """正面から見た掌の扇。手前に骨の白の大きな掌、うしろへ墨の掌がいくつも重なってひらく"""
    ic = Icon(ink('taijutsu', 107, (32, 34), 'wash', 0, power=.85))
    usu = [ramp('#0a0910 #1c1a24 #3e3a48 #6a6472'), ramp('#24222c #4c4854 #7e7880 #b4aca8'), ramp('#7a5a34 #cfa66a #f6e2b8 #fffdf2')]

    def te(cx, cy, w, rot, q, tone, rmp, line):
        """掌。w=幅の目安、rot=傾き、q=+1 右手"""
        c, n = math.cos(math.radians(rot)), math.sin(math.radians(rot))
        P = lambda x, y: (cx + (x * q * c - y * n) * w, cy + (x * q * n + y * c) * w)
        l = Layer()
        yubi = [((-.33, -.12), (-.47, -.92), .150, .115), ((-.11, -.22), (-.15, -1.14), .160, .125), ((.12, -.22), (.17, -1.10), .160, .125), ((.33, -.12), (.46, -.88), .150, .110), ((.40, .22), (.86, -.22), .185, .135)]
        d = np.full(XX.shape, -9.)
        for a, b, r0, r1 in yubi + [((-.18, .10), (.18, .12), .36, .35), ((-.14, .44), (.16, .46), .26, .25)]:
            A, B = P(*a), P(*b)
            vx, vy = B[0] - A[0], B[1] - A[1]
            t = np.clip(((XX - A[0]) * vx + (YY - A[1]) * vy) / (vx * vx + vy * vy + 1e-6), 0, 1)
            d = np.maximum(d, (r0 + (r1 - r0) * t) * w - np.hypot(XX - A[0] - t * vx, YY - A[1] - t * vy))
        m = d > 0
        u = ((XX - cx) * c + (YY - cy) * n) / w * q
        v = (-(XX - cx) * n + (YY - cy) * c) / w
        t = tone - .16 * u - .10 * v + .10 * np.clip(d / w * 4, 0, 1) - .13 * np.clip(1 - np.hypot(u, v - .22) / .24, 0, 1)
        l.fill(m, rmp, np.clip(t, .04, .97), line=line, ink=INK)
        for a, b in (((-.34, .02), (.30, -.10)), ((-.36, .20), (.12, .10)), ((.30, .06), (.02, .58))):
            A, B = P(*a), P(*b)
            l.fill(m & (line_([A, ((A[0] + B[0]) / 2 + w * .04, (A[1] + B[1]) / 2 + w * .07), B], [.030 * w, .036 * w, .018 * w]) > .5), rmp, .16)
        l.outline(INK, line + .3)
        ic.put(l, shadow=.45)

    for i, (a, r, s) in enumerate(((-86, 25, 8.4), (86, 25, 8.4), (-58, 26, 9.0), (58, 26, 9.0), (-30, 26, 9.4), (30, 26, 9.4), (0, 25.5, 9.6))):
        t = math.radians(a)
        te(32 + r * math.sin(t), 41 - r * .98 * math.cos(t), s, a * .82, 1 if i % 2 else -1, .58, usu[0], .9)
    for i, (a, r, s) in enumerate(((-72, 17.5, 10.6), (72, 17.5, 10.6), (-37, 17.5, 11.4), (37, 17.5, 11.4))):
        t = math.radians(a)
        te(32 + r * math.sin(t), 42 - r * .92 * math.cos(t), s, a * .72, 1 if i % 2 else -1, .62, usu[1], 1.0)
    ic.glow(oval((32, 42), 13, 14), '#ffe0a0', 11, .9)
    te(32, 45, 17.5, -4, 1, .72, usu[2], 1.4)
    return ic


@icon('kuchiyose/ohgama')
def ohgama():
    """蓮の傘の下から、半眼でこちらを見る大蝦蟇。頭の池に雨蛙が三匹。傘の外は雨"""
    ic = Icon(ink('kuchiyose', 113, (32, 34), 'wash', 0, power=.85))
    r = np.random.default_rng(31)
    ao, ura, koke, tya, hara, kin, mizu, ama = (ramp('#12301c #2c6034 #5aa24a #b8e08a'), ramp('#0e2216 #1e4428 #3c6e42 #7aa870'), ramp('#1a1e10 #3e4a22 #768a3c #b8c870'), ramp('#20140a #573c20 #9a7440 #dcb478'), ramp('#6a5634 #b89e6c #ead8a8 #fffbe6'),
                                                ramp('#4a2c08 #b87a18 #f4c244 #fff4b8'), ramp('#2a5a78 #6aa8c4 #c0e6ec #ffffff'), ramp('#1c5a14 #4ea22e #96dc58 #ecffc0'))
    # 雨
    l = Layer()
    for i in range(17):
        x, y, L = r.uniform(1, 63), r.uniform(6, 56), r.uniform(5, 10)
        l.fill(line_([(x, y), (x - .9, y + L)], [.35, .75]) > .5, mizu, .55 + .3 * r.random())
    ic.put(l, shadow=0)
    ic.glow(oval((32, 38), 24, 18), '#c8e0a0', 12, .40)
    # 傘の裏
    l = Layer()
    th = np.arctan2(YY - 7, XX - 31)
    m = (oval((31.5, 20.5), 28.5, 6.8) > .5)
    l.fill(m, ura, np.clip(.36 + .24 * (np.abs(((th * 16 / math.pi) % 1) - .5) < .09) - .010 * np.abs(XX - 32) + .02 * (YY - 18), .05, .9), line=1.0, ink=INK)
    ic.put(l, shadow=.35)
    # 茎と手
    l = Layer()
    q = line_([(34, 13), (47, 19), (54, 32), (55, 63)], [1.5, 1.6, 1.8, 1.9])
    l.fill(q > .5, ao, np.clip(.62 - .12 * (XX - 53) - .1 * ((YY * 1.3).astype(int) % 5 == 0), .1, .95), line=1.0, ink=INK)
    ic.put(l, shadow=.4)
    # 背
    l = Layer()
    m = np.maximum(oval((30, 52), 26, 17), 0) > .5
    n = noise_(1.9, 5) if 'noise_' in globals() else r.random(XX.shape)
    l.fill(m, koke, np.clip(.34 + .10 * np.sin(XX * .9 + 2 * np.sin(YY * .5)) - .012 * (YY - 44), .05, .8), line=1.2, ink=INK)
    ic.put(l, shadow=.4)
    # 喉
    l = Layer()
    m = (oval((30, 53), 21.5, 10.5) > .5) & (YY > 47)
    l.fill(m, hara, np.clip(.80 - .034 * (YY - 48) - .010 * np.abs(XX - 27) - .13 * ((XX * .55 + 3 * np.sin(YY * .16)) % 3 < .55) * (YY > 51), .08, .96), line=1.2, ink=INK)
    ic.put(l, shadow=.5)
    # 顔
    l = Layer()
    d = 1 - ((XX - 30) / 26.5) ** 2 - ((YY - 43.5) / np.where(YY < 43.5, 13.0, 6.6)) ** 2
    m = d > 0
    mad = np.sin(XX * .52 + 1.7 * np.sin(YY * .44 + 1)) + np.sin(YY * .66 - XX * .23 + 2) > .52
    tone = .70 - .022 * (YY - 34) - .010 * np.abs(XX - 25) + .06 * np.sin(XX * 2.1) * np.sin(YY * 1.9)
    l.fill(m, tya, np.clip(tone, .06, .95), line=1.4, ink=INK)
    l.fill(m & mad, koke, np.clip(tone + .04, .06, .95))
    for x, y, a in ((9, 41, 1.5), (13, 45, 1.1), (21, 38.5, 1.3), (26, 42, 1.0), (37, 40, 1.4), (43, 44.5, 1.2), (49, 41, 1.5), (31, 36.5, 1.0), (52, 45, .9), (17, 42, .9)):   # 疣
        e = np.hypot(XX - x, YY - y)
        l.fill(e < a + .5, tya, np.clip(.86 - .34 * (XX - x + YY - y) / a, .15, 1))
    k = line_([(4.6, 45.6), (14, 48.2), (30, 49.2), (46, 48.2), (55.4, 45.6)], [1.1, 1.3, 1.3, 1.3, 1.1])        # 口
    l.fill(k > .5, tya, .05)
    l.fill(line_([(6, 47.4), (15, 49.9), (30, 50.8), (45, 49.9), (54, 47.4)], [.4, .8, .9, .8, .4]) > .5, hara, .88)
    for x in (27, 33):
        l.fill(oval((x, 41.4), .95, .75) > .5, tya, .02)
    ic.put(l, shadow=.55)
    # 頭の池と雨蛙
    l = Layer()
    l.fill(oval((30, 32.6), 11.5, 3.2) > .5, koke, np.clip(.62 - .08 * (YY - 32) + .10 * np.sin(XX * 1.7), .1, .95), line=1.0, ink=INK)
    l.fill(oval((30, 32.1), 9.4, 1.7) > .5, mizu, np.clip(.36 + .3 * (np.abs(XX - 27) < 2.2), .1, .9))
    ic.put(l, shadow=.35)
    for x, y, s in ((22.2, 28.8, .86), (37.8, 28.8, .86), (30, 28.4, 1.08)):
        l = Layer()
        P = lambda a, b: (x + a * s, y + b * s)
        l.fill((oval(P(0, 1.2), 4.2 * s, 3.1 * s) > .5) | (oval(P(-2.4, -1.9), 1.55 * s, 1.55 * s) > .5) | (oval(P(2.4, -1.9), 1.55 * s, 1.55 * s) > .5), ama, np.clip(.70 - .085 * (YY - y) / s, .1, 1), line=1.0, ink=INK)
        l.fill(oval(P(0, 2.7), 2.3 * s, 1.5 * s) > .5, hara, .92)
        for q in (-1, 1):
            l.fill(oval(P(q * 2.4, -1.9), .72 * s, .72 * s) > .5, tya, .0)
        l.fill(line_([P(-2.6, .9), P(0, 1.5), P(2.6, .9)], [.3, .42, .3]) > .5, ama, .05)
        ic.put(l, shadow=.35)
    # 大きな目
    for q in (-1, 1):
        x, y = 30 + q * 17.2, 35.4
        l = Layer()
        e = np.hypot((XX - x) / 7.6, (YY - y) / 6.8)
        l.fill(e < 1, tya, np.clip(.50 - .05 * (YY - y), .05, .9), line=1.3, ink=INK)
        i_ = np.hypot(XX - x, YY - y - .5)
        a = np.arctan2(YY - y, XX - x)
        l.fill(i_ < 5.5, kin, np.clip(.86 - .055 * i_ + .09 * np.sin(a * 15) + .05 * (y - YY), .1, 1))
        l.fill(((XX - x) / 4.0) ** 2 + ((YY - y - .9) / 1.75) ** 2 < 1, tya, .0)
        l.fill(oval((x - 1.7, y - 1.0), 1.1, .95) > .5, hara, 1.0)
        l.fill((e < 1.02) & (YY < y - 1.7 + .10 * q * (XX - x)), koke, np.clip(.62 - .10 * (YY - y + 5) - .02 * np.abs(XX - x), .08, .9))      # 半眼のまぶた
        l.fill(line_([(x - 6.9, y - 1.9 - .7 * q), (x, y - 1.5), (x + 6.9, y - 1.9 + .7 * q)], [.6, .9, .6]) > .5, tya, .04)
        ic.put(l, shadow=.45)
    # 傘の表
    l = Layer()
    X = np.linspace(2, 61, 40)
    ue = [(x, 19.5 - 17.2 * math.sqrt(max(0, 1 - ((x - 31.5) / 29.6) ** 2)) ** .82) for x in X]
    sita = [(x, 17.4 + 2.5 * math.sin((x - 2) / 59 * math.pi * 5 + .4) + 1.2 * math.sin(x * .8) - 2.2 * (1 - ((x - 31.5) / 30) ** 2)) for x in X[::-1]]
    m = poly(ue + sita) > .5
    k = np.abs(((np.arctan2(YY - 3.5, (XX - 31.5) * .62) * 13 / math.pi) % 1) - .5) * math.pi / 13 * np.hypot((XX - 31.5) * .62, YY - 3.5)
    tone = .64 - .030 * (YY - 4) - .008 * (XX - 20) + .07 * np.sin(XX * .7 + YY * .3)
    l.fill(m, ao, np.clip(tone, .08, .95), line=1.4, ink=INK)
    l.fill(m & (k < .42) & (YY > 4.5), ao, .97)
    huti = m & ~(poly([(a, b) for a, b in ue] + [(a, b - 1.9) for a, b in sita]) > .5)
    l.fill(huti, tya, np.clip(.72 - .10 * np.sin(XX * 1.1), .1, .95))
    for x, y, a in ((14, 9.6, 1.5), (45, 7.4, 1.2), (24, 6.6, .9), (52, 13.0, 1.0)):
        e = np.hypot(XX - x, YY - y)
        l.fill(e < a + .4, mizu, np.clip(.62 + .3 * (y - YY + x - XX) / a, .1, 1), line=.5, ink=INK)
    ic.put(l, shadow=.5)
    # 手
    l = Layer()
    for i in range(4):
        l.fill(line_([(49.6, 53.4 + 2.5 * i), (53.5, 52.6 + 2.5 * i), (58.4, 53.6 + 2.5 * i)], [1.2, 1.5, 1.2]) > .5, tya if i % 2 else koke, np.clip(.60 - .05 * i - .02 * (XX - 52), .1, .9), line=.8, ink=INK)
    ic.put(l, shadow=.4)
    # 縁から垂れる雫
    l = Layer()
    for x, y in ((4.5, 23.5), (59.4, 25.0), (8.2, 29.6)):
        l.fill((oval((x, y), 1.3, 1.5) > .5) | (poly([(x - 1.0, y - .3), (x + 1.0, y - .3), (x, y - 3.4)]) > .5), mizu, np.clip(.80 - .16 * (YY - y), .1, 1), line=.7, ink=INK)
    ic.put(l, shadow=.2)
    return ic


def _hane_e(l, P, f, iro, kuro, siro, line=1.1):
    """蝶の片翅。P(u,v): u=外へ 0..1, v=下へ -1..1 を画面の点へ。f(XX,YY)->(u,v)"""
    U, V = f(XX, YY)
    mae = poly([P(*q) for q in ((0, -.06), (.22, -.52), (.55, -.90), (.90, -1.0), (1.0, -.86), (.92, -.52), (.80, -.16), (.42, .06), (0, .08))]) > .5
    usi = poly([P(*q) for q in ((0, .02), (.44, .02), (.76, .10), (.84, .36), (.74, .62), (.62, .74), (.60, 1.0), (.50, .76), (.30, .60), (.10, .34))]) > .5
    for m, r0, c in ((usi, .84, (.1, .1)), (mae, 1.24, (0, 0))):
        R = np.hypot(U, V)
        A = np.arctan2(V, U + 1e-6)
        suji = np.abs(((A * 5.2) % 1) - .5)
        l.fill(m, iro, np.clip(.92 - .62 * (R / r0) ** 1.5 + .10 * np.sin(A * 9), .12, 1), line=line, ink=INK)
        l.fill(m & (suji < .075) & (R > .16), kuro, .35)
        huti = m & (R > r0 * (.80 + .05 * np.sin(A * 26)))
        l.fill(huti, kuro, np.clip(.30 - .2 * (R - r0 * .8), .02, .5))
        for i in range(7):
            a = -1.35 + .40 * i
            q = P(r0 * .90 * math.cos(a) * .98, r0 * .90 * math.sin(a) * .98)
            l.fill(m & (oval(q, .85, .85) > .5), siro, .95)


@icon('doujutsu/kochou_no_yume')
def kochou_no_yume():
    """眠る顔の半分が、大きな蝶の翅になっている。まつげの先から小さな蝶が離れていく"""
    ic = Icon(ink('doujutsu', 97, (34, 30), 'wash', 25, power=.9))
    kuro = ramp('#04040c #12122a #2c2c5a #5a5a96')
    hada = ramp('#3a1c30 #84506a #cc98a4 #f2d4cc #fff6ec')
    ao = ramp('#141440 #2a4c9c #3aa0d4 #92e4ee #f4fffa')
    huji = ramp('#1c0e40 #4c34a0 #8c74dc #cdbcf8 #fbf6ff')
    tuki = ramp('#5a3a12 #c89030 #fbe08c #fffce4')
    siro = ramp('#a8b8e8 #ffffff')
    beni = ramp('#3a0a20 #a02c4c #e87c88')
    ic.glow(oval((33, 31), 25, 25), '#7a8cf0', 13, .75)
    m = Layer()
    m.fill(oval((33, 29), 25, 25) > .5, tuki, np.clip(.98 - .018 * np.hypot(XX - 26, YY - 20), .3, 1), line=.8, ink=INK)
    ic.put(m, shadow=.2)
    # 髪と、顔の左半分
    l = Layer()
    l.fill(poly([(33, 7.5), (24, 8.5), (15, 14), (10.5, 24), (10, 38), (7, 52), (12, 56), (17, 54), (21, 58), (27, 55), (33, 57)]) > .5, kuro, np.clip(.34 + .22 * np.sin((XX - 33) * 1.0 + .05 * (YY - 8) * (33 - XX) * .4) - .006 * (YY - 8), .04, .8), line=1.4, ink=INK)
    l.fill(poly([(33, 15), (25, 16), (18.5, 22), (17.5, 32), (19.5, 41), (25, 48.5), (33, 53)]) > .5, hada, np.clip(1.02 - .034 * np.hypot(XX - 30, YY - 27) - .05 * np.maximum(0, 22 - XX), .12, 1), line=1.0, ink=INK)
    # 前髪
    for a, b, c in (((33, 9), (27, 17), (24.5, 27.5)), ((30, 9), (21, 17), (18.6, 30)), ((34, 9), (31.4, 16), (30.2, 23.5))):
        l.fill(line_([a, b, c], [3.4, 2.7, .3]) > .5, kuro, np.clip(.50 - .02 * (YY - 9), .08, .7), line=.8, ink=INK)
    # 閉じた目とまつげ
    l.fill(line_([(20.6, 32.2), (24.2, 34.6), (28.8, 33.4)], [.5, 1.05, .5]) > .5, kuro, .05)
    for x, y, dx, dy in ((21.2, 32.8, -1.7, 1.9), (23.0, 34.2, -1.1, 2.4), (25.2, 34.8, -.3, 2.6), (27.2, 34.3, .5, 2.3)):
        l.fill(line_([(x, y), (x + dx, y + dy)], [.55, .2]) > .5, kuro, .05)
    l.fill(line_([(21.0, 27.6), (24.6, 25.8), (28.6, 26.6)], [.3, .7, .4]) > .5, kuro, .3)
    l.fill(line_([(20.4, 31.0), (24.4, 30.4), (28.6, 31.8)], [.3, .5, .3]) > .5, beni, .55)
    l.fill(oval((23.5, 40), 3.4, 1.9) > .5, beni, .92, alpha=.35)
    l.fill(poly([(33, 44.4), (30.2, 44.6), (28.6, 45.8), (30.6, 47.4), (33, 47.8)]) > .5, beni, np.clip(.75 - .10 * (YY - 44), .2, .9), line=.5, ink=INK)
    ic.put(l, shadow=.55)
    # 右半分は翅
    w = Layer()
    s = 28.5
    P = lambda u, v: (33 + u * s, 31.5 + v * s * .98)
    _hane_e(w, P, lambda X, Y: ((X - 33) / s, (Y - 31.5) / (s * .98)), ao, kuro, siro, 1.3)
    ic.put(w, shadow=.5)
    # 真ん中の体と触角
    b = Layer()
    b.fill(line_([(33, 19), (33, 32), (33.4, 47)], [1.1, 1.9, .6]) > .5, kuro, np.clip(.55 - .12 * (XX - 32), .1, .8), line=.9, ink=INK)
    b.fill(line_([(33, 19.4), (35.6, 12), (40.6, 8.4)], [.5, .4, .7]) > .5, kuro, .2)
    b.fill(line_([(33, 19.4), (30.4, 12), (25.4, 8.2)], [.5, .4, .7]) > .5, kuro, .7)
    ic.put(b, shadow=.4)
    # 離れていく小さな蝶
    for x, y, z, a, c in ((8.5, 13, 7.6, -30, huji), (15.5, 5.6, 5.4, 20, ao), (6.2, 30.5, 5.0, -55, huji)):
        t = Layer()
        ca, sa = math.cos(math.radians(a)), math.sin(math.radians(a))
        for k in (-1, 1):
            Q = lambda u, v, k=k: (x + z * (k * u * .92 * ca - v * sa), y + z * (k * u * .92 * sa + v * ca))
            t.fill(poly([Q(*q) for q in ((0, 0), (.3, -.7), (.95, -.95), (1.0, -.4), (.5, .05))]) > .5, c, np.clip(.95 - .09 * np.hypot(XX - x, YY - y), .3, 1), line=.8, ink=INK)
            t.fill(poly([Q(*q) for q in ((0, .0), (.55, .06), (.78, .5), (.4, .85), (.06, .4))]) > .5, c, np.clip(.80 - .09 * np.hypot(XX - x, YY - y), .2, 1), line=.8, ink=INK)
        ic.put(t, shadow=.4)
    return ic


@icon('ninpo/shukuchi_shirube')
def shukuchi_shirube():
    """波のように折り畳まれた道（金屏風の絵の扇）が手前へ迫り、その先に、鈴を提げた石の道しるべ。左右を金の雲がはさむ"""
    ic = Icon(ink('ninpo', 41, (32, 26), 'wash', 10, power=.9))
    isi = ramp('#14181c #353c42 #6a7272 #a4aaa0 #e6e4d4')
    koke = ramp('#0e1c08 #2c4a18 #6c9a30 #c4de70')
    kin = ramp('#4a2808 #96601a #d8a236 #f6d878 #fffbe0')
    aka = ramp('#3a0808 #8a1a14 #d8442c #ff9a78')
    miti = ramp('#6a4a20 #b89058 #ecd8a8 #fffaea')
    kuro = ramp('#08060a #1c1418 #4a3a40')
    ao = ramp('#0c1c4a #2050a0 #58a0e0 #d8f4ff')
    ic.glow(oval((32, 20), 20, 16), '#f0c050', 12, .7)
    # 標
    l = Layer()
    l.fill(poly([(23.4, 40), (24.4, 9.6), (32, 3.0), (39.6, 9.6), (40.6, 40)]) > .5, isi, np.clip(.72 - .030 * (XX - 26) - .010 * (YY - 6) + .08 * np.sin(XX * 1.3 + YY * .9) * np.sin(YY * .8), .08, .97), line=1.4, ink=INK)
    l.fill(poly([(24.4, 9.6), (32, 3.0), (39.6, 9.6), (32, 11.4)]) > .5, isi, np.clip(.94 - .03 * (XX - 24), .3, 1), line=.7, ink=INK)
    l.fill(poly([(25.2, 9.0), (31.6, 3.4), (34.5, 6.0), (31, 8.6), (28.0, 10.6)]) > .5, koke, np.clip(.75 - .05 * (YY - 4), .2, .95))
    l.fill(poly([(27, 17.6), (37.4, 17.6), (37.8, 31.5), (26.6, 31.5)]) > .5, ramp('#2a0a08 #6a2016 #9a3a26'), np.clip(.30 + .04 * (YY - 18), 0, .8), line=.8, ink=INK)
    # 指さす手
    for p, w, t in (([(38, 24.4), (35.0, 24.2)], [2.3, 3.0], .78), ([(35.6, 21.8), (31.4, 21.4), (27.2, 21.4)], [1.7, 1.25, .95], .97), ([(34.4, 24.6), (32.2, 24.8)], [1.3, 1.1], .88), ([(34.6, 27.0), (32.8, 27.2)], [1.2, 1.0], .74)):
        l.fill(line_(p, w) > .5, isi, t, line=.7, ink=INK)
    l.fill(line_([(23.6, 14.4), (28, 15.6), (36, 15.6), (40.6, 14.2)], [1.2, 1.3, 1.3, 1.2]) > .5, aka, np.clip(.62 + .3 * np.sin(XX * 1.9 + YY), .1, 1), line=.8, ink=INK)
    ic.put(l, shadow=.6)
    l = Layer()
    l.fill(line_([(41, 15), (42.6, 18.6)], [.7, .7]) > .5, aka, .6, line=.5, ink=INK)
    l.fill(disc((43.2, 21.6), 3.5) > .5, kin, np.clip(.95 - .10 * (YY - 18) - .05 * (XX - 41), .1, 1), line=1.0, ink=INK)
    l.fill(line_([(40.6, 22.4), (45.9, 22.4)], [.45, .45]) > .5, kuro, .05)
    ic.put(l, shadow=.4)
    # 道の金屏風。じぐざぐに立つ四扇に、術で使う絵をそのまま映す（道は扇をまたいで標へ続く）
    e_ = np.array(Image.open(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../../src/main/resources/assets/ninkai/textures/fx_mesh/shukuchi/byoubu.png')).convert('RGB'), float) / 255
    X4, Y4 = (np.mgrid[0:W * 4, 0:W * 4][::-1] + .5) / 4
    T = [(1.5, 35.5, 63.0), (16.5, 31.0, 56.5), (32, 36.5, 63.0), (47.5, 31.0, 56.5), (62.5, 35.5, 63.0)]
    l = Layer()
    for q, no in enumerate((0, 1, 3, 5)):
        (xa, ya, za), (xb, yb, zb) = T[q], T[q + 1]
        u = (X4 - xa) / (xb - xa)
        v = (Y4 - (ya + (yb - ya) * u)) / ((za + (zb - za) * u) - (ya + (yb - ya) * u))
        m = (u > 0) & (u < 1) & (v > 0) & (v < 1)
        U = np.clip((u * 96).astype(int), 0, 95) + 96 * (no % 3)
        V = np.clip((v * 96).astype(int), 0, 95) + 96 * (no // 3)
        c = np.where(m[..., None], e_[np.clip(V, 0, 191), np.clip(U, 0, 287)], 0)
        c = c * (1.10 if q % 2 else .80) + (.05 if q % 2 else 0)
        d_ = lambda z: z.reshape(W, 4, W, 4, *z.shape[2:]).mean((1, 3))
        k = d_(m.astype(float))
        rgb_ = d_(c) / np.maximum(k, 1e-3)[..., None]
        al = (k > .5).astype(float)
        l.rgb = l.rgb * (1 - al[..., None]) + np.clip(rgb_, 0, 1) * al[..., None]
        l.a = np.maximum(l.a, al)
    out = poly([(a, b) for a, b, _ in T] + [(a, c) for a, _, c in T[::-1]])
    l.hi = np.maximum(l.hi, (out > .5).astype(float))
    for q in range(1, 4):
        a, b, c = T[q]
        l.fill(line_([(a, b), (a, c)], [.55, .55]) > .5, kin if q % 2 == 0 else kuro, .85 if q % 2 == 0 else .2)
    l.outline(INK, 1.4)
    ic.put(l, shadow=.7)
    # 金の雲
    for x, y, k in ((8.0, 25.0, 1), (56.5, 27.0, -1)):
        l = Layer()
        m = np.zeros(XX.shape, bool)
        for dx, dy, rx, ry in ((0, 0, 9.5, 2.4), (-3 * k, -3.8, 7.5, 2.3), (-2 * k, 3.6, 7.0, 2.2)):
            m |= oval((x + dx, y + dy), rx, ry) > .5
        l.fill(m, kin, np.clip(.86 - .055 * (YY - y + 6), .15, 1), line=1.2, ink=INK)
        ic.put(l, shadow=.5)
    return ic


@icon('ninpo/mijingakure')
def mijingakure():
    """爆ぜた光の輪のまわりへ紙と木っ端と黒い布が散り、焦げた笠が宙に残る。手前に「残念」の札"""
    ic = Icon(ink('ninpo', 57, (32, 32), 'wash', 0, power=1.0))
    suge = ramp('#2a1c08 #6e5220 #b08c40 #e4c678 #fff2c0')
    koge = ramp('#050304 #1a100c #4a2a16')
    hi = ramp('#6a1404 #d8481a #ffb040 #fff4c0')
    kem = ramp('#1c1a20 #4a464c #8a827c #d8ccba')
    ki = ramp('#2e180a #7a4e28 #c49258 #f4d8a0')
    nuno = ramp('#050509 #16161f #36384c')
    aka = ramp('#4a0c0a #b02a20 #f06a4c')
    siro = ramp('#a89c84 #ece4d0 #ffffff')
    ao = ramp('#142c64 #3c78c4 #a4d8f8')
    ic.glow(oval((32, 33), 26, 22), '#ff9a30', 14, .95)
    R, A = np.hypot(XX - 32, YY - 33), np.arctan2(YY - 33, XX - 32)
    # 煙の輪
    l = Layer()
    m = np.zeros(XX.shape, bool)
    for i in range(13):
        a = math.tau * i / 13 + .2
        m |= np.hypot(XX - 32 - 21.5 * math.cos(a), YY - 35 - 17 * math.sin(a)) < 6.4 + 1.4 * math.sin(i * 2.4)
    l.fill(m, kem, np.clip(.62 - .03 * (YY - 33) + .16 * np.sin(A * 13 + 1) - .015 * R, .05, .95), line=1.2, ink=INK)
    ic.put(l, shadow=.4)
    # 火の芯
    l = Layer()
    l.fill(R < 15.5 + 5.5 * (np.abs(((A * 12 / math.tau) % 1) - .5) * 2) ** 1.4, hi, np.clip(1.10 - .055 * R, .05, 1), line=.9, ink='#4a0c04')
    ic.put(l)
    # 欠片
    r = np.random.default_rng(5)
    for i in range(30):
        a = math.tau * (i + r.uniform(-.3, .3)) / 30
        q = r.uniform(20, 30.5)
        x, y, t = 32 + q * math.cos(a), 32 + q * math.sin(a), r.uniform(0, 3.14)
        l = Layer()
        c, s = math.cos(t), math.sin(t)
        if i % 3 == 0:
            w, h, rm = 1.1, r.uniform(3.6, 5.4), ki
            t = a + r.uniform(-.4, .4) + math.pi / 2
            c, s = math.cos(t), math.sin(t)
        elif i % 3 == 1:
            w, h, rm = 2.0, 1.7, (siro, aka, siro, ao)[(i // 3) % 4]
        else:
            w, h, rm = 2.9, 2.0, nuno
        P = [(x + c * u * w - s * v * h, y + s * u * w + c * v * h) for u, v in ((-1, -.8), (.9, -1), (1, .9), (-.8, 1))]
        l.fill(poly(P) > .5, rm, np.clip(.72 - .10 * (YY - y), .1, 1), line=.8, ink=INK)
        ic.put(l, shadow=.35)
    # 焦げた笠
    l = Layer()
    k = -13 * math.pi / 180
    X, Y = (XX - 31.5) * math.cos(k) + (YY - 27) * math.sin(k), -(XX - 31.5) * math.sin(k) + (YY - 27) * math.cos(k)
    huti = 6.6 + 1.6 * np.sqrt(np.clip(1 - (X / 21) ** 2, 0, 1))
    m = (np.abs(X) < 21) & (Y < huti) & (Y > -10.6 + 17.2 * (np.abs(X) / 21) ** 1.12)
    kake = np.hypot((X - 13.5) / 6.6, (Y - 7.8) / 6.2) < 1 + .13 * np.sin(np.arctan2(Y - 7.8, X - 13.5) * 9)
    suji = np.arctan2(X, Y + 13)
    l.fill(m & ~kake, suge, np.clip(.74 - .022 * (X + 8) - .012 * Y + .16 * np.sin(suji * 34) - .20 * (np.abs(((np.hypot(X * .62, Y + 11) * .21) % 1) - .5) < .07), .05, 1), line=1.5, ink=INK)
    z = np.hypot((X - 13.5) / 6.6, (Y - 7.8) / 6.2)
    l.fill(m & ~kake & (z < 1.62), koge, np.clip(z - .9, 0, 1))
    l.fill(m & ~kake & (z < 1.17), hi, np.clip(.95 - 2.2 * (z - 1), .2, 1))
    l.fill(oval((31.5 + 10.8 * math.sin(k) * -1 - 4.8, 27 - 10.6 * math.cos(k) - .4), 1.9, 1.3) > .5, suge, .9, line=.8, ink=INK) if False else None
    ic.put(l, shadow=.7)
    # 札
    z = np.array(Image.open(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../../src/main/resources/assets/ninkai/textures/fx_mesh/mijin/zannen.png')), float) / 255
    X4, Y4 = (np.mgrid[0:W * 4, 0:W * 4][::-1] + .5) / 4
    k = 12 * math.pi / 180
    u, v = (X4 - 39.5) * math.cos(k) + (Y4 - 47.5) * math.sin(k), -(X4 - 39.5) * math.sin(k) + (Y4 - 47.5) * math.cos(k)
    u, v = u / 15.5 + .5, v / 31 + .5
    m = (u > 0) & (u < 1) & (v > 0) & (v < 1)
    c = z[np.clip((v * 96).astype(int), 0, 95), np.clip((u * 48).astype(int), 0, 47)]
    q = (m & (c[..., 3] > .5)).astype(float)
    d_ = lambda e: e.reshape(W, 4, W, 4, *e.shape[2:]).mean((1, 3))
    kk = d_(q)
    l = Layer()
    l.a = (kk > .5).astype(np.float32)
    l.rgb = (np.clip((d_(c[..., :3] * q[..., None]) / np.maximum(kk, 1e-3)[..., None] - .5) * 1.25 + .52, 0, 1) * l.a[..., None]).astype(np.float32)
    cs, sn = math.cos(k), math.sin(k)
    l.hi = np.maximum(l.hi, (poly([(39.5 + a * 7.75 * cs - b * 15.5 * sn, 47.5 + a * 7.75 * sn + b * 15.5 * cs) for a, b in ((-1, -1), (.6, -1), (1, -.75), (1, 1), (-.7, 1), (-1, .85))]) > .5).astype(np.float32))
    l.outline(INK, 1.3)
    ic.put(l, shadow=.7)
    return ic


@icon('fuuin/makimonoosame')
def makimonoosame():
    """斜めにひらいた巻物。紙の上に絵の火の玉、右では紙から波が半分起き上がっている"""
    ic = Icon(ink('fuuin', 61, (32, 32), 'wash', -20, power=1.0))
    kon = ramp('#060a1c #142450 #2c4e90 #6a90d0')
    kin = ramp('#4a2808 #96601a #d8a236 #f6d878 #fffbe0')
    syu = ramp('#2a0606 #7a1410 #c83424 #f88060')
    kami = ramp('#8a7a58 #cabc94 #f0e6c8 #fffcf0')
    kuro = ramp('#08060c #1a1420 #4a404c')
    ic.glow(oval((32, 32), 26, 20), '#f0d080', 14, .55)
    ang = -11 * math.pi / 180
    ca, sa = math.cos(ang), math.sin(ang)
    P = lambda u, v: (32 + u * ca - v * sa, 33 + u * sa + v * ca)
    U, V = (XX - 32) * ca + (YY - 33) * sa, -(XX - 32) * sa + (YY - 33) * ca
    nami = 1.5 * np.sin(U * .16 + .6)
    V2 = V - nami
    l = Layer()
    m = (np.abs(U) < 24.5) & (np.abs(V2) < 15.5)
    l.fill(m, kami, np.clip(.86 + .16 * np.cos(U * .16 + .6) - .010 * np.abs(V2), .1, 1), line=1.5, ink=INK)
    b = m & (np.abs(V2) > 11.2)
    l.fill(b, kon, np.clip(.55 + .2 * np.cos(U * .16 + .6), .1, .95))
    q = np.minimum(np.abs(np.hypot((U / 4.4) % 1 - .5, (V2 / 4.4) % 1 - .5) - .5), 1)
    l.fill(b & (q < .10), kin, .72)
    l.fill(m & (np.abs(np.abs(V2) - 10.7) < .55), kin, .85)
    l.fill(m & (np.abs(np.abs(V2) - 9.0) < .28), syu, .55)
    ic.put(l, shadow=.7)
    # 絵を紙へ載せる
    z = np.array(Image.open(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../../src/main/resources/assets/ninkai/textures/fx_mesh/makimono/e.png')), float) / 255
    X4, Y4 = (np.mgrid[0:W * 4, 0:W * 4][::-1] + .5) / 4
    d_ = lambda e: e.reshape(W, 4, W, 4, *e.shape[2:]).mean((1, 3))

    def e_(no, cx, cy, r, rot, l, gain=1.0):
        c, s = math.cos(rot), math.sin(rot)
        u, v = ((X4 - cx) * c + (Y4 - cy) * s) / (2 * r) + .5, (-(X4 - cx) * s + (Y4 - cy) * c) / (2 * r) + .5
        m = (u > 0) & (u < 1) & (v > 0) & (v < 1)
        t = z[np.clip((v * 64).astype(int), 0, 63) + 64 * (no // 4), np.clip((u * 64).astype(int), 0, 63) + 64 * (no % 4)]
        q = (m & (t[..., 3] > .5)).astype(float)
        k = d_(q)
        al = (k > .5).astype(np.float32)
        rgb_ = np.clip(d_(t[..., :3] * q[..., None]) / np.maximum(k, 1e-3)[..., None] * gain, 0, 1)
        l.rgb = (l.rgb * (1 - al[..., None]) + rgb_ * al[..., None]).astype(np.float32)
        l.a = np.maximum(l.a, al)
        return al

    l = Layer()
    e_(0, *P(-12.5, .2), 9.8, ang, l)
    ic.put(l)
    # 両端の軸
    for k, w in ((-1, 3.6), (1, 3.6)):
        l = Layer()
        u0 = k * 25.4
        m = (np.abs(U - u0) < w) & (np.abs(V - (1.5 * math.sin(u0 * .16 + .6))) < 17.0)
        vv = V - 1.5 * math.sin(u0 * .16 + .6)
        l.fill(m, kon, np.clip(.98 - .13 * np.abs(U - u0 + 1.0) - .06 * (U - u0), .08, 1), line=1.4, ink=INK)
        q = np.minimum(np.abs(np.hypot(((U - u0) / 4.0) % 1 - .5, (vv / 4.0) % 1 - .5) - .5), 1)
        l.fill(m & (q < .11), kin, np.clip(.85 - .10 * np.abs(U - u0 + 1), .2, 1))
        l.fill(m & (np.abs(np.abs(vv) - 15.6) < .8), kin, np.clip(.95 - .12 * np.abs(U - u0 + 1), .2, 1))
        for j in (-1, 1):
            c = P(u0, 1.5 * math.sin(u0 * .16 + .6) + j * 19.6)
            l.fill(oval(c, 2.9, 2.6) > .5, syu, np.clip(.82 - .14 * (YY - c[1] + XX - c[0]), .1, 1), line=1.1, ink=INK)
        ic.put(l, shadow=.6)
    # 起き上がる波。紙の外まではみ出す
    ic.glow(oval((41, 21), 15, 15), '#bfe8ff', 9, .8)
    l = Layer()
    a = e_(2, 41.0, 21.5, 15.5, .06, l, 1.12)
    hi = np.kron(a, np.ones((N // W, N // W)))
    l.hi = np.maximum(l.hi, hi.astype(np.float32))
    l.outline(INK, 1.1)
    ic.put(l, shadow=.6)
    # 墨のしぶき
    l = Layer()
    for x, y, r in ((30, 12.5, 1.5), (26.5, 16.5, 1.0), (57.5, 41.5, 1.4), (52, 44.5, .9), (34, 7.5, .9)):
        l.fill(disc((x, y), r) > .5, kuro, .3)
    ic.put(l)
    return ic


@icon('taijutsu/itoguruma')
def itoguruma():
    """上下の輪のあいだに斜めの糸が掛かり、真ん中がくびれた糸の筒。中で忍びが両腕をひらいて回る。下の輪から鞭の糸が一筋ほどける"""
    ic = Icon(ink('taijutsu', 71, (32, 32), 'wash', 0, power=.95))
    ito_ = ramp('#0c1a4c #2458b8 #6cc0f0 #d8f8ff #ffffff')
    ai = ramp('#060a2c #16266c #3a5cc0 #90b8f4')
    ki = ramp('#2a1408 #70421c #b87c3a #f0c880')
    kuro = ramp('#08060c #201a28 #4e4658')
    hada = ramp('#5a2c1c #b87048 #f0b888')
    aka = ramp('#4a0a0a #c03020 #ff9070')
    ic.glow(oval((32, 33), 25, 22), '#5aa8f0', 13, .75)
    yu, yd, R, ry = 9.0, 49.0, 26.5, 6.4
    # 向こう側の輪と糸
    P = lambda a, y: (32 + R * math.cos(a), y + ry * math.sin(a))
    l = Layer()
    for i in range(18):
        a = math.tau * i / 18
        for k in (-1, 1):
            p, q = P(a - k * .95, yd), P(a + k * .95, yu)
            if math.sin(a) < 0:
                l.fill(line_([p, q], [.42, .42]) > .5, ai, .62)
    for y in (yu, yd):
        l.fill(line_([P(t, y) for t in np.linspace(math.pi, math.tau, 24)], [1.4] * 24) > .5, ai, .55, line=.7, ink=INK)
    ic.put(l, shadow=.3)
    # 忍び
    l = Layer()
    l.fill(poly([(27.2, 28), (36.8, 28), (38.2, 40), (35.6, 46), (28.4, 46), (25.8, 40)]) > .5, kuro, np.clip(.78 - .04 * (YY - 28) - .03 * (XX - 28), .1, 1), line=1.1, ink=INK)
    for k in (-1, 1):
        l.fill(line_([(32 + 4 * k, 29.6), (32 + 11 * k, 30.4), (32 + 18.4 * k, 27.4)], [2.4, 2.0, 1.5]) > .5, kuro, np.clip(.72 - .10 * (YY - 28), .1, 1), line=1.0, ink=INK)
        l.fill(disc((32 + 19.6 * k, 26.8), 1.9) > .5, hada, .75, line=.8, ink=INK)
    l.fill(line_([(30.6, 45), (30.2, 51), (31, 55.5)], [2.5, 2.0, 1.4]) > .5, kuro, .55, line=1.0, ink=INK)
    l.fill(line_([(34, 44), (40.2, 46.4), (36.6, 51.4)], [2.5, 2.1, 1.4]) > .5, kuro, .62, line=1.0, ink=INK)
    l.fill(oval((32, 23.6), 5.8, 5.6) > .5, kuro, np.clip(.80 - .06 * (YY - 18) - .05 * (XX - 29), .1, 1), line=1.2, ink=INK)
    l.fill(poly([(27.6, 22.2), (36.6, 22.2), (36.2, 25.6), (28.0, 25.6)]) > .5, hada, .72)
    for x in (30.2, 34.0):
        l.fill(oval((x, 23.9), .9, 1.1) > .5, kuro, .02)
    l.fill(line_([(27, 27.6), (32, 28.8), (37, 27.6)], [1.3, 1.5, 1.3]) > .5, aka, .6, line=.7, ink=INK)
    l.fill(line_([(36.8, 27.8), (43, 24.6), (48.6, 27.0)], [1.4, 1.3, .3]) > .5, aka, np.clip(.7 - .08 * (YY - 25), .1, 1), line=.7, ink=INK)
    ic.put(l, shadow=.5)
    # 手前の糸と輪
    l = Layer()
    for i in range(20):
        a = math.tau * (i + .5) / 20
        for k in (-1, 1):
            p, q = P(a - k * .95, yd), P(a + k * .95, yu)
            if math.sin(a) >= 0:
                w = .62 if (i + k) % 3 == 0 else .40
                l.fill(line_([p, q], [w, w]) > .5, ito_, np.clip(.72 + .25 * math.sin(i * 1.7 + k), .2, 1))
    ic.put(l, shadow=.35)
    l = Layer()
    for y in (yu, yd):
        T = np.linspace(-.12, math.pi + .12, 40)
        m = line_([P(t, y) for t in T], [2.5] * 40) > .5
        nawa = np.sin((np.arctan2((YY - y) / ry, (XX - 32) / R)) * 34 + (YY - y - ry * np.sqrt(np.clip(1 - ((XX - 32) / R) ** 2, 0, 1))) * 1.6)
        l.fill(m, ito_, np.clip(.52 + .32 * nawa - .05 * (YY - y - 4), .05, 1), line=1.2, ink=INK)
    ic.put(l, shadow=.55)
    # ほどけた鞭
    l = Layer()
    l.fill(line_([(8.5, 52.5), (4.8, 58.0), (14, 61.6), (28, 58.4), (42, 60.6), (56, 57.2), (61.4, 50.6)], [1.5, 1.3, 1.1, 1.0, .8, .6, .2]) > .5, ito_, np.clip(.85 - .06 * np.abs(YY - 57), .3, 1), line=1.0, ink=INK)
    ic.put(l, shadow=.4)
    return ic


@icon('fuuin/keiraku')
def keiraku():
    """夜の色に透けた人の胸像。額・両肩・腹の丸提灯は金の道でともり、右から伸びた二本の指が胸の灯を突いて、白い煙が一筋のぼる"""
    ic = Icon(ink('fuuin', 73, (28, 32), 'wash', 0, power=.95))
    yoru = ramp('#060818 #182254 #3450a8 #7c9cf0 #d4e2ff')
    kin = ramp('#8a3c08 #f0a024 #ffe08c #fffbe0')
    kami = ramp('#7a2c08 #d87418 #ffb840 #ffe48c #fffdf0')
    hai = ramp('#26262e #5c5a62 #94929a #ccc8c4')
    kuro = ramp('#08060c #201a28 #4e4658 #8a8098')
    hada = ramp('#5a2c1c #b87048 #f0b888 #ffe0bc')
    kemu = ramp('#7c8098 #c8ccdc #ffffff')
    aka = ramp('#4a0a0a #c03020 #ff9070')
    ic.glow(oval((26, 34), 25, 27), '#4a6af0', 10, .75)
    # 夜の色の胸像
    l = Layer()
    sh = np.clip(.44 - .009 * (YY - 8) - .012 * (XX - 24), .05, 1)
    kata = poly([(20.5, 22), (31.5, 22), (34, 25.2), (43.5, 28.0), (49.0, 34), (51.6, 48), (52, 66), (0, 66), (.4, 48), (3.0, 34), (8.5, 28.0), (18, 25.2)])
    atama = oval((26, 13.2), 9.6, 11.0)
    l.fill(kata > .5, yoru, sh, line=1.4, ink=INK)
    l.fill(atama > .5, yoru, sh + .06, line=1.4, ink=INK)
    for x0, x1, k in ((8.4, 11.6, -1), (43.6, 40.4, 1)):
        l.fill(line_([(x0, 44), (x1, 56), (x1 - k, 66)], [.5, .7, .7]) > .5, yoru, .04)
    ic.put(l, shadow=.6)
    l = Layer()
    l.fill((atama > .5) & ~(shift_(atama, 1.5, 1.1) > .5), yoru, .92)
    l.fill((kata > .5) & ~(shift_(kata, 1.4, 1.3) > .5) & (YY < 50), yoru, .80)
    ic.put(l)
    # 金の道
    A = [(26, 11.4), (9.8, 34.6), (42.2, 34.6), (26, 35.0), (26, 53.4)]
    for q, on in (([A[0], (26, 23), (26, 31)], 1), ([A[1], (18, 33.4), (21, 34.6)], 1), ([A[2], (34, 33.4), (31, 34.6)], 1), ([A[4], (26, 46), (26, 40)], 1), ([A[1], (6.4, 44), (5.6, 60)], 1), ([A[2], (45.6, 44), (46.4, 60)], 1)):
        ic.glow(line_(q, [1.2] * len(q)), '#ffb030', 2.2, .55)
        l = Layer()
        l.fill(line_(q, [1.0] * len(q)) > .5, kin, .80)
        ic.put(l)
    # 提灯
    for i, (x, y) in enumerate(A):
        r = (6.0, 5.8, 5.8, 7.4, 6.6)[i]
        on = i != 3
        if on:
            ic.glow(oval((x, y), r, r), '#ff9c28', 3.6, .75)
        l = Layer()
        d = np.hypot((XX - x) / r, (YY - y) / (r * .92))
        for k in (-1, 1):
            l.fill(poly([(x - 3.0, y + k * (r - 1.2)), (x + 3.0, y + k * (r - 1.2)), (x + 2.6, y + k * (r + 1.0)), (x - 2.6, y + k * (r + 1.0))]) > .5, kuro, .45, line=.6, ink=INK)
        l.fill(line_([(x, y + r + .8), (x, y + r + 3.4)], [.8, 1.1]) > .5, aka, .6)
        m = oval((x, y), r, r * .92) > .5
        hone = (np.mod(YY - y + .5, 3.0) < 1.0) * -.17
        l.fill(m, kami if on else hai, np.clip((1.0 - .62 * d ** 2.2 if on else .74 - .46 * d ** 2 - .05 * (YY - y) * .5) + hone, .05, 1), line=1.0, ink=INK)
        ic.put(l, shadow=.45)
    # 消えた灯の煙
    l = Layer()
    l.fill(line_([(23.0, 28.6), (18.4, 24.0), (22.6, 18.0), (16.4, 11.4), (19.6, 2.0)], [1.0, 1.9, 2.3, 2.2, .5]) > .5, kemu, np.clip(.92 - .10 * (XX - 16), .25, 1), alpha=.93, line=.5, ink=INK)
    ic.put(l, shadow=.3)
    # 二本の指
    l = Layer()
    l.fill(poly([(53.4, 34.6), (66, 36.4), (66, 57.0), (51.8, 50.4)]) > .5, ramp('#1c1236 #4c3a78 #8c78c4 #cfc4f0'), np.clip(.72 - .055 * (YY - 38), .08, 1), line=1.3, ink=INK)
    for x in (58.2, 61.8):
        l.fill(line_([(x + 1.4, 36.4), (x - .8, 51.6)], [.9, .9]) > .5, aka, .74)
    l.fill(oval((52.4, 42.2), 5.6, 6.2) > .5, hada, np.clip(.88 - .06 * (YY - 36), .1, 1), line=1.2, ink=INK)
    for q, w in (([(51.6, 46.8), (46.4, 47.2), (48.4, 49.6)], [2.4, 2.2, 1.6]),):
        l.fill(line_(q, w) > .5, hada, .40, line=1.0, ink=INK)
    l.fill(line_([(51, 42.0), (41.4, 40.4), (33.2, 38.2)], [2.7, 2.4, 1.7]) > .5, hada, np.clip(.66 - .09 * (YY - 40), .1, 1), line=1.1, ink=INK)
    l.fill(line_([(51, 38.6), (41.6, 36.6), (32.6, 34.8)], [2.8, 2.5, 1.7]) > .5, hada, np.clip(.96 - .09 * (YY - 36), .1, 1), line=1.1, ink=INK)
    ic.put(l, shadow=.6)
    # 触れた所の金の火花
    ic.glow(oval((31.6, 36.0), 1.6, 1.6), '#fff0b0', 3.0, .9)
    l = Layer()
    for a in (75, 118, 238, 285):
        c_, s_ = math.cos(math.radians(a)), math.sin(math.radians(a))
        l.fill(line_([(32 + 2.6 * c_, 36.2 + 2.6 * s_), (32 + 7.2 * c_, 36.2 + 7.2 * s_)], [1.1, .2]) > .5, kin, .97)
    ic.put(l)
    return ic
