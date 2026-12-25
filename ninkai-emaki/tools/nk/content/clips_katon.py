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


def suzaku_miokuri():
    """天を指したまま、頭上を渡る朱雀を見送る。cast_sky の決めから引き継ぎ、cast_sweep_down へ渡す。"""
    c = cast('suzaku_miokuri', 30, fade=(3, 4))
    P = dict(STAND, hips=(-3, -16, 0), hips_pos=(0, -1.0, .2), torso=(5, -4, 0), chest=(9, -8, 0), head=(30, 22, 0), foot_r=(3.8, 0, 2.6, -14, 20), foot_l=(-3.4, 0, -2.4, 4, 12),
             arm_r=(170, 0, -12), forearm_r=(2, 0, 0), arm_l=(-22, 0, -30), forearm_l=(20, 0, 0))
    c.key(0, P)
    c.key(12, P, head=(42, 8, 0), chest=(12, -4, 0), arm_r=(176, 0, -14), hips_pos=(0, -1.3, .5), ease='inout_sine')
    c.key(22, P, head=(12, 6, 0), chest=(4, -6, 0), arm_r=(162, 0, -12), hips_pos=(0, -1.2, -.2), ease='inout_sine')
    c.key(30, P, head=(6, 8, 0), chest=(0, -8, 0), arm_r=(168, 0, -14), hips=(-5, -20, 0), hips_pos=(0, -1.8, -.6), ease='inout_sine')
    # 一人称: 腕は右下の端へ退き、空をあける
    c.view('r', [(0, (9.5, -4.0, -11), (13, -12, -5), 40), (5, (11.0, -9.5, -9), (14, -16, -3), 40, 'inout_sine'), (24, (11.0, -9.2, -9), (14, -16, -3), 40, 'inout_sine'), (30, (9.6, -5.0, -10.5), (13, -13, -4), 40, 'in_quad')])
    c.view('l', [(0, *FP_OFF_L), (30, *FP_OFF_L)])
    return c


def insei_yobu():
    """天を突いた右手に左手を添え、両手で空の重みを受け止める。星が迫るほど膝が沈み、腕が震える。cast_sky の決めから引き継ぐ。"""
    c = cast('insei_yobu', 78, fade=(4, 5))
    P = dict(STAND, hips=(-2, -14, 0), hips_pos=(0, -1.0, .2), torso=(4, -4, 0), chest=(8, -6, 0), head=(32, 16, 0), foot_r=(4.2, 0, 2.8, -16, 22), foot_l=(-3.8, 0, -2.6, 6, 14))
    c.key(0, P, arm_r=(172, 0, -10), forearm_r=(2, 0, 0), arm_l=(-14, 0, -26), forearm_l=(22, 0, 0))
    c.key(9, P, hips=(2, -8, 0), chest=(12, -2, 0), head=(40, 8, 0), arm_r=(166, 0, -14), forearm_r=(10, 0, 0), arm_l=(166, 0, 14), forearm_l=(10, 0, 0), hips_pos=(0, -.4, .4), ease='out_cubic')
    c.key(26, P, hips=(0, -6, 0), chest=(10, -2, 0), head=(38, 6, 0), arm_r=(160, 0, -18), forearm_r=(18, 0, 0), arm_l=(160, 0, 18), forearm_l=(18, 0, 0), hips_pos=(0, -1.6, .2), ease='inout_sine')
    # 重みで沈む
    c.key(48, P, hips=(-4, -4, 0), torso=(2, 0, 0), chest=(7, 0, 0), head=(36, 2, 0), arm_r=(152, 0, -24), forearm_r=(34, 0, 0), arm_l=(152, 0, 24), forearm_l=(34, 0, 0), hips_pos=(0, -3.2, 0), ease='inout_sine')
    for i, t in enumerate((54, 57, 60, 63, 66, 69, 72, 75)):
        k = 1 if i % 2 else -1
        c.key(t, P, hips=(-5, -4 + k * .8, 0), torso=(1, 0, k * .8), chest=(6 + k, k, 0), head=(35 - k * 1.5, 2, 0), arm_r=(149 + 2 * k, 0, -26), forearm_r=(40 - 3 * k, 0, 0), arm_l=(149 - 2 * k, 0, 26), forearm_l=(40 + 3 * k, 0, 0), hips_pos=(0, -3.6 - .1 * i, 0), ease='inout_sine')
    c.key(78, P, hips=(-5, -4, 0), torso=(1, 0, 0), chest=(6, 0, 0), head=(35, 2, 0), arm_r=(150, 0, -25), forearm_r=(38, 0, 0), arm_l=(150, 0, 25), forearm_l=(38, 0, 0), hips_pos=(0, -4.2, 0), ease='inout_sine')
    # 一人称: 両腕は左右の縁から上へ。空と的をあける
    for q, g in (('r', 1), ('l', -1)):
        c.view(q, [(0, (9.5 * g, -4.0, -11), (13 * g, -12, -5), 40), (9, (11.6 * g, 1.6, -11), (15.5 * g, -8, -5), 60, 'out_cubic'), (30, (11.8 * g, -.6, -11), (16 * g, -10, -5), 60, 'inout_sine'), (54, (11.4 * g, -2.4, -10.6), (16 * g, -11, -5), 64, 'inout_sine'),
                   *[(t, ((11.4 + .12 * (-1) ** i) * g, -2.6 + .16 * (-1) ** i, -10.6), (16 * g, -11.2, -5), 64, 'inout_sine') for i, t in enumerate((58, 62, 66, 70, 74))], (78, (11.4 * g, -2.4, -10.6), (16 * g, -11, -5), 64, 'inout_sine')])
    return c


def insei_otoshi():
    """掴んだ天を引きずり下ろす。伸び上がり(6)、8から落とし、14で拳と片膝が地を打つ。灰の中でゆっくり立ち上がる(46〜62)。"""
    c = cast('insei_otoshi', 72, fade=(2, 8))
    P = dict(STAND, foot_r=(4.2, 0, 2.8, -16, 22), foot_l=(-3.8, 0, -2.6, 6, 14))
    c.key(0, P, hips=(-5, -4, 0), chest=(6, 0, 0), head=(35, 2, 0), arm_r=(150, 0, -25), forearm_r=(38, 0, 0), arm_l=(150, 0, 25), forearm_l=(38, 0, 0), hips_pos=(0, -4.0, 0))
    c.key(6, P, hips=(6, -10, 0), torso=(8, -4, 0), chest=(16, -6, 0), head=(40, 8, 0), arm_r=(184, 0, -6), forearm_r=(4, 0, 0), arm_l=(184, 0, 6), forearm_l=(4, 0, 0), hips_pos=(0, .1, .8), ease='out_cubic')
    c.key(8.5, P, hips=(7, -11, 0), torso=(9, -4, 0), chest=(18, -6, 0), head=(38, 8, 0), arm_r=(188, 0, -5), forearm_r=(10, 0, 0), arm_l=(188, 0, 5), forearm_l=(10, 0, 0), hips_pos=(0, .2, 1.0), ease='inout_sine')
    D = dict(STAND, hips=(-13, 14, 0), torso=(-12, 6, 0), chest=(-12, 8, 0), head=(22, -10, 0), hips_pos=(0, -6.6, -1.2), foot_r=(3.6, 0, 5.4, -10, 40), foot_l=(-3.8, 0, -4.8, 8, 0),
             arm_r=(38, 0, 6), forearm_r=(4, 0, 0), arm_l=(20, 0, -40), forearm_l=(30, 0, 0))
    c.key(14, D, ease='in_cubic')
    c.key(16, D, hips_pos=(0, -7.2, -1.3), chest=(-17, 8, 0), head=(16, -10, 0), ease='out_cubic')
    c.key(22, D, chest=(-13, 8, 0), head=(24, -10, 0), ease='inout_sine')
    c.key(46, D, chest=(-10, 8, 0), head=(28, -8, 0), hips_pos=(0, -6.5, -1.2), ease='inout_sine')
    # 残心: 灰の中で立つ
    c.key(62, STAND, hips=(0, -20, 0), hips_pos=(0, -.8, 0), torso=(0, -4, 0), chest=(2, -8, 0), head=(6, 22, 0), foot_r=(3.4, 0, 1.8, -18, 16), foot_l=(-3.2, 0, -1.8, -6, 10), arm_r=(-6, 0, 10), forearm_r=(10, 0, 0), arm_l=(-4, 0, -10), forearm_l=(10, 0, 0), ease='inout_sine')
    c.key(72, STAND, hips=(0, -16, 0), hips_pos=(0, -.6, 0), chest=(2, -6, 0), head=(4, 16, 0), foot_r=(3.2, 0, 1.6, -14, 14), foot_l=(-3.0, 0, -1.6, -4, 10), arm_r=(-4, 0, 9), forearm_r=(10, 0, 0), arm_l=(-3, 0, -9), forearm_l=(10, 0, 0), ease='inout_sine')
    for q, g in (('r', 1), ('l', -1)):
        c.view(q, [(0, (11.4 * g, -2.4, -10.6), (16 * g, -11, -5), 64), (6, (9.6 * g, 4.4, -11.4), (14 * g, -5, -6), 66, 'out_cubic'), (8.5, (9.4 * g, 5.0, -11.4), (14 * g, -4.4, -6), 66, 'inout_sine'),
                   (13, (7.4 * g, -8.6, -12), (12.5 * g, -15, -5), 80, 'in_cubic'), (16, (7.6 * g, -9.4, -11.5), (12.5 * g, -16, -5), 80, 'out_cubic'), (40, (8.2 * g, -9.8, -11), (12.5 * g, -17, -4), 70, 'inout_sine'), (58, *(FP_OFF_R if g > 0 else FP_OFF_L), 'inout_sine')])
    return c


ALL = [enryu_zanshin, suzaku_miokuri, insei_yobu, insei_otoshi]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
