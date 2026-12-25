"""土遁だけの動き。"""
import math

import numpy as np

from ..anim import Clip


def S(p, d=0.0):
    return math.sin(2 * math.pi * (p + d))


def doro_mogaku():
    """泥に胸まで呑まれた者が、のけぞって腕を交互に空へ伸ばし、掴む物もなく泥を叩く。1周 34tick。"""
    c = Clip('player/doro_mogaku', 34, 'loop', mask='upper', fade=(5, 6), air=True)

    def reach(q):
        """0=泥を叩いた所 → 伸び上がる → 震えて → 落ちる"""
        q %= 1.0
        up = 1 - (1 - min(1, q / .38)) ** 2.4 if q < .38 else 1 if q < .66 else max(0, 1 - ((q - .66) / .16) ** 2.2)
        shake = math.sin(q * 60) * 5 * (1 if .34 < q < .68 else 0)
        return up, shake

    def b(p):
        r, sr = reach(p)
        l, sl = reach(p + .5)
        return {'torso': (6 + 5 * S(2 * p), 13 * S(p, .06), 7 * S(p)), 'chest': (8 + 6 * S(2 * p, .1), 11 * S(p, .12), 9 * S(p, .05)), 'head': (20 + 9 * S(2 * p, .2), -12 * S(p, .1), 11 * S(p, .3)),
                'arm_r': (72 + 78 * r + sr, 0, 14 - 38 * r), 'forearm_r': (30 - 24 * r + sr, 0, 0), 'arm_l': (72 + 78 * l + sl, 0, -14 + 38 * l), 'forearm_l': (30 - 24 * l + sl, 0, 0), 'hand_r': (0, 0, 0), 'hand_l': (0, 0, 0)}
    for k in b(0):
        c.ch[k] = lambda t, k=k: np.asarray(b(t / 34)[k], float)
    return c


def clips():
    return {f.__name__: f() for f in (doro_mogaku,)}
