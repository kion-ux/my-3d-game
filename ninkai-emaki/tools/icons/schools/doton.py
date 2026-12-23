"""土遁の10枚。焦げ茶の地に、黄土→日なたの岩肌。面で割った石の陰影が主役で、差し色は眼光と地底の赤だけ。"""
from nkicon import *
from nkicon.more_1 import *


SC = 'doton'
INKC = '#0e0709'
DUST = ramp('#2c1c1a #4c3428 #745240 #9c7656 #c4a07a #e8cfa8')


def crumbs(l, pts_, rmp=CLAY, seed=0, bias=.05):
    for i, (x, y, r) in enumerate(pts_):
        chunk(l, (x, y), r, seed + i, rmp, 5 if r < 2.4 else 6, line=.8, ink=INKC, bias=bias, cracks=0)


def tuft(l, c, r, n=5, seed=0, rmp=P.LEAF):
    """岩の上の草。"""
    rng = np.random.default_rng(seed)
    for i in range(n):
        a = math.radians(-90 + (i - (n - 1) / 2) * 26 + rng.uniform(-8, 8))
        e = (c[0] + math.cos(a) * r, c[1] + math.sin(a) * r)
        l.fill(Ribbon([(c[0] + (i - n / 2) * r * .22, c[1]), e], [r * .36, .3]).mask, rmp, .5 + rng.uniform(-.1, .35), line=.6, ink=INKC, thr=.42)


@icon('doton/ishitsubute')
def ishitsubute():
    ic = Icon(ink(SC, 4, (38, 28), 'slash', -34, power=1.1))
    d = np.array([.82, -.57])
    q = np.array([.57, .82])
    S_ = [((41, 25), 13.4, 5), ((21, 14.5), 6.0, 2), ((24, 45), 8.4, 9), ((51, 50), 6.4, 4), ((8.5, 31), 3.6, 7)]
    for i, (c, r, s) in enumerate(S_):
        c = np.array(c, float)
        for o, w in ((-.6, .42), (0, .55), (.6, .42)):
            L = r * (2.6 if o else 3.2)
            swoosh(ic, [tuple(c + q * r * o), tuple(c + q * r * o * .9 - d * L * .55), tuple(c + q * r * o * .6 - d * L)], [r * w, r * w * .8, .4], P.SAND, s + int(w * 10), .55, .42)
    l = Layer()
    for c, r, s in S_[1:]:
        chunk(l, c, r, s, ROCKY, 7, line=1., ink=INKC, bias=-.04)
    chunk(l, *S_[0][:2], S_[0][2], ROCKY, 8, line=1.1, ink=INKC, bias=.03, cracks=3)
    l.rim('#fff2d0', .5)
    l.outline(INKC, 1.2)
    ic.put(l, shadow=.35)
    k = Layer()
    crumbs(k, [(57, 13, 1.6), (56, 33, 1.8), (33, 7, 1.5), (37, 52, 1.7), (11, 50, 1.8), (30, 31, 1.4), (45, 41, 1.5), (13, 23, 1.2)], ROCKY, 3)
    ic.put(k)
    return ic


@icon('doton/tsuchikabe')
def tsuchikabe():
    # 地を割ってせり上がる鬼瓦の壁
    ic = Icon(ink(SC, 14, (32, 26), 'burst', power=1.1))
    ic.glow(oval((32, 50), 26, 10), '#c98a3c', 14, .55)
    l = Layer()
    w = poly([(9, 12), (18, 8.4), (32, 7), (46, 8.4), (55, 12), (58, 60), (6, 60)])
    ly = (YY + .010 * (XX - 32) ** 2 + (noise(11, 4, 2) - .5) * 2.4) / 5.2
    f = noise(5, 7, 3)
    t = .44 + .22 * (.5 - np.abs((ly % 1) - .42)) + (np.floor(ly) % 3 - 1) * .055 - .010 * (XX - 32) - .22 * grad((32, 20), (32, 62)) + (f - .5) * .20
    l.fill(w, CLAY, np.clip(t, .04, .95), line=1.2, ink=INKC)
    l.fill(w * ((ly % 1) < .13), CLAY, .10, thr=.45)
    l.fill(w * ((ly % 1) > .13) * ((ly % 1) < .30), CLAY, .84, thr=.55)
    # 笠石の瓦
    for i in range(7):
        a = -3 + i
        x = 32 + a * 7.4
        y = 9.6 + .10 * a * a * 2.2
        slab(l, quad((x, y), 8, 6.6, a * 2.4, i, .07), 1.6, ROCKY, i, 1., INKC, bias=.04 - .025 * a)
    # 割れ目
    for p in ([(13, 60), (15, 50), (11.6, 44), (14, 37)], [(50, 60), (48, 52), (52, 45), (50, 38), (52, 33)]):
        l.fill(zig(p, [2.2, 1.7, 1.2, .5]), CLAY, .03, thr=.45)
    oni_face(l, (32, 31.5), 1.06, ROCKY, ink=INKC, line=1.1, bias=.05)
    l.rim('#fff0c8', .45)
    l.outline(INKC, 1.2)
    ic.put(l)
    ic.glow(union(disc((25, 31.6), 1.8), disc((39, 31.6), 1.8)), '#ff8a20', 5, .6)
    g = Layer()
    for x, y, w_, h, r, s in ((5, 56, 13, 9, -28, 1), (59, 56, 13, 9, 26, 2), (16, 60, 12, 8, -12, 3), (48, 60, 12, 8, 14, 4)):
        slab(g, quad((x, y), w_, h, r, s, .12), 2, CLAY, s, 1., INKC, bias=-.02, crack=1)
    dust(g, [(24, 60, 5), (40, 60, 5), (32, 61, 5.6), (9, 62, 4), (56, 62, 4)], DUST, seed=3, ink=INKC, bias=.08)
    ic.put(g)
    k = Layer()
    crumbs(k, [(6, 42, 1.9), (59, 40, 2.1), (3.5, 30, 1.3), (60.5, 26, 1.4), (12, 5, 1.2)], CLAY, 4)
    ic.put(k)
    return ic


@icon('doton/ganken')
def ganken():
    # 地面から斜めに突き上げる岩の拳
    ic = Icon(ink(SC, 24, (40, 24), 'slash', -48, power=1.25))
    A = 38
    at = (24.5, 49)
    K = 1.60
    T = lambda p: move(p, at, A, K)
    for o, a, L, w, s in ((-13, -9, 20, 5, 1), (13.6, -8, 18, 5, 2), (-17, -5, 13, 3, 3), (18, -4, 12, 3, 5)):
        swoosh(ic, T([(o, a), (o, a + L * .5), (o * .9, a + L)]), [w, w, .5], P.SAND, s, .55, .5)
    RK = ramp('#1d1820 #3c3236 #625450 #8c7c6c #b8a68c #dccca8 #fbf0d0')
    l = Layer()
    # 地から伸びる腕: 重なる岩の節
    for i, (y0, y1, w) in enumerate(((12, 4, 15.4), (6, -2.6, 13.6))):
        slab(l, T([(-w / 2, y0), (w / 2, y0 + .6), (w / 2 - .7, y1), (0, y1 - 1), (-w / 2 + .7, y1)]), 2.4, RK, 1 + i, 1.2, INKC, bias=-.18 + .06 * i, crack=2)
    h = Layer()
    hand(h, 'fist', at, A, K, skin=RK, glove=None, arm=None, plate=False, line=1.15)
    m = h.hi.copy()
    rockify(h, m, 5, 20, .5, [(T([(-7.6, -17), (-5.6, -13), (-7.4, -9.6)]), [1.6, 1.3, .4]), (T([(3.6, -18), (2, -14.6), (4, -11), (2.6, -8.4)]), [1.6, 1.4, 1.2, .4]), (T([(-5.6, -6), (-2.4, -3.4), (1, -5)]), [.5, 1.4, .4])], RK)
    h.rim('#fff6dc', .6)
    l._over(h.rgb, h.a)
    l.hi = np.maximum(l.hi, h.hi)
    l.outline(INKC, 1.4)
    ic.glow(l.hi, '#d8903c', 12, .6)
    ic.put(l, shadow=.3)
    g = Layer()
    for x, y, w, h_, r, s in ((6, 47, 12, 9, 38, 1), (31, 60, 13, 8, -24, 2), (4, 60, 10, 9, 14, 3), (17, 62, 12, 7, 4, 5)):
        slab(g, quad((x, y), w, h_, r, s, .13), 2, CLAY, s, 1., INKC, crack=1)
    dust(g, [(40, 61, 4.6), (48, 62, 3.6), (3, 53, 3.4)], DUST, seed=3, ink=INKC, bias=.05)
    ic.put(g)
    k = Layer()
    crumbs(k, [(60, 17, 2.0), (55, 6, 2.0), (61, 36, 2.0), (27, 6, 2.0), (55, 46, 2.2), (14, 24, 2.0), (18, 12, 1.5)], ROCKY, 6)
    ic.put(k)
    return ic


@icon('doton/iwayari')
def iwayari():
    # 手前へ向けて次々と突き出す岩の槍。先頭が敵を打ち上げる
    ic = Icon(ink(SC, 34, (38, 30), 'burst', power=1.15))
    ic.glow(oval((36, 50), 26, 12), '#c98a3c', 16, .6)
    RK = ramp('#22131a #40262a #6a4236 #946246 #c08c5c #e4bc82 #fdeec4')
    bk = Layer()
    for b, t, w, s in (((24, 64), (17, 30), 12, 1), ((34, 64), (33, 22), 13, 2), ((50, 64), (59, 25), 13, 3)):
        spike(bk, b, t, w, s, RK, line=1., ink=INKC, bias=-.24)
    bk.outline(INKC)
    ic.put(bk)
    n = Layer()
    ninja(n, 'float', (17.5, 15), .92, -118, flip=True, rmp=P.CLOTH, scarf=P.RED, scarf_dir=(.2, -1))
    n.rim('#ffe0a0', .6)
    n.outline(INKC)
    ic.put(n)
    l = Layer()
    for b, t, w, s in (((16, 66), (9, 40), 12, 5), ((57, 68), (64, 39), 13, 8), ((29, 67), (25.5, 32), 15, 6), ((43, 69), (47, 3), 24, 7)):
        spike(l, b, t, w, s, RK, line=1.2, ink=INKC, bias=.02, notch=2.6)
    l.rim('#fff0c0', .5)
    l.outline(INKC, 1.2)
    ic.put(l, shadow=.3)
    f = Layer()
    for x, y, w, h, r, s in ((8, 59, 12, 7, 12, 1), (56, 59, 12, 7, -14, 2)):
        slab(f, quad((x, y), w, h, r, s, .13), 1.8, CLAY, s, 1., INKC, crack=1, bias=-.05)
    dust(f, [(17, 61, 4.6), (28, 62, 5), (39, 61, 4.8), (48, 62, 4.6)], DUST, seed=6, ink=INKC, bias=.06)
    crumbs(f, [(36, 11, 2.0), (57, 11, 2.2), (31, 25, 1.6), (4, 31, 1.7), (60, 20, 1.4), (39, 32, 1.6)], RK, 4)
    ic.put(f)
    return ic


@icon('doton/moguri')
def moguri():
    # 地の断面。敵の足の下を、忍びが土を割って泳ぐ
    ic = Icon(ink(SC, 44, (30, 8), 'sky', 2, rmp='#0a0c1a #121628 #1e2438 #30384e #4a5468 #6c7480', power=.9))
    l = Layer()
    top = [(-3, 21), (6, 20.6), (13, 19), (20, 13.6), (28, 10.6), (36, 13), (42, 18.4), (50, 20.6), (67, 21)]
    c = [tuple(v) for v in curve(top)]
    s = poly(c + [(67, 67), (-3, 67)])
    sy = np.interp(XX, [v[0] for v in c], [v[1] for v in c])
    dp = YY - sy
    f = noise(9, 5, 3)
    ly = (dp + (f - .5) * 6) / 9.
    t = .50 - .0075 * dp + .12 * ((np.floor(ly) % 2) - .5) + (noise(4, 8, 2) - .5) * .22
    l.fill(s, ramp('#1c0e14 #34191a #552c20 #7a4528 #a06434 #c88c4c'), np.clip(t, .05, .92), line=1.1, ink=INKC)
    l.fill(s * (np.abs(ly % 1 - .5) < .07) * (dp > 6), '#1c0e14 #34191a', .7, thr=.5)
    ic.put(l)
    # 掘り抜いた跡(暗い洞と崩れる土)
    h = Layer()
    tn = Ribbon([(-6, 54), (8, 51), (22, 45), (36, 39), (48, 34)], [19, 20, 21, 20, 13])
    h.fill(warp(tn.mask, 1.4, 6, 3), '#0a0510 #120a12 #1e0e14 #30171a', np.clip(.10 + .6 * np.abs(tn.v) ** 3, 0, .95), line=1.3, ink='#d8a460')
    ic.put(h)
    ic.glow(oval((49, 33), 4, 8, -20), '#ffb050', 7, .45)
    # 埋もれた石
    k = Layer()
    for x, y, r, s_ in ((55, 48, 4.4, 2), (44, 58, 3.6, 3), (59, 30, 2.8, 4), (8, 32, 3.4, 5), (26, 60, 2.6, 6), (60, 60, 3, 8)):
        chunk(k, (x, y), r, s_, ROCKY, 7, line=.9, ink='#1c0e14', bias=-.10)
    ic.put(k)
    # 地表: 草と、ひび割れて盛り上がる土
    g = Layer()
    e = Ribbon(top, 3.4)
    g.fill(e.mask, P.LEAF, np.clip(.56 + .34 * -e.v + .12 * np.sin(XX * 2.1), .1, .95), line=.9, ink=INKC)
    for i, x in enumerate(range(1, 64, 3)):
        y = float(np.interp(x, [v[0] for v in c], [v[1] for v in c]))
        g.fill(Ribbon([(x, y + .6), (x + (1.2 if i % 2 else -1), y + 3.6 + (i * 7 % 3) * .5)], [2, .4]).mask, P.LEAF, .46, thr=.42)
    for p in ([(24, 10), (25.6, 14), (23.4, 17.4), (26, 22)], [(33, 11), (31.4, 15.4), (34, 19)]):
        g.fill(zig(p, [2.6, 2.0, 1.2, .5]), '#1c0e14', .5, thr=.45)
    ic.put(g)
    # 気づかぬ敵の足
    b = Layer()
    for x in (47.5, 56.5):
        r = Ribbon([(x + .6, -4), (x + .2, 7), (x, 16.4)], [8.6, 7.4, 5.2], cap=False)
        b.fill(r.mask, P.NAVY, np.clip(inflate(r.mask, 3.6, .4) * .84 + .04, 0, .99), line=.9, ink=INKC)
        w = r.mask * (YY > 8.6)
        b.fill(w, P.BANDAGE, np.clip(inflate(r.mask, 3, .4) * .72 - .24 * (((YY + XX * .3) / 2.6) % 1 < .3), 0, .99))
        ft = blob([(x - 2.8, 15, 1), (x + 2.4, 15, 1), (x + 2.8, 19.8, 1), (x - 6.4, 19.8, 1), (x - 5.6, 17.2)])
        b.fill(ft, P.CLOTH, np.clip(inflate(ft, 2, .3) * .8 + .08, 0, .99), line=.9, ink=INKC)
        b.fill(Ribbon([(x - 6.6, 20), (x + 3, 20)], 1.5).mask, P.WASHI, .55, line=.6, ink=INKC)
    b.rim('#c8d0e0', .4)
    ic.put(b)
    n = Layer()
    ninja(n, dict(POSES['dash'], el=(13.6, -8.6), hl=(20, -11), er=(13.4, -3.6), hr=(20.4, -5.2)), (27, 43.5), 1.22, -14, scarf_dir=(-1, .18))
    n.rim('#ffd890', .65)
    n.outline(INKC)
    ic.put(n)
    d = Layer()
    crumbs(d, [(54, 26, 1.9), (56, 38, 1.8), (51, 44, 1.5), (18, 34, 1.5), (12, 42, 1.4), (17, 8, 1.7), (38, 7, 1.7), (28, 5, 1.4)], CLAY, 2)
    ic.put(d)
    return ic


@icon('doton/doronuma')
def doronuma():
    # 渦を巻く底なしの泥に、手だけが残る
    ic = Icon(ink(SC, 54, (32, 22), 'calm', power=1.5))
    c = np.array([31., 47.])
    k = .46
    dx, dy = XX - c[0], (YY - c[1]) / k
    d = np.hypot(dx, dy)
    th = np.arctan2(dy, dx)
    l = Layer()
    m = oval(c, 37, 18.5) + 0
    MD = ramp('#170b0c #321b16 #55321f #80502b #ad763e #d9a560 #fae0a4')
    # 二本の腕を持つ渦。うねの上面だけが濡れて光る
    x = (np.log(np.maximum(d, 2) / 6) * 1.55 - th / TAU * 2 + (noise(10, 5, 2) - .5) * .22) % 1
    t = .30 + .34 * np.sin(np.clip(x / .62, 0, 1) * math.pi) - .10 * (x > .62) - .05 * np.clip(d / 34, 0, 1)
    t = np.where((x > .16) & (x < .30) & (np.sin(th - .5) < .55), .84, t)
    t = np.where((x > .18) & (x < .25) & (np.sin(th - .2) < .0), .98, t)
    t = np.where((x > .66) & (x < .82), .06, t)
    l.fill(m, MD, np.clip(t, .03, .99), line=1.2, ink=INKC)
    l.fill(oval((31, 47.6), 13, 5.6), MD, .03, line=.8, ink=INKC)
    ic.put(l)
    s = Layer()
    # 半ば沈んだ菅笠(骨の筋と笠縁)
    hc = (52.6, 40)
    T = lambda p: move(p, hc, 20, 1.12)
    hat = blob(T([(-9, 3.4, 1), (-4.6, -1.6), (0, -6.6, 1), (4.6, -1.6), (9, 3.4, 1), (4, 5.4), (-4, 5.4)]))
    ap = T([(0, -6.6)])[0]
    a = np.arctan2(YY - ap[1], XX - ap[0])
    r_ = np.hypot(XX - ap[0], YY - ap[1])
    ST = ramp('#3a2016 #64401f #92642c #c0903f #e4be66 #f8e6a0')
    s.fill(hat, ST, np.clip(.86 - .30 * np.clip((a - math.radians(85)) * -1 / .8 + .5, 0, 1) - .40 * ((a * 2.6) % 1 < .26) - .14 * ((r_ / 3.2) % 1 < .22), .05, .98), line=1., ink=INKC)
    s.fill(Ribbon(T([(-9, 3.2), (0, 5.4), (9, 3.2)]), 1.7).mask, ST, .97, line=.7, ink=INKC)
    s.fill(disc(ap, 1.3), P.RED, .7, line=.7, ink=INKC)
    ln = blob([(40, 46), (45, 43.6), (52, 45.6), (59, 46.4), (64, 49), (54, 52), (43, 50)])
    s.fill(ln, MD, np.clip(.62 - .07 * (YY - 44), .1, .9), line=.8, ink=INKC)
    s.fill(Ribbon([(43, 45.4), (50, 46.2), (58, 47.8)], [.5, 1.4, .5]).mask, MD, .97, thr=.42)
    ic.put(s)
    h = Layer()
    hand(h, 'spread', (31.6, 40.6), -9, .99, view='palm', arm_len=16)
    h.rim('#ffe0b0', .5)
    # 手首から這い上がる泥
    mu = blob([(21, 53), (23, 45), (24.6, 41.6), (27, 44.6), (30, 38, 1), (32.6, 43.6), (36, 40), (38.4, 45), (41, 53)])
    h.fill(mu, MD, np.clip(inflate(mu, 5, .5) * .8 + .04, .05, .95), line=.9, ink=INKC)
    h.fill(Ribbon([(27.4, 45), (30, 40.4), (31.6, 44)], [.5, 1.3, .5]).mask, MD, .97, thr=.45)
    h.clip(1 - (YY > 47.6) * (1 - oval((31, 47), 12, 5.4)))
    h.outline(INKC, 1.2)
    ic.put(h)
    g = Layer()
    # 口の手前の縁
    lp = cut(oval((31, 48.6), 15, 7), oval((31, 46.4), 12.4, 5.2)) * (YY > 47)
    g.fill(lp, MD, np.clip(.80 - .012 * (XX - 14) - .06 * (YY - 50), .1, .98), line=.9, ink=INKC)
    for p, w_ in (([(23.6, 17), (23, 22), (23.6, 26)], 2.2), ([(41.4, 21), (41.8, 27)], 2.0)):
        g.fill(Ribbon(p, [w_, w_ * .7, w_ * 1.2]).mask, MD, .56, line=.7, ink=INKC)
    # ぬめる泡: 平たい半球に、強い照りひとつ
    for x, y, r in ((10.5, 45, 4.4), (16, 57, 3.4), (49, 58.4, 3.6), (31, 60.4, 2.0), (22.6, 61, 1.5), (59, 53, 1.7)):
        b = disc((x, y), r) * (YY < y + r * .42)
        g.fill(oval((x, y + r * .42), r * 1.35, r * .36), MD, .08, thr=.4)
        g.fill(b, MD, np.clip(.30 + .30 * ((YY - y) / r) - .16 * ((XX - x) / r), .08, .8), line=.9, ink=INKC)
        g.fill(oval((x - r * .34, y - r * .36), max(.8, r * .30), max(.8, r * .22), -30), '#ffffff #fff6dc', .5, thr=.45)
        if r > 3:
            g.fill(cut(disc((x, y), r * .80), disc((x - r * .24, y - r * .24), r * .82)), MD, .82, thr=.5)
    ic.put(g)
    return ic


@icon('doton/iwayoroi')
def iwayoroi():
    # 岩の手甲を十文字に組んで受け止める
    ic = Icon(ink(SC, 64, (32, 28), 'burst', power=1.1))
    ic.glow(disc((32, 24), 17), '#e09a40', 18, .65)
    l = Layer()
    bd = blob([(4, 67, 1), (7, 50), (16, 42), (32, 38), (48, 42), (57, 50), (60, 67, 1)])
    l.fill(bd, P.CLOTH, inflate(bd, 9, .8) * .7, line=1., ink=INKC)
    for sg, b in ((-1, .02), (1, -.14)):
        F = lambda p: [(32 + sg * x, y) for x, y in p]
        slab(l, F([(13, 40), (24, 36), (32, 43), (32, 54), (22, 52)]), 2.4, ROCKY, 3 + sg, 1.1, INKC, bias=b, crack=1)
        slab(l, F([(10, 34), (21, 29), (30, 34), (31, 43), (20, 43)]), 2.4, ROCKY, 5 + sg, 1.1, INKC, bias=b + .06, crack=1)
    # 兜: 鉢・錣・吹返し・三日月の前立
    hd = blob([(21, 22), (26, 14), (32, 12), (38, 14), (43, 22), (41, 33), (36, 39), (28, 39), (23, 33)])
    l.fill(hd, '#0a0608 #1a1014 #2a1c1e', inflate(hd, 6, .5) * .6, line=1., ink=INKC)
    for sg, b in ((-1, .02), (1, -.14)):
        F = lambda p: [(32 + sg * x, y) for x, y in p]
        slab(l, F([(9, 20), (15, 25), (18.4, 36), (11, 38), (7, 30)]), 1.7, ROCKY, 12 + sg, 1., INKC, bias=b)
        slab(l, F([(9.6, 13), (17, 13.4), (18.6, 20), (13, 23.6), (9, 21)]), 1.5, ROCKY, 16 + sg, 1., INKC, bias=b + .06)
    slab(l, [(22, 20), (23.4, 12), (28, 7), (32, 6), (36, 7), (40.6, 12), (42, 20), (32, 17.4)], 2.0, ROCKY, 22, 1., INKC, bias=.02)
    for x in (27.4, 32, 36.6):
        l.fill(Ribbon([(32 + (x - 32) * .5, 7.4), (x, 12), (32 + (x - 32) * 1.3, 17.4)], .8).mask, ROCKY, .12, thr=.42)
    slab(l, [(20.6, 20), (32, 16.4), (43.4, 20), (43, 23.4), (32, 20.4), (21, 23.4)], 1.0, ROCKY, 23, .9, INKC, bias=.10)
    for sg in (-1, 1):
        mk = Ribbon([(32 + sg * 1, 16), (32 + sg * 8, 13), (32 + sg * 13.6, 6), (32 + sg * 13.4, -1)], [4.4, 4.6, 3.6, .4])
        l.fill(mk.mask, P.GOLDEN, np.clip(.66 - .24 * mk.v * sg - (.12 if sg > 0 else 0), .05, .99), line=1., ink=INKC)
    l.fill(disc((32, 15.4), 2.8), P.GOLDEN, .82, line=.9, ink=INKC)
    for sg in (-1, 1):
        e = blob([(32 + sg * 1.6, 26.6, 1), (32 + sg * 4, 24.2), (32 + sg * 7.6, 23, 1), (32 + sg * 7, 26.6), (32 + sg * 4, 28)])
        l.fill(e, '#ff8a20 #ffd050 #fffbe0', .8, line=.6, ink='#5a1a08')
    slab(l, [(25.4, 31), (32, 28.6), (38.6, 31), (37.4, 38), (32, 41), (26.6, 38)], 1.6, ROCKY, 24, .9, INKC, bias=-.12)
    l.rim('#fff2d0', .45)
    l.outline(INKC)
    ic.put(l)
    ic.glow(union(disc((27.4, 25.6), 1.4), disc((36.6, 25.6), 1.4)), '#ffa030', 6, .75)

    def arm(a, b, s, bs):
        g = Layer()
        a, b = np.array(a, float), np.array(b, float)
        rot = math.degrees(math.atan2(*(b - a)[::-1])) + 90
        L = np.linalg.norm(b - a)
        T = lambda p: move(p, tuple(a), rot, 1)
        # 拳 → 手甲の板(肘へ行くほど大きい)
        slab(g, T([(-7, -L * .74), (7, -L * .74), (7.6, -L * .92), (5, -L), (-5, -L), (-7.6, -L * .92)]), 2, ROCKY, s + 8, 1.1, INKC, bias=bs - .05)
        for x in (-3.2, .6, 4.2):
            g.fill(line(T([(x, -L * .99), (x, -L * .86)]), 1.0), ROCKY, .06, thr=.45)
        for i, (y0, y1, w) in enumerate(((-L * .50, -L * .80, 15), (-L * .22, -L * .56, 17.4), (4, -L * .28, 17.4))):
            slab(g, T([(-w / 2 + .6, y0), (w / 2 - .6, y0), (w / 2, (y0 + y1) / 2), (w / 2 - 1.6, y1), (0, y1 - 2), (-w / 2 + 1.6, y1), (-w / 2, (y0 + y1) / 2)]), 2.3, ROCKY, s + i, 1.1, INKC, bias=bs + .03, crack=1)
        g.rim('#fff2d0', .55)
        g.outline(INKC, 1.2)
        return g
    ic.put(arm((57, 62), (12, 30), 40, -.10), shadow=.4)
    ic.put(arm((7, 62), (52, 30), 60, .05), shadow=.45)
    flare(ic, (31, 45), 9, P.GOLDEN, 9, 4, 15, '#ffb040', .7)
    k = Layer()
    crumbs(k, [(20, 56, 1.9), (43, 57, 2.2), (32, 59, 1.7), (6, 22, 1.8), (58, 20, 2.0), (54, 8, 1.5), (10, 9, 1.6)], ROCKY, 5)
    ic.put(k)
    return ic


@icon('doton/jiware')
def jiware():
    ic = Icon(ink(SC, 74, (34, 14), 'sky', 3, rmp='#0c0912 #1a1018 #2e1a1c #4a2a20 #70421f #a0642c', power=1.2))
    ic.glow(oval((38, 13), 20, 5), '#e08a30', 12, .5)
    ic.fill(blob([(-2, 17, 1), (8, 9), (16, 12), (25, 6), (34, 13), (44, 9), (54, 12), (66, 8, 1), (66, 20, 1), (-2, 20, 1)]), '#1c1016 #30191a', .7)
    l = Layer()
    G = ramp('#1c0f14 #341d1a #523020 #74482a #9a6a3a #c49450 #ecca86')
    g = poly([(-2, 15.5), (66, 15.5), (66, 67), (-2, 67)])
    f = streak(3, 16, 1.6, 4)
    t = .58 - .16 * grad((32, 17), (32, 62)) + (f - .5) * .26 + (noise(7, 4, 3) - .5) * .2 - .004 * (XX - 20)
    l.fill(g, G, np.clip(t, .06, .9), line=.9, ink=INKC)
    # 裂け目: 地平から稲妻形に三度折れ、手前で大きく口を開ける
    L_ = [(42.4, 15.5), (32, 23), (41, 30.6), (13, 43), (18, 52), (7, 67)]
    R_ = [(44.6, 15.5), (38.4, 22.6), (54.4, 30.4), (38, 42.4), (54, 54), (56, 67)]
    hole = poly(L_ + R_[::-1])
    ed = grow(hole, 3.4) * g
    l.fill(ed, G, np.clip(.88 - .30 * grad((14, 14), (60, 56)) + (noise(3, 5, 2) - .5) * .24, .05, .97), line=.9, ink=INKC)
    l.fill(grow(hole, 1.0) * g, INKC, .5)
    l.fill(hole, '#0a0408', .5)
    ic.put(l)
    # 断面の地層(右の壁が見える)
    w = Layer()
    for i in range(len(R_) - 1):
        a, b = np.array(R_[i], float), np.array(R_[i + 1], float)
        h0, h1 = 1.4 + i * 2.3, 1.4 + (i + 1) * 2.3
        q = poly([a, b, b + [-h1 * .9, h1 * 1.5], a + [-h0 * .9, h0 * 1.5]]) * hole
        lip = dist_in(hole) / (2.6 + i * 1.7)
        ly = ((YY + XX * .3) / (1.8 + i * .5)) % 1
        w.fill(q, CLAY, np.clip((.60 if b[0] < a[0] else .40) - .38 * np.clip(lip, 0, 1) - .14 * (ly < .3) + (noise(4, i, 2) - .5) * .16, .02, .9), line=0, ink=INKC)
    for i in range(len(L_) - 1):
        a, b = np.array(L_[i], float), np.array(L_[i + 1], float)
        h0, h1 = 1 + i * 2.2, 1 + (i + 1) * 2.2
        if b[0] > a[0]:
            q = poly([a, b, b + [h1 * .8, h1 * 1.5], a + [h0 * .8, h0 * 1.5]]) * hole
            w.fill(q, CLAY, np.clip(.26 - .12 * ((YY / 2.4) % 1 < .3), .05, .9), line=.6, ink=INKC)
    ic.put(w)
    # 底は暗い赤
    C_ = [tuple(np.array(a) * .60 + np.array(b) * .40 + [0, 1.8 + i * 1.4]) for i, (a, b) in enumerate(zip(L_, R_))]
    m = zig(C_, [.6, 1.6, 3.4, 7, 13, 17]) * hole
    d = dist_in(m)
    ic.fill(m, '#1c0608 #44090c #7a160e #b0300f #e85c1c #ff9a40', np.clip(.05 + d / 7.5 + (noise(4, 3, 2) - .5) * .26, .03, .97))
    ic.glow(m, '#e83a10', 9, .6)
    # 呑まれる者
    n = Layer()
    ninja(n, 'float', (30.5, 45.5), .72, 38, scarf_dir=(-.4, -1), rmp=P.CLOTH)
    n.rim('#ffb060', .8)
    n.outline('#1a0508')
    ic.put(n)
    # 縁で跳ね上がる地盤
    e = Layer()
    for x, y, W_, H, r, s, b in ((22, 29, 12, 6, 24, 3, .04), (57, 40, 14, 8, -24, 4, -.06), (4, 50, 13, 9, 26, 5, .04)):
        q = quad((x, y), W_, H, r, s, .10)
        slab(e, [(a, b_ + H * .42) for a, b_ in q], 1.4, CLAY, s + 20, 1., INKC, bias=-.34)
        slab(e, q, 1.8, CLAY, s, 1., INKC, bias=b, crack=1, face=.62)
    e.rim('#fff0c0', .4)
    ic.put(e)
    k = Layer()
    crumbs(k, [(24, 38, 1.8), (48, 42, 2.0), (50, 20, 1.5), (27, 17, 1.7), (12, 22, 1.4), (57, 24, 1.5), (22, 60, 2.2), (44, 60, 2.0)], CLAY, 5)
    ic.put(k)
    embers(ic, (30, 62), 30, 9, -84, 34, 4, '#ffd090', '#e85c1c')
    return ic


@icon('doton/fugangun')
def fugangun():
    ic = Icon(ink(SC, 84, (32, 30), 'swirl', power=1.2))
    ic.glow(oval((32, 32), 24, 20), '#d08a34', 16, .6)
    c, rx, ry, rot = (32, 30), 23.5, 10.5, -14
    B = [(198, 6.0, 3, -.14), (250, 5.0, 5, -.16), (303, 5.4, 8, -.12), (352, 7.2, 11, .0), (47, 10.2, 14, .06), (140, 10.2, 17, .06)]
    P_ = lambda a: arc(c, rx, a, a + .01, 2, ry=ry, rot=rot)[0]

    def boulders(sel):
        l = Layer()
        for a, r, s, b in sel:
            x, y = P_(a)
            chunk(l, (x, y), r, s, ROCKY, 8, line=1.1, ink=INKC, bias=b, cracks=2 if r > 7 else 1)
            if r > 5:
                # えぐり取った地面の名残の草土
                g = blob([(x - r * .86, y - r * .34, 1), (x - r * .5, y - r * .96), (x + r * .1, y - r * 1.12), (x + r * .66, y - r * .8), (x + r * .84, y - r * .30, 1), (x + r * .5, y - r * .42), (x + r * .3, y - r * .10, 1), (x, y - r * .46), (x - r * .3, y - r * .06, 1), (x - r * .56, y - r * .44)])
                l.fill(g, P.LEAF, np.clip(inflate(g, 2.4, .4) * .8 + .06 + b, .05, .95), line=.8, ink=INKC)
        l.outline(INKC, 1.1)
        return l
    ic.put(boulders(B[:3]))
    for a0, a1, w, t in ((175, 345, 1.8, .45),):
        m, r = brush(arc(c, rx, a0, a1, 40, ry=ry, rot=rot), [w * .5, w, w * .5], 3, .3, 4, raw=True)
        ic.fill(m, P.GOLDEN, t, thr=.42, alpha=.8)
    # 術者とえぐれた足場
    g = Layer()
    pit = oval((32, 57), 19, 6)
    g.fill(pit, CLAY, np.clip(.30 + .3 * (YY < 55), 0, .9), line=1.1, ink=INKC)
    g.fill(oval((32, 58), 14.4, 4), CLAY, .10)
    for x, y, r, s in ((14, 58, 3, 1), (50, 58, 3.2, 2), (22, 61, 2.4, 3), (43, 62, 2.6, 4)):
        chunk(g, (x, y), r, s, CLAY, 6, line=.9, ink=INKC, cracks=0)
    ic.put(g)
    n = Layer()
    ninja(n, 'raise', (32, 41.5), 1.16, scarf_dir=(-1, -.2), eyes='#ffc850')
    n.rim('#ffe0a0', .7)
    n.outline(INKC)
    ic.put(n)
    for a0, a1 in ((2, 74), (184, 108)):
        m, r = brush(arc(c, rx, a0, a1, 30, ry=ry, rot=rot), [1, 2.8, .4], 5, .3, 4, raw=True)
        ic.fill(m, P.GOLDEN, .8, thr=.42)
    f = boulders(B[3:])
    f.rim('#fff2d0', .5)
    ic.put(f, shadow=.4)
    k = Layer()
    crumbs(k, [(20, 50, 1.6), (45, 51, 1.7), (8, 12, 1.6), (56, 50, 1.4), (24, 10, 1.3), (40, 7, 1.5)], ROCKY, 8)
    ic.put(k)
    return ic


@icon('doton/yamakuzushi')
def yamakuzushi():
    # 松と鳥居を載せたまま、山がまるごと落ちてくる
    ic = Icon(ink(SC, 94, (32, 46), 'calm', rmp='#0e0a14 #1a1220 #2c1c28 #4a2e2e #7a4a34 #b07842', power=1.2))
    ic.glow(oval((32, 60), 32, 6), '#ffa040', 12, .8)
    for x, y0, w, s in ((4, 4, 3, 1), (11, -4, 2.6, 2), (53, -4, 2.8, 3), (60.6, 4, 3, 4), (18, -10, 2, 5), (46, -10, 2, 6)):
        swoosh(ic, [(x, y0 + 34), (x, y0 + 16), (x, y0 - 6)], [w, w, .5], P.SAND, s, .55, .5)
    g = Layer()
    g.fill(blob([(-2, 60, 1), (14, 58), (32, 57), (50, 58), (66, 60, 1), (66, 67, 1), (-2, 67, 1)]), CLAY, np.clip(.46 - .02 * (YY - 54), .1, .9), line=.9, ink=INKC)
    g.fill(oval((32, 61), 20, 4), INKC, .5)
    for x, y, w, h in ((9, 58, 11, 5.4), (55, 58, 11, 5.4), (20, 61, 10, 5), (44.6, 61, 10, 5)):
        g.fill(poly([(x - w * .32, y), (x + w * .32, y), (x + w * .32, y + 4), (x - w * .32, y + 4)]), '#5a3020 #a8622c', .7, line=.7, ink='#0a0610')
        g.fill(disc((x, y + 1.9), 1.1), '#ffe080', .9, thr=.4)
        g.fill(blob([(x - w * .56, y + .8, 1), (x - w * .2, y - h * .5), (x - w * .1, y - h, 1), (x + w * .1, y - h, 1), (x + w * .2, y - h * .5), (x + w * .56, y + .8, 1)]), P.ROOF, np.clip(.66 - .05 * (XX - x), 0, .95), line=.9, ink='#0a0610')
    ic.put(g)
    l = Layer()
    # むき出しの岩根: 逆さの山
    V = [(3, 31), (8, 40), (14, 41), (18, 48), (24, 47.6), (30, 55), (35, 50.6), (41, 49), (45, 42.6), (52, 41.4), (57, 36), (61, 30)]
    U = [(10, 29), (20, 32), (31, 31), (42, 32), (53, 29)]
    m = poly(V + [(32, 24)])
    l.fill(m, CLAY, .2, line=1.4, ink=INKC)
    tr = [((3, 31), (8, 40), (10, 29), .60), ((8, 40), (14, 41), (10, 29), .40), ((14, 41), (20, 32), (10, 29), .66), ((14, 41), (18, 48), (20, 32), .46), ((18, 48), (24, 47.6), (20, 32), .26), ((24, 47.6), (31, 31), (20, 32), .56),
          ((24, 47.6), (30, 55), (31, 31), .72), ((30, 55), (35, 50.6), (31, 31), .34), ((35, 50.6), (42, 32), (31, 31), .20), ((35, 50.6), (41, 49), (42, 32), .44), ((41, 49), (45, 42.6), (42, 32), .24), ((45, 42.6), (53, 29), (42, 32), .36),
          ((45, 42.6), (52, 41.4), (53, 29), .20), ((52, 41.4), (57, 36), (53, 29), .28), ((57, 36), (61, 30), (53, 29), .14)]
    for a, b, c_, tn in tr:
        l.fill(poly([a, b, c_]), CLAY, np.clip(tn + (noise(4, 6, 2) - .5) * .2, .04, .95))
        if tn > .5:
            l.fill(zig([a, c_], .8), CLAY, .92, thr=.45)
    l.fill(zig([(24, 47.6), (31, 31)], 1.0), CLAY, .04, thr=.45)
    l.fill(zig([(45, 42.6), (42, 32)], 1.0), CLAY, .04, thr=.45)
    # 山頂の岩峰
    pk = [(13, 26), (19, 16), (23, 14), (29, 4), (33, 2), (37, 7), (43, 15), (47, 17), (53, 27), (33, 30)]
    slab(l, pk, 2.2, ROCKY, 3, 1.2, INKC, bias=0., face=.42)
    for a, b, c_, tn in (((29, 4), (33, 2), (32, 16), .97), ((19, 16), (29, 4), (27, 20), .74), ((29, 4), (32, 16), (27, 20), .62), ((13, 26), (19, 16), (22, 27), .66), ((33, 2), (37, 7), (35, 19), .34), ((33, 2), (35, 19), (32, 16), .50), ((37, 7), (43, 15), (41, 24), .26), ((37, 7), (41, 24), (35, 19), .40), ((43, 15), (53, 27), (45, 25), .20)):
        l.fill(poly([a, b, c_]), ROCKY, np.clip(tn + (noise(4, 6, 2) - .5) * .14, .04, .99))
    # 中腹の森
    fo = blob([(1, 31, 1), (6, 24), (13, 21), (18, 24), (24, 21.4), (31, 25), (38, 22), (45, 24.6), (52, 20.6), (58, 24), (63, 30.4, 1), (57, 33.4), (51, 31.4), (45, 35.4, 1), (39, 32), (32, 35, 1), (26, 32), (19, 36, 1), (14, 32), (8, 34, 1)])
    tt = inflate(fo, 6, .8) * .72 + .02 + (noise(4, 3, 3) - .5) * .34
    l.fill(fo, P.LEAF, np.clip(tt, .04, .9), line=1.1, ink=INKC)
    for x, y, s_ in ((9, 26, 1.1), (54, 25, 1.15), (45, 26.4, .85), (16.6, 24, .8)):
        l.fill(Ribbon([(x, y + 2 * s_), (x + .6 * s_, y - 3 * s_), (x - .4 * s_, y - 8 * s_)], [1.9 * s_, 1.5 * s_, .9 * s_]).mask, P.WOOD, .45, line=.7, ink=INKC)
        for dx, dy, w in ((-1.6, -3, 7), (1.6, -6, 6.4), (-.4, -9, 5)):
            o = oval((x + dx * s_, y + dy * s_), w * .5 * s_, 1.7 * s_)
            l.fill(o, YOUNG, np.clip(.46 - .22 * (YY - y - dy * s_) / (1.7 * s_) - .04 * (XX - x), .08, .8), line=.7, ink=INKC)
    torii(l, (30.6, 33), 16, 13.6, line=.8)
    l.rim('#fff0c0', .5)
    l.outline(INKC, 1.4)
    ic.put(l)
    k = Layer()
    crumbs(k, [(17, 53, 2.4), (45, 52, 2.6), (9, 46, 1.8), (55, 46, 2.0), (38, 57, 1.6), (25, 56, 1.6), (3.5, 39, 1.5), (61, 38, 1.4)], CLAY, 5)
    ic.put(k)
    return ic


def rockify(l, m, seed=0, cells=18, amt=.55, cracks=(), rmp=ROCKY):
    """描き終えた形 m を、割れ面と割れ目のある岩肌に変える。"""
    t, c = facets(m, seed, cells, .30, .5, open_=.45)
    q = np.floor((t - .5) * 8) / 8
    l.tint(m * np.clip(-q * 2.4, 0, 1), '#2a1c24', amt, 'mul')
    l.tint(m * np.clip(q * 2.4, 0, 1), '#c8b490', amt * .5, 'screen')
    l.fill(c * m, rmp, .10, thr=.55, inside=True)
    for p, w in cracks:
        z = zig(p, w)
        l.fill(z, rmp, .02, thr=.45, inside=True)
        l.fill(shift(z, .9, .9) * (1 - z), rmp, .92, thr=.55, inside=True)
