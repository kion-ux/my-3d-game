"""墨の龍（円相・墨龍）。背は濃墨のたらし込み、顎の下は塗り残した紙、鬣だけが朱の筆の穂。目は熾火。尾の先は大筆の穂先。

    tools/dev/heavy.sh python3 tools/nk/content/fx_bokuryuu.py [--view 出力先 [--quick]]

頭と尾は固有の色を持つので FxModel#plain で描く。胴の皮は濃淡だけで、術の側の墨の色階段（BOKU）で染める。
頭の約束は炎龍・水龍と同じ: 原点が首、頭は -Z、胴の半径 6px。
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk import render as R
from nk.content.fx_beasts import Form, add, both, ryuu_clips
from nk.content.fx_sumi import KAMI, KOI, SHU, USU, kegawa
from nk.content import fx_sumi
from nk.fxkit import *
from nk.fxkit import _hash1, _seg_dist
from nk.mathx import bezier, noise, norm, smoothstep
from nk.model import Model, V
from nk.paint import layer

OKI = (0x7A1606, 0xFF7A1E, 0xFFF0B8)         # 熾火の目
KUCHI = (0x22060A, 0x7C1A16, 0xC8462E)       # 口の中の朱


@layer
def sen(c, pts, w=.4, r=KAMI, tone=.72, fade=.25):
    """面取り筆の一本線。両端が細り、途中で掠れる"""
    q = bezier(np.asarray(pts, float), (len(pts) - 1) * 8) if 2 < len(pts) < 12 else np.asarray(pts, float)
    (d, t), (d2, t2) = _seg_dist(c.P, q), _seg_dist(c.P, q * V(-1, 1, 1))
    d, t = np.minimum(d, d2), np.where(d < d2, t, t2)
    q = noise(c.P * 1.6, 1, 77) - .5
    m = d < w * (1 - .7 * np.abs(t * 2 - 1) ** 2.2) * (1 + q * 1.5)
    c.fill(r, m, None)
    c.tone = np.where(m, tone + q * .3, c.tone)


@layer
def ho(c, root=.10, tip=.78, r=SHU, wet=.0):
    """筆の穂。根元は墨を含んで暗く、毛の筋が先へ通る。先端だけ墨に濡れる（wet>0）"""
    c.base(r, .5)
    t = c.V
    x = np.abs(c.U * 2 - 1)
    hair = noise(np.stack([c.U * 7.0 + c.P[..., 0] * .3, c.P[..., 1] * .10, c.V * .9], -1), 1, 41) - .5
    c.tone[:] = np.interp(t, (0, .35, 1), (root, .52, tip)) + hair * .62 - .16 * x
    if wet:
        k = t + hair * .3 > 1 - wet
        c.fill(KOI, k, None)
        c.tone = np.where(k, .35 + hair * .6, c.tone)
    c.edge, c.ao = 0, .45


def bokuryuu():
    m = Model('jutsu/bokuryuu', density=3, seed=67, max_size=1024)
    head = m.bone('head')
    jaw = m.bone('jaw', 'head', (0, -.5, -2.6))
    # 鼻面は短く厚い。額が高く張り、眉の庇が目に被さる
    up = Form([(-27.4, 3.2, 3.4, 1.7, 2.2, .34), (-26.0, 3.5, 5.0, 3.1, 3.0, .30), (-23.4, 3.1, 5.2, 3.0, 3.0, .24), (-20.0, 2.4, 4.7, 2.5, 2.7, .20), (-16.0, 2.4, 5.4, 3.2, 2.9, .18),
               (-12.0, 2.7, 6.9, 4.9, 3.2, .16), (-7.4, 2.4, 7.8, 6.0, 3.8, .12), (-2.6, 1.4, 7.4, 6.0, 4.6, .08), (1.8, .4, 6.6, 5.9, 5.4, .02), (5.0, 0, 5.9, 5.9, 5.8, 0)])
    lo = Form([(-25.4, -1.6, 2.8, .9, 1.6, .34), (-23.6, -1.8, 4.0, 1.1, 2.5, .30), (-19.0, -2.0, 4.1, 1.1, 2.3, .22), (-13.4, -2.1, 5.3, 1.3, 2.6, .16), (-7.6, -2.0, 6.9, 1.5, 3.5, .10),
               (-2.4, -1.5, 6.9, 1.6, 4.3, .06), (3.0, -.9, 5.5, 1.6, 4.8, 0)])

    @layer
    def uroko(c):
        """首に近い鱗は、一枚ずつ筆を置いた跡"""
        k = smoothstep(-7, 0, c.P[..., 2])
        c.tone += scale_field(c.P[..., 2], c.s, 3.0, 2.8, 5, .30, .10) * k

    ink = kegawa(up=-.30, flow=(0, .12, 1), dark=.52) + uroko()
    white = [sen([(1.6, 6.6, -25.6), (2.6, 5.9, -20.0), (3.6, 6.8, -14.6)], .34), sen([(4.9, 1.6, -26.4), (5.2, 1.2, -21), (5.6, 1.4, -15), (7.6, 1.0, -9), (7.6, 2.2, -3)], .42),
             sen(spiral((7.8, 2.0, -5.8), 2.5, 1.2, start=2.6), .30), sen([(0, 7.0, -24), (0, 8.4, -14)], .30, KOI, .2)]
    sk = ink
    for i in range(3):          # 鼻筋のしわ
        z = -21.6 + i * 2.2
        sk = sk + sen([(.2, 9, z - .8), (2.4, 5.4, z), (4.8, 3.0, z + 1.5)], .34, KOI, .10)
    for w in white:
        sk = sk + w
    up.loft(head, sk + shade_at((6.2, 4.6, -11.4), 3.4, -.40), segs=14, density=4, caps=(True, False), name='skull')
    jm = kegawa(up=.30, flow=(0, -.1, 1), dark=.05) + uroko() + sen([(3.6, -2.4, -24), (4.8, -2.6, -17), (6.4, -2.8, -10), (7.2, -2.2, -4)], .36, KOI, .25)
    lo.loft(jaw, jm, segs=12, density=4, caps=(True, False), name='jaw')

    # 口の中
    @layer
    def kuchi(c):
        z = c.P[..., 2]
        c.base(KUCHI, .4)
        c.tone[:] = np.interp(z, (-27, -16, -5), (.86, .55, .06)) + (noise(c.P * .7, 1, 13) - .5) * .3
        c.edge, c.ao = 0, .2
    ku = kuchi()
    head.surface([[up.at(z, a, .06) for a in (62, 36, 0, -36, -62)] for z in (-26.0, -22, -17, -11, -5)], ku, two_sided=True, occlude=False, density=2, name='palate')
    jaw.surface([[lo.at(z, a, .06) for a in (116, 146, 180, 214, 244)] for z in (-24.6, -20, -15, -10, -3)], ku, two_sided=True, occlude=False, density=2, name='bed')
    head.surface([[(-5.8, 1.8, -3.6), (5.8, 1.8, -3.6)], [(-4.0, -4.0, -3.6), (4.0, -4.0, -3.6)]], ku, two_sided=True, occlude=False, density=1, name='throat')
    tg = m.bone('tongue', 'jaw', (0, -1.4, -10))
    tm = base(.62, KUCHI) + add(lambda c: -.25 * (np.abs(c.U * 2 - 1) < .16) + .2 * (1 - c.V))
    tg.surface([[(-w, y + .25, z), (0, y - .25, z), (w, y + .25, z)] for z, y, w in ((-9, -1.0, 2.2), (-13, -.6, 2.5), (-17, -.6, 2.3), (-20.6, -1.0, 1.9), (-23.6, -.4, 1.2), (-25.4, 1.2, .5), (-25.4, 2.4, .05))], tm, two_sided=True, density=3, name='tongue')

    S = m.bone('side_r', 'head', (0, 0, 0))
    J = m.bone('jside_r', 'jaw', (0, -.5, -2.6))
    kiba = base(.70, KAMI) + add(lambda c: -.55 * (1 - smoothstep(0, .35, c.V)))
    S.horn([(3.9, .8, -24.6), (4.9, -2.8, -25.4), (4.6, -6.6, -22.8)], 1.25, kiba, segs=6, n=6, density=4, name='kiba')
    J.horn([(3.3, -1.9, -23.0), (4.2, 1.4, -24.0), (4.3, 4.8, -22.2)], 1.05, kiba, segs=6, n=6, density=4, name='kiba')
    S.horn([(5.2, .6, -13.6), (6.2, -1.8, -14.0), (6.0, -4.0, -12.4)], .85, kiba, segs=5, n=4, density=3)
    for z, l in ((-21.2, 1.9), (-19.2, 1.5), (-17.2, 1.9), (-15.4, 1.4)):
        x = up.at(z, 72)[0]
        S.horn([(x, .4, z), (x + .2, -.8, z - .1), (x + .1, -.2 - l, z + .5)], .52, kiba, segs=4, n=3, density=3)
    for z, l in ((-20.6, 1.6), (-18.4, 1.9), (-16.2, 1.6), (-14.0, 1.9), (-11.6, 1.4)):
        x = lo.at(z, 112)[0] - .1
        J.horn([(x, -1.7, z), (x + .15, -.6, z), (x + .1, -.6 + l, z + .4)], .48, kiba, segs=4, n=3, density=3)
    for x in (.9, 2.4):
        S.horn([(x, 1.0, -26.6), (x, -.3, -27.1), (x, -1.7, -26.6)], .52, kiba, segs=4, n=3, density=3)
    # 上唇のめくれ: 紙の白を残した太い一筆
    zs = np.linspace(-26.4, -7, 12)
    top = [up.at(z, 90, .25) for z in zs]
    bot = [up.at(z, 66, .9) + V(.3, -.6 - .9 * abs(math.sin(i * .95 + .4)), 0) for i, z in enumerate(zs)]
    lip = base(.45, USU) + strokes(3, .16, .9) + add(lambda c: .42 * (c.V < .3) - .22 * (c.V > .75))
    S.surface([top, [(a + b) / 2 + V(.5, .1, 0) for a, b in zip(top, bot)], bot], lip, two_sided=True, smooth=False, density=3, name='lip')
    # 鼻
    nm = base(.42, KOI) + planes(.3) + add(lambda c: .3 * (1 - c.V))
    dome(S, (3.9, 4.6, -25.4), (.75, .35, -.45), 1.9, 1.8, nm + shade_at((4.4, 4.4, -26.8), 1.2, -.75), bulge=1.5, density=4, name='ala')
    S.tube([(2.2, 6.8, -24.0), (3.6, 8.2, -22.6), (5.4, 8.0, -20.8), (5.8, 6.6, -20.0), (4.8, 6.0, -20.8)], [.4, 1.05, .95, .65, .15], nm, segs=5, n=8, smooth=False, density=3)
    dome(head, (0, 6.8, -25.6), (0, .8, -.55), 2.0, 1.6, nm, bulge=1.0, density=4, name='nosetip')

    # 目: 墨の窪みに熾火
    @layer
    def me(c):
        x, y = c.U * 2 - 1, c.V * 2 - 1
        r = np.hypot(x, y)
        c.base(OKI, .62)
        c.tone[:] = .95 - .55 * r + (noise(c.P * 1.3, 1, 3) - .5) * .2
        slit = np.abs(x - .06) < .17 * (1 - .8 * y * y)
        c.fill(KOI, slit & (r < .85) | (r > .88), None)
        c.tone = np.where(slit | (r > .88), .05, c.tone)
        c.edge, c.ao = 0, 0
    ec = up.at(-11.6, 119, .1)
    en = norm(up.n(-11.6, 119) + V(.18, -.18, -.44))
    dome(S, ec, en, 3.0, 2.3, base(.05, KOI), bulge=.7, roll=-22, seg=3, density=3, name='socket')
    dome(S, ec + en * .5, en, 2.5, 1.65, me(), bulge=.9, roll=-22, seg=4, density=6, name='eye')
    lidm = base(.30, KOI) + planes(.4)
    S.tube([ec + V(-.7, .6, -3.6), ec + V(.8, 1.35, -1.2), ec + V(1.5, 2.0, 1.2), ec + V(.9, 1.7, 4.0)], [.3, 1.15, 1.05, .15], lidm, segs=5, n=6, smooth=False, density=3)
    S.tube([ec + V(-.7, -1.1, -2.8), ec + V(.8, -2.0, -.3), ec + V(1.2, -1.2, 2.7)], [.12, .62, .12], base(.55, KAMI) + strokes(3, .3), segs=5, n=5, smooth=False, density=3)

    # 角: 掠れた一筆が後ろへ払われる。二股
    tsuno = fx_sumi.fude(0, 1, .62, KOI, .42, 1.0)
    horn = base(.22, KOI) + strokes(6, .5, 1.0) + sen([(3.4, 7.4, -5), (6.6, 13.6, 2.4), (9.4, 17.2, 11.6), (10.0, 23.0, 20.0)], .45, KAMI, .55)
    an = [(3.6, 6.6, -5.4), (5.4, 11.4, -1.0), (7.8, 14.8, 5.8), (9.6, 17.4, 13.6), (10.0, 22.6, 20.0), (8.8, 28.4, 24.4)]
    S.tube(an, [2.1, 1.85, 1.55, 1.2, .75, .04], horn, segs=6, n=15, smooth=False, density=3, name='antler')
    S.tube([(6.4, 12.6, 1.0), (9.8, 15.0, 1.6), (13.2, 18.4, 4.8), (14.4, 22.6, 9.6)], [1.25, 1.0, .65, .04], horn, segs=5, n=9, smooth=False, density=3, name='tine')
    S.tube([(9.2, 16.8, 11.6), (12.2, 18.0, 15.0), (14.0, 20.6, 19.6)], [.9, .62, .04], horn, segs=5, n=6, smooth=False, density=3, name='tine')
    for q, a, b in ((V(5.4, 11.4, -1.0), 2.9, 7.0), (V(7.8, 14.8, 5.8), 2.6, 7.4)):         # 掠れ: 角の後ろへ千切れる毛筋
        S.surface([[q + V(-.2, 1.4, -1), q + V(-.2, -1.2, .4)], [q + V(.8, 2.4, b * .5), q + V(.6, .2, b * .55)], [q + V(1.0, 4.4, b), q + V(.9, 2.8, b * 1.05)]], tsuno, two_sided=True, smooth=False, occlude=False, density=4, name='kasure')

    # 眉と鬣: 朱の筆の穂
    dy = dict(stiff=.24, damp=.80, grav=.02, drag=.62, limit=[34, 34, 30])
    red, wet = ho(), ho(wet=.22)

    def lock(name, p, q, w, sway, nrm, parent='head', d=dy, thick=.7, mat=None):
        b = m.bone(name, parent, p, dyn=dict(d))
        tuft(b, p, q, w, mat or red, normal=nrm, sway=sway, curl=.7, n=7, thick=thick, density=3, name='mane')
    for i, (p, q, w) in enumerate((((3.2, 7.2, -13.0), (8.4, 13.0, -3.0), 3.6), ((5.2, 7.0, -11.4), (13.6, 10.2, -1.8), 3.4), ((1.6, 7.4, -14.6), (3.2, 13.4, -7.6), 2.8))):
        lock(f'mayu{i}_r', V(p), V(q), w, .7 * (-1) ** i, (.2, 1, -.5))
    for r, (z, ln, w) in enumerate(((-2.4, 10.5, 3.8), (1.6, 14.0, 4.2), (5.4, 16.0, 4.0))):
        for j, a in enumerate((162, 138, 112, 86, 60)):
            if r == 0 and a < 90:
                continue
            zz = min(z, 4.8)
            p = up.at(zz, a, -.4) + V(0, 0, z - zz)
            n = up.n(zz, a)
            out = .64 - .10 * r + (.10 if j % 2 else 0)
            l = ln * (1 - .08 * abs(j - 1) + .10 * ((r + j) % 2))
            lock(f'mane{r}{j}_r', p, p + (n * out + V(0, .10, 1) * (1 - out * .35)) * l, w, .9 if (r + j) % 2 else -.9, n + V(0, 0, -.6), mat=wet if (r + j) % 3 == 0 else red)
    for i in range(5):
        z = -5.0 + i * 3.1
        h = (8.0, 10.4, 11.4, 10.4, 8.6)[i]
        lock(f'crest_{i + 1}', V(0, 5.8, z), V(0, 5.8 + h * .78, z + h * .92), 3.8, .9 if i % 2 else -.9, (1, 0, 0), thick=0, mat=wet if i % 2 else red)
    # 頬の墨の跳ね
    haneru = base(.26, KOI) + strokes(4, .4, 1.0) + add(lambda c: .3 * c.V)
    for a, b, r in (((7.6, 2.6, -4.6), (14.6, 4.0, 4.0), 1.3), ((7.6, -.4, -4.4), (14.6, -1.4, 4.8), 1.2), ((7.0, -3.0, -4.2), (12.6, -6.8, 4.0), 1.1)):
        a, b = V(a), V(b)
        (S if a[1] > -1 else J).tube([a, (a + b) / 2 + V(1.1, .5, -.4), b], [r, r * .72, .04], haneru, segs=5, n=6, smooth=False, density=3, name='cheek')
    # 顎ひげは紙の白。先が墨に濡れる
    bd = dict(dy, grav=.12)
    shiro, shiro2 = ho(.35, .95, KAMI, .30), ho(.35, .95, KAMI, .18)
    for i, (z, l) in enumerate(((-22.4, 7.6), (-18.4, 9.0), (-14.0, 7.8))):
        p = V(0, lo.at(z, 0)[1] + .3, z)
        lock(f'beard_{i + 1}', p, p + V(0, -l * .84, l * .80), 3.0, .8, (1, 0, 0), 'jaw', bd, 0, shiro)
    for i, (z, l) in enumerate(((-20.4, 6.0), (-15.0, 6.6), (-9.6, 6.6))):
        p = lo.at(z, 42, -.2)
        lock(f'beard{i}_r', p, p + V(l * .36, -l * .62, l * .86), 2.5, -.7, (.8, -.4, -.2), 'jaw', bd, .3, shiro2)
    # 髭: 細筆の長い一本線
    P_ = bezier([(4.6, 3.6, -25.0), (9.4, 1.6, -25.4), (14.0, 2.6, -19.4), (15.4, 6.2, -11.0), (16.0, 5.4, -2.0), (19.4, 2.0, 7.0), (21.6, 4.0, 17.0), (19.6, 8.6, 27.0)], 35)
    wm = base(.18, KOI) + strokes(2, .3)
    prev = 'head'
    for i in range(5):
        a, b = i * 7, i * 7 + 7
        prev = m.bone(f'whisker{i}_r', prev, P_[a], dyn=dict(stiff=.34 - .05 * i, damp=.84, grav=.03, drag=.70, limit=[30, 34, 30])).name
        r0, r1 = .80 - .15 * i, .80 - .15 * (i + 1)
        m[prev].tube(P_[a:b + 1], [r0, max(r1, .04)], wm, segs=4, n=7, smooth=False, cap=False, density=2, name='whisker')
    both(m)
    m.locator('mouth', 'head', (0, -.6, -24))
    m.locator('throat', 'head', (0, -.6, -8))
    m.locator('eye_r', 'head', ec + en)
    m.locator('eye_l', 'head', (ec + en) * V(-1, 1, 1))
    m.locator('whisker_r', prev, P_[-1])
    m.locator('whisker_l', prev.replace('_r', '_l'), V(P_[-1]) * V(-1, 1, 1))
    return m


def bokuryuu_o():
    """尾の先は大筆の穂。朱の結びから、墨に濡れた毛が一つにまとまって尖る。原点が付け根で +Z へ伸びる"""
    m = Model('jutsu/bokuryuu_o', density=3, seed=69, max_size=512)
    b = m.bone('tail')
    b.tube([(0, 0, -7), (0, 0, 0), (0, 0, 5)], [2.7, 2.4, 2.0], kegawa(up=-.3, dark=.5), segs=8, n=4, cap=False, density=3)
    b.torus((0, 0, 4.4), 2.3, .95, base(.5, SHU) + strokes(6, .3), segs=10, ring=5, axis='z', smooth=False, density=3)
    h = m.bone('ho', 'tail', (0, 0, 5), dyn=dict(stiff=.26, damp=.80, grav=0, drag=.6, limit=[24, 30, 24]))
    t = m.bone('saki', 'ho', (0, 0, 17), dyn=dict(stiff=.18, damp=.80, grav=0, drag=.6, limit=[34, 40, 30]))
    kara = base(.24, KOI) + strokes(9, .55, 1.3)
    h.tube([(0, 0, 4.6), (0, 0, 8), (0, 0, 12.5), (0, 0, 17.4)], [2.2, 4.0, 4.5, 3.5], kara, segs=10, n=7, cap=False, smooth=False, density=3)
    t.tube([(0, 0, 17), (0, .2, 22), (0, .9, 27), (0, 2.6, 33)], [3.6, 2.5, 1.2, .04], base(.12, KOI) + strokes(8, .4, 1.3), segs=10, n=8, smooth=False, density=3)
    for i in range(9):
        a = i * 2 * math.pi / 9 + .3
        d = V(math.cos(a), math.sin(a), 0)
        tuft(h, d * 1.9 + V(0, 0, 5.6), d * (4.6 + i % 3) + V(0, 0, 17 + 3 * (i % 2)), 2.6, ho(.10, .6, SHU if i % 3 == 0 else KOI), normal=d, sway=.6, curl=.6, n=5, thick=.4, density=3)
    m.locator('tip', 'saki', (0, 2.6, 33))
    return m


def skins():
    def hake(x, y, g):
        """鱗の上から、長い刷毛目と塗り残し"""
        h, w = x.shape
        v = np.abs(y - h / 2) / (h / 2)
        dry = pnoise(x, y * 3.2, w, .035, .32, 7)
        g = g * 1.0
        k = smoothstep(.62, .74, dry + .10 * v)
        return np.clip(g + (k * 255 * .46)[..., None] if g.ndim == 3 else g + k * 255 * .46, 0, 255)
    back_skin('jutsu/bokuryuu_se', 128, 128, pitch=16, width=17, seed=9, d=.26, keel=.12, tone=.40, flank=.16, dorsal=hake)
    belly_skin('jutsu/bokuryuu_hara', 64, 64, 4, seed=5, d=.36, lit=.84)

    def tategami(x, up, w, h):
        """朱の鬣の帯。先の尖った穂が並ぶ"""
        n = 7
        p = w / n
        t = up / h
        lean = t * t * p * .8
        k0 = np.floor((x - lean) / p) % n
        xx = ((x - lean) % p) / p
        top = .62 + .38 * _hash1(k0, 3)
        ray = np.abs(xx - .5) * 2
        hair = pnoise(x - lean, up, w, .55, .03, 9) - .5
        body = ray < np.clip(1 - t / top, 0, 1) ** .55 * 1.05 + hair * .5
        return .26 + .50 * t / top + hair * .7 - .12 * ray, body | (t < .16)
    fin_skin('jutsu/bokuryuu_tategami', 128, 48, tategami)


def bokuryuu_clips():
    return ryuu_clips('bokuryuu', 1.0)


def main(a):
    if '--view' not in a:
        bokuryuu().save()
        bokuryuu_o().save()
        skins()
        for c in bokuryuu_clips():
            c.clip().save()
        return
    out = a[a.index('--view') + 1]
    os.makedirs(out, exist_ok=True)
    ms = []
    for f in (bokuryuu, bokuryuu_o):
        m = f()
        m.finish()
        ms.append(R.Mesh(m))
    me = ms[0]
    lo, hi = R.bounds(me)
    c, r = (lo + hi) / 2, np.linalg.norm(hi - lo) / 2
    d = r / math.tan(math.radians(17)) * .66
    ims = [R.render([(me,)], R.Cam(y, p, d, c, 34), (760, 560), ground=False) for y, p in ((36, 10), (90, 4), (4, 4), (150, 25))]
    ims.append(R.render([(me,)], R.Cam(32, 4, d * .55, V(0, 2, -14), 34), (760, 560), ground=False))
    js = bokuryuu_clips()[1].clip()
    me2, ps, _ = R._frames(me, js, [9.5])
    ims.append(R.render([(me2, ps[0])], R.Cam(34, 2, d * .8, c, 34), (760, 560), ground=False))
    lo, hi = R.bounds(ms[1])
    ims.append(R.render([(ms[1],)], R.Cam(70, 14, 95, (lo + hi) / 2, 34), (760, 560), ground=False))
    R.grid(ims, 3, f'{out}/bokuryuu.png')


if __name__ == '__main__':
    main(sys.argv[1:])
