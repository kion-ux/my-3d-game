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


ALL = [jutsu_sanjakudama, jutsu_sanjakudama_hi, jutsu_sanjakudama_uchi, jutsu_sanjakudama_mie]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
