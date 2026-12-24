"""奥義の主役の模型: 雷神（天雷神鳴）と紅蓮の大蓮（紅蓮大玉）。

    tools/dev/heavy.sh python3 tools/nk/content/fx_ougi.py [raijin|renge …] [--view 出力先] [--quick]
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
from nk.fxkit import _seg_dist as seg_dist
from nk.mathx import bezier, fbm, norm, smoothstep
from nk.model import Model, V
from nk.paint import layer


def rings(b, secs, mat, segs=14, arc=None, caps=(False, False), **k):
    """縦に積む塊。secs=[(y, 半幅, 前の厚み, 後ろの厚み, 角張り[, 中心z[, 中心x]])…] 上から下へ"""
    a0, a1 = arc or (0, 360)
    g = []
    for sc in secs:
        y, hw, zf, zb, sq = sc[:5]
        cz = sc[5] if len(sc) > 5 else 0
        cx = sc[6] if len(sc) > 6 else 0
        q = 2 + 7 * sq
        row = []
        for i in range(segs + 1):
            a = math.radians(a0 + (a1 - a0) * i / segs)
            x, z = -math.sin(a), -math.cos(a)
            f = (abs(x) ** q + abs(z) ** q) ** (-1 / q)
            row.append((cx + x * f * hw, y, cz + z * f * (zf if z < 0 else zb)))
        g.append(row)
    G = np.array(g, float)
    i, j = len(secs) // 2 - 1, segs // 4
    nn = np.cross(G[i + 1, j] - G[i, j], G[i, j + 1] - G[i, j])
    if nn @ (G[i, j] - V(secs[i][6] if len(secs[i]) > 6 else 0, secs[i][0], secs[i][5] if len(secs[i]) > 5 else 0)) < 0:
        G = G[:, ::-1]
    e = b.surface(G, mat, two_sided=arc is not None, **{'smooth': False, **k})
    for r, c in ((0, caps[0]), (-1, caps[1])):
        if c:
            ring = G[r][:-1]
            n, h = len(ring), len(ring) // 2
            q = np.array([[ring[i] for i in range(h + 1)], [ring[(n - i) % n] for i in range(h + 1)]])
            nn = np.cross(q[1, h // 2] - q[0, h // 2], q[0, -1] - q[0, 0])
            if (nn[1] > 0) != (r == 0):
                q = q[::-1]
            b.surface(q, mat, smooth=False, two_sided=False, **{**k, 'name': 'cap'})
    return e


@layer
def carve(c, pts, w=.5, d=.30, lip=.18, back=False, smooth=6):
    """正面（back=背）から見た線に沿う彫り。奥行きは問わないので、どんな起伏の面にも乗る"""
    q = np.array([(x, y, 0) for x, y in pts], float)
    q = bezier(q, (len(q) - 1) * smooth) if len(q) > 2 else q
    p = np.stack([np.abs(c.P[..., 0]), c.P[..., 1], np.zeros_like(c.P[..., 0])], -1)
    side = (c.WN[..., 2] > .12) if back else (c.WN[..., 2] < -.12)
    dist, al = seg_dist(p, q)
    m = (dist < w * (1 - .7 * np.abs(al * 2 - 1) ** 2.2)) & side
    c.tone[m] -= d
    lo, _ = seg_dist(p + V(0, w * 1.6, 0), q)
    c.tone[(lo < w * .8) & ~m & side] += lip


def front_z(secs, x, y):
    """rings の断面 secs の、正面の面の z"""
    a = np.array([list(q) + [0] * (7 - len(q)) for q in secs][::-1], float)
    hw, zf, sq, cz = (np.interp(y, a[:, 0], a[:, i]) for i in (1, 2, 4, 5))
    q = 2 + 7 * sq
    return cz - zf * max(0.0, 1 - (abs(x) / hw) ** q) ** (1 / q)


@layer
def lid(c, center, r, lo=.18, hi=.86):
    """太鼓の皮: 明るい皮の縁に鋲、中に三つ巴"""
    x, y = (c.P[..., 0] - center[0]) / r, (c.P[..., 1] - center[1]) / r
    d, a = np.hypot(x, y), np.arctan2(y, x)
    c.tone = np.where(d > .84, .22, .62 + .10 * d)
    c.tone = np.where((d > .86) & (d < .96) & (np.abs((a * 12 / (2 * math.pi)) % 1 - .5) < .22), .92, c.tone)
    on = np.zeros(d.shape, bool)
    for i in range(3):
        b = i * 2 * math.pi / 3
        on |= np.hypot(x - .36 * math.cos(b), y - .36 * math.sin(b)) < .20
        q = (a - b) % (2 * math.pi)
        on |= (q < 1.9) & (np.abs(d - (.46 + .10 * q)) < .13 * (1 - q / 1.9))
    c.tone = np.where(on & (d < .8), .08, c.tone)


HAIR = dict(stiff=.30, damp=.80, grav=-.02, drag=.5, limit=[26, 22, 16])


# ================================================================ 雷神
def raijin():
    """雲から半身を乗り出す雷の鬼神。胸から上と両腕、背に八つの太鼓の輪。1px=等身の1/16。原点は腰（雲に沈む所）、正面 -Z。"""
    m = Model('jutsu/raijin', density=2, seed=88, max_size=1024)
    waist = m.bone('waist', None, (0, 0, 0))
    chest = m.bone('chest', 'waist', (0, 9, 0))
    body = base(.50) + planes(.22) + strokes(5, .10, .5, seed=3)
    pec = body \
        + carve([(0, 28.5), (.2, 24), (.1, 20)], .5, .30, .12) + carve([(0, 18), (.2, 12), (0, 4)], .45, .26, .10) \
        + carve([(.6, 20.2), (5.0, 18.4), (10.0, 19.8), (13.0, 24.5)], .8, .32, .22) \
        + carve([(6.8, 17.0), (6.6, 11.0), (5.4, 4.0)], .55, .24, .14) \
        + carve([(8.2, 17.6), (10.4, 15.8), (11.8, 16.6)], .5, .24, .16) + carve([(7.8, 14.4), (9.8, 12.6), (11, 13.2)], .5, .24, .16) + carve([(7.4, 11.0), (9.0, 9.4), (10, 9.8)], .5, .22, .14) \
        + carve([(1.2, 30.4), (6, 29.2), (12, 30.4)], .55, .24, .20) \
        + carve([(0, 31), (0, 4)], .7, .34, .12, back=True) + carve([(2.2, 27), (7.5, 21), (11.5, 24)], .8, .30, .18, back=True) + carve([(1.6, 18), (6, 14), (9.6, 16)], .7, .24, .14, back=True)
    BELLY = [(12, 9.6, 5.8, 5.2, .12), (7, 8.4, 5.0, 4.8, .10), (2, 8.0, 5.0, 4.8, .08), (-4, 9.2, 6.0, 5.6, .05)]
    CHEST = [(32.4, 5.5, 3.2, 5.0, 0, 1.0), (30.8, 10.5, 5.6, 6.4, .12, .6), (28, 13.8, 7.6, 7.2, .18), (24, 14.2, 8.4, 7.4, .20), (20.6, 13.0, 8.0, 7.0, .18), (18.2, 11.8, 7.2, 6.6, .14), (14, 10.4, 6.6, 5.8, .10), (10.5, 9.2, 5.6, 5.2, .10)]
    rings(waist, BELLY, pec, 16, name='belly')
    rings(chest, CHEST, pec, 18, name='chest')
    # 胸板と腹筋は本当に盛り上げる
    MS = m.bone('mus_r', 'chest', (0, 0, 0))
    MW = m.bone('mwa_r', 'waist', (0, 0, 0))
    bulk = base(.58) + planes(.30) + strokes(5, .09, .5, seed=3) + add(lambda c: -.26 * smoothstep(.55, 1.0, np.hypot(c.U * 2 - 1, c.V * 2 - 1)))
    dome(MS, (-6.5, 24.0, front_z(CHEST, 6.5, 24) + .5), (-.16, .06, -1), 6.5, 4.9, bulk, bulge=2.3, roll=8, seg=6, density=2, name='pec')
    for x, y, rx, ry in ((-3.4, 16.4, 3.0, 1.9), (-3.2, 12.6, 2.9, 1.8)):
        dome(MS, (x, y, front_z(CHEST, x, y) + .4), (-.10, 0, -1), rx, ry, bulk, bulge=1.4, seg=4, density=2, name='abs')
    dome(MW, (-3.0, 8.6, front_z(BELLY, 3.0, 8.6) + .3), (-.10, -.05, -1), 2.8, 1.9, bulk, bulge=1.4, seg=4, density=2, name='abs')
    # 虎の皮の腰巻の代わりに、稲妻の模様を染め抜いた帯。結び目は前
    sash = base(.30) + strokes(4, .12, .7, seed=9) + groove([(-9, 1.2, -7), (-3, -.6, -7), (3, 1.4, -7), (9, -.4, -7)], .5, -.46, 0, both=False)
    rings(waist, [(3.4, 9.0, 6.0, 5.6, .10), (2.2, 9.6, 6.6, 6.2, .10), (-1.6, 9.9, 6.9, 6.4, .10), (-2.8, 9.2, 6.2, 6.0, .10)], sash, 16, name='sash')
    # 雲へほどける裾
    cloud = base(.46) + add(lambda c: .34 - .40 * c.V) + strokes(5, .16, .8)
    for i in range(14):
        a = 2 * math.pi * i / 14
        x, z = math.sin(a), math.cos(a)
        tuft(waist, (x * 8.4, -1.6, z * 5.6), (x * (15 + 3 * (i % 2)), -15 - 4 * (i % 3), z * (11 + 2 * (i % 2))), 7.0, cloud, normal=(x, .5, z), sway=1.8 * (-1) ** i, curl=3.2, n=6)

    # ---- 首と頭
    neck = m.bone('neck', 'chest', (0, 30.5, 0))
    rings(neck, [(38.5, 4.4, 4.0, 4.2, .05, -1.0), (34, 4.9, 4.2, 4.6, .05, -.2), (30, 7.0, 4.6, 5.4, .05, .6)], body + groove([(1.4, 37, -5), (1.0, 33, -5), (.6, 30.6, -4.6)], .5, .28, .14) + groove([(3.6, 37, -4), (3.4, 33, -4), (4.6, 30.6, -3.5)], .4, .22, .12), 12, name='neck')
    head = m.bone('head', 'neck', (0, 36.5, -.5))
    jaw = m.bone('jaw', 'head', (0, 38.6, -1.0))
    face = base(.52) + planes(.24) + strokes(4, .07, .6, seed=5) + shade_at((2.9, 43.6, -7), 2.4, -.34) \
        + groove([(1.7, 41.4, -8), (3.6, 40.2, -7.6), (4.5, 38.2, -6.4), (4.4, 36.6, -5.4)], .42, .32, .22) \
        + groove([(.5, 47.6, -8), (1.3, 46.2, -8), (1.2, 45.0, -8)], .34, .30, .20) \
        + groove([(1.4, 49.4, -7.4), (3.4, 49.0, -7), (5.2, 47.6, -5.4)], .34, .22, .18) + groove([(1.0, 51.0, -7), (3.0, 50.8, -6.6), (4.8, 49.8, -5)], .30, .18, .14) \
        + groove([(5.0, 42.6, -6.4), (5.9, 43.8, -4.6), (6.1, 45.4, -3)], .30, .22, .16) \
        + groove([(4.6, 41.4, -6.4), (5.7, 40.6, -4.6), (5.8, 38.8, -3.4)], .30, .22, .14)
    rings(head, [(54.4, 2.0, 1.8, 2.4, 0, .6), (53.0, 4.6, 4.4, 4.8, .05, .2), (50.4, 6.0, 6.2, 6.2, .10), (47.2, 6.3, 6.7, 6.5, .12), (45.4, 6.4, 6.5, 6.4, .12), (43.4, 6.2, 5.9, 6.2, .12), (41.6, 6.1, 6.3, 5.8, .12), (39.8, 5.5, 6.5, 5.2, .14), (38.6, 5.0, 6.1, 4.6, .14)], face, 18, density=4, caps=(True, True), name='head')
    # 下顎（開くと口の中が燃える）
    jm = base(.48) + planes(.2) + groove([(0, 37.2, -7.4), (2.4, 37.0, -7), (4.0, 37.8, -5.6)], .30, .24, .18) + strokes(4, .07, .6)
    rings(jaw, [(38.8, 4.9, 5.9, 3.6, .16, 0), (37.2, 5.0, 6.3, 3.4, .20, 0), (35.4, 4.0, 5.9, 2.8, .16, -.4), (34.2, 2.2, 4.2, 1.6, .10, -1.2)], jm, 16, density=4, caps=(True, True), name='jaw')
    hot = base(.92) + add(lambda c: -.32 * np.abs(c.U * 2 - 1) ** 2)
    rings(jaw, [(39.3, 4.2, 5.2, 2.0, .1, 0), (38.7, 4.3, 5.3, 2.0, .1, 0)], hot, 14, caps=(True, False), density=2, occlude=False, name='throat')
    iv = base(.93) + add(lambda c: -.26 * (1 - smoothstep(0, .3, c.V)))
    S, J = m.bone('fside_r', 'head', (0, 0, 0)), m.bone('jside_r', 'jaw', (0, 0, 0))
    S.horn([(-2.6, 39.4, -5.7), (-2.9, 37.0, -6.7), (-2.6, 34.8, -6.9)], .75, iv, segs=6, n=4, density=4)
    J.horn([(-3.8, 38.4, -4.9), (-4.4, 40.6, -6.0), (-4.1, 43.0, -6.5)], .80, iv, segs=6, n=4, density=4)
    for i, x in enumerate((-.65, -1.75)):
        S.taper((x - .5, 38.0, -6.0 + .3 * i), (x + .5, 39.6, -5.4 + .3 * i), iv, bottom=(.7, .9), density=4)
        J.taper((x - .5, 38.6, -5.6 + .4 * i), (x + .5, 39.8, -5.0 + .4 * i), iv, top=(.7, .9), density=4)
    # 唇・鼻・眉・頬の骨
    lip = base(.40) + planes(.25)
    S.tube([(0, 40.2, -7.4), (-2.4, 40.0, -7.0), (-4.4, 39.0, -5.2), (-5.0, 38.0, -3.6)], [.75, .75, .6, .3], lip, segs=6, n=6, density=4, name='lip')
    J.tube([(0, 38.4, -6.6), (-2.6, 38.3, -6.2), (-4.6, 38.4, -4.4)], [.65, .6, .35], lip, segs=6, n=5, density=4, name='lip')
    nose = base(.56) + planes(.3)
    head.taper((-1.5, 41.2, -9.4), (1.5, 45.6, -5.8), nose, top=(.55, .45), shift=(0, 1.0), density=4, name='nose')
    dome(head, (0, 42.0, -8.9), (0, -.1, -1), 1.5, 1.3, nose, bulge=1.3, seg=4, density=5)
    dome(S, (-1.75, 41.8, -7.8), (-.5, -.1, -1), 1.15, 1.0, nose + shade_at((1.6, 41.1, -8.8), .8, -.5), bulge=1.1, seg=3, density=5)
    dome(S, (-4.5, 41.5, -5.5), (-.6, .1, -1), 1.7, 1.2, base(.62) + planes(.2), bulge=1.2, roll=14, seg=4, density=4, name='cheek')
    brow = base(.36) + strokes(5, .16, .9) + add(lambda c: .3 * smoothstep(.35, .95, c.V))
    S.tube([(-.5, 45.3, -8.0), (-2.4, 46.1, -8.3), (-4.6, 47.4, -7.2), (-6.2, 49.0, -5.2)], [1.05, 1.25, 1.0, .4], base(.50) + planes(.3), segs=6, n=6, density=4, name='browbone')
    for i in range(6):
        t = i / 5
        p = bezier(np.array([(-.7, 46.0, -8.9), (-2.6, 47.0, -9.0), (-4.8, 48.4, -7.6), (-6.2, 49.6, -5.4)], float), 5)[i]
        bolt(S, p, p + V(-1.6 - 3.4 * t, 2.9 + 1.9 * t, .4 + 1.2 * t), 1.7, brow, normal=(-.3, .2, -1), jag=.4, steps=2, density=4)
    en = norm(V(-.30, -.05, -1))
    dome(S, V(-3.0, 43.9, -6.35), en, 2.2, 1.35, base(.07), bulge=.4, roll=16, seg=4, density=5, name='socket')
    dome(S, V(-3.0, 43.9, -6.35) + en * .35, en, 1.85, 1.08, eye_mat(iris=.80, pupil=.17, white=.99, look=(.12, .04)), bulge=.6, roll=16, seg=4, density=8, name='eye')
    # 額の稲光の印
    head.surface([[(-.75, 51.2, -6.55), (.75, 51.2, -6.55)], [(-1.0, 49.4, -7.0), (.35, 49.4, -7.0)], [(-.2, 49.0, -7.05), (1.1, 49.0, -7.05)], [(-.1, 46.9, -7.35), (.1, 46.9, -7.35)]], base(.98), two_sided=True, smooth=False, density=3, occlude=False, name='mark')
    # 角（大きく前へ巻く。段の刻み）
    hm = base(.30) + add(lambda c: .55 * smoothstep(.3, 1, c.V) + .10 * (((c.V * 9) % 1) > .72)) + planes(.2)
    S.horn([(-4.0, 51.6, -2.6), (-7.6, 54.6, -2.0), (-10.6, 59.0, -4.0), (-9.4, 64.5, -8.5)], 1.95, hm, segs=8, n=9, density=3, name='horn')
    S.torus((-4.3, 51.9, -2.5), 1.9, .55, base(.72) + planes(.2), segs=9, ring=5, axis='y', density=3)
    # 耳と耳飾り
    S.petal((-6.0, 43.4, .2), (-9.8, 47.4, 1.6), 3.0, base(.46) + planes(.2) + shade_at((7.4, 44.8, .4), 1.4, -.24), normal=(-.3, 0, -1), cup=.5, n=4, density=3)
    S.torus((-6.9, 41.3, .2), 1.3, .34, base(.86), segs=9, ring=4, axis='x', density=3)
    # 逆立つ髪。根は暗く、先ほど白く灼ける
    hair = base(.34) + strokes(5, .16, .7, seed=2) + add(lambda c: .56 * smoothstep(.25, 1, c.V))
    rng = np.random.default_rng(4)
    H = m.bone('hair_1', 'head', (0, 50, 2), dyn=HAIR)
    H2 = m.bone('hair_2', 'head', (0, 47, 5), dyn=HAIR)
    for row, (n, y0, z0, ln, sp) in enumerate(((7, 52.6, -2.6, 13, 62), (8, 51.6, 1.5, 17, 74), (8, 48.5, 4.6, 18, 86), (7, 44.0, 5.4, 15, 98))):
        for i in range(n):
            u = (i / (n - 1) * 2 - 1)
            a = math.radians(u * sp)
            bx, by = math.sin(a) * 5.4, y0 + math.cos(a) * 2.0 - 1.6 * abs(u)
            l = ln * (1 - .18 * abs(u)) * rng.uniform(.88, 1.14)
            up = V(math.sin(a) * .95, .30 + math.cos(a) * (1.05 - .22 * row), .10 + .34 * row)
            up = norm(up) * l
            (H if row < 2 else H2).horn([(bx, by, z0), V(bx, by, z0) + up * .5 + V(math.sin(a) * 1.8, 0, 1.2), V(bx, by, z0) + up + V(-math.sin(a) * 1.5, l * .22, -1.4)], 2.3, hair, segs=5, n=5, squash=.55, density=2, name='hair')
    # 顎と頬の鬚
    for i, (x, y, z, l) in enumerate(((0, 34.6, -5.0, 9.5), (-1.8, 35.0, -4.6, 8.0), (-3.4, 36.0, -3.6, 7.0), (-4.7, 37.8, -2.2, 6.0))):
        tgt = J if x else jaw
        tgt.horn([(x, y, z), (x * 1.35, y - l * .55, z - 1.6), (x * 1.9, y - l, z - .2)], 1.25, hair, segs=5, n=4, squash=.7, density=3, name='beard')
    for i in range(3):
        S.horn([(-5.6, 41.0 + 2.2 * i, -.6 + i), (-9.0, 41.0 + 2.8 * i, .4 + i), (-12.5 - i, 43.5 + 3.6 * i, -.4 + i)], 1.35, hair, segs=5, n=4, squash=.6, density=3, name='side')

    # ---- 腕
    arm = m.bone('arm_r', 'chest', (-14.2, 27.0, .4))
    fore = m.bone('fore_r', 'arm_r', (-22.4, 14.0, .4))
    hand = m.bone('hand_r', 'fore_r', (-24.6, .6, -.4))
    am = body + groove([(19, 28, -5), (17.6, 24, -5.4), (19.0, 20.4, -5)], .55, .30, .20) + groove([(21.2, 23.4, -3.6), (22.6, 19.6, -4.6), (22.6, 15.6, -4)], .5, .26, .16) + groove([(20, 24, 5), (21.6, 18, 5), (22.4, 14, 4)], .5, .26, .14)
    # 肩から上腕: 軸は少し外へ開く
    rings(arm, [(32.6, 2.6, 2.6, 2.6, 0, .4, -16.0), (31.0, 5.2, 4.8, 4.8, .06, .4, -16.6), (27.4, 6.4, 5.8, 5.6, .10, .4, -17.4), (23.6, 5.7, 5.4, 5.2, .10, .4, -18.8), (19.8, 4.9, 5.2, 4.6, .10, .2, -20.4), (16.6, 4.2, 4.4, 4.0, .08, .3, -21.6), (13.6, 3.7, 3.7, 3.8, .06, .4, -22.4)], am, 14, caps=(True, True), density=2, name='arm')
    fm = body + groove([(20.6, 12, -4), (22.6, 7, -4.4), (23.4, 3.4, -3.2)], .45, .26, .16) + groove([(26.4, 12.4, -3), (26.8, 8, -3.8), (25.8, 3.4, -3)], .45, .24, .14)
    rings(fore, [(15.2, 3.4, 3.4, 3.8, .06, .4, -22.2), (12.4, 4.6, 4.3, 4.4, .10, .3, -22.8), (9.0, 4.7, 4.3, 4.2, .10, .1, -23.4), (5.2, 3.7, 3.5, 3.5, .10, -.1, -24.0), (2.2, 3.0, 2.8, 2.8, .10, -.3, -24.5), (.4, 2.8, 2.7, 2.7, .10, -.4, -24.6)], fm, 14, caps=(True, True), density=2, name='fore')
    gold = base(.70) + planes(.25) + add(lambda c: .22 * (np.abs(c.V - .5) < .12))
    arm.lathe([(5.8, 1.3), (6.6, 1.0), (6.6, -1.0), (5.8, -1.3)], gold, center=(-18.6, 23.2, .3), segs=12, density=2, name='armlet')
    fore.lathe([(3.6, 1.9), (4.4, 1.6), (3.9, 0), (4.4, -1.6), (3.6, -1.9)], gold, center=(-24.3, 3.6, -.2), segs=12, density=2, name='bracer')
    # 拳: 掌の箱と、桴を握る指の箱
    fist = base(.52) + planes(.28)
    hand.taper((-27.6, -6.6, -3.6), (-21.6, .4, 2.6), fist, top=(.8, .85), density=3, name='palm')
    for i in range(4):
        hand.box((-28.0 + .0, -6.3 + 1.55 * i, -5.0), (-22.2, -4.95 + 1.55 * i, -2.6), fist + add(lambda c: -.3 * (np.minimum(c.V, 1 - c.V) < .12)), density=3, name='finger')
    hand.box((-22.4, -4.6, -4.6), (-20.6, -.8, -1.4), fist, rot=(0, 0, 12), density=3, name='thumb')
    # 桴（ばち）: 拳を貫く太い棒。先は雷の玉で膨らみ、金の輪
    st = m.bone('bachi_r', 'hand_r', (-25.0, -3.0, -3.0))
    wood = base(.36) + strokes(4, .12, .5, along='t') + planes(.2)
    c0 = (-25.0, -3.0, -3.0)
    st.lathe([(1.9, 14), (1.35, 12), (1.35, -2), (1.7, -7), (1.5, -9.0), (.2, -9.4)], wood, center=c0, segs=8, axis='z', density=2, name='shaft')
    st.lathe([(.2, 24.0), (2.0, 23.4), (4.2, 21.2), (5.0, 18.4), (4.6, 15.8), (3.2, 14.0), (1.9, 13.2)], base(.62) + planes(.2) + add(lambda c: .34 * smoothstep(.35, .95, 1 - c.V)), center=c0, segs=10, axis='z', density=2, name='ball')
    st.lathe([(2.6, 13.4), (3.1, 12.4), (2.6, 11.4)], gold, center=c0, segs=8, axis='z', density=2, name='ferrule')
    m.locator('tip_r', 'bachi_r', (-25.0, -3.0, -22.0))
    # 両腕を渡る珠数
    both(m)
    for i in range(13):
        a = math.radians(-84 + 14 * i)
        x, y = math.sin(a) * 9.6, 31.2 - math.cos(a) * 9.6
        big = 1.55 if i != 6 else 2.3
        dome(chest, (x, y, front_z(CHEST, x, y) - 1.5 * math.cos(a) - .5), (math.sin(a) * .5, .1, -1), big, big, (base(.26) if i != 6 else base(.80)) + planes(.34) + add(lambda c: .4 * (np.hypot(c.U - .36, c.V - .32) < .13)), bulge=big * 1.1, seg=3, density=3, name='bead')

    # ---- 背の太鼓の輪
    ring = m.bone('ring', 'chest', (0, 30, 11))
    ring.torus((0, 30, 12), 32, 1.1, base(.42) + add(lambda c: .22 * (((c.U * 60 + c.V * 2) % 1) < .4)) + planes(.2), segs=40, ring=4, axis='z', density=1.5, name='rope')
    D = 8
    aura = base(.95) + add(lambda c: -.62 * c.V - .16 * np.abs(c.U * 2 - 1)) + strokes(4, .08, .8)
    for i in range(D):
        a = 2 * math.pi * (i + .5) / D
        c0 = V(math.sin(a) * 32, 30 + math.cos(a) * 32, 11)
        b = m.bone(f'drum_{i + 1}', 'ring', c0)
        body_ = base(.26) + planes(.22) + strokes(4, .10, .6)
        z = lambda q: tuple(q)
        # 胴（樽形）。lathe z軸: 高さは -z 方向
        b.lathe([(6.6, 4.6), (7.8, 1.5), (7.8, -1.5), (6.6, -4.6)], body_, center=c0, segs=12, axis='z', density=1.5, name='barrel')
        for s in (1, -1):
            b.torus(c0 + V(0, 0, 4.5 * s), 6.7, .75, base(.78) + planes(.2), segs=12, ring=4, axis='z', density=1.5)
        for s, nn in ((-1, (0, 0, -1)), (1, (0, 0, 1))):
            dome(b, c0 + V(0, 0, 4.6 * s), nn, 6.6, 6.6, lid(tuple(c0), 6.6), bulge=.5, seg=4, density=4, name='skin')
        # 太鼓のあいだの炎
        q = 2 * math.pi * i / D
        for k_, (da, ln, w) in enumerate(((-.12, 10, 5), (0, 15, 6.5), (.12, 10, 5))):
            p = V(math.sin(q + da) * 33, 30 + math.cos(q + da) * 33, 12)
            tuft(ring, p, V(math.sin(q + da * 1.4 + .06) * (33 + ln), 30 + math.cos(q + da * 1.4 + .06) * (33 + ln), 13.5), w, aura, normal=(0, 0, -1), sway=1.5 * (-1) ** k_, curl=1.5, n=5)
    return m


def arms(k, t, up, fore, hand=(0, 0, 0), ease='smooth', **o):
    k.s(t, ease, arm=up, fore=fore, hand=hand, **o)


def raijin_clips():
    c = Moves('raijin/call', 120, 'hold', (2, 4))
    # 0-14 雲を割って起き上がる（腕を胸の前で組む） → 14-26 桴を振りかぶる → 26-31 溜め → 31-35 打ち下ろす → 余韻
    c.k(0, waist_pos=(0, -34, 14), waist=(46, 0, 0), chest=(22, 0, 0), neck=(18, 0, 0), head=(26, 0, 0), jaw=(0, 0, 0), ring=(0, 0, -60), ring_scl=(.55, .55, .55))
    arms(c, 0, (-30, 10, 34), (-104, 0, 0))
    c.k(9, 'out', waist_pos=(0, -2, 2), waist=(10, 0, 0), chest=(4, 0, 0), neck=(4, 0, 0), head=(12, 0, 0), jaw=(0, 0, 0), ring=(0, 0, -14), ring_scl=(1.04, 1.04, 1.04))
    arms(c, 9, (-34, 6, 26), (-98, 0, 0))
    c.k(13, waist_pos=(0, 0, 0), waist=(4, 0, 0), chest=(6, 0, 0), neck=(2, 0, 0), head=(8, 0, 0), jaw=(4, 0, 0), ring=(0, 0, 0), ring_scl=(1, 1, 1))
    arms(c, 13, (-22, 0, 22), (-92, 0, 0))
    c.k(24, waist=(-8, 0, 0), waist_pos=(0, 3, 3), chest=(-16, 0, 0), neck=(-6, 0, 0), head=(12, 0, 0), jaw=(26, 0, 0), ring=(0, 0, 14))
    arms(c, 24, (-166, -10, 16), (-46, 0, 0), (14, 0, 0))
    c.k(30, waist=(-10, 0, 0), waist_pos=(0, 4, 4), chest=(-20, 0, 0), neck=(-8, 0, 0), head=(16, 0, 0), jaw=(32, 0, 0), ring=(0, 0, 18))
    arms(c, 30, (-174, -10, 18), (-60, 0, 0), (24, 0, 0))
    c.k(34, 'in', waist=(24, 0, 0), waist_pos=(0, -4, -8), chest=(26, 0, 0), neck=(-8, 0, 0), head=(-22, 0, 0), jaw=(40, 0, 0), ring=(0, 0, -20))
    arms(c, 34, (-58, 6, 10), (-10, 0, 0), (-24, 0, 0), 'in')
    c.k(38, 'out', waist=(27, 0, 0), waist_pos=(0, -6, -9), chest=(28, 0, 0), neck=(-8, 0, 0), head=(-24, 0, 0), jaw=(36, 0, 0), ring=(0, 0, -24))
    arms(c, 38, (-50, 8, 12), (-14, 0, 0), (-28, 0, 0), 'out')
    c.k(58, waist=(14, 0, 0), waist_pos=(0, -1, -3), chest=(12, 0, 0), neck=(-2, 0, 0), head=(-6, 0, 0), jaw=(12, 0, 0), ring=(0, 0, -30))
    arms(c, 58, (-30, 4, 22), (-52, 0, 0), (-6, 0, 0))
    c.k(84, waist=(8, 0, 0), waist_pos=(0, 0, 0), chest=(6, 0, 0), neck=(0, 0, 0), head=(4, 0, 0), jaw=(3, 0, 0), ring=(0, 0, -36))
    arms(c, 84, (-26, 2, 24), (-84, 0, 0))
    c.k(120, waist=(2, 0, 0), waist_pos=(0, 6, 4), chest=(0, 0, 0), neck=(0, 0, 0), head=(-4, 0, 0), jaw=(0, 0, 0), ring=(0, 0, -46))
    arms(c, 120, (-24, 2, 26), (-90, 0, 0))
    return [c]


BEASTS = {'raijin': (raijin, raijin_clips, None, 'raiton')}
if __name__ == '__main__':
    B.BEASTS = BEASTS
    B.main(sys.argv[1:])
