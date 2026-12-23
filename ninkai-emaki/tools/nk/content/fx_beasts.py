"""術でできた生き物の模型と動き。

    tools/dev/heavy.sh python3 tools/nk/content/fx_beasts.py [名前…] [--view 出力先]

名前を省くと全部。--view を付けると、書き出しの代わりに回転台と動きの連続写真（術の色に染めた物）を出力先へ描く。
どの頭も原点=首の付け根の芯、首の太さ=半径6px（FxSerpent がこの約束で胴に合わせる）。正面は -Z。
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk import render as R
from nk.anim import JsonClip
from nk.fxkit import *
from nk.fxkit import _save_grey
from nk.mathx import bezier, fbm, noise, norm, smoothstep
from nk.model import Model, V
from nk.paint import L, _h1


# ---- 動きの小道具 --------------------------------------------------------------
class Moves:
    """人型でない骨のための簡単なクリップ。k(時刻, 骨=(x,y,z) …, ease=) で回転、骨_pos で移動、骨_scl で拡大。wave() で周期の揺れ。"""

    def __init__(self, path, length, loop='once', fade=(2, 4)):
        self.path, self.length, self.loop, self.fade = path, length, loop, fade
        self.b, self.ev = {}, []

    def _tr(self, ch):
        for s in ('pos', 'scl'):
            if ch.endswith('_' + s):
                return ch[:-4], s
        return ch, 'rot'

    def k(self, t, ease='smooth', **ch):
        for c, v in ch.items():
            n, s = self._tr(c)
            self.b.setdefault(n, {}).setdefault(s, []).append([t, *[round(float(x), 2) for x in v], ease])
        return self

    def s(self, t, ease='smooth', **ch):
        """左右対称に打つ。骨名は _r / _l を付けずに書く（値は右側）"""
        for c, v in ch.items():
            n, q = self._tr(c)
            x, y, z = v
            suf = '' if q == 'rot' else '_' + q
            self.k(t, ease, **{n + '_r' + suf: v, n + '_l' + suf: (x, -y, -z) if q == 'rot' else (-x, y, z) if q == 'pos' else v})
        return self

    def wave(self, ch, amp, cycles=1, phase=0.0, mid=(0, 0, 0), n=8, harm=0.0):
        """正弦の周期。phase は 0..1 周。harm=2倍波を混ぜる量（行きと帰りの速さを変える）"""
        n = n * cycles
        for i in range(n + 1):
            a = 2 * math.pi * (i / n * cycles - phase)
            s = math.sin(a) + harm * math.sin(2 * a)
            self.k(self.length * i / n, **{ch: [m + q * s for m, q in zip(mid, amp)]})
        return self

    def cyc(self, ch, pts, phase=0.0):
        """周期チャンネル。pts=[(位相0..1, x, y, z)…]。phase だけ遅らせる"""
        pts = sorted(((p[0] + phase) % 1.0, *p[1:]) for p in pts)
        P = [(p[0] - 1, *p[1:]) for p in pts] + pts + [(p[0] + 1, *p[1:]) for p in pts]
        ts = np.array([p[0] for p in P])
        X = np.array([p[1:] for p in P])
        cr = bezier  # 等間隔でないので自前で補間する
        m = np.gradient(X, ts, axis=0)
        n = max(12, len(pts) * 3)
        for i in range(n + 1):
            u = i / n
            j = int(np.searchsorted(ts, u, 'right') - 1)
            h = ts[j + 1] - ts[j]
            w = (u - ts[j]) / h
            a, b = (1 + 2 * w) * (1 - w) ** 2, w * w * (3 - 2 * w)
            c, d = w * (1 - w) ** 2 * h, w * w * (w - 1) * h
            self.k(self.length * u, **{ch: X[j] * a + X[j + 1] * b + m[j] * c + m[j + 1] * d})
        return self

    def e(self, *ev):
        self.ev += [list(x) for x in ev]
        return self

    def clip(self):
        o = {'length': self.length, 'loop': self.loop, 'mask': 'full', 'fade': list(self.fade),
             'bones': {n: {s: sorted(ks, key=lambda q: q[0]) for s, ks in t.items()} for n, t in self.b.items()}}
        if self.ev:
            o['events'] = sorted(self.ev, key=lambda x: x[0])
        return JsonClip(self.path, o, air=True)


def both(m, **k):
    m.mirror(**k)
    return m


# ================================================================ 1. 炎蛇
def enja():
    """炎の大蛇の頭。扁平な毒蛇の頭に、張り出した眉角と、眼の紋のある頸の幕。"""
    m = Model('jutsu/enja', density=3, seed=11, max_size=1024)
    head = m.bone('head')
    jaw = m.bone('jaw', 'head', (0, -1.4, -3.5))
    up = Form([(-24.6, .5, 2.2, 1.3, 1.3, .45), (-23.2, .8, 3.7, 2.5, 1.9, .40), (-19, 1.0, 4.4, 3.2, 2.1, .30), (-15.5, 1.2, 5.3, 4.1, 2.2, .26),
               (-11, 1.3, 7.4, 4.7, 2.4, .20), (-6.5, 1.1, 9.2, 4.9, 2.6, .14), (-2.5, .7, 8.4, 4.8, 3.2, .10), (1.5, .1, 6.6, 5.4, 4.8, 0), (5, 0, 5.8, 5.9, 5.7, 0)])
    lo = Form([(-23.2, -2.5, 2.7, .8, 1.0, .40), (-19, -2.7, 4.0, 1.0, 1.7, .30), (-13, -2.9, 5.9, 1.2, 2.3, .22), (-7, -3.0, 8.2, 1.4, 2.8, .12),
               (-2.5, -2.6, 7.6, 1.4, 3.2, .06), (2.5, -1.8, 5.6, 1.4, 3.7, 0)])

    def skull(c):
        x, y, z = (c.P[..., i] for i in range(3))
        top = smoothstep(2.4, 5.2, y)
        c.tone += .10 * top - .16 * smoothstep(.5, -1.6, y)
        c.tone += .07 * smoothstep(-14, -22, z)
    sk = base(.46) + scale3(2.3, 2.2, d=.13, keel=.07) + L(skull) + strokes(4, .07, .35) \
        + shade_at((5.7, 3.0, -13.6), 3.3, -.34) + shade_at((2.6, 2.2, -23.6), .95, -.5) + shade_at((4.6, 1.4, -18.6), 1.1, -.42) \
        + groove([(3.2, .1, -24), (4.7, -.1, -19), (6.4, -.2, -14), (9.0, .1, -7.5), (8.6, 1.6, -3)], .30, .26, .12) \
        + groove([(5.0, 1.8, -17), (7.6, .9, -11.5), (9.2, 2.2, -5.5)], .30, .20, .12) \
        + groove([(1.0, 9, -22), (1.5, 9, -17.5), (3.1, 9, -13), (2.6, 9, -7), (.4, 9, -3.6)], .01, 0, 0) + planes(.10)
    up.loft(head, sk, segs=14, density=4, caps=(True, False), name='skull')
    jm = base(.40) + scale3(2.6, 2.3, d=.12, keel=.0) + shade_at((0, -6.5, -10), 7, -.14) \
        + groove([(3.4, -2.6, -22), (5.0, -2.9, -16), (7.6, -3.2, -9), (8.0, -3.0, -3)], .28, .22, .14) + planes(.12)
    lo.loft(jaw, jm, segs=12, density=3, caps=(True, False), name='jaw')

    # 口の中: 上顎・下顎・喉の奥。奥ほど白熱する
    hot = ember_mouth((-23, -6))
    head.surface([[up.at(z, a, .06) for a in (66, 40, 0, -40, -66)] for z in (-23.6, -20, -16, -11, -5)], hot, two_sided=True, occlude=False, density=2, name='palate')
    jaw.surface([[lo.at(z, a, .06) for a in (114, 145, 180, 215, 246)] for z in (-22.6, -19, -14, -9, -3)], hot, two_sided=True, occlude=False, density=2, name='bed')
    head.surface([[(-7.4, .8, -4.2), (7.4, .8, -4.2)], [(-6.4, -5, -4.6), (6.4, -5, -4.6)]], core(.98), two_sided=True, occlude=False, density=1, name='throat')
    # 舌: 二股
    red = base(.74) + strokes(3, .1, .6)
    t1 = m.bone('tongue_1', 'jaw', (0, -1.7, -14), dyn=dict(stiff=.30, damp=.78, grav=.05, drag=.5, limit=[30, 40, 20]))
    t1.tube([(0, -1.6, -12), (0, -1.5, -18), (0, -1.7, -24.5)], [.95, .8, .62], red, segs=5, n=4, squash=.5, density=2)
    t2 = m.bone('tongue_2', 'tongue_1', (0, -1.7, -24.5), dyn=dict(stiff=.22, damp=.80, grav=.05, drag=.6, limit=[45, 50, 30]))
    t2.tube([(0, -1.7, -24.2), (0, -1.5, -27.5)], [.62, .55], red, segs=5, n=2, squash=.5, density=2)
    for s in (1, -1):
        t2.tube([(0, -1.5, -27.2), (s * 1.0, -1.1, -29.6), (s * 2.6, .4, -32.2)], [.48, .36, .05], red, segs=4, n=4, squash=.6, density=2)

    # 牙と歯
    ivory = base(.92) + strokes(3, .06, .9)
    hr = head
    m.bone('side_r', 'head', (0, 0, 0))
    m.bone('jside_r', 'jaw', (0, -1.4, -3.5))
    S, J = m['side_r'], m['jside_r']
    S.horn([(3.1, -.6, -21.6), (3.7, -3.4, -21.9), (3.7, -6.6, -19.6)], .95, ivory, segs=6, density=4)
    S.horn([(3.9, -.7, -19.4), (4.4, -2.4, -19.3), (4.4, -3.9, -18.0)], .55, ivory, segs=5, density=3)
    J.horn([(2.5, -2.4, -22.0), (3.0, -.6, -22.4), (3.0, 1.4, -21.4)], .55, ivory, segs=5, density=3)
    J.horn([(4.0, -2.4, -18.5), (4.6, -1.0, -18.5), (4.6, .3, -17.9)], .42, ivory, segs=5, density=3)
    # 眉角: 前から後ろへ跳ね上がる
    hornm = base(.52) + strokes(4, .14, .9) + L(lambda c: c.__setattr__('tone', c.tone + .22 * c.V)) + planes(.14)
    S.tube([(3.4, 3.5, -18.6), (5.5, 5.0, -14.8), (7.6, 5.7, -10.4), (9.8, 6.9, -6.2), (11.6, 9.2, -3.0)], [.7, 1.7, 1.75, 1.1, .04], hornm, segs=6, n=9, smooth=False, density=3)
    S.tube([(6.8, 4.4, -8.5), (8.9, 5.4, -4.6), (10.6, 7.0, -.6)], [1.0, .85, .04], hornm, segs=5, n=5, smooth=False, density=3)
    # 目
    e0 = up.at(-13.6, 122, .15)

    def eye(c):
        c.put(0x0A0A0A, np.ones((c.h, c.w), bool))
        x, y = c.U * 2 - 1, c.V * 2 - 1
        r = x * x + y * y * 1.1
        c.put(0xFAFAFA, r < .80)
        c.put(0xD0D0D0, (r < .80) & (y < -.30))
        c.put(0x080808, (np.abs(x) < .20 * (1 - y * y)) & (r < .7))
    n = up.n(-13.6, 122)
    rt = norm(np.cross(V(0, 1, 0), n))
    dn = np.cross(rt, n)
    q = [[e0 + rt * (-1.75) - dn * -1.25 * -1, e0 + rt * 1.75 + dn * -1.05], [e0 - rt * 1.55 + dn * 1.15, e0 + rt * 1.9 + dn * .95]]
    S.surface([[p + n * .42 for p in r] for r in q], L(eye), two_sided=True, smooth=False, occlude=False, density=5, name='eye')
    S.surface([[e0 - rt * 2.1 - dn * .6 + n * .1, e0 + rt * 2.2 - dn * .5 + n * .1], [e0 - rt * 1.9 + dn * 1.7 + n * .15, e0 + rt * 2.0 + dn * 1.55 + n * .15]], base(.30), two_sided=True, smooth=False, occlude=False, name='socket')
    # 下まぶたの棘板
    for i, (z, a) in enumerate(((-16.6, 104), (-14.2, 101), (-11.8, 100))):
        plate(S, up.patch(z - 1.2, z + 1.2, a - 8, a + 8, .55, 1, 2), .7, base(.56) + planes(.1), density=3)

    # 唇板: 上下に並ぶ
    lip = base(.54) + L(lambda c: c.__setattr__('tone', c.tone + .10 * (1 - c.V))) + planes(.10)
    for i in range(6):
        z = -21.4 + i * 2.9
        plate(S, up.patch(z - 1.35, z + 1.35, 62, 84, .34, 1, 2), .6, lip, density=3)
        if i < 5:
            plate(J, lo.patch(z - .4, z + 2.1, 100, 118, .30, 1, 2), .5, base(.46) + planes(.1), density=3)
    # 頭の盾板: 額→頭頂
    crown = base(.60) + strokes(4, .07, .5) + planes(.12) + L(lambda c: c.__setattr__('tone', c.tone + np.where(np.minimum(np.minimum(c.U, 1 - c.U), np.minimum(c.V, 1 - c.V)) < .12, -.12, 0)))
    plate(head, up.patch(-23.0, -19.6, 160, 200, .30, 1, 2, (.7, 1)), .5, crown, density=4)
    plate(head, up.patch(-13.6, -7.4, 157, 203, .38, 2, 4, (1.15, .62)), .6, crown, density=4)
    for a, b in ((183, 214),):
        plate(S, up.patch(-19.2, -14.2, 360 - b, 360 - a, .34, 2, 2, (.8, 1.1)), .5, crown, density=4)
        plate(S, up.patch(-7.0, -1.6, 360 - b - 6, 360 - a, .34, 2, 2, (.8, 1.0)), .5, crown, density=4)
    # 額の炎の印（光る彫り）
    f = [(-13.0, 180), (-10.4, 180)]
    head.surface([[up.at(-13.4, 180, .48), up.at(-13.4, 180, .48)], [up.at(-11.4, 186, .48), up.at(-11.4, 174, .48)], [up.at(-9.4, 183.5, .48), up.at(-9.4, 176.5, .48)], [up.at(-7.8, 180, .48), up.at(-7.8, 180, .48)]],
                 core(.95), smooth=False, occlude=False, density=3, name='mark')

    # 頸の幕: 肋が縁から棘となって出る。広げると眼の紋
    hd = m.bone('hood_r', 'head', (4.6, 1.2, 2))
    zs = np.linspace(-3.5, 21, 9)
    wide = np.interp(zs, (-3.5, 0, 5, 10, 15, 21), (.6, 6.4, 13.2, 14.2, 9.0, .4))
    G = []
    for z, w in zip(zs, wide):
        row = []
        for j in range(6):
            t = j / 5
            x = 4.4 + w * t
            y = 2.6 + 1.0 * math.sin(t * math.pi) - 3.4 * t * t - .04 * max(0, z) ** 1.2 * 0
            row.append((x, y, z + 1.4 * t * t))
        G.append(row)

    def hoodp(c):
        x, y, z = (c.P[..., i] for i in range(3))
        e = c.U if c.P[0, -1, 0] > c.P[0, 0, 0] else 1 - c.U   # 0=付け根 1=縁
        c.tone += .02 + .10 * smoothstep(.75, 1, e) - .16 * smoothstep(.35, 0, e)
        k = (c.V * 8 + e * .25) % 1
        c.tone += np.interp(k, (0, .12, .3, .8, 1), (.16, .10, -.06, -.02, .16)) * smoothstep(.05, .3, e)
        d = np.hypot((x - 11.6) / 3.8, (z - 7.4) / 4.2)
        c.tone[d < 1.0] = .74
        c.tone[d < .70] = .22
        c.tone[d < .34] = .78
        m2 = (np.abs(d - 1.12) < .10)
        c.tone[m2] = .20
    hd.surface(G, base(.48) + strokes(4, .08, .5) + L(hoodp), smooth=False, two_sided=True, density=3, name='hood')
    rib = base(.50) + L(lambda c: c.__setattr__('tone', c.tone + .24 * c.V)) + planes(.1)
    for i, z in enumerate((-.6, 3.6, 7.8, 12.0, 16.0)):
        w = np.interp(z, zs, wide)
        p = [(4.2 + w * t, 2.6 + 1.0 * math.sin(t * math.pi) - 3.4 * t * t + .45, z + 1.4 * t * t) for t in (0, .35, .7, 1.0)]
        p.append((4.2 + w * 1.0 + 1.9, p[-1][1] - .7, z + 4.4))
        hd.tube(p, [.5, .75, .62, .5, .04], rib, segs=5, n=7, smooth=False, density=2)
    # 顎の付け根の炎の房
    fl = flame_lick(.34, .56, .70)
    for i, (p, q, w, sw) in enumerate((((8.4, .8, -4.5), (13.2, 3.0, 3.8), 2.6, .5), ((8.2, -1.6, -4.0), (12.8, -2.4, 4.6), 2.4, -.5), ((7.0, -4.0, -4.0), (10.2, -7.4, 3.8), 2.2, .5))):
        tuft(S, p, q, w, fl, normal=(.6, .4, -.6), sway=sw, curl=.8, density=3, name='lick')
    both(m)
    # 背筋の炎の房
    for i in range(6):
        z = -3.2 + i * 3.7
        h = (3.4, 5.0, 5.8, 5.4, 4.4, 3.4)[i]
        b = m.bone(f'crest_{i + 1}', 'head', (0, 5.0, z), dyn=dict(stiff=.34, damp=.74, grav=.0, drag=.5, limit=[26, 18, 26]))
        tuft(b, (0, 4.6, z - .6), (0, 5.4 + h, z + 3.4 + h * .35), 3.4, flame_lick(.46, .62, .78), normal=(1, 0, 0), sway=.7, curl=0, density=3, name='crest')
    m.locator('mouth', 'head', (0, -1.5, -23))
    m.locator('throat', 'head', (0, -1.5, -8))
    m.locator('eye_r', 'head', e0)
    m.locator('eye_l', 'head', e0 * V(-1, 1, 1))
    return m


def enja_clips():
    c = Moves('enja/slither', 24, 'loop')
    c.wave('head', (1.6, 3.2, 2.0), 1).wave('jaw', (1.5, 0, 0), 1, .2, mid=(-2.5, 0, 0))
    c.wave('hood_r', (0, 3, 5), 1, .1, mid=(0, -8, -16)).wave('hood_l', (0, 3, -5), 1, .1, mid=(0, 8, 16))
    # 舌: 1周に1度、素早く出し入れして震わせる
    c.k(0, tongue_1_pos=(0, 0, 13)).k(6, tongue_1_pos=(0, 0, 13)).k(8, 'out_cubic', tongue_1_pos=(0, 0, 0)).k(14, tongue_1_pos=(0, 0, .5)).k(16.5, 'in_cubic', tongue_1_pos=(0, 0, 13)).k(24, tongue_1_pos=(0, 0, 13))
    c.k(0, tongue_1=(0, 0, 0)).k(8, tongue_1=(6, 0, 0)).k(9.5, tongue_1=(-10, 0, 0)).k(11, tongue_1=(10, 0, 0)).k(12.5, tongue_1=(-8, 0, 0)).k(14, tongue_1=(5, 0, 0)).k(17, tongue_1=(0, 0, 0)).k(24, tongue_1=(0, 0, 0))
    b = Moves('enja/bite', 16, 'once', (1, 4))
    b.k(0, head=(0, 0, 0), head_pos=(0, 0, 0), jaw=(-3, 0, 0), hood_r=(0, 0, 0), hood_l=(0, 0, 0), tongue_1_pos=(0, 0, 13))
    b.k(4, 'out_cubic', head=(24, 0, 0), head_pos=(0, 2, 5), jaw=(-40, 0, 0), hood_r=(0, 10, 10), hood_l=(0, -10, -10))
    b.k(5.5, 'out_sine', head=(27, 0, 0), head_pos=(0, 2.4, 6), jaw=(-52, 0, 0), hood_r=(0, 12, 12), hood_l=(0, -12, -12))
    b.k(7.5, 'in_cubic', head=(4, 0, 0), head_pos=(0, 0, -6), jaw=(-58, 0, 0))
    b.k(8.5, 'in_quad', head=(-10, 0, 0), head_pos=(0, -1, -7), jaw=(1, 0, 0), hood_r=(0, -14, -14), hood_l=(0, 14, 14))
    b.k(10, 'out_quad', head=(-13, 0, 4), head_pos=(0, -1, -6), jaw=(-3, 0, 0)).k(12, head=(-9, 0, -4), head_pos=(0, -.5, -4), jaw=(0, 0, 0))
    b.k(16, 'inout_sine', head=(0, 0, 0), head_pos=(0, 0, 0), jaw=(-3, 0, 0), hood_r=(0, -6, -12), hood_l=(0, 6, 12), tongue_1_pos=(0, 0, 13))
    h = Moves('enja/hiss', 20, 'loop')     # 口を開けたまま威嚇（絡みついて締める間に）
    h.wave('head', (1.2, 2.5, 1.5), 1, mid=(10, 0, 0)).wave('jaw', (3, 0, 0), 2, mid=(-38, 0, 0))
    h.wave('hood_r', (0, 2, 3), 2, mid=(0, 8, 8)).wave('hood_l', (0, 2, -3), 2, mid=(0, -8, -8)).wave('tongue_1', (9, 5, 0), 3)
    return [c, b, h]


def enja_skins():
    back_skin('jutsu/enja_se', 128, 128, pitch=16, width=17)
    belly_skin('jutsu/enja_hara', 64, 64, 4)


# ================================================================ 2. 火燕
def tsubame():
    """燕。鎌のように長く反った翼と、深い二股の尾。小さく速く飛ぶので、輪郭を最優先にする。"""
    m = Model('jutsu/tsubame', density=3, seed=21)
    root = m.bone('body')
    f = Form([(-7.4, .3, .5, .4, .4, .1), (-6.6, .35, 1.7, 1.1, 1.0, .1), (-5.0, .45, 2.25, 1.75, 1.5, .1), (-3.3, .2, 2.1, 1.7, 1.75, .05), (-1.0, 0, 2.6, 2.0, 2.3, .05),
              (2.0, 0, 2.3, 1.8, 2.0, .05), (5.0, .15, 1.45, 1.2, 1.2, .05), (7.6, .3, .75, .6, .6, .1)])

    def plum(c):
        x, y, z = (c.P[..., i] for i in range(3))
        c.tone += .22 * smoothstep(.2, -1.4, y) + .10 * smoothstep(3, -3, z)
        c.tone += scale_field(z, c.s, 1.5, 1.6, 3, .09, .04)
        cap = (y > .55 - .10 * (z + 4)) & (z < -2.4)
        c.tone[cap] -= .20
        c.tone[(z > -3.0) & (z < -2.2) & (y < .4)] -= .26
    f.loft(root, base(.62) + L(plum) + planes(.08), segs=10, density=4, caps=(True, True))
    bk = base(.30) + planes(.1)
    root.surface([[(-.95, .55, -7.2), (.95, .55, -7.2)], [(-.05, .15, -9.3), (.05, .15, -9.3)]], bk, two_sided=True, smooth=False)
    root.surface([[(-.95, .55, -7.2), (0, .0, -7.0), (.95, .55, -7.2)], [(-.04, .14, -9.3), (0, .10, -9.3), (.04, .14, -9.3)]], bk, two_sided=True, smooth=False)
    S = m.bone('side_r', 'body', (0, 0, 0))
    e = f.at(-5.7, 108, .10)
    S.cbox(e, (.36, .62, .80), core(.96), rot=(0, 12, 0), density=3)
    S.cbox(e + V(.02, .45, .12), (.42, .34, 1.7), base(.12), rot=(-8, 12, 0), density=3)
    # 翼: 肩→手首→先。羽は1枚ずつ
    sh, wr, hd = V(1.7, .9, -1.8), V(7.6, 1.3, -4.6), V(12.2, 1.1, -3.4)
    w1, w2 = m.bone('wing_r', 'body', sh), m.bone('wrist_r', 'wing_r', wr)
    w3 = m.bone('tip_r', 'wrist_r', hd)
    dv = vane(.86, .26, edge=-.12, shaft=.16)
    cov = vane(.94, .58, edge=-.16, shaft=.08)
    for i in range(6):          # 次列風切（短い）
        t = i / 5
        a = sh + (wr - sh) * (t * .98) + V(0, -.12 - .03 * i, .7)
        feather(w1, a, a + V(1.0 + 2.0 * t, -.15, 6.2 - .5 * t), 2.3, dv, bend=-.05, n=3, round_=.8)
    for i in range(5):          # 雨覆
        t = i / 4
        a = sh + (wr - sh) * t + V(0, .28, -.1)
        feather(w1, a, a + V(.6 + 1.0 * t, .05, 3.5 - .4 * t), 2.2, cov, n=2, round_=1)
    n = 9
    for i in range(n):          # 初列風切: 外ほど長く、後ろへ反る
        t = i / (n - 1)
        b = w2 if i < 5 else w3
        a = wr + (hd - wr) * min(1, t * 1.25) + V(0, -.05 + .05 * i, .5 - .5 * t)
        ln = 6.6 + 6.8 * t ** 1.25
        ang = math.radians(80 - 58 * t ** .85)
        feather(b, a, a + V(math.cos(ang) * ln, -.5 * t, math.sin(ang) * ln), 2.0 - .5 * t, dv, bend=.10 * t, n=5, round_=.3)
    for i in range(5):
        t = i / 4
        b = w2 if i < 3 else w3
        a = wr + (hd - wr) * t + V(0, .45, -.1)
        feather(b, a, a + V(1.6 + 1.4 * t, .05, 3.0 - .9 * t), 1.9, cov, n=2, round_=.9)
    arm = base(.90) + planes(.12) + strokes(3, .10, 1.2)
    for i in range(9):          # 小雨覆: 腕の前縁を鱗のように覆う
        t = i / 8
        a = (sh + (wr - sh) * t * 1.02) if i < 6 else wr + (hd - wr) * ((i - 5) / 3)
        b = w1 if i < 6 else w2
        feather(b, a + V(-.2, .62 - .25 * t, -.75), a + V(.7 + .4 * t, .60 - .2 * t, 1.5 - .3 * t), 1.9, vane(1.0, .70, edge=-.18, shaft=.04, barbs=.03), n=2, round_=1)
    w1.tube([sh + V(-.6, 0, .4), (sh + wr) / 2 + V(0, .3, -.5), wr], [1.05, .72, .46], arm, segs=5, n=4, smooth=False, cap=False)
    w2.tube([wr, (wr + hd) / 2 + V(0, .1, -.25), hd], [.46, .40, .30], arm, segs=5, n=3, smooth=False, cap=False)
    w3.tube([hd, hd + V(3.2, 0, 1.6), hd + V(8.6, -.3, 6.6)], [.30, .24, .03], arm, segs=4, n=5, smooth=False, cap=False)
    # 尾: 二股の長い燕尾
    dy = dict(stiff=.30, damp=.78, grav=.0, drag=.55, limit=[26, 26, 20])
    t1 = m.bone('tail_r', 'body', (.5, .3, 6.8), dyn=dy)
    t2 = m.bone('tailtip_r', 'tail_r', (2.6, .2, 13.2), dyn=dict(dy, stiff=.18, limit=[40, 40, 25]))
    for i in range(4):
        t = i / 3
        feather(t1, (.35 + .28 * i, .30 - .05 * i, 6.4), (.7 + 1.9 * t, .3, 10.4 + 2.2 * t), 1.5, dv, bend=.03, n=3, round_=.5)
    feather(t1, (1.2, .22, 6.4), (2.9, .2, 14.0), 1.45, dv, shape=[(0, .5), (.4, 1), (1, .72)], n=3)
    feather(t2, (2.55, .2, 13.2), (5.6, .2, 21.6), 1.12, vane(.50, .74, edge=-.06), bend=.05, shape=[(0, .9), (.4, .52), (1, .05)], n=5)
    m.mirror()
    m.locator('beak', 'body', (0, .2, -9))
    m.locator('tail_r', 'tailtip_r', (5.6, .2, 21.6))
    m.locator('tail_l', 'tailtip_l', (-5.6, .2, 21.6))
    m.locator('tip_r', 'tip_r', (20.5, .6, 3.4))
    m.locator('tip_l', 'tip_l', (-20.5, .6, 3.4))
    return m


def tsubame_clips():
    c = Moves('tsubame/flap', 8, 'loop')     # 打ち下ろしは速く、戻しは手首を畳んで
    c.s(0, wing=(6, 4, 52), wrist=(0, 0, 14), tip=(0, 0, 8)).s(2, 'in_sine', wing=(-4, 10, 8), wrist=(0, 8, 14), tip=(0, 4, 14))
    c.s(3.6, 'out_sine', wing=(-10, 6, -44), wrist=(0, 4, -10), tip=(0, 0, 10)).s(5.6, 'inout_sine', wing=(4, -18, -2), wrist=(0, -34, -26), tip=(0, -18, -14))
    c.s(8, 'inout_sine', wing=(6, 4, 52), wrist=(0, 0, 14), tip=(0, 0, 8))
    c.k(0, body_pos=(0, -.7, 0), body=(-3, 0, 0)).k(3.6, body_pos=(0, .9, 0), body=(4, 0, 0)).k(8, body_pos=(0, -.7, 0), body=(-3, 0, 0))
    g = Moves('tsubame/glide', 40, 'loop', (4, 4))
    for t in range(0, 41, 10):
        a = math.sin(t / 40 * 2 * math.pi)
        g.s(t, 'inout_sine', wing=(0, 2, 7 + 3 * a), wrist=(0, 0, -6 - 2 * a), tip=(0, 0, 7 + 3 * a))
        g.k(t, 'inout_sine', body=(0, 0, 9 * math.cos(t / 40 * 2 * math.pi)))
    d = Moves('tsubame/dive', 12, 'loop', (3, 3))
    for t in (0, 3, 6, 9, 12):
        a = math.sin(t / 12 * 4 * math.pi + .5)
        d.s(t, 'inout_sine', wing=(0, -34, 9 + 2 * a), wrist=(0, -40, -4 - 2 * a), tip=(0, -14, 2 + 3 * a), tail=(0, -7, 0))
    return [c, g, d]


# ================================================================ 3. 炎龍
def add(d):
    """tone をまとめて足す"""
    return L(lambda c: c.__setattr__('tone', c.tone + (d(c) if callable(d) else d)))


def enryuu():
    """炎の龍頭。社寺の彫り物の龍: 張った鼻、しわの寄る鼻筋、火炎の眉、後ろへ流れる鹿角、渦を彫った頬、火の鬣。"""
    m = Model('jutsu/enryuu', density=3, seed=31, max_size=1024)
    head = m.bone('head')
    jaw = m.bone('jaw', 'head', (0, -.4, -2.6))
    up = Form([(-30.0, 3.3, 2.9, 1.5, 1.9, .45), (-28.6, 3.6, 4.5, 3.1, 2.7, .42), (-26.0, 3.2, 4.6, 3.2, 2.8, .36), (-22.6, 2.2, 3.9, 2.3, 2.4, .32), (-18.0, 2.0, 4.6, 2.8, 2.6, .30),
               (-13.6, 2.1, 6.2, 4.3, 2.8, .26), (-9.0, 2.0, 7.4, 5.4, 3.2, .22), (-3.6, 1.3, 7.6, 5.5, 4.2, .14), (1.5, .3, 6.7, 5.7, 5.3, .02), (5.0, 0, 5.9, 5.9, 5.8, 0)])
    lo = Form([(-27.2, -1.9, 2.4, .8, 1.3, .45), (-25.2, -2.0, 3.5, 1.0, 2.1, .40), (-20.0, -2.1, 3.7, 1.0, 2.0, .32), (-14.0, -2.2, 4.9, 1.2, 2.3, .24), (-8.0, -2.1, 6.7, 1.4, 3.2, .16),
               (-2.5, -1.5, 7.0, 1.6, 4.0, .08), (3.0, -.9, 5.5, 1.6, 4.8, 0)])

    def skull(c):
        x, y, z = (c.P[..., i] for i in range(3))
        c.tone += .12 * smoothstep(3.0, 7.0, y) - .05 * smoothstep(.8, -1.4, y)
        k = smoothstep(-9, -3, z)
        c.tone += scale_field(z, c.s, 2.7, 2.5, 5, .15, .05) * k
        nose = smoothstep(-25, -27.5, z)
        c.tone += .08 * nose
    sk = base(.60) + strokes(4, .10, .4) + L(skull)
    for i in range(4):          # 鼻筋のしわ
        z = -24.6 + i * 2.1
        sk = sk + groove([(0, 9, z - .9), (2.0, 5.2 - .1 * i, z - .2), (4.6 + .3 * i, 2.6, z + 1.6)], .30, .26, .18)
    sk = sk + groove([(0, 9, -16), (0, 9, -5)], .3, .15, .1, both=False) \
        + shade_at((5.9, 4.0, -13.4), 3.4, -.36) + groove([(0, 6, -30.4), (0, .6, -30.4)], .3, .30, .16, both=False) + groove([(.6, 4.6, -30.4), (2.4, 3.4, -30.4), (3.4, 1.0, -29.6)], .30, .28, .2) + groove([(.6, 3.0, -30.4), (1.7, 2.0, -30.4), (2.0, .6, -30)], .26, .26, .16) \
        + groove([(3.3, 1.0, -29), (4.7, .5, -25), (4.2, .2, -20), (6.0, .2, -13), (7.6, .4, -7), (7.2, 2.0, -3)], .34, .28, .14) \
        + groove(spiral((7.6, 1.6, -7.2), 2.5, 1.25, start=2.6), .26, .28, .18) + planes(.12)
    up.loft(head, sk, segs=14, density=4, caps=(True, False), name='skull')
    jm = base(.56) + strokes(4, .10, .5) + add(lambda c: scale_field(c.P[..., 2], c.s, 2.7, 2.5, 6, .14, .04) * smoothstep(-9, -3, c.P[..., 2])) \
        + groove([(3.2, -2.4, -26), (4.4, -2.6, -19), (5.8, -2.8, -12), (7.2, -2.4, -5)], .30, .24, .14) \
        + groove(spiral((7.1, -2.6, -4.6), 2.2, 1.2, start=.4), .26, .28, .18) + shade_at((0, -8, -12), 7, -.12) + planes(.14)
    lo.loft(jaw, jm, segs=12, density=4, caps=(True, False), name='jaw')
    # 口の中
    hot = ember_mouth((-28, -9))
    head.surface([[up.at(z, a, .06) for a in (62, 36, 0, -36, -62)] for z in (-28.6, -24, -18, -12, -5)], hot, two_sided=True, occlude=False, density=2, name='palate')
    jaw.surface([[lo.at(z, a, .06) for a in (116, 146, 180, 214, 244)] for z in (-26.4, -22, -16, -10, -3)], hot, two_sided=True, occlude=False, density=2, name='bed')
    head.surface([[(-5.4, 1.6, -3.6), (5.4, 1.6, -3.6)], [(-3.8, -3.8, -3.6), (3.8, -3.8, -3.6)]], core(.98), two_sided=True, occlude=False, density=1, name='throat')
    tg = m.bone('tongue', 'jaw', (0, -1.4, -10))
    tm = base(.86) + add(lambda c: -.22 * (np.abs(c.U * 2 - 1) < .16) + .06 * (1 - c.V))
    tg.surface([[(-w, y + .25, z), (0, y - .25, z), (w, y + .25, z)] for z, y, w in ((-10, -1.0, 2.0), (-14, -.6, 2.3), (-18, -.7, 2.1), (-22, -1.1, 1.8), (-25.4, -.6, 1.2), (-27.6, .8, .5), (-28.0, 1.8, .05))], tm, two_sided=True, density=3, name='tongue')

    S = m.bone('side_r', 'head', (0, 0, 0))
    J = m.bone('jside_r', 'jaw', (0, -.4, -2.6))
    ivory = base(.94) + add(lambda c: -.25 * (1 - smoothstep(0, .3, c.V)))
    # 牙
    S.horn([(3.5, .4, -27.0), (4.3, -2.6, -27.6), (4.3, -5.4, -25.6)], 1.0, ivory, segs=6, density=4)
    S.horn([(4.3, .2, -16.0), (5.2, -1.8, -16.4), (5.2, -3.8, -15.0)], .75, ivory, segs=5, density=3)
    J.horn([(3.0, -2.2, -25.0), (3.7, .4, -25.8), (3.9, 3.2, -24.6)], .85, ivory, segs=6, density=4)
    for z, l in ((-23.6, 1.7), (-21.8, 1.5), (-20.0, 1.7), (-18.2, 1.5)):
        x = up.at(z, 72)[0]
        S.horn([(x, .3, z), (x + .2, -.7, z - .1), (x + .1, -.1 - l, z + .4)], .46, ivory, segs=4, density=3)
    for z, l in ((-22.8, 1.5), (-20.9, 1.6), (-18.9, 1.5), (-16.9, 1.6), (-14.6, 1.3)):
        x = lo.at(z, 112)[0] - .1
        J.horn([(x, -1.8, z), (x + .15, -.7, z), (x + .1, -.7 + l, z + .3)], .42, ivory, segs=4, density=3)
    for x in (.8, 2.2):
        S.horn([(x, .9, -29.3), (x, -.2, -29.7), (x, -1.4, -29.3)], .48, ivory, segs=4, density=3)
    # 上唇: 波打つめくれ
    lipm = base(.62) + strokes(3, .08, .9) + add(lambda c: .14 * (c.V < .3) - .16 * (c.V > .75)) + planes(.1)
    zs = np.linspace(-29.2, -8, 12)
    top = [up.at(z, 90, .25) for z in zs]
    bot = [up.at(z, 66, .85) + V(.25, -.55 - .75 * abs(math.sin(i * 1.05 + .4)), 0) for i, z in enumerate(zs)]
    S.surface([top, [(a + b) / 2 + V(.45, .1, 0) for a, b in zip(top, bot)], bot], lipm, two_sided=True, smooth=False, density=3, name='lip')
    # 鼻: 小鼻のふくらみと、鼻先の巻き
    nm = base(.60) + planes(.16) + add(lambda c: .12 * (1 - c.V))
    dome(S, (3.6, 4.4, -28.0), (.75, .35, -.45), 1.7, 1.7, nm + shade_at((4.1, 4.2, -29.3), 1.1, -.75), bulge=1.35, density=4, name='ala')
    S.tube([(2.2, 6.4, -26.6), (3.4, 7.5, -25.2), (4.9, 7.2, -23.4), (5.2, 5.9, -22.8), (4.4, 5.5, -23.6)], [.4, .95, .85, .6, .2], nm, segs=5, n=8, smooth=False, density=3)
    dome(head, (0, 6.4, -28.2), (0, .8, -.55), 1.8, 1.5, nm, bulge=.9, density=4, name='nosetip')
    # 目
    ec = up.at(-13.2, 121, .1)
    en = norm(up.n(-13.2, 121) + V(.15, -.18, -.42))
    dome(S, ec, en, 2.35, 1.85, base(.22), bulge=.7, roll=-20, seg=3, density=3, name='socket')
    dome(S, ec + en * .45, en, 2.15, 1.45, eye_mat(iris=.55, pupil=.24, look=(.26, .10), lid=.34), bulge=.8, roll=-20, seg=4, density=6, name='eye')
    lidm = base(.66) + planes(.2)
    S.tube([ec + V(-.7, .5, -3.0), ec + V(.7, 1.15, -1.0), ec + V(1.25, 1.75, 1.0), ec + V(.8, 1.4, 3.2)], [.3, .95, .9, .15], lidm, segs=5, n=6, smooth=False, density=3)
    S.tube([ec + V(-.7, -.9, -2.4), ec + V(.7, -1.75, -.3), ec + V(1.1, -1.0, 2.3)], [.12, .62, .12], lidm, segs=5, n=5, smooth=False, density=3)
    # 眉: 火炎の房が後ろへ巻き上がる
    brow = base(.66) + strokes(4, .16, 1.0) + add(lambda c: .22 * c.V) + planes(.16)
    S.tube([(1.9, 6.0, -17.6), (4.4, 7.7, -14.8), (7.4, 8.6, -11.0), (10.2, 9.8, -7.4), (12.4, 12.6, -4.8)], [.7, 1.9, 1.75, 1.05, .04], brow, segs=6, n=10, smooth=False, squash=.75, density=3)
    S.tube([(4.4, 6.9, -13.8), (8.2, 6.9, -10.4), (11.6, 7.2, -6.6), (14.2, 9.0, -3.8)], [.7, 1.35, .85, .04], brow, segs=5, n=8, smooth=False, density=3)
    S.tube([(1.6, 6.6, -16.8), (2.9, 9.4, -14.6), (3.3, 10.4, -11.6), (2.6, 9.6, -9.8)], [.5, 1.1, .8, .05], brow, segs=5, n=7, smooth=False, density=3)
    # 鹿角
    def hornp(c):
        t = c.V
        c.tone += .26 * t + .06 * np.sin(c.Y * 2.1 + np.sin(c.X * 1.7) * 1.2) - .20 * (1 - smoothstep(0, .10, t))
    am = base(.52) + strokes(5, .13, 1.1) + L(hornp) + planes(.14)
    an = [(3.4, 6.2, -5.6), (5.0, 10.0, -1.6), (7.2, 12.8, 4.2), (9.4, 14.6, 10.4), (10.4, 18.0, 16.0), (9.8, 22.0, 19.4)]
    S.tube(an, [1.75, 1.5, 1.3, 1.05, .70, .04], am, segs=6, n=15, smooth=False, density=3, name='antler')
    S.tube([(4.6, 9.2, -2.4), (5.2, 12.8, -3.6), (6.8, 16.2, -3.0), (7.2, 18.6, -.8)], [1.1, .85, .55, .04], am, segs=5, n=8, smooth=False, density=3, name='tine')
    S.tube([(7.8, 13.3, 5.8), (9.0, 16.8, 5.6), (11.4, 20.0, 7.4), (11.8, 22.4, 10.0)], [.95, .75, .48, .04], am, segs=5, n=8, smooth=False, density=3, name='tine')
    S.tube([(9.6, 15.2, 11.8), (12.6, 16.4, 13.8), (14.8, 18.6, 17.0)], [.75, .52, .04], am, segs=5, n=6, smooth=False, density=3, name='tine')
    S.torus((3.5, 6.6, -5.2), 1.75, .5, base(.42) + planes(.2), segs=8, ring=4, axis='y', smooth=False, density=3)
    # 耳
    eb = m.bone('ear_r', 'head', (6.8, 4.6, -3.0), dyn='ear')
    em = base(.52) + strokes(4, .12, .9) + add(lambda c: -.30 * (np.abs(c.U * 2 - 1) < .42) * smoothstep(0, .25, c.V) * (1 - c.V))
    eb.petal((6.6, 4.4, -3.2), (14.4, 6.0, 4.4), 4.6, em, normal=(.1, .55, -.8), curl=.8, cup=.9, n=5, shape=[(0, .45), (.4, 1), (.75, .62), (1, .02)], density=3)
    # 頬: 後ろへ開く角質の棘と火の房
    fl = flame_lick(.34, .62, .86)
    sp = base(.52) + strokes(4, .12, 1.0) + add(lambda c: .26 * c.V) + planes(.14)
    for a, b, r in (((7.2, 2.4, -5.0), (13.2, 3.4, 3.6), 1.25), ((7.2, -.4, -4.8), (13.4, -1.2, 4.2), 1.15), ((6.8, -3.0, -4.6), (11.8, -6.2, 3.4), 1.05)):
        a, b = V(a), V(b)
        (S if a[1] > -1 else J).tube([a, (a + b) / 2 + V(1.1, .5, -.4), b], [r, r * .72, .04], sp, segs=5, n=6, smooth=False, density=3, name='cheek')
    dy = dict(stiff=.24, damp=.80, grav=.02, drag=.62, limit=[34, 34, 30])

    def lock(name, p, q, w, sway, nrm, parent='head', d=dy, thick=.5):
        b = m.bone(name, parent, p, dyn=dict(d))
        tuft(b, p, q, w, fl, normal=nrm, sway=sway, curl=.6, n=6, thick=thick, density=3, name='mane')
        return b
    rows = ((-1.6, 1.0, 9.5, 3.3), (2.2, 1.0, 12.0, 3.6), (6.0, 1.0, 13.0, 3.4))
    for r, (z, _, ln, w) in enumerate(rows):
        for j, a in enumerate((158, 132, 106, 80)):
            if r == 0 and a == 80:
                continue
            p = up.at(min(z, 4.8), a, -.4) + V(0, 0, z - min(z, 4.8))
            n = up.n(min(z, 4.8), a)
            out = .62 - .10 * r + (.08 if j % 2 else 0)
            l = ln * (1 - .10 * abs(j - 1) + .06 * ((r + j) % 2))
            q = p + (n * out + V(0, .10, 1) * (1 - out * .35)) * l
            lock(f'mane{r}{j}_r', p, q, w, .9 if (r + j) % 2 else -.9, n + V(0, 0, -.6))
    for i in range(5):
        z = -4.6 + i * 3.1
        h = (6.5, 8.6, 9.6, 9.0, 7.6)[i]
        lock(f'crest_{i + 1}', (0, 5.6, z), (0, 5.6 + h * .78, z + h * .92), 3.4, .9 if i % 2 else -.9, (1, 0, 0), thick=0)
    # 顎ひげ
    bd = dict(dy, grav=.12)
    for i, (z, l) in enumerate(((-24.4, 6.4), (-20.4, 7.4), (-16.2, 6.4))):
        p = V(0, lo.at(z, 0)[1] + .3, z)
        lock(f'beard_{i + 1}', p, p + V(0, -l * .82, l * .80), 2.8, .8, (1, 0, 0), 'jaw', bd, 0)
    for i, (z, l) in enumerate(((-22.4, 5.0), (-17.0, 5.6), (-11.4, 5.8))):
        p = lo.at(z, 42, -.2)
        lock(f'beard{i}_r', p, p + V(l * .36, -l * .62, l * .86), 2.3, -.7, (.8, -.4, -.2), 'jaw', bd, .3)
    # 髭: 鼻の脇から長く流れる
    wp = [(4.4, 3.0, -27.4), (8.4, 1.4, -26.4), (12.2, 2.4, -21.4), (13.8, 5.0, -14.6), (14.6, 4.6, -7.0), (17.0, 2.0, .4), (18.4, 3.4, 8.6), (17.6, 6.4, 15.6)]
    P_ = bezier(wp, 28)
    wm = base(.70) + add(lambda c: .10 * c.V)
    prev = 'head'
    wd = dict(stiff=.20, damp=.84, grav=.03, drag=.70, limit=[30, 34, 30])
    for i in range(4):
        a, b = i * 7, i * 7 + 7
        prev = m.bone(f'whisker{i}_r', prev, P_[a], dyn=dict(wd, stiff=.34 - .06 * i)).name
        r0, r1 = .72 - .155 * i, .72 - .155 * (i + 1)
        m[prev].tube(P_[a:b + 1], [r0, max(r1, .04)], wm, segs=4, n=7, smooth=False, cap=False, density=2, name='whisker')
    both(m)
    m.locator('mouth', 'head', (0, -.6, -26))
    m.locator('throat', 'head', (0, -.6, -8))
    m.locator('nose', 'head', (0, 4.2, -30))
    m.locator('eye_r', 'head', ec + en)
    m.locator('eye_l', 'head', (ec + en) * V(-1, 1, 1))
    m.locator('horn_r', 'head', an[-1])
    m.locator('horn_l', 'head', V(an[-1]) * V(-1, 1, 1))
    return warp(m, *snout(-7, .78, 1.0, 1.14))


def ryuu_clips(d, open_=1.0):
    f = Moves(f'{d}/fly', 32, 'loop', (4, 4))
    f.wave('head', (3.2, 3.6, 2.6), 1).wave('jaw', (2.6, 0, 0), 2, .15, mid=(-9 * open_, 0, 0)).wave('tongue', (3, 0, 0), 2, .3)
    r = Moves(f'{d}/roar', 30, 'once', (2, 5))
    r.k(0, head=(0, 0, 0), jaw=(-6, 0, 0), head_pos=(0, 0, 0), tongue=(0, 0, 0))
    r.k(5, 'inout_sine', head=(-16, 0, 0), jaw=(0, 0, 0), head_pos=(0, -1.0, 4), tongue=(4, 0, 0))      # 息を吸い、顎を引く
    r.k(8, 'out_expo', head=(17, 0, 0), jaw=(-44 * open_, 0, 0), head_pos=(0, 1.5, -5), tongue=(-10, 0, 0))   # 一気に開く
    for i in range(9):
        t = 9.5 + i * 1.6
        s = 1 if i % 2 else -1
        r.k(t, 'inout_sine', head=(15 + s * 1.2 - i * .4, s * 3.2 * (1 - i / 14), s * 2.4), jaw=((-45 + s * 3) * open_, 0, 0), tongue=(-9 + s * 5, s * 4, 0), head_pos=(0, 1.3, -4.6 + s * .3))
    r.k(30, 'inout_sine', head=(0, 0, 0), jaw=(-8, 0, 0), head_pos=(0, 0, 0), tongue=(0, 0, 0))
    b = Moves(f'{d}/bite', 14, 'once', (1, 4))
    b.k(0, head=(0, 0, 0), jaw=(-10, 0, 0), head_pos=(0, 0, 0))
    b.k(3.5, 'out_cubic', head=(22, 0, 0), jaw=(-46 * open_, 0, 0), head_pos=(0, 2, 4)).k(5.5, 'inout_sine', head=(16, 0, 0), jaw=(-54 * open_, 0, 0), head_pos=(0, 1, -4))
    b.k(6.7, 'in_cubic', head=(-9, 0, 0), jaw=(1, 0, 0), head_pos=(0, -1, -7)).k(8, 'out_quad', head=(-11, 0, 5), jaw=(-4, 0, 0)).k(9.5, 'inout_sine', head=(-8, 0, -6), jaw=(0, 0, 0))
    b.k(11, 'inout_sine', head=(-5, 0, 3), jaw=(-2, 0, 0)).k(14, 'inout_sine', head=(0, 0, 0), jaw=(-9, 0, 0), head_pos=(0, 0, 0))
    return [f, r, b]


def ridge_skin(name, w=128, h=48, n=4, seed=3, lean=.42, sharp=1.0):
    """背の棘ひれ。1枚に n 本の後ろへ反る棘と、間をつなぐ膜"""
    def f(x, up, w, h):
        p = w / n
        t = up / h
        xx = (x - t * t * p * lean * 1.6) % p / p          # 棘は上ほど後ろへ
        ray = np.abs(xx - .5) * 2
        k = _h1(np.floor((x - t * t * p * lean * 1.6) / p) % n, seed)
        top = .80 + .20 * k
        body = ray < np.clip(1 - t / top, 0, 1) ** (.62 * sharp) * 1.02
        web = t < .34 * (1 - .35 * np.cos(xx * 2 * math.pi))
        tone = .44 + .34 * t + np.where(ray < .16, .16, 0) - .16 * smoothstep(.45, .95, ray) * (t < .5) + np.where(xx < .5, .05, -.04)
        tone += (pnoise(x, up, w, .3, .05, seed) - .5) * .16
        return tone, body | web
    return fin_skin(name, w, h, f)


def enryuu_skins():
    back_skin('jutsu/enryuu_se', 128, 128, pitch=16, width=17, seed=5, d=.24, keel=.10)
    belly_skin('jutsu/enryuu_hara', 64, 64, 4)
    ridge_skin('jutsu/enryuu_hire')


# ================================================================ 書き出しと下見
BEASTS = {
    'enja': (enja, enja_clips, enja_skins, 'fire'),
    'tsubame': (tsubame, tsubame_clips, None, 'fire'),
    'enryuu': (enryuu, lambda: ryuu_clips('enryuu'), enryuu_skins, 'fire'),
}


QUICK = False       # --quick: 連続写真を省く


def view(name, out, zoom=1.0):
    """回転台（上段=灰色の原画 下段=術の色）と、クリップごとの連続写真。頭だけの模型には胴の切れ端を継いで見る"""
    build, clips, _, ramp = BEASTS[name][:4]
    m = build()
    if name in STUB:
        st = m.bone('_stub', None, (0, 0, 0))
        k = np.array([[(6 * math.sin(a) * 1.0, -6 * math.cos(a) - .02 * z * z * .3, z) for a in np.linspace(0, 2 * math.pi, 13)] for z in np.linspace(.5, 26, 9)])
        st.surface(k[:, ::-1], base(.45) + scale3(3, 3), two_sided=True, smooth=False)
    m.finish()
    os.makedirs(out, exist_ok=True)
    me = fx_mesh(m, ramp)
    bg = (R.rgb(0x3A4250), R.rgb(0x20242C))
    lo, hi = R.bounds(me)
    c, r = (lo + hi) / 2, np.linalg.norm(hi - lo) / 2
    d = r / math.tan(math.radians(17)) * .72 / zoom
    raw = R.Mesh(m)
    ims = [R.render([(raw,)], R.Cam(y, p, d, c, 34), (640, 460), ground=False) for y, p in ((35, 12), (90, 4), (0, 6))]
    ims += [R.render([(me,)], R.Cam(y, p, d, c, 34), (640, 460), ground=False, bg=bg) for y, p in ((30, 14), (50, 55), (150, 20))]
    R.grid(ims, 3, f'{out}/{name}_turn.png')
    R.texture_view(m, f'{out}/{name}_tex.png', 2)
    R.grid([R.render([(me,)], R.Cam(y, p, d * .62, c + V(0, 0, -r * .25), 34), (960, 720), ground=False, bg=bg) for y, p in ((38, 6), (-8, 8))], 2, f'{out}/{name}_near.png')
    if QUICK:
        return
    for k in clips():
        js = k.clip()
        L = js.length
        n = 8
        ts = [L * i / (n if js.to_json()['loop'] == 'loop' else n - 1) for i in range(n)]
        me2, ps, _ = R._frames(me, js, ts)
        ims = [R.label(R.render([(me2, p)], R.Cam(60, 10, d * 1.15, c, 34), (440, 330), ground=False, bg=bg), f't={t:.1f}', fill=(230, 220, 200)) for t, p in zip(ts, ps)]
        R.grid(ims, 4, f'{out}/{name}_{k.path.split("/")[-1]}.png')
    print('view', name, out)


STUB = {'enja', 'enryuu', 'suiryuu'}


def main(a):
    global QUICK
    out = None
    if '--quick' in a:
        a.remove('--quick')
        QUICK = True
    if '--view' in a:
        i = a.index('--view')
        out = a[i + 1]
        a = a[:i] + a[i + 2:]
    for n in a or list(BEASTS):
        if out:
            view(n, out)
            continue
        build, clips, skins, _ = BEASTS[n]
        build().save()
        for c in clips():
            c.clip().save()
        if skins:
            skins()


if __name__ == '__main__':
    main(sys.argv[1:])
