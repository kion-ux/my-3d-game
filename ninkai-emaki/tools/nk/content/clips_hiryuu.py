"""緋龍流（緋龍槍）の動き。長い柄を体に巻きつけるように回し、吹き流しの弧を途切れさせない。
書き方は nk/wield.py。hand=右の手首（モデル座標） tip=穂の向き off=左手の握り(1/0)"""
import math

import numpy as np

from ..wield import WieldClip
from .clips_move import RUN_FOOT, _s, _v, feet, wave
from .poses import STANCE

# 中段・片手の構え: 左足前の半身。右の腰に柄を沿わせ、穂は敵の喉へ。左の掌を前へ据える
KAMAE = dict(STANCE, hips=(0, -26, 0), hips_pos=(0, -2.4, .4), torso=(-3, -8, 0), chest=(-5, -12, 0), hand=(8.0, 13.2, -2.0), tip=(-.13, .05, -.99), off=0,
             foot_r=(3.6, 0, 4.8, 0, 46), foot_l=(-2.8, 0, -4.8, 0, 2), knee_r=16, knee_l=10, elbow_r=16, arm_l=(66, 0, -16), forearm_l=(44, 0, 0), look=(-2, 0, 0))
E_KAMAE = ((8.0, -7.6, -12.5), (-.20, .16, -.97))
OFF_L = ((-9.5, -14, -8), (-14, -20, -2), 40)


class Tame(WieldClip):
    """溜めだけを伸ばす。5 tick 目までを d tick ゆっくりにし、打ち（6）は速いまま 6+d に当たる。長い槍の重さは溜めに出る"""
    d = 0.0

    def r(self, t):
        return t * (5 + self.d) / 5 if t <= 5 else t + self.d

    def key(self, t, *a, **k):
        return super().key(self.r(t), *a, **k)

    def set(self, t, *a, **k):
        return super().set(self.r(t), *a, **k)

    def ev(self, *e):
        return super().ev(*[[self.r(x[0]), *x[1:]] for x in e])

    def eye(self, ks):
        return super().eye([(self.r(x[0]), *x[1:]) for x in ks])

    def view(self, side, ks, w=None):
        return super().view(side, [(self.r(x[0]), *x[1:]) for x in ks], w)

    def cam(self, rot=None, pos=None):
        return super().cam(rot=[[self.r(x[0]), *x[1:]] for x in rot], pos=pos)


def fumi(c, t, v):
    """足の場所が変わる間は、動く距離に応じて足を浮かせる（床を滑らせない）"""
    for k in ('foot_r', 'foot_l'):
        ks = sorted(c.ch.get(k, []), key=lambda q: q[0])
        for a, b in zip(ks, ks[1:]):
            if a[0] <= t <= b[0] and b[0] > a[0]:
                far = math.hypot(b[1][0] - a[1][0], b[1][2] - a[1][2])
                if far > .5:
                    x, z = v[k][0] - a[1][0], v[k][2] - a[1][2]
                    u = min(1, math.hypot(x, z) / far)
                    v[k] = np.array(v[k], float)
                    v[k][1] += min(1.7, .5 + far * .26) * math.sqrt(max(0, math.sin(math.pi * u)))
                break


def yari(name, length, loop='once', tame=0.0, **k):
    k.setdefault('fade', (3, 4))
    c = Tame('player/' + name, length + tame, loop, **k)
    c.d = tame
    if loop == 'once':
        c.add(lambda t, v: fumi(c, t, v))
    c.item = 'hiryuusou'
    return c


def cam(c, *ks):
    c.cam(rot=[[k[0], k[1], k[2], k[3], *(k[4:] or ['inout_sine'])] for k in ks])


def hiryuu_kamae():
    c = yari('hiryuu_kamae', 64, 'loop', fade=(4, 5))
    c.key(0, KAMAE)
    c.set(17, hips_pos=(.5, -2.9, .5), chest=(-7.5, -11, .8), hand=(8.2, 12.6, -1.8), tip=(-.13, .02, -.99), arm_l=(63, 0, -18), look=(-1, 1, 0))
    c.set(33, hips_pos=(-.2, -2.5, .2), chest=(-4.5, -13.5, -.6), hand=(7.9, 13.4, -2.2), tip=(-.14, .07, -.98), arm_l=(68, 0, -15), look=(-3, -1, 0))
    c.set(49, hips_pos=(-.5, -2.85, .3), chest=(-7, -12.5, -.4), hand=(8.1, 12.8, -1.9), tip=(-.13, .03, -.99), arm_l=(64, 0, -17), look=(-1, 0, 0))
    c.key(64, KAMAE)
    c.lag(hand=1.5, tip=3)
    g, d = E_KAMAE
    c.eye([(0, g, d), (17, (8.1, -8.0, -12.4), (-.20, .13, -.97)), (33, (7.9, -7.4, -12.6), (-.20, .18, -.96)), (49, (8.1, -7.9, -12.4), (-.20, .14, -.97)), (64, g, d)])
    c.view('l', [(0, *OFF_L), (64, *OFF_L)])
    return c


def hiryuu_run():
    """石突を前、穂を後ろの下へ流して走る。吹き流しが背で尾を引く"""
    c = yari('hiryuu_run', 10, 'loop', fade=(3, 4), speed=4.8)
    feet(c, RUN_FOOT)
    wave(c, 'hips_pos', (0, -3.2, -.2), (.35, .95, .35), 2, -.19)
    wave(c, 'hips', (-18, -6, 0), (2, 10, 3), 1, .25)
    wave(c, 'torso', (-16, -4, 0), (0, -5, -2), 1, .22)
    wave(c, 'chest', (-16, -8, 2), (0, -8, -2.5), 1, .20)
    wave(c, 'head', (46, 16, 0), (2.5, 3, 1.5), 1, .16)
    wave(c, 'hand', (8.8, 12.4, -1.0), (.4, .8, .7), 2, -.30)
    wave(c, 'tip', (.26, .16, .95), (.05, .045, 0), 2, -.42)
    c.key(0, off=0)
    c.add(lambda t, v: v.update({'arm_l': _v(-50 + 7 * _s(t, 10, 2, -.30) - 5 * _s(t, 10, 1, .1), 8, -18 - 4 * _s(t, 10, 2, -.05)), 'forearm_l': _v(16 + 8 * _s(t, 10, 2, -.42), 0, 0), 'arm_r': _v(-20, 0, 20)}))
    c.ev([0, 'fx:core/step_dust@root'], [5, 'fx:core/step_dust@root'])
    c.eye([(0, (9.0, -7.4, -11.5), (.30, .10, .90)), (2.5, (8.8, -6.6, -11.8), (.30, .14, .90)), (5, (9.2, -7.5, -11.4), (.31, .10, .90)), (7.5, (8.9, -6.6, -11.8), (.30, .14, .90)), (10, (9.0, -7.4, -11.5), (.30, .10, .90))])
    c.view('l', [(0, (-9.6, -8.0, -11), (-14, -15, -4), 50), (5, (-9.2, -7.2, -11.4), (-14, -14.5, -4), 50), (10, (-9.6, -8.0, -11), (-14, -15, -4), 50)])
    return c


def wheel(c, n, L, lead=0.0, e1=(0, .10, -1.0), e2=(-.60, .80, .06), swing=.16):
    """穂先が輪を描く。e1→e2 の向きに回る"""
    e1, e2 = np.array(e1, float), np.array(e2, float)

    def tip(t):
        a = 2 * math.pi * n * t / L + lead
        a += swing * math.sin(a - .6)
        return e1 * math.cos(a) + e2 * math.sin(a)
    c.ch['tip'] = tip
    return c


def hiryuu_in():
    """印のかわりに体の右で槍を縦に回す（10 tick で一周）。吹き流しが火の輪になる"""
    c = yari('hiryuu_in', 10, 'loop', fade=(3, 3))
    wheel(c, 1, 10, lead=math.radians(200), e1=(-.06, .06, -1.0), e2=(-.30, .95, .04))
    wave(c, 'hips_pos', (.2, -2.6, .2), (.4, .5, .3), 1, .15)
    wave(c, 'hips', (1, -20, 0), (2, 5, 2), 1, .20)
    wave(c, 'torso', (-3, -6, -3), (2, 4, 2), 1, .12)
    wave(c, 'chest', (-4, -10, -5), (3, 7, 3.5), 1, .05)
    wave(c, 'hand', (10.4, 18.6, -5.4), (.6, 1.3, 1.2), 1, .36)
    wave(c, 'arm_l', (58, 0, -26), (6, 0, 5), 1, .55)
    wave(c, 'forearm_l', (52, 0, 0), (8, 0, 0), 1, .45)
    wave(c, 'look', (-2, 0, 0), (1, 2, 0), 1, .2)
    c.key(0, off=0, foot_r=KAMAE['foot_r'], foot_l=KAMAE['foot_l'], knee_r=16, knee_l=10, elbow_r=40, arm_r=(80, 0, 60))
    c.ev([1.5, 'sound:hiden.hiryuusou.spin'])
    ks = []
    for i in range(11):
        a = 2 * math.pi * i / 10 + math.radians(200)
        d = np.array([.12, 0, -.05]) + np.array([.02, -.10, -1.0]) * math.cos(a) + np.array([.14, 1.0, .05]) * math.sin(a)
        ks.append((i, (11.6 + .4 * math.cos(a), -6.6 + .8 * math.sin(a), -15.0), tuple(d)))
    c.eye(ks)
    c.view('l', [(0, (-8.6, -7.4, -12), (-13.5, -14.5, -4), 40), (5, (-8.2, -6.6, -12.4), (-13.5, -14, -4), 44), (10, (-8.6, -7.4, -12), (-13.5, -14.5, -4), 40)])
    return c


def hiryuu_1():
    """袈裟回し: 背の側で一回しして勢いを乗せ、右の上から左の下へ斬り下ろす"""
    c = yari('hiryuu_1', 24, tame=3, step=.25)
    a = dict(KAMAE, hips=(2, -40, 0), hips_pos=(1.0, -2.4, 1.0), torso=(2, -12, 0), chest=(5, -20, 2), hand=(9.6, 19.0, .6), tip=(.20, -.62, .76), arm_l=(74, 0, -10), forearm_l=(26, 0, 0))
    c.key(0, a)
    c.set(2.0, 'linear', hips=(3, -46, 0), chest=(7, -25, 3), hand=(9.8, 22.6, 2.2), tip=(.42, .10, .90))
    c.set(3.8, 'linear', hips=(4, -44, 0), hips_pos=(1.0, -1.8, .8), chest=(8, -22, 4), hand=(8.6, 26.2, 1.0), tip=(.50, .80, .34))
    c.set(5.2, 'in_quad', hips=(-2, -8, 0), hips_pos=(.2, -2.2, -1.4), torso=(-2, 2, 0), chest=(0, 4, 0), hand=(7.6, 24.8, -6.4), tip=(.38, .58, -.72), foot_l=(-3.0, 0, -7.8, 0, 6), arm_l=(20, 0, -40))
    c.set(6.0, 'linear', hips=(-5, 12, 0), hips_pos=(-.4, -3.4, -2.4), torso=(-7, 8, 0), chest=(-9, 18, -2), hand=(4.4, 18.4, -10.2), tip=(-.10, -.08, -.99))
    c.set(7.0, 'linear', hips=(-7, 34, 0), hips_pos=(-1.0, -4.0, -2.8), torso=(-9, 14, 0), chest=(-13, 34, -4), hand=(-2.6, 13.8, -8.8), tip=(-.78, -.48, -.40), foot_r=(3.8, 0, 3.2, -30, 60))
    c.set(9.2, 'out_cubic', hips=(-8, 44, 0), hips_pos=(-1.1, -4.3, -2.9), torso=(-10, 17, 0), chest=(-14, 42, -5), hand=(-5.2, 13.2, -5.2), tip=(-.80, -.38, .46), arm_l=(-34, 0, -50), forearm_l=(30, 0, 0))
    c.set(13, 'inout_sine', hips=(-7, 40, 0), hips_pos=(-1.0, -3.9, -2.8), chest=(-12, 38, -4), hand=(-4.8, 13.4, -5.8), tip=(-.84, -.34, .40))
    c.key(24, KAMAE, foot_l=(-2.8, 0, -7.0, 0, 4), foot_r=(3.6, 0, 2.4, 0, 46), hips_pos=(0, -2.4, -2.0), ease='inout_cubic')
    c.ev([6, 'hit'], [1.4, 'sound:hiden.hiryuusou.spin'], [4.4, 'sound:hiden.hiryuusou.swing'], [5.4, 'fx:core/step_dust@root'])
    c.eye([(0, (10.4, -6.4, -10.5), (.30, -.60, .70), 'smooth'), (2.0, (11.4, -1.6, -10), (.40, .20, .88), 'linear', (16, -14, -2)), (3.8, (11.2, 4.4, -11), (.30, .90, .20), 'linear', (18, -9, -3)), (5.2, (8.6, 5.4, -14), (.24, .62, -.74), 'in_quad', (18, -9, -3)),
           (6.0, (2.6, -2.2, -16), (-.12, .06, -.98), 'linear', (14, -14, -3)), (7.0, (-6.2, -8.4, -14), (-.86, -.30, -.42), 'linear', (6, -18, -3)), (9.2, (-9.6, -9.6, -11), (-.92, -.24, .05), 'out_cubic', (4, -20, -2)), (13, (-9.2, -9.8, -11.2), (-.92, -.24, .0), 'inout_sine', (4, -20, -2)), (24, *E_KAMAE, 'inout_cubic')])
    c.view('l', [(0, *OFF_L), (24, *OFF_L)])
    cam(c, (0, 0, 0, 0), (3.8, .8, -1.2, 1.4), (6.4, -1.2, 2.0, -2.0, 'in_quad'), (13, 0, .5, -.5, 'out_sine'), (24, 0, 0, 0))
    return c


def hiryuu_2():
    """逆袈裟: 左の下から、体を回しながら右の上へ跳ね上げる"""
    c = yari('hiryuu_2', 24, tame=3, step=.25)
    a = dict(KAMAE, hips=(-8, 44, 0), hips_pos=(-1.0, -4.0, -2.6), torso=(-9, 16, 0), chest=(-12, 40, -5), hand=(-5.0, 13.0, -5.0), tip=(-.72, -.46, .52), off=0, arm_l=(-30, 0, -50), forearm_l=(34, 0, 0), foot_l=(-3.0, 0, -7.4, 0, 6), foot_r=(3.8, 0, 2.8, -20, 56))
    c.key(0, a)
    c.key(3.2, a, hips=(-10, 50, 0), hips_pos=(-1.4, -5.2, -2.8), chest=(-16, 45, -7), hand=(-4.6, 11.6, -4.8), tip=(-.58, -.62, .54), ease='inout_sine')
    c.set(5.2, 'in_quad', hips=(-3, 14, 0), hips_pos=(-.2, -3.4, -2.8), torso=(-4, 4, 0), chest=(-5, 12, 0), hand=(.6, 13.2, -10.2), tip=(-.42, -.52, -.74))
    c.set(6.0, 'linear', hips=(3, -10, 0), hips_pos=(.6, -1.8, -2.8), torso=(2, -6, 2), chest=(5, -10, 2), hand=(6.0, 18.8, -9.8), tip=(.22, .06, -.97))
    c.set(7.0, 'linear', hips=(6, -30, 0), hips_pos=(1.0, -.6, -2.6), torso=(5, -12, 2), chest=(10, -24, 5), hand=(10.6, 25.2, -4.0), tip=(.66, .70, -.28), foot_l=(-3.0, 0, -7.4, -20, 8), foot_r=(3.8, 0, 2.8, 0, 50))
    c.set(9.2, 'out_cubic', hips=(6, -38, 0), hips_pos=(1.2, -.8, -2.4), torso=(6, -14, 2), chest=(11, -30, 6), hand=(10.6, 27.4, 1.2), tip=(.44, .74, .50), arm_l=(26, 0, -84), forearm_l=(16, 0, 0))
    c.set(13, 'inout_sine', hips=(5, -34, 0), chest=(9, -28, 5), hand=(10.4, 26.6, .4), tip=(.50, .74, .44))
    c.key(24, KAMAE, foot_l=(-2.8, 0, -7.2, 0, 4), foot_r=(3.6, 0, 2.2, 0, 46), hips_pos=(0, -2.4, -2.4), ease='inout_cubic')
    c.ev([6, 'hit'], [3.8, 'sound:hiden.hiryuusou.swing'], [4.2, 'fx:core/step_dust@root'])
    c.eye([(0, (-9.2, -8.6, -11), (-.88, -.36, .05), 'smooth', (4, -20, -2)), (3.2, (-8.8, -10.6, -10.8), (-.72, -.64, .0), 'inout_sine', (4, -21, -2)), (5.2, (-3.6, -7.4, -14.6), (-.46, -.20, -.86), 'in_quad', (9, -18, -3)), (6.0, (3.4, -2.6, -15.6), (.20, .24, -.95), 'linear'),
           (7.0, (10.2, 2.6, -12.8), (.66, .72, -.20), 'linear', (16, -13, -3)), (9.2, (12.2, 3.8, -9.8), (.56, .80, .30), 'out_cubic', (17, -13, -2)), (13, (11.8, 3.0, -10.2), (.60, .78, .2), 'inout_sine', (17, -13, -2)), (24, *E_KAMAE, 'inout_cubic')])
    c.view('l', [(0, *OFF_L), (24, *OFF_L)])
    cam(c, (0, 0, 0, 0), (3.2, -1.0, 1.4, -.8), (6.6, 1.8, -1.8, 1.8, 'in_quad'), (13, .2, -.5, .4, 'out_sine'), (24, 0, 0, 0))
    return c


# 突き: 引いた形と伸びきった形
HIKI = dict(KAMAE, hips=(0, -44, 0), hips_pos=(.8, -3.4, 1.8), torso=(-2, -12, 0), chest=(-4, -22, 0), hand=(9.4, 16.6, 4.6), tip=(-.16, .02, -.99), off=0, arm_l=(78, 0, -4), forearm_l=(8, 0, 0), foot_l=(-2.9, 0, -5.8, 0, 2), foot_r=(3.8, 0, 4.4, 0, 56))
TSUKI = dict(KAMAE, hips=(-10, 22, 0), hips_pos=(-.4, -5.0, -5.4), torso=(-10, 12, 0), chest=(-10, 28, 0), hand=(3.4, 19.6, -15.2), tip=(-.05, -.02, -1.0), off=0, arm_l=(-52, 0, -34), forearm_l=(12, 0, 0), foot_l=(-3.2, 0, -11.2, 0, 4), foot_r=(3.9, 0, 3.4, -38, 40), knee_l=14, knee_r=4)
E_HIKI, E_TSUKI = ((9.6, -7.6, -7.0), (-.22, .14, -.97)), ((5.2, -5.4, -17.5), (-.16, .10, -.98))


def hiryuu_3():
    """二段突き・一: 沈んで引き、腰ごと伸びる"""
    c = yari('hiryuu_3', 22, tame=3, step=.25, fade=(2, 4))
    c.key(0, HIKI, hand=(9.6, 19.4, 1.4), tip=(.10, .40, -.91), hips_pos=(.6, -2.4, .6))
    c.key(3.6, HIKI, ease='inout_sine')
    c.key(5.0, TSUKI, hips_pos=(-.2, -4.4, -4.0), hand=(4.4, 19.0, -11.8), ease='in_quad')
    c.key(5.8, TSUKI, ease='linear')
    c.key(7.4, TSUKI, hand=(3.2, 19.8, -15.6), hips_pos=(-.4, -5.4, -5.8), ease='out_cubic')
    c.key(11, TSUKI, hips_pos=(-.4, -5.0, -5.4), ease='inout_sine')
    c.key(22, KAMAE, foot_l=(-2.8, 0, -8.2, 0, 4), foot_r=(3.6, 0, 1.2, 0, 46), hips_pos=(0, -2.4, -3.4), ease='inout_cubic')
    c.ev([6, 'hit'], [4.0, 'sound:hiden.hiryuusou.thrust'], [4.4, 'fx:core/step_dust@root'])
    c.eye([(0, (10.4, -3.4, -9.5), (.0, .40, -.90)), (3.6, *E_HIKI, 'inout_sine'), (5.0, (6.4, -6.0, -14.5), (-.17, .11, -.98), 'in_quad'), (5.8, *E_TSUKI, 'linear'), (7.4, (5.0, -5.3, -18.0), (-.16, .10, -.98), 'out_cubic'), (11, *E_TSUKI, 'inout_sine'), (22, *E_KAMAE, 'inout_cubic')])
    c.view('l', [(0, *OFF_L), (22, *OFF_L)])
    cam(c, (0, 0, 0, 0), (3.6, .6, -1.4, .6), (6, -.6, 1.6, -.6, 'in_quad'), (11, 0, .3, 0, 'out_sine'), (22, 0, 0, 0))
    return c


def hiryuu_4():
    """二段突き・二: 引き戻しざま、半歩送ってさらに深く。上体は床に平行になるほど伸びる"""
    c = yari('hiryuu_4', 24, tame=3, step=.25, fade=(2, 4))
    c.key(0, TSUKI, hand=(4.6, 19.4, -12.4), hips_pos=(-.2, -4.8, -4.4))
    c.key(2.8, HIKI, hips_pos=(.4, -4.0, -.6), hand=(9.0, 17.2, 3.0), foot_l=(-3.0, 0, -8.6, 0, 2), foot_r=(3.8, 0, 2.2, -20, 50), ease='inout_sine')
    c.key(3.4, HIKI, hips_pos=(.4, -4.2, -.4), hand=(9.2, 17.0, 3.6), foot_l=(-3.0, 1.2, -9.6, 14, 2), foot_r=(3.8, 0, 2.2, -30, 50), ease='out_sine')
    deep = dict(TSUKI, hips=(-20, 26, 0), hips_pos=(-.4, -6.2, -7.8), torso=(-14, 14, 0), chest=(-14, 34, 0), hand=(2.4, 17.8, -18.4), tip=(-.02, .06, -1.0), foot_l=(-3.2, 0, -14.4, 0, 4), foot_r=(4.0, 0, 2.6, -48, 36), arm_l=(-74, 0, -20))
    c.key(5.2, deep, hips_pos=(-.2, -5.6, -5.8), hand=(3.6, 17.8, -14.4), foot_l=(-3.2, .6, -13.4, 8, 4), ease='in_quad')
    c.key(5.9, deep, ease='linear')
    c.key(7.6, deep, hand=(2.2, 17.8, -18.8), hips_pos=(-.4, -6.7, -8.3), ease='out_cubic')
    c.key(12, deep, hips_pos=(-.4, -6.2, -7.8), ease='inout_sine')
    c.key(24, KAMAE, foot_l=(-2.8, 0, -10.2, 0, 4), foot_r=(3.6, 0, -.6, 0, 46), hips_pos=(0, -2.4, -5.2), ease='inout_cubic')
    c.ev([6, 'hit'], [4.0, 'sound:hiden.hiryuusou.thrust'], [5.2, 'fx:core/step_dust@root'], [6, 'shake:0.12'])
    c.eye([(0, (5.8, -5.6, -16), (-.16, .10, -.98)), (3.2, (9.8, -8.0, -7.0), (-.22, .14, -.97), 'inout_sine'), (5.2, (6.0, -5.6, -15), (-.16, .10, -.98), 'in_quad'), (5.9, (4.4, -4.8, -18.6), (-.13, .08, -.99), 'linear'), (7.6, (4.2, -4.7, -19), (-.13, .08, -.99), 'out_cubic'), (12, (4.4, -4.9, -18.4), (-.13, .08, -.99), 'inout_sine'), (24, *E_KAMAE, 'inout_cubic')])
    c.view('l', [(0, *OFF_L), (24, *OFF_L)])
    cam(c, (0, 0, 0, 0), (3.2, .4, -1.6, .6), (6, -1.0, 1.8, -.8, 'in_quad'), (12, -.2, .3, 0, 'out_sine'), (24, 0, 0, 0))
    return c


def hiryuu_5():
    """石突払い: 穂を背へ回し、金の石突で足元から薙ぐ"""
    c = yari('hiryuu_5', 24, tame=3, step=.25)
    a = dict(KAMAE, hips=(-8, 10, 0), hips_pos=(0, -5.0, -4.6), torso=(-8, 6, 0), chest=(-9, 14, 0), hand=(6.0, 17.6, -9.6), tip=(.30, .50, -.80), foot_l=(-3.2, 0, -9.6, 0, 4), foot_r=(3.8, 0, 1.2, -30, 40), arm_l=(-30, 0, -40), forearm_l=(24, 0, 0))
    c.key(0, a)
    c.key(3.2, a, hips=(2, -44, 0), hips_pos=(1.0, -5.0, -2.4), torso=(-6, -14, 0), chest=(-10, -26, 0), hand=(9.6, 14.2, 1.0), tip=(-.66, .58, -.48), arm_l=(60, 0, -20), foot_r=(3.8, 0, 1.2, 0, 50), ease='inout_sine')
    # 石突が前。穂は背の側へ抜ける
    c.set(5.2, 'in_quad', hips=(-6, -6, 0), hips_pos=(.2, -5.2, -4.4), torso=(-10, 0, 0), chest=(-12, 2, 0), hand=(8.6, 12.8, -7.4), tip=(-.72, .42, .55))
    c.set(6.0, 'linear', hips=(-8, 16, 0), hips_pos=(-.4, -5.4, -5.0), torso=(-11, 8, 0), chest=(-13, 18, 0), hand=(4.4, 12.4, -10.6), tip=(.02, .34, .94))
    c.set(7.0, 'linear', hips=(-9, 40, 0), hips_pos=(-.9, -5.4, -5.2), torso=(-11, 14, 0), chest=(-13, 36, -3), hand=(-2.8, 13.0, -9.4), tip=(.86, .28, .42), arm_l=(-36, 0, -60), foot_r=(4.0, 0, .8, -30, 60))
    c.set(9.2, 'out_cubic', hips=(-9, 50, 0), hips_pos=(-1.0, -5.0, -5.2), chest=(-12, 44, -4), hand=(-5.4, 14.6, -6.0), tip=(.88, .30, -.36))
    c.set(13, 'inout_sine', hips=(-8, 46, 0), hips_pos=(-1.0, -4.6, -5.0), chest=(-11, 40, -3), hand=(-5.0, 14.8, -6.4), tip=(.90, .32, -.28))
    c.key(24, KAMAE, foot_l=(-2.8, 0, -8.6, 0, 4), foot_r=(3.6, 0, .8, 0, 46), hips_pos=(0, -2.4, -3.8), ease='inout_cubic')
    c.ev([6, 'hit'], [3.8, 'sound:hiden.hiryuusou.swing'], [4.8, 'fx:core/step_dust@root'])
    c.eye([(0, (7.0, -4.4, -14), (.10, .50, -.86)), (3.2, (10.6, -6.4, -9.5), (-.50, .70, -.40), 'inout_sine'), (5.2, (9.4, -8.0, -13), (-.40, .60, .70), 'in_quad'), (6.0, (4.0, -8.2, -15.4), (.10, .30, .95), 'linear', (14, -17, -1)), (7.0, (-3.4, -8.0, -14.4), (.86, .30, .42), 'linear', (8, -20, -1)),
           (9.2, (-7.0, -7.8, -12), (.92, .34, -.16), 'out_cubic', (5, -21, -1)), (13, (-6.8, -8.2, -12.2), (.92, .34, -.12), 'inout_sine', (5, -21, -1)), (24, *E_KAMAE, 'inout_cubic')])
    c.view('l', [(0, *OFF_L), (24, *OFF_L)])
    cam(c, (0, 0, 0, 0), (3.2, 0, -1.6, 1.0), (6.4, -1.4, 2.0, -1.6, 'in_quad'), (13, -.2, .5, -.3, 'out_sine'), (24, 0, 0, 0))
    return c


def hiryuu_6():
    """頭上の大回し（締め）: 両手で頭上に掲げて一回転半、体ごと回って地を這う一閃。吹き流しが輪になって降りる"""
    c = yari('hiryuu_6', 42, step=.25, fade=(3, 6))
    a = dict(KAMAE, hips=(4, 30, 0), hips_pos=(-.4, -2.6, -3.0), torso=(4, 8, 0), chest=(8, 16, 0), hand=(3.6, 27.4, -2.4), tip=(.88, .30, -.30), foot_l=(-3.2, 0, -7.6, 0, 6), foot_r=(3.8, 0, 1.6, 0, 44), arm_l=(150, 0, 18), forearm_l=(24, 0, 0), look=(2, 0, 0))
    c.key(0, a)
    # 頭上の輪: 上から見て時計回りに一回転半
    a0 = math.atan2(-.30, .88)
    for i in range(1, 9):
        t = .3 + i * 1.0
        an = a0 + (i / 8) ** 1.25 * math.radians(540)
        c.set(t, 'linear', tip=(math.cos(an) * .97, .20 - .10 * i / 8, math.sin(an) * .97), hand=(3.0 + .8 * math.cos(an), 29.6 + .5 * math.sin(i * 1.7), -2.0 + .8 * math.sin(an)), hips=(4, 30 - 9 * i, 0), chest=(9, 16 - 5 * i, 0), hips_pos=(.12 * i - .4, -2.6 + 2.2 * math.sin(i / 8 * math.pi * .9), -3.0 + .1 * i))
    c.key(9.4, a, hips=(3, -52, 0), hips_pos=(1.2, -1.8, -1.8), torso=(2, -14, 0), chest=(5, -28, 2), hand=(9.0, 25.0, 2.2), tip=(.62, .16, .76), arm_l=(80, 0, -20), look=(-2, 0, 0), foot_l=(-3.0, 1.6, -8.4, 10, 6), ease='smooth')
    hit = dict(a, hips=(-12, 18, 0), hips_pos=(-.2, -6.4, -5.4), torso=(-12, 10, 0), chest=(-16, 20, 0), hand=(4.6, 12.6, -12.8), tip=(-.04, -.20, -.98), off=0, foot_l=(-3.4, 0, -11.6, 0, 8), foot_r=(4.0, 0, 2.4, -46, 34), arm_l=(-40, 0, -56), forearm_l=(20, 0, 0), look=(-8, 0, 0), knee_l=18)
    c.key(10.5, hit, hips=(-4, -14, 0), chest=(-6, -6, 0), hips_pos=(.6, -4.2, -4.2), hand=(9.6, 17.6, -7.6), tip=(.80, .02, -.60), ease='in_quad')
    c.key(11.2, hit, ease='linear')
    c.key(12.2, hit, hips=(-13, 46, 0), chest=(-17, 40, -4), hips_pos=(-1.0, -7.0, -5.8), hand=(-3.4, 11.8, -10.4), tip=(-.88, -.18, -.42), ease='linear')
    end = dict(hit, hips=(-13, 58, 0), chest=(-17, 48, -6), hips_pos=(-1.2, -7.4, -5.8), hand=(-5.8, 12.4, -6.4), tip=(-.86, -.10, .50))
    c.key(14.6, end, ease='out_cubic')
    c.key(20, end, hips_pos=(-1.1, -6.6, -5.6), chest=(-14, 46, -5), tip=(-.88, -.06, .46), ease='inout_sine')
    c.key(29, end, hips_pos=(-1.0, -6.2, -5.4), chest=(-13, 44, -4), hand=(-5.4, 13.0, -6.8), ease='inout_sine')
    c.key(42, KAMAE, foot_l=(-2.8, 0, -9.0, 0, 4), foot_r=(3.6, 0, .4, 0, 46), hips_pos=(0, -2.4, -4.2), ease='inout_sine')
    c.ev([11.4, 'hit'], [1.0, 'sound:hiden.hiryuusou.spin'], [4.6, 'sound:hiden.hiryuusou.spin'], [9.4, 'sound:hiden.hiryuusou.big'], [10.8, 'fx:core/step_dust@root'], [11.4, 'shake:0.32'])
    ks = [(0, (6.2, 6.6, -13), (.86, .36, -.30), 'smooth', (17, -8, -2))]
    for i in range(1, 9):
        an = a0 + (i / 8) ** 1.25 * math.radians(540)
        ks.append((.3 + i, (7.4 + math.cos(an), 9.8 + .5 * math.sin(i * 1.7), -13 + math.sin(an)), (math.cos(an) * .97, .26, math.sin(an) * .97), 'linear', (19, -5, -2)))
    ks += [(9.4, (12.0, 3.4, -10), (.70, .30, .60), 'smooth', (18, -10, -2)), (10.5, (10.2, -5.0, -13.6), (.80, .06, -.58), 'in_quad'), (11.2, (4.4, -7.4, -16), (-.06, .04, -.99), 'linear'), (12.2, (-5.4, -8.6, -14), (-.90, .0, -.40), 'linear', (6, -19, -3)), (14.6, (-9.6, -9.4, -10.8), (-.96, .0, .1), 'out_cubic', (4, -20, -2)),
           (29, (-9.2, -9.8, -11), (-.96, .02, .05), 'inout_sine', (4, -20, -2)), (42, *E_KAMAE, 'inout_cubic')]
    c.eye(ks)
    c.view('l', [(0, (-7.4, -4.6, -12), (-13, -14, -4), 40), (8, (-8.6, -8.4, -11), (-14, -18, -4), 40), (12, *OFF_L, 'in_quad'), (42, *OFF_L)])
    cam(c, (0, 0, 0, 0), (9, 1.4, -2.0, 1.6), (11.4, -3.0, 2.4, -2.6, 'in_quad'), (16, -1.0, .8, -.8, 'out_cubic'), (29, -.4, .4, -.3), (42, 0, 0, 0))
    return c


def hiryuu_dash():
    """走り込み: 穂を先に、体が一本の矢になる"""
    c = yari('hiryuu_dash', 26, step=.25, mask='full', fade=(2, 4))
    a = dict(HIKI, hips=(-14, -40, 0), hips_pos=(.6, -4.6, 0), torso=(-12, -12, 0), foot_l=(-3.0, 0, -7.6, 0, 6), foot_r=(3.8, 0, 4.4, -40, 30))
    c.key(0, a, hand=(9.0, 15.0, 1.4))
    c.key(3.2, a, hand=(9.6, 15.6, 5.0), hips_pos=(.8, -5.6, .6), ease='out_sine')
    deep = dict(TSUKI, hips=(-24, 28, 0), hips_pos=(-.4, -5.0, -7.0), torso=(-14, 14, 0), chest=(-12, 34, 0), hand=(2.4, 19.0, -17.6), tip=(-.02, .02, -1.0), foot_l=(-3.2, 0, -13.0, 0, 4), foot_r=(4.0, 2.4, 6.4, -64, 20), arm_l=(-84, 0, -16), forearm_l=(4, 0, 0), look=(4, 0, 0))
    c.key(5.0, deep, hand=(3.8, 18.4, -13.0), ease='in_quad')
    c.key(5.8, deep, ease='linear')
    c.key(10, deep, hips_pos=(-.4, -5.8, -7.6), foot_r=(4.0, 0, 4.0, -50, 30), hand=(2.2, 19.0, -18.0), ease='out_cubic')
    c.key(14, deep, hips_pos=(-.4, -5.6, -7.2), foot_r=(4.0, 0, 2.6, -40, 34), ease='inout_sine')
    c.key(26, KAMAE, foot_l=(-2.8, 0, -8.6, 0, 4), foot_r=(3.6, 0, .8, 0, 46), hips_pos=(0, -2.4, -3.8), ease='inout_sine')
    c.ev([6, 'hit'], [3.4, 'sound:hiden.hiryuusou.big'], [3.6, 'fx:core/step_dust@root'], [6, 'shake:0.16'])
    c.eye([(0, (9.0, -7.0, -10), (-.2, .12, -.97)), (3.2, *E_HIKI, 'out_sine'), (5.0, (6.0, -5.6, -15), (-.16, .10, -.98), 'in_quad'), (5.8, (4.2, -4.6, -19), (-.12, .08, -.99), 'linear'), (14, (4.6, -5.0, -18), (-.13, .08, -.99), 'inout_sine'), (26, *E_KAMAE, 'inout_cubic')])
    c.view('l', [(0, *OFF_L), (26, *OFF_L)])
    cam(c, (0, 0, 0, 0), (3.2, 0, -1.4, .8, 'out_sine'), (6, -.8, 1.4, -.8, 'in_quad'), (14, 0, .3, 0, 'out_sine'), (26, 0, 0, 0))
    return c


def hiryuu_draw():
    """見得: 右の肩から抜き、体の右で一回し、中段にぴたりと据える"""
    c = yari('hiryuu_draw', 24, step=.25, fade=(2, 4))
    a = dict(KAMAE, hips=(0, -10, 0), hips_pos=(0, -1.6, 0), torso=(3, -2, 0), chest=(5, -2, 0), hand=(8.6, 25.0, 3.0), tip=(.20, .86, .46), arm_l=(20, 0, -24), forearm_l=(40, 0, 0), look=(0, 0, 0))
    c.key(0, a)
    c.key(2.6, a, hips_pos=(0, -2.6, .4), chest=(8, 2, 3), hand=(8.8, 26.4, 2.0), ease='inout_sine')
    for i in range(1, 11):
        an = math.radians(75 + 36 * i)
        t = 2.6 + i * 1.12
        c.set(t, 'linear', tip=(.10 * math.cos(an) - .10, math.sin(an), math.cos(an)), hand=(10.2, 21.0 + 1.6 * math.sin(an) - .3 * i, -3.4 - 1.4 * math.cos(an)), hips=(0, -10 - 1.6 * i, 0), chest=(4 - i, -3 - i, 0), arm_l=(30 + 4 * i, 0, -44 + 2.6 * i))
    c.key(15.6, KAMAE, hips_pos=(.4, -4.0, .9), chest=(-9, -14, 0), hand=(8.2, 12.4, -1.4), tip=(-.13, .02, -.99), ease='out_cubic')
    c.key(24, KAMAE, ease='inout_sine')
    c.ev([2.8, 'sound:hiden.hiryuusou.spin'], [8, 'sound:hiden.hiryuusou.spin'], [14.6, 'fx:core/step_dust@root'], [14.8, 'sound:hiden.hiryuusou.set'])
    ks = [(0, (10, 2, -8), (.1, .9, .4), 'smooth', (16, -13, -2)), (2.6, (10.4, 3.0, -9), (.1, .9, .4), 'smooth', (16, -13, -2))]
    for i in range(1, 11):
        an = math.radians(75 + 36 * i)
        ks.append((2.6 + i * 1.12, (11.4, -3.6 + .8 * math.sin(an), -13.6), (.14 + .04 * math.cos(an), math.sin(an), math.cos(an)), 'linear'))
    ks += [(15.6, (7.8, -8.2, -12.6), (-.20, .13, -.97), 'out_cubic'), (24, *E_KAMAE, 'inout_sine')]
    c.eye(ks)
    c.view('l', [(0, *OFF_L), (24, *OFF_L)])
    return c


def hiryuu_rest():
    """見得: 槍を立て、石突で地を打つ。吹き流しが遅れて降りる"""
    c = yari('hiryuu_rest', 46, step=.5, fade=(4, 6))
    up = dict(KAMAE, hips=(0, -12, 0), hips_pos=(0, -.6, 0), torso=(1, -4, 0), chest=(3, -8, 0), hand=(9.2, 17.0, -4.6), tip=(.06, 1.0, .02), arm_l=(-6, 0, -9), forearm_l=(16, 0, 0), look=(4, 14, 0), foot_r=(3.0, 0, 2.2, 0, 26), foot_l=(-2.6, 0, -1.8, 0, 8))
    c.key(0, KAMAE)
    c.set(5, 'inout_sine', hand=(9.8, 17.0, -4.4), tip=(.40, .50, -.76))
    c.key(10, up, hand=(9.2, 20.6, -4.8), ease='inout_sine')
    c.key(13, up, ease='in_quad')
    c.key(15, up, hand=(9.2, 17.4, -4.6), tip=(.09, 1.0, .02), hips_pos=(0, -1.1, 0), ease='out_cubic')
    c.key(33, up, tip=(.05, 1.0, .03), chest=(5, -7, 0), look=(5, 8, 0), ease='inout_sine')
    c.key(46, KAMAE, ease='inout_cubic')
    c.ev([13, 'sound:hiden.hiryuusou.butt'], [13, 'fx:core/step_dust@root'])
    c.eye([(0, *E_KAMAE), (6, (8.6, -5.4, -13), (.10, .80, -.55), 'inout_sine'), (11, (9.4, -4.2, -13), (.08, .99, -.05), 'inout_sine'), (13, (9.4, -6.6, -13), (.07, .99, -.05), 'in_quad'), (33, (9.4, -6.4, -13), (.08, .99, -.02), 'inout_sine'), (46, *E_KAMAE, 'inout_cubic')])
    c.view('l', [(0, *OFF_L), (46, *OFF_L)])
    return c


OVER = dict(KAMAE, hips=(2, -8, 0), hips_pos=(0, -1.8, 0), torso=(4, -2, 0), chest=(7, -4, 0), hand=(3.4, 30.6, -2.6), off=0, arm_l=(152, 0, 20), forearm_l=(22, 0, 0), look=(4, 0, 0), foot_r=(4.0, 0, 2.6, 0, 28), foot_l=(-4.0, 0, -2.8, 0, 16), knee_r=14, knee_l=14, elbow_r=20)


def spin(c, t0, t1, turns, y=.10, start=0.0, power=1.3, hand=(3.2, 30.6, -2.4), step=.75, ks=None, **o):
    """頭上の水平な輪。上から見て時計回り"""
    n = int(math.ceil((t1 - t0) / step))
    for i in range(1, n + 1):
        u = i / n
        an = math.radians(start) + u ** power * turns * 2 * math.pi
        t = t0 + (t1 - t0) * u
        c.set(t, 'linear', tip=(math.cos(an), y + .06 * math.sin(an * .5), math.sin(an)), hand=(hand[0] + .7 * math.cos(an), hand[1] + .4 * math.sin(an), hand[2] + .7 * math.sin(an)), chest=(7, -4 + 6 * math.sin(an), 3 * math.cos(an)), hips=(2, -8 + 4 * math.sin(an - .6), 2 * math.cos(an - .6)), hips_pos=(.5 * math.cos(an), -1.8 - .7 * math.sin(math.pi * u), .4 * math.sin(an)), **o)
        if ks is not None:
            ks.append((t, (5.6 + 1.0 * math.cos(an), 10.2 + .4 * math.sin(an), -14 + math.sin(an)), (math.cos(an), .20, math.sin(an)), 'linear', (18, -4, -2)))
    return c


def hiryuu_hirin():
    """緋輪: 頭上で二回し(〜10)、体ごと沈んで地を払う(12)。輪が開く"""
    c = yari('hiryuu_hirin', 34, step=.25, mask='full', fade=(3, 5))
    c.key(0, OVER, tip=(1, .1, 0))
    ks = [(0, (6.6, 10.2, -14), (1, .20, 0), 'smooth', (18, -4, -2))]
    spin(c, 0, 9.6, 2.35, power=1.35, ks=ks)
    low = dict(OVER, hips=(-10, 20, 0), hips_pos=(0, -6.8, -2.6), torso=(-12, 10, 0), chest=(-16, 24, 0), hand=(3.4, 12.0, -11.0), tip=(-.06, -.16, -.98), arm_l=(-46, 0, -62), forearm_l=(16, 0, 0), foot_r=(4.6, 0, 3.4, -30, 34), foot_l=(-3.8, 0, -7.2, 0, 14), look=(-4, 0, 0))
    c.key(11.0, low, hand=(9.4, 18.0, -6.4), tip=(.80, .05, -.60), hips=(-4, -14, 0), chest=(-6, -8, 0), hips_pos=(.4, -4.4, -1.6), ease='in_quad')
    c.key(11.8, low, ease='linear')
    c.key(12.8, low, hand=(-4.2, 12.0, -8.6), tip=(-.90, -.12, -.38), hips=(-10, 44, 0), chest=(-16, 40, -4), hips_pos=(-.6, -7.2, -3), ease='linear')
    c.key(15.4, low, hand=(-6.0, 13.6, -4.4), tip=(-.76, .04, .64), hips=(-9, 54, 0), chest=(-13, 46, -5), hips_pos=(-.8, -6.6, -3), ease='out_cubic')
    c.key(23, low, hand=(-5.6, 14.0, -5.0), tip=(-.80, .06, .58), hips=(-8, 50, 0), chest=(-11, 44, -4), hips_pos=(-.8, -6.0, -2.8), ease='inout_sine')
    c.key(34, KAMAE, hips_pos=(0, -2.4, -1.2), foot_l=(-2.8, 0, -6.0, 0, 2), foot_r=(3.6, 0, 3.4, 0, 46), ease='inout_sine')
    c.ev([12, 'hit'], [.8, 'sound:hiden.hiryuusou.spin'], [4.8, 'sound:hiden.hiryuusou.spin'], [9.6, 'sound:hiden.hiryuusou.big'], [11.6, 'fx:core/step_dust@root'])
    ks += [(11.0, (10.4, -4.4, -13.4), (.82, .08, -.56), 'in_quad'), (11.8, (4.2, -7.6, -16), (-.06, .04, -.99), 'linear'), (12.8, (-6.0, -8.6, -13.8), (-.92, .02, -.36), 'linear', (6, -19, -3)), (15.4, (-9.8, -9.2, -10.6), (-.96, .02, .14), 'out_cubic', (4, -20, -2)), (23, (-9.4, -9.6, -11), (-.96, .02, .1), 'inout_sine', (4, -20, -2)), (34, *E_KAMAE, 'inout_cubic')]
    c.eye(ks)
    c.view('l', [(0, (-7.4, -4.6, -12), (-13, -14, -4), 40), (9, (-8.6, -8.4, -11), (-14, -18, -4), 40), (12, *OFF_L, 'in_quad'), (34, *OFF_L)])
    cam(c, (0, 0, 0, 0), (9, 1.4, -1.6, 1.4), (12, -2.6, 2.0, -2.0, 'in_quad'), (17, -.6, .6, -.6, 'out_cubic'), (34, 0, 0, 0))
    return c


# 天へ投げる: 引いて(0) → 仰け反る(8) → 放つ(11)
SORI = dict(KAMAE, hips=(14, -34, 0), hips_pos=(.8, -4.4, 2.4), torso=(16, -10, 0), chest=(20, -18, 4), hand=(9.6, 14.8, 6.8), tip=(-.05, .72, -.69), off=0, arm_l=(134, 0, -6), forearm_l=(6, 0, 0), look=(44, 0, 0), foot_r=(3.9, 0, 5.2, 0, 50), foot_l=(-3.0, 0, -5.4, 10, 4), knee_r=20)
NAGE = dict(KAMAE, hips=(-4, 14, 0), hips_pos=(-.4, .2, -2.6), torso=(6, 6, 0), chest=(10, 18, -4), hand=(5.0, 32.4, -5.2), tip=(-.02, .93, -.37), off=0, arm_l=(-28, 0, -40), forearm_l=(20, 0, 0), look=(50, 0, 0), foot_r=(3.4, 0, 3.0, -52, 24), foot_l=(-3.0, 0, -5.8, 0, 4), knee_r=4)
E_SORI, E_NAGE = ((11.4, -6.4, -5.5), (-.12, .74, -.66)), ((6.4, 7.6, -15), (-.06, .90, -.44))
E_GONE = ((10.5, -15.5, -8.5), (-.1, .9, -.3))


def hiryuu_tentou():
    """天投: 腰まで引いて仰け反り、天へ投げ放つ(11)。落ちて来るまで右手を掲げ、振り下ろす(30)"""
    c = yari('hiryuu_tentou', 58, step=.25, mask='full', fade=(3, 6))
    c.key(0, KAMAE)
    c.key(6.0, SORI, ease='inout_sine')
    c.key(8.6, SORI, hips_pos=(.9, -5.2, 2.8), chest=(23, -21, 5), hand=(9.8, 14.0, 7.4), ease='out_sine')
    c.key(10.2, NAGE, hand=(7.4, 28.0, -2.0), hips_pos=(0, -1.4, -.6), chest=(14, 4, 0), torso=(10, 0, 0), ease='in_quad')
    c.key(11, NAGE, ease='linear')
    c.key(13, NAGE, hand=(4.6, 32.8, -5.6), hips_pos=(-.5, .8, -3.0), ease='out_cubic')
    wait = dict(NAGE, hips=(0, -8, 0), hips_pos=(0, -1.2, -.6), torso=(3, -2, 0), chest=(6, -4, 0), hand=(6.2, 32.0, -3.0), arm_l=(-10, 0, -22), forearm_l=(24, 0, 0), look=(40, 0, 0), foot_r=(3.2, 0, 2.6, 0, 28), foot_l=(-2.8, 0, -3.6, 0, 6), knee_r=10)
    c.key(19, wait, ease='inout_sine')
    c.key(27, wait, hips_pos=(0, -1.5, -.4), chest=(9, -8, 0), hand=(7.0, 31.6, -1.4), look=(30, 0, 0), ease='inout_sine')
    cut = dict(wait, hips=(-10, 16, 0), hips_pos=(-.2, -4.4, -3.0), torso=(-9, 8, 0), chest=(-12, 20, 0), hand=(3.4, 14.6, -12.6), tip=(0, -.5, -.86), look=(-4, 0, 0), foot_l=(-3.0, 0, -7.2, 0, 6), foot_r=(3.6, 0, 2.6, -30, 30), arm_l=(-44, 0, -40))
    c.key(30, cut, ease='in_quad')
    c.key(32, cut, hips_pos=(-.2, -5.0, -3.2), hand=(3.0, 13.4, -12.4), ease='out_cubic')
    c.key(44, cut, hips_pos=(-.2, -4.0, -2.8), chest=(-9, 18, 0), ease='inout_sine')
    c.key(58, KAMAE, hips_pos=(0, -2.4, -1.2), foot_l=(-2.8, 0, -6.2, 0, 2), foot_r=(3.6, 0, 3.2, 0, 46), ease='inout_cubic')
    c.ev([11, 'hit'], [7, 'sound:hiden.hiryuusou.big'], [10.4, 'fx:core/step_dust@root'], [29.6, 'fx:core/step_dust@root'])
    c.eye([(0, *E_KAMAE), (6, *E_SORI, 'inout_sine'), (8.6, (11.8, -7.6, -4.5), (-.12, .74, -.66), 'out_sine'), (10.2, (8.6, 3.6, -13), (-.08, .86, -.5), 'in_quad', (18, -10, -3)), (11, *E_NAGE, 'linear', (17, -6, -4)), (13.5, (6.0, 8.0, -15), (-.06, .9, -.4), 'out_cubic', (17, -6, -4)), (19, (11.4, 1.0, -10), (-.1, .9, -.3), 'inout_sine', (18, -12, -3)),
           (27, (11.6, 1.6, -9.5), (-.1, .9, -.3), 'inout_sine', (18, -12, -3)), (30, (5.6, -6.4, -15), (0, .1, -1), 'in_quad'), (33, (5.6, -7.6, -14.6), (0, .1, -1), 'out_cubic'), (44, (6.4, -8.6, -13.6), (0, .1, -1), 'inout_sine'), (58, *E_KAMAE, 'inout_cubic')])
    c.view('l', [(0, *OFF_L), (6, (-6.4, -1.0, -13), (-13, -11, -4), 40, 'inout_sine'), (9, (-6.4, -.4, -13), (-13, -10, -4), 40), (12, *OFF_L, 'in_quad'), (58, *OFF_L)])
    cam(c, (0, 0, 0, 0), (8, 2.4, -.8, .8), (11.4, -1.4, .8, -.6, 'in_quad'), (18, 0, 0, 0, 'out_sine'), (27, .6, 0, 0), (30.4, -2.4, .4, -.4, 'in_quad'), (40, 0, 0, 0, 'out_sine'), (58, 0, 0, 0))
    return c


def hiryuu_tenshou():
    """奥義・緋龍天昇（210 tick）。0 頭上で回す → 14 止め → 17 槍を横に構える → 26 仰け反って天へ投げる(29) → 見上げる → 86 右手を掲げて龍に狙いを示す → 110 振り下ろす → 116 背を向けて腕を組む → 168 槍が落ちて来る → 188 抜く → 210 構え"""
    c = yari('hiryuu_tenshou', 210, step=.25, mask='full', fade=(4, 6))
    ks = [(0, (6.6, 10.2, -14), (1, .20, 0), 'smooth', (18, -4, -2))]
    c.key(0, OVER, tip=(1, .1, 0))
    spin(c, 0, 13.4, 3.0, power=1.45, step=.6, ks=ks)
    # 横一文字: 右手一本で槍を真横に。穂は左、石突は右の背へ
    yoko = dict(KAMAE, hips=(0, 6, 0), hips_pos=(0, -4.6, .4), torso=(-4, 2, 0), chest=(-6, 4, 0), hand=(9.6, 19.4, -3.0), tip=(-1.0, .05, .04), off=0, arm_l=(24, 0, -74), forearm_l=(10, 0, 0), look=(0, 0, 0), foot_r=(6.2, 0, 1.6, 0, 40), foot_l=(-6.2, 0, -1.6, 0, 34), knee_r=26, knee_l=26, elbow_r=0)
    yoko.update(hand=(4.6, 18.4, -9.0), tip=(-1.0, .03, .10), arm_l=(40, 0, -60), forearm_l=(26, 0, 0))
    c.key(15.6, yoko, ease='out_cubic')
    c.key(17, yoko, hips_pos=(0, -5.2, .5), ease='out_sine')
    c.key(24.6, yoko, hips_pos=(0, -5.7, .6), chest=(-8, 5, 0), hand=(4.4, 18.0, -9.2), ease='inout_sine')
    c.key(27.2, SORI, hips=(18, -34, 0), torso=(22, -10, 0), chest=(26, -18, 4), hips_pos=(.8, -4.8, 3.2), hand=(9.8, 13.6, 8.0), ease='inout_sine')
    c.key(28.4, NAGE, hand=(7.4, 28.0, -2.0), hips_pos=(0, -1.4, -.6), chest=(14, 4, 0), torso=(10, 0, 0), ease='in_quad')
    c.key(29.2, NAGE, ease='linear')
    c.key(31.4, NAGE, hand=(4.6, 32.8, -5.6), hips_pos=(-.5, 1.0, -3.0), ease='out_cubic')
    # 見送る: 右手はゆるく下り、天を仰ぐ。胸は息をしている
    P = dict(STANCE, hips=(0, -14, 0), hips_pos=(0, -1.0, 0), torso=(4, -4, 0), chest=(8, -6, 0), look=(46, 0, 0), hand=(9.4, 12.4, -1.6), tip=(0, -.4, -.9), off=0, arm_l=(-8, 0, -14), forearm_l=(18, 0, 0), foot_r=(3.4, 0, 2.8, 0, 30), foot_l=(-3.0, 0, -3.0, 0, 8), knee_r=10, knee_l=8, elbow_r=10)
    c.key(40, P, ease='inout_sine')
    c.key(47, P, hips_pos=(.3, -1.4, .2), chest=(10, -5, 1), look=(48, 2, 0), ease='inout_sine')
    # 白い光で腕をかざす → 龍の影が頭上を過ぎる。首が右から前へ追う
    c.key(54, P, hips_pos=(0, -2.4, 1.2), torso=(0, -8, 0), chest=(4, -14, 0), hand=(2.4, 26.4, -8.6), look=(34, 0, 0), ease='inout_sine')
    c.key(62, P, hips_pos=(0, -2.2, 1.0), hand=(3.0, 26.0, -8.4), look=(44, 10, 0), ease='inout_sine')
    c.key(72, P, hips_pos=(.2, -1.2, .2), chest=(10, -8, 0), look=(44, -26, 0), ease='inout_sine')
    c.key(82, P, hips_pos=(0, -1.5, 0), chest=(9, -10, 0), look=(36, -20, 0), ease='inout_sine')
    # 掲げる
    up = dict(P, hips=(2, -22, 0), hips_pos=(0, -1.6, .4), torso=(5, -6, 0), chest=(10, -12, 0), hand=(7.6, 33.0, -1.6), tip=(0, .9, -.3), look=(24, -6, 0), arm_l=(-22, 0, -30), forearm_l=(26, 0, 0), foot_l=(-3.0, 0, -4.4, 0, 6), foot_r=(3.6, 0, 3.4, 0, 36))
    c.key(90, up, ease='out_cubic')
    c.key(99, up, hips_pos=(0, -2.0, .6), chest=(12, -14, 0), hand=(8.0, 32.8, -.8), ease='inout_sine')
    c.key(107.6, up, hips_pos=(0, -2.6, 1.0), chest=(14, -18, 2), hand=(8.8, 31.6, 1.2), look=(16, -2, 0), ease='inout_sine')
    cut = dict(up, hips=(-12, 18, 0), hips_pos=(-.2, -4.8, -3.4), torso=(-10, 9, 0), chest=(-13, 22, 0), hand=(3.6, 17.0, -13.6), tip=(0, -.2, -1), look=(0, 0, 0), foot_l=(-3.0, 0, -7.8, 0, 6), foot_r=(3.6, 0, 2.6, -34, 30), arm_l=(-50, 0, -36))
    c.key(110, cut, ease='in_quad')
    c.key(112, cut, hips_pos=(-.2, -5.2, -3.6), ease='out_cubic')
    # 背を向ける: 右足を軸に、左へ半回転。衣が爆風になびく
    c.key(116, STANCE, hips=(-2, 96, 0), hips_pos=(-.2, -2.0, -1.6), torso=(-2, 6, 0), chest=(0, 8, 0), look=(0, 118, 0), lookw=1, hand=(2.0, 15.0, -7.0), plantw_r=.2, reach_r=(1.0, 16.4, -5.8), reach_l=(-3.0, 15.6, -5.6), reachw_r=.8, reachw_l=.8, elbow_r=14, elbow_l=14,
          foot_r=(1.6, 0, -4.4, 0, -80), foot_l=(-1.6, 1.4, 1.6, 0, 96), knee_r=0, knee_l=0, ease='inout_sine')
    kumi = dict(STANCE, hips=(0, 180, 0), hips_pos=(0, -.5, -1.0), torso=(2, 0, 0), chest=(4, 0, 0), look=(-6, 180, 0), lookw=1, reach_r=(-3.4, 18.4, -4.7), reach_l=(3.4, 16.9, -5.2), reachw_r=1, reachw_l=1, plantw_r=0, elbow_r=20, elbow_l=20, hand=(-6, 18, 4), arm_l=(30, 0, -13), forearm_l=(58, 0, 0),
                foot_r=(-2.9, 0, -1.6, 0, -166), foot_l=(2.9, 0, -.4, 0, 194), knee_r=6, knee_l=6)
    c.key(120.5, kumi, ease='out_cubic')
    # 爆風で前へ半歩押されかけて、こらえる
    c.key(124, kumi, torso=(-5, 0, 0), chest=(-3, 0, 0), hips_pos=(0, -1.6, -.2), look=(-14, 180, 0), ease='out_cubic')
    c.key(130, kumi, torso=(1, 0, 0), chest=(5, 2, 0), hips_pos=(0, -.7, -1.0), look=(-4, 180, 0), ease='inout_sine')
    c.key(140, kumi, torso=(0, 0, 0), chest=(2, 0, 1), hips_pos=(.2, -1.0, -.8), look=(-7, 178, 0), ease='inout_sine')
    c.key(150, kumi, chest=(5, -1, 0), hips_pos=(-.1, -.6, -1.0), look=(-3, 182, 0), ease='inout_sine')
    c.key(160, kumi, chest=(3, 0, 0), look=(4, 178, 0), ease='inout_sine')
    # 傍らに槍が立つ(168)。目だけで見て、右手を伸ばす
    c.key(168, kumi, chest=(4, 2, 0), look=(-6, 150, 0), hips_pos=(0, -.8, -1.0), ease='inout_sine')
    tk = dict(kumi, reachw_r=0, reachw_l=0, plantw_r=1, hips=(0, 168, 0), chest=(2, -16, 0), look=(-4, 146, 0), hand=(-12.0, 26.0, -1.6), tip=(0, -1.0, .02), elbow_r=8, arm_l=(4, 0, -12), forearm_l=(26, 0, 0), hips_pos=(-.6, -1.2, -1.0))
    c.key(176, tk, ease='inout_sine')
    # 傍らの槍に手を掛けて、見得
    c.key(183, tk, chest=(5, -15, 0), hips_pos=(-.7, -1.5, -.9), look=(-6, 158, 0), ease='inout_sine')
    c.key(189, tk, hips_pos=(-.8, -1.6, -.9), hand=(-12.0, 25.6, -1.6), ease='inout_sine')
    # 抜いて、前へ向き直りながら一回し
    c.key(193, tk, hips=(2, 140, 0), chest=(6, -6, 0), hand=(-9.6, 30.0, 0), tip=(.30, -.94, .1), look=(4, 90, 0), foot_r=(2.6, 1.0, -1.0, 0, -110), foot_l=(1.0, 0, 1.6, 0, 130), hips_pos=(-.4, -1.0, -.6), ease='inout_sine')
    c.key(197, KAMAE, hips=(2, 60, 0), hips_pos=(0, -1.4, -.2), torso=(2, 0, 0), chest=(6, 8, 0), hand=(3.0, 29.4, -3.4), tip=(.70, .30, .62), foot_r=(3.6, 0, 1.6, 0, -20), foot_l=(-1.6, .8, 1.0, 0, 60), look=(4, 20, 0), arm_l=(60, 0, -50), reachw_r=0, reachw_l=0, plantw_r=1, ease='smooth')
    c.key(201, KAMAE, hips=(2, -6, 0), hips_pos=(0, -1.8, 0), chest=(4, -8, 0), hand=(9.4, 24.0, -3.2), tip=(.60, .56, -.56), foot_l=(-2.8, .6, -3.4, 0, 8), reachw_r=0, reachw_l=0, plantw_r=1, ease='smooth')
    c.key(205, KAMAE, hips_pos=(.4, -3.8, .8), chest=(-8, -14, 0), reachw_r=0, reachw_l=0, plantw_r=1, ease='out_cubic')
    c.key(210, KAMAE, reachw_r=0, reachw_l=0, plantw_r=1, ease='inout_sine')
    c.ev([.6, 'sound:hiden.hiryuusou.spin'], [5.4, 'sound:hiden.hiryuusou.spin'], [9.4, 'sound:hiden.hiryuusou.spin'], [15.2, 'sound:hiden.hiryuusou.set'], [15.2, 'fx:core/step_dust@root'], [27.8, 'sound:hiden.hiryuusou.big'], [109, 'fx:core/step_dust@root'], [193, 'sound:hiden.hiryuusou.spin'], [205, 'fx:core/step_dust@root'], [205, 'sound:hiden.hiryuusou.set'])
    ks += [(15.6, (8.4, -5.0, -14), (-.99, .10, -.08), 'out_cubic'), (24.6, (8.2, -5.6, -14), (-.99, .09, -.08), 'inout_sine'), (27.2, (11.8, -8.0, -4), (-.12, .74, -.66), 'inout_sine'), (28.4, (8.6, 3.6, -13), (-.08, .86, -.5), 'in_quad', (18, -10, -3)), (29.2, *E_NAGE, 'linear', (17, -6, -4)), (31.4, (6.0, 8.0, -15), (-.06, .9, -.4), 'out_cubic', (17, -6, -4)), (40, *E_GONE, 'inout_sine'),
           (50, *E_GONE), (53.4, (12.0, -6.6, -13.5), (0, .9, -.3), 'out_cubic', (15, -15, -4)), (56.6, (12.4, -7.2, -13.2), (0, .9, -.3), 'inout_sine', (15, -15, -4)), (61, *E_GONE, 'inout_sine'), (86, *E_GONE), (92, (12.8, -7.8, -14.5), (0, .9, -.3), 'out_cubic', (14, -17, -6)), (100, (12.8, -7.4, -14.4), (0, .9, -.3), 'inout_sine', (14, -17, -6)), (107.6, (13.2, -5.6, -13.0), (0, .9, -.3), 'inout_sine', (15, -16, -5)),
           (110, (4.6, -5.0, -15.5), (0, -.1, -1), 'in_quad'), (112.5, (4.6, -6.4, -15), (0, -.1, -1), 'out_cubic'), (120, *E_GONE, 'inout_sine'), (170, *E_GONE), (177, (9.8, -6.0, -13), (.02, -.99, -.05), 'inout_sine'), (190, (9.8, -6.8, -13), (.02, -.99, -.05), 'inout_sine'), (194, (10.6, 1.0, -12.5), (.1, -.95, .1), 'out_cubic', (17, -12, -3)),
           (198, (11.2, 1.0, -11.5), (.3, .3, .9), 'smooth', (17, -12, -3)), (201.5, (10.8, -1.0, -12.5), (.3, .8, -.5), 'smooth', (16, -14, -3)), (205.4, (7.8, -8.4, -12.6), (-.20, .13, -.97), 'out_cubic'), (210, *E_KAMAE, 'inout_sine')]
    c.eye(ks)
    c.view('l', [(0, (-6.4, 6.0, -13), (-15, -7, -4), 40), (13, (-6.4, 6.0, -13), (-15, -7, -4), 40), (16, (-9.0, -7.0, -12), (-14, -16, -4), 40, 'out_cubic'), (24, (-9.0, -7.4, -12), (-14, -16, -4), 40), (28, *OFF_L, 'inout_sine'), (210, *OFF_L)])
    cam(c, (0, 0, 0, 0), (12, 1.2, -1.4, 1.2), (16, -1.2, .4, 0, 'out_cubic'), (25, -.4, 0, 0), (28, 2.4, -.8, .8), (30, -1.4, .8, -.6, 'in_quad'), (40, 0, 0, 0, 'out_sine'), (107, 1.0, 0, 0), (110.6, -2.8, .4, -.6, 'in_quad'), (124, 0, 0, 0, 'out_sine'), (200, 0, 0, 0))
    return c


ALL = [hiryuu_kamae, hiryuu_run, hiryuu_in, hiryuu_1, hiryuu_2, hiryuu_3, hiryuu_4, hiryuu_5, hiryuu_6, hiryuu_dash, hiryuu_draw, hiryuu_rest, hiryuu_hirin, hiryuu_tentou, hiryuu_tenshou]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    return out
