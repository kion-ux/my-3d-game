"""秘伝。墨染流は、暗い墨の地に紙の白と濃墨、差し色は朱ひとつ。"""
from nkicon import *

SC = 'hiden'
INKC = '#0a090e'
GROUND = ramp('#0d0b10 #1a1518 #2c2022 #44302e #64483f #8a6a58')
KAMI = ramp('#3c3844 #6e6a74 #a49c9c #d2c8b8 #efe7d6 #fffdf4')
SUMI = ramp('#050408 #0e0d13 #1b1a22 #302e3a #5a5666')
SHU = ramp('#3a0a0e #7c1a18 #b8301f #e2583a #f59a72')


def both(l, m, r, t, **k):
    """左右対称に置く"""
    for q, u in ((m, t), (m[:, ::-1], t[:, ::-1] if hasattr(t, 'shape') else t)):
        l.fill(q, r, u, **k)


@icon('hiden/sumi_tora')
def sumi_tora():
    # 大筆の弧を破って吼える墨の虎。正面、少し下から
    ic = Icon(ink(SC, 21, (32, 30), 'burst', 0, power=1.15, rmp=GROUND))
    b = Layer()
    arc = Ribbon([(5, 57), (3, 34), (13, 12), (34, 4), (53, 13), (61, 33), (57, 49)], [6, 11, 12, 12, 10, 7, 2])
    hair = streak(30, 14, 1.0, 5)
    m = arc.mask * np.clip(1.25 - np.clip(arc.u - .55, 0, 1) * 2.2 * (hair > .52), 0, 1)
    b.fill(m, SHU, .46 - arc.v * .30 + (hair - .5) * .4, line=.6, ink=INKC)
    ic.put(b, shadow=.4)
    l = Layer()
    # 頬の毛
    for y, x, w in ((27, 6.5, 7), (35, 5.0, 8), (43, 8.0, 8), (50, 14, 7)):
        t = Ribbon([(24, y - 1), (15, y), (x, y + 5)], [w, w * .8, .4])
        both(l, t.mask, KAMI, .52 - t.v * .2, line=.7, ink=INKC)
    # 耳
    e = blob([(13, 24), (9, 12), (15, 6), (23, 9), (26, 18)])
    both(l, e, SUMI, inflate(e, 5) * .8, line=.8, ink=INKC)
    e = blob([(15, 21), (13, 13), (16, 10), (21, 13), (23, 18)])
    both(l, e, KAMI, .46)
    # 顔
    f = blob([(32, 11), (44, 13), (52, 23), (53, 34), (47, 44), (40, 47), (24, 47), (17, 44), (11, 34), (12, 23), (20, 13)])
    l.fill(f, KAMI, np.clip(inflate(f, 11) * .62 + .30 - (YY - 26) * .006, 0, 1), line=.9, ink=INKC)
    # 開いた口
    mo = blob([(32, 40), (41, 41), (46, 47), (43, 57), (32, 61), (21, 57), (18, 47), (23, 41)])
    l.fill(mo, SHU, .30 - (YY - 50) * .035, line=1.1, ink=INKC)
    to = blob([(32, 50), (37, 52), (38, 58), (32, 60.5), (26, 58), (27, 52)])
    l.fill(to, SHU, .74 - np.abs(XX - 32) * .03, line=.5, ink=INKC)
    j = blob([(20, 52), (24, 58), (32, 60), (40, 58), (44, 52), (44, 59), (38, 63.5), (26, 63.5), (20, 59)])
    l.fill(j, KAMI, .62, line=.7, ink=INKC)
    for p in ([(20.6, 43), (25.6, 43), (23.6, 54.5, 1)], [(27.6, 43.5), (30.4, 43.5), (29.2, 47.4, 1)], [(23.4, 59), (27, 59), (25.0, 52.4, 1)]):
        both(l, poly([q[:2] for q in p]), KAMI, .97, line=.6, ink=INKC)
    # 鼻づら
    z = blob([(32, 33.5), (40, 35), (45, 40), (41, 45.6), (34.4, 44.2), (32, 42.6), (29.6, 44.2), (23, 45.6), (19, 40), (24, 35)])
    l.fill(z, KAMI, np.clip(inflate(z, 5) * .5 + .52, 0, .99), line=.7, ink=INKC)
    n = blob([(27.4, 31.2), (32, 30.4), (36.6, 31.2), (35.2, 35.2), (32, 37.6), (28.8, 35.2)])
    l.fill(n, SUMI, inflate(n, 3) * .9, line=.5, ink=INKC)
    # 目: 塗り残した紙。まわりを一筆で囲む
    both(l, blob([(13.4, 21.6, 1), (20, 21.4), (28.2, 28.6, 1), (22.0, 30.0), (16, 27.8)]), SUMI, .22)
    both(l, blob([(16.2, 24.0, 1), (20.6, 23.8), (26.0, 28.0, 1), (21.6, 28.4), (18, 26.8)]), KAMI, .99)
    both(l, disc((21.9, 26.2), 1.15), SUMI, .1)
    # 縞: 額の三筋と、頬・目尻の払い
    st = [([(32, 9.5), (32, 15), (32, 23)], [1.0, 3.4, .3])]
    for p, w in st:
        l.fill(Ribbon(p, w).mask, SUMI, .2)
    for p, w in (([(29.8, 13), (24.6, 13.4), (19.6, 17.6)], [.4, 2.8, .4]), ([(30, 18), (25.6, 18), (21.4, 20.6)], [.4, 2.4, .3]), ([(12.4, 29.6), (16.4, 32.2), (20.8, 32.6)], [2.6, 2.6, .3]), ([(12.4, 36), (16.4, 38), (19.6, 37.6)], [2.8, 2.4, .3]),
                 ([(7.0, 40.0), (12, 39.6), (16, 40.4)], [.4, 2.2, .4]), ([(12.0, 48.6), (15.6, 46.4), (19, 45.6)], [.4, 2.2, .3])):
        both(l, Ribbon(p, w).mask, SUMI, .2)
    for x, y in ((24.6, 39.4), (27.4, 41.2), (23.6, 42.4)):
        both(l, disc((x, y), .62), SUMI, .3)
    l.rim('#fffdf4', .45)
    ic.glow(l.hi, '#c84830', 9, .45)
    l.outline(INKC, 1.2)
    ic.put(l, shadow=.35)
    # 破った弧から飛ぶ墨
    d = Layer()
    for x, y, r in ((6, 17, 1.7), (57, 57, 2.0), (52, 6, 1.4), (9, 60, 1.6), (60, 23, 1.0), (24, 3.4, 1.0)):
        d.fill(disc((x, y), r), SUMI, inflate(disc((x, y), r), r) * .9, line=.3, ink=INKC)
    ic.put(d)
    return ic


# ---------------------------------------------------------------- 緋龍流: 焦げた臙脂の地に、緋と金。炎の先だけ白金
HIGR = ramp('#12060c #2a0b14 #4e1218 #7e1f1c #a83a22 #cc6a34')
HI = ramp('#2a060e #6a0f16 #a81a1a #dc3a1e #f4742a #f8ac44 #ffdc88 #fffbe8')
HAGANE = ramp('#1b1d2e #465063 #8d9aa3 #cfd8d8 #ffffff')
KIN = ramp('#3a1c18 #7c4620 #c08a34 #ecc864 #fff6cc')
HIINK = '#1a060c'


def yari(l, tail, tip, w=3.4, wing=11.0, streamers=()):
    """緋龍槍。tail=石突 tip=穂先。streamers=首から流れる帯の点列"""
    a, b = np.array(tail, float), np.array(tip, float)
    d = (b - a) / np.linalg.norm(b - a)
    q = np.array([-d[1], d[0]])
    L = np.linalg.norm(b - a)
    p = lambda u, v=0: tuple(a + d * u + q * v)
    neck = L - w * 5.2
    for i, s in enumerate(streamers):
        r = Ribbon([p(neck)] + list(s), [w * .8] + [w * 1.5] * (len(s) - 1) + [w * .5])
        l.fill(r.mask, HI, .30 + .10 * (i % 2) + .10 * np.sin(r.u * 9 + i) - r.v * .10, line=.7, ink=HIINK)
        l.fill(r.mask * (np.abs(r.v) > .62), KIN, .62)
    s = line([p(0), p(neck)], w)
    l.fill(s, SUMI, inflate(s, w * .6) * .8, line=.7, ink=HIINK)
    for u in (0, neck * .34, neck * .62, neck - w * .9):
        m = line([p(u), p(u + w * .8)], w * 1.35)
        l.fill(m, KIN, inflate(m, w * .7) * .95, line=.6, ink=HIINK)
    for k in (1, -1):
        for u, g, bw in ((neck + w * .9, wing, w * .95), (neck + w * 1.5, wing * .66, w * .8)):
            r = Ribbon([p(u - w * .3, k * w * .2), p(u + w * .4, k * g * .5), p(u + w * 1.2, k * g * .85), p(u + w * 2.8, k * g)], [bw, bw, bw * .7, .4])
            l.fill(r.mask, HAGANE, (.80 if k * q[1] < 0 else .52) - r.v * .16, line=.7, ink=HIINK)
    h = blob([p(neck, -w * .42) + (1,), p(neck + w * 2.6, -w * .52), p(L, 0) + (1,), p(neck + w * 2.6, w * .52), p(neck, w * .42) + (1,)])
    v = (XX - a[0]) * q[0] + (YY - a[1]) * q[1]
    l.fill(h, HAGANE, np.where(v * q[1] < 0, .95, .58), line=.7, ink=HIINK)


@icon('hiden/hirin')
def hirin():
    # 斜め上から見た三重の炎の輪。中心を槍が貫く
    ic = Icon(ink(SC, 33, (32, 34), 'burst', 0, power=1.0, rmp=HIGR))
    l, f = Layer(), Layer()
    rng = np.random.default_rng(4)
    for i, (r, w) in enumerate(((29, 9.5), (19.5, 7.5), (10.5, 5.5))):
        ry = r * .56
        for half_, lay in ((0, l), (1, f)):
            t = []
            for a in np.arange(0 if half_ else 180, 180 if half_ else 360, 15 + i * 6):
                p0 = arc((32, 36), r, a, a + 30, 5, ry=ry)
                k = r * .22 + rng.uniform(0, 3.5)
                t.append(([tuple(q) for q in p0[:4]] + [(p0[4][0] * 1.06 - 1.9, p0[4][1] - k)], w * rng.uniform(.85, 1.15)))
            flame(lay, t, rmp=HI, seed=3 + i, gain=1.05, cool=.55, line=.7, amp=1.0)
    ic.glow(np.clip(l.hi + f.hi, 0, 1), '#ff4a14', 10, .6)
    ic.put(l, shadow=.2)
    s = Layer()
    yari(s, (17, 58), (45, 3), 3.2, 11)
    ic.put(s, shadow=.4)
    ic.put(f, shadow=.2)
    ic.sparks([(50, 12), (13, 20), (57, 44)])
    return ic


@icon('hiden/tentou_yari')
def tentou_yari():
    # 天から落ちて突き立つ槍と、根元から昇る火柱
    ic = Icon(ink(SC, 41, (32, 52), 'burst', -90, power=1.2, rmp=HIGR))
    b = Layer()
    t = [([(32 + x, 62), (32 + x * 1.25, 44), (32 + x * .9 + q, 26), (32 + x * 1.3 - q, y)], w) for x, y, w, q in
         ((-17, 17, 11, 3), (17, 14, 11, -3), (-9, 3, 13, -3), (10, 1, 13, 3), (0, -4, 16, 2))]
    flame(b, t, rmp=HI, seed=9, gain=.92, cool=.62, line=.8, amp=1.8, cell=8)
    ic.glow(b.hi, '#ff4a14', 12, .8)
    ic.put(b, shadow=.2)
    l = Layer()
    yari(l, (36, 3), (29, 57), 4.2, 14, streamers=([(20, 34), (14, 24), (15, 14), (9, 4)], [(44, 34), (50, 25), (47, 15), (55, 5)]))
    l.rim('#fff0c0', .5)
    ic.put(l, shadow=.45)
    g = Layer()
    for x, w, h in ((14, 9, 9), (25, 9, 7), (40, 10, 7), (51, 9, 10)):
        m = blob([(x - w, 64), (x - w * .5, 64 - h), (x + w * .3, 64 - h * .7), (x + w, 64)])
        g.fill(m, GROUND, inflate(m, 4) * .55, line=.7, ink=HIINK)
    ic.put(g)
    ic.sparks([(50, 40), (12, 30)])
    return ic


@icon('hiden/hiryuu_tenshou')
def hiryuu_tenshou():
    # 緋の龍が顎を開き、白い珠を溜める
    ic = Icon(ink(SC, 52, (17, 40), 'burst', 0, power=1.35, rmp=HIGR))
    m = Layer()
    flame(m, [([(46, 30), (52, 18), (58, 10), (66, 2)], 14), ([(48, 36), (58, 30), (62, 22), (70, 18)], 14), ([(46, 44), (58, 46), (64, 40), (72, 38)], 15), ([(40, 52), (52, 58), (60, 56), (70, 58)], 15), ([(40, 22), (42, 12), (50, 5), (52, -4)], 11)], rmp=HI, seed=5, gain=.80, cool=.5, line=.9, amp=1.7)
    ic.glow(m.hi, '#ff3a10', 12, .7)
    ic.put(m, shadow=.2)
    l = Layer()
    dragon_head(l, at=(36, 31), scale=1.18, flip=True, rmp=HI, horn=KIN, bias=-.06)
    ic.put(l, shadow=.45)
    c = (12.5, 45)
    ic.glow(disc(c, 8), '#ffd890', 14, 1.)
    o = Layer()
    o.fill(disc(c, 7.6), HI, np.clip(1.25 - np.sqrt((XX - c[0]) ** 2 + (YY - c[1]) ** 2) / 11, 0, .999), line=.6, ink='#a81a1a')
    for a, r, s in ((20, 14, 1.7), (75, 12, 1.4), (150, 13, 1.6), (205, 15, 1.9), (265, 13.5, 1.5), (318, 17, 1.4)):
        q = (c[0] + r * math.cos(math.radians(a)), c[1] + r * math.sin(math.radians(a)))
        o.fill(disc(q, s), HI, inflate(disc(q, s), s) * .6 + .28, line=.4, ink=HIINK)
    ic.put(o)
    return ic
