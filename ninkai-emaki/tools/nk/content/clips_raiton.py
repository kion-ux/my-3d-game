"""雷遁だけの動き"""
from ..anim import Clip
from .poses import *


def cast(name, L, loop='once', **kw):
    kw.setdefault('mask', 'auto')
    kw.setdefault('fade', (1, 4))
    return Clip('player/' + name, L, loop, **kw)


def raishin_throw():
    """指に針を挟み、右手・左手と続けて外へ払って投げる。3tick目と10tick目に手を離れる。"""
    c = cast('raishin_throw', 20, fade=(.6, 4))
    # 右手を左腰へ引き付ける（針を見せる）
    c.key(0, STANCE, hips=(-2, 10, 0), hips_pos=(0, -2.4, .6), chest=(-6, 12, 0), torso=(-6, 6, 0), head=(12, -26, 0), reach_r=(-1.0, 19.6, -7.6), reach_l=(-3.2, 18.2, -7.0), reachw_r=1, reachw_l=1, elbow_r=26, elbow_l=8)
    c.key(1.7, STANCE, hips=(-5, 30, 0), hips_pos=(-.4, -3.4, .8), torso=(-8, 14, 0), chest=(-8, 30, 0), head=(16, -64, 0), foot_r=(3.4, 0, 4.4, 0, 34), foot_l=(-3.0, 0, -4.2, 0, 10),
          reach_r=(-5.6, 20.4, -6.6), reach_l=(-4.6, 17.0, -5.4), reachw_r=1, reachw_l=1, elbow_r=40, elbow_l=16, ease='out_quad')
    # 右を外へ払う
    c.key(3.0, STANCE, hips=(-6, -30, 0), hips_pos=(.5, -4.2, -2.4), torso=(-6, -14, 0), chest=(-6, -30, 0), head=(14, 64, 0), foot_r=(3.4, 0, 5.0, -20, 38), foot_l=(-2.8, 0, -7.0, 0, 6),
          reach_r=(12.6, 21.6, -9.6), reach_l=(1.6, 20.4, -8.4), reachw_r=1, reachw_l=1, elbow_r=10, elbow_l=30, ease='out_expo')
    c.hold(3.0, 5.6, dict(reach_r=(.8, .2, .8), chest=(0, -3, 0)))
    # 左手を右腰へ巻き込み、踏み替えて払う
    c.key(8.4, STANCE, hips=(-5, -38, 0), hips_pos=(.4, -3.6, -1.6), torso=(-8, -18, 0), chest=(-8, -34, 0), head=(16, 78, 0), foot_r=(3.4, 0, 3.0, 0, 30), foot_l=(-3.0, 0, -5.4, 0, 6),
          reach_r=(8.6, 15.4, -1.0), reach_l=(5.8, 20.4, -6.4), reachw_r=1, reachw_l=1, elbow_r=14, elbow_l=40, ease='inout_quad')
    c.key(9.9, STANCE, hips=(-8, 34, 0), hips_pos=(-.4, -4.6, -3.4), torso=(-7, 16, 0), chest=(-7, 34, 0), head=(16, -72, 0), foot_r=(3.4, 0, 5.4, -30, 26), foot_l=(-3.2, 0, -8.0, 0, 16),
          reach_r=(7.0, 14.6, .8), reach_l=(-12.6, 21.8, -9.6), reachw_r=1, reachw_l=1, elbow_r=18, elbow_l=10, ease='out_expo')
    c.hold(9.9, 13, dict(reach_l=(-.8, .3, .9), chest=(0, 3, 0)))
    c.key(20, STANCE, reach_r=(5, 17, -5), reach_l=(-5, 17, -6), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.ev([2.0, 'sound:taijutsu.whoosh_light'], [8.9, 'sound:taijutsu.whoosh_light'])
    c.view('r', [(0, (.6, -3.8, -11.6), (7.4, -9.6, -5.2), 60), (1.6, (-3.0, -3.8, -11.4), (5.4, -8.8, -6.4), 84, 'out_quad'), (2.9, (6.6, -3.0, -13.0), (10.8, -9.4, -5.0), 84, 'out_expo'), (5.6, (7.8, -3.5, -12.4), (11.6, -10, -4.6), 86, 'out_sine'), (9, (9.6, -8.6, -9), (13, -16, -2.4), 60, 'inout_sine'), (18, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-2.4, -5.8, -10.4), (-9, -12, -4.8), 50), (3, (-4.6, -7.6, -9.2), (-10.4, -14, -3.6), 50, 'inout_sine'), (8.4, (3.0, -3.8, -11.4), (-5.4, -8.8, -6.4), 84, 'inout_quad'), (9.8, (-6.6, -3.0, -13.0), (-10.8, -9.4, -5.0), 84, 'out_expo'), (13, (-7.8, -3.5, -12.4), (-11.6, -10, -4.6), 86, 'out_sine'), (19, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.7, 0, 1.0, .5, 'out_quad'], [3.0, -.4, -1.8, -.9, 'out_expo'], [8.4, 0, -1.0, -.5, 'inout_sine'], [9.9, -.4, 1.8, .9, 'out_expo'], [19, 0, 0, 0, 'inout_sine']])
    return c


def rairyuu_zanshin():
    """龍を放ち終えた残心。低く構えた腰から立ち上がり、右手に残った雷を斜め下へ払い捨てて、焼き跡を見据える。"""
    c = cast('rairyuu_zanshin', 34, fade=(3, 8))
    c.key(0, STANCE, hips=(-4, 8, 0), hips_pos=(0, -3.6, -.8), torso=(8, 4, 0), chest=(10, 8, 0), head=(-6, -16, 0), foot_r=(3.6, 0, 5.0, 0, 28), foot_l=(-3.2, 0, -5.0, 0, 8),
          reach_r=(2.4, 17.4, -8.4), reach_l=(-2.4, 17.0, -8.0), reachw_r=1, reachw_l=1, elbow_r=30, elbow_l=26)
    # 拳を左の肩まで巻き込む
    c.key(7, STANCE, hips=(-3, 22, 0), hips_pos=(-.3, -2.8, .3), torso=(-3, 10, 0), chest=(-4, 22, 0), head=(8, -48, 0), foot_r=(3.6, 0, 5.0, 0, 30), foot_l=(-3.2, 0, -4.6, 0, 8),
          reach_r=(-5.4, 22.4, -6.8), reach_l=(-4.2, 15.0, -5.0), reachw_r=1, reachw_l=1, elbow_r=44, elbow_l=14, ease='inout_quad')
    # 斜め下へ、一息に払う
    c.key(9.4, STANCE, hips=(-5, -20, 0), hips_pos=(.4, -3.2, -1.0), torso=(-2, -10, 0), chest=(-2, -22, 0), head=(6, 46, 0), foot_r=(3.6, 0, 5.2, 0, 34), foot_l=(-3.0, 0, -5.4, 0, 6),
          reach_r=(11.8, 13.0, -4.6), reach_l=(-4.6, 14.8, -4.4), reachw_r=1, reachw_l=1, elbow_r=6, elbow_l=14, ease='out_expo')
    c.hold(9.4, 20, dict(reach_r=(-.6, -.5, .6), chest=(-2, 3, 0), hips_pos=(0, .6, .2)))
    c.key(34, STANCE, reach_r=(6, 14, -3), reach_l=(-6, 14, -3), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.ev([8.6, 'sound:taijutsu.whoosh_light'])
    c.view('r', [(0, (4.6, -7.6, -10.4), (8.6, -13, -4), 70), (6, (-3.4, -4.6, -11.2), (4.8, -9.4, -6), 84, 'inout_quad'), (9.2, (8.8, -7.4, -11.6), (12.4, -12.4, -4.4), 78, 'out_expo'), (18, (9.4, -8.4, -10.6), (13, -14, -3.6), 72, 'out_sine'), (32, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-4.6, -7.6, -10.4), (-8.6, -13, -4), 70), (12, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [6, 0, 1.0, .4, 'inout_sine'], [9.2, .6, -1.4, -.8, 'out_expo'], [30, 0, 0, 0, 'inout_sine']])
    return c


ALL = [raishin_throw, rairyuu_zanshin]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
