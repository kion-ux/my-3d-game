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
