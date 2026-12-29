"""氷遁の10枚。蒼い闇に、硬い面と白い稜線。氷は「割れ面」、雪は「柔らかい丸み」で描き分ける。"""
from nkicon import *
from nkicon.more_1 import *


SC = 'hyoton'
INKC = '#081634'
SNOWR = ramp('#24407a #4a74b0 #82aedc #b8d8f2 #e2f2fc #ffffff')
NIGHT = ramp('#0b1430 #16264e #24406e #3a6494 #6a9cc4 #b0d8ec')
ENEMY = ramp('#1a1020 #38203a #5c3450 #8a5068 #c08088 #f0c0b4')


def frost_burst(l, c, R, seed=0, n=11, a0=0, a1=360, w=5., rmp=FROST, squash=1.):
    """着氷して弾けた氷の花。放射状の結晶。"""
    rng = np.random.default_rng(seed)
    q = []
    for i in range(n):
        a = math.radians(a0 + (a1 - a0) * (i + .5) / n + rng.uniform(-6, 6))
        q.append((a, R * rng.uniform(.62, 1.) * (1.08 if i % 2 else .8)))
    for a, L in sorted(q, key=lambda v: math.sin(v[0])):
        t = (c[0] + math.cos(a) * L, c[1] + math.sin(a) * L * squash)
        crystal(l, c, t, w * rng.uniform(.8, 1.1), rmp, ink=INKC, line=.9)


@icon('hyoton/hyoushin')
def hyoushin():
    # 平行に飛ぶ細い氷の針。先頭が地に刺さり霜が咲く
    ic = Icon(ink(SC, 4, (40, 40), 'slash', 42, power=1.3))
    A = 42
    r = math.radians(A)
    d = np.array([math.cos(r), math.sin(r)])
    N = [((58, 26), 27, 4.6), ((16.6, 55), 24, 4.4), ((41, 24.6), 33, 6.0), ((33, 53), 34, 6.0), ((51, 47), 46, 8.2)]
    for (x, y), L, w in N:
        e = np.array([x, y]) - d * L * .5
        swoosh(ic, [tuple(e), tuple(e - d * 12), tuple(e - d * 26)], [w * 1.5, w, .4], '#1c4a86 #3f86c0 #aee6f8 #ffffff', int(x), .6, .4)
    l = Layer()
    frost_burst(l, (51.6, 49), 16, 3, 13, 128, 412, 4.6)
    l.outline('#050c20', 1.)
    ic.put(l)
    ic.glow(disc((50, 47), 6), '#8fdcff', 12, .85)
    k = Layer()
    for t, L, w in N:
        needle(k, t, A, L, w)
    k.outline('#050c20', 1.2)
    ic.put(k, shadow=.3)
    flare(ic, (50.6, 47), 8, FROST, 8, 5, 10, '#8fdcff', .7)
    ic.sparks([(41, 24.6, 1), (57.6, 26, 1), (33, 53, 1), (16, 54.6, 0), (24, 8, 1), (8, 38, 1), (60, 12, 1), (42, 61, 0)], '#ffffff', '#aee6f8')
    return ic


@icon('hyoton/shimobashiri')
def shimobashiri():
    # 地を走る霜が足をとらえる
    ic = Icon(ink(SC, 14, (40, 22), 'sky', 4, rmp='#081026 #0e1c3c #18305a #28507e #447cac #7cb4d4', power=1.1))
    g = Layer()
    m = poly([(-2, 30), (66, 24), (66, 67), (-2, 67)])
    f = streak(-6, 14, 1.8, 3)
    g.fill(m, NIGHT, np.clip(.34 - .012 * (YY - 28) + (f - .5) * .3 + .10 * np.exp(-((XX - 40) / 14) ** 2), .03, .8), line=1., ink=INKC)
    # 霜の道
    tr = [(-4, 62), (10, 54), (26, 53), (38, 44), (52, 41)]
    r = Ribbon(tr, [17, 14, 12, 10, 14])
    p = warp(r.mask, 2.6, 5, 3)
    g.fill(p, FROST, np.clip(.66 - .30 * np.abs(r.v) + (noise(4, 3, 2) - .5) * .4, .1, .95), line=.9, ink=INKC)
    ic.put(g)
    ic.glow(p, '#5cb8f0', 8, .5)
    bk = Layer()
    # 足: すねまで凍った敵
    LG = ramp('#1a1020 #38203a #5c3450 #8a5068 #b87c80 #e8b8a8')
    for x, dx, b in ((55, 1.6, -.08), (43.6, -1.4, .05)):
        rr = Ribbon([(x + dx * 1.6, -4), (x + dx * .4, 12), (x, 34)], [13, 11.4, 8.6])
        bk.fill(rr.mask, LG, np.clip(.52 - .34 * rr.v + b + (streak(80, 10, 1.6, 5) - .5) * .14, .03, .95), line=1., ink='#0c0614')
        w = Ribbon([(x + dx * .3, 16), (x, 34)], [10.4, 8.4])
        tw = ((w.s / 4.2 + w.v * .55) % 1)
        bk.fill(w.mask, P.BANDAGE, np.clip(.60 - .40 * w.v + b, .05, .98), line=.9, ink='#0c0614')
        for y in (16.5, 20.5, 24.5, 28.5):
            bk.fill(line([(x - 6, y + 2.6), (x + 6, y - 1.4)], .95) * w.mask, P.BANDAGE, .16, thr=.42)
        fz = warp(w.mask * (YY > 25.5), 2.2, 3, int(x)) * w.mask
        bk.fill(fz, FROST, np.clip(.80 - .30 * w.v, .1, .98), thr=.5)
        ft = blob([(x - 4.4, 32, 1), (x + 4.4, 32, 1), (x + 4.6, 39), (x - 2, 40.4), (x - 10, 40), (x - 9.4, 36.4), (x - 5, 35)])
        bk.fill(ft, LG, np.clip(inflate(ft, 4, .6) * .6 + b, 0, .8), line=.9, ink='#0c0614')
    bk.rim('#cfeeff', .5)
    bk.outline('#060a1c', 1.1)
    ic.put(bk)
    l = Layer()
    # 足へ噛みつく氷柱
    for b, t, w in (((62.6, 46), (64, 18), 7.4), ((34.6, 46), (31, 24), 7), ((49.4, 44), (49.6, 21), 6), ((58, 50), (60.6, 33), 7), ((50, 52), (50.4, 36), 6.6)):
        crystal(l, b, t, w, FROST, ink=INKC, line=1.)
    # 走ってきた霜柱: 手前から背が伸びていく
    for i, (x, y, h, w, ln) in enumerate(((4, 58, 7, 4.6, 3), (10.6, 62, 9, 5.2, 4), (11, 55, 10, 5, 4), (18.6, 60, 12, 5.8, 4.4), (20, 53.6, 13, 5.4, 4.4), (27.6, 58, 15, 6.2, 4.6), (29.4, 51.6, 15, 5.8, 3.6), (36, 57, 15, 6.4, 3), (43.6, 59, 11, 6, 1.4), (53, 59, 10, 6, -1.4), (61, 58, 12, 6, -1))):
        crystal(l, (x, y), (x + ln, y - h), w, FROST, ink=INKC, line=1.)
    l.rim('#ffffff', .45)
    l.outline('#050c20', 1.1)
    ic.put(l, shadow=.3)
    ic.glow(oval((48, 44), 11, 5), '#b8f0ff', 8, .5)
    s = Layer()
    snowflake(s, (12, 14), 6.4, 12, 1.6, line=.8)
    ic.put(s)
    ic.sparks([(5, 34, 1), (22, 12, 1), (12, 42, 1), (31, 8, 0), (33, 36, 1), (49, 22, 1), (7, 24, 0)], '#ffffff', '#74bfe6')
    return ic


@icon('hyoton/tsurara_otoshi')
def tsurara_otoshi():
    # 雪雲から、巨大な氷柱が真下へ落ちる
    ic = Icon(ink(SC, 24, (32, 40), 'calm', power=1.2))
    for x, y0, y1, w, s in ((14, 18, 50, 3, 1), (24, 18, 44, 2, 2), (44, 18, 46, 2.4, 3), (54, 18, 46, 3, 4), (33, 14, 36, 4, 5)):
        swoosh(ic, [(x, y1), (x, (y0 + y1) / 2), (x, y0)], [w, w * .8, .4], '#2a5c9a #74bfe6 #defaff', s, .4, .5)
    ic.glow(oval((32, 58), 26, 5), '#5cb8f0', 9, .6)
    l = Layer()
    for x, y0, y1, w in ((8.4, 11, 35, 7.6), (57, 11, 31, 7.6), (17, 23, 52, 10.4), (49.6, 27, 57, 10.4), (33, 8, 62, 18)):
        # 逆さの六角錐: 上が太く、段のくびれ
        q = lambda a, b, tn: l.fill(poly([(x + p[0] * w * .5, p[1]) for p in a]), FROST, b, line=tn, ink=INKC)
        L = y1 - y0
        out = [(-.78, y0), (.78, y0), (1, y0 + L * .16), (.62, y0 + L * .56), (0, y1), (-.62, y0 + L * .56), (-1, y0 + L * .16)]
        q(out, .5, 1.1)
        if y0 > 20:
            q([(-.78, y0), (-.30, y0 - 3.4), (.20, y0 - 1.4), (.78, y0), (.34, y0 + L * .05), (-.30, y0 + L * .06)], .97, 1.1)
        q([(-.78, y0), (-.30, y0 + L * .06), (-.34, y0 + L * .60), (-.62, y0 + L * .56), (-1, y0 + L * .16)], .80, 0)
        q([(-.62, y0 + L * .56), (-.34, y0 + L * .60), (0, y1)], .66, 0)
        q([(-.30, y0 + L * .06), (.34, y0 + L * .04), (.24, y0 + L * .62), (-.34, y0 + L * .60)], .58, 0)
        q([(-.34, y0 + L * .60), (.24, y0 + L * .62), (0, y1)], .92, 0)
        q([(.34, y0 + L * .04), (.78, y0), (1, y0 + L * .16), (.62, y0 + L * .56), (.24, y0 + L * .62)], .28, 0)
        q([(.62, y0 + L * .56), (0, y1), (.24, y0 + L * .62)], .14, 0)
        l.fill(zig([(x - w * .15, y0 + L * .06), (x - w * .17, y0 + L * .60), (x, y1 - 1)], [1.2, 1.2, .5]), FROST, .99, thr=.42)
        l.fill(zig([(x - w * .31, y0 + L * .56), (x - w * .17, y0 + L * .60), (x + w * .12, y0 + L * .62)], [.6, 1.1, .6]), FROST, .97, thr=.42)
        l.fill(zig([(x + w * .05, y0 + L * .22), (x + w * .10, y0 + L * .32), (x - w * .04, y0 + L * .40)], [.8, 1, .4]), FROST, .30, thr=.42)
    l.outline('#050c20', 1.2)
    ic.put(l, shadow=.3)
    c = Layer()
    smoke(c, [(6, 5, 8, -.2), (22, 2, 9, -.18), (42, 3, 9, -.16), (59, 5, 8, -.2), (13, 11, 7.6, -.02), (51, 10.6, 8, -.05), (31, 7, 9, .02), (24, 13.4, 6, .08), (41, 13, 6, .04)], P.SNOW, seed=4, ink=INKC, line=.8)
    ic.put(c, shadow=.35)
    g = Layer()
    frost_burst(g, (33, 63.6), 17, 5, 8, 190, 350, 5)
    dust(g, [(21, 63, 4.4), (47, 63, 4.6), (56, 62, 3.4), (12, 62, 3.6)], P.SNOW, seed=2, ink=INKC)
    ic.put(g)
    ic.sparks([(34, 56, 2), (13, 48, 1), (54, 47, 1), (28, 30, 1), (60, 30, 0), (5, 34, 0), (40, 46, 1)], '#ffffff', '#aee6f8')
    return ic


@icon('hyoton/hyoukajun')
def hyoukajun():
    # 氷の花が盾となって開き、手裏剣を弾く
    ic = Icon(ink(SC, 34, (28, 34), 'burst', power=1.1))
    c = np.array([27.5, 34.])
    ic.glow(disc(c, 20), '#58c8f0', 16, .6)
    l = Layer()
    T = lambda r, a, sx=.92: tuple(c + [math.cos(a) * r * sx, math.sin(a) * r])
    rot = -14
    for n, R, r0, off, b, w in ((8, 28.5, 7, 22.5, -.14, .40), (8, 21.6, 5, 0, .02, .44)):
        order = sorted(range(n), key=lambda i: math.sin(math.radians(rot + off + i * 360 / n)))
        for i in order:
            a = math.radians(rot + off + i * 360 / n)
            P1 = [T(r0, a), T(R * .56, a - w), T(R * .84, a - w * .52), T(R, a), T(R * .84, a + w * .52), T(R * .56, a + w)]
            m_ = T(R * .66, a)
            nrm = lambda t: np.clip(.56 + .34 * (math.cos(t) * -.6 + math.sin(t) * -.76), .05, .95)
            l.fill(poly(P1), GLACIER, .5, line=1.1, ink=INKC)
            for t1, tn in (([P1[0], P1[1], m_], nrm(a - 1.2)), ([P1[1], P1[2], m_], nrm(a - .9) + .10), ([P1[2], P1[3], m_], nrm(a - .5) + .20), ([P1[3], P1[4], m_], nrm(a + .5) + .02), ([P1[4], P1[5], m_], nrm(a + .9) - .06), ([P1[5], P1[0], m_], nrm(a + 1.2) - .14)):
                l.fill(poly(t1), GLACIER, np.clip(tn + b, .05, .96))
            l.fill(zig([P1[0], m_, P1[3]], [.6, 1.1, .5]), GLACIER, .99, thr=.42)
            l.fill(zig([P1[1], m_, P1[5]], [.3, .9, .3]), GLACIER, .92, thr=.46)
    # 芯: 六角の宝石
    h = [T(8.6, math.radians(rot + 30 + k * 60)) for k in range(6)]
    k_ = [T(4.8, math.radians(rot + 30 + k * 60)) for k in range(6)]
    l.fill(poly(h), FROST, .5, line=1.1, ink=INKC)
    for i in range(6):
        a = math.radians(rot + 60 + i * 60)
        l.fill(poly([h[i], h[(i + 1) % 6], k_[(i + 1) % 6], k_[i]]), FROST, np.clip(.55 + .4 * (math.cos(a) * -.6 + math.sin(a) * -.76), .08, .95))
    l.fill(poly(k_), FROST, np.clip(.86 - .05 * (XX - c[0] + YY - c[1]), .4, .99))
    l.fill(line([T(4, math.radians(-150)), T(4, math.radians(-110))], 1.2), FROST, .99, thr=.42)
    l.rim('#ffffff', .4)
    l.outline('#050c20', 1.2)
    ic.put(l)
    # 弾かれた手裏剣
    s = Layer()
    for a, L in ((-34, 14), (-60, 9), (-8, 10), (20, 7), (-88, 7)):
        r = math.radians(a)
        s.fill(poly([(46 + math.cos(r + .5) * 2, 23 + math.sin(r + .5) * 2), (46 + math.cos(r) * L, 23 + math.sin(r) * L), (46 + math.cos(r - .5) * 2, 23 + math.sin(r - .5) * 2)]), FROST, .97, line=.7, ink=INKC)
    ic.put(s)
    k = Layer()
    shuriken(k, (53, 13), 12, 20, 4, rmp=ramp('#2a2438 #544c68 #8c86a4 #c4c0d4 #f0eef8 #ffffff'), line=1., bias=.12, thin=.44)
    k.rim('#ffffff', .4)
    k.outline('#050c20')
    ic.put(k, shadow=.3)
    flare(ic, (46, 23), 8, FROST, 8, 3, 20, '#8fdcff', .8)
    q = Layer()
    for x, y, r, a in ((60, 30, 2.6, 20), (41, 6, 2.2, -30), (56, 40, 1.8, 50), (34, 3, 1.4, 0)):
        shard(q, move([(0, -1.4), (1, .2), (-.2, 1.2), (-1, 0)], (x, y), a, r), (x, y), line=.8)
    ic.put(q)
    ic.sparks([(10, 10, 1), (5, 48, 1), (20, 60, 1), (50, 54, 1), (59, 50, 0)], '#ffffff', '#94dbea')
    return ic


@icon('hyoton/hyoujintou')
def hyoujintou():
    # 冷気をまとう氷の刀。切っ先は左上へ、反りを見せて
    ic = Icon(ink(SC, 44, (30, 28), 'slash', 45, power=1.15))
    fog = Layer()
    for p, w, s in (([(64, 58), (44, 44), (22, 36), (-2, 38)], 8, 3), ([(60, 66), (40, 58), (20, 52), (2, 56)], 5.4, 5), ([(66, 34), (56, 18), (42, 6), (26, -2)], 5.4, 7)):
        wind(fog, p, w, ramp('#12305c #1f5088 #3f86bc #7cc0e4 #c4ecfa'), seed=s, line=0, tone=.42, dry=1.2, lead=-1, alpha=.8)
    ic.put(fog)
    l = Layer()
    base = (45.5, 46.5)
    p = [base, (35.5, 31.4), (22, 17), (4.6, 5)]
    r = Ribbon(p, lambda u: 9.0 if u < .84 else max(9.0 * max(1 - (u - .84) / .16, 0) ** .8, .3), cap=False)
    ic.glow(r.mask, '#4cb8ff', 11, .85)
    fl = noise(3, 3, 2)
    wv = .16 * np.sin(r.s * .9) + (fl - .5) * .24
    # v<0 が峰側(右上)、v>0 が刃側(左下)
    tt = np.where(r.v < -.30, .40, np.where(r.v < .22 + wv, .20 + .16 * (r.v + .3) + (fl - .5) * .22, np.where(r.v < .62, .74, .97)))
    l.fill(r.mask, FROST, np.clip(tt, .03, .99), line=1.2, ink=INKC)
    l.fill(both(r.mask, (np.abs(r.v + .34) < .10).astype(float)), FROST, .95, thr=.4)
    # 刀身に咲く霜
    for u, L in ((.10, 4.0), (.27, 3.6), (.44, 3.4), (.60, 3.0)):
        c, tg, wd = r.at(u)
        tg = np.array(tg)
        q = np.array([-tg[1], tg[0]])
        c = np.array(c)
        for j in (-1, 0, 1):
            e = tg * math.cos(j * .9) + q * math.sin(j * .9)
            l.fill(zig([tuple(c), tuple(c + e * L)], [.95, .6]), '#ffffff', .5, thr=.42)
    # 鍔元から這い上がる結晶
    for u, sg, L, a, w in ((.0, -1, 10, .55, 5), (.0, 1, 9, .6, 4.6), (.10, -1, 6.4, .5, 4), (.10, 1, 6, .5, 3.8)):
        c, tg, wd = r.at(u)
        tg = np.array(tg)
        q = np.array([-tg[1], tg[0]]) * sg
        e = np.array(c) + q * 3.4
        v = tg * math.cos(a) + q * math.sin(a)
        crystal(l, tuple(e - v * 2), tuple(e + v * L), w, FROST, ink=INKC, line=.9)
    hilt(l, base, 52, 26, 6.4, wrap=P.NAVY, guard=P.IRON, line=1.)
    l.rim('#ffffff', .35)
    l.outline('#050c20', 1.2)
    ic.put(l, shadow=.25)
    ic.sparks([(5.6, 6, 2), (20, 18, 1), (33, 33, 1), (12, 30, 1), (24, 47, 1), (54, 14, 1), (38, 60, 0), (10, 54, 1), (59, 30, 0), (46, 24, 1)], '#ffffff', '#74bfe6')
    s = Layer()
    snowflake(s, (12, 44), 5, 10, 1.05, line=.7, arms=0)
    snowflake(s, (47, 11), 4.4, 25, 1.05, line=.7, arms=0)
    ic.put(s)
    return ic


@icon('hyoton/hyouzoushin')
def hyouzoushin():
    # 斬られたのは氷の像。本体は影へ退く
    ic = Icon(ink(SC, 54, (26, 26), 'burst', power=1.2))
    n0 = Layer()
    ninja(n0, 'dash', (52, 15), .90, -10, rmp=P.CLOTH, scarf=P.RED, scarf_dir=(-1, .1), eyes='#8fdcff')
    n0.tint(n0.hi, '#1c3470', .34, 'mix')
    n0.rim('#8fdcff', .5)
    n0.outline('#050c20')
    ic.put(n0)
    ic.glow(oval((25, 30), 14, 24), '#58c0f8', 15, .8)
    n = Layer()
    ninja(n, 'seal', (24.5, 38.6), 1.60, rmp=ramp('#0c0c0c #282828 #484848 #686868 #888888'), scarf=None, line=.8)
    m = n.hi.copy()
    # 描いた姿の明暗を、画素のまま氷の色へ置き換える
    g = (n.rgb * [.30, .59, .11]).sum(-1)
    g = g / max(g.max(), 1e-3)
    yy, xx = np.mgrid[0:64, 0:64]
    t, c = facets(m, 7, 20, .40, .5, open_=.55)
    lo = t.reshape(64, S, 64, S).mean((1, 3))
    lv = np.clip(.14 + .70 * g + np.floor((lo - .5) * 5) / 5 * .60 - .010 * (xx - 24) - .004 * (yy - 34), .12, .999)
    lv = np.where(g < .10, .02, lv)
    n.rgb[...] = FROST[(lv * len(FROST)).astype(int)]
    n.fill(c * m, FROST, .97, thr=.5)
    # 額当てと目もと
    n.fill(Ribbon([(19.6, 9.4), (26, 9.4), (32.4, 8.6)], 2.6).mask * m, FROST, .52, line=.7, ink='#1c3f78', inside=True)
    n.fill(blob([(25, 11.6, 1), (32.6, 11, 1), (32.6, 14, 1), (26, 14.4)]) * m, FROST, .10, thr=.45)
    n.fill(line([(28, 12.8), (31, 12.6)], 1.2) * m, '#ffffff', .5, thr=.42)
    # 刀傷と、そこから広がる亀裂
    ck = zig([(41, 17), (32, 25), (34, 29), (23, 35), (25, 40), (11, 49)], [1, 2.2, 1.8, 2.4, 2, .6])
    n.fill(shift(ck, 1, 1) * (1 - ck) * m, FROST, .99, thr=.5)
    n.fill(ck * m, FROST, .0, thr=.42)
    for p in ([(32, 25), (27, 21), (25, 15)], [(25, 38), (31, 43), (31, 50)], [(23, 35), (17, 31)]):
        n.fill(zig(p, [1.3, 1., .4]) * m, FROST, .04, thr=.42)
    l = Layer()
    l._over(n.rgb, n.a)
    l.hi = np.maximum(l.hi, n.hi)
    for b, tp, w in (((7, 60), (3, 45), 7), ((42, 60), (47, 45), 7.4), ((13, 63), (10, 51), 6.6), ((36, 63), (39, 51), 6.6), ((25, 66), (25, 56), 8), ((51, 65), (57, 53), 6.4), ((1, 65), (-3, 56), 6), ((32, 66), (33, 58), 6), ((18, 66), (17, 57), 6)):
        crystal(l, b, tp, w, FROST, ink=INKC, line=1.)
    l.rim('#ffffff', .6)
    l.outline('#050c20', 1.3)
    ic.put(l, shadow=.2)
    k = Layer()
    for x, y, r, a in ((44, 31, 2.8, 20), (39, 6, 2.0, -20), (50, 38, 2.2, 40), (5, 30, 2.4, -30), (43, 41, 1.6, 10), (9, 17, 1.7, 30)):
        shard(k, move([(0, -1.4), (1, .1), (-.2, 1.3), (-1, 0)], (x, y), a, r), (x, y), line=.8)
    ic.put(k)
    ic.fill(Ribbon([(50, 9), (31, 27), (4, 55)], [.3, 1.7, .3]).mask, '#ffffff', .9, thr=.5, alpha=.8)
    flare(ic, (42, 16.6), 7, FROST, 6, 3, 10, '#8fdcff', .7)
    ic.sparks([(16, 10, 1), (56, 40, 1), (40, 58, 1), (6, 40, 0), (33, 9, 1)], '#ffffff', '#aee6f8')
    return ic


@icon('hyoton/fubuki')
def fubuki():
    # 横殴りの吹雪。身をかばう者が白く埋もれていく
    ic = Icon(ink(SC, 64, (24, 24), 'slash', 20, power=1.2))
    W_ = ramp('#16305e #2e5c9a #6498cc #a8d2f0 #e0f4ff #ffffff')
    bk = Layer()
    for p, w, s, tn in (([(-4, 2), (18, 9), (40, 7), (68, 16)], 8, 1, .5), ([(-4, 19), (16, 27), (40, 25), (68, 33)], 8, 2, .44), ([(-4, 37), (20, 45), (44, 43), (68, 51)], 7, 3, .5)):
        wind(bk, p, w, W_, seed=s, line=0, tone=tn, dry=1.1, lead=-1, alpha=.9)
    ic.put(bk)
    n = Layer()
    ps = dict(POSES['stand'], head=(-1.0, -14.6), el=(-7.4, -10), hl=(-6.6, -16.4), er=(-3.0, -7), hr=(-8.4, -9.4))
    EN = ramp('#1a1020 #40203c #6c3450 #9c5468 #cc8c8c #f4c8b8')
    ninja(n, ps, (41, 41), 1.52, 6, rmp=EN, scarf=P.RED, scarf_dir=(1, .05))
    sn = both(n.hi, 1 - shift(n.hi, 3.0, 1.0))
    n.fill(warp(sn, .8, 3, 4), SNOWR, .90, thr=.45)
    n.tint(grad((30, 44), (36, 64)) * n.hi, '#b8dcf4', .85, 'mix')
    n.outline('#070a20', 1.3)
    ic.glow(n.hi, '#0c1a44', 6, .3)
    ic.put(n)
    sd = Layer()
    m = blob([(-3, 58), (12, 56), (24, 60), (32, 55), (42, 52), (52, 55), (67, 53), (67, 68, 1), (-3, 68, 1)])
    sd.fill(m, SNOWR, np.clip(.84 - .05 * (YY - 54) + (noise(8, 3, 2) - .5) * .3, .1, .98), line=1., ink=INKC)
    ic.put(sd)
    f = Layer()
    for p, w, s, tn in (([(-4, 9), (8, 15), (20, 16), (30, 12)], 6, 4, .70), ([(-4, 40), (10, 46), (24, 45.6), (34, 48), (50, 51), (68, 49)], 7.4, 5, .70), ([(24, 3), (42, 5), (54, 10), (68, 11)], 5, 6, .7), ([(-4, 57), (14, 62), (34, 62), (60, 67)], 5, 7, .62), ([(-4, 25), (8, 30), (18, 31), (27, 29)], 4.4, 8, .66)):
        wind(f, p, w, W_, seed=s, line=0, tone=tn, dry=.9, lead=-1)
    ic.put(f)
    k = Layer()
    for x, y, r, a in ((8, 22, 4.4, 14), (23, 53, 3.8, 14), (23, 8.6, 3.0, 10), (57, 38, 3, 14), (5, 4, 2.6, 14), (56.6, 23, 2.6, 14)):
        shard(k, move([(-1.5, -.24), (.2, -.56), (1.5, .16), (.1, .5)], (x, y), a, r), (x, y), line=.8)
    snowflake(k, (13, 11), 5.6, 12, 1.5, line=.8)
    snowflake(k, (17, 36.6), 7, -8, 1.7, line=.9)
    snowflake(k, (9, 52), 5, 20, 1.05, line=.7, arms=0)
    snowflake(k, (58, 6), 4, 5, 1.05, line=.7, arms=0)
    ic.put(k)
    rng = np.random.default_rng(5)
    for _ in range(30):
        x, y = rng.uniform(0, 64), rng.uniform(0, 64)
        ic.fill(line([(x, y), (x + rng.uniform(1, 3.6), y + .5)], rng.choice([.9, 1.1, 1.5])), '#ffffff', .5, thr=.42)
    ic.dark(1 - disc((32, 32), 27), .62, '#0a1a40', r=7)
    return ic


def _wolf(l, at, s, rmp=FROST, bias=0., line=1., eye='#ffffff'):
    """面で割った氷の狼の横顔(左向き、咆哮)。"""
    T = lambda p: [(at[0] + x * s, at[1] + y * s) for x, y in p]
    V = dict(nose=(-25, -3), brw=(-10, -9), ear0=(-4, -13), ear=(3, -27), ear2=(9, -14), ear3=(17, -24), nk0=(17, -9), nk1=(28, -10), nk2=(24, 0), nk3=(31, 6), nk4=(24, 10), nk5=(28, 19), nk6=(17, 18), nk7=(16, 28), nk8=(5, 20),
             snt=(-17, -7.6), lip=(-24, 1), mc=(-3, 5), chk=(6, -1), jaw=(-15, 15), jb=(0, 16), jt=(-13.6, 11), nz=(-20, -2), tmp=(3, -9), ck2=(8, 10))
    g = lambda *k: T([V[i] for i in k])
    # 口の奥
    l.fill(poly(g('lip', 'mc', 'jt', 'jaw')), '#0c1a44 #1c3a7c', .3, line=line, ink=INKC)
    tr = [(('ear2', 'ear3', 'nk0'), .30), (('tmp', 'ear2', 'nk0'), .44), (('nk0', 'nk1', 'nk2'), .62), (('nk2', 'nk3', 'nk4'), .50), (('nk4', 'nk5', 'nk6'), .36), (('nk6', 'nk7', 'nk8'), .24),
          (('chk', 'nk0', 'nk2'), .40), (('chk', 'nk2', 'nk4'), .54), (('chk', 'nk4', 'ck2'), .34), (('ck2', 'nk4', 'nk6'), .22), (('ck2', 'nk6', 'nk8'), .16), (('ck2', 'nk8', 'jb'), .26), (('tmp', 'nk0', 'chk'), .60),
          (('mc', 'chk', 'ck2'), .46), (('mc', 'ck2', 'jb'), .32), (('jt', 'mc', 'jb'), .52), (('jaw', 'jt', 'jb'), .22),
          (('ear0', 'ear', 'tmp'), .86), (('ear', 'ear2', 'tmp'), .42),
          (('brw', 'ear0', 'tmp'), .92), (('brw', 'tmp', 'chk'), .66), (('snt', 'brw', 'nz'), .94), (('nose', 'snt', 'nz'), .80), (('nose', 'nz', 'lip'), .40), (('nz', 'brw', 'chk'), .74), (('nz', 'chk', 'mc'), .56), (('lip', 'nz', 'mc'), .34)]
    facet_poly(l, [(g(*k), np.clip(t + bias, .03, .97)) for k, t in tr], rmp, line=line, ink=INKC, edge=.9, et=.98)
    # 牙
    for x, y, h, w in ((-21, 1.4, 7.6, 3.6), (-16, 2.2, 4.4, 2.8), (-11.6, 3, 4.4, 2.8), (-7.6, 3.8, 3.6, 2.4)):
        l.fill(poly(T([(x - w / 2, y), (x + w / 2, y + .4), (x + .3, y + h)])), P.SNOW, .97, line=.7, ink=INKC)
    for x, y, h, w in ((-13, 12, 7, 3.2), (-8.4, 10.4, 4.2, 2.6), (-4.6, 9, 3.4, 2.2)):
        l.fill(poly(T([(x - w / 2, y + .4), (x + w / 2, y), (x - .5, y - h)])), P.SNOW, .92, line=.7, ink=INKC)
    # 鼻・目
    l.fill(poly(T([(-25.4, -3.4), (-22, -5.2), (-21, -1.6), (-24.6, -.4)])), '#0c1a44', .5, line=0)
    l.fill(poly(T([(-9.6, -5), (-2, -7.4), (-3, -2.8), (-7, -2.4)])), INKC, .5, thr=.45)
    e = poly(T([(-8, -4.6), (-2.8, -6.2), (-3.8, -3.4), (-6.4, -3.2)]))
    l.fill(e, eye, .6, thr=.42)
    return e


@icon('hyoton/hyougarou')
def hyougarou():
    ic = Icon(ink(SC, 74, (28, 28), 'burst', power=1.1))
    ic.glow(oval((34, 26), 20, 16), '#3f9cdc', 16, .6)
    # 奥を駆ける群れ
    bk = Layer()
    B = ramp('#0c1a40 #142a5c #1f4280 #3264a4 #5a94c8 #9cd0ea')
    _wolf(bk, (50, 13), .44, B, -.10, .8, '#aef0ff')
    _wolf(bk, (14, 13), .38, B, -.16, .8, '#aef0ff')
    bk.outline('#050c20')
    ic.put(bk)
    l = Layer()
    e = _wolf(l, (32.5, 36.5), 1.04)
    # 氷柱のたてがみ
    l.rim('#ffffff', .35)
    l.outline('#050c20', 1.3)
    ic.glow(l.hi, '#58b8f0', 8, .5)
    ic.put(l)
    ic.glow(e, '#70f0ff', 7, 1.)
    # 凍る吐息
    ic.sparks([(4, 44, 1), (9, 40, 2), (3, 34, 1), (12, 50, 1), (8, 56, 0), (22, 58, 1), (28, 6, 1), (60, 58, 1), (43, 5, 0), (3, 22, 0)], '#ffffff', '#94dbea')
    k = Layer()
    for x, y, r, a in ((55, 55, 2.6, 30), (61, 26, 2.0, -20), (17, 60, 2.2, 60), (38, 61, 2.0, 0)):
        shard(k, move([(0, -1.4), (1, .1), (-.2, 1.3), (-1, 0)], (x, y), a, r), (x, y), line=.8)
    ic.put(k)
    return ic


@icon('hyoton/hyoubaku')
def hyoubaku():
    # 滝がそのまま凍りつき、敵を封じて連なる
    ic = Icon(ink(SC, 84, (32, 14), 'burst', power=1.0))
    ic.glow(oval((32, 20), 22, 16), '#4cc4d8', 16, .55)
    rng = np.random.default_rng(4)
    bk = Layer()
    for x, y0, y1, w in ((4, 66, 19, 9), (60, 66, 13, 10), (14, 66, 9, 11), (49, 66, 4, 12), (24, 66, 3, 11), (38, 66, -2, 12)):
        crystal(bk, (x, y0), (x + (x - 32) * .10, y1), w, GLACIER, ink=INKC, line=1.1, shoulder=.84)
    bk.tint(bk.hi, '#1c4680', .38, 'mix')
    bk.outline('#050c20')
    ic.put(bk)
    # 封じられた影
    core = [(17.6, 61), (15, 40), (18, 22), (26, 10.6), (34, 8), (42, 13), (47, 27), (48, 44), (46, 61)]
    l = Layer()
    l.fill(poly(core), GLACIER, .50, line=1.2, ink=INKC)
    n = Layer()
    ninja(n, 'raise', (32, 38), 1.02, 6, rmp=ramp('#0a1430 #142450 #1e3870 #305494'), scarf=ramp('#5c1c34 #a03850 #d8707c'), scarf_dir=(1, -.4))
    n.outline(INKC)
    l._over(n.rgb, n.a * .92)
    # 氷の面: 光の筋と割れ面を上から重ねる
    F = [([(15, 40), (18, 22), (26, 10.6), (23, 30), (21, 46)], .42), ([(17.6, 61), (15, 40), (21, 46), (22, 61)], .30), ([(26, 10.6), (34, 8), (42, 13), (36, 16), (29, 17)], .50), ([(42, 13), (47, 27), (48, 44), (43, 38), (40, 22)], .0), ([(46, 61), (48, 44), (43, 38), (41, 61)], .0)]
    for p, k in F:
        if k:
            l.tint(poly(p), '#e4fbff', k, 'mix')
        else:
            l.tint(poly(p), '#1c5a94', .55, 'mix')
        l.fill(zig(p + [p[0]], .9), GLACIER, .95, thr=.46)
    for p, w in (([(26, 20), (23.4, 33)], 1.6), ([(28.4, 19), (26.6, 28)], 1.0), ([(39, 44), (37.6, 54)], 1.2)):
        l.fill(line(p, w), '#ffffff', .5, thr=.42)
    l.outline('#050c20', 1.2)
    ic.put(l, shadow=.3)
    # 手前に連なる柱と砕ける飛沫
    f = Layer()
    for b, t, w in (((6, 66), (3, 34), 9), ((58, 66), (62, 32), 9.4), ((14, 67), (11.6, 43), 9), ((50, 67), (53, 41), 9.4), ((23, 68), (21.6, 52), 8.6), ((41, 68), (42.6, 50), 8.6), ((32, 69), (32, 55), 8.4)):
        crystal(f, b, t, w, GLACIER, ink=INKC, line=1.1, shoulder=.74)
    f.rim('#ffffff', .4)
    f.outline('#050c20', 1.2)
    ic.put(f, shadow=.35)
    d = Layer()
    dust(d, [(5, 63, 4), (17, 64, 3.6), (47, 64, 3.8), (58, 63, 4)], P.SNOW, seed=2, ink=INKC)
    ic.put(d)
    ic.sparks([(10, 12, 1), (55, 10, 1), (30, 12, 2), (4, 30, 1), (61, 27, 1), (20, 36, 1), (44, 34, 1), (32, 58, 1)], '#ffffff', '#94dbea')
    return ic


@icon('hyoton/hakugin_sekai')
def hakugin_sekai():
    # 音もなく凍った世界。白い鳥居と、輪をまとう月
    ic = Icon(ink(SC, 94, (32, 22), 'sky', 0, rmp='#0a1230 #12204c #1e3a72 #34649c #5e9cc8 #a4d4ea', power=1.3))
    c = (32, 17.5)
    ic.glow(disc(c, 12), '#8fd0ff', 18, .8)
    ic.fill(cut(disc(c, 21.4), disc(c, 20)), '#5a9cd0 #c8ecff', .7, thr=.45, alpha=.8)
    ic.fill(cut(disc(c, 27.6), disc(c, 26.8)), '#5a9cd0 #c8ecff', .4, thr=.5, alpha=.55)
    m = disc(c, 13)
    ic.fill(m, '#9cc4ea #c4e0f6 #e6f4fe #ffffff', np.clip(.56 + (noise(6, 5, 2) - .5) * 1.5 - .022 * (XX - 32 + YY - 17), 0, .99))
    l = Layer()
    # 雪嶺
    for p, t, s in (([(-3, 45, 1), (6, 34, 1), (11, 38), (18, 29, 1), (27, 40), (32, 45, 1)], .40, 3), ([(67, 45, 1), (59, 33, 1), (54, 37), (47, 30, 1), (38, 40), (32, 45, 1)], .34, 4)):
        q = blob(p + [(32, 48, 1), (p[0][0], 48, 1)])
        l.fill(q, SNOWR, np.clip(t + .28 * ((noise(5, s, 2) - .5) - .02 * (YY - 36)) , .05, .8), line=.9, ink=INKC)
        l.fill(q * (1 - shift(q, 1.6, 2.4)), SNOWR, .92, thr=.45)
    # 凍った湖面と映り込み
    ice_ = poly([(-2, 46), (66, 46), (66, 67), (-2, 67)])
    f = streak(0, 20, 1.2, 5)
    mir = np.exp(-((XX - 32) / (7 + (YY - 46) * .30)) ** 2)
    l.fill(ice_, NIGHT, np.clip(.34 + .55 * mir * (.6 + .8 * (f - .3)) + (f - .5) * .34, .05, .99), line=.9, ink=INKC)
    ic.put(l)
    w = Layer()
    for p in ([(2, 60), (13, 56), (20, 58), (31, 53), (43, 57)], [(31, 53), (34, 50), (46, 49)], [(20, 58), (24, 65)], [(43, 57), (55, 54), (64, 57)], [(43, 57), (47, 64)]):
        w.fill(zig(p, 1.0), '#d8f6ff #ffffff', .5, thr=.45)
    ic.put(w, alpha=.9)
    # 逆さに映る鳥居
    rf = Layer()
    TR = ramp('#2c4c8c #5c8cc4 #a0ccec #dcf2fe #ffffff')
    for x in (20.6, 43.4):
        rf.fill(line([(x, 49), (x + (x - 32) * .06, 61)], 3), NIGHT, .10, thr=.45)
    ic.put(rf, alpha=.6)
    t = Layer()
    torii(t, (32, 54), 40, 29, TR, line=1.1)
    t.tint(half((36, 30), 0) * 0 + np.clip((XX - 38) / 14, 0, 1), '#3a68a8', .5, 'mix')
    # 笠木に積もる雪と氷柱
    sn = blob([(8.6, 26), (10.6, 22.4), (23, 24.8), (32, 25.2), (41, 24.8), (53.4, 22.4), (55.4, 26), (43, 28), (32, 28.4), (21, 28)])
    t.fill(sn, SNOWR, np.clip(.98 - .07 * (YY - 22.6) - .006 * (XX - 14), .2, .99), line=1., ink=INKC)
    for x, h in ((12.6, 6), (16.6, 4), (24, 4), (39.6, 4), (47.4, 4), (51.4, 6)):
        t.fill(poly([(x - 1.3, 29), (x + 1.3, 29), (x, 29 + h)]), FROST, .86, line=.7, ink=INKC)
    sn2 = blob([(15.4, 36), (24, 34.6), (40, 34.6), (48.6, 36), (40, 37), (24, 37)])
    t.fill(sn2, SNOWR, .92, line=.8, ink=INKC)
    t.outline('#050c20', 1.2)
    ic.put(t, shadow=.2)
    g = Layer()
    for x, y, r in ((8, 52, 7), (57, 52, 7)):
        o = cut(oval((x, y), r * 1.5, r * .7), oval((x, y + 5), r * 1.9, r * .5))
        g.fill(o, SNOWR, np.clip(.86 - .06 * (YY - y + 4), .2, .98), line=.9, ink=INKC)
    # 雪をかぶった氷の木
    for x, s in ((6.4, 1), (58.4, -1)):
        for i, (y, w_) in enumerate(((49, 11), (43, 9), (37.4, 6.6))):
            p = poly([(x - w_ / 2, y), (x, y - 8.6), (x + w_ / 2, y), (x + w_ * .2, y - 1.2), (x, y + .6), (x - w_ * .2, y - 1.2)])
            g.fill(p, SNOWR, np.clip(.72 - .07 * (XX - x) - .05 * (YY - y + 6), .08, .99), line=.9, ink=INKC)
    ic.put(g)
    k = Layer()
    snowflake(k, (10, 15), 5, 10, 1.4, line=.8)
    ic.put(k)
    ic.sparks([(32, 45, 2), (12, 5, 1), (47, 7, 1), (4, 28, 1), (60, 30, 1), (25, 43, 1), (39, 45, 1), (13, 61, 1), (33, 60, 2), (59, 10, 0), (22, 26, 0)], '#ffffff', '#c8ecff')
    return ic


def needle(l, tip, ang, L, w, rmp=FROST):
    """氷の針: 後ろが細く、先の三分の一で最も太い、研いだ一本。"""
    r = math.radians(ang)
    d = np.array([math.cos(r), math.sin(r)])
    t = np.array(tip, float)
    R = Ribbon([tuple(t - d * L), tuple(t - d * L * .5), tuple(t)], lambda u: w * (.16 + .84 * (u / .66) ** 1.2) if u < .66 else w * max((1 - u) / .34, .02), cap=False)
    l.fill(R.mask, rmp, np.where(R.v < -.12, .84 + .12 * R.u, np.where(R.v < .34, .56 + .2 * R.u, .24)), line=1.1, ink=INKC)
    l.fill(line([tuple(t - d * L * .72), tuple(t - d * 1.5)], .95), rmp, .99, thr=.42)


# ---------------------------------------------------------------- 追加の術

def fuse_rikka(c, R, sq, rot=0):
    """下から見上げた大きな六花。返すのは（棒の形, 膜の形）"""
    def at(a, r):
        a = math.radians(rot + a)
        return (c[0] + math.cos(a) * r * R, c[1] + math.sin(a) * r * R * sq)
    bou, maku = [], []
    for k in range(6):
        a = k * 60
        bou.append(zig([at(a, .06), at(a, .55), at(a, 1)], [2.7, 2.3, 1.5]))
        maku.append(poly([at(a, 0), at(a - 21, .52), at(a, .70), at(a + 21, .52)]))
        for r, L in ((.34, .30), (.56, .36), (.78, .20)):
            for s in (-1, 1):
                x, y = r + L * .5, s * L * .866
                q = (math.degrees(math.atan2(y, x)), math.hypot(x, y))
                bou.append(zig([at(a, r), at(a + q[0], q[1])], [1.7, .9]))
    return union(*bou), union(*maku)


@icon('hyoton/rikka')
def rikka():
    # 群青の空を覆って下りてくる一枚の六花。見上げる小さな影が、指を一本立てている
    ic = Icon(ink(SC, 61, (24, 16), 'sky', 0, rmp='#071048 #0e2070 #1a3f9c #2f68c4 #6aa6e4 #cfe8fa', power=1.25))
    ic.glow(disc((21, 14), 5), '#fff3d0', 20, .9)
    bou, maku = fuse_rikka((33, 25), 33, .60, 12)
    l = Layer()
    l.fill(maku, '#2a62b8 #5a9ae0 #9ed0f6 #e0f4ff', np.clip(.62 - .016 * (XX - 20) - .012 * (YY - 14) + (noise(7, 3, 2) - .5) * .5, .1, .95), thr=.45, alpha=.62)
    l.fill(bou, FROST, np.clip(1.04 - .010 * (XX - 18) - .006 * (YY - 8), .5, .99), line=.9, ink=INKC, thr=.4)
    # 縁に割れた虹
    for (x, y), h in (((54, 33), '#ff9ac0'), ((50, 38), '#ffe08a'), ((44, 42), '#8af0c0')):
        ic.glow(disc((x, y), 2.4), h, 5, .55)
    ic.glow(l.hi, '#7cc4ff', 9, .55)
    ic.put(l, shadow=.35)
    g = Layer()
    yama = blob([(-3, 67, 1), (-3, 55, 1), (10, 53), (24, 56), (40, 55), (54, 52), (67, 55, 1), (67, 67, 1)])
    g.fill(yama, SNOWR, np.clip(.62 + .010 * (32 - XX) - .03 * (YY - 54), .2, .9), line=.9, ink=INKC)
    for x, h in ((7, 17), (57, 19), (48, 11)):
        for j in range(3):
            y = 56 - h * j * .27
            w = (3 - j) * h * .11
            m = poly([(x - w, y), (x + w, y), (x, y - h * .46)])
            g.fill(m, NIGHT, .20 + .10 * j, line=.8, ink=INKC)
            g.fill(m * (1 - shift(m, 1.2, 1.4)), SNOWR, .86, thr=.45)
    hito = union(disc((28, 48.6), 2.3), blob([(25.2, 51.4), (30.8, 51.4), (31.6, 60), (24.4, 60)]), zig([(30.2, 52.4), (32.8, 48.6), (32.6, 44.2)], [2.1, 1.7, 1.2]))
    g.fill(hito, '#0a1230 #1a2860 #3a5aa0', .34, line=.8, ink='#050a20')
    g.fill(hito * (1 - shift(hito, 1.0, 1.0)), '#8cc4f0 #ffffff', .8, thr=.45)
    ic.put(g)
    ic.sparks([(32.6, 42.0, 2), (12, 38, 1), (45, 48, 1), (20, 44, 1)], '#ffffff', '#bfe4ff')
    return ic


@icon('hyoton/setsugetsuka')
def setsugetsuka():
    # 三つの太刀で切り分けた一枚の絵。雪の白、月の藍、花の紅
    ic = Icon(ink(SC, 88, (32, 32), 'wash', power=1.0))
    k = np.array([math.cos(math.radians(62)), -math.sin(math.radians(62))])          # 斬り線の向き
    nx, ny = -k[1], k[0]
    u = (XX - 32) * nx + (YY - 32) * ny
    A, B = -9.2, 10.2
    b = Layer()
    f = noise(9, 5, 3)
    b.fill(1.0 * (u < A), ramp('#6f8db4 #a7c1dc #d6e5f2 #f2f8fd #ffffff'), np.clip(.66 + .30 * (f - .5) - .008 * (YY - 20), .2, .95))
    b.fill(1.0 * ((u >= A) & (u < B)), ramp('#060a2c #0c1650 #1c3488 #3a62bc'), np.clip(.40 + .012 * (YY - 24) + .24 * (f - .5), .04, .9))
    b.fill(1.0 * (u >= B), ramp('#8c1f50 #c8487c #ea86a8 #f8bccb #ffe6ea'), np.clip(.64 - .010 * (YY - 32) + .30 * (f - .5), .15, .95))
    ic.put(b)
    # 雪: 大きな一片と、降る粒
    s = Layer()
    snowflake(s, (12.6, 24), 12.6, 12, 1.9, rmp=ramp('#1d4fa0 #3f7fd0 #86b8ec #d8ecff'), tone=.50, ink='#0c2a62')
    ic.put(s)
    p = Layer()
    for x, y, r in ((5, 41, 1.7), (15.5, 45, 1.2), (8, 53, 2.0), (3, 33, 1.1), (21, 6, 1.6)):
        p.fill(disc((x, y), r), FROST, .99, line=.7, ink='#3f7fd0')
    ic.put(p)
    # 月: 斬られて三日月
    m = Layer()
    ic.glow(disc((32, 26), 9), '#ffe9b0', 6, .45)
    m.fill(cut(disc((32.4, 27), 11.4), disc((36.4, 22.6), 10.0)), ramp('#a87820 #e8c060 #fff0b8 #fffdf0'), np.clip(.95 - .02 * (YY - 24), .5, .99), line=.9, ink='#060a2c')
    ic.put(m)
    # 芒
    g = Layer()
    for x, dx, L in ((24, -3.5, 17), (29.5, -2, 21), (27, 3, 14)):
        r = Ribbon([(x, 66), (x + dx * .3, 66 - L * .6), (x + dx * 1.6, 66 - L)], [1.0, .9, .5])
        g.fill(r.mask, '#02051a #0a1240', .4, thr=.35)
        g.fill(Ribbon([(x + dx * .7, 66 - L * .7), (x + dx * 1.6, 66 - L), (x + dx * 1.6 - 3.4, 66 - L + 1.6)], [2.6, 2.2, .3]).mask, ramp('#0a1240 #4a68b8 #b0c8f0'), .62, line=.6, ink='#02051a')
    ic.put(g)
    # 花: 一枝と五弁
    e = Layer()
    e.fill(zig([(66, 25), (57, 31), (52, 40), (43, 47)], [3.0, 2.4, 2.0, 1.0]), ramp('#1c0c20 #4a2c44 #8a6480'), .40, line=.8, ink='#1c0c20')
    e.fill(zig([(57, 31), (50.5, 27), (47.4, 21)], [1.8, 1.4, .7]), ramp('#1c0c20 #4a2c44 #8a6480'), .40, line=.8, ink='#1c0c20')
    ic.put(e)
    H = ramp('#b83468 #e87aa0 #ffc0d2 #fff0f3 #ffffff')
    for c, R, rot in (((52.6, 41.6), 13.6, 10), ((47.0, 19.4), 7.2, 50), ((58.6, 59), 8.6, -20)):
        l = Layer()
        for i in range(5):
            petal(l, c, rot + i * 72, R, R * .98, rmp=H, line=.55, ink='#a03060')
        l.fill(disc(c, R * .19), ramp('#a05810 #ffc850 #fff6c0'), .72, line=.6, ink='#7a1844')
        ic.put(l)
    # 斬り線: 二本。髪一筋の白
    w = Layer()
    for q, wd in ((A, 1.7), (B, 1.7)):
        c = (32 + nx * q, 32 + ny * q)
        w.fill(Ribbon([(c[0] - k[0] * 42, c[1] - k[1] * 42), c, (c[0] + k[0] * 42, c[1] + k[1] * 42)], [wd * .5, wd, wd * .5]).mask, '#8cc4f0 #ffffff #ffffff', .95, thr=.32)
    ic.glow(w.hi, '#bfe4ff', 2.5, .45)
    ic.put(w)
    ic.sparks([(32 + nx * A + k[0] * 9, 32 + ny * A + k[1] * 9, 2), (32 + nx * B - k[0] * 13, 32 + ny * B - k[1] * 13, 2)], '#ffffff', '#dff1ff')
    return ic
