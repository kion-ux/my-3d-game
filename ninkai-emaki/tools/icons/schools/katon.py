"""火遁の10枚。暗い臙脂の地に、朱→橙→黄→白熱の炎。冷たい差し色は種火の青と煙の灰だけ。"""
from nkicon import *

SC = 'katon'


@icon('katon/hibana')
def hibana():
    # 指先から扇に散る線香花火の枝
    ic = Icon(ink(SC, 4, (38, 26), 'burst', power=1.1))
    tip = (25, 39)
    rng = np.random.default_rng(12)
    rays = []
    ends = []
    for i, a in enumerate(np.linspace(-98, 8, 8)):
        L = [23, 31, 27, 36, 31, 37, 27, 24][i]
        r = math.radians(a)
        d = np.array([math.cos(r), math.sin(r)])
        q = np.array([-d[1], d[0]])
        c = np.array(tip, float)
        e = c + d * L + np.array([0, L * .09])
        rays.append(([tuple(c + d * 6), tuple(c + d * L * .6 - q * 1.4), tuple(e)], 2.5))
        ends.append((e, a))
    ic.glow(disc((40, 24), 13), '#ff5a14', 22, .55)
    m = np.zeros((N, N), np.float32)
    l = Layer()
    for p, w in rays:
        r = Ribbon(p, [w * .7, w, .8])
        m = union(m, r.mask)
        l.fill(r.mask, P.FIRE, .55 + .42 * (1 - np.abs(r.v)), line=.7, ink='#5a0c16', thr=.42)
    for k, (e, a) in enumerate(ends):
        big = k % 2 == 1
        n = 8 if big else 6
        R = 7.2 if big else 4.6
        for j in range(n):
            b = math.radians(a + 360 / n * j + 12)
            v = np.array([math.cos(b), math.sin(b)])
            rr = R * (1 if j % 2 == 0 else .72)
            l.fill(Ribbon([tuple(e + v * 1), tuple(e + v * rr)], [1.5, .7]).mask, P.FIRE, .74, thr=.36)
        l.fill(disc(e, 2.0 if big else 1.4), P.FIRE, .99, line=.6, ink='#ff8520')
    ic.glow(union(*[disc(e, 3) for e, _ in ends]), '#ff8a20', 7, .55)
    ic.put(l)
    embers(ic, tip, 38, 16, -46, 62, 5, rmin=.55)
    h = Layer()
    hand(h, 'seal', (6, 60), 42, .92, view='palm')
    h.tint(disc((29, 36), 9), '#ff7a28', .55, 'screen')
    h.rim('#ffca80', .55)
    h.outline(P.EDGE[SC])
    ic.put(h)
    flare(ic, (28.5, 34.5), 5.6, P.FIRE, 8, 3, 20, '#ff9030', .55)
    return ic


def _swallow(l, at, ang, s, rmp=P.FIRE, beat=0.):
    """上から見た燕: 鎌形の翼と二股の尾。ang=進む向き。"""
    T = lambda p: move(p, at, ang, s)
    for sg in (1, -1):
        R = Ribbon(T([(-6, 1.4 * sg), (-15, 3.4 * sg), (-24, 8.5 * sg), (-31, 11 * sg)]), [4 * s, 4.4 * s, 3 * s, .4])
        l.fill(R.mask, rmp, np.clip(.62 - .4 * R.u + .3 * (1 - np.abs(R.v)), 0, .99), line=.8, ink='#5a0c16')
    for sg in (1, -1):
        w = [(6, 1.5 * sg, 1), (5, 9 * sg), (-1, 18 * sg), (-13, (28 + beat * sg) * sg, 1), (-8, 17 * sg), (-6.4, 9 * sg), (-6, 2 * sg, 1)]
        m = blob(T(w))
        d = np.sqrt((XX - at[0]) ** 2 + (YY - at[1]) ** 2) / (30 * s)
        t = inflate(m, 3.4 * s, .4) * .36 + .62 - .52 * d
        l.fill(m, rmp, np.clip(t, .05, .99), line=.8, ink='#5a0c16')
        for k in (.35, .55, .75):
            a, b = (2 - k * 9, (4 + k * 20) * sg), (-9 - k * 3, (3 + k * 21) * sg)
            l.fill(both(m, Ribbon(T([a, b]), .7).mask), rmp, .28, thr=.45)
    body = blob(T([(13.5, 0, 1), (9.6, 2.8), (4, 3.9), (-4, 3), (-9, 0), (-4, -3), (4, -3.9), (9.6, -2.8)]))
    l.fill(body, rmp, np.clip(inflate(body, 3 * s, .3) * .4 + .58, 0, .99), line=.7, ink='#a8201c')
    l.fill(blob(T([(8, 0), (3, 1.7), (-4, 1), (-7, 0), (-4, -1), (3, -1.7)])), rmp, .99)
    hd = blob(T([(18, 0, 1), (14, 1.3), (12.6, 3.2), (9, 3.6), (7, 0), (9, -3.6), (12.6, -3.2), (14, -1.3)]))
    l.fill(hd, rmp, np.clip(inflate(hd, 2.6 * s, .3) * .5 + .34, 0, .99), line=.7, ink='#a8201c')
    for sg in (1, -1):
        l.fill(disc(T([(11.4, 2.1 * sg)])[0], .75 * s), ramp('#3a0a16'), .5, thr=.4)
    return T([(10, 0)])[0]


@icon('katon/hitsubame')
def hitsubame():
    ic = Icon(ink(SC, 11, (36, 34), 'slash', 40))
    # 二股リボンの軌跡
    for p, w, s in (([(4, 6), (12, 9), (22, 18), (33, 30)], 5, 1), ([(2, 22), (10, 20), (20, 24), (31, 32)], 4, 2)):
        swoosh(ic, p[::-1], [w, w, 1], P.EMBER, s, .7, .5)
    sm = Layer()
    _swallow(sm, (49, 14), 34, .42, P.FIRE)
    _swallow(sm, (15, 49), 52, .40, P.FIRE)
    sm.outline('#3a0a16')
    ic.glow(sm.hi, '#ff4a14', 6, .5)
    ic.put(sm)
    l = Layer()
    _swallow(l, (39, 38), 42, 1.0)
    ic.glow(l.hi, '#ff4a10', 12, .75)
    l.outline('#3a0a16')
    ic.put(l)
    embers(ic, (36, 32), 34, 15, -135, 60, 8)
    return ic


@icon('katon/guren_ohdama')
def guren_ohdama():
    ic = Icon(ink(SC, 21, (42, 22), 'slash', 32, power=1.1))
    c, R = (40, 24), 19.5
    ic.glow(disc(c, R), '#ff3a0c', 20, .9)
    l = Layer()
    # 転がる向き(右上)の逆へ、炎が剥がれてなびく
    t = []
    for a, k, w in ((52, 9, 9), (80, 17, 11), (104, 27, 12), (126, 24, 9), (146, 36, 13), (170, 27, 10), (190, 33, 12), (212, 20, 10), (238, 14, 9)):
        r = math.radians(a)
        o = np.array([math.cos(r), math.sin(r)])
        p0 = np.array(c) + o * R * .80
        d = np.array([-.80, .60])
        v = o * .5 + d * .7
        v = v / np.linalg.norm(v)
        q = np.array([-v[1], v[0]])
        t.append(([tuple(p0), tuple(p0 + o * 4 + v * k * .25), tuple(p0 + o * 3 + v * k * .65 + q * 2), tuple(p0 + v * k - q * 2.4)], w))
    flame(l, t, seed=3, gain=.80, line=.8, amp=1.8, cell=8, cool=.55)
    b = warp(disc(c, R), 1.6, 6, 2)
    hx, hy = c[0] - 3.5, c[1] - 3
    rr = np.clip(np.sqrt((XX - c[0]) ** 2 + (YY - c[1]) ** 2) / R, 0, 1)
    er = np.sqrt((XX - hx) ** 2 + (YY - hy) ** 2) / R
    l.fill(b, P.FIRE, np.clip(1.06 - er * .78 - rr ** 5 * .12 + (noise(7, 5, 2) - .5) * .2, .2, .99), line=.6, ink='#8c1420')
    # 表面を巻いて流れる炎の帯(明)と黒煙の筋(暗)を、芯のまわりへ三日月で置く
    for rad, a0, a1, w, t in ((15.6, 40, 175, 5.6, .30), (16.4, 200, 300, 4.6, .42), (11.4, 285, 415, 5, .46), (12.4, 95, 200, 4, .72), (16, 318, 372, 4, .70),
                              (8.4, 30, 140, 3.6, .58), (12, 215, 280, 3.2, .92), (17.4, 90, 140, 2.4, .62)):
        p = arc((hx + (c[0] - hx) * rad / R, hy + (c[1] - hy) * rad / R), rad, a0, a1, 24)
        r = Ribbon(p, lambda u, w=w: max(w * math.sin(min(max(u, .03), .97) * math.pi) ** .8, .4))
        l.fill(warp(r.mask, 1.0, 5, int(rad)) * b, P.FIRE, np.clip(t - .10 * r.v, .1, .99))
    for rad, a0, a1, w in ((17.2, 20, 88, 3.6), (13.6, 130, 190, 2.8), (17.6, 235, 275, 2.6), (9.6, 335, 392, 2.2)):
        p = arc((hx + (c[0] - hx) * rad / R, hy + (c[1] - hy) * rad / R), rad, a0, a1, 24)
        r = Ribbon(p, lambda u, w=w: max(w * math.sin(min(max(u, .03), .97) * math.pi), .3))
        l.fill(warp(r.mask, 1.0, 5, int(rad)) * b, ramp('#3a0a18 #641020 #8c1a20'), .3 + .5 * (r.v < 0), thr=.45)
    e = cut(b, shift(b, 1.3, 1.5))
    l.fill(e, P.FIRE, .86)
    l.outline('#30081a')
    ic.put(l)
    embers(ic, c, 36, 14, 145, 60, 3, rmin=.7)
    # 大きさの物差し: 手前で吐く忍び
    ic.dark(poly([(0, 61), (64, 60), (64, 64), (0, 64)]), .8)
    n = Layer()
    ninja(n, 'breath', (12.5, 47.5), .82, bias=.0, rmp=P.CLOTH)
    n.rim('#ff9040', .35)
    n.outline('#12060e')
    ic.put(n)
    return ic


@icon('katon/kaijinbaku')
def kaijinbaku():
    ASH = ramp('#201620 #382a32 #564850 #7c6e6e #a69a92 #d2c8ba')
    ic = Icon(ink(SC, 31, (32, 34), 'burst', power=.9, rmp='#0e090e #1a1118 #2c1a20 #45282a #633830 #86503a'))
    # 灰の雲(左上に高く湧き、右へ流れる)
    l = Layer()
    smoke(l, [(50, 17, 9, -.05), (22, 13, 11), (36, 11, 9), (55, 29, 9, -.05), (9, 25, 9.5), (9, 41, 8.5, -.06), (54, 45, 9, -.1)], ASH, seed=4, ink='#1a1018')
    ic.put(l)
    # 雲の内側から裂けて噴く爆炎
    ic.glow(disc((33, 35), 12), '#ff4a10', 22, .95)
    f = Layer()
    f.fill(warp(burst((33, 35), 13, 25, 9, 5, -8, .30, .5), 2.0, 7, 3), P.FIRE, np.clip(.14 + .86 * radial((33, 35), 25), 0, .99), line=.9, ink='#4a0c18')
    f.fill(warp(burst((33, 35), 8, 16, 9, 8, 12, .25, .5), 1.4, 5, 5), P.FIRE, np.clip(.52 + .7 * radial((33, 35), 17), 0, .99))
    f.fill(warp(disc((32.4, 34.4), 5.8), 1.2, 5, 6), P.FIRE, .99)
    ic.put(f)
    g = Layer()
    smoke(g, [(24, 57, 8), (41, 58, 8.5), (12, 51, 8.6), (55, 55, 7), (17, 30, 5.4), (47, 20, 5.6)], ASH, seed=14, bias=-.04, ink='#1a1018')
    # 炎に照らされる内側のふち
    g.tint(both(disc((33, 35), 22), g.hi), '#ff5a18', .55, 'screen')
    ic.put(g)
    rng = np.random.default_rng(7)
    ic.sparks([(33 + math.cos(a) * d, 35 + math.sin(a) * d, k) for a, d, k in zip(rng.uniform(0, 6.28, 22), rng.uniform(16, 30, 22), rng.choice([0, 1, 1, 2], 22))], '#fff0a0', '#ff4a18')
    return ic


@icon('katon/shakunetsu_ibuki')
def shakunetsu_ibuki():
    ic = Icon(ink(SC, 41, (44, 38), 'slash', 28))
    m0 = (23.5, 29.5)
    tg = []
    rng = np.random.default_rng(3)
    for i, a in enumerate(np.linspace(-13, 58, 9)):
        L = 47 - abs(i - 4) * 2.2
        r = math.radians(a)
        d = np.array([math.cos(r), math.sin(r)])
        q = np.array([-d[1], d[0]])
        c = np.array(m0)
        k = rng.uniform(-3, 3)
        tg.append(([tuple(c), tuple(c + d * L * .35), tuple(c + d * L * .72 + q * k), tuple(c + d * L - q * k)], 14))
    ic.glow(poly([(24, 29), (62, 14), (64, 62), (36, 62)]), '#ff4a10', 14, .85)
    l = Layer()
    r = Ribbon([m0, (31, 33.5), (42, 39.5), (57, 47)], [3, 16, 33, 40], cap=False)
    turb = noise(11, 17, 3)
    f = np.clip(1.12 - np.abs(r.v) ** 1.8 * .75 - r.u * .55 + (turb - .5) * (.25 + 1.2 * r.u), 0, 1) * r.mask * (r.u < .97)
    flame(l, tg, seed=7, amp=2.2, cell=9, cool=.66, gain=.9, line=.9, cutoff=.08)
    m = warp((f > .10).astype(np.float32), 2.2, 9, 7)
    l.fill(m, P.FIRE, np.clip(.16 + f * .84, 0, .99))
    for k, (p, w) in enumerate(tg[1::2]):
        flame(l, [(p, 9)], seed=k, amp=1.8, cool=.62, gain=1.08)
    # 根元の細い青白い炎
    flame(l, [([m0, (30, 32.4), (37, 36), (45, 41)], 8.4), ([m0, (31, 30), (38, 31), (44, 32)], 5), ([m0, (28, 34.6), (33, 41), (36, 47)], 5)], P.BLUEFIRE, seed=9, amp=.8, cool=.5, gain=1.25)
    ic.put(l)
    # 先の黒煙
    s = Layer()
    smoke(s, [(60, 58, 5.5), (52, 61, 4.5)], seed=3, bias=-.12)
    s.tint(disc((48, 48), 16), '#ff5a18', .5, 'screen')
    ic.put(s)
    embers(ic, (40, 38), 26, 12, 25, 50, 5)
    # 覆面を下ろした忍びの横顔
    h = Layer()
    for p, w in (([(6, 15), (0, 12), (-8, 17)], 5), ([(6, 19), (0, 20), (-6, 27)], 4.4)):
        R = Ribbon(p, [w, w * .9, 2])
        h.fill(R.mask, P.NAVY, .6 - .3 * R.v, line=.7)
    face = blob([(6, 14), (12, 7.6), (18, 7.4), (22.4, 12, 1), (23.2, 16), (25.8, 21.6, 1), (23.6, 23.4, 1), (24.6, 26, 1), (21.4, 29.2, 1), (23.4, 32.6), (21, 37.4), (14, 38.6), (8, 34), (4, 24)])
    h.fill(face, P.SKIN, np.clip(inflate(face, 7, .7) * .7 + .16, 0, .99), line=.8)
    hood = blob([(1, 26), (0, 14), (6, 6), (14, 3.4), (20.6, 6), (22.6, 12, 1), (15, 12.4), (13.4, 17), (12, 25), (15, 33), (20.6, 38, 1), (22, 45), (17, 52), (0, 56), (-2, 40)])
    h.fill(hood, P.CLOTH, np.clip(inflate(hood, 8, .8) * .85, 0, .99), line=.8, grain=.07, gang=70)
    for p in ([(4, 40), (12, 41), (20, 45)], [(2, 47), (10, 48), (19, 50)], [(3, 33), (9, 36), (15, 38)]):
        h.fill(Ribbon(p, .9).mask, P.CLOTH, .1, inside=True, thr=.42)
    bd = Ribbon([(1, 17), (9, 13.6), (22.8, 13.4)], 5.6, cap=False)
    h.fill(bd.mask, P.NAVY, .55 - .25 * bd.v, line=.6)
    pl = poly([(12, 11), (22.6, 10.6), (23.6, 16), (13, 16.6)])
    h.fill(pl, P.IRON, np.clip(.45 + .5 * np.abs(np.sin((XX - YY * .5) * .33)), 0, .99), line=.5)
    h.fill(poly([(17.6, 19.4), (22.6, 19.6), (22.4, 21.6), (18.4, 21.2)]), ramp('#ffffff'), .5, line=.4)
    h.fill(disc((21, 20.4), 1), P.INK, .1, thr=.35)
    h.fill(Ribbon([(16.4, 18.6), (20, 17.8), (23.4, 19)], 1.3).mask, P.INK, .2, thr=.42)
    h.fill(blob([(19.6, 28), (24.2, 26.2), (25, 29.6), (22.6, 31.8), (20, 31)]), ramp('#3a0a18'), .5)
    h.tint(half((18.5, 24), 98), '#ff8a30', .0)
    h.tint(blob([(18, 24), (27, 20), (27, 40), (17, 40), (18, 32)]), '#ff9a40', .5, 'screen')
    h.rim('#ffb070', .5)
    h.outline(P.EDGE[SC])
    ic.put(h)
    ic.glow(disc((25, 29.5), 2.4), '#c8f0ff', 5, .9)
    ic.add(disc((25.4, 29.6), 1.8), '#ffffff', 1)
    return ic


@icon('katon/enja_baku')
def enja_baku():
    ic = Icon(ink(SC, 51, (30, 30), 'ground'))
    B = ramp('#ff8520 #ffc040 #ffe272 #fffbe2')
    ic.glow(oval((32, 40), 22, 18), '#ff3a10', 14, .75)
    bk = Layer()
    for cy, rx, w in ((36, 14, 6.4), (47, 18, 7)):
        scaled_body(bk, arc((28, cy), rx, 180, 360, 40, ry=4.6, rot=8), w, P.FIRE, bias=-.36, seed=1)
    bk.outline('#30081a')
    ic.put(bk)
    # 締め上げられた敵(上半身は見せる)
    n = Layer()
    ninja(n, 'bound', (27, 43), 1.72, rmp=ramp('#0c0a16 #1a1a2c #2e2a46 #484262 #6c6488 #948ab0'), scarf=None, skin=False, eyes='#ffffff')
    n.tint(half((27, 34), 0), '#ff6a20', .3, 'screen')
    n.rim('#ff9a50', .6)
    n.outline('#0c0610')
    ic.put(n)
    f = Layer()
    scaled_body(f, arc((29, 54), 21, 0, 186, 40, ry=5.4, rot=6), 9.6, P.FIRE, bias=.02, line=.9, belly=B, side=-1, pitch=4.6)
    scaled_body(f, arc((28, 43), 17.5, 40, 186, 40, ry=6.4, rot=8), 9, P.FIRE, bias=.02, line=.9, belly=B, side=-1, pitch=4.6)
    scaled_body(f, [(33, 50), (42, 47.6), (50, 42), (54.5, 33), (53, 24), (48, 18)], [9, 9, 8.8, 8.4, 8, 7.6], P.FIRE, bias=.02, line=.9, belly=B, side=-1, pitch=4.6)
    flame(f, [([(8, 52), (3, 46), (3, 39)], 5), ([(57, 38), (62, 32), (62, 24)], 5.4), ([(11, 41), (6, 36), (7, 29)], 4.6)], seed=2, gain=.85, line=.7)
    snake_head(f, (45, 17), .86, 0, True, P.FIRE, eye_c=('#c8f4ff', '#ffffff'), open_=.8, bias=.06)
    f.rim('#fff6c0', .5)
    f.outline('#30081a')
    ic.put(f)
    embers(ic, (32, 34), 30, 12, -90, 80, 6, rmin=.6)
    return ic


@icon('katon/shiranui')
def shiranui():
    ic = Icon(ink(SC, 61, (18, 40), 'sky', 2, rmp='#0a0716 #140c24 #241234 #3c183a #5e2038 #86302e'))
    # 暗い海の照り返し
    sea = poly([(0, 49), (64, 40), (64, 64), (0, 64)])
    ic.fill(sea, '#0c0a1c #16122c #2a1a3a #4a2238', .2 + .5 * streak(-6, 14, 1.2, 3))
    spec = [(56.5, 40.5, 14, 4.2, 0), (47.6, 42.6, 21, 6, 1), (36, 45.6, 31, 8.6, 2), (19.5, 50.5, 44, 13.5, 3)]
    for i, (x, y, h, w, s) in enumerate(spec):
        k = w / 13.5
        ic.fill(oval((x, y + 1.6 * k), w * .95, w * .30), P.EMBER, .55)
        ic.fill(oval((x, y + 1.6 * k), w * .6, w * .17), P.FIRE, .85)
        ic.glow(oval((x, y - h * .45), w * .4, h * .5), '#ff4a14', 10 * k + 3, .75)
        l = Layer()
        rng = np.random.default_rng(s + 5)
        t = [([(x, y + 1), (x - w * .12, y - h * .35), (x + w * .14, y - h * .7), (x - w * .05, y - h)], w * 1.15)]
        for sg in (-1, 1):
            t.append(([(x + sg * w * .2, y + 1), (x + sg * w * .55, y - h * .25), (x + sg * w * .30, y - h * .52), (x + sg * w * .55, y - h * .74)], w * .6))
            t.append(([(x + sg * w * .3, y + 1), (x + sg * w * .72, y - h * .13), (x + sg * w * .66, y - h * .34)], w * .44))
        flame(l, t, seed=s + 2, amp=1.3 * k + .3, cell=6, line=.8, cool=.62, gain=1.2)
        flame(l, [([(x - w * .3, y + 1.4 * k), (x - w * .34, y - h * .10), (x - w * .2, y - h * .2)], w * .34), ([(x + w * .3, y + 1.4 * k), (x + w * .36, y - h * .1), (x + w * .24, y - h * .2)], w * .34),
                  ([(x, y + 1.8 * k), (x, y - h * .08), (x, y - h * .18)], w * .5)], P.BLUEFIRE, amp=.4, seed=3, cool=.5, gain=1.15)
        ic.put(l)
    embers(ic, (24, 26), 28, 16, -80, 90, 9, rmin=.2)
    return ic


@icon('katon/enryu_houkou')
def enryu_houkou():
    ic = Icon(ink(SC, 71, (40, 34), 'burst', power=1.2))
    ic.glow(oval((34, 32), 26, 17, 10), '#ff3a0c', 18, .85)
    l = Layer()
    tail = [([(26, 28), (14, 22), (6, 25), (-3, 17)], 15), ([(26, 34), (14, 34), (5, 38), (-4, 34)], 16), ([(28, 40), (17, 46), (9, 46), (0, 53)], 14),
            ([(24, 24), (15, 14), (8, 12), (2, 4)], 11), ([(30, 44), (22, 54), (14, 56), (8, 63)], 10)]
    flame(l, tail, seed=5, amp=2, gain=.72, line=.9, cool=.6)
    r = dragon_head(l, (36, 32), 1.18, 6, rmp=P.FIRE, horn=ramp('#4a0c18 #8c1420 #c92a1c #ff8520 #ffd060'), mane=P.FIRE, eye_c=('#c8f4ff', '#ffffff'), teeth=ramp('#ffd070 #fff0b0 #ffffff'))
    l.rim('#fff2b0', .55)
    l.outline('#30081a')
    ic.put(l)
    # 喉の奥の白熱
    c = r['front']
    ic.glow(disc((c[0] - 3, c[1] + 1), 5), '#ffb030', 12, .9)
    m = Layer()
    flame(m, fan((c[0] - 9, c[1] + .6), 12, 16, 4, 19, 8, 3), seed=3, amp=.9, cool=.4, gain=1.3)
    ic.put(m)
    embers(ic, (44, 38), 22, 12, 20, 70, 2)
    return ic


@icon('katon/suzaku')
def suzaku():
    # 翼を高く打ち上げて昇る神鳥。長い首と流れる五本の尾羽
    ic = Icon(ink(SC, 81, (33, 24), 'burst', power=1.35))
    ic.glow(oval((33, 24), 25, 17), '#ff4a10', 20, .85)
    l = Layer()
    PH = ramp('#5a0c1c #a01822 #d8321e #ff6a1a #ffa62a #ffd860 #fff6c0')
    TIP = ramp('#7a1020 #b01c20 #d8321e #f0531a')
    for p, b in (([(34, 38), (28, 46), (18, 48), (9, 43)], -.2), ([(34, 38), (41, 47), (50, 50), (58, 46)], -.2), ([(34, 38), (28, 50), (19, 55), (11, 54)], -.08),
                 ([(34, 38), (38, 51), (47, 58), (54, 57)], -.08), ([(34, 38), (32, 50), (27, 58), (31, 66)], .06)):
        r = Ribbon(p, [3, 4.2, 5.0, .5])
        l.fill(r.mask, PH, np.clip(.66 - .22 * r.v - .1 * r.u + b, 0, .99), line=.8)
        l.fill(Ribbon(p, .7).mask * (r.u < .7), PH, .96 + b, thr=.45)
        c, _, _ = r.at(.80)
        l.fill(disc(c, 2.0), ramp('#1c6ab8 #62c4ff #e0f8ff'), .5 + .4 * ((XX - c[0]) + (YY - c[1]) < 0), line=.5, ink='#5a0c1c')
    for sg in (-1, 1):
        wing(l, (33 + sg * 2.2, 29), -90 + sg * 30, 34 if sg < 0 else 31, PH, 6, 82, flip=sg < 0, w=8.4, curl=-.10, line=.8, bias=-.02 - (.05 if sg > 0 else 0), tipc=TIP)
    bd = blob([(33, 21), (37, 25), (38, 32), (36, 38), (34, 42, 1), (30.6, 37), (29, 31), (30, 24)])
    l.fill(bd, PH, np.clip(inflate(bd, 4.4, .4) * .55 + .36, 0, .99), line=.8)
    for y in (29, 32.5, 36):
        l.fill(Ribbon([(29.6, y), (33.4, y + 1.8), (37, y)], .8).mask, PH, .42, inside=True, thr=.42)
    # S字の首・頭・冠
    nk = Ribbon([(33.6, 27), (35.4, 20), (32, 14.6), (28.6, 10.6)], [7.6, 5.4, 4.4, 4.6])
    l.fill(nk.mask, PH, np.clip(inflate(nk.mask, 2.6, .3) * .5 + .44, 0, .99), line=.8)
    for x, y, bx in ((38, 1.6, 2), (41, 6, 2.4), (32.6, -.6, 1)):
        l.fill(Ribbon([(29, 8), ((29 + x) / 2 + .4, 3.6 + (y - 2) * .3), (x, y)], [2.2, 2, .6]).mask, PH, .82, line=.7, thr=.42)
    hd = blob([(24.6, 10), (26.4, 6.8), (30, 6.4), (32.2, 9.4), (31, 12.8), (27.4, 13.6)])
    l.fill(hd, PH, np.clip(inflate(hd, 3, .3) * .5 + .46, 0, .99), line=.7)
    l.fill(blob([(26, 8.4, 1), (22, 9), (18.6, 12.8, 1), (22.4, 12.2), (25.4, 13, 1)]), P.GOLDEN, .5 + .3 * (YY < 11), line=.7)
    l.fill(oval((27.4, 9.6), 1.2, .9, -15), P.INK, .1, thr=.4)
    l.rim('#fff6c0', .45)
    l.outline('#30081a')
    ic.put(l)
    embers(ic, (33, 34), 30, 14, 90, 100, 4)
    return ic


@icon('katon/insei_otoshi')
def insei_otoshi():
    ic = Icon(ink(SC, 91, (22, 44), 'slash', -48, rmp='#170814 #2e0f20 #541a26 #86281f #b8421e #e07228'))
    # 燃える雲
    for x, y, r in ((6, 12, 6), (16, 9, 7), (56, 34, 6), (62, 28, 6)):
        ic.fill(warp(oval((x, y), r * 1.7, r * .6), 1.2, 5, int(x)), '#5a1822 #8c2a24 #c04a24', .2 + .8 * grad((x, y + r), (x, y - r)))
    # 小さな星
    for x, y, r, L in ((12, 25, 2.2, 15), (54, 47, 2.4, 17), (30, 8.6, 1.7, 10)):
        l = Layer()
        flame(l, [([(x, y), (x + L * .5, y - L * .55), (x + L, y - L * 1.05)], r * 2.6)], seed=int(x), amp=.4, gain=1.1, cool=.5)
        l.fill(disc((x, y), r), P.EARTH, inflate(disc((x, y), r), r, .3) * .7, line=.6)
        l.outline('#3a0c18', .8)
        ic.put(l)
    c = (24, 38)
    ic.glow(disc(c, 13), '#ff5a14', 20, .95)
    l = Layer()
    bk = Layer()
    smoke(bk, [(61, 4, 7), (52, 6, 6.6), (60, 15, 6), (46, 9, 5.4), (56, 24, 4.6)], seed=6, bias=-.12)
    bk.tint(disc((40, 20), 20), '#ff5a18', .5, 'screen')
    ic.put(bk)
    t = [([(20, 40), (38, 22), (50, 12), (62, -2)], 26), ([(16, 32), (24, 18), (36, 9), (42, 1)], 12), ([(30, 46), (44, 38), (54, 27), (63, 20)], 12),
         ([(13, 38), (13, 26), (20, 16), (24, 11)], 7), ([(26, 50), (38, 50), (48, 42), (54, 38)], 7)]
    flame(l, t, seed=11, amp=1.8, gain=1.02, line=.9, cool=.66)
    m = warp(disc(c, 12.4), 1.8, 7, 5)
    RK = ramp('#1c0c16 #341420 #542426 #7a3628 #a85a30 #dc9048')
    rock(l, m, RK, 12, 8, glow=P.LAVA, spread=-.30, ink='#4a0c18', crack=.7, bias=.13)
    for x, y, r in ((22, 32.6, 2.6), (30, 40, 2.0)):
        l.fill(oval((x, y), r, r * .8, -20), RK, .24)
        l.fill(cut(oval((x, y), r, r * .8, -20), oval((x + .8, y - .9), r, r * .8, -20)), RK, .9, thr=.4)
    # 進む側の白熱
    e = cut(m, shift(m, 2.6, -2.6))
    l.fill(e, P.FIRE, .92)
    e = cut(m, shift(m, 1.2, -1.2))
    l.fill(e, P.FIRE, .99)
    l.outline('#30081a')
    ic.put(l)
    # 地平の山影
    ic.fill(blob([(0, 57, 1), (8, 53), (15, 56), (24, 58), (34, 55), (44, 57), (54, 53), (64, 57, 1), (64, 66, 1), (0, 66, 1)]), '#12060e #1e0a14', .4)
    ic.glow(oval((13, 55), 9, 2.4), '#ff8a30', 6, .8)
    embers(ic, c, 26, 14, 135, 120, 4, rmin=.6)
    return ic


@icon('katon/sanjakudama')
def sanjakudama():
    # 夜を埋める金の大輪と、それを打ち上げた箍巻きの大筒
    ic = Icon(ink(SC, 101, (39, 23), 'burst', power=.9, rmp='#070a1e #0d1434 #17224e #24346c #37508e #5470ae'))
    c = np.array((38., 23.))
    ic.glow(disc(c, 9), '#ff8a3a', 14, .5)
    KIN = ramp('#7a2410 #c8561a #f28c22 #ffc040 #ffe684 #fffbe0')
    rng = np.random.default_rng(7)
    l = Layer()
    tips = []
    for ring_, n, r0, r1, w in ((0, 14, 9, 28, 3.3), (1, 9, 5, 17, 3.4)):
        for i in range(n):
            a = 2 * math.pi * (i + .5 * ring_) / n + rng.uniform(-.05, .05)
            d = np.array((math.cos(a), math.sin(a)))
            L = r1 * rng.uniform(.92, 1.06)
            e = c + d * L + (0, L * .10)
            p = [tuple(c + d * r0), tuple(c + d * L * .62 + (0, .3)), tuple(e)]
            r = Ribbon(p, [.6, w * .62, w])
            l.fill(r.mask, KIN, np.clip(.30 + .66 * r.u - .2 * r.v ** 2 + .08 * ring_, 0, .98), line=.5, ink='#3a0c18', thr=.4)
            if ring_ == 0:
                tips.append(e)
    for i, e in enumerate(tips):
        l.fill(disc(e, 2.4), ramp('#7a0e24 #d8283a #ff6a58 #ffc4a4'), .45 + .5 * grad((e[0], e[1] + 2), (e[0], e[1] - 2)), line=.5, ink='#3a0c18')
    ic.put(l)
    k = Layer()
    for i in range(9):
        a = 2 * math.pi * i / 9 + .2
        e = c + 7.4 * np.array((math.cos(a), math.sin(a)))
        k.fill(disc(e, 1.9), ramp('#143a9a #3f8cf0 #a4dcff #f4fcff'), .4 + .55 * grad((e[0], e[1] + 2), (e[0], e[1] - 2)), line=.4, ink='#0a1440')
    k.fill(disc(c, 3.6), P.FIRE, .99)
    ic.put(k)
    ic.glow(disc(c, 3), '#fff0c0', 8, .7)
    # 大筒: 左下から花へ傾く
    l = Layer()
    A, B = np.array((13., 66.)), np.array((22.5, 39.))
    ax = (B - A) / np.linalg.norm(B - A)
    q = np.array((-ax[1], ax[0]))
    def P2(u, v): return tuple(A + ax * u + q * v)
    H = float(np.linalg.norm(B - A))
    body = poly([P2(0, -11), P2(H, -9.4), P2(H, 9.4), P2(0, 11)])
    WD = ramp('#1c0e16 #3c1e1c #6a3a26 #96582e #c08448 #e6b878')
    side = ((XX - A[0]) * q[0] + (YY - A[1]) * q[1]) / 11
    l.fill(body, WD, np.clip(.50 - .38 * side - .16 * (np.abs(side) > .82) - .12 * (np.abs(np.mod(side * 3.6 + .5, 1) - .5) < .10), .04, .95), line=1.1, ink='#0c0812')
    for u in (3.5, 14.5):
        b = Ribbon([P2(u, -11.2 + u * .05), P2(u - 1.6, 0), P2(u, 11.2 - u * .05)], 3.4)
        l.fill(b.mask, ramp('#14162a #262a44 #404a68 #66748e #a0b0c0'), np.clip(.5 - .5 * side - .2 * b.v, .05, .95), line=.8, ink='#0c0812')
    b = Ribbon([P2(H - 2.4, -10.6), P2(H - 4.2, 0), P2(H - 2.4, 10.6)], 5.0)
    l.fill(b.mask, ramp('#4a2c18 #8c6430 #c8a056 #ecd08c #fff2c4'), np.clip(.66 - .34 * side - .25 * b.v + .16 * np.sin(b.s * 1.5 + b.v * 2.2), .05, .98), line=.8, ink='#1c0e16')
    m = oval(P2(H + .4, 0), 9.2, 3.0, math.degrees(math.atan2(q[1], q[0])))
    l.fill(m, P.FIRE, .55 + .42 * inflate(m, 3), line=.8, ink='#1c0e16')
    for v in (-4.6, 3.4):
        s = np.array(P2(H - 6.4, v))
        z = [tuple(s), tuple(s + (3, .4)), tuple(s + (1.4, 3.6)), tuple(s + (4.2, 4)), tuple(s + (1.6, 8.4)), tuple(s + (.6, 4.8)), tuple(s + (-1.4, 4.4))]
        l.fill(poly(z), P.WASHI, .86, line=.6, ink='#1c0e16')
    l.rim('#ffd890', .35)
    l.outline('#070a1e', 1.2)
    ic.put(l, shadow=.4)
    # 口から昇った火の筋
    t = Layer()
    r = Ribbon([P2(H + 1, 0), (28, 33), tuple(c + (-3, 4))], [4.6, 2.6, 1.2])
    t.fill(r.mask, P.FIRE, np.clip(.96 - .3 * np.abs(r.v), 0, .99), line=.5, ink='#5a1418')
    ic.put(t)
    embers(ic, (c[0], c[1] + 8), 28, 12, 80, 150, 9, rmin=.6)
    return ic


@icon('katon/mandoue')
def mandoue():
    # 闇の野に並ぶ灯。いちばん手前の和蝋燭の火が、芯を離れて金の針へ伸びる
    ic = Icon(ink(SC, 117, (40, 20), 'wash', power=.7, rmp='#06070f #0c0e1e #151a32 #202848 #313c62 #465680'))
    KIN = ramp('#6a2a08 #b8620e #f0a020 #ffd24c #fff0a8 #fffdf0')
    RO = ramp('#2c1410 #6c3a20 #b07c48 #e4bc84 #fbe6bc #fffaec')
    rng = np.random.default_rng(5)
    # 奥の灯の列
    far = Layer()
    for row, (y, n, s) in enumerate(((43, 11, 1.0), (49.5, 8, 1.45), (58, 6, 2.1))):
        for i in range(n):
            x = (i + .5 + .5 * (row % 2)) * 66 / n - 1 + rng.uniform(-1, 1)
            if row == 2 and x < 30:
                continue
            ic.glow(disc((x, y - 1.5 * s), 1.6 * s), '#ff8a2a', 4 * s, .55)
            far.fill(poly([(x - .8 * s, y), (x + .8 * s, y), (x + .6 * s, y + 4 * s), (x - .6 * s, y + 4 * s)]), RO, .52, thr=.4)
            far.fill(oval((x, y - 1.9 * s), 1.0 * s, 2.1 * s, 0), P.FIRE, .66 + .3 * (YY > y - 2.2 * s), thr=.36)
    ic.put(far)
    # 一点へ集まる針
    hit = np.array((52., 12.))
    k = Layer()
    for a, r0, L, w in ((196, 12, 26, 2.5), (232, 9, 16, 2.1), (128, 13, 22, 2.4), (96, 13, 18, 2.1), (62, 10, 13, 1.8), (276, 6, 9, 1.6), (330, 6, 9, 1.6), (20, 7, 9, 1.6)):
        v = np.array((math.cos(math.radians(a)), math.sin(math.radians(a))))
        r = Ribbon([tuple(hit + v * (r0 + L)), tuple(hit + v * (r0 + L * .35)), tuple(hit + v * r0 * .55)], [.5, w, .5])
        k.fill(r.mask, KIN, np.clip(.30 + .68 * r.u - .25 * np.abs(r.v), 0, .98), line=.5, ink='#2a1008', thr=.36)
    ic.put(k)
    ic.glow(disc(tuple(hit), 4), '#ffd868', 9, .9)
    # 手前の和蝋燭
    l = Layer()
    body = poly([(10.6, 41), (24.4, 41), (21.6, 66), (13.4, 66)])
    l.fill(body, RO, np.clip(.98 - .024 * (YY - 40) - .022 * np.abs(XX - 16.4) - .20 * (XX > 21), .05, .98), line=1.1, ink='#140a10')
    l.fill(oval((17.5, 41.4), 7.0, 2.0, 0), RO, .99, line=.8, ink='#5a2c14')
    d = Ribbon([(12.6, 42), (12.2, 46), (12.6, 50.5)], [1.4, 1.6, 2.3])
    l.fill(d.mask, RO, .92, line=.5, ink='#8a5a30')
    w = Ribbon([(17.5, 41.4), (17.4, 38), (18.6, 35.2)], 1.8)
    l.fill(w.mask, P.FIRE, .28)
    l.outline('#06070f', 1.2)
    ic.put(l, shadow=.4)
    ic.glow(disc((21, 31), 7), '#ff8a2a', 12, .8)
    # 火: 根は丸く、先は針
    f = Layer()
    r = Ribbon([(17.6, 37.5), (18.6, 32), (24, 26.5), (34, 20.6), (46, 14.8)], [2.4, 9.6, 6.6, 2.7, .5])
    f.fill(r.mask, P.FIRE, np.clip(.62 + .34 * (1 - np.abs(r.v)) + .10 * r.u, 0, .96), line=.8, ink='#7a1c10')
    r = Ribbon([(18.6, 34.5), (20.4, 30.4), (26, 25.6), (35, 20.2), (46, 14.8)], [1.6, 4.8, 3.2, 1.5, .4])
    f.fill(r.mask, KIN, .99)
    ic.put(f)
    s = Layer()
    for a, L in ((20, 8), (110, 6), (200, 8), (290, 6), (65, 4), (155, 4), (245, 4), (335, 4)):
        v = np.array((math.cos(math.radians(a)), math.sin(math.radians(a))))
        s.fill(Ribbon([tuple(hit), tuple(hit + v * L)], [2.4, .3]).mask, KIN, .99, thr=.36)
    ic.put(s)
    embers(ic, (30, 24), 20, 7, 300, 60, 11, rmin=.6)
    return ic


@icon('katon/kiseru')
def kiseru():
    # 銀の大煙管が斜めに走り、火皿から昇る紫煙が輪になって浮かぶ
    ic = Icon(ink(SC, 131, (26, 22), 'wash', power=.8, rmp='#120a18 #241226 #3e1a34 #5e2640 #82384a #a85a54'))
    SHI = ramp('#1c1236 #3e2c6a #6e54a8 #a48cd8 #d8c8f6 #fbf6ff')
    GIN = ramp('#20243a #4a5674 #8494b0 #c0cce0 #f0f6ff #ffffff')
    UR = ramp('#140a20 #2c1844 #4c2c70 #7c54a4 #b490d4')
    KN = ramp('#6a3a10 #b8801c #ecc048 #fff0a8')

    def wa(l, c, R, r, rot, ph, seed):
        """煙の輪: 太った管を、奥・手前の順に二つの弧で"""
        t = np.linspace(0, 1, 26)
        for a0, a1, back in ((math.pi, 2 * math.pi, 1), (0, math.pi, 0)):
            a = a0 + (a1 - a0) * t
            x, y = R[0] * np.cos(a), R[1] * np.sin(a)
            q = math.radians(rot)
            p = [(c[0] + x[i] * math.cos(q) - y[i] * math.sin(q), c[1] + x[i] * math.sin(q) + y[i] * math.cos(q)) for i in range(26)]
            w = [r * (1 + .22 * math.sin(3 * v + seed) + .12 * math.sin(5 * v + ph)) * (.82 if back else 1.1) for v in a]
            b = Ribbon(p, w)
            l.fill(b.mask, SHI, np.clip((.34 if back else .60) - .40 * b.v + .12 * np.sin(b.s * .55 + b.v * 3 + ph), .04, .97), line=.9, ink='#160c28')
    k = Layer()
    wa(k, (20.5, 18.5), (13.6, 10.6), 6.6, -22, .4, 1.0)
    ic.put(k, shadow=.35)
    k = Layer()
    wa(k, (46.5, 9.5), (6.8, 5.4), 3.5, -18, 1.7, 2.6)
    ic.put(k, shadow=.3)
    # 煙管: 左下の吸い口から右の雁首へ
    l = Layer()
    A, B, C = (-3., 61.), (31., 48.6), (50., 41.6)
    r = Ribbon([A, (14, 54.8), B], [4.6, 5.2, 5.4])
    l.fill(r.mask, UR, np.clip(.46 - .46 * r.v + .12 * (np.abs(r.v + .35) < .2), .04, .95), line=1.0, ink='#0c0614')
    for s0 in (8, 17, 26):
        m = np.abs(np.hypot(XX - (A[0] + s0 * .94), YY - (A[1] - s0 * .345)) - 1.9) < .55
        l.fill(m & (r.mask > .5) if m.dtype == bool else m * r.mask, KN, .72, thr=.4)
    g = Ribbon([B, (41, 45.0), C, (55.2, 38.4), (55.6, 33)], [6.0, 5.8, 5.0, 4.8, 5.4])
    l.fill(g.mask, GIN, np.clip(.56 - .50 * g.v + .16 * np.sin(g.s * .9) * (np.abs(g.v) < .6), .04, .98), line=1.0, ink='#10101e')
    h = poly([(48.6, 21.6), (63.2, 21.6), (61.4, 30.6), (57.6, 34.4), (53.8, 34.4), (50.2, 30.6)])
    l.fill(h, GIN, np.clip(.98 - .062 * (XX - 48.6) - .10 * (YY > 30) + .10 * ((XX - 49) % 5 < 1), .04, .98), line=1.0, ink='#10101e')
    b = Ribbon([(28.6, 45.9), (30.8, 52.2)], 3.4)
    l.fill(b.mask, KN, np.clip(.62 - .5 * b.u + .2, .1, .95), line=.8, ink='#2a1408')
    m = oval((55.9, 21.4), 7.5, 2.9, 0)
    l.fill(m, ramp('#1c1424 #3a2c44 #6a6484'), .5, line=.9, ink='#10101e')
    m = oval((55.9, 21.0), 5.6, 2.2, 0)
    l.fill(m, P.FIRE, .62 + .36 * inflate(m, 2.2))
    l.rim('#dcd0ff', .3)
    l.outline('#0c0614', 1.2)
    ic.put(l, shadow=.45)
    ic.glow(disc((56, 20), 4), '#ff7a28', 9, .85)
    embers(ic, (55, 14), 14, 7, 270, 40, 4, rmin=.6)
    return ic


@icon('katon/kagerou_giri')
def kagerou_giri():
    # 灼けた一本の線をはさんで、日輪と人影が食い違う。線からは火
    ic = Icon(ink(SC, 149, (32, 30), 'wash', power=.6, rmp='#1c0a14 #3c1420 #6e2226 #a83e26 #dc7434 #f4b060'))
    HK = ramp('#a02818 #d84a1e #f47a28 #ffac4a #ffdc94')
    KG = ramp('#0a060e #180c1a #2c1626 #4a2432')
    th = math.radians(-24)
    L = np.array((math.cos(th), math.sin(th)))
    U = np.array((L[1], -L[0]))                      # 線の上側
    c = np.array((32., 34.))
    s = (XX - c[0]) * U[0] + (YY - c[1]) * U[1]
    up, dn = s > 0, s <= 0

    def hito(o):
        """低く抜けた後ろ姿: 笠なし、流れる襟巻き"""
        x, y = o
        m = union(oval((x, y - 12), 4.6, 5.2, 0), poly([(x - 6, y - 7), (x + 6, y - 7), (x + 7.6, y + 8), (x + 4, y + 21), (x + .6, y + 21), (x, y + 11), (x - 2, y + 21), (x - 6, y + 21), (x - 7, y + 8)]))
        m = union(m, Ribbon([(x + 5, y - 4), (x + 13, y - 1), (x + 19, y - 7)], [5, 4.2, 2.4]).mask)
        m = union(m, Ribbon([(x - 3, y - 7), (x - 12, y - 10), (x - 20, y - 6), (x - 27, y - 10)], [3.4, 4.2, 3.2, .8]).mask)
        return m
    for side, d in ((up, 5.6), (dn, -5.6)):          # 上下を線の向きへ食い違わせる
        o = c + L * d
        l = Layer()
        sun = disc((o[0] + 2, o[1] - 8), 19.5)
        l.fill(sun * side, HK, np.clip(.92 - .020 * (YY - 8) - .10 * (np.mod(YY + .6 * np.sin(XX * .35), 5) < 1.1) * (YY > 30), .05, .98), thr=.4)
        ic.put(l)
        k = Layer()
        k.fill(hito((o[0] - 1, o[1] - 3)) * side, KG, np.clip(.10 + .55 * ((XX - o[0]) > 3), 0, .9), line=.7, ink='#0a060e', thr=.4)
        ic.put(k)
    # 線から立つ火
    f = Layer()
    rng = np.random.default_rng(3)
    # 右の端は高く燃え、左は灼けたばかり。人影のところは火を低く
    for v, h, w in ((-.80, 5, 4.6), (-.62, 9, 5.4), (-.45, 5, 4.4), (-.24, 3.4, 4.4), (.02, 3.0, 4.0), (.27, 5, 4.6), (.42, 11, 6.0), (.56, 17, 7.4), (.70, 13, 7.0), (.86, 9, 6.0)):
        b = c + L * 34 * v
        q = b + U * h + L * (2 + .22 * h)
        f.fill(Ribbon([tuple(b), tuple(b + U * h * .5 - L * .10 * h), tuple(q)], [w, w * .8, .6]).mask, P.FIRE, np.clip(.92 - .55 * np.abs(s) / max(h, 1), .2, .97), line=.4, ink='#8a1a14', thr=.42)
    ic.put(f)
    l = Layer()
    r = Ribbon([tuple(c - L * 38), tuple(c), tuple(c + L * 38)], [.8, 3.4, .8])
    l.fill(r.mask, P.FIRE, .995, line=.7, ink='#ff8a20')
    ic.put(l)
    ic.glow(r.mask, '#ffb040', 5, .40)
    e = c - L * 24
    st = Layer()
    for a, n in ((0, 9), (90, 7), (180, 9), (270, 7), (45, 4), (135, 4), (225, 4), (315, 4)):
        v = np.array((math.cos(math.radians(a)), math.sin(math.radians(a))))
        st.fill(Ribbon([tuple(e), tuple(e + v * n)], [2.6, .3]).mask, P.FIRE, .995, thr=.36)
    ic.put(st)
    embers(ic, (34, 22), 26, 9, 280, 70, 8, rmin=.6)
    return ic


@icon('katon/tsuri_chouchin')
def tsuri_chouchin():
    # 宵闇に並ぶ赤提灯。手前の一つは大きく、奥のひとつは糸が切れて傾き、火を引いて落ちる
    ic = Icon(ink(SC, 167, (30, 30), 'wash', power=.7, rmp='#0a0a1e #161432 #2a1c46 #46264e #6e3048 #a04a40'))
    BENI = ramp('#3e0812 #86141a #c8281e #f04c28 #ff8c42 #ffc878')
    KURO = ramp('#08060e #18121e #342a3a #6e6478')
    KN = ramp('#6a3a10 #b8801c #ecc048 #fff0a8')

    def ito(l, p, w):
        l.fill(Ribbon(p, w).mask, KN, .82, thr=.35)

    def tou(c, R, H, rot, ribs, lit, ji=False):
        """提灯一つ。胴は畝ごとに明るさが折れ、腹が一番明るい"""
        l = Layer()
        q = math.radians(rot)
        dx, dy = XX - c[0], YY - c[1]
        x, y = dx * math.cos(q) + dy * math.sin(q), -dx * math.sin(q) + dy * math.cos(q)
        k = np.clip(np.abs(y) / H, 0, 1)
        fr = (y / (2 * H) + .5) * ribs % 1
        r = R * (.44 + .56 * np.sqrt(np.clip(1 - k ** 2.4, 0, 1))) + .8 * np.sin(np.pi * fr) - .2
        m = np.clip((r - np.abs(x)) * 1.4 + .5, 0, 1) * (np.abs(y) < H)
        u = x / np.maximum(r, 1)
        tone = lit - .50 * np.abs(u + .12) ** 2.0 - .26 * np.clip(k - .35, 0, 1) - .20 * (fr > .80) + .08 * (fr < .3)
        l.fill(m, BENI, np.clip(tone, .04, .98), line=1.0, ink='#1e0410')
        for s in (-1, 1):
            cap = np.clip((R * .50 - np.abs(x)) * 1.4 + .5, 0, 1) * (np.abs(y - s * (H + R * .10)) < R * .17)
            l.fill(cap, KURO, np.clip(.5 - .5 * u - .1, .05, .9), line=.8, ink='#08040c')
            rim = np.clip((R * .54 - np.abs(x)) * 1.4 + .5, 0, 1) * (np.abs(y - s * (H + R * .28)) < R * .055 + .35)
            l.fill(rim, KN, np.clip(.75 - .5 * u, .1, .98), thr=.4)
        a = lambda px, py: (c[0] + px * math.cos(q) - py * math.sin(q), c[1] + px * math.sin(q) + py * math.cos(q))
        l.fill(Ribbon([a(0, H + R * .3), a(0, H + R * .62), a(0, H + R * 1.05)], [R * .10, R * .24, R * .34]).mask, BENI, np.clip(.62 - .4 * (np.mod(x, 2.2) < 1), .1, .9), line=.7, ink='#1e0410')
        if ji:                                             # 「火」を四画で
            J = ramp('#0a0408 #1c0a10')
            for p, w in (([(-.2, -7.6), (-.4, -1.0), (-5.6, 7.2)], [2.2, 2.8, 1.0]), ([(-.2, -1.2), (2.6, 3.4), (6.4, 6.8)], [2.0, 2.8, 2.0]), ([(-5.6, -4.0), (-3.9, -.6)], [1.2, 2.4]), ([(5.6, -4.8), (3.2, -.8)], [2.3, 1.0])):
                l.fill(Ribbon([a(*v) for v in p], w).mask, J, .4, thr=.4)
        return l, a
    # 奥の小さい灯
    ic.glow(disc((53, 15), 6), '#ff6a2a', 9, .5)
    k = Layer()
    ito(k, [(53, -2), (53, 7)], 1.0)
    ic.put(k)
    ic.put(tou((53, 15), 5.2, 6.0, 0, 5, .80)[0], shadow=.2)
    # 落ちていく一つ
    f = Layer()
    for p, w in (([(53, 48), (56, 38), (60.4, 28)], [8.6, 6.4, .8]), ([(48, 47), (48.6, 39), (52.4, 32.4)], [6.2, 4.6, .7]), ([(57, 50), (61, 43), (63.4, 37)], [5.4, 3.8, .7])):
        r = Ribbon(p, w)
        f.fill(r.mask, P.FIRE, np.clip(.96 - .62 * r.u - .2 * np.abs(r.v), .1, .98), line=.8, ink='#5a0c16', thr=.42)
    ic.put(f)
    ic.glow(f.mask() if callable(getattr(f, 'mask', None)) else disc((55, 42), 8), '#ff6a1e', 8, .5)
    ic.put(tou((50, 52), 6.8, 7.6, 24, 6, .92)[0], shadow=.35)
    k = Layer()
    ito(k, [(47.6, -2), (46.4, 6), (48.6, 12), (46.2, 17), (47.8, 21)], 1.0)
    ic.put(k)
    # 手前の大提灯
    ic.glow(disc((22, 31), 17), '#ff5a22', 15, .55)
    k = Layer()
    ito(k, [(22, -2), (22, 8)], 1.4)
    ic.put(k)
    l, a = tou((22, 31), 15.2, 18.2, 0, 9, .99, True)
    l.rim('#ffe0a0', .22)
    ic.put(l, shadow=.5)
    embers(ic, (53, 36), 13, 8, 260, 70, 12, rmin=.6)
    return ic


@icon('katon/hinawa')
def hinawa():
    # 腕を広げて回す人影の左右に、火の輪が二つ。前で重なり、火種が白く灼ける
    ic = Icon(ink(SC, 181, (32, 34), 'wash', power=.7, rmp='#0c0812 #1e1020 #3a182c #5e2430 #8a3a34 #b86444'))
    KG = ramp('#06040a #120c18 #241626 #3e2230')
    NW = ramp('#2a1608 #5e3a1a #a4743a #dcb468')

    def wa(c, R, a0, a1, w):
        """火の輪: 尾から頭へ太り、色が灼けていく"""
        t = np.linspace(0, 1, 40)
        a = np.radians(a0 + (a1 - a0) * t)
        p = [(c[0] + R[0] * math.cos(v), c[1] + R[1] * math.sin(v)) for v in a]
        return Ribbon(p, [w * (.10 + .90 * x ** .8) for x in t]), p[-1], a[-1]
    rings = (((20.5, 33), (16.0, 22), 22, 240, 8.2), ((43.5, 35), (16.0, 22), 158, -54, 8.2))
    back = []
    for c, R, a0, a1, w in rings:
        r, head, an = wa(c, R, a0, a1, w)
        back.append((c, R, r, head, an))
        ic.glow(r.mask, '#ff5a1c', 9, .45)
    # 人影
    k = Layer()
    m = union(oval((32, 24), 4.6, 5.0, 0), poly([(26.4, 30), (37.6, 30), (38.6, 44), (41, 64), (23, 64), (25.4, 44)]))
    m = union(m, Ribbon([(28, 32), (22, 33), (18, 29)], [4.4, 4.0, 3.2]).mask, Ribbon([(36, 32), (42, 34), (46, 31)], [4.4, 4.0, 3.2]).mask)
    m = union(m, Ribbon([(33, 29), (40, 25), (45, 27), (50, 23)], [3.0, 3.6, 2.8, .6]).mask)
    k.fill(m, KG, np.clip(.10 + .5 * (np.abs(XX - 32) > 4.4) * (YY > 29), 0, .9), line=.6, ink='#06040a', thr=.4)
    k.rim('#ff8a3c', .35)
    ic.put(k)
    for (c, R, r, head, an), hand in zip(back, ((18, 29), (46, 31))):
        l = Layer()
        n = Ribbon([hand, ((hand[0] + head[0]) / 2 + 1.5, (hand[1] + head[1]) / 2 + 2.5), head], [2.2, 2.4, 2.6])
        l.fill(n.mask, NW, np.clip(.66 - .4 * n.v - .3 * (np.mod(n.s, 3) < 1), .05, .95), line=.8, ink='#120808')
        l.fill(r.mask, P.FIRE, np.clip(.12 + .86 * r.u ** .9 - .34 * np.abs(r.v) ** 1.5 + .10 * np.sin(r.s * .9 + r.v * 2), .05, .99), line=.9, ink='#5a0c16', thr=.42)
        core = Ribbon([(c[0] + R[0] * math.cos(x), c[1] + R[1] * math.sin(x)) for x in np.linspace(an - (1.9 if c[0] < 32 else -1.9), an, 16)], list(np.linspace(.2, 2.6, 16)))
        l.fill(core.mask, P.FIRE, .995, thr=.42)
        ic.put(l, shadow=.35)
        s = Layer()
        for a, L in ((0, 7), (90, 6), (180, 7), (270, 6), (45, 3.4), (135, 3.4), (225, 3.4), (315, 3.4)):
            v = np.array((math.cos(math.radians(a)), math.sin(math.radians(a))))
            s.fill(Ribbon([head, (head[0] + v[0] * L, head[1] + v[1] * L)], [2.8, .3]).mask, P.FIRE, .995, thr=.36)
        s.fill(disc(head, 2.4), P.FIRE, .999)
        ic.put(s)
        ic.glow(disc(head, 4), '#ffb050', 8, .6)
    embers(ic, (32, 12), 26, 12, 270, 120, 9, rmin=.5)
    return ic
