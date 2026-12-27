"""風遁・追加20術だけの動き（術ごとに一つずつ、使い回さない）"""
from ..anim import Clip
from .clips_kamae import BASE, END, cast, finish, fp, off

# ================================================================ 凪・一太刀

# 見えない鞘を左手で押さえ、見えない柄の上に右手を浮かせて立つ。力みがどこにも無い
NAGI = dict(BASE, hips=(-1, 8, 0), hips_pos=(0, -.9, .2), torso=(-2, 3, 0), chest=(-3, 5, 1), look=(-7, 0, 0), foot_r=(2.5, 0, -1.6, 0, 10), foot_l=(-2.6, 0, 1.4, 0, 26),
            aim_r=(-.52, -.74, -.66), forearm_r=(50, 0, 0), elbow_r=26, aim_l=(-.20, -.94, .06), forearm_l=(50, 0, 0), elbow_l=-14)
FP_NAGI_R, FP_NAGI_L = ((1.4, -8.4, -10.6), (8.6, -13.0, -4.2), 92), ((8.0, -9.4, -9.4), (11.6, -15, -2.8), 32)


def nagi_hold():
    """合掌を解き、手を腰へ。息をするたび、体だけがほんのわずかに沈む"""
    c = cast('nagi_hold', 56, 'loop', fade=(7, 1))
    c.key(0, NAGI)
    c.key(28, NAGI, hips_pos=(.1, -1.5, .3), chest=(-5, 6, 1), torso=(-3, 3, 0), look=(-10, 0, 0), aim_r=(-.52, -.78, -.62), forearm_r=(53, 0, 0), aim_l=(-.20, -.96, .08), ease='inout_sine')
    c.key(56, NAGI, ease='inout_sine')
    r, l = FP_NAGI_R, FP_NAGI_L
    fp(c, 'r', (0, *r), (28, (1.2, -8.9, -10.4), (8.4, -13.5, -4.0), 94, 'inout_sine'), (56, *r, 'inout_sine'))
    fp(c, 'l', (0, *l), (28, (8.0, -9.8, -9.2), (11.6, -15.4, -2.6), 32, 'inout_sine'), (56, *l, 'inout_sine'))
    return c


def nagi():
    """歩く(14〜35) → すれ違いざまの抜き打ち(36) → 納める(50) → 背で風を待つ(91) → 残心。
    歩みは 1tick に 2.2px。足は地に着いている間、体の下を同じ速さで後ろへ流れる。"""
    c = cast('nagi', 134, fade=(1, 6))
    v = 2.2
    c.key(0, NAGI)
    c.key(12, NAGI, hips_pos=(0, -1.6, .3), chest=(-6, 6, 1), look=(-9, 0, 0), ease='inout_sine')

    def step(t, r, l, sway, **k):
        c.key(t, dict(NAGI, look=(-4, 0, 0)), hips=(-3, 8 + 5 * sway, 2.2 * sway), hips_pos=(.8 * sway, -1.9, -.6), torso=(-4, 3 - 3 * sway, -1.6 * sway), chest=(-5, 5 - 4 * sway, -1.6 * sway),
              foot_r=r, foot_l=l, ease='linear', **k)
    # 右、左、右、左。つま先から静かに置く（足音を立てない歩き）
    step(14, (2.4, 0, -1.6, 0, 10), (-2.4, 0, 1.4, 0, 20), 0)
    step(16, (2.3, 1.3, -4.8, -14, 8), (-2.3, 0, 4.2, -6, 16), -.6)
    step(18, (2.2, 0, -6.6, 0, 8), (-2.2, .4, 6.8, -26, 14), -.2)
    step(21, (2.1, 0, -6.6 + 3 * v, 0, 8), (-2.0, 1.8, -.4, -18, 12), .8)
    step(24, (2.2, .4, 6.6, -26, 10), (-2.1, 0, -6.6, 0, 12), .2)
    step(27, (2.0, 1.8, -.4, -18, 10), (-2.1, 0, -6.6 + 3 * v, 0, 12), -.8)
    step(30, (2.2, 0, -6.6, 0, 8), (-2.2, .4, 6.6, -26, 14), -.2)
    step(32.5, (2.2, 0, -6.6 + 2.5 * v, 0, 8), (-2.1, 1.7, -1.4, -14, 14), .6)
    # 沈んで鯉口を切る
    c.key(34.6, BASE, hips=(-13, 26, 0), hips_pos=(-.4, -5.0, .4), torso=(-10, 12, 0), chest=(-11, 20, 5), look=(-2, 0, 0), foot_r=(3.4, 0, 3.4, -14, 8), foot_l=(-3.2, 0, -5.4, 0, 30),
          aim_r=(-.92, -.56, -.60), forearm_r=(46, 0, 0), elbow_r=40, aim_l=(-.30, -.94, .20), forearm_l=(56, 0, 0), elbow_l=-20, ease='inout_quad')
    # 抜き打ち。腕は低く真横へ、体は一本の線になって相手の脇を抜ける
    out = dict(BASE, hips=(-20, -22, -4), hips_pos=(.8, -6.6, -4.0), torso=(-10, -14, -4), chest=(-6, -26, -8), look=(-2, 0, 4), foot_r=(4.2, 0, -10.4, 0, 14), foot_l=(-4.4, 0, 9.0, -36, 40), knee_r=16, knee_l=4,
               aim_r=(.99, -.06, -.34), forearm_r=(2, 0, 0), elbow_r=30, arm_r_pos=(.5, .2, -.8), aim_l=(-.50, -.84, .60), forearm_l=(50, 0, 0), elbow_l=0)
    c.key(36, out, ease='out_expo')
    c.hold(36, 42, dict(aim_r=(.02, .03, .34), chest=(1, -5, 0), hips_pos=(0, .4, -.3)))
    # 体を起こしながら、目を落とさずに納める
    osame = dict(BASE, hips=(-4, 6, 0), hips_pos=(0, -2.4, -1.0), torso=(-4, 3, 0), chest=(-7, 6, 1), look=(-12, 0, 0), foot_r=(3.0, 0, -4.4, 0, 12), foot_l=(-2.8, 0, 3.0, 0, 26),
                 aim_r=(-.40, -.52, -.92), forearm_r=(38, 0, 0), elbow_r=44, arm_r_pos=(0, 0, 0), aim_l=(-.24, -.93, .02), forearm_l=(52, 0, 0), elbow_l=-14)
    c.key(47, osame, ease='inout_sine')
    c.key(49.4, osame, aim_r=(-.50, -.66, -.76), forearm_r=(48, 0, 0), ease='inout_sine')
    c.key(50.2, osame, aim_r=(-.54, -.78, -.62), forearm_r=(54, 0, 0), chest=(-10, 7, 1), hips_pos=(0, -3.0, -.9), look=(-14, 0, 0), ease='out_expo')
    # 何も起きない。背を向けたまま、右手だけがゆっくり柄を離れる
    tatsu = dict(BASE, hips=(-1, 4, 0), hips_pos=(0, -1.0, -.2), torso=(-1, 2, 0), chest=(-2, 3, 0), look=(-8, 0, 0), foot_r=(2.7, 0, -3.4, 0, 14), foot_l=(-2.6, 0, 1.0, 0, 24),
                 aim_r=(.16, -.98, -.14), forearm_r=(12, 0, 0), elbow_r=6, aim_l=(-.24, -.95, .10), forearm_l=(48, 0, 0), elbow_l=-14)
    c.key(60, osame, aim_r=(-.52, -.78, -.60), forearm_r=(52, 0, 0), chest=(-6, 6, 1), hips_pos=(0, -2.0, -.8), ease='inout_sine')
    c.key(74, tatsu, ease='inout_sine')
    c.key(90.4, tatsu, chest=(-1, 3, 0), hips_pos=(0, -.8, -.1), look=(-9, 0, 0), ease='inout_sine')
    # 風が背を打つ。半歩も動かず、上体だけが受ける
    c.key(92.2, tatsu, hips=(-5, 4, 0), hips_pos=(0, -2.2, -1.4), torso=(-6, 2, 0), chest=(-10, 3, 0), look=(-14, 0, 0), aim_r=(.30, -.90, -.44), aim_l=(-.34, -.90, -.10), ease='out_quart')
    c.key(99, tatsu, hips=(-3, 4, 0), hips_pos=(0, -1.6, -.8), torso=(-3, 2, 0), chest=(-5, 4, 0), look=(-4, 0, 0), aim_r=(.28, -.93, -.30), aim_l=(-.36, -.92, .02), ease='inout_sine')
    c.key(118, tatsu, chest=(-1, 4, 0), look=(2, 0, 0), ease='inout_sine')
    c.key(134, END, ease='inout_sine')
    c.tremble(.35, 92, 105, bones=('chest', 'arm_r', 'arm_l'))
    finish(c, 0, aim_r=.05, forearm_r=.15, aim_l=.2)
    r, l = FP_NAGI_R, FP_NAGI_L
    fp(c, 'r', (0, *r), (14, *r), (18, (1.2, -8.8, -10.4), (8.4, -13.4, -4.0), 93, 'inout_sine'), (24, (1.6, -8.4, -10.6), (8.8, -13.0, -4.2), 92, 'inout_sine'), (30, (1.2, -8.8, -10.4), (8.4, -13.4, -4.0), 93, 'inout_sine'),
       (34.6, (-3.8, -8.4, -8.8), (5.0, -12.4, -3.2), 96, 'inout_quad'), (36, (11.6, -5.6, -11.6), (15.6, -10.6, -3.2), 92, 'out_expo'), (42, (13.2, -6.2, -9.8), (16.8, -11.2, -2.4), 92, 'out_sine'), (47, (3.6, -6.6, -12.0), (9.6, -12.4, -4.6), 88, 'inout_sine'), (49.4, (1.6, -8.0, -10.8), (8.8, -13.0, -4.2), 92, 'inout_sine'), (50.2, (1.0, -9.2, -10.2), (8.4, -14.0, -4.0), 94, 'out_expo'), (56, (1.0, -9.4, -10.2), (8.4, -14.2, -4.0), 94), off(66))
    fp(c, 'l', (0, *l), (30, *l), (34.6, (7.4, -8.6, -9.4), (11.2, -14.4, -2.8), 30, 'inout_quad'), (36, (9.4, -9.8, -8.4), (12.8, -15.6, -2.0), 40, 'out_expo'), (47, (7.4, -8.8, -9.8), (11.2, -14.6, -3.0), 30, 'inout_sine'), (50.2, (7.6, -9.4, -9.4), (11.4, -15.2, -2.8), 32, 'out_expo'), (60, (7.8, -9.8, -9.2), (11.6, -15.6, -2.8), 32, 'inout_sine'), off(72))
    c.cam(rot=[[0, 0, 0, 0], [14, -.5, 0, 0, 'inout_sine'], [18, -.7, .3, .5, 'inout_sine'], [24, -.4, -.3, -.5, 'inout_sine'], [30, -.7, .3, .5, 'inout_sine'], [34.6, -1.2, 1.4, -1.4, 'inout_quad'], [36, .2, -2.4, 2.4, 'out_expo'], [44, 0, -.4, .3, 'inout_sine'], [50.2, -.7, 0, 0, 'out_expo'], [60, 0, 0, 0, 'inout_sine'], [91, 0, 0, 0], [92.4, -1.2, .4, .8, 'out_quart'], [104, 0, 0, 0, 'inout_sine'], [134, 0, 0, 0]],
          pos=[[0, 0, 0, 0], [16, 0, -.25, 0, 'inout_sine'], [18, 0, .1, 0, 'inout_sine'], [21, 0, -.25, 0, 'inout_sine'], [24, 0, .1, 0, 'inout_sine'], [27, 0, -.25, 0, 'inout_sine'], [30, 0, .1, 0, 'inout_sine'], [34.6, 0, -1.2, .4, 'inout_quad'], [36, 0, -1.6, -1.4, 'out_expo'], [48, 0, -.3, 0, 'inout_sine'], [60, 0, 0, 0, 'inout_sine'], [91, 0, 0, 0], [92.4, 0, -.5, -1.2, 'out_quart'], [104, 0, 0, 0, 'inout_sine'], [134, 0, 0, 0]])
    return c


ALL = [nagi_hold, nagi]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
