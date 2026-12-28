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


# ---------------------------------------------------------------- 木霊呑み

KATSU = dict(arm_r=(104, 0, 20), forearm_r=(34, 0, -24), arm_l=(96, 0, -22), forearm_l=(40, 0, 24))   # 肩の鐘を、下と横から支える


def dai_kodama_katsugu():
    """背の鐘を前へ回し、口を相手に向けて担ぐ。腰を割って、腹をへこませる。50 tick"""
    c = Clip('player/dai_kodama_katsugu', 90, fade=(3, 5))
    c.set(0, look=(0, 0, 0), **MARU, **ASHI, **KN, **B(0, -4, 0, 4.0, 0))
    c.set(4, 'inout_sine', arm_r=(150, 0, -40), forearm_r=(70, 0, 0), arm_l=(60, 0, -30), forearm_l=(50, 0, 0), **B(-26, 8, 6, 6.4, -1.4))
    c.set(11, 'out_back', look=(4, 0, 0), **KATSU, foot_r=(6.0, 0, 3.4, 0, 40), foot_l=(-5.6, 0, -5.4, 0, 14), **B(-10, -14, 0, 7.6, -.6))
    c.set(18, 'inout_sine', **B(-10, -10, 0, 7.0, -.8))
    # 息を吐き切る
    c.set(34, 'inout_sine', look=(-8, 0, 0), **B(-8, -26, 0, 9.2, 0))
    c.set(48, 'inout_sine', look=(6, 0, 0), **B(-10, -4, 0, 7.4, -1.6))
    c.set(90, 'inout_sine', **B(-10, -2, 0, 7.4, -1.8))
    lift(c)
    c.ev([1, 'dai:kara'], [3, 'sound:yasha.dai.kusari'], [11, 'sound:yasha.dai.suwaru'], [11, 'fx:core/step_dust@root'])
    return c


def dai_kodama_suu():
    """吸う。腹が風船のように膨らみ、体が後ろへ反っていく。一巡 28 tick"""
    c = Clip('player/dai_kodama_suu', 28, loop='loop', fade=(4, 4))
    c.set(0, look=(8, 0, 0), forearm_r=(34, 0, -24), forearm_l=(40, 0, 24), foot_r=(6.0, 0, 3.4, 0, 40), foot_l=(-5.6, 0, -5.4, 0, 14), **KN)
    for i in range(9):
        a = math.tau * i / 8
        s, z = math.sin(a), math.cos(a)
        c.set(28 * i / 8, 'inout_sine', hips=A(6 + 2 * z, -6, 0), torso=A(6 + 3 * z, -3, 1.5 * s), chest=A(10 - 4 * z, -3 + 2 * s, 0), hips_pos=A(.4 * s, -7.6 + .5 * z, -1.8), arm_r=A(104 + 4 * z, 0, 20 + 3 * s), arm_l=A(96 + 4 * z, 0, -22 - 3 * s))
    c.ev([0, 'dai:kara'])
    return c


def dai_kodama_kamae():
    """吐く前の構え。頬も腹もぱんぱん"""
    c = Clip('player/dai_kodama_kamae', 60, loop='hold', fade=(3, 4))
    c.set(0, look=(4, 0, 0), **KATSU, foot_r=(6.0, 0, 3.4, 0, 40), foot_l=(-5.6, 0, -5.4, 0, 14), **KN, **B(-10, 16, 0, 6.6, -2.6))
    c.set(60, 'inout_sine', **B(-10, 18, 0, 6.8, -2.8))
    c.ev([0, 'dai:kara'])
    return c


def dai_kodama_haku():
    """ひとつ吐く。鐘ごと前へ突き、反動で後ろへ戻る"""
    c = Clip('player/dai_kodama_haku', 14, loop='hold', fade=(.6, 3))
    f = dict(foot_r=(6.0, 0, 3.4, 0, 40), foot_l=(-5.6, 0, -5.4, 0, 14))
    c.set(0, look=(-4, 0, 0), arm_r=(112, 0, 14), forearm_r=(8, 0, -10), arm_l=(108, 0, -16), forearm_l=(12, 0, 10), **f, **KN, **B(-10, -24, 0, 8.6, 2.6))
    c.set(3, 'out_quad', arm_r=(92, 0, 24), forearm_r=(50, 0, -26), arm_l=(86, 0, -26), forearm_l=(54, 0, 26), look=(10, 0, 4), **B(-10, 12, 0, 7.6, -3.4))
    c.set(14, 'inout_sine', look=(4, 0, 0), **KATSU, **B(-10, 16, 0, 6.6, -2.6))
    c.ev([0, 'dai:kara'])
    return c


def dai_kodama_oo():
    """家ほどの一つ。両足を踏み込み、体ごと吐き切って、膝に手をつく"""
    c = Clip('player/dai_kodama_oo', 60, fade=(.6, 8))
    c.set(0, look=(-10, 0, 0), arm_r=(116, 0, 10), forearm_r=(2, 0, -6), arm_l=(114, 0, -12), forearm_l=(4, 0, 6), foot_r=(6.0, 0, 5.0, -20, 40), foot_l=(-5.6, 0, -7.6, 0, 14), **KN, **B(-6, -40, 0, 10.0, 5.6))
    c.set(4, 'out_quad', look=(16, 0, 0), arm_r=(96, 0, 34), arm_l=(96, 0, -34), **B(-6, 14, 0, 7.0, -4.6))
    c.set(12, 'inout_sine', look=(-20, 0, 6), arm_r=(40, 0, 10), forearm_r=(20, 0, 0), arm_l=(40, 0, -10), forearm_l=(20, 0, 0), foot_r=(5.6, 0, 1.0, 0, 34), foot_l=(-5.6, 0, 0, 0, 26), **B(0, -46, 0, 8.4, -.6))
    for i in range(4):
        c.set(18 + 8 * i, 'inout_sine', look=(-22 + 8 * (i % 2), 0, 6 - 6 * (i % 2)), **B(0, -46 + 7 * (i % 2), 0, 8.4 - .8 * (i % 2), -.6))
    c.set(60, 'inout_sine', look=(0, 0, 0), **MARU, **ASHI, **B(-8, -8, 0, 4.4, .4))
    lift(c)
    c.ev([0, 'dai:kara'], [0, 'fx:core/land_dust@root'], [16, 'sound:yasha.dai.kodama_iki'], [56, 'dai:tsuchi'])
    return c


ALL += [dai_kodama_katsugu, dai_kodama_suu, dai_kodama_kamae, dai_kodama_haku, dai_kodama_oo]


# ---------------------------------------------------------------- 地太鼓

SHIKO = dict(foot_r=(8.2, 0, 0, 0, 46), foot_l=(-8.2, 0, 0, 0, 46), knee_r=(30,), knee_l=(30,))   # 四股の足


def dai_jidai_haru():
    """四股に割り、大きく柏手、両の掌を地へ。皮が張り切ると、膝をためて天へ跳ぶ（42）"""
    c = Clip('player/dai_jidai_haru', 130, loop='hold', fade=(3, 3))
    c.set(0, look=(0, 0, 0), **MARU, **ASHI, **KN, **TSUCHI, leg_r=(0, 0, 0), leg_l=(0, 0, 0), shin_r=(0, 0, 0), shin_l=(0, 0, 0), **B(0, -4, 0, 4.0, 0))
    c.set(6, 'out_back', look=(4, 0, 0), arm_r=(10, 0, 96), forearm_r=(10, 0, 0), arm_l=(10, 0, -96), forearm_l=(10, 0, 0), **SHIKO, **B(0, 2, 0, 8.6, 0))
    c.set(10, 'inout_sine', look=(10, 0, 0), arm_r=(-14, 0, 104), arm_l=(-14, 0, -104), **B(0, 12, 0, 8.0, -1.0))
    # 柏手
    c.set(12.4, 'in_expo', look=(-4, 0, 0), arm_r=(84, 0, -10), forearm_r=(14, 0, -14), arm_l=(84, 0, 10), forearm_l=(14, 0, 14), **B(0, -12, 0, 9.4, 1.0))
    c.set(16, 'linear', arm_r=(86, 0, -9), arm_l=(86, 0, 9), **B(0, -10, 0, 9.2, .8))
    # 天へ振りかぶって、地へ
    c.set(19.6, 'inout_sine', look=(26, 0, 0), arm_r=(168, 0, -30), forearm_r=(16, 0, 0), arm_l=(168, 0, 30), forearm_l=(16, 0, 0), **B(0, 18, 0, 6.0, -1.6))
    c.set(22, 'in_expo', look=(-30, 0, 0), arm_r=(74, 0, 22), forearm_r=(4, 0, 0), arm_l=(74, 0, -22), forearm_l=(4, 0, 0), **B(0, -66, 0, 12.4, 1.8))
    c.set(24, 'out_quad', **B(0, -70, 0, 12.8, 2.0))
    c.set(33, 'inout_sine', look=(-40, 0, 0), arm_r=(80, 0, 30), arm_l=(80, 0, -30), **B(0, -66, 0, 12.2, 1.6))
    # ためて、跳ぶ
    c.set(38, 'inout_sine', look=(20, 0, 0), arm_r=(-56, 0, 40), forearm_r=(20, 0, 0), arm_l=(-56, 0, -40), forearm_l=(20, 0, 0), **B(0, -44, 0, 12.6, 0))
    c.set(41, 'linear', **TSUCHI, **B(0, -48, 0, 13.0, 0))
    c.set(43, 'out_expo', look=(34, 0, 0), arm_r=(172, 0, -30), forearm_r=(8, 0, 0), arm_l=(172, 0, 30), forearm_l=(8, 0, 0), **SORA, leg_r=(-16, 0, 10), shin_r=(-20, 0, 0), leg_l=(-6, 0, -10), shin_l=(-44, 0, 0), **B(0, 12, 0, 0, 0))
    c.set(54, 'inout_sine', look=(10, 0, 0), arm_r=(20, 0, 118), forearm_r=(24, 0, 0), arm_l=(20, 0, -118), forearm_l=(24, 0, 0), leg_r=(74, 0, 38), shin_r=(-104, 0, 0), leg_l=(74, 0, -38), shin_l=(-104, 0, 0), **B(0, -8, 0, 0, 0))
    c.set(130, 'inout_sine', look=(-24, 0, 0), arm_r=(14, 0, 128), arm_l=(14, 0, -128), **B(0, -16, 0, 0, 0))
    lift(c)
    c.ev([.5, 'dai:kara'], [6, 'fx:core/step_dust@root'], [12.2, 'sound:yasha.dai.kashiwa'], [42, 'fx:core/land_dust@root'])
    return c


FUMI = dict(leg_r=(8, 0, 22), shin_r=(-8, 0, 0), leg_l=(8, 0, -22), shin_l=(-8, 0, 0))              # 踏み下ろす足


def dai_jidai_fumu():
    """落ちてくる。膝を抱えた体が伸びて、8 tick で両足が皮を打つ"""
    c = Clip('player/dai_jidai_fumu', 26, loop='hold', fade=(2, 2))
    c.set(0, look=(-24, 0, 0), arm_r=(14, 0, 128), forearm_r=(24, 0, 0), arm_l=(14, 0, -128), forearm_l=(24, 0, 0), leg_r=(84, 0, 38), shin_r=(-110, 0, 0), leg_l=(84, 0, -38), shin_l=(-110, 0, 0), **SORA, **B(0, -16, 0, 0, 0))
    c.set(5, 'inout_sine', arm_r=(10, 0, 146), arm_l=(10, 0, -146), **FUMI, **B(0, 4, 0, 0, 0))
    c.set(7.8, 'linear', **SHIKO, **TSUCHI)
    c.set(8, 'in_quad', look=(-10, 0, 0), arm_r=(24, 0, 60), forearm_r=(30, 0, 0), arm_l=(24, 0, -60), forearm_l=(30, 0, 0), **B(0, -20, 0, 11.6, 0))
    c.set(26, 'inout_sine', **B(0, -10, 0, 8.0, 0))
    return c


def dai_jidai_hane():
    """皮の上の一跳ね。沈んで、弾かれて、宙で大の字、24 で次の拍へ落ちる"""
    c = Clip('player/dai_jidai_hane', 24, loop='hold', fade=(.6, 1))
    c.set(0, look=(-8, 0, 0), arm_r=(24, 0, 60), forearm_r=(30, 0, 0), arm_l=(24, 0, -60), forearm_l=(30, 0, 0), **SHIKO, **TSUCHI, leg_r=(0, 0, 0), leg_l=(0, 0, 0), shin_r=(0, 0, 0), shin_l=(0, 0, 0), **B(0, -22, 0, 12.0, 0))
    c.set(2.4, 'out_quad', look=(12, 0, 0), **TSUCHI, **B(0, -14, 0, 9.0, 0))
    c.set(4, 'out_quad', arm_r=(160, 0, -40), arm_l=(160, 0, 40), forearm_r=(20, 0, 0), forearm_l=(20, 0, 0), **SORA, leg_r=(-10, 0, 14), shin_r=(-20, 0, 0), leg_l=(-10, 0, -14), shin_l=(-20, 0, 0), **B(0, 10, 0, 1.0, 0))
    c.set(12, 'inout_sine', look=(-10, 0, 0), arm_r=(10, 0, 112), arm_l=(10, 0, -112), leg_r=(66, 0, 44), shin_r=(-90, 0, 0), leg_l=(66, 0, -44), shin_l=(-90, 0, 0), **B(0, -6, 0, 0, 0))
    c.set(20, 'inout_sine', look=(-24, 0, 0), arm_r=(10, 0, 140), arm_l=(10, 0, -140), **FUMI, **B(0, 4, 0, 0, 0))
    c.set(23.6, 'linear', **SHIKO, **TSUCHI)
    c.set(24, 'in_quad', look=(-8, 0, 0), arm_r=(24, 0, 60), forearm_r=(30, 0, 0), arm_l=(24, 0, -60), forearm_l=(30, 0, 0), **B(0, -18, 0, 11.4, 0))
    return c


def dai_jidai_don():
    """最後の「どん」。高く跳び、宙で前へ二回り、36 で両足が皮を破る。腿まで嵌まり、もがいて、片足ずつ引き抜く"""
    c = Clip('player/dai_jidai_don', 100, fade=(.6, 8))
    c.set(0, look=(-8, 0, 0), arm_r=(24, 0, 60), forearm_r=(30, 0, 0), arm_l=(24, 0, -60), forearm_l=(30, 0, 0), **SHIKO, **TSUCHI, leg_r=(0, 0, 0), leg_l=(0, 0, 0), shin_r=(0, 0, 0), shin_l=(0, 0, 0), **B(0, -26, 0, 12.6, 0))
    c.set(3.4, 'out_quad', look=(20, 0, 0), **TSUCHI, **B(0, -20, 0, 10.6, 0))
    c.set(5, 'out_expo', arm_r=(170, 0, -30), arm_l=(170, 0, 30), forearm_r=(10, 0, 0), forearm_l=(10, 0, 0), **SORA, leg_r=(-14, 0, 12), shin_r=(-20, 0, 0), leg_l=(-14, 0, -12), shin_l=(-20, 0, 0), **B(0, 14, 0, 0, 0))
    ball = dict(arm_r=(70, 0, 10), forearm_r=(84, 0, 0), arm_l=(70, 0, -10), forearm_l=(84, 0, 0), leg_r=(112, 0, 14), shin_r=(-124, 0, 0), leg_l=(112, 0, -14), shin_l=(-124, 0, 0))
    c.set(12, 'in_quad', look=(-30, 0, 0), **ball, **Z(-90, 0, -36, 0, 0, 0))
    c.set(19, 'linear', **ball, **Z(-400, 0, -36, 0, 0, 0))
    c.set(27, 'out_quad', look=(-30, 0, 0), arm_r=(8, 0, 142), forearm_r=(10, 0, 0), arm_l=(8, 0, -142), forearm_l=(10, 0, 0), leg_r=(60, 0, 30), shin_r=(-96, 0, 0), leg_l=(60, 0, -30), shin_l=(-96, 0, 0), **Z(-720, 0, 10, 0, 0, 0))
    c.set(34, 'inout_sine', arm_r=(4, 0, 156), arm_l=(4, 0, -156), leg_r=(4, 0, 10), shin_r=(-6, 0, 0), leg_l=(4, 0, -10), shin_l=(-6, 0, 0), **Z(-720, 0, 6, 0, 0, 0))
    # 腿まで抜けた。足は皮の下
    c.set(36, 'in_quad', look=(-16, 0, 0), arm_r=(30, 0, 84), forearm_r=(20, 0, 0), arm_l=(30, 0, -84), forearm_l=(20, 0, 0), leg_r=(4, 0, 6), leg_l=(4, 0, -6), shin_r=(-4, 0, 0), shin_l=(-4, 0, 0), **Z(-720, 0, -20, 0, 9.4, 0))
    c.set(40, 'out_back', look=(-34, 0, 0), arm_r=(40, 0, 66), arm_l=(40, 0, -66), **Z(-720, 0, -8, 0, 8.6, 0))
    # もがく
    for i, t in enumerate((48, 55, 62, 69)):
        s = 1 if i % 2 else -1
        c.set(t, 'inout_sine', look=(-34, 12 * s, 8 * s), arm_r=(56 if s > 0 else 30, 0, 40), forearm_r=(20, 0, 0), arm_l=(30 if s > 0 else 56, 0, -40), forearm_l=(20, 0, 0), **Z(-720, 12 * s, -30 if i < 3 else -44, 9 * s, 9.2 - .4 * i, 0))
    c.set(74, 'in_quad', look=(10, 0, 0), arm_r=(70, 0, 30), forearm_r=(4, 0, 0), arm_l=(70, 0, -30), forearm_l=(4, 0, 0), leg_r=(80, 0, 16), shin_r=(-90, 0, 0), **Z(-720, 0, -40, 6, 7.0, 0))
    c.set(81, 'inout_sine', leg_r=(0, 0, 0), shin_r=(0, 0, 0), leg_l=(0, 0, 0), shin_l=(0, 0, 0), **TSUCHI, **ASHI, **Z(-720, 0, -26, 0, 7.6, 0))
    c.set(100, 'inout_sine', look=(0, 0, 0), **MARU, **Z(-720, -8, -8, 0, 4.4, .4))
    c.ev([.5, 'dai:kara'], [48, 'sound:yasha.dai.jidai_kishi'], [62, 'sound:yasha.dai.jidai_kishi'], [80, 'fx:core/step_dust@root'], [92, 'dai:tsuchi'])
    return c


ALL += [dai_jidai_haru, dai_jidai_fumu, dai_jidai_hane, dai_jidai_don]


# ---------------------------------------------------------------- 北斗七重塔

SOBIE = dict(arm_r=(172, 0, -16), forearm_r=(4, 0, 0), arm_l=(172, 0, 16), forearm_l=(4, 0, 0))    # 塔の根を、頭の上で支える腕


def dai_nanae_yobu():
    """掌を合わせて拝み、右の掌が天へ。胸が開き、かかとが浮く。見得を切って、星が灯るのを待つ"""
    c = Clip('player/dai_nanae_yobu', 90, loop='hold', fade=(3, 4))
    c.set(0, look=(0, 0, 0), **MARU, **ASHI, **KN, **TSUCHI, leg_r=(0, 0, 0), leg_l=(0, 0, 0), shin_r=(0, 0, 0), shin_l=(0, 0, 0), **B(0, -4, 0, 4.0, 0))
    c.set(5, 'inout_sine', look=(-26, 0, 0), arm_r=(66, 0, -24), forearm_r=(58, 0, -20), arm_l=(66, 0, 24), forearm_l=(58, 0, 20), **SHIKO, **B(0, -22, 0, 9.4, -.6))
    c.set(10, 'inout_sine', look=(-30, 0, 0), **B(0, -26, 0, 10.2, -.4))
    # 天へ
    c.set(15, 'out_expo', look=(36, 14, 0), arm_r=(176, 0, 4), forearm_r=(2, 0, 0), arm_l=(24, 0, -96), forearm_l=(30, 0, 0), foot_r=(9.0, 0, -3.4, 0, 46), foot_l=(-7.4, 0, 3.0, 0, 30), **B(-18, 18, -5, 5.4, .8))
    c.set(20, 'inout_sine', look=(34, 12, 0), arm_r=(174, 0, 6), **B(-16, 15, -4, 6.2, .8))
    for i in range(3):
        c.set(32 + 20 * i, 'inout_sine', look=(33 + 2 * (i % 2), 10, 0), arm_r=(173 + 3 * (i % 2), 0, 5), **B(-15, 14 + 2 * (i % 2), -4, 5.8 + .7 * (i % 2), .8))
    c.set(90, 'inout_sine', **B(-15, 14, -4, 6.0, .8))
    c.ev([5, 'sound:yasha.dai.kashiwa'], [15, 'fx:core/step_dust@root'])
    return c


def dai_nanae_otosu():
    """掲げた掌で、星を握って引き落とす。五 tick で地へ、すぐまた天へ"""
    c = Clip('player/dai_nanae_otosu', 24, loop='hold', fade=(1, 3))
    c.set(0, look=(30, 8, 0), arm_r=(178, 0, 8), forearm_r=(2, 0, 0), arm_l=(20, 0, -90), forearm_l=(30, 0, 0), foot_r=(9.0, 0, -3.4, 0, 46), foot_l=(-7.4, 0, 3.0, 0, 30), **KN, **TSUCHI, **B(-16, 18, -5, 4.8, .8))
    c.set(1.6, 'out_quad', look=(28, 6, 0), arm_r=(186, 0, 12), **B(-22, 20, -6, 4.4, .6))
    c.set(5, 'in_quad', look=(-22, -6, 0), arm_r=(40, 0, 6), forearm_r=(12, 0, 0), arm_l=(-10, 0, -70), forearm_l=(70, 0, 0), **B(20, -34, 6, 10.2, 1.4))
    c.set(8, 'out_back', look=(-20, -4, 0), arm_r=(52, 0, 10), **B(14, -28, 4, 9.0, 1.2))
    c.set(16, 'inout_sine', look=(20, 6, 0), arm_r=(150, 0, 18), forearm_r=(24, 0, 0), arm_l=(20, 0, -84), forearm_l=(36, 0, 0), **B(-10, 6, -3, 6.4, .8))
    c.set(24, 'inout_sine', look=(30, 8, 0), arm_r=(174, 0, 8), forearm_r=(2, 0, 0), arm_l=(20, 0, -90), forearm_l=(30, 0, 0), **B(-16, 15, -4, 5.8, .8))
    c.ev([5, 'dai:tsuchi'])
    return c


def dai_nanae_katsugu():
    """右から鎖を投げ、両手で手繰って七つを引き寄せ、積み上がった塔の根を掴んで、腿から頭上へ差し上げる（50）"""
    c = Clip('player/dai_nanae_katsugu', 120, loop='hold', fade=(3, 3))
    c.set(0, look=(20, 6, 0), arm_r=(150, 0, 20), forearm_r=(20, 0, 0), arm_l=(20, 0, -80), forearm_l=(40, 0, 0), **ASHI, **KN, **TSUCHI, **B(-10, 6, 0, 6.0, 0))
    c.set(3, 'in_expo', look=(-6, -10, 0), arm_r=(92, 0, -16), forearm_r=(4, 0, 0), arm_l=(30, 0, -60), forearm_l=(40, 0, 0), foot_r=(6.4, 0, -6.4, 0, 14), foot_l=(-6.4, 0, 5.2, 0, 40), **B(44, -30, -6, 8.0, 4.4))
    # 手繰る: 左右を替えて四度、腰ごと後ろへ
    for i, t in enumerate((7, 12, 17, 22)):
        s = 1 if i % 2 == 0 else -1
        r, l = ((-20, 0, 44), (96, 0, 4)) if s > 0 else ((96, 0, -4), (-20, 0, -44))
        fr, fl = ((112, 0, 0), (6, 0, 0)) if s > 0 else ((6, 0, 0), (112, 0, 0))
        c.set(t, 'inout_sine', look=(8, 16 * s, 0), arm_r=r, forearm_r=fr, arm_l=l, forearm_l=fl, foot_r=(8.4, 0, 1.0, 0, 34), foot_l=(-8.4, 0, 1.0, 0, 34), **B(-36 * s, 12 + 3 * i, 5 * s, 9.2, -2.2 - .4 * i))
    # 根を掴む
    c.set(31, 'inout_sine', look=(-20, 0, 0), arm_r=(20, 0, 20), forearm_r=(30, 0, 0), arm_l=(20, 0, -20), forearm_l=(30, 0, 0), **SHIKO, **B(0, -36, 0, 13.0, -1.0))
    c.set(38, 'inout_sine', look=(-26, 0, 0), arm_r=(26, 0, 16), arm_l=(26, 0, -16), **B(0, -30, 0, 13.6, -1.2))
    # 差し上げる。胸で一度受けて、頭の上へ
    c.set(44, 'inout_sine', look=(16, 0, 0), arm_r=(112, 0, 12), forearm_r=(96, 0, 0), arm_l=(112, 0, -12), forearm_l=(96, 0, 0), **B(0, 12, 0, 10.6, -1.6))
    c.set(50, 'out_back', look=(20, 0, 0), **SOBIE, foot_r=(8.4, 0, 1.0, 0, 38), foot_l=(-8.4, 0, 1.0, 0, 38), knee_r=(20,), knee_l=(20,), **B(0, 8, 0, 4.2, -.6))
    for i in range(6):                                                      # 重みに、腕も膝も震える
        s = 1 if i % 2 else -1
        c.set(60 + 10 * i, 'inout_sine', look=(18, 4 * s, 0), arm_r=(171 + 2 * s, 0, -16), arm_l=(171 - 2 * s, 0, 16), **B(2 * s, 8, 2.4 * s, 5.0 + .5 * s, -.6))
    c.set(120, 'inout_sine', **B(0, 8, 0, 5.0, -.6))
    c.ev([3, 'sound:yasha.dai.kusari'], [12, 'sound:yasha.dai.kusari'], [22, 'sound:yasha.dai.kusari'], [31, 'dai:tsuchi'], [50, 'fx:core/land_dust@root'], [50, 'sound:yasha.dai.warau'])
    return c


def dai_nanae_furu():
    """塔を後ろへ倒して溜め、26 で地へ叩き伏せる。めり込んだ塔に引かれて膝をつき、肩で息をして、やっと立つ"""
    c = Clip('player/dai_nanae_furu', 104, fade=(3, 8))
    c.set(0, look=(18, 0, 0), **SOBIE, foot_r=(8.4, 0, 1.0, 0, 38), foot_l=(-8.4, 0, 1.0, 0, 38), knee_r=(20,), knee_l=(20,), **TSUCHI, **B(0, 8, 0, 5.0, -.6))
    c.set(8, 'inout_sine', look=(-4, 0, 0), arm_r=(194, 0, -12), forearm_r=(20, 0, 0), arm_l=(194, 0, 12), forearm_l=(20, 0, 0), foot_r=(7.0, 0, 5.4, 0, 26), foot_l=(-7.0, 0, -5.2, 0, 10), **B(-10, 26, 0, 8.4, -3.4))
    c.set(15, 'inout_sine', look=(-10, 0, 0), arm_r=(198, 0, -10), arm_l=(198, 0, 10), **B(-12, 30, 0, 9.4, -4.0))
    # 一歩踏み込みながら、腰が先、腕が後
    c.set(20, 'in_quad', look=(-10, 0, 0), arm_r=(196, 0, -10), arm_l=(196, 0, 10), foot_r=(7.4, 0, -6.6, 0, 12), **B(10, 2, 0, 6.8, 1.4))
    c.set(26, 'in_expo', look=(-34, 0, 0), arm_r=(74, 0, -12), forearm_r=(4, 0, 0), arm_l=(74, 0, 12), forearm_l=(4, 0, 0), **B(4, -58, 0, 12.6, 4.2))
    c.set(29, 'out_quad', look=(-30, 0, 0), **B(2, -64, 0, 13.4, 4.4))
    c.set(33, 'out_back', **B(0, -56, 0, 12.8, 4.0))
    # 膝をつく
    c.set(44, 'inout_sine', look=(-38, 0, 0), arm_r=(62, 0, 4), forearm_r=(20, 0, 0), arm_l=(62, 0, -4), forearm_l=(20, 0, 0), foot_r=(7.0, 0, -5.4, 0, 16), **B(0, -50, 0, 14.0, 3.0))
    for i in range(4):
        s = 1 if i % 2 else -1
        c.set(53 + 9 * i, 'inout_sine', look=(-40 + 5 * s, 6 * s, 0), arm_r=(50 + 5 * s, 0, 8), forearm_r=(26, 0, 0), arm_l=(50 + 5 * s, 0, -8), forearm_l=(26, 0, 0), **B(0, -45 + 5 * s, 2 * s, 13.6 - .5 * s, 2.6))
    c.set(92, 'inout_sine', look=(-6, 0, 0), arm_r=(20, 0, 20), forearm_r=(40, 0, 0), arm_l=(20, 0, -20), forearm_l=(40, 0, 0), **ASHI, **B(0, -14, 0, 8.4, .8))
    c.set(104, 'inout_sine', look=(0, 0, 0), **MARU, **KN, **B(0, -6, 0, 4.4, 0))
    c.ev([20, 'dai:tsuchi'], [26, 'dai:tsuchi'], [44, 'fx:core/step_dust@root'], [50, 'sound:yasha.dai.kodama_iki'])
    return c


ALL += [dai_nanae_yobu, dai_nanae_otosu, dai_nanae_katsugu, dai_nanae_furu]
