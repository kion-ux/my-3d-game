"""体術・剣・投擲の動き（FORMATS §3 の「体術」一式）。

どれも「溜め → 1tickの走り → 伸び切りの保持 → 戻り」で組む。hit イベントの時刻が当たりの瞬間。
"""
from ..anim import Clip
from .poses import *


def tai(name, L, air=False, mask='auto', fade=(.8, 3)):
    c = Clip('player/' + name, L, mask=mask, fade=fade, air=air)
    c.ev([0, 'sound:taijutsu.whoosh'])
    return c


def punch_cam(c, t, L, x=-1.4, y=0.0, z=0.0, push=-1.2):
    """一人称カメラ: 当たりで軽く押し込み、ゆっくり戻る"""
    c.cam(rot=[[0, 0, 0, 0], [t * .6, -x * .5, -y * .5, -z * .5, 'out_quad'], [t, x, y, z, 'out_expo'], [L, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, 0, 0], [t, 0, 0, push, 'out_expo'], [L, 0, 0, 0, 'inout_sine']])


def combo_1():
    """初撃: 踏み込みの右直突き。肩を肩甲骨ごと送り込む。"""
    c = tai('combo_1', 11)
    c.key(0, STANCE)
    c.key(1.6, STANCE, hips=(0, -30, 0), hips_pos=(0, -2.6, .8), torso=(-4, -14, 0), chest=(-4, -20, 0), head=(6, 58, 0), arm_r=(-38, 0, 18), forearm_r=(118, 0, 0), arm_r_pos=(0, 0, 1.0), arm_l=(80, 0, 6), forearm_l=(20, 0, 0), ease='out_quad')
    ext = dict(STANCE, hips=(-10, 26, 0), hips_pos=(0, -4.0, -3.4), torso=(-10, 14, 0), chest=(-9, 26, 0), head=(20, -58, 0), arm_r=(98, -4, -6), forearm_r=(2, 0, 0), hand_r=(0, 0, 0), arm_r_pos=(-.3, .3, -2.2), arm_l=(-46, 0, -16), forearm_l=(118, 0, 0),
               foot_l=(-2.4, 0, -8.4, 0, 2), foot_r=(2.6, 0, 6.4, -34, 24), knee_r=4, knee_l=6)
    c.key(2.7, ext, ease='out_expo')
    c.hold(2.7, 5.4, dict(chest=(0, 3, 0), arm_r_pos=(0, 0, -.3), hips_pos=(0, 0, -.5)))
    c.key(11, STANCE, hips_pos=(0, -2.0, -1.6), foot_l=(-2.4, 0, -5.6, 0, 4), foot_r=(2.8, 0, 1.6, 0, 30), ease='inout_sine')
    c.lag(forearm_l=.3)
    c.hand('rl', (0, 'fist'))
    c.ev([2.6, 'hit'], [2.6, 'shake:0.2'], [2.4, 'fx:core/step_dust'])
    c.view('r', [(0, *FP_R), (1.5, (7.4, -5.6, -7.5), (10, -9, -1), 20, 'out_quad'), (2.6, (.8, -2.2, -14.5), (6.5, -6.5, -5), 92, 'out_expo'), (5.4, (.6, -2.3, -14.9), (6.3, -6.6, -5), 95, 'out_sine'), (11, *FP_R, 'inout_sine')])
    c.view('l', [(0, *FP_L), (1.5, (-4.6, -4.4, -13), (-9, -10, -5), 40, 'out_quad'), (2.6, (-8.4, -7.6, -8.5), (-12, -13, -2), 20, 'out_expo'), (11, *FP_L, 'inout_sine')])
    c.view_hands('rl', (0, 'fist'))
    punch_cam(c, 2.6, 11, -1.0, 1.6, -.6)
    return c


def combo_2():
    """二撃: 腰を切る左の鉤突き。軌道は外から内へ。"""
    c = tai('combo_2', 11)
    c.key(0, STANCE, hips_pos=(0, -2.0, -1.6), foot_l=(-2.4, 0, -5.6, 0, 4), foot_r=(2.8, 0, 1.6, 0, 30))
    c.key(1.7, STANCE, hips=(-4, 30, 0), hips_pos=(-.4, -3.2, -1.2), torso=(-6, 16, -4), chest=(-6, 24, -6), head=(12, -56, 4), arm_l=(30, 0, -62), forearm_l=(84, 0, 0), arm_l_pos=(0, 0, .8), arm_r=(50, 0, 6), forearm_r=(112, 0, 0),
          foot_l=(-2.8, 0, -5.8, 0, 6), foot_r=(2.8, 0, 2.6, 0, 26), knee_r=10, knee_l=14, ease='out_quad')
    c.key(2.8, STANCE, hips=(-6, -34, 0), hips_pos=(.5, -3.6, -3.0), torso=(-6, -20, 4), chest=(-6, -34, 6), head=(14, 72, -4), arm_l=(86, 22, -48), forearm_l=(76, 0, 0), arm_l_pos=(.8, .2, -1.6), arm_r=(20, 0, 14), forearm_r=(124, 0, 0),
          foot_l=(-2.8, 0, -7.0, -6, -34), foot_r=(3.2, 0, 3.6, 0, 40), knee_r=10, knee_l=-8, ease='out_expo')
    c.hold(2.8, 5.2, dict(chest=(0, -7, 0), torso=(0, -3, 0), arm_l=(0, 5, 0)))
    c.key(11, STANCE, hips_pos=(0, -2.0, -2.0), foot_l=(-2.6, 0, -6.4, 0, 0), foot_r=(3.0, 0, 1.4, 0, 32), ease='inout_sine')
    c.hand('rl', (0, 'fist'))
    c.ev([2.7, 'hit'], [2.7, 'shake:0.22'])
    c.view('l', [(0, *FP_L), (1.6, (-10.5, -3.6, -9), (-13, -8, -3), 70, 'out_quad'), (2.2, (-6, -2.2, -13), (-12, -5, -6), 88, 'in_quad'), (2.8, (1.6, -2.0, -12.5), (-6.5, -4.6, -8), 92, 'out_expo'), (5.2, (2.6, -2.3, -12.2), (-5.6, -5.4, -7.6), 94, 'out_sine'), (11, *FP_L, 'inout_sine')])
    c.view('r', [(0, *FP_R), (1.6, (4.6, -4.4, -12), (9, -10, -4), 40, 'out_quad'), (2.8, (7.8, -7, -9), (12, -13, -2), 20, 'out_expo'), (11, *FP_R, 'inout_sine')])
    c.view_hands('rl', (0, 'fist'))
    punch_cam(c, 2.7, 11, -.6, -2.6, 1.4)
    return c


def combo_3():
    """三撃: 軸足を返す右の回し蹴り。脛を水平に振り抜く。"""
    c = tai('combo_3', 13, mask='full')
    c.key(0, STANCE, hips_pos=(0, -2.0, -2.0), foot_l=(-2.6, 0, -6.4, 0, 0), foot_r=(3.0, 0, 1.4, 0, 32), footw_r=1, leg_r=(20, 0, 20), shin_r=(-60, 0, 0), ankle_r=(0, 0, 0))
    c.key(2.0, STANCE, hips=(0, -26, -6), hips_pos=(-1.0, -2.0, -2.4), torso=(-6, -10, 4), chest=(-6, -14, 4), head=(8, 48, 0), arm_r=(56, 0, 20), forearm_r=(80, 0, 0), arm_l=(40, 0, -30), forearm_l=(80, 0, 0),
          foot_l=(-1.8, 0, -4.6, 0, 40), foot_r=(3.0, 2, 3, -40, 32), footw_r=0, leg_r=(46, 0, 46), shin_r=(-112, 0, 0), ankle_r=(-30, 0, 0), knee_l=10, ease='out_quad')
    ext = dict(STANCE, hips=(6, 66, 34), hips_pos=(-1.8, -.3, -3.6), torso=(4, -20, -13), chest=(2, -24, -11), head=(4, -26, -6), arm_r=(-52, 0, 34), forearm_r=(18, 0, 0), arm_l=(62, 0, -20), forearm_l=(104, 0, 0),
               foot_l=(-1.8, 0, -4.6, 0, 116), footw_r=0, leg_r=(38, 0, 96), shin_r=(-2, 0, 0), ankle_r=(-38, 0, 0), knee_l=0)
    c.key(3.4, ext, ease='out_expo')
    c.hold(3.4, 5.6, dict(hips=(0, 10, 0), leg_r=(6, 0, 3), arm_r=(-8, 0, 4)))
    c.key(8.2, STANCE, hips=(-6, 52, 4), hips_pos=(-.8, -2.6, -3.2), torso=(-10, -10, 0), chest=(-8, -14, 0), head=(16, -28, 0), arm_r=(-10, 0, 26), forearm_r=(60, 0, 0), arm_l=(40, 0, -18), forearm_l=(86, 0, 0), foot_l=(-1.8, 0, -4.6, 0, 70),
          footw_r=0, leg_r=(66, 0, 20), shin_r=(-96, 0, 0), ankle_r=(-10, 0, 0), ease='inout_sine')
    c.key(13, STANCE, hips=(0, 14, 0), hips_pos=(0, -2.4, -3.4), chest=(-6, 4, 0), torso=(-4, 2, 0), head=(9, -18, 0), foot_r=(2.8, 0, -7.2, 0, 4), foot_l=(-2.8, 0, -1.6, 0, 46), footw_r=1, leg_r=(40, 0, 4), shin_r=(-40, 0, 0), ankle_r=(0, 0, 0), ease='inout_sine')
    c.lag(arm_r=.4, forearm_r=.7, head=.2)
    c.hand('rl', (0, 'fist'))
    c.ev([3.3, 'hit'], [3.3, 'shake:0.3'], [2.4, 'sound:taijutsu.whoosh_heavy'])
    c.view('r', [(0, *FP_R), (3.3, (10, -6.5, -9), (14, -12, -3), 80, 'out_expo'), (13, *FP_R, 'inout_sine')])
    c.view('l', [(0, *FP_L), (2, (-4.2, -4.0, -12.5), (-9, -10, -5), 30, 'out_quad'), (3.3, (-3.4, -3.2, -12.5), (-8.5, -9.5, -5.5), 20, 'out_expo'), (13, *FP_L, 'inout_sine')])
    c.view_hands('rl', (0, 'fist'))
    punch_cam(c, 3.3, 13, .6, 2.8, -2.4, -.8)
    return c


def combo_4():
    """締め: 深く沈んでから両掌を突き出す発勁。"""
    c = tai('combo_4', 18, mask='full')
    c.key(0, STANCE, hips=(0, 14, 0), hips_pos=(0, -2.4, -3.4), chest=(-6, 4, 0), torso=(-4, 2, 0), head=(9, -18, 0), foot_r=(2.8, 0, -7.2, 0, 4), foot_l=(-2.8, 0, -1.6, 0, 46))
    c.key(3.4, STANCE, hips=(-14, 34, 0), hips_pos=(-.6, -5.6, -1.6), torso=(-14, 14, 0), chest=(-12, 18, 0), head=(38, -58, 0), arm_r=(-20, 0, 12), forearm_r=(126, 0, 0), hand_r=(50, 0, 0), arm_l=(-14, 0, -12), forearm_l=(122, 0, 0), hand_l=(50, 0, 0),
          foot_r=(2.8, 0, -7.0, 0, 6), foot_l=(-2.8, 0, 2.4, 0, 56), knee_r=16, knee_l=20, arm_r_pos=(0, 0, .8), arm_l_pos=(0, 0, .8), ease='out_cubic')
    c.hold(3.4, 5.0, dict(hips_pos=(0, -.5, .4), chest=(-3, 4, 0)))
    ext = dict(STANCE, hips=(-16, 0, 0), hips_pos=(0, -5.0, -7.2), torso=(-8, 0, 0), chest=(-4, 0, 0), head=(26, 0, 0), arm_r=(92, 0, -14), forearm_r=(4, 0, 0), hand_r=(78, 0, 0), arm_r_pos=(-.6, .3, -1.6), arm_l=(92, 0, 14), forearm_l=(4, 0, 0), hand_l=(78, 0, 0), arm_l_pos=(.6, .3, -1.6),
               foot_r=(2.6, 0, -12.6, 0, 4), foot_l=(-2.8, 0, 4.4, -30, 20), knee_r=8, knee_l=0)
    c.key(6.2, ext, ease='out_expo')
    c.hold(6.2, 10.5, dict(hips_pos=(0, 0, -.7), arm_r_pos=(0, 0, -.3), arm_l_pos=(0, 0, -.3)))
    c.key(18, STANCE, hips_pos=(0, -1.8, -7.6), foot_r=(3.0, 0, -4.2, 0, 30), foot_l=(-2.6, 0, -11.2, 0, 4), ease='inout_cubic')
    c.lag(hand_r=.2, hand_l=.2)
    c.hand('rl', (0, 'fist'), (2, 'cup'), (5.2, 'cup'), (6, 'open', 'out_expo'), (12, 'open'), (18, 'relaxed'))
    c.ev([6.1, 'hit'], [5.2, 'sound:taijutsu.whoosh_heavy'], [6.1, 'shake:0.55'], [6.1, 'fx:core/palm_ring@hand_r'], [5.8, 'fx:core/step_dust'])
    c.view('r', [(0, *FP_R), (3.4, (4.8, -6.2, -8.5), (9, -11.5, -2), -40, 'out_cubic'), (5, (5.0, -6.6, -7.8), (9, -12, -1.4), -40, 'linear'), (6.1, (2.2, -4.0, -13.5), (6, -9.6, -6), 6, 'out_expo'), (10.5, (2.2, -4.0, -14), (6, -9.8, -6.3), 6, 'out_sine'), (18, *FP_R, 'inout_sine')])
    c.view('l', [(0, *FP_L), (3.4, (-4.8, -6.2, -8.5), (-9, -11.5, -2), -40, 'out_cubic'), (5, (-5.0, -6.6, -7.8), (-9, -12, -1.4), -40, 'linear'), (6.1, (-2.2, -4.0, -13.5), (-6, -9.6, -6), 6, 'out_expo'), (10.5, (-2.2, -4.0, -14), (-6, -9.8, -6.3), 6, 'out_sine'), (18, *FP_L, 'inout_sine')])
    c.view_hands('rl', (0, 'fist'), (3, 'cup'), (6, 'open', 'out_expo'), (14, 'open'), (18, 'fist'))
    c.cam(rot=[[0, 0, 0, 0], [3.4, 1.4, 0, 0, 'out_quad'], [6.1, -2.4, 0, 0, 'out_expo'], [18, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [4.8, 0, -1.6, 1.2, 'out_quad'], [6.1, 0, -.6, -2.4, 'out_expo'], [18, 0, 0, 0, 'inout_sine']])
    return c


def air_combo_1():
    """空中一: 体を反らせて溜め、右拳を斜め下へ叩き込む。"""
    c = tai('air_combo_1', 10, True, 'full')
    c.key(0, AIR)
    c.key(1.7, AIR, hips=(16, -20, 0), torso=(12, -10, 0), chest=(14, -20, 0), head=(-16, 44, 0), arm_r=(150, 0, 26), forearm_r=(78, 0, 0), arm_l=(76, 0, -4), forearm_l=(26, 0, 0), leg_r=(-22, 0, 5), shin_r=(-70, 0, 0), leg_l=(-6, 0, -5), shin_l=(-58, 0, 0), ease='out_quad')
    c.key(2.8, AIR, hips=(-34, 22, 0), torso=(-18, 12, 0), chest=(-20, 24, 0), head=(32, -44, 0), arm_r=(82, 0, -6), forearm_r=(2, 0, 0), arm_r_pos=(-.3, 0, -1.8), arm_l=(-50, 0, -20), forearm_l=(96, 0, 0), leg_r=(76, 0, 5), shin_r=(-108, 0, 0), leg_l=(2, 0, -5), shin_l=(-40, 0, 0), ease='out_expo')
    c.hold(2.8, 5.2, dict(hips=(-4, 4, 0), arm_r=(-4, 0, 0)))
    c.key(10, AIR, ease='inout_sine')
    c.hand('rl', (0, 'fist'))
    c.ev([2.7, 'hit'], [2.7, 'shake:0.22'])
    c.view('r', [(0, *FP_R), (1.6, (7.4, 3.2, -8.5), (11, -2.5, -3), 60, 'out_quad'), (2.7, (1.0, -4.4, -13.5), (6.8, -4.4, -4.6), 92, 'out_expo'), (5.2, (.8, -4.9, -13.6), (6.6, -5, -4.6), 94, 'out_sine'), (10, *FP_R, 'inout_sine')])
    c.view('l', [(0, *FP_L), (2.7, (-8.4, -7.6, -8.5), (-12, -13, -2), 20, 'out_expo'), (10, *FP_L, 'inout_sine')])
    c.view_hands('rl', (0, 'fist'))
    punch_cam(c, 2.7, 10, -2.2, 1.2, -.6)
    return c


def air_combo_2():
    """空中二: 一回転して踵を突き込む後ろ回し蹴り。"""
    c = tai('air_combo_2', 12, True, 'full')
    c.key(0, AIR)
    c.key(1.8, AIR, hips=(-6, 70, 0), torso=(-14, 16, 0), chest=(-12, 22, 0), head=(12, 20, 0), arm_r=(56, 0, -4), forearm_r=(104, 0, 0), arm_l=(40, 0, 2), forearm_l=(110, 0, 0), leg_r=(92, 0, 3), shin_r=(-124, 0, 0), leg_l=(20, 0, -3), shin_l=(-74, 0, 0), ease='in_quad')
    c.key(3.4, AIR, hips=(-46, 196, 0), torso=(4, -8, 0), chest=(6, -16, 0), head=(-4, -62, 0), arm_r=(-20, 0, 56), forearm_r=(26, 0, 0), arm_l=(44, 0, -34), forearm_l=(62, 0, 0), leg_r=(-66, 0, 5), shin_r=(-1, 0, 0), ankle_r=(34, 0, 0), leg_l=(66, 0, -5), shin_l=(-104, 0, 0), ease='out_cubic')
    c.hold(3.4, 5.6, dict(hips=(-4, 8, 0), leg_r=(-6, 0, 0)))
    c.key(8, AIR, hips=(-8, 300, 0), leg_r=(40, 0, 8), shin_r=(-84, 0, 0), ankle_r=(0, 0, 0), arm_r=(10, 0, 40), arm_l=(20, 0, -40), ease='inout_sine')
    c.key(12, AIR, hips=(0, 360, 0), ankle_r=(0, 0, 0), ease='out_sine')
    c.lag(arm_r=.4, arm_l=.4)
    c.wrap('hips', 11.95, (0, -360, 0))
    c.hand('rl', (0, 'fist'))
    c.ev([3.2, 'hit'], [3.2, 'shake:0.28'], [1.6, 'sound:taijutsu.whoosh_heavy'])
    c.view('r', [(0, *FP_R), (3.2, (9.6, -5, -9), (14, -10, -4), 90, 'out_expo'), (12, *FP_R, 'inout_sine')])
    c.view('l', [(0, *FP_L), (3.2, (-4.6, -4, -12), (-9.5, -10, -5), 40, 'out_expo'), (12, *FP_L, 'inout_sine')])
    c.view_hands('rl', (0, 'fist'))
    punch_cam(c, 3.2, 12, -.8, -2.8, 2.4)
    return c


def air_combo_3():
    """空中三: 前宙から踵を落とす。伸び切った脚が弧を描く。"""
    c = tai('air_combo_3', 15, True, 'full')
    c.key(0, AIR)
    c.key(2.6, AIR, hips=(-120, 0, 0), hips_pos=(0, 4, 0), torso=(-26, 0, 0), chest=(-24, 0, 0), head=(-18, 0, 0), arm_r=(64, 0, 8), forearm_r=(90, 0, 0), arm_l=(64, 0, -8), forearm_l=(90, 0, 0), leg_r=(96, 0, 4), shin_r=(-118, 0, 0), leg_l=(100, 0, -4), shin_l=(-124, 0, 0), ease='in_quad')
    c.key(4.6, AIR, hips=(-262, 0, 0), hips_pos=(0, 5, 0), torso=(-10, 0, 0), chest=(-8, 0, 0), head=(6, 0, 0), arm_r=(10, 0, 60), forearm_r=(26, 0, 0), arm_l=(10, 0, -60), forearm_l=(26, 0, 0), leg_r=(66, 0, 4), shin_r=(-4, 0, 0), ankle_r=(24, 0, 0), leg_l=(84, 0, -5), shin_l=(-116, 0, 0), ease='linear')
    c.key(6.0, AIR, hips=(-352, 0, 0), hips_pos=(0, 1, 0), torso=(-28, 0, 0), chest=(-26, 0, 0), head=(28, 0, 0), arm_r=(-58, 0, 52), forearm_r=(10, 0, 0), arm_l=(-58, 0, -52), forearm_l=(10, 0, 0), leg_r=(62, 0, 3), shin_r=(-1, 0, 0), ankle_r=(30, 0, 0), leg_l=(-20, 0, -5), shin_l=(-86, 0, 0), ease='out_quad')
    c.hold(6.0, 9, dict(hips=(-6, 0, 0), leg_r=(-14, 0, 0), arm_r=(-6, 0, 4), arm_l=(-6, 0, -4)))
    c.key(15, AIR, hips=(-360, 0, 0), ankle_r=(0, 0, 0), ease='inout_sine')
    c.lag(arm_r=.5, arm_l=.5)
    c.wrap('hips', 14.95, (360, 0, 0))
    c.hand('rl', (0, 'fist'), (5, 'spread'), (12, 'fist'))
    c.ev([5.8, 'hit'], [5.8, 'shake:0.5'], [4.4, 'sound:taijutsu.whoosh_heavy'])
    c.view('r', [(0, *FP_R), (2.6, (3.6, -3.6, -11), (8, -9.6, -4), 40, 'out_quad'), (5.8, (10, -4, -10), (15, -9, -5), 90, 'out_expo'), (15, *FP_R, 'inout_sine')])
    c.view('l', [(0, *FP_L), (2.6, (-3.6, -3.6, -11), (-8, -9.6, -4), 40, 'out_quad'), (5.8, (-10, -4, -10), (-15, -9, -5), 90, 'out_expo'), (15, *FP_L, 'inout_sine')])
    c.view_hands('rl', (0, 'fist'), (5, 'spread'), (12, 'fist'))
    c.cam(rot=[[0, 0, 0, 0], [3, 2.4, 0, 0, 'out_quad'], [5.8, -3, 0, 0, 'out_expo'], [15, 0, 0, 0, 'inout_sine']])
    return c


def kick_launch():
    """打ち上げ蹴り。沈み込みから真上へ踵を突き上げる。"""
    c = tai('kick_launch', 15, mask='full')
    c.key(0, STANCE, footw_r=1, leg_r=(20, 0, 4), shin_r=(-40, 0, 0), ankle_r=(0, 0, 0))
    c.key(2.6, STANCE, hips=(-20, -10, 0), hips_pos=(0, -6.2, .6), torso=(-18, -4, 0), chest=(-16, -4, 0), head=(46, 18, 0), arm_r=(-30, 0, 18), forearm_r=(50, 0, 0), arm_l=(44, 0, -10), forearm_l=(60, 0, 0), knee_r=18, knee_l=14, footw_r=1, leg_r=(20, 0, 4), shin_r=(-90, 0, 0), foot_r=(3, 0, 5, -20, 28), ease='out_cubic')
    c.key(4.4, STANCE, hips=(46, 10, 0), hips_pos=(0, 1.0, -2.6), torso=(16, 4, 0), chest=(14, 6, 0), head=(-10, -14, 0), arm_r=(-22, 0, 62), forearm_r=(12, 0, 0), arm_l=(-30, 0, -56), forearm_l=(12, 0, 0), foot_l=(-1.6, 0, -2.6, -14, 30), footw_r=0, leg_r=(122, 0, -4), shin_r=(-2, 0, 0), ankle_r=(20, 0, 0), knee_l=0, ease='out_expo')
    c.hold(4.4, 7.4, dict(hips=(4, 0, 0), leg_r=(4, 0, 0), arm_r=(-4, 0, 6), arm_l=(-4, 0, -6), hips_pos=(0, .3, 0)))
    c.key(10.2, STANCE, hips=(-4, 6, 0), hips_pos=(0, -1.6, -2.6), torso=(-8, 0, 0), chest=(-8, 0, 0), head=(14, -2, 0), foot_l=(-1.8, 0, -2.6, 0, 26), footw_r=0, leg_r=(78, 0, 0), shin_r=(-84, 0, 0), ankle_r=(0, 0, 0), arm_r=(10, 0, 30), arm_l=(20, 0, -26), ease='inout_sine')
    c.key(15, STANCE, hips=(0, 10, 0), hips_pos=(0, -2.2, -3.6), chest=(-6, 2, 0), torso=(-4, 2, 0), head=(9, -12, 0), foot_r=(2.8, 0, -7.2, 0, 4), foot_l=(-2.4, 0, -1.4, 0, 36), footw_r=1, leg_r=(40, 0, 0), shin_r=(-40, 0, 0), ankle_r=(0, 0, 0), ease='inout_sine')
    c.lag(arm_r=.5, arm_l=.5, head=.3)
    c.hand('rl', (0, 'fist'))
    c.ev([4.2, 'hit'], [4.2, 'shake:0.4'], [2.8, 'sound:taijutsu.whoosh_heavy'], [2.9, 'fx:core/step_dust'])
    c.view('r', [(0, *FP_R), (4.2, (9.6, -6, -9.5), (14, -11, -4), 90, 'out_expo'), (15, *FP_R, 'inout_sine')])
    c.view('l', [(0, *FP_L), (4.2, (-9.6, -6, -9.5), (-14, -11, -4), 90, 'out_expo'), (15, *FP_L, 'inout_sine')])
    c.view_hands('rl', (0, 'fist'))
    c.cam(rot=[[0, 0, 0, 0], [2.6, -2, 0, 0, 'out_quad'], [4.2, 3, 0, .6, 'out_expo'], [15, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [2.6, 0, -2, 0, 'out_quad'], [4.2, 0, .8, 0, 'out_expo'], [15, 0, 0, 0, 'inout_sine']])
    return c


# ---- 剣 ----------------------------------------------------------------------------------------
# 刀は item_r に付き、手の -Z（親指側）へ伸びる。腕を前へ出して hand_r.x≈-60 で切っ先が前上がりになる。
KATANA = dict(STANCE, hips=(0, -22, 0), chest=(-6, -10, 0), head=(9, 38, 0), arm_r=(34, 0, 10), forearm_r=(62, 0, 0), hand_r=(-58, 0, 0), arm_l=(20, 0, -16), forearm_l=(52, 0, 0), hand_l=(0, 0, 0))


FP_K = ((5.0, -5.2, -11.5), (9.6, -11.8, -4), 10)      # 一人称で刀を持つ定位置


def sword_1():
    """一の太刀: 右肩から左腰へ袈裟に斬り下ろす。"""
    c = tai('sword_1', 12)
    c.key(0, KATANA)
    c.key(2.2, KATANA, hips=(4, -34, 0), hips_pos=(0, -1.4, .8), torso=(6, -14, -4), chest=(8, -26, -6), head=(-4, 70, 4), arm_r=(158, 0, 34), forearm_r=(70, 0, 0), hand_r=(10, 0, 0), arm_l=(78, 0, 0), forearm_l=(40, 0, 0), ease='out_cubic')
    c.key(2.9, KATANA, hips=(-6, 0, 0), hips_pos=(0, -3.4, -2), torso=(-8, 4, 2), chest=(-8, 6, 2), head=(16, -8, 0), arm_r=(110, 0, 4), forearm_r=(12, 0, 0), hand_r=(-24, 0, 0), arm_l=(20, 0, -30), forearm_l=(50, 0, 0), foot_l=(-2.6, 1.0, -6.4, 10, 2), foot_r=(2.8, 0, 5, -16, 28), ease='in_quad')
    c.key(3.8, KATANA, hips=(-14, 28, 0), hips_pos=(0, -5.0, -3.6), torso=(-16, 16, 4), chest=(-16, 26, 6), head=(38, -62, -6), arm_r=(50, 0, -42), forearm_r=(8, 0, 0), hand_r=(-22, 0, 0), arm_l=(-40, 0, -46), forearm_l=(30, 0, 0), arm_r_pos=(-.6, 0, -1.2),
          foot_l=(-2.6, 0, -8.6, 0, 2), foot_r=(2.8, 0, 6.6, -34, 26), ease='out_expo')
    c.hold(3.8, 7, dict(chest=(-1, 5, 0), arm_r=(-3, 0, -4), hand_r=(4, 0, 0)))
    c.key(12, KATANA, hips=(0, 10, 0), chest=(-8, 14, 0), head=(12, -22, 0), hips_pos=(0, -2.6, -2.4), arm_r=(36, 0, -28), forearm_r=(34, 0, 0), hand_r=(-70, 0, 0), foot_l=(-2.6, 0, -7, 0, 4), foot_r=(2.8, 0, 2.4, -6, 28), ease='inout_sine')
    c.lag(arm_l=.4, forearm_l=.6)
    c.hand('r', (0, 'grip_rod')).hand('l', (0, 'chop'))
    c.ev([3.0, 'hit'], [2.4, 'sound:sword.swing'], [3, 'shake:0.2'])
    c.view('r', [(0, *FP_K), (2.1, (6.6, 1.8, -8.5), (11, -4, -2.5), -30, 'out_cubic'), (2.8, (3.4, .2, -13), (9, -5.4, -6), 30, 'in_quad'), (3.7, (-4.0, -4.8, -12), (4, -9, -6), 112, 'out_expo'), (7, (-4.8, -5.2, -11.6), (3.2, -9.4, -5.6), 118, 'out_sine'), (12, (-2.6, -5.6, -11.6), (4.6, -11, -5), 84, 'inout_sine')])
    c.view_hands('r', (0, 'grip_rod'))
    punch_cam(c, 3.1, 12, -1.8, 1.8, -1.4, -.6)
    return c


def sword_2():
    """二の太刀: 左腰から右肩へ斬り上げる。"""
    c = tai('sword_2', 12)
    a = dict(KATANA, hips=(0, 10, 0), chest=(-8, 14, 0), head=(12, -22, 0), hips_pos=(0, -2.6, -2.4), arm_r=(36, 0, -28), forearm_r=(34, 0, 0), hand_r=(-70, 0, 0), foot_l=(-2.6, 0, -7, 0, 4), foot_r=(2.8, 0, 2.4, -6, 28))
    c.key(0, a)
    c.key(1.8, a, hips=(-10, 34, 0), hips_pos=(-.6, -4.6, -2.0), torso=(-14, 16, 4), chest=(-14, 28, 6), head=(34, -66, -6), arm_r=(30, 0, -50), forearm_r=(58, 0, 0), hand_r=(-88, 0, 0), arm_l=(-10, 0, -34), forearm_l=(70, 0, 0), ease='out_cubic')
    c.key(2.4, a, hips=(-4, 4, 0), hips_pos=(0, -3.4, -3.4), torso=(-4, 0, 0), chest=(-4, 0, 0), head=(12, -4, 0), arm_r=(86, 0, -4), forearm_r=(6, 0, 0), hand_r=(-64, 0, 0), arm_l=(10, 0, -40), forearm_l=(30, 0, 0), ease='in_quad')
    c.key(3.3, a, hips=(8, -32, 0), hips_pos=(.6, -1.6, -4.0), torso=(8, -16, -5), chest=(12, -28, -8), head=(-10, 74, 6), arm_r=(114, 0, 56), forearm_r=(4, 0, 0), hand_r=(-80, 0, 0), arm_l=(-46, 0, -36), forearm_l=(20, 0, 0), foot_l=(-2.8, 0, -8.4, 0, 10), foot_r=(3.2, 0, 3.6, -30, 40), knee_r=6, knee_l=4, ease='out_expo')
    c.hold(3.3, 6.4, dict(chest=(1, -5, 0), arm_r=(4, 0, 4)))
    c.key(12, a, hips=(0, -26, 0), hips_pos=(0, -2.4, -3.4), chest=(-4, -18, 0), torso=(-4, -6, 0), head=(9, 50, 0), arm_r=(60, 0, 40), forearm_r=(50, 0, 0), hand_r=(-50, 0, 0), arm_l=(24, 0, -16), forearm_l=(60, 0, 0), foot_l=(-2.6, 0, -8, 0, 6), foot_r=(3.2, 0, 1.4, 0, 32), ease='inout_sine')
    c.lag(arm_l=.4)
    c.hand('r', (0, 'grip_rod')).hand('l', (0, 'chop'))
    c.ev([2.6, 'hit'], [1.9, 'sound:sword.swing'], [2.6, 'shake:0.2'])
    c.view('r', [(0, (-2.6, -5.6, -11.6), (4.6, -11, -5), 84), (1.7, (-5.2, -6.2, -10.5), (2.4, -10.5, -5), 128, 'out_cubic'), (2.4, (.4, -3, -13), (6.8, -8.6, -5.8), 60, 'in_quad'), (3.2, (7.4, .8, -11), (11.5, -6, -5), -52, 'out_expo'), (6.4, (7.9, 1.1, -10.7), (12, -6, -5), -58, 'out_sine'), (12, (6.6, -4.2, -11), (11, -10.5, -4), -14, 'inout_sine')])
    c.view_hands('r', (0, 'grip_rod'))
    punch_cam(c, 2.7, 12, 1.8, -2, 1.4, -.6)
    return c


def sword_3():
    """三の太刀: 体を一回転させる横薙ぎ。低く回り、刃は胸の高さを通る。"""
    c = tai('sword_3', 15, mask='full')
    a = dict(KATANA, hips=(0, -26, 0), hips_pos=(0, -2.4, -3.4), chest=(-4, -18, 0), torso=(-4, -6, 0), head=(9, 50, 0), arm_r=(60, 0, 40), forearm_r=(50, 0, 0), hand_r=(-50, 0, 0), arm_l=(24, 0, -16), forearm_l=(60, 0, 0), foot_l=(-2.6, 0, -8, 0, 6), foot_r=(3.2, 0, 1.4, 0, 32), footw_r=1, footw_l=1, leg_r=(30, 0, 6), shin_r=(-60, 0, 0), leg_l=(40, 0, -6), shin_l=(-50, 0, 0))
    c.key(0, a)
    c.key(2.2, a, hips=(-8, -52, 0), hips_pos=(0, -4.6, -2.8), torso=(-8, -16, 0), chest=(-6, -30, 0), head=(16, 96, 0), arm_r=(56, 0, 70), forearm_r=(44, 0, 0), hand_r=(-60, 0, 0), arm_l=(70, 0, 8), forearm_l=(60, 0, 0), knee_r=16, knee_l=10, ease='out_cubic')
    c.key(3.6, a, hips=(-14, 150, 0), hips_pos=(0, -4.4, -4.2), torso=(-6, 10, 0), chest=(-4, 12, 0), head=(14, -20, 0), arm_r=(84, 0, 64), forearm_r=(6, 0, 0), hand_r=(-86, 0, 0), arm_l=(-30, 0, -60), forearm_l=(20, 0, 0), footw_r=0, footw_l=0, leg_r=(34, 0, 14), shin_r=(-52, 0, 0), leg_l=(52, 0, -14), shin_l=(-78, 0, 0), ease='in_quad')
    c.key(5.0, a, hips=(-14, 372, 0), hips_pos=(0, -5.0, -5.4), torso=(-10, 16, 0), chest=(-8, 24, 0), head=(26, -50, 0), arm_r=(84, 0, 20), forearm_r=(4, 0, 0), hand_r=(-86, 0, 0), arm_l=(-36, 0, -58), forearm_l=(20, 0, 0),
          foot_r=(4.6, 0, -1.6, -8, 30), foot_l=(-3.6, 0, -9.6, 0, 4), knee_r=18, knee_l=12, ease='out_cubic')
    c.hold(5.0, 8.2, dict(chest=(0, 8, 0), arm_r=(0, 0, -14)))
    c.key(15, KATANA, hips=(0, 338, 0), hips_pos=(0, -1.8, -5.6), foot_r=(3.4, 0, -2.2, 0, 30), foot_l=(-2.6, 0, -9.2, 0, 4), footw_r=1, footw_l=1, leg_r=(30, 0, 6), shin_r=(-60, 0, 0), leg_l=(40, 0, -6), shin_l=(-50, 0, 0), ease='inout_sine')
    c.lag(arm_l=.5)
    c.wrap('hips', 14.95, (0, -360, 0))
    c.hand('r', (0, 'grip_rod')).hand('l', (0, 'chop'))
    c.ev([4.2, 'hit'], [2.6, 'sound:sword.swing_heavy'], [4.2, 'shake:0.3'])
    c.view('r', [(0, (6.6, -4.2, -11), (11, -10.5, -4), -14), (2.1, (9.4, -2.6, -9.6), (14, -7.5, -4), -78, 'out_cubic'), (3.5, (5.0, -2.8, -13), (11, -7.4, -6), 10, 'in_quad'), (4.8, (-4.6, -3.6, -12), (4.2, -7.4, -7), 96, 'out_expo'), (8.2, (-5.8, -4, -11.4), (3, -7.9, -6.4), 102, 'out_sine'), (15, *FP_K, 'inout_sine')])
    c.view_hands('r', (0, 'grip_rod'))
    punch_cam(c, 4.3, 15, -.6, 2.8, -2.2, -.8)
    return c


def sword_4():
    """終の太刀: 跳び上がり、両手で真っ向から斬り落とす。刃は地をかすめて止まる。"""
    c = tai('sword_4', 20, mask='full')
    a = dict(KATANA, footw_r=1, footw_l=1, leg_r=(30, 0, 6), shin_r=(-60, 0, 0), leg_l=(40, 0, -6), shin_l=(-50, 0, 0), reach_l=(1, 17, -8), reachw_l=0, elbow_l=0)
    c.key(0, a)
    c.key(2.4, a, hips=(-16, 0, 0), hips_pos=(0, -5.8, 0), torso=(-14, 0, 0), chest=(-12, 0, 0), head=(42, 0, 0), arm_r=(36, 0, -12), forearm_r=(60, 0, 0), hand_r=(-60, 0, 0), reachw_l=1, reach_l=(3, 15.5, -7.0), foot_r=(3, 0, 3, -10, 24), foot_l=(-2.8, 0, -3.4, 0, 8), knee_r=18, knee_l=16, ease='out_cubic')
    c.key(5.0, a, hips=(18, 0, 0), hips_pos=(0, 6.4, -2), torso=(14, 0, 0), chest=(18, 0, 0), head=(-14, 0, 0), arm_r=(172, 0, -10), forearm_r=(56, 0, 0), hand_r=(24, 0, 0), reachw_l=1, reach_l=(3.0, 31.5, -1.0), elbow_l=0, footw_r=0, footw_l=0, leg_r=(-30, 0, 6), shin_r=(-88, 0, 0), leg_l=(18, 0, -6), shin_l=(-94, 0, 0), ease='out_quad')
    c.hold(5.0, 6.4, dict(chest=(3, 0, 0), hips_pos=(0, .5, 0)))
    c.key(8.0, a, hips=(-26, 0, 0), hips_pos=(0, -6.8, -4.8), torso=(-24, 0, 0), chest=(-20, 0, 0), head=(52, 0, 0), arm_r=(92, 0, -18), forearm_r=(10, 0, 0), hand_r=(-50, 0, 0), reachw_l=1, reach_l=(1.6, 21.8, -7.4), footw_r=1, footw_l=1, foot_r=(3.6, 0, 1.8, -34, 20), foot_l=(-3.0, 0, -10.2, 0, 8), knee_r=24, knee_l=16, ease='in_cubic')
    c.hold(8.0, 12.2, dict(hips_pos=(0, .5, 0), chest=(2, 0, 0), hand_r=(4, 0, 0)))
    c.key(20, KATANA, hips_pos=(0, -1.8, -5.4), foot_r=(3.4, 0, -1.6, 0, 30), foot_l=(-2.8, 0, -9.0, 0, 4), footw_r=1, footw_l=1, leg_r=(30, 0, 6), shin_r=(-60, 0, 0), leg_l=(40, 0, -6), shin_l=(-50, 0, 0), reachw_l=0, reach_l=(0, 17, -7), elbow_l=0, ease='inout_cubic')
    c.hand('r', (0, 'grip_rod')).hand('l', (0, 'chop'), (2, 'grip_rod'), (14, 'grip_rod'), (17, 'chop'))
    c.ev([7.8, 'hit'], [6.2, 'sound:sword.swing_heavy'], [7.9, 'shake:0.6'], [7.9, 'fx:core/land_dust'])
    c.view('r', [(0, *FP_K), (2.4, (2.6, -5, -11.5), (7, -11.5, -4.4), 14, 'out_cubic'), (5, (2.0, 4.6, -9.5), (6.4, -2.6, -3.2), 6, 'out_quad'), (6.4, (2.0, 4.9, -9.2), (6.4, -2.4, -3), 6, 'out_sine'), (7.0, (1.7, 1.4, -13), (6.4, -4.8, -6.4), 6, 'in_quad'), (7.8, (1.4, -6.2, -13), (6.2, -7.6, -4.5), 4, 'out_quad'), (12.2, (1.4, -6.0, -13), (6.2, -7.6, -4.5), 4, 'out_sine'), (20, *FP_K, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (2.4, (1.0, -6.4, -10.6), (-6, -11.5, -4), 10, 'out_cubic'), (5, (.9, 3.2, -8.8), (-5.4, -3.4, -3), 6, 'out_quad'), (6.4, (.9, 3.5, -8.5), (-5.4, -3.2, -2.8), 6, 'out_sine'), (7.0, (.8, .1, -12), (-5.6, -5.6, -5.6), 6, 'in_quad'), (7.8, (.5, -7.0, -11.6), (-6, -8.4, -4), 4, 'out_quad'), (12.2, (.5, -6.8, -11.6), (-6, -8.4, -4), 4, 'out_sine'), (17, *FP_OFF_L, 'inout_sine')])
    c.view_hands('rl', (0, 'grip_rod'))
    c.cam(rot=[[0, 0, 0, 0], [5, 2.6, 0, 0, 'out_quad'], [7.9, -3, 0, 0, 'out_expo'], [20, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [2.4, 0, -1.6, 0, 'out_quad'], [5, 0, 1.6, 0, 'out_quad'], [7.9, 0, -2, -1, 'out_expo'], [20, 0, 0, 0, 'inout_sine']])
    return c


# ---- 投擲 --------------------------------------------------------------------------------------

def throw_kunai():
    """クナイ投げ: 耳の横へ引き、肘から先を鞭のように振る。"""
    c = tai('throw_kunai', 9)
    c.key(0, STANCE)
    c.key(1.8, STANCE, hips=(4, -34, 0), hips_pos=(0, -1.8, 1.0), torso=(4, -12, 0), chest=(6, -24, 0), head=(-4, 66, 0), arm_r=(118, 0, 48), forearm_r=(118, 0, 0), hand_r=(28, 0, 0), arm_l=(88, 0, 4), forearm_l=(8, 0, 0), ease='out_quad')
    c.key(3.0, STANCE, hips=(-8, 18, 0), hips_pos=(0, -3.2, -2.2), torso=(-10, 12, 0), chest=(-14, 26, 4), head=(22, -52, -4), arm_r=(84, 0, -8), forearm_r=(4, 0, 0), hand_r=(-34, 0, 0), arm_r_pos=(-.3, 0, -1.4), arm_l=(-34, 0, -22), forearm_l=(70, 0, 0), foot_l=(-2.6, 0, -6.4, 0, 2), foot_r=(2.8, 0, 4.4, -26, 28), ease='out_expo')
    c.hold(3.0, 5, dict(arm_r=(-10, 0, -6), chest=(0, 4, 0)))
    c.key(9, STANCE, hips_pos=(0, -1.8, -1), foot_l=(-2.6, 0, -4.8, 0, 4), foot_r=(2.8, 0, 2.6, 0, 30), ease='inout_sine')
    c.lag(hand_r=.3, arm_l=.3)
    c.hand('r', (0, 'grip_rod'), (2.6, 'grip_rod'), (2.9, 'point', 'step'), (9, 'relaxed')).hand('l', (0, 'chop'), (3, 'fist'), (9, 'relaxed'))
    c.ev([2.7, 'release'])
    c.view('r', [(0, *FP_R), (1.7, (7.6, 1.6, -8), (11.5, -4, -2.5), 20, 'out_quad'), (2.7, (1.4, -2.0, -14), (7.2, -6, -5.4), 60, 'out_expo'), (5, (.4, -3.4, -13.6), (6.6, -7, -5), 80, 'out_sine'), (9, *FP_OFF_R, 'inout_sine')])
    c.view_hands('r', (0, 'grip_rod'), (2.6, 'grip_rod'), (2.8, 'point', 'step'), (9, 'relaxed'))
    punch_cam(c, 2.7, 9, -1, 1.4, -.8, -.5)
    return c


def throw_shuriken():
    """手裏剣投げ: 腰だめから手の甲を返して横へ払う。"""
    c = tai('throw_shuriken', 9)
    c.key(0, STANCE)
    c.key(1.7, STANCE, hips=(-6, 30, 0), hips_pos=(-.4, -3.0, .4), torso=(-8, 14, 0), chest=(-8, 28, 0), head=(16, -62, 0), arm_r=(62, 0, -52), forearm_r=(100, 0, 0), hand_r=(20, 0, -20), arm_l=(30, 0, -20), forearm_l=(90, 0, 0), ease='out_quad')
    c.key(2.9, STANCE, hips=(-4, -26, 0), hips_pos=(.4, -3.4, -1.8), torso=(-4, -12, 0), chest=(-4, -24, 0), head=(12, 56, 0), arm_r=(82, 0, 52), forearm_r=(4, 0, 0), hand_r=(-10, 0, 26), arm_l=(-30, 0, -28), forearm_l=(60, 0, 0), foot_l=(-2.6, 0, -6.0, 0, 6), foot_r=(3, 0, 4.2, -14, 36), ease='out_expo')
    c.hold(2.9, 5, dict(arm_r=(0, 0, 9), chest=(0, -4, 0)))
    c.key(9, STANCE, hips_pos=(0, -1.8, -1), foot_l=(-2.6, 0, -4.8, 0, 4), foot_r=(2.8, 0, 2.6, 0, 30), ease='inout_sine')
    c.lag(hand_r=.3)
    c.hand('r', (0, 'pinch'), (2.4, 'pinch'), (2.8, 'open', 'step'), (9, 'relaxed')).hand('l', (0, 'fist'), (9, 'relaxed'))
    c.ev([2.6, 'release'])
    c.view('r', [(0, *FP_R), (1.6, (-3.4, -3.4, -10), (5, -7, -5.4), 92, 'out_quad'), (2.6, (5.4, -2.8, -13), (9.6, -8, -5.5), 84, 'out_expo'), (5, (6.8, -3.2, -12.4), (10.6, -8.6, -5), 84, 'out_sine'), (9, *FP_OFF_R, 'inout_sine')])
    c.view_hands('r', (0, 'pinch'), (2.4, 'pinch'), (2.7, 'open', 'step'), (9, 'relaxed'))
    punch_cam(c, 2.6, 9, -.4, -1.8, 1, -.4)
    return c


def throw_big():
    """大型の投擲: 風車のように体を一回転させ、両足を浮かせて放つ。"""
    c = tai('throw_big', 20, mask='full')
    a = dict(STANCE, footw_r=1, footw_l=1, leg_r=(30, 0, 8), shin_r=(-60, 0, 0), leg_l=(30, 0, -8), shin_l=(-60, 0, 0))
    c.key(0, a)
    c.key(4, a, hips=(-4, -70, 0), hips_pos=(.4, -5.0, 1.2), torso=(-8, -20, 0), chest=(-6, -34, 0), head=(16, 96, 0), arm_r=(24, 0, 88), forearm_r=(10, 0, 0), hand_r=(0, 0, 20), arm_l=(84, 0, 30), forearm_l=(40, 0, 0), foot_r=(3.6, 0, 4.4, 0, 60), foot_l=(-2.8, 0, -3.4, 0, 0), knee_r=16, knee_l=10, ease='out_cubic')
    c.hold(4, 5.4, dict(hips=(0, -6, 0), arm_r=(-6, 0, 4)))
    c.key(7.6, a, hips=(-8, 170, 0), hips_pos=(0, -1.0, -2), torso=(-4, 0, 0), chest=(-2, -12, 0), head=(8, 10, 0), arm_r=(60, 0, 78), forearm_r=(4, 0, 0), hand_r=(0, 0, 10), arm_l=(20, 0, -70), forearm_l=(10, 0, 0), footw_r=0, footw_l=0, leg_r=(20, 0, 16), shin_r=(-46, 0, 0), leg_l=(44, 0, -14), shin_l=(-60, 0, 0), ease='in_quad')
    c.key(9.6, a, hips=(-18, 372, 0), hips_pos=(0, -3.8, -5.4), torso=(-14, 14, 0), chest=(-14, 28, 0), head=(36, -50, 0), arm_r=(88, 0, 4), forearm_r=(2, 0, 0), hand_r=(-20, 0, 0), arm_r_pos=(-.2, 0, -1.6), arm_l=(-52, 0, -40), forearm_l=(24, 0, 0), foot_l=(-3.0, 0, -9.4, 0, 6), foot_r=(3.2, 1.6, 4.6, -56, 20), knee_r=4, knee_l=10, ease='out_cubic')
    c.hold(9.6, 13, dict(arm_r=(-6, 0, -8), chest=(-2, 5, 0), hips_pos=(0, -.3, -.4)))
    c.key(20, a, hips=(0, 344, 0), hips_pos=(0, -1.9, -5.4), foot_l=(-2.6, 0, -9.0, 0, 4), foot_r=(3.0, 0, -2.0, 0, 30), ease='inout_cubic')
    c.lag(arm_l=.5, head=.2)
    c.wrap('hips', 19.95, (0, -360, 0))
    c.hand('r', (0, 'grip_rod'), (8.4, 'grip_rod'), (8.8, 'spread', 'step'), (20, 'relaxed')).hand('l', (0, 'open'), (20, 'relaxed'))
    c.ev([8.6, 'release'], [6.4, 'sound:taijutsu.whoosh_heavy'], [8.6, 'shake:0.3'], [8.8, 'fx:core/step_dust'])
    c.view('r', [(0, *FP_R), (4, (10.4, -3.6, -9), (15, -8, -4), -70, 'out_cubic'), (6.8, (10, -3, -10), (15, -7, -5), -50, 'in_quad'), (8.6, (1.4, -2.2, -14.2), (7.2, -6.6, -5.5), 70, 'out_expo'), (13, (.2, -3.6, -13.8), (6.4, -7.6, -5), 86, 'out_sine'), (20, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_L), (4, (-2.4, -3.8, -12.5), (-8.6, -9, -5.5), 60, 'out_cubic'), (8.6, (-9.6, -7, -8.5), (-14, -12, -3), 60, 'out_expo'), (20, *FP_OFF_L, 'inout_sine')])
    c.view_hands('r', (0, 'grip_rod'), (8.4, 'grip_rod'), (8.8, 'spread', 'step'), (20, 'relaxed')).view_hands('l', (0, 'open'))
    c.cam(rot=[[0, 0, 0, 0], [4.6, .6, 2.8, 1, 'out_quad'], [8.6, -1.2, -2.6, -1.6, 'out_expo'], [20, 0, 0, 0, 'inout_sine']])
    return c


ALL = [combo_1, combo_2, combo_3, combo_4, air_combo_1, air_combo_2, air_combo_3, kick_launch, sword_1, sword_2, sword_3, sword_4, throw_kunai, throw_shuriken, throw_big]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    return out
