"""砂遁の10枚。墨の地に、熊手の筋を刻んだ生成りの砂と、黒鉄。差し色は、炉の赤と、朱の針だけ。"""
from nkicon import *
from nkicon.more_1 import *

SC = 'saton'
INKC = '#120b0a'
SUNA = ramp('#3a2a26 #6a4e38 #9c7a50 #c8a568 #e6cd94 #fbeec8')
TETSU = ramp('#06070c #14161f #2a2f3b #525c6c #97a5b4 #e8f0f6')
SUYAKI = ramp('#2a130d #5c2e1c #924e2e #c07a48 #e2ac74 #f8dcae')
AKA = ramp('#5c1408 #b4340c #ee6a18 #ffac3c #ffe49a #fffbe6')


def groove(m, d, pitch=3.0, dark=.16, w=.9):
    """面 d（px の距離の場）に沿う熊手の溝。明るさの差し引き"""
    q = (d / pitch) % 1
    return np.where(m > .5, np.where(q < w / pitch, -dark, np.where(q < 2 * w / pitch, dark * .8, 0)), 0)


def grit(l, items, rmp=SUNA):
    for x, y, r in items:
        l.fill(disc((x, y), r), rmp, .66, line=.6, ink=INKC)


@icon('saton/sarekidan')
def sarekidan():
    ic = Icon(ink(SC, 11, (44, 18), 'slash', -38, power=1.1))
    g = Layer()
    for k, (o, t) in enumerate(((-13, .42), (-4.5, .55), (4.5, .55), (13, .42))):
        p = curve([(6 + o * 1.1, 66), (16 + o * .8, 48), (26 + o * .5, 36), (33 + o * .25, 28)])
        g.fill(line_(p, [5.2, 3.6, 2.2, .6]), SUNA, t, line=.9, ink=INKC)
        g.fill(line_(move(p, (1.2, .2)), [1.8, 1.2, .7, .2]), SUNA, .10)
    ic.put(g)
    swoosh(ic, [(18, 50), (31, 32), (45, 18)], [.6, 5, 8], SUNA, 3, .6, .5)
    l = Layer()
    for c, rx, ry, rot, rp, b in (((46, 19), 12.2, 7.6, -32, TETSU, .0), ((20, 27), 7.4, 4.8, -24, P.BONE, .1), ((55, 45), 6.6, 4.2, -40, P.BONE, .1), ((36, 50), 5.4, 3.6, -20, TETSU, .0)):
        m = oval(c, rx, ry, rot)
        l.fill(m, rp, np.clip(inflate(m, rx * .7, .5) * .9 + .04 + b, 0, 1), line=1.1, ink=INKC)
        l.fill(oval((c[0] - rx * .28, c[1] - ry * .42), rx * .34, ry * .16, rot), rp, .98)
    l.outline(INKC, 1.1)
    ic.put(l, shadow=.35)
    k = Layer()
    grit(k, ((30, 38, 1.5), (26, 43, 1.1), (39, 33, 1.2), (12, 38, 1.2), (49, 34, 1.0)))
    ic.put(k)
    return ic


@icon('saton/sunakashiwade')
def sunakashiwade():
    ic = Icon(ink(SC, 12, (32, 26), 'burst', power=1.2))
    ic.glow(disc((32, 27), 14), '#e8c070', 12, .7)
    for a in (-150, -118, -90, -62, -30):
        x, y = math.cos(math.radians(a)), math.sin(math.radians(a))
        swoosh(ic, [(32 + x * 15, 27 + y * 15), (32 + x * 24, 27 + y * 24), (32 + x * 34, 27 + y * 34)], [.6, 3.0, .4], SUNA, int(a) % 7, .85, .3)
    l = Layer()
    for s in (-1, 1):
        # 手首から先。掌どうしが打ち合わさる一瞬、わずかに開く
        X = lambda x, y: (32 + s * x, y)
        arm = poly([X(5, 66), X(3.6, 48), X(12, 46), X(17, 66)])
        l.fill(arm, SUNA, np.clip(.34 + groove(arm, YY + 2 * np.sin(XX * .4), 4), 0, 1), line=1.1, ink=INKC)
        palm = blob([X(2.8, 50), X(1.8, 32), X(3.2, 26), X(12, 28), X(14.4, 40), X(12.4, 50)])
        l.fill(palm, SUNA, np.clip(inflate(palm, 8, .5) * .7 + .22 + groove(palm, YY + 1.6 * np.sin(XX * .5), 4), 0, 1), line=1.1, ink=INKC)
        for i, (x0, x1, y1) in enumerate(((10.4, 14.6, 14), (7.6, 9.8, 8.6), (4.6, 4.8, 9.6))):
            l.fill(line_(curve([X(x0, 32), X((x0 + x1) / 2 + .6, 22), X(x1, y1)]), [5.2, 4.6, 3.0]), SUNA, .62 - .08 * i, line=1.0, ink=INKC)
        l.fill(line_(curve([X(12, 42), X(18, 36), X(19, 28)]), [5.0, 4.4, 3.0]), SUNA, .52, line=1.0, ink=INKC)
    l.rim('#fff2d0', .55)
    l.outline(INKC, 1.2)
    ic.put(l, shadow=.35)
    k = Layer()
    grit(k, ((13, 14, 1.4), (51, 13, 1.6), (8, 30, 1.2), (57, 32, 1.3), (22, 6, 1.1), (43, 5, 1.2)))
    ic.put(k)
    return ic


@icon('saton/ryuusa')
def ryuusa():
    ic = Icon(ink(SC, 13, (32, 40), 'swirl', power=1.0))
    g = Layer()
    for i, (rx, ry, y) in enumerate(((31, 20, 36), (25, 15.4, 39), (19, 11.2, 42), (13, 7.2, 45), (8, 4, 47))):
        m = oval((32, y), rx, ry, -6)
        g.fill(m, SUNA, np.clip(.68 - .12 * i + .16 * np.sin(np.arctan2(YY - y, XX - 32) * 3 + i * 1.1), .03, .95), line=.8, ink=INKC)
    ic.put(g)
    l = Layer()
    for s in (-1, 1):
        X = lambda x, y: (32 + s * x, y)
        l.fill(line_(curve([X(4, 52), X(17, 42), X(20, 24), X(12, 10), X(2.5, 7)]), [8.5, 8.4, 6.6, 4.2, .6]), TETSU, .46, line=1.2, ink=INKC)
        l.fill(line_(curve([X(15, 43), X(17.4, 26), X(10.6, 13)]), [1.6, 1.5, .5]), TETSU, .90)
        for x, y, tx, ty in ((18.4, 33, 8.4, 28.6), (17.6, 22, 8.6, 19.4)):
            l.fill(poly([X(x, y - 2.4), X(tx, ty), X(x, y + 2.4)]), TETSU, .62, line=.9, ink=INKC)
    h = blob([(23, 57), (24, 48), (32, 45), (40, 48), (41, 57), (32, 62)])
    l.fill(h, TETSU, np.clip(inflate(h, 7) * .6 + .08, 0, 1), line=1.1, ink=INKC)
    for x in (27, 37):
        l.fill(disc((x, 51.5), 1.7), AKA, .72)
    l.outline(INKC, 1.2)
    ic.put(l, shadow=.4)
    return ic


@icon('saton/sunabyoubu')
def sunabyoubu():
    ic = Icon(ink(SC, 14, (34, 26), 'wash', -20, power=1.0))
    l = Layer()
    xs, n = [4, 15, 24.5, 37, 46.5, 60], 5
    top = [17, 9, 16, 7.5, 15, 7]
    bot = [51, 58, 50.5, 59, 51, 60]
    whole = None
    for i in range(n):
        q = poly([(xs[i], top[i]), (xs[i + 1], top[i + 1]), (xs[i + 1], bot[i + 1]), (xs[i], bot[i])])
        l.fill(q, SUNA, .74 if i % 2 == 0 else .50, line=1.4, ink=INKC)
        whole = q if whole is None else union(whole, q)
    # 老松と波。墨の線で
    pine = both(whole, union(line_(curve([(10, 56), (14, 44), (11, 36), (20, 29), (33, 27)]), [5.4, 4.6, 3.8, 2.8, 1.4]), oval((14, 25), 9, 4.2, -8), oval((28, 22), 8.4, 3.8, 10), oval((36, 29), 6, 2.8, 4)))
    l.fill(pine, TETSU, .22, line=.5, ink=INKC)
    for y, x0 in ((46, 26), (52, 22)):
        w = both(whole, line_([(x, y + 2.6 * math.sin(x * .46 + y)) for x in np.arange(x0, 62, 1.)], 1.5))
        l.fill(w, P.BONE, .92, line=.6, ink=INKC)
    l.fill(both(whole, disc((49, 21), 4.4)), P.RED, .62, line=.5, ink=INKC)
    for i in range(n + 1):
        l.fill(line_([(xs[i], top[i]), (xs[i], bot[i])], 1.5), SUNA, .22 if i % 2 else .90)
    l.outline(INKC, 1.3)
    ic.put(l, shadow=.4)
    k = Layer()
    grit(k, ((8, 58, 1.8), (24, 58, 1.5), (31, 61, 1.8), (52, 60, 1.6)))
    ic.put(k)
    return ic


@icon('saton/sunaho')
def sunaho():
    ic = Icon(ink(SC, 15, (40, 24), 'slash', -12, power=1.1))
    for y, w in ((20, 3), (34, 4.4)):
        swoosh(ic, [(2, y + 5), (12, y + 1), (24, y)], [.4, w, .5], SUNA, y, .55, .45)
    l = Layer()
    l.fill(line_([(27, 48), (31, 4)], [2.8, 2.0]), SUYAKI, .44, line=1., ink=INKC)
    s = poly(np.concatenate([curve([(30, 8), (44, 10), (55, 22), (52, 38)]), curve([(52, 38), (40, 41), (27.5, 40)]), curve([(27.5, 40), (33, 26), (30, 8)])]))
    l.fill(s, P.BONE, np.clip(inflate(s, 9, .5) * .62 + .34, 0, 1), line=1.2, ink=INKC)
    for k in (.33, .66):
        l.fill(both(s, line_(curve([(30 + 15 * k, 8 + 1 * k), (33 + 22 * k, 24), (28 + 24 * k, 41)]), .9)), SUYAKI, .30)
    l.fill(both(s, cut(disc((43, 25), 6.4), disc((43, 25), 4.2))), P.RED, .58)
    l.fill(both(s, disc((43, 25), 2)), P.RED, .58)
    h = poly(np.concatenate([curve([(9, 42), (16, 47), (36, 48), (50, 44), (57, 33), (56, 25), (50.6, 25.6)]), curve([(50.6, 25.6), (53, 28), (55.6, 38), (49, 54), (30, 57), (15, 54), (9, 42)])]))
    l.fill(h, SUNA, np.clip(inflate(h, 6, .5) * .6 + .20 + groove(h, YY + .02 * (XX - 32) ** 2, 4.2), 0, 1), line=1.2, ink=INKC)
    l.outline(INKC, 1.3)
    ic.put(l, shadow=.35)
    w = Layer()
    w.fill(blob([(2, 62), (10, 54), (22, 57), (34, 54.6), (46, 57), (60, 50), (64, 60), (60, 66), (4, 66)]), SUNA, np.clip(.72 - .03 * (YY - 54), 0, 1), line=1.1, ink=INKC)
    grit(w, ((61, 45, 1.7), (56, 48, 1.2), (6, 52, 1.4)))
    ic.put(w)
    return ic


@icon('saton/jikai')
def jikai():
    ic = Icon(ink(SC, 16, (32, 32), 'calm', power=1.0))
    d = Layer()
    m = disc((32, 32), 28)
    r = np.hypot(XX - 32, YY - 32)
    a = np.degrees(np.arctan2(YY - 32, XX - 32)) % 360
    tone = np.where(r > 24.6, .52, np.where(r > 16, .16, .26))
    tone = np.where((r > 16.6) & (r < 24) & (np.abs(((a + 15) % 30) - 15) < 5.2), .70, tone)
    tone = np.where(np.abs(r - 16) < .8, .80, tone)
    d.fill(m, P.GOLDEN, np.clip(tone + .10 * (32 - YY) / 32, 0, 1), line=1.3, ink=INKC)
    for s in (-1, 1):
        for k in (5.2, 9.0, 12.8):
            p = [(32 + s * k * math.sin(t) ** 2 * math.cos(-.62) * math.sin(t) - k * math.sin(t) ** 2 * math.cos(t) * math.sin(-.62) * 1, 32 + s * k * math.sin(t) ** 2 * math.sin(t) * math.sin(-.62) + k * math.sin(t) ** 2 * math.cos(t) * math.cos(-.62)) for t in np.linspace(.25, math.pi - .25, 30)]
            d.fill(line_(p, 1.0), P.BONE, .78)
    ic.put(d, shadow=.4)
    n = Layer()
    A = math.radians(-58)
    u, v = np.array([math.cos(A), math.sin(A)]), np.array([-math.sin(A), math.cos(A)])
    c = np.array([32., 32.])
    P_ = lambda f, w: tuple(c + u * f + v * w)
    for w, t in ((5.6, .64), (-5.6, .40)):
        n.fill(poly([P_(29, 0), P_(13, w), P_(15, 0)]), P.RED, t, line=.9, ink=INKC)
        n.fill(poly([P_(15.5, 0), P_(0, w * .74), P_(-24, 0)]), TETSU, t + .16, line=.9, ink=INKC)
    n.fill(cut(disc(P_(-23, 0), 6.2), disc(P_(-26.4, 0), 5.2)), TETSU, .60, line=.9, ink=INKC)
    n.fill(disc((32, 32), 3.8), P.GOLDEN, .82, line=1., ink=INKC)
    n.outline(INKC, 1.3)
    ic.put(n, shadow=.5)
    return ic


@icon('saton/kurogane_makibishi')
def kurogane_makibishi():
    ic = Icon(ink(SC, 17, (32, 30), 'burst', power=1.1))
    ic.glow(disc((32, 32), 13), '#ff6a1c', 13, .95)
    l = Layer()
    c = np.array([31., 33.])
    for ang, L, w, t in ((196, 26, 9, .20), (-20, 27, 10, .34), (92, 26, 11, .16), (-104, 30, 11, .42)):
        A = math.radians(ang)
        u, v = np.array([math.cos(A), math.sin(A)]), np.array([-math.sin(A), math.cos(A)])
        tip = tuple(c + u * L)
        for s, dt in ((1, .0), (-1, .24)):
            q = poly([tuple(c - u * 3), tuple(c + v * s * w * .62 + u * 2), tip])
            l.fill(q, TETSU, t + (dt if v[1] * s < 0 else 0), line=1.0, ink=INKC)
        for s in (1, -1):                                                  # 縁に残る炉の赤
            l.fill(line_([tuple(c + v * s * w * .50 + u * 5), tuple(c + v * s * w * .16 + u * L * .74)], [1.9, .5]), AKA, .56)
    l.fill(disc(tuple(c), 4.6), AKA, np.clip(1.0 - np.hypot(XX - c[0], YY - c[1]) * .11, .2, 1))
    l.outline(INKC, 1.3)
    ic.put(l, shadow=.35)
    k = Layer()
    for x, y, s in ((10, 54, 1.), (54, 52, 1.1), (52, 12, .8), (9, 14, .8)):
        for ang in (-90, 30, 150):
            A = math.radians(ang + x)
            k.fill(line_([(x, y), (x + math.cos(A) * 5.6 * s, y + math.sin(A) * 5.6 * s)], [2.8 * s, .4]), TETSU, .66, line=.8, ink=INKC)
    ic.put(k)
    embers(ic, (32, 32), 26, 9, -90, 170, 5, '#ffd890', '#ff6a1c')
    return ic


@icon('saton/kurogane_ootachi')
def kurogane_ootachi():
    ic = Icon(ink(SC, 18, (40, 22), 'slash', -52, power=1.2))
    p = curve([(9, 60), (22, 47), (38, 27), (56, 3)])
    swoosh(ic, [(4, 42), (26, 32), (52, 24)], [.4, 7, .5], AKA, 5, .42, .4)
    ic.glow(line_(p, 7), '#ff5a14', 11, .8)
    b = Ribbon(curve([(17, 52), (27, 41.6), (40, 25), (57, 1)]), [9.4, 9.2, 8.6, 1.2])
    l = Layer()
    l.fill(b.mask, TETSU, np.where(b.v > .30, .70 + .16 * np.sin(b.s * .9 + 2 * np.sin(b.s * .35)), np.where(b.v > .18, .96, .22 + .10 * (b.v < -.6))), line=1.2, ink=INKC)
    e = Ribbon(move(curve([(17, 52), (27, 41.6), (40, 25), (57, 1)]), (2.6, 2.3)), [2.4, 2.4, 2.2, .4])
    l.fill(e.mask, AKA, np.clip(.86 - .10 * np.abs(e.v) - .25 * e.u, 0, 1))
    l.fill(line_([(9.4, 47.6), (24.4, 59)], [4.6, 4.6]), TETSU, .54, line=1.1, ink=INKC)
    l.fill(line_([(13.5, 56), (2, 68)], [6.4, 6.4]), P.RED, .46, line=1.1, ink=INKC)
    for k in (0, 1):
        l.fill(line_([(8.6 - 5 * k, 57.6 + 5 * k), (13 - 5 * k, 62 + 5 * k)], 1.5), P.GOLDEN, .8)
    l.outline(INKC, 1.3)
    ic.put(l, shadow=.4)
    embers(ic, (40, 28), 24, 12, -40, 80, 3, '#ffe0a0', '#ff6a1c')
    return ic


@icon('saton/suna_kyojin')
def suna_kyojin():
    ic = Icon(ink(SC, 19, (32, 22), 'sky', power=1.1))
    ic.glow(disc((32, 26), 20), '#e8a860', 12, .6)
    l = Layer()
    sho = blob([(1, 66), (5, 50), (17, 44), (47, 44), (59, 50), (63, 66)])
    l.fill(sho, SUYAKI, np.clip(.46 + groove(sho, YY + .012 * (XX - 32) ** 2, 5.4, .22, 1.2), 0, 1), line=1.2, ink=INKC)
    face = blob([(18, 22), (19, 42), (25, 49), (39, 49), (45, 42), (46, 22), (32, 16)])
    l.fill(face, SUYAKI, np.clip(inflate(face, 12, .5) * .62 + .30, 0, 1), line=1.2, ink=INKC)
    hel = poly(np.concatenate([curve([(14, 27), (17, 13), (32, 6), (47, 13), (50, 27)]), curve([(50, 27), (32, 21.4), (14, 27)])]))
    l.fill(hel, SUYAKI, np.clip(inflate(hel, 9, .5) * .6 + .12 + groove(hel, YY - .012 * (XX - 32) ** 2, 5, .16), 0, 1), line=1.2, ink=INKC)
    l.fill(line_([(32, 8), (32, 0)], [3.4, 1]), SUYAKI, .72, line=1., ink=INKC)
    for s in (-1, 1):
        l.fill(blob([(32 + s * 15, 26), (32 + s * 20, 29), (32 + s * 19, 41), (32 + s * 14, 42)]), SUYAKI, .40, line=1.1, ink=INKC)
        l.fill(oval((32 + s * 6.8, 31.6), 3.4, 2.7, s * 8), SUYAKI, .02, line=.9, ink=INKC)     # 抜いた目
        l.fill(poly([(32 + s * 10.4, 37), (32 + s * 7.2, 37), (32 + s * 8.4, 45)]), P.RED, .56)
    l.fill(oval((32, 42), 3.0, 2.2), SUYAKI, .02, line=.9, ink=INKC)
    l.fill(poly([(32, 30.5), (34.4, 37.6), (29.6, 37.6)]), SUYAKI, .82, line=.6, ink=INKC)
    l.rim('#ffe6b8', .5)
    l.outline(INKC, 1.3)
    ic.put(l, shadow=.35)
    k = Layer()
    grit(k, ((9, 38, 1.7), (55, 36, 1.5), (7, 24, 1.2), (57, 20, 1.3)))
    ic.put(k)
    return ic


@icon('saton/sunatsunami')
def sunatsunami():
    ic = Icon(ink(SC, 20, (46, 20), 'sky', power=1.1))
    ic.fill(disc((49, 17), 6.6), P.RED, .60)
    l = Layer()
    body = poly(np.concatenate([curve([(-4, 66), (-4, 30), (8, 12), (26, 5), (42, 10), (50, 22)]), curve([(50, 22), (41, 19), (33, 24), (30, 36), (36, 50), (52, 57), (70, 54), (70, 70), (-4, 70)])]))
    dd = np.hypot(XX - 41, YY - 34)
    tone = np.clip(.30 + .012 * dd + groove(body, dd + 1.6 * np.sin(np.arctan2(YY - 34, XX - 41) * 5), 4.4, .24, 1.2), 0, 1)
    l.fill(body, SUNA, tone, line=1.4, ink=INKC)
    for (x, y), ang, s in (((49, 23), 62, 9.5), ((42, 18.6), 78, 8.5), ((35, 21.5), 96, 7.5), ((31, 29), 118, 6.5)):
        l.fill(claw((x, y), ang, s, 1), P.BONE, .90, line=.9, ink=INKC)
    l.outline(INKC, 1.3)
    ic.put(l, shadow=.3)
    n = Layer()
    ninja(n, 'stand', (50, 50), .62, scarf_dir=(1, -.2))
    n.outline(INKC)
    ic.put(n)
    k = Layer()
    grit(k, ((55, 34, 1.7), (48, 38, 1.3), (59, 41, 1.2), (56, 27, 1.2), (43, 43, 1.0)))
    ic.put(k)
    return ic


HARI = ramp('#0c2a3a #2c6a78 #6cb4b8 #b4e4de #ecfffa #ffffff')
FUJI = ramp('#1c1c50 #454a9c #8088d4 #b8c0f4 #e6ecff #ffffff')
YUU = ramp('#4a1428 #a03428 #e86a28 #ffab48 #ffdc90 #fff8dc')


@icon('saton/hari_no_hara')
def hari_no_hara():
    """地平に半ば沈む大鏡の日と、その前に立つ硝子の一輪。縁が虹に欠けて飛ぶ"""
    ic = Icon(ink(SC, 23, (32, 30), 'sky', power=1.1))
    ic.glow(disc((32, 34), 20), '#ff9a4c', 12, .8)
    s = Layer()
    for i in range(16):                                                      # 光背の葉
        a = math.radians(i * 22.5 + 8)
        R = 27 if i % 2 else 23
        p = curve([(32 + 18 * math.cos(a), 34 + 18 * math.sin(a)), (32 + (R - 3) * math.cos(a + .10), 34 + (R - 3) * math.sin(a + .10)), (32 + R * math.cos(a + .26), 34 + R * math.sin(a + .26))])
        s.fill(line_(p, [3.4, 2.2, .4]), TETSU, .38, line=.7, ink=INKC)
    sun = disc((32, 34), 18.6)
    th, rr = np.arctan2(YY - 34, XX - 32), np.hypot(XX - 32, YY - 34)
    petal_ = np.abs(((th / (2 * np.pi) * 16) % 1) - .5)
    s.fill(sun, YUU, np.clip(.96 - rr / 34 - np.where(petal_ > .46, .22, 0) - np.where(np.abs(rr - 10) < .7, .20, 0), 0, 1), line=1.3, ink=INKC)
    ic.put(s)
    g = Layer()
    g.fill(blob([(-2, 52), (14, 49), (32, 51), (50, 48.6), (66, 52), (66, 68), (-2, 68)]), HARI, np.clip(.62 - (YY - 49) * .030, 0, 1), line=1.1, ink=INKC)
    for x, y, h, b in ((7, 60, 17, -4), (13, 62, 12, 3), (53, 60, 18, 5), (59, 62, 13, -3), (47, 63, 10, -3), (20, 64, 9, 4)):
        g.fill(line_(curve([(x, y), (x + b * .3, y - h * .6), (x + b, y - h)]), [2.6, 2.0, .4]), HARI, .74, line=.7, ink='#0a2430')
    ic.put(g)
    f = Layer()
    f.fill(line_(curve([(31, 66), (30, 52), (32, 38)]), [3.0, 2.6, 2.4]), HARI, .66, line=1.0, ink='#0a2430')
    leaf(f, (24, 55), 205, 12, 5, rmp=HARI, ink='#0a2430')
    leaf(f, (39, 51), -28, 11, 4.6, rmp=HARI, ink='#0a2430')
    c = (32, 27)
    for k, a in enumerate((-162, -18, -126, -54, -90)):                       # 五裂の星。折れた二枚の面
        r = math.radians(a)
        L = 19 if k < 4 else 20
        tip = (c[0] + L * math.cos(r), c[1] + 3 + L * .92 * math.sin(r))
        for q, t in ((-1, .62), (1, .90)):
            e = r + q * .56
            f.fill(poly([(32, 39), (c[0] + 9.5 * math.cos(e), c[1] + 4 + 9.0 * math.sin(e)), tip]), FUJI, t - (.08 if k < 2 else 0), line=.9, ink='#14143c')
    f.fill(oval((32, 31), 2.4, 3.4), P.GOLDEN, .92, line=.7, ink='#14143c')
    f.outline('#101030', 1.2)
    ic.put(f, shadow=.35)
    k = Layer()
    for x, y, r, a, m in ((52, 14, 4.2, 20, HARI), (58, 25, 2.8, 60, FUJI), (46, 6, 2.6, 80, HARI), (12, 12, 3.4, -30, HARI), (6, 24, 2.4, 10, YUU), (59, 8, 2.2, 5, YUU)):
        p = [(x + r * math.cos(math.radians(a + d)), y + r * .8 * math.sin(math.radians(a + d))) for d in (0, 130, 235)]
        k.fill(poly(p), m, .62, line=.8, ink='#0a2430')
    ic.put(k)
    return ic


@icon('saton/tsurigane')
def tsurigane():
    """宙に下がる大鐘を、左から丸太が撞く。撞座から音の輪が割れて走る"""
    ic = Icon(ink(SC, 24, (36, 30), 'burst', power=1.0))
    ic.glow(disc((22, 40), 10), '#ffe2a8', 12, .8)
    w = Layer()
    for r, t in ((31, .34), (26.5, .44)):                                    # 音の輪
        for a0, a1 in ((-70, 40), (62, 118), (150, 196)):
            p = [(38 + r * math.cos(math.radians(a)), 32 + r * .96 * math.sin(math.radians(a))) for a in np.linspace(a0, a1, 14)]
            w.fill(line_(curve(p), [.4, 2.0, .4]), SUNA, t + .25, line=.6, ink=INKC)
    ic.put(w)
    l = Layer()
    for s in (-1, 1):                                                        # 竜頭の二つの波
        l.fill(line_(curve([(39 + s * 6, 13), (39 + s * 7, 7), (39 + s * 2, 3.6), (39 - s * .6, 5.4)]), [3.4, 3.2, 2.6, 1.0]), TETSU, .50, line=1.0, ink=INKC)
    body = blob([(28.5, 13), (39, 10.6), (49.5, 13), (52, 24), (53, 38), (56.5, 51), (39, 54.5), (21.5, 51), (25, 38), (26, 24)])
    t = .26 + .50 * np.exp(-((XX - 32) / 5.5) ** 2) + .16 * np.exp(-((XX - 51) / 2.6) ** 2)
    curveY = YY + ((XX - 39) / 14) ** 2 * -3
    for y in (17, 27.5, 41, 47.5):
        t = t + np.where(np.abs(curveY - y) < .9, .22, 0) - np.where(np.abs(curveY - y - 1.8) < .8, .14, 0)
    l.fill(body, TETSU, np.clip(t, 0, 1), line=1.3, ink=INKC)
    for x in (30, 36, 42, 48):                                               # 乳
        for y in (20.0, 24.0):
            l.fill(disc((x, y - ((x - 39) / 14) ** 2 * -2), 1.3), TETSU, .82, line=.5, ink=INKC)
    for a, b in (((31, 33), 3.2), ((44, 34), 3.6)):                          # 渦雲
        p = [(a[0] + b * (1 - q) * math.cos(q * 9), a[1] + b * (1 - q) * math.sin(q * 9)) for q in np.linspace(0, .9, 16)]
        l.fill(line_(curve(p), [.9, .9, .6]), SUNA, .74)
    l.fill(line_(curve([(20.6, 51.4), (39, 55.6), (57.4, 51.4)]), [3.4, 4.2, 3.4]), TETSU, .66, line=1.1, ink=INKC)
    l.outline(INKC, 1.2)
    ic.put(l, shadow=.35)
    m = Layer()                                                              # 撞木
    log = poly([(-4, 38), (17.5, 35), (19, 46), (-4, 52)])
    m.fill(log, SUYAKI, np.clip(.70 - np.abs(YY - 41) * .045 + .06 * np.sin(XX * 1.1 + YY * 3), 0, 1), line=1.2, ink=INKC)
    m.fill(oval((18.4, 40.6), 3.0, 5.8, -6), SUYAKI, np.clip(.92 - .10 * (np.hypot((XX - 18.4) * 2, YY - 40.6) % 2.2 > 1.4), 0, 1), line=1.0, ink=INKC)
    m.fill(poly([(8, 36.0), (11.4, 35.6), (12, 48.4), (8.6, 49.2)]), SUNA, .56, line=.8, ink=INKC)
    m.fill(line_(curve([(10, 36), (13, 20), (15, -2)]), [2.0, 2.0, 2.0]), SUNA, .52, line=.8, ink=INKC)
    ic.put(m, shadow=.3)
    k = Layer()
    for a, r in ((200, 9), (165, 12), (238, 11), (128, 10)):                  # 当たりの火花
        x, y = 22 + r * math.cos(math.radians(a)) * .5, 40 + r * math.sin(math.radians(a))
        k.fill(line_([(22, 40), (x, y)], [1.8, .3]), AKA, .86, line=.4, ink=INKC)
    grit(k, ((54, 58, 1.4), (24, 58, 1.2), (60, 47, 1.0)), TETSU)
    ic.put(k)
    return ic


E_AO, E_SHU, E_KI, E_SHIRO, E_SUMI = (ramp(q) for q in ('#0c2a30 #1c5058 #2f7f88 #5cb0b0 #a4dcd4 #e4faf4', '#4a100c #8a2a1c #cc4630 #ea7650 #f8b08c #ffe6d4', '#5a3608 #a87018 #e9b23c #f8d070 #fde6a4 #fff8dc', '#6e6048 #b4a27c #e8d8b4 #f6ecd6 #fdf8ea #ffffff', '#0e0818 #221634 #37284a #5a4678 #8a74ac #c8b6e4'))


@icon('saton/sunae')
def sunae():
    """円い砂絵の右上が、五色の筋になって吹き払われる"""
    ic = Icon(ink(SC, 25, (30, 34), 'sky', power=1.0))
    c, R = (27, 38), 23.5
    th, rr = np.arctan2(YY - c[1], (XX - c[0])), np.hypot(XX - c[0], YY - c[1])
    left = (XX - c[0]) * .72 - (YY - c[1]) * .70                              # 風の向きに測った遠さ
    ragged = left + 3.2 * np.sin(YY * 1.3 + XX * .7) + 2.2 * np.sin(YY * .5)
    keep = ragged < 9.5
    l = Layer()
    base = np.where((rr < R) & keep, 1.0, 0.0)
    g = .50 + .10 * np.sin(XX * 2.3 + YY * 1.7) * np.sin(YY * 2.9)
    l.fill(base, E_SUMI, g, line=1.2, ink=INKC)
    band = lambda a, b: np.where((rr > a) & (rr < b) & keep, 1.0, 0.0)
    l.fill(band(17.5, 22), E_AO, g + .06)
    l.fill(np.where((np.abs((th / (2 * np.pi) * 16) % 1 - .5) < .24) & (rr > 18.4) & (rr < 21.2) & keep, 1.0, 0.0), E_KI, g + .2)
    l.fill(band(15.6, 17.5), E_SHIRO, g + .18)
    pet = lambda n, a, b, o, w: np.where((np.abs((th / (2 * np.pi) * n + o) % 1 - .5) < w * np.maximum(np.sin(np.pi * np.clip((rr - a) / (b - a), 0, 1)), 0) ** .6) & (rr > a) & (rr < b) & keep, 1.0, 0.0)
    l.fill(pet(8, 6, 15.4, 0, .44), E_SHU, g + .10, line=.6, ink='#f6ecd6')
    l.fill(pet(8, 3.5, 10.5, .5, .42), E_KI, g + .16, line=.6, ink='#f6ecd6')
    l.fill(band(0, 4.2), E_SHIRO, g + .3, line=.8, ink=INKC)
    l.fill(band(0, 2.0), E_SHU, g + .1)
    l.outline(INKC, 1.1)
    ic.put(l, shadow=.35)
    w = Layer()
    for k, (rp, o) in enumerate(((E_SUMI, -13.5), (E_AO, -7), (E_SHIRO, -.5), (E_SHU, 6), (E_KI, 12.5))):
        x0, y0 = c[0] + 6 + o * .68, c[1] - 6 + o * .74
        p = curve([(x0, y0), (x0 + 9, y0 - 11), (x0 + 17 + o * .10, y0 - 14 - o * .22), (x0 + 24, y0 - 27)])
        w.fill(line_(p, [1.6, 6.2, 4.6, .4]), rp, .60, line=1.0, ink=INKC)
        w.fill(line_(move(p, (-.8, -.8)), [.4, 1.8, 1.2, .2]), rp, .86)
    ic.put(w, shadow=.3)
    k = Layer()
    for x, y, r, rp in ((52, 40, 1.6, E_SHU), (57, 33, 1.3, E_KI), (47, 46, 1.2, E_AO), (30, 9, 1.4, E_AO), (24, 13, 1.1, E_SUMI), (60, 24, 1.2, E_SHU), (38, 5, 1.3, E_SHIRO), (55, 48, 1.0, E_KI)):
        k.fill(disc((x, y), r), rp, .72, line=.6, ink=INKC)
    ic.put(k)
    return ic


KIN = ramp('#3e2208 #8a5516 #c98c2a #efbd55 #fbe09a #fffbe4')
MIDORI = ramp('#0c2016 #1c4028 #34683c #5e9450 #9cc474 #e0f0b8')


@icon('saton/sunadaki')
def sunadaki():
    """空の穴から落ちる金の砂が、首まで埋めた。出ているのは頭だけ"""
    ic = Icon(ink(SC, 26, (32, 16), 'sky', power=1.0))
    ic.glow(oval((32, 9), 14, 5), '#ffe0a0', 9, .7)
    h = Layer()
    h.fill(oval((32, 9), 17.5, 7.2), KIN, np.clip(.62 + .10 * np.sin(np.arctan2(YY - 9, XX - 32) * 5 + np.hypot(XX - 32, (YY - 9) * 2.4) * .5), 0, 1), line=1.2, ink=INKC)
    h.fill(oval((32, 9.6), 11.6, 4.2), ramp('#05060f #0b1030 #1a2258 #3a3a86 #6a5aa8 #b0a4e0'), np.clip(.10 + .02 * np.hypot(XX - 32, (YY - 9.6) * 2.6), 0, 1), line=.8, ink=INKC)
    ic.put(h, shadow=.2)
    y0 = Layer()                                                             # 山
    m = blob([(1, 63), (8, 55), (18, 46.5), (27, 41.5), (37, 41.5), (46, 46.5), (56, 55), (63, 63), (32, 67)])
    slope = np.clip(.66 - (XX - 30) * .012 - (YY - 42) * .008 + .07 * np.sin((XX - 32) * (18 / np.maximum(8, YY - 34)) * 1.1), 0, 1)
    y0.fill(m, KIN, slope, line=1.3, ink=INKC)
    ic.put(y0, shadow=.3)
    a = Layer()                                                              # 頭と笠
    a.fill(blob([(24.6, 36), (25.4, 44), (32, 47), (38.6, 44), (39.4, 36), (32, 32)]), P.BONE, np.clip(.62 - (XX - 30) * .03, 0, 1), line=1.1, ink=INKC)
    for s in (-1, 1):
        a.fill(oval((32 + s * 3.0, 40.2), 1.3, 1.7), TETSU, .08)
        a.fill(line_([(32 + s * 1.4, 37.0), (32 + s * 5.0, 35.9)], [1.1, .7]), TETSU, .08)
    a.fill(oval((32, 44.2), 1.5, 1.0), AKA, .12, line=.5, ink=INKC)
    a.outline(INKC, 1.0)
    ic.put(a)
    b = Layer()                                                              # 首もとの砂と、頭に当たる滝
    b.fill(blob([(20, 47.6), (26, 44.8), (32, 46.4), (38, 44.8), (44, 47.6), (40, 51.5), (24, 51.5)]), KIN, slope + .10)
    b.fill(poly([(29.6, 10), (34.4, 10), (35.6, 30), (37.4, 36), (32, 38.5), (26.6, 36), (28.4, 30)]), KIN, np.clip(.70 + .16 * np.sin(XX * 2.6 + YY * .22), 0, 1), line=1.0, ink=INKC)
    b.fill(line_([(31.2, 11), (31, 34)], [1.0, 1.4]), KIN, .98)
    ic.put(b)
    k = Layer()
    for x, y, r in ((20, 33, 1.3), (24, 28, 1.0), (43, 32, 1.4), (47, 38, 1.0), (16, 40, 1.0), (40, 26, 1.0), (51, 44, 1.1), (12, 48, 1.0)):
        k.fill(disc((x, y), r), KIN, .78, line=.6, ink=INKC)
    ic.put(k)
    return ic


@icon('saton/sunanoshiro')
def sunanoshiro():
    """桶で抜いた砂の城に、貝と葉の旗。足もとに、弓を引く小さな兵"""
    ic = Icon(ink(SC, 27, (30, 26), 'sky', power=1.0))
    # 城は縦に長いので、図を 0.84 に縮めて収める
    K = .84
    Q = lambda q: (32 + (q[0] - 30) * K, 34.6 + (q[1] - 30) * K)
    XX, YY = (globals()['XX'] - 32) / K + 30, (globals()['YY'] - 34.6) / K + 30
    g = globals()
    poly, blob, curve, line_ = lambda ps: g['poly']([Q(q) for q in ps]), lambda ps: g['blob']([Q(q) for q in ps]), lambda ps: g['curve']([Q(q) for q in ps]), lambda ps, w: g['line_'](ps, [q * K for q in w])
    disc = lambda c, r: g['disc'](Q(c), r * K)
    l = Layer()
    noise_ = .05 * np.sin(XX * 2.7 + YY * 1.9) * np.sin(YY * 3.1)
    def oke(x, y0, y1, w0, w1, t):
        m = poly([(x - w0, y0), (x - w1, y1), (x + w1, y1), (x + w0, y0)])
        l.fill(m, SUNA, np.clip(t + .24 - np.abs(XX - x + w0 * .35) / w0 * .34 + noise_, 0, 1), line=1.2, ink=INKC)
    oke(30, 21, 11.5, 6.6, 5.2, .56)
    l.fill(poly([(23.6, 12), (30, 4.4), (36.4, 12)]), SUNA, np.clip(.86 - (XX - 26) * .03, 0, 1), line=1.2, ink=INKC)
    for x in (20.5, 27, 33.4, 39.5):
        l.fill(disc((x, 21.4), 2.4), SUNA, .74, line=.9, ink=INKC)
    oke(30, 36, 22, 13, 10.4, .50)
    for x in (14, 21, 30, 39, 46):
        l.fill(disc((x, 36.2), 2.7), SUNA, .72, line=.9, ink=INKC)
    oke(30, 56, 37, 20.5, 17, .46)
    for x in (9.4, 50.6):
        oke(x, 58, 39, 6.6, 5.2, .50)
        l.fill(poly([(x - 6.4, 39.4), (x, 31), (x + 6.4, 39.4)]), SUNA, np.clip(.84 - (XX - x + 3) * .03, 0, 1), line=1.1, ink=INKC)
    l.fill(blob([(24.4, 57), (24.4, 48), (30, 43.6), (35.6, 48), (35.6, 57)]), TETSU, .06, line=1.0, ink=INKC)
    SAKURA = ramp('#5a2430 #a04c58 #e08c90 #f6bcb4 #fde2d8 #ffffff')
    for x, y, r, rp in ((30, 29.6, 3.4, SAKURA), (19.4, 47.6, 3.2, P.BONE), (41, 47.6, 3.2, SAKURA)):       # 貝
        t = np.arctan2(XX - x, y + r * .8 - YY)
        l.fill(np.where((np.hypot(XX - x, YY - y - r * .7) < r * 1.35) & (np.abs(t) < 1.15), 1.0, 0.0), rp, np.clip(.66 + .16 * np.sin(t * 9), 0, 1), line=.8, ink=INKC)
    l.fill(line_(curve([(30, 5), (30.6, 0), (30.2, -6)]), [1.4, 1.3, 1.1]), SUYAKI, .32, line=.8, ink=INKC)
    l.fill(blob([(31, -2), (38, -1.6), (46, 3.4), (37, 6.2), (31, 3.4)]), MIDORI, np.clip(.62 - .10 * np.abs(YY - 2.2), 0, 1), line=1.0, ink=INKC)
    l.outline(INKC, 1.1)
    ic.put(l, shadow=.35)
    k = Layer()                                                              # 兵
    for x, y in ((13, 58.5), (23, 60.5), (37, 60.5), (47, 58.5)):
        k.fill(blob([(x - 2.6, y + 4), (x - 2.0, y - 1.4), (x + 2.0, y - 1.4), (x + 2.6, y + 4)]), SUNA, .66, line=.8, ink=INKC)
        k.fill(poly([(x - 4.4, y - 2.0), (x, y - 6.0), (x + 4.4, y - 2.0)]), SUYAKI, .46, line=.8, ink=INKC)
        for s in (-.9, .9):
            k.fill(disc((x + s, y - .6), .55), TETSU, .05)
    ic.put(k, shadow=.25)
    return ic


@icon('saton/suna_tokage')
def suna_tokage():
    """砂を蹴って走り去る蜥蜴。切れた尾が、手前で跳ねる"""
    ic = Icon(ink(SC, 28, (40, 22), 'slash', -35, power=1.1))
    swoosh(ic, [(12, 58), (26, 44), (42, 30)], [.5, 5, 9], SUNA, 5, .5, .5)
    l = Layer()
    B = curve([(22, 44), (28, 36), (33, 30), (41, 23), (47, 17), (52, 12)])
    for p, q in (([(29, 36), (21, 33), (18, 25)], -1), ([(33, 34), (41, 39), (41, 47)], 1), ([(42, 23), (36, 15), (39, 7)], -1), ([(46, 22), (55, 25), (60, 33)], 1)):
        l.fill(line_(curve(p), [4.6, 3.8, 2.8]), SUNA, .44, line=1.1, ink=INKC)
        x, y = p[-1]
        for a in (-50, -18, 16, 48):
            b = math.atan2(p[-1][1] - p[-2][1], p[-1][0] - p[-2][0]) + math.radians(a)
            l.fill(line_([(x, y), (x + 5.0 * math.cos(b), y + 5.0 * math.sin(b))], [1.7, .7]), SUNA, .52, line=.7, ink=INKC)
    body = line_(B, [6.5, 9.6, 10.2, 9.0, 6.6, 6.0])
    l.fill(body, SUNA, np.clip(inflate(body, 5, .5) * .62 + .24 + .08 * np.sin(XX * 1.9) * np.sin(YY * 1.9), 0, 1), line=1.3, ink=INKC)
    hd = blob([(46.4, 13.6), (50, 7.4), (57, 3.0), (62, 3.0), (61.4, 8), (56.4, 14.6), (50, 18)])
    l.fill(hd, SUNA, np.clip(inflate(hd, 5, .5) * .6 + .34, 0, 1), line=1.2, ink=INKC)
    for x, y in ((51.4, 9.0), (56.2, 13.4)):
        l.fill(disc((x, y), 1.9), TETSU, .10, line=.6, ink='#fbeec8')
        l.fill(disc((x + .5, y - .6), .6), TETSU, .98)
    for x, y, r in ((27, 38.4, 2.0), (31, 33.4, 2.1), (35.4, 29, 2.1), (40, 24.6, 1.9), (44.4, 20.6, 1.6)):       # 背の帯
        l.fill(oval((x, y), r * 1.5, .9, 42), SUNA, .16)
    l.outline(INKC, 1.1)
    ic.put(l, shadow=.35)
    o = Layer()                                                              # 尾
    T_ = curve([(9, 47), (15, 54), (23, 58), (31, 54), (36, 56.5), (39, 62)])
    t = line_(T_, [6.8, 6.4, 5.2, 3.8, 2.2, .5])
    o.fill(t, SUNA, np.clip(inflate(t, 4, .5) * .6 + .32 + .10 * np.sin(XX * 1.5 + YY * .4), 0, 1), line=1.2, ink=INKC)
    o.fill(oval((8.4, 46.4), 3.2, 2.4, 50), SUNA, .20, line=.9, ink=INKC)
    o.outline(INKC, 1.0)
    ic.put(o, shadow=.3)
    k = Layer()
    grit(k, ((14, 40, 1.4), (6, 39, 1.2), (3, 45, 1.0), (19, 47, 1.1), (44, 56, 1.3), (49, 50, 1.0), (26, 48, 1.2), (10, 58, 1.0)))
    ic.put(k)
    return ic
