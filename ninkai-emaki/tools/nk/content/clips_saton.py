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


ALL = [jikai_hanatsu, makibishi_furi, sunaho, sunaho_ikari, sunaho_kaze, sunabyoubu_taosu, sunakashiwade, sunakashiwade_nido, sarekidan, karesansui, karesansui_kaesu, kurogane_ootachi, jutsu_hari_no_hara]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
