"""水遁の10枚。深い藍の地に、青→淡い水色→白の飛沫。波頭は浮世絵の爪、霧だけは灰青。"""
from nkicon import *

SC = 'suiton'
INKC = '#06122e'
FO = '#0f3468'


def splash(l, c, r, a0, a1, n=9, seed=0, w=3.4):
    """王冠状のしぶき。"""
    rng = np.random.default_rng(seed)
    ds = []
    for i in range(n):
        a = math.radians(a0 + (a1 - a0) * (i + .5) / n + rng.uniform(-6, 6))
        L = r * rng.uniform(.6, 1.1)
        d = np.array([math.cos(a), math.sin(a)])
        b = np.array(c) + d * r * .25
        e = np.array(c) + d * L
        q = np.array([-d[1], d[0]]) * (1 if math.cos(a) > 0 else -1)
        l.fill(Ribbon([tuple(b), tuple((b + e) / 2 - q * 1.2), tuple(e)], [w, w * .7, .5]).mask, P.WATER, .72 + rng.uniform(-.12, .2), line=.7, ink=INKC, thr=.42)
        ds.append((*(np.array(c) + d * (L + rng.uniform(2.5, 5))), rng.uniform(.7, 1.5), math.degrees(a)))
    drops(l, ds, ink=INKC)


@icon('suiton/suidan')
def suidan():
    ic = Icon(ink(SC, 4, (36, 28), 'slash', -38))
    d = np.array([.80, -.60])
    q = np.array([.60, .80])
    c = np.array([40., 24.])
    ic.glow(disc(tuple(c), 13), '#2a86ff', 20, .75)
    for o, L, k in ((9, 34, 1), (-10, 32, 2), (15, 24, 3), (-15.5, 22, 4)):
        swoosh(ic, [tuple(c + q * o), tuple(c + q * o * .9 - d * L * .5), tuple(c + q * o * .7 - d * L)], [2.4, 2, .6], P.WATER, k, .6, .4)
    l = Layer()
    # 尾を引いて揺れる水玉
    tail = blob([tuple(c + q * 12.4), tuple(c - d * 11 + q * 10), tuple(c - d * 24 + q * 5.6), (*(c - d * 39 + q * 5.4), 1), tuple(c - d * 25 + q * 1.4), (*(c - d * 33 - q * 2.4), 1), tuple(c - d * 21 - q * 3.4),
                 (*(c - d * 30 - q * 9), 1), tuple(c - d * 12 - q * 9.4), tuple(c - q * 12.6), tuple(c + d * 8.4 - q * 10), tuple(c + d * 13.4 + q * 1), tuple(c + d * 9 + q * 9)])
    rr = np.hypot(XX - c[0], YY - c[1]) / 13
    al = (XX - c[0]) * d[0] + (YY - c[1]) * d[1]
    ac = (XX - c[0]) * q[0] + (YY - c[1]) * q[1]
    t = .46 + .10 * np.clip(rr, 0, 1.1) ** 2 + .012 * al - .024 * ac + (noise(7, 5, 2) - .5) * .12
    t = np.where((np.abs(np.sin(ac * .52 + noise(12, 6, 2) * 2)) < .22) & (al < -7), t + .3, t)
    l.fill(tail, P.WATER, np.clip(t, .24, .8), line=1.2, ink=INKC)
    # 屈折の縁の光(下側)と、左上の強い反射
    bl = disc(tuple(c), 11.4)
    l.fill(cut(bl, disc(tuple(c - np.array([2.4, 3.0])), 11.2)), P.WATER, .20)
    l.fill(cut(disc(tuple(c), 9.4), disc(tuple(c - np.array([1.5, 2.0])), 9.2)), P.WATER, .82)
    l.fill(blob([(31, 21), (33, 16), (39, 13.4), (41, 14.6), (36, 17.6), (33.6, 22)]), P.WATER, .99)
    l.fill(disc((44.6, 15.6), 1.2), P.WATER, .99)
    for x, y, r in ((43, 27, 1.8), (38, 30.4, 1.3), (47, 24, 1.1), (30, 35, 1.4), (25, 38, 1.1)):
        bubble(l, (x, y), r)
    l.rim('#e8faff', .6)
    l.outline(INKC)
    ic.put(l)
    k = Layer()
    drops(k, [(20, 24, 1.6, -38), (14, 34, 1.2, -38), (36, 46, 1.6, -38), (28, 53, 1.2, -38), (55, 12, 1.1, -38), (56, 30, 1.4, -20), (12, 53, 1.5, -38)], ink=INKC)
    ic.put(k)
    return ic


@icon('suiton/suijin')
def suijin():
    # 二本指から伸びた髪ほど細い水流が、大岩を斜めに断つ
    ic = Icon(ink(SC, 14, (40, 28), 'slash', -28, power=1.1))
    A = -31
    ct = (41, 27.5)
    ua = np.array([math.cos(math.radians(A)), math.sin(math.radians(A))])
    st = blob([(24, 30), (27, 16, 1), (36, 9.6), (48, 8, 1), (57, 15), (60, 28, 1), (57, 42), (46, 50, 1), (34, 48), (26, 41, 1)])
    lo = shift(st * half(ct, A), -3.4, 3.2)
    up = shift(st * half(ct, A + 180), 3.2, -3.4)
    gap = line([tuple(np.array(ct) - ua * 23), tuple(np.array(ct) + ua * 23)], 7)
    ic.glow(gap, '#3aa0ff', 12, .95)
    l = Layer()
    RK = ramp('#1a1c30 #343a50 #566076 #808c9e #b0bcc6 #e4ecee')
    rock(l, lo, RK, 5, 8, bias=-.06, spread=.30)
    rock(l, up, RK, 9, 7, bias=.04, spread=.30)
    # 濡れて光る切り口
    l.fill(lo * (1 - shift(lo, 1.3, 2.2)) * half((ct[0], ct[1] + 1), A), P.WATER, .86)
    l.outline(P.EDGE[SC])
    ic.put(l)
    a, b = (15.5, 43.6), tuple(np.array(ct) + ua * 30)
    m = [a, tuple(np.array(ct) - ua * 4 + [0, .8]), b]
    r = Ribbon(m, [2.0, 3.0, 4.2, 3.4, 1.0])
    ic.glow(r.mask, '#6ac8ff', 7, .9)
    w = Layer()
    w.fill(grow(r.mask, 1.0), P.WATER, .36)
    w.fill(r.mask, P.WATER, .76, thr=.42)
    w.fill(Ribbon(m, [1.2, 1.6, 2.2, 1.8, .6]).mask, P.WATER, .99, thr=.4)
    ic.put(w)
    # 切り口から後ろへ剥がれる飛沫
    k = Layer()
    rng = np.random.default_rng(7)
    for i in range(13):
        s0 = rng.uniform(-15, 24)
        sg = 1 if i % 2 else -1
        q = np.array([-ua[1], ua[0]]) * sg
        p = np.array(ct) + ua * s0 + q * 1.6
        L = rng.uniform(5, 11)
        e = p - ua * L + q * L * rng.uniform(.25, .6)
        k.fill(Ribbon([tuple(p), tuple((p + e) / 2 - q * .5), tuple(e)], [2.2, 1.5, .4]).mask, P.WATER, .84, line=.6, ink=INKC, thr=.42)
    drops(k, [(20, 24, 1.2, 150), (16, 32, 1.0, 150), (30, 54, 1.3, 120), (50, 53, 1.1, 110), (60, 44, 1.0, 60), (24, 14, 1.1, 170)], ink=INKC)
    ic.put(k)
    h = Layer()
    hand(h, 'seal', (-6, 58.5), 57, .74, view='palm')
    h.rim('#d2f6ff', .55)
    h.outline(P.EDGE[SC])
    ic.put(h)
    ic.sparks([(b[0] - 6, b[1] + 3.4, 2), (56, 8, 1), (48, 5, 0)], '#ffffff', '#4cb0f0')
    return ic


@icon('suiton/kirigakushi')
def kirigakushi():
    ic = Icon(ink(SC, 24, (34, 24), 'calm', rmp='#131c30 #1c2a42 #2a3c58 #3e5472 #567090 #7890aa', power=1.4))
    ic.fill(disc((44, 15), 8), '#a8bccc #c8d8e2', .4 + .3 * (YY < 14))
    # 遠い松と山の影
    ic.fill(blob([(0, 36, 1), (8, 25), (14, 30), (22, 20), (30, 32), (40, 38, 1), (0, 44, 1)]), '#3a5070 #4c6686', .5)
    for x, y, s in ((55, 40, 1.0), (62, 38, .8), (6, 40, .8)):
        for k in range(4):
            ic.fill(poly([(x, y - 22 * s + k * 5 * s), (x - (3 + k * 1.7) * s, y - 14 * s + k * 5 * s), (x + (3 + k * 1.7) * s, y - 14 * s + k * 5 * s)]), '#243650', .5, alpha=.85)

    def band(y, amp, h, seed, a, tone, x0=-4, x1=68, ph=0.):
        p = wiggle((x0, y), (x1, y - 2), amp, 1.1, ph, 20)
        r = Ribbon(p, lambda u: max(h * math.sin(max(min(u, .98), .02) * math.pi) ** .4, .5))
        m = warp(r.mask, 1.4, 9, seed)
        ic.fill(m, P.MIST, np.clip(tone - .22 * r.v + (noise(10, seed, 2) - .5) * .16, 0, .99), alpha=a)
        ic.fill(m * (r.v < -.5) * (noise(12, seed + 2, 1) > .42), P.MIST, .97, alpha=a)
    band(27, 2.6, 6, 3, .75, .55)
    n = Layer()
    ninja(n, 'seal', (30, 42), 1.62, rmp=ramp('#0a1020 #111a30 #1a2744 #28395c #3c5278 #587498'), scarf=ramp('#0f1a30 #1a2a48 #2a4064 #46608a'), skin=False, band=False, scarf_dir=(-1, -.1))
    n.fill(Ribbon([(25, 11.6), (31, 9.6), (37, 10)], 2.6).mask * n.hi, '#28395c #587498 #a8c4d8', .5 + .4 * np.sin(XX * .5), line=.5)
    n.fill(blob([(31, 13.8), (36, 12.8), (39, 14.4, 1), (36.6, 17), (31.6, 17)]), '#0a1020', .5)
    n.fill(blob([(33, 14.2), (37.6, 14, 1), (36, 16.4), (33, 16)]), '#7fe0ff #ffffff', .9)
    n.rim('#bcd6e6', .55)
    n.outline('#0a1222')
    ic.put(n)
    ic.glow(disc((36, 15), 1.6), '#7fe0ff', 5, .45)
    band(39, 2.4, 6.6, 5, .82, .62, ph=1.2)
    band(47, 3.0, 9, 8, .95, .70, ph=2.6)
    band(55, 2.6, 10, 11, 1., .80, ph=.4)
    band(63, 2.4, 10, 14, 1., .62, ph=1.8)
    # 巻いて消える霧の先
    for c, r, a0, s, t in (((12, 33), 5.4, 90, 1, .82), ((53, 47), 6, 80, -1, .97), ((8, 52), 5, 100, 1, .97)):
        sp = Ribbon(spiral(c, r, .8, a0, 1.35 * s, 60), [3.2, 2.8, 1.8, .5])
        ic.fill(grow(sp.mask, .6), P.MIST, .38)
        ic.fill(sp.mask, P.MIST, t)
    return ic


def _wave_body(l, p, tone0, seed, lines=7, curve_c=(40, 60), k=1.):
    """曲がって立ち上がる波の面: 焦点のまわりを巡る筋で塗る。"""
    m = blob(p)
    d = np.hypot(XX - curve_c[0], YY - curve_c[1])
    w = d * .62 * k + (noise(12, seed, 2) - .5) * 4
    s = np.sin(w)
    t = tone0 + .20 * s + .10 * (noise(9, seed + 4, 2) - .5)
    t = np.where(s > .80, .84, t)
    l.fill(m, P.WATER, np.clip(t, .04, .95), line=1.0, ink=INKC)
    return m


@icon('suiton/naminori')
def naminori():
    ic = Icon(ink(SC, 34, (40, 22), 'sky', -8))
    l = Layer()
    ic.glow(oval((34, 46), 26, 12), '#1a6ad8', 18, .6)
    # 左へ巻き込みながら右へ走る波
    p = [(-3, 66, 1), (-2, 52), (6, 45), (17, 43), (28, 43.4), (38, 40), (46, 33), (54, 28.6), (61, 31, 1), (58, 34.6), (56.6, 40), (59, 48), (66, 54), (68, 66, 1)]
    _wave_body(l, p, .42, 3, curve_c=(62, 38), k=.95)
    crest(l, [(20, 43), (31, 42), (40, 37), (48, 31), (55, 28.2), (61, 30.6)], 6.4, 9, 3, bend=1, lean=36, ink=FO, both_ends=(.55, 1.2))
    crest(l, [(56, 57), (61, 53), (66, 55)], 5, 4, 5, bend=1, lean=0, ink=FO)
    crest(l, [(-2, 58), (6, 55), (15, 57), (24, 61)], 5, 6, 6, bend=-1, lean=-30, ink=FO)
    l.outline(INKC)
    ic.put(l)
    for q, w, s in (([(28, 43), (14, 39), (0, 40)], 3, 1), ([(24, 36), (12, 33), (2, 34)], 2.4, 2), ([(22, 28), (12, 26), (3, 27)], 2, 3)):
        swoosh(ic, q, [w, w, .6], P.FOAM, s, .7, .7)
    n = Layer()
    ninja(n, 'surf', (32, 29.5), 1.28, 6, scarf_dir=(-1, -.25))
    n.rim('#c9f4ff', .6)
    n.outline(INKC)
    ic.put(n)
    k = Layer()
    crest(k, [(18, 45.4), (27, 45.6), (37, 43), (43, 38.4)], 3.6, 7, 9, bend=1, lean=24, ink=FO, drops=False)
    drops(k, [(57, 16, 1.4, -50), (62, 23, 1.1, -30), (50, 22, 1.2, -60), (8, 20, 1.0, 160)], ink=INKC)
    ic.put(k)
    return ic


@icon('suiton/mizukagami')
def mizukagami():
    # 静かな鏡面に返った己の顔。クナイは弾かれて飛んでいく
    ic = Icon(ink(SC, 44, (28, 36), 'swirl'))
    c = (28, 35.5)
    th = np.arctan2(YY - c[1], XX - c[0])
    d = np.hypot(XX - c[0], YY - c[1])
    ro = 25 + .8 * np.sin(th * 9 + 1) + .6 * np.sin(th * 4)
    ri = 20.4 + .5 * np.sin(th * 7 + 2)
    rim_ = ((d < ro) & (d > ri)).astype(np.float32)
    face = (d <= ri + .3).astype(np.float32)
    ic.glow(disc(c, 25), '#2a86ff', 12, .8)
    l = Layer()
    l.fill(face, '#0c2656 #164280 #2468b0 #3c94d4 #74c6f0 #b4ecfc', np.clip(.34 + .34 * (1 - grad((10, 16), (44, 56))), 0, .99), line=.5)
    r = Layer()
    X, Y = c[0], c[1] - 30
    sh = blob([(X, Y + 42), (X - 9, Y + 44), (X - 18, Y + 49), (X - 22, Y + 60), (X + 22, Y + 60), (X + 18, Y + 49), (X + 9, Y + 44)])
    r.fill(sh * face, '#0a1c44 #12305e #1c4a80 #2c6aa4', np.clip(inflate(sh, 7, .8) * .8, 0, .99), line=.7)
    hood = blob([(X, Y + 14.6), (X - 9, Y + 18), (X - 12.4, Y + 27), (X - 10.6, Y + 37), (X - 6, Y + 44), (X, Y + 46), (X + 6, Y + 44), (X + 10.6, Y + 37), (X + 12.4, Y + 27), (X + 9, Y + 18)])
    r.fill(hood * face, '#0a1c44 #12305e #1c4a80 #2c6aa4 #4890c4', np.clip(inflate(hood, 9, .8) * .85, 0, .99), line=.9)
    fc = blob([(X - 9, Y + 26.6), (X, Y + 24.6), (X + 9, Y + 26.6), (X + 8, Y + 33), (X, Y + 34.6), (X - 8, Y + 33)])
    r.fill(fc, '#2c6aa4 #5aa8d8 #9cdcf4 #d2f6ff', np.clip(inflate(fc, 6, .6) * .8 + .1, 0, .99), line=.5)
    for sg in (-1, 1):
        r.fill(Ribbon([(X + sg * 1.6, Y + 28.6), (X + sg * 7, Y + 26.4)], [2, 1.4]).mask, '#0a1c44', .5, thr=.42)
        r.fill(oval((X + sg * 4.2, Y + 30.4), 2.3, 1.2, -sg * 8), '#ffffff', .9, thr=.42)
        r.fill(disc((X + sg * 4.0, Y + 30.4), .95), '#0a1c44', .5, thr=.35)
    hb = Ribbon([(X - 13, Y + 23), (X, Y + 19), (X + 13, Y + 23)], 4)
    r.fill(hb.mask * hood, '#3c94d4 #9cdcf4 #e8fbff', np.clip(.5 + .4 * np.sin(XX * .4), 0, .99), line=.5)
    r.clip(face)
    l._over(r.rgb, r.a)
    for y, w in ((46, .9), (50, 1.1)):
        l.fill(Ribbon(wiggle((8, y), (48, y), .8, 2.5, y), w).mask * face * (noise(6, int(y), 1) > .45), '#b4ecfc', .5, thr=.42)
    gl = both(face, union(poly([(12, 12), (19, 12), (5, 40), (1, 36)]), poly([(22.4, 12), (25, 12), (8.4, 45), (6.8, 44)])))
    l.tint(gl, '#d2f6ff', .5, 'screen')
    t = .60 + .22 * np.sin(th * 4 + d * .9) - .30 * ((XX - c[0]) * .5 + (YY - c[1]) * .7) / 24
    l.fill(rim_, P.WATER, np.clip(t, .24, .95), line=1.1, ink=INKC)
    l.fill(cut(rim_, (d < ro - 1.4).astype(np.float32)) * ((XX - c[0]) + (YY - c[1]) < 6), P.WATER, .99, thr=.4)
    for a, sz in ((-168, 7), (-122, 6), (140, 7.4), (96, 6)):
        q = (c[0] + math.cos(math.radians(a)) * 24, c[1] + math.sin(math.radians(a)) * 24)
        l.fill(claw(q, a + 58, sz, -1, .5), P.FOAM, .8, line=.8, ink=FO)
    l.outline(INKC)
    ic.put(l)
    # 弾いた点の波紋と、跳ね返るクナイ
    hp = (43, 24)
    for rr in (3.4, 6.6):
        ic.fill(cut(oval(hp, rr, rr * 1.3, 40), oval(hp, rr - 1.1, rr * 1.3 - 1.1, 40)), '#e6f8ff', .9, thr=.42)
    for o in (3.2, -3.2):
        swoosh(ic, [(50 + o * .7, 17 + o * .7), (46 + o * .8, 21 + o * .8), (42 + o, 26 + o)], [1.8, 1.4, .4], P.FOAM, 3, .5, .8)
    k = Layer()
    kunai(k, (51, 14.5), -46, .92)
    k.rim('#ffffff', .6)
    k.outline(INKC)
    ic.put(k)
    flare(ic, hp, 6, P.WATER, 8, 4, 20, '#8ad8fa', .6)
    k = Layer()
    drops(k, [(54, 27, 1.3, 20), (49, 33, 1.0, 45), (36, 10, 1.1, -110), (57, 34, .9, 30)], ink=INKC)
    ic.put(k)
    return ic


@icon('suiton/suiroushu')
def suiroushu():
    ic = Icon(ink(SC, 54, (33, 24), 'burst', power=1.1))
    c, R = (34, 23.5), 20
    ic.glow(disc(c, R), '#2a86ff', 16, .7)
    # 差し伸べた掌から球へつながる水の帯
    l = Layer()
    b = disc(c, R)
    d = np.hypot(XX - c[0], YY - c[1]) / R
    t = .58 - .20 * d ** 3 + .09 * np.sin((YY * .34 + np.sin(XX * .16) * 1.6)) + .14 * (1 - grad((22, 8), (44, 42))) - .10
    l.fill(b, P.WATER, np.clip(t, .2, .8), line=1.2, ink=INKC)
    # 囚われた影
    n = Layer()
    ninja(n, 'float', (33.4, 27), 1.05, 24, rmp=ramp('#060e26 #0c1a3c #142a58 #203e78 #34609c #5c94c8'), scarf=ramp('#0f2a58 #1c4a88 #2f78b8'), skin=False, eyes='#e8fbff', scarf_dir=(-.6, -.9))
    n.rim('#8ad8fa', .75)
    n.outline('#050c22')
    n.clip(disc(c, R - .6))
    ic.put(l)
    ic.put(n)
    f = Layer()
    f.fill(cut(b, disc((c[0] - 1.6, c[1] - 2.2), R - .4)), P.WATER, .20)
    f.fill(cut(disc(c, R - 2.6), disc((c[0] - 1.3, c[1] - 1.7), R - 2.9)), P.WATER, .82, thr=.45)
    f.fill(cut(b, disc((c[0] + .8, c[1] + 1), R - .2)), P.WATER, .9)
    f.fill(Ribbon(arc(c, R - 4.6, 188, 262, 24), [.5, 3.4, 3.2, .5]).mask, P.WATER, .99)
    f.fill(disc((38.6, 7.8), 1.3), P.WATER, .99)
    for x, y, r in ((44, 14, 2.6), (47.6, 21, 1.7), (41, 8.6, 1.4), (22, 16.6, 1.7), (24.6, 11, 1.2), (47, 30, 2.0), (20.6, 29, 1.4), (44, 35.4, 1.3)):
        bubble(f, (x, y), r)
    ic.put(f)
    s = Layer()
    stream(s, [(16, 53), (20, 48.4), (26, 45), (31, 42)], [4.4, 6.4, 8, 13], seed=5, lines=3, line=.9)
    crest(s, [(22, 40), (28, 43.6), (35, 44.6), (43, 42)], 5, 6, 4, bend=1, lean=0, ink=FO, drops=False)
    ic.put(s)
    h = Layer()
    hand(h, 'cup', (-3, 55), -8, .92, arm=None)
    forearm(h, [(-3, 56), (-12, 60), (-24, 64)], 12, 'bandage')
    h.rim('#c9f4ff', .35)
    h.outline(INKC)
    ic.put(h)
    k = Layer()
    drops(k, [(55, 43, 1.4, 60), (52, 50, 1.2, 80), (42, 52, 1.5, 90), (33, 55, 1.1, 90), (59, 34, 1.0, 40)], ink=INKC)
    ic.put(k)
    return ic


@icon('suiton/uzushio')
def uzushio():
    ic = Icon(ink(SC, 64, (32, 32), 'swirl'))
    c = (32, 34)
    k = .80
    dx, dy = XX - c[0], (YY - c[1]) / k
    d = np.hypot(dx, dy)
    th = np.arctan2(dy, dx)
    ic.glow(oval(c, 28, 23), '#1a5cb0', 10, .8)
    l = Layer()
    edge = 28.5 + 1.4 * np.sin(th * 7) + .8 * np.sin(th * 13 + 1)
    m = (d < edge).astype(np.float32)
    ph = th / TAU - 3.6 * np.log(np.maximum(d, 1) / 28) / 2.2 * .55
    n = (noise(8, 5, 2) - .5) * .10
    a3 = (ph * 3 + n * 2) % 1
    t = .60 - .52 * (1 - d / 28) ** 1.0 + .17 * np.sin(a3 * TAU) + .10 * (dy < 0) * -1 + .08 * (dx < 0)
    l.fill(m, P.WATER, np.clip(t, .02, .84), line=1.0, ink=INKC)
    # 三筋の白い泡。外は太く、芯へ細る
    wd = np.clip(.05 + .15 * (d / 28), 0, 1)
    fo = m * (np.abs(a3 - .5) < wd) * (d > 5)
    l.fill(fo, P.FOAM, np.clip(.45 + .5 * (d / 28) + (a3 - .5) * 1.6, 0, .99), thr=.45)
    a6 = (ph * 3 + .5 + n * 3) % 1
    l.fill(m * (np.abs(a6 - .5) < .055) * (d > 8), P.WATER, .82, thr=.42)
    hole = oval((c[0], c[1] + .5), 5.6, 4.4)
    l.fill(hole, P.WATER, .03)
    l.fill(cut(hole, oval((c[0], c[1] - .8), 5.6, 4.4)), P.WATER, .48)
    # 縁で砕ける波頭
    for a, s, sd in ((200, 7.4, 1), (238, 8, 2), (285, 7.4, 3), (330, 7, 4), (20, 7, 5), (70, 7.6, 6), (118, 7.6, 7), (160, 7, 8)):
        q = arc(c, 27.6, a, a + 30, 12, ry=27.6 * k)
        crest(l, q, s, 4, sd, bend=1, lean=60, ink=FO, drops=sd % 2 == 0, both_ends=(.6, 1.1))
    l.outline(INKC)
    ic.put(l)
    # 引きずり込まれる者
    v = Layer()
    ninja(v, 'float', (42, 25), .74, 62, rmp=P.CLOTH, scarf=P.RED)
    v.rim('#c9f4ff', .6)
    v.outline(INKC)
    ic.put(v)
    return ic


@icon('suiton/suiryuu_shouten')
def suiryuu_shouten():
    # 水柱から身をくねらせて天へ昇る龍
    ic = Icon(ink(SC, 74, (32, 22), 'burst', power=1.3))
    ic.glow(oval((32, 28), 18, 24), '#2a86ff', 18, .8)
    D = ramp('#0a1c48 #113a80 #1a5cb2 #2b88da #54b6f4 #9ee2fc')
    B = ramp('#6ab8e8 #a8e2fa #dcf6ff #ffffff')
    M = ramp('#123a7c #1f6cc0 #3f9fe4 #7fd0f8 #c4f0ff')
    # 奥をくぐる胴(暗く沈めて手前と分ける)
    bk = Layer()
    scaled_body(bk, [(12, 47), (22, 42), (36, 42), (50, 47)], [8, 9.6, 10, 9], ramp('#081638 #0c2456 #113676 #1a4c96'), bias=-.05, pitch=5.4)
    bk.outline(INKC)
    ic.put(bk)
    l = Layer()
    scaled_body(l, [(30, 69), (42, 64), (51.5, 57), (55, 48), (49, 42)], [15, 14, 13, 11, 8], D, bias=.04, belly=B, fin=M, side=-1, pitch=5.6)
    scaled_body(l, [(28, 23), (17, 24), (8.6, 30.6), (8, 40), (14, 46.6)], [13, 13, 12, 10.6, 8], D, bias=.04, belly=B, fin=M, side=-1, pitch=5.6)
    dragon_head(l, (35.5, 19), 1.0, -20, rmp=D, horn=ramp('#6a4a3a #a88a5c #dcc48c #fff0c0'), mane=M, eye_c=('#ffd860', '#fffbe0'), mouth=ramp('#071434 #7a1a30 #c23a40 #f08a78'), teeth=ramp('#ffffff'), bias=.10, scales=False)
    l.rim('#ffffff', .45)
    l.outline(INKC, 1.3)
    ic.put(l)
    k = Layer()
    crest(k, [(8, 62), (17, 57), (28, 58.4)], 8, 5, 3, bend=-1, lean=-20, ink=FO)
    crest(k, [(27, 60), (39, 58), (52, 62)], 8, 6, 4, bend=1, lean=14, ink=FO)
    k.outline(INKC)
    ic.put(k)
    d = Layer()
    drops(d, [(4, 52, 1.3, -90), (62, 36, 1.4, -80), (62, 26, 1.0, -80), (30, 50, 1.2, -90), (38, 48, 1.0, -90)], ink=INKC)
    ic.put(d)
    return ic


@icon('suiton/daikaishou')
def daikaishou():
    # 里の屋根へ覆いかぶさる大波
    ic = Icon(ink(SC, 84, (46, 26), 'sky', -6, rmp='#071026 #0c1c3c #143058 #28507c #4a7ca4 #88b4cc', power=1.1))
    # 呑まれる家並み
    h = Layer()

    def roof(x, y, w, hh, dark=0.):
        rf = blob([(x - w * .5, y - .6, 1), (x - w * .30, y - hh * .34), (x - w * .16, y - hh, 1), (x + w * .16, y - hh, 1), (x + w * .30, y - hh * .34), (x + w * .5, y - .6, 1), (x + w * .44, y + 1.4, 1), (x - w * .44, y + 1.4, 1)])
        h.fill(rf, P.RED, np.clip(.70 - dark - .26 * (((XX - x) * .8) % 2.5 < .9) - .02 * (XX - x), 0, .99), line=.9)
        h.fill(Ribbon([(x - w * .19, y - hh - .3), (x + w * .19, y - hh - .3)], 1.7).mask, P.RED, .9 - dark, line=.6)
        h.fill(Ribbon([(x - w * .42, y + 1.2), (x + w * .42, y + 1.2)], .9).mask, P.GOLD, .7 - dark, thr=.42)

    def wall(x, y, w, hh):
        h.fill(poly([(x - w / 2, y), (x + w / 2, y), (x + w / 2, y + hh), (x - w / 2, y + hh)]), P.WASHI, np.clip(.60 - .3 * grad((x - w / 2, y), (x + w / 2, y)), 0, .99), line=.8)
        h.fill(poly([(x - 1.7, y + 1.8), (x + 1.8, y + 1.8), (x + 1.8, y + 4.6), (x - 1.7, y + 4.6)]), '#ffc860', .9, line=.6)
    # 五重塔と町家
    for k, (y, w) in enumerate(((36, 9), (42.4, 11.5), (49, 14))):
        wall(57.5, y, w * .5, 6)
        roof(57.5, y, w, 4.6, .12)
    h.fill(Ribbon([(57.5, 31.6), (57.5, 27)], [1.6, .6]).mask, P.GOLD, .7, line=.6)
    wall(47.5, 56, 9, 9)
    roof(47.5, 56, 17, 6.4)
    wall(61.5, 58, 9, 9)
    roof(61.5, 58, 15, 5.6)
    h.outline(P.EDGE[SC])
    ic.put(h)
    ic.glow(oval((22, 30), 18, 20), '#1a6ad8', 14, .5)
    l = Layer()
    # 巻きの内側(暗い洞)
    inner = blob([(28, 66, 1), (24, 52), (24, 38), (30, 27), (40, 21), (50, 22), (53, 27, 1), (46, 27), (40, 32), (37, 42), (40, 54), (48, 66, 1)])
    d = np.hypot(XX - 52, YY - 44)
    l.fill(inner, P.WATER, np.clip(.24 + .17 * np.sin(d * .82 + (noise(10, 3, 2) - .5) * 3) + .12 * grad((30, 50), (42, 22)), .02, .8), line=1.0, ink=INKC)
    l.fill(inner * (np.sin(d * .82 + (noise(10, 3, 2) - .5) * 3) > .84), P.WATER, .72, thr=.45)
    # 背
    bk = blob([(-4, 66, 1), (-4, 34), (3, 22), (13, 12), (26, 7), (40, 9), (49, 15), (54, 26, 1), (46, 20.6), (37, 20), (29, 25), (24, 34), (23.6, 47), (28, 58), (36, 66, 1)])
    d = np.hypot(XX - 44, YY - 48)
    w = d * .60 + (noise(13, 6, 2) - .5) * 4
    t = .44 + .15 * np.sin(w) - .10 * grad((10, 14), (18, 64)) + .1 * grad((30, 40), (22, 10))
    t = np.where(np.sin(w) > .74, .86, t)
    l.fill(bk, P.WATER, np.clip(t, .04, .95), line=1.0, ink=INKC)
    crest(l, [(4, 22), (13, 13), (25, 8), (38, 9.4), (48, 15), (53, 24)], 8.4, 11, 7, bend=1, lean=42, ink=FO, both_ends=(.55, 1.25))
    crest(l, [(30, 24.6), (38, 20.8), (46, 21.6), (52, 26)], 6, 6, 9, bend=1, lean=120, ink=FO, both_ends=(.5, 1.2))
    crest(l, [(18, 63), (27, 59), (36, 61), (44, 65)], 6.4, 6, 11, bend=1, lean=20, ink=FO)
    l.outline(INKC)
    ic.put(l)
    k = Layer()
    drops(k, [(48, 40, 1.2, 80), (43.6, 34, 1.1, 90), (44.4, 47, 1.0, 90), (61, 20, 1.2, 40)], P.FOAM, ink=FO)
    ic.put(k)
    return ic


@icon('suiton/kaiou_gunko')
def kaiou_gunko():
    ic = Icon(ink(SC, 94, (36, 24), 'burst', power=1.25))
    ic.glow(oval((32, 28), 24, 18), '#1a6ad8', 18, .7)
    # 遠くで跳ねる一頭
    bk = Layer()
    orca(bk, (52, 13), .42, -30, rmp=ramp('#0a1634 #143060 #20508c #3a7cbc #7cc0e8'), line=.6, open_=False)
    bk.outline(INKC)
    ic.put(bk)
    w = Layer()
    m = blob([(-3, 66, 1), (-3, 47), (8, 42), (20, 46), (32, 43), (46, 46), (57, 41), (67, 46), (67, 66, 1)])
    d = YY * .9 + 2.4 * np.sin(XX * .16)
    w.fill(m, P.WATER, np.clip(.36 + .18 * np.sin(d * .8) + .1 * (noise(8, 3, 2) - .5), .04, .9), line=1.0, ink=INKC)
    crest(w, [(-2, 47), (8, 42.4), (18, 45.6)], 7, 6, 3, bend=1, lean=10, ink=FO)
    crest(w, [(46, 46), (56, 41.4), (66, 45)], 7, 6, 4, bend=-1, lean=-10, ink=FO)
    ic.put(w)
    o = Layer()
    K = ramp('#050a1c #0a1634 #122a58 #1e4684 #3672b4 #74b4e4')
    orca(o, (33, 28), 1.0, -32, rmp=K, white=P.FOAM, eye_glow='#ffd860')
    o.rim('#d2f6ff', .75)
    o.outline(INKC)
    ic.put(o)
    # 波を割って迫る仲間の背びれ
    g = Layer()
    for x, y, s_ in ((9.5, 50, 1.0), (56, 52, 1.15)):
        g.fill(blob([(x + 5 * s_, y + 4, 1), (x + 3 * s_, y - 4 * s_), (x - 4 * s_, y - 12 * s_, 1), (x - 3 * s_, y - 4 * s_), (x - 5 * s_, y + 4, 1)]), K, np.clip(.62 - .05 * (XX - x + 3), .1, .9), line=.8)
    g.rim('#d2f6ff', .7)
    g.outline(INKC)
    ic.put(g)
    f = Layer()
    crest(f, [(3, 54), (13, 49), (24, 51), (31, 55)], 8.4, 7, 7, bend=1, lean=16, ink=FO)
    crest(f, [(28, 57), (40, 52), (52, 54), (62, 59)], 7.4, 8, 8, bend=-1, lean=-14, ink=FO)
    f.fill(blob([(-3, 66, 1), (-2, 57), (14, 54), (30, 58), (46, 55), (66, 60), (67, 66, 1)]), P.WATER, np.clip(.46 + .2 * np.sin(YY * 1.1 + XX * .2), 0, .9), line=.6, ink=INKC)
    f.outline(INKC)
    ic.put(f)
    k = Layer()
    drops(k, [(20, 40, 1.6, -110), (14, 33, 1.3, -120), (42, 44, 1.4, -70), (50, 36, 1.2, -60), (26, 46, 1.2, -90), (59, 28, 1.1, -50)], P.FOAM, ink=FO)
    ic.put(k)
    return ic


# ================================================================ 追加の二十
@icon('suiton/umiwari')
def umiwari():
    # 左右に割れた海の底を、朝の光へ向かって歩く
    ic = Icon(ink(SC, 101, (32, 34), 'wash', rmp='#0a4a5c #1f8a90 #5cc4b0 #b8ecc4 #f6f7cc #fffbe8', power=.9))
    v = np.array([32., 40.])
    ic.glow(oval((32, 36), 11, 22), '#fff6c8', 14, .9)
    s = Layer()
    # 砂の道
    path = poly([(29.6, 40), (34.4, 40), (56, 66), (8, 66)])
    s.fill(path, ramp('#6a4c34 #a07848 #d0a868 #f0d49a #fff2cc'), np.clip(.92 - .022 * (YY - 40) + .10 * (np.sin((XX - 32) / (YY - 36) * 9) > .55) * (YY > 44) - .16 * (noise(7, 5, 2) - .5), 0, .99), line=.7, ink='#2a1c14')
    ic.put(s)
    W = ramp('#03141f #062c3e #0c5266 #178390 #3fb6b0 #92e2cc #e4fbea')
    for q in (-1, 1):
        l = Layer()
        X = 32 + q * (XX - 32)
        # 壁: 奥の一点へ向かう面
        near = [(2.2 * q + 32, 40.4), (24.5 * q + 32, 67, 1), (36 * q + 32, 67, 1), (36 * q + 32, 4, 1), (27 * q + 32, 9), (15 * q + 32, 18.5), (6.5 * q + 32, 28), (2.8 * q + 32, 33)]
        m = blob([(p[0], p[1], 1) if len(p) == 2 and i in (0, 7) else p for i, p in enumerate(near)])
        d = np.maximum(.5, (XX - 32) * q)
        a = (YY - 38) / d
        dep = np.clip(d / 34, 0, 1)
        fold = np.sin(np.log(d + 1) * 11 + a * 1.2)
        l.fill(m, W, np.clip(.78 - .40 * dep + .09 * fold - .16 * (a > .25) * dep - .12 * a * dep, .10, .93), line=1.0, ink='#021018')
        # 落ちる白い筋
        for x0, k in (((6, .5), (10.5, 1.0), (27, 1.5)) if q > 0 else ((7.5, .8), (16, .7), (21.5, 1.6))):
            t = -.62 * x0 + 40
            l.fill(Ribbon([(32 + q * x0, t - 1), (32 + q * (x0 + .4), t + 8 * k + 3), (32 + q * (x0 + .1), t + 15 * k + 6)], [1.7 * k, 1.1 * k, .3]).mask, P.FOAM, .82, thr=.45)
        crest(l, [(32 + q * 30, 7.5), (32 + q * 21, 13.4), (32 + q * 12, 21), (32 + q * 5.6, 29)][::q], 6.6, 7, 15 + q, bend=-q, lean=26 * q, ink='#0a4050', both_ends=(1.2, .45) if q > 0 else (.45, 1.2))
        l.outline('#021018')
        ic.put(l)
        # 裾の泡
        k = Layer()
        k.fill(blob([(32 + q * 3, 41), (32 + q * 9, 47.6), (32 + q * 13, 50), (32 + q * 19, 57.6), (32 + q * 23, 60), (32 + q * 27, 66, 1), (32 + q * 33, 66, 1), (32 + q * 23, 56), (32 + q * 14, 47)]), P.FOAM, np.clip(.86 - .3 * (noise(5, 9 + q, 2)), 0, .99), line=.5, ink='#0a4050')
        ic.put(k)
    # 壁の中を行く鯨の影
    w = Layer()
    w.fill(blob([(71, 36), (64, 33.4), (57, 35.4), (52, 39), (48.6, 37.4, 1), (47, 39.6), (49.4, 41.2), (47.4, 44, 1), (50.6, 44.2), (54, 42.2), (60, 43.6), (61, 49, 1), (64.4, 44.6), (71, 45.6)]), ramp('#021520 #04283a #0a4054'), .30)
    w.fill(Ribbon([(70, 42.6), (63, 41.6), (57, 41)], [1.6, 1, .3]).mask, ramp('#0c5266 #3fb6b0'), .8, thr=.42)
    ic.put(w)
    n = Layer()
    ninja(n, {'head': (0, -13), 'neck': (0, -9), 'hip': (0, 2), 'el': (-6, -5), 'hl': (-10.5, -2.4), 'er': (6, -5), 'hr': (10.5, -2.4), 'kl': (-1.8, 8), 'fl': (-2.6, 15), 'kr': (2.4, 7.4), 'fr': (2.6, 12.4)}, (32, 45.6), .62, 0, rmp=P.CLOTH, scarf=P.RED, scarf_dir=(.9, -.35), skin=False)
    n.rim('#fff8d0', .85)
    n.outline(INKC)
    ic.put(n)
    return ic


@icon('suiton/shiraito')
def shiraito():
    # 糸に切り分けられて、ずれた月。結び目に雫が一つ
    ic = Icon(ink(SC, 57, (32, 30), 'wash', power=.95))
    ic.glow(disc((32, 31), 23), '#8fb8e0', 16, .7)
    cuts = [((32, 31), 24, 5.0), ((30, 24), -47, -4.4), ((36, 38), -12, 3.6), ((38, 30), 72, -3.4)]
    x, y = XX.astype(float).copy(), YY.astype(float).copy()
    edge = np.full_like(x, 99.)
    for (cx, cy), a, sh in cuts:
        d = np.array([math.cos(math.radians(a)), -math.sin(math.radians(a))])
        sd = (x - cx) * -d[1] + (y - cy) * d[0]
        edge = np.minimum(edge, np.abs(sd))
        x, y = x - d[0] * np.sign(sd) * sh * .5, y - d[1] * np.sign(sd) * sh * .5
    m = np.clip(21.5 - np.hypot(x - 32, y - 31), 0, 1) * np.clip((edge - .55) * 1.6, 0, 1)
    l = Layer()
    t = .93 - .017 * np.hypot(x - 25, y - 23) - .20 * (np.hypot(x - 38, y - 25) < 5) - .16 * (np.hypot(x - 27, y - 40) < 6.4) - .14 * (np.hypot(x - 41, y - 38) < 3.6) - .12 * (np.hypot(x - 22, y - 28) < 3)
    l.fill(m, ramp('#1a2c50 #39588a #7098c0 #a8cade #dceef2 #fbfff6'), np.clip(t + .08 * (np.clip(3 - edge, 0, 1)), .05, .97), line=.9, ink=INKC)
    l.outline(INKC)
    ic.put(l)
    # 糸
    w = Layer()
    for (cx, cy), a, L, wd in ((cuts[0][0], 24, 44, 1.25), (cuts[1][0], -47, 44, 1.1), (cuts[2][0], -12, 44, 1.0), (cuts[3][0], 72, 44, 1.1), ((14, 44), 38, 40, .8), ((50, 16), 8, 40, .8), ((20, 12), -20, 40, .7), ((52, 48), -66, 40, .8), ((10, 28), 84, 40, .7)):
        d = np.array([math.cos(math.radians(a)), -math.sin(math.radians(a))])
        o = np.array([cx, cy], float)
        w.fill(Ribbon([tuple(o - d * L), tuple(o), tuple(o + d * L)], [wd * .6, wd * 1.1, wd * .6]).mask, P.FOAM, .92 if wd > .9 else .66, thr=.30)
    ic.put(w)
    # 雫
    k = Layer()
    c = np.array([33.4, 30.4])
    b = blob([(c[0], c[1] - 1.5), (c[0] + 5.2, c[1] + 6.4), (c[0] + 4.0, c[1] + 11.6), (c[0], c[1] + 13.2), (c[0] - 4.0, c[1] + 11.6), (c[0] - 5.2, c[1] + 6.4)])
    k.fill(b, P.WATER, np.clip(.82 - .055 * (YY - c[1]) + .05 * (XX - c[0]) * -1 + .5 * np.clip((YY - c[1] - 10) * .4, 0, 1), .15, .95), line=1.0, ink=INKC)
    k.fill(oval((c[0] - 1.9, c[1] + 6.4), 1.3, 2.3, 14), P.FOAM, .98)
    k.outline(INKC, 1.2)
    ic.glow(disc((c[0], c[1] + 7), 6), '#bfe8ff', 9, .8)
    ic.put(k)
    return ic


@icon('suiton/kurage')
def kurage():
    # 灯りを抱いた海月が、触手をひろげて包む
    ic = Icon(ink(SC, 63, (32, 24), 'wash', rmp='#070a24 #141a48 #2a2f74 #4a4c9c #8a80c4 #cdb8e6', power=1.0))
    ic.glow(oval((32, 24), 24, 17), '#9a7cf0', 18, .85)
    V = ramp('#1c1450 #3f2f92 #6f58c8 #a58ce8 #d9c2fa #fff2ff')
    C = ramp('#123a6c #2478b0 #52b4d8 #a4e8ee #f0fffb')
    b = Layer()
    # 奥の触手
    for x, dx, ln, w in ((13, -5, 27, 1.7), (19, -1, 33, 1.7), (26, 2, 30, 1.6), (39, -3, 31, 1.6), (45, 2, 34, 1.7), (51.5, 5, 26, 1.7)):
        b.fill(Ribbon([(x, 29), (x + dx * .9 + 2, 29 + ln * .35), (x + dx * .3 - 2, 29 + ln * .7), (x + dx * 1.5 + 1, 29 + ln)], [w, w * .85, w * .7, .3]).mask, C, .62, line=.6, ink=INKC, thr=.36)
    ic.put(b)
    # 縮れた口腕
    m = Layer()
    for x, dx, ln, sg in ((25.5, -4, 27, 1), (32, 0, 32, -1), (38.5, 4, 27, -1)):
        r = Ribbon([(x, 26), (x + dx * .4 + 2.4 * sg, 26 + ln * .35), (x + dx * .8 - 2 * sg, 26 + ln * .7), (x + dx * 1.4 + sg, 26 + ln)], [6.6, 7.2, 5.0, .8])
        m.fill(r.mask, V, np.clip(.62 + .26 * np.sin(r.s * 1.5 + r.v * 2.4) - .22 * np.abs(r.v), .1, .98), line=.8, ink=INKC)
    m.outline(INKC)
    ic.put(m)
    # 傘
    l = Layer()
    top = blob([(6, 30, 1), (6.6, 20), (14, 9.6), (24, 5), (32, 4), (40, 5), (50, 9.6), (57.4, 20), (58, 30, 1), (53, 32.6), (48.5, 29.6, 1), (43, 33.4), (37.6, 30, 1), (32, 33.8), (26.4, 30, 1), (21, 33.4), (15.5, 29.6, 1), (11, 32.6)])
    h = np.hypot((XX - 24) / 26, (YY - 11) / 22)
    l.fill(top, V, np.clip(.86 - .52 * h + .08 * (YY > 27), .08, .97), line=1.1, ink=INKC)
    for x1 in (9, 15.5, 21, 26.4, 32, 37.6, 43, 48.5, 55):
        l.fill(Ribbon([(32 + (x1 - 32) * .18, 8), (32 + (x1 - 32) * .72, 16), (x1, 29)], [.5, .9, 1.0]).mask, V, .90, thr=.36)
    # 四つの輪
    for x, y, rx, ry in ((24.4, 17.4, 5.2, 3.7), (39.6, 17.4, 5.2, 3.7), (32, 12.4, 4.6, 2.9), (32, 23, 5.6, 3.6)):
        l.fill(cut(oval((x, y), rx, ry), oval((x, y + .2), rx - 2, ry - 1.7)), ramp('#a05818 #f0a838 #ffe48a #fffbe0'), np.clip(.95 - .10 * (YY - y + 3), .3, .98), line=.7, ink='#2a1450')
    l.rim('#f6ecff', .75)
    l.outline(INKC, 1.3)
    ic.put(l)
    # 縁の光の粒
    k = Layer()
    for x, y, r in ((11, 33.4, 1.5), (21, 34.6, 1.9), (32, 35, 1.5), (43, 34.6, 1.9), (53, 33.4, 1.5), (15.5, 30.6, 1.0), (26.4, 31, 1.0), (37.6, 31, 1.0), (48.5, 30.6, 1.0)):
        k.fill(disc((x, y), r), ramp('#ffe08a #fffbe0 #ffffff'), .9)
        ic.glow(disc((x, y), r), '#ffe9a0', 4, .7)
    ic.put(k)
    return ic


@icon('suiton/suisha')
def suisha():
    # 水でできた水車。桶を越えた水が、前へ簾になって落ちる
    ic = Icon(ink(SC, 71, (38, 28), 'wash', power=.95))
    ic.glow(disc((37, 30), 23), '#3a86d8', 18, .8)
    W = ramp('#0a2350 #15458a #2a70b8 #56a4d8 #a0d8ee #eafcff')
    c, rx, ry, dx = np.array([39., 31.]), 18.5, 24.5, -13.
    at = lambda a, r=1., q=0.: (c[0] + q * dx + math.sin(math.radians(a)) * rx * r, c[1] - math.cos(math.radians(a)) * ry * r)
    # 奥の輪と、桶
    b = Layer()
    b.fill(cut(oval((c[0] + dx, c[1]), rx, ry), oval((c[0] + dx, c[1]), rx - 4, ry - 4.6)), W, np.clip(.36 + .12 * np.sin(YY * .5), .1, .6), line=1, ink=INKC)
    ic.put(b)
    for i in sorted(range(10), key=lambda i: -math.sin(math.radians(i * 36 + 14))):
        a = i * 36 + 14
        o, n, o2, n2 = at(a, .97), at(a, .66), at(a, .97, 1), at(a, .66, 1)
        k = Layer()
        m = poly([o, n, n2, o2])
        k.fill(m, W, np.clip(.42 + .26 * math.cos(math.radians(a - 300)) + .07 * np.sin((XX * .35 + YY) * 1.3), .1, .85), line=1, ink=INKC)
        ic.put(k)
    # 手前の輪と輻
    f = Layer()
    for i in range(6):
        a = i * 60 + 8
        for s in (-5, 5):
            f.fill(Ribbon([at(a + s, .14), at(a + s * .55, .92)], [1.5, 1.5]).mask, W, .90 - .16 * (i in (2, 3)), line=.7, ink=INKC, thr=.4)
    ring = cut(oval(tuple(c), rx + 1.6, ry + 1.6), oval(tuple(c), rx - 2.6, ry - 3.0))
    th = np.degrees(np.arctan2((XX - c[0]) / rx, -(YY - c[1]) / ry))
    g = np.sin(np.hypot((XX - c[0]) / rx, (YY - c[1]) / ry) * 34 + th * .12)
    f.fill(ring, W, np.clip(.66 - .20 * np.cos(np.radians(th - 130)) + .10 * g - .3 * (np.abs((th + 7.5) % 30 - 15) < 1.4), .12, .97), line=1.1, ink=INKC)
    f.fill(cut(oval(tuple(c), rx * .60, ry * .60), oval(tuple(c), rx * .47, ry * .47)), W, np.clip(.56 + .10 * g, .1, .9), line=.8, ink=INKC)
    f.fill(oval(tuple(c), 4.2, 5.2), W, .82, line=1, ink=INKC)
    f.fill(oval(tuple(c), 1.7, 2.1), W, .20)
    f.rim('#eafcff', .7)
    f.outline(INKC, 1.2)
    ic.put(f)
    # 前へ落ちる簾
    v = Layer()
    for x0, y0, x1, w, t in ((25.5, 9.5, 5.5, 3.6, .80), (21, 13.6, 10.6, 3.0, .60), (27.6, 12.6, 14.8, 2.6, .92), (18.6, 21, 2.8, 2.2, .70)):
        r = Ribbon([(x0, y0), (x0 - (x0 - x1) * .62, y0 + 8), (x1 + 1.2, y0 + 26), (x1, 56.5)], [w * .8, w * 1.15, w, w * .7])
        v.fill(r.mask, P.WATER if t < .75 else P.FOAM, np.clip(t + .12 * np.sin(r.v * 3) - .10 * np.abs(r.v), .1, .98), line=.8, ink=INKC)
    v.outline(INKC)
    ic.put(v)
    # 裾の泡
    s = Layer()
    crest(s, [(1, 57), (14, 55.4), (28, 58.4), (45, 57), (62, 59.4)], 6.2, 9, 5, bend=1, lean=-8, ink=INKC)
    s.fill(blob([(-2, 58), (10, 56.4), (24, 59.4), (44, 57.6), (66, 60), (66, 67, 1), (-2, 67, 1)]), P.WATER, np.clip(.62 + .16 * noise(6, 3, 2) - .03 * (YY - 57), .1, .9), line=.9, ink=INKC)
    splash(s, (8, 57), 11, -150, -30, 6, 4, 2.4)
    s.outline(INKC)
    ic.put(s)
    return ic
