"""影遁。"""
from nkicon import *
from nkicon.more_1 import *

SC = 'eiton'
INKC = '#06040e'
YORU = ramp('#04051a #080b2c #101648 #1e2c74 #3c58b0 #86a8ea #e4eeff')     # 夜空
YUU = ramp('#7a4a6a #b87080 #e8a088 #f6caa0 #fdeccc #fffaf0')              # 褪せた夕空
HOSHI = ramp('#2a3c8c #5c86d8 #a8ccf8 #f6e6b0 #fffaf0')


def star(l, c, r, rmp=HOSHI, tone=.95, rot=0):
    """四つに尖る星"""
    p = []
    for i in range(8):
        a = np.radians(rot + i * 45)
        q = r if i % 2 == 0 else r * .26
        p.append((c[0] + q * np.sin(a), c[1] - q * np.cos(a)))
    l.fill(poly(p), rmp, tone)


@icon('eiton/hoshinomi')
def hoshinomi():
    """褪せた夕日の前に立つ、中が星空の巨人。両手の器から星がこぼれる"""
    ic = Icon(ink(SC, 11, (34, 22), 'calm', -30, power=1.0))
    s = disc((33, 25), 22.5)
    ic.glow(s, '#d88a80', 9, .55)
    l = Layer()
    l.fill(s, YUU, np.clip(.24 + .72 * grad((28, 48), (38, 4)), 0, .96))
    ic.put(l)
    b = Layer()
    head = blob([(27, 18), (28.5, 9), (35, 6), (41.5, 9), (43, 18), (39, 25), (31, 25)])
    body = blob([(5, 66), (5, 50), (10, 39), (22, 32), (29, 29), (31, 23), (39, 23), (41, 29), (48, 32), (57, 38), (61, 50), (61, 66)])
    scarf = Ribbon([(40, 28), (49, 25), (54, 28), (62, 21)], [5.2, 5.0, 3.6, .8]).mask
    m = union(head, body, scarf)
    lane = np.exp(-((((XX - 35) * .60 + (YY - 40) * .80) + 7 * (noise(9, 5) - .5)) / 6.0) ** 2)
    b.fill(m, YORU, np.clip(.10 + .62 * lane * (.45 + .9 * noise(5, 8)) + .10 * noise(14, 3), 0, .78))
    b.rim('#9cc4ff', .8)
    b.outline(INKC, 1.0)
    ic.put(b)
    # 星: 体の中だけに
    for x, y, r in ((33, 14, 2.8), (17, 46, 3.4), (49, 41, 2.8), (39, 34, 2.4)):
        k = Layer()
        star(k, (x, y), r)
        ic.put(k)
    ic.sparks([(38, 19, 0), (30, 20, 0), (25, 38, 0), (12, 54, 0), (45, 49, 0), (55, 47, 0), (53, 57, 0), (22, 52, 0), (31, 41, 0), (10, 45, 0), (36, 10, 0)], '#ffffff', '#a8ccff')
    # 掌の中の、ひときわ大きな星
    ic.glow(disc((32, 53), 6), '#ffd890', 12, .75)
    k = Layer()
    star(k, (32, 52), 8.5)
    ic.put(k)
    return ic


KAMI = ramp('#6a5030 #a08048 #d0b070 #ecd8a0 #faf0cc #fffbec')     # 褪せた紙
SUMI_ = ramp('#030206 #0a0712 #181024 #2c2040 #4a3868')
SHIRO = ramp('#8a6a54 #c8ac8c #ecdcbc #faf2dc #fffdf4')
SHU = ramp('#3a0a06 #8c2410 #d84a1c #ff9040 #ffd890')


def manako(ic, c, w, h, rot=0, iris=SHU, look=(0, 0), lash=0, lw=1.0):
    """横長の目。上まぶたが重い"""
    a = np.radians(rot)

    def q(x, y):
        return (c[0] + x * np.cos(a) - y * np.sin(a), c[1] + x * np.sin(a) + y * np.cos(a))
    m = blob([q(-w, .10 * h), q(-w * .5, -.70 * h), q(.1 * w, -h), q(w * .62, -.62 * h), q(w, .02 * h), q(w * .5, .62 * h), q(-.05 * w, .84 * h), q(-w * .55, .60 * h)])
    l = Layer()
    l.fill(m, SHIRO, np.clip(.82 - .5 * grad(q(0, h * .2), q(0, -h)), 0, .96))
    r = h * .86
    p = q(look[0] * w, look[1] * h)
    l.fill(np.minimum(disc(p, r), m), iris, np.clip(.30 + .60 * grad(q(0, -h), q(0, h)), 0, .95))
    b = disc(p, r * .46)
    l.fill(np.minimum(b, m), SUMI_, .05)
    l.outline(INKC, lw)
    ic.put(l)
    k = Layer()
    k.fill(Ribbon([q(-w * 1.12, .16 * h), q(-w * .5, -.74 * h), q(.1 * w, -1.06 * h), q(w * .64, -.66 * h), q(w * 1.16, .10 * h)], [.6, h * .34, h * .42, h * .34, .5]).mask, SUMI_, .10)
    ic.put(k)
    ic.sparks([(*q(look[0] * w - r * .34, look[1] * h - r * .36), max(0, int(h > 7)))], '#ffffff')


@icon('eiton/hyakume')
def hyakume():
    """墨の闇に、大きさの違う目がいっせいに開く。ひとつだけ大きい"""
    ic = Icon(ink(SC, 23, (32, 30), 'calm', 12, power=1.1))
    m = blob([(3, 32), (8, 14), (22, 5), (40, 4), (56, 12), (61, 30), (57, 48), (43, 59), (24, 60), (9, 50)])
    l = Layer()
    l.fill(m, SUMI_, np.clip(.16 + .42 * noise(7, 4) * grad((32, 60), (32, 2)), 0, .7))
    l.outline('#8a6cc0', .7)
    ic.put(l)
    ic.glow(disc((32, 33), 15), '#e06a30', 9, .5)
    ao, ki = ramp('#0a2030 #1c6a6c #48b090 #b0f0d0'), ramp('#3a2606 #8c6414 #dca42c #ffe690')
    manako(ic, (18, 14), 7.0, 4.0, -14, ki, (.25, .3), lw=.8)
    manako(ic, (46, 13.5), 8.2, 4.6, 12, ao, (-.2, .3), lw=.8)
    manako(ic, (10.5, 38), 5.0, 3.0, 10, ao, (.4, 0), lw=.7)
    manako(ic, (54.5, 40), 5.0, 3.0, -16, SHU, (-.4, 0), lw=.7)
    manako(ic, (20, 53), 6.4, 3.6, 8, SHU, (.2, -.3), lw=.8)
    manako(ic, (43.5, 54), 6.8, 3.8, -8, ki, (-.2, -.3), lw=.8)
    manako(ic, (32, 33), 18, 10.6, 0, SHU, (0, .02), lw=1.1)
    return ic


AKARI = ramp('#7a3410 #b86420 #e89c40 #ffce78 #ffecb0 #fffbe6')
KUROKI = ramp('#140a08 #2c1812 #4e2e20 #7a4c34')


@icon('eiton/shoujikage')
def shoujikage():
    """灯の透けた障子に、刀を振りかぶる影。紙が一筋裂けている"""
    ic = Icon(ink(SC, 31, (32, 30), 'calm', 0, power=1.0))
    l = Layer()
    m = poly([(6, 5), (58, 5), (58, 59), (6, 59)])
    ic.glow(m, '#e88a3c', 7, .6)
    l.fill(m, AKARI, np.clip(.98 - .74 * np.hypot((XX - 32) / 34, (YY - 36) / 36) ** 1.3 + .10 * (noise(6, 4) - .5), .05, .97))
    ic.put(l)
    # 影: 踏み込んで振りかぶる
    k = Layer()
    b = union(blob([(25, 17), (31, 13.5), (36.5, 17), (36, 24), (30, 26.5), (25.5, 23)]), blob([(24, 26), (33, 24.5), (39, 28), (38, 40), (27, 42), (22, 35)]),
              Ribbon([(28, 38), (20, 47), (13, 57)], [9, 7.5, 5]).mask, Ribbon([(34, 38), (43, 45), (44, 57)], [9, 7.5, 5.5]).mask, Ribbon([(26, 28), (19, 22), (23, 13)], [6, 5.2, 4.2]).mask, Ribbon([(36, 28), (31, 18), (24, 12.5)], [5.4, 4.6, 4]).mask)
    k.fill(b, SUMI_, .12)
    k.fill(Ribbon([(20, 15.5), (32, 8.6), (50, 7.5)], [2.6, 3.0, .7]).mask, SUMI_, .12)
    ic.put(k)
    # 組子
    w = Layer()
    for x in (21.6, 42.4):
        w.fill(poly([(x - .9, 6), (x + .9, 6), (x + .9, 52), (x - .9, 52)]), KUROKI, .42)
    for y in (18, 30, 42):
        w.fill(poly([(7, y - .8), (57, y - .8), (57, y + .8), (7, y + .8)]), KUROKI, .46)
    fr = [poly([(3, 3), (61, 3), (61, 7), (3, 7)]), poly([(3, 51), (61, 51), (61, 61), (3, 61)]), poly([(3, 3), (7.4, 3), (7.4, 61), (3, 61)]), poly([(56.6, 3), (61, 3), (61, 61), (56.6, 61)])]
    w.fill(union(*fr), KUROKI, np.clip(.62 - .3 * grad((32, 3), (32, 61)) + .14 * (noise(3, 9) - .5), .1, .9))
    w.outline(INKC, .8)
    ic.put(w)
    # 裂け目
    c = Ribbon([(37, 45), (47, 34), (58, 17)], [.6, 4.6, .6])
    ic.glow(c.mask, '#fff0c0', 5, .9)
    q = Layer()
    q.fill(c.mask, AKARI, .97)
    ic.put(q)
    return ic


AKAITO = ramp('#4a0a10 #8a1c18 #cc3a24 #f47848')
KURO = ramp('#050409 #100c1c #221a38 #4a3e74 #9a90d0 #f0ecff')


@icon('eiton/kagekiri')
def kagekiri():
    """黒い和鋏が、紙のようにめくれた影を足元から切り離す"""
    ic = Icon(ink(SC, 37, (32, 32), 'calm', -20, power=1.0))
    # めくれる影
    l = Layer()
    m = union(blob([(35, 10), (40, 5), (46, 6), (48, 12), (44, 17), (38, 16)]), blob([(33, 19), (43, 16.5), (52, 20), (55, 34), (48, 45), (39, 44), (34, 32)]), Ribbon([(50, 22), (57, 28), (59, 38)], [6, 5, 3]).mask)
    ic.glow(m, '#7a58d0', 6, .55)
    l.fill(m, KURO, np.clip(.24 + .34 * grad((34, 20), (56, 40)) + .10 * (noise(5, 8) - .5), .04, .62))
    l.rim('#b4a0ff', .8)
    l.outline(INKC, 1.0)
    ic.put(l)
    # 鋏: 左下の柄から右上へ
    a = np.radians(38)
    ox, oy = 13, 54

    def q(x, y, s):
        th = a + s * .20
        return (ox + x * np.cos(th) + y * np.sin(th), oy + x * np.sin(th) - y * np.cos(th))
    h = Layer()
    h.fill(Ribbon([q(-8, 14, -1), q(-8.4, 5, -1), (ox - 1.5, oy + 3.5), q(8.4, 5, 1), q(8, 14, 1)], [3.4, 3.8, 4.2, 3.8, 3.4]).mask, KURO, .46)
    h.outline(INKC, .9)
    ic.put(h)
    for s in (-1, 1):
        r = Layer()
        r.fill(Ribbon([q(s * 8.2, 8, s), q(s * 7.0, 18, s)], [6.2, 6.0]).mask, AKAITO, np.clip(.42 + .40 * (((XX + YY * .6) % 3.2) > 1.6), 0, 1))
        r.outline(INKC, .8)
        ic.put(r)
        b = Layer()
        bl = poly([q(s * 7.4, 17, s), q(s * 8.4, 28, s), q(s * 6.0, 42, s), q(s * .8, 54, s), q(s * .4, 20, s)])
        b.fill(bl, KURO, .40)
        b.fill(poly([q(s * 2.6, 20, s), q(s * 3.0, 34, s), q(s * .8, 54, s), q(s * .4, 20, s)]), KURO, .94)
        b.outline(INKC, .9)
        ic.put(b)
    ic.sparks([(41, 27, 2), (38, 31, 0), (45, 24, 0)], '#ffffff', '#c0a8ff')
    return ic


TSUCHI = ramp('#5a4a34 #8a744e #b89c6c #dcc698 #f4e8c8')


@icon('eiton/kagedokei')
def kagedokei():
    """地に刻まれた十二の印と、中心から伸びる細長い影の針"""
    ic = Icon(ink(SC, 41, (32, 32), 'calm', 30, power=.9))
    l = Layer()
    d = disc((32, 32), 28.5)
    l.fill(d, TSUCHI, np.clip(.62 + .22 * (noise(7, 6) - .5) - .24 * np.hypot(XX - 32, YY - 32) / 28, 0, .95))
    l.outline(INKC, 1.0)
    ic.put(l)
    k = Layer()
    rr = np.hypot(XX - 32, YY - 32)
    k.fill(((rr > 24.6) & (rr < 26.2)).astype(float), KURO, .16)
    for i in range(12):
        t = np.radians(i * 30)
        s, c = np.sin(t), -np.cos(t)
        big = i % 3 == 0
        r0, r1, w = (16.5, 25, 4.0) if big else (20.5, 25, 2.4)
        k.fill(Ribbon([(32 + s * r0, 32 + c * r0), (32 + s * r1, 32 + c * r1)], [w * .7, w]).mask, KURO if not big else AKAITO, .14 if not big else .55)
    ic.put(k)
    # 針: 中心の小さな人影から、右上へ。通った跡が扇に残る
    f = Layer()
    f.fill(poly([(32, 32), (41, 5.5), (49, 9.5), (55, 16.5)]), KURO, .34, .42)
    ic.put(f)
    h = Layer()
    h.fill(Ribbon([(25, 38), (32, 32), (46, 19.5), (52, 14)], [3.4, 5.4, 4.0, 3.0]).mask, KURO, .10)
    h.fill(poly([(48, 11), (61, 5), (55, 18)]), KURO, .10)
    h.rim('#a890ff', .8)
    h.outline(INKC, .9)
    ic.put(h)
    c = Layer()
    c.fill(disc((32, 32), 5.2), KURO, .30)
    c.fill(disc((32, 32), 2.4), AKAITO, .72)
    c.outline(INKC, .8)
    ic.put(c)
    return ic


@icon('eiton/kagemusubi')
def kagemusubi():
    """二人の影の裾が伸びて、真ん中で大きな蝶結びになる"""
    ic = Icon(ink(SC, 43, (32, 34), 'calm', 0, power=.95))
    for x, s in ((11, 1), (53, -1)):
        l = Layer()
        l.fill(union(disc((x, 9.5), 4.6), blob([(x - 6, 17), (x, 14), (x + 6, 17), (x + 5.4, 29), (x, 31), (x - 5.4, 29)])), KURO, .30)
        l.rim('#a890ff', .7)
        l.outline(INKC, .9)
        ic.put(l)
        t = Layer()
        t.fill(Ribbon([(x, 28), (x + s * 2, 36), (x + s * 12, 41), (32, 38)], [8, 5.4, 4.2, 4.6]).mask, KURO, .22)
        t.rim('#a890ff', .7)
        t.outline(INKC, .8)
        ic.put(t)
    for s in (-1, 1):
        o = Layer()
        o.fill(Ribbon([(32, 40), (32 + s * 5, 47), (32 + s * 13, 58)], [4.4, 5.6, 7.0]).mask, KURO, .34)
        o.rim('#b8a4ff', .8)
        o.outline(INKC, .9)
        ic.put(o)
    for s in (-1, 1):
        w = Layer()
        lp = blob([(32, 39), (32 + s * 9, 29), (32 + s * 19, 27), (32 + s * 23, 36), (32 + s * 18, 46), (32 + s * 8, 45)])
        w.fill(lp, KURO, np.clip(.30 + .40 * grad((32, 48), (32, 27)), 0, .8))
        w.fill(blob([(32 + s * 7, 39), (32 + s * 13, 34.5), (32 + s * 18, 34), (32 + s * 19, 38), (32 + s * 15, 41.5), (32 + s * 10, 41.5)]), KURO, .05)
        w.rim('#c8b8ff', .9)
        w.outline(INKC, 1.0)
        ic.put(w)
    k = Layer()
    k.fill(blob([(27, 35), (32, 33), (37, 35), (38, 41), (32, 45), (26, 41)]), KURO, .62)
    k.rim('#e4daff', .9)
    k.outline(INKC, 1.0)
    ic.put(k)
    return ic
