"""鐘の大鐘坊（七忍夜叉・巨門）の動き。山が動くように、足から上へ遅れて力が伝わる。打つたびに体ごと持っていかれ、笑って踏みとどまる。
槌「百八」は両手。鐘を扱う時は槌を背へ回す（イベント dai:kara で手が空き、dai:tsuchi で槌を握る）。"""
import math

from ..anim import Clip
from ..ken import A, B, FEET, KNEES, cut, lift, pose_loop

FP = ((8.0, -5.4, -12.6), (.52, .78, .34), (15, -17, -3))
P = lambda hand, d: (hand, d, *FP)
ASHI = dict(foot_r=(5.0, 0, -2.6, 0, 22), foot_l=(-5.2, 0, 2.6, 0, 30))                 # 山の足: 広く、低く
ASHI2 = dict(foot_r=(5.4, 0, -7.4, 0, 14), foot_l=(-5.4, 0, 5.4, -30, 32))
ASHI3 = dict(foot_l=(-5.4, 0, -7.0, 0, 14), foot_r=(5.4, 0, 5.4, -30, 32))
HIRA = dict(foot_r=(4.8, 0, 0, 0, 20), foot_l=(-4.8, 0, 0, 0, 20), knee_r=(10,), knee_l=(10,))
KN = dict(knee_r=(16,), knee_l=(16,))

KATA = P((8.6, 20.6, -5.0), (.58, .74, .34))                                           # 右肩へ担ぐ
SAGE = P((6.8, 13.6, -8.6), (.70, -.22, -.68))                                         # 右前へ低く
RUU = P((7.2, 25.4, .6), (.44, .72, .54))
UPP = P((2.6, 28.8, -.6), (.10, .74, .66))
RR = P((9.2, 15.4, 1.0), (.94, .02, .34))
LL = P((-5.2, 16.0, -5.0), (-.92, .02, .38))
LUU = P((-3.6, 24.6, -3.2), (-.62, .70, .36))
CC = P((2.4, 15.6, -12.4), (-.04, -.06, -1))
CDD = P((1.8, 12.4, -12.4), (-.02, -.30, -.95))
GNN = P((1.2, 9.4, -11.6), (-.02, -.52, -.85))
LOW = P((8.6, 10.6, 1.4), (.72, -.52, .46))
SB = B(-14, -10, 4, 4.4, .4)
KAMAE = (SAGE, SB)
LF = dict(arm_l=(14, 0, -22), forearm_l=(40, 0, 0))


def k(name, h, L, W, H, F, feet=(ASHI, ASHI2), E=KAMAE, **q):
    q.setdefault('run', 2.6)
    q.setdefault('follow', 2.0)
    q.setdefault('settle', 5.0)
    q.setdefault('over', .10)
    q.setdefault('osc', 1.1)
    q.setdefault('fade', (3, 5))
    return cut(name, h, L, W, H, F, E, feet, grip=7.0, **q)


def dai_tatsu():
    """立ち姿。槌を肩に、左手は腹。大きな腹が息でふくらみ、時々足の裏で地面を確かめる"""
    c = pose_loop('dai_tatsu', 112, (KATA, B(-8, 3, 0, 1.6, 0)), feet=dict(ASHI), off=0, free=dict(arm_l=(26, 0, -10), forearm_l=(86, 0, 34)), look=(2, 0, 3), sway=1.5, fade=(8, 8))
    c.set(0, **KN)
    c.set(60, 'inout_sine', foot_r=(5.0, 0, -2.6, 0, 22))
    c.set(65, 'out_quad', foot_r=(5.0, .2, -2.9, 16, 22))
    c.set(69, 'in_quad', foot_r=(5.0, 0, -2.6, 0, 22))
    c.set(74, 'out_quad', foot_r=(5.0, .2, -2.9, 14, 22))
    c.set(78, 'in_quad', foot_r=(5.0, 0, -2.6, 0, 22))
    return c


def dai_kamae():
    """構え。腰を割り、槌の頭を右前の地すれすれに遊ばせる"""
    return pose_loop('dai_kamae', 84, KAMAE, feet=dict(ASHI), off=1, look=(0, 0, 0), sway=1.3, grip=7.0, fade=(6, 6))


def dai_aruku():
    """歩み。一歩ごとに体が左右へ傾き、足の裏が地面を叩く。二歩で 28 tick"""
    c = Clip('player/dai_aruku', 28, loop='loop', fade=(6, 6), speed=1.0)
    c.set(0, arm_r=(34, 0, 24), forearm_r=(96, 0, 0), arm_l=(4, 0, -20), forearm_l=(26, 0, 0), look=(0, 0, 0), **KN)
    for i in range(5):
        a, z = math.sin(i * math.pi / 2), math.cos(i * math.pi / 2)
        c.set(7 * i, 'inout_sine', hips=A(-3, 9 * z, 5 * a), torso=A(-3, -3 * z, -3 * a), chest=A(-3, -7 * z, -3 * a), hips_pos=A(1.4 * a, -2.6 - .9 * abs(z), 0), arm_l=(4 + 20 * z, 0, -20 - 4 * abs(a)))
    n = 14
    for i in range(n + 1):
        t = 28 * i / n
        for s, ph in (('r', 0), ('l', .5)):
            u = (i / n + ph) % 1
            if u < .60:
                zz, y, r = -7.6 + 15.2 * u / .60, 0, 0
            else:
                w = (u - .60) / .40
                zz, y, r = 7.6 - 15.2 * (w * w * (3 - 2 * w)), 3.2 * math.sin(math.pi * w), -26 * math.sin(math.pi * w) * (1 - w)
            sd = 1 if s == 'r' else -1
            c.set(t, 'linear', **{'foot_' + s: (sd * 4.4, y, zz, r, 16)})
    c.ev([0, 'sound:yasha.dai.ashi@foot_r'], [0, 'fx:core/step_dust@foot_r'], [14, 'sound:yasha.dai.ashi@foot_l'], [14, 'fx:core/step_dust@foot_l'])
    return c


def dai_rei():
    """礼。槌を背へ回し、大きな掌を顔の前に立て、腹から深く折る。上げた顔は、もう笑っている"""
    c = Clip('player/dai_rei', 92, fade=(6, 8))
    c.set(0, arm_r=(34, 0, 24), forearm_r=(96, 0, 0), arm_l=(20, 0, -14), forearm_l=(60, 0, 0), look=(0, 0, 0), **HIRA, **B(0, 0, 0, 1.6, 0))
    c.set(12, 'inout_sine', arm_r=(66, 0, -34), forearm_r=(98, 0, 0), arm_l=(66, 0, 34), forearm_l=(98, 0, 0), look=(4, 0, 0), **B(0, 4, 0, 1.0, 0))
    c.set(20, 'out_expo', arm_r=(74, 0, -30), forearm_r=(94, 0, 0), arm_l=(74, 0, 30), forearm_l=(94, 0, 0), **B(0, 5, 0, 1.0, 0))
    c.set(36, 'inout_sine', arm_r=(70, 0, -30), forearm_r=(96, 0, 0), arm_l=(70, 0, 30), forearm_l=(96, 0, 0), look=(-34, 0, 0), **B(0, -52, 0, 3.4, -2.4))
    c.set(54, 'inout_sine', arm_r=(70, 0, -30), forearm_r=(96, 0, 0), arm_l=(70, 0, 30), forearm_l=(96, 0, 0), look=(-38, 0, 0), **B(0, -55, 0, 3.6, -2.4))
    c.set(70, 'out_back', arm_r=(30, 0, 30), forearm_r=(70, 0, 0), arm_l=(30, 0, -30), forearm_l=(70, 0, 0), look=(16, 0, 0), **B(0, 12, 0, 1.2, 0))
    c.set(92, 'inout_sine', arm_r=(34, 0, 24), forearm_r=(96, 0, 0), arm_l=(20, 0, -14), forearm_l=(60, 0, 0), look=(4, 0, 0), **B(0, 2, 0, 1.6, 0))
    c.ev([1, 'dai:kara'], [19, 'sound:yasha.dai.kashiwa'], [88, 'dai:tsuchi'])
    return c


def dai_warau():
    """腹を抱えて笑う。鐘より大きな声のつもりでいる"""
    c = Clip('player/dai_warau', 60, fade=(5, 8))
    a = dict(arm_r=(40, 0, 34), forearm_r=(100, 0, -20), arm_l=(40, 0, -34), forearm_l=(100, 0, 20))
    c.set(0, look=(0, 0, 0), **a, **HIRA, **B(0, 0, 0, 1.6, 0))
    c.set(8, 'inout_sine', look=(-16, 0, 0), **B(0, -16, 0, 3.0, 0))
    c.set(15, 'out_back', look=(30, 0, 5), **B(0, 20, 0, 1.0, -.8))
    for i in range(9):
        c.set(18 + 4 * i, 'inout_sine', look=(30 + 5 * (i % 2), 0, 5 - 10 * (i % 2)), **B(0, 20 - 5 * (i % 2), 0, 1.0 + .9 * (i % 2), -.8))
    c.set(60, 'inout_sine', look=(2, 0, 0), arm_r=(34, 0, 24), forearm_r=(96, 0, 0), arm_l=(20, 0, -14), forearm_l=(60, 0, 0), **B(0, 0, 0, 1.6, 0))
    c.ev([1, 'dai:kara'], [14, 'sound:yasha.dai.warau'], [56, 'dai:tsuchi'])
    return c


# ---------------------------------------------------------------- 打ち。どれも拍の頭で当たる
def dai_oroshi():
    """頭の後ろまで担ぎ上げ、体ごと落とす。当たった後、槌は地に埋まってしばらく抜けない"""
    return k('dai_oroshi', 13, 40, (UPP, B(-10, 22, 0, -1.0, -1.4)), (CDD, B(6, -34, 0, 7.4, 5.0)), (GNN, B(4, -52, 0, 9.4, 5.8)), run=2.8, follow=1.2, over=.02, hold=9, osc=.5, ev=[[13, 'fx:core/land_dust@root'], [2, 'sound:yasha.dai.katsugu']])


def dai_yoko():
    """右から左へ、胴を薙ぐ。腰が先に回りきって、槌が後から来る"""
    return k('dai_yoko', 10, 30, (RR, B(-78, -4, -6, 6.0, .6)), (CC, B(10, -14, 2, 6.0, 3.0)), (LL, B(82, -8, 10, 5.0, 3.0)), (ASHI, ASHI2), run=2.8, ev=[[9, 'fx:core/step_dust@root']])


def dai_ura():
    """薙いだ重さを腹で受け止め、そのまま逆から返す"""
    return k('dai_ura', 9, 30, (LL, B(84, -6, 8, 6.0, 2.0)), (CC, B(8, -14, -2, 6.2, 3.4)), (RR, B(-76, -8, -10, 5.0, 3.0)), (ASHI2, ASHI3), prev='dai_yoko', run=2.8, ev=[[8, 'fx:core/step_dust@root']])


def dai_age():
    """地を擦って、鐘を撞き上げるように下から"""
    return k('dai_age', 11, 32, (LOW, B(-70, -26, -8, 9.4, .4)), (CC, B(6, -6, 0, 5.0, 3.6)), (LUU, B(62, 16, 12, 1.4, 3.6)), (ASHI, ASHI2), run=2.6, ev=[[6, 'fx:core/step_dust@root']])


def dai_tsuki():
    """撞木: 槌の頭を真っ直ぐ突き出す。鐘を撞くのと同じ動き"""
    w, h, f = P((6.4, 16.6, 1.8), (-.06, -.02, -1)), P((2.2, 17.4, -13.4), (-.03, 0, -1)), P((1.8, 17.4, -15.0), (-.03, 0, -1))
    return k('dai_tsuki', 10, 28, (w, B(-52, 6, 0, 5.0, -3.0)), (h, B(26, -14, 0, 5.4, 5.8)), (f, B(32, -18, 0, 5.8, 6.8)), (ASHI, ASHI2), run=1.8, follow=1.2, over=.02, hold=3, osc=.4)


def dai_fumi():
    """四股: 片足を高く上げ、地面ごと踏み抜く。足元が波打つ"""
    c = Clip('player/dai_fumi', 34, fade=(3, 6))
    a = dict(arm_r=(40, 0, 50), forearm_r=(60, 0, 0), arm_l=(40, 0, -50), forearm_l=(60, 0, 0))
    c.set(0, look=(0, 0, 0), **a, foot_r=(5.4, 0, -2, 0, 24), foot_l=(-5.4, 0, 1, 0, 24), **KN, **B(0, -8, 0, 5.0, 0))
    c.set(6, 'inout_sine', look=(4, 0, -8), foot_r=(10.4, 9.4, -3, 0, 40), arm_r=(70, 0, 76), arm_l=(20, 0, -66), **B(0, 2, 22, 2.0, 0, -3.6))
    c.set(9, 'linear', foot_r=(10.6, 10.4, -3, 0, 40), **B(0, 3, 24, 1.8, 0, -3.8))
    c.set(11, 'in_expo', look=(-8, 0, 0), foot_r=(6.4, 0, -6.6, 0, 26), arm_r=(26, 0, 44), arm_l=(26, 0, -44), **B(0, -16, 0, 8.4, 1.2))
    c.set(16, 'out_quad', foot_r=(6.4, 0, -6.6, 0, 26), **B(0, -20, 0, 9.0, 1.2))
    c.set(34, 'inout_sine', look=(0, 0, 0), foot_r=(5.0, 0, -2.6, 0, 22), foot_l=(-5.2, 0, 2.6, 0, 30), arm_r=(34, 0, 24), forearm_r=(80, 0, 0), arm_l=(20, 0, -14), forearm_l=(60, 0, 0), **B(-6, -8, 0, 4.0, .4))
    c.ev([11, 'hit'], [11, 'fx:core/land_dust@foot_r'], [11, 'sound:yasha.dai.shiko@foot_r'], [.5, 'dai:kara'], [30, 'dai:tsuchi'])
    return c


def dai_zutsuki():
    """頭突き。鐘を割った額が、そのまま降ってくる"""
    c = Clip('player/dai_zutsuki', 30, fade=(3, 6))
    c.set(0, look=(0, 0, 0), arm_r=(20, 0, 40), forearm_r=(70, 0, 0), arm_l=(20, 0, -40), forearm_l=(70, 0, 0), **ASHI, **KN, **B(0, -4, 0, 4.4, 0))
    c.set(7, 'inout_sine', look=(34, 0, 0), arm_r=(-20, 0, 60), arm_l=(-20, 0, -60), **B(0, 30, 0, 2.6, -2.4))
    c.set(9.6, 'in_expo', look=(-26, 0, 0), arm_r=(-44, 0, 40), arm_l=(-44, 0, -40), **ASHI2, **B(0, -44, 0, 6.8, 6.4))
    c.set(13, 'out_quad', look=(-20, 0, 0), **B(0, -40, 0, 6.6, 6.0))
    c.set(30, 'inout_sine', look=(0, 0, 0), arm_r=(34, 0, 24), forearm_r=(80, 0, 0), arm_l=(20, 0, -14), forearm_l=(60, 0, 0), **ASHI, **B(-6, -8, 0, 4.4, .4))
    c.ev([9.6, 'hit'], [.5, 'dai:kara'], [26, 'dai:tsuchi'])
    return lift(c) or c


# ---------------------------------------------------------------- 鐘
def dai_orosu():
    """背の鐘を、鎖を肩ごしに引いて前へ降ろす。12 tick で手を離れ、20 tick で地に座る"""
    c = Clip('player/dai_orosu', 34, fade=(3, 6))
    c.set(0, look=(0, 0, 0), arm_r=(40, 0, 10), forearm_r=(110, 0, 0), arm_l=(40, 0, -10), forearm_l=(110, 0, 0), **ASHI, **KN, **B(0, 0, 0, 3.0, 0))
    c.set(6, 'inout_sine', look=(10, 0, 0), arm_r=(150, 0, 6), forearm_r=(96, 0, 0), arm_l=(150, 0, -6), forearm_l=(96, 0, 0), **B(0, 18, 0, 5.4, -1.4))
    c.set(12, 'in_quad', look=(0, 0, 0), arm_r=(150, 0, 4), forearm_r=(24, 0, 0), arm_l=(150, 0, -4), forearm_l=(24, 0, 0), **B(0, -6, 0, 3.0, 1.0))
    c.set(18, 'out_expo', look=(-10, 0, 0), arm_r=(58, 0, 2), forearm_r=(14, 0, 0), arm_l=(58, 0, -2), forearm_l=(14, 0, 0), **ASHI2, **B(0, -36, 0, 8.0, 3.4))
    c.set(24, 'inout_sine', **B(0, -34, 0, 8.0, 3.2))
    c.set(34, 'inout_sine', look=(0, 0, 0), arm_r=(34, 0, 24), forearm_r=(80, 0, 0), arm_l=(20, 0, -14), forearm_l=(60, 0, 0), **ASHI, **B(-8, -8, 0, 4.4, .4))
    c.ev([.5, 'dai:kara'], [4, 'sound:yasha.dai.kusari'], [30, 'dai:tsuchi'])
    return c


def _tsuku(name, w, h, f, bw, bh, bf):
    return k(name, 9, 24, (w, bw), (h, bh), (f, bf), (dict(HIRA), dict(HIRA)), run=2.2, follow=1.4, over=.03, hold=1, settle=3.4, osc=.5, fade=(2, 4))


def dai_tsuku():
    """低い輪: 槌を下から当てる。音は地面を這う"""
    return _tsuku('dai_tsuku', LOW, P((3.0, 11.0, -11.6), (-.10, -.12, -1)), P((-3.4, 12.0, -9.6), (-.80, .02, -.60)), B(-66, -16, -6, 8.4, 0), B(10, -20, 0, 7.4, 2.0), B(46, -14, 6, 6.6, 2.0))


def dai_tsuku_ue():
    """高い輪: 担ぎ上げて肩の高さで横から撞く。音は胸の高さを走る"""
    return _tsuku('dai_tsuku_ue', RUU, P((3.4, 21.6, -11.4), (-.10, .10, -1)), P((-4.4, 22.0, -8.0), (-.86, .12, -.46)), B(-74, 14, -8, 1.0, -.6), B(8, -4, 0, 2.6, 2.2), B(52, -2, 8, 3.0, 2.2))


def dai_furu():
    """鎖の鐘を振り回す。両の拳は頭の上で輪を描き、体は鐘の反対へ傾いて釣り合う。一周 28 tick。t=0 で鐘は正面"""
    c = Clip('player/dai_furu', 28, loop='loop', fade=(6, 5))
    for i in range(9):
        a = math.tau * i / 8
        x, z = math.sin(a), math.cos(a)                          # 鐘のいる方。z=前 x=左
        c.set(3.5 * i, 'inout_sine', arm_r=A(148 + 12 * z, 0, 16 - 16 * x), forearm_r=(34 - 10 * z, 0, 0), arm_l=A(148 + 12 * z, 0, -16 - 16 * x), forearm_l=(34 - 10 * z, 0, 0),
              look=A(6, 24 * x, 0), hips=A(5 * z, 14 * x, -5 * x), torso=A(6 * z, 9 * x, -6 * x), chest=A(6 * z, 14 * x, -6 * x), hips_pos=A(1.6 * x, -5.0 - .6 * z, 1.8 * z))
    c.set(0, **{**HIRA, 'foot_r': (6.2, 0, .6, 0, 30), 'foot_l': (-6.2, 0, .6, 0, 30)})
    c.ev([0, 'dai:kara'])
    return c


def dai_hiku():
    """鎖を手繰る。腰を落として、綱引きのように二度"""
    c = Clip('player/dai_hiku', 34, fade=(4, 6))
    c.set(0, look=(0, 0, 0), arm_r=(80, 0, -6), forearm_r=(20, 0, 0), arm_l=(80, 0, 10), forearm_l=(10, 0, 0), **ASHI2, **KN, **B(0, -22, 0, 6.0, 2.0))
    c.set(9, 'inout_sine', arm_r=(40, 0, -4), forearm_r=(100, 0, 0), **B(24, 10, 0, 7.4, -2.0))
    c.set(15, 'inout_sine', arm_r=(84, 0, -8), forearm_r=(16, 0, 0), arm_l=(60, 0, 10), forearm_l=(60, 0, 0), **B(-10, -18, 0, 6.0, 1.4))
    c.set(25, 'inout_sine', arm_l=(34, 0, 0), forearm_l=(108, 0, 0), arm_r=(50, 0, -8), forearm_r=(70, 0, 0), **B(-26, 14, 0, 7.4, -2.6))
    c.set(34, 'inout_sine', arm_r=(34, 0, 24), forearm_r=(80, 0, 0), arm_l=(20, 0, -14), forearm_l=(60, 0, 0), **ASHI, **B(-8, -8, 0, 4.4, .4))
    c.ev([.5, 'dai:kara'], [3, 'sound:yasha.dai.kusari'], [18, 'sound:yasha.dai.kusari'], [30, 'dai:tsuchi'])
    return c


def dai_nageru():
    """鐘を天へ放る。膝を深く沈め、背伸びするほど腕を伸ばす。12 tick で離す"""
    c = Clip('player/dai_nageru', 36, fade=(3, 8))
    c.set(0, look=(0, 0, 0), arm_r=(60, 0, 10), forearm_r=(90, 0, 0), arm_l=(60, 0, -10), forearm_l=(90, 0, 0), **HIRA, **B(0, -6, 0, 4.0, 0))
    c.set(8, 'inout_sine', look=(-10, 0, 0), arm_r=(24, 0, 12), forearm_r=(30, 0, 0), arm_l=(24, 0, -12), forearm_l=(30, 0, 0), **B(0, -34, 0, 10.0, 1.0))
    c.set(12, 'in_quad', look=(38, 0, 0), arm_r=(172, 0, 10), forearm_r=(4, 0, 0), arm_l=(172, 0, -10), forearm_l=(4, 0, 0), foot_r=(4.8, 0, 0, -16, 20), foot_l=(-4.8, 0, 0, -16, 20), **B(0, 18, 0, -1.4, -.6))
    c.set(24, 'inout_sine', look=(44, 0, 0), arm_r=(160, 0, 26), forearm_r=(10, 0, 0), arm_l=(160, 0, -26), forearm_l=(10, 0, 0), foot_r=(4.8, 0, 0, 0, 20), foot_l=(-4.8, 0, 0, 0, 20), **B(0, 16, 0, 1.0, -.6))
    c.set(36, 'inout_sine', look=(0, 0, 0), arm_r=(34, 0, 24), forearm_r=(80, 0, 0), arm_l=(20, 0, -14), forearm_l=(60, 0, 0), **ASHI, **B(-8, -8, 0, 4.4, .4))
    c.ev([.5, 'dai:kara'], [2, 'sound:yasha.dai.kusari'], [32, 'dai:tsuchi'])
    return c


def dai_tobu():
    """山が跳ぶ。縮み、伸び、空で大の字になり、尻から落ちるように踏み潰す。24 tick で着地"""
    c = Clip('player/dai_tobu', 46, fade=(3, 8))
    c.set(0, look=(0, 0, 0), arm_r=(20, 0, 30), forearm_r=(60, 0, 0), arm_l=(20, 0, -30), forearm_l=(60, 0, 0), footw_r=(1,), footw_l=(1,), leg_r=(40, 0, 14), shin_r=(-70, 0, 0), leg_l=(40, 0, -14), shin_l=(-70, 0, 0), **HIRA, **B(0, -10, 0, 4.0, 0))
    c.set(7, 'inout_sine', look=(10, 0, 0), arm_r=(-50, 0, 40), arm_l=(-50, 0, -40), footw_r=(1,), footw_l=(1,), **B(0, -40, 0, 11.0, 0))
    c.set(10, 'out_expo', look=(20, 0, 0), arm_r=(160, 0, 50), forearm_r=(20, 0, 0), arm_l=(160, 0, -50), forearm_l=(20, 0, 0), footw_r=(0,), footw_l=(0,), leg_r=(-10, 0, 16), shin_r=(-30, 0, 0), leg_l=(-10, 0, -16), shin_l=(-30, 0, 0), **B(0, 16, 0, -1.0, 0))
    c.set(18, 'inout_sine', look=(-30, 0, 0), arm_r=(120, 0, 80), arm_l=(120, 0, -80), footw_r=(0,), footw_l=(0,), leg_r=(70, 0, 34), shin_r=(-80, 0, 0), leg_l=(70, 0, -34), shin_l=(-80, 0, 0), **B(0, -6, 0, 0, 0))
    c.set(23.4, 'linear', footw_r=(1,), footw_l=(1,), foot_r=(6.4, 0, -3.0, 0, 34), foot_l=(-6.4, 0, -3.0, 0, 34))
    c.set(24, 'in_quad', look=(-16, 0, 0), arm_r=(30, 0, 60), forearm_r=(30, 0, 0), arm_l=(30, 0, -60), forearm_l=(30, 0, 0), **B(0, -26, 0, 11.6, 0))
    c.set(31, 'out_quad', look=(-10, 0, 0), **B(0, -30, 0, 11.8, 0))
    c.set(46, 'inout_sine', look=(0, 0, 0), arm_r=(34, 0, 24), forearm_r=(80, 0, 0), arm_l=(20, 0, -14), forearm_l=(60, 0, 0), foot_r=(5.0, 0, -2.6, 0, 22), foot_l=(-5.2, 0, 2.6, 0, 30), **B(-8, -8, 0, 4.4, .4))
    c.ev([24, 'hit'], [.5, 'dai:kara'], [42, 'dai:tsuchi'])
    return c


KAKAE = dict(arm_r=(78, 0, 26), forearm_r=(44, 0, -44), arm_l=(78, 0, -26), forearm_l=(44, 0, 44))


def dai_kakae():
    """百八: 鐘を前に抱え、額を当てたまま息を整えている"""
    c = Clip('player/dai_kakae', 40, loop='loop', fade=(4, 3))
    for i in range(5):
        a = math.sin(i * math.pi / 2)
        c.set(10 * i, 'inout_sine', look=(-8 + 2 * a, 0, 0), **KAKAE, **HIRA, **B(0, -14 + 2 * a, 0, 6.0 - .4 * a, 0))
    c.ev([0, 'dai:kara'])
    return c


def dai_zuchi():
    """百八の一打。のけぞって、額で撞く"""
    c = Clip('player/dai_zuchi', 14, fade=(1.5, 3))
    c.set(0, look=(-8, 0, 0), **KAKAE, **HIRA, **B(0, -14, 0, 6.0, 0))
    c.set(4, 'inout_sine', look=(30, 0, 0), **B(0, 20, 0, 4.6, -1.4))
    c.set(6, 'in_expo', look=(-26, 0, 0), **B(0, -30, 0, 7.0, 1.6))
    c.set(8, 'out_quad', look=(-2, 0, 0), **B(0, -18, 0, 6.4, .4))
    c.set(14, 'inout_sine', look=(-8, 0, 0), **B(0, -14, 0, 6.0, 0))
    c.ev([6, 'hit'])
    return c


# ---------------------------------------------------------------- 崩れ・段・最後・別れ
def dai_hiraku():
    """返された鐘の音に、自分がやられる。耳を押さえてよろめき、尻餅をついて目を回す"""
    c = Clip('player/dai_hiraku', 60, fade=(.5, 8))
    c.set(0, look=(10, 0, 0), arm_r=(90, 0, 50), forearm_r=(20, 0, 0), arm_l=(90, 0, -50), forearm_l=(20, 0, 0), **ASHI, **KN, **B(0, 14, 0, 3.0, -1))
    c.set(4, 'out_expo', look=(26, 20, 10), arm_r=(130, 0, 30), forearm_r=(124, 0, -20), arm_l=(130, 0, -30), forearm_l=(124, 0, 20), foot_r=(5.4, 0, 6.0, 0, 26), foot_l=(-5.0, 0, 8.6, -10, 30), **B(-16, 26, 10, 4.0, -6.0))
    c.set(12, 'inout_sine', look=(10, -16, -10), foot_r=(6.0, 0, 2.0, 0, 34), foot_l=(-6.0, 0, 2.0, 0, 34), **B(12, -14, -12, 8.4, -3.0))
    for i in range(5):
        s = 1 if i % 2 else -1
        c.set(20 + 6 * i, 'inout_sine', look=(4, 14 * s, 12 * s), **B(6 * s, -16, 10 * s, 9.4, -2.4))
    c.set(60, 'inout_sine', look=(0, 0, 0), arm_r=(34, 0, 24), forearm_r=(80, 0, 0), arm_l=(20, 0, -14), forearm_l=(60, 0, 0), **ASHI, **B(-8, -8, 0, 4.4, .4))
    c.ev([.2, 'dai:kara'], [56, 'dai:tsuchi'])
    return c


def dai_shiko():
    """段の変わり目: 四股を二つ。左、右。地面が拍を思い出す"""
    c = Clip('player/dai_shiko', 64, fade=(5, 8))
    a = dict(arm_r=(34, 0, 44), forearm_r=(40, 0, 0), arm_l=(34, 0, -44), forearm_l=(40, 0, 0))
    c.set(0, look=(0, 0, 0), **a, foot_r=(5.8, 0, 0, 0, 28), foot_l=(-5.8, 0, 0, 0, 28), **KN, **B(0, -10, 0, 7.0, 0))
    c.set(14, 'inout_sine', look=(0, 0, 8), foot_l=(-11.0, 11.0, -1, 0, 40), **B(0, 0, -24, 1.6, 0, 4.0))
    c.set(18, 'linear', foot_l=(-11.0, 11.4, -1, 0, 40), **B(0, 0, -25, 1.6, 0, 4.0))
    c.set(20, 'in_expo', look=(-6, 0, 0), foot_l=(-6.0, 0, 0, 0, 28), **B(0, -18, 0, 9.6, 0))
    c.set(28, 'out_quad', foot_l=(-6.0, 0, 0, 0, 28), **B(0, -16, 0, 9.0, 0))
    c.set(42, 'inout_sine', look=(0, 0, -8), foot_r=(11.0, 11.0, -1, 0, 40), **B(0, 0, 24, 1.6, 0, -4.0))
    c.set(46, 'linear', foot_r=(11.0, 11.4, -1, 0, 40), **B(0, 0, 25, 1.6, 0, -4.0))
    c.set(48, 'in_expo', look=(-6, 0, 0), foot_r=(6.0, 0, 0, 0, 28), **B(0, -18, 0, 9.6, 0))
    c.set(64, 'inout_sine', look=(0, 0, 0), arm_r=(34, 0, 24), forearm_r=(80, 0, 0), arm_l=(20, 0, -14), forearm_l=(60, 0, 0), **B(0, -8, 0, 5.0, 0))
    c.ev([.5, 'dai:kara'], [20, 'fx:core/land_dust@foot_l'], [20, 'sound:yasha.dai.shiko@foot_l'], [48, 'fx:core/land_dust@foot_r'], [48, 'sound:yasha.dai.shiko@foot_r'], [60, 'dai:tsuchi'])
    return c


def dai_wari():
    """三の段へ: 大きくのけぞり、額で鐘を割る。28 tick"""
    c = Clip('player/dai_wari', 70, fade=(5, 8))
    c.set(0, look=(-8, 0, 0), **KAKAE, **HIRA, **B(0, -14, 0, 6.0, 0))
    c.set(20, 'inout_sine', look=(44, 0, 0), **B(0, 34, 0, 4.0, -2.6))
    c.set(25, 'linear', look=(46, 0, 0), **B(0, 36, 0, 4.0, -2.8))
    c.set(28, 'in_expo', look=(-34, 0, 0), **B(0, -40, 0, 8.4, 2.4))
    c.set(46, 'inout_sine', look=(-30, 0, 0), **B(0, -36, 0, 8.0, 2.2))
    c.set(58, 'inout_sine', look=(14, 0, 0), arm_r=(20, 0, 30), forearm_r=(40, 0, 0), arm_l=(20, 0, -30), forearm_l=(40, 0, 0), **B(0, 6, 0, 3.0, 0))
    c.set(70, 'inout_sine', look=(4, 0, 0), **B(0, 0, 0, 3.4, 0))
    c.ev([0, 'dai:kara'], [28, 'hit'])
    return c


# 上げた腕は、横の傾きが逆に効く。負で外へ開き、顔が袖に隠れない
SASAGE = dict(arm_r=(172, 0, -14), forearm_r=(12, 0, 0), arm_l=(172, 0, 14), forearm_l=(12, 0, 0))


def dai_sasage():
    """最後: 割れた鐘を頭上に差し上げて待つ。腕も膝も震えている"""
    c = Clip('player/dai_sasage', 32, loop='loop', fade=(12, 3))
    for i in range(9):
        s = 1 if i % 2 else -1
        c.set(4 * i, 'inout_sine', look=(8, 0, .8 * s), arm_r=A(172 + 1.0 * s, 0, -14), forearm_r=(12, 0, 0), arm_l=A(172 - 1.0 * s, 0, 14), forearm_l=(12, 0, 0), **B(.6 * s, 6, 0, 4.6 + .25 * s, 0))
    c.set(0, **HIRA)
    c.ev([0, 'dai:kara'])
    return c


def dai_saigo():
    """最後の一打。差し上げた鐘を、まるごと打ち下ろす。8 tick"""
    c = Clip('player/dai_saigo', 40, fade=(1, 8))
    c.set(0, look=(8, 0, 0), **SASAGE, **HIRA, **B(0, 6, 0, 4.6, 0))
    c.set(4, 'inout_sine', look=(16, 0, 0), arm_r=(188, 0, -12), arm_l=(188, 0, 12), **B(0, 24, 0, 2.6, -1.6))
    c.set(8, 'in_expo', look=(-10, 0, 0), arm_r=(64, 0, 8), forearm_r=(10, 0, 0), arm_l=(64, 0, -8), forearm_l=(10, 0, 0), **ASHI2, **B(0, -38, 0, 9.0, 4.4))
    c.set(22, 'linear', look=(-10, 0, 0), **B(0, -38, 0, 9.0, 4.4))
    c.set(40, 'inout_sine', look=(0, 0, 0), arm_r=(24, 0, 24), forearm_r=(40, 0, 0), arm_l=(24, 0, -24), forearm_l=(40, 0, 0), **ASHI, **B(0, -10, 0, 5.4, 0))
    c.ev([8, 'hit'])
    return c


def dai_suwaru():
    """別れ: どっかと胡坐をかき、膝を打って笑う。やがて額に手を当て、静かに頭を下げる"""
    c = Clip('player/dai_suwaru', 176, fade=(6, 8))
    AG = dict(footw_r=(0,), footw_l=(0,), leg_r=(84, 0, 46), shin_r=(-104, 0, 0), leg_l=(84, 0, -46), shin_l=(-104, 0, 0))
    c.set(0, look=(0, 0, 0), arm_r=(24, 0, 24), forearm_r=(40, 0, 0), arm_l=(24, 0, -24), forearm_l=(40, 0, 0), **AG, **HIRA, **B(0, -10, 0, 5.4, 0))
    c.set(0, footw_r=(1,), footw_l=(1,))
    c.set(8, 'inout_sine', footw_r=(1,), footw_l=(1,), look=(6, 0, 0), **B(0, -6, 0, 8.0, 0))
    c.set(16, 'in_quad', footw_r=(0,), footw_l=(0,), look=(-4, 0, 0), arm_r=(36, 0, 30), forearm_r=(40, 0, 0), arm_l=(36, 0, -30), forearm_l=(40, 0, 0), **B(0, -4, 0, 10.4, 0))
    c.set(30, 'out_back', look=(26, 0, 4), arm_r=(60, 0, 30), **B(0, 14, 0, 10.2, 0))
    for i in range(7):
        c.set(34 + 4 * i, 'inout_sine', look=(26 + 5 * (i % 2), 0, 4 - 8 * (i % 2)), arm_r=(60 if i % 2 else 30, 0, 30), **B(0, 14 - 4 * (i % 2), 0, 10.2 + .4 * (i % 2), 0))
    c.set(74, 'inout_sine', look=(0, 0, 0), arm_r=(36, 0, 30), **B(0, -2, 0, 10.4, 0))
    c.set(90, 'inout_sine', look=(-26, 0, 0), arm_r=(44, 0, -10), forearm_r=(70, 0, 0), arm_l=(44, 0, 10), forearm_l=(70, 0, 0), **B(0, -30, 0, 10.6, 0))
    c.set(120, 'inout_sine', look=(-28, 0, 0), **B(0, -32, 0, 10.6, 0))
    # 顔を上げて、耳を澄ます
    c.set(136, 'inout_sine', look=(4, 0, 0), arm_r=(36, 0, 24), forearm_r=(44, 0, 0), arm_l=(36, 0, -24), forearm_l=(44, 0, 0), **B(0, -6, 0, 10.4, 0))
    c.set(176, 'inout_sine', look=(12, 0, 5), **B(0, -2, 0, 10.3, 0))
    c.ev([.5, 'dai:kara'], [16, 'fx:core/land_dust@root'], [16, 'sound:yasha.dai.shiko'], [30, 'sound:yasha.dai.warau'])
    return c


def dai_mochiage():
    """登場: 伏せた鐘を、内から片手で押し上げる。笠のように頭の上へ掲げ、にやりと笑う"""
    c = Clip('player/dai_mochiage', 80, fade=(1, 8))
    c.set(0, look=(-20, 0, 0), arm_r=(150, 0, -8), forearm_r=(100, 0, 0), arm_l=(150, 0, 8), forearm_l=(100, 0, 0), **HIRA, **B(0, -20, 0, 10.5, 0))
    c.set(20, 'inout_sine', look=(-16, 0, 0), **B(0, -18, 0, 10.0, 0))
    c.set(30, 'out_quad', look=(-6, 0, 0), arm_r=(164, 0, -12), forearm_r=(60, 0, 0), arm_l=(164, 0, 12), forearm_l=(60, 0, 0), **B(0, -8, 0, 7.0, 0))
    c.set(46, 'inout_sine', look=(4, 0, 0), **SASAGE, **B(0, 4, 0, 2.0, 0))
    c.set(58, 'inout_sine', look=(6, 0, 6), arm_r=(174, 0, -10), forearm_r=(8, 0, 0), arm_l=(20, 0, -40), forearm_l=(90, 0, 0), **B(8, 6, -4, 1.4, 0))
    c.set(80, 'inout_sine', look=(6, 0, 6), arm_r=(174, 0, -10), forearm_r=(8, 0, 0), arm_l=(20, 0, -40), forearm_l=(90, 0, 0), **B(8, 5, -4, 1.6, 0))
    c.ev([0, 'dai:kara'])
    return c


ALL = [dai_tatsu, dai_kamae, dai_aruku, dai_rei, dai_warau, dai_oroshi, dai_yoko, dai_ura, dai_age, dai_tsuki, dai_fumi, dai_zutsuki, dai_orosu, dai_tsuku, dai_tsuku_ue, dai_furu, dai_hiku, dai_nageru, dai_tobu, dai_kakae, dai_zuchi, dai_hiraku, dai_shiko, dai_wari, dai_sasage,
       dai_saigo, dai_suwaru, dai_mochiage]


def clips():
    return {f.__name__: f() for f in ALL}
