"""創造専用の秘具の立体。握り=(0,0,0)、先は -Z、上は +Y。
    python3 tools/items/souzou.py [名前…] [--sheet 出力.png]      # 立体・持ち方・品の絵(32x32)
    python3 tools/items/souzou.py kami                              # 大絵巻の紙と「皆伝」の印（textures/souzou/）
品の登録は item/souzou/SouzouItems、動きは tools/nk/content/clips_souzou.py、音は tools/audio/content/souzou.py。"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.dirname(HERE))
from nk.model import ASSETS, Model, V  # noqa: E402
from nk.paint import *  # noqa: E402,F403
from nk.paint import layer  # noqa: E402

ITEMS, SHOW = {}, {}
FUDE = f'{ASSETS}/font/fude.ttf'
KURO = (0x0B090F, 0x1D1A24, 0x7A748C)          # 黒漆
SHU = (0x6E1410, 0xC2341F, 0xF08050)           # 朱の紐
AI = (0x0E1630, 0x223262, 0x4F6FAE)            # 藍の裂
KIN = (0x7A5522, 0xC79A45, 0xF2D88A)


def P(x, y, z, rx=0, ry=0, rz=0, s=1.0, fit=False):
    d = {'pos': [x, y, z], 'rot': [rx, ry, rz], 'scale': s}
    if fit:
        d['fit'] = True
    return d


def item(show):
    def f(fn):
        ITEMS[fn.__name__] = fn
        SHOW[fn.__name__] = show
        return fn
    return f


def brush(rows, w, h, size, gap=1.0):
    """縦書きの筆の字を w×h の濃さ(0..1)に。rows=右の行から順の文字列"""
    im = Image.new('L', (w * 4, h * 4))
    d = ImageDraw.Draw(im)
    f = ImageFont.truetype(FUDE, size * 4)
    n = len(rows)
    for i, r in enumerate(rows):
        cx = (n - i - .5) * w * 4 / n
        step = size * 4 * gap
        y0 = (h * 4 - step * len(r)) / 2
        for k, ch in enumerate(r):
            d.text((cx, y0 + step * (k + .5)), ch, 255, font=f, anchor='mm')
    return np.asarray(im.resize((w, h), Image.LANCZOS), float) / 255


@layer
def stamp_mask(c, m, u, v, r='sumi', tone=.3, only=False, th=.45):
    """濃さの絵 m を、u,v(0..1) の関数で引いて塗る。only=字のほかは透かす"""
    x, y = u(c), v(c)
    ok = (x >= 0) & (x < 1) & (y >= 0) & (y < 1)
    q = np.zeros_like(x)
    q[ok] = m[(y[ok] * m.shape[0]).astype(int), (x[ok] * m.shape[1]).astype(int)]
    if only:
        c.base(r, tone)
        c.a[:] = np.where(q > th, 1, 0)
        c.edge = 0
    else:
        c.fill(r, q > th, tone)


@layer
def uzu(c, step=.34, r='washi'):
    """Z軸に巻いた紙の小口の渦"""
    c.base(r, .52)
    x, y = c.P[..., 0], c.P[..., 1]
    c.tone += np.where((np.hypot(x, y) / step + np.arctan2(y, x) / 6.283) % 1 < .42, -.24, .08)


@layer
def sunago(c, amount=.16, seed=0):
    """砂子と切箔。紙に撒いた金"""
    n = c.n3(5.2, 61 + seed)
    c.fill(KIN, n > 1 - amount, .62)
    sq = noise(np.stack([np.floor(c.s * 1.25), np.floor(c.t * 1.25), c.s * 0 + seed], -1), 1.7, 7)
    c.fill(KIN, sq > .80, .72)


def zprof(*p):
    return [(r, -z) for r, z in sorted(p, key=lambda q: q[1])]


# ---------------------------------------------------------------- 万術の大絵巻
@layer
def kinari(c):
    """垂れた紙。影になっても灰に見えない、あたたかい生成り"""
    c.base((0xB4945C, 0xE2C88C, 0xF4E2B0), .66)
    c.tone += (noise(np.stack([c.s * .5, c.t * 2.6, c.s * 0], -1), 1.0, 7) - .5) * .16


@item({'gui': P(0, 0, 0, 24, 38, -26, 1.16, True), 'firstperson_righthand': P(1.4, -.6, -3.5, 16, 34, 10, .62), 'thirdperson_righthand': P(0, .2, -1, 8, 0, 0, .92),
       'ground': P(0, 2.5, 0, 6, 0, 0, .95, True), 'fixed': P(0, 0, 0, 0, 90, 30, 1.25, True)})
def banjutsu_no_emaki(density=3):
    """軸は Z。両腕いっぱいの長さ。中ほどに紙が見え、墨の字の輪 ji_1〜3 が巡る（ItemLooks 側で回す）"""
    m = Model('item/banjutsu_no_emaki', density, seed=23, max_size=1024)
    m.tints['glow'] = 0xF2D88A
    b = m.bone('root')
    ax = dict(axis='z', segs=16, density=4)
    R, W, E = 3.2, 4.9, 11.2
    # 紙の胴。金の砂子を撒いた和紙
    b.lathe(zprof((R, -W - .3), (R + .05, 0), (R, W + .3)), paper(tone=.60) + sunago(.12), name='kami', **ax)
    for s in (-1, 1):
        z = lambda *a: zprof(*[(r, s * q) for r, q in a])
        # 藍の裂。金の雲と唐草
        b.lathe(z((R + .28, W), (R + .34, W + 1), (R + .34, E - 1), (R + .30, E)), cloth(AI, fold=.1, weave=.7, tone=.46) + karakusa(KIN, scale=3.4, seed=4 + s) + hem(KIN, .5, sides='tb', line=False), name='kire', **ax)
        # 紙の際を押さえる金の帯と、鋲
        b.lathe(z((R - .02, W - .12), (R + .46, W), (R + .52, W + .38), (R + .30, W + .72)), gold(tone=.56, period=4), name='obi', **ax)
        for k in range(8):
            a = math.radians(45 * k + 22.5)
            b.cbox((math.cos(a) * (R + .52), math.sin(a) * (R + .52), s * (W + .36)), (.42, .42, .42), gold(tone=.72, period=2), rot=(0, 0, math.degrees(a)), density=4)
        # 端の飾り金具: 猪目を透かした幅広の金と黒漆
        b.lathe(z((R + .34, E - 1.9), (R + .62, E - 1.7), (R + .66, E - .3), (R + .40, E)), gold(tone=.48, period=5) + kumo(KURO, freq=.55, seed=7, thick=.045), name='kanagu', **ax)
        for k in range(4):
            a = math.radians(90 * k + 45)
            b.cbox((math.cos(a) * (R + .72), math.sin(a) * (R + .72), s * (E - 1.0)), (.35, 1.1, 1.1), lacquer(SHU, tone=.55), rot=(0, 0, math.degrees(a)), density=4)
        b.lathe(z((.9, E + .02), (R + .40, E + .02))[::1], uzu(), smooth=False, name='koguchi', two_sided=True, **ax)
        # 軸: 黒漆に金の輪、珊瑚の玉
        b.lathe(z((1.0, E - .2), (1.05, E + .5), (1.35, E + .75), (1.35, E + 1.1), (1.0, E + 1.4), (.92, E + 2.6)), lacquer(KURO, tone=.42, at=.3), name='jiku', **ax)
        b.lathe(z((.94, E + 2.4), (1.5, E + 2.6), (1.62, E + 3.0), (1.3, E + 3.4)), gold(tone=.55, period=3), name='jiku_kin', **ax)
        b.lathe(z((1.2, E + 3.3), (1.45, E + 3.9), (1.25, E + 4.6), (.65, E + 5.0), (.02, E + 5.1)), lacquer((0x7A1512, 0xD23A24, 0xFF9A78), tone=.56, at=.28), name='tama', **ax)
        # 紐: 三巻きと結び
        for k, dz in enumerate((1.9, 2.55, 3.2)):
            b.torus((0, 0, s * (W + dz)), R + .50, .34, rope(SHU, .72, tone=.50 + .04 * (k % 2)), axis='z', segs=18, ring=6, density=4)
        # 総角結びの輪と房。揺れる
        z0 = s * (W + 2.55)
        for q in (-1, 1):
            b.torus((q * 1.0, -R - .75, z0 + s * .1), .72, .24, rope(SHU, .6), axis='z', segs=10, ring=5, density=4)
        b.cbox((0, -R - .75, z0), (.9, .8, 1.0), rope(SHU, .5), density=4)
        prev = 'root'
        dy = dict(stiff=.05, damp=.86, grav=.9, drag=.8, limit=[80, 60, 80], wind=1.1)
        for i in range(3):
            y = -R - 1.1 - i * 1.7
            n = f'himo_{"ab"[s > 0]}{i + 1}'
            kb = m.bone(n, prev, (0, y, z0), dyn=dict(dy))
            if i < 2:
                kb.tube([(0, y, z0), (0, y - 1.7, z0)], [.30, .28], rope(SHU, .6), segs=6, n=1, density=4)
            if i == 1:
                kb.lathe([(.30, y - .35), (.62, y - .55), (.62, y - 1.05), (.30, y - 1.25)], gold(tone=.58), center=(0, 0, z0), segs=8, density=4)
            if i == 2:
                kb.lathe([(.30, y + .1), (.70, y - .15), (.62, y - .55)], gold(tone=.55), center=(0, 0, z0), segs=10, density=4)
                kb.lathe([(.55, y - .5), (.78, y - 1.2), (.92, y - 3.6), (.55, y - 3.9)], hair(SHU, tone=.54), center=(0, 0, z0), segs=10, density=4)
            prev = n
    # 巡る字。輪は三つ、少しずつ外へ。行は軸に沿って並び、紙が走るように回る
    names = ['火遁雷遁', '風神乱舞', '土水氷砂', '口寄之印', '木影熔忍', '瞳封体秘', '万術皆伝']
    U = lambda c: (np.arctan2(c.P[..., 1], c.P[..., 0]) / (2 * math.pi)) % 1
    Vv = lambda c: (c.P[..., 2] + W) / (2 * W)
    for i in range(3):
        r = R + .07 + .05 * i
        k = m.bone(f'ji_{i + 1}', 'root')
        rows = [names[(j * 2 + i * 3) % 7] if j % 3 == i else '' for j in range(9)]
        mk = brush(rows, 200, 98, 21, 1.02)
        k.lathe(zprof((r, -W + .3), (r, W - .3)), stamp_mask(mk, U, Vv, 'sumi', .26, True), axis='z', segs=16, density=9, name='ji', two_sided=False, occlude=False)
    # 解けて垂れた紙の端
    prev = 'root'
    for i in range(4):
        y0, z1 = -.6 - i * 1.9, W - .5
        x = R + .10 + (.35 if i else 0) + .06 * i
        n = f'hashi_{i + 1}'
        kb = m.bone(n, prev, (x if i else R + .1, y0, 0), dyn=dict(stiff=.30, damp=.80, grav=.30, drag=.95, limit=[8, 5, 26], wind=1.0))
        mk = brush(['忍術', '万巻'][::1], 60, 98, 26) if i in (1, 2) else None
        x0, x1 = (R + .1 if i == 0 else x), R + .10 + .35 + .06 * (i + 1)
        y1 = y0 - 1.9
        mat = kinari() + sunago(.08, i) + hem(KIN, .3, sides='b' if i == 3 else '', line=False)
        kb.surface([[(x0, y0, -z1), (x0, y0, z1)], [(x1, y1, -z1), (x1, y1, z1)]], mat, density=4, two_sided=True, smooth=False, name='hashi')
        prev = n
    m.locator('naka', 'root', (0, 0, 0))
    return m


def makijiku(density=3):
    """空を走る紙の先頭の軸。Y が軸。紙の幅は 12.5px"""
    m = Model('souzou/makijiku', density, seed=5)
    b = m.bone('root')
    ax = dict(segs=14, density=4)
    H = 6.3
    k = m.bone('kami', 'root')
    k.lathe([(1.5, H), (1.55, 0), (1.5, -H)], paper(tone=.60) + sunago(.10), name='kami', **ax)
    for s in (-1, 1):
        q = [(1.0, s * H * .98), (1.75, s * (H + .1)), (1.8, s * (H + .7)), (1.2, s * (H + 1.0)), (.75, s * (H + 1.2)), (.7, s * (H + 2.0)), (1.15, s * (H + 2.2)), (1.2, s * (H + 2.7)), (.6, s * (H + 3.1)), (.02, s * (H + 3.2))]
        b.lathe(sorted(q[:4], key=lambda a: -a[1]), gold(tone=.55, period=4), name='kin', **ax)
        b.lathe(sorted(q[3:7], key=lambda a: -a[1]), lacquer(KURO, tone=.44), name='jiku', **ax)
        b.lathe(sorted(q[6:], key=lambda a: -a[1]), lacquer(SHU, tone=.56), name='tama', **ax)
    return m


# ---------------------------------------------------------------- 昇格の印籠
@layer
def makie(c):
    """蒔絵: 日の出と、ひと筋に昇る鶴の羽のような雲。下は青海の波"""
    lacquer(KURO, tone=.42, at=.24)(c)
    y, x = c.P[..., 1], c.P[..., 0]
    front = np.abs(c.N[..., 2]) > .55
    d = np.hypot(x, y - .9)
    c.fill(SHU, front & (d < 2.55), .50)
    c.fill(KIN, front & (np.abs(d - 2.72) < .17), .68)
    # 波
    wx = x * 1.1 + np.where(np.floor(y / .9) % 2 == 0, 0, .9)
    r = np.hypot((wx + .9) % 1.8 - .9, (y % .9) + .15)
    c.fill(KIN, (y < -3.0) & ((np.abs(r - .85) < .13) | (np.abs(r - .5) < .11)), .60)
    # 昇る雲
    n = c.n3((.35, .55, .35), 5, 2)
    c.fill(KIN, (y > -3.0) & (y < 4.6) & (np.abs((n * 4 + y * .22) % 1 - .5) < .055) & (d > 2.95), .54)
    sp = c.n3(4.6, 13)
    c.fill(KIN, sp > .90, .66)


def crest_plate(ch, size, r=KIN, bg=None, tone=.62):
    k = brush([ch], 40, 40, 36)
    return (lambda w: stamp_mask(k, lambda c: .5 - (c.P[..., 0] - w[0]) / size, lambda c: .5 - (c.P[..., 1] - w[1]) / size, r, tone, True))


@item({'gui': P(0, .4, 0, 14, 28, 0, 1.12, True), 'firstperson_righthand': P(-.2, 1.8, -1.6, 6, 18, 4, .60), 'thirdperson_righthand': P(0, -.4, -2.6, -80, 0, 0, .72),
       'ground': P(0, 2, 0, 0, 0, 0, .55, True), 'fixed': P(0, 0, 0, 0, 180, 0, 1.0, True)})
def shoukaku_no_inrou(density=3):
    """五段の印籠。前は -Z。dan_1(蓋)〜dan_5 が使う時に少しずつ離れ、隙間から光が漏れる"""
    m = Model('item/shoukaku_no_inrou', density, seed=31, max_size=1024)
    m.tints['glow'] = 0xFFD36B
    root = m.bone('root')
    H = [5.2, 3.0, .9, -1.2, -3.3, -5.4]
    shape = dict(segs=16, density=5, square=.10)
    hikari = m.bone('hikari', 'root')
    hikari.lathe([(2.9, 4.9), (2.9, -5.0)], flat((0xB8741E, 0xF2C04A, 0xFFF3C0), .8) + glow(0xFFD36B, None, 1.0), name='hikari', segs=16, density=2)
    for e in hikari.elems:
        for p in e.patches:
            p.grid[..., 2] *= .62
    for i in range(5):
        b = m.bone(f'dan_{i + 1}', 'root', (0, (H[i] + H[i + 1]) / 2, 0))
        y1, y0 = H[i] - .06, H[i + 1] + .06
        prof = [(3.5, y1 - .02), (3.62, y1 - .28), (3.66, (y0 + y1) / 2), (3.62, y0 + .28), (3.5, y0)]
        if i == 0:
            prof = [(.02, y1 + .85), (1.8, y1 + .72), (3.0, y1 + .30), (3.5, y1 - .15)] + prof[2:]
        if i == 4:
            prof = prof[:3] + [(3.5, y0 + .1), (3.0, y0 - .30), (1.8, y0 - .62), (.02, y0 - .72)]
        b.lathe(prof, makie(), name=f'dan{i}', caps=(False, False), **shape)
        for yy in ([y1 + .02] if i else []) + ([y0 - .02] if i < 4 else []):
            b.lathe([(3.56, yy + .07), (3.70, yy + .05), (3.70, yy - .05), (3.56, yy - .07)], gold(tone=.62, period=3), name='fuchi', **shape)
        for e in b.elems:
            for p in e.patches:
                p.grid[..., 2] *= .62
        # 紐通し
        for s in (-1, 1):
            b.lathe([(.44, y1 - .1), (.60, y1 - .3), (.60, y0 + .3), (.44, y0 + .1)], lacquer(KURO, tone=.5), center=(s * 3.78, 0, 0), segs=8, density=4)
    # 正面の金の「昇」
    b = m.bone('mon', 'dan_3', (0, 0, 0))
    z = -2.44
    pl = crest_plate('昇', 5.2, tone=.78)((0.0, .9))
    b.surface([[(2.6, 3.5, z), (-2.6, 3.5, z)], [(2.6, -1.7, z), (-2.6, -1.7, z)]], pl, density=8, two_sided=False, smooth=False, name='mon', occlude=False)
    # 紐: 両脇を通り、上で緒締めに集まり、根付へ
    for s in (-1, 1):
        root.tube([(s * 3.78, 5.0, 0), (s * 3.6, 6.6, 0), (s * 1.6, 8.0, 0), (s * .25, 9.0, 0)], [.24, .24], rope(SHU, .6), segs=6, n=6, density=4)
        root.tube([(s * 3.78, -5.2, 0), (s * 3.2, -6.6, 0), (s * .4, -7.0, 0)], [.24, .22], rope(SHU, .6), segs=6, n=4, density=4)
    root.lathe([(.3, 9.9), (.85, 9.6), (.95, 9.1), (.85, 8.6), (.3, 8.3)], stone((0x5A1A18, 0xB03A2C, 0xF0907A), tone=.55), segs=10, density=5, name='ojime')
    n1 = m.bone('neo_1', 'root', (0, 9.6, 0), dyn=dict(stiff=.09, damp=.84, grav=.35, drag=.8, limit=[60, 40, 60], wind=.8))
    n1.tube([(0, 9.7, 0), (.3, 11.0, 0), (.1, 12.3, 0)], [.24, .22], rope(SHU, .6), segs=6, n=3, density=4)
    # 根付: 昇り鯉をかたどった象牙色の彫り
    ko = m.bone('netsuke', 'neo_1', (.1, 12.3, 0), dyn=dict(stiff=.12, damp=.82, grav=.3, drag=.8, limit=[50, 40, 50]))
    iv = scales((0x9A8260, 0xE4D3AE, 0xFFF8E6), tone=.55, w=.7, l=.6)
    ko.lathe([(.05, 16.3), (.62, 15.9), (1.05, 15.1), (1.15, 14.2), (.95, 13.3), (.55, 12.6), (.25, 12.2)], iv, center=(.1, 0, 0), segs=10, density=6)
    for s in (-1, 1):
        ko.petal((.1 + s * .4, 12.7, 0), (.1 + s * 1.5, 11.6, .1), 1.0, flat((0x9A8260, 0xE4D3AE, 0xFFF8E6), .58), normal=(0, 0, -1), density=5)
        ko.petal((.1 + s * .95, 14.2, 0), (.1 + s * 1.9, 13.4, 0), .8, flat((0x9A8260, 0xE4D3AE, 0xFFF8E6), .52), normal=(0, 0, -1), density=5)
        ko.cbox((.1 + s * .62, 15.3, -.55), (.32, .32, .3), flat('sumi', .2), density=6)
    m.locator('naka', 'root', (0, 0, -2.6))
    return m


# ---------------------------------------------------------------- 無尽の勾玉
MIDORI = (0x0E3A34, 0x2F8F76, 0xB8F0D0)


@layer
def jade(c, tone=.5, lit=False):
    """翡翠。奥に沈む雲と、縁の透ける明るさ"""
    c.base(MIDORI, tone)
    n = c.n3(.55, 3, 3)
    v = np.abs((n * 3.2) % 1 - .5)
    c.tone += (n - .5) * .55
    c.tone[v < .07] += .16
    up = c.N[..., 1] * .16 - c.N[..., 2] * .06
    c.tone += up
    hl = (c.N[..., 1] > .55) & (c.N[..., 0] < .25) & (c.N[..., 2] < -.10)
    c.tone[hl] += .22
    if lit:
        c.glow[:] = np.array([.42, 1.0, .74]) * np.clip(.35 + (n[..., None] - .3) * 1.5, .15, 1)
        c.ga[:] = .85


def magatama_body(b, mat, k=1.0):
    ang = np.radians(np.linspace(100, -150, 9))
    pts = [(math.cos(a) * 2.35 * k - .2, math.sin(a) * 2.6 * k, 0) for a in ang]
    b.tube([V(*p) for p in pts], [1.62 * k, 1.92 * k, 1.80 * k, 1.55 * k, 1.22 * k, .88 * k, .50 * k, .10], mat, segs=12, n=20, squash=1.0, density=5, name='tama', smooth=True)
    b.lathe([(1.60 * k, .4), (1.40 * k, .95 * k), (.75 * k, 1.45 * k), (.02, 1.6 * k)][::-1], mat, center=(pts[0][0], pts[0][1], 0), axis='x', segs=12, density=5, name='atama')


@item({'gui': P(0, 0, 0, 8, 24, 0, 1.12, True), 'firstperson_righthand': P(-.6, 3.0, -1.4, 6, 22, 0, .74), 'thirdperson_righthand': P(0, -.2, -3.0, -84, 0, 0, .74),
       'ground': P(0, 2, 0, 0, 0, 0, .5, True), 'fixed': P(0, 0, 0, 0, 180, 0, .95, True)})
def mujin_no_magatama(density=4):
    """翡翠の勾玉に金の透かし金具、朱の組紐。灯せば hi が見え、tama が紐を引いて少し浮く"""
    m = Model('item/mujin_no_magatama', density, seed=41, max_size=1024)
    m.tints['glow'] = 0x9CF0C8
    root = m.bone('root')
    t = m.bone('tama', 'root', (0, 2.6, 0))
    for name, mat in (('yami', jade(.46)), ('hi', jade(.66, True))):
        magatama_body(m.bone(name, 'tama', (0, 0, 0)), mat)
    # 胴を抱く金の透かし。尾の側に三つの爪
    for a, r, w in ((22, 1.86, .24), (6, 1.80, .18), (-62, 1.30, .22)):
        x, y = math.cos(math.radians(a)) * 2.35 - .2, math.sin(math.radians(a)) * 2.6
        g = t.torus((0, 0, 0), r, w, gold(tone=.56, period=3), axis='x', segs=16, ring=5, density=5, rot=(0, 0, 0))
        g.rot, g.pivot = np.array([0, 0, a + 90.0]), np.zeros(3)
        off = V(x, y, 0)
        c, s = math.cos(-math.radians(a + 90)), math.sin(-math.radians(a + 90))
        lo = V(off[0] * c - off[1] * s, off[0] * s + off[1] * c, 0)
        for p in g.patches:
            p.grid += lo
    # 孔に通した金の環と紐
    hx, hy = math.cos(math.radians(100)) * 2.35 - .2, math.sin(math.radians(100)) * 2.6
    t.lathe([(.62, 1.66), (.90, 1.72), (.90, -1.72), (.62, -1.66)], gold(tone=.55, period=3), center=(hx, hy, 0), axis='z', segs=10, density=5, name='ana')
    t.torus((hx, hy + 1.35, 0), 1.75, .24, rope(SHU, .55), axis='x', segs=14, ring=6, density=5)
    prev = 'tama'
    y = hy + 3.1
    root_k = m.bone('himo_0', 'tama', (hx, y, 0), dyn=dict(stiff=.10, damp=.84, grav=-.10, drag=.8, limit=[50, 40, 50], wind=.7))
    root_k.lathe([(.3, y + .9), (.72, y + .6), (.72, y), (.3, y - .3)], gold(tone=.56), center=(hx, 0, 0), segs=8, density=5)
    root_k.lathe([(.2, y + 2.0), (.62, y + 1.75), (.7, y + 1.35), (.5, y + .9)], stone((0x5A1A18, 0xB03A2C, 0xF0907A), tone=.58), center=(hx, 0, 0), segs=10, density=5)
    root_k.tube([(hx, y + 1.9, 0), (hx + .3, y + 3.0, 0), (hx - .2, y + 4.2, 0)], [.26, .24], rope(SHU, .55), segs=6, n=4, density=5)
    # 尾の房
    ty = math.sin(math.radians(-150)) * 2.47
    tx = math.cos(math.radians(-150)) * 2.35 - .2
    f = m.bone('fusa', 'tama', (.3, -2.9, 0), dyn=dict(stiff=.05, damp=.84, grav=.8, drag=.8, limit=[70, 50, 70], wind=1.2))
    f.tube([(.3, -3.6, 0), (.3, -5.4, 0)], [.22, .22], rope(SHU, .5), segs=6, n=1, density=5)
    f.lathe([(.25, -5.2), (.62, -5.5), (.55, -5.95)], gold(tone=.55), center=(.3, 0, 0), segs=8, density=5)
    f.lathe([(.5, -5.9), (.66, -6.6), (.78, -8.2), (.45, -8.4)], hair(SHU, tone=.54), center=(.3, 0, 0), segs=8, density=5)
    m.locator('naka', 'tama', (0, 0, -1.8))
    return m


# ---------------------------------------------------------------- 即印の指貫
ITO = [(0x7A1E1C, 0xC23A2C, 0xF08A6C), (0x8A6420, 0xD8A84C, 0xFFE6A0), (0x14254F, 0x2E5296, 0x86B0E8), (0xA89C84, 0xEFE6D0, 0xFFFDF4), (0x1E4A3A, 0x3C8A68, 0xA8E0B8)]


@layer
def kagari(c, n=12, H=6.0):
    """糸で面をうずめた指貫。色糸の三角が左右から噛み合い、一段ごとに色が渡る"""
    a = np.arctan2(c.P[..., 0], -c.P[..., 2]) / (2 * math.pi) * n
    y = c.P[..., 1] / H + .5
    zig = np.abs((a % 1) - .5) * 2
    lv = (y + zig * .55) * 5.2
    k = np.floor(lv).astype(int)
    c.base('washi', .5)
    for i, col in enumerate(ITO):
        c.fill(col, (k % len(ITO)) == i, .54)
    c.tone += (lv % 1 - .5) * .20
    # 糸の一本ずつ
    th = (a * 9 + np.sign((a % 1) - .5) * y * 14) % 1
    c.tone += np.where(th < .3, -.15, .06)
    c.tone[(lv % 1) < .08] -= .16


@item({'gui': P(0, 0, 0, 34, 28, 0, 1.0, True), 'firstperson_righthand': P(-.6, 3.0, -1.2, 24, 20, 0, .72), 'thirdperson_righthand': P(0, -.4, -2.6, -60, 0, 0, .70),
       'ground': P(0, 2, 0, 0, 0, 0, .5, True), 'fixed': P(0, 0, 0, 60, 180, 0, .95, True)})
def sokuin_no_yubinuki(density=4):
    """加賀の手まりのように色糸をかがった指貫。灯せば、十二支の印の字が金の輪になって外を巡る"""
    m = Model('item/sokuin_no_yubinuki', density, seed=51, max_size=1024)
    m.tints['glow'] = 0xFFD98A
    root = m.bone('root')
    w = m.bone('wa', 'root', (0, 0, 0))
    ax = dict(segs=24, density=5)
    w.lathe([(3.9, 2.75), (4.35, 2.6), (4.55, 1.4), (4.62, 0), (4.55, -1.4), (4.35, -2.6), (3.9, -2.75)], kagari(), name='ito', **ax)
    w.lathe([(3.75, -2.7), (3.62, 0), (3.75, 2.7)], cloth((0x6E1410, 0xA8281C, 0xE0604A), fold=.15, weave=.8, tone=.46), name='ura', **ax)
    for s in (-1, 1):
        w.torus((0, s * 2.72, 0), 4.1, .36, rope(KIN, .55, tone=.58, along='y'), axis='y', segs=24, ring=6, density=5)
    # 朱の飾り玉が四つ
    for k in range(4):
        a = math.radians(90 * k + 45)
        x, z = math.sin(a) * 4.72, -math.cos(a) * 4.72
        w.lathe([(.02, .62), (.42, .46), (.62, 0), (.42, -.46), (.02, -.62)], lacquer(SHU, tone=.6), center=(x, 0, z), segs=8, density=6)
        for s in (-1, 1):
            w.cbox((x * 1.01, s * .95, z * 1.01), (.42, .42, .42), gold(tone=.7, period=2), rot=(0, -math.degrees(a), 0), density=5)
    # 巡る印の字
    z12 = '子丑寅卯辰巳午未申酉戌亥'
    mk = np.concatenate([brush([ch], 26, 30, 24) for ch in z12], 1)
    inw = m.bone('in', 'root', (0, 0, 0))
    g = stamp_mask(mk, lambda c: (np.arctan2(c.P[..., 0], -c.P[..., 2]) / (2 * math.pi)) % 1, lambda c: .5 - c.P[..., 1] / 3.6, KIN, .8, True, .4) + glow(0xFFD98A, None, 1.0)

    def lit(c):
        g(c)
        c.ga[c.a < .5] = 0
    inw.lathe([(6.3, 1.8), (6.3, -1.8)], lit, segs=24, density=8, two_sided=True, occlude=False, name='in')
    # 房
    f = m.bone('fusa_1', 'wa', (4.4, -2.6, 0), dyn=dict(stiff=.05, damp=.85, grav=.85, drag=.8, limit=[80, 50, 80], wind=1.1))
    f.tube([(4.4, -2.5, 0), (4.5, -3.9, 0)], [.2, .2], rope(SHU, .5), segs=6, n=1, density=5)
    f2 = m.bone('fusa_2', 'fusa_1', (4.5, -3.9, 0), dyn=dict(stiff=.05, damp=.85, grav=.85, drag=.8, limit=[80, 50, 80], wind=1.1))
    f2.lathe([(.2, -3.7), (.6, -4.0), (.55, -4.5)], gold(tone=.56), center=(4.5, 0, 0), segs=8, density=5)
    f2.lathe([(.48, -4.4), (.64, -5.0), (.76, -6.9), (.4, -7.1)], hair(SHU, tone=.54), center=(4.5, 0, 0), segs=8, density=5)
    m.locator('naka', 'root', (0, 0, 0))
    return m


# ---------------------------------------------------------------- 稽古場の巻
@layer
def slat(c):
    """割り竹の札。節と、朱で書いた稽古の数"""
    c.base((0x8C6B36, 0xD6B573, 0xF6E4AE), .52)
    c.tone += (noise(np.stack([c.s * 3.2, c.t * .35, c.s * 0], -1), 1.0, 5) - .5) * .30
    c.tone[np.abs(c.P[..., 2] - 2.4) < .14] -= .26
    c.tone[np.abs(c.P[..., 2] + 3.1) < .12] -= .2


@item({'gui': P(0, 0, 0, 26, 36, -24, 1.10, True), 'firstperson_righthand': P(-.2, .8, -1.4, 14, 30, 8, .88), 'thirdperson_righthand': P(0, .2, -1, 8, 0, 0, .86),
       'ground': P(0, 2, 0, 0, 0, 0, .6, True), 'fixed': P(0, 0, 0, 0, 90, 30, 1.05, True)})
def keikoba_no_maki(density=4):
    """竹簡を巻いた稽古の巻。軸は Z。腹に小さな木人の根付が下がる"""
    m = Model('item/keikoba_no_maki', density, seed=61, max_size=1024)
    b = m.bone('root')
    n = 15
    # 巻いた竹簡: 外の一巻きは一枚ずつの札、内は渦
    for i in range(n):
        a = 2 * math.pi * i / n
        r = 2.75 + (.16 if i % 2 else 0)
        x, y = math.cos(a) * r, math.sin(a) * r
        b.cbox((x, y, 0), (.42, 1.02, 13.2), slat(), rot=(0, 0, math.degrees(a)), density=4)
    b.lathe(zprof((2.55, -6.3), (2.55, 6.3)), slat(), axis='z', segs=14, density=3)
    for s in (-1, 1):
        b.lathe([(.5, -s * 6.35), (2.6, -s * 6.35)][::1], uzu(.5, (0x6E5228, 0xBE9A58, 0xE8D09A)), axis='z', segs=14, density=4, smooth=False, two_sided=True)
        b.lathe(zprof((.55, s * 6.2), (.62, s * 7.0), (1.15, s * 7.25), (1.15, s * 7.75), (.5, s * 8.1), (.02, s * 8.15)), lacquer(SHU, tone=.52), axis='z', segs=10, density=4)
        for dz in (0, .62):
            b.torus((0, 0, s * (3.9 + dz)), 3.12, .27, rope((0x1A1410, 0x4A3A2C, 0x8E745A), .55), axis='z', segs=18, ring=5, density=4)
    # 中ほどの紙札「稽古」
    b.lathe(zprof((3.18, -2.4), (3.22, 0), (3.18, 2.4)), paper(tone=.6) + hem('shu', .35, sides='tb', line=False), axis='z', segs=16, density=5)
    mk = brush(['稽古'], 34, 60, 27, 1.0)
    for off in (0.08, .58):
        b.lathe(zprof((3.26, -2.1), (3.26, 2.1)), stamp_mask(mk, lambda c, o=off: (((np.arctan2(c.P[..., 1], c.P[..., 0]) / (2 * math.pi)) - o) % 1) / .20, lambda c: (c.P[..., 2] + 2.1) / 4.2, 'sumi', .22, True), axis='z', segs=16, density=9, occlude=False)
    # 根付の小さな木人
    k = m.bone('himo', 'root', (0, -3.3, 4.2), dyn=dict(stiff=.05, damp=.86, grav=.8, drag=.7, limit=[80, 50, 80], wind=.8))
    k.tube([(0, -3.2, 4.2), (0, -4.7, 4.2)], [.18, .18], rope((0x1A1410, 0x4A3A2C, 0x8E745A), .5), segs=5, n=1, density=4)
    d = m.bone('ningyou', 'himo', (0, -4.7, 4.2), dyn=dict(stiff=.06, damp=.84, grav=.8, drag=.7, limit=[70, 70, 70]))
    oak = wood((0x6A4522, 0xB07E46, 0xE6BE84), tone=.55, grain=.5)
    d.lathe([(.05, -4.5), (.62, -4.8), (.78, -5.6), (.66, -7.4), (.8, -7.9), (.05, -8.1)], oak, center=(0, 0, 4.2), segs=8, density=6)
    d.tube([(-1.4, -5.6, 4.2), (1.4, -5.6, 4.2)], [.22, .22], oak, segs=6, n=1, density=6)
    d.lathe([(.82, -5.9), (.92, -6.3), (.82, -6.7)], rope('wara', .3), center=(0, 0, 4.2), segs=8, density=6)
    return m


# ---------------------------------------------------------------- 刻転の砂時計
@layer
def glassy(c):
    c.base((0x5E8C94, 0xBFE0DE, 0xFFFFFF), .55)
    a = np.arctan2(c.P[..., 0], c.P[..., 2])
    hl = (np.abs((a / math.pi * 2 + .3) % 2 - 1) < .07)
    # 透ける所は抜き、光の筋と縁だけを残す
    rim = np.abs(np.abs(c.P[..., 1]) - 4.6) < .22
    c.a[:] = np.where(hl | rim, 1, 0)
    c.tone[hl] += .4


@item({'gui': P(0, 0, 0, 14, 28, 0, 1.06, True), 'firstperson_righthand': P(-.3, 2.4, -1.6, 6, 24, 0, .62), 'thirdperson_righthand': P(0, -.2, -2.8, -82, 0, 0, .74),
       'ground': P(0, 2, 0, 0, 0, 0, .55, True), 'fixed': P(0, 0, 0, 0, 180, 0, 1.0, True)})
def kokuten_no_sunadokei(density=4):
    """上の蓋は日輪、下の蓋は月。使うと waku ごとひっくり返り、砂 suna_u が減って suna_s が積もる"""
    m = Model('item/kokuten_no_sunadokei', density, seed=71, max_size=1024)
    root = m.bone('root')
    w = m.bone('waku', 'root', (0, 0, 0))
    ax = dict(segs=16, density=5)
    sun, moon = ((0x7A1A10, 0xD0401E, 0xFFB060), (0x1A2444, 0x46609C, 0xD8E6FF))
    for s, col in ((1, sun), (-1, moon)):
        y = s * 5.4
        prof = sorted([(.02, y + s * .95), (2.9, y + s * .95), (3.5, y + s * .6), (3.7, y), (3.3, y - s * .5), (.02, y - s * .5)], key=lambda q: 0)
        w.lathe(prof if s > 0 else prof, lacquer(KURO, tone=.42) + karakusa(KIN, scale=3.0, seed=9 + s), name='futa', smooth=False, **ax)
        w.torus((0, y + s * .1, 0), 3.72, .30, gold(tone=.56, period=3), axis='y', segs=18, ring=5, density=5)
        w.lathe([(.02, y + s * 1.5), (1.2, y + s * 1.35), (1.75, y + s * .95)], flat(col, .62) + glow(col[1], None, .45), segs=14, density=6, name='hi')
        for k in range(8 if s > 0 else 0):
            a = math.radians(45 * k)
            w.cbox((math.cos(a) * 2.35, y + s * 1.02, math.sin(a) * 2.35), (.8, .22, .32), gold(tone=.7, period=2), rot=(0, -math.degrees(a), 0), density=5)
        if s < 0:
            for k in range(5):
                a = math.radians(72 * k)
                w.cbox((math.cos(a) * 2.45, y + s * 1.0, math.sin(a) * 2.45), (.36, .2, .36), steel('gin' if False else 'tetsu', tone=.7, period=2), rot=(0, 45, 0), density=5)
    for k in range(4):
        a = math.radians(45 + 90 * k)
        x, z = math.cos(a) * 3.0, math.sin(a) * 3.0
        w.lathe([(.34, 4.9), (.42, 3.6), (.26, 2.8), (.36, 0), (.26, -2.8), (.42, -3.6), (.34, -4.9)], lacquer((0x7A1512, 0xC2341F, 0xFF9A78), tone=.5), center=(x, 0, z), segs=8, density=5)
        w.lathe([(.38, .5), (.58, .3), (.58, -.3), (.38, -.5)], gold(tone=.62, period=2), center=(x, 0, z), segs=8, density=5)
    # 砂
    suna = flat((0x8A5E18, 0xE0B04A, 0xFFF0B0), .6) + glow(0xE0B04A, None, .30)
    u = m.bone('suna_u', 'waku', (0, .3, 0))
    u.lathe([(.02, 3.4), (1.75, 3.3), (1.95, 2.6), (1.25, 1.1), (.16, .3)], suna, segs=12, density=5)
    d = m.bone('suna_s', 'waku', (0, -4.7, 0))
    d.lathe([(.02, -2.9), (.9, -3.5), (1.9, -4.3), (1.8, -4.7)], suna, segs=12, density=5)
    st = m.bone('suji', 'waku', (0, 0, 0))
    st.lathe([(.10, .5), (.10, -3.4)], suna, segs=5, density=5)
    # 硝子は最後に
    g = m.bone('hari', 'waku')
    g.lathe([(1.7, 4.85), (2.35, 4.0), (2.4, 2.7), (1.5, 1.1), (.30, .12), (.30, -.12), (1.5, -1.1), (2.4, -2.7), (2.35, -4.0), (1.7, -4.85)], glassy(), segs=16, density=5, two_sided=False, occlude=False)
    # 紐と房
    f = m.bone('fusa', 'waku', (3.6, -5.2, 0), dyn=dict(stiff=.05, damp=.85, grav=.8, drag=.8, limit=[80, 50, 80], wind=1.0))
    f.tube([(3.6, -5.2, 0), (4.0, -6.8, 0)], [.2, .2], rope(AI, .6), segs=6, n=1, density=5)
    f.lathe([(.2, -6.6), (.6, -6.9), (.5, -7.4)], gold(tone=.56), center=(4.0, 0, 0), segs=8, density=5)
    f.lathe([(.48, -7.3), (.62, -7.9), (.74, -9.6), (.4, -9.8)], hair(AI, tone=.6), center=(4.0, 0, 0), segs=8, density=5)
    return m


# ---------------------------------------------------------------- 活殺の鈴
@item({'gui': P(0, 0, 0, 10, 26, -28, 1.12, True), 'firstperson_righthand': P(-.3, .8, -1.4, -8, 20, 6, .68), 'thirdperson_righthand': P(0, .4, -1.2, -64, 0, 0, .80),
       'ground': P(0, 2, 0, 0, 0, 0, .55, True), 'fixed': P(0, 0, 0, 0, 180, -30, 1.0, True)})
def kassatsu_no_suzu(density=4):
    """神楽鈴。朱漆の柄に、金の鈴が三段（suzu_1〜3 が別々に震える）。柄の尻から五色の帯"""
    m = Model('item/kassatsu_no_suzu', density, seed=81, max_size=1024)
    b = m.bone('root')
    b.lathe([(.55, 2.2), (.62, 1.4), (.56, 0), (.62, -2.4), (.78, -3.2), (.5, -3.6)], lacquer(SHU, tone=.5), segs=10, density=5)
    b.lathe([(.62, 3.0), (1.5, 2.5), (1.6, 2.2), (.7, 1.9)], gold(tone=.55, period=3), segs=12, density=5, name='tsuba')
    for k in range(6):
        a = math.radians(60 * k)
        b.petal((math.cos(a) * .7, 2.5, math.sin(a) * .7), (math.cos(a) * 2.5, 3.0, math.sin(a) * 2.5), 1.1, gold(tone=.62), normal=(0, 1, 0), density=5)
    b.lathe([(.34, 9.6), (.34, 2.6)], gold(tone=.5, period=3), segs=8, density=5, name='jiku')
    b.lathe([(.02, 11.0), (.45, 10.4), (.62, 9.8), (.3, 9.3)], lacquer(SHU, tone=.62), segs=8, density=5, name='tama')
    bell_ = gold(tone=.62, period=2)
    dark = flat((0x140C06, 0x241608, 0x3A2610), .3)
    for t, (y, r, n) in enumerate(((8.4, 1.45, 3), (6.2, 2.15, 5), (3.9, 2.85, 7))):
        s = m.bone(f'suzu_{t + 1}', 'root', (0, y, 0), dyn=dict(stiff=.16, damp=.80, grav=.12, drag=.3, limit=[14, 26, 14], wind=.15))
        s.torus((0, y + .5, 0), r * .72, .16, gold(tone=.5, period=2), axis='y', segs=16, ring=5, density=5)
        for k in range(n):
            a = 2 * math.pi * k / n + t * .4
            x, z = math.cos(a) * r, math.sin(a) * r
            s.tube([(math.cos(a) * .3, y + .5, math.sin(a) * .3), (x, y + .45, z)], [.14, .14], gold(tone=.45), segs=5, n=1, density=5)
            s.lathe([(.05, y + .5), (.52, y + .28), (.84, y - .25), (.90, y - .5)], bell_, center=(x, 0, z), segs=9, density=6)
            s.lathe([(.98, y - .48), (.98, y - .66)], gold(tone=.44), center=(x, 0, z), segs=9, density=6)
            s.lathe([(.90, y - .64), (.80, y - .95), (.45, y - 1.3), (.05, y - 1.4)], bell_, center=(x, 0, z), segs=9, density=6)
            s.cbox((x + math.cos(a) * .1, y - 1.16, z + math.sin(a) * .1), (.24, .7, 1.2), dark, rot=(0, -math.degrees(a), 0), density=6)
    # 五色の帯
    for i, col in enumerate(((0x1E4A3A, 0x3C8A68, 0xA8E0B8), SHU, (0x9A7420, 0xE8BE50, 0xFFF0B0), (0xA89C84, 0xF2EAD8, 0xFFFFFF), (0x35184E, 0x6E3E96, 0xC49AE4))):
        a = math.radians(-60 + 30 * i)
        prev = 'root'
        for j in range(4):
            y0 = -3.4 - j * 2.0
            x, z = math.sin(a) * (.3 + .16 * j), math.cos(a) * (.3 + .16 * j)
            n = f'obi_{i + 1}_{j + 1}'
            o = m.bone(n, prev, (x, y0, z), dyn=dict(stiff=.03, damp=.86, grav=.55, drag=.95, limit=[80, 60, 80], wind=1.8))
            cx, cz = math.cos(a) * .36, -math.sin(a) * .36
            x1, z1 = math.sin(a) * (.3 + .16 * (j + 1)), math.cos(a) * (.3 + .16 * (j + 1))
            o.surface([[(x - cx, y0, z - cz), (x + cx, y0, z + cz)], [(x1 - cx, y0 - 2.0, z1 - cz), (x1 + cx, y0 - 2.0, z1 + cz)]], cloth(col, fold=.1, weave=.5, tone=.56) + (hem(KIN, .4, sides='b', line=False) if j == 3 else L()), density=5, two_sided=True, smooth=False)
            prev = n
    return m


# ---------------------------------------------------------------- 白紙還しの刷毛
@item({'gui': P(0, 0, 0, 12, 24, -36, 1.12, True), 'firstperson_righthand': P(-.4, 1.0, -.8, -6, 26, 6, .86), 'thirdperson_righthand': P(0, .4, -1.2, -70, 0, 0, .86),
       'ground': P(0, 2, 0, 0, 0, 0, .55, True), 'fixed': P(0, 0, 0, 0, 180, -36, 1.0, True)})
def hakushi_gaeri(density=4):
    """経師の幅広刷毛。白木の柄に銀の帯、毛先は胡粉の白。左右に薄い板の面"""
    m = Model('item/hakushi_gaeri', density, seed=91, max_size=1024)
    b = m.bone('root')
    shira = wood((0xA88658, 0xEAD2A2, 0xFFF4D8), tone=.80, grain=.5)
    # 柄: 握りはくびれ、先へ向かって撥のように広がる
    prof = [(-4.2, .9), (-3.2, 1.25), (-1.0, .95), (1.2, 1.0), (3.0, 1.9), (4.4, 3.3), (5.2, 4.2)]
    for (y0, w0), (y1, w1) in zip(prof, prof[1:]):
        for s in (1, -1):
            b.surface([[(-w1, y1, -.55 * s), (w1, y1, -.55 * s)], [(-w0, y0, -.55 * s), (w0, y0, -.55 * s)]][::s], shira, density=5, smooth=False)
            b.surface([[(s * w1, y1, -.55), (s * w1, y1, .55)], [(s * w0, y0, -.55), (s * w0, y0, .55)]][::s], shira, density=5, smooth=False)
    b.surface([[(-.9, -4.2, -.55), (.9, -4.2, -.55)], [(-.9, -4.2, .55), (.9, -4.2, .55)]], shira, density=5, smooth=False, two_sided=True)
    b.torus((0, -3.4, 0), .34, .16, rope((0x8A8478, 0xD8D2C4, 0xFFFFFF), .5), axis='z', segs=10, ring=5, density=5)
    # 口金: 銀の帯と朱の糸綴じ
    b.cbox((0, 5.9, 0), (9.0, 1.5, 1.7), steel('tetsu', tone=.62, period=3), density=5)
    for x in range(-4, 5):
        b.cbox((x * .98, 5.9, 0), (.22, 1.2, 1.86), rope(SHU, .5, along='y'), density=5)
    b.cbox((0, 6.75, 0), (9.2, .3, 1.8), gold(tone=.6), density=5)
    # 毛。三枚に分かれてしなる
    ke = hair((0xA8A294, 0xEDE8DC, 0xFFFFFF), tone=.62)
    rng = np.random.default_rng(3)
    for i in range(6):
        x0, x1 = -4.4 + i * 1.47, -4.4 + (i + 1) * 1.47
        h = m.bone(f'ke_{i + 1}', 'root', ((x0 + x1) / 2, 6.8, 0), dyn=dict(stiff=.14, damp=.82, grav=.05, drag=.9, limit=[34, 8, 10], wind=.5))
        top = 10.4 + rng.uniform(-.2, .3)
        h.taper((x0 - .02, 6.7, -.78), (x1 + .02, top, .78), ke, top=(1.04, .62), density=6)
        for zz, nn, up in ((-.34, 5, .15), (0, 6, .55), (.34, 5, .15)):
            for k in range(nn):
                x = x0 + (k + .5 + rng.uniform(-.25, .25)) * (x1 - x0) / nn
                w_, hh = rng.uniform(.13, .20), up + rng.uniform(0, .6)
                h.taper((x - w_, top - .25, zz - .24), (x + w_, top + hh, zz + .24), ke, top=(rng.uniform(.5, .8), .55), rot=(0, 0, rng.uniform(-5, 5)), pivot=(x, top, zz), density=6)
    m.locator('hosaki', 'root', (0, 10.8, 0))
    return m


# ---------------------------------------------------------------- 敵寄せの笛
@item({'gui': P(0, 0, 0, 24, 40, -18, 1.10, True), 'firstperson_righthand': P(-.2, 1.2, -1.6, 10, 24, 4, .84), 'thirdperson_righthand': P(0, .4, -1.2, 6, 0, 0, .84),
       'ground': P(0, 2, 0, 0, 0, 0, .55, True), 'fixed': P(0, 0, 0, 0, 90, 20, 1.0, True)})
def tekiyose_no_fue(density=4):
    """両口の笛。-Z は黒縄を巻いた黒漆のらっぱ口、+Z は鬼の赤角。fue ごと返り、下がる珠 tama_1〜3 が人数"""
    m = Model('item/tekiyose_no_fue', density, seed=101, max_size=1024)
    r = m.bone('root')
    b = m.bone('fue', 'root', (0, 0, 0))
    take = wood((0x2A1A12, 0x6A4226, 0xB8865A), tone=.5, grain=.6)
    b.lathe(zprof((1.02, -3.0), (1.18, -2.6), (1.02, -2.2), (1.0, 0), (1.02, 2.2), (1.18, 2.6), (1.02, 3.0)), take, axis='z', segs=12, density=5)
    # 吹き口: 胴の上の歌口
    b.lathe([(.35, 1.62), (.62, 1.50), (.66, .9)], gold(tone=.60, period=2), segs=10, density=6)
    b.lathe([(.36, 1.60), (.02, 1.45)], flat((0x0A0605, 0x140C0A, 0x201410), .3), segs=8, density=6)
    # 黒縄の口
    b.lathe(zprof((1.05, -2.9), (1.15, -4.2), (1.6, -5.6), (2.35, -6.7), (2.5, -7.0)), lacquer(KURO, tone=.44), axis='z', segs=14, density=5, name='kuro')
    b.lathe(zprof((2.5, -7.0), (2.3, -7.02), (1.3, -5.8), (.5, -4.6)), flat((0x120A08, 0x241612, 0x3A241C), .35), axis='z', segs=14, density=5, two_sided=True)
    b.torus((0, 0, -7.0), 2.48, .20, gold(tone=.55, period=3), axis='z', segs=18, ring=5, density=5)
    for i, z in enumerate((-3.1, -3.7, -4.3, -4.95)):
        b.torus((0, 0, z), 1.28 + .08 * i, .34, rope((0x0E0C0C, 0x2E2A2A, 0x6E6660), .55), axis='z', segs=14, ring=6, density=5)
    # 鬼の角: 上へ反る赤い角
    path, rad = [], []
    for i in range(8):
        t = i / 7
        path.append((0, 2.9 * t ** 2.0, 2.9 + 5.6 * t))
        rad.append(1.25 * (1 - t) ** .8 + .12)

    @layer
    def tsuno(c):
        z = (c.P[..., 2] - 2.9) / 5.6
        c.base((0x5A120C, 0xB42A1A, 0xF08A5A), .55)
        c.tone += (noise(np.stack([c.s * 1.4, c.t * .3, c.s * 0], -1), 1.0, 5) - .5) * .35
        c.tone[(z * 6.5) % 1 < .16] -= .22
        c.fill((0x1A0E0C, 0x3C2420, 0x7A5248), z > .74, .4)
    b.tube(path, rad, tsuno(), segs=10, n=10, density=5)
    b.lathe(zprof((1.1, 2.4), (1.5, 2.7), (1.45, 3.4), (1.25, 3.7)), gold(tone=.55, period=3), axis='z', segs=14, density=5)
    for s in (-1, 1):
        b.lathe(zprof((1.12, s * 1.5 - .2), (1.28, s * 1.5), (1.12, s * 1.5 + .2)), gold(tone=.58, period=2), axis='z', segs=12, density=5)
    # 人数の珠と房
    prev = 'root'
    for i, col in enumerate(((0x8A6420, 0xE0AC3C, 0xFFEBA8), (0x8E8674, 0xE8E0CC, 0xFFFFFF), (0x7A1512, 0xC2341F, 0xFF9A78))):
        y = -1.1 - i * 1.55
        k = m.bone(f'himo_{i + 1}', prev, (0, y, 0), dyn=dict(stiff=.05, damp=.86, grav=.8, drag=.7, limit=[80, 50, 80], wind=.8))
        k.tube([(0, y, 0), (0, y - 1.55, 0)], [.15, .15], rope((0x1A1410, 0x4A3A2C, 0x8E745A), .5), segs=5, n=1, density=5)
        t = m.bone(f'tama_{i + 1}', f'himo_{i + 1}', (0, y, 0))
        t.lathe([(.02, y - .35), (.42, y - .45), (.60, y - .85), (.42, y - 1.25), (.02, y - 1.35)], lacquer(col, tone=.60), segs=10, density=6)
        prev = f'himo_{i + 1}'
    f = m.bone('fusa', prev, (0, -5.75, 0), dyn=dict(stiff=.05, damp=.85, grav=.8, drag=.8, limit=[80, 50, 80], wind=1.0))
    f.lathe([(.2, -5.6), (.5, -5.85), (.42, -6.3)], gold(tone=.56), segs=8, density=5)
    f.lathe([(.40, -6.2), (.54, -6.8), (.62, -8.2), (.3, -8.4)], hair((0x141012, 0x3A3034, 0x7E7076), tone=.5), segs=8, density=5)
    m.locator('kuchi', 'fue', (0, 1.6, 0))
    return m


# ---------------------------------------------------------------- 稽古場
def keiko(kind):
    """稽古場の木人。前は -Z。tatsu=杭に立つ / aruku=車輪の台で往き来 / ookii=寄木の大木人"""
    from nk.content.mokujin import OAK, ink_marks, ring_iron, straw, used
    from nk.content.mokujin import rope as nawa
    big = kind == 'ookii'
    m = Model(f'souzou/keiko_{kind}', 2.4 if big else 3, seed={'tatsu': 11, 'aruku': 12, 'ookii': 13}[kind], max_size=1024)
    root = m.bone('root')
    d4 = 3 if big else 4
    S = 2.55 if big else 1.0
    q = lambda *a: tuple(v * S for v in a)
    pr = lambda *a: [(r * S, y * S) for r, y in a]
    if kind == 'aruku':
        dai = m.bone('dai', 'root')
        dai.taper((-5.4, 2.6, -5.8), (5.4, 4.4, 5.8), OAK(.46, axis='x') + used(.4), top=(.94, .94))
        for sx in (-1, 1):
            for sz in (-1, 1):
                w = m.bone(f'wa_{"lr"[sx > 0]}{"fb"[sz > 0]}', 'dai', (sx * 6.0, 2.3, sz * 3.9))
                w.lathe([(.1, .75), (2.1, .7), (2.3, .5), (2.3, -.5), (2.1, -.7), (.1, -.75)], OAK(.42), center=(sx * 6.0, 2.3, sz * 3.9), axis='x', segs=12, density=4, smooth=False)
                w.lathe([(2.28, .4), (2.42, .3), (2.42, -.3), (2.28, -.4)], ring_iron(), center=(sx * 6.0, 2.3, sz * 3.9), axis='x', segs=12, density=4)
                w.cbox((sx * 6.72, 2.3, sz * 3.9), (.3, 3.4, .5), ring_iron(.5), density=4)
    else:
        root.lathe(pr((4.6, 1.5), (5.4, 1.0), (6.0, 0)), OAK(.40) + used(.6), segs=10, caps=(True, False), density=d4)
        for k in range(4):
            a = math.radians(45 + 90 * k)
            root.taper((-1.0 * S, 0, -7.2 * S), (1.0 * S, 1.5 * S, -4.0 * S), OAK(.44, axis='x'), top=(.8, .8), rot=(0, 90 * k + 45, 0), pivot=(0, 0, 0))
        root.torus((0, 1.6 * S, 0), 4.3 * S, .55 * S, nawa('wara', .46, along='y'), axis='y', segs=14, ring=6, density=d4)
    mi = m.bone('mi', 'root', (0, 3 * S, 0))
    # 胴と頭。人に見えるよう、肩で張り、首でくびれる
    mi.lathe(pr((2.2, 25.2), (3.7, 24.4), (4.3, 21.5), (4.0, 16.0), (3.5, 10.0), (3.7, 2.6)), OAK(.60, 1.0) + used(.6) + ink_marks(), segs=10, smooth=False, caps=(OAK(.6, .5), False), density=d4)
    at = m.bone('atama', 'mi', (0, 25 * S, 0))
    at.lathe(pr((.4, 32.4), (2.3, 31.9), (3.3, 30.0), (3.35, 27.8), (2.6, 25.9), (1.9, 25.0)), OAK(.64, .9) + used(.4), segs=10, smooth=False, density=d4)
    at.lathe(pr((3.42, 30.4), (3.62, 30.1), (3.6, 28.9), (3.40, 28.6)), cloth(SHU, fold=.2, weave=.6, tone=.46), segs=12, density=d4)
    for s in (-1, 1):
        o = m.bone(f'o_{"lr"[s > 0]}', 'atama', q(s * .5, 29.5, 3.5), dyn=dict(stiff=.04, damp=.86, grav=.6, drag=.95, limit=[80, 50, 70], wind=1.6))
        o.plane(q(s * .5 - .5, 29.9, 3.5), q(s * .5 + .5, 29.9, 3.5), q(s * 1.6 - .5, 25.6, 4.3), cloth(SHU, fold=.2, weave=.6, tone=.5), density=d4)
    # 朱の的。胸に二重丸
    mato = brush(['的'], 40, 40, 1)
    yy, xx = np.mgrid[0:48, 0:48]
    r = np.hypot(xx - 23.5, yy - 23.5) / 24
    ring_ = ((r < .30) | ((r > .52) & (r < .68)) | ((r > .86) & (r < .98))).astype(float)
    z = -4.75 * S
    wa = m.bone('mato', 'mi', q(0, 19.2, -4.5))
    wa.lathe([(.02, 4.62 * S), (3.35 * S, 4.62 * S), (3.5 * S, 4.3 * S), (3.3 * S, 3.7 * S)], straw(tone=.56, pitch=.5 * S), center=(0, 19.2 * S, 0), axis='z', segs=16, density=d4, smooth=False)
    wa.surface([[(3.3 * S, 22.5 * S, z), (-3.3 * S, 22.5 * S, z)], [(3.3 * S, 15.9 * S, z), (-3.3 * S, 15.9 * S, z)]], stamp_mask(ring_, lambda c: .5 - c.P[..., 0] / (6.6 * S), lambda c: .5 - (c.P[..., 1] - 19.2 * S) / (6.6 * S), 'shu', .5, True), density=6 if not big else 4, two_sided=False, smooth=False, occlude=False)
    # 腕: 一本の横木。藁と縄で巻く
    ud = m.bone('ude', 'mi', q(0, 21.6, 0))
    ud.tube([q(-10.5, 21.2, .4), q(-5, 21.8, 0), q(5, 21.8, 0), q(10.5, 21.2, .4)], [1.05 * S, 1.25 * S, 1.25 * S, 1.05 * S], OAK(.56, axis='x') + used(.5), segs=8, n=5, density=d4)
    for s in (-1, 1):
        ud.tube([q(s * 6.2, 21.6, .1), q(s * 9.4, 21.3, .3)], [1.55 * S, 1.45 * S], straw(tone=.54, pitch=.5 * S), segs=9, n=1, density=d4)
        for x in (6.6, 7.8, 9.0):
            ud.torus(q(s * x, 21.5, .2), 1.62 * S, .26 * S, nawa('wara', .40, .7, along='y'), axis='x', segs=10, ring=5, density=d4)
    # 胴巻きの藁
    mi.lathe(pr((3.7, 13.0), (4.5, 12.5), (4.6, 10.0), (4.3, 7.6), (3.6, 7.1)), straw(tone=.50, pitch=.62 * S), segs=14, density=d4)
    for y in (11.6, 10.8, 8.6):
        mi.torus((0, y * S, 0), 4.62 * S, .36 * S, nawa('wara', .42, .8, along='y'), axis='y', segs=16, ring=5, density=d4)
    if big:
        # 大木人: 鉄の帯と、角の立った肩
        for y in (15.2, 5.2):
            mi.lathe(pr((3.7, y + .8), (4.25, y + .6), (4.25, y - .6), (3.6, y - .8)), ring_iron(), segs=12, density=3)
        for s in (-1, 1):
            mi.taper(q(s * 5.2 - 2.6, 22.6, -2.8), q(s * 5.2 + 2.6, 26.0, 2.8), OAK(.52, axis='x') + used(.5), top=(.72, .72), rot=(0, 0, -s * 12), pivot=q(s * 5.2, 23, 0))
            at.taper(q(s * 2.1 - .7, 31.0, -1.4), q(s * 2.1 + .7, 35.4, 0), ring_iron(.5), top=(.2, .2), rot=(-14, 0, -s * 18), pivot=q(s * 2.1, 31, -.7))
        mi.torus(q(0, 25.0, 0), 3.3 * S, .5 * S, nawa('wara', .56, .9, along='y'), axis='y', segs=16, ring=6, density=3)
        for k in range(4):
            a = math.radians(-54 + 36 * k)
            p = np.array(q(math.sin(a) * 3.8, 24.6, -math.cos(a) * 3.8))
            sh = m.bone(f'shide_{k + 1}', 'mi', p, dyn=dict(stiff=.05, damp=.86, grav=.5, drag=.95, limit=[85, 30, 60], wind=1.6))
            e = np.array([math.cos(a), 0, math.sin(a)]) * S
            for j in range(3):
                c = p + np.array([0, -(.9 + j * 1.45) * S, 0]) + e * (.55 if j % 2 else -.15)
                sh.plane(c - e * .72 + [0, .8 * S, 0], c + e * .72 + [0, .8 * S, 0], c - e * .72 + [0, -.8 * S, 0], paper(tone=.6), density=3)
    return m


def mushiro():
    """筵。編んだ藁の敷物"""
    from nk.content.mokujin import straw
    m = Model('souzou/keiko_mushiro', 3, seed=15)
    b = m.bone('root')

    @layer
    def ami(c):
        c.base('wara', .52)
        u, v = c.P[..., 0], c.P[..., 2]
        over = (np.floor(v / .8) + np.floor(u / 3.2)) % 2 == 0
        c.tone += np.where(over, .10, -.08) + (noise(np.stack([u * .5, v * 3.4, u * 0], -1), 1.0, 5) - .5) * .34
        c.tone[(v / .8) % 1 < .18] -= .16
        c.fill(AI, (np.abs(np.abs(v) - 13.0) < .9), .5)
    b.cbox((0, .35, 0), (22, .7, 30), ami(), density=3)
    for s in (-1, 1):
        for k in range(18):
            x = -10.4 + k * 1.22
            b.plane((x - .4, .3, s * 15), (x + .4, .3, s * 15), (x - .4 + .2 * (k % 3 - 1), .1, s * (16.3 + .5 * (k % 2))), straw(tone=.58), density=3)
    return m


def andon():
    """行灯。黒漆の四つ脚と、灯の透ける紙。面に木人の墨絵の代わりの「修」の一字"""
    m = Model('souzou/keiko_andon', 3, seed=16)
    b = m.bone('root')
    kuro = lacquer(KURO, tone=.44)
    for sx in (-1, 1):
        for sz in (-1, 1):
            b.taper((sx * 3.6 - .5, 0, sz * 3.6 - .5), (sx * 3.6 + .5, 16.6, sz * 3.6 + .5), kuro, top=(.8, .8))
    for y in (2.2, 5.0, 15.4):
        for s in (-1, 1):
            b.cbox((0, y, s * 3.6), (7.4, .7, .7), kuro)
            b.cbox((s * 3.6, y, 0), (.7, .7, 7.4), kuro)
    b.cbox((0, 4.6, 0), (6.6, .4, 6.6), kuro)
    h = m.bone('hi', 'root')
    mk = brush(['修'], 40, 60, 40)

    @layer
    def kami(c):
        c.base((0xC88A3C, 0xF6D690, 0xFFF6DC), .62)
        y = (c.P[..., 1] - 5.2) / 10
        c.tone += .22 - np.abs(y - .35) * .5
        c.tone += (noise(c.q(1.2), 1.0, 4) - .5) * .12
        c.glow[:] = np.array([1.0, .74, .38]) * np.clip(1.05 - np.abs(y - .35) * .95, .3, 1)[..., None]
        c.ga[:] = .9
        if c.face in ('n', 's'):
            q = np.clip(((c.P[..., 1] - 5.6) / 9.0), 0, .999)
            u = np.clip(.5 - c.P[..., 0] * (1 if c.face == 'n' else -1) / 6.0, 0, .999)
            ink = mk[((1 - q) * 59).astype(int), (u * 39).astype(int)] > .45
            c.fill('sumi', ink, .25)
            c.ga[ink] = .1
    h.cbox((0, 10.2, 0), (6.7, 9.8, 6.7), kami())
    b.taper((-4.7, 16.4, -4.7), (4.7, 18.2, 4.7), kuro, top=(.55, .55))
    b.torus((0, 18.9, 0), .9, .22, gold(tone=.55), axis='x', segs=10, ring=5)
    m.locator('hi', 'root', (0, 10, 0))
    return m


def hata():
    """幟。竹の竿に藍の布、白抜きの「稽古」"""
    m = Model('souzou/keiko_hata', 3, seed=17, max_size=1024)
    b = m.bone('root')
    take = wood((0x3E4A20, 0x7E8C44, 0xC8CE86), tone=.55, grain=.4)
    b.lathe([(.5, 50.5), (.6, 38), (.62, 20), (.7, 0)], take, segs=8, density=3)
    for y in (12, 24, 36, 47):
        b.lathe([(.6, y + .3), (.86, y), (.6, y - .3)], take, segs=8, density=3)
    b.lathe([(.05, 52.6), (.8, 51.6), (.8, 50.8), (.3, 50.2)], gold(tone=.56), segs=8, density=3)
    b.cbox((4.6, 48.4, 0), (10.2, .55, .55), take, density=3)
    for k in range(3):
        a = math.radians(120 * k + 30)
        b.tube([(0, 5, 0), (math.cos(a) * 5.5, 0, math.sin(a) * 5.5)], [.4, .5], take, segs=6, n=1, density=3)
    mk = brush(['稽古'], 60, 140, 56, 1.05)
    prev = 'root'
    N, top, bot = 6, 47.8, 14.0
    dy = (top - bot) / N
    for i in range(N):
        y0 = top - i * dy
        n = f'nuno_{i + 1}'
        k = m.bone(n, prev, (.9, y0, 0) if i == 0 else (4.8, y0, 0), dyn=dict(stiff=.10, damp=.84, grav=.35, drag=.95, limit=[34, 24, 12], wind=1.3))

        @layer
        def some(c, i=i):
            cloth(AI, fold=.16, weave=.7, tone=.46)(c)
            u = np.clip(.5 - (c.P[..., 0] - 5.0) / 8.4, 0, .999)
            v = np.clip((top - 1 - c.P[..., 1]) / (top - bot - 6), 0, .999)
            c.fill('washi', mk[(v * 139).astype(int), (u * 59).astype(int)] > .45, .62)
            c.fill(SHU, (c.P[..., 1] < bot + 3.4) & (c.P[..., 1] > bot + 1.6), .5)
        k.surface([[(9.3, y0, 0), (.9, y0, 0)], [(9.3, y0 - dy, 0), (.9, y0 - dy, 0)]], some(), density=3.5, two_sided=True, smooth=False)
        prev = n
    return m


# ---------------------------------------------------------------- 書き出し
EXTRA = dict(makijiku=makijiku, keiko_tatsu=lambda: keiko('tatsu'), keiko_aruku=lambda: keiko('aruku'), keiko_ookii=lambda: keiko('ookii'), keiko_mushiro=mushiro, keiko_andon=andon, keiko_hata=hata)
GUI_HIDE = dict(mujin_no_magatama=['hi'], sokuin_no_yubinuki=['in'], shoukaku_no_inrou=['hikari'], kokuten_no_sunadokei=['suji'])


def icon(m, name, path):
    """立体から 32x32 の品の絵を起こす（画面では立体を描く。絵は割れる粒や他の mod の一覧用）"""
    from nk.render import Cam, Mesh, bounds, render
    me = Mesh(m)
    off = set(GUI_HIDE.get(name, []))
    me.P[np.isin(np.array(me.names)[me.bi], list(off))] = 0
    lo, hi = bounds(me, None)
    c = (lo + hi) / 2
    d = float(np.linalg.norm(hi - lo)) / 2 / math.tan(math.radians(14)) * .90
    a = np.asarray(render([(me, None)], Cam(35, 22, d, c, 28), (256, 256), ground=False, bg=(255, 0, 255)).convert('RGB') if 'bg' in render.__code__.co_varnames else render([(me, None)], Cam(35, 22, d, c, 28), (256, 256), ground=False).convert('RGB'), float)
    key = a[0, 0]
    al = (np.abs(a - a[:, :1]).sum(-1) > 26).astype(float)
    im = Image.fromarray(np.dstack([a, al * 255]).astype('uint8'), 'RGBA')
    pm = np.dstack([a * al[..., None], al * 255]).reshape(32, 8, 32, 8, 4).mean((1, 3))
    q = pm[..., 3:] / 255
    rgb_ = np.where(q > 0, pm[..., :3] / np.maximum(q, .01), 0)
    Image.fromarray(np.dstack([rgb_.clip(0, 255), (q[..., 0] > .45) * 255]).astype('uint8'), 'RGBA').save(path)


def build(names, sheet=None):
    from models import sheet_row
    rows = []
    for n, fn in {**ITEMS, **EXTRA}.items():
        if names and n not in names:
            continue
        m = fn()
        m.finish(verbose=False)
        m.save()
        if n in ITEMS:
            with open(f'{ASSETS}/nk_models/item/{n}.display.json', 'w', encoding='utf-8') as f:
                json.dump(SHOW[n], f, ensure_ascii=False)
            icon(m, n, f'{ASSETS}/textures/item/{n}.png')
            with open(f'{ASSETS}/models/item/{n}.json', 'w', encoding='utf-8') as f:
                f.write(json.dumps({'parent': 'item/generated', 'textures': {'layer0': f'ninkai:item/{n}'}}, indent=1) + '\n')
        if sheet:
            rows.append(sheet_row(m, f'{n} {m.count() if hasattr(m, "count") else ""}', None, GUI_HIDE.get(n, []), size=(360, 320)))
    if rows:
        w, h = rows[0].size
        out = Image.new('RGB', (w, h * len(rows)))
        for i, t in enumerate(rows):
            out.paste(t, (0, i * h))
        out.save(sheet)
    print('[souzou] 模型 ok')


if __name__ == '__main__':
    a = sys.argv[1:]
    out = None
    if '--sheet' in a:
        i = a.index('--sheet')
        out = a[i + 1]
        del a[i:i + 2]
    if a == ['kami']:
        import souzou_kami
        souzou_kami.main()
    else:
        build(a, out)
