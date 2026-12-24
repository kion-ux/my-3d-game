"""風遁の生き物。

    tools/dev/heavy.sh python3 tools/nk/content/fx_futon.py [名前…] [--view 出力先]

kamaitachi  鎌鼬。前足が鎌の、胴の長い鼬。正面は -Z、原点は胴の芯。
"""
import math
import os
import sys

if __name__ == '__main__':
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), '../..')))

from nk.content.fx_beasts import Moves, both, view, BEASTS, add
from nk.fxkit import *
from nk.mathx import smoothstep
from nk.model import Model, V
from nk.paint import L


def kamaitachi():
    """絵巻の妖。鼻づらは短く、耳は丸く、胴と尾は風のように長い。鎌は体と同じほど大きい。小さく速く飛ぶので輪郭を最優先にする。"""
    m = Model('jutsu/kamaitachi', density=3, seed=77, max_size=512)
    root = m.bone('body')
    chest = m.bone('chest', 'body', (0, .4, -3.0))
    head = m.bone('head', 'chest', (0, 1.6, -9.6))
    hip = m.bone('hip', 'body', (0, .2, 4.0))

    def fur(c):
        x, y, z = (c.P[..., i] for i in range(3))
        c.tone += .20 * smoothstep(.1, -1.7, y) + .06 * smoothstep(1.2, 2.6, y)
        q = (z * .55 + np.abs(x) * .5 + np.sin(c.s * 1.9) * .35) % 1
        c.tone += np.where(q < .20, -.12, np.where(q < .36, .06, 0))
    body = base(.54) + L(fur) + planes(.12)
    Form([(-7.6, .8, 1.9, 1.9, 2.0, .05), (-5.5, .5, 2.3, 2.3, 2.4, .05), (-2, .35, 2.55, 2.4, 2.4, .05), (2, .1, 2.45, 2.3, 2.3, .05), (6, .2, 2.4, 2.4, 2.3, .05), (8.4, .2, 1.9, 1.9, 1.9, .05)]).loft(root, body, segs=10, density=4, caps=(True, True))
    Form([(-12.0, 1.9, 1.7, 1.7, 1.7, .05), (-9.6, 1.4, 2.05, 1.95, 2.1, .05), (-6.0, .7, 2.6, 2.4, 2.7, .05), (-2.4, .4, 2.5, 2.35, 2.5, .05), (-.4, .4, 1.9, 1.8, 1.9, .05)]).loft(chest, body, segs=10, density=4, caps=(True, True))
    Form([(1.2, .2, 1.9, 1.8, 1.8, .05), (3.0, .1, 2.4, 2.3, 2.3, .05), (7.0, .1, 2.75, 2.65, 2.7, .05), (10.2, .3, 2.1, 2.1, 2.0, .05), (12.4, .6, 1.0, 1.1, 1.0, .05)]).loft(hip, body, segs=10, density=4, caps=(True, True))

    # 頭: 平たい額、短い鼻づら。目のまわりだけ黒い覆面
    hf = Form([(-18.6, 1.1, .5, .45, .4, .1), (-17.6, 1.2, 1.15, .85, .9, .1), (-15.6, 1.5, 1.6, 1.25, 1.2, .08), (-13.4, 1.9, 2.45, 1.95, 1.7, .05), (-11.0, 1.9, 2.4, 2.0, 1.9, .05), (-9.0, 1.6, 1.8, 1.7, 1.7, .05)])

    def face(c):
        x, y, z = (c.P[..., i] for i in range(3))
        c.tone += .22 * smoothstep(1.4, .4, y) + .08 * smoothstep(-15.5, -17.5, z)
        mask = (z > -16.4 + np.abs(x) * .15) & (z < -12.7) & (y > 1.35 - .12 * (z + 14)) & (np.abs(x) > .45)
        c.tone = np.where(mask, .16, c.tone)
        c.tone = np.where((np.abs(x) < .42) & (y > 1.5), .74, c.tone)       # 額の白い筋
    hf.loft(head, base(.56) + L(face) + planes(.10), segs=12, density=5, caps=(True, True))
    head.cbox((0, 1.35, -18.75), (.62, .5, .4), base(.10), density=3)
    S = m.bone('side_r', 'head', (0, 0, 0))
    e = hf.at(-14.6, 118, .06)
    dome(S, e, hf.n(-14.6, 118) + V(0, 0, -.35), .62, .40, core(.98), bulge=.35, roll=-26, seg=3, density=5)
    ear = m.bone('ear_r', 'head', (1.6, 3.2, -11.2), dyn='ear')
    dome(ear, (1.95, 3.9, -11.3), (.45, .30, -.85), 1.05, 1.15, base(.50) + shade_at((1.9, 3.8, -11.6), .75, -.36), bulge=.22, seg=4, density=4)
    for i, (y, l) in enumerate(((.95, 4.6), (.6, 4.0))):       # 風になびく髭
        S.tube([(1.1, y, -16.9), (2.7, y + .35 - i * .5, -15.9), (3.4, y + .5 - i * .8, -16.9 + l)], [.10, .08, .02], core(.9), segs=3, n=4, smooth=False, density=2, cap=False)

    # 鎌の前足: 腕は細く、鎌は大きく反る
    fur2 = base(.46) + strokes(3, .10, 1.1) + planes(.12)
    arm = m.bone('arm_r', 'chest', (2.0, -.3, -6.6))
    arm.tube([(1.8, .0, -6.0), (3.0, -1.5, -8.6), (3.5, -1.7, -11.6)], [1.25, .95, .62], fur2, segs=6, n=5, smooth=False, density=3)
    kama = m.bone('kama_r', 'arm_r', (3.5, -1.7, -11.4))
    out = [(3.0, -1.7, -10.2), (4.6, -1.6, -14.4), (4.2, -1.2, -19.4), (1.4, -.6, -23.6), (-2.6, .1, -25.6)]
    inn = [(3.7, -1.7, -10.6), (3.7, -1.6, -13.8), (2.7, -1.2, -17.6), (.5, -.6, -21.4), (-2.6, .1, -25.6)]
    n = 9
    P0, P1 = bez(out, n), bez(inn, n)
    edge = base(.70) + add(lambda c: .26 * smoothstep(.62, .92, c.U) - .20 * smoothstep(.30, .05, c.U)) + strokes(3, .05, .6)
    for sg in (1, -1):         # 峰に厚み、内側が刃
        kama.surface([[a + V(0, .38 * sg * (1 - i / n), 0), (a + b) / 2 + V(0, .22 * sg * (1 - i / n), 0), b] for i, (a, b) in enumerate(zip(P0, P1))], edge, two_sided=True, smooth=False, density=5, occlude=False)
    # 後足
    leg = m.bone('leg_r', 'hip', (2.0, -.4, 7.4))
    leg.tube([(1.9, .0, 7.0), (3.0, -1.6, 9.6), (2.9, -2.1, 13.0), (2.9, -2.0, 15.4)], [1.6, 1.05, .6, .42], fur2, segs=6, n=6, smooth=False, density=3)

    # 尾: 筆のような房。先ほど太ってから細り、墨を含んだように暗い
    dy = dict(stiff=.26, damp=.80, grav=.0, drag=.5, limit=[30, 30, 20])
    tone = base(.50) + strokes(5, .16, 1.0) + add(lambda c: -.34 * smoothstep(20, 26, c.P[..., 2]) + .10 * smoothstep(14, 20, c.P[..., 2])) + planes(.1)
    t1 = m.bone('tail_1', 'hip', (0, .7, 11.4), dyn=dy)
    t2 = m.bone('tail_2', 'tail_1', (0, 1.0, 17.6), dyn=dict(dy, stiff=.18))
    t1.tube([(0, .6, 11.0), (0, .9, 14.6), (0, 1.0, 18.4)], [.85, 1.25, 1.7], tone, segs=7, n=5, smooth=False, density=3)
    t2.tube([(0, 1.0, 17.4), (0, 1.1, 21.0), (0, 1.0, 25.0), (0, .7, 30.0)], [1.62, 1.95, 1.35, .04], tone, segs=7, n=8, smooth=False, density=3)
    both(m)
    m.locator('kama_r', 'kama_r', (-2.6, .1, -25.6))
    m.locator('kama_l', 'kama_l', (2.6, .1, -25.6))
    m.locator('tail', 'tail_2', (0, .7, 30.0))
    return m


def bez(pts, n):
    """通る点をなめらかに結ぶ n+1 点"""
    p = [V(q) for q in pts]
    out = []
    for i in range(n + 1):
        u = i / n * (len(p) - 1)
        j = min(int(u), len(p) - 2)
        t = u - j
        a, b, c, d = p[max(0, j - 1)], p[j], p[j + 1], p[min(len(p) - 1, j + 2)]
        out.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    return out


def kamaitachi_clips():
    # 跳ねて伸びる: 胴が弓なりに縮み、鎌を振り込みながら一直線に伸びる
    c = Moves('kamaitachi/kakeru', 8, 'loop', (1, 2))
    c.k(0, 'inout_sine', body=(6, 0, 0), chest=(-20, 0, 0), head=(12, 0, 0), hip=(26, 0, 0), body_pos=(0, 1.0, 0))
    c.k(4, 'inout_sine', body=(-3, 0, 0), chest=(7, 0, 0), head=(-6, 0, 0), hip=(-9, 0, 0), body_pos=(0, -.5, 0))
    c.k(8, 'inout_sine', body=(6, 0, 0), chest=(-20, 0, 0), head=(12, 0, 0), hip=(26, 0, 0), body_pos=(0, 1.0, 0))
    c.s(0, 'inout_sine', arm=(30, -24, 0), kama=(12, -10, 18), leg=(-52, 0, 0)).s(4, 'inout_sine', arm=(6, -8, 0), kama=(0, 4, 26), leg=(24, 0, 0)).s(8, 'inout_sine', arm=(30, -24, 0), kama=(12, -10, 18), leg=(-52, 0, 0))
    # 斬り抜け: 鎌を振り上げてから胸の前で交差させる
    k = Moves('kamaitachi/kiru', 10, 'once', (1, 2))
    k.s(0, arm=(10, -10, 0), kama=(0, 0, 26), leg=(10, 0, 0)).s(2, 'out_quad', arm=(34, -52, 0), kama=(20, -34, 40), leg=(-20, 0, 0)).s(4, 'out_expo', arm=(-14, 26, 0), kama=(-10, 30, 10), leg=(34, 0, 0)).s(10, 'inout_sine', arm=(4, 6, 0), kama=(0, 6, 22), leg=(16, 0, 0))
    k.k(0, chest=(0, 0, 0), hip=(0, 0, 0), head=(0, 0, 0)).k(2, 'out_quad', chest=(-16, 0, 0), hip=(20, 0, 0), head=(14, 0, 0)).k(4, 'out_expo', chest=(12, 0, 0), hip=(-10, 0, 0), head=(-10, 0, 0)).k(10, 'inout_sine', chest=(2, 0, 0), hip=(0, 0, 0), head=(0, 0, 0))
    return [c, k]


ALL = {'kamaitachi': (kamaitachi, kamaitachi_clips, None, 'fire')}


def main(a):
    out = None
    if '--view' in a:
        i = a.index('--view')
        out = a[i + 1]
        a = a[:i] + a[i + 2:]
    for n in a or list(ALL):
        if out:
            BEASTS.update(ALL)
            view(n, out)
            continue
        ALL[n][0]().save()
        for c in ALL[n][1]():
            c.clip().save()


if __name__ == '__main__':
    main(sys.argv[1:])
