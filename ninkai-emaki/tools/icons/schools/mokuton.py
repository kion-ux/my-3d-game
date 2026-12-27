"""木遁の10枚。深い森の緑の地に、若葉と樹皮。花の色(桜・菫・山吹)で一枚ずつ見分けさせる。"""
from nkicon import *
from nkicon.more_1 import *


SC = 'mokuton'
INKC = '#071009'
BINK = '#140a10'


@icon('mokuton/tsurushibari')
def tsurushibari():
    # 地から巻き上がる蔓が敵を締め上げる
    ic = Icon(ink(SC, 4, (32, 26), 'burst', power=1.1))
    ic.glow(oval((32, 30), 14, 22), '#8ad850', 18, .6)
    b = Layer()
    vine(b, [(8, 64), (4, 50), (9, 36), (6, 24), (12, 13), (20, 12), (20, 19), (15, 18)], [6, 5.6, 5, 4.4, 3.8, 3, 2.2, .6], 3, ink=INKC, bias=-.12, leaves=0)
    vine(b, [(57, 64), (61, 52), (55, 38), (59, 26), (54, 14), (46, 11), (44, 17), (49, 18)], [6, 5.6, 5, 4.4, 3.8, 3, 2.2, .6], 5, ink=INKC, bias=-.12, leaves=0)
    for c, a, L in (((12, 27), 30, 9), ((3, 40), 160, 8), ((52, 27), 150, 9), ((61, 38), 20, 8), ((12, 7), -60, 8), ((55, 8), -100, 8)):
        leaf(b, c, a, L, L * .52, YOUNG, line=.8, ink=INKC)
    ic.put(b)
    n = Layer()
    EN = ramp('#1c0c18 #3c1626 #662434 #943a40 #c0605a #e89a84')
    ninja(n, dict(POSES['bound'], head=(2.2, -16.8), el=(-5.4, -7), er=(5.4, -7)), (31.5, 40), 1.56, rmp=EN, scarf=None, band=True)
    n.rim('#fff0d0', .55)
    n.outline('#12060c', 1.2)
    ic.put(n)
    f = Layer()
    vine(f, [(20, 68), (17.6, 58), (22, 53), (33, 52), (44, 48), (46.6, 43)], [7.4, 7.4, 7, 6.6, 6, 3], 11, ink=INKC, leaves=0, bias=.02)
    vine(f, [(18, 47), (19.4, 40), (28, 37.6), (38, 35), (45, 30), (44.6, 25), (39, 24.6), (38.4, 28)], [2.6, 6, 6.4, 6.4, 5.4, 4, 2.8, .8], 12, ink=INKC, leaves=0, bias=.05)
    for c, a, L in (((13.6, 50), 205, 12), ((48.6, 52), 24, 12), ((15, 35), 196, 11), ((49.4, 24.6), -30, 11), ((29, 59.6), 70, 10), ((31, 31.4), -70, 8), ((40, 42), 66, 9)):
        leaf(f, c, a, L, L * .54, YOUNG, line=.8, ink=INKC)
    f.rim('#fbffd8', .45)
    f.outline(INKC)
    ic.put(f, shadow=.4)
    g = Layer()
    for x, y, w, h, r, s in ((7, 62, 11, 7, 12, 1), (41, 63, 12, 6, -8, 2), (58, 62, 11, 7, -16, 3)):
        slab(g, quad((x, y), w, h, r, s, .13), 1.8, CLAY, s, 1., INKC, bias=-.12)
    ic.put(g)
    ic.sparks([(24, 22, 1), (51, 34, 1), (12, 43, 1), (30, 45, 1), (56, 45, 0), (36, 8, 1)], '#fbffd8', '#a0d850')
    return ic


@icon('mokuton/shushi_bakudan')
def shushi_bakudan():
    # 殻が裂け、芽吹き、爆ぜる寸前の種
    ic = Icon(ink(SC, 14, (32, 38), 'burst', power=1.2))
    c = (31, 41)
    ic.glow(disc(c, 16), '#c8ff50', 20, .75)
    ic.fill(burst(c, 25, 33, 14, 4, 8, .35, .5), '#5e8a24 #a8d83c', .4, alpha=.55)
    l = Layer()
    # 芽: 茎と双葉、ふくらむ花
    st = Ribbon([(31, 32), (29, 23), (34, 15.4), (42, 14)], [5.4, 4.6, 3.8, 3])
    l.fill(st.mask, YOUNG, np.clip(.62 - .3 * st.v * -1, .05, .95), line=1., ink=INKC)
    leaf(l, (19, 21), 208, 21, 10.4, YOUNG, line=1., ink=INKC)
    leaf(l, (37, 26), 18, 15, 8, YOUNG, line=1., ink=INKC)
    bloom(l, (45, 13.6), 10.6, 6, 2, ramp('#5a0c2a #a01a38 #e03c48 #ff7a64 #ffb890 #ffe8c8'), .92, 10, line=.9, ink='#2a0614', seed=3, core=P.GOLDEN)
    # 種の殻
    HS = ramp('#1c0c14 #42201c #74402a #a8683a #d49a58 #f4d08c')
    sh = blob([(31, 25.6, 1), (40, 28), (47, 36), (47, 47), (40, 55), (31, 58, 1), (22, 55), (15, 47), (15, 36), (22, 28)])
    t = inflate(sh, 13, 1.) * .84 + .02
    x = np.abs(XX - 31 - (YY - 41) * .03) / np.maximum(16 * np.sqrt(np.clip(1 - ((YY - 41.6) / 17) ** 2, .02, 1)), .5)
    rb = np.sin(np.arcsin(np.clip(x, 0, 1)) * 7 + (noise(6, 3, 2) - .5) * 1.2)
    t = np.where(rb < -.74, t - .26, t)
    t = np.where(rb > .84, t + .12, t)
    l.fill(sh, HS, np.clip(t, .03, .97), line=1.2, ink=BINK)
    # 裂け目からあふれる光
    G = ramp('#4a7a14 #8cc428 #d4f04c #fbffb0 #ffffff')
    for p, w in (([(31, 26), (29, 33), (33.4, 38), (29, 44), (32, 51), (31, 57)], [3, 4.6, 5, 5, 3.4, .6]), ([(33, 38), (40, 40), (45, 37.6)], [3, 2.6, .5]), ([(29.4, 44), (22, 44.6), (17.4, 48.6)], [3, 2.6, .5]), ([(31, 34), (23.4, 34), (20, 30.6)], [2.6, 2, .5])):
        z = zig(p, w)
        l.fill(grow(z, .9) * sh, G, .20, thr=.45)
        l.fill(z * sh, G, .66, thr=.42)
        l.fill(zig(p, [k * .5 for k in w]) * sh, G, .97, thr=.42)
    l.rim('#fbffd8', .5)
    l.outline(INKC, 1.2)
    ic.put(l)
    ic.glow(zig([(31, 27), (30, 34), (33, 39), (29.4, 45), (32, 52)], 3), '#f0ff80', 8, .55)
    # 飛び散る花粉と、投げられた残りの種
    k = Layer()
    for x, y, a, s in ((55, 41, 30, 1), (8, 55, -30, .9)):
        m = oval((x, y), 5.2 * s, 3.8 * s, a)
        k.fill(m, HS, inflate(m, 3.4, .3) * .8 + .05, line=1., ink=BINK)
        k.fill(Ribbon(move([(-5, 0), (0, .8), (5, 0)], (x, y), a, s), 1.1).mask * m, G, .8, thr=.42)
        leaf(k, move([(7.4, -2)], (x, y), a, s)[0], a - 30, 6.4 * s, 3.4 * s, YOUNG, line=.8, ink=INKC)
    ic.put(k)
    ic.sparks([(8, 32, 2), (57, 28, 2), (12, 12, 1), (55, 55, 1), (29, 7, 1), (48, 30, 1), (6, 44, 0), (24, 61, 1), (43, 60, 2), (60, 20, 0)], '#ffffe0', '#d4f04c')
    return ic


@icon('mokuton/jusou')
def jusou():
    # 一本の幹から扇に裂けて走る木の槍
    ic = Icon(ink(SC, 24, (30, 36), 'slash', -18, power=1.1))
    SP = [((-34, 48), (4, 8), 6.4), ((58, 34), (3, -7), 6.6), ((-54, 30), (-3, 5), 5), ]
    o = np.array([2., 47.])
    l = Layer()
    A = [(-66, 47, 5.6, 5, -.14), (24, 50, 5.8, -4, -.14), (-50, 56, 7.6, 5, -.03), (9, 60, 7.8, -5, -.03), (-34, 64, 9.6, 5, .05), (-7, 66, 9.8, -4, .05), (-20.5, 68, 12, 2, .10)]
    pp = []
    for a, L, w, bend, b in A:
        r = math.radians(a)
        d = np.array([math.cos(r), math.sin(r)])
        q = np.array([-d[1], d[0]])
        p = [tuple(o), tuple(o + d * L * .32 + q * bend), tuple(o + d * L * .66 + q * bend * .7), tuple(o + d * L)]
        pp.append(p)
        ic.glow(Ribbon(p, w).mask, '#5a9a30', 5, .22)
        spear(l, p, w, BARK, int(a) % 17, .74, bias=b, line=1.1, ink=BINK, knots=1 if w > 7 else 0)
    # 根もとを束ねる瘤
    slot = blob([(-4, 34), (6, 35), (13, 41), (14, 49), (8, 57), (-4, 60)])
    t = inflate(slot, 9, .8) * .8 + .04 + (streak(-14, 14, 1.8, 6) - .5) * .36
    l.fill(slot, BARK, np.clip(t, .04, .95), line=1.1, ink=BINK)
    # 小枝と若葉
    for i, u, s, L in ((2, .46, -1, 9), (4, .40, -1, 8), (3, .44, 1, 9), (5, .52, 1, 8), (6, .30, -1, 8), (0, .5, -1, 7), (1, .5, 1, 7)):
        c, tg, wd = Ribbon(pp[i], 1).at(u)
        a = math.degrees(math.atan2(tg[1], tg[0])) + s * 48
        r = math.radians(a)
        e = (c[0] + math.cos(r) * L * .7, c[1] + math.sin(r) * L * .7)
        l.fill(Ribbon([c, e], [2.2, 1.0]).mask, BARK, .6, line=.8, ink=BINK)
        leaf(l, (e[0] + math.cos(r + .4) * L * .4, e[1] + math.sin(r + .4) * L * .4), a + 22, L, L * .52, YOUNG, line=.8, ink=INKC)
        leaf(l, (e[0] + math.cos(r - .6) * L * .34, e[1] + math.sin(r - .6) * L * .34), a - 34, L * .8, L * .44, YOUNG, line=.8, ink=INKC)
    l.rim('#fff2c8', .5)
    l.outline(BINK, 1.2)
    ic.put(l)
    for p in pp[2:]:
        d = np.array(p[-1]) - np.array(p[-2])
        d = d / np.linalg.norm(d)
        e = np.array(p[-1]) - d * 1.2
        ic.sparks([(e[0], e[1], 2)], '#ffffff', '#efd09a')
    return ic


def _kodama(l, c, s, rot=0, hold=True, seed=0, dim=0.):
    """木霊: 年輪の顔に、葉の笠。小さな手で光を抱く(本作の意匠)。"""
    T = lambda p: move(p, c, 0, s)
    H = lambda p: move(p, T([(0, -4)])[0], rot, s)
    W_ = ramp('#5a3c34 #8c6448 #be9468 #e4c896 #f8ecc8 #fffcee')
    # 葉の衣
    for x, a in ((-7.6, 112), (7.6, 68), (-4, 100), (4, 80), (0, 90)):
        leaf(l, T([(x, 13)])[0], a, 15 * s, 8.4 * s, YOUNG, line=.8, ink=INKC)
    b = blob(T([(-6, 4), (6, 4), (8, 12), (5, 17), (-5, 17), (-8, 12)]))
    l.fill(b, BARK, np.clip(inflate(b, 5 * s, .5) * .8 + dim, 0, .95), line=.9, ink=BINK)
    for x, a in ((-4.6, 96), (4.6, 84)):
        leaf(l, T([(x, 9)])[0], a, 12 * s, 7 * s, YOUNG, line=.8, ink=INKC)
    # 頭: 切り株の年輪
    hd = blob(H([(-12.6, -1), (-11, -9), (-4, -13), (4, -13), (11, -9), (12.6, -1), (10, 7), (4, 10.4), (-4, 10.4), (-10, 7)]))
    l.fill(hd, BARK, .52 + .2 * (inflate(hd, 4 * s, .4) - .5) + dim, line=1.1, ink=BINK)
    fc = blob(H([(-10.6, -.6), (-9, -7.6), (-3, -11), (4, -11), (9.6, -7), (10.6, 0), (8.4, 6), (3, 8.6), (-4, 8.4), (-8.6, 5.4)]))
    q = H([(1.2, -2.6)])[0]
    d = np.hypot(XX - q[0], (YY - q[1]) * 1.15) / s + (noise(6, seed + 2, 2) - .5) * 1.6
    l.fill(fc, W_, np.clip(.86 - .018 * d - .16 * ((d / 2.7) % 1 < .30) + dim - .010 * ((XX - q[0]) + (YY - q[1])) / s, .05, .99), line=.5, ink='#8c6448')
    # 眠るような目と、小さな口、頬の苔
    for sg in (-1, 1):
        l.fill(Ribbon(H([(sg * 2.2, .2), (sg * 4.8, 2.0), (sg * 7.4, -.2)]), [.6, 2.0 * s, .6]).mask, '#2a1418', .5, thr=.4)
        l.fill(oval(H([(sg * 7, 3.6)])[0], 1.9 * s, 1.2 * s), '#ee9a70', .5, thr=.5)
    l.fill(oval(H([(0, 4.4)])[0], 1.3 * s, 1.5 * s), '#4a1c20', .5, thr=.42)
    # 葉の笠と芽
    for x, y, a, L in ((-8.6, -10, 152, 14), (8.6, -10, 28, 14), (-3.6, -12.4, 196, 12), (3.6, -12.4, -16, 12)):
        leaf(l, H([(x, y)])[0], a + rot, L * s, 6.8 * s, YOUNG, line=.8, ink=INKC)
    sp = H([(0, -12), (.6, -17), (-1, -21)])
    l.fill(Ribbon(sp, [2.4 * s, 1.8 * s, 1.4 * s]).mask, YOUNG, .5, line=.8, ink=INKC)
    leaf(l, H([(-5, -22.6)])[0], 200 + rot, 9.4 * s, 5 * s, YOUNG, line=.8, ink=INKC)
    leaf(l, H([(3.6, -23.4)])[0], -30 + rot, 9.4 * s, 5 * s, YOUNG, line=.8, ink=INKC)


@icon('mokuton/kodama')
def kodama():
    ic = Icon(ink(SC, 34, (32, 36), 'calm', power=1.4))
    ic.glow(oval((32, 38), 22, 18), '#7fe05a', 18, .6)
    # 奥の仲間
    bk = Layer()
    _kodama(bk, (10.5, 43), .56, -16, seed=4, dim=-.18)
    _kodama(bk, (54, 42), .56, 18, seed=5, dim=-.18)
    bk.outline(INKC)
    ic.put(bk)
    g = Layer()
    m = blob([(-3, 58), (12, 54), (32, 53), (52, 54), (67, 58), (67, 68, 1), (-3, 68, 1)])
    g.fill(m, P.LEAF, np.clip(.52 - .03 * (YY - 54) + (noise(5, 3, 2) - .5) * .3, .05, .9), line=1., ink=INKC)
    for i, x in enumerate(range(1, 64, 4)):
        y = 55 - 1.6 * math.sin(x / 64 * math.pi)
        g.fill(Ribbon([(x, y + 3), (x + (1.6 if i % 2 else -1.6), y - 2.6)], [2.4, .3]).mask, YOUNG, .60 + .1 * (i % 3), line=.7, ink=INKC, thr=.42)
    ic.put(g)
    l = Layer()
    _kodama(l, (32.6, 37), 1.14, -11, seed=1)
    l.rim('#fbffd8', .55)
    l.outline(INKC, 1.2)
    ic.put(l)
    # 抱いた癒しの光
    c = (32, 49)
    ic.glow(disc(c, 4), '#c8ff90', 12, .95)
    k = Layer()
    k.fill(disc(c, 5), P.HEAL, .62, line=.8, ink='#1e8258')
    k.fill(disc((31.4, 48.4), 3.4), P.HEAL, .99)
    for sg in (-1, 1):
        r = Ribbon([(32 + sg * 10, 47), (32 + sg * 8.6, 52), (32 + sg * 4.6, 53)], [3.6, 3.6, 3.4])
        k.fill(r.mask, BARK, .72 - .2 * (sg > 0), line=.9, ink=BINK)
    for x, y, cc in ((13, 59, 0), (22, 61, 1), (45, 60, 1), (53, 58, 0), (33, 62, 0)):
        for i in range(5):
            a = i / 5 * TAU
            k.fill(disc((x + math.cos(a) * 1.7, y + math.sin(a) * 1.5), 1.15), ['#f4b8d0 #fff2f4', '#f0e8b0 #fffff0'][cc], .8, line=.5, ink=INKC)
        k.fill(disc((x, y), .9), '#f8c44c', .5, thr=.4)
    ic.put(k)
    ic.sparks([(10, 22, 1), (54, 20, 2), (19, 9, 1), (47, 8, 1), (6, 33, 0), (59, 31, 1), (22, 45, 1), (43, 43, 1), (31, 41, 1)], '#ffffff', '#8ae49c')
    return ic


@icon('mokuton/chikurinsou')
def chikurinsou():
    ic = Icon(ink(SC, 44, (34, 24), 'burst', power=1.05))
    ic.glow(oval((34, 26), 14, 20), '#8ad850', 18, .45)
    bk = Layer()
    for b, t, w, s in (((13, 66), (8, 22), 5.4, 1), ((27, 66), (24, 13), 6, 2), ((47, 66), (52, 16), 6, 3), ((57, 66), (62, 27), 5.4, 4)):
        bamboo(bk, b, t, w, s, seg=10, ink=INKC, bias=-.24, phase=s * 3)
    ic.put(bk, alpha=.95)
    m = Layer()
    for b, t, w, s in (((19, 68), (15, 31), 8, 5), ((52, 68), (57, 34), 8, 7), ((36, 68), (38.5, 3), 11.4, 6)):
        bamboo(m, b, t, w, s, seg=13, ink=INKC, line=1.1, phase=s * 4)
    m.rim('#fbffe0', .35)
    m.outline(INKC, 1.2)
    ic.put(m, shadow=.35)
    f = Layer()
    for b, t, w, s in (((28, 70), (25, 40), 9, 8), ((45, 70), (47.6, 45), 9.4, 9), ((8, 70), (4, 45), 7.4, 10)):
        bamboo(f, b, t, w, s, seg=13, ink=INKC, line=1.1, phase=s * 5, bias=.04)
    # 笹の葉
    for x, y, a, L in ((20, 24, 200, 13), (17.6, 27, 160, 11), (46, 22, -20, 13), (47, 26, 16, 12), (30, 34, 214, 10), (52, 44, 20, 11), (13, 50, 170, 10), (31, 55, -30, 9), (44, 12, 14, 10)):
        leaf(f, (x, y), a, L, 3.8, YOUNG, line=.8, ink=INKC)
    dust(f, [(16, 63, 4.4), (34, 64, 4.6), (54, 63, 4.4), (2, 63, 4)], ramp('#2c1c1a #4c3428 #745240 #9c7656 #c4a07a #e8cfa8'), seed=4, ink=INKC)
    for x, y, r in ((22, 9, 1.8), (55, 9, 1.8), (10, 14, 1.4), (31, 18, 1.5)):
        chunk(f, (x, y), r, int(x), CLAY, 5, line=.8, ink=INKC, cracks=0)
    f.rim('#fbffe0', .35)
    f.outline(INKC)
    ic.put(f, shadow=.3)
    # 突き上げの筋
    for x, y0, y1 in ((32, 14, 36), (45, 28, 46), (20.6, 44, 58)):
        ic.fill(Ribbon([(x, y0), (x, y1)], [.4, 1.3, .4]).mask, '#fbffd8', .9, thr=.42, alpha=.8)
    return ic


@icon('mokuton/mokujin')
def mokujin():
    # 半身は忍び、半身は木彫り
    ic = Icon(ink(SC, 54, (32, 30), 'burst', power=1.15))
    ic.glow(disc((36, 28), 18), '#7bc043', 18, .5)
    c, s = (31, 34.5), 1.16
    sp = [(35, -2), (31.5, 6), (35, 13), (30.4, 20), (34, 27), (30.6, 34), (34.4, 41), (30.6, 48), (34, 56), (31, 67)]
    lf = poly([(-2, -2)] + sp + [(-2, 67)])
    l = Layer()
    portrait(l, c, s, ink='#0a0810', clip=lf)
    ang = np.hypot(XX - 41, (YY - 30) * .55) + (noise(9, 4, 2) - .5) * 5
    grain = .5 + .5 * np.sin(ang * 1.55)
    grain = np.where(grain < .22, -.1, grain * .55 + .35)
    WD = ramp('#24120f #5a3420 #8e5a32 #ba8446 #dcac62 #f2d090 #fff0c8')
    portrait(l, c, s, WD, ramp('#5a3420 #96643a #cc9a5c #f0cc90 #fff0c8'), ramp('#3a1e16 #6c4026 #a06a38 #cc9850 #ecc884'), ramp('#24120f #44241a #6c4028 #946038 #ba8850'), ink=BINK, eyes='#a0f050', grain=grain, clip=1 - lf)
    # 割れ目: 木くずの明るい縁
    z = zig(sp, 1.7)
    l.fill(z, WD, .02, inside=True, thr=.45)
    l.fill(shift(z, 1.5, 0) * (1 - z), WD, .97, inside=True, thr=.5)
    # 継ぎ目のだぼ
    for x, y in ((52, 57), (43, 62)):
        l.fill(disc((x, y), 2.1), WD, .20, line=.7, ink=BINK)
        l.fill(disc((x - .4, y - .4), 1.2), WD, .80, thr=.42)
    # 頭と肩から芽吹く枝
    for p, w in (([(40, 13), (43, 7), (49, 3), (55, 3)], [4, 3, 2.2, 1.0]), ([(43, 7), (42, 2), (44, -3)], [2.4, 1.8, 1]), ([(56, 49), (60, 43), (60, 36)], [3.4, 2.4, 1])):
        branch(l, p, w, WD, 3, .9, BINK, bias=.02)
    for x, y, a, L in ((54, 7.6, 40, 10), (52, -.4, -30, 9), (38, 4, 220, 9), (47, 1, -60, 7), (62, 36, -60, 9), (56.4, 40, 200, 8), (47, 13.4, 60, 7)):
        leaf(l, (x, y), a, L, L * .54, YOUNG, line=.8, ink=INKC)
    l.rim('#f4ffd0', .4)
    l.outline(INKC, 1.2)
    ic.put(l)
    ic.glow(disc((36.6, 32.8), 1.4), '#a0ff50', 5, .55)
    k = Layer()
    for x, y, r in ((22, 6, 40), (9, 14, -20), (27, 60, 30)):
        k.fill(poly(quad((x, y), 3.4, 1.6, r, 3)), WD, .8, line=.7, ink=BINK)
    ic.put(k)
    return ic


@icon('mokuton/nemu_tobari')
def nemu_tobari():
    # 菫色の大輪が開き、金の花粉が帳になって垂れこめる
    ic = Icon(ink(SC, 64, (32, 22), 'burst', power=1.0))
    PU = ramp('#2a1048 #4c1f7c #7c3cb4 #ac68dc #d8a4f4 #f6dcff #ffffff')
    c = (31, 42)
    ic.glow(oval((32, 24), 22, 16), '#e8b030', 18, .7)
    l = Layer()
    # 葉のうてな
    for x, y, a, L in ((9, 55, 158, 22), (54, 55, 22, 22), (22, 60, 118, 16), (42, 60, 62, 16)):
        leaf(l, (x, y), a, L, L * .46, YOUNG, line=1., ink=INKC)
    bloom(l, c, 28, 9, 4, PU, .54, 8, line=1.0, ink='#160826', seed=4, core=None, point=.10, front=.16, width=1.34)
    cc = (31, 36.4)
    # 花芯: 金の雄しべ
    o = oval(cc, 7.4, 4.6)
    l.fill(o, '#4c1f1c #96501c #d89428 #ffd45c #fff6b8', np.clip(inflate(o, 5, .4) * .9, 0, .99), line=.9, ink='#160826')
    rng = np.random.default_rng(3)
    for i in range(11):
        a = math.radians(-168 + i * 15.6)
        e = (cc[0] + math.cos(a) * (12 + 2 * (i % 2)), cc[1] - 2 + math.sin(a) * (13 + 3 * (i % 2)))
        l.fill(Ribbon([(cc[0] + math.cos(a) * 5, cc[1] - 1), ((cc[0] + e[0]) / 2 + math.cos(a) * 2, (cc[1] + e[1]) / 2), e], 1.2).mask, P.GOLDEN, .62, line=.7, ink='#3a1c20', thr=.42)
        l.fill(oval(e, 2.0, 1.5, math.degrees(a)), P.GOLDEN, .88, line=.8, ink='#3a1c20')
    l.rim('#ffffff', .45)
    l.outline('#12081c', 1.2)
    ic.put(l)
    # 漂う花粉の筋
    f = Layer()
    PO = ramp('#7a4a14 #b87a20 #e8b038 #ffdc70 #fff4b8 #ffffff')
    for p, w, s, ld in (([(-3, 23), (8, 14), (20, 15), (32, 8), (46, 9), (58, 2)], 5.4, 3, -1), ([(4, 36), (12, 27), (22, 24.6), (33, 21), (45, 21), (55, 14), (66, 14)], 4.6, 6, -1), ([(50, 32), (57, 27), (66, 29)], 3.4, 8, -1)):
        wind(f, p, w, PO, seed=s, line=0, tone=.50, dry=1.1, lead=ld, across=2.4, alpha=.85)
    ic.put(f)
    q = [(rng.uniform(3, 61), rng.uniform(3, 34), rng.choice([0, 1, 1, 2])) for _ in range(26)]
    ic.sparks(q, '#fffbe0', '#ffc840')
    return ic


@icon('mokuton/ouka_kekkai')
def ouka_kekkai():
    ic = Icon(ink(SC, 74, (32, 24), 'calm', power=1.1))
    c = (32, 50)
    # 結界の円蓋
    ic.glow(oval((32, 34), 24, 22), '#f078a8', 14, .5)
    dome = cut(oval(c, 30.6, 45), oval(c, 28.4, 43)) * (YY < 52)
    ic.fill(dome, '#d86a98 #ffb8d0 #fff0f4', np.clip(.9 - .6 * grad((8, 10), (58, 40)), 0, .99), thr=.36)
    g = Layer()
    m = oval((32, 54), 30, 8.4)
    g.fill(m, P.LEAF, np.clip(.56 - .035 * (YY - 50) + (noise(5, 4, 2) - .5) * .3, .05, .9), line=1.1, ink=INKC)
    g.fill(cut(oval((32, 54), 25, 6.2), oval((32, 54), 23.4, 5.2)), '#ffb8d0 #fff0f4', .7, thr=.42)
    ic.put(g)
    l = Layer()
    # 幹: 根を張り、ねじれて枝分かれ
    for p, w, s in (([(24, 49), (17, 54), (8, 55)], [7, 4.4, .6], 1), ([(27, 49), (33, 55), (40, 57)], [7, 4.4, .6], 2), ([(25, 50), (24, 57), (20, 61)], [6, 4.4, .6], 3),
                    ([(26, 56), (24, 46), (30, 36), (30, 26)], [12, 8.6, 7.4, 6], 4), ([(33, 36), (42, 30), (50, 22)], [6, 4.4, 2], 5), ([(31, 32), (22, 28), (13, 20)], [6, 4.4, 2], 6), ([(31, 28), (32, 20), (38, 10)], [5, 4, 2], 7)):
        branch(l, p, w, BARK, s, 1., BINK, bias=.02)
    # 満開の花の雲
    BL = BLOSSOM
    for i, (x, y, r, b) in enumerate(((12, 24, 7.4, -.16), (52, 25, 7.6, -.20), (22, 27, 6.4, -.16), (43, 28, 6.2, -.18), (32, 6, 8, -.02), (17, 14, 9.4, .02), (47, 14, 9.4, -.06), (30, 15, 10, .04), (9, 19.6, 6.4, .02), (56, 20, 6.2, -.08), (23, 21.6, 7.4, .03), (40, 21.6, 7.6, -.02))):
        foliage(l, (x, y), r, BL, i + 3, .75, '#a03c70', b, 13, 1.8)
    l.rim('#ffffff', .4)
    l.outline('#1c0a18', 1.2)
    ic.put(l)
    # 守られる者
    n = Layer()
    ninja(n, 'seal', (43, 44.6), .82, scarf_dir=(1, -.4))
    n.rim('#ffe0ea', .7)
    n.outline(INKC)
    ic.put(n)
    k = Layer()
    for x, y, a, L in ((8, 37, 40, 7), (19, 40, -20, 6), (55, 38, 130, 7), (53, 46, 20, 5.4), (11, 47, 70, 6), (57, 50, -20, 6), (21, 58, 20, 7), (42, 60, -30, 6.4)):
        petal(k, (x, y), a, L, L * .74, line=.8, ink='#3a1030')
    ic.put(k)
    ic.sparks([(15, 34, 1), (52, 33, 1), (46, 6, 0), (28, 38, 1), (6, 28, 1)], '#ffffff', '#f49cb4')
    return ic


@icon('mokuton/jujishi_aoarashi')
def jujishi_aoarashi():
    # 大樹がよじれて龍となり、青葉のたてがみを逆立てて敵を巻く
    ic = Icon(ink(SC, 84, (28, 24), 'slash', 30, power=1.15))
    ic.glow(oval((28, 26), 22, 18), '#6ab83a', 16, .55)
    D = ramp('#1c0f16 #3c221c #643e26 #8f5f34 #ba884a #e0b872 #fae6b0')
    bk = Layer()
    rope(bk, [(12, 48), (26, 42), (42, 43), (56, 49)], [10, 12, 12, 11], D, 3, 8, 1.1, BINK, bias=-.24)
    ic.put(bk)
    # 胴の輪の中を吹き上げる青嵐
    gs = Layer()
    for p, w, s in (([(18, 52), (32, 50), (45, 43), (50, 33)], 5, 3), ([(15, 46), (28, 46), (39, 41), (44, 34)], 3.4, 5)):
        wind(gs, p, w, ramp('#1c5030 #3c8c3c #84c848 #ccf07c #f8ffd8'), seed=s, line=0, tone=.6, dry=.8, lead=-1)
    ic.put(gs)
    ic.glow(oval((36, 44), 10, 6), '#a8f060', 8, .5)
    l = Layer()
    r = rope(l, [(44, 21), (56, 27), (61, 38), (54, 50), (38, 57), (20, 57), (8, 50), (7, 44)], [15, 15.6, 15, 14, 13, 11, 7.4, 1], D, 5, 8, 1.1, BINK, bias=.02)
    # 背の青葉
    for u in np.linspace(.06, .74, 10):
        c, t, wd = r.at(u)
        t = np.array(t)
        q = np.array([t[1], -t[0]])
        b = np.array(c) + q * wd * .42
        a = math.degrees(math.atan2(q[1] * .8 + t[1] * .6, q[0] * .8 + t[0] * .6))
        leaf(l, tuple(b + (q * .8 + t * .6) * 3.6), a, 11, 5.6, YOUNG, line=.8, ink=INKC)
    # たてがみ(葉の房)
    for x, y, a, L in ((42, 14, -8, 19), (44, 19, 14, 18), (41, 9, -32, 17), (43, 25, 38, 16), (36, 6, -54, 14), (41, 29, 50, 13), (48, 12, -20, 13), (47, 23, 28, 13)):
        leaf(l, (x, y), a, L, L * .40, YOUNG, line=.9, ink=INKC)
    dragon_head(l, (26, 22), 1.02, 8, flip=True, rmp=D, horn=D, mane=YOUNG, eye_c=('#d8f03c', '#ffffe0'), mouth=ramp('#1a0a10 #5a1c1c #a83c2c #e88a5c'), teeth=P.BONE, bias=.06, scales=False, whisk=False, line=1., )
    # 枝角の葉と、蔓の髭
    for x, y, a, L in ((40, 3, -40, 9), (49, 5, 0, 9), (46, -1, -60, 8)):
        leaf(l, (x, y), a, L, L * .5, YOUNG, line=.8, ink=INKC)
    for p in ([(8, 20), (3, 22), (2, 30), (6, 33)], [(11, 24), (8, 32), (12, 38)]):
        vine(l, p, [2.6, 2.2, 1.8, .6], 3, ink=INKC, leaves=0, line=.8)
    l.rim('#fdf6d0', .45)
    l.outline(INKC, 1.3)
    ic.put(l, shadow=.3)
    k = Layer()
    for x, y, a, L in ((14, 8, 20, 7), (5, 40, 70, 7), (24, 60, -10, 7), (60, 60, 40, 7), (22, 3, -30, 6)):
        leaf(k, (x, y), a, L, L * .5, YOUNG, line=.8, ink=INKC)
    ic.put(k)
    return ic


@icon('mokuton/gojuunotou')
def gojuunotou():
    # 逢魔が時の五重塔。真ん中を金の心柱が貫いて落ち、足もとから木の蓮がひらく
    ic = Icon(ink(SC, 58, (32, 22), 'sky', 4, rmp='#120e2c #2a2252 #5a3a6a #a8584e #ec9048 #ffd890', power=1.2))
    ic.glow(oval((32, 30), 22, 26), '#ffb050', 16, .5)
    TI = '#160810'
    YANE = ramp('#120e1e #241c34 #3c3250 #5c5072 #8c80a0 #c8c0d4')
    SHU = ramp('#35091c #7a1420 #b82c22 #e85a34 #ff9a64 #ffd8a0')
    t = Layer()
    for k in range(5):
        y, w = 47.5 - 8.8 * k, (15.5, 13.6, 11.8, 10.2, 8.8)[k]
        # 白壁と朱の柱
        t.fill(poly([(32 - w * .60, y), (32 + w * .60, y), (32 + w * .56, y - 5.4), (32 - w * .56, y - 5.4)]), P.WASHI, np.clip(.52 - .016 * (XX - 32), 0, .95), line=.8, ink=TI)
        for x in (-.54, -.27, .27, .54):
            t.fill(poly([(32 + w * x - .8, y), (32 + w * x + .8, y), (32 + w * x * .95 + .8, y - 5.4), (32 + w * x * .95 - .8, y - 5.4)]), SHU, .56 - .1 * (x > 0))
        # 反った屋根
        r = w * 1.36
        rf = blob([(32 - r, y - 5.6, 1), (32 - r * .56, y - 7.0), (32 - w * .46, y - 9.6, 1), (32 + w * .46, y - 9.6, 1), (32 + r * .56, y - 7.0), (32 + r, y - 5.6, 1), (32 + r * .5, y - 4.0), (32 - r * .5, y - 4.0)])
        t.fill(rf, YANE, np.clip(.56 - .020 * (XX - 32) - .05 * (YY - y + 7), 0, .95), line=.9, ink=TI)
        t.fill(poly([(32 - r * .84, y - 4.9), (32 + r * .84, y - 4.9), (32 + r * .74, y - 4.1), (32 - r * .74, y - 4.1)]), SHU, .74 - .012 * (XX - 32))
    t.rim('#ffd8a0', .5)
    t.outline(TI, 1.2)
    ic.put(t, shadow=.35)
    # 蓮の花びら
    HA = ramp('#4a0e18 #96241e #d8502c #ffa05c #ffdca8 #fff8e0')
    h = Layer()
    for a, L, wd in ((-172, 29, 11), (-8, 29, 11), (-153, 25, 11), (-27, 25, 11), (-131, 18, 10), (-49, 18, 10)):
        q = math.radians(a)
        leaf(h, (32 + math.cos(q) * (L / 2 + 2), 60.5 + math.sin(q) * (L / 2 + 2)), a, L, wd, HA, line=1., ink='#2a0610')
    h.rim('#fff4d0', .5)
    h.outline('#2a0610', 1.2)
    ic.put(h, shadow=.3)
    # 心柱と相輪
    g = Layer()
    g.fill(Ribbon([(32, 56), (32, 5)], [4.6, 4.0]).mask, P.GOLDEN, np.clip(.72 - .10 * (XX - 32), 0, 1), line=.9, ink=TI)
    for i in range(5):
        g.fill(oval((32, 8.4 - 1.9 * i + 2), 3.6 - .4 * i, .8), P.GOLDEN, .82, line=.6, ink=TI)
    g.rim('#ffffff', .5)
    ic.put(g)
    ic.glow(oval((32, 55), 9, 5), '#fff0a0', 9, .8)
    ic.sparks([(18, 47, 1), (47, 46, 1), (25, 40, 0), (40, 41, 0), (9, 30, 1), (55, 27, 1), (32, 57, 2)], '#fffbe0', '#ffb040')
    return ic


@icon('mokuton/daijukai')
def daijukai():
    # 森が津波となって右から巻き上がり、里を呑む
    ic = Icon(ink(SC, 94, (14, 34), 'sky', 6, rmp='#0a1418 #12241f #1e3a28 #33582f #5c8038 #a0b050', power=1.3))
    ic.glow(oval((12, 46), 18, 10), '#e8ec70', 14, .55)
    h = Layer()
    for k, (y, w) in enumerate(((39, 8.6), (45.4, 11.4), (52, 14.4))):
        x = 11
        h.fill(poly([(x - w * .28, y), (x + w * .28, y), (x + w * .28, y + 7), (x - w * .28, y + 7)]), P.WASHI, .60 - .03 * (XX - x), line=.9, ink=INKC)
        h.fill(disc((x, y + 3.6), 1.1), '#ffb040', .9, thr=.4)
        rf = blob([(x - w * .56, y - .4, 1), (x - w * .26, y - 2.6), (x - w * .14, y - 5, 1), (x + w * .14, y - 5, 1), (x + w * .26, y - 2.6), (x + w * .56, y - .4, 1), (x, y + .8)])
        h.fill(rf, ramp('#1a1838 #2c3060 #4a5490 #7c8cc0 #b8c8e8'), np.clip(.62 - .05 * (XX - x), 0, .95), line=1., ink=INKC)
    h.fill(Ribbon([(11, 34.6), (11, 28)], [1.8, .6]).mask, P.GOLD, .7, line=.7, ink=INKC)
    ic.put(h)
    l = Layer()
    TREE = lambda x, y, H, r, s, b, lean=0: (branch(l, [(x, y), (x + lean * .5, y - H * .5), (x + lean, y - H)], [4.4, 3.6, 2.6], BARK, s, 1., BINK, bias=b), foliage(l, (x + lean - r * .5, y - H + 1), r * .8, YOUNG, s + 1, 1., INKC, b - .06, 9, 1.5, 1.1),
                                              foliage(l, (x + lean + r * .55, y - H), r * .8, YOUNG, s + 2, 1., INKC, b - .10, 9, 1.5, 1.1), foliage(l, (x + lean, y - H - r * .5), r, YOUNG, s + 3, 1., INKC, b, 11, 1.6, 1.2))
    # 波の背に乗って押し寄せる木々
    TREE(62, 30, 14, 6.4, 4, -.14)
    for x, y, H, r, s, b, ln in ((52, 22, 12, 6.6, 7, -.02, -2), (38, 17, 9, 5.6, 11, .02, -3), (25, 16, 6, 4.4, 15, .04, -3)):
        TREE(x, y, H, r, s, b, ln)
    RT = [([(72, 50), (60, 30), (45, 19), (29, 18), (20, 27), (23, 35), (29, 32)], [18, 15, 12, 10, 7.4, 4.6, 1], 3, -.02),
          ([(70, 68), (57, 47), (44, 35), (32, 33), (26, 41), (30, 47), (35, 44)], [16, 14, 12, 9, 7, 4, 1], 5, .03),
          ([(58, 74), (49, 60), (39, 51), (29, 51), (24, 57), (28, 62)], [13, 12, 9.6, 7.4, 5, 1], 7, .07)]
    for p, w, s, b in RT:
        g = Layer()
        rope(g, p, w, BARK, s, 10, 1.2, BINK, bias=b, grain=.18)
        r = Ribbon(p, w)
        for u in (.42, .57, .70):
            c, t, wd = r.at(u)
            t = np.array(t)
            q = np.array([-t[1], t[0]])
            e = np.array(c) - q * wd * .3
            branch(g, [tuple(e), tuple(e - q * 3.4 + t * 3), tuple(e - q * 2.6 + t * 8)], [3.6, 2.6, .4], BARK, s, .9, BINK, bias=b + .06)
        for u, L in ((.16, 10), (.30, 10), (.50, 8)):
            c, t, wd = r.at(u)
            t = np.array(t)
            q = np.array([t[1], -t[0]])
            for k_ in (-.6, .5):
                b_ = np.array(c) + q * wd * .34
                a = math.degrees(math.atan2(q[1] + t[1] * k_, q[0] + t[0] * k_))
                leaf(g, tuple(b_ + q * 3 + t * k_ * 4), a, L, L * .54, YOUNG, line=.8, ink=INKC)
        g.rim('#fdf0c0', .4)
        g.outline(BINK, 1.2)
        l._over(g.rgb, g.a)
        l.hi = np.maximum(l.hi, g.hi)
    ic.put(l, shadow=.25)
    k = Layer()
    for i, (x, y, r) in enumerate(((38, 65, 5), (48, 62, 6.4), (60, 60, 7))):
        foliage(k, (x, y), r, YOUNG, i + 9, 1.1, INKC, .0, 10, 1.6, 1.2)
    slab(k, quad((8, 63.4), 16, 6, 6, 3, .1), 1.8, CLAY, 3, 1., INKC, bias=-.1)
    slab(k, quad((23, 63.6), 11, 6, -14, 4, .1), 1.8, CLAY, 4, 1., INKC, bias=-.05)
    for x, y, a, L in ((6, 14, 30, 8), (12, 23, -20, 7), (5, 30, 160, 6), (17, 7, 200, 6)):
        leaf(k, (x, y), a, L, L * .5, YOUNG, line=.8, ink=INKC)
    ic.put(k)
    ic.sparks([(9, 8, 1), (21, 45, 1), (4, 38, 0)], '#fbffd8', '#a0d850')
    return ic


@icon('mokuton/takageta')
def takageta():
    # 一本歯の高下駄。朱の鼻緒の台が大きく手前に、歯は節を刻んで地までのびる
    ic = Icon(ink(SC, 73, (34, 20), 'burst', power=1.05))
    ic.glow(oval((34, 24), 20, 18), '#c8e070', 16, .55)
    KI = ramp('#2a1410 #5c3420 #96602e #cc9450 #f0c884 #fff0c4')
    SHU = ramp('#35091c #7a1420 #b82c22 #e85a34 #ff9a64 #ffd8a0')
    TI = '#160a08'
    # 歯（奥へすぼまる一本の柱）
    h = Layer()
    h.fill(poly([(25, 33), (43, 33), (38.5, 66), (29.5, 66)]), KI, np.clip(.66 - .042 * (XX - 33) - .004 * (YY - 33), .08, .95), line=1., ink=TI)
    for y, w in ((40, 8.4), (47.5, 7.4), (55, 6.4)):
        h.fill(poly([(34 - w - .6, y), (34 + w + .6, y), (34 + w + .2, y + 3.2), (34 - w - .2, y + 3.2)]), SHU, np.clip(.62 - .035 * (XX - 33), .1, .95), line=.8, ink=TI)
    h.rim('#fff0c0', .45)
    h.outline(TI, 1.2)
    ic.put(h, shadow=.3)
    # 台
    d = Layer()
    d.fill(poly([(5, 27), (40, 34), (39, 39.5), (8, 32.5)]), KI, np.clip(.34 - .004 * (XX - 5), .1, .9), line=1., ink=TI)
    d.fill(poly([(40, 34), (60, 21), (57.6, 26.4), (39, 39.5)]), KI, .20, line=1., ink=TI)
    d.fill(poly([(5, 27), (26, 15), (60, 21), (40, 34)]), KI, np.clip(.74 + .010 * (24 - YY) - .10 * (np.abs(np.sin(XX * .55 + YY * 1.05)) < .22), 0, .97), line=1., ink=TI)
    d.rim('#fff6d8', .5)
    d.outline(TI, 1.2)
    ic.put(d, shadow=.35)
    # 鼻緒
    o = Layer()
    for p in ([(17.5, 25), (25, 13), (36, 10), (45, 15.5), (50, 22.5)], [(17.5, 25), (29, 23), (38, 21.4), (41.6, 25), (42, 30.6)]):
        r = Ribbon(p, [4.2, 5.4, 6, 5.6, 4.6])
        o.fill(r.mask, SHU, inflate(r.mask, 3.2), line=1., ink='#2a0610')
    o.fill(disc((17.5, 24.8), 3.3), ramp('#0a0608 #1c1418 #3c2e34 #7c6a70'), inflate(disc((17.5, 24.8), 3.3), 3), line=.9, ink='#0a0406')
    o.rim('#ffe0b0', .5)
    o.outline('#2a0610', 1.1)
    ic.put(o, shadow=.3)
    # 木屑と若葉
    k = Layer()
    for x, y, a, L in ((9, 13, 35, 8), (53, 9, -30, 7.4), (52, 44, 60, 8), (13, 46, 130, 8), (20, 57, 20, 6.4), (49, 57, -25, 7)):
        leaf(k, (x, y), a, L, L * .5, YOUNG, line=.8, ink=INKC)
    ic.put(k)
    ic.sparks([(24, 8, 1), (56, 34, 1), (10, 38, 0), (46, 50, 0)], '#ffffff', '#f0e890')
    return ic
