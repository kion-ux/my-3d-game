"""影遁だけの動き"""
from ..anim import Clip
from .poses import *
from .clips_move import _s, _v
from .clips_kamae import BASE, END, cast, finish, fp, off

TE = dict(BASE, aimw_r=0, aimw_l=0, reachw_r=1, reachw_l=1)      # 両手とも、手首の行き先で決める


def emaki_musubu():
    """巻き戻ってきた絵巻を胸の前で受け(3)、紐をひと回しして(9)、斜めにきゅっと引き結ぶ(13)。"""
    c = Clip('player/emaki_musubu', 28, 'once', mask='auto', fade=(2, 6))
    P = dict(STAND, foot_r=(3.4, 0, 1.8, -10, 18), foot_l=(-3.2, 0, -1.8, 4, 8))
    c.key(0, P, hips_pos=(0, -1.0, 0), chest=(6, 0, 0), head=(2, 0, 0), reach_r=(6.4, 15.0, -8.6), reach_l=(-6.4, 15.0, -8.6), reachw_r=1, reachw_l=1)
    c.key(3, P, hips_pos=(0, -2.2, .8), chest=(-8, 0, 0), head=(-16, 0, 0), reach_r=(3.0, 15.6, -7.4), reach_l=(-3.0, 15.6, -7.4), reachw_r=1, reachw_l=1, elbow_r=16, elbow_l=16, ease='out_back')
    c.key(6, P, hips_pos=(0, -1.8, .4), chest=(-7, 5, 0), head=(-19, 0, 0), reach_r=(.6, 19.4, -8.2), reach_l=(-3.0, 15.2, -7.4), reachw_r=1, reachw_l=1, elbow_r=30, elbow_l=16, ease='inout_sine')
    c.key(8, P, hips_pos=(0, -1.8, .4), chest=(-9, 6, 0), head=(-21, 2, 0), reach_r=(-.8, 15.6, -10.2), reach_l=(-3.0, 15.0, -7.4), reachw_r=1, reachw_l=1, elbow_r=22, elbow_l=16, ease='linear')
    c.key(10.5, P, hips_pos=(0, -2.2, .4), chest=(-10, -4, 0), head=(-21, 0, 0), reach_r=(1.2, 13.4, -7.2), reach_l=(-1.6, 14.6, -7.6), reachw_r=1, reachw_l=1, elbow_r=12, elbow_l=12, ease='out_sine')
    c.key(13, P, hips_pos=(0, -.9, 0), chest=(8, -10, -3), head=(-6, 4, 2), reach_r=(8.2, 20.6, -6.4), reach_l=(-6.6, 12.4, -7.2), reachw_r=1, reachw_l=1, elbow_r=34, elbow_l=8, ease='out_expo')
    c.key(18, P, hips_pos=(0, -1.1, 0), chest=(6, -8, -2), head=(3, 5, 0), reach_r=(8.0, 20.0, -6.4), reach_l=(-6.4, 12.4, -7.0), reachw_r=1, reachw_l=1, elbow_r=34, elbow_l=8, ease='inout_sine')
    c.key(28, STAND, reach_r=(5, 12, -1), reach_l=(-5, 12, -1), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.view('r', [(0, (7.4, -4.4, -11), (11.6, -11.4, -4), 40), (3, (3.6, -7.6, -11.8), (9.8, -13.2, -4.6), 60, 'out_cubic'), (6, (2.6, -5.2, -12.2), (9.4, -11.4, -5), 60, 'inout_sine'), (8, (.8, -8.2, -12.6), (8.6, -13, -5.4), 60), (10.5, (2.6, -8.8, -11.6), (9.4, -14, -4.6), 60, 'out_sine'),
                 (13, (9.0, -1.0, -11.6), (12.8, -8.6, -4), 40, 'out_expo'), (18, (8.8, -1.6, -11.6), (12.6, -9.2, -4), 40, 'inout_sine'), (27, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, (-7.4, -4.4, -11), (-11.6, -11.4, -4), 40), (3, (-3.6, -7.6, -11.8), (-9.8, -13.2, -4.6), 60, 'out_cubic'), (10.5, (-2.8, -8.4, -11.8), (-9.6, -13.8, -4.6), 60, 'inout_sine'),
                 (13, (-7.6, -8.4, -11.4), (-12.4, -13.6, -4), 40, 'out_expo'), (18, (-7.4, -8.6, -11.4), (-12.2, -13.8, -4), 40, 'inout_sine'), (27, *FP_OFF_L, 'inout_sine')])
    return c


def kage_shizumu():
    """影の水へ沈む。膝が抜け(2)、両腕が水面に浮くように上がり(5)、指先が最後に入る(7)。"""
    c = Clip('player/kage_shizumu', 12, 'hold', mask='full', fade=(1, 3))
    c.key(0, STAND, hips_pos=(0, 0, 0))
    c.key(2, STAND, hips_pos=(0, -2.6, .6), chest=(12, 0, 0), head=(-4, 0, 0), foot_r=(3.0, 0, 1.6, 0, 16), foot_l=(-3.0, 0, -1.6, 0, 8), reach_r=(8.5, 15, -5), reach_l=(-8.5, 15, -5), reachw_r=1, reachw_l=1, ease='out_cubic')
    c.key(5, STAND, hips_pos=(0, -1.2, 0), chest=(-4, 0, 0), head=(-16, 0, 0), foot_r=(2.4, 0, .6, 0, 24), foot_l=(-2.4, 0, .2, 0, 24), reach_r=(10, 24, -2), reach_l=(-10, 24, -2), reachw_r=1, reachw_l=1, ease='inout_sine')
    c.key(8, STAND, hips_pos=(0, -.6, 0), chest=(-6, 0, 0), head=(-26, 0, 0), foot_r=(2.0, 0, .6, 0, 30), foot_l=(-2.0, 0, .2, 0, 30), reach_r=(4.6, 34, -1.5), reach_l=(-5.4, 32, -1.5), reachw_r=1, reachw_l=1, ease='in_sine')
    c.view('r', [(0, *FP_OFF_R), (3, (7.5, -5, -11), (12, -12, -4), 30, 'out_cubic'), (7, (6.5, 6, -11), (10.5, -3, -5), 20, 'in_sine')])
    c.view('l', [(0, *FP_OFF_L), (3, (-7.5, -5, -11), (-12, -12, -4), 30, 'out_cubic'), (7, (-6.5, 6, -11), (-10.5, -3, -5), 20, 'in_sine')])
    return c


def kage_deru():
    """影の水から出る。右手だけが天へ伸び(1)、縁へ掌をついて(4)身を引き上げ(7)、その勢いで横へ薙ぐ(8.5)。"""
    c = Clip('player/kage_deru', 24, 'once', mask='full', fade=(.3, 6))
    low = dict(STAND, foot_r=(2.6, 0, .8, 0, 28), foot_l=(-2.6, 0, .2, 0, 24))
    P = dict(STAND, foot_r=(4.6, 0, -4.2, -8, 0), foot_l=(-4.2, 0, 4.4, 10, 14))
    c.key(0, low, hips_pos=(0, -1, 0), chest=(0, 0, 0), head=(-20, 0, 0), reach_r=(4.4, 30, -2), reach_l=(-4.8, 12, 0), reachw_r=1, reachw_l=1)
    c.key(1.4, low, hips_pos=(0, -.6, 0), chest=(-4, 0, 6), head=(-30, 0, 0), reach_r=(3.6, 37, -3), reach_l=(-4.8, 12, 0), reachw_r=1, reachw_l=1, ease='out_back')
    c.key(3, low, hips_pos=(0, -1.0, 0), chest=(10, 0, 4), head=(-16, 0, 0), reach_r=(6.6, 25, -8.5), reach_l=(-7.0, 25, -7.5), reachw_r=1, reachw_l=1, elbow_r=30, elbow_l=30, ease='in_cubic')
    c.key(6, P, hips_pos=(0, -3.2, -.4), chest=(20, 34, 0), torso=(4, 12, 0), head=(-14, -36, 0), reach_r=(9.4, 11, 4.5), reach_l=(-5.0, 14, -7), reachw_r=1, reachw_l=1, elbow_r=20, elbow_l=20, ease='inout_sine')
    c.key(8.4, P, hips_pos=(0, -3.4, -1.6), chest=(10, -40, 0), torso=(2, -16, 0), head=(-6, 46, 0), reach_r=(-6.4, 17.5, -9.6), reach_l=(-9.0, 13, 3.0), reachw_r=1, reachw_l=1, elbow_r=24, elbow_l=16, ease='out_expo')
    c.key(13, P, hips_pos=(0, -3.2, -1.2), chest=(9, -34, 0), torso=(2, -14, 0), head=(-6, 40, 0), reach_r=(-7.2, 16.5, -8.4), reach_l=(-8.6, 12, 2.6), reachw_r=1, reachw_l=1, elbow_r=24, elbow_l=16, ease='inout_sine')
    c.key(24, STAND, reach_r=(5, 12, -1), reach_l=(-5, 12, -1), reachw_r=0, reachw_l=0, elbow_r=0, elbow_l=0, ease='inout_sine')
    c.view('r', [(0, *FP_OFF_R), (2, (7, 3, -11), (11, -7, -4), 20, 'out_cubic'), (5, (13, -4, -9), (15, -12, -3), 60, 'inout_sine'), (8.4, (-6.5, -2.5, -12), (3, -10.5, -6), 80, 'out_expo'), (13, (-7.5, -3.5, -11.5), (2, -11, -6), 80, 'inout_sine'), (21, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (24, *FP_OFF_L)])
    return c


# ---- 夜の巨人・星呑み。背後の巨人と同じ手つきで（時刻は fx_eiton_plus の時刻表と同じ）

def jutsu_hoshinomi():
    """地の影を両手で掴んで引き起こし(12-40)、星を招いて腕を開き(54)、膝をついて両手ですくう(84-92)。胸へ抱き(120)、開いて天を仰ぎ(146)、投げ落とす(150)。最後は掌の影の下で頭を垂れ(176)、明けた空を見上げる(196)"""
    c = cast('jutsu_hoshinomi', 212, fade=(1, 10))
    wide = dict(foot_r=(4.2, 0, 2.6, 0, 30), foot_l=(-4.2, 0, -2.4, 0, 8))
    kne = dict(foot_r=(3.6, 1.2, 7.4, 46, 20), foot_l=(-3.6, 0, -5.2, 0, 6))
    a = dict(TE, hips=(-14, 0, 0), hips_pos=(0, -5.4, .8), torso=(-16, 0, 0), chest=(-20, 0, 0), look=(-26, 0, 0), reach_r=(6.4, 6.4, -4.4), reach_l=(-6.4, 6.4, -4.4), elbow_r=14, elbow_l=14, **wide)
    c.key(0, a)
    c.key(5, a, hips_pos=(0, -6.6, 1.0), chest=(-24, 0, 0), reach_r=(5.0, 4.2, -5.4), reach_l=(-5.0, 4.2, -5.4), ease='out_cubic')
    c.key(12, a, hips_pos=(0, -6.2, .8), reach_r=(5.2, 6.8, -5.8), reach_l=(-5.2, 6.8, -5.8), ease='inout_sine')
    c.key(26, a, hips=(-4, 0, 0), hips_pos=(0, -3.6, .3), torso=(-4, 0, 0), chest=(-6, 0, 0), look=(4, 0, 0), reach_r=(7.0, 19.0, -10.0), reach_l=(-7.0, 19.0, -10.0), elbow_r=20, elbow_l=20, ease='inout_sine')
    up = dict(TE, hips=(8, 0, 0), hips_pos=(0, -.6, -1.0), torso=(12, 0, 0), chest=(16, 0, 0), look=(30, 0, 0), reach_r=(8.0, 36.0, -2.6), reach_l=(-8.0, 36.0, -2.6), elbow_r=6, elbow_l=6, **wide)
    c.key(40, up, ease='out_cubic')
    c.key(54, up, reach_r=(15.2, 27.6, -1.0), reach_l=(-15.2, 27.6, -1.0), chest=(20, 0, 0), look=(24, 0, 0), elbow_r=0, elbow_l=0, ease='inout_sine')
    c.key(62, up, hips=(2, 0, 0), hips_pos=(0, -1.0, 0), torso=(2, 0, 0), chest=(4, 0, 0), look=(-6, 0, 0), reach_r=(15.4, 30.0, -3.0), reach_l=(-15.4, 30.0, -3.0), elbow_r=0, elbow_l=0, ease='inout_sine')
    k = dict(TE, hips=(-10, 0, 0), hips_pos=(0, -7.8, .6), torso=(-10, 0, 0), chest=(-12, 0, 0), look=(-10, 0, 0), reach_r=(15.0, 17.0, -7.0), reach_l=(-15.0, 17.0, -7.0), elbow_r=4, elbow_l=4, **kne)
    c.key(75, k, ease='inout_sine')
    low = dict(k, hips=(-20, 0, 0), hips_pos=(0, -8.0, .2), torso=(-18, 0, 0), chest=(-20, 0, 0), look=(-4, 0, 0))
    c.key(84, low, reach_r=(10.6, 3.6, -11.0), reach_l=(-10.6, 3.6, -11.0), ease='inout_sine')
    c.key(91, low, reach_r=(4.4, 2.0, -12.4), reach_l=(-4.4, 2.0, -12.4), elbow_r=24, elbow_l=24, ease='in_quad')
    c.key(95, low, reach_r=(3.4, 4.0, -12.0), reach_l=(-3.4, 4.0, -12.0), elbow_r=26, elbow_l=26, ease='out_cubic')
    c.key(103, k, hips_pos=(0, -7.6, .6), hips=(-4, 0, 0), torso=(-2, 0, 0), chest=(-2, 0, 0), look=(4, 0, 0), reach_r=(3.4, 16.4, -11.0), reach_l=(-3.4, 16.4, -11.0), elbow_r=30, elbow_l=30, ease='inout_sine')
    hug = dict(k, hips=(0, 0, 0), hips_pos=(0, -7.4, .6), torso=(4, 0, 0), chest=(4, 0, 0), look=(-14, 0, 0), reach_r=(3.4, 16.8, -7.6), reach_l=(-3.4, 16.8, -7.6), elbow_r=34, elbow_l=34)
    c.key(112, hug, ease='inout_sine')
    c.key(120, hug, reach_r=(1.4, 16.4, -5.6), reach_l=(-1.4, 16.8, -5.2), look=(-18, 0, 0), chest=(-4, 0, 0), ease='inout_sine')
    sky = dict(k, hips=(6, 0, 0), hips_pos=(0, -7.0, -.2), torso=(10, 0, 0), chest=(16, 0, 0), look=(26, 0, 0), reach_r=(14.0, 17.4, -1.6), reach_l=(-14.0, 17.4, -1.6), elbow_r=2, elbow_l=2)
    c.key(132, sky, ease='inout_sine')
    c.key(146, sky, reach_r=(13.4, 26.4, .4), reach_l=(-13.4, 26.4, .4), chest=(20, 0, 0), look=(32, 0, 0), ease='inout_sine')
    dn = dict(k, hips=(-14, 0, 0), hips_pos=(0, -7.9, -.4), torso=(-14, 0, 0), chest=(-18, 0, 0), look=(6, 0, 0), reach_r=(11.4, 8.4, -10.0), reach_l=(-11.4, 8.4, -10.0), elbow_r=4, elbow_l=4)
    c.key(150, dn, ease='in_cubic')
    c.hold(150, 164, dict(chest=(3, 0, 0), hips_pos=(0, .4, .1)))
    bow = dict(TE, hips=(-4, 0, 0), hips_pos=(0, -2.0, .2), torso=(-6, 0, 0), chest=(-8, 0, 0), look=(-26, 0, 0), reach_r=(5.6, 11.6, -2.4), reach_l=(-5.6, 11.6, -2.4), elbow_r=8, elbow_l=8, foot_r=(3.4, 0, 2.8, 0, 26), foot_l=(-3.2, 0, -2.6, 0, 8))
    c.key(178, bow, ease='inout_sine')
    c.key(186, bow, hips_pos=(0, -1.8, .2), ease='inout_sine')
    c.key(198, bow, hips=(3, 0, 0), hips_pos=(0, -.8, -.2), torso=(4, 0, 0), chest=(8, 0, 0), look=(24, 0, 0), reach_r=(6.2, 11.4, -1.4), reach_l=(-6.2, 11.4, -1.4), ease='inout_sine')
    c.key(212, END, foot_r=(2.6, 0, 2.6, 0, 26), foot_l=(-2.4, 0, -3.0, 0, 6), ease='inout_sine')
    c.tremble(.5, 14, 36, bones=('arm_r', 'arm_l', 'chest'))
    c.tremble(.4, 96, 111, bones=('arm_r', 'arm_l'))
    finish(c, 0, aim_r=.1, forearm_r=.2)
    R = ((0, (6.0, -12.6, -10.0), (11, -16, -3.4), 30), (5, (5.0, -13.6, -10.4), (10.6, -16.6, -3.6), 30, 'out_cubic'), (12, (5.4, -12.4, -11.0), (11, -15.8, -4), 30, 'inout_sine'), (26, (7.4, -7.4, -12.6), (12.4, -13.4, -5), 26, 'inout_sine'), (40, (12.2, -3.4, -11.4), (15.4, -11.6, -4.6), 20, 'out_cubic'),
         (54, (14.8, -5.6, -10.6), (17.0, -13, -3.6), 10, 'inout_sine'), (62, (14.8, -5.0, -10.8), (17, -12.6, -3.8), 10, 'inout_sine'), (75, (13.0, -6.4, -11.2), (15.4, -13, -4), 20, 'inout_sine'), (84, (10.2, -10.4, -13.0), (13.8, -15.2, -4.8), 60, 'inout_sine'), (91, (4.0, -10.8, -14.0), (10.4, -15.4, -5.4), 84, 'in_quad'),
         (95, (3.4, -9.6, -13.8), (10, -15, -5.4), 88, 'out_cubic'), (103, (4.4, -7.8, -13.0), (10.8, -14.6, -5), 90, 'inout_sine'), (112, (4.4, -8.8, -12.0), (10.8, -15.2, -4.6), 90, 'inout_sine'), (120, (3.6, -10.4, -11.2), (10.6, -16, -4.2), 80, 'inout_sine'), (132, (14.6, -8.0, -10.8), (17, -14.4, -3.6), 20, 'inout_sine'),
         (146, (14.8, -5.4, -10.6), (17, -12.8, -3.6), 10, 'inout_sine'), (150, (9.6, -9.4, -13.0), (13.6, -14.8, -4.8), 40, 'in_cubic'), (164, (9.8, -10.0, -12.6), (13.6, -15.2, -4.6), 40, 'inout_sine'), off(178))
    fp(c, 'r', *R)
    fp(c, 'l', *R)
    c.cam(rot=[[0, -1.6, 0, 0], [12, -2.0, 0, 0, 'inout_sine'], [40, 2.6, 0, 0, 'inout_sine'], [62, 0, 0, 0, 'inout_sine'], [84, -2.4, 0, 0, 'inout_sine'], [95, -2.8, 0, .8, 'out_cubic'], [112, 0, 0, 0, 'inout_sine'], [146, 2.8, 0, 0, 'inout_sine'], [150, -3.4, 0, 0, 'in_cubic'], [170, 0, 0, 0, 'inout_sine'], [212, 0, 0, 0]])
    return c


# ---- 百目。顔の前で組んだ腕の間から見て、払い開く。最後は掌で自分の目を閉じる

def jutsu_hyakume():
    """両腕を顔の前で組んで隠し(4)、わずかに割って覗き(12)、一つ、二つ、と間を置いて、左右へ払い開く(28)。開いた両手を敵へ向けたまま見据える(62)"""
    c = cast('jutsu_hyakume', 78, fade=(1, 8))
    st = dict(foot_r=(3.8, 0, 3.2, 0, 32), foot_l=(-3.6, 0, -3.0, 0, 6))
    a = dict(TE, hips=(-6, 0, 0), hips_pos=(0, -3.0, .4), torso=(-8, 0, 0), chest=(-10, 0, 0), look=(-10, 0, 0), reach_r=(-2.6, 29.4, -6.8), reach_l=(2.6, 27.0, -7.8), elbow_r=10, elbow_l=10, **st)
    c.key(0, a, reach_r=(2.0, 18.0, -7.4), reach_l=(-2.0, 17.0, -7.4), chest=(-2, 0, 0), look=(0, 0, 0))
    c.key(4, a, ease='out_cubic')
    c.key(10, a, hips_pos=(0, -3.3, .5), ease='inout_sine')
    c.key(12.5, a, reach_r=(-.2, 31.0, -7.0), reach_l=(1.6, 24.6, -8.0), look=(-4, 0, 0), chest=(-6, 0, 0), ease='out_expo')
    c.key(18, a, reach_r=(.2, 31.2, -7.0), reach_l=(1.2, 24.2, -8.0), look=(-4, 0, 0), chest=(-6, 0, 0), ease='inout_sine')
    c.key(20, a, reach_r=(2.0, 32.0, -7.2), reach_l=(-.8, 22.4, -8.4), look=(0, 0, 0), chest=(-3, 0, 0), hips_pos=(0, -2.8, .3), ease='out_expo')
    c.key(26, a, reach_r=(-1.0, 29.4, -6.4), reach_l=(1.0, 25.4, -7.2), look=(-6, 0, 0), chest=(-12, 0, 0), hips_pos=(0, -4.2, .7), ease='inout_sine')
    o = dict(TE, hips=(4, 0, 0), hips_pos=(0, -2.6, -.8), torso=(6, 0, 0), chest=(12, 0, 0), look=(2, 0, 0), reach_r=(13.2, 21.4, -8.0), reach_l=(-13.2, 21.4, -8.0), elbow_r=2, elbow_l=2, **st)
    c.key(28.6, o, ease='out_expo')
    c.hold(28.6, 40, dict(chest=(-2, 0, 0), hips_pos=(0, -.4, .1), reach_r=(.3, -.6, .3), reach_l=(-.3, -.6, .3)))
    g = dict(o, hips=(0, -10, 0), chest=(2, -12, 0), torso=(2, -6, 0), reach_r=(5.4, 22.0, -13.6), reach_l=(-10.0, 13.6, -4.0), elbow_r=4, elbow_l=14)
    c.key(50, g, ease='inout_sine')
    c.key(62, g, hips_pos=(0, -2.9, -.7), ease='inout_sine')
    c.key(78, END, foot_r=(2.6, 0, 2.6, 0, 26), foot_l=(-2.4, 0, -3.0, 0, 6), ease='inout_sine')
    finish(c, 0, aim_r=.1, forearm_r=.2)
    fp(c, 'r', (0, (4.0, -7.0, -12.0), (10, -13, -5), 40), (4, (-1.6, -4.6, -11.0), (8.6, -11.6, -4), 70, 'out_cubic'), (12.5, (2.4, -4.4, -11.6), (10, -11.8, -4.4), 64, 'out_expo'), (18, (2.6, -4.4, -11.6), (10, -11.8, -4.4), 64), (20, (4.6, -4.0, -12.0), (11, -11.6, -4.6), 56, 'out_expo'), (26, (1.0, -5.0, -10.8), (9.4, -12, -4), 70, 'inout_sine'),
       (28.6, (12.4, -4.6, -11.4), (15.6, -12.4, -4.2), 16, 'out_expo'), (40, (12.0, -5.2, -11.4), (15.4, -12.8, -4.2), 16, 'inout_sine'), (50, (6.4, -6.0, -13.8), (11.4, -12.8, -5), 14, 'inout_sine'), (62, (6.4, -6.2, -13.8), (11.4, -13, -5), 14, 'inout_sine'), off(75))
    fp(c, 'l', (0, (4.0, -8.0, -12.0), (10, -13.6, -5), 40), (4, (-1.2, -7.4, -11.6), (8.6, -13, -4.2), 70, 'out_cubic'), (12.5, (2.2, -9.0, -12.0), (10, -14, -4.6), 64, 'out_expo'), (20, (4.4, -9.6, -12.4), (11, -14.4, -4.8), 56, 'out_expo'), (26, (1.2, -8.4, -11.2), (9.4, -13.6, -4.2), 70, 'inout_sine'),
       (28.6, (12.4, -5.6, -11.4), (15.6, -13, -4.2), 16, 'out_expo'), (40, (12.0, -6.4, -11.4), (15.4, -13.4, -4.2), 16, 'inout_sine'), off(52))
    c.cam(rot=[[0, 0, 0, 0], [12.5, -.8, 0, 0, 'out_expo'], [26, -1.6, 0, 0, 'inout_sine'], [28.6, 2.4, 0, 0, 'out_expo'], [44, 0, 0, 0, 'inout_sine'], [78, 0, 0, 0]])
    return c


def hyakume_tojiru():
    """右手を額の前へ上げ(5)、掌の影で自分の目をなで下ろして閉じる(11)。うつむいたまま動かず、瞬きの一拍で顔を上げる(40)"""
    c = cast('hyakume_tojiru', 58, fade=(2, 8))
    st = dict(foot_r=(3.4, 0, 2.8, 0, 28), foot_l=(-3.2, 0, -2.6, 0, 6))
    a = dict(TE, hips=(0, 6, 0), hips_pos=(0, -1.6, 0), torso=(0, 4, 0), chest=(2, 6, 0), look=(4, 0, 0), reach_r=(1.8, 31.0, -8.0), reach_l=(-6.4, 11.6, -1.0), elbow_r=30, elbow_l=10, **st)
    c.key(0, a, reach_r=(5.0, 18.0, -8.0))
    c.key(5, a, ease='out_cubic')
    c.key(11, a, reach_r=(1.4, 23.0, -7.6), look=(-14, 0, 0), chest=(-4, 4, 0), hips_pos=(0, -2.2, .2), ease='inout_sine')
    c.key(18, a, reach_r=(1.6, 17.0, -7.0), look=(-18, 0, 0), chest=(-6, 4, 0), hips_pos=(0, -2.4, .2), ease='inout_sine')
    c.key(37, a, reach_r=(1.6, 16.8, -7.0), look=(-18, 0, 0), chest=(-6, 4, 0), hips_pos=(0, -2.6, .2), ease='inout_sine')
    c.key(40, a, reach_r=(7.4, 15.4, -8.6), look=(4, 0, 0), chest=(4, -6, 0), hips_pos=(0, -2.0, -.3), ease='out_expo')
    c.key(48, a, reach_r=(7.0, 15.0, -8.0), look=(2, 0, 0), chest=(3, -5, 0), hips_pos=(0, -1.8, -.2), ease='inout_sine')
    c.key(58, END, foot_r=(2.6, 0, 2.6, 0, 26), foot_l=(-2.4, 0, -3.0, 0, 6), ease='inout_sine')
    finish(c, 0, aim_r=.1, forearm_r=.2)
    fp(c, 'r', (0, (6.0, -8.0, -12.0), (11, -14, -4.6), 40), (5, (.6, 2.4, -10.6), (9.4, -8, -4), 80, 'out_cubic'), (11, (.2, -5.0, -10.4), (9.2, -12.4, -4), 84, 'inout_sine'), (16, (.6, -11.6, -10.6), (9.6, -16, -4), 80, 'inout_sine'), off(24))
    c.view('l', [(0, *FP_OFF_L), (58, *FP_OFF_L)])
    return c


ALL = [emaki_musubu, kage_shizumu, kage_deru, jutsu_hoshinomi, jutsu_hyakume, hyakume_tojiru]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
