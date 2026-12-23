"""体術の技（tai_*）。連撃ではなく一つの技として通しで動く。

当たりの瞬間は `hit` イベントに書いてあり、docs/api/making.md の表と一致させる。
回転技は root の向きで体ごと回す（腕の aim と足先の目標はモデル座標のまま書ける）。
"""
import math

import numpy as np

from .clips_cast import low_holds
from .clips_kamae import BASE, END, finish, fp, off
from .clips_tai import tai
from .poses import *

HIDE = off(0)[1:4]
R0, L0 = ((5.6, -5.6, -11.5), (9.5, -12, -3.5), 40), ((6.0, -5.2, -12.5), (9.5, -12, -4), 40)
LEGS = dict(footw_r=1, footw_l=1, leg_r=(30, 0, 4), shin_r=(-50, 0, 0), leg_l=(30, 0, -4), shin_l=(-50, 0, 0), ankle_r=(0, 0, 0), ankle_l=(0, 0, 0))
B = dict(BASE, **LEGS)
E0 = dict(END, **LEGS)


def hits(c, ts, heavy=(), shake=.2):
    for t in ts:
        c.ev([t, 'hit'], [t, 'shake:%.2f' % (.5 if t in heavy else shake)], [max(0, t - 1), 'sound:taijutsu.whoosh_' + ('heavy' if t in heavy else 'light')])


def tai_renga():
    """連牙。左拳(2)→右拳(4.4)→左肘(7)→右回し蹴り(10.4)→右掌底(14)。一打ごとに腰が反対へ返る。"""
    c = tai('tai_renga', 27, mask='full', fade=(.5, 5))
    c.key(0, B, hips=(-6, 6, 0), hips_pos=(0, -3.0, .4), torso=(-6, 4, 0), chest=(-6, 10, 0), foot_r=(3.0, 0, 3.6, 0, 32), foot_l=(-2.8, 0, -4.0, 0, 6), aim_r=(.12, .06, -1), forearm_r=(96, 0, 0), aim_l=(-.50, -.20, -.50), forearm_l=(108, 0, 0))
    # 一: 左の追い突き
    c.key(2.0, B, hips=(-12, -36, 0), hips_pos=(.2, -4.2, -3.2), torso=(-10, -14, 0), chest=(-8, -26, -4), look=(0, 0, -3), foot_r=(3.2, 0, 5.6, -28, 26), foot_l=(-2.6, 0, -8.0, 0, 0), knee_l=12, knee_r=6,
          aim_l=(.16, .12, -1), forearm_l=(2, 0, 0), arm_l_pos=(0, .1, -1.8), aim_r=(.62, -.55, .40), forearm_r=(112, 0, 0), ease='out_expo')
    # 二: 右の逆突き
    c.set(3.2, 'inout_sine', hips=(-10, -14, 0), hips_pos=(0, -4.6, -2.8), aim_r=(.50, -.30, -.30), forearm_r=(118, 0, 0))
    c.key(4.4, B, hips=(-14, 40, 0), hips_pos=(-.2, -4.4, -4.6), torso=(-10, 16, 0), chest=(-8, 28, 5), look=(0, 0, 4), foot_r=(2.8, 0, 5.0, -44, 14), foot_l=(-2.6, 0, -8.0, 0, 2), knee_l=8, knee_r=0,
          aim_r=(-.14, .14, -1), forearm_r=(2, 0, 0), arm_r_pos=(0, .2, -2.0), aim_l=(-.62, -.55, .50), forearm_l=(112, 0, 0), arm_l_pos=(0, 0, 0), ease='out_expo')
    # 三: 左の肘。前腕を畳み、肩ごとぶつける
    c.key(7.0, B, hips=(-10, -52, 0), hips_pos=(.4, -5.4, -6.4), torso=(-10, -18, 6), chest=(-10, -26, 8), look=(0, 0, 4), foot_r=(3.0, 0, 3.4, -30, 30), foot_l=(-2.4, 0, -10.4, 0, -6), knee_l=22, knee_r=6,
          aim_l=(.55, 1, .10), forearm_l=(142, 0, 0), arm_l_pos=(0, .4, -1.0), aim_r=(.70, -.62, .55), forearm_r=(60, 0, 0), arm_r_pos=(0, 0, 0), ease='out_expo')
    # 四: 右の回し蹴り
    c.set(8.8, 'out_quad', hips=(0, 6, 8), hips_pos=(-1.2, -2.0, -6.8), torso=(-4, -14, 0), chest=(-4, -18, 0), foot_r=(4.6, 9, -2, -40, 60), foot_l=(-2.0, 0, -9.0, 0, 60), knee_l=8, footw_r=0, leg_r=(58, 0, 52), shin_r=(-112, 0, 0), ankle_r=(-30, 0, 0),
          aim_r=(.80, .10, -.40), forearm_r=(70, 0, 0), aim_l=(-.30, .10, -.8), forearm_l=(100, 0, 0), arm_l_pos=(0, 0, 0))
    c.key(10.4, B, hips=(6, 68, 34), hips_pos=(-1.6, -.4, -7.6), torso=(4, -18, -13), chest=(2, -24, -11), look=(0, 0, 8), foot_r=(4.6, 9, -12, -40, 60), foot_l=(-1.8, 0, -8.6, 0, 116), knee_l=0, footw_r=0, leg_r=(38, 0, 98), shin_r=(-2, 0, 0), ankle_r=(-38, 0, 0),
          aim_r=(1, -.35, .60), forearm_r=(16, 0, 0), aim_l=(-.35, .10, -.65), forearm_l=(104, 0, 0), ease='out_expo')
    # 五: 蹴り足を前へ落とし、そのまま掌底
    c.set(12.4, 'inout_sine', hips=(-8, -6, 4), hips_pos=(0, -3.4, -8.0), torso=(-8, -10, 0), chest=(-8, -20, 0), look=(0, 0, 0), foot_r=(2.8, 2.0, -11, 14, 10), foot_l=(-2.6, 0, -4.6, 0, 50), footw_r=1, leg_r=(60, 0, 10), shin_r=(-50, 0, 0), ankle_r=(0, 0, 0),
          aim_r=(.55, -.36, .10), forearm_r=(116, 0, 0), aim_l=(-.05, .06, -1), forearm_l=(30, 0, 0))
    c.key(14.0, B, hips=(-14, 44, 0), hips_pos=(0, -6.0, -9.6), torso=(-8, 18, 5), chest=(0, 30, 8), look=(4, 0, 6), foot_r=(2.6, 0, -14.4, 0, -4), foot_l=(-3.0, 0, .2, -32, 36), knee_r=16, knee_l=0,
          aim_r=(-.10, .22, -1), forearm_r=(2, 0, 0), arm_r_pos=(0, .3, -2.2), aim_l=(-.80, -.10, .75), forearm_l=(24, 0, 0), ease='out_expo')
    c.hold(14.0, 19, dict(hips_pos=(0, .3, -.5), chest=(0, 3, 0), aim_l=(0, .08, 0)))
    c.key(27, E0, hips_pos=(0, -1.8, -9.0), foot_r=(3.0, 0, -5.4, 0, 30), foot_l=(-2.6, 0, -12.2, 0, 4), arm_r_pos=(0, 0, 0), ease='inout_cubic')
    c.tremble(.8, 14, 18, bones=('chest', 'arm_r'))
    c.settle(1.3).lag(look=-.2, aim_r=.1, aim_l=.1, forearm_r=.15, forearm_l=.15)
    hits(c, (2, 4.4, 7, 10.4, 14), (10.4, 14))
    c.ev([13.4, 'fx:core/step_dust@root'], [14, 'fx:core/palm_ring@hand_r'])
    fp(c, 'l', (0, *L0), (1, (6.6, -5.0, -9), (10.4, -11.6, -2), 20, 'out_quad'), (2, (1.0, -4.6, -14.2), (7.2, -8.6, -5), 90, 'out_expo'), (4.4, (6.8, -7.2, -8.4), (10.8, -13, -2), 30, 'out_cubic'), (6, (8.4, -4.2, -9), (11.6, -9.6, -2), 60, 'out_quad'), (7, (-3.4, -6.2, -8.2), (3.8, -4.6, -13.2), 90, 'out_expo'), (8.4, (-1.0, -7.4, -8.6), (5.4, -8.6, -10), 80, 'out_sine'),
       (10.4, (3.8, -4.8, -12), (8.8, -10.6, -5), 30, 'inout_sine'), (13.8, *HIDE, 'inout_sine'), (20, *HIDE), (27, *L0, 'inout_sine'))
    fp(c, 'r', (0, *R0), (2, (6.8, -7.4, -8.4), (10.8, -13, -2), 20, 'out_quad'), (3.4, (7.0, -6.4, -8), (11, -12.4, -1.6), 20, 'inout_sine'), (4.4, (1.2, -4.6, -14.4), (7.4, -8.6, -5), 90, 'out_expo'), (7, (8.6, -8.4, -8.4), (12.4, -14, -2), 30, 'inout_sine'), (10.4, (10.4, -6.5, -9), (14, -12, -3), 80, 'out_expo'), (12.6, (6.6, -6.8, -7.8), (10.6, -12.8, -1.4), -30, 'inout_sine'),
       (14, (3.4, -4.6, -14.8), (8.8, -10, -5), 60, 'out_expo'), (19, (3.6, -4.9, -15), (8.9, -10.4, -5.1), 62, 'out_sine'), (27, *R0, 'inout_sine'))
    c.cam(rot=[[0, 0, 0, 0], [2, -.8, -1.2, .5, 'out_expo'], [4.4, -1.0, 1.4, -.8, 'out_expo'], [7, -1.4, -2.0, 1.4, 'out_expo'], [8.8, .4, -.6, .6, 'inout_sine'], [10.4, .6, 2.8, -2.4, 'out_expo'], [12.6, .6, -.6, .4, 'inout_sine'], [14, -2.2, 1.4, -1.2, 'out_expo'], [19, 0, .2, 0, 'inout_sine'], [27, 0, 0, 0]])
    return c


def tai_shunpo():
    """瞬歩。前へ倒れ込むように沈み(1.6で消える)、現れた時には背後で手刀を振り上げている(3)。"""
    c = tai('tai_shunpo', 18, mask='full', fade=(.3, 5))
    c.key(0, B, hips=(-10, -10, 0), hips_pos=(0, -3.0, 0), torso=(-10, -4, 0), chest=(-10, -6, 0), foot_r=(3.0, 0, 4.4, -10, 26), foot_l=(-2.6, 0, -3.8, 0, 4), aim_r=(.30, -.60, .10), forearm_r=(50, 0, 0), aim_l=(-.10, -.25, -1), forearm_l=(40, 0, 0))
    c.key(1.6, B, hips=(-44, 8, 0), hips_pos=(0, -7.0, -5.0), torso=(-14, 4, 0), chest=(-10, 6, 0), look=(0, 0, 0), foot_r=(2.6, 0, 7.0, -58, 8), foot_l=(-2.6, 0, -7.6, 0, 2), knee_l=14, aim_r=(.50, -.10, 1), forearm_r=(10, 0, 0), aim_l=(-.50, -.05, 1), forearm_l=(10, 0, 0), ease='in_quad')
    ap = dict(B, hips=(-6, -40, 0), hips_pos=(.6, -5.4, 1.6), torso=(-4, -14, -4), chest=(2, -26, -8), look=(-4, 0, -8), foot_r=(3.8, 0, 6.0, 0, 48), foot_l=(-3.0, 0, -5.8, 0, 2), knee_r=22, knee_l=12,
              aim_r=(.66, .80, .20), forearm_r=(76, 0, 0), elbow_r=-40, aim_l=(.10, .04, -1), forearm_l=(20, 0, 0))
    c.key(2.0, ap, hips_pos=(.6, -6.6, 3.0), chest=(6, -34, -10), ease='out_expo')
    c.key(3.0, ap, ease='out_quad')
    c.hold(3.0, 10, dict(hips_pos=(0, -.4, -.8), chest=(-3, 4, 0), aim_r=(0, .05, -.06), look=(1, 0, 0)))
    c.key(18, E0, ease='inout_sine')
    c.settle(1.4).lag(look=-.2, aim_l=.3)
    c.ev([0, 'fx:core/step_dust@root'], [2.2, 'fx:core/step_dust@root'], [1.2, 'sound:taijutsu.whoosh_heavy'])
    fp(c, 'r', (0, *R0), (1.6, (10.4, -9.6, -6.4), (13.6, -15, -1), 40, 'in_quad'), (2.0, (11, -2.0, -7.4), (13.4, -9, -1.4), 0), (3.2, (8.4, -1.0, -10), (11.6, -8.6, -3), 4, 'out_back'), (10, (8.2, -1.4, -10.2), (11.6, -9, -3.1), 6, 'out_sine'), (18, *R0, 'inout_sine'))
    fp(c, 'l', (0, *L0), (1.6, (10.4, -9.6, -6.4), (13.6, -15, -1), 40, 'in_quad'), (3.2, (4.6, -6.0, -13.4), (9.2, -11.6, -4.6), 80, 'out_expo'), (10, (4.8, -6.2, -13.2), (9.3, -11.8, -4.5), 80, 'out_sine'), (18, *L0, 'inout_sine'))
    c.cam(rot=[[0, 0, 0, 0], [1.6, -2.4, 0, 0, 'in_quad'], [2.0, 1.2, -1.2, 1.6], [4, 0, -.4, .5, 'out_quad'], [10, 0, 0, .2, 'inout_sine'], [18, 0, 0, 0]])
    return c


# 回転蹴りの胴。root が回り、左足だけが地に残る
SN = dict(hips=(-4, 0, 32), hips_pos=(-3.6, -1.6, 0), torso=(-2, -10, -14), chest=(-2, -22, -12), head=(6, 34, -4), arm_r=(20, 0, 84), forearm_r=(16, 0, 0), arm_l=(58, 0, -30), forearm_l=(104, 0, 0), arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0),
          foot_r=(12, 11, 0, 0, 90), footw_r=0, leg_r=(10, 0, 70), shin_r=(-2, 0, 0), ankle_r=(-30, 0, 0), foot_l=(0, 0, 0, 0, 0), footw_l=1, leg_l=(10, 0, -30), shin_l=(-10, 0, 0), ankle_l=(0, 0, 0), knee_r=0, knee_l=0, elbow_r=0, elbow_l=0, aimw_r=0, aimw_l=0, lookw=0, look=(0, 0, 0), aim_r=(.5, -.5, -1), aim_l=(-.5, -.5, -1))


def _pivot(c):
    """左足の爪先を体の向きに付いて回す"""
    def f(t, v):
        if 'root' in v:
            a = float(v['root'][1])
            w = float(v['footw_l'][0]) if 'footw_l' in v else 1
            v['foot_l'] = np.asarray(v['foot_l'], float) + np.array([0, 0, 0, 0, a])
            v['knee_l'] = np.asarray(v['knee_l'], float) - a * .5
    return c.add(f)


def tai_senkai_hold():
    """旋回脚の輪。10tick で二回転。右脚を水平に張り、上体を反対へ倒して釣り合う。正面を打つのは 1.25 と 6.25。"""
    c = tai('tai_senkai_hold', 10, mask='full', fade=(2, 1))
    c.loop = 'loop'
    c.key(0, SN, root=(0, 0, 0))
    c.key(10, SN, root=(0, 720, 0), ease='linear')

    def bob(t, v):
        a = 2 * math.pi * t / 5
        v['hips_pos'] = v['hips_pos'] + np.array([0, .5 * math.sin(a), 0])
        v['leg_r'] = v['leg_r'] + np.array([0, 0, 5 * math.sin(a + 1)])
        v['chest'] = v['chest'] + np.array([2 * math.sin(a), 4 * math.sin(a + 2), 0])
    c.add(bob)
    _pivot(c)
    c.events = [[1.25, 'hit'], [6.25, 'hit'], [0, 'sound:taijutsu.whoosh_heavy'], [5, 'sound:taijutsu.whoosh_heavy'], [2.5, 'fx:core/step_dust@root']]
    fp(c, 'r', (0, (10.4, -4.6, -9.6), (14, -10, -3), 80), (2.5, (10.0, -5.4, -10), (13.8, -10.8, -3.2), 84, 'smooth'), (5, (10.4, -4.6, -9.6), (14, -10, -3), 80, 'smooth'), (7.5, (10.0, -5.4, -10), (13.8, -10.8, -3.2), 84, 'smooth'), (10, (10.4, -4.6, -9.6), (14, -10, -3), 80, 'smooth'))
    fp(c, 'l', (0, (4.8, -5.8, -11.6), (9.4, -11.6, -4.4), 30), (2.5, (5.2, -5.2, -11.4), (9.7, -11.2, -4.2), 34, 'smooth'), (5, (4.8, -5.8, -11.6), (9.4, -11.6, -4.4), 30, 'smooth'), (7.5, (5.2, -5.2, -11.4), (9.7, -11.2, -4.2), 34, 'smooth'), (10, (4.8, -5.8, -11.6), (9.4, -11.6, -4.4), 30, 'smooth'))
    c.cam(rot=[[0, 0, .8, -1.6], [2.5, .4, -.8, -1.0, 'smooth'], [5, 0, .8, -1.6, 'smooth'], [7.5, .4, -.8, -1.0, 'smooth'], [10, 0, .8, -1.6, 'smooth']])
    return c


def tai_senkai():
    """旋回脚の締め。体を縮めて一回転分の勢いを溜め、低く沈みながら脚で地面すれすれを大きく薙ぐ(4.2)。"""
    c = tai('tai_senkai', 22, mask='full', fade=(.5, 5))
    c.key(0, SN, root=(0, 0, 0))
    c.key(1.8, SN, root=(0, 170, 0), hips=(-6, 0, 10), hips_pos=(-1.6, -3.4, 0), torso=(-10, 10, -4), chest=(-10, 16, -4), arm_r=(46, 0, 10), forearm_r=(100, 0, 0), arm_l=(46, 0, -10), forearm_l=(100, 0, 0), leg_r=(60, 0, 44), shin_r=(-110, 0, 0), head=(12, 20, 0), ease='linear')
    c.key(4.2, SN, root=(0, 440, 0), hips=(-10, 0, 40), hips_pos=(-5.2, -7.0, 0), torso=(-4, -14, -14), chest=(0, -30, -12), head=(6, 40, -10), arm_r=(-10, 0, 96), forearm_r=(10, 0, 0), arm_l=(20, 0, -70), forearm_l=(30, 0, 0), leg_r=(8, 0, 42), shin_r=(-1, 0, 0), ankle_r=(-30, 0, 0), ease='out_quad')
    c.key(7.5, SN, root=(0, 474, 0), hips=(-10, 0, 36), hips_pos=(-4.8, -6.6, 0), torso=(-4, -16, -12), chest=(0, -36, -10), head=(6, 44, -10), arm_r=(-16, 0, 100), forearm_r=(14, 0, 0), arm_l=(24, 0, -74), forearm_l=(34, 0, 0), leg_r=(4, 0, 42), shin_r=(-4, 0, 0), ankle_r=(-30, 0, 0), ease='out_sine')
    c.key(13, SN, root=(0, 400, 0), hips=(-10, 0, 0), hips_pos=(-.6, -5.0, -1), torso=(-10, 0, 0), chest=(-8, -8, 0), head=(14, -20, 0), arm_r=(10, 0, 50), forearm_r=(50, 0, 0), arm_l=(40, 0, -30), forearm_l=(70, 0, 0), leg_r=(60, 0, 12), shin_r=(-90, 0, 0), foot_r=(4.4, 0, -4.4, 0, 20), foot_l=(-2, 0, 3, 0, 0), footw_r=1, ankle_r=(0, 0, 0), ease='inout_sine')
    c.key(22, dict(E0, lookw=0), root=(0, 360, 0), foot_r=(2.8, 0, -4.8, 0, 6), foot_l=(-2.6, 0, 2.2, 0, 30), hips=(0, 14, 0), chest=(-6, 4, 0), torso=(-4, 2, 0), head=(9, -18, 0), ease='inout_sine')
    _pivot(c)
    c.wrap('root', 21.9, (0, -360, 0))
    c.lag(arm_r=.3, arm_l=.3, forearm_r=.5)
    c.ev([4.0, 'hit'], [4.0, 'shake:0.45'], [2.4, 'sound:taijutsu.whoosh_heavy'], [3.6, 'fx:core/step_dust@root'], [5.0, 'fx:core/step_dust@root'])
    fp(c, 'r', (0, (10.4, -4.6, -9.6), (14, -10, -3), 80), (1.8, (5.4, -5.6, -10), (9.6, -11.8, -3.4), 30, 'inout_sine'), (4.2, (11.2, -4.2, -9), (14.8, -9.8, -2.2), 88, 'out_quad'), (7.5, (11.4, -4.6, -8.6), (15, -10.2, -2), 88, 'out_sine'), (22, *R0, 'inout_sine'))
    fp(c, 'l', (0, (4.8, -5.8, -11.6), (9.4, -11.6, -4.4), 30), (1.8, (4.6, -5.8, -10.4), (9.4, -12, -3.6), 30, 'inout_sine'), (4.2, (10.2, -7.0, -9), (14, -12.6, -2.6), 80, 'out_quad'), (7.5, (10.4, -7.4, -8.6), (14.2, -13, -2.4), 80, 'out_sine'), (22, *L0, 'inout_sine'))
    c.cam(rot=[[0, 0, .8, -1.6], [1.8, -1.0, -2.0, .6, 'inout_sine'], [4.2, -.4, 3.4, -2.8, 'out_quad'], [7.5, 0, 2.0, -1.4, 'inout_sine'], [20, 0, 0, 0, 'inout_sine']])
    return c


AR = {k: v for k, v in dict(B, footw_r=0, footw_l=0).items()}


def tai_shouryuu():
    """昇竜脚。地に付くほど沈み(〜3.5)、踵から真上へ突き抜ける(4.5)。昇りながら体を反らし、空中の構えで終わる(18)。"""
    c = tai('tai_shouryuu', 24, True, 'full', fade=(.5, 4))
    c.key(0, B, hips=(-8, -10, 0), hips_pos=(0, -3.0, 0), torso=(-8, -4, 0), chest=(-8, -8, 0), aim_r=(.30, -.70, -.30), forearm_r=(50, 0, 0), aim_l=(-.10, -.20, -1), forearm_l=(50, 0, 0))
    c.key(2.4, B, hips=(-34, -22, 0), hips_pos=(0, -8.0, .8), torso=(-22, -10, 0), chest=(-22, -16, -4), look=(16, 0, 0), foot_r=(3.4, 0, 5.4, -34, 24), foot_l=(-2.8, 0, -3.6, 0, 10), knee_r=20, knee_l=24, aim_r=(.62, -.20, .85), forearm_r=(14, 0, 0), aim_l=(.05, -.62, -.90), forearm_l=(30, 0, 0), ease='out_cubic')
    c.hold(2.4, 3.5, dict(hips_pos=(0, -.4, .2)))
    c.key(4.5, AR, hips=(52, 14, 0), hips_pos=(0, 3.4, -1.6), torso=(14, 6, 0), chest=(14, 10, 6), look=(36, 0, 6), leg_r=(126, 0, -5), shin_r=(-1, 0, 0), ankle_r=(20, 0, 0), leg_l=(-6, 0, -4), shin_l=(-12, 0, 0), aim_r=(1, -.30, .75), forearm_r=(10, 0, 0), aim_l=(-1, -.20, .60), forearm_l=(12, 0, 0), ease='out_expo')
    c.key(9.5, AR, hips=(60, 24, 0), hips_pos=(0, 4.4, -1.8), torso=(16, 8, 0), chest=(16, 12, 7), look=(34, 0, 8), leg_r=(122, 0, -6), shin_r=(-3, 0, 0), ankle_r=(20, 0, 0), leg_l=(6, 0, -4), shin_l=(-44, 0, 0), aim_r=(1, -.10, .80), forearm_r=(16, 0, 0), aim_l=(-1, 0, .62), forearm_l=(18, 0, 0), ease='out_sine')
    c.key(18, AR, hips=(-6, -10, 0), hips_pos=(0, 0, 0), torso=(-10, -6, 0), chest=(-10, -8, 0), look=(-6, 0, 0), leg_r=(70, 0, 5), shin_r=(-104, 0, 0), leg_l=(20, 0, -5), shin_l=(-66, 0, 0), aim_r=(.60, -.20, .10), forearm_r=(80, 0, 0), aim_l=(-.30, .05, -1), forearm_l=(40, 0, 0), ease='inout_sine')
    c.key(24, dict(AIR, **{k: AR[k] for k in ('footw_r', 'footw_l', 'ankle_r', 'ankle_l')}), aimw_r=0, aimw_l=0, look=(0, 0, 0), lookw=0, ease='inout_sine')
    c.lag(aim_r=.4, aim_l=.4, look=-.2)
    c.ev([4.5, 'hit'], [4.5, 'shake:0.5'], [3.0, 'sound:taijutsu.whoosh_heavy'], [3.6, 'fx:core/step_dust@root'])
    fp(c, 'r', (0, *R0), (2.4, (8.6, -9.4, -8.2), (12.4, -15, -2), 60, 'out_cubic'), (3.5, (8.6, -9.6, -8), (12.4, -15.2, -2), 60), (4.5, (10.4, -6.0, -9.2), (14, -11.4, -3), 88, 'out_expo'), (9.5, (10.8, -5.2, -9), (14.4, -10.8, -2.8), 88, 'out_sine'), (18, *R0, 'inout_sine'), (24, *R0))
    fp(c, 'l', (0, *L0), (2.4, (4.6, -7.4, -11.4), (9.4, -13, -4), 70, 'out_cubic'), (3.5, (4.6, -7.6, -11.2), (9.4, -13.2, -4), 70), (4.5, (10.4, -6.0, -9.2), (14, -11.4, -3), 88, 'out_expo'), (9.5, (10.8, -5.2, -9), (14.4, -10.8, -2.8), 88, 'out_sine'), (18, *L0, 'inout_sine'), (24, *L0))
    c.cam(rot=[[0, 0, 0, 0], [2.6, -3.0, 0, 0, 'out_quad'], [3.5, -3.2, 0, 0], [4.5, 4.8, 0, 1.2, 'out_expo'], [9.5, 2.4, 0, .6, 'inout_sine'], [18, 0, 0, 0, 'inout_sine'], [24, 0, 0, 0]])
    return c


def tai_drop():
    """かかと落とし（落下中ずっと使う）: 脚を天へ振り上げ(3)、踵を先頭に落ち続ける。終わりの形で止まる。着地は tai_drop_land。"""
    c = tai('tai_drop', 10, True, 'full', fade=(1, 2))
    c.loop = 'hold'
    c.key(0, AR, hips=(0, 0, 0), leg_r=(60, 0, 4), shin_r=(-90, 0, 0), leg_l=(20, 0, -4), shin_l=(-60, 0, 0), aim_r=(.60, -.20, .10), forearm_r=(60, 0, 0), aim_l=(-.50, -.10, -.7), forearm_l=(50, 0, 0))
    c.key(3.0, AR, hips=(40, 10, 0), hips_pos=(0, 2, 0), torso=(10, 4, 0), chest=(12, 6, 0), look=(-10, 0, 0), leg_r=(134, 0, -3), shin_r=(-2, 0, 0), ankle_r=(20, 0, 0), leg_l=(10, 0, -4), shin_l=(-70, 0, 0), aim_r=(1, .30, .40), forearm_r=(14, 0, 0), aim_l=(-1, .30, .40), forearm_l=(14, 0, 0), ease='out_cubic')
    dn = dict(AR, hips=(8, 16, 0), hips_pos=(0, 0, 0), torso=(-24, 6, 0), chest=(-26, 8, 0), look=(-42, 0, 0), leg_r=(66, 0, -2), shin_r=(-1, 0, 0), ankle_r=(34, 0, 0), leg_l=(-6, 0, -6), shin_l=(-104, 0, 0), aim_r=(.80, .80, .70), forearm_r=(12, 0, 0), aim_l=(-.80, .70, .72), forearm_l=(12, 0, 0))
    c.key(5.0, dn, ease='in_quad')
    c.key(10, dn, aim_r=(.70, .95, .60), aim_l=(-.70, .88, .62), ease='out_sine')
    c.lag(aim_r=.4, aim_l=.4)
    c.ev([4.0, 'sound:taijutsu.whoosh_heavy'], [4.8, 'hit'])
    for s, q in (('r', R0), ('l', L0)):
        fp(c, s, (0, *q), (3, (9.8, -2.6, -9.6), (13.6, -9.4, -3), 60, 'out_cubic'), (5, (10.6, -1.0, -8.8), (14, -8.4, -2.4), 60, 'in_quad'), (10, (10.8, -.6, -8.6), (14.2, -8.2, -2.2), 60, 'out_sine'))
    c.cam(rot=[[0, 0, 0, 0], [3, 2.6, 0, 0, 'out_cubic'], [5, -3.6, 0, 0, 'in_quad'], [10, -1.6, 0, 0, 'inout_sine']])
    return c


def _crater(name, doc_hand=1.0):
    c = tai(name, 26, mask='full', fade=(.2, 6))
    c.events = []
    c.key(0, B, hips=(-20, 20, 0), hips_pos=(0, -4.0, 0), torso=(-20, 8, 0), chest=(-20, 10, 0), look=(-24, 0, 0), foot_r=(2.0, 0, -8.6, 20, 0), foot_l=(-3.2, 0, 5.4, -50, 30), knee_r=6, aim_r=(.80, .80, .60), forearm_r=(14, 0, 0), aim_l=(-.80, .70, .60), forearm_l=(14, 0, 0))
    low = dict(B, hips=(-30, 24, 0), hips_pos=(.4, -8.2, -2.2), torso=(-22, 10, 0), chest=(-20, 16, 6), look=(-28, 0, 4), foot_r=(2.6, 0, -9.0, 0, 6), foot_l=(-3.6, 0, 7.4, -40, 40), knee_r=26, knee_l=6,
               aim_r=(1, .30, .60), forearm_r=(18, 0, 0), aim_l=(-.26, -1, -.62), forearm_l=(8, 0, 0), plant_l=(-3.4, 2.8, -8.4), plantw_l=1)
    c.set(0, plant_l=(-4, 10, -8), plantw_l=0)
    c.key(1.0, low, ease='out_expo')
    c.set(2.4, 'out_quad', hips_pos=(.4, -7.2, -2.0), chest=(-14, 16, 6), aim_r=(.90, .75, .55))
    c.set(5, 'inout_sine', hips_pos=(.4, -7.9, -2.1), chest=(-19, 16, 6), aim_r=(1, .30, .70))
    c.set(9, 'inout_sine', look=(-6, 0, 4))
    c.key(14, low, hips_pos=(.4, -7.7, -2.0), chest=(-16, 17, 6), look=(6, 0, 4), aim_r=(1, .10, .72), ease='inout_sine')
    c.key(26, E0, foot_r=(2.8, 0, -7.6, 0, 6), foot_l=(-2.8, 0, -.6, 0, 40), hips=(0, 14, 0), hips_pos=(0, -2.0, -4), chest=(-6, 4, 0), torso=(-4, 2, 0), head=(9, -18, 0), plantw_l=0, plant_l=(-4.4, 8, -9), ease='inout_cubic')
    c.tremble(1.0, 1, 7, bones=('chest', 'torso'))
    c.steps(hold=False).lag(aim_r=.4, look=-.2)
    c.ev([0, 'hit'], [0, 'shake:0.8'], [0, 'sound:taijutsu.land'], [.4, 'fx:core/land_dust@root'])
    fp(c, 'r', (0, (10.4, -1.0, -8.8), (14, -8.4, -2.4), 60), (1, (10.6, -7.0, -8.6), (14.2, -12.6, -2.2), 70, 'out_expo'), (2.4, (10.6, -5.4, -8.6), (14.2, -11, -2.2), 70, 'out_quad'), (14, (10.4, -6.8, -8.8), (14, -12.4, -2.4), 70, 'inout_sine'), (26, *R0, 'inout_sine'))
    fp(c, 'l', (0, (10.4, -1.0, -8.8), (14, -8.4, -2.4), 60), (1, (3.8, -7.4, -11.6), (8.8, -11, -4.4), 92, 'out_expo'), (14, (3.8, -7.8, -11.4), (8.8, -11.4, -4.2), 92, 'inout_sine'), (26, *L0, 'inout_sine'))
    c.cam(rot=[[0, -4.6, 0, 1.6], [2, -1.0, 0, -.8, 'out_quad'], [5, -2.0, 0, .3, 'inout_sine'], [14, -.8, 0, 0, 'inout_sine'], [25, 0, 0, 0, 'inout_sine']])
    return c


def tai_drop_land():
    """かかと落としの着地。右の踵が地を割り(0)、左手を突いて止まる。"""
    return _crater('tai_drop_land')


# 鉄山。左肩を前に沈み、右の背を隠して溜める → 一歩踏み込んで背中ごとぶつける
TZ = dict(B, root=(0, -14, 0), hips=(-14, -30, 0), hips_pos=(.8, -6.6, 2.4), torso=(-16, -16, 0), chest=(-18, -26, -6), look=(2, 0, -4), foot_r=(4.8, 0, 6.6, 0, 58), foot_l=(-3.8, 0, -5.0, 0, 4), knee_r=26, knee_l=18,
          aim_r=(-.20, -.72, -.80), forearm_r=(50, 0, 0), elbow_r=20, aim_l=(.30, -.16, -1), forearm_l=(76, 0, 0), elbow_l=20)


def tai_tetsuzan_hold():
    """深く沈み、膝と腰に重みを溜める。息を詰めて小刻みに震える。"""
    c = tai('tai_tetsuzan_hold', 40, mask='full', fade=(4, 1))
    c.loop, c.events = 'loop', []
    c.key(0, TZ)
    c.set(20, 'inout_sine', hips_pos=(1.0, -7.6, 3.0), chest=(-22, -30, -7), torso=(-18, -18, 0), aim_l=(.34, -.24, -1), aim_r=(-.24, -.80, -.72))
    c.key(40, TZ, ease='inout_sine')
    c.tremble(.8, bones=('chest', 'torso', 'arm_r', 'arm_l'))
    c.ev([0, 'fx:core/step_dust@root'])
    fp(c, 'l', (0, (.6, -7.0, -10.6), (8.0, -11.2, -4.6), 60), (20, (.2, -7.4, -10.2), (7.8, -11.6, -4.4), 60, 'inout_sine'), (40, (.6, -7.0, -10.6), (8.0, -11.2, -4.6), 60, 'inout_sine'))
    fp(c, 'r', (0, (3.6, -9.0, -9.6), (10, -13.4, -3.4), 40), (20, (3.4, -9.3, -9.2), (9.8, -13.7, -3.2), 40, 'inout_sine'), (40, (3.6, -9.0, -9.6), (10, -13.4, -3.4), 40, 'inout_sine'))
    c.cam(rot=[[0, -.8, -.6, .8], [20, -1.4, -.9, 1.2, 'inout_sine'], [40, -.8, -.6, .8, 'inout_sine']])
    return c


def tai_tetsuzan():
    """鉄山。右足を踏み鳴らし(2.6)、横を向いた体の肩と背で突き抜ける(3.2)。腕は使わず、体が一枚の壁になる。"""
    c = tai('tai_tetsuzan', 26, mask='full', fade=(.5, 6))
    c.key(0, TZ)
    c.set(1.4, 'out_quad', root=(0, -20, 0), hips_pos=(1.0, -8.2, 3.2), chest=(-24, -32, -8), look=(0, 0, -6))
    c.key(3.2, B, root=(0, 84, 0), hips=(4, 0, -20), hips_pos=(1.6, -6.0, -4.4), torso=(4, 6, -6), chest=(6, 8, -4), look=(4, 16, 0), foot_r=(1.0, 0, -10.4, 0, -40), foot_l=(-1.6, 0, 8.6, -24, 70), knee_r=0, knee_l=0,
          aim_r=(.35, -1, -.40), forearm_r=(24, 0, 0), elbow_r=0, aim_l=(-.55, -.50, 1), forearm_l=(30, 0, 0), elbow_l=0, ease='out_expo')
    c.hold(3.2, 10, dict(hips_pos=(0, 0, -.9), chest=(0, 3, -1), aim_l=(0, .12, 0)))
    c.key(26, E0, root=(0, 0, 0), foot_r=(3.0, 0, -5.6, 0, 10), foot_l=(-2.8, 0, 1.4, 0, 40), hips=(0, 14, 0), hips_pos=(0, -2.0, -2), chest=(-6, 4, 0), torso=(-4, 2, 0), head=(9, -18, 0), ease='inout_cubic')
    c.tremble(1.2, 3.2, 8, bones=('chest', 'torso'))
    c.steps().settle(1.5).lag(look=-.1, aim_l=.5, forearm_l=.7)
    c.ev([3.2, 'hit'], [2.6, 'fx:core/land_dust@root'], [2.6, 'sound:taijutsu.land'], [1.8, 'sound:taijutsu.whoosh_heavy'], [3.2, 'shake:0.8'])
    fp(c, 'l', (0, (.6, -7.0, -10.6), (8.0, -11.2, -4.6), 60), (1.4, (0, -7.8, -9.8), (7.8, -12, -4.2), 60, 'out_quad'), (3.0, *HIDE, 'out_quad'), (14, *HIDE), (26, *L0, 'inout_sine'))
    # 畳んだ右肘が画面の下から突き出し、すぐ沈む
    fp(c, 'r', (0, (3.6, -9.0, -9.6), (10, -13.4, -3.4), 40), (1.4, (4.0, -9.6, -8.8), (10.4, -14, -3), 40, 'out_quad'), (3.2, (11.4, -9.4, -7.4), (3.8, -8.0, -13.2), 90, 'out_expo'), (6, (11.8, -11.6, -7.2), (4.6, -10.4, -12.8), 90, 'out_quad'), (10, (11.8, -12, -7.2), (4.8, -10.9, -12.6), 90, 'out_sine'), (26, *R0, 'inout_sine'))
    c.cam(rot=[[0, -.8, -.6, .8], [1.4, -1.6, -1.6, 1.6, 'out_quad'], [3.2, -2.6, 2.6, -3.6, 'out_expo'], [6, .2, 1.0, -1.4, 'out_quad'], [10, 0, .6, -.8, 'inout_sine'], [25, 0, 0, 0, 'inout_sine']])
    return c


# 百裂掌。1tick 目から 2tick ごとに右左の掌が当たる
HY = dict(B, hips=(-10, 0, 0), hips_pos=(0, -5.0, -1.4), torso=(-8, 0, 0), chest=(-8, 0, 0), look=(0, 0, 0), foot_r=(4.0, 0, 4.4, -12, 32), foot_l=(-3.4, 0, -6.0, 0, 8), knee_r=20, knee_l=18, elbow_r=30, elbow_l=30)
HY_H = {'r': ((-.10, .20, -1), (-.22, -.16, -1), (.02, .42, -1)), 'l': ((.22, -.10, -1), (.02, .40, -1), (.10, .16, -1))}


def tai_hyakuretsu_hold():
    """百裂掌の輪(12tick で 6 打)。右 1・5・9、左 3・7・11。高さを散らし、腰が左右へ切れ続ける。"""
    c = tai('tai_hyakuretsu_hold', 12, mask='auto', fade=(2, .5))
    c.loop, c.events = 'loop', []
    back = {'r': (.60, -.30, .05), 'l': (-.60, -.30, .05)}
    c.key(0, HY)
    c.key(12, HY, ease='linear')

    def beat(t, v):
        for s, t0 in (('r', 1.0), ('l', 3.0)):
            u = (t - t0) % 4                     # 0 が当たり
            i = int(((t - t0) % 12) // 4)
            j = (i + 1) % 3
            # 打ち抜き 0〜.8 → 引き 〜2.6 → 突き出し 〜4
            if u < .8:
                k, h = 1, i
            elif u < 2.6:
                k, h = 1 - (u - .8) / 1.8, i
                k = k * k * (3 - 2 * k)
            else:
                k, h = ((u - 2.6) / 1.4) ** 2, j
            a = np.array(back[s]) * (1 - k) + np.array(HY_H[s][h]) * k
            v['aim_' + s] = a
            v['forearm_' + s] = np.array([112 * (1 - k) + 2, 0, 0])
            v['arm_' + s + '_pos'] = np.array([0, .1, -1.9]) * k
        w = math.sin((t + 0) * math.pi / 2)       # 1 で右、3 で左
        v['hips'] = v['hips'] + np.array([0, 16 * w, 0])
        v['chest'] = v['chest'] + np.array([-3 * abs(w), 26 * w, 5 * w])
        v['hips_pos'] = v['hips_pos'] + np.array([-.5 * w, .5 * abs(w), -.6 * abs(w)])
        v['look'] = v['look'] + np.array([0, 0, 3 * w])
    c.add(beat)
    for t in (1, 3, 5, 7, 9, 11):
        c.ev([t, 'hit'], [t, 'shake:0.12'], [t - .8, 'sound:taijutsu.whoosh_light'])
    O = {'r': ((3.6, -5.4, -14.6), (5.2, -7.0, -14), (3.8, -4.4, -14.6)), 'l': ((5.0, -6.6, -14.2), (3.8, -4.6, -14.4), (4.0, -5.6, -14.8))}
    for s, t0 in (('r', 1), ('l', 3)):
        ks = [(t0 + 4 * i, O[s][i], (8.8, -10, -5), 60, 'in_quad') for i in range(3)] + [(t0 + 4 * i + .7, O[s][i], (8.8, -10, -5), 60, 'linear') for i in range(3)] + [(t0 + 4 * i + 2.4, (7.6, -7.0, -8), (11.2, -13, -1.8), 10, 'out_quad') for i in range(3)]
        ks = sorted([(k[0] % 12, *k[1:]) for k in ks])
        u = {'r': 1 / 1.6, 'l': 1 / 1.6}[s]
        mid = ks[0] if s == 'r' else ks[0]
        # 輪の継ぎ目: 0 と 12 に同じ中間の形を置く
        lerp = lambda a, b, f: tuple(x + (y - x) * f for x, y in zip(a, b))
        prev = ks[-1]
        f = (12 - prev[0]) / (ks[0][0] + 12 - prev[0])
        m = (lerp(prev[1], ks[0][1], f * f), lerp(prev[2], ks[0][2], f * f), prev[3] + (ks[0][3] - prev[3]) * f * f)
        fp(c, s, (0, *m), *ks, (12, *m, 'in_quad'))
    c.cam(rot=[[0, 0, 0, 0], [1, -.4, .9, -.7, 'smooth'], [3, -.4, -.9, .7, 'smooth'], [5, -.4, .9, -.7, 'smooth'], [7, -.4, -.9, .7, 'smooth'], [9, -.4, .9, -.7, 'smooth'], [11, -.4, -.9, .7, 'smooth'], [12, 0, 0, 0, 'smooth']])
    return c


def tai_hyakuretsu():
    """百裂掌の締め。両掌を右腰へ巻き込み(1.8)、震脚とともに上下の双掌を打ち込む(4)。"""
    c = tai('tai_hyakuretsu', 24, mask='full', fade=(.5, 6))
    c.key(0, HY, aim_r=(.40, -.20, -.40), forearm_r=(90, 0, 0), aim_l=(-.10, .10, -1), forearm_l=(40, 0, 0))
    c.set(2.0, 'out_quad', hips=(-10, -36, 0), hips_pos=(.8, -6.4, 2.0), torso=(-10, -12, 0), chest=(-10, -24, -6), look=(-2, 0, -4), aim_r=(.60, -.55, .05), forearm_r=(112, 0, 0), aim_l=(.72, -.40, -.62), forearm_l=(70, 0, 0), foot_l=(-3.2, 2.6, -5.0, 14, 4), foot_r=(4.0, 0, 4.4, 0, 40))
    c.key(4.0, B, hips=(-16, 12, 0), hips_pos=(0, -6.2, -6.4), torso=(-8, 6, 0), chest=(-4, 12, 4), look=(2, 0, 2), foot_r=(3.4, 0, 6.0, -44, 18), foot_l=(-3.0, 0, -10.8, 0, 0), knee_r=0, knee_l=14,
          aim_r=(-.18, .34, -1), forearm_r=(2, 0, 0), arm_r_pos=(-.4, .3, -2.2), aim_l=(.28, -.24, -1), forearm_l=(4, 0, 0), arm_l_pos=(.4, -.2, -1.8), ease='out_expo')
    c.hold(4.0, 11, dict(hips_pos=(0, .2, -.7), chest=(2, 0, 0)))
    c.key(24, E0, hips_pos=(0, -1.8, -4.8), foot_l=(-2.6, 0, -9.6, 0, 4), foot_r=(3.0, 0, -1.8, 0, 30), arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0), ease='inout_cubic')
    c.tremble(1.0, 4, 9, bones=('chest', 'arm_r', 'arm_l'))
    c.settle(1.5).lag(look=-.2, forearm_r=.2, forearm_l=.2)
    c.ev([4.0, 'hit'], [4.0, 'shake:0.7'], [2.8, 'sound:taijutsu.whoosh_heavy'], [3.6, 'fx:core/land_dust@root'], [4.0, 'fx:core/palm_ring@hand_r'])
    fp(c, 'r', (0, (7.0, -6.8, -9), (10.8, -12.8, -2.4), 20), (2, (7.8, -7.6, -7.6), (11.6, -13.4, -1.4), -30, 'out_quad'), (4, (3.4, -5.0, -14.8), (8.8, -10.4, -5), 60, 'out_expo'), (11, (3.4, -5.4, -15.1), (8.8, -10.8, -5.2), 60, 'out_sine'), (24, *R0, 'inout_sine'))
    c.view('l', [(0, (-4.0, -5.0, -13), (-9, -10.8, -4.6), 60), (2, (4.4, -7.8, -9.2), (-5.6, -12.6, -4.2), 30, 'out_quad'), (4, (-3.0, -6.8, -14.2), (-8.6, -12, -4.8), 60, 'out_expo'), (11, (-3.0, -7.0, -14.5), (-8.6, -12.2, -5), 60, 'out_sine'), (24, *FP_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [2, .6, -2.2, 1.4, 'out_quad'], [4, -3.4, .6, -.6, 'out_expo'], [7, .4, .2, 0, 'out_quad'], [23, 0, 0, 0, 'inout_sine']])
    return c


def tai_tentsui():
    """天墜・跳躍。地を割るほど沈み(〜4.5)、両拳を引き絞って真上へ射ち出される(5.5)。頂点で膝を抱えて蹴りの構え(20)。"""
    c = tai('tai_tentsui', 24, True, 'full', fade=(.5, 3))
    c.loop = 'hold'
    c.events = []
    c.key(0, B, hips=(-10, 0, 0), hips_pos=(0, -3.0, 0), torso=(-8, 0, 0), chest=(-8, 0, 0), foot_r=(3.4, 0, 3.0, 0, 30), foot_l=(-3.0, 0, -3.0, 0, 10), aim_r=(.40, -.80, .20), forearm_r=(30, 0, 0), aim_l=(-.40, -.80, .10), forearm_l=(30, 0, 0))
    c.key(3.2, B, hips=(-40, 0, 0), hips_pos=(0, -8.6, 1.0), torso=(-22, 0, 0), chest=(-20, 0, 0), look=(24, 0, 0), foot_r=(3.8, 0, 3.4, -28, 30), foot_l=(-3.4, 0, -3.0, -10, 14), knee_r=24, knee_l=24, aim_r=(.55, .10, 1), forearm_r=(8, 0, 0), aim_l=(-.55, .05, 1), forearm_l=(8, 0, 0), ease='out_cubic')
    c.hold(3.2, 4.5, dict(hips_pos=(0, -.4, .1)))
    c.key(5.5, AR, hips=(8, 0, 0), hips_pos=(0, 2.4, 0), torso=(6, 0, 0), chest=(10, 6, 4), look=(46, 0, 0), leg_r=(-8, 0, 2), shin_r=(-4, 0, 0), leg_l=(2, 0, -2), shin_l=(-10, 0, 0), aim_r=(.12, 1, -.10), forearm_r=(4, 0, 0), arm_r_pos=(0, 1.6, 0), aim_l=(-.50, -1, .30), forearm_l=(14, 0, 0), ease='out_expo')
    c.key(13, AR, hips=(6, 30, 0), hips_pos=(0, 2.4, 0), torso=(6, 6, 0), chest=(8, 10, 4), look=(40, 0, 0), leg_r=(6, 0, 3), shin_r=(-30, 0, 0), leg_l=(4, 0, -3), shin_l=(-16, 0, 0), aim_r=(.20, 1, .05), forearm_r=(8, 0, 0), arm_r_pos=(0, 1.2, 0), aim_l=(-.60, -1, .30), forearm_l=(18, 0, 0), ease='out_sine')
    c.key(20, AR, hips=(-20, -20, 0), hips_pos=(0, 1, 0), torso=(-22, -8, 0), chest=(-20, -10, 0), look=(-50, 0, 0), leg_r=(116, 0, 4), shin_r=(-136, 0, 0), leg_l=(92, 0, -6), shin_l=(-128, 0, 0), aim_r=(.90, .50, .40), forearm_r=(40, 0, 0), arm_r_pos=(0, 0, 0), aim_l=(-.90, .40, .30), forearm_l=(44, 0, 0), ease='inout_sine')
    c.key(24, AR, hips=(-22, -22, 0), hips_pos=(0, 1, 0), torso=(-22, -8, 0), chest=(-22, -10, 0), look=(-54, 0, 0), leg_r=(118, 0, 4), shin_r=(-138, 0, 0), leg_l=(94, 0, -6), shin_l=(-130, 0, 0), aim_r=(.90, .62, .42), forearm_r=(36, 0, 0), aim_l=(-.90, .52, .32), forearm_l=(40, 0, 0), ease='out_sine')
    c.lag(aim_l=.5, look=-.3)
    c.ev([4.4, 'sound:taijutsu.whoosh_heavy'], [4.8, 'shake:0.6'], [4.8, 'fx:core/land_dust@root'])
    fp(c, 'r', (0, *R0), (3.2, (10.4, -10.4, -6.6), (13.6, -16, -1), 50, 'out_cubic'), (4.5, (10.4, -10.6, -6.6), (13.6, -16, -1), 50), (5.5, (8.4, 1.8, -10.4), (11, -7.6, -5.4), 10, 'out_expo'), (13, (8.8, 1.2, -10.2), (11.4, -8, -5.2), 10, 'out_sine'), (20, (10.2, -3.0, -9.4), (13.8, -9.4, -2.8), 60, 'inout_sine'), (24, (10.3, -2.6, -9.3), (13.9, -9.2, -2.7), 60))
    fp(c, 'l', (0, *L0), (3.2, (10.4, -10.4, -6.6), (13.6, -16, -1), 50, 'out_cubic'), (4.5, (10.4, -10.6, -6.6), (13.6, -16, -1), 50), (5.5, *HIDE, 'out_quad'), (13, *HIDE), (20, (10.2, -4.0, -9.4), (13.8, -10.2, -2.8), 60, 'inout_sine'), (24, (10.3, -3.6, -9.3), (13.9, -10, -2.7), 60))
    c.cam(rot=[[0, 0, 0, 0], [3.4, -3.2, 0, 0, 'out_quad'], [4.5, -3.4, 0, 0], [5.5, 4.8, 0, 0, 'out_expo'], [13, 1.6, 0, 0, 'inout_sine'], [20, -2.0, 0, 0, 'inout_sine'], [24, -2.2, 0, 0]])
    return c


# 降下: 右足を槍の穂先にして斜め下へ突っ込む。頭から爪先まで一直線、左膝だけ胸へ畳む
FALLK = dict(AR, hips=(30, 8, 0), hips_pos=(0, 0, 0), torso=(4, 4, 0), chest=(2, 8, 0), look=(-34, 0, 0), leg_r=(18, 0, -2), shin_r=(-1, 0, 0), ankle_r=(-30, 0, 0), leg_l=(96, 0, -8), shin_l=(-128, 0, 0), aim_r=(.62, .55, 1), forearm_r=(10, 0, 0), aim_l=(-.50, .85, .80), forearm_l=(14, 0, 0))


def tai_tentsui_fall():
    """天墜・降下の輪。右足の踵を先頭に落ち続け、腕と膝が風圧で震える。入りの重なりがそのまま蹴り足の伸びになる。"""
    c = tai('tai_tentsui_fall', 8, True, 'full', fade=(2, .5))
    c.loop, c.events = 'loop', []
    c.key(0, FALLK)
    c.key(8, FALLK, ease='linear')

    def wind(t, v):
        a = 2 * math.pi * t / 8
        v['aim_r'] = v['aim_r'] + np.array([.05 * math.sin(2 * a), .10 * math.sin(a), 0])
        v['aim_l'] = v['aim_l'] + np.array([.05 * math.sin(2 * a + 1), .10 * math.sin(a + 2), 0])
        v['leg_l'] = v['leg_l'] + np.array([3 * math.sin(2 * a), 0, 0])
        v['hips'] = v['hips'] + np.array([0, 2 * math.sin(a), 1.5 * math.sin(a + 1)])
    c.add(wind).tremble(.8, bones=('chest', 'arm_r', 'arm_l', 'leg_r'))
    c.ev([0, 'sound:taijutsu.whoosh_heavy'])
    for s in 'rl':
        fp(c, s, (0, (10.4, -1.4, -9), (14, -8.6, -2.6), 60), (2, (10.6, -1.0, -8.9), (14.1, -8.4, -2.5), 62, 'smooth'), (4, (10.4, -1.6, -9), (14, -8.8, -2.6), 60, 'smooth'), (6, (10.2, -1.2, -9.1), (13.9, -8.4, -2.7), 58, 'smooth'), (8, (10.4, -1.4, -9), (14, -8.6, -2.6), 60, 'smooth'))
    c.cam(rot=[[0, -1.4, 0, 0], [2, -1.2, .3, .5, 'smooth'], [4, -1.5, 0, 0, 'smooth'], [6, -1.3, -.3, -.5, 'smooth'], [8, -1.4, 0, 0, 'smooth']])
    return c


def tai_tentsui_land():
    """天墜・着弾(0)。蹴り足が大地へめり込み、体が膝へ潰れる。左手を突き、右腕は余勢で後ろへ残る。"""
    return _crater('tai_tentsui_land')


# 無拍子: 途中の形を持たない十二の打。(腰の捻り, 前後, 沈み, 右手, 右肘, 左手, 左肘, 右脚, 左脚)
_F, _C = (-.05, .16, -1), (.60, -.45, .40)


def tai_muhyoushi():
    """極意・無拍子。二拍の静止のあと、3〜14 の毎tick に形だけが入れ替わる十二打。背を向け(16)、残心。30 で全てが弾ける。"""
    c = tai('tai_muhyoushi', 52, mask='full', fade=(1, 8))
    c.events = []
    calm = dict(B, hips=(0, 0, 0), hips_pos=(0, -.5, 0), torso=(0, 0, 0), chest=(0, 0, 0), look=(-4, 0, 0), foot_r=(2.3, 0, .4, 0, 10), foot_l=(-2.3, 0, -.4, 0, 10), knee_r=6, knee_l=6, aim_r=(.16, -1, -.06), forearm_r=(10, 0, 0), aim_l=(-.16, -1, -.06), forearm_l=(10, 0, 0), root=(0, 0, 0))
    c.key(0, calm)
    c.key(2.4, calm, look=(-8, 0, 0), ease='inout_sine')
    G = dict(foot_r=(3.2, 0, 5.0, -24, 28), foot_l=(-2.8, 0, -7.0, 0, 4), knee_r=8, knee_l=12)
    H = dict(foot_r=(2.8, 0, -8.6, 0, -2), foot_l=(-3.0, 0, 4.4, -26, 36), knee_r=12, knee_l=6)
    KR = dict(foot_l=(-1.6, 0, -3.0, 0, 80), knee_l=2, foot_r=(3, 10, -10, 0, 0), footw_r=0, ankle_r=(-20, 0, 0))
    guard_r, guard_l = dict(aim_r=(.62, -.40, .30), forearm_r=(108, 0, 0)), dict(aim_l=(-.62, -.40, .30), forearm_l=(108, 0, 0))

    def st(yaw, lean=-10, z=0, drop=-4.4, fwd=-3.4):
        return dict(hips=(lean, yaw * .5, 0), torso=(lean * .6, yaw * .2, z * .4), chest=(lean * .5, yaw * .3, z), hips_pos=(0, drop, fwd))
    P = [
        dict(st(58), **G, **guard_l, aim_r=(-.10, .18, -1), forearm_r=(0, 0, 0), arm_r_pos=(0, .2, -2)),                                        # 右の貫手
        dict(st(-70), **G, **guard_r, aim_l=(.12, -.24, -1), forearm_l=(0, 0, 0), arm_l_pos=(0, .1, -2)),                                       # 左の中段
        dict(st(-84, -8, 8, -5.6, -5), **H, **guard_r, aim_l=(.55, 1, .10), forearm_l=(142, 0, 0)),                                             # 左の肘
        dict(st(60, 12, 0, -1.4, -4), **KR, **guard_l, aim_r=(.80, -.60, .60), forearm_r=(20, 0, 0), leg_r=(124, 0, 4), shin_r=(-130, 0, 0)),    # 右の膝
        dict(st(66, -6, 6, -5.8, -5), **H, aim_l=(-.90, .10, .70), forearm_l=(14, 0, 0), aim_r=(-.05, .62, -1), forearm_r=(0, 0, 0), arm_r_pos=(0, .4, -1.8)),  # 右の掌底、顎へ
        dict(st(-80, -22, -6, -7.4, -4), **G, **guard_r, aim_l=(.30, -.75, -1), forearm_l=(4, 0, 0), arm_l_pos=(0, 0, -1.6)),                    # 左の下段打ち
        dict(hips=(6, 68, 34), hips_pos=(-1.8, -.3, -3.6), torso=(4, -20, -13), chest=(2, -24, -11), **dict(KR, foot_l=(-1.8, 0, -4.6, 0, 116)), aim_r=(1, -.35, .60), forearm_r=(16, 0, 0), aim_l=(-.35, .10, -.65), forearm_l=(104, 0, 0), leg_r=(38, 0, 98), shin_r=(-2, 0, 0)),  # 右の上段蹴り
        dict(st(-60, -8, -8, -4.6, -4), **G, aim_r=(.90, .30, .50), forearm_r=(20, 0, 0), aim_l=(.50, .34, -1), forearm_l=(0, 0, 0), arm_l_pos=(0, .2, -1.6)),        # 左の裏拳
        dict(st(62, -16, 0, -5.4, -5), **H, **guard_l, aim_r=(-.30, -.10, -1), forearm_r=(0, 0, 0), arm_r_pos=(0, 0, -2)),                                       # 右の胴突き
        dict(st(-20, 10, 0, -1.0, -3), foot_r=(2.6, 0, 1.0, -20, 20), foot_l=(-2, 12, -12, 0, 0), knee_r=0, knee_l=0, footw_l=0, leg_l=(118, 0, 2), shin_l=(-2, 0, 0), aim_r=(.90, -.50, .40), forearm_r=(16, 0, 0), aim_l=(-.90, -.40, .40), forearm_l=(16, 0, 0)),  # 左の前蹴り
        dict(st(20, -14, 0, -6.2, -5), **G, aim_r=(-.20, .34, -1), forearm_r=(0, 0, 0), arm_r_pos=(0, .2, -2), aim_l=(.28, -.24, -1), forearm_l=(0, 0, 0), arm_l_pos=(0, -.2, -1.6)),       # 双掌
        dict(st(78, 0, 8, -4.6, -5), **H, aim_l=(-.90, .20, .80), forearm_l=(6, 0, 0), aim_r=(-.05, .20, -1), forearm_r=(0, 0, 0), arm_r_pos=(0, .4, -2.4)),          # 最後の一本貫手
    ]
    T = [3 + i for i in range(12)]
    for t, p in zip(T, P):
        q = dict(B, arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0), root=(0, 0, 0), **{})
        q.update(p)
        c.key(t, q, ease='out_quart')
        c.key(t + .5, q, ease='linear')
    # 背を向ける。拳をほどき、刀印を胸の前に立てて残心
    bk = dict(B, root=(0, 180, 0), hips=(0, 0, 0), hips_pos=(0, -.8, 0), torso=(0, 0, 0), chest=(-2, 8, 0), look=(0, 180, 0), lookw=0, head=(-16, -8, 0), foot_r=(-2.8, 0, -1.6, 0, 172), foot_l=(2.6, 0, 1.8, 0, -166), knee_r=0, knee_l=0,
              aim_r=(.10, -.25, 1), forearm_r=(112, 0, 0), elbow_r=20, aim_l=(.42, -1, -.10), forearm_l=(14, 0, 0))
    c.key(17, bk, ease='inout_sine')
    c.key(29.4, bk, head=(-22, -8, 0), chest=(-5, 8, 0), ease='inout_sine')
    c.key(30.4, bk, hips_pos=(0, -1.6, -.4), chest=(4, 8, 0), head=(-8, -8, 0), aim_r=(.45, -1, .20), forearm_r=(12, 0, 0), aim_l=(.60, -1, .10), forearm_l=(12, 0, 0), ease='out_expo')
    c.key(39, bk, hips_pos=(0, -.8, 0), chest=(0, 8, 0), head=(-10, -8, 0), aim_r=(-.30, -1, .06), forearm_r=(12, 0, 0), aim_l=(.36, -1, .04), forearm_l=(12, 0, 0), ease='inout_sine')
    c.key(52, dict(E0, root=(0, 0, 0)), foot_r=(3.0, 0, 3.4, 0, 28), foot_l=(-2.8, 0, -3.4, 0, 6), ease='inout_sine')
    c.lag(head=-.5)
    c.ev(*[[t, 'hit'] for t in T], [30, 'shake:0.7'])
    # 一人称: 打は左右の手が画面の下から点滅するように現れる
    PR = {3: (3.0, -4.6, -14.6), 7: (3.4, -2.8, -14.2), 11: (2.4, -6.0, -14.6), 13: (3.2, -4.8, -14.6), 14: (3.4, -4.6, -15.2)}
    PL = {4: (3.4, -6.4, -14.4), 5: None, 8: (3.0, -8.0, -13), 10: (-1.0, -4.8, -13.4), 13: (3.0, -6.8, -14.2)}
    for s, D in (('r', PR), ('l', PL)):
        ks = [(0, *(HIDE)), (2.4, *HIDE)]
        for t in T:
            if t in D:
                e = ((-3.4, -6.2, -8.2), (3.8, -4.6, -13.2), 90) if D[t] is None else (D[t], (8.8, -10, -5), 70)
                ks += [(t, *e, 'out_quart'), (t + .5, *e, 'linear')]
            else:
                e = ((8.4, -8.0, -8.4), (12.2, -13.6, -2), 40)
                ks += [(t, *e, 'out_quart'), (t + .5, *e, 'linear')]
        ks += [(17, *HIDE, 'inout_sine'), (44, *HIDE), (52, *(R0 if s == 'r' else L0), 'inout_sine')]
        fp(c, s, *ks)
    c.cam(rot=[[0, 0, 0, 0], *[[t, -.4, 1.2 * (-1) ** i, -1.0 * (-1) ** i, 'out_quart'] for i, t in enumerate(T)], [17, 0, 0, 0, 'inout_sine'], [29.4, -.6, 0, 0, 'inout_sine'], [30.4, 1.6, 0, 0, 'out_expo'], [40, 0, 0, 0, 'inout_sine'], [52, 0, 0, 0]])
    return c


ALL = [tai_renga, tai_shunpo, tai_senkai_hold, tai_senkai, tai_shouryuu, tai_drop, tai_drop_land, tai_tetsuzan_hold, tai_tetsuzan, tai_hyakuretsu_hold, tai_hyakuretsu, tai_tentsui, tai_tentsui_fall, tai_tentsui_land, tai_muhyoushi]


def clips():
    return low_holds({c.path: c for c in (f() for f in ALL)})
