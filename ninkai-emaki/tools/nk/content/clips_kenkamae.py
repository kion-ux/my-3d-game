"""剣の構え（combat/melee/Kamae）: 上段・脇構え・居合腰の、立ち姿・連撃・溜め・返し、構えごとの受けと受け流し。
中段の連撃は clips_ken.py。書き方は nk/ken.py、置き場 Q と一人称の座標 E も clips_ken.py。"""
from ..ken import A, AIRLEG, B, FEET, Ken, lift, pose_loop, st
from .clips_ken import (AGE_F, AGE_H, AGE_W, DOU_F, DOU_H, DOU_W, E, FP_OUT_L, FREE_SAYA, GYAKU_F, GYAKU_H, GYAKU_W, HIDARI_F, HIDARI_H, HIDARI_W, KAMAE, KAMAE_S, KARA_F, KARA_H, KARA_V, KARA_W, KESA_F, KESA_H, KESA_W,
                        NUKI_F, NUKI_H, NUKI_M, Q, SAYA, SAYA_L, SAYA_S, STAMP, STEP, TAME_S, U, TSUKI_F, TSUKI_H, YOKO_E, cut, sword_iai)

UP_L = dict(edge=(0, .6, -.8))

# 上段: 柄を額の上に。左足前、胸を開く。一人称は柄と拳が右上の隅に
JOU_S = Q((2.0, 29.2, -3.6), (-.05, .60, .80), U(.36, .47))
JOU = (JOU_S, B(-8, 2, 0, 2.2, .2))
# 脇構え: 半身。刃は右の腰の後ろへ流し、左の肩を見せる
WAKI_S = Q((7.0, 13.4, 2.6), (.30, -.40, .87), E(.80, -.56, 12.5, 1.60, -.95))
WAKI = (WAKI_S, B(-50, -12, 0, 4.4, .2))


def ken_jou_kamae():
    return pose_loop('ken_jou_kamae', 64, JOU, feet='L', edge=(0, .7, -.7), sway=.8, fade=(5, 5))


def ken_waki_kamae():
    return pose_loop('ken_waki_kamae', 68, WAKI, feet='L2', edge=(0, -1, 0), sway=.8, fade=(5, 5))


# ---------------------------------------------------------------- 中段の溜め: 貫き
C_TAME = Q((7.6, 17.8, 3.8), (-.12, .05, -.99), E(.60, -.50, 10.5, .10, -.04, el=(15, -16, 2)))


def ken_c_tame_hold():
    """刃を寝かせて右の腰の後ろへ引き、切っ先だけを相手に残す"""
    return pose_loop('ken_c_tame_hold', 20, (C_TAME, B(-60, -12, 0, 6.2, -1.4)), feet='L2', edge=YOKO_E, sway=.45, fade=(4, 2))


def ken_c_tame():
    """貫き: 後ろ足から腰、腰から切っ先まで一直線。伸びきった所で止まる"""
    far = Q((.6, 19.0, -15.2), (0, .03, -1), E(.16, -.33, 21, .0, -.04, el=(11, -16, -8)))
    return cut('ken_c_tame', 5, 36, (C_TAME, B(-66, -14, 0, 7.0, -2.0)), (TSUKI_H, B(38, -26, 0, 6.8, 9.0)), (far, B(50, -32, 0, 7.4, 10.8)), KAMAE, s0=C_TAME, body0=B(-60, -12, 0, 6.2, -1.4), w0=1.0, edge0=(YOKO_E, YOKO_E),
               feet=('L2', dict(foot_r=(2.6, 0, -13.8, 0, 4), foot_l=(-3.2, 0, 7.0, -54, 20))), run=1.5, follow=1.2, over=.03, hold=10, sink=3, push=-6, edge=(YOKO_E, YOKO_E), cam=(-2.4, 1.8, 1.2), osc=.6, fade=(1, 5), ev=[[4.6, 'fx:core/land_dust@root']])


def ken_nuku():
    """静かに抜く: 鞘を引き、切っ先を前へ回して構えへ"""
    c = Ken('ken_nuku', 16, mask='auto', fade=(1, 5))
    m = Q((4.8, 18.4, -11.2), (.30, .20, -.93), E(.46, -.36, 16, .56, .16))
    c.blade = [(0, st(SAYA_S), 'linear'), (4.6, st(NUKI_M), 'in_quad'), (6.4, st(m), 'linear'), (9, st((m[0], (.26, .60, -.75), *E(.40, -.40, 16, .30, .50))), 'out_quad'), (16, st(KAMAE_S), 'inout_sine')]
    for t, b in ((0, SAYA[1]), (5, B(16, -12, 0, 3.4, .8)), (9, B(-14, -6, 0, 2.6, .6)), (16, KAMAE[1])):
        c.set(t, 'inout_sine', **b)
    c.set(0, **FEET['R2'], knee_r=(12,), knee_l=(12,), look=(-2, 0, 0), off=(0,), **SAYA_L)
    c.set(6, off=(0,))
    c.set(7, 'inout_sine', **FREE_SAYA)
    c.set(12, 'inout_sine', off=(1,))
    c.set(16, **FEET['R'])
    lift(c)
    c.dense = (3.6, 9)
    c.ev([3.0, 'sound:sword.draw'])
    return c.wire(FP_OUT_L)


# ---------------------------------------------------------------- 上段: 真っ向 → 大袈裟 → 兜割り
JOU_W = Q((2.2, 29.6, -.8), (.0, .16, .98), U(.36, .50))


def ken_j1():
    return cut('ken_j1', 7, 24, (JOU_W, B(-10, 18, 0, .4, -1.0)), (KARA_H, B(2, -24, 0, 6.0, 5.4)), (KARA_F, B(3, -36, 0, 7.6, 6.2)), JOU, ('L', 'R3'), run=1.8, follow=1.3, over=.05, hold=3, cam=(-4.2, 0, 0), sink=4, push=-2.4, osc=.7, end='L', ev=[[6.6, 'fx:core/land_dust@root']], eye_l=None)


def ken_j2():
    """落とした刃を右へ大きく回して担ぎ直し、体重ごと袈裟に"""
    side = Q((8.0, 17.0, -2.0), (.72, -.10, .69), E(.80, -.40, 13, 1.40, -.30))
    return cut('ken_j2', 8, 26, (KESA_W, B(-66, 12, -10, 2.2, -.6)), (KESA_H, B(12, -20, 4, 6.0, 5.0)), (KESA_F, B(58, -34, 12, 7.0, 5.8)), JOU, ('R3', 'L3'), prev='ken_j1', mid=[(3.0, side)], run=1.9, follow=1.7, hold=3, cam=(-2.8, 2.8, 3.2), sink=3, osc=.8, end='L', ev=[[7.6, 'fx:core/land_dust@root']])


LEAP = [(0, dict(foot_l=(-2.8, 0, -9.4, 0, 6), foot_r=(3.4, 0, 5.8, -44, 26), footw_r=(1,), footw_l=(1,), **AIRLEG, knee_r=(16,), knee_l=(16,))), (3.4, dict(footw_r=(1,), footw_l=(1,))), (5.4, dict(footw_r=(0,), footw_l=(0,)), 'inout_sine'), (8.6, dict(footw_r=(0,), footw_l=(0,), leg_r=(34, 0, 8), shin_r=(-92, 0, 0), leg_l=(10, 0, -8), shin_l=(-94, 0, 0))),
        (10.6, dict(footw_r=(1,), footw_l=(1,), foot_r=(3.4, 0, -9.6, 0, 10), foot_l=(-3.8, 0, 5.8, -46, 28)), 'in_quad'), (27, dict(foot_r=(3.4, 0, -9.6, 0, 10), foot_l=(-3.8, 0, 5.8, -46, 28))), (35.5, FEET['L'], 'inout_sine')]


def ken_j3():
    """兜割り: 跳び上がり、背まで振りかぶった刃を地まで落とす"""
    w = Q((2.4, 29.2, 1.4), (.0, -.34, .94), U(.36, .54))
    low = Q((1.4, 11.0, -12.6), (-.03, -.46, -.89), E(.08, -.66, 15.0, -.02, -.44))
    return cut('ken_j3', 11, 36, (w, B(-6, 32, 0, -6.2, .6)), (KARA_H, B(4, -34, 0, 6.0, 5.4)), (low, B(3, -52, 0, 9.0, 6.0)), JOU, prev='ken_j2', run=2.0, follow=1.2, over=.03, hold=9, legs=LEAP, sink=7, push=-2.6, cam=(-6.0, 0, 0), osc=.5, ev=[[2.6, 'fx:core/step_dust@root'], [11, 'fx:core/land_dust@root']], eye_l=None)


def ken_j_tame_hold():
    s = Q((2.4, 28.8, 1.0), (.0, -.10, .99), U(.36, .48))
    return pose_loop('ken_j_tame_hold', 20, (s, B(-14, 20, 0, 3.2, -1.2)), feet='L2', edge=(0, .7, -.7), sway=.5, fade=(4, 2))


def ken_j_tame():
    """岩断ち: 一足で踏み砕き、真っ二つに"""
    w = Q((2.4, 28.8, 1.6), (.0, -.20, .98), U(.36, .52))
    low = Q((1.4, 11.4, -12.6), (-.03, -.44, -.90), E(.08, -.66, 15.0, -.02, -.44))
    return cut('ken_j_tame', 6, 38, (w, B(-14, 26, 0, .6, -1.0)), (KARA_H, B(4, -30, 0, 7.2, 7.4)), (low, B(3, -48, 0, 9.4, 8.2)), JOU, s0=Q((2.4, 28.8, 1.0), (.0, -.10, .99), U(.36, .48)), body0=B(-14, 20, 0, 3.2, -1.2), edge0=((0, .7, -.7), (0, .7, -.7)), w0=1.0,
               feet=('L2', dict(foot_r=(3.0, 0, -13.0, 0, 6), foot_l=(-3.6, 0, 6.4, -50, 24))), run=1.7, follow=1.2, over=.03, hold=12, sink=7, push=-4, cam=(-6.6, 0, 0), osc=.7, fade=(1, 5), end='L', ev=[[5.6, 'fx:core/land_dust@root']], eye_l=None)


# ---------------------------------------------------------------- 脇構え: 逆風 → 左の袈裟 → 車斬り
def ken_w1():
    return cut('ken_w1', 5, 19, (AGE_W, B(-70, -26, -8, 6.6, 1.0)), (AGE_H, B(2, -10, 0, 4.4, 4.2)), (AGE_F, B(34, 12, 8, 2.0, 4.0)), WAKI, ('L2', 'R2'), run=1.9, cam=(3.0, 1.6, 1.8), end='L2', ev=[STEP])


def ken_w2():
    return cut('ken_w2', 5, 19, (HIDARI_W, B(58, 6, 9, 3.6, 3.0)), (HIDARI_H, B(8, -20, -3, 5.4, 4.8)), (HIDARI_F, B(-50, -30, -11, 6.6, 4.8)), WAKI, ('R2', 'L2'), prev='ken_w1', cam=(-2.0, -2.6, -2.6), end='L2', ev=[STEP])


def ken_w3():
    """車斬り: 脇から左へ一回り解き、低く胴を払う"""
    return cut('ken_w3', 8, 32, (DOU_W, B(-78, -14, 0, 6.4, 2.0)), (DOU_H, B(10, -24, 5, 7.4, 3.8)), (DOU_F, B(80, -20, 10, 7.0, 4.4)), WAKI, ('L2', 'R3'), prev='ken_w2', run=2.4, follow=1.9, hold=6, turns=dict(spin=[(0, 0), (1.6, 0), (7.8, 356, 'inout_sine'), (9.4, 360, 'out_quad')]), off=[(9, 1), (10.6, 0), (20, 0), (27, 1)],
               cam=(-.8, 4.4, 3.4), sink=3, osc=.7, end='L2', ev=[[3.0, 'fx:core/step_dust@root'], [7.4, 'fx:core/land_dust@root']])


def ken_w_tame_hold():
    s = Q((7.8, 11.4, 3.6), (.26, -.56, .79), E(.84, -.66, 12, 1.60, -1.2))
    return pose_loop('ken_w_tame_hold', 20, (s, B(-72, -30, -4, 7.6, -.4)), feet='L2', edge=(0, -1, 0), sway=.45, fade=(4, 2))


def ken_w_tame():
    """地擦り: 切っ先で地を裂きながら踏み込み、天まで斬り上げる"""
    w = Q((8.2, 10.6, 3.8), (.30, -.60, .74), E(.84, -.66, 12, 1.50, -1.1))
    low = Q((6.0, 9.4, -8.4), (.16, -.56, -.81), E(.44, -.66, 14, .50, -.72))
    top = Q((-2.4, 28.4, -5.4), (-.30, .94, .12), E(-.66, .14, 15, -.94, 1.1, el=(-4, -17, -4)))
    return cut('ken_w_tame', 6, 38, (w, B(-80, -36, -8, 9.0, .6)), (AGE_H, B(6, -4, 0, 1.4, 6.4)), (top, B(38, 26, 8, -2.8, 6.0)), WAKI, s0=w, body0=B(-72, -30, -4, 7.6, -.4), w0=1.0, mid=[(5.1, low)], feet=('L2', dict(foot_r=(2.8, 0, -11.0, -20, 6), foot_l=(-3.4, 0, 5.8, -48, 24))), run=2.2, follow=1.8, hold=9, sink=-4, push=-3, cam=(6.0, 1.4, 2.6), osc=.7, fade=(1, 5), end='L2',
               ev=[[4.2, 'fx:core/step_dust@root'], [6, 'fx:core/land_dust@root']])


# ---------------------------------------------------------------- 居合腰: 抜き打ち → 真っ向 → 袈裟（あとは血振りと納刀）
def ken_i2():
    """右へ抜けた刃を頭の上で返し、両手で真っ向に"""
    sword_iai()     # 足と刃を抜き打ちの終いから始める
    return cut('ken_i2', 5, 19, (KARA_W, B(-12, 16, -2, 2.4, 2.6)), (KARA_H, B(3, -22, 0, 5.8, 5.4)), (KARA_F, B(4, -32, 0, 7.4, 6.0)), KAMAE, ('R3', 'L3'), prev='sword_iai', mid=[(1.6, KARA_V)], run=1.8, follow=1.3, off=[(0, 0), (2.6, 1)], cam=(-3.6, 0, 0), sink=3, ev=[STEP], eye_l=None)


def ken_i3():
    return cut('ken_i3', 8, 30, (KESA_W, B(-60, 8, -8, 3.6, 2.2)), (KESA_H, B(12, -20, 3, 6.0, 4.6)), (KESA_F, B(60, -30, 11, 7.2, 5.2)), KAMAE, ('L3', 'R3'), prev='ken_i2', run=1.8, follow=1.7, hold=6, cam=(-2.4, 2.8, 3.2), sink=3, osc=.7, ev=[[7.6, 'fx:core/land_dust@root']])


def ken_iai_nuke():
    """抜け: 地を滑り、すれ違いざまに横一文字。斬った先で背を向けて沈む"""
    end = Q((11.0, 15.0, -3.6), (.92, -.10, -.36), E(.72, -.42, 14.5, 1.36, -.26, el=(17, -17, -4)))
    low = dict(foot_r=(3.0, 0, -12.8, 6, 6), foot_l=(-3.8, 0, 7.6, -50, 26))
    return cut('ken_iai_nuke', 5, 40, (TAME_S, B(64, -42, 8, 8.4, 1.0)), (NUKI_H, B(-8, -36, 0, 9.2, 6.6)), (end, B(-66, -38, -8, 9.6, 7.4)), KAMAE, ('R2', low), s0=TAME_S, body0=B(56, -34, 8, 7.0, .4), run=1.6, mid=[(4.3, NUKI_M)], follow=2.0, hold=15,
               free=FREE_SAYA, off=[(0, 0), (28, 0), (36, 1)], cam=(-.4, -5.0, -5.4), push=-5, sink=6, osc=.5, fade=(1, 5), ev=[[3.0, 'sound:sword.draw'], [3.6, 'fx:core/step_dust@root'], [6.4, 'fx:core/step_dust@root'], [8.6, 'fx:core/step_dust@root']])


def ken_iai_nobori():
    """昇り: 沈みきった腰を一気に伸ばし、鞘走りのまま天へ斬り上げる"""
    m = Q((1.6, 15.0, -11.0), (-.46, -.34, -.82), E(-.02, -.56, 14.5, -.52, -.60))
    hh = Q((4.0, 20.0, -12.0), (-.02, .20, -.98), E(.18, -.30, 16, .0, .10))
    end = Q((7.0, 30.0, -4.4), (.20, .97, .10), E(.70, .04, 15, .90, 1.1, el=(18, -14, -4)))
    return cut('ken_iai_nobori', 5, 34, (TAME_S, B(58, -46, 8, 9.6, .4)), (hh, B(-4, -2, 0, 1.0, 5.0)), (end, B(-40, 30, -8, -5.4, 4.2)), KAMAE, ('R2', dict(foot_r=(2.6, 0, -6.4, -38, 6), foot_l=(-3.2, 0, 3.0, -52, 24))), s0=TAME_S, body0=B(56, -34, 8, 7.0, .4), run=1.6, mid=[(4.2, m)], follow=2.0, hold=7,
               free=FREE_SAYA, off=[(0, 0), (22, 0), (30, 1)], cam=(7.0, -2.0, -2.6), push=-2, sink=-6, osc=.6, fade=(1, 5), ev=[[3.2, 'sound:sword.draw'], [4.2, 'fx:core/land_dust@root']])


# ---------------------------------------------------------------- 返し: 受けた直後の一太刀
def ken_c_kaeshi():
    """擦り上げ面: 相手の刃を棟で擦り上げ、落ちる間に面へ"""
    w = Q((3.8, 24.6, -7.4), (-.06, .97, .22), E(.36, .10, 14, .22, 1.0, el=(16, -11, -4)))
    return cut('ken_c_kaeshi', 4, 18, (w, B(-20, 6, 0, 3.0, .6)), (KARA_H, B(2, -20, 0, 5.2, 5.0)), (KARA_F, B(3, -28, 0, 6.4, 5.8)), KAMAE, ('R', 'R2'), run=1.5, follow=1.2, cam=(-3.4, 0, .6), sink=2, fade=(1, 4), ev=[[3.6, 'fx:core/step_dust@root']], eye_l=None)


def ken_j_kaeshi():
    """切り落とし: 相手の刃ごと上から落とす"""
    return cut('ken_j_kaeshi', 4, 22, (KARA_W, B(-4, 14, 0, 1.6, .4)), (KARA_H, B(3, -28, 0, 7.0, 5.0)), (KARA_F, B(4, -44, 0, 9.0, 5.6)), JOU, ('L', 'R3'), run=1.5, follow=1.2, over=.04, hold=3, cam=(-5.0, 0, 0), sink=5, fade=(1, 4), end='L', ev=[[3.8, 'fx:core/land_dust@root']], eye_l=None)


def ken_w_kaeshi():
    """抜き胴: 相手の脇をすり抜けながら"""
    return cut('ken_w_kaeshi', 4, 22, (DOU_W, B(-60, -20, -4, 6.4, 1.6)), (DOU_H, B(14, -26, 6, 7.4, 5.0)), (DOU_F, B(84, -20, 12, 7.2, 5.4)), WAKI, ('L2', 'R3'), run=1.5, follow=1.9, hold=3, off=[(4.6, 1), (6, 0), (13, 0), (18, 1)], cam=(-.6, 3.6, 4.0), sink=3, fade=(1, 4), end='L2', ev=[[3.4, 'fx:core/step_dust@root'], [6, 'fx:core/step_dust@root']])


def ken_i_kaeshi():
    """柄当て: 鞘に納めたまま柄頭を顔へ突き、のけぞる間に抜き払う"""
    push = Q((.6, 19.6, -14.0), (-.16, -.12, .98), E(.02, -.28, 17, -.34, -.62, back=True))
    pull = Q((-.8, 16.0, -9.4), (-.34, -.10, .93), E(-.14, -.52, 13.5, -.80, -.70, back=True))
    return cut('ken_i_kaeshi', 3, 26, (SAYA_S, B(44, -24, 4, 5.0, .6)), (push, B(-6, -24, 0, 5.4, 5.0)), (pull, B(16, -18, 2, 5.6, 4.2)), KAMAE, ('R2', 'R3'), s0=SAYA_S, body0=SAYA[1], run=1.4, follow=1.4, edge=None, after=[(5.6, SAYA_S, B(40, -22, 4, 6.0, 3.4), 'inout_sine'), (6.6, NUKI_M, B(16, -22, 2, 6.0, 4.6), 'in_quad'), (7.4, NUKI_H, B(-10, -20, 0, 6.0, 5.4), 'linear'), (9.0, NUKI_F, B(-54, -14, -10, 5.4, 5.6), 'out_cubic')],
               free=FREE_SAYA, off=[(0, 0), (16, 0), (22, 1)], cam=(-1.6, 1.0, 0), push=-3, fade=(1, 4), ev=[[2.6, 'fx:core/step_dust@root'], [5.8, 'sound:sword.draw']])


# ---------------------------------------------------------------- 受けの構え（構えごと）と、受けた瞬間
UKE_C = (Q((4.6, 15.8, -9.4), (-.40, .90, -.18), E(.44, -.44, 15, -.16, .30)), B(-12, -10, 0, 3.4, .4))
UKE_J = (Q((7.0, 26.0, -7.4), (-.92, -.16, -.36), E(.74, .30, 14.5, -.62, .44, el=(18, -8, -4))), B(-14, -6, -3, 3.0, .4))
UKE_W = (Q((6.6, 15.0, -7.6), (-.56, -.60, -.57), E(.66, -.26, 14, -.24, -.60, el=(17, -14, -4))), B(-26, -14, 0, 5.0, .4))
UKE_I = (Q((1.8, 18.0, -10.6), (-.52, -.50, .69), E(.34, -.22, 15.5, -.78, -.66)), B(18, -14, 0, 4.4, .8))
OUT = dict(edge=(0, .1, -1))


def guard_ken_c():
    return pose_loop('guard_ken_c', 44, UKE_C, feet='R2', edge=(0, .1, -1), sway=.6, fade=(1.4, 3.5))


def guard_ken_j():
    return pose_loop('guard_ken_j', 44, UKE_J, feet='L2', edge=(0, .5, -.9), sway=.6, fade=(1.4, 3.5))


def guard_ken_w():
    return pose_loop('guard_ken_w', 44, UKE_W, feet='L2', edge=(0, .1, -1), sway=.6, fade=(1.4, 3.5))


def guard_ken_i():
    return pose_loop('guard_ken_i', 44, UKE_I, feet='R2', off=0, free=dict(aim_l=(-.10, -.70, -.46), forearm_l=(62, 0, 0), elbow_l=(30,)), edge=(0, .3, -1), sway=.6, fade=(1.4, 3.5), eye_l=FP_OUT_L)


def _uke(name, at, body, back, cam, L=10):
    """受けた瞬間。0 tick が刃の噛み合った形。押し込まれ、刃が震え、足が滑る"""
    c = Ken(name, L, mask='auto', fade=(.6, 3.5))
    a = st(at)
    pushed = (a[0] + A(*back), a[1], a[2] + A(back[0] * .6, back[1] * .6, back[2] * .7), a[3], a[4])
    half = (a[0] + A(*back) * .55, a[1], a[2] + A(*back) * .35, a[3], a[4])
    c.blade = [(0, a, 'linear'), (1.6, pushed, 'out_cubic'), (3.2, half, 'inout_sine'), (4.8, pushed, 'inout_sine'), (L, half, 'inout_sine')]
    deep = {k: A(*v) for k, v in body.items()}
    deep['hips_pos'] = deep['hips_pos'] + A(0, -1.4, 1.6)
    deep['chest'] = deep['chest'] + A(5, 0, 0)
    c.set(0, **{k: A(*v) for k, v in body.items()})
    c.set(1.8, 'out_cubic', **deep)
    c.set(L, 'inout_sine', **{k: A(*v) for k, v in body.items()})
    c.set(0, **FEET['R2'], knee_r=(14,), knee_l=(14,), look=(-1, 0, 0), off=(1,))
    c.osc = (-.6, 1.6)
    c.dense = (0, 5)
    c.hasuji = (L / 2, 0, L, ((0, .1, -1), (0, .1, -1)), ((0, .1, -1), (0, .1, -1)), 1.0, 1.0)
    x, y, z = cam
    c.cam(rot=[[0, x * .6, y * .6, z * .6], [1.2, x, y, z, 'out_expo'], [4, -x * .2, -y * .15, -z * .1, 'inout_sine'], [L, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [1.4, 0, -.3, 1.6, 'out_expo'], [L, 0, 0, 0, 'inout_sine']])
    return c.wire()


def uke_ken_ru():
    return _uke('uke_ken_ru', Q((4.4, 20.4, -11.4), (.30, .93, -.20), E(.34, -.26, 16, .52, .62)), B(-22, -4, -5, 3.6, .8), (.4, -.6, 2.6), (1.8, 1.6, 1.4))


def uke_ken_lu():
    return _uke('uke_ken_lu', Q((-.6, 20.4, -11.4), (-.42, .89, -.18), E(-.12, -.28, 16, -.50, .60)), B(26, -4, 5, 3.6, .8), (-.4, -.6, 2.6), (1.8, -1.6, -1.4))


def uke_ken_rd():
    return _uke('uke_ken_rd', Q((6.8, 18.4, -10.2), (.26, -.93, -.26), E(.40, -.40, 15, 1.10, -.74, el=(15, -18, -4))), B(-30, -12, -4, 5.4, .8), (.6, -.3, 2.2), (-1.4, 1.6, 1.2))


def uke_ken_ld():
    return _uke('uke_ken_ld', Q((-2.0, 18.0, -10.6), (-.40, -.88, -.25), E(-.10, -.42, 15, -.96, -.74, el=(10, -20, -4))), B(30, -12, 4, 5.4, .8), (-.6, -.3, 2.2), (-1.4, -1.6, -1.2))


def _nagashi(name, a, b, c_, ya, yb, feet, cam):
    """受け流し: 頭の上に斜めの屋根を作って刃を滑らせ、体を入れ替えて振りかぶりに変える"""
    c = Ken(name, 15, mask='full', fade=(.6, 4))
    c.blade = [(0, st(a), 'linear'), (3.2, st(b), 'out_quad'), (8.5, st(c_), 'inout_sine'), (15, st(c_), 'linear')]
    c.set(0, **B(ya, -8, 0, 4.6, .6))
    c.set(3.4, 'out_quad', **B((ya + yb) / 2, -14, 0, 6.2, .8))
    c.set(9, 'inout_sine', **B(yb, 4, -6, 3.4, .6))
    c.set(15, 'inout_sine', **B(yb, 6, -6, 3.4, .6))
    c.set(0, **FEET['R'], knee_r=(14,), knee_l=(14,), look=(-1, 0, 0), off=(1,))
    c.set(3.6, 'inout_sine', **feet)
    c.set(15, **feet)
    lift(c)
    c.dense = (0, 9)
    c.hasuji = (7, 0, 14, ((0, .4, -1), (0, .4, -1)), ((0, .4, -1), (0, .4, -1)), 1.0, 1.0)
    x, y, z = cam
    c.cam(rot=[[0, x * .5, 0, 0], [3.2, x, y, z, 'out_quad'], [9, 0, 0, 0, 'inout_sine'], [15, 0, 0, 0]])
    return c.wire()


def ken_nagashi_r():
    """右へ抜ける。刃は左へ滑り落ちる"""
    return _nagashi('ken_nagashi_r', Q((3.6, 26.6, -9.0), (-.80, .10, -.59), E(.30, .22, 15, -.80, .42, el=(16, -9, -4))), Q((3.2, 27.4, -7.6), (-.70, -.62, -.36), E(.30, .34, 14.5, -.86, -.10, el=(16, -6, -4))), KESA_W, -4, -58, dict(foot_r=(6.4, 0, -3.8, 0, -14), foot_l=(-1.4, 0, 4.8, -20, 24)), (-1.6, -2.4, 3.4))


def ken_nagashi_l():
    """左へ抜ける。刃は右へ滑り落ちる"""
    return _nagashi('ken_nagashi_l', Q((-1.6, 26.2, -9.2), (.82, .12, -.56), E(-.34, .05, 15.5, .80, .36, el=(-3, -21, -5))), Q((-2.4, 26.8, -7.8), (.72, -.60, -.35), E(-.40, .13, 15, .84, -.18, el=(-4, -21, -5))), HIDARI_W, 10, 56, dict(foot_l=(-6.4, 0, -3.8, 0, -14), foot_r=(1.6, 0, 4.8, -20, 24)), (-1.6, 2.4, -3.4))


def ken_nagasare():
    """流された側: 得物に引かれてつんのめり、二歩泳ぐ"""
    from .clips_hajiki import c_
    from .clips_tai import KATANA
    c = c_('ken_nagasare', 24, mask='full', fade=(1, 4))
    c.key(0, KATANA, chest=(-12, 8, 0), arm_r=(96, 0, -10), forearm_r=(10, 0, 0))
    c.key(3.5, KATANA, hips=(-26, 26, 6), hips_pos=(0, -4.4, -5.0), torso=(-18, 14, 4), chest=(-22, 22, 8), head=(30, -30, 0), arm_r=(62, 0, -34), forearm_r=(4, 0, 0), arm_l=(-40, 0, -50), forearm_l=(24, 0, 0), foot_l=(-2.6, 0, -9.6, 0, 6), foot_r=(3.0, 0, 4.6, -46, 20), ease='out_cubic')
    c.key(9, KATANA, hips=(-30, 34, 6), hips_pos=(0, -5.2, -7.0), torso=(-22, 16, 4), chest=(-26, 20, 6), head=(34, -40, 0), arm_r=(40, 0, -30), forearm_r=(10, 0, 0), arm_l=(-56, 0, -44), forearm_l=(30, 0, 0), foot_r=(3.0, 0, -12.0, 0, 4), foot_l=(-2.8, 0, 2.0, -44, 12), ease='inout_sine')
    c.key(16, KATANA, hips=(-12, 10, 0), hips_pos=(0, -4.0, -4.0), chest=(-14, 6, 0), head=(20, -10, 0), foot_r=(3.0, 0, -9.0, 0, 8), foot_l=(-2.8, 0, 2.0, -20, 18), ease='inout_sine')
    c.key(24, KATANA, ease='inout_sine')
    c.lag(arm_l=.5, forearm_l=.8, head=.4)
    return c


ALL = [ken_c_tame_hold, ken_c_tame, ken_nuku, ken_jou_kamae, ken_waki_kamae, ken_j1, ken_j2, ken_j3, ken_j_tame_hold, ken_j_tame, ken_w1, ken_w2, ken_w3, ken_w_tame_hold, ken_w_tame, ken_i2, ken_i3, ken_iai_nuke, ken_iai_nobori, ken_c_kaeshi, ken_j_kaeshi, ken_w_kaeshi, ken_i_kaeshi,
       guard_ken_c, guard_ken_j, guard_ken_w, guard_ken_i, uke_ken_ru, uke_ken_lu, uke_ken_rd, uke_ken_ld, ken_nagashi_r, ken_nagashi_l, ken_nagasare]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    return out
