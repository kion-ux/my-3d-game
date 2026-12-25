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


def daikaishou_shime():
    """大海嘯の締め: 吐き切った口を袖で払い、払った腕を海へ流して見得を切る。"""
    c = Clip('player/daikaishou_shime', 40, 'once', mask='full', fade=(2, 6))
    c.key(0, STANCE, hips=(-10, 0, 0), hips_pos=(0, -3.8, -1.2), torso=(-10, 0, 0), chest=(-14, 0, 0), head=(30, 0, 0), reach_r=(6.4, 21.6, -7.6), reach_l=(-6.4, 21.6, -7.6), reachw_r=1, reachw_l=1, elbow_r=10, elbow_l=10, foot_r=(4.4, 0, 3.6, 0, 26), foot_l=(-4.2, 0, -4.4, 0, 12))
    c.key(6, STANCE, hips=(0, 16, 0), hips_pos=(0, -2.6, .6), torso=(2, 8, 0), chest=(4, 18, 0), head=(8, -14, 0), reach_r=(-1.6, 24.0, -6.6), reach_l=(-6.0, 15.0, -2.0), reachw_r=1, reachw_l=1, elbow_r=34, elbow_l=0, foot_r=(4.4, 0, 3.0, 0, 26), foot_l=(-4.2, 0, -3.6, 0, 12), ease='inout_sine')
    out = dict(STANCE, hips=(-2, -24, 0), hips_pos=(0, -3.0, 0), torso=(-2, -10, 0), chest=(2, -26, 0), head=(6, 52, 0), reach_r=(12.0, 14.6, 1.4), reach_l=(-5.4, 14.6, -1.8), reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0, foot_r=(4.6, 0, 3.2, 0, 34), foot_l=(-4.2, 0, -3.8, 0, 10))
    c.key(10, out, ease='out_expo')
    c.hold(10, 30, dict(chest=(-1.5, 3, 0), head=(-2, -4, 0), hips_pos=(0, .5, 0), reach_r=(.3, -.8, .4)))
    c.key(40, STANCE, reach_r=(5, 14, -3), reach_l=(-5, 15, -4), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    # 一人称: 袖が下の縁を横切り、右へ流れる
    c.view('r', [(0, (7.9, -5.0, -10.4), (12.8, -12, -3.4), 38), (6, (0.5, -5.6, -9.6), (9.5, -10.5, -4.4), 62, 'inout_sine'), (10, (11.0, -6.0, -10.0), (13.5, -13, -3.0), 30, 'out_expo'), (30, (11.4, -6.6, -9.6), (13.8, -13.4, -3.0), 32, 'out_sine'), (40, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-7.9, -5.0, -10.4), (-12.8, -12, -3.4), 38), (10, *FP_OFF_L, 'inout_sine'), (40, *FP_OFF_L)])
    return c


def kaiou_shiki():
    """海皇の指揮: 水柱の上で両腕を大きく広げ、跳ぶ皇を仰ぎ、右手を振り下ろして群れを放つ。"""
    c = Clip('player/kaiou_shiki', 50, 'once', mask='full', fade=(3, 7), air=True)
    a = dict(STAND, hips=(2, -8, 0), hips_pos=(0, -.8, .3), torso=(4, 0, 0), chest=(8, 0, 0), head=(16, 6, 0), foot_r=(3.8, 0, 2.2, 0, 22), foot_l=(-3.6, 0, -1.8, 0, 14))
    c.key(0, a, hips_pos=(0, -3.2, .3), torso=(-6, 0, 0), chest=(-8, 0, 0), head=(4, 0, 0), arm_r=(54, 0, -8), forearm_r=(70, 0, 0), arm_l=(54, 0, 8), forearm_l=(70, 0, 0))
    c.key(6, a, arm_r=(24, 0, 78), forearm_r=(12, 0, 0), arm_l=(24, 0, -78), forearm_l=(12, 0, 0), ease='out_cubic')
    c.key(24, a, chest=(12, 0, 0), head=(26, 4, 0), hips_pos=(0, -1.2, .6), arm_r=(34, 0, 92), forearm_r=(8, 0, 0), arm_l=(34, 0, -92), forearm_l=(8, 0, 0), ease='inout_sine')
    c.key(29, a, chest=(12, -16, 0), hips=(2, -22, 0), head=(12, 24, 0), hips_pos=(0, -1.0, .8), arm_r=(178, 0, 14), forearm_r=(26, 0, 0), arm_l=(-10, 0, -34), forearm_l=(28, 0, 0), ease='inout_sine')
    out = dict(a, chest=(-14, 14, 0), torso=(-6, 6, 0), hips=(-6, 10, 0), head=(18, -12, 0), hips_pos=(0, -3.2, -1.0), arm_r=(72, 0, 2), forearm_r=(2, 0, 0), arm_l=(-34, 0, -40), forearm_l=(24, 0, 0))
    c.key(32, out, ease='out_expo')
    c.hold(32, 42, dict(chest=(2, 0, 0), arm_r=(-3, 0, 0), hips_pos=(0, .4, 0)))
    c.key(50, a, chest=(0, -6, 0), head=(4, 8, 0), arm_r=(6, 0, 12), forearm_r=(26, 0, 0), arm_l=(6, 0, -12), forearm_l=(26, 0, 0), ease='inout_sine')
    # 一人称: 両手は画面の両端の下。最後に右手が前を指す
    c.view('r', [(0, (4, -7.5, -9), (10, -13, -3), 30), (6, (12.0, -8.4, -9.6), (14, -15, -2.6), 20, 'out_cubic'), (24, (12.4, -8.0, -9.4), (14, -15, -2.6), 16, 'inout_sine'), (29, (9.8, -3.6, -8.4), (13, -11, -3), 50, 'inout_sine'), (32, (6.2, -5.6, -12.8), (11.5, -11.8, -4), 78, 'out_expo'), (42, (6.4, -6.2, -12.4), (11.6, -12.2, -4), 78, 'out_sine'), (50, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-4, -7.5, -9), (-10, -13, -3), 30), (6, (-12.0, -8.4, -9.6), (-14, -15, -2.6), 20, 'out_cubic'), (24, (-12.4, -8.0, -9.4), (-14, -15, -2.6), 16, 'inout_sine'), (31, *FP_OFF_L, 'inout_sine'), (50, *FP_OFF_L)])
    return c


ALL = [naminori, daikaishou_shime, kaiou_shiki]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
