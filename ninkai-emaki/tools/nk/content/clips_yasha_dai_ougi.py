"""鐘の大鐘坊の奥義の動き。重い物ほど、足が先に決まり、腰が後から引き、腕は最後に来る。
独楽鐘 dai_koma_* / 木霊呑み dai_kodama_* / 地太鼓 dai_jidai_* / 七重塔 dai_nanae_* / 鯨音 dai_geion_*"""
import math

from ..anim import Clip
from ..ken import A, B, lift
from .clips_yasha_dai import ASHI, ASHI2, ASHI3, HIRA, KN

MARU = dict(arm_r=(34, 0, 24), forearm_r=(80, 0, 0), arm_l=(20, 0, -14), forearm_l=(60, 0, 0))      # 素に戻る腕
DAKU = dict(arm_r=(82, 0, 16), forearm_r=(26, 0, -30), arm_l=(82, 0, -16), forearm_l=(26, 0, 30))   # 前に抱えた大きな物を両脇から挟む
HARU = dict(foot_r=(9.6, 0, 0, 0, 34), foot_l=(-9.6, 0, 0, 0, 34), knee_r=(24,), knee_l=(24,))       # 鐘の口の縁に、またいで立つ
SORA = dict(footw_r=(0,), footw_l=(0,))
TSUCHI = dict(footw_r=(1,), footw_l=(1,))


def Z(turn, *a, **k):
    """体の向き B に、腰から丸ごとの縦の回転（度。負で前へ）を足す"""
    d = B(*a, **k)
    d['hips'] = d['hips'] + A(turn, 0, 0)
    return d


# ---------------------------------------------------------------- 独楽鐘
def dai_koma_maku():
    """鐘を前へ抱え、鎖を三度巻きつけ、腰ごと後ろへ溜めて放り、引き紐をちぎるほど引く。それから山が跳び、縁に乗る（50）"""
    c = Clip('player/dai_koma_maku', 62, fade=(3, 6))
    c.set(0, look=(0, 0, 0), arm_r=(60, 0, 10), forearm_r=(90, 0, 0), arm_l=(60, 0, -10), forearm_l=(90, 0, 0), **ASHI, **KN, **TSUCHI, leg_r=(0, 0, 0), leg_l=(0, 0, 0), shin_r=(0, 0, 0), shin_l=(0, 0, 0), **B(0, 6, 0, 4.0, -1.0))
    c.set(6, 'out_back', look=(6, 0, 0), arm_l=(84, 0, -14), forearm_l=(28, 0, 30), arm_r=(110, 0, 30), forearm_r=(60, 0, 0), **B(-14, 10, 4, 6.0, -1.6))
    # 右腕が大きく輪を描いて、鎖を胴へ巻く。巻くごとに速く
    t = 6.0
    for i, d in enumerate((2.3, 2.1, 1.9, 1.7, 1.5, 1.4, 1.3, 1.2, 1.1, 1.0, 1.0, 1.0)):
        t += d
        a = math.tau * (i + 1) / 4
        s, z = math.sin(a), math.cos(a)
        c.set(t, 'inout_sine', arm_r=(84 + 46 * z, 0, 14 + 34 * s), forearm_r=(46 - 24 * z, 0, 0), look=(4 * z, 10 * s, 0), **B(-14 + 14 * s, 6 * z, 5 * s, 6.4 - .8 * z, -1.4))
    # 溜め: 右へ深くひねり、尻が後ろへ落ちる
    c.set(24.4, 'inout_sine', look=(6, 38, 0), arm_r=(20, 0, 60), forearm_r=(30, 0, 0), arm_l=(70, 0, 34), forearm_l=(40, 0, 0), foot_r=(5.8, 0, 2.6, 0, 40), foot_l=(-5.2, 0, -3.4, 0, 16), **B(-74, 14, 10, 9.6, -3.4))
    # 放る
    c.set(27.2, 'in_expo', look=(-6, -20, 0), arm_r=(100, 0, -20), forearm_r=(4, 0, 0), arm_l=(40, 0, -60), forearm_l=(30, 0, 0), foot_r=(5.4, 0, -7.6, 0, 10), foot_l=(-5.4, 0, 5.4, -30, 32), **B(52, -30, -8, 7.4, 5.4))
    c.set(30, 'out_quad', **B(60, -36, -10, 8.0, 6.0))
    # 引き紐
    c.set(34, 'inout_sine', look=(-4, -10, 0), arm_r=(94, 0, -14), **B(48, -30, -6, 7.6, 5.0))
    c.set(36.6, 'in_expo', look=(10, 24, 0), arm_r=(-52, 0, 44), forearm_r=(110, 0, 0), arm_l=(70, 0, -20), forearm_l=(20, 0, 0), **B(-60, 16, 8, 9.0, -1.4))
    # 膝を沈めて、跳ぶ
    c.set(38.6, 'out_quad', look=(16, 0, 0), arm_r=(-40, 0, 40), arm_l=(-40, 0, -40), forearm_r=(30, 0, 0), forearm_l=(30, 0, 0), **TSUCHI, leg_r=(0, 0, 0), leg_l=(0, 0, 0), shin_r=(0, 0, 0), shin_l=(0, 0, 0), **B(0, -30, 0, 11.4, 0))
    c.set(40.4, 'out_expo', look=(26, 0, 0), arm_r=(166, 0, -34), forearm_r=(10, 0, 0), arm_l=(166, 0, 34), forearm_l=(10, 0, 0), **SORA, leg_r=(-14, 0, 12), shin_r=(-24, 0, 0), leg_l=(24, 0, -12), shin_l=(-60, 0, 0), **B(0, 14, 0, 0, 0))
    c.set(45, 'inout_sine', look=(-20, 0, 0), arm_r=(24, 0, 112), arm_l=(24, 0, -112), leg_r=(66, 0, 30), shin_r=(-96, 0, 0), leg_l=(66, 0, -30), shin_l=(-96, 0, 0), **B(0, -10, 0, 0, 0))
    c.set(49.4, 'inout_sine', look=(-30, 0, 0), **TSUCHI, **HARU)
    c.set(50, 'in_quad', arm_r=(16, 0, 70), forearm_r=(20, 0, 0), arm_l=(16, 0, -70), forearm_l=(20, 0, 0), **B(0, -24, 0, 10.4, 0))
    c.set(55, 'out_back', look=(8, 0, 0), arm_r=(8, 0, 98), forearm_r=(14, 0, 0), arm_l=(8, 0, -98), forearm_l=(14, 0, 0), **B(0, 4, 0, 6.0, 0))
    c.set(62, 'inout_sine', look=(10, 0, 0), **B(0, 8, 0, 5.6, 0))
    lift(c)
    c.ev([.5, 'dai:kara'], [4, 'sound:yasha.dai.kusari'], [13, 'sound:yasha.dai.kusari'], [20, 'sound:yasha.dai.kusari'], [36, 'sound:yasha.dai.koma_himo'], [40, 'fx:core/land_dust@root'])
    return c


def dai_koma_noru():
    """独楽の上。両腕を翼のように張り、回る下から逃げる腰を、膝で受け続ける。時々のけぞって笑う"""
    c = Clip('player/dai_koma_noru', 48, loop='loop', fade=(3, 3))
    n = 12
    for i in range(n + 1):
        a = math.tau * i / n
        s, z = math.sin(2 * a), math.cos(2 * a)
        w = math.sin(a)
        c.set(48 * i / n, 'inout_sine', look=(6 + 8 * w, 8 * s, 5 * z), arm_r=A(8 + 14 * s, 0, 88 + 14 * z), forearm_r=(16 + 10 * z, 0, 0), arm_l=A(8 - 14 * s, 0, -88 + 14 * z), forearm_l=(16 - 10 * z, 0, 0),
              hips=A(-4 + 3 * z, 10 * s, 7 * z), torso=A(2, -6 * s, -6 * z), chest=A(4 + 6 * w, -4 * s, -6 * z), hips_pos=A(1.6 * s, -6.0 - .8 * z * z, .8 * z))
    c.set(0, **HARU)
    c.ev([0, 'dai:kara'])
    return c


def dai_koma_oriru():
    """独楽を蹴って跳び、宙で前へ一回転、大の字から尻ごと踏み潰す。24 tick で着地"""
    c = Clip('player/dai_koma_oriru', 62, fade=(3, 8))
    c.set(0, look=(0, 0, 0), arm_r=(10, 0, 84), forearm_r=(20, 0, 0), arm_l=(10, 0, -84), forearm_l=(20, 0, 0), **HARU, **TSUCHI, leg_r=(0, 0, 0), leg_l=(0, 0, 0), shin_r=(0, 0, 0), shin_l=(0, 0, 0), **B(0, -6, 0, 6.0, 0))
    c.set(7, 'inout_sine', look=(10, 0, 0), arm_r=(-50, 0, 40), arm_l=(-50, 0, -40), **TSUCHI, **B(0, -40, 0, 11.0, 0))
    c.set(10, 'out_expo', look=(20, 0, 0), arm_r=(164, 0, -34), forearm_r=(20, 0, 0), arm_l=(164, 0, 34), forearm_l=(20, 0, 0), **SORA, leg_r=(-10, 0, 16), shin_r=(-30, 0, 0), leg_l=(-10, 0, -16), shin_l=(-30, 0, 0), **B(0, 12, 0, 0, 0))
    # 膝を抱えて、回る
    c.set(13, 'in_quad', look=(-30, 0, 0), arm_r=(70, 0, 10), forearm_r=(80, 0, 0), arm_l=(70, 0, -10), forearm_l=(80, 0, 0), leg_r=(110, 0, 12), shin_r=(-120, 0, 0), leg_l=(110, 0, -12), shin_l=(-120, 0, 0), **Z(-90, 0, -40, 0, 0, 0))
    c.set(18, 'linear', look=(-20, 0, 0), arm_r=(30, 0, 90), forearm_r=(30, 0, 0), arm_l=(30, 0, -90), forearm_l=(30, 0, 0), leg_r=(80, 0, 30), shin_r=(-90, 0, 0), leg_l=(80, 0, -30), shin_l=(-90, 0, 0), **Z(-300, 0, -16, 0, 0, 0))
    c.set(21, 'out_quad', look=(-26, 0, 0), arm_r=(10, 0, 124), arm_l=(10, 0, -124), **Z(-360, 0, 0, 0, 0, 0))
    c.set(23.4, 'linear', **TSUCHI, foot_r=(6.4, 0, -3.0, 0, 34), foot_l=(-6.4, 0, -3.0, 0, 34))
    c.set(24, 'in_quad', look=(-16, 0, 0), arm_r=(24, 0, 62), forearm_r=(30, 0, 0), arm_l=(24, 0, -62), forearm_l=(30, 0, 0), **Z(-360, 0, -28, 0, 11.8, 0))
    c.set(38, 'inout_sine', look=(-10, 0, 0), **Z(-360, 0, -32, 0, 11.4, 0))
    c.set(62, 'inout_sine', look=(0, 0, 0), **MARU, foot_r=(5.0, 0, -2.6, 0, 22), foot_l=(-5.2, 0, 2.6, 0, 30), **Z(-360, -8, -8, 0, 4.4, .4))
    c.ev([24, 'hit'], [.5, 'dai:kara'], [50, 'dai:tsuchi'])
    return c


ALL = [dai_koma_maku, dai_koma_noru, dai_koma_oriru]


def clips():
    return {f.__name__: f() for f in ALL}


# ---------------------------------------------------------------- 返し

def dai_ishiatama():
    """石頭。両腕を開いてのけぞり、額から落ちる。11 tick で当たる"""
    c = Clip('player/dai_ishiatama', 38, fade=(2, 7))
    c.set(0, look=(6, 0, 0), **MARU, **ASHI, **KN, **B(0, 4, 0, 4.0, -.6))
    c.set(6, 'out_quad', look=(40, 0, 0), arm_r=(-20, 0, 74), forearm_r=(40, 0, 0), arm_l=(-20, 0, -74), forearm_l=(40, 0, 0), **B(0, 32, 0, 5.0, -3.4))
    c.set(8.6, 'linear', look=(43, 0, 0), **B(0, 35, 0, 5.4, -3.8))
    c.set(11, 'in_expo', look=(-40, 0, 0), arm_r=(-60, 0, 34), forearm_r=(30, 0, 0), arm_l=(-60, 0, -34), forearm_l=(30, 0, 0), foot_r=(5.4, 0, -8.2, 0, 14), **B(0, -62, 0, 9.4, 6.2))
    c.set(13, 'out_quad', **B(0, -66, 0, 9.8, 6.6))
    c.set(20, 'inout_sine', look=(-34, 0, 0), **B(0, -60, 0, 9.4, 6.0))
    c.set(38, 'inout_sine', look=(0, 0, 0), **MARU, **ASHI, **B(-8, -8, 0, 4.4, .4))
    lift(c)
    c.ev([1, 'dai:kara'], [10.5, 'fx:core/step_dust@root'], [11, 'hit'], [36, 'dai:tsuchi'])
    return c


def dai_hataku():
    """鐘ばたき。右へ深くひねって溜め、前へ折れたまま一回り。背の鐘が、頭の高さを走る。11〜17 tick"""
    c = Clip('player/dai_hataku', 44, fade=(2, 8))
    c.set(0, look=(0, 0, 0), **MARU, **HIRA, **B(0, -4, 0, 4.0, 0))
    c.set(7, 'out_quad', look=(10, 34, 0), arm_r=(20, 0, 70), forearm_r=(20, 0, 0), arm_l=(60, 0, 40), forearm_l=(50, 0, 0), **B(-52, -16, 0, 8.4, 0))
    c.set(9.6, 'linear', **B(-58, -20, 0, 9.0, 0))

    def turn(t, e, y, p, s):
        c.set(t, e, hips=A(p * .3, y, 0), torso=A(p * .3, 0, 0), chest=A(p * .4, 0, 0), hips_pos=A(0, -s, 0))
    turn(9.6, 'linear', -44, -20, 9.0)
    for t, y in ((11, -10), (12, 50), (13, 116), (14, 180), (15, 240), (16, 292), (17, 330), (19, 358)):
        turn(t, 'linear' if t > 11 else 'in_quad', y, -46, 7.0)
    c.set(11, 'in_quad', arm_r=(10, 0, 92), forearm_r=(8, 0, 0), arm_l=(10, 0, -92), forearm_l=(8, 0, 0), look=(0, 0, 0), foot_r=(5.6, 0, 0, 0, 24), foot_l=(-5.6, 0, 0, 0, 24), footw_r=(1,), footw_l=(1,), leg_r=(6, 0, 14), leg_l=(6, 0, -14), shin_r=(-34, 0, 0), shin_l=(-34, 0, 0))
    c.set(12, 'linear', footw_r=(0,), footw_l=(0,), lookw=(0,))
    c.set(17, 'linear', footw_r=(0,), footw_l=(0,), lookw=(0,))
    c.set(20, 'out_quad', footw_r=(1,), footw_l=(1,), lookw=(1,), foot_r=(6.4, 0, 0, 0, 34), foot_l=(-6.4, 0, 0, 0, 34))
    turn(24, 'out_quad', 372, -26, 9.0)
    c.set(30, 'inout_sine', look=(-6, 14, 6), arm_r=(24, 0, 50), forearm_r=(20, 0, 0), arm_l=(24, 0, -50), forearm_l=(20, 0, 0))
    turn(30, 'inout_sine', 364, -20, 8.4)
    c.set(44, 'inout_sine', look=(0, 0, 0), **MARU, **ASHI)
    turn(44, 'inout_sine', 360, -8, 4.4)
    c.ev([1, 'dai:kara'], [11, 'hit'], [19.5, 'fx:core/land_dust@root'], [42, 'dai:tsuchi'])
    return c


def dai_haratsuzumi():
    """腹鼓。腹を突き出し、両の掌で二つ打つ。10 と 19 tick。打つたびに腹が波打って、顔が笑う"""
    c = Clip('player/dai_haratsuzumi', 42, fade=(2, 8))
    c.set(0, look=(0, 0, 0), **MARU, **HIRA, **B(0, -4, 0, 3.0, 0))
    hiraki = dict(arm_r=(6, 0, 78), forearm_r=(46, 0, 0), arm_l=(6, 0, -78), forearm_l=(46, 0, 0))
    utsu = dict(arm_r=(30, 0, 10), forearm_r=(84, 0, 34), arm_l=(30, 0, -10), forearm_l=(84, 0, -34))
    c.set(6, 'out_quad', look=(18, 0, 6), **hiraki, **B(0, 18, 0, 3.0, 2.4))
    c.set(8, 'linear', **B(0, 20, 0, 3.2, 2.8))
    c.set(10, 'in_expo', look=(-4, 0, 0), **utsu, **B(0, -10, 0, 7.4, -1.6))
    c.set(15, 'out_quad', look=(20, 0, -6), **hiraki, **B(0, 20, 0, 3.4, 2.8))
    c.set(17, 'linear', **B(0, 21, 0, 3.4, 3.0))
    c.set(19, 'in_expo', look=(-6, 0, 0), **utsu, **B(0, -14, 0, 8.4, -2.0))
    c.set(27, 'out_back', look=(16, 0, 0), arm_r=(34, 0, 40), forearm_r=(50, 0, 0), arm_l=(34, 0, -40), forearm_l=(50, 0, 0), **B(0, 10, 0, 4.0, .6))
    c.set(42, 'inout_sine', look=(0, 0, 0), **MARU, **ASHI, **B(-8, -8, 0, 4.4, .4))
    c.ev([1, 'dai:kara'], [9.8, 'sound:yasha.dai.kashiwa'], [18.8, 'sound:yasha.dai.kashiwa'], [40, 'dai:tsuchi'])
    return c


ALL += [dai_ishiatama, dai_hataku, dai_haratsuzumi]
