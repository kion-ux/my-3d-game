"""砂遁だけの動き。時刻は Java の定数（jutsu/pack/saton）と合わせる"""
from ..anim import Clip
from .clips_cast import cast
from .clips_kamae import BASE, END, fp, off
from .poses import *

# 合掌（cast_clap の決めと同じ形）
GASSHOU = dict(BASE, hips=(-8, 4, 0), hips_pos=(0, -4.0, -.8), torso=(-9, 2, 0), chest=(-10, 2, 0), look=(-10, 0, 0), foot_r=(4.2, 0, 3.0, 0, 30), foot_l=(-3.8, 0, -3.4, 0, 12), knee_r=24, knee_l=22,
               aim_r=(-.50, -.04, -1), forearm_r=(60, 0, 0), elbow_r=26, aim_l=(.50, -.04, -1), forearm_l=(60, 0, 0), elbow_l=26)


def karesansui():
    """合掌のまま動かない → 一歩だけ踏み出す(56) → 掬い上げた両腕で波を立てる(84) → 振り下ろす(116) → 立ち直って、もう一度手を合わせる。
    枯山水・砂津波の放った後 18 tick から始まる。"""
    c = cast('karesansui', 180, fade=(3, 10))
    c.key(0, GASSHOU)
    # 静止。息だけが動く
    c.key(18, GASSHOU, hips_pos=(0, -3.2, -.4), chest=(-7, 2, 0), torso=(-7, 2, 0), look=(-14, 0, 0), ease='inout_sine')
    c.key(38, GASSHOU, hips_pos=(0, -3.6, -.4), chest=(-9, 2, 0), torso=(-7, 2, 0), look=(-16, 0, 0), ease='inout_sine')
    # 重みを後ろへ
    c.key(51, GASSHOU, hips=(-4, 8, 0), hips_pos=(0, -3.0, 2.2), torso=(-2, 4, 0), chest=(-2, 6, 0), look=(-6, 0, 0), foot_r=(4.0, 2.2, 1.4, 14, 24), foot_l=(-3.8, 0, 1.6, 0, 16), ease='inout_sine')
    LOW = dict(BASE, hips=(-14, 26, 0), hips_pos=(0, -6.4, -2.2), torso=(-12, 10, 0), chest=(-12, 14, 0), look=(-6, 0, 0), foot_r=(3.8, 0, -6.2, 0, 14), foot_l=(-4.0, 0, 7.4, 0, 34), knee_r=14, knee_l=26,
               aim_r=(.62, -.72, .50), forearm_r=(12, 0, 0), aim_l=(-.70, -.62, .46), forearm_l=(12, 0, 0))
    c.key(56, LOW, aim_r=(.30, -.60, -.40), aim_l=(-.34, -.56, -.44), forearm_r=(34, 0, 0), forearm_l=(34, 0, 0), ease='in_quad')
    c.key(59, LOW, hips_pos=(0, -7.0, -2.4), ease='out_cubic')
    c.key(63, LOW, hips_pos=(0, -6.7, -2.2), aim_r=(.60, -.84, .30), aim_l=(-.66, -.78, .30), ease='inout_sine')
    UP = dict(LOW, hips=(2, 8, 0), hips_pos=(0, -3.6, -.4), torso=(6, 2, 0), chest=(12, 2, 0), look=(20, 0, 0), aim_r=(.44, 1, -.16), aim_l=(-.44, 1, -.12), forearm_r=(10, 0, 0), forearm_l=(10, 0, 0))
    c.key(74, LOW, hips=(-10, 18, 0), hips_pos=(0, -5.4, -1.4), torso=(-6, 6, 0), chest=(-2, 8, 0), look=(4, 0, 0), aim_r=(.80, .02, -.52), aim_l=(-.84, .0, -.48), forearm_r=(14, 0, 0), forearm_l=(14, 0, 0), ease='inout_sine')
    c.key(84, UP, ease='out_cubic')
    c.key(98, UP, hips_pos=(0, -3.9, .2), chest=(15, 2, 0), aim_r=(.40, 1, .02), aim_l=(-.40, 1, .06), ease='inout_sine')
    c.key(108, UP, hips=(6, 10, 0), hips_pos=(0, -3.0, 1.2), torso=(9, 4, 0), chest=(20, 4, 0), look=(12, 0, 0), aim_r=(.30, 1, .34), aim_l=(-.30, 1, .38), forearm_r=(26, 0, 0), forearm_l=(26, 0, 0), ease='inout_sine')
    DOWN = dict(LOW, hips=(-20, 10, 0), hips_pos=(0, -7.6, -3.4), torso=(-16, 4, 0), chest=(-20, 4, 0), look=(-2, 0, 0), aim_r=(.26, -.34, -1), aim_l=(-.26, -.38, -1), forearm_r=(5, 0, 0), forearm_l=(5, 0, 0))
    c.key(116, DOWN, ease='in_cubic')
    c.key(118, DOWN, hips_pos=(0, -8.4, -3.6), chest=(-25, 4, 0), aim_r=(.30, -.56, -1), aim_l=(-.30, -.60, -1), ease='out_cubic')
    c.key(134, DOWN, hips_pos=(0, -7.6, -3.2), chest=(-19, 4, 0), look=(2, 0, 0), aim_r=(.30, -.44, -1), aim_l=(-.30, -.48, -1), ease='inout_sine')
    # 残心
    TATSU = dict(GASSHOU, hips=(-2, 4, 0), hips_pos=(0, -1.2, 0), torso=(-2, 2, 0), chest=(-2, 2, 0), look=(0, 0, 0), foot_r=(3.0, 0, -1.6, 0, 14), foot_l=(-3.0, 0, 2.2, 0, 12), knee_r=6, knee_l=6)
    c.key(150, TATSU, ease='inout_sine')
    c.key(164, TATSU, torso=(-8, 2, 0), chest=(-10, 2, 0), look=(-20, 0, 0), hips_pos=(0, -1.5, .2), ease='inout_sine')
    c.key(180, END, foot_r=(3.4, 0, -1.6, 0, 20), foot_l=(-3.0, 0, 2.2, 0, 12), ease='inout_sine')
    c.lag(forearm_r=.4, forearm_l=.5)
    for s, k in (('r', 0), ('l', .3)):
        fp(c, s, (0, (3.0, -7.3, -11.8), (9.6, -12.8, -4.8), 0), (38, (3.0, -7.6, -11.6), (9.6, -13, -4.8), 0, 'inout_sine'), (51, (3.0, -7.0, -11.4), (9.6, -12.6, -4.6), 0, 'inout_sine'), (57 + k, (10, -11.5, -8.4), (14, -18, -2), 20, 'in_quad'),
           (66, (11.6, -11, -8), (15, -17, -2), 30, 'inout_sine'), (78 + k, (11.8, -3.4, -11), (15.8, -11, -5), 40, 'inout_sine'), (86, (11.4, 1.8, -11.2), (15.6, -7, -5), 50, 'out_cubic'), (106, (11.0, 2.6, -10.8), (15.4, -6, -5), 50, 'inout_sine'),
           (116 + k * .5, (7.6, -7.4, -12.4), (12.4, -14, -5), 80, 'in_cubic'), (119, (8.0, -8.8, -11.8), (12.6, -15.6, -5), 80, 'out_cubic'), (132, (8.4, -9.0, -11.2), (12.6, -16, -4), 70, 'inout_sine'), (150, (3.2, -8.0, -11.4), (9.8, -13.4, -4.6), 0, 'inout_sine'),
           (164, (3.2, -8.3, -11.2), (9.8, -13.7, -4.6), 0, 'inout_sine'), off(177))
    c.cam(rot=[[0, 0, 0, 0], [51, .8, 0, 0, 'inout_sine'], [56, -1.8, 0, .5, 'in_quad'], [60, -.4, 0, 0, 'out_quad'], [84, 1.6, 0, 0, 'inout_sine'], [108, 2.2, 0, 0, 'inout_sine'], [116, -2.6, 0, 0, 'in_cubic'], [122, -.6, 0, 0, 'out_quad'], [150, 0, 0, 0, 'inout_sine']])
    c.ev([56, 'shake:0.25'], [56, 'fx:core/step_dust@root'], [115.6, 'shake:0.5'])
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
    """三つの槌(15, 23, 31)を柄で受け、焼き入れて立て(39)、刃文を見上げ(41〜49)、右後ろへ引いて(52)横一文字(55)、頭上へ回して真っ向(69)。刃が砂に還る(80〜102)。"""
    c = cast('kurogane_ootachi', 120, mask='full', fade=(3, 8))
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
    # 頭上へ
    UE = dict(BASE, hips=(8, -2, 0), hips_pos=(0, -.4, -.2), torso=(10, -2, 0), chest=(16, -4, 0), look=(8, 0, 0), foot_r=(3.8, 0, 3.4, -30, 24), foot_l=(-3.4, 0, -5.0, 0, 10),
              aim_r=(.12, 1, .10), forearm_r=(34, 0, 0), aim_l=(-.06, 1, .10), forearm_l=(40, 0, 0))
    c.key(66, UE, ease='inout_sine')
    KIRU = dict(BASE, hips=(-32, 0, 0), hips_pos=(0, -6.8, -2.8), torso=(-20, 0, 0), chest=(-20, 0, 0), look=(-2, 0, 0), foot_r=(4.4, 0, 5.2, -30, 24), foot_l=(-4.0, 0, -8.4, 0, 10), knee_r=14, knee_l=26,
                aim_r=(-.24, -.52, -1), forearm_r=(4, 0, 0), aim_l=(.30, -.62, -.92), forearm_l=(10, 0, 0))
    c.key(69, KIRU, ease='in_cubic')
    c.key(70.4, KIRU, hips_pos=(0, -7.6, -2.9), aim_r=(-.24, -.72, -.94), aim_l=(.30, -.80, -.84), ease='out_quad')
    c.key(82, KIRU, hips_pos=(0, -7.0, -2.8), look=(2, 0, 0), aim_r=(-.24, -.66, -.95), aim_l=(.30, -.76, -.86), ease='inout_sine')
    # 砂になって指のあいだから落ちるのを、立って見送る
    SUNA = dict(BASE, hips=(-4, -6, 0), hips_pos=(0, -2.4, -1.0), torso=(-4, -2, 0), chest=(-6, -4, 0), look=(-18, -4, 0), foot_r=(3.8, 0, 3.0, -10, 24), foot_l=(-3.4, 0, -4.4, 0, 10), aim_r=(-.10, -.34, -1), forearm_r=(24, 0, 0), elbow_r=-50, aim_l=(.34, -.60, -.80), forearm_l=(30, 0, 0))
    c.key(96, SUNA, ease='inout_sine')
    c.key(106, SUNA, aim_r=(-.06, -.28, -1), look=(-12, -4, 0), ease='inout_sine')
    c.key(120, END, foot_r=(3.4, 0, 1.0, 0, 28), foot_l=(-3.0, 0, -4.4, 0, 8), ease='inout_sine')
    c.tremble(1.0, 69, 73, bones=('chest', 'torso')).lag(look=-.2)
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
              (66, (5.6, 5.4, -11.6) if r else (-3.4, 4.6, -10.6), (11.6, -4, -5) if r else (-10.6, -5, -4), 86, 'inout_sine'), (69, (3.4, -8.6, -13.8) if r else (-1.4, -10.6, -11.2), (11.4, -15.6, -4.6) if r else (-9.4, -17, -3.8), 76, 'in_cubic'),
              (70.4, (3.6, -9.8, -13.2) if r else (-1.2, -11.6, -10.8), (11.4, -16.4, -4.6) if r else (-9.4, -17.6, -3.8), 76, 'out_quad'), (82, (3.6, -9.4, -13.2) if r else (-1.2, -11.2, -10.8), (11.4, -16.2, -4.6) if r else (-9.4, -17.4, -3.8), 76, 'inout_sine'),
              (96, (4.6, -7.4, -12.6) if r else (-6.4, -10.6, -9.6), (11.6, -14.4, -4.8) if r else (-11, -17.4, -3), 20, 'inout_sine'), (106, (4.8, -7.8, -12.2) if r else (-6.8, -11.4, -9), (11.8, -14.8, -4.6) if r else (-11, -18, -3), 20, 'inout_sine'), (117, *(FP_OFF_R if r else FP_OFF_L), 'inout_sine')]
        c.view(q, K)
    rot = [[0, -.4, 0, 0]]
    for i, t in enumerate((15, 23, 31)):
        rot += [[t, 0, 0, 0, 'inout_sine'], [t + 1, -1.8 - .4 * i, 0, .8 * (-1) ** i, 'out_quad'], [t + 5, 0, 0, 0, 'inout_sine']]
    rot += [[39, .8, 0, 0, 'inout_sine'], [49, 1.6, 0, .6, 'inout_sine'], [53, 0, -1.8, 1.8, 'inout_sine'], [55.2, -.4, 2.0, -2.0, 'in_quad'], [57, 0, 2.4, -2.4, 'out_quad'], [66, 3.2, 0, 0, 'inout_sine'], [69, -4.4, 0, 0, 'in_cubic'], [72, -1.4, 0, .8, 'out_quad'], [88, 0, 0, 0, 'inout_sine']]
    c.cam(rot=rot)
    c.ev([54, 'sound:taijutsu.whoosh_heavy'], [67.5, 'sound:taijutsu.whoosh_heavy'], [55, 'fx:core/step_dust@root'], [69, 'fx:core/step_dust@root'], [69, 'shake:0.5'])
    return c


ALL = [karesansui, karesansui_kaesu, kurogane_ootachi]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
