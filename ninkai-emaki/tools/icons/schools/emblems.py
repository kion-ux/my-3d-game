"""16系統の紋。HUD の左上に小さく並ぶので、筆の円環+太い単純な形だけで見せる。術の絵とは円環で見分ける。"""
from nkicon import *

D = P.SCHOOL


def base(sc, seed=1, a0=-60, power=1.1):
    """墨の地に、かすれた筆の円環。"""
    ic = Icon(ink(sc, seed, (32, 32), 'calm', power=power))
    _, main, bright = P.school(sc)
    dk = P.BG[sc][4]
    rm = np.stack([dk * .7, mix(dk, main, .35), mix(dk, main, .7), main, mix(main, bright, .5)])
    p = arc((32, 32), 26.2, a0, a0 + 338, 90)
    m, r = brush(p, [3.4, 5.4, 4.6, 3.6, 2.4], seed, .62, 6, raw=True)
    ic.dark(grow(m, 1.2), .55)
    ic.fill(m, rm, np.clip(.78 - .45 * r.u - .16 * r.v + (noise(4, seed, 2) - .5) * .3, 0, .99), thr=.45)
    return ic


def seal_in(ic, l, sc, glow=None, gr=8, gs=.6, rim=None, rs=.55):
    _, main, bright = P.school(sc)
    rim = bright if rim is None else rim
    if gs:
        ic.glow(l.hi, main if glow is None else glow, gr, gs)
    l.rim(rim, rs)
    l.outline(P.EDGE[sc] * .8, 1.4)
    ic.put(l)
    return ic


@icon('school/katon')
def katon():
    ic = base('katon', 3)
    l = Layer()
    m = blob([(33, 6, 1), (36, 14), (43, 21), (47.6, 30), (47, 40), (41, 48), (32, 50.6), (23, 48), (17, 40), (17, 31), (21, 23, 1), (24, 28), (27.4, 24), (28, 15)])
    d = np.clip(dist_in(m) / 11, 0, 1)
    l.fill(m, P.FIRE, np.clip(.24 + .34 * d + .20 * grad((32, 10), (32, 46)), 0, .8), line=1.0, ink='#4a0c18')
    c = blob([(33, 22, 1), (35, 28), (40, 34), (40, 41), (36, 46), (31, 47), (26, 44), (24, 38), (26, 32, 1), (29, 35), (31.4, 29)])
    l.fill(c, P.FIRE, .74)
    l.fill(blob([(32.4, 33, 1), (36, 38.6), (35.4, 43), (32, 45), (28.6, 42.6), (29, 38.6, 1), (31, 39)]), P.FIRE, .99)
    return seal_in(ic, l, 'katon')


@icon('school/futon')
def futon():
    ic = base('futon', 5)
    l = Layer()
    for k in range(3):
        a = k * 120 - 90
        # 三枚の風切り: 芯から巻いて外へ抜ける鎌
        p = [(32 + math.cos(math.radians(a + t * 170)) * (3 + 17 * t ** .8), 32 + math.sin(math.radians(a + t * 170)) * (3 + 17 * t ** .8)) for t in np.linspace(0, 1, 26)]
        r = Ribbon(p, lambda u: max(10.6 * math.sin(max(min(u * .86 + .12, .985), .02) * math.pi) ** .9, .4))
        l.fill(r.mask, P.WIND, np.clip(.62 - .32 * r.v, 0, .99), line=1.0)
        l.fill(r.mask * (np.abs(r.v + .35) < .16) * (r.u > .2) * (r.u < .85), P.WIND, .99, thr=.42)
    l.fill(disc((32, 32), 3.4), P.WIND, .95, line=.9)
    return seal_in(ic, l, 'futon')


@icon('school/raiton')
def raiton():
    ic = base('raiton', 7)
    l = Layer()
    m = poly([(38, 7), (18, 34), (29.6, 35), (24, 57), (47, 27), (34.6, 26)])
    l.fill(grow(m, 1.2), P.BOLT, .28)
    l.fill(m, P.BOLT, np.clip(.62 + .2 * ((XX - 32) * .5 - (YY - 32) * .1 < 0), 0, .9))
    l.fill(poly([(35, 14), (22.4, 32.2), (32.6, 33), (28.6, 48.6), (43, 28.8), (32, 28)]), P.BOLT, .99)
    ic = seal_in(ic, l, 'raiton', '#5a5cff', 11, .9)
    for sg in (-1, 1):
        bolt(ic, [(jag((32 + sg * 12, 32 - sg * 5), (32 + sg * 19, 32 + sg * 9), 4, 3, 3 + sg), [2.0, .5])], gr=0, halo=.9, mid=.3)
    return ic


@icon('school/doton')
def doton():
    ic = base('doton', 9)
    l = Layer()
    for m, sd, b in ((poly([(41, 21), (51, 47), (30, 47)]), 3, -.14), (poly([(20, 26), (31, 47), (11, 47)]), 4, -.06)):
        t, c = facets(m, sd, 4, .3, .5)
        l.fill(m, P.EARTH, np.clip(t + b, .04, .99), line=1.0)
        l.fill(c, P.EARTH, .05, thr=.45)
    m = poly([(31, 11), (36, 18), (38, 27), (46, 50), (18, 50), (24, 30), (27, 19)])
    l.fill(m, P.EARTH, .55, line=1.1)
    l.fill(poly([(31, 11), (27, 19), (24, 30), (18, 50), (28, 50), (31, 36), (29, 25)]), P.EARTH, .82)
    l.fill(poly([(31, 11), (36, 18), (38, 27), (46, 50), (37, 50), (35, 34), (32, 24)]), P.EARTH, .32)
    l.fill(poly([(31, 11), (27, 19), (25.6, 24.6), (29.4, 22.6), (31.6, 26), (34, 21.6), (37, 24), (36, 18)]), P.EARTH, .96)
    l.fill(zig([(31, 28), (33, 34), (30, 39), (33, 50)], [1.2, 1.6, 1.0]), P.EARTH, .04, thr=.45)
    return seal_in(ic, l, 'doton', gs=.4)


@icon('school/suiton')
def suiton():
    ic = base('suiton', 11)
    l = Layer()
    m = blob([(11, 48, 1), (12, 36), (17, 24), (27, 14.4), (39, 13), (48, 20), (50, 29), (45, 36), (38, 35), (35.6, 30, 1), (40, 30.4), (42.6, 26.4), (39.6, 22), (33, 23), (28.4, 30), (29.6, 39), (37, 44), (51, 44, 1), (46, 51), (32, 54.6), (18, 52)])
    d = np.hypot(XX - 40, YY - 34)
    l.fill(m, P.WATER, np.clip(.46 + .16 * np.sin(d * .92 + 1.2) + .12 * (1 - grad((16, 16), (40, 54))), .06, .84), line=1.1, ink='#06122e')
    c = Ribbon([(12.6, 39), (17.4, 25), (27, 15.4), (39, 14), (47, 21), (48.6, 29), (44.6, 34)], [1.4, 4.2, 5.6, 5.8, 5.0, 4, 2])
    l.fill(c.mask, P.FOAM, np.clip(.84 - .3 * c.v * -1, 0, .99), line=.7, ink='#0f3468')
    for u, s in ((.30, 7), (.48, 8), (.66, 8), (.82, 7)):
        q, t, _ = c.at(u)
        l.fill(claw(q, math.degrees(math.atan2(t[1], t[0])) - 38, s, 1, .55), P.FOAM, .92, line=.7, ink='#0f3468')
    drops(l, [(50, 11, 1.6, -40), (40, 7.6, 1.2, -70), (55, 38, 1.2, 60)], P.FOAM, ink='#0f3468')
    return seal_in(ic, l, 'suiton')


@icon('school/kuchiyose')
def kuchiyose():
    # 契約の血判: 獣の足跡と爪
    ic = base('kuchiyose', 13)
    l = Layer()
    G = P.GOLDEN
    pads = [((18.4, 28), 5.0, 6.6, -26), ((27, 19.4), 5.2, 7.2, -8), ((37, 19.4), 5.2, 7.2, 8), ((45.6, 28), 5.0, 6.6, 26)]
    for c, rx, ry, a in pads:
        r = math.radians(a - 90)
        e = (c[0] + math.cos(r) * (ry + 6), c[1] + math.sin(r) * (ry + 6))
        b = (c[0] + math.cos(r) * (ry - 1), c[1] + math.sin(r) * (ry - 1))
        l.fill(Ribbon([b, ((b[0] + e[0]) / 2 + 1, (b[1] + e[1]) / 2), e], [4.4, 3.2, .3]).mask, P.BONE, .9, line=.9)
        m = oval(c, rx, ry, a)
        l.fill(m, G, np.clip(inflate(m, 4, .5) * .8 + .04, 0, .99), line=1.0)
    m = blob([(32, 30), (40, 34), (46.6, 42), (43, 50), (36, 49), (32, 47.4), (28, 49), (21, 50), (17.4, 42), (24, 34)])
    l.fill(m, G, np.clip(inflate(m, 6, .7) * .84 + .02, 0, .99), line=1.1)
    return seal_in(ic, l, 'kuchiyose', gs=.45)


@icon('school/mokuton')
def mokuton():
    ic = base('mokuton', 15)
    l = Layer()
    for p, w in (([(32, 38), (31, 46), (24, 50), (17, 50)], [7, 5, 3, .6]), ([(32, 38), (33, 46), (40, 50), (47, 50)], [7, 5, 3, .6]), ([(32, 40), (32, 48), (31, 55)], [6, 4, .6]), ([(32, 42), (32, 28), (31, 20)], [8, 6, 3]),
                 ([(32, 33), (24, 27), (18, 24)], [5, 3.4, 1.6]), ([(32, 31), (40, 25), (46, 22)], [5, 3.4, 1.6])):
        r = Ribbon(p, w)
        l.fill(r.mask, P.WOOD, np.clip(.62 - .3 * r.v * (1 if p[-1][0] > 32 else -1) * -1, .1, .95), line=1.0)
    for x, y, r in ((18, 24, 8.6), (46, 23, 8.6), (24, 15.6, 8.6), (40, 15, 8.8), (32, 21, 9)):
        m = warp(disc((x, y), r), 1.4, 5, int(x))
        t = inflate(m, r * .8, .5) * .8 + .04
        l.fill(m, P.LEAF, np.clip(t, 0, .99), line=1.0)
        for a in (200, 260, 320, 30, 100):
            q = (x + math.cos(math.radians(a)) * r * .5, y + math.sin(math.radians(a)) * r * .5)
            l.fill(Ribbon(arc(q, 2, a - 60, a + 60, 8), .9).mask * m, P.LEAF, .30 if a in (30, 100) else .92, thr=.45)
    return seal_in(ic, l, 'mokuton', gs=.45)


@icon('school/taijutsu')
def taijutsu():
    ic = base('taijutsu', 17)
    l = Layer()
    hand(l, 'punch', (33, 46.5), 0, 1.5, arm='bandage', glove=ramp('#35141c #5e2428 #8c3c34 #bc5c44 #e88a60 #ffc496'))
    ic = seal_in(ic, l, 'taijutsu', '#ff8a50', 9, .6)
    for a in (-150, -118, -62, -30):
        r = math.radians(a)
        q = Ribbon([(32 + math.cos(r) * 20, 31 + math.sin(r) * 20), (32 + math.cos(r) * 27, 31 + math.sin(r) * 27)], [3, .5])
        ic.fill(q.mask, '#ffc496 #fff0dc', .9, thr=.42)
    return ic


@icon('school/kenjutsu')
def kenjutsu():
    # 斜めに抜いた一振り。円環を刃先が突き抜ける
    ic = base('kenjutsu', 41, a0=-20)
    l = Layer()
    B = ramp('#24344a #4a6482 #86a2be #c6d8e8 #ffffff')
    q = Ribbon([(23, 42), (34, 33.4), (45, 23.4), (55.6, 9)], [5.4, 5.2, 4.6, .8])
    l.fill(q.mask, B, np.clip(.36 + .60 * (q.v < 0) + .08 * (noise(5, 3, 2) - .5), 0, .99), line=1.0)
    l.fill(Ribbon([(24.4, 43), (35.4, 34.8), (46.6, 24.4), (55.4, 9.6)], [.9, 1.0, .9, .4]).mask, '#ffffff #ffffff', .9, inside=True)
    l.fill(Ribbon([(9, 55.4), (21, 43.8)], [6.2, 5.6]).mask, '#160e1a #2c1c30 #4a3048 #6c4a62', .5, line=1.0)
    for i in range(3):
        x, y = 11.6 + 3.7 * i, 52.8 - 3.6 * i
        l.fill(blob([(x - 1.7, y, 1), (x, y - 1.7, 1), (x + 1.7, y, 1), (x, y + 1.7, 1)]), '#c8b488 #f4e8c0', .8)
    l.fill(Ribbon([(17.6, 38.4), (22.2, 42.8), (26.6, 47.4)], [2.6, 4.6, 2.6]).mask, '#5a3a14 #a87826 #ecc458 #fff0b0', .66, line=1.0)
    return seal_in(ic, l, 'kenjutsu', '#8fb4d8', 9, .7, '#ffffff', .4)


@icon('school/eiton')
def eiton():
    # 欠けた月を背に、影から覗く目
    ic = base('eiton', 19, power=1.5)
    l = Layer()
    M = ramp('#6340a0 #9068cc #c8a4f4 #ecdcff #ffffff')
    m = cut(disc((32, 30), 19.4), disc((37.6, 33.6), 17.6))
    l.fill(m, M, np.clip(.5 + .4 * inflate(m, 4, .5), 0, .99), line=1.0)
    s = blob([(10, 50, 1), (18, 45), (26, 42), (28.4, 37), (27.4, 28), (31, 21), (38, 18.4), (45, 21), (48.4, 28), (47.4, 37), (49, 42), (55, 45, 1), (51, 52), (46, 50, 1), (43, 57), (37, 51.6, 1), (32, 57.4), (27, 51.4, 1), (21, 55.4), (18, 50, 1)])
    l.fill(s, P.SHADOW, np.clip(inflate(s, 9, .8) * .56 - .04 + .1 * (noise(7, 3, 2) - .5), 0, .5), line=1.0, ink='#05030a')
    l.fill(Ribbon([(28.6, 37), (38, 40.6), (47.4, 37)], [1, 2, 1]).mask, P.SHADOW, .02, inside=True)
    for sg in (-1, 1):
        e = blob([(38 + sg * 1.8, 32, 1), (38 + sg * 5, 28.8), (38 + sg * 8.6, 27, 1), (38 + sg * 6.8, 31.4), (38 + sg * 4, 33)])
        l.fill(e, '#c8a4f4 #ffffff', .9, line=.7, ink='#2a1048')
    return seal_in(ic, l, 'eiton', '#8a5cc8', 9, .7, '#c8a4f4', .4)


@icon('school/hyoton')
def hyoton():
    ic = base('hyoton', 21)
    l = Layer()
    c = np.array([32., 32.])
    for k in range(6):
        a = math.radians(k * 60 - 90)
        d = np.array([math.cos(a), math.sin(a)])
        for s in (.62, -.62):
            v = np.array([d[0] * math.cos(s * 1.4) - d[1] * math.sin(s * 1.4), d[0] * math.sin(s * 1.4) + d[1] * math.cos(s * 1.4)])
            crystal(l, tuple(c + d * 10), tuple(c + d * 10 + v * 9), 3.6, line=.9)
    for k in (3, 2, 4, 1, 5, 0):
        a = math.radians(k * 60 - 90)
        d = np.array([math.cos(a), math.sin(a)])
        crystal(l, tuple(c + d * 2), tuple(c + d * 23), 6.2, line=1.0, shoulder=.70)
    h = [tuple(c + np.array([math.cos(math.radians(k * 60 - 60)), math.sin(math.radians(k * 60 - 60))]) * 6.4) for k in range(6)]
    l.fill(poly(h), P.ICE, .8, line=.9, ink='#0e2450')
    for k in range(6):
        l.fill(poly([tuple(c), h[k], h[(k + 1) % 6]]), P.ICE, [.35, .25, .4, .75, .98, .85][k])
    return seal_in(ic, l, 'hyoton', '#7fd8f5', 8, .55)


@icon('school/saton')
def saton():
    # 風に稜線を削られる大砂丘と、低い日
    ic = base('saton', 23)
    l = Layer()
    SUN = ramp('#a8582c #e08c3c #ffc864 #fff0bc')
    m = disc((41, 20.5), 8.4)
    l.fill(m, SUN, np.clip(.36 + .5 * inflate(m, 7, .5), 0, .99), line=1.0)
    k = disc((32, 32), 23)
    # 稜線は一本のS字。左=日の当たる面、右=影
    ridge = [(24, 21), (28, 28), (26, 35), (31, 42), (28, 49), (33, 58)]
    c = [tuple(q) for q in curve(ridge)]
    lit = poly([(6, 48), (12, 38), (18, 28)] + c + [(6, 60)]) * k
    sha = poly(c + [(60, 60), (60, 46), (48, 41), (38, 32), (30, 24)]) * k
    whole = union(lit, sha)
    l.fill(whole, P.SAND, .3, line=1.2)
    rp = np.sin((YY * 1.0 + XX * .36 + 1.6 * np.sin(XX * .3 + YY * .1)) * 1.25)
    l.fill(lit, P.SAND, np.clip(.78 + .16 * (rp > .55) - .14 * (rp < -.6), 0, .99))
    l.fill(sha, P.SAND, np.clip(.36 + .12 * (np.sin((YY - XX * .5) * .9) > .5) - .10 * grad((34, 34), (56, 56)), .04, .99))
    l.fill(Ribbon(ridge, [1.0, 1.8, 1.8, 1.6]).mask * whole, P.SAND, .98, thr=.45)
    ic = seal_in(ic, l, 'saton', gs=.35)
    for p, w, s in (([(56, 27), (44, 31), (34, 22), (24, 20.4)], 3.4, 2), ([(26, 14), (18, 13), (11, 19)], 2.8, 4)):
        swoosh(ic, p[::-1], [w, w, w * .8, .5], P.SAND, s, .4, .84)
    return ic


@icon('school/fuuin')
def fuuin():
    ic = base('fuuin', 25)
    l = Layer()
    chain(l, [(11, 20), (22, 26), (42, 38), (53, 45)], 4.4, P.GOLD)
    chain(l, [(53, 20), (42, 26), (22, 38), (11, 45)], 4.4, P.GOLD)
    talisman(l, (32, 32), 0, 19, 38, line=1.2)
    return seal_in(ic, l, 'fuuin', '#ff6a50', 9, .55)


@icon('school/yoton')
def yoton():
    ic = base('yoton', 27)
    l = Layer()
    flame(l, [([(32, 28), (31, 18), (34, 12), (32, 4)], 15), ([(28, 27), (22, 20), (21, 12)], 8), ([(36, 27), (42, 20), (43, 11)], 8)], P.LAVA, seed=3, amp=1.0, line=1.0, gain=1.1)
    m = blob([(25, 25, 1), (32, 27.6), (39, 25, 1), (43, 36), (51, 50, 1), (32, 53), (13, 50, 1), (21, 36)])
    RK = ramp('#160a12 #2c1218 #4a201e #6e3426 #9c5030')
    t, c = facets(m, 5, 8, .4, .5)
    l.fill(m, RK, np.clip(t + .05, .04, .99), line=1.1)
    for p, w in (([(32, 26), (31, 33), (34, 40), (32, 52)], [8, 5, 5.6, 4]), ([(29, 27), (25, 35), (24.6, 41), (20, 50)], [4, 3, 3, 2]), ([(36, 27), (39.4, 34), (39, 40), (45, 50)], [4, 3, 3, 2])):
        r = Ribbon(p, w)
        l.fill(r.mask * m, P.LAVA, np.clip(.86 - .5 * np.abs(r.v) - .12 * r.u, 0, .99), line=.7, ink='#3a0a08')
    l.fill(oval((32, 26.4), 6.6, 1.9), P.LAVA, .97)
    for x, y, r in ((17, 15, 1.7), (47, 17, 1.9), (24, 7, 1.2)):
        l.fill(disc((x, y), r), P.LAVA, .7, line=.9, ink='#3a0a08')
    return seal_in(ic, l, 'yoton')


@icon('school/ninpo')
def ninpo():
    ic = base('ninpo', 29, power=1.3)
    l = Layer()
    shuriken(l, (32, 32), 22.6, -72, 4, line=1.2, sweep=.30, thin=.34, bias=.14)
    return seal_in(ic, l, 'ninpo', '#c8d4e8', 8, .4)


@icon('school/doujutsu')
def doujutsu():
    ic = base('doujutsu', 31)
    l = Layer()
    big_eye(l, (32, 32.6), 15, P.SPIRIT, -4, .70, 'round', line=1.2)
    # 虹彩の三つの花弁形(本作の瞳術の紋)
    for k in range(3):
        a = math.radians(k * 120 - 90)
        c = (32 + math.cos(a) * 6.4, 32.6 + math.sin(a) * 6.4)
        l.fill(oval(c, 2.6, 1.4, math.degrees(a)), P.SPIRIT, .98, thr=.42)
    l.fill(disc((32, 32.6), 3), P.INK, .1)
    l.fill(disc((28.4, 28.8), 1.9), '#ffffff', .9)
    # 気の筋: 上下へ三本ずつ、筆で払う
    for sg in (-1, 1):
        for x, L in ((-9, 6), (0, 8.4), (9, 6)):
            b = (32 + x * 1.05, 32.6 + sg * (15.6 - abs(x) * .28))
            l.fill(Ribbon([b, (b[0] + x * .16, b[1] + sg * L)], [2.8, .4]).mask, P.SPIRIT, .72, line=.8)
    return seal_in(ic, l, 'doujutsu', '#d04a9a', 9, .6)
