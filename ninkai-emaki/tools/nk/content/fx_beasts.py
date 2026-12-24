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
from nk.paint import L, _h1, layer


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
    """炎の大蛇の頭。角も鬣もない、ひと目で蛇。平たく丸い三角の頭、横へ張る縦長の瞳、長い二本の牙、両側へ広がる頭巾と炎の眼の紋。"""
    m = Model('jutsu/enja', density=3, seed=11, max_size=1024)
    neck = m.bone('neck')
    head = m.bone('head', 'neck', (0, 0, 2.5))
    ring = [(math.cos(a), math.sin(a)) for a in np.linspace(-math.pi / 2, math.pi / 2, 7)]
    neck.lathe([(.05 + 4.9 * u, 2.5 + 4.9 * v) for u, v in ring[::-1]], base(.54) + scale3(2.4, 2.2), axis='z', center=(0, -.7, 0), segs=10, density=2, name='joint')
    jaw = m.bone('jaw', 'head', (0, -1.4, -3.0))
    up = Form([(-22.8, .2, 1.7, 1.0, .9, .10), (-21.8, .4, 3.3, 1.9, 1.5, .12), (-19.0, .6, 4.9, 2.6, 1.9, .12), (-15, .8, 6.4, 3.2, 2.1, .10), (-10.5, .9, 8.1, 3.8, 2.4, .08),
               (-6, .8, 9.3, 4.2, 2.8, .06), (-2, .5, 8.6, 4.6, 3.4, .04), (2, .1, 6.7, 5.3, 4.8, 0), (5.5, 0, 5.8, 5.9, 5.7, 0)])
    lo = Form([(-21.2, -2.0, 1.9, .6, .8, .10), (-18.5, -2.2, 3.3, .8, 1.3, .10), (-14, -2.4, 5.2, 1.0, 1.7, .08), (-8, -2.6, 8.0, 1.2, 2.3, .06), (-2.5, -2.3, 7.8, 1.4, 3.0, .03), (3, -1.5, 5.6, 1.4, 3.8, 0)])

    def skull(c):
        x, y, z = (c.P[..., i] for i in range(3))
        c.tone += .10 * smoothstep(1.8, 4.6, y) - .10 * smoothstep(.4, -1.6, y)
        c.tone += scale_field(z, c.s, 2.5, 2.4, 5, .17, .06) * smoothstep(-9, -4, z)
    sk = base(.52) + L(skull) + strokes(4, .06, .35) + shade_at((7.0, 1.6, -13.2), 2.6, -.24) + shade_at((2.6, 1.3, -21.8), .75, -.55) + shade_at((5.0, .8, -17.6), .85, -.40) \
        + groove([(3.2, -.2, -21), (5.4, -.4, -17), (7.6, -.4, -12), (9.4, 0, -6), (8.8, 1.4, -2)], .28, .24, .12) + planes(.10)
    up.loft(head, sk, segs=16, density=4, caps=(True, False), name='skull')
    jm = base(.58) + add(lambda c: -.10 * ((c.P[..., 2] * .42) % 1 < .22) * (np.abs(c.P[..., 0]) < 4.4)) + groove([(3.4, -2.6, -19), (5.6, -2.9, -13), (7.8, -3.0, -7)], .26, .18, .14) + planes(.10)
    lo.loft(jaw, jm, segs=14, density=3, caps=(True, False), name='jaw')
    hot = ember_mouth((-21, -6))
    head.surface([[up.at(z, a, .06) for a in (66, 40, 0, -40, -66)] for z in (-21.6, -18.5, -15, -10, -4)], hot, two_sided=True, occlude=False, density=2, name='palate')
    jaw.surface([[lo.at(z, a, .06) for a in (114, 145, 180, 215, 246)] for z in (-20.6, -17.5, -13, -8, -3)], hot, two_sided=True, occlude=False, density=2, name='bed')
    head.surface([[(-6.0, .6, -2.8), (6.0, .6, -2.8)], [(-4.2, -3.6, -2.8), (4.2, -3.6, -2.8)]], core(.98), two_sided=True, occlude=False, density=1, name='throat')
    dome(head, (0, .15, -22.6), (0, .12, -1), 1.75, .98, base(.62) + planes(.12), bulge=.9, seg=4, density=4, name='rostral')
    # 舌: 長い二股
    red = base(.80) + strokes(3, .1, .6)
    t1 = m.bone('tongue_1', 'jaw', (0, -1.5, -12), dyn=dict(stiff=.30, damp=.78, grav=.05, drag=.5, limit=[30, 40, 20]))
    t1.tube([(0, -1.4, -10), (0, -1.3, -16), (0, -1.5, -23.0)], [.85, .72, .56], red, segs=5, n=4, squash=.5, density=2)
    t2 = m.bone('tongue_2', 'tongue_1', (0, -1.5, -23.0), dyn=dict(stiff=.22, damp=.80, grav=.05, drag=.6, limit=[45, 50, 30]))
    t2.tube([(0, -1.5, -22.7), (0, -1.3, -27.0)], [.56, .5], red, segs=5, n=2, squash=.5, density=2)
    for s in (1, -1):
        t2.tube([(0, -1.3, -26.7), (s * 1.3, -.9, -29.8), (s * 3.6, .8, -33.6)], [.44, .34, .05], red, segs=4, n=4, squash=.6, density=2)

    S = m.bone('side_r', 'head', (0, 0, 0))
    J = m.bone('jside_r', 'jaw', (0, -1.4, -3.0))
    # 牙: 上あごの二本だけを長く。根元は歯ぐきの鞘
    ivory = base(.95) + add(lambda c: -.22 * (1 - smoothstep(0, .22, c.V)))
    S.horn([(3.7, .2, -18.8), (4.3, -3.6, -19.6), (4.4, -7.4, -18.4), (4.1, -10.2, -15.8)], 1.05, ivory, segs=6, n=5, density=4, name='fang')
    S.tube([(2.9, .5, -18.5), (4.0, -.9, -19.1), (4.25, -2.4, -19.3)], [1.2, 1.4, .95], base(.60) + planes(.1), segs=6, n=3, density=3, name='sheath')
    J.horn([(1.6, -1.8, -20.0), (1.9, -.6, -20.4), (1.9, .7, -19.9)], .34, ivory, segs=4, n=3, density=3)

    # 目: 頭の横へ張り出し、瞳は縦一文字
    ec = up.at(-13.0, 112, -.25)
    en = norm(V(1, .16, -.30))
    dome(S, ec, en, 2.5, 2.0, base(.24), bulge=.9, seg=3, density=3, name='socket')
    dome(S, ec + en * .55, en, 2.0, 1.55, eye_mat(iris=.98, pupil=.30, slit=True, white=.80), bulge=1.35, roll=-8, seg=5, density=6, name='eye')
    # 眼の上の盾鱗: 平たく、わずかに怒る
    shield = base(.66) + strokes(4, .06, .5) + planes(.14)
    S.tube([ec + V(-1.7, .5, -4.2), ec + V(.1, 1.0, -2.0), ec + V(.75, 1.5, .4), ec + V(.3, 1.7, 2.8), ec + V(-1.4, 1.5, 5.2)], [.3, 1.1, 1.3, 1.1, .3], shield, segs=6, n=8, squash=.55, up=(0, 1, 0), density=3, name='brow')

    # 唇板と、頭の盾鱗（低く重ねる）
    lip = base(.62) + add(lambda c: .10 * (1 - c.V)) + planes(.10)
    for i in range(6):
        z = -20.0 + i * 2.7
        plate(S, up.patch(z - 1.28, z + 1.28, 60, 84, .26, 1, 2), .5, lip, density=3)
        if i < 5:
            plate(J, lo.patch(z - .2, z + 2.2, 100, 120, .24, 1, 2), .45, base(.56) + planes(.1), density=3)
    crown = base(.62) + strokes(4, .06, .5) + planes(.10) + add(lambda c: np.where(np.minimum(np.minimum(c.U, 1 - c.U), np.minimum(c.V, 1 - c.V)) < .12, -.12, 0))
    plate(head, up.patch(-21.4, -18.6, 155, 205, .22, 1, 2, (.6, 1)), .4, crown, density=4)
    plate(head, up.patch(-13.2, -7.2, 160, 200, .26, 2, 4, (1.15, .62)), .45, crown, density=4)
    plate(S, up.patch(-18.2, -13.8, 146, 177, .24, 2, 2, (.8, 1.1)), .4, crown, density=4)
    plate(S, up.patch(-6.8, -1.6, 140, 177, .24, 2, 3, (1.0, .7)), .4, crown, density=4)
    head.surface([[up.at(-12.6, 180, .36), up.at(-12.6, 180, .36)], [up.at(-11.0, 186, .36), up.at(-11.0, 174, .36)], [up.at(-9.2, 183.5, .36), up.at(-9.2, 176.5, .36)], [up.at(-7.8, 180, .36), up.at(-7.8, 180, .36)]],
                 core(.95), smooth=False, occlude=False, density=3, name='mark')

    # 頭巾: 首の肋が左右へ開いた大きな団扇。縁は内（腹の側）へ巻き、両面に炎の眼の紋
    hd = m.bone('hood_r', 'neck', (4.4, .6, 5))
    zs = np.linspace(-1.5, 37, 14)
    wide = np.interp(zs, (-1.5, 1.5, 5, 9, 14, 20, 26, 32, 37), (.4, 7.0, 14.6, 19.2, 20.4, 17.4, 11.2, 4.4, .2))
    cz, cx, rx, rz = 13.0, 13.6, 5.6, 6.8

    def pos(z, w, t):
        k = w / 18
        return V(3.6 + w * t, .8 + 1.5 * math.sin(t * math.pi * .8) * k - 4.6 * t ** 2.2 * k, z + .6 * t)
    G = [[pos(z, w, j / 7) for j in range(8)] for z, w in zip(zs, wide)]

    def hoodp(c):
        x, y, z = (c.P[..., i] for i in range(3))
        w = np.interp(z, zs, wide)
        e = np.clip((x - 3.6) / np.maximum(w, .5), 0, 1)
        c.tone += scale_field(z, x + z * .12, 2.2, 2.0, 4, .10, .03) * smoothstep(1.0, .55, e) - .16 * smoothstep(.40, 0, e)
        rib = np.abs(((z + 2.6 * e) / 3.1) % 1 - .5) * 2
        c.tone += np.where(rib > .80, .12, 0) * smoothstep(.2, .5, e) + .14 * smoothstep(.86, .97, e)
        dx, dz = (x - cx) / rx, (z - cz) / rz
        d, th = np.hypot(dx, dz), np.arctan2(dz, dx)
        fl = 1.0 + .22 * np.maximum(0, np.sin(th * 7 + d * 2.4))        # 炎の輪郭
        c.tone = np.where(d < fl + .16, .20, c.tone)
        c.tone = np.where(d < fl, .74, c.tone)
        c.tone = np.where(d < .74, .30, c.tone)
        c.tone = np.where(d < .56, .84, c.tone)
        c.tone = np.where((np.abs(dx) < .15 * (1 - (dz / .56) ** 2)) & (d < .56), .10, c.tone)
    hd.surface(G, base(.50) + strokes(4, .06, .5) + L(hoodp), smooth=False, two_sided=True, density=3, name='hood')
    hd.tube([pos(z, w, 1.0) for z, w in zip(zs, wide)], [.2, .55, .6, .5, .15], base(.70) + planes(.1), segs=3, n=12, density=2, name='rim')
    both(m)
    m.locator('mouth', 'head', (0, -1.5, -21))
    m.locator('throat', 'head', (0, -1.5, -8))
    for sx, n in ((1, 'r'), (-1, 'l')):
        m.locator('eye_' + n, 'head', (ec + en * 1.8) * V(sx, 1, 1))
        m.locator('fang_' + n, 'head', (4.1 * sx, -10.2, -15.8))
    return m


def enja_clips():
    c = Moves('enja/slither', 24, 'loop')
    c.wave('head', (1.6, 3.2, 2.0), 1).wave('jaw', (1.5, 0, 0), 1, .2, mid=(-2.5, 0, 0))
    c.wave('hood_r', (0, 3, 5), 1, .1, mid=(0, 0, -10)).wave('hood_l', (0, 3, -5), 1, .1, mid=(0, 0, 10))
    # 舌: 1周に1度、素早く出し入れして震わせる
    c.k(0, tongue_1_pos=(0, 0, 15)).k(6, tongue_1_pos=(0, 0, 15)).k(8, 'out_cubic', tongue_1_pos=(0, 0, 0)).k(14, tongue_1_pos=(0, 0, .5)).k(16.5, 'in_cubic', tongue_1_pos=(0, 0, 15)).k(24, tongue_1_pos=(0, 0, 15))
    c.k(0, tongue_1=(0, 0, 0)).k(8, tongue_1=(6, 0, 0)).k(9.5, tongue_1=(-10, 0, 0)).k(11, tongue_1=(10, 0, 0)).k(12.5, tongue_1=(-8, 0, 0)).k(14, tongue_1=(5, 0, 0)).k(17, tongue_1=(0, 0, 0)).k(24, tongue_1=(0, 0, 0))
    b = Moves('enja/bite', 16, 'once', (1, 4))
    b.k(0, head=(0, 0, 0), head_pos=(0, 0, 0), jaw=(-3, 0, 0), hood_r=(0, 0, 0), hood_l=(0, 0, 0), tongue_1_pos=(0, 0, 15))
    b.k(4, 'out_cubic', head=(24, 0, 0), head_pos=(0, 2, 5), jaw=(-52, 0, 0), hood_r=(0, 0, 6), hood_l=(0, 0, -6))
    b.k(5.5, 'out_sine', head=(27, 0, 0), head_pos=(0, 2.4, 6), jaw=(-68, 0, 0), hood_r=(0, 0, 9), hood_l=(0, 0, -9))
    b.k(7.5, 'in_cubic', head=(4, 0, 0), head_pos=(0, 0, -6), jaw=(-74, 0, 0))
    b.k(8.5, 'in_quad', head=(-10, 0, 0), head_pos=(0, -1, -7), jaw=(1, 0, 0), hood_r=(0, -10, -26), hood_l=(0, 10, 26))
    b.k(10, 'out_quad', head=(-13, 0, 4), head_pos=(0, -1, -6), jaw=(-3, 0, 0)).k(12, head=(-9, 0, -4), head_pos=(0, -.5, -4), jaw=(0, 0, 0))
    b.k(16, 'inout_sine', head=(0, 0, 0), head_pos=(0, 0, 0), jaw=(-3, 0, 0), hood_r=(0, 0, -10), hood_l=(0, 0, 10), tongue_1_pos=(0, 0, 15))
    h = Moves('enja/hiss', 20, 'loop')     # 口を開けたまま威嚇（絡みついて締める間に）
    h.wave('head', (1.2, 2.5, 1.5), 1, mid=(10, 0, 0)).wave('jaw', (3, 0, 0), 2, mid=(-50, 0, 0))
    h.wave('hood_r', (0, 1, 3), 2, mid=(0, 0, 6)).wave('hood_l', (0, 1, -3), 2, mid=(0, 0, -6)).wave('tongue_1', (9, 5, 0), 3)
    # 鎌首（FxSerpent#rear(1, 太さ×9) と組で使う）: 首は立ち、顔だけ前を向く
    k = Moves('enja/kamakubi', 40, 'loop', (5, 5))
    k.wave('head', (2.5, 6, 2), 1, mid=(-68, 0, 0)).wave('jaw', (1.5, 0, 0), 2, mid=(-3, 0, 0)).wave('hood_r', (0, 2, 3), 2, .1, mid=(0, 0, 9)).wave('hood_l', (0, 2, -3), 2, .1, mid=(0, 0, -9))
    for i, (t, z) in enumerate(((0, 15), (4, 15), (6, 0), (12, .5), (14.5, 15), (24, 15), (26, 0), (30, .5), (32, 15), (40, 15))):
        k.k(t, 'out_cubic' if z == 0 else 'smooth', tongue_1_pos=(0, 0, z))
    for t, a in ((0, 0), (6, 6), (7.5, -10), (9, 10), (10.5, -8), (12, 5), (15, 0), (26, 6), (27.5, -10), (29, 9), (31, 0), (40, 0)):
        k.k(t, tongue_1=(a, 0, 0))
    i = Moves('enja/ikaku', 24, 'loop', (4, 5))    # 鎌首のまま大口を開けて脅す
    i.wave('head', (2, 4, 2.5), 1, mid=(-54, 0, 0)).wave('jaw', (3.5, 0, 0), 3, mid=(-58, 0, 0)).wave('hood_r', (0, 1, 2.5), 3, mid=(0, 0, 13)).wave('hood_l', (0, 1, -2.5), 3, mid=(0, 0, -13)).wave('tongue_1', (9, 5, 0), 4)
    return [c, b, h, k, i]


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
    S.horn([(3.5, .4, -27.0), (4.3, -2.6, -27.6), (4.3, -5.4, -25.6)], 1.0, ivory, segs=6, n=5, density=4)
    S.horn([(4.3, .2, -16.0), (5.2, -1.8, -16.4), (5.2, -3.8, -15.0)], .75, ivory, segs=5, n=3, density=3)
    J.horn([(3.0, -2.2, -25.0), (3.7, .4, -25.8), (3.9, 3.2, -24.6)], .85, ivory, segs=6, n=5, density=4)
    for z, l in ((-23.6, 1.7), (-21.8, 1.5), (-20.0, 1.7), (-18.2, 1.5)):
        x = up.at(z, 72)[0]
        S.horn([(x, .3, z), (x + .2, -.7, z - .1), (x + .1, -.1 - l, z + .4)], .46, ivory, segs=4, n=3, density=3)
    for z, l in ((-22.8, 1.5), (-20.9, 1.6), (-18.9, 1.5), (-16.9, 1.6), (-14.6, 1.3)):
        x = lo.at(z, 112)[0] - .1
        J.horn([(x, -1.8, z), (x + .15, -.7, z), (x + .1, -.7 + l, z + .3)], .42, ivory, segs=4, n=3, density=3)
    for x in (.8, 2.2):
        S.horn([(x, .9, -29.3), (x, -.2, -29.7), (x, -1.4, -29.3)], .48, ivory, segs=4, n=3, density=3)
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


# ================================================================ 4. 水龍
def suiryuu():
    """水の龍頭。炎龍と逆に、長く滑らかな口吻、水かきのひれ冠、珊瑚の角、長く流れる髭。角張りや火の房は使わない。"""
    m = Model('jutsu/suiryuu', density=3, seed=41, max_size=1024)
    head = m.bone('head')
    jaw = m.bone('jaw', 'head', (0, -.6, -2.6))
    up = Form([(-30.6, 2.5, 1.7, 1.0, 1.1, .16), (-29.0, 2.7, 3.1, 2.5, 2.0, .14), (-26.4, 2.3, 3.5, 2.5, 2.1, .12), (-22, 1.5, 3.2, 1.9, 1.9, .10), (-17, 1.4, 3.8, 2.4, 2.1, .08),
               (-12, 1.8, 5.3, 4.0, 2.5, .06), (-7, 1.8, 6.5, 5.0, 3.2, .04), (-2, 1.1, 6.7, 5.4, 4.4, .02), (2, .3, 6.2, 5.7, 5.4, 0), (5, 0, 5.9, 5.9, 5.8, 0)])
    lo = Form([(-28.2, -1.2, 1.9, .7, 1.1, .16), (-25.6, -1.5, 2.8, .9, 1.7, .10), (-20, -1.7, 3.0, .9, 1.7, .10), (-13, -1.8, 4.6, 1.2, 2.2, .06), (-7, -1.8, 6.1, 1.4, 3.2, .04), (-2, -1.4, 6.4, 1.5, 4.2, .02), (3, -.8, 5.4, 1.6, 4.9, 0)])

    def skin(c):
        x, y, z = (c.P[..., i] for i in range(3))
        c.tone += .10 * smoothstep(1.5, 6.5, y) + scale_field(z, c.s, 3.2, 3.0, 5, .12, .04) * smoothstep(-6, -1, z)
    sk = base(.52) + current(7, .09, .20) + L(skin)
    sk = sk + groove([(2.6, 3.6, -28.6), (3.4, 2.4, -24), (3.6, 2.2, -19), (4.8, 2.6, -14), (6.3, 1.4, -9), (6.8, .6, -3)], .34, .22, .22) \
        + groove([(1.4, 4.6, -26), (1.6, 3.6, -20), (2.6, 4.6, -14), (3.4, 6.2, -8), (3.0, 6.4, -2)], .30, .14, .20) \
        + groove(spiral((6.6, 1.0, -5.6), 2.4, 1.3, start=2.6), .26, .24, .22) + shade_at((4.8, 3.4, -12.4), 2.6, -.26) \
        + shade_at((2.7, 3.4, -28.8), .8, -.5) + planes(.08)
    up.loft(head, sk, segs=14, density=4, caps=(True, False), name='skull')
    jm = base(.64) + current(5, .07, .2) + groove([(2.6, -2.0, -26), (3.0, -2.2, -19), (4.6, -2.6, -12), (6.2, -2.4, -5)], .30, .2, .16) + planes(.08)
    lo.loft(jaw, jm, segs=12, density=4, caps=(True, False), name='jaw')
    pearl = ember_mouth((-28, -8), lo=.55, hi=.94)
    head.surface([[up.at(z, a, .06) for a in (62, 36, 0, -36, -62)] for z in (-28.6, -24, -18, -12, -5)], pearl, two_sided=True, occlude=False, density=2)
    jaw.surface([[lo.at(z, a, .06) for a in (116, 146, 180, 214, 244)] for z in (-27.0, -22, -16, -10, -3)], pearl, two_sided=True, occlude=False, density=2)
    head.surface([[(-5.2, 1.4, -3.6), (5.2, 1.4, -3.6)], [(-3.8, -3.8, -3.6), (3.8, -3.8, -3.6)]], core(.94), two_sided=True, occlude=False, density=1)
    tg = m.bone('tongue', 'jaw', (0, -1.4, -10))
    tg.surface([[(-w, y + .2, z), (0, y - .2, z), (w, y + .2, z)] for z, y, w in ((-10, -1.0, 1.7), (-15, -.7, 1.8), (-20, -.8, 1.6), (-24.6, -.5, 1.0), (-27.2, .7, .05))], base(.84) + add(lambda c: -.2 * (np.abs(c.U * 2 - 1) < .16)), two_sided=True, density=3)

    S = m.bone('side_r', 'head', (0, 0, 0))
    J = m.bone('jside_r', 'jaw', (0, -.6, -2.6))
    ivory = base(.97) + add(lambda c: -.2 * (1 - smoothstep(0, .2, c.V)))
    S.horn([(2.6, .9, -28.2), (3.2, -1.2, -28.8), (3.0, -3.3, -27.6)], .62, ivory, segs=5, n=3, density=4)
    J.horn([(2.2, -1.2, -26.2), (2.8, .6, -26.9), (2.8, 2.4, -26.2)], .50, ivory, segs=5, n=3, density=4)
    for i in range(7):
        z = -25.6 + i * 1.9
        x = up.at(z, 70)[0]
        S.horn([(x, .1, z), (x + .15, -.5, z - .1), (x, -1.3 - .2 * (i % 2), z + .3)], .30, ivory, segs=4, n=3, density=3)
        if i < 6:
            x = lo.at(z + 1, 110)[0] - .1
            J.horn([(x, -1.4, z + 1), (x + .1, -.7, z + .9), (x, .1, z + 1.2)], .28, ivory, segs=4, n=3, density=3)
    lipm = base(.68) + strokes(3, .06, .5) + add(lambda c: .10 * (c.V < .35))
    zs = np.linspace(-29.6, -7, 11)
    top = [up.at(z, 92, .16) for z in zs]
    bot = [up.at(z, 68, .45) + V(.1, -.55, 0) for z in zs]
    S.surface([top, [(a + b) / 2 + V(.30, 0, 0) for a, b in zip(top, bot)], bot], lipm, two_sided=True, smooth=False, density=3)
    # 鼻: 渦を巻く小波
    nm = base(.66) + planes(.10)
    S.tube([(1.2, 4.8, -29.2), (2.6, 5.5, -28.0), (3.5, 5.0, -26.6), (3.4, 3.9, -26.4), (2.8, 3.8, -27.2)], [.35, .75, .62, .45, .12], nm, segs=6, n=8, density=3)
    # 眉から後ろへ流れる一筋の波
    bm = base(.70) + strokes(3, .10, .5) + add(lambda c: .12 * c.V)
    S.tube([(1.8, 4.2, -19.0), (3.9, 6.0, -15.0), (6.2, 7.0, -10.4), (8.0, 7.4, -5.4), (9.6, 9.2, -.6), (11.6, 9.6, 3.4)], [.25, .95, 1.15, .95, .60, .04], bm, segs=6, n=12, squash=.7, density=3)
    # 目: 大きく切れ長、静かに光る
    ec = up.at(-12.2, 118, .1)
    en = norm(up.n(-12.2, 118) + V(.12, -.16, -.34))
    dome(S, ec, en, 2.7, 1.9, base(.26), bulge=.6, roll=-16, seg=3, density=3)
    dome(S, ec + en * .4, en, 2.25, 1.45, eye_mat(iris=.50, pupil=.30, slit=True, look=(.10, .05), lid=.20), bulge=.8, roll=-16, seg=4, density=6, name='eye')
    S.tube([ec + V(-.7, .2, -3.2), ec + V(.6, 1.1, -1.0), ec + V(1.1, 1.6, 1.2), ec + V(.5, 1.2, 3.8)], [.12, .55, .55, .06], bm, segs=5, n=6, density=3)
    S.tube([ec + V(-.6, -.9, -2.6), ec + V(.6, -1.7, -.3), ec + V(.8, -.8, 2.8)], [.08, .4, .08], bm, segs=5, n=5, density=3)

    # 珊瑚の角: 太さの変わらない枝、こぶ、丸い先
    def coral(c):
        c.tone += .24 * smoothstep(.2, 1, c.V) - .16 * (1 - smoothstep(0, .12, c.V))
        q = _h1(np.floor(c.X * 1.1) * 13.7 + np.floor(c.Y * 1.1), c.seed)
        c.tone += np.where(q > .82, -.20, np.where(q < .14, .16, 0))
    cm = base(.58) + L(coral) + planes(.06)

    def branch(pts, r0, r1, **k):
        n = k.pop('n', len(pts) * 2)
        rr = [r0 + (r1 - r0) * t + .10 * math.sin(t * 17) for t in np.linspace(0, 1, len(pts) + 1)][:-1]
        end = V(pts[-1])
        S.tube(pts, rr + [], cm, segs=5, n=n, density=3, name='coral')
        dome(S, end - norm(end - V(pts[-2])) * .1, end - V(pts[-2]), rr[-1] * 1.35, rr[-1] * 1.35, core(.80), bulge=rr[-1] * 1.4, seg=3, density=3, up=(1, 0, .2), name='bud')
        S.elems[-1].two_sided = True
    branch([(3.0, 5.6, -5.0), (4.6, 9.2, -2.2), (5.4, 12.4, 1.8), (7.0, 15.0, 6.4), (7.6, 18.6, 10.4)], 1.25, .62, n=10)
    branch([(4.7, 9.4, -2.0), (7.4, 11.4, -2.6), (9.4, 14.2, -1.4)], .85, .55, n=5)
    branch([(5.5, 12.6, 2.0), (4.0, 15.6, 1.6), (4.2, 18.4, 3.2)], .75, .50, n=5)
    branch([(6.9, 14.8, 6.0), (10.0, 16.0, 8.4), (11.6, 18.4, 11.4)], .75, .50, n=5)
    branch([(7.3, 17.0, 8.6), (5.4, 19.4, 10.2)], .60, .45, n=3)
    branch([(10.2, 16.2, 8.8), (12.8, 15.6, 11.2)], .55, .42, n=3)
    S.torus((3.1, 5.9, -4.8), 1.35, .45, base(.44), segs=8, ring=4, axis='y', density=3)

    # ひれ冠（耳・頬・顎）: 筋と膜
    fy = dict(stiff=.30, damp=.78, grav=0, drag=.5, limit=[26, 30, 26])

    def fan(b, center, a0, a1, n, ln, spread=(1, 0, 0), root=1.6, back=(0, 0, 1), up=(0, 1, 0), peak=.45, lean=.35, bow=(0, 0, 0), sag=.17):
        ro, ti = [], []
        for i in range(n):
            t = i / (n - 1)
            a = math.radians(a0 + (a1 - a0) * t)
            d = V(back) * math.cos(a) + V(up) * math.sin(a) + V(spread) * lean
            l = ln * (1 - .55 * abs(t - peak) ** 1.3 / max(peak, 1 - peak) ** 1.3)
            p = V(center) + V(up) * (math.sin(a) * root) + V(back) * (math.cos(a) * root * .3)
            ro.append(p)
            ti.append(p + norm(d) * l)
        webfin(b, ro, ti, lambda k: webfin_mat(k), sag=sag, bow=bow, density=3, name='fin')
    ear = m.bone('ear_r', 'head', (6.2, 3.0, -2.6), dyn=dict(fy))
    fan(ear, (6.0, 3.0, -2.8), 68, -28, 7, 15.5, lean=.62, root=3.0, bow=(1.4, .3, 0), peak=.36)
    gill = m.bone('gill_r', 'jaw', (6.0, -2.4, -3.4), dyn=dict(fy))
    fan(gill, (5.8, -2.6, -3.6), 8, -62, 5, 10.5, lean=.50, root=1.9, bow=(1.0, 0, 0), peak=.30)
    for i, (z, h, l) in enumerate(((-11.0, 6.0, 7.0), (-4.6, 8.4, 9.6), (1.8, 8.6, 10.4))):
        cb = m.bone(f'crest_{i + 1}', 'head', (0, 5.2, z + 2.6), dyn=dict(fy, limit=[16, 26, 22]))
        n = 5
        ro = [(0, up.at(min(z + 5.6 * t, 4.9), 180)[1] - .5, z + 5.6 * t) for t in np.linspace(0, 1, n)]
        ti = [V(p) + V(0, h * (1 - .35 * t), l * (.55 + .45 * t)) for p, t in zip(ro, np.linspace(0, 1, n))]
        webfin(cb, ro, ti, lambda k: webfin_mat(k), sag=.20, bow=(.7 * (-1) ** i, 0, 0), density=3, name='crest')
    bf = m.bone('beard', 'jaw', (0, -3.4, -20), dyn=dict(fy, grav=.05))
    ro = [(0, lo.at(z, 0)[1] + .4, z) for z in np.linspace(-26, -14, 6)]
    webfin(bf, ro, [V(p) + V(0, -3.0 - 2.4 * t, 3.4 + 3.6 * t) for p, t in zip(ro, np.linspace(0, 1, 6))], lambda k: webfin_mat(k), sag=.24, density=3)

    # 後ろ頭から流れる水の房（長くゆるいS字）
    st = flame_lick(.44, .56, .78, .10)
    sy = dict(stiff=.20, damp=.82, grav=.02, drag=.66, limit=[34, 34, 26])
    for i, (a, l, w) in enumerate(((152, 13, 2.8), (118, 16, 3.0), (84, 13, 2.7), (50, 11, 2.4))):
        p, n = up.at(3.4, a, -.3), up.n(3.4, a)
        b = m.bone(f'stream{i}_r', 'head', p, dyn=dict(sy))
        tuft(b, p, p + n * l * .40 + V(0, .1 * l, l * .92), w, st, normal=n + V(0, 0, -.4), sway=1.6 * (-1) ** i, curl=1.2, n=8, thick=.45, density=3, name='stream')

    # 髭2対
    def whisk(tag, pts, r0, segs):
        P_ = bezier(pts, segs * 7)
        prev = 'head'
        for i in range(segs):
            prev = m.bone(f'{tag}{i}_r', prev, P_[i * 7], dyn=dict(stiff=.34 - .05 * i, damp=.84, grav=.02, drag=.72, limit=[32, 34, 30])).name
            f = r0 / segs
            m[prev].tube(P_[i * 7:i * 7 + 8], [r0 - f * i, max(r0 - f * (i + 1), .04)], base(.74) + add(lambda c: .08 * c.V), segs=4, n=7, cap=False, density=2, name='whisker')
    whisk('whisker', [(3.2, 2.8, -28.0), (7.6, 1.2, -29.0), (11.6, 0, -24.6), (13.0, 2.6, -17), (13.4, 5.6, -8), (17.4, 5.4, 1.0), (20.4, 2.4, 11.0), (19.4, 3.6, 21.0), (16.4, 7.6, 28.0)], .66, 5)
    whisk('barbel', [(2.4, -2.6, -25.6), (4.8, -5.4, -25.6), (7.0, -7.0, -20.6), (7.6, -6.6, -13.4), (9.2, -8.0, -6.4)], .42, 2)
    both(m)
    m.locator('mouth', 'head', (0, -.6, -26))
    m.locator('throat', 'head', (0, -.6, -8))
    m.locator('nose', 'head', (0, 3.4, -31))
    for sx, n in ((1, 'r'), (-1, 'l')):
        m.locator('eye_' + n, 'head', (ec + en) * V(sx, 1, 1))
        m.locator('horn_' + n, 'head', (7.6 * sx, 18.6, 10.4))
    return m


def suiryuu_o():
    """水龍の尾びれ。原点が付け根で +Z へ広がる。鯉と金魚の尾: 上下二葉に、左右の小びれ。"""
    m = Model('jutsu/suiryuu_o', density=3, seed=43, max_size=512)
    b = m.bone('tail')
    b.tube([(0, 0, -7), (0, 0, 0), (0, 0, 8)], [2.6, 2.3, 1.2], base(.54) + scale3(2.4, 2.2), segs=8, n=4, cap=False, density=3)
    fy = dict(stiff=.26, damp=.80, grav=0, drag=.6, limit=[24, 34, 24])
    for sg, name in ((1, 'upper'), (-1, 'lower')):
        f1 = m.bone(name, 'tail', (0, sg * .8, 2), dyn=dict(fy))
        f2 = m.bone(name + '_tip', name, (0, sg * 9.0, 14), dyn=dict(fy, stiff=.18, limit=[34, 44, 30]))
        n = 7
        ang = [math.radians(a) for a in np.linspace(80, 6, n)]
        ln = [15, 22, 27, 27, 23, 19, 15.5]
        ro = [V(0, sg * (.4 + 1.6 * math.sin(a)), -3.0 + 7 * (1 - math.sin(a))) for a in ang]
        ti = [r + V(1.2 * sg * math.sin(i * 1.3), sg * math.sin(a) * l * .78, math.cos(a) * l * .9 + l * .32) for i, (r, a, l) in enumerate(zip(ro, ang, ln))]
        mid = [r + (t - r) * .56 for r, t in zip(ro, ti)]
        g1 = webfin_mat(n, .40, .56, line=.20)
        webfin(f1, ro, mid, L(lambda c, g=g1: (g.fns[0](c), c.__setattr__('tone', np.where(c.V > .9, c.tone - .16, c.tone)))), sag=0, density=3, rows=4, name='fin')
        # 先半分は別の骨で遅れて揺れる
        webfin(f2, mid, ti, webfin_mat(n, .56, .80, line=.18), sag=.26, density=3, rows=5, bow=(.9 * sg, 0, 0), name='fintip')
    s = m.bone('side_r', 'tail', (1.6, 0, -1), dyn=dict(fy))
    ro = [(1.4, 0, -4 + 1.2 * i) for i in range(5)]
    ti = [(1.4 + 9.5 * math.cos(a) * (1 - .05 * i), -.6 * i * .3, -4 + 1.2 * i + 3 + 9.5 * math.sin(a)) for i, a in enumerate(np.linspace(.35, 1.25, 5))]
    webfin(s, ro, ti, webfin_mat(5), sag=.20, bow=(0, .8, 0), density=3)
    both(m)
    m.locator('tip', 'tail', (0, 0, 24))
    return m


def ryuu_ashi(kind):
    """龍の前脚一対（四本指の鉤爪）。原点は胴の芯、胴の半径 6px。FxSerpent#attach(模型, 場所, 0, 1, …) で付ける。kind=enryuu 炎の房 / suiryuu 水かき"""
    m = Model(f'jutsu/{kind}_ashi', density=3, seed=47, max_size=512)
    fire = kind == 'enryuu'
    b = m.bone('body')
    A = m.bone('arm_r', 'body', (4.6, -2.4, 0))
    F = m.bone('fore_r', 'arm_r', (11.0, -6.6, 5.2))
    H = m.bone('hand_r', 'fore_r', (14.6, -11.8, -4.4))
    sc = base(.54) + add(lambda c: scale_field(c.Y, c.X, 2.2, 2.0, 5, .16, .05)) + planes(.12)
    A.tube([(3.4, -1.6, -.6), (7.4, -3.4, 1.8), (11.0, -6.6, 5.2), (11.8, -7.4, 5.8)], [3.2, 2.9, 1.9, .9], sc, segs=7, n=5, density=3, name='arm')
    F.tube([(10.8, -6.4, 5.6), (12.6, -8.4, 2.0), (14.0, -10.8, -2.0), (14.6, -11.8, -4.4)], [1.5, 2.1, 1.45, 1.25], sc, segs=7, n=5, density=3, name='fore')
    c0 = V(14.7, -12.0, -5.2)
    dome(H, c0 + V(0, .4, .6), (.15, .9, -.4), 2.3, 2.3, base(.60) + planes(.16), bulge=1.2, density=3, name='palm')
    dome(H, c0 + V(0, .3, .6), (-.15, -.9, .4), 2.2, 2.2, base(.40) + planes(.12), bulge=1.0, density=3, name='pad')
    claw = base(.94) + add(lambda c: -.26 * (1 - smoothstep(0, .25, c.V)))
    tips = []
    for i, (yaw, ln) in enumerate(((-40, 3.8), (-8, 4.6), (24, 4.2), (165, 3.2))):          # 前に三本、後ろに一本
        a = math.radians(yaw)
        d = V(math.sin(a), 0, -math.cos(a))
        k1 = c0 + d * 1.5
        k2 = c0 + d * (1.5 + ln * .55) + V(0, 1.5, 0)
        k3 = c0 + d * (1.5 + ln) + V(0, -.3, 0)
        g = m.bone(f'finger{i}_r', 'hand_r', k1)
        g.tube([k1, k2, k3], [1.15, 1.05, .95], sc, segs=5, n=3, density=3, name='finger')
        g.horn([k3 - d * .3, k3 + d * 2.2 + V(0, -.5, 0), k3 + d * 3.3 + V(0, -3.4, 0)], .95, claw, segs=5, n=4, density=4, name='claw')
        tips.append((k2, k3))
    dy = dict(stiff=.26, damp=.80, grav=0, drag=.6, limit=[30, 30, 26])
    if fire:
        fl = flame_lick(.36, .62, .86)
        for i, (p, q, w) in enumerate((((10.6, -5.8, 5.6), (14.0, -3.0, 16.0), 3.4), ((11.4, -7.4, 5.4), (15.4, -8.4, 14.6), 3.2), ((7.2, -1.6, 2.4), (10.4, 2.0, 10.6), 3.0))):
            tuft(m.bone(f'flame{i}_r', 'arm_r', p, dyn=dict(dy)), p, q, w, fl, normal=(.7, .6, -.1), sway=.9 * (-1) ** i, curl=.8, thick=.45, density=3)
    else:
        e = m.bone('fin_r', 'arm_r', (10.8, -6.4, 5.4), dyn=dict(dy))
        n = 6
        ro = [V(8.8, -4.2, 3.6) + (V(12.0, -7.8, 4.4) - V(8.8, -4.2, 3.6)) * t for t in np.linspace(0, 1, n)]
        an = np.linspace(.9, -.45, n)
        webfin(e, ro, [r + V(2.6, 9.5 * math.sin(a), 10.5 * math.cos(a)) * (1 - .35 * abs(i / (n - 1) - .4)) for i, (r, a) in enumerate(zip(ro, an))], webfin_mat(n), sag=.18, bow=(1.2, 0, 0), density=3)
        for i in range(2):       # 指の間の水かき
            (p2, p3), (q2, q3) = tips[i], tips[i + 1]
            H.surface([[c0 + V(0, .6, 0), c0 + V(0, .6, 0)], [p2, q2], [p3 * .8 + q3 * .2 + V(0, .4, .9), q3 * .8 + p3 * .2 + V(0, .4, .9)]], webfin_mat(3, .40, .64), two_sided=True, smooth=False, density=3)
    both(m)
    m.locator('claw_r', 'hand_r', (14.7, -15, -11))
    m.locator('claw_l', 'hand_l', (-14.7, -15, -11))
    return m


def ryuu_ashi_clips(kind):
    d = f'{kind}_ashi'
    w = Moves(d + '/drift', 32, 'loop', (4, 4))      # 泳ぎながら空を掻く。左右は半周ずらす
    for sd, ph, q in (('r', 0, 1), ('l', .5, -1)):
        w.wave('arm_' + sd, (12, 6, 5), 1, ph, mid=(14, 0, 0)).wave('fore_' + sd, (14, 0, 0), 1, ph + .16, mid=(-6, 0, 0)).wave('hand_' + sd, (16, 0, 0), 1, ph + .3, mid=(4, 0, 0))
        for i in range(4):
            w.wave(f'finger{i}_' + sd, (7, 0, 0), 1, ph + .4 + i * .05)
    g = Moves(d + '/grab', 16, 'once', (2, 5))
    fs = [f'finger{i}' for i in range(4)]
    g.s(0, arm=(0, 0, 0), fore=(0, 0, 0), hand=(0, 0, 0), **{f: (0, 0, 0) for f in fs})
    g.s(5, 'out_cubic', arm=(34, -14, 12), fore=(18, 0, 0), hand=(28, 0, 0), **{f: (16 if f != 'finger3' else -16, 0, 0) for f in fs})
    g.s(8, 'in_cubic', arm=(-22, 16, -8), fore=(-16, 0, 0), hand=(-24, 0, 0), **{f: (-38 if f != 'finger3' else 38, 0, 0) for f in fs})
    g.s(11, 'out_quad', arm=(-26, 18, -10), fore=(-20, 0, 0), hand=(-28, 0, 0))
    g.s(16, 'inout_sine', arm=(0, 0, 0), fore=(0, 0, 0), hand=(0, 0, 0), **{f: (0, 0, 0) for f in fs})
    return [w, g]


def suiryuu_clips():
    return ryuu_clips('suiryuu', .92)


def suiryuu_o_clips():
    w = Moves('suiryuu_o/sway', 24, 'loop', (4, 4))
    w.wave('tail', (0, 9, 0), 1).wave('upper', (0, 10, 0), 1, .18).wave('lower', (0, 10, 0), 1, .14).wave('upper_tip', (0, 16, 4), 1, .34).wave('lower_tip', (0, 16, -4), 1, .30)
    return [w]


def web_skin(name, w=128, h=48, n=4, seed=3, lean=.5):
    """水かきの背びれの帯。後ろへ寝た筋、薄い膜、波形の縁"""
    def f(x, up, w, h):
        p, t = w / n, up / h
        xx = ((x - t * p * lean) % p) / p
        d = np.abs(xx - .5) * 2           # 0=筋 1=谷
        top = .97 - .30 * d ** 1.5
        a = t < top
        tone = .40 + .28 * t + np.where(d < .13, .20, 0) - .06 * (d > .3) + np.where(t > top - .09, .16, 0)
        tone += np.where((np.abs((t * 5 + np.sin(xx * 6.3) * .3) % 1) < .15) & (d > .2), -.07, 0) + (pnoise(x, up, w, .2, .06, seed) - .5) * .12
        return tone, a
    return fin_skin(name, w, h, f)


def suiryuu_skins():
    def stripe(x, y, g):          # 背筋の波頭
        s = np.abs(y - 64) / 64
        k = .13 + .05 * np.sin(x / 128 * 4 * math.pi)
        return g + np.where(s < k, .12, 0) + np.where(np.abs(s - k) < .03, .14, 0)
    back_skin('jutsu/suiryuu_se', 128, 128, pitch=16, width=21.3, seed=8, d=.16, keel=.03, flank=.06, tone=.50, dorsal=stripe)
    belly_skin('jutsu/suiryuu_hara', 64, 64, 4)
    web_skin('jutsu/suiryuu_hire')


# ================================================================ 5. 朱雀
def suzaku():
    """朱雀。翼を広げて 128px=8ブロック。肩・肘・手首の三関節に風切羽を1枚ずつ、眼の紋を持つ五本の長い尾、巻いた冠羽。"""
    m = Model('jutsu/suzaku', density=2, seed=61, max_size=1024)
    body = m.bone('body')
    f = Form([(-11.5, 2.4, 3.0, 3.0, 2.6, 0), (-8, 1.4, 4.7, 4.2, 4.2, 0), (-2, .2, 5.9, 4.8, 5.6, 0), (5, .2, 5.0, 4.2, 4.6, 0), (12, .9, 3.2, 2.8, 2.6, .05), (17, 1.4, 1.7, 1.3, 1.1, .1)])
    plumage = base(.54) + add(lambda c: scale_field(c.P[..., 2], c.s, 3.4, 3.2, 5, .17, .06) + .10 * smoothstep(-1, 4, c.P[..., 1]) - .04 * smoothstep(-2, -5, c.P[..., 1])) + planes(.08)
    f.loft(body, plumage, segs=12, density=3, caps=(True, True), name='body')
    # 首: S字
    n1 = m.bone('neck_1', 'body', (0, 2.6, -9.5))
    n2 = m.bone('neck_2', 'neck_1', (0, 8.6, -15.0))
    head = m.bone('head', 'neck_2', (0, 16.0, -17.2))
    path = [(0, 1.6, -7.5), (0, 3.4, -11.6), (0, 7.0, -14.6), (0, 11.6, -15.8), (0, 16.2, -17.0)]
    P_ = bezier(path, 12)
    nm = base(.56) + add(lambda c: scale_field(-c.P[..., 1], c.X, 2.0, 2.0, 7, .15, .05)) + planes(.08)
    n1.tube(P_[:7], [3.6, 2.6, 2.1], nm, segs=8, n=5, cap=False, density=3, name='neck')
    n2.tube(P_[6:], [2.1, 1.8, 1.9], nm, segs=8, n=5, cap=False, density=3, name='neck')
    # 首の羽毛: 炎の房を鱗のように
    hk = flame_lick(.42, .62, .86, .12)
    for bi, (b, ks) in enumerate(((n1, (1, 3, 5)), (n2, (7, 9)))):
        for k in ks:
            c, t = V(P_[k]), norm(V(P_[min(k + 1, 12)]) - V(P_[k - 1]))
            for a in (20, 62, 104, 146, 180, 214, 256, 298, 340):
                d = V(math.sin(math.radians(a)), 0, math.cos(math.radians(a)))
                d = norm(d - t * (d @ t))
                r = (3.4, 2.6, 2.2, 0, 0)[ks.index(k)] if b is n1 else 1.8
                tuft(b, c + d * r * .9, c + d * (r + 2.2) - t * 6.4, 3.0, hk, normal=d, sway=.3 * (-1) ** (a // 40), curl=.8, n=3, density=3, name='hackle')
    # 頭
    hf = Form([(-24.2, 17.2, .9, .9, .9, 0), (-22.4, 17.6, 1.9, 1.9, 1.7, 0), (-19.4, 17.8, 2.5, 2.6, 2.3, 0), (-16.4, 17.2, 2.4, 2.4, 2.6, 0), (-14.4, 16.4, 1.6, 1.6, 2.0, 0)])
    hf.loft(head, base(.60) + planes(.12) + shade_at((2.2, 18.2, -20.6), 1.3, -.25), segs=10, density=4, caps=(True, True), name='head')
    bk = base(.86) + planes(.16)
    head.tube([(0, 18.0, -22.8), (0, 18.0, -25.6), (0, 17.0, -28.2), (0, 15.2, -29.2)], [1.45, 1.1, .65, .04], bk, segs=6, n=6, density=4, name='beak')
    bj = m.bone('beak', 'head', (0, 16.8, -22.2))
    bj.tube([(0, 16.7, -22.4), (0, 16.3, -25.0), (0, 15.7, -26.8)], [1.0, .75, .04], base(.76) + planes(.1), segs=5, n=3, density=4)
    head.box((-.8, 16.3, -24.8), (.8, 16.9, -21.6), core(.98))
    S = m.bone('side_r', 'head', (0, 0, 0))
    ec, en = V(hf.at(-20.6, 100, .1)), norm(V(.95, .10, -.34))
    dome(S, ec, en, 1.55, .85, eye_mat(iris=.58, pupil=.26, look=(.1, 0), lid=.22), bulge=.5, roll=-14, seg=4, density=8, name='eye')
    ln = base(.16)
    S.tube([ec + V(.10, .9, -1.7), ec + V(.35, 1.05, .2), ec + V(.10, 1.5, 2.6), ec + V(-.2, 2.7, 5.4)], [.10, .30, .28, .03], ln, segs=4, n=5, density=4, name='brow')
    # 冠羽: 先が巻いた五本
    cy = dict(stiff=.24, damp=.80, grav=0, drag=.6, limit=[24, 30, 24])
    cm = base(.70) + add(lambda c: .20 * c.V) + planes(.1)
    for i, (x, h, l) in enumerate(((0, 11.5, 9.5), (1.5, 9.5, 11.0), (-1.5, 9.5, 11.0), (2.4, 6.6, 11.6), (-2.4, 6.6, 11.6))):
        b = m.bone(f'crest_{i + 1}', 'head', (x * .5, 19.6, -18.6), dyn=dict(cy))
        q = V(x * 1.7, 19.6 + h, -18.6 + l)
        b.tube([(x * .4, 19.4, -19.0), (x * .8, 19.4 + h * .55, -18.8 + l * .22), q + V(0, .6, -2.4), q], [.34, .28, .24, .2], cm, segs=4, n=6, density=3, cap=False, name='crest')
        sp = [q + V(0, -r_ * math.sin(t) * 0 + (math.cos(t) - 1) * 1.5 * (1 - t / 9), math.sin(t) * 1.6 * (1 - t / 9)) for t, r_ in ((k * .8, 1) for k in range(7))]
        b.tube(sp, [.2, .42, .5, .4], cm, segs=4, n=6, density=3, name='curl')
        tuft(b, q + V(0, -.4, -1.2), q + V(x * .3, 3.6, 4.6), 2.6, hk, normal=(1, 0, 0) if abs(x) < 1 else (.5, .8, 0), sway=.5, n=4, density=3, name='plume')
    tuft(m.bone('wattle', 'head', (0, 15.6, -21.4), dyn=dict(cy, grav=.15)), (0, 15.7, -21.6), (0, 10.8, -20.0), 2.2, hk, normal=(1, 0, 0), sway=.5, n=4, density=3)

    # 翼
    sh, el, wr, hd = V(4.4, 3.0, -5.0), V(20, 5.4, 1.0), V(37.5, 6.6, -8.5), V(49.5, 6.0, -7.0)
    w1, w2, w3 = m.bone('wing_r', 'body', sh), m.bone('fore_r', 'wing_r', el), m.bone('hand_r', 'fore_r', wr)
    fly = vane(.40, .62, edge=-.14, shaft=.22, barbs=.08, tipc=.90)
    sec = vane(.42, .58, edge=-.14, shaft=.16, barbs=.08, tipc=.80)
    c1 = vane(.54, .62, edge=-.18, shaft=.10, barbs=.06, tipc=.84)
    c2 = vane(.64, .72, edge=-.18, shaft=.06, barbs=.04, tipc=.92)
    for i in range(5):
        t = i / 5
        a = sh + (el - sh) * (t + .06) + V(0, -.3 - .06 * i, .8)
        feather(w1, a, a + V(3.5 + 3.0 * t, -1.6, 20 + 2.5 * t), 6.0, sec, bend=-.03, cup=.10, n=4, round_=.9)
    for i in range(7):
        t = i / 7
        a = el + (wr - el) * (t + .02) + V(0, -.6 - .05 * i, .6)
        feather(w2, a, a + V(7.0 + 4.0 * t, -1.5, 22.5 + 3.0 * t - 3 * t * t), 5.8, sec, bend=.02, cup=.10, n=4, round_=.8)
    for i in range(9):
        t = i / 8
        a = wr + (hd - wr) * min(1, t * 1.12) + V(0, -.5 - .06 * i, .6 - .6 * t)
        b = m.bone(f'prim{i}_r', 'hand_r', a)
        g = math.radians(66 - 62 * t ** .9)
        l = 25.5 + 6.5 * math.sin(t * math.pi * .62) - 9.0 * t ** 3
        feather(b, a, a + V(math.cos(g) * l, -1.0 - .8 * t, math.sin(g) * l), 4.9 - .8 * t, fly, bend=.10, cup=.10, n=6, round_=.25)
    feather(m.bone('alula_r', 'hand_r', wr + V(1, .8, -1)), wr + V(.6, .9, -1.0), wr + V(12.5, 1.4, -4.6), 3.0, c1, bend=.10, n=3, round_=.3)
    for (b, p, q, n, dx) in ((w1, sh, el, 5, 2.0), (w2, el, wr, 6, 3.4), (w3, wr, hd, 5, 6.0)):
        for i in range(n):
            t = (i + .15) / n
            a = p + (q - p) * t
            k = 1 if b is not w3 else 1 - .35 * t
            feather(b, a + V(0, .55, .3), a + V(dx + dx * t * (b is w3), -.25, 11.6 * k), 5.0, c1, n=3, round_=1)
            feather(b, a + V(0, 1.25, -.5), a + V(dx * .6, .75, 6.2 * k), 4.8, c2, n=2, round_=1)
    am = base(.74) + add(lambda c: scale_field(c.P[..., 0], c.Y, 2.4, 2.2, 4, .12, .04)) + planes(.12)
    w1.tube([sh + V(-3, -.4, .8), sh + (el - sh) * .4 + V(0, .5, -1.2), el], [3.0, 2.4, 1.6], am, segs=7, n=5, cap=False, name='arm')
    w2.tube([el, (el + wr) / 2 + V(0, .5, -.8), wr], [1.6, 1.5, 1.1], am, segs=7, n=5, cap=False, name='arm')
    w3.tube([wr, (wr + hd) / 2 + V(0, .1, -.7), hd, hd + V(4, -.3, .6)], [1.1, 1.0, .6, .05], am, segs=6, n=5, cap=False, name='arm')
    dome(w2, el + V(0, 0, -.2), (0, 1, 0), 1.7, 1.7, am, bulge=1.7, seg=2, density=2, up=(0, 0, 1))
    dome(w3, wr + V(0, 0, -.2), (0, 1, 0), 1.3, 1.3, am, bulge=1.4, seg=2, density=2, up=(0, 0, 1))

    # 尾: 五本の長い流れ。先に炎の眼
    ty = dict(stiff=.17, damp=.84, grav=.0, drag=.72, limit=[24, 26, 18])

    def streamer(i, x, L_, w, y):
        n, seg = 5, 3
        ts = np.linspace(0, 1, n * seg + 1)
        cl = [V(x * .55 + x * 2.9 * t ** .9 + 1.2 * math.sin(t * 5 + i), y + 1.2 * math.sin(t * 4.4 + i * .9) - 3.0 * t, 14 + L_ * t) for t in ts]
        wd = np.interp(ts, (0, .10, .45, .72, .84, .94, 1), (.45, .62, .60, .95, 1.75, 1.15, .04)) * w
        prev = 'body'
        for k in range(n):
            b = m.bone(f'tail{i}_{k + 1}', prev, cl[k * seg], dyn=dict(ty, stiff=.24 - .03 * k))
            prev = b.name
            g = []
            for j in range(k * seg, k * seg + seg + 1):
                z = V(0, 0, 1)
                cx, ww = cl[j], wd[j]
                saw = 2.6 * (j < n * seg)          # 羽枝の先は後ろへ流れる
                g.append([cx + V(-ww, -.35, saw), cx + V(-ww * .45, .05, saw * .35), cx + V(0, .35, 0), cx + V(ww * .45, .05, saw * .35), cx + V(ww, -.35, saw)])

            def pt(c, k=k):
                x_ = c.U * 2 - 1
                t = (k + c.V) / n
                c.base(GREY, .5)
                c.tone[:] = .44 + .20 * t
                q = ((c.Y * .9 - np.abs(x_) * 3.2) % 2.6) / 2.6
                c.tone += np.where(q < .32, -.12, .05) + .10 * (np.abs(x_) > .74)
                c.tone += np.where(np.abs(x_) < .12, .30, 0)
                if k == n - 1:                      # 眼の紋
                    d = np.hypot(x_ * 1.15, (c.V - .36) / .34)
                    for r_, v in ((1.0, .24), (.82, .84), (.60, .34), (.42, .97)):
                        c.tone = np.where(d < r_, v, c.tone)
                c.edge, c.ao = 0, .2
            b.surface(np.array(g), L(pt), two_sided=True, smooth=False, occlude=False, density=2, name='streamer')
    streamer(3, 0, 74, 3.7, 2.4)
    streamer(2, -2.0, 66, 3.4, 1.8)
    streamer(4, 2.0, 66, 3.4, 1.8)
    streamer(1, -4.0, 55, 3.1, 1.0)
    streamer(5, 4.0, 55, 3.1, 1.0)
    for i in range(4):          # 尾の付け根の扇
        x = .8 + 1.0 * i
        feather(m.bone(f'fan{i}_r', 'body', (x, 1.4, 12), dyn=dict(ty, stiff=.32)), (x, 1.6 - .2 * i, 11), (x * 2.9 + 1.5, .8 - .3 * i, 29 - 2.2 * i), 4.6, sec, n=4, round_=.7)
    for i in range(3):
        x = .9 + 1.3 * i
        feather(body, (x, 3.2 - .5 * i, 8), (x * 2.0, 2.2 - .5 * i, 18 - i), 4.4, c1, n=3, round_=1)

    # 脚: 後ろへたたみ、鉤爪を開く
    lg = m.bone('leg_r', 'body', (2.6, -3.6, 4))
    st = m.bone('shank_r', 'leg_r', (3.2, -7.4, 9.6))
    lg.tube([(2.4, -2.6, 2.4), (3.0, -5.4, 6.4), (3.2, -7.4, 9.8)], [2.8, 2.1, .9], plumage, segs=7, n=4, density=3)
    for k in range(3):
        tuft(lg, (3.0 + .7 * (k - 1), -5.6, 6.0), (3.4 + 1.8 * (k - 1), -8.0 - .8 * (k % 2), 13.6), 2.6, hk, normal=(k - 1, -.3, 0) if k != 1 else (0, -1, .2), n=3, density=3)
    st.tube([(3.2, -7.4, 9.6), (3.4, -9.6, 16.6)], [.72, .60], base(.74) + add(lambda c: -.16 * ((c.Y * .8) % 1 < .3)), segs=5, n=3, density=3)
    ft = m.bone('foot_r', 'shank_r', (3.4, -9.6, 16.6))
    for yaw, l in ((-34, 3.2), (0, 3.8), (34, 3.2), (180, 2.4)):
        a = math.radians(yaw)
        d = V(math.sin(a), -.55, math.cos(a) * .8) if yaw != 180 else V(0, -.9, -.6)
        c0 = V(3.4, -9.7, 16.7)
        ft.tube([c0, c0 + d * l * .6 + V(0, .3, 0), c0 + d * l], [.55, .55, .45], base(.70), segs=4, n=2, density=3)
        ft.horn([c0 + d * l * .95, c0 + d * (l + 1.2) + V(0, -.4, 0), c0 + d * (l + 1.4) + V(0, -2.0, 0)], .48, base(.95), segs=4, n=3, density=3)
    both(m)
    m.locator('mouth', 'head', (0, 16.6, -27))
    m.locator('chest', 'body', (0, 0, -6))
    for sx, n in ((1, 'r'), (-1, 'l')):
        m.locator('tip_' + n, 'hand_' + n, (64 * sx, 5, -2))
        m.locator('wrist_' + n, 'hand_' + n, wr * V(sx, 1, 1))
        m.locator('talon_' + n, 'foot_' + n, (3.4 * sx, -11.5, 18))
    for i in range(1, 6):
        m.locator(f'tail_{i}', f'tail{i}_5', m[f'tail{i}_5'].pivot + V(0, 0, 9))
    return m


def suzaku_clips():
    prim = [f'prim{i}' for i in range(9)]

    def fan(k):         # 風切羽の開き。k>0 開く, <0 閉じる
        return {p: (0, -k * (i - 2.5) / 6, 0) for i, p in enumerate(prim)}
    B0 = dict(neck_1=(0, 0, 0), neck_2=(0, 0, 0), head=(0, 0, 0))
    fold = dict(wing=(10, -58, -38), fore=(0, 118, 0), hand=(0, -132, 0), alula=(0, -10, 0))
    u = Moves('suzaku/unfold', 34, 'hold')           # 身を縮め、弾けるように翼を開く
    u.s(0, **fold, **fan(-60)).s(8, 'inout_sine', wing=(14, -62, -46), fore=(0, 122, 0), hand=(0, -136, 0), alula=(0, -10, 0), **fan(-62))
    u.s(13, 'out_expo', wing=(-6, 14, 40), fore=(0, 6, 8), hand=(0, 10, 6), alula=(0, 24, 8), **fan(16))
    u.s(18, 'inout_sine', wing=(6, 4, 20), fore=(0, 0, 6), hand=(0, 2, 10), alula=(0, 10, 4), **fan(4)).s(24, 'inout_sine', wing=(0, 6, 28), fore=(0, 2, 6), hand=(0, 4, 4), alula=(0, 14, 4), **fan(8))
    u.s(34, 'inout_sine', wing=(0, 4, 24), fore=(0, 0, 5), hand=(0, 2, 5), alula=(0, 10, 4), **fan(6))
    u.k(0, body=(-24, 0, 0), body_pos=(0, -4, 0), neck_1=(-50, 0, 0), neck_2=(-60, 0, 0), head=(-20, 0, 0), beak=(0, 0, 0))
    u.k(8, 'inout_sine', body=(-32, 0, 0), body_pos=(0, -7, 0), neck_1=(-56, 0, 0), neck_2=(-66, 0, 0), head=(-24, 0, 0), beak=(0, 0, 0))
    u.k(13.5, 'out_expo', body=(48, 0, 0), body_pos=(0, 6, 0), neck_1=(6, 0, 0), neck_2=(4, 0, 0), head=(-16, 0, 0), beak=(-34, 0, 0))
    u.k(24, 'inout_sine', body=(38, 0, 0), body_pos=(0, 2, 0), neck_1=(-14, 0, 0), neck_2=(-8, 0, 0), head=(-20, 0, 0), beak=(-24, 0, 0)).k(34, 'inout_sine', body=(40, 0, 0), body_pos=(0, 3, 0), neck_1=(-12, 0, 0), neck_2=(-8, 0, 0), head=(-20, 0, 0), beak=(-6, 0, 0))
    u.s(0, leg=(40, 0, 0), shank=(50, 0, 0)).s(13, 'out_expo', leg=(-34, 0, 4), shank=(-20, 0, 0), foot=(-30, 0, 0)).s(34, 'inout_sine', leg=(-26, 0, 2), shank=(-14, 0, 0), foot=(-20, 0, 0))

    def beat(name, L_, up, dn, body, dep, spread_=1.0):
        c = Moves('suzaku/' + name, L_, 'loop', (5, 5))
        # 打ち下ろし45%・戻し55%。肘と手首は遅れてしなる
        for t, w, f, h, k in ((0, up, 6, -10, -4), (.18, up * .55, 16, 20, 10), (.42, -dn, 4, 22, 14), (.55, -dn * .9, -16, 2, 2), (.78, up * .1, -30, -34, -14), (1, up, 6, -10, -4)):
            c.s(t * L_, 'inout_sine', wing=(6 * math.cos(t * 2 * math.pi), 4 - 10 * (t > .5) * (t < .9), w), fore=(0, 10 * (t in (.55, .78)), f * dep), hand=(0, -14 * (t == .78), h * dep), **fan(k * spread_))
        for i in range(5):
            t = i / 4
            a = 2 * math.pi * t
            c.k(t * L_, 'inout_sine', body=(body + 3 * math.cos(a), 0, 0), body_pos=(0, -2.6 * math.cos(a - .5), 0), neck_1=(-2 * math.cos(a) - body * .5, 0, 0), neck_2=(-2 * math.cos(a - .6) - body * .3, 0, 0), head=(-body * .2 + 2 * math.sin(a), 0, 0), beak=(0, 0, 0))
        c.s(0, leg=(6, 0, 0), shank=(10, 0, 0)).s(L_, leg=(6, 0, 0), shank=(10, 0, 0))
        return c
    soar = beat('soar', 44, 26, 12, 6, .6)
    flap = beat('flap', 22, 52, 34, 14, 1.0)
    d = Moves('suzaku/dive', 12, 'loop', (4, 4))
    for i in range(5):
        a = i / 4 * 4 * math.pi
        d.s(i * 3, 'inout_sine', wing=(0, -34, 8 + 1.5 * math.sin(a)), fore=(0, 40, -4), hand=(0, -58, -4 + 2 * math.sin(a + 1)), alula=(0, 6, 0), **{p: (0, 5.5 * (i_ - 2) + math.sin(a + i_), 0) for i_, p in enumerate(prim)})
        d.k(i * 3, 'inout_sine', body=(-4, 0, 1.2 * math.sin(a)), neck_1=(-34, 0, 0), neck_2=(-40, 0, 0), head=(28, 0, 0), beak=(-10, 0, 0))
    d.s(0, leg=(14, 0, 0), shank=(6, 0, 0)).s(12, leg=(14, 0, 0), shank=(6, 0, 0))
    p = Moves('suzaku/spread', 32, 'loop', (6, 6))      # 翼を高く掲げて威を示す
    for i in range(5):
        a = i / 4 * 2 * math.pi
        k = math.sin(a)
        p.s(i * 8, 'inout_sine', wing=(-6, 18 + 2 * k, 34 + 4 * k), fore=(0, 8, 20 + 3 * math.sin(a - .6)), hand=(0, 10, 16 + 4 * math.sin(a - 1.1)), alula=(0, 22, 10), **fan(18 + 4 * k))
        p.k(i * 8, 'inout_sine', body=(56 + 2 * k, 0, 0), body_pos=(0, 2 * k, 0), neck_1=(-14 - k, 0, 0), neck_2=(-20, 0, 0), head=(-20 + 2 * k, 0, 0), beak=(-22 - 5 * k, 0, 0))
        p.s(i * 8, 'inout_sine', leg=(-44, 0, 6), shank=(-34, 0, 0), foot=(-30 + 4 * k, 0, 0))
    return [u, soar, flap, d, p]


# ================================================================ 6. 雷獣
# 六本脚の束縛位置 (x, 関節y,z → 膝 → 踵 → 足裏z)。前・中・後
RAI_LEGS = {
    'a': ('chest', 4.6, (15.0, -15.5), (9.4, -12.4), (3.4, -16.6), -18.4),
    'b': ('body', 4.4, (14.8, .5), (9.2, -3.2), (3.4, 1.4), -.4),
    'c': ('hip', 4.8, (15.4, 14.5), (10.0, 10.6), (4.4, 18.0), 16.0),
}


def raijuu():
    """雷獣。鼬の長い胴に狼の頭、脚は六本。毛はすべて稲妻の形に逆立ち、肩に三つ巴の太鼓の紋。原点は足元の中央、頭は -Z。"""
    m = Model('jutsu/raijuu', density=3, seed=71, max_size=1024)
    body = m.bone('body', None, (0, 17.2, 0))
    chest = m.bone('chest', 'body', (0, 17.4, -6))
    hip = m.bone('hip', 'body', (0, 17.6, 6))
    coat = base(.52) + fur((0, -.35, 1), 3.6, .85, .15) + add(lambda c: .14 * smoothstep(18, 22, c.P[..., 1]) - .06 * smoothstep(15, 12, c.P[..., 1])) + planes(.12)
    stripe = coat + glowline(((3.0, 21.4, -11), (5.0, 17.8, -6.6), (4.4, 19.6, -5.6), (4.8, 15.2, .8), (4.2, 17.4, 1.6), (4, 13.6, 6.4)), .30, .93) + glowline(((2.4, 21.8, 1.5), (4.4, 18.6, 6.4), (4.0, 20.2, 7.4), (5.0, 16.4, 10.4)), .30, .93)
    F1 = Form([(-23.5, 19.6, 3.4, 3.4, 3.6, 0), (-20, 18.4, 5.0, 5.0, 5.8, 0), (-14.5, 17.4, 5.7, 5.4, 6.8, 0), (-8.5, 17.2, 5.0, 4.8, 5.4, 0), (-3.5, 17.2, 4.2, 4.2, 4.4, 0)])
    F2 = Form([(-8, 17.2, 4.7, 4.5, 5.0, 0), (0, 17.5, 4.1, 4.2, 4.2, 0), (8, 17.6, 4.3, 4.3, 4.0, 0)])
    F3 = Form([(3.5, 17.6, 4.0, 4.2, 4.0, 0), (9.5, 17.6, 5.1, 4.8, 4.6, 0), (15.5, 17.4, 5.2, 4.7, 5.0, 0), (20.5, 17.8, 3.6, 3.4, 3.4, 0), (23.5, 18.2, 2.0, 1.8, 1.8, 0)])
    F1.loft(chest, stripe + tomoe((0, 17.6, -14.0), 3.3), segs=12, density=4, caps=(True, True), name='chest')
    F2.loft(body, stripe, segs=12, density=3, caps=(True, True), name='waist')
    F3.loft(hip, stripe + tomoe((0, 17.8, 14.2), 2.7), segs=12, density=4, caps=(True, True), name='hip')

    # 首と頭
    neck = m.bone('neck', 'chest', (0, 18.8, -20))
    neck.tube([(0, 18.0, -18), (0, 20.4, -23), (0, 22.2, -28)], [4.8, 4.0, 3.7], coat, segs=10, n=5, cap=False, density=3, name='neck')
    head = m.bone('head', 'neck', (0, 22.0, -27.5))
    jaw = m.bone('jaw', 'head', (0, 20.6, -30.0))
    H = Form([(-45.4, 20.9, 1.2, 1.1, .9, .25), (-44.0, 21.2, 2.1, 2.0, 1.2, .30), (-40.5, 21.6, 2.4, 2.1, 1.3, .30), (-37.4, 22.2, 3.1, 2.9, 1.7, .24), (-34.0, 22.8, 4.7, 3.9, 2.2, .16), (-30.0, 22.8, 5.2, 4.0, 3.2, .10), (-26.0, 22.2, 4.0, 3.4, 3.4, .04)])
    hm = base(.54) + fur((0, .12, 1), 2.8, .7, .11) + add(lambda c: .14 * smoothstep(23, 26, c.P[..., 1])) + shade_at((4.4, 23.6, -34.6), 2.0, -.30) \
        + glowline(((0, 27, -38.5), (.9, 27, -36.4), (0, 27, -34.8), (0, 27, -31.0)), .24, .95) + glowline(((3.4, 21.8, -36.6), (4.8, 21.0, -33.8), (4.7, 22.0, -32.6), (5.2, 20.8, -29.8)), .20, .92) \
        + groove([(1.6, 25, -41.5), (2.6, 23.6, -39.6), (3.4, 22, -38.6)], .24, .24, .16) + groove([(1.2, 25, -39.6), (2.4, 24.6, -37.8)], .22, .22, .14) + planes(.12)
    H.loft(head, hm, segs=14, density=5, caps=(True, True), name='head')
    G_ = Form([(-43.0, 19.9, 1.3, .5, .6, .3), (-40.0, 19.8, 1.9, .6, 1.0, .28), (-36.0, 19.8, 2.8, .7, 1.4, .2), (-32, 20.0, 4.2, .9, 2.0, .1), (-28.0, 20.4, 3.8, 1.0, 2.6, .05)])
    G_.loft(jaw, base(.54) + fur((0, -.1, 1), 2.8, .7, .12) + planes(.12), segs=10, density=4, caps=(True, True), name='jaw')
    hot = ember_mouth((-44, -32), lo=.6, hi=.97)
    head.surface([[H.at(z, a, .05) for a in (64, 34, 0, -34, -64)] for z in (-44.2, -41, -37, -33)], hot, two_sided=True, occlude=False, density=2)
    jaw.surface([[G_.at(z, a, .05) for a in (112, 146, 180, 214, 248)] for z in (-42.4, -40, -36, -31)], hot, two_sided=True, occlude=False, density=2)
    nose = base(.14) + planes(.1)
    dome(head, (0, 22.4, -45.0), (0, .35, -1), 1.35, .95, nose, bulge=.8, seg=3, density=5, name='nose')
    S, J = m.bone('side_r', 'head', (0, 0, 0)), m.bone('jside_r', 'jaw', (0, 0, 0))
    iv = base(.95) + add(lambda c: -.2 * (1 - smoothstep(0, .22, c.V)))
    S.horn([(1.7, 20.8, -43.6), (2.0, 18.9, -44.0), (1.9, 17.0, -43.0)], .55, iv, segs=5, n=4, density=5)
    J.horn([(1.4, 19.8, -42.2), (1.7, 21.2, -42.6), (1.7, 22.4, -42.0)], .42, iv, segs=5, n=3, density=5)
    for i in range(5):
        z = -41.8 + i * 1.7
        x = H.at(z, 70)[0] - .1
        S.horn([(x, 20.7, z), (x + .1, 19.9, z), (x, 19.3 - .25 * (i % 2), z + .3)], .34, iv, segs=4, n=2, density=4)
        x = G_.at(z + .8, 108)[0] - .15
        J.horn([(x, 20.0, z + .8), (x, 20.6, z + .8), (x, 21.2, z + 1.1)], .30, iv, segs=4, n=2, density=4)
    ec = H.at(-35.0, 118, .05)
    en = norm(V(.80, .34, -.50))
    dome(S, ec, en, 1.95, 1.15, base(.12), bulge=.35, roll=-26, seg=3, density=6, name='socket')
    dome(S, ec + en * .3, en, 1.65, .85, eye_mat(iris=.70, pupil=.20, slit=True, white=.98, look=(.12, .05), lid=.18), bulge=.5, roll=-26, seg=4, density=8, name='eye')
    S.tube([ec + V(-1.0, .5, -2.6), ec + V(.1, 1.2, -.8), ec + V(.7, 1.9, 1.4), ec + V(1.6, 3.2, 3.6)], [.25, .75, .62, .04], base(.58) + planes(.18), segs=5, n=6, density=4, name='brow')
    # 耳: 稲妻に裂けた長い耳
    er = m.bone('ear_r', 'head', (3.4, 25.8, -30.4), dyn='ear')
    bm = bolt_mat()
    em = base(.62) + fur((0, 1, .8), 2.4, .6, .12) + add(lambda c: -.24 * (np.abs(c.U * 2 - 1) < .45) * smoothstep(0, .2, c.V) * smoothstep(1, .6, c.V))
    er.petal((3.2, 25.2, -30.6), (8.0, 35.2, -23.6), 5.2, em, normal=(.55, .1, -.85), curl=.6, cup=1.0, n=5, shape=[(0, .62), (.3, 1), (.7, .52), (1, .02)], density=4)
    bolt(er, (4.4, 27.0, -29.4), (11.4, 32.4, -22.2), 2.2, bm, normal=(.4, .5, -.7), density=3)
    # 頬の毛
    for i, (a, l) in enumerate(((104, 8.5), (82, 9.5), (58, 8.5), (34, 7.0))):
        p, n = H.at(-29.4, a, -.2), H.n(-29.4, a)
        bolt(S if a > 60 else J, p, p + n * l * .72 + V(0, -.05 * l, l * .68), 3.0, bm, normal=n + V(0, 0, -.7), steps=2, density=3, name='cheek')

    # 鬣: 稲妻の束。群れごとに骨を持ち、burst で逆立つ
    dy = dict(stiff=.38, damp=.72, grav=0, drag=.4, limit=[18, 18, 16])

    def mane(tag, parent, form, z, rows, l, w, back=.75):
        for j, a in enumerate(rows):
            p, n = form.at(z, a, -.3), form.n(z, a)
            mid = abs(a - 180) < 1
            b = m.bone(f'{tag}{j}' + ('' if mid else '_r'), parent, p, dyn=dict(dy))
            k = 1.18 if mid else 1 - .10 * (j % 2)
            bolt(b, p, p + (n + V(0, 0, back)) * l * k, w, bm, normal=(1, 0, 0) if mid else n * .4 + V(.2, .2, -1), thick=.35, density=3, name='mane')
    N = Form([(-28, 22.2, 3.7, 3.7, 3.7, 0), (-23, 20.4, 4.1, 4.1, 4.1, 0), (-18, 18.4, 4.9, 4.9, 4.9, 0)])
    mane('m1', 'head', H, -27.6, (180, 142, 108), 8.5, 3.2)
    mane('m2', 'neck', N, -24.4, (180, 150, 116, 84, 52), 10.5, 3.6)
    mane('m3', 'neck', N, -20.2, (165, 130, 98, 66, 34), 11.0, 3.8, .85)
    mane('m4', 'chest', F1, -16.4, (180, 150, 122), 10.0, 3.6, .95)
    mane('m5', 'chest', F1, -10.6, (180, 156), 7.6, 3.2, 1.2)
    for i, z in enumerate((-4, 1.5, 7, 12.5, 18)):
        F = F2 if z < 6 else F3
        p = F.at(z, 180, -.3)
        b = m.bone(f'ridge{i}', 'body' if z < 6 else 'hip', p, dyn=dict(dy))
        bolt(b, p, p + V(0, 5.4 - .4 * i, 5.4), 3.0, bm, density=3, name='ridge')
    for i in range(3):        # 胸の毛
        p = F1.at(-20.5 + 2.2 * i, 0, -.3)
        bolt(m.bone(f'bib{i}', 'chest', p, dyn=dict(dy)), p, p + V(0, -5.6 + .8 * i, 2.6), 2.8, bm, density=3, name='bib')

    # 尾: 折れながら伸びる稲妻
    tp = [V(0, 18.2, 22), V(0, 19.6, 29), V(0, 24.6, 34), V(0, 27.4, 41), V(0, 33.6, 45.5)]
    ty = dict(stiff=.24, damp=.80, grav=0, drag=.6, limit=[26, 30, 20])
    prev = 'hip'
    for i in range(4):
        a, q = tp[i], tp[i + 1]
        b = m.bone(f'tail_{i + 1}', prev, a, dyn=dict(ty))
        prev = b.name
        r0, r1 = 1.9 - .34 * i, 1.9 - .34 * (i + 1)
        b.tube([a, q], [r0, r1], coat, segs=6, n=2, density=3, name='tail')
        d = norm(q - a)
        up = norm(np.cross(V(1, 0, 0), d))
        for j in range(2):
            o = a + (q - a) * (.25 + .5 * j)
            l = 8.4 + 1.5 * i
            bolt(b, o, o + (d * .92 + up * .52) * l, 3.0, bm, density=3, name='tailhair')
            bolt(b, o, o + (d * .95 - up * .45) * l * .9, 2.8, bm, density=3, name='tailhair')
            for sx in (1, -1):
                bolt(b, o, o + (d * .95 + V(sx * .5, 0, 0)) * l * .9, 2.8, bm, normal=(0, 1, 0) if d[2] > .5 else (0, .5, .8), density=3, name='tailhair')
    e = tp[-1]
    for y, x, l in ((6.5, 0, 9.5), (2.0, 2.4, 11), (2.0, -2.4, 11)):
        bolt(m['tail_4'], e - V(0, 1, .6), e + V(x, y + 2, l * .7), 2.8, bm, density=3, name='tailtip')

    # 六本の脚
    for k, (par, x, h, kn, an, fz) in RAI_LEGS.items():
        h, kn, an = V(x, *h), V(x + 1.0, *kn), V(x + 1.1, *an)
        L1 = m.bone(f'leg_{k}_r', par, h)
        L2 = m.bone(f'shin_{k}_r', f'leg_{k}_r', kn)
        L3 = m.bone(f'paw_{k}_r', f'shin_{k}_r', an)
        big = {'a': 3.3, 'b': 2.8, 'c': 3.6}[k]
        lm = base(.52) + fur((0, -1, .15), 3.0, .75, .14) + planes(.12) + glowline((h + V(2.6, -1.5, .5), h + V(3, -3.4, -1.0), h + V(3, -3.6, .6), kn + V(2, .6, .2)), .22, .92)
        L1.tube([h + V(-1.6, 1.4, 0), h + V(-.1, -1.0, 0), (h + kn) / 2 + V(.2, -.4, 0), kn], [big * .85, big, big * .74, 1.55], lm, segs=8, n=6, density=4, name='thigh')
        L2.tube([kn + V(0, .4, 0), (kn + an) / 2 + V(0, .3, 0), an], [1.5, 1.15, .95], lm, segs=6, n=4, density=4, name='shin')
        pc = V(x + 1.2, 1.5, fz)
        L3.tube([an + V(0, .3, 0), (an + pc) / 2 + V(0, -.2, .2), pc + V(0, 0, .8)], [.95, 1.1, 1.3], lm, segs=6, n=3, density=4, name='ankle')
        dome(L3, pc + V(0, -.9, -.2), (0, 1, -.12), 1.95, 2.3, base(.52) + planes(.18), bulge=1.7, seg=3, density=4, up=(0, 0, 1), name='paw')
        for j in (-1, 0, 1):
            t = pc + V(j * 1.15, -.65, -1.7 - .3 * (j == 0))
            L3.tube([t + V(0, .25, .9), t + V(0, .25, -.6), t + V(0, -.05, -1.1)], [.75, .72, .3], base(.56) + planes(.15), segs=5, n=2, density=4, name='toe')
            L3.horn([t + V(0, .1, -.7), t + V(0, .15, -1.9), t + V(0, -.85, -2.7)], .36, iv, segs=4, n=2, density=5, name='claw')
        bolt(L1, kn + V(.2, 1.2, .2), kn + V(1.2, 3.2, 7.6 if k != 'c' else 6.6), 3.0, bm, normal=(1, 0, 0), density=3, name='elbow')
        bolt(L2, an + V(.1, 2.4, -.2), an + V(.6, 4.0, 5.4), 2.3, bm, normal=(1, 0, 0), density=3, name='fetlock')
    both(m)
    m.locator('mouth', 'head', (0, 20.4, -43))
    m.locator('core', 'body', (0, 17.4, 0))
    m.locator('tail_tip', 'tail_4', e + V(0, 8, 7))
    for sx, n in ((1, 'r'), (-1, 'l')):
        m.locator('eye_' + n, 'head', (ec + en) * V(sx, 1, 1))
        for k, v in RAI_LEGS.items():
            m.locator(f'foot_{k}_{n}', f'paw_{k}_{n}', ((v[1] + 1.2) * sx, .3, v[5]))
    return m


def rai_pose(c, t, body=(0, 0), chest=0, hip=0, feet=None, ease='smooth', y0=17.2):
    """体の上下(px)と傾き(度)・胸と腰の曲げを決め、六つの足を狙った所へ届かせる。feet={(脚, 側): (前後 z, 高さ y, つま先の傾き)}（足裏の束縛位置からのずれ）"""
    dy, pitch = body
    c.k(t, ease, body_pos=(0, dy, 0), body=(pitch, 0, 0), chest=(chest, 0, 0), hip=(hip, 0, 0))

    def rot(p, o, a):
        y, z = p[0] - o[0], p[1] - o[1]
        s_, c_ = math.sin(math.radians(a)), math.cos(math.radians(a))
        return np.array([y * c_ - z * s_ + o[0], y * s_ + z * c_ + o[1]])
    for (k, sd), (fz, fy, tip) in feet.items():
        par, x, h, kn, an, _ = RAI_LEGS[k]
        jo, extra = {'chest': ((17.4, -6), chest), 'body': ((y0, 0), 0), 'hip': ((17.6, 6), hip)}[par]
        tot = pitch + extra
        # 足の狙い（世界）を、胴と一緒に回った座標へ引き戻してから解く
        T = np.array([an[0] + fy, an[1] + fz]) - np.array([dy, 0])
        T = rot(T, (y0, 0), -pitch)
        T = rot(T, jo, -extra)
        u, l = leg_ik(h, kn, an, T)
        c.k(t, ease, **{f'leg_{k}_{sd}': (u, 0, 0), f'shin_{k}_{sd}': (l, 0, 0), f'paw_{k}_{sd}': (tip - tot - u - l, 0, 0)})


def rai_step(p, A, up, duty):
    """足の軌道。p=0..1。0..duty は接地して後ろへ、残りは弧を描いて前へ。返り値 (z, y, つま先)"""
    p %= 1
    if p < duty:
        return -A + 2 * A * p / duty, 0, 0
    q = (p - duty) / (1 - duty)
    z = A - 2 * A * (q * q * (3 - 2 * q))
    return z, up * math.sin(math.pi * q) ** .9, 52 * math.sin(math.pi * min(1, q * 1.25)) * (1 - q)


def raijuu_clips():
    out = []
    # 走り: 後ろ脚→中脚→前脚へ力が渡る六本脚の襲歩。背は鼬のように丸まり、伸びる
    r = Moves('raijuu/run', 12, 'loop', (3, 3))
    ph = {('c', 'r'): .00, ('c', 'l'): .07, ('b', 'r'): .30, ('b', 'l'): .38, ('a', 'r'): .60, ('a', 'l'): .68}
    N = 24
    for i in range(N + 1):
        u = i / N
        a = 2 * math.pi * u
        feet = {k: rai_step(u - p, 11.5 if k[0] != 'b' else 9.5, 6.5, .34) for k, p in ph.items()}
        rai_pose(r, u * 12, (1.0 + 1.5 * math.sin(a * 2 - .6), 5.0 * math.sin(a + .5)), 9 * math.sin(a - 1.0), -10 * math.sin(a - .6), feet, 'linear')
    r.wave('neck', (9, 0, 0), 1, .10, mid=(4, 0, 0)).wave('head', (6, 0, 0), 1, .22, mid=(-6, 0, 0)).wave('jaw', (4, 0, 0), 2, 0, mid=(-13, 0, 0))
    for i in range(4):
        r.wave(f'tail_{i + 1}', (11, 4, 0), 1, .15 + .13 * i, mid=((-6, 8, -10, 10)[i], 0, 0))
    out.append(r)
    # 忍び足: 三本ずつ支える交互三脚
    w = Moves('raijuu/walk', 24, 'loop', (4, 4))
    ph = {('a', 'r'): 0, ('b', 'l'): .04, ('c', 'r'): .08, ('a', 'l'): .5, ('b', 'r'): .54, ('c', 'l'): .58}
    for i in range(N + 1):
        u = i / N
        a = 2 * math.pi * u
        feet = {k: rai_step(u - p, 6.0, 3.6, .56) for k, p in ph.items()}
        rai_pose(w, u * 24, (-2.4 + .5 * math.sin(a * 2), 1.2 * math.sin(a * 2)), 3 * math.sin(a * 2 + 1) + 2, -2 * math.sin(a * 2), feet, 'linear')
    w.wave('neck', (3, 5, 0), 1, .1, mid=(-16, 0, 0)).wave('head', (2, 4, 3), 1, .25, mid=(16, 0, 0)).wave('jaw', (2, 0, 0), 1, mid=(-6, 0, 0))
    for i in range(4):
        w.wave(f'tail_{i + 1}', (3, 11, 0), 1, .12 * i)
    out.append(w)
    # 構え: 低く唸る
    d = Moves('raijuu/idle', 40, 'loop', (4, 4))
    st = {(k, s_): ((-1.5 if k == 'a' else 1.5 if k == 'c' else (1.2 if s_ == 'r' else -1.2)), 0, 0) for k in 'abc' for s_ in 'rl'}
    for i in range(9):
        a = 2 * math.pi * i / 8
        rai_pose(d, i * 5, (-1.2 + .5 * math.sin(a), 0), 2 + 1.2 * math.sin(a), -2, st, 'inout_sine')
    d.wave('neck', (2, 3, 0), 1, .1, mid=(-6, 0, 0)).wave('head', (2, 3, 2), 1, .2, mid=(6, 0, 0)).wave('jaw', (2.5, 0, 0), 2, mid=(-8, 0, 0))
    for i in range(4):
        d.wave(f'tail_{i + 1}', (3, 8, 0), 1, .12 * i)
    out.append(d)
    # 跳びかかり: 沈む→後脚で蹴って一直線に伸びる→前脚から着く
    l = Moves('raijuu/leap', 26, 'once', (2, 4))

    def feet(a, b, c_):
        return {(k, s_): (v[0] + (1.0 if s_ == 'r' else -1.0), v[1], v[2]) for k, v in zip('abc', (a, b, c_)) for s_ in 'rl'}
    rai_pose(l, 0, (0, 0), 0, 0, feet((0, 0, 0), (0, 0, 0), (0, 0, 0)))
    rai_pose(l, 4.5, (-6.5, -3), 14, -12, feet((3, 0, 0), (1, 0, 0), (-6, 0, 0)), 'inout_sine')
    rai_pose(l, 7.5, (1, 20), -12, 14, feet((-9, 9, 30), (4, 5, 40), (8, 0, 20)), 'out_cubic')
    rai_pose(l, 11, (3, 6), -8, 10, feet((-14, 7, -20), (-7, 7, -5), (13, 6, 70)), 'out_sine')
    rai_pose(l, 16, (2, -8), 2, 2, feet((-12, 3, -28), (-6, 8, 10), (10, 11, 80)), 'inout_sine')
    rai_pose(l, 19, (-4, -7), 12, -10, feet((-7, 0, 0), (-3, 2, 0), (-3, 8, 40)), 'in_quad')
    rai_pose(l, 21.5, (-5, -1), 10, -12, feet((-3, 0, 0), (0, 0, 0), (-5, 0, 0)), 'out_quad')
    rai_pose(l, 26, (0, 0), 0, 0, feet((0, 0, 0), (0, 0, 0), (0, 0, 0)), 'inout_sine')
    l.k(0, neck=(0, 0, 0), head=(0, 0, 0), jaw=(-4, 0, 0)).k(4.5, 'inout_sine', neck=(-14, 0, 0), head=(18, 0, 0), jaw=(-6, 0, 0)).k(8, 'out_cubic', neck=(-14, 0, 0), head=(6, 0, 0), jaw=(-34, 0, 0))
    l.k(16, neck=(6, 0, 0), head=(4, 0, 0), jaw=(-42, 0, 0)).k(18.5, 'in_quad', neck=(-8, 0, 0), head=(-8, 0, 0), jaw=(0, 0, 0)).k(26, 'inout_sine', neck=(0, 0, 0), head=(0, 0, 0), jaw=(-4, 0, 0))
    for i in range(4):
        l.k(0, **{f'tail_{i + 1}': (0, 0, 0)}).k(5 + i, **{f'tail_{i + 1}': (12, 0, 0)}).k(10 + i, **{f'tail_{i + 1}': (-14, 0, 0)}).k(20 + i, **{f'tail_{i + 1}': (10, 0, 0)}).k(26, **{f'tail_{i + 1}': (0, 0, 0)})
    out.append(l)
    # 放電: 身を縮めて溜め、六本脚を張って天へ吠え、毛がすべて逆立つ
    b = Moves('raijuu/burst', 30, 'hold', (3, 6))
    wide = {(k, s_): (z, 0, 0) for k, z in (('a', -4.5), ('b', 0), ('c', 4.5)) for s_ in 'rl'}
    near = {(k, s_): (z, 0, 0) for k, z in (('a', 2.5), ('b', 0), ('c', -2.5)) for s_ in 'rl'}
    rai_pose(b, 0, (0, 0), 0, 0, {q: (0, 0, 0) for q in wide})
    rai_pose(b, 9, (-5.5, 0), 16, -14, near, 'inout_sine')
    rai_pose(b, 12, (.8, 9), -8, 8, wide, 'out_expo')
    for i in range(9):
        rai_pose(b, 14 + i * 2, (-.2 + .35 * (-1) ** i, 8 + .6 * (-1) ** i), -7, 8 + .8 * (-1) ** i, wide, 'linear')
    b.k(0, neck=(0, 0, 0), head=(0, 0, 0), jaw=(-4, 0, 0)).k(9, 'inout_sine', neck=(-26, 0, 0), head=(-14, 0, 0), jaw=(0, 0, 0)).k(12.5, 'out_expo', neck=(26, 0, 0), head=(20, 0, 0), jaw=(-52, 0, 0))
    for i in range(9):
        b.k(14 + i * 2, 'linear', neck=(24 + (-1) ** i, 0, 0), head=(19, 1.5 * (-1) ** i, 0), jaw=(-50 + 3 * (-1) ** i, 0, 0))
    hair = [f'm{g}{j}{q}' for g, n in ((1, 3), (2, 5), (3, 5), (4, 3), (5, 2)) for j in range(n) for q in (('',) if (g, j) in ((1, 0), (2, 0), (4, 0), (5, 0)) else ('_r', '_l'))] + [f'ridge{i}' for i in range(5)] + ['ear_r', 'ear_l']
    for n_ in hair:
        ear = n_.startswith('ear')
        g = 1 if ear else 1.34
        side = n_[-2:] in ('_r', '_l')
        sg = 1 if n_.endswith('_r') else -1
        up = (24, 0, 0) if not side else (0, 10 * sg, 12 * sg)       # 毛を起こす（背は前へ、脇は外へ）
        b.k(0, **{n_ + '_scl': (1, 1, 1), n_: (0, 0, 0)}).k(9, 'inout_sine', **{n_ + '_scl': (1, 1, 1) if ear else (.8, .72, .8), n_: (-8, 0, 0)}).k(12, 'out_expo', **{n_ + '_scl': (g, g, g), n_: up if not ear else (10, 0, 0)}).k(30, **{n_ + '_scl': (g, g, g), n_: tuple(.9 * q for q in up) if not ear else (8, 0, 0)})
    for i in range(4):
        b.k(0, **{f'tail_{i + 1}': (0, 0, 0)}).k(9, 'inout_sine', **{f'tail_{i + 1}': (14, 0, 0)}).k(12.5 + i * .4, 'out_expo', **{f'tail_{i + 1}': (-15, 0, 0)}).k(30, **{f'tail_{i + 1}': (-12, 0, 0)})
    out.append(b)
    return out


# ================================================================ 7. 鯱
@layer
def orca(c, black=.25, white=.82, saddle=True):
    """鯱の白黒。黒は深い水、白は泡。境目は波形"""
    x, y, z = (c.P[..., i] for i in range(3))
    wob = .35 * np.sin(z * .9 + 1) + .2 * np.sin(z * 2.1)
    c.tone[:] = black + .10 * smoothstep(2, 9, y) + (noise(c.P * V(.3, .3, .12), 1, c.seed) - .5) * .12
    # 体に沿う水の筋
    k = (np.arctan2(np.abs(x), y) * 4.2 + np.sin(z * .20) * .7 + np.sin(z * .47) * .2) % 1
    c.tone += np.where(k < .16, .13, np.where(k < .30, -.05, 0))
    lim = np.interp(z, (-37, -30, -22, -15, -8, 0, 7, 13, 20, 27, 32), (-2.4, -2.9, -3.6, -5.4, -7.4, -7.9, -6.6, -5.0, -3.4, -3.2, -9)) + wob
    w = y < lim
    u, v = (z - 14.5), (y + 1.4)
    r = math.radians(24)
    p, q = u * math.cos(r) + v * math.sin(r), -u * math.sin(r) + v * math.cos(r)
    w |= (p / 8.2) ** 2 + (q / (1.9 + .10 * p)) ** 2 < 1             # 脇腹へ跳ね上がる白
    u, v = z + 21.4, y - 3.7
    r = math.radians(-14)
    p, q = u * math.cos(r) + v * math.sin(r), -u * math.sin(r) + v * math.cos(r)
    e = (p / 4.8) ** 2 + (q / 1.75) ** 2
    w |= e < 1                                                    # 眼の上の白紋
    g = white - .10 * smoothstep(-6, -9, y) + np.where((k > .2) & (k < .32), -.08, 0)
    c.tone = np.where(w, g, c.tone)
    if saddle:                                                    # 背びれの後ろの鞍
        d = ((z - 9.5) / 6.5) ** 2 + ((y - 7.6 + .12 * z) / 2.8) ** 2
        c.tone = np.where((d < 1) & ~w, .52 + .08 * np.sin(z * 1.4), c.tone)


def shachi():
    """水でできた鯱。本物の体つき（樽の胴・高い背びれ・櫂の胸びれ・水平の尾びれ）に、縁から流れ落ちる水。原点は胴の芯、頭は -Z。全長 74px"""
    m = Model('jutsu/shachi', density=2, seed=81, max_size=1024)
    body = m.bone('body')
    head = m.bone('head', 'body', (0, 0, -14))
    jaw = m.bone('jaw', 'head', (0, -2.2, -18.5))
    mid = m.bone('mid', 'body', (0, .2, 6))
    aft = m.bone('aft', 'mid', (0, .6, 17))
    fl = m.bone('fluke', 'aft', (0, 1.1, 29))
    om = base(.3) + orca()
    B = Form([(-20, -.1, 8.4, 8.1, 7.6, 0), (-14, 0, 9.2, 8.8, 8.7, 0), (-6, 0, 9.8, 9.4, 9.3, 0), (2, .1, 9.2, 9.0, 8.9, 0), (9.5, .3, 7.9, 7.9, 7.9, 0), (13, .4, 6.9, 7.1, 7.1, 0)])
    C = Form([(4, .1, 8.9, 8.7, 8.6, 0), (9.5, .3, 8.0, 8.0, 8.0, 0), (15, .6, 6.4, 6.7, 6.7, 0), (20.5, .8, 4.8, 5.4, 5.5, 0), (23, .9, 4.0, 4.8, 4.9, 0)])
    D = Form([(15, .6, 6.2, 6.5, 6.5, 0), (20.5, .8, 4.9, 5.5, 5.6, 0), (26, 1.0, 3.0, 4.2, 4.3, 0), (31, 1.1, 1.7, 2.9, 3.0, 0), (35, 1.1, .8, 1.3, 1.3, 0)])
    B.loft(body, om, segs=16, density=3, caps=(True, True), name='trunk')
    C.loft(mid, om, segs=16, density=3, caps=(True, True), name='trunk')
    D.loft(aft, om, segs=14, density=3, caps=(True, True), name='tail')
    U = Form([(-36.6, -1.2, 1.5, 1.3, .7, 0), (-35.2, -.9, 3.5, 3.0, 1.1, 0), (-31.5, -.6, 5.4, 5.0, 1.5, 0), (-26.5, -.4, 7.0, 6.7, 2.0, 0), (-21.5, -.2, 8.2, 8.0, 3.4, 0), (-17, -.1, 8.8, 8.6, 7.4, 0), (-12, 0, 9.1, 8.9, 8.6, 0)])
    J_ = Form([(-34.6, -2.9, 1.9, .6, .9, 0), (-32.6, -3.0, 4.0, .7, 1.9, 0), (-28, -2.9, 5.9, .9, 3.2, 0), (-22, -2.6, 7.6, 1.2, 4.9, 0), (-16.5, -1.8, 8.3, 1.4, 6.4, 0)])
    U.loft(head, om + shade_at((7.6, .4, -24.8), 1.3, -.2), segs=16, density=4, caps=(True, True), name='head')
    J_.loft(jaw, om, segs=12, density=4, caps=(True, True), name='jaw')
    red = base(.66) + strokes(4, .08, .5) + add(lambda c: .22 * smoothstep(-32, -20, c.P[..., 2]))
    head.surface([[U.at(z, a, .06) for a in (66, 36, 0, -36, -66)] for z in (-35.4, -31, -26, -20)], red, two_sided=True, occlude=False, name='palate')
    jaw.surface([[J_.at(z, a, .06) for a in (110, 144, 180, 216, 250)] for z in (-34, -30, -25, -18)], red, two_sided=True, occlude=False, name='bed')
    head.surface([[(-7, 1, -17.6), (7, 1, -17.6)], [(-5.5, -6, -17.6), (5.5, -6, -17.6)]], core(.90), two_sided=True, occlude=False, density=1)
    jaw.surface([[(-w, y, z), (0, y + .8, z), (w, y, z)] for z, y, w in ((-18, -1.6, 4.0), (-24, -1.4, 3.8), (-29, -1.5, 2.8), (-32, -1.7, .4))], base(.80) + planes(.1), two_sided=True, density=2, name='tongue')
    S, K = m.bone('side_r', 'head', (0, 0, 0)), m.bone('jside_r', 'jaw', (0, 0, 0))
    iv = base(.96) + add(lambda c: -.16 * (1 - smoothstep(0, .25, c.V)))
    for i in range(8):
        z = -34.2 + i * 1.95
        x = U.at(z, 66)[0] - .15
        S.horn([(x, -1.4, z), (x + .1, -2.4, z), (x - .1, -3.6 - .3 * min(i, 3) * .4, z + .5)], .58, iv, segs=5, n=2, density=3, name='tooth')
        z += .95
        x = J_.at(max(z, -34.2), 112)[0] - .15
        K.horn([(x, -2.4, z), (x + .05, -1.4, z), (x - .1, -.2, z + .4)], .54, iv, segs=5, n=2, density=3, name='tooth')
    # 目: 白紋の前下。小さく鋭い光
    ec, en = U.at(-26.2, 96, -.05), norm(U.n(-26.2, 96) + V(0, .1, -.35))
    dome(S, ec, en, 1.35, .95, base(.10), bulge=.3, roll=-16, seg=3, density=5, name='socket')
    dome(S, ec + en * .2, en, 1.0, .62, eye_mat(iris=.70, pupil=.26, white=.98, look=(.1, 0), lid=.2), bulge=.45, roll=-16, seg=3, density=8, name='eye')
    dome(body, (0, 8.75, -17.5), (0, 1, 0), .9, 1.1, base(.08), bulge=.2, seg=2, density=3, name='blowhole', up=(0, 0, 1))
    # ひれ
    fm = base(.28) + current(5, .10, .3) + add(lambda c: .20 * smoothstep(.72, 1, np.maximum(c.U, 1 - c.U)) + .14 * smoothstep(.6, 1, c.V)) + planes(.12)
    dorsal = m.bone('dorsal', 'body', (0, 8.4, 0), dyn=dict(stiff=.55, damp=.7, grav=0, drag=.15, limit=[4, 4, 12]))
    foil(dorsal, [(0, 7.4, -6.6), (0, 13.5, -3.6), (0, 20.5, .8), (0, 25.4, 5.8)], [(0, 7.6, 5.2), (0, 12.6, 3.0), (0, 18.4, 3.9), (0, 25.0, 6.8)], 1.9, fm, n=7, normal=(1, 0, 0), density=3, name='dorsal')
    pec = m.bone('fin_r', 'body', (7.4, -4.8, -11))
    foil(pec, [(6.4, -4.4, -14.2), (12.5, -7.6, -15.0), (18.6, -11.0, -11.6), (20.6, -12.8, -5.4)], [(7.0, -5.0, -7.4), (11.6, -7.6, -5.0), (16.6, -10.8, -2.4), (19.8, -12.8, -3.4)], 1.7, fm, n=6, normal=(.45, .9, 0), density=3, name='pectoral')
    lobe = m.bone('lobe_r', 'fluke', (1.4, 1.1, 31))
    foil(lobe, [(0, 1.1, 28.5), (4.6, 1.1, 30.4), (10.6, 1.1, 34.6), (14.6, 1.0, 41.2)], [(0, 1.1, 36.6), (3.2, 1.1, 38.4), (8.8, 1.1, 38.8), (13.8, 1.0, 41.8)], 1.5, fm, n=6, density=3, name='fluke')
    # 流れ落ちる水: ひれの後縁と背から
    st = flame_lick(.46, .64, .88, .10)
    sy = dict(stiff=.22, damp=.82, grav=.06, drag=.62, limit=[30, 34, 26])

    def spill(name, par, p, q, w, nrm, sw):
        tuft(m.bone(name, par, p, dyn=dict(sy)), p, q, w, st, normal=nrm, sway=sw, curl=.6, n=5, density=2, name='spill')
    for i, (y, l) in enumerate(((12, 9), (16.5, 9), (21, 8))):
        spill(f'spray{i}', 'dorsal', (0, y, 3.0 + .3 * i), (0, y - 2.2, 4 + l), 3.0, (1, 0, 0), .8 * (-1) ** i)
    for i in range(3):
        t = .35 + .28 * i
        p = V(7.0, -5.0, -7.4) * (1 - t) + V(19.8, -12.8, -3.4) * t
        spill(f'finspray{i}_r', 'fin_r', p, p + V(.8, -1.6, 9.5 - i), 3.0, (.4, .9, 0), .8 * (-1) ** i)
        p = V(1.6, 1.1, 37.4) * (1 - t) + V(13.8, 1.0, 41.4) * t
        spill(f'lobespray{i}_r', 'lobe_r', p, p + V(1.2 * i - .8, -.6, 9 - i), 3.0, (0, 1, 0), .8 * (-1) ** i)
    for i, (z, a, F) in enumerate(((-9, 128, B), (0, 142, B), (-3, 104, B))):
        p, n = F.at(z, a, -.2), F.n(z, a)
        spill(f'backspray{i}_r', 'body', p, p + n * 2.6 + V(0, .3, 9.5), 3.4, n, .9 * (-1) ** i)
    for i, (a, l) in enumerate(((128, 7), (96, 8))):
        p, n = D.at(21, a, -.2), D.n(21, a)
        spill(f'tailspray{i}_r', 'aft', p, p + n * 2.0 + V(0, 0, l), 2.8, n, .7 * (-1) ** i)
    both(m)
    m.locator('mouth', 'head', (0, -2, -33))
    m.locator('blowhole', 'body', (0, 9.2, -17.5))
    m.locator('dorsal', 'dorsal', (0, 25, 6))
    m.locator('tail', 'fluke', (0, 1.1, 40))
    for sx, n in ((1, 'r'), (-1, 'l')):
        m.locator('eye_' + n, 'head', (ec + en) * V(sx, 1, 1))
        m.locator('fin_' + n, 'fin_' + n, (20 * sx, -12.8, -4.5))
    return m


def shachi_clips():
    # 鯨は背を上下にしならせて泳ぐ。波は頭から尾へ、尾ほど大きい
    w = Moves('shachi/swim', 24, 'loop', (4, 4))
    w.wave('body', (2.6, 0, 1.5), 1).wave('head', (2.2, 0, 0), 1, .5).wave('body_pos', (0, 1.2, 0), 1, .25)
    w.wave('mid', (6.5, 0, 0), 1, .20).wave('aft', (13, 0, 0), 1, .34).wave('fluke', (22, 0, 0), 1, .50).wave('jaw', (1, 0, 0), 1, mid=(-1.5, 0, 0))
    w.wave('fin_r', (3, 4, 7), 1, .1, mid=(0, 0, -3)).wave('fin_l', (3, -4, -7), 1, .1, mid=(0, 0, 3)).wave('lobe_r', (0, 0, 8), 1, .62).wave('lobe_l', (0, 0, -8), 1, .62)
    # 跳ねる: 尾を溜めて打ち、伸び上がり、背を反らし、腹を弓にして落ちる
    l = Moves('shachi/leap', 34, 'once', (3, 5))
    z = dict(body=(0, 0, 0), head=(0, 0, 0), mid=(0, 0, 0), aft=(0, 0, 0), fluke=(0, 0, 0), jaw=(-2, 0, 0))
    l.k(0, **z)
    l.k(5, 'inout_sine', body=(-8, 0, 0), head=(-8, 0, 0), mid=(-12, 0, 0), aft=(-20, 0, 0), fluke=(-30, 0, 0))
    l.k(9, 'out_cubic', body=(8, 0, 6), head=(10, 0, 0), mid=(12, 0, 0), aft=(22, 0, 0), fluke=(38, 0, 0), jaw=(-6, 0, 0))
    l.k(15, 'inout_sine', body=(6, 0, 14), head=(12, 0, 0), mid=(10, 0, 0), aft=(12, 0, 0), fluke=(-6, 0, 0), jaw=(-22, 0, 0))
    l.k(22, 'inout_sine', body=(-6, 0, 10), head=(-10, 0, 0), mid=(-13, 0, 0), aft=(-18, 0, 0), fluke=(-26, 0, 0), jaw=(-8, 0, 0))
    l.k(28, 'inout_sine', body=(-6, 0, 2), head=(-6, 0, 0), mid=(4, 0, 0), aft=(14, 0, 0), fluke=(26, 0, 0), jaw=(-2, 0, 0)).k(34, 'inout_sine', **z)
    l.s(0, fin=(0, 0, 0)).s(5, 'inout_sine', fin=(0, -14, -12)).s(10, 'out_cubic', fin=(0, 10, 26)).s(18, 'inout_sine', fin=(0, 6, 20)).s(26, 'inout_sine', fin=(0, -20, -16)).s(34, 'inout_sine', fin=(0, 0, 0))
    # 噛みつく
    b = Moves('shachi/bite', 18, 'once', (2, 4))
    b.k(0, head=(0, 0, 0), jaw=(-2, 0, 0), body=(0, 0, 0), body_pos=(0, 0, 0), mid=(0, 0, 0), aft=(0, 0, 0), fluke=(0, 0, 0))
    b.k(5, 'out_cubic', head=(20, 0, 0), jaw=(-34, 0, 0), body=(6, 0, 0), body_pos=(0, 0, 4), mid=(-6, 0, 0), aft=(-12, 0, 0), fluke=(-22, 0, 0))
    b.k(7.5, 'in_quad', head=(14, 0, 0), jaw=(-40, 0, 0), body_pos=(0, 0, -6), aft=(10, 0, 0), fluke=(20, 0, 0)).k(8.6, 'in_cubic', head=(-8, 0, 0), jaw=(1, 0, 0), body=(-4, 0, 0), body_pos=(0, 0, -9))
    b.k(10.5, 'inout_sine', head=(-6, 9, 10), body=(-3, 5, 8)).k(12.5, 'inout_sine', head=(-6, -9, -10), body=(-3, -5, -8)).k(14.5, 'inout_sine', head=(-3, 4, 4), body=(-1, 2, 3))
    b.k(18, 'inout_sine', head=(0, 0, 0), jaw=(-2, 0, 0), body=(0, 0, 0), body_pos=(0, 0, 0), mid=(0, 0, 0), aft=(0, 0, 0), fluke=(0, 0, 0))
    return [w, l, b]


# ================================================================ 書き出しと下見
BEASTS = {
    'enja': (enja, enja_clips, enja_skins, 'fire'),
    'tsubame': (tsubame, tsubame_clips, None, 'fire'),
    'enryuu': (enryuu, lambda: ryuu_clips('enryuu'), enryuu_skins, 'fire'),
    'suiryuu': (suiryuu, suiryuu_clips, suiryuu_skins, 'water'),
    'enryuu_ashi': (lambda: ryuu_ashi('enryuu'), lambda: ryuu_ashi_clips('enryuu'), None, 'fire'),
    'suiryuu_ashi': (lambda: ryuu_ashi('suiryuu'), lambda: ryuu_ashi_clips('suiryuu'), None, 'water'),
    'suzaku': (suzaku, suzaku_clips, None, 'fire'),
    'raijuu': (raijuu, raijuu_clips, None, 'raiton'),
    'shachi': (shachi, shachi_clips, None, 'water'),
    'suiryuu_o': (suiryuu_o, suiryuu_o_clips, None, 'water'),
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
