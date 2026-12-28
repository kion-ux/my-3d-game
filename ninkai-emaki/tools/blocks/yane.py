"""屋根。瓦・銅板・茅の斜面、緩い斜面、軒、棟、鬼瓦、平屋根。

斜面は「上る距離 d(0..16) → 高さ h」の折れ線(profile)で決まり、角(隅棟・谷)は同じ面を対角線で切って合わせる。
facing=north（北へ上る）を基準に作り、blockstate の y で回す。
"""
import math

import numpy as np

from art.mat import *  # noqa: F403
from art.gen import SHAPES, Y, v
from art.model import Mesh, _path
from art.tex import Tex, smooth


# ---- 絵: 64x64 に部品をまとめる。R[名] = (x0,y0,x1,y1) px --------------------------------
R = dict(cover0=(0, 0, 12, 24), cover1=(12, 0, 24, 24), cover2=(24, 0, 36, 24), pan=(0, 24, 32, 48), lip=(36, 0, 48, 6), panlip=(32, 24, 64, 27),
         disk=(36, 8, 48, 20), flat=(32, 28, 64, 36), noshi=(32, 36, 64, 48), crown=(0, 48, 32, 60), edge=(32, 48, 64, 52), crownend=(50, 0, 64, 14))


def uv(name, a=0., b=0., c=1., d=1.):
    x0, y0, x1, y1 = R[name]
    return ((x0 + (x1 - x0) * a) / 4, (y0 + (y1 - y0) * b) / 4, (x0 + (x1 - x0) * c) / 4, (y0 + (y1 - y0) * d) / 4)


def tile_sheet(color, var=0, rows=3, gloss=1.0):
    t = Tex(64, 64, color, seed=21, tone=.5, wrap=False, steps=10)
    r = np.random.default_rng(100 + var)

    def region(n):
        x0, y0, x1, y1 = R[n]
        return t.rect(x0, y0, x1, y1), (t.X - x0 + .5) / (x1 - x0), (t.Y - y0 + .5) / (y1 - y0), t.X - x0, t.Y - y0, x1 - x0, y1 - y0

    def course(m, y, h, base):
        """1枚の瓦の上下: 上端は上の瓦の影、下端は明るい縁"""
        t.tone[m] = base
        t.tone[m & (y < 1)] -= .28
        t.tone[m & (y >= 1) & (y < 3)] -= .17
        t.tone[m & (y >= 3) & (y < 5)] -= .07
        t.tone[m] += (y[m] / h - .5) * .08
        t.tone[m & (y == h - 2)] += .12 * gloss
        t.tone[m & (y == h - 1)] -= .04

    for i in range(3):
        m, u, v, x, y, w, h = region(f'cover{i}')
        course(m, y, h, .60 + r.uniform(-.05, .05))
        t.tone[m] += (.13 * np.cos((u[m] - .42) * 4.4) - .05)
        hl = m & (x >= 4) & (x < 6) & (y >= 5 + i) & (y < h - 4 - i)      # 艶: 途切れる光の筋
        t.tone[hl] += .11 * gloss
        t.tone[m & (x == 5) & (y >= 9) & (y < 15)] += .08 * gloss
        t.tone[m & ((x == 0) | (x == w - 1))] -= .16
    m, u, v, x, y, w, h = region('pan')
    course(m, y, h, .47)
    p = 32 / rows
    k = np.mod(x + .5, p) / p                                  # 0,1=溝の中央 .5=丸瓦の中心
    dist = np.abs(k - .5) * p
    t.tone[m] += np.where(dist < p * .28 + 1.2, -.17, np.where(dist < p * .28 + 2.2, -.05, .05))[m]
    for i in range(rows + 1):
        t.tone[m & (np.floor(x / p + .5) == i)] += r.uniform(-.05, .05) if 0 < i < rows else 0
    m, u, v, x, y, w, h = region('lip')
    t.tone[m] = .34 - .10 * v[m]
    t.tone[m & (y == 0)] = .60
    m, u, v, x, y, w, h = region('panlip')
    t.tone[m] = .26
    t.tone[m & (y == 0)] = .52
    # 軒丸瓦: 珠文の輪に、三つの渦
    m, u, v, x, y, w, h = region('disk')
    cx, cy = x + .5 - w / 2, y + .5 - h / 2
    d = np.hypot(cx, cy)
    t.a[m & (d > w / 2 + .1)] = 0
    t.tone[m] = .46
    t.tone[m & (d > 4.7)] = (.60 - .035 * (cx + cy))[m & (d > 4.7)]
    t.tone[m & (d <= 4.7)] = .27
    ang = np.arctan2(cy, cx)
    sw = m & (d <= 3.7) & (np.mod(ang * 3 / (2 * np.pi) + d * .20, 1) < .56)
    t.tone[sw] = .60
    t.tone[m & (d < 1)] = .66
    # 軒平瓦: 下が波形、唐草の浮き彫り
    m, u, v, x, y, w, h = region('flat')
    k = np.mod(x + .5, p) / p
    bottom = 4.6 + 2.6 * np.sin(np.pi * np.mod(k + .5, 1))
    t.a[m & (y > bottom)] = 0
    t.tone[m] = .42
    t.tone[m & (y == 0)] = .62
    t.tone[m & (y >= np.floor(bottom))] = .28
    q = np.mod(k + .5, 1)
    vine = m & (np.abs(y + .5 - (3 + 1.1 * np.sin(q * 2 * np.pi))) < .62)
    t.tone[vine] = .60
    # 熨斗瓦（棟の横に積む薄い瓦）
    m, u, v, x, y, w, h = region('noshi')
    t.tone[m] = .46
    for i in range(3):
        t.tone[m & (y == i * 4)] = .64
        t.tone[m & (y == i * 4 + 3)] = .16
        t.tone[m & (y == i * 4 + 2)] = .36
        jx = (i * 11 + 5) % 32
        t.tone[m & (x == jx) & (y // 4 == i)] = .20
        t.tone[m & (x == (jx + 1) % 32) & (y // 4 == i) & (y % 4 < 3)] += .08
        t.tone[m & (y // 4 == i) & (np.mod(x - jx, 32) < 15)] += r.uniform(-.04, .05)
    # 冠瓦（棟のてっぺん。横倒しの丸瓦）
    m, u, v, x, y, w, h = region('crown')
    t.tone[m] = (.52 + .17 * np.cos((v - .36) * 4.4) - .06)[m]
    s = np.mod(x, 16)
    t.tone[m & (s == 0)] -= .30
    t.tone[m & (s == 1)] -= .14
    t.tone[m & (s == 15)] += .10
    t.tone[m & (y >= 3) & (y < 5) & (s > 4) & (s < 12)] += .10 * gloss
    m, u, v, x, y, w, h = region('edge')
    t.tone[m] = (.50 - .12 * v)[m]
    t.tone[m & (y == 0)] = .66
    t.tone[m & (np.mod(x, 16) == 0)] -= .2
    # 棟の端の丸
    m, u, v, x, y, w, h = region('crownend')
    cx, cy = x + .5 - w / 2, y + .5 - h / 2
    d = np.hypot(cx, cy)
    t.tone[m] = .30
    t.tone[m & (d <= 6.6)] = .62
    t.tone[m & (d <= 5.2)] = .30
    t.tone[m & (d <= 3.6)] = .56
    t.tone[m & (d <= 1.8)] = .34
    t.keep[:] = True
    return t


# ---- 斜面 ------------------------------------------------------------------------
class Prof:
    """折れ線の斜面。pts=[(d,h)…] 手前から奥へ。段(course)の境目もこの点に置く"""

    def __init__(self, *pts, end=None):
        self.p = np.array(pts, float)
        self.end = end                  # 奥に続く斜面の傾き(dh/dd)。厚みの向きをそちらに合わせ、裏の継ぎ目を閉じる

    def off(self, i):
        """折れ目 i で厚み 1 ぶん表へ離れる向き。前後の面の中間を取るので、反った裏にも隙間が出ない"""
        n = len(self)
        if i == n and self.end is not None:
            L = math.hypot(1, self.end)
            return np.array([0, 1 / L, self.end / L])
        a, b = self.seg(max(i - 1, 0))[2], self.seg(min(i, n - 1))[2]
        m = a + b
        return m * 2 / (m @ m)

    def seg(self, i):
        (d0, h0), (d1, h1) = self.p[i], self.p[i + 1]
        L = math.hypot(d1 - d0, h1 - h0)
        c, s = (d1 - d0) / L, (h1 - h0) / L
        a, b = np.array([0, h0, 16 - d0]), np.array([0, h1, 16 - d1])
        return a, b, np.array([0, c, s]), np.array([0, s, -c]), L

    def __len__(self):
        return len(self.p) - 1


STEEP = Prof((0, 0), (8, 8), (16, 16))
LOW_B, LOW_T = Prof((0, 0), (8, 4), (16, 8)), Prof((0, 8), (8, 12), (16, 16))
NOKI = Prof((0, 2.4), (7.4, 7.7), (16, 16), end=1)
NOKI_LOW = Prof((0, 1.4), (7.6, 4.3), (16, 8), end=.5)


class Body:
    """屋根材の寸法(px)。rows=1ブロックの筋の数 halfw/high=筋の半幅と高さ top=筋の上面の幅の比 lift=段の持ち上がり slab=斜面の厚み"""

    def __init__(self, name, rows=3, halfw=1.55, high=1.75, top=.56, lift=.85, slab=4.4, disk=2.35, drop=3.7, hip=(2.3, 2.5)):
        self.name, self.rows, self.halfw, self.high, self.top, self.lift, self.slab = name, rows, halfw, high, top, lift, slab
        self.disk, self.drop, self.hip = disk, drop, hip


KAWARA = Body('kawara')
DOUBAN = Body('douban', rows=2, halfw=.95, high=1.35, top=.72, lift=.22, disk=1.25, drop=2.6, hip=(1.7, 1.7))
KAYA = Body('kaya', rows=0, lift=.7, slab=8.5, hip=(3.2, 2.2))
ITA = Body('ita', rows=0, lift=1.15, slab=4.6, hip=(1.7, 1.7))


def tiles(m, prof, B=KAWARA, front=0.):
    """瓦の面。丸瓦は3面、平瓦は1段1枚。段ごとに下端が持ち上がる"""
    ex = np.array([1., 0, 0])
    rows, LIFT, w, wt = B.rows, B.lift, B.halfw, B.halfw * B.top
    p = 16 / max(rows, 1)
    pts = [(-w, 0), (-wt, B.high), (wt, B.high), (w, 0)]
    nr = [(-.96, .28), (-.42, .91), (.42, .91), (.96, .28)]
    us = [0, .30, .70, 1]
    for c in range(len(prof)):
        a, b, N, T, L = prof.seg(c)
        lo, hi = a + N * LIFT, b + N * .05
        if c == 0 and front:
            lo = lo - T * front
        v = 1
        m.quad([(*hi, *uv('pan', 0, 0)[:2]), (*lo, *uv('pan', 0, v)[:2]), (*(lo + ex * 16), *uv('pan', 1, v)[:2]), (*(hi + ex * 16), *uv('pan', 1, 0)[:2])], 't', ao=False)
        bot = a + N * -.1
        u = uv('panlip')
        m.quad([(*lo, u[0], u[1]), (*bot, u[0], u[3]), (*(bot + ex * 16), u[2], u[3]), (*(lo + ex * 16), u[2], u[1])], 't', ao=False, tone=.9)
        for r in range(rows):
            cx = (r + .5) * p
            pt = lambda e, q: e + ex * (cx + q[0]) + N * q[1]
            nm = f'cover{(r + c * 2) % 3}'
            for i in range(3):
                q0, q1 = pts[i], pts[i + 1]
                n0, n1 = ex * nr[i][0] + N * nr[i][1], ex * nr[i + 1][0] + N * nr[i + 1][1]
                k = uv(nm, us[i], 0, us[i + 1], 1)
                m.quad([(*pt(hi, q0), k[0], k[1]), (*pt(lo, q0), k[0], k[3]), (*pt(lo, q1), k[2], k[3]), (*pt(hi, q1), k[2], k[1])], 't',
                       normals=[n0, n0, n1, n1], ao=False)
            k = uv('lip')
            m.quad([(*pt(lo, pts[1]), k[0] + .6, k[1]), (*pt(lo, pts[0]), k[0], k[3]), (*pt(lo, pts[3]), k[2], k[3]), (*pt(lo, pts[2]), k[2] - .6, k[1])], 't', ao=False)
    return m


K = dict(ura=(0, 0, 32, 48), hafu=(32, 0, 64, 8), yoko=(32, 8, 64, 14), hara=(32, 14, 64, 20), kiguchi=(32, 20, 38, 26), hana=(32, 28, 64, 34), kiri=(32, 36, 64, 45))


def kv(name, a=0., b=0., c=1., d=1.):
    x0, y0, x1, y1 = K[name]
    return ((x0 + (x1 - x0) * a) / 4, (y0 + (y1 - y0) * b) / 4, (x0 + (x1 - x0) * c) / 4, (y0 + (y1 - y0) * d) / 4)


def under(m, prof, thick, back=True, front=True, over=0.):
    """野地板の裏・破風・木口"""
    n = len(prof)
    ex = np.array([16., 0, 0])
    for c in range(n):
        a, b, N, T, L = prof.seg(c)
        p0, p1 = a - prof.off(c) * thick, b - prof.off(c + 1) * thick
        if c == n - 1:                          # 軒の薄い板を、奥の斜面の中へ差し込む
            p1 = p1 + T * over
        k = kv('ura', 0, 1 - (c + 1) / n, 1, 1 - c / n)
        m.quad([(*p0, k[0], k[3]), (*p1, k[0], k[1]), (*(p1 + ex), k[2], k[1]), (*(p0 + ex), k[2], k[3])], 'w', dir='down')
    k = kv('kiri')
    if front:
        a, b, N, T, L = prof.seg(0)
        m.quad([(*a, k[0], k[1]), (*(a - N * thick), k[0], k[3]), (*(a - N * thick + ex), k[2], k[3]), (*(a + ex), k[2], k[1])], 'w')
    if back:
        a, b, N, T, L = prof.seg(n - 1)
        m.quad([(*(b + ex), k[0], k[1]), (*(b - N * thick + ex), k[0], k[3]), (*(b - N * thick), k[2], k[3]), (*b, k[2], k[1])], 'w', cull='north')
    return m


def verge(m, prof, B=KAWARA, side='both', out=.55, front=0.):
    """けらば（屋根の横の端）。破風板と、その上に被さる袖瓦。隣に同じ斜面が続く時は間引かれる"""
    if B.rows == 0:
        return verge_kaya(m, prof, side)
    n, thick = len(prof), B.slab
    for c in range(n):
        a, b, N, T, L = prof.seg(c)
        i, j = uv('edge', c / n, 0, (c + 1) / n, 1), kv('hafu', c / n, 0, c / n + .5, 1)
        if c == 0:
            a = a - T * front
        Na, Nb = prof.off(c), prof.off(c + 1)
        for x, f in ((0, 'west'), (16, 'east')):
            if side not in ('both', f):
                continue
            s = -1 if x == 0 else 1
            P = lambda e, q, o: (*(e + (Na if e is a else Nb) * q + [x + s * o, 0, 0]),)
            def strip(o, hi, lo, k, t, inward=False, **kw):
                q = [(*P(b, hi, o), k[2], k[1]), (*P(b, lo, o), k[2], k[3]), (*P(a, lo, o), k[0], k[3]), (*P(a, hi, o), k[0], k[1])]
                m.quad(q[::-1] if (s > 0) != inward else q, t, cull=f, ao=False, **kw)
            def cap(q0, o0, o1, k, t, up=True, **kw):
                q = [(*P(b, q0, o0), k[2], k[1]), (*P(a, q0, o0), k[0], k[1]), (*P(a, q0, o1), k[0], k[3]), (*P(b, q0, o1), k[2], k[3])]
                m.quad(q[::-1] if (s < 0) == up else q, t, cull=f, ao=False, **kw)
            strip(out + .5, 1.35, -1.1, i, 't')
            cap(1.35, -1.6, out + .5, (i[0], i[1], i[2], i[1] + .5), 't')
            strip(-1.6, 1.35, 0, (i[0], i[1], i[2], i[1] + .5), 't', True)
            cap(-1.1, out - .05, out + .5, (i[0], i[3] - .3, i[2], i[3]), 't', False)
            strip(out, -1.1, -thick - .9, j, 'w')
            strip(-.9, -thick, -thick - .9, (j[0], j[3] - .4, j[2], j[3]), 'w', True)
            cap(-thick - .9, -.9, out, (j[0], j[3] - .4, j[2], j[3]), 'w', False)
    return m


def bottom_line(prof, thick):
    """裏面の線を垂直の面で切った (z, y) の並び（奥→手前、y>=0）"""
    out = []
    for c in range(len(prof)):
        a, b, N, T, L = prof.seg(c)
        out += [a - prof.off(c) * thick, b - prof.off(c + 1) * thick]
    f = lambda z: float(np.interp(-z, [-q[2] for q in out], [q[1] for q in out]))
    zs = [0] + [q[2] for q in out if 0 < q[2] < 16]
    pts = [(z, f(z)) for z in sorted(set(zs))]
    r = []
    for i, (z, y) in enumerate(pts):
        if y > 0:
            r.append((z, y))
        elif r:
            z0, y0 = r[-1]
            r.append((z0 + (z - z0) * y0 / (y0 - y), 0))
            break
    else:
        a = out[0]
        if r and r[-1][1] > 0 and a[2] < 16:
            z0, y0 = r[-1]
            s = (out[1][1] - a[1]) / (a[2] - out[1][2])
            r.append((min(16, z0 + y0 / s), max(0, y0 - s * (16 - z0))))
    return r


def fill(m, prof, thick):
    """下の壁とつながる三角の埋め。下が詰まったブロックの時だけ出る"""
    line = bottom_line(prof, thick)
    if not line:
        return m
    for x, rev in ((0, False), (16, True)):
        pts = [(x, 0, 0, 0, 0)] + [(x, 0, line[-1][0], 0, 0)] + [(x, y, z, 0, 0) for z, y in reversed(line) if y > 0]
        pts = pts if not rev else pts[::-1]
        m.quad(pts, 'particle', when='down', skin=True, ao=False)
    h = line[0][1]
    m.quad([(16, h, 0, 0, 0), (16, 0, 0, 0, 0), (0, 0, 0, 0, 0), (0, h, 0, 0, 0)], 'particle', when='down', skin=True, cull='north')
    m.quad([(0, h, .02, 0, 0), (0, 0, .02, 0, 0), (16, 0, .02, 0, 0), (16, h, .02, 0, 0)], 'particle', when='north', skin=True, dir='south')
    return m


TEX = {'t': 'ninkai:block/yane/sumi_0', 'w': 'ninkai:block/yane/kigumi', 'particle': 'ninkai:block/yane/sumi_0'}


def kigumi():
    """屋根裏の木組みの絵 64x64。野地板に垂木、破風板、垂木の側面と腹、胡粉を塗った木口"""
    t = Tex(64, 64, 'itakabe', seed=31, wrap=False, tone=.42)
    x0, y0, x1, y1 = K['ura']
    m = t.rect(x0, y0, x1, y1)
    t.tone[m] = .30
    for i in range(6):
        yy = i * 8
        t.tone[m & (t.Y == yy)] -= .14
        t.tone[m & (t.Y == yy + 1)] += .05
    t.tone[m] += (t.noise(20, 2.2, 3) * .05)[m]
    for r in range(3):
        cx = (r + .5) * 32 / 3
        d = t.X + .5 - cx
        b = m & (abs(d) < 2.6)
        t.tone[b] = (.52 - d * .03)[b] + (t.noise(3, 22, 7) * .05)[b]
        t.tone[m & (d >= 2.6) & (d < 4.6)] -= .15
        t.tone[m & (d > -3.6) & (d <= -2.6)] -= .05
    for n, base in (('hafu', .50), ('yoko', .44), ('hara', .50), ('hana', .52), ('kiri', .36)):
        x0, y0, x1, y1 = K[n]
        m = t.rect(x0, y0, x1, y1)
        t.tone[m] = base
        grain(t, m, y0, y1, 1.6, .07, (), seed=y0)
        t.tone[m & (t.Y == y0)] += .13
        t.tone[m & (t.Y == y1 - 1)] -= .16
    x0, y0, x1, y1 = K['kiguchi']
    m = t.rect(x0, y0, x1, y1)
    t.fill('shikkui', m, .52)
    t.edges(m, .1, -.14)
    return t


def pairs(m, inner):
    """北へ上る面から角を作る。左回り(北と西へ上る)。外=対角線の手前側、内=奥側"""
    pl = (-1, 0, 1, 0) if not inner else (1, 0, -1, 0)
    a = m.clip(pl)
    return Mesh(m.textures).add(a, a.swap_xz())


def hip(prof, B=KAWARA, tex='t'):
    """隅棟。対角線に沿って伏せた太い丸瓦。profile の折れに合わせて折る"""
    m, (w, h) = Mesh(TEX), B.hip
    n = len(prof)
    for c in range(n):
        (d0, h0), (d1, h1) = prof.p[c], prof.p[c + 1]
        a, b = np.array([16 - d0, h0, 16 - d0]), np.array([16 - d1, h1, 16 - d1])
        T = (b - a) / np.linalg.norm(b - a)
        S = np.array([1, 0, -1]) / math.sqrt(2)
        U = np.cross(S, T)
        U = U if U[1] > 0 else -U
        pts = [(-w, -.4), (-w, .7), (-w * .52, h), (w * .52, h), (w, .7), (w, -.4)]
        nr = [(-1, .1), (-.9, .4), (-.4, .9), (.4, .9), (.9, .4), (1, .1)]
        vs = [0, .16, .34, .66, .84, 1]
        lo, hi = a + U * .7, b
        P = lambda e, q: e + S * q[0] + U * q[1]
        for i in range(5):
            k = uv('crown', c * .5, vs[i], c * .5 + .5, vs[i + 1])
            q0, q1 = pts[i], pts[i + 1]
            n0, n1 = S * nr[i][0] + U * nr[i][1], S * nr[i + 1][0] + U * nr[i + 1][1]
            m.quad([(*P(hi, q0), k[2], k[1]), (*P(lo, q0), k[0], k[1]), (*P(lo, q1), k[0], k[3]), (*P(hi, q1), k[2], k[3])], tex, normals=[n0, n0, n1, n1], ao=False)
        k = uv('crownend', .1, .1, .9, .9)
        m.quad([(*P(lo, pts[2]), k[0], k[1]), (*P(lo, pts[0]), k[0], k[3]), (*P(lo, pts[5]), k[2], k[3]), (*P(lo, pts[3]), k[2], k[1])], tex, ao=False)
    return m


def straight(prof, B=KAWARA):
    return fill(verge(under(tiles(Mesh(TEX), prof, B), prof, B.slab), prof, B), prof, B.slab)


def corner(prof, inner, B=KAWARA):
    """左(北+西)の角"""
    m = pairs(under(tiles(Mesh(TEX), prof, B), prof, B.slab, front=not inner), inner)
    e = verge(Mesh(TEX), prof, B, 'east' if inner else 'west')      # 角でも残る側面
    m.add(e, e.swap_xz(), corner_fill(prof, inner, B.slab))
    return m if inner else m.add(hip(prof, B))


def corner_fill(prof, inner, thick):
    f = fill(Mesh(TEX), prof, thick)
    line, o = bottom_line(prof, thick), Mesh(TEX)
    if not line:
        return o
    h = line[0][1]
    tri = lambda x: [q for q in f.q if q[2]['when'] == 'down' and abs(q[0][:, 0] - x).max() < 1e-6]
    if not inner:                       # 北面・西面に三角
        o.q += tri(0)
        o.add(o.swap_xz())
        a = Mesh(TEX)
        a.q = [q for q in f.q if q[2]['when'] == 'north']
    else:                               # 東面・南面に三角、北と西はいっぱい
        o.q += tri(16)
        o.q += [q for q in f.q if q[2]['when'] == 'down' and q[2].get('cull') == 'north']
        o.add(o.swap_xz())
        a = Mesh(TEX)
        a.q = [q for q in f.q if q[2]['when'] == 'north']
    if not inner:                       # 奥の壁の塞ぎは対角線で切る
        a.q = []
        z = .02
        pts = [(0, h, z, 0, 0), (0, 0, z, 0, 0), (min(16, line[-1][0]), 0, z, 0, 0)]
        a.quad(pts, 'particle', when='north', skin=True, dir='south')
    o.add(a, a.swap_xz())
    return o


def noki_trim(prof, B=KAWARA):
    """軒先: 軒丸瓦・軒平瓦・鼻板・垂木"""
    m = Mesh(TEX)
    a, b, N, T, L = prof.seg(0)
    ex = np.array([1., 0, 0])
    if B.rows == 0:
        return trim_kaya(m, prof)
    rows, p = B.rows, 16 / B.rows
    z, y = 16.75, a[1] + B.lift * N[1]
    k = uv('flat')
    m.quad([(0, y + .3, z, k[0], k[1]), (0, y - B.drop, z, k[0], k[3]), (16, y - B.drop, z, k[2], k[3]), (16, y + .3, z, k[2], k[1])], 't', ao=False, dir='south')
    k = uv('disk')
    r, z = B.disk, 17.2
    for i in range(rows):
        cx, cy = (i + .5) * p, y + B.high * .32
        m.quad([(cx - r, cy + r, z, k[0], k[1]), (cx - r, cy - r, z, k[0], k[3]), (cx + r, cy - r, z, k[2], k[3]), (cx + r, cy + r, z, k[2], k[1])], 't', ao=False, dir='south')
    # 鼻板
    y1, y0, z1, z0 = a[1] - .2, a[1] - 2.3, 15.9, 14.8
    k = kv('hana')
    m.quad([(0, y1, z1, k[0], k[1]), (0, y0, z1, k[0], k[3]), (16, y0, z1, k[2], k[3]), (16, y1, z1, k[2], k[1])], 'w', dir='south')
    m.quad([(0, y0, z1, k[0], k[1]), (0, y0, z0, k[0], k[3]), (16, y0, z0, k[2], k[3]), (16, y0, z1, k[2], k[1])], 'w', dir='down')
    m.quad([(16, y1, z0, k[0], k[1]), (16, y0, z0, k[0], k[3]), (0, y0, z0, k[2], k[3]), (0, y1, z0, k[2], k[1])], 'w', dir='north')
    return m


def taruki(prof, rows=3, deep=2.5, wide=1.15, start=1.5, board=1.7):
    """軒裏の垂木。先の木口は胡粉塗り"""
    m = Mesh(TEX)
    ex = np.array([1., 0, 0])
    p = 16 / rows
    for i in range(rows):
        cx = (i + .5) * p
        for c in range(len(prof)):
            a, b, N, T, L = prof.seg(c)
            Na, Nb = prof.off(c), prof.off(c + 1)
            a0, b0 = a - Na * board + (T * start if c == 0 else 0), b - Nb * board
            a1, b1 = a0 - Na * deep, b0 - Nb * deep
            for s in (-1, 1):
                k = kv('yoko', c / 2, 0, c / 2 + .5, 1)
                X = ex * (cx + s * wide)
                q = [(*(b0 + X), k[2], k[1]), (*(b1 + X), k[2], k[3]), (*(a1 + X), k[0], k[3]), (*(a0 + X), k[0], k[1])]
                m.quad(q[::-1] if s < 0 else q, 'w', ao=False, tone=.92)
            k = kv('hara', c / 2, 0, c / 2 + .5, 1)
            m.quad([(*(a1 + ex * (cx - wide)), k[0], k[1]), (*(b1 + ex * (cx - wide)), k[2], k[1]), (*(b1 + ex * (cx + wide)), k[2], k[3]),
                    (*(a1 + ex * (cx + wide)), k[0], k[3])], 'w', dir='down')
            if c == 0:
                k = kv('kiguchi')
                m.quad([(*(a0 + ex * (cx - wide)), k[0], k[1]), (*(a1 + ex * (cx - wide)), k[0], k[3]), (*(a1 + ex * (cx + wide)), k[2], k[3]),
                        (*(a0 + ex * (cx + wide)), k[2], k[1])], 'w', dir='south')
    return m


def noki(prof, shape='straight', B=KAWARA):
    inner, thick = shape == 'inner', B.slab - 2.7
    m = under(tiles(Mesh(TEX), prof, B, front=.8), prof, thick, front=False, over=1.5).add(noki_trim(prof, B), taruki(prof, board=thick))
    if shape == 'straight':
        return fill(verge(m, prof, B, front=1.3), prof, thick)
    m = pairs(m, inner)
    e = verge(Mesh(TEX), prof, B, 'east' if inner else 'west', front=1.3)
    m.add(e, e.swap_xz(), corner_fill(prof, inner, thick))
    return m if inner else m.add(hip(prof, B))


# ---- 茅葺き ------------------------------------------------------------------------
def verge_kaya(m, prof, side):
    """茅の切り口。層の縞が見える厚い小口"""
    n = len(prof)
    for c in range(n):
        a, b, N, T, L = prof.seg(c)
        k = uv('noshi', c / n, 0, (c + 1) / n, 1)
        for x, f in ((0, 'west'), (16, 'east')):
            if side in ('both', f):
                X = np.array([x, 0, 0])
                Na, Nb = prof.off(c), prof.off(c + 1)
                q = [(*(b + Nb * .6 + X), k[2], k[1]), (*(b - Nb * KAYA.slab + X), k[2], k[3]), (*(a - Na * KAYA.slab + X), k[0], k[3]), (*(a + Na * .6 + X), k[0], k[1])]
                m.quad(q if x == 0 else q[::-1], 't', cull=f, ao=False)
    return m


def trim_kaya(m, prof):
    """茅の軒: 斜めに切り揃えた厚い口"""
    a, b, N, T, L = prof.seg(0)
    ex, k = np.array([16., 0, 0]), uv('flat')
    p, q, r = a + N * 1.5 - T * .8, a - N * 2.6 - T * 1.6, a - N * (KAYA.slab - 2.2) + T * 1.5
    v = k[1] + (k[3] - k[1]) * .55
    m.quad([(*p, k[0], k[1]), (*q, k[0], v), (*(q + ex), k[2], v), (*(p + ex), k[2], k[1])], 't', dir='south', ao=False)
    m.quad([(*q, k[0], v), (*r, k[0], k[3]), (*(r + ex), k[2], k[3]), (*(q + ex), k[2], v)], 't', dir='south', ao=False, tone=.78)
    return m


# ---- 棟 --------------------------------------------------------------------------
def loft(m, pts, nr, vs, tex, u, z0=0., z1=16., normals=True, **kw):
    """断面 pts=[(z,y)…] を x=z0..z1 に伸ばす"""
    for i in range(len(pts) - 1):
        q0, q1 = pts[i], pts[i + 1]
        k = u(vs[i], vs[i + 1])
        n = [(0, *nr[i][::-1]), (0, *nr[i][::-1]), (0, *nr[i + 1][::-1]), (0, *nr[i + 1][::-1])] if normals else None
        m.quad([(z0, q0[1], q0[0], k[0], k[1]), (z0, q1[1], q1[0], k[0], k[3]), (z1, q1[1], q1[0], k[2], k[3]), (z1, q0[1], q0[0], k[2], k[1])], tex, normals=n, **kw)
    return m


def mune_body(apex, x0=0., x1=16., ends=True):
    """棟の積み瓦（x 方向に走る。中心 z=8）。apex=両側の斜面が出会う高さ"""
    m = Mesh(TEX)
    A = apex
    for w, y0, y1, v0, v1 in ((4.5, A - 3.4, A + 1.1, 0, .67), (3.7, A + 1.1, A + 2.9, .67, 1)):
        k = uv('noshi', x0 / 16, v0, x1 / 16, v1)
        m.quad([(x0, y1, 8 + w, k[0], k[1]), (x0, y0, 8 + w, k[0], k[3]), (x1, y0, 8 + w, k[2], k[3]), (x1, y1, 8 + w, k[2], k[1])], 't', dir='south', ao=False)
        m.quad([(x1, y1, 8 - w, k[0], k[1]), (x1, y0, 8 - w, k[0], k[3]), (x0, y0, 8 - w, k[2], k[3]), (x0, y1, 8 - w, k[2], k[1])], 't', dir='north', ao=False)
        k = uv('noshi', x0 / 16, 0, x1 / 16, .08)
        m.quad([(x0, y1, 8 - w, k[0], k[1]), (x0, y1, 8 + w, k[0], k[3]), (x1, y1, 8 + w, k[2], k[3]), (x1, y1, 8 - w, k[2], k[1])], 't', dir='up', ao=False)
        if ends:
            for x, f in ((x0, 'west'), (x1, 'east')):
                q = [(x, y1, 8 - w, 8, 9 + 3 * v0), (x, y0, 8 - w, 8, 9 + 3 * v1), (x, y0, 8 + w, 8 + w / 2, 9 + 3 * v1), (x, y1, 8 + w, 8 + w / 2, 9 + 3 * v0)]
                m.quad(q if x == x0 else q[::-1], 't', cull=f, dir=f, ao=False)
    r, B = 3.1, A + 2.9
    pts = [(8 - r, B), (8 - r, B + 1.2), (8 - r * .55, B + 3), (8 + r * .55, B + 3), (8 + r, B + 1.2), (8 + r, B)]
    nr = [(-1, 0), (-.92, .38), (-.4, .92), (.4, .92), (.92, .38), (1, 0)]
    loft(m, pts, nr, [0, .16, .36, .64, .84, 1], 't', lambda a, b: uv('crown', x0 / 16, a, x1 / 16, b), x0, x1, ao=False)
    if ends:
        k = uv('crownend')
        g = lambda z, y: (k[0] + (z - 8 + r) / (2 * r) * (k[2] - k[0]), k[3] - (y - B) / 3.1 * (k[3] - k[1]) * .6 - .7)
        for x, f in ((x0, 'west'), (x1, 'east')):
            for q in ([pts[1], pts[0], pts[5], pts[4]], [pts[2], pts[1], pts[4], pts[3]]):
                q = [(x, y, z, *g(z, y)) for z, y in q]
                m.quad(q if x == x0 else q[::-1], 't', cull=f, dir=f, ao=False)
    return m


HALF = Prof((0, 0), (8, 8))


def mune(pair=False, B=KAWARA):
    """棟 axis=x。pair=False: 1ブロック幅の頂に跨る / True: 南隣の棟と 2 つで 1 本になる（継ぎ目の上に積む）"""
    body = {'kawara': mune_body, 'douban': mune_douban, 'kaya': mune_kaya, 'ita': mune_douban}[B.name]
    if pair:
        return body(0).move(dz=8).clip((0, 0, -1, -16))
    s = verge(under(tiles(Mesh(TEX), HALF, B), HALF, B.slab, back=False, front=False), HALF, B).clip((0, 0, 1, 8))
    return body(8).add(s, s.mirror_z())


def mune_douban(apex, x0=0., x1=16.):
    """銅板の箱棟。角を丸めた箱に、短い押さえ木"""
    m, A = Mesh(TEX), apex
    pts = [(3.6, A - 3), (4.4, A + 2.2), (5.4, A + 3.4), (10.6, A + 3.4), (11.6, A + 2.2), (12.4, A - 3)]
    nr = [(-1, .1), (-.9, .4), (-.4, .9), (.4, .9), (.9, .4), (1, .1)]
    loft(m, pts, nr, [0, .42, .5, .82, .9, 1], 't', lambda a, b: uv('noshi', x0 / 16, a, x1 / 16, b), x0, x1, ao=False)
    k = uv('crownend')
    g = lambda z, y: (k[0] + (z - 3.6) / 8.8 * (k[2] - k[0]), k[3] - (y - A + 3) / 6.4 * (k[3] - k[1]))
    for x, f in ((x0, 'west'), (x1, 'east')):
        for q in ([pts[1], pts[0], pts[5], pts[4]], [pts[2], pts[1], pts[4], pts[3]]):
            q = [(x, y, z, *g(z, y)) for z, y in q]
            m.quad(q if x == x0 else q[::-1], 't', cull=f, dir=f, ao=False)
    for cx in (4, 12):
        m.box((cx - 1.1, A + 3.2, 4.2), (cx + 1.1, A + 5.0, 11.8), 'w', faces=('north', 'south', 'west', 'east', 'up'), uv={f: kv('yoko', 0, 0, .3, 1) for f in ('north', 'south', 'west', 'east', 'up')}, ao=False)
    return m


def mune_kaya(apex, x0=0., x1=16.):
    """茅の棟: 丸く被せた茅を竹で押さえ、千木(交差した木)を渡す"""
    m, A = Mesh(TEX), apex
    pts = [(1.4, A - 6.5), (2.6, A - .6), (5.2, A + 3), (10.8, A + 3), (13.4, A - .6), (14.6, A - 6.5)]
    nr = [(-.95, .2), (-.85, .5), (-.35, .94), (.35, .94), (.85, .5), (.95, .2)]
    loft(m, pts, nr, [0, .30, .46, .54, .70, 1], 't', lambda a, b: (0, 6 + a * 6, 8, 6 + b * 6), x0, x1, ao=False)
    k = uv('noshi')
    g = lambda z, y: (k[0] + z / 16 * (k[2] - k[0]), k[1] + (A + 3 - y) / 10 * (k[3] - k[1]))
    for x, f in ((x0, 'west'), (x1, 'east')):
        for q in ([pts[1], pts[0], pts[5], pts[4]], [pts[2], pts[1], pts[4], pts[3]]):
            q = [(x, y, z, *g(z, y)) for z, y in q]
            m.quad(q if x == x0 else q[::-1], 't', cull=f, dir=f, ao=False)
    for z, y in ((3.0, A + .4), (13.0, A + .4), (8, A + 3.4)):          # 竹
        c = uv('crown')
        q = [(z - .9, y - .5), (z - .5, y + .7), (z + .5, y + .7), (z + .9, y - .5)]
        loft(m, q, [(-.9, .3), (-.4, .9), (.4, .9), (.9, .3)], [0, .3, .7, 1], 't', lambda a, b: uv('crown', x0 / 16, a, x1 / 16, b), x0, x1, ao=False)
    for cx in (8,):                                              # 千木: 棟を挟んで交差する丸太
        for s in (-1, 1):
            d = np.array([0, .82, -s * .57])
            n = np.array([0, .57, s * .82])
            o = np.array([cx + s * .95, A + 3.2, 8.0])
            lo, hi = o - d * 9.5, o + d * 5.2
            X = np.array([.95, 0, 0])
            kk = kv('yoko', 0, 0, .8, .8)
            faces = [(-X + n * .95, X + n * .95), (X + n * .95, X - n * .95), (X - n * .95, -X - n * .95), (-X - n * .95, -X + n * .95)]
            for e0, e1 in faces:
                q = [(*(hi + e0), kk[2], kk[1]), (*(lo + e0), kk[0], kk[1]), (*(lo + e1), kk[0], kk[3]), (*(hi + e1), kk[2], kk[3])]
                p3 = np.array([r[:3] for r in q])
                if np.cross(p3[2] - p3[0], p3[3] - p3[1]) @ (e0 + e1) < 0:
                    q = q[::-1]
                m.quad(q, 'w', ao=False)
            e = kv('hana', 0, .15, .12, .8)
            q = [(*(hi - X + n * .95), e[0], e[1]), (*(hi - X - n * .95), e[0], e[3]), (*(hi + X - n * .95), e[2], e[3]), (*(hi + X + n * .95), e[2], e[1])]
            p3 = np.array([r[:3] for r in q])
            m.quad(q if np.cross(p3[2] - p3[0], p3[3] - p3[1]) @ d > 0 else q[::-1], 'w', ao=False)
    return m


# ---- 鬼瓦 -------------------------------------------------------------------------
ONI = """
............5677
..........567777
........56775555
.......567533333
......5675322222
.....56753222233
....567532223455
....567582222344
...5675288222455
...5675288882455
...5675228888834
...5675211888882
...5675219911887
...5675219901187
...5675341999157
...5675455111568
...5675566654688
...5675566546899
...5675565468898
....567554261178
....567542887666
...5676428777777
..56766418900909
.567776518900000
5677677518900222
5764467528202333
5746746752277333
5747646755777777
5764467645566666
5677776756454444
.56665.565.54444
................
""".split()


def oni_tex(color):
    """鬼瓦の顔 32x32。左半分を手で打った点描（0=影 9=明）を鏡に写し、左からの光を足す"""
    t = Tex(32, 32, color, seed=41, wrap=False, steps=10, tone=.5)
    lv = dict(zip('0123456789', (.03, .13, .23, .31, .39, .47, .55, .64, .75, .90)))
    for y, row in enumerate(ONI):
        for x, c in enumerate(row):
            for q in (x, 31 - x):
                if c == '.':
                    t.a[y, q] = 0
                else:
                    t.tone[y, q] = lv[c] - .006 * (q - 16)
    t.keep[:] = True
    return t


def oni(pair=False, B=KAWARA):
    """鬼瓦 facing=east（東の端を向く）。棟の端 1 ブロックと、面の板・角・眉・鼻の盛り上がり"""
    m = Mesh({**TEX, 'o': 'ninkai:block/yane/oni_sumi'}, render='cutout')
    body = mune(pair, B)
    m.add(body.drop(cull='east') if B.rows else body)
    A, s = (0, 1.) if pair else (8, 1.)
    f = Mesh(m.textures)
    cy, cz = A - 6.6, 8
    P = lambda u, v: (cy + (32 - v) / 2 * s, cz + (16 - u) / 2 * s)       # 絵の px → (y, z)。外から見て左が南…
    for x, d in ((17.4, 'east'), (14.6, 'west')):
        y1, z1 = P(0, 0)
        y0, z0 = P(32, 32)
        q = [(x, y1, z1, 0, 0), (x, y0, z1, 0, 16), (x, y0, z0, 16, 16), (x, y1, z0, 16, 0)]
        f.quad(q if d == 'east' else q[::-1], 'o', dir=d, ao=False)

    def lump(u0, v0, u1, v1, x1, x0=17.35, side=.8):
        (ya, za), (yb, zb) = P(u0, v0), P(u1, v1)
        k = (u0 / 2, v0 / 2, u1 / 2, v1 / 2)
        f.quad([(x1, ya, za, k[0], k[1]), (x1, yb, za, k[0], k[3]), (x1, yb, zb, k[2], k[3]), (x1, ya, zb, k[2], k[1])], 'o', dir='east', ao=False)
        for q, dd in (([(x0, ya, za), (x0, ya, zb), (x1, ya, zb), (x1, ya, za)], 'up'), ([(x1, yb, za), (x1, yb, zb), (x0, yb, zb), (x0, yb, za)], 'down'),
                      ([(x0, ya, za), (x1, ya, za), (x1, yb, za), (x0, yb, za)], 'south'), ([(x1, ya, zb), (x0, ya, zb), (x0, yb, zb), (x1, yb, zb)], 'north')):
            p3 = np.array(q, float)
            n = np.cross(p3[2] - p3[0], p3[3] - p3[1])
            want = dict(up=(0, 1, 0), down=(0, -1, 0), south=(0, 0, 1), north=(0, 0, -1))[dd]
            uvs = [(k[0], k[1]), (k[2], k[1]), (k[2], k[1] + .5), (k[0], k[1] + .5)]
            q = [(*a, *b) for a, b in zip(q, uvs)]
            f.quad(q if n @ np.array(want) > 0 else q[::-1], 'o', dir=dd, ao=False, tone=side)
    steps = ((.6, 10.2), (2.4, 8), (4, 6.2), (6, 4.3), (8, 3.3), (22.6, 1), (30.2, None))          # 輪郭に沿った厚み: (上の行, 左の列)
    for i, (v0, u0) in enumerate(steps[:-1]):
        (ya, za), (yb, zb) = P(u0, v0), P(32 - u0, steps[i + 1][0])
        prev = steps[i - 1][1] if i else 16
        f.quad([(14.7, ya, za, 2.1, 5), (14.7, yb, za, 2.1, 9), (17.3, yb, za, 3, 9), (17.3, ya, za, 3, 5)], 'o', dir='south', ao=False)
        f.quad([(17.3, ya, zb, 2.1, 5), (17.3, yb, zb, 2.1, 9), (14.7, yb, zb, 3, 9), (14.7, ya, zb, 3, 5)], 'o', dir='north', ao=False)
        for z0, z1 in ((zb, zb + (prev - u0) / 2), (za - (prev - u0) / 2, za)):
            f.quad([(14.7, ya, z0, 2.1, 5), (14.7, ya, z1, 2.1, 9), (17.3, ya, z1, 3, 9), (17.3, ya, z0, 3, 5)], 'o', dir='up', ao=False)
    for g in (lambda a, b: (a, b), lambda a, b: (32 - b, 32 - a)):       # 左右
        def two(a, y0, b, y1, x1):
            (p, q) = g(a, b)
            lump(p, y0, q, y1, x1)
        two(7, 7, 10, 10, 18.2)                                   # 眉の跳ね→眉根
        two(9, 9, 13, 12, 18.6)
        two(12, 10, 15, 14, 19.0)
        two(6, 15, 10, 19, 18.3)                                  # 頬
        two(0, 23, 5, 30, 18.6)                                   # 雲の渦
        two(4, 25, 8, 30, 18.1)
        two(8, 21, 10, 26, 18.7)                                  # 牙
    lump(12, 15, 20, 20, 19.4)
    lump(14, 13, 18, 16, 18.9)
    lump(9, 20, 23, 22, 18.8)
    lump(9, 26, 23, 29, 18.5)
    lump(12, 0, 20, 2, 18.2)
    for sg in (-1, 1):                                        # 角: 2 節で上へ反る
        q = [((17.2, A + 6.6, 8 + sg * 3.0), 1.15), ((18.2, A + 9.0, 8 + sg * 4.4), .85), ((18.0, A + 11.4, 8 + sg * 4.7), .15)]
        for i in range(2):
            (p0, w0), (p1, w1) = q[i], q[i + 1]
            p0, p1 = np.array(p0), np.array(p1)
            for n0 in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1)):
                n0 = np.array(n0, float)
                t0 = np.array([n0[2], 0, n0[0]])
                r = [(*(p1 + n0 * w1 - t0 * w1), 2, 5), (*(p0 + n0 * w0 - t0 * w0), 2, 7), (*(p0 + n0 * w0 + t0 * w0), 3.4, 7), (*(p1 + n0 * w1 + t0 * w1), 3.4, 5)]
                p3 = np.array([a[:3] for a in r])
                f.quad(r if np.cross(p3[2] - p3[0], p3[3] - p3[1]) @ n0 > 0 else r[::-1], 'o', ao=False)
    if pair:
        f = f.move(dz=8).clip((0, 0, -1, -16))
    return m.add(f)


# ---- 平屋根 -------------------------------------------------------------------------
def flat(y=0, B=KAWARA):
    """平らな瓦の半ブロック（下段）。上段は y=8"""
    pr = Prof((0, 5.4 + y), (8, 5.4 + y), (16, 5.4 + y))
    m = tiles(Mesh(TEX), pr, B)
    e = uv('edge')
    h = kv('hafu')
    top = 5.6 + y
    for f in ('north', 'south', 'west', 'east'):
        m.box((0, y + 3.4, 0), (16, top, 16), 't', faces=(f,), uv={f: (e[0], e[1], e[2], e[3])}, cull=True)
        m.box((0, y, 0), (16, y + 3.4, 16), 'w', faces=(f,), uv={f: h}, cull=True)
    k = kv('ura', 0, 0, 1, .67)
    m.box((0, y, 0), (16, y + 1, 16), 'w', faces=('down',), uv={'down': k}, cull=True)
    return m


# ---- 銅板・茅の絵（瓦と同じ割り付け R を使う）----------------------------------------------------
def copper_sheet(color='k_rokushou', var=0):
    """緑青の銅板。継ぎ目(ハゼ)と、雨筋、まだ赤い所"""
    t = Tex(64, 64, color, seed=51, tone=.52, wrap=False, steps=11)
    r = np.random.default_rng(200 + var)

    def region(n):
        x0, y0, x1, y1 = R[n]
        return t.rect(x0, y0, x1, y1), t.X - x0, t.Y - y0, x1 - x0, y1 - y0
    streak = t.noise(5, 40, 4 + var * 3) * .035 + t.noise(12, 40, 6 + var) * .035
    m, x, y, w, h = region('pan')
    t.tone[m] = (.50 + streak)[m]
    t.tone[m & (y == 0)] -= .16
    t.tone[m & (y == 1)] -= .07
    t.tone[m & (y == h - 1)] += .16
    d = np.abs(np.mod(x + .5, 16) - 8)
    t.tone[m & (d < 3.2)] -= .13
    t.tone[m & (d >= 3.2) & (d < 4.2)] -= .06
    if var:                                            # 継ぎ当てた、少し新しい板が 1 枚
        p = m & (x >= 8) & (x < 24)
        t.tone[p] += .045
        t.tone[p & (y == 2)] -= .05
    for i in range(3):
        m, x, y, w, h = region(f'cover{i}')
        u = (x + .5) / w
        t.tone[m] = (.56 + streak * .8)[m] + np.where(u < .28, .02, np.where(u > .72, -.10, .10))[m]
        t.tone[m & (y == 0)] -= .2
        t.tone[m & (y == h - 1)] += .10
    for n in ('lip', 'panlip'):
        m, x, y, w, h = region(n)
        t.tone[m] = .36
        t.tone[m & (y == 0)] = .66
    m, x, y, w, h = region('disk')
    t.tone[m] = .44
    t.edges(m, .2, -.12)
    m, x, y, w, h = region('flat')
    t.tone[m] = (.50 + streak)[m]
    t.tone[m & (y == 0)] = .74
    t.tone[m & (y >= h - 2)] -= .16
    m, x, y, w, h = region('noshi')
    t.tone[m] = (.52 + streak * .6)[m]
    t.tone[m & ((y == 5) | (y == 10))] += .12
    t.tone[m & ((y == 0) | (y == 11))] -= .08
    t.tone[m & (np.mod(x, 16) == 0)] -= .18
    t.tone[m & (np.mod(x, 16) == 1)] += .10
    m, x, y, w, h = region('crown')
    t.tone[m] = (.62 - .02 * y)[m]
    m, x, y, w, h = region('edge')
    t.tone[m] = .52
    t.tone[m & (y == 0)] = .74
    t.tone[m & (y == h - 1)] = .34
    m, x, y, w, h = region('crownend')
    t.tone[m] = .46
    t.edges(m, .18, -.14)
    c = np.hypot(x + .5 - w / 2, y + .5 - h / 2)
    t.fill('kin', m & (c < 4) & (c >= 2.4), .56)
    t.fill('kin', m & (c < 1.2), .6)
    t.a[:] = 1
    _ = r
    return t


def kaya_sheet(color='k_wara', var=0):
    """茅。面は下へ流れる茎、口は切り揃えた茎の粒と層"""
    t = Tex(64, 64, color, seed=61, tone=.5, wrap=False, steps=11)

    def region(n):
        x0, y0, x1, y1 = R[n]
        return t.rect(x0, y0, x1, y1), t.X - x0, t.Y - y0, x1 - x0, y1 - y0
    s = Tex(32, 24, color, seed=62 + var)               # 横につながる茎。1本ずつ上から下へ重ねる
    straw = s.noise(9, 24, 2) * .05
    q = np.random.default_rng(620 + var)
    for i in range(210):
        cx, y1, L = q.uniform(0, 32), q.uniform(2, 27), q.uniform(5, 12)
        lean = q.uniform(-.10, .10)
        col = np.abs((s.X + .5 - cx - lean * (s.Y - y1) + 16) % 32 - 16) < .55
        k = (s.Y + .5 > y1 - L) & (s.Y + .5 <= y1)
        z = q.choice([-.10, -.05, .0, .05, .10])
        straw = np.where(col & k, z + .05 * (s.Y - y1 + L) / L, straw)
        straw = np.where(col & (np.floor(y1) == s.Y), z + .12, straw)          # 切り口の明るい先
        straw = np.where(np.roll(col, 1, 1) & k & (s.Y > y1 - 2), straw - .035, straw)
    y0 = R['pan'][1]
    t.tone[y0:y0 + 24, 0:32] = .52 + straw
    m, x, y, w, h = region('pan')
    edge = np.zeros_like(t.tone)
    edge[y0:y0 + 24, 0:32] = 1.5 + s.noise(3.2, 24, 9)[0][None] * 1.4          # 段の影は波打つ
    t.tone[m & (y < edge)] -= .13
    t.tone[m & (y >= edge) & (y < edge + 1.5)] -= .05
    def cut(n, layers, base):
        m, x, y, w, h = region(n)
        g = Tex(32, 32, color, seed=63)
        n1 = np.tile(np.where(g.rng.random((32, 32)) < .34, -.13, np.where(g.rng.random((32, 32)) < .25, .10, 0)), (2, 2))
        t.tone[m] = base + n1[:64, :64][m]
        for i in range(layers):
            yy = round((i + 1) * h / layers) - 1
            t.tone[m & (y == yy)] -= .20
            t.tone[m & (y == (yy + 1))] += .10
    cut('noshi', 3, .50)
    cut('flat', 2, .56)
    for n in ('lip', 'panlip', 'edge', 'cover0', 'cover1', 'cover2', 'disk', 'crownend'):
        m, *_ = region(n)
        t.tone[m] = .40 + straw[(t.Y.astype(int) % 24)[m], (t.X.astype(int) % 32)[m]]
    x0, y0, x1, y1 = R['crown']                          # 押さえの竹
    m = t.rect(x0, y0, x1, y1)
    b = transpose(bamboo(Tex(32, 32, 'susutake', seed=64), 2, 1))
    v = np.clip(((t.Y - y0) / 12 * 16).astype(int), 0, 15)
    t.fill('susutake', m)
    t.tone[m] = b.tone[v[m], (t.X.astype(int) - x0)[m]] + .06
    t.keep[:] = True
    return t


def ita_sheet(color='furuki', var=0):
    """板葺き。割り板を少しずつずらして重ねる。雨に晒された銀鼠と、差し替えた新しい板"""
    t = Tex(64, 64, color, seed=71, tone=.5, wrap=False, steps=13)

    def region(n):
        x0, y0, x1, y1 = R[n]
        return t.rect(x0, y0, x1, y1), t.X - x0, t.Y - y0, x1 - x0, y1 - y0
    r = np.random.default_rng(710 + var)
    g = t.noise(1.6, 18, 3 + var) * .10 + t.noise(5, 30, 5 + var) * .05
    m, x, y, w, h = region('pan')
    edges = [0]
    while edges[-1] < w:
        edges.append(edges[-1] + r.integers(4, 8))
    for a, b in zip(edges[:-1], edges[1:]):
        k = m & (x >= a) & (x < min(b, w))
        q = r.uniform(-.09, .09)
        t.tone[k] = (.50 + q + g)[k]
        if r.random() < .07:
            t.fill('furuki', k, np.clip(t.tone + .17, 0, 1))                 # 差し替えた板
        cut = r.uniform(0, 1.6)
        t.tone[k & (x == a)] -= .20
        t.tone[k & (x == a + 1)] += .06
        t.tone[k & (y < 2 + cut)] -= .17
        t.tone[k & (y >= h - 2)] += .10
        if r.random() < .5:                                                   # 干割れ
            cx, y0 = r.integers(a + 1, max(a + 2, b - 1)), r.integers(4, h - 6)
            t.tone[k & (x == cx) & (y > y0) & (y < y0 + r.integers(4, 10))] -= .16
    t.fill('koke2', m & (t.noise(5, 6, 21 + var) + (h - y) / h * .5 > 1.02), .40)
    for n in ('lip', 'panlip', 'edge', 'cover0', 'cover1', 'cover2', 'disk', 'crownend', 'noshi', 'flat', 'crown'):
        m, x, y, w, h = region(n)
        t.tone[m] = (.46 + t.noise(14, 2.0, 8) * .10)[m]
        t.tone[m & (y == 0)] += .16
        t.tone[m & (y == h - 1)] -= .16
        if n in ('noshi', 'flat'):
            t.tone[m & (np.mod(y, 4) == 3)] -= .16
        if n == 'flat':
            t.tone[m & (np.mod(x, 7) == 0)] -= .18
    t.keep[:] = True
    return t


# ---- 書き出し -------------------------------------------------------------------------
P = 'ninkai:block/yane/'
KINDS = dict(                               # 色: (部材, 階調, 日本語, 英語, 材料, 地図の色)
    sumi=(KAWARA, 'k_sumi', '墨瓦', 'Ink Tile', 'minecraft:gray_terracotta', 'black'),
    shu=(KAWARA, 'k_shu', '朱瓦', 'Vermilion Tile', 'minecraft:red_terracotta', 'red'),
    aomidori=(KAWARA, 'k_aomidori', '青緑瓦', 'Teal Tile', 'minecraft:cyan_terracotta', 'teal'),
    kogecha=(KAWARA, 'k_kogecha', '焦茶瓦', 'Umber Tile', 'minecraft:brown_terracotta', 'brown'),
    rokushou=(DOUBAN, 'k_rokushou', '銅緑', 'Verdigris Copper', '#ninkai:copper_sheets', 'copper'),
    wara=(KAYA, 'k_wara', '茅葺き', 'Thatch', 'minecraft:hay_block', 'yellow'),
    furukaya=(KAYA, (0x3A3A2C, 0x74705A, 0xA8A488), '古茅', 'Mossy Thatch', 'yane_wara', 'gray'),
    itabuki=(ITA, 'furuki', '板葺き', 'Shingle', '#minecraft:wooden_slabs', 'gray'))
PARTS = dict(                               # 接尾: (種類, 日本語, 英語, 石切台で1個から, 用途)
    _=('roof', 'の屋根', 'Roof', 1, '45度の斜面。1段で1ブロック上がる'),
    _noki=('roof', 'の軒', 'Eave', 1, '斜面の一番下。軒丸瓦と白い木口の垂木が付き、壁より1ブロック外へ出す'),
    _yuru=('roof_low', 'の緩い屋根', 'Gentle Roof', 2, '22.5度。half=bottom の奥に half=top を置いて2ブロックで1段上がる'),
    _yuru_noki=('roof_low', 'の緩い軒', 'Gentle Eave', 2, '緩い屋根の一番下。half=bottom で置く'),
    _mune=('mune', 'の棟', 'Ridge', 1, '頂に跨る棟。幅が奇数なら1列(pair=none)、偶数なら隣り合う2列が1本になる(pair=相方の向き)'),
    _oni=('oni', 'の鬼瓦', 'Ogre Ridge-End', 1, '棟の両端。facing=外を向く側'),
    _slab=('slab', 'の平屋根', 'Roof Slab', 2, '平らな瓦の半ブロック。塀や庇の上に'))
ST = dict(roof='facing(上る向き) shape half(常に bottom) waterlogged', roof_low='facing half shape waterlogged', mune='axis pair waterlogged',
          oni='facing pair waterlogged', slab='type waterlogged')


def roof_states(name, lo, hi):
    """lo/hi = half ごとの名前。name(部品名) → 変化つきのモデル一覧"""
    out = {}
    for f, y in Y.items():
        for h, n in (('bottom', lo), ('top', hi)):
            for s in SHAPES:
                k = s.split('_')[0] + ('_r' if s.endswith('right') else '')
                out[f'facing={f},half={h},shape={s}'] = [v(m, y, weight=w) for m, w in name(f'{n}_{k}')]
    return out


def build(o):
    kigumi().save(P + 'kigumi')
    put = lambda m, r: o.put(_path(P + r), m.json(), True)
    for B in (KAWARA, DOUBAN, KAYA, ITA):
        n = B.name + '/'
        for nm, (pr, f) in dict(slope=(STEEP, 0), noki=(NOKI, 1), yuru_b=(LOW_B, 0), yuru_t=(LOW_T, 0), yuru_noki=(NOKI_LOW, 1)).items():
            for shp in ('straight', 'inner', 'outer'):
                m = noki(pr, shp, B) if f else straight(pr, B) if shp == 'straight' else corner(pr, shp == 'inner', B)
                put(m, n + nm + '_' + shp)
                if shp != 'straight':
                    put(m.mirror_x(), n + f'{nm}_{shp}_r')
        put(mune(False, B), n + 'mune')
        put(mune(True, B), n + 'mune_pair')
        put(oni(False, B), n + 'oni')
        put(oni(True, B), n + 'oni_pair')
        put(oni(True, B).mirror_z(), n + 'oni_pair_r')
        put(flat(0, B), n + 'slab')
        put(flat(8, B), n + 'slab_top')
    for c, (B, ramp, ja, en, src, mapc) in KINDS.items():
        make = {'kawara': tile_sheet, 'douban': copper_sheet, 'kaya': kaya_sheet, 'ita': ita_sheet}[B.name]
        for i in (0, 1):
            make(ramp, i).save(f'{P}{c}_{i}')
        oni_tex('k_kogecha' if B.rows == 0 else ramp).save(f'{P}oni_{c}')
        done = {}

        def mod(name, i=0):
            if (name, i) not in done:
                done[name, i] = o.model(f'{P}{c}/{name}' + (f'_{i}' if i else ''), f'{P}{B.name}/{name}',
                                        {'t': f'{P}{c}_{i}', 'particle': f'{P}{c}_{i}', **({'o': f'{P}oni_{c}'} if name.startswith('oni') else {})})
            return done[name, i]
        two = lambda n: [(mod(n), 3), (mod(n, 1), 1)]
        solo = lambda n: [(mod(n), None)]
        base = 'yane_' + c
        phys = dict(sound='tile', hardness=1.4, needs_tool=True, tool='pickaxe') if B is KAWARA else dict(sound='copper', hardness=2, needs_tool=True, tool='pickaxe') \
            if B is DOUBAN else dict(sound='wood', hardness=1.2, tool='axe', fire=[5, 20], fuel=300) if B is ITA else dict(sound='straw', hardness=.8, tool='hoe', fire=[30, 60], fuel=300)
        for sfx, (kind, pj, pe, cnt, use) in PARTS.items():
            i = base + sfx.rstrip('_')
            o.block(i, ja + pj, f'{en} {pe}', kind, map=mapc, body=B.name, use=use, states=ST[kind], mates=f'yane_{c}_*',
                    itags=[] if cnt > 1 else [f'ninkai:yane/{c}'], btags=['ninkai:yane'] + (['minecraft:slabs'] if kind == 'slab' else ['minecraft:stairs'] if kind == 'roof' else []), **phys)
            o.cut(i, cnt, f'#ninkai:yane/{c}')
        o.shaped(base, 8, ['T  ', 'TT ', 'TTT'], T=src)
        o.cut(base, 1, src, base + '_src')
        o.variants(base, roof_states(two, 'slope', 'slope'))
        o.variants(base + '_noki', roof_states(solo, 'noki', 'noki'))
        o.variants(base + '_yuru', roof_states(two, 'yuru_b', 'yuru_t'))
        o.variants(base + '_yuru_noki', roof_states(solo, 'yuru_noki', 'yuru_noki'))
        a, b = mod('mune'), mod('mune_pair')
        o.variants(base + '_mune', {'axis=x,pair=none': v(a), 'axis=z,pair=none': v(a, 90), 'axis=x,pair=south': v(b), 'axis=x,pair=north': v(b, 180),
                                    'axis=z,pair=west': v(b, 90), 'axis=z,pair=east': v(b, 270)}
                   | {f'axis=x,pair={p}': v(a) for p in ('east', 'west')} | {f'axis=z,pair={p}': v(a, 90) for p in ('north', 'south')})
        q = {}
        cw = dict(north='east', east='south', south='west', west='north')
        for f in Y:
            y = Y[f] - 90
            q |= {f'facing={f},pair=none': v(mod('oni'), y), f'facing={f},pair={cw[f]}': v(mod('oni_pair'), y), f'facing={f},pair={cw[cw[cw[f]]]}': v(mod('oni_pair_r'), y),
                  f'facing={f},pair={f}': v(mod('oni'), y), f'facing={f},pair={cw[cw[f]]}': v(mod('oni'), y)}
        o.variants(base + '_oni', q)
        o.state(base + '_slab', {'multipart': [{'when': {'type': 'bottom|double'}, 'apply': v(mod('slab'))}, {'when': {'type': 'top|double'}, 'apply': v(mod('slab_top'))}]})
        front = {'gui': {'rotation': [30, 45, 0], 'translation': [0, 0, 0], 'scale': [.6, .6, .6]}}
        for sfx, m, d in (('', 'slope_straight', front), ('_noki', 'noki_straight', front), ('_yuru', 'yuru_b_straight', front), ('_yuru_noki', 'yuru_noki_straight', front),
                          ('_mune', 'mune', None), ('_oni', 'oni', {'gui': {'rotation': [20, 135, 0], 'translation': [0, -1, 0], 'scale': [.6, .6, .6]}}), ('_slab', 'slab', None)):
            o.item(base + sfx, mod(m), d)
    o.tag('item', 'ninkai:copper_sheets', *('minecraft:' + a + 'cut_copper' for a in ('', 'exposed_', 'weathered_', 'oxidized_', 'waxed_', 'waxed_exposed_', 'waxed_weathered_', 'waxed_oxidized_')))
