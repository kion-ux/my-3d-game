"""氷遁だけの動き"""
from ..anim import Clip
from .poses import *


def cast(name, L, loop='once', **kw):
    kw.setdefault('mask', 'full')
    kw.setdefault('fade', (3, 6))
    return Clip('player/' + name, L, loop, **kw)


CALM = dict(hips=(0, 0, 0), hips_pos=(0, -.4, 0), torso=(0, 0, 0), chest=(-2, 0, 0), look=(-2, 0, 0), foot_r=(2.2, 0, .3, 0, 8), foot_l=(-2.2, 0, -.3, 0, 8), knee_r=4, knee_l=4,
            aim_r=(.14, -1, -.10), forearm_r=(14, 0, 0), elbow_r=0, aim_l=(-.14, -1, -.10), forearm_l=(14, 0, 0), elbow_l=0, root=(0, 0, 0), arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0))
INORI = dict(CALM, hips=(-2, 0, 0), hips_pos=(0, -1.2, 0), torso=(-4, 0, 0), chest=(-6, 0, 0), look=(-14, 0, 0), foot_r=(2.6, 0, 1.0, 0, 14), foot_l=(-2.4, 0, -1.0, 0, 8), aim_r=(-.46, -.10, -1), forearm_r=(66, 0, 0), elbow_r=26, aim_l=(.46, -.10, -1), forearm_l=(66, 0, 0), elbow_l=26)
LOW_R, LOW_L = ((3.0, -8.6, -11.6), (9.4, -13.6, -4.8), 0), ((-3.0, -8.6, -11.6), (-9.4, -13.6, -4.8), 0)


def hakugin_inori():
    """合掌のまま、音の消えた世界に立つ。息だけが動く"""
    c = cast('hakugin_inori', 76, fade=(5, 5))
    c.key(0, INORI)
    for t, k in ((14, 1), (30, 0), (46, 1), (62, 0)):
        c.set(t, 'inout_sine', chest=(-6 + 3.4 * k, 0, 0), hips_pos=(0, -1.2 + .5 * k, 0), look=(-14 + 5 * k + t * .16, 0, 0))
    c.key(76, INORI, look=(-2, 0, 0), ease='inout_sine')
    c.view('r', [(0, *LOW_R), (24, (3.0, -9.2, -11.4), (9.4, -14.2, -4.6), 0, 'inout_sine'), (76, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *LOW_L), (24, (-3.0, -9.2, -11.4), (-9.4, -14.2, -4.6), 0, 'inout_sine'), (76, *FP_OFF_L, 'inout_sine')])
    return c


def hakugin_ayumi():
    """手をほどき、二歩だけ静かに進み、くるりと背を向ける。向き終えた 38 で、踵が鳴る（拍子木）。背のまま残心し、終わりに前へ直る"""
    c = cast('hakugin_ayumi', 122, fade=(4, 8))
    c.key(0, INORI, look=(-2, 0, 0), root_pos=(0, 0, 0))
    down = dict(CALM, aim_r=(.10, -1, -.22), aim_l=(-.10, -1, -.22))
    # 一歩目（右）
    c.key(5, down, hips_pos=(.5, -1.0, 0), root_pos=(0, 0, -3.0), hips=(-3, -4, 0), foot_r=(2.0, 2.6, -4.0, -14, 6), foot_l=(-2.2, 0, -.3, 0, 8), aim_l=(-.12, -1, -.42), aim_r=(.12, -1, .06), ease='inout_sine')
    c.key(10, down, hips_pos=(.6, -1.3, 0), root_pos=(0, 0, -8.0), hips=(-2, -7, 0), foot_r=(2.0, 0, -12.4, 14, 6), foot_l=(-2.2, 0, .2, -10, 8), aim_l=(-.12, -1, -.50), aim_r=(.12, -1, .20), ease='inout_sine')
    # 二歩目（左）
    c.key(15.5, down, hips_pos=(-.2, -.8, 0), root_pos=(0, 0, -14.6), hips=(-3, 3, 0), foot_r=(2.0, 0, -13.2, 0, 6), foot_l=(-2.0, 2.8, -15.0, -16, 6), aim_l=(-.12, -1, -.05), aim_r=(.12, -1, -.24), ease='inout_sine')
    c.key(21, down, hips_pos=(-.5, -1.2, 0), root_pos=(0, 0, -21.0), hips=(-2, 7, 0), foot_r=(2.0, 0, -13.4, -10, 6), foot_l=(-2.0, 0, -25.4, 14, 6), aim_l=(-.12, -1, .18), aim_r=(.12, -1, -.46), ease='inout_sine')
    c.key(26, down, hips_pos=(0, -.7, 0), root_pos=(0, 0, -24.8), hips=(-1, 2, 0), foot_r=(2.2, 0, -23.6, 0, 8), foot_l=(-2.0, 0, -26.0, 0, 6), look=(-6, 0, 0), ease='inout_sine')
    # 背を向ける: 顔が残り、肩、腰の順に回る
    c.key(30.5, down, root=(0, 34, 0), hips_pos=(0, -1.9, 0), root_pos=(0, 0, -24.8), hips=(-2, 10, 0), chest=(-4, 22, 0), foot_r=(2.0, 0, -23.4, -8, 60), foot_l=(-2.2, 0, -26.2, 0, 40), knee_r=10, knee_l=10, aim_r=(.30, -1, -.20), aim_l=(-.30, -1, -.10), ease='inout_quad')
    back = dict(CALM, root=(0, 180, 0), hips_pos=(0, -.6, 0), root_pos=(0, 0, -24.8), lookw=0, look=(0, 180, 0), head=(-6, 0, 0), foot_r=(-2.2, 0, -25.2, 0, 172), foot_l=(2.2, 0, -24.4, 0, -172), aim_r=(-.12, -1, .06), aim_l=(.12, -1, .06))
    c.key(38, back, hips_pos=(0, -2.2, 0), chest=(-8, 0, 0), knee_r=12, knee_l=12, ease='out_cubic')
    c.key(42, back, head=(4, 0, 0), ease='out_sine')
    c.key(60, back, chest=(2, 0, 0), head=(8, 0, 0), hips_pos=(0, -.3, 0), root_pos=(0, 0, -24.8), ease='inout_sine')
    # 砕けた風を背で受ける
    c.key(66, back, chest=(-9, 4, 0), hips_pos=(0, -1.8, 0), root_pos=(0, 0, -23.8), aim_r=(-.30, -1, -.34), aim_l=(.30, -1, -.30), knee_r=8, knee_l=8, ease='out_quad')
    c.key(84, back, chest=(1, 0, 0), head=(12, 0, 0), ease='inout_sine')
    c.key(108, back, chest=(-1, 0, 0), head=(6, 14, 0), ease='inout_sine')
    c.key(122, CALM, hips_pos=(0, -.4, 0), root_pos=(0, 0, -24.8), foot_r=(2.2, 0, -24.4, 0, 8), foot_l=(-2.2, 0, -25.2, 0, 8), lookw=1, ease='inout_sine')
    c.ev([9.6, 'fx:core/step_dust@root'], [20.8, 'fx:core/step_dust@root'])
    c.view('r', [(0, *FP_OFF_R), (122, *FP_OFF_R)])
    c.view('l', [(0, *FP_OFF_L), (122, *FP_OFF_L)])
    c.cam(rot=[[0, 0, 0, 0], [5, .5, 0, .5, 'inout_sine'], [10, -.5, 0, .3, 'inout_sine'], [15.5, .5, 0, -.5, 'inout_sine'], [21, -.5, 0, -.3, 'inout_sine'], [26, 0, 0, 0, 'inout_sine'], [122, 0, 0, 0]])
    return c


ALL = [hakugin_inori, hakugin_ayumi]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
