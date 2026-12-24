"""風遁だけの動き"""
from ..anim import Clip
from .clips_move import _s, _v
from .clips_kamae import BASE, END, cast, finish, fp, off


def kamaitachi():
    """三匹の鼬を続けて放つ。低い右払い(2.4) → 返す手で左へ横一文字(5.4) → 真上から断ち落とす(8.8)。"""
    c = cast('kamaitachi', 24, fade=(.5, 5))
    # 左腰へ溜めて、足元から右上へ払う
    c.key(0, BASE, hips=(-8, 26, 0), hips_pos=(-.4, -4.2, .6), torso=(-10, 14, 0), chest=(-12, 24, 6), look=(0, 0, 0), foot_r=(3.0, 0, -3.4, 0, 8), foot_l=(-3.0, 0, 3.6, 0, 44),
          aim_r=(-.86, -.66, -.50), forearm_r=(42, 0, 0), elbow_r=50, aim_l=(-.45, -.60, .30), forearm_l=(70, 0, 0))
    c.key(2.4, BASE, hips=(-4, -30, -8), hips_pos=(1.6, -4.4, -1.6), torso=(0, -18, -6), chest=(4, -30, -10), look=(3, 0, 8), foot_r=(5.0, 0, -5.4, 0, 24), foot_l=(-5.0, 0, 5.4, -20, 38),
          aim_r=(.96, .14, -.24), forearm_r=(4, 0, 0), elbow_r=20, aim_l=(-.70, -.40, .50), forearm_l=(40, 0, 0), ease='out_quart')
    c.set(3.4, 'out_sine', aim_r=(.98, .34, .24), chest=(4, -36, -10))
    # 返す手で左へ
    c.key(5.4, BASE, hips=(-8, 32, 6), hips_pos=(-1.2, -5.0, -3.0), torso=(-6, 18, 4), chest=(-6, 32, 8), look=(3, 0, -8), foot_r=(4.4, 0, -4.6, 0, 20), foot_l=(-4.6, 0, 5.4, -14, 40),
          aim_r=(-.80, .10, -.62), forearm_r=(14, 0, 0), elbow_r=70, aim_l=(-.66, -.62, .60), forearm_l=(60, 0, 0), ease='out_quart')
    # 伸び上がって両手で真っ向
    c.key(7.6, BASE, hips=(8, 6, 0), hips_pos=(0, -.8, -.6), torso=(10, 2, 0), chest=(20, 4, 0), look=(4, 0, 0), foot_r=(3.4, 0, 3.8, -10, 26), foot_l=(-2.8, 0, -1.6, 0, 8),
          aim_r=(.10, 1, .22), forearm_r=(34, 0, 0), elbow_r=30, aim_l=(-.05, 1, .16), forearm_l=(40, 0, 0), elbow_l=30, ease='inout_quad')
    c.key(8.8, BASE, hips=(-24, 4, 0), hips_pos=(0, -6.0, -3.8), torso=(-18, 2, 0), chest=(-20, 2, 0), look=(4, 0, 0), foot_r=(3.6, 0, 7.6, -30, 24), foot_l=(-3.0, 0, -7.0, 0, 4),
          aim_r=(.02, -.46, -1), forearm_r=(4, 0, 0), elbow_r=20, aim_l=(.06, -.52, -1), forearm_l=(10, 0, 0), elbow_l=20, ease='out_expo')
    c.hold(8.8, 13, dict(chest=(-2, 1, 0), hips_pos=(0, .2, -.3), aim_r=(0, -.03, 0)))
    c.key(24, END, arm_r_pos=(0, 0, 0), ease='inout_sine')
    finish(c, aim_r=.1, forearm_r=.3)
    fp(c, 'r', (0, (-5.0, -9.4, -9), (3.6, -13, -3.4), 96), (2.4, (9.4, -4.0, -11.4), (14, -9, -3), 74, 'out_quart'), (3.4, (11.0, -3.6, -9.8), (15, -9, -2), 60, 'out_sine'), (5.4, (-6.0, -5.6, -10.6), (3.4, -10.6, -4), 90, 'out_quart'),
       (7.6, (5.6, 3.4, -8.4), (10.6, -4.6, -2.4), 10, 'inout_quad'), (8.8, (4.0, -8.0, -13.0), (9.0, -13, -4.4), 10, 'out_expo'), (13, (4.1, -8.6, -12.6), (9.1, -13.6, -4.2), 12, 'out_sine'), off(22))
    fp(c, 'l', (0, *off(0)[1:4]), (5.4, *off(0)[1:4]), (7.6, (4.6, 3.0, -8.4), (10, -5, -2.4), 10, 'inout_quad'), (8.8, (3.4, -9.0, -12.4), (8.8, -14, -4), 10, 'out_expo'), (13, (3.5, -9.6, -12), (8.9, -14.6, -3.8), 12, 'out_sine'), off(22))
    c.cam(rot=[[0, -.4, .8, -.8], [2.4, .4, -1.4, 1.4, 'out_quart'], [5.4, .2, 1.4, -1.4, 'out_quart'], [7.6, 1.6, 0, 0, 'inout_quad'], [8.8, -1.4, 0, 0, 'out_expo'], [13, 0, 0, 0, 'inout_sine'], [24, 0, 0, 0]])
    c.ev([1.6, 'sound:taijutsu.whoosh_light'], [4.6, 'sound:taijutsu.whoosh_light'], [8.0, 'sound:taijutsu.whoosh_light'])
    return c


def _kazenori(name, bank):
    """風袋を担いで風に乗る。両手で袋の口を握って吊られ、体は斜め前へ流れ、足が後ろでなびく。bank=右への傾き"""
    c = Clip('player/' + name, 32, 'loop', mask='full', fade=(5, 6), air=True)
    k = -bank  # 模型の回転は左へ倒れるのが正
    c.add(lambda t, v: v.update({
        'hips': _v(-40 + 2.5 * _s(t, 32, 1, 0) + 4 * abs(k), -10 * k, 24 * k + 2.0 * _s(t, 32, 1, .2)), 'hips_pos': _v(0, -1.2 + .8 * _s(t, 32, 1, .1), 0),
        'torso': _v(8, -5 * k, 5 * k), 'chest': _v(15 + 1.5 * _s(t, 32, 2, 0), -7 * k, 6 * k), 'head': _v(16 + 1.5 * _s(t, 32, 1, .6), 8 * k, -16 * k),
        'arm_r': _v(-20 + 3 * _s(t, 32, 2, .1), -10, 138 + 3 * _s(t, 32, 1, .35) + 10 * k), 'arm_l': _v(-20 + 3 * _s(t, 32, 2, .3), 10, -138 + 3 * _s(t, 32, 1, .35) + 10 * k),
        'forearm_r': _v(20 + 4 * _s(t, 32, 2, 0) + 12 * max(k, 0), 0, 0), 'forearm_l': _v(20 + 4 * _s(t, 32, 2, .2) + 12 * max(-k, 0), 0, 0),
        'leg_r': _v(-6 + 7 * _s(t, 32, 2, .4) + 24 * max(k, 0), 0, 6), 'leg_l': _v(14 + 7 * _s(t, 32, 2, .6) + 24 * max(-k, 0), 0, -6),
        'shin_r': _v(-30 + 8 * _s(t, 32, 2, .3) - 34 * max(k, 0), 0, 0), 'shin_l': _v(-62 + 8 * _s(t, 32, 2, .5) - 20 * max(-k, 0), 0, 0),
        'ankle_r': _v(-32, 0, 0), 'ankle_l': _v(-36, 0, 0)}))
    # 一人称では、袋の口を握った手が画面の下の両端にある
    r, l = 1.6 * max(bank, 0), 1.6 * max(-bank, 0)
    c.view('r', [(0, (10.2, -6.2 - r, -10.8), (13.6, -13.2, -3.6), 62), (16, (10.5, -5.7 - r, -10.6), (13.9, -12.8, -3.6), 68, 'inout_sine'), (32, (10.2, -6.2 - r, -10.8), (13.6, -13.2, -3.6), 62, 'inout_sine')])
    c.view('l', [(0, (-10.2, -5.8 - l, -10.8), (-13.6, -12.9, -3.6), 62), (16, (-10.5, -6.3 - l, -10.6), (-13.9, -13.3, -3.6), 56, 'inout_sine'), (32, (-10.2, -5.8 - l, -10.8), (-13.6, -12.9, -3.6), 62, 'inout_sine')])
    return c


def kazenori():
    return _kazenori('kazenori', 0)


def kazenori_r():
    return _kazenori('kazenori_r', 1)


def kazenori_l():
    return _kazenori('kazenori_l', -1)


ALL = [kamaitachi, kazenori, kazenori_r, kazenori_l]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
