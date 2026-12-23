"""水遁だけの動き。"""
from ..anim import Clip
from .poses import *


def naminori():
    """波乗り: 左足を前に半身で深く沈み、前の手で行き先を指し、後ろの手で釣り合いを取る。波のうねりで膝が吸う。"""
    c = Clip('player/naminori', 32, 'loop', mask='full', fade=(4, 5), air=True)
    a = dict(STANCE, aimw_r=1, aimw_l=1, elbow_r=0, elbow_l=0, hips=(-10, 58, 0), hips_pos=(0, -5.0, .4), torso=(-6, -10, 0), chest=(-8, -16, -6), look=(-2, 0, 0),
             foot_r=(1.2, 0, 6.4, 0, 74), foot_l=(-.8, 0, -6.2, 0, 52), knee_r=16, knee_l=8, aim_l=(-.30, -.16, -1), forearm_l=(16, 0, 0), aim_r=(.55, .16, .86), forearm_r=(34, 0, 0))
    c.key(0, a)
    c.key(8, a, hips_pos=(.3, -6.2, .2), hips=(-13, 60, 2), chest=(-11, -18, -9), aim_l=(-.34, -.26, -1), aim_r=(.55, .32, .86), ease='inout_sine')
    c.key(16, a, hips_pos=(0, -4.4, .5), chest=(-7, -15, -3), aim_l=(-.26, -.08, -1), aim_r=(.60, .06, .84), ease='inout_sine')
    c.key(24, a, hips_pos=(-.3, -5.8, .2), hips=(-11, 56, -2), chest=(-9, -17, -8), aim_l=(-.30, -.20, -1), aim_r=(.52, .26, .88), ease='inout_sine')
    c.key(32, a, ease='inout_sine')
    # 一人称では手を両脇の下に置き、行く手を空ける
    c.view('r', [(0, (8.8, -6.6, -10.6), (12.4, -13.4, -3), 70), (16, (9.2, -5.8, -10.4), (12.8, -12.8, -3), 78, 'inout_sine'), (32, (8.8, -6.6, -10.6), (12.4, -13.4, -3), 70, 'inout_sine')])
    c.view('l', [(0, (-8.8, -6.0, -11.0), (-12.4, -13.0, -3), 70), (16, (-9.0, -6.8, -10.8), (-12.6, -13.6, -3), 62, 'inout_sine'), (32, (-8.8, -6.0, -11.0), (-12.4, -13.0, -3), 70, 'inout_sine')])
    return c


ALL = [naminori]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
