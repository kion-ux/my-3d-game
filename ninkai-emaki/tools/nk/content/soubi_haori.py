"""属性の羽織。五つの系統の織り柄を背負う、背割りの羽織。腰から下は布の物理(client/item/soubi/HaoriSuso.java)。
柄は soubi_monyou.py。発光の絵(_glow_0〜11)は、糸の上を光が流れるこまで、ここの export が位相の絵から作る。"""
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from .. import ASSETS
from ..model import V
from ..paint import *
from . import soubi_kit as K
from . import soubi_monyou as M
from .soubi_kit import SPAN, pleat, wear

FONT = os.path.join(ASSETS, 'font/midashi.ttf')
PREVIEW = '--sheet' in sys.argv     # 並べて見る時は、流れる光の1こまを塗っておく


def span(c, side_w, back=3.1):
    """背の中心から脇を回って前へ、続けて測った距離"""
    x, z = c.P[..., 0], c.P[..., 2]
    sg = np.where(x < 0, -1, 1)
    a = np.abs(x)
    s = {'s': a, 'e': side_w + (back - z), 'w': side_w + (back - z), 'n': side_w + 2 * back + (side_w - a), 'u': a, 'd': a}[c.face]
    return s * sg


def ori(el, side_w=5.0, tone=.5, seed=0, tate=True):
    """織り柄の布。糸の所には、発光の絵のもと（R=位相, A=強さ）を置く"""
    ground, second, thread = 'ha_' + el, 'ha_' + el + '2', 'ito_' + el

    def fn(c):
        s, y = span(c, side_w), c.P[..., 1]
        if c.face == 'u':
            y = 24.4 + (c.P[..., 2] * .5)
        reg, dt = M.region(el, s, y)
        c.fill(second, reg, .46)
        c.tone[(reg | (el == 'iwao'))] += dt[(reg | (el == 'iwao'))]
        if el == 'ikazuchi':
            c.tone[reg] -= .04
        m, ph, d = M.weave(el, s, y)
        c.tone[(m < .5) & (d < .55)] -= .07
        on = m >= .5
        c.fill(thread, on, .50)
        c.tone[on & ((c.si + c.ti) % 2 == 0)] += .14
        if PREVIEW:
            q = M.colour(ph, on * .9, el, 2)
            c.glow[on], c.ga[on] = q[on][:, :3], q[on][:, 3] * .6
            return
        c.glow[on] = np.stack([ph, ph * 0, ph * 0], -1)[on]
        c.ga[on] = .9
    return cloth(ground, fold=.85, weave=.4, seed=seed, tone=tone) + L(fn)


def fuchi(el, w=.45, sides='b'):
    def fn(c):
        n = max(2, int(round(w * c.dens)))
        d = {'b': c.h - 1 - c.iy, 't': c.iy, 'l': c.ix, 'r': c.w - 1 - c.ix}
        e = np.min([d[q] for q in sides], 0)
        c.fill('ito_' + el, e < n, .42)
        c.tone[(e < n) & ((c.ix + c.iy) % 3 == 0)] += .2
        c.fill('kuro', e == n, .35)
        c.ga[e <= n] = 0
    return L(fn)


def mon(el, cy=20.9, r=2.85):
    """背の紋。白抜きの丸に、系統の一字"""
    n = 160
    im = Image.new('L', (n, n))
    f = ImageFont.truetype(FONT, 140 if el == 'ikazuchi' else 122)
    ImageDraw.Draw(im).text((n / 2, n / 2 + 1), M.KANJI[el], font=f, fill=255, anchor='mm', stroke_width=1 if el == 'ikazuchi' else 5)
    g = np.asarray(im, float) / 255

    def fn(c):
        if c.face != 's':
            return
        x, y = c.P[..., 0], c.P[..., 1] - cy
        q = np.hypot(x, y)
        inn = q < r
        c.fill('washi', inn, .62)
        c.ga[q < r + .3] = 0
        c.fill('kuro', (q >= r) & (q < r + .28), .3)
        # 背から見ると本人の右(+X)が画面の右
        u = np.clip(((x / (r * .80) + 1) / 2 * n).astype(int), 0, n - 1)
        v = np.clip(((-y / (r * .80) + 1) / 2 * n).astype(int), 0, n - 1)
        k = (g[v, u] > .5) & (np.maximum(np.abs(x), np.abs(y)) < r * .8)
        c.fill('ha_' + el, k & inn, .22)
    return L(fn)


def haori(el):
    def make(k):
        m = k.m
        ch, to, a, f = m['chest'], m['torso'], m['arm_r'], m['forearm_r']
        eri = cloth('ha_' + el, fold=.3, tone=.22)

        def front(c):
            if c.face == 'n':
                c.a[np.abs(c.s) < 2.3 + np.clip(20.5 - c.P[..., 1], 0, 9) * .05] = 0
            if c.face == 'u':
                c.a[(np.abs(c.P[..., 0]) < 2.6) & (c.P[..., 2] < 2.2)] = 0
        W = 5.16
        ch.taper((-W, 17.9, -3.14), (W, 24.5, 3.14), {'d': None, '*': ori(el, W) + L(front) + (mon(el, 21.2, 3.3) if K.ICON else mon(el))}, top=(1.03, 1.0), occlude=False, name='haori')
        to.taper((-W, 11.7, -3.14), (W, 18.25, 3.14), {'d': None, 'u': None, '*': ori(el, W, seed=2) + L(front)}, occlude=False, name='haori')
        if K.ICON:       # 品の絵にだけ、裾も立体で付ける
            to.taper((-W, .8, -3.14), (W, 12.0, 3.14), {'d': None, 'u': None, '*': ori(el, W, seed=5) + L(front) + fuchi(el, .8, 'b')}, bottom=(1.22, 1.3), occlude=False, name='suso')
        # 袖。肘から先で大きく袋に広がり、袂は腕を前へ上げると下へ垂れる側（背の側）へ伸びる
        a.taper((3.55, 17.6, -2.95), (9.25, 24.55, 2.95), {'d': None, 'w': None, '*': ori(el, 5.4, seed=3)}, top=(1.0, .94), occlude=False, name='sode_ue')
        f.taper((2.75, 13.35, -3.0), (9.45, 19.2, 5.7), {'d': cloth('ha_' + el, fold=.6, tone=.18), 'u': None, '*': ori(el, 5.4, seed=4) + fuchi(el, .5, 'b')}, top=(.92, .70), shift=(0, -1.25), occlude=False, name='sode_shita')
        # 襟。首の後ろを低く回り、前を真っすぐ裾まで落ちる
        ne = [(-3.0, 23.7, -3.1), (-4.6, 23.7, -1.2), (-4.6, 23.6, 2.6), (-3.4, 23.2, 3.1), (3.4, 23.2, 3.1), (4.6, 23.6, 2.6), (4.6, 23.7, -1.2), (3.0, 23.7, -3.1)]
        tp = [(-2.7, 25.1, -3.5), (-4.9, 25.5, -1.6), (-5.05, 25.7, 3.3), (-3.6, 25.8, 4.75), (3.6, 25.8, 4.75), (5.05, 25.7, 3.3), (4.9, 25.5, -1.6), (2.7, 25.1, -3.5)]
        ch.surface([tp, ne], eri + hem('ito_' + el, .3, sides='t'), smooth=False, two_sided=False, name='eri')
        q = V(.94, 1, .92)
        ch.surface([[V(p) * q for p in tp[::-1]], [V(p) * q for p in ne[::-1]]], cloth('washi', fold=.3, tone=.45), smooth=False, two_sided=False, name='eri_ura')
        ch.surface([tp, [V(p) * q for p in tp]], cloth('ito_' + el, fold=.2), smooth=False, two_sided=True, name='eri_fuchi')
        for s in (1, -1):
            for b, lap in ((ch, [[(1.75, 25.0, -3.45), (3.6, 24.75, -3.45)], [(1.95, 21.4, -3.5), (3.75, 21.4, -3.5)], [(2.15, 18.0, -3.48), (3.9, 18.0, -3.48)]]),
                           (to, [[(2.15, 18.1, -3.48), (3.9, 18.1, -3.48)], [(2.35, 14.6, -3.46), (4.05, 14.6, -3.46)], [(2.5, 11.7, -3.44), (4.2, 11.7, -3.44)]])):
                g = np.array(lap) * V(s, 1, 1)
                g = g[:, ::-1] if s > 0 else g
                b.surface(g, eri + hem('ito_' + el, .3, sides='lr'), smooth=False, name='eri_mae')

        def late():
            r = 'ito_' + el
            for s in (1, -1):
                ch.cbox((s * 2.9, 19.3, -3.72), (.7, .7, .35), steel('kin', period=3), rot=(0, 0, 45), name='kan')
                ch.tube([(s * 2.8, 19.25, -3.85), (s * 1.4, 18.5, -4.1), (0, 18.35, -4.1)], .2, rope(r, pitch=.7), segs=5, n=3, smooth=False, name='himo')
            ch.cbox((0, 18.35, -4.15), (.9, .9, .55), rope(r, pitch=.6), rot=(0, 0, 45), name='himo')
            k.tassel('fusa_a', 'chest', (.32, 18.05, -4.2), 1.8, .34, r, cord=.6)
            k.tassel('fusa_b', 'chest', (-.32, 18.05, -4.2), 1.8, .34, r, cord=1.1)
        k.late.append(late)
    return make


for _el in M.ELS:
    wear('haori_' + _el, density=4, max_size=512, after=lambda m, el=_el: koma(m, el))(haori(_el))


def koma(m, el):
    """位相の絵を、流れる光のこまへ直す"""
    p = os.path.join(ASSETS, f'textures/nk/{m.path}_glow.png')
    raw = np.asarray(Image.open(p).convert('RGBA'), float) / 255
    for i, o in enumerate(M.frames(raw, el)):
        Image.fromarray((np.clip(o, 0, 1) * 255 + .5).astype(np.uint8)).save(p[:-4] + f'_{i}.png', optimize=True)
        if i == 0:
            Image.fromarray((np.clip(o, 0, 1) * 255 + .5).astype(np.uint8)).save(p, optimize=True)
