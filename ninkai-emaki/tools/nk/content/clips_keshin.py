"""化身の動き: 面を着ける・舞い納める。python3 tools/nk/build_clips.py keshin
時刻は keshin/KeshinLogic と client/keshin/Hirogari に合わせてある（26 面が顔の前で止まる 38 着く 47 目が開く 86 足を踏む / 舞納め 18 開く 46 打つ 66 衣が落ちる）。"""
from ..anim import Clip
from .poses import *

UP = dict(STAND, hips=(3, 0, 0), hips_pos=(0, -.5, .2), torso=(5, 0, 0), chest=(8, 0, 0), head=(46, 0, 0), arm_r=(-6, 0, 13), forearm_r=(12, 0, 0), arm_l=(-6, 0, -13), forearm_l=(12, 0, 0), foot_r=(2.2, 0, .9, 0, 14), foot_l=(-2.0, 0, -.9, 0, -8))
FACE = dict(STAND, hips=(0, 0, 0), hips_pos=(0, -.9, .3), torso=(-2, 0, 0), chest=(-3, 0, 0), head=(-4, 0, 0), arm_r=(92, 0, 20), forearm_r=(92, 0, 0), hand_r=(-10, 0, 0), arm_l=(92, 0, -20), forearm_l=(92, 0, 0), hand_l=(-10, 0, 0), foot_r=(2.4, 0, .9, 0, 14), foot_l=(-2.2, 0, -.9, 0, -8))
WIDE_OPEN = dict(STAND, hips=(4, 0, 0), hips_pos=(0, .2, 0), torso=(7, 0, 0), chest=(11, 0, 0), head=(24, 0, 0), arm_r=(24, 0, 96), forearm_r=(8, 0, 0), hand_r=(-22, 0, 0), arm_l=(24, 0, -96), forearm_l=(8, 0, 0), hand_l=(-22, 0, 0), foot_r=(3.4, 0, .9, 0, 20), foot_l=(-3.2, 0, -.9, 0, -14))
MIE = dict(STAND, hips=(-4, 22, 0), hips_pos=(0, -3.6, .2), torso=(-4, 8, 0), chest=(-6, 10, 0), head=(-8, -34, 6), arm_r=(58, 0, 74), forearm_r=(62, 0, 0), hand_r=(-54, 0, 0), arm_l=(20, 0, -48), forearm_l=(66, 0, 0), hand_l=(-30, 0, 0), foot_r=(4.2, 0, 4.6, 0, 40), foot_l=(-4.0, 0, -2.8, 0, -18))


def keshin_tsukeru():
    c = Clip('player/keshin_tsukeru', 104, mask='auto', fade=(4, 8))
    c.key(0, STAND)
    c.key(5, STAND, head=(-12, 0, 0), chest=(-3, 0, 0), hips_pos=(0, -.5, 0), ease='out_cubic')
    c.key(12, UP, ease='inout_cubic')
    c.key(23, UP, head=(38, 0, 0), chest=(6, 0, 0), hips_pos=(0, -.7, .1), ease='inout_sine')
    # 面と目が合い、息を呑む
    c.key(27, UP, head=(3, 0, 0), chest=(4, 0, 0), torso=(3, 0, 0), hips_pos=(0, -.2, -.3), arm_r=(6, 0, 20), arm_l=(6, 0, -20), ease='out_cubic')
    c.key(32, UP, head=(2, 0, 0), chest=(5, 0, 0), arm_r=(16, 0, 24), arm_l=(16, 0, -24), forearm_r=(24, 0, 0), forearm_l=(24, 0, 0), ease='inout_sine')
    # 両手で受けて、押し当てる
    c.key(35.5, FACE, arm_r=(84, 0, 34), arm_l=(84, 0, -34), forearm_r=(76, 0, 0), forearm_l=(76, 0, 0), ease='in_cubic')
    c.key(38, FACE, head=(-16, 0, 0), chest=(-9, 0, 0), torso=(-5, 0, 0), hips_pos=(0, -2.0, .4), ease='out_expo')
    c.key(45, FACE, head=(-26, 0, 0), chest=(-15, 0, 0), torso=(-9, 0, 0), hips_pos=(0, -2.9, .5), arm_r=(82, 0, 16), arm_l=(82, 0, -16), ease='inout_sine')
    c.tremble(.6, 39, 46, bones=('arm_r', 'arm_l', 'chest', 'head'))
    # 目が開く: 弾けるように腕を開く
    c.key(48.5, WIDE_OPEN, chest=(17, 0, 0), head=(30, 0, 0), arm_r=(30, 0, 112), arm_l=(30, 0, -112), hips_pos=(0, 1.0, 0), ease='out_expo')
    c.key(56, WIDE_OPEN, ease='inout_sine')
    c.key(66, WIDE_OPEN, arm_r=(28, 0, 100), arm_l=(28, 0, -100), chest=(12, 4, 0), head=(20, -10, 0), ease='inout_sine')
    c.key(76, WIDE_OPEN, arm_r=(22, 0, 92), arm_l=(22, 0, -92), chest=(9, -4, 0), head=(16, 8, 0), ease='inout_sine')
    # 腿を引き上げ、踏む
    c.key(82, WIDE_OPEN, hips=(2, 10, 0), hips_pos=(0, .4, -.2), chest=(12, 0, 0), head=(12, 0, 0), arm_r=(60, 0, 118), arm_l=(60, 0, -118), foot_r=(3.0, 6.4, -1.6, -18, 24), ease='inout_cubic')
    c.key(86, MIE, ease='in_expo')
    c.hold(86, 91, dict(head=(0, 4, 2), arm_r=(3, 0, 2)))
    c.key(94, MIE, head=(-4, -26, 10), chest=(-5, 6, 0), hips_pos=(0, -3.2, .2), ease='inout_sine')
    c.key(104, STANCE, ease='inout_sine')
    c.ev([86, 'fx:core/step_dust@root'])
    # 一人称: 面の縁を両手で受け、押し当てる
    r = [(0, *FP_OFF_R), (31, *FP_OFF_R), (34.5, (8.2, -4.2, -13.0), (13.5, -12, -5), 78, 'out_cubic'), (38, (6.4, -2.2, -9.6), (12, -11, -3), 78, 'in_cubic'), (45, (6.4, -2.4, -9.4), (12, -11, -3), 78), (50, *FP_OFF_R, 'out_cubic'), (104, *FP_OFF_R)]
    c.view('r', r)
    c.view('l', [(t[0], (-t[1][0], *t[1][1:]), (-t[2][0], *t[2][1:]), *t[3:]) for t in r])
    return c


def keshin_tsukeru_hayai():
    c = Clip('player/keshin_tsukeru_hayai', 46, mask='auto', fade=(2, 6))
    c.key(0, STAND)
    c.key(3, FACE, ease='out_cubic')
    c.key(9, FACE, head=(-20, 0, 0), chest=(-12, 0, 0), torso=(-7, 0, 0), hips_pos=(0, -2.4, .4), ease='inout_sine')
    c.key(12, WIDE_OPEN, chest=(16, 0, 0), arm_r=(30, 0, 110), arm_l=(30, 0, -110), hips_pos=(0, .8, 0), ease='out_expo')
    c.key(24, WIDE_OPEN, ease='inout_sine')
    c.key(32, WIDE_OPEN, hips=(2, 10, 0), chest=(12, 0, 0), arm_r=(60, 0, 118), arm_l=(60, 0, -118), foot_r=(3.0, 6.0, -1.6, -18, 24), ease='inout_cubic')
    c.key(36, MIE, ease='in_expo')
    c.key(40, MIE, head=(-6, -28, 9), ease='inout_sine')
    c.key(46, STANCE, ease='inout_sine')
    c.ev([36, 'fx:core/step_dust@root'])
    c.view('r', [(0, *FP_OFF_R), (46, *FP_OFF_R)])
    c.view('l', [(0, *FP_OFF_L), (46, *FP_OFF_L)])
    return c


def keshin_osame():
    CROSS = dict(STAND, hips=(-6, 0, 0), hips_pos=(0, -3.0, .5), torso=(-10, 0, 0), chest=(-14, 0, 0), head=(-14, 0, 0), arm_r=(62, 0, -26), forearm_r=(64, 0, 0), arm_l=(56, 0, 26), forearm_l=(70, 0, 0), foot_r=(3.2, 0, 2.6, 0, 26), foot_l=(-3.0, 0, -2.6, 0, -12))
    CLAP = dict(STAND, hips=(-7, 0, 0), hips_pos=(0, -3.6, 1.2), torso=(-10, 0, 0), chest=(-14, 0, 0), head=(-10, 0, 0), arm_r=(92, 0, -13), forearm_r=(14, 0, 0), arm_l=(92, 0, 13), forearm_l=(14, 0, 0), foot_r=(3.4, 0, 5.2, 0, 22), foot_l=(-3.0, 0, -4.0, 0, -10))
    c = Clip('player/keshin_osame', 92, mask='auto', fade=(3, 10))
    c.key(0, STANCE)
    c.key(7, CROSS, ease='inout_cubic')
    c.key(14, CROSS, hips_pos=(0, -3.8, .6), chest=(-18, 0, 0), head=(-20, 0, 0), ease='inout_sine')
    c.key(18, WIDE_OPEN, hips_pos=(0, .8, 0), chest=(18, 0, 0), arm_r=(26, 0, 112), arm_l=(26, 0, -112), ease='out_expo')
    c.key(30, WIDE_OPEN, arm_r=(20, 0, 122), arm_l=(20, 0, -122), ease='inout_sine')
    c.key(41, WIDE_OPEN, hips=(6, 0, 0), chest=(22, 0, 0), torso=(12, 0, 0), head=(20, 0, 0), arm_r=(-8, 0, 120), arm_l=(-8, 0, -120), hips_pos=(0, .4, -.8), ease='inout_sine')
    c.key(46, CLAP, ease='in_expo')
    c.tremble(.8, 46, 54, bones=('arm_r', 'arm_l', 'chest'))
    c.key(58, CLAP, hips_pos=(0, -3.0, 1.0), chest=(-10, 0, 0), head=(-4, 0, 0), ease='inout_sine')
    # 衣が落ちる: 糸が切れたように腕が下り、膝へ手をつく
    c.key(68, STAND, hips=(-4, 0, 0), hips_pos=(0, -1.6, .2), torso=(-10, 0, 0), chest=(-14, 0, 0), head=(-24, 0, 0), arm_r=(20, 0, 8), forearm_r=(26, 0, 0), arm_l=(20, 0, -8), forearm_l=(26, 0, 0), foot_r=(2.8, 0, 1.8, 0, 16), foot_l=(-2.6, 0, -1.6, 0, -10), ease='inout_cubic')
    c.key(80, STAND, hips=(-6, 0, 0), hips_pos=(0, -2.2, .4), torso=(-13, 0, 0), chest=(-14, 0, 0), head=(-14, 0, 0), arm_r=(38, 0, 6), forearm_r=(22, 0, 0), arm_l=(38, 0, -6), forearm_l=(22, 0, 0), foot_r=(2.8, 0, 1.8, 0, 16), foot_l=(-2.6, 0, -1.6, 0, -10), ease='inout_sine')
    c.key(92, STANCE, ease='inout_sine')
    r = [(0, *FP_OFF_R), (62, *FP_OFF_R), (72, (4.8, -9.6, -10.6), (9.5, -15, -3), 20, 'inout_sine'), (84, (5.2, -8.6, -11.0), (9.5, -14, -3), 30, 'inout_sine'), (92, *FP_R, 'inout_sine')]
    c.view('r', r)
    c.view('l', [(t[0], (-t[1][0], *t[1][1:]), (-t[2][0], *t[2][1:]), *t[3:]) for t in r])
    c.cam(rot=[[0, 0, 0, 0], [66, 0, 0, 0], [78, -3.0, 0, 0, 'inout_sine'], [92, 0, 0, 0, 'inout_sine']])
    return c


ALL = [keshin_tsukeru, keshin_tsukeru_hayai, keshin_osame]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
