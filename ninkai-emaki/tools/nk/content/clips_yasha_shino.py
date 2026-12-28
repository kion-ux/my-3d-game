"""鞘鳴りの篠突（七忍夜叉・貪狼）の動き。決して走らず、刃を振るうより長く立っている人。
刀は左の腰の帯に差す（wear/amayami_*）。抜く前の拳と刃は鞘の線 saya() にぴたりと重なる。
イベント shino:nuku で手の中の刃が現れ、shino:osame で鞘へ戻る。"""
import math

from ..anim import Clip
from ..ken import A, B, FEET, KNEES, Ken, cut, lift, pose_loop, st
from ..mathx import euler, norm

G, D = A(-2.6, 14.0, -8.4), A(-.27, -.13, .954)      # tools/items/yasha_models.HOLD_AMA と同じ
FP = ((-3.4, -10.4, -13.6), (-.62, -.24, .60), (7, -19, -5))
# 鯉口を押さえる左手
KOI = dict(aim_l=(.16, -.70, -.62), forearm_l=(56, 0, 0), elbow_l=(26,))
SAGE_L = dict(arm_l=(-6, 0, -9), forearm_l=(16, 0, 0))
KATAASHI = dict(foot_r=(2.4, 0, -1.4, 0, 8), foot_l=(-2.4, 0, 1.6, 0, 20))


def saya(b, pull=0.0, off=(0, 0, 0)):
    """体 b の時の、鞘に納まった柄の置き場。pull=抜き出した長さ(px)"""
    R = euler(b['hips'])
    p = A(0, 12, 0) + b['hips_pos'] + R @ (G - D * pull - A(0, 12, 0)) + A(*off)
    return st((tuple(p), tuple(R @ norm(D)), *FP))


TATSU = B(-4, 1, 0, .4, 0)                                 # 真っ直ぐ、細く
IAI = B(34, -26, 4, 6.4, 1.2)
IAI2 = B(40, -31, 5, 7.4, 1.5)
SEI_S = ((3.4, 13.6, -8.6), (-.16, .10, -.98), (5.0, -7.8, -14.2), (-.24, .52, -.82), (12.5, -18, -4))
SEI = (SEI_S, B(10, -7, 0, 2.0, .2))                       # 抜いた後: 切っ先を低く前へ置き、力まない


def shino_tatsu():
    """立ち姿。右手は垂れ、左手は鯉口。雨を聴いて、わずかに首を傾けている"""
    c = Clip('player/shino_tatsu', 120, loop='loop', fade=(8, 8))
    b = dict(TATSU, arm_r=(-2, 0, 7), forearm_r=(12, 0, 0), hand_r=(0, 0, 0), look=(-6, 5, 5), **KOI, **KATAASHI, knee_r=(3,), knee_l=(3,))
    for i in range(5):
        a = math.sin(i * math.pi / 2)
        c.set(30 * i, 'inout_sine', **{k: A(*v) + ({'chest': A(1.4 * a, 0, .5 * a), 'hips_pos': A(0, .18 * a, 0), 'arm_r': A(1.2 * a, 0, .6 * a), 'look': A(1.0 * a, 1.5 * math.cos(i * math.pi / 2), 0)}.get(k, 0)) for k, v in b.items()})
    return c


def shino_aruku():
    """歩み。裾から爪先だけが出て、上体は揺れない。二歩で 26 tick"""
    c = Clip('player/shino_aruku', 26, loop='loop', fade=(6, 6), speed=1.0)
    c.set(0, arm_r=(-3, 0, 7), forearm_r=(14, 0, 0), look=(-4, 0, 0), **KOI, knee_r=(4,), knee_l=(4,))
    for i in range(5):
        a, z = math.sin(i * math.pi / 2), math.cos(i * math.pi / 2)
        c.set(6.5 * i, 'inout_sine', hips=A(-1, 5 * z, 0), torso=A(-1.5, -2 * z, 0), chest=A(-1, -3 * z, .6 * a), hips_pos=A(.35 * a, -.9 - .22 * abs(z), 0))
    n = 13
    for i in range(n + 1):
        t = 26 * i / n
        for s, ph in (('r', 0), ('l', .5)):
            u = (i / n + ph) % 1
            if u < .60:
                z, y, r = -6.4 + 12.8 * u / .60, 0, 0
            else:
                w = (u - .60) / .40
                z, y, r = 6.4 - 12.8 * (w * w * (3 - 2 * w)), 1.5 * math.sin(math.pi * w), -20 * math.sin(math.pi * w) * (1 - w)
            sd = 1 if s == 'r' else -1
            c.set(t, 'linear', **{'foot_' + s: (sd * 1.9, y, z, r, 5)})
    c.ev([0, 'sound:yasha.shino.ashi@foot_r'], [13, 'sound:yasha.shino.ashi@foot_l'])
    return c


def shino_rei():
    """礼。柄から手を離し、深く、長く。頭を上げてから柄へ手を戻す"""
    c = Clip('player/shino_rei', 84, fade=(6, 8))
    K = dict(foot_r=(1.9, 0, 0, 0, 8), foot_l=(-1.9, 0, 0, 0, 8), knee_r=(3,), knee_l=(3,))
    c.set(0, arm_r=(-2, 0, 7), forearm_r=(12, 0, 0), look=(-6, 3, 3), **TATSU, **KOI, **K)
    c.set(12, 'inout_sine', arm_r=(4, 0, 4), forearm_r=(22, 0, 0), look=(-4, 0, 0), **B(0, 2, 0, .2, 0))
    c.set(30, 'inout_sine', arm_r=(26, 0, -4), forearm_r=(26, 0, 0), look=(-46, 0, 0), **B(0, -46, 0, .8, -1.8))
    c.set(48, 'inout_sine', arm_r=(28, 0, -4), forearm_r=(26, 0, 0), look=(-50, 0, 0), **B(0, -49, 0, .9, -1.9))
    c.set(70, 'inout_sine', arm_r=(4, 0, 5), forearm_r=(20, 0, 0), look=(-5, 0, 0), **B(0, 0, 0, .3, 0))
    c.set(84, 'inout_sine', arm_r=(-2, 0, 7), forearm_r=(12, 0, 0), look=(-6, 3, 3), **TATSU)
    return c


def shino_iai():
    """間合いの静けさ。低く沈み、柄の上で手が開いている。息だけが動く"""
    s = saya(IAI)
    c = pose_loop('shino_iai', 80, ((s[0] + A(1.0, 1.5, -.4), s[1], *s[2:]), IAI), feet='R2', off=0, free=KOI, look=(-9, 0, 0), fade=(9, 3), sway=.35)
    c.item = 'amayami'
    return c


def shino_iai_ayumi():
    """間合いごと歩く。沈んだ腰の高さは変わらず、摺り足の爪先だけが水を分ける"""
    c = shino_iai_()
    n = 13
    for i in range(n + 1):
        t = 26 * i / n
        for s, ph, x in (('r', 0, 2.6), ('l', .5, -2.8)):
            u = (i / n + ph) % 1
            if u < .62:
                z, y, r = -8.0 + 12.0 * u / .62, 0, 0
            else:
                w = (u - .62) / .38
                z, y, r = 4.0 - 12.0 * (w * w * (3 - 2 * w)), .5 * math.sin(math.pi * w), -9 * math.sin(math.pi * w) * (1 - w)
            c.set(t, 'linear', **{'foot_' + s: (x, y, z, r, 5)})
    c.ev([0, 'sound:yasha.shino.ashi@foot_r'], [13, 'sound:yasha.shino.ashi@foot_l'])
    return c


def shino_iai_():
    s = saya(IAI)
    c = pose_loop('shino_iai_ayumi', 26, ((s[0] + A(1.0, 1.5, -.4), s[1], *s[2:]), IAI), feet='R2', off=0, free=KOI, look=(-9, 0, 0), fade=(8, 3), sway=.2)
    c.item = 'amayami'
    return c


def shino_koiguchi():
    """鯉口を切る。親指が鍔を押し、手が柄を掴む。このあと tick 11 で必ず斬る"""
    c = Ken('shino_koiguchi', 14, fade=(1, 1))
    a, b = saya(IAI), saya(IAI2)
    c.blade = [(0, (a[0] + A(1.0, 1.5, -.4), *a[1:]), 'linear'), (1.6, saya(IAI, .9), 'out_expo'), (10, saya(IAI2, 1.1), 'inout_sine'), (14, saya(IAI2, 1.1), 'linear')]
    for t, q in ((0, IAI), (10, IAI2), (14, IAI2)):
        c.set(t, 'inout_sine', **q)
    c.set(0, **FEET['R2'], **KNEES, look=(-9, 0, 0), off=(0,), **KOI)
    return c.wire()


def shino_ittou():
    """一刀。沈みから伸び上がらずに、腰だけで抜く。刃は左から右へ世界を横に割り、長く残る"""
    W = B(56, -30, 6, 7.4, 1.6)
    s = saya(W, 2.0)
    out = ((4.2, 17.6, -12.0), (-.30, .02, -.95), (4.6, -5.0, -15.8), (.08, .08, -.99), (13, -16, -4))
    end = ((11.4, 19.2, .6), (.92, .10, .36), (13.0, -2.4, -9.4), (.88, .16, .34), (18, -14, -2))
    c = cut('shino_ittou', 3, 40, (s, W), (out, B(-6, -24, 0, 7.4, 6.0)), (end, B(-74, -15, -8, 6.8, 7.0)), (end, B(-66, -10, -6, 5.6, 6.4)), ('R2', dict(foot_r=(2.8, 0, -13.0, 0, 4), foot_l=(-3.4, 0, 6.2, -46, 24))), s0=saya(IAI2, 1.1), body0=IAI2,
            run=1.6, follow=2.0, hold=16, osc=.35, free=dict(arm_l=(-30, 0, -46), forearm_l=(26, 0, 0)), off=[(0, 0)], fade=(.5, 5), ev=[[.4, 'shino:nuku']], end=dict(foot_r=(2.8, 0, -12.0, 0, 4), foot_l=(-3.4, 0, 6.2, -40, 24)))
    return c


def shino_noutou():
    """納刀。血も振らず、刃を鞘の口へ寝かせ、雨の間を縫うようにゆっくり。最後の一寸だけ落とす"""
    c = Ken('shino_noutou', 44, fade=(6, 6))
    up = B(6, -4, 0, 1.2, .2)
    e = B(30, -12, 0, 3.0, .6)
    side = st(((9.6, 15.6, -4.0), (.80, -.10, -.58), *SEI_S[2:]))
    koi = saya(e, 21, (2.4, 2.6, -.4))
    c.blade = [(0, st(SEI_S), 'linear'), (6, side, 'inout_sine'), (17, (koi[0], norm(koi[1] + A(-.12, .10, 0)), *koi[2:]), 'inout_sine'), (21, saya(e, 19, (.8, .8, 0)), 'inout_sine'), (33, saya(e, 3.4), 'inout_sine'), (36, saya(e, 3.2), 'linear'), (37.4, saya(e), 'in_quad'), (44, saya(e), 'linear')]
    for t, b in ((0, SEI[1]), (6, B(-14, -4, 0, 1.8, .2)), (17, B(26, -8, 0, 2.0, .4)), (33, e), (36, e), (37.4, B(31, -15, 0, 3.6, .6)), (44, e)):
        c.set(t, 'inout_sine', **b)
    c.set(0, **FEET['R'], **KNEES, look=(-3, 0, 0), off=(0,), arm_l=(-10, 0, -20), forearm_l=(30, 0, 0))
    c.set(16, 'inout_sine', look=(-10, 10, 0))
    c.set(38, 'inout_sine', look=(-6, 0, 0))
    c.ev([19, 'sound:yasha.shino.saya_iri@item_r'], [37.4, 'sound:yasha.shino.tsuba@item_r'], [37.8, 'shino:osame'])
    c.set(10, 'inout_sine', arm_l=(24, 0, 6), forearm_l=(62, 0, 0))
    return c.wire()


def shino_sei():
    return pose_loop('shino_sei', 90, SEI, off=0, free=dict(arm_l=(-4, 0, -12), forearm_l=(22, 0, 0)), look=(-5, 0, 0), sway=.6, fade=(5, 5))


# ---------------------------------------------------------------- 打ち。片手、肩から先が柳のように遅れて伸びる
LFREE = dict(arm_l=(-20, 0, -26), forearm_l=(30, 0, 0))
K1 = dict(off=[(0, 0)], free=LFREE, fade=(2, 4), osc=.5)
R_ = ((8.8, 16.6, 2.6), (.82, .12, .56), *SEI_S[2:])
RU_ = ((7.4, 25.6, 1.0), (.40, .66, .62), *SEI_S[2:])
LU_ = ((-4.0, 24.6, -3.4), (-.58, .62, .52), *SEI_S[2:])
L_ = ((-5.4, 16.4, -5.0), (-.86, .06, .50), *SEI_S[2:])
LD_ = ((-4.8, 11.4, -6.2), (-.74, -.46, .48), *SEI_S[2:])
RD_ = ((9.0, 11.2, 1.0), (.62, -.50, .60), *SEI_S[2:])


def shino_nuki():
    """抜き付け: 鞘からそのまま斬り上げる最初の一打"""
    s = saya(B(38, -14, 0, 3.0, .4), 1.0)
    return cut('shino_nuki', 7, 22, (s, B(44, -18, 4, 4.0, .6)), ('C', B(-4, -12, 0, 3.4, 3.0)), (RU_, B(-52, 4, -8, 2.0, 3.0)), SEI, ('R', 'R2'), s0=saya(B(20, -6, 0, 2.0, .2)), body0=B(20, -6, 0, 2.0, .2), run=2.0, ev=[[4.6, 'shino:nuku']], **K1)


def shino_kesa():
    return cut('shino_kesa', 6, 18, (RU_, B(-46, 6, -6, 1.6, -.6)), ('C', B(14, -14, 4, 3.2, 3.2)), (LD_, B(62, -20, 8, 4.0, 3.6)), SEI, ('R', 'R2'), ev=[[1.0, 'shino:nuku']], **K1)


def shino_gyaku():
    return cut('shino_gyaku', 5, 18, (LD_, B(66, -20, 8, 4.4, 2.0)), ('C', B(12, -8, 0, 3.0, 3.6)), (RU_, B(-40, 8, -8, 1.8, 3.8)), SEI, ('R2', 'L2'), prev='shino_kesa', ev=[[1.0, 'shino:nuku']], **K1)


def shino_nagi():
    """薙ぎ: 体ごと一回り。蓑が傘のように開く"""
    return cut('shino_nagi', 7, 22, (R_, B(-60, -6, 0, 3.4, 1.0)), ('C', B(10, -12, 2, 4.4, 2.8)), (L_, B(70, -12, 6, 4.0, 3.0)), SEI, ('L2', 'R2'), prev='shino_gyaku', run=2.6,
               turns=dict(spin=[(0, -10), (6.6, 354, 'inout_sine'), (8.2, 360, 'out_quad')]), ev=[[1.0, 'shino:nuku']], **K1)


def shino_ura():
    return cut('shino_ura', 5, 18, (L_, B(64, -8, 4, 3.0, 2.0)), ('C', B(8, -10, 0, 3.4, 3.2)), (R_, B(-54, -8, -6, 3.2, 3.4)), SEI, ('R2', 'R3'), ev=[[1.0, 'shino:nuku']], **K1)


def shino_tame():
    """締め: 天へ立てた刃が、雨と一緒に真っ直ぐ落ちる"""
    hi = ((4.6, 29.0, -1.0), (.05, .97, .22), *SEI_S[2:])
    dn = ((2.4, 11.0, -12.0), (-.05, -.52, -.85), *SEI_S[2:])
    return cut('shino_tame', 10, 34, (hi, B(-14, 12, 0, -1.0, -.6)), ('CD', B(8, -22, 0, 4.6, 4.4)), (dn, B(6, -38, 0, 6.2, 5.0)), SEI, ('R', 'R3'), run=2.0, follow=1.2, over=.03, hold=8, off=[(0, 0), (4, 1), (22, 1), (28, 0)], free=LFREE, fade=(2, 5), osc=.4,
               ev=[[1.0, 'shino:nuku'], [10, 'fx:yasha/shino/fumi@root']])


def shino_tsuki():
    """狐の嫁入り: 片手突き。蓑の影から切っ先だけが伸びてくる"""
    w = ((6.8, 17.0, 4.6), (-.10, .02, -.99), *SEI_S[2:])
    f = ((1.4, 19.0, -15.2), (-.02, .02, -1), *SEI_S[2:])
    return cut('shino_tsuki', 9, 28, (w, B(-66, -4, 0, 3.6, -1.6)), (f, B(48, -20, 0, 5.4, 7.4)), (f, B(56, -23, 0, 5.8, 8.4)), SEI, ('R', dict(foot_r=(2.6, 0, -12.6, 0, 4), foot_l=(-3.2, 0, 6.4, -48, 20))), run=1.7, follow=1.2, over=.02, hold=5, off=[(0, 0)], free=dict(arm_l=(-58, 0, -30), forearm_l=(10, 0, 0)), fade=(2, 5), osc=.3, ev=[[1.0, 'shino:nuku']])


def shino_ashi():
    """遣らずの雨: 膝をつくほど沈み、水たまりごと足を刈る"""
    w = ((8.6, 9.4, 1.6), (.90, -.10, .42), *SEI_S[2:])
    h = ((3.0, 7.0, -11.0), (-.10, -.12, -.99), *SEI_S[2:])
    f = ((-6.0, 8.4, -5.0), (-.92, -.06, .38), *SEI_S[2:])
    return cut('shino_ashi', 9, 28, (w, B(-60, -26, 0, 8.4, 1.0)), (h, B(14, -34, 4, 9.6, 3.0)), (f, B(66, -30, 8, 8.8, 3.0)), SEI, ('R2', 'R3'), run=2.4, hold=3, off=[(0, 0)], free=LFREE, fade=(2, 5), osc=.4, ev=[[1.0, 'shino:nuku'], [8.4, 'fx:yasha/shino/fumi@root']])


# ---------------------------------------------------------------- 雨を止める
def shino_amadome():
    """雨止み: 刃をゆっくり抜き、目の高さへ横に掲げる。切っ先が止まった時、雨も止まる"""
    c = Ken('shino_amadome', 40, fade=(5, 4))
    b0, b1, b2 = B(26, -8, 0, 2.4, .4), B(-10, 2, 0, .8, .2), B(-16, 3, 0, .6, .2)
    mid = st(((5.4, 17.0, -9.6), (-.62, .22, -.75), *SEI_S[2:]))
    top = st(((7.2, 22.6, -7.6), (-.97, .12, -.20), *SEI_S[2:]))
    c.blade = [(0, saya(b0), 'linear'), (4, saya(b0, 1.0), 'out_expo'), (13, saya(b0, 20, (1.2, 1.0, 0)), 'inout_sine'), (19, mid, 'inout_sine'), (26, top, 'out_cubic'), (40, (top[0] + A(0, .4, 0), *top[1:]), 'linear')]
    for t, b in ((0, b0), (5, B(30, -10, 0, 2.8, .4)), (14, B(10, -4, 0, 1.6, .4)), (26, b1), (40, b2)):
        c.set(t, 'inout_sine', **b)
    c.set(0, **FEET['R'], **KNEES, look=(-5, 0, 0), off=(0,), **KOI)
    c.set(26, 'inout_sine', look=(-2, -4, 0))
    c.ev([3.6, 'shino:nuku'], [4, 'sound:yasha.shino.nuku@item_r'])
    return c.wire()


def shino_amadome_ma():
    top = ((7.2, 23.0, -7.6), (-.97, .12, -.20), *SEI_S[2:])
    return pose_loop('shino_amadome_ma', 60, (top, B(-16, 3, 0, .6, .2)), feet='R', off=0, free=KOI, look=(-2, -4, 0), sway=.18, fade=(3, 4))


def shino_chin():
    """掲げた刃を鞘へ流し込み、一息で納める。チンと鳴った時、止まっていた線がすべて斬れる"""
    c = Ken('shino_chin', 30, fade=(3, 6))
    e = B(34, -20, 0, 4.4, .8)
    top = st(((7.2, 23.0, -7.6), (-.97, .12, -.20), *SEI_S[2:]))
    m = saya(e, 21, (2.6, 3.2, -.6))
    c.blade = [(0, top, 'linear'), (5, (m[0], norm(m[1] + A(-.1, .16, 0)), *m[2:]), 'inout_sine'), (7, saya(e, 18, (.6, .6, 0)), 'linear'), (11, saya(e, 2.6), 'inout_sine'), (15, saya(e, 2.4), 'linear'), (16, saya(e), 'in_quad'), (30, saya(e), 'linear')]
    for t, b in ((0, B(-16, 3, 0, .6, .2)), (6, B(24, -8, 0, 2.4, .4)), (11, e), (15, e), (16, B(36, -26, 0, 5.4, .8)), (30, e)):
        c.set(t, 'inout_sine', **b)
    c.set(0, **FEET['R'], **KNEES, look=(-2, -4, 0), off=(0,), **KOI)
    c.set(12, 'inout_sine', look=(-22, 0, 0))
    c.ev([16, 'hit'], [6, 'sound:yasha.shino.saya_iri@item_r'], [16.2, 'shino:osame'])
    return c.wire()


def shino_mizukiri():
    """逆さ雨: 抜いた切っ先を足元の水へ静かに差し、溜めてから、水ごと天へ斬り上げる"""
    c = Ken('shino_mizukiri', 34, fade=(5, 4))
    b0, b1, b2, b3 = B(26, -8, 0, 2.4, .4), B(30, -30, 0, 6.4, 1.6), B(34, -34, 0, 7.4, 1.8), B(-30, 12, -6, .6, .4)
    dip = st(((6.0, 11.4, -8.4), (-.16, -.80, -.58), *SEI_S[2:]))
    arc = st(((7.2, 17.0, -10.6), (.10, .10, -.99), *SEI_S[2:]))
    top = st(((5.6, 28.6, -3.4), (.14, .97, -.18), *SEI_S[2:]))
    c.blade = [(0, saya(b0), 'linear'), (5, saya(b0, 20, (1.2, 1.0, 0)), 'inout_sine'), (12, dip, 'inout_sine'), (20, (dip[0] + A(0, -.6, .4), *dip[1:]), 'inout_sine'), (23, arc, 'in_quad'), (25.5, top, 'out_expo'), (34, (top[0] + A(0, .4, 0), *top[1:]), 'linear')]
    for t, b in ((0, b0), (5, B(10, -4, 0, 1.8, .4)), (12, b1), (20, b2), (23, B(6, -10, 0, 3.0, 2.0)), (26, b3), (34, b3)):
        c.set(t, 'inout_sine', **b)
    c.set(0, **FEET['R'], **KNEES, look=(-5, 0, 0), off=(0,), arm_l=(-6, 0, -16), forearm_l=(28, 0, 0))
    c.set(12, 'inout_sine', look=(-24, 0, 0))
    c.set(26, 'out_expo', look=(8, 0, 0), arm_l=(-34, 0, -40), forearm_l=(22, 0, 0))
    c.ev([3, 'shino:nuku'], [3.4, 'sound:yasha.shino.nuku@item_r'], [24, 'fx:yasha/shino/fumi@root'])
    return c.wire()


def shino_sakasa_ma():
    top = ((5.6, 29.0, -3.4), (.14, .97, -.18), *SEI_S[2:])
    return pose_loop('shino_sakasa_ma', 60, (top, B(-30, 12, -6, .6, .4)), feet='R', off=0, free=dict(arm_l=(-34, 0, -40), forearm_l=(22, 0, 0)), look=(8, 0, 0), sway=.25, fade=(3, 4))


# ---------------------------------------------------------------- 崩れ・別れ
def shino_hiraku():
    """弾かれて体が開く。刀を鞘ごと抱え、二歩よろめいて片膝"""
    c = Clip('player/shino_hiraku', 46, fade=(.5, 8))
    lo = dict(foot_r=(3.0, 0, -6.4, 0, 10), foot_l=(-3.0, 0, 6.6, -52, 14))
    c.set(0, arm_r=(70, 0, 40), forearm_r=(20, 0, 0), arm_l=(20, 0, -40), forearm_l=(40, 0, 0), look=(10, -14, 6), foot_r=(2.8, 0, -7.6, 0, 6), foot_l=(-3.2, 0, 5.6, -34, 30), **KNEES, **B(-30, 16, -8, 3.0, -1.5))
    c.set(4, 'out_expo', arm_r=(112, 0, 66), forearm_r=(14, 0, 0), arm_l=(-10, 0, -62), look=(20, -20, 8), foot_r=(3.4, 0, 1.0, 0, 20), foot_l=(-3.2, 0, 8.6, -10, 30), **B(-46, 26, -12, 3.6, -5.0))
    c.set(13, 'inout_sine', arm_r=(30, 0, 26), forearm_r=(50, 0, 0), arm_l=(12, 0, -20), forearm_l=(50, 0, 0), look=(-10, 0, 0), **lo, **B(-6, -30, 0, 9.6, -3.4))
    c.set(34, 'inout_sine', arm_r=(26, 0, 22), forearm_r=(54, 0, 0), arm_l=(14, 0, -18), forearm_l=(50, 0, 0), look=(-6, 0, 0), **lo, **B(0, -33, 0, 10.0, -3.2))
    c.set(46, 'inout_sine', arm_r=(4, 0, 9), forearm_r=(20, 0, 0), arm_l=(0, 0, -10), forearm_l=(24, 0, 0), look=(-6, 5, 5), **KATAASHI, **TATSU)
    return c


def shino_miageru():
    """段の変わり目: 傷に手を当てず、空を見上げる。笠の縁から雨がこぼれる"""
    c = Clip('player/shino_miageru', 60, fade=(5, 8))
    c.set(0, arm_r=(8, 0, 12), forearm_r=(26, 0, 0), look=(-24, 0, 0), **KOI, **KATAASHI, knee_r=(6,), knee_l=(6,), **B(6, -18, 0, 2.8, 0))
    c.set(16, 'inout_sine', look=(-34, 0, 0), **B(4, -22, 0, 3.2, 0))
    c.set(34, 'inout_sine', arm_r=(-8, 0, 12), forearm_r=(10, 0, 0), look=(38, -4, 4), **B(-6, 14, 0, 0, 0))
    c.set(60, 'inout_sine', look=(34, -3, 4), **B(-6, 12, 0, .2, 0))
    return c


def shino_wakare():
    """別れ: 鞘ごと帯から抜き、両手で水平に捧げて置き、一礼して背を向ける（背は実体が回す）"""
    c = Clip('player/shino_wakare', 90, fade=(6, 8))
    K = dict(foot_r=(1.9, 0, 0, 0, 8), foot_l=(-1.9, 0, 0, 0, 8), knee_r=(3,), knee_l=(3,))
    c.set(0, arm_r=(-2, 0, 7), forearm_r=(12, 0, 0), look=(-10, 0, 0), **B(0, -6, 0, 1.0, 0), **KOI, **K)
    c.set(22, 'inout_sine', arm_r=(30, 0, -30), forearm_r=(60, 0, 0), look=(-20, 14, 0), **B(16, -10, 0, 1.6, 0))
    c.set(44, 'inout_sine', arm_r=(26, 0, -4), forearm_r=(26, 0, 0), look=(-40, 0, 0), **B(0, -40, 0, .8, -1.6))
    c.set(62, 'inout_sine', arm_r=(26, 0, -4), forearm_r=(26, 0, 0), look=(-42, 0, 0), **B(0, -42, 0, .8, -1.6))
    c.set(90, 'inout_sine', arm_r=(-2, 0, 7), forearm_r=(12, 0, 0), look=(10, 0, 3), **B(-4, 4, 0, .2, 0))
    return c

# ---------------------------------------------------------------- 返し
def shino_sodesuri():
    """袖擦り（見切りの返し）: 半身で相手の脇をすり抜けながら、すれ違いざまに胴を払う。前触れは沈みと鍔鳴り。当たり 9"""
    return cut('shino_sodesuri', 9, 30, (L_, B(74, -24, 10, 6.4, 1.0)), ('C', B(4, -22, 12, 7.0, 4.6)), (R_, B(-70, -18, -10, 6.0, 3.0)), SEI, ('R2', dict(foot_r=(3.0, 0, -11.0, 0, 4), foot_l=(-3.2, 0, 7.0, -50, 20))), run=2.0, hold=5,
               ev=[[.6, 'shino:nuku'], [8.2, 'fx:yasha/shino/fumi@root']], **K1)


def shino_senari():
    """背鳴り（背後取りの返し）: 背に立った時にはもう納まっている。鯉口が鳴り、低い所から天へ抜き上げる。当たり 12"""
    b0, b1 = B(36, -30, 0, 7.4, 1.0), B(46, -36, 4, 9.0, 1.4)
    return cut('shino_senari', 12, 34, (saya(b1, 1.2), b1), ('C', B(-2, -14, 0, 4.4, 3.8)), (RU_, B(-58, 14, -10, .4, 4.0)), SEI, ('R2', 'R3'), s0=saya(b0), body0=b0, run=1.7, hold=5, off=[(0, 0)], osc=.4, fade=(1, 5), free=KOI,
               ev=[[.1, 'shino:osame'], [2, 'sound:yasha.shino.koiguchi@item_r'], [9.8, 'shino:nuku'], [10, 'sound:yasha.shino.nuku@item_r']])


def shino_tsukaate():
    """柄当て（弾きの返し）: 弾いた手を返して柄頭を水月へ突き入れ、離れ際に袈裟へ落とす。当たり 7 と 18"""
    c = Ken('shino_tsukaate', 36, fade=(1, 5))
    back = ((5.6, 17.4, -3.0), (.24, .20, .95), *SEI_S[2:])
    hit = ((1.6, 16.6, -15.0), (.16, .12, .98), *SEI_S[2:])
    c.blade = [(0, st(RU_), 'linear'), (4.6, st(back), 'inout_sine'), (7, st(hit), 'in_quad'), (9, st(hit), 'linear'), (14.4, st(RU_), 'inout_sine'), (18, st(((-.4, 17, -13.4), (-.20, -.05, -.98), *SEI_S[2:])), 'in_quad'), (20, st(LD_), 'out_cubic'), (26, st(LD_), 'linear'), (36, st(SEI_S), 'inout_sine')]
    for t, b, e in ((0, B(-30, 4, -4, 2.4, 0), 'linear'), (4.6, B(-52, -8, 0, 5.0, -.6), 'inout_sine'), (7, B(38, -20, 0, 6.0, 6.4), 'in_quad'), (9, B(42, -22, 0, 6.2, 6.8), 'out_sine'), (14.4, B(-46, 8, -6, 1.6, 3.0), 'inout_sine'), (18, B(14, -16, 4, 4.2, 5.4), 'in_quad'), (20, B(62, -22, 8, 5.0, 5.8), 'out_cubic'), (26, B(58, -20, 8, 4.6, 5.4), 'inout_sine'), (36, SEI[1], 'inout_sine')):
        c.set(t, e, **b)
    c.set(0, **FEET['R'], **KNEES, look=(-3, 0, 0), off=(0,), **LFREE)
    c.set(6.8, 'in_quad', foot_r=(2.8, 0, -12.0, 0, 4), foot_l=(-3.2, 0, 6.2, -46, 22), arm_l=(-54, 0, -40))
    c.set(26, 'linear', foot_r=(2.8, 0, -12.0, 0, 4), foot_l=(-3.2, 0, 6.2, -46, 22), arm_l=(-40, 0, -34))
    c.set(35.5, 'inout_sine', **FEET['R'], arm_l=(-4, 0, -12))
    c.ev([7, 'hit'], [18, 'hit'], [.4, 'shino:nuku'], [6.6, 'fx:yasha/shino/fumi@root'], [17.4, 'sound:taijutsu.whoosh_blade'])
    c.dense = (3, 21)
    return c.wire()


def shino_otoshi():
    """軒落ち（宙返りの返し）: 着いた足でそのまま高く跳び、背を反らせて刃を担ぎ、雫のように真っ直ぐ落ちて斬る。当たり 17"""
    hi = ((4.4, 30.0, 2.6), (.05, .42, .90), *SEI_S[2:])
    dn = ((2.2, 9.6, -12.4), (-.05, -.60, -.80), *SEI_S[2:])
    c = cut('shino_otoshi', 17, 42, (hi, B(-10, 26, 0, -1.0, -2.0)), ('CD', B(6, -28, 0, 7.0, 4.4)), (dn, B(6, -46, 0, 9.4, 5.0)), SEI, ('R', 'R3'), run=2.2, follow=1.0, over=.02, hold=9, off=[(0, 0), (6, 1), (26, 1), (32, 0)], free=LFREE, fade=(1, 5), osc=.4, air=True,
            ev=[[.4, 'shino:nuku'], [1.6, 'sound:taijutsu.whoosh_heavy'], [17, 'fx:yasha/shino/fumi@root']])
    # 宙にいる間、足は体の下で前後に開く
    c.set(2.4, 'out_quad', foot_r=(2.6, 6.5, -5.0, -24, 6), foot_l=(-2.6, 2.0, 5.0, -56, 12))
    c.set(8, 'inout_sine', foot_r=(2.6, 9.0, -4.6, -30, 6), foot_l=(-2.6, 7.0, 7.4, -80, 12))
    c.set(14.6, 'inout_sine', foot_r=(2.6, 5.0, -8.4, 6, 6), foot_l=(-2.6, 6.0, 6.6, -70, 12))
    return c


# ---------------------------------------------------------------- 誘い・遠間
def shino_yanagi():
    """柳: 構えを解いて、ただ濡れている。刃は垂れ、体は風の通りに揺れる。打ち込む者を誘う"""
    low = ((8.4, 12.4, -2.0), (.34, -.86, -.38), *SEI_S[2:])
    c = pose_loop('shino_yanagi', 96, (low, B(-6, 3, 2, .8, -.2)), feet=dict(foot_r=(2.4, 0, -1.4, 0, 8), foot_l=(-2.4, 0, 1.6, 0, 20)), off=0, free=dict(arm_l=(2, 0, -7), forearm_l=(10, 0, 0)), look=(-10, 8, 8), sway=1.5, fade=(10, 4))
    c.ev([.1, 'shino:nuku'])
    return c


def shino_hashiri():
    """水走り: 切っ先を水へ浸し、溜め、掬うように前へ払う。水が一枚の壁になって走る。放つのは 16"""
    dip = ((9.4, 9.2, 3.4), (.42, -.74, .52), *SEI_S[2:])
    return cut('shino_hashiri', 16, 38, (dip, B(-58, -26, -4, 7.6, .6)), (((3.6, 9.4, -10.0), (.02, -.46, -.89), *SEI_S[2:]), B(6, -20, 0, 6.2, 3.8)), (LU_, B(56, 8, 8, 2.0, 4.4)), SEI, ('R2', 'R3'), run=2.2, hold=5, off=[(0, 0)], free=LFREE, fade=(3, 5), osc=.4,
               ev=[[.4, 'shino:nuku'], [6, 'fx:yasha/shino/fumi@root'], [15.6, 'fx:yasha/shino/fumi@root']])


def shino_tsubame():
    """雨燕: 袖を上げて雨粒を招き、刃を指揮のように払うたび、水の燕が翻る"""
    c = Ken('shino_tsubame', 28, 'loop', fade=(6, 6))
    a = ((8.6, 24.0, -3.4), (.72, .60, -.34), *SEI_S[2:])
    b = ((-2.6, 22.0, -9.0), (-.80, .30, -.52), *SEI_S[2:])
    m = ((4.0, 17.6, -13.0), (.0, .06, -.99), *SEI_S[2:])
    c.blade = [(0, st(a), 'linear'), (5, st(m), 'in_quad'), (8, st(b), 'out_cubic'), (14, st(b), 'inout_sine'), (19, st(m), 'in_quad'), (22, st(a), 'out_cubic'), (28, st(a), 'inout_sine')]
    for t, q in ((0, B(-38, 4, -4, 1.4, .4)), (8, B(34, -4, 4, 1.8, 1.2)), (14, B(38, -2, 4, 1.6, 1.2)), (22, B(-34, 4, -4, 1.6, .6)), (28, B(-38, 4, -4, 1.4, .4))):
        c.set(t, 'inout_sine', **q)
    for t, x in ((0, dict(arm_l=(124, 0, -24), forearm_l=(26, 0, 0))), (8, dict(arm_l=(40, 0, -70), forearm_l=(34, 0, 0))), (14, dict(arm_l=(44, 0, -74), forearm_l=(30, 0, 0))), (22, dict(arm_l=(118, 0, -30), forearm_l=(24, 0, 0))), (28, dict(arm_l=(124, 0, -24), forearm_l=(26, 0, 0)))):
        c.set(t, 'inout_sine', **x)
    c.set(0, **FEET['R'], **KNEES, look=(4, 0, 0), off=(0,))
    c.ev([.1, 'shino:nuku'], [5, 'sound:taijutsu.whoosh_blade'], [19, 'sound:taijutsu.whoosh_blade'])
    return c.wire()


# ---------------------------------------------------------------- A級・S級
def shino_yae():
    """八重時雨: 片足を軸に、蓑を広げて一回り。止まった時には居合の腰"""
    c = Ken('shino_yae', 44, fade=(5, 4))
    b0, b1, b2 = B(-8, 2, 0, .6, 0), B(10, 4, 0, -.4, 0), IAI
    c.blade = [(0, saya(b0), 'linear'), (22, saya(b1), 'inout_sine'), (44, (saya(b2)[0] + A(1.0, 1.5, -.4), *saya(b2)[1:]), 'inout_sine')]
    for t, b in ((0, b0), (8, B(-26, -8, 0, 2.4, 0)), (22, b1), (32, B(14, -8, 0, 2.6, .4)), (44, b2)):
        c.set(t, 'inout_sine', **b)
    c.set(0, **FEET['R'], **KNEES, look=(-8, 0, 0), off=(0,), arm_l=(-6, 0, -9), forearm_l=(16, 0, 0))
    c.set(16, 'inout_sine', arm_l=(20, 0, -84), forearm_l=(14, 0, 0), look=(-16, 0, 0))
    c.set(28, 'inout_sine', arm_l=(14, 0, -70), forearm_l=(20, 0, 0))
    c.set(42, 'inout_sine', arm_l=(26, 0, 4), forearm_l=(56, 0, 0), look=(-9, 0, 0), **FEET['R2'])
    c.turns = dict(spin=[(0, A(0), 'linear'), (8, A(-24), 'inout_sine'), (30, A(372), 'inout_sine'), (38, A(360), 'inout_sine')])
    c.ev([.1, 'shino:osame'], [30, 'fx:yasha/shino/fumi@root'])
    return c.wire()


def shino_oto():
    """音置き: 一歩。音の無いまま、斬り終えた形だけがそこにある。振りは誰にも見えない"""
    b0 = B(30, -22, 0, 5.6, .8)
    far = ((10.8, 17.4, -6.0), (.98, .04, -.18), (13.0, -2.4, -9.4), (.88, .16, .34), (18, -14, -2))
    bz = B(-64, -22, -8, 8.4, 8.0)
    c = Ken('shino_oto', 60, fade=(4, 6))
    c.blade = [(0, saya(b0), 'linear'), (22, saya(IAI2, 1.0), 'inout_sine'), (26, saya(IAI2, 1.1), 'linear'), (26.6, st(far), 'linear'), (48, (st(far)[0] + A(0, -.5, 0), *st(far)[1:]), 'linear'), (60, st(SEI_S), 'inout_sine')]
    for t, b, e in ((0, b0, 'linear'), (22, IAI2, 'inout_sine'), (26, IAI2, 'linear'), (26.6, bz, 'linear'), (48, B(-60, -20, -8, 8.0, 7.6), 'inout_sine'), (60, SEI[1], 'inout_sine')):
        c.set(t, e, **b)
    lo = dict(foot_r=(2.8, 0, -14.0, 0, 4), foot_l=(-3.6, 0, 8.4, -52, 24))
    c.set(0, **FEET['R2'], **KNEES, look=(-9, 0, 0), off=(0,), arm_l=(26, 0, 4), forearm_l=(56, 0, 0))
    c.set(26, 'linear', **FEET['R2'], arm_l=(26, 0, 4), forearm_l=(56, 0, 0))
    c.set(26.6, 'linear', arm_l=(-46, 0, -52), forearm_l=(14, 0, 0), look=(-14, 0, 0), **lo)
    c.set(48, 'linear', arm_l=(-44, 0, -50), forearm_l=(16, 0, 0), **lo)
    c.set(59.5, 'inout_sine', arm_l=(-4, 0, -12), forearm_l=(22, 0, 0), look=(-5, 0, 0), **FEET['R'])
    c.ev([.1, 'shino:osame'], [26.4, 'shino:nuku'])
    c.dense = (0, 0)
    return c.wire()


def shino_ginchiku():
    """銀竹林: 左の掌を空へ。雨が止まり、抜いた刃を天へ立てて、一息に下ろす。雨粒がすべて、刃になる"""
    c = Ken('shino_ginchiku', 96, fade=(6, 6))
    b0, b1, b2, b3 = B(10, -4, 0, 1.2, .2), B(-20, 12, 0, .2, -.2), B(-14, 16, 0, -.4, -.4), B(20, -24, 0, 5.0, 1.6)
    up = ((5.0, 29.0, -4.0), (.06, .99, .02), *SEI_S[2:])
    dn = ((4.6, 12.0, -10.4), (.06, -.80, -.60), *SEI_S[2:])
    side = ((8.2, 16.2, -6.0), (.70, .10, -.70), *SEI_S[2:])
    c.blade = [(0, saya(b0), 'linear'), (20, saya(b1), 'inout_sine'), (26, saya(b1, 20, (1.2, 1.0, 0)), 'inout_sine'), (34, st(side), 'inout_sine'), (46, st(up), 'inout_sine'), (60, (st(up)[0] + A(0, .6, 0), *st(up)[1:]), 'inout_sine'), (64, st(dn), 'in_quad'), (80, st(dn), 'linear'), (96, st(SEI_S), 'inout_sine')]
    for t, b, e in ((0, b0, 'linear'), (16, b1, 'inout_sine'), (34, B(-10, 4, 0, .8, 0), 'inout_sine'), (46, b2, 'inout_sine'), (60, B(-14, 18, 0, -.8, -.6), 'inout_sine'), (64, b3, 'in_quad'), (80, B(20, -26, 0, 5.4, 1.6), 'out_sine'), (96, SEI[1], 'inout_sine')):
        c.set(t, e, **b)
    c.set(0, **FEET['R'], **KNEES, look=(-6, 0, 0), off=(0,), arm_l=(-6, 0, -9), forearm_l=(16, 0, 0))
    c.set(16, 'inout_sine', arm_l=(150, 0, -26), forearm_l=(12, 0, 0), look=(34, 0, 0))
    c.set(40, 'inout_sine', arm_l=(158, 0, -30), forearm_l=(8, 0, 0), look=(38, 0, 0))
    c.set(60, 'inout_sine', arm_l=(140, 0, -34), forearm_l=(10, 0, 0), look=(30, 0, 0))
    c.set(64, 'in_quad', arm_l=(-30, 0, -44), forearm_l=(24, 0, 0), look=(-18, 0, 0))
    c.set(96, 'inout_sine', arm_l=(-4, 0, -12), forearm_l=(22, 0, 0), look=(-5, 0, 0))
    c.ev([.1, 'shino:osame'], [22, 'shino:nuku'], [22.4, 'sound:yasha.shino.nuku@item_r'], [64, 'fx:yasha/shino/fumi@root'])
    return c.wire()


def shino_tsubanari():
    """鍔鳴り: 立ったまま、親指で鍔を押し上げ、間を置いて、落とす。チンは 16"""
    c = Ken('shino_tsubanari', 34, fade=(5, 6))
    b0, b1 = B(8, -4, 0, 1.0, .2), B(14, -9, 0, 2.0, .3)
    c.blade = [(0, saya(b0), 'linear'), (5, saya(b1, 2.6), 'out_cubic'), (15, saya(b1, 2.9), 'inout_sine'), (16, saya(b1), 'in_quad'), (34, saya(b0), 'inout_sine')]
    for t, b in ((0, b0), (5, b1), (15, b1), (16, B(16, -13, 0, 2.6, .3)), (34, b0)):
        c.set(t, 'inout_sine', **b)
    c.set(0, **FEET['R'], **KNEES, look=(-10, 0, 0), off=(0,), **KOI)
    c.ev([16, 'hit'], [.1, 'shino:osame'], [16, 'sound:yasha.shino.tsuba@item_r'])
    return c.wire()


def shino_kumoi():
    """雲居断ち: 膝が水に触れるまで沈み、長く止まり、逆袈裟に天まで斬り上げる。体が伸び切って踵が浮き、そのまま空を見ている"""
    c = Ken('shino_kumoi', 104, fade=(6, 8))
    d0, d1 = B(38, -28, 4, 6.4, 1.2), B(48, -36, 6, 8.2, 1.6)
    mid = ((1.0, 15.6, -13.0), (-.10, .10, -.99), *SEI_S[2:])
    top = ((8.6, 31.0, 1.0), (.36, .92, .14), *SEI_S[2:])
    c.blade = [(0, saya(d0), 'linear'), (24, saya(d1, .6), 'inout_sine'), (31, saya(d1, 1.4), 'linear'), (33.4, st(mid), 'in_quad'), (35.4, st(top), 'out_expo'), (74, (st(top)[0] + A(0, .5, .2), *st(top)[1:]), 'linear'), (104, st(SEI_S), 'inout_sine')]
    for t, b, e in ((0, d0, 'linear'), (24, d1, 'inout_sine'), (31, d1, 'linear'), (33.4, B(0, -8, 0, 4.0, 4.4), 'in_quad'), (35.6, B(-52, 26, -10, -1.8, 3.2), 'out_expo'), (74, B(-50, 24, -10, -1.4, 3.0), 'inout_sine'), (104, SEI[1], 'inout_sine')):
        c.set(t, e, **b)
    c.set(0, **FEET['R2'], **KNEES, look=(-14, 0, 0), off=(0,), arm_l=(26, 0, 4), forearm_l=(56, 0, 0))
    c.set(31, 'linear', **FEET['R2'], arm_l=(28, 0, 4), forearm_l=(60, 0, 0), look=(-20, 0, 0))
    c.set(35.6, 'out_expo', arm_l=(-40, 0, -56), forearm_l=(14, 0, 0), look=(30, 0, 0), foot_r=(2.6, 1.2, -8.0, -26, 6), foot_l=(-3.0, 1.0, 5.4, -58, 18))
    c.set(74, 'linear', arm_l=(-36, 0, -50), forearm_l=(16, 0, 0), look=(34, 0, 0), foot_r=(2.6, 0, -8.0, 0, 6), foot_l=(-3.0, 0, 5.4, -44, 18))
    c.set(103, 'inout_sine', arm_l=(-4, 0, -12), forearm_l=(22, 0, 0), look=(-5, 0, 0), **FEET['R'])
    c.ev([.1, 'shino:osame'], [31.4, 'shino:nuku'], [30, 'sound:yasha.shino.koiguchi@item_r'], [31.6, 'sound:yasha.shino.nuku@item_r'], [33.4, 'hit'])
    c.dense = (30, 37)
    return c.wire()


# 打ち合いの手、もう四つ
def shino_kasumi():
    """霞: 顔の横へ水平に構え、目の高さを真っ直ぐ突いて、そのまま首へ払う。当たり 8"""
    w = ((8.0, 23.4, 1.0), (-.18, -.02, -.98), *SEI_S[2:])
    f = ((2.2, 21.4, -14.6), (-.06, .02, -1), *SEI_S[2:])
    return cut('shino_kasumi', 8, 26, (w, B(-54, 6, 0, 1.6, -1.4)), (f, B(40, -10, 0, 3.8, 6.0)), (L_, B(66, -10, 6, 3.6, 5.6)), SEI, ('R', 'R3'), run=1.6, hold=2, ev=[[1.0, 'shino:nuku']], **K1)


def shino_gyakute():
    """逆手: 柄を掌の中で回し、体ごと低く潜って、脛から腰へ掬う。当たり 7"""
    w = ((7.6, 11.6, 4.0), (.46, -.30, .84), *SEI_S[2:])
    h = ((5.0, 11.4, -9.0), (.86, .10, .50), *SEI_S[2:])
    f = ((-2.4, 22.0, -9.6), (.60, .74, .30), *SEI_S[2:])
    return cut('shino_gyakute', 7, 24, (w, B(-48, -28, 0, 6.8, .4)), (h, B(16, -24, 4, 6.4, 3.6)), (f, B(58, 2, 8, 2.6, 4.0)), SEI, ('R2', 'L2'), run=2.2, ev=[[1.0, 'shino:nuku']], **K1)


def shino_kaza():
    """風車: 前へ一つ跳び、体を横に倒して二回り。刃が車のように二度落ちる。当たり 9"""
    hi = ((4.6, 28.0, -2.0), (.10, .80, .58), *SEI_S[2:])
    return cut('shino_kaza', 9, 28, (hi, B(-30, 10, 0, -1.6, 0)), ('CD', B(10, -20, 6, 3.4, 4.0)), (LD_, B(58, -26, 8, 5.4, 4.4)), SEI, ('R', 'R3'), prev='shino_ura', run=2.0, turns=dict(spin=[(0, 0), (2, -14, 'inout_sine'), (8.6, 352, 'inout_sine'), (10, 360, 'out_quad')]), ev=[[1.0, 'shino:nuku'], [2.4, 'fx:yasha/shino/fumi@root'], [9, 'fx:yasha/shino/fumi@root']], **K1)


def shino_nidan():
    """一呼吸に二つ: 袈裟の止まり際から、手首だけで返して斬り上げる。当たり 5"""
    return cut('shino_nidan', 5, 20, (LU_, B(48, 4, 6, 1.6, 0)), ('C', B(-6, -12, 0, 3.0, 3.2)), (RD_, B(-56, -18, -8, 4.0, 3.6)), SEI, ('R2', 'R2'), prev='shino_gyaku', ev=[[1.0, 'shino:nuku']], **K1)


ALL = [shino_tatsu, shino_aruku, shino_rei, shino_iai, shino_iai_ayumi, shino_mizukiri, shino_sakasa_ma, shino_koiguchi, shino_ittou, shino_noutou, shino_sei, shino_nuki, shino_kesa, shino_gyaku, shino_nagi, shino_ura, shino_tame, shino_tsuki, shino_ashi,
       shino_amadome, shino_amadome_ma, shino_chin, shino_hiraku, shino_miageru, shino_wakare,
       shino_sodesuri, shino_senari, shino_tsukaate, shino_otoshi, shino_yanagi, shino_hashiri, shino_tsubame, shino_yae, shino_oto, shino_ginchiku, shino_tsubanari, shino_kumoi, shino_kasumi, shino_gyakute, shino_kaza, shino_nidan]


def clips():
    return {f.__name__: f() for f in ALL}
