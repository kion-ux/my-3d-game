"""雷遁の追加の術だけの動き"""
from ..anim import Clip
from .poses import *


def cast(name, L, loop='once', **kw):
    kw.setdefault('mask', 'auto')
    kw.setdefault('fade', (2, 5))
    return Clip('player/' + name, L, loop, **kw)


SEAL = dict(reach_r=(.9, 19.5, -7.4), reach_l=(-.9, 19.5, -7.4), reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0)

# ================================================================ 天元・雷の一局
# 碁打ちの立ち姿: 背すじを伸ばし、左手は背へ回す
UCHI = dict(STAND, hips=(0, -8, 0), hips_pos=(0, -.5, 0), torso=(0, -3, 0), chest=(2, -5, 0), head=(4, 16, 0), foot_r=(2.6, 0, 1.6, 0, 24), foot_l=(-2.3, 0, -1.2, 0, 4),
            reach_l=(-3.4, 13.4, 3.4), reachw_l=1, elbow_l=34, reachw_r=1, elbow_r=0)


def jutsu_tengen():
    """合掌を静かに解き、指を一本立てる(4) → 動かない → 腰の扇を抜いて開き(28.5)、振りかぶって盤を指す(34)"""
    c = cast('jutsu_tengen', 46, fade=(1, 3))
    c.key(0, UCHI, SEAL, hips=(0, 0, 0), chest=(0, 0, 0), torso=(0, 0, 0), head=(8, 0, 0), foot_r=(2.4, 0, .6, 0, 14), foot_l=(-2.3, 0, -.6, 0, 8))
    c.key(1.6, UCHI, hips_pos=(0, -1.0, 0), head=(12, 8, 0), reach_r=(2.0, 18.0, -7.6), reach_l=(-3.6, 17.0, -6.0), elbow_l=16, ease='inout_sine')
    # 指を一本、目の前へ
    c.key(4.4, UCHI, hips_pos=(0, -.1, 0), chest=(5, -8, 0), head=(2, 16, 0), reach_r=(4.6, 26.8, -8.2), elbow_r=-4, ease='out_cubic')
    c.hold(4.4, 21, dict(reach_r=(-.2, .5, -.2), chest=(1, 0, 0), hips_pos=(0, .1, 0)))
    # 腰の扇へ
    c.key(25, UCHI, hips=(0, 14, 0), hips_pos=(0, -1.0, .2), torso=(-2, 8, 0), chest=(-4, 16, 0), head=(8, -34, 0), reach_r=(-4.4, 14.8, -4.6), elbow_r=30, ease='inout_quad')
    # 抜いて、開く
    c.key(28.4, UCHI, hips=(0, -10, 0), hips_pos=(0, -.4, 0), torso=(1, -5, 0), chest=(5, -12, 0), head=(3, 24, 0), reach_r=(5.6, 21.6, -9.6), elbow_r=18, ease='out_expo')
    c.hold(28.4, 30, dict(reach_r=(0, .3, 0)))
    # 振りかぶって、指す
    c.key(32, UCHI, hips=(0, 18, 0), hips_pos=(-.3, -1.2, .8), torso=(-2, 10, 0), chest=(2, 22, 0), head=(4, -48, 0), foot_r=(2.8, 0, 2.2, 0, 26), foot_l=(-2.4, 0, -1.4, 0, 4), reach_r=(-3.8, 25.2, -7.0), elbow_r=48, ease='inout_quad')
    c.key(34.2, UCHI, hips=(-3, -28, 0), hips_pos=(.2, -2.2, -2.6), torso=(-3, -12, 0), chest=(-3, -24, 0), head=(5, 60, 0), foot_r=(3.0, 0, 3.6, -14, 36), foot_l=(-2.4, 0, -6.4, 0, 4), reach_r=(12.0, 22.4, -9.4), elbow_r=8, ease='out_expo')
    c.hold(34.2, 46, dict(reach_r=(-.4, -.4, .4), chest=(1, 2, 0), hips_pos=(0, .2, .2)))
    c.lag(chest=.4, arm_r=.7)
    c.view('r', [(0, (1.6, -3.6, -10.8), (8.0, -10, -4.4), 10), (4.2, (3.9, -2.6, -11.0), (6.6, -11.4, -7.4), 10, 'out_cubic'), (21, (4.1, -2.3, -11.0), (6.8, -11.2, -7.4), 10, 'inout_sine'), (25, (.4, -11.0, -8.4), (8, -15, -3), 50, 'inout_quad'),
                 (28.3, (5.4, -7.6, -11.6), (9.8, -13, -4.6), 66, 'out_expo'), (32, (-1.8, -4.6, -9.8), (6.0, -9.4, -3.6), 80, 'inout_quad'), (34.1, (6.6, -7.6, -13.0), (10.4, -13, -5.0), 78, 'out_expo'), (46, (7.0, -8.0, -12.6), (10.8, -13.4, -4.8), 78, 'out_sine')])
    c.view('l', [(0, (-1.6, -3.6, -10.8), (-8.0, -10, -4.4), 10), (4, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [4, -.6, 0, 0, 'out_cubic'], [25, .8, .8, .3, 'inout_sine'], [32, .2, 1.6, .6, 'inout_quad'], [34.1, .8, -1.6, -.8, 'out_expo'], [46, 0, 0, 0, 'inout_sine']])
    return c


def _sasu(name, arm, chest, hips, head, back, fp0, fp1, foot=(3.0, 0, 3.6, -14, 36), kneel=-2.0):
    """次の一手を扇で指す。0 はもう引いた形、2.6 で指し、そのまま動かない"""
    c = cast(name, 40, fade=(2, 5))
    b = dict(UCHI, foot_l=(-2.4, 0, -6.4, 0, 4), foot_r=foot)
    c.key(0, b, hips=(0, -hips * .5, 0), hips_pos=(0, kneel * .7, -1.6), torso=(-1, -hips * .3, 0), chest=(2, -chest * .7, 0), head=(4, chest * .9, 0), reach_r=back, elbow_r=44)
    c.key(2.6, b, hips=(-3, hips, 0), hips_pos=(.2, kneel, -2.6), torso=(-3, hips * .5, 0), chest=(-3, chest, 0), head=(5, -(hips * 1.5 + chest) * .92 + head, 0), reach_r=arm, elbow_r=8, ease='out_expo')
    c.hold(2.6, 40, dict(reach_r=(-.3, -.5, .3), chest=(1, 1.5, 0)))
    c.view('r', [(0, *fp0), (2.5, *fp1, 'out_expo'), (16, (fp1[0][0] + .4, fp1[0][1] - .5, fp1[0][2] + .4), fp1[1], fp1[2], 'out_sine'), (34, (8.0, -10.4, -10.6), (11.4, -15, -3.6), 74, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L)])
    c.cam(rot=[[0, 0, 0, 0], [2.6, .5, -chest * .05, 0, 'out_expo'], [20, 0, 0, 0, 'inout_sine']])
    return c


def jutsu_tengen_sasu_r():
    return _sasu('jutsu_tengen_sasu_r', (13.0, 22.0, -5.0), -28, -26, -20, (-4.2, 24.0, -6.8), ((0, -8.0, -10), (7.4, -12.8, -3.6), 80), ((8.6, -7.4, -12.8), (11.2, -13.2, -4.8), 80))


def jutsu_tengen_sasu_l():
    return _sasu('jutsu_tengen_sasu_l', (-3.4, 23.6, -11.2), 24, 22, 14, (10.4, 24.6, -3.6), ((9.0, -7.4, -10), (11.6, -13, -3.6), 80), ((-2.6, -8.4, -12.6), (6.4, -13.4, -4.4), 86))


def jutsu_tengen_sasu_o():
    return _sasu('jutsu_tengen_sasu_o', (7.4, 23.0, -12.0), -14, -14, 0, (6.4, 33.0, -2.0), ((8.0, -3.0, -9), (11, -10, -3.0), 60), ((6.6, -7.8, -13.0), (10.4, -13.4, -5.0), 76))


def jutsu_tengen_tame():
    """手が止まる。扇を天へ向けてゆっくり掲げ(16)、つま先で伸び上がったまま、息も止めて待つ"""
    c = cast('jutsu_tengen_tame', 60, fade=(4, 3))
    b = dict(UCHI, foot_l=(-2.4, 0, -6.0, 0, 4), foot_r=(3.0, 0, 3.0, -8, 34))
    c.key(0, b, hips=(-2, -20, 0), hips_pos=(.2, -2.0, -2.0), chest=(-2, -18, 0), head=(4, 42, 0), reach_r=(9.0, 21.0, -9.0), elbow_r=10)
    c.key(8, b, hips=(-1, -14, 0), hips_pos=(0, -2.6, -1.0), chest=(-4, -14, 0), head=(8, 34, 0), reach_r=(8.6, 15.0, -7.4), elbow_r=20, ease='inout_sine')
    c.key(20, b, hips=(1, -10, 0), hips_pos=(0, -.6, -1.2), torso=(4, -4, 0), chest=(10, -10, 0), head=(18, 24, 0), reach_r=(6.6, 34.0, -4.2), elbow_r=6, foot_r=(3.0, 0, 3.0, -20, 34), ease='inout_sine')
    c.hold(20, 60, dict(reach_r=(-.2, .7, .4), chest=(2, 0, 0), hips_pos=(0, .2, 0)))
    c.view('r', [(0, (6.4, -6.0, -12), (10, -12, -4.4), 76), (8, (6.2, -11, -9), (10, -16, -3), 70, 'inout_sine'), (20, (11.6, -7.6, -11.4), (14.2, -14.6, -5.4), 60, 'inout_sine'), (58, (11.5, -7.0, -11.2), (14.2, -14.2, -5.4), 58, 'out_sine')])
    c.view('l', [(0, *FP_OFF_L)])
    c.cam(rot=[[0, 0, 0, 0], [20, -1.0, 0, 0, 'inout_sine'], [60, -1.2, 0, 0]])
    return c


def jutsu_tengen_utsu():
    """最後の一手。掲げた扇を、膝を折りながら真下へ打ち下ろす(2.4)。残心"""
    c = cast('jutsu_tengen_utsu', 40, fade=(1, 6))
    b = dict(UCHI, foot_l=(-2.6, 0, -7.4, 0, 6), foot_r=(3.2, 0, 4.8, -32, 34))
    c.key(0, b, hips=(3, -8, 0), hips_pos=(0, .2, -.8), torso=(8, -4, 0), chest=(16, -8, 0), head=(16, 20, 0), reach_r=(5.4, 34.6, 1.4), elbow_r=24)
    c.key(2.4, b, hips=(-12, -6, 0), hips_pos=(0, -5.4, -3.4), torso=(-14, -3, 0), chest=(-20, -4, 0), head=(26, 10, 0), reach_r=(2.6, 13.6, -10.8), elbow_r=4, ease='out_expo')
    c.hold(2.4, 26, dict(chest=(-1, 0, 0), hips_pos=(0, -.2, 0)))
    c.key(40, b, hips=(-8, -8, 0), hips_pos=(0, -4.2, -2.6), torso=(-8, -3, 0), chest=(-10, -6, 0), head=(14, 14, 0), reach_r=(4.0, 14.6, -9.6), elbow_r=8, ease='inout_sine')
    c.view('r', [(0, (6.0, 3.6, -10.0), (9.2, -5.6, -4.6), 30), (2.3, (3.6, -8.8, -13.0), (8.8, -14.6, -5.0), 84, 'out_expo'), (20, (4.0, -9.6, -12.4), (9, -15.2, -4.6), 82, 'out_sine'), (38, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L)])
    c.cam(rot=[[0, -1.0, 0, 0], [2.3, 2.6, 0, 0, 'out_expo'], [20, 0, 0, 0, 'inout_sine']])
    return c


def jutsu_tengen_rei():
    """扇を閉じ(5)、膝をそろえて座り、扇を前に置いて一礼する(24)。局を終える挨拶"""
    c = cast('jutsu_tengen_rei', 58, fade=(4, 6))
    b = dict(UCHI, foot_l=(-2.4, 0, -4.4, 0, 6), foot_r=(2.8, 0, 3.0, -10, 24))
    c.key(0, b, hips=(-8, -8, 0), hips_pos=(0, -4.2, -2.0), chest=(-10, -6, 0), head=(14, 14, 0), reach_r=(4.0, 14.6, -9.6), elbow_r=8)
    c.key(3.4, b, hips=(-2, -4, 0), hips_pos=(0, -2.0, -1.0), chest=(-2, -4, 0), head=(12, 8, 0), reach_r=(3.0, 18.4, -8.6), reach_l=(-2.4, 18.0, -7.6), elbow_r=20, elbow_l=20, ease='inout_quad')
    c.key(5, b, hips=(-2, 0, 0), hips_pos=(0, -2.0, -.8), chest=(-3, 0, 0), head=(12, 0, 0), reach_r=(.8, 17.8, -8.0), reach_l=(-1.0, 17.6, -7.6), elbow_r=24, elbow_l=24, ease='out_expo')
    k = dict(hips=(0, 0, 0), torso=(0, 0, 0), chest=(0, 0, 0), foot_r=(2.0, 1.6, 7.4, -78, 4), foot_l=(-2.0, 1.6, 7.4, -78, 4), knee_r=6, knee_l=6)
    c.key(9, b, k, hips_pos=(0, -4.6, .6), foot_r=(2.2, 0, 4.0, -40, 6), foot_l=(-2.2, 0, -2.4, 0, 6), chest=(-8, 0, 0), head=(12, 0, 0), reach_r=(3.0, 16.4, -7.4), reach_l=(-3.0, 16.4, -7.0), ease='inout_sine')
    c.key(15, b, k, hips_pos=(0, -9.0, 1.4), chest=(-2, 0, 0), head=(6, 0, 0), reach_r=(3.6, 14.6, -7.4), reach_l=(-3.6, 14.6, -7.4), elbow_r=26, elbow_l=26, ease='out_cubic')
    c.hold(15, 18, dict(chest=(1, 0, 0)))
    # 一礼
    c.key(25, b, k, hips=(-22, 0, 0), hips_pos=(0, -9.2, 2.2), torso=(-22, 0, 0), chest=(-24, 0, 0), head=(-4, 0, 0), reach_r=(3.2, 14.4, -10.4), reach_l=(-3.2, 14.4, -10.4), elbow_r=30, elbow_l=30, ease='inout_sine')
    c.hold(25, 34, dict(chest=(-1, 0, 0)))
    c.key(43, b, k, hips_pos=(0, -9.0, 1.4), chest=(2, 0, 0), head=(4, 0, 0), reach_r=(3.6, 14.6, -7.0), reach_l=(-3.6, 14.6, -7.0), elbow_r=26, elbow_l=26, ease='inout_sine')
    c.key(50, STAND, hips_pos=(0, -5.0, .6), chest=(-10, 0, 0), foot_r=(2.2, 0, 4.0, -36, 6), foot_l=(-2.2, 0, -2.4, 0, 6), reach_r=(4.6, 14, -4), reach_l=(-4.6, 14, -4), reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.key(58, STAND, reach_r=(5.6, 13, -1), reach_l=(-5.6, 13, -1), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.view('r', [(0, (3.4, -9.4, -12), (8, -15, -4.4), 80), (4.8, (1.0, -5.8, -11), (7.4, -12, -4), 50, 'out_expo'), (12, (3.4, -8.4, -10.4), (8.4, -14, -4), 60, 'inout_sine'), (25, (3.0, -7.4, -11.6), (8.0, -13, -4), 88, 'inout_sine'), (34, (3.0, -7.6, -11.4), (8.0, -13, -4), 88), (44, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (4.8, (-1.2, -6.2, -10.6), (-7.4, -12.4, -4), 50, 'out_expo'), (12, (-3.4, -8.4, -10.4), (-8.4, -14, -4), 60, 'inout_sine'), (25, (-3.0, -7.4, -11.6), (-8.0, -13, -4), 88, 'inout_sine'), (34, (-3.0, -7.6, -11.4), (-8.0, -13, -4), 88), (44, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [15, 0, 0, 0], [25, 3.0, 0, 0, 'inout_sine'], [34, 3.0, 0, 0], [44, 0, 0, 0, 'inout_sine']])
    return c


# ================================================================ 雷鳥居・千里矢
def jutsu_ikazuchi_torii():
    """印をほどいて半身に開き、左手で的を指し、苦無を耳の後ろへ引く(5)。鳥居が立ち終わるまで弓のように張りつめ(18)、
    全身で投げ切る(21)。投げた形のまま動かない。音が追いつく(48)と風が背へ抜け、静かに立つ(66)"""
    c = cast('jutsu_ikazuchi_torii', 74, fade=(1, 6))
    B = dict(STAND, foot_l=(-2.8, 0, -6.6, 0, 2), foot_r=(3.4, 0, 5.4, 0, 52), reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0)
    c.key(0, B, SEAL, hips_pos=(0, -1.4, 0), foot_l=(-2.5, 0, -3.0, 0, 4), foot_r=(2.8, 0, 2.0, 0, 26), head=(6, 0, 0))
    # 左手が的を指し、右手が腰から苦無を抜いて耳の後ろへ
    c.key(2.2, B, hips=(0, -20, 0), hips_pos=(.2, -2.6, .6), chest=(0, -16, 0), head=(2, 34, 0), reach_l=(-2.0, 21.6, -12.6), reach_r=(6.6, 13.2, 2.2), elbow_r=20, ease='out_cubic')
    c.key(5.2, B, hips=(3, -40, 0), hips_pos=(.5, -3.0, 1.8), torso=(4, -8, 0), chest=(9, -22, -4), head=(-2, 66, 2), reach_l=(-1.4, 23.4, -13.4), reach_r=(8.0, 26.4, 5.2), elbow_r=26, ease='out_cubic')
    c.hold(5.2, 13, dict(reach_r=(0, .3, .3), chest=(1, -1, 0), hips_pos=(0, -.15, .15)))
    # さらに引きしぼる。前足が浮く
    c.key(18.4, B, hips=(8, -50, 0), hips_pos=(.8, -3.6, 3.6), torso=(6, -12, 0), chest=(16, -28, -8), head=(-6, 84, 4), foot_l=(-2.8, 1.6, -5.6, 16, 2), foot_r=(3.4, 0, 5.8, 0, 60), reach_l=(-.8, 25.4, -12.6), reach_r=(7.6, 28.6, 8.0), elbow_r=36, ease='inout_sine')
    c.key(20.1, B, hips=(-6, 6, 0), hips_pos=(.1, -4.0, -2.4), torso=(-2, 0, 0), chest=(6, -8, -6), head=(0, 6, 0), foot_l=(-2.8, 0, -8.4, 0, 0), foot_r=(3.2, .4, 6.4, -30, 40), reach_l=(-6.4, 19.0, -7.4), reach_r=(7.2, 30.0, 1.0), elbow_r=10, ease='in_quad')
    c.key(21.0, B, hips=(-16, 32, 0), hips_pos=(-.5, -4.8, -5.4), torso=(-9, 14, 3), chest=(-12, 24, 6), head=(16, -44, 0), foot_l=(-2.9, 0, -8.8, 0, 0), foot_r=(2.6, 1.0, 7.4, -52, 20), reach_l=(-7.8, 17.0, 3.2), elbow_l=20, reach_r=(1.4, 23.2, -17.4), elbow_r=0, ease='out_expo')
    c.key(23.4, B, hips=(-21, 40, 0), hips_pos=(-.7, -5.2, -6.2), torso=(-12, 18, 4), chest=(-17, 32, 8), head=(22, -58, 0), foot_l=(-2.9, 0, -8.8, 0, 0), foot_r=(2.2, 3.2, 8.8, -64, 16), reach_l=(-7.4, 18.0, 6.2), elbow_l=30, reach_r=(-6.0, 11.4, -14.0), elbow_r=0, ease='out_quart')
    c.hold(23.4, 47, dict(hips_pos=(0, -.3, .2), chest=(-1, 1, 0), foot_r=(0, -.6, 0)))
    # 音が追いつく: 前から押されて、背を起こす
    c.key(49.4, B, hips=(-8, 26, 0), hips_pos=(-.4, -3.8, -2.6), torso=(-2, 10, 2), chest=(-4, 18, 4), head=(8, -44, -6), foot_l=(-2.8, 0, -7.6, 0, 0), foot_r=(2.8, 0, 6.4, -30, 30), reach_l=(-8.4, 13.8, 5.0), elbow_l=20, reach_r=(-2.8, 10.6, -10.0), elbow_r=10, ease='out_expo')
    c.hold(49.4, 56, dict(chest=(-1, 0, 0)))
    c.key(68, STAND, foot_l=(-2.4, 0, -2.6, 0, 6), foot_r=(2.6, 0, 1.6, 0, 20), hips=(0, -6, 0), hips_pos=(0, -.6, 0), head=(2, 6, 0), reach_r=(5.8, 12.6, -1.4), reach_l=(-5.8, 12.6, -1), reachw_r=.6, reachw_l=.6, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.key(74, STAND, reach_r=(5.8, 12.6, -1), reach_l=(-5.8, 12.6, -1), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.lag(chest=.3, arm_r=.5)
    # 一人称: 左手は画面の左下から的を指す。苦無は右の頬の横から現れ、画面の真ん中の下をぬけて飛ぶ
    c.view('l', [(0, (-1.6, -3.6, -10.8), (-8.0, -10, -4.4), 10), (4.6, (-4.6, -7.0, -13.2), (-9.4, -13, -4.6), 88, 'out_cubic'), (18, (-4.4, -6.7, -12.8), (-9.2, -12.8, -4.4), 88, 'inout_sine'), (20.8, (-9.5, -12, -8), (-13, -18, -2), 70, 'in_quad')])
    c.view('r', [(0, (1.6, -3.6, -10.8), (8.0, -10, -4.4), 10), (2.4, (7, -12, -8), (12, -18, -2), 40, 'inout_quad'), (5.4, (9.4, -5.0, -8.6), (13.6, -11.4, -2.0), 20, 'out_cubic'), (18.2, (10.0, -4.2, -7.4), (14.2, -10.6, -1.0), 16, 'inout_sine'),
                 (20.0, (8.4, -2.6, -9.6), (13, -9.4, -2.6), 40, 'in_quad'), (21, (3.4, -7.0, -14.6), (9.0, -12.6, -5.4), 92, 'out_expo'), (23.4, (-1.4, -9.8, -12), (6.0, -14.4, -4.4), 104, 'out_quad'), (34, (-1.8, -10.6, -11.4), (6, -15, -4), 104, 'out_sine'), (44, *FP_OFF_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [5, .4, -.8, .8, 'out_cubic'], [18.4, .9, -1.4, 1.3, 'inout_sine'], [21, -2.0, 1.6, -1.6, 'out_expo'], [30, -.6, .4, -.4, 'out_sine'], [48, 0, 0, 0, 'inout_sine'], [49.2, -2.2, .4, .8, 'out_expo'], [62, 0, 0, 0, 'inout_sine']])
    return c


ALL = [jutsu_tengen, jutsu_tengen_sasu_r, jutsu_tengen_sasu_l, jutsu_tengen_sasu_o, jutsu_tengen_tame, jutsu_tengen_utsu, jutsu_tengen_rei, jutsu_ikazuchi_torii]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
