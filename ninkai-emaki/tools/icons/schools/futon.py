"""風遁の10枚。深い翠の地に、翡翠→白の風。物を飛ばして風を見せる(傘・花びら・瓦・木の葉が差し色)。"""
from nkicon import *
from nkicon.more_1 import *


SC = 'futon'
INKC = '#04161a'
BARE = ramp('#5a3822 #8e6238 #c49a5c #ecd098 #fff2cc')


def _ring(ic, c, r, ang, w, seed=0, part=0, squash=.46, tone=.66):
    """空気の輪。滑らかな白い輪に、筆のかすれと渦の筋。part: 0=全部 1=奥半分 2=手前半分。"""
    a = math.radians(ang)
    x, y = XX - c[0], YY - c[1]
    u = (x * math.cos(a) + y * math.sin(a)) / squash
    v = -x * math.sin(a) + y * math.cos(a)
    # 太さは画面上でほぼ一定にする
    rr = np.hypot(u, v)
    th = np.arctan2(v, u)
    gx = np.hypot(np.cos(th) / squash, np.sin(th))
    e = (rr - r) / gx / (w / 2)
    wd = 1 + .22 * np.sin(th * 2 + seed)
    m = (np.abs(e) < wd).astype(np.float32)
    f = streak_polar(th, e * 2.2, seed, 16, .9)
    lit = -(np.cos(th) * math.cos(a) - np.sin(th) * math.sin(a)) * .5 - (np.cos(th) * math.sin(a) + np.sin(th) * math.cos(a)) * .7
    t = tone + .20 * lit - .15 * e + (f - .5) * .34
    if part == 1:
        m = m * (u < 0)
    elif part == 2:
        m = m * (u >= 0)
    l = Layer()
    l.fill(m, GALE, np.clip(t, .16, .99), line=.9, ink=INKC, thr=.42)
    ic.put(l)
    return m


@icon('futon/kuudan')
def kuudan():
    # 輪を三つ抜いて、こちらへ迫る見えない弾
    ic = Icon(ink(SC, 4, (44, 43), 'slash', 42, power=1.1))
    A = 43
    d = np.array([math.cos(math.radians(A)), math.sin(math.radians(A))])
    q = np.array([-d[1], d[0]])
    c = np.array([43.5, 42.5])
    ic.glow(disc(tuple(c), 13), '#38c8a8', 20, .65)
    for o, L, s, w in ((18, 40, 1, 2.8), (-18, 40, 2, 2.6), (9, 52, 3, 2.2), (-8, 54, 4, 2.2), (24, 26, 5, 2), (-24, 26, 6, 2)):
        swoosh(ic, [tuple(c + q * o - d * 6), tuple(c + q * o * .72 - d * L * .5), tuple(c + q * o * .36 - d * L)], [w, w, .5], P.WIND, s, .6, .5)
    _ring(ic, (9.5, 9.5), 6.2, A, 2.2, 2, tone=.46, squash=.40)
    _ring(ic, (18, 17.6), 11.6, A, 3.2, 5, tone=.56, squash=.40)
    _ring(ic, (30, 29), 19.6, A, 5.2, 8, tone=.70, squash=.42)
    l = Layer()
    R = 13.6
    b = blob([tuple(c + d * (R + 1.6)), tuple(c + (d + q) * R * .74), tuple(c + q * R), tuple(c + (q - d) * R * .72), tuple(c - d * R * 1.05), tuple(c - (q + d) * R * .72), tuple(c - q * R), tuple(c + (d - q) * R * .74)])
    x, y = (XX - c[0]) / R, (YY - c[1]) / R
    rr = np.hypot(x, y)
    ac = (XX - c[0]) * q[0] + (YY - c[1]) * q[1]
    # 屈折: 球の中だけ空気の筋が曲がる
    k = np.sin(ac * .62 * (1 + rr ** 2 * .9) + .5)
    l.fill(b, GALE, np.clip(.26 + .16 * k + .10 * (x + y) * .7, .05, .56), line=1.2, ink=INKC)
    l.fill(cut(b, disc(tuple(c - np.array([1.6, 1.9])), R - .6)), GALE, .70)
    l.fill(cut(b, disc(tuple(c - np.array([.6, .7])), R - .3)), GALE, .99, thr=.42)
    l.fill(cut(disc(tuple(c), R - 3.2), disc(tuple(c - np.array([1.2, 1.5])), R - 3.4)), GALE, .60, thr=.45)
    l.fill(cut(b, disc(tuple(c + np.array([.9, 1.0])), R - .2)), GALE, .84, thr=.45)
    l.fill(Ribbon(arc(tuple(c), R - 4.4, 178, 262, 24), [.6, 4.0, 4.4, .6]).mask, GALE, .99)
    l.fill(disc((48.4, 35), 1.4), GALE, .99)
    l.outline(INKC)
    ic.put(l)
    # 弾の先で圧された空気
    k = Layer()
    for o, w in ((0, 2.6),):
        wind(k, [tuple(c + d * 14 + q * 13), tuple(c + d * 18.4 + q * 5), tuple(c + d * 18.4 - q * 5), tuple(c + d * 14 - q * 13)], w, seed=3, line=.8, ink=INKC, tone=.8, lead=-1)
    for x, y, a, L in ((55, 20, 70, 8), (15, 47, 20, 8.6), (39, 9, 40, 6.4), (31, 58, 30, 6.4)):
        leaf(k, (x, y), a, L, L * .5, YOUNG, line=.8, ink=INKC)
    ic.put(k)
    return ic


@icon('futon/kamaitachi')
def kamaitachi():
    # 縦・斜め・横。角度の違う三枚の三日月が編隊で飛ぶ
    ic = Icon(ink(SC, 14, (34, 32), 'slash', -38))
    f = np.array([math.cos(math.radians(-38)), math.sin(math.radians(-38))])
    B = [((18, 11.5), -74, 12.5, 3), ((42.5, 51), 4, 12, 6), ((54, 17), -38, 21, 9)]
    for p, a, R, s in B:
        d = np.array([math.cos(math.radians(a)), math.sin(math.radians(a))])
        q = np.array([-d[1], d[0]])
        p = np.array(p)
        for k, L, w in ((-.52, 1.3, 2.4), (.02, 1.9, 3.2), (.50, 1.4, 2.4)):
            e = p - d * R * (.42 + abs(k) * .5) + q * R * k
            swoosh(ic, [tuple(e), tuple(e - f * R * L * .5), tuple(e - f * R * L)], [w, w * .9, .4], P.WIND, s + int(w * 5), .6, .55)
    l = Layer()
    for p, a, R, s in B:
        d = np.array([math.cos(math.radians(a)), math.sin(math.radians(a))])
        g = Layer()
        windblade(g, tuple(np.array(p) - d * R), a, R, seed=s, line=1.2, ink=INKC, open_=.50 if R > 20 else .58, span=.94)
        ic.glow(g.hi, '#4ae0bc', 9, .55)
        g.outline(INKC, 1.2)
        l._over(g.rgb, g.a)
    ic.put(l)
    # 真っ二つの葉
    k = Layer()
    for x, y, a, L in ((28, 27, 60, 11), (57, 40, -60, 9), (12, 30, 10, 8), (32, 59, 0, 7)):
        for sg, off in ((180, (-1.4, -1.6)), (0, (1.4, 1.6))):
            h = Layer()
            c = (x + off[0], y + off[1])
            leaf(h, c, a, L, L * .54, YOUNG, line=.8, ink=INKC)
            h.clip(half(c, -40 + sg))
            k._over(h.rgb, h.a)
    ic.put(k)
    ic.sparks([(58, 9, 2), (38, 7, 0), (30, 6, 1), (61, 50, 1)], '#ffffff', '#62d0b4')
    return ic


GLIDE = dict(head=(12, -7.6), neck=(8.2, -5), hip=(-2, 0), el=(1.6, -11), hl=(-6.4, -14.6), er=(9.4, 2.6), hr=(4, 8.6), kl=(-9.6, .2), fl=(-17.6, -3.4), kr=(-8.6, 3.4), fr=(-16.4, 4.8))


@icon('futon/kazenori')
def kazenori():
    # 昇る風の帯に腹ばいで乗り、左上へ滑空する
    ic = Icon(ink(SC, 24, (30, 26), 'sky', -20, power=1.2))
    ic.glow(oval((32, 38), 20, 18), '#2ab894', 18, .6)
    b = Layer()
    wind(b, [(24, 60), (42, 57), (56, 47), (58, 33), (50, 22), (58, 11), (66, 8)], [2, 6, 8, 8, 7, 5, .6], seed=4, line=1., ink=INKC, tone=.42)
    wind(b, [(40, 60), (20, 57), (7, 46), (5, 32), (13, 22), (8, 12), (2, 6)], [2, 6, 8, 8, 6, 4, .5], seed=6, line=1., ink=INKC, tone=.42, lead=1)
    b.outline(INKC)
    ic.put(b)
    n = Layer()
    ninja(n, GLIDE, (34, 26.5), 1.2, 20, flip=True, scarf_dir=(-1, .05), line=.7)
    n.rim('#e6fff5', .7)
    n.outline(INKC)
    ic.put(n)
    l = Layer()
    wind(l, [(59, 27), (53, 36), (38, 40), (22, 40), (11, 45), (15, 54), (32, 56), (45, 52), (43, 46.6), (36, 47)], [.6, 6, 9, 10, 9.4, 9, 7.4, 5, 3.4, .8], seed=9, line=1., ink=INKC, tone=.68, lead=1)
    l.outline(INKC)
    ic.put(l)
    for p, w, s in (([(22, 7), (36, 4), (50, 8)], 2, 3), ([(50, 27), (58, 26), (64, 29)], 1.6, 6)):
        swoosh(ic, p, [w, w, .4], P.WIND, s, .6, .8)
    k = Layer()
    for x, y, a in ((60, 40, 30), (10, 17, -30), (28, 61, 10)):
        leaf(k, (x, y), a, 7, 3.4, YOUNG, line=.7, ink=INKC)
    ic.put(k)
    return ic


def _lantern(l, c, r, rot=0, line=.8):
    T = lambda p: move(p, c, rot)
    m = blob(T([(-r * .9, 0), (-r * .6, -r), (0, -r * 1.12), (r * .6, -r), (r * .9, 0), (r * .6, r), (0, r * 1.12), (-r * .6, r)]))
    a = math.radians(rot)
    v = -(XX - c[0]) * math.sin(a) + (YY - c[1]) * math.cos(a)
    l.fill(m, P.RED, np.clip(inflate(m, r * .8, .4) * .74 + .16 - .22 * ((v / (r * .36)) % 1 < .25), 0, .99), line=line, ink=INKC)
    for s in (-1, 1):
        l.fill(Ribbon(T([(-r * .5, s * r * 1.08), (r * .5, s * r * 1.08)]), r * .34).mask, P.CLOTH, .45, line=.5)


def _tile(l, c, r, rot, seed=0):
    """瓦や板きれ。"""
    T = lambda p: move(p, c, rot)
    l.fill(poly(T([(-r, -r * .5), (r, -r * .5), (r, r * .5), (-r, r * .5)])), P.WOOD, .4 + .12 * (seed % 4), line=.8, ink=INKC)
    l.fill(poly(T([(-r, -r * .5), (r, -r * .5), (r, -r * .1), (-r, -r * .1)])), P.WOOD, .8)


@icon('futon/senpuujin')
def senpuujin():
    ic = Icon(ink(SC, 34, (34, 26), 'swirl', power=1.1))
    ic.glow(oval((34, 26), 20, 20), '#2ab894', 16, .6)
    bk = Layer()
    for p, w, s in (([(62, 20), (50, 6), (30, 4), (16, 10)], 6, 5), ([(54, 36), (46, 27), (28, 25), (17, 30)], 5, 7), ([(40, 52), (36, 45), (26, 44), (20, 47)], 3.6, 9)):
        wind(bk, p, w, seed=s, line=.8, ink=INKC, tone=.34, lead=-1)
    ic.put(bk)
    l = Layer()
    dust(l, [(11, 59, 4.6), (19, 60, 5.4), (39, 61, 5.4), (30, 60, 5.4)], STORM, seed=4, bias=.10, ink=INKC)
    funnel(l, [(42, 9), (37, 22), (26, 35), (28, 47), (24, 60)], [19, 16, 11, 6.4, 1.8], k=.27, seed=3, ink=INKC, tone=.54, slope=6, pitch=8, shelf=.22, white=.78, top=False)
    l.outline(INKC, 1.3)
    ic.put(l)
    f = Layer()
    # 胴を取り巻いて回る帯
    wind(f, [(14, 9), (22, 20), (40, 23), (56, 16), (63, 7)], 6.4, seed=6, line=1., ink=INKC, tone=.76, lead=1)
    wind(f, [(12, 30), (19, 37), (33, 39), (47, 33), (54, 24)], 5.4, seed=5, line=1., ink=INKC, tone=.76, lead=1)
    wind(f, [(14, 47), (20, 51.6), (30, 52), (39, 47), (42, 41)], 4, seed=8, line=.9, ink=INKC, tone=.78, lead=1)
    ic.put(f)
    k = Layer()
    _lantern(k, (52, 43), 5.6, 28)
    _tile(k, (13.5, 22.5), 4.6, 34)
    _tile(k, (46, 55), 3.2, -28, 2)
    for x, y, a, L in ((7, 14, 50, 7), (58, 55, -30, 6), (8, 41, -30, 7), (44, 29, 12, 8), (30, 12, 10, 8), (58, 31, 70, 6)):
        leaf(k, (x, y), a, L, L * .48, YOUNG, line=.8, ink=INKC)
    k.rim('#ffffff', .4)
    ic.put(k)
    return ic


def _wagasa(l, c, R, rot=0, squash=.8, peak=(-.16, -.20), n=10, spin=0., torn=(3,)):
    """こちらへ背を向けた番傘。骨の間の紙がたわみ、蛇の目の白い輪がまわる。torn=破れた紙の番号。"""
    T = lambda p: move(p, c, rot)
    pk = (peak[0] * R, peak[1] * R)
    e = lambda a, k=1.: (pk[0] * (1 - k) + math.cos(a) * R * k, pk[1] * (1 - k) + math.sin(a) * R * squash * k)
    INKW = '#240616'
    for i in range(n):
        a0, a1 = (i + spin) / n * TAU, (i + 1 + spin) / n * TAU
        am = (a0 + a1) / 2
        v = e(am)
        w = T([v, (0, 0)])
        dr = (w[0][0] - w[1][0], w[0][1] - w[1][1])
        lit = np.clip(.52 + .30 * (-(dr[0] * .6 + dr[1] * .8) / R) + (.06 if i % 2 else -.06), .12, .9)
        z = .80 if i not in torn else .52
        tip = e(am, .90) if i not in torn else e(am + .1, .60)
        pn = poly([tuple(q) for q in T([pk, e(a0)])] + ([tuple(T([e(a0 + (am - a0) * .5, .93)])[0])] if i not in torn else [tuple(T([e(a0 + .16, .74)])[0])]) + [tuple(T([tip])[0])] + ([tuple(T([e(a1 - (a1 - am) * .5, .93)])[0])] if i not in torn else [tuple(T([e(a1 - .1, .82)])[0])]) + [tuple(T([e(a1)])[0])])
        l.fill(pn, P.RED, lit, line=1., ink=INKW)
        rg = poly(T([e(a0, .50), e(a0, .76), e(a1, .76), e(a1, .50)]))
        l.fill(rg * pn, P.WASHI, np.clip(lit + .24, .2, .99))
        l.fill(poly(T([e(a0, .17), e(a0, .24), e(a1, .24), e(a1, .17)])) * pn, P.WASHI, np.clip(lit + .24, .2, .99))
    for i in range(n):
        a = (i + spin) / n * TAU
        l.fill(Ribbon(T([pk, e(a, 1.03)]), [.8, 1.1]).mask, ramp(INKW), .5, thr=.42)
        l.fill(disc(T([e(a, 1.02)])[0], 1.05), P.GOLD, .75, line=.6, ink=INKW)
    p = T([pk])[0]
    l.fill(disc(p, R * .12), P.CLOTH, inflate(disc(p, R * .12), 2, .3) * .9, line=.8, ink=INKW)


@icon('futon/daitoppuu')
def daitoppuu():
    # 暴風が番傘を引きちぎって吹き飛ばす
    ic = Icon(ink(SC, 44, (30, 36), 'slash', -24, power=1.1))
    ic.glow(line([(0, 52), (30, 38), (64, 18)], 26), '#1f9c84', 16, .55)
    b = Layer()
    wind(b, [(-6, 30), (10, 24), (28, 14), (46, 9), (62, -6)], [6, 12, 13, 10, 3], seed=4, line=1., ink=INKC, tone=.40, across=5)
    wind(b, [(-6, 60), (14, 56), (34, 52), (54, 42), (70, 26)], [6, 12, 14, 13, 5], seed=8, line=1., ink=INKC, tone=.44, across=5)
    ic.put(b)
    u = Layer()
    h = Ribbon([(34, 32), (17, 49), (12, 54)], 2.8)
    u.fill(h.mask, BARE, np.clip(.60 + .3 * h.v, 0, .99), line=1., ink='#1a0814')
    u.fill(Ribbon([(16, 50), (9.6, 56.4)], 4.0).mask, P.CLOTH, .62, line=.9, ink='#1a0814')
    _wagasa(u, (38, 27.5), 21, -45 + 90, .78, peak=(.10, -.30), spin=.3, torn=(2,))
    u.rim('#ffe8d0', .5)
    u.outline('#12060e', 1.2)
    ic.put(u, shadow=.35)
    f = Layer()
    wind(f, [(-5, 44), (8, 39), (20, 40), (36, 48), (52, 48), (68, 38)], 8, seed=12, line=1., ink=INKC, tone=.74)
    wind(f, [(-4, 17), (6, 14), (16, 9), (26, -2)], 5, seed=14, line=.9, ink=INKC, tone=.7)
    f.outline(INKC)
    ic.put(f)
    k = Layer()
    k.fill(blob([(54, 9, 1), (59, 7), (62, 10, 1), (58, 12), (56, 14, 1)]), P.RED, .7, line=.8, ink='#1a0814')
    k.fill(blob([(47, 56, 1), (52, 54.4), (55, 58, 1), (50, 59)]), P.WASHI, .8, line=.8, ink='#1a0814')
    for x, y, a, L in ((10, 30, -30, 8), (60, 24, -50, 7), (24, 59, -16, 8), (35, 4, -30, 6)):
        leaf(k, (x, y), a, L, L * .48, YOUNG, line=.8, ink=INKC)
    ic.put(k)
    return ic


@icon('futon/ohougi')
def ohougi():
    ic = Icon(ink(SC, 54, (38, 26), 'slash', -45, power=1.1))
    pv = np.array([15.5, 50.5])
    R0, R1 = 15., 42.5
    A0, A1 = -101, 11
    n = 11
    PAP = ramp('#3a0a1c #6e1424 #a42428 #cc3e2e #e86848 #ffa078')
    ic.glow(poly([tuple(pv)] + arc(tuple(pv), 44, A0, A1, 30)), '#2ab894', 16, .7)
    w = Layer()
    wind(w, arc(tuple(pv), 46.5, -112, -30, 16), 6, seed=3, line=.9, ink=INKC, tone=.6)
    wind(w, arc(tuple(pv), 47.5, -50, 26, 16), 6.4, seed=5, line=.9, ink=INKC, tone=.7)
    ic.put(w)
    l = Layer()
    x, y = XX - pv[0], YY - pv[1]
    r = np.hypot(x, y)
    th = np.degrees(np.arctan2(y, x))
    k = (th - A0) / (A1 - A0) * n
    i = np.floor(k)
    fr = k - i
    inside = (th > A0) & (th < A1)
    edge = R1 + 1.3 * np.where(fr < .5, fr * 2, 2 - fr * 2)
    pap = (inside & (r > R0) & (r < edge)).astype(np.float32)
    # 骨(黒漆)
    for j in range(n + 1):
        a = math.radians(A0 + (A1 - A0) * j / n)
        e = pv + np.array([math.cos(a), math.sin(a)]) * (R0 + 3)
        l.fill(Ribbon([tuple(pv), tuple(e)], [1.8, 2.4]).mask, P.CLOTH, .5 + .3 * (j % 2), line=.7, ink='#0c060e')
    lit = .60 - .22 * (th - A0) / (A1 - A0)
    t = lit + np.where(fr < .5, .14, -.14) + .10 * (r - R0) / (R1 - R0)
    l.fill(pap, PAP, np.clip(t, .05, .97), line=1.1, ink='#16060e')
    # 金箔の波(青海波)を裾に
    G = np.zeros((N, N), bool)
    for row in range(3):
        rr = R0 + 3 + row * 4.0
        m_ = 9 + row * 2
        for j in range(-1, m_ + 1):
            a = math.radians(A0 + (A1 - A0) * (j + .5 * (row % 2)) / m_)
            c = pv + np.array([math.cos(a), math.sin(a)]) * rr
            d = np.hypot(XX - c[0], YY - c[1])
            half_ = (r > rr - .3)
            own = (d < 4.7) & half_
            G = np.where(own, (np.abs(d - 4.2) < .55) | (np.abs(d - 2.0) < .5), G)
    l.fill(pap * G, P.GOLD, np.clip(t + .16, .3, .97), thr=.42)
    # 白い月紋
    for a, rr, q in ((-82, 34.4, 5.3), (-45, 35.4, 6.3), (-8, 34.4, 5.3)):
        a = math.radians(a)
        c = pv + np.array([math.cos(a), math.sin(a)]) * rr
        m = disc(tuple(c), q)
        l.fill(m, ramp('#b8a494 #e6dccc #fffaf0 #ffffff'), np.clip(.70 + np.where(fr < .5, .12, -.26) , 0, .99), line=.7, ink='#5a1020')
        l.fill(both(m, cut(disc(tuple(c), q - 1.2), disc(tuple(c + [1.6, -1.2]), q - 1.2))), ramp('#c8b8a8'), .5, thr=.45)
    l.fill(pap * (r > edge - 1.9), P.GOLD, np.clip(t + .2, .4, .97), thr=.45)
    # 親骨
    for a, tn in ((A1, .34), (A0, .72)):
        a = math.radians(a)
        d = np.array([math.cos(a), math.sin(a)])
        q = Ribbon([tuple(pv - d * 4), tuple(pv + d * 22), tuple(pv + d * 43.4)], [4.2, 3.8, 3.4], cap=False)
        l.fill(q.mask, P.CLOTH, np.clip(tn - .2 * q.v, 0, .99), line=1., ink='#0c060e')
        for s in (13, 29, 42):
            l.fill(q.mask * (np.abs(q.s - s) < 1.0), P.GOLD, tn + .15)
    l.fill(disc(tuple(pv), 3.6), P.GOLD, inflate(disc(tuple(pv), 3.6), 2.6, .3) * .8 + .1, line=.9, ink='#16060e')
    # 房
    for p in ([(14, 52), (8, 56), (9, 63)], [(16, 53), (14, 59), (18, 64)]):
        l.fill(Ribbon(p, [1.6, 2.2, 3.2]).mask, P.RED, .66, line=.8, ink='#16060e')
    l.rim('#fff0c0', .5)
    l.outline('#0a0a10', 1.2)
    ic.put(l)
    f = Layer()
    wind(f, [(24, 62), (40, 60), (54, 50), (61, 36)], 5, seed=9, line=.9, ink=INKC, tone=.8)
    wind(f, [(3, 40), (3, 24), (9, 10), (20, 3)], 3.6, seed=10, line=.9, ink=INKC, tone=.75)
    ic.put(f)
    return ic


@icon('futon/hanafubuki')
def hanafubuki():
    # 花びらの銀河。芯は小さく速く、手前へ来るほど大きく鋭い
    ic = Icon(ink(SC, 64, (36, 27), 'swirl', power=.55))
    rng = np.random.default_rng(14)
    c = np.array([36., 27.])
    rot, sq = math.radians(-28), .80
    WP = ramp('#5a2450 #9a4878 #d87ea4 #f6b4cc #ffe4ee #ffffff')

    def at(a, r):
        x, y = math.cos(a) * r, math.sin(a) * r * sq
        # 手前(左下)ほど広がる
        k = 1 + .35 * max(0, (-x * .7 + y * .7) / 30)
        return c + np.array([x * math.cos(rot) - y * math.sin(rot), x * math.sin(rot) + y * math.cos(rot)]) * k
    ic.glow(disc(tuple(c), 6), '#d0407c', 26, .62)
    b = Layer()
    for k in range(3):
        for off, w in ((0, 6.4), (.42, 3.6)):
            t = np.linspace(0, 1, 18)
            p = [tuple(at(k * TAU / 3 + off + 3.7 * u ** .8, 2 + 34 * u)) for u in t]
            wind(b, p, [.6, w * .4, w * .7, w, w * 1.1, w * .8, .5], WP, seed=k * 5 + int(w), line=.8, ink='#240e28', tone=.40 if off == 0 else .56, across=3.4)
    ic.put(b)
    q = []
    for k in range(3):
        for i in range(15):
            u = (i + rng.uniform(0, .9)) / 15
            a = k * TAU / 3 + .18 + 3.7 * u ** .8 + rng.normal(0, .16)
            r = 4 + 29 * u + rng.normal(0, 1.6)
            p = at(a, r)
            d = at(a + .05, r + .6) - p
            q.append((p, math.degrees(math.atan2(d[1], d[0])) + rng.uniform(-38, 38), 2.8 + 6.8 * u * rng.uniform(.8, 1.2), rng.uniform(.36, .9)))
    q.sort(key=lambda v: v[2])
    g = Layer()
    for p, a, L, k in q:
        petal(g, tuple(p), a, L, max(L * k, 1.7), line=.8, ink='#3a1236')
    g.rim('#ffffff', .4)
    ic.put(g)
    f = Layer()
    for p, a, L, w in (((15, 46), 118, 19, 14.6), ((37.5, 55), 24, 15, 10.6), ((8.5, 25), -62, 13, 7), ((55, 45), -20, 12, 8.6), ((22, 9), 14, 9, 4.4)):
        petal(f, p, a, L, w, line=1., ink='#3a1236')
        r = math.radians(a)
        d = np.array([math.cos(r), math.sin(r)])
        for s in (-.18, 0, .18):
            e = np.array(p) - d * L * .4
            f.fill(Ribbon([tuple(e), tuple(e + d * L * .6 + np.array([-d[1], d[0]]) * s * w * 1.6)], [.4, .7, .3]).mask, P.SAKURA, .45, thr=.42)
    f.rim('#ffffff', .6)
    f.outline('#2a0c28')
    ic.put(f, shadow=.35)
    ic.glow(disc(tuple(c), 1.5), '#ffe8f0', 6, .7)
    ic.sparks([(57, 12, 1), (5, 41, 1), (52, 57, 1), (30, 40, 0)], '#ffffff', '#f49cb4')
    return ic


@icon('futon/shinkuuken')
def shinkuuken():
    ic = Icon(ink(SC, 74, (32, 32), 'burst', power=1.0))
    c = np.array([32., 32.])
    R = 12.5
    rng = np.random.default_rng(8)
    ic.glow(disc(tuple(c), 15), '#50e0c0', 22, .75)
    l = Layer()
    for i in range(17):
        a = math.radians(i / 17 * 360 + rng.uniform(-7, 7))
        r1 = rng.uniform(27, 36)
        w = rng.uniform(2.6, 5.4)
        p = []
        for u in np.linspace(0, 1, 7):
            r = r1 + (R + 1.5 - r1) * u
            b = a + .95 * u ** 1.6
            p.append(tuple(c + np.array([math.cos(b), math.sin(b)]) * r))
        q = Ribbon(p, [.4, w, w * .8, w * .5, .8])
        l.fill(q.mask, GALE, np.clip(.30 + .66 * q.u - .16 * q.v, 0, .99), line=.8, ink=INKC, thr=.42)
    ic.put(l)
    b = Layer()
    b.fill(disc(tuple(c), R + 2.6), GALE, .99, line=.6, ink='#2a9a88')
    b.fill(disc(tuple(c), R + 1.0), GALE, .62)
    b.fill(disc(tuple(c), R), ramp('#010506 #041014 #08242a #0f4348 #1c6c68'), np.clip(.16 + .75 * np.clip(np.hypot(XX - 30.5, YY - 30) / R - .45, 0, 1), 0, .99), line=.5, ink='#020608')
    # 屈折の弧
    b.fill(Ribbon(arc(tuple(c), R - 2.8, 190, 275, 20), [.4, 2.4, 2, .4]).mask, GALE, .95)
    b.fill(Ribbon(arc(tuple(c), R - 2.4, 20, 80, 20), [.4, 1.5, .4]).mask, GALE, .55)
    b.fill(disc((38.4, 25.4), .9), GALE, .95)
    ic.put(b)
    k = Layer()
    for x, y, r, s in ((54, 16, 3.4, 1), (10, 21, 3.0, 2), (47, 55, 3.2, 3), (13, 49, 2.6, 5)):
        chunk(k, (x, y), r, s, ROCKY, 6, line=.9, ink=INKC)
    for x, y, a, L in ((24, 8, 160, 7), (56, 38, -110, 7), (30, 57, -10, 6)):
        leaf(k, (x, y), a, L, L * .44, YOUNG, line=.8, ink=INKC)
    ic.put(k)
    return ic


@icon('futon/rasen_kazaguruma')
def rasen_kazaguruma():
    # 千代紙を折ったような四枚羽の風車が、斬撃の球をまとって回る
    ic = Icon(ink(SC, 84, (32, 32), 'swirl', power=1.3))
    c = np.array([32., 32.])
    ic.glow(disc(tuple(c), 20), '#40e0c8', 20, .85)
    PALE = ramp('#0c4a5a #1c8490 #48bcc0 #90e6de #d2fbf2 #ffffff')
    INN = ramp('#0a2444 #104470 #1a72a0 #34a4c0 #7cd8d8 #d8fbf4')
    b = Layer()
    for k in range(4):
        a = 20 + k * 90
        wind(b, arc(tuple(c), 28.5, a, a + 62, 18), 4.0, seed=k + 2, line=.7, ink=INKC, tone=.5)
    ic.put(b)
    pol = lambda r, a, r0: (c[0] + math.cos(math.radians(a + r0)) * r, c[1] + math.sin(math.radians(a + r0)) * r)
    l = Layer()
    for k in range(4):
        r0 = k * 90 - 62
        Q = lambda p: [(*pol(v[0], v[1], r0), *v[2:]) for v in p]
        lit = -(math.cos(math.radians(r0 + 20)) * .6 + math.sin(math.radians(r0 + 20)) * .75)
        # 羽: 腹が大きくふくらみ、先が鎌のように反る
        ba = blob(Q([(0, 0, 1), (9, 0), (17, -5), (25, -12), (30.5, -22, 1), (28, -2), (24.5, 16), (19, 33), (12, 48), (6, 60)]))
        x, y = XX - c[0], YY - c[1]
        r = np.hypot(x, y)
        th = (np.degrees(np.arctan2(y, x)) - r0 + 180) % 360 - 180
        l.fill(ba, INN, np.clip(.48 + .16 * lit - .010 * th + .008 * (r - 14), .08, .9), line=1.2, ink=INKC)
        # 千代紙の柄: 円弧の縞と点
        ptn = (np.abs((r / 4.6 + th * .012) % 1 - .5) < .13)
        l.fill(ba * ptn * (th > 4), INN, np.clip(.80 + .10 * lit, 0, .95), thr=.45)
        # 折り返した白い面
        fo = blob(Q([(0, 0, 1), (9, 0), (17, -5), (25, -12), (30.5, -22, 1), (24, 4), (17, 12), (9, 16)]))
        l.fill(fo, PALE, np.clip(.72 + .18 * lit - .012 * th, .2, .99), line=.8, ink=INKC)
        l.fill(Ribbon(Q([(3, 0), (9, 0), (17, -5), (25, -12), (30, -21)]), [.5, 1.4, 1.6, 1.2, .3]).mask, PALE, .99, thr=.42)
    l.fill(disc(tuple(c), 5.4), PALE, .55, line=1.1, ink=INKC)
    l.fill(disc(tuple(c), 3.8), PALE, .99)
    l.rim('#ffffff', .5)
    l.outline(INKC, 1.2)
    ic.put(l)
    # 無数の細い斬撃
    s = Layer()
    for a, o, L in ((-78, 21, 24), (12, 22, 24), (102, 21, 24), (192, 22, 24)):
        r = math.radians(a)
        d = np.array([math.cos(r), math.sin(r)])
        q = np.array([-d[1], d[0]])
        s.fill(Ribbon([tuple(c + d * o - q * L / 2), tuple(c + d * (o + .8)), tuple(c + d * o + q * L / 2)], [.3, 1.5, .3]).mask, PALE, .99, line=.5, ink='#1c8490', thr=.38)
    ic.put(s)
    ic.glow(disc(tuple(c), 3), '#c0fff0', 7, .8)
    ic.sparks([(8, 12, 1), (55, 9, 1), (57, 54, 1), (7, 52, 1)], '#ffffff', '#48bcc0')
    return ic


@icon('futon/tenshou_tatsumaki')
def tenshou_tatsumaki():
    # 遠景。嵐雲が渦を巻いて降り、里の上に天地をつなぐ柱が立つ
    TK = '#0a0c18'
    CL = ramp('#10131f #1c2434 #2c394c #435668 #687e88 #9cb0ac #dce6d4')
    TW = ramp('#1c2838 #34505c #5a8486 #8cb8ac #c0e0cc #eefae4 #ffffff')
    ic = Icon(ink(SC, 94, (32, 52), 'calm', rmp='#0b0f1c #141c2c #20303e #35484e #5e6656 #9c8350', power=1.1))
    ic.glow(oval((32, 55), 34, 7), '#ffb050', 13, .75)
    # 天を覆う雲
    t = Layer()
    smoke(t, [(32, 6, 11, -.16), (12, 7, 10, -.10), (53, 7, 10, -.16), (3, 17, 8, -.08), (62, 17, 8, -.18), (13, 18, 6.4, .0), (52, 18, 6.4, -.10)], CL, seed=9, ink=TK, bias=.02)
    ic.put(t)
    bolt(ic, [(jag((52, 19), (56, 53), 6, 5, 7), [2.8, .9])] + forks(jag((52, 19), (56, 53), 6, 5, 7), 2, 9, 3), P.GOLDEN, '#ffe080', 7, .5, halo=1.1)
    g = Layer()
    g.fill(blob([(-2, 56, 1), (8, 52), (18, 54.6), (32, 56), (46, 54.6), (56, 52.4), (66, 56, 1), (66, 66, 1), (-2, 66, 1)]), '#0a0c16 #141826 #20283a', .5, line=.8, ink='#04050a')

    def house(x, y, w, h, b=0.):
        g.fill(poly([(x - w * .32, y), (x + w * .32, y), (x + w * .32, y + 4), (x - w * .32, y + 4)]), '#4a2a24 #8a5030', .4, line=.7, ink='#0a0610')
        g.fill(disc((x, y + 1.8), 1.0), '#ffd070', .9, thr=.4)
        g.fill(blob([(x - w * .56, y + .8, 1), (x - w * .22, y - h * .5), (x - w * .12, y - h, 1), (x + w * .12, y - h, 1), (x + w * .22, y - h * .5), (x + w * .56, y + .8, 1)]), P.ROOF, np.clip(.62 + b - .05 * (XX - x) - .2 * (((XX - x) * .6) % 1.5 < .5), 0, .95), line=.9, ink='#0a0610')
    for v in ((7, 57, 11, 5), (56, 57, 12, 5), (16.5, 60, 11, 5), (47, 60.6, 12, 5.4)):
        house(*v)
    ic.put(g)
    l = Layer()
    funnel(l, [(34, -2), (34, 6), (32, 14), (27, 25), (28, 36), (36, 46), (32, 60)], [44, 27, 15.5, 9.6, 7.4, 6, 5], k=.26, seed=11, rmp=TW, ink=TK, tone=.62, slope=8, pitch=6.4, shelf=.24, fine=1.5, top=False, white=.72, contrast=.6, gap=.10)
    l.tint(grad((32, 22), (32, 2)), '#2a3a50', .85, 'mul')
    l.outline(TK, 1.2)
    ic.glow(l.hi, '#a8e0c8', 7, .35)
    ic.put(l)
    # 柱をめぐる瓦礫の環
    k = Layer()
    wind(k, arc((29, 33), 19, 12, 168, 24, ry=5.4, rot=-8), 3.0, TW, seed=5, line=.9, ink=TK, tone=.78, lead=1)
    wind(k, arc((34, 47), 14, 14, 166, 24, ry=4, rot=8), 2.6, TW, seed=6, line=.9, ink=TK, tone=.78, lead=1)
    dust(k, [(20, 60, 4.4), (43, 60, 4.4), (27, 59.6, 5), (36, 60, 5.4)], CL, seed=2, bias=.14, ink=TK)
    for x, y, r, s in ((47.5, 33, 2.9, 3), (15, 44, 2.4, 6), (42, 24, 2.0, 8), (52, 45, 2.0, 9)):
        chunk(k, (x, y), r, s, ROCKY, 6, line=.8, ink=TK, bias=.1)
    _tile(k, (10, 28), 2.8, 30, 1)
    T = lambda p: move(p, (14.5, 35.5), -26, .82)
    rf = blob(T([(-9, 4, 1), (-4, 0), (-2, -5, 1), (3, -5, 1), (5, 0), (9.6, 4, 1), (0, 5)]))
    k.fill(rf, P.RED, np.clip(.74 - .03 * (XX - 12) - .2 * (((XX + YY * .3) * .5) % 1.5 < .5), 0, .99), line=1., ink=TK)
    k.rim('#ffe8c0', .4)
    ic.put(k)
    return ic


@icon('futon/nagi')
def nagi():
    # 入道雲が、斜めの一線で二つにずれている。手前に、同じ高さで刈られた芒と、斬られた紅葉が一枚
    TK = '#0c1a24'
    CL = ramp('#2c4654 #54727e #86a2a8 #b8ccca #e2eae0 #fffaf0')
    ic = Icon(ink(SC, 31, (30, 26), 'calm', rmp='#081a22 #10303a #1e4a52 #37686a #5f8c84 #93b0a0', power=1.0))
    A = -13
    ca, sa = math.cos(math.radians(A)), math.sin(math.radians(A))
    c = np.array([31., 33.])
    d, q = np.array([ca, sa]), np.array([-sa, ca])
    up = lambda k: (((XX - c[0]) * q[0] + (YY - c[1]) * q[1]) < k).astype(np.float32)
    puffs = [(15, 41, 8), (24, 44, 8), (36, 43, 9), (47, 39, 8), (17, 32, 8), (30, 31, 11), (43, 30, 8), (23, 22, 8), (34, 20, 9), (28, 13, 6.5)]
    for half in (0, 1):
        o = (d * -5.0 + q * 3.4) if half == 0 else (d * 8.0 - q * 2.6)
        l = Layer()
        e = np.full(XX.shape, 9., np.float32)
        t = np.zeros(XX.shape, np.float32)
        for x, y, r in puffs:
            x, y = x + o[0], y + o[1]
            k = np.hypot(XX - x, YY - y) / r
            sh = .62 - .30 * ((XX - x) * .55 + (YY - y) * .85) / r + .16 * (1 - k)
            t = np.where(k < e, sh, t)
            e = np.minimum(e, k)
        m = (e < 1).astype(np.float32)
        side = up(o @ q)
        m = m * (side if half else 1 - side)
        n = streak_polar(np.arctan2(YY - 30, XX - 31), np.hypot(XX - 31, YY - 30) * .2, 5 + half, 9, .8)
        l.fill(m, CL, np.clip(t + (n - .5) * .16 + (.08 if half else -.20), .04, .99), line=1.1, ink=TK)
        if not half:   # 斬り口は白く冴える
            g = ((XX - c[0] - o[0]) * q[0] + (YY - c[1] - o[1]) * q[1])
            l.fill(m * (g < 2.6), CL, .99, thr=.4)
        l.outline(TK, 1.2)
        ic.put(l)
    # 一線
    s = Layer()
    s.fill(Ribbon([tuple(c - d * 36), tuple(c), tuple(c + d * 36)], [.4, 1.3, .4]).mask, '#ffffff', .99, thr=.4)
    ic.glow(s.hi, '#d8fff4', 5, .55)
    ic.put(s)
    # 刈られた芒: 上の端が一直線
    k = Layer()
    for i in range(17):
        x = 3 + i * 3.7
        lean = 3.2 * math.sin(i * 2.1)
        y1 = 52 + (x - 31) * sa * .5
        k.fill(Ribbon([(x, 68), (x + lean * .3, 60), (x + lean, y1)], [2.4, 2.2, 1.9]).mask, '#0c2226 #1c4240 #3a6650 #7a8e58 #c8b878', np.clip(.30 + (62 - YY) * .045, .05, .95), line=.7, ink='#061014')
    ic.put(k)
    # 紅葉
    for w, (x, y, an, r) in enumerate(((50, 45, 18, 11.0), )):
        T = lambda p: move(p, (x, y), an, r / 10)
        pts = []
        for i, L in zip(range(-3, 4), (5.4, 8.6, 10.4, 11.4, 10.4, 8.6, 5.4)):
            a = i * .62
            pts.append((math.sin(a) * L, -math.cos(a) * L, 1))
            if i < 3:
                pts.append((math.sin(a + .31) * 5.0, -math.cos(a + .31) * 5.0, 1))
        pts += [(1.2, 2.6, 1), (.8, 8, 1), (-.8, 8, 1), (-1.2, 2.6, 1)]
        lf = poly(T([p[:2] for p in pts]))
        z = Layer()
        z.fill(lf, '#4a0610 #8e1418 #cc2c1c #ee5a2a #ffa050 #ffe0a0', np.clip(.62 - .035 * (YY - y) - .03 * (XX - x), .1, .92), line=1.1, ink='#22040a')
        z.outline('#22040a', 1.)
        ic.put(z)
    return ic


@icon('futon/shirasagi')
def shirasagi():
    # 翼を上げきった一羽の大鷺を正面から。羽の一枚ずつが、小さな鷺の群れへほどけていく
    TK = '#0a1c28'
    W = ramp('#4c6c80 #7f9fae #b4cad0 #dfe9e6 #fdfcf4 #ffffff')
    ic = Icon(ink(SC, 37, (31, 29), 'calm', rmp='#071a26 #0f3242 #1d5260 #3a7480 #6aa0a4 #a8ccc8', power=1.0))
    back = Layer()
    for i, (x, y, r, an) in enumerate(((9, 9, 4.6, -20), (55, 8, 4.4, 24), (6, 26, 3.6, -30), (58, 27, 3.6, 30), (14, 47, 3.2, 10), (50, 49, 3.4, -8))):
        b = [(-1.5, -.55), (-.7, -.75), (0, -.1), (.7, -.75), (1.5, -.55), (.75, -.25), (.12, .45), (-.12, .45), (-.75, -.25)]
        back.fill(poly(move([(px * r, py * r) for px, py in b], (x, y), an, 1)), W, .72, line=.7, ink=TK)
    ic.put(back)
    for sg in (-1, 1):
        l = Layer()
        # 風切羽: 付け根から扇に
        for i in range(9):
            u = i / 8
            a = math.radians(-8 + 88 * u)
            L = 21 + 9 * math.sin(math.pi * (.25 + .62 * u))
            root = (32 + sg * (3 + 10 * u), 31 - 11 * u)
            tip = (root[0] + sg * math.sin(math.radians(118 - 84 * u)) * L, root[1] - math.cos(math.radians(118 - 84 * u)) * L)
            mid = ((root[0] + tip[0]) / 2 + sg * 1.5, (root[1] + tip[1]) / 2 + 1.5)
            t = np.clip(.86 - .30 * np.hypot(XX - root[0], YY - root[1]) / L + .12 * u, .05, .95)
            l.fill(Ribbon([root, mid, tip], [4.6, 5.6, 1.2]).mask, W, t, line=.8, ink='#2c4c5e')
        # 雨覆い
        l.fill(poly([(32 + sg * 2, 36), (32 + sg * 13, 25), (32 + sg * 17, 13), (32 + sg * 12, 14), (32 + sg * 3, 26)]), W, np.clip(.96 - .012 * (YY - 12), .5, .98), line=.7, ink='#5c7c8c')
        l.outline(TK, 1.2)
        ic.put(l)
    b = Layer()
    for sg in (-1, 1):
        b.fill(Ribbon([(32 + sg * 1.6, 49), (32 + sg * 2.0, 60)], [1.5, 1.1]).mask, '#101c22 #2c3a3c', .6, line=.4, ink=TK)
    b.fill(blob([(28, 27), (27, 36), (28.6, 45), (32, 52), (35.4, 45), (37, 36), (36, 27)]), W, np.clip(.98 - .035 * abs(XX - 31) - .012 * (YY - 28), .2, .99), line=.8, ink='#5c7c8c')
    b.fill(Ribbon([(32, 32), (34.4, 27), (30.4, 22.6), (31.6, 17.6)], [5.6, 4.6, 3.8, 4.4]).mask, W, np.clip(.95 - .06 * (XX - 31), .4, .99), line=.8, ink='#5c7c8c')
    b.fill(poly([(29.6, 18.2), (33.8, 18.4), (32.4, 26.5), (31.4, 28.4), (30.8, 26)]), '#7a4a08 #d08a1c #ffcc4a', np.clip(.8 - .05 * (YY - 19), .2, .9), line=.8, ink='#2a1604')
    b.fill(disc((30.4, 17.6), .9), '#0a0c10', .5)
    b.fill(disc((33.2, 17.6), .9), '#0a0c10', .5)
    b.outline(TK, 1.2)
    ic.put(b)
    return ic


@icon('futon/mienu_rikishi')
def mienu_rikishi():
    # 草原に、深く沈んだ大きな裸足の跡。踏んだ者の姿は無く、葉だけが上を舞う
    TK = '#0a160e'
    ic = Icon(ink(SC, 43, (32, 32), 'calm', rmp='#0c2416 #1a4426 #336a34 #5a9044 #8cb65a #c8dc8c', power=1.0))
    g = Layer()
    G = '#0e2a18 #24542a #4a8038 #82ae4c #c0d878 #ecf4b8'
    # 踏みの勢いで、まわりの草が外へ伏せる
    for ring, (r0, r1, n, w) in enumerate(((17, 30, 30, 4.4), (14, 25, 24, 4.0))):
        for i in range(n):
            a = (i + .5 * ring) / n * TAU + .06 * math.sin(i * 5)
            k = 1 + .14 * math.sin(i * 3.7)
            f = lambda r, o=0: (32 + math.sin(a + o) * r * .82 * k, 33 - math.cos(a + o) * r * k)
            g.fill(Ribbon([f(r0), f((r0 + r1) / 2, .05), f(r1, .16)], [w, w * .8, .5]).mask, G, np.clip(.35 + .02 * (np.hypot(XX - 32, YY - 33) - r0) + .10 * math.sin(i * 2.3) + .12 * ring, .05, .95), line=.6, ink='#0c2212')
    ic.put(g)
    f = Layer()
    E = '#120a06 #26160c #40281a #6a4a2c #9c7748 #d8b67c'
    sole = blob([(22.6, 30), (21.6, 23.5), (26.4, 19.8), (34, 18.0), (41.8, 22), (42.4, 30), (38.4, 38), (38.6, 48), (35, 55), (29, 55.4), (25.6, 49), (26.6, 39)])
    toes = [disc((22.6, 12.0), 4.4), disc((31.2, 8.6), 3.1), disc((38.0, 9.8), 2.8), disc((43.6, 13.4), 2.5), disc((47.6, 18.6), 2.2)]
    m = sole
    for t in toes:
        m = np.maximum(m, t)
    f.fill(m, E, np.clip(.10 + .007 * (YY - 8) + .008 * (XX - 20), .05, .5), line=0)
    # 縁: 右下だけが光を拾い、左上は影に沈む
    sh = np.roll(np.roll(m, -2, 0), -2, 1)
    f.fill(m * (1 - sh), E, .97, thr=.4)
    sh = np.roll(np.roll(m, 2, 0), 2, 1)
    f.fill(m * (1 - sh), E, .02, thr=.4)
    f.outline('#1a0e06', 1.3)
    ic.put(f)
    for x, y, an, r, c in ((52, 10, 40, 1.1, '#5a1c08 #b04a18 #f08a30 #ffd080'), (9, 45, -50, 1.0, '#4a3408 #a8801c #ecc840 #fff0a0'), (49, 48, 110, 1.15, '#5a1c08 #b04a18 #f08a30 #ffd080'), (11, 15, 20, .8, '#4a3408 #a8801c #ecc840 #fff0a0')):
        z = Layer()
        lf = poly(move([(0, -8), (3.6, -2.6), (3.0, 3), (0, 6.4), (-3.0, 3), (-3.6, -2.6)], (x, y), an, r))
        z.fill(lf, c, np.clip(.62 - .05 * (YY - y) - .05 * (XX - x), .1, .95), line=.9, ink='#200a04')
        z.fill(Ribbon(move([(0, -6), (0, 9)], (x, y), an, r), [.7, 1.1]).mask, '#ffe8b0', .9)
        z.outline(TK, 1.1)
        ic.put(z)
    return ic


def move_ring(c, rx, ry, hole, an):
    """傾いた楕円の面。hole を渡すと、その幅だけの輪"""
    a = math.radians(an)
    x, y = (XX - c[0]) * math.cos(a) + (YY - c[1]) * math.sin(a), -(XX - c[0]) * math.sin(a) + (YY - c[1]) * math.cos(a)
    m = ((x / rx) ** 2 + (y / ry) ** 2 <= 1).astype(np.float32)
    if hole is None:
        return m
    return m * (1 - ((x / (rx - 2.4 * hole)) ** 2 + (y / (ry - 2.4 * hole)) ** 2 <= 1).astype(np.float32))


@icon('futon/koinobori')
def koinobori():
    # 口を大きく開けた緋鯉が、くねって手前へ泳ぐ。鱗は白い縁の三日月を重ねる
    TK = '#0c1420'
    ic = Icon(ink(SC, 53, (32, 30), 'calm', rmp='#0e2a48 #1c4a72 #2f709c #5a9cbc #98c8d4 #d8f0ee', power=1.0))
    R = ramp('#5a0c10 #a01c18 #d83a22 #f06a38 #ffa868 #ffe4bc')
    path = [(18, 40), (26, 33), (36, 33), (43, 27), (47, 19), (51, 14)]
    b = Layer()
    # 尾
    b.fill(poly([(47.5, 17), (48, 8), (53, 1), (55.4, 9.4), (63.4, 11), (58, 17), (52, 19)]), R, np.clip(.45 + .05 * (12 - YY) + .02 * (XX - 50), .1, .95), line=1.0, ink='#3a060a')
    body = Ribbon(path, [25, 24, 19, 14, 9, 7])
    b.fill(body.mask, R, np.clip(.62 - .022 * (YY - 26) - .010 * (XX - 30), .08, .9), line=1.1, ink='#3a060a')
    b.outline(TK, 1.2)
    ic.put(b)
    # 鱗
    w = Layer()
    for (x, y, r, an) in ((33, 27, 5.2, 30), (33.5, 36.5, 5.2, 0), (39, 32, 4.8, -10), (40, 23.5, 4.4, 40), (45, 27.5, 4.0, -30), (45, 18.5, 3.4, 60), (49.5, 20.5, 2.8, -40)):
        m = disc((x, y), r) * (1 - disc((x - 1.9 * math.cos(math.radians(an * .3)), y + 1.2), r - .3)) * body.mask
        w.fill(m, '#ffeccc #fffaf0', .8, line=0)
    ic.put(w)
    # 頭と口の輪
    h = Layer()
    h.fill(blob([(21, 25), (27, 30), (28, 41), (23, 52), (12, 51), (6, 40), (10, 28)]), R, np.clip(.72 - .018 * (YY - 28) - .012 * (XX - 10), .2, .95), line=1.1, ink='#3a060a')
    h.fill(move_ring((15.2, 40.4), 10.6, 12.6, 1.0, -14), '#c89a48 #ffe8a8 #fff8dc', np.clip(.9 - .03 * (YY - 30), .2, .95), line=.8, ink='#3a1c06')
    h.fill(move_ring((15.0, 40.6), 8.4, 10.4, None, -14), '#1a0408 #4a0a10 #7a1a18', np.clip(.15 + .035 * (YY - 32), .05, .9), line=0)
    h.fill(disc((26.4, 27.0), 5.0), '#fffaf0', .9, line=.9, ink=TK)
    h.fill(disc((26.0, 27.2), 3.2), '#e8b23a #ffd870', .7)
    h.fill(disc((25.6, 27.4), 2.2), '#0a0a12', .5)
    h.fill(disc((24.8, 26.4), .8), '#ffffff', .9)
    h.outline(TK, 1.2)
    ic.put(h)
    return ic


@icon('futon/kazamari')
def kazamari():
    # 腰を革紐で締めた鞠。まわりを風の筋が巻き、下から足袋の足が蹴り上げる
    TK = '#101a18'
    ic = Icon(ink(SC, 57, (38, 24), 'calm', rmp='#16301f #2c5a34 #4f8a48 #86b45e #c0d88a #eef4c8', power=1.0))
    R = ramp('#40585e #6d8a8c #a2b8b4 #d2dcd0 #f2f2e4 #fffef8')
    # 蹴りの払い
    k = Layer()
    k.fill(Ribbon([(5, 27), (10, 44), (24, 55), (42, 55), (57, 44)], [1, 6, 9, 7, 1]).mask, ramp('#1c3434 #3a6a66 #7ab0a2 #cfe8d2 #f8fff0'), np.clip(.2 + .035 * (YY - 34), .1, .95), line=.8, ink=TK)
    ic.put(k)
    c = (37, 24)
    b = Layer()
    # 二つのふくらみ
    for dx, dy in ((-3.2, -7.0), (3.2, 7.0)):
        m = disc((c[0] + dx, c[1] + dy), 14.8)
        b.fill(m, R, np.clip(.70 - .021 * (YY - c[1]) - .012 * (XX - c[0]), .10, .97), line=1.1, ink='#22343a')
    b.outline(TK, 1.3)
    ic.put(b)
    # 巻いている風の筋
    w = Layer()
    for pts, wd in (([(24, 17), (31, 8), (42, 5)], 2.0), ([(27, 21), (35, 13), (46, 10)], 1.8), ([(30, 35), (41, 33), (51, 26)], 1.9), ([(34, 41), (44, 39), (52, 32)], 1.8), ([(22, 21), (24, 13), (30, 6)], 1.3)):
        w.fill(Ribbon(pts, [.4, wd, .4]).mask, '#6c9088 #86a8a0', .5, line=0)
    ic.put(w)
    # 革紐と綴じ。鞠の丸みに沿って、くびれの中へ沈む
    tama = np.maximum(disc((c[0] - 3.2, c[1] - 7.0), 14.0), disc((c[0] + 3.2, c[1] + 7.0), 14.0))
    h = Layer()
    h.fill(Ribbon([(20, 28.4), (28, 30.4), (39, 27.2), (47, 21.4), (53, 14.6)], [3.6, 4.0, 4.0, 4.0, 3.6]).mask * tama, '#4a2a10 #7a4a1c #b07830 #d8a452', np.clip(.72 - .05 * (YY - 24), .15, .9), line=.9, ink='#2a1806')
    ic.put(h)
    t = Layer()
    for x, y, q in ((25.6, 29.8, -8), (30.4, 29.8, 6), (35.4, 28.4, 18), (40.2, 26.0, 28), (44.6, 23.0, 36), (48.4, 19.6, 42)):
        an = math.radians(q)
        dx, dy = 3.9 * math.sin(an), 3.9 * math.cos(an)
        t.fill(Ribbon([(x - dx, y - dy), (x + dx, y + dy)], [1.5, 1.5]).mask * tama, '#fffdf2', .9, line=0)
    ic.put(t)
    # 足袋の足
    a = Layer()
    a.fill(poly([(0, 47), (0, 64), (9, 64), (17, 54), (11, 45)]), '#2a3a5a #46608a #7090b4', np.clip(.3 + .03 * (60 - YY), .1, .9), line=1.0, ink=TK)
    a.fill(poly([(9, 45.4), (15.6, 55), (18.6, 52.4), (12.4, 42.6)]), '#8c1c1c #c83a2a #f07048', .6, line=.9, ink=TK)
    a.fill(blob([(12.6, 43.4), (18, 37.6), (25.6, 38.6), (28.4, 42.4), (24.4, 46.6), (18.4, 52.6)]), '#8c98a0 #ccd4d4 #fafaf4', np.clip(.95 - .05 * (YY - 38), .2, .95), line=1.0, ink=TK)
    a.outline(TK, 1.2)
    ic.put(a)
    return ic


@icon('futon/fuurin')
def fuurin():
    # 金魚の風鈴。短冊が帯になって斜めに走る
    TK = '#0e1a26'
    ic = Icon(ink(SC, 61, (24, 24), 'calm', rmp='#0c2440 #154a6e #2a7a98 #56a8b6 #9cd4cc #e4f6e4', power=1.0))
    c, r = (25, 24), 17.0
    # 短冊: 口の下から右へ走り、先が刃になる
    t = Layer()
    path = [(25, 40), (26, 48), (35, 53), (47, 49), (60, 37)]
    m = Ribbon(path, [6.5, 7.0, 7.6, 6.0, .6]).mask
    t.fill(m, '#a89c80 #dccfae #f7efd8 #fffdf4', np.clip(.95 - .05 * np.abs(YY - 47), .2, .95), line=1.0, ink=TK)
    t.fill(m * (YY < 44) * (XX < 33), '#a02018 #d8402c #f47a50', .6, line=0)
    t.fill(Ribbon([(33, 51.4), (40, 50.6), (47, 47.4)], [1.4, 2.2, .6]).mask, '#1a1c26', .3, line=0)
    t.outline(TK, 1.2)
    ic.put(t)
    # 吊り糸
    h = Layer()
    h.fill(Ribbon([(25, 0), (25, 8)], [1.6, 1.6]).mask, '#d8c8a0 #fff4d4', .7, line=.8, ink=TK)
    ic.put(h)
    # 硝子
    kuchi = np.clip((37.0 + .5 * np.sin(XX * 1.7)) - YY, 0, 1)
    g = Layer()
    m = disc(c, r) * kuchi
    g.fill(m, '#2f7486 #64a8b0 #a4d6d2 #d8f2ea #f6fffa', np.clip(.40 + .030 * np.abs(XX - c[0]) + .012 * (c[1] - YY), .05, .95), line=1.2, ink=TK)
    g.outline(TK, 1.2)
    ic.put(g)
    # 金魚
    k = Layer()
    k.fill(poly([(28, 25), (39, 15), (37, 24), (40.6, 31.6), (31, 29)]), '#d86038 #f69a6c #ffd0a8', .6, line=.8, ink='#5a1008')
    k.fill(poly([(20, 21), (25, 15), (30, 19), (29, 23)]), '#c83820 #f07040', .5, line=.8, ink='#5a1008')
    k.fill(blob([(11.6, 25.4), (15, 20.6), (22, 19.4), (30, 23.4), (31, 27.6), (24, 31.4), (16, 30.8)]), '#8c1410 #c82a1c #ea4c2c #ff9468', np.clip(.75 - .06 * (YY - 22), .1, .95), line=.9, ink='#5a1008')
    k.fill(disc((16.2, 24.4), 2.5), '#fffaf0', .9, line=0)
    k.fill(disc((15.8, 24.5), 1.4), '#12121c', .3, line=0)
    k.fill(m * (1 - disc((c[0], c[1] - 60), 72.5)) * (np.abs(YY - 34.6 - .8 * np.sin(XX * .9)) < .8), '#2458a8', .5, line=0)
    ic.put(k)
    # 映り込みと口の縁
    w = Layer()
    w.fill(move_ring((c[0], c[1]), 14.6, 14.6, 1.05, 0) * (XX < 21) * (YY < 21) * (XX + YY > 24), '#ffffff', .9, line=0)
    w.fill(disc((36.4, 14.6), 1.7), '#ffffff', .9, line=0)
    w.fill(disc(c, r) * kuchi * np.clip(YY - 35.2, 0, 1), '#f4fffa', .9, line=0)
    ic.put(w)
    return ic
