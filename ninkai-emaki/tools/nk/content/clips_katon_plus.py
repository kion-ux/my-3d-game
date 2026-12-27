"""火遁の追加の術だけの動き"""
from ..anim import Clip
from .poses import *


def cast(name, L, loop='once', **kw):
    kw.setdefault('mask', 'auto')
    kw.setdefault('fade', (2, 5))
    return Clip('player/' + name, L, loop, **kw)


SEAL = dict(reach_r=(.9, 19.5, -7.4), reach_l=(-.9, 19.5, -7.4), reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0)


# ================================================================ 大花火・三尺玉
# 幕開きの柝(き)を打つ者 → 玉を込める花火師 → 空を指揮する者 → 見得を切る役者
HIRAKI = dict(STAND, hips=(0, 0, 0), hips_pos=(0, -1.6, 0), chest=(3, 0, 0), head=(4, 0, 0), foot_r=(4.2, 0, .8, 0, 26), foot_l=(-4.2, 0, -.6, 0, 26), knee_r=10, knee_l=10, reachw_r=1, reachw_l=1)


def jutsu_sanjakudama():
    """柝を二度打って夜を下ろす(4・10)。続けて、地の底の筒を右手一本で引き起こす(14〜24)"""
    c = cast('jutsu_sanjakudama', 31, fade=(1, 5))
    c.key(0, HIRAKI, SEAL, hips_pos=(0, -.8, 0), foot_r=(2.6, 0, .4, 0, 16), foot_l=(-2.6, 0, -.4, 0, 12))
    # 一打目: 胸の前で左右に割り、打つ
    c.key(2.6, HIRAKI, hips_pos=(0, -.7, .3), torso=(4, 0, 0), chest=(9, 0, 0), head=(-2, 0, 0), reach_r=(8.6, 20.6, -6.0), reach_l=(-8.6, 20.6, -6.0), elbow_r=16, elbow_l=16, ease='out_cubic')
    c.key(4, HIRAKI, hips_pos=(0, -2.1, -.3), torso=(-3, 0, 0), chest=(-4, 0, 0), head=(9, 0, 0), reach_r=(1.5, 19.6, -9.6), reach_l=(-1.5, 19.6, -9.6), elbow_r=10, elbow_l=10, ease='in_quad')
    c.key(5.4, HIRAKI, hips_pos=(0, -2.3, -.2), chest=(-3, 0, 0), head=(8, 0, 0), reach_r=(3.0, 19.8, -9.2), reach_l=(-3.0, 19.8, -9.2), elbow_r=14, elbow_l=14, ease='out_cubic')
    # 二打目: 天へ大きく割って、額の高さで打つ
    c.key(8.2, HIRAKI, hips_pos=(0, .0, .3), torso=(6, 0, 0), chest=(14, 0, 0), head=(16, 0, 0), reach_r=(9.6, 27.4, -4.0), reach_l=(-9.6, 27.4, -4.0), elbow_r=24, elbow_l=24, ease='inout_sine')
    c.key(10, HIRAKI, hips_pos=(0, -2.6, -.4), torso=(-2, 0, 0), chest=(-1, 0, 0), head=(20, 0, 0), reach_r=(1.5, 25.4, -8.8), reach_l=(-1.5, 25.4, -8.8), elbow_r=18, elbow_l=18, ease='in_quad')
    c.key(11.6, HIRAKI, hips_pos=(0, -2.9, -.3), chest=(0, 0, 0), head=(19, 0, 0), reach_r=(3.4, 25.8, -8.4), reach_l=(-3.4, 25.8, -8.4), elbow_r=20, elbow_l=20, ease='out_cubic')
    # 沈んで、地の底をつかむ
    D = dict(HIRAKI, hips=(-8, -20, 0), torso=(-6, -8, 0), chest=(-8, -14, 0), foot_r=(4.4, 0, 3.6, 0, 34), foot_l=(-3.6, 0, -4.2, 0, 8))
    c.key(15, D, hips_pos=(0, -5.8, -.6), head=(22, 38, 0), reach_r=(5.0, 9.6, -9.4), reach_l=(-6.4, 14.4, -2.2), elbow_r=4, elbow_l=34, ease='inout_quad')
    # 重い物が上がる: 腰から、背、腕の順
    c.key(18, D, hips=(-4, -18, 0), hips_pos=(0, -4.6, -.4), torso=(-3, -8, 0), chest=(-4, -16, 0), head=(16, 36, 0), reach_r=(6.4, 14.4, -10.4), reach_l=(-6.8, 13.6, -1.0), elbow_r=8, elbow_l=40, ease='inout_sine')
    c.key(24, D, hips=(3, -14, 0), hips_pos=(0, -.8, .4), torso=(6, -6, 0), chest=(10, -14, 0), head=(18, 30, 0), reach_r=(7.8, 32.4, -6.0), reach_l=(-6.6, 13.0, 1.0), elbow_r=2, elbow_l=44, ease='inout_quad')
    c.key(26, D, hips=(2, -14, 0), hips_pos=(0, -1.4, .2), torso=(5, -6, 0), chest=(8, -14, 0), head=(16, 30, 0), reach_r=(7.6, 31.4, -6.4), reach_l=(-6.6, 13.0, 1.0), elbow_r=4, elbow_l=44, ease='out_sine')
    c.hold(26, 31, dict(chest=(-1, 0, 0), reach_r=(0, -.4, 0)))
    c.lag(chest=.4, arm_r=.6, arm_l=.6)
    for q, g in (('r', 1), ('l', -1)):
        k = [(0, (1.6 * g, -3.6, -10.8), (8.0 * g, -10, -4.4), 10), (2.6, (8.8 * g, -4.6, -10.6), (12.4 * g, -11, -4.0), 30, 'out_cubic'), (4, (1.9 * g, -5.0, -11.6), (8.6 * g, -11, -4.6), 24, 'in_quad'), (5.4, (3.4 * g, -5.2, -11.4), (9.4 * g, -11.2, -4.4), 26, 'out_cubic'),
             (8.2, (9.8 * g, -1.0, -10.8), (13.0 * g, -9.4, -4.6), 20, 'inout_sine'), (10, (1.9 * g, -2.8, -11.8), (8.4 * g, -10, -4.8), 14, 'in_quad'), (11.6, (4.0 * g, -3.4, -11.6), (9.8 * g, -10.6, -4.6), 18, 'out_cubic')]
        if g > 0:
            k += [(15, (6.4, -12.0, -11.0), (10.0, -17.0, -4.0), 70, 'inout_quad'), (24, (9.4, -1.6, -11.4), (13.0, -9.6, -5.0), 60, 'inout_quad'), (31, (9.8, -2.6, -11.2), (13.4, -10.4, -5.0), 60, 'out_sine')]
        else:
            k += [(15, *FP_OFF_L, 'inout_quad'), (31, *FP_OFF_L)]
        c.view(q, k)
    c.cam(rot=[[0, 0, 0, 0], [4, .7, 0, 0, 'in_quad'], [6, 0, 0, 0, 'out_cubic'], [10, .9, 0, 0, 'in_quad'], [12.5, 0, 0, 0, 'out_cubic'], [15, 1.4, 0, 0, 'inout_sine'], [23, -1.2, 0, 0, 'inout_sine'], [31, 0, 0, 0, 'inout_sine']])
    return c


def jutsu_sanjakudama_hi():
    """片膝をつき、指先の火を導火線へ移す(5)。火の走る先を目で追い、のぞき込む"""
    c = cast('jutsu_sanjakudama_hi', 30, fade=(2, 3))
    b = dict(STAND, foot_r=(3.4, 0, 5.4, -34, 24), foot_l=(-2.6, 0, -3.4, 0, 6), knee_r=6, knee_l=6, reachw_r=1, reachw_l=1)
    c.key(0, b, hips=(0, -14, 0), hips_pos=(0, -2.0, 0), torso=(3, -6, 0), chest=(4, -12, 0), head=(12, 28, 0), foot_r=(4.0, 0, 3.6, 0, 34), reach_r=(6.4, 27.0, -6.6), reach_l=(-5.8, 14.0, -1.4), elbow_r=14, elbow_l=40)
    c.key(3.2, b, hips=(-16, -18, 0), hips_pos=(0, -7.0, -.4), torso=(-14, -8, 0), chest=(-14, -14, 0), head=(10, 32, 0), reach_r=(6.2, 14.6, -8.4), reach_l=(-4.2, 12.6, -4.6), elbow_r=20, elbow_l=44, ease='inout_quad')
    c.key(5, b, hips=(-20, -22, 0), hips_pos=(0, -8.0, -.8), torso=(-18, -10, 0), chest=(-20, -18, 0), head=(6, 42, 0), reach_r=(4.0, 11.4, -11.0), reach_l=(-4.0, 12.4, -4.8), elbow_r=0, elbow_l=46, ease='out_cubic')
    # 火が走りだす。指を返し、顔を上げて追う
    c.key(9, b, hips=(-15, -14, 0), hips_pos=(0, -7.8, -.4), torso=(-10, -6, 0), chest=(-8, -8, 0), head=(-2, 26, 0), reach_r=(6.4, 13.6, -8.6), reach_l=(-4.0, 13.0, -4.4), elbow_r=20, elbow_l=44, ease='inout_sine')
    c.key(19, b, hips=(-12, -8, 0), hips_pos=(0, -7.4, -.6), torso=(-8, -3, 0), chest=(-7, -4, 0), head=(10, 14, 0), reach_r=(5.8, 13.4, -7.4), reach_l=(-4.2, 13.2, -4.2), elbow_r=26, elbow_l=44, ease='inout_sine')
    c.hold(19, 30, dict(chest=(1, 0, 0), head=(2, 0, 0)))
    c.view('r', [(0, (9.4, -2.6, -11.0), (13.0, -10.4, -5.0), 60), (3.2, (6.0, -9.6, -11.4), (10.4, -14.6, -4.6), 74, 'inout_quad'), (5, (3.0, -8.6, -13.4), (8.8, -13.6, -5.4), 82, 'out_cubic'), (7, (3.4, -8.8, -13.0), (9.0, -13.8, -5.0), 82, 'out_sine'), (12, *FP_OFF_R, 'inout_sine'), (30, *FP_OFF_R)])
    c.view('l', [(0, *FP_OFF_L), (30, *FP_OFF_L)])
    c.cam(rot=[[0, 0, 0, 0], [5, 2.6, 0, 0, 'inout_quad'], [12, .6, 0, 0, 'inout_sine'], [30, 0, 0, 0]])
    return c


def jutsu_sanjakudama_uchi():
    """爆風を腕で受けて退がり(3)、昇る玉を見上げて立つ。あとは空の指揮者: 花が筒を出るたび、手で送り上げる(29 右・41 左・55 右・73 両手)"""
    c = cast('jutsu_sanjakudama_uchi', 122, fade=(2, 6))
    b = dict(STAND, foot_r=(3.8, 0, 4.6, 0, 34), foot_l=(-3.2, 0, -2.6, 0, 6), knee_r=8, knee_l=8, reachw_r=1, reachw_l=1)
    c.key(0, b, hips=(-14, -8, 0), hips_pos=(0, -7.0, -.8), torso=(-10, -3, 0), chest=(-10, -4, 0), head=(8, 14, 0), foot_r=(3.4, 0, 5.2, -30, 26), reach_r=(3.0, 18.6, -7.4), reach_l=(-3.0, 19.0, -7.0), elbow_r=30, elbow_l=30)
    c.key(2.6, b, hips=(-10, -10, 0), hips_pos=(0, -6.0, -.4), torso=(-9, -4, 0), chest=(-12, -4, 0), head=(-6, 14, 0), reach_r=(2.0, 23.4, -7.6), reach_l=(-2.0, 23.8, -7.0), elbow_r=44, elbow_l=44, ease='inout_quad')
    # ドン
    c.key(4.6, b, hips=(8, -20, 0), hips_pos=(0, -4.6, 2.6), torso=(8, -8, 0), chest=(8, -12, 0), head=(0, 30, 0), foot_r=(4.4, 0, 7.6, -14, 40), foot_l=(-3.2, 0, -2.0, 14, 6), reach_r=(8.6, 14.0, 1.8), reach_l=(-.8, 27.0, -8.4), elbow_r=30, elbow_l=52, ease='out_expo')
    c.key(9, b, hips=(5, -18, 0), hips_pos=(0, -4.8, 2.4), torso=(6, -6, 0), chest=(8, -10, 0), head=(10, 28, 0), foot_r=(4.4, 0, 7.4, -10, 40), reach_r=(8.0, 13.6, .8), reach_l=(-1.4, 26.4, -8.0), elbow_r=30, elbow_l=50, ease='out_sine')
    # 見上げて立つ
    S = dict(b, foot_r=(3.4, 0, 3.4, 0, 26), foot_l=(-3.0, 0, -2.2, 0, 8), hips=(2, -10, 0), torso=(5, -4, 0), reach_r=(6.6, 13.2, -1.0), reach_l=(-6.6, 13.2, -1.6), elbow_r=20, elbow_l=20)
    c.key(18, S, hips_pos=(0, -1.6, .6), chest=(10, -6, 0), head=(34, 18, 0), ease='inout_sine')
    c.key(24, S, hips_pos=(0, -1.0, .4), chest=(11, -6, 0), head=(38, 16, 0), ease='inout_sine')
    # 一つ目の花が開いて、体に光が当たる。続けて右手で次を送る(29)
    c.key(26.6, S, hips=(0, -4, 0), hips_pos=(0, -2.0, .0), chest=(4, -2, 0), head=(32, 8, 0), reach_r=(6.8, 11.8, -4.6), ease='inout_quad')
    c.key(29, S, hips=(4, -22, 0), hips_pos=(0, -.4, .4), chest=(13, -16, 0), head=(34, 34, 0), reach_r=(11.4, 32.4, -5.6), elbow_r=4, ease='out_expo')
    c.key(36, S, hips=(3, -18, 0), hips_pos=(0, -.8, .4), chest=(11, -13, 0), head=(36, 28, 0), reach_r=(11.0, 29.6, -5.0), elbow_r=10, ease='out_sine')
    # 左手(41)
    c.key(38.6, S, hips=(0, 4, 0), hips_pos=(0, -1.9, .1), chest=(4, 4, 0), head=(32, -6, 0), reach_r=(8.0, 20.0, -5.0), reach_l=(-6.6, 11.8, -4.6), elbow_r=24, ease='inout_quad')
    c.key(41, S, hips=(4, 16, 0), hips_pos=(0, -.4, .4), chest=(13, 14, 0), head=(34, -28, 0), reach_r=(6.8, 13.6, -1.0), reach_l=(-11.4, 32.4, -5.6), elbow_l=4, ease='out_expo')
    c.key(48, S, hips=(3, 12, 0), hips_pos=(0, -.8, .4), chest=(11, 10, 0), head=(36, -20, 0), reach_l=(-11.0, 29.6, -5.0), elbow_l=10, ease='out_sine')
    # 右手を大きく回して、天の真ん中へ(55)
    c.key(52, S, hips=(-3, 6, 0), hips_pos=(0, -3.0, 0), chest=(0, 10, 0), head=(24, -6, 0), reach_r=(-1.6, 12.6, -7.0), reach_l=(-7.0, 14.0, -3.0), elbow_r=30, elbow_l=20, ease='inout_quad')
    c.key(55, S, hips=(5, -14, 0), hips_pos=(0, .1, .5), chest=(15, -10, 0), head=(38, 22, 0), reach_r=(6.0, 35.0, -4.4), elbow_r=0, ease='out_expo')
    c.key(63, S, hips=(4, -12, 0), hips_pos=(0, -.5, .5), chest=(13, -8, 0), head=(38, 18, 0), reach_r=(6.2, 32.6, -4.6), elbow_r=6, ease='out_sine')
    # 両手で、最後の一発を担ぎ上げる(73)
    c.key(69.6, S, hips=(-10, 0, 0), hips_pos=(0, -5.4, -.4), torso=(-6, 0, 0), chest=(-10, 0, 0), head=(18, 0, 0), foot_r=(4.4, 0, 2.6, 0, 30), foot_l=(-4.2, 0, -1.6, 0, 22), reach_r=(6.0, 8.6, -7.4), reach_l=(-6.0, 8.6, -7.4), elbow_r=14, elbow_l=14, ease='inout_quad')
    B = dict(S, foot_r=(4.4, 0, 2.6, 0, 30), foot_l=(-4.2, 0, -1.6, 0, 22))
    c.key(73.4, B, hips=(6, 0, 0), hips_pos=(0, .2, .6), torso=(8, 0, 0), chest=(16, 0, 0), head=(38, 0, 0), reach_r=(8.8, 34.0, -4.6), reach_l=(-8.8, 34.0, -4.6), elbow_r=2, elbow_l=2, ease='out_back')
    c.key(92, B, hips=(5, 0, 0), hips_pos=(0, -.5, .5), torso=(7, 0, 0), chest=(14, 0, 0), head=(42, 0, 0), reach_r=(10.6, 32.2, -4.0), reach_l=(-10.6, 32.2, -4.0), elbow_r=8, elbow_l=8, ease='inout_sine')
    # 三尺玉が開く。光に押されて、腕がゆっくり開いていく
    c.key(97, B, hips=(8, 0, 0), hips_pos=(0, -1.6, 1.2), torso=(9, 0, 0), chest=(17, 0, 0), head=(40, 0, 0), reach_r=(13.6, 28.6, -2.0), reach_l=(-13.6, 28.6, -2.0), elbow_r=10, elbow_l=10, ease='out_cubic')
    c.hold(97, 122, dict(reach_r=(.8, -2.0, 0), reach_l=(-.8, -2.0, 0), head=(2, 0, 0), chest=(-1, 0, 0)))
    c.lag(chest=.4, arm_r=.7, arm_l=.7)
    c.view('r', [(0, *FP_OFF_R), (2.6, (5.2, -4.4, -9.4), (10.4, -10.0, -3.6), 20, 'inout_quad'), (4.6, (7.6, -2.6, -7.6), (13.0, -7.6, -2.8), 24, 'out_expo'), (9, (6.4, -5.4, -7.8), (11.6, -10.6, -2.6), 24, 'out_sine'), (16, *FP_OFF_R, 'inout_sine'), (26, *FP_OFF_R),
                 (29, (10.4, .4, -11.6), (14.0, -8.0, -5.0), 60, 'out_expo'), (34, (10.8, -1.4, -11.2), (14.4, -9.4, -5.0), 60, 'out_sine'), (40, *FP_OFF_R, 'inout_sine'), (51, *FP_OFF_R), (55, (9.4, 1.8, -11.8), (13.4, -7.0, -5.0), 60, 'out_expo'), (62, (9.8, -.8, -11.4), (13.8, -9.0, -5.0), 60, 'out_sine'),
                 (69, *FP_OFF_R, 'inout_sine'), (73.4, (10.2, 1.2, -11.6), (14.2, -7.6, -5.0), 60, 'out_back'), (92, (11.4, -.8, -11.2), (15.2, -9.0, -5.0), 60, 'inout_sine'), (97, (13.2, -2.6, -10.0), (16.0, -11.0, -4.0), 60, 'out_cubic'), (118, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (2.6, (-5.2, -4.0, -9.0), (-10.4, -9.6, -3.4), 20, 'inout_quad'), (4.6, (-6.6, -1.8, -7.4), (-12.4, -6.4, -2.6), 20, 'out_expo'), (9, (-5.6, -4.8, -7.6), (-11.4, -10.0, -2.6), 22, 'out_sine'), (16, *FP_OFF_L, 'inout_sine'), (38, *FP_OFF_L),
                 (41, (-10.4, .4, -11.6), (-14.0, -8.0, -5.0), 60, 'out_expo'), (47, (-10.8, -1.4, -11.2), (-14.4, -9.4, -5.0), 60, 'out_sine'), (53, *FP_OFF_L, 'inout_sine'),
                 (69, *FP_OFF_L), (73.4, (-10.2, 1.2, -11.6), (-14.2, -7.6, -5.0), 60, 'out_back'), (92, (-11.4, -.8, -11.2), (-15.2, -9.0, -5.0), 60, 'inout_sine'), (97, (-13.2, -2.6, -10.0), (-16.0, -11.0, -4.0), 60, 'out_cubic'), (118, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [4.6, -3.4, .8, 1.0, 'out_expo'], [14, 0, 0, 0, 'inout_sine'], [29, -.8, -.4, 0, 'out_expo'], [36, 0, 0, 0, 'inout_sine'], [41, -.8, .4, 0, 'out_expo'], [48, 0, 0, 0, 'inout_sine'], [55, -1.0, 0, 0, 'out_expo'], [63, 0, 0, 0, 'inout_sine'],
               [70, 1.4, 0, 0, 'inout_sine'], [73.4, -1.4, 0, 0, 'out_expo'], [88, 0, 0, 0, 'inout_sine'], [97, -1.6, 0, 0, 'out_expo'], [110, 0, 0, 0, 'inout_sine']])
    return c


def _back(f, yaw):
    """根を yaw 度回した時の、足の置き場（束縛姿勢で書いた (x, y, z, つま先, 外向き) をモデル座標へ）"""
    import math
    q, side = math.radians(yaw), 1 if f[0] > 0 else -1
    x, z = f[0], f[2]
    return (x * math.cos(q) + z * math.sin(q), f[1], -x * math.sin(q) + z * math.cos(q), f[3], f[4] - side * yaw)


def jutsu_sanjakudama_mie():
    """花に背を向けて見得を切る。左足を軸に振り返りながら右足を高く上げ、踏む(9)。首を回して(11〜15)、右の掌を突き出し、きまる(18)。42 から解く"""
    c = cast('jutsu_sanjakudama_mie', 66, fade=(4, 7), mask='full')
    b = dict(STAND, foot_r=(4.4, 0, 2.6, 0, 30), foot_l=(-4.2, 0, -1.6, 0, 22), reachw_r=1, reachw_l=1, root=(0, 0, 0))
    c.key(0, b, hips=(6, 0, 0), hips_pos=(0, -1.6, 1.0), torso=(7, 0, 0), chest=(12, 0, 0), head=(30, 0, 0), reach_r=(13.6, 24.0, -2.0), reach_l=(-13.6, 24.0, -2.0), elbow_r=10, elbow_l=10)
    # 振り返る。右足は膝を抱えるほど高く
    def T(yaw, **k):
        d = dict(b, root=(0, yaw, 0))
        d.update(k)
        for f in ('foot_r', 'foot_l'):
            d[f] = _back(d[f], yaw)
        return d
    c.key(5.4, T(120, hips=(6, 10, -6), hips_pos=(-1.4, -1.2, .4), torso=(2, 4, -3), chest=(5, 8, -5), head=(6, 16, 4), foot_r=(4.6, 9.6, -5.0, -14, 20), foot_l=(-3.2, 0, .6, 0, 24), knee_r=20, reach_r=(3.4, 22.6, -7.8), reach_l=(-7.0, 28.0, -3.0), elbow_r=52, elbow_l=30), ease='inout_quad')
    # 踏む
    G = dict(foot_r=(7.4, 0, -5.4, 0, 44), foot_l=(-5.2, 0, 3.6, 0, 40), knee_r=20, knee_l=18, torso=(0, -4, 0), reach_l=(-8.2, 31.6, -2.0), elbow_l=34)
    c.key(9, T(180, hips=(-3, -12, 0), hips_pos=(1.0, -5.4, -.4), chest=(3, -6, 0), head=(14, 14, 0), reach_r=(4.6, 21.6, -7.4), elbow_r=48, **G), ease='in_cubic')
    # 首を大きく回す
    c.key(11.6, T(180, hips=(-2, -12, 0), hips_pos=(1.0, -5.8, -.4), chest=(8, -6, 3), head=(28, 36, 14), reach_r=(4.0, 21.0, -6.4), elbow_r=52, **G), ease='inout_sine')
    c.key(14.8, T(180, hips=(-2, -12, 0), hips_pos=(.8, -5.6, -.3), chest=(6, -8, -4), head=(2, -34, -14), reach_r=(3.0, 21.2, -5.8), elbow_r=56, **G), ease='inout_sine')
    # きまる
    F = T(180, hips=(-3, -14, 0), hips_pos=(1.5, -6.6, -.9), chest=(4, -12, 4), head=(3, 22, 5), reach_r=(11.4, 23.0, -9.2), elbow_r=2, **G)
    c.key(18, F, ease='out_expo')
    c.hold(18, 42, dict(reach_r=(.3, .3, -.2), chest=(1, 0, 0), hips_pos=(0, -.3, 0)))
    c.key(48, T(180, foot_r=(3.0, 5.0, -1.0, -20, 10), foot_l=(-3.0, 0, 1.4, 0, 14), hips_pos=(-1.2, -1.2, 0), chest=(2, 0, 0), head=(4, 0, 0), reach_r=(6.4, 14.6, -4.0), reach_l=(-6.4, 14.6, -2.6), elbow_r=20, elbow_l=20), ease='inout_sine')
    c.key(56, T(290, foot_r=(2.6, 0, -1.6, 0, 10), foot_l=(-2.6, 3.0, 1.4, -20, 14), hips_pos=(.8, -1.0, 0), chest=(0, 0, 0), head=(2, 14, 0), reach_r=(6.0, 13.8, -2.6), reach_l=(-6.0, 13.8, -2.0), elbow_r=14, elbow_l=14), ease='inout_sine')
    c.key(66, T(360, foot_r=(2.1, 0, 0, 0, 6), foot_l=(-2.1, 0, 0, 0, 6), reach_r=(5.6, 13, -1), reach_l=(-5.6, 13, -1), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0), ease='inout_sine')
    c.view('r', [(0, *FP_OFF_R), (6, (7.4, -8.4, -8.8), (11.6, -13.4, -3.6), 60, 'inout_quad'), (14.5, (6.6, -8.8, -8.0), (11.4, -13.6, -3.0), 60, 'inout_sine'), (18, (8.6, -5.4, -13.4), (12.4, -10.4, -5.6), 4, 'out_expo'), (40, (8.9, -5.8, -13.0), (12.6, -10.8, -5.4), 4, 'out_sine'), (52, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (52, *FP_OFF_L)])
    c.cam(rot=[[0, 0, 0, 0], [9, 1.8, 0, 0, 'in_cubic'], [11.5, -.6, .6, 1.6, 'inout_sine'], [14.5, .4, -.8, -2.0, 'inout_sine'], [18, -.4, 0, 0, 'out_expo'], [40, 0, 0, 0], [52, 0, 0, 0]])
    return c


# ================================================================ 万灯・一息
# 灯をともす人 → 灯に囲まれて息を溜める人 → 吹く → 糸を引く仕立屋 → 最後の灯をつまむ
def jutsu_mandoue_hold():
    """左の手燭に、右の指の火を移す(5)。片膝をついて足元へ置き(16)、両の掌で灯を遠くへ撫で広げ、胸いっぱいに吸って待つ(40)"""
    c = cast('jutsu_mandoue_hold', 60, 'hold', fade=(3, 1))
    b = dict(STAND, foot_r=(2.8, 0, 2.2, 0, 22), foot_l=(-2.6, 0, -1.8, 0, 6), knee_r=6, knee_l=6, reachw_r=1, reachw_l=1)
    c.key(0, b, hips_pos=(0, -.6, 0), chest=(-2, 0, 0), head=(6, 0, 0), reach_l=(-2.6, 17.0, -7.4), reach_r=(3.4, 21.4, -5.6), elbow_r=26, elbow_l=20)
    c.key(3, b, hips=(0, 6, 0), hips_pos=(0, -1.0, 0), chest=(-6, 8, 0), head=(-6, -10, 2), reach_l=(-1.8, 18.0, -8.6), reach_r=(3.6, 23.6, -8.0), elbow_r=34, elbow_l=16, ease='out_cubic')
    c.key(5, b, hips=(0, 8, 0), hips_pos=(0, -1.2, 0), chest=(-8, 10, 0), head=(-12, -12, 3), reach_l=(-1.6, 18.0, -8.8), reach_r=(.2, 23.4, -10.6), elbow_r=30, elbow_l=16, ease='inout_quad')
    c.key(8, b, hips=(0, 6, 0), hips_pos=(0, -1.1, 0), chest=(-6, 8, 0), head=(-12, -10, 2), reach_l=(-1.8, 17.8, -8.6), reach_r=(4.6, 21.0, -7.4), elbow_r=32, elbow_l=16, ease='out_sine')
    # 置く
    K = dict(b, foot_r=(3.2, 0, 4.0, -40, 24), foot_l=(-2.8, 0, -4.0, 0, 6))
    c.key(14.6, K, hips=(-20, 6, 0), hips_pos=(0, -8.0, -.6), torso=(-16, 4, 0), chest=(-18, 6, 0), head=(4, -6, 0), reach_l=(-3.6, 8.6, -11.4), reach_r=(6.0, 13.6, -4.4), elbow_r=36, elbow_l=2, ease='inout_quad')
    c.key(16.6, K, hips=(-21, 6, 0), hips_pos=(0, -8.4, -.7), torso=(-17, 4, 0), chest=(-19, 6, 0), head=(5, -6, 0), reach_l=(-3.8, 7.8, -11.6), reach_r=(6.0, 13.4, -4.4), elbow_r=36, elbow_l=2, ease='out_sine')
    # 掌で灯を外へ撫でる
    c.key(20, K, hips=(-12, 0, 0), hips_pos=(0, -7.8, -.4), torso=(-10, 0, 0), chest=(-10, 0, 0), head=(-8, 0, 0), reach_l=(-3.0, 12.6, -9.6), reach_r=(3.0, 12.6, -9.6), elbow_r=20, elbow_l=20, ease='inout_sine')
    c.key(30, K, hips=(-3, 0, 0), hips_pos=(0, -7.0, 0), torso=(0, 0, 0), chest=(3, 0, 0), head=(-6, 0, 0), reach_l=(-13.0, 16.4, -5.6), reach_r=(13.0, 16.4, -5.6), elbow_r=6, elbow_l=6, ease='inout_sine')
    # 吸う。胸が反り、肩が上がる
    c.key(42, K, hips=(3, 0, 0), hips_pos=(0, -6.2, .5), torso=(7, 0, 0), chest=(15, 0, 0), head=(2, 0, 0), reach_l=(-11.6, 15.0, .6), reach_r=(11.6, 15.0, .6), elbow_r=20, elbow_l=20, ease='inout_sine')
    c.hold(42, 60, dict(chest=(1.4, 0, 0), hips_pos=(0, .15, 0)))
    c.lag(chest=.3, arm_r=.6, arm_l=.6)
    c.view('l', [(0, (-2.6, -7.0, -10.4), (-8.0, -13, -4.0), 8), (4, (-2.2, -4.6, -11.0), (-7.8, -11.6, -4.4), 6, 'out_cubic'), (9, (-2.3, -4.8, -11.0), (-7.9, -11.8, -4.4), 6), (15, (-3.4, -10.6, -10.6), (-8.2, -16.0, -3.6), 6, 'inout_quad'), (19, *FP_OFF_L, 'inout_sine'), (22, (-5.0, -9.4, -11.0), (-9.6, -14.6, -4.0), 80, 'inout_sine'), (31, (-10.6, -6.6, -10.4), (-13.8, -13.0, -3.8), 84, 'inout_sine'), (42, *FP_OFF_L, 'inout_sine'), (60, *FP_OFF_L)])
    c.view('r', [(0, *FP_OFF_R), (3, (5.4, -1.2, -10.4), (10.8, -8.6, -4.2), 40, 'out_cubic'), (5, (1.0, .2, -11.6), (8.0, -7.0, -5.0), 46, 'inout_quad'), (8.5, (5.2, -2.6, -10.8), (10.6, -10.0, -4.4), 40, 'out_sine'), (14, *FP_OFF_R, 'inout_sine'), (19, *FP_OFF_R), (22, (5.0, -9.4, -11.0), (9.6, -14.6, -4.0), 80, 'inout_sine'), (31, (10.6, -6.6, -10.4), (13.8, -13.0, -3.8), 84, 'inout_sine'), (42, *FP_OFF_R, 'inout_sine'), (60, *FP_OFF_R)])
    c.cam(rot=[[0, 0, 0, 0], [15, 2.6, 0, 0, 'inout_quad'], [22, .8, 0, 0, 'inout_sine'], [30, 0, 0, 0], [42, -2.4, 0, 0, 'inout_sine'], [60, -2.6, 0, 0]])
    return c


def jutsu_mandoue():
    """ひと息に吹く(4)。闇の中で身を低く止め、見えない糸をつまんで(17)引き絞り(28)、ひねって火を送る(41)。手燭の灯を指で消す(58)"""
    c = cast('jutsu_mandoue', 72, fade=(1, 6))
    K = dict(STAND, foot_r=(3.2, 0, 4.0, -40, 24), foot_l=(-2.8, 0, -4.0, 0, 6), knee_r=6, knee_l=6, reachw_r=1, reachw_l=1)
    c.key(0, K, hips=(3, 0, 0), hips_pos=(0, -6.2, .5), torso=(7, 0, 0), chest=(16, 0, 0), head=(3, 0, 0), reach_l=(-11.6, 15.0, .6), reach_r=(11.6, 15.0, .6), elbow_r=20, elbow_l=20)
    c.key(2.6, K, hips=(5, -6, 0), hips_pos=(0, -5.8, .9), torso=(9, -4, 0), chest=(20, -6, 0), head=(8, 8, 0), reach_l=(-7.0, 14.0, -.6), reach_r=(5.6, 22.6, -4.8), elbow_r=40, elbow_l=26, ease='inout_quad')
    # ふっ
    c.key(4.8, K, hips=(-16, 6, 0), hips_pos=(0, -7.2, -1.8), torso=(-14, 4, 0), chest=(-20, 8, 0), head=(8, -14, 0), reach_l=(-6.4, 11.4, -4.0), reach_r=(3.8, 24.6, -7.6), elbow_r=44, elbow_l=30, ease='out_expo')
    c.key(10, K, hips=(-18, 6, 0), hips_pos=(0, -7.8, -2.0), torso=(-16, 4, 0), chest=(-23, 8, 0), head=(6, -14, 0), reach_l=(-6.4, 11.0, -4.2), reach_r=(3.8, 24.0, -7.8), elbow_r=44, elbow_l=30, ease='out_sine')
    c.key(14, K, hips=(-14, 10, 0), hips_pos=(0, -7.4, -1.2), torso=(-10, 6, 0), chest=(-12, 14, 0), head=(4, -26, 0), reach_l=(-3.0, 18.6, -9.0), reach_r=(.6, 19.0, -9.4), elbow_r=30, elbow_l=24, ease='inout_sine')
    # 糸をつまむ → 引く
    c.key(17, K, hips=(-12, -8, 0), hips_pos=(0, -7.0, -1.4), torso=(-8, -6, 0), chest=(-8, -10, 0), head=(2, 16, 0), reach_l=(-3.4, 18.0, -8.0), reach_r=(3.6, 20.4, -12.6), elbow_r=2, elbow_l=26, ease='out_expo')
    c.key(23, K, hips=(-11, -6, 0), hips_pos=(0, -6.9, -1.2), torso=(-8, -4, 0), chest=(-7, -8, 0), head=(2, 14, 0), reach_l=(-3.2, 18.2, -8.2), reach_r=(3.4, 20.0, -12.0), elbow_r=6, elbow_l=26, ease='inout_sine')
    c.key(28, K, hips=(0, -34, 0), hips_pos=(0, -5.6, 1.4), torso=(3, -14, 0), chest=(5, -24, 0), head=(0, 62, 0), reach_l=(-6.8, 20.4, -9.0), reach_r=(11.4, 22.0, 2.4), elbow_r=50, elbow_l=4, ease='out_cubic')
    c.key(38, K, hips=(1, -37, 0), hips_pos=(0, -5.4, 1.7), torso=(3, -15, 0), chest=(6, -26, 0), head=(0, 66, 0), reach_l=(-7.0, 20.2, -9.0), reach_r=(12.0, 22.2, 3.2), elbow_r=52, elbow_l=4, ease='inout_sine')
    # 手首をひねって、火を送る
    c.key(41, K, hips=(-4, -26, 0), hips_pos=(0, -6.0, .6), torso=(-2, -12, 0), chest=(-3, -16, 0), head=(4, 48, 0), reach_l=(-7.4, 16.0, -7.0), reach_r=(9.0, 17.6, -5.4), elbow_r=30, elbow_l=20, ease='out_expo')
    c.key(47, K, hips=(-2, -22, 0), hips_pos=(0, -5.8, .6), torso=(0, -10, 0), chest=(0, -14, 0), head=(2, 42, 0), reach_l=(-7.0, 14.6, -5.0), reach_r=(8.4, 15.4, -4.4), elbow_r=30, elbow_l=26, ease='inout_sine')
    # 最後の灯をつまむ
    c.key(56, K, hips=(-20, 8, 0), hips_pos=(0, -8.2, -.6), torso=(-16, 6, 0), chest=(-17, 10, 0), head=(2, -12, 0), reach_l=(-6.0, 12.4, -3.0), reach_r=(-2.4, 14.4, -13.0), elbow_r=2, elbow_l=34, ease='inout_sine')
    c.key(58, K, hips=(-21, 8, 0), hips_pos=(0, -8.4, -.7), torso=(-17, 6, 0), chest=(-18, 10, 0), head=(3, -12, 0), reach_l=(-6.0, 12.2, -3.0), reach_r=(-2.8, 13.0, -13.2), elbow_r=2, elbow_l=34, ease='in_quad')
    c.key(63, K, hips=(-15, 4, 0), hips_pos=(0, -7.6, -.4), torso=(-10, 3, 0), chest=(-9, 5, 0), head=(-6, -6, 0), reach_l=(-6.0, 12.4, -2.6), reach_r=(3.6, 16.0, -9.6), elbow_r=20, elbow_l=32, ease='inout_sine')
    c.key(72, STAND, hips_pos=(0, -.4, 0), foot_r=(2.1, 0, .4, 0, 8), foot_l=(-2.1, 0, -.4, 0, 6), reach_r=(5.6, 13, -1.2), reach_l=(-5.6, 13, -1.2), reachw_r=1, reachw_l=1, ease='inout_sine')
    c.lag(chest=.3, arm_r=.5, arm_l=.5)
    c.view('r', [(0, *FP_OFF_R), (2.8, (5.4, -4.4, -8.6), (10.6, -11.0, -3.0), 80, 'inout_quad'), (4.6, (5.0, -4.0, -9.6), (10.4, -10.8, -3.6), 84, 'out_expo'), (11, *FP_OFF_R, 'inout_sine'), (14, (4.0, -6.0, -10.4), (9.6, -12.4, -4.4), 66, 'inout_sine'), (17, (4.2, -2.4, -14.8), (9.6, -8.6, -6.4), 70, 'out_expo'), (23, (4.3, -2.6, -14.4), (9.6, -8.8, -6.2), 70, 'inout_sine'), (28, (9.6, -2.8, -9.4), (14.6, -8.2, -2.4), 90, 'out_cubic'), (38, (9.9, -2.7, -9.1), (14.8, -8.0, -2.2), 92, 'inout_sine'), (41, (7.4, -5.0, -12.4), (12.2, -11.0, -5.0), 10, 'out_expo'), (48, *FP_OFF_R, 'inout_sine'), (53, *FP_OFF_R),
                 (57, (.4, -8.4, -13.2), (6.8, -13.6, -5.6), 60, 'inout_sine'), (59.5, (.4, -8.8, -13.2), (6.8, -13.9, -5.6), 60), (66, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (13, *FP_OFF_L), (17, (-4.0, -5.4, -10.4), (-9.6, -12.0, -4.0), 60, 'inout_sine'), (28, (-5.6, -3.2, -13.4), (-10.6, -9.8, -5.6), 60, 'out_cubic'), (39, (-5.6, -3.4, -13.2), (-10.6, -10.0, -5.4), 60), (46, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, -2.6, 0, 0], [2.6, -3.4, 0, 0, 'inout_quad'], [4.8, 3.2, 0, 0, 'out_expo'], [13, .4, 0, 0, 'inout_sine'], [17, 0, 0, 0], [28, 0, -1.2, 1.4, 'out_cubic'], [39, 0, -1.2, 1.6], [42, 1.0, .4, -.6, 'out_expo'], [50, 0, 0, 0, 'inout_sine'], [58, 2.0, 0, 0, 'inout_sine'], [66, 0, 0, 0, 'inout_sine']])
    return c


# ================================================================ 煙管・紫煙の輪
# 伊達者: 肩で風を切って回し、反って一服、首を突き出して三つ吐き、歌舞伎の振りで「カン」
def jutsu_kiseru():
    """右手で大煙管を回し(9)、口へ運んで吸い(9-13)、右へ開いて輪を三つ吐く(14, 18, 22)。振りかぶって左の籠手を打ち(34)、雁首を伏せたまま流し目。最後は肩へ担ぐ(51)"""
    c = cast('jutsu_kiseru', 64, fade=(2, 6))
    b = dict(STAND, foot_r=(3.0, 0, 2.6, 0, 26), foot_l=(-2.8, 0, -2.2, 0, 2), knee_r=8, knee_l=6, reachw_r=1, reachw_l=1)
    KOSHI = dict(reach_l=(-6.4, 13.2, 1.4), elbow_l=62)   # 左手は腰
    c.key(0, b, **KOSHI, hips=(0, 6, 0), hips_pos=(0, -.8, 0), chest=(-2, 8, 0), head=(0, -12, 0), reach_r=(6.4, 18.6, -7.6), elbow_r=30)
    # 手首で回す。腕は小さく円を描く
    for t, x, y in ((2, 7.2, 20.0), (4, 5.4, 20.8), (6, 5.2, 18.6)):
        c.key(t, b, **KOSHI, hips=(0, 10, 0), hips_pos=(0, -1.0, 0), chest=(1, 12 + t, 2), head=(-2, -18 - t, -4), reach_r=(x, y, -9.4), elbow_r=24, ease='inout_sine')
    # 口へ。反って吸う
    c.key(9.4, b, **KOSHI, hips=(2, 8, 0), hips_pos=(0, -.7, .4), torso=(4, 2, 0), chest=(5, 6, 0), head=(-2, -14, 0), reach_r=(2.6, 22.2, -10.2), elbow_r=34, ease='inout_quad')
    c.key(12.6, b, **KOSHI, hips=(5, 8, 0), hips_pos=(0, -.4, .9), torso=(8, 3, 0), chest=(14, 8, 0), head=(14, -16, 0), reach_r=(2.6, 23.4, -9.4), elbow_r=40, ease='inout_sine')
    # 吐く。首を突き出し、三つともわずかに向きを変える
    OPEN = dict(reach_r=(12.0, 18.4, -5.4), elbow_r=14)
    c.key(14.2, b, **KOSHI, **OPEN, hips=(-7, 0, 0), hips_pos=(0, -1.6, -1.2), torso=(-6, 0, 0), chest=(-9, -4, 0), head=(-6, 4, 0), ease='out_expo')
    c.key(16.6, b, **KOSHI, **OPEN, hips=(-1, 2, 0), hips_pos=(0, -1.0, -.4), torso=(0, 0, 0), chest=(1, -2, 0), head=(3, 2, 0), ease='inout_sine')
    c.key(18.2, b, **KOSHI, **OPEN, hips=(-7, 3, 0), hips_pos=(0, -1.6, -1.2), torso=(-6, 1, 0), chest=(-9, 1, 0), head=(-7, -4, 3), ease='out_expo')
    c.key(20.6, b, **KOSHI, **OPEN, hips=(0, 3, 0), hips_pos=(0, -1.0, -.4), torso=(1, 0, 0), chest=(3, 0, 0), head=(5, -3, 0), ease='inout_sine')
    c.key(22.2, b, **KOSHI, **OPEN, hips=(-9, 0, 0), hips_pos=(0, -1.9, -1.5), torso=(-7, 0, 0), chest=(-11, -2, 0), head=(-8, 2, -3), ease='out_expo')
    c.key(25.6, b, **KOSHI, **OPEN, hips=(-5, 2, 0), hips_pos=(0, -1.5, -.8), torso=(-3, 0, 0), chest=(-4, 0, 0), head=(-3, 0, 0), ease='inout_sine')
    # 振りかぶる。左の籠手を前へ立てる
    c.key(31, b, hips=(3, 26, 0), hips_pos=(0, -1.0, 1.0), torso=(3, 8, 0), chest=(6, 16, 0), head=(0, -46, 0), reach_r=(9.4, 27.0, 2.4), elbow_r=56, reach_l=(-1.6, 18.4, -10.0), elbow_l=46, ease='inout_quad')
    c.key(32.8, b, hips=(4, 29, 0), hips_pos=(0, -.9, 1.3), torso=(4, 9, 0), chest=(8, 18, 0), head=(0, -52, 0), reach_r=(10.0, 28.0, 3.4), elbow_r=60, reach_l=(-1.4, 18.8, -10.0), elbow_l=46, ease='out_sine')
    # カン
    c.key(34, b, hips=(-8, -14, 0), hips_pos=(0, -2.8, -1.4), torso=(-6, -6, 0), chest=(-10, -14, 0), head=(4, 22, 0), reach_r=(7.4, 19.6, -9.0), elbow_r=26, reach_l=(-2.6, 17.0, -10.4), elbow_l=40, ease='in_quad')
    c.key(35.4, b, hips=(-7, -13, 0), hips_pos=(0, -2.6, -1.2), torso=(-5, -6, 0), chest=(-8, -13, 0), head=(3, 21, 0), reach_r=(7.8, 20.6, -8.8), elbow_r=28, reach_l=(-2.8, 16.4, -10.2), elbow_l=40, ease='out_cubic')
    c.key(42, b, hips=(-6, -17, 0), hips_pos=(0, -2.8, -1.0), torso=(-4, -8, 0), chest=(-6, -18, 0), head=(4, 34, 6), reach_r=(7.6, 19.8, -8.8), elbow_r=28, reach_l=(-3.2, 16.2, -9.8), elbow_l=42, ease='inout_sine')
    # くるりと担ぐ
    c.key(46.5, b, **KOSHI, hips=(-1, -4, 0), hips_pos=(0, -1.4, -.2), torso=(0, -2, 0), chest=(0, -2, 0), head=(0, 10, 0), reach_r=(10.0, 20.0, -7.0), elbow_r=20, ease='inout_quad')
    c.key(51, b, **KOSHI, hips=(3, 14, 0), hips_pos=(0, -.8, .4), torso=(3, 4, 0), chest=(5, 10, 0), head=(-2, -26, 5), reach_r=(6.8, 20.0, -5.0), elbow_r=52, ease='out_back')
    c.key(58, b, **KOSHI, hips=(3, 15, 0), hips_pos=(0, -.7, .4), torso=(3, 4, 0), chest=(6, 11, 0), head=(-3, -28, 5), reach_r=(6.8, 20.4, -4.8), elbow_r=52, ease='inout_sine')
    c.key(64, STAND, foot_r=(2.1, 0, .4, 0, 8), foot_l=(-2.1, 0, -.4, 0, 6), hips_pos=(0, -.3, 0), reach_r=(5.6, 13, -1.2), reach_l=(-5.6, 13, -1.2), reachw_r=1, reachw_l=1, ease='inout_sine')
    c.lag(chest=.3, arm_r=.3, arm_l=.5)
    c.view('r', [(0, (6.0, -4.6, -11.0), (11.4, -11.0, -4.6), 60), (2, (6.4, -3.0, -11.6), (11.8, -9.8, -5.0), 60, 'out_cubic'), (4, (5.0, -2.8, -11.8), (10.8, -9.6, -5.0), 60, 'inout_sine'), (6, (5.0, -3.6, -11.6), (10.8, -10.2, -4.8), 60, 'inout_sine'), (9.4, (3.0, -4.6, -10.2), (9.4, -11.2, -4.2), 70, 'inout_quad'), (12.6, (3.0, -4.0, -10.0), (9.4, -10.8, -4.0), 70, 'inout_sine'), (14.4, (9.0, -4.6, -11.2), (13.6, -11.0, -4.4), 60, 'out_expo'), (25.6, (9.2, -4.4, -11.2), (13.8, -10.8, -4.4), 60, 'inout_sine'),
                 (31, (8.6, 2.0, -9.6), (13.0, -5.4, -3.0), 90, 'inout_quad'), (32.8, (9.0, 2.8, -9.2), (13.2, -4.6, -2.6), 92, 'out_sine'), (34, (5.2, -4.4, -12.4), (10.8, -10.8, -5.2), 40, 'in_quad'), (35.4, (5.6, -3.4, -12.2), (11.0, -10.0, -5.0), 40, 'out_cubic'), (42, (5.4, -3.9, -12.2), (11.0, -10.4, -5.0), 40, 'inout_sine'), (46.5, (8.4, -3.0, -11.4), (13.2, -9.8, -4.4), 60, 'inout_quad'), (51, (8.0, -4.6, -9.6), (13.0, -11.0, -3.4), 80, 'out_cubic'), (58, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (25.6, *FP_OFF_L), (31, (-4.2, -4.8, -11.8), (-10.0, -10.8, -5.0), 60, 'inout_quad'), (33.8, (-3.8, -4.6, -12.2), (-9.8, -10.6, -5.2), 60), (34.6, (-4.0, -6.0, -12.2), (-9.8, -11.8, -5.2), 60, 'out_expo'), (42, (-4.2, -5.6, -12.0), (-10.0, -11.4, -5.0), 60, 'inout_sine'), (47, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [12.6, -2.4, 0, 0, 'inout_sine'], [14.2, 1.4, 0, 0, 'out_expo'], [16.6, 0, 0, 0, 'inout_sine'], [18.2, 1.4, 0, 0, 'out_expo'], [20.6, 0, 0, 0, 'inout_sine'], [22.2, 1.8, 0, 0, 'out_expo'], [26, 0, 0, 0, 'inout_sine'], [32.8, -1.6, -1.0, 1.4, 'inout_quad'], [34, 2.6, .8, -1.2, 'in_quad'], [37, 0, 0, 0, 'out_cubic'], [64, 0, 0, 0]])
    return c


# ================================================================ 陽炎斬り
# 居合。抜く前と、抜いた後しかない。間の絵は描かない
def jutsu_kagerou_giri():
    """腰だめの居合(3) → 4 で、もう振り抜いた低い姿。指先まで動かさず半秒 → 火を背に静かに立ち(26) → 指を顔の横に立て、火を振り払う(36)。振り返らない"""
    c = cast('jutsu_kagerou_giri', 50, fade=(1, 7))
    b = dict(STAND, reachw_r=1, reachw_l=1)
    KAMAE = dict(b, foot_r=(3.4, 0, -4.2, 0, 14), foot_l=(-3.2, 0, 5.0, 0, 20), knee_r=10, knee_l=4)
    c.key(0, KAMAE, hips=(-6, 14, 0), hips_pos=(0, -3.0, 0), chest=(-8, 16, 0), head=(6, -28, 0), reach_r=(-2.4, 14.0, -5.0), elbow_r=20, reach_l=(-6.6, 13.0, -2.0), elbow_l=40)
    c.key(3, KAMAE, hips=(-14, 26, 0), hips_pos=(0, -5.4, .8), torso=(-10, 10, 0), chest=(-16, 24, 0), head=(16, -56, 0), reach_r=(-6.2, 12.6, -1.0), elbow_r=8, reach_l=(-7.0, 12.4, 1.8), elbow_l=52, ease='out_cubic')
    c.key(3.9, KAMAE, hips=(-14, 27, 0), hips_pos=(0, -5.6, .9), torso=(-10, 10, 0), chest=(-16, 25, 0), head=(16, -58, 0), reach_r=(-6.4, 12.5, -.8), elbow_r=8, reach_l=(-7.0, 12.4, 1.8), elbow_l=52)
    # 抜けた後: 右足が前、腕は振り抜いて右後ろへ高く
    NUKI = dict(b, foot_r=(2.6, 0, -7.4, 0, 6), foot_l=(-3.2, 0, 8.0, -24, 24), knee_r=2, knee_l=4)
    Z = dict(hips=(-18, -26, 0), torso=(-12, -12, 0), chest=(-14, -30, 0), head=(20, 34, 0), reach_l=(-8.6, 13.4, 3.6), elbow_l=40)
    c.key(4.3, NUKI, **Z, hips_pos=(0, -7.2, -1.6), reach_r=(14.0, 20.6, 4.4), elbow_r=8, ease='out_expo')
    c.key(6.5, NUKI, **Z, hips_pos=(0, -7.0, -2.2), reach_r=(14.2, 21.2, 5.0), elbow_r=8, ease='out_cubic')
    c.key(15, NUKI, **Z, hips_pos=(0, -6.9, -2.2), reach_r=(14.2, 21.3, 5.0), elbow_r=8, ease='linear')
    c.key(19, NUKI, **dict(Z, head=(12, 20, 0)), hips_pos=(0, -6.7, -2.1), reach_r=(14.0, 20.6, 4.6), elbow_r=8, ease='inout_sine')
    # 火の風を背に受けて、髪一筋だけ押される
    c.key(23.6, NUKI, **dict(Z, hips=(-20, -24, 0), chest=(-18, -28, 0), head=(4, 14, 0)), hips_pos=(0, -6.9, -2.6), reach_r=(13.4, 18.6, 4.0), elbow_r=10, ease='out_expo')
    T = dict(b, foot_r=(2.4, 0, -2.4, 0, 8), foot_l=(-2.4, 0, 2.2, 0, 16))
    c.key(31, T, hips=(0, -8, 0), hips_pos=(0, -.8, -.6), torso=(1, -4, 0), chest=(2, -8, 0), head=(-6, 8, 0), reach_r=(5.0, 22.4, -7.6), elbow_r=34, reach_l=(-6.2, 12.6, .6), elbow_l=34, ease='inout_quad')
    c.key(34.6, T, hips=(0, -9, 0), hips_pos=(0, -.7, -.5), torso=(1, -4, 0), chest=(3, -9, 0), head=(-8, 9, 3), reach_r=(4.2, 23.4, -7.6), elbow_r=36, reach_l=(-6.2, 12.6, .6), elbow_l=34, ease='inout_sine')
    # 払う
    c.key(36.6, T, hips=(-3, 8, 0), hips_pos=(0, -1.4, -.2), torso=(-1, 4, 0), chest=(-4, 10, 0), head=(-2, -8, 2), reach_r=(11.6, 11.6, -3.4), elbow_r=10, reach_l=(-6.2, 12.6, .8), elbow_l=34, ease='out_expo')
    c.key(42, T, hips=(-2, 7, 0), hips_pos=(0, -1.2, -.2), torso=(0, 3, 0), chest=(-2, 8, 0), head=(-4, -7, 2), reach_r=(11.2, 11.8, -2.8), elbow_r=12, reach_l=(-6.2, 12.6, .8), elbow_l=34, ease='inout_sine')
    c.key(50, STAND, foot_r=(2.1, 0, .4, 0, 8), foot_l=(-2.1, 0, -.4, 0, 6), hips_pos=(0, -.3, 0), reach_r=(5.6, 13, -1.2), reach_l=(-5.6, 13, -1.2), reachw_r=1, reachw_l=1, ease='inout_sine')
    c.lag(chest=.2, arm_r=.2, arm_l=.6)
    c.view('r', [(0, (-1.0, -8.4, -10.0), (6.0, -14.0, -4.0), 50), (3, (-4.6, -7.8, -9.2), (3.8, -13.4, -3.6), 50, 'out_cubic'), (3.9, (-4.8, -7.8, -9.0), (3.6, -13.4, -3.4), 50), (4.3, (10.6, -1.8, -10.2), (15.0, -8.0, -3.0), 100, 'out_expo'), (15, (11.0, -1.4, -10.0), (15.4, -7.6, -2.8), 102, 'out_sine'), (20, *FP_OFF_R, 'inout_sine'), (24, *FP_OFF_R), (31, (5.4, -3.2, -11.6), (10.8, -10.4, -4.8), 30, 'inout_quad'), (34.6, (5.0, -2.6, -11.6), (10.6, -9.8, -4.8), 26, 'inout_sine'), (36.6, (10.2, -7.6, -10.4), (14.2, -13.2, -3.8), 70, 'out_expo'), (43, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (50, *FP_OFF_L)])
    c.cam(rot=[[0, 0, 0, 0], [3, .8, 1.2, -1.6, 'out_cubic'], [4.3, 0, -2.4, 3.4, 'out_expo'], [15, 0, -1.4, 2.4, 'out_sine'], [23, 0, 0, .6, 'inout_sine'], [24.4, 2.0, 0, 0, 'out_expo'], [30, 0, 0, 0, 'inout_sine'], [36.6, .6, .6, .8, 'out_expo'], [43, 0, 0, 0, 'inout_sine'], [50, 0, 0, 0]])
    return c


# ================================================================ 吊り提灯
# 掛ける手つきは軽い。店を開ける宵の、毎日の仕事のように
def jutsu_tsuri_chouchin():
    """つまんだ火を胸の前から、背伸びして見えない軒へひょいと掛ける(3.5)。手を離し、出来を仰ぎ見て、降ろす"""
    c = cast('jutsu_tsuri_chouchin', 26, fade=(1, 7))
    b = dict(STAND, reachw_r=1, reachw_l=1)
    T = dict(b, foot_r=(2.2, 0, -.6, 0, 8), foot_l=(-2.2, 0, 1.0, 0, 10))
    U = dict(b, foot_r=(2.2, .2, -2.8, 14, 4), foot_l=(-2.4, .6, 1.8, -26, 12), knee_r=2, knee_l=2)
    c.key(0, T, hips=(-3, 10, 0), hips_pos=(0, -1.6, 0), chest=(-8, 12, 0), head=(-6, -16, 0), reach_r=(1.4, 18.4, -7.4), elbow_r=36, reach_l=(-5.4, 14.0, -3.6), elbow_l=40)
    c.key(1.2, T, hips=(-5, 14, 0), hips_pos=(0, -2.4, .2), chest=(-10, 16, 0), head=(4, -20, 0), reach_r=(1.0, 16.6, -6.8), elbow_r=40, reach_l=(-5.6, 13.6, -3.4), elbow_l=42, ease='out_quad')
    c.key(3.5, U, hips=(3, -12, 2), hips_pos=(.4, .9, -1.4), torso=(3, -5, 0), chest=(8, -14, 3), head=(14, 16, -2), reach_r=(5.6, 32.6, -8.4), elbow_r=10, reach_l=(-7.4, 14.6, 2.0), elbow_l=24, ease='out_expo')
    c.key(6, U, hips=(3, -13, 2), hips_pos=(.4, 1.1, -1.5), torso=(3, -5, 0), chest=(9, -15, 3), head=(16, 17, -2), reach_r=(5.8, 33.0, -8.4), elbow_r=8, reach_l=(-7.6, 14.8, 2.2), elbow_l=24, ease='linear')
    # 離した手が、ぱっと退く
    c.key(8.4, T, hips=(1, -6, 0), hips_pos=(0, -.6, -.4), chest=(6, -8, 0), head=(18, 10, 4), reach_r=(8.6, 27.4, -6.0), elbow_r=22, reach_l=(-6.6, 13.2, .6), elbow_l=30, ease='out_cubic')
    c.key(14, T, hips=(0, -4, 0), hips_pos=(0, -.4, -.2), chest=(5, -6, 0), head=(17, 7, 6), reach_r=(8.4, 21.6, -4.8), elbow_r=30, reach_l=(-6.2, 12.8, 0), elbow_l=30, ease='inout_sine')
    c.key(26, STAND, foot_r=(2.1, 0, .4, 0, 8), foot_l=(-2.1, 0, -.4, 0, 6), hips_pos=(0, -.3, 0), reach_r=(5.6, 13, -1.2), reach_l=(-5.6, 13, -1.2), reachw_r=1, reachw_l=1, ease='inout_sine')
    c.lag(chest=.2, arm_r=.2, arm_l=.6)
    c.view('r', [(0, (3.4, -5.2, -11.0), (9.6, -12.0, -4.4), 30), (1.2, (3.0, -6.0, -10.6), (9.0, -12.8, -4.0), 30, 'out_quad'), (3.5, (5.4, 2.6, -12.4), (11.6, -7.0, -5.0), 60, 'out_expo'), (6, (5.6, 3.0, -12.4), (11.8, -6.6, -5.0), 60), (8.4, (8.6, .4, -11.2), (13.8, -8.4, -4.2), 84, 'out_cubic'), (15, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (26, *FP_OFF_L)])
    c.cam(rot=[[0, 0, 0, 0], [1.2, .8, .6, 0, 'out_quad'], [3.5, -1.6, -.6, -.8, 'out_expo'], [8.4, .4, 0, .4, 'inout_sine'], [15, 0, 0, 0, 'inout_sine'], [26, 0, 0, 0]])
    return c


def jutsu_tsuri_chouchin_kiru():
    """顔の横へ指を鋏に立て(4)、ちょきりと外へ払う(5)。落ちる方へは目もくれず、半身で残る"""
    c = cast('jutsu_tsuri_chouchin_kiru', 28, fade=(1, 7))
    b = dict(STAND, reachw_r=1, reachw_l=1)
    T = dict(b, foot_r=(2.8, 0, -1.8, 0, 14), foot_l=(-2.6, 0, 2.4, 0, 12), knee_r=5)
    c.key(0, T, hips=(-2, 8, 0), hips_pos=(0, -1.2, 0), chest=(-4, 10, 0), head=(0, -14, 0), reach_r=(1.0, 20.0, -7.0), elbow_r=36, reach_l=(-5.6, 13.0, -2.6), elbow_l=40)
    c.key(3, T, hips=(-3, 20, 0), hips_pos=(0, -2.0, .4), torso=(0, 6, 0), chest=(-4, 22, 0), head=(4, -40, 3), reach_r=(-4.6, 25.4, -6.0), elbow_r=44, reach_l=(-6.2, 12.4, -.6), elbow_l=48, ease='out_cubic')
    c.key(4.2, T, hips=(-3, 22, 0), hips_pos=(0, -2.1, .5), torso=(0, 6, 0), chest=(-4, 24, 0), head=(4, -43, 3), reach_r=(-5.0, 25.6, -5.8), elbow_r=44, reach_l=(-6.2, 12.4, -.6), elbow_l=48)
    c.key(5.4, T, hips=(-5, -22, 0), hips_pos=(0, -2.8, -.6), torso=(-3, -8, 0), chest=(-6, -26, 0), head=(2, 40, -4), reach_r=(14.4, 22.4, -2.2), elbow_r=8, reach_l=(-7.6, 13.4, .8), elbow_l=34, ease='out_expo')
    c.key(15, T, hips=(-5, -21, 0), hips_pos=(0, -2.6, -.6), torso=(-3, -8, 0), chest=(-5, -25, 0), head=(-6, 38, -4), reach_r=(14.2, 21.6, -1.8), elbow_r=10, reach_l=(-7.4, 13.2, .8), elbow_l=34, ease='out_sine')
    c.key(28, STAND, foot_r=(2.1, 0, .4, 0, 8), foot_l=(-2.1, 0, -.4, 0, 6), hips_pos=(0, -.3, 0), reach_r=(5.6, 13, -1.2), reach_l=(-5.6, 13, -1.2), reachw_r=1, reachw_l=1, ease='inout_sine')
    c.lag(chest=.2, arm_r=.2, arm_l=.6)
    c.view('r', [(0, (2.6, -5.0, -11.0), (9.0, -12.0, -4.4), 30), (3, (-.4, -4.6, -10.6), (7.2, -11.6, -4.4), 40, 'out_cubic'), (4.2, (-.6, -4.5, -10.5), (7.0, -11.5, -4.3), 40), (5.4, (10.8, -3.6, -10.4), (15.0, -9.6, -3.2), 92, 'out_expo'), (13, (11.2, -4.0, -10.2), (15.4, -10.0, -3.0), 92, 'out_sine'), (20, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (28, *FP_OFF_L)])
    c.cam(rot=[[0, 0, 0, 0], [4, .4, 1.0, -.8, 'out_cubic'], [5.4, .2, -1.2, 1.4, 'out_expo'], [14, 0, 0, 0, 'inout_sine'], [28, 0, 0, 0]])
    return c


# ================================================================ 火縄回し
# 肩と腰で回す。手首の小さな円が、縄の先で大きな輪になる。数式は HinawaFx.Mawashi と同じ
def _phase(a):
    u = max(0, a - 3)
    return .34 * u + .040 * u * u if u < 6 else .34 * 6 + 1.44 + .82 * (u - 6)


def _ss(x):
    x = min(1, max(0, x))
    return x * x * (3 - 2 * x)


def _mix(a, b, k):
    return tuple(p + (q - p) * k for p, q in zip(a, b))


def _te(side, a):
    """縄を握る手。輪(3-17) → 八の字(17-33) → 前で交差(33-)"""
    from math import cos, pi, sin
    q = _phase(a) + (0 if side > 0 else pi)
    v = (side * (10.6 + .5 * sin(q)), 19.6 + 1.9 * sin(q), -3.4 - 1.9 * cos(q))
    v = _mix(v, (7.6 * sin(q / 2) + side * 1.6, 19.8 + 2.2 * sin(q), -7.4 - 1.6 * cos(q)), _ss((a - 17) / 4))
    w = _phase(a) + .4
    return _mix(v, (side * (4.8 + 2.4 * cos(w)), 21.2 + 2.2 * sin(w), -8.6), _ss((a - 33) / 4))


def jutsu_hinawa_hold():
    """袖を振って縄を落とす(3) → 左右で回す → 腰ごと振って八の字 → 踏み出して前で交差"""
    from math import cos, sin
    c = cast('jutsu_hinawa_hold', 56, loop='hold', fade=(2, 4))
    b = dict(STAND, reachw_r=1, reachw_l=1)
    T0 = dict(foot_r=(3.0, 0, -.6, 0, 14), foot_l=(-3.0, 0, 1.0, 0, 12), knee_r=8, knee_l=6)
    T1 = dict(foot_r=(3.6, 0, -2.2, 0, 16), foot_l=(-3.4, 0, 2.8, 0, 18), knee_r=8, knee_l=6)
    c.key(0, b, **T0, hips=(-2, 0, 0), hips_pos=(0, -1.2, 0), chest=(-6, 0, 0), head=(8, 0, 0), reach_r=(5.4, 19.0, -5.4), elbow_r=30, reach_l=(-5.4, 19.0, -5.4), elbow_l=30)
    c.key(1.4, b, **T0, hips=(-4, 0, 0), hips_pos=(0, -2.4, 0), chest=(-10, 0, 0), head=(12, 0, 0), reach_r=(9.4, 11.4, -2.6), elbow_r=20, reach_l=(-9.4, 11.4, -2.6), elbow_l=20, ease='out_cubic')
    c.key(3, b, **T0, hips=(-2, 0, 0), hips_pos=(0, -1.8, 0), chest=(-4, 0, 0), head=(4, 0, 0), reach_r=(10.4, 15.6, -4.2), elbow_r=26, reach_l=(-10.4, 15.6, -4.2), elbow_l=26, ease='inout_sine')
    t = 4.0
    while t <= 56:
        q, k8, kx = _phase(t), _ss((t - 17) / 4), _ss((t - 33) / 4)
        sway = sin(q / 2) * k8 * (1 - .75 * kx)
        up = sin(q)
        foot = {k: _mix(T0[k], T1[k], kx) if isinstance(T0[k], tuple) else T0[k] for k in T0}
        c.key(t, b, **foot, hips=(-2 - 5 * kx, -13 * sway, 3 * sway), hips_pos=(1.0 * sway, -1.7 + .35 * up - .8 * kx, -.9 * kx), torso=(0, -5 * sway, 0),
              chest=(-3 - 4 * kx + 2 * cos(q) * (1 - k8), -15 * sway, 0), head=(5 + 5 * kx, 24 * sway, -3 * sway), reach_r=_te(1, t), elbow_r=24, reach_l=_te(-1, t), elbow_l=24, ease='linear')
        t += 1.0
    # 一人称: 手は画面の下の両端。輪に合わせて小さく上下する
    fr, fl = [(0, *FP_OFF_R)], [(0, *FP_OFF_L)]
    t = 2.0
    while t <= 56:
        q, k8, kx = _phase(t), _ss((t - 17) / 4), _ss((t - 33) / 4)
        k = _ss((t - 1) / 3)
        for lst, sd in ((fr, 1), (fl, -1)):
            p = q if sd > 0 else q + 3.1416
            x = sd * (10.4 - 1.0 * kx) + 1.6 * sin(p / 2) * k8
            y = -7.4 + 1.1 * sin(p) - 5 * (1 - k)
            lst.append((t, (x, y, -10.4 - .8 * cos(p)), (x + sd * 4.4, y - 7.4, -3.2), sd * 40, 'linear'))
        t += 1.0
    c.view('r', fr)
    c.view('l', fl)
    c.cam(rot=[[0, 0, 0, 0], [1.4, .8, 0, 0, 'out_cubic'], [5, 0, 0, 0, 'inout_sine']])
    return c


def jutsu_hinawa():
    """右、左と続けて前へ振り抜き(1, 4)、手繰るように胸へ戻して収める"""
    c = cast('jutsu_hinawa', 26, fade=(1, 7))
    b = dict(STAND, reachw_r=1, reachw_l=1)
    T = dict(foot_r=(3.4, 0, -4.4, 0, 10), foot_l=(-3.2, 0, 4.4, -12, 20), knee_r=6, knee_l=4)
    c.key(0, b, **T, hips=(-4, 16, 0), hips_pos=(0, -2.4, .4), chest=(-6, 20, 0), head=(6, -30, 0), reach_r=(7.4, 25.4, 2.2), elbow_r=30, reach_l=(-4.6, 20.4, -8.6), elbow_l=24)
    c.key(1.6, b, **T, hips=(-9, -14, 0), hips_pos=(0, -3.2, -2.0), torso=(-4, -6, 0), chest=(-10, -20, 0), head=(16, 34, 0), reach_r=(3.0, 20.2, -13.6), elbow_r=6, reach_l=(-9.4, 25.0, 2.4), elbow_l=30, ease='out_expo')
    c.key(3.2, b, **T, hips=(-9, -13, 0), hips_pos=(0, -3.2, -2.1), torso=(-4, -6, 0), chest=(-10, -19, 0), head=(16, 33, 0), reach_r=(3.4, 19.4, -13.0), elbow_r=8, reach_l=(-9.6, 25.6, 3.2), elbow_l=30)
    c.key(4.8, b, **T, hips=(-11, 12, 0), hips_pos=(0, -3.6, -2.8), torso=(-5, 5, 0), chest=(-12, 18, 0), head=(20, -30, 0), reach_r=(9.0, 15.0, -5.0), elbow_r=26, reach_l=(-2.6, 19.8, -13.8), elbow_l=6, ease='out_expo')
    c.key(10, b, **T, hips=(-10, 11, 0), hips_pos=(0, -3.4, -2.6), torso=(-4, 4, 0), chest=(-11, 16, 0), head=(18, -27, 0), reach_r=(8.8, 14.4, -4.6), elbow_r=28, reach_l=(-3.0, 18.8, -13.2), elbow_l=8, ease='out_sine')
    c.key(26, STAND, foot_r=(2.1, 0, .4, 0, 8), foot_l=(-2.1, 0, -.4, 0, 6), hips_pos=(0, -.3, 0), reach_r=(5.6, 13, -1.2), reach_l=(-5.6, 13, -1.2), reachw_r=1, reachw_l=1, ease='inout_sine')
    c.lag(chest=.2, arm_r=.2, arm_l=.2)
    c.view('r', [(0, (10.4, -3.0, -8.4), (14.6, -9.4, -1.8), 40), (1.6, (4.6, -3.6, -14.2), (10.4, -9.6, -6.2), 20, 'out_expo'), (3.4, (5.2, -4.4, -13.6), (10.8, -10.4, -5.8), 22), (9, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-9.4, -6.6, -11.0), (-14.0, -13.0, -4.0), -40), (3.0, (-10.4, -3.0, -8.4), (-14.6, -9.4, -1.8), -40, 'inout_quad'), (4.8, (-4.6, -3.6, -14.2), (-10.4, -9.6, -6.2), -20, 'out_expo'), (9, (-5.4, -4.8, -13.4), (-11.0, -10.8, -5.6), -22, 'out_sine'), (15, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.6, .6, -1.0, 1.2, 'out_expo'], [3.2, .4, -.6, .8], [4.8, .8, 1.0, -1.2, 'out_expo'], [13, 0, 0, 0, 'inout_sine'], [26, 0, 0, 0]])
    return c


ALL = [jutsu_sanjakudama, jutsu_sanjakudama_hi, jutsu_sanjakudama_uchi, jutsu_sanjakudama_mie, jutsu_mandoue_hold, jutsu_mandoue, jutsu_kiseru, jutsu_kagerou_giri, jutsu_tsuri_chouchin, jutsu_tsuri_chouchin_kiru, jutsu_hinawa_hold, jutsu_hinawa]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
