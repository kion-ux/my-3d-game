"""砂遁だけの動き。時刻は Java の定数（jutsu/pack/saton）と合わせる"""
import math

from ..anim import Clip
from .clips_cast import cast
from .clips_kamae import BASE, END, fp, off
from .poses import *

# 合掌（cast_clap の決めと同じ形）
GASSHOU = dict(BASE, hips=(-8, 4, 0), hips_pos=(0, -4.0, -.8), torso=(-9, 2, 0), chest=(-10, 2, 0), look=(-10, 0, 0), foot_r=(4.2, 0, 3.0, 0, 30), foot_l=(-3.8, 0, -3.4, 0, 12), knee_r=24, knee_l=22,
               aim_r=(-.50, -.04, -1), forearm_r=(60, 0, 0), elbow_r=26, aim_l=(.50, -.04, -1), forearm_l=(60, 0, 0), elbow_l=26)


def karesansui():
    """合掌のまま動かない → 一歩だけ踏み出す(42) → 掬い上げた両腕で波を立てる(70) → 振り下ろす(102) → 立ち直って、もう一度手を合わせる。
    枯山水・砂津波の放った後 18 tick から始まる。"""
    c = cast('karesansui', 166, fade=(3, 10))
    c.key(0, GASSHOU)
    # 静止。息だけが動く
    c.key(18, GASSHOU, hips_pos=(0, -3.2, -.4), chest=(-7, 2, 0), torso=(-7, 2, 0), look=(-14, 0, 0), ease='inout_sine')
    c.key(24, GASSHOU, hips_pos=(0, -3.6, -.4), chest=(-9, 2, 0), torso=(-7, 2, 0), look=(-16, 0, 0), ease='inout_sine')
    # 重みを後ろへ
    c.key(37, GASSHOU, hips=(-4, 8, 0), hips_pos=(0, -3.0, 2.2), torso=(-2, 4, 0), chest=(-2, 6, 0), look=(-6, 0, 0), foot_r=(4.0, 2.2, 1.4, 14, 24), foot_l=(-3.8, 0, 1.6, 0, 16), ease='inout_sine')
    LOW = dict(BASE, hips=(-14, 26, 0), hips_pos=(0, -6.4, -2.2), torso=(-12, 10, 0), chest=(-12, 14, 0), look=(-6, 0, 0), foot_r=(3.8, 0, -6.2, 0, 14), foot_l=(-4.0, 0, 7.4, 0, 34), knee_r=14, knee_l=26,
               aim_r=(.62, -.72, .50), forearm_r=(12, 0, 0), aim_l=(-.70, -.62, .46), forearm_l=(12, 0, 0))
    c.key(42, LOW, aim_r=(.30, -.60, -.40), aim_l=(-.34, -.56, -.44), forearm_r=(34, 0, 0), forearm_l=(34, 0, 0), ease='in_quad')
    c.key(45, LOW, hips_pos=(0, -7.0, -2.4), ease='out_cubic')
    c.key(49, LOW, hips_pos=(0, -6.7, -2.2), aim_r=(.60, -.84, .30), aim_l=(-.66, -.78, .30), ease='inout_sine')
    UP = dict(LOW, hips=(2, 8, 0), hips_pos=(0, -3.6, -.4), torso=(6, 2, 0), chest=(12, 2, 0), look=(20, 0, 0), aim_r=(.44, 1, -.16), aim_l=(-.44, 1, -.12), forearm_r=(10, 0, 0), forearm_l=(10, 0, 0))
    c.key(60, LOW, hips=(-10, 18, 0), hips_pos=(0, -5.4, -1.4), torso=(-6, 6, 0), chest=(-2, 8, 0), look=(4, 0, 0), aim_r=(.80, .02, -.52), aim_l=(-.84, .0, -.48), forearm_r=(14, 0, 0), forearm_l=(14, 0, 0), ease='inout_sine')
    c.key(70, UP, ease='out_cubic')
    c.key(84, UP, hips_pos=(0, -3.9, .2), chest=(15, 2, 0), aim_r=(.40, 1, .02), aim_l=(-.40, 1, .06), ease='inout_sine')
    c.key(94, UP, hips=(6, 10, 0), hips_pos=(0, -3.0, 1.2), torso=(9, 4, 0), chest=(20, 4, 0), look=(12, 0, 0), aim_r=(.30, 1, .34), aim_l=(-.30, 1, .38), forearm_r=(26, 0, 0), forearm_l=(26, 0, 0), ease='inout_sine')
    DOWN = dict(LOW, hips=(-20, 10, 0), hips_pos=(0, -7.6, -3.4), torso=(-16, 4, 0), chest=(-20, 4, 0), look=(-2, 0, 0), aim_r=(.26, -.34, -1), aim_l=(-.26, -.38, -1), forearm_r=(5, 0, 0), forearm_l=(5, 0, 0))
    c.key(102, DOWN, ease='in_cubic')
    c.key(104, DOWN, hips_pos=(0, -8.4, -3.6), chest=(-25, 4, 0), aim_r=(.30, -.56, -1), aim_l=(-.30, -.60, -1), ease='out_cubic')
    c.key(120, DOWN, hips_pos=(0, -7.6, -3.2), chest=(-19, 4, 0), look=(2, 0, 0), aim_r=(.30, -.44, -1), aim_l=(-.30, -.48, -1), ease='inout_sine')
    # 残心
    TATSU = dict(GASSHOU, hips=(-2, 4, 0), hips_pos=(0, -1.2, 0), torso=(-2, 2, 0), chest=(-2, 2, 0), look=(0, 0, 0), foot_r=(3.0, 0, -1.6, 0, 14), foot_l=(-3.0, 0, 2.2, 0, 12), knee_r=6, knee_l=6)
    c.key(136, TATSU, ease='inout_sine')
    c.key(150, TATSU, torso=(-8, 2, 0), chest=(-10, 2, 0), look=(-20, 0, 0), hips_pos=(0, -1.5, .2), ease='inout_sine')
    c.key(166, END, foot_r=(3.4, 0, -1.6, 0, 20), foot_l=(-3.0, 0, 2.2, 0, 12), ease='inout_sine')
    c.lag(forearm_r=.4, forearm_l=.5)
    for s, k in (('r', 0), ('l', .3)):
        fp(c, s, (0, (3.0, -7.3, -11.8), (9.6, -12.8, -4.8), 0), (24, (3.0, -7.6, -11.6), (9.6, -13, -4.8), 0, 'inout_sine'), (37, (3.0, -7.0, -11.4), (9.6, -12.6, -4.6), 0, 'inout_sine'), (43 + k, (10, -11.5, -8.4), (14, -18, -2), 20, 'in_quad'),
           (52, (11.6, -11, -8), (15, -17, -2), 30, 'inout_sine'), (64 + k, (11.8, -3.4, -11), (15.8, -11, -5), 40, 'inout_sine'), (72, (11.4, 1.8, -11.2), (15.6, -7, -5), 50, 'out_cubic'), (92, (11.0, 2.6, -10.8), (15.4, -6, -5), 50, 'inout_sine'),
           (102 + k * .5, (7.6, -7.4, -12.4), (12.4, -14, -5), 80, 'in_cubic'), (105, (8.0, -8.8, -11.8), (12.6, -15.6, -5), 80, 'out_cubic'), (118, (8.4, -9.0, -11.2), (12.6, -16, -4), 70, 'inout_sine'), (136, (3.2, -8.0, -11.4), (9.8, -13.4, -4.6), 0, 'inout_sine'),
           (150, (3.2, -8.3, -11.2), (9.8, -13.7, -4.6), 0, 'inout_sine'), off(163))
    c.cam(rot=[[0, 0, 0, 0], [37, .8, 0, 0, 'inout_sine'], [42, -1.8, 0, .5, 'in_quad'], [46, -.4, 0, 0, 'out_quad'], [70, 1.6, 0, 0, 'inout_sine'], [94, 2.2, 0, 0, 'inout_sine'], [102, -2.6, 0, 0, 'in_cubic'], [108, -.6, 0, 0, 'out_quad'], [136, 0, 0, 0, 'inout_sine']])
    c.ev([42, 'shake:0.25'], [42, 'fx:core/step_dust@root'], [101.6, 'shake:0.5'])
    return c


def karesansui_kaesu():
    """見えない大きな器を抱え、ぐるりと天地を返し、両の拳を腰へ引き寄せる(54)。"""
    c = cast('karesansui_kaesu', 72, fade=(2, 8))
    P = dict(BASE, hips=(-2, -8, 0), hips_pos=(0, -3.0, .4), torso=(-2, -2, 0), chest=(2, -4, 0), look=(12, 0, 0), foot_r=(4.4, 0, 2.6, 0, 26), foot_l=(-4.2, 0, -3.0, 0, 16), knee_r=14, knee_l=14, forearm_r=(26, 0, 0), forearm_l=(26, 0, 0))
    c.key(0, P, aim_r=(.5, -.4, -1), aim_l=(-.5, -.4, -1))
    c.key(8, P, chest=(8, -4, 0), aim_r=(.20, 1, -.72), aim_l=(-.16, -.34, -1), forearm_r=(16, 0, 0), ease='out_cubic')
    c.key(14, P, chest=(9, -5, 0), hips_pos=(0, -2.6, .6), aim_r=(.16, 1, -.60), aim_l=(-.12, -.42, -1), forearm_r=(16, 0, 0), ease='inout_sine')
    c.key(19, P, chest=(4, 6, 6), aim_r=(1, .10, -.80), aim_l=(-1, .22, -.80), look=(14, 0, 4), ease='in_quad')
    c.key(24, P, chest=(6, 8, 0), aim_r=(.16, -.42, -1), aim_l=(-.18, 1, -.60), forearm_l=(16, 0, 0), look=(14, 0, 0), ease='out_cubic')
    c.key(32, P, chest=(4, 4, 0), hips_pos=(0, -3.6, -.4), aim_r=(.24, .14, -1), aim_l=(-.24, .22, -1), forearm_r=(6, 0, 0), forearm_l=(6, 0, 0), look=(4, 0, 0), ease='inout_sine')
    PULL = dict(P, hips=(6, -4, 0), hips_pos=(0, -5.6, 2.6), torso=(6, 0, 0), chest=(10, 0, 0), look=(-2, 0, 0), aim_r=(.44, -.66, .64), forearm_r=(96, 0, 0), aim_l=(-.44, -.66, .64), forearm_l=(96, 0, 0))
    c.key(44, PULL, hips_pos=(0, -4.6, 1.4), aim_r=(.36, -.2, -.60), aim_l=(-.36, -.2, -.60), forearm_r=(60, 0, 0), forearm_l=(60, 0, 0), ease='inout_sine')
    c.key(54, PULL, ease='in_quad')
    c.key(56, PULL, hips_pos=(0, -6.2, 2.8), chest=(6, 0, 0), ease='out_cubic')
    c.key(72, END, ease='inout_sine')
    c.lag(forearm_r=.4, forearm_l=.4)
    c.view('r', [(0, *FP_OFF_R), (8, (7.6, 3.6, -12), (12.6, -5, -6), 50, 'out_cubic'), (14, (7.4, 4.0, -12), (12.6, -4.6, -6), 50, 'inout_sine'), (19, (11.6, -2.0, -11.4), (15.6, -10, -5), 60, 'in_quad'), (24, (7.4, -8.2, -12), (12.6, -14.6, -5), 70, 'out_cubic'),
                 (32, (7.0, -5.4, -13.2), (12, -12, -6), 60, 'inout_sine'), (54, (8.6, -10.4, -7.6), (13, -15, -1), 40, 'in_quad'), (58, (8.8, -10.8, -7.4), (13, -15.4, -1), 40, 'out_quad'), (70, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (8, (-7.4, -8.2, -12), (-12.6, -14.6, -5), 70, 'out_cubic'), (14, (-7.2, -8.6, -12), (-12.6, -15, -5), 70, 'inout_sine'), (19, (-11.6, -2.6, -11.4), (-15.6, -10, -5), 60, 'in_quad'), (24, (-7.6, 3.6, -12), (-12.6, -5, -6), 50, 'out_cubic'),
                 (32, (-7.0, -5.2, -13.2), (-12, -12, -6), 60, 'inout_sine'), (54, (-8.6, -10.4, -7.6), (-13, -15, -1), 40, 'in_quad'), (58, (-8.8, -10.8, -7.4), (-13, -15.4, -1), 40, 'out_quad'), (70, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [8, 1.4, 0, -1, 'out_cubic'], [19, .6, 0, 2.2, 'inout_sine'], [24, .8, 0, 0, 'out_cubic'], [54, 1.6, 0, 0, 'in_quad'], [57, -1.4, 0, 0, 'out_quad'], [70, 0, 0, 0, 'inout_sine']])
    c.ev([54, 'shake:0.4'])
    return c


# ---------------------------------------------------------------- 黒鉄の大太刀
# 柄を両手で握り、裂け目の火の上へ差し出す（刃は前へ伸びる）
KAJI = dict(BASE, hips=(-8, 14, 0), hips_pos=(0, -5.4, .6), torso=(-6, 4, 0), chest=(-8, 6, 0), look=(-14, 0, 0), foot_r=(4.8, 0, -5.4, 0, 18), foot_l=(-4.6, 0, 5.2, 0, 34), knee_r=18, knee_l=20,
            aim_r=(-.34, -.62, -.86), forearm_r=(16, 0, 0), aim_l=(.50, -.80, -.46), forearm_l=(26, 0, 0))
KAJI_R, KAJI_L = ((3.6, -8.4, -13.4), (11.4, -15.6, -4.4), 74), ((-1.0, -10.6, -10.4), (-9.0, -17, -3.6), 74)


def kurogane_ootachi():
    """三つの槌(15, 23, 31)を柄で受け、焼き入れて立て(39)、刃文を見上げ(41〜49)、右後ろへ引いて(52)横一文字(55)。振り抜いたまま残り、刃が砂に還る(76〜98)。"""
    c = cast('kurogane_ootachi', 114, mask='full', fade=(3, 8))
    c.key(0, KAJI)
    c.key(7, KAJI, hips_pos=(0, -4.6, .4), chest=(-3, 6, 0), look=(-10, 0, 0), aim_r=(-.34, -.48, -.9), aim_l=(.50, -.68, -.5), ease='inout_sine')
    for i, t in enumerate((15, 23, 31)):
        k = 1 + .25 * i
        side = -1 if i == 1 else 1
        c.key(t, KAJI, hips_pos=(0, -4.8, .4), chest=(-4, 6, 0), aim_r=(-.34, -.50, -.9), aim_l=(.50, -.70, -.5), ease='inout_sine')
        c.key(t + 1.2, KAJI, hips_pos=(0, -6.4 - .5 * k, 1.0 + .4 * k), chest=(-11 - 2 * k, 6 - 3 * side, 0), look=(-6, 9 * side, 4 * side), aim_r=(-.34, -.86, -.74), aim_l=(.50, -.98, -.36), ease='out_expo')
        c.key(t + 5.4, KAJI, hips_pos=(0, -5.0, .5), chest=(-6, 6, 0), aim_r=(-.34, -.54, -.9), aim_l=(.50, -.72, -.5), ease='inout_sine')
    # 立てる
    TATE = dict(BASE, hips=(0, -18, 0), hips_pos=(0, -3.0, .6), torso=(2, -6, 0), chest=(4, -10, 0), look=(22, 0, -4), foot_r=(4.6, 0, 1.6, 0, 30), foot_l=(-4.4, 0, -3.4, 0, 12), knee_r=12, knee_l=12,
                aim_r=(-.10, -.10, -1), forearm_r=(58, 0, 0), elbow_r=24, aim_l=(.66, -.40, -.86), forearm_l=(40, 0, 0), elbow_l=10)
    c.key(39, TATE, hips_pos=(0, -2.2, 0), look=(12, 0, -2), ease='inout_cubic')
    c.key(42, TATE, ease='out_cubic')
    c.key(49, TATE, chest=(6, -11, 0), look=(28, 0, -4), hips_pos=(0, -3.2, .7), ease='inout_sine')
    # 横一文字
    HIKU = dict(BASE, hips=(-6, -46, 0), hips_pos=(1.4, -5.8, 2.6), torso=(-4, -16, 0), chest=(-4, -36, -10), look=(0, 0, -6), foot_r=(5.0, 0, 6.6, -10, 40), foot_l=(-4.0, 0, -5.6, 0, 10), knee_r=16, knee_l=14,
                aim_r=(.88, -.34, .52), forearm_r=(10, 0, 0), aim_l=(1, -.22, -.18), forearm_l=(26, 0, 0))
    c.key(53, HIKU, ease='inout_cubic')
    c.key(55.2, BASE, hips=(-10, 26, 0), hips_pos=(-.4, -5.4, -2.8), torso=(-8, 16, 4), chest=(-6, 32, 6), look=(0, 4, 0), foot_r=(4.2, 0, 5.6, -28, 26), foot_l=(-3.6, 0, -7.8, 0, 10), knee_r=6, knee_l=22,
          aim_r=(-.40, .02, -1), forearm_r=(4, 0, 0), elbow_r=20, aim_l=(-.50, -.02, -.80), forearm_l=(24, 0, 0), elbow_l=20, ease='in_quad')
    NAGU = dict(BASE, hips=(-8, 42, 0), hips_pos=(-.6, -5.0, -2.6), torso=(-8, 20, 4), chest=(-4, 50, 8), look=(0, 6, 2), foot_r=(4.2, 0, 5.6, -28, 26), foot_l=(-3.6, 0, -7.8, 0, 10), knee_r=6, knee_l=22,
                aim_r=(-1, .16, -.30), forearm_r=(8, 0, 0), aim_l=(-1, .14, .20), forearm_l=(18, 0, 0))
    c.key(57, NAGU, ease='out_quart')
    c.key(61, NAGU, chest=(-2, 53, 8), hips_pos=(-.6, -4.6, -2.4), ease='inout_sine')
    c.key(76, NAGU, chest=(0, 52, 8), hips_pos=(-.6, -4.2, -2.0), aim_r=(-1, .12, -.26), aim_l=(-1, .10, .22), ease='inout_sine')
    # 砂になって指のあいだから落ちるのを、立って見送る
    SUNA = dict(BASE, hips=(-4, -6, 0), hips_pos=(0, -2.4, -1.0), torso=(-4, -2, 0), chest=(-6, -4, 0), look=(-18, -4, 0), foot_r=(3.8, 0, 3.0, -10, 24), foot_l=(-3.4, 0, -4.4, 0, 10), aim_r=(-.10, -.34, -1), forearm_r=(24, 0, 0), elbow_r=-50, aim_l=(.34, -.60, -.80), forearm_l=(30, 0, 0))
    c.key(90, SUNA, ease='inout_sine')
    c.key(100, SUNA, aim_r=(-.06, -.28, -1), look=(-12, -4, 0), ease='inout_sine')
    c.key(114, END, foot_r=(3.4, 0, 1.0, 0, 28), foot_l=(-3.0, 0, -4.4, 0, 8), ease='inout_sine')
    c.lag(look=-.2)
    up = lambda v, d: tuple(a + b for a, b in zip(v, d))
    for q, g, k in (('r', 1, KAJI_R), ('l', -1, KAJI_L)):
        p, e, w = k
        K = [(0, *k), (4, up(p, (0, 1.0, 0)), e, w, 'inout_sine')]
        for t in (15, 23, 31):
            K += [(t, up(p, (0, 1.2, 0)), e, w, 'inout_sine'), (t + 1.2, up(p, (0, -1.8, .8)), up(e, (0, -1, 0)), w, 'out_expo'), (t + 5.4, up(p, (0, .8, 0)), e, w, 'inout_sine')]
        r = g > 0
        K += [(39, (7.2, -4.4, -13.0) if r else (4.6, -9.4, -11.6), (13, -13, -5) if r else (-4.6, -16, -4.4), 80, 'inout_cubic'), (49, (7.4, -4.2, -12.8) if r else (4.8, -9.2, -11.4), (13, -13, -5) if r else (-4.6, -16, -4.4), 80, 'inout_sine'),
              (53, (10.4, -6.2, -8.8) if r else (5.4, -8.4, -9.8), (14.4, -11.4, -1.8) if r else (-4.2, -13.8, -4.2), 92, 'inout_cubic'), (55.2, (1.4, -5.8, -13.2) if r else (-2.4, -7.2, -12), (8.4, -10.6, -5) if r else (-9.0, -12, -4.4), 90, 'in_quad'),
              (57, (-7.6, -5.6, -10.8) if r else (-10.2, -6.4, -9.4), (2.6, -10.6, -5) if r else (-14, -11.6, -3), 92, 'out_quart'), (61, (-8.0, -5.4, -10.4) if r else (-10.6, -6.2, -9.0), (2.4, -10.6, -5) if r else (-14.2, -11.6, -3), 92, 'inout_sine'),
              (76, (-8.2, -5.8, -10.2) if r else (-10.8, -6.6, -8.8), (2.2, -11, -5) if r else (-14.4, -12, -3), 92, 'inout_sine'),
              (90, (4.6, -7.4, -12.6) if r else (-6.4, -10.6, -9.6), (11.6, -14.4, -4.8) if r else (-11, -17.4, -3), 20, 'inout_sine'), (100, (4.8, -7.8, -12.2) if r else (-6.8, -11.4, -9), (11.8, -14.8, -4.6) if r else (-11, -18, -3), 20, 'inout_sine'), (111, *(FP_OFF_R if r else FP_OFF_L), 'inout_sine')]
        c.view(q, K)
    rot = [[0, -.4, 0, 0]]
    for i, t in enumerate((15, 23, 31)):
        rot += [[t, 0, 0, 0, 'inout_sine'], [t + 1, -1.8 - .4 * i, 0, .8 * (-1) ** i, 'out_quad'], [t + 5, 0, 0, 0, 'inout_sine']]
    rot += [[39, .8, 0, 0, 'inout_sine'], [49, 1.6, 0, .6, 'inout_sine'], [53, 0, -1.8, 1.8, 'inout_sine'], [55.2, -.4, 2.0, -2.0, 'in_quad'], [57, 0, 2.4, -2.4, 'out_quad'], [76, 0, 1.6, -1.2, 'inout_sine'], [90, 0, 0, 0, 'inout_sine']]
    c.cam(rot=rot)
    c.ev([54, 'sound:taijutsu.whoosh_heavy'], [55, 'fx:core/step_dust@root'], [55, 'shake:0.5'])
    return c


def sarekidan():
    """右手を熊手に見立てて、右下から左へ低く薙ぐ(3)。手首を返して指先を的へ向け(5)、撃ち終わるまで残す(22)。"""
    c = cast('sarekidan', 34, fade=(1, 5))
    P = dict(BASE, hips=(-6, -26, 0), hips_pos=(.6, -5.2, .8), torso=(-10, -14, 0), chest=(-16, -26, -6), look=(4, 0, 0), foot_r=(4.6, 0, 4.6, 0, 36), foot_l=(-3.8, 0, -4.6, 0, 6), knee_r=18, knee_l=16)
    c.key(0, P, aim_r=(1, -.80, .05), forearm_r=(8, 0, 0), aim_l=(-.30, -.30, -1), forearm_l=(40, 0, 0))
    S = dict(P, hips=(-14, 22, 0), hips_pos=(-.6, -7.2, -2.0), torso=(-16, 12, 0), chest=(-22, 26, 6), foot_r=(4.4, 0, 5.8, -16, 30), foot_l=(-3.8, 0, -6.6, 0, 6), knee_l=26)
    c.key(3.4, S, aim_r=(-.42, -1, -.80), forearm_r=(6, 0, 0), aim_l=(-.80, -.30, .30), forearm_l=(30, 0, 0), ease='in_quad')
    c.key(6.5, S, hips_pos=(-.4, -6.2, -1.6), torso=(-9, 8, 0), chest=(-10, 20, 3), aim_r=(-.10, -.14, -1), forearm_r=(10, 0, 0), aim_l=(-.70, -.50, .40), forearm_l=(44, 0, 0), ease='out_back')
    c.key(22, S, hips_pos=(-.4, -5.8, -1.7), torso=(-8, 8, 0), chest=(-8, 18, 2), aim_r=(-.08, -.08, -1), forearm_r=(8, 0, 0), aim_l=(-.70, -.52, .38), forearm_l=(44, 0, 0), ease='inout_sine')
    c.key(34, END, foot_r=(3.4, 0, 1.6, 0, 20), foot_l=(-3.0, 0, -3.0, 0, 10), ease='inout_sine')
    c.tremble(.7, 7, 22, bones=('arm_r', 'chest'))
    fp(c, 'r', (0, (11.6, -9.6, -8.6), (15.6, -13.6, -2.4), 30), (3.4, (-1.6, -10.4, -11.6), (6.4, -16, -5), 74, 'in_quad'), (6.5, (4.4, -5.8, -13.4), (9.4, -12.4, -5.4), 80, 'out_back'), (22, (4.4, -6.0, -13.2), (9.4, -12.6, -5.2), 80, 'inout_sine'), off(31))
    fp(c, 'l', (0, (-6.4, -7.6, -11.4), (-11, -13, -4), 60), (4, (-12, -11, -7), (-15, -16, -2), 40, 'inout_sine'), (22, (-12, -11.4, -7), (-15, -16.4, -2), 40, 'inout_sine'), off(30))
    c.cam(rot=[[0, 0, -.8, .4], [3.4, -1.2, 1.4, -.9, 'in_quad'], [7, 0, .3, 0, 'out_quad'], [20, 0, 0, 0, 'inout_sine']])
    c.ev([2, 'sound:taijutsu.whoosh_light'], [3.4, 'fx:core/step_dust@root'])
    return c


def sunakashiwade():
    """合わせた手を、砂の両手といっしょに左右へ開き(14)、ひと呼吸置いて、打つ(18)。打った手はしばらく合わせたまま。"""
    c = cast('sunakashiwade', 46, fade=(2, 7))
    P = dict(GASSHOU, foot_r=(4.4, 0, 2.4, 0, 26), foot_l=(-4.0, 0, -2.6, 0, 14))
    c.key(0, P)
    O = dict(P, hips=(-2, 4, 0), hips_pos=(0, -3.4, 1.0), torso=(-1, 2, 0), chest=(6, 2, 0), look=(4, 0, 0))
    c.key(7, O, hips_pos=(0, -3.8, .4), chest=(0, 2, 0), aim_r=(.44, -.10, -1), forearm_r=(30, 0, 0), aim_l=(-.44, -.10, -1), forearm_l=(30, 0, 0), ease='inout_sine')
    c.key(14, O, aim_r=(1, .16, -.52), forearm_r=(12, 0, 0), aim_l=(-1, .16, -.52), forearm_l=(12, 0, 0), ease='inout_sine')
    c.key(16.2, O, chest=(9, 2, 0), hips_pos=(0, -3.2, 1.4), aim_r=(1, .20, -.44), forearm_r=(12, 0, 0), aim_l=(-1, .20, -.44), forearm_l=(12, 0, 0), ease='inout_sine')
    U = dict(P, hips=(-10, 4, 0), hips_pos=(0, -5.2, -1.6), torso=(-9, 2, 0), chest=(-14, 2, 0), look=(4, 0, 0))
    c.key(18, U, aim_r=(-.42, .02, -1), forearm_r=(26, 0, 0), aim_l=(.42, .02, -1), forearm_l=(26, 0, 0), ease='in_cubic')
    c.key(20, U, chest=(-17, 2, 0), hips_pos=(0, -5.8, -1.8), aim_r=(-.42, -.04, -1), forearm_r=(27, 0, 0), aim_l=(.42, -.04, -1), forearm_l=(27, 0, 0), ease='out_cubic')
    c.key(32, U, chest=(-10, 2, 0), hips_pos=(0, -4.6, -1.2), aim_r=(-.42, -.02, -1), forearm_r=(28, 0, 0), aim_l=(.42, -.02, -1), forearm_l=(28, 0, 0), ease='inout_sine')
    c.key(46, END, foot_r=(3.4, 0, 1.6, 0, 20), foot_l=(-3.0, 0, -3.0, 0, 10), ease='inout_sine')
    for s, k in (('r', 1), ('l', 1)):
        fp(c, s, (0, (3.0, -7.3, -11.8), (9.6, -12.8, -4.8), 0), (7, (6.2, -6.8, -12), (11, -12.6, -4.8), 10, 'inout_sine'), (14, (11.6, -4.6, -10.8), (15.8, -11.4, -4), 26, 'inout_sine'), (16.2, (12.2, -4.2, -10.4), (16.2, -11, -3.6), 28, 'inout_sine'),
           (18, (1.9, -5.6, -13.4), (8.4, -11.8, -5.6), 0, 'in_cubic'), (20, (1.9, -6.3, -13.0), (8.4, -12.2, -5.4), 0, 'out_cubic'), (33, (1.9, -6.2, -13.0), (8.4, -12.2, -5.4), 0, 'inout_sine'), off(43))
    c.cam(rot=[[0, 0, 0, 0], [16, 1.0, 0, 0, 'inout_sine'], [18, -1.6, 0, .4, 'in_cubic'], [23, 0, 0, 0, 'out_quad']])
    c.ev([18, 'shake:0.3'])
    return c


def sunakashiwade_nido():
    """打った手を大きく開き(5)、もう一度打つ(9)。"""
    c = cast('sunakashiwade_nido', 36, fade=(1, 7))
    P = dict(GASSHOU, hips=(-10, 4, 0), hips_pos=(0, -4.6, -1.2), torso=(-9, 2, 0), chest=(-10, 2, 0), look=(4, 0, 0), foot_r=(4.4, 0, 2.4, 0, 26), foot_l=(-4.0, 0, -2.6, 0, 14))
    c.key(0, P, aim_r=(-.42, -.02, -1), forearm_r=(28, 0, 0), aim_l=(.42, -.02, -1), forearm_l=(28, 0, 0))
    c.key(5.5, P, hips=(0, 4, 0), hips_pos=(0, -2.6, 1.8), torso=(3, 2, 0), chest=(12, 2, 0), look=(4, 0, 0), aim_r=(1, .34, -.20), forearm_r=(10, 0, 0), aim_l=(-1, .34, -.20), forearm_l=(10, 0, 0), ease='out_cubic')
    c.key(7, P, hips=(0, 4, 0), hips_pos=(0, -2.5, 2.0), torso=(3, 2, 0), chest=(13, 2, 0), look=(4, 0, 0), aim_r=(1, .36, -.16), forearm_r=(10, 0, 0), aim_l=(-1, .36, -.16), forearm_l=(10, 0, 0), ease='inout_sine')
    c.key(9, P, hips_pos=(0, -6.2, -2.2), chest=(-18, 2, 0), aim_r=(-.42, .02, -1), forearm_r=(26, 0, 0), aim_l=(.42, .02, -1), forearm_l=(26, 0, 0), ease='in_cubic')
    c.key(11, P, hips_pos=(0, -6.8, -2.4), chest=(-21, 2, 0), aim_r=(-.42, -.06, -1), forearm_r=(27, 0, 0), aim_l=(.42, -.06, -1), forearm_l=(27, 0, 0), ease='out_cubic')
    c.key(23, P, chest=(-9, 2, 0), aim_r=(-.42, -.02, -1), forearm_r=(28, 0, 0), aim_l=(.42, -.02, -1), forearm_l=(28, 0, 0), ease='inout_sine')
    c.key(36, END, foot_r=(3.4, 0, 1.6, 0, 20), foot_l=(-3.0, 0, -3.0, 0, 10), ease='inout_sine')
    for s in 'rl':
        fp(c, s, (0, (1.9, -6.2, -13.0), (8.4, -12.2, -5.4), 0), (5.5, (13, -3.6, -9.8), (16.8, -10.6, -3), 30, 'out_cubic'), (7, (13.2, -3.4, -9.6), (17, -10.4, -3), 31, 'inout_sine'), (9, (1.9, -5.8, -13.6), (8.4, -12, -5.6), 0, 'in_cubic'),
           (11, (1.9, -6.6, -13.0), (8.4, -12.4, -5.4), 0, 'out_cubic'), (23, (1.9, -6.3, -13.0), (8.4, -12.2, -5.4), 0, 'inout_sine'), off(33))
    c.cam(rot=[[0, 0, 0, 0], [6.5, 1.3, 0, 0, 'out_cubic'], [9, -2.0, 0, -.5, 'in_cubic'], [14, 0, 0, 0, 'out_quad']])
    c.ev([9, 'shake:0.35'])
    return c


def sunabyoubu_taosu():
    """屏風の縁に両手をかけ、体ごと前へ押し倒す(7)。"""
    c = cast('sunabyoubu_taosu', 30, fade=(1, 6))
    P = dict(BASE, hips=(-4, 12, 0), hips_pos=(0, -3.0, 2.2), torso=(4, 4, 0), chest=(8, 4, 0), look=(4, 0, 0), foot_r=(4.0, 0, 6.2, 0, 26), foot_l=(-3.6, 0, -2.6, 0, 6), knee_r=10, knee_l=12)
    c.key(0, P, aim_r=(.20, .30, -1), forearm_r=(46, 0, 0), aim_l=(-.20, .30, -1), forearm_l=(46, 0, 0))
    c.key(3, P, hips_pos=(0, -3.4, 3.0), chest=(13, 6, 0), aim_r=(.26, .62, -.80), forearm_r=(58, 0, 0), aim_l=(-.26, .62, -.80), forearm_l=(58, 0, 0), ease='out_cubic')
    U = dict(P, hips=(-18, 4, 0), hips_pos=(0, -6.8, -4.6), torso=(-14, 0, 0), chest=(-18, 0, 0), look=(6, 0, 0), foot_r=(4.0, 0, 7.4, -18, 26), foot_l=(-3.8, 0, -8.6, 0, 6), knee_l=20)
    c.key(7, U, aim_r=(.12, -.34, -1), forearm_r=(4, 0, 0), aim_l=(-.12, -.34, -1), forearm_l=(4, 0, 0), ease='in_cubic')
    c.key(9.5, U, hips_pos=(0, -7.4, -5.0), chest=(-22, 0, 0), aim_r=(.14, -.52, -1), forearm_r=(4, 0, 0), aim_l=(-.14, -.52, -1), forearm_l=(4, 0, 0), ease='out_cubic')
    c.key(18, U, hips_pos=(0, -6.6, -4.4), chest=(-14, 0, 0), aim_r=(.14, -.30, -1), forearm_r=(8, 0, 0), aim_l=(-.14, -.30, -1), forearm_l=(8, 0, 0), ease='inout_sine')
    c.key(30, END, foot_r=(3.4, 0, 1.6, 0, 20), foot_l=(-3.0, 0, -3.0, 0, 10), ease='inout_sine')
    for s, k in (('r', 0), ('l', .3)):
        fp(c, s, (0, (5.6, -6.4, -11.0), (11, -12.6, -4), 40), (3, (5.8, -4.2, -9.8), (11.4, -11.4, -3), 60, 'out_cubic'), (7 + k, (4.6, -6.6, -14.0), (9.8, -13, -6), 86, 'in_cubic'), (9.5 + k, (4.8, -8.0, -13.4), (9.8, -14.4, -5.6), 88, 'out_cubic'), (18, (4.8, -7.6, -13.2), (9.8, -14, -5.4), 84, 'inout_sine'), off(27))
    c.cam(rot=[[0, 0, 0, 0], [3, 1.0, 0, 0, 'out_cubic'], [7, -2.0, 0, .3, 'in_cubic'], [13, 0, 0, 0, 'out_quad']])
    c.ev([7, 'shake:0.3'], [6.5, 'fx:core/step_dust@root'])
    return c


def sunaho():
    """砂帆に乗る: 艫に半身で深く立ち、右手は後ろの帆綱、左手は船べりの先を探る。舟の揺れを膝で吸う。"""
    c = Clip('player/sunaho', 40, 'loop', mask='full', fade=(5, 5), air=True)
    a = dict(BASE, hips=(-4, 38, 0), hips_pos=(0, -3.6, .6), torso=(-2, -8, 0), chest=(-4, -14, 0), look=(0, 0, 0), foot_r=(3.6, 0, 5.4, 0, 58), foot_l=(-2.6, 0, -4.6, 0, 26), knee_r=14, knee_l=10,
             aim_r=(.62, .70, -.30), forearm_r=(58, 0, 0), aim_l=(-.70, -.62, -.46), forearm_l=(34, 0, 0))
    c.key(0, a)
    c.key(10, a, hips_pos=(.4, -4.6, .5), hips=(-6, 40, 2), chest=(-7, -16, -3), aim_r=(.62, .62, -.36), aim_l=(-.74, -.54, -.44), ease='inout_sine')
    c.key(20, a, hips_pos=(0, -3.2, .7), chest=(-3, -13, 1), aim_r=(.60, .78, -.24), aim_l=(-.68, -.66, -.46), ease='inout_sine')
    c.key(30, a, hips_pos=(-.4, -4.3, .5), hips=(-5, 36, -2), chest=(-6, -15, 3), aim_r=(.64, .66, -.32), aim_l=(-.66, -.70, -.44), ease='inout_sine')
    c.key(40, a, ease='inout_sine')
    c.view('r', [(0, (9.8, -5.0, -10.4), (13.4, -12.2, -2.6), 76), (20, (10.0, -4.0, -10.2), (13.6, -11.4, -2.6), 82, 'inout_sine'), (40, (9.8, -5.0, -10.4), (13.4, -12.2, -2.6), 76, 'inout_sine')])
    c.view('l', [(0, (-9.8, -7.2, -9.8), (-13.2, -14.0, -2.6), 64), (20, (-10.0, -8.0, -9.6), (-13.4, -14.6, -2.6), 58, 'inout_sine'), (40, (-9.8, -7.2, -9.8), (-13.2, -14.0, -2.6), 64, 'inout_sine')])
    return c


def sunaho_ikari():
    """錨を頭上で一回しして(0-3)、体を開いて放り(6)、張った縄にのけぞって踏ん張る(6-26)。"""
    c = cast('sunaho_ikari', 34, fade=(1, 6), air=True)
    P = dict(BASE, hips=(-2, 34, 0), hips_pos=(0, -3.6, 1.2), torso=(4, 8, 0), chest=(6, 18, 0), look=(0, -6, 0), foot_r=(4.0, 0, 5.8, 0, 58), foot_l=(-2.8, 0, -5.2, 0, 26), knee_r=14, knee_l=12)
    c.key(0, P, aim_r=(.50, .86, .10), forearm_r=(40, 0, 0), aim_l=(-.72, -.40, -.50), forearm_l=(30, 0, 0))
    c.key(1.6, P, chest=(10, 34, 4), aim_r=(.80, .80, .46), forearm_r=(26, 0, 0), aim_l=(-.62, .10, -.80), forearm_l=(18, 0, 0), ease='inout_sine')
    c.key(3.4, P, hips_pos=(0, -4.0, 2.0), chest=(12, 46, 4), aim_r=(.60, .72, .86), forearm_r=(44, 0, 0), aim_l=(-.40, .34, -1), forearm_l=(6, 0, 0), ease='inout_sine')
    T = dict(P, hips=(-10, 2, 0), hips_pos=(0, -4.8, -1.8), torso=(-8, -12, 0), chest=(-12, -30, 0), look=(4, 10, 0))
    c.key(6, T, aim_r=(.06, .10, -1), forearm_r=(2, 0, 0), aim_l=(-.84, -.30, .34), forearm_l=(28, 0, 0), ease='in_cubic')
    H = dict(P, hips=(8, 26, 0), hips_pos=(0, -5.6, 3.0), torso=(8, 6, 0), chest=(10, 6, 0), look=(-4, -8, 0), knee_l=22)
    c.key(9, H, aim_r=(.16, .06, -1), forearm_r=(14, 0, 0), aim_l=(-.10, -.02, -1), forearm_l=(20, 0, 0), ease='out_back')
    c.key(17, H, hips_pos=(0, -6.2, 3.4), chest=(12, 9, 0), aim_r=(.18, -.02, -1), forearm_r=(26, 0, 0), aim_l=(-.08, -.08, -1), forearm_l=(32, 0, 0), ease='inout_sine')
    c.key(24, H, hips_pos=(0, -5.4, 3.0), aim_r=(.16, .06, -1), forearm_r=(16, 0, 0), aim_l=(-.10, 0, -1), forearm_l=(22, 0, 0), ease='inout_sine')
    c.key(34, P, aim_r=(.62, .70, -.30), forearm_r=(58, 0, 0), aim_l=(-.70, -.62, -.46), forearm_l=(34, 0, 0), ease='inout_sine')
    fp(c, 'r', (0, (9.6, 1.4, -9.6), (13.6, -7.4, -2.8), 60), (3.4, (12.4, 3.4, -6.8), (14.6, -6.4, .4), 40, 'inout_sine'), (6, (3.4, -4.0, -14.4), (9.0, -11.4, -6.0), 86, 'in_cubic'), (9, (4.6, -6.2, -12.4), (10.0, -13.0, -4.6), 80, 'out_back'), (17, (5.0, -7.0, -11.4), (10.4, -13.8, -3.8), 78, 'inout_sine'), (24, (4.6, -6.4, -12.2), (10.0, -13.2, -4.6), 80, 'inout_sine'), off(31))
    fp(c, 'l', (0, (9.6, -7.2, -9.8), (13.2, -14.0, -2.6), 64), (6, (11.4, -9.6, -7.6), (14.0, -15.2, -1.6), 60, 'in_cubic'), (9.6, (2.6, -7.4, -10.6), (9.0, -13.8, -3.6), 78, 'out_back'), (17, (3.0, -8.2, -9.8), (9.4, -14.4, -3.0), 76, 'inout_sine'), (24, (2.8, -7.6, -10.4), (9.2, -14.0, -3.6), 78, 'inout_sine'), off(31))
    c.cam(rot=[[0, 0, 0, 0], [3.4, 0, .8, .6, 'inout_sine'], [6, -1.4, -.8, -.6, 'in_cubic'], [10, 1.2, 0, 0, 'out_cubic'], [18, 0, 0, 0, 'out_quad']])
    return c


def sunaho_kaze():
    """帆綱を両手でつかみ(2)、腰を落として一気に引き絞る(5)。"""
    c = cast('sunaho_kaze', 24, fade=(1, 6), air=True)
    P = dict(BASE, hips=(-6, 24, 0), hips_pos=(0, -3.0, -1.0), torso=(-4, 0, 0), chest=(-4, 0, 0), look=(6, 0, 0), foot_r=(4.0, 0, 5.6, 0, 50), foot_l=(-3.0, 0, -5.0, 0, 20), knee_r=14, knee_l=12)
    c.key(0, P, aim_r=(.40, .86, -.60), forearm_r=(30, 0, 0), aim_l=(-.40, .86, -.60), forearm_l=(30, 0, 0))
    c.key(2, P, hips_pos=(0, -2.2, -1.6), chest=(6, 0, 0), aim_r=(.26, 1.1, -.62), forearm_r=(8, 0, 0), aim_l=(-.26, 1.1, -.62), forearm_l=(8, 0, 0), ease='out_cubic')
    G = dict(P, hips=(10, 30, 0), hips_pos=(0, -7.0, 3.4), torso=(8, 0, 0), chest=(14, 0, 0), look=(-6, 0, 0), knee_l=24)
    c.key(5, G, aim_r=(.70, -.24, -.70), forearm_r=(96, 0, 0), aim_l=(-.70, -.24, -.70), forearm_l=(96, 0, 0), ease='in_cubic')
    c.key(7.5, G, hips_pos=(0, -7.6, 3.8), chest=(17, 0, 0), aim_r=(.74, -.32, -.64), forearm_r=(104, 0, 0), aim_l=(-.74, -.32, -.64), forearm_l=(104, 0, 0), ease='out_cubic')
    c.key(14, G, hips_pos=(0, -6.4, 3.0), chest=(11, 0, 0), aim_r=(.70, -.24, -.70), forearm_r=(90, 0, 0), aim_l=(-.70, -.24, -.70), forearm_l=(90, 0, 0), ease='inout_sine')
    c.key(24, dict(P, hips_pos=(0, -3.6, .6)), aim_r=(.62, .70, -.30), forearm_r=(58, 0, 0), aim_l=(-.70, -.62, -.46), forearm_l=(34, 0, 0), ease='inout_sine')
    for s, k in (('r', 0), ('l', .4)):
        fp(c, s, (0, (5.8, 1.0, -11.0), (11, -8.4, -4), 60), (2 + k, (4.6, 4.2, -11.4), (10.4, -6.2, -4.4), 50, 'out_cubic'), (5 + k, (6.6, -6.8, -8.8), (11.6, -13.4, -1.8), 70, 'in_cubic'), (7.5 + k, (6.8, -7.8, -8.2), (11.8, -14.2, -1.4), 72, 'out_cubic'), (14, (6.6, -7.2, -8.6), (11.6, -13.8, -1.6), 70, 'inout_sine'), off(21))
    c.cam(rot=[[0, 0, 0, 0], [2, -.8, 0, 0, 'out_cubic'], [5, 1.8, 0, 0, 'in_cubic'], [12, 0, 0, 0, 'out_quad']])
    return c


def jikai_hanatsu():
    """頭上の塊を両手で引き寄せ(3)、体ごと前へ押し出す(5)。重い物を放った反動で、踵がすべる。"""
    c = cast('jikai_hanatsu', 32, fade=(1, 6))
    P = dict(BASE, hips=(4, -10, 0), hips_pos=(0, -4.6, 3.2), torso=(6, -4, 0), chest=(12, -6, 0), look=(12, 4, 0), foot_r=(4.4, 0, 6.6, 0, 30), foot_l=(-4.0, 0, -4.2, 0, 8), knee_r=20, knee_l=14)
    c.key(0, P, aim_r=(.40, .90, -.70), forearm_r=(26, 0, 0), aim_l=(-.40, .90, -.70), forearm_l=(26, 0, 0))
    c.key(3, P, hips_pos=(0, -5.6, 4.2), chest=(18, -8, 0), aim_r=(.52, 1, .02), forearm_r=(62, 0, 0), aim_l=(-.52, 1, .02), forearm_l=(62, 0, 0), ease='out_cubic')
    U = dict(P, hips=(-14, 6, 0), hips_pos=(0, -5.8, -4.2), torso=(-12, 2, 0), chest=(-16, 4, 0), look=(2, 0, 0), foot_r=(4.2, 0, 8.0, -20, 26), foot_l=(-4.0, 0, -7.6, 0, 6), knee_l=24)
    c.key(5, U, aim_r=(.12, .30, -1), forearm_r=(2, 0, 0), aim_l=(-.12, .30, -1), forearm_l=(2, 0, 0), ease='in_quad')
    c.key(8, U, hips_pos=(0, -5.4, -2.6), chest=(-9, 4, 0), aim_r=(.20, .46, -1), forearm_r=(12, 0, 0), aim_l=(-.20, .46, -1), forearm_l=(12, 0, 0), foot_r=(4.2, 0, 9.2, -8, 26), ease='out_cubic')
    c.key(19, U, hips_pos=(0, -5.0, -2.4), chest=(-8, 4, 0), aim_r=(.20, .30, -1), forearm_r=(12, 0, 0), aim_l=(-.20, .30, -1), forearm_l=(12, 0, 0), foot_r=(4.2, 0, 9.2, -8, 26), ease='inout_sine')
    c.key(32, END, foot_r=(3.4, 0, 1.6, 0, 20), foot_l=(-3.0, 0, -3.0, 0, 10), ease='inout_sine')
    for s, k in (('r', 0), ('l', .3)):
        fp(c, s, (0, (6.4, 0.6, -10.6), (11.6, -8.6, -3.6), 60), (3 + k, (7.6, 3.4, -8.0), (12.4, -6.6, -1.6), 40, 'out_cubic'), (5 + k, (4.4, -3.2, -14.2), (9.8, -11, -6), 90, 'in_quad'), (8 + k, (4.8, -4.4, -13.0), (10.2, -12, -5.2), 86, 'out_cubic'), (19, (4.8, -4.8, -12.8), (10.2, -12.2, -5.2), 84, 'inout_sine'), off(28))
    c.cam(rot=[[0, 0, 0, 0], [3, -1.4, 0, 0, 'out_cubic'], [5, 1.2, 0, 0, 'in_quad'], [8, -1.0, 0, .3, 'out_cubic'], [15, 0, 0, 0, 'out_quad']])
    c.ev([5, 'shake:0.35'], [5, 'fx:core/step_dust@root'])
    return c


def makibishi_furi():
    """片膝から両腕で砂鉄を巻き上げ(8)、頭上で大きく混ぜ(8-19)、刀を振り下ろすように落とす(30-32)。"""
    c = cast('makibishi_furi', 56, fade=(1, 7))
    L = dict(BASE, hips=(-16, 14, 0), hips_pos=(0, -6.0, -1.0), torso=(-14, 6, 0), chest=(-16, 8, 0), look=(10, 0, 0), foot_r=(4.4, 0, 6.2, -10, 24), foot_l=(-4.2, 0, -4.6, 0, 10), knee_r=26, knee_l=26)
    c.key(0, L, aim_r=(.62, -.86, -.20), forearm_r=(12, 0, 0), aim_l=(-.62, -.86, -.20), forearm_l=(12, 0, 0))
    c.key(2, L, hips_pos=(0, -6.4, -.8), chest=(-20, 10, 0), aim_r=(.80, -.74, .16), forearm_r=(14, 0, 0), aim_l=(-.80, -.74, .16), forearm_l=(14, 0, 0), ease='out_cubic')
    U = dict(BASE, hips=(4, 0, 0), hips_pos=(0, -1.8, .6), torso=(8, 0, 0), chest=(12, 0, 0), look=(30, 0, 0), foot_r=(4.4, 0, 4.4, 0, 26), foot_l=(-4.2, 0, -4.2, 0, 12), knee_r=14, knee_l=14)
    c.key(8, U, aim_r=(.44, 1.1, -.10), forearm_r=(8, 0, 0), aim_l=(-.44, 1.1, -.10), forearm_l=(8, 0, 0), ease='out_back')
    for i, (rx, rz, lx, lz, ya) in enumerate(((.62, -.52, -.30, .30, 12), (.30, .34, -.66, -.50, -10), (.62, -.46, -.32, .28, 8))):   # 混ぜる
        c.key(11.6 + 3.7 * i, U, chest=(12, ya, 0), hips=(4, ya * .5, 0), aim_r=(rx, 1, rz), forearm_r=(14, 0, 0), aim_l=(lx, 1, lz), forearm_l=(14, 0, 0), ease='inout_sine')
    c.key(27, U, hips_pos=(0, -1.0, 1.6), chest=(18, 0, 0), look=(34, 0, 0), aim_r=(.26, 1.1, .20), forearm_r=(26, 0, 0), aim_l=(-.26, 1.1, .20), forearm_l=(26, 0, 0), ease='inout_sine')
    D = dict(L, hips=(-20, 4, 0), hips_pos=(0, -7.0, -3.2), torso=(-16, 0, 0), chest=(-20, 0, 0), look=(20, 0, 0), foot_r=(4.4, 0, 7.6, -24, 24), foot_l=(-4.2, 0, -7.0, 0, 8))
    c.key(32, D, aim_r=(.34, -.62, -.80), forearm_r=(4, 0, 0), aim_l=(-.34, -.62, -.80), forearm_l=(4, 0, 0), ease='in_cubic')
    c.key(35, D, hips_pos=(0, -7.4, -3.4), chest=(-24, 0, 0), aim_r=(.44, -.80, -.62), forearm_r=(6, 0, 0), aim_l=(-.44, -.80, -.62), forearm_l=(6, 0, 0), ease='out_cubic')
    c.key(44, D, hips_pos=(0, -6.8, -3.0), chest=(-18, 0, 0), look=(24, 0, 0), aim_r=(.44, -.72, -.62), forearm_r=(8, 0, 0), aim_l=(-.44, -.72, -.62), forearm_l=(8, 0, 0), ease='inout_sine')
    c.key(56, END, foot_r=(3.4, 0, 1.6, 0, 20), foot_l=(-3.0, 0, -3.0, 0, 10), ease='inout_sine')
    for s, k in (('r', 0), ('l', .4)):
        fp(c, s, (0, (7.0, -9.4, -11.6), (12, -15, -4), 60), (2 + k, (8.6, -10.4, -10.4), (13, -15.6, -3), 60, 'out_cubic'), (8 + k, (6.6, 2.4, -11.8), (11.8, -7.4, -4.8), 74, 'out_back'), (13.5 + k, (8.0 - 2.4 * (s == 'l'), 1.4, -11.0), (12.4, -8.0, -4.2), 66, 'inout_sine'), (19 + k, (5.8 + 2.4 * (s == 'l'), 2.2, -11.6), (11.6, -7.4, -4.6), 72, 'inout_sine'), (27, (6.4, 4.4, -9.4), (12, -6.0, -2.8), 44, 'inout_sine'), (32 + k, (5.2, -8.4, -13.0), (10.4, -14.4, -5.2), 88, 'in_cubic'), (35 + k, (5.6, -9.8, -12.4), (10.8, -15.2, -5.0), 88, 'out_cubic'), (44, (5.6, -9.4, -12.4), (10.8, -15, -5.0), 84, 'inout_sine'), off(51))
    c.cam(rot=[[0, 0, 0, 0], [2, 1.2, 0, 0, 'out_cubic'], [8, -2.6, 0, 0, 'out_cubic'], [27, -3.4, 0, 0, 'inout_sine'], [32, 2.2, 0, 0, 'in_cubic'], [42, 0, 0, 0, 'out_quad']])
    c.ev([32, 'shake:0.4'], [32, 'fx:core/step_dust@root'])
    return c


# ---------------------------------------------------------------- 玻璃の原・一音
def jutsu_hari_no_hara():
    """天を掴む(8) → 両手をひらいて鏡を開かせる(12〜34) → 光の針を振り下ろし(44)、指で渦を描く(〜90) → 立って夕日を見る →
    膝を折って一輪を折り取り(124)、顔の前へ上げ(138)、左の指ではじく(146) → 動かない → 指をひらいて花を落とす(180)。時刻は HariNoHara と同じ"""
    c = cast('jutsu_hari_no_hara', 208, fade=(1, 8))
    LOW = dict(BASE, hips=(-8, -10, 0), hips_pos=(0, -4.6, .4), torso=(-8, -4, 0), chest=(-10, -8, 0), look=(2, 0, 0), foot_r=(4.4, 0, 2.8, 0, 28), foot_l=(-4.2, 0, -3.6, 0, 14), knee_r=22, knee_l=20)
    c.key(0, LOW, aim_r=(.40, -1, -.30), forearm_r=(30, 0, 0), aim_l=(-.40, -.8, -.4), forearm_l=(40, 0, 0))
    c.key(3, LOW, hips_pos=(0, -5.6, .6), chest=(-14, -10, 0), aim_r=(.46, -1, .10), forearm_r=(34, 0, 0), aim_l=(-.44, -.8, .1), forearm_l=(40, 0, 0), ease='inout_sine')
    # 天を掴む
    SKY = dict(BASE, hips=(2, -14, 0), hips_pos=(0, -2.0, 0), torso=(6, -6, 0), chest=(12, -10, 0), look=(30, 6, 0), foot_r=(4.0, 0, 3.0, 0, 28), foot_l=(-3.8, 0, -3.6, 0, 12), knee_r=8, knee_l=12)
    c.key(8, SKY, aim_r=(.12, 1, -.30), forearm_r=(4, 0, 0), aim_l=(-.62, -.72, .20), forearm_l=(30, 0, 0), ease='out_expo')
    c.key(11, SKY, aim_r=(.16, 1, -.24), forearm_r=(26, 0, 0), aim_l=(-.62, -.6, .10), forearm_l=(34, 0, 0), hips_pos=(0, -2.6, .3), ease='inout_sine')
    # 両手をひらく。鏡の花弁と一緒に、外へ外へ
    c.key(18, SKY, hips=(0, 0, 0), chest=(14, 0, 0), torso=(8, 0, 0), aim_r=(.62, 1, -.16), forearm_r=(8, 0, 0), aim_l=(-.62, 1, -.16), forearm_l=(8, 0, 0), look=(34, 0, 0), ease='out_cubic')
    c.key(30, SKY, hips=(0, 0, 0), chest=(17, 0, 0), torso=(9, 0, 0), hips_pos=(0, -1.6, .2), aim_r=(.86, 1, -.06), forearm_r=(6, 0, 0), aim_l=(-.86, 1, -.06), forearm_l=(6, 0, 0), look=(36, 0, 0), ease='inout_sine')
    # 光を一点へ
    c.key(38, SKY, hips=(0, -10, 0), chest=(16, -10, 0), aim_r=(.02, 1, -.20), forearm_r=(12, 0, 0), aim_l=(-.10, 1, -.24), forearm_l=(18, 0, 0), hips_pos=(0, -1.2, .8), look=(32, 0, 0), ease='inout_cubic')
    c.key(42, SKY, hips=(2, -18, 0), chest=(20, -16, 0), aim_r=(.10, 1, .10), forearm_r=(20, 0, 0), aim_l=(-.26, .7, -.6), forearm_l=(20, 0, 0), hips_pos=(0, -1.0, 1.6), look=(20, 6, 0), ease='inout_sine')
    # 振り下ろす
    DRAW = dict(BASE, hips=(-12, 16, 0), hips_pos=(0, -5.8, -1.8), torso=(-10, 8, 0), chest=(-12, 12, 0), look=(2, -4, 0), foot_r=(4.0, 0, 5.8, -14, 26), foot_l=(-4.0, 0, -6.0, 0, 12), knee_r=10, knee_l=26,
                aim_l=(-.72, -.50, .52), forearm_l=(44, 0, 0))
    c.key(44, DRAW, aim_r=(.0, -.58, -1), forearm_r=(4, 0, 0), ease='in_cubic')
    c.key(46, DRAW, aim_r=(.0, -.66, -1), forearm_r=(4, 0, 0), hips_pos=(0, -6.6, -2.0), chest=(-16, 12, 0), ease='out_cubic')
    # 指先で渦を描く。針の回り方と同じ速さ（k=u^1.25, 三巻き）
    for i in range(1, 13):
        k = i / 12
        u = k ** (1 / 1.25)
        a = 2 * math.pi * 3 * k
        x, y = math.sin(a) * (.16 + .62 * k), -.46 + math.cos(a) * (.08 + .34 * k)
        c.key(44 + 46 * u, DRAW, aim_r=(x, y, -1), forearm_r=(6 + 6 * k, 0, 0), hips=(-10 + 6 * k, 16 - 14 * x, 0), chest=(-10 + 8 * k, 10 - 26 * x, -8 * x), torso=(-9 + 6 * k, 6 - 8 * x, 0), look=(2 + 8 * k, 8 * x, 0),
              hips_pos=(1.0 * x, -5.6 + 1.8 * k, -1.6 + .8 * k), aim_l=(-.72, -.50 - .3 * k, .52 - .3 * k), ease='inout_sine')
    # 夕日。手を下ろして、ただ立つ
    TATSU = dict(BASE, hips=(0, -6, 0), hips_pos=(0, -.8, 0), torso=(0, -2, 0), chest=(1, -4, 0), look=(4, 0, 0), foot_r=(2.8, 0, 1.4, 0, 16), foot_l=(-2.8, 0, -1.6, 0, 8), knee_r=4, knee_l=4,
                 aim_r=(.24, -1, .06), forearm_r=(10, 0, 0), aim_l=(-.24, -1, .04), forearm_l=(10, 0, 0))
    c.key(100, TATSU, ease='inout_sine')
    c.key(110, TATSU, chest=(3, -4, 0), look=(6, 0, 0), hips_pos=(0, -.6, 0), ease='inout_sine')
    # 膝を折って、花へ手を伸ばす
    KNEEL = dict(BASE, hips=(-14, 14, 0), hips_pos=(0, -8.6, -1.0), torso=(-16, 6, 0), chest=(-16, 8, 0), look=(-16, -6, 0), foot_r=(2.8, 0, 5.4, -34, 14), foot_l=(-3.4, 0, -5.0, 0, 10), knee_r=6, knee_l=10,
                 aim_r=(.06, -.84, -1), forearm_r=(8, 0, 0), aim_l=(-.30, -.90, -.50), forearm_l=(58, 0, 0))
    c.key(120, KNEEL, ease='inout_cubic')
    c.key(123.5, KNEEL, aim_r=(.02, -.90, -1), hips_pos=(0, -8.9, -1.2), ease='inout_sine')
    c.key(125, KNEEL, aim_r=(.10, -.70, -1), forearm_r=(16, 0, 0), chest=(-14, 10, 0), ease='out_expo')
    # 顔の前へ
    MIRU = dict(BASE, hips=(0, 10, 0), hips_pos=(0, -1.4, .2), torso=(0, 4, 0), chest=(0, 8, 0), look=(-6, -4, 0), foot_r=(3.0, 0, 2.8, 0, 20), foot_l=(-3.0, 0, -2.4, 0, 8), knee_r=6, knee_l=6,
                aim_r=(-.16, -.34, -1), forearm_r=(44, 0, 0), elbow_r=16, aim_l=(-.26, -1, -.10), forearm_l=(14, 0, 0))
    c.key(136, MIRU, ease='inout_cubic')
    c.key(142, MIRU, aim_l=(.30, -.30, -1), forearm_l=(62, 0, 0), elbow_l=22, look=(-5, -2, 2), ease='inout_sine')
    c.key(145, MIRU, aim_l=(.36, -.26, -1), forearm_l=(72, 0, 0), elbow_l=24, look=(-5, -2, 2), ease='inout_sine')
    c.key(146, MIRU, aim_l=(.20, -.16, -1), forearm_l=(34, 0, 0), elbow_l=10, look=(-4, -2, 2), ease='in_quad')
    # 動かない。髪と袖だけが揺れる
    c.key(149, MIRU, aim_l=(.04, -.20, -1), forearm_l=(30, 0, 0), elbow_l=6, look=(-3, 0, 2), ease='out_cubic')
    c.key(162, MIRU, aim_l=(-.14, -.62, -.8), forearm_l=(26, 0, 0), look=(4, 0, 0), chest=(2, 4, 0), hips=(0, 4, 0), ease='inout_sine')
    c.key(174, MIRU, aim_l=(-.24, -1, -.06), forearm_l=(12, 0, 0), look=(12, 0, 0), chest=(5, 2, 0), hips=(0, 2, 0), aim_r=(-.10, -.40, -1), ease='inout_sine')
    # 指をひらく
    c.key(181, MIRU, aim_l=(-.24, -1, 0), forearm_l=(10, 0, 0), look=(-10, 0, 0), chest=(-1, 2, 0), hips=(0, 2, 0), aim_r=(.06, -.62, -1), forearm_r=(26, 0, 0), ease='inout_sine')
    c.key(192, TATSU, look=(-16, 0, 0), chest=(-3, -2, 0), aim_r=(.20, -1, -.30), ease='inout_sine')
    c.key(208, END, foot_r=(2.8, 0, 1.4, 0, 16), foot_l=(-2.8, 0, -1.6, 0, 8), ease='inout_sine')
    c.lag(forearm_r=.5, forearm_l=.6, look=-.3)
    # 一人称
    UZU = []
    for i in range(1, 13):
        k = i / 12
        a = 2 * math.pi * 3 * k
        x, y = math.sin(a) * (.8 + 3.4 * k), math.cos(a) * (.5 + 1.9 * k)
        UZU.append((44 + 46 * k ** (1 / 1.25), (5.0 + x, -6.4 + y, -13.6), (10.6 + .5 * x, -12.4 + .4 * y, -4.8), 80 + 8 * math.sin(a), 'inout_sine'))
    fp(c, 'r', (0, (7.0, -11, -8.4), (12, -17, -2), 20), (3, (7.6, -12.2, -7.6), (12.4, -18, -1.6), 20, 'inout_sine'), (8, (4.6, 1.8, -13), (10.4, -7.0, -6.4), 60, 'out_expo'), (11, (4.8, .8, -12.4), (10.6, -7.6, -6), 30, 'inout_sine'),
       (18, (8.4, 1.6, -12.2), (13.2, -6.8, -6), 70, 'out_cubic'), (30, (10.8, 1.8, -11.6), (15, -6.6, -5.4), 78, 'inout_sine'), (38, (3.0, 2.0, -12.6), (9.8, -6.6, -6), 40, 'inout_cubic'), (42, (4.6, 2.6, -10.4), (10.6, -6, -4), 30, 'inout_sine'),
       (44, (4.6, -7.4, -13.8), (10.4, -12.6, -4.8), 80, 'in_cubic'), *UZU, (100, *off(0)[1:4], 'inout_sine'), (114, *off(0)[1:4]), (120, (5.6, -10.4, -12.4), (11.4, -16.4, -4), 30, 'inout_cubic'), (123.5, (5.0, -10.8, -13.2), (11, -16.6, -4.6), 40, 'inout_sine'),
       (125, (5.4, -9.4, -12.6), (11.2, -15.6, -4.2), 20, 'out_expo'), (136, (2.8, -6.6, -11.8), (9.8, -12.8, -4.6), 10, 'inout_cubic'), (146, (2.8, -6.7, -11.8), (9.8, -12.9, -4.6), 10), (150, (3.0, -6.6, -11.9), (9.9, -12.8, -4.6), 12, 'inout_sine'),
       (174, (3.8, -7.8, -12), (10.4, -13.8, -4.4), 20, 'inout_sine'), (181, (5.0, -9.4, -12.2), (11, -15.4, -4.2), 60, 'inout_sine'), off(194))
    fp(c, 'l', (0, *off(0)[1:4]), (11, *off(0)[1:4]), (18, (8.4, 1.4, -12.2), (13.2, -7, -6), 70, 'out_cubic'), (30, (10.8, 1.6, -11.6), (15, -6.8, -5.4), 78, 'inout_sine'), (38, (3.6, 1.6, -12.6), (10, -7, -6), 40, 'inout_cubic'), (44, *off(0)[1:4], 'inout_quad'),
       (135, *off(0)[1:4]), (142, (1.4, -7.0, -10.6), (8.8, -12.8, -3.8), 30, 'inout_sine'), (145, (1.0, -6.9, -10.2), (8.6, -12.6, -3.6), 36, 'inout_sine'), (146, (1.8, -6.0, -11.8), (9.2, -12.0, -4.2), 10, 'in_quad'), (149, (3.0, -6.2, -11.8), (9.8, -12.4, -4.2), 6, 'out_cubic'),
       (158, (5.0, -8.6, -11), (11, -15, -4), 20, 'inout_sine'), off(168))
    c.cam(rot=[[0, 0, 0, 0], [8, 1.8, 0, -.6, 'out_expo'], [30, 1.2, 0, 0, 'inout_sine'], [42, 2.4, 0, .8, 'inout_sine'], [44, -2.6, 0, -.4, 'in_cubic'], [50, 0, 0, 0, 'out_quad'], [112, 0, 0, 0], [122, -2.2, 0, 0, 'inout_sine'], [138, 0, 0, 0, 'inout_sine'], [146, 0, 0, 0], [147, .8, 0, .4, 'out_quad'], [156, 0, 0, 0, 'inout_sine']])
    c.ev([44, 'shake:0.35'], [44, 'fx:core/step_dust@root'])
    return c


# ---------------------------------------------------------------- 釣鐘落とし
def jutsu_tsurigane():
    """砂鉄を掬い上げ(5)、頭上で握って鐘を固め(11)、二本の指で綱を斬る(14) → 掌で押し伏せる(19) → 耳を澄ます → 綱を取る(28) →
    腰で引いて、放す: 一(38) 二(49) → 背まで捻って引き、体ごと放り込む: 三(63) → 残った手をひらく。時刻は Tsurigane と同じ"""
    c = cast('jutsu_tsurigane', 88, fade=(1, 8))
    LOW = dict(BASE, hips=(-10, -14, 0), hips_pos=(0, -5.4, .6), torso=(-10, -6, 0), chest=(-12, -10, 0), look=(4, 0, 0), foot_r=(4.4, 0, 2.6, 0, 30), foot_l=(-4.2, 0, -3.8, 0, 14), knee_r=22, knee_l=22)
    c.key(0, LOW, aim_r=(.44, -1, -.10), forearm_r=(26, 0, 0), aim_l=(-.42, -.84, -.30), forearm_l=(40, 0, 0))
    UP = dict(BASE, hips=(0, -12, 0), hips_pos=(0, -1.8, .4), torso=(4, -4, 0), chest=(10, -8, 0), look=(20, 6, 0), foot_r=(4.0, 0, 3.0, 0, 28), foot_l=(-3.8, 0, -3.4, 0, 12), knee_r=8, knee_l=10)
    c.key(5, UP, aim_r=(.26, 1, -.44), forearm_r=(10, 0, 0), aim_l=(-.60, -.60, .10), forearm_l=(34, 0, 0), ease='out_cubic')
    c.key(8, UP, hips_pos=(0, -1.4, .7), aim_r=(.20, 1, -.30), forearm_r=(18, 0, 0), aim_l=(-.60, -.56, .06), forearm_l=(36, 0, 0), ease='inout_sine')
    # 二本の指を左の肩へ引き、斜めに斬り下ろす
    c.key(12, UP, hips=(0, 16, 0), torso=(4, 10, 0), chest=(8, 20, 0), look=(14, -14, 0), aim_r=(-.62, .74, -.74), forearm_r=(52, 0, 0), elbow_r=20, aim_l=(-.50, -.70, -.10), forearm_l=(44, 0, 0), hips_pos=(0, -2.0, 1.0), ease='inout_sine')
    CUT = dict(BASE, hips=(-10, -18, 0), hips_pos=(0, -5.6, -1.4), torso=(-9, -8, 0), chest=(-10, -14, 0), look=(4, 12, 0), foot_r=(4.4, 0, 3.4, 0, 30), foot_l=(-4.2, 0, -5.4, 0, 12), knee_r=16, knee_l=26,
               aim_l=(-.66, -.50, .50), forearm_l=(46, 0, 0))
    c.key(14, CUT, aim_r=(1, -.16, -.50), forearm_r=(4, 0, 0), ease='in_cubic')
    c.key(16, CUT, aim_r=(1, -.50, -.16), forearm_r=(6, 0, 0), hips_pos=(0, -6.0, -1.6), ease='out_cubic')
    # 落ちる鐘と一緒に、掌を伏せる
    PRESS = dict(CUT, hips=(-14, 6, 0), hips_pos=(0, -7.4, -1.8), torso=(-12, 2, 0), chest=(-14, 4, 0), look=(6, -4, 0))
    c.key(17.4, PRESS, aim_r=(.40, .30, -1), forearm_r=(14, 0, 0), hips_pos=(0, -5.0, -1.2), ease='inout_sine')
    c.key(19, PRESS, aim_r=(.16, -.72, -1), forearm_r=(4, 0, 0), ease='in_quad')
    c.key(21, PRESS, aim_r=(.18, -.66, -1), forearm_r=(8, 0, 0), hips_pos=(0, -6.6, -1.6), ease='out_cubic')
    # 静けさ。首だけ傾けて、中の音を聞く
    LISTEN = dict(BASE, hips=(-3, -10, 0), hips_pos=(0, -2.6, 0), torso=(-3, -4, 0), chest=(-3, -8, 0), look=(2, 16, 9), foot_r=(3.8, 0, 3.0, 0, 26), foot_l=(-3.6, 0, -3.8, 0, 12), knee_r=8, knee_l=10)
    c.key(26, LISTEN, aim_r=(.30, -.88, -.62), forearm_r=(22, 0, 0), aim_l=(-.28, -1, -.10), forearm_l=(20, 0, 0), ease='inout_sine')
    # 綱を取る
    GRAB = dict(BASE, hips=(-5, -16, 0), hips_pos=(0, -4.2, -1.2), torso=(-6, -8, 0), chest=(-6, -10, 0), look=(4, 12, 0), foot_r=(4.4, 0, 3.8, 0, 30), foot_l=(-4.2, 0, -4.4, 0, 12), knee_r=14, knee_l=20)
    c.key(29, GRAB, aim_r=(.44, -.18, -1), forearm_r=(14, 0, 0), aim_l=(.22, -.32, -1), forearm_l=(18, 0, 0), elbow_l=12, ease='out_cubic')
    HAUL = dict(BASE, hips=(8, -24, 0), hips_pos=(0, -5.8, 3.6), torso=(9, -10, 0), chest=(12, -14, 0), look=(-6, 22, 0), foot_r=(4.6, 0, 6.0, 0, 34), foot_l=(-4.4, 0, -5.0, 0, 8), knee_r=26, knee_l=10)
    c.key(34.4, HAUL, aim_r=(.50, -.56, -.36), forearm_r=(78, 0, 0), aim_l=(.30, -.46, -.80), forearm_l=(52, 0, 0), elbow_l=16, ease='inout_sine')
    THROW = dict(BASE, hips=(-12, 6, 0), hips_pos=(0, -5.0, -2.6), torso=(-11, 4, 0), chest=(-12, 6, 0), look=(8, -2, 0), foot_r=(4.4, 0, 5.2, -16, 30), foot_l=(-4.2, 0, -5.4, 0, 10), knee_r=8, knee_l=26)
    c.key(38, THROW, aim_r=(.30, -.10, -1), forearm_r=(4, 0, 0), aim_l=(.08, -.22, -1), forearm_l=(8, 0, 0), ease='in_cubic')
    c.key(40, THROW, aim_r=(.32, -.02, -1), forearm_r=(6, 0, 0), aim_l=(.08, -.14, -1), forearm_l=(10, 0, 0), hips_pos=(0, -5.6, -2.8), ease='out_cubic')
    c.key(45.4, HAUL, hips=(10, -30, 0), hips_pos=(0, -7.0, 4.6), chest=(15, -18, 0), aim_r=(.58, -.60, -.10), forearm_r=(88, 0, 0), aim_l=(.36, -.50, -.72), forearm_l=(62, 0, 0), elbow_l=16, ease='inout_sine')
    c.key(49, THROW, hips_pos=(0, -5.8, -3.2), aim_r=(.28, -.06, -1), forearm_r=(4, 0, 0), aim_l=(.06, -.18, -1), forearm_l=(6, 0, 0), ease='in_cubic')
    c.key(51, THROW, hips_pos=(0, -6.2, -3.2), aim_r=(.30, .04, -1), forearm_r=(8, 0, 0), aim_l=(.06, -.08, -1), forearm_l=(12, 0, 0), ease='out_cubic')
    # 三つ目。背中を見せるほど捻って、大きく引く
    WIND = dict(BASE, hips=(8, -46, 0), hips_pos=(.6, -7.6, 5.0), torso=(8, -20, 4), chest=(12, -28, 6), look=(-4, 48, 0), foot_r=(5.2, 0, 7.4, 0, 60), foot_l=(-4.2, 0, -5.8, 0, 4), knee_r=34, knee_l=6)
    c.key(57, WIND, aim_r=(.60, -.40, .30), forearm_r=(84, 0, 0), aim_l=(.52, -.42, -.50), forearm_l=(58, 0, 0), elbow_l=18, ease='inout_sine')
    c.key(59, WIND, hips_pos=(.6, -8.2, 5.4), chest=(14, -32, 6), aim_r=(.60, -.34, .42), forearm_r=(88, 0, 0), aim_l=(.54, -.40, -.42), forearm_l=(62, 0, 0), elbow_l=18, ease='inout_sine')
    HEAVE = dict(BASE, hips=(-18, 22, 0), hips_pos=(0, -7.6, -4.6), torso=(-15, 10, 0), chest=(-18, 14, 0), look=(14, -10, 0), foot_r=(4.0, 0, -7.2, 0, 14), foot_l=(-4.4, 0, 6.4, -20, 34), knee_r=30, knee_l=6)
    c.key(61.4, HEAVE, hips=(-6, -8, 0), hips_pos=(0, -5.4, -1.4), chest=(-4, -8, 0), foot_r=(4.4, 3.4, -1.0, 12, 24), aim_r=(.50, .24, -.60), forearm_r=(44, 0, 0), aim_l=(.30, .06, -1), forearm_l=(26, 0, 0), ease='in_quad')
    c.key(63, HEAVE, aim_r=(.12, -.26, -1), forearm_r=(2, 0, 0), aim_l=(-.10, -.34, -1), forearm_l=(4, 0, 0), ease='in_cubic')
    c.key(65, HEAVE, hips_pos=(0, -8.4, -4.8), chest=(-22, 14, 0), aim_r=(.16, -.36, -1), forearm_r=(4, 0, 0), aim_l=(-.12, -.42, -1), forearm_l=(6, 0, 0), ease='out_cubic')
    c.key(72, HEAVE, hips_pos=(0, -7.8, -4.4), chest=(-17, 12, 0), look=(16, -10, 0), aim_r=(.24, -.42, -1), forearm_r=(10, 0, 0), aim_l=(-.22, -.48, -1), forearm_l=(14, 0, 0), ease='inout_sine')
    # 手をひらき、砂を払う
    c.key(80, dict(BASE, hips=(-3, 8, 0), hips_pos=(0, -2.2, -.6), torso=(-3, 4, 0), chest=(-2, 4, 0), look=(4, -4, 0), foot_r=(3.4, 0, -2.6, 0, 18), foot_l=(-3.2, 0, 2.6, 0, 16), knee_r=8, knee_l=6), aim_r=(.36, -1, -.24), forearm_r=(16, 0, 0), aim_l=(-.34, -1, -.10), forearm_l=(14, 0, 0), ease='inout_sine')
    c.key(88, END, foot_r=(3.2, 0, -1.4, 0, 18), foot_l=(-3.0, 0, 1.8, 0, 12), ease='inout_sine')
    c.lag(forearm_r=.4, forearm_l=.5, look=-.2)
    fp(c, 'r', (0, (7.4, -12, -8), (12.4, -18, -2), 20), (5, (5.4, .6, -12.6), (11, -8, -6), 60, 'out_cubic'), (8, (5.2, 1.4, -12), (10.8, -7.4, -5.6), 50, 'inout_sine'), (12, (.4, -1.6, -11.8), (8.8, -8.4, -5), 100, 'inout_sine'),
       (14, (11.6, -6.6, -12.4), (15.4, -12.4, -5), 40, 'in_cubic'), (16, (12.6, -9, -11), (16, -14.6, -4.4), 40, 'out_cubic'), (17.4, (6.4, -5.4, -13), (11.8, -11.8, -5.4), 70, 'inout_sine'), (19, (5.8, -9.6, -13.2), (11.2, -15, -5.2), 84, 'in_quad'), (26, (7.0, -12, -11), (12, -18, -4), 60, 'inout_sine'),
       (29, (5.6, -7.0, -14.2), (11, -12.8, -5.6), 10, 'out_cubic'), (34.4, (7.4, -9.8, -9.2), (12.6, -14.4, -2.4), 16, 'inout_sine'), (38, (5.0, -6.8, -14.6), (10.6, -12.6, -6), 6, 'in_cubic'), (45.4, (7.8, -10.2, -8.6), (13, -14.6, -2), 18, 'inout_sine'), (49, (5.0, -6.6, -14.8), (10.6, -12.6, -6), 6, 'in_cubic'),
       (59, (9.0, -10.0, -8.0), (14, -14.4, -1.8), 24, 'inout_sine'), (63, (4.6, -7.0, -15), (10.4, -12.8, -6.2), 4, 'in_cubic'), (70, (5.2, -8.4, -14), (10.8, -14, -5.6), 14, 'inout_sine'), off(80))
    fp(c, 'l', (0, *off(0)[1:4]), (26, *off(0)[1:4]), (29.4, (1.6, -9.0, -13), (9.2, -14.4, -5), 8, 'out_cubic'), (34.4, (1.0, -11.0, -9.6), (9.0, -15.6, -2.8), 12, 'inout_sine'), (38, (1.8, -8.8, -13.6), (9.4, -14.2, -5.4), 6, 'in_cubic'), (45.4, (.6, -11.2, -9.2), (8.8, -15.6, -2.4), 14, 'inout_sine'),
       (49, (1.8, -8.6, -13.8), (9.4, -14, -5.6), 6, 'in_cubic'), (59, (-1.0, -11.2, -9), (8, -15.4, -2.2), 18, 'inout_sine'), (63, (3.6, -7.8, -14.4), (10, -13.4, -5.8), 4, 'in_cubic'), (70, (4.6, -9.2, -13), (10.6, -14.8, -5), 14, 'inout_sine'), off(80))
    c.cam(rot=[[0, 0, 0, 0], [5, 1.4, 0, 0, 'out_cubic'], [12, .6, -1.4, 0, 'inout_sine'], [14, -1.2, 2.0, -.8, 'in_cubic'], [19, -2.6, 0, 0, 'in_quad'], [24, 0, 0, 0, 'out_quad'], [34.4, 1.4, 0, 1.2, 'inout_sine'], [38, -1.4, 0, 0, 'in_cubic'], [45.4, 1.8, 0, 1.6, 'inout_sine'], [49, -1.8, 0, 0, 'in_cubic'], [59, 2.4, 0, 2.6, 'inout_sine'], [63, -2.8, 0, -.6, 'in_cubic'], [72, 0, 0, 0, 'inout_sine']])
    c.ev([19, 'shake:0.3'], [63, 'fx:core/step_dust@root'])
    return c


# ---------------------------------------------------------------- 砂絵・払い
def jutsu_sunae():
    """両手の砂を放り上げ(4)、外から内へ、大きな弧をだんだん小さく右左と描く(〜42) → 片膝で最後の一粒を置く(48) → 動かない →
    掌を背まで引いて(55)、地を撫でるように払い抜く(57) → 振り切った手の先を見る。時刻は Sunae と同じ"""
    c = cast('jutsu_sunae', 86, fade=(1, 8))
    OPEN = dict(BASE, hips=(0, 0, 0), hips_pos=(0, -3.4, 0), torso=(-4, 0, 0), chest=(-6, 0, 0), look=(4, 0, 0), foot_r=(4.8, 0, 2.6, 0, 34), foot_l=(-4.6, 0, -2.8, 0, 18), knee_r=14, knee_l=14)
    c.key(0, OPEN, hips_pos=(0, -5.0, 0), chest=(-14, 0, 0), aim_r=(.26, -1, -.50), forearm_r=(20, 0, 0), aim_l=(-.26, -1, -.50), forearm_l=(20, 0, 0))
    c.key(4, OPEN, hips_pos=(0, -1.6, 0), chest=(8, 0, 0), look=(14, 0, 0), aim_r=(.90, .62, -.30), forearm_r=(8, 0, 0), aim_l=(-.90, .62, -.30), forearm_l=(8, 0, 0), ease='out_cubic')
    # 弧を五つ。左右に入れ替わり、外から内へ、低く小さく
    for i, t in enumerate((11, 18.5, 26, 33, 39.5)):
        s = 1 if i % 2 == 0 else -1
        k = i / 4
        lo, hi = -.30 - .34 * k, .10 - .55 * k
        big = dict(hips=(-4 - 7 * k, -30 * s * (1 - .45 * k), 0), hips_pos=(1.6 * s * (1 - .6 * k), -3.6 - 2.6 * k, -.6 * k), torso=(-5 - 6 * k, -12 * s * (1 - .4 * k), 3 * s), chest=(-7 - 7 * k, -24 * s * (1 - .4 * k), 5 * s), look=(-4 - 6 * k, 26 * s * (1 - .3 * k), 0),
                   foot_r=(4.8 - .8 * k, 0, 2.6 + 1.6 * k, 0, 34), foot_l=(-4.6 + .8 * k, 0, -2.8 - 1.6 * k, 0, 18), knee_r=14 + 8 * k, knee_l=14 + 10 * k)
        lead = dict(aim_r=(1.0 - .5 * k, lo, -.36 - .5 * k), forearm_r=(12 + 10 * k, 0, 0), aim_l=(.10, hi, -1), forearm_l=(30 + 16 * k, 0, 0), elbow_l=14) if s > 0 else dict(aim_l=(-1.0 + .5 * k, lo, -.36 - .5 * k), forearm_l=(12 + 10 * k, 0, 0), aim_r=(-.10, hi, -1), forearm_r=(30 + 16 * k, 0, 0), elbow_r=14)
        c.key(t, OPEN, **big, **lead, ease='inout_sine')
    # 片膝。指先の一粒
    HIZA = dict(BASE, hips=(-14, 10, 0), hips_pos=(0, -8.8, -.8), torso=(-14, 4, 0), chest=(-16, 6, 0), look=(-14, -4, 0), foot_r=(2.8, 0, 5.2, -34, 14), foot_l=(-3.6, 0, -5.0, 0, 12), knee_r=8, knee_l=12,
                aim_l=(-.40, -.90, .10), forearm_l=(40, 0, 0))
    c.key(44, HIZA, aim_r=(.02, -.40, -1), forearm_r=(26, 0, 0), ease='inout_cubic')
    c.key(47.6, HIZA, aim_r=(.02, -.72, -1), forearm_r=(12, 0, 0), ease='inout_sine')
    c.key(48.6, HIZA, aim_r=(.03, -.62, -1), forearm_r=(18, 0, 0), ease='out_cubic')
    c.key(52, HIZA, aim_r=(.03, -.62, -1), forearm_r=(18, 0, 0), look=(-10, -2, 0), ease='linear')
    # 掌を引く
    HIKU = dict(HIZA, hips=(-10, -34, 0), hips_pos=(.4, -8.0, 1.4), torso=(-9, -16, 0), chest=(-8, -26, 0), look=(4, 40, 0), foot_r=(3.6, 0, 5.8, -10, 34))
    c.key(55.4, HIKU, aim_r=(.92, -.50, .60), forearm_r=(24, 0, 0), aim_l=(-.20, -.52, -1), forearm_l=(30, 0, 0), ease='inout_cubic')
    HARAU = dict(BASE, hips=(-9, 34, 0), hips_pos=(0, -7.0, -2.8), torso=(-9, 16, 0), chest=(-9, 28, 0), look=(8, -38, 0), foot_r=(4.2, 0, 4.8, -14, 26), foot_l=(-4.4, 0, -6.0, 0, 6), knee_r=10, knee_l=28,
                 aim_l=(-.72, -.40, .60), forearm_l=(40, 0, 0))
    c.key(57.4, HARAU, hips=(-10, 0, 0), chest=(-12, 0, 0), torso=(-10, 0, 0), look=(4, 0, 0), aim_r=(.30, -.60, -1), forearm_r=(4, 0, 0), ease='in_cubic')
    c.key(59, HARAU, aim_r=(-.86, -.10, -.70), forearm_r=(6, 0, 0), ease='out_quad')
    c.key(62, HARAU, hips=(-8, 40, 0), aim_r=(-1, .24, -.40), forearm_r=(14, 0, 0), elbow_r=10, hips_pos=(0, -6.2, -2.8), ease='out_cubic')
    c.key(72, HARAU, hips=(-6, 34, 0), hips_pos=(0, -5.4, -2.4), chest=(-5, 24, 0), aim_r=(-.92, .16, -.50), forearm_r=(18, 0, 0), elbow_r=10, ease='inout_sine')
    c.key(86, END, foot_r=(3.4, 0, 2.6, 0, 20), foot_l=(-3.2, 0, -2.8, 0, 10), ease='inout_sine')
    c.lag(forearm_r=.6, forearm_l=.6, look=-.4)
    R = [(0, (5.4, -11.4, -11), (11, -17.4, -4), 30), (4, (10.2, .6, -11.6), (14.4, -7.6, -5.4), 40, 'out_cubic')]
    L = [(0, (5.4, -11.4, -11), (11, -17.4, -4), 30), (4, (10.2, .6, -11.6), (14.4, -7.6, -5.4), 40, 'out_cubic')]
    for i, t in enumerate((11, 18.5, 26, 33, 39.5)):
        k = i / 4
        far, near = (11.6 - 4 * k, -5.4 - 3.2 * k, -12.4), (2.4, -7.4 - 2.4 * k, -13)
        for row, me in ((R, i % 2 == 0), (L, i % 2 == 1)):
            q = far if me else near
            row.append((t, q, (q[0] * .5 + 9, q[1] - 6.2, -4.8), 60 if me else 90, 'inout_sine'))
    fp(c, 'r', *R, (44, (3.6, -7.2, -13.4), (10, -13.2, -5), 20, 'inout_cubic'), (47.6, (3.4, -9.0, -14), (9.8, -14.6, -5.2), 20, 'inout_sine'), (52, (3.6, -8.6, -13.6), (10, -14.4, -5), 20, 'out_cubic'), (55.4, (13.0, -8.4, -9.2), (16.4, -14, -3), 70, 'inout_cubic'),
       (57.4, (6.0, -7.4, -14.6), (11.4, -13, -5.6), 90, 'in_cubic'), (59, (-4.0, -5.6, -12.6), (6.6, -11.6, -4.4), 100, 'out_quad'), (63, (-6.0, -5.0, -10.8), (5.6, -11.2, -3), 100, 'out_cubic'), (70, (-4.0, -7.6, -10.6), (6.4, -13.6, -3), 90, 'inout_sine'), off(82))
    fp(c, 'l', *L, (44, *off(0)[1:4], 'inout_sine'))
    c.cam(rot=[[0, 0, 0, 0], [4, 1.4, 0, 0, 'out_cubic'], [11, -.6, .8, .6, 'inout_sine'], [18.5, -.8, -.8, -.6, 'inout_sine'], [26, -1.2, .6, .5, 'inout_sine'], [33, -1.6, -.5, -.4, 'inout_sine'], [44, -2.8, 0, 0, 'inout_sine'], [52, -2.8, 0, 0], [55.4, -1, -2.2, .8, 'inout_cubic'], [58.4, 0, 3.0, -1.4, 'in_cubic'], [68, 0, 0, 0, 'inout_sine']])
    c.ev([57.6, 'shake:0.25'])
    return c


def jutsu_suna_tokage():
    """膝から崩れて前へ手をつく(3) → 蜥蜴の間は四つん這いの低さ(3〜13) → 砂から低く立ち上がり、片手を地に残して肩ごしに振り返る(16) → 肩の砂を払って立つ。時刻は SunaTokage と同じ"""
    c = cast('jutsu_suna_tokage', 28, fade=(1, 6))
    HAU = dict(BASE, hips=(-34, 0, 0), hips_pos=(0, -9.2, -1.0), torso=(-26, 0, 0), chest=(-22, 0, 0), look=(44, 0, 0), foot_r=(4.4, 0, 5.4, -30, 24), foot_l=(-4.4, 0, 7.6, -34, 20), knee_r=30, knee_l=30,
               aim_r=(.36, -.96, -.62), forearm_r=(14, 0, 0), aim_l=(-.36, -.96, -.62), forearm_l=(14, 0, 0))
    c.key(0, dict(BASE, hips=(-6, 0, 0), hips_pos=(0, -3.0, .4), torso=(-6, 0, 0), chest=(-8, 0, 0), look=(4, 0, 0), foot_r=(3.6, 0, 2.6, 0, 18), foot_l=(-3.4, 0, -2.4, 0, 12), aim_r=(.30, -1, -.30), forearm_r=(20, 0, 0), aim_l=(-.30, -1, -.30), forearm_l=(20, 0, 0)))
    c.key(3, HAU, ease='in_quad')
    c.key(12.5, HAU, ease='linear')
    KAE = dict(BASE, hips=(-12, 34, 0), hips_pos=(.6, -8.2, .6), torso=(-12, 14, 0), chest=(-12, 22, 0), look=(8, 30, 0), foot_r=(4.8, 0, 4.6, -12, 40), foot_l=(-4.6, 0, -4.8, 0, 6), knee_r=20, knee_l=26,
               aim_l=(-.30, -1, -.46), forearm_l=(4, 0, 0), aim_r=(.86, -.20, .44), forearm_r=(46, 0, 0))
    c.key(16, KAE, ease='out_cubic')
    c.key(20, KAE, hips_pos=(.6, -7.6, .6), look=(6, 34, 0), ease='inout_sine')
    # 左の肩の砂を、右手でひと払い
    c.key(23.4, KAE, hips=(-6, 16, 0), hips_pos=(.2, -4.2, .2), torso=(-5, 6, 0), chest=(-5, 6, 0), look=(-6, 16, 0), aim_l=(-.30, -1, -.10), forearm_l=(12, 0, 0), aim_r=(-.52, .02, -1), forearm_r=(58, 0, 0), elbow_r=20, ease='inout_sine')
    c.key(28, END, foot_r=(3.4, 0, 2.6, 0, 20), foot_l=(-3.2, 0, -2.8, 0, 10), aim_r=(.40, -1, -.24), ease='inout_sine')
    c.lag(forearm_r=.4, forearm_l=.4)
    fp(c, 'r', off(0), (2.4, (7.6, -10.6, -12.4), (12.6, -17, -4.6), 40, 'out_quad'), (4.4, (7.0, -15.0, -11), (12, -21, -4), 40, 'in_quad'), (12.6, (7.0, -15.4, -11), (12, -21, -4), 40), (16, (9.8, -8.0, -11.6), (13.8, -14.8, -4.2), 70, 'out_cubic'), (20, (8.4, -8.6, -12), (13, -15, -4.4), 70, 'inout_sine'), off(26))
    fp(c, 'l', off(0), (2.6, (7.6, -10.8, -12.4), (12.6, -17, -4.6), 40, 'out_quad'), (4.6, (7.0, -15.0, -11), (12, -21, -4), 40, 'in_quad'), (13, *off(0)[1:4]))
    c.cam(rot=[[0, 0, 0, 0], [3, -3.0, 0, 0, 'in_quad'], [8, -1.4, .8, .8, 'inout_sine'], [13, -2.4, 0, 0, 'inout_sine'], [16, .8, -.8, 0, 'out_cubic'], [22, 0, 0, 0, 'inout_sine']])
    return c


def jutsu_sunadaki():
    """人差し指で天を突く(4) → その手を返して、てのひらで砂を受けるように待つ → 太くなるにつれ両手で支える(24〜42) → 手を握って砂を止める(44) → 拳を振り下ろす(52) → 膝の砂を払う。時刻は Sunadaki と同じ"""
    c = cast('jutsu_sunadaki', 80, fade=(1, 8))
    S = dict(BASE, hips=(-2, -10, 0), hips_pos=(0, -3.0, .4), torso=(0, -4, 0), chest=(4, -6, 0), look=(16, 6, 0), foot_r=(4.0, 0, 3.4, 0, 28), foot_l=(-3.8, 0, -3.0, 0, 10), knee_r=12, knee_l=12)
    c.key(0, S, hips_pos=(0, -5.4, .4), chest=(-10, -6, 0), look=(4, 0, 0), aim_r=(.20, -.90, -.60), forearm_r=(30, 0, 0), aim_l=(-.34, -1, -.20), forearm_l=(26, 0, 0))
    c.key(4, S, hips_pos=(0, -.9, 0), chest=(10, -4, 0), look=(26, 4, 0), aim_r=(.16, 1, -.24), forearm_r=(2, 0, 0), aim_l=(-.40, -1, .16), forearm_l=(12, 0, 0), ease='out_cubic')
    c.key(9, S, hips_pos=(0, -1.2, 0), chest=(9, -4, 0), look=(26, 4, 0), aim_r=(.16, 1, -.26), forearm_r=(4, 0, 0), aim_l=(-.40, -1, .10), forearm_l=(14, 0, 0), ease='inout_sine')
    # てのひらを上へ返して前へ
    c.key(17, S, hips_pos=(0, -2.6, .4), chest=(2, -14, 0), look=(8, 14, 0), aim_r=(.30, -.10, -1), forearm_r=(26, 0, 0), elbow_r=14, aim_l=(-.44, -1, .06), forearm_l=(20, 0, 0), ease='inout_sine')
    c.key(26, S, hips_pos=(0, -3.2, .6), chest=(1, -10, 0), look=(8, 10, 0), aim_r=(.34, -.02, -1), forearm_r=(24, 0, 0), elbow_r=14, aim_l=(-.50, -.50, -.80), forearm_l=(34, 0, 0), ease='inout_sine')
    # 重くなる。両手で持ち上げて支える
    OMO = dict(S, hips=(-4, 0, 0), hips_pos=(0, -5.2, 1.0), chest=(6, 0, 0), look=(12, 0, 0), foot_r=(5.0, 0, 3.0, 0, 32), foot_l=(-4.8, 0, -2.6, 0, 20), knee_r=18, knee_l=18, aim_r=(.46, .44, -1), forearm_r=(36, 0, 0), elbow_r=16, aim_l=(-.46, .44, -1), forearm_l=(36, 0, 0), elbow_l=16)
    c.key(34, OMO, ease='inout_sine')
    for t, q in ((36, .3), (38, -.2), (40, .3)):
        c.key(t, OMO, hips_pos=(q, -5.4 - .2 * (t - 34) / 6, 1.0), ease='inout_sine')
    # 握って止める。静止
    c.key(44, OMO, hips_pos=(0, -3.4, .4), chest=(9, 0, 0), look=(18, 0, 0), aim_r=(.26, .84, -.80), forearm_r=(44, 0, 0), aim_l=(-.26, .84, -.80), forearm_l=(44, 0, 0), ease='out_cubic')
    c.key(48.6, OMO, hips_pos=(0, -2.4, .8), chest=(14, 0, 0), look=(20, 0, 0), aim_r=(.24, 1, -.30), forearm_r=(40, 0, 0), aim_l=(-.24, 1, -.30), forearm_l=(40, 0, 0), ease='inout_sine')
    DON = dict(BASE, hips=(-18, 0, 0), hips_pos=(0, -8.4, -1.4), torso=(-14, 0, 0), chest=(-16, 0, 0), look=(14, 0, 0), foot_r=(5.0, 0, 3.0, 0, 32), foot_l=(-4.8, 0, -2.6, 0, 20), knee_r=20, knee_l=20)
    c.key(52, DON, aim_r=(.24, -.74, -1), forearm_r=(12, 0, 0), aim_l=(-.24, -.74, -1), forearm_l=(12, 0, 0), ease='in_cubic')
    c.key(54, DON, hips_pos=(0, -9.2, -1.4), aim_r=(.26, -.86, -.90), forearm_r=(14, 0, 0), aim_l=(-.26, -.86, -.90), forearm_l=(14, 0, 0), ease='out_cubic')
    c.key(62, DON, hips=(-14, 0, 0), hips_pos=(0, -7.8, -1.0), look=(16, 0, 0), aim_r=(.28, -.84, -.84), forearm_r=(18, 0, 0), aim_l=(-.28, -.84, -.84), forearm_l=(18, 0, 0), ease='inout_sine')
    # 手をぱんぱんとはたく
    HATA = dict(S, hips=(-3, 0, 0), hips_pos=(0, -1.8, 0), chest=(-4, 0, 0), look=(-6, 0, 0))
    c.key(69, HATA, aim_r=(-.04, -.40, -1), forearm_r=(52, 0, 0), elbow_r=26, aim_l=(.04, -.52, -1), forearm_l=(52, 0, 0), elbow_l=26, ease='inout_sine')
    c.key(71, HATA, aim_r=(-.04, -.62, -1), forearm_r=(48, 0, 0), elbow_r=26, aim_l=(.04, -.34, -1), forearm_l=(56, 0, 0), elbow_l=26, ease='out_quad')
    c.key(73, HATA, aim_r=(-.04, -.36, -1), forearm_r=(56, 0, 0), elbow_r=26, aim_l=(.04, -.60, -1), forearm_l=(48, 0, 0), elbow_l=26, ease='out_quad')
    c.key(80, END, foot_r=(3.4, 0, 2.6, 0, 20), foot_l=(-3.2, 0, -2.8, 0, 10), ease='inout_sine')
    c.lag(forearm_r=.4, forearm_l=.6, look=-.3)
    fp(c, 'r', off(0), (4, (6.4, 1.6, -12), (11.4, -6.6, -5), 30, 'out_cubic'), (9, (6.4, 1.2, -12), (11.4, -7, -5), 30, 'inout_sine'), (17, (6.6, -7.0, -13), (11.4, -13, -5), 170, 'inout_sine'), (26, (6.8, -6.6, -12.8), (11.6, -12.8, -5), 170, 'inout_sine'), (34, (8.6, -5.6, -12), (13, -12.4, -4.6), 160, 'inout_sine'), (40, (8.6, -6.2, -12), (13, -12.8, -4.6), 160, 'inout_sine'),
       (44, (8.0, -2.4, -12), (12.6, -9.6, -4.8), 60, 'out_cubic'), (48.6, (8.4, .4, -11), (13, -7.6, -4.4), 50, 'inout_sine'), (52, (7.4, -10.4, -13), (12.2, -16, -5), 70, 'in_cubic'), (55, (7.6, -11.4, -12.4), (12.4, -17, -4.6), 70, 'out_cubic'), (62, (7.8, -11.0, -12), (12.6, -16.8, -4.4), 70, 'inout_sine'), off(70))
    fp(c, 'l', off(0), (22, *off(0)[1:4]), (34, (8.6, -5.8, -12), (13, -12.6, -4.6), 160, 'out_cubic'), (40, (8.6, -6.4, -12), (13, -13, -4.6), 160, 'inout_sine'), (44, (8.0, -2.6, -12), (12.6, -9.8, -4.8), 60, 'out_cubic'), (48.6, (8.4, .2, -11), (13, -7.8, -4.4), 50, 'inout_sine'), (52.3, (7.4, -10.6, -13), (12.2, -16.2, -5), 70, 'in_cubic'),
       (55, (7.6, -11.6, -12.4), (12.4, -17.2, -4.6), 70, 'out_cubic'), (62, (7.8, -11.2, -12), (12.6, -17, -4.4), 70, 'inout_sine'), off(70))
    c.cam(rot=[[0, 0, 0, 0], [4, 1.6, 0, 0, 'out_cubic'], [17, 0, .4, 0, 'inout_sine'], [34, -.6, 0, 0, 'inout_sine'], [44, .8, 0, 0, 'out_cubic'], [48.6, 1.4, 0, 0, 'inout_sine'], [52, -2.8, 0, 0, 'in_cubic'], [58, -.4, 0, 0, 'out_quad'], [66, 0, 0, 0, 'inout_sine']])
    c.ev([52, 'shake:0.35'])
    return c


def jutsu_sunanoshiro():
    """しゃがんで両手で砂を寄せ、ぺたぺた(4,8)と固める → 力を込めて押さえ(12) → 桶をすぽんと抜いて両手を上げる(14) → 片膝のまま小さな軍勢を見下ろし、軍配のように腕を振って前を差す(30) → 満足げに立つ。時刻は Sunanoshiro と同じ"""
    c = cast('jutsu_sunanoshiro', 58, fade=(1, 8))
    K = dict(BASE, hips=(-14, 0, 0), hips_pos=(0, -9.6, .6), torso=(-14, 0, 0), chest=(-14, 0, 0), look=(-10, 0, 0), foot_r=(4.8, 0, 4.4, -26, 26), foot_l=(-4.6, 0, -4.4, 0, 16), knee_r=22, knee_l=24)
    c.key(0, K, hips_pos=(0, -6.0, .6), aim_r=(.70, -.90, -.60), forearm_r=(20, 0, 0), aim_l=(-.70, -.90, -.60), forearm_l=(20, 0, 0))
    c.key(3, K, aim_r=(.52, -.86, -1), forearm_r=(26, 0, 0), aim_l=(-.52, -.86, -1), forearm_l=(26, 0, 0), ease='out_cubic')
    c.key(5, K, aim_r=(.34, -.42, -1), forearm_r=(34, 0, 0), aim_l=(-.34, -.90, -1), forearm_l=(20, 0, 0), chest=(-14, 7, 0), ease='out_quad')
    c.key(7, K, aim_r=(.28, -.88, -1), forearm_r=(20, 0, 0), aim_l=(-.34, -.42, -1), forearm_l=(34, 0, 0), chest=(-14, -7, 0), ease='out_quad')
    c.key(9, K, aim_r=(.34, -.42, -1), forearm_r=(34, 0, 0), aim_l=(-.28, -.88, -1), forearm_l=(20, 0, 0), chest=(-14, 6, 0), ease='out_quad')
    c.key(12, K, hips=(-20, 0, 0), hips_pos=(0, -10.0, -.6), torso=(-18, 0, 0), chest=(-18, 0, 0), aim_r=(.30, -.86, -1), forearm_r=(8, 0, 0), aim_l=(-.30, -.86, -1), forearm_l=(8, 0, 0), ease='inout_cubic')
    c.key(15, K, hips=(-6, 0, 0), hips_pos=(0, -7.0, 1.4), torso=(-2, 0, 0), chest=(8, 0, 0), look=(4, 0, 0), aim_r=(.58, .60, -.90), forearm_r=(20, 0, 0), aim_l=(-.58, .60, -.90), forearm_l=(20, 0, 0), ease='out_cubic')
    c.key(20, K, hips=(-6, 0, 0), hips_pos=(0, -7.6, 1.4), torso=(-3, 0, 0), chest=(5, 0, 0), look=(-4, 0, 0), aim_r=(.62, .44, -.90), forearm_r=(26, 0, 0), aim_l=(-.62, .44, -.90), forearm_l=(26, 0, 0), ease='inout_sine')
    SAIHAI = dict(K, hips=(-8, 12, 0), hips_pos=(0, -8.0, .8), torso=(-6, 8, 0), chest=(-4, 10, 0), look=(-2, -16, 0), aim_l=(-.36, -.80, -.70), forearm_l=(52, 0, 0), elbow_l=14)
    c.key(26, SAIHAI, hips=(-6, -16, 0), chest=(4, -18, 0), torso=(-4, -8, 0), look=(-6, 26, 0), aim_r=(.80, .90, .10), forearm_r=(30, 0, 0), ease='inout_cubic')
    c.key(30, SAIHAI, aim_r=(.06, -.04, -1), forearm_r=(2, 0, 0), ease='in_cubic')
    c.key(32, SAIHAI, aim_r=(.04, -.12, -1), forearm_r=(4, 0, 0), ease='out_cubic')
    c.key(44, SAIHAI, hips_pos=(0, -7.6, .8), aim_r=(.05, -.08, -1), forearm_r=(6, 0, 0), ease='inout_sine')
    c.key(58, END, foot_r=(3.4, 0, 2.6, 0, 20), foot_l=(-3.2, 0, -2.8, 0, 10), ease='inout_sine')
    c.lag(forearm_r=.4, forearm_l=.4, look=-.3)
    R, L = [off(0)], [off(0)]
    for t, a, b in ((3, -11.4, -11.4), (5, -7.8, -11.8), (7, -11.8, -7.8), (9, -7.8, -11.8), (12, -12.4, -12.4)):
        for row, y in ((R, a), (L, b)):
            row.append((t, (5.4, y, -14), (10.6, y - 5.4, -5.4), 80, 'out_quad'))
    for row in (R, L):
        row += [(15, (8.4, -3.6, -12.4), (13, -10.8, -4.8), 40, 'out_cubic'), (20, (8.8, -5.0, -12), (13.2, -12, -4.6), 40, 'inout_sine')]
    fp(c, 'r', *R, (26, (12.2, 1.4, -10.4), (15.6, -7.4, -4), 40, 'inout_cubic'), (30, (4.4, -5.4, -15.4), (10, -11.6, -6), 80, 'in_cubic'), (44, (4.6, -5.8, -15), (10.2, -12, -5.8), 80, 'inout_sine'), off(54))
    fp(c, 'l', *L, off(27))
    c.cam(rot=[[0, 0, 0, 0], [3, -1.6, 0, 0, 'out_cubic'], [12, -3.0, 0, 0, 'inout_cubic'], [15, 1.2, 0, 0, 'out_cubic'], [26, .6, 1.0, 0, 'inout_cubic'], [30, -.8, -.6, 0, 'in_cubic'], [38, 0, 0, 0, 'inout_sine']])
    return c


ALL = [jutsu_suna_tokage, jutsu_sunadaki, jutsu_sunanoshiro, jutsu_sunae, jutsu_tsurigane, jikai_hanatsu, makibishi_furi, sunaho, sunaho_ikari, sunaho_kaze, sunabyoubu_taosu, sunakashiwade, sunakashiwade_nido, sarekidan, karesansui, karesansui_kaesu, kurogane_ootachi, jutsu_hari_no_hara]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
