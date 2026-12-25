"""墨染流（大筆）の動き。両手で柄を握り、払いの終わりでは左手を離して釣り合いを取る。
書き方は nk/wield.py。hand=右の手首（モデル座標） tip=穂の向き off=左手の握り(1/0)"""
import math

import numpy as np

from ..wield import WieldClip
from .clips_move import RUN_FOOT, _s, _v, feet, wave
from .poses import STANCE

# 脇構え: 左足前、得物を右脇の低い所に置き、穂は地の少し上で墨を滴らせる
KAMAE = dict(STANCE, hips=(0, -22, 0), hips_pos=(0, -2.0, .4), torso=(-5, -8, 0), chest=(-8, -14, 0), head=(12, 42, 0), hand=(7.6, 12.6, -.6), tip=(.80, -.36, .30), off=1,
             foot_r=(3.4, 0, 4.4, 0, 40), foot_l=(-2.8, 0, -4.2, 0, 4), knee_r=14, knee_l=10, elbow_r=20, arm_l=(20, 0, -40), forearm_l=(40, 0, 0), look=(-2, 0, 0))
E_KAMAE = ((5.0, -5.8, -13.5), (.86, .16, -.50))


def fude(name, length, loop='once', **k):
    k.setdefault('fade', (3, 4))
    return WieldClip('player/' + name, length, loop, **k)


def fude_kamae():
    c = fude('fude_kamae', 64, 'loop', fade=(4, 5))
    c.key(0, KAMAE)
    c.set(17, hips_pos=(.5, -2.5, .5), chest=(-10.5, -13, .8), hand=(7.8, 12.0, -.4), tip=(.80, -.33, .33), look=(-1, 1, 0))
    c.set(33, hips_pos=(-.2, -2.1, .2), chest=(-7.5, -15.5, -.6), hand=(7.4, 12.8, -.8), tip=(.81, -.38, .27), look=(-3, -1, 0))
    c.set(49, hips_pos=(-.5, -2.45, .3), chest=(-10, -14.5, -.4), hand=(7.7, 12.2, -.5), tip=(.80, -.34, .31), look=(-1, 0, 0))
    c.key(64, KAMAE)
    c.lag(hand=1.5, tip=3)
    g, d = E_KAMAE
    c.eye([(0, g, d), (17, (5.1, -6.2, -13.5), (.86, .12, -.52)), (33, (4.9, -5.7, -13.6), (.86, .18, -.49)), (49, (5.1, -6.1, -13.4), (.87, .13, -.50)), (64, g, d)])
    return c


def fude_run():
    """穂を後ろへ低く引きずって走る。右手一本、左腕は流す"""
    c = fude('fude_run', 10, 'loop', fade=(3, 4), speed=4.8)
    feet(c, RUN_FOOT)
    wave(c, 'hips_pos', (0, -3.2, -.2), (.35, .95, .35), 2, -.19)
    wave(c, 'hips', (-18, -6, 0), (2, 10, 3), 1, .25)
    wave(c, 'torso', (-16, -4, 0), (0, -5, -2), 1, .22)
    wave(c, 'chest', (-16, -8, 2), (0, -8, -2.5), 1, .20)
    wave(c, 'head', (46, 16, 0), (2.5, 3, 1.5), 1, .16)
    wave(c, 'hand', (8.6, 11.4, -1.4), (.4, .8, .7), 2, -.30)
    wave(c, 'tip', (.30, -.30, .90), (.05, .045, 0), 2, -.42)
    c.key(0, off=0)
    c.add(lambda t, v: v.update({'arm_l': _v(-50 + 7 * _s(t, 10, 2, -.30) - 5 * _s(t, 10, 1, .1), 8, -18 - 4 * _s(t, 10, 2, -.05)), 'forearm_l': _v(16 + 8 * _s(t, 10, 2, -.42), 0, 0),
                                 'arm_r': _v(-20, 0, 20)}))
    c.ev([0, 'fx:core/step_dust@root'], [5, 'fx:core/step_dust@root'])
    c.eye([(0, (8.4, -7.2, -12.5), (.55, -.42, -.10)), (2.5, (8.2, -6.4, -12.8), (.55, -.36, -.12)), (5, (8.6, -7.3, -12.4), (.56, -.42, -.10)), (7.5, (8.3, -6.4, -12.8), (.55, -.36, -.12)), (10, (8.4, -7.2, -12.5), (.55, -.42, -.10))])
    c.view('l', [(0, (-9.6, -8.0, -11), (-14, -15, -4), 50), (5, (-9.2, -7.2, -11.4), (-14, -14.5, -4), 50), (10, (-9.6, -8.0, -11), (-14, -15, -4), 50)])
    return c


def _wheel(c, n, L, hand, r=1.0, lead=0.0):
    """体の右で得物を回す。傾いた輪の上を穂が走る（下を通る時は外側、上を通る時は頭の上）"""
    def tip(t):
        a = 2 * math.pi * n * t / L + lead
        a += .16 * math.sin(a - .6)              # 落ちる側で速く、上がる側で溜める
        e1, e2 = np.array([0, .10, -1.0]), np.array([-.60, .80, .06])
        return e1 * math.cos(a) + e2 * math.sin(a)
    c.ch['tip'] = tip
    return c


def fude_in():
    """印のかわりに大筆を一回し（12 tick）。切った風で字が灯る"""
    c = fude('fude_in', 12, 'loop', fade=(3, 3))
    _wheel(c, 1, 12, None, lead=math.radians(200))
    wave(c, 'hips_pos', (.2, -2.3, .2), (.5, .5, .3), 1, .15)
    wave(c, 'hips', (2, -14, 0), (2, 5, 2), 1, .20)
    wave(c, 'torso', (-3, -4, -3), (2, 4, 2), 1, .12)
    wave(c, 'chest', (-4, -8, -6), (3, 7, 3.5), 1, .05)
    wave(c, 'hand', (9.6, 20.6, -5.0), (.7, 1.5, 1.4), 1, .36)
    wave(c, 'arm_l', (24, 0, -46), (7, 0, 6), 1, .55)
    wave(c, 'forearm_l', (38, 0, 0), (9, 0, 0), 1, .45)
    wave(c, 'look', (-2, 0, 0), (1, 2, 0), 1, .2)
    c.key(0, off=0, foot_r=KAMAE['foot_r'], foot_l=KAMAE['foot_l'], knee_r=14, knee_l=10, elbow_r=40, arm_r=(80, 0, 60))
    c.ev([2.0, 'sound:hiden.oofude.spin'])
    ks = []
    for i in range(13):
        a = 2 * math.pi * i / 12 + math.radians(200)
        # 輪は体の右に立て、的のある真ん中を通さない
        d = np.array([.12, 0, -.05]) + np.array([.02, -.10, -1.0]) * math.cos(a) + np.array([.16, 1.0, .05]) * math.sin(a)
        ks.append((i, (11.2 + .4 * math.cos(a), -6.2 + .8 * math.sin(a), -15.0), tuple(d)))
    c.eye(ks)
    c.view('l', [(0, (-8.6, -6.4, -12), (-13.5, -13.5, -4), 40), (6, (-8.2, -5.6, -12.4), (-13.5, -13, -4), 44), (12, (-8.6, -6.4, -12), (-13.5, -13.5, -4), 40)])
    return c


# 弧を引く: 0-7 沈んで溜める / 7-10 跳びながら右の下から頭上を越えて左の下まで一息に / 着地 / 残心
T0, T1 = 7.0, 10.0


def fude_tora():
    c = fude('fude_tora', 40, mask='full', fade=(3, 5), step=.25)
    deep = dict(KAMAE, hips=(4, -46, 0), hips_pos=(1.4, -5.0, 1.6), torso=(-10, -16, 0), chest=(-12, -26, -4), hand=(8.4, 10.6, 3.6), tip=(.80, -.30, .52), look=(12, 6, 0),
                foot_r=(4.8, 0, 5.4, 0, 60), foot_l=(-3.0, 0, -4.4, 0, 2), knee_r=22, footw_r=1, footw_l=1, leg_r=(-14, 0, 12), shin_r=(-40, 0, 0), leg_l=(40, 0, -8), shin_l=(-74, 0, 0))
    c.key(0, KAMAE, hand=(9.0, 15.0, -3), tip=(.55, .20, -.6), footw_r=1, footw_l=1, leg_r=(-14, 0, 12), shin_r=(-40, 0, 0), leg_l=(40, 0, -8), shin_l=(-74, 0, 0))
    c.key(4.2, deep, ease='inout_sine')
    c.key(6.4, deep, hips_pos=(1.7, -5.9, 1.9), chest=(-15, -30, -5), hand=(8.2, 9.8, 4.4), tip=(.76, -.28, .60), ease='out_sine')
    # 一息: 三つの鍵で弧の右・頂・左を通す。穂の時刻は墨の弧(FX)と同じ T0→T1
    c.set(7.3, 'in_quad', hips=(0, -20, 0), hips_pos=(.8, 1.0, 0), torso=(0, -4, 0), chest=(2, -2, 2), hand=(10.2, 17.0, -4.0), tip=(.95, .02, -.16), look=(14, 4, 0))
    c.set(8.5, 'linear', hips=(4, 12, 0), hips_pos=(0, 8.2, -.6), torso=(6, 8, 2), chest=(9, 16, 4), hand=(4.4, 27.6, -4.6), tip=(.08, .99, -.24), footw_r=0, footw_l=0, off=.55, look=(18, 0, 0))
    c.set(9.6, 'linear', hips=(-2, 40, 0), hips_pos=(-.6, 9.4, -1.6), torso=(-2, 14, 0), chest=(-6, 32, -4), hand=(-3.6, 22.0, -8.0), tip=(-.90, .16, -.34), off=0, look=(8, 0, 0))
    c.set(11, 'out_cubic', hips=(-4, 52, 0), hips_pos=(-1.0, 7.4, -2.2), torso=(-6, 16, 0), chest=(-12, 38, -7), hand=(-5.4, 17.0, -7.0), tip=(-.84, -.42, .12), look=(2, 0, 0),
          leg_r=(-6, 0, 20), shin_r=(-62, 0, 0), leg_l=(58, 0, -10), shin_l=(-84, 0, 0), arm_l=(-30, 0, -72), forearm_l=(26, 0, 0))
    land = dict(KAMAE, hips=(-6, 44, 0), hips_pos=(-1.4, -4.6, -1.0), torso=(-10, 14, 0), chest=(-14, 34, -8), hand=(-4.8, 14.6, -6.6), tip=(-.90, -.30, .20), off=0, look=(0, 0, 0),
                foot_r=(4.4, 0, 4.0, 0, 30), foot_l=(-4.2, 0, -5.2, 0, 20), knee_r=18, knee_l=16, footw_r=1, footw_l=1, leg_r=(-6, 0, 20), shin_r=(-62, 0, 0), leg_l=(58, 0, -10), shin_l=(-84, 0, 0),
                arm_l=(-34, 0, -66), forearm_l=(30, 0, 0))
    c.key(14.4, land, ease='in_quad')
    c.key(16.4, land, hips_pos=(-1.6, -6.0, -1.2), chest=(-18, 34, -8), tip=(-.90, -.26, .26), ease='out_cubic')
    c.key(19.6, land, hips_pos=(-1.4, -4.4, -1.0), chest=(-12, 32, -7), ease='inout_sine')
    c.key(29, land, hips_pos=(-1.2, -4.0, -.9), chest=(-10, 30, -6), hand=(-4.4, 15.2, -6.8), arm_l=(-24, 0, -60), ease='inout_sine')
    c.key(40, KAMAE, footw_r=1, footw_l=1, leg_r=(-6, 0, 20), shin_r=(-62, 0, 0), leg_l=(58, 0, -10), shin_l=(-84, 0, 0), ease='inout_cubic')
    c.lag(arm_l=.8, look=.3)
    c.ev([5.6, 'sound:hiden.oofude.big'], [6.6, 'fx:core/step_dust@root'], [14.4, 'fx:core/step_dust@root'], [14.4, 'sound:hiden.oofude.step'])
    c.eye([(0, (6.4, -4.4, -13), (.65, .3, -.65)), (5, (10.4, -8.2, -9.5), (.86, -.42, -.28), 'inout_sine'), (6.6, (10.8, -8.6, -9), (.84, -.44, -.30), 'out_sine'), (7.4, (11.8, -2.6, -14), (.35, .80, -.48), 'in_quad', (15, -12, -4)),
           # 画面の縁を右下→上→左下と回る。真ん中の的は隠さない
           (8.5, (9.2, 6.2, -15), (-.45, .80, -.40), 'linear', (17, 5, -6)), (9.6, (-1.0, 9.8, -16), (-.95, .10, -.30), 'linear', (9, 17, -6)), (11.2, (-12.6, 2.0, -13.4), (-.28, -.90, -.34), 'linear', (-21, -6, -3)), (12.6, (-12.8, -7.0, -12.6), (-.62, -.68, -.38), 'smooth', (-6, -21, -2)), (14.6, (-10.2, -10.8, -12.6), (-.84, -.34, -.42), 'out_sine', (3, -20, -2)),
           (27, (-8.6, -9.6, -12.4), (-.84, -.32, -.42), 'inout_sine', (4, -20, -2)), (31.5, (0, -13.5, -13), (-.30, -.10, -.95), 'inout_sine', (8, -20, -3)), (35.5, (5.4, -11, -13.5), (.52, .02, -.85), 'smooth', (12, -18, -4)), (40, *E_KAMAE, 'inout_cubic')])
    c.cam(rot=[[0, 0, 0, 0], [6.4, -1.2, -1.5, 1.4, 'inout_sine'], [8.5, 1.8, 0, 0, 'in_quad'], [11, -.6, 2.4, -2.2, 'out_cubic'], [14.6, -1.8, 1.2, -1.0], [18, 0, .4, -.2, 'out_sine'], [40, 0, 0, 0, 'inout_sine']])
    return c


def fude_1():
    """横: 右脇から左へ、腰の高さの薙ぎ"""
    c = fude('fude_1', 26, step=.25, fade=(3, 4))
    a = dict(KAMAE, hips=(2, -40, 0), hips_pos=(1.2, -3.0, 1.2), torso=(-6, -14, 0), chest=(-8, -24, 0), hand=(8.6, 13.0, 3.0), tip=(.78, -.10, .62))
    c.key(0, a, hips=(1, -34, 0), chest=(-8, -20, 0), hand=(8.6, 13.0, 1.6), tip=(.86, -.14, .48))
    c.key(6.2, a, hips_pos=(1.6, -4.0, 1.8), hips=(3, -48, 0), chest=(-10, -30, -2), hand=(8.0, 13.6, 4.6), tip=(.62, .02, .78), ease='inout_sine')
    c.set(8.2, 'in_quad', hips=(-3, -6, 0), hips_pos=(.2, -3.4, -.6), torso=(-6, 4, 0), chest=(-8, 8, 0), hand=(8.8, 15.6, -5.4), tip=(.86, .02, -.50), foot_l=(-3.0, 0, -7.4, 0, 6))
    c.set(9.2, 'linear', hips=(-5, 24, 0), hips_pos=(-.6, -3.4, -2.0), torso=(-7, 12, 0), chest=(-8, 24, 0), hand=(3.0, 16.0, -9.6), tip=(-.22, -.04, -.97), off=1)
    c.set(10.2, 'linear', hips=(-6, 44, 0), hips_pos=(-1.0, -3.6, -2.6), torso=(-7, 16, 0), chest=(-8, 38, 0), hand=(-4.0, 16.0, -7.6), tip=(-.95, .02, -.30), off=.2, foot_r=(3.8, 0, 3.2, -30, 60))
    c.set(12.2, 'out_cubic', hips=(-6, 52, 0), hips_pos=(-1.1, -3.8, -2.7), torso=(-7, 18, 0), chest=(-9, 46, -3), hand=(-6.4, 16.6, -4.2), tip=(-.76, .16, .62), off=0, arm_l=(-30, 0, -60), forearm_l=(34, 0, 0))
    c.set(16, 'inout_sine', hips=(-5, 46, 0), chest=(-9, 42, -2), hand=(-6.0, 16.0, -4.8), tip=(-.80, .10, .54))
    c.key(26, KAMAE, foot_l=(-2.8, 0, -6.4, 0, 4), foot_r=(3.4, 0, 1.8, 0, 40), hips_pos=(0, -2.2, -2.2), ease='inout_cubic')
    c.ev([9.8, 'hit'], [6.8, 'sound:hiden.oofude.swing'], [8.4, 'fx:core/step_dust@root'])
    c.eye([(0, (9.4, -6.2, -11.5), (.92, -.02, -.24)), (6.4, (11, -6.0, -9.5), (.93, .10, .20), 'inout_sine'), (8.2, (8.2, -5.0, -13), (.78, .02, -.62), 'in_quad'), (9.2, (1.0, -4.8, -15), (-.18, .04, -.98), 'linear'),
           (10.2, (-5.6, -5.4, -13.5), (-.90, .02, -.40), 'linear', (7, -17, -3)), (12.4, (-9.4, -7.2, -10.5), (-.95, .10, .10), 'out_cubic', (4, -19, -2)), (16, (-9.2, -7.6, -10.8), (-.95, .06, .0), 'inout_sine', (4, -19, -2)), (26, *E_KAMAE, 'inout_cubic')])
    c.cam(rot=[[0, 0, 0, 0], [6.4, 0, -1.6, .8, 'inout_sine'], [10, -.4, 2.0, -1.4, 'in_quad'], [16, 0, .6, -.4, 'out_sine'], [26, 0, 0, 0, 'inout_sine']])
    return c


def fude_2():
    """はね: 左の低い所から右上へ、片手で跳ね上げる。体が半回転して戻る"""
    c = fude('fude_2', 28, step=.25, fade=(3, 4))
    a = dict(KAMAE, hips=(-6, 50, 0), hips_pos=(-1.2, -4.2, -2.2), torso=(-8, 16, 0), chest=(-10, 42, -4), hand=(-6.0, 13.6, -4.4), tip=(-.82, -.30, .48), off=0, arm_l=(-30, 0, -56), forearm_l=(36, 0, 0),
             foot_l=(-3.0, 0, -7.0, 0, 8), foot_r=(3.8, 0, 2.6, -20, 50))
    c.key(0, a)
    c.key(6, a, hips=(-8, 56, 0), hips_pos=(-1.6, -5.4, -2.6), chest=(-14, 46, -6), hand=(-5.6, 12.0, -4.6), tip=(-.70, -.46, .56), ease='inout_sine')
    c.set(8.2, 'in_quad', hips=(-2, 20, 0), hips_pos=(-.4, -3.6, -2.4), torso=(-4, 6, 0), chest=(-4, 18, 0), hand=(-1.6, 13.4, -9.0), tip=(-.50, -.46, -.74))
    c.set(9.2, 'linear', hips=(4, -8, 0), hips_pos=(.6, -1.6, -2.4), torso=(2, -6, 2), chest=(6, -8, 3), hand=(5.4, 18.6, -9.2), tip=(.42, .24, -.88))
    c.set(10.2, 'linear', hips=(6, -26, 0), hips_pos=(1.0, -.6, -2.2), torso=(4, -12, 2), chest=(9, -22, 4), hand=(10.2, 24.6, -4.0), tip=(.76, .64, -.10), foot_l=(-3.0, 0, -7.0, -20, 8), foot_r=(3.8, 0, 2.6, 0, 50))
    c.set(12.4, 'out_cubic', hips=(6, -34, 0), hips_pos=(1.2, -.9, -2.0), torso=(5, -14, 2), chest=(9, -28, 5), hand=(10.6, 26.6, 1.6), tip=(.36, .80, .50), arm_l=(20, 0, -84), forearm_l=(20, 0, 0))
    c.set(17, 'inout_sine', hips=(5, -30, 0), chest=(7, -26, 4), hand=(10.2, 25.8, .8), tip=(.44, .78, .42))
    c.key(28, KAMAE, foot_l=(-2.8, 0, -6.4, 0, 4), foot_r=(3.4, 0, 1.8, 0, 40), hips_pos=(0, -2.2, -2.2), ease='inout_cubic')
    c.ev([10, 'hit'], [6.8, 'sound:hiden.oofude.swing'], [6.4, 'fx:core/step_dust@root'])
    c.eye([(0, (-8.8, -7.4, -11), (-.95, -.06, .0), 'smooth', (4, -19, -2)), (6.2, (-8.6, -9.2, -10.5), (-.86, -.46, -.10), 'inout_sine', (4, -20, -2)), (8.2, (-4.2, -6.2, -14), (-.50, -.10, -.80), 'in_quad', (8, -18, -3)),
           (9.2, (2.6, -2.2, -15), (.30, .28, -.90), 'linear'), (10.2, (9.4, 1.6, -12.5), (.80, .58, -.24), 'linear', (15, -14, -3)), (12.6, (11.6, 2.6, -9.5), (.70, .72, .30), 'out_cubic', (16, -14, -2)), (17, (11.2, 1.8, -9.9), (.74, .68, .2), 'inout_sine', (16, -14, -2)), (28, *E_KAMAE, 'inout_cubic')])
    c.cam(rot=[[0, 0, 0, 0], [6.4, -.8, 1.6, -.8, 'inout_sine'], [10, 1.6, -1.8, 1.4, 'in_quad'], [17, .2, -.5, .4, 'out_sine'], [28, 0, 0, 0, 'inout_sine']])
    return c


def fude_3():
    """縦（締め）: 頭上へ振りかぶり、跳び込みながら地へ叩きつける。墨が王冠に跳ねる"""
    c = fude('fude_3', 42, step=.25, fade=(3, 5))
    a = dict(KAMAE, hips=(6, -30, 0), hips_pos=(.8, -1.4, -.8), torso=(4, -10, 0), chest=(8, -18, 3), hand=(9.4, 25.6, 1.0), tip=(.40, .70, .60), off=.4, foot_l=(-3.0, 0, -6.4, 0, 6), foot_r=(3.6, 0, 2.6, 0, 40), arm_l=(30, 0, -60))
    c.key(0, a)
    c.key(6, a, hips=(8, -14, 0), hips_pos=(.4, -2.6, .4), torso=(8, -4, 0), chest=(12, -8, 0), hand=(4.6, 28.0, 1.4), tip=(.06, .52, .86), off=1, look=(6, 0, 0), ease='inout_sine')
    c.key(8.6, a, hips=(10, -6, 0), hips_pos=(.2, .8, -.6), torso=(10, 0, 0), chest=(16, -2, 0), hand=(3.4, 29.4, .8), tip=(.02, .36, .94), off=1, look=(6, 0, 0), foot_r=(3.6, 1.6, 2.0, -40, 30), foot_l=(-3.0, 2.8, -7.4, 10, 6), ease='inout_sine')
    c.set(10.8, 'in_quad', hips=(-6, 4, 0), hips_pos=(0, .4, -5.0), torso=(-6, 4, 0), chest=(-4, 6, 0), hand=(2.4, 27.0, -9.4), tip=(-.02, .52, -.86), foot_l=(-3.2, 1.6, -11.4, 10, 6), foot_r=(3.6, 1.2, -1.0, -50, 30))
    hit = dict(a, hips=(-20, 8, 0), hips_pos=(-.2, -6.0, -7.2), torso=(-20, 6, 0), chest=(-22, 8, 0), hand=(1.4, 12.8, -14.6), tip=(-.04, -.40, -.92), off=1, look=(-10, 0, 0), foot_l=(-3.4, 0, -13.0, 0, 8), foot_r=(3.8, 0, -.4, -50, 30), knee_l=18, knee_r=6)
    c.key(12, hit, ease='linear')
    c.key(13.6, hit, hips_pos=(-.2, -7.2, -7.6), chest=(-28, 8, 0), hand=(1.3, 11.4, -14.8), tip=(-.04, -.36, -.93), ease='out_cubic')
    c.key(17, hit, hips_pos=(-.2, -6.2, -7.4), chest=(-22, 8, 0), ease='inout_sine')
    c.key(28, hit, hips_pos=(-.1, -5.6, -7.2), chest=(-19, 7, 0), hand=(1.6, 13.0, -14.2), look=(-6, 0, 0), ease='inout_sine')
    c.key(42, KAMAE, foot_l=(-2.8, 0, -9.4, 0, 4), foot_r=(3.4, 0, -1.2, 0, 40), hips_pos=(0, -2.2, -5.2), ease='inout_cubic')
    c.ev([13, 'hit'], [9.4, 'sound:hiden.oofude.big'], [12, 'fx:hiden/oofude/slam@item_r'], [12, 'shake:0.4'])
    c.eye([(0, (9.4, 1.6, -9.5), (.74, .60, .1), 'smooth', (15, -14, -2)), (6.4, (10.6, 7.4, -11), (.10, .80, .50), 'inout_sine', (19, -6, -3)), (8.8, (10.2, 9.4, -11), (.04, .66, .74), 'inout_sine', (20, -3, -3)), (10.8, (7.0, 4.6, -14), (-.06, .62, -.78), 'in_quad', (18, -8, -3)),
           (12, (4.6, -9.4, -16), (-.20, -.02, -.97), 'linear'), (13.8, (4.4, -11.0, -16), (-.20, -.05, -.97), 'out_cubic'), (28, (4.8, -10.2, -16), (-.19, -.02, -.97), 'inout_sine'), (42, *E_KAMAE, 'inout_cubic')])
    # 振りかぶる間、左手は低く控えて的を隠さない。打つ時に柄へ戻る
    c.view('l', [(0, (-7.0, -7.6, -12), (-13, -17, -4), 40), (5, (-9.4, -11.4, -11), (-14, -20, -4), 44, 'inout_sine'), (9.4, (-8.4, -9.6, -12), (-14, -19, -4), 44, 'inout_sine'), (12, (1.6, -12.4, -12), (-9, -20, -3), 50, 'in_quad'), (28, (1.8, -12.2, -12), (-9, -20, -3), 50, 'inout_sine'), (42, (-6.2, -11.4, -12), (-12, -19, -4), 44, 'inout_cubic')])
    c.cam(rot=[[0, 0, 0, 0], [8.8, 2.2, 0, .6, 'inout_sine'], [12, -3.4, 0, 0, 'in_quad'], [16, -1.4, 0, 0, 'out_cubic'], [28, -.8, 0, 0], [42, 0, 0, 0, 'inout_sine']])
    return c


def fude_dash():
    """走り込みの払い: 引きずった穂を一回転で前へ抜く"""
    c = fude('fude_dash', 26, step=.25, mask='full', fade=(2, 4))
    a = dict(KAMAE, hips=(-14, -30, 0), hips_pos=(.6, -4.6, 0), torso=(-14, -10, 0), chest=(-14, -20, 0), hand=(8.8, 11.4, 1.0), tip=(.46, -.34, .82), off=.2, foot_l=(-3.0, 0, -6.8, 0, 6), foot_r=(3.6, 0, 4.6, -40, 30))
    c.key(0, a)
    c.key(3.4, a, hips=(-10, -52, 0), hips_pos=(1.0, -5.6, .4), chest=(-14, -32, 0), hand=(8.2, 11.0, 4.0), tip=(.30, -.30, .90), ease='out_sine')
    c.set(5.2, 'in_quad', hips=(-8, -4, 0), hips_pos=(0, -5.0, -3), torso=(-12, 6, 0), chest=(-12, 8, 0), hand=(8.4, 12.6, -7.6), tip=(.80, -.26, -.54), off=1, foot_r=(3.6, 0, -1.0, 0, 30))
    c.set(6.2, 'linear', hips=(-8, 32, 0), hips_pos=(-.8, -4.8, -4.4), torso=(-10, 14, 0), chest=(-10, 30, 0), hand=(1.0, 13.4, -10.8), tip=(-.45, -.20, -.87), off=.5)
    c.set(7.4, 'linear', hips=(-8, 58, 0), hips_pos=(-1.4, -4.8, -4.8), torso=(-10, 18, 0), chest=(-10, 46, -4), hand=(-6.2, 15.0, -5.4), tip=(-.94, .02, .34), off=0, arm_l=(-30, 0, -60), forearm_l=(30, 0, 0), foot_r=(4.4, 0, -1.4, 0, 60))
    c.set(9.6, 'out_cubic', hips=(-8, 66, 0), chest=(-11, 52, -5), hand=(-6.4, 16.6, -2.6), tip=(-.62, .20, .76))
    c.set(14, 'inout_sine', hips=(-7, 60, 0), chest=(-10, 48, -4), tip=(-.68, .14, .72))
    c.key(26, KAMAE, foot_l=(-2.8, 0, -7.4, 0, 4), foot_r=(3.4, 0, .8, 0, 40), hips_pos=(0, -2.2, -3.2), ease='inout_cubic')
    c.ev([6.9, 'hit'], [3.8, 'sound:hiden.oofude.big'], [4.6, 'fx:core/step_dust@root'])
    c.eye([(0, (9.4, -8, -10.5), (.90, -.36, .1)), (3.6, (10.8, -8.4, -9), (.86, -.36, .36), 'out_sine'), (5.2, (7.4, -6.4, -13), (.76, -.16, -.62), 'in_quad'), (6.2, (-.4, -5.4, -14.8), (-.40, -.04, -.91), 'linear'), (7.4, (-7.4, -5.6, -12.4), (-.94, .04, -.25), 'linear', (6, -18, -2)),
           (9.8, (-9.8, -7.2, -10.2), (-.95, .12, .2), 'out_cubic', (4, -19, -2)), (14, (-9.4, -7.6, -10.6), (-.95, .08, .1), 'inout_sine', (4, -19, -2)), (26, *E_KAMAE, 'inout_cubic')])
    c.cam(rot=[[0, 0, 0, 0], [3.6, 0, -1.4, 1.0, 'out_sine'], [6.6, -.6, 2.4, -1.8, 'in_quad'], [14, 0, .6, -.4, 'out_sine'], [26, 0, 0, 0, 'inout_sine']])
    return c


def fude_draw():
    """見得: 背から抜き、頭上で一回し、脇構えに落とす"""
    c = fude('fude_draw', 26, step=.25, fade=(2, 4))
    a = dict(KAMAE, hips=(0, 6, 0), hips_pos=(0, -1.6, 0), torso=(4, 2, 0), chest=(6, 10, 0), hand=(4.6, 24.6, 3.6), tip=(-.62, .74, .30), off=0, arm_l=(20, 0, -24), forearm_l=(40, 0, 0), look=(0, 0, 0))
    c.key(0, a)
    c.key(3.4, a, hips_pos=(0, -2.8, .4), chest=(10, 16, 4), hand=(5.4, 25.4, 3.0), ease='inout_sine')
    ks = [(7, (6.8, 29.6, -1.6), (-.60, .72, -.34), (2, -6, 0), (2, -8, 0)), (9.5, (8.4, 28.6, -4.4), (.30, .56, -.78), (0, -10, 0), (0, -12, 0)), (12, (9.6, 24.0, -3.6), (.98, .10, -.12), (0, -16, 0), (-4, -14, 0)),
          (14.5, (9.2, 20.6, -2.0), (.40, -.42, .81), (0, -20, 0), (-6, -16, 0))]
    for t, h, d, hp, ch in ks:
        c.set(t, 'smooth', hand=h, tip=d, hips=hp, chest=ch, arm_l=(14, 0, -58), forearm_l=(30, 0, 0))
    c.key(18.6, KAMAE, hips_pos=(.4, -3.8, .8), chest=(-13, -18, 0), hand=(8.0, 11.8, .2), tip=(.80, -.42, .32), ease='out_cubic')
    c.key(26, KAMAE, ease='inout_sine')
    c.ev([3.6, 'sound:hiden.oofude.spin'], [9, 'sound:hiden.oofude.swing'], [18, 'fx:hiden/oofude/drops@item_r'])
    c.eye([(0, (9, 2, -7), (-.4, .8, .4), 'smooth', (14, -12, -2)), (4, (8.6, 3.6, -8), (-.3, .9, .1), 'inout_sine', (14, -12, -2)), (8, (11.2, .6, -13.5), (-.24, .84, -.48), 'smooth', (17, -13, -3)), (11, (12.6, -3.2, -14), (.46, .70, -.55), 'smooth', (17, -14, -3)), (14, (14.6, -8.6, -12), (.82, .42, -.38), 'smooth', (17, -15, -3)), (19, (6.4, -6.8, -13), (.86, .08, -.50), 'out_cubic', (13, -13, -3)), (26, *E_KAMAE, 'inout_sine')])
    return c


def fude_rest():
    """見得: 大筆を立て、石突きで地を打つ"""
    c = fude('fude_rest', 44, step=.5, fade=(4, 6))
    up = dict(KAMAE, hips=(0, -10, 0), hips_pos=(0, -.7, 0), torso=(0, -4, 0), chest=(2, -8, 0), hand=(8.8, 16.2, -5.0), tip=(.10, .99, .02), off=0, arm_l=(-4, 0, -9), forearm_l=(16, 0, 0), look=(4, 14, 0), foot_r=(3.0, 0, 2.2, 0, 26), foot_l=(-2.6, 0, -1.8, 0, 8))
    c.key(0, KAMAE)
    c.set(6, 'inout_sine', hand=(9.6, 16.0, -2.4), tip=(.90, .30, -.2), off=.3)
    c.key(11, up, hand=(8.8, 19.6, -5.0), ease='inout_sine')
    c.key(14, up, ease='in_quad')
    c.key(16, up, hand=(8.8, 16.6, -5.0), tip=(.13, .99, .02), hips_pos=(0, -1.2, 0), ease='out_cubic')
    c.key(32, up, tip=(.08, .99, .03), chest=(4, -7, 0), look=(5, 8, 0), ease='inout_sine')
    c.key(44, KAMAE, ease='inout_cubic')
    c.ev([14, 'sound:hiden.oofude.butt'], [14, 'fx:core/step_dust@root'])
    c.eye([(0, *E_KAMAE), (8, (7.6, -4.6, -13), (.50, .80, -.3), 'inout_sine'), (12, (8.8, -4.0, -13), (.10, .99, -.05), 'inout_sine'), (14, (8.8, -6.2, -13), (.08, .99, -.05), 'in_quad'), (32, (8.8, -6.0, -13), (.10, .99, -.02), 'inout_sine'), (44, *E_KAMAE, 'inout_cubic')])
    return c


def fude_fukumu():
    """墨を含ませる: 穂を左へ寝かせ、左手の墨を二度塗りつける"""
    c = fude('fude_fukumu', 30, step=.5, fade=(3, 4))
    a = dict(KAMAE, hips=(0, 6, 0), hips_pos=(0, -2.4, 0), torso=(-8, 4, 0), chest=(-12, 8, 0), hand=(8.6, 15.4, -5.4), tip=(-.88, -.12, -.46), off=0, arm_l=(66, 0, -14), forearm_l=(36, 0, 0), look=(-26, 22, 0))
    c.key(0, KAMAE)
    c.key(7, a, ease='inout_sine')
    for t, k in ((11, 1), (15, 0), (19, 1), (23, 0)):
        c.key(t, a, arm_l=(74 - 14 * k, 0, -8 - 16 * k), forearm_l=(26 + 20 * k, 0, 0), hand=(8.6, 15.4 + .5 * k, -5.4), chest=(-12 - 2 * k, 8 + 3 * k, 0), ease='inout_sine')
    c.key(30, KAMAE, ease='inout_cubic')
    c.eye([(0, *E_KAMAE), (7, (9.0, -5.6, -13), (-.80, .10, -.58), 'inout_sine'), (15, (8.8, -5.2, -13), (-.80, .14, -.58)), (23, (9.0, -5.6, -13), (-.80, .10, -.58)), (30, *E_KAMAE, 'inout_cubic')])
    c.view('l', [(0, (-6, -13, -9), (-12, -20, -2), 40), (7, (-5.4, -4.6, -14.5), (-11, -12, -5), 60, 'inout_sine'), (11, (-2.2, -4.0, -15.5), (-9, -11, -6), 70, 'inout_sine'), (15, (-6.4, -4.4, -14), (-12, -11, -5), 56, 'inout_sine'), (19, (-2.2, -4.0, -15.5), (-9, -11, -6), 70, 'inout_sine'), (24, (-7, -8, -11), (-12, -15, -3), 50, 'inout_sine'), (30, (-6, -13, -9), (-12, -20, -2), 40)])
    return c


ALL = [fude_kamae, fude_run, fude_in, fude_tora, fude_1, fude_2, fude_3, fude_dash, fude_draw, fude_rest, fude_fukumu]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    return out
