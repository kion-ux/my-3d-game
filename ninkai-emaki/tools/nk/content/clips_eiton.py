"""影遁だけの動き"""
from ..anim import Clip
from .poses import *
from .clips_move import _s, _v
from ..ken import A, B, FEET, FREE_L, KNEES, Ken, lift, norm, st
from .clips_ken import SAYA_S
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


# ---- 障子影。二つの戸を引く手つき → 影の中の三太刀 → 背を向けたままの納刀

def jutsu_shoujikage():
    """手で戸を引いて閉め(2-5, 8-11)、沈む(16)。中段に構え(22)、袈裟(30)、返す逆袈裟(39)、跳んで唐竹(52)。残心(66)から血振り(71)、背のまま納めて鍔を鳴らす(80)"""
    c = Ken('jutsu_shoujikage', 98, fade=(2, 7))
    H = lambda h, d, eh, ed, el: (A(*h), norm(A(*d)), A(*eh), norm(A(*ed)), A(*el))
    hik_r = H((9.6, 18.0, -5.0), (.55, .20, -.80), (12.5, -5.0, -12.5), (.55, .30, -.78), (17, -15, -3))
    hik_l = H((-5.4, 18.4, -9.4), (-.62, .15, -.77), (-6.6, -4.6, -14.0), (-.62, .25, -.74), (8, -15, -3))
    shizumi = H((2.0, 12.0, -9.0), (.1, -.5, -.86), (4.0, -13, -12), (.1, .2, -.95), (12, -20, -3))
    furi = H((9.6, 13.4, 1.6), (.82, -.34, .46), (12.8, -8.0, -11.4), (.88, .10, -.46), (18, -18, -3))
    nou0 = H((-2.6, 15.2, -8.6), (-.20, -.10, .97), (-4.4, -8.4, -14.2), (-.66, .10, .74), (6, -18, -5))
    c.blade = [(0, hik_r, 'linear'), (2, hik_r, 'out_sine'), (5.2, hik_l, 'in_quad'), (7.6, hik_l, 'linear'), (10.8, hik_r, 'in_quad'), (13, hik_r, 'linear'), (16, shizumi, 'inout_sine'), (19, shizumi, 'linear'),
               (22, st('C'), 'out_cubic'), (25, st('C'), 'linear'), (28.2, st('RU'), 'out_sine'), (30, st('C'), 'in_quad'), (31.6, st('LD'), 'out_cubic'), (35, st('LD'), 'linear'), (37.4, st('L'), 'inout_sine'), (39, st('C'), 'in_quad'), (40.6, st('RU'), 'out_cubic'),
               (43, st('RUb'), 'inout_sine'), (47, st('UP'), 'inout_sine'), (50.2, st('UP'), 'linear'), (52, st('CU'), 'in_quad'), (53.4, st('DN'), 'out_cubic'), (61, st('DN'), 'linear'), (65, furi, 'inout_sine'), (69, furi, 'linear'),
               (70.4, st('R'), 'inout_sine'), (72, furi, 'in_quad'), (74, furi, 'linear'), (77, nou0, 'inout_sine'), (80, st(SAYA_S), 'inout_sine'), (86, st(SAYA_S), 'linear'), (98, hik_r, 'inout_sine')]
    # 自分の目には、障子の中にいる間の腕は映らない（影が代わりに斬る）
    soto = H((2.0, 12.0, -9.0), (.1, -.5, -.86), (13, -28, -6), (.4, .3, -.86), (18, -32, -1))
    c.look3 = [k for k in c.blade if k[0] <= 13] + [(17, soto, 'in_quad'), (63, soto, 'linear')] + [k for k in c.blade if k[0] >= 69]
    for t, b, e in ((0, B(-34, 2, 0, 1.6), 'smooth'), (2, B(-40, 2, 0, 1.8), 'smooth'), (5.2, B(34, -6, 2, 2.6, .8), 'in_quad'), (7.6, B(36, -6, 2, 2.6, .8), 'smooth'), (10.8, B(-36, -4, -2, 2.8, .8), 'in_quad'), (13, B(-30, -6, 0, 3.0, .6), 'smooth'), (16, B(0, -34, 0, 6.6, 1.0), 'smooth'), (19, B(0, -34, 0, 6.6, 1.0), 'linear'),
                    (22, B(-14, -4, 0, 2.8, .4), 'out_cubic'), (25.5, B(-20, 0, 0, 3.2, 0), 'smooth'), (27.6, B(-58, 8, -8, 3.8, -1.6), 'out_sine'), (29.7, B(18, -16, 4, 5.6, 3.6), 'in_quad'), (31.3, B(70, -26, 8, 6.2, 4.0), 'out_cubic'), (35, B(66, -24, 8, 6.0, 3.6), 'smooth'),
                    (37, B(80, -28, 10, 6.8, 2.0), 'smooth'), (38.7, B(10, -10, 2, 4.6, 3.6), 'in_quad'), (40.3, B(-56, 6, -10, 3.4, 3.8), 'out_cubic'), (43.6, B(-30, -14, -4, 6.6, 1.0), 'smooth'), (47, B(-10, 20, 0, 1.0, .4), 'out_sine'), (50, B(-6, 26, 0, 1.0, .4), 'smooth'), (51.8, B(4, -20, 0, 5.8, 3.0), 'in_quad'), (53.2, B(8, -36, 0, 8.4, 3.4), 'out_cubic'), (61, B(8, -34, 0, 8.2, 3.2), 'smooth'),
                    (65, B(-40, -10, 0, 5.4, 1.0), 'smooth'), (69, B(-42, -8, 0, 5.0, 1.0), 'smooth'), (70.4, B(-54, -4, 0, 4.8, .6), 'smooth'), (72, B(-26, -8, 0, 4.6, 1.0), 'in_quad'), (77, B(18, -14, 0, 3.6, .6), 'smooth'), (80, B(22, -16, 0, 3.2, .4), 'smooth'), (86, B(18, -10, 0, 2.6, .2), 'smooth'), (98, B(0, 0, 0, 1.2, 0), 'smooth')):
        c.set(t, e, **b)
    for t, f in ((0, 'W'), (13, 'W'), (16, 'R'), (25, 'R'), (29.4, 'R3'), (35, 'R3'), (38.6, 'L2'), (43, 'L2'), (51.6, 'R3'), (61, 'R3'), (65, 'WR'), (74, 'WR'), (80, 'R'), (98, 'R')):
        c.set(t, 'inout_sine', **FEET[f])
    c.set(0, **KNEES)
    lift(c)
    for t, v in ((0, (0, 0, 0)), (13, (-4, 0, 0)), (16, (-20, 0, 0)), (20, (-10, 0, 0)), (23, (-2, 0, 0)), (62, (-2, 0, 0)), (66, (-8, 0, 0)), (80, (-22, 0, 0)), (88, (-16, 0, 0)), (98, (0, 0, 0))):
        c.set(t, 'inout_sine', look=v)
    for t, o in ((0, 0), (19, 0), (21, 1), (61, 1), (64, 0), (98, 0)):
        c.set(t, 'inout_sine', off=(o,))
    c.set(0, **{k: v for k, v in FREE_L.items()})
    c.osc = None
    c.dense = (28, 54)
    c.cam(rot=[[0, 0, 0, 0], [5.2, 0, 1.6, 0, 'in_quad'], [10.8, 0, -1.6, 0, 'in_quad'], [16, 0, 0, 0, 'inout_sine'], [28, .8, .8, -1, 'inout_sine'], [30.4, -1.6, -2.2, 1.6, 'out_expo'], [36, 0, 0, 0, 'inout_sine'], [39.4, 1.4, 2.0, -1.6, 'out_expo'], [46, 1.6, 0, 0, 'inout_sine'], [52.6, -3.0, 0, 0, 'out_expo'], [60, 0, 0, 0, 'inout_sine'], [98, 0, 0, 0]])
    return c.wire([(0, (-9.4, -8.6, -11.6), (-13, -15, -4), 40), (12, (-9.4, -8.6, -11.6), (-13, -15, -4), 40), (16, *FP_OFF_L), (98, *FP_OFF_L)])


# ---- 影切り鋏。両腕そのものが鋏になる → 紙を受けて三度折り、懐へ

def jutsu_kagekiri():
    """両腕を大きく開き(3)、さらに引き絞って(7)、一息に交差させて断つ(9)。舞い戻る紙を両手で受け(27)、下から(30)、左から(34)、押さえて(37)折り、懐へ差し入れて軽く叩く(40-44)"""
    c = cast('jutsu_kagekiri', 54, fade=(1, 8))
    st = dict(foot_r=(3.8, 0, 4.0, 0, 34), foot_l=(-3.4, 0, -3.6, 0, 4))
    a = dict(TE, hips=(2, -6, 0), hips_pos=(0, -2.4, .8), torso=(4, -2, 0), chest=(8, -2, 0), look=(-4, 0, 0), reach_r=(14.0, 21.4, -8.6), reach_l=(-14.0, 21.4, -8.6), elbow_r=4, elbow_l=4, **st)
    c.key(0, a, reach_r=(5.0, 17.0, -9.6), reach_l=(-5.0, 17.0, -9.6), chest=(-4, 0, 0), hips_pos=(0, -2.0, 0))
    c.key(3, a, ease='out_expo')
    c.key(7.4, a, hips_pos=(0, -3.4, 1.8), chest=(14, -4, 0), torso=(6, -2, 0), reach_r=(16.4, 23.0, -4.4), reach_l=(-16.4, 23.0, -4.4), look=(-8, 0, 0), ease='inout_sine')
    k = dict(a, hips=(-8, 6, 0), hips_pos=(0, -4.2, -2.6), torso=(-8, 2, 0), chest=(-16, 4, 0), look=(6, 0, 0), reach_r=(-3.4, 19.4, -13.4), reach_l=(3.4, 16.8, -13.0), elbow_r=14, elbow_l=14, foot_l=(-3.4, 0, -6.4, 0, 2), foot_r=(3.8, 0, 5.4, -20, 32))
    c.key(9, k, ease='in_quad')
    c.hold(9, 13, dict(chest=(-3, 0, 0), reach_r=(-.8, -.6, .4), reach_l=(.8, -.6, .4)))
    u = dict(TE, hips=(0, 0, 0), hips_pos=(0, -1.6, 0), torso=(2, 0, 0), chest=(5, 0, 0), look=(12, 0, 0), reach_r=(5.0, 17.4, -11.0), reach_l=(-5.0, 17.4, -11.0), elbow_r=20, elbow_l=20, **st)
    c.key(20, u, ease='inout_sine')
    c.key(24.5, u, reach_r=(5.0, 19.6, -11.6), reach_l=(-5.0, 19.6, -11.6), look=(8, 0, 0), ease='inout_sine')
    w = dict(u, chest=(-4, 0, 0), look=(-14, 0, 0), reach_r=(4.4, 16.0, -9.6), reach_l=(-4.4, 16.0, -9.6))
    c.key(27, w, ease='inout_sine')
    c.key(28, w, reach_r=(3.0, 12.4, -9.6), ease='inout_sine')
    c.key(30.4, w, reach_r=(2.6, 18.8, -9.8), chest=(-3, -3, 0), ease='inout_cubic')
    c.key(32, w, reach_r=(3.4, 16.6, -9.6), reach_l=(-4.6, 16.4, -9.4), ease='inout_sine')
    c.key(34.4, w, reach_r=(3.0, 16.0, -9.6), reach_l=(1.6, 17.0, -10.2), chest=(-4, 5, 0), ease='inout_cubic')
    c.key(36, w, reach_r=(2.6, 14.6, -9.2), reach_l=(-1.8, 16.6, -9.2), ease='inout_sine')
    c.key(37.6, w, reach_r=(.8, 16.8, -8.8), reach_l=(-.8, 16.4, -8.8), ease='out_cubic')
    f = dict(w, chest=(-2, -6, 0), look=(-10, 0, 0), reach_r=(-2.2, 19.6, -5.2), reach_l=(-6.0, 12.4, -4.0), elbow_r=26, elbow_l=12)
    c.key(40.4, f, ease='inout_sine')
    c.key(42, f, reach_r=(-1.6, 19.4, -7.2), chest=(0, -4, 0), look=(0, 0, 0), ease='inout_sine')
    c.key(43.2, f, reach_r=(-2.2, 19.6, -5.4), chest=(-3, -5, 0), look=(2, 0, 0), ease='in_quad')
    c.key(54, END, foot_r=(2.6, 0, 2.6, 0, 26), foot_l=(-2.4, 0, -3.0, 0, 6), ease='inout_sine')
    finish(c, 0, aim_r=.1, forearm_r=.2)
    fp(c, 'r', (0, (5.4, -7.4, -12.0), (11, -13, -5), 30), (3, (13.4, -4.4, -11.6), (16, -12, -4), 10, 'out_expo'), (7.4, (15.4, -3.2, -9.4), (17, -11.6, -2.6), 8, 'inout_sine'), (9, (-1.6, -5.8, -14.6), (10, -12.6, -5), 50, 'in_quad'), (13, (-1.0, -6.4, -14.2), (10.2, -13, -5), 50),
       (20, (6.0, -8.4, -13.0), (11.4, -14.4, -5), 24, 'inout_sine'), (27, (5.0, -8.6, -12.4), (11, -14.6, -5), 28, 'inout_sine'), (28, (4.0, -10.6, -12.2), (10.6, -15.4, -5), 30, 'inout_sine'), (30.4, (3.2, -6.8, -12.6), (10.4, -13.6, -5), 34, 'inout_cubic'), (32, (4.4, -8.4, -12.2), (10.8, -14.6, -5), 30, 'inout_sine'),
       (36, (3.6, -10.0, -12.0), (10.6, -15.2, -5), 32, 'inout_sine'), (37.6, (1.6, -8.4, -11.6), (9.8, -14.4, -4.6), 40, 'out_cubic'), (40.4, (.8, -11.4, -8.6), (9.4, -16, -3), 52, 'inout_sine'), off(47))
    fp(c, 'l', (0, (5.4, -8.4, -12.0), (11, -13.8, -5), 30), (3, (13.4, -5.0, -11.6), (16, -12.6, -4), 10, 'out_expo'), (7.4, (15.4, -3.8, -9.4), (17, -12, -2.6), 8, 'inout_sine'), (9, (-1.6, -8.4, -14.0), (10, -14, -5), 50, 'in_quad'), (13, (-1.0, -9.0, -13.6), (10.2, -14.4, -5), 50),
       (20, (6.0, -8.8, -13.0), (11.4, -14.8, -5), 24, 'inout_sine'), (32, (5.0, -8.6, -12.2), (11, -14.6, -5), 28, 'inout_sine'), (34.4, (1.0, -8.0, -12.6), (9.8, -14.4, -5), 40, 'inout_cubic'), (36, (3.0, -8.8, -12.0), (10.4, -14.8, -5), 32, 'inout_sine'), (37.6, (1.6, -8.8, -11.6), (9.8, -14.8, -4.6), 40, 'out_cubic'), off(43))
    c.cam(rot=[[0, 0, 0, 0], [7.4, 1.2, 0, 0, 'inout_sine'], [9, -1.8, 0, 0, 'in_quad'], [16, 0, 0, 0, 'inout_sine'], [54, 0, 0, 0]])
    return c


def jutsu_kagekiri_kaeshi():
    """懐から紙を抜き(1)、両手でばさりと広げ(4)、頭の上から敷布のように投げる(7)。影と同じに右を引き絞り(16-19)、真っすぐ打つ(21)。影が打つ"""
    c = cast('jutsu_kagekiri_kaeshi', 38, fade=(1, 8))
    st = dict(foot_r=(3.8, 0, 3.6, 0, 32), foot_l=(-3.4, 0, -3.6, 0, 4))
    a = dict(TE, hips=(0, 0, 0), hips_pos=(0, -1.8, .4), torso=(2, 0, 0), chest=(4, 0, 0), look=(0, 0, 0), reach_r=(8.6, 20.6, -11.2), reach_l=(-8.6, 20.6, -11.2), elbow_r=10, elbow_l=10, **st)
    c.key(0, a, reach_r=(-1.8, 19.4, -5.6), reach_l=(1.0, 17.0, -6.6), chest=(-6, -6, 0), look=(-8, 0, 0))
    c.key(1.4, a, reach_r=(1.4, 18.0, -8.8), reach_l=(-1.4, 18.0, -8.8), chest=(-4, 0, 0), ease='inout_sine')
    c.key(4, a, ease='out_expo')
    c.key(5.8, a, reach_r=(7.6, 29.0, -4.8), reach_l=(-7.6, 29.0, -4.8), chest=(16, 0, 0), torso=(6, 0, 0), hips_pos=(0, -1.0, 1.4), look=(4, 0, 0), ease='inout_sine')
    c.key(7.6, a, reach_r=(6.4, 15.4, -13.6), reach_l=(-6.4, 15.4, -13.6), chest=(-16, 0, 0), torso=(-8, 0, 0), hips=(-6, 0, 0), hips_pos=(0, -3.6, -1.8), look=(8, 0, 0), ease='in_quad')
    c.key(10.5, a, reach_r=(6.6, 14.6, -13.0), reach_l=(-6.4, 14.8, -13.0), chest=(-12, 0, 0), torso=(-6, 0, 0), hips_pos=(0, -3.4, -1.4), look=(4, 0, 0), ease='inout_sine')
    k = dict(a, hips=(0, -26, 0), hips_pos=(0, -3.2, 1.6), torso=(0, -14, 0), chest=(2, -22, 0), look=(0, 0, 0), reach_r=(10.6, 18.6, 4.2), reach_l=(-3.4, 20.4, -12.4), elbow_r=10, elbow_l=10, foot_r=(4.2, 0, 5.4, 0, 46))
    c.key(16, k, ease='inout_sine')
    c.key(19.4, k, hips_pos=(0, -3.8, 2.2), chest=(3, -26, 0), reach_r=(11.0, 18.8, 5.4), ease='inout_sine')
    n = dict(a, hips=(-6, 24, 0), hips_pos=(0, -3.4, -3.0), torso=(-4, 12, 0), chest=(-8, 20, 0), look=(4, 0, 0), reach_r=(1.0, 21.6, -16.0), reach_l=(-7.6, 14.8, 2.4), elbow_r=2, elbow_l=24, foot_l=(-3.4, 0, -6.8, 0, 2), foot_r=(3.6, 0, 6.2, -26, 20))
    c.key(21, n, ease='in_quad')
    c.hold(21, 27, dict(chest=(0, 3, 0), hips_pos=(0, .2, .4), reach_r=(0, -.4, .4)))
    c.key(38, END, foot_r=(2.6, 0, 2.6, 0, 26), foot_l=(-2.4, 0, -3.0, 0, 6), ease='inout_sine')
    finish(c, 0, aim_r=.1, forearm_r=.2)
    fp(c, 'r', (0, (.8, -11.0, -9.0), (9.4, -16, -3), 50), (1.4, (2.2, -8.4, -11.6), (10, -14.4, -4.6), 40, 'inout_sine'), (4, (8.6, -6.4, -13.6), (12.6, -13.4, -5), 20, 'out_expo'), (5.8, (8.0, -1.0, -11.0), (13, -9.8, -3.6), 20, 'inout_sine'), (7.6, (6.4, -8.4, -15.0), (11.6, -14.2, -6), 24, 'in_quad'), (10.5, (6.6, -9.0, -14.4), (11.6, -14.8, -6), 24, 'inout_sine'),
       (16, (11.6, -7.6, -8.4), (14.4, -13.4, .6), 10, 'inout_sine'), (19.4, (12.2, -7.8, -7.0), (14.8, -13.6, 1.8), 10, 'inout_sine'), (21, (2.6, -5.4, -17.4), (8.6, -11.8, -8), 4, 'in_quad'), (27, (3.0, -6.0, -16.6), (9, -12.4, -7.4), 4, 'inout_sine'), off(35))
    fp(c, 'l', (0, (1.6, -11.4, -9.4), (9.8, -16, -3.4), 50), (1.4, (2.2, -9.0, -11.6), (10, -14.8, -4.6), 40, 'inout_sine'), (4, (8.6, -7.0, -13.6), (12.6, -14, -5), 20, 'out_expo'), (5.8, (8.0, -1.6, -11.0), (13, -10.4, -3.6), 20, 'inout_sine'), (7.6, (6.4, -8.8, -15.0), (11.6, -14.6, -6), 24, 'in_quad'), (10.5, (6.6, -9.4, -14.4), (11.6, -15.2, -6), 24, 'inout_sine'),
       (16, (5.6, -8.4, -14.6), (11, -14.6, -6), 20, 'inout_sine'), (19.4, (5.6, -8.4, -14.6), (11, -14.6, -6), 20, 'inout_sine'), off(22, 'in_quad'))
    c.cam(rot=[[0, 0, 0, 0], [5.8, 1.8, 0, 0, 'inout_sine'], [7.6, -1.8, 0, 0, 'in_quad'], [14, 0, 0, 0, 'inout_sine'], [19.4, .6, 1.4, -1, 'inout_sine'], [21, -.8, -2.0, 1.2, 'in_quad'], [30, 0, 0, 0, 'inout_sine'], [38, 0, 0, 0]])
    return c


# ---- 影時計。柱になる → 三つ刻む → 鐘で腕が針になり、振り下ろす

def jutsu_kagedokei():
    """踵を揃えて真っすぐに立ち(3)、カチ(8)、カチ(13)、カチ(17)と体の芯だけが沈んで戻る。回るほどに腕が浮き(28)、鐘で右腕が天を指し(31)、針と一緒に斬り下ろす(35)"""
    c = cast('jutsu_kagedokei', 54, fade=(1, 9))
    st = dict(foot_r=(2.0, 0, .2, 0, 8), foot_l=(-2.0, 0, .2, 0, -8))
    a = dict(TE, hips=(0, 0, 0), hips_pos=(0, .1, 0), torso=(1, 0, 0), chest=(5, 0, 0), look=(5, 0, 0), reach_r=(6.2, 11.0, .2), reach_l=(-6.2, 11.0, .2), elbow_r=0, elbow_l=0, **st)
    c.key(0, a, reach_r=(4.6, 16.0, -9.0), reach_l=(-4.6, 16.0, -9.0), chest=(-4, 0, 0), hips_pos=(0, -1.6, 0), foot_r=(2.8, 0, 1.4, 0, 14), foot_l=(-2.6, 0, -1.4, 0, -4))
    c.key(3, a, ease='out_expo')
    muki = (0, 13, -11, 13)
    for i, t in enumerate((8, 13, 17)):
        c.key(t - 1, a, look=(5, muki[i], 0), ease='linear')
        c.key(t, a, look=(2, muki[i + 1], 0), hips_pos=(0, -1.1, 0), chest=(2, 0, 0), reach_r=(6.6, 10.2, .2), reach_l=(-6.6, 10.2, .2), ease='out_expo')
        if i < 2:
            c.key(t + 2.4, a, look=(5, muki[i + 1], 0), ease='out_back')
    u = dict(a, chest=(9, 0, 0), look=(12, 0, 0), hips_pos=(0, .3, 0), reach_r=(13.4, 14.8, .8), reach_l=(-13.4, 14.8, .8), elbow_r=2, elbow_l=2)
    c.key(27, u, ease='in_quad')
    c.key(28.4, u, chest=(2, 0, 0), look=(-4, 0, 0), hips_pos=(0, -1.8, 0), reach_r=(8.6, 12.0, -3.0), reach_l=(-8.0, 12.0, -3.0), ease='out_cubic')
    v = dict(a, chest=(12, -8, 0), torso=(5, -4, 0), look=(4, 0, 0), hips_pos=(0, .2, .8), reach_r=(3.6, 35.6, .6), reach_l=(-5.0, 13.6, -4.6), elbow_r=0, elbow_l=20, foot_r=(3.2, 0, 3.2, 0, 24), foot_l=(-2.6, 0, -2.0, 0, 2))
    c.key(31, v, ease='out_expo')
    c.key(32.6, v, chest=(15, -12, 0), hips_pos=(0, .3, 1.4), reach_r=(4.0, 35.0, 3.0), ease='inout_sine')
    w = dict(a, hips=(-10, 10, 0), hips_pos=(0, -5.2, -3.0), torso=(-12, 4, 0), chest=(-20, 10, 0), look=(8, 0, 0), reach_r=(.6, 12.6, -14.4), reach_l=(-8.8, 15.4, 2.6), elbow_r=2, elbow_l=20, foot_l=(-3.4, 0, -7.0, 0, 2), foot_r=(3.6, 0, 6.2, -24, 22))
    c.key(35, w, ease='in_quad')
    c.hold(35, 43, dict(chest=(4, 0, 0), hips_pos=(0, .6, .3), reach_r=(0, .8, .4)))
    c.key(54, END, foot_r=(2.6, 0, 2.6, 0, 26), foot_l=(-2.4, 0, -3.0, 0, 6), ease='inout_sine')
    finish(c, 0, aim_r=.1, forearm_r=.2)
    fp(c, 'r', (0, (5.0, -7.6, -12.0), (11, -13.4, -5), 30), off(4, 'in_quad'), (28, (10, -14, -7), (12.6, -20, -1), 30), (31, (8.4, 3.4, -9.4), (12.6, -7.0, -3.0), 10, 'out_expo'), (32.6, (8.8, 4.0, -7.6), (13, -6.4, -1.4), 10, 'inout_sine'), (35, (1.4, -8.8, -15.4), (9.4, -14.2, -6.4), 14, 'in_quad'), (43, (1.8, -9.4, -14.8), (9.8, -14.8, -6), 14, 'inout_sine'), off(51))
    fp(c, 'l', (0, (5.0, -8.4, -12.0), (11, -14, -5), 30), off(4, 'in_quad'), off(52))
    c.cam(rot=[[0, 0, 0, 0], [8, 0, 0, 0], [8.8, -.7, 0, 0, 'out_expo'], [12.6, 0, 0, 0, 'inout_sine'], [13.8, -.7, 0, 0, 'out_expo'], [16.6, 0, 0, 0, 'inout_sine'], [17.8, -.7, 0, 0, 'out_expo'], [28, .6, 0, 0, 'inout_sine'], [31, 2.6, 0, 0, 'out_expo'], [35, -2.8, 0, 0, 'in_quad'], [43, 0, 0, 0, 'inout_sine'], [54, 0, 0, 0]])
    return c


# ---- 影結び。二本の紐を手繰り、十文字に掛けて、蝶に引き締める

def jutsu_kagemusubi():
    """両手を左右の低い所へ差し伸べて端を掴み(3)、胸の前で掛け違え(7)、ひとつくぐらせて(10)、左右へきゅっと引く(13)"""
    c = cast('jutsu_kagemusubi', 28, fade=(1, 7))
    st = dict(foot_r=(3.4, 0, 2.6, 0, 26), foot_l=(-3.2, 0, -2.4, 0, 4))
    a = dict(TE, hips=(-6, 0, 0), hips_pos=(0, -3.6, -.6), torso=(-8, 0, 0), chest=(-14, 0, 0), look=(8, 0, 0), reach_r=(11.4, 11.4, -9.4), reach_l=(-11.4, 11.4, -9.4), elbow_r=4, elbow_l=4, **st)
    c.key(0, a, reach_r=(5.0, 16.4, -9.0), reach_l=(-5.0, 16.4, -9.0), chest=(-4, 0, 0), hips_pos=(0, -1.8, 0))
    c.key(3, a, ease='out_expo')
    b = dict(a, hips=(0, 0, 0), hips_pos=(0, -2.0, 0), torso=(0, 0, 0), chest=(-2, 0, 0), look=(-6, 0, 0))
    c.key(7, b, reach_r=(-3.0, 18.8, -9.6), reach_l=(3.0, 16.0, -10.6), elbow_r=18, elbow_l=18, ease='inout_sine')
    c.key(10, b, reach_r=(1.6, 14.8, -10.4), reach_l=(-1.6, 18.6, -9.2), elbow_r=26, elbow_l=26, chest=(-5, 5, 0), ease='inout_sine')
    c.key(13, b, reach_r=(12.4, 19.0, -7.6), reach_l=(-12.4, 17.4, -7.6), elbow_r=4, elbow_l=4, chest=(7, -5, 0), look=(4, 0, 0), hips_pos=(0, -2.8, .8), ease='out_expo')
    c.key(18, b, reach_r=(11.8, 18.4, -7.8), reach_l=(-11.8, 16.8, -7.8), elbow_r=4, elbow_l=4, chest=(4, -4, 0), look=(2, 0, 0), hips_pos=(0, -2.4, .6), ease='inout_sine')
    c.key(28, END, foot_r=(2.6, 0, 2.6, 0, 26), foot_l=(-2.4, 0, -3.0, 0, 6), ease='inout_sine')
    finish(c, 0, aim_r=.1, forearm_r=.2)
    fp(c, 'r', (0, (5.0, -7.6, -12.0), (11, -13.4, -5), 30), (3, (11.4, -8.6, -13.0), (14.4, -14.6, -5), 10, 'out_expo'), (7, (-.8, -6.8, -12.6), (9.4, -13.4, -4.8), 50, 'inout_sine'), (10, (2.6, -10.0, -12.8), (10.4, -15, -5), 40, 'inout_sine'), (13, (12.6, -6.4, -11.6), (15.6, -13, -4), 10, 'out_expo'), (18, (12.2, -7.0, -11.6), (15.4, -13.6, -4), 10, 'inout_sine'), off(26))
    fp(c, 'l', (0, (5.0, -8.2, -12.0), (11, -14, -5), 30), (3, (11.4, -9.0, -13.0), (14.4, -15, -5), 10, 'out_expo'), (7, (-.8, -9.6, -13.2), (9.4, -14.8, -5), 50, 'inout_sine'), (10, (2.6, -6.8, -12.4), (10.4, -13.6, -4.8), 40, 'inout_sine'), (13, (12.6, -7.4, -11.6), (15.6, -13.6, -4), 10, 'out_expo'), (18, (12.2, -8.0, -11.6), (15.4, -14, -4), 10, 'inout_sine'), off(26))
    c.cam(rot=[[0, 0, 0, 0], [3, -.8, 0, 0, 'out_expo'], [10, .4, 0, 0, 'inout_sine'], [13, 1.0, 0, 0, 'out_expo'], [22, 0, 0, 0, 'inout_sine'], [28, 0, 0, 0]])
    return c


ALL = [emaki_musubu, kage_shizumu, kage_deru, jutsu_hoshinomi, jutsu_hyakume, hyakume_tojiru, jutsu_shoujikage, jutsu_kagekiri, jutsu_kagekiri_kaeshi, jutsu_kagedokei, jutsu_kagemusubi]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
