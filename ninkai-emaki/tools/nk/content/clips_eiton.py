"""影遁だけの動き"""
from ..anim import Clip
from .poses import *


def emaki_musubu():
    """巻き戻ってきた絵巻を胸の前で受け(3)、紐をひと回しして(9)、斜めにきゅっと引き結ぶ(13)。"""
    c = Clip('player/emaki_musubu', 28, 'once', mask='auto', fade=(2, 6))
    P = dict(STAND, foot_r=(3.4, 0, 1.8, -10, 18), foot_l=(-3.2, 0, -1.8, 4, 8))
    c.key(0, P, hips_pos=(0, -1.0, 0), chest=(6, 0, 0), head=(2, 0, 0), reach_r=(6.4, 15.0, -8.6), reach_l=(-6.4, 15.0, -8.6), reachw_r=1, reachw_l=1)
    c.key(3, P, hips_pos=(0, -2.2, .8), chest=(-8, 0, 0), head=(-16, 0, 0), reach_r=(3.0, 15.6, -7.4), reach_l=(-3.0, 15.6, -7.4), reachw_r=1, reachw_l=1, elbow_r=16, elbow_l=16, ease='out_back')
    c.key(6, P, hips_pos=(0, -1.8, .4), chest=(-7, 5, 0), head=(-19, 0, 0), reach_r=(.6, 19.4, -8.2), reach_l=(-3.0, 15.2, -7.4), reachw_r=1, reachw_l=1, elbow_r=30, elbow_l=16, ease='inout_sine')
    c.key(8, P, hips_pos=(0, -1.8, .4), chest=(-9, 6, 0), head=(-21, 2, 0), reach_r=(-.8, 15.6, -10.2), reach_l=(-3.0, 15.0, -7.4), reachw_r=1, reachw_l=1, elbow_r=22, elbow_l=16, ease='linear')
    c.key(10.5, P, hips_pos=(0, -2.2, .4), chest=(-10, -4, 0), head=(-21, 0, 0), reach_r=(1.2, 13.4, -7.2), reach_l=(-1.6, 14.6, -7.6), reachw_r=1, reachw_l=1, elbow_r=12, elbow_l=12, ease='out_sine')
    c.key(13, P, hips_pos=(0, -.9, 0), chest=(8, -10, -3), head=(-6, 4, 2), reach_r=(8.2, 20.6, -6.4), reach_l=(-6.6, 12.4, -7.2), reachw_r=1, reachw_l=1, elbow_r=34, elbow_l=8, ease='out_expo')
    c.key(18, P, hips_pos=(0, -1.1, 0), chest=(6, -8, -2), head=(3, 5, 0), reach_r=(8.0, 20.0, -6.4), reach_l=(-6.4, 12.4, -7.0), reachw_r=1, reachw_l=1, elbow_r=34, elbow_l=8, ease='inout_sine')
    c.key(28, STAND, reach_r=(5, 12, -1), reach_l=(-5, 12, -1), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.view('r', [(0, (7.4, -4.4, -11), (11.6, -11.4, -4), 40), (3, (3.6, -7.6, -11.8), (9.8, -13.2, -4.6), 60, 'out_cubic'), (6, (2.6, -5.2, -12.2), (9.4, -11.4, -5), 60, 'inout_sine'), (8, (.8, -8.2, -12.6), (8.6, -13, -5.4), 60), (10.5, (2.6, -8.8, -11.6), (9.4, -14, -4.6), 60, 'out_sine'),
                 (13, (9.0, -1.0, -11.6), (12.8, -8.6, -4), 40, 'out_expo'), (18, (8.8, -1.6, -11.6), (12.6, -9.2, -4), 40, 'inout_sine'), (27, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-7.4, -4.4, -11), (-11.6, -11.4, -4), 40), (3, (-3.6, -7.6, -11.8), (-9.8, -13.2, -4.6), 60, 'out_cubic'), (10.5, (-2.8, -8.4, -11.8), (-9.6, -13.8, -4.6), 60, 'inout_sine'),
                 (13, (-7.6, -8.4, -11.4), (-12.4, -13.6, -4), 40, 'out_expo'), (18, (-7.4, -8.6, -11.4), (-12.2, -13.8, -4), 40, 'inout_sine'), (27, *FP_OFF_L, 'inout_sine')])
    return c


ALL = [emaki_musubu]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
