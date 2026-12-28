"""七忍夜叉に共通の身のこなし（entity/yasha/Migaru の 100〜111）。見切り・弾き・宙返り・跳び越し・瞬歩・空中戦・受け・息切れ。
場所の移りはサーバーが弧で動かすので、ここでは体の回りと縮み・伸び・着地だけを書く。飛ぶ長さは Migaru の TICKS − 5（kuugeri は − 8）。
手に何を持っていても（空でも）成り立つように、腕は体の回りの流れに従わせる。"""
from ..anim import Clip

# すべてのチャンネルを持つ素の姿。書かない所が前の姿のまま残らないように
N = dict(hips=(0, 0, 0), hips_pos=(0, 0, 0), torso=(0, 0, 0), chest=(0, 0, 0), look=(0, 0, 0), arm_r=(0, 0, 8), forearm_r=(18, 0, 0), hand_r=(0, 0, 0), arm_l=(0, 0, -8), forearm_l=(18, 0, 0),
         leg_r=(0, 0, 4), shin_r=(0, 0, 0), ankle_r=(0, 0, 0), leg_l=(0, 0, -4), shin_l=(0, 0, 0), ankle_l=(0, 0, 0))
G = dict(N, foot_r=(3.0, 0, -3.4, 0, 8), foot_l=(-3.0, 0, 3.6, 0, 22), footw_r=(1,), footw_l=(1,), knee_r=(8,), knee_l=(8,))
A = dict(N, footw_r=(0,), footw_l=(0,), foot_r=(3.0, 0, -3.4, 0, 8), foot_l=(-3.0, 0, 3.6, 0, 22), knee_r=(8,), knee_l=(8,))
# 戦いの構えに近い終いの姿
END = dict(G, hips=(-3, -8, 0), hips_pos=(0, -2.0, .2), torso=(-4, -2, 0), chest=(-4, -2, 0), look=(-4, 0, 0), arm_r=(14, 0, 14), forearm_r=(30, 0, 0), arm_l=(4, 0, -16), forearm_l=(28, 0, 0))
FURL = dict(ankle_r=(-34, 0, 0), ankle_l=(-34, 0, 0))
TUCK = dict(A, torso=(-30, 0, 0), chest=(-28, 0, 0), arm_r=(58, 0, -4), forearm_r=(64, 0, 0), arm_l=(58, 0, 4), forearm_l=(64, 0, 0), leg_r=(112, 0, 6), shin_r=(-132, 0, 0), leg_l=(106, 0, -6), shin_l=(-128, 0, 0), **FURL)


def turn(c, *keys):
    """腰の回りだけを別に通す（姿の側に書いた腰の向きは捨てる）。つなぎ目で速さが変わらない"""
    c.ch['hips'] = []
    for t, r, e in keys:
        c.set(t, e, hips=r)


def land(c, t, deep=8.4, twist=0, hand=True):
    """深く沈む着地。片手が地に触れる"""
    c.key(t, G, hips_pos=(0, -deep, 1.0), torso=(-16, twist * .3, 0), chest=(-16, twist * .4, 0), look=(4, 0, 0), foot_r=(4.4, 0, -4.6, 0, 16), foot_l=(-3.8, 0, 5.2, -40, 24), knee_r=(22,), knee_l=(20,),
          arm_r=(-34, 0, 46), forearm_r=(24, 0, 0), arm_l=(62, 0, -10) if hand else (-20, 0, -44), forearm_l=(12, 0, 0), ease='out_quad')


def mikiri(name, s):
    """見切り。足は動かさず、刃の来た線から胴だけを抜く。目は相手から離れない。s=+1 右へ"""
    c = Clip('player/migaru_' + name, 13, fade=(.6, 4))
    K = dict(foot_r=(3.6, 0, -3.0, 0, 10), foot_l=(-3.6, 0, 4.0, -14, 24), knee_r=(10,), knee_l=(10,))
    c.key(0, dict(END, **K), hips=(2, -8 * s, -4 * s), hips_pos=(1.0 * s, -2.6, .8))
    c.key(2.4, dict(G, **K), hips=(12, -20 * s, -15 * s), hips_pos=(3.2 * s, -4.4, 3.6), torso=(13, -10 * s, -11 * s), chest=(15, -12 * s, -12 * s), look=(6, 4 * s, -7 * s),
          arm_r=(-24, 0, 40) if s > 0 else (30, 0, 30), forearm_r=(30, 0, 0), arm_l=(30, 0, -26) if s > 0 else (-24, 0, -44), forearm_l=(34, 0, 0), ease='out_expo')
    c.key(6, dict(G, **K), hips=(13, -22 * s, -16 * s), hips_pos=(3.4 * s, -4.7, 3.8), torso=(14, -11 * s, -12 * s), chest=(16, -13 * s, -13 * s), look=(6, 4 * s, -8 * s),
          arm_r=(-18, 0, 48) if s > 0 else (24, 0, 38), forearm_r=(24, 0, 0), arm_l=(24, 0, -34) if s > 0 else (-18, 0, -50), forearm_l=(28, 0, 0), ease='inout_sine')
    c.key(13, END, ease='inout_sine')
    c.lag(arm_r=.5, arm_l=.7)
    return c


def migaru_hajiki():
    """弾き。下から掬い上げて、頭の横で止める"""
    c = Clip('player/migaru_hajiki', 11, fade=(.4, 4))
    c.key(0, END, hips=(-2, 26, 0), hips_pos=(0, -3.4, 0), torso=(-6, 10, 0), chest=(-8, 16, 0), arm_r=(34, 0, -34), forearm_r=(50, 0, 0), arm_l=(-6, 0, -26))
    c.key(1.8, END, hips=(0, -18, 0), hips_pos=(0, -2.4, -1.4), torso=(2, -8, 0), chest=(4, -14, -4), look=(-2, 0, 0), arm_r=(118, 0, 30), forearm_r=(26, 0, 0), arm_l=(-30, 0, -46), forearm_l=(20, 0, 0), ease='out_expo')
    c.key(5.5, END, hips=(0, -22, 0), hips_pos=(0, -2.6, -1.5), torso=(3, -9, 0), chest=(5, -16, -5), look=(-2, 0, 0), arm_r=(124, 0, 40), forearm_r=(20, 0, 0), arm_l=(-34, 0, -52), forearm_l=(18, 0, 0), ease='out_sine')
    c.key(11, END, ease='inout_sine')
    return c


def migaru_tobinoki():
    """飛び退き。相手を見たまま低く後ろへ。着いてからも足が流れる"""
    c = Clip('player/migaru_tobinoki', 15, mask='full', fade=(.6, 4), air=True)
    c.key(0, G, hips=(-10, 0, 0), hips_pos=(0, -5.6, -.6), torso=(-14, 0, 0), chest=(-12, 0, 0), look=(0, 0, 0), arm_r=(40, 0, 18), arm_l=(40, 0, -18))
    c.key(2.4, A, hips=(12, 6, 0), hips_pos=(0, 1, 0), torso=(-14, 0, 0), chest=(-12, 0, 0), look=(-6, 0, 0), arm_r=(66, 0, 40), forearm_r=(16, 0, 0), arm_l=(58, 0, -44), forearm_l=(16, 0, 0), leg_r=(48, 0, 8), shin_r=(-40, 0, 0), leg_l=(20, 0, -8), shin_l=(-50, 0, 0), **FURL, ease='out_quad')
    c.key(6, A, hips=(2, 8, 0), hips_pos=(0, 1.4, 0), torso=(-18, 0, 0), chest=(-16, 0, 0), look=(-6, 0, 0), arm_r=(20, 0, 78), forearm_r=(14, 0, 0), arm_l=(10, 0, -82), forearm_l=(14, 0, 0), leg_r=(76, 0, 8), shin_r=(-84, 0, 0), leg_l=(48, 0, -8), shin_l=(-92, 0, 0), **FURL, ease='inout_sine')
    land(c, 10, 8.6, 10)
    c.key(12, G, hips_pos=(0, -8.0, 1.6), torso=(-15, 3, 0), chest=(-15, 4, 0), look=(3, 0, 0), foot_r=(4.4, 0, -5.4, 0, 16), foot_l=(-3.8, 0, 6.4, -40, 24), knee_r=(22,), knee_l=(20,), arm_r=(-30, 0, 40), arm_l=(50, 0, -12), forearm_l=(14, 0, 0), ease='out_sine')
    c.key(15, END, hips_pos=(0, -4, .6), ease='inout_sine')
    turn(c, (10, (-8, 10, 0), 'out_quad'), (12, (-8, 12, 0), 'linear'), (15, (-3, -8, 0), 'inout_sine'))
    return c


def sokuten(name, s):
    """側転。片手、もう片手と地に着き、伸びた脚が車輪のように回る。s=+1 本人の左へ"""
    c = Clip('player/migaru_' + name, 18, mask='full', fade=(.6, 4), air=True)
    wide = dict(A, look=(0, 0, 0), lookw=(0,), arm_r=(0, 0, 164), forearm_r=(4, 0, 0), arm_l=(0, 0, -164), forearm_l=(4, 0, 0), leg_r=(0, 0, 44), leg_l=(0, 0, -44), shin_r=(-6, 0, 0), shin_l=(-6, 0, 0), ankle_r=(-40, 0, 0), ankle_l=(-40, 0, 0), head=(0, 0, 0))
    c.key(0, G, lookw=(1,), head=(0, 0, 0), hips_pos=(1.0 * s, -4.6, 0), arm_r=(30, 0, 60), arm_l=(30, 0, -60))
    c.key(2.4, dict(wide, lookw=(.4,)), hips_pos=(0, .4, 0), leg_r=(0, 0, 30), leg_l=(0, 0, -30), ease='out_quad')
    c.key(5, wide, hips_pos=(0, 4.6, 0), ease='inout_sine')
    c.key(7.6, wide, hips_pos=(0, 6.0, 0), ease='linear')
    c.key(10.4, dict(wide, leg_r=(12, 0, 36), leg_l=(12, 0, -36)), hips_pos=(0, 2.6, 0), ease='linear')
    c.key(13, G, lookw=(1,), head=(0, 0, 0), hips_pos=(0, -7.2, .4), torso=(-12, 0, 0), chest=(-12, 0, 0), look=(2, 0, 0), arm_r=(26, 0, 56), forearm_r=(20, 0, 0), arm_l=(26, 0, -56), forearm_l=(20, 0, 0), foot_r=(5.4, 0, -2.6, 0, 18), foot_l=(-5.4, 0, 2.8, -10, 24), knee_r=(20,), knee_l=(20,), ease='out_quad')
    c.key(18, END, lookw=(1,), head=(0, 0, 0), ease='inout_sine')
    turn(c, (0, (0, 0, -8 * s), 'linear'), (2.4, (0, 0, 42 * s), 'in_quad'), (5, (0, 0, 122 * s), 'linear'), (7.6, (0, 0, 206 * s), 'linear'), (10.4, (0, 0, 296 * s), 'linear'), (13, (-8, 0, 360 * s), 'out_quad'), (18, (-3, -8, 360 * s), 'inout_sine'))
    c.wrap('hips', 17.9, (0, 0, -360 * s))
    c.ev([1.4, 'sound:taijutsu.whoosh_light'])
    return c


def migaru_bakuten():
    """後ろ宙返り。胸を反らして跳び、逆さで相手を見て、畳んでから開いて降りる"""
    c = Clip('player/migaru_bakuten', 21, mask='full', fade=(.6, 4), air=True)
    c.key(0, G, hips_pos=(0, -6.6, 1.4), torso=(-18, 0, 0), chest=(-14, 0, 0), look=(4, 0, 0), arm_r=(-46, 0, 20), arm_l=(-46, 0, -20))
    c.key(2.2, A, lookw=(1,), hips_pos=(0, 1.2, 0), torso=(16, 0, 0), chest=(18, 0, 0), look=(20, 0, 0), arm_r=(164, 0, 22), forearm_r=(6, 0, 0), arm_l=(164, 0, -22), forearm_l=(6, 0, 0), leg_r=(-22, 0, 4), shin_r=(-26, 0, 0), leg_l=(-30, 0, -4), shin_l=(-34, 0, 0), **FURL, ease='out_cubic')
    arch = dict(A, torso=(20, 0, 0), chest=(20, 0, 0), arm_r=(150, 0, 40), forearm_r=(6, 0, 0), arm_l=(150, 0, -40), forearm_l=(6, 0, 0), leg_r=(-14, 0, 5), shin_r=(-20, 0, 0), leg_l=(-20, 0, -5), shin_l=(-30, 0, 0), look=(0, 0, 0), lookw=(0,), head=(30, 0, 0), **FURL)
    c.key(5.4, arch, hips_pos=(0, 3.0, 0), ease='inout_sine')
    c.key(8.6, dict(arch, torso=(2, 0, 0), chest=(0, 0, 0), arm_r=(96, 0, 52), arm_l=(96, 0, -52), leg_r=(20, 0, 5), shin_r=(-18, 0, 0), leg_l=(36, 0, -6), shin_l=(-40, 0, 0)), hips_pos=(0, 3.6, 0), ease='linear')
    c.key(12.4, dict(TUCK, lookw=(0,), head=(10, 0, 0), torso=(-20, 0, 0), chest=(-18, 0, 0), leg_r=(92, 0, 7), shin_r=(-90, 0, 0), leg_l=(84, 0, -7), shin_l=(-96, 0, 0), arm_r=(40, 0, 50), arm_l=(40, 0, -50)), hips_pos=(0, 2.0, 0), ease='linear')
    land(c, 16, 9.0, 0)
    c.set(16, 'out_quad', lookw=(1,), head=(0, 0, 0))
    c.key(21, END, lookw=(1,), head=(0, 0, 0), ease='inout_sine')
    turn(c, (0, (-6, 0, 0), 'linear'), (2.2, (24, 0, 0), 'in_quad'), (5.4, (118, 0, 0), 'linear'), (8.6, (214, 0, 0), 'linear'), (12.4, (312, 0, 0), 'linear'), (16, (352, 0, 0), 'out_quad'), (21, (357, -8, 0), 'inout_sine'))
    c.wrap('hips', 20.9, (-360, 0, 0))
    c.ev([2, 'sound:taijutsu.whoosh_light'])
    return c


def migaru_tobikoshi():
    """跳び越し。頭の真上で逆さになり、相手のつむじを見下ろしてから、ひねって背へ降りる"""
    c = Clip('player/migaru_tobikoshi', 23, mask='full', fade=(.6, 4), air=True)
    c.key(0, G, hips_pos=(0, -7.4, -1.0), torso=(-18, 0, 0), chest=(-16, 0, 0), look=(14, 0, 0), arm_r=(-50, 0, 20), arm_l=(-50, 0, -20))
    c.key(2.4, A, lookw=(1,), hips_pos=(0, 1, 0), torso=(4, 0, 0), chest=(6, 0, 0), look=(10, 0, 0), arm_r=(150, 0, 26), forearm_r=(8, 0, 0), arm_l=(150, 0, -26), forearm_l=(8, 0, 0), leg_r=(62, 0, 5), shin_r=(-86, 0, 0), leg_l=(-26, 0, -4), shin_l=(-22, 0, 0), **FURL, ease='out_cubic')
    c.key(6, dict(A, lookw=(0,), head=(34, 0, 0), torso=(-6, 0, 0), chest=(-4, 0, 0), arm_r=(64, 0, 74), forearm_r=(10, 0, 0), arm_l=(64, 0, -74), forearm_l=(10, 0, 0), leg_r=(26, 0, 10), shin_r=(-56, 0, 0), leg_l=(6, 0, -10), shin_l=(-40, 0, 0), **FURL), hips_pos=(0, 2, 0), ease='inout_sine')
    c.key(10, dict(A, lookw=(0,), head=(40, 0, 0), torso=(4, 14, 0), chest=(6, 18, 0), arm_r=(80, 0, 84), forearm_r=(6, 0, 0), arm_l=(80, 0, -84), forearm_l=(6, 0, 0), leg_r=(14, 0, 14), shin_r=(-24, 0, 0), leg_l=(34, 0, -14), shin_l=(-66, 0, 0), **FURL), hips_pos=(0, 2, 0), ease='inout_sine')
    c.key(13.6, dict(TUCK, lookw=(0,), head=(0, 0, 0)), hips_pos=(0, 1, 0), ease='inout_sine')
    land(c, 17, 9.4, -16)
    c.set(17, 'out_quad', lookw=(1,), head=(0, 0, 0))
    c.key(23, END, lookw=(1,), head=(0, 0, 0), ease='inout_sine')
    turn(c, (0, (-14, 0, 0), 'linear'), (2.4, (-22, 0, 0), 'in_quad'), (6, (-128, -30, 0), 'linear'), (10, (-206, -120, 0), 'linear'), (13.6, (-308, -290, 0), 'linear'), (17, (-366, -360, 0), 'out_quad'), (23, (-363, -368, 0), 'inout_sine'))
    c.wrap('hips', 22.9, (360, 360, 0))
    c.ev([3, 'sound:taijutsu.whoosh_light'], [9, 'sound:taijutsu.whoosh_light'])
    return c


def migaru_shunpo():
    """瞬歩。踏み込んだ姿のまま消え、5 tick 目に、もう立ち終えた姿で現れる"""
    c = Clip('player/migaru_shunpo', 17, fade=(.4, 5))
    c.key(0, END, hips_pos=(0, -4, 0))
    c.key(3, G, hips=(-22, -14, 0), hips_pos=(0, -6.8, -3.4), torso=(-18, -4, 0), chest=(-14, -4, 0), look=(8, 0, 0), foot_r=(3.0, 0, -8.4, 0, 6), foot_l=(-3.0, 0, 7.4, -50, 12), arm_r=(-46, 0, 22), arm_l=(-46, 0, -22), ease='out_quad')
    c.key(4.9, G, hips=(-24, -14, 0), hips_pos=(0, -7.0, -3.8), torso=(-20, -4, 0), chest=(-15, -4, 0), look=(8, 0, 0), foot_r=(3.0, 0, -8.4, 0, 6), foot_l=(-3.0, 0, 7.4, -50, 12), arm_r=(-50, 0, 24), arm_l=(-50, 0, -24), ease='linear')
    c.key(5, G, hips=(4, 26, 0), hips_pos=(0, -5.4, 1.8), torso=(2, 10, 0), chest=(2, 14, 0), look=(-6, 0, 0), foot_r=(3.6, 0, -2.0, 0, 14), foot_l=(-3.6, 0, 4.4, -16, 26), arm_r=(18, 0, 30), arm_l=(-20, 0, -40), forearm_l=(26, 0, 0), ease='linear')
    c.key(9, G, hips=(0, 16, 0), hips_pos=(0, -3.0, 1.0), torso=(-2, 6, 0), chest=(-2, 8, 0), look=(-6, 0, 0), foot_r=(3.6, 0, -2.0, 0, 14), foot_l=(-3.6, 0, 4.4, -8, 26), arm_r=(12, 0, 16), arm_l=(-6, 0, -20), ease='out_cubic')
    c.key(17, END, ease='inout_sine')
    return c


def migaru_kuugeri():
    """空蹴り。跳び上がって膝を抱え、何も無い空を後ろ脚で蹴り、振りかぶった一打ごと斜めに落ちる。当たり 14"""
    c = Clip('player/migaru_kuugeri', 22, mask='full', fade=(.6, 4), air=True)
    c.key(0, G, hips=(-12, 0, 0), hips_pos=(0, -7.0, 0), torso=(-16, 0, 0), chest=(-12, 0, 0), look=(12, 0, 0), arm_r=(-46, 0, 20), arm_l=(-46, 0, -20))
    c.key(2.4, A, hips=(6, -20, 0), hips_pos=(0, 1, 0), torso=(8, -6, 0), chest=(10, -8, 0), look=(2, 0, 0), arm_r=(150, 0, 20), forearm_r=(20, 0, 0), arm_l=(130, 0, -30), forearm_l=(10, 0, 0), leg_r=(78, 0, 5), shin_r=(-100, 0, 0), leg_l=(-24, 0, -4), shin_l=(-24, 0, 0), **FURL, ease='out_cubic')
    c.key(6.6, dict(TUCK, torso=(-14, -10, 0), chest=(-10, -14, 0)), hips=(10, -44, 0), hips_pos=(0, 2, 0), look=(-14, 0, 0), arm_r=(140, 0, 34), forearm_r=(66, 0, 0), arm_l=(60, 0, -30), forearm_l=(40, 0, 0), ease='inout_sine')
    # 空を蹴る
    c.key(9, A, hips=(-34, -40, 0), hips_pos=(0, 1.4, -1), torso=(12, -12, 0), chest=(16, -16, 0), look=(-24, 0, 0), arm_r=(170, 0, 30), forearm_r=(44, 0, 0), arm_l=(96, 0, -20), forearm_l=(8, 0, 0), leg_r=(-34, 0, 5), shin_r=(-6, 0, 0), leg_l=(-26, 0, -6), shin_l=(-14, 0, 0), ankle_r=(-60, 0, 0), ankle_l=(-60, 0, 0), ease='out_expo')
    c.key(12.4, A, hips=(-30, -34, 0), hips_pos=(0, .6, -1), torso=(14, -12, 0), chest=(18, -16, 0), look=(-24, 0, 0), arm_r=(176, 0, 26), forearm_r=(50, 0, 0), arm_l=(100, 0, -14), forearm_l=(8, 0, 0), leg_r=(20, 0, 7), shin_r=(-50, 0, 0), leg_l=(-10, 0, -8), shin_l=(-40, 0, 0), **FURL, ease='linear')
    c.key(14, G, hips=(-14, 26, 0), hips_pos=(0, -9.6, -2.0), torso=(-18, 8, 0), chest=(-20, 10, 0), look=(0, 0, 0), arm_r=(34, 0, -12), forearm_r=(8, 0, 0), arm_l=(-40, 0, -44), forearm_l=(22, 0, 0), foot_r=(4.0, 0, -7.8, 0, 10), foot_l=(-3.8, 0, 6.8, -50, 18), knee_r=(20,), knee_l=(18,), ease='in_quad')
    c.key(17, G, hips=(-15, 30, 0), hips_pos=(0, -10.0, -2.0), torso=(-20, 9, 0), chest=(-22, 11, 0), look=(0, 0, 0), arm_r=(22, 0, -18), forearm_r=(6, 0, 0), arm_l=(-44, 0, -48), forearm_l=(20, 0, 0), foot_r=(4.0, 0, -7.8, 0, 10), foot_l=(-3.8, 0, 6.8, -50, 18), knee_r=(20,), knee_l=(18,), ease='out_sine')
    c.key(22, END, hips_pos=(0, -4, 0), ease='inout_sine')
    c.ev([14, 'hit'], [9, 'sound:taijutsu.whoosh_heavy'], [12.4, 'sound:taijutsu.whoosh_blade'])
    return c


def migaru_kuu_noboru():
    """空中戦へ。片膝を高く、体を一本の矢にして昇る"""
    c = Clip('player/migaru_kuu_noboru', 14, mask='full', fade=(.6, 3), air=True)
    c.key(0, G, hips=(-10, 0, 0), hips_pos=(0, -8.0, 0), torso=(-18, 0, 0), chest=(-16, 0, 0), look=(24, 0, 0), arm_r=(-54, 0, 20), arm_l=(-54, 0, -20))
    c.key(2.2, A, hips=(-16, 0, 0), hips_pos=(0, 1, 0), torso=(8, 0, 0), chest=(12, 0, 0), look=(34, 0, 0), arm_r=(-34, 0, 40), forearm_r=(12, 0, 0), arm_l=(-40, 0, -40), forearm_l=(12, 0, 0), leg_r=(84, 0, 5), shin_r=(-112, 0, 0), leg_l=(-20, 0, -4), shin_l=(-12, 0, 0), **FURL, ease='out_expo')
    c.key(9, A, hips=(-6, 30, 0), hips_pos=(0, 1, 0), torso=(4, 10, 0), chest=(6, 16, 0), look=(10, 0, 0), arm_r=(40, 0, -30), forearm_r=(60, 0, 0), arm_l=(-20, 0, -60), forearm_l=(16, 0, 0), leg_r=(66, 0, 8), shin_r=(-92, 0, 0), leg_l=(6, 0, -8), shin_l=(-56, 0, 0), **FURL, ease='inout_sine')
    c.key(14, A, hips=(-6, 34, 0), hips_pos=(0, 1, 0), torso=(4, 11, 0), chest=(6, 18, 0), look=(8, 0, 0), arm_r=(40, 0, -34), forearm_r=(64, 0, 0), arm_l=(-20, 0, -64), forearm_l=(16, 0, 0), leg_r=(60, 0, 8), shin_r=(-88, 0, 0), leg_l=(10, 0, -8), shin_l=(-62, 0, 0), **FURL, ease='linear')
    return c


FLOAT = dict(leg_r=(56, 0, 9), shin_r=(-84, 0, 0), leg_l=(4, 0, -10), shin_l=(-58, 0, 0), **FURL)


def migaru_kuu_1():
    """空中の一合: 体ごと一回りして横に薙ぐ。当たり 7"""
    c = Clip('player/migaru_kuu_1', 14, mask='full', fade=(1, 3), air=True)
    c.key(0, dict(A, **FLOAT), hips=(-6, 30, 0), look=(4, 0, 0), torso=(0, 10, 0), chest=(2, 16, 0), arm_r=(40, 0, -30), forearm_r=(60, 0, 0), arm_l=(-20, 0, -60))
    c.key(3.6, dict(A, **TUCK), lookw=(0,), torso=(-10, 0, 0), chest=(-8, 0, 0), arm_r=(70, 0, -20), forearm_r=(70, 0, 0), arm_l=(50, 0, 10), forearm_l=(60, 0, 0), leg_r=(80, 0, 6), shin_r=(-110, 0, 0), leg_l=(40, 0, -6), shin_l=(-90, 0, 0), ease='inout_sine')
    c.key(7, dict(A, **FLOAT), lookw=(1,), torso=(-4, -10, 0), chest=(-4, -20, 0), look=(0, 0, 0), arm_r=(84, 0, 56), forearm_r=(6, 0, 0), arm_l=(-30, 0, -70), forearm_l=(14, 0, 0), leg_r=(30, 0, 14), shin_r=(-40, 0, 0), leg_l=(-20, 0, -14), shin_l=(-30, 0, 0), ease='out_quad')
    c.key(10, dict(A, **FLOAT), lookw=(1,), torso=(-4, -14, 0), chest=(-4, -26, 0), look=(0, 0, 0), arm_r=(70, 0, 88), forearm_r=(6, 0, 0), arm_l=(-34, 0, -76), forearm_l=(14, 0, 0), ease='out_sine')
    c.key(14, dict(A, **FLOAT), lookw=(1,), look=(0, 0, 0), arm_r=(30, 0, 50), arm_l=(-20, 0, -60), ease='inout_sine')
    turn(c, (0, (-6, 30, 0), 'linear'), (3.6, (-14, -120, 0), 'in_quad'), (7, (-10, -350, 0), 'linear'), (10, (-6, -384, 0), 'out_quad'), (14, (-4, -376, 0), 'inout_sine'))
    c.wrap('hips', 13.9, (0, 360, 0))
    c.ev([7, 'hit'])
    return c


def migaru_kuu_2():
    """空中の二合: 仰け反って下から斬り上げる。当たり 7"""
    c = Clip('player/migaru_kuu_2', 14, mask='full', fade=(1, 3), air=True)
    c.key(0, dict(A, **FLOAT), hips=(-4, -16, 0), look=(0, 0, 0), arm_r=(40, 0, 70), arm_l=(-10, 0, -50))
    c.key(4, dict(A, **FLOAT), hips=(-34, -46, 0), torso=(-14, -14, 0), chest=(-14, -20, 0), look=(10, 0, 0), arm_r=(-44, 0, 34), forearm_r=(24, 0, 0), arm_l=(70, 0, -20), forearm_l=(20, 0, 0), leg_r=(92, 0, 8), shin_r=(-120, 0, 0), leg_l=(70, 0, -8), shin_l=(-120, 0, 0), ease='inout_sine')
    c.key(7, dict(A, **FLOAT), hips=(20, 18, 0), torso=(12, 8, 0), chest=(16, 14, 0), look=(4, 0, 0), arm_r=(128, 0, -6), forearm_r=(4, 0, 0), arm_l=(-30, 0, -60), forearm_l=(14, 0, 0), leg_r=(-10, 0, 9), shin_r=(-24, 0, 0), leg_l=(-26, 0, -9), shin_l=(-20, 0, 0), ease='in_quad')
    c.key(9.4, dict(A, **FLOAT), hips=(28, 26, 0), torso=(14, 10, 0), chest=(18, 18, 0), look=(4, 0, 0), arm_r=(168, 0, 6), forearm_r=(4, 0, 0), arm_l=(-36, 0, -66), forearm_l=(14, 0, 0), leg_r=(-6, 0, 9), shin_r=(-40, 0, 0), leg_l=(-20, 0, -9), shin_l=(-40, 0, 0), ease='out_cubic')
    c.key(14, dict(A, **FLOAT), look=(0, 0, 0), arm_r=(60, 0, 40), arm_l=(-20, 0, -60), ease='inout_sine')
    c.ev([7, 'hit'])
    return c


def migaru_kuu_3():
    """空中の締め: 前へ一回転し、踵と刃を一緒に真下へ落とす。当たり 7"""
    c = Clip('player/migaru_kuu_3', 16, mask='full', fade=(1, 3), air=True)
    c.key(0, dict(A, **FLOAT), look=(0, 0, 0), arm_r=(110, 0, 30), arm_l=(80, 0, -30))
    c.key(3.6, dict(TUCK, lookw=(0,)), arm_r=(150, 0, 10), forearm_r=(50, 0, 0), arm_l=(120, 0, -10), ease='inout_sine')
    c.key(7, dict(A, lookw=(1,)), look=(-34, 0, 0), torso=(-20, 0, 0), chest=(-22, 0, 0), arm_r=(56, 0, -8), forearm_r=(2, 0, 0), arm_l=(20, 0, -40), forearm_l=(14, 0, 0), leg_r=(70, 0, 5), shin_r=(-6, 0, 0), ankle_r=(20, 0, 0), leg_l=(-26, 0, -6), shin_l=(-70, 0, 0), ankle_l=(-34, 0, 0), ease='in_quad')
    c.key(10, dict(A, lookw=(1,)), look=(-36, 0, 0), torso=(-26, 0, 0), chest=(-26, 0, 0), arm_r=(18, 0, 6), forearm_r=(2, 0, 0), arm_l=(-30, 0, -60), forearm_l=(14, 0, 0), leg_r=(36, 0, 6), shin_r=(-10, 0, 0), ankle_r=(0, 0, 0), leg_l=(-30, 0, -8), shin_l=(-60, 0, 0), ankle_l=(-34, 0, 0), ease='out_cubic')
    c.key(16, dict(A, **FLOAT, lookw=(1,)), look=(-20, 0, 0), arm_r=(20, 0, 40), arm_l=(-20, 0, -60), ease='inout_sine')
    turn(c, (0, (0, 0, 0), 'linear'), (3.6, (-130, 0, 0), 'in_quad'), (7, (-374, 0, 0), 'linear'), (10, (-392, 0, 0), 'out_quad'), (16, (-366, 0, 0), 'inout_sine'))
    c.wrap('hips', 15.9, (360, 0, 0))
    c.ev([7, 'hit'])
    return c


def migaru_kuu_ochiru():
    """落ちて、降りる。袖が上へ流れ、9 tick 目に片膝で受け、ゆっくり立つ"""
    c = Clip('player/migaru_kuu_ochiru', 26, mask='full', fade=(2, 5), air=True)
    c.key(0, dict(A, **FLOAT), look=(-16, 0, 0), arm_r=(30, 0, 70), arm_l=(20, 0, -80))
    c.key(6, dict(A, **FLOAT), hips=(4, 0, 0), look=(-24, 0, 0), torso=(4, 0, 0), chest=(6, 0, 0), arm_r=(40, 0, 118), forearm_r=(16, 0, 0), arm_l=(30, 0, -122), forearm_l=(16, 0, 0), leg_r=(40, 0, 9), shin_r=(-50, 0, 0), leg_l=(16, 0, -10), shin_l=(-40, 0, 0), ease='inout_sine')
    land(c, 9, 10.0, 12)
    c.key(15, G, hips=(-10, 12, 0), hips_pos=(0, -10.2, 1.0), torso=(-18, 4, 0), chest=(-18, 5, 0), look=(4, 0, 0), foot_r=(4.4, 0, -4.6, 0, 16), foot_l=(-3.8, 0, 5.2, -40, 24), knee_r=(22,), knee_l=(20,), arm_r=(-26, 0, 34), forearm_r=(24, 0, 0), arm_l=(60, 0, -10), forearm_l=(12, 0, 0), ease='out_sine')
    c.key(26, END, ease='inout_sine')
    return c


def migaru_uke():
    """受け。得物を体の前へ立て、足の裏で地を押す。押されて半歩さがるだけ"""
    c = Clip('player/migaru_uke', 13, fade=(.5, 5))
    K = dict(foot_r=(4.6, 0, -4.6, 0, 16), foot_l=(-4.6, 0, 5.0, 0, 28), knee_r=(14,), knee_l=(14,))
    P = dict(arm_r=(70, 0, -20), forearm_r=(70, 0, 0), arm_l=(74, 0, 22), forearm_l=(66, 0, 0))
    c.key(0, dict(G, **K, **P), hips=(-6, 10, 0), hips_pos=(0, -4.4, -1.0), torso=(-8, 4, 0), chest=(-6, 4, 0), look=(-4, 0, 0))
    c.key(1.6, dict(G, **K, **P), hips=(6, 16, 0), hips_pos=(0, -6.2, 2.8), torso=(6, 6, 0), chest=(8, 8, 0), look=(-6, 0, 0), arm_r=(60, 0, -16), forearm_r=(86, 0, 0), arm_l=(64, 0, 18), forearm_l=(82, 0, 0), ease='out_expo')
    c.key(7, dict(G, **K, **P), hips=(-6, 10, 0), hips_pos=(0, -5.0, .2), torso=(-8, 4, 0), chest=(-8, 4, 0), look=(-4, 0, 0), ease='inout_sine')
    c.key(13, END, ease='inout_sine')
    return c


def migaru_suki():
    """息切れ。片手を膝に突き、肩で二つ息をする。この間は打てば通る"""
    c = Clip('player/migaru_suki', 26, fade=(1.5, 5))
    K = dict(foot_r=(4.0, 0, -4.2, 0, 14), foot_l=(-3.6, 0, 3.8, -8, 24), knee_r=(14,), knee_l=(12,))
    lo = dict(G, **K, arm_r=(-4, 0, 24), forearm_r=(16, 0, 0), arm_l=(44, 0, -6), forearm_l=(22, 0, 0))
    c.key(0, dict(G, **K), hips=(-8, 10, 0), hips_pos=(1.0, -5.0, .6), torso=(-12, 4, 4), chest=(-12, 4, 5), look=(-14, 0, 6))
    for t, k in ((4, 1.0), (9, .55), (14, 1.0), (19, .6)):
        c.key(t, lo, hips=(-16, 14, 0), hips_pos=(.8, -6.8 - .8 * k, .4), torso=(-14 - 5 * k, 5, 3), chest=(-14 - 7 * k, 6, 4), look=(-24 - 5 * k, 0, 6 * k), arm_r=(-4, 0, 24 + 6 * (1 - k)), ease='inout_sine')
    c.key(26, END, ease='inout_sine')
    return c


def clips():
    c = [mikiri('mikiri_r', 1), mikiri('mikiri_l', -1), sokuten('sokuten_l', 1), sokuten('sokuten_r', -1)]
    c += [f() for f in (migaru_hajiki, migaru_tobinoki, migaru_bakuten, migaru_tobikoshi, migaru_shunpo, migaru_kuugeri, migaru_kuu_noboru, migaru_kuu_1, migaru_kuu_2, migaru_kuu_3, migaru_kuu_ochiru, migaru_uke, migaru_suki)]
    return {x.path.split('/')[-1]: x for x in c}
