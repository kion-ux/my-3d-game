"""奥義・緋龍天昇の主役の模型: 緋龍（頭・脚・尾・胴の皮）。

    tools/dev/heavy.sh python3 tools/nk/content/fx_hiryuu.py [hiryuu|hiryuu_ashi|hiryuu_o …] [--view 出力先] [--quick]

寺の天井画と祭りの張り子の龍。緋の鱗に金の縁、金の鹿角、炎の形の鬣、長い髭。
絵の明るさそのものが色を決める（client の HiryuuFx.HI と同じ階段）: 0.05 墨 / 0.12〜0.40 緋 / 0.50〜0.76 金 / 0.84〜 象牙・光。
原点=首の付け根の芯、首の太さ=半径6px（FxSerpent の約束）。正面は -Z。
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk import paint as P
from nk.content import fx_beasts as B
from nk.content.fx_beasts import Moves, add, both
from nk.fxkit import *
from nk.fxkit import RAMPS, _hash1, _save_grey
from nk.mathx import bezier, fbm, norm, smoothstep
from nk.model import Model, V
from nk.paint import L, layer

RAMPS['hiryuu'] = (0, 0x0A0308, .07, 0x22060F, .16, 0x5A0A14, .25, 0xA01418, .34, 0xD62A1C, .42, 0xEE5420, .48, 0xB8641C, .56, 0xD8932C, .66, 0xF2BE4C, .78, 0xFFE59A, .90, 0xFFF7DC, 1, 0xFFFFFF)


class _Lum(P.Ramp):
    """tone をそのまま明るさに"""

    def __init__(self, steps=40):
        self.steps = steps
        self.table = np.repeat(np.linspace(0, 1, steps + 1)[:, None], 3, 1)


LUM = _Lum()
AKA, KIN, ZOU, SUMI = .25, .60, .84, .06


def b_(tone):
    return P.flat(LUM, tone, edge=.5)


def ink(c, m, v=.05):
    c.tone = np.where(m, v, c.tone)


# ---------------------------------------------------------------- 鱗・炎
def uroko(t, s, w, l, seed=0, period=None):
    """並ぶ鱗。返り値 (鱗の中の位置 0..1, 縁までの近さ, 前の鱗の影, ひとつごとの乱数)。先は t の増える向き"""
    row = np.floor(t / l)
    done = np.zeros(t.shape, bool)
    along, edge, shade, rnd = np.zeros(t.shape), np.zeros(t.shape), np.zeros(t.shape), np.zeros(t.shape)
    for dr in (1, 0):
        rr = row - dr
        o = (rr % 2) * .5
        col = np.floor(s / w + o)
        fx = (s / w + o - col - .5) * 2
        fy = (t - rr * l) / l
        lim = 1.0 + .74 * np.sqrt(np.clip(1 - np.abs(fx) ** 2.0, 0, 1))
        ins = (fy < lim) & ~done
        k = _hash1((rr % period if period else rr) * 7.0 + col, seed)
        along = np.where(ins, fy / 1.74, along)
        edge = np.where(ins, lim - fy, edge)
        rnd = np.where(ins, k, rnd)
        if dr:
            shade = np.where(~ins, np.clip(1 - (fy - lim) / .42, 0, 1), 0)
        done |= ins
    return along, edge, shade, rnd


def uroko_lum(t, s, w, l, seed=0, period=None, base=.24, gold=.60):
    a, e, sh, k = uroko(t, s, w, l, seed, period)
    g = base - .07 + .16 * a + (k - .5) * .055
    g = np.where(e < .30, base - .13, g)
    g = np.where(e < .17, gold + (k - .5) * .08, g)
    return np.where(sh > 0, np.minimum(g, base + .02) - .13 * sh, g)


@layer
def scaly(c, w=2.3, l=2.0, seed=0, base=.24, amount=None, along=2, across=None):
    t = c.P[..., along]
    s = c.s if across is None else across(c)
    g = uroko_lum(t, s, w, l, seed, base=base)
    k = 1 if amount is None else np.clip(amount(c.P[..., 0], c.P[..., 1], c.P[..., 2]), 0, 1)
    c.tone = c.tone * (1 - k) + (g + (c.tone - base) * .7) * k


@layer
def honoo(c, root=.09, mid=.27, tip=.62, teeth=3.0, seed=0, thin=1.0, solid=0.0):
    """炎の形に切り抜いた房。縁から舌が先へ向かって立ち、縁は金、芯に墨の筋"""
    v, x = c.V, c.U * 2 - 1
    c.base(LUM, .3)
    x = x - .17 * np.sin(v * 5.2 + seed * 1.7) * np.clip(v * 3, 0, 1)
    ph = np.where(x > 0, .15 + .31 * (seed % 3), .62 + .23 * (seed % 4))
    f = (v * teeth + ph) % 1
    env = np.interp(v, (0, .10, .45, .8, 1), (.62, .92, .86, .46, .0))
    w = env * (np.interp(v, (0, .12, 1), (1, .50, .42)) + .58 * f ** 1.7 * np.clip(v * 5, 0, 1)) * thin
    a = np.abs(x)
    hole(c, a < np.maximum(w, .05 * (v < .985)))
    k = np.clip(a / np.maximum(w, .02), 0, 1)
    g = np.interp(v, (0, .35, .75, 1), (root, mid, mid + .10, tip))
    g = g + .05 * np.sin(x * 9 + v * 6 + seed) + .04 * f
    g = np.where(k < .13 + .05 * f, g - .10 * (1 - v), g)
    g = np.where((np.abs(k - .46) < .06) & (v > .1) & (v < .8), g + .06, g)
    g = np.where(k > .86, np.maximum(g, .30) + .30 * np.clip(v * 1.8 - .1, 0, 1), g)
    c.tone[:] = np.clip(g, .04, .80)
    c.edge, c.ao = 0, .45


def hole(c, keep):
    c.a[~keep] = 0


def homura(b, base, tip, width, mat, normal=(0, 0, -1), sway=0.0, curl=0.0, n=6, thick=0.0, **k):
    """炎の房の板。先は切り抜きで尖るので、幅は先まで残す"""
    base, tip = V(base), V(tip)
    ax = tip - base
    nr = V(normal)
    nr = norm(nr - norm(ax) * (nr @ norm(ax)))
    sd = np.cross(norm(ax), nr)
    g = []
    for i in range(n + 1):
        t = i / n
        c = base + ax * t + sd * sway * math.sin(t * math.pi * 1.35) + nr * curl * t * t
        w = width / 2 * np.interp(t, (0, .2, .6, 1), (.62, 1.0, 1.0, .72))
        g.append([c - sd * w, c + nr * thick * (1 - t * .8), c + sd * w])
    G = np.array(g)
    if np.cross(G[1, 0] - G[0, 0], G[0, -1] - G[0, 0]) @ nr < 0:
        G = G[:, ::-1]
    k.setdefault('smooth', False)
    k.setdefault('density', 3)
    return b.surface(G, mat, **k)


@layer
def eye(c, look=(.20, .06)):
    x, y = c.U * 2 - 1, c.V * 2 - 1
    if c.P[0, -1, 2] > c.P[0, 0, 2]:
        x = -x
    r = np.hypot(x, y)
    g = np.where(r > .90, .05, .99)
    k = np.hypot(x - look[0], y - look[1])
    g = np.where((k < .56) & (r < .86), .66, g)
    g = np.where((k > .46) & (k < .56) & (r < .86), .22, g)
    g = np.where((np.abs(x - look[0]) < .17 * (1 - .5 * (y / .6) ** 2)) & (np.abs(y - look[1]) < .52), .02, g)
    g = np.where(np.hypot(x - look[0] + .20, y - look[1] + .24) < .12, 1.0, g)
    g = np.where(y < -.52 + .22 * x, .07, g)
    c.raw[:] = g[..., None]
    c.rawm[:] = True


usu = L(lambda c: setattr(c, 'ao', .4))        # 唇や鰭の影で頬の面が潰れないように
ivory = b_(ZOU) + add(lambda c: -.30 * (1 - smoothstep(0, .35, c.V))) + add(lambda c: .05 * np.sin(c.s * 4))
goldm = b_(KIN) + planes(.14) + strokes(3, .07, 1.1)


# ================================================================ 頭
UP = [(-35.0, 4.2, 3.0, 1.6, 2.2, .40), (-33.6, 4.6, 5.0, 3.6, 3.3, .42), (-30.8, 4.6, 5.6, 4.2, 3.5, .36), (-27.0, 3.2, 4.3, 2.6, 2.7, .30), (-21.5, 2.6, 4.6, 2.6, 2.7, .30),
      (-17.0, 2.7, 6.1, 4.0, 3.0, .28), (-12.4, 2.8, 7.9, 6.4, 3.6, .24), (-7.0, 2.2, 8.6, 6.9, 4.4, .16), (-1.0, .8, 7.4, 6.3, 5.3, .05), (5.0, 0, 6.0, 6.0, 5.9, 0)]
LO = [(-32.0, -2.2, 2.4, 1.0, 1.6, .45), (-30.0, -2.4, 3.8, 1.2, 2.9, .42), (-25.6, -2.5, 3.6, 1.1, 2.2, .34), (-19.0, -2.5, 4.6, 1.2, 2.3, .28), (-12.0, -2.4, 6.6, 1.5, 3.1, .18),
      (-5.0, -1.8, 7.4, 1.7, 4.1, .10), (3.0, -.9, 5.6, 1.7, 4.9, 0)]


def hiryuu():
    m = Model('jutsu/hiryuu', density=3, seed=71, max_size=2048)
    head = m.bone('head')
    jaw = m.bone('jaw', 'head', (0, -.6, -3.4))
    up, lo = Form(UP), Form(LO)

    def back(x, y, z):          # 頭の後ろ半分と眉間の上は鱗
        return smoothstep(-15, -9, z) * smoothstep(-2.5, .5, y)

    sk = b_(.255) + strokes(4, .045, .45) + by(lambda x, y, z: .06 * smoothstep(2.5, 8, y) - .03 * smoothstep(1.4, -1.2, y)) + by(lambda x, y, z: .07 * smoothstep(3.6, 1.4, y) * smoothstep(-1.5, 0, y)) + scaly(2.5, 2.3, 5, amount=back)
    for i in range(6):                                       # 鼻筋の重なる皺
        z = -29.4 + i * 2.3
        sk = sk + groove([(0, 11, z - 1.1), (2.2, 6.4 - .15 * i, z - .2), (5.2 + .2 * i, 3.0, z + 2.0)], .34, .15, .12)
    sk = sk + groove([(3.6, 1.6, -34), (5.4, .9, -29), (4.7, .5, -23), (6.6, .5, -15), (8.4, .7, -8), (8.0, 2.8, -3)], .36, .10, .16) \
        + shade_at((6.8, 4.8, -15.4), 3.4, -.13) + shade_at((2.4, 4.4, -35.0), 1.2, -.22) + groove(spiral((8.7, 2.0, -8.0), 2.7, 1.3, start=2.6), .30, .15, .22) + planes(.07)
    up.loft(head, sk + usu, segs=16, density=4, caps=(True, False), name='skull')
    jm = b_(.235) + strokes(4, .05, .5) + scaly(2.5, 2.3, 9, amount=lambda x, y, z: smoothstep(-13, -7, z) * (np.abs(x) > 3)) \
        + by(lambda x, y, z: .30 * smoothstep(4.0, 2.6, np.abs(x)) * (y < -3) * (.62 + .38 * (((z * .55) % 1) > .22))) \
        + groove([(3.4, -2.8, -30), (4.8, -3.0, -23), (6.0, -3.2, -15), (7.6, -2.8, -7)], .34, .14, .16) + groove(spiral((7.4, -3.2, -6.0), 2.3, 1.2, start=.4), .28, .14, .20) + planes(.08)
    lo.loft(jaw, jm + usu, segs=14, density=4, caps=(True, False), name='jaw')
    # 口の中: 緋から金、奥は白熱
    hot = ember_mouth((-33, -9), lo=.20, hi=.66)
    head.surface([[up.at(z, a, .07) for a in (62, 36, 0, -36, -62)] for z in (-33.4, -28, -21, -14, -5)], hot, two_sided=True, occlude=False, density=2, name='palate')
    jaw.surface([[lo.at(z, a, .07) for a in (116, 146, 180, 214, 244)] for z in (-31, -26, -19, -12, -3)], hot, two_sided=True, occlude=False, density=2, name='bed')
    head.surface([[(-5.8, 1.8, -4.2), (5.8, 1.8, -4.2)], [(-4.2, -4.4, -4.2), (4.2, -4.4, -4.2)]], core(.98), two_sided=True, occlude=False, density=1, name='throat')
    tg = m.bone('tongue', 'jaw', (0, -1.6, -12))
    tm = b_(.36) + add(lambda c: -.16 * (np.abs(c.U * 2 - 1) < .16) + .10 * c.V)
    tg.surface([[(-w, y + .35, z), (0, y - .35, z), (w, y + .35, z)] for z, y, w in ((-11, -1.2, 2.3), (-16, -.7, 2.6), (-21, -.9, 2.4), (-25.4, -1.3, 2.0), (-29, -.5, 1.4), (-31.6, 1.2, .7), (-32.0, 2.6, .05))], tm, two_sided=True, density=3, name='tongue')

    S, J = m.bone('side_r', 'head', (0, 0, 0)), m.bone('jside_r', 'jaw', (0, -.6, -3.4))
    # 牙: 上の二本は長く反る
    S.horn([(4.2, .8, -31.6), (5.2, -3.2, -32.4), (5.5, -6.0, -30.2)], 1.2, ivory, segs=6, n=6, density=4)
    S.horn([(5.0, .2, -17.6), (6.0, -2.4, -18.2), (6.0, -4.8, -16.4)], .9, ivory, segs=5, n=4, density=3)
    J.horn([(3.4, -2.4, -29.2), (4.2, .8, -30.2), (4.6, 4.4, -28.8)], 1.05, ivory, segs=6, n=6, density=4)
    for z, l in ((-28.0, 1.9), (-26.0, 1.6), (-24.0, 1.9), (-22.0, 1.6), (-20.0, 1.9), (-15.4, 1.6), (-13.4, 1.4)):
        x = up.at(z, 72)[0]
        S.horn([(x, .3, z), (x + .2, -.8, z - .1), (x + .1, -.2 - l, z + .5)], .52, ivory, segs=4, n=3, density=3)
    for z, l in ((-27.0, 1.7), (-25.0, 1.8), (-22.8, 1.6), (-20.6, 1.8), (-18.4, 1.6), (-16.2, 1.6), (-14.0, 1.4)):
        x = lo.at(z, 112)[0] - .1
        J.horn([(x, -2.0, z), (x + .15, -.8, z), (x + .1, -.7 + l, z + .3)], .48, ivory, segs=4, n=3, density=3)
    for x in (.9, 2.6):
        S.horn([(x, 1.4, -34.0), (x, 0, -34.4), (x, -1.4, -34.0)], .55, ivory, segs=4, n=3, density=3)
    # 上唇: 波打って捲れる金の縁
    lipm = b_(.34) + strokes(3, .05, .9) + add(lambda c: .28 * (c.V > .62) - .14 * ((c.V > .48) & (c.V < .62))) + planes(.05)
    zs = np.linspace(-34.0, -9, 15)
    top = [up.at(z, 92, .25) for z in zs]
    bot = [up.at(z, 64, 1.0) + V(.35, -.6 - 1.0 * abs(math.sin(i * 1.02 + .4)), 0) for i, z in enumerate(zs)]
    S.surface([top, [(a + b) / 2 + V(.65, .1, 0) for a, b in zip(top, bot)], bot], lipm, two_sided=True, smooth=False, density=3, name='lip')
    # 鼻: 獅子鼻。小鼻の渦から金の雲が巻く
    nm = b_(.30) + planes(.09) + strokes(3, .04, 1)
    dome(S, (4.0, 5.6, -32.6), (.72, .34, -.55), 2.3, 2.1, nm + shade_at((4.7, 5.1, -34.6), 1.4, -.26), bulge=1.8, density=4, name='ala')
    dome(head, (0, 8.0, -33.0), (0, .8, -.6), 2.3, 1.9, nm, bulge=1.2, density=4, name='nosetip')
    S.tube([(2.4, 8.6, -31.0), (4.0, 9.9, -29.2), (6.2, 9.6, -27.2), (6.9, 7.9, -26.4), (5.9, 7.1, -27.4), (5.3, 7.7, -28.2)], [.5, 1.15, 1.05, .8, .5, .15], goldm, segs=6, n=11, smooth=False, density=3, name='kumo')
    S.tube([(5.6, 4.0, -30.2), (8.2, 4.6, -27.8), (9.4, 6.0, -25.0), (8.6, 7.2, -23.6), (7.6, 6.4, -24.2)], [.4, 1.0, .8, .5, .1], goldm, segs=6, n=9, smooth=False, density=3, name='kumo')
    # 目: 金の瞳。上に重い瞼、下に袋
    ec = up.at(-15.0, 120, .1)
    en = norm(up.n(-15.0, 120) + V(.18, -.20, -.46))
    dome(S, ec, en, 3.0, 2.4, b_(.05), bulge=.8, roll=-20, seg=3, density=3, name='socket')
    dome(S, ec + en * .5, en, 2.65, 1.9, eye(), bulge=1.05, roll=-20, seg=4, density=7, name='eye')
    lidm = b_(.33) + planes(.10)
    S.tube([ec + V(-.9, .4, -3.9), ec + V(.8, 1.35, -1.4), ec + V(1.6, 2.2, 1.2), ec + V(1.1, 1.8, 4.2)], [.35, 1.2, 1.15, .2], lidm, segs=6, n=7, smooth=False, density=3)
    S.tube([ec + V(-.8, -1.2, -3.0), ec + V(.8, -2.3, -.4), ec + V(1.4, -1.4, 3.0)], [.15, .8, .15], lidm, segs=5, n=6, smooth=False, density=3)
    # 眉: 金の炎が三枚
    f = 0
    for p, q, w, nr, sw in (((3.0, 7.4, -19.4), (11.8, 17.0, -8.4), 6.6, (.5, .5, -.7), 1.3), ((5.4, 7.6, -15.6), (16.0, 12.2, -3.6), 5.8, (.2, .8, -.6), -1.2), ((1.9, 8.0, -19.6), (4.6, 18.6, -13.8), 4.6, (.4, .1, -.9), .9)):
        homura(S, p, q, w, honoo(.30, .56, .74, 2.6, f), nr, sw, 1.2, 6, .9, name='brow', occlude=False)
        f += 1
    S.tube([(1.8, 7.6, -20.4), (4.8, 9.4, -17.6), (8.2, 9.4, -13.0), (10.4, 9.0, -8.8)], [.6, 1.9, 1.7, .3], goldm, segs=6, n=9, smooth=False, squash=.8, density=3, name='browbone')
    # 尺木: 額の瘤。金の芯を朱が包む
    dome(head, (0, 9.6, -8.6), (0, .9, -.45), 3.0, 3.4, b_(.36) + planes(.10) + shade_at((0, 9.4, -5), 2, -.1), bulge=2.0, density=4, name='shakuboku')
    dome(head, (0, 11.0, -9.6), (0, .8, -.6), 1.7, 1.9, b_(.70) + planes(.12), bulge=1.5, density=4, name='shakuboku2')
    # 鹿角: 根元は墨の瘤、節のある金。後ろへ大きく流れ、三又
    am = b_(.56) + strokes(5, .09, 1.1) + add(lambda c: .14 * c.V + .05 * np.sin(c.Y * 1.9 + np.sin(c.X * 1.7) * 1.2) - .30 * (1 - smoothstep(0, .10, c.V))) + planes(.12)
    an = [(4.2, 8.2, -6.0), (6.6, 13.4, -1.6), (9.4, 16.8, 5.4), (12.2, 18.6, 13.4), (14.2, 22.4, 20.8), (13.6, 28.0, 25.4)]
    S.tube(an, [2.3, 1.95, 1.7, 1.4, .95, .05], am, segs=7, n=18, smooth=False, density=3, name='antler')
    S.tube([(6.0, 12.4, -2.6), (6.6, 17.6, -5.0), (8.6, 22.2, -4.6), (9.2, 25.6, -1.6)], [1.45, 1.15, .75, .05], am, segs=6, n=9, smooth=False, density=3, name='tine')
    S.tube([(10.0, 17.2, 7.2), (11.6, 22.2, 6.8), (14.6, 26.4, 9.0), (15.2, 29.8, 12.4)], [1.25, 1.0, .62, .05], am, segs=6, n=9, smooth=False, density=3, name='tine')
    S.tube([(12.4, 19.2, 14.8), (16.4, 20.6, 17.2), (19.4, 23.8, 21.2)], [1.0, .7, .05], am, segs=5, n=7, smooth=False, density=3, name='tine')
    S.torus((4.4, 8.7, -5.6), 2.35, .7, b_(.10) + planes(.06), segs=9, ring=5, axis='y', smooth=False, density=3)
    # 耳
    eb = m.bone('ear_r', 'head', (8.2, 5.6, -4.0), dyn='ear')
    em = b_(.26) + strokes(4, .05, .9) + add(lambda c: -.16 * (np.abs(c.U * 2 - 1) < .40) * smoothstep(0, .25, c.V) * (1 - c.V) + .34 * (np.abs(c.U * 2 - 1) > .80))
    eb.petal((8.0, 5.4, -4.2), (18.0, 7.6, 5.0), 5.6, em, normal=(.1, .55, -.8), curl=1.0, cup=1.1, n=6, shape=[(0, .45), (.4, 1), (.75, .62), (1, .02)], density=3)
    # 頬の鰭: 金の骨に緋の膜。扇のように後ろへ開く
    cb = m.bone('hire_r', 'head', (8.0, -.4, -4.0), dyn=dict(stiff=.40, damp=.74, grav=0, drag=.4, limit=[14, 20, 14]))
    n = 6
    an_ = np.linspace(.62, -.80, n)
    ro = [V(7.6 - .10 * i, 3.0 - 1.35 * i, -4.6 + .2 * i) for i in range(n)]
    ti = [r + V(6.4, 14.5 * math.sin(a), 13.0 * math.cos(a)) * (1 - .16 * abs(i - 2) / 2) for i, (r, a) in enumerate(zip(ro, an_))]
    webfin(cb, ro, ti, fin_mat(n), sag=.22, bow=(2.0, 0, -.6), density=3, name='hire')
    # 鬣: 首をぐるりと包む炎の房。前の輪は短く立ち、奥の輪ほど長く流れる
    dy = dict(stiff=.22, damp=.82, grav=.015, drag=.60, limit=[32, 32, 26])
    k = 0
    for r, (z, ln, w, out) in enumerate(((-3.4, 15.0, 7.0, .74), (1.0, 24.0, 8.4, .56), (4.8, 33.0, 9.6, .42), (8.4, 38.0, 10.4, .32))):
        for j, a in enumerate((160, 134, 108, 82, 56) if r else (150, 124, 100)):
            zz = min(z, 4.8)
            p = up.at(zz, a, -.5) + V(0, 0, z - zz)
            nn = up.n(zz, a)
            l = ln * (1.0 - .07 * abs(j - 1) + .10 * ((r + j) % 2))
            d = norm(nn * out + V(0, .12, 1) * (1 - out * .4))
            name = f'mane{r}{j}_r'
            bb = m.bone(name, 'head', p, dyn=dict(dy))
            homura(bb, p, p + d * l, w, honoo(.08, .22 + .03 * (k % 3), .64, 1.9 + .35 * (k % 3), k), nn + V(0, 0, -.5), 1.8 if (r + j) % 2 else -1.8, -1.6, 7, .8, name='mane', occlude=r == 0)
            k += 1
    for i, (z, h) in enumerate(((-6.4, 10.5), (-2.2, 17.0), (2.4, 22.0), (6.8, 25.0), (11.0, 26.0))):
        p = V(0, up.at(min(z, 4.6), 180)[1] - .6, z)
        bb = m.bone(f'crest_{i + 1}', 'head', p, dyn=dict(dy))
        homura(bb, p, p + V(0, h * .66, h * .98), 8.6, honoo(.12, .30, .66, 2.2, i + 3), (1, 0, 0), 1.8 if i % 2 else -1.8, 0, 7, 0, name='mane')
    # 顎ひげ: 顎の先から喉へ、房が重なって流れる
    bd = dict(dy, grav=.10)
    for i, (z, l, w) in enumerate(((-30.4, 10.5, 5.2), (-26.4, 13.0, 5.8), (-21.6, 13.0, 5.8), (-16.0, 11.0, 5.2))):
        p = V(0, lo.at(z, 0)[1] + .4, z)
        bb = m.bone(f'beard_{i + 1}', 'jaw', p, dyn=dict(bd))
        homura(bb, p, p + V(0, -l * .84, l * .72), w, honoo(.16, .34, .70, 2.6, i + 1), (1, 0, 0), 1.2 if i % 2 else -1.2, 0, 6, 0, name='beard')
    for i, (z, l) in enumerate(((-29.0, 8.5), (-23.4, 10.0), (-17.4, 10.5), (-11.2, 11.0))):
        p = lo.at(z, 40, -.2)
        bb = m.bone(f'beard{i}_r', 'jaw', p, dyn=dict(bd))
        homura(bb, p, p + V(l * .40, -l * .66, l * .80), 4.6, honoo(.12, .30, .66, 2.6, i + 4), (.8, -.4, -.2), -1.0, 0, 6, .5, name='beard')
    # 髭: 鼻の脇から体の長さほど流れる二筋。先は金
    wm = b_(.36) + add(lambda c: .02 * c.V)
    for tag, wp, r0, seg in (('hige', [(5.6, 4.2, -31.8), (11.2, 1.8, -31.4), (17.6, 2.6, -26.0), (21.0, 7.0, -17.4), (21.8, 9.4, -7.6), (24.8, 6.4, 2.2), (28.2, 4.8, 12.6), (28.6, 9.4, 22.4), (26.2, 15.6, 31.0)], .95, 6),
                             ('hige2', [(4.6, -.2, -30.4), (8.4, -5.4, -30.4), (11.6, -9.4, -25.6), (12.4, -10.4, -18.8), (14.6, -13.4, -12.4)], .62, 3)):
        Q = bezier(wp, seg * 6)
        prev = 'head'
        for i in range(seg):
            a, e = i * 6, i * 6 + 6
            prev = m.bone(f'{tag}{i}_r', prev, Q[a], dyn=dict(stiff=.32 - .035 * i, damp=.84, grav=.02, drag=.70, limit=[26, 30, 26])).name
            q0, q1 = r0 * (1 - .92 * i / seg), r0 * (1 - .92 * (i + 1) / seg)
            m[prev].tube(Q[a:e + 1], [q0, max(q1, .05)], b_(.34 + .36 * (i + .5) / seg) + planes(.06), segs=5, n=6, smooth=False, cap=False, density=2, name='whisker')
    both(m)
    m.locator('mouth', 'head', (0, -1.0, -29))
    m.locator('throat', 'head', (0, -.8, -9))
    m.locator('nose', 'head', (0, 6, -35))
    m.locator('chin', 'jaw', (0, -5, -31))
    m.locator('eye_r', 'head', ec + en * 1.4)
    m.locator('eye_l', 'head', (ec + en * 1.4) * V(-1, 1, 1))
    m.locator('horn_r', 'head', an[-1])
    m.locator('horn_l', 'head', V(an[-1]) * V(-1, 1, 1))
    return m


@layer
def fin_mat(c, rays=6, seed=0):
    t, k = c.V, c.U * (rays - 1)
    d = np.abs(k - np.round(k))
    c.base(LUM, .22)
    g = np.interp(t, (0, .5, 1), (.12, .25, .36)) + .05 * np.sin(t * 16 + np.sin(c.U * 9) * 1.5)
    g = np.where(d < .15, .60 + .10 * t, np.where(d < .24, .08, g))
    g = np.where(t > .93, .64, g)
    c.tone[:] = g
    c.edge, c.ao = 0, .4


# ================================================================ 脚
def hiryuu_ashi():
    """龍の脚一対。原点は胴の芯、胴の半径 6px。腿の炎、肘の炎、四本の金の鉤爪"""
    m = Model('jutsu/hiryuu_ashi', density=3, seed=47, max_size=1024)
    m.bone('body')
    A = m.bone('arm_r', 'body', (4.8, -2.2, 0))
    F = m.bone('fore_r', 'arm_r', (13.6, -8.4, 7.0))
    H = m.bone('hand_r', 'fore_r', (18.0, -15.4, -5.4))
    sc = b_(.24) + scaly(2.6, 2.4, 5, along=1) + planes(.07)
    A.tube([(3.0, -1.2, -1.0), (8.6, -3.8, 2.4), (13.6, -8.4, 7.0), (14.6, -9.4, 7.8)], [4.6, 4.2, 2.5, 1.2], sc, segs=9, n=7, density=3, smooth=False, name='arm')
    F.tube([(13.2, -8.0, 7.6), (15.6, -10.8, 2.8), (17.4, -14.2, -2.4), (18.0, -15.4, -5.4)], [1.9, 2.8, 1.9, 1.6], sc, segs=8, n=6, density=3, smooth=False, name='fore')
    c0 = V(18.1, -15.7, -6.6)
    dome(H, c0 + V(0, .5, .8), (.15, .9, -.4), 3.2, 3.2, b_(.30) + planes(.10), bulge=1.8, density=3, name='palm')
    dome(H, c0 + V(0, .3, .8), (-.15, -.9, .4), 3.0, 3.0, b_(.52) + planes(.08), bulge=1.4, density=3, name='pad')
    claw = b_(.78) + add(lambda c: -.34 * (1 - smoothstep(0, .30, c.V)))
    fm = b_(.27) + planes(.09) + add(lambda c: .28 * (((c.V * 3) % 1) > .78))
    for i, (yaw, ln) in enumerate(((-46, 5.4), (-14, 6.6), (20, 6.2), (165, 4.8))):
        a = math.radians(yaw)
        d = V(math.sin(a), 0, -math.cos(a))
        k1, k2, k3 = c0 + d * 2.0, c0 + d * (2.0 + ln * .55) + V(0, 2.4, 0), c0 + d * (2.0 + ln) + V(0, -.2, 0)
        g = m.bone(f'finger{i}_r', 'hand_r', k1)
        g.tube([k1, k2, k3], [1.6, 1.5, 1.25], fm, segs=6, n=4, density=3, smooth=False, name='finger')
        g.horn([k3 - d * .4, k3 + d * 3.4 + V(0, -.4, 0), k3 + d * 5.6 + V(0, -5.4, 0)], 1.3, claw, segs=6, n=6, density=4, name='claw')
    dy = dict(stiff=.24, damp=.80, grav=0, drag=.6, limit=[30, 30, 26])
    for i, (p, q, w, bn) in enumerate((((13.2, -7.0, 8.0), (17.6, -3.0, 24.0), 6.4, 'arm_r'), ((14.2, -9.0, 7.8), (20.4, -11.4, 21.0), 6.0, 'arm_r'), ((8.6, -.6, 3.8), (13.0, 5.8, 17.0), 6.4, 'arm_r'),
                                       ((10.6, -4.0, 6.4), (13.0, .6, 22.0), 6.4, 'arm_r'), ((17.0, -12.6, 1.4), (20.6, -10.6, 10.6), 4.4, 'fore_r'), ((17.8, -14.4, -2.4), (21.6, -13.8, 5.0), 3.8, 'fore_r'))):
        homura(m.bone(f'honoo{i}_r', bn, p, dyn=dict(dy)), p, q, w, honoo(.10, .28, .64, 2.6, i), (.7, .6, -.1), 1.3 * (-1) ** i, 1.0, 6, .6, name='flame')
    both(m)
    m.locator('claw_r', 'hand_r', (18, -20, -14))
    m.locator('claw_l', 'hand_l', (-18, -20, -14))
    return m


def ashi_clips():
    w = Moves('hiryuu_ashi/drift', 40, 'loop', (6, 6))        # 空を掻く。左右は半周ずらす
    for sd, ph, q in (('r', 0, 1), ('l', .5, -1)):
        w.wave('arm_' + sd, (13, 5 * q, 5 * q), 1, ph, mid=(18, 0, 0)).wave('fore_' + sd, (17, 0, 0), 1, ph + .16, mid=(-8, 0, 0)).wave('hand_' + sd, (20, 0, 0), 1, ph + .30, mid=(8, 0, 0))
        for i in range(4):
            w.wave(f'finger{i}_' + sd, (12, 0, 0), 1, ph + .4 + i * .05, mid=(4 if i < 3 else -4, 0, 0))
    g = Moves('hiryuu_ashi/kamae', 34, 'once', (8, 8))        # 爪を開いて身構える
    fs = [f'finger{i}' for i in range(4)]
    g.s(0, arm=(10, 0, 0), fore=(-6, 0, 0), hand=(6, 0, 0), **{f: (0, 0, 0) for f in fs})
    g.s(12, 'inout_sine', arm=(-26, 12, -10), fore=(-20, 0, 0), hand=(34, 0, 0), **{f: (26 if f != 'finger3' else -26, 0, 0) for f in fs})
    g.s(26, 'inout_sine', arm=(-32, 15, -12), fore=(-24, 0, 0), hand=(38, 0, 0), **{f: (30 if f != 'finger3' else -30, 0, 0) for f in fs})
    g.s(29, 'out_cubic', arm=(-8, 4, -6), fore=(-10, 0, 0), hand=(-14, 0, 0), **{f: (-20 if f != 'finger3' else 20, 0, 0) for f in fs})
    g.s(34, 'inout_sine', arm=(-14, 4, -6), fore=(-10, 0, 0), hand=(-4, 0, 0))
    return [w, g]


# ================================================================ 尾
def hiryuu_o():
    """炎の尾。原点が付け根、後ろ(+Z)へ七枚が開く"""
    m = Model('jutsu/hiryuu_o', density=3, seed=5, max_size=512)
    t = m.bone('tail')
    dy = dict(stiff=.20, damp=.84, grav=0, drag=.7, limit=[30, 34, 26])
    for i, (a, l, w) in enumerate(((0, 40, 11), (22, 34, 10), (-22, 34, 10), (46, 27, 9), (-46, 27, 9), (74, 18, 7.5), (-74, 18, 7.5))):
        r = math.radians(a)
        p = V(0, .6 * math.sin(r) * 3, -2 + abs(a) * .03)
        b = m.bone(f'o{i}', 'tail', p, dyn=dict(dy))
        homura(b, p, p + V(0, math.sin(r), math.cos(r)) * l, w, honoo(.14, .30, .72, 3.0, i), (1, 0, 0), 2.4 * (1 if a > 0 else -1), 0, 8, 0, name='o')
    for i, s in enumerate((1, -1)):
        b = m.bone(f'y{i}', 'tail', (0, 0, 0), dyn=dict(dy))
        homura(b, (0, 0, -2), (s * 11, 0, 24), 8, honoo(.12, .28, .66, 2.6, i + 2), (0, 1, 0), 1.6 * s, 0, 6, 0, name='o')
    return m


def o_clips():
    w = Moves('hiryuu_o/nabiku', 30, 'loop', (6, 6))
    w.wave('tail', (4, 9, 0), 1)
    for i in range(7):
        w.wave(f'o{i}', (7 if i else 3, 12, 0), 1, .12 + .06 * i)
    return [w]


def head_clips():
    f = Moves('hiryuu/oyogu', 40, 'loop', (6, 6))
    f.wave('head', (3.0, 3.4, 2.4), 1).wave('jaw', (2.4, 0, 0), 2, .15, mid=(-8, 0, 0)).wave('tongue', (3, 0, 0), 2, .3)
    # 珠を練る: 0 閉じて現れる → 4-10 口が大きく開く → 27 まで震えながら保つ → 28 放つ反動 → 34 噛みしめる
    t = Moves('hiryuu/tama', 44, 'once', (6, 8))
    t.k(0, head=(2, 0, 0), jaw=(-5, 0, 0), head_pos=(0, 0, 0), tongue=(0, 0, 0))
    t.k(5, 'inout_sine', head=(-7, 0, -2), jaw=(-12, 0, 0), head_pos=(0, 0, 2.0), tongue=(3, 0, 0))
    t.k(11, 'out_cubic', head=(12, 0, 1), jaw=(-46, 0, 0), head_pos=(0, 1.0, -1), tongue=(-14, 0, 0))
    for i in range(8):
        a, s = 13 + i * 1.7, 1 if i % 2 else -1
        t.k(a, 'inout_sine', head=(12 - i * .9, s * .9, 1 + s * .8), jaw=(-47 - s * 1.4, 0, 0), tongue=(-14 + s * 3, s * 3, 0), head_pos=(0, 1.0 + .3 * i, -1 + i * .8))
    t.k(26.6, 'inout_sine', head=(1, 0, 0), jaw=(-40, 0, 0), head_pos=(0, 3.4, 6.4), tongue=(-8, 0, 0))
    t.k(28.4, 'out_expo', head=(15, 0, 0), jaw=(-56, 0, 0), head_pos=(0, -1, -9), tongue=(-20, 0, 0))
    t.k(33, 'out_quad', head=(8, 0, 2), jaw=(-50, 0, 0), head_pos=(0, 0, -4), tongue=(-14, 4, 0))
    t.k(44, 'inout_sine', head=(0, 0, 0), jaw=(-8, 0, 0), head_pos=(0, 0, 0), tongue=(0, 0, 0))
    return [f, t]


# ================================================================ 胴の皮
def skins():
    w, h = 256, 256
    x, y = grid_uv(w, h)
    s = y - h / 2
    v = np.abs(s) / (h / 2)
    g = uroko_lum(x, s, 22, 16, 5, w // 16, base=.25)
    g = g - .10 * smoothstep(.55, 1, v) * (g < .45) + .035 * (1 - smoothstep(0, .35, v)) * (g < .45)
    g += (pnoise(x, y, w, .04, .04, 5) - .5) * .08
    _save_grey('jutsu/hiryuu_se', np.round(np.clip(g, .03, .74) * 44) / 44)
    # 腹: 金に緋の重なりの影
    w, h = 128, 128
    x, y = grid_uv(w, h)
    c = (y / h - .5) * 2
    p = w / 5
    f = ((x - 6 * c * c) % p) / p
    g = np.interp(f, (0, .07, .16, .62, .86, .93, 1), (.10, .22, .40, .56, .66, .74, .16)) - .18 * np.abs(c) ** 3 + (pnoise(x, y, w, .08, .03, 3) - .5) * .06
    _save_grey('jutsu/hiryuu_hara', np.round(np.clip(g, .04, .76) * 44) / 44)
    # 背の炎の鰭: 大小の炎が後ろへ倒れて連なる
    w, h, n = 256, 96, 4
    x, y = grid_uv(w, h)
    t = (h - y) / h
    g, a = np.zeros((h, w)), np.zeros((h, w), bool)
    for lay, (k0, lean, H, W) in enumerate(((.5, .55, .74, .62), (0, .62, 1.0, .80))):
        p = w / n
        for i in range(-1, n + 1):
            q = i % n
            hh = H * (.86 + .14 * _hash1(np.array(q * 3.0 + lay), 4))
            cx = (i + k0 + .28) * p + lean * p * (t / hh) ** 1.4 + 4 * np.sin(t * 7 + q)
            vv = np.clip(t / hh, 0, 1)
            fr = (vv * 2.6 + .2 * q + np.where(x > cx, .1, .55)) % 1
            ww = W * p / 2 * (1 - vv) ** .7 * (.66 + .44 * fr ** 1.5)
            for off in (-w, 0, w):
                d = np.abs(x + off - cx)
                m = (d < ww) & (t < hh)
                kk = d / np.maximum(ww, .5)
                lum = np.interp(vv, (0, .4, .8, 1), (.12, .27, .40, .66)) + .06 * np.sin(kk * 7 + vv * 5)
                lum = np.where(kk > .80, .56 + .16 * vv, np.where(kk < .14, lum - .08, lum))
                g, a = np.where(m, lum, g), a | m
    a |= t < .10
    g = np.where((g == 0), .12, g)
    _save_grey('jutsu/hiryuu_hire', np.round(np.clip(g, .04, .8) * 44) / 44, a)


BEASTS = {'hiryuu': (hiryuu, head_clips, skins, 'hiryuu'), 'hiryuu_ashi': (hiryuu_ashi, ashi_clips, None, 'hiryuu'), 'hiryuu_o': (hiryuu_o, o_clips, None, 'hiryuu')}

if __name__ == '__main__':
    B.BEASTS, B.STUB = BEASTS, {'hiryuu'}
    B.main(sys.argv[1:])
