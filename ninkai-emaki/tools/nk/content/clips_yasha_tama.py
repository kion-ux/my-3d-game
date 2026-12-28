"""宵花火の玉緒（七忍夜叉・廉貞）の動き。よく笑い、よく跳ねる花火師の娘。
凧の上では、いつも片足が先。膝がばねになって、足の裏で風を聴く。打つ時は祭りの太鼓のように、腰から先に入って、終わりが必ず跳ねる。
手筒「宵花火」は右手が柄、左手は柄の後ろ（grip）。火を噴く時だけ、左手が筒の上の把手を押さえる。"""
import math

import numpy as np

from ..anim import Clip
from ..ken import KNEES, Ken, A, B, cut, ft, lift, pose_loop, st

FP = ((8.0, -5.4, -12.6), (.40, .30, -.86), (15, -17, -3))
P = lambda hand, d, fp=FP: (hand, d, *fp)
G = 6.6
# 足。凧の上は、横に開いて前後に踏む
NORI = dict(foot_r=(3.6, 0, 3.4, 0, 46), foot_l=(-3.0, 0, -4.2, 0, 14))                   # 左足が先
NORI_H = dict(foot_r=(4.4, 0, 4.6, 0, 52), foot_l=(-3.6, 0, -5.8, 0, 16))                 # 深く
NORI_R = dict(foot_r=(3.2, 0, -5.6, 0, 12), foot_l=(-3.6, 0, 4.2, -16, 40))               # 右足が先
HIROI = dict(foot_r=(5.4, 0, -.6, 0, 26), foot_l=(-5.4, 0, .6, 0, 26))
SOROE = dict(foot_r=(1.7, 0, 0, 0, 6), foot_l=(-1.7, 0, 0, 0, 6))
KATAHIZA = dict(foot_r=(2.8, 0, 4.4, -58, 10), foot_l=(-3.2, 0, -5.0, 0, 10))
KATATE_R = dict(leg_r=(74, 0, 6), shin_r=(-96, 0, 0))
TARE = dict(arm_l=(10, 0, -16), forearm_l=(30, 0, 0))
KAZE = dict(arm_l=(30, 0, -84), forearm_l=(26, 0, 0))                                    # 釣り合いを取って風に開く
KOSHI = dict(arm_l=(-26, 0, -46), forearm_l=(86, 0, 0), hand_l=(0, 0, 30))               # 腰に手

# 置き場（右手, 口の向き）
KATSU = P((7.4, 20.8, -4.6), (.30, .46, .84))                                            # 右肩に担ぐ。口は後ろの空
KAMA = P((7.6, 14.4, -3.6), (-.16, .24, -.96))                                           # 腰だめ。口は相手
RR = P((9.0, 17.2, .8), (.95, .02, .30))
LL = P((-4.6, 17.0, -5.4), (-.94, .02, .32))
CC = P((2.4, 16.4, -11.8), (-.04, -.06, -.99))
UU = P((3.6, 28.0, -.6), (.12, .66, .74))
DD = P((2.2, 12.0, -11.8), (-.04, -.54, -.84))
LOW = P((8.2, 11.4, .6), (.72, -.58, .38))
LUP = P((-3.4, 25.0, -3.6), (-.58, .74, .34))
TEN = P((4.6, 20.0, -7.6), (.04, .995, -.08))                                            # 口を天へ
KBN = B(-22, -8, 3, 4.0, .4)
KTU = B(-14, -4, 4, 2.4, 0)
KAMAE = (KATSU, KBN)


def k(name, h, L, W, H, F, feet=(NORI, NORI_R), E=KAMAE, **q):
    for a, b in dict(run=2.4, follow=2.0, settle=4.0, over=.14, osc=1.5, fade=(3, 5)).items():
        q.setdefault(a, b)
    return cut(name, h, L, W, H, F, E, feet, grip=G, **q)


def tama(name, L, keys, feet=(), loop='once', fade=(4, 6), free=None, look=(), ev=(), off=None, turns=None, base=NORI, legs=(), dense=None, grip=G):
    """筒の道を時刻で書く。keys=[(t, 置き場, 体[, 補間])]。off を書かなければ左手は空いたまま"""
    c = Ken(name, L, loop, fade=fade)
    c.grip = grip
    for q in keys:
        e = q[3] if len(q) > 3 else 'inout_sine'
        c.blade.append((q[0], st(q[1]), e))
        c.set(q[0], e, **{a: np.asarray(v, float) for a, v in q[2].items()})
    c.set(0, **ft(base), **KNEES, off=(0,), **TARE)
    for t, f in feet:
        c.set(t, 'inout_sine', **f)
    for t, f in legs:
        c.set(t, 'inout_sine', **f)
    for t, v in off or ():
        c.set(t, 'inout_sine', off=(v,))
    for t, f in free or ():
        c.set(t, 'inout_sine', **f)
    c.set(0, look=(0, 0, 0))
    for t, v in look:
        c.set(t, 'inout_sine', look=v)
    if turns:
        c.turns = {a: [(t, A(d), (x[0] if x else 'smooth')) for t, d, *x in v] for a, v in turns.items()}
    c.ev(*ev)
    c.dense = dense or (0, L)
    lift(c)
    c.wire(None)
    return c


# ================================================================ 立つ・乗る
def tamao_tatsu():
    """素の立ち姿。筒を肩に、左手は腰。鼻歌まじりに踵で拍子を取る"""
    c = pose_loop('tamao_tatsu', 96, (KATSU, KTU), feet=NORI, off=0, free=KOSHI, look=(4, 0, 4), sway=.8, grip=G, fade=(7, 7))
    for i in range(13):
        c.set(8 * i, 'inout_sine', hips_pos=A(.5 * (-1) ** (i // 2), -2.4 - .8 * (i % 2), 0), look=(4 + 3 * (i % 2), 4 * math.sin(i * .5), 5 * math.cos(i * .52)))
    return c


def tamao_kamae():
    """構え。凧の上で横に開き、膝で波に乗る。空いた左腕は風見のように開いて、指が揺れる"""
    c = Ken('tamao_kamae', 48, 'loop', fade=(6, 6))
    c.grip = G
    for i in range(9):
        a = math.tau * i / 8
        x, z = math.sin(a), math.cos(a)
        c.blade.append((6 * i, st(P((7.4 + .3 * x, 20.4 + .5 * z, -4.6), (.30 + .03 * x, .46 + .05 * z, .84))), 'linear'))
        c.set(6 * i, 'inout_sine', **B(-26 + 3 * x, -10 + 2 * z, 4 + 3 * x, 4.4 + .9 * z, .4, .5 * x), arm_l=(30 + 6 * z, 0, -80 - 7 * x), forearm_l=(26 + 8 * z, 0, 0), hand_l=(12 * x, 0, -8 * z))
    c.set(0, **ft(NORI_H), **KNEES, off=(0,), look=(2, 0, 2))
    c.dense = (0, 0)
    c.wire(None)
    return c


def tamao_susumu():
    """滑る。前の膝に乗り、上体を風へ倒す"""
    c = Ken('tamao_susumu', 32, 'loop', fade=(6, 6), speed=1.0)
    c.grip = G
    for i in range(9):
        a = math.tau * i / 8
        x, z = math.sin(a), math.cos(a)
        c.blade.append((4 * i, st(P((7.6, 20.0 + .4 * z, -4.0), (.34, .34 + .04 * z, .88))), 'linear'))
        c.set(4 * i, 'inout_sine', **B(-34 + 3 * x, -22 + 2 * z, 5 + 3 * x, 5.4 + .7 * z, 1.4, .4 * x), arm_l=(-10 + 7 * z, 0, -74 - 6 * x), forearm_l=(18 + 6 * z, 0, 0))
    c.set(0, **ft(NORI_H), **KNEES, off=(0,), look=(12, 0, 2))
    c.dense = (0, 0)
    c.wire(None)
    return c


def tamao_tomaru():
    """登場の止まり。凧を立てて風を殺し、つんのめって、片足で踏みとどまる"""
    return tama('tamao_tomaru', 40, [(0, KATSU, B(-34, -22, 5, 5.4, 1.4)), (6, P((8.0, 22.0, -2.0), (.40, .70, .60)), B(-20, 26, -4, 4.6, -2.6), 'out_quad'), (14, P((7.0, 19.0, -7.6), (.30, .80, -.40)), B(-6, -30, 6, 4.0, 2.4)), (24, KATSU, B(-16, 2, 2, 2.2, -.4)), (40, KATSU, KTU)],
                feet=[(0, NORI_H), (6, NORI_H), (14, dict(foot_l=(-1.6, 0, -4.6, 0, 6), foot_r=(2.8, 3.6, 5.0, -46, 20))), (24, NORI)], free=[(0, KAZE), (6, dict(arm_l=(80, 0, -70), forearm_l=(16, 0, 0))), (14, dict(arm_l=(20, 0, -100), forearm_l=(10, 0, 0))), (28, KOSHI)],
                look=[(6, (-10, 0, 0)), (14, (18, 0, 0)), (26, (6, 0, 6)), (40, (4, 0, 4))], ev=([2, 'sound:yasha.tama.tomaru'], [24, 'sound:yasha.tama.warau_ko']))


def tamao_rei():
    """挨拶。凧の上で一回りして見得、火縄の先を息で吹いて、にっと笑う"""
    SO = P((8.0, 25.0, -3.0), (.56, .80, .20))
    return tama('tamao_rei', 72, [(0, KATSU, KTU), (8, P((8.4, 15.0, -1.0), (.90, -.10, .42)), B(-50, -14, 0, 5.6, -.4)), (20, P((8.8, 17.0, -4.0), (.92, .10, -.36)), B(-10, -6, 0, 3.2, 0), 'out_quad'), (26, SO, B(12, 10, -4, .6, -.6), 'out_back'), (40, SO, B(12, 10, -4, .8, -.6)), (50, P((4.0, 20.0, -9.0), (-.30, .90, -.20)), B(6, -4, 0, 2.0, .2)), (58, P((4.0, 20.4, -8.8), (-.30, .90, -.20)), B(6, -10, 0, 2.2, .4)), (72, KATSU, KTU)],
                feet=[(0, NORI), (8, HIROI), (22, NORI_R), (46, NORI_R), (60, NORI)], turns=dict(spin=[(0, 0), (8, 0), (22, -360, 'inout_cubic'), (72, -360)]), free=[(0, KOSHI), (10, KAZE), (26, dict(arm_l=(60, 0, -96), forearm_l=(10, 0, 0), hand_l=(-30, 0, 0))), (42, dict(arm_l=(60, 0, -90), forearm_l=(14, 0, 0))), (56, KOSHI)],
                look=[(20, (0, 0, 0)), (26, (6, 0, 8)), (44, (4, 0, 6)), (52, (-10, -10, 0)), (62, (6, 0, 8)), (72, (4, 0, 4))], ev=([10, 'sound:yasha.tama.furu'], [25, 'sound:yasha.tama.hyoushigi'], [26, 'tama:hibana'], [53, 'sound:yasha.tama.fu'], [53, 'tama:fu']))


def tamao_agaru():
    """上がる。沈んで、凧の端を踏み込み、風ごと跳ねる"""
    return tama('tamao_agaru', 34, [(0, KATSU, KBN), (6, P((7.8, 17.0, -2.6), (.40, .20, .89)), B(-18, -26, 0, 8.6, .4)), (11, P((8.0, 24.0, -3.0), (.36, .70, .60)), B(-24, 16, 6, -1.4, -.6), 'out_expo'), (20, KATSU, B(-30, -16, 6, 5.4, .8)), (34, KATSU, KBN)],
                feet=[(0, NORI), (6, NORI_H), (30, NORI_H)], free=[(0, KAZE), (6, dict(arm_l=(-30, 0, -40), forearm_l=(20, 0, 0))), (11, dict(arm_l=(120, 0, -80), forearm_l=(10, 0, 0))), (22, KAZE)], look=[(6, (0, 0, 0)), (11, (26, 0, 0)), (24, (-8, 0, 0)), (34, (2, 0, 2))], ev=([5, 'sound:yasha.tama.haneru'], [8, 'tama:kaze']))


def tamao_oriru():
    """降りる。凧の鼻を下げて滑り降り、地すれすれで起こす"""
    return tama('tamao_oriru', 34, [(0, KATSU, KBN), (7, P((7.8, 21.0, -2.0), (.40, .60, .70)), B(-40, -34, 8, 6.8, 2.2)), (20, P((8.0, 19.0, -2.6), (.46, .30, .84)), B(-34, -10, -6, 7.4, -.4)), (27, KAMA, B(-20, -10, 2, 4.6, .8), 'out_back'), (34, KATSU, KBN)],
                feet=[(0, NORI_H)], free=[(0, KAZE), (7, dict(arm_l=(-30, 0, -70), forearm_l=(8, 0, 0))), (20, dict(arm_l=(50, 0, -96), forearm_l=(10, 0, 0))), (34, KAZE)], look=[(7, (14, 0, 0)), (20, (4, 0, 0))], ev=([3, 'sound:yasha.tama.suberu'], [20, 'tama:kaze']))


# ================================================================ 投げる
def tamao_nageru():
    """玉を投げる。左手の玉を火縄で擦り、体ごと上手から放る。9 tick で手を離れる"""
    return tama('tamao_nageru', 28, [(0, KATSU, KBN), (4.6, KATSU, B(40, 10, -4, 4.0, -1.0)), (9, P((8.0, 19.6, -2.0), (.44, .46, .77)), B(-52, -24, 6, 5.4, 1.8), 'in_quad'), (13, P((8.0, 19.4, -1.6), (.46, .42, .78)), B(-62, -28, 6, 5.8, 1.8), 'out_quad'), (28, KATSU, KBN)],
                feet=[(0, NORI_H)], free=[(0, KAZE), (4.6, dict(arm_l=(-20, 0, -118), forearm_l=(84, 0, 0), hand_l=(30, 0, 0))), (8, dict(arm_l=(140, 0, -40), forearm_l=(40, 0, 0), hand_l=(0, 0, 0))), (10.4, dict(arm_l=(74, 0, 4), forearm_l=(8, 0, 0), hand_l=(-40, 0, 0))), (16, dict(arm_l=(30, 0, 20), forearm_l=(24, 0, 0))), (28, {**KAZE, 'hand_l': (0, 0, 0)})], look=[(4, (-4, 0, 0)), (28, (2, 0, 2))], ev=([2, 'sound:yasha.tama.suru'], [2, 'tama:tedama'], [9, 'tama:hanasu']), fade=(3, 6))


def tamao_keriotosu():
    """蹴り落とす。玉を放り上げ、一回りして踵で落とす"""
    return tama('tamao_keriotosu', 32, [(0, KATSU, KBN), (4, KATSU, B(-30, -8, 0, 5.6, 0)), (9, P((8.6, 22.0, 0), (.70, .50, .50)), B(10, 16, -12, .8, -.8)), (13, P((8.6, 21.0, 0), (.70, .40, .58)), B(-20, -4, 4, 3.0, 0)), (32, KATSU, KBN)],
                feet=[(0, NORI_H), (4, NORI), (30, NORI_H)], legs=[(0, dict(footw_r=(1,))), (5, dict(footw_r=(1,))), (6.4, dict(footw_r=(0,), leg_r=(130, 0, 16), shin_r=(-30, 0, 0))), (9, dict(leg_r=(64, 0, 4), shin_r=(-4, 0, 0))), (12, dict(leg_r=(30, 0, 8), shin_r=(-20, 0, 0))), (15, dict(footw_r=(1,)))], turns=dict(spin=[(0, 0), (3, 0), (9, 360, 'out_quad'), (32, 360)]),
                free=[(0, KAZE), (3, dict(arm_l=(110, 0, -30), forearm_l=(30, 0, 0))), (9, dict(arm_l=(70, 0, -100), forearm_l=(10, 0, 0))), (32, KAZE)], ev=([2, 'tama:tedama'], [8, 'sound:yasha.tama.keri'], [9, 'tama:hanasu']), fade=(3, 6))


# ================================================================ 揺れる・墜ちる
def tamao_yureru():
    """凧が揺さぶられる。両腕を回して持ちこたえる"""
    K, F = [(0, KATSU, KBN)], [(0, KAZE)]
    for i in range(4):
        s = (-1) ** i * (1 - i * .2)
        K.append((3 + 5 * i, P((8.4, 20.0 + 3 * s, -3.0), (.60, .60 + .2 * s, .40)), B(-20 + 12 * s, 14 * s, 20 * s, 4.6, -.6 * s, 1.4 * s), 'out_quad' if i == 0 else 'inout_sine'))
        F.append((3 + 5 * i, dict(arm_l=(90 - 40 * s, 0, -96 + 34 * s), forearm_l=(14, 0, 0))))
    return tama('tamao_yureru', 34, K + [(34, KATSU, KBN)], feet=[(0, NORI_H)], free=F + [(34, KAZE)], look=[(4, (-20, 0, 8)), (12, (-16, 0, -8)), (24, (0, 0, 0))], fade=(1, 6), ev=([1, 'sound:yasha.tama.kya'],))


def tamao_ochiru():
    """墜ちる。凧ごときりもみ"""
    c = Ken('tamao_ochiru', 24, 'hold', fade=(2, 3))
    c.grip = G
    for i in range(7):
        a = math.tau * i / 4
        x, z = math.sin(a), math.cos(a)
        c.blade.append((4 * i, st(P((8.6, 24.0 + z, -2.0), (.50 + .2 * x, .80, .2 * z))), 'linear'))
        c.set(4 * i, 'inout_sine', **B(14 * x, 24 + 8 * z, 16 * x, 3.0, -.6), arm_l=(130 + 30 * z, 0, -70 - 20 * x), forearm_l=(20, 0, 0), look=(-14, 0, 12 * x))
    c.set(0, **ft(NORI_H), **KNEES, off=(0,))
    c.set(0, footw_r=(1,), footw_l=(1,))
    c.set(8, 'inout_sine', footw_r=(0,), footw_l=(0,), leg_r=(80, 0, 14), shin_r=(-60, 0, 0), leg_l=(50, 0, -16), shin_l=(-40, 0, 0))
    c.dense = (0, 0)
    c.ev([0, 'sound:yasha.tama.otto'])
    c.wire(None)
    return c


def tamao_hetaru():
    """尻もち。足を投げ出し、目を回して、頭のまわりに星でも飛んでいるようにふらふら。終わりごろ、頬を膨らませて立ち上がる"""
    NAGE = dict(footw_r=(0,), footw_l=(0,), leg_r=(82, 0, 14), shin_r=(-14, 0, 0), leg_l=(84, 0, -16), shin_l=(-26, 0, 0))
    OKU = P((8.8, 4.0, -5.0), (.92, .02, -.38))
    c = tama('tamao_hetaru', 112, [(0, P((8.6, 20.0, -2.0), (.50, .80, .20)), B(0, 24, 0, 6.0, -.6)), (4, OKU, B(0, 14, 0, 10.8, 0), 'in_quad'), (8, OKU, B(0, -10, 6, 10.6, .4), 'out_quad'), (84, OKU, B(0, -14, 0, 10.8, .4)), (94, OKU, B(10, -30, 0, 7.0, .4)), (104, P((8.0, 14.0, -4.0), (.60, .60, .40)), B(-14, 4, 0, 2.4, 0)), (112, KATSU, KTU)],
             feet=[(0, NORI_H), (80, KATAHIZA), (94, KATAHIZA), (106, NORI)], legs=[(0, dict(footw_r=(1,), footw_l=(1,))), (4, NAGE), (84, NAGE), (93, dict(footw_r=(1,), footw_l=(1,)))], free=[(0, dict(arm_l=(130, 0, -70), forearm_l=(20, 0, 0))), (5, dict(arm_l=(-34, 0, -30), forearm_l=(14, 0, 0))), (30, dict(arm_l=(-32, 0, -28), forearm_l=(18, 0, 0))), (40, dict(arm_l=(120, 0, 30), forearm_l=(120, 0, 0))), (66, dict(arm_l=(118, 0, 32), forearm_l=(118, 0, 0))), (80, dict(arm_l=(20, 0, -10), forearm_l=(60, 0, 0))), (106, KOSHI)], fade=(1, 6), ev=([4, 'sound:yasha.tama.shirimochi'], [4, 'fx:core/land_dust@root'], [70, 'sound:yasha.tama.mo']))
    for i in range(10):
        c.set(10 + 7 * i, 'inout_sine', look=(-8 + 8 * math.cos(i * 1.2), 10 * math.sin(i * 1.2), 14 * math.cos(i * 1.2) * (1 - i * .07)), chest=A(-6 + 4 * math.cos(i * 1.2), 5 * math.sin(i * 1.2), 8 * math.cos(i * 1.2) * (1 - i * .07)))
    c.set(84, 'inout_sine', look=(-4, 0, 0))
    c.set(104, 'inout_sine', look=(6, 0, 6))
    return c


def tamao_harikae():
    """張り替え。新しい紙を凧に叩きつけ、足で踏んで馴染ませ、風に乗せる"""
    return tama('tamao_harikae', 40, [(0, KATSU, KTU), (7, KATSU, B(10, 12, 0, 1.0, -.6)), (11, KATSU, B(-10, -52, 0, 8.6, .8), 'in_quad'), (16, KATSU, B(-4, -34, 0, 6.6, .4)), (20, KATSU, B(-10, -50, 0, 8.4, .8), 'in_quad'), (28, P((8.0, 24.0, -3.0), (.36, .74, .56)), B(-20, 12, 4, .4, -.6), 'out_back'), (40, KATSU, KBN)],
                feet=[(0, NORI), (22, NORI), (28, dict(foot_r=(3.6, 0, 3.4, 0, 46), foot_l=(-3.0, 3.0, -4.2, 10, 14))), (31, NORI_H)], free=[(0, TARE), (7, dict(arm_l=(150, 0, -40), forearm_l=(20, 0, 0))), (11, dict(arm_l=(70, 0, 4), forearm_l=(4, 0, 0), hand_l=(-60, 0, 0))), (16, dict(arm_l=(96, 0, -10), forearm_l=(30, 0, 0))), (20, dict(arm_l=(68, 0, 10), forearm_l=(4, 0, 0))), (28, {**KAZE, 'hand_l': (0, 0, 0)})], look=[(10, (-20, 0, 0)), (28, (10, 0, 6))], ev=([10, 'sound:yasha.tama.haru'], [19, 'sound:yasha.tama.haru'], [11, 'tama:haru'], [20, 'tama:haru'], [27, 'sound:yasha.tama.haneru']))


# ================================================================ 呼ぶ・仰ぐ・笑う
def tamao_yobu():
    """空へ呼びかける。片手を口に添え、筒の口を天へ突き上げる"""
    return tama('tamao_yobu', 70, [(0, KATSU, KTU), (8, P((7.0, 14.0, -6.0), (.30, .80, -.50)), B(-8, -14, 0, 4.6, 0)), (15, P((7.4, 27.0, -5.0), (.14, .985, -.10)), B(-10, 18, 0, .2, -.8), 'out_back'), (50, P((7.4, 27.4, -5.0), (.14, .985, -.10)), B(-10, 20, 0, .4, -.8)), (70, KATSU, KTU)],
                feet=[(0, NORI), (12, HIROI), (56, HIROI), (70, NORI)], free=[(0, KOSHI), (8, TARE), (16, dict(arm_l=(136, 0, 26), forearm_l=(118, 0, 0), hand_l=(0, 0, 0))), (52, dict(arm_l=(138, 0, 26), forearm_l=(116, 0, 0))), (66, KOSHI)], look=[(8, (0, 0, 0)), (15, (40, 0, 0)), (52, (42, 0, 0)), (70, (4, 0, 4))], ev=([14, 'sound:yasha.tama.yobu'], [15, 'tama:hibana'], [30, 'tama:hibana']))


def tamao_utsu():
    """打ち上げ。片膝をつき、筒を天へ立てて火を落とす。反動で腰まで沈む"""
    return tama('tamao_utsu', 48, [(0, KATSU, KTU), (9, TEN, B(-6, -16, 0, 6.6, 0)), (13, TEN, B(-6, -14, 0, 6.4, 0)), (14.6, P((4.6, 16.0, -7.6), (.04, .995, -.08)), B(-6, -24, 0, 8.6, .2), 'out_expo'), (24, TEN, B(-6, 2, 0, 6.2, -.2)), (48, KATSU, KTU)],
                feet=[(0, NORI), (9, KATAHIZA), (34, KATAHIZA), (48, NORI)], off=[(0, 0), (7, 1), (32, 1), (42, 0)], free=[(0, KOSHI)], look=[(9, (0, 0, 0)), (16, (-8, 0, 0)), (24, (44, 0, 0)), (36, (40, 0, 0)), (48, (4, 0, 4))], ev=([13, 'tama:utsu'], [13, 'sound:yasha.tama.uchiage']))


def tamao_miageru():
    """見上げる。口が少し開いて、筒が下がって、ただ空を見る"""
    LO = P((8.2, 11.0, -3.0), (.30, -.62, -.72))
    c = tama('tamao_miageru', 90, [(0, KATSU, KTU), (16, LO, B(-8, 16, 0, 1.4, -.6)), (90, LO, B(-8, 20, 0, 1.2, -.8))], loop='hold', feet=[(0, NORI), (14, SOROE)], free=[(0, KOSHI), (18, dict(arm_l=(4, 0, -12), forearm_l=(16, 0, 0)))], look=[(16, (44, 0, 0)), (50, (48, 6, 4)), (90, (48, 0, 0))])
    return c


def tamao_warau():
    """腹を抱えて笑う。膝を叩き、凧も一緒に揺れる"""
    c = tama('tamao_warau', 44, [(0, KATSU, KTU), (6, KATSU, B(0, 16, 0, 2.0, -.6)), (12, KATSU, B(0, -28, 0, 4.4, 0)), (34, KATSU, B(0, -20, 0, 3.8, 0)), (44, KATSU, KTU)], feet=[(0, NORI)], free=[(0, KOSHI), (6, dict(arm_l=(60, 0, 20), forearm_l=(110, 0, 0)))], look=[(6, (24, 0, 6)), (12, (-4, 0, 4)), (36, (8, 0, 6)), (44, (4, 0, 4))], ev=([4, 'sound:yasha.tama.warau'],))
    for i in range(6):
        c.set(13 + 3.4 * i, 'inout_sine', chest=A(-14 + 8 * (i % 2), 0, 3 * (-1) ** i), hips_pos=A(0, -4.4 + 1.0 * (i % 2), 0), arm_l=(40 - 22 * (i % 2), 0, 10), forearm_l=(70 - 30 * (i % 2), 0, 0))
    c.set(42, 'inout_sine', **KOSHI)
    return c


def tamao_iki():
    """息をつく。筒を杖に、手の甲で汗をぬぐい、肩で息"""
    TU = P((6.6, 15.4, -8.0), (.06, -.99, -.10))
    c = tama('tamao_iki', 76, [(0, KATSU, KBN), (8, TU, B(0, -26, 0, 5.0, .6)), (64, TU, B(0, -20, 0, 4.4, .4)), (76, KATSU, KBN)], feet=[(0, NORI), (6, HIROI), (66, HIROI), (76, NORI_H)], free=[(0, KAZE), (10, dict(arm_l=(40, 0, 8), forearm_l=(40, 0, 0))), (26, dict(arm_l=(40, 0, 8), forearm_l=(42, 0, 0))), (32, dict(arm_l=(126, 0, 34), forearm_l=(118, 0, 0))), (42, dict(arm_l=(130, 0, -14), forearm_l=(104, 0, 0))), (50, dict(arm_l=(38, 0, 8), forearm_l=(40, 0, 0))), (76, KAZE)], look=[(8, (-14, 0, 0)), (30, (-10, 0, 0)), (40, (4, 0, 8)), (60, (0, 0, 0)), (76, (2, 0, 2))], ev=([6, 'sound:yasha.tama.iki'], [38, 'sound:yasha.tama.iki']))
    for i in range(9):
        c.set(10 + 6 * i, 'inout_sine', chest=A(-14 + 7 * (i % 2), 0, 0), hips_pos=A(0, -5.0 + .6 * (i % 2), -.5))
    return c


# ================================================================ 返し・遠間
def tamao_bakuchiku():
    """爆竹。帯から束を抜き、足元へ落として、舌を出して退く"""
    return tama('tamao_bakuchiku', 48, [(0, KATSU, KBN), (4, KATSU, B(20, -10, 0, 4.6, 0)), (8, KATSU, B(-30, -30, 4, 6.0, 1.2), 'in_quad'), (13, P((8.0, 23.0, -2.4), (.40, .66, .64)), B(-10, 22, -4, 2.4, -2.0), 'out_quad'), (30, KATSU, B(-16, 10, 0, 3.0, -1.0)), (48, KATSU, KBN)], feet=[(0, NORI_H)],
                free=[(0, KAZE), (4, dict(arm_l=(-10, 0, 10), forearm_l=(80, 0, 0))), (8, dict(arm_l=(60, 0, -6), forearm_l=(6, 0, 0), hand_l=(-40, 0, 0))), (13, dict(arm_l=(110, 0, -70), forearm_l=(14, 0, 0), hand_l=(0, 0, 0))), (28, dict(arm_l=(120, 0, 24), forearm_l=(128, 0, 0))), (48, KAZE)], look=[(8, (-14, 0, 0)), (14, (6, 0, 0)), (28, (8, 0, 12)), (48, (2, 0, 2))], ev=([3, 'sound:yasha.tama.suru'], [8, 'tama:hanasu']))


def tamao_kemuri():
    """煙玉。足元へ叩きつける"""
    return tama('tamao_kemuri', 20, [(0, KATSU, KBN), (3, KATSU, B(10, 20, 0, 1.0, -.6)), (6, KATSU, B(-20, -40, 0, 8.0, .8), 'in_quad'), (20, KATSU, B(-14, -34, 0, 8.2, .6))], loop='hold', feet=[(0, NORI_H)], free=[(0, KAZE), (3, dict(arm_l=(168, 0, -30), forearm_l=(40, 0, 0))), (6, dict(arm_l=(50, 0, 0), forearm_l=(4, 0, 0), hand_l=(-40, 0, 0)))], look=[(6, (-10, 0, 0))], ev=([5, 'sound:yasha.tama.nageru'],))


def tamao_otoshi():
    """真上から。凧を足の下で畳むように引きつけ、両足で踏み落とす。22 tick で着く"""
    c = tama('tamao_otoshi', 60, [(0, P((8.0, 24.0, -2.0), (.40, .74, .54)), B(-20, 10, 0, 4.0, -.4)), (12, P((8.0, 25.0, -2.0), (.40, .74, .54)), B(-20, 18, 0, 2.0, -.6)), (15, P((8.0, 23.0, -2.0), (.44, .64, .62)), B(-20, -20, 0, 9.0, 0)), (22, P((8.0, 17.0, -3.0), (.44, .30, .84)), B(-20, -34, 0, 10.0, .4), 'in_quad'), (28, P((8.0, 17.6, -3.0), (.44, .34, .82)), B(-20, -28, 0, 8.4, .4)), (46, P((8.0, 18.0, -3.0), (.44, .36, .82)), B(-20, -22, 0, 7.0, .4)), (60, KATSU, KBN)],
             feet=[(0, NORI_H)], free=[(0, dict(arm_l=(130, 0, -80), forearm_l=(14, 0, 0))), (14, dict(arm_l=(150, 0, -60), forearm_l=(14, 0, 0))), (22, dict(arm_l=(40, 0, -30), forearm_l=(10, 0, 0), hand_l=(-40, 0, 0))), (46, dict(arm_l=(36, 0, -30), forearm_l=(16, 0, 0))), (60, {**KAZE, 'hand_l': (0, 0, 0)})], look=[(0, (-34, 0, 0)), (22, (-10, 0, 0)), (34, (2, 0, 0))], ev=([14, 'sound:yasha.tama.otosu'],), fade=(1, 6))
    for i in range(4):
        c.set(30 + 4 * i, 'inout_sine', chest=A(-13 + 4 * (i % 2), -6, 5 * (-1) ** i))
    return c


def _fuku(c, a, b, amp=1.0):
    """筒が火を噴いている間の、細かい震え"""
    def f(t, v):
        w = min(1, max(0, (t - a) / 1.5)) * min(1, max(0, (b - t) / 3)) * amp
        if w <= 0:
            return
        q = math.sin(t * 5.1) + .6 * math.sin(t * 8.7 + 1)
        v['hand'] = v['hand'] + A(.10 * q, .16 * math.sin(t * 6.3), .22 * math.sin(t * 7.7)) * w
        v['chest'] = v['chest'] + A(.5 * math.sin(t * 6.3), .4 * q, .4 * math.sin(t * 4.7)) * w
        v['hips_pos'] = v['hips_pos'] + A(0, .10 * math.sin(t * 6.3), 0) * w
    c.add(f)
    return c


OSAE = dict(arm_l=(62, 0, 34), forearm_l=(58, 0, 0), hand_l=(-20, 0, 0))                 # 左手で、筒の上の把手を押さえる
FUKI = P((6.4, 13.6, -5.6), (-.06, .10, -.99))                                           # 腰だめで噴く


def tamao_tezutsu():
    """手筒。火縄を口へ落とし、腰だめに抱えて、16 tick から 44 tick まで噴きつづける。終わりに、ふうと口を吹く"""
    c = tama('tamao_tezutsu', 62, [(0, KATSU, KBN), (7, P((6.8, 15.0, -5.0), (.06, .62, -.78)), B(-22, -4, 0, 4.4, 0)), (13, FUKI, B(-26, -14, 3, 6.2, .8)), (16, FUKI, B(-26, -20, 3, 6.8, 1.2)), (17.4, P((6.6, 13.8, -4.4), (-.06, .14, -.99)), B(-24, -12, 3, 7.0, -.4), 'out_expo'), (30, P((6.6, 13.8, -4.6), (-.02, .12, -.99)), B(-22, -14, 3, 6.8, 0)), (44, P((6.6, 13.8, -4.6), (-.08, .12, -.99)), B(-28, -14, 3, 6.8, 0)), (51, P((4.0, 17.6, -8.0), (-.10, .96, -.26)), B(-6, -8, 0, 3.4, .2)), (56, P((4.0, 17.8, -8.0), (-.10, .96, -.26)), B(-6, -12, 0, 3.6, .4)), (62, KATSU, KBN)],
             feet=[(0, NORI_H)], free=[(0, KAZE), (6, dict(arm_l=(96, 0, 30), forearm_l=(70, 0, 0))), (13, OSAE), (45, OSAE), (52, KOSHI), (62, {**KAZE, 'hand_l': (0, 0, 0)})], look=[(7, (-8, 0, 0)), (14, (0, 0, 0)), (52, (-12, -8, 0)), (62, (2, 0, 2))], ev=([6, 'sound:yasha.tama.suru'], [54, 'sound:yasha.tama.fu'], [54, 'tama:fu']))
    return _fuku(c, 16, 44)


def tamao_nezumi():
    """鼠花火。左手で帯から次々に抜いて、地へ転がす。五拍子"""
    F, K, ev = [(0, KAZE)], [(0, KATSU, KBN), (6, KATSU, B(10, -14, 0, 5.2, .4))], [[8, 'sound:yasha.tama.suru']]
    for i in range(5):
        t = 12 + 5 * i
        s = (-1) ** i
        F += [(t - 2.4, dict(arm_l=(-6, 0, 12), forearm_l=(86, 0, 0))), (t, dict(arm_l=(54, 0, -30 - 14 * s), forearm_l=(8, 0, 0), hand_l=(-30, 0, 0)))]
        K += [(t - 2.4, KATSU, B(16 * s, -14, 0, 5.4, .2)), (t, KATSU, B(-26 + 10 * s, -28, 4 * s, 6.4, .8), 'in_quad')]
        ev += [[t, 'sound:yasha.tama.nageru'], [t, 'tama:hanasu']]
    return tama('tamao_nezumi', 56, K + [(42, KATSU, B(-10, 6, 0, 3.0, -.4)), (56, KATSU, KBN)], feet=[(0, NORI_H)], free=F + [(40, dict(arm_l=(100, 0, -60), forearm_l=(20, 0, 0), hand_l=(0, 0, 0))), (56, KAZE)], look=[(10, (-16, 0, 0)), (36, (-12, 0, 0)), (44, (6, 0, 8)), (56, (2, 0, 2))], ev=ev)


def tamao_ryuu():
    """龍勢。火矢を筒の口に差し、肩に載せて、三度打つ"""
    KT = P((7.0, 21.6, -5.6), (-.04, .10, -.99))
    K = [(0, KATSU, KBN), (8, KT, B(-24, -6, 0, 5.0, .4))]
    F = [(0, KAZE), (8, dict(arm_l=(110, 0, 26), forearm_l=(50, 0, 0)))]
    ev = [[4, 'sound:yasha.tama.sasu']]
    for i in range(3):
        t = 14 + 10 * i
        K += [(t - .4, KT, B(-24, -12, 0, 5.4, .8)), (t + 1, P((7.0, 22.6, -3.4), (-.02, .26, -.96)), B(-20, 8, 0, 6.0, -1.0), 'out_expo'), (t + 7, KT, B(-24, -8, 0, 5.0, .4))]
        F += [(t + 1, dict(arm_l=(96, 0, 24), forearm_l=(56, 0, 0))), (t + 4, dict(arm_l=(10, 0, 10), forearm_l=(96, 0, 0))), (t + 8, dict(arm_l=(110, 0, 26), forearm_l=(50, 0, 0)))]
        ev += [[t, 'tama:utsu'], [t, 'sound:yasha.tama.ryuu']]
        if i < 2:
            ev.append([t + 6, 'sound:yasha.tama.sasu'])
    return tama('tamao_ryuu', 58, K + [(58, KATSU, KBN)], feet=[(0, NORI_H)], free=F + [(58, KAZE)], look=[(8, (0, 0, 0)), (58, (2, 0, 2))], ev=ev)


def tamao_ryuu_ichi():
    """火矢を一本だけ。昇ってくる者へ、上から"""
    KT = P((7.2, 19.4, -4.6), (.02, -.10, -.99))
    K = [(0, KATSU, KTU), (8, KT, B(-24, -14, 0, 5.2, .8)), (9.6, KT, B(-24, -14, 0, 5.4, .8)), (11, P((7.0, 22.6, -3.4), (-.02, .26, -.96)), B(-20, 8, 0, 6.0, -1.0), 'out_expo'), (17, KT, B(-24, -8, 0, 5.0, .4)), (26, KATSU, KBN)]
    F = [(0, KAZE), (6, dict(arm_l=(110, 0, 26), forearm_l=(50, 0, 0))), (11, dict(arm_l=(96, 0, 24), forearm_l=(56, 0, 0))), (26, KAZE)]
    return tama('tamao_ryuu_ichi', 26, K, feet=[(0, NORI_H)], free=F, look=[(6, (-14, 0, 0)), (26, (2, 0, 2))], ev=[[1, 'sound:yasha.tama.sasu'], [10, 'tama:utsu'], [10, 'sound:yasha.tama.ryuu']])


def sora_oriru():
    """逆さ花火で、相手が空を落ちる姿。腹を下に、手足をいっぱいに広げて風を受ける"""
    s = lambda t, n, k, o: math.sin(math.tau * (t / n * k + o))
    c = Clip('player/sora_oriru', 24, 'loop', mask='full', fade=(6, 5), air=True)
    v3 = lambda x, y, z: np.array([x, y, z], float)
    c.add(lambda t, v: v.update({
        'hips': v3(-84 + 2 * s(t, 24, 1, 0), 0, 4 * s(t, 24, 1, .2)), 'hips_pos': v3(0, .6 * s(t, 24, 1, .1), 0), 'torso': v3(8, 0, 1.5 * s(t, 24, 1, .3)), 'chest': v3(12 + 1.5 * s(t, 24, 2, 0), 0, 0), 'head': v3(30, 0, -3 * s(t, 24, 1, .2)),
        'arm_r': v3(24 + 5 * s(t, 24, 4, .1), -16, 104 + 4 * s(t, 24, 1, .35)), 'arm_l': v3(24 + 5 * s(t, 24, 4, .22), 16, -104 + 4 * s(t, 24, 1, .35)),
        'forearm_r': v3(48 + 6 * s(t, 24, 4, -.02), 0, 0), 'forearm_l': v3(48 + 6 * s(t, 24, 4, .1), 0, 0), 'hand_r': v3(-14 + 7 * s(t, 24, 4, -.1), 0, 0), 'hand_l': v3(-14 + 7 * s(t, 24, 4, .02), 0, 0),
        'leg_r': v3(-6 + 5 * s(t, 24, 3, .4), 0, 22), 'leg_l': v3(-6 + 5 * s(t, 24, 3, .55), 0, -22), 'shin_r': v3(-52 + 6 * s(t, 24, 3, .3), 0, 0), 'shin_l': v3(-52 + 6 * s(t, 24, 3, .45), 0, 0), 'ankle_r': v3(-30, 0, 0), 'ankle_l': v3(-30, 0, 0)}))
    return c


# ================================================================ 大技
def tamao_midare():
    """乱れ筒の指揮。筒をばちに見立てて、宙の太鼓を打つ"""
    K, ev = [(0, KATSU, KTU), (10, P((8.0, 26.0, -3.0), (.40, .88, .20)), B(-10, 14, 0, 1.0, -.4))], []
    F = [(0, KOSHI), (10, dict(arm_l=(150, 0, -40), forearm_l=(24, 0, 0)))]
    for i in range(4):
        t = 16 + 9 * i
        s = (-1) ** i
        K += [(t, P((7.0, 17.0, -8.6), (.10, .10, -.99)) if s > 0 else P((8.0, 25.0, -3.0), (.40, .88, .20)), B(-16 * s, -16 if s > 0 else 8, 0, 4.6 if s > 0 else 1.4, .2), 'in_quad')]
        F += [(t, dict(arm_l=(150, 0, -40) if s > 0 else (60, 0, -10), forearm_l=(24, 0, 0)))]
        ev += [[t, 'sound:yasha.tama.don']]
    return tama('tamao_midare', 64, K + [(64, KATSU, KTU)], feet=[(0, NORI), (10, HIROI), (52, HIROI), (64, NORI)], free=F + [(64, KOSHI)], look=[(10, (10, 0, 0)), (50, (6, 0, 6)), (64, (4, 0, 4))], ev=ev)


def tamao_sasu():
    """地の筒へ、上から火を投げて点す"""
    return tama('tamao_sasu', 26, [(0, KATSU, KTU), (5, KATSU, B(26, 12, 0, 2.6, -.6)), (9, KATSU, B(-40, -26, 4, 5.0, 1.2), 'in_quad'), (26, KATSU, KTU)], feet=[(0, NORI)], free=[(0, KOSHI), (5, dict(arm_l=(20, 0, -130), forearm_l=(60, 0, 0))), (9, dict(arm_l=(80, 0, 10), forearm_l=(6, 0, 0), hand_l=(-40, 0, 0))), (13, dict(arm_l=(40, 0, 30), forearm_l=(20, 0, 0))), (26, {**KOSHI})], look=[(8, (-20, 0, 0)), (26, (4, 0, 4))], ev=([8, 'sound:yasha.tama.suru'], [9, 'tama:hanasu']), fade=(3, 6))


def tamao_taki():
    """滝仕掛け。見えない縄を、えいさ、えいさと手繰る"""
    K, F, ev = [(0, KATSU, KTU)], [(0, KOSHI)], []
    for i in range(4):
        t = 8 + 11 * i
        K += [(t, KATSU, B(-30, -18, 0, 4.4, 1.0)), (t + 6, KATSU, B(10, 18, 0, 5.8, -1.4), 'inout_cubic')]
        F += [(t, dict(arm_l=(118, 0, -4), forearm_l=(6, 0, 0))), (t + 6, dict(arm_l=(20, 0, -20), forearm_l=(104, 0, 0)))]
        ev += [[t + 3, 'sound:yasha.tama.taguru']]
    return tama('tamao_taki', 66, K + [(56, P((8.0, 26.0, -3.0), (.40, .88, .20)), B(-20, 14, 0, 1.0, -.4), 'out_back'), (66, KATSU, KTU)], feet=[(0, NORI_H)], free=F + [(56, dict(arm_l=(130, 0, -60), forearm_l=(10, 0, 0))), (66, KOSHI)], look=[(8, (8, 0, 0)), (48, (4, 0, 0)), (56, (20, 0, 0)), (66, (4, 0, 4))], ev=ev)


def tamao_shaku():
    """尺玉。肩の筒を背へ回し、抱えるほどの玉を両手で頭の上まで差し上げて、54 tick で放る。あとは返ってくるたびに足で蹴る構え"""
    SE = P((7.8, 21.0, -1.0), (.40, .30, .87))
    return tama('tamao_shaku', 78, [(0, KATSU, KTU), (10, SE, B(-4, -34, 0, 6.8, .6)), (26, SE, B(-4, -36, 0, 7.2, .8)), (42, SE, B(-4, 18, 0, .6, -.8), 'inout_cubic'), (49, SE, B(-4, 30, 0, 2.6, -1.6)), (54, SE, B(-10, -30, 0, 5.0, 1.8), 'in_quad'), (60, SE, B(-10, -34, 0, 5.4, 1.8)), (78, KATSU, KBN)],
                feet=[(0, NORI), (10, HIROI), (46, HIROI), (54, NORI_R), (70, NORI_H)], free=[(0, KOSHI), (10, dict(arm_l=(74, 0, 14), forearm_l=(20, 0, 0))), (26, dict(arm_l=(76, 0, 16), forearm_l=(24, 0, 0))), (42, dict(arm_l=(170, 0, 4), forearm_l=(24, 0, 0), hand_l=(40, 0, 0))), (49, dict(arm_l=(184, 0, 4), forearm_l=(40, 0, 0))), (54, dict(arm_l=(92, 0, 0), forearm_l=(4, 0, 0), hand_l=(-30, 0, 0))), (78, {**KAZE, 'hand_l': (0, 0, 0)})], look=[(10, (-20, 0, 0)), (42, (30, 0, 0)), (54, (0, 0, 0)), (78, (2, 0, 2))], ev=([24, 'sound:yasha.tama.fun'], [26, 'tama:motsu'], [53, 'sound:yasha.tama.nageru_omo'], [54, 'tama:hanasu']))


def tamao_nobori():
    """昇り灯籠。両手をゆっくり、下から上へ。灯りがいっせいに浮く"""
    c = tama('tamao_nobori', 150, [(0, KATSU, KTU), (14, P((8.6, 10.6, -5.0), (.66, .30, -.69)), B(0, -26, 0, 5.4, .4)), (40, P((8.6, 10.6, -5.0), (.66, .30, -.69)), B(0, -28, 0, 5.8, .4)), (96, P((8.4, 25.0, -5.0), (.50, .86, -.10)), B(0, 20, 0, .4, -.8)), (134, P((8.4, 25.4, -5.0), (.50, .86, -.10)), B(0, 22, 0, .4, -.8)), (150, KATSU, KTU)],
             feet=[(0, NORI), (12, HIROI), (138, HIROI), (150, NORI)], free=[(0, KOSHI), (14, dict(arm_l=(30, 0, -30), forearm_l=(14, 0, 0), hand_l=(40, 0, 0))), (40, dict(arm_l=(28, 0, -30), forearm_l=(14, 0, 0))), (96, dict(arm_l=(130, 0, -56), forearm_l=(14, 0, 0), hand_l=(20, 0, 0))), (134, dict(arm_l=(132, 0, -58), forearm_l=(14, 0, 0))), (150, {**KOSHI})], look=[(14, (-20, 0, 0)), (44, (-16, 0, 0)), (96, (40, 0, 0)), (134, (40, 0, 0)), (150, (4, 0, 4))], ev=([40, 'sound:yasha.tama.tomoru'],))
    return c


def tamao_sakasa():
    """逆さ花火。相手へ手を差し出し、くるりと凧ごと裏返って、空へ引き上げる"""
    return tama('tamao_sakasa', 120, [(0, KATSU, KTU), (16, KATSU, B(-20, -24, 6, 4.0, 1.4)), (44, KATSU, B(-20, -26, 6, 4.4, 1.6)), (56, P((8.0, 17.0, -3.0), (.44, .30, .84)), B(-20, -30, 0, 9.0, .6)), (63, P((8.2, 27.0, -4.0), (.24, .96, .10)), B(-20, 26, 0, -1.6, -1.0), 'out_expo'), (90, P((8.2, 27.0, -4.0), (.24, .96, .10)), B(-20, 20, 0, .2, -.8)), (120, KATSU, KBN)],
                feet=[(0, NORI), (16, NORI_H)], free=[(0, KOSHI), (16, dict(arm_l=(80, 0, -10), forearm_l=(8, 0, 0), hand_l=(20, 0, 0))), (44, dict(arm_l=(82, 0, -10), forearm_l=(8, 0, 0))), (52, dict(arm_l=(60, 0, 10), forearm_l=(80, 0, 0))), (63, dict(arm_l=(170, 0, -20), forearm_l=(6, 0, 0), hand_l=(0, 0, 0))), (120, KAZE)], look=[(16, (0, 0, 8)), (56, (0, 0, 0)), (63, (46, 0, 0)), (96, (30, 0, 0)), (120, (2, 0, 2))], ev=([15, 'sound:yasha.tama.warau_ko'], [60, 'sound:yasha.tama.haneru'], [61, 'tama:kaze']))


# ================================================================ 打ち合い
def tamao_yoko():
    """横なぎ。筒の重さを腰で振り、口から火の粉がこぼれる"""
    return k('tamao_yoko', 10, 28, (RR, B(-76, -8, -4, 5.0, 0)), (CC, B(8, -16, 2, 5.4, 2.6)), (LL, B(74, -8, 8, 3.8, 2.4)), ev=[[8, 'sound:yasha.tama.furu'], [10, 'tama:hibana']])


def tamao_kaesu():
    """返し。左から戻しながら、半歩跳ねる"""
    return k('tamao_kaesu', 9, 26, (LL, B(76, -6, 6, 4.6, 1.0)), (CC, B(-8, -14, -2, 4.6, 2.8)), (RR, B(-70, -6, -8, 3.4, 2.6)), (NORI_R, NORI), prev='tamao_yoko', ev=[[7, 'sound:yasha.tama.furu'], [9, 'tama:hibana']])


def tamao_tate():
    """大太鼓。跳び上がって、頭の後ろから真下へ"""
    return k('tamao_tate', 13, 36, (UU, B(-8, 24, 0, -1.6, -1.2)), (DD, B(4, -34, 0, 7.6, 4.2)), (P((1.8, 10.0, -11.6), (-.04, -.60, -.80)), B(2, -44, 0, 8.8, 4.6)), run=2.8, follow=1.3, over=.03, hold=4, osc=.8, legs=[(0, dict(**NORI, footw_r=(1,), footw_l=(1,), **KNEES)), (6, dict(foot_r=(3.4, 4.0, 1.0, -30, 30), foot_l=(-3.2, 5.0, -2.0, -26, 14)), 'out_quad'), (12.6, dict(foot_r=(3.4, 0, -6.4, 0, 14), foot_l=(-3.8, 0, 3.6, -14, 34)), 'in_quad'), (26, dict(foot_r=(3.4, 0, -6.4, 0, 14), foot_l=(-3.8, 0, 3.6, -14, 34))), (35, NORI, 'inout_sine')],
             ev=[[3, 'sound:yasha.tama.haneru'], [11, 'sound:yasha.tama.furu_omo'], [13, 'fx:core/land_dust@root'], [13, 'tama:hibana'], [13, 'sound:yasha.tama.don']])


def tamao_keri():
    """蹴り。筒を肩に残したまま、横へ高く蹴り抜く"""
    SO = P((8.6, 21.0, -1.6), (.60, .60, .52))
    return tama('tamao_keri', 26, [(0, KATSU, KBN), (5, SO, B(-30, -6, 6, 4.6, 0)), (9, SO, B(30, 22, -26, 1.6, .8), 'in_quad'), (12, SO, B(40, 20, -24, 2.0, .8)), (26, KATSU, KBN)], feet=[(0, NORI), (5, NORI_R), (22, NORI)], legs=[(0, dict(footw_l=(1,))), (4.6, dict(footw_l=(1,))), (6.4, dict(footw_l=(0,), leg_l=(60, 0, -40), shin_l=(-110, 0, 0))), (9, dict(leg_l=(84, 0, -34), shin_l=(-4, 0, 0))), (11.4, dict(leg_l=(80, 0, -10), shin_l=(-14, 0, 0))), (15, dict(leg_l=(40, 0, -6), shin_l=(-60, 0, 0), footw_l=(0,))), (18, dict(footw_l=(1,)))],
                free=[(0, KAZE), (5, dict(arm_l=(50, 0, 10), forearm_l=(80, 0, 0))), (9, dict(arm_l=(-10, 0, -80), forearm_l=(20, 0, 0))), (26, KAZE)], look=[(9, (0, 0, 0))], ev=([7.4, 'sound:yasha.tama.keri'], [9, 'hit']), fade=(3, 5))


def tamao_mawari():
    """独楽。踵で一回転、火の輪を引く"""
    return k('tamao_mawari', 13, 34, (RR, B(-54, -4, 0, 4.2, 0)), (P((8.6, 16.6, -7.0), (.54, 0, -.84)), B(-10, -8, 0, 4.6, 1.0)), (P((8.8, 17.0, -4.6), (.84, .06, -.54)), B(-20, -4, 0, 3.6, .6)), feet=(SOROE, HIROI), run=4.6, turns=dict(spin=[(0, 0), (6, -40, 'in_quad'), (15.6, 320, 'out_cubic'), (21, 360)]), ev=[[5, 'sound:yasha.tama.furu_omo'], [8, 'tama:wa'], [13, 'tama:hibana']])


def tamao_ashi():
    """足払い。しゃがんで、筒を地に這わせる"""
    return k('tamao_ashi', 12, 32, (LOW, B(-72, -22, -8, 9.0, .2)), (P((2.6, 9.6, -11.0), (-.06, -.36, -.93)), B(4, -34, 2, 9.6, 2.4)), (P((-5.4, 10.2, -4.8), (-.93, -.24, .26)), B(66, -28, 8, 8.8, 2.2)), look=(-6, 0, 0), ev=[[10, 'sound:yasha.tama.furu'], [12, 'tama:hibana']])


def tamao_tsuki():
    """口で突く。踏み込みざま、鼻先で火花を鳴らす"""
    w, h, f = P((8.4, 15.6, 2.6), (-.14, .08, -.99)), P((2.8, 17.0, -12.0), (-.05, .06, -.99)), P((2.6, 16.8, -13.0), (-.05, .06, -.99))
    return k('tamao_tsuki', 12, 30, (w, B(-52, -4, 0, 5.4, -1.8)), (h, B(26, -14, 0, 5.4, 4.8)), (f, B(30, -16, 0, 5.6, 5.4)), run=1.8, follow=1.2, over=.02, hold=2, osc=.6, ev=[[10, 'sound:yasha.tama.tsuki'], [12, 'tama:fuku']])


def tamao_hi():
    """火吹き。筒を抱えて一回転、腰だめから至近で噴く"""
    c = k('tamao_hi', 16, 42, (P((7.6, 14.0, 0), (.30, .30, -.90)), B(-60, -2, 0, 5.0, -1.2)), (FUKI, B(-14, -18, 2, 6.6, 1.8)), (P((6.8, 14.0, -3.6), (-.06, .20, -.98)), B(-18, -4, 2, 7.0, -1.4)), feet=(NORI, NORI_H), run=1.6, follow=1.2, over=.02, hold=8, osc=.3, off=[(0, 0)], free=OSAE, turns=dict(spin=[(0, 0), (3, 0), (12, -360, 'inout_cubic'), (42, -360)]), ev=[[2, 'sound:yasha.tama.suru'], [15, 'sound:yasha.tama.tedu_ko'], [16, 'tama:fuku_oo']])
    return _fuku(c, 16, 26)


# ================================================================ 別れ
def tamao_suwaru():
    """初めて、地に座る。膝を抱えるように小さくなって、右手の線香花火を、息を止めて見ている"""
    OITA = P((9.6, 2.6, 1.0), (.90, .02, .42))
    SU = dict(footw_r=(0,), footw_l=(0,), leg_r=(122, 0, 5), shin_r=(-126, 0, 0), leg_l=(118, 0, -5), shin_l=(-122, 0, 0))
    c = tama('tamao_suwaru', 300, [(0, P((8.2, 11.0, -3.0), (.30, -.62, -.72)), B(-8, 0, 0, 2.4, 0)), (8, OITA, B(-14, -40, 0, 8.4, .6)), (14, OITA, B(-6, -20, 0, 9.4, .4)), (300, OITA, B(-6, -22, 0, 9.6, .4))], loop='hold', feet=[(0, SOROE)], legs=[(0, dict(footw_r=(1,), footw_l=(1,))), (3, dict(footw_r=(1,), footw_l=(1,))), (12, SU)], free=[(0, TARE), (14, dict(arm_l=(70, 0, 8), forearm_l=(36, 0, 0))), (22, dict(arm_l=(72, 0, 12), forearm_l=(34, 0, 0), hand_l=(-20, 0, 0)))], look=[(8, (-10, 0, 0)), (18, (4, 0, 4)), (28, (-24, 0, 0)), (60, (-26, 0, 0)), (100, (-24, 0, 4)), (150, (-14, 0, 0)), (170, (-26, 0, 0)), (238, (-28, 0, 0)), (250, (-20, 0, 0)), (268, (10, 0, 4)), (300, (12, 0, 4))], fade=(6, 10), ev=([10, 'sound:yasha.tama.suwaru'], [10, 'tama:suwaru']), dense=(0, 20))
    return c


def senkou_motsu():
    """相手の番。得物を膝の脇へ寝かせてしゃがみ、左手の線香花火を見つめる"""
    OITA = P((9.0, 4.0, 1.0), (.62, .02, .78))
    SU = dict(footw_r=(0,), footw_l=(0,), leg_r=(118, 0, 7), shin_r=(-124, 0, 0), leg_l=(114, 0, -7), shin_l=(-120, 0, 0))
    te = lambda k: dict(arm_l=(68 + k, 0, 10), forearm_l=(40 - k, 0, 0), hand_l=(-18, 0, 0))
    return tama('senkou_motsu', 60, [(0, OITA, B(-8, -20, 0, 9.0, .4)), (30, OITA, B(-9, -21, 0, 9.1, .4)), (60, OITA, B(-8, -20, 0, 9.0, .4))], loop='loop', feet=[(0, SOROE)], legs=[(0, SU), (60, SU)], free=[(0, te(0)), (30, te(1.6)), (60, te(0))], look=[(0, (-22, 0, 6)), (30, (-25, 0, 5)), (60, (-22, 0, 6))], fade=(10, 8), dense=(0, 0))


# ================================================================ 得物「宵花火」を手にした者の、溜めと放ち
KDA = P((6.6, 13.4, -5.0), (-.05, .06, -.997), ((7.4, -7.6, -11.0), (-.05, .06, -.997), (15, -19, -3)))
KDB = B(-24, -16, 3, 6.4, .8)
WL = dict(foot_r=(4.0, 0, 4.6, -6, 44), foot_l=(-3.4, 0, -6.6, 0, 10))


def tedutsu_tame_hold():
    """腰だめに抱えて、火縄の焼けるのを待つ。筒が、だんだん震えだす"""
    c = pose_loop('tedutsu_tame_hold', 24, (KDA, KDB), feet=WL, off=0, free=OSAE, look=(-2, 0, 0), sway=.4, grip=G, fade=(5, 2), eye_l=[(0, (-2.4, -4.4, -15.4), (-20, 6, -8), 60), (24, (-2.4, -4.4, -15.4), (-20, 6, -8), 60)])
    return _fuku(c, -4, 28, .35)


def tedutsu_tame():
    """放つ。5 tick で噴き、24 tick つづき、最後のハネで筒ごと跳ね上がる"""
    f = lambda *v: (v[0], v[1], v[2], v[3], (15, -19, -3))
    FU = f((6.8, 13.8, -3.6), (-.05, .10, -.99), (7.6, -7.0, -8.6), (-.05, .10, -.99))
    UP = f((7.0, 20.0, -3.0), (.10, .84, -.54), (8.6, -1.0, -9.6), (.10, .80, -.58))
    c = tama('tedutsu_tame', 56, [(0, KDA, KDB), (4, f((6.4, 13.0, -6.4), (-.05, .02, -1), (7.2, -8.0, -12.4), (-.05, .02, -1)), B(-26, -26, 3, 7.0, 2.0)), (5.6, FU, B(-22, -8, 3, 7.4, -.8), 'out_expo'), (16, FU, B(-22, -14, 3, 7.2, -.2)), (29, FU, B(-24, -16, 3, 7.4, .2)), (32, FU, B(-24, -18, 3, 7.8, .4)), (33.6, UP, B(-18, 22, 3, 3.4, -2.2), 'out_expo'), (40, UP, B(-18, 14, 3, 3.6, -1.6)), (56, (KATSU[0], KATSU[1], (8.0, -5.4, -12.6), (.52, .78, .34), (15, -17, -3)), B(-16, -8, 4, 3.2, .2))],
             base=WL, feet=[(30, WL), (34, dict(foot_r=(4.0, 0, 6.4, -14, 44), foot_l=(-3.4, .6, -5.0, 14, 10))), (44, WL)], free=[(0, OSAE), (30, OSAE), (34, dict(arm_l=(96, 0, -30), forearm_l=(30, 0, 0))), (56, dict(arm_l=(-14, 0, -40), forearm_l=(30, 0, 0), hand_l=(0, 0, 0)))], look=[(0, (-2, 0, 0)), (34, (6, 0, 0)), (56, (-1, 0, 0))], fade=(1, 5), ev=([5, 'hit'],))
    c.view('l', [(0, (-2.4, -4.4, -15.4), (-20, 6, -8), 60), (5.6, (-2.2, -3.8, -13.4), (-20, 6, -8), 60), (30, (-2.2, -3.8, -13.4), (-20, 6, -8), 60), (35, (-6.4, -2.4, -13), (-20, -8, -6), 54, 'out_cubic'), (56, (-9.4, -10.4, -10.5), (-13, -18, -3), 40, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [5, .6, 0, 0, 'in_quad'], [6, -2.4, 0, .4, 'out_quad'], [14, -.6, 0, 0, 'out_sine'], [32, -.4, 0, 0], [34, -4.0, .8, 1.0, 'out_quad'], [44, 0, 0, 0, 'inout_sine'], [56, 0, 0, 0]])
    return _fuku(c, 5, 30, 1.2)


ALL = [tamao_tatsu, tamao_kamae, tamao_susumu, tamao_tomaru, tamao_rei, tamao_agaru, tamao_oriru, tamao_nageru, tamao_keriotosu, tamao_yureru, tamao_ochiru, tamao_hetaru, tamao_harikae, tamao_yobu, tamao_utsu, tamao_miageru, tamao_warau, tamao_iki, tamao_bakuchiku, tamao_kemuri, tamao_otoshi, tamao_tezutsu, tamao_nezumi, tamao_ryuu, tamao_ryuu_ichi, sora_oriru,
       tamao_midare, tamao_sasu, tamao_taki, tamao_shaku, tamao_nobori, tamao_sakasa, tamao_yoko, tamao_kaesu, tamao_tate, tamao_keri, tamao_mawari, tamao_ashi, tamao_tsuki, tamao_hi, tamao_suwaru, senkou_motsu, tedutsu_tame_hold, tedutsu_tame]


def clips():
    return {f.__name__: f() for f in ALL}
