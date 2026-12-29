"""口寄せ・大蝦蟇の体の動き。足の裏は地に置いたまま、体のほうを動かす（後ろ足二本と右手は逆運動で解く）"""
import math

import numpy as np
from scipy.optimize import least_squares

from nk.content.fx_beasts import Moves
from nk.mathx import euler, to_euler

KARADA = np.array((0, 14, 14.0))
# (付け根, 節, 先) の支点。右側の値
ASI = np.array(((20, 15, 20), (41, 18.5, -1), (38, 4.4, 21.0)))
TE = np.array(((23, 29, -17), (34, 18, -16), (31, 4, -24.0)))
ME = np.array((.62, .16, -.77)) / np.linalg.norm((.62, .16, -.77))


def ease(u, e):
    if e == 'in':
        return u ** 3
    if e == 'in2':
        return u * u
    if e == 'out':
        return 1 - (1 - u) ** 3
    if e == 'hold':
        return 0
    if e == 'lin':
        return u
    if e == 'back':
        return 1 + 2.2 * (u - 1) ** 3 + 1.2 * (u - 1) ** 2
    return u * u * (3 - 2 * u)


def toku(piv, base, R0, muki, near):
    """先を base へ、先の向きを muki(3x3) に。戻り=三つの節の角度"""
    a, b, c = piv

    def f(v):
        R1 = R0 @ euler(v[:3] * 57.3)
        k = R1 @ (b - a)
        R2 = R1 @ euler(v[3:] * 57.3)
        return np.concatenate([(k + R2 @ (c - b) - base) * 1.0, v * 1.1, (v - near) * .5])
    r = least_squares(f, near, method='lm', max_nfev=60).x
    R2 = R0 @ euler(r[:3] * 57.3) @ euler(r[3:] * 57.3)
    return r, to_euler(R2.T @ muki, (0, 0, 0))


class Gama:
    """key(t, …) で打つ。
    k=体の回転 p=体の位置 / r,l=後ろ足 h=右手 の (x,y,z[,左右の向き,つま先の下げ])。地に置いた所からの px
    r/l/h に 'free' と角度三つを渡すと、逆運動をやめてその角度にする。ほかの骨はそのまま骨名で"""

    def __init__(self, name, length, loop='once', fade=(3, 6)):
        self.m = Moves('ohgama/' + name, length, loop, fade)
        self.L, self.ch = length, {}

    def key(self, t, e='smooth', **ch):
        for n, v in ch.items():
            self.ch.setdefault(n, []).append((t, np.array(v, float), e))
        return self

    def at(self, n, t, d):
        q = sorted(self.ch.get(n, []), key=lambda k: k[0])
        if not q:
            return np.array(d, float)
        if t <= q[0][0]:
            return q[0][1]
        for a, b in zip(q, q[1:]):
            if t <= b[0]:
                return a[1] + (b[1] - a[1]) * ease((t - a[0]) / max(1e-6, b[0] - a[0]), b[2])
        return q[-1][1]

    def me(self, t, uwa, sita=0.0, e='smooth', side='rl'):
        """まぶた。uwa=0 半眼 1=閉じる -1=見開く"""
        for s in side:
            self.key(t, e, **{'mabu_' + s: (uwa, sita, 0)})
        return self

    def clip(self):
        ts = sorted({float(t) for t in range(0, int(self.L) + 1, 2)} | {float(self.L)} | {float(k[0]) for v in self.ch.values() for k in v if k[0] <= self.L})
        near = {s: np.zeros(6) for s in 'rlh'}
        done = set()
        for t in ts:
            K, P = euler(self.at('k', t, (0, 0, 0))), KARADA + self.at('p', t, (0, 0, 0))
            o = {'karada': self.at('k', t, (0, 0, 0)), 'karada_pos': self.at('p', t, (0, 0, 0))}
            for s, piv, nm in (('r', ASI, ('momo', 'sune', 'asi')), ('l', ASI, ('momo', 'sune', 'asi')), ('h', TE, ('te', 'hiji', 'tekubi'))):
                q = -1 if s == 'l' else 1
                pv = piv * (q, 1, 1)
                suf = '_l' if s == 'l' else '_r'
                w = float(self.at('free_' + s, t, (0, 0, 0))[0])
                tg = self.at(s, t, (0, 0, 0, 0, 0))
                R = euler((-tg[4], q * tg[3], 0))
                root = P + K @ (pv[0] - KARADA)
                v, last = toku(pv, pv[2] + tg[:3] * (q, 1, 1) - root, K, R, near[s])
                near[s] = v
                an = [np.degrees(v[:3]), np.degrees(v[3:]), last]
                for n, a in zip(nm, an):
                    b = self.at(n + '_f' + ('' if s != 'l' else ''), t, (0, 0, 0))
                    b = b * (1, q, q)
                    o[n + suf] = a * (1 - w) + b * w
                    done.add(n + '_f')
            for s, q in (('r', 1), ('l', -1)):
                f = ME * (q, 1, 1)
                u = np.cross(f, (0, 1, 0))
                u /= np.linalg.norm(u)
                a = self.at('mabu_' + s, t, (0, 0, 0))
                for n, th in (('uwamabuta_', -(.92 if a[0] > 0 else .55) * a[0]), ('sitamabuta_', .26 * max(0, a[0]) + a[1])):
                    c, si = math.cos(th), math.sin(th)
                    X = np.array([[0, -u[2], u[1]], [u[2], 0, -u[0]], [-u[1], u[0], 0]])
                    o[n + s] = to_euler(np.eye(3) + si * X + (1 - c) * X @ X, (0, 0, 0))
            for n in self.ch:
                if n in ('k', 'p', 'r', 'l', 'h') or n.startswith(('mabu_', 'free_')) or n in done:
                    continue
                o[n] = self.at(n, t, (0, 0, 0))
            self.m.k(t, 'linear', **o)
        return self.m.clip()

    def wave(self, n, amp, kai=1, ph=0.0, mid=(0, 0, 0)):
        N = 12 * kai
        for i in range(N + 1):
            self.key(self.L * i / N, 'lin', **{n: [m + a * math.sin(math.tau * (i / N * kai - ph)) for m, a in zip(mid, amp)]})
        return self

    def nodo(self, *kv, e='smooth'):
        """喉袋の膨らみ (t, 大きさ)…"""
        for t, v in kv:
            self.key(t, e, nodo_scl=(v, .35 + .65 * v, .30 + .70 * v))
        return self

    @property
    def path(self):
        return self.m.path


def kero_deru(c, i, t):
    """池から雨蛙が顔を出す"""
    n = 'kero%d' % i
    c.key(0, **{n + '_pos': (0, -6, 0), n + '_scl': (.7, .4, .7)}).key(t, 'hold', **{n + '_pos': (0, -6, 0), n + '_scl': (.7, .4, .7)})
    c.key(t + 3, 'out', **{n + '_pos': (0, 4.5, 0), n + '_scl': (.86, 1.3, .86)}).key(t + 6, 'in2', **{n + '_pos': (0, 0, 0), n + '_scl': (1.16, .76, 1.16)}).key(t + 9, **{n + '_scl': (1, 1, 1)})


def kero_naku(c, i, t, n=2, d=3.0, k=1.7):
    """雨蛙が鳴く。喉が丸く膨らむ"""
    b, q = 'kero_nodo%d_scl' % i, 'kero%d_scl' % i
    c.key(t - .5, **{b: (1, 1, 1), q: (1, 1, 1)})
    for j in range(n):
        u = t + j * d
        c.key(u + 1.2, 'out', **{b: (k, k, k), q: (1.05, .94, 1.05)}).key(u + d - .2, **{b: (1.05, 1, 1.05), q: (1, 1, 1)})
    c.key(t + n * d + 1, **{b: (1, 1, 1)})


def ohgama_clips():
    out = []

    def mv(*a, **k):
        c = Gama(*a, **k)
        out.append(c)
        return c
    # 立ち姿: 喉がこまかく震え、ときどき ゆっくり瞬き。雨蛙が代わるがわる鳴く
    c = mv('idle', 160, 'loop', (6, 6))
    c.wave('p', (0, .55, 0), 2, .1).wave('karada_scl', (.010, .014, .010), 2, .1, (1, 1, 1)).wave('kao', (1.3, 0, .8), 2, .22).wave('kasa', (.8, 0, 1.4), 2, .3).wave('ha', (1.0, 0, 1.2), 4, .1)
    for i in range(33):
        c.nodo((5 * i, 1 + (.075 if i % 2 else 0) + .02 * math.sin(i * 1.3)))
    c.me(0, 0).me(56, 0).me(61, 1).me(65, 1).me(74, -.10).me(80, 0).me(130, 0).me(133, 1).me(135, 1).me(140, 0).me(160, 0)
    kero_naku(c, 1, 12, 2)
    kero_naku(c, 3, 26, 1)
    c.key(90, kero2=(0, 0, 0), kero2_pos=(0, 0, 0)).key(93, 'out', kero2=(12, 30, 0), kero2_pos=(0, 4, 0)).key(96, 'in2', kero2=(0, 60, 0), kero2_pos=(0, 0, 0)).key(140, kero2=(0, 60, 0), kero2_pos=(0, 0, 0)).key(143, 'out', kero2=(12, 30, 0), kero2_pos=(0, 4, 0)).key(146, 'in2', kero2=(0, 0, 0), kero2_pos=(0, 0, 0))
    kero_naku(c, 2, 104, 3)
    kero_naku(c, 1, 122, 1)
    # 歩み: 右手と左後ろ足、右後ろ足の順に、ぺたり、ぺたり。傘は揺らさない
    c = mv('aruku', 36, 'loop', (5, 5))

    def ayumi(ch, ph, L=22, h=7, tate=.62):
        """tate=地についている割合。前へ L/2 で着いて、後ろへ L/2 まで流れる"""
        for i in range(19):
            u = (i / 18 - ph) % 1.0
            if u < tate:
                z, y, w = -L / 2 + L * u / tate, 0, 0
            else:
                v = (u - tate) / (1 - tate)
                w = math.sin(math.pi * v)
                z, y = L / 2 - L * (v * v * (3 - 2 * v)), h * w
            c.key(36 * i / 18, 'lin', **{ch: (0, y, z, 0, 26 * w)})
    ayumi('h', 0, 20, 9)
    ayumi('l', .08, 20, 5)
    ayumi('r', .56, 20, 5)
    for i in range(13):
        a = math.tau * i / 12
        c.key(3 * i, 'lin', k=(1.0 * math.sin(2 * a), 4.0 * math.cos(a + .4), 3.6 * math.sin(a + .3)), p=(1.6 * math.sin(a + .3), 1.1 * math.cos(2 * a) + .6, 0), kao=(1.6 * math.sin(2 * a + 1), -2.6 * math.cos(a), -2.4 * math.sin(a)), kasa=(1.2 * math.sin(2 * a + .8), 0, -4.0 * math.sin(a)), ha=(1.6 * math.sin(2 * a), 0, 1.8 * math.sin(a - .8)), ike=(0, 0, -1.2 * math.sin(a)))
    c.nodo(*[(4.5 * i, 1.0 + .10 * (i % 2)) for i in range(9)])
    # 降ってくる: 傘は風でおちょこ。22 で地につく。目は閉じたまま、28 で傘がぽんと戻り、40 で薄目、雨蛙が顔を出して、56 で一声
    c = mv('kuru', 82, 'once', (0, 8))
    for i in range(12):
        t = 2 * i
        c.key(t, 'lin', root_pos=(0, 430 * (1 - (t / 22) ** 1.55), 0))
    c.key(82, root_pos=(0, 0, 0))
    c.key(0, k=(16, 0, 0), p=(0, 4, 0), kao=(-14, 0, 0), free_r=(1, 0, 0), free_l=(1, 0, 0), free_h=(1, 0, 0), momo_f=(-20, -52, 18), sune_f=(24, 40, 0), asi_f=(-46, 0, 0), te_f=(24, -10, 46), hiji_f=(20, 0, 20), tekubi_f=(-24, 0, 0))
    c.key(20, k=(6, 0, 0), kao=(-6, 0, 0), p=(0, 4, 0)).key(17, 'hold', free_r=(1, 0, 0), free_l=(1, 0, 0), free_h=(1, 0, 0)).key(22, 'in2', free_r=(0, 0, 0), free_l=(0, 0, 0), free_h=(0, 0, 0))
    c.key(22, 'lin', p=(0, 1, 0), k=(3, 0, 0), kao=(-2, 0, 0)).key(24.5, 'out', p=(0, -8.4, 1), k=(-3, 0, 0), kao=(-9, 0, 0), karada_scl=(1.07, .90, 1.05)).key(30, p=(0, 2.4, 0), k=(2.5, 0, 0), kao=(5, 0, 0), karada_scl=(.985, 1.03, .99)).key(37, p=(0, 0, 0), k=(0, 0, 0), kao=(0, 0, 0), karada_scl=(1, 1, 1)).key(0, karada_scl=(1, 1, 1)).key(22, karada_scl=(1, 1, 1))
    c.key(22, r=(0, 0, 0, 0, 0), l=(0, 0, 0, 0, 0), h=(0, 0, 0, 0, 0)).key(24, 'out', r=(3, 0, 1, 0, 0), l=(3, 0, 1, 0, 0), h=(3, 0, -2, 0, 0)).key(44, r=(0, 0, 0, 0, 0), l=(0, 0, 0, 0, 0), h=(0, 0, 0, 0, 0))
    for i in range(11):
        c.key(2 * i, 'lin', ha=(3 * math.sin(i * 2.1), 0, 4 * math.cos(i * 2.6)))
    c.key(0, ha_scl=(.80, -1.7, .80), kasa=(6, 0, -8)).key(20, ha_scl=(.80, -1.7, .80), kasa=(4, 0, -6)).key(24, 'out', ha_scl=(1.0, .35, 1.0), ha=(0, 0, 0), kasa=(-10, 0, 5)).key(27, ha_scl=(.92, -.5, .92)).key(29.5, 'in2', ha_scl=(1.05, 1.5, 1.05), kasa=(5, 0, -3)).key(33, ha_scl=(1, .8, 1)).key(37, ha_scl=(1, 1.08, 1), kasa=(0, 0, 0)).key(41, ha_scl=(1, 1, 1))
    c.me(0, 1).me(39, 1).me(46, .30).me(49, .30, side='r').me(49, .30, side='l').me(53, 0).me(56, .25).me(64, .25).me(70, -.12).me(82, 0)
    c.nodo((0, 1), (22, 1), (25, .7), (32, 1), (46, 1), (55, 1.78), (56.5, 1.86), (59, 1.15), (62, 1.55), (66, 1.0), (82, 1.0))
    c.key(46, p=(0, 0, 0), kao=(0, 0, 0), ago=(0, 0, 0)).key(55, kao=(9, 0, 0), p=(0, 1.8, 0)).key(58, 'out', kao=(-3, 0, 0), p=(0, -1.6, 0), ago=(-5, 0, 0)).key(66, ago=(0, 0, 0)).key(70, kao=(0, 0, 0), p=(0, 0, 0))
    kero_deru(c, 2, 36)
    kero_deru(c, 1, 41)
    kero_deru(c, 3, 45)
    kero_naku(c, 1, 68, 2)
    kero_naku(c, 3, 73, 1)
    # 喉太鼓: 12・19 で小さく、27 で大きく鳴らす
    c = mv('taiko', 48)
    c.nodo((0, 1), (9, 1.5), (11.4, 1.62), (13, .85), (16, 1.55), (18.4, 1.68), (20, .85), (24, 1.95), (26.4, 2.10), (28.5, .72), (31, 1.35), (34, .95), (38, 1.1), (48, 1))
    c.key(0, k=(0, 0, 0), p=(0, 0, 0), kao=(0, 0, 0), kasa=(0, 0, 0), ha=(0, 0, 0)).key(9, k=(4, 0, 0), p=(0, 1.5, 1), kao=(8, 0, 0)).key(12, 'in2', k=(-2, 0, 0), p=(0, -2, -1), kao=(-3, 0, 0), kasa=(3, 0, 0)).key(16.5, k=(5, 0, 0), p=(0, 2, 1.5), kao=(10, 0, 0), kasa=(-1, 0, 0)).key(19, 'in2', k=(-2, 0, 0), p=(0, -2, -1), kao=(-3, 0, 0), kasa=(3, 0, 0))
    c.key(25, k=(10, 0, 0), p=(0, 4.5, 3), kao=(17, 0, 0), kasa=(-6, 0, 2)).key(27, 'in', k=(-6, 0, 0), p=(0, -6, -3), kao=(-8, 0, 0), kasa=(9, 0, -4)).key(33, 'out', k=(-4, 0, 0), p=(0, -4, -2), kao=(-4, 0, 0)).key(48, k=(0, 0, 0), p=(0, 0, 0), kao=(0, 0, 0), kasa=(0, 0, 0))
    c.key(27, ha=(0, 0, 0), ha_scl=(1, 1, 1), ike_pos=(0, 0, 0)).key(29, 'out', ha=(8, 0, 0), ha_scl=(1.04, .7, 1.04)).key(33, ha=(-4, 0, 0), ha_scl=(.98, 1.2, .98)).key(40, ha=(0, 0, 0), ha_scl=(1, 1, 1))
    c.me(0, 0).me(9, .7).me(24, 1).me(27, -.6, 0, 'in2').me(38, -.3).me(48, 0)
    for i, t in ((1, 27.5), (2, 28), (3, 28.4)):                 # 雨蛙が跳ね上がる
        n = 'kero%d_pos' % i
        c.key(t, **{n: (0, 0, 0)}).key(t + 3, 'out', **{n: (0, 7 + i, 0)}).key(t + 6.4, 'in2', **{n: (0, 0, 0)})
    # 舌: 8 で伸び、12 で捕らえ、23 まで引き寄せ、30 で投げる
    c = mv('sita', 48)
    c.key(0, k=(0, 0, 0), p=(0, 0, 0), kao=(0, 0, 0), ago=(0, 0, 0), kasa=(0, 0, 0)).key(5, k=(-3, 0, 0), p=(0, -3, 3), kao=(4, 0, 0), ago=(0, 0, 0)).key(8, 'out', k=(-4, 0, 0), p=(0, -2, -5), kao=(3, 0, 0), ago=(-27, 0, 0), kasa=(6, 0, 0)).key(12, p=(0, -2, -6), kao=(5, 0, 0), ago=(-30, 0, 0))
    c.key(15, 'out', k=(5, 0, 0), p=(0, 1, 4), kao=(12, 0, 0), ago=(-24, 0, 0), kasa=(-5, 0, 0)).key(22, k=(4, 0, 0), p=(0, 0, 4), kao=(8, 0, 0), ago=(-18, 0, 0)).key(24, 'out', ago=(-11, 0, 0), kao=(2, 0, 0))
    c.key(27.5, 'out', k=(1, 13, 2), p=(-2, -2, 2), kao=(-3, 25, 4), ago=(-12, 0, 0), kasa=(0, 0, 6)).key(31, 'in2', k=(5, -11, -3), p=(2, 2, -3), kao=(12, -27, -5), ago=(-30, 0, 0), kasa=(0, 0, -8)).key(36, 'out', kao=(9, -30, -4), k=(4, -12, -3), ago=(-20, 0, 0)).key(40, ago=(0, 0, 0)).key(48, k=(0, 0, 0), p=(0, 0, 0), kao=(0, 0, 0), kasa=(0, 0, 0))
    c.me(0, 0).me(6, -.7).me(14, .2).me(20, .85).me(28, .5).me(31, -.5).me(42, 0)
    c.nodo((0, 1), (7, .9), (22, .9), (25, 1.25), (30, .85), (44, 1.0))
    # 大跳び: 10 で地を蹴り、30 で落ちる
    c = mv('tobu', 52)
    c.key(0, k=(0, 0, 0), p=(0, 0, 0), kao=(0, 0, 0), r=(0, 0, 0, 0, 0), l=(0, 0, 0, 0, 0), h=(0, 0, 0, 0, 0), free_r=(0, 0, 0), free_l=(0, 0, 0), free_h=(0, 0, 0), kasa=(0, 0, 0), ha_scl=(1, 1, 1), ha=(0, 0, 0))
    c.key(7, 'out', k=(3, 0, 0), p=(0, -8, 4), kao=(9, 0, 0), kasa=(-10, 0, 0)).key(9, k=(4, 0, 0), p=(0, -8.6, 4)).key(9, 'hold', free_r=(0, 0, 0), free_l=(0, 0, 0), free_h=(0, 0, 0)).key(11.5, 'out', free_r=(1, 0, 0), free_l=(1, 0, 0), free_h=(1, 0, 0), k=(26, 0, 0), p=(0, 5, -6), kao=(-6, 0, 0), kasa=(-28, 0, 0))
    c.key(9, momo_f=(-10, -50, 10), sune_f=(10, 50, 0), asi_f=(-60, 0, 0), te_f=(0, 0, 0), hiji_f=(0, 0, 0), tekubi_f=(0, 0, 0)).key(12.5, 'out', momo_f=(-26, -98, 20), sune_f=(-36, 90, 0), asi_f=(-104, 0, 0), te_f=(-34, 0, 26), hiji_f=(-34, 0, 0), tekubi_f=(-44, 0, 0))
    c.key(19, momo_f=(-24, -88, 20), sune_f=(-26, 82, 0), asi_f=(-96, 0, 0), k=(12, 0, 0), kao=(-4, 0, 0), kasa=(-10, 0, 0)).key(27, momo_f=(-6, -28, 14), sune_f=(12, 26, 0), asi_f=(-34, 0, 0), te_f=(42, 0, 30), hiji_f=(16, 0, 10), tekubi_f=(12, 0, 0), k=(-6, 0, 0), kao=(4, 0, 0), kasa=(8, 0, 0))
    c.key(27, 'hold', free_r=(1, 0, 0), free_l=(1, 0, 0), free_h=(1, 0, 0)).key(30, 'in2', free_r=(0, 0, 0), free_l=(0, 0, 0), free_h=(0, 0, 0), k=(-2, 0, 0), p=(0, 2, 0))
    c.key(0, karada_scl=(1, 1, 1)).key(30, karada_scl=(1, 1, 1)).key(32, 'out', p=(0, -9, 0), k=(-4, 0, 0), kao=(-9, 0, 0), karada_scl=(1.08, .89, 1.05), kasa=(-8, 0, 0)).key(37, p=(0, 1.8, 0), k=(1.5, 0, 0), kao=(4, 0, 0), karada_scl=(.99, 1.02, .99), kasa=(4, 0, 0)).key(46, p=(0, 0, 0), k=(0, 0, 0), kao=(0, 0, 0), karada_scl=(1, 1, 1), kasa=(0, 0, 0))
    c.key(9, ha_scl=(1, 1, 1)).key(12, 'out', ha_scl=(.74, 1.9, .74)).key(18, ha_scl=(1.0, 1.0, 1.0)).key(23, ha_scl=(.84, -1.3, .84)).key(29, ha_scl=(.82, -1.6, .82)).key(33, 'out', ha_scl=(1.06, 1.5, 1.06)).key(38, ha_scl=(.98, .85, .98)).key(44, ha_scl=(1, 1, 1))
    c.me(0, 0).me(7, .5).me(11, -.6).me(24, -.6).me(29, 1).me(37, 1).me(46, 0)
    c.nodo((0, 1), (30, 1), (32, 1.5), (38, .95), (46, 1))
    for i in (1, 2, 3):                                           # 雨蛙はしがみつく
        n = 'kero%d' % i
        c.key(8, **{n + '_scl': (1, 1, 1), n + '_pos': (0, 0, 0)}).key(11, **{n + '_scl': (1.2, .6, 1.2)}).key(20, **{n + '_scl': (1, 1, 1)}).key(25, **{n + '_scl': (.86, 1.35, .86), n + '_pos': (0, 1.5, 0)}).key(30, **{n + '_pos': (0, 1.5, 0)}).key(32 + i, 'in2', **{n + '_scl': (1.25, .6, 1.25), n + '_pos': (0, 0, 0)}).key(37 + i, **{n + '_scl': (1, 1, 1)})
    # 傘回し: 差し上げて、12〜38 でぐるぐる回す
    c = mv('kasa', 54)
    c.key(0, k=(0, 0, 0), p=(0, 0, 0), kao=(0, 0, 0), te_l=(0, 0, 0), hiji_l=(0, 0, 0), tekubi_l=(0, 0, 0), kasa=(0, 0, 0)).key(9, 'out', k=(5, 0, -4), p=(0, 1.5, 1), kao=(-7, 0, 6), te_l=(16, 0, 0), hiji_l=(14, 0, 0), tekubi_l=(-14, 0, 0), kasa=(-17, 0, 6))
    for i in range(8):
        a = math.tau * i / 7 * 2
        c.key(12 + 26 * i / 7, k=(4 + 1.2 * math.sin(a), 0, -3 + 1.6 * math.cos(a)), kao=(-6 + 2 * math.sin(a), 0, 5), kasa=(-16 + 4 * math.sin(a), 0, 6 + 4 * math.cos(a)))
    c.key(40, te_l=(16, 0, 0), hiji_l=(14, 0, 0), tekubi_l=(-14, 0, 0)).key(50, k=(0, 0, 0), p=(0, 0, 0), kao=(0, 0, 0), te_l=(0, 0, 0), hiji_l=(0, 0, 0), tekubi_l=(0, 0, 0), kasa=(0, 0, 0))
    for t in range(0, 55, 2):
        u = np.clip((t - 7) / 36, 0, 1)
        c.key(t, 'lin', ha=(0, 1440 * (u * u * (3 - 2 * u)), 0))
    c.key(10, ha_scl=(1, 1, 1)).key(20, ha_scl=(1.10, .55, 1.10)).key(32, ha_scl=(1.10, .55, 1.10)).key(44, ha_scl=(1, 1, 1))
    c.me(0, 0).me(10, .55).me(38, .55).me(48, 0)
    c.nodo((0, 1), (12, 1.2), (20, .95), (28, 1.2), (36, .95), (54, 1))
    # 合唱: 雨蛙三匹が輪唱して、大蝦蟇は目を閉じて低く合わせる
    c = mv('utau', 96, 'once', (6, 8))
    c.me(0, 0).me(10, 1).me(82, 1).me(94, 0)
    for i in range(17):
        a = math.tau * i / 16 * 3
        w = min(1, i / 3, (16 - i) / 3)
        c.key(6 * i, k=(0, 0, 2.6 * w * math.sin(a)), p=(1.4 * w * math.sin(a), 0, 0), kao=(4 * w, 0, 3.4 * w * math.sin(a + .5)), kasa=(0, 0, -5 * w * math.sin(a + .3)), ha=(0, 0, 3 * w * math.sin(a - .6)))
    c.nodo((0, 1), *[(12 + 12 * i + j, v) for i in range(6) for j, v in ((0, 1.0), (4, 1.34), (8, 1.04))], (96, 1))
    for i, t0 in ((1, 10), (2, 18), (3, 26)):
        for r in range(3 if i == 1 else 2 if i == 3 else 3):
            kero_naku(c, i, t0 + 24 * r, 3, 2.8, 1.85)
    # 去る: 目を閉じて頭を下げ、雨雲へ跳んでいく
    c = mv('death', 52, 'hold', (4, 0))
    c.me(0, 0).me(6, 1).me(17, 1).me(22, -.5)
    c.key(0, root_pos=(0, 0, 0), k=(0, 0, 0), p=(0, 0, 0), kao=(0, 0, 0), r=(0, 0, 0, 0, 0), l=(0, 0, 0, 0, 0), h=(0, 0, 0, 0, 0), free_r=(0, 0, 0), free_l=(0, 0, 0), free_h=(0, 0, 0), kasa=(0, 0, 0), ha_scl=(1, 1, 1))
    c.key(9, k=(-7, 0, 0), p=(0, -3, 0), kao=(-15, 0, 0), kasa=(8, 0, 0)).key(14, k=(-7, 0, 0), p=(0, -3, 0), kao=(-15, 0, 0), kasa=(8, 0, 0)).key(21, k=(8, 0, 0), p=(0, -8.6, 3), kao=(14, 0, 0), kasa=(-6, 0, 0)).key(24, 'hold', free_r=(0, 0, 0), free_l=(0, 0, 0), free_h=(0, 0, 0)).key(24, k=(9, 0, 0), p=(0, -9, 3))
    c.key(23.5, ha_scl=(1, 1, 1)).key(26.5, 'out', free_r=(1, 0, 0), free_l=(1, 0, 0), free_h=(1, 0, 0), k=(46, 0, 0), p=(0, 6, 0), kao=(-4, 0, 0), kasa=(-40, 0, 0), ha_scl=(.5, 2.2, .5)).key(52, ha_scl=(.42, 2.4, .42), k=(56, 0, 0), kasa=(-50, 0, 0))
    c.key(24, momo_f=(-10, -50, 10), sune_f=(10, 50, 0), asi_f=(-60, 0, 0), te_f=(0, 0, 0), hiji_f=(0, 0, 0), tekubi_f=(0, 0, 0)).key(28, 'out', momo_f=(-26, -98, 20), sune_f=(-36, 90, 0), asi_f=(-104, 0, 0), te_f=(-44, 0, 20), hiji_f=(-34, 0, 0), tekubi_f=(-44, 0, 0))
    for t in range(24, 53, 2):
        c.key(t, 'lin', root_pos=(0, 780 * ((t - 24) / 28) ** 1.12, 0))
    c.nodo((0, 1), (9, .9), (20, 1.3), (26, .8), (52, .8))
    return out
