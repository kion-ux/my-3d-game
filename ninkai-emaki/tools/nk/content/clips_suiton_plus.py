"""水遁の追加の術だけの動き"""
from ..anim import Clip
from .poses import *


def cast(name, L, loop='once', **kw):
    kw.setdefault('mask', 'auto')
    kw.setdefault('fade', (2, 5))
    return Clip('player/' + name, L, loop, **kw)


SEAL = dict(reach_r=(.9, 19.5, -7.4), reach_l=(-.9, 19.5, -7.4), reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0)
W = dict(reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0)

# ================================================================ 海割り
def jutsu_umiwari():
    """印の手を返して甲を合わせ、目の前の空を掴む(2.4) → 重い幕を裂くように左右へ引き開ける(5.4)。
    海が立ちきるまで押し広げ続け(8-30)、膝が沈む → 静かに背を起こす(38)"""
    c = cast('jutsu_umiwari', 44, fade=(1, 5))
    B = dict(STAND, **W, foot_r=(2.8, 0, 2.4, 0, 26), foot_l=(-2.6, 0, -2.8, 0, 8))
    c.key(0, B, SEAL, head=(6, 0, 0), hips_pos=(0, -.8, 0))
    # 甲を合わせ、前へ差し入れる
    c.key(2.4, B, hips=(-7, 0, 0), hips_pos=(0, -2.2, -1.2), torso=(-7, 0, 0), chest=(-11, 0, 0), head=(16, 0, 0), reach_r=(.7, 21.6, -11.6), reach_l=(-.7, 21.6, -11.6), elbow_r=52, elbow_l=52, ease='out_cubic')
    c.key(3.4, B, hips=(-8, 0, 0), hips_pos=(0, -2.5, -1.4), torso=(-8, 0, 0), chest=(-12, 0, 0), head=(18, 0, 0), reach_r=(1.0, 21.6, -11.8), reach_l=(-1.0, 21.6, -11.8), elbow_r=56, elbow_l=56, ease='inout_sine')
    # 裂く
    c.key(5.6, B, hips=(6, 0, 0), hips_pos=(0, -3.2, .2), torso=(7, 0, 0), chest=(15, 0, 0), head=(4, 0, 0), foot_r=(3.8, 0, 3.4, 0, 34), foot_l=(-3.6, 0, -3.4, 0, 14), reach_r=(13.6, 22.4, -4.2), reach_l=(-13.6, 22.4, -4.2), elbow_r=20, elbow_l=20, ease='out_expo')
    c.hold(5.6, 9, dict(reach_r=(.3, .1, .2), reach_l=(-.3, .1, .2)))
    # 海の重さを両腕で押し広げる
    c.key(18, B, hips=(5, 0, 0), hips_pos=(0, -4.6, .5), torso=(8, 0, 0), chest=(17, 0, 0), head=(8, 0, 0), foot_r=(4.2, 0, 3.8, 0, 38), foot_l=(-4.0, 0, -3.6, 0, 18), reach_r=(13.4, 24.6, -1.4), reach_l=(-13.4, 24.6, -1.4), elbow_r=14, elbow_l=14, ease='inout_sine')
    c.key(28, B, hips=(6, 0, 0), hips_pos=(0, -4.0, .6), torso=(9, 0, 0), chest=(20, 0, 0), head=(18, 0, 0), foot_r=(4.2, 0, 3.8, 0, 38), foot_l=(-4.0, 0, -3.6, 0, 18), reach_r=(12.6, 28.6, .4), reach_l=(-12.6, 28.6, .4), elbow_r=10, elbow_l=10, ease='inout_sine')
    # 壁が立った。手を下ろし、背を起こす
    c.key(37, B, hips_pos=(0, -.6, 0), chest=(4, 0, 0), head=(8, 0, 0), foot_r=(2.4, 0, 1.6, 0, 14), foot_l=(-2.4, 0, -1.8, 0, 6), reach_r=(9.0, 14.6, -3.0), reach_l=(-9.0, 14.6, -3.0), elbow_r=12, elbow_l=12, ease='inout_sine')
    c.key(44, B, hips_pos=(0, -.4, 0), chest=(3, 0, 0), head=(8, 0, 0), foot_r=(2.2, 0, 1.2, 0, 10), foot_l=(-2.2, 0, -1.2, 0, 6), reach_r=(8.6, 14.0, -2.6), reach_l=(-8.6, 14.0, -2.6), elbow_r=12, elbow_l=12, ease='inout_sine')
    c.lag(chest=.3, arm_r=.6, arm_l=.6)
    # 一人称: 両手が画面の真ん中で甲を合わせ、左右の端へ引き裂く
    c.view('r', [(0, (1.6, -3.6, -10.8), (8.0, -10, -4.4), 10), (2.4, (.9, -3.2, -12.6), (7.4, -8.6, -5.0), 96, 'out_cubic'), (3.4, (1.1, -3.2, -12.8), (7.8, -8.4, -5.0), 98), (5.6, (10.6, -3.8, -12.2), (13.0, -11.4, -4.6), 70, 'out_expo'), (18, (10.2, -3.0, -11.6), (13.0, -10.8, -4.0), 62, 'inout_sine'), (28, (9.8, -1.6, -11.4), (12.8, -9.6, -3.8), 50, 'inout_sine'), (38, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-1.6, -3.6, -10.8), (-8.0, -10, -4.4), 10), (2.4, (-.9, -3.2, -12.6), (-7.4, -8.6, -5.0), 96, 'out_cubic'), (3.4, (-1.1, -3.2, -12.8), (-7.8, -8.4, -5.0), 98), (5.6, (-10.6, -3.8, -12.2), (-13.0, -11.4, -4.6), 70, 'out_expo'), (18, (-10.2, -3.0, -11.6), (-13.0, -10.8, -4.0), 62, 'inout_sine'), (28, (-9.8, -1.6, -11.4), (-12.8, -9.6, -3.8), 50, 'inout_sine'), (38, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [3.4, 1.0, 0, 0, 'out_cubic'], [5.6, -1.4, 0, 0, 'out_expo'], [18, -.4, 0, .4, 'inout_sine'], [28, -.8, 0, -.4, 'inout_sine'], [40, 0, 0, 0, 'inout_sine']])
    return c


def jutsu_umiwari_aruki():
    """海の底を、神楽の足で静かに歩く。両の手は低く開いて、水に触れるか触れないか。背は動かさず、顔だけが少しずつ上を見る"""
    L = 20
    c = cast('jutsu_umiwari_aruki', L, 'loop', fade=(5, 4))
    n = 8
    for i in range(n + 1):
        p = i / n
        def foot(q, side):
            q %= 1
            if q < .56:                                 # 地に着いて、後ろへ送られる
                u = q / .56
                z = -6.2 + 12.4 * u
                return (side * 2.0, 0, z, -max(0, u - .72) / .28 * 34, 6)
            u = (q - .56) / .44                         # 低く前へ運ぶ
            s = u * u * (3 - 2 * u)
            import math
            return (side * 2.0, 1.9 * math.sin(math.pi * u), 6.2 - 12.4 * s, -34 * (1 - u) ** 2 + 16 * max(0, u - .6), 6)
        import math
        w = math.cos(4 * math.pi * p)
        t = math.sin(2 * math.pi * p)
        c.key(p * L, STAND, W, hips=(0, 5 * math.cos(2 * math.pi * p), 0), hips_pos=(.25 * t, -.75 - .45 * w, 0), chest=(4, -4 * math.cos(2 * math.pi * p), 0), head=(13, 0, 0), foot_r=foot(p, 1), foot_l=foot(p + .5, -1),
              reach_r=(9.4, 14.6 + .3 * w, -2.6 + .9 * math.cos(2 * math.pi * p)), reach_l=(-9.4, 14.6 + .3 * w, -2.6 - .9 * math.cos(2 * math.pi * p)), elbow_r=14, elbow_l=14, ease='linear')
    c.view('r', [(0, *FP_OFF_R), (L, *FP_OFF_R)])
    c.view('l', [(0, *FP_OFF_L), (L, *FP_OFF_L)])
    c.cam(rot=[[0, 0, 0, .35], [5, .3, 0, 0, 'inout_sine'], [10, 0, 0, -.35, 'inout_sine'], [15, .3, 0, 0, 'inout_sine'], [20, 0, 0, .35, 'inout_sine']])
    return c


def jutsu_umiwari_kashiwade():
    """立ち止まり、両手を大きく左右へ開き(8)、胸の前で一つ打つ(11)。打った形のまま、海が閉じ終わるまで動かない(46)。目を伏せ、背を起こす"""
    c = cast('jutsu_umiwari_kashiwade', 64, 'hold', fade=(4, 6))
    B = dict(STAND, **W, foot_r=(2.3, 0, .8, 0, 12), foot_l=(-2.3, 0, -.8, 0, 8))
    c.key(0, B, hips_pos=(0, -.6, 0), chest=(4, 0, 0), head=(12, 0, 0), reach_r=(9.4, 14.6, -2.6), reach_l=(-9.4, 14.6, -2.6), elbow_r=14, elbow_l=14)
    c.key(7.6, B, hips=(2, 0, 0), hips_pos=(0, .1, .2), torso=(3, 0, 0), chest=(10, 0, 0), head=(4, 0, 0), foot_r=(2.3, 0, .8, -10, 12), foot_l=(-2.3, 0, -.8, -10, 8), reach_r=(12.6, 22.0, -4.6), reach_l=(-12.6, 22.0, -4.6), elbow_r=20, elbow_l=20, ease='inout_sine')
    c.key(9.6, B, hips=(2, 0, 0), hips_pos=(0, .2, .2), torso=(3, 0, 0), chest=(12, 0, 0), head=(3, 0, 0), foot_r=(2.3, 0, .8, -12, 12), foot_l=(-2.3, 0, -.8, -12, 8), reach_r=(12.8, 22.6, -4.0), reach_l=(-12.8, 22.6, -4.0), elbow_r=22, elbow_l=22, ease='inout_sine')
    # 一つ打つ
    c.key(11, B, hips=(-2, 0, 0), hips_pos=(0, -1.6, -.4), torso=(-2, 0, 0), chest=(-4, 0, 0), head=(9, 0, 0), reach_r=(1.0, 20.6, -9.8), reach_l=(-1.0, 20.6, -9.8), elbow_r=16, elbow_l=16, ease='in_cubic')
    c.key(12.4, B, hips=(-2, 0, 0), hips_pos=(0, -1.9, -.4), torso=(-3, 0, 0), chest=(-6, 0, 0), head=(12, 0, 0), reach_r=(.9, 20.0, -9.6), reach_l=(-.9, 20.0, -9.6), elbow_r=14, elbow_l=14, ease='out_expo')
    c.hold(12.4, 46, dict(chest=(-.6, 0, 0), hips_pos=(0, -.12, 0)))
    c.key(60, B, hips_pos=(0, -1.2, 0), torso=(-3, 0, 0), chest=(-8, 0, 0), head=(-8, 0, 0), reach_r=(1.0, 19.0, -8.6), reach_l=(-1.0, 19.0, -8.6), elbow_r=8, elbow_l=8, ease='inout_sine')
    c.key(64, B, hips_pos=(0, -1.2, 0), torso=(-3, 0, 0), chest=(-8, 0, 0), head=(-8, 0, 0), reach_r=(1.0, 19.0, -8.6), reach_l=(-1.0, 19.0, -8.6), elbow_r=8, elbow_l=8)
    c.lag(arm_r=.3, arm_l=.3)
    c.view('r', [(0, *FP_OFF_R), (7.6, (9.6, -4.0, -11.6), (12.8, -11.4, -4.2), 66, 'inout_sine'), (9.6, (9.9, -3.8, -11.2), (13.0, -11.2, -4.0), 66, 'inout_sine'), (11, (1.4, -4.4, -11.8), (7.8, -11.4, -5.0), 8, 'in_cubic'), (12.4, (1.3, -4.9, -11.4), (7.8, -11.8, -4.8), 6, 'out_expo'), (34, (1.3, -5.2, -11.2), (7.8, -12, -4.6), 6, 'inout_sine'), (50, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (7.6, (-9.6, -4.0, -11.6), (-12.8, -11.4, -4.2), 66, 'inout_sine'), (9.6, (-9.9, -3.8, -11.2), (-13.0, -11.2, -4.0), 66, 'inout_sine'), (11, (-1.4, -4.4, -11.8), (-7.8, -11.4, -5.0), 8, 'in_cubic'), (12.4, (-1.3, -4.9, -11.4), (-7.8, -11.8, -4.8), 6, 'out_expo'), (34, (-1.3, -5.2, -11.2), (-7.8, -12, -4.6), 6, 'inout_sine'), (50, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [9.6, -.8, 0, 0, 'inout_sine'], [11, .9, 0, 0, 'in_cubic'], [16, 0, 0, 0, 'out_sine']])
    return c


def jutsu_umiwari_miageru():
    """合わせた手をほどき、右の掌を上へ返して雨を受ける(20)。空を見て、落ちてきた鯛へ目を移し(26)、腕を下ろす(56)"""
    c = cast('jutsu_umiwari_miageru', 62, fade=(6, 7))
    B = dict(STAND, **W, foot_r=(2.3, 0, .8, 0, 14), foot_l=(-2.3, 0, -1.0, 0, 6))
    c.key(0, B, hips_pos=(0, -1.2, 0), torso=(-3, 0, 0), chest=(-8, 0, 0), head=(-8, 0, 0), reach_r=(1.0, 19.0, -8.6), reach_l=(-1.0, 19.0, -8.6), elbow_r=8, elbow_l=8)
    c.key(14, B, hips=(0, -6, 0), hips_pos=(0, -.4, 0), torso=(2, 0, 0), chest=(6, -6, 0), head=(26, 6, 0), reach_r=(6.0, 18.6, -8.8), reach_l=(-5.6, 13.0, -1.6), elbow_r=4, elbow_l=6, ease='inout_sine')
    c.hold(14, 19, dict(reach_r=(.1, .3, 0)))
    c.key(26, B, hips=(0, 6, 0), hips_pos=(.3, -.6, 0), torso=(0, 4, 0), chest=(0, 8, 0), head=(-14, 18, 3), reach_r=(6.2, 16.8, -7.6), reach_l=(-5.6, 12.8, -1.4), elbow_r=6, elbow_l=6, ease='inout_sine')
    c.hold(26, 44, dict(head=(1, 2, 0), chest=(1, 1, 0), hips_pos=(0, -.1, 0)))
    c.key(56, STAND, foot_r=(2.2, 0, .4, 0, 10), foot_l=(-2.2, 0, -.4, 0, 6), reach_r=(5.8, 12.6, -1), reach_l=(-5.8, 12.6, -1), reachw_r=.4, reachw_l=.4, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.key(62, STAND, reach_r=(5.8, 12.6, -1), reach_l=(-5.8, 12.6, -1), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.lag(chest=.5, arm_r=.8)
    c.view('r', [(0, *FP_OFF_R), (14, (4.6, -5.4, -12.4), (9.4, -12.6, -5.0), 176, 'inout_sine'), (20, (4.6, -5.2, -12.4), (9.4, -12.4, -5.0), 176, 'inout_sine'), (32, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (62, *FP_OFF_L)])
    return c


# ================================================================ 白糸千条
def jutsu_shiraito():
    """両手を花のように開いて糸を放つ(2.6)。それきり、動かない。右の掌だけが静かに前へ出て(24)、伝ってきた雫を受ける(30)。
    指を閉じ、両の拳を交差させて一気に引き絞る(36)。引いた形のまま、景色が切れ落ちるのを見ない(52)。拳をほどく"""
    c = cast('jutsu_shiraito', 74, fade=(1, 6))
    B = dict(STAND, **W, foot_r=(2.6, 0, 2.0, 0, 26), foot_l=(-2.4, 0, -2.2, 0, 6))
    c.key(0, B, SEAL, hips_pos=(0, -.8, 0), head=(6, 0, 0))
    c.key(1.4, B, hips_pos=(0, -1.6, .2), chest=(-6, 0, 0), head=(10, 0, 0), reach_r=(1.6, 18.6, -5.8), reach_l=(-1.6, 18.6, -5.8), elbow_r=26, elbow_l=26, ease='out_quad')
    # 開く
    c.key(3.2, B, hips=(3, -8, 0), hips_pos=(0, -1.8, .4), torso=(3, -3, 0), chest=(10, -6, 0), head=(2, 14, 0), reach_r=(10.8, 25.4, -6.0), reach_l=(-11.6, 20.0, -5.4), elbow_r=10, elbow_l=14, ease='out_expo')
    c.hold(3.2, 14, dict(reach_r=(-.3, .3, 0), reach_l=(.2, .4, 0), chest=(1, 0, 0), hips_pos=(0, .15, 0)))
    # 雫を迎える掌
    c.key(25, B, hips=(-1, 8, 0), hips_pos=(0, -1.2, -.4), torso=(0, 4, 0), chest=(2, 8, 0), head=(10, -14, 2), reach_r=(3.6, 20.6, -10.6), reach_l=(-9.8, 17.4, -3.0), elbow_r=6, elbow_l=16, ease='inout_sine')
    c.hold(25, 30, dict(reach_r=(0, -.15, 0)))
    c.key(31, B, hips=(-1, 8, 0), hips_pos=(0, -1.35, -.4), torso=(0, 4, 0), chest=(1, 8, 0), head=(13, -14, 2), reach_r=(3.6, 20.0, -10.4), reach_l=(-9.8, 17.4, -3.0), elbow_r=6, elbow_l=16, ease='out_quad')
    # 指を閉じ、前で交差して…
    c.key(34, B, hips=(-5, 14, 0), hips_pos=(0, -2.6, -1.2), torso=(-5, 6, 0), chest=(-10, 12, 0), head=(16, -26, 0), foot_r=(3.0, 1.0, 3.4, -22, 38), foot_l=(-2.6, 0, -4.6, 0, 4), reach_r=(-3.4, 20.4, -10.2), reach_l=(3.2, 18.6, -9.4), elbow_r=20, elbow_l=20, ease='inout_quad')
    # …引く
    c.key(36.2, B, hips=(5, -30, 0), hips_pos=(.2, -3.8, 1.4), torso=(5, -12, 0), chest=(12, -22, -3), head=(6, 60, 0), foot_r=(3.4, 0, 4.4, 0, 48), foot_l=(-2.8, 0, -5.0, 0, 6), reach_r=(8.4, 14.6, 4.4), reach_l=(-9.6, 15.6, .6), elbow_r=30, elbow_l=30, ease='out_expo')
    c.hold(36.2, 52, dict(reach_r=(.2, .2, .4), reach_l=(-.2, .2, .4), chest=(1, -1, 0), hips_pos=(0, -.2, .2)))
    c.key(64, B, hips=(0, -10, 0), hips_pos=(0, -.8, .2), torso=(0, -4, 0), chest=(2, -6, 0), head=(12, 20, 0), reach_r=(6.4, 13.2, -1.6), reach_l=(-6.4, 13.2, -1.6), elbow_r=4, elbow_l=4, ease='inout_sine')
    c.key(74, STAND, reach_r=(5.8, 12.6, -1), reach_l=(-5.8, 12.6, -1), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.lag(chest=.3, arm_r=.5, arm_l=.5)
    c.view('r', [(0, (1.6, -3.6, -10.8), (8.0, -10, -4.4), 10), (1.4, (2.4, -5.2, -9.4), (8.4, -11.4, -3.6), 40, 'out_quad'), (3.2, (8.6, -3.6, -12.4), (12.4, -11.4, -4.6), 150, 'out_expo'), (14, (8.5, -3.4, -12.2), (12.4, -11.2, -4.6), 150, 'inout_sine'), (25, (3.8, -5.0, -12.8), (9.0, -12.6, -5.0), 176, 'inout_sine'), (31, (3.8, -5.4, -12.6), (9.0, -12.8, -5.0), 176, 'inout_sine'),
                 (34, (.4, -4.6, -12.4), (8.2, -11.6, -5.0), 84, 'inout_quad'), (36.2, (10.4, -7.0, -9.0), (14.0, -13.6, -2.0), 84, 'out_expo'), (52, (10.6, -7.2, -8.8), (14.0, -13.8, -2.0), 84, 'inout_sine'), (62, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-1.6, -3.6, -10.8), (-8.0, -10, -4.4), 10), (1.4, (-2.4, -5.2, -9.4), (-8.4, -11.4, -3.6), 40, 'out_quad'), (3.2, (-9.0, -4.8, -12.0), (-12.6, -12.4, -4.6), 150, 'out_expo'), (14, (-8.9, -4.6, -11.8), (-12.6, -12.2, -4.6), 150, 'inout_sine'), (25, (-9.4, -7.4, -11.0), (-12.8, -14.0, -4.0), 130, 'inout_sine'),
                 (31, (-9.4, -7.4, -11.0), (-12.8, -14.0, -4.0), 130), (34, (-.8, -5.8, -11.4), (-8.4, -12.4, -4.4), 84, 'inout_quad'), (36.2, (-10.8, -6.2, -9.4), (-14.0, -13.0, -2.4), 84, 'out_expo'), (52, (-11.0, -6.4, -9.2), (-14.0, -13.2, -2.4), 84, 'inout_sine'), (62, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [3.2, -.8, 0, 0, 'out_expo'], [14, 0, 0, 0, 'inout_sine'], [34, .8, .6, .4, 'inout_quad'], [36.2, -1.2, -1.0, -1.4, 'out_expo'], [52, 0, 0, 0, 'inout_sine']])
    return c


# ================================================================ 海月の衣
def jutsu_kurage():
    """印をほどき、両手で下から水をすくうように持ち上げる(6)。頭の上でふわりと放つと傘がひらく(10)。
    つま先立ちのまま、腕だけが沈んでいく(24)"""
    c = cast('jutsu_kurage', 32, fade=(1, 6))
    B = dict(STAND, **W, foot_r=(2.4, 0, .8, 0, 14), foot_l=(-2.4, 0, -.8, 0, 8))
    c.key(0, B, SEAL, hips_pos=(0, -.8, 0), head=(6, 0, 0))
    c.key(2.6, B, hips=(-4, 0, 0), hips_pos=(0, -3.2, 0), torso=(-5, 0, 0), chest=(-9, 0, 0), head=(-8, 0, 0), reach_r=(5.6, 11.6, -6.4), reach_l=(-5.6, 11.6, -6.4), elbow_r=22, elbow_l=22, ease='inout_quad')
    c.key(7.4, B, hips=(2, 0, 0), hips_pos=(0, .6, .2), torso=(3, 0, 0), chest=(8, 0, 0), head=(22, 0, 0), foot_r=(2.4, 0, .8, -22, 14), foot_l=(-2.4, 0, -.8, -22, 8), reach_r=(3.2, 32.4, -4.6), reach_l=(-3.2, 32.4, -4.6), elbow_r=20, elbow_l=20, ease='inout_sine')
    c.key(11, B, hips=(2, 0, 0), hips_pos=(0, .8, .2), torso=(3, 0, 0), chest=(9, 0, 0), head=(20, 0, 0), foot_r=(2.4, 0, .8, -26, 14), foot_l=(-2.4, 0, -.8, -26, 8), reach_r=(10.6, 28.6, -2.8), reach_l=(-10.6, 28.6, -2.8), elbow_r=10, elbow_l=10, ease='out_cubic')
    c.key(23, B, hips_pos=(0, -.4, 0), chest=(3, 0, 0), head=(6, 0, 0), foot_r=(2.4, 0, .6, 0, 12), foot_l=(-2.4, 0, -.6, 0, 8), reach_r=(9.4, 16.4, -2.6), reach_l=(-9.4, 16.4, -2.6), elbow_r=12, elbow_l=12, ease='inout_sine')
    c.key(32, STAND, reach_r=(5.8, 12.6, -1), reach_l=(-5.8, 12.6, -1), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.lag(chest=.4, arm_r=.9, arm_l=.9)
    c.view('r', [(0, (1.6, -3.6, -10.8), (8.0, -10, -4.4), 10), (2.6, (4.6, -9.6, -10.6), (9.4, -14.4, -3.4), 176, 'inout_quad'), (7.4, (3.0, -1.0, -11.6), (8.8, -9.4, -5.0), 176, 'inout_sine'), (11, (9.6, .4, -11.6), (12.8, -9.4, -5.0), 150, 'out_cubic'), (23, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-1.6, -3.6, -10.8), (-8.0, -10, -4.4), 10), (2.6, (-4.6, -9.6, -10.6), (-9.4, -14.4, -3.4), 176, 'inout_quad'), (7.4, (-3.0, -1.0, -11.6), (-8.8, -9.4, -5.0), 176, 'inout_sine'), (11, (-9.6, .4, -11.6), (-12.8, -9.4, -5.0), 150, 'out_cubic'), (23, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [2.6, .8, 0, 0, 'inout_quad'], [8, -1.6, 0, 0, 'inout_sine'], [22, 0, 0, 0, 'inout_sine']])
    return c


def jutsu_kurage_tadayou():
    """傘に吊られて漂う。膝から下はだらりと、片足ずつ遅れて揺れ、腕は水の中のように浮いて上下する"""
    L = 56
    c = cast('jutsu_kurage_tadayou', L, 'loop', fade=(8, 6))
    import math
    A = {k: v for k, v in AIR.items() if not k.startswith(('arm_', 'forearm_'))}
    for i in range(9):
        p = 2 * math.pi * i / 8
        s, k, m = math.sin(p), math.cos(p), math.sin(p - 1.0)
        c.key(i * L / 8, A, W, hips=(-6 + 3 * k, 4 * s, 2.5 * m), hips_pos=(0, .5 * s, 0), torso=(-3, 0, 0), chest=(2 + 2 * m, -3 * s, -2 * m), head=(8 - 3 * k, 0, 0), leg_r=(16 + 6 * s, 0, 5), shin_r=(-34 - 9 * m, 0, 0), leg_l=(4 - 6 * s, 0, -5), shin_l=(-22 + 8 * m, 0, 0),
              reach_r=(10.6, 21.6 + 1.7 * s, -2.8 + .8 * k), reach_l=(-10.6, 21.6 + 1.7 * m, -2.8 + .8 * s), elbow_r=10, elbow_l=10, ease='inout_sine' if i else 'linear')
    c.lag(arm_r=1.2, arm_l=1.2)
    c.view('r', [(0, *FP_OFF_R), (L, *FP_OFF_R)])
    c.view('l', [(0, *FP_OFF_L), (L, *FP_OFF_L)])
    return c


ALL = [jutsu_umiwari, jutsu_umiwari_aruki, jutsu_umiwari_kashiwade, jutsu_umiwari_miageru, jutsu_shiraito, jutsu_kurage, jutsu_kurage_tadayou]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
