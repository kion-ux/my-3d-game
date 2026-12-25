"""里の人の立ち姿（構えではない、暮らしの体）。NpcRenderer が人ごとに1つ選ぶ。
手の置き場所は _te で「腕の先をどこへ、肘をどちらへ」と書く（角度を手で探さない）。

どれも 5〜7 秒の輪。息・重みの乗せ替え・ふとした目の動きだけで、足はほとんど動かさない。
"""
import math

import numpy as np

from ..mathx import rx, to_euler
from .clips_kamae3 import V, living

ZERO = (0, 0, 0)
HITO = dict(hips=(0, 0, 0), hips_pos=(0, -.12, 0), torso=(-1, 0, 0), chest=(-1, 0, 0), look=(-1, 0, 0), arm_r=(1, 8, 1.6), forearm_r=(8, 0, 0), hand_r=ZERO, arm_l=(2, -8, -1.6), forearm_l=(10, 0, 0), hand_l=ZERO,
            foot_r=(2.2, 0, .2, 0, 9), foot_l=(-2.2, 0, -.3, 0, 9), knee_r=2, knee_l=3, arm_r_pos=ZERO, arm_l_pos=ZERO)


def _te(side, tip, elbow, shoulder=ZERO, hide=0):
    """腕の先を tip（胸の座標 px。右手側が +X、前が -Z）へ置く。elbow は肘を張る向き。左腕も右のつもりで書く（内側が x=0、越えると負）。
    shoulder は肩の寄せ、hide は手を袖や懐へ引き込む長さ(px)"""
    d = np.array(tip, float) - V(5, 22, 0) - np.array(shoulder, float)
    D, lo, hi = np.linalg.norm(d), 0.0, 150.0
    end = lambda a: V(1, -4, 0) + rx(math.radians(a)) @ V(0, -6, 0)
    assert D <= np.linalg.norm(end(0)) + .02, f'腕が届かない: {tip} まで {D:.1f}px'
    for _ in range(40):
        m = (lo + hi) / 2
        lo, hi = (m, hi) if np.linalg.norm(end(m)) > D else (lo, m)

    def frame(a, b):
        a = a / np.linalg.norm(a)
        b = b - a * (a @ b)
        b = b / np.linalg.norm(b)
        return np.stack([a, b, np.cross(a, b)], 1)
    x, y, z = to_euler(frame(d, np.array(elbow, float)) @ frame(end(lo), V(1, -4, 0)).T)
    g = 1 if side == 'r' else -1
    return {'arm_' + side: (x, g * y, g * z), 'forearm_' + side: (lo, 0, 0), f'arm_{side}_pos': (g * shoulder[0], shoulder[1], shoulder[2]), f'hand_{side}_pos': (0, hide, 0)}


def _look(c, keys, body=.2):
    """目をやる。keys=[(時刻, 縦, 横, 傾げ)…]"""
    T = [k[0] for k in keys]

    def f(t, v):
        i = max(j for j in range(len(T) - 1) if T[j] <= t + 1e-9)
        u = min(1, (t - T[i]) / (T[i + 1] - T[i]))
        u = u * u * (3 - 2 * u)
        d = np.array(keys[i][1:], float) * (1 - u) + np.array(keys[i + 1][1:], float) * u
        v['look'] = v['look'] + d
        v['chest'] = v['chest'] + V(0, d[1] * body, 0)
    return c.add(f)


def _shift(c, a, b, side=1, k0=1.3):
    """a から b の間、重みを片足へ預ける"""
    def f(t, v):
        k = min(1, max(0, (t - a) / 16)) - min(1, max(0, (t - b) / 18))
        k = k * k * (3 - 2 * k) * side
        v['hips_pos'] = v['hips_pos'] + V(k0 * k, -.15 * abs(k), 0)
        v['hips'] = v['hips'] + V(0, -3 * k, -3.4 * k)
        v['torso'] = v['torso'] + V(0, 1 * k, 2.2 * k)
        v['chest'] = v['chest'] + V(0, 2 * k, 2.0 * k)
    return c.add(f)


def _stand(name, base, length, **o):
    return living(name, base, length, **{**dict(breath=round(length / 72), sway=round(length / 90), hands=.18, low=.25, fade=(9, 6), weight=.32, turn=.3), **o})


def hito_tatsu():
    """腕を下ろして立つ。片足へ重みを移し、道の先を見る。"""
    c = _shift(_stand('hito_tatsu', HITO, 280), 90, 190, 1)
    return _look(c, [(0, 0, 0, 0), (60, 0, 0, 0), (72, 1, 20, 0), (104, 0, 22, 0), (118, -2, 0, 0), (186, 0, 0, 0), (198, 2, -17, 2), (232, 1, -16, 2), (246, 0, 0, 0), (280, 0, 0, 0)])


def hito_tamoto():
    """両手を袖へ入れ、腹の前で袖口を合わせる。長い袖の人だけ。"""
    b = dict(HITO, chest=(-2, 0, 0), look=(-3, 0, 0), **_te('r', (-2.5, 17.3, -5.2), (1, -1, -.3), (-.5, -.3, -.8), 3), **_te('l', (-2.2, 17.0, -4.9), (1, -1, -.3), (-.5, -.3, -.8), 3), foot_r=(1.7, 0, 0, 0, 5), foot_l=(-1.7, 0, 0, 0, 5))
    c = _stand('hito_tamoto', b, 320, hands=.08)
    _bow(c, 150)
    return _look(c, [(0, 0, 0, 0), (40, 0, 0, 0), (54, 0, 12, 3), (100, 0, 13, 3), (120, 0, 0, 0), (222, 0, 0, 0), (238, 0, -14, -3), (280, 0, -12, -3), (300, 0, 0, 0), (320, 0, 0, 0)], .1)


def hito_ushirode():
    """手を後ろで組み、胸を張る。長・年寄り・見張りの頭。"""
    b = dict(HITO, torso=(1, 0, 0), chest=(3, 0, 0), look=(-1, 0, 0), **_te('r', (.3, 15.4, 5.6), (1, 0, -.1), (0, 0, .5)), **_te('l', (.5, 15.7, 4.2), (1, 0, -.1), (0, 0, .4)), foot_r=(2.5, 0, 0, 0, 12), foot_l=(-2.5, 0, 0, 0, 12))
    c = _shift(_stand('hito_ushirode', b, 340, hands=.08), 120, 240, -1, 1.0)
    return _look(c, [(0, 0, 0, 0), (50, 0, 0, 0), (68, 2, -24, 0), (120, 2, -26, 0), (146, 0, 6, 0), (200, 0, 20, 0), (250, 0, 22, 0), (272, 0, 0, 0), (340, 0, 0, 0)])


def hito_koshite():
    """片手を腰に当てて立つ。職人・商い人・元気な者。"""
    b = dict(HITO, hips=(0, 5, -2), hips_pos=(.8, -.2, 0), torso=(-1, -2, 1.5), chest=(0, -2, 2), **_te('r', (4.9, 14.2, -1.6), (1, .1, .75)), arm_l=(3, -8, -2), forearm_l=(12, 0, 0), foot_r=(2.3, 0, .4, 0, 10), foot_l=(-3.0, 0, -1.0, 0, 20), knee_l=8)
    c = _stand('hito_koshite', b, 300, hands=.2)

    def nod(t, v):
        for t0 in (96, 108):
            u = (t - t0) / 12
            if 0 < u < 1:
                v['look'] = v['look'] + V(-6 * math.sin(math.pi * u) ** 2, 0, 0)
    c.add(nod)
    return _look(c, [(0, 0, 0, 0), (70, 0, 0, 0), (84, 0, 14, -3), (132, 0, 15, -3), (150, 0, 0, 0), (206, 0, 0, 0), (220, 5, -22, 0), (258, 4, -20, 0), (274, 0, 0, 0), (300, 0, 0, 0)])


def _bow(c, at, deep=1.0, span=44):
    """小さな会釈"""
    def f(t, v):
        u = (t - at) / span
        if 0 < u < 1:
            k = math.sin(math.pi * min(1, u * 1.15)) ** 2 * deep
            v['torso'] = v['torso'] + V(-6 * k, 0, 0)
            v['chest'] = v['chest'] + V(-6 * k, 0, 0)
            v['look'] = v['look'] + V(-7 * k, 0, 0)
    return c.add(f)


def hito_kasane():
    """帯の前で手を重ねる。背すじを伸ばし、かかとを寄せた、店や座敷の立ち姿。"""
    b = dict(HITO, torso=(0, 0, 0), chest=(-1, 0, 0), look=(-2, 0, 0), **_te('r', (.2, 14.9, -5.8), (1, -.5, .5), (-.4, -.3, -.6)), **_te('l', (.6, 14.6, -4.5), (1, -.5, .5), (-.4, -.3, -.5)), foot_r=(1.6, 0, 0, 0, 6), foot_l=(-1.6, 0, 0, 0, 6))
    c = _bow(_stand('hito_kasane', b, 310, hands=.06), 214, .9)
    return _look(c, [(0, 0, 0, 0), (56, 0, 0, 0), (70, 1, -15, -3), (120, 0, -16, -3), (138, 0, 0, 0), (260, 0, 0, 0), (274, -5, 9, 0), (296, -4, 8, 0), (310, 0, 0, 0)], .1)


def hito_obite():
    """両の親指を帯に掛ける心で、手を帯の前へ置く。棟梁・店の主・若い衆。"""
    b = dict(HITO, torso=(1, 0, 0), chest=(1, 0, 0), look=(-1, 0, 0), **_te('r', (2.3, 13.2, -3.4), (1, -.1, .6), (0, -.4, -.3)), **_te('l', (2.4, 13.0, -3.4), (1, -.1, .6), (0, -.4, -.3)), foot_r=(2.7, 0, -.3, 0, 13), foot_l=(-2.7, 0, .3, 0, 13))
    c = _shift(_stand('hito_obite', b, 300, hands=.06), 60, 170, 1, 1.2)
    return _look(c, [(0, 0, 0, 0), (44, 0, 0, 0), (58, 2, 24, 0), (126, 1, 25, 0), (142, 0, 0, 0), (196, 0, 0, 0), (208, -8, -6, 0), (236, -8, -5, 0), (252, 0, 0, 0), (300, 0, 0, 0)])


def hito_futokoro():
    """懐手。片手を着物の胸へ入れ、もう片方は下ろす。浪人・遊び人・隠居。"""
    b = dict(HITO, hips=(0, -4, 1), torso=(0, 1, -1), chest=(-2, 2, -1), look=(-1, 2, 0), **_te('r', (-.3, 18.4, -1.7), (1, -.9, -.5), (0, -.2, -.3), 1.6), arm_l=(1, -8, -1.6), forearm_l=(8, 0, 0), foot_r=(2.8, 0, -.8, 0, 16), foot_l=(-2.2, 0, .3, 0, 9), knee_r=6)
    c = _shift(_stand('hito_futokoro', b, 330, hands=.06), 110, 230, -1, 1.1)
    return _look(c, [(0, 0, 0, 0), (50, 0, 0, 0), (70, 5, -19, 3), (128, 6, -21, 3), (150, 0, 0, 0), (214, 0, 0, 0), (228, -2, 17, 0), (282, -2, 18, 0), (300, 0, 0, 0), (330, 0, 0, 0)])


def hito_kakae():
    """背へ回した片手で、もう片方の腕を軽くつかむ。子どもと、若い里人。"""
    b = dict(HITO, hips=(0, 4, 1.5), torso=(0, -1, -1), chest=(1, -3, 0), look=(0, 1, 0), **_te('r', (-2.2, 15.8, 4.1), (1, -.4, .4), (-.4, -.1, .8)), arm_l=(-7, 6, -1), forearm_l=(9, 0, 0), foot_r=(2.0, 0, .2, 0, 3), foot_l=(-2.4, 0, -.9, 0, 14), knee_l=7)
    c = _shift(_stand('hito_kakae', b, 260, hands=.1), 70, 180, 1, 1.2)
    return _look(c, [(0, 0, 0, 0), (36, 0, 0, 0), (46, 4, 20, 4), (90, 5, 22, 5), (104, 0, 0, 0), (150, 0, 0, 0), (160, -9, -8, 0), (196, -9, -10, 0), (210, 0, 0, 0), (260, 0, 0, 0)])


ALL = [hito_tatsu, hito_tamoto, hito_ushirode, hito_koshite, hito_kasane, hito_obite, hito_futokoro, hito_kakae]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    return out
