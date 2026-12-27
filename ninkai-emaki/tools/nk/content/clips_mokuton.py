"""木遁だけの動き。時刻は Java の定数（jutsu/pack/mokuton）と合わせる"""
from ..anim import Clip
from .clips_cast import cast
from .clips_kamae import BASE, END, fp, off
from .poses import *

# 合掌（cast_clap の決めと同じ形）
GASSHOU = dict(BASE, hips=(-8, 4, 0), hips_pos=(0, -4.6, -1.0), torso=(-9, 2, 0), chest=(-12, 2, 0), look=(-14, 0, 0), foot_r=(4.2, 0, 3.0, 0, 30), foot_l=(-3.8, 0, -3.4, 0, 12), knee_r=24, knee_l=22,
               aim_r=(-.50, -.10, -1), forearm_r=(60, 0, 0), elbow_r=26, aim_l=(.50, -.10, -1), forearm_l=(60, 0, 0), elbow_l=26)


# ---------------------------------------------------------------- 四季・大樹海
def ichinen():
    """一年の舞。種を落とし(5)、沈んで大地を掴み、三度の息で天へ伸び上がり(26〜47)、花と共に両腕を開く(48)。
    夏は根を担ぎ上げ(78〜90)、秋は腕で風を導いて五たび払い(106〜141)、冬は掌に雪を受け(150)、一拍ののち両の掌を閉じる(176)。
    最後は片膝をつき、芽を手で囲う(200〜236)。クリップは放った 4 tick 後から始まる。"""
    O = 4
    c = cast('ichinen', 252 - O, fade=(2, 10))
    k = lambda t, p, e='inout_sine', **kw: c.key(t - O, p, ease=e, **kw)
    G = GASSHOU
    c.key(0, G)
    # 種を落とす: 右の掌を滑らせて前へ、指を開くように手首を返す
    TANE = dict(G, look=(-34, -6, 0), chest=(-14, -6, 0), hips_pos=(0, -4.0, -.6), aim_r=(.10, -.42, -1), forearm_r=(26, 0, 0), elbow_r=40, aim_l=(.36, -.30, -1), forearm_l=(74, 0, 0))
    k(8, TANE, 'out_cubic')
    k(14, TANE, look=(-42, -6, 0), chest=(-16, -6, 0), aim_r=(.12, -.36, -1))
    # 沈む: 両手で地の力を掬う
    LOW = dict(BASE, hips=(-20, 0, 0), hips_pos=(0, -7.6, 0), torso=(-18, 0, 0), chest=(-18, 0, 0), look=(-16, 0, 0), foot_r=(4.8, 0, 3.4, -10, 30), foot_l=(-4.6, 0, -3.6, 0, 18), knee_r=28, knee_l=26,
               aim_r=(.34, -1, -.34), forearm_r=(14, 0, 0), aim_l=(-.34, -1, -.34), forearm_l=(14, 0, 0))
    k(21, LOW, 'inout_cubic')
    k(25.4, LOW, hips_pos=(0, -8.6, .3), chest=(-22, 0, 0), aim_r=(.44, -1, -.10), aim_l=(-.44, -1, -.10))
    # 春: 三度の息で伸びる。重い物を肩まで、額まで、天まで
    SPRING = dict(LOW, hips=(-4, 0, 0), torso=(0, 0, 0), chest=(4, 0, 0), foot_r=(4.8, 0, 3.0, 0, 30))
    k(29, SPRING, 'out_cubic', hips_pos=(0, -5.4, -.4), look=(4, 0, 0), aim_r=(.62, -.06, -1), forearm_r=(62, 0, 0), elbow_r=-40, aim_l=(-.62, -.06, -1), forearm_l=(62, 0, 0), elbow_l=-40)
    k(32.5, SPRING, hips_pos=(0, -6.0, -.2), look=(6, 0, 0), aim_r=(.62, -.14, -1), forearm_r=(66, 0, 0), elbow_r=-40, aim_l=(-.62, -.14, -1), forearm_l=(66, 0, 0), elbow_l=-40)
    k(36, SPRING, 'out_cubic', hips_pos=(0, -3.8, 0), chest=(9, 0, 0), look=(16, 0, 0), aim_r=(.58, .62, -.72), forearm_r=(58, 0, 0), elbow_r=-50, aim_l=(-.58, .62, -.72), forearm_l=(58, 0, 0), elbow_l=-50)
    k(39.5, SPRING, hips_pos=(0, -4.4, .1), chest=(8, 0, 0), look=(20, 0, 0), aim_r=(.60, .52, -.76), forearm_r=(64, 0, 0), elbow_r=-50, aim_l=(-.60, .52, -.76), forearm_l=(64, 0, 0), elbow_l=-50)
    TEN = dict(SPRING, hips=(3, 0, 0), hips_pos=(0, -1.2, -.6), torso=(6, 0, 0), chest=(12, 0, 0), look=(32, 0, 0), foot_r=(4.4, 0, 2.6, -14, 26), foot_l=(-4.2, 0, -3.2, 0, 16), knee_r=10, knee_l=8,
               aim_r=(.22, 1, -.12), forearm_r=(16, 0, 0), aim_l=(-.22, 1, -.12), forearm_l=(16, 0, 0))
    k(45, TEN, 'out_cubic')
    # 満開: 閉じた手が、ひと息で割れる
    k(47.2, TEN, 'in_quad', hips_pos=(0, -2.4, -.2), chest=(4, 0, 0), look=(22, 0, 0), aim_r=(.10, .92, -.40), forearm_r=(46, 0, 0), aim_l=(-.10, .92, -.40), forearm_l=(46, 0, 0))
    HANA = dict(TEN, hips_pos=(0, -.6, .2), torso=(9, 0, 0), chest=(20, 0, 0), look=(30, 0, 0), foot_r=(4.4, 0, 2.6, -24, 26), aim_r=(1, .74, .10), forearm_r=(4, 0, 0), aim_l=(-1, .74, .10), forearm_l=(4, 0, 0))
    k(49.4, HANA, 'out_back')
    k(62, HANA, chest=(17, 0, 0), hips_pos=(0, -1.6, .3), foot_r=(4.4, 0, 2.6, -8, 26), look=(26, 0, 0), aim_r=(1, .46, .02), aim_l=(-1, .46, .02))
    # 夏: 花を払い下ろして、根を担ぐ
    NATSU = dict(LOW, hips=(-14, -14, 0), hips_pos=(0, -7.6, -.6), torso=(-10, -4, 0), chest=(-12, -6, 0), look=(0, 0, 0), foot_r=(5.2, 0, 4.4, -6, 34), foot_l=(-4.6, 0, -5.0, 0, 12),
                 aim_r=(.62, -.80, -.40), forearm_r=(40, 0, 0), elbow_r=-50, aim_l=(-.56, -.80, -.56), forearm_l=(40, 0, 0), elbow_l=-50)
    k(68, NATSU, 'inout_cubic')
    k(76, NATSU, hips_pos=(0, -8.4, -.4), chest=(-16, -6, 0))
    KATSUGU = dict(NATSU, hips=(-2, -12, 0), hips_pos=(0, -4.4, .4), torso=(2, -4, 0), chest=(6, -6, 0), look=(10, 0, 0), foot_r=(5.2, 0, 4.4, 0, 34), aim_r=(.56, .20, -.86), forearm_r=(84, 0, 0), elbow_r=-56, aim_l=(-.50, .20, -.92), forearm_l=(84, 0, 0), elbow_l=-56)
    k(80, KATSUGU, 'out_quad', hips_pos=(0, -6.8, 0), chest=(-4, -6, 0), aim_r=(.62, -.34, -.80), forearm_r=(70, 0, 0), aim_l=(-.56, -.34, -.86), forearm_l=(70, 0, 0))
    k(90, KATSUGU)
    k(97, KATSUGU, hips_pos=(0, -4.9, .5), chest=(4, -6, 0), aim_r=(.56, .10, -.88), aim_l=(-.50, .10, -.94))
    # 秋: 左の腰へためて、風を一文字に導く
    TAME = dict(BASE, hips=(-6, 34, 0), hips_pos=(-.8, -5.4, 1.0), torso=(-5, 14, 0), chest=(-6, 30, 0), look=(0, 12, 0), foot_r=(4.4, 0, -2.4, 0, 14), foot_l=(-4.6, 0, 4.0, 0, 44), knee_r=16, knee_l=18,
                aim_r=(-1, -.36, -.34), forearm_r=(30, 0, 0), aim_l=(-.80, -.60, .50), forearm_l=(24, 0, 0))
    k(105, TAME)
    KAZE = dict(TAME, hips=(-3, -34, 0), hips_pos=(.8, -4.0, -.8), torso=(0, -16, 0), chest=(4, -36, -4), look=(8, -20, -4), aim_r=(1, .42, .16), forearm_r=(6, 0, 0), aim_l=(-.50, .30, -.90), forearm_l=(22, 0, 0))
    k(109, KAZE, 'out_cubic')
    k(115, KAZE, hips_pos=(.8, -3.6, -.6), chest=(5, -40, -4), aim_r=(1, .56, .26))
    # 五たび、葉の刃を送る。左右の腕が替わるがわる、低く高く
    R = dict(TAME, hips=(-6, 24, 0), hips_pos=(-.4, -5.2, -1.2), torso=(-6, 12, 0), chest=(-8, 28, 4), look=(2, 2, 0), aim_r=(-.70, -.34, -1), forearm_r=(8, 0, 0), aim_l=(-1, .20, .30), forearm_l=(16, 0, 0))
    L = dict(TAME, hips=(-6, -24, 0), hips_pos=(.4, -5.2, -1.2), torso=(-6, -12, 0), chest=(-8, -28, -4), look=(2, -2, 0), aim_l=(.70, -.34, -1), forearm_l=(8, 0, 0), aim_r=(1, .20, .30), forearm_r=(16, 0, 0))
    for i in range(5):
        t = 121 + 5 * i
        p, up = (R, .50) if i % 2 == 0 else (L, .50)
        s = 1 if i % 2 == 0 else -1
        last = i == 4
        k(t - 2.2, p, hips_pos=(0, -4.0, .2), chest=(0, 10 * s, 0), torso=(0, 4 * s, 0), hips=(-3, 8 * s, 0), aim_r=(.80 if s > 0 else .9, .72 if s > 0 else .1, -.30), aim_l=(-.80 if s < 0 else -.9, .72 if s < 0 else .1, -.30), forearm_r=(26, 0, 0), forearm_l=(26, 0, 0))
        k(t + .4, p, 'in_quad', **(dict(hips_pos=(0, -6.6, -2.0), aim_r=(-.30, -.46, -1), aim_l=(-1, .02, .30)) if last else {}))
        if last: k(t + 1.8, p, 'out_quad', hips_pos=(0, -7.0, -2.2), chest=(-12, 32, 4), aim_r=(-.44, -.60, -1), aim_l=(-1, .10, .36))
    # 冬: 何もかも止まる。立ちのぼる静けさの中で、右の掌に雪をひとひら
    YUKI = dict(BASE, hips=(0, -8, 0), hips_pos=(0, -1.8, .2), torso=(2, -2, 0), chest=(4, -4, 0), look=(22, 4, 0), foot_r=(3.4, 0, 2.4, 0, 24), foot_l=(-3.2, 0, -2.8, 0, 10), knee_r=8, knee_l=8,
                aim_r=(.16, -.06, -1), forearm_r=(30, 0, 0), elbow_r=-64, aim_l=(-.30, -1, .06), forearm_l=(12, 0, 0))
    k(152, YUKI)
    k(161, YUKI, look=(-10, -8, 0), chest=(1, -4, 0), hips_pos=(0, -2.0, .2), aim_r=(.14, -.10, -1), forearm_r=(36, 0, 0))
    k(166, YUKI, look=(-14, -8, 0), chest=(0, -4, 0), hips_pos=(0, -2.1, .2), aim_r=(.14, -.12, -1), forearm_r=(38, 0, 0))
    # 上下の掌が顎のように開き、閉じる
    AGO = dict(YUKI, hips=(-4, -4, 0), hips_pos=(0, -3.6, 1.2), torso=(2, 0, 0), chest=(8, 0, 0), look=(2, 0, 0), foot_r=(4.6, 0, 3.6, 0, 30), foot_l=(-4.2, 0, -3.8, 0, 14), knee_r=20, knee_l=20,
               aim_r=(.34, .96, -.70), forearm_r=(30, 0, 0), aim_l=(-.34, -.86, -.80), forearm_l=(20, 0, 0))
    k(173.6, AGO, 'inout_cubic')
    SHIME = dict(G, hips=(-14, 0, 0), hips_pos=(0, -6.8, -1.8), torso=(-14, 0, 0), chest=(-18, 0, 0), look=(-8, 0, 0), foot_r=(4.6, 0, 3.6, -10, 30), foot_l=(-4.2, 0, -3.8, 0, 14), aim_r=(-.52, .02, -1), aim_l=(.52, -.22, -1), forearm_r=(50, 0, 0), forearm_l=(54, 0, 0))
    k(176, SHIME, 'in_cubic')
    k(178, SHIME, 'out_quad', hips_pos=(0, -7.4, -1.6), chest=(-21, 0, 0))
    k(187, SHIME, hips_pos=(0, -6.6, -1.4), chest=(-17, 0, 0), look=(-12, 0, 0))
    # 手をほどき、片膝をついて芽を囲う
    k(194, G, hips_pos=(0, -3.4, -.4), look=(-10, 0, 0), aim_r=(.40, -.30, -1), aim_l=(-.40, -.30, -1), forearm_r=(30, 0, 0), forearm_l=(30, 0, 0))
    HIZA = dict(BASE, hips=(-16, -4, 0), hips_pos=(0, -6.6, .6), torso=(-16, 0, 0), chest=(-18, -2, 0), look=(-46, -6, 0), foot_r=(3.6, 0, 6.4, -50, 20), foot_l=(-3.6, 0, -5.4, 0, 12), knee_r=8, knee_l=24,
                aim_r=(.16, -.92, -.86), forearm_r=(22, 0, 0), elbow_r=20, aim_l=(-.10, -.92, -.92), forearm_l=(22, 0, 0), elbow_l=20)
    k(206, HIZA)
    k(214, HIZA, hips_pos=(0, -6.9, .5), chest=(-21, -2, 0), aim_r=(.06, -.92, -.86), aim_l=(.04, -.92, -.92))
    k(228, HIZA, hips_pos=(0, -6.7, .5), chest=(-19, -2, 0), aim_r=(.08, -.88, -.88), aim_l=(.02, -.88, -.94), look=(-42, -6, 0))
    k(236, HIZA, look=(-30, -4, 0), chest=(-16, -2, 0), aim_r=(.12, -.86, -.80), aim_l=(-.06, -.86, -.84))
    k(252, END, foot_r=(3.4, 0, 3.0, 0, 28), foot_l=(-3.0, 0, -3.4, 0, 8))
    c.tremble(.7, 80 - O, 100 - O, bones=('chest', 'arm_r', 'arm_l', 'head'))
    c.tremble(1.0, 176 - O, 181 - O, bones=('chest', 'arm_r', 'arm_l', 'head'))
    c.lag(look=-.4, forearm_r=.5, forearm_l=.7)
    # 一人称: 溜めと保ちの間は画面の下。放つ瞬間だけ中へ入る
    for s, d in (('r', 0), ('l', .5)):
        r = s == 'r'
        fan = []
        for i in range(5):
            t, lead = 121 + 5 * i, (i % 2 == 0) == r
            fan += [(t - 2.2, (11.4, 1.0, -10.8), (15.4, -7, -4.4), 60, 'inout_sine'), (t + .8, (2.6, -8.2, -12.6), (9.8, -14, -5), 86, 'in_quad')] if lead else [(t - 2.2, (9.6, -9.6, -10.4), (13.6, -15.4, -3.6), 60, 'inout_sine'), (t + .8, (12.0, -7.8, -9.4), (15.6, -13.6, -2.6), 50, 'in_quad')]
        K = [(4, (3.0, -7.3, -11.8), (9.6, -12.8, -4.8), 0), (8, (4.6, -4.6, -13.6) if r else (5.4, -10.0, -10.4), (11.4, -11.4, -5.4) if r else (11, -15.4, -4), 92 if r else 30, 'out_cubic'), (14, (5.2, -5.6, -13.2) if r else (5.6, -10.6, -10.2), (11.8, -12.4, -5) if r else (11, -16, -4), 96 if r else 30, 'inout_sine'),
             (21, (8.6, -12.2, -9.6), (13, -18, -3), 40, 'inout_cubic'), (25, (9.0, -12.8, -9.2), (13.2, -18.6, -3), 40, 'inout_sine'), (29, (8.4, -8.4, -11.4), (13, -15, -4), -30, 'out_cubic'), (32.5, (8.6, -9.0, -11.2), (13, -15.4, -4), -30, 'inout_sine'), (36, (8.8, -4.4, -11.8), (13.6, -12, -4.6), -40, 'out_cubic'), (39.5, (9.0, -5.2, -11.6), (13.6, -12.6, -4.6), -40, 'inout_sine'),
             (45, (9.2, 2.4, -11.4), (13.4, -7.4, -5), -50, 'out_cubic'), (47.2, (7.2, -.6, -11.6), (12.4, -9.4, -5), -40, 'in_quad'), (49.6 + d, (13.6, 1.6, -9.6), (17, -7.6, -3.4), -60, 'out_back'), (58, (13.8, -1.8, -9.4), (17, -10.6, -3.2), -60, 'inout_sine'),
             (68, (9.2, -12.0, -9.8), (13.4, -18, -3), -40, 'inout_cubic'), (76, (9.4, -12.8, -9.6), (13.6, -18.6, -3), -40, 'inout_sine'), (81, (8.4, -8.6, -11.0), (13, -15, -4), -60, 'out_quad'), (90, (8.8, -7.4, -11.2), (13.4, -14.4, -4), -70, 'inout_sine'), (99, (9.0, -8.2, -11.0), (13.4, -15, -4), -70, 'inout_sine'),
             (105, (-3.6, -8.0, -11.6) if r else (11.6, -11.4, -8.4), (5.8, -13.6, -4.6) if r else (15, -17, -2), 80 if r else 40, 'inout_sine'), (109, (11.8, -3.6, -10.6) if r else (9.8, -8.8, -10.8), (15.6, -10.6, -4) if r else (14, -15, -4), 70, 'out_cubic'), (115, (12.4, -2.8, -10.2) if r else (10, -9.2, -10.6), (16, -10, -4) if r else (14, -15.4, -4), 70, 'inout_sine'),
             *fan, (145, (8.6, -10.6, -10.6), (13, -16.4, -3.6), 60, 'inout_sine'),
             (154, (5.4, -7.2, -13.0) if r else (10.6, -13.6, -8), (11.4, -13.8, -5) if r else (14, -20, -2), -84 if r else 40, 'inout_sine'), (166, (5.2, -7.8, -12.6) if r else (10.6, -13.8, -8), (11.2, -14.2, -5) if r else (14, -20, -2), -88 if r else 40, 'inout_sine'),
             (173.6, (7.8, 1.6, -11.6) if r else (7.6, -10.8, -11.4), (12.8, -8, -5) if r else (12.6, -16.6, -4.4), -60 if r else -50, 'inout_cubic'), (176, (3.0, -5.2, -13.0) if r else (3.2, -7.2, -13.0), (9.8, -11.4, -5) if r else (9.8, -13.4, -5), 60 if r else -30, 'in_cubic'), (178, (3.1, -5.8, -12.8) if r else (3.3, -7.8, -12.8), (9.8, -12, -5) if r else (9.8, -14, -5), 60 if r else -30, 'out_quad'),
             (187, (3.2, -6.8, -12.4) if r else (3.4, -8.6, -12.4), (10, -13, -5) if r else (10, -14.8, -5), 50 if r else -30, 'inout_sine'), (194, (8.2, -9.6, -11), (12.8, -16, -4), 20, 'inout_sine'), (207, (5.6, -8.0, -12.2), (11, -14.8, -5), -20, 'inout_sine'), (215, (4.6, -8.4, -12.0), (10.6, -15.2, -5), -26, 'inout_sine'), (230, (4.8, -8.6, -11.8), (10.6, -15.4, -5), -26, 'inout_sine')]
        fp(c, s, *[(q[0] - O, *q[1:]) for q in K], off(248 - O))
    c.cam(rot=[[0, 0, 0, 0], [10, -1.0, 0, 0, 'inout_sine'], [21, -2.4, 0, 0, 'inout_sine'], [25, 1.6, 0, 0, 'out_cubic'], [32, 1.4, 0, .6, 'out_cubic'], [41, 2.0, 0, 0, 'out_cubic'], [43.4, 0, 0, 0, 'in_quad'], [46, 2.6, 0, 0, 'out_back'], [60, .6, 0, 0, 'inout_sine'], [74, -1.6, 0, 0, 'inout_sine'], [86, .8, 0, 0, 'inout_sine'],
                [101, 0, 1.8, 1.2, 'inout_sine'], [105, .4, -2.2, -1.8, 'out_cubic'], [113, 0, -1.0, -1.0, 'inout_sine'], [117.6, 0, 1.0, 1.0, 'in_quad'], [122.6, 0, -1.0, -1.0, 'inout_sine'], [127.6, 0, 1.0, 1.0, 'inout_sine'], [132.6, 0, -1.0, -1.0, 'inout_sine'], [138, -.8, .8, .8, 'inout_sine'], [150, 0, 0, 0, 'inout_sine'],
                [169.6, 1.4, 0, 0, 'inout_sine'], [172, -2.4, 0, 0, 'in_cubic'], [175, .6, 0, .5, 'out_quad'], [182, 0, 0, 0, 'inout_sine'], [202, -1.6, 0, 0, 'inout_sine'], [226, -1.2, 0, 0, 'inout_sine'], [244, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, 0, 0], [17, 0, -2.0, 0, 'inout_sine'], [21, 0, -2.6, 0, 'inout_sine'], [41, 0, .6, 0, 'out_cubic'], [64, 0, -1.8, 0, 'inout_sine'], [86, 0, 0, 0, 'inout_sine'], [190, 0, 0, 0, 'linear'], [202, 0, -4.0, -.6, 'inout_sine'], [228, 0, -3.8, -.6, 'inout_sine'], [244, 0, 0, 0, 'inout_sine']])
    c.ev([25 - O, 'fx:core/step_dust@root'], [48 - O, 'sound:taijutsu.whoosh_heavy'], [107 - O, 'sound:taijutsu.whoosh_heavy'], [175.8 - O, 'fx:core/step_dust@root'], [176 - O, 'shake:0.5'])
    return c



# ---------------------------------------------------------------- 樹獅子・青嵐
def shishimai():
    """獅子舞の舞い手。地に手をついて呼び(3)、手を合わせて頭を噛ませ(16)、腕で獅子を右(30)・左(40)へ振り、両の掌を顎のように噛み合わせる(50)。
    大きく伸び上がり、足を踏み出し首を回して見得(63)。葉の嵐と一緒に両袖を払う(74)。クリップは放った 3 tick 後から"""
    O = 3
    c = cast('shishimai', 92 - O, fade=(2, 8))
    k = lambda t, p, e='inout_sine', **kw: c.key(t - O, p, ease=e, **kw)
    LOW = dict(BASE, hips=(-22, 0, 0), hips_pos=(0, -7.4, 1.0), torso=(-20, 0, 0), chest=(-22, 0, 0), look=(20, 0, 0), foot_r=(4.6, 0, 3.6, -10, 28), foot_l=(-4.2, 0, -3.4, 0, 14), knee_r=26, knee_l=24,
               aim_r=(.26, -1, -.62), forearm_r=(8, 0, 0), aim_l=(-.26, -1, -.62), forearm_l=(8, 0, 0))
    c.key(0, LOW)
    k(6, LOW, hips_pos=(0, -7.9, 1.0), chest=(-26, 0, 0), look=(26, 0, 0))
    # 背で獅子が立つ。振り向かず、手を合わせて頭を垂れる
    REI = dict(GASSHOU, hips=(-10, 0, 0), hips_pos=(0, -5.2, -.4), torso=(-10, 0, 0), chest=(-14, 0, 0), look=(-30, 0, 0))
    k(13, REI, 'inout_cubic', look=(-18, 0, 0), hips_pos=(0, -4.4, -.4))
    k(16.4, REI, 'in_quad', hips_pos=(0, -6.0, -.2), chest=(-18, 0, 0), look=(-38, 0, 0))
    k(19, REI, 'out_quad', hips_pos=(0, -5.0, -.4), look=(-26, 0, 0))
    # 右へ振る
    MIGI = dict(BASE, hips=(-6, -30, 0), hips_pos=(.8, -5.2, -1.0), torso=(-4, -14, 0), chest=(-4, -34, -6), look=(4, 14, -4), foot_r=(4.8, 0, 3.6, 0, 40), foot_l=(-4.4, 0, -3.8, 0, 10), knee_r=20, knee_l=18,
                aim_r=(1, .10, -.50), forearm_r=(10, 0, 0), aim_l=(-.10, .44, -1), forearm_l=(46, 0, 0), elbow_l=-30)
    HIDARI = dict(BASE, hips=(-6, 30, 0), hips_pos=(-.8, -5.2, -1.0), torso=(-4, 14, 0), chest=(-4, 34, 6), look=(4, -14, 4), foot_r=(4.4, 0, -3.4, 0, 12), foot_l=(-4.8, 0, 3.8, 0, 40), knee_r=18, knee_l=20,
                  aim_l=(-1, .10, -.50), forearm_l=(10, 0, 0), aim_r=(.10, .44, -1), forearm_r=(46, 0, 0), elbow_r=30)
    k(25, MIGI, hips_pos=(-.6, -2.6, .4), hips=(0, 16, 0), chest=(6, 26, 4), look=(12, 0, 0), aim_r=(-.40, .86, -.70), forearm_r=(36, 0, 0), aim_l=(-.70, .60, -.60), forearm_l=(26, 0, 0), foot_r=(4.8, 1.6, 2.4, 16, 34))
    k(30, MIGI, 'in_quad')
    k(32, MIGI, 'out_quad', hips_pos=(1.0, -5.8, -1.2), chest=(-6, -40, -8))
    # 左へ振る
    k(36, HIDARI, hips_pos=(.6, -2.6, .4), hips=(0, -16, 0), chest=(6, -26, -4), look=(12, 0, 0), aim_l=(.40, .86, -.70), forearm_l=(36, 0, 0), aim_r=(.70, .60, -.60), forearm_r=(26, 0, 0), foot_l=(-4.8, 1.6, 2.6, 16, 34), foot_r=(4.4, 0, -2.0, 0, 12))
    k(40, HIDARI, 'in_quad')
    k(42, HIDARI, 'out_quad', hips_pos=(-1.0, -5.8, -1.2), chest=(-6, 40, 8))
    # 掌の顎。上下に開いて、がちり
    AKU = dict(BASE, hips=(-2, 0, 0), hips_pos=(0, -3.6, 1.0), torso=(4, 0, 0), chest=(10, 0, 0), look=(4, 0, 0), foot_r=(4.6, 0, 3.4, 0, 30), foot_l=(-4.6, 0, -3.8, 0, 14), knee_r=20, knee_l=20,
               aim_r=(.30, 1, -.60), forearm_r=(22, 0, 0), aim_l=(-.30, -.80, -.90), forearm_l=(16, 0, 0))
    k(47.4, AKU, 'inout_cubic')
    KAMI = dict(GASSHOU, hips=(-14, 0, 0), hips_pos=(0, -6.4, -2.2), torso=(-12, 0, 0), chest=(-14, 0, 0), look=(4, 0, 0), foot_r=(4.8, 0, 3.8, 0, 30), aim_r=(-.40, .10, -1), forearm_r=(34, 0, 0), aim_l=(.40, -.20, -1), forearm_l=(38, 0, 0))
    k(50, KAMI, 'in_cubic')
    k(52, KAMI, 'out_quad', hips_pos=(0, -7.0, -2.0), chest=(-17, 0, 0))
    # 伸び上がり、首をぐるりと回して、足を踏んで見得
    k(57, AKU, 'inout_cubic', hips_pos=(0, -1.4, .4), hips=(4, 0, 0), chest=(16, 0, 0), look=(26, 26, -14), foot_r=(4.6, 3.2, 1.8, 18, 28), aim_r=(.70, .90, -.20), forearm_r=(30, 0, 0), aim_l=(-.80, .76, -.10), forearm_l=(30, 0, 0))
    MIE = dict(BASE, hips=(-6, -26, 0), hips_pos=(0, -6.6, -1.4), torso=(-2, -10, 0), chest=(6, -14, 0), look=(2, 34, 12), foot_r=(5.4, 0, 6.2, 0, 40), foot_l=(-5.0, 0, -5.0, 0, 20), knee_r=26, knee_l=16,
               aim_r=(.34, .50, -1), forearm_r=(6, 0, 0), aim_l=(-1, .62, .36), forearm_l=(66, 0, 0), elbow_l=-60)
    k(60.4, MIE, 'inout_sine', hips_pos=(0, -3.0, -.6), look=(-10, -30, -16), foot_r=(5.4, 2.4, 5.4, 12, 40), aim_r=(.90, .30, -.60), forearm_r=(40, 0, 0))
    k(63, MIE, 'in_cubic')
    k(64.6, MIE, 'out_quad', hips_pos=(0, -7.2, -1.6), chest=(8, -15, 0), look=(4, 36, 14))
    k(72, MIE, hips_pos=(0, -7.0, -1.6), chest=(8, -15, 0), look=(4, 36, 14))
    # 袖を払って風にする
    HARAU = dict(MIE, hips=(0, -6, 0), hips_pos=(0, -3.4, -.4), torso=(4, 0, 0), chest=(12, 0, 0), look=(16, 6, 0), aim_r=(1, .36, .10), forearm_r=(4, 0, 0), aim_l=(-1, .36, .10), forearm_l=(4, 0, 0))
    k(75.4, HARAU, 'out_back')
    k(82, HARAU, hips_pos=(0, -2.8, -.2), aim_r=(1, .02, .06), aim_l=(-1, .02, .06), look=(12, 2, 0))
    k(92, END, foot_r=(3.4, 0, 3.0, 0, 28), foot_l=(-3.0, 0, -3.4, 0, 8))
    c.tremble(.9, 63 - O, 68 - O, bones=('chest', 'arm_r', 'arm_l', 'head'))
    c.lag(look=-.3, forearm_r=.5, forearm_l=.6)
    for s in 'rl':
        r = s == 'r'
        K = [(3, (6.2, -10.2, -11.8), (11.6, -16.4, -4.4), 20), (9, (6.4, -11.4, -11.4), (11.8, -17.6, -4.2), 20, 'inout_sine'), (14, (3.0, -8.4, -11.6), (9.6, -14.0, -4.8), 0, 'inout_cubic'), (20, (3.0, -8.8, -11.4), (9.6, -14.4, -4.8), 0, 'inout_sine'),
             (25, (4.4, .2, -12.0) if r else (11.0, -3.0, -10.6), (10.6, -8.6, -5) if r else (15, -10.6, -4), 40, 'inout_sine'), (30.4, (12.6, -5.2, -10.2) if r else (4.4, -6.4, -12.2), (16.2, -12, -4) if r else (10.6, -13.0, -5), 80 if r else 30, 'in_quad'),
             (36, (11.0, -3.0, -10.6) if r else (4.4, .2, -12.0), (15, -10.6, -4) if r else (10.6, -8.6, -5), 40, 'inout_sine'), (40.4, (4.4, -6.4, -12.2) if r else (12.6, -5.2, -10.2), (10.6, -13.0, -5) if r else (16.2, -12, -4), 30 if r else 80, 'in_quad'),
             (47.4, (7.6, 1.8, -11.6) if r else (7.4, -10.6, -11.4), (12.6, -8, -5) if r else (12.6, -16.4, -4.4), -60 if r else -50, 'inout_cubic'), (50, (3.0, -4.6, -13.2) if r else (3.2, -6.8, -13.2), (9.8, -11, -5) if r else (9.8, -13, -5), 60 if r else -30, 'in_cubic'), (52, (3.1, -5.2, -12.9) if r else (3.3, -7.4, -12.9), (9.8, -11.6, -5) if r else (9.8, -13.6, -5), 60 if r else -30, 'out_quad'),
             (57.6, (11.2, 1.4, -10.4), (15.2, -8, -4.4), -30, 'inout_cubic'), (63.4, (6.8, -6.0, -13.4) if r else (13.2, -2.4, -8.6), (12.4, -13, -5.0) if r else (17, -10.6, -2.8), 86 if r else -40, 'in_cubic'), (72, (7.0, -6.4, -13.1) if r else (13.4, -2.9, -8.4), (12.5, -13.4, -5.0) if r else (17, -11, -2.8), 86 if r else -40, 'inout_sine'),
             (75.6, (13.8, -1.0, -9.6), (17, -9.6, -3.4), -50, 'out_back'), (81, (13.8, -4.4, -9.2), (17, -12.4, -3.2), -50, 'inout_sine')]
        fp(c, s, *[(q[0] - O, *q[1:]) for q in K], off(89 - O))
    c.cam(rot=[[0, 0, 0, 0], [6, .8, 0, 0, 'inout_sine'], [13, -1.8, 0, 0, 'in_quad'], [18, 0, 0, 0, 'out_quad'], [22, .4, -1.0, -1.2, 'inout_sine'], [27.4, 0, 1.6, 2.0, 'in_quad'], [33, .4, 1.0, 1.0, 'inout_sine'], [37.4, 0, -1.6, -2.0, 'in_quad'], [44, .8, 0, 0, 'inout_sine'], [47.2, -2.6, 0, 0, 'in_cubic'], [50, .4, 0, 0, 'out_quad'], [54, 1.8, 1.2, 0, 'inout_sine'], [60, -1.4, 0, 2.2, 'in_cubic'], [68, -1.0, 0, 2.0, 'inout_sine'], [72.6, 1.6, 0, 0, 'out_back'], [84, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, 0, 0], [13.4, 0, -1.6, 0, 'in_quad'], [20, 0, 0, 0, 'inout_sine'], [47, 0, -1.6, -.4, 'in_quad'], [54, 0, .8, 0, 'inout_sine'], [60, 0, -2.0, -.4, 'in_cubic'], [70, 0, -2.0, -.4, 'linear'], [80, 0, 0, 0, 'inout_sine']])
    c.ev([30 - O, 'sound:taijutsu.whoosh_heavy'], [40 - O, 'sound:taijutsu.whoosh_heavy'], [62.8 - O, 'fx:core/step_dust@root'], [63 - O, 'shake:0.4'], [74 - O, 'sound:taijutsu.whoosh_heavy'])
    return c


# ---------------------------------------------------------------- 蔓縛り
def tsuruhiki():
    """蔓引き。片膝を落として掌で地を叩き(3)、土の中の蔓を握りしめ(6)、綱のようにひねって引き上げる(10)。
    肩ごしに引いたまま二度しぼり(15・20)、ぱっと放す(24)。クリップは放った 2 tick 後から"""
    O = 2
    c = cast('tsuruhiki', 32 - O, fade=(2, 7))
    k = lambda t, p, e='inout_sine', **kw: c.key(t - O, p, ease=e, **kw)
    TATAKU = dict(BASE, hips=(-26, 12, 0), hips_pos=(.6, -8.4, -1.2), torso=(-20, 8, 0), chest=(-20, 14, 0), look=(24, -10, 0), foot_r=(4.4, 0, -4.2, 0, 14), foot_l=(-4.8, 0, 4.2, 0, 34), knee_r=26, knee_l=24,
                  aim_r=(.12, -1, -.66), forearm_r=(4, 0, 0), aim_l=(-.72, -.70, .30), forearm_l=(44, 0, 0), elbow_l=-30)
    c.key(0, TATAKU, hips_pos=(.4, -5.6, -.6), chest=(-10, 6, 0), aim_r=(.30, .20, -1), forearm_r=(50, 0, 0))
    k(3.4, TATAKU, 'in_quad')
    k(6, TATAKU, 'out_quad', hips_pos=(.6, -8.8, -1.0), chest=(-23, 16, 0), forearm_r=(16, 0, 0))
    # 綱を引く: 腰を切り、肘から後ろへ。左手が添う
    HIKU = dict(BASE, hips=(2, -38, 0), hips_pos=(1.0, -5.6, 2.0), torso=(2, -12, 0), chest=(6, -26, -4), look=(0, 44, 2), foot_r=(5.4, 0, -4.8, 0, 6), foot_l=(-3.6, 0, 5.2, 0, 34), knee_r=26, knee_l=8,
                aim_r=(.92, -.10, .36), forearm_r=(104, 0, 0), elbow_r=-30, aim_l=(.20, -.24, -1), forearm_l=(40, 0, 0), elbow_l=20)
    k(10, HIKU, 'out_back')
    k(13, HIKU, hips_pos=(1.0, -5.0, 1.6), chest=(4, -22, -4))
    k(15, HIKU, 'in_quad', hips_pos=(1.2, -6.4, 2.6), chest=(9, -30, -5), aim_r=(.90, -.02, .50), forearm_r=(112, 0, 0))
    k(18, HIKU, hips_pos=(1.0, -5.2, 1.8), chest=(4, -23, -4))
    k(20, HIKU, 'in_quad', hips_pos=(1.3, -6.7, 2.8), chest=(10, -32, -5), aim_r=(.88, .02, .56), forearm_r=(116, 0, 0))
    k(24, HIKU, 'out_cubic', hips=(-2, -16, 0), hips_pos=(.2, -3.2, .2), chest=(2, -8, 0), look=(4, 18, 0), aim_r=(.90, -.10, -.60), forearm_r=(10, 0, 0), aim_l=(-.30, -.80, -.50), forearm_l=(26, 0, 0))
    k(32, END, foot_r=(3.4, 0, -3.0, 0, 8), foot_l=(-3.0, 0, 3.4, 0, 28))
    c.tremble(.7, 11 - O, 21 - O, bones=('chest', 'arm_r', 'arm_l'))
    c.lag(look=-.3, forearm_r=.4, forearm_l=.6)
    fp(c, 'r', (0, (6.4, -3.0, -12.4), (12.0, -11.0, -5), 20), (3.4 - O, (4.6, -11.6, -13.0), (10.6, -17.4, -5), 10, 'in_quad'), (6 - O, (4.8, -12.0, -12.4), (10.8, -17.8, -4.8), -30, 'out_quad'), (10 - O, (6.8, -5.4, -9.6), (13.4, -12.6, -2.6), -80, 'out_back'), (13 - O, (6.6, -6.0, -10.0), (13.2, -13.0, -3.0), -80, 'inout_sine'), (15 - O, (7.4, -5.2, -8.8), (13.8, -12.4, -2.0), -90, 'in_quad'), (18 - O, (6.7, -6.0, -9.8), (13.3, -13.0, -2.8), -80, 'inout_sine'), (20 - O, (7.6, -5.0, -8.6), (14, -12.2, -1.8), -94, 'in_quad'), (24 - O, (9.4, -8.0, -11.6), (14.2, -14.8, -4), 30, 'out_cubic'), off(29 - O))
    fp(c, 'l', (0, (10.6, -13.6, -8), (14, -20, -2), 40), (6 - O, (10.4, -13.4, -8.2), (14, -20, -2), 40, 'inout_sine'), (10 - O, (3.0, -8.4, -13.0), (9.6, -14.6, -5), -40, 'out_back'), (13 - O, (3.0, -8.8, -13.2), (9.6, -15.0, -5), -40, 'inout_sine'), (15 - O, (3.2, -7.8, -12.4), (9.8, -14.2, -4.6), -46, 'in_quad'), (18 - O, (3.0, -8.8, -13.0), (9.6, -15.0, -5), -40, 'inout_sine'), (20 - O, (3.3, -7.6, -12.2), (9.9, -14.0, -4.6), -48, 'in_quad'), (24 - O, (9.8, -10.2, -10.4), (14, -16.8, -4), 20, 'out_cubic'), off(28 - O))
    c.cam(rot=[[0, 0, 0, 0], [1.6, -2.2, 0, 0, 'in_quad'], [4, -1.4, 0, 0, 'out_quad'], [8, 1.6, 1.0, 1.4, 'out_back'], [13, 1.0, .8, 1.0, 'inout_sine'], [18, 1.4, 1.0, 1.4, 'in_quad'], [24, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, 0, 0], [1.6, 0, -2.4, 0, 'in_quad'], [4, 0, -2.6, 0, 'out_quad'], [8, 0, -.4, .8, 'out_back'], [18, 0, -.6, .9, 'inout_sine'], [24, 0, 0, 0, 'inout_sine']])
    c.ev([3.2 - O, 'fx:core/step_dust@root'], [9 - O, 'sound:taijutsu.whoosh_heavy'])
    return c


# ---------------------------------------------------------------- 樹槍
def jusou():
    """樹槍。腰だめの両掌を、踏みこんで真正面へ突き出す(2)。枝の重みを両腕でこらえ(〜7)、掌を左右へ押しひらいて芽吹かせ(9)、
    拳を握って手前へ引き裂く(16)。クリップは放った 1 tick 後から"""
    O = 1
    c = cast('jusou', 32 - O, fade=(1, 8))
    k = lambda t, p, e='inout_sine', **kw: c.key(t - O, p, ease=e, **kw)
    TSUKU = dict(BASE, hips=(-14, 0, 0), hips_pos=(0, -6.2, -3.0), torso=(-10, 0, 0), chest=(-8, 0, 0), look=(12, 0, 0), foot_r=(4.4, 0, 5.6, 0, 26), foot_l=(-4.6, 0, -5.0, 0, 8), knee_r=10, knee_l=26,
                 aim_r=(-.10, .06, -1), forearm_r=(3, 0, 0), aim_l=(.10, .06, -1), forearm_l=(3, 0, 0))
    c.key(0, TSUKU, hips_pos=(0, -4.6, .4), hips=(-4, 0, 0), chest=(4, 0, 0), look=(4, 0, 0), aim_r=(.46, -.80, .30), forearm_r=(96, 0, 0), aim_l=(-.46, -.80, .30), forearm_l=(96, 0, 0))
    k(2.2, TSUKU, 'in_quad')
    k(4, TSUKU, 'out_quad', hips_pos=(0, -6.8, -2.0), chest=(-5, 0, 0), forearm_r=(12, 0, 0), forearm_l=(12, 0, 0))
    k(7, TSUKU, hips_pos=(0, -6.6, -2.2), chest=(-6, 0, 0), forearm_r=(10, 0, 0), forearm_l=(10, 0, 0))
    HIRAKU = dict(TSUKU, hips=(-8, 0, 0), hips_pos=(0, -5.4, -1.8), torso=(-4, 0, 0), chest=(4, 0, 0), look=(10, 0, 0), aim_r=(.62, .22, -1), forearm_r=(6, 0, 0), aim_l=(-.62, .22, -1), forearm_l=(6, 0, 0))
    k(9.6, HIRAKU, 'out_back')
    k(13.4, HIRAKU, hips_pos=(0, -5.0, -2.2), chest=(2, 0, 0), aim_r=(.56, .26, -1), aim_l=(-.56, .26, -1))
    SAKU = dict(TSUKU, hips=(0, 0, 0), hips_pos=(0, -6.0, 1.0), torso=(4, 0, 0), chest=(14, 0, 0), look=(4, 0, 0), aim_r=(1, -.30, .20), forearm_r=(104, 0, 0), elbow_r=-20, aim_l=(-1, -.30, .20), forearm_l=(104, 0, 0), elbow_l=-20)
    k(16.2, SAKU, 'in_cubic')
    k(18, SAKU, 'out_quad', hips_pos=(0, -6.6, 1.5), chest=(17, 0, 0))
    k(22, SAKU, hips_pos=(0, -5.4, 1.0), chest=(10, 0, 0), forearm_r=(88, 0, 0), forearm_l=(88, 0, 0))
    k(32, END, foot_r=(3.4, 0, 3.0, 0, 26), foot_l=(-3.0, 0, -3.4, 0, 8))
    c.tremble(.9, 3 - O, 8 - O, bones=('chest', 'arm_r', 'arm_l', 'head'))
    c.lag(look=-.3, forearm_r=.4, forearm_l=.5)
    for s in 'rl':
        r = s == 'r'
        z = 0 if r else 60
        K = [(1, (8.2, -10.8, -8.6), (13.0, -16.6, -2.4), 40), (2.2, (2.9, -6.2, -15.6), (9.8, -12.6, -6), z, 'in_quad'), (4, (3.1, -6.6, -14.4), (10, -13, -5.4), z, 'out_quad'), (7, (3.1, -6.5, -14.6), (10, -12.9, -5.5), z, 'inout_sine'),
             (9.6, (8.8, -4.8, -13.4), (13.6, -12, -5), 60, 'out_back'), (13.4, (8.4, -4.6, -13.8), (13.4, -11.8, -5.2), 60, 'inout_sine'), (16.2, (10.8, -7.4, -8.6), (15.4, -13.6, -2.4), -60, 'in_cubic'), (18, (11.2, -7.8, -8.2), (15.8, -14, -2.2), -60, 'out_quad'), (22, (10.6, -9.4, -8.8), (15, -15.6, -2.6), -50, 'inout_sine')]
        fp(c, s, *[(max(0, q[0] - O), *q[1:]) for q in K], off(28 - O))
    c.cam(rot=[[0, 0, 0, 0], [1.2, -2.0, 0, 0, 'in_quad'], [3.4, .6, 0, 0, 'out_quad'], [6, 0, 0, 0, 'inout_sine'], [8.8, 1.2, 0, 0, 'out_back'], [12.4, .8, 0, 0, 'inout_sine'], [15.2, -1.8, 0, 0, 'in_cubic'], [18, 1.0, 0, 0, 'out_quad'], [25, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, 0, 0], [1.2, 0, -.6, -1.8, 'in_quad'], [3.4, 0, -.6, .6, 'out_quad'], [12.4, 0, 0, 0, 'inout_sine'], [15.2, 0, -.6, 1.4, 'in_cubic'], [25, 0, 0, 0, 'inout_sine']])
    c.ev([2 - O, 'fx:core/step_dust@root'], [2 - O, 'shake:0.3'], [16 - O, 'sound:taijutsu.whoosh_heavy'])
    return c


# ---------------------------------------------------------------- 種子爆弾
def tanemaki():
    """種まき。左の掌に受けた種を右手が掬い、下から弧を描いて撒く(2.5)。手はそのまま天へ抜け、指をほどく(6)。
    満ちるのを待って半身で見守り(〜18)、耳もとで手をぱちんと払う。クリップは放った 1 tick 後から"""
    O = 1
    c = cast('tanemaki', 24 - O, fade=(1, 7))
    k = lambda t, p, e='inout_sine', **kw: c.key(t - O, p, ease=e, **kw)
    SUKU = dict(BASE, hips=(-10, 34, 0), hips_pos=(-.4, -5.0, 1.4), torso=(-8, 12, 0), chest=(-10, 24, 4), look=(2, -40, 0), foot_r=(4.6, 0, 4.4, 0, 40), foot_l=(-4.0, 0, -3.8, 0, 12), knee_r=20, knee_l=24,
                aim_r=(-.20, -.80, .30), forearm_r=(28, 0, 0), aim_l=(-.10, -.30, -1), forearm_l=(60, 0, 0), elbow_l=30)
    c.key(0, SUKU)
    MAKU = dict(BASE, hips=(-6, -26, 0), hips_pos=(.6, -4.6, -2.2), torso=(-2, -12, 0), chest=(4, -28, -4), look=(4, 32, 4), foot_r=(4.4, 0, 4.8, 0, 26), foot_l=(-4.2, 0, -4.8, 0, 12), knee_r=14, knee_l=22,
                aim_r=(.16, .10, -1), forearm_r=(8, 0, 0), aim_l=(-.80, -.50, .40), forearm_l=(44, 0, 0))
    k(2.6, MAKU, 'in_quad')
    k(6, MAKU, 'out_cubic', hips_pos=(.6, -3.2, -2.4), chest=(12, -32, -8), look=(12, 34, 6), aim_r=(.46, .86, -.60), forearm_r=(14, 0, 0), aim_l=(-.90, -.40, .50))
    MATSU = dict(MAKU, hips=(-2, -34, 0), hips_pos=(.2, -3.6, -.8), chest=(4, -26, -2), look=(-4, 50, 0), aim_r=(.70, .06, -.80), forearm_r=(70, 0, 0), elbow_r=-20, aim_l=(-.50, -.86, -.10), forearm_l=(36, 0, 0))
    k(11, MATSU)
    k(17, MATSU, hips_pos=(.2, -3.9, -.7), look=(-6, 50, 0), aim_r=(.70, .02, -.80))
    k(24, END, foot_r=(3.4, 0, 3.0, 0, 28), foot_l=(-3.0, 0, -3.4, 0, 8))
    c.lag(look=-.3, forearm_r=.6, forearm_l=.6)
    fp(c, 'r', (0, (4.0, -13.6, -9.6), (11.4, -18, -3), 40), (2.6 - O, (4.4, -5.6, -15.0), (11, -12.4, -5.6), -20, 'in_quad'), (6 - O, (8.2, 1.4, -12.6), (12.6, -8, -5), -50, 'out_cubic'), (11 - O, (9.4, -8.6, -11.2), (13.8, -15, -4), -30, 'inout_sine'), (17 - O, (9.6, -9.4, -10.8), (14, -15.8, -4), -30, 'inout_sine'), off(21 - O))
    fp(c, 'l', (0, (4.4, -8.6, -12.0), (10.6, -14.6, -5), 84), (2.6 - O, (9.8, -12.4, -9.4), (14, -18.4, -3), 50, 'in_quad'), (6 - O, (11, -14, -8), (14, -20, -2), 40, 'out_cubic'), off(10 - O))
    c.cam(rot=[[0, 0, 0, 0], [1.4, 0, .8, 1.0, 'in_quad'], [4.6, 1.4, -.6, -.8, 'out_cubic'], [12, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [1.4, 0, -.8, -.6, 'in_quad'], [5, 0, .4, 0, 'out_cubic'], [12, 0, 0, 0, 'inout_sine']])
    c.ev([2 - O, 'sound:taijutsu.whoosh_heavy'])
    return c


def horidashi():
    """木彫り。斜め前に立った丸太へ、右の手刀を外へ(13)、左の手刀を外へ(19)、両の手刀を頭上から真下へ(25)。三打ちはどれも一拍止まる。
    彫り上がった像と向き合い、同じ息で胸を張り(35)、拳を打ち合わせる(43)。クリップは放った 1 tick 後から"""
    O = 1
    c = cast('horidashi', 56 - O, fade=(2, 9))
    k = lambda t, p, e='inout_sine', **kw: c.key(t - O, p, ease=e, **kw)
    # 右手を左の耳もとへ引く
    A0 = dict(BASE, hips=(-6, 22, 0), hips_pos=(-.4, -4.6, .4), torso=(-6, 10, 0), chest=(-6, 24, 4), look=(2, -34, 0), foot_r=(4.4, 0, 2.6, 0, 26), foot_l=(-4.6, 0, -3.0, 0, 20), knee_r=20, knee_l=22,
              aim_r=(-.74, .34, -.74), forearm_r=(96, 0, 0), elbow_r=-20, aim_l=(-.30, -.60, -1), forearm_l=(70, 0, 0), elbow_l=26)
    c.key(0, dict(BASE, hips_pos=(0, -3.4, 0), chest=(-8, 4, 0), look=(-4, 0, 0), foot_r=(4.4, 0, 2.6, 0, 26), foot_l=(-4.4, 0, -3.0, 0, 18), aim_r=(-.50, -.10, -1), forearm_r=(60, 0, 0), elbow_r=26, aim_l=(.50, -.10, -1), forearm_l=(60, 0, 0), elbow_l=26))
    k(8, A0, 'out_cubic')
    k(11, A0, chest=(-7, 28, 4), aim_r=(-.80, .42, -.66))
    A1 = dict(A0, hips=(-4, -18, 0), hips_pos=(.8, -5.0, 0), torso=(-3, -8, 0), chest=(-2, -26, -5), look=(4, 30, 4), aim_r=(1, -.12, .16), forearm_r=(3, 0, 0), elbow_r=0, aim_l=(-.62, -.34, -.80), forearm_l=(84, 0, 0))
    k(13, A1, 'in_cubic')
    k(15.4, A1, hips_pos=(.8, -5.3, .1))
    # 左: 右の耳もとから返す
    B0 = dict(A1, chest=(-5, -32, -4), look=(2, 36, 0), hips_pos=(.4, -4.5, .3), aim_r=(.62, -.46, -.70), forearm_r=(70, 0, 0), aim_l=(.76, .40, -.70), forearm_l=(98, 0, 0), elbow_l=-20)
    k(17, B0, 'out_quad')
    B1 = dict(A0, hips=(-4, 18, 0), hips_pos=(-.8, -5.0, 0), torso=(-3, 8, 0), chest=(-2, 28, 5), look=(4, -30, -4), aim_l=(-1, -.12, .16), forearm_l=(3, 0, 0), elbow_l=0, aim_r=(.62, -.34, -.80), forearm_r=(84, 0, 0))
    k(19, B1, 'in_cubic')
    k(21, B1, hips_pos=(-.8, -5.3, .1))
    # 両手: 頭の上で刃を合わせ、腰ごと落とす
    C0 = dict(BASE, hips=(4, 0, 0), hips_pos=(0, -.8, -.4), torso=(6, 0, 0), chest=(12, 0, 0), look=(10, 0, 0), foot_r=(4.6, 0, 2.0, -16, 26), foot_l=(-4.6, 0, -2.6, 0, 20), knee_r=10, knee_l=8,
              aim_r=(-.16, 1, .10), forearm_r=(40, 0, 0), elbow_r=-30, aim_l=(.16, 1, .10), forearm_l=(40, 0, 0), elbow_l=-30)
    k(23.4, C0, 'out_quad')
    C1 = dict(BASE, hips=(-18, 0, 0), hips_pos=(0, -7.8, -.6), torso=(-12, 0, 0), chest=(-14, 0, 0), look=(8, 0, 0), foot_r=(5.4, 0, 2.6, 0, 32), foot_l=(-5.4, 0, -3.0, 0, 28), knee_r=34, knee_l=34,
              aim_r=(.40, -.86, -.62), forearm_r=(4, 0, 0), aim_l=(-.40, -.86, -.62), forearm_l=(4, 0, 0))
    k(25.2, C1, 'in_cubic')
    k(29, C1, hips_pos=(0, -8.2, -.6), chest=(-16, 0, 0))
    # 像と同じ息で起きる
    D = dict(BASE, hips=(2, 0, 0), hips_pos=(0, -2.6, .2), torso=(5, 0, 0), chest=(15, 0, 0), look=(8, 0, 0), foot_r=(5.0, 0, 1.8, 0, 30), foot_l=(-5.0, 0, -2.4, 0, 26), knee_r=16, knee_l=14,
             aim_r=(.92, -.62, .34), forearm_r=(46, 0, 0), elbow_r=20, aim_l=(-.92, -.62, .34), forearm_l=(46, 0, 0), elbow_l=20)
    k(35, D, 'out_back')
    k(39, D, aim_r=(1, -.28, .10), forearm_r=(66, 0, 0), aim_l=(-1, -.28, .10), forearm_l=(66, 0, 0))
    G = dict(D, chest=(2, 0, 0), torso=(-2, 0, 0), hips_pos=(0, -4.2, -.4), look=(2, 0, 0), aim_r=(.44, -.22, -1), forearm_r=(88, 0, 0), elbow_r=40, aim_l=(-.44, -.22, -1), forearm_l=(88, 0, 0), elbow_l=40)
    k(43, G, 'in_cubic')
    k(47, G, hips_pos=(0, -4.5, -.4))
    k(56, END, foot_r=(3.6, 0, 2.6, 0, 26), foot_l=(-3.6, 0, -3.0, 0, 14))
    c.lag(look=-.3)
    fp(c, 'r', (0, (3.4, -9.6, -11.4), (10.4, -14, -4), 80), (8 - O, (-4.6, -1.6, -12.4), (6.0, -8.4, -4.4), 66, 'out_cubic'), (11 - O, (-5.4, -.8, -12.0), (5.2, -8, -4), 66), (13 - O, (13.4, -4.6, -11.0), (13, -11, -3), 84, 'in_cubic'), (15.4 - O, (13.6, -5.2, -10.8), (13, -11.6, -3), 84),
       (17 - O, (9.4, -12.0, -10.2), (13.4, -18, -3), 40, 'out_quad'), (21 - O, (9.0, -12.6, -10.0), (13.4, -18.4, -3), 40), (23.4 - O, (3.0, 3.4, -11.4), (7.6, -5.4, -3.6), 6, 'out_quad'), (25.2 - O, (4.6, -11.6, -15.2), (9.4, -15.4, -5.4), -84, 'in_cubic'), (29 - O, (4.7, -12.2, -15.0), (9.4, -16, -5.4), -84),
       (35 - O, (13.6, -12.0, -8.6), (14.4, -19, -1), 30, 'out_cubic'), (39 - O, (13.0, -10.4, -9.2), (14.4, -17, -1), 60), (43 - O, (2.7, -8.4, -13.0), (11.0, -12.4, -5), 88, 'in_cubic'), (47 - O, (2.8, -8.8, -12.8), (11, -12.8, -5), 88), off(54 - O))
    fp(c, 'l', (0, (3.4, -9.6, -11.4), (10.4, -14, -4), 80), (8 - O, (8.6, -11.4, -10.4), (13.4, -17, -3), 50, 'out_cubic'), (15.4 - O, (8.8, -11.6, -10.2), (13.4, -17, -3), 50), (17 - O, (-4.8, -1.2, -12.2), (5.6, -8.2, -4.2), 66, 'out_quad'), (19 - O, (13.4, -4.6, -11.0), (13, -11, -3), 84, 'in_cubic'),
       (21 - O, (13.6, -5.2, -10.8), (13, -11.6, -3), 84), (23.4 - O, (3.0, 3.4, -11.4), (7.6, -5.4, -3.6), 6, 'out_quad'), (25.2 - O, (4.6, -11.6, -15.2), (9.4, -15.4, -5.4), -84, 'in_cubic'), (29 - O, (4.7, -12.2, -15.0), (9.4, -16, -5.4), -84), (35 - O, (13.6, -12.0, -8.6), (14.4, -19, -1), 30, 'out_cubic'),
       (39 - O, (13.0, -10.4, -9.2), (14.4, -17, -1), 60), (43 - O, (2.7, -8.4, -13.0), (11.0, -12.4, -5), 88, 'in_cubic'), (47 - O, (2.8, -8.8, -12.8), (11, -12.8, -5), 88), off(54 - O))
    c.cam(rot=[[0, 0, 0, 0], [12 - O, .4, -1.2, -.8], [14 - O, -.4, 1.4, 1.2, 'out_cubic'], [18 - O, .2, 1.0, .6], [20 - O, -.4, -1.4, -1.2, 'out_cubic'], [23.4 - O, 1.4, 0, 0], [26 - O, -2.2, 0, 0, 'out_cubic'], [35 - O, .8, 0, 0, 'inout_sine'], [43 - O, -.5, 0, 0], [50 - O, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, 0, 0], [23.4 - O, 0, .5, .3], [26 - O, 0, -1.4, -.5, 'out_cubic'], [35 - O, 0, .2, .2, 'inout_sine'], [50 - O, 0, 0, 0, 'inout_sine']])
    c.ev([12 - O, 'sound:taijutsu.whoosh_heavy'], [18 - O, 'sound:taijutsu.whoosh_heavy'], [24 - O, 'sound:taijutsu.whoosh_heavy'])
    return c


def kodama_yobi():
    """呼びかけ。二つ手を打ち(2・6)、耳のうしろに手をあてて待つ(9〜20)。返ってきた音にうなずき、手を下ろす。クリップは放った 1 tick 後から"""
    O = 1
    c = cast('kodama_yobi', 34 - O, fade=(1, 8))
    k = lambda t, p, e='inout_sine', **kw: c.key(t - O, p, ease=e, **kw)
    UTSU = dict(BASE, hips=(-4, 4, 0), hips_pos=(0, -3.2, -.8), torso=(-5, 2, 0), chest=(-6, 2, 0), look=(4, 0, 0), foot_r=(3.8, 0, 2.6, 0, 26), foot_l=(-3.6, 0, -3.0, 0, 14), knee_r=16, knee_l=14,
                aim_r=(-.42, .02, -1), forearm_r=(54, 0, 0), elbow_r=26, aim_l=(.42, .02, -1), forearm_l=(54, 0, 0), elbow_l=26)
    HIRAKU = dict(UTSU, chest=(4, 2, 0), torso=(0, 2, 0), hips_pos=(0, -2.6, -.4), aim_r=(.34, .02, -1), forearm_r=(50, 0, 0), aim_l=(-.34, .02, -1), forearm_l=(50, 0, 0))
    c.key(0, HIRAKU)
    k(2, UTSU, 'in_quad')
    k(4.2, HIRAKU, 'out_quad')
    k(6, UTSU, 'in_quad', hips_pos=(0, -3.6, -.9))
    k(7.4, UTSU)
    # 耳をすます: 右の耳を前へ向け、手を添える
    MIMI = dict(BASE, hips=(-6, 30, 0), hips_pos=(.4, -3.8, -1.4), torso=(-6, 12, -2), chest=(-6, 20, -8), look=(2, -14, -16), foot_r=(4.0, 0, 2.2, 0, 36), foot_l=(-3.8, 0, -3.4, 0, 14), knee_r=18, knee_l=14,
                aim_r=(.62, .52, -.62), forearm_r=(118, 0, 0), elbow_r=-24, aim_l=(-.22, -.94, -.10), forearm_l=(40, 0, 0), elbow_l=10)
    k(10.5, MIMI, 'out_cubic')
    k(14, MIMI, look=(-2, -12, -18), hips_pos=(.4, -4.1, -1.5))
    k(17, MIMI, look=(-9, -10, -14), chest=(-8, 18, -7))
    k(19.5, MIMI, 'out_quad', look=(6, -8, -8), chest=(-2, 16, -5), hips_pos=(.4, -3.4, -1.2))
    k(23, MIMI, look=(4, -8, -8), chest=(-2, 14, -5), hips_pos=(.3, -3.4, -1.1))
    k(34, END, foot_r=(3.4, 0, 2.6, 0, 28), foot_l=(-3.2, 0, -3.0, 0, 12))
    c.lag(look=-.2)
    fp(c, 'r', (0, (5.0, -8.6, -12.6), (12.4, -13.6, -4.4), 88), (2 - O, (1.6, -8.4, -13.2), (10.0, -13, -4.6), 88, 'in_quad'), (4.2 - O, (5.2, -8.4, -12.6), (12.4, -13.4, -4.4), 88, 'out_quad'), (6 - O, (1.6, -8.6, -13.4), (10.0, -13, -4.6), 88, 'in_quad'), (7.4 - O, (1.7, -8.8, -13.2), (10, -13.2, -4.6), 88),
       (10.5 - O, (11.2, -2.2, -7.6), (15.4, -12, -3.4), -20, 'out_cubic'), (17 - O, (11.0, -2.6, -7.8), (15.4, -12.4, -3.4), -20), (19.5 - O, (11.6, -3.2, -7.4), (15.6, -13, -3.2), -20, 'out_quad'), off(26 - O))
    fp(c, 'l', (0, (5.0, -8.6, -12.6), (12.4, -13.6, -4.4), 88), (2 - O, (1.6, -8.4, -13.2), (10.0, -13, -4.6), 88, 'in_quad'), (4.2 - O, (5.2, -8.4, -12.6), (12.4, -13.4, -4.4), 88, 'out_quad'), (6 - O, (1.6, -8.6, -13.4), (10.0, -13, -4.6), 88, 'in_quad'), (7.4 - O, (1.7, -8.8, -13.2), (10, -13.2, -4.6), 88), off(12 - O))
    c.cam(rot=[[0, 0, 0, 0], [6 - O, -.5, 0, 0], [11 - O, .3, 0, 1.6, 'out_cubic'], [17 - O, .4, 0, 1.8, 'inout_sine'], [19.5 - O, -.9, 0, 1.0, 'out_quad'], [30 - O, 0, 0, 0, 'inout_sine']])
    return c


# ---------------------------------------------------------------- 竹林槍
def chikurinsou():
    """竹になる。沈んで右の手刀を左の膝もとへ納め(0)、左の掌で右の肘を突き上げ、右腕を一本の竹のように天へ抜く(2.6)。
    つま先立ちで伸びきって揺れ(〜11)、葉がひらくように肘をほどく(15)。クリップは放った 1 tick 後から"""
    O = 1
    c = cast('chikurinsou', 26 - O, fade=(1, 7))
    k = lambda t, p, e='inout_sine', **kw: c.key(t - O, p, ease=e, **kw)
    SAYA = dict(BASE, hips=(-22, 20, 0), hips_pos=(-.4, -7.8, .6), torso=(-16, 10, 0), chest=(-18, 22, 4), look=(16, -34, 0), foot_r=(4.4, 0, 3.6, -8, 34), foot_l=(-4.2, 0, -3.8, 0, 10), knee_r=26, knee_l=28,
                aim_r=(-.64, -1, -.42), forearm_r=(14, 0, 0), aim_l=(.24, -.90, -.62), forearm_l=(58, 0, 0), elbow_l=20)
    c.key(0, SAYA)
    NUKU = dict(BASE, hips=(3, -14, 0), hips_pos=(.5, 1.0, -.8), torso=(5, -8, 0), chest=(10, -20, -5), look=(20, 24, 4), foot_r=(2.6, .6, 1.8, -30, 24), foot_l=(-2.8, 0, -2.6, -14, 10), knee_r=6, knee_l=6,
                aim_r=(-.04, 1, -.06), forearm_r=(2, 0, 0), elbow_r=0, aim_l=(.66, .34, -.86), forearm_l=(94, 0, 0), elbow_l=16)
    k(3.0, NUKU, 'out_cubic')
    k(4.6, NUKU, hips_pos=(.5, .2, -.7), chest=(7, -20, -7), aim_r=(.06, 1, -.02))
    k(7, NUKU, hips_pos=(.5, .7, -.7), chest=(9, -20, -3), aim_r=(-.08, 1, -.06))
    k(10, NUKU, hips_pos=(.5, .1, -.6), chest=(8, -19, -6), aim_r=(.04, 1, -.04))
    HIRAKU = dict(BASE, hips=(-2, -8, 0), hips_pos=(.2, -2.6, -.4), torso=(1, -4, 0), chest=(6, -10, -2), look=(8, 12, 0), foot_r=(3.8, 0, 2.6, 0, 28), foot_l=(-3.6, 0, -3.0, 0, 12), knee_r=14, knee_l=12,
                  aim_r=(.70, .62, -.60), forearm_r=(26, 0, 0), elbow_r=-24, aim_l=(-.66, .06, -.86), forearm_l=(40, 0, 0), elbow_l=-14)
    k(15, HIRAKU, 'out_quad')
    k(26, END, foot_r=(3.4, 0, 2.4, 0, 26), foot_l=(-3.2, 0, -2.8, 0, 12))
    c.lag(look=-.2, forearm_r=.5)
    fp(c, 'r', (0, (-2.4, -15.0, -10.4), (7.4, -18, -4), -30), (3 - O, (6.2, 1.8, -13.4), (9.2, -11.4, -6.4), 4, 'out_cubic'), (4.6 - O, (6.4, 1.2, -13.2), (9.4, -12, -6.4), 4), (7 - O, (6.1, 1.6, -13.3), (9.2, -11.6, -6.4), 4), (10 - O, (6.4, 1.2, -13.2), (9.4, -12, -6.4), 4), (15 - O, (9.8, -4.6, -11.0), (13.6, -13, -4), -30, 'out_quad'), off(22 - O))
    fp(c, 'l', (0, (3.8, -14.4, -10.0), (10.6, -18, -3.4), 40), (3 - O, (1.6, -11.0, -13.4), (10.4, -14.6, -5), 84, 'out_cubic'), (4.6 - O, (1.7, -11.6, -13.2), (10.4, -15.2, -5), 84), (7 - O, (1.6, -11.2, -13.3), (10.4, -14.8, -5), 84), (10 - O, (1.7, -11.6, -13.2), (10.4, -15.2, -5), 84), (15 - O, (9.4, -11.4, -11.0), (13.4, -17, -4), 30, 'out_quad'), off(22 - O))
    c.cam(rot=[[0, 0, 0, 0], [1, -1.6, 0, 0, 'out_quad'], [3.2, 2.0, 0, .6, 'out_cubic'], [6, .8, 0, 0, 'inout_sine'], [18, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [1, 0, -.9, 0, 'out_quad'], [3.2, 0, 1.2, .3, 'out_cubic'], [9, 0, .3, 0, 'inout_sine'], [18, 0, 0, 0, 'inout_sine']])
    c.ev([2 - O, 'fx:core/step_dust@root'], [2 - O, 'sound:taijutsu.whoosh_heavy'])
    return c


# ---------------------------------------------------------------- 合歓の帳
def nemu_tobari():
    """扇と帳。胸の前で重ねた両手を頭上へ伸ばし(8)、骨を一本ずつ送るように左右へ大きくひらく(12〜24)。花の下で見上げて待つ。
    鐘(40)で息をのみ、両の掌を葉のように立てて、ゆっくり、ぴたりと合わせる(46〜62)。まぶたを伏せて一礼。クリップは放った 1 tick 後から"""
    O = 1
    c = cast('nemu_tobari', 84 - O, fade=(2, 10))
    k = lambda t, p, e='inout_sine', **kw: c.key(t - O, p, ease=e, **kw)
    A = dict(BASE, hips=(-6, 0, 0), hips_pos=(0, -4.8, 0), torso=(-6, 0, 0), chest=(-8, 0, 0), look=(-6, 0, 0), foot_r=(3.8, 0, 2.8, 0, 26), foot_l=(-3.8, 0, -3.0, 0, 14), knee_r=20, knee_l=20,
             aim_r=(-.52, -.34, -.92), forearm_r=(66, 0, 0), elbow_r=20, aim_l=(.52, -.34, -.92), forearm_l=(66, 0, 0), elbow_l=20)
    c.key(0, A)
    NOBI = dict(A, hips=(2, 0, 0), hips_pos=(0, -.4, -.6), torso=(4, 0, 0), chest=(8, 0, 0), look=(22, 0, 0), foot_r=(3.4, 0, 2.4, -12, 26), foot_l=(-3.4, 0, -2.8, -8, 14), knee_r=6, knee_l=6,
                aim_r=(-.06, 1, -.26), forearm_r=(10, 0, 0), elbow_r=0, aim_l=(.06, 1, -.26), forearm_l=(10, 0, 0), elbow_l=0)
    k(9, NOBI, 'out_cubic')
    # 扇: 二段に送って、水平より少し上まで
    k(15, NOBI, hips_pos=(0, -1.4, -.4), chest=(9, 0, 0), look=(24, 0, 0), aim_r=(.62, .86, -.22), forearm_r=(8, 0, 0), aim_l=(-.62, .86, -.22), forearm_l=(8, 0, 0))
    HIRAKU = dict(NOBI, hips=(1, 0, 0), hips_pos=(0, -2.6, 0), torso=(5, 0, 0), chest=(14, 0, 0), look=(26, 0, 0), foot_r=(4.6, 0, 2.4, 0, 30), foot_l=(-4.4, 0, -2.8, 0, 20), knee_r=14, knee_l=12,
                  aim_r=(1, .30, -.10), forearm_r=(6, 0, 0), aim_l=(-1, .30, -.10), forearm_l=(6, 0, 0))
    k(24, HIRAKU, 'out_back')
    k(33, HIRAKU, hips_pos=(0, -3.2, .1), look=(24, 14, 4), aim_r=(1, .20, -.14), aim_l=(-1, .22, -.10))
    k(39, HIRAKU, hips_pos=(0, -3.0, .1), look=(18, -8, -3), aim_r=(1, .18, -.16), aim_l=(-1, .16, -.16))
    # 鐘: 動きが止まる
    k(41, HIRAKU, 'out_quad', hips_pos=(0, -2.2, 0), look=(8, 0, 0), chest=(16, 0, 0), aim_r=(1, .28, -.12), aim_l=(-1, .28, -.12))
    k(46, HIRAKU, hips_pos=(0, -2.4, 0), look=(4, 0, 0), chest=(12, 0, 0), aim_r=(.96, .20, -.30), forearm_r=(16, 0, 0), aim_l=(-.96, .20, -.30), forearm_l=(16, 0, 0))
    TOJI = dict(HIRAKU, hips=(-5, 0, 0), hips_pos=(0, -3.8, -.3), torso=(-6, 0, 0), chest=(-6, 0, 0), look=(-16, 0, 0), foot_r=(4.0, 0, 2.4, 0, 26), foot_l=(-4.0, 0, -2.8, 0, 16), knee_r=18, knee_l=18,
                aim_r=(-.40, -.06, -1), forearm_r=(66, 0, 0), elbow_r=24, aim_l=(.40, -.06, -1), forearm_l=(66, 0, 0), elbow_l=24)
    k(62, TOJI, 'inout_cubic')
    k(70, TOJI, look=(-24, 0, 0), chest=(-10, 0, 0), torso=(-9, 0, 0), hips_pos=(0, -4.2, -.2))
    k(84, END, foot_r=(3.4, 0, 2.4, 0, 26), foot_l=(-3.4, 0, -2.8, 0, 14))
    c.lag(look=-.2, forearm_r=.8, forearm_l=.8)
    for s in 'rl':
        fp(c, s, (0, (1.7, -9.4, -12.6), (10.6, -14, -5), 88), (9 - O, (1.9, 3.0, -12.0), (7.4, -7.4, -5), 20, 'out_cubic'), (15 - O, (8.4, .8, -11.6), (12, -8.6, -4), -10), (24 - O, (14.2, -6.2, -9.6), (15.6, -14, -2), -50, 'out_back'), off(30 - O),
           (43 - O, (15, -15, -7), (16, -22, 0), -30), (46 - O, (13.6, -10.0, -9.8), (15, -17, -2), -10, 'out_quad'), (62 - O, (1.5, -8.2, -13.0), (10.6, -13.4, -5), 88, 'inout_cubic'), (70 - O, (1.5, -9.2, -12.6), (10.6, -14.4, -5), 88), off(80 - O))
    c.cam(rot=[[0, 0, 0, 0], [9 - O, 1.2, 0, 0, 'out_cubic'], [24 - O, .6, 0, 0, 'out_cubic'], [41 - O, -.4, 0, 0, 'out_quad'], [62 - O, -.8, 0, 0, 'inout_sine'], [80 - O, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [9 - O, 0, .5, 0, 'out_cubic'], [24 - O, 0, 0, 0, 'inout_sine'], [62 - O, 0, -.4, 0, 'inout_sine'], [80 - O, 0, 0, 0, 'inout_sine']])
    return c


# ---------------------------------------------------------------- 桜花結界
def ouka_kekkai():
    """花の簾を分ける。地へついた掌から根を送り(0〜4)、立ち上がりながら右手で大枝を頭上へ担ぎ上げて(12)、垂れる枝を背から前へ振りかぶせる(22)。
    満開(28)に手の甲で簾を押し分け、左の手を胸の前に立てて守りの形に止まる(〜50)。クリップは放った 1 tick 後から"""
    O = 1
    c = cast('ouka_kekkai', 66 - O, fade=(2, 10))
    k = lambda t, p, e='inout_sine', **kw: c.key(t - O, p, ease=e, **kw)
    CHI = dict(BASE, hips=(-30, 8, 0), hips_pos=(0, -8.4, .8), torso=(-22, 6, 0), chest=(-18, 10, 0), look=(24, -14, 0), foot_r=(4.6, 0, 3.8, -6, 34), foot_l=(-4.4, 0, -4.2, 0, 12), knee_r=30, knee_l=30,
               aim_r=(-.06, -1, -.56), forearm_r=(8, 0, 0), aim_l=(-.60, -.70, .20), forearm_l=(40, 0, 0), elbow_l=14)
    c.key(0, CHI)
    k(4, CHI, hips_pos=(0, -9.0, .8), chest=(-21, 12, 0))
    KATSUGU = dict(BASE, hips=(-4, 26, 0), hips_pos=(.4, -4.2, .8), torso=(-2, 12, 0), chest=(4, 24, 6), look=(16, -30, 0), foot_r=(4.8, 0, 3.4, 0, 34), foot_l=(-4.4, 0, -3.4, 0, 14), knee_r=20, knee_l=16,
                   aim_r=(.50, .86, .36), forearm_r=(30, 0, 0), elbow_r=-20, aim_l=(-.74, .10, -.60), forearm_l=(34, 0, 0), elbow_l=0)
    k(13, KATSUGU, 'out_cubic')
    k(16, KATSUGU, hips_pos=(.4, -4.8, 1.2), chest=(6, 30, 7), aim_r=(.44, .80, .56))
    # 枝を前へ振りかぶせる
    KABU = dict(BASE, hips=(-8, -20, 0), hips_pos=(.4, -5.2, -2.0), torso=(-6, -10, 0), chest=(-6, -24, -4), look=(4, 28, 0), foot_r=(4.6, 0, 4.4, 0, 30), foot_l=(-4.2, 0, -4.4, 0, 14), knee_r=24, knee_l=18,
                aim_r=(-.18, .30, -1), forearm_r=(10, 0, 0), aim_l=(-.80, -.20, .30), forearm_l=(40, 0, 0), elbow_l=-10)
    k(22, KABU, 'in_cubic')
    k(25, KABU, 'out_quad', hips_pos=(.4, -5.6, -2.0), aim_r=(-.30, .06, -1))
    # 簾を押し分ける
    MAMORU = dict(BASE, hips=(-2, -10, 0), hips_pos=(.2, -3.4, -.6), torso=(-1, -4, 0), chest=(4, -10, -2), look=(4, 12, 0), foot_r=(4.4, 0, 2.8, 0, 28), foot_l=(-4.0, 0, -3.2, 0, 12), knee_r=16, knee_l=14,
                  aim_r=(.98, .16, -.42), forearm_r=(16, 0, 0), elbow_r=-10, aim_l=(.26, -.18, -1), forearm_l=(84, 0, 0), elbow_l=22)
    k(32, MAMORU, 'out_cubic')
    k(41, MAMORU, hips_pos=(.2, -3.7, -.6), chest=(3, -10, -2), aim_r=(1, .10, -.38), look=(10, 4, 3))
    k(50, MAMORU, hips_pos=(.2, -3.5, -.6), aim_r=(.98, .06, -.40), look=(2, 10, 0))
    k(66, END, foot_r=(3.4, 0, 2.6, 0, 28), foot_l=(-3.2, 0, -3.0, 0, 12))
    c.lag(look=-.2, forearm_r=.7)
    fp(c, 'r', (0, (5.0, -16.0, -12.0), (10.4, -17, -4), 60), (4 - O, (5.0, -16.4, -12.2), (10.4, -17.4, -4), 60), (13 - O, (11.2, 1.6, -8.4), (14, -8, -3), -30, 'out_cubic'), (16 - O, (12.0, 1.8, -7.4), (14.4, -8, -2.4), -30), (22 - O, (2.6, -3.4, -15.2), (9.6, -10.6, -5.6), 30, 'in_cubic'), (25 - O, (1.8, -5.6, -15.0), (9.4, -12.4, -5.6), 30, 'out_quad'), (32 - O, (12.8, -5.4, -11.2), (14.8, -13, -3), 70, 'out_cubic'), (50 - O, (13.2, -6.2, -11.0), (15, -14, -3), 70), off(60 - O))
    fp(c, 'l', (0, (12.6, -15.6, -8), (15, -21, -2), 0), (22 - O, (12.8, -15.8, -8), (15, -21, -2), 0), (32 - O, (2.8, -9.4, -12.4), (11.4, -13.8, -5), 88, 'out_cubic'), (50 - O, (2.9, -9.8, -12.2), (11.4, -14.2, -5), 88), off(60 - O))
    c.cam(rot=[[0, 0, 0, 0], [1.4, -2.2, 0, 0, 'out_quad'], [13 - O, 1.6, 1.0, .8, 'out_cubic'], [22 - O, -1.0, -1.0, -1.0, 'in_cubic'], [32 - O, .6, .4, 0, 'out_cubic'], [56 - O, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [1.4, 0, -1.4, -.4, 'out_quad'], [13 - O, 0, .4, .4, 'out_cubic'], [22 - O, 0, -.5, -.8, 'in_cubic'], [40 - O, 0, 0, 0, 'inout_sine']])
    c.ev([2 - O, 'shake:0.35'], [2 - O, 'fx:core/step_dust@root'], [20 - O, 'sound:taijutsu.whoosh_heavy'])
    return c


# ---------------------------------------------------------------- 五重塔・心柱
def gojuunotou():
    """宮大工。左の掌を木に見立てて、右の拳の槌で三度打つ(3・8・13)。掌を重ねながら腕で一層ずつ積み上げ(24・33・40・46)、つま先立ちで相輪を載せ(53)、
    そのまま息を止める。右の手刀をまっすぐ落として心柱を抜き(61〜65)、沈んだ姿から両腕を花のように開く(68〜80)。クリップは放った 2 tick 後から"""
    O = 2
    c = cast('gojuunotou', 108 - O, fade=(2, 10))
    k = lambda t, p, e='inout_sine', **kw: c.key(t - O, p, ease=e, **kw)
    TSUCHI = dict(BASE, hips=(-14, -16, 0), hips_pos=(0, -5.6, -.4), torso=(-10, -6, 0), chest=(-12, -12, 0), look=(12, 16, 0), foot_r=(4.8, 0, 3.6, 0, 34), foot_l=(-4.6, 0, -4.0, 0, 10), knee_r=26, knee_l=22,
                  aim_l=(.24, -.42, -1), forearm_l=(52, 0, 0), elbow_l=14, aim_r=(-.02, .02, -1), forearm_r=(52, 0, 0), elbow_r=-24)
    FURU = dict(TSUCHI, hips=(-8, 10, 0), hips_pos=(0, -4.2, .6), torso=(-2, 8, 0), chest=(4, 22, 4), look=(6, -26, 0), aim_r=(.62, .92, .10), forearm_r=(86, 0, 0), elbow_r=-30)
    c.key(0, FURU)
    for i, t in enumerate((3, 8, 13)):
        if i:
            k(t - 2.2, FURU, 'out_quad', chest=(4 + 3 * i, 22 + 3 * i, 4), hips_pos=(0, -4.2 + .5 * i, .6))
        k(t, TSUCHI, 'in_cubic')
        k(t + 1.2, TSUCHI, 'out_quad', aim_r=(.06, .24, -1), forearm_r=(62, 0, 0), chest=(-10, -10, 0))
    # 積む: 左右の掌を交互に重ねて、だんだん高く
    def tsumu(h, s, up=0.0, heel=0.0):
        a, b = (h + .30, h - .04) if s > 0 else (h - .04, h + .30)
        return dict(BASE, hips=(2, 6 * s, 0), hips_pos=(.5 * s, -4.6 + 4.0 * up, .2), torso=(2 + 3 * up, 4 * s, 0), chest=(4 + 8 * up, 8 * s, 0), look=(4 + 26 * up, -14 * s, 0), foot_r=(4.4, 0, 2.8, 14 * heel, 30), foot_l=(-4.2, 0, -3.2, 14 * heel, 12), knee_r=18 - 10 * up, knee_l=16 - 8 * up,
                    aim_r=(-.20, a, -1), forearm_r=(44 - 14 * up, 0, 0), elbow_r=-10, aim_l=(.20, b, -1), forearm_l=(44 - 14 * up, 0, 0), elbow_l=10)
    for i, (t, h) in enumerate(((24, .06), (33, .44), (40, .92), (46, 1.55))):
        s, up = (1, -1)[i % 2], i / 3 * .8
        q = tsumu(h, s, up)
        a = 'aim_r' if s > 0 else 'aim_l'
        o = q[a]
        k(t - 4, q, 'inout_sine', **{a: (o[0] * -3.2, o[1] + .55, -.75)}, hips_pos=(.5 * s, q['hips_pos'][1] + 1.0, .4), chest=(q['chest'][0] + 5, -10 * s, 0))
        k(t, q, 'in_quad')
        k(t + 1.4, q, 'out_quad', **{a: (o[0], o[1] - .10, -1)}, hips_pos=(.5 * s, q['hips_pos'][1] - .7, .2))
    # 相輪をそっと載せる
    NOSE = dict(BASE, hips=(4, 0, 0), hips_pos=(0, .4, -.2), torso=(6, 0, 0), chest=(14, 0, 0), look=(34, 0, 0), foot_r=(4.0, 1.6, 1.8, 26, 24), foot_l=(-3.8, 1.6, -2.2, 26, 10), knee_r=6, knee_l=6,
                aim_r=(-.16, 1.30, -.42), forearm_r=(16, 0, 0), elbow_r=-8, aim_l=(.16, 1.30, -.42), forearm_l=(16, 0, 0), elbow_l=8)
    k(51, NOSE, 'inout_cubic', hips_pos=(0, .9, -.2))
    k(53, NOSE, 'in_quad')
    k(55, NOSE, 'out_quad', hips_pos=(0, .1, -.2), aim_l=(.30, 1.0, -.62), forearm_l=(34, 0, 0))
    k(60, NOSE, hips_pos=(0, .7, -.1), chest=(18, 6, 0), look=(38, -4, 0), aim_l=(-.10, .30, -1), forearm_l=(70, 0, 0), aim_r=(.02, 1.5, .06), forearm_r=(6, 0, 0))
    # 心柱を落とす手刀
    OTOSU = dict(BASE, hips=(-20, 0, 0), hips_pos=(0, -9.0, -1.0), torso=(-18, 0, 0), chest=(-20, -8, 0), look=(26, 4, 0), foot_r=(5.4, 0, 4.4, 0, 38), foot_l=(-5.2, 0, -4.4, 0, 16), knee_r=34, knee_l=30,
                 aim_r=(-.04, -1, -.62), forearm_r=(4, 0, 0), aim_l=(-.90, .10, .60), forearm_l=(30, 0, 0), elbow_l=-20)
    k(65, OTOSU, 'in_cubic')
    k(67, OTOSU, 'out_quad', hips_pos=(0, -9.8, -1.0), chest=(-24, -8, 0))
    # 花のように開く
    TSUBOMI = dict(GASSHOU, hips=(-6, 0, 0), hips_pos=(0, -7.0, -.4), torso=(-6, 0, 0), chest=(-6, 0, 0), look=(-10, 0, 0), foot_r=(5.0, 0, 3.4, 0, 36), foot_l=(-4.8, 0, -3.6, 0, 14), knee_r=26, knee_l=24)
    k(71, TSUBOMI, 'inout_cubic')
    HANA = dict(BASE, hips=(2, 0, 0), hips_pos=(0, -2.4, 0), torso=(4, 0, 0), chest=(14, 0, 0), look=(14, 0, 0), foot_r=(4.4, 0, 2.6, 0, 32), foot_l=(-4.2, 0, -3.0, 0, 14), knee_r=14, knee_l=12,
                aim_r=(1, .62, -.40), forearm_r=(20, 0, 0), elbow_r=-20, aim_l=(-1, .62, -.40), forearm_l=(20, 0, 0), elbow_l=20)
    k(76, HANA, 'inout_sine', aim_r=(.30, 1.1, -.72), aim_l=(-.30, 1.1, -.72), forearm_r=(30, 0, 0), forearm_l=(30, 0, 0), hips_pos=(0, -3.4, 0))
    k(82, HANA, 'out_quad')
    k(92, HANA, hips_pos=(0, -2.0, 0), aim_r=(1, .46, -.36), aim_l=(-1, .46, -.36), look=(18, 0, 0))
    k(108, END, foot_r=(3.4, 0, 2.6, 0, 28), foot_l=(-3.2, 0, -3.0, 0, 12))
    c.lag(look=-.2, forearm_r=.5, forearm_l=.5)
    for s in 'rl':
        r = s == 'r'
        K = [(2, (8.4, 2.0, -9.2) if r else (3.4, -9.6, -12.6), (13.4, -7.4, -3.6) if r else (11.4, -14.4, -5), -20 if r else 84)]
        for t in (3, 8, 13):
            if t > 3:
                K.append((t - 2.2, (8.6, 1.2, -9.6) if r else (3.4, -9.0, -12.6), (13.4, -8.0, -3.8) if r else (11.4, -14.0, -5), -20 if r else 84, 'out_quad'))
            K += [(t, (3.4, -7.4, -13.2) if r else (3.4, -10.6, -12.6), (11.4, -12.6, -5) if r else (11.4, -15.2, -5), 10 if r else 84, 'in_cubic'), (t + 1.2, (3.8, -5.8, -13.0) if r else (3.4, -9.8, -12.6), (11.6, -11.8, -5) if r else (11.4, -14.6, -5), 10 if r else 84, 'out_quad')]
        for i, t in enumerate((24, 33, 40, 46)):
            me = (i % 2 == 0) == r
            y = -9.4 + 2.5 * i + (1.6 if me else -.6)
            K += [(t - 4, (8.8, y + 3.0, -11.4) if me else (3.6, y, -12.8), (13.8, y - 7, -4.4) if me else (11.4, y - 6, -5), 60, 'inout_sine'), (t, (3.6, y, -12.9), (11.4, y - 6, -5), 84, 'in_quad'), (t + 1.4, (3.6, y - .5, -12.9), (11.4, y - 6.4, -5), 84, 'out_quad')]
        K += [(51, (4.2, 3.0, -12.4), (11.6, -5, -4.8), 60, 'inout_cubic'), (53, (4.2, 1.8, -12.6), (11.6, -5.8, -4.8), 60, 'in_quad'), (60, (8.0, 4.6, -9.4) if r else (5.0, -8.6, -12.4), (13, -5, -3.4) if r else (11.8, -14, -5), 88 if r else 70, 'inout_sine'),
              (65, (5.6, -13.4, -12.8) if r else (13.4, -7.0, -8.4), (11.6, -16, -4.6) if r else (17, -14, -2.6), 88 if r else 20, 'in_cubic'), (67, (5.6, -14.2, -12.4) if r else (13.4, -7.6, -8.4), (11.6, -16.6, -4.6) if r else (17, -14.4, -2.6), 88 if r else 20, 'out_quad'),
              (71, (3.0, -8.4, -11.6), (9.6, -14, -4.8), 0, 'inout_cubic'), (76, (6.6, -3.4, -12.2), (12.2, -10.8, -4.8), -20, 'inout_sine'), (82, (12.0, -4.4, -10.6), (15.4, -12, -4.0), -50, 'out_quad'), (92, (12.4, -5.6, -10.4), (15.6, -13, -4.0), -50, 'inout_sine')]
        fp(c, s, *[(q[0] - O, *q[1:]) for q in K], off(104 - O))
    c.cam(rot=[[0, .8, 0, .6, 'smooth'], [1, -1.4, 0, -.4, 'in_cubic'], [4, .6, 0, .4, 'out_quad'], [6, -1.6, 0, -.4, 'in_cubic'], [9, .8, 0, .5, 'out_quad'], [11, -2.0, 0, -.5, 'in_cubic'], [18, .4, 0, 0, 'out_quad'], [31, .8, -.6, 0, 'inout_sine'], [44, 1.6, .6, 0, 'inout_sine'], [58, 2.2, 0, 0, 'inout_sine'], [63, -3.4, 0, 0, 'in_cubic'], [66, -1.2, 0, 0, 'out_quad'], [80, 1.4, 0, 0, 'inout_sine'], [98, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, 0, 0], [11, 0, -.6, 0, 'inout_sine'], [44, 0, .4, 0, 'inout_sine'], [58, 0, 1.0, .3, 'inout_sine'], [63, 0, -2.2, -.4, 'in_cubic'], [80, 0, 0, 0, 'inout_sine']])
    c.ev([64.6 - O, 'fx:core/step_dust@root'], [62 - O, 'sound:taijutsu.whoosh_heavy'], [74 - O, 'sound:taijutsu.whoosh_heavy'])
    return c


# ---------------------------------------------------------------- 高下駄
TATSU = dict(BASE, hips=(0, 0, 0), hips_pos=(0, -.9, 0), torso=(2, 0, 0), chest=(5, 0, 0), look=(-6, 0, 0), foot_r=(2.7, 0, .6, 0, 12), foot_l=(-2.7, 0, -.4, 0, 12), knee_r=8, knee_l=8,
             aim_r=(-.62, -.44, -1), forearm_r=(88, 0, 0), elbow_r=20, aim_l=(.50, -.30, -1), forearm_l=(92, 0, 0), elbow_l=-20)
YOKO_R, YOKO_L = ((9.4, -9.0, -10.4), (13.4, -15.4, -3), 40), ((9.4, -9.0, -10.4), (13.4, -15.4, -3), 40)


def takageta():
    """高下駄をはく: 右足、左足と踏んで木を鳴らし(2・5)、伸び上がる歯に乗って腕を組む"""
    c = cast('takageta', 15, fade=(1, 4), air=True)
    c.key(0, BASE, hips_pos=(0, -1.4, 0), foot_r=(3.0, 4.6, -2.4, -14, 14), foot_l=(-2.8, 0, .6, 0, 12), chest=(4, -8, -4), aim_r=(.55, .50, -.72), forearm_r=(66, 0, 0), aim_l=(-.80, -.42, -.40), forearm_l=(44, 0, 0))
    c.key(2, BASE, hips_pos=(0, -3.6, -.3), hips=(-6, 0, 0), chest=(-8, 6, 3), look=(8, 0, 0), foot_r=(3.0, 0, -1.6, 0, 14), foot_l=(-2.8, 1.0, 1.0, 0, 12), aim_r=(.60, -.70, -.50), forearm_r=(40, 0, 0), aim_l=(-.70, .20, -.60), forearm_l=(60, 0, 0), ease='in_quad')
    c.key(3.6, BASE, hips_pos=(0, -1.2, 0), chest=(4, 8, 4), foot_l=(-3.0, 4.6, -2.4, -14, 14), foot_r=(2.8, 0, -.6, 0, 12), aim_l=(-.55, .50, -.72), forearm_l=(66, 0, 0), aim_r=(.80, -.42, -.40), forearm_r=(44, 0, 0), ease='out_quad')
    c.key(5.4, BASE, hips_pos=(0, -4.0, -.3), hips=(-6, 0, 0), chest=(-10, -4, -3), look=(10, 0, 0), foot_l=(-3.0, 0, -1.2, 0, 14), foot_r=(2.8, 0, .4, 0, 12), aim_l=(-.70, -.70, -.46), forearm_l=(40, 0, 0), aim_r=(.70, -.70, -.46), forearm_r=(40, 0, 0), ease='in_quad')
    c.key(9, TATSU, hips_pos=(0, -.1, 0), chest=(9, 0, 0), look=(4, 0, 0), aim_r=(.62, .30, -.80), aim_l=(-.62, .30, -.80), forearm_r=(50, 0, 0), forearm_l=(50, 0, 0), ease='out_cubic')
    c.key(13, TATSU, hips_pos=(0, -1.5, 0), ease='inout_sine')
    c.key(15, TATSU, ease='out_quad')
    for s in 'rl':
        fp(c, s, (0, (7.4, -4.0, -11.6) if s == 'r' else (9.0, -10.0, -10.6), (12.8, -11, -4), 50), (2, (8.0, -9.6, -11.2) if s == 'r' else (8.0, -5.0, -11.4), (13, -15, -4), 40, 'in_quad'),
           (3.6, (9.0, -10.0, -10.6) if s == 'r' else (7.4, -4.0, -11.6), (12.8, -11, -4), 50, 'out_quad'), (5.4, (8.4, -10.4, -11), (13, -16, -4), 34, 'in_quad'), (9, (9.8, -6.4, -10.8), (13.6, -13, -3.4), 30, 'out_cubic'), (15, *YOKO_R, 'inout_sine'))
    c.cam(rot=[[0, 0, 0, 0], [2, -1.2, 0, -.5, 'in_quad'], [3.6, 0, 0, 0, 'out_quad'], [5.4, -1.4, 0, .5, 'in_quad'], [9, .8, 0, 0, 'out_quad'], [15, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [15, 0, 0, 0]])
    return c


def takageta_tatsu():
    """高みに立つ: 腕を組み、歯の上でゆっくり釣り合いを取る"""
    c = Clip('player/takageta_tatsu', 52, 'loop', mask='full', fade=(4, 4), air=True)
    c.key(0, TATSU)
    c.key(13, TATSU, hips_pos=(.5, -1.2, .2), hips=(0, 3, -1.6), torso=(3, 0, 1.2), chest=(6, 2, 2.4), look=(-6, 4, -1), ease='inout_sine')
    c.key(26, TATSU, hips_pos=(0, -.6, -.2), hips=(1, 0, 0), chest=(8, 0, 0), look=(-8, 0, 0), ease='inout_sine')
    c.key(39, TATSU, hips_pos=(-.5, -1.2, .1), hips=(0, -3, 1.6), torso=(3, 0, -1.2), chest=(5, -2, -2.4), look=(-6, -5, 1), ease='inout_sine')
    c.key(52, TATSU, ease='inout_sine')
    fp(c, 'r', (0, *YOKO_R), (26, (9.6, -8.4, -10.4), (13.5, -15, -3), 42, 'inout_sine'), (52, *YOKO_R, 'inout_sine'))
    fp(c, 'l', (0, *YOKO_L), (26, (9.6, -8.4, -10.4), (13.5, -15, -3), 42, 'inout_sine'), (52, *YOKO_L, 'inout_sine'))
    return c


def takageta_aruku():
    """高下駄の大股: 膝を高く抜いて、歯を真下へ置く。一歩 8 tick。腕は綱渡りのように横で釣り合う"""
    c = Clip('player/takageta_aruku', 16, 'loop', mask='full', fade=(3, 4), air=True)
    def fumi(s, **k):
        """s=1: 右足が前で着いた瞬間"""
        d = dict(BASE, hips=(-3, -9 * s, 0), hips_pos=(.6 * s, -2.0, 0), torso=(-2, 4 * s, 0), chest=(3, 13 * s, -3 * s), look=(4, -6 * s, 0), knee_r=6, knee_l=6)
        d['foot_r'] = (2.5, 0, -4.6 if s > 0 else 4.4, 4 if s > 0 else -12, 8)
        d['foot_l'] = (-2.5, 0, 4.4 if s > 0 else -4.6, -12 if s > 0 else 4, 8)
        d['aim_r'] = (.86, -.42 + (.0 if s > 0 else .24), .34 if s > 0 else -.60)
        d['aim_l'] = (-.86, -.42 + (.24 if s > 0 else .0), -.60 if s > 0 else .34)
        d['forearm_r'] = (26 if s > 0 else 48, 0, 0)
        d['forearm_l'] = (48 if s > 0 else 26, 0, 0)
        d.update(k)
        return d
    def koe(s):
        """s=1: 右足で立ち、左の膝を高く抜く"""
        d = dict(BASE, hips=(0, 0, -2 * s), hips_pos=(1.0 * s, -.3, 0), torso=(0, 0, 2 * s), chest=(4, 0, 3 * s), look=(2, 0, 0), aim_r=(.95, -.30, -.10), aim_l=(-.95, -.30, -.10), forearm_r=(34, 0, 0), forearm_l=(34, 0, 0), knee_r=8, knee_l=8)
        d['foot_r'] = (2.2, 0, 0, 0, 8) if s > 0 else (2.7, 5.4, -2.2, 10, 8)
        d['foot_l'] = (-2.7, 5.4, -2.2, 10, 8) if s > 0 else (-2.2, 0, 0, 0, 8)
        return d
    c.key(0, fumi(1))
    c.key(4, koe(1), ease='inout_sine')
    c.key(8, fumi(-1), ease='inout_sine')
    c.key(12, koe(-1), ease='inout_sine')
    c.key(16, fumi(1), ease='inout_sine')
    for s, p in (('r', 1), ('l', -1)):
        fp(c, s, (0, (9.8, -9.6 + .7 * p, -9.8), (13.8, -15.6, -2.6), 30), (8, (9.8, -9.6 - .7 * p, -10.8), (13.6, -15.8, -3.4), 36, 'inout_sine'), (16, (9.8, -9.6 + .7 * p, -9.8), (13.8, -15.6, -2.6), 30, 'inout_sine'))
    return c


def takageta_tobu():
    """跳ぶ: しなった歯に弾かれて伸び上がり、膝を抱え、頂で両腕を広げて足裏を敵へ向ける"""
    c = Clip('player/takageta_tobu', 22, 'hold', mask='full', fade=(1.5, 4), air=True)
    c.key(0, BASE, hips=(-6, 0, 0), hips_pos=(0, -2.6, 0), chest=(-8, 0, 0), look=(16, 0, 0), foot_r=(2.8, 0, .8, 0, 12), foot_l=(-2.8, 0, -.6, 0, 12), aim_r=(.55, -.80, .50), forearm_r=(20, 0, 0), aim_l=(-.55, -.80, .50), forearm_l=(20, 0, 0))
    c.key(3, BASE, hips=(6, 0, 0), hips_pos=(0, .6, 0), torso=(6, 0, 0), chest=(14, 0, 0), look=(16, 0, 0), foot_r=(2.4, -1.0, 1.0, -34, 8), foot_l=(-2.4, -1.0, 1.4, -34, 8), aim_r=(.42, 1.1, -.40), forearm_r=(18, 0, 0), aim_l=(-.42, 1.1, -.40), forearm_l=(18, 0, 0), ease='out_expo')
    c.key(10, BASE, hips=(-14, 0, 0), hips_pos=(0, .8, 0), torso=(-10, 0, 0), chest=(-8, 0, 0), look=(2, 0, 0), foot_r=(3.0, 6.0, -3.0, 12, 14), foot_l=(-3.0, 4.6, -1.4, 6, 14), aim_r=(1, .30, -.10), forearm_r=(26, 0, 0), aim_l=(-1, .30, -.10), forearm_l=(26, 0, 0), ease='inout_sine')
    c.key(18, BASE, hips=(-8, 0, 0), hips_pos=(0, .2, 0), torso=(-8, 0, 0), chest=(-14, 0, 0), look=(-14, 0, 0), foot_r=(3.0, .6, -1.6, 0, 16), foot_l=(-3.0, .6, -1.0, 0, 16), aim_r=(.90, .72, .20), forearm_r=(30, 0, 0), aim_l=(-.90, .72, .20), forearm_l=(30, 0, 0), ease='inout_sine')
    c.key(22, BASE, hips=(-8, 0, 0), hips_pos=(0, .2, 0), torso=(-8, 0, 0), chest=(-15, 0, 0), look=(-16, 0, 0), foot_r=(3.0, .4, -1.6, 0, 16), foot_l=(-3.0, .4, -1.0, 0, 16), aim_r=(.90, .80, .24), forearm_r=(28, 0, 0), aim_l=(-.90, .80, .24), forearm_l=(28, 0, 0), ease='inout_sine')
    for s in 'rl':
        fp(c, s, (0, (9.6, -11.0, -9.4), (13.6, -16.6, -2.6), 30), (3, (6.8, -1.6, -11.6), (12.4, -9, -4), 60, 'out_expo'), (10, (11.6, -5.6, -9.8), (15.2, -12.6, -3), 10, 'inout_sine'), (18, (11.2, -2.6, -9.6), (15, -10, -3), 16, 'inout_sine'), (22, (11.2, -2.2, -9.6), (15, -9.8, -3), 16, 'inout_sine'))
    return c


def takageta_fumu():
    """踏み鳴らす: 両足をそろえて踏み下ろし、深く沈んで両の掌を地へ押さえ、ばねのように立ち直る"""
    c = Clip('player/takageta_fumu', 15, 'once', mask='full', fade=(.8, 4), air=True)
    c.key(0, BASE, hips=(-14, 0, 0), hips_pos=(0, -4.6, 0), torso=(-12, 0, 0), chest=(-16, 0, 0), look=(2, 0, 0), foot_r=(4.0, 0, .2, 0, 24), foot_l=(-4.0, 0, .2, 0, 24), knee_r=26, knee_l=26, aim_r=(.60, .10, -.70), forearm_r=(30, 0, 0), aim_l=(-.60, .10, -.70), forearm_l=(30, 0, 0))
    c.key(1.6, BASE, hips=(-20, 0, 0), hips_pos=(0, -7.2, .2), torso=(-16, 0, 0), chest=(-20, 0, 0), look=(8, 0, 0), foot_r=(4.2, 0, .2, 0, 28), foot_l=(-4.2, 0, .2, 0, 28), knee_r=34, knee_l=34, aim_r=(.52, -.86, -.62), forearm_r=(6, 0, 0), aim_l=(-.52, -.86, -.62), forearm_l=(6, 0, 0), ease='out_quad')
    c.key(6, BASE, hips=(-17, 0, 0), hips_pos=(0, -6.4, .2), torso=(-14, 0, 0), chest=(-17, 0, 0), look=(6, 0, 0), foot_r=(4.2, 0, .2, 0, 28), foot_l=(-4.2, 0, .2, 0, 28), knee_r=32, knee_l=32, aim_r=(.56, -.80, -.62), forearm_r=(8, 0, 0), aim_l=(-.56, -.80, -.62), forearm_l=(8, 0, 0), ease='inout_sine')
    c.key(10.5, TATSU, hips_pos=(0, .1, 0), aim_r=(.60, -.30, -.70), aim_l=(-.60, -.30, -.70), forearm_r=(50, 0, 0), forearm_l=(50, 0, 0), ease='inout_sine')
    c.key(15, TATSU, ease='inout_sine')
    for s in 'rl':
        fp(c, s, (0, (9.6, -6.0, -11.2), (13.8, -13, -4), 20), (1.6, (7.2, -10.2, -12.6), (12.6, -14.8, -5), 10, 'out_quad'), (6, (7.4, -9.6, -12.4), (12.6, -14.6, -5), 12, 'inout_sine'), (15, *YOKO_R, 'inout_sine'))
    c.cam(rot=[[0, 0, 0, 0], [1.4, -2.4, 0, 0, 'out_quad'], [8, .6, 0, 0, 'inout_sine'], [15, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [1.6, 0, -2.0, 0, 'out_quad'], [9, 0, .3, 0, 'inout_sine'], [15, 0, 0, 0, 'inout_sine']])
    return c


ALL = [ichinen, shishimai, tsuruhiki, jusou, tanemaki, horidashi, kodama_yobi, chikurinsou, nemu_tobari, ouka_kekkai, gojuunotou, takageta, takageta_tatsu, takageta_aruku, takageta_tobu, takageta_fumu]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
