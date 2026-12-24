"""火遁だけの動き"""
from ..anim import Clip
from .poses import *


def cast(name, L, loop='once', **kw):
    kw.setdefault('mask', 'auto')
    kw.setdefault('fade', (1, 4))
    return Clip('player/' + name, L, loop, **kw)


def enryu_zanshin():
    """龍が噛み砕くのを肩越しに見やり、背を向けて腕を組む。"""
    c = cast('enryu_zanshin', 44, fade=(3, 7))
    c.key(0, STAND, hips=(-2, -10, 0), hips_pos=(0, -1.6, .4), chest=(4, -8, 0), head=(-2, 14, 0), reach_r=(5.4, 18, -6.4), reach_l=(-5.4, 18, -6.4), reachw_r=1, reachw_l=1, foot_r=(3.6, 0, 1.6, 0, 20), foot_l=(-3.6, 0, -1.4, 0, 12))
    c.key(7, STAND, hips=(0, -58, 0), hips_pos=(0, -1.2, .4), torso=(2, -8, 0), chest=(5, -14, 0), head=(4, 66, 0), foot_r=(3.0, 0, 2.6, -48, 14), foot_l=(-2.6, 0, -2.4, -52, 10),
          reach_r=(-1.8, 17.8, -5.4), reach_l=(1.8, 16.2, -5.8), reachw_r=1, reachw_l=1, elbow_r=14, elbow_l=14, ease='inout_sine')
    c.key(10, STAND, hips=(0, -62, 0), hips_pos=(0, -.8, .6), torso=(3, -8, 0), chest=(8, -16, 0), head=(2, 70, 0), foot_r=(3.0, 0, 2.6, -48, 14), foot_l=(-2.6, 0, -2.4, -52, 10),
          reach_r=(-3.4, 18.2, -4.6), reach_l=(3.4, 16.8, -5.2), reachw_r=1, reachw_l=1, elbow_r=22, elbow_l=22, ease='out_cubic')
    c.hold(10, 30, dict(chest=(-2, 0, 0), head=(3, -6, 0), hips_pos=(0, -.3, 0)))
    c.key(44, STAND, reach_r=(5, 13, -2), reach_l=(-5, 13, -2), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    # 一人称: 組んだ腕が下の縁にわずかに見える
    c.view('r', [(0, (5.6, -7.0, -9.5), (10, -14, -3), 40), (9, (-1.6, -8.4, -9.6), (9, -10.6, -5.4), 60, 'out_cubic'), (30, (-1.6, -8.7, -9.6), (9, -10.9, -5.4), 60, 'out_sine'), (43, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-5.6, -7.0, -9.5), (-10, -14, -3), 40), (9, (1.6, -9.2, -8.8), (-9, -11.4, -4.8), 60, 'out_cubic'), (30, (1.6, -9.5, -8.8), (-9, -11.7, -4.8), 60, 'out_sine'), (43, *FP_OFF_L, 'inout_sine')])
    return c


ALL = [enryu_zanshin]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
