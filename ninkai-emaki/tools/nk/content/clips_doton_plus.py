"""土遁の追加の術だけの動き"""
import math

from ..anim import Clip
from .poses import *


def cast(name, L, loop='once', **kw):
    kw.setdefault('mask', 'auto')
    kw.setdefault('fade', (2, 5))
    return Clip('player/' + name, L, loop, **kw)


SEAL = dict(reach_r=(.9, 19.5, -7.4), reach_l=(-.9, 19.5, -7.4), reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0)

# ================================================================ 国引き
# 綱引きの腰: 左足を前へ突っ張り、右足を後ろに開いて、体ごと後ろへ預ける。両手は綱の上（右手が手前）
TSUNA = dict(STAND, hips=(10, -16, 0), hips_pos=(0, -4.6, 3.2), torso=(6, -6, 0), chest=(4, -8, 0), head=(-4, 30, 0), foot_l=(-3.4, 0, -6.4, 14, 6), foot_r=(4.4, 0, 6.2, 0, 48),
             reach_r=(1.6, 15.6, -7.0), reach_l=(-.8, 16.6, -10.6), reachw_r=1, reachw_l=1, elbow_r=14, elbow_l=10, knee_r=10, knee_l=4)


def jutsu_kunibiki_nage():
    """印から右手で綱の輪を頭上へ二まわし(〜8)、踏み込んで沖へ投げ放つ(10)。伸びていく綱を両手で送り(〜24)、掛かった手ごたえに前へ引かれて踏ん張る(27)"""
    c = cast('jutsu_kunibiki_nage', 40, fade=(1, 6))
    b = dict(STAND, foot_r=(3.4, 0, 2.6, 0, 34), foot_l=(-3.0, 0, -2.2, 0, 4), reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0)
    c.key(0, b, SEAL, hips_pos=(0, -.6, 0), head=(6, 0, 0))
    # 頭上で輪を回す: 手は小さく、腰が先に回る
    for i, t in enumerate((1.8, 3.6, 5.4, 7.2)):
        a = i * math.pi / 2 * 1.0 + .4
        x, z = 3.0 * math.cos(a * 2), 3.0 * math.sin(a * 2)
        c.key(t, b, hips=(0, 10 * math.cos(a * 2), 0), hips_pos=(.5 * math.cos(a * 2), -1.4 - .3 * i, .6), torso=(3, 4 * math.cos(a * 2), 0), chest=(8, 12 * math.cos(a * 2 - .5), 3 * math.sin(a * 2)), head=(6, -14 * math.cos(a * 2), 0),
              reach_r=(4.4 + x, 32.6, -2.0 + z), reach_l=(-6.4, 17.4, -6.4), elbow_r=20, elbow_l=20, ease='inout_sine')
    # 引いて
    c.key(8.8, b, hips=(4, -34, 0), hips_pos=(.4, -2.6, 2.4), torso=(6, -12, 0), chest=(12, -26, 0), head=(0, 58, 0), foot_r=(3.8, 0, 4.4, 0, 50), foot_l=(-3.0, .8, -3.0, 10, 6), reach_r=(7.6, 28.0, 6.0), reach_l=(-3.0, 20.6, -10.4), elbow_r=30, elbow_l=0, ease='out_cubic')
    # 投げる
    c.key(10.6, b, hips=(-10, 30, 0), hips_pos=(-.2, -3.4, -4.4), torso=(-10, 12, 0), chest=(-14, 28, 0), head=(26, -56, 0), foot_r=(3.6, 0, 6.2, -30, 40), foot_l=(-2.8, 0, -8.6, 0, 6), reach_r=(3.6, 22.6, -15.2), reach_l=(-8.0, 13.4, 1.6), elbow_r=0, elbow_l=24, ease='out_expo')
    c.key(13, b, hips=(-11, 26, 0), hips_pos=(-.2, -3.9, -4.6), torso=(-12, 10, 0), chest=(-16, 22, 0), head=(30, -50, 0), foot_r=(3.6, 0, 6.2, -30, 40), foot_l=(-2.8, 0, -8.6, 0, 6), reach_r=(1.6, 18.0, -15.0), reach_l=(-6.6, 13.0, -2.6), elbow_l=20, ease='out_sine')
    # 走る綱を両手の中で送る
    g = dict(b, hips=(-3, -4, 0), hips_pos=(0, -2.8, -1.4), torso=(-3, 0, 0), chest=(-4, 0, 0), head=(12, 4, 0), foot_r=(3.8, 0, 5.0, -6, 44), foot_l=(-3.0, 0, -7.0, 0, 6), elbow_r=16, elbow_l=12)
    c.key(17, g, reach_r=(1.8, 16.6, -9.2), reach_l=(-1.0, 18.4, -13.0), ease='inout_sine')
    c.key(20.5, g, reach_r=(1.2, 17.6, -12.0), reach_l=(-1.4, 16.8, -9.4), hips_pos=(0, -3.1, -1.6), ease='inout_sine')
    c.key(24, g, reach_r=(1.8, 16.8, -9.6), reach_l=(-1.0, 18.0, -12.6), hips_pos=(0, -3.0, -1.2), chest=(-2, 0, 0), ease='inout_sine')
    # 掛かった。ぐいと持っていかれ、踵で踏みとどまる
    c.key(26.4, g, hips=(-14, 0, 0), hips_pos=(0, -3.2, -3.6), torso=(-10, 0, 0), chest=(-12, 0, 0), head=(30, 0, 0), reach_r=(1.0, 19.2, -13.6), reach_l=(-.8, 19.8, -16.4), ease='out_expo')
    c.key(31, TSUNA, hips_pos=(0, -5.4, 4.0), hips=(14, -16, 0), ease='out_cubic')
    c.key(40, TSUNA, ease='inout_sine')
    for q, s in (('r', 1), ('l', -1)):
        pass
    c.view('r', [(0, (1.6, -3.6, -10.8), (8, -10, -4.4), 10), (2, (6.4, 4.4, -9), (11, -5, -4), 30, 'inout_sine'), (4, (8.4, 5.8, -8), (12, -4, -3), 30, 'inout_sine'), (6, (6.2, 5.0, -10), (11, -5, -4), 30, 'inout_sine'), (8.6, (10.6, 1.0, -5.6), (14, -7, 0), 30, 'inout_sine'),
                 (10.4, (4.2, -3.8, -14.4), (8.6, -9.6, -6), 60, 'out_expo'), (14, (3.4, -8.2, -13.2), (8.4, -14, -5), 84, 'out_sine'), (17, (3.0, -8.8, -9.6), (8, -14.6, -3), 84, 'inout_sine'), (20.5, (2.8, -8.2, -12.6), (8, -14, -5), 84, 'inout_sine'), (24, (3.0, -8.8, -9.8), (8, -14.6, -3), 84, 'inout_sine'),
                 (26.4, (2.0, -6.2, -14.8), (7.4, -12, -6), 84, 'out_expo'), (31, (3.2, -9.2, -8.8), (8.4, -15, -2.4), 84, 'out_cubic'), (40, (3.0, -8.8, -9.4), (8.2, -14.6, -3), 84, 'inout_sine')])
    c.view('l', [(0, (-1.6, -3.6, -10.8), (-8, -10, -4.4), 10), (2.4, (-8, -11, -8), (-11, -17, -3), 40, 'inout_sine'), (8.6, (-4.6, -7.0, -12.0), (-9, -13, -4.6), 60, 'inout_sine'), (10.6, (-9.6, -11, -8), (-12, -17, -3), 60, 'out_cubic'), (15, (-2.6, -7.6, -13.6), (-8, -13.6, -5.4), 84, 'inout_sine'),
                 (17, (-2.4, -7.6, -13.4), (-8, -13.4, -5.4), 84, 'inout_sine'), (20.5, (-2.6, -8.4, -10.0), (-8, -14.2, -3), 84, 'inout_sine'), (24, (-2.4, -7.6, -13.2), (-8, -13.4, -5.4), 84, 'inout_sine'), (26.4, (-2.0, -5.6, -16.4), (-7.4, -11.4, -7), 84, 'out_expo'), (31, (-2.6, -7.8, -12.0), (-8.2, -13.8, -4), 84, 'out_cubic'), (40, (-2.5, -7.6, -12.4), (-8.1, -13.6, -4.4), 84, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [8.6, -.8, -1.2, .6, 'inout_sine'], [10.6, 1.8, 1.0, -.6, 'out_expo'], [24, 0, 0, 0, 'inout_sine'], [26.4, 2.4, 0, 0, 'out_expo'], [31, -1.2, 0, 0, 'out_cubic'], [40, 0, 0, 0]])
    return c


def jutsu_kunibiki_hold():
    """張った綱に体を預けて堪える。一まわり 32tick"""
    c = cast('jutsu_kunibiki_hold', 32, 'loop', fade=(4, 4))
    for t, k in ((0, 0), (8, 1), (16, 0), (24, 1), (32, 0)):
        c.key(t, TSUNA, hips_pos=(0, -4.6 - .35 * k, 3.2 - .5 * k), chest=(4 - 3 * k, -8, 0), reach_r=(1.6, 15.6 + .2 * k, -7.0 - .8 * k), reach_l=(-.8, 16.6 + .2 * k, -10.6 - .8 * k), ease='inout_sine')
    c.tremble(.35)
    c.view('r', [(0, (3.0, -8.8, -9.4), (8.2, -14.6, -3), 84), (16, (2.9, -8.6, -9.9), (8.2, -14.4, -3.2), 84, 'inout_sine'), (32, (3.0, -8.8, -9.4), (8.2, -14.6, -3), 84, 'inout_sine')])
    c.view('l', [(0, (-2.5, -7.6, -12.4), (-8.1, -13.6, -4.4), 84), (16, (-2.4, -7.4, -12.9), (-8.1, -13.4, -4.6), 84, 'inout_sine'), (32, (-2.5, -7.6, -12.4), (-8.1, -13.6, -4.4), 84, 'inout_sine')])
    return c


def jutsu_kunibiki_hiku():
    """一引き。前へのめって綱の先を掴み直し(3)、脚・腰・背の順に後ろへ倒れ込んで引き寄せる(6.5)。踵が土を掘り、引いた綱は腰の脇へ"""
    c = cast('jutsu_kunibiki_hiku', 15, fade=(1.2, 4))
    c.key(0, TSUNA, hips=(4, -12, 0), hips_pos=(0, -4.8, 2.0), chest=(-2, -6, 0), reach_r=(1.4, 16.2, -9.0), reach_l=(-.8, 17.2, -12.6))
    c.key(2.8, TSUNA, hips=(-16, 10, 0), hips_pos=(0, -5.4, -2.0), torso=(-10, 6, 0), chest=(-16, 14, 0), head=(32, -26, 0), foot_r=(4.4, 0, 6.2, -20, 48), reach_r=(.4, 17.8, -16.6), reach_l=(-1.6, 17.2, -13.0), elbow_r=4, elbow_l=20, ease='inout_quad')
    c.key(6.2, TSUNA, hips=(24, -30, 0), hips_pos=(0, -7.0, 5.6), torso=(12, -12, 0), chest=(12, -22, 0), head=(-16, 56, 0), foot_l=(-3.4, .4, -6.8, 26, 6), foot_r=(4.8, 0, 7.4, 0, 52), reach_r=(6.0, 12.4, 1.0), reach_l=(1.4, 14.2, -4.0), elbow_r=36, elbow_l=26, ease='out_expo')
    c.hold(6.2, 9.4, dict(hips_pos=(0, -.3, .4), chest=(2, 0, 0)))
    c.key(15, TSUNA, ease='inout_sine')
    c.lag(chest=.3, head=.6)
    c.view('r', [(0, (3.0, -8.4, -10.4), (8.2, -14.2, -3.6), 84), (2.7, (1.6, -5.8, -16.2), (7.2, -11.8, -7), 84, 'inout_quad'), (6.0, (6.4, -11.6, -6.0), (11.4, -16.6, 0), 80, 'out_expo'), (9.4, (6.6, -11.8, -5.8), (11.6, -16.8, 0), 80, 'out_sine'), (15, (3.0, -8.8, -9.4), (8.2, -14.6, -3), 84, 'inout_sine')])
    c.view('l', [(0, (-2.4, -7.4, -13.0), (-8.1, -13.4, -4.8), 84), (2.7, (-2.6, -6.6, -14.0), (-8, -12.6, -5.8), 84, 'inout_quad'), (6.0, (-.6, -9.4, -9.4), (-7.2, -15.4, -3), 84, 'out_expo'), (9.4, (-.6, -9.6, -9.2), (-7.2, -15.6, -3), 84, 'out_sine'), (15, (-2.5, -7.6, -12.4), (-8.1, -13.6, -4.4), 84, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [2.8, 2.2, .6, 0, 'inout_quad'], [6.2, -2.6, -.8, .8, 'out_expo'], [15, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [2.8, 0, -.4, -1.4, 'inout_quad'], [6.2, 0, -1.0, 2.4, 'out_expo'], [15, 0, 0, 0, 'inout_sine']])
    return c


def jutsu_kunibiki_seou():
    """最後の一引き。綱の下をくぐって背を向け(4)、右の肩に担いで低く一歩、二歩(8, 12)、膝が地に着くまで前へ引き落とす(16)。背後で国が乗り上げる間、そのまま動かない(〜42)"""
    c = cast('jutsu_kunibiki_seou', 62, fade=(1.5, 6))
    # 綱は右肩から前へ下りて、胸の前で両手が握る
    k = dict(STAND, reach_r=(2.0, 15.4, -7.6), reach_l=(.4, 12.6, -8.4), reachw_r=1, reachw_l=1, elbow_r=24, elbow_l=20)
    c.key(0, TSUNA, hips=(-6, 0, 0), hips_pos=(0, -5.0, 0), chest=(-8, 0, 0), reach_r=(.6, 17.6, -13.6), reach_l=(-1.4, 17.0, -11.6))
    c.key(2.2, k, hips=(-6, 86, 0), hips_pos=(0, -5.6, -.6), torso=(-6, 10, 0), chest=(-8, 14, 0), head=(4, -18, 0), foot_r=(3.4, 0, 1.6, 0, 100), foot_l=(-1.6, 1.0, -3.0, 0, 80), reach_r=(3.4, 21.6, -5.4), reach_l=(1.2, 17.4, -8.0), ease='inout_quad')
    c.key(4.6, k, hips=(-20, 180, 0), hips_pos=(0, -5.8, 1.4), torso=(-14, 0, 0), chest=(-16, 0, 0), head=(22, 0, 0), foot_r=(-3.2, 0, 3.4, 0, 186), foot_l=(3.2, 0, -2.6, -24, 176), ease='out_cubic')
    # 二歩。体は綱に釣られて前へ倒れたまま
    c.key(8.4, k, hips=(-30, 172, 0), hips_pos=(0, -6.4, 3.4), torso=(-18, 0, 0), chest=(-20, -8, 0), head=(30, 0, 0), foot_r=(-3.2, 0, 2.6, -30, 186), foot_l=(3.0, 0, 7.6, 0, 176), reach_r=(1.8, 14.8, -8.2), ease='inout_sine')
    c.key(12.2, k, hips=(-34, 188, 0), hips_pos=(0, -7.0, 5.6), torso=(-20, 0, 0), chest=(-22, 8, 0), head=(34, 0, 0), foot_r=(-3.4, 0, 11.4, 0, 186), foot_l=(3.0, 0, 6.6, -34, 176), reach_r=(1.4, 14.0, -8.8), ease='inout_sine')
    # 引き落とす
    D = dict(k, hips=(-44, 180, 0), hips_pos=(0, -9.2, 7.6), torso=(-22, 0, 0), chest=(-26, 0, 0), head=(26, 0, 0), foot_r=(-3.4, 0, 12.6, 0, 186), foot_l=(2.8, .6, 1.2, -66, 178), reach_r=(1.0, 9.4, -9.6), reach_l=(-.8, 7.2, -10.2), knee_r=8)
    c.key(16, D, ease='in_cubic')
    c.key(18, D, hips_pos=(0, -9.9, 7.8), chest=(-30, 0, 0), ease='out_cubic')
    c.hold(18, 40, dict(chest=(3, 0, 0), hips_pos=(0, .3, 0), head=(3, 0, 0)))
    c.key(48, k, hips=(-14, 180, 0), hips_pos=(0, -4.4, 5.4), torso=(-8, 0, 0), chest=(-8, 0, 0), head=(14, 0, 0), foot_r=(-3.2, 0, 9.0, 0, 186), foot_l=(2.8, 0, 2.6, -20, 176), reach_r=(1.4, 16.0, -7.8), reach_l=(-.6, 14.0, -8.2), ease='inout_sine')
    c.key(62, k, hips=(-6, 180, 0), hips_pos=(0, -2.6, 5.0), chest=(-4, 0, 0), head=(6, 0, 0), foot_r=(-3.2, 0, 8.2, 0, 186), foot_l=(2.8, 0, 2.8, 0, 176), reach_r=(1.4, 16.4, -7.6), reach_l=(-.6, 14.4, -8.0), ease='inout_sine')
    c.tremble(.7, 4, 17)
    # 一人称は背を向けず、両脇へ深く引き絞る
    for q, s in (('r', 1), ('l', -1)):
        d = 0 if s > 0 else 1.2
        c.view(q, [(0, (2.6 * s, -7.0, -13.0 - d), (8 * s, -13, -5), 84), (3, (1.6 * s, -4.6, -16.4 - d), (7.2 * s, -11, -7), 84, 'inout_quad'), (8, (4.4 * s, -8.0, -11.6 - d), (9.6 * s, -14, -3), 84, 'inout_sine'), (12, (5.4 * s, -9.4, -9.6 - d), (10.6 * s, -15.4, -1.6), 84, 'inout_sine'),
                   (16, (6.8 * s, -11.8, -7.6 - d), (11.6 * s, -17, -.4), 80, 'in_cubic'), (40, (6.6 * s, -11.6, -8.0 - d), (11.6 * s, -16.8, -.4), 80, 'out_sine'), (54, *(FP_OFF_R if s > 0 else FP_OFF_L), 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [3, 2.0, 0, 0, 'inout_quad'], [12, -1.4, 0, .4, 'inout_sine'], [16, -2.8, 0, -.4, 'in_cubic'], [30, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [3, 0, -.3, -1.4, 'inout_quad'], [16, 0, -2.0, 3.0, 'in_cubic'], [40, 0, -1.4, 2.0, 'inout_sine'], [54, 0, 0, 0, 'inout_sine']])
    return c


def jutsu_kunibiki_musubu():
    """右手の大杭へ綱を回し掛けて(6)締め(11)、もう一巻き(17)、杭に足を掛けて反り返り、締め上げる(23)。掌でぽんと杭を叩き(33)、腰に手を当てて静まった海を眺める(42〜)"""
    c = cast('jutsu_kunibiki_musubu', 74, fade=(4, 8))
    b = dict(STAND, foot_r=(3.6, 0, 1.0, 0, -30), foot_l=(-3.2, 0, 2.6, 0, 0), reachw_r=1, reachw_l=1, elbow_r=10, elbow_l=10)
    c.key(0, b, hips=(-6, -20, 0), hips_pos=(0, -2.8, .6), chest=(-6, -14, 0), head=(6, 0, 0), reach_r=(6.0, 18.0, -6.0), reach_l=(1.0, 15.0, -8.0))
    c.key(5.4, b, hips=(-8, -52, 0), hips_pos=(.4, -2.6, -.4), torso=(-6, -14, 0), chest=(-6, -30, 0), head=(6, 26, 0), foot_l=(-1.2, 0, -4.0, 0, -40), reach_r=(3.0, 21.6, -12.6), reach_l=(-4.6, 17.0, -9.6), ease='inout_sine')
    c.key(10.4, b, hips=(8, -44, 0), hips_pos=(-.8, -4.0, 1.4), torso=(4, -8, 0), chest=(8, -14, 0), head=(-4, 10, 0), foot_l=(-1.2, 0, -4.0, 0, -40), reach_r=(3.4, 14.4, -5.4), reach_l=(-3.6, 14.8, -4.8), elbow_r=34, elbow_l=34, ease='out_expo')
    c.key(16, b, hips=(-8, -52, 0), hips_pos=(.4, -2.8, -.4), torso=(-6, -14, 0), chest=(-8, -30, 0), head=(8, 26, 0), foot_l=(-1.2, 0, -4.0, 0, -40), reach_r=(2.0, 17.6, -13.0), reach_l=(-5.0, 19.0, -9.0), ease='inout_sine')
    # 足を掛けて締め上げる
    c.key(20, b, hips=(4, -56, 0), hips_pos=(-1.4, -2.0, 2.0), torso=(2, -8, 0), chest=(2, -10, 0), head=(4, 6, 0), foot_r=(8.4, 6.0, -5.6, 40, -56), foot_l=(-1.8, 0, 2.6, 0, -30), reach_r=(3.0, 17.0, -8.0), reach_l=(-3.2, 17.4, -8.0), ease='inout_quad')
    c.key(23.2, b, hips=(22, -56, 0), hips_pos=(-3.4, -4.2, 5.4), torso=(12, -8, 0), chest=(16, -8, 0), head=(-10, 4, 0), foot_r=(8.4, 6.0, -5.6, 40, -56), foot_l=(-1.8, 0, 2.6, 0, -30), reach_r=(2.6, 13.6, -4.6), reach_l=(-2.6, 13.6, -4.6), elbow_r=40, elbow_l=40, ease='out_expo')
    c.hold(23.2, 27, dict(hips_pos=(-.2, -.2, .3)))
    c.key(31, b, hips=(0, -44, 0), hips_pos=(0, -.8, .4), chest=(2, -14, 0), head=(4, 6, 0), foot_r=(3.4, 0, .6, 0, -40), foot_l=(-2.4, 0, 1.6, 0, -20), reach_r=(6.0, 23.6, -4.0), reach_l=(-6.0, 13.0, -1.0), elbow_r=24, elbow_l=30, ease='inout_sine')
    c.key(33, b, hips=(-3, -52, 0), hips_pos=(.4, -1.0, -.4), chest=(-2, -28, 0), head=(6, 20, 0), foot_r=(3.4, 0, .6, 0, -40), foot_l=(-2.4, 0, 1.6, 0, -20), reach_r=(3.4, 21.0, -12.0), reach_l=(-6.2, 13.0, -1.0), elbow_r=4, elbow_l=30, ease='out_expo')
    c.hold(33, 36, dict(reach_r=(0, .3, .3)))
    # 腰に手を当てて、沖を見る
    E = dict(STAND, hips=(0, -8, 0), hips_pos=(0, -.3, 0), chest=(7, -4, 0), head=(2, 10, 0), foot_r=(3.6, 0, .8, 0, 26), foot_l=(-3.6, 0, -.6, 0, 18), reach_r=(5.6, 12.6, -1.4), reach_l=(-5.6, 12.6, -1.4), reachw_r=1, reachw_l=1, elbow_r=62, elbow_l=62)
    c.key(44, E, ease='inout_sine')
    c.hold(44, 66, dict(chest=(1.6, 0, 0), hips_pos=(0, .15, 0)))
    c.key(74, STAND, reach_r=(5.0, 12.0, -1.0), reach_l=(-5.0, 12.0, -1.0), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.view('r', [(0, *FP_OFF_R), (5.4, (7.8, -4.4, -14.4), (11, -11, -5), 60, 'inout_sine'), (10.4, (6.6, -8.4, -8.0), (11, -14.6, -1), 80, 'out_expo'), (16, (6.6, -5.6, -14.8), (10.4, -12, -5.4), 60, 'inout_sine'), (20, (6.0, -7.0, -11), (10.6, -13, -3), 80, 'inout_quad'), (23.2, (6.8, -10.2, -6.4), (11.4, -16, 0), 80, 'out_expo'),
                 (28, (9.4, -4.0, -9.6), (13, -11, -3), 20, 'inout_sine'), (32.8, (8.2, -3.4, -15.2), (11.8, -10.6, -6), 0, 'out_expo'), (36, (8.2, -3.6, -15.0), (11.8, -10.8, -6), 0), (44, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (5.4, (-.6, -8.6, -13.0), (-7, -14, -4), 80, 'inout_sine'), (10.4, (-1.6, -9.0, -8.6), (-8, -15, -2), 80, 'out_expo'), (16, (.4, -8.0, -13.6), (-6.4, -13.8, -4.6), 80, 'inout_sine'), (23.2, (-2.4, -10.4, -6.8), (-8.6, -16, -1), 80, 'out_expo'), (30, *FP_OFF_L, 'inout_sine')])
    return c


# ================================================================ 将棋倒し
def jutsu_shougidaoshi():
    """印から右手を高く掲げ、駒を打つように振り下ろす(5)。立ち並ぶ間、開いた手を前へ流して列を送り(〜18)、一歩出て、掌で最初の一枚をとんと押す(24)。押した手を残し(30)、腕を組んで見届ける(40〜)"""
    c = cast('jutsu_shougidaoshi', 92, fade=(1, 8))
    b = dict(STAND, reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0)
    c.key(0, b, SEAL, hips_pos=(0, -.6, 0), head=(6, 0, 0))
    c.key(2.4, b, hips=(4, 16, 0), hips_pos=(0, -.4, .8), torso=(4, 6, 0), chest=(8, 12, 0), head=(8, -26, 0), foot_r=(3.2, 0, 2.4, 0, 32), foot_l=(-2.8, 0, -2.0, 0, 4), reach_r=(6.4, 33.0, -1.0), reach_l=(-4.6, 14.6, -6.0), elbow_r=20, elbow_l=20, ease='out_cubic')
    c.key(4.6, b, hips=(-10, -14, 0), hips_pos=(0, -3.0, -1.6), torso=(-10, -6, 0), chest=(-14, -14, 0), head=(24, 28, 0), foot_r=(3.2, 0, 3.4, -10, 32), foot_l=(-2.8, 0, -4.0, 0, 4), reach_r=(3.0, 13.4, -14.0), reach_l=(-7.2, 12.0, 1.0), elbow_r=0, elbow_l=26, ease='out_expo')
    c.hold(4.6, 7.4, dict(hips_pos=(0, .3, 0)))
    # 列を送る: 掌を伏せて、前へ、外へ
    c.key(13, b, hips=(-3, -8, 0), hips_pos=(0, -1.4, -.8), torso=(-3, 0, 0), chest=(-4, -14, 0), head=(6, 18, 0), foot_r=(3.2, 0, 3.0, 0, 30), foot_l=(-2.8, 0, -3.4, 0, 4), reach_r=(2.6, 20.6, -15.6), reach_l=(-6.4, 12.6, -.6), elbow_r=10, elbow_l=24, ease='inout_sine')
    c.key(18.6, b, hips=(0, 20, 0), hips_pos=(0, -1.2, .4), torso=(2, 8, 0), chest=(4, 20, 0), head=(2, -44, 0), foot_r=(3.2, 0, 3.0, 0, 34), foot_l=(-2.8, 0, -3.4, 0, 4), reach_r=(8.6, 21.0, -5.4), reach_l=(-2.6, 15.0, -9.0), elbow_r=30, elbow_l=10, ease='inout_sine')
    # とん、と押す
    c.key(21, b, hips=(2, 26, 0), hips_pos=(0, -1.6, 1.0), torso=(4, 10, 0), chest=(6, 24, 0), head=(0, -54, 0), foot_r=(3.2, 0, 3.0, 0, 34), foot_l=(-2.8, 1.4, -4.4, 12, 4), reach_r=(6.8, 20.0, -1.0), reach_l=(-2.0, 17.0, -10.4), elbow_r=34, elbow_l=6, ease='inout_quad')
    c.key(24, b, hips=(-8, -24, 0), hips_pos=(0, -2.6, -4.4), torso=(-8, -10, 0), chest=(-8, -24, 0), head=(16, 54, 0), foot_r=(3.4, 0, 3.6, -26, 36), foot_l=(-2.6, 0, -7.4, 0, 4), reach_r=(1.4, 22.0, -18.0), reach_l=(-7.4, 13.0, 1.6), elbow_r=0, elbow_l=30, ease='out_expo')
    c.hold(24, 31, dict(hips_pos=(0, .1, -.4), reach_r=(0, .1, -.5)))
    # 腕を組む
    K = dict(STAND, hips=(0, 0, 0), hips_pos=(0, -.4, 0), torso=(1, 0, 0), chest=(4, 0, 0), head=(0, 0, 0), foot_r=(3.4, 0, .6, 0, 22), foot_l=(-3.4, 0, -.4, 0, 14), reachw_r=1, reachw_l=1)
    c.key(40, K, reach_r=(-3.4, 18.6, -5.2), reach_l=(3.4, 17.0, -6.4), elbow_r=34, elbow_l=34, ease='inout_sine')
    c.hold(40, 80, dict(chest=(1.4, 0, 0), hips_pos=(0, .15, 0), head=(5, 0, 0)))
    c.key(92, STAND, reachw_r=0, reachw_l=0, reach_r=(5, 12, -1), reach_l=(-5, 12, -1), elbow_r=0, elbow_l=0, ease='inout_sine')
    c.view('r', [(0, (1.6, -3.6, -10.8), (8, -10, -4.4), 10), (2.4, (7.4, 3.0, -9.4), (11.4, -5.4, -4), 40, 'out_cubic'), (4.6, (5.0, -7.4, -13.4), (9.4, -13.6, -5), 88, 'out_expo'), (7.4, (5.0, -7.2, -13.4), (9.4, -13.4, -5), 88), (13, (4.6, -6.4, -15.6), (9.2, -12.6, -7), 88, 'inout_sine'),
                 (18.6, (9.4, -6.6, -12.0), (13, -13, -4), 70, 'inout_sine'), (21, (8.0, -7.0, -8.0), (12.4, -13.4, -1), 20, 'inout_quad'), (24, (4.4, -4.2, -17.6), (8.8, -10.6, -9), 4, 'out_expo'), (31, (4.4, -4.4, -17.6), (8.8, -10.8, -9), 4, 'out_sine'), (40, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-1.6, -3.6, -10.8), (-8, -10, -4.4), 10), (3, (-8.4, -9.6, -9), (-12, -15.6, -2), 60, 'inout_sine'), (18.6, (-6.6, -9.4, -11), (-11, -15.4, -3), 80, 'inout_sine'), (24, *FP_OFF_L, 'out_cubic')])
    c.cam(rot=[[0, 0, 0, 0], [2.4, -1.0, 0, 0, 'out_cubic'], [4.6, 1.8, 0, 0, 'out_expo'], [9, 0, 0, 0, 'inout_sine'], [21, -.4, -.8, 0, 'inout_sine'], [24, 1.2, .6, 0, 'out_expo'], [31, 0, 0, 0, 'inout_sine']])
    return c


# ================================================================ 土俵・四股踏み
def jutsu_dohyou():
    """両掌を地に打つ(1.6) → 立ちながら塩を大きくまく(10) → 腰を割って右足を高く上げ(20)、踏む(24) → 左(36→40) → 右(52→56) → 腰を割ったまま両手を膝に(58〜) → 構えへ"""
    c = cast('jutsu_dohyou', 74, fade=(1, 7))
    b = dict(STAND, reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0)
    c.key(0, b, SEAL, hips_pos=(0, -1.0, 0), head=(6, 0, 0))
    c.key(1.8, b, hips=(-34, 0, 0), hips_pos=(0, -7.6, 1.4), torso=(-22, 0, 0), chest=(-16, 0, 0), head=(46, 0, 0), foot_r=(4.4, 0, 1.4, 0, 34), foot_l=(-4.4, 0, 1.0, 0, 34), reach_r=(3.4, .8, -10.0), reach_l=(-3.4, .8, -10.0), elbow_r=30, elbow_l=30, ease='out_expo')
    c.hold(1.8, 4.4, dict(hips_pos=(0, .4, 0)))
    # 塩: 右手を後ろの下から、前の上へ
    c.key(7.6, b, hips=(0, -26, 0), hips_pos=(0, -2.2, 1.4), torso=(2, -10, 0), chest=(4, -24, 0), head=(-2, 52, 0), foot_r=(4.0, 0, 3.0, 0, 44), foot_l=(-3.2, 0, -2.6, 0, 8), reach_r=(9.0, 9.0, 7.0), reach_l=(-5.0, 15.0, -7.0), elbow_r=20, elbow_l=20, ease='inout_quad')
    c.key(10.6, b, hips=(4, 22, 0), hips_pos=(0, -.6, -1.8), torso=(6, 10, 0), chest=(12, 22, 0), head=(4, -48, 0), foot_r=(3.8, 1.0, 3.6, -16, 40), foot_l=(-3.2, 0, -4.2, 0, 8), reach_r=(6.4, 33.4, -8.0), reach_l=(-7.4, 12.0, 1.6), elbow_r=10, elbow_l=24, ease='out_expo')
    # 腰を割る形。両手は膝の上
    W = dict(STAND, hips=(-12, 0, 0), hips_pos=(0, -6.4, 1.2), torso=(-8, 0, 0), chest=(-4, 0, 0), head=(20, 0, 0), foot_r=(7.6, 0, .4, 0, 46), foot_l=(-7.6, 0, .4, 0, 46), reach_r=(8.4, 7.6, -5.0), reach_l=(-8.4, 7.6, -5.0), reachw_r=1, reachw_l=1, elbow_r=34, elbow_l=34)
    c.key(14.6, W, ease='inout_sine')
    def step(t0, t1, side):
        """片足に乗って、もう片足を横へ高く。上げきった所で一瞬とまり、落とす"""
        m = side
        up = dict(W, hips=(-2, 0, 27 * m), hips_pos=(-6.2 * m, -1.2, .4), torso=(-2, 0, -4 * m), chest=(0, 0, -8 * m), head=(8, 0, -12 * m))
        q, z = ('r', 'l') if m > 0 else ('l', 'r')
        up['foot_' + z] = (-6.6 * m, 0, .4, 0, 40)
        up['foot_' + q] = (12.6 * m, 13.6, -1.0, -8, 40)
        up['reach_' + z] = (-9.0 * m, 8.6, -4.0)
        up['reach_' + q] = (12.2 * m, 17.4, -4.6)
        c.key(t0, up, ease='inout_sine')
        c.key(t0 + 1.8, up, hips=(-2, 0, 29 * m), hips_pos=(-6.4 * m, -1.0, .4), ease='out_sine')
        c.key(t1, W, hips_pos=(1.0 * m, -7.0, .8), head=(22, 0, 0), ease='in_cubic')
        c.key(t1 + 1.4, W, hips_pos=(.6 * m, -8.2, 1.0), hips=(-16, 0, 0), torso=(-12, 0, 0), chest=(-8, 0, 0), head=(32, 0, 0), ease='out_expo')
        c.key(t1 + 5, W, ease='inout_sine')
    step(20, 24, 1)
    step(36, 40, -1)
    step(52, 56, 1)
    c.hold(61, 66, dict(hips_pos=(0, .3, 0)))
    c.key(74, STAND, reachw_r=0, reachw_l=0, reach_r=(5, 12, -1), reach_l=(-5, 12, -1), elbow_r=0, elbow_l=0, ease='inout_sine')
    KR, KL = ((8.4, -11.0, -10.0), (12.4, -16, -2), 60), ((-8.4, -11.0, -10.0), (-12.4, -16, -2), 60)
    c.view('r', [(0, (1.6, -3.6, -10.8), (8, -10, -4.4), 10), (1.8, (4.4, -9.2, -12.0), (8.6, -13.0, -4.4), 80, 'out_expo'), (7.6, (11, -9, -6), (14, -14, 0), 60, 'inout_sine'), (10.6, (6.4, 2.0, -12.4), (11, -6, -5), 40, 'out_expo'), (15, *KR, 'inout_sine'),
                 (21, (10.6, -6.6, -10.4), (14.6, -11, -3), 60, 'inout_sine'), (24, (8.2, -12.2, -9.6), (12.4, -17, -2), 60, 'in_cubic'), (29, *KR, 'out_sine'), (53, (10.6, -6.6, -10.4), (14.6, -11, -3), 60, 'inout_sine'), (56, (8.2, -12.2, -9.6), (12.4, -17, -2), 60, 'in_cubic'), (61, *KR, 'out_sine'), (72, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-1.6, -3.6, -10.8), (-8, -10, -4.4), 10), (1.8, (-4.4, -9.2, -12.0), (-8.6, -13.0, -4.4), 80, 'out_expo'), (7.6, (-9, -11, -8), (-13, -16, -2), 60, 'inout_sine'), (15, *KL, 'inout_sine'),
                 (37, (-10.6, -6.6, -10.4), (-14.6, -11, -3), 60, 'inout_sine'), (40, (-8.2, -12.2, -9.6), (-12.4, -17, -2), 60, 'in_cubic'), (45, *KL, 'out_sine'), (72, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.8, 2.4, 0, 0, 'out_expo'], [7, 0, 0, 0, 'inout_sine'], [10.6, -.8, .8, 0, 'out_expo'], [15, 0, 0, 0, 'inout_sine'], [21, 0, 0, -2.6, 'inout_sine'], [24, 1.6, 0, .4, 'in_cubic'], [29, 0, 0, 0, 'out_sine'], [37, 0, 0, 2.6, 'inout_sine'], [40, 1.6, 0, -.4, 'in_cubic'], [45, 0, 0, 0, 'out_sine'], [53, 0, 0, -3.0, 'inout_sine'], [56, 2.2, 0, .5, 'in_cubic'], [61, 0, 0, 0, 'out_sine']])
    return c


def jutsu_kochuu():
    """壺を捏ねるように両手を回して土から立てる(〜7)。両の掌を敵へ突き出し、吸い込みに震える(〜18)。頭上から掌で蓋を叩く(21)。
    かがんで抱え上げ(31〜36)、三度振る(41・48・55)。体ごと後ろへ引いて(59)、放る(63)。"""
    c = cast('jutsu_kochuu', 84, fade=(1, 6))
    b = dict(STAND, foot_r=(3.6, 0, 2.8, 0, 32), foot_l=(-3.2, 0, -2.6, 0, 6), reachw_r=1, reachw_l=1, elbow_r=10, elbow_l=10)
    c.key(0, b, SEAL, hips_pos=(0, -.8, 0), head=(6, 0, 0))
    # 捏ねる: 右手と左手が、低い所で互い違いに輪を描いて上がる
    c.key(2.4, b, hips=(-10, 6, 0), hips_pos=(0, -4.2, -.6), torso=(-12, 4, 0), chest=(-12, 6, 0), head=(16, -8, 0), reach_r=(6.0, 9.6, -9.6), reach_l=(-3.6, 13.4, -12.0), ease='inout_sine')
    c.key(4.8, b, hips=(-6, -6, 0), hips_pos=(0, -2.8, -.6), torso=(-6, -4, 0), chest=(-6, -6, 0), head=(10, 8, 0), reach_r=(3.6, 17.0, -12.4), reach_l=(-6.0, 14.6, -9.6), ease='inout_sine')
    # 突き出す
    OSU = dict(b, hips=(-8, 0, 0), hips_pos=(0, -4.2, -2.6), torso=(-8, 0, 0), chest=(-8, 0, 0), head=(22, 0, 0), foot_r=(4.0, 0, 5.4, -8, 36), foot_l=(-3.4, 0, -6.2, 0, 8), reach_r=(3.2, 20.6, -15.0), reach_l=(-3.2, 20.6, -15.0), hand_r=(44, 0, 0), hand_l=(44, 0, 0), knee_r=12, knee_l=16)
    c.key(8, OSU, ease='out_expo')
    c.key(17.5, OSU, hips_pos=(0, -4.6, -1.2), chest=(-2, 0, 0), reach_r=(3.6, 21.0, -13.4), reach_l=(-3.6, 21.0, -13.4), ease='inout_sine')
    # 蓋
    c.key(19.4, b, hips=(2, 0, 0), hips_pos=(0, .2, -.6), torso=(6, 0, 0), chest=(12, 0, 0), head=(-2, 0, 0), foot_r=(4.0, 1.4, 4.8, -24, 34), foot_l=(-3.4, 0, -5.2, 0, 8), reach_r=(4.0, 33.0, -5.0), reach_l=(-4.0, 33.0, -5.0), elbow_r=26, elbow_l=26, ease='out_quad')
    FUTA = dict(b, hips=(-20, 0, 0), hips_pos=(0, -6.4, -3.4), torso=(-18, 0, 0), chest=(-16, 0, 0), head=(30, 0, 0), foot_r=(4.2, 0, 4.4, 0, 36), foot_l=(-3.6, 0, -6.0, 0, 10), reach_r=(2.6, 15.6, -13.8), reach_l=(-2.6, 15.6, -13.8), hand_r=(30, 0, 0), hand_l=(30, 0, 0), knee_r=20, knee_l=20)
    c.key(21, FUTA, ease='in_cubic')
    # 中で暴れる壺を、両手で押さえこむ
    for i, t in enumerate((23.4, 25.4, 27.4, 29.0)):
        q = 1 if i % 2 else -1
        c.key(t, FUTA, hips_pos=(.5 * q, -5.8 + .5 * (i % 2), -3.0), chest=(-14, 4 * q, 3 * q), head=(26, -6 * q, 5 * q), reach_r=(2.8 + .8 * q, 16.4 + .8 * (i % 2), -13.4), reach_l=(-2.8 + .8 * q, 16.0 + .8 * ((i + 1) % 2), -13.4), ease='inout_sine')
    # 抱え上げる
    c.key(32, b, hips=(-26, 0, 0), hips_pos=(0, -8.2, -2.0), torso=(-20, 0, 0), chest=(-14, 0, 0), head=(26, 0, 0), foot_r=(4.4, 0, 3.4, 0, 36), foot_l=(-4.0, 0, -4.0, 0, 14), reach_r=(6.0, 9.0, -11.6), reach_l=(-6.0, 9.0, -11.6), elbow_r=30, elbow_l=30, knee_r=26, knee_l=26, ease='inout_sine')
    KAKAE = dict(b, hips=(4, 0, 0), hips_pos=(0, -2.0, .8), torso=(4, 0, 0), chest=(6, 0, 0), head=(-6, 0, 0), reach_r=(5.4, 17.6, -9.0), reach_l=(-5.4, 17.6, -9.0), elbow_r=34, elbow_l=34, knee_r=14, knee_l=14)
    c.key(36.4, KAKAE, ease='out_back')
    # 三度振る。上で溜めて、腰から落とす
    for i, t in enumerate((41, 48, 55)):
        q = (0, 10, -10)[i]
        c.key(t - 2.4, KAKAE, hips=(6, q, 0), hips_pos=(0, -.4, 1.0), torso=(8, q * .5, 0), chest=(14, q, 0), head=(-2, -q, 0), reach_r=(5.2, 27.0, -7.6), reach_l=(-5.2, 27.0, -7.6), ease='inout_sine')
        c.key(t, KAKAE, hips=(-14, q * .6, 0), hips_pos=(0, -5.4, -1.0), torso=(-12, q * .4, 0), chest=(-14, q * .6, 0), head=(16, -q, 0), reach_r=(5.4, 13.0, -11.4), reach_l=(-5.4, 13.0, -11.4), knee_r=24, knee_l=24, ease='in_cubic')
        c.key(t + 2, KAKAE, hips=(-4, 0, 0), hips_pos=(0, -3.2, 0), chest=(-2, 0, 0), reach_r=(5.4, 18.6, -9.6), reach_l=(-5.4, 18.6, -9.6), ease='out_back')
    # 後ろへ引いて、頭ごしに放る
    c.key(60, KAKAE, hips=(16, -10, 0), hips_pos=(0, -3.0, 3.4), torso=(12, -4, 0), chest=(20, -6, 0), head=(4, 14, 0), foot_r=(4.2, 0, 6.4, 0, 40), foot_l=(-3.2, 1.6, -2.4, 20, 4), reach_r=(5.0, 30.6, 1.6), reach_l=(-5.0, 30.6, 1.6), elbow_r=40, elbow_l=40, ease='inout_sine')
    NAGE = dict(b, hips=(-16, 6, 0), hips_pos=(0, -4.6, -5.0), torso=(-16, 2, 0), chest=(-18, 4, 0), head=(36, -10, 0), foot_r=(3.8, 0, 6.8, -34, 36), foot_l=(-3.2, 0, -8.8, 0, 6), knee_r=12, knee_l=18)
    c.key(63, NAGE, reach_r=(4.0, 24.4, -15.4), reach_l=(-4.0, 24.4, -15.4), hand_r=(30, 0, 0), hand_l=(30, 0, 0), ease='in_quad')
    c.key(65, NAGE, hips_pos=(0, -5.4, -5.6), chest=(-22, 2, 0), reach_r=(4.4, 16.4, -15.6), reach_l=(-4.4, 16.4, -15.6), ease='out_quad')
    c.key(73, NAGE, hips=(-10, 4, 0), hips_pos=(0, -4.2, -4.0), torso=(-10, 2, 0), chest=(-10, 4, 0), head=(26, -8, 0), reach_r=(6.0, 14.0, -9.4), reach_l=(-6.0, 14.0, -9.4), ease='inout_sine')
    c.key(84, STANCE, reach_r=(5, 17, -5), reach_l=(-5, 17, -6), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.tremble(.6, 9, 17, bones=('chest', 'arm_r', 'arm_l'))
    r = [(0, (1.6, -3.6, -10.8), (8, -10, -4.4), 10), (3, (6.2, -9.4, -12.0), (11, -15, -4.4), 40, 'inout_sine'), (8, (4.4, -3.4, -15.4), (9.4, -10, -5.4), 10, 'out_expo'), (17.5, (4.8, -3.0, -13.4), (9.8, -10, -5), 10, 'inout_sine'), (19.4, (5.6, 5.4, -10.4), (11.4, -5, -4.6), 0, 'out_quad'),
         (21, (3.6, -8.0, -14.0), (9.4, -13.6, -5.2), 60, 'in_cubic'), (25, (4.2, -7.4, -13.8), (9.8, -13.2, -5), 60, 'inout_sine'), (29, (3.6, -7.8, -13.8), (9.4, -13.4, -5), 60, 'inout_sine'), (32, (7.4, -11.4, -11.6), (12.4, -16.6, -4), 40, 'inout_sine'), (36.4, (6.6, -6.4, -11.4), (12, -12.6, -4.2), 30, 'out_back')]
    for t in (41, 48, 55):
        r += [(t - 2.4, (6.4, -.6, -11.0), (12, -8.6, -4.2), 24, 'inout_sine'), (t, (6.6, -10.4, -12.2), (12, -16, -4.4), 36, 'in_cubic'), (t + 2, (6.6, -6.0, -11.4), (12, -12.4, -4.2), 30, 'out_back')]
    r += [(60, (6.4, 5.6, -6.4), (12, -4, -2.4), 10, 'inout_sine'), (63, (4.8, 1.6, -15.6), (10, -6.6, -6), 6, 'in_quad'), (66, (5.4, -7.6, -14.4), (10.6, -13.4, -5.4), 30, 'out_quad'), (76, *FP_OFF_R, 'inout_sine')]
    c.view('r', r)
    c.view('l', [(k[0], (-k[1][0], *k[1][1:]), (-k[2][0], *k[2][1:]), k[3], *k[4:]) for k in r[:-1]] + [(76, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [8, 1.4, 0, 0, 'out_expo'], [19.4, 1.6, 0, 0, 'inout_sine'], [21, -2.6, 0, 0, 'in_cubic'], [24, 0, 0, .8, 'inout_sine'], [27, 0, 0, -.8, 'inout_sine'], [36, .8, 0, 0, 'inout_sine'], [41, -2.0, 0, 0, 'in_cubic'], [44, 0, 0, 0, 'out_quad'], [48, -2.0, .8, 0, 'in_cubic'], [51, 0, 0, 0, 'out_quad'],
               [55, -2.0, -.8, 0, 'in_cubic'], [60, 2.4, 0, 0, 'inout_sine'], [63.6, -2.8, 0, 0, 'out_expo'], [76, 0, 0, 0, 'inout_sine']])
    return c


def clips():
    return {f.__name__: f() for f in (jutsu_kunibiki_nage, jutsu_kunibiki_hold, jutsu_kunibiki_hiku, jutsu_kunibiki_seou, jutsu_kunibiki_musubu, jutsu_shougidaoshi, jutsu_dohyou, jutsu_kochuu)}
