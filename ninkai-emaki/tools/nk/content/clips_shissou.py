"""瞬身と疾駆（docs/MOTION.md 3-1）。地上の8方向・宙の4方向・踏ん張り。走り続ける姿（shikku）は clips_ashi.py。

向き: 前=-z 左=-x。腰の x が負で前へ倒れ、z が正で左へ倒れる。左向きを書き、右向きは反転で作る。
押した tick にもう体が伸びるよう、最初の姿は「地を蹴り終える所」に置く。
"""
from ..anim import Clip
from .poses import *

# 一人称: 両の腕が画面の下隅へ流れる / 進む側の腕が低く外へ出る
BACK_R, BACK_L = ((11.6, -8.0, -10.6), (15.2, -13.5, -1.5), 62), ((-11.6, -8.0, -10.6), (-15.2, -13.5, -1.5), 62)
GONE_R, GONE_L = ((10.5, -11.5, -8), (14, -18, -1), 50), ((-10.5, -11.5, -8), (-14, -18, -1), 50)


def _swept(c, a, b, end, k=1.0):
    """両腕を後ろへ流したまま a..b、風に小さく震える"""
    for h, p, o in (('r', BACK_R, FP_R), ('l', BACK_L, FP_L)):
        s = 1 if h == 'r' else -1
        (x, y, z), el, r = p
        c.view(h, [(0, *o), (a, (x + .5 * s, y - .5, z + .6), el, r, 'out_expo'), ((a + b) / 2, (x, y + .35 * k, z), el, r - 5, 'inout_sine'), (b, (x + .2 * s, y, z + .2), el, r, 'inout_sine'), (end, *o, 'inout_sine')])


def dash_f():
    """疾駆の踏み切り・前。右足が地を裂き、体は胸から地面すれすれへ飛び込む。宙で脚が入れ替わり、右足から走りへ入る。"""
    c = Clip('player/dash_f', 7, mask='full', fade=(.6, 3), air=True)
    c.key(0, hips=(-30, 8, 0), hips_pos=(0, -5.4, -.6), torso=(-17, 0, 0), chest=(-14, 0, 0), head=(50, -4, 0), arm_r=(-6, 0, 14), forearm_r=(46, 0, 0), arm_l=(-10, 0, -14), forearm_l=(40, 0, 0),
          hand_r=(0, 0, 0), hand_l=(0, 0, 0), foot_r=(2.2, 0, 7.5, -38), foot_l=(-2.2, 1.0, -4.5, 6), knee_r=4, knee_l=4)
    c.key(1.2, hips=(-47, 13, 0), hips_pos=(0, -5.6, -3.2), torso=(-19, -5, 0), chest=(-15, -8, 0), head=(70, 0, 0), arm_r=(-30, -6, 15), forearm_r=(5, 0, 0), arm_l=(-30, 6, -15), forearm_l=(5, 0, 0),
          hand_r=(-16, 0, 6), hand_l=(-16, 0, -6), foot_r=(1.8, 2.6, 15.2, -86), foot_l=(-2.2, 3.4, -7.6, -8), knee_r=0, knee_l=4, ease='out_expo')
    c.key(2.7, hips=(-49, 9, 0), hips_pos=(0, -5.0, -3.4), torso=(-19, -3, 0), chest=(-15, -5, 0), head=(72, 0, 0), arm_r=(-37, -6, 17), arm_l=(-36, 6, -17), foot_r=(1.9, 6.4, 13.6, -96), foot_l=(-2.2, 1.6, -9.4, 6), ease='out_sine')
    c.key(4.4, hips=(-45, -4, 0), hips_pos=(0, -5.6, -2.8), torso=(-19, 2, 0), chest=(-15, 3, 0), head=(68, 0, 0), arm_r=(-34, -6, 19), arm_l=(-38, 6, -16), forearm_r=(10, 0, 0), forearm_l=(12, 0, 0), foot_r=(2.0, 4.6, 1.2, -52), foot_l=(-2.0, .6, 5.6, -34), ease='inout_sine')
    c.key(6.1, hips=(-40, -14, 0), hips_pos=(0, -5.8, -2.2), torso=(-18, 7, 0), chest=(-14, 13, 0), head=(62, -6, 0), arm_r=(-32, -6, 18), arm_l=(-42, 6, -17), forearm_r=(15, 0, 0), forearm_l=(12, 0, 0), foot_r=(1.8, .4, -8.6, 12), foot_l=(-1.9, 5.8, 13.2, -84), ease='inout_sine')
    c.key(7, foot_r=(1.7, 0, -5.4, 0), foot_l=(-2.0, 7.0, 10.0, -82), ease='linear')
    c.lag(arm_r=.35, arm_l=.45, hand_r=.8, hand_l=.9)
    c.hits = (1.2,)
    _swept(c, 1.3, 5.4, 9.5)
    c.cam(rot=[[0, 0, 0, 0], [1.2, -1.2, 0, 0, 'out_expo'], [7, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [1.2, 0, -.5, -.6, 'out_expo'], [7, 0, 0, 0, 'inout_sine']])
    return c


def dash_l():
    """横疾り・左。右足で地を突き、体は左へ倒れて地を這う。左手の指先が地面をなで、顔は前を見たまま。左足で受けて、右足を引きずって起き上がる。"""
    c = Clip('player/dash_l', 12, mask='full', fade=(.6, 4), air=True)
    c.key(0, STANCE, hips=(-12, 0, 18), hips_pos=(-1.6, -5.4, 0), torso=(-13, 0, 6), chest=(-11, 0, 5), head=(28, 0, -20), foot_r=(6.4, 0, .8, -6, 24), foot_l=(-2.4, 1.4, -1.4, 0, 16), arm_r=(6, 0, 40), forearm_r=(40, 0, 0), arm_l=(30, 0, -46), forearm_l=(20, 0, 0))
    c.key(1.2, hips=(-13, 9, 45), hips_pos=(-4.6, -6.7, -.6), torso=(-14, 4, 11), chest=(-12, 7, 9), head=(30, -10, -49), arm_r=(-34, 0, 58), forearm_r=(12, 0, 0), arm_l=(22, 0, -72), forearm_l=(8, 0, 0), hand_l=(0, 0, 14), hand_r=(-10, 0, 0),
          foot_r=(13.4, .7, 2.2, -16, 34), foot_l=(-8.4, 3.0, -3.0, 4, 20), knee_r=20, knee_l=34, ease='out_expo')
    c.key(3.2, hips=(-14, 11, 48), hips_pos=(-5.0, -6.5, -.8), torso=(-14, 4, 11), chest=(-12, 8, 9), head=(31, -13, -52), arm_r=(-42, 0, 66), arm_l=(10, 0, -76), forearm_l=(12, 0, 0), hand_l=(0, 0, 22), foot_r=(14.0, 2.6, 3.0, -34, 30), foot_l=(-10.2, 1.2, -3.0, 2, 26), ease='out_sine')
    c.key(5.0, hips=(-15, -2, 22), hips_pos=(-3.4, -7.3, 0), torso=(-14, -2, 4), chest=(-12, -4, 3), head=(32, 4, -20), arm_r=(-30, 0, 62), forearm_r=(24, 0, 0), arm_l=(4, 0, -58), forearm_l=(24, 0, 0), hand_l=(0, 0, 10), foot_r=(9.0, .8, 3.8, -20, 40), foot_l=(-8.8, 0, -2.4, 0, 34), knee_r=26, knee_l=40, ease='inout_sine')
    c.key(7.6, hips=(-11, -14, -7), hips_pos=(-.8, -6.6, .6), torso=(-12, -4, -3), chest=(-10, -7, -3), head=(26, 24, 9), arm_r=(-32, 0, 44), forearm_r=(44, 0, 0), arm_l=(26, 0, -34), forearm_l=(44, 0, 0), hand_l=(0, 0, 0), hand_r=(0, 0, 0), foot_r=(5.4, 0, 3.8, -8, 40), foot_l=(-6.6, 0, -2.8, 0, 26), knee_r=22, knee_l=26, ease='inout_sine')
    c.key(12, STANCE, hips_pos=(0, -2.2, .2), foot_l=(-3.2, 0, -3.4, 0, 8), foot_r=(3.4, 0, 3.6, 0, 32), ease='inout_sine')
    c.lag(arm_r=.5, arm_l=.25, hand_l=.6, hand_r=.9, head=.15)
    c.hits = (1.2,)
    # 一人称: 進む側の腕だけが低く外へ伸び、もう片方は画面の外へ引く
    c.view('l', [(0, *FP_L), (1.3, (-13.4, -9.2, -12.6), (-13.5, -17, -3), 74, 'out_expo'), (3.4, (-14.0, -9.7, -12.0), (-14, -17, -2.6), 82, 'out_sine'), (6.4, (-11.6, -8.4, -11.4), (-14, -15, -3), 60, 'inout_sine'), (12, *FP_L, 'inout_sine')])
    c.view('r', [(0, *FP_R), (1.4, *GONE_R, 'out_expo'), (4.6, *GONE_R), (10.5, *FP_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.2, -.5, 0, 0, 'out_expo'], [8, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [1.3, 0, -1.0, 0, 'out_expo'], [4.6, 0, -.8, 0], [10, 0, 0, 0, 'inout_sine']])
    return c


def dash_fl():
    """斜め前・左。前へ飛び込む体に横の倒れを足す。腰は進む先へ開き、左手は地面の近く、右腕は後ろへ長く残る。"""
    c = Clip('player/dash_fl', 7, mask='full', fade=(.6, 3), air=True)
    c.key(0, hips=(-26, 20, 8), hips_pos=(-.8, -5.4, -.4), torso=(-15, 0, 3), chest=(-13, 0, 3), head=(44, -18, -8), arm_r=(-6, 0, 20), forearm_r=(44, 0, 0), arm_l=(10, 0, -34), forearm_l=(30, 0, 0),
          hand_r=(0, 0, 0), hand_l=(0, 0, 0), foot_r=(5.0, 0, 6.0, -34, -20), foot_l=(-4.0, 1.4, -4.4, 4, -24), knee_r=4, knee_l=10)
    c.key(1.2, hips=(-39, 37, 27), hips_pos=(-3.2, -6.0, -2.6), torso=(-17, 3, 6), chest=(-14, 4, 5), head=(52, -33, -26), arm_r=(-34, -6, 30), forearm_r=(6, 0, 0), arm_l=(4, 0, -60), forearm_l=(8, 0, 0), hand_l=(0, 0, 12), hand_r=(-14, 0, 6),
          foot_r=(10.2, 1.8, 10.8, -74, -34), foot_l=(-7.4, 3.2, -6.0, -4, -36), knee_r=4, knee_l=16, ease='out_expo')
    c.key(2.8, hips=(-41, 36, 29), hips_pos=(-3.4, -5.4, -2.8), head=(54, -34, -29), arm_r=(-42, -6, 34), arm_l=(-10, 0, -64), hand_l=(0, 0, 18), foot_r=(9.6, 5.4, 10.4, -86, -34), foot_l=(-8.4, 1.4, -7.0, 6, -36), torso=(-17, 3, 6), chest=(-14, 4, 5), ease='out_sine')
    c.key(4.5, hips=(-38, 30, 18), hips_pos=(-2.6, -5.8, -2.2), torso=(-17, 2, 3), chest=(-14, 5, 2), head=(52, -27, -17), arm_r=(-38, -6, 25), forearm_r=(10, 0, 0), arm_l=(-30, 4, -36), forearm_l=(12, 0, 0), hand_l=(-10, 0, 0), foot_r=(3.6, 4.4, 1.6, -50, -36), foot_l=(-1.4, .5, 4.6, -32, -38), ease='inout_sine')
    c.key(6.1, hips=(-36, 24, 7), hips_pos=(-1.6, -5.8, -2.0), torso=(-17, 6, 0), chest=(-14, 11, 0), head=(56, -30, -6), arm_r=(-32, -6, 19), arm_l=(-42, 6, -18), forearm_r=(14, 0, 0), forearm_l=(12, 0, 0), foot_r=(-3.6, .4, -7.2, 12, -42), foot_l=(5.6, 5.6, 10.2, -80, -42), ease='inout_sine')
    c.key(7, foot_r=(-2.2, 0, -4.6, 0, -42), foot_l=(4.4, 6.8, 7.8, -78, -42), ease='linear')
    c.lag(arm_r=.45, arm_l=.3, hand_l=.6, hand_r=.9)
    c.hits = (1.2,)
    c.view('l', [(0, *FP_L), (1.3, (-13.0, -8.9, -11.8), (-14.2, -16, -2), 70, 'out_expo'), (3.4, (-13.4, -9.3, -11.2), (-14.4, -16, -2), 78, 'out_sine'), (5.6, *BACK_L, 'inout_sine'), (9.5, *FP_L, 'inout_sine')])
    c.view('r', [(0, *FP_R), (1.3, (12.4, -9.4, -9.8), (15.6, -15, -1), 62, 'out_expo'), (5.4, *BACK_R, 'inout_sine'), (9.5, *FP_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.2, -1.0, 0, 0, 'out_expo'], [7, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [1.2, 0, -.7, -.4, 'out_expo'], [7, 0, 0, 0, 'inout_sine']])
    return c


def dash_b():
    """飛び退き。両足で地を突き放して背から跳び、膝を抱え込み、左手と両足の三点で低く降りて滑る。目は敵から離さない。"""
    c = Clip('player/dash_b', 14, mask='full', fade=(.6, 4), air=True)
    c.key(0, STANCE, hips=(-8, -6, 0), hips_pos=(0, -5.4, 1.4), torso=(-20, 0, 0), chest=(-16, 0, 0), head=(38, 6, 0), arm_r=(24, 0, 16), arm_l=(34, 0, -18), foot_r=(3.0, 0, -1.8, -14, 16), foot_l=(-2.8, 0, -3.6, -10, -4))
    c.key(1.2, hips=(26, -6, 0), hips_pos=(0, .8, 3.0), torso=(-18, 0, 0), chest=(-22, 0, 0), head=(12, 6, 0), arm_r=(64, 0, 30), forearm_r=(22, 0, 0), arm_l=(74, 0, -28), forearm_l=(18, 0, 0), hand_r=(-10, 0, 0), hand_l=(-10, 0, 0),
          foot_r=(2.6, 3.2, -11.8, -24, 8), foot_l=(-2.6, 1.6, -12.6, -30, -4), knee_r=6, knee_l=6, ease='out_expo')
    c.key(2.8, hips=(20, -8, 0), hips_pos=(0, 4.4, 2.0), torso=(-26, 0, 0), chest=(-26, 0, 0), head=(28, 8, 0), arm_r=(58, 0, 44), forearm_r=(34, 0, 0), arm_l=(66, 0, -38), forearm_l=(30, 0, 0), foot_r=(3.2, 8.6, -8.0, 8, 14), foot_l=(-2.8, 9.4, -7.4, 6, -6), knee_r=16, knee_l=14, ease='out_sine')
    c.key(4.6, hips=(-20, -16, 0), hips_pos=(.4, -5.4, .8), torso=(-24, -4, 0), chest=(-20, -4, 0), head=(58, 22, 0), arm_r=(-30, 0, 50), forearm_r=(26, 0, 0), arm_l=(66, 0, -12), forearm_l=(8, 0, 0), foot_r=(4.6, .6, 5.4, -20, 40), foot_l=(-4.4, .4, -2.4, 0, 18), knee_r=28, knee_l=26, ease='in_quad')
    c.key(6.2, hips=(-36, -20, 0), hips_pos=(.6, -8.2, 1.2), torso=(-22, -5, 0), chest=(-18, -4, -3), head=(70, 28, 4), arm_r=(-58, 0, 40), forearm_r=(16, 0, 0), arm_l=(82, 0, -10), forearm_l=(4, 0, 0), hand_l=(-40, 0, 0), foot_r=(5.8, 0, 8.4, -26, 46), foot_l=(-5.0, 0, -2.6, 0, 26), knee_r=30, knee_l=34, ease='out_quad')
    c.key(9.4, hips=(-33, -20, 0), hips_pos=(.5, -7.6, .8), torso=(-20, -5, 0), chest=(-17, -4, -2), head=(64, 28, 3), arm_r=(-46, 0, 34), forearm_r=(26, 0, 0), arm_l=(76, 0, -10), forearm_l=(10, 0, 0), hand_l=(-30, 0, 0), foot_r=(5.4, 0, 7.4, -22, 44), foot_l=(-4.6, 0, -3.0, 0, 24), ease='inout_sine')
    c.key(14, STANCE, hips_pos=(0, -2.2, .2), hand_l=(0, 0, 0), ease='inout_sine')
    c.lag(arm_r=.6, arm_l=.35, head=.2, hand_r=.9)
    c.hits = (1.2, 6)
    c.drag = True
    c.view('l', [(0, *FP_L), (1.4, (-9.4, -4.6, -13.0), (-12.5, -12, -4), 40, 'out_expo'), (3.6, (-8.6, -6.0, -12.6), (-12, -14, -4), 36, 'inout_sine'), (6.2, (-6.6, -9.6, -12.4), (-9.6, -17, -4.4), 8, 'inout_quad'), (9.0, (-6.8, -9.4, -12.4), (-9.6, -17, -4.4), 10), (13, *FP_L, 'inout_sine')])
    c.view('r', [(0, *FP_R), (1.4, (9.8, -5.2, -11.6), (13, -13, -3), 40, 'out_expo'), (5.4, (12.2, -8.4, -9.4), (15.4, -15, -1.4), 60, 'inout_sine'), (9.0, (12.0, -8.6, -9.4), (15.4, -15, -1.4), 60), (13, *FP_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.2, 1.4, 0, 0, 'out_expo'], [4.6, .4, 0, 0, 'inout_sine'], [6.2, -1.2, 0, 0, 'out_quad'], [12, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [2.6, 0, .8, 0, 'out_quad'], [6.2, 0, -1.8, 0, 'inout_quad'], [9, 0, -1.4, 0], [13, 0, 0, 0, 'inout_sine']])
    return c


def dash_bl():
    """斜め後ろ・左。右足で突き放し、左肩から低く抜ける。左足で受け、右脚を前へ長く残して半身のまま滑る。"""
    c = Clip('player/dash_bl', 13, mask='full', fade=(.6, 4), air=True)
    c.key(0, STANCE, hips=(-6, -12, 12), hips_pos=(-1.4, -5.4, 1.0), torso=(-17, 0, 4), chest=(-14, 0, 4), head=(34, 12, -14), arm_r=(20, 0, 26), arm_l=(20, 0, -34), foot_r=(5.0, 0, -2.6, -8, 10), foot_l=(-3.4, 1.0, 1.0, 0, 20))
    c.key(1.2, hips=(18, -24, 34), hips_pos=(-3.8, -3.2, 3.0), torso=(-17, 0, 6), chest=(-18, 0, 6), head=(18, 14, -40), arm_r=(52, 0, 50), forearm_r=(16, 0, 0), arm_l=(4, 0, -66), forearm_l=(14, 0, 0), hand_l=(0, 0, 10), hand_r=(-8, 0, 0),
          foot_r=(9.6, 1.6, -9.6, -26, 12), foot_l=(-6.2, 4.6, 1.4, -4, 26), knee_r=4, knee_l=30, ease='out_expo')
    c.key(3.0, hips=(14, -26, 36), hips_pos=(-4.2, -2.0, 2.6), torso=(-20, 0, 6), chest=(-20, 0, 6), head=(26, 16, -42), arm_r=(44, 0, 62), arm_l=(-8, 0, -70), hand_l=(0, 0, 18), foot_r=(10.0, 5.0, -8.8, -16, 14), foot_l=(-8.4, 2.6, 3.4, 0, 34), ease='out_sine')
    c.key(5.2, hips=(-20, -28, 14), hips_pos=(-2.4, -7.6, 1.6), torso=(-20, -4, 2), chest=(-17, -4, 0), head=(50, 34, -14), arm_r=(20, 0, 56), forearm_r=(20, 0, 0), arm_l=(-14, 0, -52), forearm_l=(20, 0, 0), hand_l=(0, 0, 6), foot_r=(6.6, .4, -8.6, 14, 6), foot_l=(-7.0, 0, 3.6, -6, 44), knee_r=6, knee_l=44, ease='inout_sine')
    c.key(8.4, hips=(-22, -28, 4), hips_pos=(-1.4, -7.4, 1.4), torso=(-18, -4, 0), chest=(-16, -4, -2), head=(50, 36, -4), arm_r=(24, 0, 40), forearm_r=(36, 0, 0), arm_l=(-26, 0, -40), forearm_l=(34, 0, 0), hand_l=(0, 0, 0), foot_r=(5.4, 0, -7.4, 8, 10), foot_l=(-6.0, 0, 3.8, -6, 42), ease='inout_sine')
    c.key(13, STANCE, hips_pos=(0, -2.2, .2), foot_r=(3.4, 0, 3.0, 0, 30), foot_l=(-3.0, 0, -3.0, 0, 8), ease='inout_sine')
    c.lag(arm_r=.6, arm_l=.3, hand_l=.6, head=.2)
    c.hits = (1.2, 5.4)
    c.view('l', [(0, *FP_L), (1.3, (-13.2, -7.9, -11.6), (-14.4, -16, -2), 70, 'out_expo'), (5.6, (-13.4, -9.4, -10.4), (-14.8, -17, -2), 78, 'inout_sine'), (13, *FP_L, 'inout_sine')])
    c.view('r', [(0, *FP_R), (1.4, (9.6, -6.4, -12.2), (13, -14, -3), 40, 'out_expo'), (5.6, (8.8, -7.8, -12.0), (12, -15, -3), 30, 'inout_sine'), (13, *FP_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.2, 1.0, 0, 0, 'out_expo'], [6, -.8, 0, 0, 'inout_sine'], [12, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [5.4, 0, -1.6, 0, 'inout_quad'], [8.4, 0, -1.4, 0], [12, 0, 0, 0, 'inout_sine']])
    return c


# ---------------------------------------------------------------- 宙

TUCK = dict(torso=(-28, 0, 0), chest=(-26, 0, 0), head=(4, 0, 0), arm_r=(58, 0, 2), arm_l=(58, 0, -2), forearm_r=(64, 0, 0), forearm_l=(64, 0, 0), leg_r=(108, 0, 6), leg_l=(102, 0, -6), shin_r=(-134, 0, 0), shin_l=(-128, 0, 0),
            hand_r=(0, 0, 0), hand_l=(0, 0, 0))


def dash_air_f():
    """宙の瞬身・前。両腕を体へ添えた一本の矢になり、進む軸のまわりを一回ひねって抜ける。"""
    c = Clip('player/dash_air_f', 11, mask='full', fade=(.8, 4), air=True)
    arrow = dict(torso=(-7, 0, 0), chest=(-6, 0, 0), head=(46, 0, 0), arm_r=(-12, 0, 5), forearm_r=(6, 0, 0), arm_l=(-12, 0, -5), forearm_l=(6, 0, 0), hand_r=(-10, 0, 0), hand_l=(-10, 0, 0),
                 leg_r=(-4, 0, 1), shin_r=(-14, 0, 0), leg_l=(-10, 0, -1), shin_l=(-4, 0, 0), ankle_r=(-50, 0, 0), ankle_l=(-54, 0, 0))
    c.key(0, AIR, hips=(-34, 0, 0), hips_pos=(0, 1, 0), arm_r=(20, 0, 24), arm_l=(20, 0, -24), leg_r=(60, 0, 3), leg_l=(30, 0, -3), ankle_r=(-30, 0, 0), ankle_l=(-30, 0, 0), head=(30, 0, 0))
    c.key(1.3, arrow, hips=(-76, 0, 40), hips_pos=(0, 2.4, -2), ease='out_quad')
    c.key(5.2, arrow, hips=(-74, 0, 325), hips_pos=(0, 2.2, -2), arm_r=(-16, 0, 10), arm_l=(-16, 0, -10), ease='inout_sine')
    c.key(7.6, AIR, hips=(-32, 0, 360), hips_pos=(0, .6, -.6), torso=(-12, 0, 0), head=(34, 0, 0), arm_r=(-34, 0, 48), arm_l=(-34, 0, -48), forearm_r=(18, 0, 0), forearm_l=(18, 0, 0), leg_r=(46, 0, 5), shin_r=(-70, 0, 0), leg_l=(-6, 0, -4), shin_l=(-40, 0, 0), ankle_r=(-20, 0, 0), ankle_l=(-34, 0, 0), ease='out_sine')
    c.key(11, AIR, hips=(-10, 0, 360), ankle_r=(-20, 0, 0), ankle_l=(-30, 0, 0), ease='inout_sine')
    c.wrap('hips', 10.9, (0, 0, -360))
    c.lag(arm_r=.4, arm_l=.4, head=.2)
    _swept(c, 1.3, 5.4, 9.5)
    c.cam(rot=[[0, 0, 0, 0], [1.4, -1.2, 0, 0, 'out_expo'], [8, 0, 0, 0, 'inout_sine']])
    return c


def dash_air_l():
    """宙の瞬身・左。膝を抱え、左へ体ごと一回転して抜ける。顔はずっと前を向く。"""
    c = Clip('player/dash_air_l', 11, mask='full', fade=(.8, 4), air=True)
    c.key(0, AIR, hips=(-8, 0, 24), hips_pos=(-1, 1, 0), arm_r=(10, 0, 70), arm_l=(20, 0, -50), leg_r=(20, 0, 14), leg_l=(60, 0, -4))
    c.key(1.4, TUCK, hips=(-8, 0, 92), hips_pos=(-1, 4.6, 0), leg_r=(84, 0, 10), shin_r=(-100, 0, 0), ease='out_quad')
    c.key(4.4, TUCK, hips=(-8, 0, 286), hips_pos=(-1, 5.0, 0), ease='linear')
    c.key(6.6, AIR, hips=(-10, 6, 352), hips_pos=(0, 1.0, 0), torso=(-14, 0, -3), chest=(-10, 0, -3), head=(24, -6, 4), arm_r=(-16, 0, 72), arm_l=(-22, 0, -58), forearm_r=(18, 0, 0), forearm_l=(24, 0, 0), leg_r=(18, 0, 20), shin_r=(-38, 0, 0), leg_l=(62, 0, -8), shin_l=(-92, 0, 0), ease='out_sine')
    c.key(11, AIR, hips=(-4, 0, 360), ease='inout_sine')
    c.wrap('hips', 10.9, (0, 0, -360))
    c.lag(arm_r=.35, arm_l=.35, head=.2)
    c.view('l', [(0, *FP_L), (1.3, (-13.2, -7.4, -12.2), (-14.2, -16, -2.6), 70, 'out_expo'), (4.4, (-13.0, -8.2, -11.8), (-14.2, -16, -2.6), 74), (9.6, *FP_L, 'inout_sine')])
    c.view('r', [(0, *FP_R), (1.4, *GONE_R, 'out_expo'), (4.6, *GONE_R), (9.6, *FP_R, 'inout_sine')])
    return c


def dash_air_b():
    """宙の瞬身・後ろ。膝を抱えて後ろへ一回転し、体を開いて抜ける。"""
    c = Clip('player/dash_air_b', 12, mask='full', fade=(.8, 4), air=True)
    c.key(0, AIR, hips=(16, 0, 0), hips_pos=(0, 1, 0), arm_r=(100, 0, 20), arm_l=(100, 0, -20), leg_r=(40, 0, 3), leg_l=(20, 0, -3), head=(-6, 0, 0))
    c.key(1.5, TUCK, hips=(86, 0, 0), hips_pos=(0, 5.2, 0), head=(-16, 0, 0), ease='out_quad')
    c.key(5.0, TUCK, hips=(270, 0, 0), hips_pos=(0, 5.6, 0), head=(-16, 0, 0), ease='linear')
    c.key(7.6, AIR, hips=(350, 0, 0), hips_pos=(0, .8, 0), torso=(-12, 0, 0), chest=(-8, 0, 0), head=(26, 0, 0), arm_r=(-20, 0, 62), arm_l=(-20, 0, -62), forearm_r=(20, 0, 0), forearm_l=(20, 0, 0), leg_r=(40, 0, 6), shin_r=(-70, 0, 0), leg_l=(8, 0, -6), shin_l=(-44, 0, 0), ease='out_sine')
    c.key(12, AIR, hips=(360, 0, 0), ease='inout_sine')
    c.wrap('hips', 11.9, (-360, 0, 0))
    c.lag(arm_r=.4, arm_l=.4, head=.2)
    c.view('l', [(0, *FP_L), (1.4, (-9.4, -4.6, -13.0), (-12.5, -12, -4), 40, 'out_expo'), (10, *FP_L, 'inout_sine')])
    c.view('r', [(0, *FP_R), (1.4, (9.8, -5.0, -12.0), (13, -13, -3), 40, 'out_expo'), (10, *FP_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.4, 1.6, 0, 0, 'out_expo'], [8, 0, 0, 0, 'inout_sine']])
    return c


# ---------------------------------------------------------------- 踏ん張り

def dash_tome():
    """前へ走り切って止まる。体を半身に開き、左足を突っ張って腰を後ろへ残す。低いまま足で地を削り、勢いが消えてから立ち上がる。"""
    c = Clip('player/dash_tome', 14, mask='full', fade=(1.4, 4), air=True)
    c.key(0, hips=(-20, -18, 0), hips_pos=(0, -5.6, 1.0), torso=(-14, -4, 0), chest=(-10, -4, 0), head=(40, 22, 0), arm_r=(-20, 0, 40), forearm_r=(20, 0, 0), arm_l=(10, 0, -34), forearm_l=(24, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0),
          foot_r=(3.2, .6, 3.4, -16, 40), foot_l=(-2.8, .8, -7.2, 18, 4), knee_r=20, knee_l=6)
    c.key(1.8, hips=(10, -46, -6), hips_pos=(1.0, -7.4, 4.2), torso=(-14, -6, 4), chest=(-10, -8, 4), head=(12, 56, 4), arm_r=(-24, 0, 62), forearm_r=(14, 0, 0), arm_l=(38, 0, -52), forearm_l=(16, 0, 0), hand_l=(-24, 0, 0), foot_r=(4.8, 0, 5.2, -6, 62), foot_l=(-3.2, 0, -10.6, 9, 30), knee_r=32, knee_l=8, ease='out_quart')
    c.key(5.4, hips=(7, -46, -5), hips_pos=(.9, -7.9, 3.4), torso=(-14, -6, 4), chest=(-10, -8, 3), head=(14, 56, 3), arm_r=(-30, 0, 54), forearm_r=(24, 0, 0), arm_l=(34, 0, -44), forearm_l=(26, 0, 0), hand_l=(-18, 0, 0), foot_r=(4.8, 0, 4.8, -6, 62), foot_l=(-3.2, 0, -9.8, 6, 30), ease='inout_sine')
    c.key(8.0, hips=(-4, -36, -2), hips_pos=(.4, -6.4, 1.4), torso=(-12, -6, 0), chest=(-9, -8, 0), head=(22, 46, 0), arm_r=(-20, 0, 34), forearm_r=(40, 0, 0), arm_l=(30, 0, -28), forearm_l=(44, 0, 0), hand_l=(0, 0, 0), foot_r=(4.4, 0, 4.4, 0, 50), foot_l=(-3.0, 0, -7.0, 0, 18), knee_r=24, knee_l=10, ease='inout_sine')
    c.key(14, STANCE, ease='inout_sine')
    c.lag(arm_r=.8, arm_l=.6, head=.3)
    c.drag = True
    c.view('l', [(0, *BACK_L), (2.4, (-10.2, -6.4, -12.6), (-13, -14, -3), 48, 'out_quad'), (6, (-9.8, -7.0, -12.4), (-13, -14, -3), 46), (13, *FP_L, 'inout_sine')])
    c.view('r', [(0, *BACK_R), (2.4, (12.6, -7.6, -9.6), (15.4, -14.5, -1.4), 60, 'out_quad'), (6, (12.2, -8.0, -9.8), (15.4, -14.5, -1.4), 60), (13, *FP_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [2, 1.6, 0, 0, 'out_quart'], [6, .8, 0, 0], [13, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [2.2, 0, -1.8, 0, 'out_quart'], [6, 0, -1.6, 0], [13, 0, 0, 0, 'inout_sine']])
    return c


def dash_tome_l():
    """左へ走り切って止まる。左足を横へ突っ張り、体は来た側へ倒して釣り合う。右手が地をかすめる。"""
    c = Clip('player/dash_tome_l', 13, mask='full', fade=(1.2, 4), air=True)
    c.key(0, hips=(-14, 0, 16), hips_pos=(-2.6, -7.0, 0), torso=(-13, 0, 3), chest=(-11, 0, 2), head=(30, 0, -16), arm_r=(-24, 0, 60), forearm_r=(20, 0, 0), arm_l=(6, 0, -56), forearm_l=(22, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0),
          foot_r=(8.0, .4, 3.0, -12, 34), foot_l=(-9.0, .4, -2.2, 0, 34), knee_r=26, knee_l=36)
    c.key(1.9, hips=(-15, -8, -20), hips_pos=(2.6, -7.8, .6), torso=(-14, -4, -8), chest=(-12, -5, -7), head=(32, 16, 30), arm_r=(16, 0, 40), forearm_r=(8, 0, 0), hand_r=(0, 0, -16), arm_l=(6, 0, -84), forearm_l=(16, 0, 0), foot_r=(6.4, 0, 3.6, -4, 44), foot_l=(-10.8, 0, -2.6, 0, 40), knee_r=36, knee_l=14, ease='out_quart')
    c.key(5.2, hips=(-15, -10, -16), hips_pos=(2.0, -8.0, .6), torso=(-14, -4, -7), chest=(-12, -5, -6), head=(32, 18, 25), arm_r=(20, 0, 36), forearm_r=(12, 0, 0), arm_l=(2, 0, -70), forearm_l=(26, 0, 0), foot_r=(6.2, 0, 3.6, -4, 44), foot_l=(-10.0, 0, -2.6, 0, 38), ease='inout_sine')
    c.key(13, STANCE, ease='inout_sine')
    c.lag(arm_r=.5, arm_l=.8, head=.3)
    c.drag = True
    c.view('l', [(0, (-13.0, -9.0, -12.0), (-14, -16, -3), 74), (2.2, (-11.8, -6.2, -12.6), (-14, -14, -3), 60, 'out_quad'), (5.4, (-11.2, -6.8, -12.4), (-14, -14, -3), 56), (12, *FP_L, 'inout_sine')])
    c.view('r', [(0, *GONE_R), (2.2, (9.2, -10.2, -11.4), (12, -18, -3.4), 20, 'out_quad'), (5.4, (9.0, -10.0, -11.4), (12, -18, -3.4), 24), (12, *FP_R, 'inout_sine')])
    c.cam(pos=[[0, 0, 0, 0], [2.2, 0, -1.6, 0, 'out_quart'], [5.4, 0, -1.4, 0], [12, 0, 0, 0, 'inout_sine']])
    return c


ALL = [dash_f, dash_fl, dash_l, dash_bl, dash_b, dash_air_f, dash_air_l, dash_air_b, dash_tome, dash_tome_l]
FLIP = {'dash_fl': 'dash_fr', 'dash_l': 'dash_r', 'dash_bl': 'dash_br', 'dash_air_l': 'dash_air_r', 'dash_tome_l': 'dash_tome_r'}


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
        if f.__name__ in FLIP:
            b = 'player/' + FLIP[f.__name__]
            out[b] = c.mirrored(b)
    return out
