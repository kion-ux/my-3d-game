"""鉤糸で飛ぶ動き。糸を持つ手は右で書く（左手の時は実機が左右を入れ替える）。
糸へ伸びる腕と、糸に沿った体の傾きは WirePose が実際の糸の向きから作るので、ここでは背骨・脚・空いた腕だけを決める。"""
import math

from ..anim import Clip
from .clips_move import _s, _v
from .poses import *

FREE = dict(AIR, hips_pos=(0, 0, 0))
# 振り子の三つの姿。入り=脚と空いた腕が後ろへ流れる / 底=膝を抱える / 抜け=脚が前へ振り上がる
ENTER = dict(FREE, torso=(9, 6, 0), chest=(12, 10, -4), head=(-10, -8, 0), arm_r=(168, 0, 8), forearm_r=(6, 0, 0), arm_l=(-52, 0, -52), forearm_l=(18, 0, 0),
             leg_r=(-40, 0, 9), shin_r=(-26, 0, 0), leg_l=(-14, 0, -12), shin_l=(-70, 0, 0), ankle_r=(-38, 0, 0), ankle_l=(-34, 0, 0))
TUCK = dict(FREE, torso=(-20, 4, 0), chest=(-18, 6, -3), head=(18, -4, 0), arm_r=(168, 0, 8), forearm_r=(10, 0, 0), arm_l=(34, 0, -30), forearm_l=(72, 0, 0),
            leg_r=(104, 0, 9), shin_r=(-128, 0, 0), leg_l=(84, 0, -9), shin_l=(-116, 0, 0), ankle_r=(-20, 0, 0), ankle_l=(-20, 0, 0))
RISE = dict(FREE, torso=(6, -8, 0), chest=(10, -12, 4), head=(6, 10, 0), arm_r=(168, 0, 8), forearm_r=(4, 0, 0), arm_l=(-30, 0, -78), forearm_l=(14, 0, 0),
            leg_r=(74, 0, 8), shin_r=(-16, 0, 0), leg_l=(42, 0, -8), shin_l=(-38, 0, 0), ankle_r=(-34, 0, 0), ankle_l=(-30, 0, 0))


def _mix(a, b, k):
    return {n: tuple(x + (y - x) * k for x, y in zip(a[n], b[n])) for n in a if n in b}


AIR_R, AIR_L = ((9.5, -9.6, -10.5), (13, -14, -4), 40), ((-9.8, -9.2, -10.5), (-13, -14, -4), 40)


def _still(pose):
    """腰の回転だけを書かない姿（回転は別のキーで通す）"""
    return {n: v for n, v in pose.items() if n != 'hips'}


def _hands(c, keys):
    """一人称: 両手を左右対称に書く（少しずらして、同時に動いて見えないようにする）。最後は宙の構えへ戻る"""
    for side, m, late in (('r', 1, 0), ('l', -1, .5)):
        out = [[t + (late if 0 < t < c.length else 0), (m * w[0], w[1], w[2]), (m * e[0], e[1], e[2]), roll, *ease] for t, w, e, roll, *ease in keys]
        out.append([c.length, *(AIR_R if m > 0 else AIR_L), 'inout_sine'])
        c.view(side, out)


def wire_swing():
    """時間ではなく「振り子のどこにいるか」（0=入り 10=底 20=抜け）で進む。"""
    c = Clip('player/wire_swing', 20, 'hold', mask='full', fade=(2.5, 4), air=True)
    c.key(0, ENTER)
    c.key(4, _mix(ENTER, TUCK, .22), leg_r=(-14, 0, 5), leg_l=(22, 0, -7), shin_l=(-88, 0, 0))
    c.key(8.5, TUCK)
    c.key(11.5, TUCK, leg_r=(110, 0, 9), shin_r=(-116, 0, 0), hips_pos=(0, .6, 0))
    c.key(16, _mix(TUCK, RISE, .72))
    c.key(20, RISE)
    c.view('r', [[0, (5.4, 2.4, -11), (9.5, -8, -5), 20], [20, (5.4, 2.4, -11), (9.5, -8, -5), 20]])
    c.view('l', [[0, (-10.5, -9.5, -9), (-14, -13, -2), 40], [10, (-7.6, -7.2, -11.5), (-12, -13, -4), 40], [20, (-10, -8.6, -10), (-14, -13, -2), 40]])
    return c


def wire_zip():
    """糸を巻き取って飛び込む。体は一本の矢、脚は揃えて後ろへ流れる。"""
    c = Clip('player/wire_zip', 16, 'loop', mask='full', fade=(2, 3), air=True)
    c.add(lambda t, v: v.update({
        'torso': _v(4 + 1.5 * _s(t, 16, 1, 0), 10, 0), 'chest': _v(8 + 2 * _s(t, 16, 2, .1), 16, -4), 'head': _v(14, -18, 2 * _s(t, 16, 1, .3)), 'hips_pos': _v(0, .4 * _s(t, 16, 1, 0), 0),
        'arm_r': _v(172, 0, 4), 'forearm_r': _v(4, 0, 0), 'arm_l': _v(-26 + 5 * _s(t, 16, 2, .2), 0, -16 - 4 * _s(t, 16, 1, .2)), 'forearm_l': _v(14 + 5 * _s(t, 16, 2, .05), 0, 0),
        'leg_r': _v(-12 + 5 * _s(t, 16, 2, .3), 0, 3), 'shin_r': _v(-14 + 6 * _s(t, 16, 2, .2), 0, 0), 'leg_l': _v(20 + 4 * _s(t, 16, 2, .55), 0, -4), 'shin_l': _v(-62 + 6 * _s(t, 16, 2, .45), 0, 0),
        'ankle_r': _v(-44, 0, 0), 'ankle_l': _v(-36, 0, 0), 'hand_r': _v(0, 0, 0), 'hand_l': _v(0, 0, 0)}))
    c.view('l', [[0, (-11, -11, -8), (-14, -16, -1), 40], [16, (-11, -11, -8), (-14, -16, -1), 40]])
    return c


def wire_air():
    """糸を離して宙を行く。胸を張り、腕と脚を大きく開いて風を受け、ゆっくり舵を取る。"""
    c = Clip('player/wire_air', 28, 'loop', mask='full', fade=(5, 5), air=True)
    c.add(lambda t, v: v.update({
        'hips_pos': _v(0, .7 * _s(t, 28, 1, 0), 0), 'torso': _v(4 + 3 * _s(t, 28, 1, .1), 5 * _s(t, 28, 1, .2), 5 * _s(t, 28, 1, .3)), 'chest': _v(8 + 3.5 * _s(t, 28, 1, .2), 6 * _s(t, 28, 1, .3), 4 * _s(t, 28, 1, .4)), 'head': _v(4, -6 * _s(t, 28, 1, .28), -5 * _s(t, 28, 1, .3)),
        'arm_r': _v(-14 + 13 * _s(t, 28, 1, .1), 0, 82 + 12 * _s(t, 28, 1, .35)), 'arm_l': _v(-22 + 13 * _s(t, 28, 1, .45), 0, -76 + 12 * _s(t, 28, 1, .6)),
        'forearm_r': _v(22 + 10 * _s(t, 28, 2, -.03), 0, 0), 'forearm_l': _v(26 + 10 * _s(t, 28, 2, .17), 0, 0), 'hand_r': _v(0, 0, 0), 'hand_l': _v(0, 0, 0),
        'leg_r': _v(58 + 8 * _s(t, 28, 1, .1), 0, 14 + 3 * _s(t, 28, 1, .2)), 'shin_r': _v(-88 + 10 * _s(t, 28, 1, 0), 0, 0), 'leg_l': _v(-26 + 9 * _s(t, 28, 1, .35), 0, -15), 'shin_l': _v(-44 + 13 * _s(t, 28, 1, .25), 0, 0),
        'ankle_r': _v(-22, 0, 0), 'ankle_l': _v(-38, 0, 0)}))
    c.view('r', [[0, (9.5, -9.6, -10.5), (13, -14, -4), 40], [14, (9.8, -9.0, -10.5), (13, -14, -4), 40], [28, (9.5, -9.6, -10.5), (13, -14, -4), 40]])
    c.view('l', [[0, (-9.8, -9.2, -10.5), (-13, -14, -4), 40], [14, (-9.5, -9.8, -10.5), (-13, -14, -4), 40], [28, (-9.8, -9.2, -10.5), (-13, -14, -4), 40]])
    return c


def wire_dive():
    """落ちながら次の糸を狙う。頭から先に、腕を後ろへ払って矢になる。袖と裾が風で細かく震える。"""
    c = Clip('player/wire_dive', 24, 'loop', mask='full', fade=(6, 4), air=True)
    c.add(lambda t, v: v.update({
        'hips_pos': _v(0, .5 * _s(t, 24, 1, 0), 0), 'torso': _v(8 + 2 * _s(t, 24, 1, .1), 3 * _s(t, 24, 1, .2), 3 * _s(t, 24, 1, .3)), 'chest': _v(12 + 2.5 * _s(t, 24, 1, .2), 4 * _s(t, 24, 1, .3), 0), 'head': _v(26, -4 * _s(t, 24, 1, .28), -3 * _s(t, 24, 1, .3)),
        'arm_r': _v(-46 + 6 * _s(t, 24, 2, .1), 0, 40 + 7 * _s(t, 24, 1, .35)), 'arm_l': _v(-52 + 6 * _s(t, 24, 2, .3), 0, -34 + 7 * _s(t, 24, 1, .6)),
        'forearm_r': _v(10 + 5 * _s(t, 24, 3, -.03), 0, 0), 'forearm_l': _v(12 + 5 * _s(t, 24, 3, .17), 0, 0), 'hand_r': _v(0, 0, 0), 'hand_l': _v(0, 0, 0),
        'leg_r': _v(-14 + 6 * _s(t, 24, 2, .1), 0, 9), 'shin_r': _v(-26 + 9 * _s(t, 24, 2, 0), 0, 0), 'leg_l': _v(16 + 6 * _s(t, 24, 2, .55), 0, -10), 'shin_l': _v(-66 + 9 * _s(t, 24, 2, .45), 0, 0),
        'ankle_r': _v(-42, 0, 0), 'ankle_l': _v(-40, 0, 0)}))
    c.view('r', [[0, (11, -10.4, -10.5), (14.5, -15, -4), 60], [12, (11.3, -10.0, -10.5), (14.5, -15, -4), 60], [24, (11, -10.4, -10.5), (14.5, -15, -4), 60]])
    c.view('l', [[0, (-11.2, -10.2, -10.5), (-14.5, -15, -4), 60], [12, (-10.9, -10.6, -10.5), (-14.5, -15, -4), 60], [24, (-11.2, -10.2, -10.5), (-14.5, -15, -4), 60]])
    return c


FALL = dict(FREE, torso=(5, 0, 1), chest=(10, 0, 1), head=(4, 0, -1), arm_r=(-8, 0, 88), forearm_r=(22, 0, 0), arm_l=(-20, 0, -80), forearm_l=(30, 0, 0),
            leg_r=(62, 0, 15), shin_r=(-88, 0, 0), leg_l=(-24, 0, -15), shin_l=(-38, 0, 0))


def wire_flip():
    """前宙。振り上がった脚の勢いで後ろから前へ、抱え込みで1回転半の速さを見せて開く。"""
    c = Clip('player/wire_flip', 17, mask='full', fade=(1, 5), air=True)
    tuck = dict(FREE, torso=(-32, 0, 0), chest=(-30, 0, 0), head=(-22, 0, 0), arm_r=(66, 0, -8), arm_l=(66, 0, 8), forearm_r=(66, 0, 0), forearm_l=(66, 0, 0), leg_r=(116, 0, 7), leg_l=(110, 0, -7), shin_r=(-138, 0, 0), shin_l=(-134, 0, 0))
    c.key(0, _still(RISE))
    c.key(2.2, _still(FREE), torso=(14, 0, 0), chest=(16, 0, 0), head=(-14, 0, 0), arm_r=(150, 0, 34), arm_l=(150, 0, -34), forearm_r=(10, 0, 0), forearm_l=(10, 0, 0), leg_r=(8, 0, 6), leg_l=(-22, 0, -6), shin_r=(-40, 0, 0), shin_l=(-52, 0, 0), ease='out_cubic')
    c.key(5, _still(tuck), hips_pos=(0, 3.5, 0), ease='inout_sine')
    c.key(9, _still(tuck), hips_pos=(0, 4, 0), ease='linear')
    c.key(12, _still(FALL), hips_pos=(0, 1, 0), torso=(8, 0, 0), chest=(10, 0, 0), arm_r=(10, 0, 92), arm_l=(10, 0, -92), forearm_r=(8, 0, 0), forearm_l=(8, 0, 0), ease='out_quad')
    c.key(17, _still(FALL), ease='inout_sine')
    # 回転だけは別に書く: 入りで加速し、同じ速さで回り、開くと緩む（つなぎ目で速さが変わらない）
    for at, deg, e in ((0, 0, 'linear'), (2.2, 16, 'inout_sine'), (5, -52, 'in_quad'), (9, -258, 'linear'), (13, -360, 'out_quad'), (17, -360, 'linear')):
        c.key(at, hips=(deg, 0, 0), ease=e)
    c.lag(arm_r=.5, arm_l=.6, head=.3)
    c.wrap('hips', 16.9, (360, 0, 0))
    c.ev([3, 'sound:taijutsu.whoosh_light'])
    _hands(c, [(0, (8.5, -3.5, -13), (13, -12, -5), 20), (2.6, (6.4, -8.5, -12.5), (11.5, -15, -5), 60, 'out_quad'), (8.5, (6.0, -11.5, -11.5), (11, -17, -5), 70, 'inout_sine'), (11.5, (12.6, -6.2, -12), (17, -13, -4), 80, 'out_cubic')])
    c.cam(rot=[[0, 0, 0, 0], [3, 2.5, 0, 0, 'out_quad'], [8, -4.5, 0, 0, 'inout_sine'], [17, 0, 0, 0, 'inout_sine']])
    return c


def wire_twist():
    """ひねり。腕を畳んで体の軸で1回転、最後に腕を開いて止める。"""
    c = Clip('player/wire_twist', 16, mask='full', fade=(1, 5), air=True)
    pack = dict(FREE, torso=(6, 0, 0), chest=(8, 0, 0), head=(-4, 0, 0), arm_r=(48, 0, -18), arm_l=(36, 0, 24), forearm_r=(104, 0, 0), forearm_l=(108, 0, 0), leg_r=(6, 0, -1), leg_l=(-8, 0, 1), shin_r=(-16, 0, 0), shin_l=(-26, 0, 0))
    c.key(0, _still(RISE))
    c.key(2, _still(FREE), torso=(4, 14, 0), chest=(4, 20, 0), head=(0, -30, 0), arm_r=(40, 0, 88), arm_l=(20, 0, -84), forearm_r=(12, 0, 0), forearm_l=(12, 0, 0), leg_r=(34, 0, 8), leg_l=(4, 0, -8), shin_r=(-50, 0, 0), shin_l=(-44, 0, 0), ease='out_quad')
    c.key(4.6, _still(pack), hips_pos=(0, 1.5, 0), ease='inout_sine')
    c.key(8, _still(pack), hips_pos=(0, 1.8, 0), ease='linear')
    c.key(11, _still(FALL), hips_pos=(0, .8, 0), torso=(4, -10, 0), chest=(6, -12, 0), arm_r=(4, 0, 98), arm_l=(-6, 0, -94), forearm_r=(10, 0, 0), forearm_l=(10, 0, 0), ease='out_quad')
    c.key(16, _still(FALL), ease='inout_sine')
    for at, lean, deg, side, e in ((0, 0, 0, 0, 'linear'), (2, -6, 34, 6, 'inout_sine'), (4.6, -24, -42, 13, 'in_quad'), (8, -26, -242, 12, 'linear'), (12, -8, -360, 0, 'out_quad'), (16, 0, -360, 0, 'inout_sine')):
        c.key(at, hips=(lean, deg, side), ease=e)
    c.lag(arm_r=.6, arm_l=.6, head=-.6)
    c.wrap('hips', 15.9, (0, 360, 0))
    c.ev([2.5, 'sound:taijutsu.whoosh_light'])
    _hands(c, [(0, (9, -4, -13), (13.5, -12, -5), 20), (2, (12.6, -5.4, -12.5), (17, -13, -4), 60, 'out_quad'), (5, (5.4, -10.8, -12), (11.5, -15.5, -5), 80, 'inout_sine'), (8, (5.4, -11.2, -12), (11.5, -16, -5), 80), (11, (12.8, -6.6, -12), (17, -13, -4), 70, 'out_cubic')])
    c.cam(rot=[[0, 0, 0, 0], [4, 0, 2.5, 5, 'out_quad'], [10, 0, -1, -2, 'inout_sine'], [16, 0, 0, 0, 'inout_sine']])
    return c


def wire_spread():
    """大の字。胸を反らせて手足をいっぱいに開き、頂点で風を受ける。"""
    c = Clip('player/wire_spread', 20, mask='full', fade=(1.5, 6), air=True)
    star = dict(FREE, hips=(-38, 0, 0), torso=(18, 0, 0), chest=(20, 0, 0), head=(8, 0, 0), arm_r=(24, 0, 104), arm_l=(24, 0, -104), forearm_r=(14, 0, 0), forearm_l=(14, 0, 0),
                leg_r=(-14, 0, 26), leg_l=(-20, 0, -26), shin_r=(-22, 0, 0), shin_l=(-30, 0, 0), ankle_r=(-40, 0, 0), ankle_l=(-40, 0, 0))
    c.key(0, RISE)
    c.key(2.5, TUCK, hips=(-18, 0, 0), torso=(-26, 0, 0), chest=(-26, 0, 0), arm_r=(52, 0, 4), forearm_r=(84, 0, 0), arm_l=(52, 0, -4), forearm_l=(84, 0, 0), ease='out_quad')
    c.key(5, star, ease='out_back')
    c.hold(5, 12, dict(hips=(-6, 0, 3), arm_r=(5, 0, -6), arm_l=(-4, 0, 7), leg_r=(6, 0, -3), leg_l=(-5, 0, 3), torso=(-3, 0, 0)))
    c.key(20, FALL, ease='inout_sine')
    c.lag(arm_r=.7, arm_l=.7)
    c.ev([3, 'sound:taijutsu.whoosh_light'])
    _hands(c, [(0, (8.5, -4.5, -13), (13, -12, -5), 20), (2.5, (5.8, -10.4, -12), (11.5, -16, -5), 60, 'out_quad'), (5, (13.4, -4.4, -12.5), (18, -11, -4), 80, 'out_back'), (12, (13.0, -5.2, -12.5), (17.6, -11.6, -4), 80, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [3, -2, 0, 0, 'out_quad'], [8, 2, 0, 0, 'inout_sine'], [20, 0, 0, 0, 'inout_sine']])
    return c


def wire_shoot():
    """糸を放つ瞬間に胸を開き、肩を送り出す。ほかの動きに足し込む。"""
    c = Clip('player/wire_shoot', 8, mask='add', fade=(0, 1), air=True)
    z = dict(torso=(0, 0, 0), chest=(0, 0, 0), head=(0, 0, 0), arm_l=(0, 0, 0))
    c.key(0, z)
    c.key(1.2, torso=(-4, 10, 0), chest=(-6, 20, 2), head=(2, -18, 0), arm_l=(-18, 0, -10), ease='out_expo')
    c.key(4, torso=(3, -4, 0), chest=(4, -7, 0), head=(0, 6, 0), arm_l=(6, 0, 0), ease='inout_sine')
    c.key(8, z, ease='inout_sine')
    return c


def wire_yank():
    """糸引き。放った腕を腰まで一気に引き、腰と胸を反対へ回す。"""
    c = Clip('player/wire_yank', 15, mask='auto', fade=(1, 4), air=True)
    c.key(0, STANCE, arm_r=(84, 0, 14), forearm_r=(6, 0, 0), chest=(-10, 26, 0), torso=(-6, 12, 0))
    c.key(3.4, STANCE, hips=(-4, 26, 0), hips_pos=(0, -2.4, -1), torso=(-8, 14, 0), chest=(-12, 28, 0), head=(12, -36, 0), arm_r=(86, 0, 12), forearm_r=(2, 0, 0), arm_l=(20, 0, -26), forearm_l=(70, 0, 0), foot_r=(3.2, 0, 4.6, -14, 30), foot_l=(-2.8, 0, -5.4, 0, 0), ease='out_cubic')
    c.key(5.6, STANCE, hips=(6, -42, 0), hips_pos=(.4, -3.4, 1.6), torso=(4, -16, 0), chest=(4, -30, 4), head=(6, 70, 0), arm_r=(-50, 0, 24), forearm_r=(98, 0, 0), arm_l=(46, 0, -22), forearm_l=(26, 0, 0), foot_r=(3.6, 0, 5.4, 0, 40), foot_l=(-2.6, 0, -4.2, 8, 6), ease='out_expo')
    c.key(10, STANCE, hips=(3, -36, 0), hips_pos=(.3, -2.8, 1.2), torso=(1, -12, 0), chest=(0, -24, 3), head=(6, 60, 0), arm_r=(-42, 0, 22), forearm_r=(92, 0, 0), arm_l=(40, 0, -20), forearm_l=(34, 0, 0), ease='inout_sine')
    c.key(15, STANCE, ease='inout_sine')
    c.lag(arm_l=.5, head=.3)
    c.view('r', [[0, (3.2, -2.2, -14), (8, -9, -5), 30], [3.4, (2.6, -1.6, -15), (7, -8, -6), 30], [5.6, (9.4, -8.2, -6), (13, -11, 1), 60, 'out_expo'], [10, (9.0, -7.8, -7), (13, -11, 0), 60], [15, (8.6, -8.2, -13), (11.6, -14.5, -6.6), 40, 'inout_sine']])
    c.cam(rot=[[0, 0, 0, 0], [3.4, 1, 1.5, 0, 'out_quad'], [5.6, -2.5, -4, -2.5, 'out_expo'], [15, 0, 0, 0, 'inout_sine']])
    return c


def wire_bow():
    """両の糸を弓の弦に見立てて、腰を後ろへ引いて溜める。"""
    c = Clip('player/wire_bow', 24, 'loop', mask='full', fade=(3, 3), air=True)
    c.add(lambda t, v: v.update({
        'hips': _v(10, 0, 0), 'hips_pos': _v(0, -3.4 + .35 * _s(t, 24, 2, 0), 2.2), 'torso': _v(-12, 0, 0), 'chest': _v(-10 + 1.5 * _s(t, 24, 2, .1), 0, 0), 'head': _v(14, 0, 0),
        'arm_r': _v(120, 0, 30), 'arm_l': _v(120, 0, -30), 'forearm_r': _v(8, 0, 0), 'forearm_l': _v(8, 0, 0), 'hand_r': _v(0, 0, 0), 'hand_l': _v(0, 0, 0),
        'leg_r': _v(74, 0, 12), 'shin_r': _v(-70, 0, 0), 'leg_l': _v(46, 0, -12), 'shin_l': _v(-36, 0, 0), 'ankle_r': _v(6, 0, 0), 'ankle_l': _v(10, 0, 0)}))
    return c


def clips():
    out = {}
    for f in (wire_swing, wire_zip, wire_air, wire_dive, wire_flip, wire_twist, wire_spread, wire_shoot, wire_yank, wire_bow):
        k = f()
        out[k.path if hasattr(k, 'path') else f.__name__] = k
    return out
