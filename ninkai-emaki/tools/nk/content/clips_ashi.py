"""足の動き: 歩き・小走り・走り・忍走り・後ろ歩き・横歩き・忍び足、跳び・宙・着地、走り出しと止まりと振り向き。
ゲームでは client/anim/body/BodyMoves が、速さと向きに合わせて混ぜて流す（プレイヤー・忍・バニラの敵に共通）。

周期の動きは、位相 0 = 右足が着く / .5 = 左足が着く。1周期で進む距離(ブロック)は STRIDE に書き、BodyMoves.java の表と揃える。
宙の動き(sora_*)は時間ではなく落ちる速さで進む: 0=踏み切り 14=頂点 22=落ち始め 30=速い落下。
mask='add' の動きは足を床に残したまま体だけを足す。"""
import math

import numpy as np

from ..anim import Clip
from .poses import *

TAU = 2 * math.pi
PX = 16 / .9375                  # 1ブロックの長さ(px)
STRIDE = {'aruki': 1.25, 'kobashiri': 2.3, 'hashiri': 3.05, 'ninja_run': 3.4, 'shikku': 5.2, 'ushiro': 1.05, 'yoko': 1.0, 'shinobi_ashi': 1.0, 'shikabane': 1.0}


def V(*a):
    return np.array(a, float)


def S(p, ph=0.0, n=1):
    return math.sin(TAU * (n * p + ph))


def C(p, ph=0.0, n=1):
    return math.cos(TAU * (n * p + ph))


def feet(c, path, x=1.0):
    """右足の道 [(位相, x, y, z, つま先の上下, 外向き)…]。左足は半周期ずれ"""
    c.cyc('foot_r', [(p, a * x, *r) for p, a, *r in path])
    c.cyc('foot_l', [(p, -a * x, *r) for p, a, *r in path], .5)


def gait(name, length, path, body, x=1.0, step='fx:core/step_dust@root', kneel=4):
    """body(p) → {骨: 角度}。p は位相 0..1"""
    c = Clip('player/' + name, length, 'loop', mask='auto', fade=(3, 4), speed=STRIDE[name] * PX / length * (-1 if name == 'ushiro' else 1))
    feet(c, path, x)
    c.ch['knee_r'] = c.ch['knee_l'] = lambda t: V(kneel)
    keys = body(0.0)
    for k in keys:
        c.ch[k] = lambda t, k=k: np.asarray(body(t / length)[k], float)
    if step:
        c.ev([0, step], [length / 2, step])
    return c


def line(z0, z1, a, b, y=0.0, n=3):
    """a〜b の間、床の上をまっすぐ後ろへ流れる足 [(位相, z)…]"""
    return [(a + (b - a) * i / n, z0 + (z1 - z0) * i / n) for i in range(n + 1)]


# ---------------------------------------------------------------- 周期の動き

def aruki():
    """歩き。踵から着き、体重が乗ると腰が沈んで流れ、つま先で押し出す。腕は肩からぶらさがり、肘と手が遅れる。"""
    s = STRIDE['aruki'] * PX
    path = [(.0, 1.7, .35, -6.0, 17, 5), (.07, 1.7, 0, -6.0 + s * .07, 5, 5)] + [(p, 1.65, 0, z, 0, 6) for p, z in line(-6.0 + s * .16, -6.0 + s * .42, .16, .42, n=2)] \
        + [(.52, 1.7, .5, -6.0 + s * .52, -20, 6), (.61, 1.8, 1.9, 6.2, -42, 6), (.72, 2.0, 3.0, 2.2, -34, 7), (.84, 2.0, 2.0, -3.4, 2, 6), (.94, 1.8, 1.1, -6.4, 19, 5)]

    def body(p):
        r = p - .02
        return {'hips_pos': (.75 * C(r, -.27), -.95 - .62 * C(r, -.06, 2), .35 * S(r, .1, 2)), 'hips': (-3 + 1.2 * S(r, .1, 2), 8.5 * C(r), 3.4 * C(r, -.24)),
                'torso': (-2 + 1.2 * S(r, .02, 2), -5 * C(r, -.03), -2.6 * C(r, -.26)), 'chest': (-2.5 + 1.6 * S(r, -.06, 2), -9 * C(r, -.05), -2.4 * C(r, -.29)),
                'head': (6 - 1.6 * S(r, -.12, 2), 5 * C(r, -.05), 1.4 * C(r, -.3)),
                'arm_r': (3 - 25 * C(r, -.05), 0, 5 + 1.5 * C(r, -.1, 2)), 'arm_l': (3 + 25 * C(r, -.05), 0, -5 - 1.5 * C(r, -.1, 2)),
                'forearm_r': (20 - 13 * C(r, -.13), 0, 0), 'forearm_l': (20 + 13 * C(r, -.13), 0, 0), 'hand_r': (6 * C(r, -.2), 0, 0), 'hand_l': (-6 * C(r, -.2), 0, 0)}
    return gait('aruki', 11, path, body, step=None)


def kobashiri():
    """小走り。前のめりに弾み、後ろの足が跳ね上がる。肘を曲げて振る。"""
    s = STRIDE['kobashiri'] * PX
    path = [(.0, 1.6, .2, -5.8, 10, 4), (.08, 1.55, 0, -5.8 + s * .08, 0, 4), (.2, 1.5, .1, -5.8 + s * .2, -4, 5), (.32, 1.6, 1.1, -5.8 + s * .32, -36, 6), (.44, 1.8, 5.0, 9.2, -66, 7), (.58, 2.0, 7.4, 5.0, -56, 7), (.74, 2.0, 5.6, -3.4, -14, 6), (.89, 1.8, 2.0, -7.8, 13, 5)]

    def body(p):
        r = p - .03
        return {'hips_pos': (.5 * C(r, -.16), -1.9 - .95 * C(r, -.10, 2), -.3), 'hips': (-9 + 2 * S(r, .02, 2), 10 * C(r), 3.4 * C(r, -.14)),
                'torso': (-8 + 1.6 * S(r, -.04, 2), -5 * C(r, -.03), -2.6 * C(r, -.17)), 'chest': (-8 + 2.2 * S(r, -.10, 2), -12 * C(r, -.05), -2.6 * C(r, -.2)),
                'head': (23 - 2.4 * S(r, -.16, 2), 8 * C(r, -.05), 1.6 * C(r, -.2)),
                'arm_r': (-4 - 38 * C(r, -.04), 0, 9 + 2 * C(r, -.1, 2)), 'arm_l': (-4 + 38 * C(r, -.04), 0, -9 - 2 * C(r, -.1, 2)),
                'forearm_r': (66 - 20 * C(r, -.12), 0, 0), 'forearm_l': (66 + 20 * C(r, -.12), 0, 0), 'hand_r': (5 * C(r, -.2), 0, 0), 'hand_l': (-5 * C(r, -.2), 0, 0)}
    return gait('kobashiri', 10, path, body)


def hashiri():
    """全力の走り。体を投げ出し、腿を高く引き上げて腕で空気をかく。"""
    s = STRIDE['hashiri'] * PX
    path = [(.0, 1.5, .1, -6.4, 7, 3), (.08, 1.4, 0, -6.4 + s * .08, 0, 3), (.18, 1.4, .3, -6.4 + s * .18, -12, 4), (.28, 1.5, 1.8, -6.4 + s * .28, -48, 5), (.41, 1.7, 5.2, 9.8, -74, 6), (.53, 1.9, 6.6, 5.6, -66, 6), (.64, 1.9, 5.4, -.4, -44, 6), (.76, 1.8, 5.2, -6.2, -8, 5), (.89, 1.6, 2.6, -8.8, 13, 4)]

    def body(p):
        r = p - .03
        return {'hips_pos': (.4 * C(r, -.13), -2.4 - 1.05 * C(r, -.11, 2), -.6), 'hips': (-14 + 2.4 * S(r, .0, 2), 13 * C(r), 4 * C(r, -.12)),
                'torso': (-11 + 2 * S(r, -.06, 2), -6 * C(r, -.03), -3 * C(r, -.15)), 'chest': (-11 + 2.6 * S(r, -.12, 2), -17 * C(r, -.05), -3.4 * C(r, -.18)),
                'head': (33 - 3 * S(r, -.18, 2), 11 * C(r, -.05), 2 * C(r, -.18)),
                'arm_r': (-4 - 58 * C(r, -.03), 0, 10 + 3 * C(r, -.1, 2)), 'arm_l': (-4 + 58 * C(r, -.03), 0, -10 - 3 * C(r, -.1, 2)),
                'forearm_r': (82 - 24 * C(r, -.10), 0, 0), 'forearm_l': (82 + 24 * C(r, -.10), 0, 0), 'hand_r': (6 * C(r, -.18), 0, 0), 'hand_l': (-6 * C(r, -.18), 0, 0)}
    return gait('hashiri', 10, path, body)


def ninja_run():
    """忍走り。胸を床へ近づけ、腰から脚を回す。腕は力を抜いて後ろへ流し、体の捻りと跳ねに半拍遅れてしなる。"""
    s = STRIDE['ninja_run'] * PX
    path = [(.0, 1.5, .1, -6.8, 10, 3), (.07, 1.4, 0, -6.8 + s * .07, 0, 3), (.17, 1.3, .3, -6.8 + s * .17, -12, 4), (.27, 1.5, 2.0, -6.8 + s * .27, -50, 6), (.39, 1.9, 4.8, 9.8, -76, 8), (.52, 2.2, 5.6, 6.0, -66, 8), (.63, 2.3, 4.4, .4, -44, 7), (.75, 2.1, 4.5, -5.6, -10, 6), (.88, 1.7, 2.4, -9.0, 13, 4)]

    def body(p):
        r = p - .02
        lag, up = .16, S(p, -.40, 2)
        return {'hips_pos': (.7 * C(r, -.14), -4.0 - 1.15 * C(r, -.10, 2), -.9 + .4 * S(r, .05, 2)), 'hips': (-25 + 2.6 * S(r, .02, 2), 15 * C(r), 5 * C(r, -.12)),
                'torso': (-17 + 2.2 * S(r, -.05, 2), -7 * C(r, -.04), -4 * C(r, -.16)), 'chest': (-15 + 3.0 * S(r, -.12, 2), -14 * C(r, -.07), -5 * C(r, -.2)),
                'head': (52 - 3 * S(r, -.18, 2), 8 * C(r, -.05), 3 * C(r, -.2)),
                'arm_r': (-50 + 7 * up - 9 * C(r, -lag), -8, 17 + 5 * S(p, -.15, 2) + 4 * C(r, -lag)), 'arm_l': (-50 + 7 * up + 9 * C(r, -lag), 8, -17 - 5 * S(p, -.15, 2) + 4 * C(r, -lag)),
                'forearm_r': (15 + 11 * S(p, -.54, 2) - 5 * C(r, -lag - .1), 0, 0), 'forearm_l': (15 + 11 * S(p, -.54, 2) + 5 * C(r, -lag - .1), 0, 0),
                'hand_r': (-8 + 9 * S(p, -.66, 2), 0, 6), 'hand_l': (-8 + 9 * S(p, -.66, 2), 0, -6)}
    return gait('ninja_run', 10, path, body)


def shikku():
    """疾駆。忍走りよりさらに低く、体は地面とほとんど平行。大きな一歩で地を後ろへ蹴り捨て、両腕は体の線のまま真後ろへ流れて風に震える。"""
    s = STRIDE['shikku'] * PX
    path = [(.0, 1.5, .1, -8.4, 12, 3), (.05, 1.4, 0, -8.4 + s * .05, 0, 3), (.13, 1.3, .3, -8.4 + s * .13, -16, 4), (.19, 1.4, 1.5, 6.9, -46, 5), (.28, 1.8, 4.3, 9.0, -80, 7), (.38, 2.1, 5.9, 8.4, -88, 8), (.50, 2.2, 5.0, 5.4, -70, 8), (.62, 2.3, 3.1, .6, -38, 7), (.74, 2.1, 2.5, -5.6, -8, 6), (.86, 1.8, 2.4, -10.2, 10, 5), (.95, 1.6, 1.0, -10.4, 15, 4)]

    def body(p):
        r = p - .02
        lag, buzz = .16, S(p, .2, 5)
        return {'hips_pos': (.6 * C(r, -.14), -5.6 - 1.3 * C(r, -.10, 2), -2.0 + .5 * S(r, .05, 2)), 'hips': (-41 + 3.0 * S(r, .02, 2), 14 * C(r), 5 * C(r, -.12)),
                'torso': (-18 + 2.4 * S(r, -.05, 2), -7 * C(r, -.04), -4 * C(r, -.16)), 'chest': (-14 + 3.0 * S(r, -.12, 2), -13 * C(r, -.07), -5 * C(r, -.2)),
                'head': (66 - 3 * S(r, -.18, 2), 7 * C(r, -.05), 3 * C(r, -.2)),
                'arm_r': (-21 + 5 * S(p, -.40, 2) - 6 * C(r, -lag) + 1.6 * buzz, -6, 17 + 4 * S(p, -.15, 2)), 'arm_l': (-21 + 5 * S(p, -.40, 2) + 6 * C(r, -lag) - 1.6 * buzz, 6, -17 - 4 * S(p, -.15, 2)),
                'forearm_r': (9 + 7 * S(p, -.54, 2) + 2 * S(p, .5, 5), 0, 0), 'forearm_l': (9 + 7 * S(p, -.54, 2) - 2 * S(p, .5, 5), 0, 0),
                'hand_r': (-12 + 9 * S(p, -.66, 2), 0, 6), 'hand_l': (-12 + 9 * S(p, -.66, 2), 0, -6)}
    c = gait('shikku', 12, path, body, kneel=3)
    # 一人称: 両の腕は画面の下隅へ流れ、歩みに合わせて小さく震える
    for h, k in (('r', 1), ('l', -1)):
        ks = []
        for i in range(9):
            p, o = i / 8, 0 if k > 0 else .5
            ks.append((p * 12, (k * (11.6 + .3 * C(p, o)), -8.0 + .45 * C(p, o - .1, 2) + .25 * S(p, o), -10.6 + .5 * S(p, o)), (k * 15.2, -13.5, -1.5), 62 + 5 * S(p, o)) + (('inout_sine',) if i else ()))
        c.view(h, ks)
    return c


def ushiro():
    """後ずさり。つま先から着いて踵へ移し、上体は前を見たまま低く引く。"""
    s = STRIDE['ushiro'] * PX
    path = [(.0, 2.0, .7, 5.4, -26, 10), (.1, 2.0, 0, 5.4 - s * .1, -4, 10), (.3, 2.0, 0, 5.4 - s * .3, 0, 10), (.5, 2.0, 0, 5.4 - s * .5, 3, 9), (.6, 2.1, .7, -4.8, 16, 9), (.73, 2.3, 2.3, -1.4, 8, 10), (.88, 2.3, 2.2, 4.4, -16, 10)]

    def body(p):
        r = p - .02
        return {'hips_pos': (.8 * C(r, -.27), -1.9 - .5 * C(r, -.08, 2), .5), 'hips': (-2, -7 * C(r), 3.2 * C(r, -.26)), 'torso': (-6 + S(r, 0, 2), 4 * C(r, -.04), -2.4 * C(r, -.28)), 'chest': (-7 + 1.4 * S(r, -.06, 2), 7 * C(r, -.06), -2.2 * C(r, -.3)),
                'head': (13 - 1.4 * S(r, -.1, 2), -4 * C(r, -.06), 1.4 * C(r, -.3)), 'arm_r': (14 + 14 * C(r, -.06), 0, 11), 'arm_l': (14 - 14 * C(r, -.06), 0, -11),
                'forearm_r': (42 + 9 * C(r, -.14), 0, 0), 'forearm_l': (42 - 9 * C(r, -.14), 0, 0), 'hand_r': (0, 0, 0), 'hand_l': (0, 0, 0)}
    return gait('ushiro', 11, path, body, step=None, kneel=12)


def yoko():
    """左への横歩き。腰を落として、右足が前を、左足が後ろを横切る。肩と腰は水平のまま。"""
    s = STRIDE['yoko'] * PX
    c = Clip('player/yoko', 12, 'loop', mask='auto', fade=(3, 4), air=True)
    c.side = s / 12
    c.cyc('foot_r', [(.0, -2.6, .1, -2.2, 0, 12), (.12, -2.6 + s * .12, 0, -1.8, 0, 14), (.5, -2.6 + s * .5, 0, 0, 0, 22), (.62, 7.2, .7, .6, -14, 22), (.76, 4.6, 2.5, -1.2, -8, 18), (.9, -.6, 1.7, -2.4, 4, 12)])
    c.cyc('foot_l', [(.5, -7.2, .1, .6, 0, 22), (.62, -7.2 + s * .12, 0, .8, 0, 20), (.0, -7.2 + s * .5, 0, 2.2, 0, 12), (.12, 2.6, .7, 2.6, -14, 10), (.26, -.2, 2.5, 2.2, -8, 14), (.4, -5.4, 1.7, 1.0, 4, 20)])

    def body(p):
        r = p - .02
        return {'hips_pos': (.9 * C(r, -.5), -2.9 - .5 * C(r, -.08, 2), .3), 'hips': (-6, 9 * C(r, -.04) - 3, 2.5 * C(r, -.4) + 2), 'torso': (-6, -4 * C(r, -.06), -2 * C(r, -.44) - 1), 'chest': (-6 + 1.4 * S(r, -.06, 2), -6 * C(r, -.08), -2 * C(r, -.46) - 1),
                'head': (17, 2, 1), 'arm_r': (22 + 6 * C(r, -.1), 0, 15 + 4 * C(r, -.2)), 'arm_l': (24 - 6 * C(r, -.1), 0, -19 + 4 * C(r, -.2)), 'forearm_r': (56 + 5 * S(r, -.1, 2), 0, 0), 'forearm_l': (50 + 5 * S(r, -.1, 2), 0, 0), 'hand_r': (0, 0, 0), 'hand_l': (0, 0, 0)}
    for k in body(0.0):
        c.ch[k] = lambda t, k=k: np.asarray(body(t / 12)[k], float)
    c.ch['knee_r'] = c.ch['knee_l'] = lambda t: V(12)
    return c


def shinobi_ashi():
    """忍び足。深く沈み、つま先から音もなく置く。頭の高さは変わらず、片手を前へ、片手を後ろへ。"""
    s = STRIDE['shinobi_ashi'] * PX
    path = [(.0, 2.3, .3, -5.6, -9, 12), (.1, 2.3, 0, -5.6 + s * .1, 0, 12), (.35, 2.2, 0, -5.6 + s * .35, 0, 12), (.56, 2.2, .4, -5.6 + s * .56, -18, 12), (.67, 2.4, 2.4, 4.2, -36, 14), (.80, 2.6, 4.2, -.8, -20, 14), (.92, 2.5, 2.6, -5.4, -4, 12)]

    def body(p):
        r = p - .02
        return {'hips_pos': (.9 * C(r, -.3), -5.4 - .28 * C(r, -.08, 2), .8), 'hips': (-15, 9 * C(r), 2.6 * C(r, -.28)), 'torso': (-15, -4 * C(r, -.04), -2 * C(r, -.3)), 'chest': (-14 + 1.2 * S(r, -.1, 2), -8 * C(r, -.07), -2 * C(r, -.33)),
                'head': (42, 5 * C(r, -.06), 1.4 * C(r, -.3)), 'arm_r': (-22 + 9 * C(r, -.5), 0, 21 + 3 * S(r, .1)), 'arm_l': (44 + 9 * C(r, -.05), 0, -15 + 3 * S(r, .1)),
                'forearm_r': (58 + 7 * C(r, -.6), 0, 0), 'forearm_l': (74 + 8 * C(r, -.14), 0, 0), 'hand_r': (0, 0, 0), 'hand_l': (0, 0, 0)}
    return gait('shinobi_ashi', 15, path, body, step=None, kneel=16)


def shinobi_machi():
    """しゃがんで待つ。片膝を落とし、前の手で床の気配を探る。"""
    c = Clip('player/shinobi_machi', 64, 'loop', mask='auto', fade=(3, 4))
    P = dict(hips=(-14, -14, 0), hips_pos=(0, -6.1, .9), torso=(-15, -4, 0), chest=(-13, -6, 0), head=(40, 24, 0), arm_r=(-14, 0, 20), forearm_r=(62, 0, 0), arm_l=(50, 0, -12), forearm_l=(58, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0),
             foot_r=(3.2, 1.0, 4.8, -34, 24), foot_l=(-2.6, 0, -3.8, 0, 10), knee_r=18, knee_l=12)
    c.key(0, P)
    c.set(18, 'inout_sine', hips_pos=(.5, -6.5, .9), chest=(-15, -4, 1), head=(41, 14, 0), arm_l=(54, 0, -13))
    c.set(42, 'inout_sine', hips_pos=(-.4, -6.0, .8), chest=(-12, -9, -1), head=(39, 34, 0), arm_l=(47, 0, -11), arm_r=(-10, 0, 22))
    c.key(64, P, ease='inout_sine')
    c.lag(head=1.5, arm_r=2, arm_l=1.5)
    c.breathe(.9, 1)
    return c


# ---------------------------------------------------------------- 宙（時間は落ちる速さ）

def _sora(name, rows):
    c = Clip('player/' + name, 30, 'hold', mask='auto', fade=(1.5, 3), air=True)
    for t, kw in rows:
        c.key(t, dict(hand_r=(0, 0, 0), hand_l=(0, 0, 0), arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0)), kw, ease='inout_sine')
    return c


def sora_ue():
    """その場の跳び: 両足で床を突き、腕で体を引き上げ、頂点で膝を抱え、腕を広げて落ちる。"""
    return _sora('sora_ue', [
        (0, dict(hips=(3, -4, 0), hips_pos=(0, .5, 0), torso=(4, 0, 0), chest=(6, 0, 0), head=(10, 4, 0), arm_r=(128, 0, 22), forearm_r=(34, 0, 0), arm_l=(118, 0, -26), forearm_l=(42, 0, 0), leg_r=(-10, 0, 3), shin_r=(-6, 0, 0), ankle_r=(-46, 0, 0), leg_l=(-4, 0, -3), shin_l=(-10, 0, 0), ankle_l=(-44, 0, 0))),
        (6, dict(hips=(-4, -7, 0), hips_pos=(0, .4, 0), torso=(-3, 0, 0), chest=(-2, 0, 0), head=(8, 6, 0), arm_r=(82, 0, 40), forearm_r=(46, 0, 0), arm_l=(74, 0, -46), forearm_l=(50, 0, 0), leg_r=(10, 0, 4), shin_r=(-40, 0, 0), ankle_r=(-34, 0, 0), leg_l=(24, 0, -4), shin_l=(-42, 0, 0), ankle_l=(-30, 0, 0))),
        (14, dict(hips=(-9, -12, 2), hips_pos=(0, 0, 0), torso=(-10, -2, 0), chest=(-9, -4, 0), head=(16, 14, 0), arm_r=(12, 0, 64), forearm_r=(50, 0, 0), arm_l=(18, 0, -68), forearm_l=(46, 0, 0), leg_r=(30, 0, 6), shin_r=(-78, 0, 0), ankle_r=(-20, 0, 0), leg_l=(64, 0, -6), shin_l=(-82, 0, 0), ankle_l=(-14, 0, 0))),
        (22, dict(hips=(-5, -10, 0), hips_pos=(0, 0, 0), torso=(-9, -2, 0), chest=(-7, -4, 0), head=(-4, 12, 0), arm_r=(8, 0, 98), forearm_r=(34, 0, 0), arm_l=(12, 0, -104), forearm_l=(28, 0, 0), leg_r=(6, 0, 6), shin_r=(-44, 0, 0), ankle_r=(-18, 0, 0), leg_l=(40, 0, -6), shin_l=(-48, 0, 0), ankle_l=(-10, 0, 0))),
        (30, dict(hips=(4, -8, 0), hips_pos=(0, 0, 0), torso=(-2, -2, 0), chest=(2, -4, 0), head=(-20, 10, 0), arm_r=(10, 0, 128), forearm_r=(30, 0, 0), arm_l=(14, 0, -134), forearm_l=(24, 0, 0), leg_r=(-14, 0, 8), shin_r=(-54, 0, 0), ankle_r=(-24, 0, 0), leg_l=(34, 0, -7), shin_l=(-58, 0, 0), ankle_l=(-16, 0, 0)))])


def sora_mae():
    """走って右足で踏み切る跳び: 右脚が後ろに残り、左膝が先に昇る。頂点で脚が入れ替わりながら前へ伸びる。"""
    return _sora('sora_mae', [
        (0, dict(hips=(-12, -14, 0), hips_pos=(0, .4, -.6), torso=(-8, 6, 0), chest=(-4, 14, 0), head=(24, -6, 0), arm_r=(68, 0, 12), forearm_r=(74, 0, 0), arm_l=(-54, 0, -18), forearm_l=(52, 0, 0), leg_r=(-34, 0, 2), shin_r=(-8, 0, 0), ankle_r=(-52, 0, 0), leg_l=(84, 0, -2), shin_l=(-86, 0, 0), ankle_l=(4, 0, 0))),
        (6, dict(hips=(-13, -16, 0), hips_pos=(0, .4, -.4), torso=(-9, 6, 0), chest=(-6, 14, 0), head=(26, -4, 0), arm_r=(74, 0, 30), forearm_r=(50, 0, 0), arm_l=(-50, 0, -40), forearm_l=(36, 0, 0), leg_r=(-32, 0, 4), shin_r=(-46, 0, 0), ankle_r=(-44, 0, 0), leg_l=(82, 0, -3), shin_l=(-62, 0, 0), ankle_l=(4, 0, 0))),
        (14, dict(hips=(-14, -12, 0), hips_pos=(0, .2, 0), torso=(-13, 3, 0), chest=(-12, 7, 0), head=(32, 2, 0), arm_r=(50, 0, 58), forearm_r=(36, 0, 0), arm_l=(-22, 0, -66), forearm_l=(34, 0, 0), leg_r=(-14, 0, 5), shin_r=(-72, 0, 0), ankle_r=(-36, 0, 0), leg_l=(70, 0, -4), shin_l=(-50, 0, 0), ankle_l=(2, 0, 0))),
        (22, dict(hips=(-9, -10, 0), hips_pos=(0, 0, 0), torso=(-12, 0, 0), chest=(-10, 2, 0), head=(14, 8, 0), arm_r=(18, 0, 88), forearm_r=(28, 0, 0), arm_l=(-4, 0, -96), forearm_l=(26, 0, 0), leg_r=(-10, 0, 6), shin_r=(-58, 0, 0), ankle_r=(-30, 0, 0), leg_l=(48, 0, -5), shin_l=(-30, 0, 0), ankle_l=(6, 0, 0))),
        (30, dict(hips=(0, -8, 0), hips_pos=(0, 0, 0), torso=(-4, 0, 0), chest=(0, 0, 0), head=(-14, 8, 0), arm_r=(12, 0, 126), forearm_r=(28, 0, 0), arm_l=(8, 0, -132), forearm_l=(24, 0, 0), leg_r=(-18, 0, 8), shin_r=(-52, 0, 0), ankle_r=(-26, 0, 0), leg_l=(38, 0, -6), shin_l=(-50, 0, 0), ankle_l=(-6, 0, 0)))])


# ---------------------------------------------------------------- 着地

def chaku_karui():
    """軽い着地。つま先・踵・膝・腰の順に受け、腕が遅れて落ちてくる。"""
    c = Clip('player/chaku_karui', 10, mask='auto', fade=(.8, 5))
    F = dict(foot_r=(2.7, 0, 1.6, 0, 18), foot_l=(-2.6, 0, -2.0, 0, 12), knee_r=10, knee_l=8, hand_r=(0, 0, 0), hand_l=(0, 0, 0))
    c.key(0, F, hips=(-3, -8, 0), hips_pos=(0, -.8, 0), torso=(-5, 0, 0), chest=(-4, 0, 0), head=(4, 8, 0), arm_r=(30, 0, 48), forearm_r=(34, 0, 0), arm_l=(34, 0, -52), forearm_l=(30, 0, 0))
    c.key(3.0, F, hips=(-12, -10, 0), hips_pos=(0, -3.9, .7), torso=(-11, 0, 0), chest=(-10, 0, 0), head=(20, 10, 0), arm_r=(16, 0, 32), forearm_r=(30, 0, 0), arm_l=(20, 0, -34), forearm_l=(28, 0, 0), ease='out_cubic')
    c.key(6, F, hips=(-4, -7, 0), hips_pos=(0, -1.2, .2), torso=(-3, 0, 0), chest=(-2, 0, 0), head=(9, 7, 0), arm_r=(-4, 0, 12), forearm_r=(24, 0, 0), arm_l=(-2, 0, -14), forearm_l=(24, 0, 0), ease='inout_sine')
    c.key(10, F, hips=(-4, -5, 0), hips_pos=(0, -1.5, .1), torso=(-4, 0, 0), chest=(-3, 0, 0), head=(9, 5, 0), arm_r=(3, 0, 8), forearm_r=(20, 0, 0), arm_l=(4, 0, -9), forearm_l=(20, 0, 0), ease='inout_sine')
    c.lag(torso=.2, chest=.4, head=.5, arm_r=.7, arm_l=.9, forearm_r=1.1, forearm_l=1.3)
    c.ev([.6, 'fx:core/step_dust@root'])
    return c


def chaku_naka():
    """中ぐらいの着地。膝が胸に近づくまで沈み、両腕を後ろへ振り残して、腿で押し返して立つ。"""
    c = Clip('player/chaku_naka', 17, mask='auto', fade=(.8, 5))
    F = dict(foot_r=(3.2, 0, 2.6, 0, 22), foot_l=(-3.0, 0, -2.6, 0, 14), knee_r=16, knee_l=14, hand_r=(0, 0, 0), hand_l=(0, 0, 0))
    c.key(0, F, hips=(-4, -10, 0), hips_pos=(0, -1.2, 0), torso=(-6, 0, 0), chest=(-4, 0, 0), head=(-4, 10, 0), arm_r=(58, 0, 84), forearm_r=(30, 0, 0), arm_l=(64, 0, -88), forearm_l=(26, 0, 0))
    c.key(3.4, F, hips=(-20, -14, 0), hips_pos=(0, -6.7, 1.2), torso=(-18, 0, 0), chest=(-17, -2, 0), head=(34, 14, 0), arm_r=(-24, 0, 40), forearm_r=(24, 0, 0), arm_l=(14, 0, -30), forearm_l=(40, 0, 0), ease='out_cubic')
    c.set(5.4, 'inout_sine', hips_pos=(0, -6.3, 1.1), chest=(-15, -2, 0), head=(36, 14, 0), arm_r=(-34, 0, 44))
    c.key(11.5, F, hips=(-4, -9, 0), hips_pos=(0, -1.6, .4), torso=(-3, 0, 0), chest=(0, 0, 0), head=(7, 9, 0), arm_r=(12, 0, 13), forearm_r=(34, 0, 0), arm_l=(16, 0, -14), forearm_l=(36, 0, 0), ease='inout_sine')
    c.key(17, F, hips=(-4, -7, 0), hips_pos=(0, -1.8, .2), torso=(-4, 0, 0), chest=(-4, 0, 0), head=(10, 7, 0), arm_r=(4, 0, 9), forearm_r=(24, 0, 0), arm_l=(6, 0, -10), forearm_l=(26, 0, 0), ease='inout_sine')
    c.lag(torso=.3, chest=.6, head=.8, arm_r=.9, arm_l=1.1, forearm_r=1.4, forearm_l=1.6)
    c.ev([1.0, 'fx:core/land_dust@root'], [1.0, 'sound:taijutsu.land'])
    return c


def _add(name, length, fade, rows, lag=None):
    c = Clip('player/' + name, length, mask='add', fade=fade, air=True)
    keys = sorted({k for _, kw, _ in rows for k in kw})
    for t, kw, e in rows:
        c.key(t, {k: (0, 0, 0) for k in keys}, kw, ease=e)
    c.lag(**(lag or dict(torso=.3, chest=.6, head=.9, arm_r=1.0, arm_l=1.2, forearm_r=1.6, forearm_l=1.8)))
    return c


def chaku_hashiri():
    """走りながらの着地。足の回転は止めずに、腰と胸だけが沈んで流れる。"""
    return _add('chaku_hashiri', 11, (.5, 4), [
        (0, dict(hips_pos=(0, 0, 0), arm_r=(20, 0, 34), arm_l=(20, 0, -34)), 'linear'),
        (2.6, dict(hips=(-7, 0, 0), hips_pos=(0, -3.4, 0), torso=(-10, 0, 0), chest=(-12, 0, 0), head=(20, 0, 0), arm_r=(-6, 0, 22), arm_l=(-6, 0, -22), forearm_r=(-10, 0, 0), forearm_l=(-10, 0, 0)), 'out_cubic'),
        (6.6, dict(hips=(1, 0, 0), hips_pos=(0, .5, 0), torso=(2, 0, 0), chest=(3, 0, 0), head=(-4, 0, 0), arm_r=(3, 0, -3), arm_l=(3, 0, 3), forearm_r=(8, 0, 0), forearm_l=(8, 0, 0)), 'inout_sine'),
        (11, {}, 'inout_sine')])


def hashiri_dashi():
    """走り出し。腰が落ちて前へ倒れ、右足で床を蹴る。腕が大きく一かき。"""
    return _add('hashiri_dashi', 12, (.5, 4), [
        (0, {}, 'linear'),
        (2.8, dict(hips=(-12, -8, 0), hips_pos=(0, -2.6, -.8), torso=(-12, -4, 0), chest=(-10, 12, 0), head=(26, -4, 0), arm_r=(34, 0, 6), arm_l=(-36, 0, -8), forearm_r=(26, 0, 0), forearm_l=(16, 0, 0)), 'out_cubic'),
        (6.4, dict(hips=(-6, 5, 0), hips_pos=(0, -1.0, -.5), torso=(-6, 2, 0), chest=(-5, -8, 0), head=(14, 3, 0), arm_r=(-22, 0, 4), arm_l=(20, 0, -5), forearm_r=(10, 0, 0), forearm_l=(14, 0, 0)), 'inout_sine'),
        (12, {}, 'inout_sine')])


def tomari():
    """止まった後の揺り戻し。踏ん張りがほどけ、上体が前へのめってから立ち直る。"""
    return _add('tomari', 16, (1, 4), [
        (0, {}, 'linear'),
        (4.6, dict(hips=(-7, 0, 0), hips_pos=(0, -.9, -.6), torso=(-9, 0, 0), chest=(-11, 0, 0), head=(18, 0, 0), arm_r=(26, 0, 8), arm_l=(30, 0, -10), forearm_r=(14, 0, 0), forearm_l=(18, 0, 0)), 'inout_sine'),
        (9.6, dict(hips=(2, 0, 0), hips_pos=(0, .1, .2), torso=(3, 0, 0), chest=(4, 0, 0), head=(-6, 0, 0), arm_r=(-11, 0, 3), arm_l=(-13, 0, -3), forearm_r=(-3, 0, 0), forearm_l=(-3, 0, 0)), 'inout_sine'),
        (16, {}, 'inout_sine')])


def furimuki():
    """左へ振り向く。首が先、肩が沈んで追い、左腕が遠くを回って遅れて戻る。"""
    return _add('furimuki', 12, (.5, 4), [
        (0, {}, 'linear'),
        (2.8, dict(hips=(0, -6, 3), hips_pos=(.5, -1.6, 0), torso=(-4, -8, 4), chest=(-5, -14, 6), head=(5, 24, -6), arm_r=(16, 0, 16), arm_l=(-6, 0, -24), forearm_r=(12, 0, 0), forearm_l=(10, 0, 0)), 'out_cubic'),
        (6.8, dict(hips=(0, 3, -1), hips_pos=(-.3, -.5, 0), torso=(1, 4, -2), chest=(1, 7, -3), head=(-1, -6, 2), arm_r=(-8, 0, 7), arm_l=(9, 0, -6), forearm_r=(-3, 0, 0), forearm_l=(4, 0, 0)), 'inout_sine'),
        (12, {}, 'inout_sine')])


ALL = [aruki, kobashiri, hashiri, ninja_run, shikku, ushiro, yoko, shinobi_ashi, shinobi_machi, sora_ue, sora_mae, chaku_karui, chaku_naka, chaku_hashiri, hashiri_dashi, tomari, furimuki]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    return out
