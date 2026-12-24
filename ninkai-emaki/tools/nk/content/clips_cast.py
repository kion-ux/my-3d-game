"""術を放つ動き（master の pose 欄）。印を結び終えた胸の前から始まり、0〜3tickで決めの形へ飛び込む。

溜め・持続の術は <名前>_hold（ループ）も作る。発動の演出は 0〜4tick に出るので、当たりの形はその間に必ず来る。
"""
from ..anim import Clip
from .poses import *

WIDE = dict(STAND, hips_pos=(0, -2.8, .4), hips=(-3, 0, 0), torso=(-4, 0, 0), chest=(-5, 0, 0), head=(4, 0, 0), foot_r=(4.2, 0, 1.6, 0, 26), foot_l=(-4.2, 0, -1.4, 0, 14), knee_r=22, knee_l=18)
# 印を結び終えた時の手（胸の前）。ここから各術の形へ動く
SEAL = dict(reach_r=(.9, 19.5, -7.4), reach_l=(-.9, 19.5, -7.4), reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0)
FP_SEAL_R = ((1.6, -3.6, -10.8), (8.0, -10, -4.4), 10)
FP_SEAL_L = ((-1.6, -3.6, -10.8), (-8.0, -10, -4.4), 10)


def cast(name, L, loop='once', **kw):
    kw.setdefault('mask', 'auto')
    kw.setdefault('fade', (1, 4))
    return Clip('player/' + name, L, loop, **kw)


# ---------------------------------------------------------------- 口から吐く

def cast_breath_big_hold():
    """大きく息を吸う。胸を反らせ、両手を筒にして口元へ添える。"""
    c = cast('cast_breath_big_hold', 40, 'loop', fade=(4, 1))
    P = dict(WIDE, hips=(2, 0, 0), hips_pos=(0, -3.0, .9), torso=(6, 0, 0), chest=(9, 0, 0), head=(3, 0, 0),
             reach_r=(2.0, 24.2, -7.4), reach_l=(-2.0, 24.2, -7.4), reachw_r=1, reachw_l=1, elbow_r=-8, elbow_l=-8, hand_r=(26, 0, 0), hand_l=(26, 0, 0))
    c.key(0, P)
    c.set(20, 'inout_sine', chest=(13, 0, 0), torso=(8, 0, 0), head=(6, 0, 0), hips_pos=(0, -3.3, 1.2), reach_r=(2.3, 24.6, -7.0), reach_l=(-2.3, 24.6, -7.0))
    c.key(40, P, ease='inout_sine')
    c.tremble(.3, bones=('chest', 'head'))
    r, l = ((3.5, -4.3, -9.4), (9.2, -10.5, -4.2), -28), ((-3.5, -4.3, -9.4), (-9.2, -10.5, -4.2), -28)
    c.view('r', [(0, *r), (20, (3.9, -4.6, -9.1), (9.6, -10.8, -4.0), -32, 'inout_sine'), (40, *r, 'inout_sine')])
    c.view('l', [(0, *l), (20, (-3.9, -4.6, -9.1), (-9.6, -10.8, -4.0), -32, 'inout_sine'), (40, *l, 'inout_sine')])
    c.cam(rot=[[0, 1.2, 0, 0], [20, 2.0, 0, 0, 'inout_sine'], [40, 1.2, 0, 0, 'inout_sine']], pos=[[0, 0, .1, .5], [20, 0, .3, .8, 'inout_sine'], [40, 0, .1, .5, 'inout_sine']])
    return c


def cast_breath_big():
    """吸い込んだ息を一気に吐く。上体を投げ出し、両手を外へ開く。"""
    c = cast('cast_breath_big', 22, fade=(.5, 5))
    c.key(0, WIDE, hips=(2, 0, 0), hips_pos=(0, -3.2, 1.2), torso=(8, 0, 0), chest=(13, 0, 0), head=(6, 0, 0), reach_r=(2.0, 24.4, -7.2), reach_l=(-2.0, 24.4, -7.2), reachw_r=1, reachw_l=1, elbow_r=-8, elbow_l=-8, hand_r=(26, 0, 0), hand_l=(26, 0, 0))
    out = dict(WIDE, hips=(-12, 0, 0), hips_pos=(0, -4.4, -1.8), torso=(-14, 0, 0), chest=(-18, 0, 0), head=(38, 0, 0), reach_r=(6.4, 21.6, -7.6), reach_l=(-6.4, 21.6, -7.6), reachw_r=1, reachw_l=1, elbow_r=10, elbow_l=10, hand_r=(-10, 0, 0), hand_l=(-10, 0, 0),
               foot_r=(4.4, 0, 3.6, -16, 26), foot_l=(-4.2, 0, -4.4, 0, 12))
    c.key(1.8, out, ease='out_expo')
    c.hold(1.8, 11, dict(chest=(2, 0, 0), hips_pos=(0, .3, .5), reach_r=(.4, -.5, .3), reach_l=(-.4, -.5, .3)))
    c.key(22, STANCE, reach_r=(5, 17, -5), reach_l=(-5, 17, -6), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.tremble(.7, 2, 11, bones=('chest', 'head', 'arm_r', 'arm_l'))
    c.view('r', [(0, (3.5, -4.3, -9.4), (9.2, -10.5, -4.2), -28), (1.8, (7.6, -4.6, -10.8), (12.5, -11.5, -3.6), 34, 'out_expo'), (11, (7.9, -5.0, -10.4), (12.8, -12, -3.4), 38, 'out_sine'), (22, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-3.5, -4.3, -9.4), (-9.2, -10.5, -4.2), -28), (1.8, (-7.6, -4.6, -10.8), (-12.5, -11.5, -3.6), 34, 'out_expo'), (11, (-7.9, -5.0, -10.4), (-12.8, -12, -3.4), 38, 'out_sine'), (22, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 2.0, 0, 0], [1.8, -2.6, 0, 0, 'out_expo'], [8, .5, 0, 0, 'inout_sine'], [22, 0, 0, 0, 'inout_sine']], pos=[[0, 0, .3, .8], [1.8, 0, -.8, -1.6, 'out_expo'], [11, 0, -.3, -.6, 'out_sine'], [22, 0, 0, 0, 'inout_sine']])
    return c


# ---------------------------------------------------------------- 掌

def cast_palm_hold():
    """右掌を腰へ引いて力を溜める。左手は照準を取る。"""
    c = cast('cast_palm_hold', 40, 'loop', fade=(3, 1))
    P = dict(STANCE, hips=(0, -24, 0), hips_pos=(0, -3.2, 1.2), torso=(-5, -10, 0), chest=(-6, -18, 0), head=(9, 50, 0), foot_r=(3.6, 0, 5.4, 0, 34), foot_l=(-2.8, 0, -4.2, 0, 4),
             reach_r=(6.4, 15.6, -1.2), reach_l=(-2.0, 21.4, -10.4), reachw_r=1, reachw_l=1, elbow_r=14, elbow_l=0, hand_r=(-34, 0, 0), hand_l=(-52, 0, 0))
    c.key(0, P)
    c.set(20, 'inout_sine', hips_pos=(0, -3.6, 1.5), chest=(-7, -21, 0), reach_r=(6.7, 15.2, -.7), reach_l=(-2.0, 21.7, -10.6))
    c.key(40, P, ease='inout_sine')
    c.tremble(.3, bones=('chest', 'arm_r'))
    c.view('r', [(0, (5.4, -5.0, -9.4), (9.8, -11, -2.4), -40), (20, (5.7, -5.2, -9.0), (10, -11.2, -2.1), -44, 'inout_sine'), (40, (5.4, -5.0, -9.4), (9.8, -11, -2.4), -40, 'inout_sine')])
    c.view('l', [(0, (-4.4, -3.6, -13.4), (-9.0, -11, -5.6), 80), (20, (-4.5, -3.7, -13.6), (-9.0, -11, -5.6), 82, 'inout_sine'), (40, (-4.4, -3.6, -13.4), (-9.0, -11, -5.6), 80, 'inout_sine')])
    return c


def cast_palm():
    """掌底の形で右掌を突き出す。腰から肩まで一直線に送る。"""
    c = cast('cast_palm', 18, fade=(.5, 4))
    c.key(0, STANCE, hips=(0, -26, 0), hips_pos=(0, -3.4, 1.4), torso=(-5, -12, 0), chest=(-6, -22, 0), head=(9, 56, 0), foot_r=(3.6, 0, 5.4, 0, 34), foot_l=(-2.8, 0, -4.2, 0, 4),
          reach_r=(5.4, 17.6, -3.6), reach_l=(-1.6, 21, -9.6), reachw_r=1, reachw_l=1, elbow_r=10, elbow_l=0, hand_r=(-30, 0, 0), hand_l=(-40, 0, 0))
    c.key(1.8, STANCE, hips=(-8, 24, 0), hips_pos=(0, -4.2, -3.0), torso=(-9, 12, 0), chest=(-8, 22, 0), head=(18, -52, 0), foot_r=(3.2, 0, 6.6, -30, 26), foot_l=(-2.8, 0, -8.0, 0, 2),
          reach_r=(3.0, 22.0, -13.6), reach_l=(1.2, 19.6, -7.6), reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0, hand_r=(-72, 0, 0), hand_l=(-10, 0, 0), ease='out_expo')
    c.hold(1.8, 9, dict(chest=(0, 2, 0), hips_pos=(0, 0, -.4)))
    c.key(18, STANCE, reach_r=(5, 17, -5), reach_l=(-5, 17, -6), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.tremble(.5, 2, 9, bones=('arm_r', 'chest'))
    c.view('r', [(0, (5.2, -4.8, -9.0), (9.8, -11, -2.4), -20), (1.8, (1.9, -2.9, -13.6), (5.2, -11.2, -8.4), 88, 'out_expo'), (9, (1.9, -3.1, -13.9), (5.2, -11.4, -8.6), 90, 'out_sine'), (18, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-4.4, -3.8, -13), (-9.0, -11, -5.6), 70), (1.8, (-1.8, -5.0, -10.2), (-8.4, -10.6, -5.0), 30, 'out_expo'), (9, (-1.8, -5.1, -10.2), (-8.4, -10.7, -5.0), 30, 'out_sine'), (18, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.8, -.8, 1.4, -.4, 'out_expo'], [9, 0, .3, 0, 'inout_sine'], [18, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, .4], [1.8, 0, 0, -1.2, 'out_expo'], [18, 0, 0, 0, 'inout_sine']])
    return c


# ---------------------------------------------------------------- 薙ぐ・回す

def cast_spin():
    """体を大きく捻って腕で風を薙ぐ。右へ溜め、左へ振り抜く。"""
    c = cast('cast_spin', 20, fade=(.8, 5))
    c.key(0, STANCE, hips=(0, -34, 0), hips_pos=(0, -3.6, .8), torso=(-6, -20, 0), chest=(-8, -34, 4), head=(10, 66, 0), foot_r=(4.2, 0, 4.2, 0, 40), foot_l=(-3.6, 0, -4.0, 0, 10),
          arm_r=(20, 0, 74), forearm_r=(40, 0, 0), hand_r=(-10, 0, 0), arm_l=(86, 0, 26), forearm_l=(58, 0, 0), hand_l=(0, 0, 0))
    c.key(2.6, STANCE, hips=(-4, 34, 0), hips_pos=(0, -4.6, -1.4), torso=(-6, 22, 0), chest=(-8, 42, -5), head=(12, -82, 0), foot_r=(4.4, 0, 4.4, -22, 20), foot_l=(-3.8, 0, -5.2, 0, 22),
          arm_r=(94, 0, 14), forearm_r=(10, 0, 0), hand_r=(-14, 0, 0), arm_l=(4, 0, -92), forearm_l=(14, 0, 0), hand_l=(-14, 0, 0), ease='out_quart')
    c.set(6, 'out_sine', arm_r=(92, 0, -18), arm_l=(-16, 0, -84), chest=(-8, 52, -6), torso=(-6, 26, 0))
    c.hold(6, 10, dict(chest=(0, 3, 0), arm_r=(0, 0, -4)))
    c.key(20, STANCE, ease='inout_sine')
    c.lag(forearm_r=.4, hand_r=.7, forearm_l=.5, hand_l=.8)
    c.view('r', [(0, (10.5, -2.6, -8.8), (14, -9, -2), 70), (1.4, (5.4, -1.6, -13.4), (11.4, -7.4, -5.6), 84, 'in_quad'), (3.4, (-4.6, -2.4, -12.6), (4.4, -8.6, -7.2), 96, 'out_quad'), (8, (-6.4, -3.2, -11.4), (2.6, -9.6, -6.6), 100, 'out_sine'), (18, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-3.4, -4.4, -11), (-9, -11, -4.8), 60), (2.6, (-9.4, -4.4, -9.4), (-13.6, -11, -2.6), 66, 'out_quart'), (8, (-10, -5.2, -8.6), (-13.8, -12, -2.2), 66, 'out_sine'), (18, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, -1.6, .8], [2.8, -.6, 2.8, -1.6, 'out_quart'], [9, 0, .6, -.3, 'inout_sine'], [18, 0, 0, 0, 'inout_sine']])
    c.ev([0, 'sound:taijutsu.whoosh_light'])
    return c


# ---------------------------------------------------------------- 地に打つ

def cast_ground():
    """両掌を地へ打ちつける。膝を割って沈み、土を掴んでから立つ。"""
    c = cast('cast_ground', 26, mask='full', fade=(.5, 5))
    up = dict(STAND, hips=(6, 0, 0), hips_pos=(0, -1.0, .6), torso=(4, 0, 0), chest=(6, 0, 0), head=(-4, 0, 0), arm_r=(150, 0, 10), forearm_r=(36, 0, 0), arm_l=(150, 0, -10), forearm_l=(36, 0, 0), hand_r=(-10, 0, 0), hand_l=(-10, 0, 0),
              foot_r=(3.6, 0, 2.0, 0, 22), foot_l=(-3.4, 0, -1.6, 0, 12), knee_r=14, knee_l=14, plant_r=(3.2, 3.0, -8.4), plant_l=(-3.2, 3.0, -8.4), plantw_r=0, plantw_l=0)
    c.key(0, up)
    low = dict(up, hips=(-34, 0, 0), hips_pos=(0, -7.4, 1.4), torso=(-22, 0, 0), chest=(-20, 0, 0), head=(44, 0, 0), arm_r=(70, 0, 0), forearm_r=(8, 0, 0), arm_l=(70, 0, 0), forearm_l=(8, 0, 0),
               foot_r=(4.0, 0, 5.6, -44, 22), foot_l=(-4.0, 0, -3.0, 0, 16), knee_r=36, knee_l=30, plantw_r=1, plantw_l=1, plant_r=(3.3, 1.9, -8.6), plant_l=(-3.3, 1.9, -8.6))
    c.key(2.2, low, ease='in_quad')
    c.set(3.2, 'out_quad', hips_pos=(0, -6.9, 1.4), chest=(-17, 0, 0))
    c.key(14, low, hips_pos=(0, -7.2, 1.4), chest=(-19, 0, 0), head=(48, 0, 0), ease='inout_sine')
    c.key(26, STANCE, foot_r=(4.0, 0, 4.4, -4, 24), foot_l=(-3.8, 0, -3.0, 0, 14), plantw_r=0, plantw_l=0, plant_r=(4.4, 8, -7), plant_l=(-4.4, 8, -7), ease='inout_cubic')
    c.tremble(.4, 3, 14, bones=('chest', 'head'))
    c.view('r', [(0, (4.6, .6, -10.6), (9.6, -8.6, -5), 80), (2.2, (3.5, -5.6, -11.6), (8.4, -9.4, -5.0), 92, 'in_quad'), (14, (3.5, -5.7, -11.6), (8.4, -9.5, -5.0), 92, 'inout_sine'), (24, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-4.6, .6, -10.6), (-9.6, -8.6, -5), 80), (2.2, (-3.5, -5.6, -11.6), (-8.4, -9.4, -5.0), 92, 'in_quad'), (14, (-3.5, -5.7, -11.6), (-8.4, -9.5, -5.0), 92, 'inout_sine'), (24, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 1.4, 0, 0], [2.2, -4.6, 0, 0, 'in_quad'], [6, -2.4, 0, 0, 'out_sine'], [14, -2.0, 0, 0, 'inout_sine'], [24, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, .6, 0], [2.2, 0, -7.5, -1.0, 'in_quad'], [6, 0, -6.4, -1.0, 'out_sine'], [14, 0, -6.2, -1.0, 'inout_sine'], [24, 0, 0, 0, 'inout_sine']])
    return c


# ---------------------------------------------------------------- 天に受ける

def cast_sky_receive_hold():
    """両掌を天へ掲げ、落ちてくる雷を受け止め続ける。"""
    c = cast('cast_sky_receive_hold', 40, 'loop', fade=(4, 1))
    P = dict(WIDE, hips=(2, 0, 0), hips_pos=(0, -3.4, .6), torso=(5, 0, 0), chest=(8, 0, 0), head=(20, 0, 0), foot_r=(4.8, 0, 1.8, 0, 28), foot_l=(-4.8, 0, -1.6, 0, 18),
             arm_r=(168, 0, 16), forearm_r=(26, 0, 0), hand_r=(-58, 0, 0), arm_l=(168, 0, -16), forearm_l=(26, 0, 0), hand_l=(-58, 0, 0))
    c.key(0, P)
    c.set(20, 'inout_sine', hips_pos=(0, -4.2, .7), chest=(5, 0, 0), arm_r=(164, 0, 18), arm_l=(164, 0, -18), forearm_r=(34, 0, 0), forearm_l=(34, 0, 0), head=(17, 0, 0))
    c.key(40, P, ease='inout_sine')
    c.tremble(.9, bones=('chest', 'arm_r', 'arm_l', 'head'))
    r, l = ((3.9, .5, -10.6), (6.9, -9.4, -7.6), -82), ((-3.9, .5, -10.6), (-6.9, -9.4, -7.6), -82)
    c.view('r', [(0, *r), (20, (4.1, .1, -10.4), (7.0, -9.7, -7.4), -84, 'inout_sine'), (40, *r, 'inout_sine')])
    c.view('l', [(0, *l), (20, (-4.1, .1, -10.4), (-7.0, -9.7, -7.4), -84, 'inout_sine'), (40, *l, 'inout_sine')])
    c.cam(rot=[[0, 3.0, 0, 0], [20, 3.6, 0, 0, 'inout_sine'], [40, 3.0, 0, 0, 'inout_sine']], pos=[[0, 0, -1.0, 0], [20, 0, -1.6, 0, 'inout_sine'], [40, 0, -1.0, 0, 'inout_sine']])
    return c


def cast_sky_receive():
    """掲げた雷ごと、両掌を前へ振り下ろす。"""
    c = cast('cast_sky_receive', 26, fade=(.5, 5))
    c.key(0, WIDE, hips=(6, 0, 0), hips_pos=(0, -2.6, 1.0), torso=(8, 0, 0), chest=(12, 0, 0), head=(16, 0, 0), foot_r=(4.8, 0, 1.8, 0, 28), foot_l=(-4.8, 0, -1.6, 0, 18), arm_r=(172, 0, 12), forearm_r=(40, 0, 0), hand_r=(-50, 0, 0), arm_l=(172, 0, -12), forearm_l=(40, 0, 0), hand_l=(-50, 0, 0))
    c.key(4.0, WIDE, hips=(-16, 0, 0), hips_pos=(0, -5.6, -2.0), torso=(-18, 0, 0), chest=(-22, 0, 0), head=(46, 0, 0), foot_r=(4.6, 0, 4.6, -26, 26), foot_l=(-4.6, 0, -5.0, 0, 14),
          arm_r=(82, 0, 10), forearm_r=(6, 0, 0), hand_r=(-30, 0, 0), arm_l=(82, 0, -10), forearm_l=(6, 0, 0), hand_l=(-30, 0, 0), ease='in_cubic')
    c.set(5.4, 'out_quad', hips_pos=(0, -5.0, -2.0), chest=(-19, 0, 0), arm_r=(88, 0, 10), arm_l=(88, 0, -10))
    c.hold(5.4, 14, dict(chest=(3, 0, 0), hips_pos=(0, .3, .2)))
    c.key(26, STANCE, ease='inout_sine')
    c.lag(hand_r=.4, hand_l=.4)
    c.tremble(.8, 4, 12, bones=('chest', 'arm_r', 'arm_l', 'head'))
    c.view('r', [(0, (3.6, 1.8, -10.0), (6.6, -8.4, -6.8), -70), (4.0, (4.0, -4.0, -13.4), (9.0, -10.4, -5.6), 86, 'in_cubic'), (14, (4.2, -4.4, -13.0), (9.2, -10.8, -5.4), 88, 'out_sine'), (25, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-3.6, 1.8, -10.0), (-6.6, -8.4, -6.8), -70), (4.0, (-4.0, -4.0, -13.4), (-9.0, -10.4, -5.6), 86, 'in_cubic'), (14, (-4.2, -4.4, -13.0), (-9.2, -10.8, -5.4), 88, 'out_sine'), (25, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 4.0, 0, 0], [4.0, -3.4, 0, 0, 'in_cubic'], [10, -.4, 0, 0, 'out_sine'], [25, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, .4], [4.0, 0, -2.6, -1.2, 'in_cubic'], [14, 0, -1.6, -.4, 'out_sine'], [25, 0, 0, 0, 'inout_sine']])
    return c


ALL = [cast_breath_big_hold, cast_breath_big, cast_palm_hold, cast_palm, cast_spin, cast_ground, cast_sky_receive_hold, cast_sky_receive]


# 溜め・維持の輪は何秒も続くので、一人称の腕を画面の下1/4（掲げた腕は画面の端）まで退かせる。
# 名前: (右dx, 右dy, 左dx, 左dy) px。dx は外へ、dy は上へ。放つクリップの出だし(t=0)にも同じだけ効かせて繋ぐ
LOW = dict(cast_breath_big=(0, -2.8, 0, -2.8), cast_palm=(0, -2.4, 0, -4.8), cast_sky_receive=(6.6, 0, 6.6, 0), cast_ground=(0, -1.2, 0, -1.2),
           cast_clap=(1.6, -2.8, 1.6, -2.8), cast_double_palm=(0, -3.2, 0, -1.2), cast_throw=(0, -4.8, 0, -2.8), cast_sky=(0, 0, 4.4, 1.0), cast_dive=(0, -2.8, 0, -2.8),
           cast_embrace=(4.6, .8, 0, -1.6), cast_eye=(0, 0, 0, -3.2), cast_heal=(0, -1.6, 0, -2.8), cast_lift=(3.8, 1.4, 3.8, 1.4), cast_meditate=(0, -.4, 0, -.4), cast_orb=(0, 0, 0, -4.0),
           cast_orb_raise=(4.0, 1.4, 0, -1.2), cast_slash_big=(0, -2.0, 0, 0), tai_hyakuretsu=(0, -3.2, 0, -3.2), tai_senkai=(0, -2.4, 0, -2.8), tai_tetsuzan=(0, 0, 0, -.4))


def low_holds(out):
    for name, d in LOW.items():
        for full in (True, False):
            c = out.get('player/' + name + ('_hold' if full else ''))
            if c is None or name == 'cast_dive' and not full:
                continue
            for s, sg, dx, dy in (('r', 1, d[0], d[1]), ('l', -1, d[2], d[3])):
                for k in c.fp.get(s, {}).get('pos', []):
                    if full or k[0] == 0:
                        k[1], k[2] = round(k[1] + sg * dx, 3), round(k[2] + dy, 3)
    # 輪の抜けはゆっくり。放つクリップは上に重なるので邪魔にならず、持続の終わりや中断でも姿勢が跳ばない
    # （持続の締めは NkAnim で通信の分だけ遅れて届く。その間、棒立ちが挟まらない）
    for name, c in out.items():
        if name.endswith('_hold') and c.loop == 'loop':
            c.fade = (c.fade[0], max(c.fade[1], 3 if '/tai_' in name else 5))
    return out


def clips():
    return low_holds({c.path: c for c in (f() for f in ALL)})
