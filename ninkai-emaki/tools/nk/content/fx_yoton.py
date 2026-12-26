"""熔遁の模型: 熔岩大入道（寝起きの悪い岩の坊主）と、地獄釜（鬼の顔を鋳込んだ鉄の大釜）。

    tools/dev/heavy.sh python3 tools/nk/content/fx_yoton.py [yougan_nyudou|jigokugama …] [--view 出力先] [--quick]

絵は灰色で描き、FxModel.skin(Yougan.KARA) で染める。0.42 までが冷えた岩、0.5 から上が灼けた色。
"""
import math
import os
import sys

import numpy as np

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk.content import fx_beasts as B
from nk.content.fx_beasts import Moves as Raw, add, both
from nk.content.fx_ougi import carve, front_z, rings
from nk.fxkit import *
from nk.mathx import bezier, fbm, norm, smoothstep
from nk.model import Model, V
from nk.paint import layer



class Moves(Raw):
    """役者の言葉で書く回転: x+ = 前へ屈む（腕は x- で前へ上げる）、y+ = 本人の左へ向く、腕の z+ = 体から離す。
    模型の座標（正面 -Z、右半身 -X）では符号が逆になるので、ここで直す"""

    def k(self, t, ease='smooth', **ch):
        o = {}
        for c, v in ch.items():
            n, q = self._tr(c)
            if q == 'rot':
                x, y, z = v
                v = (-x, -y, z if n.startswith('arm_') and abs(x) > 90 else -z)
            o[c] = v
        return super().k(t, ease, **o)


KARA = [0, 0x08070B, .14, 0x1B1820, .28, 0x423C40, .42, 0x7E746E, .50, 0x5A2018, .60, 0xA01C08, .72, 0xE04C10, .85, 0xFFA83C, 1, 0xFFF2C8]


class _Iwa(type(GREY)):
    """岩の階調。どれだけ照っても 0.44 を超えず、灼けた色へ入らない"""
    KT, KV = (0, .2, .5, .8, 1.0), (.03, .10, .25, .37, .44)


IWA = _Iwa()


def heat(c, v, mask):
    """灼けた所。陰影を受けない明るさ v（0.5〜1）を、そのまま置く"""
    g = np.round(np.clip(v, 0, 1) * 40) / 40
    c.raw[mask] = np.repeat(g[..., None], 3, -1)[mask] if isinstance(g, np.ndarray) else g
    c.rawm[mask] = True


def worley3(p, seed):
    """3次元の泡。f1, f2, 番号"""
    q = np.floor(p).astype(int)
    f = p - q
    d1, d2, k1 = np.full(p.shape[:-1], 9.0), np.full(p.shape[:-1], 9.0), np.zeros(p.shape[:-1], int)

    def h(a, s):
        v = np.sin(a[..., 0] * 127.1 + a[..., 1] * 311.7 + a[..., 2] * 74.7 + s) * 43758.5453
        return v - np.floor(v)
    for i in range(-1, 2):
        for j in range(-1, 2):
            for k in range(-1, 2):
                c = q + np.array([i, j, k])
                o = np.stack([h(c, seed + s * 19.19) for s in range(3)], -1) * .85 + .07
                d = np.linalg.norm(np.array([i, j, k]) + o - f, axis=-1)
                idn = (h(c, seed + 77) * 997).astype(int)
                near = d < d1
                d2 = np.where(near, d1, np.minimum(d2, d))
                k1 = np.where(near, idn, k1)
                d1 = np.where(near, d, d1)
    return d1, d2, k1


@layer
def iwa(c, size=5.2, tone=.30, burn=.50, width=.055, rope=.05, seed=0):
    """冷えた熔岩の肌: 板に割れ、縄の皺が寄り、灼けた割れ目は burn の割合だけ残る"""
    p = c.W / size + (fbm(c.W, .22, 40 + seed, 3)[..., None] - .5) * np.array([.7, .5, .6])
    f1, f2, k = worley3(p, 3.1 + seed)
    e = f2 - f1
    r = np.random.default_rng(17).random(997)[k % 997]
    dirn = np.random.default_rng(18).normal(size=(997, 3))[k % 997]
    dirn /= np.linalg.norm(dirn, axis=-1, keepdims=True)
    along = (c.W * dirn).sum(-1)
    c.base(IWA)
    c.tone[:] = tone + .24 + (r - .5) * .20 + rope * np.sin(along * 3.4 + 5 * fbm(c.W, .3, 9, 2)) + (fbm(c.W, .9, 5, 2) - .5) * .16
    c.tone += .13 * np.exp(-((e - .13) / .045) ** 2)          # 欠けた角
    c.tone *= .45 + .55 * smoothstep(.02, .12, e)               # 継ぎ目の影
    live = smoothstep(1 - burn - .10, 1 - burn + .10, fbm(c.W, .11, 60 + seed, 2) * 1.25 - .12)
    w = width * (.5 + 1.2 * live)
    hot = (e < w) & (live > .25)
    heat(c, .56 + .30 * live * (1 - e / np.maximum(w, 1e-6)), hot)


@layer
def nawa(c, n=6, tone=.27, bow=2.2, burn=.4):
    """縄状熔岩の布。V が流れの向き、弓なりの皺が下へ重なる。皺の谷の幾つかが灼けている"""
    u = c.U * 2 - 1
    ph = c.V * n * 3.2 - bow * (1 - u * u) + .5 * (fbm(c.W, .25, 4, 3) - .5) * 4
    s = ph - np.floor(ph)
    c.base(IWA)
    c.tone[:] = tone + .30 + .34 * np.sin(s * np.pi) ** .8 - .12 + (fbm(c.W, .8, 6, 2) - .5) * .12
    c.tone -= .14 * smoothstep(.80, 1, np.abs(u))
    pick = np.random.default_rng(5).random(64)[np.floor(ph).astype(int) % 64]
    heat(c, .58 + .22 * (1 - np.abs(u)), (s < .13) & (pick < burn) & (np.abs(u) < .80))
    heat(c, .66 + .10 * np.sin(c.V * 40), (np.abs(u) > .88) & (np.abs(u) < .96))


@layer
def netu(c, lo=.66, hi=.92, axis='r'):
    """灼けた芯。中ほど明るい"""
    d = np.hypot(c.U * 2 - 1, c.V * 2 - 1) if axis == 'r' else np.abs(c.U * 2 - 1)
    n = fbm(c.W, .7, 21, 2) - .5
    heat(c, np.clip(hi - (hi - lo) * d ** 1.3 + n * .16, .5, .98), np.ones(c.tone.shape, bool))


def column(b, p, d, r, h, mat, seed):
    """玄武岩の六角の柱。頭は少し傾いて欠ける"""
    rg = np.random.default_rng(seed)
    d = norm(V(*d))
    b.tube([V(*p), V(*p) + d * h * .5, V(*p) + d * h], [r, r * .97, r * .90], mat, segs=6, n=3, smooth=False, density=2, twist=rg.uniform(-8, 8), name='column')


# ================================================================ 熔岩大入道
def yougan_nyudou():
    """腰から上だけを熔岩の池から出した、岩の大坊主。肩に埋もれた大きな禿げ頭の天辺が小さな火口になっている。重い瞼、潰れた鼻、
    受け口に短い牙が二本、垂れた耳に熔岩の輪、岩の大数珠、縄状熔岩の袈裟。原点は腰（池の面）、正面 -Z。"""
    m = Model('jutsu/yougan_nyudou', density=2, seed=61, max_size=1024)
    waist = m.bone('waist', None, (0, 0, 0))
    chest = m.bone('chest', 'waist', (0, 8, 1))
    skin = iwa(6.0, .30, .46) + planes(.24)
    BELLY = [(14, 15.0, 11.0, 9.0, .10), (9, 16.6, 13.4, 9.6, .08), (3, 16.4, 13.2, 10, .06), (-4, 17.6, 13.6, 12, .05), (-11, 21, 17, 15, .03)]
    CHEST = [(33.6, 7, 4.0, 6.4, 0, 1.6), (32.2, 13.4, 7.2, 9.4, .10, 1.4), (29.0, 18.8, 9.6, 11.6, .14, 1.2), (24.5, 20.2, 11.0, 12.0, .16, .8), (19.5, 18.4, 11.0, 10.8, .14, .4), (15.0, 16.0, 10.8, 9.6, .10), (9.5, 15.4, 12.0, 9.2, .10)]
    deep = carve([(0, 12), (.3, 6), (0, 1)], .8, .22, .10) + carve([(3, 15.5), (9, 14.0), (14.5, 16.5)], 1.0, .26, .16) + carve([(1.0, 23.0), (7, 20.6), (13, 22.6), (16.5, 27)], 1.0, .26, .16)
    rings(waist, BELLY, skin + deep, 20, name='belly')
    rings(chest, CHEST, skin + deep, 22, name='chest')
    MS, MW = m.bone('mus_r', 'chest', (0, 0, 0)), m.bone('mwa_r', 'waist', (0, 0, 0))
    lump = iwa(5.0, .35, .40, seed=2) + planes(.30) + add(lambda c: -.18 * smoothstep(.6, 1.0, np.hypot(c.U * 2 - 1, c.V * 2 - 1)))
    dome(MS, (-8.4, 25.2, front_z(CHEST, 8.4, 25.2) + .9), (-.18, -.10, -1), 8.6, 6.0, lump, bulge=3.2, roll=10, seg=7, density=2, name='pec')
    dome(MW, (-5.6, 5.0, front_z(BELLY, 5.6, 5) + 1.4), (-.22, -.05, -1), 7.6, 7.4, lump, bulge=2.6, seg=6, density=2, name='hara')
    # 臍の灼けた渦
    dome(waist, (0, 4.6, front_z(BELLY, 0, 4.6) - .9), (0, -.1, -1), 1.7, 1.5, netu(.6, .86), bulge=.3, seg=3, density=3, name='heso')
    # 背と肩に突き出した玄武岩の柱
    col = iwa(3.4, .27, .22, rope=0, seed=4) + planes(.34) + add(lambda c: .22 * smoothstep(.16, 0, c.V))
    rg = np.random.default_rng(3)
    for i, (x, y, z, r, h) in enumerate(((-13.0, 29.0, 4.0, 3.0, 9.5), (-17.4, 27.6, 3.2, 2.6, 7.5), (-10.0, 28.5, 8.0, 2.8, 11.5), (-14.6, 25.5, 8.4, 2.9, 9.0), (-5.0, 27.4, 10.4, 3.0, 11.0), (-9.2, 21.0, 11.2, 2.7, 8.0), (-19.2, 24.0, 5.0, 2.2, 6.6), (-3.2, 19.0, 11.6, 2.6, 7.6))):
        column(MS, (x, y - 2, z - 1), (x * .035 + rg.uniform(-.1, .1), .72, .42 + rg.uniform(-.12, .12)), r, h + 2, col, i)

    # ---- 首と頭。肩より前へ突き出し、いつも少し俯いている
    neck = m.bone('neck', 'chest', (0, 29, -2))
    rings(neck, [(39, 6.6, 6.0, 6.0, .06, -4.6), (35, 7.8, 7.0, 7.0, .06, -3.4), (31, 9.4, 7.4, 7.6, .06, -1.8), (28.5, 11, 6.4, 8, .06, -.6)], skin + groove([(2.4, 38, -10), (2.0, 33, -9), (1.4, 30, -8)], .6, .24, .12) + groove([(5.6, 38, -8), (5.6, 33, -8)], .5, .22, .10), 14, name='neck')
    head = m.bone('head', 'neck', (0, 36, -6))
    jaw = m.bone('jaw', 'head', (0, 38.0, -5.5))
    face = iwa(4.4, .34, .34, width=.05, seed=6) + planes(.26) + groove([(2.6, 41.6, -15), (6.0, 40.0, -14), (8.2, 37.4, -12), (8.6, 35.0, -10)], .6, .28, .18) \
        + groove([(.7, 50.0, -13.6), (1.6, 48.2, -14.4), (1.3, 46.4, -15)], .5, .28, .18) + groove([(1.6, 52.6, -12.6), (5.0, 52.2, -12), (8.0, 50.4, -10)], .5, .22, .16) + groove([(1.2, 54.8, -11.4), (4.2, 54.6, -11), (7.2, 53.0, -9)], .45, .20, .14)
    HEAD = [(57.6, 4.4, 4.2, 4.6, 0, -4.4), (56.4, 7.4, 6.6, 7.6, .03, -4.6), (53.6, 9.8, 8.4, 9.8, .06, -5.0), (50.0, 11.0, 9.2, 10.6, .08, -5.2), (47.0, 11.2, 9.4, 10.4, .10, -5.4), (44.4, 10.8, 8.6, 9.8, .10, -5.6), (41.6, 11.2, 9.2, 8.8, .12, -5.8), (38.6, 10.6, 9.6, 7.6, .14, -6.0), (36.8, 9.4, 8.8, 6.0, .14, -6.0)]
    rings(head, HEAD, face, 22, density=3, caps=(False, True), name='head')
    # 天辺の火口
    rim = iwa(3.2, .32, .70, seed=8) + planes(.3)
    head.lathe([(4.7, 0), (4.4, 1.9), (3.4, 2.3), (2.7, 1.2), (2.2, -.4)], rim, center=(0, 57.0, -4.4), segs=12, density=3, name='kakou', smooth=False)
    dome(head, (0, 56.9, -4.4), (0, 1, 0), 2.9, 2.9, netu(.72, .95), up=(0, 0, -1), bulge=.35, seg=4, density=3, name='yu')
    # 下顎。受け口で、上顎より前へ出る
    jm = iwa(4.0, .33, .36, width=.05, seed=11) + planes(.24) + groove([(0, 32.6, -17), (4.0, 32.4, -16), (7.4, 34.0, -13)], .5, .24, .16)
    rings(jaw, [(38.0, 9.6, 10.8, 4.6, .18, -6.0), (35.8, 10.4, 11.4, 4.8, .20, -6.0), (33.2, 9.6, 10.8, 4.2, .16, -6.0), (31.2, 7.0, 8.4, 3.0, .12, -6.4), (30.2, 3.6, 5.0, 2.0, .10, -7.4)], jm, 18, density=3, caps=(False, True), name='jaw')
    rings(jaw, [(38.4, 8.4, 9.6, 3.2, .16, -6.0), (37.2, 8.6, 9.8, 3.2, .16, -6.0)], netu(.70, .95), 16, caps=(True, False), density=2, occlude=False, name='throat')
    rings(head, [(37.6, 8.6, 8.2, 3.0, .14, -6.0), (36.7, 8.4, 8.0, 3.0, .14, -6.0)], netu(.60, .84), 16, caps=(False, True), density=2, occlude=False, name='palate')
    S, J = m.bone('fside_r', 'head', (0, 0, 0)), m.bone('jside_r', 'jaw', (0, 0, 0))
    iv = base(.92, IWA) + planes(.30) + add(lambda c: -.34 * smoothstep(.45, 1, c.V)) + strokes(4, .10, .6)
    J.horn([(-6.0, 36.6, -15.4), (-6.8, 39.8, -17.0), (-6.4, 43.4, -17.2)], 1.45, iv, segs=6, n=4, density=3, name='kiba')
    th = base(.80, IWA) + planes(.34) + strokes(3, .08, .6)
    for i, x in enumerate((-1.2, -3.6)):
        J.taper((x - 1.05, 37.0, -17.0 + .25 * i), (x + 1.05, 39.1 - .3 * i, -15.2 + .25 * i), th, top=(.86, .8), density=3, name='ha')
    lip = iwa(3.0, .27, .10, seed=13) + planes(.28)
    S.tube([(0, 38.6, -15.9), (-4.4, 38.4, -15.2), (-8.6, 37.2, -12.2), (-10.6, 35.4, -8.6)], [1.35, 1.35, 1.1, .5], lip, segs=6, n=7, density=3, name='lip')
    J.tube([(0, 36.8, -17.2), (-4.8, 36.7, -16.4), (-8.8, 36.8, -13.2), (-10.6, 36.4, -9.0)], [1.35, 1.3, 1.0, .4], lip, segs=6, n=7, density=3, name='lip')
    # 潰れた鼻
    nose = iwa(3.4, .36, .12, seed=14) + planes(.34)
    head.taper((-2.2, 42.0, -18.0), (2.2, 47.4, -13.4), nose, top=(.62, .55), shift=(0, 1.8), density=3, name='nose')
    dome(head, (0, 42.6, -17.2), (0, -.15, -1), 2.7, 2.1, nose, bulge=2.0, seg=5, density=4, name='nose')
    dome(S, (-3.4, 42.0, -15.6), (-.45, -.1, -1), 2.2, 1.7, nose + shade_at((3.0, 41.0, -17.4), 1.1, -.5), bulge=1.8, seg=4, density=4, name='nose')
    dome(S, (-7.8, 41.6, -13.2), (-.5, .05, -1), 3.2, 2.3, iwa(3.6, .38, .20, seed=15) + planes(.3), bulge=2.2, roll=16, seg=5, density=3, name='hoo')
    # 目。くぼみ → 灼けた玉 → 上から被さる重い瞼（骨 lid を x に回すと開く）
    en = norm(V(-.30, -.04, -1))
    E0 = V(-5.2, 46.0, -14.2)
    dome(S, E0, en, 3.5, 2.5, base(.05), bulge=.3, roll=8, seg=5, density=4, name='socket')
    dome(S, E0 + en * .2, en, 2.5, 2.1, eye_mat(iris=.86, pupil=.26, white=.74, look=(.16, -.10)), bulge=1.4, roll=4, seg=6, density=7, name='eye')
    lidm = iwa(2.8, .30, .0, seed=16) + planes(.30) + add(lambda c: .16 * smoothstep(.82, .98, c.V))

    def shell(bone, up, r=3.45):
        """玉に被さる殻。上瞼は後ろから前の縁まで"""
        g = []
        c0 = E0 + en * (-1.0)
        side = norm(np.cross(V(0, 1, 0), en))
        for i in range(6):
            a = math.radians((100 - 100 * i / 5) if up else (-95 + 72 * i / 5))
            row = []
            for j in range(9):
                b = math.radians(-82 + 164 * j / 8)
                d = side * math.sin(b) * 1.10 + (en * math.cos(a) + V(0, 1, 0) * math.sin(a)) * math.cos(b)
                row.append(c0 + d * r)
            g.append(row)
        G = np.array(g)
        n = np.cross(G[3, 4] - G[2, 4], G[2, 5] - G[2, 4])
        if n @ (G[2, 4] - c0) < 0:
            G = G[:, ::-1]
        bone.surface(G, lidm, two_sided=True, smooth=False, density=4, name='lid')
    L_, LL = m.bone('lid_r', 'head', E0 + en * (-1.0)), m.bone('lidu_r', 'head', E0 + en * (-1.0))
    shell(L_, True)
    shell(LL, False)
    BR = m.bone('brow_r', 'head', (-5.6, 49.2, -13))
    BR.tube([(-1.0, 48.8, -15.0), (-3.6, 49.8, -15.6), (-7.4, 49.8, -14.0), (-10.4, 48.0, -10.4)], [1.5, 2.0, 1.8, .8], iwa(3.0, .29, .16, seed=17) + planes(.34), segs=7, n=7, density=3, name='browbone')
    # 垂れた大きな耳と、熔岩の輪
    EA = m.bone('ear_r', 'head', (-10.8, 45, -4), dyn=dict(stiff=.4, damp=.8, grav=-.02, drag=.3, limit=[14, 10, 12]))
    ear = iwa(3.6, .31, .12, seed=18) + planes(.28)
    dome(EA, (-12.2, 45.0, -4.0), (-.8, .1, -.55), 3.0, 4.6, ear + shade_at((12.8, 45.4, -5), 2.0, -.26), bulge=1.0, roll=8, seg=5, density=3, name='ear')
    EA.tube([(-11.8, 42.2, -4.4), (-12.8, 38.6, -4.6), (-12.8, 34.6, -4.6)], [1.7, 1.8, 2.1], ear, segs=7, n=4, squash=.6, density=3, name='ear')
    EA.torus((-12.9, 33.4, -4.6), 2.3, .62, netu(.62, .90, 'u'), segs=11, ring=5, axis='x', density=3, name='wa')

    # ---- 腕。猩々のように長く、肘から先が岩の丸太
    arm = m.bone('arm_r', 'chest', (-19.0, 27.0, .8))
    fore = m.bone('fore_r', 'arm_r', (-27.0, 14.0, .6))
    hand = m.bone('hand_r', 'fore_r', (-30.0, -2.0, -1.2))
    rings(arm, [(33.6, 2.6, 2.4, 2.4, 0, .8, -20.4), (32.4, 6.2, 5.6, 5.4, .06, .8, -20.8), (29.6, 8.4, 7.4, 7.0, .10, .8, -21.4), (26.0, 8.4, 7.6, 7.2, .12, .8, -22.6), (22.0, 7.2, 6.8, 6.4, .12, .7, -24.2), (18.0, 6.0, 5.8, 5.4, .10, .6, -25.6), (13.2, 5.2, 5.0, 5.0, .08, .6, -27.0)], skin, 15, caps=(True, True), density=2, name='arm')
    rings(fore, [(16.6, 5.0, 4.8, 5.2, .10, .6, -26.4), (13.2, 7.0, 6.6, 6.6, .14, .5, -27.0), (8.4, 8.2, 7.6, 7.2, .16, .2, -28.0), (3.0, 7.6, 7.0, 6.6, .16, -.4, -29.0), (-1.6, 6.2, 5.8, 5.6, .14, -1.0, -29.8)], iwa(5.4, .28, .52, seed=3) + planes(.26), 15, caps=(True, True), density=2, name='fore')
    for i, (a, y, h) in enumerate(((-70, 12.0, 6.5), (-20, 11.0, 7.5), (30, 12.5, 6.0), (-45, 5.5, 5.5), (8, 5.0, 6.2))):
        q = math.radians(a)
        column(fore, (-28.0 - math.cos(q) * 5.6, y - 2, .2 + math.sin(q) * 5.6), (-math.cos(q) * .55, .9, math.sin(q) * .55), 2.3, h, col, 20 + i)
    fist = iwa(4.6, .33, .40, seed=9) + planes(.32)
    for q in (-4.6, -1.0, 2.6):                                     # 握った指の境
        fist = fist + groove([(38, -14, q), (38, -7.5, q)], .5, .5, .2)
    hand.taper((-37.4, -14.0, -8.4), (-23.0, -1.0, 6.0), fist, top=(.84, .86), density=2, name='kobushi')
    for i in range(4):
        dome(hand, (-37.0 + 1.0, -11.6 + .4 * (i % 2), -6.6 + 3.7 * i), (-.75, -.55, 0), 2.3, 2.1, iwa(3.0, .38, .10, seed=30 + i) + planes(.3), bulge=1.6, seg=4, density=2, name='fushi')
    hand.taper((-24.6, -11.4, -10.2), (-20.8, -4.6, -4.0), fist, top=(.85, .85), rot=(0, 0, 8), density=2, name='oya')
    m.locator('tip_r', 'hand_r', (-30.0, -13.0, -1.0))
    # 手首の熔けた輪（関節の割れ）
    fore.torus((-29.9, -1.8, -1.2), 5.6, .9, netu(.60, .88, 'u'), segs=14, ring=5, axis='y', density=2, name='wa')
    both(m)
    # 岩の大数珠
    N = 15
    for i in range(N):
        a = math.radians(-112 + 224 * i / (N - 1))
        x, y = math.sin(a) * 14.6, 29.8 - (math.cos(a) + .37) * 11.4
        top = y > 27.5
        z = front_z(CHEST, min(abs(x), 17), max(9.6, min(y, 32))) - 2.0 if not top else -3.4 + 4.6 * (abs(math.degrees(a)) - 90) / 22
        big = 2.5 if i != N // 2 else 3.7
        b = chest
        dome(b, (x, y, z), (math.sin(a) * .5, .15, -1), big, big, base(.20, IWA) + planes(.42) + add(lambda c: .46 * (np.hypot(c.U - .36, c.V - .30) < .14)) if i != N // 2 else base(.2, IWA) + planes(.4) + glow_mon(), bulge=big * 1.15, seg=5, density=3, name='tama')
    # 縄状熔岩の袈裟。左肩から右の腰へ
    G = []
    for i in range(13):
        t = i / 12
        cx, cy = 13.5 - 27 * t, 32.4 - 31 * t ** 1.05
        row = []
        for j in range(6):
            w = (j / 5 - .5) * (8.6 + 2.2 * t)
            x, y = cx + w * .75, cy - w * .66
            secs = CHEST if y > 12 else BELLY
            q = np.clip(abs(x), 0, 15.2)
            z = front_z(secs, q, np.clip(y, -4, 33))
            if 19 < y < 31 and abs(x) > 1:
                z -= 2.6 * math.exp(-((abs(x) - 8.4) / 6) ** 2 - ((y - 25.2) / 5) ** 2)
            if y < 13:
                z -= 2.6 * math.exp(-((abs(x) - 5.6) / 6) ** 2 - ((y - 5) / 6) ** 2)
            row.append((x, y, z - 1.0 - .5 * math.sin(j / 5 * math.pi)))
        G.append(row)
    G = np.array(G)
    n = np.cross(G[7, 2] - G[6, 2], G[6, 3] - G[6, 2])
    if n[2] > 0:
        G = G[:, ::-1]
    chest.surface(G, nawa(7, .26, 2.0, .45), two_sided=True, smooth=False, density=2, name='kesa')
    m.locator('tip_l', 'hand_l', (30.0, -13.0, -1.0))
    m.locator('mouth', 'head', (0, 38, -17))
    m.locator('crater', 'head', (0, 60, -4.4))
    return m


@layer
def glow_mon(c):
    """親玉の印: 火口の渦"""
    x, y = c.U * 2 - 1, c.V * 2 - 1
    d, a = np.hypot(x, y), np.arctan2(y, x)
    s = (a / (2 * np.pi) + d * 1.5) % 1
    heat(c, .82, (d < .78) & (d > .10) & (s < .30))
    heat(c, .90, d < .16)


CLOSED, SLEEPY, OPEN, GLARE = 42, 4, -46, -20
OUT = dict(arm=(-10, 0, 14), fore=(-28, 0, 0), hand=(0, 0, 0))


def lids(k, t, up, low=0, ease='smooth'):
    return k.s(t, ease, lid=(up, 0, 0), lidu=(low, 0, 0))


def nyudou_clips():
    """okiru: 目覚め（0 で頭だけ浮き、62 で据わる）。mati: うたた寝の輪。kobushi_r/_l: 13 で地を打つ。haku: 10 で吐く。funka: 24 で頭の火口が噴く。nemuru: 欠伸して沈む"""
    out = []
    Z = dict(waist=(6, 0, 0), waist_pos=(0, 0, 0), chest=(10, 0, 0), neck=(6, 0, 0), head=(4, 0, 0), jaw=(0, 0, 0))

    def arms(k, t, ease='smooth', **o):
        k.s(t, ease, **{**OUT, **o})
        return k

    # ---- 目覚め
    c = Moves('yougan_nyudou/okiru', 76, 'hold', (0, 5))
    c.k(0, waist_pos=(0, -66, 0), waist=(0, 0, 0), chest=(4, 0, 0), neck=(-6, 0, 0), head=(-4, 0, 0), jaw=(0, 0, 0))
    arms(c, 0, arm=(-4, 0, 4), fore=(-6, 0, 0))
    lids(c, 0, CLOSED)
    c.s(0, brow=(0, 0, -6))
    c.k(9, 'out_cubic', waist_pos=(0, -45, 0), head=(-8, 0, 0))      # 禿げ頭と閉じた瞼だけが、ぬっと浮く
    c.k(17, waist_pos=(0, -47, 0), head=(-6, 0, 3), neck=(-6, 0, 0))
    lids(c, 14, CLOSED)
    c.k(18, 'linear', lid_l=(SLEEPY, 0, 0))                            # 片目だけ開けて、確かめる
    c.k(21, 'out_cubic', lid_l=(OPEN * .6, 0, 0), brow_l=(0, 0, 10), lid_r=(CLOSED, 0, 0), waist_pos=(0, -47, 0))
    c.k(24, 'linear', waist_pos=(0, -49, 0))
    arms(c, 24, arm=(-4, 0, 4), fore=(-6, 0, 0))
    # 池の縁へ両手を突いて、体を引き抜く
    c.k(31, 'out_cubic', waist_pos=(0, 3, 0), waist=(-4, 0, 0), chest=(-6, 0, 0), neck=(-8, 0, 0), head=(-6, 0, 0), jaw=(4, 0, 0))
    arms(c, 31, 'out_cubic', arm=(-34, 0, 34), fore=(-46, 0, 0))
    c.k(36, waist_pos=(0, -2, 0), waist=(8, 0, 0), chest=(12, 0, 0), neck=(8, 0, 0), head=(10, 0, -4), jaw=(0, 0, 0))
    arms(c, 36, arm=(-14, 0, 22), fore=(-34, 0, 0))
    lids(c, 32, SLEEPY)
    c.k(34, lid_l=(SLEEPY, 0, 0))
    lids(c, 38, CLOSED * .8, -6)
    # 大欠伸。両腕を突き上げ、口の奥から火が出る
    c.k(48, 'smooth', waist=(-10, 0, 0), waist_pos=(0, 2, 2), chest=(-16, 0, 0), neck=(-14, 0, 0), head=(-20, 0, 4), jaw=(52, 0, 0))
    arms(c, 48, arm=(-150, 0, 40), fore=(-58, 0, 0))
    lids(c, 46, CLOSED, -16)
    c.k(58, 'linear', waist=(-12, 0, 0), waist_pos=(0, 3, 2), chest=(-19, 0, 0), neck=(-16, 0, 0), head=(-23, 0, -4), jaw=(57, 0, 0))
    arms(c, 58, 'linear', arm=(-160, 0, 44), fore=(-46, 0, 0))
    lids(c, 58, CLOSED, -18)
    # 口を閉じ、起こした相手を睨む
    c.k(65, 'in_cubic', waist=(10, 0, 0), waist_pos=(0, -1, 0), chest=(16, 0, 0), neck=(10, 0, 0), head=(2, 0, 0), jaw=(0, 0, 0))
    arms(c, 65, 'in_cubic', arm=(-22, 0, 30), fore=(-52, 0, 0))
    lids(c, 63, CLOSED)
    lids(c, 67, GLARE, -14, 'out_cubic')
    c.s(63, brow=(0, 0, -4))
    c.s(67, 'out_cubic', brow=(10, 0, 20), brow_pos=(0, -1.4, -.6))
    c.k(76, **Z)
    arms(c, 76)
    lids(c, 76, SLEEPY, -4)
    c.s(76, brow=(4, 0, 10), brow_pos=(0, -.8, -.3))
    out.append(c)

    # ---- 待ち。息をし、瞼が落ち、こくりと舟を漕いで、びくりと起きる
    c = Moves('yougan_nyudou/mati', 90, 'loop', (6, 5))
    for t, w, h, hz, l in ((0, 6, 4, 0, SLEEPY), (18, 9, 6, 2, 10), (36, 6, 10, 3, 22), (54, 10, 18, 5, CLOSED), (64, 11, 26, 7, CLOSED), (69, 4, -6, -2, OPEN * .7), (78, 6, 2, 0, -8), (90, 6, 4, 0, SLEEPY)):
        q = 'out_cubic' if t == 69 else 'smooth'
        c.k(t, q, waist=(w, 0, 0), waist_pos=(0, -.8 if t in (18, 54) else 0, 0), chest=(w + 4, 0, 0), neck=(h * .6 + 4, 0, 0), head=(h, 0, hz), jaw=(0 if t < 54 else 7 if t < 69 else 0, 0, 0))
        lids(c, t, l, -4, q)
        arms(c, t, q, arm=(-10 - w * .5, 0, 14 + w * .3), fore=(-28 - w * .5, 0, 0))
        c.s(t, q, brow=(4, 0, {54: 2, 64: 2, 69: 18, 78: 14}.get(t, 10)), brow_pos=(0, -.8, -.3))
    out.append(c)

    # ---- 拳。振りかぶって、地を割る
    for s, g in (('r', 1), ('l', -1)):
        o = 'l' if s == 'r' else 'r'
        c = Moves(f'yougan_nyudou/kobushi_{s}', 34, 'hold', (3, 6))

        def two(t, ease, a, f, h, b, bf):
            c.k(t, ease, **{f'arm_{s}': (a[0], a[1] * g, a[2] * g), f'fore_{s}': f, f'hand_{s}': h, f'arm_{o}': (b[0], b[1] * g, -b[2] * g), f'fore_{o}': bf, f'hand_{o}': (0, 0, 0)})
        c.k(0, **Z)
        two(0, 'smooth', (-10, 0, 14), (-28, 0, 0), (0, 0, 0), (-10, 0, 14), (-28, 0, 0))
        lids(c, 0, SLEEPY, -4)
        c.k(8, waist=(-8, -14 * g, 0), waist_pos=(0, 2, 2), chest=(-14, -24 * g, 6 * g), neck=(0, 12 * g, 0), head=(4, 14 * g, 0), jaw=(20, 0, 0))
        two(8, 'smooth', (-176, 0, 24), (-64, 0, 0), (-16, 0, 0), (-28, 0, 30), (-50, 0, 0))
        lids(c, 6, GLARE, -14)
        c.s(6, brow=(10, 0, 22), brow_pos=(0, -1.6, -.6))
        c.k(10.5, 'linear', waist=(-10, -16 * g, 0), waist_pos=(0, 3, 3), chest=(-17, -27 * g, 7 * g), neck=(0, 14 * g, 0), head=(6, 15 * g, 0), jaw=(26, 0, 0))
        two(10.5, 'linear', (-184, 0, 22), (-72, 0, 0), (-20, 0, 0), (-30, 0, 32), (-54, 0, 0))
        c.k(13, 'in_cubic', waist=(24, 12 * g, 0), waist_pos=(0, -5, -5), chest=(30, 20 * g, -4 * g), neck=(-10, -10 * g, 0), head=(-14, -10 * g, 0), jaw=(8, 0, 0))
        two(13, 'in_cubic', (-92, 0, 4), (-45, 0, 0), (0, 0, 0), (0, 0, 36), (-60, 0, 0))
        c.k(16, 'out_cubic', waist=(27, 13 * g, 0), waist_pos=(0, -6.4, -6), chest=(33, 21 * g, -4 * g), neck=(-10, -10 * g, 0), head=(-16, -10 * g, 0), jaw=(2, 0, 0))
        two(16, 'out_cubic', (-95, 0, 4), (-50, 0, 0), (0, 0, 0), (4, 0, 38), (-64, 0, 0))
        c.k(22, waist=(25, 12 * g, 0), waist_pos=(0, -5.6, -5.4), chest=(31, 20 * g, -4 * g), neck=(-10, -10 * g, 0), head=(-14, -10 * g, 0), jaw=(0, 0, 0))
        two(22, 'smooth', (-96, 0, 5), (-48, 0, 0), (0, 0, 0), (0, 0, 34), (-58, 0, 0))
        c.k(34, **Z)
        two(34, 'smooth', (-10, 0, 14), (-28, 0, 0), (0, 0, 0), (-10, 0, 14), (-28, 0, 0))
        lids(c, 24, GLARE, -14)
        lids(c, 34, SLEEPY, -4)
        c.s(24, brow=(10, 0, 22), brow_pos=(0, -1.6, -.6))
        c.s(34, brow=(4, 0, 10), brow_pos=(0, -.8, -.3))
        out.append(c)

    # ---- 吐く。頬を膨らませ、痰でも吐くように
    c = Moves('yougan_nyudou/haku', 28, 'hold', (3, 6))
    c.k(0, **Z)
    arms(c, 0)
    lids(c, 0, SLEEPY, -4)
    c.k(8, waist=(-8, 0, 0), waist_pos=(0, 2, 2), chest=(-14, 0, 0), neck=(-12, 0, 0), head=(-14, 0, 5), jaw=(3, 0, 0))
    arms(c, 8, arm=(-26, 0, 30), fore=(-60, 0, 0))
    lids(c, 7, 14, -16)
    c.k(11, 'in_cubic', waist=(14, 0, 0), waist_pos=(0, -2, -3), chest=(20, 0, 0), neck=(10, 0, 0), head=(-14, 0, 0), jaw=(46, 0, 0))
    arms(c, 11, 'in_cubic', arm=(6, 0, 36), fore=(-44, 0, 0))
    lids(c, 11, OPEN * .8, 0, 'in_cubic')
    c.k(16, 'out_cubic', waist=(16, 0, 0), waist_pos=(0, -2.4, -3.4), chest=(22, 0, 0), neck=(12, 0, 0), head=(-15, 0, 0), jaw=(38, 0, 0))
    arms(c, 16, 'out_cubic', arm=(8, 0, 38), fore=(-46, 0, 0))
    c.k(28, **Z)
    arms(c, 28)
    lids(c, 28, SLEEPY, -4)
    c.s(0, brow=(4, 0, 10), brow_pos=(0, -.8, -.3))
    c.s(10, brow=(-6, 0, -8), brow_pos=(0, .6, 0))
    c.s(28, brow=(4, 0, 10), brow_pos=(0, -.8, -.3))
    out.append(c)

    # ---- 堪忍袋。両の拳で地を叩き、俯いて、頭の天辺から噴く
    c = Moves('yougan_nyudou/funka', 62, 'hold', (3, 6))
    c.k(0, **Z)
    arms(c, 0)
    lids(c, 0, SLEEPY, -4)
    c.s(0, brow=(4, 0, 10), brow_pos=(0, -.8, -.3))
    lids(c, 5, GLARE + 6, -16)
    c.s(5, brow=(12, 0, 26), brow_pos=(0, -2.0, -.8))
    for i, t in enumerate((6, 13)):
        c.k(t, waist=(-6, 0, 0), waist_pos=(0, 3, 0), chest=(-10, 0, 0), neck=(-4, 0, 0), head=(-4, 0, 0), jaw=(24, 0, 0))
        arms(c, t, arm=(-120, 0, 30), fore=(-80, 0, 0))
        c.k(t + 3, 'in_cubic', waist=(14, 0, 0), waist_pos=(0, -4, 0), chest=(20, 0, 0), neck=(2, 0, 0), head=(4, 0, 0), jaw=(4, 0, 0))
        arms(c, t + 3, 'in_cubic', arm=(-74, 0, 18), fore=(-14, 0, 0))
    for i in range(7):                                                  # 頭に血が上る: 震えて俯く
        k = 1 if i % 2 else -1
        c.k(18 + i, 'linear', waist=(16, 0, 0), waist_pos=(0, -4 - .3 * i, 0), chest=(22 + i, 0, 1.4 * k), neck=(6 + 2 * i, 0, 1.5 * k), head=(10 + 3 * i, 0, 2.4 * k), jaw=(2, 0, 0))
    arms(c, 20, arm=(-72, 0, 20), fore=(-18, 0, 0))
    c.k(26, 'out_cubic', waist=(14, 0, 0), waist_pos=(0, -5, -2), chest=(22, 0, 0), neck=(18, 0, 0), head=(30, 0, 0), jaw=(30, 0, 0))
    arms(c, 26, 'out_cubic', arm=(-74, 0, 30), fore=(-28, 0, 0))
    lids(c, 26, CLOSED, -20, 'out_cubic')
    for i in range(6):
        k = 1 if i % 2 else -1
        c.k(29 + 4 * i, waist=(14, 0, 0), waist_pos=(0, -4 + 1.2 * k, -2), chest=(21 + 2 * k, 0, k), neck=(17, 0, k), head=(28 + 4 * k, 3 * k, 0), jaw=(28, 0, 0))
    arms(c, 49, arm=(-74, 0, 30), fore=(-28, 0, 0))
    lids(c, 49, CLOSED, -20)
    c.s(49, brow=(12, 0, 26), brow_pos=(0, -2.0, -.8))
    c.k(62, **Z)                                                        # けろりとする
    arms(c, 62)
    lids(c, 56, OPEN, 0)
    lids(c, 62, SLEEPY, -4)
    c.s(56, brow=(-8, 0, -6), brow_pos=(0, 1.0, 0))
    c.s(62, brow=(4, 0, 10), brow_pos=(0, -.8, -.3))
    out.append(c)

    # ---- また寝る。小さく欠伸、腕を枕に、鼻から煙を出して沈む
    c = Moves('yougan_nyudou/nemuru', 70, 'hold', (4, 2))
    c.k(0, **Z)
    arms(c, 0)
    lids(c, 0, SLEEPY, -4)
    c.s(0, brow=(4, 0, 10), brow_pos=(0, -.8, -.3))
    c.k(12, waist=(-4, 0, 0), chest=(-8, 0, 0), neck=(-10, 0, 0), head=(-14, 0, 6), jaw=(34, 0, 0), waist_pos=(0, 1, 0))
    c.k(20, 'linear', waist=(-5, 0, 0), chest=(-9, 0, 0), neck=(-11, 0, 0), head=(-16, 0, 2), jaw=(36, 0, 0), waist_pos=(0, 0, 0))
    c.k(12, 'smooth', arm_r=(-96, 0, 24), fore_r=(-116, 0, 0), arm_l=(-14, 0, -18), fore_l=(-34, 0, 0))   # 片手で頭を掻く
    c.k(16, arm_r=(-102, 0, 26), fore_r=(-110, 0, 0))
    c.k(20, arm_r=(-96, 0, 24), fore_r=(-118, 0, 0), arm_l=(-14, 0, -18), fore_l=(-34, 0, 0))
    lids(c, 12, CLOSED, -14)
    c.s(16, brow=(-4, 0, -4), brow_pos=(0, .4, 0))
    c.k(32, waist=(14, 0, 0), chest=(20, 0, 0), neck=(16, 0, 0), head=(20, 0, 12), jaw=(2, 0, 0), waist_pos=(0, -10, 0))
    arms(c, 32, arm=(-40, 0, 10), fore=(-70, 0, 0))
    c.k(70, 'in_quad', waist=(18, 0, 0), chest=(26, 0, 0), neck=(20, 0, 0), head=(26, 0, 18), jaw=(6, 0, 0), waist_pos=(0, -74, 0))
    arms(c, 70, 'in_quad', arm=(-34, 0, 8), fore=(-66, 0, 0))
    lids(c, 70, CLOSED, 0)
    out.append(c)
    return out


BEASTS = {'yougan_nyudou': (yougan_nyudou, nyudou_clips, None, KARA)}
if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.main(sys.argv[1:])
