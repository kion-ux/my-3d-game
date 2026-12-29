"""熔遁。墨と焦げ茶の地に、黒い殻と灼けた割れ目。炎の舌は描かず、垂れる・割れる・固まる形で火遁と分ける。"""
from nkicon import *
from nkicon.more_1 import *

SC = 'yoton'
INKC = '#0c0508'
KARA = ramp('#0f0b10 #1e181d #342b2e #51443f #786659 #a99078 #dcc49e')   # 冷えた殻
YU = ramp('#4a0a0a #96180c #d83c0c #ff7412 #ffb02c #ffe676 #fffde0')     # 溶けた岩


def tama(l, c, r, seed=0, tail=None, crust=.62, squash=1.):
    """熔岩の玉: 灼けた芯の上に、割れて浮いた殻の板。"""
    rng = np.random.default_rng(seed)
    n = 11
    m = blob([(c[0] + math.cos(a) * r * k, c[1] + math.sin(a) * r * k * squash) for a, k in ((i / n * 2 * math.pi, rng.uniform(.92, 1.08)) for i in range(n))])
    if tail is not None:
        m = union(m, tail)
    l.fill(m, YU, np.clip(.62 + .34 * radial(c, r * 1.1) + .10 * (noise(5, seed, 2) - .5), 0, .96), line=1.0, ink=INKC)
    # 殻の板: 頭の側を覆い、割れ目だけが灼ける。尾の側は溶けたまま
    d = disc((c[0] + r * .10, c[1] - r * .10), r * .93) * m
    rock(l, warp(d, r * .10, 5, seed), KARA, seed + 3, cells=7 if r > 9 else 3, line=0, ink=INKC, glow=YU, crack=.75, bias=-.02)
    return m


def tare(l, p, w, line=.9):
    """垂れて伸びる糸"""
    r = Ribbon(p, w)
    l.fill(r.mask, YU, np.clip(.62 - .22 * r.v, 0, .95), line=line, ink=INKC)
    return r.mask


@icon('yoton/yougandan')
def yougandan():
    # 左下の口から、糸を引いて飛ぶ三つの玉
    ic = Icon(ink(SC, 3, (42, 22), 'slash', -38, power=1.1))
    l = Layer()
    ic.glow(disc((41, 25), 15), '#ff5a14', 18, .85)
    tare(l, [(3, 57), (13, 50), (22, 47.5), (33, 36)], [5.2, 2.2, 1.6, 7])
    tare(l, [(44, 38), (45, 46), (44.6, 51)], [5.4, 1.4, 3.0])
    l.fill(disc((44.6, 53), 2.4), YU, .72, line=.8, ink=INKC)
    tama(l, (41, 25), 15.2, 5, Ribbon([(27, 41), (33, 33), (41, 25)], [3, 14, 24]).mask)
    tama(l, (16, 16.5), 6.6, 8, Ribbon([(8, 26), (12, 21), (16, 16.5)], [1.4, 6, 11]).mask)
    tama(l, (15, 35.5), 5.0, 2, Ribbon([(8, 43), (12, 39), (15, 35.5)], [1.2, 4.6, 8]).mask)
    l.rim('#ffd9a0', .35)
    l.outline(INKC, 1.2)
    ic.put(l, shadow=.3)
    ic.sparks([(58, 9, 1), (28, 7, 1), (57, 43, 1), (22, 27, 1), (6, 10, 1), (38, 50, 1), (55, 56, 1)], '#fff0b0', '#ff7a20')
    return ic


@icon('yoton/daifunka')
def daifunka():
    ic = Icon(ink(SC, 12, (32, 20), 'burst', power=1.15))
    # 火口から放射に飛ぶ噴き上げ
    ic.glow(oval((32, 26), 14, 16), '#ff5010', 20, .95)
    s = Layer()
    # 煙は風に千切れて右へ低く流れる
    smoke(s, [(41, 14, 7), (50, 9, 8), (60, 12, 8.6), (56, 22, 6, -.06), (63, 25, 6.4, -.08)], ramp('#160f14 #281c20 #41302f #644a42 #92705a #c49a78'), seed=4, ink=INKC)
    s.tint(both(disc((32, 26), 27), s.hi), '#ff5a18', .5, 'screen')
    ic.put(s)
    l = Layer()
    for p, w in (([(32, 38), (31, 22), (32, 6)], [9, 11, 1.5]), ([(31, 36), (24, 20), (15, 14)], [7, 6, 1.2]), ([(33, 36), (41, 20), (51, 16)], [7, 6, 1.2]), ([(30, 36), (18, 26), (9, 33)], [6, 4.4, 1.6]), ([(34, 36), (47, 27), (56, 35)], [6, 4.4, 1.6])):
        tare(l, p, w)
    ic.put(l)
    m = Layer()
    yama = poly([(1, 62), (12, 50), (19, 41), (23.5, 34), (28, 35.4), (32, 34.4), (37, 35.6), (41, 33.6), (46, 42), (53, 50.5), (63, 62)])
    rock(m, warp(yama, 1.0, 6, 3), KARA, 6, cells=9, line=1.1, ink=INKC, glow=P.LAVA)
    for p, w in (([(31, 34), (29, 42), (33, 50), (30, 62)], [7, 4.6, 5.4, 8]), ([(39, 35), (43, 44), (49, 52), (52, 62)], [3.4, 2.6, 3, 4]), ([(25, 36), (21, 45), (15, 54), (13, 62)], [3.4, 2.4, 2.8, 4])):
        tare(m, p, w)
    m.rim('#ffb070', .4)
    ic.put(m, shadow=.2)
    ic.sparks([(8, 6, 1), (57, 6, 2), (46, 25, 1), (19, 24, 1), (32, 2, 1), (61, 42, 1), (4, 44, 1)], '#fff0b0', '#ff6a18')
    return ic


@icon('yoton/yougan_kyojin')
def yougan_kyojin():
    # 池から頭と両の拳を出した、岩の大坊主
    ic = Icon(ink(SC, 23, (32, 24), 'swirl', power=1.0))
    ic.glow(oval((32, 54), 30, 9), '#ff5a14', 16, .9)
    l = Layer()
    atama = blob([(14, 47), (12, 32), (16, 17), (26, 9), (38, 9), (48, 17), (52, 32), (50, 47)])
    rock(l, atama, KARA, 9, cells=10, line=1.2, ink=INKC, glow=P.LAVA, bias=.04)
    # 眉の庇
    for g in (-1, 1):
        l.fill(poly([(32 + g * 2, 31), (32 + g * 16, 23.5), (32 + g * 18.5, 27.5), (32 + g * 4, 34)]), KARA, .60, line=.9, ink=INKC)
        e = blob([(32 + g * 4.5, 34.4), (32 + g * 10, 30.6), (32 + g * 15, 31), (32 + g * 11, 35.6)])
        l.fill(e, YU, .92, line=.9, ink=INKC)
        l.fill(disc((32 + g * 9, 33), 1.5), KARA, .02)
    # への字の口。中は火
    k = blob([(19, 49), (24, 43), (32, 41), (40, 43), (45, 49), (38, 47.6), (32, 47), (26, 47.6)])
    l.fill(k, YU, np.clip(.95 - .05 * (YY - 41), 0, 1), line=1.1, ink=INKC)
    for x in (25.5, 32, 38.5):
        l.fill(poly([(x - 2, 42.4), (x + 2, 42.4), (x, 47)]), KARA, .72, line=.6, ink=INKC)
    # 頭の火口
    l.fill(oval((32, 10), 7, 2.6), YU, .9, line=.9, ink=INKC)
    l.rim('#ffc890', .4)
    ic.put(l, shadow=.25)
    f = Layer()
    for x, g in ((8.5, 1), (55.5, -1)):
        rock(f, blob([(x - 8, 58), (x - 8, 45), (x - 3, 39.6), (x + 4, 39.8), (x + 8, 46), (x + 8, 58)]), KARA, int(x), cells=6, line=1.1, ink=INKC, glow=P.LAVA, bias=.07)
    ike = poly([(0, 56), (10, 54), (22, 56.4), (34, 54.4), (46, 56.6), (56, 54), (64, 56), (64, 64), (0, 64)])
    f.fill(warp(ike, .8, 5, 2), YU, np.clip(.80 - .06 * (YY - 54) + (noise(5, 7, 2) - .5) * .5, 0, .98), line=1., ink=INKC)
    f.rim('#ffe0a0', .4)
    ic.put(f)
    ic.sparks([(32, 3, 2), (25, 5, 1), (40, 4, 1), (5, 20, 1), (58, 16, 1), (54, 9, 1), (10, 9, 1)], '#fff0b0', '#ff7a20')
    return ic


@icon('yoton/jigokugama')
def jigokugama():
    # 鬼の顔を鋳込んだ大釜。煮えこぼれる熔岩と、縁を越えて出る手
    ic = Icon(ink(SC, 91, (32, 18), 'wash', power=1.0))
    ic.glow(oval((32, 20), 25, 13), '#ff5a14', 18, .95)
    T = ramp('#08090f #1c1f2a #3a404e #6a7282 #a8b0bc #e4e8ee')
    L = ramp('#4a0c06 #a81e08 #ec5a12 #ffa836 #ffe890 #fffbe4')
    # 奥の縁
    b = Layer()
    b.fill(oval((32, 24.6), 27.4, 8.6), T, np.clip(.46 + .01 * (XX - 32), .1, .8), line=1.1, ink='#050308')
    b.fill(oval((32, 25.4), 23.6, 6.4), L, np.clip(.60 + .5 * (noise(5, 7, 3) - .3) - .02 * np.abs(XX - 32), .1, .98), line=.8, ink='#4a0c06')
    ic.put(b)
    # 立ち上がる火
    k = Layer()
    for p, w in (([(21, 28), (18.6, 20), (22, 11)], (6.2, 5.0, .4)), ([(32, 28), (29.4, 17), (34, 3.5)], (9, 6.6, .4)), ([(43, 28), (46, 20), (42.4, 12)], (6.0, 4.6, .4)), ([(27, 28), (25.4, 22), (27, 15.6)], (4.6, 3.4, .3)), ([(38, 28), (39.6, 21), (38, 14)], (4.6, 3.4, .3))):
        r = Ribbon(p, list(w))
        k.fill(r.mask, L, np.clip(.96 - .50 * r.u - .26 * np.abs(r.v), .1, .99))
    k.outline('#7a1406', .8)
    ic.put(k)
    # 胴
    f = Layer()
    body = blob([(5.4, 27, 1), (32, 33.6), (58.6, 27, 1), (59.4, 38), (55, 50), (45, 58.6), (32, 60.6), (19, 58.6), (9, 50), (4.6, 38)])
    h = np.hypot((XX - 21) / 34, (YY - 32) / 32)
    f.fill(body, T, np.clip(.66 - .50 * h + .05 * np.sin(YY * 1.3) * (np.abs(XX - 32) > 19), .06, .9), line=1.3, ink='#050308')
    rim = cut(blob([(3.2, 24, 1), (32, 31.4), (60.8, 24, 1), (60.8, 28.4, 1), (32, 36.6), (3.2, 28.4, 1)]))
    f.fill(rim, T, np.clip(.74 - .012 * np.abs(XX - 20), .2, .95), line=1.1, ink='#050308')
    # 角
    for g in (-1, 1):
        r = Ribbon([(32 + 15 * g, 30), (32 + 22 * g, 22), (32 + 21 * g, 11.5)], [5.6, 4.6, .6])
        f.fill(r.mask, T, np.clip(.56 + .24 * (-g * r.v) + .1 * r.u, .1, .95), line=1.1, ink='#050308')
        f.fill(r.mask * (r.u > .74), L, np.clip(.4 + 1.6 * (r.u - .74), .3, .95))
        # 眉
        f.fill(Ribbon([(32 + 3.4 * g, 43), (32 + 10 * g, 38.6), (32 + 19.5 * g, 37.2)], [4.4, 4.8, 1.6]).mask, T, .80, line=1.1, ink='#050308')
    # 目
    for g in (-1, 1):
        e = blob([(32 + 4.4 * g, 46.6, 1), (32 + 9 * g, 41.8), (32 + 16.6 * g, 42.4, 1), (32 + 13 * g, 48.0), (32 + 8 * g, 48.4)])
        f.fill(e, ramp('#c85a08 #ffc838 #fff4a8'), np.clip(.98 - .05 * np.hypot(XX - 32 - 10 * g, YY - 45), .3, .99), line=1.1, ink='#050308')
        f.fill(disc((32 + 9.2 * g, 45), 1.7), '#120608 #301010', .2)
    ic.glow(oval((32, 45), 14, 3), '#ffb030', 7, .55)
    # 鼻
    f.fill(union(oval((32, 48.6), 4.4, 3.2), oval((27.6, 50), 2.6, 2.0), oval((36.4, 50), 2.6, 2.0)), T, np.clip(.86 - .07 * (YY - 45), .2, .95), line=.9, ink='#050308')
    # 口と牙。奥が灼けている
    m = blob([(17.6, 53, 1), (25, 53.4), (32, 54.6), (39, 53.4), (46.4, 53, 1), (42, 58.4), (32, 60), (22, 58.4)])
    f.fill(m, L, np.clip(.62 + .02 * (YY - 54) - .02 * np.abs(XX - 32), .2, .9), line=1.2, ink='#050308')
    for x, d, w in ((21.4, 1, 3.4), (42.6, 1, 3.4), (26.4, -1, 3.0), (37.6, -1, 3.0), (32, 1, 2.4)):
        y = 53.4 if d > 0 else 59.6
        f.fill(poly([(x - w * .5, y), (x + w * .5, y), (x, y + 4.6 * d)]), P.BONE, .92, line=.8, ink='#050308')
    f.outline('#050308', 1.3)
    ic.put(f)
    # 煮えこぼれ
    s = Layer()
    for p, w in (([(12, 27.4), (11, 33), (12.4, 40.6)], (3.4, 2.6, 3.2)), ([(50, 28), (51.4, 32), (50.8, 37)], (3.0, 2.2, 2.8))):
        r = Ribbon(p, list(w))
        s.fill(r.mask, L, np.clip(.88 - .30 * r.u - .2 * np.abs(r.v), .2, .98), line=.9, ink='#4a0c06')
    ic.put(s)
    # 縁を掴む鬼の手
    t = Layer()
    for i, x in enumerate((26, 30, 34, 38)):
        r = Ribbon([(x - (i - 1.5) * .4, 29.6), (x, 34.2), (x + (i - 1.5) * .5, 39.4)], [3.4, 3.2, 1.0])
        t.fill(r.mask, ramp('#140a0c #3c2624 #7a5046 #b88468'), np.clip(.72 - .3 * r.v - .1 * r.u, .1, .95), line=1.0, ink='#050308')
        t.fill(r.mask * (r.u > .72), L, .80)
    t.fill(blob([(23.6, 31), (26, 26.6), (38, 26.6), (40.6, 31), (32, 33)]), ramp('#140a0c #3c2624 #7a5046 #b88468'), np.clip(.70 - .05 * (YY - 27), .1, .95), line=1.0, ink='#050308')
    t.outline('#050308', 1.2)
    ic.put(t)
    ic.sparks([(12, 14, 1), (52, 9, 2), (25, 6, 1), (44, 5, 1)], '#fff0b0', '#ff7a20')
    return ic
