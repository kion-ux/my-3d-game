"""体術・剣・投擲の動き（FORMATS §3 の「体術」一式）。

どれも「溜め → 1tickの走り → 伸び切りの保持 → 戻り」で組む。hit イベントの時刻が当たりの瞬間。
"""
from ..anim import Clip
from .poses import *


def tai(name, L, air=False, mask='auto', fade=(.8, 3)):
    c = Clip('player/' + name, L, mask=mask, fade=fade, air=air)
    c.ev([0, 'sound:taijutsu.whoosh_light'])
    return c


def punch_cam(c, t, L, x=-1.4, y=0.0, z=0.0, push=-1.2):
    """一人称カメラ: 当たりで軽く押し込み、ゆっくり戻る"""
    c.cam(rot=[[0, 0, 0, 0], [t * .6, -x * .5, -y * .5, -z * .5, 'out_quad'], [t, x, y, z, 'out_expo'], [L, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, 0, 0], [t, 0, 0, push, 'out_expo'], [L, 0, 0, 0, 'inout_sine']])










# ---- 剣 ----------------------------------------------------------------------------------------
# 刀は item_r に付き、手の -Z（親指側）へ伸びる。腕を前へ出して hand_r.x≈-60 で切っ先が前上がりになる。
KATANA = dict(STANCE, hips=(0, -22, 0), chest=(-6, -10, 0), head=(9, 38, 0), arm_r=(34, 0, 10), forearm_r=(62, 0, 0), hand_r=(-58, 0, 0), arm_l=(20, 0, -16), forearm_l=(52, 0, 0), hand_l=(0, 0, 0))


FP_K = ((5.0, -5.2, -11.5), (9.6, -11.8, -4), 10)      # 一人称で刀を持つ定位置


def throw_kunai():
    """クナイ投げ: 耳の横へ引き、肘から先を鞭のように振る。"""
    c = tai('throw_kunai', 9)
    c.key(0, STANCE)
    c.key(1.8, STANCE, hips=(4, -34, 0), hips_pos=(0, -1.8, 1.0), torso=(4, -12, 0), chest=(6, -24, 0), head=(-4, 66, 0), arm_r=(118, 0, 48), forearm_r=(118, 0, 0), hand_r=(28, 0, 0), arm_l=(88, 0, 4), forearm_l=(8, 0, 0), ease='out_quad')
    c.key(3.0, STANCE, hips=(-8, 18, 0), hips_pos=(0, -3.2, -2.2), torso=(-10, 12, 0), chest=(-14, 26, 4), head=(22, -52, -4), arm_r=(84, 0, -8), forearm_r=(4, 0, 0), hand_r=(-34, 0, 0), arm_r_pos=(-.3, 0, -1.4), arm_l=(-34, 0, -22), forearm_l=(70, 0, 0), foot_l=(-2.6, 0, -6.4, 0, 2), foot_r=(2.8, 0, 4.4, -26, 28), ease='out_expo')
    c.hold(3.0, 5, dict(arm_r=(-10, 0, -6), chest=(0, 4, 0)))
    c.key(9, STANCE, hips_pos=(0, -1.8, -1), foot_l=(-2.6, 0, -4.8, 0, 4), foot_r=(2.8, 0, 2.6, 0, 30), ease='inout_sine')
    c.lag(hand_r=.3, arm_l=.3)
    c.ev([2.7, 'release'])
    c.view('r', [(0, *FP_R), (1.7, (7.6, 1.6, -8), (11.5, -4, -2.5), 20, 'out_quad'), (2.7, (1.4, -2.0, -14), (7.2, -6, -5.4), 60, 'out_expo'), (5, (.4, -3.4, -13.6), (6.6, -7, -5), 80, 'out_sine'), (9, *FP_OFF_R, 'inout_sine')])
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
    c.ev([2.6, 'release'])
    c.view('r', [(0, *FP_R), (1.6, (-3.4, -3.4, -10), (5, -7, -5.4), 92, 'out_quad'), (2.6, (5.4, -2.8, -13), (9.6, -8, -5.5), 84, 'out_expo'), (5, (6.8, -3.2, -12.4), (10.6, -8.6, -5), 84, 'out_sine'), (9, *FP_OFF_R, 'inout_sine')])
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
    c.ev([8.6, 'release'], [6.4, 'sound:taijutsu.whoosh_heavy'], [8.6, 'shake:0.3'], [8.8, 'fx:core/step_dust@root'])
    c.view('r', [(0, *FP_R), (4, (10.4, -3.6, -9), (15, -8, -4), -70, 'out_cubic'), (6.8, (10, -3, -10), (15, -7, -5), -50, 'in_quad'), (8.6, (1.4, -2.2, -14.2), (7.2, -6.6, -5.5), 70, 'out_expo'), (13, (.2, -3.6, -13.8), (6.4, -7.6, -5), 86, 'out_sine'), (20, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_L), (4, (-2.4, -3.8, -12.5), (-8.6, -9, -5.5), 60, 'out_cubic'), (8.6, (-9.6, -7, -8.5), (-14, -12, -3), 60, 'out_expo'), (20, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [4.6, .6, 2.8, 1, 'out_quad'], [8.6, -1.2, -2.6, -1.6, 'out_expo'], [20, 0, 0, 0, 'inout_sine']])
    return c


ALL = [throw_kunai, throw_shuriken, throw_big]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    return out
