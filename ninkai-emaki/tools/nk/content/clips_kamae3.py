"""生きた構え・受け・崩れ・倒れ・着地（docs/MOTION.md 1-2）。

構えは止め絵にしない: 息(3.2秒)、重心の左右(1.3秒ほど)、拳の小さな円、2〜4秒ごとの半歩を、割り切れない周期で重ねる。
"""
import math

import numpy as np

from ..anim import Clip
from .poses import *

TAU = 2 * math.pi


def V(*a):
    return np.array(a, float)


def living(name, base, length=192, breath=3, sway=7, steps=(), hands=1.0, low=1.0, fade=(5, 5), weight=2.3, turn=1.3, feints=(), stride=1.55):
    """base の姿勢を生かす。steps=[(時刻, 足 'r'/'l', dx, dz)…] 半歩。最後は元の場所へ戻ること。
    feints=[(時刻, 強さ)…] 前の手で間合いを探る小さな誘い"""
    c = Clip(f'player/{name}', length, 'loop', fade=fade)
    c.key(0, base)
    steps = [(t, s, dx * stride, dz * stride) for t, s, dx, dz in steps]
    pos = {s: np.array(base['foot_' + s], float) for s in 'rl'}
    first = {s: pos[s].copy() for s in 'rl'}
    for t, s, dx, dz in steps:
        c.set(t, 'linear', **{'foot_' + s: tuple(pos[s])})
        pos[s] = pos[s] + V(dx, 0, dz, 0, 0)
        c.set(t + 6, 'inout_sine', **{'foot_' + s: tuple(pos[s])})
    for s in 'rl':
        assert np.abs(pos[s] - first[s]).max() < 1e-6, f'{name}: 足 {s} が元へ戻らない'
        c.set(length, 'linear', **{'foot_' + s: tuple(first[s])})
    if steps:
        c.steps(lift=2.7, hold=False)

    def f(t, v):
        b, w = TAU * breath * t / length, TAU * sway * t / length
        s = lambda k, ph=0.0: math.sin(k + ph)
        # 息: 胸が開き、肩が上がる。吐く時は長い
        br = s(b) + .22 * s(2 * b, .7)
        x = s(w) * .85 + s(TAU * 2 * t / length, 1.1) * .15
        # 半歩の間は、出る足と反対の足へ重みを移し、体が先に動く
        for ts, sd, dx, dz in steps:
            u = (t - ts + 2.5) / 9
            if 0 < u < 1:
                k = math.sin(math.pi * u) ** 2
                x += (-.8 if sd == 'r' else .8) * k
                v['hips_pos'] = v['hips_pos'] + V(0, .35 * k, dz * .22 * k)
                v['hips'] = v['hips'] + V(-1.5 * k, (4 if sd == 'r' else -4) * k * turn, 0)
                v['chest'] = v['chest'] + V(0, (-5 if sd == 'r' else 5) * k * turn, 0)
            # 着いた足に重みが乗って一度沈む
            u = (t - ts - 5) / 8
            if 0 < u < 1:
                v['hips_pos'] = v['hips_pos'] + V(0, -.95 * low * math.sin(math.pi * u) ** 2 * (1.3 - .6 * u), 0)
                v['torso'] = v['torso'] + V(-2.2 * math.sin(math.pi * u) ** 2, 0, 0)
        v['hips_pos'] = v['hips_pos'] + V(weight * x, -.62 * low * (1 - min(1, abs(x))) + .16 * br, .22 * s(w, 1.3))
        v['hips'] = v['hips'] + V(.8 * s(w, .5), 3.4 * turn * s(w, .9), -2.4 * x)
        v['torso'] = v['torso'] + V(-.6 * br, -1.6 * turn * s(w, .5), 1.9 * s(w, -.3))
        v['chest'] = v['chest'] + V(2.5 * br, -4.2 * turn * s(w, .3), 1.9 * s(w, -.7))
        for i, a in enumerate(('arm_r', 'arm_l')):
            g = 1 if i == 0 else -1
            v[a] = v[a] + V(1.6 * s(b, -.8) + 2.6 * hands * s(w * 2, .4 + i * 1.7), 0, g * (1.5 * s(b, -.5) + 1.4 * hands * s(w, i * 2.0)))
            v[a + '_pos'] = v[a + '_pos'] + V(0, .22 * s(b, -.3), 0)
        v['forearm_r'] = v['forearm_r'] + V(3.6 * hands * s(w * 2, 1.0) + 1.5 * s(b, -1.0), 0, 0)
        v['forearm_l'] = v['forearm_l'] + V(4.2 * hands * s(w * 2, 2.9) + 1.5 * s(b, -1.0), 0, 0)
        for ts, k in feints: # 前の拳を軽く出して引く。肩が先、肘があと
            u = (t - ts) / 11
            if 0 < u < 1:
                a, f2 = math.sin(math.pi * min(1, u * 1.35)) ** 2, math.sin(math.pi * max(0, u * 1.25 - .25)) ** 2
                v['chest'] = v['chest'] + V(-2 * a * k, -6 * a * k, 0)
                v['arm_l_pos'] = v['arm_l_pos'] + V(0, 0, -.9 * a * k)
                v['arm_l'] = v['arm_l'] + V(9 * a * k, 0, 0)
                v['forearm_l'] = v['forearm_l'] + V(-30 * f2 * k, 0, 0)
                v['forearm_r'] = v['forearm_r'] + V(7 * a * k, 0, 0)
        v['look'] = v['look'] + V(.8 * s(b, 2.4), 1.0 * s(w, -.9), -.8 * x)
    c.add(f)
    return c


STEPS = [(14, 'l', -.5, -2.4), (22, 'r', .4, -2.2), (57, 'r', .9, 1.4), (64, 'l', -.6, .9), (103, 'r', -.6, 1.7), (111, 'l', .9, 2.2), (150, 'l', -.6, -.9), (158, 'r', -.4, -1.3), (170, 'l', .8, .2), (178, 'r', -.3, .4)]


def _fp_fists(c, r, l, amp=1.0):
    """一人称: 両の拳が画面の下の左右に見え、息と重心で動く"""
    L = c.length
    for side, (p, e, tw), g in (('r', r, 1), ('l', l, -1)):
        ks = []
        for i in range(0, 25):
            t = L * i / 24
            b, w = TAU * 3 * t / L, TAU * 7 * t / L
            d = np.array([.28 * math.sin(w) + g * .12 * math.sin(b), .32 * math.sin(b - .6) + .22 * math.sin(2 * w + g), .30 * math.sin(2 * w + 1 + g)]) * amp
            ks.append((t, tuple(np.array(p) + d), tuple(np.array(e) + d * .6), tw, 'smooth'))
        c.view(side, ks)
    return c


def idle_ninja():
    """素手。左前の半身で、拳は頬の高さ。踵で床を探りながら間合いを計る。"""
    return living('idle_ninja', KAMAE, steps=STEPS, feints=[(40, 1.0), (88, .7), (130, 1.0)])


def idle_ninja_katana():
    """刀。右の頬に柄を寄せる八相。切っ先が息で揺れる。"""
    return living('idle_ninja_katana', KAMAE_KATANA, steps=[(26, 'l', -.3, -2.3), (35, 'r', .4, -2.1), (82, 'r', .5, 1.2), (90, 'l', -.5, .7), (138, 'r', -.9, .9), (147, 'l', .8, 1.6)], hands=.35, weight=1.5)


def idle_ninja_tantou():
    """短い刃。右前に低く、刃を突き出して小刻みに揺れる。半歩が早い。"""
    return living('idle_ninja_tantou', KAMAE_TANTOU, steps=[(16, 'r', .4, -2.5), (23, 'l', -.3, -2.3), (56, 'l', -.8, 1.4), (63, 'r', -.5, 1.0), (98, 'r', .7, -1.2), (105, 'l', .4, -1.0), (146, 'l', .7, 1.9), (153, 'r', -.6, 2.7)], hands=1.2, sway=8)


def idle_ninja_oomono():
    """大物。肩へ担ぎ、重みで沈む。動きは大きく遅い。"""
    return living('idle_ninja_oomono', KAMAE_OOMONO, steps=[(44, 'l', -.6, -2.0), (56, 'r', .5, -1.8), (134, 'r', -.5, 1.8), (146, 'l', .6, 2.0)], hands=.2, sway=5, low=1.5, weight=2.2, stride=1.3)


YASUMI = dict(hips=(1, -10, -2.5), hips_pos=(.9, -.55, .2), torso=(-2, -2, 1.5), chest=(-3, 0, 2), look=(-1, 3, 0), arm_r=(3, 0, 5), forearm_r=(17, 0, 0), hand_r=(0, 0, 0), arm_l=(8, 0, -6), forearm_l=(24, 0, 0), hand_l=(0, 0, 0),
              foot_r=(2.6, 0, .8, 0, 16), foot_l=(-3.0, 0, -2.0, 0, 20), knee_r=6, knee_l=10, arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0))


def idle_ninja_yasumi():
    """気を抜いた立ち姿。片足に重みを預け、時々あたりへ目をやり、肩を回して踏み替える。"""
    c = living('idle_ninja_yasumi', YASUMI, 320, breath=4, sway=4, steps=[(118, 'l', .6, 1.6), (232, 'l', -.6, -1.6)], hands=.25, low=.4, fade=(12, 6), weight=.45, turn=.4, stride=1.1)
    look = [(0, 0, 0, 0), (52, 0, 0, 0), (62, 2, 26, 0), (96, 1, 28, 0), (108, -3, 2, 0), (170, -4, 0, 0), (181, 0, -24, 0), (214, 1, -22, 0), (226, 0, 0, 0), (320, 0, 0, 0)]

    def f(t, v):
        T = [k[0] for k in look]
        i = max(j for j in range(len(T) - 1) if T[j] <= t + 1e-9)
        u = min(1, (t - T[i]) / (T[i + 1] - T[i]))
        u = u * u * (3 - 2 * u)
        d = np.array(look[i][1:]) * (1 - u) + np.array(look[i + 1][1:]) * u
        v['look'] = v['look'] + d
        v['chest'] = v['chest'] + V(0, d[1] * .16, 0)
        # 重みの乗せ替え: 118 で左右が入れ替わり、232 で戻る
        k = min(1, max(0, (t - 114) / 14)) - min(1, max(0, (t - 226) / 16))
        k = k * k * (3 - 2 * k)
        v['hips_pos'] = v['hips_pos'] + V(-1.9 * k, 0, -.5 * k)
        v['hips'] = v['hips'] + V(0, 9 * k, 5 * k)
        v['torso'] = v['torso'] + V(0, -3 * k, -3 * k)
        v['chest'] = v['chest'] + V(0, -4 * k, -4 * k)
        # 肩を一度回す
        s = min(1, max(0, (t - 262) / 26))
        a = math.sin(math.pi * s) ** 2
        v['arm_r_pos'] = v['arm_r_pos'] + V(0, .9 * a * math.sin(TAU * s + .6), .9 * a * math.cos(TAU * s + .6))
        v['arm_r'] = v['arm_r'] + V(-10 * a, 0, 6 * a)
        v['chest'] = v['chest'] + V(3 * a, -5 * a, -2 * a)
    return c.add(f)


# ---------------------------------------------------------------- 受け

GUARD = dict(KAMAE, hips=(-7, -20, 0), hips_pos=(0, -3.9, 1.0), torso=(-10, -4, 0), chest=(-12, 4, 0), look=(-6, 0, 0), arm_r=(70, 0, -10), forearm_r=(104, 0, 0), arm_l=(80, 0, 8), forearm_l=(96, 0, 0),
             foot_r=(3.3, 0, 4.8, 0, 41), foot_l=(-2.5, 0, -4.4, 0, 7))


def _guard_view(c, ts):
    r, l = ((-1.0, -1.4, -11.2), (6.6, -6.4, -6.6), 20), ((1.4, -2.0, -12.8), (-6.4, -6.8, -7.4), 20)
    dn = lambda k: ((k[0][0], k[0][1] - .35, k[0][2] + .2), (k[1][0], k[1][1] - .3, k[1][2]), k[2])
    c.view('r', [(0, *(FP_OFF_R if ts[0] else r)), *([(ts[0], *r, 'out_back')] if ts[0] else []), (ts[1], *dn(r), 'inout_sine'), (ts[2], *r, 'inout_sine')])
    c.view('l', [(0, *(FP_OFF_L if ts[0] else l)), *([(ts[0], *l, 'out_back')] if ts[0] else []), (ts[1], *dn(l), 'inout_sine'), (ts[2], *l, 'inout_sine')])


def guard():
    """受け。前腕を立てて重ね、腰を沈めて顔を守る。受けている間も息と重みで動く。"""
    c = Clip('player/guard', 40, 'hold', mask='auto', fade=(1.5, 3))
    c.key(0, KAMAE)
    c.key(2.4, GUARD, hips_pos=(0, -4.5, 1.3), chest=(-15, 5, 0), ease='out_quad')
    c.key(5, GUARD, ease='inout_sine')
    c.key(21, GUARD, hips_pos=(.35, -4.2, 1.1), chest=(-14, 3, .6), arm_r=(72, 0, -11), arm_l=(83, 0, 9), ease='inout_sine')
    c.key(40, GUARD, ease='inout_sine')
    c.lag(forearm_r=.5, forearm_l=.3, look=-.3)
    c.steps(lift=1.0, hold=False)
    _guard_view(c, (2.4, 21, 40))
    return c


def guard_walk():
    """受けたままの摺り足。前足が出て、後ろ足が寄る。腰の高さは変えない。1周 1.3 ブロック。"""
    L, d = 16, 1.3 * 16 / .9375
    c = Clip('player/guard_walk', L, 'loop', mask='full', fade=(3, 3), speed=d / L)
    c.key(0, GUARD, hips_pos=(0, -4.4, .6))
    k = d / 2

    def foot(p, x, z, toe, out):
        # 床に着いている間は床と同じ速さで後ろへ流れ、残りの 42% で低く前へ出る
        p %= 1.0
        s = .58
        if p < s:
            return V(x, 0, z + d * (p - s / 2), 0, out)
        u = (p - s) / (1 - s)
        e = u * u * (3 - 2 * u)
        # 出だしと着地で床の速さにつなぐ
        a, b = z + d * s / 2, z - d * s / 2
        m = d * (1 - s)
        h = (2 * u ** 3 - 3 * u ** 2 + 1) * a + (u ** 3 - 2 * u ** 2 + u) * m + (3 * u ** 2 - 2 * u ** 3) * b + (u ** 3 - u ** 2) * m
        return V(x, 1.5 * math.sin(math.pi * u) ** 2, h, toe * math.sin(math.pi * u), out)

    def f(t, v):
        p = t / L
        v['foot_l'] = foot(p, -2.8, -3.6, 10, 8)
        v['foot_r'] = foot(p + .46, 3.6, 4.0, -14, 38)
        w = TAU * p
        v['hips_pos'] = v['hips_pos'] + V(.7 * math.sin(w + .4), .35 * math.cos(2 * w), 0)
        v['hips'] = v['hips'] + V(0, 4 * math.sin(w), 1.4 * math.sin(w + .4))
        v['torso'] = v['torso'] + V(1.5 * math.sin(2 * w), -2 * math.sin(w), 0)
        v['chest'] = v['chest'] + V(-1.5 * math.sin(2 * w - .6), -3 * math.sin(w - .3), -1.4 * math.sin(w))
        for a, g in (('arm_r', 1), ('arm_l', -1)):
            v[a] = v[a] + V(2.5 * math.sin(2 * w - 1), 0, g * 1.5 * math.sin(w - .8))
    c.add(f)
    _guard_view(c, (0, 8, 16))
    return c


# ---------------------------------------------------------------- 崩れる

REST_R, REST_L = ((8.6, -8.2, -13.0), (11.6, -14.5, -6.6)), ((-9.0, -7.8, -13.6), (-11.6, -14.5, -7.0))


def _sees(c, *ks):
    """一人称の両腕。ks=(時刻, 右の拳のずれ, 左の拳のずれ, 補間)。ずれは待機の位置から(px)。肘は半分だけ付いていく"""
    for side, rest, i in (('r', REST_R, 1), ('l', REST_L, 2)):
        c.view(side, [(k[0], tuple(np.add(rest[0], k[i])), tuple(np.add(rest[1], np.multiply(k[i], (.55, .35, .3)))), 14, k[3]) for k in ks])
    return c


def hurt_heavy():
    """重い被弾。胸から折れて足が後ろへ流れ、腕と首が遅れて前へ残る。沈んで踏みとどまり、睨み返して構える。"""
    c = Clip('player/hurt_heavy', 24, mask='full', fade=(.5, 4))
    c.key(0, KAMAE)
    c.key(1.6, KAMAE, hips=(14, -12, 0), hips_pos=(.3, -2.0, 3.4), torso=(16, 4, 5), chest=(20, 12, 7), look=(-10, 6, -6), arm_r=(82, 0, 24), forearm_r=(30, 0, 0), arm_l=(92, 0, -30), forearm_l=(22, 0, 0),
          foot_r=(3.6, 0, 5.6, 0, 36), foot_l=(-2.8, .9, -3.6, 26, 6), ease='out_quart')
    c.set(3.4, 'out_sine', hips_pos=(.4, -2.4, 4.4), torso=(20, 5, 6), chest=(24, 14, 9), arm_r=(96, 0, 34), arm_l=(104, 0, -40), look=(12, 8, -9))
    c.key(11.6, KAMAE, hips=(-18, -22, -4), hips_pos=(-.2, -5.6, 4.0), torso=(-22, -4, -3), chest=(-20, -6, -5), look=(-22, 4, 2), arm_r=(18, 0, 16), forearm_r=(58, 0, 0), arm_l=(40, 0, -4), forearm_l=(74, 0, 0),
          foot_r=(4.2, 0, 8.6, -8, 40), foot_l=(-3.0, 0, -1.6, 0, 8), ease='inout_sine')
    c.set(14.4, 'inout_sine', hips_pos=(-.2, -5.2, 3.7), look=(-6, 3, 0), chest=(-17, -6, -3))
    c.key(24, KAMAE, hips_pos=(0, -2.7, 2.6), foot_r=(3.6, 0, 7.2, 0, 42), foot_l=(-2.6, 0, -1.6, 0, 8), ease='inout_sine')
    c.steps(lift=1.2, hold=False)
    c.lag(look=.6, forearm_r=.7, forearm_l=.9, arm_l=.3)
    c.cam(rot=[[0, 0, 0, 0], [1.4, 3, -.8, 1.8, 'out_expo'], [8, -1.8, 0, -.4, 'inout_sine'], [24, 0, 0, 0, 'inout_sine']])
    _sees(c, (0, (0, 0, 0), (0, 0, 0), 'smooth'), (1.6, (1.6, 4.0, -2.0), (-2.0, 4.6, -2.4), 'out_quart'), (4, (2.2, 5.0, -2.6), (-2.8, 5.6, -3.0), 'out_sine'), (10, (-.6, -4.2, 1.0), (.6, -3.4, 1.2), 'inout_sine'), (13, (-.4, -3.6, .8), (.4, -2.6, .8), 'inout_sine'), (24, (0, 0, 0), (0, 0, 0), 'inout_sine'))
    return c


def hurt_blow():
    """吹き飛び。くの字に折れて宙へ、手足が前に残る。着地は down か land が引き継ぐ。"""
    c = Clip('player/hurt_blow', 24, 'hold', mask='full', fade=(.6, 3), air=True)
    c.key(0, hips=(0, 0, 0), hips_pos=(0, 0, 0), torso=(0, 0, 0), chest=(0, 0, 0), head=(0, 0, 0), arm_r=(20, 0, 10), forearm_r=(20, 0, 0), arm_l=(20, 0, -10), forearm_l=(20, 0, 0), leg_r=(0, 0, 3), shin_r=(-8, 0, 0), leg_l=(0, 0, -3), shin_l=(-8, 0, 0), ankle_r=(0, 0, 0), ankle_l=(0, 0, 0))
    c.key(2.2, hips=(20, -6, 4), hips_pos=(0, 1.2, 2.2), torso=(-24, 4, 0), chest=(-26, 6, 4), head=(-24, -6, 0), arm_r=(104, 0, 16), forearm_r=(14, 0, 0), arm_l=(112, 0, -22), forearm_l=(10, 0, 0), leg_r=(66, 0, 7), shin_r=(-22, 0, 0), leg_l=(48, 0, -9), shin_l=(-16, 0, 0), ankle_r=(-24, 0, 0), ankle_l=(-30, 0, 0), ease='out_quart')
    c.key(12, hips=(44, -10, 9), hips_pos=(0, 1.0, 2.4), torso=(-10, 4, 2), chest=(-6, 8, 6), head=(14, -4, 4), arm_r=(130, 0, 38), forearm_r=(24, 0, 0), arm_l=(142, 0, -46), forearm_l=(30, 0, 0), leg_r=(52, 0, 11), shin_r=(-40, 0, 0), leg_l=(28, 0, -12), shin_l=(-34, 0, 0), ankle_r=(-30, 0, 0), ankle_l=(-34, 0, 0), ease='inout_sine')
    c.key(24, hips=(62, -12, 12), hips_pos=(0, .6, 2.0), torso=(2, 4, 2), chest=(8, 8, 6), head=(-14, -4, 4), arm_r=(146, 0, 52), forearm_r=(30, 0, 0), arm_l=(152, 0, -58), forearm_l=(34, 0, 0), leg_r=(40, 0, 12), shin_r=(-52, 0, 0), leg_l=(16, 0, -13), shin_l=(-46, 0, 0), ankle_r=(-30, 0, 0), ankle_l=(-34, 0, 0), ease='inout_sine')
    c.lag(arm_r=.5, arm_l=.8, forearm_r=1.0, forearm_l=1.3, head=.4)
    return c


def stagger():
    """構え崩れ。腕が落ち、膝が笑い、頭から円を描いて揺れる。踏みとどまろうと足が泳ぐ。"""
    c = Clip('player/stagger', 32, 'loop', mask='full', fade=(2.5, 5))
    P = dict(hips=(-9, 0, 0), hips_pos=(0, -4.0, .8), torso=(-14, 0, 0), chest=(-16, 0, 0), head=(-12, 0, 0), arm_r=(24, 0, 10), forearm_r=(18, 0, 0), arm_l=(24, 0, -10), forearm_l=(24, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0),
             foot_r=(3.8, 0, 3.0, 0, 26), foot_l=(-3.4, 0, -2.0, 0, 16), knee_r=0, knee_l=0, arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0))
    c.key(0, P)
    c.set(6, 'linear', foot_r=(3.8, 0, 3.0, 0, 26))
    c.set(12, 'inout_sine', foot_r=(5.0, 0, 1.4, 0, 30))
    c.set(20, 'linear', foot_r=(5.0, 0, 1.4, 0, 30))
    c.set(26, 'inout_sine', foot_r=(3.8, 0, 3.0, 0, 26))
    c.set(32, 'linear', foot_r=(3.8, 0, 3.0, 0, 26))
    c.steps(lift=1.4, hold=False)
    s = lambda t, n, ph: math.sin(TAU * (n * t / 32 + ph))
    c.add(lambda t, v: v.update({
        'hips': v['hips'] + V(3 * s(t, 1, .1), 4 * s(t, 1, .3), 5 * s(t, 1, 0)), 'hips_pos': v['hips_pos'] + V(1.7 * s(t, 1, 0), .8 * s(t, 2, .1), .9 * s(t, 1, .25)),
        'torso': v['torso'] + V(6 * s(t, 1, .2), 3 * s(t, 1, .1), 8 * s(t, 1, -.06)), 'chest': v['chest'] + V(8 * s(t, 1, .14), 6 * s(t, 1, 0), 10 * s(t, 1, -.12)),
        'head': v['head'] + V(12 * s(t, 1, .02), 9 * s(t, 1, -.2), 15 * s(t, 1, -.22)),
        'arm_r': v['arm_r'] + V(14 * s(t, 1, -.08), 0, 10 * s(t, 1, -.2)), 'arm_l': v['arm_l'] + V(14 * s(t, 1, .06), 0, 10 * s(t, 1, -.2)),
        'forearm_r': v['forearm_r'] + V(10 * s(t, 1, -.24), 0, 0), 'forearm_l': v['forearm_l'] + V(10 * s(t, 1, -.02), 0, 0)}))
    _sees(c, *[(t, (1.2 * math.sin(TAU * t / 32), -4.6 + .9 * math.sin(TAU * t / 32 + .8), .8), (1.2 * math.sin(TAU * t / 32 - .5), -4.0 + .9 * math.sin(TAU * t / 32 + 2.2), .8), 'smooth') for t in range(0, 33, 4)])
    return c


LYING = dict(hips=(88, 0, 0), hips_pos=(0, -10.0, -4), torso=(0, 0, 0), chest=(1, 0, 0), head=(-4, 16, 0), arm_r=(6, 0, 58), forearm_r=(22, 0, 0), arm_l=(4, 0, -44), forearm_l=(34, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0),
             foot_r=(3.4, .6, -14.6, 46, 24), foot_l=(-2.6, 0, -11.4, 20, 14), knee_r=6, knee_l=14)


def down():
    """倒れる。尻・背・頭の順に落ちて一度跳ね、手足が遅れて着く。倒れた後も浅く息をする。"""
    c = Clip('player/down', 44, 'hold', mask='full', fade=(1.5, 4), air=True)
    c.key(0, hips=(12, 0, 0), hips_pos=(0, -1.5, 0), torso=(6, 0, 0), chest=(8, 0, 0), head=(-22, 0, 0), arm_r=(60, 0, 30), forearm_r=(30, 0, 0), arm_l=(70, 0, -30), forearm_l=(30, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0),
          foot_r=(2.6, 0, -1, 0, 10), foot_l=(-2.6, 1.0, -4, 20, 8), knee_r=6, knee_l=6)
    c.key(3.6, LYING, hips=(66, 0, 0), hips_pos=(0, -9.6, -1.5), torso=(-14, 0, 0), chest=(-16, 0, 0), head=(-30, 4, 0), arm_r=(84, 0, 34), arm_l=(92, 0, -36), foot_r=(3.2, 5.0, -10.6, 30, 16), foot_l=(-2.6, 6.8, -9.6, 24, 10), ease='in_quad')
    c.key(5.0, LYING, hips=(86, 0, 0), hips_pos=(0, -9.9, -3.4), torso=(0, 0, 0), chest=(2, 0, 0), head=(4, 8, 0), arm_r=(50, 0, 50), arm_l=(60, 0, -42), foot_r=(3.3, 7.0, -13.0, 44, 20), foot_l=(-2.6, 8.4, -11.2, 30, 12), ease='linear')
    c.key(7.2, LYING, hips_pos=(0, -8.7, -4), chest=(-4, 0, 0), head=(-12, 10, 0), arm_r=(24, 0, 56), arm_l=(30, 0, -44), foot_r=(3.4, 3.6, -14.2, 46, 22), foot_l=(-2.6, 4.0, -11.8, 26, 12), ease='out_quad')
    c.key(9.4, LYING, ease='in_quad')
    c.key(10.6, LYING, hips_pos=(0, -9.7, -4), foot_r=(3.4, 1.2, -14.6, 46, 24), ease='out_quad')
    c.key(12, LYING, ease='in_quad')
    c.key(20, LYING, chest=(-1.5, 0, 0), torso=(-1, 0, 0), head=(-3, 18, 0), ease='inout_sine')
    c.key(32, LYING, chest=(2, 0, 0), torso=(1, 0, 0), head=(-5, 20, 0), arm_l=(4, 0, -46), ease='inout_sine')
    c.key(44, LYING, head=(-4, 18, 0), ease='inout_sine')
    c.lag(arm_r=.6, arm_l=.9, forearm_r=1, forearm_l=1.2, head=.4)
    c.ev([4, 'fx:core/land_dust@root'], [4, 'sound:taijutsu.land'], [4, 'shake:0.35'])
    _sees(c, (0, (0, 0, 0), (0, 0, 0), 'smooth'), (3.6, (2.6, 5.4, -1.0), (-2.6, 6.2, -1.0), 'out_quad'), (9.4, (5.0, -1.6, 2.0), (-4.4, -1.0, 2.0), 'in_quad'), (20, (5.0, -4.6, 2.0), (-4.4, -4.2, 2.0), 'inout_sine'), (44, (5.0, -4.6, 2.0), (-4.4, -4.2, 2.0), 'linear'))
    return c


def getup():
    """跳ね起き。脚を振り上げて溜め、背で床を押して跳び、低く着いて構える。"""
    c = Clip('player/getup', 23, mask='full', fade=(1.5, 4), air=True)
    c.key(0, LYING, footw_r=1, footw_l=1, leg_r=(60, 0, 4), shin_r=(-60, 0, 0), leg_l=(60, 0, -4), shin_l=(-60, 0, 0))
    c.key(5, hips=(138, 0, 0), hips_pos=(0, -5.6, 1.5), torso=(-20, 0, 0), chest=(-22, 0, 0), head=(-34, 0, 0), arm_r=(150, 0, 24), forearm_r=(80, 0, 0), arm_l=(150, 0, -24), forearm_l=(80, 0, 0), hand_r=(-50, 0, 0), hand_l=(-50, 0, 0),
          foot_r=(2.6, 9, 6, 0, 0), foot_l=(-2.6, 9, 6, 0, 0), footw_r=0, footw_l=0, leg_r=(64, 0, 5), shin_r=(-70, 0, 0), leg_l=(64, 0, -5), shin_l=(-70, 0, 0), knee_r=8, knee_l=8, ease='inout_sine')
    c.key(8, hips=(66, 0, 0), hips_pos=(0, 1.2, -2.5), torso=(16, 0, 0), chest=(16, 0, 0), head=(-6, 0, 0), arm_r=(150, 0, 18), forearm_r=(16, 0, 0), arm_l=(150, 0, -18), forearm_l=(16, 0, 0), hand_r=(-20, 0, 0), hand_l=(-20, 0, 0),
          foot_r=(3.4, 4, 2.6, -20, 28), foot_l=(-3.0, 4, -4.0, 10, 8), footw_r=0, footw_l=0, leg_r=(-4, 0, 6), shin_r=(-28, 0, 0), leg_l=(-4, 0, -6), shin_l=(-28, 0, 0), ease='inout_sine')
    crouch = dict(hips=(-24, -10, 0), hips_pos=(0, -6.4, .6), torso=(-20, -4, 0), chest=(-16, -4, 0), head=(42, 14, 0), arm_r=(30, 0, 34), forearm_r=(46, 0, 0), arm_l=(44, 0, -22), forearm_l=(50, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0),
                  foot_r=(3.4, 0, 3.6, -14, 32), foot_l=(-3.0, 0, -3.6, 0, 10), footw_r=1, footw_l=1, leg_r=(60, 0, 5), shin_r=(-100, 0, 0), leg_l=(60, 0, -5), shin_l=(-100, 0, 0), knee_r=20, knee_l=16)
    c.set(9.9, 'inout_sine', footw_r=1, footw_l=1, foot_r=(3.4, 1.6, 3.6, -14, 32), foot_l=(-3.0, 1.6, -3.6, 0, 10))
    c.key(11, crouch, ease='inout_sine')
    c.set(13, 'inout_sine', hips_pos=(0, -6.7, .5), chest=(-18, -4, 0))
    k = dict(KAMAE)
    k.pop('look')
    c.key(23, k, head=(20, 34, 0), footw_r=1, footw_l=1, foot_r=(3.4, 0, 3.6, 0, 40), foot_l=(-3.0, 0, -3.6, 0, 8), ease='inout_cubic')
    c.lag(arm_r=.4, arm_l=.6, forearm_r=.7, forearm_l=.9)
    c.ev([8, 'sound:taijutsu.whoosh_light'], [10.8, 'fx:core/step_dust@root'])
    _sees(c, (0, (5.0, -4.6, 2.0), (-4.4, -4.2, 2.0), 'smooth'), (5, (3.4, -5.0, 2.0), (-3.4, -5.0, 2.0), 'inout_sine'), (8, (1.0, 3.6, -1.4), (-1.0, 4.4, -1.8), 'inout_sine'), (12, (1.0, -3.4, .4), (-1.2, -2.6, 0), 'inout_sine'), (22, (0, 0, 0), (0, 0, 0), 'inout_sine'))
    return c


# ---------------------------------------------------------------- 着地

def land_hard():
    """強い着地。足が先に着き、膝・腰・胸の順に潰れて、右の拳で床を突いて止まる。顔が上がってから立つ。"""
    c = Clip('player/land_hard', 27, mask='full', fade=(.6, 5), air=False)
    c.key(0, hips=(-8, -8, 0), hips_pos=(0, -1.6, 0), torso=(-6, -4, 0), chest=(-4, -4, 0), look=(-24, 0, 0), arm_r=(112, 0, 44), forearm_r=(26, 0, 0), arm_l=(70, 0, -72), forearm_l=(26, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0),
          foot_r=(4.2, .5, 5.2, -20, 30), foot_l=(-3.6, .5, -4.6, 0, 12), knee_r=16, knee_l=12, plant_r=(5.2, 6.0, -7.0), plantw_r=0)
    low = dict(hips=(-17, -16, 0), hips_pos=(0, -6.7, .8), torso=(-14, -6, 0), chest=(-9, -12, 3), look=(-12, 0, 0), arm_r=(62, 0, 0), forearm_r=(10, 0, 0), arm_l=(-50, 0, -48), forearm_l=(22, 0, 0), hand_r=(0, 0, 0), hand_l=(-10, 0, 0),
               foot_r=(4.2, 0, 5.2, -36, 30), foot_l=(-3.6, 0, -4.6, 0, 12), knee_r=30, knee_l=18, plant_r=(5.0, 3.1, -6.6), plantw_r=1)
    c.key(1.8, low, hips_pos=(0, -7.2, .9), chest=(-14, -12, 3), look=(-18, 0, 0), ease='out_quart')
    c.set(3.6, 'inout_sine', hips_pos=(0, -6.3, .8), chest=(-7, -12, 3), look=(-10, 0, 0), arm_l=(-58, 0, -56))
    c.key(6, low, ease='inout_sine')
    c.key(10, low, hips_pos=(0, -6.5, .8), look=(0, 0, 0), ease='inout_sine')
    c.set(14, 'inout_sine', look=(4, 2, 0), hips_pos=(0, -6.4, .6), plantw_r=.9, chest=(-9, -11, 3), arm_l=(-34, 0, -36))
    c.key(27, KAMAE, foot_r=(4.2, 0, 5.2, 0, 42), foot_l=(-3.6, 0, -4.6, 0, 10), plantw_r=0, plant_r=(5.0, 8, -7), ease='inout_cubic')
    c.lag(arm_l=.6, forearm_l=1.0, look=.5)
    c.ev([1.2, 'fx:core/land_dust@root'], [1.2, 'shake:0.5'], [1.2, 'sound:taijutsu.land'])
    c.cam(rot=[[0, 0, 0, 0], [1.4, -3, 0, .8, 'out_expo'], [5, .8, 0, 0, 'inout_sine'], [12, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [1.4, 0, -2.4, 0, 'out_expo'], [8, 0, -1.6, 0, 'inout_sine'], [18, 0, 0, 0, 'inout_sine']])
    # 右の拳が画面の下中央へ打ち込まれ、左腕は横へ流れて釣り合う
    _sees(c, (0, (.6, 3.0, 0), (-1.6, 3.6, 0), 'smooth'), (1.8, (-5.4, -1.4, -2.2), (-2.6, .8, .4), 'out_quart'), (3.6, (-5.0, -.7, -2.0), (-3.2, 2.0, .2), 'inout_sine'), (10, (-5.1, -.9, -2.0), (-2.6, .9, .4), 'inout_sine'), (14, (-4.4, -1.4, -1.4), (-1.4, -1.4, .4), 'inout_sine'), (20, (-.8, -2.2, .4), (0, -1.2, 0), 'inout_sine'), (27, (0, 0, 0), (0, 0, 0), 'inout_sine'))
    return c


def land_soft():
    """軽い着地。片膝を深く折って受け、前の手で床に触れずに釣り合う。すぐ次へ動ける。"""
    c = Clip('player/land_soft', 14, mask='auto', fade=(.8, 5))
    c.key(0, KAMAE, hips=(-4, -14, 0), hips_pos=(0, -1.2, 0), arm_r=(40, 0, 56), forearm_r=(30, 0, 0), arm_l=(60, 0, -60), forearm_l=(30, 0, 0), look=(-14, 0, 0))
    c.key(2.4, KAMAE, hips=(-14, -20, 0), hips_pos=(0, -5.6, .8), torso=(-12, -4, 0), chest=(-12, -6, 0), arm_r=(-16, 0, 40), forearm_r=(36, 0, 0), arm_l=(34, 0, -30), forearm_l=(52, 0, 0), look=(-8, 0, 0), ease='out_quart')
    c.key(5, KAMAE, hips=(-10, -22, 0), hips_pos=(0, -4.6, .7), arm_r=(4, 0, 30), forearm_r=(60, 0, 0), arm_l=(48, 0, -20), forearm_l=(70, 0, 0), ease='inout_sine')
    c.key(14, KAMAE, ease='inout_sine')
    c.lag(arm_r=.5, arm_l=.7, forearm_r=.9, forearm_l=1.1)
    c.ev([1.0, 'fx:core/step_dust@root'])
    _sees(c, (0, (.8, 2.4, 0), (-.8, 2.8, 0), 'smooth'), (2.4, (.6, -3.6, .4), (-.6, -2.6, 0), 'out_quart'), (5, (.4, -2.2, .2), (-.4, -1.6, 0), 'inout_sine'), (14, (0, 0, 0), (0, 0, 0), 'inout_sine'))
    return c


ALL = [idle_ninja, idle_ninja_katana, idle_ninja_tantou, idle_ninja_oomono, idle_ninja_yasumi, guard, guard_walk, hurt_heavy, hurt_blow, stagger, down, getup, land_hard, land_soft]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    return out
