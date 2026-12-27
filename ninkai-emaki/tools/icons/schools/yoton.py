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
