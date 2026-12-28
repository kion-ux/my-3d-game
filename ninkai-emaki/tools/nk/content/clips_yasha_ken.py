"""言霊の硯海（七忍夜叉・文曲）の動き。書の動きがそのまま武になっている老人。
起筆で沈み、送筆で腰ごと運び、収筆で止める。力は腕ではなく、床から膝、腰、背、肩、最後に穂先へ抜ける。打たない間は背が丸く、足は裸足でぺたぺた歩く。
大筆「硯海」は柄の尻から穂先まで 53。右手が要、左手は柄の後ろ（grip）。"""
import math

import numpy as np

from ..anim import Clip
from ..ken import KNEES, Ken, A, B, cut, ft, lift, pose_loop, st

FP = ((8.0, -5.4, -12.6), (.40, .30, -.86), (15, -17, -3))
P = lambda hand, d, fp=FP: (hand, d, *fp)
G = 8.0
ASHI = dict(foot_r=(2.6, 0, -1.6, 0, 12), foot_l=(-2.6, 0, 1.6, 0, 18))
MAE_R = dict(foot_r=(3.2, 0, -7.4, 0, 10), foot_l=(-3.2, 0, 5.4, -26, 28))              # 右を深く
MAE_L = dict(foot_l=(-3.2, 0, -7.0, 0, 10), foot_r=(3.2, 0, 5.4, -26, 28))
SOROE = dict(foot_r=(1.8, 0, 0, 0, 8), foot_l=(-1.8, 0, 0, 0, 8))
HIROI = dict(foot_r=(5.4, 0, -1.0, 0, 24), foot_l=(-5.4, 0, 1.0, 0, 24))
HIZA = dict(foot_r=(2.4, 0, 3.6, -64, 6), foot_l=(-2.4, 0, 3.6, -64, 6))                 # 正座
KATAHIZA = dict(foot_r=(2.6, 0, 4.4, -58, 8), foot_l=(-3.2, 0, -4.6, 0, 10))
HIGE = dict(arm_l=(58, 0, 26), forearm_l=(112, 0, 0), hand_l=(10, 0, 0))                 # 髭をしごく
TARE = dict(arm_l=(8, 0, -12), forearm_l=(26, 0, 0))

# 置き場（右手の位置, 穂先の向き）
TSUE = P((7.4, 17.6, -5.6), (.06, .995, .04))                                            # 杖のように立てる。穂は天
ORO = P((6.6, 15.4, -8.4), (-.10, -.42, -.90))                                          # 構え。穂先が紙に触れる寸前
KATSU = P((7.6, 22.4, -3.4), (.20, -.30, .93))                                           # 肩に担ぎ、穂を後ろに引きずる
RR = P((9.4, 16.8, .6), (.96, -.08, .28))
LL = P((-4.6, 16.8, -5.2), (-.95, -.02, .30))
CC = P((2.6, 15.8, -11.8), (-.04, -.16, -.99))
UU = P((3.4, 28.4, -1.4), (.12, .72, .68))
DD = P((2.2, 11.6, -11.8), (-.04, -.60, -.80))
LOW = P((8.0, 11.0, 0.0), (.74, -.60, .30))
LUP = P((-3.4, 25.2, -3.6), (-.60, .72, .34))
SB = B(-12, -14, 2, 3.6, .4)
KAMAE = (ORO, SB)


def k(name, h, L, W, H, F, feet=(ASHI, MAE_R), E=KAMAE, **q):
    for a, b in dict(run=2.6, follow=2.0, settle=4.6, over=.12, osc=1.2, fade=(3, 5)).items():
        q.setdefault(a, b)
    return cut(name, h, L, W, H, F, E, feet, grip=G, **q)


def fude(name, L, keys, feet=(), loop='once', fade=(4, 6), free=None, look=(), ev=(), off=None, turns=None, base=ASHI, legs=(), dense=None):
    """筆の道を時刻で書く。keys=[(t, 置き場, 体[, 補間])]"""
    c = Ken(name, L, loop, fade=fade)
    c.grip = G
    for q in keys:
        e = q[3] if len(q) > 3 else 'inout_sine'
        c.blade.append((q[0], st(q[1]), e))
        c.set(q[0], e, **{a: np.asarray(v, float) for a, v in q[2].items()})
    c.set(0, **ft(base), **KNEES, off=(1,), arm_l=(20, 0, -20), forearm_l=(40, 0, 0))
    for t, f in feet:
        c.set(t, 'inout_sine', **f)
    for t, f in legs:
        c.set(t, 'inout_sine', **f)
    for t, v in off or ():
        c.set(t, 'inout_sine', off=(v,))
    for t, f in free or ():
        c.set(t, 'inout_sine', **f)
    c.set(0, look=(-1, 0, 0))
    for t, v in look:
        c.set(t, 'inout_sine', look=v)
    if turns:
        c.turns = {a: [(t, A(d), (x[0] if x else 'smooth')) for t, d, *x in v] for a, v in turns.items()}
    c.ev(*ev)
    c.dense = dense or (0, L)
    lift(c)
    c.wire(None)
    return c


# ================================================================ 立つ・歩く
def ken_tatsu():
    """立ち姿。大筆を杖に、背を丸めて、左手で髭の先をしごく。時々、穂先を見上げる"""
    c = pose_loop('ken_tatsu', 128, (TSUE, B(-6, -14, 0, 1.6, -.4)), feet=ASHI, off=0, free=HIGE, look=(8, 0, 3), sway=1.2, grip=G, fade=(8, 8))
    for i in range(9):
        c.set(16 * i, 'inout_sine', arm_l=(58 - 9 * (i % 2), 0, 26 - 4 * (i % 2)), forearm_l=(112 - 26 * (i % 2), 0, 0))
    for t, v in ((40, (8, 0, 3)), (56, (30, -6, 6)), (84, (28, -8, 6)), (100, (8, 0, 3))):
        c.set(t, 'inout_sine', look=v)
    return c


def ken_kamae():
    """構え。腰を割り、大筆を両手で斜めに下ろす。穂先は紙の一寸上で、円を描いて墨を整えている"""
    c = Ken('ken_kamae', 72, 'loop', fade=(6, 6))
    c.grip = G
    for i in range(9):
        a = math.tau * i / 8
        x, z = math.sin(a), math.cos(a)
        c.blade.append((9 * i, st(P((6.6 + .5 * x, 15.4 + .35 * z, -8.4 + .3 * x), (-.10 + .05 * x, -.42 + .02 * z, -.90))), 'linear'))
        c.set(9 * i, 'inout_sine', **B(-12 + 3 * x, -14 + .8 * z, 2 + 1.4 * x, 3.6 + .4 * z, .4, .5 * x))
    c.set(0, **ft(dict(foot_r=(3.4, 0, -4.8, 0, 14), foot_l=(-3.2, 0, 4.4, -8, 30))), **KNEES, off=(1,), look=(6, 0, 0), arm_l=(20, 0, -20), forearm_l=(40, 0, 0))
    c.dense = (0, 0)
    c.wire(None)
    return c


def ken_aruku():
    """歩み。大筆を肩に担ぎ、穂を後ろへ引きずる。裸足がぺたぺた鳴り、紙に一本の線が残る。二歩で 24 tick"""
    c = Ken('ken_aruku', 24, 'loop', fade=(6, 6), speed=1.0)
    c.grip = G
    for i in range(9):
        a = math.tau * i / 8
        x, z = math.sin(a), math.cos(a)
        c.blade.append((3 * i, st(P((7.6 + .4 * x, 22.0 + .5 * abs(z), -3.6 + .3 * z), (.20 + .06 * x, -.36 - .02 * abs(z), .91))), 'linear'))
        c.set(3 * i, 'inout_sine', hips=A(-4, 6 * z, 4 * x), torso=A(-7, -3 * z, -2 * x), chest=A(-8, -4 * z, -2 * x), hips_pos=A(.9 * x, -1.6 - .7 * abs(z), 0), arm_l=(6 + 26 * z, 0, -10), forearm_l=(30 + 12 * z, 0, 0))
    c.set(0, off=(0,), look=(8, 0, 0), knee_r=(10,), knee_l=(10,))
    n = 14
    for i in range(n + 1):
        t = 24 * i / n
        for s, ph in (('r', 0), ('l', .5)):
            u = (i / n + ph) % 1
            if u < .60:
                zz, y, r = -5.8 + 11.6 * u / .60, 0, 0
            else:
                w = (u - .60) / .40
                zz, y, r = 5.8 - 11.6 * (w * w * (3 - 2 * w)), 2.2 * math.sin(math.pi * w), (-30 * (1 - w) + 14 * w) * math.sin(math.pi * w)
            c.set(t, 'linear', **{'foot_' + s: ((2.2 if s == 'r' else -2.2), y, zz, r, 14)})
    c.ev([0, 'sound:yasha.ken.ashi@foot_r'], [0, 'ken:ashiato_r'], [12, 'sound:yasha.ken.ashi@foot_l'], [12, 'ken:ashiato_l'])
    c.dense = (0, 0)
    c.wire(None)
    return c


def ken_rei():
    """礼。筆を寝かせて膝をつき、両手をついて深く。上げた顔はもう、次に書く字のことを考えている"""
    NE = P((7.4, 4.2, -9.0), (-.96, .02, -.28))
    return fude('ken_rei', 74, [(0, TSUE, B(0, -12, 0, 1.4, 0)), (12, P((8.0, 9.0, -8.0), (-.80, .40, -.42)), B(0, -22, 0, 6.6, -.6)), (20, NE, B(0, -30, 0, 7.6, -1.0)), (32, NE, B(0, -62, 0, 8.4, -2.0)), (46, NE, B(0, -65, 0, 8.6, -2.1)),
                                (56, P((8.0, 9.0, -8.6), (-.60, .60, -.50)), B(0, -14, 0, 6.8, -.8), 'out_cubic'), (74, ORO, SB)],
                feet=[(0, SOROE), (12, HIZA), (58, HIZA), (74, ASHI)], off=[(0, 0), (10, 0), (74, 1)], free=[(0, TARE), (20, dict(arm_l=(80, 0, 6), forearm_l=(12, 0, 0), hand_l=(-40, 0, 0))), (46, dict(arm_l=(82, 0, 6), forearm_l=(10, 0, 0), hand_l=(-40, 0, 0))), (60, HIGE)],
                look=[(20, (-10, 0, 0)), (34, (-42, 0, 0)), (46, (-44, 0, 0)), (58, (10, 0, 4)), (74, (4, 0, 0))], ev=([20, 'sound:yasha.ken.oku'],))


def ken_tsukeru():
    """墨を含ませる。大筆を回して穂を下へ向け、硯の海へ深く沈め、縁で整えて上げる"""
    HI = P((6.0, 20.4, -8.0), (-.06, -.90, -.42))
    return fude('ken_tsukeru', 64, [(0, TSUE, B(0, -12, 0, 1.4, 0)), (12, P((7.0, 25.0, -5.0), (.90, .10, -.42)), B(10, -4, 0, .8, -.2)), (20, P((6.0, 25.6, -7.4), (-.06, -.92, -.38)), B(0, -8, 0, 1.0, .2)), (30, HI, B(0, -26, 0, 5.6, .8), 'in_quad'),
                                    (36, P((7.6, 19.8, -7.4), (.10, -.90, -.42)), B(-10, -26, 3, 5.8, .8)), (42, P((4.8, 19.8, -8.4), (-.20, -.88, -.42)), B(10, -26, -3, 5.8, .8)), (48, P((6.2, 21.4, -8.0), (-.02, -.88, -.46)), B(0, -22, 0, 4.8, .6)), (64, ORO, SB)],
                feet=[(0, SOROE), (20, HIROI), (52, HIROI), (64, ASHI)], look=[(12, (10, 0, 0)), (30, (-20, 0, 0)), (50, (-16, 0, 0)), (64, (4, 0, 0))], ev=([30, 'sound:yasha.ken.tsukeru'], [44, 'sound:yasha.ken.shigoku'], [30, 'ken:tsukeru']))


def ken_warau():
    """肩を揺すって、ほっほと笑う。髭も一緒に揺れる"""
    c = pose_loop('ken_warau', 44, (TSUE, B(-4, -8, 0, 1.6, -.4)), feet=ASHI, off=0, free=HIGE, look=(10, 0, 3), sway=.3, grip=G, fade=(5, 7))
    c.loop = 'once'
    for i in range(8):
        c.set(6 + 4 * i, 'inout_sine', chest=A(-10 + 9 * (i % 2), -4, 0), hips_pos=A(0, -1.8 - .8 * (i % 2), -.4), look=(12 + 6 * (i % 2), 0, 3))
    c.ev([5, 'sound:yasha.ken.warau'])
    return c


# ================================================================ 打ち。楷・行・草・隷・篆の筆づかい
def ken_yoko():
    """横画。右から左へ、穂を寝かせて一文字に引く。終わりで、ぐっと止める"""
    return k('ken_yoko', 11, 30, (RR, B(-74, -8, -4, 5.0, .2)), (CC, B(6, -18, 2, 5.6, 2.6)), (LL, B(70, -10, 6, 4.4, 2.4)), ev=[[9, 'sound:yasha.ken.furu']])


def ken_kaesu():
    """返しの画。止めた穂を裏返し、左から戻す"""
    return k('ken_kaesu', 10, 28, (LL, B(74, -8, 4, 5.0, 1.2)), (CC, B(-6, -18, -2, 5.6, 2.8)), (RR, B(-66, -10, -6, 4.4, 2.6)), (MAE_R, MAE_L), prev='ken_yoko', ev=[[8, 'sound:yasha.ken.furu']])


def ken_tate():
    """縦画。頭の後ろまで振りかぶり、体の重さごと真っ直ぐ落とす。紙がたわむ"""
    return k('ken_tate', 14, 38, (UU, B(-6, 20, 0, .2, -1.4)), (DD, B(4, -32, 0, 7.0, 4.2)), (P((1.8, 9.6, -11.6), (-.04, -.66, -.75)), B(2, -42, 0, 8.2, 4.6)), run=3.0, follow=1.4, over=.03, hold=5, osc=.6, ev=[[3, 'sound:yasha.ken.kasugu'], [12, 'sound:yasha.ken.furu_omo'], [14, 'fx:core/land_dust@root']])


def ken_ten():
    """点。小さく、鋭く。穂先だけで打つ"""
    return k('ken_ten', 8, 22, (P((6.8, 18.8, -5.0), (.06, -.06, -.99)), B(-34, -6, 0, 3.4, -1.4)), (P((2.4, 16.6, -13.2), (-.05, -.20, -.98)), B(18, -18, 0, 4.4, 3.4)), (P((3.2, 16.4, -11.6), (-.04, -.24, -.97)), B(12, -16, 0, 4.2, 2.8)), run=1.6, follow=1.2, over=.04, osc=.6, ev=[[7, 'sound:yasha.ken.ten']])


def ken_tsuki():
    """柄の尻で突く。筆を返し、軸ごと押し込む"""
    w, h, f = P((7.0, 17.6, -2.0), (.10, .12, .99)), P((2.6, 17.4, -11.0), (.04, .10, .99)), P((2.4, 17.2, -12.0), (.04, .10, .99))
    return k('ken_tsuki', 12, 30, (w, B(-46, 2, 0, 4.4, -1.8)), (h, B(24, -14, 0, 5.0, 4.4)), (f, B(28, -16, 0, 5.2, 5.0)), run=1.8, follow=1.2, over=.02, hold=2, osc=.4, ev=[[10, 'sound:yasha.ken.tsuki']])


def ken_ashi():
    """右払い。しゃがみ込んで、地を這わせて長く払う"""
    return k('ken_ashi', 13, 34, (LOW, B(-72, -24, -8, 9.0, .2)), (P((2.6, 9.4, -11.0), (-.06, -.44, -.90)), B(4, -36, 2, 9.8, 2.4)), (P((-5.4, 9.8, -4.8), (-.93, -.30, .20)), B(66, -32, 8, 9.0, 2.2)), look=(-6, 0, 0), ev=[[11, 'sound:yasha.ken.furu']])


def ken_hane():
    """はね。地を擦った穂を、最後に天へ跳ね上げる"""
    return k('ken_hane', 11, 32, (LOW, B(-62, -24, -6, 8.6, .2)), (P((2.4, 15.0, -12.0), (-.08, .04, -.99)), B(6, -10, 0, 4.6, 3.0)), (LUP, B(54, 14, 10, .8, 2.8)), ev=[[9, 'sound:yasha.ken.furu'], [12, 'ken:hane']])


def ken_mawari():
    """円相。穂を伸ばしきって、自分の回りに一つ円を描く"""
    return k('ken_mawari', 15, 38, (RR, B(-50, -4, 0, 4.0, 0)), (P((8.6, 16.0, -7.4), (.52, -.10, -.85)), B(-10, -10, 0, 5.0, 1.0)), (P((8.8, 16.0, -5.0), (.80, -.10, -.58)), B(-18, -8, 0, 4.4, .8)), feet=(SOROE, HIROI), run=5.0, turns=dict(spin=[(0, 0), (7, -40, 'in_quad'), (18, 320, 'out_cubic'), (24, 360)]), ev=[[6, 'sound:yasha.ken.furu_omo'], [15, 'ken:ensou']])


# ================================================================ 返しと遠間
def ken_sumihane():
    """墨はね。弾かれた筆をそのまま振り抜き、穂に残った墨を扇に飛ばす"""
    return k('ken_sumihane', 9, 30, (LUP, B(58, 8, 6, 2.0, -.4)), (P((4.4, 17.4, -11.0), (.10, -.06, -.99)), B(4, -14, 0, 4.6, 2.2)), (P((9.0, 14.0, -3.4), (.86, -.36, -.36)), B(-52, -16, -6, 5.0, 1.8)), run=2.2, ev=[[7, 'sound:yasha.ken.furu']])


def ken_rusu():
    """留守。慌てて二文字を書き、ひょいと後ろへ消える"""
    a = P((6.0, 17.4, -9.4), (.24, .02, -.97))
    b = P((5.0, 16.6, -9.8), (-.26, .02, -.96))
    return fude('ken_rusu', 28, [(0, ORO, SB), (3, a, B(-10, -6, 0, 3.4, .2)), (5, b, B(12, -8, 0, 3.6, .4)), (7, a, B(-10, -10, 0, 3.8, .4)), (9, b, B(12, -14, 0, 4.2, .6)), (12, P((7.6, 22.0, -3.0), (.20, .60, .77)), B(-6, 20, 0, -1.4, -2.4), 'out_expo'), (20, P((7.6, 21.0, -3.4), (.20, .56, .80)), B(-4, 12, 0, .4, -1.4)), (28, ORO, SB)],
                feet=[(0, ASHI), (9, ASHI), (12, dict(foot_r=(2.2, 3.4, -2.6, -30, 8), foot_l=(-2.2, 2.6, .6, -36, 8))), (20, ASHI)], look=[(5, (-6, 0, 0)), (12, (14, 0, 6)), (28, (4, 0, 0))], fade=(2, 5), ev=([2, 'sound:yasha.ken.kaku_haya'],))


def ken_shuire():
    """朱入れ。髷から細筆を抜き、相手に向けて、くるりと丸を描く"""
    KATA = P((8.2, 21.0, -2.0), (.30, .62, .72))
    c = fude('ken_shuire', 48, [(0, ORO, SB), (10, KATA, B(6, -4, 0, 2.0, -.4)), (16, KATA, B(-14, -6, 0, 2.6, .8)), (36, KATA, B(-14, -8, 0, 2.6, 1.0)), (48, ORO, SB)], off=[(0, 1), (4, 0), (40, 0), (48, 1)],
             free=[(4, TARE), (10, dict(arm_l=(168, 0, -6), forearm_l=(96, 0, 0), hand_l=(20, 0, 0))), (15, dict(arm_l=(96, 0, -14), forearm_l=(14, 0, 0), hand_l=(0, 0, 0)))], look=[(10, (6, 10, 0)), (16, (0, 0, 0))], ev=([10, 'sound:yasha.ken.nuku'], [16, 'ken:shu'], [16, 'sound:yasha.ken.shu']))
    for i in range(9):
        a = math.tau * i / 8
        c.set(16 + 1.8 * i, 'linear', arm_l=(100 + 16 * math.cos(a), 0, -10 + 18 * math.sin(a)), forearm_l=(12, 0, 0))
    c.set(34, 'out_back', arm_l=(92, 0, -8), forearm_l=(6, 0, 0))
    c.set(48, 'inout_sine', arm_l=(20, 0, -20), forearm_l=(40, 0, 0))
    return c


def ken_hashiri():
    """走り書き。穂を紙に押し当て、低く構えて、一気に前へ書き走る"""
    T = P((5.0, 11.0, -9.6), (-.06, -.52, -.85))
    return fude('ken_hashiri', 44, [(0, ORO, SB), (9, P((7.6, 12.6, -1.0), (.30, -.62, -.72)), B(-40, -26, -4, 7.4, -1.2)), (13, T, B(6, -34, 0, 7.8, 3.4), 'in_expo'), (17, P((6.6, 11.0, -9.6), (.14, -.52, -.84)), B(-14, -34, -3, 7.8, 3.4)), (21, P((3.6, 11.0, -10.0), (-.24, -.52, -.82)), B(16, -34, 3, 7.8, 3.6)),
                                     (25, P((6.6, 11.0, -9.6), (.14, -.52, -.84)), B(-14, -34, -3, 7.8, 3.4)), (30, P((4.0, 17.0, -10.6), (-.10, .16, -.98)), B(10, -8, 0, 4.2, 2.2), 'out_cubic'), (44, ORO, SB)],
                feet=[(0, ASHI), (9, HIROI), (13, MAE_R), (30, MAE_R), (44, ASHI)], look=[(9, (0, 0, 0)), (13, (14, 0, 0)), (44, (4, 0, 0))], ev=([12, 'sound:yasha.ken.hashiru'], [13, 'fx:core/land_dust@root']))


def ken_tsubute():
    """墨つぶて。三度、手首だけで穂を弾く"""
    K = [(0, ORO, SB)]
    ev = []
    for i in range(3):
        t = 9 + 9 * i
        s = 1 if i % 2 == 0 else -1
        K += [(t - 5, P((5.0 + 3 * s, 20.0, -5.0), (.40 * s, .30, .86)), B(-24 * s, 4, 0, 2.6, -.8)), (t, P((4.4, 17.0, -11.2), (-.04 * s, -.10, -.99)), B(8 * s, -14, 0, 4.0, 2.0), 'in_quad'), (t + 2, P((3.8 - s, 15.8, -11.0), (-.22 * s, -.24, -.95)), B(16 * s, -16, 0, 4.2, 2.0), 'out_quad')]
        ev.append([t, 'sound:yasha.ken.ten'])
    return fude('ken_tsubute', 44, K + [(44, ORO, SB)], feet=[(0, ASHI), (6, MAE_R), (32, MAE_R), (44, ASHI)], ev=ev)


# ================================================================ 書く
def ken_kaku():
    """地に大きく一字。穂を立てて紙へ落とし、体ごと運んで書き上げる。36 tick で最後の払い"""
    D = lambda x, z, y=-.80: P((5.2 + x * 2.6, 16.6, -7.4 + z * 2.0), (x * .30, y, -.52 + z * .22))
    BB = lambda x, z: B(-x * 20, -24 - z * 6, -x * 5, 5.6 + z * .8, .8 - z, -x * 1.2)
    return fude('ken_kaku', 52, [(0, ORO, SB), (6, P((6.4, 24.4, -5.4), (.10, .30, -.95)), B(-10, 4, 0, .8, -.8)), (10, D(1, -.6), BB(1, -.6), 'in_quad'), (14, D(-1, -.6), BB(-1, -.6)), (18, D(0, -1), BB(0, -1)), (22, D(0, 1), BB(0, 1)), (25, D(1, .2), BB(1, .2)), (29, D(-1, .4), BB(-1, .4)), (32, D(.2, 0), BB(.2, 0)),
                                 (36, P((8.6, 15.6, -4.6), (.72, -.52, -.46)), B(-50, -26, -8, 7.0, 1.6), 'in_quad'), (40, P((9.4, 21.0, -2.0), (.74, .30, -.20)), B(-54, -4, -6, 2.6, 1.0), 'out_cubic'), (52, ORO, SB)],
                feet=[(0, ASHI), (8, HIROI), (42, HIROI), (52, ASHI)], look=[(6, (6, 0, 0)), (10, (-22, 0, 0)), (34, (-24, 0, 0)), (40, (2, 0, 0))], ev=([9, 'sound:yasha.ken.kaku'], [10, 'fx:core/step_dust@root'], [36, 'sound:yasha.ken.harau']))


def ken_sora():
    """空へ一字。目の前の何もない所へ、大きく"""
    D = lambda x, y: P((4.4 + x * 3.4, 18.4 + y * 4.4, -9.4), (x * .42, y * .46 + .04, -.88))
    BB = lambda x, y: B(-x * 18, -8 + y * 10, -x * 3, 3.0 - y * 1.6, 1.0, -x * .6)
    pts = [(8, 1, 1), (12, -1, 1), (16, 0, .4), (20, 0, -1), (23, 1, .2), (27, -1, -.8), (30, .3, 0)]
    return fude('ken_sora', 48, [(0, ORO, SB)] + [(t, D(x, y), BB(x, y)) for t, x, y in pts] + [(34, P((9.0, 14.0, -5.0), (.80, -.44, -.40)), B(-46, -16, -6, 4.8, 1.6), 'in_quad'), (48, ORO, SB)],
                feet=[(0, ASHI), (8, MAE_R), (40, MAE_R), (48, ASHI)], look=[(8, (10, 0, 0)), (34, (2, 0, 0))], ev=([7, 'sound:yasha.ken.kaku'], [34, 'sound:yasha.ken.harau']))


def ken_yoji():
    """四字。四方へ一字ずつ、九十度ずつ体を回しながら書く。12 tick ごと"""
    K, tu = [(0, ORO, SB)], [(0, 0)]
    ev = []
    for i in range(4):
        t = 4 + 12 * i
        K += [(t, P((6.4, 22.4, -5.4), (.10, .20, -.97)), B(-8, 2, 0, 1.0, -.6)), (t + 4, P((7.0, 16.0, -8.8), (.24, -.66, -.70)), B(-24, -26, -3, 5.8, 1.0), 'in_quad'), (t + 7, P((3.6, 15.6, -9.8), (-.30, -.66, -.68)), B(20, -28, 3, 6.0, 1.2)), (t + 9, P((6.0, 15.8, -9.6), (.05, -.62, -.78)), B(-6, -26, 0, 5.8, 1.2))]
        tu += [(t + 9, 90 * i), (t + 12.5, 90 * (i + 1), 'inout_cubic')]
        ev += [[t + 3, 'sound:yasha.ken.kaku_haya']]
    return fude('ken_yoji', 62, K + [(62, ORO, SB)], feet=[(0, ASHI), (5, HIROI), (54, HIROI), (62, ASHI)], look=[(6, (-20, 0, 0)), (50, (-20, 0, 0)), (62, (4, 0, 0))], turns=dict(spin=tu), ev=ev)


def ken_sansui():
    """山水。三つの峰を下から描き上げ、最後に、横へ長い一文字の風"""
    K = [(0, ORO, SB)]
    ev = []
    for i, x in enumerate((-1, 1, 0)):
        t = 6 + 14 * i
        K += [(t, P((5.0 + 2.4 * x, 11.6, -8.6), (.34 * x, -.64, -.68)), B(-24 * x, -30, -4 * x, 7.6, 1.4)), (t + 7, P((4.6 + 1.6 * x, 27.4, -7.0), (.20 * x, .80, -.56)), B(-10 * x, 14, 0, -.6, -.4), 'in_quad'), (t + 10, P((5.4 + 2.8 * x, 20.0, -8.6), (.36 * x, .10, -.92)), B(-18 * x, -6, 0, 2.4, .6))]
        ev += [[t + 4, 'sound:yasha.ken.kaku'], [t + 7, 'ken:yama']]
    K += [(52, P((8.6, 14.0, -5.0), (.80, -.44, -.40)), B(-46, -20, -6, 5.4, 1.4)), (66, RR, B(-72, -4, -4, 3.4, -.4)), (86, RR, B(-76, -4, -4, 3.8, -.6))]
    return fude('ken_sansui', 86, K, loop='hold', feet=[(0, ASHI), (6, HIROI), (56, HIROI), (66, MAE_L)], look=[(13, (20, 0, 0)), (20, (-10, 0, 0)), (27, (20, 0, 0)), (34, (-10, 0, 0)), (41, (24, 0, 0)), (58, (0, 0, 0))], ev=ev)


def ken_sansui_harai():
    """山水の結び。腰を割って筆を深く引き、横一文字に払う。40 tick で当たり"""
    return fude('ken_sansui_harai', 66, [(0, RR, B(-76, -4, -4, 3.8, -.6)), (14, RR, B(-84, -8, -5, 6.4, -.6)), (34, RR, B(-92, -10, -6, 7.4, -1.0)), (40, CC, B(4, -18, 2, 6.4, 3.0), 'in_quad'), (43, LL, B(78, -10, 6, 5.0, 2.6), 'out_cubic'), (50, LL, B(80, -8, 6, 4.4, 2.4)), (66, ORO, SB)],
                feet=[(0, MAE_L), (16, HIROI), (36, HIROI), (40, MAE_R), (54, MAE_R), (66, ASHI)], base=MAE_L, look=[(0, (0, 0, 0)), (40, (-4, 0, 0)), (66, (4, 0, 0))], ev=[[16, 'sound:yasha.ken.kasugu'], [38, 'sound:yasha.ken.furu_omo'], [40, 'ken:harai']])


def ken_nagashi():
    """墨流し。片膝をつき、細筆の先から水面へ一滴ずつ落とす。落とすたびに、模様がひと回り広がる"""
    NE = P((8.2, 6.0, -4.0), (.50, .10, -.86))
    c = fude('ken_nagashi', 120, [(0, ORO, SB), (10, NE, B(8, -20, 0, 7.0, 0)), (110, NE, B(8, -20, 0, 7.0, 0)), (120, ORO, SB)], feet=[(0, ASHI), (10, KATAHIZA), (110, KATAHIZA), (120, ASHI)], off=[(0, 1), (6, 0), (112, 0), (120, 1)], look=[(10, (-24, 0, 0)), (108, (-24, 0, 0)), (120, (4, 0, 0))])
    c.set(6, 'inout_sine', arm_l=(160, 0, -6), forearm_l=(100, 0, 0))
    for i in range(6):
        t = 16 + 16 * i
        x = (-1) ** i * (6 + i)
        c.set(t - 4, 'inout_sine', arm_l=(84, 0, -8 + x), forearm_l=(30, 0, 0), hand_l=(-20, 0, 0))
        c.set(t, 'out_quad', arm_l=(74, 0, -8 + x), forearm_l=(28, 0, 0), hand_l=(-46, 0, 0))
        c.set(t + 4, 'inout_sine', arm_l=(80, 0, -8 + x), hand_l=(-24, 0, 0))
        c.ev([t, 'ken:shizuku'], [t, 'sound:yasha.ken.shizuku'])
    c.set(112, 'inout_sine', arm_l=(80, 0, -8), forearm_l=(30, 0, 0))
    c.set(120, 'inout_sine', arm_l=(20, 0, -20), forearm_l=(40, 0, 0), hand_l=(0, 0, 0))
    return c


def ken_ten_e():
    """天地書き。大筆を高く放り上げる。それが空で、塔ほどの筆になる。あとは指一本で書く"""
    SORA = P((6.0, 31.0, -6.0), (.02, .98, -.18))
    c = fude('ken_ten_e', 200, [(0, ORO, SB), (10, P((5.0, 11.0, -8.0), (.02, .96, -.26)), B(0, -28, 0, 7.8, .6)), (17, SORA, B(0, 20, 0, -2.6, -.4), 'in_expo'), (24, SORA, B(0, 22, 0, -2.0, -.6)), (40, SORA, B(0, 14, 0, .4, -.4)), (200, SORA, B(0, 10, 0, .6, -.2))], loop='hold',
             feet=[(0, ASHI), (10, HIROI), (17, dict(foot_r=(3.0, .6, -1.0, -20, 12), foot_l=(-3.0, .6, 1.0, -20, 12))), (24, HIROI)], off=[(0, 1), (16, 1), (20, 0)], look=[(10, (6, 0, 0)), (17, (44, 0, 0)), (60, (34, 0, 0)), (200, (30, 0, 0))], ev=([10, 'sound:yasha.ken.kasugu'], [17, 'ken:hanasu'], [17, 'sound:yasha.ken.nageru']), dense=(0, 30))
    c.set(20, 'inout_sine', arm_l=(140, 0, -30), forearm_l=(20, 0, 0))
    for i in range(18):
        t = 44 + 8.5 * i
        x, y = math.sin(i * 2.3), math.cos(i * 1.7)
        c.set(t, 'inout_sine', arm_l=(118 + 22 * y, 0, -16 - 26 * x), forearm_l=(14 + 8 * x, 0, 0), hand_l=(-10 * y, 0, 0), chest=A(6 + 4 * y, 10 * x, 0))
    return c


def ken_uketoru():
    """落ちてくる大筆を、見もせずに受け取る"""
    S = P((6.0, 30.0, -6.0), (.02, .98, -.18))
    return fude('ken_uketoru', 34, [(0, S, B(0, 10, 0, .6, -.2)), (6, S, B(0, 6, 0, .6, -.2)), (10, P((6.4, 14.0, -8.0), (.02, .99, -.10)), B(0, -18, 0, 5.4, .4), 'out_quad'), (18, TSUE, B(-6, -10, 0, 2.0, -.2)), (34, ORO, SB)], off=[(0, 0), (20, 0), (34, 1)], free=[(0, dict(arm_l=(110, 0, -20), forearm_l=(14, 0, 0))), (14, TARE)], look=[(0, (4, 0, 0)), (34, (4, 0, 0))], feet=[(0, HIROI), (34, ASHI)], ev=([8, 'ken:toru'], [8, 'sound:yasha.ken.toru']))


def ken_kondei():
    """紺紙金泥。両足を開き、天の紺紙へ、頭の上で大きく字を書き続ける"""
    D = lambda x, y: P((5.0 + x * 4.0, 26.0 + y * 3.4, -5.0), (x * .50, .70 + y * .16, -.52))
    BB = lambda x, y: B(-x * 22, 14 + y * 4, -x * 6, 1.2 - y, -.6, -x)
    K = [(0, ORO, SB), (10, P((7.0, 14.0, -5.0), (.50, -.50, -.70)), B(-30, -22, 0, 6.6, 0))]
    n = 26
    for i in range(n):
        x, y = math.sin(i * 2.6), math.cos(i * 1.9)
        K.append((18 + 7 * i, D(x, y), BB(x, y)))
    return fude('ken_kondei', 204, K + [(204, D(0, 0), BB(0, 0))], loop='hold', feet=[(0, ASHI), (10, HIROI)], look=[(10, (0, 0, 0)), (18, (32, 0, 0)), (200, (32, 0, 0))], ev=([16, 'sound:yasha.ken.kaku'],), dense=(0, 204))


# ================================================================ 己の字にかかる
def ken_suberu():
    """滑。足を取られて仰向けに尻もち。大筆が宙で一回転して、胸に落ちてくる"""
    SW = dict(foot_r=(2.8, 1.2, -9.4, 34, 12), foot_l=(-3.0, 2.6, -8.4, 40, 14))
    return fude('ken_suberu', 78, [(0, ORO, SB), (4, P((7.0, 24.0, -4.0), (.30, .90, .20)), B(10, 22, 12, -.6, -1.8)), (9, P((7.4, 20.0, -2.0), (.40, .60, .70)), B(6, 34, 8, 6.0, 1.2), 'in_quad'), (13, P((7.0, 9.6, -6.6), (.80, .30, -.50)), B(0, 16, 0, 10.8, 1.6), 'out_quad'), (34, P((6.8, 9.6, -7.0), (.82, .26, -.50)), B(0, 8, 0, 11.0, 1.6)), (56, P((7.0, 10.0, -7.0), (.60, .60, -.50)), B(0, -14, 0, 10.0, 1.0)), (78, ORO, SB)],
                feet=[(0, ASHI), (4, dict(foot_r=(3.0, 3.6, -9.0, 30, 10), foot_l=(-2.6, .4, -3.0, 0, 12))), (10, SW), (52, SW), (64, KATAHIZA), (78, ASHI)], off=[(0, 1), (3, 0), (64, 0), (78, 1)], free=[(4, dict(arm_l=(110, 0, -80), forearm_l=(20, 0, 0))), (13, dict(arm_l=(-30, 0, -40), forearm_l=(20, 0, 0))), (34, dict(arm_l=(-32, 0, -36), forearm_l=(24, 0, 0))), (50, dict(arm_l=(30, 0, -10), forearm_l=(120, 0, 0)))],
                look=[(4, (20, 0, 14)), (13, (-10, 0, 0)), (24, (14, 0, 10)), (34, (0, 0, -8)), (50, (-6, 10, 0)), (78, (4, 0, 0))], fade=(2, 6), ev=([4, 'sound:yasha.ken.otto'], [12, 'sound:yasha.ken.shirimochi'], [12, 'fx:core/land_dust@root']))


def ken_nemuru():
    """眠。筆にもたれて、こくり、こくり。鼻提灯の似合う寝顔"""
    c = pose_loop('ken_nemuru', 96, (P((3.0, 17.0, -6.4), (.04, .99, .06)), B(0, -24, 4, 3.0, .6)), feet=SOROE, off=0, free=dict(arm_l=(66, 0, 34), forearm_l=(96, 0, 0)), look=(-30, 0, 8), sway=1.6, grip=G, fade=(10, 4))
    for i in range(5):
        t = 24 * i
        c.set(t, 'inout_sine', look=(-28, 0, 8))
        if i < 4:
            c.set(t + 17, 'inout_sine', look=(-44, 0, 12))
            c.set(t + 20, 'out_back', look=(-22, 0, 6))
    c.ev([2, 'sound:yasha.ken.neiki'], [50, 'sound:yasha.ken.neiki'])
    return c


def ken_uku():
    """逆。天へ落ちてゆく。手足をばたつかせ、裾が頭の方へめくれる"""
    c = Ken('ken_uku', 40, 'loop', fade=(4, 6))
    c.grip = G
    for i in range(9):
        a = math.tau * i / 8
        x, z = math.sin(a), math.cos(a)
        c.blade.append((5 * i, st(P((8.0 + x, 22.0 + 2 * z, -4.0), (.50 + .20 * x, .62 + .2 * z, -.50))), 'linear'))
        c.set(5 * i, 'inout_sine', **B(12 * x, 20 + 8 * z, 14 * x, -1.0, 0), arm_l=(110 + 40 * z, 0, -60 - 20 * x), forearm_l=(30 + 20 * x, 0, 0), leg_r=(30 + 34 * z, 0, 10), shin_r=(-50 + 24 * x, 0, 0), leg_l=(30 - 34 * z, 0, -10), shin_l=(-50 - 24 * x, 0, 0), look=(-10 + 8 * z, 14 * x, 0))
    c.set(0, off=(0,))
    c.dense = (0, 0)
    c.wire(None)
    return c


def ken_moeru():
    """燃。髭の先に火がつき、両手で叩いて消す"""
    KOR = P((8.6, 5.0, -8.0), (.70, .05, -.71))
    c = fude('ken_moeru', 66, [(0, ORO, SB), (6, P((9.0, 18.0, -4.0), (.60, .60, -.50)), B(0, 14, 0, 1.0, -1.6)), (12, KOR, B(0, -14, 0, 4.0, 0)), (52, KOR, B(0, -14, 0, 4.0, 0)), (66, ORO, SB)], off=[(0, 1), (4, 0), (54, 0), (66, 1)], look=[(6, (-20, 0, 0)), (12, (-34, 0, 0)), (44, (-30, 0, 0)), (56, (6, 0, 6)), (66, (4, 0, 0))], fade=(2, 6), ev=([3, 'sound:yasha.ken.achi'],))
    for i in range(9):
        c.set(10 + 4.4 * i, 'inout_sine', arm_l=(70 + 14 * (i % 2), 0, 30), forearm_l=(110 - 26 * (i % 2), 0, 0), hips_pos=A(0, -3.4 - 1.2 * (i % 2), 0), foot_r=(2.8, 1.4 * (i % 2), -1.0, 0, 12), foot_l=(-2.8, 1.4 * (1 - i % 2), 1.0, 0, 12))
    c.set(66, 'inout_sine', arm_l=(20, 0, -20), forearm_l=(40, 0, 0), foot_r=(2.6, 0, -1.6, 0, 12), foot_l=(-2.6, 0, 1.6, 0, 18))
    return c


def ken_tsubureru():
    """重。見えない岩を背負ったように、膝から潰れてゆく"""
    TU = P((5.0, 12.0, -8.4), (.02, .99, -.06))
    c = fude('ken_tsubureru', 70, [(0, ORO, SB), (5, TU, B(0, -18, 0, 5.0, 0)), (12, P((5.0, 8.4, -8.6), (.02, .99, -.08)), B(0, -36, 0, 8.8, -.4), 'in_quad'), (50, P((5.0, 8.0, -8.6), (.02, .99, -.08)), B(0, -40, 0, 9.2, -.4)), (70, ORO, SB)], feet=[(0, ASHI), (12, HIZA), (54, HIZA), (70, ASHI)], look=[(5, (0, 0, 0)), (12, (-14, 0, 0)), (50, (-20, 0, 0)), (70, (4, 0, 0))], fade=(2, 6), ev=([10, 'sound:yasha.ken.shirimochi'],))
    for i in range(8):
        c.set(14 + 4.4 * i, 'inout_sine', chest=A(-38 + 3 * (i % 2), 3 * (-1) ** i, 0))
    return c


# ================================================================ 段・終い
def ken_kuzure():
    """崩れ。片膝をつき、筆にすがる。息をつく"""
    TU = P((5.6, 14.0, -8.0), (.02, .99, -.04))
    c = fude('ken_kuzure', 64, [(0, ORO, SB), (4, P((8.0, 22.0, -2.0), (.40, .80, .40)), B(10, 20, 8, 1.0, -2.2), 'out_expo'), (13, TU, B(-4, -22, 0, 7.6, 0), 'in_quad'), (22, TU, B(-4, -30, 0, 8.2, 0)), (64, TU, B(-4, -28, 0, 8.0, 0))], loop='hold', feet=[(0, ASHI), (13, KATAHIZA)], off=[(0, 1), (10, 1)], look=[(4, (20, 0, 10)), (13, (-10, 0, 0)), (24, (-26, 0, 0)), (64, (-14, 0, 4))], fade=(2, 8), ev=([12, 'sound:yasha.ken.shirimochi'],))
    for i in range(5):
        c.set(26 + 9 * i, 'inout_sine', chest=A(-10 - 5 * (i % 2), -2, 0))
    return c


def ken_mekuru():
    """二の段。足元の紙の端をつまみ、世界ごと、ばさりとめくる"""
    SO = P((8.2, 19.0, -1.0), (.40, .60, .69))
    return fude('ken_mekuru', 70, [(0, ORO, SB), (14, SO, B(16, -40, 0, 7.6, .8)), (26, SO, B(18, -44, 0, 8.0, .8)), (36, SO, B(-34, 18, -6, -.8, -1.6), 'in_quad'), (44, SO, B(-44, 20, -8, -.6, -1.8), 'out_cubic'), (70, ORO, SB)], feet=[(0, ASHI), (14, MAE_L), (30, MAE_L), (40, HIROI), (70, ASHI)], off=[(0, 1), (8, 0), (60, 0), (70, 1)],
                free=[(14, dict(arm_l=(54, 0, 6), forearm_l=(10, 0, 0), hand_l=(-30, 0, 0))), (26, dict(arm_l=(56, 0, 6), forearm_l=(14, 0, 0), hand_l=(-30, 0, 0))), (36, dict(arm_l=(168, 0, -40), forearm_l=(10, 0, 0), hand_l=(20, 0, 0))), (46, dict(arm_l=(150, 0, -86), forearm_l=(6, 0, 0)))], look=[(14, (-30, 10, 0)), (36, (24, -10, 0)), (70, (4, 0, 0))], ev=([26, 'sound:yasha.ken.mekuru'], [36, 'ken:mekuru']))


def ken_somaru():
    """三の段。大筆を紺の墨へ突き立て、両手で軸を押し込む。色が足元から天へ上がってゆく"""
    TA = P((4.0, 24.0, -8.0), (0, -.995, -.10))
    return fude('ken_somaru', 96, [(0, ORO, SB), (14, P((5.0, 30.0, -5.0), (.02, -.90, -.42)), B(0, 14, 0, -.4, -.6)), (24, TA, B(0, -16, 0, 3.6, .6), 'in_expo'), (30, P((4.0, 20.6, -8.6), (0, -.995, -.10)), B(0, -34, 0, 7.0, .8)), (64, P((4.0, 20.2, -8.6), (0, -.995, -.10)), B(0, -36, 0, 7.2, .8)), (76, P((6.0, 27.0, -5.6), (.20, .50, -.84)), B(-10, 16, 0, -.2, -.6), 'out_cubic'), (96, ORO, SB)], feet=[(0, ASHI), (20, HIROI), (84, HIROI), (96, ASHI)],
                look=[(14, (16, 0, 0)), (24, (-10, 0, 0)), (40, (-26, 0, 0)), (60, (-20, 0, 0)), (76, (26, 0, 0)), (96, (4, 0, 0))], ev=([24, 'sound:yasha.ken.tateru'], [24, 'fx:core/land_dust@root'], [24, 'ken:tateru']))


def ken_saigo():
    """最後の五字。正座して、膝の前の紙へ、一字ずつ。命じるためではなく、伝えるために書く"""
    D = lambda x, z: P((5.4 + x * 1.6, 13.0, -8.6 + z), (x * .20, -.62, -.76))
    K = [(0, ORO, SB), (18, D(0, 0), B(0, -26, 0, 7.4, -.6))]
    for i in range(14):
        K.append((24 + 6 * i, D(math.sin(i * 2.2), .8 * math.cos(i * 1.6)), B(-8 * math.sin(i * 2.2), -27 - 2 * math.cos(i * 1.6), 0, 7.5, -.6)))
    return fude('ken_saigo', 108, K, loop='loop', feet=[(0, HIZA)], base=HIZA, look=[(0, (-20, 0, 0)), (108, (-20, 0, 0))], fade=(10, 6), dense=(0, 0))


def ken_todome():
    """『斬』を書き終え、筆を置く。胸を開いて、目を閉じて待つ"""
    OKU = P((9.4, 3.6, -6.0), (.30, .02, -.95))
    return fude('ken_todome', 60, [(0, P((5.4, 13.0, -8.6), (0, -.62, -.76)), B(0, -26, 0, 7.4, -.6)), (10, OKU, B(0, -18, 0, 7.6, -.8)), (24, OKU, B(0, 2, 0, 6.8, -1.0)), (60, OKU, B(0, 4, 0, 6.8, -1.0))], loop='hold', feet=[(0, HIZA)], base=HIZA, off=[(0, 0)], free=[(0, TARE), (24, dict(arm_l=(20, 0, -34), forearm_l=(16, 0, 0), hand_l=(30, 0, 0)))], look=[(0, (-20, 0, 0)), (24, (6, 0, 0)), (60, (8, 0, 0))], ev=([8, 'sound:yasha.ken.oku'],))


def ken_wakare():
    """別れ。座ったまま、相手の足跡を眺め、うなずいて、大筆を両手で差し出す"""
    OKU = P((9.4, 3.6, -6.0), (.30, .02, -.95))
    SA = P((7.0, 15.6, -10.6), (-.98, .10, -.16))
    return fude('ken_wakare', 170, [(0, OKU, B(0, 4, 0, 6.8, -1.0)), (30, OKU, B(0, -20, 0, 7.2, -.6)), (60, OKU, B(0, -16, 0, 7.0, -.6)), (80, P((7.0, 11.0, -9.0), (-.98, .10, -.16)), B(0, -20, 0, 7.2, -.4)), (96, SA, B(0, -12, 0, 6.8, 0)), (140, SA, B(0, -14, 0, 6.8, 0)), (170, SA, B(0, -30, 0, 7.0, 0))], loop='hold', feet=[(0, HIZA)], base=HIZA, off=[(0, 0), (76, 0), (92, 0)],
                free=[(0, TARE), (30, HIGE), (60, HIGE), (92, dict(arm_l=(76, 0, -10), forearm_l=(24, 0, 0), hand_l=(-30, 0, 0)))], look=[(0, (4, 0, 0)), (30, (-26, 14, 0)), (50, (-26, -10, 0)), (64, (-8, 0, 0)), (70, (-16, 0, 0)), (76, (-6, 0, 0)), (100, (4, 0, 0)), (150, (4, 0, 0)), (170, (-30, 0, 0))])


ALL = [ken_tatsu, ken_kamae, ken_aruku, ken_rei, ken_tsukeru, ken_warau, ken_yoko, ken_kaesu, ken_tate, ken_ten, ken_tsuki, ken_ashi, ken_hane, ken_mawari, ken_sumihane, ken_rusu, ken_shuire, ken_hashiri, ken_tsubute, ken_kaku, ken_sora, ken_yoji, ken_sansui, ken_sansui_harai, ken_nagashi,
       ken_ten_e, ken_uketoru, ken_kondei, ken_suberu, ken_nemuru, ken_uku, ken_moeru, ken_tsubureru, ken_kuzure, ken_mekuru, ken_somaru, ken_saigo, ken_todome, ken_wakare]


def clips():
    return {f.__name__: f() for f in ALL}
