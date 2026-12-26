"""土遁だけの動き。"""
import math

import numpy as np

from ..anim import Clip
from .clips_katon import cast
from .poses import *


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


def yama_ageru():
    """背後の山を根こそぎ引き抜いて担ぎ上げる。沈んで掴み(4)、三度に分けて持ち上げ(9・17・28)、頭上で受け止めて震える。"""
    c = cast('yama_ageru', 62, fade=(3, 4))
    F = dict(foot_r=(5.0, 0, 1.6, -14, 26), foot_l=(-5.0, 0, -1.2, 6, 12))
    G = dict(STAND, **F, hips=(-10, 0, 0), hips_pos=(0, -4.6, .8), torso=(-10, 0, 0), chest=(-10, 0, 0), head=(16, 0, 0))
    c.key(0, G, arm_r=(-6, 0, 22), forearm_r=(26, 0, 0), arm_l=(-6, 0, -22), forearm_l=(26, 0, 0))
    c.key(5, G, hips_pos=(0, -5.3, 1.0), chest=(-16, 0, 0), arm_r=(-30, 0, 26), forearm_r=(14, 0, 0), arm_l=(-30, 0, -26), forearm_l=(14, 0, 0), ease='inout_sine')
    # 三度の引き。腰から入り、腕は遅れて上がる
    c.key(9, G, hips=(0, 0, 0), hips_pos=(0, -4.0, .6), torso=(-2, 0, 0), chest=(2, 0, 0), head=(8, 0, 0), arm_r=(-20, 0, 40), forearm_r=(40, 0, 0), arm_l=(-20, 0, -40), forearm_l=(40, 0, 0), ease='out_cubic')
    c.key(14, G, hips=(-3, 0, 0), hips_pos=(0, -4.6, .6), torso=(-3, 0, 0), chest=(0, 0, 0), head=(6, 0, 0), arm_r=(-14, 0, 48), forearm_r=(52, 0, 0), arm_l=(-14, 0, -48), forearm_l=(52, 0, 0), ease='inout_sine')
    c.key(18, G, hips=(4, 0, 0), hips_pos=(0, -3.0, .3), torso=(5, 0, 0), chest=(9, 0, 0), head=(18, 0, 0), arm_r=(70, 0, 62), forearm_r=(66, 0, 0), arm_l=(70, 0, -62), forearm_l=(66, 0, 0), ease='out_cubic')
    c.key(23, G, hips=(1, 0, 0), hips_pos=(0, -3.8, .4), torso=(3, 0, 0), chest=(6, 0, 0), head=(18, 0, 0), arm_r=(92, 0, 48), forearm_r=(70, 0, 0), arm_l=(92, 0, -48), forearm_l=(70, 0, 0), ease='inout_sine')
    T = dict(STAND, **F, hips=(3, 0, 0), hips_pos=(0, -1.6, 0), torso=(6, 0, 0), chest=(12, 0, 0), head=(36, 0, 0), arm_r=(166, 0, -10), forearm_r=(14, 0, 0), arm_l=(166, 0, 10), forearm_l=(14, 0, 0))
    c.key(29, T, ease='out_cubic')
    for i, t in enumerate(range(33, 60, 3)):
        k = 1 if i % 2 else -1
        c.key(t, T, hips=(1, k * .8, 0), torso=(4, 0, k * .8), chest=(9 + k, k, 0), head=(34 - k, 0, 0), hips_pos=(0, -2.4 - .09 * i, 0), arm_r=(156 + 2 * k, 0, -16), forearm_r=(26 - 3 * k, 0, 0), arm_l=(156 - 2 * k, 0, 16), forearm_l=(26 + 3 * k, 0, 0), ease='inout_sine')
    c.key(62, T, hips_pos=(0, -3.0, 0), arm_r=(156, 0, -16), forearm_r=(26, 0, 0), arm_l=(156, 0, 16), forearm_l=(26, 0, 0), ease='inout_sine')
    # 一人称: 低く左右から掴み、三度に分けて視界の両端を上がる。真ん中は空けておく
    for q, g in (('r', 1), ('l', -1)):
        c.view(q, [(0, (9.6 * g, -8.6, -11), (13 * g, -16, -5), 40), (5, (10.4 * g, -9.6, -10), (13.5 * g, -17, -4), 40, 'inout_sine'), (9, (10.6 * g, -7.4, -10.6), (14.5 * g, -15, -5), 50, 'out_cubic'), (14, (10.8 * g, -8.0, -10.6), (15 * g, -15.4, -5), 50, 'inout_sine'),
                   (18, (11.2 * g, -4.6, -11), (15.5 * g, -12.6, -5), 56, 'out_cubic'), (23, (11.2 * g, -5.4, -11), (15.6 * g, -13, -5), 56, 'inout_sine'), (29, (11.8 * g, 1.0, -11), (16 * g, -8, -5), 62, 'out_cubic'),
                   *[(t, ((11.6 + .12 * (-1) ** i) * g, -.8 + .16 * (-1) ** i, -11), (16 * g, -9.6, -5), 62, 'inout_sine') for i, t in enumerate(range(33, 60, 3))], (62, (11.6 * g, -1.0, -11), (16 * g, -9.8, -5), 62, 'inout_sine')])
    return c


def yama_otoshi():
    """担いだ山を叩き落とす。反って伸び上がり(4)、9で両腕を膝の前まで振り下ろして腰が落ちる。崩れる山を見据えたまま、ゆっくり立つ(48〜64)。"""
    c = cast('yama_otoshi', 74, fade=(2, 8))
    F = dict(foot_r=(5.0, 0, 1.6, -14, 26), foot_l=(-5.0, 0, -1.2, 6, 12))
    T = dict(STAND, **F, hips=(3, 0, 0), hips_pos=(0, -2.8, 0), torso=(6, 0, 0), chest=(10, 0, 0), head=(32, 0, 0), arm_r=(156, 0, -16), forearm_r=(26, 0, 0), arm_l=(156, 0, 16), forearm_l=(26, 0, 0))
    c.key(0, T)
    c.key(4, T, hips=(9, 0, 0), hips_pos=(0, .2, 1.2), torso=(10, 0, 0), chest=(18, 0, 0), head=(26, 0, 0), arm_r=(192, 0, -8), forearm_r=(12, 0, 0), arm_l=(192, 0, 8), forearm_l=(12, 0, 0), ease='out_cubic')
    D = dict(STAND, foot_r=(5.0, 0, 3.4, -14, 30), foot_l=(-5.0, 0, -3.4, 8, 8), hips=(-16, 0, 0), hips_pos=(0, -5.2, -.6), torso=(-14, 0, 0), chest=(-14, 0, 0), head=(38, 0, 0), arm_r=(30, 0, 8), forearm_r=(8, 0, 0), arm_l=(30, 0, -8), forearm_l=(8, 0, 0))
    c.key(9.5, D, ease='in_cubic')
    c.key(12, D, hips_pos=(0, -5.9, -.6), chest=(-19, 0, 0), arm_r=(20, 0, 10), arm_l=(20, 0, -10), ease='out_cubic')
    c.key(20, D, hips_pos=(0, -5.4, -.5), arm_r=(26, 0, 9), arm_l=(26, 0, -9), ease='inout_sine')
    c.key(48, D, hips_pos=(0, -5.2, -.5), chest=(-10, 0, 0), arm_r=(26, 0, 10), forearm_r=(14, 0, 0), arm_l=(26, 0, -10), forearm_l=(14, 0, 0), ease='inout_sine')
    E = dict(STAND, hips=(0, -10, 0), hips_pos=(0, -.8, 0), chest=(3, -6, 0), head=(4, 14, 0), foot_r=(3.6, 0, 1.6, -16, 14), foot_l=(-3.4, 0, -1.6, -2, 10), arm_r=(-4, 0, 10), forearm_r=(10, 0, 0), arm_l=(-3, 0, -10), forearm_l=(10, 0, 0))
    c.key(64, E, ease='inout_sine')
    c.key(74, E, hips_pos=(0, -.6, 0), ease='inout_sine')
    for q, g in (('r', 1), ('l', -1)):
        c.view(q, [(0, (11.6 * g, -1.0, -11), (16 * g, -9.8, -5), 62), (4, (9.8 * g, 4.8, -11.4), (14 * g, -4.6, -6), 66, 'out_cubic'), (9, (7.8 * g, -8.4, -12), (12.5 * g, -15, -5), 78, 'in_cubic'), (12, (8.0 * g, -9.6, -11.5), (12.5 * g, -16, -5), 78, 'out_cubic'),
                   (44, (8.6 * g, -9.9, -11), (12.5 * g, -17, -4), 70, 'inout_sine'), (60, *(FP_OFF_R if g > 0 else FP_OFF_L), 'inout_sine')])
    return c


def clips():
    return {f.__name__: f() for f in (doro_mogaku, yama_ageru, yama_otoshi)}
