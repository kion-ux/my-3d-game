"""術の構え 第2組: 召喚・瞳・巻物・握り・印の十字・大物を扱う型・静かな型。書き方の約束は clips_kamae.py と同じ。"""
import math

import numpy as np

from .clips_cast import cast, low_holds
from .clips_kamae import BASE, END, finish, fp, off
from .poses import *

HIDE = off(0)[1:4]


# ================================================================ 召喚・拳・握り

def cast_summon():
    """跳び上がって体ごと右の掌を地へ叩き込む。左腕は反動で高く跳ね、右脚が横へ長く流れる。"""
    c = cast('cast_summon', 32, mask='full', fade=(.5, 6))
    c.key(0, BASE, hips=(-8, -10, 0), hips_pos=(0, -4.2, .4), torso=(-10, -6, 0), chest=(-10, -8, 0), look=(-6, 0, 0), foot_r=(3.2, 0, 2.6, 0, 28), foot_l=(-2.8, 0, -3.0, 0, 8), knee_r=16, knee_l=14,
          aim_r=(.30, -.70, -.70), forearm_r=(50, 0, 0), aim_l=(-.20, -.40, -1), forearm_l=(56, 0, 0), plant_r=(.6, 5, -9), plantw_r=0)
    c.set(2.2, 'out_cubic', hips=(16, -28, 0), hips_pos=(0, 3.6, .6), torso=(12, -10, 0), chest=(14, -22, -6), look=(-14, 0, 0), aim_r=(.22, 1, .18), forearm_r=(34, 0, 0), aim_l=(-.35, .10, -1), forearm_l=(20, 0, 0),
          foot_r=(4.0, 4.6, 4.6, -40, 30), foot_l=(-2.8, 5.6, -.6, -20, 6))
    low = dict(BASE, hips=(-34, 26, 0), hips_pos=(1.4, -8.0, 1.6), torso=(-20, 14, 4), chest=(-20, 20, 8), look=(-26, -4, 4), foot_r=(10.4, .9, 5.4, -14, 62), foot_l=(-4.6, 0, -5.4, 0, 14), knee_r=-14, knee_l=30,
               aim_r=(-.20, -1, -.42), forearm_r=(4, 0, 0), aim_l=(-.95, .62, .62), forearm_l=(22, 0, 0), elbow_l=0, plant_r=(1.6, 2.7, -9.0), plantw_r=1)
    c.key(4.4, low, ease='in_cubic')
    c.set(5.4, 'out_quad', hips_pos=(1.4, -7.2, 1.6), chest=(-15, 20, 8), torso=(-17, 14, 4), aim_l=(-.90, .85, .55))
    c.set(7.4, 'inout_sine', hips_pos=(1.4, -7.9, 1.6), chest=(-20, 20, 8), torso=(-20, 14, 4), look=(-20, -4, 4), aim_l=(-.95, .58, .70))
    c.set(12, 'inout_sine', look=(6, 0, 4), chest=(-17, 21, 8))
    c.key(18, low, look=(9, 0, 4), hips_pos=(1.4, -7.6, 1.5), chest=(-16, 22, 8), aim_l=(-.95, .48, .75), ease='inout_sine')
    c.key(32, END, foot_r=(3.6, 0, 3.4, 0, 30), foot_l=(-3.2, 0, -3.6, 0, 8), plant_r=(4.4, 8, -7), plantw_r=0, ease='inout_cubic')
    c.tremble(.7, 4.5, 10, bones=('chest', 'torso'))
    c.lag(look=-.3)
    fp(c, 'r', (0, (5.0, -8.0, -10), (9.4, -13.6, -3.4), 30), (2.2, (7.6, 1.0, -9.4), (11.4, -7, -3.2), 40, 'out_cubic'), (4.4, (2.4, -6.6, -12.4), (7.8, -10.2, -4.8), 92, 'in_cubic'), (5.4, (2.4, -6.2, -12.4), (7.8, -9.9, -4.8), 92, 'out_quad'), (18, (2.4, -6.9, -12.2), (7.8, -10.5, -4.6), 92, 'inout_sine'), off(29))
    fp(c, 'l', (0, (5.0, -8.0, -10), (9.4, -13.6, -3.4), 30), (2.2, (7.4, -5.0, -11.4), (10.8, -11.6, -4), 60, 'out_cubic'), (4.2, *HIDE, 'in_cubic'), off(29))
    c.cam(rot=[[0, -.6, 0, 0], [2.2, 3.0, -.6, .8, 'out_cubic'], [4.4, -5.0, .4, -1.6, 'in_cubic'], [6, -1.2, 0, .8, 'out_quad'], [8, -2.6, 0, -.3, 'inout_sine'], [18, -1.4, 0, 0, 'inout_sine'], [29, 0, 0, 0, 'inout_sine']])
    c.ev([1.0, 'sound:taijutsu.whoosh_heavy'], [4.4, 'shake:0.5'], [4.4, 'sound:taijutsu.land'], [4.5, 'fx:core/step_dust@root'])
    return c


def cast_fist():
    """腰から捻り上げる渾身の右拳。踏み込んだ右足の真上を、拳が斜め上へ抜ける。"""
    c = cast('cast_fist', 22, mask='full', fade=(.5, 5))
    c.key(0, BASE, hips=(-6, -26, 0), hips_pos=(0, -3.6, 1.6), torso=(-8, -14, 0), chest=(-8, -26, -4), look=(0, 0, 0), foot_r=(3.4, 0, 5.4, 0, 40), foot_l=(-2.8, 0, -4.0, 0, 6),
          aim_r=(.55, -.60, .10), forearm_r=(98, 0, 0), aim_l=(-.05, .12, -1), forearm_l=(26, 0, 0))
    c.set(1.8, 'out_quad', hips=(-10, -40, 0), hips_pos=(.6, -5.6, 2.8), chest=(-12, -38, -8), aim_r=(.62, -.62, .70), forearm_r=(104, 0, 0), aim_l=(.10, .20, -1))
    c.key(3.4, BASE, hips=(-8, 44, 0), hips_pos=(.2, -4.2, -5.0), torso=(-2, 18, 4), chest=(4, 30, 10), look=(8, 0, 6), foot_r=(2.6, 0, -9.4, 0, 0), foot_l=(-3.2, 0, 4.4, -30, 40), knee_l=4,
          aim_r=(-.10, .56, -1), forearm_r=(6, 0, 0), arm_r_pos=(0, .8, -1.8), aim_l=(-.42, -.80, .55), forearm_l=(104, 0, 0), ease='out_expo')
    c.hold(3.4, 10, dict(hips_pos=(0, .4, -.4), chest=(2, 3, 1), aim_r=(0, .10, 0)))
    c.key(22, END, hips_pos=(0, -1.8, -4.2), foot_r=(3.0, 0, -.8, 0, 30), foot_l=(-2.6, 0, -7.4, 0, 4), arm_r_pos=(0, 0, 0), ease='inout_sine')
    c.tremble(.7, 3.4, 9, bones=('chest', 'arm_r'))
    finish(c)
    fp(c, 'r', (0, (6.8, -7.2, -8.4), (10.8, -13, -2), 10), (1.8, (7.8, -8.4, -7), (11.6, -14, -1), 0, 'out_quad'), (3.4, (4.8, -4.4, -14.6), (9.4, -10.4, -5), 60, 'out_expo'), (10, (4.8, -3.9, -14.8), (9.4, -10, -5.1), 58, 'out_sine'), off(20))
    fp(c, 'l', (0, (5.8, -6.2, -12), (9.6, -12, -4), 70), (1.8, (5.4, -5.8, -12.6), (9.4, -11.8, -4.2), 76, 'out_quad'), (3.2, *HIDE, 'out_expo'), off(20))
    c.cam(rot=[[0, 0, 0, 0], [1.8, -.8, -1.6, 1.0, 'out_quad'], [3.4, 2.2, 1.6, -1.6, 'out_expo'], [10, .8, .3, -.3, 'inout_sine'], [21, 0, 0, 0, 'inout_sine']])
    c.ev([2.2, 'sound:taijutsu.whoosh_heavy'], [3.2, 'fx:core/step_dust@root'], [3.3, 'shake:0.3'])
    return c


def cast_grip():
    """遠くの獲物へ腕を伸ばし、握って引き寄せる。伸ばす(2.6)と握る(6)の二拍。"""
    c = cast('cast_grip', 26, fade=(.5, 6))
    c.key(0, BASE, hips=(2, -14, 0), hips_pos=(0, -2.4, 1.0), torso=(0, -8, 0), chest=(2, -16, 0), look=(0, 0, 0), foot_r=(3.4, 0, 3.8, 0, 32), foot_l=(-2.8, 0, -4.0, 0, 6),
          aim_r=(.40, -.20, -.70), forearm_r=(88, 0, 0), aim_l=(-.30, -.60, -.60), forearm_l=(66, 0, 0))
    c.set(1.2, 'out_quad', hips_pos=(0, -2.8, 1.8), chest=(4, -24, 0), aim_r=(.55, -.10, -.45), forearm_r=(100, 0, 0))
    c.key(2.6, BASE, hips=(-14, 20, 0), hips_pos=(0, -4.4, -3.6), torso=(-10, 12, 0), chest=(-8, 22, 0), look=(0, 0, 0), foot_r=(3.4, 0, 6.6, -26, 28), foot_l=(-2.8, 0, -8.0, 0, 2),
          aim_r=(.06, .34, -1), forearm_r=(2, 0, 0), arm_r_pos=(0, .4, -2.0), aim_l=(-.55, -.65, .50), forearm_l=(64, 0, 0), ease='out_expo')
    c.set(4.6, 'out_sine', chest=(-9, 25, 0), aim_r=(.04, .40, -1))
    # 握る: 肘を引き、拳を顔の前へ立てる
    c.key(6.2, BASE, hips=(-4, -12, 0), hips_pos=(0, -5.6, .6), torso=(-8, -8, 0), chest=(-10, -18, -6), look=(-6, 0, -6), foot_r=(3.4, 0, 6.6, -10, 32), foot_l=(-2.8, 0, -8.0, 0, 2), knee_r=20, knee_l=16,
          aim_r=(.52, .10, -1), forearm_r=(92, 0, 0), elbow_r=-20, arm_r_pos=(.3, 0, .4), aim_l=(-.20, -.30, -.95), forearm_l=(94, 0, 0), elbow_l=30, ease='out_back')
    c.hold(6.2, 15, dict(hips_pos=(0, -.4, .3), chest=(-3, -4, 0), aim_r=(.04, -.10, .08)))
    c.key(26, END, arm_r_pos=(0, 0, 0), ease='inout_sine')
    c.tremble(1.0, 6.2, 15, bones=('chest', 'arm_r', 'forearm_r', 'head'))
    finish(c, 1.0, forearm_r=.3)
    fp(c, 'r', (0, (6.2, -6.4, -8.8), (10.6, -12.4, -2.4), 40), (1.2, (6.8, -6.6, -8), (11, -12.6, -1.8), 40, 'out_quad'), (2.6, (5.4, -4.8, -14.8), (9.8, -10.6, -5), 86, 'out_expo'), (4.6, (5.2, -4.4, -15.2), (9.6, -10.2, -5.2), 88, 'out_sine'), (6.2, (7.6, -4.6, -10), (10.4, -12.8, -4.6), -10, 'out_back'), (15, (7.8, -4.8, -9.6), (10.6, -13, -4.4), -16, 'out_sine'), off(24))
    fp(c, 'l', (0, (6.6, -8, -9.4), (10.6, -14, -3), 40), (2.4, *HIDE, 'out_quad'), (4.6, *HIDE), (6.2, (7.4, -8.2, -10), (11.6, -13.6, -3.4), 40, 'out_cubic'), (15, (7.4, -8.4, -9.8), (11.6, -13.8, -3.4), 40, 'out_sine'), off(24))
    c.cam(rot=[[0, 0, 0, 0], [1.2, .4, -.6, .4, 'out_quad'], [2.6, -.8, .8, -.6, 'out_expo'], [4.6, -.6, .6, -.4], [6.2, 1.4, -1.0, 1.4, 'out_back'], [15, .4, -.3, .4, 'inout_sine'], [25, 0, 0, 0, 'inout_sine']])
    c.ev([5.2, 'sound:taijutsu.whoosh_light'])
    return c


# ================================================================ 瞳

EY = dict(BASE, hips=(3, -14, 0), hips_pos=(.7, -.7, .8), torso=(-2, -6, 3), chest=(-8, -8, 4), look=(-9, 4, 13), foot_r=(2.8, 0, 2.8, 0, 36), foot_l=(-2.2, 0, -2.6, 0, 8), knee_r=6, knee_l=6,
          aim_l=(.42, .36, -1), forearm_l=(78, 0, 0), elbow_l=62, aim_r=(.34, -1, .16), forearm_r=(16, 0, 0))
EY_L, EY_R = ((7.0, -4.4, -10.4), (13.4, -8.4, -4.0), 90), HIDE


def cast_eye_hold():
    """首を傾げ、片腕で顔の半分を隠したまま、ゆっくり相手へ身を乗り出しては引く。"""
    c = cast('cast_eye_hold', 64, 'loop', fade=(4, 2))
    c.key(0, EY)
    c.set(32, 'inout_sine', hips=(-3, -12, 0), hips_pos=(.4, -1.2, -.6), torso=(-6, -4, 3), chest=(-13, -6, 5), look=(-13, 6, 16), aim_r=(.40, -1, .30))
    c.key(64, EY, ease='inout_sine')
    fp(c, 'l', (0, *EY_L), (32, (7.4, -4.8, -10.2), (13.6, -8.8, -3.8), 90, 'inout_sine'), (64, *EY_L, 'inout_sine'))
    fp(c, 'r', (0, *EY_R), (64, *EY_R))
    c.cam(rot=[[0, 0, 0, 1.6], [32, -.6, 0, 2.6, 'inout_sine'], [64, 0, 0, 1.6, 'inout_sine']])
    return c


def cast_eye():
    """伏せた顔をゆらりと上げ、左の前腕を顔の前へ滑らせる。片目だけが覗く。静かな威圧。"""
    c = cast('cast_eye', 34, fade=(1, 8))
    c.key(0, BASE, hips=(-2, -10, 0), hips_pos=(0, -1.6, .2), torso=(-6, -4, 0), chest=(-12, -4, 0), look=(-16, 0, -4), foot_r=(2.8, 0, 2.8, 0, 36), foot_l=(-2.2, 0, -2.6, 0, 8),
          aim_l=(.10, -.30, -1), forearm_l=(80, 0, 0), elbow_l=40, aim_r=(-.05, -.60, -.85), forearm_r=(60, 0, 0))
    c.set(1.6, 'out_quad', look=(-30, -4, -8), chest=(-17, -2, 0), hips_pos=(0, -2.2, .4), aim_l=(.20, -.34, -1), aim_r=(.10, -.85, -.5))
    c.key(4.2, EY, look=(-4, 4, 15), chest=(-3, -9, 4), ease='out_cubic')
    c.key(12, EY, hips_pos=(.6, -1.0, .2), chest=(-9, -8, 4), look=(-10, 5, 14), ease='inout_sine')
    c.key(22, EY, hips=(-3, -12, 0), hips_pos=(.4, -1.3, -.8), torso=(-6, -4, 3), chest=(-13, -6, 5), look=(-13, 6, 17), aim_r=(.42, -1, .26), ease='inout_sine')
    c.key(34, END, ease='inout_sine')
    c.steps(hold=False).lag(aim_l=.4, forearm_l=.7, aim_r=.6, forearm_r=.8)
    fp(c, 'l', (0, (4.0, -7.0, -10), (10.4, -11.6, -3.6), 70), (1.6, (3.4, -7.4, -9.4), (10.2, -11.8, -3.2), 80, 'out_quad'), (4.2, *EY_L, 'out_cubic'), (12, (7.1, -4.6, -10.3), (13.4, -8.5, -4), 90, 'inout_sine'), (22, (7.5, -5.0, -10), (13.6, -8.9, -3.8), 90, 'inout_sine'), off(32))
    fp(c, 'r', (0, (4.4, -8, -10), (9.4, -14, -3.6), 40), (3.0, *HIDE, 'inout_sine'), off(32))
    c.cam(rot=[[0, -.6, 0, 0], [1.6, -1.6, 0, -.6, 'out_quad'], [4.2, .6, 0, 1.8, 'out_cubic'], [12, 0, 0, 1.6, 'inout_sine'], [22, -.8, 0, 2.6, 'inout_sine'], [32, 0, 0, 0, 'inout_sine']])
    return c


# ================================================================ 巻物・筆・言霊・こね

def cast_scroll():
    """左腰で合わせた手を一気に右上へ引き、長い巻物を開く(3)。続けて開いた紙へ右手の刀印を打つ(9)。"""
    c = cast('cast_scroll', 28, fade=(.5, 6))
    c.key(0, BASE, hips=(-4, 16, 0), hips_pos=(0, -2.6, .4), torso=(-6, 10, 0), chest=(-6, 16, 4), look=(-4, 0, 0), foot_r=(3.0, 0, -3.0, 0, 10), foot_l=(-3.2, 0, 3.4, 0, 44),
          aim_r=(-.75, -.45, -.80), forearm_r=(40, 0, 0), elbow_r=60, aim_l=(-.05, -.62, -.90), forearm_l=(60, 0, 0))
    c.set(1.6, 'out_quad', hips=(-8, 28, 0), hips_pos=(-.8, -3.8, .6), chest=(-10, 26, 8), look=(-8, 4, 0), aim_r=(-.92, -.52, -.62), aim_l=(-.25, -.72, -.70))
    c.key(3.2, BASE, hips=(2, -22, -4), hips_pos=(1.4, -3.4, -.6), torso=(4, -12, -4), chest=(8, -20, -10), look=(0, -4, 6), foot_r=(5.0, 0, -4.0, 0, 26), foot_l=(-4.4, 0, 4.4, -8, 40),
          aim_r=(1, .52, -.40), forearm_r=(8, 0, 0), elbow_r=30, arm_r_pos=(.6, .5, 0), aim_l=(-.92, -.34, -.60), forearm_l=(16, 0, 0), elbow_l=0, ease='out_expo')
    c.set(6.4, 'out_sine', aim_r=(1, .62, -.28), chest=(10, -24, -11), look=(-4, -6, 7))
    c.set(7.6, 'inout_sine', aim_r=(.50, 1, -.45), forearm_r=(60, 0, 0), chest=(10, -22, -6), look=(-10, 0, 2), hips_pos=(1.0, -2.6, -.2))
    c.key(9.0, BASE, hips=(-12, 6, 0), hips_pos=(0, -5.4, -1.8), torso=(-14, 4, 0), chest=(-16, 8, 0), look=(-16, 0, 0), foot_r=(5.0, 0, -4.0, 0, 26), foot_l=(-4.4, 0, 4.4, -14, 40), knee_r=22, knee_l=18,
          aim_r=(-.22, -.22, -1), forearm_r=(12, 0, 0), elbow_r=0, arm_r_pos=(0, 0, -1.0), aim_l=(-.05, -.60, -.85), forearm_l=(40, 0, 0), ease='in_quad')
    c.hold(9.0, 16, dict(chest=(4, 0, 0), look=(12, 0, 0), hips_pos=(0, .8, 0)))
    c.key(28, END, foot_r=(3.2, 0, 2.6, 0, 30), foot_l=(-2.8, 0, -2.8, 0, 6), arm_r_pos=(0, 0, 0), ease='inout_sine')
    c.tremble(.6, 9, 12, bones=('chest', 'arm_r'))
    finish(c)
    fp(c, 'r', (0, (-1.4, -6.8, -10.4), (6.6, -11, -4), 90), (1.6, (-3.0, -7.4, -9.8), (5.6, -11.6, -3.6), 94, 'out_quad'), (3.2, (9.8, -3.8, -11.6), (14, -9, -3), 70, 'out_expo'), (6.4, (10.2, -3.4, -11.2), (14.2, -8.8, -2.8), 66, 'out_sine'), (7.6, (6.4, -.4, -11.6), (10.4, -8.8, -4.6), 40, 'inout_sine'), (9.0, (2.6, -6.6, -13), (8.2, -11, -5), 90, 'in_quad'), (16, (2.8, -6.8, -12.8), (8.4, -11.2, -5), 90, 'out_sine'), off(26))
    fp(c, 'l', (0, (5.4, -7.6, -10.6), (9.8, -13.4, -3.8), 30), (1.6, (6.0, -8.0, -10.2), (10.2, -13.8, -3.6), 30, 'out_quad'), (3.2, (8.8, -6.0, -11.4), (13, -11.6, -3.4), 20, 'out_expo'), (7.6, (8.4, -6.2, -11.6), (12.6, -11.8, -3.6), 20, 'inout_sine'), (9, (6.0, -8.0, -11.4), (10.6, -13.4, -4), -40, 'in_quad'), (16, (6.0, -8.2, -11.2), (10.6, -13.6, -4), -40, 'out_sine'), off(26))
    c.cam(rot=[[0, -.4, .4, -.4], [1.6, -1.0, 1.0, -1.0, 'out_quad'], [3.2, .8, -1.2, 1.4, 'out_expo'], [7.6, 1.2, -.4, .4, 'inout_sine'], [9, -2.6, 0, -.4, 'in_quad'], [11, -.8, 0, 0, 'out_quad'], [26, 0, 0, 0, 'inout_sine']])
    c.ev([1.8, 'sound:taijutsu.whoosh_light'], [9, 'shake:0.2'])
    return c


def cast_brush():
    """片膝で巻物を開き、筆を走らせる。五画を身体ごと書き、筆を払い上げて刀印(31)。"""
    c = cast('cast_brush', 46, fade=(1, 7))
    kn = dict(BASE, hips=(-14, -14, 0), hips_pos=(0, -6.8, .8), torso=(-14, -6, 0), chest=(-16, -8, 0), look=(-30, 6, 0), foot_r=(3.6, 0, 6.4, -50, 20), foot_l=(-3.2, 0, -5.0, 0, 10), knee_r=10, knee_l=22,
              aim_l=(-.10, -.55, -1), forearm_l=(46, 0, 0), elbow_l=-30, aim_r=(-.05, -.30, -1), forearm_r=(44, 0, 0), elbow_r=30)
    c.key(0, BASE, hips=(-4, -8, 0), hips_pos=(0, -2.2, .4), torso=(-6, 0, 0), chest=(-6, 0, 0), look=(-6, 0, 0), foot_r=(3.2, 0, 3.6, 0, 30), foot_l=(-2.8, 0, -3.6, 0, 6), aim_l=(.10, -.30, -1), forearm_l=(70, 0, 0), aim_r=(-.10, -.30, -1), forearm_r=(70, 0, 0))
    c.set(2.0, 'out_quad', aim_l=(-.50, -.10, -1), forearm_l=(30, 0, 0), aim_r=(.75, .10, -.8), forearm_r=(30, 0, 0), chest=(2, 0, 0), look=(-10, 0, 0))
    c.key(5.0, kn, ease='out_cubic')
    # 筆の軌跡: (時刻, 横, 縦, 奥, 補間)
    for t, x, y, z, e in ((7, -.42, -.20, -1, 'out_quad'), (9.4, .34, -.24, -1, 'inout_quad'), (11.5, .00, -.02, -1, 'inout_sine'), (13.8, -.08, -.62, -1, 'in_quad'), (16, -.40, -.30, -1, 'inout_sine'), (18.6, .44, -.55, -1, 'inout_quad'),
                          (20.6, -.10, -.12, -1, 'inout_sine'), (22.4, .30, -.40, -1, 'in_quad'), (24.6, -.45, -.50, -1, 'inout_sine'), (27, .62, -.34, -.9, 'in_quad')):
        k = 1 if x > 0 else -1
        c.set(t, e, aim_r=(x, y, z), chest=(-16 + y * 8, -8 - x * 14, -x * 6), torso=(-14, -6 - x * 8, 0), look=(-30 + (y + .3) * 10, 6 - x * 10, 0), hips_pos=(x * .8, -6.8 + (y + .3) * .8, .8))
    c.set(28.6, 'out_quad', aim_r=(.80, .70, -.5), forearm_r=(20, 0, 0), chest=(-4, -26, -8), torso=(-8, -10, 0), look=(-8, 0, 4), hips_pos=(.6, -6.0, .8))
    c.key(31, kn, hips=(-8, 2, 0), hips_pos=(0, -6.2, 0), torso=(-8, 2, 0), chest=(-8, 4, 0), look=(2, 0, 0), aim_r=(-.42, .16, -1), forearm_r=(92, 0, 0), elbow_r=0, aim_l=(-.10, -.45, -1), forearm_l=(40, 0, 0), ease='out_expo')
    c.hold(31, 37, dict(chest=(3, 0, 0), look=(3, 0, 0)))
    c.key(46, END, foot_r=(3.2, 0, 3.6, 0, 30), foot_l=(-3.0, 0, -4.0, 0, 6), ease='inout_cubic')
    c.tremble(.5, 31, 35, bones=('chest', 'arm_r'))
    c.steps().settle(1.0).lag(look=-.2, forearm_r=.4)
    ks = [(0, (3.4, -6.6, -11), (9, -12, -4.6), 30), (2, (8.8, -4.8, -11), (13, -10.4, -3), 50, 'out_quad'), (5, (5.4, -6.4, -13), (10, -11.4, -4.6), 60, 'out_cubic')]
    for t, x, y, e in ((7, 3.4, -5.8, 'out_quad'), (9.4, 7.6, -6.2, 'inout_quad'), (11.5, 5.4, -4.8, 'inout_sine'), (13.8, 5.0, -8.4, 'in_quad'), (16, 3.2, -6.2, 'inout_sine'), (18.6, 8.0, -7.8, 'inout_quad'), (20.6, 4.8, -5.2, 'inout_sine'), (22.4, 7.0, -7.0, 'in_quad'), (24.6, 3.0, -7.4, 'inout_sine'), (27, 9.4, -5.4, 'in_quad')):
        ks.append((t, (x, y, -13), (x * .5 + 7.6, y * .5 - 8.4, -4.6), 60 + (x - 5) * 4, e))
    ks += [(28.6, (10.2, -2.0, -11), (13.8, -8.8, -3.2), 40, 'out_quad'), (31, (4.6, -5.0, -10.6), (9.0, -13, -4.6), 0, 'out_expo'), (37, (4.6, -5.3, -10.4), (9.0, -13.3, -4.6), 0, 'out_sine'), off(44)]
    fp(c, 'r', *ks)
    fp(c, 'l', (0, (3.4, -6.6, -11), (9, -12, -4.6), 30), (2, (8.0, -6.4, -11.6), (12, -12, -3.6), 0, 'out_quad'), (5, (7.2, -7.8, -12), (11.4, -13, -4), -60, 'out_cubic'), (28, (7.2, -8.0, -12), (11.4, -13.2, -4), -60, 'inout_sine'), (37, (7.4, -8.2, -11.8), (11.6, -13.4, -4), -60, 'inout_sine'), off(44))
    c.cam(rot=[[0, 0, 0, 0], [5, -2.0, 0, 0, 'inout_sine'], [9.4, -2.0, -.5, .4, 'inout_sine'], [13.8, -2.6, .2, 0, 'inout_sine'], [18.6, -2.2, -.6, .5, 'inout_sine'], [24.6, -2.4, .4, -.3, 'inout_sine'], [28.6, .4, -1.0, 1.2, 'out_quad'], [31, -.8, .2, -.4, 'out_expo'], [44, 0, 0, 0, 'inout_sine']])
    c.ev([1.0, 'sound:taijutsu.whoosh_light'], [27.6, 'sound:taijutsu.whoosh_light'])
    return c


def cast_word():
    """見えない大筆で「止」を宙に書く。縦(3)・横(6)・縦(9)・長い横(13)、最後に掌で文字を押し出す(18)。"""
    c = cast('cast_word', 34, fade=(.8, 7))
    B = dict(BASE, hips_pos=(0, -2.6, 0), foot_r=(3.8, 0, 3.4, 0, 30), foot_l=(-3.4, 0, -4.2, 0, 8), knee_r=14, knee_l=12, aim_l=(-.42, -.75, .45), forearm_l=(88, 0, 0), elbow_l=-40)
    c.key(0, B, hips=(2, -10, 0), torso=(2, -6, 0), chest=(4, -14, 0), aim_r=(.10, .30, -.9), forearm_r=(70, 0, 0))
    # (時刻, 腕の向き, 腰の捻り, 前屈み, 傾き, 沈み, 補間)
    S = ((1.6, (.34, 1, -.70), -16, 12, 0, -1.2, 'out_quad'), (3.2, (-.02, -.45, -1), 6, -14, 0, -4.8, 'in_quad'), (4.6, (.02, .10, -1), 4, 0, 2, -3.0, 'inout_sine'), (6.2, (.86, .16, -.70), -22, 0, -6, -3.6, 'in_quad'),
         (7.6, (-.62, .52, -1), 20, 6, 4, -2.0, 'inout_sine'), (9.2, (-.66, -.50, -1), 24, -12, 6, -5.0, 'in_quad'), (10.8, (-1, -.36, -.66), 40, -10, 9, -5.4, 'inout_sine'), (13.4, (1, -.30, -.52), -34, -6, -9, -5.0, 'inout_cubic'),
         (15.8, (.70, -.05, .45), -46, 4, -8, -3.8, 'out_quad'))
    for t, a, y, p, z, h, e in S:
        c.set(t, e, aim_r=a, forearm_r=(12, 0, 0), hips=(p * .4, y * .4, 0), torso=(p * .4, y * .25, z * .4), chest=(p * .5, y * .5, z), hips_pos=(-y * .03, h, -.4), look=(a[1] * 9, -a[0] * 7, z * .4))
    c.set(15.8, 'out_quad', forearm_r=(96, 0, 0))
    c.key(18, B, hips=(-14, 26, 0), hips_pos=(0, -5.0, -4.2), torso=(-10, 12, 0), chest=(-8, 22, 0), look=(0, 0, 0), foot_r=(3.6, 0, 6.8, -28, 26), foot_l=(-3.0, 0, -8.4, 0, 2), aim_r=(-.02, .16, -1), forearm_r=(2, 0, 0), arm_r_pos=(0, .2, -2.0),
          aim_l=(-.80, -.20, .62), forearm_l=(20, 0, 0), ease='out_expo')
    c.hold(18, 25, dict(chest=(0, 3, 0), hips_pos=(0, .3, -.4)))
    c.key(34, END, arm_r_pos=(0, 0, 0), ease='inout_sine')
    c.tremble(.7, 18, 23, bones=('chest', 'arm_r'))
    c.steps(hold=False).settle(1.2).lag(look=-.4, aim_r=.2, forearm_r=.4)
    fp(c, 'r', (0, (4.6, -5.4, -11), (9.4, -12, -4), 30), (1.6, (5.2, 1.8, -12), (9.8, -6.6, -5), 40, 'out_quad'), (3.2, (4.8, -7.6, -13), (9.6, -12, -4.6), 70, 'in_quad'), (4.6, (5.0, -4.6, -13.6), (9.8, -10.4, -4.8), 70, 'inout_sine'), (6.2, (10.2, -4.2, -12), (14, -9.6, -3.2), 80, 'in_quad'),
       (7.6, (-3.2, 1.2, -11.6), (5.0, -6.4, -5), 60, 'inout_sine'), (9.2, (-4.4, -7.6, -12), (4.4, -11.4, -5), 80, 'in_quad'), (10.8, (-6.0, -8.0, -11), (3.6, -11.8, -4.6), 90, 'inout_sine'), (13.4, (11.0, -6.4, -11.4), (14.6, -11.6, -3), 90, 'inout_cubic'), (15.8, (8.0, -7.0, -7.4), (12, -13, -1), 0, 'out_quad'),
       (18, (4.0, -5.4, -14.6), (9.2, -10.8, -5), 86, 'out_expo'), (25, (4.0, -5.6, -14.9), (9.2, -11, -5.2), 88, 'out_sine'), off(32))
    fp(c, 'l', (0, *HIDE), (32, *HIDE))
    c.cam(rot=[[0, 0, 0, 0], [1.6, 1.2, 0, 0, 'out_quad'], [3.2, -1.6, 0, 0, 'in_quad'], [6.2, 0, -1.2, .8, 'inout_sine'], [9.2, -1.4, .8, -.8, 'inout_sine'], [13.4, -.4, -1.6, 1.6, 'inout_cubic'], [15.8, .4, -1.2, 1.0, 'out_quad'], [18, -1.2, .8, -.8, 'out_expo'], [25, 0, 0, 0, 'inout_sine'], [32, 0, 0, 0]])
    c.ev([2.4, 'sound:taijutsu.whoosh_light'], [5.4, 'sound:taijutsu.whoosh_light'], [8.4, 'sound:taijutsu.whoosh_light'], [12, 'sound:taijutsu.whoosh_heavy'], [18, 'shake:0.35'], [17.4, 'fx:core/step_dust@root'])
    return c


def cast_mold():
    """掌の土をころころとこね、覗き込み、楽しげに放り上げる(15)。力の抜けた職人の動き。"""
    c = cast('cast_mold', 32, fade=(1, 7))
    B = dict(BASE, hips=(-2, -8, 0), hips_pos=(0, -1.8, .2), torso=(-6, -4, 0), chest=(-10, -4, 0), look=(-24, 0, 5), foot_r=(3.2, 0, 2.6, 0, 34), foot_l=(-2.6, 0, -2.4, 0, 12), aim_r=(-.40, -.26, -1), forearm_r=(66, 0, 0), elbow_r=30, aim_l=(.40, -.62, -1), forearm_l=(66, 0, 0), elbow_l=30)
    c.key(0, B)
    c.key(11.5, B, look=(-20, 0, 9), ease='linear')

    def knead(t, v):
        if t < 12:
            w = min(1, t / 2) * min(1, (12 - t) / 2)
            a = t * 2 * math.pi / 3.6
            v['aim_r'] = v['aim_r'] + np.array([.16 * math.cos(a), .10 * math.sin(a), .14 * math.sin(a)]) * w
            v['aim_l'] = v['aim_l'] - np.array([.16 * math.cos(a), .06 * math.sin(a), .14 * math.sin(a)]) * w
            v['chest'] = v['chest'] + np.array([0, 3 * math.cos(a), 2 * math.sin(a / 2)]) * w
            v['hips_pos'] = v['hips_pos'] + np.array([.4 * math.sin(a / 2), .25 * math.sin(a), 0]) * w
    c.set(13.2, 'out_quad', hips=(-12, -20, 0), hips_pos=(.6, -4.6, .8), chest=(-14, -18, -4), torso=(-10, -8, 0), look=(-10, 0, 0), aim_r=(.30, -.95, -.20), forearm_r=(24, 0, 0), aim_l=(-.10, -.40, -1), forearm_l=(40, 0, 0))
    c.key(15.2, B, hips=(6, 14, 0), hips_pos=(-.2, -.2, -1.4), torso=(6, 8, 0), chest=(10, 12, 4), look=(24, 0, -5), foot_r=(3.2, 0, 3.4, -30, 30), foot_l=(-2.8, 0, -4.2, 0, 6), aim_r=(.40, 1, -.50), forearm_r=(10, 0, 0), elbow_r=0, aim_l=(-.75, -.50, -.30), forearm_l=(34, 0, 0), elbow_l=0, ease='out_expo')
    c.hold(15.2, 21, dict(look=(6, 0, 0), aim_r=(.06, 0, .10)))
    c.key(32, END, ease='inout_sine')
    c.add(knead)
    finish(c, 1.2)
    K = [(0, (3.2, -6.4, -11.6), (9.2, -11.6, -4.6), 86)]
    J = [(0, (3.0, -8.2, -11.4), (8.8, -13.4, -4.4), -80)]
    for i in range(1, 13):
        a = i * 2 * math.pi / 3.6
        K.append((i, (3.2 + .9 * math.cos(a), -6.4 + .4 * math.sin(a), -11.6 - .8 * math.sin(a)), (9.2, -11.6, -4.6), 86, 'smooth'))
        J.append((i, (3.0 - .9 * math.cos(a), -8.2 - .3 * math.sin(a), -11.4 + .8 * math.sin(a)), (8.8, -13.4, -4.4), -80, 'smooth'))
    fp(c, 'r', *K, (13.2, (5.8, -9.6, -10.6), (10.2, -14.6, -4), -70, 'out_quad'), (15.2, (8.4, .4, -13), (11.4, -8.2, -5), -70, 'out_expo'), (21, (8.6, .6, -12.8), (11.6, -8, -4.8), -70, 'out_sine'), off(30))
    fp(c, 'l', *J, (13.4, (7.0, -9.0, -10), (11, -14.4, -3.6), -60, 'out_quad'), (15.2, *HIDE, 'inout_sine'), off(30))
    c.cam(rot=[[0, -.8, 0, .4], [11, -1.2, 0, .8, 'inout_sine'], [13.2, -1.8, 0, .4, 'out_quad'], [15.2, 2.4, 0, -.6, 'out_expo'], [21, 1.4, 0, -.2, 'inout_sine'], [30, 0, 0, 0, 'inout_sine']])
    c.ev([14, 'sound:taijutsu.whoosh_light'])
    return c


# ================================================================ 抱える・降ろす・癒す

EM = dict(BASE, hips=(2, -10, 0), hips_pos=(0, -3.4, .8), torso=(4, -4, 0), chest=(6, -6, 0), look=(4, 0, 0), foot_r=(4.4, 0, 3.4, 0, 32), foot_l=(-4.0, 0, -3.6, 0, 10), knee_r=18, knee_l=16,
          aim_r=(.62, 1, -.62), forearm_r=(66, 0, 0), elbow_r=-150, aim_l=(-.42, -.80, -.80), forearm_l=(66, 0, 0), elbow_l=30)
EM_R, EM_L = ((7.4, 1.4, -11.6), (11.2, -6.6, -4), 90), ((6.2, -7.4, -11.8), (10.6, -13, -4), -80)


def cast_embrace_hold():
    """右腕を上顎、左腕を下顎に見立て、見えない大玉を抱えて締めていく。"""
    c = cast('cast_embrace_hold', 40, 'loop', fade=(4, 1))
    c.key(0, EM)
    c.set(20, 'inout_sine', hips_pos=(0, -4.2, .2), chest=(0, -4, 0), look=(2, 0, 0), aim_r=(.40, .84, -.84), aim_l=(-.26, -.58, -.96))
    c.key(40, EM, ease='inout_sine')
    c.tremble(.7, bones=('chest', 'arm_r', 'arm_l'))
    fp(c, 'r', (0, *EM_R), (20, (6.8, .6, -12.2), (10.8, -7.2, -4.4), 90, 'inout_sine'), (40, *EM_R, 'inout_sine'))
    fp(c, 'l', (0, *EM_L), (20, (5.6, -6.9, -12.4), (10.2, -12.6, -4.4), -80, 'inout_sine'), (40, *EM_L, 'inout_sine'))
    c.cam(rot=[[0, .6, 0, .5], [20, 0, 0, -.3, 'inout_sine'], [40, .6, 0, .5, 'inout_sine']])
    return c


def cast_embrace():
    """上下の腕を顎のように噛み合わせ、体ごと丸めて潰す(3)。一拍置いて両腕を跳ね開く(8)。"""
    c = cast('cast_embrace', 26, fade=(.5, 6))
    c.key(0, EM)
    c.set(1.6, 'out_quad', hips_pos=(0, -2.6, 1.6), chest=(14, -8, 0), look=(8, 0, 0), aim_r=(.80, 1, -.25), aim_l=(-.70, -.80, -.45))
    c.key(3.2, BASE, hips=(-14, 6, 0), hips_pos=(0, -6.4, -1.6), torso=(-16, 4, 0), chest=(-22, 6, 0), look=(-12, 0, 0), foot_r=(4.4, 0, 4.4, -14, 30), foot_l=(-4.0, 0, -4.8, 0, 10), knee_r=26, knee_l=24,
          aim_r=(-.42, .04, -1), forearm_r=(58, 0, 0), elbow_r=70, aim_l=(.42, -.62, -1), forearm_l=(58, 0, 0), elbow_l=70, ease='in_cubic')
    c.set(6.6, 'inout_sine', hips_pos=(0, -7.0, -1.4), chest=(-26, 6, 0), look=(-18, 0, 0))
    c.key(8.2, BASE, hips=(4, 4, 0), hips_pos=(0, -3.4, -.6), torso=(6, 2, 0), chest=(14, 4, 0), look=(8, 0, 0), foot_r=(4.4, 0, 4.4, -4, 30), foot_l=(-4.0, 0, -4.8, 0, 10), knee_r=18, knee_l=18,
          aim_r=(1, .30, -.40), forearm_r=(12, 0, 0), elbow_r=0, aim_l=(-1, -.06, -.40), forearm_l=(12, 0, 0), elbow_l=0, ease='out_expo')
    c.hold(8.2, 14, dict(chest=(-3, 0, 0), aim_r=(0, -.10, 0), aim_l=(0, -.10, 0)))
    c.key(26, END, ease='inout_sine')
    c.tremble(1.1, 3.2, 7.4, bones=('chest', 'arm_r', 'arm_l', 'head'))
    finish(c, 1.2, aim_l=.25, forearm_l=.45)
    fp(c, 'r', (0, *EM_R), (1.6, (9.2, 1.8, -10.4), (13, -6.4, -3), 90, 'out_quad'), (3.2, (2.8, -5.0, -12), (10, -8.6, -5), 92, 'in_cubic'), (6.6, (2.6, -5.6, -11.6), (9.8, -9.2, -4.8), 92, 'inout_sine'), (8.2, (10.6, -4.0, -11.2), (14.4, -9.8, -2.8), 40, 'out_expo'), (14, (10.4, -4.8, -11), (14.2, -10.6, -2.8), 40, 'out_sine'), off(24))
    fp(c, 'l', (0, *EM_L), (1.6, (8.6, -8.0, -10.6), (12.6, -13.6, -3.2), -80, 'out_quad'), (3.2, (2.8, -7.6, -11.6), (9.4, -12.4, -4.6), -86, 'in_cubic'), (6.6, (2.6, -8.0, -11.2), (9.2, -12.8, -4.4), -86, 'inout_sine'), (8.2, (10.6, -5.4, -11.2), (14.4, -11, -2.8), 30, 'out_expo'), (14, (10.4, -6.0, -11), (14.2, -11.6, -2.8), 30, 'out_sine'), off(24))
    c.cam(rot=[[0, .6, 0, .5], [1.6, 1.6, 0, .4, 'out_quad'], [3.2, -2.2, 0, -.4, 'in_cubic'], [6.6, -2.6, 0, .2, 'inout_sine'], [8.2, 1.8, 0, .6, 'out_expo'], [14, .4, 0, 0, 'inout_sine'], [25, 0, 0, 0, 'inout_sine']])
    c.ev([1.8, 'sound:taijutsu.whoosh_light'], [7.6, 'sound:taijutsu.whoosh_heavy'], [8.0, 'shake:0.35'])
    return c


def cast_sweep_down():
    """左腕を天へ掲げ、雲ごと引きずり下ろすように右下へ振り切る。踏み下ろす左足と同時。"""
    c = cast('cast_sweep_down', 24, fade=(.5, 6))
    c.key(0, BASE, hips=(2, 8, 0), hips_pos=(0, -2.0, .6), torso=(4, 6, 0), chest=(6, 10, 0), look=(12, 0, 0), foot_r=(3.4, 0, 2.6, 0, 30), foot_l=(-2.8, 0, -2.6, 0, 6),
          aim_l=(-.30, .55, -.90), forearm_l=(50, 0, 0), elbow_l=0, aim_r=(.20, -.50, -.80), forearm_r=(72, 0, 0))
    c.set(2.2, 'out_cubic', hips=(10, 26, 0), hips_pos=(.6, .2, 1.0), torso=(10, 12, 0), chest=(14, 22, 8), look=(26, 0, 6), foot_l=(-3.2, 3.2, -3.4, 10, 6), aim_l=(-.95, 1, .10), forearm_l=(8, 0, 0), aim_r=(.10, .20, -1), forearm_r=(24, 0, 0))
    c.key(4.2, BASE, hips=(-20, -24, 0), hips_pos=(.4, -6.4, -3.0), torso=(-18, -12, -4), chest=(-20, -22, -8), look=(-8, 0, -6), foot_r=(4.4, 0, 5.4, -24, 26), foot_l=(-3.6, 0, -7.4, 0, 8), knee_r=16, knee_l=24,
          aim_l=(.36, -.72, -.90), forearm_l=(4, 0, 0), elbow_l=0, arm_l_pos=(.4, 0, -1.4), aim_r=(.80, .10, .75), forearm_r=(34, 0, 0), ease='in_cubic')
    c.set(5.6, 'out_quad', aim_l=(.72, -.95, -.45), chest=(-23, -27, -9), hips_pos=(.4, -6.8, -3.0), aim_r=(.70, .42, .85))
    c.hold(5.6, 11, dict(aim_l=(.04, 0, .06), aim_r=(0, .06, 0)))
    c.key(11, BASE, hips=(-18, -22, 0), hips_pos=(.4, -6.2, -3.0), torso=(-16, -12, -4), chest=(-18, -24, -8), look=(4, 0, -4), foot_r=(4.4, 0, 5.4, -24, 26), foot_l=(-3.6, 0, -7.4, 0, 8), knee_r=16, knee_l=24,
          aim_l=(.70, -.90, -.50), forearm_l=(8, 0, 0), arm_l_pos=(.4, 0, -1.0), aim_r=(.70, .45, .85), forearm_r=(34, 0, 0), ease='inout_sine')
    c.key(24, END, arm_l_pos=(0, 0, 0), ease='inout_sine')
    c.held = (4.4, 11)
    finish(c, 1.2)
    fp(c, 'l', (0, (6.6, -4.4, -11), (10.6, -11, -4), 40), (2.2, (7.4, 2.4, -10.4), (10.4, -7.4, -5.6), 20, 'out_cubic'), (4.2, (1.2, -6.6, -12.8), (8.0, -10.2, -5), 90, 'in_cubic'), (5.6, (-3.2, -9.4, -11), (5.6, -12.8, -4.4), 96, 'out_quad'), (11, (-3.6, -10.2, -10.4), (5.4, -13.6, -4), 96, 'out_sine'), off(22))
    fp(c, 'r', (0, (6.4, -7.0, -9.4), (10.6, -13, -3), 30), (2.2, (6.2, -6.0, -12), (10, -12, -4), 60, 'out_cubic'), (4.2, *HIDE, 'in_quad'), off(22))
    c.cam(rot=[[0, .8, 0, 0], [2.2, 3.8, 0, -1.0, 'out_cubic'], [4.2, -3.6, -.8, 1.4, 'in_cubic'], [6, -1.6, -.4, .6, 'out_quad'], [11, -.4, 0, 0, 'inout_sine'], [23, 0, 0, 0, 'inout_sine']])
    c.ev([2.8, 'sound:taijutsu.whoosh_heavy'], [4.2, 'fx:core/step_dust@root'], [4.2, 'shake:0.25'])
    return c


HE = dict(BASE, hips=(-4, -10, 0), hips_pos=(0, -2.4, .4), torso=(-8, -4, 0), chest=(-10, -4, 3), look=(-16, 0, 9), foot_r=(2.8, 0, 3.0, 0, 34), foot_l=(-2.4, 0, -3.0, 0, 6), knee_r=10, knee_l=10,
          aim_r=(-.20, -.34, -1), forearm_r=(12, 0, 0), elbow_r=20, aim_l=(.22, -.14, -1), forearm_l=(14, 0, 0), elbow_l=20)
HE_R, HE_L = ((4.4, -7.2, -12.4), (9.6, -12.6, -4.4), 84), ((3.8, -6.4, -13.6), (9.0, -11.8, -5), 84)


def cast_heal_hold():
    """首を傾け、重ねた掌をそっとかざし続ける。呼吸に合わせて手がふわりと浮き沈みする。"""
    c = cast('cast_heal_hold', 56, 'loop', fade=(4, 3))
    c.key(0, HE)
    c.set(28, 'inout_sine', hips_pos=(0, -3.0, .2), chest=(-13, -3, 3), look=(-18, 1, 11), aim_r=(-.18, -.20, -1), aim_l=(.20, -.02, -1), forearm_r=(18, 0, 0), forearm_l=(20, 0, 0))
    c.key(56, HE, ease='inout_sine')
    c.lag(aim_r=2, aim_l=3.5, forearm_r=4, forearm_l=5.5)
    fp(c, 'r', (0, *HE_R), (28, (4.5, -6.7, -12.6), (9.6, -12.2, -4.5), 88, 'inout_sine'), (56, *HE_R, 'inout_sine'))
    fp(c, 'l', (0, *HE_L), (30, (3.9, -5.9, -13.8), (9.0, -11.4, -5), 88, 'inout_sine'), (56, *HE_L, 'inout_sine'))
    c.cam(rot=[[0, -.4, 0, .3], [28, 0, 0, .7, 'inout_sine'], [56, -.4, 0, .3, 'inout_sine']])
    return c


def cast_heal():
    """胸に集めた灯りを、両手でそっと差し出す。急がず、柔らかく。"""
    c = cast('cast_heal', 28, fade=(1, 7))
    c.key(0, HE, hips_pos=(0, -1.4, .8), chest=(-6, -4, 2), look=(-14, 0, 4), aim_r=(-.50, -.40, -1), forearm_r=(86, 0, 0), elbow_r=30, aim_l=(.50, -.40, -1), forearm_l=(86, 0, 0), elbow_l=30)
    c.set(2.0, 'out_quad', hips_pos=(0, -1.0, 1.2), chest=(0, -4, 2), look=(-20, 0, 6), forearm_r=(94, 0, 0), forearm_l=(94, 0, 0))
    c.key(5.0, HE, ease='out_cubic')
    c.hold(5.0, 17, dict(aim_r=(.02, .16, 0), aim_l=(-.02, .16, 0), look=(4, 0, 2), hips_pos=(0, -.5, -.3)))
    c.key(28, END, ease='inout_sine')
    c.steps(hold=False).settle(.7).lag(aim_l=.5, forearm_l=.8, forearm_r=.4)
    fp(c, 'r', (0, (2.8, -7.0, -9.8), (9.0, -12.4, -4), 20), (2, (2.6, -6.8, -9.2), (8.8, -12.2, -3.8), 16, 'out_quad'), (5, *HE_R, 'out_cubic'), (17, (4.5, -6.7, -12.6), (9.6, -12.2, -4.5), 88, 'out_sine'), off(26))
    fp(c, 'l', (0, (2.8, -7.0, -9.8), (9.0, -12.4, -4), 20), (2, (2.6, -6.8, -9.2), (8.8, -12.2, -3.8), 16, 'out_quad'), (5.4, *HE_L, 'out_cubic'), (17, (3.9, -5.9, -13.8), (9.0, -11.4, -5), 88, 'out_sine'), off(26))
    c.cam(rot=[[0, -.4, 0, 0], [2, .2, 0, 0, 'out_quad'], [5, -.8, 0, .5, 'out_cubic'], [17, 0, 0, .3, 'inout_sine'], [27, 0, 0, 0, 'inout_sine']])
    return c


def cast_seal_cross():
    """両腕を胸の前で斜め十字に打ち組み、腰を落として横へ気配を割る。目は十字の向こう。"""
    c = cast('cast_seal_cross', 22, fade=(.5, 6))
    c.key(0, BASE, hips=(2, -6, 0), hips_pos=(0, -1.6, .8), torso=(4, -2, 0), chest=(6, -2, 0), look=(2, 0, 0), foot_r=(3.0, 0, 2.6, 0, 30), foot_l=(-2.6, 0, -2.6, 0, 8), aim_r=(.45, .04, -1), forearm_r=(60, 0, 0), aim_l=(-.45, .04, -1), forearm_l=(60, 0, 0))
    c.set(1.4, 'out_quad', hips_pos=(0, -1.0, 1.4), chest=(12, -2, 0), look=(5, 0, 0), aim_r=(.95, .24, -.50), forearm_r=(66, 0, 0), aim_l=(-.95, .24, -.50), forearm_l=(66, 0, 0), elbow_r=-20, elbow_l=-20)
    c.key(2.8, BASE, hips=(-6, 14, 0), hips_pos=(0, -5.2, -.6), torso=(-8, 4, 0), chest=(-10, 4, 0), look=(-6, -2, -5), foot_r=(5.2, 0, 2.8, 0, 34), foot_l=(-5.0, 0, -2.6, 0, 22), knee_r=24, knee_l=24,
          aim_r=(-.10, -.42, -1), forearm_r=(100, 0, 0), elbow_r=52, arm_r_pos=(0, 0, 0), aim_l=(.10, -.30, -1), forearm_l=(92, 0, 0), elbow_l=52, arm_l_pos=(0, 0, -2.6), ease='in_quad')
    c.hold(2.8, 11, dict(chest=(3, 0, 0), look=(3, 0, 0), hips_pos=(0, .8, 0)))
    c.set(16, 'inout_sine', aim_r=(.02, -.40, -1), aim_l=(-.02, -.40, -1))
    c.key(22, END, arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0), foot_r=(3.4, 0, 3.2, 0, 30), foot_l=(-3.2, 0, -3.0, 0, 8), ease='inout_sine')
    c.tremble(.6, 2.8, 6, bones=('chest', 'arm_r', 'arm_l'))
    finish(c, 1.2, aim_l=.25)
    fp(c, 'r', (0, (4.6, -6.4, -10.6), (9.8, -12.4, -4), 20), (1.4, (8.4, -5.6, -10), (12.6, -11.8, -3), 10, 'out_quad'), (2.8, (-.4, -7.2, -10.8), (7.6, -11.8, -4.4), 30, 'in_quad'), (11, (-.2, -7.4, -10.8), (7.8, -12, -4.4), 30, 'out_sine'), off(20))
    fp(c, 'l', (0, (4.6, -6.4, -10.6), (9.8, -12.4, -4), 20), (1.4, (8.4, -5.6, -10), (12.6, -11.8, -3), 10, 'out_quad'), (2.8, (-.4, -6.8, -13.6), (7.6, -11.4, -6.4), 30, 'in_quad'), (11, (-.2, -7.0, -13.6), (7.8, -11.6, -6.4), 30, 'out_sine'), off(20))
    c.cam(rot=[[0, .2, 0, 0], [1.4, 1.0, 0, 0, 'out_quad'], [2.8, -1.8, 0, .4, 'in_quad'], [5, -.4, 0, 0, 'out_quad'], [21, 0, 0, 0, 'inout_sine']])
    c.ev([2.8, 'fx:core/step_dust@root'], [1.4, 'sound:taijutsu.whoosh_light'])
    return c


# ================================================================ 大物を扱う

OR = dict(BASE, hips=(4, -12, -2), hips_pos=(.8, -1.8, .6), torso=(4, -4, -3), chest=(8, -8, -4), look=(18, -4, -4), foot_r=(4.0, 0, 2.6, 0, 34), foot_l=(-3.6, 0, -3.4, 0, 8), knee_r=12, knee_l=10,
          aim_r=(.14, 1, -.06), forearm_r=(10, 0, 0), arm_r_pos=(0, 1.0, 0), aim_l=(-.92, -.42, -.35), forearm_l=(44, 0, 0), elbow_l=60)
OR_R, OR_L = ((7.8, 2.0, -10.6), (10.2, -7.8, -6.2), -80), ((8.4, -7.0, -10.8), (12.6, -12.8, -3.2), 70)


def cast_orb_raise_hold():
    """片腕で巨大な風車を支える。掲げた腕を軸に体が小さく円を描く。"""
    c = cast('cast_orb_raise_hold', 32, 'loop', fade=(4, 1))
    c.key(0, OR)
    c.key(32, OR, ease='linear')

    def whirl(t, v):
        a = 2 * math.pi * t / 32
        s, k = math.sin(a), math.cos(a) - 1
        v['aim_r'] = v['aim_r'] + np.array([.09 * s, 0, .09 * k])
        v['hips_pos'] = v['hips_pos'] + np.array([-.5 * s, .5 * k, -.3 * k])
        v['chest'] = v['chest'] + np.array([-1.8 * k, 1.5 * s, 2.5 * s])
        v['aim_l'] = v['aim_l'] + np.array([0, .12 * math.sin(a - .8) + .12 * math.sin(.8), 0])
        v['look'] = v['look'] + np.array([0, 2 * s, -2 * s])
    c.add(whirl).tremble(.6, bones=('chest', 'arm_r'))
    fp(c, 'r', (0, *OR_R), (8, (8.2, 2.1, -10.4), (10.3, -7.7, -6.1), -80, 'smooth'), (16, (7.8, 2.2, -10.0), (10.2, -7.7, -6.0), -80, 'smooth'), (24, (7.4, 2.1, -10.3), (10.1, -7.7, -6.1), -80, 'smooth'), (32, *OR_R, 'smooth'))
    fp(c, 'l', (0, *OR_L), (16, (8.6, -6.6, -10.8), (12.8, -12.4, -3.2), 70, 'inout_sine'), (32, *OR_L, 'inout_sine'))
    c.cam(rot=[[0, 1.8, 0, 0], [8, 2.0, 0, .6, 'smooth'], [16, 2.4, 0, 0, 'smooth'], [24, 2.0, 0, -.6, 'smooth'], [32, 1.8, 0, 0, 'smooth']])
    return c


def cast_orb_raise():
    """掲げた物を背へ振りかぶり、軸足で半回転しながら上から放り投げる。"""
    c = cast('cast_orb_raise', 24, mask='full', fade=(.5, 6))
    c.key(0, OR)
    c.set(1.8, 'out_quad', hips=(10, -40, 0), hips_pos=(1.0, -3.6, 3.0), torso=(10, -16, 0), chest=(16, -30, -10), look=(8, 0, -4), aim_r=(.62, .95, .72), forearm_r=(44, 0, 0), aim_l=(-.10, .50, -1), forearm_l=(10, 0, 0), elbow_l=0, foot_l=(-3.2, 2.6, -5.0, 14, 4))
    c.set(2.8, 'in_quad', hips=(-2, 10, 0), hips_pos=(.2, -2.6, -1.6), torso=(0, 0, 0), chest=(4, -4, -4), aim_r=(.24, 1, -.10), forearm_r=(20, 0, 0), foot_l=(-3.0, 0, -8.4, 0, 2), foot_r=(3.6, 0, 4.4, -24, 34), aim_l=(-.60, .10, -.9))
    c.key(3.8, BASE, hips=(-18, 40, 0), hips_pos=(-.4, -4.8, -5.0), torso=(-14, 16, 4), chest=(-14, 26, 8), look=(0, 0, 6), foot_l=(-3.0, 0, -8.6, 0, 0), foot_r=(3.0, .8, 6.6, -52, 14), knee_r=0,
          aim_r=(-.10, .12, -1), forearm_r=(2, 0, 0), arm_r_pos=(0, .2, -1.8), aim_l=(-.85, -.10, .70), forearm_l=(30, 0, 0), ease='out_cubic')
    c.set(5.6, 'out_quad', aim_r=(-.38, -.42, -1), forearm_r=(8, 0, 0), chest=(-20, 32, 9), hips_pos=(-.4, -4.6, -5.4), foot_r=(2.4, 2.6, 8.0, -60, 12))
    c.hold(5.6, 10, dict(chest=(-2, 2, 0)))
    c.key(24, END, hips_pos=(0, -1.8, -4.6), foot_l=(-2.6, 0, -8.4, 0, 4), foot_r=(3.0, 0, -1.2, 0, 30), arm_r_pos=(0, 0, 0), ease='inout_sine')
    finish(c, 1.0, aim_r=.15, forearm_r=.3)
    fp(c, 'r', (0, *OR_R), (1.8, (9.4, 2.0, -7.6), (13, -6.6, -2.8), -70, 'out_quad'), (2.8, (6.6, 2.6, -12.4), (10.6, -6.4, -5), 30, 'in_quad'), (3.8, (3.8, -3.8, -14.6), (9.2, -9, -5.2), 88, 'out_cubic'), (5.6, (1.0, -8.0, -13), (7.8, -12, -5), 96, 'out_quad'), (10, (.6, -9.4, -12), (7.4, -13.2, -4.6), 96, 'out_sine'), off(22))
    fp(c, 'l', (0, *OR_L), (1.8, (6.0, -5.2, -13), (9.8, -11.4, -4.4), 80, 'out_quad'), (3.6, *HIDE, 'out_quad'), off(22))
    c.cam(rot=[[0, 1.8, 0, 0], [1.8, 3.4, -1.4, 1.4, 'out_quad'], [3.8, -2.8, 1.6, -1.8, 'in_quad'], [7, -.8, .6, -.6, 'out_sine'], [23, 0, 0, 0, 'inout_sine']])
    c.ev([2.0, 'sound:taijutsu.whoosh_heavy'], [2.8, 'fx:core/step_dust@root'])
    return c


LI = dict(BASE, hips=(4, -6, 0), hips_pos=(0, -5.6, 1.0), torso=(8, -2, 0), chest=(10, -3, 0), look=(20, 0, 0), foot_r=(5.4, 0, 2.2, 0, 34), foot_l=(-5.2, 0, -1.4, 0, 28), knee_r=24, knee_l=24,
          aim_r=(.62, 1, -.20), forearm_r=(46, 0, 0), elbow_r=-90, aim_l=(-.66, 1, -.20), forearm_l=(46, 0, 0), elbow_l=-90)
LI_S = ((8.4, .2, -10.8), (12.2, -7.4, -4.0), -86)


def cast_lift_hold():
    """山を担ぐ。割った両膝の上で肘を張り、頭上の重みに全身で耐えながらじりじり持ち上げる。"""
    c = cast('cast_lift_hold', 48, 'loop', fade=(5, 1))
    c.key(0, LI)
    c.set(16, 'inout_sine', hips_pos=(.6, -4.6, .8), chest=(8, -6, -4), aim_r=(.50, 1, -.18), aim_l=(-.72, .96, -.22), forearm_r=(36, 0, 0), look=(24, 0, -4))
    c.set(32, 'inout_sine', hips_pos=(-.5, -5.0, .9), chest=(9, 0, 4), aim_r=(.70, .96, -.22), aim_l=(-.52, 1, -.18), forearm_l=(36, 0, 0), look=(22, 0, 4))
    c.key(48, LI, ease='inout_sine')
    c.tremble(1.2, bones=('chest', 'arm_r', 'arm_l', 'head', 'torso'))
    fp(c, 'r', (0, *LI_S), (16, (8.4, 1.0, -10.8), (12.2, -6.8, -4.0), -86, 'inout_sine'), (32, (8.6, .2, -10.6), (12.3, -7.4, -3.9), -86, 'inout_sine'), (48, *LI_S, 'inout_sine'))
    fp(c, 'l', (0, *LI_S), (16, (8.6, .2, -10.6), (12.3, -7.4, -3.9), -86, 'inout_sine'), (32, (8.4, 1.0, -10.8), (12.2, -6.8, -4.0), -86, 'inout_sine'), (48, *LI_S, 'inout_sine'))
    c.cam(rot=[[0, 2.0, 0, 0], [16, 3.0, 0, .8, 'inout_sine'], [32, 2.6, 0, -.8, 'inout_sine'], [48, 2.0, 0, 0, 'inout_sine']])
    return c


def cast_lift():
    """担いだ山を、膝を伸ばし切って差し上げ、上体ごと前へ投げ落とす(5)。"""
    c = cast('cast_lift', 30, mask='full', fade=(.5, 6))
    c.key(0, LI)
    c.set(1.4, 'out_quad', hips_pos=(0, -7.4, 1.2), chest=(4, -3, 0), look=(12, 0, 0), aim_r=(1, .72, -.26), aim_l=(-1, .66, -.26), forearm_r=(80, 0, 0), forearm_l=(80, 0, 0))
    c.set(3.4, 'out_cubic', hips=(8, 0, 0), hips_pos=(0, .4, .4), torso=(8, 0, 0), chest=(14, 0, 0), look=(26, 0, 0), aim_r=(.34, 1, .10), forearm_r=(8, 0, 0), elbow_r=-20, aim_l=(-.34, 1, .10), forearm_l=(8, 0, 0), elbow_l=-20, foot_r=(5.0, 0, 2.6, -34, 30), foot_l=(-4.8, 0, -1.6, -30, 24), knee_r=8, knee_l=8)
    c.key(5.4, BASE, hips=(-30, 0, 0), hips_pos=(0, -6.4, -1.4), torso=(-24, 0, 0), chest=(-26, 0, 0), look=(0, 0, 0), foot_r=(5.4, 0, 4.2, -8, 32), foot_l=(-5.2, 0, -4.2, 0, 22), knee_r=26, knee_l=26,
          aim_r=(.30, -.70, -.90), forearm_r=(4, 0, 0), elbow_r=0, aim_l=(-.30, -.60, -.95), forearm_l=(4, 0, 0), elbow_l=0, ease='in_cubic')
    c.set(6.6, 'out_quad', hips_pos=(0, -5.8, -1.2), aim_r=(.42, -.98, -.42), aim_l=(-.42, -.90, -.50))
    c.key(15, BASE, hips=(-22, 0, 0), hips_pos=(0, -5.6, -1.2), torso=(-20, 0, 0), chest=(-20, 0, 0), look=(6, 0, 0), foot_r=(5.4, 0, 4.2, -8, 32), foot_l=(-5.2, 0, -4.2, 0, 22), knee_r=24, knee_l=24,
          aim_r=(.45, -.96, -.45), forearm_r=(12, 0, 0), elbow_r=0, aim_l=(-.45, -.90, -.50), forearm_l=(12, 0, 0), elbow_l=0, ease='inout_sine')
    c.key(30, END, foot_r=(3.6, 0, 3.6, 0, 30), foot_l=(-3.2, 0, -3.6, 0, 8), ease='inout_cubic')
    c.held = (5.6, 15)
    c.tremble(1.0, 5.4, 9, bones=('chest', 'torso'))
    finish(c, 1.2, aim_l=.3)
    for s in 'rl':
        fp(c, s, (0, *LI_S), (1.4, (8.8, -1.4, -10.4), (12.4, -8.6, -3.8), -84, 'out_quad'), (3.4, (7.6, 3.2, -10.6), (10.4, -6.2, -5.4), -60, 'out_cubic'), (5.4, (6.0, -7.4, -13), (10.6, -11.6, -4.8), 88, 'in_cubic'), (6.6, (6.4, -9.0, -12), (11, -13, -4.4), 88, 'out_quad'), (15, (6.6, -9.4, -11.8), (11.2, -13.4, -4.4), 88, 'inout_sine'), off(28))
    c.cam(rot=[[0, 2.0, 0, 0], [1.4, .8, 0, 0, 'out_quad'], [3.4, 4.6, 0, 0, 'out_cubic'], [5.4, -4.4, 0, 0, 'in_cubic'], [7, -1.4, 0, .8, 'out_quad'], [15, -1.0, 0, 0, 'inout_sine'], [29, 0, 0, 0, 'inout_sine']])
    c.ev([3.8, 'sound:taijutsu.whoosh_heavy'], [5.3, 'shake:0.45'], [5.4, 'fx:core/step_dust@root'])
    return c


SB = dict(BASE, hips=(-4, -36, 0), hips_pos=(1.0, -4.6, 1.8), torso=(-4, -16, -4), chest=(0, -30, -8), look=(0, 0, -4), foot_r=(4.4, 0, 5.8, 0, 50), foot_l=(-3.4, 0, -5.0, 0, 6), knee_r=22, knee_l=10,
          aim_r=(.95, -.24, .30), forearm_r=(30, 0, 0), elbow_r=40, aim_l=(.98, -.10, -.42), forearm_l=(34, 0, 0), elbow_l=40)
SB_R = ((9.8, -5.6, -9.8), (14, -10.6, -2.4), 90)


def cast_slash_big_hold():
    """長大な刃を右後ろへ担ぎ、地を擦りながら振る間合いを待つ。"""
    c = cast('cast_slash_big_hold', 44, 'loop', mask='full', fade=(4, 1))
    c.key(0, SB)
    c.set(22, 'inout_sine', hips_pos=(1.3, -5.4, 2.4), chest=(-3, -34, -9), aim_r=(.92, -.34, .46), aim_l=(1, -.20, -.28), look=(0, 0, -6))
    c.key(44, SB, ease='inout_sine')
    c.tremble(.6, bones=('chest', 'arm_r', 'arm_l'))
    fp(c, 'r', (0, *SB_R), (22, (10.2, -6.0, -9.4), (14.3, -11, -2.2), 92, 'inout_sine'), (44, *SB_R, 'inout_sine'))
    c.view('l', [(0, (4.8, -7.8, -10.4), (-4.6, -13.4, -4.6), 90), (22, (5.2, -8.2, -10), (-4.4, -13.8, -4.4), 90, 'inout_sine'), (44, (4.8, -7.8, -10.4), (-4.6, -13.4, -4.6), 90, 'inout_sine')])
    c.cam(rot=[[0, 0, -.6, .8], [22, -.4, -1.0, 1.4, 'inout_sine'], [44, 0, -.6, .8, 'inout_sine']])
    return c


def cast_slash_big():
    """巨大な刃の二太刀。右後ろから左へ一文字(3)、そのまま頭上へ運んで真っ向から振り下ろす(10)。"""
    c = cast('cast_slash_big', 32, mask='full', fade=(.5, 6))
    c.key(0, SB)
    c.set(1.4, 'out_quad', hips=(-6, -46, 0), hips_pos=(1.4, -5.8, 2.8), chest=(-4, -38, -10), aim_r=(.86, -.30, .62), aim_l=(1, -.18, -.12))
    c.key(3.2, BASE, hips=(-10, 24, 0), hips_pos=(-.4, -5.0, -2.8), torso=(-8, 16, 4), chest=(-6, 30, 6), look=(0, 4, 0), foot_r=(4.2, 0, 5.6, -28, 26), foot_l=(-3.6, 0, -7.8, 0, 10), knee_r=6, knee_l=22,
          aim_r=(-.52, .06, -1), forearm_r=(4, 0, 0), elbow_r=20, arm_r_pos=(0, 0, -1.4), aim_l=(-.62, .02, -.80), forearm_l=(24, 0, 0), elbow_l=20, ease='out_quart')
    c.set(4.8, 'out_quad', hips=(-8, 38, 0), chest=(-4, 46, 8), aim_r=(-.92, .06, -.52), aim_l=(-1, .10, -.10), look=(0, 6, 2))
    # 頭上へ
    c.set(6.6, 'inout_sine', hips=(4, 16, 0), chest=(8, 18, 4), aim_r=(-.40, .62, -1), forearm_r=(8, 0, 0), aim_l=(-.22, .66, -.9), forearm_l=(20, 0, 0))
    c.set(8.2, 'inout_sine', hips=(10, -4, 0), hips_pos=(0, .2, -.4), torso=(10, -2, 0), chest=(16, -4, 0), look=(10, 0, 0), aim_r=(.10, 1, .22), forearm_r=(38, 0, 0), elbow_r=0, arm_r_pos=(0, .8, 0), aim_l=(-.10, 1, .22), forearm_l=(38, 0, 0), elbow_l=0,
          foot_r=(3.8, 0, 3.4, -30, 24), foot_l=(-3.4, 2.4, -6.0, 10, 6))
    c.key(10.4, BASE, hips=(-34, 0, 0), hips_pos=(0, -6.8, -2.8), torso=(-22, 0, 0), chest=(-22, 0, 0), look=(-2, 0, 0), foot_r=(4.4, 0, 5.2, -30, 24), foot_l=(-4.0, 0, -8.4, 0, 10), knee_r=14, knee_l=26,
          aim_r=(-.20, -.42, -1), forearm_r=(4, 0, 0), elbow_r=0, arm_r_pos=(0, 0, -1.2), aim_l=(.20, -.42, -1), forearm_l=(4, 0, 0), elbow_l=0, ease='in_cubic')
    c.set(11.6, 'out_quad', aim_r=(-.18, -.74, -.92), aim_l=(.18, -.74, -.92), hips_pos=(0, -6.2, -2.8))
    c.hold(11.6, 19, dict(aim_r=(0, .06, 0), aim_l=(0, .06, 0)))
    c.key(19, BASE, hips=(-28, 0, 0), hips_pos=(0, -5.8, -2.8), torso=(-18, 0, 0), chest=(-18, 0, 0), look=(4, 0, 0), foot_r=(4.4, 0, 5.2, -30, 24), foot_l=(-4.0, 0, -8.4, 0, 10), knee_r=14, knee_l=24,
          aim_r=(-.18, -.66, -.95), forearm_r=(8, 0, 0), elbow_r=0, arm_r_pos=(0, 0, -.8), aim_l=(.18, -.66, -.95), forearm_l=(8, 0, 0), elbow_l=0, ease='inout_sine')
    c.key(32, END, hips_pos=(0, -1.8, -3.4), foot_r=(3.2, 0, .4, 0, 30), foot_l=(-2.8, 0, -7.0, 0, 6), arm_r_pos=(0, 0, 0), ease='inout_cubic')
    c.held = (10.6, 19)
    c.tremble(.9, 10.4, 14, bones=('chest', 'torso'))
    finish(c, 1.0, aim_r=.15, aim_l=.15, forearm_r=.2, forearm_l=.2)
    c.view('r', [(0, *SB_R), (1.4, (10.6, -6.0, -8.8), (14.6, -11, -1.8), 94, 'out_quad'), (3.2, (.2, -5.6, -13.2), (8, -10.2, -5), 90, 'out_quart'), (4.8, (-6.4, -5.8, -11.4), (3.4, -10.6, -5), 92, 'out_quad'), (6.4, (8.0, -11.5, -8), (12, -16, -2), 40, 'in_quad'), (8.4, (5.4, 6.6, -9.6), (11.4, -2.4, -5.0), 10, 'out_quad'), (10.4, (2.4, -7.0, -13), (8.0, -11.4, -5), 40, 'in_cubic'), (11.6, (2.4, -8.6, -12), (8.0, -13, -4.6), 40, 'out_quad'), (19, (2.4, -8.8, -11.8), (8.0, -13.2, -4.6), 40, 'inout_sine'), (30, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (4.8, -7.8, -10.4), (-4.6, -13.4, -4.6), 90), (1.4, (5.6, -8.2, -9.6), (-4.2, -13.8, -4.2), 92, 'out_quad'), (3.2, (-3.6, -7.0, -12), (-9.6, -12, -4.4), 90, 'out_quart'), (4.8, (-9.4, -6.6, -10), (-13.6, -11.6, -2.6), 92, 'out_quad'), (6.4, (-9.0, -11.5, -8), (-13, -16, -2), 40, 'in_quad'), (8.4, (-5.4, 6.6, -9.6), (-11.4, -2.4, -5.0), 10, 'out_quad'), (10.4, (-2.4, -7.0, -13), (-8.0, -11.4, -5), 40, 'in_cubic'), (11.6, (-2.4, -8.6, -12), (-8.0, -13, -4.6), 40, 'out_quad'), (19, (-2.4, -8.8, -11.8), (-8.0, -13.2, -4.6), 40, 'inout_sine'), (30, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, -.6, .8], [1.4, 0, -1.6, 1.6, 'out_quad'], [3.2, -.4, 2.4, -2.0, 'out_quart'], [4.8, 0, 1.8, -1.2, 'out_quad'], [8.2, 3.2, 0, 0, 'inout_sine'], [10.4, -4.4, 0, 0, 'in_cubic'], [12, -1.4, 0, .8, 'out_quad'], [19, -1.0, 0, 0, 'inout_sine'], [31, 0, 0, 0, 'inout_sine']])
    c.ev([2.0, 'sound:taijutsu.whoosh_heavy'], [9.2, 'sound:taijutsu.whoosh_heavy'], [3.0, 'fx:core/step_dust@root'], [10.4, 'fx:core/step_dust@root'], [10.4, 'shake:0.5'])
    return c


def cast_draw():
    """居合。鞘を左手で押さえて沈み(〜3)、一息に抜き放つ(4.4)。刃は右前へ水平に残る。"""
    c = cast('cast_draw', 24, fade=(.8, 6))
    iai = dict(BASE, hips=(-16, 26, 0), hips_pos=(-.4, -5.8, .6), torso=(-12, 14, 0), chest=(-12, 22, 6), look=(-2, 0, 0), foot_r=(4.4, 0, -6.0, 0, 10), foot_l=(-5.0, 0, 5.8, -20, 44), knee_r=14, knee_l=10,
               aim_r=(-.95, -.52, -.62), forearm_r=(44, 0, 0), elbow_r=40, aim_l=(-.28, -.95, .22), forearm_l=(54, 0, 0), elbow_l=-20)
    c.key(0, iai, hips=(-6, 12, 0), hips_pos=(0, -2.6, .4), chest=(-6, 10, 2), torso=(-4, 6, 0), foot_r=(3.0, 0, -2.6, 0, 14), foot_l=(-3.0, 0, 2.8, 0, 40), aim_r=(-.50, -.50, -.9), aim_l=(-.10, -.80, -.55))
    c.key(1.8, iai, ease='out_cubic')
    c.set(3.0, 'inout_sine', hips_pos=(-.8, -6.6, 1.2), chest=(-15, 28, 8))
    c.key(4.4, BASE, hips=(-14, -20, -4), hips_pos=(1.0, -5.0, -3.4), torso=(-8, -12, -4), chest=(-4, -20, -8), look=(0, 0, 5), foot_r=(5.0, 0, -9.0, 0, 16), foot_l=(-5.0, 0, 6.0, -28, 44), knee_r=20, knee_l=4,
          aim_r=(.90, .14, -.72), forearm_r=(2, 0, 0), elbow_r=30, arm_r_pos=(.4, .2, -1.0), aim_l=(-.60, -.78, .62), forearm_l=(46, 0, 0), elbow_l=0, ease='out_expo')
    c.hold(4.4, 12, dict(aim_r=(.10, .05, .12), chest=(2, -4, 0), hips_pos=(0, .5, 0)))
    c.key(24, END, foot_r=(3.0, 0, -1.4, 0, 28), foot_l=(-2.6, 0, .4, 0, 12), arm_r_pos=(0, 0, 0), ease='inout_sine')
    finish(c, 1.2, aim_r=.05, forearm_r=.2)
    fp(c, 'r', (0, (-.4, -6.8, -10.4), (7.4, -11.4, -4), 90), (1.8, (-3.6, -7.6, -9.6), (5.2, -11.8, -3.6), 94, 'out_cubic'), (3.0, (-4.2, -8.0, -9), (4.8, -12.2, -3.2), 96, 'inout_sine'), (4.4, (8.4, -4.8, -12.8), (12.6, -10, -3.6), 92, 'out_expo'), (12, (9.2, -5.0, -12.2), (13.2, -10.4, -3.2), 94, 'out_sine'), off(22))
    fp(c, 'l', (0, (6.6, -8.6, -9.6), (10.6, -14.4, -3), 30), (1.8, (7.2, -8.8, -9.2), (11, -14.4, -2.8), 30, 'out_cubic'), (4.2, *HIDE, 'out_quad'), off(22))
    c.cam(rot=[[0, 0, 0, 0], [1.8, -.8, 1.0, -.8, 'out_cubic'], [3, -1.0, 1.4, -1.2, 'inout_sine'], [4.4, .2, -2.0, 1.8, 'out_expo'], [12, 0, -.4, .3, 'inout_sine'], [23, 0, 0, 0, 'inout_sine']])
    c.ev([3.8, 'sound:sword.swing_heavy'], [4.2, 'fx:core/step_dust@root'])
    return c


def cast_whip():
    """腕を頭上で一巡りさせて鞭に勢いを乗せ(〜4)、踏み込みと同時に前へ打ち鳴らす(6.4)。"""
    c = cast('cast_whip', 26, fade=(.5, 6))
    c.key(0, BASE, hips=(-4, -10, 0), hips_pos=(0, -2.6, .4), torso=(-4, -6, 0), chest=(-4, -10, 0), look=(0, 0, 0), foot_r=(3.4, 0, 4.0, 0, 34), foot_l=(-2.8, 0, -4.0, 0, 6), aim_r=(.40, -.80, -.50), forearm_r=(30, 0, 0), aim_l=(-.20, -.10, -1), forearm_l=(60, 0, 0))
    c.set(1.6, 'out_quad', hips=(4, -26, 0), hips_pos=(.6, -2.8, 1.8), torso=(4, -10, 0), chest=(8, -20, -8), aim_r=(1, .10, .30), forearm_r=(14, 0, 0), aim_l=(-.10, .20, -1), forearm_l=(20, 0, 0))
    c.set(3.0, 'linear', hips=(10, -34, 0), hips_pos=(.9, -2.6, 2.6), chest=(16, -24, -10), torso=(8, -14, 0), aim_r=(.60, 1, .62), forearm_r=(40, 0, 0), look=(4, 0, -4))
    c.set(4.4, 'inout_sine', aim_r=(-.05, 1, .50), forearm_r=(72, 0, 0), hips=(8, -20, 0), chest=(16, -14, -2), aim_l=(-.30, .10, -1))
    c.key(6.4, BASE, hips=(-20, 28, 0), hips_pos=(0, -5.4, -4.6), torso=(-14, 14, 3), chest=(-12, 24, 6), look=(0, 0, 3), foot_r=(3.4, 0, 6.8, -34, 26), foot_l=(-2.9, 0, -8.8, 0, 2), knee_r=2, knee_l=8,
          aim_r=(-.10, .02, -1), forearm_r=(2, 0, 0), arm_r_pos=(0, .2, -2.0), aim_l=(-.80, .30, .80), forearm_l=(20, 0, 0), ease='in_cubic')
    c.set(7.6, 'out_quad', aim_r=(-.12, -.22, -1), aim_l=(-.80, .50, .70))
    c.hold(7.6, 13, dict(aim_r=(.04, .04, 0), aim_l=(0, .06, 0)))
    c.key(13, BASE, hips=(-18, 26, 0), hips_pos=(0, -4.8, -4.4), torso=(-12, 14, 3), chest=(-10, 24, 5), look=(0, 0, 2), foot_r=(3.4, 0, 6.8, -34, 26), foot_l=(-2.9, 0, -8.8, 0, 2), knee_r=2, knee_l=8,
          aim_r=(.02, -.24, -1), forearm_r=(6, 0, 0), arm_r_pos=(0, .1, -1.4), aim_l=(-.82, .40, .75), forearm_l=(24, 0, 0), ease='inout_sine')
    c.key(26, END, arm_r_pos=(0, 0, 0), ease='inout_sine')
    c.held = (6.5, 13)
    finish(c, 1.2, aim_r=.1, forearm_r=.4)
    fp(c, 'r', (0, (6.4, -8.4, -10), (10.6, -14, -3), 40), (1.6, (11.2, -5.0, -9.6), (14.8, -10.6, -2.2), 60, 'out_quad'), (3.0, (10, 2.2, -8.6), (13, -6.8, -3), 40, 'linear'), (4.4, (5.4, 3.0, -9.0), (9.6, -6.6, -4.2), 10, 'inout_sine'), (6.4, (4.4, -5.0, -14.8), (9.4, -10, -5), 86, 'in_cubic'), (7.6, (4.2, -6.2, -14.2), (9.4, -11, -4.8), 90, 'out_quad'), (13, (4.6, -6.6, -13.8), (9.8, -11.4, -4.6), 90, 'inout_sine'), off(24))
    fp(c, 'l', (0, (5.4, -7.2, -10.6), (9.8, -13, -4), 50), (1.6, (6.4, -6.4, -12), (10, -12, -4), 70, 'out_quad'), (4.4, (6.8, -6.8, -11.6), (10.4, -12.4, -3.8), 70, 'inout_sine'), (6.2, *HIDE, 'in_quad'), off(24))
    c.cam(rot=[[0, 0, 0, 0], [1.6, .4, -.8, .8, 'out_quad'], [3, 1.8, -1.2, 1.2, 'linear'], [4.4, 2.4, -.4, .2, 'inout_sine'], [6.4, -2.2, .8, -1.2, 'in_cubic'], [8, -.4, .2, .4, 'out_quad'], [25, 0, 0, 0, 'inout_sine']])
    c.ev([1.0, 'sound:taijutsu.whoosh_light'], [5.2, 'sound:taijutsu.whoosh_heavy'], [6.3, 'fx:core/step_dust@root'], [6.4, 'shake:0.25'])
    return c


# ================================================================ 渦玉

UZ = dict(BASE, hips=(-4, -26, 0), hips_pos=(.6, -4.2, 1.6), torso=(-6, -10, 0), chest=(-8, -18, -4), look=(-10, -8, 0), foot_r=(3.8, 0, 5.2, 0, 42), foot_l=(-3.0, 0, -4.4, 0, 6), knee_r=20, knee_l=14,
          aim_r=(.36, -.80, -.72), forearm_r=(44, 0, 0), elbow_r=0, aim_l=(.92, .02, -.90), forearm_l=(46, 0, 0), elbow_l=70)
UZ_R = ((6.4, -8.8, -11.6), (10.6, -14, -3.8), -84)


def cast_orb_hold():
    """右の掌に載せた渦を、左手で上から撫で回して練り上げる。"""
    c = cast('cast_orb_hold', 24, 'loop', fade=(4, 1))
    c.key(0, UZ)
    c.key(24, UZ, ease='linear')

    def stir(t, v):
        a = 2 * math.pi * t / 12
        v['aim_l'] = v['aim_l'] + np.array([.20 * math.cos(a), .07 * math.sin(a), .20 * math.sin(a)])
        v['forearm_l'] = v['forearm_l'] + np.array([8 * math.sin(a), 0, 0])
        v['chest'] = v['chest'] + np.array([1.2 * math.sin(a), 2.5 * math.cos(a), 0])
        v['hips_pos'] = v['hips_pos'] + np.array([0, .35 * math.sin(a / 2) ** 2, 0])
        v['aim_r'] = v['aim_r'] + np.array([0, .05 * math.sin(a + 1), 0])
    c.add(stir).tremble(.4, bones=('chest', 'arm_r'))
    fp(c, 'r', (0, *UZ_R), (12, (6.5, -8.5, -11.7), (10.6, -13.8, -3.9), -84, 'inout_sine'), (24, *UZ_R, 'inout_sine'))
    ks = []
    for i in range(0, 25, 2):
        a = 2 * math.pi * i / 12
        ks.append((i, (2.6 + 1.3 * math.cos(a), -4.8 + .3 * math.sin(a), -13.6 + 1.2 * math.sin(a)), (-6.8, -10.4, -5.6), 92, 'smooth'))
    c.view('l', ks)
    c.cam(rot=[[0, -.8, -.4, .5], [6, -.6, -.6, .7, 'smooth'], [12, -.8, -.4, .5, 'smooth'], [18, -1.0, -.2, .3, 'smooth'], [24, -.8, -.4, .5, 'smooth']])
    return c


def cast_orb():
    """渦を腰から掬い上げ、踏み込んで下から押し込む。左手は右腕の内側を支え、螺旋に捻りを伝える。"""
    c = cast('cast_orb', 24, mask='full', fade=(.5, 6))
    c.key(0, UZ)
    c.set(1.6, 'out_quad', hips=(-8, -42, 0), hips_pos=(1.0, -5.8, 2.6), chest=(-12, -32, -8), look=(-2, 0, 0), aim_r=(.62, -.80, .30), forearm_r=(40, 0, 0), aim_l=(.40, .06, -1), forearm_l=(20, 0, 0), elbow_l=20)
    c.key(3.2, BASE, hips=(-14, 40, 0), hips_pos=(0, -5.6, -5.0), torso=(-8, 16, 6), chest=(-6, 28, 12), look=(3, 0, 8), foot_r=(3.2, 0, 6.2, -44, 14), foot_l=(-2.9, 0, -9.4, 0, 0), knee_r=0, knee_l=10,
          aim_r=(-.12, .20, -1), forearm_r=(4, 0, 0), elbow_r=-60, arm_r_pos=(0, .2, -2.2), aim_l=(.42, -.28, -1), forearm_l=(50, 0, 0), elbow_l=30, ease='out_expo')
    c.hold(3.2, 11, dict(hips_pos=(0, .2, -.9), chest=(2, 4, 2), aim_r=(0, .06, 0)))
    c.key(24, END, hips_pos=(0, -1.8, -4.6), foot_l=(-2.6, 0, -8.6, 0, 4), foot_r=(3.0, 0, -1.4, 0, 30), arm_r_pos=(0, 0, 0), ease='inout_sine')
    c.tremble(1.1, 3.2, 10, bones=('chest', 'arm_r', 'forearm_r'))
    finish(c)
    fp(c, 'r', (0, *UZ_R), (1.6, (8.2, -9.4, -8.6), (12, -14.6, -2), -80, 'out_quad'), (3.2, (4.2, -5.2, -14.6), (9.2, -10.8, -5), -60, 'out_expo'), (11, (4.2, -5.0, -15), (9.2, -10.6, -5.2), -30, 'out_sine'), off(22))
    c.view('l', [(0, (3.9, -4.8, -13.6), (-6.8, -10.4, -5.6), 92), (1.6, (-4.6, -6.4, -12), (-9.4, -12, -4), 84, 'out_quad'), (3.2, (-1.8, -7.6, -11.4), (-8.6, -12.8, -4.2), 40, 'out_expo'), (11, (-1.8, -7.7, -11.4), (-8.6, -12.9, -4.2), 40, 'out_sine'), (22, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, -.8, -.4, .5], [1.6, -1.2, -1.4, 1.4, 'out_quad'], [3.2, 1.2, 1.4, -2.0, 'out_expo'], [11, .3, .3, -.6, 'inout_sine'], [23, 0, 0, 0, 'inout_sine']])
    c.ev([1.8, 'sound:taijutsu.whoosh_heavy'], [2.8, 'fx:core/step_dust@root'])
    return c


# ================================================================ 潜る

DV = dict(BASE, hips=(-86, 0, 0), hips_pos=(0, -7.6, 2.0), torso=(6, 0, 0), chest=(8, 0, 0), look=(-30, 0, 0), aim_r=(.12, .04, -1), forearm_r=(4, 0, 0), arm_r_pos=(0, 1.6, 0), aim_l=(-.12, .04, -1), forearm_l=(4, 0, 0), arm_l_pos=(0, 1.6, 0),
          leg_r=(4, 0, 2), shin_r=(-14, 0, 0), leg_l=(-6, 0, -2), shin_l=(-10, 0, 0))
DV = {k: v for k, v in DV.items() if not k.startswith(('foot_', 'knee_'))}


def cast_dive_hold():
    """地中を進む。両腕を槍の穂のように揃え、体をうねらせて脚で土を蹴る。"""
    c = cast('cast_dive_hold', 16, 'loop', mask='full', fade=(3, 1))
    c.key(0, DV)
    c.key(16, DV, ease='linear')

    def swim(t, v):
        a = 2 * math.pi * t / 16
        v['hips'] = v['hips'] + np.array([5 * math.sin(a), 0, 3 * math.sin(a)])
        v['torso'] = v['torso'] + np.array([7 * math.sin(a - .7), 0, 0])
        v['chest'] = v['chest'] + np.array([7 * math.sin(a - 1.4), 0, 0])
        v['hips_pos'] = v['hips_pos'] + np.array([0, .5 * math.sin(a), 0])
        v['leg_r'] = v['leg_r'] + np.array([20 * math.sin(a + .4), 0, 0])
        v['leg_l'] = v['leg_l'] + np.array([-20 * math.sin(a + .4), 0, 0])
        v['shin_r'] = v['shin_r'] + np.array([-14 * (1 + math.sin(a - .9)), 0, 0])
        v['shin_l'] = v['shin_l'] + np.array([-14 * (1 - math.sin(a - .9)), 0, 0])
    c.add(swim)
    for s in 'rl':
        fp(c, s, (0, (3.4, -6.6, -14.4), (8.8, -11, -5), 84), (8, (3.6, -6.2, -14.8), (8.9, -10.7, -5.2), 88, 'inout_sine'), (16, (3.4, -6.6, -14.4), (8.8, -11, -5), 84, 'inout_sine'))
    c.cam(rot=[[0, 0, 0, 0], [4, .4, 0, .8, 'smooth'], [8, 0, 0, 0, 'smooth'], [12, -.4, 0, -.8, 'smooth'], [16, 0, 0, 0, 'smooth']])
    return c


def cast_dive_in():
    """潜り始め（任意）: 跳ねて体を折り、頭から地面へ突き刺さる。終わりは cast_dive_hold へつながる。"""
    c = cast('cast_dive_in', 9, 'hold', mask='full', fade=(.5, 2), air=True)
    st = dict(BASE, hips=(-16, 0, 0), hips_pos=(0, -4.6, .6), torso=(-12, 0, 0), chest=(-12, 0, 0), look=(-4, 0, 0), aim_r=(.30, -.80, .20), forearm_r=(20, 0, 0), aim_l=(-.30, -.80, .20), forearm_l=(20, 0, 0), leg_r=(62, 0, 4), shin_r=(-88, 0, 0), leg_l=(66, 0, -4), shin_l=(-92, 0, 0), arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0))
    st = {k: v for k, v in st.items() if not k.startswith(('foot_', 'knee_'))}
    c.key(0, st)
    c.key(3.4, st, hips=(-60, 0, 0), hips_pos=(0, 10, -2), torso=(-10, 0, 0), chest=(6, 0, 0), look=(-40, 0, 0), aim_r=(.12, .50, -1), forearm_r=(6, 0, 0), aim_l=(-.12, .50, -1), forearm_l=(6, 0, 0), leg_r=(-10, 0, 3), shin_r=(-40, 0, 0), leg_l=(20, 0, -3), shin_l=(-60, 0, 0), ease='out_cubic')
    c.key(6.4, st, hips=(-140, 0, 0), hips_pos=(0, 4, -4), torso=(-6, 0, 0), chest=(4, 0, 0), look=(-110, 0, 0), aim_r=(.10, -1, -.40), forearm_r=(2, 0, 0), aim_l=(-.10, -1, -.40), forearm_l=(2, 0, 0), leg_r=(4, 0, 2), shin_r=(-6, 0, 0), leg_l=(-6, 0, -2), shin_l=(-6, 0, 0), ease='in_quad')
    c.key(9, st, hips=(-120, 0, 0), hips_pos=(0, -16, -6), torso=(0, 0, 0), chest=(6, 0, 0), look=(-90, 0, 0), aim_r=(.10, -.7, -1), forearm_r=(2, 0, 0), aim_l=(-.10, -.7, -1), forearm_l=(2, 0, 0), leg_r=(4, 0, 2), shin_r=(-10, 0, 0), leg_l=(-6, 0, -2), shin_l=(-10, 0, 0), ease='in_quad')
    for s in 'rl':
        fp(c, s, (0, (7.4, -9, -8), (11, -15, -2), 40), (3.4, (3.4, -4.4, -14), (8.8, -10.4, -5), 80, 'out_cubic'), (9, (3.4, -6.6, -14.4), (8.8, -11, -5), 84, 'in_quad'))
    c.cam(rot=[[0, 0, 0, 0], [3.4, 2.4, 0, 0, 'out_cubic'], [6.4, -4.6, 0, 0, 'in_quad'], [9, -2.0, 0, 0, 'inout_sine']])
    c.ev([1, 'sound:taijutsu.whoosh_heavy'], [6.6, 'shake:0.3'], [6.6, 'fx:core/step_dust@root'])
    return c


def cast_dive():
    """地を割って真上へ飛び出し、昇りながら右拳を突き上げる(2.4)。頂点で体を開き、膝で受けて降りる(17)。"""
    c = cast('cast_dive', 28, mask='full', fade=(.3, 6), air=True)
    A = dict(BASE, leg_r=(40, 0, 4), shin_r=(-70, 0, 0), leg_l=(40, 0, -4), shin_l=(-70, 0, 0), footw_r=0, footw_l=0)
    c.key(0, A, hips=(-30, -40, 0), hips_pos=(0, -9, 0), torso=(-26, -14, 0), chest=(-28, -24, 0), look=(20, 0, 0), aim_r=(.20, -.90, -.60), forearm_r=(100, 0, 0), aim_l=(-.10, -.40, -1), forearm_l=(70, 0, 0), leg_r=(100, 0, 4), shin_r=(-130, 0, 0), leg_l=(90, 0, -4), shin_l=(-130, 0, 0))
    c.key(2.4, A, hips=(10, 60, 0), hips_pos=(0, 3.0, 0), torso=(8, 14, 0), chest=(12, 20, 10), look=(44, 0, 6), aim_r=(-.05, 1, -.10), forearm_r=(2, 0, 0), arm_r_pos=(0, 2.2, 0), aim_l=(-.55, -.85, .30), forearm_l=(60, 0, 0), leg_r=(70, 0, 4), shin_r=(-104, 0, 0), leg_l=(-14, 0, -4), shin_l=(-18, 0, 0), ease='out_expo')
    c.key(7.5, A, hips=(6, 40, 0), hips_pos=(0, 5.0, 0), torso=(6, 8, 0), chest=(10, 10, 6), look=(30, 0, 4), aim_r=(.10, 1, .02), forearm_r=(4, 0, 0), arm_r_pos=(0, 1.8, 0), aim_l=(-.80, -.60, .30), forearm_l=(40, 0, 0), leg_r=(56, 0, 5), shin_r=(-88, 0, 0), leg_l=(-6, 0, -6), shin_l=(-34, 0, 0), ease='out_sine')
    c.key(13, A, hips=(-8, 10, 0), hips_pos=(0, 3.0, 0), torso=(-8, 4, 0), chest=(-8, 4, 0), look=(-10, 0, 0), aim_r=(.90, .30, -.20), forearm_r=(26, 0, 0), arm_r_pos=(0, 0, 0), aim_l=(-.95, .10, -.10), forearm_l=(30, 0, 0), leg_r=(34, 0, 5), shin_r=(-52, 0, 0), leg_l=(26, 0, -5), shin_l=(-48, 0, 0), ease='inout_sine')
    c.key(17, A, hips=(-24, -8, 0), hips_pos=(0, -6.6, .4), torso=(-18, -4, 0), chest=(-16, -4, 0), look=(4, 0, 0), aim_r=(.80, -.20, .60), forearm_r=(30, 0, 0), aim_l=(-.30, -.90, -.60), forearm_l=(20, 0, 0), footw_r=1, footw_l=1, foot_r=(4.0, 0, 3.2, -10, 30), foot_l=(-3.4, 0, -3.4, 0, 10), knee_r=24, knee_l=22, ease='in_quad')
    c.key(28, END, footw_r=1, footw_l=1, leg_r=(20, 0, 4), shin_r=(-30, 0, 0), leg_l=(20, 0, -4), shin_l=(-30, 0, 0), foot_r=(3.2, 0, 3.4, 0, 30), foot_l=(-2.8, 0, -3.4, 0, 6), ease='inout_cubic')
    c.lag(look=-.4, aim_l=.5, forearm_l=.7)
    fp(c, 'r', (0, (6.0, -10, -9), (10.6, -15.4, -3), 0), (2.4, (6.8, 2.6, -10.6), (9.6, -7.4, -6.4), 0, 'out_expo'), (7.5, (7.0, 2.4, -10.4), (9.8, -7.6, -6.2), 0, 'out_sine'), (13, (10.2, -5.0, -10.4), (14, -11, -2.8), 50, 'inout_sine'), (17, (9.6, -8.6, -9), (13.6, -14, -2), 60, 'in_quad'), off(26))
    fp(c, 'l', (0, (5.0, -9, -9.6), (9.8, -14.6, -3.4), 30), (2.4, *HIDE, 'out_expo'), (10, *HIDE), (17, (7.8, -9, -10), (11.8, -14.4, -3), 60, 'in_quad'), off(26))
    c.cam(rot=[[0, -1.4, 0, 0], [2.4, 4.8, 0, -1.4, 'out_expo'], [7.5, 2.2, 0, -.8, 'inout_sine'], [13, -1.2, 0, .6, 'inout_sine'], [17, -3.0, 0, 0, 'in_quad'], [20, -.8, 0, 0, 'out_quad'], [27, 0, 0, 0, 'inout_sine']])
    c.ev([.3, 'sound:taijutsu.whoosh_heavy'], [.4, 'shake:0.45'], [.4, 'fx:core/step_dust@root'], [16.8, 'sound:taijutsu.land'], [17, 'fx:core/step_dust@root'])
    return c


# ================================================================ 座禅

def _lotus(s):
    """座禅の脚。腿を斜め前へ寝かせ、膝から先を内へ畳む (leg, shin)"""
    from ..mathx import norm, to_euler
    g = 1 if s == 'r' else -1
    d = norm(np.array([g * .80, -.08, -.60]))
    x = np.array([0, -g * 1.0, 0])
    x = norm(x - d * np.dot(d, x))
    R = np.stack([x, -d, np.cross(x, -d)], 1)
    return tuple(float(q) for q in to_euler(R, (80, -g * 40, g * 80)))


ZZ = dict(BASE, hips=(0, 0, 0), hips_pos=(0, -10.0, 1.4), torso=(-2, 0, 0), chest=(-3, 0, 0), look=(-10, 0, 0), leg_r=_lotus('r'), leg_l=_lotus('l'), shin_r=(-128, 0, 0), shin_l=(-120, 0, 0),
          aim_r=(-.42, -.95, -.90), forearm_r=(30, 0, 0), elbow_r=20, aim_l=(.42, -.95, -.90), forearm_l=(30, 0, 0), elbow_l=20)
ZZ = {k: v for k, v in ZZ.items() if not k.startswith(('foot_', 'knee_'))}
ZZ_S = ((2.8, -8.6, -11.4), (9.2, -13.6, -4.6), -60)


def cast_meditate_hold():
    """座禅のまま深く息をする。八秒の集気が続く間ずっと流しておける輪。"""
    c = cast('cast_meditate_hold', 72, 'loop', mask='full', fade=(4, 3), air=True)
    c.key(0, ZZ)
    c.set(32, 'inout_sine', chest=(3, 0, 0), torso=(1, 0, 0), look=(-6, 0, 0), hips_pos=(0, -9.8, 1.4), aim_r=(-.42, -.88, -.94), aim_l=(.42, -.88, -.94))
    c.key(72, ZZ, ease='inout_sine')
    c.lag(aim_r=2, aim_l=2, look=3)
    for s in 'rl':
        fp(c, s, (0, *ZZ_S), (32, (2.8, -8.0, -11.6), (9.2, -13.2, -4.6), -60, 'inout_sine'), (72, *ZZ_S, 'inout_sine'))
    c.cam(rot=[[0, -.6, 0, 0], [32, .4, 0, 0, 'inout_sine'], [72, -.6, 0, 0, 'inout_sine']])
    return c


def cast_meditate():
    """静かに腰を下ろして座禅を組み(10)、八秒のあいだ深く息をし、開眼して気を開き(163)、立ち上がる。"""
    c = cast('cast_meditate', 190, mask='full', fade=(1, 8), air=True)
    up = dict(BASE, hips=(-2, 0, 0), hips_pos=(0, -1.4, 0), torso=(-2, 0, 0), chest=(-4, 0, 0), look=(-8, 0, 0), foot_r=(2.6, 0, 1.2, 0, 14), foot_l=(-2.6, 0, -.4, 0, 14), footw_r=1, footw_l=1, leg_r=(30, 0, 14), leg_l=(30, 0, -14), shin_r=(-60, 0, 0), shin_l=(-60, 0, 0),
              aim_r=(-.42, -.30, -1), forearm_r=(74, 0, 0), elbow_r=20, aim_l=(.42, -.30, -1), forearm_l=(74, 0, 0), elbow_l=20)
    sit = dict(ZZ, footw_r=0, footw_l=0)
    c.key(0, up)
    c.key(5, up, hips=(-22, 0, 0), hips_pos=(0, -6.6, 1.0), torso=(-14, 0, 0), chest=(-12, 0, 0), look=(-10, 0, 0), knee_r=38, knee_l=38, footw_r=.8, footw_l=.8, aim_r=(.30, -.70, -.80), aim_l=(-.30, -.70, -.80), forearm_r=(30, 0, 0), forearm_l=(30, 0, 0), ease='inout_sine')
    c.key(10, sit, knee_r=38, knee_l=38, ease='out_quad')
    c.key(160, sit, knee_r=38, knee_l=38, ease='linear')

    def zen(t, v):
        if 10 < t < 160:
            w = min(1, (t - 10) / 12, (160 - t) / 4)
            s = (.5 - .5 * math.cos((t - 10) * 2 * math.pi / 50)) * w
            v['chest'] = v['chest'] + np.array([7 * s, 0, 0])
            v['torso'] = v['torso'] + np.array([3 * s, 0, 0])
            v['hips_pos'] = v['hips_pos'] + np.array([0, .25 * s, 0])
            v['look'] = v['look'] + np.array([5 * s, 0, 0])
            v['aim_r'] = v['aim_r'] + np.array([0, .08 * s, -.04 * s])
            v['aim_l'] = v['aim_l'] + np.array([0, .08 * s, -.04 * s])
    c.add(zen)
    c.key(163, sit, chest=(14, 0, 0), torso=(8, 0, 0), look=(8, 0, 0), aim_r=(.90, -.50, -.40), aim_l=(-.90, -.50, -.40), forearm_r=(40, 0, 0), forearm_l=(40, 0, 0), knee_r=38, knee_l=38, ease='out_expo')
    c.key(172, sit, chest=(8, 0, 0), torso=(6, 0, 0), look=(4, 0, 0), aim_r=(.90, -.60, -.36), aim_l=(-.90, -.60, -.36), forearm_r=(40, 0, 0), forearm_l=(40, 0, 0), knee_r=38, knee_l=38, ease='inout_sine')
    c.key(180, up, hips=(-20, 0, 0), hips_pos=(0, -5.8, .8), torso=(-12, 0, 0), chest=(-8, 0, 0), look=(2, 0, 0), knee_r=30, knee_l=30, aim_r=(.50, -.80, -.40), aim_l=(-.50, -.80, -.40), forearm_r=(20, 0, 0), forearm_l=(20, 0, 0), ease='inout_sine')
    c.key(190, dict(END, footw_r=1, footw_l=1, leg_r=(30, 0, 14), leg_l=(30, 0, -14), shin_r=(-60, 0, 0), shin_l=(-60, 0, 0)), foot_r=(2.8, 0, 2.6, 0, 24), foot_l=(-2.6, 0, -2.2, 0, 8), ease='inout_sine')
    for s in 'rl':
        fp(c, s, (0, (2.8, -6.8, -11), (9.2, -12.4, -4.6), 0), (10, *ZZ_S, 'inout_sine'), (160, *ZZ_S), (163, (9.4, -7.0, -10.8), (13.4, -13, -3), -40, 'out_expo'), (172, (9.2, -7.6, -10.6), (13.2, -13.6, -3), -40, 'inout_sine'), off(186))
    c.cam(rot=[[0, 0, 0, 0], [10, -.8, 0, 0, 'inout_sine'], *[[10 + 25 * i, -.8 if i % 2 == 0 else .4, 0, 0, 'inout_sine'] for i in range(1, 6)], [160, -.8, 0, 0, 'inout_sine'], [163, 2.4, 0, 0, 'out_expo'], [172, .8, 0, 0, 'inout_sine'], [188, 0, 0, 0, 'inout_sine']])
    return c


ALL = [cast_summon, cast_fist, cast_grip, cast_eye_hold, cast_eye, cast_scroll, cast_brush, cast_word, cast_mold, cast_embrace_hold, cast_embrace, cast_sweep_down, cast_heal_hold, cast_heal, cast_seal_cross, cast_orb_raise_hold, cast_orb_raise,
       cast_lift_hold, cast_lift, cast_slash_big_hold, cast_slash_big, cast_draw, cast_whip, cast_orb_hold, cast_orb, cast_dive_hold, cast_dive_in, cast_dive, cast_meditate_hold, cast_meditate]


def clips():
    return low_holds({c.path: c for c in (f() for f in ALL)})
