"""流れる身のこなし。大跳び・宙の姿・急降下・滑り込み・跳び越え・三角跳び・受け身。
進み具合で流れる物: leap_charge=溜まり具合（20で満ち、20〜28は満ちた後の震え） flow_air=上下の速さ（0=昇り 10=頂 20=落ち）。
落ちる向きへ体を倒す分は FlowPose が実際の速さから足すので、dive は「まっすぐ立った形」で書く。"""
import numpy as np

from ..anim import BODY, BONES, Clip, skeleton
from .clips_idou import AIR_L, AIR_R, FREE, _hands, _mix, _still
from .clips_move import _s, _v
from .poses import *

OUT_R, OUT_L = ((11, -12, -8), (14, -18, -2), 40), ((-11, -12, -8), (-14, -18, -2), 40)
RUNISH = dict(hips=(-14, 4, 0), hips_pos=(0, -2.6, -.6), torso=(-13, 0, 0), chest=(-14, 0, 0), head=(36, 4, 0), arm_r=(-40, 0, 14), forearm_r=(28, 0, 0), arm_l=(-20, 0, -14), forearm_l=(36, 0, 0),
              foot_r=(2, 1.6, 4, -30), foot_l=(-2, 0, -4.4, 6), knee_r=4, knee_l=4)
# 走り抜ける形（脚を角度で書いた RUNISH）。一発の動きの終わりは、必ずここへ流して走りへ渡す
RUN_OUT = dict(FREE, hips=(-16, 4, 0), hips_pos=(0, -1.6, -.4), torso=(-14, 0, 0), chest=(-15, 0, 0), head=(38, -3, 0), arm_r=(-44, -4, 15), forearm_r=(20, 0, 0), arm_l=(-36, 4, -15), forearm_l=(26, 0, 0),
               leg_r=(-14, 0, 2), shin_r=(-34, 0, 0), leg_l=(52, 0, -2), shin_l=(-62, 0, 0), ankle_r=(-20, 0, 0), ankle_l=(4, 0, 0))

RISE = dict(FREE, hips=(-14, 0, 0), torso=(-2, -8, 0), chest=(4, -10, 2), head=(16, 14, 0), arm_r=(-46, 0, 34), forearm_r=(22, 0, 0), arm_l=(-30, 0, -52), forearm_l=(34, 0, 0),
            leg_r=(-26, 0, 6), shin_r=(-30, 0, 0), leg_l=(92, 0, -5), shin_l=(-104, 0, 0), ankle_r=(-46, 0, 0), ankle_l=(-14, 0, 0))
APEX = dict(FREE, hips=(-20, 0, 0), torso=(-4, 6, 0), chest=(2, 8, -3), head=(20, -10, 0), arm_r=(-10, 0, 84), forearm_r=(26, 0, 0), arm_l=(-34, 0, -74), forearm_l=(30, 0, 0),
            leg_r=(20, 0, 12), shin_r=(-96, 0, 0), leg_l=(66, 0, -12), shin_l=(-92, 0, 0), ankle_r=(-34, 0, 0), ankle_l=(-24, 0, 0))
DROP = dict(FREE, hips=(-10, 0, 0), torso=(-14, 4, 0), chest=(-14, 6, 0), head=(14, -8, 0), arm_r=(16, 0, 116), forearm_r=(32, 0, 0), arm_l=(-8, 0, -104), forearm_l=(38, 0, 0),
            leg_r=(14, 0, 9), shin_r=(-48, 0, 0), leg_l=(58, 0, -9), shin_l=(-50, 0, 0), ankle_r=(-16, 0, 0), ankle_l=(-8, 0, 0))


def leap_charge():
    """深くしゃがんで力を溜める。両腕を翼のように後ろへ引き、胸を膝へ、顔だけが行く先を見る。"""
    c = Clip('player/leap_charge', 28, 'hold', mask='full', fade=(3, 1.5))
    a = dict(KAMAE, hips=(-14, -8, 0), hips_pos=(0, -3.6, .6), torso=(-10, -4, 0), chest=(-10, -6, 0), look=(4, 0, 0), arm_r=(-14, 0, 24), forearm_r=(40, 0, 0), arm_l=(-6, 0, -26), forearm_l=(44, 0, 0),
             foot_r=(3.6, .6, 3.4, -18, 26), foot_l=(-3.4, 0, -2.4, 0, 16), knee_r=16, knee_l=14)
    b = dict(a, hips=(-30, -12, 0), hips_pos=(0, -7.6, 1.8), torso=(-20, -6, 0), chest=(-20, -10, 0), look=(12, 0, 0), arm_r=(-76, 0, 30), forearm_r=(12, 0, 0), arm_l=(-66, 0, -34), forearm_l=(14, 0, 0),
             foot_r=(4.0, .9, 4.0, -26, 26), foot_l=(-3.7, 0, -2.8, 0, 18), knee_r=24, knee_l=22)
    c.key(0, a)
    c.key(20, b, ease='out_sine')
    c.key(28, b, hips_pos=(0, -8.0, 1.9), ease='inout_sine')
    c.tremble(.7, a=12)
    c.view('r', [[0, (8.6, -8.4, -12), (12, -15, -5), 40], [20, (12.5, -9.5, -7), (15, -13, 1), 70], [28, (12.6, -9.8, -7), (15, -13, 1), 70]])
    c.view('l', [[0, (-8.6, -8.0, -12), (-12, -15, -5), 40], [20, (-12.5, -9.2, -7), (-15, -13, 1), 70], [28, (-12.6, -9.5, -7), (-15, -13, 1), 70]])
    return c


def leap():
    """大跳び。踵から指先まで一本に伸び切って昇り、昇り切る前に片膝を引き上げて翼を開く。"""
    c = Clip('player/leap', 18, mask='full', fade=(.4, 6), air=True)
    coil = dict(FREE, hips=(-32, -8, 0), hips_pos=(0, -6.5, 1.6), torso=(-22, 0, 0), chest=(-22, 0, 0), head=(56, 6, 0), arm_r=(-72, 0, 30), forearm_r=(12, 0, 0), arm_l=(-64, 0, -34), forearm_l=(14, 0, 0),
                leg_r=(88, 0, 10), shin_r=(-112, 0, 0), leg_l=(104, 0, -10), shin_l=(-112, 0, 0), ankle_r=(10, 0, 0), ankle_l=(20, 0, 0))
    arrow = dict(FREE, hips=(2, 4, 0), hips_pos=(0, 1.4, 0), torso=(9, 0, 0), chest=(12, 0, 0), head=(14, 0, 0), arm_r=(168, 0, 14), forearm_r=(4, 0, 0), arm_l=(158, 0, -18), forearm_l=(6, 0, 0),
                 leg_r=(-10, 0, 2), shin_r=(-5, 0, 0), leg_l=(-20, 0, -3), shin_l=(-12, 0, 0), ankle_r=(-66, 0, 0), ankle_l=(-62, 0, 0))
    c.key(0, coil)
    c.key(1.7, arrow, ease='out_expo')
    c.hold(1.7, 6.5, dict(arm_r=(-22, 0, 14), arm_l=(-26, 0, -16), torso=(-5, 0, 0), chest=(-6, 0, 0), leg_l=(16, 0, 0), shin_l=(-22, 0, 0), leg_r=(-4, 0, 0)))
    c.key(11, RISE, arm_r=(30, 0, 92), arm_l=(20, 0, -96), ease='inout_sine')
    c.key(18, RISE, ease='inout_sine')
    c.lag(arm_r=.3, arm_l=.5, forearm_r=.5, forearm_l=.7, head=.2)
    c.ev([0, 'sound:taijutsu.whoosh_light'])
    _hands(c, [(0, (12.6, -9.8, -7), (15, -13, 1), 70), (1.7, (6.0, 1.6, -12), (11, -9, -3), 30, 'out_expo'), (6.5, (8.2, .2, -12.5), (13, -10, -3), 40, 'inout_sine'), (12, (12.6, -5.6, -12), (17, -13, -4), 70, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.2, 3.5, 0, 0, 'out_expo'], [9, -1, 0, 0, 'inout_sine'], [18, 0, 0, 0, 'inout_sine']], pos=[[0, 0, -1.6, 0], [1.4, 0, .8, 0, 'out_expo'], [8, 0, 0, 0, 'inout_sine']])
    return c


def flow_air():
    """勢いのまま宙を行く。昇りは片膝を引き上げ、頂で手足が開き、落ち始めると腕が浮いて足が地を探す。"""
    c = Clip('player/flow_air', 20, 'hold', mask='full', fade=(3, 3), air=True)
    c.key(0, RISE)
    c.key(10, APEX, ease='inout_sine')
    c.key(20, DROP, ease='inout_sine')
    c.view('r', [[0, (10.4, -10.4, -10.5), (14, -15, -4), 50], [10, (11.6, -7.4, -11.5), (16, -13, -4), 60], [20, (12.4, -4.6, -12), (17, -11, -4), 60]])
    c.view('l', [[0, (-10.6, -10.0, -10.5), (-14, -15, -4), 50], [10, (-11.2, -7.9, -11.5), (-16, -13, -4), 60], [20, (-12.2, -5.0, -12), (-17, -11, -4), 60]])
    return c


def dive():
    """急降下。頭から落ちる一本の杭。腕は脇へ畳み、脚は揃えて風に細かく震える。"""
    c = Clip('player/dive', 24, 'loop', mask='full', fade=(3, 4), air=True)
    c.add(lambda t, v: v.update({
        'hips': _v(2 * _s(t, 24, 1, 0), 5 * _s(t, 24, 1, .1), 0), 'hips_pos': _v(0, .4 * _s(t, 24, 2, 0), 0), 'torso': _v(5 + 1.5 * _s(t, 24, 1, .1), 0, 2 * _s(t, 24, 1, .3)), 'chest': _v(9 + 2 * _s(t, 24, 2, .2), 0, 0), 'head': _v(30, -3 * _s(t, 24, 1, .28), 0),
        'arm_r': _v(-20 + 4 * _s(t, 24, 3, .1), 0, 13 + 3 * _s(t, 24, 2, .35)), 'arm_l': _v(-24 + 4 * _s(t, 24, 3, .3), 0, -13 + 3 * _s(t, 24, 2, .6)),
        'forearm_r': _v(7 + 4 * _s(t, 24, 3, -.03), 0, 0), 'forearm_l': _v(9 + 4 * _s(t, 24, 3, .17), 0, 0), 'hand_r': _v(0, 0, 0), 'hand_l': _v(0, 0, 0),
        'leg_r': _v(-7 + 4 * _s(t, 24, 3, .1), 0, 3), 'shin_r': _v(-8 + 5 * _s(t, 24, 3, 0), 0, 0), 'leg_l': _v(10 + 4 * _s(t, 24, 3, .55), 0, -4), 'shin_l': _v(-46 + 6 * _s(t, 24, 3, .45), 0, 0),
        'ankle_r': _v(-56, 0, 0), 'ankle_l': _v(-50, 0, 0)}))
    c.view('r', [[0, (12.4, -9.4, -9), (15, -14, 0), 70], [6, (12.8, -9.0, -9), (15, -14, 0), 70], [12, (12.3, -9.6, -9), (15, -14, 0), 70], [18, (12.7, -9.1, -9), (15, -14, 0), 70], [24, (12.4, -9.4, -9), (15, -14, 0), 70]])
    c.view('l', [[0, (-12.7, -9.0, -9), (-15, -14, 0), 70], [6, (-12.3, -9.5, -9), (-15, -14, 0), 70], [12, (-12.8, -9.1, -9), (-15, -14, 0), 70], [18, (-12.3, -9.4, -9), (-15, -14, 0), 70], [24, (-12.7, -9.0, -9), (-15, -14, 0), 70]])
    return c


def slide():
    """滑り込み。左足を槍のように出し、右膝を畳んで腰で滑る。右手を後ろの地へついて舵を取る。"""
    c = Clip('player/slide', 16, 'loop', mask='full', fade=(2, 3), air=True)
    c.add(lambda t, v: v.update({
        'hips': _v(30 + 1.5 * _s(t, 16, 2, 0), -16, -7), 'hips_pos': _v(-.4, -8.5 + .22 * _s(t, 16, 5, 0), 1.0), 'torso': _v(4 + 1.2 * _s(t, 16, 2, .1), -8, -6), 'chest': _v(-13 + 1.5 * _s(t, 16, 2, .2), -10, -8), 'look': _v(1, 0, 3),
        'arm_l': _v(64 + 5 * _s(t, 16, 2, .2), 0, -46 + 4 * _s(t, 16, 1, .1)), 'forearm_l': _v(38 + 6 * _s(t, 16, 2, .05), 0, 0), 'hand_r': _v(0, 0, 0), 'hand_l': _v(0, 0, 0),
        'plant_r': _v(10.2, .4 + .15 * _s(t, 16, 5, .3), 9.0 + .3 * _s(t, 16, 3, .1)), 'plantw_r': _v(1), 'elbow_r': _v(-20),
        'foot_l': _v(-2.6, .5 + .25 * _s(t, 16, 5, .1), -11.6, 26, 6), 'knee_l': _v(6), 'foot_r': _v(5.6, .8, -1.0, -20, 62), 'knee_r': _v(58)}))
    c.view('r', [[0, (11.4, -9.6, -10), (13, -17, -1), 80], [4, (11.6, -9.2, -10.2), (13, -17, -1), 80], [8, (11.3, -9.7, -10), (13, -17, -1), 80], [12, (11.7, -9.3, -10.1), (13, -17, -1), 80], [16, (11.4, -9.6, -10), (13, -17, -1), 80]])
    c.view('l', [[0, (-7.6, -5.0, -13.5), (-14, -11, -5), 60], [8, (-7.2, -5.4, -13.5), (-14, -11, -5), 60], [16, (-7.6, -5.0, -13.5), (-14, -11, -5), 60]])
    return c


def slide_low():
    """低い物の下。背が地に付くほど寝て、腕を畳み、顎を引いて前を見る。"""
    c = Clip('player/slide_low', 16, 'loop', mask='full', fade=(1.5, 3), air=True)
    c.add(lambda t, v: v.update({
        'hips': _v(70 + 1.2 * _s(t, 16, 2, 0), -8, -3), 'hips_pos': _v(-.3, -9.4 + .18 * _s(t, 16, 5, 0), 1.6), 'torso': _v(5, -3, -2), 'chest': _v(-3 + 1.2 * _s(t, 16, 2, .2), -4, -3), 'head': _v(-44, 6, 2),
        'arm_r': _v(8, 0, 22 + 3 * _s(t, 16, 2, .1)), 'forearm_r': _v(26, 0, 0), 'arm_l': _v(30, 0, 8), 'forearm_l': _v(92, 0, 0), 'hand_r': _v(0, 0, 0), 'hand_l': _v(0, 0, 0),
        'foot_l': _v(-2.4, .5 + .25 * _s(t, 16, 5, .1), -10.6, 30, 6), 'knee_l': _v(6), 'foot_r': _v(4.4, .7, -4.2, -10, 58), 'knee_r': _v(64)}))
    c.view('r', [[0, (12.4, -10.4, -9), (15, -17, -1), 80], [8, (12.6, -10.0, -9), (15, -17, -1), 80], [16, (12.4, -10.4, -9), (15, -17, -1), 80]])
    c.view('l', [[0, (-5.0, -6.6, -11.5), (-13, -12, -5), 60], [8, (-4.8, -6.9, -11.5), (-13, -12, -5), 60], [16, (-5.0, -6.6, -11.5), (-13, -12, -5), 60]])
    return c


def vault_hand():
    """片手の横跳び。右手を物の上へつき、腰から下を左へ振って、肩ごしに抜ける。"""
    c = Clip('player/vault_hand', 13, mask='full', fade=(1.2, 4), air=True)
    c.key(0, _mix(RUN_OUT, RISE, .4))
    c.key(1.6, FREE, hips=(-26, 6, -10), hips_pos=(-.6, -.6, -1), torso=(-12, 8, -6), chest=(-12, 14, -8), head=(40, -20, 10), arm_r=(74, 0, 22), forearm_r=(14, 0, 0), arm_l=(-24, 0, -58), forearm_l=(34, 0, 0),
          leg_r=(-30, 0, 4), shin_r=(-34, 0, 0), leg_l=(70, 0, -10), shin_l=(-80, 0, 0), plant_r=(6.4, 1.6, -9), plantw_r=.5, ease='out_quad')
    c.key(3.2, FREE, hips=(-18, 16, -58), hips_pos=(-4.4, -3.8, 0), torso=(-6, 8, -10), chest=(-6, 10, -8), head=(24, -26, 44), arm_r=(40, 0, 30), forearm_r=(6, 0, 0), arm_l=(6, 0, -92), forearm_l=(22, 0, 0),
          leg_r=(76, 0, -6), shin_r=(-84, 0, 0), leg_l=(92, 0, -20), shin_l=(-52, 0, 0), plant_r=(8.6, .3, -4.4), plantw_r=1, ease='out_quad')
    c.key(5.8, FREE, hips=(6, 24, -60), hips_pos=(-4.0, -3.4, -.6), torso=(-10, 6, -8), chest=(-12, 8, -8), head=(18, -34, 44), arm_r=(-20, 0, 34), forearm_r=(4, 0, 0), arm_l=(34, 0, -88), forearm_l=(24, 0, 0),
          leg_r=(96, 0, -4), shin_r=(-58, 0, 0), leg_l=(104, 0, -14), shin_l=(-26, 0, 0), plant_r=(8.2, .3, 4.6), plantw_r=1, ease='linear')
    c.key(8.6, FREE, hips=(-8, 6, -14), hips_pos=(-1, -.8, -.4), torso=(-12, 0, -4), chest=(-12, -4, -3), head=(32, -4, 10), arm_r=(-62, 0, 34), forearm_r=(10, 0, 0), arm_l=(30, 0, -62), forearm_l=(36, 0, 0),
          leg_r=(64, 0, 4), shin_r=(-60, 0, 0), leg_l=(20, 0, -6), shin_l=(-40, 0, 0), plant_r=(8.6, 3.0, 11), plantw_r=0, ease='inout_sine')
    c.key(13, RUN_OUT, plant_r=(8.6, 3.0, 11), plantw_r=0, ease='inout_sine')
    c.lag(arm_l=.4, forearm_l=.6, head=.3)
    c.view('r', [[0, (9.5, -9, -11), (13, -14, -4), 40], [2.0, (4.6, -6.6, -14.5), (11, -12, -3), 80, 'out_quad'], [3.6, (5.2, -9.0, -12), (11, -14, -2), 85, 'linear'], [5.8, (8.2, -12.8, -7), (13, -16, 1), 85, 'linear'], [9, *OUT_R, 'inout_sine'], [13, *AIR_R, 'inout_sine']])
    c.view('l', [[0, *AIR_L], [3.4, (-11.5, -5.4, -12), (-16, -12, -4), 60, 'out_quad'], [7, (-10.5, -6.6, -12), (-15, -13, -4), 50, 'inout_sine'], [13, *AIR_L, 'inout_sine']])
    c.cam(rot=[[0, 0, 0, 0], [2.0, -11, 1.5, -3, 'out_quad'], [4.0, -10, 2, -6, 'linear'], [7.4, 2, 1, -4, 'inout_sine'], [12, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [2.6, 0, -4, 0, 'out_quad'], [7.4, 0, 0, 0, 'inout_sine']])
    c.ev([3, 'fx:core/step_dust@root'])
    return c


def vault_cat():
    """猫跳び。両手を物の上へ同時につき、体を水平に浮かせ、畳んだ膝を腕の間へ通して抜ける。"""
    c = Clip('player/vault_cat', 15, mask='full', fade=(1.2, 4), air=True)
    c.key(0, _mix(RUN_OUT, RISE, .4))
    c.key(1.8, FREE, hips=(-34, 0, 0), hips_pos=(0, .6, -1.5), torso=(-6, 0, 0), chest=(-4, 0, 0), head=(46, 0, 0), arm_r=(120, 0, 10), forearm_r=(6, 0, 0), arm_l=(120, 0, -10), forearm_l=(6, 0, 0),
          leg_r=(-34, 0, 5), shin_r=(-30, 0, 0), leg_l=(-12, 0, -5), shin_l=(-56, 0, 0), plant_r=(4.6, 3, -14), plant_l=(-4.6, 3, -14), plantw_r=.5, plantw_l=.5, ease='out_quad')
    c.key(3.8, FREE, hips=(-74, 0, 0), hips_pos=(0, 1.6, 3.6), torso=(-6, 0, 0), chest=(-4, 0, 0), head=(56, 0, 0), arm_r=(90, 0, 8), forearm_r=(4, 0, 0), arm_l=(90, 0, -8), forearm_l=(4, 0, 0),
          leg_r=(4, 0, 8), shin_r=(-66, 0, 0), leg_l=(20, 0, -8), shin_l=(-82, 0, 0), plant_r=(5.0, .4, -7.4), plant_l=(-5.0, .4, -7.4), plantw_r=1, plantw_l=1, ease='out_quad')
    c.key(6.2, FREE, hips=(-44, 0, 0), hips_pos=(0, -.4, 1.4), torso=(-20, 0, 0), chest=(-20, 0, 0), head=(56, 0, 0), arm_r=(40, 0, 10), forearm_r=(4, 0, 0), arm_l=(40, 0, -10), forearm_l=(4, 0, 0),
          leg_r=(116, 0, 5), shin_r=(-134, 0, 0), leg_l=(120, 0, -5), shin_l=(-136, 0, 0), plant_r=(5.4, .4, .4), plant_l=(-5.4, .4, .4), plantw_r=1, plantw_l=1, ease='inout_sine')
    c.key(8.4, FREE, hips=(4, 0, 0), hips_pos=(0, 0, -1), torso=(-12, 0, 0), chest=(-10, 0, 0), head=(20, 0, 0), arm_r=(-42, 0, 26), forearm_r=(6, 0, 0), arm_l=(-42, 0, -26), forearm_l=(6, 0, 0),
          leg_r=(92, 0, 6), shin_r=(-74, 0, 0), leg_l=(98, 0, -6), shin_l=(-62, 0, 0), plant_r=(6.4, 3, 9), plant_l=(-6.4, 3, 9), plantw_r=.15, plantw_l=.15, ease='inout_sine')
    c.key(11, DROP, arm_r=(-26, 0, 66), arm_l=(-30, 0, -66), hips=(-8, 0, 0), plant_r=(6.4, 3, 9), plant_l=(-6.4, 3, 9), plantw_r=0, plantw_l=0, ease='inout_sine')
    c.key(15, RUN_OUT, plant_r=(6.4, 3, 9), plant_l=(-6.4, 3, 9), plantw_r=0, plantw_l=0, ease='inout_sine')
    c.lag(head=.3)
    _hands(c, [(0, (9.5, -9, -11), (13, -14, -4), 40), (2, (4.4, -6.2, -14.8), (11, -12, -4), 80, 'out_quad'), (3.8, (4.8, -8.8, -12.6), (11, -14, -2), 88, 'linear'), (6.2, (6.8, -12.6, -7.5), (12, -17, 0), 88, 'linear'), (9, (12, -12, -8), (15, -18, -2), 60, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [2.0, -12, 0, 0, 'out_quad'], [4.4, -11, 0, 0, 'linear'], [8, 3, 0, 0, 'inout_sine'], [13, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [2.8, 0, -5, 0, 'out_quad'], [8, 0, 0, 0, 'inout_sine']])
    c.ev([3.6, 'fx:core/step_dust@root'])
    return c


BALL = dict(FREE, torso=(-40, 0, 0), chest=(-40, 0, 0), head=(-44, 0, 0), arm_r=(80, 0, -4), forearm_r=(70, 0, 0), arm_l=(80, 0, 4), forearm_l=(70, 0, 0), leg_r=(122, 0, 7), shin_r=(-132, 0, 0), leg_l=(112, 0, -7), shin_l=(-128, 0, 0), ankle_r=(-20, 0, 0), ankle_l=(-20, 0, 0))


def _roll(c, t0, t1, t2, end, skew):
    """前回り。t0 で手が付き、t1 で丸まり切り、t2 で足が付き、end で走り出す。skew=斜めの肩から入る角度"""
    span = t2 - t0
    c.key(t0, _still(BALL), hips_pos=(0, -4.4, -1.4), torso=(-30, 0, 0), chest=(-26, -skew, 0), head=(-26, 0, 0), arm_r=(112, 0, 6), forearm_r=(26, 0, 0), arm_l=(108, 0, -10), forearm_l=(34, 0, 0), leg_r=(34, 0, 6), shin_r=(-66, 0, 0), leg_l=(66, 0, -6), shin_l=(-90, 0, 0), ease='out_quad')
    c.key(t1, _still(BALL), hips_pos=(0, -6.0, 0), chest=(-40, -skew * .5, 0), ease='inout_sine')
    c.key(t0 + span * .72, _still(BALL), hips_pos=(0, -7.6, 1.2), ease='inout_sine')
    c.key(t2, _still(BALL), hips_pos=(0, -6.6, 1.4), torso=(-24, 0, 0), chest=(-24, 0, 0), head=(20, 0, 0), arm_r=(48, 0, 24), forearm_r=(30, 0, 0), arm_l=(36, 0, -34), forearm_l=(34, 0, 0), leg_r=(86, 0, 6), shin_r=(-118, 0, 0), leg_l=(112, 0, -6), shin_l=(-100, 0, 0), ankle_r=(-10, 0, 0), ankle_l=(4, 0, 0), ease='inout_sine')
    c.key(end, _still(RUN_OUT), ease='inout_sine')
    sk = skew * .8
    for at, deg, yaw, e in ((0, -14, 0, 'linear'), (t0, -84, sk, 'in_quad'), (t1, -176, sk, 'linear'), (t0 + span * .72, -272, sk * .5, 'linear'), (t2, -338, 0, 'out_quad'), (end, -376, 4, 'out_sine')):
        c.key(at, hips=(deg, yaw, 0), ease=e)
    c.wrap('hips', end - .1, (360, 0, 0))


def _ground(c, a, b, ease_in=1.4, ease_out=4):
    """a〜b の間、体のいちばん低い所がいつも床に触れるように腰の高さを直す。床の上を本当に転がって見える"""
    ts = np.arange(0, c.length + .01, .25)
    low = []
    for t in ts:
        M = skeleton(BONES, c.solve(t))
        low.append(min((M[n] @ np.append(q, 1))[1] for n, q in BODY))
    low = np.convolve(np.pad(low, 2, 'edge'), [.1, .2, .4, .2, .1], 'valid')
    w = np.clip(np.minimum((ts - a + ease_in) / ease_in, (b + ease_out - ts) / ease_out), 0, 1)
    fix = -(low - .2) * w * w * (3 - 2 * w)

    def f(t, v):
        v['hips_pos'] = v['hips_pos'] + np.array([0, np.interp(t, ts, fix), 0])
    return c.add(f)


def vault_roll():
    """前回りで越える。両手から物の上へ飛び込み、背を丸めて転がり、そのまま足から降りる。"""
    c = Clip('player/vault_roll', 14, mask='full', fade=(1.2, 4), air=True)
    c.key(0, _still(_mix(RUN_OUT, RISE, .4)))
    _roll(c, 2.8, 5.4, 9.2, 14, 0)
    _ground(c, 2.8, 9.2)
    c.ev([3, 'sound:taijutsu.whoosh_light'])
    _hands(c, [(0, (9.5, -9, -11), (13, -14, -4), 40), (2.6, (4.6, -5.4, -14), (11, -13, -4), 80, 'out_quad'), (5, (5.2, -10.5, -11), (12, -16, -3), 80, 'inout_sine'), (9.6, (10, -9, -11), (14, -15, -4), 50, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [3.2, -8, 0, 0, 'out_quad'], [7, -11, 0, 1.5, 'inout_sine'], [10.5, 5, 0, 0, 'inout_sine'], [14, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [6, 0, -5, 0, 'inout_sine'], [11, 0, -1, 0, 'inout_sine'], [14, 0, 0, 0, 'inout_sine']])
    return c


def land_roll():
    """受け身。落ちた力を膝から肩へ逃がし、斜めに転がって、立ち上がる足がもう走っている。"""
    c = Clip('player/land_roll', 14, mask='full', fade=(.8, 4), air=True)
    c.key(0, _still(DROP), hips_pos=(0, -2.4, 0), torso=(-18, 0, 0), chest=(-20, 0, 0))
    _roll(c, 2.0, 4.8, 9.0, 14, 34)
    _ground(c, .4, 9.0)
    c.ev([1, 'fx:core/step_dust@root'])
    _hands(c, [(0, (12, -5, -12), (17, -11, -4), 60), (2.2, (4.4, -8.4, -12.5), (11, -15, -4), 80, 'out_quad'), (5, (6.2, -12, -10), (12, -18, -3), 80, 'inout_sine'), (9.6, (10, -9, -11), (14, -15, -4), 50, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [2.6, -9, 0, 3, 'out_quad'], [6.5, -12, 0, 5, 'inout_sine'], [10.5, 5, 0, -1, 'inout_sine'], [14, 0, 0, 0, 'inout_sine']], pos=[[0, 0, -3, 0], [5, 0, -8, 0, 'out_quad'], [11, 0, -2, 0, 'inout_sine'], [14, 0, 0, 0, 'inout_sine']])
    return c


def tri_r():
    """三角跳び・右へ。左の壁に足を溜めて蹴り切り、体ごと行く先へ振り向き、次の壁へ足を送る。"""
    c = Clip('player/tri_r', 13, mask='full', fade=(.8, 5), air=True)
    c.key(0, FREE, hips=(-14, 12, -46), hips_pos=(-1.6, -2.4, 0), torso=(-16, 8, -6), chest=(-16, 14, -6), head=(26, -40, 34), arm_r=(20, 0, 26), forearm_r=(70, 0, 0), arm_l=(30, 0, -66), forearm_l=(30, 0, 0),
          leg_r=(84, 0, -12), shin_r=(-112, 0, 0), leg_l=(92, 0, -22), shin_l=(-104, 0, 0), ankle_r=(20, 0, 0), ankle_l=(20, 0, 0))
    c.key(1.6, FREE, hips=(-10, -26, -62), hips_pos=(2.4, 0, 0), torso=(4, -14, -4), chest=(8, -24, -2), head=(16, -18, 40), arm_r=(120, 0, 64), forearm_r=(8, 0, 0), arm_l=(-30, 0, -40), forearm_l=(16, 0, 0),
          leg_r=(34, 0, 4), shin_r=(-60, 0, 0), leg_l=(-10, 0, -8), shin_l=(-4, 0, 0), ankle_r=(-30, 0, 0), ankle_l=(-56, 0, 0), ease='out_expo')
    c.key(4.6, FREE, hips=(-22, -88, -16), hips_pos=(.6, .6, 0), torso=(-10, -14, 0), chest=(-10, -22, 0), head=(26, 66, 0), arm_r=(24, 0, 88), forearm_r=(26, 0, 0), arm_l=(40, 0, -56), forearm_l=(54, 0, 0),
          leg_r=(96, 0, 6), shin_r=(-108, 0, 0), leg_l=(-14, 0, -6), shin_l=(-62, 0, 0), ankle_r=(-10, 0, 0), ankle_l=(-46, 0, 0), ease='inout_sine')
    c.key(8, FREE, hips=(-12, -34, 20), hips_pos=(0, .2, 0), torso=(-8, -4, 6), chest=(-8, -4, 8), head=(20, 30, -18), arm_r=(10, 0, 70), forearm_r=(34, 0, 0), arm_l=(20, 0, -100), forearm_l=(22, 0, 0),
          leg_r=(66, 0, 26), shin_r=(-60, 0, 0), leg_l=(48, 0, 6), shin_l=(-88, 0, 0), ankle_r=(6, 0, 0), ankle_l=(-20, 0, 0), ease='inout_sine')
    c.key(13, APEX, ease='inout_sine')
    c.lag(arm_r=.4, arm_l=.6, forearm_l=.8, head=-.3)
    c.view('r', [[0, (9.4, -6.4, -11.5), (14, -13, -4), 40], [1.6, (10.4, 1.0, -12.5), (15, -8, -3), 50, 'out_expo'], [5, (12.2, -4.0, -12), (17, -11, -4), 60, 'inout_sine'], [13, *AIR_R, 'inout_sine']])
    c.view('l', [[0, (-8.4, -5.8, -11.5), (-14, -12, -4), 50], [1.6, (-12, -9.8, -8.5), (-15, -15, 0), 60, 'out_expo'], [5, (-6.8, -6.6, -13), (-13, -13, -5), 50, 'inout_sine'], [13, *AIR_L, 'inout_sine']])
    c.cam(rot=[[0, 0, 2.5, 5, 'linear'], [1.8, -1.5, -4, -6, 'out_expo'], [6, 0, -2, -1, 'inout_sine'], [13, 0, 0, 0, 'inout_sine']])
    return c


def tri_f():
    """背の壁を蹴って前へ。壁に溜めた両足を伸ばし切り、体が地と水平に飛び出す。"""
    c = Clip('player/tri_f', 13, mask='full', fade=(.8, 5), air=True)
    c.key(0, FREE, hips=(-52, 0, 0), hips_pos=(0, -1.4, 1.6), torso=(-16, 0, 0), chest=(-14, 0, 0), head=(64, 0, 0), arm_r=(-50, 0, 30), forearm_r=(30, 0, 0), arm_l=(-50, 0, -30), forearm_l=(30, 0, 0), leg_r=(66, 0, 8), shin_r=(-120, 0, 0), leg_l=(40, 0, -8), shin_l=(-104, 0, 0), ankle_r=(20, 0, 0), ankle_l=(16, 0, 0))
    c.key(1.6, FREE, hips=(-74, 0, 0), hips_pos=(0, 1, -2), torso=(8, 0, 0), chest=(10, 0, 0), head=(56, 0, 0), arm_r=(150, 0, 22), forearm_r=(6, 0, 0), arm_l=(120, 0, -40), forearm_l=(12, 0, 0), leg_r=(-8, 0, 4), shin_r=(-4, 0, 0), leg_l=(-14, 0, -5), shin_l=(-8, 0, 0), ankle_r=(-60, 0, 0), ankle_l=(-60, 0, 0), ease='out_expo')
    c.key(5, FREE, hips=(-46, 8, 0), hips_pos=(0, .8, -.6), torso=(2, 6, 0), chest=(4, 8, 0), head=(42, -14, 0), arm_r=(60, 0, 80), forearm_r=(16, 0, 0), arm_l=(20, 0, -90), forearm_l=(20, 0, 0), leg_r=(-22, 0, 6), shin_r=(-44, 0, 0), leg_l=(56, 0, -6), shin_l=(-84, 0, 0), ankle_r=(-46, 0, 0), ankle_l=(-20, 0, 0), ease='inout_sine')
    c.key(13, APEX, ease='inout_sine')
    c.lag(arm_r=.3, arm_l=.5, head=.2)
    _hands(c, [(0, (11.5, -9, -8), (15, -14, 0), 60), (1.6, (5.6, -1.0, -14.5), (11, -10, -4), 50, 'out_expo'), (5.5, (11.6, -5, -12.5), (16, -12, -4), 60, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.6, -3, 0, 0, 'out_expo'], [8, .8, 0, 0, 'inout_sine'], [13, 0, 0, 0, 'inout_sine']])
    return c


def tri_b():
    """正面の壁を蹴って後ろへ。蹴った足をそのまま頭の上へ回す後ろ宙返り。"""
    c = Clip('player/tri_b', 14, mask='full', fade=(.8, 5), air=True)
    c.key(0, _still(FREE), hips_pos=(0, -1.6, 1.4), torso=(-22, 0, 0), chest=(-20, 0, 0), head=(20, 0, 0), arm_r=(60, 0, 26), forearm_r=(40, 0, 0), arm_l=(60, 0, -26), forearm_l=(40, 0, 0), leg_r=(112, 0, 7), shin_r=(-104, 0, 0), leg_l=(96, 0, -7), shin_l=(-104, 0, 0), ankle_r=(30, 0, 0), ankle_l=(30, 0, 0))
    c.key(1.6, _still(FREE), hips_pos=(0, .6, 0), torso=(12, 0, 0), chest=(16, 0, 0), head=(16, 0, 0), arm_r=(160, 0, 34), forearm_r=(8, 0, 0), arm_l=(160, 0, -34), forearm_l=(8, 0, 0), leg_r=(62, 0, 5), shin_r=(-4, 0, 0), leg_l=(24, 0, -5), shin_l=(-20, 0, 0), ankle_r=(-40, 0, 0), ankle_l=(-50, 0, 0), ease='out_expo')
    c.key(4.6, _still(FREE), hips_pos=(0, 3.4, 0), torso=(-18, 0, 0), chest=(-14, 0, 0), head=(26, 0, 0), arm_r=(70, 0, 30), forearm_r=(50, 0, 0), arm_l=(70, 0, -30), forearm_l=(50, 0, 0), leg_r=(108, 0, 8), shin_r=(-116, 0, 0), leg_l=(98, 0, -8), shin_l=(-108, 0, 0), ankle_r=(-30, 0, 0), ankle_l=(-30, 0, 0), ease='inout_sine')
    c.key(9.6, _still(APEX), torso=(6, 0, 0), chest=(8, 0, 0), ease='inout_sine')
    c.key(14, _still(APEX), ease='inout_sine')
    for at, deg, e in ((0, 14, 'linear'), (1.6, 48, 'out_quad'), (4.6, 170, 'linear'), (7.4, 290, 'linear'), (10.6, 348, 'out_quad'), (14, 340, 'inout_sine')):
        c.key(at, hips=(deg, 0, 0), ease=e)
    c.wrap('hips', 13.9, (-360, 0, 0))
    c.lag(arm_r=.4, arm_l=.5)
    _hands(c, [(0, (7, -5.4, -13), (12, -13, -4), 40), (1.6, (7, 1.6, -13), (12, -8, -3), 40, 'out_expo'), (5, (7.6, -7.4, -12), (13, -15, -4), 60, 'inout_sine'), (9, (12, -5.6, -12), (17, -12, -4), 60, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [2, 4, 0, 0, 'out_expo'], [7, -3, 0, 0, 'inout_sine'], [14, 0, 0, 0, 'inout_sine']])
    return c


ALL = [leap_charge, leap, flow_air, dive, slide, slide_low, vault_hand, vault_cat, vault_roll, land_roll, tri_r, tri_f, tri_b]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    out['player/vault_hand_l'] = out['player/vault_hand'].mirrored('player/vault_hand_l')
    out['player/tri_l'] = out['player/tri_r'].mirrored('player/tri_l')
    return out
