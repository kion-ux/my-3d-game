"""笈の鉄心（七忍夜叉・武曲）の動き。急がない大男。
どの得物も、腰が沈んで、息が止まって、それから一気に落ちる。打った後は得物の重さを必ず最後まで受け止める。
得物ごとに持ち主がいて、振りの癖が違う: 弥平（薙刀）は流れる、岩松（鉞）は真っ直ぐ、小夜（槍）は細かく鋭い、蓑助（鎖）は回す、お藤（刺股）は押す、源七（金砕棒）は叩く、千代（弓）は待つ。
素手だけが、鉄心本人の動き。"""
import math

import numpy as np

from ..ken import KNEES, Ken, A, cut, ft, lift, pose_loop, st
from ..ken import B as BB

FP = ((8.0, -5.4, -12.6), (.40, .30, -.86), (15, -17, -3))
P = lambda hand, d, fp=FP: (hand, d, *fp)
ASHI = dict(foot_r=(3.4, 0, 2.2, 0, 26), foot_l=(-3.2, 0, -2.8, 0, 8))                    # 左足が先
FUMI = dict(foot_r=(3.8, 0, -7.6, 0, 10), foot_l=(-3.6, 0, 5.6, -20, 32))                 # 右を深く
FUMI_L = dict(foot_l=(-3.8, 0, -7.4, 0, 8), foot_r=(3.8, 0, 5.6, -20, 32))
HIROI = dict(foot_r=(6.0, 0, -.4, 0, 28), foot_l=(-6.0, 0, .4, 0, 28))
OOKII = dict(foot_r=(7.2, 0, 1.4, 0, 34), foot_l=(-7.0, 0, -2.2, 0, 20))
SOROE = dict(foot_r=(2.4, 0, 0, 0, 8), foot_l=(-2.4, 0, 0, 0, 8))
KATAHIZA = dict(foot_r=(3.2, 0, 4.8, -58, 10), foot_l=(-3.6, 0, -5.2, 0, 10))
AGURA = dict(footw_r=(0,), footw_l=(0,), leg_r=(82, 0, 40), shin_r=(-116, 0, -34), leg_l=(80, 0, -42), shin_l=(-118, 0, 36))
TARE = dict(arm_l=(8, 0, -18), forearm_l=(24, 0, 0))
KEN_L = dict(arm_l=(58, 0, 8), forearm_l=(84, 0, 0), hand_l=(0, 0, 0))                    # 素手の構えの左
HIRAKI = dict(arm_l=(10, 0, -88), forearm_l=(6, 0, 0))

# 置き場（右手, 先の向き）
B = lambda yaw=0, pitch=0, roll=0, sink=3, fwd=0, side=0: BB(yaw, pitch, roll, sink * .64 if sink > 0 else sink, fwd, side)   # 背が高い分、沈みは浅くていい。座る・膝をつくは BB
TSUE = P((8.8, 17.6, -5.4), (.04, .998, .03))                                             # 石突きを突いて立てる
YARI = P((7.0, 15.2, -6.0), (-.12, .16, -.98))                                            # 長柄の中段
KATSU = P((8.0, 20.6, -4.6), (.34, .60, .72))                                             # 重い物を肩に
KAMAK = P((8.0, 17.4, -7.0), (-.10, .86, -.50))                                           # 鎌を立てる
KOBU = P((6.4, 17.8, -9.0), (-.24, .40, -.88))                                            # 素手の右
SAGE = P((8.4, 10.6, -1.6), (.06, -.60, -.80))                                            # だらりと下げる
RR = P((10.0, 16.8, 1.2), (.94, .04, .34))
LL = P((-5.0, 16.8, -5.8), (-.93, .02, .34))
CC = P((2.6, 16.0, -12.2), (-.04, -.08, -.99))
UU = P((4.0, 29.4, -1.0), (.10, .70, .70))
DD = P((2.2, 11.0, -12.2), (-.04, -.58, -.82))
LOW = P((9.0, 10.8, .8), (.76, -.56, .34))
LUP = P((-3.6, 26.0, -3.8), (-.58, .74, .34))
OB = B(-16, -8, 2, 4.2, .4)
E_N, E_O, E_K, E_T = (YARI, B(-24, -10, 2, 4.6, .6)), (KATSU, B(-18, -8, 3, 4.4, .2)), (KAMAK, B(-18, -8, 2, 4.4, .4)), (KOBU, B(-22, -14, 2, 5.0, .8))


def k(name, h, L, W, H, F, E=E_N, feet=(ASHI, FUMI), G=9.0, **q):
    for a, b in dict(run=2.8, follow=2.2, settle=5.0, over=.10, osc=1.4, fade=(3, 6)).items():
        q.setdefault(a, b)
    free = q.pop('free', None)
    if free is None:
        return cut('tetsu_' + name, h, L, W, H, F, E, feet, grip=G, **q)
    c = cut('tetsu_' + name, h, L, W, H, F, E, feet, grip=G, free=free[0][1], **q)
    for t, f in free[1:]:                                                                # 左腕を時刻で書き直す
        c.set(t, 'inout_sine', **f)
    c.wire(None)
    return c


def te(name, h, L, W, H, F, wl, hl, fl, feet=(ASHI, FUMI), E=E_T, **q):
    """素手。wl/hl/fl=左腕の溜め・当たり・抜き"""
    q.setdefault('run', 2.2)
    q.setdefault('settle', 4.0)
    c = k(name, h, L, W, H, F, E, feet, off=[(0, 0)], free=[(0, KEN_L), (max(1, h - 3), wl), (h, hl), (h + 3, fl), (L, KEN_L)], **q)
    return c


def ugoki(name, L, keys, feet=(), loop='once', fade=(4, 7), free=None, look=(), ev=(), off=None, turns=None, base=ASHI, legs=(), dense=None, G=9.0, speed=0.0, pre='tetsu_'):
    """道を時刻で書く。keys=[(t, 置き場, 体[, 補間])]"""
    c = Ken(pre + name, L, loop, fade=fade, speed=speed)
    c.grip = G
    for q in keys:
        e = q[3] if len(q) > 3 else 'inout_sine'
        c.blade.append((q[0], st(q[1]), e))
        c.set(q[0], e, **{a: np.asarray(v, float) for a, v in q[2].items()})
    c.set(0, **ft(base), **KNEES, off=(1 if off is None and free is None else 0,), **TARE)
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


S = lambda t, n, at='': [t, 'sound:yasha.tetsu.' + n + at]
FURU, OMO, FUMU = (lambda t: S(t, 'furu')), (lambda t: S(t, 'furu_omo')), (lambda t, s='r': S(t, 'geta', '@foot_' + s))
HOKORI = lambda t, s='r': [t, 'tetsu:fumu_' + s]


# ================================================================ 立つ・歩く
def tatsu():
    """素の立ち姿。腕を下ろし、背の七つの重みを、踵で受けている"""
    c = pose_loop('tetsu_tatsu', 120, (SAGE, B(-6, -6, 0, 1.6, -.2)), feet=ASHI, off=0, free=TARE, look=(-2, 0, 0), sway=1.4, grip=9, fade=(8, 8))
    return c


def _kamae(name, at, body, d=(.5, .4, .3), L=88, G=9.0, free=None, feet=OOKII, off=1):
    c = Ken('tetsu_' + name, L, 'loop', fade=(7, 7))
    c.grip = G
    (h, v, *_), n = at, 8
    for i in range(n + 1):
        a = math.tau * i / n
        x, z = math.sin(a), math.cos(a)
        c.blade.append((L * i / n, st(P((h[0] + d[0] * x, h[1] + d[1] * z, h[2] + d[2] * x), (v[0] + .04 * x, v[1] + .03 * z, v[2]))), 'linear'))
        q = {k_: np.array(w, float) for k_, w in body.items()}
        q['chest'] = q['chest'] + A(1.8 * z, .8 * x, .6 * x)
        q['hips_pos'] = q['hips_pos'] + A(.4 * x, .5 * z, 0)
        c.set(L * i / n, 'inout_sine', **q)
        if free:
            c.set(L * i / n, 'inout_sine', **{k_: np.array(w, float) + (A(4 * z, 0, 2 * x) if len(w) == 3 else 0) for k_, w in free.items()})
    c.set(0, **ft(feet), **KNEES, off=(off,), look=(0, 0, 0))
    c.dense = (0, 0)
    c.wire(None)
    return c


def kamae():
    """長柄の構え。大きく割った腰、穂先は動かない"""
    return _kamae('kamae', YARI, B(-28, -10, 2, 6.0, .4))


def kamae_omo():
    """重い物の構え。肩に担いだまま、半身"""
    return _kamae('kamae_omo', KATSU, B(-26, -6, 4, 5.4, .2))


def kamae_kusari():
    """鎖鎌の構え。鎌を立て、左の手で鎖を回している"""
    c = _kamae('kamae_kusari', KAMAK, B(-30, -8, 2, 5.4, .2), L=24, free=dict(arm_l=(96, 0, -26), forearm_l=(66, 0, 0), hand_l=(0, 0, 0)), off=0)
    for i in range(9):
        a = math.tau * i / 8
        c.set(3 * i, 'linear', hand_l=(18 * math.sin(a), 0, 18 * math.cos(a)), forearm_l=(66 + 8 * math.sin(a), 0, 8 * math.cos(a)))
    c.ev(S(4, 'kusari_mawasu_ko'))
    return c


def kamae_te():
    """素手の構え。拳を顎の前に。初めて、背が軽い"""
    return _kamae('kamae_te', KOBU, B(-24, -16, 2, 6.0, 1.0), d=(.4, .8, .5), L=52, free=KEN_L, off=0)


def kamae_yumi():
    """弓を立てて待つ"""
    return _kamae('kamae_yumi', P((7.8, 17.0, -7.0), (.06, .97, -.22)), B(-46, -2, 0, 3.4, 0), free=dict(arm_l=(20, 0, -14), forearm_l=(60, 0, 0)), off=0)


def aruku():
    """歩み。一歩ごとに橋が鳴る。二歩で 34 tick"""
    c = Ken('tetsu_aruku', 34, 'loop', fade=(7, 7), speed=1.0)
    c.grip = 9
    for i in range(9):
        a = math.tau * i / 8
        x, z = math.sin(a), math.cos(a)
        c.blade.append((34 * i / 8, st(P((8.2 + .3 * x, 14.4 + .6 * abs(z), -3.6 - 1.4 * z), (.10 + .04 * x, .20 + .06 * z, -.97))), 'linear'))
        c.set(34 * i / 8, 'inout_sine', hips=A(-2, 7 * z, 4 * x), torso=A(-6, -4 * z, -2 * x), chest=A(-6, -6 * z, -3 * x), hips_pos=A(1.5 * x, -1.8 - 1.1 * abs(z), 0), arm_l=(4 + 28 * z, 0, -18), forearm_l=(26 + 12 * z, 0, 0))
    c.set(0, off=(0,), look=(0, 0, 0), knee_r=(12,), knee_l=(12,))
    n = 16
    for i in range(n + 1):
        t = 34 * i / n
        for s, ph in (('r', 0), ('l', .5)):
            u = (i / n + ph) % 1
            if u < .60:
                zz, y, r = -7.4 + 14.8 * u / .60, 0, 0
            else:
                w = (u - .60) / .40
                zz, y, r = 7.4 - 14.8 * (w * w * (3 - 2 * w)), 3.2 * math.sin(math.pi * w), (-34 * (1 - w) + 16 * w) * math.sin(math.pi * w)
            c.set(t, 'linear', **{'foot_' + s: ((3.2 if s == 'r' else -3.2), y, zz, r, 14)})
    c.ev(FUMU(0), HOKORI(0), FUMU(17, 'l'), HOKORI(17, 'l'))
    c.dense = (0, 0)
    c.wire(None)
    return c


# ================================================================ 出会い
HIZA_R = P((6.6, 9.8, -8.2), (-.20, .06, -.98))


def suwaru():
    """橋の真ん中に胡坐。両の拳を膝に置いて、目を閉じて待っている"""
    c = ugoki('suwaru', 120, [(0, HIZA_R, BB(0, -12, 0, 10.6, .4)), (60, HIZA_R, BB(0, -9, 0, 10.4, .4)), (120, HIZA_R, BB(0, -12, 0, 10.6, .4))], loop='loop', legs=[(0, AGURA)], free=[(0, dict(arm_l=(36, 0, -16), forearm_l=(44, 0, 0)))], look=[(0, (-18, 0, 0)), (60, (-16, 0, 0)), (120, (-18, 0, 0))], fade=(8, 8))
    return c


def okiru():
    """立ち上がる。片手を床について、笈ごと起き上がる。得物がいっせいに鳴る"""
    TSUKU = P((7.4, 3.4, -8.6), (.06, -.60, -.80))
    return ugoki('okiru', 60, [(0, HIZA_R, BB(0, -12, 0, 10.6, .4)), (9, HIZA_R, BB(0, 4, 0, 10.4, .2)), (18, TSUKU, BB(18, -46, 6, 9.4, 1.8)), (30, TSUKU, BB(14, -40, 4, 6.4, 1.6)), (42, SAGE, BB(0, 8, 0, .8, -.6), 'inout_cubic'), (60, SAGE, BB(-6, -6, 0, 1.6, -.2))],
                  feet=[(0, SOROE), (20, KATAHIZA), (32, KATAHIZA), (42, OOKII), (60, ASHI)], legs=[(0, AGURA), (12, AGURA), (19, dict(footw_r=(1,), footw_l=(1,)))], free=[(0, dict(arm_l=(36, 0, -16), forearm_l=(44, 0, 0))), (18, dict(arm_l=(30, 0, -20), forearm_l=(60, 0, 0))), (30, dict(arm_l=(20, 0, -40), forearm_l=(40, 0, 0))), (44, dict(arm_l=(-10, 0, -40), forearm_l=(20, 0, 0))), (58, TARE)],
                  look=[(0, (-18, 0, 0)), (9, (2, 0, 0)), (20, (20, 0, 0)), (42, (0, 0, 0))], ev=(S(9, 'iki'), S(20, 'te'), HOKORI(20), S(30, 'oi_naru'), FUMU(33), HOKORI(33), FUMU(41, 'l'), HOKORI(41, 'l'), S(43, 'oi_naru')), fade=(5, 7))


def rei():
    """礼。拳と掌を胸の前で合わせ、背の七人にも頭を下げさせるように、深く"""
    AWASE = P((1.8, 17.6, -9.4), (-.70, .30, -.64))
    return ugoki('rei', 42, [(0, SAGE, B(-6, -6, 0, 1.6, -.2)), (10, AWASE, B(0, 0, 0, 1.4, 0), 'out_quad'), (18, AWASE, B(0, -40, 0, 3.0, -.8)), (28, AWASE, B(0, -44, 0, 3.2, -.8)), (40, AWASE, B(0, -4, 0, 1.6, 0))], feet=[(0, ASHI), (8, SOROE), (42, SOROE)],
                  free=[(0, TARE), (10, dict(arm_l=(58, 0, 34), forearm_l=(78, 0, 0), hand_l=(-30, 0, 0))), (40, dict(arm_l=(58, 0, 34), forearm_l=(78, 0, 0), hand_l=(-30, 0, 0)))], look=[(18, (-22, 0, 0)), (28, (-24, 0, 0)), (40, (0, 0, 0))], ev=(S(10, 'te'), S(20, 'oi_naru'), S(38, 'oi_naru')))


OI = P((5.2, 30.6, 1.6), (.20, .72, .66))


def nuku():
    """肩越しに掴んで、抜きざまに一打。掴むのは 9、当たりは 19"""
    return k('nuku', 19, 40, (OI, B(-44, 14, -6, 3.4, -1.6)), (CC, B(8, -22, 2, 7.0, 4.0)), (LL, B(50, -18, 6, 6.4, 3.4)), run=5.0, follow=2.4, settle=5, off=[(0, 0), (18, 0), (26, 1)], free=[(0, TARE), (9, dict(arm_l=(50, 0, -40), forearm_l=(30, 0, 0))), (19, dict(arm_l=(-20, 0, -56), forearm_l=(30, 0, 0)))], ev=[S(8, 'oi_naru'), OMO(16), FUMU(19), HOKORI(19)])


# ================================================================ 得物が折れる・休ませる
def oreru():
    """折れた得物を見る。鉄心は、折れた事に怒らない。柄を両手で持ち、橋板に立てて、片膝をついて頭を下げる"""
    MIRU = P((4.6, 17.0, -10.4), (-.50, .60, -.62))
    TATE = P((1.6, 21.0, -11.0), (.0, .998, -.04))
    SASU = P((1.6, 13.4, -11.0), (.0, .998, -.04))
    NOKE = P((5.4, 11.0, -8.6), (-.40, -.10, -.91))
    return ugoki('oreru', 96, [(0, CC, B(8, -18, 2, 6.4, 3.0)), (3, P((7.0, 23.0, -6.0), (.30, .86, -.30)), B(-30, 22, -8, 3.0, -2.2), 'out_expo'), (12, P((6.0, 18.0, -8.6), (.0, .70, -.70)), B(-10, 4, 0, 3.4, -1.0)), (20, MIRU, B(-4, -14, 0, 2.6, -.4)), (32, MIRU, B(-2, -20, 0, 2.6, -.4)),
                               (40, TATE, B(0, 2, 0, 2.0, -.2), 'out_quad'), (46, SASU, BB(0, -22, 0, 7.0, 1.2), 'in_quad'), (54, SASU, BB(0, -26, 0, 7.4, 1.0)), (60, NOKE, BB(0, -40, 0, 8.0, .2)), (80, NOKE, BB(0, -42, 0, 8.2, .2)), (96, SAGE, B(-8, -8, 0, 3.0, 0))],
                  feet=[(0, FUMI), (4, OOKII), (38, OOKII), (46, KATAHIZA), (82, KATAHIZA), (94, ASHI)], off=[(0, 0), (30, 0), (38, 1), (54, 1), (60, 0)], free=[(0, dict(arm_l=(40, 0, -70), forearm_l=(20, 0, 0))), (3, dict(arm_l=(20, 0, -104), forearm_l=(14, 0, 0))), (18, dict(arm_l=(30, 0, 10), forearm_l=(70, 0, 0))), (62, dict(arm_l=(40, 0, 20), forearm_l=(80, 0, 0))), (80, dict(arm_l=(40, 0, 20), forearm_l=(80, 0, 0))), (94, TARE)],
                  look=[(3, (12, 0, 0)), (20, (-20, 14, 0)), (34, (-24, 10, 0)), (46, (-8, 0, 0)), (60, (-30, 0, 0)), (80, (-30, 0, 0)), (92, (0, 0, 0))], ev=(FUMU(5, 'l'), HOKORI(5, 'l'), S(46, 'tateru_ko'), HOKORI(46), S(60, 'iki'), S(86, 'oi_naru')), fade=(1, 8))


def tateru():
    """三つまとめて、橋に立てて休ませる。18 で突き立つ"""
    TATE, SASU = P((1.6, 23.0, -10.6), (.0, .998, -.04)), P((1.6, 13.8, -10.6), (.0, .998, -.04))
    return ugoki('tateru', 54, [(0, SAGE, B(0, -20, 0, 4.0, 0)), (10, TATE, B(0, 14, 0, 1.0, -.8), 'out_quad'), (18, SASU, B(0, -28, 0, 7.6, 1.4), 'in_cubic'), (32, SASU, B(0, -24, 0, 7.0, 1.0)), (54, SAGE, B(-6, -6, 0, 2.0, 0))], feet=[(0, OOKII), (50, ASHI)], off=[(0, 0), (8, 1), (34, 1), (42, 0)], free=[(0, TARE), (54, TARE)], look=[(10, (10, 0, 0)), (20, (-20, 0, 0)), (36, (-10, 0, 0)), (54, (0, 0, 0))], ev=(S(17, 'tateru_ko'), HOKORI(18)))


def orosu():
    """笈を下ろす。肩の縄を外し、片手で背から前へ回して、橋に置く。橋が沈む。肩を回して、拳を握る"""
    KATA, MAE, OKU = P((5.0, 24.6, -5.4), (-.50, .40, .76)), P((9.6, 17.0, 3.0), (.60, .10, .79)), P((8.8, 7.0, 6.0), (.50, -.50, .70))
    GU = P((4.6, 20.0, -9.6), (-.40, .70, -.60))
    return ugoki('orosu', 104, [(0, SAGE, B(0, -20, 0, 4.0, 0)), (14, KATA, B(-10, -4, -8, 2.0, 0)), (24, MAE, B(-40, -10, -14, 4.6, -.6)), (36, OKU, B(-56, -30, -16, 9.4, -1.6), 'in_quad'), (46, OKU, B(-54, -28, -14, 9.0, -1.6)), (62, SAGE, B(0, 10, 0, .4, -.6)), (74, GU, B(10, 4, 0, 1.4, -.4)), (86, GU, B(-14, -6, 0, 3.4, 0), 'out_quad'), (104, KOBU, B(-22, -14, 2, 5.0, .8))],
                  feet=[(0, OOKII), (50, HIROI), (86, OOKII), (104, ASHI)], free=[(0, TARE), (14, dict(arm_l=(60, 0, 20), forearm_l=(110, 0, 0))), (26, dict(arm_l=(10, 0, -50), forearm_l=(40, 0, 0))), (60, dict(arm_l=(-20, 0, -40), forearm_l=(20, 0, 0))), (72, dict(arm_l=(70, 0, 30), forearm_l=(80, 0, 0), hand_l=(-40, 0, 0))), (86, dict(arm_l=(70, 0, 30), forearm_l=(82, 0, 0), hand_l=(0, 0, 0))), (104, KEN_L)],
                  look=[(14, (0, -10, 0)), (36, (-14, -40, 0)), (48, (-14, -36, 0)), (62, (20, 0, 0)), (74, (-10, 0, 0)), (90, (0, 0, 0))], ev=(S(14, 'oi_naru'), S(26, 'oi_naru'), HOKORI(36), HOKORI(36, 'l'), S(62, 'iki'), S(76, 'kobushi'), S(87, 'kobushi')))


# ================================================================ 崩れ
def kuzure():
    """膝をつく。片手を橋について、大きく息をつく"""
    TSUKU = P((7.0, 4.0, -8.8), (.10, -.62, -.78))
    c = ugoki('kuzure', 84, [(0, SAGE, BB(0, 8, 0, 3.0, -1.0)), (7, TSUKU, BB(16, -40, 8, 9.6, 1.6), 'in_quad'), (12, TSUKU, BB(14, -34, 6, 8.8, 1.4), 'out_quad'), (62, TSUKU, BB(12, -36, 5, 9.0, 1.4)), (74, SAGE, BB(0, -14, 0, 4.4, 0)), (84, SAGE, BB(-10, -8, 0, 3.0, 0))], feet=[(0, ASHI), (7, KATAHIZA), (64, KATAHIZA), (76, OOKII)],
              free=[(0, TARE), (7, dict(arm_l=(44, 0, -10), forearm_l=(50, 0, 0))), (62, dict(arm_l=(44, 0, -10), forearm_l=(50, 0, 0))), (80, TARE)], look=[(7, (-16, 0, 0)), (40, (4, 0, 0)), (62, (0, 0, 0))], ev=(FUMU(6), HOKORI(7), S(8, 'oi_naru'), S(20, 'iki'), S(44, 'iki'), S(66, 'oi_naru')), fade=(2, 7))
    for i in range(7):
        c.set(15 + 7 * i, 'inout_sine', chest=A(-15 + 6 * (i % 2), 5, 2))
    return c


def nukenu():
    """食い込んだ鉞を引く。二度引いて抜けず、足で橋を踏んで、三度目に抜ける（40）"""
    KUI = P((2.2, 8.4, -12.0), (-.04, -.66, -.75))
    H = lambda n: P((2.4 + n * .3, 9.0 + n, -11.0 + n), (-.04, -.62 + .02 * n, -.78))
    return ugoki('nukenu', 58, [(0, KUI, B(4, -44, 0, 9.0, 4.0)), (8, H(1), B(-4, -24, -4, 8.4, 0), 'out_quad'), (13, KUI, B(4, -38, 0, 8.8, 3.0)), (21, H(1.4), B(-8, -18, -6, 8.2, -1.2), 'out_quad'), (26, KUI, B(4, -36, 0, 8.6, 2.6)), (32, KUI, B(0, -40, 0, 9.6, 2.0)), (40, P((6.0, 24.0, -4.0), (.30, .84, .30)), B(-20, 26, -8, 2.0, -3.0), 'out_back'), (58, KATSU, B(-18, -8, 3, 4.4, .2))],
                  feet=[(0, FUMI), (27, FUMI), (33, dict(foot_r=(3.4, 3.4, -8.6, 10, 10), foot_l=(-4.6, 0, 5.0, 0, 30))), (36, dict(foot_r=(3.4, .4, -8.6, 0, 10))), (44, OOKII), (58, ASHI)], off=[(0, 1), (58, 1)], look=[(0, (-10, 0, 0)), (40, (8, 0, 0)), (54, (0, 0, 0))], ev=(S(6, 'ita_naru'), S(19, 'ita_naru'), FUMU(36), S(39, 'ita_naru')), fade=(2, 7), G=10)


def unazuku():
    """頷く。煽られても、怒らない。ゆっくり首を回して、手招きを一つ"""
    TE = P((7.0, 19.0, -9.4), (.10, .44, -.89))
    return ugoki('unazuku', 42, [(0, SAGE, B(-6, -6, 0, 1.6, -.2)), (12, SAGE, B(0, 4, 0, 1.0, -.4)), (22, TE, B(-14, 0, 0, 2.2, 0)), (27, P((7.0, 20.6, -8.0), (.10, .90, -.42)), B(-14, 2, 0, 2.0, 0)), (31, TE, B(-14, 0, 0, 2.2, 0)), (42, SAGE, B(-6, -6, 0, 1.6, -.2))], free=[(0, TARE)], look=[(6, (0, 0, -24)), (12, (10, 0, 0)), (17, (0, 0, 24)), (22, (-6, 0, 0)), (31, (0, 0, 0))], ev=(S(6, 'oi_naru'), S(14, 'kobushi')))


# ================================================================ 薙刀（弥平）: 流れる
def nagi_yoko():
    return k('nagi_yoko', 13, 38, (RR, B(-82, -8, -6, 6.0, .2)), (CC, B(6, -18, 2, 7.0, 3.4)), (LL, B(76, -10, 8, 5.6, 3.0)), ev=[FURU(11), FUMU(13), HOKORI(13)])


def nagi_kaesu():
    return k('nagi_kaesu', 11, 34, (LL, B(80, -8, 6, 6.0, 1.4)), (CC, B(-6, -18, -2, 6.6, 3.4)), (RR, B(-74, -10, -8, 5.6, 3.0)), feet=(FUMI, FUMI_L), prev='tetsu_nagi_yoko', ev=[FURU(9)])


def nagi_ashi():
    return k('nagi_ashi', 14, 38, (LOW, B(-80, -26, -10, 10.6, .2)), (P((2.8, 9.0, -11.4), (-.06, -.36, -.93)), B(4, -38, 2, 11.2, 2.8)), (P((-6.0, 9.6, -5.0), (-.95, -.24, .20)), B(72, -34, 10, 10.4, 2.6)), look=(-6, 0, 0), ev=[FURU(12), HOKORI(14)])


def nagi_tate():
    return k('nagi_tate', 16, 42, (UU, B(-8, 24, 0, .4, -2.0)), (DD, B(4, -34, 0, 8.4, 4.6)), (P((1.8, 9.0, -11.8), (-.04, -.64, -.77)), B(2, -44, 0, 9.4, 5.0)), run=3.2, follow=1.6, over=.03, hold=5, osc=.8, ev=[S(3, 'oi_naru'), OMO(14), FUMU(16), HOKORI(16), [16, 'fx:core/land_dust@root']])


def nagi_ishi():
    """石突きを跳ね上げる"""
    return k('nagi_ishi', 10, 30, (P((5.0, 22.0, -5.0), (.24, .20, .95)), B(-30, 2, 0, 5.0, -1.0)), (P((2.0, 21.0, -9.0), (.10, -.50, .86)), B(30, 8, 0, 4.6, 3.2)), (P((1.0, 24.6, -7.0), (.10, -.70, .70)), B(38, 16, 4, 3.4, 3.4)), ev=[FURU(8)])


# ================================================================ 鉞（岩松）: 真っ直ぐ
def ono_yoko():
    return k('ono_yoko', 17, 46, (P((9.6, 19.0, 3.4), (.80, .24, .55)), B(-92, 0, -8, 5.6, -.6)), (P((3.0, 16.4, -11.8), (-.06, -.10, -.99)), B(10, -20, 2, 7.8, 4.0)), (LL, B(88, -14, 12, 7.0, 3.6)), E_O, run=3.6, follow=3.0, settle=7, G=10, ev=[S(4, 'oi_naru'), OMO(14), FUMU(17), HOKORI(17)])


def ono_otosu():
    """真っ向。跳ねるほど反って、橋板まで落とす"""
    return k('ono_otosu', 21, 50, (P((3.6, 31.4, 1.4), (.06, .36, .93)), B(-6, 34, 0, -.8, -3.0)), (P((2.2, 8.6, -12.4), (-.04, -.62, -.78)), B(4, -48, 0, 10.4, 5.4)), (P((2.2, 7.6, -12.2), (-.04, -.66, -.75)), B(4, -52, 0, 10.8, 5.4)), E_O, run=3.4, follow=1.2, over=.02, hold=8, osc=1.2, G=10, ev=[S(4, 'oi_naru'), S(10, 'iki'), OMO(18), FUMU(21), HOKORI(21), HOKORI(21, 'l')])


def ono_kachi():
    return k('ono_kachi', 15, 42, (P((8.8, 8.6, 2.6), (.60, -.62, .50)), B(-66, -30, -10, 10.4, -.4)), (P((3.0, 17.0, -12.0), (-.06, .16, -.98)), B(8, -6, 0, 6.0, 3.6)), (LUP, B(58, 20, 12, 1.0, 3.4)), E_O, run=3.2, G=10, ev=[OMO(12), FUMU(15), HOKORI(15)])


# ================================================================ 槍（小夜）: 細かく、鋭い
def yari_tsuki():
    w, h, f = P((10.0, 16.4, 5.4), (-.06, .02, -.998)), P((3.4, 18.0, -15.4), (-.08, .02, -.997)), P((3.8, 17.8, -13.6), (-.08, .02, -.997))
    return k('yari_tsuki', 11, 27, (w, B(-58, 2, 0, 5.6, -2.4)), (h, B(28, -14, 0, 6.0, 5.2)), (f, B(24, -14, 0, 6.0, 4.6)), run=1.8, follow=1.2, over=.02, hold=1, osc=.4, G=11, ev=[S(9, 'tsuki'), FUMU(11)])


def yari_harai():
    return k('yari_harai', 11, 32, (LL, B(66, -8, 4, 5.4, .8)), (CC, B(-4, -14, 0, 6.0, 3.0)), (P((9.0, 17.0, -5.6), (.72, .10, -.68)), B(-48, -8, -4, 5.0, 2.4)), G=10, ev=[FURU(9)])


def yari_ashi():
    return k('yari_ashi', 13, 36, (P((9.0, 11.6, 1.0), (.80, -.40, .44)), B(-72, -22, -8, 10.0, 0)), (P((3.0, 9.6, -11.6), (-.06, -.34, -.94)), B(6, -34, 2, 10.6, 2.8)), (P((-5.6, 10.0, -5.0), (-.95, -.20, .22)), B(66, -30, 8, 10.0, 2.6)), look=(-6, 0, 0), G=10, ev=[FURU(11), HOKORI(13)])


# ================================================================ 鎖鎌（蓑助）: 回す
MAWASU = dict(arm_l=(150, 0, -30), forearm_l=(40, 0, 0), hand_l=(0, 0, 0))


def kusari_mawasu():
    """左の手の鎖を、横に大きく薙ぐ"""
    return k('kusari_mawasu', 12, 34, (KAMAK, B(56, -4, 6, 5.0, -.4)), (KAMAK, B(-10, -14, 0, 6.0, 2.4)), (P((8.8, 16.0, -3.0), (.20, .80, -.50)), B(-66, -10, -8, 5.4, 2.0)), E_K, off=[(0, 0)], free=[(0, KEN_L), (6, dict(arm_l=(80, 0, -120), forearm_l=(20, 0, 0))), (12, dict(arm_l=(84, 0, -30), forearm_l=(6, 0, 0))), (15, dict(arm_l=(80, 0, 40), forearm_l=(20, 0, 0))), (34, KEN_L)], G=6, ev=[S(8, 'kusari_furu')])


def kusari_nage():
    """頭の上で回した分銅を、真っ直ぐ放る"""
    return k('kusari_nage', 15, 38, (KAMAK, B(48, 10, 4, 5.0, -2.0)), (KAMAK, B(-34, -20, 0, 6.8, 4.2)), (KAMAK, B(-42, -18, 0, 6.4, 3.8)), E_K, off=[(0, 0)], free=[(0, MAWASU), (4, dict(arm_l=(168, 0, 10), forearm_l=(30, 0, 0))), (8, dict(arm_l=(150, 0, -50), forearm_l=(40, 0, 0))), (11.5, dict(arm_l=(170, 0, -10), forearm_l=(66, 0, 0))), (15, dict(arm_l=(86, 0, 4), forearm_l=(2, 0, 0))), (24, dict(arm_l=(80, 0, 4), forearm_l=(6, 0, 0))), (30, dict(arm_l=(20, 0, -30), forearm_l=(90, 0, 0))), (38, KEN_L)], run=2.4, G=6, ev=[S(1, 'kusari_mawasu_ko'), S(13, 'kusari_nageru')])


def kusari_kama():
    """鎌で掻き切る"""
    return k('kusari_kama', 10, 28, (P((9.4, 25.0, 1.0), (.50, .76, .42)), B(-56, 10, -6, 3.6, -.6)), (P((2.2, 17.6, -11.6), (-.30, .30, -.90)), B(18, -22, 2, 6.8, 3.6)), (P((-3.8, 12.0, -7.6), (-.80, -.20, -.56)), B(56, -26, 8, 7.2, 3.2)), E_K, off=[(0, 0)], free=[(0, KEN_L), (10, dict(arm_l=(-10, 0, -60), forearm_l=(40, 0, 0))), (28, KEN_L)], G=6, ev=[FURU(8)])


# ================================================================ 刺股（お藤）: 押す
def sasu_osu():
    w, h, f = P((9.6, 15.4, 4.4), (-.06, .04, -.997)), P((4.0, 18.0, -14.0), (-.06, .06, -.996)), P((4.2, 18.4, -14.6), (-.06, .08, -.995))
    return k('sasu_osu', 13, 36, (w, B(-50, -4, 0, 7.0, -2.0)), (h, B(18, -22, 0, 8.0, 5.0)), (f, B(20, -26, 0, 8.2, 6.0)), run=2.4, follow=3.0, over=.02, hold=4, osc=.6, G=12, ev=[FUMU(12), S(12, 'osu'), HOKORI(13)])


def sasu_harai():
    return k('sasu_harai', 12, 34, (RR, B(-70, -8, -4, 6.4, .2)), (CC, B(6, -18, 2, 7.0, 3.2)), (LL, B(66, -10, 6, 6.0, 2.8)), G=11, ev=[FURU(10)])


def sasu_ashi():
    return k('sasu_ashi', 14, 38, (P((8.4, 12.0, 3.0), (.30, -.44, -.85)), B(-46, -20, -6, 10.0, -1.4)), (P((3.6, 8.6, -12.8), (-.06, -.40, -.91)), B(12, -36, 2, 10.8, 3.8)), (P((2.0, 14.0, -12.6), (-.16, .10, -.98)), B(20, -10, 0, 7.4, 3.4)), look=(-6, 0, 0), G=11, ev=[FURU(12), HOKORI(14)])


# ================================================================ 金砕棒（源七）: 叩く
def bou_yoko():
    return k('bou_yoko', 17, 46, (P((9.8, 17.4, 3.6), (.86, .10, .50)), B(-96, -2, -8, 6.4, -.8)), (P((3.2, 16.0, -11.6), (-.06, -.06, -.99)), B(12, -22, 2, 8.6, 4.2)), (P((-5.4, 18.0, -5.0), (-.90, .20, .38)), B(94, -12, 14, 7.6, 3.8)), E_O, run=3.8, follow=3.4, settle=7, G=9, ev=[S(4, 'oi_naru'), OMO(14), FUMU(17), HOKORI(17)])


def bou_otosu():
    return k('bou_otosu', 20, 48, (P((3.4, 30.6, 2.0), (.06, .20, .98)), B(-6, 32, 0, -.4, -3.0)), (P((2.2, 9.0, -12.2), (-.04, -.54, -.84)), B(4, -46, 0, 10.6, 5.2)), (P((2.2, 8.0, -12.0), (-.04, -.60, -.80)), B(4, -50, 0, 11.0, 5.2)), E_O, run=3.6, follow=1.2, over=.02, hold=7, osc=1.8, G=9, ev=[S(10, 'iki'), OMO(17), FUMU(20), HOKORI(20), HOKORI(20, 'l')])


def bou_tsuki():
    return k('bou_tsuki', 12, 34, (P((9.0, 16.0, 3.0), (-.04, .04, -.998)), B(-48, 0, 0, 6.6, -2.0)), (P((3.6, 17.6, -12.6), (-.06, .04, -.997)), B(20, -18, 0, 7.6, 4.6)), (P((3.8, 17.4, -11.8), (-.06, .02, -.998)), B(18, -18, 0, 7.4, 4.2)), E_O, run=2.0, follow=1.4, over=.02, hold=2, osc=.6, G=9, ev=[OMO(10), FUMU(12)])


# ================================================================ 素手（鉄心）
UCHI = dict(arm_l=(20, 0, 14), forearm_l=(116, 0, 0))                                     # 引いた左
NOBI = dict(arm_l=(92, 0, 10), forearm_l=(2, 0, 0))                                       # 伸びた左


def te_migi():
    return te('te_migi', 9, 26, (P((8.6, 16.4, 2.6), (-.10, .20, -.97)), B(-62, 0, -4, 5.6, -1.4)), (P((1.8, 20.0, -14.6), (-.10, .10, -.99)), B(34, -20, 2, 7.0, 4.8)), (P((-1.0, 19.6, -12.8), (-.36, .04, -.93)), B(48, -20, 4, 6.8, 4.6)), KEN_L, UCHI, UCHI, ev=[S(7, 'kobushi_furu'), FUMU(9), HOKORI(9)])


def te_hidari():
    return te('te_hidari', 8, 24, (P((5.0, 18.6, -9.6), (-.20, .40, -.89)), B(40, 0, 4, 5.6, -.8)), (P((7.6, 16.0, -2.6), (-.10, .40, -.91)), B(-44, -18, -2, 6.8, 4.4)), (P((7.8, 15.8, -2.0), (-.10, .40, -.91)), B(-54, -18, -4, 6.6, 4.2)), UCHI, NOBI, dict(arm_l=(88, 0, 24), forearm_l=(14, 0, 0)), feet=(ASHI, FUMI_L), ev=[S(6, 'kobushi_furu'), FUMU(8, 'l'), HOKORI(8, 'l')])


def te_age():
    return te('te_age', 11, 32, (P((8.6, 8.6, -1.6), (.0, -.30, -.95)), B(-40, -34, -8, 11.4, 0)), (P((3.0, 23.0, -11.6), (-.10, .90, -.42)), B(22, 6, 2, 4.0, 4.4)), (P((2.0, 31.0, -6.0), (-.10, .98, .10)), B(36, 28, 8, -.6, 3.4)), KEN_L, dict(arm_l=(10, 0, -30), forearm_l=(60, 0, 0)), dict(arm_l=(-10, 0, -50), forearm_l=(40, 0, 0)), run=2.6, follow=2.4, ev=[S(8, 'kobushi_furu'), FUMU(11), HOKORI(11)])


def te_tataku():
    """両の拳を組んで、頭の上から"""
    return te('te_tataku', 15, 42, (P((2.4, 32.6, 1.0), (-.10, .40, .91)), B(0, 34, 0, -1.0, -2.6)), (P((1.6, 11.0, -13.2), (-.10, -.50, -.86)), B(0, -46, 0, 10.4, 5.2)), (P((1.6, 9.0, -12.6), (-.10, -.60, -.79)), B(0, -52, 0, 11.0, 5.2)), dict(arm_l=(186, 0, 12), forearm_l=(26, 0, 0)), dict(arm_l=(62, 0, 16), forearm_l=(6, 0, 0)), dict(arm_l=(50, 0, 16), forearm_l=(6, 0, 0)), feet=(ASHI, HIROI), run=3.0, follow=1.2, hold=5, over=.02, ev=[S(7, 'iki'), S(12, 'kobushi_furu'), FUMU(15), HOKORI(15), HOKORI(15, 'l')])


def te_tsukamu():
    """両腕を開いて、掴みに来る"""
    return te('te_tsukamu', 14, 38, (P((11.6, 21.0, -4.0), (.60, .30, -.74)), B(0, 6, 0, 5.0, -1.4)), (P((2.4, 18.0, -13.0), (-.50, .06, -.86)), B(0, -28, 0, 7.6, 5.4)), (P((1.0, 20.0, -10.6), (-.60, .30, -.74)), B(0, -12, 0, 5.6, 4.0)), dict(arm_l=(80, 0, -84), forearm_l=(20, 0, 0)), dict(arm_l=(84, 0, 20), forearm_l=(20, 0, 0)), dict(arm_l=(80, 0, 30), forearm_l=(50, 0, 0)), run=2.8, ev=[S(12, 'kobushi_furu'), FUMU(14)])


def te_ashi():
    """払い腰の低い蹴り"""
    return te('te_ashi', 12, 36, (KOBU, B(-50, -8, -6, 7.6, 0)), (P((8.6, 16.0, -2.0), (.40, .40, -.82)), B(30, 6, -14, 8.0, .6)), (P((8.8, 15.6, -1.4), (.50, .40, -.76)), B(58, 4, -10, 7.4, .4)), KEN_L, dict(arm_l=(40, 0, -60), forearm_l=(40, 0, 0)), KEN_L,
              legs=[(0, dict(footw_r=(1,))), (6, dict(footw_r=(1,))), (8.5, dict(footw_r=(0,), leg_r=(20, 0, 60), shin_r=(-60, 0, 0))), (12, dict(leg_r=(56, 0, 16), shin_r=(-2, 0, 0))), (16, dict(leg_r=(50, 0, -20), shin_r=(-8, 0, 0))), (24, dict(leg_r=(20, 0, 10), shin_r=(-40, 0, 0))), (28, dict(footw_r=(1,)))], ev=[S(10, 'kobushi_furu'), HOKORI(12)])


# ================================================================ 弓（千代）: 待つ
#   弓は右手。左手で弦を引く。YU=弓を押し出した手、TS=番える時の左
YU = P((6.0, 22.0, -13.0), (.05, .998, -.02))
YU0 = P((5.6, 16.0, -10.0), (-.20, .90, -.40))
TSUGAE, HIKI, HANASU = dict(arm_l=(74, 0, 34), forearm_l=(40, 0, 0)), dict(arm_l=(88, 0, -58), forearm_l=(126, 0, 0)), dict(arm_l=(80, 0, -104), forearm_l=(30, 0, 0))
HB = B(-64, 0, 0, 5.6, .2)


def yumi_hiku():
    """番えて、引き絞って、放つ（24）"""
    return ugoki('yumi_hiku', 46, [(0, YU0, B(-40, -6, 0, 4.6, 0)), (6, YU, B(-50, 0, 0, 5.0, 0)), (14, YU, HB), (23.6, YU, B(-68, 4, 0, 6.0, -.2)), (24.4, P((6.4, 22.6, -13.6), (.05, .97, -.24)), B(-74, 4, 0, 5.6, .2), 'out_expo'), (34, YU, B(-60, 0, 0, 5.0, 0)), (46, YU0, B(-46, -4, 0, 4.2, 0))], base=OOKII, G=6,
                  free=[(0, TARE), (5, TSUGAE), (7, TSUGAE), (16, HIKI), (23.6, HIKI), (24.6, HANASU), (32, HANASU), (46, TARE)], look=[(0, (0, 0, 0))], ev=(S(6, 'tsugaeru'), S(8, 'shiboru'), [24, 'tetsu:hanatsu']), fade=(3, 6))


def yumi_hanatsu():
    """遠間の一矢。弓を取って、ゆっくり引く。放つのは 36"""
    return ugoki('yumi_hanatsu', 60, [(0, OI, B(-40, 10, -6, 3.4, -1.4)), (10, YU0, B(-40, -6, 0, 4.6, 0)), (16, YU, B(-50, 0, 0, 5.0, 0)), (25, YU, HB), (35.6, YU, B(-68, 4, 0, 6.0, -.2)), (36.4, P((6.4, 22.6, -13.6), (.05, .97, -.24)), B(-74, 4, 0, 5.6, .2), 'out_expo'), (46, YU, B(-60, 0, 0, 5.0, 0)), (60, YU0, B(-46, -4, 0, 4.2, 0))], base=OOKII, G=6,
                  free=[(0, TARE), (14, TSUGAE), (18, TSUGAE), (28, HIKI), (35.6, HIKI), (36.6, HANASU), (44, HANASU), (58, TARE)], ev=(S(2, 'oi_naru'), S(16, 'tsugaeru'), S(18, 'shiboru'), [36, 'tetsu:hanatsu']), fade=(3, 6))


# ================================================================ 返し・遠間
def ishizuki():
    return k('ishizuki', 9, 30, (P((8.6, 20.0, -9.0), (.20, .30, -.93)), B(30, -4, 0, 5.4, -1.2)), (P((4.6, 19.0, -8.0), (.16, .20, .97)), B(-20, -14, 0, 6.6, 4.4)), (P((5.0, 18.6, -7.4), (.16, .24, .96)), B(-26, -14, 0, 6.4, 4.0)), run=1.8, follow=1.2, over=.02, hold=1, osc=.6, ev=[FURU(7), FUMU(9), HOKORI(9)])


def nage():
    """掴んで、腰に乗せて放る"""
    return k('nage', 15, 46, (P((11.0, 20.0, -5.0), (.50, .30, -.81)), B(-10, 4, 0, 5.6, -1.6)), (P((2.4, 17.6, -12.6), (-.40, .06, -.91)), B(6, -28, 0, 8.0, 5.2)), (P((-6.4, 25.0, -3.0), (-.80, .50, .30)), B(96, 14, 14, 4.0, 2.6)), E_T, run=3, follow=4.4, settle=6, off=[(0, 0)], free=[(0, KEN_L), (10, dict(arm_l=(80, 0, -80), forearm_l=(20, 0, 0))), (15, dict(arm_l=(84, 0, 20), forearm_l=(24, 0, 0))), (20, dict(arm_l=(110, 0, -70), forearm_l=(20, 0, 0))), (46, KEN_L)], ev=[S(13, 'kobushi_furu'), FUMU(15), HOKORI(15), S(19, 'furu_omo')])


def nageuchi():
    """縄の付いた得物を投げ（16）、片足で踏んばって縄を引き（42）、戻った得物を掴む（51）"""
    HIKU = P((5.0, 18.0, -12.0), (-.10, .10, -.99))
    return ugoki('nageuchi', 72, [(0, YARI, B(-24, -10, 2, 4.6, .6)), (11, P((9.6, 28.0, 4.0), (.06, .18, -.98)), B(-70, 18, -6, 4.0, -2.6)), (16, P((3.0, 20.6, -14.6), (-.10, -.10, -.99)), B(30, -26, 2, 7.6, 5.0), 'in_quad'), (20, P((1.6, 14.0, -12.6), (-.30, -.40, -.86)), B(40, -32, 4, 8.0, 5.0), 'out_quad'), (32, HIKU, B(10, -16, 0, 6.0, 1.6)), (40, HIKU, B(16, -20, 0, 6.6, 2.4)),
                                  (45, P((9.8, 19.0, 3.0), (.10, .20, -.97)), B(-60, 14, -6, 5.6, -2.6), 'in_quad'), (51, P((8.6, 23.0, -7.0), (.10, .50, -.86)), B(-40, 12, -4, 4.4, -1.6)), (54, P((8.8, 22.0, -3.0), (.30, .60, -.70)), B(-54, 8, -6, 4.6, -2.0), 'out_quad'), (72, YARI, B(-24, -10, 2, 4.6, .6))],
                  feet=[(0, ASHI), (11, OOKII), (16, FUMI), (36, FUMI), (45, OOKII), (72, ASHI)], free=[(0, TARE), (11, dict(arm_l=(86, 0, 10), forearm_l=(10, 0, 0))), (17, dict(arm_l=(-10, 0, -60), forearm_l=(40, 0, 0))), (34, dict(arm_l=(76, 0, 20), forearm_l=(40, 0, 0))), (45, dict(arm_l=(20, 0, 0), forearm_l=(110, 0, 0))), (70, TARE)],
                  ev=(S(10, 'iki'), S(15, 'nageru'), FUMU(16), HOKORI(16), S(42, 'nawa_hiku'), S(51, 'uketoru')), fade=(3, 7))


def _tobu(name, d, o, L, at=DD, ev=(), cut_=0):
    """跳んで落とす。d=踏み切り o=落ちる"""
    KU = dict(footw_r=(0,), footw_l=(0,), leg_r=(66, 0, 12), shin_r=(-96, 0, 0), leg_l=(34, 0, -14), shin_l=(-84, 0, 0))
    k0 = [(0, KATSU, B(-18, -8, 3, 4.4, .2))]
    if cut_:
        k0 += [(cut_ * .3, P((6.0, 24.0, -7.0), (.10, .96, .24)), B(-10, 8, 0, 2.4, -.6)), (cut_ * .8, P((5.4, 25.0, -6.0), (.08, .90, .42)), B(-8, 12, 0, 2.0, -.8))]
    return ugoki(name, L, k0 + [(d - 3, P((5.0, 13.0, -6.0), (.20, .10, .97)), B(-6, -40, 0, 11.6, .6)), (d + 2, UU, B(-4, 16, 0, -1.4, -1.0), 'out_expo'), (o - 6, P((3.4, 32.0, 2.0), (.06, .30, .95)), B(-4, 36, 0, 0, -2.4)), (o, P((2.2, 8.6, -12.4), (-.04, -.60, -.80)), B(2, -50, 0, 11.2, 5.0), 'in_quad'), (o + 1.4, at, B(2, -54, 0, 11.8, 5.0), 'out_quad'), (o + 12, at, B(2, -50, 0, 11.0, 4.6)), (L, KATSU, B(-18, -8, 3, 4.4, .2))],
                 feet=[(0, ASHI), (d - 4, HIROI), (o, FUMI), (o + 14, FUMI), (L, ASHI)], legs=[(d - 1, dict(footw_r=(1,), footw_l=(1,))), (d + 2, KU), (o - 4, KU), (o - 1, dict(footw_r=(1,), footw_l=(1,)))], off=[(0, 1), (L, 1)], look=[(d - 3, (6, 0, 0)), (o - 5, (-26, 0, 0)), (o, (-10, 0, 0)), (L, (0, 0, 0))],
                 ev=(S(max(0, d - 6), 'oi_naru'), S(d - 1, 'fumikiri'), S(o - 4, 'furu_omo'), HOKORI(o), HOKORI(o, 'l'), *ev), fade=(3, 7), G=10)


def tobikomi():
    return _tobu('tobikomi', 14, 38, 72)


# ================================================================ 大技
def gachirin():
    """月輪薙ぎの構え。薙刀を頭の上で二度回し、月を背に止める"""
    keys, N = [(0, YARI, B(-24, -10, 2, 4.6, .6))], 12
    for i in range(N + 1):
        a = -math.pi / 2 + math.tau * 2 * i / N
        keys.append((6 + 24 * i / N, P((3.0 + 1.6 * math.cos(a), 33.0, -2.0 + 1.6 * math.sin(a)), (math.cos(a), .06, math.sin(a))), B(-10 + 8 * math.sin(a), 6, 3 * math.cos(a), 3.4, -.4), 'linear'))
    keys += [(36, P((9.4, 22.0, 1.0), (.62, .78, .10)), B(-60, -4, -6, 7.4, -.4), 'out_quad'), (62, P((9.6, 21.6, 1.4), (.64, .76, .12)), B(-62, -4, -6, 7.6, -.4))]
    return ugoki('gachirin', 62, keys, feet=[(0, ASHI), (6, HIROI), (30, HIROI), (36, OOKII)], off=[(0, 1), (4, 1), (7, 0), (30, 0), (35, 1)], free=[(0, TARE), (8, HIRAKI), (30, HIRAKI)], look=[(6, (10, 0, 0)), (36, (0, 0, 0))], ev=(S(7, 'furu'), S(13, 'furu'), S(19, 'furu'), S(25, 'furu'), FUMU(36), HOKORI(36)), G=8)


def _gachi(name, W, H, F, sink):
    """一回りの大薙ぎ。体ごと回って、輪を放つ（15）"""
    return k(name, 15, 32, (W, B(-84, -6 - sink, -6, 5.6 + sink * .5, 0)), (H, B(4, -14 - sink * 1.4, 2, 6.4 + sink * .5, 2.0)), (F, B(70, -8 - sink, 8, 5.6 + sink * .5, 1.8)), feet=(OOKII, HIROI), run=4.6, follow=3.0, G=8, turns=dict(spin=[(0, 0), (8, -30, 'in_quad'), (17, 330, 'out_cubic'), (24, 360)]), ev=[OMO(12), S(15, 'gachirin'), HOKORI(15)])


def gachi_ue():
    return _gachi('gachi_ue', P((9.8, 24.4, 1.0), (.90, .26, .34)), P((3.0, 24.0, -11.6), (-.04, .10, -.99)), P((-4.4, 24.6, -5.0), (-.92, .20, .34)), 0)


def gachi_shita():
    return _gachi('gachi_shita', P((9.4, 11.0, 1.0), (.84, -.40, .36)), P((3.0, 9.4, -11.6), (-.06, -.32, -.95)), P((-5.6, 9.8, -5.0), (-.94, -.24, .24)), 10)


def hashiwari():
    return _tobu('hashiwari', 44, 66, 92, P((2.2, 7.6, -12.2), (-.04, -.66, -.75)), cut_=42)


def hashiwari_mata():
    return _tobu('hashiwari_mata', 4, 22, 46, P((2.2, 7.6, -12.2), (-.04, -.66, -.75)))


def hoshinui():
    """星縫いの構え。槍をすうっと引き、穂先で星を一つずつ数えて、低く"""
    HO = lambda x, y: P((7.6, 17.0 + y, -5.4), (-.12 + x, .30 + y * .06, -.94))
    return ugoki('hoshinui', 60, [(0, YARI, B(-24, -10, 2, 4.6, .6)), (8, TSUE, B(-10, 0, 0, 2.0, -.4)), (18, HO(-.3, 1), B(-34, -6, 0, 5.4, 0), 'out_quad'), (24, HO(-.1, -1), B(-34, -6, 0, 5.6, 0)), (30, HO(.1, 1), B(-34, -6, 0, 5.4, 0)), (38, P((10.0, 16.2, 5.0), (-.06, .02, -.998)), B(-60, -4, 0, 8.0, -2.4), 'inout_cubic'), (60, P((10.0, 16.0, 5.2), (-.06, .02, -.998)), B(-62, -4, 0, 8.4, -2.6))], feet=[(0, ASHI), (36, OOKII)], ev=(S(8, 'tateru_ko'), S(18, 'suzu'), S(24, 'suzu'), S(30, 'suzu'), FUMU(38)), G=11)


def _nui(name, h, L, dy, x):
    w, a, f = P((10.0, 16.4 + dy * .4, 5.6), (-.06, .02 + dy * .02, -.998)), P((3.4 + x, 18.6 + dy, -15.6), (-.08 + x * .03, .03 * dy, -.996)), P((4.4 + x, 18.2 + dy, -11.0), (-.08, .03 * dy, -.996))
    return k(name, h, L, (w, B(-58, 0, 0, 6.4, -2.4)), (a, B(30, -14 + dy * 2, 0, 6.6, 5.4)), (f, B(6, -12, 0, 6.2, 3.0)), (w, B(-50, 0, 0, 6.2, -1.6)), run=1.6, follow=1.0, over=.02, osc=.3, settle=3, G=11, fade=(2, 3), ev=[S(h - 2, 'tsuki')])


def nui_a():
    return _nui('nui_a', 9, 20, 1.4, .6)


def nui_b():
    return _nui('nui_b', 9, 20, -1.6, -.8)


def nui_tome():
    """最後の一突きは、長く溜める"""
    w, h = P((10.4, 17.4, 7.0), (-.04, .04, -.998)), P((2.8, 21.0, -16.0), (-.08, .12, -.99))
    return k('nui_tome', 18, 46, (w, B(-74, 4, -4, 9.0, -3.6)), (h, B(34, -18, 0, 7.6, 6.4)), (P((3.2, 20.6, -14.6), (-.08, .10, -.99)), B(32, -18, 0, 7.6, 6.0)), run=1.8, follow=1.2, over=.02, hold=4, osc=.8, G=11, feet=(OOKII, FUMI), ev=[S(2, 'iki'), S(16, 'tsuki'), FUMU(18), HOKORI(18)])


def jagarami():
    """蛇絡みの構え。鎖を長く繰り出し、頭の上で回し始める"""
    fr = [(0, KEN_L), (10, dict(arm_l=(30, 0, -60), forearm_l=(20, 0, 0)))]
    for i in range(17):
        a = math.tau * i / 8
        fr.append((16 + 3 * i, dict(arm_l=(160 + 10 * math.sin(a), 0, -16 + 12 * math.cos(a)), forearm_l=(26 + 10 * math.cos(a), 0, 0), hand_l=(16 * math.sin(a), 0, 16 * math.cos(a)))))
    return ugoki('jagarami', 64, [(0, KAMAK, B(-18, -8, 2, 4.4, .4)), (12, P((9.0, 13.0, -2.0), (.50, .20, -.84)), B(-40, -14, 0, 6.0, 0)), (20, KAMAK, B(30, 4, 2, 5.4, -.8)), (64, KAMAK, B(34, 4, 2, 5.6, -.8))], feet=[(0, ASHI), (18, OOKII)], free=fr, ev=(S(8, 'kusari_furu'), S(16, 'kusari_mawasu_ko'), S(28, 'kusari_mawasu_ko'), S(40, 'kusari_mawasu_ko'), S(52, 'kusari_mawasu_ko')), G=6)


def ja_nage():
    """分銅を放る（17）。放った後は、手繰る"""
    fr = []
    for i in range(6):
        a = math.tau * i / 4
        fr.append((2.2 * i, dict(arm_l=(160 + 12 * math.sin(a), 0, -16 + 14 * math.cos(a)), forearm_l=(30 + 12 * math.cos(a), 0, 0), hand_l=(0, 0, 0))))
    fr += [(13.6, dict(arm_l=(176, 0, -20), forearm_l=(70, 0, 0))), (17, dict(arm_l=(88, 0, 4), forearm_l=(0, 0, 0))), (22, dict(arm_l=(84, 0, 4), forearm_l=(4, 0, 0))), (27, dict(arm_l=(10, 0, -30), forearm_l=(100, 0, 0))), (36, dict(arm_l=(150, 0, -20), forearm_l=(40, 0, 0)))]
    return ugoki('ja_nage', 36, [(0, KAMAK, B(34, 4, 2, 5.6, -.8)), (13.6, KAMAK, B(50, 12, 4, 5.0, -2.4)), (17, KAMAK, B(-36, -22, 0, 7.4, 4.6), 'in_quad'), (22, KAMAK, B(-40, -20, 0, 7.0, 4.2)), (27, KAMAK, B(6, 8, 0, 5.4, -1.6)), (36, KAMAK, B(34, 4, 2, 5.6, -.8))], feet=[(0, OOKII), (17, FUMI_L), (24, FUMI_L), (30, OOKII)], free=fr, ev=(S(15, 'kusari_nageru'), FUMU(17, 'l'), HOKORI(17, 'l'), S(26, 'kusari_furu')), G=6, fade=(3, 5))


SEKI = P((6.6, 13.6, -9.4), (-.10, .02, -.995))


def sekidome():
    """関止めの構え。刺股を大きく回して橋に寝かせ、肩を入れて低くなる"""
    return ugoki('sekidome', 60, [(0, YARI, B(-24, -10, 2, 4.6, .6)), (10, UU, B(-30, 16, -4, 2.4, -1.0)), (20, RR, B(-70, -6, -6, 6.0, 0)), (32, SEKI, B(-20, -34, 0, 10.6, 2.4), 'inout_cubic'), (60, SEKI, B(-20, -38, 0, 11.2, 2.4))], feet=[(0, ASHI), (24, OOKII), (32, FUMI_L)], look=[(32, (16, 0, 0)), (60, (18, 0, 0))], ev=(S(14, 'furu_omo'), FUMU(32, 'l'), HOKORI(32, 'l'), S(50, 'iki')), G=12)


def seki_kamae():
    return ugoki('seki_kamae', 20, [(0, UU, B(30, 10, 0, 4.0, 0)), (9, SEKI, B(-20, -34, 0, 10.6, 2.4), 'inout_cubic'), (20, SEKI, B(-20, -38, 0, 11.2, 2.4))], feet=[(0, OOKII), (8, FUMI_L)], look=[(9, (16, 0, 0))], ev=(FUMU(9, 'l'), HOKORI(9, 'l')), G=12, turns=dict(spin=[(0, -180), (8, 0, 'out_quad')]), fade=(2, 4))


def seki_hashiru():
    """押して走る。背をまっすぐ前へ倒し、鉄の下駄が橋を削る。二歩で 10 tick"""
    c = Ken('tetsu_seki_hashiru', 10, 'loop', fade=(3, 4))
    c.grip = 12
    for i in range(9):
        a = math.tau * i / 8
        x, z = math.sin(a), math.cos(a)
        c.blade.append((10 * i / 8, st(P((6.6, 13.8 + .5 * abs(z), -9.6), (-.10, .02 + .02 * x, -.995))), 'linear'))
        c.set(10 * i / 8, 'inout_sine', **B(-16 + 6 * z, -44, 3 * x, 8.0 + 1.4 * abs(z), 3.4, .6 * x))
    c.set(0, off=(1,), look=(26, 0, 0), knee_r=(10,), knee_l=(10,), **TARE)
    n = 12
    for i in range(n + 1):
        for s, ph in (('r', 0), ('l', .5)):
            u = (i / n + ph) % 1
            zz, y, r = (-9 + 18 * u / .5, 0, 0) if u < .5 else (9 - 18 * (u - .5) / .5, 4.4 * math.sin(math.pi * (u - .5) / .5), -40 * math.sin(math.pi * (u - .5) / .5))
            c.set(10 * i / n, 'linear', **{'foot_' + s: ((3.4 if s == 'r' else -3.4), y, zz, r, 10)})
    c.ev(FUMU(0), HOKORI(0), FUMU(5, 'l'), HOKORI(5, 'l'))
    c.dense = (0, 0)
    c.wire(None)
    return c


def seki_tomaru():
    """踏みとどまる。橋を削って止まり、振り向く"""
    return ugoki('seki_tomaru', 36, [(0, SEKI, B(-16, -44, 0, 8.6, 3.4)), (6, P((7.6, 17.0, -6.0), (-.10, .30, -.95)), B(-30, 16, -4, 7.0, -3.0), 'out_quad'), (14, UU, B(-40, 10, -4, 4.4, -1.4)), (36, UU, B(-30, 10, 0, 4.0, 0))], feet=[(0, FUMI), (5, OOKII)], ev=(S(1, 'suberidome'), HOKORI(3), HOKORI(6, 'l')), G=12, fade=(2, 5))


def seki_sasaru():
    """勢いが余って、欄干に刺さる。引いても、しばらく抜けない"""
    SA = P((5.0, 16.0, -12.0), (-.08, .06, -.995))
    return ugoki('seki_sasaru', 64, [(0, SEKI, B(-16, -44, 0, 8.6, 3.4)), (3, SA, B(-6, -30, 0, 8.0, 6.4), 'out_expo'), (10, SA, B(-10, -10, 0, 7.4, 1.0)), (18, SA, B(-14, 6, -4, 8.0, -1.6)), (24, SA, B(-6, -12, 0, 7.0, 2.6)), (34, SA, B(-14, 8, -4, 8.2, -2.0)), (40, SA, B(-6, -10, 0, 7.0, 2.2)), (50, P((7.6, 19.0, -5.0), (-.06, .30, -.95)), B(-30, 20, -6, 4.0, -3.0), 'out_back'), (64, YARI, B(-24, -10, 2, 4.6, .6))], feet=[(0, FUMI), (52, OOKII), (64, ASHI)], ev=(S(2, 'sasaru'), HOKORI(3), S(16, 'ita_naru'), S(32, 'ita_naru'), S(48, 'sasaru')), G=12, fade=(1, 7))


def hashinari():
    """橋鳴りの構え。金砕棒の先を橋に落とし、両手で頭上へ差し上げる"""
    OKU, AGE = P((3.0, 13.0, -10.0), (-.04, -.70, -.71)), P((2.6, 33.0, -3.0), (.04, .995, .06))
    return ugoki('hashinari', 48, [(0, KATSU, B(-18, -8, 3, 4.4, .2)), (10, OKU, B(0, -28, 0, 7.6, 1.6), 'in_quad'), (18, OKU, B(0, -26, 0, 7.2, 1.4)), (30, AGE, B(0, 18, 0, 0, -1.0), 'inout_cubic'), (48, AGE, B(0, 16, 0, 1.0, -1.0))], feet=[(0, ASHI), (10, HIROI)], look=[(10, (-10, 0, 0)), (30, (14, 0, 0))], ev=(S(10, 'dosu'), HOKORI(10), S(20, 'iki'), S(28, 'oi_naru')), G=9)


def nari_tobu():
    """跳んで、橋を叩く（21）"""
    KU = dict(footw_r=(0,), footw_l=(0,), leg_r=(60, 0, 14), shin_r=(-90, 0, 0), leg_l=(40, 0, -16), shin_l=(-90, 0, 0))
    OTO = P((2.2, 7.8, -11.6), (-.04, -.62, -.78))
    return ugoki('nari_tobu', 42, [(0, KATSU, B(0, -36, 0, 10.6, .6)), (3, UU, B(0, 10, 0, -.6, -.6), 'out_expo'), (14, P((3.0, 33.0, 2.0), (.04, .40, .91)), B(0, 36, 0, 0, -2.6)), (21, OTO, B(0, -52, 0, 11.6, 4.4), 'in_quad'), (24, OTO, B(0, -56, 0, 12.0, 4.4), 'out_quad'), (34, OTO, B(0, -46, 0, 10.6, 3.6)), (42, KATSU, B(0, -30, 0, 9.0, 1.0))], feet=[(0, HIROI)], legs=[(0, dict(footw_r=(1,), footw_l=(1,))), (3, KU), (17, KU), (20, dict(footw_r=(1,), footw_l=(1,)))], off=[(0, 1)], look=[(14, (-20, 0, 0)), (22, (-10, 0, 0))],
                  ev=(S(1, 'fumikiri'), S(17, 'furu_omo'), HOKORI(21), HOKORI(21, 'l')), G=9, fade=(2, 5))


def tsukiotoshi():
    """月落とし。欄干の柱の上で、月へ向けて弓を引く。放つのは 64。月が消えた後、ゆっくり弓を下ろして、相手を見る"""
    TEN_, TB = P((5.4, 27.6, -9.6), (.05, .78, .62)), B(-60, 30, 0, 4.6, -.6)
    return ugoki('tsukiotoshi', 112, [(0, YU0, B(-10, -20, 0, 6.0, 0)), (16, YU0, B(-30, -4, 0, 4.0, 0)), (28, TEN_, B(-54, 22, 0, 4.2, -.4), 'inout_cubic'), (46, TEN_, TB), (63.6, TEN_, B(-64, 33, 0, 5.0, -.8)), (64.6, P((5.8, 28.4, -10.0), (.05, .66, .75)), B(-70, 32, 0, 4.6, -.6), 'out_expo'), (84, TEN_, B(-60, 28, 0, 4.2, -.6)), (100, YU0, B(-46, -4, 0, 4.4, 0)), (112, YU0, B(-46, -6, 0, 4.6, 0))], base=OOKII, G=6,
                  free=[(0, TARE), (22, TARE), (30, dict(arm_l=(110, 0, 34), forearm_l=(40, 0, 0))), (34, dict(arm_l=(110, 0, 34), forearm_l=(40, 0, 0))), (48, dict(arm_l=(120, 0, -56), forearm_l=(122, 0, 0))), (63.6, dict(arm_l=(122, 0, -60), forearm_l=(126, 0, 0))), (64.8, dict(arm_l=(110, 0, -104), forearm_l=(24, 0, 0))), (84, dict(arm_l=(100, 0, -100), forearm_l=(24, 0, 0))), (100, TARE)],
                  look=[(0, (0, 0, 0)), (26, (30, 20, 0)), (84, (32, 20, 0)), (98, (-10, 0, 0))], ev=(S(28, 'tsugaeru'), S(34, 'shiboru'), S(50, 'iki'), [64, 'tetsu:hanatsu'], S(64, 'hanatsu')), fade=(3, 6))


def tobioriru():
    """柱から降りる"""
    KU = dict(footw_r=(0,), footw_l=(0,), leg_r=(50, 0, 10), shin_r=(-70, 0, 0), leg_l=(30, 0, -10), shin_l=(-60, 0, 0))
    return ugoki('tobioriru', 40, [(0, YU0, B(-20, -30, 0, 9.0, .4)), (4, P((8.6, 22.0, -5.0), (.50, .80, -.30)), B(-20, 6, 0, 1.0, 0), 'out_quad'), (12, P((8.6, 20.0, -5.0), (.50, .60, -.60)), B(-20, -6, 0, 2.0, 0)), (15, P((8.4, 10.0, -5.0), (.60, .20, -.77)), B(-10, -36, 0, 10.6, 1.0), 'in_quad'), (40, YU0, B(-20, -10, 0, 4.4, 0))], base=SOROE, legs=[(0, dict(footw_r=(1,), footw_l=(1,))), (3, KU), (11, KU), (14, dict(footw_r=(1,), footw_l=(1,)))], feet=[(14, HIROI)], free=[(0, TARE), (4, HIRAKI), (14, dict(arm_l=(30, 0, -40), forearm_l=(30, 0, 0))), (40, TARE)], ev=(S(2, 'fumikiri'), FUMU(15), HOKORI(15), S(16, 'oi_naru')), G=6)


def shichinin():
    """七人懸かり。目を閉じ、片膝をついて橋に掌を置く。月の光が七つの得物へ走る。立ち上がり、両の腕を広げて仲間を迎える"""
    TSUKU, HIRA = P((5.0, 3.6, -9.4), (-.04, -.60, -.80)), P((12.6, 20.0, -4.0), (.95, .10, -.30))
    return ugoki('shichinin', 130, [(0, KOBU, B(-22, -14, 2, 5.0, .8)), (12, SAGE, B(0, 0, 0, 1.6, -.2)), (26, TSUKU, BB(10, -44, 4, 9.6, 1.6)), (60, TSUKU, BB(10, -46, 4, 9.8, 1.6)), (78, SAGE, B(0, 4, 0, 1.0, -.4), 'inout_cubic'), (92, HIRA, B(0, 20, 0, 1.6, -.8), 'out_quad'), (118, HIRA, B(0, 22, 0, 1.8, -.8)), (130, KOBU, B(-22, -14, 2, 5.0, .8))], feet=[(0, ASHI), (22, KATAHIZA), (62, KATAHIZA), (76, HIROI)],
                  free=[(0, KEN_L), (12, TARE), (26, dict(arm_l=(44, 0, -10), forearm_l=(60, 0, 0))), (60, dict(arm_l=(44, 0, -10), forearm_l=(60, 0, 0))), (78, TARE), (92, dict(arm_l=(14, 0, -92), forearm_l=(14, 0, 0))), (118, dict(arm_l=(14, 0, -94), forearm_l=(14, 0, 0))), (130, KEN_L)], look=[(12, (-10, 0, 0)), (26, (-30, 0, 0)), (60, (-28, 0, 0)), (78, (4, 0, 0)), (94, (26, 0, 0)), (118, (26, 0, 0)), (130, (0, 0, 0))],
                  ev=(S(14, 'iki'), S(25, 'te'), HOKORI(26), FUMU(74), S(92, 'iki')))


def shi_tobu():
    """次の一打へ、低く跳ぶ"""
    KU = dict(footw_r=(0,), footw_l=(0,), leg_r=(70, 0, 10), shin_r=(-80, 0, 0), leg_l=(10, 0, -10), shin_l=(-70, 0, 0))
    return ugoki('shi_tobu', 14, [(0, KOBU, B(-22, -30, 2, 7.0, 1.0)), (4, P((9.0, 20.0, -4.0), (.60, .30, -.74)), B(-30, -24, 0, 3.0, 1.6)), (9, OI, B(-40, 4, -4, 4.0, 0)), (14, OI, B(-44, 8, -4, 4.0, -.6))], legs=[(0, dict(footw_r=(1,), footw_l=(1,))), (2, KU), (7, KU), (9, dict(footw_r=(1,), footw_l=(1,)))], feet=[(8, OOKII)], free=[(0, KEN_L), (4, HIRAKI), (10, TARE)], ev=(S(1, 'fumikiri'), FUMU(9), HOKORI(9)), fade=(2, 3))


def _shi(name, W, H, F, bw, bh, bf, G=9.0, snd='furu_omo', **q):
    """影と二人で打つ。当たりは 18"""
    return k('shi_' + name, 18, 36, (W, bw), (H, bh), (F, bf), E_T, run=q.pop('run', 3.2), follow=q.pop('follow', 2.0), G=G, fade=(3, 4), ev=[S(15, snd), FUMU(18), HOKORI(18)], **q)


def shi_naginata_ue():
    return _shi('naginata_ue', P((9.8, 24.4, 1.0), (.90, .26, .34)), P((3.0, 24.0, -11.6), (-.04, .10, -.99)), P((-4.4, 24.6, -5.0), (-.92, .20, .34)), B(-86, -4, -6, 5.6, 0), B(6, -14, 2, 6.4, 2.6), B(74, -8, 8, 5.6, 2.2), G=8)


def shi_naginata_shita():
    return _shi('naginata_shita', P((9.4, 11.0, 1.0), (.84, -.40, .36)), P((3.0, 9.4, -11.6), (-.06, -.32, -.95)), P((-5.6, 9.8, -5.0), (-.94, -.24, .24)), B(-84, -24, -8, 10.6, 0), B(6, -34, 2, 11.2, 2.6), B(74, -30, 8, 10.6, 2.2), G=8)


def shi_masakari():
    return _shi('masakari', P((3.6, 31.4, 1.4), (.06, .36, .93)), P((2.2, 8.6, -12.4), (-.04, -.62, -.78)), P((2.2, 7.6, -12.2), (-.04, -.66, -.75)), B(-6, 34, 0, -.8, -3.0), B(4, -48, 0, 10.4, 5.4), B(4, -52, 0, 10.8, 5.4), G=10, follow=1.2, over=.02, hold=4)


def shi_yari():
    return _shi('yari', P((10.2, 16.8, 6.4), (-.05, .02, -.998)), P((3.0, 19.0, -15.8), (-.08, .04, -.996)), P((3.4, 18.6, -14.0), (-.08, .03, -.996)), B(-66, 0, 0, 7.0, -3.0), B(32, -16, 0, 6.8, 5.8), B(28, -16, 0, 6.8, 5.2), G=11, snd='tsuki', run=1.8, follow=1.2, over=.02)


def shi_kusari():
    return _shi('kusari', KAMAK, KAMAK, KAMAK, B(50, 12, 4, 5.0, -2.4), B(-36, -22, 0, 7.4, 4.6), B(-40, -20, 0, 7.0, 4.2), G=6, snd='kusari_nageru', off=[(0, 0)], free=[(0, MAWASU), (5, dict(arm_l=(168, 0, 10), forearm_l=(30, 0, 0))), (10, dict(arm_l=(150, 0, -50), forearm_l=(40, 0, 0))), (14.5, dict(arm_l=(176, 0, -16), forearm_l=(70, 0, 0))), (18, dict(arm_l=(88, 0, 4), forearm_l=(0, 0, 0))), (26, dict(arm_l=(80, 0, 4), forearm_l=(8, 0, 0))), (36, KEN_L)])


def shi_sasumata():
    """押して走りながら。前傾のまま"""
    return ugoki('shi_sasumata', 36, [(0, UU, B(-30, 12, -4, 4.0, -1.0)), (7, SEKI, B(-20, -40, 0, 9.6, 3.0), 'inout_cubic'), (24, SEKI, B(-16, -44, 0, 9.0, 3.6)), (36, YARI, B(-24, -10, 2, 4.6, .6))], feet=[(0, OOKII), (6, FUMI_L), (11, FUMI), (16, FUMI_L), (21, FUMI), (30, OOKII)], look=[(7, (22, 0, 0)), (28, (0, 0, 0))], ev=(FUMU(6, 'l'), FUMU(11), HOKORI(11), FUMU(16, 'l'), HOKORI(16, 'l'), FUMU(21), HOKORI(21)), G=12, fade=(3, 4))


def shi_kanabou():
    return _shi('kanabou', P((3.4, 31.0, 2.0), (.06, .30, .95)), P((2.2, 8.6, -12.0), (-.04, -.58, -.81)), P((2.2, 7.6, -11.8), (-.04, -.62, -.78)), B(-4, 34, 0, -.6, -2.8), B(2, -48, 0, 11.0, 4.8), B(2, -52, 0, 11.6, 4.8), G=9, follow=1.2, over=.02, hold=4, feet=(HIROI, HIROI))


def shi_yumi():
    """短く引いて、放つ（18）"""
    return ugoki('shi_yumi', 36, [(0, OI, B(-40, 8, -4, 4.0, -.6)), (5, YU, B(-50, 0, 0, 5.0, 0)), (10, YU, HB), (17.6, YU, B(-68, 4, 0, 6.0, -.2)), (18.4, P((6.4, 22.6, -13.6), (.05, .97, -.24)), B(-74, 4, 0, 5.6, .2), 'out_expo'), (36, KOBU, B(-22, -14, 2, 5.0, .8))], base=OOKII, G=6, free=[(0, TARE), (5, TSUGAE), (12, HIKI), (17.6, HIKI), (18.6, HANASU), (26, HANASU), (36, KEN_L)], ev=(S(5, 'tsugaeru'), S(7, 'shiboru'), [18, 'tetsu:hanatsu']), fade=(3, 4))


def sengan():
    """千貫。右の拳を腰に引き、ゆっくり、ゆっくり息を吸う。橋がきしみ、月が震える。当たりは 68"""
    HIKU = P((9.0, 13.6, 4.4), (-.06, .10, -.99))
    return ugoki('sengan', 114, [(0, KOBU, B(-22, -14, 2, 5.0, .8)), (12, P((3.0, 20.0, -10.0), (-.40, .60, -.70)), B(0, 4, 0, 2.0, 0)), (26, HIKU, B(-60, -4, -4, 8.0, -1.8), 'inout_cubic'), (60, HIKU, B(-76, 0, -6, 9.8, -3.0)), (64.6, HIKU, B(-80, 2, -6, 10.0, -3.2)), (68, P((1.0, 20.4, -16.4), (-.06, .06, -.996)), B(40, -20, 2, 8.4, 7.0), 'in_quad'), (72, P((.6, 20.4, -16.6), (-.06, .08, -.995)), B(44, -20, 2, 8.6, 7.4), 'out_quad'), (92, P((.8, 20.0, -16.0), (-.06, .06, -.996)), B(42, -18, 2, 8.2, 6.8)), (114, KOBU, B(-22, -14, 2, 5.0, .8))],
                  feet=[(0, ASHI), (22, OOKII), (62, OOKII), (67.6, FUMI), (94, FUMI), (110, ASHI)], free=[(0, KEN_L), (12, dict(arm_l=(74, 0, 34), forearm_l=(60, 0, 0), hand_l=(-30, 0, 0))), (26, dict(arm_l=(92, 0, 6), forearm_l=(6, 0, 0), hand_l=(-60, 0, 0))), (64, dict(arm_l=(92, 0, 6), forearm_l=(4, 0, 0), hand_l=(-60, 0, 0))), (68, dict(arm_l=(-6, 0, -20), forearm_l=(116, 0, 0), hand_l=(0, 0, 0))), (94, dict(arm_l=(0, 0, -20), forearm_l=(110, 0, 0))), (114, KEN_L)],
                  ev=(S(12, 'kobushi'), S(24, 'iki_fukai'), FUMU(25), HOKORI(25), S(40, 'ita_naru'), S(54, 'ita_naru'), S(66, 'kobushi_furu'), FUMU(68), HOKORI(68)))


def keta():
    """橋桁。橋に両手を突っ込み、大木を引き抜いて担ぐ（〜58）。真っ向に落とし（82）、一回し（116〜130）、頭の上から転がし投げる（152）"""
    HORU, NUKU, KATU = P((4.0, 4.0, -9.6), (.0, -.50, -.87)), P((4.6, 16.0, -9.0), (.0, .60, -.80)), P((5.4, 23.4, -6.0), (.02, .80, -.60))
    UE, UTSU = P((3.4, 31.0, -1.0), (.02, .92, .39)), P((2.6, 12.0, -12.6), (-.02, -.02, -1.0))
    WA = lambda a, y=12.4: P((3.0 + 1.4 * math.sin(a), y, -9.6), (.0, -.04, -.999))
    return ugoki('keta', 190, [(0, KOBU, B(-22, -14, 2, 5.0, .8)), (10, HORU, B(0, -50, 0, 11.4, 1.6), 'in_quad'), (22, HORU, B(0, -44, 0, 10.6, .6)), (30, HORU, B(0, -46, 0, 11.0, .6)), (42, NUKU, B(0, 6, 0, 5.4, -2.6), 'out_cubic'), (54, KATU, B(0, 14, 0, 2.0, -1.6)), (66, KATU, B(-4, 12, 0, 2.6, -1.4)), (76, UE, B(0, 30, 0, .4, -3.0)), (82, UTSU, B(0, -46, 0, 10.6, 4.4), 'in_quad'), (92, UTSU, B(0, -44, 0, 10.4, 4.0)),
                               (104, WA(0), B(0, -26, 0, 8.6, .6)), (114, WA(0), B(0, -24, 0, 8.6, 0)), (131, WA(0), B(0, -22, 0, 8.4, 0)), (140, P((3.4, 31.0, -3.0), (.02, .50, -.86)), B(0, 26, 0, 1.4, -2.6), 'inout_cubic'), (146, P((3.4, 32.0, 1.0), (.02, .70, -.70)), B(0, 32, 0, 1.0, -3.2)), (152, P((2.6, 17.0, -14.0), (-.02, -.30, -.95)), B(0, -34, 0, 7.6, 5.2), 'in_quad'), (158, SAGE, B(0, -30, 0, 7.0, 4.0)), (190, KOBU, B(-22, -14, 2, 5.0, .8))],
                  feet=[(0, ASHI), (9, HIROI), (74, HIROI), (82, OOKII), (100, HIROI), (150, HIROI), (153, FUMI), (176, ASHI)], off=[(0, 0), (8, 1), (152, 1), (156, 0)], free=[(0, KEN_L), (160, TARE), (188, KEN_L)], turns=dict(spin=[(0, 0), (100, 0), (115, 0), (131, -360 * 1.0, 'linear')]),
                  look=[(10, (-20, 0, 0)), (42, (10, 0, 0)), (82, (-6, 0, 0)), (140, (10, 0, 0)), (152, (0, 0, 0))], ev=(S(10, 'te'), HOKORI(10), S(20, 'ita_naru'), S(30, 'keta_nuku'), S(54, 'oi_naru'), S(78, 'furu_omo'), HOKORI(82), HOKORI(82, 'l'), S(112, 'iki'), S(118, 'furu_keta'), S(149, 'furu_omo'), HOKORI(152)), G=11)


# ================================================================ 最後と別れ
def hirogeru():
    """橋の真ん中に、腕を広げて立つ。通せんぼの形のまま、もう何も持っていない"""
    HI = P((15.4, 20.6, -1.2), (.98, .04, -.16))
    OPEN = dict(arm_l=(10, 0, -90), forearm_l=(8, 0, 0), hand_l=(0, 0, 0))
    c = ugoki('hirogeru', 160, [(0, SAGE, B(0, -20, 0, 4.0, 0)), (22, HI, B(0, 4, 0, 1.6, -.2), 'inout_cubic'), (91, HI, B(0, 6, 0, 1.4, -.2)), (160, HI, B(0, 4, 0, 1.6, -.2))], loop='hold', feet=[(0, OOKII), (18, HIROI)], free=[(0, TARE), (22, OPEN), (160, OPEN)], look=[(0, (-14, 0, 0)), (22, (0, 0, 0))], ev=(FUMU(12), HOKORI(12), S(20, 'iki')), fade=(6, 8))
    return c


def wakare():
    """別れ。渡っていった者を振り向き、腕を下ろし、長い息をつく。橋に座って、下ろした笈をひと撫で。七人が先に渡るのを見送って、立ち上がる"""
    HI, NADE = P((13.2, 19.0, -2.6), (.97, .0, -.24)), P((9.6, 13.0, -5.0), (.80, .10, -.59))
    ZA = dict(arm_l=(36, 0, -16), forearm_l=(44, 0, 0))
    c = ugoki('wakare', 240, [(0, HI, BB(0, 4, 0, 1.6, -.2)), (16, HI, BB(0, -2, 0, 2.0, -.2)), (32, SAGE, BB(0, -16, 0, 2.8, -.2)), (62, SAGE, BB(0, -10, 0, 2.4, -.2)), (80, HIZA_R, BB(0, -20, 0, 10.8, .4)), (100, NADE, BB(-20, -12, -6, 10.6, .2)), (112, P((9.2, 11.0, -6.0), (.80, -.10, -.59)), BB(-20, -14, -6, 10.6, .2)), (124, NADE, BB(-20, -12, -6, 10.6, .2)), (140, HIZA_R, BB(0, -8, 0, 10.4, .2)), (196, HIZA_R, BB(0, -4, 0, 10.4, .2)), (206, P((7.4, 3.4, -8.6), (.06, -.60, -.80)), BB(18, -46, 6, 9.4, 1.8)), (222, SAGE, BB(0, 8, 0, .8, -.6), 'inout_cubic'), (240, SAGE, BB(0, -2, 0, 1.2, -.2))],
              loop='hold', feet=[(0, HIROI), (60, HIROI), (74, SOROE), (206, KATAHIZA), (214, KATAHIZA), (222, ASHI)], legs=[(0, dict(footw_r=(1,), footw_l=(1,))), (68, dict(footw_r=(1,), footw_l=(1,))), (80, AGURA), (198, AGURA), (206, dict(footw_r=(1,), footw_l=(1,)))],
              free=[(0, dict(arm_l=(10, 0, -90), forearm_l=(8, 0, 0))), (32, TARE), (64, TARE), (80, ZA), (198, ZA), (214, dict(arm_l=(20, 0, -40), forearm_l=(40, 0, 0))), (224, TARE)], look=[(16, (-6, 0, 0)), (34, (-26, 0, 0)), (62, (4, 0, 0)), (80, (-10, 0, 0)), (100, (-10, -34, 0)), (124, (-10, -34, 0)), (142, (6, 0, 0)), (176, (10, 20, 0)), (198, (12, 0, 0)), (208, (20, 0, 0)), (224, (0, 0, 0))],
              ev=(S(30, 'iki_fukai'), S(79, 'suwaru'), HOKORI(80), S(110, 'naderu'), S(206, 'te'), FUMU(214), FUMU(221, 'l')), fade=(5, 8))
    return c




# ================================================================ 人が「七つ道具」の弓を引く
NFP = ((6.4, -3.4, -15.0), (.10, .985, -.14), (15, -17, -3))
NYU, NYU0 = P((5.6, 21.6, -11.4), (.05, .998, -.02), NFP), P((6.4, 17.0, -7.0), (.24, .90, -.36), ((9.0, -5.4, -12.6), (.30, .92, -.24), (15, -17, -3)))
NB = B(-58, 2, 0, 5.0, .2)
WL = dict(foot_r=(4.6, 0, 3.8, 0, 58), foot_l=(-3.8, 0, -4.8, 0, 16))
HIKU_E = [(0, (-.6, -4.6, -8.0), (-10, 40, 60), 66), (30, (-.6, -4.6, -8.0), (-10, 40, 60), 66)]


def nanatsu_tame_hold():
    """強弓を引いて、待つ。弦が、だんだん低く唸る"""
    c = pose_loop('nanatsu_tame_hold', 30, (NYU, NB), feet=WL, off=0, free=HIKI, look=(0, 0, 0), sway=.35, grip=6, fade=(6, 1), eye_l=HIKU_E)
    c.ev(S(0, 'shiboru_ko'))
    return c


def nanatsu_tame():
    """放つ（4）。弓が前へ返り、引き手は真後ろまで抜ける"""
    F2 = ((6.4, -3.2, -16.6), (.10, .90, -.42), (15, -17, -3))
    c = ugoki('nanatsu_tame', 36, [(0, NYU, NB), (3.4, NYU, B(-60, 4, 0, 5.4, 0)), (4.4, P((5.8, 22.0, -12.4), (.05, .97, -.24), F2), B(-68, 4, 0, 5.0, .6), 'out_expo'), (12, NYU, B(-60, 2, 0, 4.6, .2)), (36, NYU0, B(-24, -6, 0, 3.0, 0))], base=WL, G=6, free=[(0, HIKI), (3.4, HIKI), (4.6, HANASU), (14, HANASU), (32, TARE)], ev=([4, 'hit'],), fade=(1, 6), pre='')
    c.view('l', [(0, (-.6, -4.6, -8.0), (-10, 40, 60), 66), (3.4, (-.4, -4.6, -7.4), (-10, 40, 60), 66), (5, (-9.0, -5.0, -8.0), (-14, -20, 20), 50, 'out_expo'), (16, (-10.4, -9.4, -9.5), (-13, -18, -3), 40, 'inout_sine'), (36, (-9.4, -16.4, -10.5), (-13, -18, -3), 40, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [4, .4, 0, 0, 'in_quad'], [5, -2.2, .6, 0, 'out_quad'], [14, 0, 0, 0, 'inout_sine'], [36, 0, 0, 0]])
    return c


HITO = [nanatsu_tame_hold, nanatsu_tame]
ALL = [tatsu, kamae, kamae_omo, kamae_kusari, kamae_te, kamae_yumi, aruku, suwaru, okiru, rei, nuku, oreru, tateru, orosu, kuzure, nukenu, unazuku, nagi_yoko, nagi_kaesu, nagi_ashi, nagi_tate, nagi_ishi, ono_yoko, ono_otosu, ono_kachi, yari_tsuki, yari_harai, yari_ashi,
       kusari_mawasu, kusari_nage, kusari_kama, sasu_osu, sasu_harai, sasu_ashi, bou_yoko, bou_otosu, bou_tsuki, te_migi, te_hidari, te_age, te_tataku, te_tsukamu, te_ashi, yumi_hiku, yumi_hanatsu, ishizuki, nage, nageuchi, tobikomi, gachirin, gachi_ue, gachi_shita, hashiwari, hashiwari_mata,
       hoshinui, nui_a, nui_b, nui_tome, jagarami, ja_nage, sekidome, seki_kamae, seki_hashiru, seki_tomaru, seki_sasaru, hashinari, nari_tobu, tsukiotoshi, tobioriru, shichinin, shi_tobu, shi_naginata_ue, shi_naginata_shita, shi_masakari, shi_yari, shi_kusari, shi_sasumata, shi_kanabou, shi_yumi, sengan, keta, hirogeru, wakare]


def clips():
    return {**{'tetsu_' + f.__name__: f() for f in ALL}, **{f.__name__: f() for f in HITO}}
