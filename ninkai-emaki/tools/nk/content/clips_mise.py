"""店の人の体: 商いごとの手仕事（輪）と、客へのしぐさ（一度きり）。手の置き場所は clips_hito の _te と同じ書き方。

輪: mise_tatsu（客に気づいて待つ） mise_daiba（勘定台に手をつく。店の画面） mise_shigoto_<商い>
一度: mise_ojigi mise_kubifuri mise_warau mise_maitta mise_uketoru mise_shonbori mise_nigeru mise_mimiuchi mise_susumeru mise_toru mise_shigoto_buki_once
"""
import math

import numpy as np

from ..anim import Clip
from .clips_hito import HITO, _bow, _look, _shift, _stand, _te
from .clips_kamae3 import V

TAU = 2 * math.pi
# 帯の前で手を重ねる、客を待つ体
MATSU = dict(HITO, torso=(-1, 0, 0), chest=(-2, 0, 0), look=(0, 0, 0), **_te('r', (.2, 14.9, -5.8), (1, -.5, .5), (-.4, -.3, -.6)), **_te('l', (.6, 14.6, -4.5), (1, -.5, .5), (-.4, -.3, -.5)),
             foot_r=(1.8, 0, 0, 0, 7), foot_l=(-1.8, 0, 0, 0, 7))
# 勘定台へ両手をつく
DAI_R, DAI_L = _te('r', (5.4, 13.6, -6.4), (1, .2, .7), (0, -.2, -.6)), _te('l', (5.4, 13.6, -6.4), (1, .2, .7), (0, -.2, -.6))
DAI = dict(HITO, hips=(-3, 0, 0), torso=(-5, 0, 0), chest=(-4, 0, 0), look=(5, 0, 0), **DAI_R, **DAI_L, foot_r=(2.2, 0, .8, 0, 9), foot_l=(-2.2, 0, .8, 0, 9))


def _mv(v, a, b, k):
    """腕を a の置き方から b の置き方へ k だけ寄せる（どちらも _te の戻り値）"""
    for n in a:
        if n in v:
            v[n] = v[n] + (np.array(b[n], float) - np.array(a[n], float)) * k


def _yama(t, a, b, r=8):
    """a〜b の間だけ 1"""
    k = min(1, max(0, (t - a) / r)) - min(1, max(0, (t - b) / r))
    return k * k * (3 - 2 * k)


# ---------------------------------------------------------------- 輪

def tatsu():
    c = _bow(_stand('mise_tatsu', MATSU, 260, hands=.06), 150, .7)
    return _look(c, [(0, 0, 0, 0), (60, 0, 0, 0), (72, 2, 0, 5), (112, 2, 0, 5), (126, 0, 0, 0), (200, 0, 0, 0), (212, -2, 0, -4), (240, -2, 0, -4), (252, 0, 0, 0), (260, 0, 0, 0)], .1)


def daiba():
    """勘定台に手をつき、少し乗り出す。ときどき指で台を叩く"""
    c = _shift(_stand('mise_daiba', DAI, 240, hands=.03, weight=.5), 40, 130, 1, .9)

    def f(t, v):
        for t0 in (150, 157, 164):
            u = (t - t0) / 6
            if 0 < u < 1:
                v['forearm_r'] = v['forearm_r'] + V(9 * math.sin(math.pi * u) ** 2, 0, 0)
    c.add(f)
    return _look(c, [(0, 0, 0, 0), (50, 0, 0, 0), (62, 0, 0, 5), (118, 0, 0, 5), (134, 0, 0, 0), (174, -7, -8, 0), (206, -7, -8, 0), (222, 0, 0, 0), (240, 0, 0, 0)], .1)


def yomu():
    """巻物屋: 開いた巻物を左手に、目で行を追い、右手で文字をなぞる。読み終えると、ふむ、と顎へ手をやる"""
    L = _te('l', (1.6, 17.2, -7.4), (1, -1, .3), (0, 0, -.4))
    R0, R1, HIGE = _te('r', (3.0, 17.6, -6.4), (1, -1, .2), (0, 0, -.6)), _te('r', (.6, 16.6, -6.9), (1, -1, .2), (0, 0, -.8)), _te('r', (.4, 21.2, -5.6), (1, -.8, .2), (-.3, .3, -.8))
    b = dict(HITO, torso=(-3, 0, 0), chest=(-4, 3, 0), look=(-14, 5, 0), **L, **R0)
    c = _stand('mise_shigoto_makimono', b, 300, hands=.05)

    def f(t, v):
        u = (t % 40) / 40 if t < 200 else 0      # 一行ずつ
        s = u / .8 if u < .8 else (1 - u) / .2
        line = int(t // 40) if t < 200 else 0
        _mv(v, R0, R1, s if t < 200 else 0)
        v['look'] = v['look'] + V(-9 * s, -2.4 * line * (t < 200), 0)
        k = _yama(t, 208, 276, 14)
        _mv(v, R0, HIGE, k)
        v['look'] = v['look'] + V(17 * k, -7 * k, 6 * k)
        if k > .9:
            v['forearm_r'] = v['forearm_r'] + V(3 * math.sin(TAU * (t - 222) / 13), 0, 0)
    return c.add(f)


def utsu():
    """武器屋: 台の上の刃を小槌で三つ打ち、持ち上げて歪みを見る"""
    L, R = _te('l', (1.0, 14.8, -6.4), (1, -.3, .5), (0, -.2, -.8)), _te('r', (2.6, 15.4, -6.2), (1, -.1, .6), (0, 0, -.6))
    UP = _te('r', (5.2, 21.6, -6.2), (1, .1, .6), (.2, .5, -.4))
    MI = _te('l', (.6, 19.6, -7.6), (1, -.7, .3), (0, .2, -.8))
    b = dict(HITO, hips=(-4, 6, 0), hips_pos=(0, -.7, 0), torso=(-8, 0, 0), chest=(-9, -4, 0), look=(-9, 0, 0), **R, **L, foot_r=(3.2, 0, 1.4, 0, 18), foot_l=(-2.6, 0, -1.6, 0, 10), knee_r=6, knee_l=10)
    n = 220
    c = _stand('mise_shigoto_buki', b, n, hands=.05, weight=.25)

    def f(t, v):
        k = 0
        for t0 in (8, 32, 56, 80, 104):           # 振り上げは溜め、落とすのは2tick
            u = t - t0
            if 0 <= u < 12:
                k = 1 - (1 - u / 12) ** 2
            elif 12 <= u < 14.5:
                k = 1 - ((u - 12) / 2.5) ** 2
            elif 14.5 <= u < 19:
                k = .16 * math.sin(math.pi * (u - 14.5) / 4.5)
        _mv(v, R, UP, k)
        v['chest'] = v['chest'] + V(5 * k, -7 * k, -2 * k)
        v['look'] = v['look'] + V(-3 * k, 4 * k, 0)
        m = _yama(t, 136, 198, 12)
        _mv(v, L, MI, m)
        v['look'] = v['look'] + V(12 * m, 6 * m, 9 * m)
        v['torso'] = v['torso'] + V(5 * m, 0, 0)
        v['chest'] = v['chest'] + V(5 * m, 4 * m, 0)
    return c.add(f)


def hajiku():
    """道具屋: 左の手のひらの算盤を、右の指で弾く。桁を右から左へ。時々眼鏡を直す"""
    L = _te('l', (1.4, 15.6, -7.2), (1, -.6, .4), (0, -.1, -.6))
    R0, R1 = _te('r', (2.2, 17.4, -7.0), (1, -.7, .3), (0, 0, -.7)), _te('r', (-.6, 17.2, -7.4), (1, -.7, .3), (-.4, 0, -.9))
    MEG = _te('r', (1.4, 24.4, -5.9), (1, -.5, .2), (0, .6, -.5))
    b = dict(HITO, torso=(-2, 0, 0), chest=(-4, 2, 0), look=(-17, 4, 0), **L, **R0)
    n = 240
    c = _stand('mise_shigoto_dougu', b, n, hands=.04)

    def f(t, v):
        if t < 160:
            u = (t % 53.34) / 53.34
            _mv(v, R0, R1, u if u < .85 else (1 - u) / .15)
            hit = max(0, math.sin(TAU * t / 6.667)) ** 3 * (u < .85)
            v['forearm_r'] = v['forearm_r'] + V(-7 * hit, 0, 0)
            v['look'] = v['look'] + V(0, -5 * u, 0)
        k = _yama(t, 170, 214, 11)
        _mv(v, R0, MEG, k)
        v['look'] = v['look'] + V(15 * k, -2 * k, 0)
        u = (t - 188) / 9
        if 0 < u < 1:
            v['arm_r'] = v['arm_r'] + V(3.4 * math.sin(math.pi * u), 0, 0)
            v['look'] = v['look'] + V(3 * math.sin(math.pi * u), 0, 0)
    return c.add(f)


def hataku():
    """よろず屋: はたきで棚を払う。右から左へ小刻みに、背伸びして上も。最後に腰へ手を当ててひと息"""
    R = _te('r', (4.6, 21.2, -7.6), (1, -.3, .5), (0, .2, -.6))
    HI = _te('r', (3.4, 26.0, -6.4), (1, -.1, .5), (0, .8, -.5))
    L, KOSHI = _te('l', (4.9, 14.2, -1.6), (1, .1, .75)), _te('r', (5.6, 15.4, -3.8), (1, .1, .6))
    b = dict(HITO, hips=(0, -4, 0), torso=(0, 0, 0), chest=(0, -4, 0), look=(3, 2, 0), **R, **L)
    n = 240
    c = _stand('mise_shigoto_yorozu', b, n, hands=.05)

    def f(t, v):
        w = _yama(t, 4, 164, 10)
        flick = math.sin(TAU * t / 7.5)
        sweep = math.sin(TAU * t / 80)
        v['forearm_r'] = v['forearm_r'] + V(11 * flick * w, 0, 0)
        v['hand_r'] = V(0, 0, 0) + v.get('hand_r', V(0, 0, 0)) + V(8 * math.sin(TAU * t / 7.5 - 1.1) * w, 0, 0)
        v['chest'] = v['chest'] + V(0, 13 * sweep * w, 0)
        v['look'] = v['look'] + V(0, 7 * sweep * w, 0)
        k = _yama(t, 84, 150, 14)
        _mv(v, R, HI, k)
        v['look'] = v['look'] + V(13 * k, 0, 0)
        v['hips_pos'] = v['hips_pos'] + V(0, .35 * k, 0)
        m = _yama(t, 172, 226, 13)
        _mv(v, R, KOSHI, m)
        br = math.sin(math.pi * min(1, max(0, (t - 184) / 30))) ** 2
        v['chest'] = v['chest'] + V(5 * br, 0, 0)
        v['look'] = v['look'] + V(6 * br, -10 * m, 0)
    return c.add(f)


def suru():
    """薬屋: 左手の鉢を、右手の杵で摺る。香りを確かめて、うなずく"""
    L, R = _te('l', (1.0, 15.0, -6.6), (1, -.5, .5), (0, -.1, -.7)), _te('r', (1.2, 17.6, -6.8), (1, -.6, .4), (0, 0, -.7))
    KAGU = _te('l', (.4, 19.2, -6.6), (1, -.7, .3), (0, .3, -.6))
    b = dict(HITO, torso=(-2, 0, 0), chest=(-4, 0, 0), look=(-15, 0, 0), **L, **R)
    n = 240
    c = _stand('mise_shigoto_kusuri', b, n, hands=.03)

    def f(t, v):
        w = _yama(t, 6, 160, 12)
        a = TAU * t / 16
        v['arm_r'] = v['arm_r'] + V(2.6 * math.sin(a), 3.2 * math.cos(a), 0) * w
        v['forearm_r'] = v['forearm_r'] + V(3.4 * math.cos(a) * w, 0, 0)
        v['arm_l'] = v['arm_l'] + V(.8 * math.sin(a + 2) * w, 0, 0)
        v['chest'] = v['chest'] + V(1.1 * math.sin(a) * w, 0, .8 * math.cos(a) * w)
        k = _yama(t, 170, 218, 13)
        _mv(v, L, KAGU, k)
        v['arm_r'] = v['arm_r'] + V(-14 * k, 0, 6 * k)
        v['look'] = v['look'] + V(5 * k, 0, 0)
        for t0 in (194, 206):
            u = (t - t0) / 11
            if 0 < u < 1:
                v['look'] = v['look'] + V(-9 * math.sin(math.pi * u) ** 2, 0, 0)
    return c.add(f)


def hakobu():
    """茶屋: 盆を左手に、右手を添えて立つ。つま先で拍子をとり、通りへ声を掛ける"""
    L, R = _te('l', (2.4, 16.2, -7.0), (1, -.7, .4), (0, 0, -.6)), _te('r', (3.4, 16.0, -6.4), (1, -.7, .4), (0, 0, -.6))
    YOBU = _te('r', (3.2, 24.0, -6.2), (1, -.2, .3), (0, .6, -.5))
    b = dict(HITO, hips=(0, 4, -1.6), hips_pos=(.6, -.15, 0), chest=(0, -3, 1.5), look=(1, 0, 0), **L, **R, foot_l=(-2.4, 0, -.9, 0, 16), knee_l=8)
    n = 260
    c = _stand('mise_shigoto_chaya', b, n, hands=.04)

    def f(t, v):
        s = math.sin(TAU * t / 26)
        v['hips'] = v['hips'] + V(0, 0, 1.5 * s)
        v['look'] = v['look'] + V(0, 0, 2.2 * math.sin(TAU * t / 52 + .6))
        k = _yama(t, 150, 214, 11)
        _mv(v, R, YOBU, k)
        v['look'] = v['look'] + V(6 * k, -14 * k, -4 * k)
        for t0 in (168, 190):
            u = (t - t0) / 12
            if 0 < u < 1:
                e = math.sin(math.pi * u) ** 2
                v['chest'] = v['chest'] + V(4 * e, 0, 0)
                v['look'] = v['look'] + V(5 * e, 0, 0)
    c.add(f)
    return _look(c, [(0, 0, 0, 0), (40, 0, 0, 0), (54, 0, 16, 0), (100, 0, 16, 0), (116, 0, 0, 0), (260, 0, 0, 0)], .15)


def ateru():
    """呉服屋: 反物を胸に当て、撫でおろして、色を日にかざす"""
    L = _te('l', (.2, 18.8, -5.4), (1, -.8, .2), (-.3, 0, -.7))
    R0, R1 = _te('r', (1.8, 20.2, -5.4), (1, -.7, .2), (0, .2, -.6)), _te('r', (2.4, 14.6, -5.8), (1, -.4, .4), (0, -.3, -.6))
    b = dict(HITO, torso=(0, 0, 0), chest=(-1, 0, 0), look=(-12, 4, 5), **L, **R0, foot_r=(1.6, 0, 0, 0, 5), foot_l=(-1.6, 0, 0, 0, 5))
    n = 260
    c = _stand('mise_shigoto_gofuku', b, n, hands=.04)

    def f(t, v):
        if t < 156:
            u = (t % 52) / 52
            k = math.sin(math.pi * u) ** 2 if u < .5 else (1 - (u - .5) * 2)
            _mv(v, R0, R1, k)
            v['look'] = v['look'] + V(-5 * k, 0, 0)
        k = _yama(t, 170, 232, 14)
        v['chest'] = v['chest'] + V(3 * k, 14 * k, 0)
        v['look'] = v['look'] + V(8 * k, 6 * k, -12 * k)
        v['arm_l'] = v['arm_l'] + V(10 * k, 0, 0)
    return c.add(f)


def oisho():
    """行商人: 杖にもたれ、荷を揺すり上げ、道の先をうかがう"""
    R = _te('r', (4.2, 18.4, -6.6), (1, -.4, .5), (0, 0, -.6))
    L = _te('l', (2.6, 20.4, -3.4), (1, -.9, .1), (0, .2, -.3))
    b = dict(HITO, hips=(-1, 5, -1.4), hips_pos=(.7, -.25, 0), torso=(-5, 0, 0), chest=(-4, -2, 0), look=(4, 0, 0), **R, **L, foot_l=(-2.6, 0, -1.2, 0, 18), knee_l=9)
    n = 280
    c = _stand('mise_shigoto_gyoushou', b, n, hands=.04)

    def f(t, v):
        for t0 in (118, 134):                    # 膝で沈んで、背で放り上げる
            u = (t - t0) / 16
            if 0 < u < 1:
                d = -math.sin(math.pi * min(1, u / .55)) if u < .55 else .55 * math.sin(math.pi * (u - .55) / .45)
                v['hips_pos'] = v['hips_pos'] + V(0, 1.0 * d, 0)
                v['torso'] = v['torso'] + V(3 * d, 0, 0)
                v['chest'] = v['chest'] + V(4 * d, 0, 0)
                v['look'] = v['look'] + V(-4 * d, 0, 0)
    c.add(f)
    return _look(c, [(0, 0, 0, 0), (30, 0, 0, 0), (46, 3, 24, 0), (92, 3, 26, 0), (110, 0, 0, 0), (170, 0, 0, 0), (186, 3, -20, 0), (236, 3, -22, 0), (256, 0, 0, 0), (280, 0, 0, 0)], .3)


# ---------------------------------------------------------------- 一度きり（上半身だけ。台の向こうでも、道端でも同じに見える）

LO = {k: v for k, v in MATSU.items() if k.startswith(('torso', 'chest', 'look', 'arm', 'forearm', 'hand'))}


def _once(name, length, fade=(5, 7)):
    c = Clip('player/' + name, length, mask='upper', fade=fade)
    c.key(0, LO)
    c.key(length, LO)
    return c


def ojigi():
    """深く頭を下げ、底で一拍とめて、ゆっくり起こす"""
    c = _once('mise_ojigi', 34, (4, 8))
    low = dict(LO, torso=(-24, 0, 0), chest=(-15, 0, 0), look=(-20, 0, 0), **_te('r', (1.6, 13.4, -4.6), (1, -.2, .6), (0, -.3, -.4)), **_te('l', (1.8, 13.2, -4.4), (1, -.2, .6), (0, -.3, -.4)))
    c.key(9, low, ease='inout_sine')
    c.key(17, dict(low, torso=(-25, 0, 0)), ease='inout_sine')
    c.key(29, LO, ease='inout_sine')
    return c


def kubifuri():
    """銭が足りない: 手のひらを立て、目を伏せて首を横に三度"""
    c = _once('mise_kubifuri', 40)
    te = _te('r', (1.6, 20.4, -7.6), (1, -.7, .3), (0, .2, -.8))
    b = dict(LO, torso=(1, 0, 0), chest=(1, 0, 0), look=(-9, 0, 0), **te)
    c.key(7, b, ease='out_cubic')
    c.key(33, b)

    def f(t, v):
        if 6 < t < 34:
            u = (t - 6) / 28
            e = math.sin(math.pi * u) ** .7
            s = math.sin(TAU * 3 * u)
            v['look'] = v['look'] + V(0, 21 * s * e, 0)
            v['arm_r'] = v['arm_r'] + V(0, 0, 5 * math.sin(TAU * 3 * u - .8) * e)
    return c.add(f)


def warau():
    """値切りをしくじった客を笑う: 腹に手を当て、のけぞり、肩を揺らす"""
    c = _once('mise_warau', 56, (4, 9))
    hara, kosh = _te('l', (.4, 16.6, -4.8), (1, -.4, .3), (-.3, 0, -.6)), _te('r', (4.9, 14.6, -2.2), (1, .1, .7))
    b = dict(LO, torso=(7, 0, 0), chest=(9, 0, 2), look=(15, 0, 4), **hara, **kosh)
    c.key(8, dict(LO, torso=(-8, 0, 0), chest=(-7, 0, 0), look=(-6, 0, 0), **hara, **kosh), ease='inout_sine')
    c.key(15, b, ease='out_cubic')
    c.key(36, dict(b, chest=(6, 0, -2), look=(10, 0, -4)), ease='inout_sine')
    c.key(47, dict(LO, torso=(-5, 0, 0), chest=(-5, 0, 0), look=(-4, 0, 0), **hara, **kosh), ease='inout_sine')

    def f(t, v):
        if 13 < t < 46:
            e = math.sin(math.pi * (t - 13) / 33) ** .6
            s = math.sin(TAU * t / 5.2)
            v['chest'] = v['chest'] + V(3.6 * s * e, 0, 0)
            v['look'] = v['look'] + V(2.6 * math.sin(TAU * t / 5.2 - .9) * e, 0, 0)
            for a in ('arm_r_pos', 'arm_l_pos'):
                v[a] = v[a] + V(0, .42 * s * e, 0)
    return c.add(f)


def maitta():
    """値切られた: 額を打ち、頭の後ろを掻いて、苦笑いでうなずく"""
    c = _once('mise_maitta', 50)
    hitai, kaku = _te('r', (1.8, 26.6, -5.2), (1, -.1, .3), (0, 1.2, -.4)), _te('r', (3.4, 27.2, 1.6), (1, .3, .2), (.2, 1.4, .3))
    c.key(5, dict(LO, look=(4, 0, 0), **hitai), ease='out_cubic')
    c.key(12, dict(LO, chest=(-5, 0, 0), look=(-12, 0, -4), **hitai), ease='inout_sine')
    c.key(20, dict(LO, chest=(1, 4, 0), look=(-3, -5, -10), **kaku), ease='inout_sine')
    c.key(40, dict(LO, chest=(-2, 2, 0), look=(-6, -2, -8), **kaku), ease='inout_sine')

    def f(t, v):
        if 20 < t < 40:
            e = math.sin(math.pi * (t - 20) / 20) ** .6
            v['forearm_r'] = v['forearm_r'] + V(8 * math.sin(TAU * t / 5) * e, 0, 0)
            v['look'] = v['look'] + V(-3 * abs(math.sin(TAU * t / 14)) * e, 0, 0)
    return c.add(f)


def uketoru():
    """両手を差し出して受け取り、目の高さへ押し戴く"""
    c = _once('mise_uketoru', 40)
    out = {**_te('r', (2.2, 16.8, -9.4), (1, -.6, .4), (0, 0, -1.4)), **_te('l', (2.2, 16.8, -9.4), (1, -.6, .4), (0, 0, -1.4))}
    up = {**_te('r', (1.8, 21.4, -8.4), (1, -.7, .3), (0, .4, -1.2)), **_te('l', (1.8, 21.4, -8.4), (1, -.7, .3), (0, .4, -1.2))}
    c.key(10, dict(LO, torso=(-9, 0, 0), chest=(-7, 0, 0), look=(-6, 0, 0), **out), ease='out_cubic')
    c.key(16, dict(LO, torso=(-8, 0, 0), chest=(-6, 0, 0), look=(-10, 0, 0), **out))
    c.key(25, dict(LO, torso=(-4, 0, 0), chest=(-6, 0, 0), look=(-13, 0, 0), **up), ease='inout_sine')
    c.key(31, dict(LO, torso=(-4, 0, 0), chest=(-6, 0, 0), look=(-13, 0, 0), **up))
    return c


def shonbori():
    """売れなかった: 伸ばしかけた手が止まり、肩が落ちて、うなだれる"""
    c = _once('mise_shonbori', 52, (4, 10))
    te = _te('r', (2.0, 19.4, -9.2), (1, -.6, .3), (0, .1, -1.4))
    c.key(8, dict(LO, torso=(-7, 0, 0), chest=(-5, 0, 0), look=(3, 0, 0), **te), ease='out_cubic')
    c.key(15, dict(LO, torso=(-7, 0, 0), chest=(-5, 0, 0), look=(2, 0, 0), **te))
    droop = dict(LO, torso=(-9, 0, 0), chest=(-13, 0, 0), look=(-24, 0, 0), arm_r=(16, 6, 2), forearm_r=(6, 0, 0), arm_r_pos=(0, -.7, -.4), hand_r_pos=(0, 0, 0), arm_l=(16, -6, -2), forearm_l=(6, 0, 0), arm_l_pos=(0, -.7, -.4), hand_l_pos=(0, 0, 0))
    c.key(27, droop, ease='inout_sine')
    c.key(41, dict(droop, chest=(-14, 0, 0)), ease='inout_sine')
    return c


def nigeru():
    """悲鳴: 頭を抱えて、右往左往"""
    c = Clip('player/mise_nigeru', 24, fade=(2, 4))
    kakae = {**_te('r', (2.6, 27.0, -4.4), (1, -.2, .2), (.2, 1.3, -.5)), **_te('l', (2.6, 27.0, -4.4), (1, -.2, .2), (.2, 1.3, -.5))}
    b = dict(HITO, hips_pos=(0, -2.2, 0), torso=(-14, 0, 0), chest=(-10, 0, 0), look=(-8, 0, 0), knee_r=10, knee_l=10, **kakae)
    c.key(0, dict(HITO))
    c.key(3, b, ease='out_cubic')
    c.key(24, b)

    def f(t, v):
        s = math.sin(TAU * t / 6)
        v['chest'] = v['chest'] + V(0, 15 * math.sin(TAU * t / 12), 0)
        v['look'] = v['look'] + V(0, 18 * math.sin(TAU * t / 12 + .5), 0)
        v['foot_r'] = v['foot_r'] + V(0, 2.4 * max(0, s), 0, 0, 0)
        v['foot_l'] = v['foot_l'] + V(0, 2.4 * max(0, -s), 0, 0, 0)
        v['hips_pos'] = v['hips_pos'] + V(.7 * s, .4 * abs(s), 0)
    return c.add(f)


def mimiuchi():
    """噂: あたりをうかがい、手を口の横へ立てて身を乗り出す"""
    c = _once('mise_mimiuchi', 66)
    te = _te('r', (1.0, 24.0, -6.4), (1, -.3, .3), (-.2, .7, -.8))
    c.key(8, dict(LO, look=(0, 26, 0)), ease='inout_sine')
    c.key(18, dict(LO, look=(0, -26, 0)), ease='inout_sine')
    lean = dict(LO, torso=(-13, 0, 0), chest=(-9, -9, 0), look=(8, 8, 5), **te)
    c.key(28, lean, ease='inout_sine')
    c.key(56, dict(lean, torso=(-14, 0, 0)), ease='inout_sine')

    def f(t, v):
        if 30 < t < 56:
            v['look'] = v['look'] + V(2.2 * math.sin(TAU * t / 6.5), 0, 1.5 * math.sin(TAU * t / 13))
    return c.add(f)


def susumeru():
    """品へ手のひらを向けて勧める"""
    c = _once('mise_susumeru', 44)
    te = _te('l', (6.6, 19.0, -7.4), (1, -.4, .5), (.2, .2, -.8))
    b = dict(LO, torso=(-3, -4, 0), chest=(-3, -13, 0), look=(0, 9, 3), **te)
    c.key(10, b, ease='out_cubic')
    c.key(20, dict(b, look=(-3, -14, 0)), ease='inout_sine')
    c.key(33, dict(b, look=(0, 9, 3)), ease='inout_sine')
    return c


def toru():
    """棚の品へ手を伸ばし、取って台へ下ろす"""
    c = _once('mise_toru', 38)
    hi, lo = _te('l', (6.0, 25.6, -5.0), (1, -.1, .5), (.3, 1.0, -.6)), _te('l', (2.6, 16.0, -8.2), (1, -.5, .5), (0, -.2, -1.2))
    c.key(9, dict(LO, torso=(2, -12, 0), chest=(2, -26, 0), look=(10, -16, 0), **hi), ease='out_cubic')
    c.key(13, dict(LO, torso=(2, -12, 0), chest=(2, -26, 0), look=(10, -16, 0), **hi))
    c.key(24, dict(LO, torso=(-8, 0, 0), chest=(-6, 0, 0), look=(-10, 0, 0), **lo), ease='inout_sine')
    c.key(29, dict(LO, torso=(-8, 0, 0), chest=(-6, 0, 0), look=(-8, 0, 0), **lo))
    return c


def tsuchi():
    """研ぎ・直しを受けた: 三つ打って、かざして見せる"""
    c = _once('mise_shigoto_buki_once', 66)
    L, R = _te('l', (1.0, 14.8, -6.4), (1, -.3, .5), (0, -.2, -.8)), _te('r', (2.6, 15.4, -6.2), (1, -.1, .6), (0, 0, -.6))
    UP, MI = _te('r', (5.2, 21.6, -6.2), (1, .1, .6), (.2, .5, -.4)), _te('l', (.6, 21.0, -7.8), (1, -.7, .3), (0, .4, -.9))
    lo = dict(LO, torso=(-9, 0, 0), chest=(-9, -4, 0), look=(-12, 0, 0), **L, **R)
    up = dict(LO, torso=(-6, 0, 0), chest=(-3, -12, 0), look=(-14, 4, 0), **L, **UP)
    for i in range(3):
        c.key(9 + i * 12, up, ease='out_cubic')
        c.key(11.5 + i * 12, lo, ease='in_cubic')
        c.key(13.5 + i * 12, lo)
    c.key(47, dict(LO, look=(4, 4, 6), chest=(1, 4, 0), **R, **MI), ease='inout_sine')
    c.key(57, dict(LO, look=(4, 4, 6), chest=(1, 4, 0), **R, **MI))
    return c


def clips():
    cs = [tatsu(), daiba(), yomu(), utsu(), hajiku(), hataku(), suru(), hakobu(), ateru(), oisho(), ojigi(), kubifuri(), warau(), maitta(), uketoru(), shonbori(), nigeru(), mimiuchi(), susumeru(), toru(), tsuchi()]
    return {c.path: c for c in cs}
