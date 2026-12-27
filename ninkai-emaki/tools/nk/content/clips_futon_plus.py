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



# ================================================================ 千羽白鷺

def shirasagi():
    """鷺の身ぶりで群れを操る。水をすくうように翼を伏せ、片足で伸び上がり、両の腕で二度打ち、体ごと前へ投げて送り出す"""
    c = cast('shirasagi', 100, fade=(3, 6))
    fuse = dict(BASE, hips=(-26, 10, 0), hips_pos=(0, -6.8, .8), torso=(-14, 4, 0), chest=(-14, 4, 0), look=(8, 0, 0), foot_r=(3.6, 0, -3.0, 0, 14), foot_l=(-3.4, 0, 4.4, -20, 26), knee_r=14, knee_l=-6,
                aim_r=(.80, -.52, .52), forearm_r=(10, 0, 0), elbow_r=24, aim_l=(-.80, -.52, .52), forearm_l=(10, 0, 0), elbow_l=-24)
    c.key(0, fuse)
    c.key(5, fuse, hips_pos=(0, -7.6, .6), chest=(-18, 4, 0), aim_r=(.70, -.70, .34), aim_l=(-.70, -.70, .34), ease='out_quad')
    # 腕が翼になって、下からゆっくり持ち上がる。肘が先、手は遅れて
    c.key(16, BASE, hips=(-8, 6, 0), hips_pos=(0, -3.2, .2), torso=(-4, 3, 0), chest=(2, 3, 0), look=(10, 0, 0), foot_r=(3.0, 0, -1.6, 0, 12), foot_l=(-3.0, 0, 2.4, 0, 24), aim_r=(.94, -.10, .12), forearm_r=(26, 0, 0), elbow_r=52, aim_l=(-.94, -.10, .12), forearm_l=(26, 0, 0), elbow_l=-52, ease='inout_sine')
    # 一本足。つま先で伸び、反対の膝をたたむ
    ippon = dict(BASE, hips=(4, 0, 0), hips_pos=(.9, .6, 0), torso=(4, 0, 0), chest=(10, 0, 0), look=(20, 0, 0), foot_r=(1.0, 0, -.2, -12, 6), foot_l=(-1.2, 7.6, -1.0, 34, 6), knee_l=-8,
                 aim_r=(.78, .72, -.10), forearm_r=(14, 0, 0), elbow_r=40, aim_l=(-.78, .72, -.10), forearm_l=(14, 0, 0), elbow_l=-40)
    c.key(32, ippon, aim_r=(.86, .44, -.02), aim_l=(-.86, .44, -.02), forearm_r=(26, 0, 0), forearm_l=(26, 0, 0), ease='inout_sine')
    c.key(42, ippon, aim_r=(.52, .92, .10), aim_l=(-.52, .92, .10), chest=(16, 0, 0), look=(24, 0, 0), ease='inout_sine')
    # ひと打ち: 足を下ろしながら、両の腕を真下へ
    uchi = dict(BASE, hips=(-16, 0, 0), hips_pos=(0, -5.4, -.4), torso=(-10, 0, 0), chest=(-18, 0, 0), look=(6, 0, 0), foot_r=(3.4, 0, -.6, 0, 16), foot_l=(-3.4, 0, -2.2, 0, 20), knee_r=10, knee_l=-10,
                aim_r=(.62, -.76, -.30), forearm_r=(4, 0, 0), elbow_r=30, aim_l=(-.62, -.76, -.30), forearm_l=(4, 0, 0), elbow_l=-30)
    c.key(45.8, uchi, ease='in_cubic')
    c.key(48, uchi, hips_pos=(0, -6.2, -.4), aim_r=(.70, -.66, .16), aim_l=(-.70, -.66, .16), ease='out_quad')
    # 返して、もう一度。こちらは掌を返し、下から大きくすくい上げる
    c.key(53.4, uchi, hips=(-20, 0, 0), hips_pos=(0, -7.4, .4), chest=(-20, 0, 0), look=(4, 0, 0), aim_r=(.52, -.80, .40), aim_l=(-.52, -.80, .40), ease='inout_sine')
    c.key(57.8, BASE, hips=(6, 0, 0), hips_pos=(0, .8, -.6), torso=(6, 0, 0), chest=(16, 0, 0), look=(22, 0, 0), foot_r=(3.0, 0, -1.4, -16, 12), foot_l=(-3.0, 0, 1.0, -16, 18), aim_r=(.44, .88, -.32), forearm_r=(8, 0, 0), elbow_r=30, aim_l=(-.44, .88, -.32), forearm_l=(8, 0, 0), elbow_l=-30, ease='out_expo')
    # 大鳥が後ろへ回る間、両腕を背へ引き絞る
    c.key(65, BASE, hips=(-6, 24, 0), hips_pos=(0, -4.2, 2.4), torso=(-4, 10, 0), chest=(4, 14, 0), look=(4, -40, 0), foot_r=(3.4, 0, 5.4, -8, 30), foot_l=(-3.2, 0, -3.4, 0, 8), aim_r=(.76, .10, .78), forearm_r=(16, 0, 0), elbow_r=40, aim_l=(-.80, .20, .60), forearm_l=(16, 0, 0), elbow_l=-40, ease='inout_sine')
    c.key(70.6, BASE, hips=(-8, 28, 0), hips_pos=(0, -4.8, 3.0), torso=(-6, 12, 0), chest=(2, 16, 0), look=(2, -40, 0), foot_r=(3.4, 0, 5.4, -8, 30), foot_l=(-3.2, 0, -3.4, 0, 8), aim_r=(.70, .16, .84), forearm_r=(18, 0, 0), elbow_r=40, aim_l=(-.76, .24, .68), forearm_l=(18, 0, 0), elbow_l=-40, ease='inout_sine')
    # 送り出す。右足を大きく踏み、両腕を翼のまま前へそろえる
    oku = dict(BASE, hips=(-24, -14, 0), hips_pos=(0, -6.0, -4.6), torso=(-12, -8, 0), chest=(-8, -8, 0), look=(14, 10, 0), foot_r=(3.2, 0, -8.6, 0, 8), foot_l=(-3.4, 0, 6.8, -34, 26), knee_r=12, knee_l=4,
               aim_r=(.36, .06, -.96), forearm_r=(2, 0, 0), elbow_r=60, aim_l=(-.36, .06, -.96), forearm_l=(2, 0, 0), elbow_l=-60)
    c.key(74, oku, ease='out_expo')
    c.hold(74, 82, dict(aim_r=(.10, .05, .04), aim_l=(-.10, .05, .04), hips_pos=(0, .5, 0)))
    c.key(91, BASE, hips=(-3, 2, 0), hips_pos=(0, -1.6, -1.4), torso=(-2, 0, 0), chest=(2, 0, 0), look=(12, 0, 0), foot_r=(2.8, 0, -4.0, 0, 12), foot_l=(-2.8, 0, 2.4, 0, 24), aim_r=(.60, -.66, -.34), forearm_r=(14, 0, 0), elbow_r=26, aim_l=(-.60, -.66, -.34), forearm_l=(14, 0, 0), elbow_l=-26, ease='inout_sine')
    c.key(100, END, ease='inout_sine')
    finish(c, 0, aim_r=.12, forearm_r=.3, aim_l=.12, forearm_l=.3)
    # 一人称: 両の袖が翼のように左右の下から持ち上がり、打ち、すくい、前へ流れる
    R = lambda x, y, z, hx, hy, hz, r=90: ((x, y, z), (hx, hy, hz), r)
    fp(c, 'r', (0, *R(7, -11, -9, 13, -14, -3)), (5, *R(6.6, -12.4, -9.4, 13, -15, -3), 'out_quad'), (18, *R(12, -7.6, -10.4, 16, -13, -3.4), 'inout_sine'), (34, *R(13, -5.0, -10.2, 16.6, -11.6, -3.2), 'inout_sine'), (42, *R(12.4, -3.4, -10.8, 16.4, -10.8, -3.4), 'inout_sine'), (45.8, *R(9.4, -10.4, -10.6, 14.6, -14, -3.4), 'in_cubic'),
       (53.4, *R(8, -12.8, -9.6, 13.4, -16, -3), 'inout_sine'), (57.8, *R(11.4, -3.6, -11.6, 15.6, -11.2, -3.8), 'out_expo'), (65, *R(14, -8.6, -7.0, 16.6, -14, -2), 'inout_sine'), (70.6, *R(14.4, -9.4, -6.6, 17, -15, -1.6)), (74, *R(6.4, -6.2, -13.6, 12.4, -11.6, -4.6), 'out_expo'), (84, *R(7.6, -7.4, -12.4, 13, -12.8, -4), 'inout_sine'), off(94))
    fp(c, 'l', (0, *R(7, -11, -9, 13, -14, -3)), (5, *R(6.6, -12.4, -9.4, 13, -15, -3), 'out_quad'), (18, *R(12, -7.6, -10.4, 16, -13, -3.4), 'inout_sine'), (34, *R(13, -5.0, -10.2, 16.6, -11.6, -3.2), 'inout_sine'), (42, *R(12.4, -3.4, -10.8, 16.4, -10.8, -3.4), 'inout_sine'), (45.8, *R(9.4, -10.4, -10.6, 14.6, -14, -3.4), 'in_cubic'),
       (53.4, *R(8, -12.8, -9.6, 13.4, -16, -3), 'inout_sine'), (57.8, *R(11.4, -3.6, -11.6, 15.6, -11.2, -3.8), 'out_expo'), (65, *R(14, -8.6, -7.0, 16.6, -14, -2), 'inout_sine'), (70.6, *R(14.4, -9.4, -6.6, 17, -15, -1.6)), (74, *R(6.4, -6.2, -13.6, 12.4, -11.6, -4.6), 'out_expo'), (84, *R(7.6, -7.4, -12.4, 13, -12.8, -4), 'inout_sine'), off(94))
    c.cam(rot=[[0, 0, 0, 0], [5, -1.2, 0, 0, 'out_quad'], [34, .8, 0, .6, 'inout_sine'], [42, 1.2, 0, 0, 'inout_sine'], [46, -2.6, 0, 0, 'in_cubic'], [53, -1.2, 0, 0, 'inout_sine'], [58, 2.6, 0, 0, 'out_expo'], [70, .4, 2.0, 1.4, 'inout_sine'], [74, -1.6, -1.2, -1.2, 'out_expo'], [90, 0, 0, 0, 'inout_sine'], [100, 0, 0, 0]],
          pos=[[0, 0, 0, 0], [5, 0, -1.4, 0, 'out_quad'], [36, 0, .5, 0, 'inout_sine'], [46, 0, -1.5, 0, 'in_cubic'], [58, 0, .7, 0, 'out_expo'], [70, 0, -.8, .8, 'inout_sine'], [74, 0, -1.1, -1.6, 'out_expo'], [92, 0, 0, 0, 'inout_sine'], [100, 0, 0, 0]])
    return c


# ================================================================ 見えずの力士

def mienu_rikishi():
    """呼出しの所作。拍子木を高く打ち、息をためてもう一つ。見えない巨体を片手で土俵へ送り出す"""
    c = cast('mienu_rikishi', 46, fade=(2, 6))
    hiraki = dict(BASE, hips=(-2, 8, 0), hips_pos=(0, -1.0, .2), torso=(-1, 4, 0), chest=(4, 4, 0), look=(4, -6, 0), foot_r=(2.8, 0, -1.8, 0, 12), foot_l=(-2.8, 0, 1.8, 0, 24),
                  aim_r=(.62, .02, -.78), forearm_r=(34, 0, 0), elbow_r=44, aim_l=(-.62, .02, -.78), forearm_l=(34, 0, 0), elbow_l=-44)
    utsu = dict(hiraki, chest=(-3, 4, 0), look=(0, -6, 0), hips_pos=(0, -1.6, .1), aim_r=(-.10, .10, -.99), forearm_r=(22, 0, 0), elbow_r=26, aim_l=(.10, .10, -.99), forearm_l=(22, 0, 0), elbow_l=-26)
    c.key(0, hiraki)
    c.key(2, utsu, ease='in_cubic')
    c.key(2.8, utsu, aim_r=(.06, .12, -.99), aim_l=(-.06, .12, -.99), ease='out_expo')
    # 顎を上げて、余韻を聞く
    c.key(5.6, hiraki, aim_r=(.70, .22, -.68), aim_l=(-.70, .22, -.68), chest=(9, 4, 0), look=(12, -6, 0), hips_pos=(0, -.5, .3), ease='inout_sine')
    c.key(8, utsu, chest=(-6, 4, 0), hips_pos=(0, -2.2, 0), aim_r=(-.10, .06, -.99), aim_l=(.10, .06, -.99), ease='in_cubic')
    c.key(9, utsu, chest=(-4, 4, 0), aim_r=(.10, .10, -.99), aim_l=(-.10, .10, -.99), ease='out_expo')
    # 半身に退いて、場を空ける。目は、何も無い右の高みを追う
    miageru = dict(BASE, hips=(0, 24, 0), hips_pos=(-.6, -1.8, .8), torso=(2, 10, 0), chest=(6, 10, 0), look=(16, 26, 0), foot_r=(3.0, 0, 1.6, 0, 34), foot_l=(-2.8, 0, -2.4, 0, 6),
                   aim_r=(.44, -.80, -.36), forearm_r=(38, 0, 0), elbow_r=30, aim_l=(-.38, -.74, -.40), forearm_l=(50, 0, 0), elbow_l=-24)
    c.key(14, miageru, ease='inout_sine')
    c.key(16.6, miageru, look=(20, 28, 0), chest=(8, 10, 0), ease='inout_sine')
    # 四股の地響きで、体が一度浮く
    c.key(17.6, miageru, hips_pos=(-.6, -3.4, .8), chest=(-6, 10, 0), look=(8, 24, 0), aim_r=(.62, -.66, -.30), aim_l=(-.56, -.62, -.36), ease='out_expo')
    # 右の掌を返し、どうぞ、と土俵の向こうを示す
    okuru = dict(BASE, hips=(-10, -16, 0), hips_pos=(.4, -3.0, -2.2), torso=(-5, -8, 0), chest=(-4, -14, 0), look=(4, 0, 0), foot_r=(3.2, 0, -5.8, 0, 12), foot_l=(-3.0, 0, 3.6, -10, 34), knee_r=8,
                 aim_r=(.34, .06, -.96), forearm_r=(4, 0, 0), elbow_r=70, aim_l=(-.42, -.80, .30), forearm_l=(46, 0, 0), elbow_l=-20)
    c.key(21, okuru, aim_r=(.12, -.36, -.90), forearm_r=(30, 0, 0), ease='inout_quad')
    c.key(23.4, okuru, ease='out_expo')
    c.hold(23.4, 32, dict(aim_r=(.12, .06, .02), chest=(2, 0, 0), hips_pos=(0, .4, .2)))
    c.key(46, END, ease='inout_sine')
    finish(c, 0, aim_r=.10, forearm_r=.25)
    R = lambda x, y, z, hx, hy, hz, r=90: ((x, y, z), (hx, hy, hz), r)
    fp(c, 'r', (0, *R(6.0, -7.2, -12.0, 11.6, -12.4, -4.2)), (2, *R(1.5, -6.6, -12.6, 9.4, -12.2, -4.6), 'in_cubic'), (5.6, *R(7.0, -5.8, -11.6, 12.4, -11.6, -4.2), 'inout_sine'), (8, *R(1.4, -6.8, -12.8, 9.2, -12.4, -4.8), 'in_cubic'), (9, *R(3.0, -6.6, -12.4, 10.2, -12.2, -4.6), 'out_expo'), (15, *R(9.6, -10.6, -9.4, 13.4, -15.0, -3.0), 'inout_sine'), (17.6, *R(9.8, -12.0, -9.0, 13.6, -16.0, -2.8), 'out_expo'),
       (20.6, *R(8.0, -11.0, -9.6, 12.6, -15.0, -3.2), 'inout_sine'), (23.4, *R(5.6, -6.8, -14.0, 11.6, -12.0, -5.0, 120), 'out_expo'), (32, *R(6.4, -7.4, -13.2, 12.0, -12.6, -4.6, 120), 'inout_sine'), off(42))
    fp(c, 'l', (0, *R(6.0, -7.2, -12.0, 11.6, -12.4, -4.2)), (2, *R(1.5, -6.6, -12.6, 9.4, -12.2, -4.6), 'in_cubic'), (5.6, *R(7.0, -5.8, -11.6, 12.4, -11.6, -4.2), 'inout_sine'), (8, *R(1.4, -6.8, -12.8, 9.2, -12.4, -4.8), 'in_cubic'), (9, *R(3.0, -6.6, -12.4, 10.2, -12.2, -4.6), 'out_expo'), off(17))
    c.cam(rot=[[0, 0, 0, 0], [2, -.7, 0, 0, 'in_cubic'], [5.6, .5, 0, 0, 'inout_sine'], [8, -.9, 0, 0, 'in_cubic'], [13, .6, .8, 0, 'inout_sine'], [17.4, -2.2, .6, .8, 'out_expo'], [23, -.8, -.6, 0, 'inout_sine'], [36, 0, 0, 0, 'inout_sine'], [46, 0, 0, 0]],
          pos=[[0, 0, 0, 0], [16.6, 0, 0, 0], [17.6, 0, -.9, 0, 'out_expo'], [22, 0, 0, 0, 'inout_sine'], [46, 0, 0, 0]])
    return c


# ================================================================ 鯉のぼり

def koinobori():
    """見えない竿の綱を、右・左・右と手繰って鯉を揚げ、揚がりきった所で空へ手を放す"""
    c = cast('koinobori', 36, fade=(2, 6))
    base = dict(BASE, hips=(2, 14, 0), hips_pos=(0, -1.4, .6), torso=(3, 5, 0), chest=(8, 6, 0), look=(18, -10, 0), foot_r=(3.0, 0, 2.4, -6, 26), foot_l=(-3.0, 0, -2.8, 0, 6))
    # 高く取って、腰の前まで引き下ろす。もう片方の手は、その間に上へ持ち替える
    hi_r, lo_r = dict(aim_r=(.10, .94, -.40), forearm_r=(12, 0, 0), elbow_r=20), dict(aim_r=(.10, -.66, -.62), forearm_r=(64, 0, 0), elbow_r=34)
    hi_l, lo_l = dict(aim_l=(-.10, .94, -.40), forearm_l=(12, 0, 0), elbow_l=-20), dict(aim_l=(-.10, -.66, -.62), forearm_l=(64, 0, 0), elbow_l=-34)
    c.key(0, dict(base, **hi_r, **lo_l), chest=(11, -4, 3), hips_pos=(0, -.8, .4))
    c.key(4, dict(base, **lo_r, **hi_l), chest=(0, 14, -3), hips_pos=(.2, -2.6, .8), look=(20, -14, 0), ease='inout_cubic')
    c.key(8, dict(base, **hi_r, **lo_l), chest=(1, -6, 3), hips_pos=(-.2, -2.6, .8), look=(22, -6, 0), ease='inout_cubic')
    # 最後のひと引きは深く、体ごと
    c.key(12.4, dict(base, **lo_r, **hi_l), hips=(-8, 18, 0), chest=(-12, 18, -3), torso=(-6, 8, 0), hips_pos=(.2, -5.0, 1.0), look=(26, -16, 0), foot_r=(3.2, 0, 3.0, -14, 26), aim_l=(-.16, .60, -.78), knee_r=6, ease='inout_quad')
    # 放す: 両手を空へ送り、目で追う
    hanasu = dict(BASE, hips=(0, -8, 0), hips_pos=(0, .5, -1.8), torso=(3, -4, 0), chest=(13, -6, 0), look=(26, 4, 0), foot_r=(2.8, 0, -4.8, 0, 12), foot_l=(-2.8, 0, 2.4, -14, 26),
                  aim_r=(.40, .84, -.52), forearm_r=(4, 0, 0), elbow_r=30, aim_l=(-.56, .66, -.50), forearm_l=(10, 0, 0), elbow_l=-34)
    c.key(15.6, hanasu, ease='out_expo')
    c.hold(15.6, 24, dict(aim_r=(.14, -.10, -.04), aim_l=(-.12, -.12, .02), chest=(-3, 0, 0), look=(-6, 0, 0)))
    c.key(36, END, ease='inout_sine')
    finish(c, 0, aim_r=.14, forearm_r=.35, aim_l=.14, forearm_l=.35)
    R = lambda x, y, z, hx, hy, hz, r=90: ((x, y, z), (hx, hy, hz), r)
    H, L = R(5.6, -5.0, -12.0, 11.6, -12.0, -4.6), R(3.8, -9.0, -10.4, 10.6, -13.6, -3.6)
    fp(c, 'r', (0, *H), (4, *L, 'inout_cubic'), (8, *H, 'inout_cubic'), (12.4, *R(4.6, -11.0, -9.8, 11, -15, -3.2), 'inout_quad'), (15.6, *R(9.0, -4.0, -12.4, 13.6, -11.4, -4.6), 'out_expo'), (24, *R(9.4, -4.6, -11.6, 13.6, -12, -4), 'inout_sine'), off(32))
    fp(c, 'l', (0, *L), (4, *H, 'inout_cubic'), (8, *L, 'inout_cubic'), (12.4, *R(5.4, -6.0, -12.4, 11.4, -12.4, -4.8), 'inout_quad'), (15.6, *R(9.8, -5.0, -12.0, 14, -12, -4.2), 'out_expo'), (24, *R(10.2, -5.6, -11.0, 14, -12.6, -3.8), 'inout_sine'), off(32))
    c.cam(rot=[[0, 0, 0, 0], [4, .5, .5, .5, 'inout_sine'], [8, .5, -.5, -.5, 'inout_sine'], [12.4, -1.2, .4, .4, 'inout_sine'], [15.6, 1.2, 0, 0, 'out_expo'], [28, 0, 0, 0, 'inout_sine'], [36, 0, 0, 0]],
          pos=[[0, 0, 0, 0], [12.4, 0, -.9, 0, 'inout_sine'], [15.6, 0, .3, 0, 'out_expo'], [28, 0, 0, 0, 'inout_sine'], [36, 0, 0, 0]])
    return c


# ================================================================ 風鞠

def _oshikage(c):
    """鞠を蹴る時の仕上げ。脚が鞭のように、腿・膝・足首の順に遅れる"""
    return finish(c, 0, aim_r=.5, aim_l=.6, forearm_r=.8, forearm_l=.9, shin_r=.5, ankle_r=.8)


def kazamari():
    """一の足「アリ」: 甲に乗せて上げ、落ちてくるところを低く振り抜く"""
    c = cast('kazamari', 28, fade=(2, 7))
    B = dict(BASE, hips=(-2, 6, 0), hips_pos=(-.6, -.8, 0), torso=(2, 4, 0), chest=(-4, 6, 0), foot_l=(-2.0, 0, -.6, 0, 22), aim_r=(.80, -.34, -.10), forearm_r=(34, 0, 0), elbow_r=30, aim_l=(-.80, -.30, -.30), forearm_l=(38, 0, 0), elbow_l=-30)
    c.key(0, B, foot_r=(1.6, .6, -4.6, 6, 6), look=(-26, 0, 0))
    # 甲がふわりと上がる。目は鞠を追う
    c.key(3, B, foot_r=(1.4, 4.4, -7.6, 26, 4), hips_pos=(-.6, -.6, 1.0), chest=(2, 6, 0), look=(-8, 0, 0), aim_r=(.88, -.10, -.06), aim_l=(-.90, -.04, -.10), ease='out_quad')
    # 脚を後ろへ畳む
    c.key(6.6, B, hips=(-10, -20, -4), hips_pos=(-.8, -1.8, .2), torso=(-2, -4, 0), chest=(2, -12, 3), foot_r=(2.4, 5.6, 8.4, -70, 14), look=(-14, 6, 0), aim_r=(.70, -.30, .58), aim_l=(-.66, .02, -.74), forearm_l=(16, 0, 0), ease='inout_sine')
    # 振り抜く。体は弓なり、腕が逆へ流れる
    H = dict(B, hips=(16, 26, -6), hips_pos=(-.8, .6, -2.2), torso=(2, 8, 0), chest=(-14, 14, 4), foot_l=(-2.0, 0, -1.4, -22, 30), foot_r=(.8, 9.0, -14.0, 30, -4), knee_l=6, look=(-2, 0, 0), aim_r=(.72, -.10, -.62), forearm_r=(20, 0, 0), aim_l=(-.80, -.14, .58), forearm_l=(24, 0, 0))
    c.key(9, H, ease='in_cubic')
    c.hold(9, 14, dict(foot_r=(-.6, .8, .4, 0, 0), hips=(2, 2, 0), chest=(-2, 3, 0)))
    c.key(20, B, foot_r=(2.2, 0, -3.4, 0, 8), hips_pos=(0, -1.8, -.6), chest=(-8, 2, 0), aim_r=(.44, -.80, -.36), aim_l=(-.44, -.80, -.36), ease='inout_sine')
    c.key(28, END, ease='inout_sine')
    _oshikage(c)
    R = lambda x, y, z, hx, hy, hz, r=60: ((x, y, z), (hx, hy, hz), r)
    fp(c, 'r', (0, *R(9.6, -7.6, -10.4, 14, -14, -3)), (3, *R(10.6, -6.2, -10.6, 15, -13, -3), 'out_quad'), (6.6, *R(12.6, -8.6, -7.8, 16, -15, -1), 'inout_sine'), (9, *R(8.0, -6.4, -12.6, 13, -13, -4), 'in_cubic'), (14, *R(7.8, -6.8, -12.4, 13, -13.4, -4), 'out_sine'), off(24))
    fp(c, 'l', (0, *R(9.6, -7.8, -10.4, 14, -14, -3)), (3, *R(10.6, -6.4, -10.6, 15, -13, -3), 'out_quad'), (6.6, *R(7.6, -6.4, -12.6, 13, -13, -4), 'inout_sine'), (9, *R(13.0, -8.8, -7.4, 16.4, -15, -1), 'in_cubic'), (14, *R(13.0, -9.2, -7.4, 16.4, -15.4, -1), 'out_sine'), off(24))
    c.cam(rot=[[0, -2, 0, 0], [3, 1, 0, 0, 'out_quad'], [6.6, -1.2, -.8, .8, 'inout_sine'], [9, 1.8, .6, -1.2, 'in_cubic'], [14, .6, .2, -.4, 'out_sine'], [28, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, 0, 0], [6.6, 0, -.8, .6, 'inout_sine'], [9, 0, .6, -1, 'in_cubic'], [20, 0, 0, 0, 'inout_sine'], [28, 0, 0, 0]])
    return c


def kazamari_mawashi():
    """二の足「ヤア」: 左足を軸に一回り。右脚が水平の輪を描き、正面を通る瞬間に鞠を打つ"""
    c = cast('kazamari_mawashi', 24, mask='full', fade=(1.5, 6))
    W = dict(aim_r=(.92, .04, .10), aim_l=(-.92, .04, .10), forearm_r=(16, 0, 0), forearm_l=(16, 0, 0), elbow_r=30, elbow_l=-30)
    c.key(0, BASE, **W, hips=(-4, -30, 0), hips_pos=(0, -2.6, .4), torso=(-4, -12, 0), chest=(-4, -20, 0), look=(8, 0, 0), foot_l=(-1.6, 0, -2.4, 0, -4), foot_r=(3.0, 0, 3.8, -20, -30), footw_r=(1,), leg_r=(-10, 0, 20), shin_r=(-50, 0, 0), knee_l=10)
    c.key(3, BASE, **W, hips=(-6, 10, 8), hips_pos=(-.9, -2.0, .2), torso=(-2, 6, 3), chest=(0, 10, 2), look=(8, 0, 0), foot_l=(-1.2, 0, -.8, 0, 40), footw_r=(0,), leg_r=(6, 0, 58), shin_r=(-88, 0, 0), knee_l=6, ease='in_quad')
    # 体は横へ倒れ、脚は一直線
    c.key(6, BASE, **W, hips=(0, 86, 32), hips_pos=(-1.4, .2, 1.8), torso=(0, 6, 8), chest=(0, 8, 4), look=(2, 30, 0), foot_l=(-.4, 0, 0, -16, 110), footw_r=(0,), leg_r=(4, 0, 78), shin_r=(-2, 0, 0), ankle_r=(-20, 0, 0), ease="linear")
    c.key(9.4, BASE, **W, hips=(0, 196, 24), hips_pos=(-.8, .2, 0), torso=(0, 10, 4), chest=(0, 12, 3), look=(2, 200, 0), foot_l=(-.4, 0, 0, -10, 214), footw_r=(0,), leg_r=(10, 0, 70), shin_r=(-14, 0, 0), ankle_r=(-20, 0, 0), ease='linear')
    c.key(13, BASE, hips=(-6, 316, 5), hips_pos=(0, -1.8, .2), torso=(-4, 0, 0), chest=(-6, 6, 0), look=(0, 356, 0), foot_l=(-1.4, 0, -1.0, 0, 340), footw_r=(0,), leg_r=(16, 0, 18), shin_r=(-50, 0, 0), ankle_r=(0, 0, 0), aim_r=(.62, -.40, -.50), aim_l=(-.70, -.40, .20), forearm_r=(40, 0, 0), forearm_l=(40, 0, 0), elbow_r=30, elbow_l=-30, ease='out_quad')
    c.key(16, BASE, hips=(-8, 366, 0), hips_pos=(0, -3.4, 0), torso=(-4, 2, 0), chest=(-8, 4, 0), look=(0, 360, 0), foot_l=(-2.8, 0, -3.8, 0, 366), foot_r=(3.0, 0, 3.6, -10, 384), footw_r=(1,), leg_r=(0, 0, 6), shin_r=(-20, 0, 0), aim_r=(.44, -.76, -.40), aim_l=(-.44, -.76, -.40), forearm_r=(44, 0, 0), forearm_l=(44, 0, 0), ease='out_sine')
    c.key(24, {**END, 'hips': (END['hips'][0], 360 + END['hips'][1], END['hips'][2]), 'look': (END['look'][0], 360 + END['look'][1], END['look'][2]), 'foot_l': (*END['foot_l'][:4], 360 + END['foot_l'][4]), 'foot_r': (*END['foot_r'][:4], 360 + END['foot_r'][4])}, ease='inout_sine')
    _oshikage(c)
    R = lambda x, y, z, hx, hy, hz, r=60: ((x, y, z), (hx, hy, hz), r)
    fp(c, 'r', (0, *R(12.0, -7.6, -8.4, 16, -14, -1)), (3, *R(12.6, -6.8, -8.8, 16, -13, -1), 'inout_sine'), (6, *R(6.4, -6.0, -12.8, 12, -13, -4), 'in_cubic'), (9.4, *R(4.4, -8.4, -11.8, 10.6, -14.4, -4), 'out_sine'), off(15))
    fp(c, 'l', (0, *R(6.8, -6.4, -12.4, 12, -13, -4)), (3, *R(7.4, -6.2, -12.4, 12.6, -13, -4), 'inout_sine'), (6, *R(13.4, -7.6, -7.6, 16.6, -14, -1), 'in_cubic'), (9.4, *R(14.4, -9.6, -6.0, 17, -15.4, 0), 'out_sine'), off(15))
    c.cam(rot=[[0, 0, 0, 0], [3, .4, 2.2, .6, 'inout_sine'], [6, -.4, -3.6, -2.6, 'in_cubic'], [11, 0, -1, -.8, 'out_sine'], [24, 0, 0, 0, 'inout_sine']])
    return c


def kazamari_chuugaeri():
    """三の足「オウ」: 後ろへ返りながら、伸びた右脚が真上から鞠を蹴り落とす。頭が下、足が上"""
    c = cast('kazamari_chuugaeri', 32, mask='full', fade=(1, 7), air=True)
    F = dict(footw_r=(0,), footw_l=(0,), aim_r=(.80, -.30, .20), aim_l=(-.80, -.30, .20), forearm_r=(20, 0, 0), forearm_l=(20, 0, 0), elbow_r=30, elbow_l=-30)
    c.key(0, BASE, hips=(-14, 0, 0), hips_pos=(0, -4.4, .6), torso=(-10, 0, 0), chest=(-10, 0, 0), look=(18, 0, 0), foot_r=(2.6, 0, 1.6, -10, 14), foot_l=(-2.6, 0, -1.6, 0, 6), footw_r=(1,), footw_l=(1,), leg_r=(20, 0, 4), leg_l=(20, 0, -4), shin_r=(-30, 0, 0), shin_l=(-30, 0, 0), aim_r=(.40, -.70, .60), aim_l=(-.40, -.70, .60), forearm_r=(12, 0, 0), forearm_l=(12, 0, 0))
    # 踏み切り。腕が上がり、左膝が先に上がる
    c.key(2.4, BASE, **F, hips=(24, 0, 0), hips_pos=(0, 1.0, 0), torso=(12, 0, 0), chest=(14, 0, 0), look=(22, 0, 0), leg_r=(-16, 0, 4), shin_r=(-20, 0, 0), leg_l=(70, 0, -4), shin_l=(-60, 0, 0), ease='out_quad')
    c.set(2.4, 'out_quad', aim_r=(.44, .84, -.30), aim_l=(-.44, .84, -.30))
    c.key(6, BASE, **F, hips=(112, 0, 0), hips_pos=(0, 4.0, 0), torso=(6, 0, 0), chest=(4, 0, 0), look=(30, 0, 0), leg_r=(6, 0, 4), shin_r=(-70, 0, 0), leg_l=(84, 0, -6), shin_l=(-34, 0, 0), ease='linear')
    # 逆さで打つ。左脚は畳み、右脚が鞭になる
    c.key(9, BASE, **F, hips=(196, 0, 0), hips_pos=(0, 5.0, -1.0), torso=(-14, 0, 0), chest=(-12, 0, 0), look=(24, 0, 0), leg_r=(78, 0, 2), shin_r=(-2, 0, 0), ankle_r=(-24, 0, 0), leg_l=(20, 0, -8), shin_l=(-84, 0, 0), ease='linear')
    c.key(13, BASE, **F, hips=(284, 0, 0), hips_pos=(0, 3.4, 0), torso=(-24, 0, 0), chest=(-22, 0, 0), look=(4, 0, 0), leg_r=(92, 0, 4), shin_r=(-60, 0, 0), leg_l=(70, 0, -6), shin_l=(-90, 0, 0), ease='linear')
    c.key(18, BASE, **F, hips=(350, 0, 0), hips_pos=(0, 0, 0), torso=(-10, 0, 0), chest=(-8, 0, 0), look=(-10, 0, 0), leg_r=(26, 0, 8), shin_r=(-40, 0, 0), leg_l=(34, 0, -8), shin_l=(-46, 0, 0), ease='out_quad')
    # 片膝に近い深さで降りる
    c.key(22, BASE, hips=(346, 14, 0), hips_pos=(0, -5.8, 0), torso=(-12, 4, 0), chest=(-14, 6, 0), look=(6, 0, 0), foot_r=(3.4, 0, 4.8, -34, 26), foot_l=(-3.0, 0, -3.8, 0, 8), footw_r=(1,), footw_l=(1,), leg_r=(20, 0, 8), leg_l=(40, 0, -8), shin_r=(-60, 0, 0), shin_l=(-60, 0, 0), aim_r=(.70, -.50, .30), aim_l=(-.30, -.90, -.30), forearm_r=(30, 0, 0), forearm_l=(20, 0, 0), ease='inout_sine')
    c.key(32, {**END, 'hips': (360 + END['hips'][0], END['hips'][1], END['hips'][2])}, ease='inout_sine')
    c.wrap('hips', 31.9, (-360, 0, 0))
    _oshikage(c)
    R = lambda x, y, z, hx, hy, hz, r=60: ((x, y, z), (hx, hy, hz), r)
    fp(c, 'r', (0, *R(10, -11, -8, 14, -17, -1)), (2.4, *R(8.6, -3.2, -11.6, 13, -11, -4), 'out_quad'), (6, *R(12.4, -5.4, -9.0, 16, -12.6, -2), 'inout_sine'), (9, *R(12.8, -7.4, -8.4, 16.4, -14, -1.4), 'in_quad'), (18, *R(12.0, -9.2, -9.0, 16, -15.6, -2), 'inout_sine'), off(26))
    fp(c, 'l', (0, *R(10, -11, -8, 14, -17, -1)), (2.4, *R(8.6, -3.2, -11.6, 13, -11, -4), 'out_quad'), (6, *R(12.4, -5.4, -9.0, 16, -12.6, -2), 'inout_sine'), (9, *R(12.8, -7.4, -8.4, 16.4, -14, -1.4), 'in_quad'), (18, *R(10.6, -10.6, -9.6, 15, -16.6, -2.4), 'inout_sine'), off(26))
    # 一人称は回さない。首を反らして鞠を追い、蹴った向きへ視線が落ちる
    c.cam(rot=[[0, -3, 0, 0], [3, 5, 0, 0, 'out_quad'], [6.4, 7, 0, .6, 'inout_sine'], [9, -7, 0, -.8, 'in_cubic'], [14, -2, 0, 0, 'out_sine'], [21, -3.2, 0, 0, 'inout_sine'], [32, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, -1.6, 0], [3, 0, 0, 0, 'out_quad'], [20, 0, 0, 0], [22, 0, -2.4, 0, 'out_quad'], [32, 0, 0, 0, 'inout_sine']])
    return c


# ================================================================ 風鈴

def fuurin():
    """軒先に吊るように、つま先立ちで右手を高く伸ばし、左手は袖を押さえる。指を離して、耳を澄ます"""
    c = cast('fuurin', 26, fade=(2, 7))
    c.key(0, BASE, hips=(-2, -4, 0), hips_pos=(0, -1.4, .4), torso=(-2, -4, 0), chest=(-6, -6, 0), look=(6, 0, 0), foot_r=(2.4, 0, -1.2, 0, 10), foot_l=(-2.4, 0, 1.4, 0, 20),
          aim_r=(-.10, -.20, -.94), forearm_r=(70, 0, 0), elbow_r=24, aim_l=(.30, -.40, -.84), forearm_l=(64, 0, 0), elbow_l=-20)
    # 伸び上がって吊る
    nobi = dict(BASE, hips=(6, -10, 3), hips_pos=(.6, 1.3, -1.2), torso=(4, -6, 3), chest=(8, -12, 5), look=(30, -6, 0), foot_r=(2.4, 0, -2.4, -34, 10), foot_l=(-2.4, 0, .8, -46, 20), knee_r=2, knee_l=2,
                aim_r=(.06, .90, -.46), forearm_r=(6, 0, 0), elbow_r=18, arm_r_pos=(0, .8, -.4), hand_r=(-20, 0, 0), aim_l=(.36, .34, -.86), forearm_l=(72, 0, 0), elbow_l=-26)
    c.key(5, nobi, ease='out_quad')
    c.hold(5, 9, dict(aim_r=(0, .02, 0), look=(2, 0, 0)))
    # 指を離す。踵が降り、手はゆっくり耳のそばへ
    c.key(14, BASE, hips=(-2, 8, -2), hips_pos=(-.5, -1.2, .6), torso=(-1, 5, -2), chest=(-1, 8, -4), look=(16, -4, 10), foot_r=(2.4, 0, -2.4, 0, 10), foot_l=(-2.4, 0, .8, 0, 20), knee_r=6, knee_l=6,
          aim_r=(.52, .10, -.60), forearm_r=(112, 0, 0), elbow_r=30, arm_r_pos=(0, 0, 0), hand_r=(0, 0, 0), aim_l=(-.10, -.88, -.36), forearm_l=(34, 0, 0), elbow_l=-10, ease='inout_sine')
    c.hold(14, 18, dict(look=(1, 1, 1)))
    c.key(26, END, ease='inout_sine')
    finish(c, 0, aim_r=.3, forearm_r=.6)
    R = lambda x, y, z, hx, hy, hz, r=70: ((x, y, z), (hx, hy, hz), r)
    fp(c, 'r', (0, *R(6.0, -8.6, -11.4, 11, -14.6, -4)), (5, *R(5.6, -2.0, -13.6, 10.4, -10.4, -5.4, 84), 'out_quad'), (9, *R(5.6, -1.8, -13.6, 10.4, -10.2, -5.4, 84), 'out_sine'), (14, *R(10.6, -7.8, -9.8, 14, -14.6, -3, 50), 'inout_sine'), off(21))
    fp(c, 'l', (0, *R(8.0, -9.4, -10.4, 12, -15.4, -3.4)), (5, *R(5.4, -8.2, -12.0, 10.8, -14, -4.4), 'out_quad'), (9, *R(5.6, -8.4, -11.8, 11, -14.2, -4.4), 'out_sine'), off(16))
    c.cam(rot=[[0, 0, 0, 0], [5, 1.6, 0, -.6, 'out_quad'], [9, 1.8, 0, -.6, 'out_sine'], [14, .2, .6, 1.4, 'inout_sine'], [26, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, -.4, 0], [5, 0, .8, -.3, 'out_quad'], [9, 0, .8, -.3], [15, 0, -.2, 0, 'inout_sine'], [26, 0, 0, 0, 'inout_sine']])
    return c


ALL = [nagi_hold, nagi, shirasagi, mienu_rikishi, koinobori, kazamari, kazamari_mawashi, kazamari_chuugaeri, fuurin]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
