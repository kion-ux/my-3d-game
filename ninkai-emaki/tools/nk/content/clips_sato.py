"""里の暮らしの体: 掃く・耕す・話す・聞く・拝む・稽古をつける・手を振る。里人（Satobito）と里の忍が使う。

輪: sato_haku sato_tagayasu sato_hanasu sato_kiku sato_udegumi sato_seiza sato_koshikake sato_agura sato_kaku sato_shikodachi
一度: sato_te_furu sato_unazuku sato_nobi sato_yubisasu sato_mitori sato_rei sato_ogamu sato_hane sato_tsuki_r sato_tsuki_l sato_keri sato_kata
手の置き場所は clips_hito の _te、長い柄は「手の位置 + 柄の向き」で両手を同時に決める（_e）。
"""
import math

import numpy as np

from ..anim import Clip
from ..mathx import norm
from .clips_hito import HITO, _bow, _look, _shift, _stand, _te
from .clips_kamae3 import V
from .clips_mise import LO, MATSU, _mv, _yama

TAU = 2 * math.pi
S = lambda u: (lambda x: x * x * (3 - 2 * x))(min(1.0, max(0.0, u)))


def _e(v, hand, d, grip, lead='r', roll=0.0):
    """両手で柄を持つ。hand=握り（道具を持つ右手）の手首、d=柄の指す向き、grip=左手までの長さ(px。穂の側が正)"""
    d = norm(V(*d))
    v['plant_r'] = V(*hand)
    v['blade_r'] = d
    v['plant_l'] = V(*hand) + d * grip
    v['elbow_r'], v['elbow_l'] = np.array([18.0]), np.array([14.0])


def _nohands(base):
    return {k: v for k, v in base.items() if not k.startswith(('arm_', 'forearm_', 'hand_'))} | dict(arm_r=(0, 0, 0), forearm_r=(0, 0, 0), arm_l=(0, 0, 0), forearm_l=(0, 0, 0), arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0))


# ---------------------------------------------------------------- 輪

def haku():
    """竹箒で掃く。右から左へ長く引き、軽く浮かせて戻す。五つ掃いたら柄に寄りかかってひと息"""
    n = 260
    b = _nohands(dict(HITO, hips=(-3, -6, 0), hips_pos=(0, -.6, 0), torso=(-7, 0, 0), chest=(-8, -4, 0), look=(-17, 0, 0), foot_r=(3.2, 0, 1.6, 0, 20), foot_l=(-2.8, 0, -2.2, 0, 8), knee_r=6, knee_l=6))
    c = _stand('sato_haku', b, n, hands=0, weight=.4)
    one, five = 38, 190

    def f(t, v):
        x, up = .62, 0.0
        if t < five:
            u = (t % one) / one
            if u < .56:                          # 掃く: 溜めて、伸びる
                k = u / .56
                x = .62 - 1.24 * (k * k * (3 - 2 * k))
            else:                                # 戻す: 浮かせて
                k = (u - .56) / .44
                x = -.62 + 1.24 * S(k)
                up = math.sin(math.pi * k)
        rest = _yama(t, five + 6, n - 12, 16)
        d = V(x, -.86 + .10 * up, -.46 - .10 * (1 - abs(x)))
        h = V(2.6 + 1.7 * x, 18.6 + .8 * up, -6.4)
        # 休み: 箒を立て、柄の頭へ両手を重ねる
        d = d * (1 - rest) + V(.05, -1, -.10) * rest
        h = h * (1 - rest) + V(.6, 19.6, -7.6) * rest
        _e(v, h, d, 7.4 * (1 - rest) + 1.6 * rest)
        v['chest'] = v['chest'] + V(3.0 * up + 5 * rest, -12 * x * (1 - rest) + 4 * rest, 0)
        v['torso'] = v['torso'] + V(3 * rest, -6 * x * (1 - rest), 0)
        v['hips'] = v['hips'] + V(0, -4 * x * (1 - rest) + 5 * rest, 0)
        v['hips_pos'] = v['hips_pos'] + V(-.9 * x * (1 - rest), 0, 0)
        look = _yama(t, five + 22, n - 24, 12)
        v['look'] = v['look'] + V(15 * rest + 3 * look, 7 * x * (1 - rest) + 24 * look * math.sin(TAU * (t - five) / 74), 0)
        br = math.sin(math.pi * S((t - five - 14) / 30)) ** 2
        v['chest'] = v['chest'] + V(4 * br, 0, 0)
    return c.add(f)


def tagayasu():
    """鍬で起こす。大きく振りかぶり、腰を落として打ち込み、手前へ引いて土を返す。四つ打って腰を叩く"""
    n = 264
    b = _nohands(dict(HITO, hips=(-6, 10, 0), hips_pos=(0, -1.6, .6), torso=(-12, 0, 0), chest=(-10, -6, 0), look=(-18, 0, 0), foot_r=(3.4, 0, 3.4, 0, 24), foot_l=(-2.8, 0, -4.4, 0, 6), knee_r=8, knee_l=10))
    c = _stand('sato_tagayasu', b, n, hands=0, weight=.3)
    one, four = 48, 192
    # 相ごとの (握り, 柄の向き, 体の起き, 腰の沈み)
    P = {'uchi': (V(1.4, 13.0, -7.6), V(-.10, -.52, -.85), -9, -1.5), 'hiku': (V(1.4, 15.0, -4.8), V(-.06, -.74, -.67), -3, -1.0),
         'age': (V(3.6, 26.6, -5.4), V(.10, .90, -.06), 15, .5), 'tame': (V(3.6, 27.6, -4.6), V(.14, .80, .34), 18, .7), 'yasumi': (V(1.0, 17.2, -7.4), V(.04, -1, -.16), 14, .6)}
    KEYS = [(0, 'hiku', 'smooth'), (13, 'age', 'io'), (19, 'tame', 'io'), (25.5, 'uchi', 'in'), (30, 'uchi', 'lin'), (42, 'hiku', 'io'), (48, 'hiku', 'lin')]

    def at(u):
        for (a, x, _), (d, y, e) in zip(KEYS, KEYS[1:]):
            if u <= d:
                k = (u - a) / (d - a)
                k = k ** 2.4 if e == 'in' else S(k)
                return [np.asarray(p) * (1 - k) + np.asarray(q) * k for p, q in zip(P[x], P[y])]

    def f(t, v):
        h, d, body, low = at(t % one) if t < four else [np.asarray(q, float) for q in P['hiku']]
        r = _yama(t, four + 8, n - 14, 16)
        q = P['yasumi']
        h, d, body, low = (p * (1 - r) + np.asarray(o) * r for p, o in zip((h, d, body, low), q))
        _e(v, h, d, 7.0 * (1 - r) + 2.0 * r)
        v['torso'] = v['torso'] + V(.5 * body, 0, 0)
        v['chest'] = v['chest'] + V(.55 * body, 3 * (body > 0) * r, 0)
        v['hips'] = v['hips'] + V(.25 * body, 0, 0)
        v['hips_pos'] = v['hips_pos'] + V(0, low, .05 * body)
        v['look'] = v['look'] + V(.35 * body, 0, 0)
        if t < four:                              # 打った衝撃
            u = t % one - 25.5
            if 0 < u < 7:
                j = math.exp(-u * .7) * math.sin(u * 2.4)
                v['chest'] = v['chest'] + V(-3.4 * j, 0, 0)
                v['hips_pos'] = v['hips_pos'] + V(0, -.5 * j, 0)
        # 休み: 左手を離して腰を叩く
        m = _yama(t, four + 26, n - 26, 9)
        if m > 0:
            a = np.asarray(v['plant_l'])
            v['plant_l'] = a * (1 - m) + V(-3.6, 15.2 + .8 * math.sin(TAU * t / 7), 4.6) * m
            v['chest'] = v['chest'] + V(5 * m, -6 * m, 0)
            v['look'] = v['look'] + V(10 * m, 10 * m, 0)
    return c.add(f)


def hanasu():
    """立ち話の、話すほう。右手が言葉に付いて動き、ときどき両手で形を作る。相手の顔から目を離さない"""
    n = 240
    R0, R1, R2 = _te('r', (2.4, 15.6, -5.6), (1, -.4, .5), (0, -.2, -.5)), _te('r', (3.4, 18.6, -7.4), (1, -.5, .4), (0, 0, -.7)), _te('r', (6.0, 18.0, -6.6), (1, -.2, .6), (.1, 0, -.6))
    L0, L1 = _te('l', (1.6, 15.0, -5.0), (1, -.4, .5), (0, -.2, -.5)), _te('l', (5.6, 18.0, -6.8), (1, -.2, .6), (.1, 0, -.6))
    b = dict(HITO, torso=(-2, 0, 0), chest=(-3, 0, 0), look=(1, 0, 0), **R0, **L0, foot_r=(2.4, 0, .4, 0, 12), foot_l=(-2.4, 0, -.5, 0, 10))
    c = _shift(_stand('sato_hanasu', b, n, hands=.1, weight=.6), 70, 160, 1, 1.0)

    def f(t, v):
        a = _yama(t, 10, 78, 9) * (.72 + .28 * math.sin(TAU * t / 15))
        w = _yama(t, 104, 166, 10)
        z = _yama(t, 188, 226, 8) * (.7 + .3 * math.sin(TAU * t / 11))
        _mv(v, R0, R1, max(a, z))
        _mv(v, R0, R2, w * (.8 + .2 * math.sin(TAU * t / 21)))
        _mv(v, L0, L1, w * (.8 + .2 * math.sin(TAU * t / 21)))
        nod = sum(math.sin(math.pi * u) ** 2 for u in ((t - q) / 11 for q in (26, 60, 118, 150, 200, 214)) if 0 < u < 1)
        v['look'] = v['look'] + V(-6 * nod, 0, 3 * w)
        v['chest'] = v['chest'] + V(-2 * nod, 4 * math.sin(TAU * t / 120), 0)
        v['torso'] = v['torso'] + V(-3 * w, 0, 0)
    return c.add(f)


def kiku():
    """立ち話の、聞くほう。うなずき、顎へ手をやり、笑って体をゆする"""
    n = 280
    AGO = _te('r', (.5, 21.2, -5.5), (1, -.8, .2), (-.3, .3, -.8))
    b = dict(MATSU, look=(0, 0, 0))
    c = _shift(_stand('sato_kiku', b, n, hands=.06, weight=.6), 120, 220, -1, 1.0)
    R = {k: MATSU[k] for k in AGO if k in MATSU}

    def f(t, v):
        k = _yama(t, 92, 176, 13)
        _mv(v, R, AGO, k)
        v['look'] = v['look'] + V(-3 * k, -5 * k, 7 * k)
        nod = sum(math.sin(math.pi * u) ** 2 for u in ((t - q) / 13 for q in (18, 33, 70, 150, 196)) if 0 < u < 1)
        v['look'] = v['look'] + V(-9 * nod, 0, 0)
        v['chest'] = v['chest'] + V(-2.4 * nod, 0, 0)
        w = _yama(t, 222, 262, 8)
        j = math.sin(TAU * t / 5) * w
        v['chest'] = v['chest'] + V(4 * w + 1.8 * j, 0, 0)
        v['look'] = v['look'] + V(7 * w, 0, 0)
        v['hips_pos'] = v['hips_pos'] + V(0, .16 * j, 0)
    return c.add(f)


def udegumi():
    """腕を組んで見守る。師匠・親方。弟子から弟子へ目を移し、よしとうなずく"""
    b = dict(HITO, hips=(0, -4, 0), torso=(2, 0, 0), chest=(3, 0, 0), look=(-3, 0, 0), **_te('r', (-2.2, 18.9, -4.9), (1, -.7, .5), (-.5, -.2, -.9)), **_te('l', (-2.2, 17.5, -5.9), (1, -.7, .5), (-.5, -.2, -.9)), foot_r=(3.1, 0, .6, 0, 20), foot_l=(-3.0, 0, -.6, 0, 16))
    c = _shift(_stand('sato_udegumi', b, 320, hands=.05, weight=.5), 60, 190, 1, 1.0)

    def f(t, v):
        nod = sum(math.sin(math.pi * u) ** 2 for u in ((t - q) / 16 for q in (118, 268, 286)) if 0 < u < 1)
        v['look'] = v['look'] + V(-10 * nod, 0, 0)
        v['chest'] = v['chest'] + V(-2 * nod, 0, 0)
    c.add(f)
    return _look(c, [(0, 0, 0, 0), (30, 0, 0, 0), (50, 0, 26, 0), (140, 0, 27, 0), (166, 0, -20, 2), (236, 0, -22, 2), (258, 0, 0, 0), (320, 0, 0, 0)], .15)


def seiza():
    """正座。膝へ手を置き、背すじを立てる。里長が客を迎える座り"""
    n = 300
    b = {k: v for k, v in HITO.items() if not k.startswith(('foot', 'knee'))}
    b = dict(b, hips=(2, 0, 0), hips_pos=(0, -8.4, 3.4), torso=(-1, 0, 0), chest=(1, 0, 0), look=(-1, 0, 0), leg_r=(86, 0, 9), shin_r=(-148, 0, 0), leg_l=(86, 0, -9), shin_l=(-148, 0, 0), ankle_r=(-46, 0, 0), ankle_l=(-46, 0, 0),
             **_te('r', (3.3, 13.6, -4.6), (1, -.1, .7), (0, -.4, -.3)), **_te('l', (3.3, 13.6, -4.6), (1, -.1, .7), (0, -.4, -.3)))
    c = Clip('player/sato_seiza', n, 'loop', fade=(10, 8))
    c.key(0, b)

    def f(t, v):
        br = math.sin(TAU * 4 * t / n)
        v['chest'] = v['chest'] + V(1.7 * br, 0, 0)
        v['torso'] = v['torso'] + V(-.5 * br, 0, .5 * math.sin(TAU * 2 * t / n))
        k = _yama(t, 180, 226, 14)
        v['torso'] = v['torso'] + V(-9 * k, 0, 0)
        v['chest'] = v['chest'] + V(-8 * k, 0, 0)
        v['look'] = v['look'] + V(-8 * k, 0, 0)
    c.add(f)
    return _look(c, [(0, 0, 0, 0), (40, 0, 0, 0), (60, 0, 16, 0), (100, 0, 17, 0), (124, 0, 0, 0), (240, 0, 0, 0), (256, 0, -13, -2), (284, 0, -12, -2), (300, 0, 0, 0)], .1)


def koshikake():
    """縁台に腰かける。膝から下を垂らし、手は腿へ。ときどき空を見上げて足をぶらつかせる"""
    n = 300
    b = {k: v for k, v in HITO.items() if not k.startswith(('foot', 'knee'))}
    b = dict(b, hips=(3, 0, 0), hips_pos=(0, -10.0, 2.2), torso=(-3, 0, 0), chest=(-4, 0, 0), look=(0, 0, 0), leg_r=(80, 0, 7), shin_r=(-76, 0, 0), leg_l=(84, 0, -8), shin_l=(-86, 0, 0), ankle_r=(-4, 0, 0), ankle_l=(4, 0, 0),
             **_te('r', (3.4, 13.8, -4.6), (1, -.1, .7), (0, -.4, -.3)), **_te('l', (3.0, 13.8, -4.8), (1, -.1, .7), (0, -.4, -.3)))
    c = Clip('player/sato_koshikake', n, 'loop', fade=(9, 7), air=True)
    c.key(0, b)

    def f(t, v):
        br, w = math.sin(TAU * 4 * t / n), math.sin(TAU * 2 * t / n)
        v['chest'] = v['chest'] + V(1.7 * br, 0, .8 * w)
        v['torso'] = v['torso'] + V(-.5 * br, 0, 1.1 * w)
        k = _yama(t, 120, 210, 16)
        s = math.sin(TAU * t / 22)
        v['shin_r'] = v['shin_r'] + V(17 * k * s, 0, 0)
        v['shin_l'] = v['shin_l'] + V(-17 * k * s, 0, 0)
        v['torso'] = v['torso'] + V(6 * k, 0, 0)
        v['chest'] = v['chest'] + V(5 * k, 0, 0)
    c.add(f)
    return _look(c, [(0, 0, 0, 0), (36, 0, 0, 0), (54, 0, -20, 0), (96, 0, -22, 0), (122, 16, 6, 0), (204, 18, 10, 0), (228, 0, 0, 0), (246, -6, 16, 3), (282, -5, 15, 3), (300, 0, 0, 0)], .15)


def agura():
    """あぐらで湯呑みを持つ。ひと口すすって、ふうと息をつく"""
    n = 280
    KUCHI = _te('r', (.8, 21.6, -6.4), (1, -.8, .3), (-.2, .3, -.8))
    R0, L0 = _te('r', (1.2, 14.8, -6.2), (1, -.4, .5), (0, -.2, -.6)), _te('l', (1.4, 14.4, -6.0), (1, -.4, .5), (0, -.2, -.6))
    b = {k: v for k, v in HITO.items() if not k.startswith(('foot', 'knee'))}
    b = dict(b, hips=(-3, 0, 0), hips_pos=(0, -10.1, 1.5), torso=(-5, 0, 0), chest=(-6, 0, 0), look=(-3, 0, 0), leg_r=(74, 0, 52), shin_r=(-128, 0, 0), leg_l=(80, 0, -50), shin_l=(-124, 0, 0), **R0, **L0)
    c = Clip('player/sato_agura', n, 'loop', fade=(9, 7), air=True)
    c.key(0, b)

    def f(t, v):
        br, w = math.sin(TAU * 4 * t / n), math.sin(TAU * 2 * t / n)
        v['chest'] = v['chest'] + V(1.8 * br, 0, .9 * w)
        v['torso'] = v['torso'] + V(-.5 * br, 0, 1.2 * w)
        k = _yama(t, 96, 132, 12)
        _mv(v, R0, KUCHI, k)
        v['look'] = v['look'] + V(9 * k, 0, 0)
        v['chest'] = v['chest'] + V(4 * k, 0, 0)
        h = math.sin(math.pi * S((t - 142) / 34)) ** 2
        v['chest'] = v['chest'] + V(-6 * h, 0, 0)
        v['look'] = v['look'] + V(-7 * h, 0, 0)
    c.add(f)
    return _look(c, [(0, 0, 0, 0), (30, 0, 0, 0), (48, 0, 18, 0), (80, 0, 18, 0), (92, 0, 0, 0), (180, 0, 0, 0), (200, 0, -20, 0), (250, 0, -21, 0), (268, 0, 0, 0), (280, 0, 0, 0)], .15)


def kaku():
    """帳場の筆仕事: 帳面へ三行書き、読み返し、筆の尻でこめかみを掻く"""
    n = 280
    L = _te('l', (1.4, 16.0, -7.0), (1, -.6, .4), (0, 0, -.6))
    R0, R1, KOME = _te('r', (1.9, 18.2, -7.2), (1, -.8, .3), (0, 0, -.8)), _te('r', (2.0, 15.6, -7.6), (1, -.8, .3), (0, -.2, -.8)), _te('r', (3.6, 26.2, -3.8), (1, -.3, .3), (.2, .9, -.3))
    b = dict(HITO, torso=(-3, 0, 0), chest=(-5, 2, 0), look=(-19, 3, 0), **L, **R0)
    c = _stand('sato_kaku', b, n, hands=.04)

    def f(t, v):
        if t < 168:
            u = (t % 56) / 56
            line = int(t // 56)
            s = u / .82 if u < .82 else (1 - u) / .18
            w = .16 * math.sin(TAU * t / 6.2) * (u < .82)
            _mv(v, R0, R1, min(1, max(0, s + w * .5)))
            v['forearm_r'] = v['forearm_r'] + V(2.6 * math.sin(TAU * t / 6.2) * (u < .82), 0, 0)
            v['arm_r'] = v['arm_r'] + V(0, 0, -1.6 * line * S(t / 20))
            v['look'] = v['look'] + V(-4 * s, -1.6 * line, 0)
        k = _yama(t, 176, 214, 12)
        _mv(v, L, _te('l', (1.0, 18.2, -7.4), (1, -.7, .3), (0, .1, -.8)), k)
        v['look'] = v['look'] + V(9 * k, 0, 0)
        m = _yama(t, 226, 266, 11)
        _mv(v, R0, KOME, m)
        v['forearm_r'] = v['forearm_r'] + V(4 * math.sin(TAU * t / 6) * (m > .9), 0, 0)
        v['look'] = v['look'] + V(15 * m, 12 * m, -7 * m)
    return c.add(f)


# 四股立ち: 腰を割り、拳を脇へ引く。弟子の稽古の土台
SHIKO = dict(HITO, hips=(0, 0, 0), hips_pos=(0, -4.6, 0), torso=(-3, 0, 0), chest=(0, 0, 0), look=(-1, 0, 0), **_te('r', (6.3, 16.8, .8), (1, 0, 1.2)), **_te('l', (6.3, 16.8, .8), (1, 0, 1.2)),
             foot_r=(5.6, 0, 0, 0, 34), foot_l=(-5.6, 0, 0, 0, 34), knee_r=30, knee_l=30)


def shikodachi():
    n = 96
    c = Clip('player/sato_shikodachi', n, 'loop', fade=(6, 6))
    c.key(0, SHIKO)

    def f(t, v):
        b = math.sin(TAU * 2 * t / n)
        v['chest'] = v['chest'] + V(2.2 * b, 0, 0)
        v['hips_pos'] = v['hips_pos'] + V(0, -.22 * b, 0)
        v['torso'] = v['torso'] + V(0, 0, .7 * math.sin(TAU * t / n))
    return c.add(f)


# ---------------------------------------------------------------- 一度

def _once(name, length, fade=(5, 7), mask='upper'):
    c = Clip('player/' + name, length, mask=mask, fade=fade)
    b = LO if mask == 'upper' else dict(MATSU)
    c.key(0, b)
    c.key(length, b)
    return c


def te_furu():
    """手を振る。肘を上げ、手首から先を先に返す"""
    c = _once('sato_te_furu', 46, (4, 7))
    a, b = _te('r', (10.6, 27.0, -2.6), (1, -1.2, .1), (.4, .9, -.2)), _te('r', (7.6, 28.4, -3.0), (1, -1.2, .1), (.4, .9, -.2))
    p = dict(LO, torso=(1, 0, -2), chest=(3, 6, -4), look=(4, -3, -4))
    c.key(7, dict(p, **a), ease='out_cubic')
    for i in range(4):
        c.key(12 + i * 6, dict(p, **(b if i % 2 == 0 else a)), ease='inout_sine')
    c.key(36, dict(p, **a), ease='inout_sine')
    return c


def unazuku():
    """うん、とうなずいて、軽く頭を下げる"""
    c = _once('sato_unazuku', 26, (4, 6))
    c.key(6, dict(LO, look=(-13, 0, 0), chest=(-4, 0, 0)), ease='out_cubic')
    c.key(11, dict(LO, look=(3, 0, 0)), ease='inout_sine')
    c.key(16, dict(LO, look=(-9, 0, 0), chest=(-3, 0, 0)), ease='inout_sine')
    c.key(22, dict(LO, look=(0, 0, 0)), ease='inout_sine')
    return c


def nobi():
    """両手を組んで天へ伸びをし、肩を回して落とす"""
    c = _once('sato_nobi', 74, (7, 9))
    up = dict(LO, torso=(5, 0, 0), chest=(11, 0, 0), look=(16, 0, 0), **_te('r', (1.6, 33.0, -1.4), (1, .2, -.2), (-.3, 1.6, 0)), **_te('l', (1.6, 33.0, -1.4), (1, .2, -.2), (-.3, 1.6, 0)))
    c.key(16, up, ease='inout_sine')
    c.key(28, dict(up, chest=(14, 0, 5), torso=(6, 0, 3)), ease='inout_sine')
    c.key(38, dict(up, chest=(13, 0, -5), torso=(6, 0, -3)), ease='inout_sine')
    c.key(52, dict(LO, chest=(-7, 0, 0), torso=(-3, 0, 0), look=(-10, 0, 0), arm_r=(6, 0, 6), forearm_r=(8, 0, 0), arm_l=(6, 0, -6), forearm_l=(8, 0, 0), arm_r_pos=(0, -.6, 0), arm_l_pos=(0, -.6, 0)), ease='in_cubic')
    return c


def yubisasu():
    """あちらだよ、と指さして顔を戻す"""
    c = _once('sato_yubisasu', 50, (4, 8))
    p = dict(LO, torso=(0, -6, 0), chest=(0, -16, 0), look=(0, -24, 0), arm_r=(84, 0, 24), forearm_r=(8, 0, 0), arm_r_pos=(0, .4, -.5))
    c.key(4, dict(LO, chest=(0, 7, 0), arm_r=(38, 0, 6), forearm_r=(84, 0, 0)), ease='out_sine')
    c.key(10, p, ease='out_back')
    c.key(24, dict(p, chest=(0, -17, 0)))
    c.key(30, dict(p, look=(0, 6, 0)), ease='inout_sine')
    c.key(38, dict(p, look=(-6, 6, 0), arm_r=(78, 0, 22)), ease='inout_sine')
    return c


def mitori():
    """師の手ほどき: 踏み込んで拳を出してみせ、引き手を叩いて示す"""
    c = _once('sato_mitori', 78, (6, 8))
    HIKI = _te('l', (6.0, 16.6, .6), (1, 0, 1.2))
    c.key(8, dict(LO, chest=(0, -14, 0), **_te('r', (6.2, 16.8, .8), (1, 0, 1.2)), **HIKI), ease='inout_sine')
    out = dict(LO, torso=(-3, 6, 0), chest=(-4, 22, 0), look=(0, 0, 0), arm_r=(86, 0, -10), forearm_r=(4, 0, 0), arm_r_pos=(0, 0, -.9), **HIKI)
    c.key(12, out, ease='out_expo')
    c.key(28, out)
    tap = dict(out, chest=(-3, 6, 0), look=(-10, 14, 0), **_te('r', (-1.4, 17.4, -5.0), (1, -.4, .4), (-.6, -.3, -.8)))
    c.key(38, tap, ease='inout_sine')
    c.key(42, dict(tap, look=(-14, 14, 0)))
    c.key(46, tap)
    c.key(50, dict(tap, look=(-14, 14, 0)))
    c.key(60, dict(LO, look=(0, 0, 0)), ease='inout_sine')
    c.key(66, dict(LO, look=(-10, 0, 0)), ease='inout_sine')
    return c


def rei():
    """忍の会釈: 右の拳を胸の下に当て、浅く腰を折る。門番と里の忍"""
    c = _once('sato_rei', 34, (3, 7))
    te = {**_te('r', (.2, 19.4, -4.4), (1, -.6, .4), (-.3, 0, -.6)), 'arm_l': (-6, 0, -7), 'forearm_l': (10, 0, 0), 'arm_l_pos': (0, 0, 0), 'hand_l_pos': (0, 0, 0)}
    c.key(5, dict(LO, chest=(2, 0, 0), look=(1, 0, 0), **te), ease='out_cubic')
    c.key(12, dict(LO, torso=(-13, 0, 0), chest=(-9, 0, 0), look=(-12, 0, 0), **te), ease='inout_sine')
    c.key(19, dict(LO, torso=(-13, 0, 0), chest=(-9, 0, 0), look=(-12, 0, 0), **te))
    c.key(27, dict(LO, chest=(1, 0, 0), look=(1, 0, 0), **te), ease='inout_sine')
    return c


def ogamu():
    """社で拝む: 二度おじぎ、二度手を打ち、手を合わせて目を伏せ、もう一度おじぎ"""
    n = 150
    c = _once('sato_ogamu', n, (6, 9))
    low = dict(LO, torso=(-28, 0, 0), chest=(-16, 0, 0), look=(-20, 0, 0), **_te('r', (2.6, 13.4, -4.6), (1, -.1, .6), (0, -.3, -.4)), **_te('l', (2.6, 13.4, -4.6), (1, -.1, .6), (0, -.3, -.4)))
    for t0 in (0, 26):
        c.key(t0 + 10, low, ease='inout_sine')
        c.key(t0 + 16, low)
        c.key(t0 + 26, dict(LO), ease='inout_sine')
    g = lambda x: {**_te('r', (x, 21.0, -7.2), (1, -.9, .3), (-.2, 0, -.7)), **_te('l', (x, 21.0, -7.2), (1, -.9, .3), (-.2, 0, -.7))}
    b = dict(LO, look=(-2, 0, 0))
    c.key(64, dict(b, **g(5.4)), ease='inout_sine')
    c.key(67, dict(b, **g(.7)), ease='in_cubic')
    c.key(74, dict(b, **g(5.0)), ease='inout_sine')
    c.key(77, dict(b, **g(.7)), ease='in_cubic')
    pray = dict(b, look=(-15, 0, 0), chest=(-6, 0, 0), torso=(-3, 0, 0), **g(.7))
    c.key(86, pray, ease='inout_sine')
    c.key(112, dict(pray, chest=(-7, 0, 0)))
    c.key(126, low, ease='inout_sine')
    c.key(132, low)
    c.key(144, dict(LO), ease='inout_sine')
    return c


def hane():
    """子どもの、うれしくて跳ねる。両手を上げて二度"""
    c = Clip('player/sato_hane', 34, mask='full', fade=(3, 6), air=True)
    base = dict(HITO)
    up = {**_te('r', (6.2, 31.4, -1.6), (1, .1, -.2), (.2, 1.4, 0)), **_te('l', (6.2, 31.4, -1.6), (1, .1, -.2), (.2, 1.4, 0))}
    sag = dict(base, hips_pos=(0, -2.6, 0), torso=(-6, 0, 0), chest=(-5, 0, 0), arm_r=(-24, 0, 12), forearm_r=(26, 0, 0), arm_l=(-24, 0, -12), forearm_l=(26, 0, 0))
    c.key(0, base)
    for t0 in (0, 14):
        c.key(t0 + 4, sag, ease='out_cubic')
        c.key(t0 + 9, dict(base, hips_pos=(0, 4.6, 0), chest=(6, 0, 0), look=(8, 0, 0), foot_r=(2.6, 4.4, 1.0, -34, 9), foot_l=(-2.6, 4.4, 1.6, -34, 9), **up), ease='out_cubic')
        c.key(t0 + 14, dict(base, hips_pos=(0, -1.2, 0), **up), ease='in_cubic')
    c.key(34, base, ease='inout_sine')
    return c


def _tsuki(side):
    """その場の突き。引き手と突き手が同時に入れ替わり、腰が先に切れる"""
    g = 1 if side == 'r' else -1
    o = 'l' if side == 'r' else 'r'
    c = Clip('player/sato_tsuki_' + side, 20, mask='full', fade=(2, 5))
    c.key(0, SHIKO)
    mae = {f'arm_{o}': (84, 0, -g * -7), f'forearm_{o}': (6, 0, 0), f'arm_{o}_pos': (0, 0, -.6), f'hand_{o}_pos': (0, 0, 0)}
    c.key(4, dict(SHIKO, hips=(0, -g * 7, 0), chest=(0, -g * 15, 0), hips_pos=(0, -4.2, 0), **mae), ease='inout_sine')
    out = {f'arm_{side}': (86, 0, -g * 9), f'forearm_{side}': (2, 0, 0), f'arm_{side}_pos': (0, 0, -1.1), f'hand_{side}_pos': (0, 0, 0)}
    c.key(6.5, dict(SHIKO, hips=(0, g * 9, 0), torso=(-5, g * 4, 0), chest=(-3, g * 17, 0), hips_pos=(0, -5.1, -.4), **out), ease='out_expo')
    c.key(13, dict(SHIKO, hips=(0, g * 7, 0), torso=(-4, g * 3, 0), chest=(-2, g * 15, 0), hips_pos=(0, -4.8, -.3), **out))
    c.key(20, SHIKO, ease='inout_sine')
    return c


def keri():
    """前蹴り。膝を抱え、足の甲で弾き、すぐに引く"""
    c = Clip('player/sato_keri', 24, mask='full', fade=(2, 5))
    KA = dict(SHIKO, **_te('r', (3.0, 20.0, -5.6), (1, -1, .3)), **_te('l', (3.0, 20.0, -5.6), (1, -1, .3)))
    c.key(0, SHIKO)
    c.key(5, dict(KA, hips=(6, 10, 0), hips_pos=(-2.6, -1.6, -.4), torso=(-4, -4, 0), foot_r=(1.4, 9.6, -3.6, -30, 6)), ease='out_cubic')
    c.key(8, dict(KA, hips=(16, 22, 0), hips_pos=(-2.6, -1.0, -1.0), torso=(4, -8, 0), chest=(-6, -8, 0), foot_r=(.6, 16.2, -14.6, 38, 4)), ease='out_expo')
    c.key(10.5, dict(KA, hips=(15, 21, 0), hips_pos=(-2.6, -1.1, -.9), torso=(4, -8, 0), chest=(-6, -8, 0), foot_r=(.7, 15.8, -14.0, 34, 4)))
    c.key(15, dict(KA, hips=(6, 10, 0), hips_pos=(-2.4, -1.8, -.4), torso=(-4, -4, 0), foot_r=(1.6, 8.6, -3.2, -24, 8)), ease='inout_sine')
    c.key(20, dict(SHIKO), ease='inout_sine')
    c.key(24, dict(SHIKO))
    return c


def clips():
    cs = [haku(), tagayasu(), hanasu(), kiku(), udegumi(), seiza(), koshikake(), agura(), kaku(), shikodachi(), te_furu(), unazuku(), nobi(), yubisasu(), mitori(), rei(), ogamu(), hane(), _tsuki('r'), _tsuki('l'), keri()]
    return {c.path: c for c in cs}
