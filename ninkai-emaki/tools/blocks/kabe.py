"""壁。漆喰・土壁・真壁・板壁・なまこ壁・日干し煉瓦・石垣。"""
import numpy as np

from art.gen import Y, v
from art.mat import *  # noqa: F403
from art.model import Boxes, Mesh, _path
from art.tex import Tex, smooth
from blocks.yane import Prof, corner_fill, pairs  # noqa: F401

P = 'ninkai:block/kabe/'


# ---- 絵 --------------------------------------------------------------------------
def nuri(ramp, i, tone=.66, depth=.016, seed=11, n=7):
    """漆喰: ほとんど平らな面に、鏝を引いた長い弧と、ごく淡い染み"""
    t = Tex(32, 32, ramp, seed=seed, var=i, tone=tone, steps=22)
    t.tone += t.noise(32, 24, 1) * depth * 1.1 + t.noise(12, 10, 2) * depth * .9
    for _ in range(n):
        cx, cy = t.inner(3)
        r, a, w = t.rng.uniform(9, 20), t.rng.uniform(-.6, .6), t.rng.uniform(.35, .7)
        flip = 1 if t.rng.random() < .7 else -1
        d = np.hypot(t.X - cx, (t.Y - cy) * flip - r) - r
        ang = np.arctan2(t.X - cx, -((t.Y - cy) * flip - r))
        m = (abs(ang - a) < w) & (t.win > .02)
        t.tone[m & (abs(d) < .55)] += depth * 1.9
        t.tone[m & (d > .55) & (d < 1.5)] -= depth * 1.7
    return t


def arakabe(i, ramp='arakabe', tone=.52, straw=22):
    """土壁: 刻み藁の混じった土。藁は明るい短い線と、その下の細い影"""
    t = Tex(32, 32, ramp, seed=12, var=i, tone=tone, steps=18)
    t.tone += t.noise(20, 16, 1) * .035 + t.noise(8, 7, 2) * .025
    for _ in range(9):                                 # 撫でた跡
        x, y = t.inner(3)
        a, L = t.rng.uniform(-.5, .5), t.rng.uniform(5, 11)
        s = t.seg(x, y, x + np.cos(a) * L, y + np.sin(a) * L)
        t.tone[s < .6] += .035
        t.tone[(s >= .6) & (s < 1.6) & (t.dy(y) > 0)] -= .035
    for k in range(straw):
        x, y = t.inner(2.5)
        a, L = t.rng.uniform(-1.3, 1.3), t.rng.uniform(1.5, 4)
        s = t.seg(x, y, x + np.cos(a) * L, y + np.sin(a) * L) < .5
        t.fill('igusa_furu' if k % 3 else 'k_wara', s, .50 + t.rng.uniform(-.08, .14))
        t.keep |= s
        t.tone[t.shift(s, 0, 1) & ~s] -= .09
    for _ in range(1 + i % 2):
        walk(t, *t.inner(9), n=int(t.rng.integers(6, 11)), v=-.09, hi=.02)
    return t


def ita(ramp, i, n=4, tone=.5, amp=.075, gap=.32, knots=.25, spread=.05, seed=14, joints=0, nails=False, k=1.1):
    """横張りの板。木目は長く流し、節は少なく"""
    t = Tex(32, 32, ramp, seed=seed, var=i, tone=tone, steps=12)
    boards(t, n, k, amp, joints, gap, .09, spread, knots, nails)
    return t


def tate(*a, **k):
    return transpose(ita(*a, **k))


def zai(ramp, tone=.5, seed=15, amp=.085, vertical=False, i=0, adze=.02):
    """角材の面 32x32（どの幅で切り出しても木目が流れる）"""
    t = Tex(32, 32, ramp, seed=seed, var=i, tone=tone, steps=12)
    m = np.ones_like(t.keep)
    grain(t, m, 0, 32, 5.2, amp, (), seed, 40)
    t.tone += t.noise(26, 5, 5) * .05
    if adze:
        d = t.noise(5, 6, 9)
        t.tone += np.where(d > .45, adze, np.where(d < -.5, -adze, 0))
    return transpose(t) if vertical else t


def yaki(i, vertical=True):
    """焼杉: 炭になった面の亀甲割れと、わずかに光る縁"""
    t = Tex(32, 32, 'yakisugi', seed=17, var=i, tone=.44, steps=12)
    boards(t, 4, 1.0, .05, 0, .30, .10, .05, 0, False)
    for b in range(4):
        y0, y1 = b * 8, b * 8 + 8
        fixed = np.random.default_rng(170 + b)
        x = fixed.uniform(0, 5)
        while x < 31:
            xx = x + (t.rng.uniform(-1.2, 1.2) if 7 < x < 25 else 0)
            m = (t.Y > y0) & (t.Y < y1 - 1) & (abs(t.X - np.round(xx + np.sin(t.Y * .9 + b * 2) * .8)) < .5)
            t.tone[m] -= .20
            t.tone[t.shift(m, 1, 0) & (t.Y > y0) & (t.Y < y1 - 1)] += .10
            x += fixed.uniform(3.2, 6)
        if t.rng.random() < .13:                              # 炭の落ちた所に、くすんだ赤い木肌がまれに覗く
            m = t.disc(t.rng.uniform(8, 24), y0 + t.rng.uniform(3, 5.5), t.rng.uniform(1.6, 5), t.rng.uniform(.6, 1.3))
            t.fill('kogecha', m, .30)
    return transpose(t) if vertical else t


def namako_tile(i):
    """なまこ壁の平瓦。鼠色の艶消しの瓦"""
    t = Tex(32, 32, 'k_sumi', seed=18, var=i, tone=.52, steps=14)
    u, w = (t.X + .5 + t.Y + .5) % 32, (t.X - t.Y) % 32
    d = np.minimum(np.minimum(u, 32 - u), np.minimum(w, 32 - w)) / 1.414
    t.tone += t.noise(16, 16, 1) * .045 + np.clip(d - 3, 0, 5) * .012
    t.tone -= np.where(d < 3.4, .16, 0)
    ridge = d < 1.7
    t.fill('shikkui', ridge, .62)
    t.keep |= ridge
    q = ((t.X + .5 + t.Y + .5) // 32 + (t.X - t.Y) // 32) % 2
    t.tone += np.where(ridge, 0, np.where(q > 0, .03, -.02))
    return t


def adobe(i, ramp='hiboshi', plaster=0.):
    t = Tex(32, 32, ramp, seed=19, var=i, tone=.54, steps=16)
    D = bricks(t, 16, 8, 1, .05, 1.6, 4, True, .025)
    t.relief(np.sqrt(np.clip(D - 1.0, 0, 2.2) / 2.2), .11)
    g = D < .9 + t.noise(6, 6, 7) * .35
    t.tone[g] = .28 + t.noise(8, 8, 3)[g] * .03
    for k in range(9):
        x, y = t.inner(2)
        a = t.rng.uniform(-.6, .6)
        s = (t.seg(x, y, x + np.cos(a) * 2.2, y + np.sin(a) * 2.2) < .5) & ~g
        t.tone[s] += .11
        t.keep |= s
        t.tone[t.shift(s, 0, 1) & ~s & ~g] -= .08
    for k in range(5):                                       # 欠けた隅
        x, y = t.inner(6)
        p = t.disc(x, y, 1.5, 1.0) & ~g
        t.tone[p] -= .10
        t.tone[t.shift(p, 0, 1) & ~p & ~g] += .07
    return t


def doro(i):
    """泥塗り: 手で撫でた砂色の壁。横に長い手の跡"""
    t = Tex(32, 32, 'tsuchi_iro', seed=20, var=i, tone=.56, steps=20)
    t.tone += t.noise(24, 14, 1) * .03 + t.noise(10, 6, 2) * .02
    for _ in range(11):
        x, y = t.inner(3)
        a, L, c = t.rng.uniform(-.35, .35), t.rng.uniform(6, 14), t.rng.uniform(-.12, .12)
        q = np.minimum(t.seg(x, y, x + L / 2, y + np.sin(a) * L / 2), t.seg(x + L / 2, y + np.sin(a) * L / 2, x + L, y + np.sin(a + c * 8) * L * .8))
        t.tone[q < .7] += .035
        t.tone[(q >= .7) & (q < 1.7)] -= .025
    for _ in range(4):
        x, y = t.inner(3)
        s = t.disc(x, y, .9)
        t.tone[s] += .10
        t.tone[t.shift(s, 0, 1) & ~s] -= .10
        t.keep |= s
    return t


HUES = [('ishi_cha', .24), ('ishi_nezu', .34)]


def ishi(kind, i, moss_=0.):
    t = Tex(32, 32, 'ishi_ao', seed={'nozura': 22, 'uchikomi': 27, 'kirikomi': 25}[kind], var=i, tone=.50, steps=14)
    if kind == 'nozura':                                  # 野面積み: 大小の自然石と間詰め石
        p = spread_points(t, 9, 7, sx=1.25)
        q, e = stones(t, p, 1.25, .95, warp=1.5, gap=.75, bevel=2.4, tones=.09, hues=HUES, dome=.045, facet=.05, mink=2.4, border=7, chips=2)
        m = e < .75
        x = spread_points(t, 9, 6, seed=9)
        for a, b in x:                                    # 間詰め
            d = t.disc(a, b, 1.7, 1.3) & (e < 1.9)
            t.fill('ishi_cha', d, .46)
            t.tone[d & ~t.shift(d, 1, 1)] += .12
            t.tone[d & ~t.shift(d, -1, -1)] -= .12
        _ = q, m
    elif kind == 'uchikomi':                              # 打込接: 角を欠いて寄せた、横長の石
        r = np.random.default_rng(5)
        p = [((c + (.5 if k % 2 else 0) + .25) * 32 / 2.0 + r.uniform(-1.6, 1.6), (k + .5) * 8 + r.uniform(-.9, .9)) for k in range(4) for c in range(2)]
        if i:
            q = np.random.default_rng(50 + i)
            p = [(a + (q.uniform(-2, 2) if 9 < a % 32 < 23 and 8 < b < 24 else 0), b) for a, b in p]
        stones(t, p, 1.9, .95, warp=.7, gap=.6, bevel=1.9, tones=.08, hues=HUES, dome=.03, facet=.06, mink=4, border=9, chips=2)
    else:                                                 # 切込接: 隙間なく合わせた切石。面に鑿の筋
        t.seed = 25
        p = [(8, 5.5), (23, 4), (2, 15.5), (17.5, 14), (29, 14.6), (10, 25.6), (25, 25)]
        n, e = stones(t, p, 1.4, 1.0, warp=0, gap=.38, bevel=1.1, tones=.06, hues=[('ishi_nezu', .5), ('mikage', .16)], dome=.012, facet=0, mink=5, border=7, chips=0, gap_tone=.12)
        for k in range(16):
            x, y = t.inner(2)
            a = .9 + (n[int(y), int(x)] % 3) * .55
            s = (t.seg(x, y, x + np.cos(a) * 2.4, y + np.sin(a) * 2.4) < .5) & (e > 1.5)
            t.tone[s] += .055
            t.tone[t.shift(s, 1, 0) & ~s & (e > 1.5)] -= .045
    if moss_:
        moss(t, moss_, where=np.linspace(-.3, .5, 32)[:, None] * 0)
    return t


# ---- 形 ---------------------------------------------------------------------------
SIDES = ('north', 'east', 'south', 'west')


def around(m):
    """北面だけ作った Mesh を4面に回す"""
    o = Mesh(m.textures)
    for a in (0, 90, 180, 270):
        o.add(m.turn(a))
    return o


def frame_parts(o, tag, tex='ninkai:block/kabe/hashira', yoko='ninkai:block/kabe/nuki'):
    """真壁の枠。post=北西の隅柱 rail=北面の上の横木 sill=北面の下 mid=北面の中央の柱 nuki=北面の中央の横木"""
    tx = {'h': tex, 'y': yoko, 'particle': tex}
    p, r = .75, .5                                         # 柱と横木の出
    out = {}

    def put(n, boxes):
        b = Boxes(tx)
        for a, c, t, s in boxes:
            b.box(a, c, t, cull=False, skip=s)
        o.put(_path(f'{P}waku/{tag}_{n}'), b.json(), True)
        out[n] = f'{P}waku/{tag}_{n}'
    e = .01
    put('post', [((-p, -e, -p), (2.75, 16 + e, 2.75), 'h', ('down', 'up'))])
    put('rail', [((0, 13.4, -r), (16, 16 + e, 1), 'y', ('south', 'east', 'west', 'up'))])
    put('sill', [((0, -e, -r - .3), (16, 3, 1), 'y', ('south', 'east', 'west'))])
    q = p - .02                                            # 開口の角: 縦の部材が鴨居・敷居の端まで通る
    put('post_up', [((-q, 16, -q), (2.73, 18.9, 2.73), 'h', ('down',))])
    put('post_down', [((-q, -2.9, -q), (2.73, 0, 2.73), 'h', ('up',))])
    put('mid', [((6.6, 0, -r + .1), (9.4, 16, 1), 'h', ('south', 'up', 'down'))])
    put('nuki', [((0, 6.9, -r + .15), (16, 9.1, 1), 'y', ('south', 'east', 'west'))])
    return out


def frame_state(o, id, base, parts, extra):
    mp = [{'apply': base}]
    cw = dict(zip(SIDES, SIDES[1:] + SIDES[:1]))
    for f in SIDES:
        y = Y[f]
        prev = {b: a for a, b in cw.items()}[f]
        mp.append({'when': {f: 'false', prev: 'false'}, 'apply': v(parts['post'], y)})
        for s in ('up', 'down'):
            mp.append({'when': {f: 'false', prev: 'false', s: 'true'}, 'apply': v(parts['post_' + s], y)})
        mp.append({'when': {f: 'false', 'up': 'false'}, 'apply': v(parts['rail'], y)})
        mp.append({'when': {f: 'false', 'down': 'false'}, 'apply': v(parts['sill'], y)})
        for e in extra:
            mp.append({'when': {f: 'false'}, 'apply': v(parts[e], y)})
    o.state(id, {'multipart': mp})


def namako():
    """菱に盛り上げた漆喰の目地。丸い山形を2本交差させる"""
    f = Mesh({'t': P + 'namako_0', 'w': P + 'shikkui_0', 'particle': P + 'namako_0'})
    f.box((0, 0, 0), (16, 16, 16), 't', faces=('north',), cull=True)
    s = np.sqrt(.5)
    pts, nr = [(-1.75, 0), (-.75, 1.15), (.75, 1.15), (1.75, 0)], [(-.9, .44), (-.4, .92), (.4, .92), (.9, .44)]
    for d, cuts in ((1, [None]), (-1, [(-1,), (1,)])):
        for c in cuts:
            r = Mesh(f.textures)
            T, S, C = np.array([s, d * s, 0]), np.array([-d * s, s, 0]), np.array([8, 8, 0])
            for k in range(3):
                n0, n1 = (S * nr[j][0] + np.array([0, 0, -1]) * nr[j][1] for j in (k, k + 1))
                q0, q1 = (S * pts[j][0] + np.array([0, 0, -1]) * pts[j][1] for j in (k, k + 1))
                uu = [2 + k * 1.2, 2 + k * 1.2 + 1.2]
                pt = [(*(C - T * 12 + q0), 0, uu[0]), (*(C + T * 12 + q0), 16, uu[0]), (*(C + T * 12 + q1), 16, uu[1]), (*(C - T * 12 + q1), 0, uu[1])]
                p3 = np.array([a[:3] for a in pt])
                nn = [n0, n0, n1, n1]
                if np.cross(p3[2] - p3[0], p3[3] - p3[1]) @ (n0 + n1) < 0:
                    pt, nn = pt[::-1], nn[::-1]
                r.quad(pt, 'w', normals=nn, cull='north', dir='north', lit='north', ao=False)
            pl = [(1, 0, 0, -1.1), (-1, 0, 0, -17.1), (0, 1, 0, 0), (0, -1, 0, -16)]
            if c:
                pl.append((*(T * c[0]), T @ C * c[0] + 1.0))
            f.add(r.clip(*pl))
    m = around(f)
    m.box((0, 0, 0), (16, 16, 16), 't', faces=('up', 'down'), cull=True)
    return m


def shitami(n=4, out=1.05, batten=True):
    """下見板: 下の縁が手前に出た板を重ねる。縦の押縁が段の影を区切る"""
    f = Mesh({'t': P + 'shitami_0', 'w': P + 'hashira', 'particle': P + 'shitami_0'})
    h = 16 / n
    for k in range(n):
        y0, y1 = 16 - (k + 1) * h, 16 - k * h
        u = (0, k * h, 16, (k + 1) * h)
        N = np.array([0, out, -h]) / np.hypot(out, h) * [1, 1, 1]
        f.quad([(16, y1, -.1, u[0], u[1]), (16, y0, -out, u[0], u[3]), (0, y0, -out, u[2], u[3]), (0, y1, -.1, u[2], u[1])], 't', normals=[N] * 4, cull='north', lit='north', ao=False)
        f.quad([(16, y0, -out, u[0], u[3] - .5), (16, y0, 0, u[0], u[3]), (0, y0, 0, u[2], u[3]), (0, y0, -out, u[2], u[3] - .5)], 't', cull='north', dir='north', lit='north', ao=False, tone=.62)
        for x, c in ((0, 'west'), (16, 'east')):
            q = [(x, y1, -.1, 8, u[1]), (x, y0, -out, 8 - out, u[3]), (x, y0, 0, 8, u[3])]
            f.quad(q if x == 0 else q[::-1], 't', cull=c, dir='north', lit='north', ao=False, tone=1.1)
    if batten:
        for x in (4, 12):
            f.box((x - .8, 0, -1.35), (x + .8, 16, 0), 'w', faces=('north', 'east', 'west'), uv={k: (x - .8, 0, x + .8, 16) if k == 'north' else (3, 0, 4.3, 16) for k in ('north', 'east', 'west')}, ao=False, lit='north', cull='north')
            f.box((x - .8, 0, -1.35), (x + .8, 16, 0), 'w', faces=('up', 'down'), cull=True, ao=False, lit='north')
    m = around(f)
    m.box((0, 0, 0), (16, 16, 16), 't', faces=('up', 'down'), cull=True)
    return m


def koshi(cap):
    """腰板: 縦板に押縁。上端に笠木"""
    b = Boxes({'t': P + 'koshi_0', 'w': P + 'hashira', 'y': P + 'nuki', 'particle': P + 'koshi_0'})
    b.box((0, 0, 0), (16, 16, 16), 't', cull=True)
    top = 13.6 if cap else 16
    for x in (0, 4, 8, 12):
        for a, c in (((x + 1.35, 0, -.55), (x + 2.65, top, 0)), ((x + 1.35, 0, 16), (x + 2.65, top, 16.55)), ((-.55, 0, x + 1.35), (0, top, x + 2.65)), ((16, 0, x + 1.35), (16.55, top, x + 2.65))):
            f = 'north' if a[2] < 0 else 'south' if a[2] == 16 else 'west' if a[0] < 0 else 'east'
            b.box(a, c, 'w', skip=({'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}[f],))
    if cap:
        b.box((-1, 13.6, -1), (17, 16, 17), {'side': 'y', 'down': 'y'})
        b.box((-1, 15.9, -1), (17, 16.01, 17), {'up': 'y'}, only=('up',))
    return b


def rounded(tex, r=7, seg=4, top=None):
    """北西の縦の角を丸めた立方体"""
    m = Mesh({'t': tex, 'u': top or tex, 'particle': tex})
    m.box((0, 0, 0), (16, 16, 16), 't', faces=('south', 'east'), cull=True)
    m.box((r, 0, 0), (16, 16, 16), 't', faces=('north',), cull=True)
    m.box((0, 0, r), (16, 16, 16), 't', faces=('west',), cull=True)
    pts = [(r - r * np.sin(a), r - r * np.cos(a)) for a in np.linspace(0, np.pi / 2, seg + 1)]
    for k in range(seg):
        (x0, z0), (x1, z1) = pts[k], pts[k + 1]
        n0, n1 = (x0 - r, 0, z0 - r), (x1 - r, 0, z1 - r)
        u0, u1 = 16 - r + k * r * 1.2 / seg, 16 - r + (k + 1) * r * 1.2 / seg
        u0, u1 = u0 - 16 * (u1 > 16), u1 - 16 * (u1 > 16)
        u0 = max(u0, 0)
        m.quad([(x0, 16, z0, u0, 0), (x0, 0, z0, u0, 16), (x1, 0, z1, u1, 16), (x1, 16, z1, u1, 0)], 't', normals=[n0, n0, n1, n1], dir='north' if k < seg / 2 else 'west', lit='north' if k < seg / 2 else 'west', ao=False)
    for y, f in ((16, 'up'), (0, 'down')):
        poly = [(16, 0)] + pts + [(0, 16), (16, 16)]
        q = [(x, y, z, x, z if f == 'up' else 16 - z) for x, z in poly]
        m.quad(q if f == 'up' else q[::-1], 'u', cull=f, dir=f)
    return m


def coping(tex, shape, r=7, seg=4):
    """天端の角を丸めた立方体。南（facing=north の低い側）の上の角が丸い"""
    m = Mesh({'t': tex, 'particle': tex})
    m.box((0, 0, 0), (16, 16, 16), 't', faces=('north', 'down'), cull=True)
    m.box((0, 0, 0), (16, 16 - r, 16), 't', faces=('south',), cull=True)
    m.box((0, 0, 0), (16, 16, 16 - r), 't', faces=('up',), cull=True)
    pts = [(16 - r + r * np.sin(a), 16 - r + r * np.cos(a)) for a in np.linspace(0, np.pi / 2, seg + 1)]     # (y, z)
    for k in range(seg):
        (y0, z0), (y1, z1) = pts[k], pts[k + 1]
        n0, n1 = (0, y0 - 16 + r, z0 - 16 + r), (0, y1 - 16 + r, z1 - 16 + r)
        a, b = r - k * r / seg, r - (k + 1) * r / seg
        m.quad([(0, y1, z1, 0, b), (0, y0, z0, 0, a), (16, y0, z0, 16, a), (16, y1, z1, 16, b)], 't', normals=[n1, n0, n0, n1], dir='south' if k < seg / 2 else 'up', lit='south' if k < seg / 2 else 'up', ao=False)
    e = Mesh(m.textures)
    for x, f in ((0, 'west'), (16, 'east')):
        poly = [(16, 0), (0, 0), (0, 16)] + pts
        q = [(x, y, z, z if x == 0 else 16 - z, 16 - y) for y, z in poly]
        e.quad(q if x == 0 else q[::-1], 't', cull=f, dir=f)
    if shape == 'straight':
        return m.add(e)
    if shape == 'outer':
        return coping_corner(tex, r, seg)
    e = e.drop(cull='west')
    return pairs(m, True).add(e, e.swap_xz())


def coping_corner(tex, r, seg):
    """天端の外角: 縦の角も丸め、頂点を球で受ける（北と西へ上る = 南東が丸い）。下に _kado が続く"""
    m, c = Mesh({'t': tex, 'particle': tex}), 16 - r
    an = np.linspace(0, np.pi / 2, seg + 1)
    m.box((0, 0, 0), (16, 16, 16), 't', faces=('north', 'west'), cull=True)
    m.box((0, 0, 0), (c, c, 16), 't', faces=('south',), cull=True)
    m.box((0, 0, 0), (16, c, c), 't', faces=('east',), cull=True)
    m.box((0, 0, 0), (c, 16, c), 't', faces=('up',), cull=True)
    e = Mesh(m.textures)
    for a, b in zip(an[:-1], an[1:]):                                     # 南の縁
        n0, n1 = (0, np.sin(a), np.cos(a)), (0, np.sin(b), np.cos(b))
        y0, z0, y1, z1 = c + r * np.sin(a), c + r * np.cos(a), c + r * np.sin(b), c + r * np.cos(b)
        e.quad([(0, y1, z1, 0, r * (1 - b / 1.571)), (0, y0, z0, 0, r * (1 - a / 1.571)), (c, y0, z0, c, r * (1 - a / 1.571)), (c, y1, z1, c, r * (1 - b / 1.571))], 't',
               normals=[n1, n0, n0, n1], dir='south' if a < .78 else 'up', lit='south' if a < .78 else 'up', ao=False)
        f = 'south' if a < .78 else 'east'
        u0, u1 = c + r * a / 1.571, c + r * b / 1.571
        P = lambda q, t: np.array([np.sin(q) * np.cos(t), np.sin(t), np.cos(q) * np.cos(t)])
        pt = lambda q, t, u, vv: (*(P(q, t) * r + [c, c, c]), u, vv)
        m.quad([(*(P(a, 0) * r + [c, c, c]), u0, r), (*(P(a, 0) * r + [c, 0, c]), u0, 16), (*(P(b, 0) * r + [c, 0, c]), u1, 16), (*(P(b, 0) * r + [c, c, c]), u1, r)], 't',
               normals=[P(a, 0), P(a, 0), P(b, 0), P(b, 0)], dir=f, lit=f, ao=False)
        for s, t in zip(an[:-1], an[1:]):
            vs, vt = r * (1 - s / 1.571), r * (1 - t / 1.571)
            g = f if s < .78 else 'up'
            m.quad([pt(a, t, u0, vt), pt(a, s, u0, vs), pt(b, s, u1, vs), pt(b, t, u1, vt)], 't', normals=[P(a, t), P(a, s), P(b, s), P(b, t)], dir=g, lit=g, ao=False)
    m.add(e, e.swap_xz())
    poly = [(0, 0), (0, 16)] + [(c + r * np.sin(a), c + r * np.cos(a)) for a in an] + [(16, 0)]
    m.quad([(x, 0, z, x, 16 - z) for x, z in poly][::-1], 't', cull='down', dir='down')
    for x, f in ((0, 'west'),):                                       # 西と北の面は丸みに合わせて切る
        m.q = [q for q in m.q if q[2].get('cull') not in ('west', 'north')]
        side = [(16, 0), (0, 0), (0, 16)] + [(c + r * np.sin(a), c + r * np.cos(a)) for a in an]
        w = Mesh(m.textures)
        w.quad([(x, y, z, z, 16 - y) for y, z in side], 't', cull=f, dir=f)
        m.add(w, w.swap_xz())
    return m


def batter(tex, top, shape):
    """反りのある石垣の1段。北へ引っ込みながら立ち上がる。top=False 手前半分 / True 奥半分"""
    d0 = 8 if top else 0
    m = Mesh({'t': tex, 'particle': tex})
    z0, z1 = 16 - d0, 8 - d0
    N = (0, 8, 16)
    u = (0, 0, 16, 16)
    m.quad([(0, 16, z1, u[0], 0), (0, 0, z0, u[0], 16), (16, 0, z0, u[2], 16), (16, 16, z1, u[2], 0)], 't', normals=[N] * 4, dir='south')
    if z1 > 0:
        m.box((0, 0, 0), (16, 16, z1), 't', faces=('up',), cull=True)
    m.box((0, 0, 0), (16, 16, z0), 't', faces=('down', 'north'), cull=True)
    for x, f in ((0, 'west'), (16, 'east')):
        q = [(x, 16, 0), (x, 0, 0), (x, 0, z0), (x, 16, z1)]
        q = [(*a, a[2] if x == 0 else 16 - a[2], 16 - a[1]) for a in q]
        m.quad(q if x == 0 else q[::-1], 't', cull=f)
    if shape == 'straight':
        return m
    inner = shape == 'inner'
    keep = 'east' if inner else 'west'
    s = Mesh(m.textures)
    s.q = [q for q in m.q if q[2].get('cull') not in ('east', 'west')]
    r = pairs(s, inner)
    e = Mesh(m.textures)
    e.q = [q for q in m.q if q[2].get('cull') == keep]
    return r.add(e, e.swap_xz())


FRONT = {'gui': {'rotation': [30, 45, 0], 'translation': [0, 0, 0], 'scale': [.625, .625, .625]}}


def slope_models(o, base, id, make, texs):
    """斜面の仲間のモデル一式。make(形) は左の角まで作る。右の角は鏡写し。返り値 {形: [変化…]}"""
    out = {}
    for shp in ('straight', 'inner', 'outer'):
        b = make(shp)
        for r, mm in (('', b),) + ((('_r', b.mirror_x()),) if shp != 'straight' else ()):
            n = f'{base}_{shp}{r}'
            if n not in o.done:
                o.put(_path(n), mm.json(), True)
                o.done.add(n)
            out[shp + r] = [o.model(f'{base}_{id}_{shp}{r}_{i}', n, {'t': t, 'particle': t}) for i, t in enumerate(texs)]
    return out


def slope_variants(pick):
    return {f'facing={d},half={h},shape={a}': [v(z, y) for z in pick(h, a.split('_')[0] + ('_r' if a.endswith('right') else ''))]
            for d, y in Y.items() for h in ('bottom', 'top') for a in ('straight', 'inner_left', 'inner_right', 'outer_left', 'outer_right')}


# ---- 登録 ---------------------------------------------------------------------------
def build(o):
    n3 = range(3)
    save = lambda n, f: [f(i).save(f'{P}{n}_{i}') and f'{P}{n}_{i}' for i in n3]
    T = dict(shikkui=save('shikkui', lambda i: nuri('shikkui', i)), shikkui_tsuchi=save('shikkui_tsuchi', lambda i: nuri('tsuchi_iro', i, .56, seed=31)),
             shikkui_ainezu=save('shikkui_ainezu', lambda i: nuri('ainezu', i, .54, seed=33)), tsuchikabe=save('tsuchikabe', arakabe))
    zai('kogecha', .50, vertical=True).save(P + 'hashira')
    zai('kogecha', .52).save(P + 'nuki')
    names = dict(shikkui=('漆喰', 'White Plaster', 'snow', '白壁。町家・蔵・城'), shikkui_tsuchi=('土色漆喰', 'Ochre Plaster', 'sand', '黄土の聚楽壁。茶屋・離れ'),
                 shikkui_ainezu=('藍鼠漆喰', 'Slate-Blue Plaster', 'light_blue', '青みの鼠壁。忍の里の屋敷'), tsuchikabe=('土壁', 'Straw Mud Wall', 'dirt', '荒壁。農家・納屋・塀'))
    mud = dict(sound='mud', hardness=1.0, tool='shovel')
    pl = dict(sound='plaster', hardness=1.2)
    for id, (ja, en, mp, use) in names.items():
        k = mud if id == 'tsuchikabe' else pl
        o.block(id, ja, en, 'cube', map=mp, use=use, mates='shinkabe_* koshiita', states='—', **k)
        m = o.cube(id, T[id])
        for sfx, kind, j, e, tg in (('_stairs', 'stairs', 'の階段', ' Stairs', 'stairs'), ('_slab', 'slab', 'の半ブロック', ' Slab', 'slabs'), ('_wall', 'wall', 'の塀', ' Wall', 'walls')):
            o.block(id + sfx, ja + j, en + e, kind, map=mp, tags=['minecraft:' + tg], use='塀・段・庇の下地', mates=id, states='バニラと同じ', **k)
            o.cut(id + sfx, 2 if sfx == '_slab' else 1, id)
        o.stairs(id + '_stairs', T[id][0])
        o.slab(id + '_slab', T[id][0], m[0])
        o.wall(id + '_wall', T[id][0])
    o.shaped('tsuchikabe', 8, ['CWC', 'SDS', 'CWC'], C='minecraft:clay_ball', W='minecraft:wheat', S='#minecraft:sand', D='minecraft:dirt')
    for id, d in (('shikkui', 'white'), ('shikkui_tsuchi', 'yellow'), ('shikkui_ainezu', 'blue')):
        o.shaped(id, 8, ['WWW', 'WDW', 'WWW'], W='tsuchikabe', D=f'minecraft:{d}_dye')
    # 真壁
    parts = frame_parts(o, 'k')
    for id, base, ja, en in (('shinkabe', 'shikkui', '真壁', 'Framed Plaster'), ('shinkabe_tsuchi', 'shikkui_tsuchi', '土色の真壁', 'Framed Ochre Plaster'),
                             ('shinkabe_ainezu', 'shikkui_ainezu', '藍鼠の真壁', 'Framed Slate Plaster'), ('shinkabe_arakabe', 'tsuchikabe', '荒壁の真壁', 'Framed Mud Wall')):
        bs = [v(f'{P}{base}' + (f'_{i}' if i else '')) for i in n3]
        for sfx, j, e, ex, use in (('', '', '', (), '続けて積むと外周にだけ柱と横木が出る。上に屋根が載る辺は横木を省く'), ('_hashira', '（間柱）', ' with Stud', ('mid',), '面の中央に柱。広い壁を割る'),
                                   ('_nuki', '（貫）', ' with Rail', ('nuki',), '面の中央に横木。窓の高さに回す')):
            i = id + sfx
            o.block(i, ja + j, en + e, 'frame', map=names[base][2], use=use, mates='shinkabe_* koushi_mado koshiita', itags=['ninkai:' + id], btags=['ninkai:shinkabe'],
                    states='up down north south east west (true=その側に真壁が続く)', **(mud if base == 'tsuchikabe' else pl))
            frame_state(o, i, bs, parts, ex)
            o.cut(i, 1, '#ninkai:' + id)
            b = Boxes({'t': T[base][0], 'h': P + 'hashira', 'y': P + 'nuki', 'particle': T[base][0]})
            b.box((0, 0, 0), (16, 16, 16), 't')
            for x in (-.7, 13.3):
                for z in (-.7, 13.3):
                    b.box((x, 0, z), (x + 3.4, 16, z + 3.4), 'h')
            b.box((-.4, 13.4, -.4), (16.4, 16, 16.4), 'y')
            b.box((-.5, 0, -.5), (16.5, 2.8, 16.5), 'y')
            if 'mid' in ex:
                b.box((6.6, 2.8, -.3), (9.4, 13.4, 16.3), 'h')
                b.box((-.3, 2.8, 6.6), (16.3, 13.4, 9.4), 'h')
            if 'nuki' in ex:
                b.box((-.3, 6.9, -.3), (16.3, 9.1, 16.3), 'y')
            r = f'{P}waku/{i}_item'
            o.put(_path(r), b.json(), True)
            o.item(i, r)
        o.shaped(id, 8, ['LPL', 'P P', 'LPL'], L='#minecraft:logs', P=base)
    # 板壁
    wood = dict(sound='wood', hardness=1.6, tool='axe', fire=[5, 20], fuel=300)
    ks = save('koshi', lambda i: tate('kogecha', i, n=4, tone=.42, amp=.07, knots=.05))
    o.block('koshiita', '腰板', 'Wainscot Boards', 'cap', map='brown', use='壁の下を守る縦板。積んだ一番上にだけ笠木が出る', mates='shikkui_* shinkabe_*', states='up (true=上にも腰板が続く)', **wood)
    for i in n3:
        for c in (False, True):
            b = koshi(c)
            b.textures.update(t=ks[i], particle=ks[i])
            o.put(_path(f'{P}koshiita{"_cap" if c else ""}_{i}'), b.json(), True)
    o.variants('koshiita', {f'up={u}': [v(f'{P}koshiita{c}_{i}') for i in n3] for u, c in (('true', ''), ('false', '_cap'))})
    o.item('koshiita', P + 'koshiita_cap_0')
    o.shaped('koshiita', 6, ['SSS', 'PPP', 'PPP'], S='#minecraft:wooden_slabs', P='#minecraft:planks')
    ss = save('shitami', lambda i: ita('sugi', i, n=4, tone=.44, amp=.075, gap=.05, knots=.10))
    o.block('shitamiita', '下見板', 'Weatherboard', 'cube', map='wood', use='重ねて張った横板の外壁。町家の妻・蔵', mates='yakisugi shinkabe_*', states='—', **wood)
    m = shitami()
    o.put(_path(P + 'shitamiita'), m.json(), True)
    o.variants('shitamiita', {'': [v(P + 'shitamiita')] + [v(o.model(f'{P}shitamiita_{i}', P + 'shitamiita', {'t': ss[i], 'particle': ss[i]})) for i in (1, 2)]})
    o.item('shitamiita', P + 'shitamiita')
    o.shaped('shitamiita', 6, ['PPP', 'S S', 'PPP'], S='minecraft:stick', P='#minecraft:planks')
    ys = save('yakisugi', yaki)
    o.block('yakisugi', '焼杉', 'Charred Cedar', 'cube', map='black', use='焼いて黒くした板壁。蔵・忍屋敷・港町', mates='shikkui shitamiita', states='—', **wood)
    m = o.cube('yakisugi', ys)
    for sfx, kind, j, e, tg in (('_stairs', 'stairs', 'の階段', ' Stairs', 'wooden_stairs'), ('_slab', 'slab', 'の半ブロック', ' Slab', 'wooden_slabs')):
        o.block('yakisugi' + sfx, '焼杉' + j, 'Charred Cedar' + e, kind, map='black', tags=['minecraft:' + tg], use='黒い段・庇', mates='yakisugi', states='バニラと同じ', **wood)
        o.cut('yakisugi' + sfx, 2 if kind == 'slab' else 1, 'yakisugi')
    o.stairs('yakisugi_stairs', ys[0])
    o.slab('yakisugi_slab', ys[0], m[0])
    o.shaped('yakisugi', 8, ['PPP', 'PCP', 'PPP'], P='#minecraft:planks', C='#minecraft:coals')
    # なまこ壁
    ns = save('namako', namako_tile)
    o.block('namako_kabe', 'なまこ壁', 'Namako Wall', 'cube', map='gray', use='平瓦を菱に張り、目地の漆喰を盛り上げた蔵の壁。白漆喰の下半分に', mates='shikkui koshiita', states='—', **{**pl, 'hardness': 1.8, 'needs_tool': True})
    o.put(_path(P + 'namako_kabe'), namako().json(), True)
    o.variants('namako_kabe', {'': [v(P + 'namako_kabe')] + [v(o.model(f'{P}namako_kabe_{i}', P + 'namako_kabe', {'t': ns[i], 'particle': ns[i]})) for i in (1, 2)]})
    o.item('namako_kabe', P + 'namako_kabe')
    o.shaped('namako_kabe', 8, ['PTP', 'T T', 'PTP'], P='shikkui', T='minecraft:gray_terracotta')
    # 日干し煉瓦と泥塗り
    for id, ja, en, f, mp, use in (('hiboshi_renga', '日干し煉瓦', 'Sun-Dried Brick', adobe, 'orange', '砂の里の壁。泥塗りの剥げた所や塀'), ('doronuri', '泥塗り壁', 'Smoothed Mud', doro, 'sand', '砂の里の丸い家。角は _kado、天端は _maru で丸める')):
        t = save(id, f)
        k = dict(sound='brick' if f is adobe else 'mud', hardness=1.4, map=mp)
        o.block(id, ja, en, 'cube', use=use, mates=id + '_*', states='—', **k)
        m = o.cube(id, t)
        fam = [('_stairs', 'stairs', 'の階段', ' Stairs', ['minecraft:stairs']), ('_slab', 'slab', 'の半ブロック', ' Slab', ['minecraft:slabs']), ('_wall', 'wall', 'の塀', ' Wall', ['minecraft:walls']),
               ('_kado', 'corner', 'の丸角', ' Rounded Corner', []), ('_maru', 'maru', 'の丸天端', ' Rounded Coping', [])]
        for sfx, kind, j, e, tg in fam:
            box = {'_kado': [[0, 0, 7, 16, 16, 16], [7, 0, 0, 16, 16, 7], [2.2, 0, 2.2, 7, 16, 7]]}.get(sfx)
            st = {'corner': 'facing(丸い隅 north=北西 east=北東 south=南東 west=南西) waterlogged', 'maru': 'facing(丸い側の反対。階段と同じ) shape half(常に bottom) waterlogged'}.get(kind, 'バニラと同じ')
            o.block(id + sfx, ja + j, en + e, kind, tags=tg, use={'_kado': '縦の角を丸める', '_maru': '壁の一番上・段の鼻を丸める'}.get(sfx, '段・塀'), mates=id, states=st, **k, **({'boxes': box, 'open': True} if box else {}))
            o.cut(id + sfx, 2 if sfx == '_slab' else 1, id)
        o.stairs(id + '_stairs', t[0])
        o.slab(id + '_slab', t[0], m[0])
        o.wall(id + '_wall', t[0])
        r = P + id + '_kado'
        o.put(_path(r), rounded(t[0]).json(), True)
        o.variants(id + '_kado', {f'facing={d}': [v(r, y), v(o.model(r + '_1', r, {'t': t[1], 'particle': t[1], 'u': t[1]}), y)] for d, y in Y.items()})
        o.item(id + '_kado', r)
        q = slope_models(o, P + 'maru', id, lambda shp: coping(t[0], shp), t[:2])
        o.variants(id + '_maru', slope_variants(lambda h, k: q[k]))
        o.item(id + '_maru', q['straight'][0], FRONT)
    o.shaped('hiboshi_renga', 8, ['SMS', 'MWM', 'SMS'], S='#minecraft:sand', M='minecraft:mud', W='minecraft:wheat')
    o.shaped('hiboshi_renga', 8, ['SMS', 'MWM', 'SMS'], name='hiboshi_renga_clay', S='#minecraft:sand', M='minecraft:clay_ball', W='minecraft:wheat')
    o.shapeless('doronuri', 4, ['hiboshi_renga'] * 4 + ['minecraft:clay_ball'])
    # 石垣
    for id, k, ja, en, use in (('ishigaki', 'nozura', '石垣（野面積み）', 'Castle Stone (Rough)', '自然石のまま積む。山城・里の外周・川岸'), ('ishigaki_uchikomi', 'uchikomi', '石垣（打込み）', 'Castle Stone (Hewn)', '角を打ち欠いて寄せた石。武家町・砦'),
                               ('ishigaki_kirikomi', 'kirikomi', '石垣（切込み）', 'Castle Stone (Fitted)', '隙間なく合わせた切石。大きな城・社の基壇')):
        t = save(id, lambda i, k=k: ishi(k, i))
        s = dict(sound='masonry', hardness=2.4, resistance=8, needs_tool=True, map='stone')
        tag = 'ninkai:' + id
        o.block(id, ja, en, 'cube', use=use, mates=id + '_*', states='—', itags=[tag], **s)
        m = o.cube(id, t)
        short = ja
        for sfx, kind, j, e, tg in (('_stairs', 'stairs', 'の階段', ' Stairs', ['minecraft:stairs']), ('_slab', 'slab', 'の半ブロック', ' Slab', ['minecraft:slabs']), ('_wall', 'wall', 'の塀', ' Wall', ['minecraft:walls']),
                                    ('_koubai', 'batter', 'の勾配', ' Batter', [])):
            o.block(id + sfx, short + j, en + e, kind, tags=tg, use='反りの付いた石垣の裾。下から half=bottom → 上の段に half=top（同じ列）→ 1つ奥で bottom… と積む' if kind == 'batter' else '段・縁石・低い塀', mates=id,
                    states='facing(引っ込んでいく向き) half(bottom=手前半分 top=奥半分) shape waterlogged' if kind == 'batter' else 'バニラと同じ', **s, **({'body': 'ishi'} if kind == 'batter' else {}))
            o.cut(id + sfx, 2 if sfx == '_slab' else 1, id)
        o.stairs(id + '_stairs', t[0])
        o.slab(id + '_slab', t[0], m[0])
        o.wall(id + '_wall', t[0])
        q = {h: slope_models(o, f'{P}koubai/{h}', id, lambda shp: batter(P + 'ishigaki_0', h == 'top', shp), t) for h in ('bottom', 'top')}
        o.variants(id + '_koubai', slope_variants(lambda h, k: q[h][k]))
        o.item(id + '_koubai', q['bottom']['straight'][0], FRONT)
    o.shaped('ishigaki', 8, ['SCS', 'CGC', 'SCS'], S='minecraft:stone', C='minecraft:cobblestone', G='minecraft:gravel')
    o.shaped('ishigaki', 8, ['SCS', 'CGC', 'SCS'], name='ishigaki_andesite', S='minecraft:andesite', C='minecraft:cobblestone', G='minecraft:gravel')
    o.cut('ishigaki_uchikomi', 1, 'ishigaki')
    o.cut('ishigaki_kirikomi', 1, 'ishigaki')

