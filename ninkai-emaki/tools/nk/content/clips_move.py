"""移動の動き（FORMATS §3 の「移動」一式）。立ち姿・受け・崩れ・着地は clips_kamae3.py。"""
import math

import numpy as np

from ..anim import Clip
from .poses import *


RUN_FOOT = [(.00, 1.5, 0, -6.6, 14), (.13, 1.4, 0, -.2, 0), (.27, 1.4, .35, 7.2, -38), (.41, 1.7, 5.2, 11.4, -72), (.57, 2.0, 8.0, 6.0, -62), (.73, 2.0, 6.6, -4.0, -22), (.88, 1.7, 2.8, -9.4, 14)]


def feet(c, path, k=1.0):
    c.cyc('foot_r', [(p, x, y, z * k, a, 2) for p, x, y, z, a in path])
    c.cyc('foot_l', [(p, -x, y, z * k, a, 2) for p, x, y, z, a in path], .5)
    return c


def wave(c, name, base, amp, n=1, ph=0.0):
    """base + amp·sin(2π(n·位相+ph)) の周期チャンネル"""
    L = c.length
    c.ch[name] = lambda t: np.array([b + a * math.sin(2 * math.pi * (n * t / L + ph)) for b, a in zip(base, amp)])


def _v(*a):
    return np.array(a, float)


def _s(t, L, n, ph):
    return math.sin(2 * math.pi * (n * t / L + ph))


def water_run():
    """水上走り。腰高で膝を高く上げ、細かい足運びで水面を叩く。腕は広げて釣り合いを取る。"""
    c = Clip('player/water_run', 8, 'loop', fade=(3, 4), speed=4.8)
    feet(c, [(.00, 1.7, .1, -5.0, 6), (.12, 1.6, 0, -.5, 0), (.24, 1.6, .5, 5.0, -30), (.38, 1.9, 5.4, 8.0, -58), (.55, 2.2, 7.6, 3.4, -40), (.72, 2.2, 7.0, -4.4, -6), (.88, 1.9, 2.6, -6.6, 12)])
    wave(c, 'hips_pos', (0, -1.3, 0), (0, .75, 0), 2, -.19)
    wave(c, 'hips', (-9, 0, 0), (1, 9, 2.5), 1, .25)
    wave(c, 'torso', (-9, 0, 0), (0, -5, -2), 1, .22)
    wave(c, 'chest', (-9, 0, 0), (0, -9, -3), 1, .20)
    wave(c, 'head', (22, 0, 0), (2, 4, 2), 1, .16)
    c.add(lambda t, v: v.update({
        'arm_r': _v(-34 + 10 * _s(t, 8, 1, .25), -10, 40 + 5 * _s(t, 8, 2, -.1)), 'arm_l': _v(-34 - 10 * _s(t, 8, 1, .25), 10, -40 - 5 * _s(t, 8, 2, -.1)),
        'forearm_r': _v(26 + 8 * _s(t, 8, 2, -.3), 0, 0), 'forearm_l': _v(26 + 8 * _s(t, 8, 2, -.3), 0, 0), 'hand_r': _v(0, 0, 22), 'hand_l': _v(0, 0, -22)}))
    c.ev([0, 'fx:core/water_step'], [4, 'fx:core/water_step'])
    return c


def wall_run_left():
    """左の壁を走る。体を壁から外へ倒し、壁側の手で壁をなでる。"""
    c = Clip('player/wall_run_left', 10, 'loop', mask='full', fade=(2, 3), air=True, speed=4.8)
    feet(c, [(p, x - .6, y, z, a) for p, x, y, z, a in RUN_FOOT])
    c.set(0, root=(0, 6, -40), root_pos=(-5.6, 4.6, 0))
    wave(c, 'hips_pos', (0, -2.0, 0), (0, .8, 0), 2, -.19)
    wave(c, 'hips', (-13, 0, 0), (2, 10, 3), 1, .25)
    wave(c, 'torso', (-10, 0, 3), (0, -5, -2), 1, .22)
    wave(c, 'chest', (-11, 6, 6), (0, -8, -2), 1, .20)
    wave(c, 'head', (31, -4, 17), (2, 3, 1.5), 1, .16)
    c.add(lambda t, v: v.update({
        'arm_r': _v(-52 + 6 * _s(t, 10, 2, -.3), -10, 34 + 5 * _s(t, 10, 2, -.05)), 'forearm_r': _v(14 + 6 * _s(t, 10, 2, -.42), 0, 0),
        'arm_l': _v(-26 + 5 * _s(t, 10, 2, -.3), 10, -38 - 3 * _s(t, 10, 1, 0)), 'forearm_l': _v(22 + 8 * _s(t, 10, 2, -.4), 0, 0), 'hand_l': _v(-20, 0, 10), 'hand_r': _v(-6, 0, 6)}))
    c.ev([0, 'fx:core/step_dust@root'], [5, 'fx:core/step_dust@root'])
    return c


def wall_climb():
    """壁を駆け上がる。足裏で壁を蹴り、手で引き寄せる。"""
    c = Clip('player/wall_climb', 9, 'loop', mask='full', fade=(2, 3), air=True)
    feet(c, [(.00, 2.0, 9.6, -4.6, 72), (.17, 2.0, 5.4, -4.6, 78), (.34, 1.9, .6, -4.4, 60), (.46, 2.1, -.8, -1.5, 20), (.62, 2.4, 2.8, 1.6, -10), (.80, 2.4, 8.0, -.8, 35)])
    wave(c, 'hips_pos', (0, 0, 2.6), (.3, 1.0, .3), 2, -.10)
    wave(c, 'hips', (4, 0, 0), (2, 9, 5), 1, .25)
    wave(c, 'torso', (-9, 0, 0), (0, -5, -4), 1, .23)
    wave(c, 'chest', (-10, 0, 0), (2, -8, -5), 1, .21)
    wave(c, 'head', (30, 0, 0), (3, 4, 3), 1, .15)
    c.cyc('arm_r', [(.0, 62, 0, 8), (.25, 30, 0, 14), (.5, 108, 0, 12), (.72, 152, 0, 6), (.86, 128, 0, 5)], .5)
    c.cyc('arm_l', [(.0, 62, 0, -8), (.25, 30, 0, -14), (.5, 108, 0, -12), (.72, 152, 0, -6), (.86, 128, 0, -5)], 0)
    c.cyc('forearm_r', [(.0, 78, 0, 0), (.25, 88, 0, 0), (.5, 70, 0, 0), (.72, 14, 0, 0), (.86, 30, 0, 0)], .5)
    c.cyc('forearm_l', [(.0, 78, 0, 0), (.25, 88, 0, 0), (.5, 70, 0, 0), (.72, 14, 0, 0), (.86, 30, 0, 0)], 0)
    c.ev([0, 'fx:core/step_dust@root'], [4.5, 'fx:core/step_dust@root'])
    return c


def wall_cling():
    """壁に貼り付いて肩越しに下をうかがう。"""
    c = Clip('player/wall_cling', 60, 'loop', mask='full', fade=(2, 3), air=True)
    P = dict(hips=(6, -10, 0), hips_pos=(0, -1.2, 2.4), torso=(-6, -8, 0), chest=(-4, -12, -4), head=(-6, -46, 4),
             arm_r=(8, 0, 34), forearm_r=(64, 0, 0), arm_l=(158, 0, -14), forearm_l=(24, 0, 0), hand_l=(35, 0, 0), hand_r=(0, 0, 0),
             foot_r=(3.0, 4.0, -4.4, 70, 14), foot_l=(-2.4, 7.4, -4.5, 76, 10), knee_r=26, knee_l=20)
    c.key(0, P)
    c.set(22, hips_pos=(.1, -1.7, 2.7), chest=(-6, -11, -3), head=(-9, -42, 3), arm_r=(12, 0, 31), forearm_l=(20, 0, 0))
    c.set(42, hips_pos=(-.1, -1.3, 2.5), chest=(-4, -14, -5), head=(-5, -54, 5), arm_r=(6, 0, 36), forearm_l=(25, 0, 0))
    c.key(60, P)
    c.lag(arm_r=2, head=1)
    return c


def dash_f():
    """瞬身・前。1tickで伸び切り、矢のように保ってから足を回収する。"""
    c = Clip('player/dash_f', 9, mask='full', fade=(.5, 3), air=True)
    c.key(0, hips=(-18, 10, 0), hips_pos=(0, -4.6, 0), torso=(-18, 0, 0), chest=(-16, 0, 0), head=(38, -6, 0), arm_r=(20, 0, 10), forearm_r=(80, 0, 0), arm_l=(20, 0, -10), forearm_l=(80, 0, 0),
          hand_r=(0, 0, 0), hand_l=(0, 0, 0), foot_r=(2, 0, 4, -30), foot_l=(-2, 0, -3, 0), knee_r=0, knee_l=0)
    ext = dict(hips=(-34, 10, 0), hips_pos=(0, -4.2, -2.4), torso=(-20, -4, 0), chest=(-20, -6, 0), head=(62, 0, 0), arm_r=(-74, -12, 16), forearm_r=(0, 0, 0), arm_l=(-74, 12, -16), forearm_l=(0, 0, 0),
               hand_r=(-14, 0, 6), hand_l=(-14, 0, -6), foot_r=(1.8, 3.2, 12.2, -78), foot_l=(-2, 2.6, -6.4, 10), knee_r=0, knee_l=0)
    c.key(1.4, ext, ease='out_expo')
    c.hold(1.4, 5.2, dict(hips=(-3, 0, 0), foot_r=(0, 1, .4, 0, 0), foot_l=(0, -.6, -1, 0, 0), arm_r=(-5, 0, 2), arm_l=(-5, 0, -2), hips_pos=(0, .5, -.4)))
    c.key(7, RUNISH, ease='inout_sine')
    c.key(9, STANCE, ease='inout_sine')
    c.lag(arm_r=.4, arm_l=.4, hand_r=.8, hand_l=.8)
    c.ev([0, 'sound:taijutsu.whoosh_light'], [1, 'fx:core/step_dust@root'])
    c.cam(rot=[[0, 0, 0, 0], [1.2, -1.6, 0, 0, 'out_expo'], [9, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [1.2, 0, -.6, -.8, 'out_expo'], [9, 0, 0, 0, 'inout_sine']])
    return c


RUNISH = dict(hips=(-14, 4, 0), hips_pos=(0, -2.6, -.6), torso=(-13, 0, 0), chest=(-14, 0, 0), head=(36, 4, 0), arm_r=(-40, 0, 14), forearm_r=(28, 0, 0), arm_l=(-20, 0, -14), forearm_l=(36, 0, 0),
              foot_r=(2, 1.6, 4, -30), foot_l=(-2, 0, -4.4, 6), knee_r=4, knee_l=4)


def dash_b():
    """瞬身・後ろ。両足で地を蹴り、体を丸めて低く跳び退く。"""
    c = Clip('player/dash_b', 9, mask='full', fade=(.5, 3), air=True)
    c.key(0, STANCE, hips_pos=(0, -4, -1), torso=(-20, 0, 0), chest=(-16, 0, 0), head=(26, 10, 0))
    c.key(1.3, hips=(20, -8, 0), hips_pos=(0, .2, 1.6), torso=(-24, 0, 0), chest=(-26, 0, 0), head=(24, 8, 0), arm_r=(72, 0, 12), forearm_r=(34, 0, 0), arm_l=(80, 0, -14), forearm_l=(26, 0, 0),
          foot_r=(2.4, 4.2, -8.2, 24), foot_l=(-2.4, 2.6, -9.6, 20), knee_r=10, knee_l=10, ease='out_expo')
    c.hold(1.3, 4.8, dict(hips=(4, 0, 0), foot_r=(0, -.8, 1.0, 0, 0), foot_l=(0, -.6, 1.2, 0, 0), hips_pos=(0, .4, .2), arm_r=(6, 0, 2), arm_l=(6, 0, -2)))
    c.key(6.4, hips=(-10, -14, 0), hips_pos=(0, -4.6, .6), torso=(-18, -4, 0), chest=(-16, -6, 0), head=(36, 26, 0), arm_r=(-34, 0, 26), forearm_r=(40, 0, 0), arm_l=(44, 0, -16), forearm_l=(48, 0, 0),
          foot_r=(3.2, 0, 5.2, -8, 26), foot_l=(-2.8, 0, -4.8, 0, 4), knee_r=14, knee_l=10, ease='out_quad')
    c.key(9, STANCE, ease='inout_sine')
    c.lag(arm_r=.5, arm_l=.7, head=.3)
    c.ev([0, 'sound:taijutsu.whoosh_light'], [.5, 'fx:core/step_dust@root'], [6, 'fx:core/step_dust@root'])
    c.cam(rot=[[0, 0, 0, 0], [1.2, 1.4, 0, 0, 'out_expo'], [9, 0, 0, 0, 'inout_sine']])
    return c


def dash_l():
    """瞬身・左。体を進む側へ倒し、残した脚が一直線に尾を引く。"""
    c = Clip('player/dash_l', 9, mask='full', fade=(.5, 3), air=True)
    c.key(0, STANCE, hips_pos=(1, -4.4, 0), hips=(-6, 6, -6), torso=(-12, 0, -8), chest=(-10, 0, -8), head=(20, 0, 10), foot_r=(3.4, 0, 1, 0, 10), foot_l=(-1.6, 0, -1, 0, 10))
    c.key(1.3, hips=(-10, 12, 30), hips_pos=(-3.4, -4.6, -.6), torso=(-14, 4, 12), chest=(-12, 6, 10), head=(28, -14, -34), arm_r=(-10, 0, 62), forearm_r=(12, 0, 0), arm_l=(38, 0, -24), forearm_l=(30, 0, 0),
          foot_r=(11.6, 1.2, 2.4, -20, 30), foot_l=(-5.6, 1.6, -2.4, 0, 26), knee_r=20, knee_l=26, ease='out_expo')
    c.hold(1.3, 5.0, dict(hips=(0, 2, 3), foot_r=(.4, .8, .4, -10, 0), arm_r=(-6, 0, 6), hips_pos=(-.5, .3, 0), foot_l=(-.6, -.6, 0, 0, 0)))
    c.key(6.6, STANCE, hips_pos=(-.8, -3.8, 0), hips=(-6, -8, 8), torso=(-12, 0, 6), chest=(-10, -4, 4), head=(24, 16, -12), foot_l=(-3.6, 0, -2.6, 0, 14), foot_r=(4.0, 0, 3.4, -6, 26), arm_r=(-30, 0, 40), ease='out_quad')
    c.key(9, STANCE, ease='inout_sine')
    c.lag(arm_r=.6, arm_l=.4, head=.3, foot_r=.2)
    c.ev([0, 'sound:taijutsu.whoosh_light'], [.5, 'fx:core/step_dust@root'])
    c.cam(rot=[[0, 0, 0, 0], [1.2, 0, 0, 2.2, 'out_expo'], [9, 0, 0, 0, 'inout_sine']])
    return c


def air_jump():
    """空中跳躍。膝を抱えて前方へ1回転し、体を開いて抜ける。"""
    c = Clip('player/air_jump', 13, mask='full', fade=(1, 4), air=True)
    c.key(0, AIR, hips=(10, 0, 0), arm_r=(120, 0, 20), arm_l=(120, 0, -20), forearm_r=(20, 0, 0), forearm_l=(20, 0, 0), leg_r=(10, 0, 3), leg_l=(-12, 0, -3), shin_r=(-30, 0, 0), shin_l=(-40, 0, 0), torso=(8, 0, 0), chest=(8, 0, 0), head=(6, 0, 0))
    tuck = dict(torso=(-30, 0, 0), chest=(-30, 0, 0), head=(-26, 0, 0), arm_r=(62, 0, -6), arm_l=(62, 0, 6), forearm_r=(58, 0, 0), forearm_l=(58, 0, 0), leg_r=(112, 0, 6), leg_l=(108, 0, -6), shin_r=(-136, 0, 0), shin_l=(-132, 0, 0))
    c.key(2, tuck, hips=(-70, 0, 0), hips_pos=(0, 5, 0), ease='out_cubic')
    c.key(5.5, tuck, hips=(-255, 0, 0), hips_pos=(0, 5.5, 0), ease='linear')
    c.key(8, AIR, hips=(-350, 0, 0), hips_pos=(0, .6, 0), torso=(-10, 0, 0), chest=(-4, 0, 0), head=(16, 0, 0), arm_r=(-30, 0, 66), arm_l=(-30, 0, -66), forearm_r=(16, 0, 0), forearm_l=(16, 0, 0),
          leg_r=(44, 0, 6), shin_r=(-74, 0, 0), leg_l=(-14, 0, -4), shin_l=(-30, 0, 0), ease='out_quad')
    c.key(13, AIR, hips=(-360, 0, 0), ease='inout_sine')
    c.lag(arm_r=.4, arm_l=.4, head=.3)
    c.wrap('hips', 12.9, (360, 0, 0))
    c.ev([0, 'sound:taijutsu.whoosh_light'])
    c.cam(rot=[[0, 0, 0, 0], [3, -3, 0, 0, 'out_quad'], [9, 1.2, 0, 0, 'inout_sine'], [13, 0, 0, 0, 'inout_sine']])
    return c


def glide():
    """滑空。手足を広げて風に乗り、細かくばたつく。"""
    c = Clip('player/glide', 24, 'loop', mask='full', fade=(4, 4), air=True)
    c.add(lambda t, v: v.update({
        'hips': _v(-66 + 2 * _s(t, 24, 1, 0), 0, 3.5 * _s(t, 24, 1, .2)), 'hips_pos': _v(0, -2 + .7 * _s(t, 24, 1, .1), 0), 'torso': _v(10, 0, 1.5 * _s(t, 24, 1, .3)), 'chest': _v(14 + 1.5 * _s(t, 24, 2, 0), 0, 0),
        'head': _v(42, 0, -3 * _s(t, 24, 1, .2)),
        'arm_r': _v(-6 + 5 * _s(t, 24, 3, .1), -12, 84 + 5 * _s(t, 24, 1, .35)), 'arm_l': _v(-6 + 5 * _s(t, 24, 3, .22), 12, -84 + 5 * _s(t, 24, 1, .35)),
        'forearm_r': _v(26 + 7 * _s(t, 24, 3, -.02), 0, 0), 'forearm_l': _v(26 + 7 * _s(t, 24, 3, .1), 0, 0), 'hand_r': _v(-10 + 6 * _s(t, 24, 3, -.1), 0, 0), 'hand_l': _v(-10 + 6 * _s(t, 24, 3, .02), 0, 0),
        'leg_r': _v(-10 + 6 * _s(t, 24, 3, .4), 0, 15), 'leg_l': _v(-10 + 6 * _s(t, 24, 3, .55), 0, -15), 'shin_r': _v(-34 + 7 * _s(t, 24, 3, .3), 0, 0), 'shin_l': _v(-34 + 7 * _s(t, 24, 3, .45), 0, 0),
        'ankle_r': _v(-40, 0, 0), 'ankle_l': _v(-40, 0, 0)}))
    return c


def glide_gaitou():
    """外套の翼で滑空。腕をいっぱいに張って布を受け、両足は揃えて後ろへ流す。体は一枚の矢のように伸びる。"""
    c = Clip('player/glide_gaitou', 40, 'loop', mask='full', fade=(3, 4), air=True)
    c.add(lambda t, v: v.update({
        'hips': _v(-73 + 1.6 * _s(t, 40, 1, 0), 0, 1.6 * _s(t, 40, 1, .2)), 'hips_pos': _v(0, -1 + .8 * _s(t, 40, 1, .1), 0), 'torso': _v(7, 0, 0), 'chest': _v(12 + 1.2 * _s(t, 40, 2, 0), 0, 0),
        'head': _v(46, 0, -1.5 * _s(t, 40, 1, .2)),
        'arm_r': _v(-15 + 2.2 * _s(t, 40, 4, .1), -8, 93 + 2.6 * _s(t, 40, 2, .35)), 'arm_l': _v(-15 + 2.2 * _s(t, 40, 4, .22), 8, -93 + 2.6 * _s(t, 40, 2, .35)),
        'forearm_r': _v(9 + 3 * _s(t, 40, 4, -.02), 0, 0), 'forearm_l': _v(9 + 3 * _s(t, 40, 4, .1), 0, 0), 'hand_r': _v(-4, 0, 0), 'hand_l': _v(-4, 0, 0),
        'leg_r': _v(-8 + 3.5 * _s(t, 40, 3, .4), 0, 4), 'leg_l': _v(-3 + 3.5 * _s(t, 40, 3, .62), 0, -4), 'shin_r': _v(-10 + 4 * _s(t, 40, 3, .3), 0, 0), 'shin_l': _v(-24 + 4 * _s(t, 40, 3, .52), 0, 0),
        'ankle_r': _v(-52, 0, 0), 'ankle_l': _v(-52, 0, 0)}))
    # 一人称: 布の端を握った両の腕が、画面の左右に見える
    for h, k in (('r', 1), ('l', -1)):
        n = [(i * 10, (k * (13.4 + .25 * _s(i * 10, 40, 1, .1)), -4.3 + .35 * _s(i * 10, 40, 1, .3 if k > 0 else .5), -13.6), (k * 20.5, -8.0, -5.6), 30) for i in range(5)]
        c.view(h, [n[0]] + [x + ('inout_sine',) for x in n[1:]])
    return c


def chakra_charge():
    """チャクラを練る。腰を落とし、腹の前で両掌に気を包んで押し縮める。"""
    c = Clip('player/chakra_charge', 40, 'loop', mask='auto', fade=(3, 4))
    P = dict(STAND, hips_pos=(0, -3.0, .6), hips=(-4, 0, 0), torso=(-5, 0, 0), chest=(-7, 0, 0), head=(4, 0, 0), foot_r=(4.4, 0, .6, 0, 28), foot_l=(-4.4, 0, .6, 0, 28), knee_r=26, knee_l=26)
    c.key(0, P)
    c.set(20, hips_pos=(0, -3.5, .7), chest=(-10, 0, 0), torso=(-7, 0, 0), head=(8, 0, 0))
    c.key(40, P)
    c.tremble(.35, bones=('chest', 'head', 'torso'))
    # 右手を上、左手を下に、見えない珠を挟む
    c.ik('r', [(0, 1.0, 1.9, .5), (20, .7, 1.2, .5, 'inout_sine'), (40, 1.0, 1.9, .5, 'inout_sine')], [(0, 74, 6, -78), (20, 72, 4, -82, 'inout_sine'), (40, 74, 6, -78, 'inout_sine')])
    c.ik('l', [(0, -1.0, -2.9, .5), (20, -.7, -2.3, .5, 'inout_sine'), (40, -1.0, -2.9, .5, 'inout_sine')], [(0, 74, -6, -78), (20, 76, -4, -74, 'inout_sine'), (40, 74, -6, -78, 'inout_sine')])
    return c


def fall():
    """落下。腕は風に持ち上げられ、脚は着地を探す。"""
    c = Clip('player/fall', 20, 'loop', mask='full', fade=(4, 3), air=True)
    c.add(lambda t, v: v.update({
        'hips': _v(-8 + 2 * _s(t, 20, 1, 0), 0, 2 * _s(t, 20, 1, .25)), 'hips_pos': _v(0, 0, 0), 'torso': _v(-8, 0, 0), 'chest': _v(-8 + 2 * _s(t, 20, 2, 0), 0, 0), 'head': _v(-8, 0, 0),
        'arm_r': _v(24 + 9 * _s(t, 20, 2, 0), 0, 118 + 8 * _s(t, 20, 3, .1)), 'arm_l': _v(24 + 9 * _s(t, 20, 2, .2), 0, -118 - 8 * _s(t, 20, 3, .3)),
        'forearm_r': _v(34 + 10 * _s(t, 20, 3, -.05), 0, 0), 'forearm_l': _v(34 + 10 * _s(t, 20, 3, .15), 0, 0), 'hand_r': _v(-12, 0, 0), 'hand_l': _v(-12, 0, 0),
        'leg_r': _v(48 + 5 * _s(t, 20, 1, .2), 0, 7), 'shin_r': _v(-78 + 5 * _s(t, 20, 1, .1), 0, 0), 'leg_l': _v(6 + 5 * _s(t, 20, 1, .6), 0, -7), 'shin_l': _v(-46 + 6 * _s(t, 20, 1, .5), 0, 0),
        'ankle_r': _v(-20, 0, 0), 'ankle_l': _v(-30, 0, 0)}))
    return c


def parry():
    """弾き。左の手刀で外へ払い、体ごと開いて止める。"""
    c = Clip('player/parry', 10, mask='auto', fade=(.5, 3))
    c.key(0, STANCE, hips_pos=(0, -2.6, .6), chest=(-8, -26, 0), head=(9, 34, 0), arm_l=(70, 0, 14), forearm_l=(96, 0, 0), arm_r=(10, 0, 14), forearm_r=(84, 0, 0))
    c.key(1.4, STANCE, hips=(0, 2, 0), hips_pos=(0, -3.2, -.8), torso=(-6, 10, 0), chest=(-3, 30, 6), head=(6, -26, 0), arm_l=(92, 0, -46), forearm_l=(26, 0, 0), hand_l=(-24, 0, 0), arm_l_pos=(-.6, .3, -1.2), arm_r=(-34, 0, 22), forearm_r=(88, 0, 0),
          foot_l=(-3.4, 0, -5.4, 0, 8), foot_r=(3.2, 0, 4.4, -10, 34), ease='out_expo')
    c.hold(1.4, 5, dict(chest=(0, 3, 0), arm_l=(2, 0, -4)))
    c.key(10, STANCE, ease='inout_sine')
    c.ev([1, 'sound:taijutsu.parry'], [1, 'hit'], [1, 'shake:0.25'])
    c.view('l', [(0, (2.4, -4.6, -10.5), (-5.4, -9, -5.6), 60), (1.4, (-5.6, -1.4, -12.4), (-9.6, -8, -6), 20, 'out_expo'), (5, (-6, -1.5, -12.2), (-10, -8, -5.8), 16, 'out_sine'), (10, *FP_OFF_L, 'in_quad')])
    c.view('r', [(0, *FP_R), (1.4, (7.4, -7.2, -8.8), (11.5, -13, -2.4), 30, 'out_expo'), (10, *FP_OFF_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.2, 0, 2.2, -1.2, 'out_expo'], [8, 0, 0, 0, 'inout_sine']])
    return c




def substitute():
    """変わり身。身を縮めながら片手印を顔の前へ立てる。"""
    c = Clip('player/substitute', 9, 'hold', mask='full', fade=(.5, 3))
    c.key(0, STANCE, chest=(10, 6, 0), torso=(6, 0, 0), head=(-10, 10, 0), hips_pos=(0, -2, 1.4))
    c.key(1.8, STANCE, hips=(-8, -10, 0), hips_pos=(0, -5.4, .4), torso=(-16, -4, 0), chest=(-16, -4, 0), head=(26, 16, 0), arm_l=(-30, 0, -36), forearm_l=(40, 0, 0), foot_r=(3.6, 0, 4.2, -10, 30), foot_l=(-3.2, 0, -3.8, 0, 10), knee_r=24, knee_l=18, ease='out_expo')
    c.hold(1.8, 9, dict(hips_pos=(0, -.5, 0), chest=(-2, 0, 0)))
    c.ik('r', [(0, 4, -1, 1), (1.6, .5, 6.2, .8, 'out_expo'), (9, .5, 5.9, .8, 'out_sine')], [(0, 130, 0, 0), (1.6, 176, 6, 8, 'out_expo')], [(0, .0), (1.2, 1, 'out_expo')])
    c.ev([1, 'sound:ninpo.substitute'])
    return c


ALL = [water_run, wall_run_left, wall_climb, wall_cling, dash_f, dash_b, dash_l, air_jump, glide, glide_gaitou, chakra_charge, fall, parry, substitute]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    for a, b in (('player/wall_run_left', 'player/wall_run_right'), ('player/dash_l', 'player/dash_r')):
        out[b] = out[a].mirrored(b)
    return out
