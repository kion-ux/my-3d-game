"""腰の鞘。刀の型の「納めた構え」(sword_osame) で手の刀がちょうど収まる向きに付く。
python3 tools/items/saya_models.py [一覧.png]"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))
from nk.mathx import norm  # noqa: E402
from nk.model import Model, V  # noqa: E402
from nk.paint import gold, hair, lacquer, rope  # noqa: E402

KURO_U = (0x0B090F, 0x1D1A24, 0x7A748C)
SHU_U = (0x6E1410, 0xC2341F, 0xF08050)
# 手の刀の芯: 板の中心と、柄から切っ先への向き（握り=原点）
MID, D = V(0, -1.65, -6.0), norm(V(0, -.174, -.985))
# 実機で納めて立っている時の、腰から見た握り（息と着物の揺れの真ん中で測ったもの）: 位置・切っ先の向き・刃の幅の向き
_z, _y = -norm(V(-.292, -.291, .911)), V(.900, -.395, .161)
_x = norm(np.cross(_y, _z))
HOLD = np.eye(4)
HOLD[:3, :3], HOLD[:3, 3] = np.stack([_x, np.cross(_z, _x), _z], 1), V(-2.95, 19.70, -6.94)


def saya(left=False):
    m = Model('wear/saya_l' if left else 'wear/saya', 4, seed=17, max_size=512)
    inv = HOLD
    s = V(-1, 1, 1) if left else V(1, 1, 1)
    W = norm(np.cross(D, V(1, 0, 0)))               # 刃の幅の向き

    def P(u, w=0.0, x=0.0):                          # u=芯に沿って(先が正) w=幅 x=厚み
        return (inv @ [*(MID + D * u + W * w + V(x, 0, 0)), 1])[:3] * s

    up = norm(P(0, 0, 1) - P(0, 0))                  # tube は up の向きに薄くなる
    b = m.bone('hips', None, (0, 12, 0))
    bend = lambda u: -.05 * max(0, u - 2) ** 1.25     # 先でわずかに反る
    pts = [P(u, bend(u)) for u in np.linspace(-3.0, 11.0, 6)]
    b.tube(pts, [2.40, 2.40, 2.36, 2.30, 2.20, 2.04], lacquer(KURO_U, tone=.42, at=.32), segs=10, n=12, squash=.58, up=up, density=5, name='saya')
    for u, l, r, f in ((-3.0, .8, 2.58, gold(tone=.5)), (10.6, 1.1, 2.24, gold(tone=.46)), (-.9, .5, 2.50, lacquer(SHU_U, tone=.5, at=.3)), (2.4, .4, 2.46, lacquer(SHU_U, tone=.5, at=.3))):
        b.tube([P(u, bend(u)), P(u + l, bend(u + l))], [r, r], f, segs=10, n=1, squash=.60, up=up, density=5, name='kanagu')
    # 栗形と下緒。緒は鞘に二巻きして、端が揺れる
    o = 1.30
    b.tube([P(-.2, .4, o), P(.9, .4, o)], [.42, .42], gold(tone=.5), segs=6, n=1, density=5, name='kurigata')
    for u in (.15, .75):
        a = [P(u + .12 * math.sin(q), 2.56 * math.cos(q) + bend(u), 1.56 * math.sin(q)) for q in np.linspace(0, 2 * math.pi, 13)]
        b.tube(a, [.26, .26], rope('shu', .8, .5), segs=5, n=24, density=5, name='sageo')
    top = P(.4, -1.4, o + .3)
    prev, p = 'hips', top
    dy = dict(stiff=.10, damp=.86, grav=.7, drag=.7, limit=[70, 30, 70])
    for i in range(3):
        q = p + V(.16 * s[0], -2.1, .22)
        h = m.bone(f'sageo{i + 1}', prev, p, dyn=dict(dy))
        h.tube([p, q], [.27, .25], rope('shu', .8, .5), segs=5, n=2, density=5, name='sageo')
        if i == 2:
            h.lathe([(.30, .2), (.42, -.1), (.52, -1.5), (.34, -1.7)], hair('shu', tone=.52), center=q, segs=7, density=5)
        prev, p = h.name, q
    return m


if __name__ == '__main__':
    for k in (saya(), saya(True)):
        k.finish()
        k.save()
        if len(sys.argv) > 1 and not k.path.endswith('_l'):
            from nk.render import turntable
            turntable(k, sys.argv[1], n=4, cols=4)
