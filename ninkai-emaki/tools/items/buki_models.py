"""刀と武器10種の立体。握り=(0,0,0)、切っ先は -Z、刃は -Y（拳の先の側）。鞘は体の骨に付く。
python3 tools/items/buki_models.py [名前…] [--view 出力先の頭]     手の物・鞘・背負いをまとめて書き出す"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))
from nk.mathx import norm, to_euler  # noqa: E402
from nk.model import Model, V  # noqa: E402
from nk.paint import *  # noqa: E402,F403
from nk.paint import layer  # noqa: E402

KURO_U = (0x0B090F, 0x1D1A24, 0x7A748C)          # 黒漆
SHU_U = (0x6E1410, 0xC2341F, 0xF08050)           # 朱漆
TAN_U = (0x3A140C, 0x7E2E1A, 0xD07848)           # 溜塗り
HAGANE = (0x343A48, 0x8E99AA, 0xFFFFFF)
KUROGANE = (0x15161C, 0x3A3D48, 0x9AA0AE)        # 黒鉄
SAME = (0x8E8470, 0xE4DCC6, 0xFFFDF2)            # 鮫皮
D6 = dict(density=6)
_C = np.cos
_S = np.sin


def P_(x, y, z, rx=0, ry=0, rz=0, s=1.0, fit=False):
    d = {'pos': [x, y, z], 'rot': [rx, ry, rz], 'scale': s}
    if fit:
        d['fit'] = True
    return d


# ---------------------------------------------------------------- 刃
class Yaiba:
    """片刃の刀身。s=鍔元からの長さ。棟の線が反り、刃の線は切っ先で棟へ登る"""

    def __init__(self, L, w0, w1, th, sori, z0=-1.2, kis=2.2, shinogi=.40, wave='notare', hi=False, seed=0, power=1.7, swell=0.0, y0=None):
        self.L, self.w0, self.w1, self.th, self.sori, self.z0, self.kis, self.sg, self.wave, self.hi, self.seed, self.power, self.swell = L, w0, w1, th, sori, z0, kis, shinogi, wave, hi, seed, power, swell
        self.y0 = w0 / 2 if y0 is None else y0

    def mune(self, s):
        return self.y0 + self.sori * np.clip(s / self.L, 0, 1) ** self.power

    def body(self, s):
        q = np.clip(s / self.L, 0, 1)
        return self.w0 + (self.w1 - self.w0) * q + self.swell * np.sin(np.clip((q - .25) / .75, 0, 1) * math.pi) ** 1.5

    def width(self, s):
        u = np.clip((s - (self.L - self.kis)) / self.kis, 0, 1)
        return self.body(s) * np.clip(1 - u ** 2.1, .012, 1)

    def hamon(self, s):
        """刃先から焼きの境までの幅（刀身の幅に対する割合）"""
        k, q = self.wave, self.seed
        if k == 'suguha':                  # 直刃。わずかに揺れる
            return .27 + .012 * _S(s * 2.1 + q)
        if k == 'notare':                  # 湾れ。ゆるい大波
            return .30 + .085 * _S(s * 1.15 + q) + .03 * _S(s * 2.9 + q)
        if k == 'gunome':                  # 互の目。並んだ丸い山
            return .22 + .17 * np.abs(_S(s * 1.35 + q)) ** .7
        if k == 'choji':                   # 丁子。頭の大きな蕾が不揃いに
            return .20 + .15 * np.abs(_S(s * 1.5 + q)) ** .5 + .09 * np.abs(_S(s * 2.7 + q * 2)) ** .6
        return .23 + .20 * np.clip(_S(s * .95 + q), -.2, 1) + .06 * np.abs(_S(s * 3.1 + q))     # 濤瀾。大きな波頭

    @property
    def mat(self):
        y = self

        @layer
        def f(c):
            s = y.z0 - c.P[..., 2]
            w, bw = np.maximum(y.width(s), .02), y.body(s)
            v = (y.mune(s) - c.P[..., 1])              # 棟からの深さ(px)
            r = v / bw                                    # 0=棟 1=刃（切っ先の外まで含めた幅で）
            e = (w - v) / bw                              # 刃先からの距離
            tip = s > y.L - y.kis                         # 横手から先
            sh = r < y.sg
            hada = fbm(np.stack([s * .9, r * 5, s * 0 + y.seed], -1), 1, 41, 2) - .5
            c.base(HAGANE, .40)
            c.tone += hada * .16 + .07 * _S(s * .8 + 1)
            # 鎬地: 磨かれて暗く、長い映り込みが流れる
            m = sh & ~tip
            c.tone[m] = (.30 + .10 * _S(s * .45 + r * 4) + .20 * (np.abs(r - y.sg * .42 + .05 * _S(s * .5)) < .05))[m]
            if y.hi:                                      # 樋
                g = m & (s > .8) & (s < y.L - y.kis - 1.0)
                c.tone[g & (np.abs(r - y.sg * .52) < y.sg * .24)] = .12
                c.tone[g & (np.abs(r - y.sg * .84) < y.sg * .09)] = .74
            c.tone[(np.abs(v - y.sg * bw + .02) < .075) & ~tip] = .80
            # 焼き刃: 刃先は白く濁り、境は沸の光る線
            hw = y.hamon(s) * np.where(tip, .85, 1.0)
            ha = e < hw
            c.fill((0x8C98AC, 0xDDE4EC, 0xFFFFFF), ha, .78 + .18 * np.clip(1 - e / np.maximum(hw, .02), 0, 1) + hada * .10)
            c.tone[np.abs(e - hw) * bw < .08] = .98
            yk = np.abs(s - (y.L - y.kis)) < .10
            c.tone[yk & (r > y.sg * .5)] = .90
            c.tone[tip & ~ha] += .10
            c.tone[e < .05] = 1.0
            c.tone[s < .25] -= .16
            c.edge, c.ao, c.key = 0, .35, .55
        return f()

    def add(self, b, n=18, **k):
        ss = np.unique(np.concatenate([np.linspace(0, self.L - self.kis, n), self.L - self.kis + self.kis * np.array([.2, .42, .62, .78, .9, .97, 1.0])]))
        for sd in (1, -1):
            g = []
            for s in ss:
                w, m = float(self.width(s)), float(self.mune(s))
                bw = float(self.body(s))
                t = self.th / 2 * min(1.0, .18 + 1.05 * (w / bw)) * (1 - .16 * s / self.L)
                y1 = min(self.sg * bw, w * .92)
                g.append([(0, m + .07, self.z0 - s), (sd * t * .78, m, self.z0 - s), (sd * t, m - y1, self.z0 - s), (0, m - w, self.z0 - s)])
            G = np.array(g, float)
            if np.cross(G[1, 1] - G[0, 1], G[0, 2] - G[0, 1])[0] * sd < 0:
                G = G[:, ::-1]
            b.surface(G, self.mat, two_sided=False, smooth=False, density=k.get('density', 8), name='yaiba')
        return self

    def at(self, s, f=0.0):
        """刀身の上の点。f=0 棟、1 刃"""
        return V(0, float(self.mune(s) - self.width(s) * f), self.z0 - s)


# ---------------------------------------------------------------- 柄まわり
def outward(G):
    """閉じた形の表を外へ向ける（囲む体積の符号で決める）"""
    c = G.reshape(-1, 3).mean(0)
    n = np.cross(G[1:, :-1] - G[:-1, :-1], G[:-1, 1:] - G[:-1, :-1]) + np.cross(G[1:, 1:] - G[:-1, 1:], G[1:, 1:] - G[1:, :-1])
    m = (G[1:, :-1] + G[:-1, 1:] + G[1:, 1:] + G[:-1, :-1]) / 4 - c
    return G if (n * m).sum() > 0 else G[:, ::-1]


def oval(b, prof, mat, segs=14, yo=0.0, caps=(False, False), smooth=True, **k):
    """断面が楕円の筒。prof=[(半幅X, 半幅Y, z[, 中心Y])…] 先(-Z)から尻(+Z)へ"""
    g = []
    for q in prof:
        x, y, z = q[:3]
        o = q[3] if len(q) > 3 else yo
        g.append([(x * _C(a), y * _S(a) + o, z) for a in np.linspace(0, 2 * math.pi, segs + 1)])
    G = outward(np.array(g, float))
    k.setdefault('density', 6)
    return b.surface(G, mat, smooth=smooth, two_sided=False, **k)


@layer
def samegawa(c, tone=.60):
    """鮫皮。白く細かい粒"""
    c.base(SAME, tone)
    c.tone += (c.n3(5.5, 3) - .5) * .55
    c.edge = 0


@layer
def ito_mat(c, r=(0x0E0C14, 0x2A2632, 0x6A6478), tone=.50, seed=0):
    """柄糸。絹の細い畝が長さの向きに走る"""
    c.base(r, tone)
    u = np.abs(c.U * 2 - 1)
    c.tone += .13 * _C(c.U * 2 * math.pi * 3) - .22 * (u > .82) + (c.n3(3.5, seed) - .5) * .16
    c.edge, c.ao = 0, .8


def tsuka(b, z0, z1, rx, ry, ito, yo=0.0, turns=5.5, wid=.62, core=None, waist=.07, hsegs=9):
    """柄: 鮫皮の上へ二本の柄糸を菱に巻く。交わりは一つおきに上下を替える"""
    f = lambda z: 1 - waist * math.sin(math.pi * (z - z0) / (z1 - z0))
    zs = np.linspace(z0, z1, 7)
    oval(b, [(rx * f(z), ry * f(z), z, yo) for z in zs], core or samegawa(), segs=12, name='same')
    p = (z1 - z0) / turns
    n = int(turns * hsegs)
    for h in (1, -1):
        rows = []
        for i in range(n + 1):
            q = i / n * turns                              # 何巻き目か
            a = h * q * 2 * math.pi + (0 if h > 0 else 0)
            z = z0 + q * p
            over = .045 * h * _C(q * 2 * math.pi * 1.0)    # 表で上、裏で下
            k = f(z)
            o = V(_C(a) * rx * k, _S(a) * ry * k + yo, z)
            nr = norm(V(_C(a) / rx, _S(a) / ry, 0))
            tg = norm(V(-_S(a) * rx * h, _C(a) * ry * h, p / (2 * math.pi)))
            sd = np.cross(nr, tg) * wid / 2
            lift = nr * (.07 + over)
            rows.append([o - sd + nr * .02, o + lift + nr * .05, o + sd + nr * .02])
        G = np.array(rows)
        if np.cross(G[1, 1] - G[0, 1], G[0, 2] - G[0, 1]) @ (V(1, 0, 0)) < 0:
            G = G[:, ::-1]
        b.surface(G, ito, smooth=True, two_sided=True, density=6, name='ito')
    return f


def fuchi(b, z, rx, ry, l, mat, yo=0.0, line=None):
    """縁金物。前後の角を落とした帯"""
    oval(b, [(rx * .80, ry * .80, z), (rx, ry, z + .06), (rx * 1.03, ry * 1.03, z + l * .5), (rx, ry, z + l - .06), (rx * .84, ry * .84, z + l)], mat, yo=yo, name='fuchi')
    if line:
        oval(b, [(rx * 1.02, ry * 1.02, z + l * .36), (rx * 1.09, ry * 1.09, z + l * .5), (rx * 1.02, ry * 1.02, z + l * .64)], line, yo=yo, name='kin')


def kashira(b, z, rx, ry, l, mat, yo=0.0, line=None):
    oval(b, [(rx * .9, ry * .9, z - .05), (rx * 1.05, ry * 1.05, z + .1), (rx * 1.04, ry * 1.04, z + l * .5), (rx * .80, ry * .84, z + l * .86), (rx * .30, ry * .4, z + l), (.01, .01, z + l + .02)], mat, yo=yo, name='kashira')
    if line:
        oval(b, [(rx * 1.02, ry * 1.02, z + .16), (rx * 1.11, ry * 1.11, z + .28), (rx * 1.02, ry * 1.02, z + .40)], line, yo=yo, name='kin')


@layer
def tsuba_iron(c, holes, r=KUROGANE, tone=.50, gold_=(), seed=0):
    """鉄鍔の面。holes(x, y)=透かし（true で抜く）。gold_=[(x,y)->mask] 金の象嵌"""
    x, y = c.P[..., 0], c.P[..., 1]
    c.base(r, tone)
    c.tone += (c.n3(1.6, seed, 2) - .5) * .30 + (y * .05 - x * .03)
    for g in gold_:
        c.fill('kin', g(x, y), .62 + (c.n3(2, 5) - .5) * .2)
    h = holes(x, y)
    if h is not None:
        c.a[h] = 0
        near = np.zeros_like(h)
        near[1:] |= h[:-1]
        near[:, 1:] |= h[:, :-1]
        c.tone[near & ~h] += .22
    c.edge = 0


def tsuba(b, z, R, th, holes, gold_=(), rim=None, mat=None, yo=0.0, segs=32, density=8, inner=None, **k):
    """鍔。R(角度)=半径。表裏の面は透かし彫り、縁は丸く厚い"""
    ang = np.linspace(0, 2 * math.pi, segs + 1)
    rr = [R(a) for a in ang]
    m = mat or tsuba_iron(holes, gold_=gold_, **k)
    y1 = max(r * _S(a) for r, a in zip(rr, ang))
    for s in (1, -1):                                     # 面は格子の板。輪郭は抜きで作る
        xs, ys = np.array([-1.04, 1.04]) * max(rr), np.array([-1.04, 1.04]) * max(rr)
        zz = z - s * th / 2
        g = [[(xs[0], ys[1] + yo, zz), (xs[1], ys[1] + yo, zz)], [(xs[0], ys[0] + yo, zz), (xs[1], ys[0] + yo, zz)]]
        G = np.array(g, float)
        if np.cross(G[1, 0] - G[0, 0], G[0, 1] - G[0, 0])[2] * -s < 0:
            G = G[:, ::-1]

        @layer
        def cutout(c):
            x, y = c.P[..., 0], c.P[..., 1] - yo
            a = np.arctan2(y, x)
            c.a[np.hypot(x, y) > np.vectorize(R)(a) * .97] = 0
        b.surface(G, m + cutout(), two_sided=False, smooth=False, density=density, name='tsuba')
    pts = [(_C(a) * r, _S(a) * r + yo) for r, a in zip(rr, ang)]
    g = []
    for q, h in ((.90, -.5), (1.0, -.42), (1.045, 0), (1.0, .42), (.90, .5)):
        g.append([(x * q, (y - yo) * q + yo, z + th * h * 1.12) for x, y in pts])
    G = outward(np.array(g, float))
    b.surface(G, rim or steel(KUROGANE, tone=.52), smooth=True, two_sided=True, density=6, name='mimi')
    if inner:
        for s in (1, -1):
            oval(b, [(inner[0] * .9, inner[1] * .9, z + s * (th / 2 + .02) - .05), (inner[0], inner[1], z + s * (th / 2 + .10)), (inner[0] * .7, inner[1] * .7, z + s * (th / 2 + .17))][::1 if s > 0 else -1], gold(tone=.52), yo=yo, name='seppa')


def habaki(b, y, z, l, mat=None):
    """はばき。刀身の根元を締める金の金具"""
    w = y.w0
    t0, t1 = y.th / 2 + .13, y.th / 2 + .20
    g = []
    for q, t in ((0, t1), (.12, t1 + .02), (.9, t0), (1, t0 - .06)):
        zz = z - l * q
        a, c = y.y0 + .12, y.y0 - w - .12
        g.append([(0, a + .03, zz), (t, a - .10, zz), (t * .96, c + .5, zz), (0, c, zz), (-t * .96, c + .5, zz), (-t, a - .10, zz), (0, a + .03, zz)])
    G = outward(np.array(g, float))
    b.surface(G, mat or gold(tone=.54), smooth=False, two_sided=False, density=8, name='habaki')


def menuki(b, z, side, mat, kind='ha', yo=0.0, rx=.6):
    """目貫。柄糸の菱の下にのぞく金の飾り"""
    x = side * (rx + .02)
    if kind == 'tama':
        for i in (-1, 0, 1):
            b.lathe([(.01, .16), (.17, .08), (.19, 0)], mat, center=(x, yo + .05 * abs(i), z + i * .36), axis='x' if side < 0 else 'x', segs=7, density=8, name='menuki', two_sided=True, rot=(0, 0, 0 if side > 0 else 180), pivot=(x, yo, z))
        return
    for d, l in ((-1, .85), (1, .85)):
        b.petal(V(x, yo, z), V(x + side * .10, yo + .16 * d, z + l * d), .46, mat, normal=(side, 0, 0), curl=.05, cup=.25, n=3, density=8, name='menuki')


# ---------------------------------------------------------------- 鞘
def saya(b, y, mat, z0=-.9, pad=(.34, .30), extra=.9, kojiri=None, koi=None, segs=14, n=11):
    """鞘。刀身の反りに沿う。z0=鯉口の位置"""
    L = y.L + extra
    out = []
    for i in range(n + 1):
        s = L * i / n
        q = min(s, y.L)
        m, w = float(y.mune(q)), float(y.body(q))
        k = 1.0 if i < n else .92
        out.append(((y.th / 2 + pad[0]) * k, (w / 2 + pad[1]) * k, z0 - .3 - s, m - w / 2))
    oval(b, out[::-1], mat, segs=segs, name='saya', density=5)
    for (s0, s1, up, f) in ((-.02, .75, .10, koi), (L - 1.1, L + .02, .10, kojiri)):
        if f is None:
            continue
        ps = []
        for s, g in ((s0, .0), (s0 + .06, up), (s1 - .06, up), (s1, .0 if s0 < 1 else -.2)):
            q = min(max(s, 0), y.L)
            m, w = float(y.mune(q)), float(y.body(q))
            ps.append((y.th / 2 + pad[0] + g, w / 2 + pad[1] + g, z0 - .3 - s, m - w / 2))
        if s0 > 1:
            ps.append((.02, .02, z0 - .3 - s1 - .06, ps[-1][3]))
        oval(b, ps[::-1], f, segs=segs, name='kanagu')
    return lambda s: V(0, float(y.mune(min(max(s, 0), y.L)) - y.body(min(max(s, 0), y.L)) / 2), z0 - .3 - s)


def sageo(m, b, bone, at, y, pad, col, s0, side=1, wraps=3, tail=3, seg=1.9, gravity=(0, -1, 0)):
    """下緒: 栗形に通して鞘へ巻き、端を垂らす。垂れは揺れ骨"""
    mat = rope(col, pitch=.55, tone=.52)
    p0 = at(s0)
    rx, ry = y.th / 2 + pad[0] + .10, y.w0 / 2 + pad[1] + .10
    b.tube([p0 + V(side * (rx - .1), .15, .45), p0 + V(side * (rx + .34), .15, .1), p0 + V(side * (rx + .34), .15, -.4), p0 + V(side * (rx - .1), .15, -.75)], [.20, .24, .24, .20], lacquer(KURO_U, tone=.5), segs=5, n=6, density=6, name='kurigata')
    for i in range(wraps):
        q = p0 + V(0, 0, -.55 - i * .36)
        a = [q + V(rx * _C(t), ry * _S(t), .06 * _S(t * 2)) for t in np.linspace(0, 2 * math.pi, 15)]
        b.tube(a, [.17, .17], mat, segs=4, n=18, density=5, cap=False, name='sageo')
    g = norm(V(gravity))
    p = p0 + V(side * (rx + .30), 0, -.30)
    prev = bone
    for t in range(2):
        q0 = p + V(0, 0, -.35 * t)
        pr = prev
        for i in range(tail - t):
            q1 = q0 + g * seg + V(side * .12, 0, .10 * (1 if t else -1))
            h = m.bone(f'{bone}_sg{t}{i}', pr, q0, dyn=dict(stiff=.10, damp=.86, grav=.7, drag=.7, limit=[80, 40, 80]))
            h.tube([q0, q1], [.17, .17], mat, segs=4, n=2, density=5, name='sageo')
            if i == tail - t - 1:
                h.tube([q1, q1 + g * .35, q1 + g * .9], [.20, .27, .22], hair(col, tone=.52), segs=5, n=2, density=6, name='fusa')
            pr, q0 = h.name, q1


def shift(m, skip, g):
    """skip 以外の骨の中身を g だけずらす（握りを体の場所へ）"""
    g = V(g)
    for n in m.order:
        if n in skip:
            continue
        b = m.bones[n]
        b.pivot = b.pivot + g
        for e in b.elems:
            e.pivot = e.pivot + g
            if e.frm is not None:
                e.frm, e.to = V(e.frm) + g, V(e.to) + g
            for q in e.patches:
                q.grid = q.grid + g
                if q.box is not None:
                    q.box = (V(q.box[0]) + g, V(q.box[1]) + g)
    for k in m.locators.values():
        k['pos'] = [a + b for a, b in zip(k['pos'], g)]


def aim(d, up):
    """得物の -Z を d へ、+Y（棟の側）を up へ向ける角度"""
    z = -norm(V(d))
    y = V(up) - z * (V(up) @ z)
    y = norm(y)
    return V(to_euler(np.stack([norm(np.cross(y, z)), y, z], 1), V(0, 0, 0)))


def worn(name, bone, pivot, grip, d, up, build, seed, size=512, left=False):
    """体に帯びた姿。build(m, b, parent) が、握り=原点のまま描く"""
    m = Model('wear/' + name + ('_l' if left else ''), 4, seed=seed, max_size=size)
    m.bone(bone, None, pivot)
    e = m.bone('e', bone, (0, 0, 0))
    s = V(-1, 1, 1) if left else V(1, 1, 1)
    build(m, e)
    shift(m, (bone,), V(grip) * s)
    e.rot = aim(V(d) * s, V(up) * s)
    return m


ITEMS, WEAR, SHOW = {}, {}, {}
CLOSE = dict(rokushaku=(0, 0, -14), kanasaibou=(0, 0, -19), naginata=(0, 0, -21))


def item(gui='flat', fp=None, ground=None, fixed=None, **k):
    def f(fn):
        n = fn.__name__
        ITEMS[n] = fn
        SHOW[n] = {'gui': gui, 'firstperson_righthand': fp or P_(-1.6, 1.5, 0, 30, 24, 0, .85), 'ground': ground or P_(0, 2, 0, 8, 0, 90, .8, True), 'fixed': fixed or P_(0, 0, 0, 0, 90, 45, 1.15, True), **k}
        return fn
    return f


def wear(name, *a, **k):
    def f(fn):
        WEAR[name] = lambda: worn(name.removesuffix('_l') if k.get('left') else name, *a[:-1], fn, a[-1], **k)
        return fn
    return f


HIPS, CHEST = ('hips', (0, 12, 0)), ('chest', (0, 18, 0))


# ================================================================ 忍刀
def sq(n, rx, ry=None):
    """角の丸い四角(n が大きいほど角張る)の半径"""
    ry = ry or rx
    return lambda a: (abs(_C(a) / rx) ** n + abs(_S(a) / ry) ** n) ** (-1 / n)


NIN = Yaiba(13.0, 1.42, 1.18, .46, .18, z0=-1.45, kis=1.9, wave='suguha', seed=2, hi=False)
KURO_ITO = ito_mat((0x0B0A10, 0x25222C, 0x645E72), .50)


def nin_tsuka(m, b):
    """忍刀の拵え: 大きな角鍔、黒一色の柄、角の鉄金具"""
    tsuka(b, -.55, 6.3, .58, .78, KURO_ITO, turns=4, wid=.86, core=samegawa(.38))
    fuchi(b, -1.0, .72, .98, .55, steel(KUROGANE, tone=.48))
    kashira(b, 6.3, .70, .96, .62, steel(KUROGANE, tone=.48))
    b.torus((0, 0, 7.05), .30, .10, steel(KUROGANE, tone=.6), axis='x', segs=8, ring=4, density=6)

    def ana(x, y):                                       # 四隅の小孔: 下緒を通して足場にする
        return np.hypot(np.abs(x) - 1.32, np.abs(y) - 1.32) < .30
    tsuba(b, -1.2, sq(7, 2.05), .34, ana, rim=steel(KUROGANE, tone=.58), inner=(.74, 1.02))
    for s in (1, -1):
        menuki(b, 2.4 if s > 0 else 3.6, s, steel(KUROGANE, tone=.75), rx=.56)


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .9))
def ninjatou():
    m = Model('item/ninjatou', 6, seed=31, max_size=1024)
    b = m.bone('root')
    nin_tsuka(m, b)
    habaki(b, NIN, -1.4, 1.0, steel((0x2C2A30, 0x6E6A70, 0xD8D4D0), tone=.55))
    NIN.add(b)
    m.locator('tip', 'root', NIN.at(NIN.L - .1, .3))
    return m


@layer
def ishime(c, r=KURO_U, tone=.44):
    """石目塗り: 艶を消した細かな粒の漆"""
    c.base(r, tone)
    c.tone += (c.n3(3.4, 7) - .5) * .42 + .10 * (1 - np.abs(c.U * 2 - 1))
    c.edge = .8


def nin_saya(m, b):
    pad = (.42, .36)
    at = saya(b, NIN, ishime(), pad=pad, koi=steel(KUROGANE, tone=.5), kojiri=steel(KUROGANE, tone=.5), extra=1.6)
    sageo(m, b, 'e', at, NIN, pad, 'enji', 2.0, side=1, wraps=4, tail=3)


NIN_BACK = (*CHEST, (6.4, 25.0, 3.95), (-.62, -.78, .02), (-.78, .62, 0))
wear('ninjatou_saya', *NIN_BACK, 31)(nin_saya)


@wear('ninjatou_osame', *NIN_BACK, 31)
def _nin(m, b):
    nin_saya(m, b)
    nin_tsuka(m, b)


# ================================================================ 小太刀
KODA = Yaiba(10.4, 1.36, .98, .42, .62, z0=-1.3, kis=1.8, wave='gunome', seed=1)
SHU_ITO = ito_mat((0x4A0E10, 0x9C2A22, 0xE88060), .50)


def koda_tsuka(m, b):
    tsuka(b, -.5, 5.0, .55, .72, SHU_ITO, turns=3, wid=.86)
    fuchi(b, -.95, .67, .88, .5, steel(KUROGANE, tone=.5), line=gold(tone=.55))
    kashira(b, 5.0, .65, .86, .55, steel(KUROGANE, tone=.5), line=gold(tone=.55))
    # 木瓜形。片側に三日月、片側に千鳥の透かし
    moka = lambda a: 1.74 * (1 + .10 * abs(math.cos(2 * a)) ** .6 - .06)

    def ana(x, y):
        moon = (np.hypot(x - .98, y) < .50) & (np.hypot(x - .72, y) > .46)
        wave = (np.hypot(x + 1.02, y - .24) < .24) | (np.hypot(x + 1.02, y + .24) < .24)
        return moon | wave
    kin = [lambda x, y: np.abs(np.hypot(x, y) - 1.50) < .05]
    tsuba(b, -1.1, moka, .28, ana, gold_=kin, rim=steel(KUROGANE, tone=.6), inner=(.68, .90))
    for s in (1, -1):
        menuki(b, 1.7 if s > 0 else 2.9, s, gold(tone=.62), rx=.52)


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .95))
def kodachi():
    m = Model('item/kodachi', 6, seed=33, max_size=1024)
    b = m.bone('root')
    koda_tsuka(m, b)
    habaki(b, KODA, -1.3, .9)
    KODA.add(b)
    m.locator('tip', 'root', KODA.at(KODA.L - .1, .3))
    return m


@layer
def tame(c, r=TAN_U, tone=.50, bands=()):
    """溜塗り: 底に朱の透ける艶やかな漆。刻みの帯"""
    lacquer(r, tone=tone, at=.30)(c)
    z = -c.P[..., 2]
    c.tone += (c.n3(1.1, 4) - .5) * .12
    for a, b, d in bands:
        k = (z > a) & (z < b)
        c.tone[k] = np.where(((z[k] - a) / d) % 1 < .5, .24, .62)


def koda_saya(m, b):
    pad = (.34, .30)
    at = saya(b, KODA, tame(bands=((2.0, 5.6, .52),)), pad=pad, koi=lacquer(KURO_U, tone=.5), kojiri=gold(tone=.5), extra=.8)
    sageo(m, b, 'e', at, KODA, pad, 'kin', 1.2, side=1, wraps=2, tail=3)


KODA_WAIST = (*HIPS, (5.4, 13.9, 3.6), (-.96, -.20, .06), (.16, -.98, .1))
wear('kodachi_saya', *KODA_WAIST, 33)(koda_saya)


@wear('kodachi_osame', *KODA_WAIST, 33)
def _koda(m, b):
    koda_saya(m, b)
    koda_tsuka(m, b)


# ================================================================ 打刀
KATANA = Yaiba(17.0, 1.50, 1.04, .46, 1.5, z0=-1.45, kis=2.4, wave='notare', seed=5, hi=True)
AI_ITO = ito_mat((0x0C1226, 0x223464, 0x6E8EC8), .50)


def katana_tsuka(m, b):
    tsuka(b, -.55, 6.7, .58, .76, AI_ITO, turns=4, wid=.88)
    fuchi(b, -1.0, .72, .96, .55, steel(KUROGANE, tone=.46), line=gold(tone=.58))
    kashira(b, 6.7, .70, .94, .62, steel(KUROGANE, tone=.46), line=gold(tone=.58))

    def kiku(x, y):                                      # 菊透かし: 細い花弁の間を抜く
        r, a = np.hypot(x, y), np.arctan2(y, x)
        q = np.abs(((a / (2 * math.pi) * 14) % 1) - .5)
        return (r > 1.10) & (r < 1.72 - .55 * (q - .0) ** 2 * 4) & (q < .30 - .02 / np.maximum(r - .9, .1))
    kin = [lambda x, y: np.abs(np.hypot(x, y) - 1.02) < .06]
    tsuba(b, -1.2, lambda a: 2.02, .30, kiku, gold_=kin, rim=gold(tone=.46), inner=(.72, .98))
    for s in (1, -1):
        menuki(b, 2.3 if s > 0 else 3.6, s, gold(tone=.64), rx=.56)


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .9))
def katana():
    m = Model('item/katana', 6, seed=35, max_size=1024)
    b = m.bone('root')
    katana_tsuka(m, b)
    habaki(b, KATANA, -1.4, 1.05)
    KATANA.add(b)
    m.locator('tip', 'root', KATANA.at(KATANA.L - .1, .3))
    return m


@layer
def roiro(c, seigaiha=(2.6, 6.2)):
    """呂色塗り。栗形の先に金の青海波を薄く蒔く"""
    lacquer(KURO_U, tone=.40, at=.30)(c)
    z = -c.P[..., 2]
    x = np.where(np.abs(c.P[..., 0]) > .2, c.P[..., 1], c.P[..., 0])
    a, b = seigaiha
    m = (z > a) & (z < b)
    q, row = z / .74, np.floor(z / .74)
    u = (x / 1.05 + .5 * (row % 2)) % 1 - .5
    rr = np.hypot(u * 1.05, (q - row) * .74)
    line_ = np.minimum(np.abs(rr - .50), np.abs(rr - .28)) < .085
    fade = np.clip((b - z) / 1.6, 0, 1) > c.n3(2.6, 9)
    c.fill('kin', m & line_ & fade, .62)
    for e in (a - .1,):
        c.fill('kin', np.abs(z - e) < .10, .62)


def katana_saya(m, b):
    pad = (.36, .30)
    at = saya(b, KATANA, roiro(), pad=pad, koi=lacquer(KURO_U, tone=.52), kojiri=gold(tone=.5), extra=.9)
    sageo(m, b, 'e', at, KATANA, pad, 'ai', 1.5, side=1, wraps=3, tail=3)


HIP_L = (*HIPS, (-5.0, 13.6, -5.2), (-.10, -.36, .93), (-.30, .86, .30))
# 忍モードで手にした時の鞘: 居合腰(sword_osame)の手の刀がそのまま収まる（saya_models.HOLD と同じ測り）
HIP_IAI = (*HIPS, (-2.95, 19.70, -6.94), (-.292, -.291, .911), (.900, -.395, .161))
wear('katana_saya', *HIP_L, 35)(katana_saya)
wear('katana_iai', *HIP_IAI, 35)(katana_saya)
wear('katana_iai_l', *HIP_IAI, 35, left=True)(katana_saya)


@wear('katana_osame', *HIP_L, 35)
def _kat(m, b):
    katana_saya(m, b)
    katana_tsuka(m, b)


# ================================================================ 大太刀
OODA = Yaiba(26.0, 1.95, 1.36, .62, 3.1, z0=-1.9, kis=3.0, wave='choji', seed=3, hi=True)
KON_ITO = ito_mat((0x2A0C10, 0x6E1A1C, 0xC8584A), .46)


def ooda_tsuka(m, b):
    """長い柄。太刀拵え: 葵鍔、鬼の目貫、柄の下半分に金の蛭巻き"""
    tsuka(b, -.6, 7.6, .70, .92, KON_ITO, turns=4, wid=1.0)
    tsuka(b, 7.9, 11.6, .68, .90, KURO_ITO, turns=2, wid=1.0, waist=.0)
    fuchi(b, 7.4, .76, 1.02, .62, gold(tone=.52))
    fuchi(b, -1.15, .84, 1.12, .66, gold(tone=.50), line=steel(KUROGANE, tone=.5))
    kashira(b, 11.6, .84, 1.10, 1.0, gold(tone=.50), line=steel(KUROGANE, tone=.5))
    aoi = lambda a: 2.72 * (1 + .13 * abs(math.cos(2 * a)) ** .55 - .10 + .05 * (abs(math.cos(2 * a)) > .985))

    def inome(x, y):                                     # 四方の猪目（心の臓の形）
        o = np.zeros_like(x, bool)
        for i in range(4):
            a = i * math.pi / 2 + math.pi / 4
            u, v = x * math.cos(a) + y * math.sin(a), -x * math.sin(a) + y * math.cos(a)
            o |= (np.hypot(u - 1.76, np.abs(v) - .17) < .24) | ((u > 1.36) & (u < 1.80) & (np.abs(v) < (u - 1.36) * .9) & (np.abs(v) < .38))
        return o
    kin = [lambda x, y: np.abs(np.hypot(x, y) - 1.28) < .07, lambda x, y: (np.hypot(x, y) > 2.12) & (np.abs(np.sin(np.arctan2(y, x) * 12)) < .35)]
    tsuba(b, -1.45, aoi, .42, inome, gold_=kin, rim=gold(tone=.50), inner=(.92, 1.20), tone=.42)
    for s in (1, -1):
        menuki(b, 2.6 if s > 0 else 4.2, s, gold(tone=.64), rx=.68)
    # 柄尻の朱の房
    p = V(0, -.5, 12.3)
    dy = dict(stiff=.08, damp=.88, grav=.75, drag=.7, limit=[85, 40, 85])
    prev = b.name
    for i in range(3):
        q = p + V(0, -1.9, .15)
        h = m.bone(f'{b.name}_fusa{i}', prev, p, dyn=dict(dy))
        h.tube([p, q], [.22, .22], rope('shu', .5, .5), segs=5, n=2, density=6, name='himo')
        if i == 2:
            h.lathe([(.30, .3), (.46, 0), (.36, -.3)], gold(tone=.55), center=q, segs=8, density=6)
            h.lathe([(.36, -.2), (.60, -.9), (.76, -3.2), (.5, -3.5)], hair('shu', tone=.52), center=q, segs=8, density=5)
        prev, p = h.name, q


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .85), fixed=P_(0, 0, 0, 0, 90, 45, 1.3, True))
def oodachi():
    m = Model('item/oodachi', 6, seed=37, max_size=1024)
    b = m.bone('root')
    ooda_tsuka(m, b)
    habaki(b, OODA, -1.8, 1.5)
    OODA.add(b, 24, density=7)
    m.locator('tip', 'root', OODA.at(OODA.L - .1, .3))
    return m


@layer
def ooda_nuri(c):
    """朱漆の太刀鞘。鯉口から先は革を渡して巻き、金の帯が締める"""
    lacquer(SHU_U, tone=.44, at=.30)(c)
    z = -c.P[..., 2]
    c.tone += (c.n3(.9, 4) - .5) * .12
    m = (z > 3.2) & (z < 11.0)
    k = ((z + c.P[..., 1] * .5) / .62) % 1
    c.fill((0x14121A, 0x2E2A34, 0x6E6878), m, None)
    c.tone[m] = (.28 + .38 * np.sin(k * math.pi))[m]


def ooda_saya(m, b):
    pad = (.44, .36)
    at = saya(b, OODA, ooda_nuri(), pad=pad, koi=gold(tone=.5), kojiri=gold(tone=.5), extra=1.0, n=16)
    for s in (3.0, 11.0, 17.6):
        q0, q1 = at(s), at(s + .7)
        w = float(OODA.body(s)) / 2 + pad[1]
        t = OODA.th / 2 + pad[0]
        oval(b, [(t * k, w * k, z, q0[1]) for k, z in ((1.0, q1[2]), (1.14, q1[2] + .1), (1.14, q0[2] - .1), (1.0, q0[2]))], gold(tone=.5), name='obi')


OO_BACK = (*CHEST, (8.4, 27.6, 4.3), (-.60, -.80, .02), (-.80, .60, 0))
wear('oodachi_saya', *OO_BACK, 37, size=1024)(ooda_saya)


@wear('oodachi_osame', *OO_BACK, 37, size=1024)
def _oo(m, b):
    ooda_saya(m, b)
    ooda_tsuka(m, b)



# ================================================================ 六尺棒
TETSU = steel(KUROGANE, tone=.52)


@layer
def kashi(c, seed=0):
    """白樫の棒。長く通る木目に、使い込んだ手の艶"""
    z, a = c.P[..., 2], np.arctan2(c.P[..., 1], c.P[..., 0])
    q = np.stack([_C(a) * 1.6, _S(a) * 1.6, z * .10], -1)
    n, f = fbm(q, 1.1, 7 + seed, 2), noise(q * [3.2, 3.2, 1.6], 1, 13 + seed)
    c.base((0x4A2C16, 0x9A6A3C, 0xE8C084), .52)
    c.tone += (n - .5) * .55 + (f - .5) * .20
    ring = np.abs(((n * 7) % 1) - .5) < .10
    c.tone[ring] -= .16
    c.tone += .16 * np.clip(1 - np.abs(np.abs(z) - 6.5) / 5, 0, 1) * _C(a - 1.9)
    c.edge = 0


def rod(b, prof, mat, segs=12, **k):
    """丸い棒。prof=[(半径, z)…] 先から尻へ"""
    return oval(b, [(r, r, z) for r, z in prof], mat, segs=segs, **k)


def rokushaku_body(m, b, k=1.0):
    Z = 17.4
    rod(b, [(.60, -Z + 2.8), (.72, -Z + 6), (.80, -5), (.82, 0), (.80, 5), (.72, Z - 6), (.60, Z - 2.8)], kashi(), density=5, name='bou')
    # 握りの革巻き: 斜めに重なる帯と留めの紐
    rod(b, [(.84, -3.6), (.94, -3.4), (.94, 3.4), (.84, 3.6)], rope((0x20120C, 0x4E2E1C, 0x9A6A44), pitch=.95, tone=.46, along='y'), density=6, name='kawa')
    for s in (-1, 1):
        for d in (0, .34):
            b.torus((0, 0, s * (3.75 + d)), .84, .17, rope('shu', pitch=.5, tone=.5), segs=14, ring=5, density=6, name='himo')
        # 端の鉄金具: 筒、輪、鋲、六角の頭
        z = lambda q: s * (Z - q)
        seq = [(.66, z(3.4)), (.86, z(3.3)), (.86, z(3.0)), (.76, z(2.9)), (.78, z(1.0)), (.92, z(.9)), (.94, z(.45)), (.80, z(.05)), (.40, z(-.18)), (.01, z(-.2))]
        rod(b, seq if s < 0 else seq[::-1], TETSU, segs=12, density=6, name='kanagu')
        for i in range(6):
            a = i * math.pi / 3 + .3
            b.lathe([(.01, .13), (.11, .09), (.13, 0)], steel(KUROGANE, tone=.72), center=(0, .80, z(1.95)), axis='y', segs=6, density=8, rot=(0, 0, math.degrees(a)), pivot=(0, 0, 0), name='byou')
        b.torus((0, 0, z(2.55)), .80, .07, gold(tone=.55), segs=12, ring=4, density=6, name='kin')
        for q in (5.2, 5.7):
            b.torus((0, 0, z(q)), .70, .10, lacquer(SHU_U, tone=.5), segs=12, ring=4, density=6, name='shu')


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .8), fixed=P_(0, 0, 0, 0, 90, 45, 1.3, True))
def rokushaku():
    m = Model('item/rokushaku', 5, seed=41, max_size=1024)
    b = m.bone('root')
    rokushaku_body(m, b)
    m.locator('tip', 'root', (0, 0, -17.4))
    m.locator('ishi', 'root', (0, 0, 17.4))
    return m


@layer
def _none(c):
    c.a[:] = 0


def tasuki(m, col='enji'):
    """胸に斜めに渡した負い紐と、前の結び"""
    c = m.bones['chest']
    f = rope(col, pitch=.9, tone=.5)
    c.tube([(-4.35, 13.6, 2.0), (-4.7, 13.0, 0), (-3.6, 14.2, -2.5), (0, 17.9, -2.75), (3.2, 21.8, -2.6), (4.0, 24.2, -1.6), (3.8, 24.5, 1.6), (2.6, 23.4, 3.0)], [.36, .36], f, segs=5, n=20, density=4, name='himo')


BOU_BACK = (*CHEST, (-.2, 17.6, 3.6), (.50, .86, .02), (-.86, .50, 0))


@wear('rokushaku_osame', *BOU_BACK, 41)
def _bou(m, b):
    rokushaku_body(m, b)


# ================================================================ 金砕棒
@layer
def namako(c, seed=0):
    """鍛えた黒鉄の角棒。槌の跡と、縁の擦れた光"""
    c.base(KUROGANE, .46)
    n = fbm(c.P, .9, 17 + seed, 2)
    c.tone += (n - .5) * .55 + (c.n3(3.5, 5) - .5) * .14
    c.fill((0x3A1E12, 0x6E3E24, 0xA86C44), (c.n3(1.3, 31) > .70) & (n < .5), None)
    c.edge = 1.8


def kanasaibou_body(m, b, tassel=True):
    # 柄: 黒革を巻き、朱の紐で締める
    rod(b, [(.82, -2.0), (.92, -1.7), (.88, 3), (.92, 8.6), (.84, 8.9)], rope((0x140E0E, 0x33262A, 0x7A6468), pitch=1.0, tone=.44, along='y'), density=6, name='kawa')
    for z in (-1.5, 3.2, 8.3):
        for d in (-.18, .18):
            b.torus((0, 0, z + d), .92, .16, rope('shu', pitch=.5, tone=.5), segs=12, ring=5, density=6, name='himo')
    # 柄尻: 鉄の輪と環
    rod(b, [(.86, 8.8), (1.26, 9.0), (1.34, 9.5), (1.10, 10.1), (.5, 10.4), (.01, 10.45)], TETSU, density=6, name='kashira')
    b.torus((0, 0, 11.2), .85, .20, TETSU, axis='x', segs=12, ring=5, density=6, name='wa')
    # 首
    rod(b, [(1.0, -3.6), (1.62, -3.4), (1.62, -2.7), (1.16, -2.4), (.86, -1.9)], TETSU, density=6, name='kubi')
    b.torus((0, 0, -3.05), 1.60, .13, gold(tone=.55), segs=16, ring=4, density=6, name='kin')
    # 胴: 八角の鉄棒。先へ太る
    R = lambda z: float(np.interp(-z, (3.4, 8, 16, 22.6), (1.20, 1.52, 1.98, 2.16)))
    zs = (-23.4, -22.8, -21.4, -14.4, -7.4, -3.4)
    G = []
    for z in zs:
        r = R(z) * (.90 if z == zs[0] else 1)
        G.append([(r * _C(a), r * _S(a), z) for a in np.linspace(0, 2 * math.pi, 9) + math.pi / 8])
    b.surface(outward(np.array(G, float)), namako(), smooth=False, density=5, name='dou')
    G = [[(q * _C(a), q * _S(a), z) for a in np.linspace(0, 2 * math.pi, 9) + math.pi / 8] for q, z in ((.02, -23.75), (1.0, -23.72), (1.95, -23.4))]
    b.surface(outward(np.array(G, float)), namako(3), smooth=False, density=5, name='saki')
    # 帯金: 三本
    for z in (-7.6, -14.6, -21.6):
        G = []
        for q, d in ((1.0, .75), (1.08, .68), (1.08, -.68), (1.0, -.75)):
            r = R(z - d) * q + .02
            G.append([(r * _C(a), r * _S(a), z - d) for a in np.linspace(0, 2 * math.pi, 9) + math.pi / 8])
        b.surface(outward(np.array(G, float)), steel(KUROGANE, tone=.60), smooth=False, density=6, name='obi')
        for i in range(8):
            a = i * math.pi / 4
            b.lathe([(.01, .16), (.14, .10), (.17, 0)], gold(tone=.60), center=(0, R(z) * _C(math.pi / 8) * 1.09, z), axis='y', segs=6, density=8, rot=(0, 0, math.degrees(a)), pivot=(0, 0, 0), name='byou')
    # 鋲: 四角錐に鍛えた星。八面に互い違い
    for k, z in enumerate((-5.4, -9.4, -11.1, -12.8, -16.4, -18.1, -19.8)):
        for i in range(8):
            if (i + k) % 2:
                continue
            h = .62 + .10 * (-z - 5) / 15
            r = R(z) * _C(math.pi / 8)
            b.lathe([(.02, h + .42), (.20, h * .62), (.42, .06), (.46, -.05)], steel(KUROGANE, tone=.66), center=(0, r, z), axis='y', segs=4, smooth=False, density=6, rot=(0, 0, 45 * i), pivot=(0, 0, 0), name='hoshi')
    for i in range(8):
        b.lathe([(.02, .62), (.16, .36), (.34, .03), (.38, -.05)], steel(KUROGANE, tone=.62), center=(_C(i * math.pi / 4) * 1.2, _S(i * math.pi / 4) * 1.2, -23.62), axis='z', segs=4, smooth=False, density=6, name='hoshi')
    b.lathe([(.02, .95), (.24, .55), (.50, .04), (.56, -.05)], gold(tone=.55), center=(0, 0, -23.7), axis='z', segs=6, smooth=False, density=6, name='hoshi')
    if not tassel:
        return
    prev, p = b.name, V(0, -.85, 11.2)
    dy = dict(stiff=.08, damp=.88, grav=.8, drag=.7, limit=[85, 40, 85])
    for i in range(3):                                   # 環から下がる鎖
        q = p + V(0, -1.25, 0)
        h = m.bone(f'{b.name}_wa{i}', prev, p, dyn=dict(dy))
        h.torus((p + q) / 2, .46, .12, TETSU, axis='x' if i % 2 else 'z', segs=9, ring=4, density=6, name='kusari')
        prev, p = h.name, q


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .8), fixed=P_(0, 0, 0, 0, 90, 45, 1.25, True))
def kanasaibou():
    m = Model('item/kanasaibou', 5, seed=43, max_size=1024)
    b = m.bone('root')
    kanasaibou_body(m, b)
    m.locator('tip', 'root', (0, 0, -23.6))
    return m


KANA_BACK = (*CHEST, (-6.0, 8.2, 4.7), (.55, .83, .06), (-.83, .55, 0))


@wear('kanasaibou_osame', *KANA_BACK, 43)
def _kana(m, b):
    kanasaibou_body(m, b)


# ================================================================ 薙刀
NAGI = Yaiba(12.6, 1.62, 1.95, .52, 2.9, z0=-21.0, kis=3.4, wave='toran', seed=2, shinogi=.34, power=2.3, swell=.30, hi=True)


@layer
def aogai(c, seed=0):
    """柄の漆: 黒に青貝の微塵。千段巻きの籐"""
    lacquer(KURO_U, tone=.40, at=.30)(c)
    n = c.n3(5.2, 60 + seed)
    c.fill((0x1E3E48, 0x4E98A0, 0xD8FFF0), n > .80, .62)
    c.fill((0x5A3A60, 0xB07AA8, 0xFFE0F4), n > .87, .66)


def naginata_shaft(m, b):
    oval(b, [(.66, .80, -19.6), (.72, .88, -14), (.72, .90, -4), (.70, .88, 10), (.66, .80, 19.0)], aogai(), segs=12, density=5, name='tsuka')
    # 千段巻き: 籐を密に巻いた先と、朱の口金
    oval(b, [(.76, .92, -19.4), (.84, 1.00, -19.2), (.84, 1.00, -14.2), (.76, .92, -14.0)], rope((0x3A1410, 0x8E2A20, 0xE08058), pitch=.42, tone=.48, along='y'), segs=12, density=6, name='sendan')
    for z in (-19.5, -14.0, -9.6, 7.4, 13.6):
        oval(b, [(.72, .88, z - .35), (.92, 1.08, z - .22), (.95, 1.11, z), (.92, 1.08, z + .22), (.72, .88, z + .35)], gold(tone=.52), segs=12, name='kin')
    oval(b, [(.76, .93, -3.4), (.86, 1.02, -3.2), (.86, 1.02, 6.0), (.76, .93, 6.2)], ito_mat((0x0E0C14, 0x2C2834, 0x6E687C), .46) + rope((0x14121A, 0x302C38, 0x6A6478), pitch=.8, tone=.46, along='y'), segs=12, density=6, name='maki')
    # 石突
    oval(b, [(.70, .86, 18.4), (.92, 1.08, 18.6), (.90, 1.04, 19.4), (.72, .82, 20.6), (.40, .44, 21.6), (.01, .01, 22.0)], TETSU, segs=12, name='ishi')
    # 鍔と口金
    tsuba(b, -20.2, sq(3, 1.62, 1.9), .30, lambda x, y: (np.hypot(np.abs(x) - .98, np.abs(y) - 1.18) < .24), rim=gold(tone=.50), inner=(.82, 1.0), gold_=[lambda x, y: np.abs(np.hypot(x, y * .86) - 1.30) < .06], tone=.44)


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .8), fixed=P_(0, 0, 0, 0, 90, 45, 1.3, True))
def naginata():
    m = Model('item/naginata', 5, seed=45, max_size=1024)
    b = m.bone('root')
    naginata_shaft(m, b)
    habaki(b, NAGI, -20.4, 1.5)
    NAGI.add(b, 14)
    # 首の房: 白と朱の馬の毛
    for i in range(7):
        a = i * 2 * math.pi / 7
        d = V(_C(a), _S(a), 0)
        p = V(0, 0, -19.0) + d * .9
        h = m.bone(f'ke{i}', 'root', p, dyn=dict(stiff=.16, damp=.80, grav=.6, drag=.9, limit=[70, 70, 30]))
        h.tube([p, p + d * .55 + V(0, 0, 1.2), p + d * .50 + V(0, -.2, 3.0)], [.20, .36, .08], hair('shu' if i % 2 else (0x8E8676, 0xE8E0CC, 0xFFFFFF), tone=.54), segs=5, n=4, density=6, name='ke')
    m.locator('tip', 'root', NAGI.at(NAGI.L - .1, .3))
    m.locator('ishi', 'root', (0, 0, 21.8))
    return m


def nagi_saya(m, b):
    """刃にかぶせる黒漆の鞘"""
    saya(b, NAGI, roiro((22.8, 27.0)), z0=-20.9, pad=(.36, .30), koi=gold(tone=.5), kojiri=gold(tone=.5), extra=.7, n=9)


NAGI_BACK = (*CHEST, (1.6, 13.4, 3.8), (-.46, .88, .03), (.88, .46, 0))


@wear('naginata_osame', *NAGI_BACK, 45, size=1024)
def _nagi(m, b):
    naginata_shaft(m, b)
    nagi_saya(m, b)



# ================================================================ 鎖鎌
KAMA = Yaiba(8.6, 1.75, .95, .40, -2.3, z0=-.45, kis=2.6, wave='gunome', seed=4, shinogi=.46, power=1.9, y0=.9)


@layer
def kuroki(c):
    """拭き漆の黒い木柄"""
    z, a = c.P[..., 2], np.arctan2(c.P[..., 1], c.P[..., 0])
    n = fbm(np.stack([_C(a) * 1.4, _S(a) * 1.4, z * .13], -1), 1.4, 7, 2)
    c.base((0x180E0C, 0x40261C, 0x96654A), .50)
    c.tone += (n - .5) * .60 + .16 * (np.abs(((n * 6) % 1) - .5) < .10)
    c.edge = 0


def kama_body(m, b, pre=''):
    # 柄
    oval(b, [(.62, .78, -7.6), (.60, .76, -4), (.62, .80, 0), (.66, .86, 5.2)], kuroki(), segs=10, name='e')
    oval(b, [(.70, .88, -1.9), (.78, .96, -1.7), (.78, .98, 3.4), (.70, .90, 3.6)], rope((0x0E1428, 0x26386C, 0x7088C0), pitch=.7, tone=.48, along='y'), segs=10, name='maki')
    for z in (-2.2, 3.9):
        b.torus((0, 0, z), .86, .15, rope('shu', pitch=.5, tone=.5), segs=12, ring=5, density=6, name='himo')
    # 頭: 鉄の筒と鎬の立つ飾り、刃を留める目釘
    oval(b, [(.02, .02, -9.5), (.50, .60, -9.3), (.78, .96, -8.9), (.80, .98, -8.4), (.86, 1.06, -8.2), (.86, 1.06, -7.3), (.72, .90, -7.1)], TETSU, segs=10, name='kashira')
    oval(b, [(.80, .98, -7.0), (.92, 1.10, -6.85), (.92, 1.10, -6.55), (.80, .98, -6.4)], gold(tone=.54), segs=10, name='kin')
    for x in (-1, 1):
        b.lathe([(.01, .14), (.16, .10), (.20, 0)], gold(tone=.62), center=(x * .84, 0, -7.75), axis='x', segs=7, density=8, two_sided=True, name='mekugi')
    # 刃: 柄に直角。内側（手元の側）が刃
    h = m.bone(pre + 'kama', b.name, (0, -.7, -7.8), rot=(-90, 0, 0))
    g = V(0, -.7, -7.8)
    old = len(h.elems)
    k = KAMA
    k.add(h, 14)
    habaki(h, k, -.35, 1.2, steel((0x2C2A30, 0x6E6A70, 0xD8D4D0), tone=.55))
    for e in h.elems[old:]:
        e.pivot = e.pivot + g
        for q in e.patches:
            q.grid = q.grid + g
    # 尻: 鉄の輪
    oval(b, [(.66, .84, 5.0), (.86, 1.04, 5.2), (.86, 1.02, 6.0), (.5, .6, 6.4), (.01, .01, 6.5)], TETSU, segs=10, name='ishi')
    b.torus((0, 0, 7.0), .56, .15, TETSU, axis='x', segs=10, ring=4, density=6, name='wa')


def link(b, p, q, i, r=.36, w=.10, mat=None):
    """鎖の一つ。p→q に長い楕円の輪。隣とは直角に組む"""
    c, d = (p + q) / 2, norm(q - p)
    l = np.linalg.norm(q - p) / 2 + w
    s = norm(np.cross(d, V(0, 1, .13) if abs(d[1]) < .9 else V(1, 0, .13)))
    if i % 2:
        s = np.cross(d, s)
    n = np.cross(d, s)
    G = []
    for t in np.linspace(0, 2 * math.pi, 11):
        o = d * l * _C(t) + s * r * _S(t)
        u = norm(d * _C(t) / l + s * _S(t) / r)
        G.append([c + o + w * (u * _C(a) + n * _S(a)) for a in np.linspace(0, 2 * math.pi, 5)])
    b.surface(outward(np.array(G)), mat or steel(KUROGANE, tone=.60), smooth=True, density=5, name='kusari')


def fundou_body(b, c=(0, 0, 0)):
    """分銅。八角の鉄に鐶。先(-Z)が打つ側"""
    c = V(c)
    G = [[c + V(r * _C(a), r * _S(a), z) for a in np.linspace(0, 2 * math.pi, 9)] for r, z in ((.02, -1.75), (.62, -1.7), (1.02, -1.15), (1.05, -.5), (.72, .75), (.42, 1.15), (.02, 1.2))]
    b.surface(outward(np.array(G)), namako(5), smooth=False, density=6, name='omori')
    for z in (-.85, .35):
        r = 1.10 if z < 0 else .92
        G = [[c + V(q * _C(a), q * _S(a), z + d) for a in np.linspace(0, 2 * math.pi, 9)] for q, d in ((r - .1, -.16), (r, -.12), (r, .12), (r - .1, .16))]
        b.surface(outward(np.array(G)), gold(tone=.55) if z > 0 else steel(KUROGANE, tone=.7), smooth=False, density=6, name='obi')
    b.torus(c + V(0, 0, 1.45), .40, .12, TETSU, axis='x', segs=9, ring=4, density=6, name='wa')


def coil(b, c, R, n, up=(0, 0, 1), seed=1, drop=0.0):
    """束ねた鎖。輪を少しずつずらして重ねる"""
    c, z = V(c), norm(V(up))
    x = norm(np.cross(z, V(.2, 1, .1)))
    y = np.cross(z, x)
    rnd = np.random.RandomState(seed)
    for k in range(n):
        r, o = R * (1 + .10 * rnd.randn()), z * (.34 * (k - n / 2)) + (x * rnd.randn() + y * rnd.randn()) * .22
        N = int(2 * math.pi * r / .78)
        ph = rnd.rand() * 6
        P = [c + o + x * r * _C(t + ph) * .82 + y * r * _S(t + ph) * 1.12 for t in np.linspace(0, 2 * math.pi, N + 1)]
        for i in range(N):
            link(b, P[i], P[i + 1], i, r=.30, w=.10)


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .9), ground=P_(0, 2, 0, 0, 0, 90, .8, True))
def kusarigama():
    """手の中では鎖は別に描く（KusariFx）。置いた時・額の中では束ねて添える"""
    m = Model('item/kusarigama', 5, seed=47, max_size=1024)
    b = m.bone('root')
    kama_body(m, b)
    t = m.bone('taba', 'root', (0, 0, 7))
    coil(t, (0, -3.4, 6.2), 2.7, 3, (1, 0, 0))
    for i in range(3):
        link(t, V(0, -.2 - i * .1, 7.4) + V(0, -.5, -.1) * i, V(0, -.3 - i * .1, 7.4) + V(0, -.5, -.1) * (i + 1), i)
    fundou_body(m.bone('fundou', 'taba', (0, -6.4, 4.0)), (0, -6.6, 3.4))
    m.locator('kusari', 'root', (0, 0, 7.6))
    m.locator('tip', 'root', (0, -9.0, -5.6))
    return m


def kusari_wa():
    """鎖の輪一つ。長さ 1（-Z へ）で、描く側が節の長さに合わせて並べる"""
    m = Model('item/kusari_wa', 6, seed=47, max_size=256)
    link(m.bone('root'), V(0, 0, 0), V(0, 0, -1.0), 0, r=.40, w=.13)
    return m


def fundou():
    m = Model('item/fundou', 6, seed=47, max_size=256)
    fundou_body(m.bone('root'), (0, 0, -1.55))
    return m


PARTS = {'kusari_wa': kusari_wa, 'fundou': fundou}


@wear('kusarigama_osame', *HIPS, (6.0, 12.4, .6), (.10, .92, .38), (.10, .30, .95), 47)
def _kusa(m, b):
    kama_body(m, b, 'w_')
    p = V(.5, .2, 3.4)
    c = m.bone('w_taba', 'e', p, dyn=dict(stiff=.22, damp=.80, grav=.4, drag=.6, limit=[34, 20, 34]))
    coil(c, (.9, .0, 6.0), 2.4, 3, (1, .1, 0), 3)
    fundou_body(m.bone('w_fundou', 'w_taba', (1.0, 0, 8.2), dyn=dict(stiff=.12, damp=.84, grav=.8, drag=.8, limit=[60, 30, 60])), (1.0, -.2, 9.0))


# ================================================================ 手甲鉤
def kagi_arm(m, b, x, y0=12.0, s=1, w=2.0):
    """腕ひとつ分。甲（-Z の面）に四本の鉤。腕の先は y0、爪は下(-Y)へ伸びて掌の側へ曲がる"""
    kawa = leather((0x1A1016, 0x3C2832, 0x846878), tone=.48)
    # 革の当て布と、手首・甲を締める鉄の輪
    b.box((x - w - .16, y0 + .35, -2.16), (x + w + .16, y0 + 4.9, 2.16), kawa + stitch('kin', inset=.45), density=5, name='kawa')
    for y, h in ((y0 + .75, .95), (y0 + 3.7, .85)):
        b.box((x - w - .34, y, -2.34), (x + w + .34, y + h, 2.34), steel(KUROGANE, tone=.52), density=6, name='wa')
        for i in (-1, 0, 1):
            b.lathe([(.01, .14), (.14, .09), (.17, 0)], gold(tone=.62), center=(x + s * (w + .34), y + h / 2, i * 1.3), axis='x', segs=6, density=8, two_sided=True, name='byou')
    # 甲の板。中央が高い
    G = [[(x - w - .1, y, -2.36), (x - w * .5, y, -2.36 - k * .8), (x, y, -2.36 - k), (x + w * .5, y, -2.36 - k * .8), (x + w + .1, y, -2.36)] for y, k in ((y0 + 5.2, .16), (y0 + 4.2, .50), (y0 + 1.6, .62), (y0 + .1, .50))]
    b.surface(G, steel(KUROGANE, tone=.46) + hem('kin', .22, sides='tb', line=False), smooth=False, density=6, name='ita')
    b.lathe([(.02, .32), (.40, .22), (.55, 0)], lacquer(SHU_U, tone=.55, at=.3), center=(x, y0 + 2.9, -2.94), axis='z', segs=8, density=8, two_sided=True, name='tama')
    b.torus((x, y0 + 2.9, -2.96), .56, .10, gold(tone=.58), segs=12, ring=4, density=8, name='kin')
    # 鉤: 平たく鍛えた爪。根元は太く、中ほどで反り、先は細く曲がり込む
    for i in range(4):
        q = (i - 1.5) / 1.5
        cx = x + q * (w - .35)
        L = 7.4 - .55 * abs(q)
        pts = [V(cx, y0 + 1.5, -2.72), V(cx + q * .20, y0 - 1.6, -3.55), V(cx + q * .46, y0 - 4.6, -3.10), V(cx + q * .56, y0 - L, -1.15)]
        from nk.mathx import bezier
        Q = bezier(pts, 9)
        for sd in (1, -1):                               # 菱の断面。内側(+Z)が刃
            g = []
            for j, p in enumerate(Q):
                t = j / 9
                ax = norm(Q[min(j + 1, 9)] - Q[max(j - 1, 0)])
                out = norm(np.cross(ax, V(1, 0, 0)))
                if out[2] > 0:
                    out = -out
                ww, hh = .30 * float(np.interp(t, (0, .55, 1), (1, .82, .10))), .46 * float(np.interp(t, (0, .2, .7, 1), (.8, 1, .72, .08)))
                g.append([p + out * hh, p + V(sd * ww, 0, 0), p - out * hh])
            G = np.array(g)
            if np.cross(G[1, 1] - G[0, 1], G[0, 2] - G[0, 1])[0] * sd < 0:
                G = G[:, ::-1]
            b.surface(G, claw(), smooth=False, two_sided=False, density=7, name='tsume')
        b.box((cx - .38, y0 + .30, -3.22), (cx + .38, y0 + 1.05, -2.42), steel(KUROGANE, tone=.62), density=6, name='dome')


@layer
def claw(c):
    """爪: 根元は黒く、先へ向かって研ぎ出した白い光"""
    t = c.V
    c.base(HAGANE, .34)
    c.tone += .34 * t ** 1.3 + (c.n3(2.2, 4) - .5) * .18
    c.tone[(c.U > .44) & (c.U < .60)] += .22
    c.tone[c.U > .86] = .95
    c.edge, c.key = 0, .7


def tekko(left_only=False):
    m = Model('wear/tekkoukagi', 5, seed=49, max_size=1024)
    m.bone('forearm_r', None, (6, 18, 0))
    m.bone('forearm_l', None, (-6, 18, 0))
    for q, s in (('r', 1), ('l', -1)):
        kagi_arm(m, m.bone(f'kagi_{q}_wide', 'forearm_' + q, (6 * s, 15, 0)), 6 * s, s=s)
        kagi_arm(m, m.bone(f'kagi_{q}_slim', 'forearm_' + q, (5.5 * s, 15, 0)), 5.5 * s, s=s, w=1.5)
    return m


WEAR['tekkoukagi'] = tekko


@item(ground=P_(0, 2, 0, -90, 0, 0, .7, True), fixed=P_(0, 0, 0, 0, 180, 0, .95, True))
def tekkoukagi():
    """置いた姿: 一対を少しずらして並べる。腕に着けた姿は wear/tekkoukagi"""
    m = Model('item/tekkoukagi', 5, seed=49, max_size=1024)
    b = m.bone('root')
    kagi_arm(m, m.bone('a', 'root', (3.2, 0, 0), rot=(0, 0, -7)), 3.2, y0=1.0, s=1)
    kagi_arm(m, m.bone('b', 'root', (-3.2, 0, 0), rot=(0, 0, 7)), -3.2, y0=1.0, s=-1)
    return m


@wear('tekkoukagi_osame', *HIPS, (0, 10.6, 4.6), (0, .10, .995), (0, .995, -.10), 49)
def _tek(m, b):
    """腰の後ろに一対を吊る"""
    for i, x in enumerate((2.5, -2.5)):
        h = m.bone(f'k{i}', 'e', (x, 0, 0), rot=(0, 0, -6 if i else 6))
        kagi_arm(m, h, x, y0=-2.0, s=1 if i == 0 else -1, w=1.8)


# ================================================================ 鉄扇
HONE_N, HONE_STEP, KANAME = 11, 14.0, V(0, 0, 2.6)


def fan_art(i, side):
    """扇面。開いた時に一枚の絵になる（表: 金地に朱の日輪と雲 / 裏: 墨に銀の波）"""
    @layer
    def f(c):
        y, z = c.P[..., 1] - KANAME[1], KANAME[2] - c.P[..., 2]
        r, loc = np.hypot(y, z), np.arctan2(y, z)
        a = loc + math.radians((i - (HONE_N - 1) / 2) * HONE_STEP)
        X, Y = r * _S(a), r * _C(a)
        n = fbm(np.stack([X * .30, Y * .62, X * 0 + side], -1), 1, 12, 2)
        if side > 0:
            c.base('kin', .60)
            c.tone += (fbm(np.stack([X, Y, X * 0], -1), 1.2, 3, 2) - .5) * .30
            c.tone[((X / 1.7) % 1 < .07) | ((Y / 1.7) % 1 < .07)] -= .10        # 金箔の継ぎ目
            sun = np.hypot(X + 1.6, Y - 7.6) < 2.5
            c.fill(SHU_U, sun, .54 + (n - .5) * .3)
            kumo_ = (n > .56) & ~(sun & (Y > 7.4))
            c.fill((0x0E0C14, 0x26222E, 0x6A6478), kumo_, .46)
            c.tone[(np.abs(n - .56) < .018)] = .95
        else:
            c.base((0x0E0D16, 0x24212E, 0x5E586C), .48)
            q, row = Y / 1.05, np.floor(Y / 1.05)
            u = (X / 1.9 + .5 * (row % 2)) % 1 - .5
            rr = np.hypot(u * 1.9, (q - row) * 1.05)
            m = (np.minimum(np.abs(rr - .86), np.minimum(np.abs(rr - .58), np.abs(rr - .30))) < .085) & (Y < 7.4 + 1.6 * (n - .5) * 4)
            c.fill((0x4A5468, 0xA8B4C4, 0xFFFFFF), m, .66)
            moon = np.hypot(X - 3.4, Y - 9.0) < 1.35
            c.fill((0x8A94A4, 0xDDE2EA, 0xFFFFFF), moon, .66 + (n - .5) * .3)
        c.tone += np.where(loc > 0, .07, -.10)               # 折り目の山と谷
        c.tone[np.abs(loc) < .010] -= .08
        c.fill(KUROGANE if side > 0 else 'kin', (r > 11.0) | (r < 4.95), .62)   # 天と地の縁
        c.edge, c.ao = 0, .2
    return f()


def tessen_body(m, base, fan=True):
    """骨は i ごとの bone(hone_i)。Java が開きに合わせて X 軸まわりに回し、扇面(men_i)を幅へ畳む"""
    k, px = KANAME, .105
    for i in range(HONE_N):
        x = (i - (HONE_N - 1) / 2) * px
        end = i in (0, HONE_N - 1)
        b = m.bone(f'hone_{i}', base, k)
        if end:                                              # 親骨: 厚い鉄板。金の唐草の彫り
            sd = -1 if i == 0 else 1
            X = x + sd * .16
            for q0, q1, w0, w1 in ((1.2, -9.6, .66, .92),):
                g = [(X, .0, 0)]
            prof = [(-.55, 3.35), (-.62, 2.4), (-.52, 0), (-.60, -4), (-.72, -8.4), (-.30, -9.4), (.30, -9.4), (.72, -8.4), (.60, -4), (.52, 0), (.62, 2.4), (.55, 3.35)]
            half = [(abs(y), z) for y, z in prof[:6]]
            for s in (1, -1):
                g = np.array([[(X + s * .15, y, z), (X + s * .15, -y, z)] for y, z in half], float)
                if np.cross(g[1, 0] - g[0, 0], g[0, 1] - g[0, 0])[0] * s < 0:
                    g = g[:, ::-1]
                b.surface(g, steel(KUROGANE, tone=.50) + (hem('kin', .16, sides='lr', line=False) + karakusa('kin', scale=1.5, th=.62) if s == sd else L()), smooth=False, two_sided=False, density=8, name='oyabone')
            rim = [[(X + .15, y, z), (X - .15, y, z)] for y, z in prof + prof[:1]]
            b.surface(outward(np.array(rim, float)), steel(KUROGANE, tone=.66), smooth=False, two_sided=True, density=6, name='fuchi')
        else:
            b.box((x - .04, -.27, -2.2), (x + .04, .27, 3.1), steel(KUROGANE, tone=.58), density=6, name='hone')
            b.box((x - .055, -.09, -8.9), (x + .055, .09, -2.2), steel(KUROGANE, tone=.62), density=6, name='hone')
        b.horn([(x, 0, -8.8), (x, 0, -9.5)], .17, steel(KUROGANE, tone=.75), segs=4, n=2, density=6, name='saki')
        if not fan:
            continue
        h = m.bone(f'men_{i}', f'hone_{i}', k)
        t = math.radians(HONE_STEP / 2 + .5)
        for s in (1, -1):
            g = []
            for r in (4.6, 6.6, 9.0, 11.4):
                g.append([(x + s * .035 + px * d * .5, k[1] + r * _S(a), k[2] - r * _C(a)) for a, d in ((-t, -1), (0, 0), (t, 1))])
            G = np.array(g, float)
            if np.cross(G[1, 1] - G[0, 1], G[0, 2] - G[0, 1])[0] * s < 0:
                G = G[:, ::-1]
            h.surface(G, fan_art(i, s), smooth=False, two_sided=False, density=6, name='men')
    r = m.bones[base]
    for s in (1, -1):                                        # 要: 金の鋲
        r.lathe([(.01, .30), (.26, .24), (.40, .06), (.42, 0)], gold(tone=.62), center=(s * .86, 0, k[2]), axis='x', segs=9, density=8, two_sided=True, name='kaname', rot=(0, 0, 0 if s > 0 else 180), pivot=(s * .86, 0, k[2]))
    dy = dict(stiff=.10, damp=.86, grav=.75, drag=.7, limit=[80, 40, 80])
    prev, p = base, V(0, 0, 3.6)
    r.torus((0, 0, 3.7), .42, .11, TETSU, axis='x', segs=9, ring=4, density=6, name='wa')
    for i in range(3):                                       # 房
        q = p + V(0, -1.5, .5)
        h = m.bone(f'{base}_f{i}', prev, p, dyn=dict(dy))
        h.tube([p, q], [.16, .16], rope('shu', .5, .5), segs=4, n=2, density=6, name='himo')
        if i == 2:
            h.lathe([(.24, .2), (.34, 0), (.27, -.2)], gold(tone=.55), center=q, segs=7, density=6)
            h.lathe([(.27, -.15), (.44, -.7), (.52, -2.3), (.3, -2.5)], hair('shu', tone=.52), center=q, segs=7, density=6)
        prev, p = h.name, q


@item(fp=P_(-1.6, 1.5, 0, 30, 24, 0, .95), ground=P_(0, 2, 0, 0, 0, 90, .8, True), fixed=P_(0, 0, 0, 0, 90, 0, .95, True))
def tessen():
    m = Model('item/tessen', 6, seed=51, max_size=1024)
    m.bone('root')
    tessen_body(m, 'root')
    m.locator('tip', 'root', (0, 0, -8.8))
    return m


@wear('tessen_osame', *HIPS, (-1.6, 15.0, -2.6), (-.34, -.86, .30), (.9, -.36, .0), 51)
def _tes(m, b):
    tessen_body(m, 'e', fan=False)


def fan_pose(k):
    """下見用: 開き 0..1 の姿勢（Java の TessenLook と同じ式）"""
    d = {}
    for i in range(HONE_N):
        q = i - (HONE_N - 1) / 2
        d[f'hone_{i}'] = dict(rot=(-q * HONE_STEP * k, 0, 0))
        d[f'men_{i}'] = dict(scl=(1, max(.02, .10 + .90 * k), 1))
    return d


# ================================================================ 書き出しと下見
def shots(m, name, size=(620, 200), close=None, pose=None):
    from nk.render import Cam, Mesh, bounds, label, render
    from PIL import Image
    me = Mesh(m)
    lo, hi = bounds(me, pose)
    c, L = (lo + hi) / 2, max(float((hi - lo)[2]), float((hi - lo)[1]) * 3.0)
    d = L / 2 / math.tan(math.radians(9)) / (size[0] / size[1]) * 1.06
    ims = [render([(me, pose)], Cam(90, 0, d, c, 18), size, ground=False), render([(me, pose)], Cam(62, 34, d, c, 18), size, ground=False)]
    q = close or CLOSE.get(name, (0, 0, -.5))
    ims += [render([(me, pose)], Cam(68, 14, 46, q, 18), (size[0] // 2, size[1]), ground=False), render([(me, pose)], Cam(-22, 16, 46, q, 18), (size[0] // 2, size[1]), ground=False)]
    o = Image.new('RGB', (size[0] * 2 + size[0], size[1]))
    x = 0
    for im in ims:
        o.paste(im, (x, 0))
        x += im.width
    k = m.count()
    return label(o, f'{name}  {k["elems"]}/{k["faces"]}')


def main(a):
    from PIL import Image
    view = None
    if '--view' in a:
        i = a.index('--view')
        view = a[i + 1]
        del a[i:i + 2]
    import json
    from nk.model import ASSETS
    ims = []
    for n, fn, held in [(n, f, D is ITEMS) for D in (ITEMS, WEAR, PARTS) for n, f in D.items()]:
        if a and not any(n == k or n.startswith(k + '_') for k in a):
            continue
        m = fn()
        m.finish(verbose=False)
        m.save()
        if held:
            with open(f'{ASSETS}/nk_models/item/{n}.display.json', 'w', encoding='utf-8') as f:
                json.dump(SHOW[n], f, ensure_ascii=False)
        if view and held:
            ims.append(shots(m, n))
            if n == 'tessen':
                ims.append(shots(m, n, pose=fan_pose(1)))
        k = m.count()
        print(f'[buki] {n} {k["elems"]}部品 {k["faces"]}面 絵{m.size}')
    if ims:
        o = Image.new('RGB', (ims[0].width, sum(i.height for i in ims)))
        y = 0
        for i in ims:
            o.paste(i, (0, y))
            y += i.height
        o.save(view)


if __name__ == '__main__':
    main(sys.argv[1:])
