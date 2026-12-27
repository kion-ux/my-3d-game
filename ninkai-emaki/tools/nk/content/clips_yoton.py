"""熔遁だけの動き。"""
from .clips_katon import cast
from .poses import *


def funka_osu():
    """大噴火: 地に当てた両掌で、地の底の物を三度押し上げさせる。うねり(2・18・36)のたびに腰から沈み、大地に突き返されて肩が浮く。"""
    c = cast('funka_osu', 60, fade=(2, 5))
    G = dict(STAND, hips=(-34, 0, 0), hips_pos=(0, -7.4, 1.4), torso=(-22, 0, 0), chest=(-20, 0, 0), head=(44, 0, 0), arm_r=(70, 0, 0), forearm_r=(8, 0, 0), arm_l=(70, 0, 0), forearm_l=(8, 0, 0),
             foot_r=(4.0, 0, 5.6, -44, 22), foot_l=(-4.0, 0, -3.0, 0, 16), knee_r=36, knee_l=30, plantw_r=1, plantw_l=1, plant_r=(3.3, 1.9, -8.6), plant_l=(-3.3, 1.9, -8.6))
    c.key(0, G)
    for i, t in enumerate((2, 18, 36)):
        k = 1 + .25 * i
        c.key(t, G, hips_pos=(0, -7.9, 1.6), chest=(-25, 0, 0), head=(38, 0, 0), ease='in_quad')
        c.key(t + 3, G, hips=(-28, 0, 0), hips_pos=(0, -6.6 + .4 * k, 1.8), torso=(-16 + 3 * k, 0, 0), chest=(-12 + 4 * k, 0, 0), head=(50 + 3 * k, 0, 0), ease='out_cubic')
        c.key(t + 12, G, hips_pos=(0, -7.2, 1.5), chest=(-18, 0, 0), head=(50, 0, 0), ease='inout_sine')
        c.tremble(.9 * k, t + 1, t + 11, bones=('chest', 'head'))
    c.key(60, G, hips_pos=(0, -7.0, 1.4), chest=(-16, 0, 0), head=(46, 0, 0), ease='inout_sine')
    # 一人称: 掌は画面の下端で地を押さえ、うねりのたびに跳ね上がる。真ん中は育つ山に空ける
    for q, g in (('r', 1), ('l', -1)):
        k = [(0, (5.2 * g, -7.6, -11.6), (10 * g, -11.6, -5), 92)]
        for i, t in enumerate((2, 18, 36)):
            k += [(t, (5.2 * g, -8.4, -11.6), (10 * g, -12.4, -5), 92, 'in_quad'), (t + 3, ((5.8 + .4 * i) * g, -6.4 + .3 * i, -11.4), ((10.6 + .3 * i) * g, -10.6, -5), 88, 'out_cubic'), (t + 11, (5.4 * g, -7.7, -11.6), (10.2 * g, -11.8, -5), 92, 'inout_sine')]
        c.view(q, k + [(60, (5.6 * g, -8.4, -11.4), (10.4 * g, -12.6, -5), 90, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [2, -1.6, 0, 0, 'in_quad'], [5, 2.2, 0, 1.0, 'out_cubic'], [14, 0, 0, 0, 'inout_sine'], [18, -1.8, 0, 0, 'in_quad'], [21, 2.8, 0, -1.4, 'out_cubic'], [31, 0, 0, 0, 'inout_sine'], [36, -2.0, 0, 0, 'in_quad'], [39, 3.6, 0, 1.6, 'out_cubic'], [52, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, -4.5, -.6], [2, 0, -5.4, -.8, 'in_quad'], [5, 0, -3.4, -.4, 'out_cubic'], [14, 0, -4.6, -.6, 'inout_sine'], [18, 0, -5.5, -.8, 'in_quad'], [21, 0, -3.2, -.4, 'out_cubic'], [31, 0, -4.6, -.6, 'inout_sine'], [36, 0, -5.6, -.8, 'in_quad'], [39, 0, -2.8, -.3, 'out_cubic'], [52, 0, -4.4, -.6, 'inout_sine'], [60, 0, -3.6, -.5, 'inout_sine']])
    return c


def funka_tatsu():
    """大噴火: 掌を離して静かに立ち(0〜11)、灰のひとひらを仰ぐ。頂の開く13で爆風を正面から受け、袖を払って踏みとどまる(〜24)。そのまま火の幕を背負って見据える。"""
    c = cast('funka_tatsu', 96, fade=(4, 10))
    G = dict(STAND, hips=(-26, 0, 0), hips_pos=(0, -6.4, 1.4), torso=(-16, 0, 0), chest=(-14, 0, 0), head=(42, 0, 0), arm_r=(56, 0, 4), forearm_r=(14, 0, 0), arm_l=(56, 0, -4), forearm_l=(14, 0, 0), foot_r=(4.0, 0, 5.2, -36, 22), foot_l=(-4.0, 0, -3.0, 0, 16), knee_r=30, knee_l=24)
    F = dict(foot_r=(3.8, 0, 2.4, -8, 24), foot_l=(-3.6, 0, -2.2, 0, 12))
    S = dict(STAND, **F, hips=(0, -6, 0), hips_pos=(0, -1.0, 0), torso=(2, -2, 0), chest=(4, -4, 0), head=(20, 8, 0), arm_r=(6, 0, 10), forearm_r=(12, 0, 0), arm_l=(6, 0, -10), forearm_l=(12, 0, 0))
    c.key(0, G)
    c.key(9, S, ease='inout_cubic')
    c.key(12.4, S, head=(26, 8, 0), chest=(6, -4, 0), ease='inout_sine')
    # 爆風
    W = dict(STAND, foot_r=(4.6, 0, 4.6, -20, 28), foot_l=(-4.2, 0, -3.4, 2, 10), hips=(-14, -16, 0), hips_pos=(0, -4.2, 1.2), torso=(-10, -6, 0), chest=(-10, -8, 0), head=(26, 26, 0), arm_r=(18, 0, 44), forearm_r=(26, 0, 0), arm_l=(96, 0, -6), forearm_l=(74, 0, 0))
    c.key(15, W, ease='out_cubic')
    c.key(24, W, hips_pos=(0, -3.8, 1.0), arm_l=(90, 0, -8), forearm_l=(68, 0, 0), ease='inout_sine')
    c.tremble(.8, 14, 34, bones=('chest', 'head'))
    E = dict(STAND, **F, hips=(0, -8, 0), hips_pos=(0, -.9, 0), torso=(1, -2, 0), chest=(3, -5, 0), head=(16, 10, 0), arm_r=(-5, 0, 16), forearm_r=(16, 0, 0), arm_l=(-4, 0, -14), forearm_l=(14, 0, 0))
    c.key(44, E, ease='inout_cubic')
    c.key(70, E, hips_pos=(0, -1.2, 0), chest=(1, -5, 0), ease='inout_sine')
    c.key(96, E, ease='inout_sine')
    OFF = {1: ((12, -17, -9), (15, -20, -4)), -1: ((-12, -17, -9), (-15, -20, -4))}
    c.view('r', [(0, (5.6, -8.4, -11.4), (10.4, -12.6, -5), 90), (9, *OFF[1], 80, 'inout_cubic'), (12.4, *OFF[1], 80), (15, (12.6, -8.6, -10.5), (15.5, -15, -4), 60, 'out_cubic'), (26, (12.6, -9.6, -10.5), (15.5, -16, -4), 60, 'inout_sine'), (42, *OFF[1], 80, 'inout_sine')])
    c.view('l', [(0, (-5.6, -8.4, -11.4), (-10.4, -12.6, -5), 90), (9, *OFF[-1], 80, 'inout_cubic'), (12.4, *OFF[-1], 80), (15, (-6.8, -5.4, -11), (-13, -9.4, -5), 24, 'out_cubic'), (26, (-7.6, -6.4, -11), (-13.4, -10.2, -5), 24, 'inout_sine'), (42, *OFF[-1], 80, 'inout_sine')])
    return c


# 印を結び終えた胸の前の手
SEAL = dict(reach_r=(.9, 19.5, -7.4), reach_l=(-.9, 19.5, -7.4), reachw_r=1, reachw_l=1, elbow_r=0, elbow_l=0)
SEAL_FP = {1: ((1.6, -3.6, -10.8), (8.0, -10, -4.4), 10), -1: ((-1.6, -3.6, -10.8), (-8.0, -10, -4.4), 10)}


def jutsu_yougandan():
    """熔岩弾: 腹を押さえて煮えるのを待ち、ぺっ(4)・身をひねって ぺっ(11)。両手を膝について大きくのけぞり(17)、どろり(20)。肩で息をして、手の甲で口を拭う(33〜37)。"""
    c = cast('jutsu_yougandan', 48, fade=(1, 6))
    B = dict(STAND, foot_r=(3.8, 0, 2.6, 0, 28), foot_l=(-3.4, 0, -2.6, 0, 8), knee_r=14, knee_l=12, reachw_r=1, reachw_l=1)
    c.key(0, B, SEAL, hips_pos=(0, -1.2, 0), chest=(2, 0, 0), head=(2, 0, 0), foot_r=(2.6, 0, 1.4, 0, 16), foot_l=(-2.6, 0, -1.4, 0, 8))
    # 頬をふくらませて反る。手は煮える腹へ
    c.key(2.6, B, hips=(4, 0, 0), hips_pos=(0, -1.5, 1.5), torso=(8, 0, 0), chest=(15, 0, 0), head=(6, 0, 0), reach_r=(3.0, 14.6, -4.4), reach_l=(-3.2, 13.2, -4.4), elbow_r=26, elbow_l=26, ease='out_cubic')
    c.key(4, B, hips=(-8, 0, 0), hips_pos=(0, -3.0, -1.2), torso=(-12, 0, 0), chest=(-20, 0, 0), head=(30, 0, 0), reach_r=(3.6, 13.2, -5.4), reach_l=(-3.6, 12.2, -5.4), elbow_r=30, elbow_l=30, ease='in_quad')
    c.key(5.4, B, hips=(-9, 0, 0), hips_pos=(0, -3.3, -1.5), torso=(-13, 0, 0), chest=(-22, 0, 0), head=(36, 0, 0), reach_r=(3.8, 12.9, -5.6), reach_l=(-3.8, 11.9, -5.6), elbow_r=32, elbow_l=32, ease='out_cubic')
    # 右へひねって溜め、左へ吐く
    c.key(9.2, B, hips=(3, -12, 0), hips_pos=(.6, -2.0, 1.4), torso=(6, -8, 0), chest=(14, -14, 3), head=(6, 26, 0), reach_r=(4.6, 13.6, -2.6), reach_l=(-3.0, 13.6, -4.8), elbow_r=34, elbow_l=26, ease='inout_sine')
    c.key(11, B, hips=(-9, 10, 0), hips_pos=(-.4, -3.4, -1.4), torso=(-12, 6, 0), chest=(-20, 12, -3), head=(32, -22, 0), reach_r=(3.4, 12.8, -5.6), reach_l=(-5.0, 11.8, -4.2), elbow_r=30, elbow_l=34, ease='in_quad')
    c.key(12.4, B, hips=(-10, 11, 0), hips_pos=(-.4, -3.7, -1.6), torso=(-13, 7, 0), chest=(-22, 13, -3), head=(36, -24, 0), reach_r=(3.6, 12.4, -5.8), reach_l=(-5.2, 11.4, -4.4), elbow_r=32, elbow_l=36, ease='out_cubic')
    # 大きくのけぞる。胸の底から汲み上げる
    K = dict(B, foot_r=(4.4, 0, 3.0, 0, 34), foot_l=(-4.2, 0, -3.6, 0, 14))
    c.key(17.4, K, hips=(8, 0, 0), hips_pos=(0, -3.4, 2.6), torso=(13, 0, 0), chest=(24, 0, 0), head=(16, 0, 0), reach_r=(8.6, 15.0, .6), reach_l=(-8.6, 15.0, .6), elbow_r=40, elbow_l=40, ease='inout_sine')
    c.key(18.4, K, hips=(9, 0, 0), hips_pos=(0, -3.8, 2.8), torso=(14, 0, 0), chest=(26, 0, 0), head=(18, 0, 0), reach_r=(8.8, 14.8, .8), reach_l=(-8.8, 14.8, .8), elbow_r=42, elbow_l=42, ease='out_sine')
    # 膝に手を突いて、体ごと吐き落とす
    F = dict(K, foot_r=(4.4, 0, 3.0, -10, 34), foot_l=(-4.2, 0, -4.6, 0, 14), reach_r=(5.0, 9.4, -5.8), reach_l=(-5.0, 9.6, -7.2), elbow_r=26, elbow_l=26)
    c.key(20, F, hips=(-20, 0, 0), hips_pos=(0, -5.8, -1.6), torso=(-18, 0, 0), chest=(-26, 0, 0), head=(48, 0, 0), ease='in_quad')
    c.key(22, F, hips=(-22, 0, 0), hips_pos=(0, -6.4, -1.8), torso=(-20, 0, 0), chest=(-28, 0, 0), head=(50, 0, 0), ease='out_cubic')
    # 肩で息
    c.key(26, F, hips=(-18, 0, 0), hips_pos=(0, -5.4, -1.0), torso=(-14, 0, 0), chest=(-16, 0, 0), head=(34, 0, 0), ease='inout_sine')
    c.key(30, F, hips=(-19, 0, 0), hips_pos=(0, -5.9, -1.1), torso=(-16, 0, 0), chest=(-20, 0, 0), head=(34, 0, 0), ease='inout_sine')
    # 起き上がりながら、右の手の甲でぐいと拭う
    W = dict(B, foot_r=(4.4, 0, 3.0, 0, 34), foot_l=(-4.2, 0, -4.6, 0, 14), reach_l=(-6.2, 13.0, -2.6), elbow_l=24)
    c.key(33.4, W, hips=(-8, -4, 0), hips_pos=(0, -3.2, -.4), torso=(-6, -4, 0), chest=(-6, -8, 0), head=(10, -6, 0), reach_r=(-2.6, 24.6, -7.0), elbow_r=54, ease='inout_quad')
    c.key(36.6, W, hips=(-4, -10, 0), hips_pos=(0, -2.4, 0), torso=(-3, -8, 0), chest=(-2, -16, 0), head=(6, 24, 0), reach_r=(6.4, 24.4, -6.2), elbow_r=46, ease='out_cubic')
    c.key(39, W, hips=(-4, -10, 0), hips_pos=(0, -2.3, 0), torso=(-3, -8, 0), chest=(-3, -16, 0), head=(6, 30, 0), reach_r=(8.0, 20.6, -4.6), elbow_r=36, ease='out_sine')
    c.key(48, STANCE, reach_r=(6.0, 14.0, -3.0), reach_l=(-6.2, 14.0, -4.6), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.lag(head=.3, arm_r=.3, arm_l=.3)
    c.tremble(.5, 15, 19, bones=('chest', 'head'))
    # 一人称: 手は下の隅で腹と膝を押さえる。玉の道は空けておく
    for q, g in (('r', 1), ('l', -1)):
        k = [(0, *SEAL_FP[g]), (2.6, (4.6 * g, -8.6, -10.6), (11.0 * g, -13.6, -4.4), 60, 'out_cubic'), (4, (4.2 * g, -9.6, -10.8), (10.8 * g, -14.4, -4.4), 64, 'in_quad'), (9.2, (5.2 * g, -8.8, -10.4), (11.6 * g, -13.8, -4.2), 60, 'inout_sine'),
             (11, (4.6 * g, -9.8, -10.8), (11.2 * g, -14.6, -4.4), 64, 'in_quad'), (17.4, (10.4 * g, -7.4, -9.0), (14.8 * g, -12.6, -3.4), 50, 'inout_sine'), (20, (6.0 * g, -9.4, -11.6), (12.0 * g, -14.6, -5.0), 84, 'in_quad'), (22, (6.2 * g, -9.9, -11.6), (12.2 * g, -15, -5.0), 86, 'out_cubic'), (29.6, (6.2 * g, -9.4, -11.4), (12.2 * g, -14.6, -5.0), 86, 'inout_sine')]
        if g > 0:
            k += [(33.4, (-2.6, -6.6, -9.0), (8.8, -8.8, -5.4), 96, 'inout_quad'), (36.6, (7.4, -5.6, -9.4), (14.6, -9.6, -4.0), 84, 'out_cubic'), (44, *FP_OFF_R, 'inout_sine')]
        else:
            k += [(35, *FP_OFF_L, 'inout_sine')]
        c.view(q, k)
    c.cam(rot=[[0, 0, 0, 0], [2.6, 1.6, 0, 0, 'out_cubic'], [4, -1.8, 0, 0, 'in_quad'], [6.5, .2, 0, 0, 'out_sine'], [9.2, 1.4, -.6, -.8, 'inout_sine'], [11, -1.8, .5, .8, 'in_quad'], [13.5, .2, 0, 0, 'out_sine'], [18, 2.8, 0, 0, 'inout_sine'], [20, -3.0, 0, 0, 'in_quad'], [24, -.6, 0, 0, 'out_sine'], [30, -1.0, 0, 0, 'inout_sine'], [36, 0, .8, .6, 'inout_sine'], [44, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, 0, 0], [2.6, 0, .2, .7, 'out_cubic'], [4, 0, -.5, -1.0, 'in_quad'], [9.2, 0, .1, .6, 'inout_sine'], [11, 0, -.5, -1.0, 'in_quad'], [18, 0, -.3, 1.4, 'inout_sine'], [20, 0, -1.6, -1.6, 'in_quad'], [30, 0, -1.4, -.8, 'inout_sine'], [40, 0, 0, 0, 'inout_sine']])
    return c


def jutsu_jigokugama():
    """地獄釜: 腰を落として釜の耳を掴み(4)、満身の力で引き揚げる(8〜17)。鬼の手に合わせて右・左・右と掴み寄せ(33・38・43)、
    頭上から大蓋を叩き閉め(56)、跳ねる蓋を押さえ込む(〜82)。爆ぜて両腕ごと撥ね飛ばされ(84)、袖で顔を庇って踏みとどまる。"""
    c = cast('jutsu_jigokugama', 112, fade=(1, 8))
    W = dict(STAND, foot_r=(5.2, 0, 1.6, 0, 34), foot_l=(-5.2, 0, -1.6, 0, 34), knee_r=26, knee_l=26, reachw_r=1, reachw_l=1)
    c.key(0, W, SEAL, hips_pos=(0, -1.4, 0), chest=(2, 0, 0), head=(2, 0, 0), foot_r=(3.0, 0, 1.4, 0, 18), foot_l=(-3.0, 0, -1.4, 0, 14), knee_r=12, knee_l=12)
    # 掴む
    D = dict(W, hips=(-22, 0, 0), torso=(-18, 0, 0), chest=(-14, 0, 0), head=(38, 0, 0), reach_r=(6.4, 7.4, -7.4), reach_l=(-6.4, 7.4, -7.4), elbow_r=30, elbow_l=30)
    c.key(4, D, hips_pos=(0, -7.0, 1.6), ease='inout_quad')
    c.key(8, D, hips_pos=(0, -7.6, 2.0), chest=(-18, 0, 0), head=(42, 0, 0), ease='inout_sine')
    # 引き揚げる。重い物は、腰から先に上がる
    c.key(12, D, hips=(-12, 0, 0), hips_pos=(0, -5.4, 2.6), torso=(-8, 0, 0), chest=(-6, 0, 0), head=(26, 0, 0), reach_r=(6.8, 10.6, -7.6), reach_l=(-6.8, 10.6, -7.6), elbow_r=38, elbow_l=38, ease='in_quad')
    c.key(17, W, hips=(8, 0, 0), hips_pos=(0, -2.6, 2.4), torso=(8, 0, 0), chest=(14, 0, 0), head=(4, 0, 0), reach_r=(7.4, 19.0, -7.8), reach_l=(-7.4, 19.0, -7.8), elbow_r=44, elbow_l=44, ease='out_cubic')
    c.key(21, W, hips=(4, 0, 0), hips_pos=(0, -3.0, 1.6), torso=(4, 0, 0), chest=(8, 0, 0), head=(4, 0, 0), reach_r=(7.6, 17.6, -7.4), reach_l=(-7.6, 17.6, -7.4), elbow_r=42, elbow_l=42, ease='inout_sine')
    # 掴み寄せる: 伸ばした腕を、鬼の手が掴むと同時に腰へ引く
    B = dict(W, foot_r=(5.0, 0, 3.4, 0, 36), foot_l=(-4.6, 0, -3.6, 0, 12))

    def nobasu(t, g, ease='out_cubic'):
        q, o = ('r', 'l') if g > 0 else ('l', 'r')
        c.key(t, B, hips=(-6, 12 * g, 0), hips_pos=(0, -3.4, -.8), torso=(-5, 8 * g, 0), chest=(-8, 16 * g, 0), head=(12, -30 * g, 0), ease=ease,
              **{f'reach_{q}': (3.6 * g, 21.6, -13.4), f'reach_{o}': (-7.6 * g, 13.6, -.4), f'elbow_{q}': 8, f'elbow_{o}': 40})

    def yoseru(t, g, ease='in_cubic'):
        q, o = ('r', 'l') if g > 0 else ('l', 'r')
        c.key(t, B, hips=(2, -14 * g, 0), hips_pos=(0, -4.2, 1.4), torso=(3, -9 * g, 0), chest=(4, -18 * g, 0), head=(4, 32 * g, 0), ease=ease,
              **{f'reach_{q}': (7.8 * g, 13.4, 1.2), f'reach_{o}': (-5.0 * g, 19.0, -9.4), f'elbow_{q}': 46, f'elbow_{o}': 18})
    nobasu(26, 1)
    nobasu(31, 1, 'inout_sine')
    yoseru(33.6, 1)
    nobasu(36, -1)
    yoseru(38.6, -1)
    nobasu(41, 1)
    yoseru(43.6, 1)
    # 大蓋。両手で頭の上から
    c.key(51, W, hips=(8, 0, 0), hips_pos=(0, -.9, 1.4), torso=(9, 0, 0), chest=(16, 0, 0), head=(8, 0, 0), reach_r=(6.0, 33.0, -2.6), reach_l=(-6.0, 33.0, -2.6), elbow_r=30, elbow_l=30, ease='inout_quad')
    c.key(53.4, W, hips=(10, 0, 0), hips_pos=(0, -.7, 1.7), torso=(11, 0, 0), chest=(19, 0, 0), head=(9, 0, 0), reach_r=(6.2, 33.6, -1.4), reach_l=(-6.2, 33.6, -1.4), elbow_r=32, elbow_l=32, ease='out_sine')
    P = dict(W, foot_r=(5.8, 0, 2.6, 0, 36), foot_l=(-5.8, 0, -2.4, 0, 34), knee_r=30, knee_l=30, hips=(-18, 0, 0), torso=(-12, 0, 0), chest=(-12, 0, 0), head=(28, 0, 0), elbow_r=24, elbow_l=24)
    c.key(56, P, hips_pos=(0, -6.2, -1.2), reach_r=(5.0, 11.4, -10.0), reach_l=(-5.0, 11.4, -10.0), ease='in_cubic')
    c.key(58, P, hips_pos=(0, -6.8, -1.4), chest=(-15, 0, 0), reach_r=(5.0, 10.6, -10.0), reach_l=(-5.0, 10.6, -10.0), ease='out_cubic')
    # 押さえ込む。蓋が跳ねるたびに腕が浮き、体ごとのし掛かり直す
    for i, t in enumerate((63, 69, 74, 78, 81)):
        k = 1 + .32 * i
        if t < 78:
            c.key(t - 1, P, hips_pos=(0, -6.6, -1.4), chest=(-14, 0, 0), reach_r=(5.0, 10.8, -10.0), reach_l=(-5.0, 10.8, -10.0), ease='inout_sine')
        c.key(t + .8, P, hips_pos=(0, -5.8 + .5 * k, -1.0 + .3 * k), hips=(-16, 2 * k * (-1) ** i, 0), chest=(-10 + 3 * k, 0, 2 * k * (-1) ** i), head=(28 - 3 * k, 0, 0), reach_r=(5.2, 11.2 + 2.0 * k, -9.8), reach_l=(-5.2, 11.2 + 1.7 * k, -9.8), ease='out_cubic')
    c.tremble(.7, 9, 16, bones=('chest', 'head'))
    c.tremble(.9, 59, 72, bones=('chest', 'head'))
    c.tremble(1.6, 72, 83.4, bones=('chest', 'head'))
    c.key(83.2, P, hips_pos=(0, -6.0, -1.0), chest=(-12, 0, 0), head=(26, 0, 0), reach_r=(5.0, 12.6, -10.0), reach_l=(-5.0, 12.6, -10.0), ease='in_quad')
    # 撥ね飛ばされる
    H = dict(W, foot_r=(5.4, 0, 5.4, 6, 34), foot_l=(-4.4, 0, -3.0, -14, 14), knee_r=20, knee_l=14)
    c.key(85.4, H, hips=(12, -8, 0), hips_pos=(0, -2.8, 3.4), torso=(14, -4, 0), chest=(22, -8, 0), head=(-6, 8, 0), reach_r=(12.6, 29.0, -1.0), reach_l=(-12.0, 30.4, -2.4), elbow_r=16, elbow_l=16, ease='out_cubic')
    # 袖で顔を庇い、腰を落として堪える
    G = dict(W, foot_r=(5.6, 0, 7.0, 0, 36), foot_l=(-4.6, 0, -2.4, 0, 14), knee_r=26, knee_l=20)
    c.key(90, G, hips=(-14, -20, 0), hips_pos=(0, -6.2, 1.4), torso=(-10, -6, 0), chest=(-10, -8, 0), head=(22, 26, 0), reach_r=(9.6, 10.6, 2.0), reach_l=(-1.6, 25.6, -9.0), elbow_r=40, elbow_l=52, ease='inout_quad')
    c.key(98, G, hips=(-13, -20, 0), hips_pos=(0, -5.8, 1.2), torso=(-9, -6, 0), chest=(-8, -8, 0), head=(20, 26, 0), reach_r=(9.6, 10.8, 1.8), reach_l=(-2.0, 24.8, -9.0), elbow_r=40, elbow_l=50, ease='inout_sine')
    c.key(112, STANCE, reach_r=(6.0, 14.0, -3.0), reach_l=(-6.2, 14.0, -4.6), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.lag(head=.3)
    # 一人称: 下から引き揚げ、交互に掴み寄せ、頭上から閉めて押さえる
    for q, g in (('r', 1), ('l', -1)):
        def V_(x, y, z, tw, dx=6.0, dy=-5.2, dz=6.4):
            return (x * g, y, z), ((x + dx) * g, y + dy, z + dz), tw
        k = [(0, *SEAL_FP[g]), (4, *V_(6.4, -10.6, -11.4, 60), 'inout_quad'), (8, *V_(6.2, -11.0, -11.6, 60), 'inout_sine'), (12, *V_(6.4, -9.4, -11.8, 60), 'in_quad'), (17, *V_(6.8, -5.2, -12.4, 60), 'out_cubic'), (21, *V_(7.2, -6.6, -11.8, 60), 'inout_sine')]
        out, in_ = V_(4.4, -4.8, -14.4, 88), V_(9.6, -9.4, -8.6, 40)
        mid = V_(7.6, -8.2, -11.0, 60)
        if g > 0:
            k += [(26, *out, 'out_cubic'), (31, *out, 'inout_sine'), (33.6, *in_, 'in_cubic'), (36, *mid, 'inout_sine'), (38.6, *mid, 'inout_sine'), (41, *out, 'out_cubic'), (43.6, *in_, 'in_cubic')]
        else:
            k += [(26, *in_, 'out_cubic'), (33.6, *mid, 'inout_sine'), (36, *out, 'out_cubic'), (38.6, *in_, 'in_cubic'), (43.6, *mid, 'inout_sine')]
        k += [(51, *V_(8.6, 5.4, -11.8, 60, dy=-7.4), 'inout_quad'), (53.4, *V_(8.8, 6.0, -11.2, 60, dy=-7.4), 'out_sine'), (56, *V_(5.0, -7.2, -13.2, 88), 'in_cubic'), (58, *V_(5.0, -8.0, -13.2, 88), 'out_cubic')]
        for i, t in enumerate((63, 69, 74, 78, 81)):
            j = 1 + .32 * i
            if t < 78:
                k += [(t - 1, *V_(5.0, -7.8, -13.2, 88), 'inout_sine')]
            k += [(t + .8, *V_(5.2 + .2 * i, -7.6 + 1.3 * j, -13.0, 84), 'out_cubic')]
        k += [(83.2, *V_(5.2, -7.0, -13.2, 88), 'in_quad'), (85.4, *V_(13.4, 1.2, -9.0, 40), 'out_cubic')]
        k += [(90, *V_(12.0, -12.0, -8.0, 50), 'inout_quad')] if g > 0 else [(90, *V_(5.4, -5.0, -11.0, 20, dx=7.0, dy=-4.4), 'inout_quad'), (98, *V_(6.4, -6.4, -11.0, 20, dx=7.0, dy=-4.4), 'inout_sine')]
        c.view(q, k + [(110, *V_(12.0, -17.0, -9.0, 80, dx=3, dy=-3, dz=5), 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [4, -2.0, 0, 0, 'inout_quad'], [17, 2.4, 0, .6, 'out_cubic'], [24, 0, 0, 0, 'inout_sine'], [31, 0, 0, 0], [33.6, .6, 1.4, 1.2, 'in_cubic'], [38.6, .6, -1.4, -1.2, 'in_cubic'], [43.6, .6, 1.4, 1.2, 'in_cubic'], [52, 2.6, 0, 0, 'inout_quad'], [56, -2.6, 0, 0, 'in_cubic'], [62, -1.0, 0, 0, 'inout_sine'], [83, -1.0, 0, 0], [85.4, 3.0, 0, -1.6, 'out_cubic'], [98, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, 0, 0], [4, 0, -3.4, -.4, 'inout_quad'], [8, 0, -3.8, -.4, 'inout_sine'], [17, 0, -.8, .4, 'out_cubic'], [51, 0, .4, .4, 'inout_quad'], [56, 0, -3.0, -.8, 'in_cubic'], [83, 0, -2.6, -.6], [85.4, 0, -.6, 1.6, 'out_cubic'], [92, 0, -2.6, .8, 'inout_quad'], [110, 0, 0, 0, 'inout_sine']])
    return c


def clips():
    return {f.__name__: f() for f in (funka_osu, funka_tatsu, jutsu_yougandan, jutsu_jigokugama)}
