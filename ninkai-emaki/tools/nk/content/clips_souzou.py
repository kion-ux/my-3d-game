"""創造専用の秘具の動き。python3 tools/nk/build_clips.py souzou"""
from ..anim import Clip
from .clips_items import READ, both
from .clips_cast import WIDE
from .poses import *

FLAT_R, FLAT_L = 86, -86


def banjutsu_kamae():
    """大絵巻を両手で押し頂く。胸に抱え、目礼し、額の上まで捧げる（16tで頂点）"""
    c = Clip('player/banjutsu_kamae', 40, loop='hold', mask='upper', fade=(4, 5))
    c.key(0, READ, head=(14, 0, 0))
    c.key(5, READ, chest=(-14, 0, 0), torso=(-9, 0, 0), head=(30, 0, 0), arm_r=(48, 0, 20), arm_l=(48, 0, -20), forearm_r=(70, 0, 0), forearm_l=(70, 0, 0), ease='out_cubic')
    c.key(15, READ, chest=(9, 0, 0), torso=(5, 0, 0), head=(-20, 0, 0), arm_r=(128, 0, 22), arm_l=(128, 0, -22), forearm_r=(42, 0, 0), forearm_l=(42, 0, 0), hand_r=(-30, 0, 0), hand_l=(-30, 0, 0), hips_pos=(0, .3, 0), ease='inout_cubic')
    c.key(40, READ, chest=(10, 0, 0), torso=(5, 0, 0), head=(-22, 0, 0), arm_r=(132, 0, 22), arm_l=(132, 0, -22), forearm_r=(40, 0, 0), forearm_l=(40, 0, 0), hand_r=(-30, 0, 0), hand_l=(-30, 0, 0), hips_pos=(0, .4, 0), ease='out_sine')
    c.tremble(.35, 8, 40, bones=('arm_r', 'arm_l', 'chest'))
    c.view('r', [(0, (6.4, -8.6, -10.4), (10, -13, -5), 60), (5, (6.0, -6.9, -11.4), (10.6, -12, -5), 72, 'out_cubic'), (15, (7.0, -3.0, -11.6), (11.4, -10.6, -6.4), FLAT_R, 'inout_cubic'), (40, (7.0, -2.8, -11.6), (11.4, -10.4, -6.4), FLAT_R, 'out_sine')])
    c.view('l', [(0, (-6.4, -8.6, -10.4), (-10, -13, -5), 60), (5, (-6.0, -6.9, -11.4), (-10.6, -12, -5), 72, 'out_cubic'), (15, (-7.0, -3.0, -11.6), (-11.4, -10.6, -6.4), FLAT_R, 'inout_cubic'), (40, (-7.0, -2.8, -11.6), (-11.4, -10.4, -6.4), FLAT_R, 'out_sine')])
    c.cam(rot=[[0, 0, 0, 0], [5, -2.2, 0, 0, 'out_cubic'], [15, 1.6, 0, 0, 'inout_cubic'], [40, 1.8, 0, 0, 'out_sine']])
    return c


OPEN = dict(STAND, hips=(3, 0, 0), hips_pos=(0, 2.6, .3), torso=(5, 0, 0), chest=(9, 0, 0), head=(-14, 0, 0), arm_r=(48, 0, 66), forearm_r=(26, 0, 0), hand_r=(-26, 0, 0), arm_l=(48, 0, -66), forearm_l=(26, 0, 0),
            hand_l=(-26, 0, 0), foot_r=(2.2, 2.2, -.4, -26, 10), foot_l=(-2.0, 1.7, 1.2, -20, -8))


def banjutsu():
    """放り上げ → 両腕を開いて、わずかに宙へ浮く。名が胸へ飛び込むたびに体が受ける"""
    c = Clip('player/banjutsu', 80, loop='hold', mask='auto', fade=(2, 4))
    c.key(0, READ, chest=(10, 0, 0), torso=(5, 0, 0), head=(-22, 0, 0), arm_r=(132, 0, 22), arm_l=(132, 0, -22), forearm_r=(40, 0, 0), forearm_l=(40, 0, 0), hand_r=(-30, 0, 0), hand_l=(-30, 0, 0))
    c.key(1.6, READ, hips_pos=(0, -2.6, .2), hips=(-4, 0, 0), chest=(-10, 0, 0), torso=(-6, 0, 0), head=(-6, 0, 0), arm_r=(104, 0, 20), arm_l=(104, 0, -20), forearm_r=(64, 0, 0), forearm_l=(64, 0, 0), ease='out_quad')
    c.key(4.4, READ, hips_pos=(0, 1.0, 0), hips=(4, 0, 0), chest=(16, 0, 0), torso=(8, 0, 0), head=(-34, 0, 0), arm_r=(176, 0, 14), arm_l=(176, 0, -14), forearm_r=(4, 0, 0), forearm_l=(4, 0, 0), hand_r=(-40, 0, 0), hand_l=(-40, 0, 0), ease='out_expo')
    c.key(12, OPEN, ease='inout_cubic')
    for i in range(6):
        t = 12 + 11.33 * (i + 1)
        k = 1 if i % 2 else -1
        c.key(t, OPEN, hips_pos=(0, 2.6 + .55 * k, .3), chest=(11 + 2.2 * k, 0, 0), arm_r=(48 + 3 * k, 0, 68 + 3 * k), arm_l=(48 + 3 * k, 0, -68 - 3 * k), head=(-14 + 2 * k, 0, 0), ease='inout_sine')
    c.lag(hand_r=.8, hand_l=.8, forearm_r=.4, forearm_l=.4)
    r = [(0, (7.0, -2.8, -11.6), (11.4, -10.4, -6.4), FLAT_R), (1.6, (6.6, -5.4, -11.0), (11, -12, -5), 80, 'out_quad'), (4.4, (6.2, 4.6, -11.6), (11, -4.6, -7), 80, 'out_expo'), (12, (11.4, -6.0, -12.0), (15.6, -13, -5), 70, 'inout_cubic')]
    r += [(12 + 11.33 * (i + 1), (11.4 + .3 * (i % 2), -6.0 + .5 * (1 if i % 2 else -1), -12.0), (15.6, -13, -5), 70, 'inout_sine') for i in range(6)]
    c.view('r', r)
    c.view('l', [(t[0], (-t[1][0], *t[1][1:]), (-t[2][0], *t[2][1:]), *t[3:]) for t in r])
    c.cam(rot=[[0, 1.8, 0, 0], [1.6, -1.4, 0, 0, 'out_quad'], [4.4, 3.4, 0, 0, 'out_expo'], [12, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [4.4, 0, .8, 0, 'out_expo'], [12, 0, .5, 0, 'inout_sine'], [80, 0, .5, 0]])
    return c


def banjutsu_osu():
    """9t: 名を抱き込み、両掌を天へ突き出して「皆伝」を押す → 20t から掌を返し、帰ってくる絵巻を受ける"""
    c = Clip('player/banjutsu_osu', 33, mask='auto', fade=(3, 7))
    c.key(0, OPEN)
    c.key(7.2, OPEN, hips=(-6, 0, 0), hips_pos=(0, .4, .6), torso=(-12, 0, 0), chest=(-18, 0, 0), head=(20, 0, 0), arm_r=(58, 0, -14), forearm_r=(98, 0, 0), arm_l=(58, 0, 14), forearm_l=(98, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0), foot_r=(2.4, .6, -.6, -8, 12), foot_l=(-2.2, .4, 1.4, -6, -8), ease='inout_cubic')
    c.key(9, WIDE, hips=(4, 0, 0), hips_pos=(0, -2.2, 0), torso=(6, 0, 0), chest=(10, 0, 0), head=(-20, 0, 0), arm_r=(138, 0, 14), forearm_r=(4, 0, 0), hand_r=(-64, 0, 0), arm_l=(138, 0, -14), forearm_l=(4, 0, 0), hand_l=(-64, 0, 0), foot_r=(4.2, 0, 1.6, 0, 22), foot_l=(-4.2, 0, -1.8, 0, 14), ease='out_expo')
    c.hold(9, 17, dict(chest=(2, 0, 0), arm_r=(3, 0, 0), arm_l=(3, 0, 0)))
    c.key(23, READ, hips_pos=(0, -.6, 0), chest=(2, 0, 0), head=(-10, 0, 0), arm_r=(78, 0, 18), arm_l=(78, 0, -18), forearm_r=(40, 0, 0), forearm_l=(40, 0, 0), hand_r=(20, 0, 0), hand_l=(20, 0, 0), ease='inout_sine')
    c.key(26, READ, hips_pos=(0, -1.8, 0), chest=(-8, 0, 0), torso=(-5, 0, 0), head=(12, 0, 0), arm_r=(58, 0, 18), arm_l=(58, 0, -18), forearm_r=(46, 0, 0), forearm_l=(46, 0, 0), hand_r=(24, 0, 0), hand_l=(24, 0, 0), ease='out_cubic')
    c.key(33, STANCE, ease='inout_sine')
    c.tremble(.7, 9.5, 15, bones=('arm_r', 'arm_l', 'chest'))
    r = [(0, (11.4, -6.0, -12.0), (15.6, -13, -5), 70), (7.2, (4.4, -7.0, -9.4), (10.0, -12, -4), 50, 'inout_cubic'), (9, (7.4, -4.4, -13.4), (12.0, -11.6, -6.4), 90, 'out_expo'), (17, (7.6, -4.7, -13.2), (12.2, -11.8, -6.2), 90, 'out_sine'),
         (23, (6.6, -4.6, -12.0), (11, -11.6, -5.6), 60, 'inout_sine'), (26, (6.6, -6.4, -11.6), (11, -13, -5), 60, 'out_cubic'), (32, *FP_OFF_R, 'inout_sine')]
    c.view('r', r)
    c.view('l', [*[(t[0], (-t[1][0], *t[1][1:]), (-t[2][0], *t[2][1:]), *t[3:]) for t in r[:-1]], (32, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [7.2, -1.6, 0, 0, 'inout_cubic'], [9, 2.6, 0, 0, 'out_expo'], [17, .6, 0, 0, 'out_sine'], [26, -1.0, 0, 0, 'out_cubic'], [32, 0, 0, 0, 'inout_sine']], pos=[[0, 0, .5, 0], [7.2, 0, -.4, .5, 'inout_cubic'], [9, 0, 0, -1.4, 'out_expo'], [17, 0, 0, -.5, 'out_sine'], [32, 0, 0, 0, 'inout_sine']])
    return c


def inrou_kakageru():
    """印籠を懐から抜き、腕いっぱいに突き出して見せる。押している間はそのまま"""
    c = Clip('player/inrou_kakageru', 40, loop='hold', mask='upper', fade=(2, 5))
    c.key(0, STANCE)
    c.key(2.2, STANCE, chest=(-4, 24, 0), torso=(-2, 12, 0), head=(8, -34, 0), arm_r=(46, 0, -22), forearm_r=(98, 0, 0), arm_l=(10, 0, -16), ease='out_quad')
    c.key(5, WIDE, chest=(4, -30, 0), torso=(3, -14, 0), head=(-4, 44, 0), arm_r=(94, 0, 4), forearm_r=(4, 0, 0), hand_r=(-14, 0, 0), arm_l=(-26, 0, -20), forearm_l=(56, 0, 0), ease='out_expo')
    c.key(40, WIDE, chest=(5, -31, 0), torso=(3, -14, 0), head=(-4, 45, 0), arm_r=(96, 0, 4), forearm_r=(3, 0, 0), hand_r=(-14, 0, 0), arm_l=(-24, 0, -20), forearm_l=(54, 0, 0), ease='out_sine')
    c.view('r', [(0, *FP_R), (2.2, (3.0, -7.0, -8.0), (9, -12, -3), 0, 'out_quad'), (5, (3.6, -7.4, -14.0), (8.8, -10.6, -5.6), 0, 'out_expo'), (40, (3.6, -7.2, -13.9), (8.8, -10.4, -5.6), 0, 'out_sine')])
    c.cam(rot=[[0, 0, 0, 0], [2.2, -.8, .8, 0, 'out_quad'], [5, .8, -.4, 0, 'out_expo'], [40, 0, 0, 0, 'out_sine']])
    return c


def magatama_tomosu():
    """勾玉を目の高さへ掲げ、左の掌をかざして息を吹き込む"""
    c = Clip('player/magatama_tomosu', 18, mask='upper', fade=(2, 5))
    c.key(0, STANCE)
    c.key(4, STANCE, chest=(-3, -6, 0), head=(12, 8, 0), arm_r=(82, 0, -6), forearm_r=(58, 0, 0), arm_l=(66, 0, 10), forearm_l=(84, 0, 0), hand_l=(-30, 0, 0), ease='out_cubic')
    c.key(7, STANCE, chest=(3, -8, 0), head=(4, 10, 0), arm_r=(90, 0, -2), forearm_r=(46, 0, 0), arm_l=(74, 0, -26), forearm_l=(50, 0, 0), hand_l=(-44, 0, 0), ease='out_back')
    c.hold(7, 12)
    c.key(18, STANCE, ease='inout_sine')
    c.view('r', [(0, *FP_R), (4, (3.0, -6.4, -11.6), (8.2, -10.6, -4.8), 20, 'out_cubic'), (7, (3.2, -5.6, -12.2), (8.4, -10, -5.2), 16, 'out_back'), (12, (3.2, -5.8, -12.2), (8.4, -10, -5.2), 16, 'out_sine'), (18, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (4, (-2.6, -4.6, -11.4), (-7.6, -9.8, -5), 60, 'out_cubic'), (7, (-7.4, -5.8, -12.0), (-11.4, -10.8, -5), 78, 'out_back'), (12, (-7.6, -6.4, -12.0), (-11.4, -11, -5), 78, 'out_sine'), (18, *FP_OFF_L, 'inout_sine')])
    return c


def yubinuki_hajiku():
    """指貫を宙へ弾き、落ちてくるのを掌で掴む"""
    c = Clip('player/yubinuki_hajiku', 18, mask='upper', fade=(2, 5))
    c.key(0, STANCE)
    c.key(2.4, STANCE, chest=(-4, -8, 0), head=(14, 10, 0), arm_r=(50, 0, 6), forearm_r=(66, 0, 0), ease='out_quad')
    c.key(4, STANCE, chest=(2, -10, 0), head=(-12, 10, 0), arm_r=(80, 0, 6), forearm_r=(60, 0, 0), hand_r=(24, 0, 0), ease='out_expo')
    c.key(9.6, STANCE, chest=(2, -12, 0), head=(-6, 12, 0), arm_r=(96, 0, 8), forearm_r=(44, 0, 0), ease='inout_sine')
    c.key(11.4, STANCE, chest=(-4, -8, 0), head=(12, 8, 0), arm_r=(62, 0, 2), forearm_r=(74, 0, 0), ease='out_expo')
    c.key(18, STANCE, ease='inout_sine')
    c.view('r', [(0, *FP_R), (2.4, (3.4, -6.2, -11.4), (9, -12, -4), 40, 'out_quad'), (4, (4.0, -5.6, -12.2), (9, -10.4, -5), 40, 'out_expo'), (9.6, (4.2, -5.2, -12.4), (9, -10, -5), 34, 'inout_sine'), (11.4, (4.0, -6.8, -11.8), (9, -11.6, -4.4), 30, 'out_expo'), (18, *FP_OFF_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [4, .7, 0, 0, 'out_expo'], [11.4, -.8, 0, 0, 'out_expo'], [18, 0, 0, 0, 'inout_sine']])
    return c


def keikoba_hirogeru():
    """巻を肩へ引き、低く踏み込んで地を這わせるように放り広げる"""
    c = Clip('player/keikoba_hirogeru', 22, mask='upper', fade=(2, 6))
    c.key(0, STANCE)
    c.key(4, STANCE, hips=(4, -10, 0), hips_pos=(0, -.8, .8), chest=(4, -34, 0), torso=(2, -16, 0), head=(-4, 52, 0), arm_r=(-48, 0, 26), forearm_r=(40, 0, 0), arm_l=(70, 0, -10), forearm_l=(20, 0, 0), ease='out_cubic')
    c.key(7.4, WIDE, hips=(-16, 8, 0), hips_pos=(0, -5.4, -2.0), torso=(-16, 8, 0), chest=(-20, 24, 0), head=(36, -28, 0), arm_r=(78, 0, 2), forearm_r=(4, 0, 0), hand_r=(-30, 0, 0), arm_l=(-30, 0, -34), foot_r=(4.4, 0, 4.4, -20, 24), foot_l=(-4.2, 0, -5.4, 0, 10), ease='out_expo')
    c.hold(7.4, 13, dict(chest=(2, 0, 0), arm_r=(6, 0, 10)))
    c.key(22, STANCE, ease='inout_sine')
    c.view('r', [(0, *FP_R), (4, (10.4, -7.0, -6.4), (13, -12, 1), 60, 'out_cubic'), (7.4, (3.6, -6.8, -14.2), (9, -11.4, -5.6), 84, 'out_expo'), (13, (5.0, -7.2, -13.8), (9.6, -11.8, -5.4), 86, 'out_sine'), (22, *FP_OFF_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [4, .8, 1.2, 0, 'out_cubic'], [7.4, -2.2, -.6, 0, 'out_expo'], [22, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [7.4, 0, -.8, -1.0, 'out_expo'], [22, 0, 0, 0, 'inout_sine']])
    return c


def keikoba_tatamu():
    """前を大きく薙いで、手元へ巻き取る"""
    c = Clip('player/keikoba_tatamu', 20, mask='upper', fade=(2, 6))
    c.key(0, STANCE)
    c.key(3, STANCE, chest=(-4, 30, 0), torso=(-2, 14, 0), head=(6, -40, 0), arm_r=(80, 0, -34), forearm_r=(20, 0, 0), ease='out_cubic')
    c.key(7, STANCE, chest=(-2, -34, 0), torso=(-2, -16, 0), head=(4, 46, 0), arm_r=(84, 0, 52), forearm_r=(8, 0, 0), ease='inout_cubic')
    c.key(11, STANCE, chest=(-6, -12, 0), torso=(-3, -6, 0), head=(12, 16, 0), arm_r=(36, 0, 6), forearm_r=(98, 0, 0), arm_l=(44, 0, 6), forearm_l=(88, 0, 0), ease='inout_cubic')
    c.key(20, STANCE, ease='inout_sine')
    c.view('r', [(0, *FP_R), (3, (-2.4, -5.6, -13.4), (5.4, -11, -5.4), 60, 'out_cubic'), (7, (10.4, -5.4, -12.0), (13.4, -11.4, -4), 60, 'inout_cubic'), (11, (3.6, -6.8, -9.8), (9.6, -12, -3), 50, 'inout_cubic'), (20, *FP_OFF_R, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (8, *FP_OFF_L), (11, (-4.4, -7.2, -10.2), (-10, -12, -3.4), 50, 'out_cubic'), (20, *FP_OFF_L, 'inout_sine')])
    return c


def sunadokei_kaesu():
    """砂時計を天へ掲げ、手首で返す。空が回り切るまで見上げる"""
    c = Clip('player/sunadokei_kaesu', 36, mask='upper', fade=(2, 7))
    c.key(0, STANCE)
    c.key(4, STANCE, chest=(2, -8, 0), head=(4, 10, 0), arm_r=(84, 0, 0), forearm_r=(44, 0, 0), ease='out_cubic')
    c.key(9, STANCE, hips_pos=(0, .2, 0), chest=(9, -14, 0), torso=(5, -6, 0), head=(-26, 18, 0), arm_r=(150, 0, 12), forearm_r=(18, 0, 0), hand_r=(0, 0, 0), arm_l=(6, 0, -18), ease='inout_cubic')
    c.key(26, STANCE, hips_pos=(0, .3, 0), chest=(11, -15, 0), torso=(5, -6, 0), head=(-32, 18, 0), arm_r=(154, 0, 14), forearm_r=(14, 0, 0), arm_l=(4, 0, -20), ease='inout_sine')
    c.key(36, STANCE, ease='inout_sine')
    c.view('r', [(0, *FP_R), (4, (3.8, -6.0, -12.6), (9, -11.4, -5), 10, 'out_cubic'), (9, (6.4, -6.2, -13.4), (11.4, -12.4, -5.8), 6, 'inout_cubic'), (26, (6.5, -5.9, -13.4), (11.4, -12.2, -5.8), 6, 'inout_sine'), (36, *FP_OFF_R, 'inout_sine')])
    return c


def suzu_narasu():
    """神楽鈴を額の前へ掲げ、しゃん、しゃん、しゃんと三度振る"""
    c = Clip('player/suzu_narasu', 26, mask='upper', fade=(2, 7))
    c.key(0, STANCE)
    up = dict(chest=(5, -8, 0), torso=(3, -4, 0), head=(4, 10, 0), arm_r=(118, 0, 4), forearm_r=(40, 0, 0), arm_l=(40, 0, 6), forearm_l=(70, 0, 0))
    dn = dict(up, chest=(-3, -4, 0), arm_r=(92, 0, 0), forearm_r=(48, 0, 0), head=(10, 8, 0))
    c.key(2.6, STANCE, **up, ease='out_cubic')
    for i, t in enumerate((4, 9, 14)):
        c.key(t, STANCE, **dn, ease='out_expo')
        if i < 2:
            c.key(t + 3.2, STANCE, **up, ease='inout_sine')
    c.hold(14, 18, dict(arm_r=(-3, 0, 0)))
    c.key(26, STANCE, ease='inout_sine')
    v = [(0, *FP_R), (2.6, (3.6, -2.6, -11.0), (9, -9.8, -4.6), -10, 'out_cubic')]
    for i, t in enumerate((4, 9, 14)):
        v.append((t, (3.4, -6.2, -13.0), (8.8, -11.4, -5.4), 16, 'out_expo'))
        if i < 2:
            v.append((t + 3.2, (3.6, -3.8, -11.8), (9, -10.2, -5), -6, 'inout_sine'))
    c.view('r', v + [(18, (3.4, -6.4, -12.9), (8.8, -11.6, -5.4), 16, 'out_sine'), (26, *FP_OFF_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [2.6, .4, 0, 0, 'out_cubic'], [4, -.7, 0, 0, 'out_expo'], [7.2, .2, 0, 0, 'inout_sine'], [9, -.6, 0, 0, 'out_expo'], [12.2, .2, 0, 0, 'inout_sine'], [14, -.8, 0, 0, 'out_expo'], [26, 0, 0, 0, 'inout_sine']])
    return c


def suzu_harau():
    """鈴を左の肩から右へ、祓うように大きく一閃"""
    c = Clip('player/suzu_harau', 22, mask='upper', fade=(2, 7))
    c.key(0, STANCE)
    c.key(2.6, STANCE, chest=(-4, 34, 0), torso=(-2, 16, 0), head=(6, -44, 0), arm_r=(96, 0, -44), forearm_r=(60, 0, 0), ease='out_cubic')
    c.key(4.2, WIDE, chest=(0, -40, 0), torso=(0, -18, 0), head=(0, 54, 0), arm_r=(88, 0, 62), forearm_r=(4, 0, 0), arm_l=(-10, 0, -40), ease='out_expo')
    c.hold(4.2, 12, dict(arm_r=(2, 0, 4), chest=(0, -3, 0)))
    c.key(22, STANCE, ease='inout_sine')
    c.view('r', [(0, *FP_R), (2.6, (-3.4, -3.6, -11.6), (5.2, -9.6, -5), -20, 'out_cubic'), (4.2, (10.8, -4.4, -12.6), (13.8, -11, -4), 30, 'out_expo'), (12, (11.2, -4.8, -12.2), (14, -11.4, -4), 32, 'out_sine'), (22, *FP_OFF_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [2.6, 0, 1.0, 0, 'out_cubic'], [4.2, 0, -1.8, .6, 'out_expo'], [22, 0, 0, 0, 'inout_sine']])
    return c


def hake_nuru():
    """目の前の見えない紙へ、右へ左へ大きく刷毛を引く"""
    c = Clip('player/hake_nuru', 32, loop='loop', mask='upper', fade=(3, 5))
    a = dict(STANCE, chest=(-2, 22, 0), torso=(-2, 10, 0), head=(6, -26, 0), arm_r=(98, 0, -30), forearm_r=(20, 0, 0), arm_l=(14, 0, -20), forearm_l=(40, 0, 0))
    b = dict(STANCE, chest=(0, -28, 0), torso=(0, -12, 0), head=(4, 32, 0), arm_r=(86, 0, 40), forearm_r=(12, 0, 0), arm_l=(10, 0, -24), forearm_l=(40, 0, 0))
    c.key(0, a)
    c.key(16, b, ease='inout_sine')
    c.key(32, a, ease='inout_sine')
    c.lag(hand_r=1.0)
    c.view('r', [(0, (-3.6, -4.8, -13.4), (4.8, -10.6, -5.4), 0), (16, (9.4, -5.6, -13.0), (13, -11.4, -4.6), 0, 'inout_sine'), (32, (-3.6, -4.8, -13.4), (4.8, -10.6, -5.4), 0, 'inout_sine')])
    return c


def hake_owari():
    """最後のひと刷毛を頭上から真下へ。自分ごと白く塗る"""
    c = Clip('player/hake_owari', 24, mask='upper', fade=(3, 8))
    c.key(0, STANCE)
    c.key(3.4, STANCE, chest=(12, -10, 0), torso=(6, -4, 0), head=(-14, 10, 0), arm_r=(168, 0, 8), forearm_r=(30, 0, 0), ease='out_cubic')
    c.key(6, WIDE, chest=(-22, 4, 0), torso=(-14, 2, 0), head=(26, -4, 0), arm_r=(40, 0, 4), forearm_r=(8, 0, 0), arm_l=(-20, 0, -24), ease='out_expo')
    c.hold(6, 13, dict(chest=(4, 0, 0)))
    c.key(24, STANCE, ease='inout_sine')
    c.view('r', [(0, *FP_R), (3.4, (3.0, 4.8, -11.2), (9, -4, -5), 0, 'out_cubic'), (6, (2.6, -8.4, -13.0), (8.6, -12, -5), 20, 'out_expo'), (13, (2.6, -8.8, -12.8), (8.6, -12.2, -5), 20, 'out_sine'), (24, *FP_OFF_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [3.4, 1.6, 0, 0, 'out_cubic'], [6, -2.2, 0, 0, 'out_expo'], [24, 0, 0, 0, 'inout_sine']])
    return c


def fue_fuku():
    """笛を口もとへ運び、胸を張って息を溜め、前のめりに吹き鳴らす"""
    c = Clip('player/fue_fuku', 36, mask='upper', fade=(2, 7))
    c.key(0, STANCE)
    c.key(4, STANCE, hips_pos=(0, .2, .4), chest=(9, -6, 0), torso=(5, -3, 0), head=(-10, 8, 0), arm_r=(98, 0, -30), forearm_r=(98, 0, 0), arm_l=(12, 0, -16), forearm_l=(30, 0, 0), ease='out_cubic')
    c.key(7, STANCE, hips_pos=(0, -.4, -.6), chest=(-9, -4, 0), torso=(-5, -2, 0), head=(6, 5, 0), arm_r=(108, 0, -32), forearm_r=(92, 0, 0), arm_l=(-10, 0, -34), forearm_l=(20, 0, 0), ease='out_expo')
    c.key(25, STANCE, hips_pos=(0, -.3, -.5), chest=(-6, -5, 0), torso=(-4, -2, 0), head=(2, 6, 0), arm_r=(110, 0, -32), forearm_r=(92, 0, 0), arm_l=(-8, 0, -30), forearm_l=(22, 0, 0), ease='inout_sine')
    c.key(36, STANCE, ease='inout_sine')
    c.view('r', [(0, *FP_R), (4, (2.2, -5.4, -9.6), (8.4, -10.6, -3.8), 14, 'out_cubic'), (7, (1.6, -5.2, -9.4), (8.0, -10.4, -3.6), 8, 'out_expo'), (25, (1.7, -5.4, -9.4), (8.0, -10.6, -3.6), 8, 'inout_sine'), (36, *FP_OFF_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [4, .9, 0, 0, 'out_cubic'], [7, -1.0, 0, 0, 'out_expo'], [25, -.6, 0, 0, 'inout_sine'], [36, 0, 0, 0, 'inout_sine']])
    return c


def clips():
    return {c.path: c for c in (f() for f in (banjutsu_kamae, banjutsu, banjutsu_osu, inrou_kakageru, magatama_tomosu, yubinuki_hajiku, keikoba_hirogeru, keikoba_tatamu,
                                               sunadokei_kaesu, suzu_narasu, suzu_harau, hake_nuru, hake_owari, fue_fuku))}
