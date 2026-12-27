"""水遁の追加の術の生き物と器物。

    tools/dev/heavy.sh python3 tools/nk/content/fx_suiton_plus.py [名前…] [--view 出力先]

umi_kujira  海割り: 長い胸びれと畝のある鯨。原点は胴の芯、頭は -Z。全長 113px
umi_kame    海割り: 海亀。四枚のひれで羽ばたく
umi_tai     海割り: 空から落ちてくる真鯛。固有の色を持つ
umi_sango_a / _b  海割り: 海の底の珊瑚（枝・扇）
umi_tsubo   海割り: 沈んだ壺。藤壺と藻
umi_tourou  海割り: 沈んだ石灯籠。傾いて藻をまとう
suisha      大水車: 直径64px の水車。原点は軸の芯、軸は X。底の桶の口は +Z（後ろ）を向く
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk.content import fx_beasts as B
from nk.content.fx_beasts import Moves, add, both
from nk.fxkit import *
from nk import paint as P
from nk.mathx import fbm, noise, norm, smoothstep
from nk.model import Model, V
from nk.paint import L, layer


# ================================================================ 海割り: 鯨
@layer
def kujira(c, belly=True):
    """背は深い藍、腹は泡の白。白い腹には喉から臍まで畝が走る。境は波打ち、飛沫のような斑が散る"""
    x, y, z = (c.P[..., i] for i in range(3))
    a = np.arctan2(np.abs(x), -(y - .5))                                # 0=真下 π=真上
    c.base(GREY, .3)
    c.tone[:] = .27 + .10 * smoothstep(2, 11, y) + (c.n3((.10, .22, .06), 3, 3) - .5) * .20
    k = (a * 3.4 + np.sin(z * .13) * .8 + np.sin(z * .31) * .25) % 1    # 背を流れる水の筋
    c.tone += np.where(k < .12, .11, np.where(k < .24, -.05, 0)) * (a > 1.2)
    if belly:
        lim = np.interp(z, (-54, -44, -30, -12, 2, 14, 26, 40), (1.16, 1.24, 1.30, 1.18, .96, .74, .60, .40)) + .10 * np.sin(z * .42) + .06 * np.sin(z * .95 + 1)
        w = a < lim
        spot = (c.n3(.42, 11, 2) > .69) & (a < lim + .42)               # 境に散る白い斑
        un = a * 7.6 / np.interp(z, (-54, -40, -10, 6), (.62, .92, 1.0, .9)) + .25
        f = np.abs(un - np.floor(un) - .5) * 2                          # 畝: 丸い山と細い谷
        une = smoothstep(9, -2, z)
        g = .86 + .04 * f - une * np.where(f > .72, .42, np.where(f > .56, .12, 0)) - .08 * smoothstep(-2, 18, z)
        c.tone = np.where(w | spot, np.where(w, g, .74), c.tone)
        c.tone -= .12 * np.exp(-((a - lim) / .05) ** 2)
    c.edge, c.ao = .6, .7


@layer
def hire(c):
    """胸びれと尾びれ: 上は藍、下と縁は白い斑"""
    c.base(GREY, .3)
    under = c.N[..., 1] < 0
    c.tone[:] = np.where(under, .74, .28) + (c.n3((.25, .25, .18), 5, 2) - .5) * .20
    e = np.maximum(np.abs(c.U * 2 - 1), 0)
    c.tone += np.where(c.V > .86, .26, 0) * (~under) + .06 * np.sin(c.U * 26) - .10 * (e > .95)
    m = c.n3(.5, 21, 2) > .70
    c.tone = np.where(m, np.where(under, .40, .66), c.tone)
    c.edge = .6


def umi_kujira():
    """座頭のように長い胸びれを持つ鯨。喉の畝が扇のように開く。縁から水がこぼれ続ける"""
    m = Model('jutsu/umi_kujira', density=1, seed=41, max_size=1024)
    body = m.bone('body')
    head = m.bone('head', 'body', (0, 0, -22))
    jaw = m.bone('jaw', 'head', (0, -.6, -25))
    mid = m.bone('mid', 'body', (0, .4, 9))
    aft = m.bone('aft', 'mid', (0, 1.0, 27))
    fl = m.bone('fluke', 'aft', (0, 1.8, 45))
    sk = kujira()
    T = Form([(-31, 0, 11.6, 8.8, 11.2, 0), (-22, 0, 12.8, 10.4, 12.9, 0), (-10, .2, 13.2, 11.4, 13.0, 0), (3, .4, 12.1, 11.1, 11.5, 0), (13, .6, 10.3, 10.0, 9.4, 0), (18, .7, 9.0, 9.1, 8.1, 0)])
    C = Form([(6, .4, 11.4, 10.6, 10.7, 0), (13, .6, 10.35, 10.05, 9.45, 0), (20, .8, 8.5, 8.8, 7.7, 0), (27, 1.0, 6.7, 7.4, 6.2, 0), (32, 1.2, 5.5, 6.4, 5.2, 0)])
    D = Form([(22, .9, 7.7, 8.2, 7.0, 0), (30, 1.1, 5.95, 6.8, 5.6, 0), (38, 1.5, 3.8, 5.0, 4.1, 0), (45, 1.8, 2.3, 3.5, 2.9, 0), (52, 1.8, 1.0, 1.7, 1.5, 0)])
    T.loft(body, sk, segs=22, density=2, name='trunk')
    C.loft(mid, sk, segs=20, density=2, name='trunk')
    D.loft(aft, sk, segs=18, density=2, name='tail')
    U = Form([(-53.0, -.9, 1.6, .7, .8, 0), (-51.4, -.7, 4.2, 1.5, 1.1, 0), (-47, -.5, 7.0, 2.7, 1.4, 0), (-41, -.3, 9.0, 4.2, 1.9, 0), (-35, -.1, 10.5, 6.4, 3.4, 0), (-28, 0, 11.9, 9.0, 8.8, 0), (-19, 0, 12.8, 10.5, 12.2, 0)])
    J = Form([(-54.0, -2.0, 1.8, .4, 1.0, 0), (-52.2, -2.1, 5.2, .7, 2.9, 0), (-47.5, -2.2, 8.6, .9, 5.6, 0), (-41, -2.0, 11.0, 1.1, 8.2, 0), (-34, -1.4, 12.4, 1.4, 10.4, 0), (-26, -.6, 13.1, 1.8, 12.2, 0), (-18, 0, 13.0, 2.0, 12.9, 0)])
    U.loft(head, sk, segs=20, density=2, name='head')
    J.loft(jaw, sk, segs=22, density=2, name='jaw')
    # 口の縁: 弓なりの白い唇
    for s0, s1 in (((-52, 100), (-28, 103)),):
        lip = [J.at(z, 98 - 5 * math.sin((z + 53) / 25 * math.pi), .25) for z in np.linspace(-53, -29, 9)]
        m.bone('lip_r', 'jaw', (0, 0, 0)).tube(lip, [.5, .8, .9, .9, .9, .85, .8, .6, .3], base(.9), segs=5, n=10, density=1, name='lip')
    # 頭のこぶ
    H, K = m.bone('kobu_r', 'head', (0, 0, 0)), m.bone('kobuj_r', 'jaw', (0, 0, 0))
    for z, a, r in ((-50, 166, .55), (-47.4, 152, .7), (-44.4, 166, .8), (-41, 148, .8), (-37.6, 164, .85), (-34, 146, .75), (-46, 128, .6), (-40, 126, .7), (-33.4, 126, .6)):
        dome(H, U.at(z, a, -.1), U.n(z, a), r, r, base(.44), bulge=.7, seg=3, density=2, name='kobu')
    for z, a, r in ((-51.4, 74, .6), (-48.6, 66, .7), (-45, 76, .7), (-41.4, 68, .7), (-37, 78, .6)):
        dome(K, J.at(z, a, -.1), J.n(z, a), r, r, base(.56), bulge=.7, seg=3, density=2, name='kobu')
    # 藤壺: 顎の先と喉
    for z, a, r in ((-52.6, 26, .9), (-50.6, 44, .7), (-49.6, 14, .8), (-47.6, 32, .6)):
        dome(K, J.at(z, a, -.1), J.n(z, a), r, r, base(.74) + add(lambda c: -.34 * (np.hypot(c.U - .5, c.V - .5) < .16)), bulge=.9, seg=3, density=4, name='fujitsubo')
    # 目: 唇の端の上。瞼の皺に囲まれた、小さく静かな目
    E = m.bone('me_r', 'head', (0, 0, 0))
    ec, en = U.at(-30.6, 88, -.06), norm(U.n(-30.6, 88) + V(0, 0, -.25))
    dome(E, ec, en, 2.2, 1.6, base(.40) + strokes(3, .16, .9), bulge=.30, seg=5, density=6, name='mabuta')
    dome(E, ec + en * .36, en, 1.35, .95, base(.12), bulge=.36, seg=4, density=6, name='gankou')
    dome(E, ec + en * .52, en, 1.05, .72, eye_mat(iris=.60, pupil=.34, white=.96, look=(.05, 0), lid=.25), bulge=.45, seg=4, density=12, name='me')
    dome(body, (0, 10.7, -20), (0, 1, 0), 1.2, 1.7, base(.10), bulge=.25, seg=3, density=3, name='shiofuki', up=(0, 0, 1))
    # 背びれ: 低いこぶの上の小さな鉤
    se = m.bone('sebire', 'mid', (0, 9.4, 16))
    foil(se, [(0, 8.6, 10.5), (0, 11.0, 13.5), (0, 13.4, 17.5), (0, 13.9, 21.0)], [(0, 7.6, 24.0), (0, 9.4, 22.6), (0, 11.8, 21.4), (0, 13.7, 22.0)], 2.2, hire(), n=6, normal=(1, 0, 0), density=2, name='sebire')
    for i, z in enumerate((27.5, 31, 34.5, 38)):
        dome(aft, (0, D.at(z, 180)[1] - .2, z), (0, 1, .1), .7, 1.4, base(.40), bulge=.8, seg=3, density=2, up=(0, 0, 1), name='kobu')
    # 胸びれ: 体の三分の一。二節でしなる。前縁にこぶが並ぶ
    f1 = m.bone('fin_r', 'body', (11.0, -5.5, -21))
    f2 = m.bone('fin2_r', 'fin_r', (24.0, -11.0, -14))
    fm = hire()
    A0, A1 = [(9.6, -4.8, -25.4), (15.0, -7.4, -25.0), (20.6, -9.9, -21.4), (25.4, -11.6, -17.6)], [(10.6, -5.8, -16.2), (15.0, -7.8, -14.4), (19.6, -9.8, -11.0), (23.4, -11.4, -7.6)]
    foil(f1, A0, A1, 3.2, fm, n=6, normal=(.42, .9, 0), density=2, name='munabire')
    foil(f2, [(24.0, -11.1, -18.8), (30.4, -13.2, -14.6), (36.6, -15.0, -7.4), (39.6, -16.0, .6)], [(22.6, -11.0, -8.4), (27.4, -13.0, -4.6), (33.0, -14.8, -.6), (38.6, -16.0, 2.8)], 2.0, fm, n=7, normal=(.32, .95, 0), density=2, name='munabire')
    from nk.mathx import bezier as bz
    for i, p in enumerate(bz(A0, 6)[1:]):
        dome(f1, V(p), (.2, .2, -1), .9, .7, base(.60), bulge=.8, seg=3, density=2, name='kobu')
    for i, p in enumerate(bz([(24.0, -11.1, -18.8), (30.4, -13.2, -14.6), (36.6, -15.0, -7.4), (39.6, -16.0, .6)], 8)[1:7]):
        dome(f2, V(p), (.5, .2, -.8), .8, .55, base(.60), bulge=.8, seg=3, density=2, name='kobu')
    # 尾びれ: 後ろの縁が鋸のように欠ける
    lobe = m.bone('lobe_r', 'fluke', (1.6, 1.8, 48))
    foil(lobe, [(0, 1.9, 44.5), (7.2, 2.1, 46.4), (15.4, 2.0, 50.6), (22.0, 1.4, 59.4)], [(0, 1.8, 55.6), (4.6, 1.9, 58.6), (12.4, 1.9, 58.4), (20.8, 1.4, 60.6)], 2.4, fm, n=8, density=2, name='obire')
    # こぼれ続ける水: ひれの後縁と腹、尾
    st = flame_lick(.50, .68, .88, .08)
    sy = dict(stiff=.16, damp=.84, grav=.10, drag=.66, limit=[36, 40, 30])

    def spill(name, par, p, q, w, nrm, sw):
        tuft(m.bone(name, par, p, dyn=dict(sy)), p, q, w, st, normal=nrm, sway=sw, curl=.8, n=6, density=1, name='shizuku')
    for i, t in enumerate((.15, .5, .85)):
        p = V(10.6, -5.8, -16.2) * (1 - t) + V(23.4, -11.4, -7.6) * t
        spill(f'mizu{i}_r', 'fin_r', p, p + V(.6, -3.4, 11 - i), 4.4, (.4, .9, 0), 1.2 * (-1) ** i)
        p = V(22.6, -11.0, -8.4) * (1 - t) + V(38.6, -16.0, 2.8) * t
        spill(f'mizv{i}_r', 'fin2_r', p, p + V(1.2, -3.0, 11 - i), 4.0, (.3, .95, 0), 1.2 * (-1) ** i)
        p = V(2.0, 1.8, 56) * (1 - t) + V(20.8, 1.4, 60.4) * t
        spill(f'mizo{i}_r', 'lobe_r', p, p + V(1.6 * i - 1, -1.0, 13 - i), 4.4, (0, 1, 0), 1.2 * (-1) ** i)
    for i, (z, a, F) in enumerate(((-4, 58, T), (6, 82, T), (-14, 100, T))):
        p, n = F.at(z, a, -.2), F.n(z, a)
        spill(f'mizh{i}_r', 'body', p, p + n * 3.4 + V(0, -2, 13), 4.6, n, 1.4 * (-1) ** i)
    both(m)
    m.locator('kuchi', 'head', (0, -2, -52))
    m.locator('shio', 'body', (0, 11.4, -20))
    m.locator('hara', 'body', (0, -13, -6))
    m.locator('o', 'fluke', (0, 1.8, 58))
    for sx, n in ((1, 'r'), (-1, 'l')):
        m.locator('me_' + n, 'head', (ec + en) * V(sx, 1, 1))
        m.locator('hire_' + n, 'fin2_' + n, (39 * sx, -16, 1))
    return m


def umi_kujira_clips():
    # ゆったり泳ぐ。胸びれが遅れて羽ばたき、先はさらに遅れる
    w = Moves('umi_kujira/oyogu', 64, 'loop', (8, 8))
    w.wave('body', (3.0, 0, 2.0), 1).wave('head', (2.6, 0, 0), 1, .5).wave('body_pos', (0, 1.6, 0), 1, .25).wave('jaw', (1.0, 0, 0), 1, .2, mid=(-1.0, 0, 0))
    w.wave('mid', (6, 0, 0), 1, .20).wave('aft', (11, 0, 0), 1, .34).wave('fluke', (20, 0, 0), 1, .48)
    w.wave('fin_r', (6, 8, 16), 1, .08, mid=(0, 0, -4)).wave('fin_l', (6, -8, -16), 1, .08, mid=(0, 0, 4))
    w.wave('fin2_r', (4, 6, 20), 1, .22, mid=(0, 0, -4)).wave('fin2_l', (4, -6, -20), 1, .22, mid=(0, 0, 4))
    w.wave('lobe_r', (0, 0, 10), 1, .62).wave('lobe_l', (0, 0, -10), 1, .62).wave('sebire', (0, 0, 3), 1, .4)
    # 回廊を渡る: 胸びれを大きく広げ、喉を反らし、畝を見せて滑る。尾を一打ちして向こうの海へ入る
    g = Moves('umi_kujira/wataru', 76, 'hold', (6, 6))
    z = dict(body=(0, 0, 0), head=(0, 0, 0), jaw=(-1, 0, 0), mid=(0, 0, 0), aft=(0, 0, 0), fluke=(0, 0, 0))
    g.k(0, **z).s(0, fin=(0, 0, 10), fin2=(0, 0, 8), lobe=(0, 0, 0))
    g.k(10, 'inout_sine', head=(-7, 0, 0), body=(-3, 0, 4), mid=(-6, 0, 0), aft=(-12, 0, 0), fluke=(-22, 0, 0), jaw=(-4, 0, 0)).s(12, 'inout_sine', fin=(4, -12, 26), fin2=(0, -10, 24), lobe=(0, 0, -10))
    g.k(26, 'inout_sine', head=(8, 0, 0), body=(3, 0, 9), mid=(7, 0, 0), aft=(13, 0, 0), fluke=(24, 0, 0), jaw=(-9, 0, 0)).s(30, 'inout_sine', fin=(-4, 6, -14), fin2=(0, 8, -18), lobe=(0, 0, 14))
    g.k(46, 'inout_sine', head=(9, 0, 0), body=(1, 0, 3), mid=(-4, 0, 0), aft=(-10, 0, 0), fluke=(-26, 0, 0), jaw=(-5, 0, 0)).s(50, 'inout_sine', fin=(4, -8, 14), fin2=(0, -6, 20), lobe=(0, 0, -14))
    g.k(62, 'inout_sine', head=(2, 0, 0), body=(-2, 0, -2), mid=(8, 0, 0), aft=(16, 0, 0), fluke=(30, 0, 0), jaw=(-2, 0, 0)).s(66, 'inout_sine', fin=(0, 4, -4), fin2=(0, 4, -8), lobe=(0, 0, 16))
    g.k(76, 'inout_sine', **z).s(76, 'inout_sine', fin=(0, 0, 0), fin2=(0, 0, 0), lobe=(0, 0, 0))
    return [w, g]


# ================================================================ 海割り: 海亀
@layer
def koura(c):
    """甲羅の板: 六角の継ぎ目と、中心から開く筋"""
    x, z = c.P[..., 0], c.P[..., 2]
    c.base(GREY, .4)
    q, r = z / 4.6 + .5, x / 5.2
    r = r + .5 * (np.floor(q) % 2)
    fq, fr = q - np.floor(q) - .5, r - np.floor(r + .5)
    d = np.maximum(np.abs(fq) * 1.05, np.abs(fr) * .9 + np.abs(fq) * .42)
    c.tone[:] = .50 - .20 * smoothstep(.36, .46, d) + .12 * np.cos(np.arctan2(fq, fr) * 9) * (d < .40) * smoothstep(.05, .2, d) + (c.n3(.5, 2, 2) - .5) * .14
    c.edge = .7


@layer
def uroko(c, tone=.44):
    c.base(GREY, tone)
    n = c.n3(.9, 7, 1)
    c.tone[:] = tone + np.where(np.abs(n - .5) < .05, .22, 0) + (c.n3(.4, 3, 2) - .5) * .12
    c.tone += .16 * smoothstep(.8, 1, np.maximum(c.U, 1 - c.U))


def umi_kame():
    m = Model('jutsu/umi_kame', density=2, seed=42, max_size=256)
    b = m.bone('body')
    S = Form([(-9.6, .2, 2.6, 1.6, .8, 0), (-7.4, .4, 5.8, 3.0, 1.6, 0), (-3, .5, 8.0, 4.4, 2.2, 0), (2.5, .5, 7.8, 4.4, 2.2, 0), (7.5, .3, 5.0, 3.0, 1.6, 0), (11, .1, 1.4, 1.0, .6, 0)])
    S.loft(b, koura(), segs=14, density=3, name='koura')
    rim = [S.at(z, a, .3) for z, a in ((-9.6, 96), (-7.4, 94), (-3, 92), (2.5, 92), (7.5, 94), (11, 96))]
    m.bone('fuchi_r', 'body', (0, 0, 0)).tube(rim, [.4, .7, .9, .9, .7, .3], base(.62), segs=5, n=10, squash=.7, density=2, name='fuchi')
    h = m.bone('head', 'body', (0, .2, -9))
    Form([(-16.4, .4, 1.1, .9, .8, 0), (-15, .5, 2.2, 1.9, 1.5, 0), (-12.4, .5, 2.4, 2.1, 1.7, 0), (-10, .2, 1.8, 1.5, 1.4, 0), (-7.6, .1, 1.8, 1.4, 1.2, 0)]).loft(h, uroko(.50), segs=10, density=3, name='atama')
    e = m.bone('me_r', 'head', (0, 0, 0))
    dome(e, (2.1, 1.1, -14), (1, .25, -.3), .75, .6, eye_mat(iris=.3, pupil=.5, white=.95), bulge=.4, seg=3, density=6, name='me')
    f = m.bone('mae_r', 'body', (5.6, -.4, -6.4))
    foil(f, [(4.6, -.3, -8.2), (10, -.4, -10.4), (16.6, -.6, -7.6), (20.6, -.8, -.6)], [(5.2, -.3, -3.8), (9.6, -.4, -4.8), (14.6, -.6, -2.8), (19.6, -.8, .6)], 1.3, uroko(), n=6, density=2, name='hire')
    g = m.bone('ushiro_r', 'body', (4.0, -.4, 7.0))
    foil(g, [(3.2, -.3, 6.0), (6.4, -.4, 7.4), (8.8, -.5, 10.6), (9.2, -.5, 13.6)], [(2.4, -.3, 8.8), (4.4, -.4, 10.6), (6.8, -.5, 13.0), (8.8, -.5, 14.2)], .9, uroko(), n=4, density=2, name='hire')
    both(m)
    return m


def umi_kame_clips():
    w = Moves('umi_kame/oyogu', 34, 'loop', (4, 4))
    w.wave('mae_r', (16, 10, 40), 1, harm=.2, mid=(0, 4, -6)).wave('mae_l', (16, -10, -40), 1, harm=.2, mid=(0, -4, 6)).wave('ushiro_r', (6, 0, 10), 1, .3).wave('ushiro_l', (6, 0, -10), 1, .3)
    w.wave('body', (4, 0, 0), 1, .25).wave('body_pos', (0, 1.4, 0), 1, .5).wave('head', (5, 0, 0), 1, .7)
    return [w]


# ================================================================ 海割り: 空から落ちる真鯛
TAI = P.Ramp(0x8C1C22, 0xE8604C, 0xFFD9B4, steps=14)


@layer
def tai_hada(c):
    """桜色の背、銀の腹。背に青い星"""
    y, z = c.P[..., 1], c.P[..., 2]
    c.base(TAI, .5)
    c.tone[:] = .40 + .30 * smoothstep(3.0, -4.6, y) + (c.n3(.6, 3, 2) - .5) * .10
    q, r = z / 1.15, y / .95
    f = np.hypot((q + .5 * (np.floor(r) % 2)) % 1 - .5, r % 1 - .5)
    c.tone += np.where(f > .52, -.08, 0) * (z > -5)
    c.put(0x7FD6F0, (c.n3(1.5, 9) > .80) & (y > .6) & (z > -5))
    c.edge = .9


def umi_tai():
    m = Model('jutsu/umi_tai', density=3, seed=43, max_size=256)
    b = m.bone('body')
    F = Form([(-9.4, -1.0, .5, .7, .7, 0), (-8.0, -.6, 1.5, 2.0, 1.7, 0), (-5.4, 0, 2.2, 4.2, 3.2, 0), (-2.0, .2, 2.4, 5.2, 4.0, 0), (2.0, .2, 2.0, 4.2, 3.6, 0), (3.6, .2, 1.8, 3.5, 3.1, 0)])
    F.loft(b, tai_hada(), segs=14, density=4, name='mi')
    t = m.bone('o', 'body', (0, .1, 3.2))
    Form([(2.4, .2, 1.95, 4.0, 3.5, 0), (5.2, .1, 1.3, 2.5, 2.3, 0), (8.2, 0, .6, 1.2, 1.2, 0), (9.6, 0, .4, 1.4, 1.4, 0)]).loft(t, tai_hada(), segs=12, density=4, name='mi')
    fm = P.flat(TAI, .36, edge=.9) + add(lambda c: .22 * (np.sin(c.U * 34) > .2) + .16 * (c.V > .8))
    foil(t, [(0, .2, 8.4), (0, 2.6, 9.8), (0, 4.8, 12.2), (0, 6.2, 14.6)], [(0, 0, 10.2), (0, 1.4, 11.2), (0, 3.4, 12.8), (0, 5.8, 15.0)], .5, fm, n=5, normal=(1, 0, 0), density=4, name='obire')
    foil(t, [(0, -.2, 8.4), (0, -2.4, 9.8), (0, -4.4, 12.0), (0, -5.6, 14.2)], [(0, 0, 10.2), (0, -1.4, 11.2), (0, -3.2, 12.6), (0, -5.2, 14.6)], .5, fm, n=5, normal=(1, 0, 0), density=4, name='obire')
    foil(b, [(0, 4.4, -4.6), (0, 7.8, -4.2), (0, 8.2, -.6), (0, 6.6, 3.4)], [(0, 4.8, -1.0), (0, 5.2, .6), (0, 4.8, 2.2), (0, 3.8, 4.4)], .5, fm, n=6, normal=(1, 0, 0), density=4, name='sebire')
    foil(b, [(0, -3.0, .6), (0, -5.4, 1.6), (0, -5.4, 3.2), (0, -4.4, 4.4)], [(0, -3.0, 3.0), (0, -3.8, 3.8), (0, -3.6, 4.4), (0, -3.6, 4.9)], .4, fm, n=4, normal=(1, 0, 0), density=4, name='shiribire')
    p = m.bone('mune_r', 'body', (2.2, -.8, -3.4))
    foil(p, [(2.1, -.4, -3.6), (3.4, -.8, -2.4), (4.4, -1.6, -.6), (4.6, -2.4, 1.0)], [(2.1, -1.6, -3.0), (2.8, -2.2, -1.8), (3.6, -2.6, -.4), (4.4, -2.7, 1.2)], .3, fm, n=4, normal=(1, 0, .4), density=4, name='munabire')
    e = m.bone('me_r', 'body', (0, 0, 0))
    dome(e, F.at(-6.4, 112, -.02), F.n(-6.4, 112), .95, .95, P.flat(P.Ramp(0x8A5A10, 0xF4C84A, 0xFFF6C8), .6), bulge=.35, seg=4, density=8, name='me')
    dome(e, F.at(-6.4, 112, .24), F.n(-6.4, 112), .56, .56, P.flat(P.Ramp(0x05060C, 0x10121C, 0x40485C), .4), bulge=.35, seg=3, density=8, name='hitomi')
    both(m)
    return m


def umi_tai_clips():
    # 跳ねる: 尾で地を打って身を反らす。0〜9 で一度
    h = Moves('umi_tai/haneru', 12, 'loop', (1, 1))
    h.k(0, body=(0, 14, 0), o=(0, 30, 0)).k(3, 'inout_sine', body=(0, -16, 0), o=(0, -38, 0)).k(6, 'inout_sine', body=(0, 14, 0), o=(0, 34, 0)).k(9, 'inout_sine', body=(0, -10, 0), o=(0, -24, 0)).k(12, 'inout_sine', body=(0, 14, 0), o=(0, 30, 0))
    h.s(0, mune=(0, 0, 0)).s(4, 'inout_sine', mune=(0, 40, 0)).s(8, 'inout_sine', mune=(0, 6, 0)).s(12, 'inout_sine', mune=(0, 0, 0))
    return [h]


# ================================================================ 海割り: 海の底
@layer
def sango_hada(c, r):
    c.base(r, .5)
    c.tone[:] = .34 + .42 * smoothstep(0, 1, c.V) + (c.n3(.8, 3, 2) - .5) * .22
    c.tone += np.where(c.n3(1.9, 5) > .74, .20, 0)
    c.edge, c.ao = .6, .8


AKA = P.Ramp(0x6A1230, 0xE2476A, 0xFFD0C4, steps=12)
DAI = P.Ramp(0x7A2C12, 0xF08A3C, 0xFFE9B0, steps=12)
MURA = P.Ramp(0x2E1650, 0x8A5CC8, 0xEBD6FF, steps=12)
MO = P.Ramp(0x0C2C20, 0x2E7A4C, 0xB6E08A, steps=12)


def umi_sango(kind):
    m = Model('jutsu/umi_sango_' + kind, density=2, seed=44 if kind == 'a' else 45, max_size=256)
    b = m.bone('ne')
    rg = np.random.default_rng(5 if kind == 'a' else 9)
    if kind == 'a':
        # 枝珊瑚: 太い根から二又に分かれ続ける赤い枝。横に小さな橙の群れ
        def grow(p, d, r, n, mat, par):
            q = p + d * (4.6 + 1.6 * rg.random()) * (.55 + .16 * n)
            k = p * .45 + q * .55 + V(rg.uniform(-.6, .6), .4, rg.uniform(-.6, .6))
            par.tube([p, k, q], [r, r * .86, r * .72], sango_hada(mat), segs=6, n=4, density=2, name='eda')
            if n <= 0:
                dome(par, q, norm(q - k), r * .95, r * .95, P.flat(P.Ramp(0xC46070, 0xFFD8CC, 0xFFFFFF), .6), bulge=.9, seg=3, density=2, name='saki')
                return
            for s in (-1, 1):
                a = rg.uniform(.35, .75) * s
                t = norm(d + V(math.cos(n * 1.9), .35, math.sin(n * 1.9)) * a)
                grow(q - d * r * .4, t, r * .72, n - 1, mat, par)
        for i, (x, z, l) in enumerate(((0, 0, 3), (-3.4, 2.6, 2), (3.8, 1.6, 2))):
            grow(V(x, -1, z), norm(V(x * .10, 1, z * .10)), 1.7 if i == 0 else 1.2, l, AKA, b)
        for i in range(5):
            a = i * 1.3
            grow(V(6 * math.cos(a), -1, 6 * math.sin(a)), norm(V(math.cos(a) * .4, 1, math.sin(a) * .4)), .9, 1, DAI, b)
    else:
        # 扇珊瑚: 網目の大きな紫の扇と、丸い脳珊瑚、揺れる藻
        def fan(c):
            c.base(MURA, .5)
            u, v = c.U * 2 - 1, 1 - c.V
            a, r = np.arctan2(u, v + .05), np.hypot(u, v + .05)
            w = np.abs(((a * 7 + .8 * np.sin(r * 9)) % 1) - .5)
            n = np.abs(((r * 9 + .6 * np.sin(a * 11)) % 1) - .5)
            c.tone[:] = .42 + .25 * r
            keep = (w > .36) | (n > .38) | (np.abs(a) < .05)
            c.a[~(keep & (r < .98 + .05 * np.sin(a * 23)))] = 0
        for i, (rot, s, x, z) in enumerate(((0, 1, 0, 0), (64, .7, 3.2, 3.4), (-50, .6, -4.4, 2.6))):
            q = m.bone(f'ougi{i}', 'ne', (x, 0, z), rot=(0, rot, 0), dyn=dict(stiff=.35, damp=.8, grav=0, drag=.4, limit=[14, 4, 14]))
            w, h = 15 * s, 17 * s
            q.surface([[(x + (j / 6 - .5) * w, (1 - i2 / 5) * h - .6, z + 1.4 * math.sin(j / 6 * math.pi) * s) for j in range(7)] for i2 in range(6)], L(fan), two_sided=True, density=3, name='ougi')
        for x, z, r in ((-5.6, -3.4, 3.2), (4.8, -4.2, 2.2), (.6, -5.2, 1.7)):
            b.lathe([(r * math.sin(t), r * .8 * math.cos(t)) for t in np.linspace(0, 1.75, 6)], sango_hada(DAI) + strokes(7, .20, .5), center=(x, 0, z), segs=10, density=3, name='nou')
        for i in range(6):
            a = i * 1.05 + .4
            p = V(6.8 * math.cos(a), -.4, 5.6 * math.sin(a))
            k = m.bone(f'mo{i}', 'ne', p, dyn=dict(stiff=.10, damp=.86, grav=-.1, drag=.6, limit=[34, 20, 34]))
            tuft(k, p, p + V(rg.uniform(-2, 2), 11 + 5 * rg.random(), rg.uniform(-2, 2)), 2.2, P.flat(MO, .5) + add(lambda c: .3 * (1 - c.V) - .2 * (np.abs(c.U - .5) < .12)), normal=(math.cos(a), 0, math.sin(a)), sway=1.4 * (-1) ** i, n=6, density=2, name='mo')
    return m


@layer
def yaki(c):
    """焼き締めの肌に、海の藻と藤壺の白"""
    c.base(P.Ramp(0x2A1A16, 0x8A5A3E, 0xE0B48C, steps=14), .45)
    y = c.P[..., 1]
    c.tone[:] = .42 + .12 * np.sin(y * 2.6 + c.n3(.3, 2) * 2) * .5 + (c.n3(.35, 4, 3) - .5) * .34
    m = c.n3(.28, 13, 2) + .02 * (8 - y) > .62
    c.fill(MO, m, .36 + .4 * c.n3(.9, 6))
    c.fill(P.Ramp(0x8C9AA0, 0xDCE6E2, 0xFFFFFF), c.n3(.9, 17, 1) > .82, .6)


def umi_tsubo():
    m = Model('jutsu/umi_tsubo', density=3, seed=46, max_size=256)
    b = m.bone('tsubo', None, (0, 0, 0), rot=(0, 0, 0))
    prof = [(2.6, 0), (4.4, 1.6), (6.4, 5.2), (6.8, 8.4), (5.6, 11.4), (3.4, 13.0), (2.9, 14.0), (3.6, 15.0), (3.9, 15.4), (3.1, 15.3), (2.4, 14.0), (2.6, 12.6)]
    b.lathe(prof, yaki(), segs=14, density=3, name='tsubo')
    b.lathe([(2.5, 13.2), (0, 13.0)], P.flat(P.Ramp(0x05060A, 0x0A0C12, 0x1A1E28), .3), segs=10, density=1, name='yami')
    b.torus((0, 12.2, 0), 4.7, .5, P.rope('wara'), segs=16, ring=5, axis='y', density=3, name='nawa')
    for a in (40, 200):
        t = math.radians(a)
        dome(b, (6.7 * math.cos(t), 7.4, 6.7 * math.sin(t)), (math.cos(t), 0, math.sin(t)), 1.1, 1.1, P.flat(P.Ramp(0x8C9AA0, 0xDCE6E2, 0xFFFFFF), .6) + add(lambda c: -.6 * (np.hypot(c.U - .5, c.V - .5) < .17)), bulge=1.0, seg=3, density=4, name='fujitsubo')
    return m


@layer
def umi_ishi(c):
    c.base(P.Ramp(0x1C2A30, 0x6E8488, 0xD4E4DC, steps=14), .5)
    c.tone[:] = .48 + (c.n3(.4, 1, 3) - .5) * .40
    m = c.n3(.24, 7, 2) + .012 * (30 - c.P[..., 1]) > .66
    c.fill(MO, m, .34 + .4 * c.n3(.8, 6))
    c.edge = 1.2


def umi_tourou():
    """沈んだ春日の灯籠: 基礎・竿・中台・火袋・笠・宝珠"""
    m = Model('jutsu/umi_tourou', density=2, seed=47, max_size=256)
    b = m.bone('e')
    s = umi_ishi()
    b.lathe([(7.2, -2), (7.2, 1.4), (5.6, 2.6), (3.2, 3.4)], s, segs=6, smooth=False, caps=(False, False), name='kiso')
    b.lathe([(2.5, 3), (2.3, 9.2), (3.0, 9.8), (3.0, 11.0), (2.3, 11.6), (2.5, 18)], s, segs=10, name='sao')
    b.lathe([(2.4, 17.6), (5.4, 20.0), (6.4, 20.6), (6.4, 22.2), (4.4, 22.4)], s, segs=6, smooth=False, name='chuudai')
    for i in range(6):
        a = math.radians(30 + 60 * i)
        b.cbox((4.0 * math.sin(a), 25.6, 4.0 * math.cos(a)), (1.3, 6.8, 1.3), s, name='hashira')
    b.cbox((0, 25.6, 0), (4.6, 6.4, 4.6), P.flat(P.Ramp(0x04080C, 0x0A141A, 0x22343A), .35), name='hibukuro')
    b.lathe([(4.2, 28.6), (9.2, 29.0), (9.8, 30.4), (6.2, 32.4), (3.2, 34.6), (1.6, 35.2)], s, segs=6, smooth=False, name='kasa')
    b.lathe([(1.5, 35), (2.3, 36.4), (1.9, 38.0), (.2, 40)], s, segs=8, name='houju')
    rg = np.random.default_rng(3)
    for i in range(7):
        a = i * .9
        r = 8.6 if i % 2 else 5.4
        p = V(r * math.cos(a), 29.4 if i % 2 else 21.4, r * math.sin(a))
        k = m.bone(f'mo{i}', 'e', p, dyn=dict(stiff=.12, damp=.85, grav=.2, drag=.6, limit=[30, 20, 30]))
        tuft(k, p, p + V(rg.uniform(-1, 1), -8 - 5 * rg.random(), rg.uniform(-1, 1)), 2.0, P.flat(MO, .5) + add(lambda c: .25 * c.V - .2 * (np.abs(c.U - .5) < .12)), normal=(math.cos(a), 0, math.sin(a)), sway=1.0 * (-1) ** i, n=5, density=2, name='mo')
    return m


# ================================================================ 大水車
@layer
def mokume(c, axis='x', tone=.46, seed=0):
    """水に透ける木目。明るい筋は水の照り、暗い筋は年輪。角は濡れて光る"""
    c.base(GREY, tone)
    al, ac = (c.t, c.s) if axis == 'y' else (c.s, c.t)
    q = np.stack([ac * .55, al * .045, ac * 0 + seed], -1)
    n = noise(q, 1.0, c.seed_mat + seed)
    k = (n * 6 + ac * .22) % 1
    c.tone += np.where(k < .22, -.16, np.where(k > .84, .16, 0)) + (n - .5) * .16
    c.edge = 1.6


def suisha():
    """輪は八枚の継ぎ板、蜘蛛手は軸を挟む八本、桶は十二。二枚だけ新しい板が混じり、回っているのが分かる"""
    m = Model('jutsu/suisha', density=2, seed=52, max_size=512)
    b = m.bone('wa')
    X = 12.2
    # 軸: 八角の太い芯、鉄の帯、木口
    b.lathe([(0, -18.4), (3.9, -18.4), (4.4, -17.6), (4.4, 17.6), (3.9, 18.4), (0, 18.4)], mokume('x', .40), axis='x', segs=8, smooth=False, density=2, name='jiku')
    for x in (-16.2, -9.4, 9.4, 16.2):
        b.lathe([(4.5, x - .9), (5.3, x - .7), (5.3, x + .7), (4.5, x + .9)], P.flat(GREY, .22) + add(lambda c: .34 * (np.abs(c.V - .35) < .10)), axis='x', segs=8, smooth=False, density=2, name='tetsu')
    for sx in (-1, 1):
        x = sx * X
        # 蜘蛛手: 二本ずつ軸を挟んで渡る
        for i in range(4):
            for q in (-1, 1):
                b.cbox((x + sx * (-1.2 + .95 * i), 0, q * 3.6), (.9, 55, 2.7), mokume('y', .42 + .05 * (i % 2), 10 * i + q), rot=(45 * i, 0, 0), pivot=(0, 0, 0), name='kumode')
        # 輪の板: 継ぎ目に隙間と段
        for i in range(8):
            t = .64 if i in (2,) else .46 + .035 * (i % 2)
            b.lathe([(25.2, x - 1.5), (31.6 + .25 * (i % 2), x - 1.5), (31.6 + .25 * (i % 2), x + 1.5), (25.2, x + 1.5), (25.2, x - 1.5)], mokume('x', t, 30 + i), axis='x', segs=5, arc=(45 * i + 1.2, 45 * i + 43.8), smooth=False, density=2, name='wa')
            a = math.radians(45 * i)
            for d in (-3.0, 3.0):                                         # 継ぎ目を留める楔
                r = a + math.radians(d * 1.4)
                b.cbox((x + sx * 2.0, -28.4, 0), (1.2, 1.6, 1.6), P.flat(GREY, .78), rot=(45 * i + d * 1.4, 0, 0), pivot=(0, 0, 0), name='kusabi')
        b.lathe([(14.6, x - .9), (17.4, x - .9), (17.4, x + .9), (14.6, x + .9), (14.6, x - .9)], mokume('x', .38, 60), axis='x', segs=24, smooth=False, density=2, name='uchiwa')
    # 桶: 底で口が後ろを向く
    for i in range(12):
        R = dict(rot=(30 * i + 7, 0, 0), pivot=(0, 0, 0), density=2)
        t = .66 if i == 5 else .50 + .03 * (i % 3)
        b.cbox((0, -27.0, -.6), (2 * X - 3.4, 10.4, 1.3), mokume('x', t, 70 + i), name='hane', **R)
        b.cbox((0, -31.2, 3.6), (2 * X - 3.4, 1.2, 8.4), mokume('x', t + .06, 90 + i), name='soko', **R)
        b.cbox((0, -22.4, 2.6), (2 * X - 3.4, 1.1, 6.0), mokume('x', t - .05, 110 + i), name='uchi', **R)
    return m


BEASTS = {'suisha': (suisha, lambda: [], None, 'water'),
          'umi_kujira': (umi_kujira, umi_kujira_clips, None, 'water'), 'umi_kame': (umi_kame, umi_kame_clips, None, 'water'), 'umi_tai': (umi_tai, umi_tai_clips, None, None),
          'umi_sango_a': (lambda: umi_sango('a'), lambda: [], None, None), 'umi_sango_b': (lambda: umi_sango('b'), lambda: [], None, None),
          'umi_tsubo': (umi_tsubo, lambda: [], None, None), 'umi_tourou': (umi_tourou, lambda: [], None, None)}


def view(name, out, size=(560, 460)):
    from nk import render as R
    build, clips, _, ramp = BEASTS[name]
    m = build()
    m.finish()
    os.makedirs(out, exist_ok=True)
    me = fx_mesh(m, ramp) if ramp else R.Mesh(m)
    lo, hi = R.bounds(me)
    c, r = (lo + hi) / 2, np.linalg.norm(hi - lo) / 2
    d = r / math.tan(math.radians(17)) * .72
    bg = (R.rgb(0x3A4A58), R.rgb(0x18222C))
    ims = [R.render([(me,)], R.Cam(y, p, d, c, 34), size, ground=False, bg=bg) for y, p in ((35, 12), (90, 0), (150, 14), (20, -40), (0, 4), (60, 60))]
    R.grid(ims, 3, f'{out}/{name}_turn.png')
    for k in clips():
        js = k.clip()
        ts = [k.length * i / 8 for i in range(8)]
        me2, ps, _ = R._frames(me, js, ts)
        R.grid([R.label(R.render([(me2, q)], R.Cam(50, -14, d, c, 34), (420, 320), ground=False, bg=bg), f't={t:.1f}', fill=(230, 220, 200)) for t, q in zip(ts, ps)], 4, f'{out}/{name}_{k.path.split("/")[-1]}.png')
    print('view', name)


if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.view = view
    B.main(sys.argv[1:])
