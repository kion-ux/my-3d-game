"""雷遁の10枚。紺に近い青紫の地に、淡青→白熱の稲妻。差し色は肌・布の暖色を少しだけ。"""
from nkicon import *

SC = 'raiton'
INKC = '#0c0a2a'
BEAST = ramp('#1c1660 #3830a8 #5a5ae0 #7f92ff #aecaff #dcebff #ffffff')


def light_up(l, m, k=.5, col='#8c9cff'):
    l.tint(m, col, k, 'screen')


@icon('raiton/seiden')
def seiden():
    # 指先と相手の指先のあいだに走る小さな火花
    ic = Icon(ink(SC, 3, (38, 25), 'wash', power=1.2))
    h = Layer()
    t = hand(h, 'point', (9, 58), 42, 1.12, view='back')
    tip = t['index']
    light_up(h, disc(tip, 9), .5)
    h.rim('#c8d4ff', .55)
    h.outline(P.EDGE[SC])
    ic.glow(disc((42, 21), 9), '#5a5cff', 22, .7)
    ic.put(h)
    e = (51, 14)
    p = [tip, (36.4, 26.5), (39, 27.5), (41.8, 20.6), (45, 21.6), e]
    bolt(ic, [(p, [2.6, 2.2, 1.6]), ([(36.4, 26.5), (34, 21.5), (35.6, 17)], [1.3, .5]), ([(41.8, 20.6), (47, 26), (46.4, 30)], [1.3, .5]), ([(45, 21.6), (44, 15.6), (40.6, 12)], [1.2, .5])],
         gr=9, gs=.7, halo=1.4)
    flare(ic, e, 11, n=10, seed=4, rot=14)
    flare(ic, tip, 5, n=8, seed=2, rot=0, gs=.5)
    ic.sparks([(57, 25, 1), (43, 8, 1), (58, 8, 0), (36, 11, 1), (54, 30, 0), (30, 22, 0)], '#ffffff', '#6f7cff')
    return ic


@icon('raiton/raishin')
def raishin():
    ic = Icon(ink(SC, 12, (36, 26), 'slash', -52))
    base = (20, 51)

    def needles(l):
        pass
    tips = [((25.6, 35), (30.5, 2)), ((29.4, 38.4), (50, 9.5)), ((31.6, 43.2), (62, 27))]
    m = np.zeros((N, N), np.float32)
    h = Layer()
    for a, b in tips:
        a, b = np.array(a), np.array(b)
        d = (b - a) / np.linalg.norm(b - a)
        s = a - d * 7
        m = union(m, zig([s, a + (b - a) * .55, b], [1.2, 2.6, .4]))
    ic.glow(grow(m, 1), '#5a5cff', 12, .9)
    # 残像
    for (a, b), k in zip(tips, (1, 2, 3)):
        a, b = np.array(a), np.array(b)
        q = np.array([-(b - a)[1], (b - a)[0]]) / np.linalg.norm(b - a)
        for o in (3.2, -3.0):
            swoosh(ic, [tuple(b - (b - a) * .10 + q * o), tuple(a + (b - a) * .35 + q * o)], [1.2, 1.2, .5], P.BOLT, k, .7, .3, alpha=.8)

    def draw(l):
        for a, b in tips:
            a, b = np.array(a), np.array(b)
            d = (b - a) / np.linalg.norm(b - a)
            s = a - d * 7
            for w, t in ((6.0, .2), (4.0, .56), (2.2, .99)):
                l.fill(Ribbon([tuple(s), tuple(a + (b - a) * .4), tuple(b)], [w * .7, w, w * .7, .3]).mask, P.BOLT, t, thr=.42)
    t = hand(h, 'grip', base, 40, 1.12, holding=draw)
    light_up(h, disc((31, 35), 12), .35)
    h.rim('#c8d4ff', .5)
    h.outline(P.EDGE[SC])
    ic.put(h)
    q = [tuple(np.array(a) + (np.array(b) - np.array(a)) * .5) for a, b in tips]
    bolt(ic, [(jag(q[0], q[1], 4, 2.2, 3), [1.2, 1.2]), (jag(q[1], q[2], 4, 2.2, 7), [1.2, 1.2])], gr=0, halo=.8, mid=.2)
    for a, b in tips:
        ic.sparks([(b[0], b[1], 2)], '#ffffff', '#9db8ff')
    return ic


@icon('raiton/raiyari')
def raiyari():
    ic = Icon(ink(SC, 22, (40, 24), 'slash', -45, power=1.1))
    a, b = np.array((5., 59.)), np.array((55., 9.))
    d = (b - a) / np.linalg.norm(b - a)
    q = np.array([-d[1], d[0]])
    P0 = lambda s, o: tuple(a + d * s + q * o)
    shaft = [P0(-4, 0), P0(7, 2.2), P0(10, -2), P0(22, 1.6), P0(25, -1.6), P0(36, 2), P0(39, -2), P0(47, 0)]
    head = poly([P0(72, 0), P0(61, 3.4), P0(52, 6.0), P0(48.6, 4.6), P0(39, 10.4), P0(43, 3.2), P0(41, 0), P0(43, -3.2), P0(39, -10.4), P0(48.6, -4.6), P0(52, -6.0), P0(61, -3.4)])
    sm = zig(shaft, [1.6, 4.6, 5.0, 4.4])
    ic.glow(union(grow(sm, 1), head), '#5a5cff', 13, .95)
    # 投げる速さの筋
    for o, s0, s1, k in ((11, 6, 40, 1), (-11, 14, 44, 2), (16, 22, 40, 3), (-15.5, 2, 22, 4)):
        swoosh(ic, [P0(s1, o), P0((s0 + s1) / 2, o * .97), P0(s0, o)], [2.4, 2, .6], P.BOLT, k, .6, .34)
    bolt(ic, [(jag(P0(16, 0), P0(24, 17), 4, 3, 2), [1.6, .5]), (jag(P0(32, 0), P0(39, -17), 4, 3, 3), [1.6, .5]), (jag(P0(8, 0), P0(10, -13), 3, 3, 4), [1.4, .5])], gr=5, gs=.5, halo=1.1, mid=.3)
    l = Layer()
    allm = union(sm, head)
    l.fill(grow(allm, 1.0), P.BOLT, .22)
    l.fill(allm, P.BOLT, .56)
    l.fill(union(zig(shaft, [.6, 2.2, 2.6, 2.2]), poly([P0(69, 0), P0(61, 1.7), P0(52, 2.6), P0(46, 1), P0(46, -1), P0(52, -2.2), P0(61, -1.5)])), P.BOLT, .99)
    l.outline(INKC)
    ic.put(l)
    # 柄を握る手
    h = Layer()
    c = P0(26, 0)
    hand(h, 'grip', (c[0] - 2.6, c[1] + 12), 12, .86, elbow=6)
    light_up(h, disc(P0(28, 0), 9), .4)
    h.rim('#c8d4ff', .5)
    h.outline(P.EDGE[SC])
    ic.put(h)
    flare(ic, P0(68, 0), 6.4, n=8, seed=3, rot=0, gs=.6)
    return ic


@icon('raiton/rensarai')
def rensarai():
    ic = Icon(ink(SC, 33, (30, 30), 'ground', power=1.2))
    foes = [('float', 14, 28, 1.12, True), ('leap', 50, 33, 1.08, False), ('float', 28, 56, .9, True)]
    hit = [(13.5, 21), (49, 25.5), (28, 50)]
    for x, y, *_ in hit:
        ic.glow(oval((x, y + 6), 8, 12), '#6a74ff', 14, .62)
    for ps, x, y, s, fl in foes:
        l = Layer()
        ninja(l, ps, (x, y), s, flip=fl, rmp=P.CLOTH, scarf=None, bias=.04, band=False)
        light_up(l, disc(hit[foes.index((ps, x, y, s, fl))], 8), .4)
        l.rim('#dce6ff', .9)
        l.outline(INKC, 1.0)
        ic.put(l)
    segs = [((-3, 2), hit[0], 4.4, 4.6, 4), (hit[0], hit[1], 3.6, 5, 7), (hit[1], hit[2], 2.8, 4.6, 3), (hit[2], (62, 58), 1.8, 3.6, 8)]
    bs = []
    for i, (a, b_, w, amp, sd) in enumerate(segs):
        p = jag(a, b_, 5, amp, sd)
        bs.append((p, [w, w * .72]))
        if i > 0:
            bs += forks(p, 1, 8, sd + 1, 1.2)
    bolt(ic, bs, gr=7, gs=.6, halo=1.3)
    for i, h in enumerate(hit):
        flare(ic, h, [8, 7.4, 6][i], n=8, seed=i + 3, rot=i * 17, gs=.35)
    ic.sparks([(58, 12, 1), (6, 46, 1), (40, 44, 1), (50, 50, 0), (30, 8, 0)], '#ffffff', '#6f7cff')
    return ic


@icon('raiton/denkou')
def denkou():
    ic = Icon(ink(SC, 44, (44, 30), 'slash', -14, power=1.1))
    # 折れ曲がった一筆の残光。先頭が忍び
    p = [(3, 9), (33, 14), (9, 31), (41, 33), (14, 53), (47, 47)]
    p = [(2, 8), (39, 13), (7, 30), (30, 31), (4, 56), (43, 42)]
    m = zig(p, [2, 5, 5, 6, 6, 9])
    ic.glow(m, '#5a5cff', 11, .9)
    for i, (a, b) in enumerate((((40, 8), (6, 24)), ((33, 36), (3, 49)), ((44, 52), (14, 61)))):
        swoosh(ic, [a, ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2 + 1), b], [2.4, 2, .5], P.BOLT, i, .7, .3)
    l = Layer()
    l.fill(grow(m, 1.4), P.BOLT, .22)
    l.fill(m, P.BOLT, .55)
    l.fill(zig(p, [.8, 2.6, 2.6, 3.2, 3.2, 5]), P.BOLT, .99)
    ic.put(l)
    # 残像 → 本体
    for (x, y, k) in ((27, 45, .45), (35, 41, .65)):
        g = Layer()
        ninja(g, 'dash', (x, y), 1.0, -14, rmp=ramp('#2a1f86 #4b46d2 #6f7cff'), scarf=None, skin=False, line=0)
        ic.put(g, alpha=k)
    n = Layer()
    ninja(n, 'dash', (41, 36), 1.18, -16, eyes='#9db8ff', scarf=P.RED, scarf_dir=(-1, -.05))
    light_up(n, shift(n.hi, 0, 0) * half((44, 42), -16), .35)
    n.rim('#e4ecff', .8)
    n.outline(INKC)
    ic.put(n)
    ic.sparks([(59, 13, 2), (53, 57, 1), (60, 50, 1), (12, 44, 1), (22, 20, 0)], '#ffffff', '#6f7cff')
    return ic


@icon('raiton/raisou')
def raisou():
    ic = Icon(ink(SC, 55, (32, 38), 'slash', 62))
    # 地に刻まれた五本の溝
    g = poly([(0, 52), (64, 46), (64, 64), (0, 64)])
    ic.fill(g, '#0a0820 #14123a #221f58 #35308a', .25 + .5 * streak(-5, 12, 1.4, 4))
    h = Layer()
    t = hand(h, 'claw', (43, 14), 208, 1.18, view='back', arm_len=30)
    names = ('thumb', 'index', 'middle', 'ring', 'pinky')
    ends = {}
    ms = []
    for i, f in enumerate(names):
        a = np.array(t[f])
        c = np.array([40., 20.])
        d = (a - c) / np.linalg.norm(a - c)
        d = d * .62 + np.array([-.45, .62])
        d = d / np.linalg.norm(d)
        L = [13, 20, 23, 21, 17][i]
        q = np.array([-d[1], d[0]]) * (-1)
        ends[f] = a + d * L
        ms.append((a - d * 4, a + d * L * .5 + q * 3.2, a + d * L))
    tal = [Ribbon([tuple(v) for v in m], lambda u: 6.6 * (1 - u) ** .6 + .3) for m in ms]
    ic.glow(union(*[r.mask for r in tal]), '#5a5cff', 13, .95)
    light_up(h, union(*[disc(t[f], 7) for f in names]), .5)
    h.rim('#c8d4ff', .5)
    h.outline(P.EDGE[SC])
    ic.put(h)
    l = Layer()
    for r in tal:
        l.fill(r.mask, P.BOLT, .52, line=1.1, ink='#241a7a')
        l.fill(r.mask * (r.v < .5) * (r.v > -.95) * (r.u < .96), P.BOLT, .78, thr=.42)
        l.fill(r.mask * (r.v < .16) * (r.v > -.78) * (r.u < .92), P.BOLT, .99, thr=.42)
    ic.put(l)
    bolt(ic, [(jag((10, 38), (24, 34), 4, 2.4, 3), [1.4, .5]), (jag((52, 44), (60, 52), 4, 2.4, 5), [1.4, .5]), (jag((21, 45), (30, 48), 3, 2, 6), [1.2, .8])], gr=4, gs=.4, halo=.8, mid=.2)
    for i, f in enumerate(names):
        e = ends[f]
        flare(ic, e, 4.6, n=7, seed=i, rot=i * 20, gs=.4)
    ic.sparks([(6, 45, 1), (14, 60, 1), (28, 61, 1), (44, 58, 1), (54, 50, 1), (20, 40, 0), (9, 33, 0)], '#ffffff', '#6f7cff')
    return ic


@icon('raiton/raijuu')
def raijuu():
    ic = Icon(ink(SC, 66, (34, 30), 'slash', 18, power=1.1))
    l = Layer()
    R = BEAST

    def leg(a, k, b, w=6.0, dim=0.):
        r = zig([a, k, b], [w, w * .66, 2.0])
        l.fill(r, R, np.clip(inflate(r, w * .5, .3) * .66 + .06 + dim, .02, .99), line=.9, ink=INKC)
        if not dim:
            l.fill(zig([a, k, b], [1.1, .8, .5]) * r, R, .99, thr=.42)
        d = (np.array(b) - np.array(k)) / (np.linalg.norm(np.array(b) - np.array(k)) + 1e-6)
        for s in (-.7, 0, .7):
            c, z = math.cos(s), math.sin(s)
            v = np.array([d[0] * c - d[1] * z, d[0] * z + d[1] * c])
            l.fill(Ribbon([tuple(b), tuple(np.array(b) + v * 4)], [1.8, .3]).mask, R, .96, line=.5, ink=INKC, thr=.42)
    # 奥の三本 → 胴 → 手前の三本 (六本足)
    leg((42, 32), (49, 40), (58, 41), dim=-.26)
    leg((31, 33), (31, 43), (39, 48), dim=-.26)
    leg((18, 33), (10, 40), (12, 49), dim=-.26)
    # 稲妻の尾
    tail = zig([(15, 29), (8, 24), (10, 18), (2, 14), (5, 8), (-1, 4)], [6, 5, 3, .6])
    l.fill(tail, R, .62, line=.9, ink=INKC)
    l.fill(zig([(14, 28.6), (8.4, 23.4), (9.6, 18.4), (3, 13.6)], [2, 1.6, .5]), R, .99, thr=.4)
    # 逆立つたてがみ
    for x, y, a, L in ((16, 26, -128, 10), (21, 24, -122, 13), (26, 22.4, -118, 15), (31, 21, -116, 17), (36, 19.6, -120, 18), (40, 19, -128, 17), (41, 22, -146, 16)):
        r_ = math.radians(a)
        e = (x + math.cos(r_) * L, y + math.sin(r_) * L)
        k = (x + math.cos(r_ + .3) * L * .55, y + math.sin(r_ + .3) * L * .55)
        l.fill(zig([(x + 2, y + 3), k, e], [6.4, 4.4, .4]), R, .74, line=.8, ink=INKC)
    bd = blob([(14, 26), (22, 22.4), (32, 21.6), (42, 20), (47, 26), (44, 33), (36, 36), (26, 34), (18, 36), (12, 32)])
    l.fill(bd, R, np.clip(inflate(bd, 6, .5) * .66 + .02, 0, .99), line=.9, ink=INKC)
    for p in ([(18, 27), (23, 30), (22, 24), (28, 29), (28, 24), (34, 30)], [(34, 26), (39, 30), (40, 24)]):
        l.fill(zig(p, .9), R, .99, thr=.4)
    leg((41, 31), (46, 42), (55, 50), 7)
    leg((29, 32), (26, 43), (33, 53), 7)
    leg((18, 31), (9, 37), (3, 48), 7.4)
    wolf_head(l, (47, 20.5), .72, 14, rmp=R, eye_c=('#fff0a0', '#ffffff'), mouth=ramp('#1c1660 #4030a0 #8068e0'), spikes=.62, bias=-.10, nose=ramp('#1c1660'), teeth=ramp('#ffffff'), line=.8)
    l.rim('#ffffff', .5)
    ic.glow(l.hi, '#4a4cff', 13, .95)
    l.outline(INKC)
    ic.put(l)
    # 足もとを走る枝状の電光
    bolt(ic, [(jag((33, 55), (50, 61), 4, 2, 3), [1.6, .5]), (jag((4, 50), (18, 59), 4, 2, 5), [1.6, .5]), (jag((55, 52), (63, 57), 3, 2, 2), [1.4, .5]), (jag((30, 55), (20, 62), 3, 2, 8), [1.4, .5])],
         gr=6, gs=.6, halo=1.0, mid=.3)
    ic.sparks([(56, 8, 1), (61, 30, 1), (24, 7, 1), (10, 60, 0), (46, 5, 0)], '#ffffff', '#6f7cff')
    return ic


@icon('raiton/raigai')
def raigai():
    ic = Icon(ink(SC, 77, (32, 34), 'burst', power=1.2))
    au = Layer()
    A = ramp('#2a1f86 #4b46d2 #6f7cff #a8c4ff #e4f0ff')
    t = []
    for x, y, h, w, lean in ((9, 58, 34, 11, -3), (16, 46, 34, 12, -4), (24, 30, 27, 11, -3), (32, 26, 28, 12, 0), (40, 30, 27, 11, 3), (48, 46, 34, 12, 4), (55, 58, 34, 11, 3)):
        t.append(([(x, y), (x + lean * .3 + 2, y - h * .4), (x + lean - 2, y - h * .72), (x + lean * 1.6, y - h)], w))
    m = flame(au, t, A, seed=5, amp=1.2, gain=.9, line=.9, cool=.55)
    ic.glow(m, '#4a4cff', 12, .95)
    ic.put(au)
    # 正面の胸像
    l = Layer()
    C = P.NAVY
    bd = blob([(8, 66, 1), (9, 54), (15, 46.6), (25, 43), (32, 42), (39, 43), (49, 46.6), (55, 54), (56, 66, 1)])
    l.fill(bd, C, np.clip(inflate(bd, 9, .8) * .8, 0, .99), line=.9)
    for sg in (-1, 1):
        for k in range(3):
            y = 47.5 + k * 5
            pd = blob([(32 + sg * 11, y - 1), (32 + sg * 19, y), (32 + sg * (25.5 + k), y + 5), (32 + sg * (22 + k), y + 7), (32 + sg * 12, y + 5)])
            l.fill(pd, P.IRON, np.clip(.66 - .14 * k + .2 * ((YY - y) < 1.8) - (.12 if sg > 0 else 0), 0, .99), line=.7)
    ch = blob([(22.6, 47, 1), (32, 50), (41.4, 47, 1), (42, 66, 1), (22, 66, 1)])
    l.fill(ch, P.IRON, np.clip(.60 - .24 * np.abs(XX - 29) / 10 + .15 * np.cos((YY - 50) * .9), 0, .99), line=.8)
    l.fill(zig([(34.6, 50), (30, 56), (34, 56.6), (29.4, 64)], [2.4, 3, 2.4, .6]), P.BOLT, .97, line=.8, ink='#2a1f86')
    nk = Ribbon([(32, 36), (32, 46)], 12)
    l.fill(nk.mask, P.CLOTH, .3, line=.6)
    # 逆立つ髪
    H = ramp('#0e0d2c #1c1c50 #34368a #6068d0 #a8b8ff')
    for a, L in ((-160, 15), (-20, 13), (-142, 20), (-36, 18), (-124, 18), (-54, 22), (-106, 24), (-72, 20), (-88, 23)):
        r_ = math.radians(a)
        b = np.array([32 + math.cos(r_) * 5, 26 + math.sin(r_) * 4])
        e = b + np.array([math.cos(r_), math.sin(r_)]) * L
        o = np.array([-math.sin(r_), math.cos(r_)]) * (1 if a > -90 else -1)
        l.fill(Ribbon([tuple(b), tuple(b + (e - b) * .55 + o * 1.8), tuple(e - o * 1.6)], [9, 6.6, .3]).mask, H, np.clip(.42 + .3 * (np.hypot(XX - 32, YY - 26) / 22), 0, .99), line=.8)
    fc = blob([(22.4, 24), (25, 19), (32, 17.6), (39, 19), (41.6, 24), (40.4, 33), (36.4, 39.4), (32, 41.4), (27.6, 39.4), (23.6, 33)])
    l.fill(fc, P.SKIN, np.clip(inflate(fc, 8, .8) * .8 + .04, 0, .99), line=.9)
    mk = blob([(22.8, 30.4, 1), (28, 29), (32, 28), (36, 29), (41.2, 30.4, 1), (39.6, 36), (36, 40.4), (32, 42), (28, 40.4), (24.4, 36)])
    l.fill(mk, P.CLOTH, np.clip(inflate(mk, 7, .8) * .8, 0, .99), line=.7)
    l.fill(Ribbon([(32, 28.6), (32, 40)], .7).mask, P.CLOTH, .1, thr=.42)
    hb = Ribbon([(21.6, 21), (32, 18.6), (42.4, 21)], 4.8)
    l.fill(hb.mask, P.NAVY, .55 - .2 * hb.v, line=.7)
    l.fill(poly([(26.4, 16.8), (37.6, 16.8), (38.2, 21.6), (25.8, 21.6)]), P.IRON, np.clip(.5 + .4 * np.sin((XX - YY * .6) * .5), 0, .99), line=.6)
    for sg in (-1, 1):
        l.fill(Ribbon([(32 + sg * 2.2, 26.2), (32 + sg * 7.6, 23.8)], [2.2, 1.6]).mask, P.INK, .2, thr=.42)
        e = blob([(32 + sg * 2.4, 27.2, 1), (32 + sg * 5, 25), (32 + sg * 8, 24.4, 1), (32 + sg * 6.6, 28)])
        l.fill(e, ramp('#6f7cff #ffffff'), .9, line=.6)
    light_up(l, cut(bd, grow(bd, -3)), .5)
    l.rim('#dcebff', .8)
    l.outline(INKC)
    ic.put(l)
    bolt(ic, [([(5, 40), (11, 45), (9, 50), (17, 55), (15, 62)], [1.8, 1.6, .5]), ([(59, 38), (52, 43), (55, 48), (47, 52), (50, 60)], [1.8, 1.6, .5]), ([(43, 20), (48, 24), (46, 29), (51, 34)], [1.6, .5]),
              ([(20, 30), (15, 28), (16, 23), (10, 20)], [1.6, .5])], gr=5, gs=.6, halo=1.0, mid=.3)
    return ic


@icon('raiton/rairyuu')
def rairyuu():
    # 水面を四方へ伝う電流。真ん中に掌を突く忍び
    ic = Icon(ink(SC, 88, (32, 34), 'calm', rmp='#07061a #0c0d30 #12194c #1b2a6e #2a4696 #4470c0'))
    c = (32, 33)
    el = lambda r: np.sqrt((XX - c[0]) ** 2 + ((YY - c[1] - 3) * 1.62) ** 2) / r
    w = poly([(0, 21), (64, 21), (64, 64), (0, 64)])
    rp = el(1) + (noise(8, 3, 2) - .5) * 3
    ic.fill(w, '#0a1038 #10205c #183a88 #2a62b8 #54a0e4', np.clip(.44 - rp / 90 + .16 * (np.sin(rp * .72) > .55) + .1 * (streak(0, 14, 1.3, 5) - .5), 0, .99))
    ic.glow(oval((32, 38), 22, 11), '#5a70ff', 20, .8)
    ic.fill(cut(oval((32, 37), 15, 8.4), oval((32, 37.3), 13.4, 7)), '#9db8ff', .5, thr=.4)
    ic.fill(cut(oval((32, 37), 25, 14.4), oval((32, 37.4), 23.8, 13.2)), '#6f7cff', .5, thr=.4)
    bs = []
    rng = np.random.default_rng(4)
    for i, (a, L, wd) in enumerate(((172, 31, 3.0), (148, 32, 3.2), (118, 27, 3.6), (84, 25, 3.8), (55, 29, 3.4), (28, 32, 3.2), (6, 31, 2.8), (196, 27, 2.2), (-18, 27, 2.2))):
        r = math.radians(a)
        e = (32 + math.cos(r) * L, 38 + math.sin(r) * L * (.92 if a > 40 and a < 140 else .8))
        p = jag((32 + math.cos(r) * 4, 38 + math.sin(r) * 2.4), e, 6, 3.2, i + 11)
        bs.append((p, [wd * .6, wd * .75, .6]))
        bs += forks(p, 2, 9, i + 30, 1.4, 48)
    bolt(ic, bs, gr=8, gs=.85, halo=1.2, mid=.4)
    n = Layer()
    ninja(n, 'kneel', (31, 27), 1.12, eyes='#c8dcff', scarf=P.RED)
    light_up(n, disc((40, 36), 11), .5)
    n.rim('#dcebff', .8)
    n.outline(INKC)
    ic.put(n)
    flare(ic, (40.6, 35.6), 9, n=10, seed=2, rot=10, gs=.7)
    ic.sparks([(12, 30, 1), (52, 29, 1), (10, 50, 1), (56, 47, 1), (22, 58, 1), (46, 59, 1)], '#ffffff', '#6f7cff')
    return ic


@icon('raiton/tenrai_kannari')
def tenrai_kannari():
    ic = Icon(ink(SC, 99, (32, 24), 'burst', power=1.3))
    CL = ramp('#0e0c2a #1a1742 #2b2766 #45428e #6c70bc #a4b0ea')
    # 雲に潜む鵺の目
    s = Layer()
    smoke(s, [(8, 6, 11), (56, 6, 11), (22, 3, 10), (43, 3, 10), (32, 6, 9.5), (2, 17, 7), (62, 17, 7)], CL, seed=9, bias=-.06, ink=INKC)
    ic.put(s)
    e = Layer()
    for sg in (-1, 1):
        m = blob([(32 + sg * 6.4, 13.6, 1), (32 + sg * 11, 9.4), (32 + sg * 19, 5.6, 1), (32 + sg * 16.4, 11.4), (32 + sg * 11, 14)])
        e.fill(m, P.BOLT, .97, line=1.2, ink='#1a1458')
        e.fill(oval((32 + sg * 12, 11), 1.0, 2.4, sg * 20), ramp('#1a1458'), .5, thr=.42)
    ic.glow(e.hi, '#7a80ff', 7, .7)
    ic.put(e)
    # 天から落ちる太い一条
    main = [(32, 9), (27.6, 19), (35, 20.4), (28.6, 31), (36, 32), (32, 45)]
    side = [([(14, 14), (20, 22), (17, 26), (26, 36), (30, 42)], [2, 2.6, 1.8]), ([(50, 14), (44, 23), (48, 26), (39, 36), (34, 42)], [2, 2.6, 1.8])]
    ic.glow(oval((32, 30), 8, 22), '#5a5cff', 20, .95)
    bolt(ic, side + forks(main, 4, 12, 5, 1.5), gr=6, gs=.6, halo=1.2)
    bolt(ic, [(main, [5, 9, 8, 5])], gr=8, gs=.7, halo=1.8, mid=.7)
    flare(ic, (32, 43), 14, n=12, seed=5, rot=7, gs=.9)
    # 天へ向けた両の掌
    h = Layer()
    for fl in (False, True):
        sg = -1 if not fl else 1
        hand(h, 'spread', (32 + sg * 16.5, 62), -sg * 16, .74, flip=fl, view='palm', arm_len=20)
    light_up(h, disc((32, 41), 17), .5)
    h.rim('#dcebff', .75)
    h.outline(INKC)
    ic.put(h)
    ic.sparks([(8, 36, 1), (56, 36, 1), (20, 30, 0), (46, 32, 0), (32, 60, 1)], '#ffffff', '#6f7cff')
    return ic


# ================================================================ 追加の術
KAYA = ramp('#2a1608 #5c3618 #9a6428 #c98f3e #e8c06c #f8e4a4')
KURO = ramp('#06070f #12162a #262c4c #55649a #c4d4ff')
SHIRO = ramp('#5a5c86 #9a9cc0 #d8d6dc #f4f0ea #ffffff')


@icon('raiton/tengen')
def tengen():
    # 斜めに見下ろす榧の碁盤。真ん中の黒石から、線の上を直角に折れて走る稲妻
    ic = Icon(ink(SC, 57, (32, 10), 'burst', power=1.1))
    A = lambda u, v: (32 + 13.0 * u - 10.6 * v, 36 + 5.4 * u + 8.0 * v)
    b = Layer()
    g = [A(-2.35, -2.35), A(2.35, -2.35), A(2.35, 2.35), A(-2.35, 2.35)]
    b.fill(poly([(x, y + 5) for x, y in g]), KAYA, .16, line=1.2, ink=INKC)
    b.fill(poly(g), KAYA, .60 + .24 * radial((26, 26), 30) + .10 * (noise(4, 3) - .5), line=1.0, ink=INKC)
    for i in range(-2, 3):
        for p, q in ((A(i, -2), A(i, 2)), (A(-2, i), A(2, i))):
            b.fill(line([p, q], .95), KAYA, .12)
    ic.put(b, shadow=.4)
    m = [([A(0, 0), A(1, 0), A(1, -1), A(2, -1), A(2, -2.1)], [3.2, 2.6, 2.0, 1.2]), ([A(0, 0), A(0, 1), A(1, 1), A(1, 2), A(2.1, 2)], [3.2, 2.6, 2.0, 1.2]), ([A(0, 0), A(-1, 0), A(-1, 1), A(-2.1, 1)], [3.2, 2.4, 1.2]), ([A(0, 0), A(0, -1), A(-1, -1), A(-1, -2.1)], [3.2, 2.4, 1.2])]
    bolt(ic, m, gr=7, gs=.8, halo=1.2)
    s = Layer()
    for u, v in ((-1.0, 2.0), (2.0, .35)):
        x, y = A(u, v)
        w = oval((x, y - 2.4), 6.0, 4.4)
        s.fill(oval((x, y - .8), 6.0, 4.2), SHIRO, .12, line=1.0, ink=INKC)
        s.fill(w, SHIRO, .45 + .5 * inflate(w, 4), line=.8, ink=INKC)
    x, y = 31.4, 31
    k = oval((x, y), 14.2, 10.2)
    s.fill(oval((x, y + 3.4), 14.2, 9.8), KURO, .10, line=1.2, ink='#04050c')
    s.fill(k, KURO, .16 + .34 * inflate(k, 7), line=.8, ink='#04050c')
    s.fill(blob([(20.6, 28.4), (25, 23.8), (32, 22.6), (28, 25.2), (23.6, 29.2)]), KURO, 1.0, thr=.4)
    s.rim('#cfe0ff', .7)
    ic.glow(s.hi, '#7a80ff', 8, .8)
    ic.put(s, shadow=.4)
    ic.sparks([(48, 13, 2), (14, 18, 1), (55, 26, 1), (9, 44, 1), (44, 57, 1)], '#ffffff', '#ffe2a0')
    return ic


@icon('raiton/ikazuchi_torii')
def ikazuchi_torii():
    # 入れ子になった稲妻の鳥居。奥の一点へ吸い込まれる苦無
    ic = Icon(ink(SC, 71, (32, 40), 'burst', power=1.5))
    o = (32, 41)

    def gate(k, w, lv):
        P_ = lambda x, y: (o[0] + x * k, o[1] + y * k)
        z = lambda p, q: zig([P_(*a) for a in p], [v * w for v in q])
        m = [z([(-19, 24), (-20.5, 13), (-17, 11), (-18.4, -1), (-15, -3), (-15.6, -20)], [1.6, 4.4, 4.6, 4.4, 4.6, 4.2]), z([(19, 24), (20.5, 13), (17, 11), (18.4, -1), (15, -3), (15.6, -20)], [1.6, 4.4, 4.6, 4.4, 4.6, 4.2]),
             z([(-24, -10.4), (-13, -12), (-10, -10), (9, -12), (12, -10), (24, -11)], [1, 3.2, 3.4, 3.4, 3.2, 1]),
             z([(-34, -35), (-27, -27.5), (-23, -26.6), (-12, -21.4), (-8, -23.6), (8, -21.2), (12, -23.2), (23, -26.6), (27, -27.5), (34, -35)], [.6, 4.4, 5.4, 5.8, 6, 6, 5.8, 5.4, 4.4, .6])]
        g = union(*m)
        l = Layer()
        l.fill(g, P.BOLT, lv - .30, line=1.4, ink='#0a0830')
        l.fill((dist_in(g) > 1.0 * w).astype(np.float32), P.BOLT, lv, thr=.4)
        return l, g

    for k, w, lv in ((.24, .34, .66), (.48, .60, .80), (.90, 1.0, 1.0)):
        l, g = gate(k, w, lv)
        ic.glow(g, '#6a6cff', 4 + 8 * k, .55 + .3 * k)
        ic.put(l)
    # 苦無: 手前から奥へ。柄と輪は大きく、切っ先は光の点へ
    s = Layer()
    KN = ramp('#0b0d1c #262b46 #59638c #a8b6dc #ffffff')
    a = lambda t, d: (32 + (52 - 32) * t * .52 + d * .82, 41 + (63 - 41) * t + d * -.40)
    s.fill(poly([a(0, 0), a(.52, -5.4), a(.66, 0), a(.52, 5.4)]), KN, .62, line=1.3, ink='#05060e')
    s.fill(poly([a(0, 0), a(.52, 5.4), a(.66, 0)]), KN, .98)
    s.fill(line([a(.60, 0), a(.96, 0)], 4.2), ramp('#1a0c14 #6a1c2a #c8433c'), .62, line=1.2, ink='#05060e')
    ic.put(s, shadow=.4)
    flare(ic, o, 9.5, n=8, seed=6, rot=22)
    ic.sparks([(12, 12, 1), (53, 15, 2), (8, 46, 1)], '#ffffff', '#bcd0ff')
    return ic


@icon('raiton/raigasa')
def raigasa():
    # 傾けて差した番傘。蛇の目の輪は稲妻に折れ、骨の先に光の玉。上から来た雷が紙を滑って逸れる
    ic = Icon(ink(SC, 83, (30, 30), 'burst', power=1.1))
    ca, sa = math.cos(math.radians(-24)), math.sin(math.radians(-24))
    R = lambda x, y: (32 + x * ca - y * sa, 30 + x * sa + y * ca)
    KAMI = ramp('#0a0d2c #1b2a78 #3455bc #6f94ea #c4d8ff')
    AB = ramp('#1c0f08 #5a3a18 #a87a3c #e8c078')
    TK = ramp('#1c1208 #6a4a20 #b08a48 #f0d490')
    # 柄
    e = Layer()
    e.fill(line([R(0, -4), R(0, 34)], 4.0), TK, .62, line=1.2, ink='#0a0610')
    e.fill(line([R(0, 22), R(0, 32)], 5.4), ramp('#1a0808 #6a2418 #c0583c'), .6, line=1.2, ink='#0a0610')
    ic.put(e, shadow=.4)
    # 内側（手前の縁の下に覗く）
    n = 8
    ex = [(-28 + 56 * i / n, 1.5 + 5.6 * math.sin(math.pi * i / n)) for i in range(n + 1)]
    u = Layer()
    u.fill(poly([R(-28, 1.5)] + [R(x, 1.5 - 3 * math.sin(math.pi * (x + 28) / 56)) for x in np.linspace(-28, 28, 9)] + [R(x, y) for x, y in ex[::-1]]), AB, .5, line=1.2, ink='#0a0610')
    ic.put(u)
    # 紙: 頂から八枚
    top = (0, -16)
    c = Layer()
    dome = poly([R(*top)] + [R(x, -16 + 17.5 * (abs(x) / 28) ** 1.25) for x in np.linspace(1, 28, 7)] + [R(x, y) for x, y in ex[::-1]] + [R(x, -16 + 17.5 * (abs(x) / 28) ** 1.25) for x in np.linspace(-28, -1, 7)])
    c.fill(dome, KAMI, .42, line=1.6, ink='#05060e')
    at = lambda i, k: (ex[i][0] * (k ** .82), top[1] + (ex[i][1] - top[1]) * k ** 1.35)
    for i in range(n):
        if i % 2 == 0:
            c.fill(poly([R(*top), R(*at(i, 1)), R(*at(i + 1, 1))]) * dome, KAMI, .58)
    zz = [at(i, .70 if i % 2 else .50) for i in range(n + 1)]
    band = poly([R(*p) for p in zz] + [R(*at(i, .92 if i % 2 else .72)) for i in range(n, -1, -1)])
    c.fill(band * dome, ramp('#8a92c0 #e8ecff #ffffff'), .92)
    c.fill(line([R(x, y - 1.6) for x, y in ex], 1.8) * dome, ramp('#5a1410 #d8402c #ff9a70'), .6)
    for i in range(1, n):
        c.fill(line([R(*at(i, .12)), R(*at(i, .5)), R(*ex[i])], .9) * dome, KAMI, .12)
    c.fill(line([R(-3.4, -14.6), R(3.4, -14.6)], 3.0), ramp('#05060e #1a1a28 #4a4a66'), .4)
    c.fill(line([R(0, -20), R(0, -15)], 3.6), ramp('#05060e #1a1a28 #4a4a66'), .5, line=1.0, ink='#05060e')
    ic.put(c, shadow=.4)
    # 逸れる雷
    b = zig([(4, 1), (12, 8), (9.6, 12), (19, 15.5), (17.6, 9.6)][:4], [1.2, 3.4, 3.2, 1.4])
    l = Layer()
    ic.glow(b, '#7a7cff', 6, .8)
    l.fill(b, P.BOLT, .95, line=1.3, ink='#0a0830')
    ic.put(l)
    # 骨の先の玉
    for i, r in ((0, 2.3), (2, 2.5), (4, 2.7), (6, 2.5), (8, 2.3)):
        p = R(ex[i][0] * 1.04, ex[i][1] + 1.6)
        g = disc(p, r)
        ic.glow(g, '#8a8cff', 6, .9)
        t = Layer()
        t.fill(g, P.BOLT, .70, line=1.2, ink='#0a0830')
        t.fill(disc(p, r * .5), P.BOLT, 1.0)
        ic.put(t)
    ic.sparks([(8, 44, 1), (57, 40, 2), (52, 8, 1)], '#ffffff', '#bcd0ff')
    return ic


@icon('raiton/dendendaiko')
def dendendaiko():
    # 雷文を描いたでんでん太鼓。紐の玉が振れ、左右へ短い雷が鳴る
    ic = Icon(ink(SC, 91, (31, 26), 'burst', power=1.2))
    TK = ramp('#1c1208 #6a4a20 #b08a48 #f0d490')
    AK = ramp('#2a070a #8a221c #d8503a #ffa078')
    KW = ramp('#6a5232 #c8b088 #efe2c0 #fffbea')
    ro = math.radians(12)
    R = lambda x, y: (31 + x * math.cos(ro) - y * math.sin(ro), 25 + x * math.sin(ro) + y * math.cos(ro))
    # 左右へ跳ぶ雷
    for sx in (-1, 1):
        b = zig([(31 + sx * 17, 30 - sx * 2), (31 + sx * 22, 37), (31 + sx * 19.5, 40), (31 + sx * 27, 52)], [1.4, 4.0, 3.8, .7])
        ic.glow(b, '#7a7cff', 6, .8)
        l = Layer(); l.fill(b, P.BOLT, .92, line=1.3, ink='#0a0830'); ic.put(l)
    e = Layer()
    e.fill(line([R(0, 12), R(0, 34)], 3.6), TK, .62, line=1.3, ink='#0a0610')
    e.fill(line([R(0, 20), R(0, 29)], 5.2), ramp('#1a0808 #6a2418 #c0583c'), .6, line=1.2, ink='#0a0610')
    ic.put(e, shadow=.4)
    d = Layer()
    d.fill(disc(R(2.4, 1.2), 15.4), AK, .36, line=1.5, ink='#0a0610')
    d.fill(disc(R(0, 0), 15.0), AK, .66, line=1.2, ink='#0a0610')
    d.fill(disc(R(0, 0), 12.2), KW, .74)
    AI = ramp('#0c1040 #243ba4 #5a7cf0')
    for q in (1, -1):
        pt = [(0, 0), (0, -3.2), (4.4, -3.2), (4.4, 5.2), (-6.4, 5.2), (-6.4, -6.6)]
        d.fill(line([R(q * x, q * y) for x, y in pt], 2.1) * disc(R(0, 0), 11.6), AI, .5)
    d.fill(line([R(math.cos(a) * 13.6, math.sin(a) * 13.6) for a in np.linspace(3.5, 5.0, 9)], 1.2), AK, 1.0)
    ic.put(d, shadow=.4)
    for sx, y in ((-1, -6), (1, -9)):
        h = Layer()
        h.fill(curve_line(R, sx, y), AK, .7, line=1.0, ink='#0a0610')
        ic.put(h)
        c = R(sx * 23.4, y)
        ic.glow(disc(c, 4), '#8a8cff', 5, .7)
        t = Layer(); t.fill(disc(c, 3.9), ramp('#3a2a6a #a0a8ec #e8ecff #ffffff'), .62, line=1.3, ink='#0a0610'); t.fill(disc((c[0] - 1.1, c[1] - 1.2), 1.4), P.BOLT, 1.0); ic.put(t)
    return ic


def curve_line(R, sx, y):
    return line([R(sx * 14.6, 0), R(sx * 18, y * .35), R(sx * 22, y * .9)], 1.5)


@icon('raiton/inazuma_guruma')
def inazuma_guruma():
    # 矢羽の歯が並ぶ雷の車輪が、土を蹴って右へ走る。中に丸まった影
    ic = Icon(ink(SC, 87, (32, 31), 'dash' if False else 'burst', power=1.3))
    o = (33, 30)
    pt = lambda r, a: (o[0] + math.cos(math.radians(a)) * r, o[1] + math.sin(math.radians(a)) * r)
    # 流れる残像
    for r, w, a0, a1 in ((27.5, 1.6, 120, 205), (30.5, 1.1, 140, 188)):
        ic.fill(line([pt(r + 1.4 * (i % 2), a) for i, a in enumerate(np.linspace(a0, a1, 9))], w), P.BOLT, .46)
    N = 9
    ha = [poly([pt(16.4, 40 * i - 15), pt(20.0, 40 * i + 4), pt(28.6 if i % 2 else 26.2, 40 * i - 19), pt(23.0, 40 * i + 12), pt(16.4, 40 * i + 17)]) for i in range(N)]
    ring = [pt(20.4 if i % 2 else 17.4, 20 * i + (5 if i % 2 else 0)) for i in range(2 * N + 1)]
    g = union(zig(ring, [5.2] * len(ring)), *ha)
    ic.glow(g, '#6a6cff', 12, .8)
    # 丸まった体
    k = Layer()
    k.fill(union(disc((o[0] + 1.5, o[1] + 1.5), 10.6), disc((o[0] + 7.4, o[1] - 5.4), 5.6)), ramp('#0a0a16 #1c2040 #3a4478 #6a7cc0'), .38, line=1.2, ink='#04040c')
    k.fill(line([(o[0] - 7, o[1] + 6), (o[0] + 2, o[1] + 9), (o[0] + 9, o[1] + 4)], 3.6), ramp('#0a0a16 #2a3060 #5262a4'), .62)
    k.fill(line([(o[0] + 3, o[1] - 3.4), (o[0] + 12.2, o[1] - 5.4)], 2.4), P.RED, .6)
    ic.put(k)
    l = Layer()
    l.fill(g, P.BOLT, .62, line=1.4, ink='#0a0830')
    l.fill((dist_in(g) > 1.3).astype(np.float32), P.BOLT, .98, thr=.4)
    ic.put(l, shadow=.3)
    # 噛んだ地面の火花
    for a, q in ((-158, 13), (-172, 17), (170, 12)):
        b = (31, 57.5); e = (b[0] + math.cos(math.radians(a)) * q, b[1] + math.sin(math.radians(a)) * q)
        ic.fill(line([b, e], 1.5), P.BOLT, .95)
    ic.sparks([(10, 47, 1), (15, 56, 2), (57, 9, 1)], '#ffffff', '#bcd0ff')
    return ic


@icon('raiton/inabikari')
def inabikari():
    # 白く飛んだ壁に、忍びの影だけが黒く焼き付いている。左下の光がその元
    ic = Icon(ink(SC, 101, (12, 54), 'burst', power=1.6))
    W = ramp('#5a62c8 #a8b4ff #e4e9ff #ffffff')
    c = (9, 56)
    # 光の当たった壁: 縁は千切れた稲妻の形
    kabe = zig_poly(c, 60, 17)
    ic.fill(kabe, W, .60)
    ic.fill(zig_poly(c, 45, 23), W, .84)
    for i in range(9):
        a = -math.radians(4 + i * 11); r = 66 if i % 2 else 52
        ic.fill(poly([(c[0], c[1]), (c[0] + math.cos(a - .035) * r, c[1] + math.sin(a - .035) * r), (c[0] + math.cos(a + .035) * r, c[1] + math.sin(a + .035) * r)]), W, 1.0, alpha=.55)
    # 焼き付いた影: 忍びの姿の形だけを借りて、真っ黒に塗りつぶす。縁は紫に焦げる
    h = Layer()
    ninja(h, 'leap', (36, 38), 1.28, 0, line=.0, scarf_dir=(1, -.3))
    f = h.hi.shape[0] // h.a.shape[0]
    m = np.kron((h.a > .4).astype(np.float32), np.ones((f, f), np.float32))
    k = Layer()
    k.fill((dist_out(m) < 1.6).astype(np.float32), ramp('#3a1c6a #6a3aa8 #9a6ae0'), .55)
    k.fill(m, ramp('#020206 #07060f #100d20'), .4)
    ic.put(k)
    flare(ic, c, 17, n=12, seed=9, rot=8)
    ic.sparks([(56, 10, 1), (59, 52, 1)], '#ffffff', '#bcd0ff')
    return ic


def zig_poly(c, r, seed):
    g = np.random.default_rng(seed)
    n = 15
    return poly([(c[0] + math.cos(-math.radians(-14 + 118 * i / (n - 1))) * r * (1 if i % 2 else .86) * g.uniform(.94, 1.06), c[1] + math.sin(-math.radians(-14 + 118 * i / (n - 1))) * r * (1 if i % 2 else .86) * g.uniform(.94, 1.06)) for i in range(n)] + [(c[0] - 14, c[1] + 14)])
