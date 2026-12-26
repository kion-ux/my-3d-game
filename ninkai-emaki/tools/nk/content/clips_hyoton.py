"""氷遁だけの動き"""
from ..anim import Clip
from .poses import *
from .clips_kamae import BASE, END, fp, off, finish


def cast(name, L, loop='once', **kw):
    kw.setdefault('mask', 'full')
    kw.setdefault('fade', (3, 6))
    return Clip('player/' + name, L, loop, **kw)


CALM = dict(hips=(0, 0, 0), hips_pos=(0, -.4, 0), torso=(0, 0, 0), chest=(-2, 0, 0), look=(-2, 0, 0), foot_r=(2.2, 0, .3, 0, 8), foot_l=(-2.2, 0, -.3, 0, 8), knee_r=4, knee_l=4,
            aim_r=(.14, -1, -.10), forearm_r=(14, 0, 0), elbow_r=0, aim_l=(-.14, -1, -.10), forearm_l=(14, 0, 0), elbow_l=0, root=(0, 0, 0), arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0))
INORI = dict(CALM, hips=(-2, 0, 0), hips_pos=(0, -1.2, 0), torso=(-4, 0, 0), chest=(-6, 0, 0), look=(-14, 0, 0), foot_r=(2.6, 0, 1.0, 0, 14), foot_l=(-2.4, 0, -1.0, 0, 8), aim_r=(-.46, -.10, -1), forearm_r=(66, 0, 0), elbow_r=26, aim_l=(.46, -.10, -1), forearm_l=(66, 0, 0), elbow_l=26)
LOW_R, LOW_L = ((3.0, -8.6, -11.6), (9.4, -13.6, -4.8), 0), ((-3.0, -8.6, -11.6), (-9.4, -13.6, -4.8), 0)


def hakugin_inori():
    """合掌のまま、音の消えた世界に立つ。息だけが動く"""
    c = cast('hakugin_inori', 76, fade=(5, 5))
    c.key(0, INORI)
    for t, k in ((14, 1), (30, 0), (46, 1), (62, 0)):
        c.set(t, 'inout_sine', chest=(-6 + 3.4 * k, 0, 0), hips_pos=(0, -1.2 + .5 * k, 0), look=(-14 + 5 * k + t * .16, 0, 0))
    c.key(76, INORI, look=(-2, 0, 0), ease='inout_sine')
    c.view('r', [(0, *LOW_R), (24, (3.0, -9.2, -11.4), (9.4, -14.2, -4.6), 0, 'inout_sine'), (76, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *LOW_L), (24, (-3.0, -9.2, -11.4), (-9.4, -14.2, -4.6), 0, 'inout_sine'), (76, *FP_OFF_L, 'inout_sine')])
    return c


def hakugin_ayumi():
    """手をほどき、二歩だけ静かに進み、くるりと背を向ける。向き終えた 38 で、踵が鳴る（拍子木）。背のまま残心し、終わりに前へ直る"""
    c = cast('hakugin_ayumi', 122, fade=(4, 8))
    c.key(0, INORI, look=(-2, 0, 0), root_pos=(0, 0, 0))
    down = dict(CALM, aim_r=(.10, -1, -.22), aim_l=(-.10, -1, -.22))
    # 一歩目（右）
    c.key(5, down, hips_pos=(.5, -1.0, 0), root_pos=(0, 0, -3.0), hips=(-3, -4, 0), foot_r=(2.0, 2.6, -4.0, -14, 6), foot_l=(-2.2, 0, -.3, 0, 8), aim_l=(-.12, -1, -.42), aim_r=(.12, -1, .06), ease='inout_sine')
    c.key(10, down, hips_pos=(.6, -1.3, 0), root_pos=(0, 0, -8.0), hips=(-2, -7, 0), foot_r=(2.0, 0, -12.4, 14, 6), foot_l=(-2.2, 0, .2, -10, 8), aim_l=(-.12, -1, -.50), aim_r=(.12, -1, .20), ease='inout_sine')
    # 二歩目（左）
    c.key(15.5, down, hips_pos=(-.2, -.8, 0), root_pos=(0, 0, -14.6), hips=(-3, 3, 0), foot_r=(2.0, 0, -13.2, 0, 6), foot_l=(-2.0, 2.8, -15.0, -16, 6), aim_l=(-.12, -1, -.05), aim_r=(.12, -1, -.24), ease='inout_sine')
    c.key(21, down, hips_pos=(-.5, -1.2, 0), root_pos=(0, 0, -21.0), hips=(-2, 7, 0), foot_r=(2.0, 0, -13.4, -10, 6), foot_l=(-2.0, 0, -25.4, 14, 6), aim_l=(-.12, -1, .18), aim_r=(.12, -1, -.46), ease='inout_sine')
    c.key(26, down, hips_pos=(0, -.7, 0), root_pos=(0, 0, -24.8), hips=(-1, 2, 0), foot_r=(2.2, 0, -23.6, 0, 8), foot_l=(-2.0, 0, -26.0, 0, 6), look=(-6, 0, 0), ease='inout_sine')
    # 背を向ける: 顔が残り、肩、腰の順に回る
    c.key(30.5, down, root=(0, 34, 0), hips_pos=(0, -1.9, 0), root_pos=(0, 0, -24.8), hips=(-2, 10, 0), chest=(-4, 22, 0), foot_r=(2.0, 0, -23.4, -8, 60), foot_l=(-2.2, 0, -26.2, 0, 40), knee_r=10, knee_l=10, aim_r=(.30, -1, -.20), aim_l=(-.30, -1, -.10), ease='inout_quad')
    back = dict(CALM, root=(0, 180, 0), hips_pos=(0, -.6, 0), root_pos=(0, 0, -24.8), lookw=0, look=(0, 180, 0), head=(-6, 0, 0), foot_r=(-2.2, 0, -25.2, 0, 172), foot_l=(2.2, 0, -24.4, 0, -172), aim_r=(-.12, -1, .06), aim_l=(.12, -1, .06))
    c.key(38, back, hips_pos=(0, -2.2, 0), chest=(-8, 0, 0), knee_r=12, knee_l=12, ease='out_cubic')
    c.key(42, back, head=(4, 0, 0), ease='out_sine')
    c.key(60, back, chest=(2, 0, 0), head=(8, 0, 0), hips_pos=(0, -.3, 0), root_pos=(0, 0, -24.8), ease='inout_sine')
    # 砕けた風を背で受ける
    c.key(66, back, chest=(-9, 4, 0), hips_pos=(0, -1.8, 0), root_pos=(0, 0, -23.8), aim_r=(-.30, -1, -.34), aim_l=(.30, -1, -.30), knee_r=8, knee_l=8, ease='out_quad')
    c.key(84, back, chest=(1, 0, 0), head=(12, 0, 0), ease='inout_sine')
    c.key(108, back, chest=(-1, 0, 0), head=(6, 14, 0), ease='inout_sine')
    c.key(122, CALM, hips_pos=(0, -.4, 0), root_pos=(0, 0, -24.8), foot_r=(2.2, 0, -24.4, 0, 8), foot_l=(-2.2, 0, -25.2, 0, 8), lookw=1, ease='inout_sine')
    c.ev([9.6, 'fx:core/step_dust@root'], [20.8, 'fx:core/step_dust@root'])
    c.view('r', [(0, *FP_OFF_R), (122, *FP_OFF_R)])
    c.view('l', [(0, *FP_OFF_L), (122, *FP_OFF_L)])
    c.cam(rot=[[0, 0, 0, 0], [5, .5, 0, .5, 'inout_sine'], [10, -.5, 0, .3, 'inout_sine'], [15.5, .5, 0, -.5, 'inout_sine'], [21, -.5, 0, -.3, 'inout_sine'], [26, 0, 0, 0, 'inout_sine'], [122, 0, 0, 0]])
    return c


def hyoubaku_uneri():
    """海を引き起こす。左、右、左と水を手繰り上げ、沈み込んで大波を両腕で担ぎ上げ、31 で腕も海も止まる。罅(50)を見上げ、62 で両腕を引き落とすと瀑布が崩れる"""
    c = cast('hyoubaku_uneri', 92, fade=(1, 6))
    LEFT = dict(BASE, hips=(-4, 26, 0), hips_pos=(-1.4, -4.6, .4), torso=(-4, 16, 6), chest=(-6, 18, 8), look=(4, 14, 0), foot_r=(3.6, 0, 3.4, 0, 34), foot_l=(-3.6, 0, -3.6, 0, -10), knee_r=12, knee_l=20)
    RIGHT = dict(BASE, hips=(-4, -26, 0), hips_pos=(1.4, -4.6, .4), torso=(-4, -16, -6), chest=(-6, -18, -8), look=(4, -14, 0), foot_r=(3.6, 0, 3.4, 0, 34), foot_l=(-3.6, 0, -3.6, 0, -10), knee_r=20, knee_l=12)
    c.key(0, LEFT, aim_l=(-.80, -.95, .10), forearm_l=(16, 0, 0), aim_r=(.30, -.50, -.80), forearm_r=(60, 0, 0))
    # 左の波を掬う
    c.key(4.5, LEFT, hips_pos=(-.4, -2.4, -.4), torso=(2, 4, -4), chest=(4, -6, -8), aim_l=(-.34, .62, -.90), forearm_l=(36, 0, 0), aim_r=(.62, -.90, .20), forearm_r=(22, 0, 0), ease='out_cubic')
    # 右の波
    c.key(6.2, RIGHT, aim_r=(.85, -.95, .16), forearm_r=(14, 0, 0), aim_l=(-.40, .20, -.95), forearm_l=(50, 0, 0), ease='inout_quad')
    c.key(9.8, RIGHT, hips_pos=(.4, -2.4, -.4), torso=(2, -4, 4), chest=(4, 6, 8), aim_r=(.34, .66, -.88), forearm_r=(34, 0, 0), aim_l=(-.62, -.90, .20), forearm_l=(22, 0, 0), ease='out_cubic')
    # もう一度、左。いちばん深く
    c.key(11.6, LEFT, hips_pos=(-1.8, -5.6, .4), aim_l=(-.92, -.95, .22), forearm_l=(10, 0, 0), aim_r=(.40, .16, -.95), forearm_r=(50, 0, 0), ease='inout_quad')
    c.key(15, LEFT, hips_pos=(-.2, -1.6, -.6), torso=(4, 2, -5), chest=(6, -8, -9), aim_l=(-.30, .78, -.76), forearm_l=(28, 0, 0), aim_r=(.70, -.90, .30), forearm_r=(18, 0, 0), ease='out_cubic')
    # 沈む: 両腕を背の後ろまで引き、海の底に手を掛ける
    deep = dict(BASE, hips=(-16, 0, 0), hips_pos=(0, -7.4, 1.2), torso=(-20, 0, 0), chest=(-18, 0, 0), look=(10, 0, 0), foot_r=(3.8, 0, 3.0, 0, 26), foot_l=(-3.6, 0, -3.8, 0, -8), knee_r=26, knee_l=20)
    c.key(18.6, deep, aim_r=(.62, -.86, .62), forearm_r=(8, 0, 0), aim_l=(-.62, -.86, .62), forearm_l=(8, 0, 0), ease='inout_quad')
    # 担ぐ: 重い。腰、胸、腕の順に上がり、踵が浮く
    c.key(22.5, deep, hips=(-4, 0, 0), hips_pos=(0, -4.6, .2), torso=(-6, 0, 0), chest=(-8, 0, 0), look=(14, 0, 0), aim_r=(.74, -.30, -.70), forearm_r=(34, 0, 0), aim_l=(-.74, -.30, -.70), forearm_l=(34, 0, 0), ease='in_quad')
    up = dict(BASE, hips=(8, 0, 0), hips_pos=(0, .6, -1.2), torso=(10, 0, 0), chest=(16, 0, 0), look=(22, 0, 0), foot_r=(3.4, 0, 3.2, -26, 20), foot_l=(-3.2, 0, -3.8, -6, -6), knee_r=2, knee_l=2)
    c.key(28, up, aim_r=(.62, .96, -.34), forearm_r=(26, 0, 0), elbow_r=-10, arm_r_pos=(0, 1.0, 0), aim_l=(-.62, .96, -.34), forearm_l=(26, 0, 0), elbow_l=-10, arm_l_pos=(0, 1.0, 0), ease='out_back')
    # 止まれ: 31 で腕も海も凍る
    stop = dict(up, hips=(4, 0, 0), hips_pos=(0, -1.6, -.4), torso=(6, 0, 0), chest=(10, 0, 0), foot_r=(3.4, 0, 3.2, 0, 24), foot_l=(-3.2, 0, -3.8, 0, -4), knee_r=8, knee_l=8, aim_r=(.80, .70, -.52), forearm_r=(44, 0, 0), elbow_r=-6, arm_r_pos=(0, .6, 0), aim_l=(-.80, .70, -.52), forearm_l=(44, 0, 0), elbow_l=-6, arm_l_pos=(0, .6, 0))
    c.key(31, stop, ease='out_quad')
    c.key(49, stop, hips_pos=(0, -2.2, -.2), look=(26, 0, 0), chest=(7, 0, 0), ease='inout_sine')
    # 罅: 目で追い、右手をゆるめ、左を下ろして拳のかわりに掌を返す
    c.key(56, stop, hips=(0, -10, 0), hips_pos=(0, -2.0, .2), torso=(2, -6, 0), chest=(4, -8, 0), look=(18, 10, 0), aim_r=(.40, .98, -.10), forearm_r=(30, 0, 0), aim_l=(-.34, .30, -.95), forearm_l=(34, 0, 0), arm_l_pos=(0, 0, 0), ease='inout_sine')
    c.key(59.5, stop, hips=(6, -16, 0), hips_pos=(0, -.6, .6), torso=(8, -10, 0), chest=(12, -14, 0), look=(10, 6, 0), aim_r=(.44, .98, .22), forearm_r=(40, 0, 0), aim_l=(-.40, .55, -.90), forearm_l=(30, 0, 0), arm_l_pos=(0, 0, 0), ease='inout_sine')
    # 引き落とす
    drop = dict(BASE, hips=(-22, 20, 0), hips_pos=(0, -6.0, -1.4), torso=(-22, 10, 0), chest=(-20, 16, 0), look=(6, 0, 0), foot_r=(3.8, 0, 5.6, -34, 26), foot_l=(-3.4, 0, -5.0, 0, 2), knee_r=30, knee_l=18, arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0))
    c.key(62.4, drop, aim_r=(.18, -.95, -.56), forearm_r=(12, 0, 0), aim_l=(-.80, -.60, .50), forearm_l=(20, 0, 0), ease='in_cubic')
    c.key(65, drop, hips_pos=(0, -5.6, -1.2), aim_r=(.20, -.98, -.42), forearm_r=(16, 0, 0), aim_l=(-.84, -.56, .44), forearm_l=(24, 0, 0), ease='out_back')
    c.key(78, drop, hips_pos=(0, -5.2, -1.0), look=(10, 0, 0), aim_r=(.20, -.98, -.38), forearm_r=(18, 0, 0), aim_l=(-.74, -.72, .34), forearm_l=(22, 0, 0), ease='inout_sine')
    c.key(92, END, foot_r=(3.0, 0, 3.6, 0, 30), foot_l=(-2.6, 0, -4.4, 0, 4), arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0), ease='inout_sine')
    c.tremble(.5, 22, 30, bones=('arm_r', 'arm_l'))
    c.tremble(.25, 31, 49, bones=('arm_r', 'arm_l'))
    finish(c, settle=0)
    lowr, lift = ((8.6, -11.4, -9.6), (12.4, -16.4, -3.4), -30), ((7.4, -2.2, -11.8), (11.4, -10, -4.6), -80)
    high_, hold_ = ((8.8, 1.6, -11.6), (12, -7.6, -5), -96), ((9.4, -1.2, -12), (12.6, -9.8, -5.2), -92)
    fp(c, 'l', (0, *lowr), (4.5, *lift, 'out_cubic'), (6.4, (8.4, -7.6, -10.4), (12.4, -14, -4), -60, 'inout_quad'), (11.6, *lowr, 'inout_quad'), (15, *lift, 'out_cubic'), (18.6, *lowr, 'inout_quad'), (22.5, (8.8, -8.4, -11), (12.6, -14.4, -4), -50, 'in_quad'), (28, *high_, 'out_back'), (31, *hold_, 'out_quad'), (49, *hold_, 'inout_sine'), (59.5, (7.4, -1.0, -12.4), (11.6, -9.4, -5.2), -70, 'inout_sine'), (62.4, (8.8, -11.8, -8.4), (12.2, -16.8, -2.4), -10, 'in_cubic'), (74, (8.8, -11.6, -8.6), (12.2, -16.6, -2.6), -10, 'inout_sine'), off(90))
    fp(c, 'r', (0, (8.2, -7.4, -10.6), (12.2, -14, -4), -60), (6.2, *lowr, 'inout_quad'), (9.8, *lift, 'out_cubic'), (12, (8.4, -7.6, -10.4), (12.4, -14, -4), -60, 'inout_quad'), (18.6, *lowr, 'inout_quad'), (22.5, (8.8, -8.4, -11), (12.6, -14.4, -4), -50, 'in_quad'), (28, *high_, 'out_back'), (31, *hold_, 'out_quad'), (49, *hold_, 'inout_sine'), (59.5, (8.0, 3.0, -11), (11.6, -6.4, -5), -100, 'inout_sine'), (62.4, (5.6, -8.2, -12), (10, -14, -4.4), -20, 'in_cubic'), (74, (5.8, -8.4, -11.8), (10.2, -14.2, -4.2), -20, 'inout_sine'), off(90))
    c.cam(rot=[[0, 0, 0, 0], [4.5, .6, 0, -1.2, 'out_cubic'], [9.8, .6, 0, 1.2, 'out_cubic'], [15, 1.0, 0, -1.6, 'out_cubic'], [18.6, -2.6, 0, 0, 'inout_quad'], [28, 3.0, 0, 0, 'out_cubic'], [31, 1.0, 0, 0, 'out_quad'], [59.5, 1.6, 0, .6, 'inout_sine'], [62.4, -3.2, 0, -.8, 'in_cubic'], [70, -.6, 0, 0, 'out_cubic'], [92, 0, 0, 0, 'inout_sine']])
    c.ev([2, 'sound:taijutsu.whoosh_light'], [7.6, 'sound:taijutsu.whoosh_light'], [13, 'sound:taijutsu.whoosh_light'], [24, 'sound:taijutsu.whoosh_heavy'], [61, 'sound:taijutsu.whoosh_heavy'], [62.4, 'fx:core/step_dust@root'])
    return c


def hyougarou_hanatsu():
    """両手で氷の縁を掴み、地の底から群れを引きずり出し、立ち上がりざまに右腕を振って放つ"""
    c = cast('hyougarou_hanatsu', 38, fade=(1, 6))
    low = dict(BASE, hips=(-26, 6, 0), hips_pos=(0, -7.6, -1.2), torso=(-24, 4, 0), chest=(-20, 4, 0), look=(8, 0, 0), foot_r=(3.8, 0, 5.4, -30, 24), foot_l=(-3.6, 0, -4.8, 0, -4), knee_r=24, knee_l=20)
    c.key(0, low, hips_pos=(0, -5.4, -.6), aim_r=(.34, -.80, -.66), forearm_r=(26, 0, 0), aim_l=(-.34, -.80, -.66), forearm_l=(26, 0, 0))
    c.key(2.4, low, aim_r=(.24, -.98, -.60), forearm_r=(8, 0, 0), aim_l=(-.24, -.98, -.60), forearm_l=(8, 0, 0), ease='in_cubic')
    # 引きずり出す: 肩で引く。手は低いまま、肘が背へ抜ける
    c.key(6.6, low, hips=(-14, -8, 0), hips_pos=(0, -6.0, 1.0), torso=(-14, -8, 0), chest=(-10, -14, 0), look=(4, 0, 0), aim_r=(.52, -.70, .60), forearm_r=(76, 0, 0), elbow_r=8, aim_l=(-.44, -.74, .30), forearm_l=(64, 0, 0), elbow_l=8, ease='inout_quad')
    go = dict(BASE, hips=(-12, 34, 0), hips_pos=(.2, -3.8, -3.0), torso=(-10, 14, 0), chest=(-8, 18, 4), look=(2, 0, 0), foot_r=(3.0, 0, 7.4, -30, 34), foot_l=(-3.2, 0, -6.4, 0, 2), knee_r=8, knee_l=22)
    c.key(10, go, aim_r=(.06, .16, -1), forearm_r=(4, 0, 0), elbow_r=0, aim_l=(-.70, -.62, .52), forearm_l=(40, 0, 0), elbow_l=0, ease='out_back')
    c.key(24, go, hips_pos=(.2, -3.3, -2.7), look=(4, 0, 0), aim_r=(.08, .20, -1), forearm_r=(8, 0, 0), aim_l=(-.66, -.70, .42), forearm_l=(36, 0, 0), ease='inout_sine')
    c.key(38, END, foot_r=(3.0, 0, 3.6, 0, 30), foot_l=(-2.6, 0, -4.4, 0, 4), ease='inout_sine')
    c.tremble(.5, 2.6, 6.4, bones=('arm_r', 'arm_l'))
    finish(c, settle=0)
    fp(c, 'r', (0, (4.6, -8.4, -10.8), (9.2, -14, -3.6), -20), (2.4, (4.4, -10.6, -11.6), (9.2, -15, -4), -10, 'in_cubic'), (6.6, (8.4, -10.8, -8.6), (12, -15.6, -2.4), -40, 'inout_quad'), (10, (5.6, -4.8, -14), (10.2, -12.4, -5.6), -6, 'out_back'), (22, (5.8, -5.2, -13.6), (10.4, -12.6, -5.4), -8, 'inout_sine'), off(36))
    fp(c, 'l', (0, (4.6, -8.4, -10.8), (9.2, -14, -3.6), -20), (2.4, (4.4, -10.6, -11.6), (9.2, -15, -4), -10, 'in_cubic'), (6.6, (8.4, -11.6, -8.4), (12, -16, -2.4), -40, 'inout_quad'), off(11, 'out_quad'), off(36))
    c.cam(rot=[[0, -.8, 0, 0], [2.4, -2.6, 0, 0, 'in_cubic'], [6.6, .4, 0, .6, 'inout_quad'], [10, 1.4, 0, -1.0, 'out_cubic'], [16, 0, 0, 0, 'inout_sine'], [38, 0, 0, 0]])
    c.ev([2.4, 'fx:core/step_dust@root'], [8, 'sound:taijutsu.whoosh_heavy'])
    return c


ALL = [hakugin_inori, hakugin_ayumi, hyoubaku_uneri, hyougarou_hanatsu]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
