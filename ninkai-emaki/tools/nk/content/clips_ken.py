"""刀の型「太刀」。両手で握り、腰で斬る。書き方は nk/ken.py。
構えは二つ: 抜いた後の中段（sword_kamae）と、鞘に納めた居合腰（sword_osame）。三秒打ち合わなければ納め、次の一打は抜き打ちになる。"""
from ..ken import A, AIRLEG, B, FEET, Ken, cut, pose_loop, st
from .clips_move import RUN_FOOT, _s, feet as run_feet, wave

# 中段: 右足前。切っ先は相手の喉
KAMAE_S = ((2.8, 14.6, -7.8), (-.12, .44, -.89), (5.0, -7.8, -14.2), (-.24, .52, -.82), (12.5, -18, -4))
KAMAE = (KAMAE_S, B(8, -14, 0, 2.6, .4))
# 居合腰: 鞘は左の腰。右手は柄、左手は鯉口
SAYA_S = ((-1.6, 14.0, -8.0), (-.30, -.20, .93), (-3.4, -10.4, -13.6), (-.62, -.24, .60), (7, -19, -5))
SAYA = (SAYA_S, B(30, -22, 0, 4.0, .8))
SAYA_L = dict(aim_l=(-.02, -.78, -.42), forearm_l=(58, 0, 0), elbow_l=(30,))
FP_OUT_L = [(0, (-9, -13, -7), (-12, -20, -1), 40), (1, (-9, -13, -7), (-12, -20, -1), 40)]
HIT = [('sound:sword.swing', -1.6)]


def sword_kamae():
    return pose_loop('sword_kamae', 64, KAMAE)


def sword_osame():
    return pose_loop('sword_osame', 72, SAYA, feet='R2', off=0, free=SAYA_L, look=(-3, 0, 0), fade=(5, 5), sway=.7, eye_l=FP_OUT_L)


def _run(name, blade, body, off, free=None, eye_l=None):
    c = Ken(name, 10, 'loop', fade=(3, 4), speed=4.8)
    run_feet(c, RUN_FOOT)
    c.set(0, off=(off,), look=(-4, 0, 0))
    s = st(blade)
    for i in range(9):
        t = 10 * i / 8
        k = _s(t, 10, 2, -.30)
        c.blade.append((t, (s[0] + A(.3 * _s(t, 10, 1, .1), .7 * k, 0), s[1] + A(0, .06 * k, 0), s[2] + A(.2 * _s(t, 10, 1, .1), .5 * k, 0), s[3] + A(0, .03 * k, 0), s[4]), 'smooth'))
    wave(c, 'hips_pos', (0, -3.0, -.2), (.35, .95, .35), 2, -.19)
    wave(c, 'hips', (-18, body[0] * .3, 0), (2, 9, 3), 1, .25)
    wave(c, 'torso', (-17, body[0] * .3, 0), (0, -4, -2), 1, .22)
    wave(c, 'chest', (-17, body[0] * .4, 0), (0, -6, -2.5), 1, .20)
    c.set(0, **(free or dict(arm_l=(-50, 8, -18), forearm_l=(18, 0, 0))))
    c.ev([0, 'fx:core/step_dust@root'], [5, 'fx:core/step_dust@root'])
    return c.wire(eye_l)


RUN_L = [(0, (-9.6, -8.0, -11), (-14, -15, -4), 50), (5, (-9.2, -7.2, -11.4), (-14, -14.5, -4), 50), (10, (-9.6, -8.0, -11), (-14, -15, -4), 50)]


def sword_run():
    """抜き身で駆ける。右手一本、刃は後ろへ低く流す"""
    return _run('sword_run', ((8.8, 12.4, 1.0), (.34, -.16, .93), (9.2, -8.2, -11.6), (.80, -.30, .30), (15, -18, -3)), (-16,), 0, eye_l=RUN_L)


def sword_run_osame():
    """納めたまま駆ける。左手で鞘を押さえ、右手は柄に掛けておく"""
    return _run('sword_run_osame', SAYA_S, (26,), 0, SAYA_L, FP_OUT_L)


# ---------------------------------------------------------------- その場: 袈裟 → 逆袈裟 → 回り胴 → 唐竹
def sword_1():
    return cut('sword_1', 5, 18, ('RU', B(-62, 6, -8, 3.2, -1.4)), ('C', B(20, -22, 4, 5.0, 3.0)), ('LD', B(82, -28, 10, 5.6, 3.6)), KAMAE, ('R', 'R2'), cam=(-1.6, 2.2, -2.0), ev=[[4.6, 'fx:core/step_dust@root']])


def sword_2():
    return cut('sword_2', 5, 18, ('LD', B(92, -30, 12, 6.2, 2.2)), ('C', B(18, -14, 2, 4.4, 4.0)), ('RU', B(-48, 8, -10, 2.8, 4.0)), KAMAE, ('R2', 'L2'), prev='sword_1', cam=(1.8, -2.4, 2.0))


def sword_3():
    """右へ巻いた体を左へ一回り解き、低く胴を薙ぐ"""
    return cut('sword_3', 5, 20, ('R', B(-74, -10, 0, 5.4, 2.0)), ('C', B(16, -20, 4, 6.4, 3.0)), ('L', B(88, -20, 8, 6.0, 3.2)), KAMAE, ('L2', 'R2'), prev='sword_2', run=2.6, follow=1.9,
               turns=dict(spin=[(0, -20), (5.0, 352, 'inout_sine'), (7.0, 360, 'out_quad')]), off=[(6, 1), (7.4, 0), (13, 0), (17, 1)], cam=(-.6, 3.2, -2.6), ev=[[2.2, 'fx:core/step_dust@root']])


def sword_4():
    """締め: 跳び上がり、頭上から地まで斬り下ろす"""
    return cut('sword_4', 8, 32, ('UP', B(-6, 26, 0, -5.4, 1.0)), ('CD', B(4, -34, 0, 6.0, 5.4)), ('DN', B(2, -52, 0, 7.4, 6.0)), KAMAE, prev='sword_3', run=2.3, follow=1.2, over=.04, hold=8, sink=6, push=-2.2, cam=(-5.0, 0, 0), osc=.5,
               legs=[(0, dict(foot_r=(2.8, 0, -7.6, 0, 6), foot_l=(-3.2, 0, 5.6, -34, 30), footw_r=(1,), footw_l=(1,), **AIRLEG, knee_r=(16,), knee_l=(16,))), (2.4, dict(footw_r=(1,), footw_l=(1,))), (4.4, dict(footw_r=(0,), footw_l=(0,)), 'inout_sine'), (6.0, dict(footw_r=(0,), footw_l=(0,), leg_r=(30, 0, 8), shin_r=(-84, 0, 0), leg_l=(6, 0, -8), shin_l=(-86, 0, 0))),
                     (7.6, dict(footw_r=(1,), footw_l=(1,), foot_r=(3.4, 0, -9.0, 0, 10), foot_l=(-3.8, 0, 5.6, -46, 28)), 'in_quad'), (23, dict(foot_r=(3.4, 0, -9.0, 0, 10), foot_l=(-3.8, 0, 5.6, -46, 28))), (31.5, FEET['R'], 'inout_sine')],
               eye_l=None, ev=[[1.6, 'fx:core/step_dust@root'], [8, 'fx:core/land_dust@root']])


# ---------------------------------------------------------------- 前へ: 突き → 抜き胴 → 返し → 諸手突き
def sword_f1():
    return cut('sword_f1', 5, 18, ('TW', B(-56, -6, 0, 5.0, -1.2)), ('T', B(30, -22, 0, 5.4, 6.0)), (((.6, 18.8, -14.6), (-.02, .05, -1), (3.0, -6.6, -18), (-.12, .11, -.98), (12, -17, -6)), B(38, -26, 0, 5.8, 7.0)), KAMAE, ('R', 'R3'), run=1.9, follow=1.4, cam=(-1.0, 1.4, 0), push=-3.0, ev=[[4.4, 'fx:core/step_dust@root']])


def sword_f2():
    """引き抜いた刃をそのまま脇へ回し、踏み込んで胴を抜く"""
    return cut('sword_f2', 5, 18, ('R', B(-72, -12, -4, 5.6, 2.4)), ('CD', B(18, -20, 6, 6.2, 5.0)), ('L', B(90, -18, 12, 5.8, 5.6)), KAMAE, ('R3', 'L3'), prev='sword_f1', cam=(-.4, 3.0, -2.4))


def sword_f3():
    return cut('sword_f3', 5, 19, ('LU', B(86, 4, 10, 4.0, 3.0)), ('C', B(12, -20, -4, 5.4, 5.0)), ('RD', B(-60, -26, -12, 6.0, 5.0)), KAMAE, ('L3', 'R3'), prev='sword_f2', cam=(-1.0, -3.0, 2.4))


def sword_f4():
    """締め: 顔の横に寝かせた刃ごと跳び込み、体ごと突き抜く"""
    return cut('sword_f4', 8, 32, ('TWh', B(-78, -4, -4, 6.8, -2.6)), ('T', B(44, -30, 0, 6.6, 9.0)), (((.4, 18.0, -15.4), (0, .02, -1), (2.8, -6.6, -19), (-.11, .10, -.99), (12, -17, -7)), B(52, -34, 0, 7.0, 10.2)), KAMAE, ('R3', 'WL', dict(foot_r=(2.6, 0, -13.4, 0, 4), foot_l=(-3.2, 0, 6.6, -52, 20))), prev='sword_f3',
               run=1.9, follow=1.3, over=.03, hold=8, sink=3, push=-5, cam=(-2.0, 1.6, 0), osc=.6, ev=[[7.4, 'fx:core/land_dust@root']])


# ---------------------------------------------------------------- 後ろへ: 引き面 → 脛払い → 逆風 → 大車
def sword_b1():
    return cut('sword_b1', 5, 18, ('BACKU', B(-10, 16, 0, 1.6, -1.0)), ('C', B(4, -18, 0, 4.2, -2.4)), ('CD', B(8, -30, 0, 5.4, -2.8)), KAMAE, ('R', dict(foot_r=(2.8, 0, -3.0, 0, 6), foot_l=(-3.4, 0, 8.6, -20, 36))), push=1.2, cam=(-2.6, 0, 0))


def sword_b2():
    """沈んで脛を払う"""
    low = ((2.0, 9.4, -11.0), (-.10, -.20, -.97), (2.2, -9.4, -15.0), (-.10, -.26, -.96), (12, -20, -4))
    return cut('sword_b2', 5, 18, ('L', B(88, -34, 8, 8.4, 0)), (low, B(16, -40, 0, 9.4, 1.6)), ('RD', B(-54, -36, -8, 8.8, 1.8)), KAMAE, ('R', 'WR', 'WL'), prev='sword_b1', cam=(-1.4, -2.8, 2.0), sink=4)


def sword_b3():
    """低い脇構えから天へ。相手を浮かせる"""
    return cut('sword_b3', 5, 19, ('RD', B(-72, -32, -10, 7.6, 1.0)), ('C', B(8, -8, 0, 3.0, 3.6)), ('LU', B(44, 18, 10, 1.0, 3.0)), KAMAE, ('WL', 'L2'), prev='sword_b2', cam=(3.2, 1.2, -1.4))


def sword_b4():
    """締め: 一歩退いて溜め、大きく一文字"""
    return cut('sword_b4', 8, 32, ('RUb', B(-92, -4, -8, 6.6, -3.4)), ('C', B(18, -20, 4, 7.4, 4.6)), ('L', B(104, -22, 12, 7.0, 5.0)), KAMAE, ('L2', dict(foot_l=(-3.2, 0, -5.0, 0, 6), foot_r=(3.8, 0, 8.6, -12, 44)), 'WR'), prev='sword_b3', run=2.0, follow=1.7, hold=7, off=[(8.4, 1), (10, 0), (22, 0), (28, 1)],
               cam=(-1.4, 4.2, -3.4), sink=3, osc=.7, ev=[[7.4, 'fx:core/land_dust@root']])


# ---------------------------------------------------------------- 空中・走り込み・打ち上げ・居合
AIR = [(0, dict(footw_r=(0,), footw_l=(0,), **AIRLEG)), (4, dict(leg_r=(8, 0, 10), shin_r=(-64, 0, 0), leg_l=(64, 0, -8), shin_l=(-84, 0, 0)), 'inout_sine'), (9, dict(leg_r=(-14, 0, 8), shin_r=(-44, 0, 0), leg_l=(50, 0, -10), shin_l=(-90, 0, 0)), 'inout_sine'), (16, dict(leg_r=(16, 0, 6), shin_r=(-40, 0, 0), leg_l=(34, 0, -6), shin_l=(-58, 0, 0)), 'inout_sine')]
AIR2 = [(0, dict(footw_r=(0,), footw_l=(0,), **AIRLEG)), (4, dict(leg_l=(4, 0, -10), shin_l=(-70, 0, 0), leg_r=(66, 0, 8), shin_r=(-88, 0, 0)), 'inout_sine'), (9, dict(leg_l=(-16, 0, -10), shin_l=(-46, 0, 0), leg_r=(52, 0, 10), shin_r=(-92, 0, 0)), 'inout_sine'), (16, dict(leg_l=(16, 0, -6), shin_l=(-40, 0, 0), leg_r=(34, 0, 6), shin_r=(-58, 0, 0)), 'inout_sine')]
AIR_E = (KAMAE_S, B(8, -10, 0, 0, 0))


def sword_air1():
    return cut('sword_air1', 4, 16, ('RU', B(-70, 8, -16, 0, 0)), ('C', B(18, -20, -10, 0, 1.4)), ('L', B(92, -20, -2, 0, 1.6)), AIR_E, legs=AIR, air=True, cam=(-1.0, 2.6, -3.0))


def sword_air2():
    return cut('sword_air2', 4, 16, ('LD', B(96, -26, 6, 0, 0)), ('CU', B(10, -4, 10, 0, 1.4)), ('RU', B(-60, 14, 16, 0, 1.0)), AIR_E, prev='sword_air1', legs=AIR2, air=True, cam=(1.6, -2.6, 3.0), turns=dict(spin=[(0, 0), (1.6, 0), (4.4, -360, 'inout_sine'), (5, -360)]), run=2.4)


def sword_slam():
    """前へ一回り宙を返り、刃を落とす"""
    return cut('sword_slam', 5, 24, ('UP', B(-6, 20, 0, -2.0, 0)), ('CD', B(4, -40, 0, 0, 2.0)), ('DN', B(2, -50, 0, 2.0, 2.4)), AIR_E, prev='sword_air2', run=2.2, follow=1.2, over=.03, hold=6, air=True, cam=(-6.0, 0, 0), push=-2.4,
               turns=dict(flip=[(0, 0), (1.0, 0), (4.6, 360, 'inout_sine'), (5, 360)]),
               legs=[(0, dict(footw_r=(0,), footw_l=(0,), **AIRLEG)), (2.6, dict(leg_r=(84, 0, 6), shin_r=(-112, 0, 0), leg_l=(92, 0, -6), shin_l=(-118, 0, 0)), 'inout_sine'), (5, dict(leg_r=(-6, 0, 8), shin_r=(-54, 0, 0), leg_l=(66, 0, -8), shin_l=(-70, 0, 0)), 'smooth'), (14, dict(leg_r=(-10, 0, 8), shin_r=(-60, 0, 0), leg_l=(60, 0, -8), shin_l=(-74, 0, 0))), (24, dict(leg_r=(10, 0, 6), shin_r=(-40, 0, 0), leg_l=(30, 0, -6), shin_l=(-50, 0, 0)), 'inout_sine')])


SLIDE = dict(foot_r=(3.4, 0, -9.6, 8, 8), foot_l=(-4.2, 0, 6.8, -30, 40))


def sword_dash():
    """走り込み: 低く沈んだまま胴を抜き、斬った先で滑って止まる"""
    return cut('sword_dash', 5, 26, ('RD', B(-70, -34, -6, 6.4, 1.0)), ('CD', B(20, -34, 6, 8.0, 5.0)), ('L', B(96, -26, 14, 8.2, 5.6)), KAMAE, ('R2', SLIDE), run=2.1, follow=2.0, hold=5, off=[(5.4, 1), (7, 0), (17, 0), (23, 1)], cam=(-.6, 3.6, -4.6), sink=5, push=-3, osc=.6, fade=(2, 4),
               ev=[[4.4, 'fx:core/step_dust@root'], [7, 'fx:core/step_dust@root'], [9.4, 'fx:core/step_dust@root']])


def sword_age():
    """打ち上げ: 地をかすめて天へ。体ごと伸び上がる"""
    return cut('sword_age', 5, 24, ('RD', B(-78, -36, -8, 8.4, -.6)), ('CU', B(12, 2, 0, .4, 4.0)), ('RISE', B(34, 26, 4, -2.6, 3.4)), KAMAE, ('R', dict(foot_r=(2.6, 0, -6.2, -34, 6), foot_l=(-3.2, 0, 3.0, -48, 24))), run=2.2, follow=1.8, hold=2, cam=(5.0, 0, -1.6), sink=-3, ev=[[4.4, 'fx:core/step_dust@root']])


FREE_SAYA = dict(aim_l=(-.42, -.62, .40), forearm_l=(70, 0, 0), elbow_l=(20,))


def sword_iai():
    """抜き打ち: 鞘を引きながら抜き、左から右へ一閃。抜いた刃がそのまま右上へ抜ける"""
    out = ((4.6, 18.6, -11.4), (.10, .10, -.99), (4.4, -4.6, -15.6), (.12, .14, -.98), (13, -16, -4))
    end = ((10.4, 21.0, -2.4), (.86, .26, .22), (12.6, .6, -11.4), (.90, .36, -.02), (18, -12, -3))
    return cut('sword_iai', 5, 22, (SAYA_S, B(52, -30, 6, 6.2, 1.0)), (out, B(-10, -20, 0, 6.0, 4.8)), (end, B(-62, -14, -10, 5.4, 5.2)), KAMAE, ('R2', 'R3'), s0=SAYA_S, body0=KAMAE[1], run=1.9, follow=1.8, hold=2, free=FREE_SAYA, off=[(0, 0), (13, 0), (19, 1)],
               cam=(.4, -3.8, 3.4), push=-2.4, fade=(1, 4), eye_l=None, ev=[[3.2, 'sound:sword.draw'], [4.4, 'fx:core/step_dust@root']])


def sword_tame_hold():
    """溜め: 鞘に納めたまま深く沈む。震えるほど張りつめる"""
    s = ((-2.4, 13.4, -7.0), (-.34, -.16, .93), (-4.2, -10.8, -13.0), (-.66, -.20, .56), (6, -20, -5))
    return pose_loop('sword_tame_hold', 20, (s, B(56, -34, 8, 7.0, .4)), feet='R2', off=0, free=SAYA_L, look=(-2, 0, 0), fade=(4, 2), sway=.45, eye_l=FP_OUT_L)


def sword_tame():
    """溜め居合: 大きく踏み込み、一文字に抜き払う。残心は長い"""
    out = ((5.2, 18.0, -11.4), (.06, .02, -1), (4.6, -5.0, -15.8), (.08, .08, -.99), (13, -16, -4))
    end = ((10.8, 18.4, 1.6), (.70, .06, .71), (13.0, -2.4, -9.4), (.88, .16, .34), (18, -14, -2))
    return cut('sword_tame', 5, 36, (((-2.4, 13.4, -7.0), (-.34, -.16, .93), (-4.2, -10.8, -13.0), (-.66, -.20, .56), (6, -20, -5)), B(62, -36, 8, 7.4, .6)), (out, B(-14, -24, 0, 7.4, 7.0)), (end, B(-84, -20, -10, 6.8, 7.6)), KAMAE, ('R2', dict(foot_r=(2.8, 0, -12.6, 0, 4), foot_l=(-3.4, 0, 6.2, -48, 24))), s0=SAYA_S, run=1.8, follow=1.9, hold=10,
               free=FREE_SAYA, off=[(0, 0), (24, 0), (32, 1)], cam=(.6, -5.0, 4.4), push=-4, sink=3, osc=.6, fade=(1, 5), ev=[[3.2, 'sound:sword.draw'], [4.2, 'fx:core/land_dust@root']])


def sword_noutou():
    """見得: 刃を払い、くるりと返して鞘に納める"""
    c = Ken('sword_noutou', 38, fade=(5, 5))
    K = st(KAMAE_S)
    side = st(((9.4, 16.4, -5.6), (.72, .04, -.69), (11.0, -5.0, -13.0), (.62, .10, -.78), (17, -16, -3)))
    down = st(((9.8, 12.4, -4.2), (.56, -.62, -.55), (11.6, -8.0, -12.4), (.66, -.50, -.56), (17, -18, -3)))
    turn = st(((2.6, 17.4, -10.6), (-.10, .90, -.42), (2.6, -5.8, -15.4), (-.20, .94, -.28), (12, -17, -4)))
    koi = st(((-1.4, 17.6, -11.4), (-.52, .30, .80), (-1.6, -5.8, -15.0), (-.90, .30, .32), (9, -17, -5)))
    slot = st(((.6, 15.8, -13.4), (-.32, -.06, .95), (-.6, -8.4, -16.4), (-.70, -.06, .62), (9, -18, -6)))
    S_ = st(SAYA_S)
    c.blade = [(0, K, 'linear'), (5, side, 'inout_sine'), (7.4, down, 'in_quad'), (10.5, down, 'linear'), (16, turn, 'inout_sine'), (20.5, koi, 'inout_sine'), (25, slot, 'inout_sine'), (31, (S_[0] + A(.4, .2, -.9), S_[1], S_[2] + A(.4, .3, -.6), S_[3], S_[4]), 'inout_sine'), (33, S_, 'in_quad'), (38, S_, 'linear')]
    for t, b in ((0, KAMAE[1]), (5, B(-16, -4, 0, 2.6, .4)), (7.8, B(-22, -10, -4, 3.4, .4)), (11, B(-18, -8, -3, 3.0, .4)), (17, B(8, -4, 0, 2.0, .4)), (22, B(24, -8, 0, 2.2, .6)), (31, B(28, -12, 0, 2.8, .6)), (33.4, B(30, -20, 0, 3.8, .8)), (38, SAYA[1])):
        c.set(t, 'inout_sine', **b)
    c.set(0, **FEET['R'], knee_r=(12,), knee_l=(12,), look=(-1, 0, 0), off=(1,), aim_l=(-.3, -.8, -.4), forearm_l=(60, 0, 0), elbow_l=(20,))
    c.set(3, off=(.0,))
    c.set(17, 'inout_sine', aim_l=(-.24, -.72, -.44), look=(-8, 12, 0))
    c.set(27, 'inout_sine', look=(-10, 14, 0))
    c.set(38, 'inout_sine', look=(-3, 0, 0), **SAYA_L)
    c.set(26, **FEET['R'])
    c.set(34, 'inout_sine', **FEET['R2'])
    from ..ken import lift
    lift(c)
    c.ev([5.6, 'sound:sword.swing'], [33, 'sound:sword.sheath'])
    c.view('l', [(0, (-9, -13, -7), (-12, -20, -1), 40), (18, (-9, -13, -7), (-12, -20, -1), 40), (23, (-6.2, -9.6, -13.5), (-11, -18, -4), 40, 'inout_sine'), (34, (-6.8, -11.2, -12.5), (-12, -19, -4), 40, 'inout_sine'), (38, (-9, -13, -7), (-12, -20, -1), 40)])
    return c.wire()


def sword_nuki():
    """手に取った時: 柄に手を掛け、鯉口を切る"""
    c = Ken('sword_nuki', 18, fade=(3, 5))
    S_ = st(SAYA_S)
    far = st(((3.6, 15.4, -7.4), (-.10, .10, -.99), (6.4, -10.6, -12.4), (-.40, .20, -.86), (13, -20, -4)))
    c.blade = [(0, far, 'linear'), (5, S_, 'inout_sine'), (9, (S_[0] + A(.2, .1, -.8), *S_[1:]), 'inout_sine'), (11, S_, 'in_quad'), (18, S_, 'linear')]
    for t, b in ((0, B(0, -8, 0, 2, .2)), (6, B(26, -14, 0, 3, .6)), (11, SAYA[1]), (18, SAYA[1])):
        c.set(t, 'inout_sine', **b)
    c.set(0, **FEET['R'], knee_r=(12,), knee_l=(12,), look=(-1, 0, 0), off=(0,), **SAYA_L)
    c.set(5, **FEET['R'])
    c.set(10, 'inout_sine', **FEET['R2'])
    from ..ken import lift
    lift(c)
    c.osc = (9.4, .7)
    c.ev([9, 'sound:sword.koiguchi'])
    return c.wire(FP_OUT_L)


ALL = [sword_kamae, sword_osame, sword_run, sword_run_osame, sword_1, sword_2, sword_3, sword_4, sword_f1, sword_f2, sword_f3, sword_f4, sword_b1, sword_b2, sword_b3, sword_b4, sword_air1, sword_air2, sword_slam, sword_dash, sword_age, sword_iai, sword_tame_hold, sword_tame, sword_noutou, sword_nuki]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    return out
