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
