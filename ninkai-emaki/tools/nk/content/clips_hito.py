"""里の人の立ち姿（構えではない、暮らしの体）。NpcRenderer が人ごとに1つ選ぶ。

どれも 5〜7 秒の輪。息・重みの乗せ替え・ふとした目の動きだけで、足はほとんど動かさない。
"""
import math

import numpy as np

from .clips_kamae3 import V, living

ZERO = (0, 0, 0)
HITO = dict(hips=(0, 0, 0), hips_pos=(0, -.12, 0), torso=(-1, 0, 0), chest=(-1, 0, 0), look=(-1, 0, 0), arm_r=(1, 0, 4), forearm_r=(9, 0, 0), hand_r=ZERO, arm_l=(2, 0, -4), forearm_l=(11, 0, 0), hand_l=ZERO,
            foot_r=(2.2, 0, .2, 0, 9), foot_l=(-2.2, 0, -.3, 0, 9), knee_r=2, knee_l=3, arm_r_pos=ZERO, arm_l_pos=ZERO)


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
    """腹の前で両の袖を合わせる。落ち着いた、もてなしの立ち姿。"""
    b = dict(HITO, chest=(-2, 0, 0), look=(-3, 0, 0), arm_r=(20, 34, 5), forearm_r=(66, 0, 0), arm_l=(17, -34, -5), forearm_l=(62, 0, 0), foot_r=(1.7, 0, 0, 0, 5), foot_l=(-1.7, 0, 0, 0, 5))
    c = _stand('hito_tamoto', b, 320, hands=.08)

    def bow(t, v):  # 小さな会釈
        u = (t - 150) / 44
        if 0 < u < 1:
            k = math.sin(math.pi * min(1, u * 1.15)) ** 2
            v['torso'] = v['torso'] + V(-6 * k, 0, 0)
            v['chest'] = v['chest'] + V(-6 * k, 0, 0)
            v['look'] = v['look'] + V(-7 * k, 0, 0)
    c.add(bow)
    return _look(c, [(0, 0, 0, 0), (40, 0, 0, 0), (54, 0, 12, 3), (100, 0, 13, 3), (120, 0, 0, 0), (222, 0, 0, 0), (238, 0, -14, -3), (280, 0, -12, -3), (300, 0, 0, 0), (320, 0, 0, 0)], .1)


def hito_ushirode():
    """手を後ろで組み、胸を張る。長・年寄り・見張りの頭。"""
    b = dict(HITO, torso=(1, 0, 0), chest=(3, 0, 0), look=(-1, 0, 0), arm_r=(-45, 0, 8), forearm_r=(50, 78, 0), arm_l=(-42, 0, -8), forearm_l=(46, -78, 0), foot_r=(2.5, 0, 0, 0, 12), foot_l=(-2.5, 0, 0, 0, 12))
    c = _shift(_stand('hito_ushirode', b, 340, hands=.08), 120, 240, -1, 1.0)
    return _look(c, [(0, 0, 0, 0), (50, 0, 0, 0), (68, 2, -24, 0), (120, 2, -26, 0), (146, 0, 6, 0), (200, 0, 20, 0), (250, 0, 22, 0), (272, 0, 0, 0), (340, 0, 0, 0)])


def hito_koshite():
    """片手を腰に当てて立つ。職人・商い人・元気な者。"""
    b = dict(HITO, hips=(0, 5, -2), hips_pos=(.8, -.2, 0), torso=(-1, -2, 1.5), chest=(0, -2, 2), arm_r=(-16, 62, 40), forearm_r=(84, 0, 0), arm_l=(3, 0, -5), forearm_l=(14, 0, 0), foot_r=(2.3, 0, .4, 0, 10), foot_l=(-3.0, 0, -1.0, 0, 20), knee_l=8)
    c = _stand('hito_koshite', b, 300, hands=.2)

    def nod(t, v):
        for t0 in (96, 108):
            u = (t - t0) / 12
            if 0 < u < 1:
                v['look'] = v['look'] + V(-6 * math.sin(math.pi * u) ** 2, 0, 0)
    c.add(nod)
    return _look(c, [(0, 0, 0, 0), (70, 0, 0, 0), (84, 0, 14, -3), (132, 0, 15, -3), (150, 0, 0, 0), (206, 0, 0, 0), (220, 5, -22, 0), (258, 4, -20, 0), (274, 0, 0, 0), (300, 0, 0, 0)])


ALL = [hito_tatsu, hito_tamoto, hito_ushirode, hito_koshite]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    return out
