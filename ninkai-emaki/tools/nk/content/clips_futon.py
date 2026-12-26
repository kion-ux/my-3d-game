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


# ---- 大扇。扇そのものの向きは OugiFan(Java) が持つ。ここでは要を握る右手の置き場所と、体の捻りを作る

KATSUGI = dict(BASE, hips=(-2, -20, 0), hips_pos=(.2, -2.0, .2), torso=(-2, -8, 0), chest=(-3, -12, -2), look=(0, 0, 0), foot_r=(3.6, 0, 4.0, 0, 38), foot_l=(-3.0, 0, -3.4, 0, 2),
               aim_r=(.86, -.50, -.62), forearm_r=(104, 0, 0), elbow_r=34, aim_l=(-.42, -.78, -.52), forearm_l=(62, 0, 0), elbow_l=0)
FP_KATSUGI = ((11.0, -8.4, -11.2), (15.4, -15, -4), 30)


def ougi_hold():
    """大扇を右肩へ担いだ構え。息に合わせて重みがゆっくり沈む"""
    c = Clip('player/ougi_hold', 48, 'loop', mask='upper', fade=(5, 5))
    c.key(0, KATSUGI)
    c.key(24, KATSUGI, chest=(-5, -13, -3), hips_pos=(.3, -2.4, .2), aim_r=(.85, -.55, -.60), aim_l=(-.44, -.80, -.48), ease='inout_sine')
    c.key(48, KATSUGI, ease='inout_sine')
    p, e, r = FP_KATSUGI
    fp(c, 'r', (0, p, e, r), (24, (11.2, -8.9, -11.1), (15.6, -15.4, -4), 32, 'inout_sine'), (48, p, e, r, 'inout_sine'))
    fp(c, 'l', (0, *off(0)[1:4]), (48, *off(0)[1:4]))
    return c


def ougi_nagi_r():
    """薙風・右へ。左腰の後ろまで扇を引き絞り(2)、腰から回して横一文字に薙ぐ(4)。重い扇に体ごと持って行かれる"""
    c = cast('ougi_nagi_r', 16, fade=(1, 5))
    c.key(0, KATSUGI)
    c.key(2.2, BASE, hips=(-8, 38, 4), hips_pos=(-1.4, -4.6, .8), torso=(-8, 16, 2), chest=(-8, 26, 6), look=(0, 0, 0), foot_r=(3.2, 0, -3.0, 0, 8), foot_l=(-4.2, 0, 3.6, 0, 48),
          aim_r=(-.92, -.10, -.42), forearm_r=(30, 0, 0), elbow_r=60, aim_l=(-.70, -.50, .10), forearm_l=(50, 0, 0), ease='out_cubic')
    c.key(4.4, BASE, hips=(-6, -34, -8), hips_pos=(2.0, -5.0, -1.8), torso=(-2, -20, -4), chest=(2, -34, -8), look=(2, 0, 6), foot_r=(6.0, 0, -4.6, 0, 30), foot_l=(-5.4, 0, 5.4, -22, 42),
          aim_r=(.98, .06, -.34), forearm_r=(4, 0, 0), elbow_r=20, aim_l=(-.74, -.30, .55), forearm_l=(30, 0, 0), ease='out_quart')
    c.hold(4.4, 7.5, dict(aim_r=(-.04, .16, .60), chest=(2, -10, -2), hips=(0, -6, 0)))
    c.key(16, KATSUGI, ease='inout_sine')
    finish(c, aim_r=.1, forearm_r=.3)
    p, e, r = FP_KATSUGI
    fp(c, 'r', (0, p, e, r), (2.2, (-7.4, -8.2, -9.6), (2.6, -13.4, -3.6), 92, 'out_cubic'), (4.4, (10.6, -6.6, -11.6), (15, -12, -3), 80, 'out_quart'), (7.5, (12.8, -6.6, -9.0), (16.4, -12, -2), 70, 'out_sine'), (16, p, e, r, 'inout_sine'))
    fp(c, 'l', (0, *off(0)[1:4]), (16, *off(0)[1:4]))
    c.cam(rot=[[0, 0, 0, 0], [2.2, -.4, 1.4, -1.0, 'out_cubic'], [4.4, .3, -1.8, 1.6, 'out_quart'], [8, 0, -.5, .5, 'out_sine'], [16, 0, 0, 0, 'inout_sine']])
    return c


def ougi_nagi_l():
    """薙風・左へ。右の後ろから振り戻す"""
    c = cast('ougi_nagi_l', 16, fade=(1, 5))
    c.key(0, KATSUGI)
    c.key(2.2, BASE, hips=(-6, -40, -4), hips_pos=(1.6, -4.4, 1.0), torso=(-4, -16, -2), chest=(-2, -30, -6), look=(0, 0, 0), foot_r=(4.4, 0, 4.2, 0, 54), foot_l=(-3.2, 0, -3.8, 0, -6),
          aim_r=(.92, .10, .50), forearm_r=(26, 0, 0), elbow_r=20, aim_l=(-.30, -.50, -.80), forearm_l=(56, 0, 0), ease='out_cubic')
    c.key(4.4, BASE, hips=(-8, 36, 7), hips_pos=(-1.8, -5.2, -2.6), torso=(-6, 18, 4), chest=(-6, 34, 8), look=(2, 0, -6), foot_r=(4.6, 0, 5.0, -20, 24), foot_l=(-5.6, 0, -4.6, 0, -26),
          aim_r=(-.86, .04, -.58), forearm_r=(10, 0, 0), elbow_r=66, aim_l=(-.80, -.44, .46), forearm_l=(40, 0, 0), ease='out_quart')
    c.hold(4.4, 7.5, dict(aim_r=(-.10, .12, .28), chest=(0, 8, 1), hips=(0, 4, 0)))
    c.key(16, KATSUGI, ease='inout_sine')
    finish(c, aim_r=.1, forearm_r=.3)
    p, e, r = FP_KATSUGI
    fp(c, 'r', (0, p, e, r), (2.2, (13.4, -6.2, -8.4), (17, -12, -1), 66, 'out_cubic'), (4.4, (-5.6, -7.4, -11.4), (4.4, -12.6, -4), 92, 'out_quart'), (7.5, (-7.8, -7.8, -9.6), (2.4, -13, -3.4), 96, 'out_sine'), (16, p, e, r, 'inout_sine'))
    fp(c, 'l', (0, *off(0)[1:4]), (16, *off(0)[1:4]))
    c.cam(rot=[[0, 0, 0, 0], [2.2, -.4, -1.4, 1.0, 'out_cubic'], [4.4, .3, 1.8, -1.6, 'out_quart'], [8, 0, .5, -.5, 'out_sine'], [16, 0, 0, 0, 'inout_sine']])
    return c


def ougi_ren():
    """裂嵐。頭上で扇をひと回しして風を絡め取り(2-6)、踏み込んで切っ先ごと前へ突き放つ(8)"""
    c = cast('ougi_ren', 24, fade=(1, 6))
    c.key(0, KATSUGI)
    c.key(2.4, BASE, hips=(0, -26, -3), hips_pos=(.8, -2.4, 1.0), torso=(4, -12, -4), chest=(8, -20, -6), look=(4, 0, 0), foot_r=(3.8, 0, 4.4, 0, 44), foot_l=(-3.0, 0, -3.2, 0, 0),
          aim_r=(.70, .80, .10), forearm_r=(30, 0, 0), elbow_r=20, aim_l=(-.60, -.10, -.80), forearm_l=(24, 0, 0), ease='out_cubic')
    c.set(3.8, 'linear', aim_r=(.10, 1, -.50), chest=(8, -4, 2))
    c.set(5.0, 'linear', aim_r=(-.40, .90, .10), chest=(12, 2, 4))
    c.key(6.4, BASE, hips=(-2, -40, -4), hips_pos=(1.0, -4.2, 1.6), torso=(0, -16, -4), chest=(0, -30, -6), look=(2, 0, 0), foot_r=(4.2, 0, 4.8, 0, 52), foot_l=(-3.0, 0, -2.6, 0, 0),
          aim_r=(.80, .02, .56), forearm_r=(76, 0, 0), elbow_r=30, aim_l=(-.24, .05, -1), forearm_l=(6, 0, 0), ease='inout_quad')
    c.key(8.0, BASE, hips=(-16, 26, 0), hips_pos=(-.4, -5.6, -4.4), torso=(-10, 14, 0), chest=(-8, 24, 2), look=(2, 0, 0), foot_r=(3.8, 0, 7.0, -34, 24), foot_l=(-3.4, 0, -7.4, 0, 0),
          aim_r=(.02, .02, -1), forearm_r=(2, 0, 0), elbow_r=20, arm_r_pos=(0, 0, -1.2), aim_l=(-.80, -.40, .55), forearm_l=(40, 0, 0), ease='out_expo')
    c.hold(8, 15, dict(chest=(3, -2, 0), hips_pos=(0, .4, .6)))
    c.key(24, KATSUGI, arm_r_pos=(0, 0, 0), ease='inout_sine')
    finish(c, aim_r=.05, forearm_r=.2)
    p, e, r = FP_KATSUGI
    fp(c, 'r', (0, p, e, r), (2.4, (10.4, -1.4, -10.4), (16.4, -9, -4), 40, 'out_cubic'), (5.0, (8.8, 1.2, -10.4), (16.4, -7.4, -4.4), 20, 'inout_sine'), (6.4, (11.6, -5.4, -7.4), (15.6, -11.6, -1), 60, 'inout_quad'), (8.0, (5.4, -6.8, -14.4), (10.6, -12, -5), 88, 'out_expo'), (15, (5.6, -7.0, -13.6), (10.8, -12.2, -4.8), 88, 'out_sine'), (24, p, e, r, 'inout_sine'))
    fp(c, 'l', (0, *off(0)[1:4]), (24, *off(0)[1:4]))
    c.cam(rot=[[0, 0, 0, 0], [2.4, .8, -.8, .8, 'out_cubic'], [5, 1.0, .8, -.8, 'inout_sine'], [6.4, .4, -1.2, 1.0, 'inout_quad'], [8, -1.4, .4, -.4, 'out_expo'], [15, -.3, 0, 0, 'out_sine'], [24, 0, 0, 0, 'inout_sine']])
    return c


def ougi_oroshi():
    """颪。沈んで(2)跳び、宙で弓なりに反って両手の扇を天へ開き切ったまま溜め(14)、体を二つに折って叩き下ろす(17)。低く着地(20)"""
    c = cast('ougi_oroshi', 37, fade=(1, 7), air=True)
    up = dict(BASE, foot_r=None, foot_l=None)
    up = {k: v for k, v in up.items() if v is not None and k not in ('knee_r', 'knee_l')}
    c.key(0, KATSUGI)
    c.key(2.2, BASE, hips=(-16, -12, 0), hips_pos=(0, -7.0, .8), torso=(-10, -6, 0), chest=(-10, -10, 0), look=(6, 0, 0), foot_r=(3.4, 0, 2.8, 0, 30), foot_l=(-3.2, 0, -2.6, 0, 6),
          aim_r=(.40, -.80, .55), forearm_r=(20, 0, 0), elbow_r=10, aim_l=(-.40, -.80, .40), forearm_l=(24, 0, 0), ease='out_cubic')
    c.key(5.0, BASE, hips=(6, 0, 0), hips_pos=(0, 0, 0), torso=(8, 0, 0), chest=(12, 0, 0), look=(6, 0, 0), foot_r=(2.6, .5, 1.6, -40, 14), foot_l=(-2.6, .5, .6, -40, 4),
          aim_r=(.16, 1, -.10), forearm_r=(16, 0, 0), elbow_r=20, aim_l=(-.10, 1, -.16), forearm_l=(24, 0, 0), elbow_l=20, ease='out_quart')
    c.key(14.6, BASE, hips=(18, 0, 0), hips_pos=(0, 1.0, 0), torso=(12, 0, 0), chest=(20, 0, 0), look=(-8, 0, 0), foot_r=(2.8, 4.4, 6.4, -70, 14), foot_l=(-2.8, 3.0, 5.0, -66, 4),
          aim_r=(.14, 1, .46), forearm_r=(34, 0, 0), elbow_r=20, aim_l=(-.08, 1, .40), forearm_l=(42, 0, 0), elbow_l=20, ease='inout_sine')
    c.key(17.0, BASE, hips=(-34, 0, 0), hips_pos=(0, -4.0, 1.0), torso=(-22, 0, 0), chest=(-22, 0, 0), look=(-4, 0, 0), foot_r=(3.4, 1.0, 5.6, -46, 24), foot_l=(-3.2, 1.6, -4.4, 10, 4),
          aim_r=(.06, -.62, -1), forearm_r=(4, 0, 0), elbow_r=20, aim_l=(.06, -.66, -1), forearm_l=(10, 0, 0), elbow_l=20, ease='out_expo')
    c.key(20.0, BASE, hips=(-26, 0, 0), hips_pos=(0, -8.0, -1.0), torso=(-18, 0, 0), chest=(-18, 0, 0), look=(4, 0, 0), foot_r=(4.0, 0, 6.6, -40, 28), foot_l=(-3.8, 0, -5.6, 0, 2),
          aim_r=(.10, -.70, -.90), forearm_r=(10, 0, 0), elbow_r=20, aim_l=(.02, -.74, -.90), forearm_l=(16, 0, 0), elbow_l=20, ease='out_quad')
    c.hold(20, 27, dict(chest=(4, 0, 0), hips_pos=(0, 1.0, 0)))
    c.key(37, KATSUGI, ease='inout_sine')
    finish(c, aim_r=.05, forearm_r=.15)
    p, e, r = FP_KATSUGI
    fp(c, 'r', (0, p, e, r), (2.2, (10.4, -12, -8), (14, -18, -2), 30, 'out_cubic'), (5.0, (9.0, 6.6, -9.0), (17.4, -3.0, -4.6), 10, 'out_quart'), (14.6, (8.4, 8.4, -7.4), (17.0, -.6, -3.6), 8, 'inout_sine'), (17, (3.8, -7.6, -13.4), (9.0, -13, -4.6), 10, 'out_expo'), (27, (4.0, -8.4, -12.6), (9.2, -13.8, -4.4), 12, 'out_sine'), (37, p, e, r, 'inout_sine'))
    fp(c, 'l', (0, *off(0)[1:4]), (2.2, *off(0)[1:4]), (5.0, (9.0, 6.0, -8.8), (17.4, -3.6, -4.6), 10, 'out_quart'), (14.6, (8.4, 7.8, -7.2), (17.0, -1.2, -3.6), 8, 'inout_sine'), (17, (3.0, -8.6, -12.8), (8.6, -14, -4.2), 10, 'out_expo'), (27, (3.2, -9.4, -12.2), (8.8, -14.8, -4), 12, 'out_sine'), (35, *off(0)[1:4], 'inout_sine'))
    c.cam(rot=[[0, 0, 0, 0], [2.2, -1.2, 0, 0, 'out_cubic'], [5, 1.4, 0, 0, 'out_quart'], [14.6, 2.2, 0, 0, 'inout_sine'], [17, -2.6, 0, 0, 'out_expo'], [23, -.6, 0, 0, 'out_sine'], [37, 0, 0, 0, 'inout_sine']])
    return c


def ougi_tate():
    """扇の盾。開き切った扇を体の前へ立て、左手で骨を支えて踏ん張る"""
    c = Clip('player/ougi_tate', 24, 'loop', mask='upper', fade=(2, 4))
    k = dict(BASE, hips=(-6, 14, 0), hips_pos=(0, -4.2, -.6), torso=(-6, 8, 0), chest=(-6, 12, 0), look=(0, 0, 0), foot_r=(3.6, 0, 4.4, 0, 34), foot_l=(-3.2, 0, -4.4, 0, 0),
             aim_r=(.10, -.44, -1), forearm_r=(26, 0, 0), elbow_r=30, aim_l=(-.10, -.06, -1), forearm_l=(20, 0, 0), elbow_l=20)
    c.key(0, k)
    c.key(12, k, chest=(-4, 12, 0), hips_pos=(0, -4.5, -.5), ease='inout_sine')
    c.key(24, k, ease='inout_sine')
    fp(c, 'r', (0, (4.4, -8.6, -11.8), (10, -14, -4), 60), (12, (4.4, -8.9, -11.7), (10, -14.2, -4), 60, 'inout_sine'), (24, (4.4, -8.6, -11.8), (10, -14, -4), 60, 'inout_sine'))
    fp(c, 'l', (0, (7.6, -7.0, -12.4), (12, -13, -4), 60), (24, (7.6, -7.0, -12.4), (12, -13, -4), 60))
    return c




# ---- 千本風車。右手に一本の風車を持つ。風車そのものは RasenKazagurumaFx(Java) が手の先に描く

TE = dict(BASE, aimw_r=0, aimw_l=0, reachw_r=1, reachw_l=1)
KAZA_FP = ((5.6, -7.6, -11.4), (10.4, -14, -4), 8)


def kaza_ibuki():
    """掲げた風車を顔の前へ下ろし(5)、深く吸い(8)、ふっと吹く(10-14)。回り出した羽根を、首をかしげて見守る"""
    c = cast('kaza_ibuki', 44, fade=(2.5, 5))
    c.key(0, TE, hips=(2, -10, 0), hips_pos=(0, -1.0, .6), torso=(2, -5, 0), chest=(6, -8, 0), look=(10, 0, 0), foot_r=(2.8, 0, 2.2, 0, 24), foot_l=(-2.6, 0, -1.4, 0, 2), reach_r=(6.5, 31, -7), reach_l=(-6.4, 11.4, -1.6), elbow_r=20)
    c.key(5, TE, hips=(0, -6, 0), hips_pos=(0, -1.0, .4), torso=(-1, -4, 0), chest=(-2, -6, 0), look=(-6, -6, 3), foot_r=(2.8, 0, 2.2, 0, 24), foot_l=(-2.6, 0, -1.4, 0, 2), reach_r=(2.2, 18.6, -11.0), reach_l=(-6.2, 11.6, -1.8), elbow_r=24, ease='inout_sine')
    c.key(9, TE, hips=(4, -8, 0), hips_pos=(0, -.7, 1.4), torso=(7, -5, 0), chest=(13, -7, 0), look=(8, -5, 2), foot_r=(2.8, 0, 2.2, 0, 24), foot_l=(-2.6, 0, -1.4, 0, 2), reach_r=(2.3, 18.9, -10.6), reach_l=(-6.0, 12.4, -1.4), elbow_r=26, ease='inout_sine')
    c.key(11.5, TE, hips=(-6, -2, 0), hips_pos=(0, -1.6, -.9), torso=(-8, -2, 0), chest=(-12, -3, 0), look=(-7, -4, 2), foot_r=(2.8, 0, 2.2, 0, 24), foot_l=(-2.6, 0, -1.4, 0, 2), reach_r=(2.2, 18.5, -11.6), reach_l=(-6.3, 11.4, -2.2), elbow_r=24, ease='out_cubic')
    c.hold(11.5, 17, dict(chest=(-2, 0, 0), hips_pos=(0, -.1, -.2)))
    c.key(24, TE, hips=(0, -8, 1), hips_pos=(.3, -1.0, .3), torso=(0, -5, 2), chest=(2, -9, 4), look=(-3, -5, -9), foot_r=(2.8, 0, 2.2, 0, 24), foot_l=(-2.6, 0, -1.4, 0, 2), reach_r=(3.4, 18.2, -10.4), reach_l=(-6.4, 11.2, -1.4), elbow_r=26, ease='inout_sine')
    c.key(44, TE, hips=(1, -9, 1), hips_pos=(.3, -1.1, .4), torso=(1, -5, 2), chest=(4, -10, 4), look=(3, 0, -4), foot_r=(2.8, 0, 2.2, 0, 24), foot_l=(-2.6, 0, -1.4, 0, 2), reach_r=(4.4, 17.8, -9.8), reach_l=(-6.4, 11.2, -1.4), elbow_r=26, ease='inout_sine')
    finish(c, 0, aim_r=.1, forearm_r=.2)
    p, e, r = KAZA_FP
    fp(c, 'r', (0, (9, -3, -10), (13, -11, -3), 20), (5, (4.2, -7.4, -10.2), (9.8, -13.6, -3.4), 6, 'inout_sine'), (9, (4.0, -7.0, -9.8), (9.6, -13.4, -3.2), 4, 'inout_sine'), (12, (4.4, -7.6, -10.8), (10, -13.8, -3.6), 8, 'out_cubic'), (24, p, e, r, 'inout_sine'), (44, (6.4, -8.0, -11.2), (11, -14.2, -4), 10, 'inout_sine'))
    fp(c, 'l', (0, *off(0)[1:4]), (44, *off(0)[1:4]))
    c.cam(rot=[[0, 0, 0, 0], [5, .4, 0, 0, 'inout_sine'], [9, 1.6, 0, 0, 'inout_sine'], [12, -1.6, 0, 0, 'out_cubic'], [24, 0, 0, .8, 'inout_sine'], [44, 0, 0, 0, 'inout_sine']])
    return c


def kaza_kakage():
    """一歩踏み出し、風車を天へ掲げる(5)。大風車と同じ形に体を張り、風に押されて揺れ続ける"""
    c = cast('kaza_kakage', 66, fade=(3, 4))
    c.key(0, TE, hips=(2, -14, 0), hips_pos=(0, -3.2, 1.0), torso=(-4, -8, 0), chest=(-8, -14, 0), look=(-2, 0, 0), foot_r=(2.8, 0, 2.2, 0, 24), foot_l=(-2.6, 0, -1.4, 0, 2), reach_r=(5.6, 15.0, -7.0), reach_l=(-6.0, 11.0, -3.4), elbow_r=20)
    up = dict(TE, hips=(6, -16, -2), hips_pos=(.4, -1.6, -1.2), torso=(8, -8, -3), chest=(14, -14, -6), look=(26, 4, 0), foot_r=(3.4, 0, 5.0, 0, 34), foot_l=(-2.8, 0, -4.4, 0, 4), reach_r=(6.6, 37.0, -5.6), reach_l=(-9.0, 12.2, 3.6), elbow_r=0, elbow_l=10)
    c.key(5, up, ease='out_quart')
    for t, k in ((18, 1), (32, -1), (47, 1), (62, 0)):
        c.key(t, up, hips_pos=(.4 + .35 * k, -1.8 - .3 * k, -1.2), chest=(14 + 2 * k, -14 - 3 * k, -6 - 2 * k), torso=(8, -8 - 2 * k, -3), reach_r=(6.6 - 1.1 * k, 37.0, -5.6 + 1.0 * k), reach_l=(-9.0 - .5 * k, 12.2 + .7 * k, 3.6), ease='inout_sine')
    c.key(66, up, ease='inout_sine')
    finish(c, 0, aim_r=.1, forearm_r=.2)
    fp(c, 'r', (0, (6.4, -8.4, -11), (11, -14.6, -4), 10), (5, (10.4, -1.6, -11.2), (14.4, -10.6, -4.6), 14, 'out_quart'), (32, (10.8, -1.2, -11.0), (14.8, -10.2, -4.4), 18, 'inout_sine'), (66, (10.4, -1.6, -11.2), (14.4, -10.6, -4.6), 14, 'inout_sine'))
    fp(c, 'l', (0, *off(0)[1:4]), (66, *off(0)[1:4]))
    c.cam(rot=[[0, 0, 0, 0], [3, -.8, 0, 0, 'inout_sine'], [6, 1.2, 0, -.8, 'out_quart'], [32, .4, 0, .8, 'inout_sine'], [66, 0, 0, 0, 'inout_sine']])
    return c


def kaza_tome():
    """風車を目の前へ戻し(5)、左手を添えて羽根を止める(8)。そのまま息も止める。離すと(24)、両腕が大きく開く"""
    c = cast('kaza_tome', 54, fade=(3, 6))
    ft = dict(foot_r=(3.4, 0, 5.0, 0, 34), foot_l=(-2.8, 0, -4.4, 0, 4))
    c.key(0, TE, hips=(4, -14, -2), hips_pos=(.4, -1.6, -.8), torso=(4, -8, -2), chest=(8, -12, -4), look=(16, 2, 0), reach_r=(6.0, 32.0, -7.6), reach_l=(-9.0, 13.2, 1.6), elbow_r=10, elbow_l=10, **ft)
    c.key(4.6, TE, hips=(-3, -14, 0), hips_pos=(0, -2.6, -.6), torso=(-4, -8, 0), chest=(-5, -10, 0), look=(-5, -3, 3), reach_r=(.4, 17.4, -11.2), reach_l=(-10.4, 20.6, -8.0), elbow_r=26, elbow_l=26, ease='inout_cubic', **ft)
    st = dict(TE, hips=(-4, -12, 0), hips_pos=(0, -3.0, -1.0), torso=(-5, -6, 0), chest=(-7, -6, 0), look=(-6, -2, 4), reach_r=(.4, 17.2, -11.4), reach_l=(-4.2, 22.0, -11.4), elbow_r=26, elbow_l=34, **ft)
    c.key(8, st, ease='out_cubic')
    c.key(23.6, st, ease='linear')
    op = dict(TE, hips=(8, -20, 3), hips_pos=(.6, -2.4, 1.6), torso=(9, -12, 3), chest=(18, -18, 6), look=(12, 0, 0), foot_r=(4.2, 0, 6.4, 0, 40), foot_l=(-4.2, 0, -4.6, 0, 8), reach_r=(10.5, 30.0, -5.6), reach_l=(-17.0, 25.0, 1.0), elbow_r=10, elbow_l=0)
    c.key(26.4, op, ease='out_expo')
    c.hold(26.4, 40, dict(chest=(-4, 3, -1), torso=(-2, 1, 0), hips_pos=(0, -.5, -.6), reach_l=(1.0, -1.4, .8), reach_r=(-.6, -1.2, .4)))
    c.key(54, TE, hips=(1, -10, 1), hips_pos=(.2, -1.4, .2), torso=(1, -5, 1), chest=(3, -8, 2), look=(4, 0, -3), foot_r=(3.0, 0, 3.0, 0, 26), foot_l=(-2.6, 0, -2.0, 0, 2), reach_r=(6.4, 17.0, -8.0), reach_l=(-6.6, 11.6, -1.0), elbow_r=20, ease='inout_sine')
    finish(c, 0, aim_r=.1, forearm_r=.2)
    fp(c, 'r', (0, (9.8, -3.0, -11), (14, -11.4, -4.4), 14), (4.6, (3.4, -8.2, -10.6), (9.4, -14.2, -3.6), 6, 'inout_cubic'), (8, (3.2, -8.4, -10.4), (9.2, -14.4, -3.4), 6, 'out_cubic'), (23.6, (3.2, -8.4, -10.4), (9.2, -14.4, -3.4), 6, 'linear'), (26.4, (10.0, -5.6, -9.8), (14.2, -12.6, -3), 20, 'out_expo'), (40, (9.6, -6.4, -10.2), (13.8, -13.2, -3.2), 18, 'out_sine'), (54, *KAZA_FP, 'inout_sine'))
    fp(c, 'l', (0, *off(0)[1:4]), (3, *off(0)[1:4]), (8, (1.8, -3.8, -11.4), (7.8, -10.8, -4.2), 60, 'out_cubic'), (23.6, (1.8, -3.8, -11.4), (7.8, -10.8, -4.2), 60, 'linear'), (26.4, (12.5, -2.6, -8.4), (15.4, -10.6, -1.8), 88, 'out_expo'), (36, (13.4, -5.6, -7.4), (15.8, -12.6, -1.4), 80, 'out_sine'), off(48))
    c.cam(rot=[[0, 0, 0, 0], [5, -.6, 0, 0, 'inout_sine'], [8, -1.0, 0, .6, 'out_cubic'], [23.6, -1.0, 0, .6, 'linear'], [26.4, 2.6, 0, -1.6, 'out_expo'], [40, .6, 0, 0, 'inout_sine'], [54, 0, 0, 0, 'inout_sine']])
    return c


def kaza_nagori():
    """名残。舞い落ちる紙を見上げてから(12)、手の中で回り続ける小さな一本へ目を落とす(26)"""
    c = cast('kaza_nagori', 60, fade=(5, 8))
    ft = dict(foot_r=(3.0, 0, 3.0, 0, 26), foot_l=(-2.6, 0, -2.0, 0, 2))
    c.key(0, TE, hips=(1, -10, 1), hips_pos=(.2, -1.4, .2), torso=(1, -5, 1), chest=(3, -8, 2), look=(4, 0, -3), reach_r=(6.4, 17.0, -8.0), reach_l=(-6.6, 11.6, -1.0), elbow_r=20, **ft)
    c.key(12, TE, hips=(2, -14, 2), hips_pos=(.5, -1.0, .4), torso=(4, -8, 2), chest=(8, -14, 4), look=(26, 8, -6), reach_r=(6.0, 17.6, -8.6), reach_l=(-6.6, 11.4, -.6), elbow_r=20, ease='inout_sine', **ft)
    c.key(27, TE, hips=(-1, -12, 1), hips_pos=(.5, -1.3, .3), torso=(-3, -7, 1), chest=(-4, -12, 3), look=(-16, -8, 6), reach_r=(4.4, 16.6, -9.6), reach_l=(-6.4, 11.6, -1.2), elbow_r=24, ease='inout_sine', **ft)
    c.key(44, TE, hips=(0, -12, 1), hips_pos=(.4, -1.1, .4), torso=(-2, -7, 1), chest=(-2, -12, 3), look=(-14, -8, 8), reach_r=(4.5, 16.9, -9.5), reach_l=(-6.4, 11.4, -1.0), elbow_r=24, ease='inout_sine', **ft)
    c.key(60, END, ease='inout_sine')
    finish(c, 0, aim_r=.1, forearm_r=.2)
    p, e, r = KAZA_FP
    fp(c, 'r', (0, p, e, r), (27, (4.8, -7.4, -10.6), (10, -13.8, -3.6), 6, 'inout_sine'), (44, (4.8, -7.2, -10.6), (10, -13.6, -3.6), 6, 'inout_sine'), off(58))
    fp(c, 'l', (0, *off(0)[1:4]), (60, *off(0)[1:4]))
    c.cam(rot=[[0, 0, 0, 0], [12, .8, 0, 0, 'inout_sine'], [27, -.8, 0, .6, 'inout_sine'], [60, 0, 0, 0, 'inout_sine']])
    return c


# ---- 天昇大竜巻。両手で空の裾を掴み、天井ごと引き降ろす

def tatsu_yobi():
    """両腕を高く開いて空を掴み(5)、重い物を引くように震えながら耐え(24-34)、腰まで一気に引き落とす(39)。立った柱へ片手を向け、手綱のように引き続ける"""
    c = cast('tatsu_yobi', 150, fade=(1, 8))
    lo = dict(foot_r=(4.4, 0, 3.4, 0, 32), foot_l=(-4.4, 0, -2.6, 0, 6))
    c.key(0, TE, hips=(-6, 0, 0), hips_pos=(0, -4.6, .4), torso=(-12, 0, 0), chest=(-16, 0, 0), look=(-18, 0, 0), reach_r=(5.0, 12.0, -7.4), reach_l=(-5.0, 12.0, -7.4), elbow_r=20, elbow_l=20, **lo)
    up = dict(TE, hips=(9, 0, 0), hips_pos=(0, -1.0, -1.2), torso=(12, 0, 0), chest=(16, 0, 0), look=(36, 0, 0), reach_r=(10.6, 36.0, -4.0), reach_l=(-10.6, 36.0, -4.0), elbow_r=4, elbow_l=4, **lo)
    c.key(4.6, up, ease='out_expo')
    c.key(14, up, reach_r=(9.0, 36.4, -5.0), reach_l=(-9.0, 36.4, -5.0), chest=(18, 3, 0), hips_pos=(0, -1.6, -1.0), ease='inout_sine')
    pull = dict(TE, hips=(2, 0, 0), hips_pos=(0, -4.4, .6), torso=(4, 0, 0), chest=(6, 0, 0), look=(30, 0, 0), reach_r=(8.0, 31.0, -8.0), reach_l=(-8.0, 31.0, -8.0), elbow_r=16, elbow_l=16, **lo)
    c.key(25, pull, ease='inout_sine')
    c.key(35.5, pull, hips_pos=(0, -5.2, .9), reach_r=(8.2, 29.6, -8.2), reach_l=(-8.2, 29.6, -8.2), chest=(9, 0, 0), ease='inout_sine')
    down = dict(TE, hips=(-14, 0, 0), hips_pos=(0, -7.0, -.6), torso=(-16, 0, 0), chest=(-20, 0, 0), look=(8, 0, 0), reach_r=(8.6, 9.6, 1.6), reach_l=(-8.6, 9.6, 1.6), elbow_r=30, elbow_l=30, **lo)
    c.key(38.6, down, ease='out_expo')
    c.hold(38.6, 52, dict(chest=(4, 0, 0), hips_pos=(0, .5, .2)))
    st = dict(foot_r=(3.6, 0, 5.0, 0, 34), foot_l=(-3.0, 0, -4.4, 0, 4))
    rein = dict(TE, hips=(2, -18, 0), hips_pos=(.4, -2.6, -.6), torso=(3, -10, 0), chest=(6, -16, 0), look=(16, 2, 0), reach_r=(4.0, 25.6, -14.4), reach_l=(-8.2, 12.6, 2.4), elbow_r=0, elbow_l=20, **st)
    c.key(66, rein, ease='inout_sine')
    for t, k in ((84, 1), (102, -1), (120, 1)):
        c.key(t, rein, hips_pos=(.4 + .4 * k, -2.8 - .3 * k, -.6), chest=(6 + 2 * k, -16 - 5 * k, -2 * k), reach_r=(4.0 - 3.0 * k, 25.6 + 1.4 * k, -14.4 + .8 * k), reach_l=(-8.2 - .6 * k, 12.6 + .8 * k, 2.4), ease='inout_sine')
    c.key(134, rein, ease='inout_sine')
    c.key(150, END, foot_r=(3.0, 0, 3.6, 0, 30), foot_l=(-2.6, 0, -4.4, 0, 4), ease='inout_sine')
    c.tremble(.6, 20, 37, bones=('arm_r', 'arm_l', 'chest'))
    finish(c, 0, aim_r=.1, forearm_r=.2)
    fp(c, 'r', (0, (5.0, -10.4, -9.6), (11, -14.4, -3), 20), (4.6, (8.6, 1.8, -10.2), (12.4, -8.4, -5), 24, 'out_expo'), (25, (7.4, -.6, -11.6), (11.8, -10, -4.8), 30, 'inout_sine'), (35.5, (7.6, -1.6, -11.8), (12, -10.8, -4.8), 32, 'inout_sine'), (38.6, (10.4, -12.4, -8.4), (13.6, -17, -2), 50, 'out_expo'), (52, (10.0, -11.6, -8.8), (13.4, -16.6, -2.2), 48, 'inout_sine'), (66, (5.6, -4.4, -13.6), (10.8, -11.4, -5), 12, 'inout_sine'), (102, (7.4, -5.0, -13.4), (12, -12, -4.8), 16, 'inout_sine'), (134, (5.8, -4.6, -13.6), (11, -11.6, -5), 12, 'inout_sine'), off(147))
    fp(c, 'l', (0, (5.0, -10.4, -9.6), (11, -14.4, -3), 20), (4.6, (8.6, 1.8, -10.2), (12.4, -8.4, -5), 24, 'out_expo'), (25, (7.4, -.6, -11.6), (11.8, -10, -4.8), 30, 'inout_sine'), (35.5, (7.6, -1.6, -11.8), (12, -10.8, -4.8), 32, 'inout_sine'), (38.6, (10.4, -12.4, -8.4), (13.6, -17, -2), 50, 'out_expo'), (52, (10.6, -12.6, -8.4), (13.8, -17.4, -2), 50, 'inout_sine'), off(62))
    c.cam(rot=[[0, -1.6, 0, 0], [4.6, 3.2, 0, 0, 'out_expo'], [35.5, 1.2, 0, 0, 'inout_sine'], [38.6, -4.6, 0, 0, 'out_expo'], [52, -.8, 0, 0, 'inout_sine'], [102, .4, 0, .8, 'inout_sine'], [150, 0, 0, 0, 'inout_sine']])
    return c


# ---- 真空圏。右手に紐の鈴、左手で空気を三度握り締める

def suzu_shizume():
    """右手で鈴を目の高さに掲げ、左手を的へ開く。三度(15,25,35)握って引き寄せ、40から微動もせず、48で左手を開き切る。鈴が一度鳴るのを聞いて(65)降ろす"""
    c = cast('suzu_shizume', 86, fade=(1, 8))
    st = dict(foot_r=(3.4, 0, 3.8, 0, 32), foot_l=(-3.2, 0, -4.0, 0, 6))
    R = dict(reach_r=(3.4, 24.6, -13.6), elbow_r=10)
    c.key(0, TE, hips=(0, -8, 0), hips_pos=(0, -3.0, .4), torso=(0, -4, 0), chest=(2, -6, 0), look=(2, 0, 0), reach_r=(6.0, 17.0, -9.0), reach_l=(-5.0, 16.0, -8.0), elbow_r=20, elbow_l=20, **st)
    a = dict(TE, hips=(3, 14, 0), hips_pos=(0, -2.4, -.2), torso=(3, 8, 0), chest=(5, 12, 0), look=(4, 0, 0), reach_l=(-4.4, 21.4, -14.2), elbow_l=6, **R, **st)
    c.key(6, a, ease='out_expo')
    c.key(12.6, a, reach_l=(-5.0, 21.8, -14.6), chest=(6, 14, 0), ease='inout_sine')
    b = [(-4.6, 20.4, -11.8), (-4.8, 19.0, -9.4), (-5.2, 17.4, -6.6)]
    tw = [8, 2, -5]
    for k, t in enumerate((15, 25, 35)):
        c.key(t, a, reach_l=b[k], elbow_l=12 + 8 * k, hips=(1 - 3 * k, 12 - 6 * k, 0), hips_pos=(0, -3.0 - .9 * k, .1 + .3 * k), chest=(2 - 4 * k, tw[k], 0), torso=(1 - 2 * k, tw[k] * .6, 0), look=(4 + 2 * k, 0, 0), ease='out_expo')
        if k < 2:
            c.key(t + 7.6, a, reach_l=(b[k][0], b[k][1] + .5, b[k][2] - 1.0), elbow_l=10 + 8 * k, hips=(1 - 3 * k, 13 - 6 * k, 0), hips_pos=(0, -2.8 - .9 * k, .1 + .3 * k), chest=(3 - 4 * k, tw[k] + 2, 0), torso=(1 - 2 * k, tw[k] * .6 + 1, 0), look=(4 + 2 * k, 0, 0), ease='inout_sine')
    end = dict(a, reach_l=(-5.2, 17.2, -6.2), elbow_l=28, hips=(-6, -1, 0), hips_pos=(0, -5.0, .7), chest=(-7, -6, 0), torso=(-4, -3, 0), look=(9, 0, 0))
    c.key(40, end, ease='inout_sine')
    c.key(47, end)
    c.key(49.4, a, reach_l=(-13.6, 21.6, -5.0), elbow_l=0, reach_r=(3.6, 23.0, -11.6), hips=(6, -10, 0), hips_pos=(0, -3.4, 1.4), torso=(6, -8, 0), chest=(10, -16, 0), look=(6, 0, 0), ease='out_expo')
    c.hold(49.4, 60, dict(reach_l=(.6, -1.2, .4), chest=(-3, 2, 0)))
    lis = dict(a, reach_l=(-6.4, 11.2, -.6), elbow_l=10, reach_r=(3.4, 23.6, -12.8), hips=(0, -6, 0), hips_pos=(0, -1.4, 0), torso=(0, -4, 0), chest=(0, -6, 0), look=(-6, -10, 0))
    c.key(66, lis, ease='inout_sine')
    c.key(75, lis, reach_r=(3.4, 23.2, -12.6), look=(-9, -10, 0), ease='inout_sine')
    c.key(86, END, foot_r=(2.6, 0, 2.6, 0, 26), foot_l=(-2.4, 0, -3.0, 0, 6), ease='inout_sine')
    c.tremble(.5, 26, 39, bones=('arm_l', 'chest'))
    finish(c, 0, aim_l=.1, forearm_l=.2)
    fp(c, 'r', (0, (6.4, -6.0, -11.0), (11, -11, -4), 20), (6, (8.4, 2.6, -14.0), (14.4, -6.4, -5), 14, 'out_expo'), (40, (8.0, 2.2, -13.6), (14.2, -6.8, -5), 14, 'inout_sine'), (47, (8.0, 2.2, -13.6), (14.2, -6.8, -5), 14), (49.4, (9.2, 1.2, -12.4), (15, -7.8, -4.4), 18, 'out_expo'), (62, (7.8, 2.0, -14.0), (14.2, -7.0, -5), 14, 'inout_sine'), (75, (7.8, 1.8, -14.0), (14.2, -7.2, -5), 14, 'inout_sine'), off(84))
    fp(c, 'l', (0, (6.0, -7.4, -10.4), (11, -13, -4), 20), (6, (6.0, -3.2, -14.4), (10.8, -10.6, -5), 10, 'out_expo'), (12.6, (6.2, -3.0, -14.8), (11, -10.4, -5), 10, 'inout_sine'), (15, (5.8, -4.4, -12.4), (10.8, -11.4, -4.6), 30, 'out_expo'), (22.6, (5.8, -4.0, -13.0), (10.8, -11, -4.6), 30, 'inout_sine'), (25, (5.6, -5.4, -11.2), (10.8, -12.2, -4.4), 50, 'out_expo'), (32.6, (5.6, -5.0, -11.8), (10.8, -11.8, -4.4), 50, 'inout_sine'), (35, (5.4, -6.6, -10.2), (10.8, -13, -4), 70, 'out_expo'), (47, (5.4, -6.8, -10.0), (10.8, -13.2, -4), 72, 'inout_sine'), (49.4, (10.0, -4.6, -11.4), (14, -11, -3), 20, 'out_expo'), (58, (10.4, -6.4, -10.8), (14.2, -12.4, -3), 24, 'inout_sine'), off(66))
    c.cam(rot=[[0, 0, 0, 0], [15, -1.0, 0, 0, 'out_expo'], [22, -.2, 0, 0, 'inout_sine'], [25, -1.4, 0, 0, 'out_expo'], [32, -.4, 0, 0, 'inout_sine'], [35, -1.8, 0, 0, 'out_expo'], [47, -1.4, 0, 0], [49.4, 2.8, 0, .6, 'out_expo'], [62, 0, 0, 0, 'inout_sine'], [86, 0, 0, 0]])
    return c


ALL = [kamaitachi, kazenori, kazenori_r, kazenori_l, ougi_hold, ougi_nagi_r, ougi_nagi_l, ougi_ren, ougi_oroshi, ougi_tate,
       kaza_ibuki, kaza_kakage, kaza_tome, kaza_nagori,
       tatsu_yobi, suzu_shizume]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
