"""術の構え（clips_cast.py の続き）。master の pose 欄の残り全部。

どれも「印の胸の前 → 1〜2tick 逆へ引く → 1tick で決めの形へ飛び込む → 流しながら保つ → 構えへ戻る」。
溜めのある術は <名前>_hold の姿勢がそのまま <名前> の出だしになる（放した瞬間に跳ばない）。
腕の向きは aim_r/_l（モデル座標の向き）、顔は look（モデル座標の角度）で書くので、体は思い切り捻ってよい。
"""
from ..anim import Clip
from .clips_cast import cast, low_holds
from .poses import *

# 腕と顔をモデル座標で書く時の土台。最後のキーに END を使うと、腕も顔も構えへ戻る
ON = dict(aimw_r=1, aimw_l=1, look=(0, 0, 0), elbow_r=0, elbow_l=0)
BASE = dict(STANCE, **ON)
END = dict(STANCE, aimw_r=0, aimw_l=0, look=(0, 0, 0), elbow_r=0, elbow_l=0)
OUT = (FP_OFF_R, FP_OFF_L)


def fp(c, side, *keys):
    """左右同じ書き方の view。keys=(t, 手首, 肘, ひねり, 補間)。side='l' は x を反転して渡す"""
    s = 1 if side == 'r' else -1
    return c.view(side, [(k[0], (s * k[1][0], *k[1][1:]), (s * k[2][0], *k[2][1:]), *k[3:]) for k in keys])


def off(t, e='inout_sine'):
    return (t, (9, -13, -7), (12, -20, -1), 40, e)


def finish(c, settle=1.4, **k):
    """全クリップ共通の仕上げ: 頭が先に動き、腕が体に遅れ、決めた後に揺り戻す"""
    if settle:
        c.settle(settle)
    d = dict(look=-.3, aim_r=.25, aim_l=.4, forearm_r=.45, forearm_l=.6)
    d.update(k)
    return c.steps().lag(**d)


# ================================================================ 吐く・撃つ

def cast_breath():
    """短く鋭く吐く。胸を大きく反らして吸い込み、右手を口元に添えたまま顔と胸を前へ突き出す。左手は腰へ。"""
    c = cast('cast_breath', 18, fade=(.5, 5))
    c.key(0, BASE, hips=(4, -10, 0), hips_pos=(0, -1.6, 1.4), torso=(8, -6, 0), chest=(14, -10, 0), look=(16, 0, 0), foot_r=(3.4, 0, 4.6, 0, 34), foot_l=(-2.6, 0, -3.0, 0, 6),
          aim_r=(-.30, .10, -1), forearm_r=(104, 0, 0), elbow_r=40, aim_l=(-.80, -1, .10), forearm_l=(70, 0, 0), elbow_l=-30)
    c.set(1.4, 'out_quad', hips=(10, -14, 0), hips_pos=(0, -1.0, 2.6), torso=(14, -8, 0), chest=(26, -14, 0), look=(30, 0, 0), aim_r=(.10, .16, -1), aim_l=(-.95, -.70, .60), forearm_l=(84, 0, 0))
    c.key(2.6, BASE, hips=(-20, 8, 0), hips_pos=(-.2, -4.4, -2.2), torso=(-18, 4, 0), chest=(-22, 10, 0), look=(2, 0, -4), foot_r=(3.4, 0, 7.0, -30, 26), foot_l=(-2.8, 0, -8.0, 0, 2), knee_l=10,
          aim_r=(-.52, .50, -1), forearm_r=(108, 0, 0), elbow_r=46, aim_l=(-.62, -1, .62), forearm_l=(84, 0, 0), elbow_l=-46, ease='out_expo')
    c.hold(2.6, 8, dict(chest=(-3, 1, 0), hips_pos=(0, .2, -.5), look=(-2, 0, 0)))
    c.key(18, END, ease='inout_sine')
    c.tremble(.7, 2.5, 8, bones=('chest', 'head'))
    finish(c)
    fp(c, 'r', (0, (4.6, -5.6, -8.4), (10.6, -11, -3.6), 20), (1.4, (5.4, -5.4, -8.2), (11, -10.8, -3.2), 14, 'out_quad'), (2.6, (4.4, -6.2, -8.6), (11, -9.8, -5.0), 40, 'out_expo'), (8, (4.7, -6.5, -8.5), (11.2, -10.2, -4.9), 42, 'out_sine'), off(17))
    fp(c, 'l', (0, (8.4, -9.0, -9), (12, -14.6, -2.4), 40), (2.4, *off(0)[1:4], 'out_quad'), off(17))
    c.cam(rot=[[0, 1.2, 0, 0], [1.4, 3.4, 0, 0, 'out_quad'], [2.6, -2.8, .4, -.5, 'out_expo'], [8, .2, 0, 0, 'inout_sine'], [18, 0, 0, 0, 'inout_sine']])
    return c


def cast_point():
    """半身に構え、右の二本貫手で敵を指す。腕・肩・後ろ足が一本の線になる。"""
    c = cast('cast_point', 18, fade=(.5, 5))
    c.key(0, BASE, hips=(2, -10, 0), hips_pos=(0, -2.2, 1.2), torso=(0, -10, 0), chest=(0, -22, 0), look=(0, 0, 0), foot_r=(2.6, 0, -2.2, 0, 8), foot_l=(-2.6, 0, 4.0, 0, 46),
          aim_r=(-.10, -.10, -1), forearm_r=(84, 0, 0), elbow_r=0, aim_l=(-.4, -.4, -.9), forearm_l=(60, 0, 0))
    c.set(1.4, 'out_quad', hips_pos=(0, -2.6, 2.0), chest=(3, -30, 0), aim_r=(-.02, .10, -.9), forearm_r=(108, 0, 0))
    c.key(2.7, BASE, hips=(-4, 40, 0), hips_pos=(.3, -3.0, -2.4), torso=(-2, 18, 0), chest=(4, 26, 0), look=(-2, 4, 5), foot_r=(1.4, 0, -6.6, 0, 6), foot_l=(-2.2, 0, 6.0, -14, 62),
          aim_r=(-.06, .10, -1), forearm_r=(2, 0, 0), elbow_r=0, arm_r_pos=(0, .4, -1.6), aim_l=(-.30, -.85, .62), forearm_l=(92, 0, 0), elbow_l=-60, ease='out_expo')
    c.hold(2.7, 9, dict(hips_pos=(0, .25, -.3), chest=(1, 2, 0), aim_r=(0, .03, 0)))
    c.key(18, END, arm_r_pos=(0, 0, 0), ease='inout_sine')
    finish(c)
    fp(c, 'r', (0, (5.0, -5.8, -8.6), (9.4, -12, -2.4), 10), (1.4, (6.2, -5.4, -7.6), (10.4, -11.4, -1.6), -10, 'out_quad'), (2.7, (4.6, -5.9, -14.6), (9.6, -10.6, -4.6), 88, 'out_expo'), (9, (4.6, -6.2, -14.9), (9.6, -10.9, -4.8), 90, 'out_sine'), off(17))
    fp(c, 'l', (0, (4.4, -6.6, -10), (9.4, -13, -4), 40), (2.4, *off(0)[1:4], 'out_quad'), off(17))
    c.cam(rot=[[0, 0, 0, 0], [1.4, .4, -.8, .4, 'out_quad'], [2.7, -.6, 1.4, -.8, 'out_expo'], [9, 0, .4, -.2, 'inout_sine'], [18, 0, 0, 0, 'inout_sine']])
    return c


DP = dict(BASE, hips=(-16, 10, 0), hips_pos=(0, -5.2, -4.2), torso=(-8, 6, 0), chest=(-6, 10, 3), look=(0, 0, -2), foot_r=(3.6, 0, 7.6, -30, 26), foot_l=(-3.0, 0, -8.4, 0, 2),
          aim_r=(-.20, .30, -1), forearm_r=(8, 0, 0), arm_r_pos=(-.4, .3, -1.6), aim_l=(.26, -.22, -1), forearm_l=(12, 0, 0), arm_l_pos=(.4, -.2, -1.0))
DP_R, DP_L = ((4.6, -5.4, -13.2), (9.6, -10.6, -4.2), 76), ((4.4, -7.2, -12.6), (9.2, -12.8, -4), 60)


def cast_double_palm_hold():
    """双掌を押し出したまま、反動に耐えて踏ん張る。"""
    c = cast('cast_double_palm_hold', 40, 'loop', fade=(2, 2))
    c.key(0, DP)
    c.set(13, 'inout_sine', hips_pos=(0, -5.0, -3.4), chest=(-3, 8, 3), aim_r=(-.18, .33, -1), arm_r_pos=(-.4, .3, -1.0), forearm_r=(14, 0, 0))
    c.set(27, 'inout_sine', hips_pos=(0, -5.6, -4.8), chest=(-8, 12, 3), aim_l=(.24, -.18, -1), arm_l_pos=(.4, -.2, -1.5), forearm_l=(8, 0, 0))
    c.key(40, DP, ease='inout_sine')
    c.tremble(.6, bones=('chest', 'arm_r', 'arm_l'))
    fp(c, 'r', (0, *DP_R), (13, (4.8, -5.6, -12.7), (9.8, -10.8, -4), 74, 'inout_sine'), (27, (4.5, -5.3, -13.5), (9.6, -10.5, -4.3), 78, 'inout_sine'), (40, *DP_R, 'inout_sine'))
    fp(c, 'l', (0, *DP_L), (13, (4.5, -7.1, -12.8), (9.2, -12.7, -4.1), 62, 'inout_sine'), (27, (4.3, -7.4, -12.3), (9.2, -13, -3.8), 58, 'inout_sine'), (40, *DP_L, 'inout_sine'))
    c.cam(rot=[[0, -.4, 0, 0], [13, .2, .2, .3, 'inout_sine'], [27, -.6, -.2, -.3, 'inout_sine'], [40, -.4, 0, 0, 'inout_sine']])
    return c


def cast_double_palm():
    """両手を右腰へ巻き込み、上下にずらした双掌を一息に突き出す。"""
    c = cast('cast_double_palm', 20, fade=(.5, 5))
    c.key(0, BASE, hips=(-2, -22, 0), hips_pos=(0, -3.0, 1.4), torso=(-6, -14, 0), chest=(-6, -22, 0), look=(0, 0, 0), foot_r=(3.6, 0, 5.4, 0, 34), foot_l=(-2.8, 0, -4.4, 0, 4),
          aim_r=(.40, -.62, -.30), forearm_r=(112, 0, 0), aim_l=(.55, -.55, -.80), forearm_l=(58, 0, 0))
    c.set(1.5, 'out_quad', hips=(-2, -32, 0), hips_pos=(.4, -4.0, 2.2), chest=(-10, -32, -3), aim_r=(.60, -.55, .15), forearm_r=(126, 0, 0), aim_l=(.80, -.55, -.55), forearm_l=(66, 0, 0))
    c.key(3.0, DP, ease='out_expo')
    c.hold(3.0, 10, dict(chest=(-2, 2, 0), hips_pos=(0, 0, -.5), arm_r_pos=(0, 0, -.3)))
    c.key(20, END, arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0), ease='inout_sine')
    c.tremble(.5, 3, 10, bones=('chest', 'arm_r', 'arm_l'))
    finish(c, aim_l=.3, forearm_l=.45)
    fp(c, 'r', (0, (6.4, -7.0, -8.6), (10.4, -13, -2), -20), (1.5, (7.4, -7.6, -7.4), (11, -13.6, -1.2), -34, 'out_quad'), (3.0, *DP_R, 'out_expo'), (10, (4.6, -5.6, -13.6), (9.6, -10.8, -4.4), 78, 'out_sine'), off(19))
    fp(c, 'l', (0, (1.6, -7.6, -9.6), (7.6, -13.4, -3.4), 30), (1.5, (-.6, -8.4, -8.6), (6.0, -14.4, -2.6), 20, 'out_quad'), (3.0, *DP_L, 'out_expo'), (10, (4.4, -7.4, -13), (9.2, -13, -4.2), 62, 'out_sine'), off(19))
    c.cam(rot=[[0, 0, 0, 0], [1.5, .8, -1.2, .8, 'out_quad'], [3.0, -1.4, .6, -.6, 'out_expo'], [10, 0, 0, 0, 'inout_sine'], [20, 0, 0, 0, 'inout_sine']])
    c.ev([2.6, 'fx:core/step_dust@root'])
    return c


# ================================================================ 投げる

TH = dict(BASE, hips=(4, -40, 0), hips_pos=(.6, -3.4, 3.0), torso=(6, -16, -4), chest=(8, -30, -8), look=(3, 0, -6), foot_r=(3.6, 0, 6.0, 0, 62), foot_l=(-2.6, 0, -6.0, 6, 4), knee_r=18,
          aim_r=(.75, .62, .55), forearm_r=(74, 0, 0), elbow_r=-40, aim_l=(.02, .34, -1), forearm_l=(6, 0, 0), elbow_l=0)
TH_R, TH_L = ((8.6, -2.6, -8.8), (14, -7.4, -1.6), 20), ((6.2, -6.0, -13), (9.6, -11.6, -4), 90)


def cast_throw_hold():
    """槍を肩の後ろへ引き絞る。左手で的を差し、後ろ足に全部の重みを乗せる。"""
    c = cast('cast_throw_hold', 44, 'loop', fade=(3, 1))
    c.key(0, TH)
    c.set(22, 'inout_sine', hips_pos=(.8, -4.0, 3.5), chest=(10, -34, -10), torso=(7, -18, -4), aim_r=(.80, .54, .70), forearm_r=(80, 0, 0), aim_l=(.04, .38, -1), look=(4, 0, -8))
    c.key(44, TH, ease='inout_sine')
    c.tremble(.45, bones=('chest', 'arm_r'))
    fp(c, 'r', (0, *TH_R), (22, (8.8, -2.3, -8.4), (14.2, -7.2, -1.3), 16, 'inout_sine'), (44, *TH_R, 'inout_sine'))
    fp(c, 'l', (0, *TH_L), (22, (6.1, -5.8, -13.3), (9.6, -11.5, -4.2), 92, 'inout_sine'), (44, *TH_L, 'inout_sine'))
    c.cam(rot=[[0, .4, -.6, .8], [22, .8, -.9, 1.2, 'inout_sine'], [44, .4, -.6, .8, 'inout_sine']])
    return c


def cast_throw():
    """弓なりの体から腰・胸・腕の順に放つ投擲。振り切った腕が左膝の外まで落ち、後ろ足が浮く。"""
    c = cast('cast_throw', 20, mask='full', fade=(.8, 5))
    c.key(0, TH)
    c.set(1.1, 'out_quad', hips=(8, -44, 0), hips_pos=(.8, -3.6, 3.8), chest=(14, -36, -10), aim_r=(.78, .50, .85), forearm_r=(84, 0, 0))
    c.set(1.9, 'in_quad', hips=(-2, 6, 0), hips_pos=(.2, -3.8, -1.0), torso=(4, -4, -3), chest=(8, -14, -6), aim_r=(.55, .95, .20), forearm_r=(58, 0, 0), elbow_r=-20, foot_l=(-2.7, 0, -8.0, 0, 2), foot_r=(3.4, 0, 6.2, -26, 40), aim_l=(-.35, .05, -1))
    c.key(2.8, BASE, hips=(-26, 34, 0), hips_pos=(-.6, -4.6, -5.2), torso=(-20, 16, 4), chest=(-20, 26, 6), look=(-2, 0, 4), foot_l=(-2.8, 0, -8.4, 0, 0), foot_r=(2.6, .6, 7.0, -46, 20), knee_r=0,
          aim_r=(-.30, -.06, -1), forearm_r=(4, 0, 0), elbow_r=0, arm_r_pos=(0, 0, -1.4), aim_l=(-.75, -.20, .75), forearm_l=(40, 0, 0), ease='out_quart')
    c.set(5.0, 'out_quad', aim_r=(-.62, -.80, -.55), forearm_r=(18, 0, 0), chest=(-28, 32, 8), hips=(-32, 38, 0), hips_pos=(-.7, -4.2, -6.0), foot_r=(2.2, 3.4, 8.6, -62, 16), aim_l=(-.60, .10, .95))
    c.hold(5.0, 9, dict(chest=(-2, 2, 0), foot_r=(0, .5, .3)))
    c.key(20, END, hips_pos=(0, -1.8, -4.6), foot_l=(-2.6, 0, -8.4, 0, 4), foot_r=(3.0, 0, -1.2, 0, 30), arm_r_pos=(0, 0, 0), ease='inout_sine')
    finish(c, aim_r=.15, forearm_r=.35)
    fp(c, 'r', (0, *TH_R), (1.1, (9.2, -1.8, -8), (14.6, -6.8, -1), 10, 'out_quad'), (2.0, (7.2, .6, -11), (13, -5.4, -3.4), 50, 'in_quad'), (2.9, (3.6, -4.8, -14.4), (9.6, -8.6, -5), 92, 'out_expo'), (5.2, (-1.6, -9.0, -12), (6.2, -12.4, -4.6), 104, 'out_quad'), (9, (-2.2, -10.4, -11), (6, -13.8, -4), 104, 'out_sine'), off(18))
    fp(c, 'l', (0, *TH_L), (1.1, (5.8, -5.8, -13.4), (9.6, -11.4, -4.2), 92, 'out_quad'), (2.8, (10.5, -10, -8), (14, -16, -1.4), 60, 'out_quart'), off(18))
    c.cam(rot=[[0, .4, -.6, .8], [1.1, 1.4, -1.4, 1.4, 'out_quad'], [2.8, -2.4, 1.8, -1.6, 'out_expo'], [6, -1.0, .8, -.6, 'out_sine'], [19, 0, 0, 0, 'inout_sine']])
    c.ev([1.2, 'sound:taijutsu.whoosh_heavy'], [2.3, 'fx:core/step_dust@root'])
    return c


def cast_throw_side():
    """左脇へ巻いた右腕を、水平に払い出す手裏剣打ち。指の先まで一直線に開く。"""
    c = cast('cast_throw_side', 17, fade=(.5, 5))
    c.key(0, BASE, hips=(-6, 20, 0), hips_pos=(0, -2.6, .4), torso=(-6, 12, 0), chest=(-6, 16, 0), look=(0, 0, 0), foot_r=(2.8, 0, -3.6, 0, 6), foot_l=(-3.4, 0, 3.6, 0, 44),
          aim_r=(-.55, -.30, -.95), forearm_r=(64, 0, 0), elbow_r=70, aim_l=(-.70, -.10, -.9), forearm_l=(20, 0, 0))
    c.set(1.3, 'out_quad', hips=(-10, 34, 4), hips_pos=(-1.0, -4.2, .8), chest=(-10, 30, 8), aim_r=(-.80, -.42, -.80), forearm_r=(60, 0, 0), elbow_r=80, aim_l=(-.90, -.05, -.45))
    c.key(2.5, BASE, hips=(-12, -20, -6), hips_pos=(1.4, -4.8, -2.8), torso=(-8, -12, -4), chest=(-4, -18, -8), look=(0, 0, 9), foot_r=(4.6, 0, -7.0, 0, 20), foot_l=(-5.0, 0, 5.6, -20, 40),
          aim_r=(.42, .10, -1), forearm_r=(4, 0, 0), elbow_r=30, arm_r_pos=(.4, .2, -1.0), aim_l=(-1, -.10, .30), forearm_l=(40, 0, 0), ease='out_expo')
    c.set(4.5, 'out_sine', aim_r=(1, .22, -.60), chest=(-2, -26, -9), aim_l=(-1, -.02, .42))
    c.hold(4.5, 8, dict(aim_r=(.06, .02, 0), chest=(0, -2, 0)))
    c.key(17, END, foot_r=(3.0, 0, -.6, 0, 26), foot_l=(-2.6, 0, .2, 0, 14), arm_r_pos=(0, 0, 0), ease='inout_sine')
    finish(c)
    fp(c, 'r', (0, (-1.6, -5.6, -10), (6.6, -10.4, -4), 90), (1.3, (-3.4, -5.9, -9), (5.4, -10.6, -3.2), 96, 'out_quad'), (2.5, (7.4, -5.0, -13.4), (11.6, -10.2, -4.4), 90, 'out_expo'), (4.5, (10.4, -5.0, -11.2), (13.4, -10.8, -2.8), 92, 'out_sine'), (8, (10.8, -5.6, -10.8), (13.8, -11.4, -2.6), 92, 'out_sine'), off(16))
    fp(c, 'l', (0, (5.0, -6.2, -12), (9.4, -12, -4), 80), (1.3, (4.6, -6.0, -12.6), (9.2, -11.8, -4.2), 84, 'out_quad'), (2.6, *off(0)[1:4], 'out_expo'), off(16))
    c.cam(rot=[[0, 0, .6, -.4], [1.3, 0, 1.4, -1.0, 'out_quad'], [2.5, -.3, -1.6, 1.2, 'out_expo'], [8, 0, -.4, .2, 'inout_sine'], [17, 0, 0, 0, 'inout_sine']])
    c.ev([1.0, 'sound:taijutsu.whoosh_light'])
    return c


# ================================================================ 薙ぐ

def cast_sweep():
    """左腰から右上へ、逆手の一閃で空気を切り上げる。胸が開き切るところまで振る。"""
    c = cast('cast_sweep', 19, fade=(.5, 5))
    c.key(0, BASE, hips=(-6, 22, 0), hips_pos=(0, -3.2, .4), torso=(-8, 12, 0), chest=(-8, 18, 4), look=(0, 0, 0), foot_r=(3.0, 0, -3.4, 0, 8), foot_l=(-3.0, 0, 3.6, 0, 44),
          aim_r=(-.80, -.42, -.70), forearm_r=(40, 0, 0), elbow_r=50, aim_l=(-.45, -.70, .10), forearm_l=(70, 0, 0))
    c.set(1.5, 'out_quad', hips=(-10, 34, 0), hips_pos=(-.8, -5.0, .8), torso=(-12, 16, 4), chest=(-14, 30, 8), aim_r=(-.95, -.72, -.36), forearm_r=(44, 0, 0), aim_l=(-.50, -.40, .60))
    c.key(2.9, BASE, hips=(0, -26, -10), hips_pos=(1.8, -4.4, -2.4), torso=(6, -16, -8), chest=(12, -26, -12), look=(3, 0, 10), foot_r=(5.0, 0, -6.4, 0, 24), foot_l=(-5.4, 0, 6.0, -22, 38),
          aim_r=(.86, .62, -.42), forearm_r=(4, 0, 0), elbow_r=40, arm_r_pos=(.5, .5, -.4), aim_l=(-.72, -.62, .40), forearm_l=(34, 0, 0), ease='out_quart')
    c.set(5.2, 'out_sine', aim_r=(.92, .74, .12), chest=(11, -34, -12), aim_l=(-.80, -.50, .20))
    c.hold(5.2, 9, dict(aim_r=(0, .05, .06), chest=(1, -2, 0), hips_pos=(.1, .2, 0)))
    c.key(19, END, foot_r=(3.0, 0, -.4, 0, 26), foot_l=(-2.6, 0, .4, 0, 14), arm_r_pos=(0, 0, 0), ease='inout_sine')
    finish(c, aim_r=.1, forearm_r=.3)
    fp(c, 'r', (0, (-2.4, -7.6, -10), (5.6, -11.6, -4), 90), (1.5, (-5.2, -8.8, -9), (3.6, -12.8, -3.6), 96, 'out_quad'), (2.3, (2.0, -4.6, -13.6), (9.2, -8.8, -5), 70, 'in_quad'), (3.1, (9.2, -1.4, -11.6), (14, -6.8, -3), 40, 'out_quad'), (5.2, (11.4, -.6, -9.2), (15.4, -6.6, -1.6), 30, 'out_sine'), (9, (11.8, -1.2, -8.8), (15.8, -7.2, -1.4), 30, 'out_sine'), off(17))
    fp(c, 'l', (0, (6.4, -8.4, -9.6), (10.4, -14.4, -3), 40), (2.8, *off(0)[1:4], 'out_quad'), off(17))
    c.cam(rot=[[0, -.4, .8, -.6], [1.5, -.9, 1.6, -1.4, 'out_quad'], [2.9, .8, -1.8, 1.8, 'out_quart'], [9, .2, -.4, .4, 'inout_sine'], [19, 0, 0, 0, 'inout_sine']])
    c.ev([1.4, 'sound:taijutsu.whoosh_light'])
    return c


# ================================================================ 地

def cast_ground_one():
    """片膝を落とし、右の掌だけを地へ滑り込ませる。左腕は翼のように後ろへ跳ね上がる。"""
    c = cast('cast_ground_one', 24, mask='full', fade=(.5, 5))
    c.key(0, BASE, hips=(2, -20, 0), hips_pos=(0, -1.8, 1.0), torso=(4, -10, 0), chest=(4, -18, -4), look=(-6, 0, 0), foot_r=(3.2, 0, 4.0, 0, 30), foot_l=(-2.8, 0, -4.0, 0, 6),
          aim_r=(.45, .72, -.45), forearm_r=(66, 0, 0), elbow_r=-20, aim_l=(-.30, -.10, -1), forearm_l=(40, 0, 0), plant_r=(3.4, 4, -9), plantw_r=0)
    c.set(1.3, 'out_quad', hips_pos=(0, -1.6, 1.6), chest=(8, -26, -6), aim_r=(.62, .95, -.05), forearm_r=(80, 0, 0))
    low = dict(BASE, hips=(-34, 28, 0), hips_pos=(.4, -7.4, -2.0), torso=(-20, 14, 0), chest=(-18, 22, 6), look=(4, 0, 4), foot_r=(3.6, 0, 6.8, -52, 18), foot_l=(-3.4, 0, -5.2, 0, 14), knee_l=26, knee_r=6,
               aim_r=(-.05, -1, -.40), forearm_r=(10, 0, 0), plant_r=(2.6, 2.7, -8.8), plantw_r=1, aim_l=(-1, .72, .22), forearm_l=(12, 0, 0))
    c.key(2.8, low, ease='in_quad')
    c.set(3.8, 'out_quad', hips_pos=(.4, -7.0, -2.0), chest=(-15, 23, 6), aim_l=(-.92, .98, .10))
    c.key(12, low, hips_pos=(.4, -7.3, -2.1), chest=(-17, 24, 6), aim_l=(-1, .80, .16), ease='inout_sine')
    c.key(24, END, foot_r=(3.2, 0, 3.6, 0, 28), foot_l=(-3.0, 0, -4.6, 0, 8), plant_r=(4.4, 8, -7), plantw_r=0, ease='inout_cubic')
    c.tremble(.35, 3, 12, bones=('chest', 'arm_l'))
    finish(c, 0, aim_r=0, forearm_r=0)
    fp(c, 'r', (0, (7.4, -1.4, -9.4), (12.6, -8, -3), 60), (1.3, (8.4, .6, -8.4), (13.4, -6.4, -2.2), 50, 'out_quad'), (2.8, (3.8, -7.2, -12.2), (8.6, -10.6, -4.6), 92, 'in_quad'), (12, (3.8, -7.4, -12.2), (8.6, -10.8, -4.6), 92, 'inout_sine'), off(22))
    fp(c, 'l', (0, (6.0, -6.4, -11.4), (9.8, -12.4, -4), 60), (2.8, (11, -9, -8), (15, -14, -1.4), 70, 'in_quad'), off(22))
    c.cam(rot=[[0, .6, -.6, .4], [1.3, 1.4, -1.0, .8, 'out_quad'], [2.8, -4.4, .8, -1.2, 'in_quad'], [6, -2.0, .4, -.6, 'out_sine'], [12, -1.6, .3, -.4, 'inout_sine'], [22, 0, 0, 0, 'inout_sine']])
    c.ev([2.7, 'fx:core/step_dust@root'])
    return c


GR = dict(BASE, hips=(-34, 0, 0), hips_pos=(0, -7.2, 1.4), torso=(-22, 0, 0), chest=(-18, 0, 0), look=(2, 0, 0), foot_r=(4.0, 0, 5.6, -44, 22), foot_l=(-4.0, 0, -3.0, 0, 16), knee_r=36, knee_l=30,
          aimw_r=0, aimw_l=0, arm_r=(70, 0, 0), forearm_r=(8, 0, 0), arm_l=(70, 0, 0), forearm_l=(8, 0, 0), plant_r=(3.3, 1.9, -8.6), plant_l=(-3.3, 1.9, -8.6), plantw_r=1, plantw_l=1)


def cast_ground_hold():
    """両掌を地に押し当て、力を流し込み続ける。背が波のように上下する。"""
    c = cast('cast_ground_hold', 36, 'loop', mask='full', fade=(3, 1))
    c.key(0, GR)
    c.set(18, 'inout_sine', hips_pos=(0, -6.5, 1.2), torso=(-26, 0, 0), chest=(-12, 0, 0), look=(5, 0, 0))
    c.key(36, GR, ease='inout_sine')
    c.tremble(.55, bones=('chest', 'torso'))
    r = ((3.6, -7.0, -11.8), (8.4, -10.6, -5.0), 92)
    for s in 'rl':
        fp(c, s, (0, *r), (18, (3.7, -6.7, -11.8), (8.5, -10.2, -5.0), 92, 'inout_sine'), (36, *r, 'inout_sine'))
    c.cam(rot=[[0, -2.4, 0, 0], [9, -2.0, .2, .3, 'inout_sine'], [18, -1.6, 0, 0, 'inout_sine'], [27, -2.0, -.2, -.3, 'inout_sine'], [36, -2.4, 0, 0, 'inout_sine']])
    return c


def cast_raise():
    """地の力をすくい上げる。沈んだ膝から伸び上がり、右掌が胸の前を通って天へ抜ける。"""
    c = cast('cast_raise', 22, fade=(.5, 5))
    c.key(0, BASE, hips=(-8, -12, 0), hips_pos=(0, -3.4, .6), torso=(-10, -8, 0), chest=(-10, -10, 0), look=(-4, 0, 0), foot_r=(3.4, 0, 3.4, 0, 30), foot_l=(-2.8, 0, -4.2, 0, 6),
          aim_r=(.28, -.80, -.50), forearm_r=(30, 0, 0), aim_l=(-.25, -.70, -.65), forearm_l=(40, 0, 0))
    c.set(1.7, 'out_quad', hips=(-18, -20, 0), hips_pos=(.4, -6.2, .8), torso=(-16, -12, 0), chest=(-16, -16, -4), look=(-3, 0, 0), aim_r=(.42, -1, -.05), forearm_r=(20, 0, 0), aim_l=(-.20, -.95, -.40), forearm_l=(24, 0, 0), knee_r=22, knee_l=14)
    c.key(3.4, BASE, hips=(14, 16, 0), hips_pos=(-.4, .1, -2.0), torso=(8, 10, 0), chest=(12, 14, 6), look=(10, 0, 4), foot_r=(3.2, 0, 5.0, -44, 24), foot_l=(-2.8, 0, -5.0, 0, 4), knee_r=4, knee_l=4,
          aim_r=(.52, .92, -.62), forearm_r=(34, 0, 0), elbow_r=-10, arm_r_pos=(0, 1.0, -.6), aim_l=(-.62, .06, -.86), forearm_l=(62, 0, 0), elbow_l=0, ease='out_back')
    c.hold(3.4, 10, dict(hips_pos=(0, .3, .2), chest=(2, 2, 0), aim_r=(.02, .05, .10), aim_l=(0, .08, 0)))
    c.key(22, END, foot_r=(3.0, 0, 3.6, 0, 30), foot_l=(-2.6, 0, -4.4, 0, 4), arm_r_pos=(0, 0, 0), ease='inout_sine')
    c.tremble(.4, 4, 10, bones=('arm_r', 'arm_l'))
    finish(c, forearm_r=.6)
    fp(c, 'r', (0, (5.0, -8.6, -10), (9.4, -14, -3.4), -60), (1.7, (5.6, -10.4, -10.6), (9.8, -15.4, -4), -80, 'out_quad'), (3.4, (7.6, -.6, -12), (10.8, -9.4, -5), -84, 'out_back'), (10, (7.8, -.2, -11.8), (11, -9.2, -4.8), -86, 'out_sine'), off(20))
    fp(c, 'l', (0, (4.8, -8.4, -10.4), (9.2, -13.8, -3.6), -50), (1.7, (5.0, -10, -10.8), (9.4, -15, -4), -76, 'out_quad'), (3.4, (7.4, -5.6, -11.4), (11.4, -12, -4), -80, 'out_back'), (10, (7.6, -5.4, -11.2), (11.6, -12, -4), -82, 'out_sine'), off(20))
    c.cam(rot=[[0, -.8, 0, 0], [1.7, -2.4, 0, .6, 'out_quad'], [3.4, 2.8, 0, -.8, 'out_cubic'], [10, 1.2, 0, 0, 'inout_sine'], [21, 0, 0, 0, 'inout_sine']])
    c.ev([2.2, 'sound:taijutsu.whoosh_light'])
    return c


# ================================================================ 天

SK = dict(BASE, hips=(-8, -34, 0), hips_pos=(.8, -5.4, 1.4), torso=(-10, -16, 0), chest=(-4, -22, -6), look=(26, 6, 0), foot_r=(3.8, 0, 5.0, 0, 48), foot_l=(-3.0, 0, -4.4, 0, 6), knee_r=20,
          aim_r=(.45, -.75, .42), forearm_r=(58, 0, 0), aim_l=(-.10, .80, -.85), forearm_l=(14, 0, 0))
SK_R, SK_L = ((8.0, -7.4, -8.6), (12, -13.6, -2), -40), ((7.4, -2.6, -12.4), (10.6, -10.4, -4.8), 30)


def cast_sky_hold():
    """天を左手で差し、右手は腰の後ろで気を絞る。仰ぎ見たまま深く沈む。"""
    c = cast('cast_sky_hold', 44, 'loop', fade=(3, 1))
    c.key(0, SK)
    c.set(22, 'inout_sine', hips_pos=(1.0, -6.1, 1.8), chest=(-7, -26, -8), look=(29, 6, 0), aim_r=(.50, -.68, .60), aim_l=(-.06, .86, -.80))
    c.key(44, SK, ease='inout_sine')
    c.tremble(.45, bones=('chest', 'arm_r'))
    fp(c, 'r', (0, *SK_R), (22, (8.3, -7.9, -8.2), (12.2, -14, -1.8), -46, 'inout_sine'), (44, *SK_R, 'inout_sine'))
    fp(c, 'l', (0, *SK_L), (22, (7.2, -2.2, -12.6), (10.5, -10.2, -4.9), 32, 'inout_sine'), (44, *SK_L, 'inout_sine'))
    c.cam(rot=[[0, 1.6, 0, .5], [22, 2.4, 0, .9, 'inout_sine'], [44, 1.6, 0, .5, 'inout_sine']])
    return c


def cast_sky():
    """腰の後ろから右腕を天へ突き上げる。左手の先から右手の先まで、体が斜めの一本線になる。"""
    c = cast('cast_sky', 24, fade=(.8, 5))
    c.key(0, SK, hips_pos=(.6, -4.6, 1.2))
    c.set(1.4, 'out_quad', hips=(-12, -40, 0), hips_pos=(1.0, -6.4, 1.8), chest=(-10, -28, -8), aim_r=(.50, -.80, .55), aim_l=(.02, .70, -.95))
    c.key(3.2, BASE, hips=(8, 24, 6), hips_pos=(-1.0, -.6, -2.0), torso=(8, 12, 6), chest=(12, 20, 12), look=(34, -4, 6), foot_r=(4.2, 0, 5.8, -46, 26), foot_l=(-3.0, 0, -4.8, 0, 6), knee_r=0, knee_l=8,
          aim_r=(-.02, 1, -.10), forearm_r=(2, 0, 0), elbow_r=0, arm_r_pos=(-.2, 2.0, 0), aim_l=(-.62, -.72, .36), forearm_l=(10, 0, 0), ease='out_expo')
    c.hold(3.2, 12, dict(hips_pos=(0, .4, 0), chest=(2, 2, 1), aim_l=(-.08, .06, .05), look=(2, 0, 0)))
    c.key(24, END, foot_r=(3.0, 0, 3.6, 0, 30), foot_l=(-2.6, 0, -4.4, 0, 4), arm_r_pos=(0, 0, 0), ease='inout_sine')
    c.tremble(.4, 3.5, 12, bones=('arm_r', 'chest'))
    finish(c)
    fp(c, 'r', (0, *SK_R), (1.4, (8.4, -8.4, -8), (12.4, -14.4, -1.6), -50, 'out_quad'), (3.2, (7.2, 2.2, -10.4), (9.6, -8, -6.4), 20, 'out_expo'), (12, (7.3, 2.4, -10.2), (9.7, -7.8, -6.2), 18, 'out_sine'), off(22))
    fp(c, 'l', (0, *SK_L), (3.0, *off(0)[1:4], 'out_quad'), off(22))
    c.cam(rot=[[0, 1.6, 0, .5], [1.4, -1.6, 0, 1.0, 'out_quad'], [3.2, 4.4, 0, -1.2, 'out_expo'], [12, 2.6, 0, -.4, 'inout_sine'], [23, 0, 0, 0, 'inout_sine']])
    c.ev([2.0, 'sound:taijutsu.whoosh_heavy'])
    return c


# ================================================================ 突進の爪

CL = dict(BASE, hips=(-30, -24, 0), hips_pos=(.6, -6.6, .6), torso=(-16, -10, 0), chest=(-14, -16, -6), look=(2, 0, -4), foot_r=(3.8, 0, 8.4, -40, 34), foot_l=(-3.2, 0, -5.4, 0, 8), knee_l=20,
          aim_r=(.55, -.98, .52), forearm_r=(6, 0, 0), aim_l=(.45, .16, -1), forearm_l=(66, 0, 0), elbow_l=70)
CL_R, CL_L = ((7.6, -9.0, -9.6), (12.6, -12.8, -2.2), -30), ((2.4, -8.4, -11.6), (9.6, -11.6, -4.8), 94)


def cast_dash_claw_hold():
    """地に伏せる獣。右腕を後ろへ垂らして爪で地を掻き、左腕で顔を隠して睨む。"""
    c = cast('cast_dash_claw_hold', 32, 'loop', mask='full', fade=(3, 1))
    c.key(0, CL)
    c.set(16, 'inout_sine', hips_pos=(.8, -7.1, 1.3), torso=(-19, -11, 0), chest=(-15, -20, -8), aim_r=(.62, -.98, .70), look=(3, 0, -6))
    c.key(32, CL, ease='inout_sine')
    c.tremble(.7, bones=('chest', 'arm_r', 'forearm_r'))
    fp(c, 'r', (0, *CL_R), (16, (8.0, -9.4, -9.0), (12.9, -13.2, -1.9), -34, 'inout_sine'), (32, *CL_R, 'inout_sine'))
    fp(c, 'l', (0, *CL_L), (16, (2.6, -8.6, -11.4), (9.7, -11.8, -4.7), 96, 'inout_sine'), (32, *CL_L, 'inout_sine'))
    c.cam(rot=[[0, -.6, 0, .8], [16, -1.0, 0, 1.4, 'inout_sine'], [32, -.6, 0, .8, 'inout_sine']])
    return c


def cast_dash_claw():
    """地を蹴って一直線に貫く。右の爪が先、体は矢。着いた先で低く滑って止まる。"""
    c = cast('cast_dash_claw', 24, mask='full', fade=(.5, 5))
    c.key(0, CL)
    c.set(.9, 'out_quad', hips_pos=(.8, -7.8, 2.4), chest=(-16, -26, -8), aim_l=(-.35, -.45, -.95), forearm_l=(40, 0, 0))
    dash = dict(BASE, hips=(-52, 30, 0), hips_pos=(0, -4.4, -3.4), torso=(-14, 14, 0), chest=(-8, 24, 0), look=(4, 0, -8), foot_r=(2.6, 2.6, 13.0, -66, 8), foot_l=(-2.4, 0, -6.4, 0, 2), knee_r=0, knee_l=0,
                aim_r=(-.06, -.02, -1), forearm_r=(2, 0, 0), arm_r_pos=(-.3, .3, -2.2), aim_l=(-.55, .22, .95), forearm_l=(16, 0, 0), elbow_l=0)
    c.key(2.2, dash, ease='out_expo')
    c.hold(2.2, 6.5, dict(hips_pos=(0, .4, -.6), chest=(0, 3, 0), aim_l=(-.05, .12, 0), foot_r=(0, .8, .4)))
    stop = dict(BASE, hips=(-26, 44, 0), hips_pos=(-.4, -7.0, .6), torso=(-16, 20, 4), chest=(-14, 30, 8), look=(-2, 14, 0), foot_r=(4.6, 0, 7.6, -20, 30), foot_l=(-3.4, 0, -6.6, 12, 4), knee_r=6, knee_l=24,
                aim_r=(-.95, -.45, .10), forearm_r=(14, 0, 0), arm_r_pos=(0, 0, 0), aim_l=(-.62, -.86, -.10), forearm_l=(14, 0, 0))
    c.key(9.0, stop, ease='out_quart')
    c.hold(9.0, 14, dict(chest=(2, 3, 0), hips_pos=(0, .4, .2)))
    c.set(18, 'inout_sine', aim_r=(-.10, -.55, -1), forearm_r=(40, 0, 0))
    c.key(24, END, foot_r=(3.4, 0, 4.0, 0, 30), foot_l=(-2.8, 0, -4.4, 0, 6), ease='inout_cubic')
    finish(c)
    fp(c, 'r', (0, *CL_R), (.9, (8.6, -9.8, -8), (13.2, -13.8, -1.4), -40, 'out_quad'), (2.2, (4.4, -5.8, -14.4), (9.4, -10.4, -4.6), 84, 'out_expo'), (6.5, (4.4, -6.0, -14.8), (9.4, -10.6, -4.8), 88, 'out_sine'), (8.6, (-6.4, -8.0, -10), (3.4, -11.6, -4), 100, 'out_quad'), (14, (-7.4, -9.6, -9), (2.6, -13, -3.6), 100, 'out_sine'), off(22))
    fp(c, 'l', (0, *CL_L), (2.2, *off(0)[1:4], 'out_expo'), off(22))
    c.cam(rot=[[0, -.6, 0, .8], [.9, .8, 0, 1.4, 'out_quad'], [2.2, -1.6, 0, -2.2, 'out_expo'], [6.5, -.6, 0, -1.4, 'out_sine'], [9, .4, 1.0, 1.0, 'out_quad'], [22, 0, 0, 0, 'inout_sine']])
    c.ev([.9, 'sound:taijutsu.whoosh_heavy'], [1.2, 'fx:core/step_dust@root'], [7.2, 'fx:core/step_dust@root'], [8.6, 'fx:core/step_dust@root'])
    return c


# ================================================================ 気を放つ・合掌・印

def cast_aura():
    """丸めた体を一気に開いて気を噴き出す。両拳を腰の横へ開き、胸を張って震える。"""
    c = cast('cast_aura', 26, fade=(.5, 6))
    c.key(0, BASE, hips=(-8, 6, 0), hips_pos=(0, -3.4, .4), torso=(-14, 4, 0), chest=(-18, 4, 0), look=(-16, 0, 0), foot_r=(4.4, 0, 1.6, 0, 30), foot_l=(-4.2, 0, -1.6, 0, 18), knee_r=16, knee_l=14,
          aim_r=(-.30, -.38, -1), forearm_r=(76, 0, 0), elbow_r=60, aim_l=(.30, -.62, -1), forearm_l=(76, 0, 0), elbow_l=60)
    c.set(2.0, 'out_quad', hips=(-12, 8, 0), hips_pos=(0, -5.6, .8), torso=(-18, 4, 0), chest=(-24, 4, 0), look=(-26, 0, 0), aim_r=(-.42, -.52, -.9), aim_l=(.42, -.78, -.9))
    c.key(3.6, BASE, hips=(8, 10, 0), hips_pos=(0, -3.0, -.8), torso=(8, 4, 0), chest=(14, 6, 0), look=(12, -4, -4), foot_r=(5.0, 0, 2.2, 0, 32), foot_l=(-4.8, 0, -2.6, 0, 16), knee_r=18, knee_l=20,
          aim_r=(.86, -.62, .16), forearm_r=(62, 0, 0), elbow_r=0, arm_r_pos=(.4, .3, .3), aim_l=(-.86, -.56, .10), forearm_l=(66, 0, 0), elbow_l=0, arm_l_pos=(-.4, .3, .3), ease='out_expo')
    c.set(8, 'out_sine', chest=(8, 6, 0), look=(5, -4, -4), hips_pos=(0, -3.6, -.8), aim_r=(.82, -.70, .20), aim_l=(-.82, -.66, .14))
    c.set(14, 'inout_sine', chest=(10, 6, 0), look=(4, -2, -2), hips_pos=(0, -3.2, -.7), aim_r=(.84, -.66, .16), aim_l=(-.84, -.62, .12))
    c.key(26, END, foot_r=(3.6, 0, 3.0, 0, 30), foot_l=(-3.4, 0, -3.2, 0, 8), arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0), ease='inout_sine')
    c.tremble(1.0, 3.5, 13, bones=('chest', 'arm_r', 'arm_l', 'head'))
    c.held = (3.6, 15)
    finish(c, aim_l=.25, forearm_l=.45)
    for s in 'rl':
        fp(c, s, (0, (1.6, -7.0, -9.4), (9.0, -11, -4), 80), (2.0, (.2, -7.6, -8.8), (8.4, -11.6, -3.4), 84, 'out_quad'), (3.6, (9.2, -6.0, -10.6), (13.2, -12.4, -3), 20, 'out_expo'), (14, (9.0, -6.6, -10.4), (13, -13, -3), 24, 'out_sine'), off(24))
    c.cam(rot=[[0, -.8, 0, 0], [2.0, -2.2, 0, 0, 'out_quad'], [3.6, 2.4, 0, 0, 'out_expo'], [6, .8, .4, .5, 'inout_sine'], [9, 1.0, -.3, -.4, 'inout_sine'], [14, .6, 0, 0, 'inout_sine'], [25, 0, 0, 0, 'inout_sine']])
    c.ev([3.2, 'fx:core/step_dust@root'])
    return c


CP = dict(BASE, hips=(6, -8, 0), hips_pos=(0, -2.6, 1.0), torso=(8, -4, 0), chest=(14, -4, 0), look=(8, 0, 0), foot_r=(4.0, 0, 2.8, 0, 30), foot_l=(-3.6, 0, -2.8, 0, 12), knee_r=16, knee_l=14,
          aim_r=(1, .34, -.10), forearm_r=(22, 0, 0), elbow_r=-30, aim_l=(-1, .16, -.18), forearm_l=(22, 0, 0), elbow_l=-30)
CP_S = ((10.6, -3.6, -11), (14.4, -9.6, -2.8), 0)


def cast_clap_hold():
    """両腕を翼のように開いて大気を抱える。合わさる前の、張り詰めた間。"""
    c = cast('cast_clap_hold', 48, 'loop', fade=(4, 1))
    c.key(0, CP)
    c.set(24, 'inout_sine', hips_pos=(0, -3.2, 1.4), chest=(18, -4, 0), look=(12, 0, 0), aim_r=(1, .48, .06), aim_l=(-1, .30, -.02), forearm_r=(28, 0, 0), forearm_l=(28, 0, 0))
    c.key(48, CP, ease='inout_sine')
    c.tremble(.35, bones=('chest', 'arm_r', 'arm_l'))
    for s in 'rl':
        fp(c, s, (0, *CP_S), (24, (10.9, -3.0, -10.6), (14.6, -9.2, -2.6), -6, 'inout_sine'), (48, *CP_S, 'inout_sine'))
    c.cam(rot=[[0, .8, 0, 0], [24, 1.5, 0, 0, 'inout_sine'], [48, .8, 0, 0, 'inout_sine']])
    return c


def cast_clap():
    """大きく開いた両腕を胸の前で打ち合わせる。衝撃が背へ抜け、頭を垂れて余韻を聴く。"""
    c = cast('cast_clap', 28, fade=(.8, 6))
    c.key(0, CP, chest=(10, -4, 0), aim_r=(.95, .25, -.35), aim_l=(-.95, .10, -.40))
    c.set(1.8, 'out_quad', hips_pos=(0, -2.0, 1.6), chest=(20, -4, 0), torso=(10, -4, 0), look=(12, 0, 0), aim_r=(1, .50, .10), aim_l=(-1, .34, .04))
    shut = dict(BASE, hips=(-8, 4, 0), hips_pos=(0, -5.0, -1.2), torso=(-12, 2, 0), chest=(-14, 2, 0), look=(-20, 0, 0), foot_r=(4.2, 0, 3.0, 0, 30), foot_l=(-3.8, 0, -3.4, 0, 12), knee_r=24, knee_l=22,
                aim_r=(-.50, -.12, -1), forearm_r=(60, 0, 0), elbow_r=26, aim_l=(.50, -.12, -1), forearm_l=(60, 0, 0), elbow_l=26)
    c.key(3.2, shut, ease='in_quad')
    c.set(4.0, 'out_quad', hips_pos=(0, -5.5, -1.0), aim_r=(-.42, -.08, -1), aim_l=(.42, -.08, -1), chest=(-9, 2, 0))
    c.set(5.4, 'inout_sine', hips_pos=(0, -4.6, -1.0), aim_r=(-.50, -.10, -1), aim_l=(.50, -.10, -1), chest=(-12, 2, 0), look=(-16, 0, 0))
    c.key(16, shut, hips_pos=(0, -4.0, -.8), chest=(-10, 2, 0), torso=(-9, 2, 0), look=(-10, 0, 0), aim_r=(-.50, -.04, -1), aim_l=(.50, -.04, -1), ease='inout_sine')
    c.key(28, END, foot_r=(3.4, 0, 3.4, 0, 30), foot_l=(-3.0, 0, -3.4, 0, 8), ease='inout_sine')
    c.tremble(.9, 3.2, 7, bones=('chest', 'arm_r', 'arm_l', 'head'))
    c.steps().lag(look=-.2, forearm_r=.2, forearm_l=.2)
    for s in 'rl':
        fp(c, s, (0, *CP_S), (1.8, (11.4, -2.6, -10), (15, -8.8, -2.2), -8, 'out_quad'), (3.2, (3.0, -7.0, -12), (9.6, -12.4, -4.8), 0, 'in_quad'), (4.0, (3.6, -6.8, -12), (10, -12.2, -4.8), -4, 'out_quad'), (5.4, (3.0, -7.0, -12), (9.6, -12.4, -4.8), 0, 'inout_sine'), (16, (3.0, -7.3, -11.8), (9.6, -12.8, -4.8), 0, 'inout_sine'), off(26))
    c.cam(rot=[[0, .8, 0, 0], [1.8, 1.8, 0, 0, 'out_quad'], [3.2, -2.6, 0, 0, 'in_quad'], [4.4, .6, 0, .6, 'out_quad'], [6, -.6, 0, -.3, 'inout_sine'], [16, -.2, 0, 0, 'inout_sine'], [26, 0, 0, 0, 'inout_sine']])
    c.ev([1.9, 'sound:taijutsu.whoosh_heavy'], [3.1, 'shake:0.35'], [3.2, 'fx:core/step_dust@root'])
    return c


def cast_seal_hold():
    """最後の印を解かずに保つ。静かに沈み、息を吐き、目だけが前を向く。"""
    c = cast('cast_seal_hold', 28, fade=(1, 6), sign=17)
    seal = dict(BASE, hips=(-2, -10, 0), hips_pos=(0, -2.4, .4), torso=(-6, 2, 0), chest=(-8, 4, 0), look=(-6, 0, 0), foot_r=(2.6, 0, 3.2, 0, 34), foot_l=(-2.2, 0, -2.4, 0, 6), knee_r=10, knee_l=8,
                aim_r=(-.46, -.02, -1), forearm_r=(64, 0, 0), elbow_r=20, aim_l=(.46, -.02, -1), forearm_l=(64, 0, 0), elbow_l=20)
    c.key(0, seal, hips_pos=(0, -1.6, .4), look=(-2, 0, 0))
    c.set(1.6, 'out_quad', hips_pos=(0, -1.2, .7), chest=(-2, 4, 0), look=(2, 0, 0), aim_r=(-.46, .04, -1), aim_l=(.46, .04, -1))
    c.key(3.4, seal, hips_pos=(0, -4.2, -.2), torso=(-10, 2, 0), chest=(-14, 4, 0), look=(-14, 2, -3), aim_r=(-.46, -.12, -1), aim_l=(.46, -.12, -1), ease='out_cubic')
    c.key(11, seal, hips_pos=(0, -3.2, 0), chest=(-8, 4, 0), look=(-7, 1, -2), ease='inout_sine')
    c.key(18, seal, hips_pos=(0, -3.7, 0), chest=(-11, 4, 0), look=(-9, 1, -2), ease='inout_sine')
    c.set(23, 'inout_sine', aim_r=(-.05, -.35, -1), aim_l=(.05, -.35, -1))
    c.key(28, END, ease='inout_sine')
    c.steps(hold=False).lag(look=.5)
    for s in 'rl':
        fp(c, s, (0, (3.0, -6.4, -11.4), (9.4, -12.2, -4.6), 0), (3.4, (3.0, -7.6, -11.2), (9.4, -13.4, -4.6), 0, 'out_cubic'), (11, (3.0, -7.0, -11.4), (9.4, -12.8, -4.6), 0, 'inout_sine'), (18, (3.0, -7.4, -11.2), (9.4, -13.2, -4.6), 0, 'inout_sine'), off(26))
    c.cam(rot=[[0, 0, 0, 0], [3.4, -1.2, 0, 0, 'out_cubic'], [11, .2, 0, 0, 'inout_sine'], [18, -.4, 0, 0, 'inout_sine'], [27, 0, 0, 0, 'inout_sine']])
    return c


ALL = [cast_breath, cast_point, cast_double_palm_hold, cast_double_palm, cast_throw_hold, cast_throw, cast_throw_side, cast_sweep, cast_ground_one, cast_ground_hold, cast_raise, cast_sky_hold, cast_sky,
       cast_dash_claw_hold, cast_dash_claw, cast_aura, cast_clap_hold, cast_clap, cast_seal_hold]


def clips():
    return low_holds({c.path: c for c in (f() for f in ALL)})
