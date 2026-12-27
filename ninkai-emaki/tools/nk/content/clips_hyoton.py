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


# ------------------------------------------------------------ 六花
_NAGERU = dict(CALM, hips=(4, -8, 0), hips_pos=(0, .3, 0), torso=(4, -6, 0), chest=(8, -8, 2), look=(46, 0, 0), foot_r=(2.4, 0, 1.4, -16, 14), foot_l=(-2.3, 0, -1.2, 0, 4), aim_r=(.16, 1, -.20), forearm_r=(8, 0, 0), aim_l=(-.42, -.90, -.12), forearm_l=(22, 0, 0))
_UKERU = dict(CALM, hips=(2, -6, 0), hips_pos=(0, -.5, 0), torso=(3, -4, 0), chest=(6, -4, 0), look=(44, 0, 0), foot_r=(2.6, 0, 1.4, 0, 14), foot_l=(-2.5, 0, -1.2, 0, 4), aim_r=(.30, 1, -.26), forearm_r=(14, 0, 0), aim_l=(-.62, .10, -.55), forearm_l=(24, 0, 0))


def jutsu_rikka_hold():
    """溜め。指先を目の高さへ差し出すと雪がとまる(8)。見つめ、わずかに沈んで(13)、空へ放り上げる(17)。育つほどに両腕が天を支える形へ開く"""
    c = cast('jutsu_rikka_hold', 72, 'hold', fade=(4, 5))
    yubi = dict(CALM, hips=(0, -10, 0), hips_pos=(0, -.6, 0), torso=(0, -6, 0), chest=(-2, -8, 0), look=(4, -4, 0), foot_r=(2.4, 0, 1.2, 0, 14), foot_l=(-2.2, 0, -1.0, 0, 4), aim_r=(.02, -.18, -1), forearm_r=(62, 0, 0), aim_l=(-.16, -1, -.12), forearm_l=(20, 0, 0))
    c.key(0, yubi, aim_r=(-.10, -.50, -1), forearm_r=(84, 0, 0), aim_l=(-.05, -.60, -.8), forearm_l=(80, 0, 0), look=(-4, 0, 0))
    c.key(7, yubi, ease='inout_sine')
    # 雪の重さだけ、指が沈む
    c.key(9.5, yubi, aim_r=(.02, -.24, -1), look=(1, -4, 4), ease='out_sine')
    c.key(12, yubi, hips_pos=(0, -.4, 0), look=(3, -4, 5), ease='inout_sine')
    c.key(15, yubi, hips=(-6, -12, 0), hips_pos=(0, -2.6, 0), torso=(-6, -8, 0), chest=(-8, -8, 0), look=(8, -2, 0), knee_r=14, knee_l=14, aim_r=(.06, -.72, -1), forearm_r=(66, 0, 0), aim_l=(-.24, -1, .22), forearm_l=(18, 0, 0), ease='inout_sine')
    c.key(18.5, _NAGERU, ease='out_cubic')
    c.key(23, _NAGERU, chest=(6, -6, 2), look=(50, 0, 0), ease='inout_sine')
    c.key(36, _UKERU, ease='inout_sine')
    c.key(48, _UKERU, chest=(8, 0, 0), aim_r=(.40, 1, -.16), aim_l=(-.56, .62, -.30), look=(47, 0, 0), hips_pos=(0, -.2, 0), ease='inout_sine')
    c.key(60, _UKERU, hips=(3, 0, 0), chest=(10, 0, 0), aim_r=(.46, 1, -.10), forearm_r=(10, 0, 0), aim_l=(-.46, 1, -.10), forearm_l=(10, 0, 0), look=(48, 0, 0), hips_pos=(0, .1, 0), ease='inout_sine')
    c.key(72, _UKERU, hips=(3, 0, 0), chest=(8, 0, 0), aim_r=(.48, 1, -.10), forearm_r=(12, 0, 0), aim_l=(-.48, 1, -.10), forearm_l=(12, 0, 0), look=(47, 0, 0), hips_pos=(0, -.2, 0), ease='inout_sine')
    # 一人称: 右下から差し出した指先 → 放り上げて画面の上へ
    c.view('r', [(0, *FP_OFF_R), (7, (4.6, -4.2, -11.6), (10.6, -12.4, -5.0), -60, 'out_cubic'), (9.5, (4.6, -4.6, -11.6), (10.6, -12.8, -5.0), -60, 'out_sine'), (15, (5.0, -7.4, -11.0), (10.8, -14.4, -4.4), -60, 'inout_sine'),
                 (18.5, (4.2, 2.6, -12.6), (9.8, -6.6, -6.4), -50, 'out_cubic'), (26, (5.6, 5.4, -11.6), (10.6, -3.8, -6.0), -50, 'inout_sine'), (40, *FP_OFF_R, 'inout_sine'), (72, *FP_OFF_R)])
    c.view('l', [(0, *FP_OFF_L), (72, *FP_OFF_L)])
    return finish(c, 0)


def jutsu_rikka():
    """放つ。もうひと伸び(5)、それから天に蓋をするように両の掌をゆっくり下ろす(〜54)。56 で空も手も止まる。掌を口元へ返し、吸って(70)、吹く(73)。
    鈴(87)に目を伏せ、最後の一ひらを指先で受ける(135)"""
    c = cast('jutsu_rikka', 164, fade=(3, 8))
    c.key(0, _UKERU, hips=(3, 0, 0), chest=(8, 0, 0), aim_r=(.48, 1, -.10), forearm_r=(12, 0, 0), aim_l=(-.48, 1, -.10), forearm_l=(12, 0, 0))
    c.key(5, _UKERU, hips=(5, 0, 0), hips_pos=(0, .5, 0), chest=(12, 0, 0), look=(50, 0, 0), foot_r=(2.5, 0, 1.2, -14, 14), foot_l=(-2.4, 0, -1.0, -10, 4), aim_r=(.30, 1, -.04), forearm_r=(2, 0, 0), aim_l=(-.30, 1, -.04), forearm_l=(2, 0, 0), ease='out_cubic')
    futa = dict(CALM, foot_r=(3.0, 0, 1.6, 0, 18), foot_l=(-2.8, 0, -1.6, 0, 0))
    c.key(20, futa, hips=(2, 0, 0), hips_pos=(0, -.5, 0), chest=(5, 0, 0), look=(34, 0, 0), aim_r=(.62, .62, -.62), forearm_r=(12, 0, 0), aim_l=(-.62, .62, -.62), forearm_l=(12, 0, 0), ease='inout_sine')
    c.key(38, futa, hips=(-3, 0, 0), hips_pos=(0, -2.0, 0), chest=(-2, 0, 0), look=(14, 0, 0), aim_r=(.62, -.02, -.86), forearm_r=(10, 0, 0), aim_l=(-.62, -.02, -.86), forearm_l=(10, 0, 0), knee_r=8, knee_l=8, ease='inout_sine')
    c.key(55, futa, hips=(-7, 0, 0), hips_pos=(0, -3.6, 0), torso=(-4, 0, 0), chest=(-8, 0, 0), look=(4, 0, 0), aim_r=(.56, -.56, -.84), forearm_r=(12, 0, 0), aim_l=(-.56, -.56, -.84), forearm_l=(12, 0, 0), knee_r=14, knee_l=14, ease='inout_sine')
    c.key(58, futa, hips=(-6, 0, 0), hips_pos=(0, -3.2, 0), torso=(-3, 0, 0), chest=(-6, 0, 0), look=(4, 0, 0), aim_r=(.56, -.50, -.86), forearm_r=(12, 0, 0), aim_l=(-.56, -.50, -.86), forearm_l=(12, 0, 0), knee_r=12, knee_l=12, ease='out_sine')
    # 掌を口元へ
    iki = dict(futa, hips=(0, -8, 0), hips_pos=(0, -1.0, 0), torso=(1, -4, 0), chest=(3, -6, 0), look=(2, 2, 0), aim_r=(-.02, -.30, -1), forearm_r=(96, 0, 0), aim_l=(-.18, -1, -.10), forearm_l=(18, 0, 0))
    c.key(65, iki, ease='inout_sine')
    c.key(71, iki, hips=(3, -8, 0), hips_pos=(0, -.4, .4), torso=(5, -4, 0), chest=(10, -6, 0), look=(8, 2, 0), ease='inout_sine')
    c.key(74, iki, hips=(-5, -6, 0), hips_pos=(0, -1.6, -.6), torso=(-6, -4, 0), chest=(-10, -4, 0), look=(-4, 2, 0), aim_r=(.06, -.24, -1), forearm_r=(72, 0, 0), ease='out_cubic')
    c.key(84, iki, hips=(-4, -6, 0), hips_pos=(0, -1.6, -.5), torso=(-5, -4, 0), chest=(-8, -4, 0), look=(0, 2, 0), aim_r=(.08, -.22, -1), forearm_r=(64, 0, 0), ease='inout_sine')
    # 鈴。目を伏せ、手がほどける
    c.key(88, iki, hips=(0, -4, 0), hips_pos=(0, -.6, 0), torso=(0, -2, 0), chest=(2, -2, 0), look=(-16, 0, 0), aim_r=(.12, -.42, -1), forearm_r=(54, 0, 0), ease='out_cubic')
    c.key(104, CALM, foot_r=(3.0, 0, 1.6, 0, 18), foot_l=(-2.8, 0, -1.6, 0, 0), chest=(3, 0, 0), look=(22, -6, 0), aim_r=(.20, -1, -.24), ease='inout_sine')
    # 帰ってきた一ひら
    uke = dict(CALM, foot_r=(3.0, 0, 1.6, 0, 18), foot_l=(-2.8, 0, -1.6, 0, 0), hips=(0, -8, 0), torso=(0, -4, 0), chest=(0, -6, 0), aim_r=(.02, -.18, -1), forearm_r=(60, 0, 0), aim_l=(-.16, -1, -.12), forearm_l=(16, 0, 0))
    c.key(120, uke, look=(20, -6, 0), ease='inout_sine')
    c.key(134, uke, look=(6, -4, 3), ease='inout_sine')
    c.key(137, uke, aim_r=(.02, -.24, -1), look=(1, -4, 4), ease='out_sine')
    c.key(150, uke, chest=(2, -6, 0), look=(3, -4, 5), ease='inout_sine')
    c.key(164, CALM, look=(0, 0, 0), ease='inout_sine')
    # 一人称: 掌がゆっくり下りてきて止まる → 返して口元へ → 息 → 一ひらを受ける
    c.view('r', [(0, *FP_OFF_R), (22, (9.0, 7.4, -11.0), (13.0, -1.0, -6.0), 90, 'inout_sine'), (54, (7.8, -5.6, -12.4), (12.6, -11.4, -5.0), 90, 'inout_sine'), (58, (7.8, -5.3, -12.4), (12.6, -11.2, -5.0), 90, 'out_sine'),
                 (66, (3.0, -5.4, -9.6), (10.2, -12.6, -5.0), -90, 'inout_sine'), (71, (2.8, -5.0, -9.0), (10.0, -12.4, -4.6), -90, 'inout_sine'), (74, (3.6, -5.6, -11.4), (10.4, -12.6, -5.4), -90, 'out_cubic'), (85, (4.0, -6.0, -11.6), (10.6, -12.8, -5.4), -90, 'inout_sine'),
                 (96, *FP_OFF_R, 'inout_sine'), (114, *FP_OFF_R), (126, (4.6, -4.2, -11.6), (10.6, -12.4, -5.0), -60, 'inout_sine'), (135, (4.6, -4.2, -11.6), (10.6, -12.4, -5.0), -60), (137, (4.6, -4.6, -11.6), (10.6, -12.8, -5.0), -60, 'out_sine'),
                 (150, (4.6, -4.4, -11.6), (10.6, -12.6, -5.0), -60, 'inout_sine'), (162, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (22, (-9.0, 7.4, -11.0), (-13.0, -1.0, -6.0), 90, 'inout_sine'), (54, (-7.8, -5.6, -12.4), (-12.6, -11.4, -5.0), 90, 'inout_sine'), (58, (-7.8, -5.3, -12.4), (-12.6, -11.2, -5.0), 90, 'out_sine'), (68, *FP_OFF_L, 'inout_sine'), (164, *FP_OFF_L)])
    return finish(c, 0)


# ------------------------------------------------------------ 雪月花
def jutsu_setsugetsuka():
    """居合の三太刀。鯉口を切って沈み(〜6)、一息に踏み込んで横一文字(9)。跳んで前へ一回り、天から円く斬り下ろし(32)、低い脇構えから斬り上げる(47)。
    刃を返して背を鞘に滑らせ、納めきった音(64)で花が咲く。あとは柄に手を置いたまま、散るのを待つ"""
    from ..ken import A, AIRLEG, B, FEET, KNEES, Ken, lift, st
    c = Ken('jutsu_setsugetsuka', 108, fade=(3, 7))
    saya = ((-1.6, 14.0, -8.0), (-.30, -.20, .93), (-3.4, -10.4, -13.6), (-.62, -.24, .60), (7, -19, -5))
    fukai = ((-2.4, 13.4, -7.0), (-.34, -.16, .93), (-4.2, -10.8, -13.0), (-.66, -.20, .56), (6, -20, -5))
    nuki = ((4.8, 18.2, -11.6), (.06, .03, -1), (4.6, -4.4, -15.8), (.08, .08, -.99), (13, -16, -4))
    ichi = ((10.8, 18.6, .8), (.78, .05, .62), (13.0, -2.0, -9.8), (.90, .16, .28), (18, -13, -2))
    kaeshi = ((-1.4, 17.6, -11.4), (-.52, .30, .80), (-1.6, -5.8, -15.0), (-.90, .30, .32), (9, -17, -5))
    koi = ((.6, 15.8, -13.4), (-.32, -.06, .95), (-.6, -8.4, -16.4), (-.70, -.06, .62), (9, -18, -6))
    kata = ((2.6, 17.4, -10.6), (-.10, .90, -.42), (2.6, -5.8, -15.4), (-.20, .94, -.28), (12, -17, -4))
    S = st(saya)
    c.blade = [(0, S, 'linear'), (3, st(fukai), 'out_sine'), (6.4, st(fukai), 'linear'), (8.8, st(nuki), 'in_quad'), (10.6, st(ichi), 'out_cubic'), (19, st(ichi), 'linear'),
               (24, st('RD'), 'inout_sine'), (28, st('UP'), 'inout_sine'), (30, st('UP'), 'linear'), (32, st('CD'), 'in_quad'), (33.6, st('DN'), 'out_cubic'), (39, st('DN'), 'linear'),
               (43.5, st('RD'), 'inout_sine'), (45.4, st('RD'), 'linear'), (47, st('CU'), 'in_quad'), (48.8, st('RISE'), 'out_cubic'), (53, st('RISE'), 'linear'),
               (56, st(kata), 'inout_sine'), (58.4, st(kaeshi), 'inout_sine'), (60.6, st(koi), 'inout_sine'), (63, (S[0] + A(.5, .3, -1.3), S[1], S[2] + A(.4, .3, -.8), S[3], S[4]), 'inout_sine'), (64, S, 'in_quad'), (108, S, 'linear')]
    for t, b, e in ((0, B(40, -16, 4, 3.6, .4), 'smooth'), (3, B(60, -34, 8, 7.0, .4), 'out_sine'), (6.6, B(66, -38, 9, 7.8, -.4), 'inout_sine'), (8.6, B(-10, -24, 0, 7.4, 6.0), 'in_quad'), (10.6, B(-80, -20, -10, 6.6, 6.8), 'out_cubic'),
                    (19, B(-74, -15, -8, 5.8, 6.2), 'inout_sine'), (23.4, B(-50, -34, -6, 8.6, 2.0), 'inout_sine'), (26, B(-20, 8, 0, 0, 0), 'out_cubic'), (30, B(-6, 26, 0, -2.0, 0), 'inout_sine'), (32, B(4, -34, 0, 1.0, 1.4), 'in_quad'),
                    (35, B(2, -52, 0, 7.8, 3.0), 'out_quad'), (39, B(0, -46, 0, 7.2, 2.8), 'inout_sine'), (44.4, B(-76, -34, -8, 7.8, 0), 'inout_sine'), (47, B(10, 0, 0, 1.4, 3.6), 'in_quad'), (49, B(36, 22, 5, -1.4, 3.4), 'out_cubic'),
                    (53, B(32, 18, 4, -.8, 3.0), 'inout_sine'), (57, B(10, -4, 0, 2.0, .6), 'inout_sine'), (60.6, B(24, -8, 0, 2.4, .6), 'inout_sine'), (63, B(28, -14, 0, 3.4, .8), 'inout_sine'), (64.4, B(30, -24, 0, 4.6, .9), 'out_quad'),
                    (72, B(30, -20, 0, 4.0, .8), 'inout_sine'), (90, B(22, -8, 0, 2.6, .5), 'inout_sine'), (108, B(8, -4, 0, 1.6, .2), 'inout_sine')):
        c.set(t, e, **b)
    kari = dict(foot_r=(2.8, 0, -9.4, 0, 6), foot_l=(-3.6, 0, 6.2, -44, 26))
    for t, f, e in ((0, FEET['R'], 'smooth'), (3, FEET['R2'], 'inout_sine'), (6.4, FEET['R2'], 'linear'), (8.8, kari, 'inout_sine'), (19, kari, 'linear'), (23, FEET['R'], 'inout_sine'), (24.2, FEET['R'], 'linear'), (35, FEET['R3'], 'linear'), (39.5, FEET['R3'], 'linear'),
                    (44, FEET['R'], 'inout_sine'), (45.6, FEET['R'], 'linear'), (47, FEET['R2'], 'inout_sine'), (54, FEET['R2'], 'linear'), (59, FEET['R'], 'inout_sine'), (108, FEET['R'], 'linear')):
        c.set(t, e, **{k: v for k, v in f.items() if k.startswith('foot')})
    # 空にいる間だけ、足は地から離れる
    for t, w in ((0, 1), (24.2, 1), (25.2, 0), (33.6, 0), (34.8, 1), (108, 1)):
        c.set(t, 'inout_sine', footw_r=(w,), footw_l=(w,))
    c.set(0, **{k: v for k, v in AIRLEG.items()})
    c.set(25, **AIRLEG)
    c.set(29, 'inout_sine', leg_r=(84, 0, 6), shin_r=(-112, 0, 0), leg_l=(92, 0, -6), shin_l=(-118, 0, 0))
    c.set(33, 'inout_sine', leg_r=(6, 0, 8), shin_r=(-44, 0, 0), leg_l=(58, 0, -8), shin_l=(-62, 0, 0))
    c.turns = dict(flip=[(0, A(0), 'smooth'), (26, A(0), 'smooth'), (32.2, A(360), 'inout_sine'), (108, A(360), 'smooth')])
    c.set(0, **KNEES)
    # 納刀を見届けず、相手を見たまま。音のあとで目を伏せ、散る花を見上げる
    for t, l in ((0, (-2, 0, 0)), (52, (0, 0, 0)), (60, (-2, 4, 0)), (64.6, (-18, 8, 0)), (74, (-16, 8, 0)), (86, (12, 4, 0)), (108, (0, 0, 0))):
        c.set(t, 'inout_sine', look=l)
    # 左手: 鞘 → 抜いたら鞘を引く → 両手 → 鯉口
    SA, HIKI = dict(aim_l=(-.02, -.78, -.42), forearm_l=(58, 0, 0), elbow_l=(30,)), dict(aim_l=(-.42, -.62, .40), forearm_l=(70, 0, 0), elbow_l=(20,))
    for t, d, o in ((0, SA, 0), (6.6, SA, 0), (9.4, HIKI, 0), (19, HIKI, 0), (24, HIKI, 0), (28, HIKI, 1), (49, HIKI, 1), (53, HIKI, 1), (56, SA, 0), (108, SA, 0)):
        c.set(t, 'inout_sine', off=(o,), **d)
    lift(c)
    c.osc = (47, .5)
    c.dense = (6.4, 49)
    c.ev([2.6, 'sound:sword.koiguchi'], [8.6, 'fx:core/step_dust@root'], [24.4, 'fx:core/step_dust@root'], [35, 'fx:core/land_dust@root'])
    c.cam(rot=[[0, 0, 0, 0], [3, -.8, 1.2, -1, 'out_sine'], [6.4, -1, 1.4, -1.2], [9, .4, -4.2, 3.4, 'in_quad'], [12, .2, -2, 1.4, 'out_sine'], [20, 0, 0, 0, 'inout_sine'], [26, 2.4, 0, 0, 'out_quad'], [30, 3.4, 0, 0, 'inout_sine'], [32.4, -5.4, 0, 0, 'in_quad'], [37, -2, 0, 0, 'out_sine'],
               [44, -.6, -2, 1.4, 'inout_sine'], [47.4, 4.0, 1.4, -1.6, 'in_quad'], [54, 0, 0, 0, 'inout_sine'], [64, -.4, 0, 0, 'inout_sine'], [65, -1.4, 0, 0, 'out_quad'], [72, 0, 0, 0, 'inout_sine'], [108, 0, 0, 0]],
          pos=[[0, 0, 0, 0], [4, 0, -1.2, .8, 'inout_sine'], [9, 0, -1.6, -2.8, 'in_quad'], [20, 0, -.6, -.6, 'inout_sine'], [24, 0, -2.4, 0, 'inout_sine'], [27, 0, 0, 0, 'out_quad'], [35, 0, -3, 0, 'in_quad'], [44, 0, -1.6, 0, 'inout_sine'], [48, 0, .8, -.8, 'out_quad'], [60, 0, 0, 0, 'inout_sine'], [108, 0, 0, 0]])
    c.wire([(0, (-9, -13, -7), (-12, -20, -1), 40), (56, (-9, -13, -7), (-12, -20, -1), 40), (59, (-6.2, -9.6, -13.5), (-11, -18, -4), 40, 'inout_sine'), (65, (-6.8, -11.2, -12.5), (-12, -19, -4), 40, 'inout_sine'), (72, (-9, -13, -7), (-12, -20, -1), 40, 'inout_sine'), (108, (-9, -13, -7), (-12, -20, -1), 40)])
    return c


ALL = [hakugin_inori, hakugin_ayumi, hyoubaku_uneri, hyougarou_hanatsu, jutsu_rikka_hold, jutsu_rikka, jutsu_setsugetsuka]


def clips():
    return {c.path: c for c in (f() for f in ALL)}
