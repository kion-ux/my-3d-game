"""定番の型20術だけの動き。時刻は Java の定数（jutsu/pack/teiban）と合わせる"""
import math

from .clips_cast import FP_SEAL_L, FP_SEAL_R, cast
from .clips_kamae import BASE, END, off
from .poses import *

R, L = {}, {}
SORA = dict(footw_r=0, footw_l=0)
JI = dict(footw_r=1, footw_l=1)
YOKO_TE = dict(aimw_r=1, aimw_l=1)


def fp(c, side, *keys):
    """一人称の腕。左腕は見たままの x（左が負）で書く。同じ腕に続けて呼ぶと、前の鍵の後ろへ足す"""
    d = c.__dict__.setdefault('_fp_teiban', {'r': [], 'l': []})
    for k in keys:
        if side == 'l' and tuple(k[1]) == tuple(off(0)[1]):  # しまう時の置き場だけは右腕の値で来る
            k = _kagami(k)
        d[side].append(tuple(k))
    d[side].sort(key=lambda k: k[0])
    return c.view(side, list(d[side]))


def _kagami(k):
    return (k[0], (-k[1][0], *k[1][1:]), (-k[2][0], *k[2][1:]), *k[3:])


def both(c, keys):
    """一人称の両腕を左右対称に打つ。keys=[(t, 手首, 肘, ひねり, 補間)]"""
    fp(c, 'r', *keys)
    fp(c, 'l', *[_kagami(k) for k in keys])


# ================================================================ 変化・狸の葉
HAPPA = dict(BASE, hips=(-3, -14, 0), hips_pos=(0, -2.2, .4), torso=(-4, -4, 0), chest=(-3, -8, 0), foot_r=(3.0, 0, 2.4, 0, 28), foot_l=(-2.6, 0, -3.0, 0, 6), knee_r=12, knee_l=10)


def henge():
    """右手の葉を額へ「ぺたり」(4) → 肩をすくめて溜め(8) → とんぼを切る。逆さの頂(12)で化ける。(あとは化けなかった時の着地)"""
    c = cast('jutsu_henge', 34, mask='full', fade=(1, 5))
    c.key(0, HAPPA, aim_r=(.30, -.30, -1), forearm_r=(40, 0, 0), aim_l=(-.30, -.45, -1), forearm_l=(40, 0, 0), **JI)
    c.key(2.4, HAPPA, aim_r=(.62, .30, -.80), forearm_r=(70, 0, 0), aim_l=(-.24, -.85, -.30), forearm_l=(30, 0, 0), chest=(2, -18, 0), look=(6, -6, 0), ease='inout_sine')
    # ぺたり: 顔を少し上げて、額で葉を受ける
    c.key(4, HAPPA, aim_r=(.24, .62, -.78), forearm_r=(112, 0, 0), elbow_r=36, aim_l=(-.24, -.90, -.20), forearm_l=(26, 0, 0), chest=(5, -4, 0), look=(12, 0, 0), ease='out_back')
    c.key(5.4, HAPPA, aim_r=(.34, .56, -.76), forearm_r=(104, 0, 0), elbow_r=36, aim_l=(-.24, -.92, -.16), forearm_l=(24, 0, 0), chest=(3, -5, 0), look=(2, 0, 7), ease='inout_sine')
    # 溜め: 肩をすくめ、両手は胸の前で狸の手に
    TAME = dict(BASE, hips=(-26, 0, 0), hips_pos=(0, -6.8, 1.0), torso=(-16, 0, 0), chest=(-14, 0, 0), look=(-8, 0, 0), foot_r=(2.8, 0, 2.0, 0, 18), foot_l=(-2.8, 0, -1.2, 0, 12), knee_r=20, knee_l=20,
                aim_r=(.44, -.50, .70), forearm_r=(20, 0, 0), elbow_r=0, aim_l=(-.44, -.50, .70), forearm_l=(20, 0, 0))
    c.key(8, TAME, **JI, ease='inout_sine')
    MARU = dict(torso=(-26, 0, 0), chest=(-22, 0, 0), look=(0, 0, 0), lookw=0, aimw_r=0, aimw_l=0, arm_r=(70, 0, -10), forearm_r=(76, 0, 0), arm_l=(70, 0, 10), forearm_l=(76, 0, 0), leg_r=(98, 0, 6), shin_r=(-118, 0, 0), leg_l=(92, 0, -6), shin_l=(-112, 0, 0), **SORA)
    c.key(9.6, TAME, hips=(-70, 0, 0), hips_pos=(0, 5, -.6), torso=(-10, 0, 0), chest=(-10, 0, 0), leg_r=(20, 0, 5), shin_r=(-50, 0, 0), leg_l=(4, 0, -5), shin_l=(-30, 0, 0), aim_r=(.2, .8, -.8), aim_l=(-.2, .8, -.8), **SORA, ease='out_quad')
    c.key(12, dict(BASE, **MARU), hips=(-190, 0, 0), hips_pos=(0, 13, -1.0), ease='linear')
    c.key(15, dict(BASE, **MARU), hips=(-310, 0, 0), hips_pos=(0, 6, -1.0), ease='linear')
    c.key(17.4, BASE, hips=(-384, 0, 0), hips_pos=(0, -7.0, .4), torso=(-14, 0, 0), chest=(-14, 0, 0), look=(4, 0, 0), foot_r=(3.4, 0, 2.6, 0, 26), foot_l=(-3.2, 0, -2.0, 0, 14), knee_r=26, knee_l=22, aim_r=(.62, -.62, -.10), forearm_r=(24, 0, 0), aim_l=(-.62, -.62, -.10), forearm_l=(24, 0, 0),
          leg_r=(60, 0, 5), shin_r=(-80, 0, 0), leg_l=(50, 0, -5), shin_l=(-70, 0, 0), **JI, ease='out_quad')
    c.key(23, BASE, hips=(-376, 0, 0), hips_pos=(0, -5.0, .4), torso=(-8, 0, 0), chest=(-8, 0, 0), look=(2, 0, 0), foot_r=(3.4, 0, 2.6, 0, 26), foot_l=(-3.2, 0, -2.0, 0, 14), knee_r=20, knee_l=18, aim_r=(.5, -.75, -.30), forearm_r=(30, 0, 0), aim_l=(-.5, -.75, -.30), forearm_l=(30, 0, 0), leg_r=(40, 0, 5), shin_r=(-60, 0, 0), leg_l=(30, 0, -5), shin_l=(-50, 0, 0), ease='inout_sine')
    e = dict(END)
    e['hips'] = (END['hips'][0] - 360, END['hips'][1], END['hips'][2])
    c.key(34, e, foot_r=(3.2, 0, 2.6, 0, 28), foot_l=(-2.8, 0, -2.6, 0, 6), leg_r=(0, 0, 0), shin_r=(0, 0, 0), leg_l=(0, 0, 0), shin_l=(0, 0, 0), lookw=1, ease='inout_sine')
    fp(c, 'r', (0, *FP_SEAL_R), (2.4, (6.4, -2.6, -11.6), (11.6, -11, -4.6), -40, 'inout_sine'), (4, (2.4, 5.2, -9.6), (10.8, -4.6, -5), -60, 'out_back'), (5.4, (2.8, 4.6, -9.8), (11, -5.2, -5), -60, 'inout_sine'), (8, (7.2, -8.4, -10.6), (11.6, -15, -4), 60, 'inout_sine'), (10, (4.0, -3.6, -11), (10, -11, -5), 80, 'out_quad'), off(13))
    fp(c, 'l', (0, *FP_SEAL_L), (3, (-7.4, -9.0, -10.4), (-11.6, -15.6, -4), 40, 'inout_sine'), (8, (-7.2, -8.4, -10.6), (-11.6, -15, -4), 60, 'inout_sine'), (10, (-4.0, -3.6, -11), (-10, -11, -5), 80, 'out_quad'), off(13))
    c.cam(rot=[[0, 0, 0, 0], [4, 2.6, 0, 0, 'out_cubic'], [8, -2.8, 0, 0, 'inout_sine'], [12, 3, 0, 0, 'in_quad'], [16, 0, 0, 0, 'out_quad']])
    c.ev([3.9, 'sound:ninpo.henge.petari'], [8.6, 'sound:taijutsu.whoosh_light'])
    return c


def henge_toku():
    """煙から丸まって転がり出て(0〜5)、片膝で止まり、頭の葉を払ってから立つ(20)。"""
    c = cast('jutsu_henge_toku', 30, mask='full', fade=(0, 5))
    MARU = dict(BASE, torso=(-26, 0, 0), chest=(-22, 0, 0), lookw=0, aimw_r=0, aimw_l=0, arm_r=(70, 0, -10), forearm_r=(76, 0, 0), arm_l=(70, 0, 10), forearm_l=(76, 0, 0), leg_r=(98, 0, 6), shin_r=(-118, 0, 0), leg_l=(92, 0, -6), shin_l=(-112, 0, 0), **SORA)
    c.key(0, MARU, hips=(180, 0, 0), hips_pos=(0, 7, 0))
    c.key(3, MARU, hips=(60, 0, 0), hips_pos=(0, 5, -.6), ease='linear')
    HIZA = dict(BASE, hips=(-14, -22, 0), hips_pos=(0, -8.4, .6), torso=(-14, -6, 0), chest=(-12, -10, 0), look=(4, 0, 0), foot_r=(3.6, 0, 6.2, -50, 26), foot_l=(-3.2, 0, -4.0, 0, 10), knee_r=20, knee_l=24, leg_r=(20, 0, 5), shin_r=(-100, 0, 0), leg_l=(80, 0, -5), shin_l=(-90, 0, 0), lookw=1, aimw_r=1, aimw_l=1,
                arm_r=(20, 0, 10), arm_l=(20, 0, -10), forearm_r=(20, 0, 0), forearm_l=(40, 0, 0), aim_r=(.70, -.70, .10), aim_l=(-.30, -.80, -.62), **JI)
    c.key(6, HIZA, ease='out_quad')
    c.key(11, HIZA, hips_pos=(0, -7.6, .4), chest=(-6, -8, 0), look=(8, 0, 0), ease='inout_sine')
    # 額の葉を、指で払う
    c.key(14, HIZA, hips_pos=(0, -7.0, .4), chest=(-2, 4, 0), look=(4, 0, -5), aim_r=(.14, .60, -.80), forearm_r=(100, 0, 0), elbow_r=30, ease='out_cubic')
    c.key(16.4, HIZA, hips_pos=(0, -6.6, .4), chest=(-2, -14, 0), look=(4, 0, 4), aim_r=(.90, .36, -.60), forearm_r=(24, 0, 0), ease='out_quad')
    c.key(30, END, foot_r=(3.2, 0, 3.4, 0, 30), foot_l=(-2.8, 0, -3.6, 0, 6), leg_r=(0, 0, 0), shin_r=(0, 0, 0), leg_l=(0, 0, 0), shin_l=(0, 0, 0), arm_r=END['arm_r'], arm_l=END['arm_l'], lookw=1, ease='inout_sine')
    fp(c, 'r', (0, (4, -5, -10), (10, -12, -4), 60), (6, (9.6, -8.2, -10), (13.4, -15, -3), 60, 'out_quad'), (11, (9.4, -8.6, -10), (13.4, -15.4, -3), 60, 'inout_sine'), (14, (3.0, 2.6, -10.2), (11, -6.4, -5), -40, 'out_cubic'), (16.4, (11.4, 1.2, -11), (15, -7.4, -5), -20, 'out_quad'), off(23))
    fp(c, 'l', (0, (-4, -5, -10), (-10, -12, -4), 60), (6, (-5.4, -9.4, -11), (-10.4, -16, -4), 80, 'out_quad'), (14, (-5.8, -10.2, -10.8), (-10.6, -16.6, -4), 80, 'inout_sine'), off(23))
    c.cam(rot=[[0, -3, 0, 0], [6, 1.6, 0, 0, 'out_quad'], [14, 0, 0, 0, 'inout_sine']])
    return c


# ================================================================ 鼠算・千人分身
#   拍子木の拍(Java の BAI)= 6 13 19 24 28、号令 = 38、締めは別のクリップ
def nezumizan():
    """胸の前で合掌(3)。拍ごとに肩から「ずるり」と右へ左へ抜けかけては戻る。大きく振りかぶり(34)、腕を前へ薙いで号令(38)。指したまま前のめりで見送る。"""
    c = cast('jutsu_nezumizan', 68, mask='full', fade=(1, 5))
    GA = dict(BASE, hips=(-6, 0, 0), hips_pos=(0, -4.6, -.4), torso=(-8, 0, 0), chest=(-10, 0, 0), look=(-6, 0, 0), foot_r=(4.4, 0, .8, 0, 26), foot_l=(-4.4, 0, -.8, 0, 20), knee_r=20, knee_l=20,
              aim_r=(-.50, .06, -1), forearm_r=(70, 0, 0), elbow_r=30, aim_l=(.50, .06, -1), forearm_l=(70, 0, 0), elbow_l=30, **JI)
    c.key(0, GA, hips_pos=(0, -2, .8), chest=(8, 0, 0), look=(4, 0, 0), aim_r=(.80, .10, -.60), aim_l=(-.80, .10, -.60))
    c.key(1.6, GA, hips_pos=(0, -1.6, 1.4), chest=(16, 0, 0), torso=(6, 0, 0), look=(8, 0, 0), aim_r=(1, .40, -.10), aim_l=(-1, .40, -.10), forearm_r=(40, 0, 0), forearm_l=(40, 0, 0), ease='out_quad')
    c.key(3, GA, ease='in_quad')
    # 拍: 体が一拍ごとに横へ抜け、合わせた手だけが芯に残る。間が詰まるほど小さく速く
    for i, t in enumerate((6, 13, 19, 24, 28)):
        g, w = (1, -1)[i % 2], (1.0, .85, .7, .6, .55)[i]
        c.key(t - .9, GA, hips_pos=(-g * 1.4 * w, -4.0, -.4), chest=(-6, 0, -g * 4 * w), ease='inout_sine')
        c.key(t + .8, GA, hips_pos=(g * 3.6 * w, -5.8, -.5), hips=(-6, g * 10 * w, g * 7 * w), chest=(-12, g * 8 * w, g * 8 * w), look=(-6, -g * 6 * w, -g * 6 * w), ease='out_expo')
        c.key(t + 3.2, GA, hips_pos=(g * .8 * w, -4.4, -.4), chest=(-9, 0, g * 2 * w), look=(-4, 0, 0), ease='inout_sine')
    c.key(34, GA, hips=(6, 26, 0), hips_pos=(.6, -1.4, 2.4), torso=(8, 14, 0), chest=(14, 24, 0), look=(4, 0, 0), foot_r=(4.4, 0, 3.6, 0, 40), foot_l=(-3.4, 0, -2.6, 0, 8), aim_r=(.50, 1, .50), forearm_r=(34, 0, 0), elbow_r=0, aim_l=(-.30, .20, -1), forearm_l=(50, 0, 0), elbow_l=0, ease='inout_sine')
    YUKE = dict(BASE, hips=(-26, -34, 0), hips_pos=(-.4, -5.6, -4.4), torso=(-14, -12, 0), chest=(-14, -18, 0), look=(0, 0, 0), foot_r=(3.4, 0, 6.6, -34, 40), foot_l=(-3.0, 0, -8.6, 0, 4), knee_l=16, aim_r=(-.06, .12, -1), forearm_r=(4, 0, 0), aim_l=(-.70, -.40, .80), forearm_l=(26, 0, 0), **JI)
    c.key(37.8, YUKE, ease='out_expo')
    c.key(40, YUKE, hips_pos=(-.4, -6.0, -5.0), aim_r=(-.04, .02, -1), ease='out_quad')
    c.key(56, YUKE, hips_pos=(-.4, -5.4, -4.6), chest=(-11, -16, 0), look=(2, 0, 0), ease='inout_sine')
    c.key(68, END, foot_r=(3.2, 0, 3.4, 0, 30), foot_l=(-2.8, 0, -3.8, 0, 6), ease='inout_sine')
    c.tremble(.7, 4, 33, bones=('chest', 'arm_r', 'arm_l'))
    both(c, [(0, *FP_SEAL_R), (1.6, (11.4, -3.0, -10), (15, -9, -2.6), -8, 'out_quad'), (3, (2.4, -7.2, -11.4), (9.4, -12.6, -4.8), 0, 'in_quad'), (6, (3.0, -7.0, -11.4), (10, -12.4, -4.8), 0, 'inout_sine'), (28.8, (2.4, -7.4, -11.4), (9.4, -12.8, -4.8), 0, 'inout_sine')])
    fp(c, 'r', (34, (10.4, 1.8, -8.6), (14, -6.6, -2), 0, 'inout_sine'), (37.8, (5.2, -5.0, -15.4), (9.6, -11.4, -5.0), 60, 'out_expo'), (56, (5.6, -5.8, -15.0), (10, -12.0, -5.0), 62, 'inout_sine'), off(67))
    fp(c, 'l', (34, (-6.4, -8.4, -10.6), (-11, -14.6, -4), 40, 'inout_sine'), off(38, 'out_quad'))
    c.cam(rot=[[0, 0, 0, 0], [1.6, 1.6, 0, 0, 'out_quad'], [3, -1.8, 0, 0, 'in_quad'], [6.8, 0, 0, 2.2, 'out_quad'], [13.8, 0, 0, -2.0, 'out_quad'], [19.8, 0, 0, 1.6, 'out_quad'], [24.8, 0, 0, -1.4, 'out_quad'], [28.8, 0, 0, 1.2, 'out_quad'], [34, 3.0, 0, 0, 'inout_sine'], [38, -2.6, 0, 0, 'out_expo'], [46, 0, 0, 0, 'inout_sine']])
    c.ev([2.9, 'sound:ninpo.nezumizan.gasshou'], [36.6, 'sound:taijutsu.whoosh_heavy'])
    return c


def nezumizan_shime():
    """算盤の上から玉を蹴り落として降る。膝を抱えて溜め(0〜4)、踵を真下へ突き落とす(8)。着いたら玉の雨の中で低く残心(8〜20)、両手を払って「ご破算」。"""
    c = cast('jutsu_nezumizan_shime', 40, mask='full', fade=(0, 6))
    MARU = dict(BASE, hips=(-14, -10, 0), hips_pos=(0, 2, 0), torso=(-14, 0, 0), chest=(-16, 0, 0), look=(-34, 0, 0), leg_r=(104, 0, 6), shin_r=(-112, 0, 0), leg_l=(64, 0, -6), shin_l=(-96, 0, 0), aim_r=(.90, .60, .10), forearm_r=(30, 0, 0), aim_l=(-.90, .60, .10), forearm_l=(30, 0, 0), **SORA)
    c.key(0, MARU)
    c.key(4, MARU, hips=(-20, -14, 0), hips_pos=(0, 4, 0), leg_r=(122, 0, 6), shin_r=(-128, 0, 0), aim_r=(.70, 1, .20), aim_l=(-.70, 1, .20), ease='inout_sine')
    c.key(7.2, MARU, hips=(10, -8, 0), hips_pos=(0, 1, 0), torso=(4, 0, 0), chest=(4, 0, 0), look=(-46, 0, 0), leg_r=(16, 0, 3), shin_r=(-2, 0, 0), leg_l=(70, 0, -6), shin_l=(-118, 0, 0), aim_r=(.80, .90, .40), aim_l=(-.80, .90, .40), ease='in_quad')
    DON = dict(BASE, hips=(-24, -20, 0), hips_pos=(0, -9.0, 0), torso=(-18, -6, 0), chest=(-18, -8, 0), look=(-10, 0, 0), foot_r=(3.6, 0, -4.6, 0, 20), foot_l=(-4.0, 0, 5.2, -40, 14), knee_r=26, knee_l=26, leg_r=(90, 0, 4), shin_r=(-100, 0, 0), leg_l=(20, 0, -6), shin_l=(-110, 0, 0), aim_r=(.80, -.50, -.30), forearm_r=(20, 0, 0), aim_l=(-.80, -.40, .50), forearm_l=(20, 0, 0), **JI)
    c.key(8.4, DON, ease='out_expo')
    c.key(10, DON, hips_pos=(0, -9.8, 0), chest=(-24, -8, 0), ease='out_quad')
    c.key(18, DON, hips_pos=(0, -8.4, 0), chest=(-14, -8, 0), look=(-4, 0, 0), ease='inout_sine')
    # ご破算: 右手で、宙の玉をひと払い
    c.key(21, DON, hips=(-14, -40, 0), hips_pos=(0, -7.0, 0), chest=(-10, -24, 0), look=(0, 0, 0), aim_r=(-.80, .10, -.90), forearm_r=(50, 0, 0), aim_l=(-.60, -.70, .40), ease='inout_sine')
    c.key(24.4, DON, hips=(-8, 6, 0), hips_pos=(0, -5.4, 0), chest=(-4, 26, 0), look=(2, 0, 0), aim_r=(1, .10, -.40), forearm_r=(4, 0, 0), aim_l=(-.60, -.70, .40), ease='out_expo')
    c.key(30, DON, hips=(-7, 4, 0), hips_pos=(0, -4.8, 0), chest=(-4, 22, 0), look=(2, 0, 0), aim_r=(1, 0, -.36), forearm_r=(8, 0, 0), aim_l=(-.56, -.74, .30), ease='inout_sine')
    c.key(40, END, foot_r=(3.2, 0, 3.0, 0, 30), foot_l=(-2.8, 0, -3.4, 0, 6), leg_r=(0, 0, 0), shin_r=(0, 0, 0), leg_l=(0, 0, 0), shin_l=(0, 0, 0), ease='inout_sine')
    fp(c, 'r', (0, (10, 2, -10), (14, -6, -3), -10), (4, (10.6, 4.4, -10), (14.4, -4, -3), -20, 'inout_sine'), (8.4, (9.6, -8.6, -10.4), (13.4, -15.4, -3.4), 50, 'out_expo'), (18, (9.6, -8.2, -10.4), (13.4, -15, -3.4), 50, 'inout_sine'), (21, (-1.6, -5.0, -12.4), (7.4, -11, -5), 80, 'inout_sine'), (24.4, (12.8, -4.6, -12), (15.4, -10.8, -4), 60, 'out_expo'), off(36))
    fp(c, 'l', (0, (-10, 2, -10), (-14, -6, -3), -10), (4, (-10.6, 4.4, -10), (-14.4, -4, -3), -20, 'inout_sine'), (8.4, (-9.8, -9.0, -10.2), (-13.6, -15.8, -3.4), 50, 'out_expo'), off(24))
    c.cam(rot=[[0, 0, 0, 0], [4, 2, 0, 0, 'inout_sine'], [8.4, -4.4, 0, 0, 'out_expo'], [12, 1.0, 0, 0, 'out_quad'], [24.4, 0, 0, -1.6, 'out_expo'], [32, 0, 0, 0, 'inout_sine']])
    c.ev([7.8, 'fx:core/step_dust@root'], [22, 'sound:taijutsu.whoosh_light'])
    return c


def _kamae(name, k, d):
    """分身の構え。息をする輪"""
    c = cast(name, 28, 'loop', mask='full', fade=(3, 3))
    c.key(0, k)
    c.set(14, 'inout_sine', **d)
    c.key(28, k, ease='inout_sine')
    return c


def nezumi_a():
    """虎: 片手を地に、尻を高く"""
    k = dict(BASE, hips=(-58, 0, 0), hips_pos=(0, -7.4, 0), torso=(-14, 0, 0), chest=(-8, 0, 0), look=(-4, 0, 0), foot_r=(4.4, 0, 3.6, -30, 24), foot_l=(-4.0, 0, -2.6, 0, 18), knee_r=30, knee_l=30, aim_r=(.30, -1, -.40), forearm_r=(8, 0, 0), aim_l=(-.80, -.10, .90), forearm_l=(20, 0, 0), **JI)
    return _kamae('jutsu_nezumi_a', k, dict(hips_pos=(0, -8.1, -.3), aim_l=(-.80, .06, .90)))


def nezumi_b():
    """鶴: 片足で立ち、腕を翼に"""
    k = dict(BASE, hips=(0, -20, 0), hips_pos=(.6, -.6, 0), torso=(2, 0, 0), chest=(4, -4, 0), look=(-6, 0, 0), foot_r=(.6, 0, .4, 0, 16), footw_l=0, leg_l=(88, 0, -8), shin_l=(-92, 0, 0), aim_r=(1, .50, -.30), forearm_r=(26, 0, 0), aim_l=(-1, .50, -.30), forearm_l=(26, 0, 0), knee_r=10, footw_r=1, aimw_r=1, aimw_l=1)
    k.pop('footw_r')
    k['footw_r'] = 1
    return _kamae('jutsu_nezumi_b', k, dict(hips_pos=(.6, -1.3, 0), aim_r=(1, .30, -.30), aim_l=(-1, .30, -.30)))


def nezumi_c():
    """仁王: 腕を組んで胸を張る"""
    k = dict(BASE, hips=(3, 0, 0), hips_pos=(0, -1.2, 0), torso=(4, 0, 0), chest=(6, 0, 0), look=(-8, 0, 0), foot_r=(4.0, 0, .6, 0, 26), foot_l=(-4.0, 0, .6, 0, 26), knee_r=14, knee_l=14, aim_r=(-1, .10, -.62), forearm_r=(96, 0, 0), elbow_r=30, aim_l=(1, -.04, -.62), forearm_l=(96, 0, 0), elbow_l=30, **JI)
    return _kamae('jutsu_nezumi_c', k, dict(chest=(9, 0, 0), hips_pos=(0, -1.5, 0)))


def nezumi_d():
    """見得: 大きく腰を割り、片腕を天へ"""
    k = dict(BASE, hips=(-6, 30, 0), hips_pos=(0, -5.4, 0), torso=(-4, 8, 0), chest=(-2, 10, 0), look=(0, 0, -7), foot_r=(6.0, 0, -2.0, 0, 44), foot_l=(-6.0, 0, 2.4, 0, 40), knee_r=26, knee_l=26, aim_r=(.40, 1, -.20), forearm_r=(30, 0, 0), aim_l=(-.70, -.10, -1), forearm_l=(8, 0, 0), **JI)
    return _kamae('jutsu_nezumi_d', k, dict(hips_pos=(0, -6.1, 0), aim_r=(.46, 1, -.12), aim_l=(-.70, -.20, -1)))


# ================================================================ 畳返し
def tatamigaeshi():
    """右腕を頭の後ろまで振りかぶり(2.4)、片膝をついて床をばちんと叩く(4)。畳が起きる勢いに合わせて顔を上げ、左腕で風をよける(8〜14)。"""
    c = cast('jutsu_tatamigaeshi', 30, mask='full', fade=(.6, 6))
    c.key(0, BASE, hips=(0, -14, 0), hips_pos=(0, -2, .8), chest=(4, -10, 0), look=(0, 0, 0), foot_r=(3.4, 0, 4.0, 0, 30), foot_l=(-3.0, 0, -3.2, 0, 8), aim_r=(.5, .5, .3), aim_l=(-.4, .1, -1), **JI)
    c.key(2.2, BASE, hips=(10, 26, 0), hips_pos=(.4, -.8, 2.4), torso=(8, 12, 0), chest=(14, 20, 0), look=(-6, 0, 0), foot_r=(3.8, 0, 4.4, 0, 40), foot_l=(-3.2, 3.0, -4.0, 14, 6), aim_r=(.30, 1, .56), forearm_r=(60, 0, 0), aim_l=(-.30, .16, -1), forearm_l=(18, 0, 0), knee_l=10, ease='out_quad', **JI)
    TA = dict(BASE, hips=(-42, -26, 0), hips_pos=(0, -8.2, -3.2), torso=(-22, -8, 0), chest=(-20, -12, 0), look=(-24, 0, 0), foot_r=(3.4, 0, 6.8, -46, 26), foot_l=(-3.6, 0, -6.8, 0, 6), knee_r=22, knee_l=26, aim_r=(.05, -1, -.52), forearm_r=(6, 0, 0), aim_l=(-.80, .10, .70), forearm_l=(34, 0, 0), **JI)
    c.key(4, TA, ease='in_quad')
    c.key(5.2, TA, hips_pos=(0, -8.8, -3.6), chest=(-26, -12, 0), ease='out_quad')
    UKE = dict(TA, hips=(-26, -30, 0), hips_pos=(0, -7.6, -1.4), torso=(-12, -8, 0), chest=(-8, -14, 0), look=(4, 0, 0), aim_r=(.16, -1, -.50), aim_l=(-.10, .26, -1), forearm_l=(66, 0, 0))
    c.key(10, UKE, ease='out_quad')
    c.key(18, UKE, hips_pos=(0, -7.2, -1.2), look=(6, 0, 0), aim_l=(-.10, .18, -1), ease='inout_sine')
    c.key(30, END, foot_r=(3.2, 0, 3.4, 0, 30), foot_l=(-2.8, 0, -3.8, 0, 6), ease='inout_sine')
    c.tremble(1.0, 4.4, 8, bones=('chest', 'arm_r', 'head'))
    fp(c, 'r', (0, (9, -3, -10), (13, -10, -3), 0), (2.2, (10.6, 3.6, -8), (14.6, -4, -1), -30, 'out_quad'), (4, (3.0, -10.4, -13.6), (9.0, -14.6, -4.6), 70, 'in_quad'), (5.2, (3.0, -10.9, -13.4), (9.0, -15.0, -4.6), 70, 'out_quad'), (14, (3.4, -10.4, -13.2), (9.4, -14.8, -4.6), 68, 'inout_sine'), off(26))
    fp(c, 'l', (0, *off(0)[1:4]), (5, *off(0)[1:4], 'inout_sine'), (9, (-5.4, -5.6, -11.6), (-10.4, -11.8, -4.4), 12, 'out_quad'), (18, (-5.8, -6.2, -11.4), (-10.8, -12.4, -4.4), 14, 'inout_sine'), off(27))
    c.cam(rot=[[0, 0, 0, 0], [2.2, 3.2, 0, -.8, 'out_quad'], [4, -6.0, 0, .8, 'in_quad'], [6, -2.0, 0, 0, 'out_quad'], [10, 1.4, 0, 0, 'out_quad'], [20, 0, 0, 0, 'inout_sine']])
    c.ev([1.2, 'sound:taijutsu.whoosh_light'], [3.9, 'shake:0.35'], [4, 'fx:core/step_dust@hand_r'])
    return c


def tatamigaeshi_kabe():
    """壁へ: 右の掌を肩の後ろへ引き(2.4)、左足から踏み込んで壁をばちんと叩く(4)。手は壁に残し、段の行方を見上げる(8〜16)。"""
    c = cast('jutsu_tatamigaeshi_kabe', 28, mask='upper', fade=(.6, 6))
    c.key(0, BASE, torso=(0, -6, 0), chest=(4, -10, 0), look=(0, 0, 0), aim_r=(.5, .1, .3), aim_l=(-.4, .1, -1), **JI)
    c.key(2.4, BASE, torso=(6, 20, 0), chest=(8, 30, 0), look=(0, 0, 0), aim_r=(.62, .18, .72), forearm_r=(96, 0, 0), aim_l=(-.16, .10, -1), forearm_l=(8, 0, 0), ease='out_quad')
    TA = dict(BASE, torso=(-12, -14, 0), chest=(-12, -26, 0), look=(4, 0, 0), aim_r=(.02, .06, -1), forearm_r=(2, 0, 0), aim_l=(-.62, -.44, .50), forearm_l=(70, 0, 0))
    c.key(4, TA, ease='in_quad')
    c.key(5.2, TA, chest=(-16, -30, 0), aim_r=(.02, .02, -1), forearm_r=(14, 0, 0), ease='out_quad')
    c.key(10, TA, torso=(-4, -12, 0), chest=(2, -22, 0), look=(24, 8, 0), aim_r=(.04, .10, -1), forearm_r=(20, 0, 0), aim_l=(-.40, -.90, .10), forearm_l=(24, 0, 0), ease='inout_sine')
    c.key(16, TA, torso=(-2, -10, 0), chest=(4, -20, 0), look=(26, 10, 0), aim_r=(.06, .06, -1), forearm_r=(26, 0, 0), aim_l=(-.36, -.94, .08), forearm_l=(22, 0, 0), ease='inout_sine')
    c.key(28, END, ease='inout_sine')
    c.tremble(.9, 4.4, 8, bones=('chest', 'arm_r', 'head'))
    fp(c, 'r', (0, (9, -5, -10), (13, -12, -3), 0), (2.4, (10.4, -2.0, -6.6), (15, -8.4, -.6), -20, 'out_quad'), (4, (2.6, -2.4, -16.4), (8.4, -9.6, -6.2), 4, 'in_quad'), (5.2, (2.6, -2.8, -15.8), (8.6, -10.0, -5.8), 4, 'out_quad'), (9, (6.4, -6.4, -13.4), (11.2, -12.4, -4.6), 8, 'inout_sine'), off(18))
    fp(c, 'l', off(0), off(28))
    c.cam(rot=[[0, 0, 0, 0], [2.4, 1.0, 2.4, -.6, 'out_quad'], [4, -1.6, -2.0, .8, 'in_quad'], [6, .6, -.6, 0, 'out_quad'], [14, 0, 0, 0, 'inout_sine']])
    c.ev([1.4, 'sound:taijutsu.whoosh_light'], [3.9, 'shake:0.35'])
    return c


def tatamigaeshi_osu():
    """もう一度: 右足を高く上げて(2)どんと踏み(4)、両腕で前へ押し倒す(6)。"""
    c = cast('jutsu_tatamigaeshi_osu', 24, mask='full', fade=(1, 6))
    c.key(0, BASE, hips=(-6, -10, 0), hips_pos=(0, -4, 0), look=(0, 0, 0), foot_r=(3.4, 0, 3.6, 0, 26), foot_l=(-3.2, 0, -2.6, 0, 6), aim_r=(.4, -.1, -.9), aim_l=(-.4, 0, -1), **JI)
    c.key(2, BASE, hips=(8, 0, 0), hips_pos=(-.8, -.4, 1.8), torso=(8, 0, 0), chest=(10, 0, 0), look=(-4, 0, 0), foot_r=(2.6, 8.4, -2.6, 20, 10), foot_l=(-2.4, 0, .6, 0, 10), knee_r=8, aim_r=(.62, .30, .10), forearm_r=(104, 0, 0), aim_l=(-.62, .30, .10), forearm_l=(104, 0, 0), ease='out_quad', **JI)
    OSU = dict(BASE, hips=(-18, 0, 0), hips_pos=(0, -6.0, -4.8), torso=(-14, 0, 0), chest=(-16, 0, 0), look=(-2, 0, 0), foot_r=(3.4, 0, -7.2, 0, 8), foot_l=(-3.4, 0, 5.4, -34, 22), knee_r=16, knee_l=14, aim_r=(.18, .04, -1), forearm_r=(6, 0, 0), aim_l=(-.18, .04, -1), forearm_l=(6, 0, 0), **JI)
    c.key(4, OSU, aim_r=(.4, .1, -1), forearm_r=(80, 0, 0), aim_l=(-.4, .1, -1), forearm_l=(80, 0, 0), hips_pos=(0, -6.6, -4.0), ease='in_quad')
    c.key(6, OSU, ease='out_expo')
    c.key(13, OSU, hips_pos=(0, -5.6, -4.6), aim_r=(.18, -.06, -1), aim_l=(-.18, -.06, -1), ease='inout_sine')
    c.key(24, END, foot_r=(3.2, 0, 3.0, 0, 30), foot_l=(-2.8, 0, -3.4, 0, 6), ease='inout_sine')
    both(c, [(0, *FP_R), (2, (6.8, -6.2, -7.6), (12.4, -11.6, -2.0), 10, 'out_quad'), (4, (6.4, -6.0, -7.8), (12, -11.4, -2.2), 10, 'in_quad'), (6, (4.6, -5.4, -15.2), (9.4, -11.6, -5.2), 4, 'out_expo'), (13, (4.8, -6.0, -14.8), (9.6, -12, -5.2), 6, 'inout_sine'), off(22)])
    c.cam(rot=[[0, 0, 0, 0], [2, 2.0, 0, 0, 'out_quad'], [4, -4.2, 0, 0, 'in_quad'], [6, -.6, 0, 0, 'out_quad'], [14, 0, 0, 0, 'inout_sine']])
    c.ev([3.9, 'shake:0.35'], [4, 'fx:core/step_dust@root'], [4.6, 'sound:taijutsu.whoosh_heavy'])
    return c


# ================================================================ 飯綱落とし
#   Java の拍: 蹴り 3、跳ぶ 5、抱える 12、返る 17、離れる 24、落ちる 27、降り立つ 35。逆さときりもみは Java が体ごと回す
def izunaotoshi():
    """踏み込んで真上へ蹴り(3)、沈んで跳び(5)、手足を伸ばして追い(8)、背から両腕で抱え両脚を絡める(12〜23)。離れて膝を抱え(26)、片膝で着いて(35)手を払う。"""
    c = cast('jutsu_izunaotoshi', 54, mask='full', fade=(.6, 6))
    c.key(0, BASE, hips=(-6, 20, 0), hips_pos=(0, -3.4, 0), torso=(-6, 6, 0), chest=(-4, 10, 0), look=(0, 0, 0), foot_r=(3.0, 0, 3.6, 0, 30), foot_l=(-2.8, 0, -3.8, 0, 6), aim_r=(.4, .1, -.9), aim_l=(-.5, .2, -.9), forearm_r=(80, 0, 0), forearm_l=(80, 0, 0), **JI)
    c.key(1.4, BASE, hips=(-14, 34, 0), hips_pos=(0, -5.6, -1.4), torso=(-10, 8, 0), chest=(-8, 14, 0), look=(4, 0, 0), foot_r=(3.0, 1.6, 6.6, -40, 20), foot_l=(-2.4, 0, -4.4, 0, 20), knee_l=20, aim_r=(.5, -.5, .8), aim_l=(-.3, .3, -1), forearm_r=(60, 0, 0), forearm_l=(80, 0, 0), ease='out_quad', **JI)
    # 真上への蹴り: 上体は後ろへ倒れ、右足が顔より高く
    KE = dict(BASE, hips=(44, -14, 0), hips_pos=(0, -1.6, -2.0), torso=(10, 6, 0), chest=(4, 14, 0), look=(26, 0, 0), leg_r=(120, 0, 4), shin_r=(-4, 0, 0), footw_r=0, foot_l=(-1.6, 0, -.6, 0, 24), footw_l=1, knee_l=8, aim_r=(.9, -.2, .5), forearm_r=(14, 0, 0), aim_l=(-.9, .1, .3), forearm_l=(20, 0, 0))
    c.key(3, KE, ease='in_quad')
    c.key(3.8, KE, hips=(48, -14, 0), leg_r=(126, 0, 4), ease='out_quad')
    c.key(5, BASE, hips=(-30, 0, 0), hips_pos=(0, -7.6, -.6), torso=(-16, 0, 0), chest=(-10, 0, 0), look=(30, 0, 0), foot_r=(3.4, 0, -1.6, 0, 16), foot_l=(-3.2, 0, 1.8, -14, 10), knee_r=18, knee_l=18, leg_r=(70, 0, 0), shin_r=(-90, 0, 0), aim_r=(.5, -.6, .8), forearm_r=(10, 0, 0), aim_l=(-.5, -.6, .8), forearm_l=(10, 0, 0), ease='inout_sine', **JI)
    NOBI = dict(BASE, hips=(8, 0, 0), hips_pos=(0, 1, 0), torso=(6, 0, 0), chest=(6, 0, 0), look=(24, 0, 0), leg_r=(12, 0, 4), shin_r=(-30, 0, 0), leg_l=(-14, 0, -4), shin_l=(-16, 0, 0), aim_r=(.30, 1, -.5), forearm_r=(10, 0, 0), aim_l=(-.30, .9, -.7), forearm_l=(14, 0, 0), **SORA)
    c.key(7.2, NOBI, ease='out_quad')
    c.key(9.6, NOBI, hips=(2, 0, 0), aim_r=(.70, .6, -.9), aim_l=(-.70, .5, -.9), leg_r=(40, 0, 14), leg_l=(30, 0, -14), shin_r=(-50, 0, 0), shin_l=(-50, 0, 0), ease='inout_sine')
    DAKI = dict(BASE, hips=(-4, 0, 0), hips_pos=(0, 0, 0), torso=(-8, 0, 0), chest=(-10, 0, 0), look=(-6, 14, -8), leg_r=(72, 0, 20), shin_r=(-58, 0, 0), leg_l=(66, 0, -20), shin_l=(-64, 0, 0), aim_r=(-.10, -.16, -1), forearm_r=(62, 0, 0), elbow_r=20, aim_l=(.10, -.02, -1), forearm_l=(62, 0, 0), elbow_l=20, **SORA)
    c.key(12, DAKI, ease='in_quad')
    c.key(13.4, DAKI, hips=(-8, 0, 0), chest=(-16, 0, 0), torso=(-12, 0, 0), ease='out_quad')
    c.key(22.6, DAKI, look=(-14, 6, -4), ease='inout_sine')
    # 突き放して離れ、膝を抱える
    c.key(24.6, BASE, hips=(14, 0, 0), torso=(10, 0, 0), chest=(12, 0, 0), look=(10, 0, 0), hips_pos=(0, 0, 0), leg_r=(66, 0, 6), shin_r=(-14, 0, 0), leg_l=(58, 0, -6), shin_l=(-20, 0, 0), aim_r=(.4, .1, -1), forearm_r=(4, 0, 0), aim_l=(-.4, .1, -1), forearm_l=(4, 0, 0), ease='out_expo', **SORA)
    MARU = dict(BASE, hips=(-16, 0, 0), hips_pos=(0, 1, 0), torso=(-18, 0, 0), chest=(-20, 0, 0), look=(-30, 0, 0), leg_r=(116, 0, 5), shin_r=(-122, 0, 0), leg_l=(112, 0, -5), shin_l=(-124, 0, 0), aim_r=(.16, -.8, -.9), forearm_r=(58, 0, 0), aim_l=(-.16, -.8, -.9), forearm_l=(58, 0, 0), **SORA)
    c.key(27, MARU, ease='inout_sine')
    c.key(30.5, MARU, ease='inout_sine')
    c.key(33.4, BASE, hips=(-8, 0, 0), hips_pos=(0, 1, 0), torso=(-6, 0, 0), chest=(-6, 0, 0), look=(-14, 0, 0), leg_r=(44, 0, 6), shin_r=(-40, 0, 0), leg_l=(14, 0, -6), shin_l=(-30, 0, 0), aim_r=(.9, .3, .2), aim_l=(-.9, .3, .2), forearm_r=(20, 0, 0), forearm_l=(20, 0, 0), ease='inout_sine', **SORA)
    TUKU = dict(BASE, hips=(-26, -24, 0), hips_pos=(0, -8.8, .4), torso=(-14, -6, 0), chest=(-12, -10, 0), look=(0, 0, 0), foot_r=(3.4, 0, 5.4, -40, 22), foot_l=(-3.6, 0, -5.4, 0, 8), knee_r=22, knee_l=24, leg_r=(40, 0, 6), shin_r=(-90, 0, 0), leg_l=(80, 0, -6), shin_l=(-90, 0, 0), aim_r=(.70, -.5, .7), forearm_r=(10, 0, 0), aim_l=(-.30, -.9, -.5), forearm_l=(16, 0, 0), **JI)
    c.key(35.4, TUKU, ease='out_expo')
    c.key(37, TUKU, hips_pos=(0, -9.4, .4), chest=(-18, -10, 0), ease='out_quad')
    c.key(43, TUKU, hips_pos=(0, -8.2, .2), chest=(-8, -10, 0), look=(4, 0, 0), ease='inout_sine')
    c.key(54, END, foot_r=(3.2, 0, 3.4, 0, 30), foot_l=(-2.8, 0, -3.8, 0, 6), leg_r=(0, 0, 0), shin_r=(0, 0, 0), leg_l=(0, 0, 0), shin_l=(0, 0, 0), ease='inout_sine')
    fp(c, 'r', (0, *FP_R), (3, (11.4, -8.6, -8.6), (14.6, -14.4, -2), 30, 'in_quad'), (5, (9.4, -10.6, -9), (13, -16, -3), 40, 'inout_sine'), (7.4, (6.0, -1.6, -13.6), (10.4, -8.4, -5), 0, 'out_quad'), (12, (2.0, -7.0, -13.4), (10.6, -10.4, -6.2), 84, 'in_quad'), (22.6, (2.2, -7.4, -13.0), (10.8, -10.8, -6.0), 84, 'inout_sine'), (24.8, (5.4, -5.4, -15.6), (9.8, -11.6, -5.2), 6, 'out_expo'), (28, (9.6, -9.6, -10), (13.6, -15.6, -3), 40, 'inout_sine'), (35.6, (8.8, -9.8, -10.6), (13, -16, -3.6), 56, 'out_expo'), off(48))
    fp(c, 'l', (0, *FP_L), (3, (-11.0, -7.2, -9.4), (-14.4, -13.4, -2.4), 20, 'in_quad'), (5, (-9.4, -10.6, -9), (-13, -16, -3), 40, 'inout_sine'), (7.4, (-6.4, -2.8, -13.0), (-10.8, -9.4, -5), 0, 'out_quad'), (12, (-2.0, -5.6, -13.8), (-10.6, -9.6, -6.2), 84, 'in_quad'), (22.6, (-2.2, -6.0, -13.4), (-10.8, -10.0, -6.0), 84, 'inout_sine'), (24.8, (-5.4, -5.4, -15.6), (-9.8, -11.6, -5.2), 6, 'out_expo'), (28, (-9.6, -9.6, -10), (-13.6, -15.6, -3), 40, 'inout_sine'), (35.6, (-6.4, -10.8, -11.4), (-11, -16.4, -4), 50, 'out_expo'), off(46))
    c.cam(rot=[[0, 0, 0, 0], [3, 3.0, 0, 0, 'in_quad'], [6, 0, 0, 0, 'out_quad'], [12, -2.0, 0, 0, 'in_quad'], [14, 0, 0, 0, 'out_quad'], [35, 0, 0, 0, 'linear'], [35.8, -3.6, 0, 0, 'out_expo'], [40, 0, 0, 0, 'inout_sine']])
    c.ev([2.2, 'sound:taijutsu.whoosh_heavy'], [6, 'sound:taijutsu.whoosh_light'], [35, 'fx:core/step_dust@root'])
    return c


# ================================================================ 起爆札・千枚綴り
#   拍: 投げる 4、帯が抜けていく 〜16、巻き上げる 16〜42、締める 44、鳴らす 56、爆ぜる 58〜76
def senmaitsudzuri():
    """腰の束から抜いて横なぎに投げ(4)、走る帯に引かれる腕(〜14)。円を描いて巻き上げ(18〜40)、拳を引いて締める(44)。
    静かに腕を掲げ(52)、頭の横で打ち鳴らす(56)。爆風へ背を向け、袖で顔をかばう(62〜)。"""
    c = cast('jutsu_senmaitsudzuri', 96, mask='full', fade=(1, 7))
    c.key(0, BASE, hips=(-10, 46, 0), hips_pos=(0, -4.2, .6), torso=(-10, 14, 0), chest=(-8, 24, 0), look=(0, 0, 0), foot_r=(3.4, 0, 3.8, 0, 46), foot_l=(-3.0, 0, -3.0, 0, 10), knee_r=14, knee_l=14, aim_r=(-.66, -.50, -.50), forearm_r=(50, 0, 0), aim_l=(-.30, -.10, -1), forearm_l=(40, 0, 0), **JI)
    c.key(2, BASE, hips=(-12, 54, 0), hips_pos=(0, -5.4, 1.4), torso=(-10, 18, 0), chest=(-10, 32, 0), look=(0, 0, 0), foot_r=(3.4, 0, 3.8, 0, 50), foot_l=(-3.0, 1.0, -4.6, 16, 6), knee_r=18, knee_l=16, aim_r=(-.80, -.10, -.40), forearm_r=(84, 0, 0), aim_l=(-.34, .10, -1), forearm_l=(26, 0, 0), ease='out_quad', **JI)
    NAGE = dict(BASE, hips=(-20, -38, 0), hips_pos=(0, -6.0, -3.6), torso=(-12, -16, 0), chest=(-10, -28, 0), look=(2, 0, 0), foot_r=(3.6, 0, 5.4, -30, 40), foot_l=(-3.2, 0, -8.0, 0, 4), knee_r=14, knee_l=18, aim_r=(.50, .16, -1), forearm_r=(4, 0, 0), aim_l=(-.80, -.30, .50), forearm_l=(30, 0, 0), **JI)
    c.key(4, NAGE, ease='in_quad')
    c.key(5.4, NAGE, hips_pos=(0, -6.4, -4.2), chest=(-12, -34, 0), aim_r=(.78, .10, -.90), ease='out_quad')
    c.key(10, NAGE, hips_pos=(0, -5.8, -3.8), chest=(-8, -30, 0), aim_r=(.30, .34, -1), forearm_r=(8, 0, 0), ease='inout_sine')
    c.key(15, NAGE, hips_pos=(0, -5.6, -3.4), chest=(-6, -22, 0), aim_r=(.10, .10, -1), forearm_r=(10, 0, 0), ease='inout_sine')
    # 糸を繰るように、伸ばした腕で大きく輪を描く。輪は一回ごとに高くなる
    for i, t in enumerate((19, 23.4, 27.6, 31.6, 35.4, 39)):
        x, y = (.62, -.20, .60, -.16, .56, -.10)[i], (-.10, .06, .22, .40, .54, .74)[i]
        c.key(t, NAGE, hips=(-16, -38 + (6 if i % 2 else -4), (2.5 if i % 2 else -2.5)), hips_pos=((-.8 if i % 2 else .8), -5.6 + i * .35, -3.2 + i * .2), chest=(-6 + i * 1.6, -26 + (10 if i % 2 else -4), 0), look=(2 + i * 2.4, 0, 0), aim_r=(x, y, -1), forearm_r=(14, 0, 0), aim_l=(-.70, -.30 + i * .05, .30), ease='inout_sine')
    c.key(42, NAGE, hips=(-8, -30, 0), hips_pos=(0, -3.2, -2.0), chest=(4, -18, 0), look=(14, 0, 0), aim_r=(.20, .90, -.80), forearm_r=(10, 0, 0), ease='inout_sine')
    # 引き締める
    SIME = dict(NAGE, hips=(-14, 16, 0), hips_pos=(0, -6.6, .4), torso=(-12, 8, 0), chest=(-12, 18, 0), look=(4, 0, 0), foot_r=(3.6, 0, 4.4, 0, 46), aim_r=(.44, -.30, -.60), forearm_r=(108, 0, 0), elbow_r=20, aim_l=(-.30, .06, -1), forearm_l=(24, 0, 0))
    c.key(44.6, SIME, ease='in_quad')
    c.key(46, SIME, hips_pos=(0, -7.2, .8), chest=(-15, 22, 0), ease='out_quad')
    c.key(48.4, SIME, hips_pos=(0, -6.2, .5), ease='inout_sine')
    # 静まり返る。両腕をゆっくり頭の横へ
    MAE = dict(BASE, hips=(-2, 22, 0), hips_pos=(0, -1.8, .4), torso=(0, 8, 0), chest=(4, 12, 0), look=(0, 0, 0), foot_r=(3.6, 0, 3.8, 0, 40), foot_l=(-3.0, 0, -4.4, 0, 6), aim_r=(1, .34, -.36), forearm_r=(56, 0, 0), aim_l=(-.70, .30, -.80), forearm_l=(60, 0, 0), **JI)
    c.key(53.6, MAE, ease='inout_sine')
    c.key(56, dict(MAE, hips_pos=(0, -3.0, 0), chest=(-6, 6, 0), look=(-4, 0, 0), aim_r=(-.26, .40, -1), forearm_r=(74, 0, 0), elbow_r=30, aim_l=(.26, .40, -1), forearm_l=(74, 0, 0), elbow_l=30), ease='in_quad')
    c.key(57.4, dict(MAE, hips_pos=(0, -3.6, 0), chest=(-8, 6, 0), look=(-6, 0, 0), aim_r=(-.20, .34, -1), forearm_r=(76, 0, 0), elbow_r=30, aim_l=(.20, .34, -1), forearm_l=(76, 0, 0), elbow_l=30), ease='out_quad')
    # 背で爆風を受ける: 半身を返し、左の袖で顔をかばう
    SODE = dict(BASE, hips=(-8, 96, 0), hips_pos=(0, -5.0, 1.8), torso=(-10, 10, 0), chest=(-10, 14, 0), look=(-6, 30, 0), foot_r=(4.6, 0, 3.6, 0, 96), foot_l=(-4.2, 0, -1.6, 0, 70), knee_r=16, knee_l=16, aim_r=(.50, -.70, .50), forearm_r=(30, 0, 0), aim_l=(.10, .30, -1), forearm_l=(84, 0, 0), elbow_l=30, **JI)
    c.key(62, SODE, ease='inout_sine')
    c.key(74, SODE, hips_pos=(0, -5.4, 2.0), ease='inout_sine')
    c.key(77.4, SODE, hips_pos=(.6, -6.8, 3.0), chest=(-18, 18, 0), torso=(-14, 10, 0), ease='out_expo')
    c.key(84, SODE, hips_pos=(0, -3.4, 1.4), chest=(-4, 10, 0), look=(0, 50, 0), aim_l=(-.40, -.50, -.90), forearm_l=(50, 0, 0), ease='inout_sine')
    c.key(96, END, foot_r=(3.2, 0, 3.4, 0, 30), foot_l=(-2.8, 0, -3.8, 0, 6), ease='inout_sine')
    c.tremble(.6, 46, 52, bones=('chest', 'arm_r'))
    fp(c, 'r', (0, *FP_SEAL_R), (2, (-2.6, -8.6, -9.4), (6.4, -14, -4), 60, 'out_quad'), (4, (8.4, -4.0, -15.4), (11.6, -11, -5.4), 10, 'in_quad'), (6, (10.6, -4.6, -14.4), (13, -11.6, -5), -10, 'out_quad'), (12, (6.0, -3.6, -15.2), (10.6, -10.6, -5.4), 0, 'inout_sine'),
       (19, (9.0, -5.4, -14.8), (12.4, -12, -5), 0, 'inout_sine'), (23.4, (3.4, -4.4, -15.2), (9.4, -11.4, -5), 0, 'inout_sine'), (27.6, (8.8, -3.4, -14.8), (12.4, -10.6, -5), 0, 'inout_sine'), (31.6, (3.6, -2.4, -15.0), (9.6, -9.8, -5), 0, 'inout_sine'), (35.4, (8.4, -1.4, -14.6), (12.2, -9, -5), 0, 'inout_sine'), (41, (5.4, .4, -14.4), (10.6, -7.6, -5), 0, 'inout_sine'),
       (44.6, (7.0, -8.0, -9.4), (12.4, -13.6, -3), 60, 'in_quad'), (48.4, (7.2, -7.6, -9.8), (12.4, -13.4, -3), 60, 'inout_sine'), (53.6, (9.6, -2.6, -11.0), (13.6, -9.4, -4), 20, 'inout_sine'), (56, (1.2, -4.6, -12.6), (8.6, -10.8, -4.8), 0, 'in_quad'), (58, (1.4, -5.4, -12.2), (8.8, -11.6, -4.8), 0, 'out_quad'), off(66))
    fp(c, 'l', (0, *FP_SEAL_L), (2, (-7.0, -7.4, -10.6), (-11.4, -13.6, -4), 40, 'out_quad'), off(5), (47, *off(0)[1:4]), (53.6, (-9.6, -2.6, -11.0), (-13.6, -9.4, -4), 20, 'inout_sine'), (56, (-1.2, -4.6, -12.6), (-8.6, -10.8, -4.8), 0, 'in_quad'), (58, (-1.4, -5.4, -12.2), (-8.8, -11.6, -4.8), 0, 'out_quad'), (61, (-3.4, -5.0, -9.4), (-11.0, -10.4, -5.0), 90, 'inout_sine'), (75, (-3.4, -4.8, -9.4), (-11.0, -10.2, -5.0), 90, 'inout_sine'), off(84))
    c.cam(rot=[[0, 0, 0, 0], [2, 0, -2.4, 0, 'out_quad'], [4, -1.4, 2.4, 0, 'in_quad'], [9, 0, 0, 0, 'out_quad'], [44.6, 0, 0, 0, 'linear'], [45.6, -2.2, 0, 0, 'out_expo'], [50, 0, 0, 0, 'inout_sine'], [56, 0, 0, 0, 'linear'], [57, 2.0, 0, 0, 'out_expo'], [62, 0, 0, 0, 'inout_sine']])
    c.ev([2.6, 'sound:taijutsu.whoosh_heavy'])
    return c


# ================================================================ 眠り猫
def nemurineko():
    """片膝をついて、伏せた両手で床をそっと撫で(〜5)、すくい上げるように手を離して猫を出す(9)。人さし指の代わりに手首を口の前へ立て、「しい」と身を引く(18〜30)。"""
    c = cast('jutsu_nemurineko', 44, mask='full', fade=(2, 7))
    HIZA = dict(BASE, hips=(-16, -16, 0), hips_pos=(0, -8.2, .2), torso=(-12, -4, 0), chest=(-14, -6, 0), look=(-4, 0, 0), foot_r=(3.4, 0, 5.2, -46, 24), foot_l=(-3.4, 0, -4.8, 0, 10), knee_r=20, knee_l=22, leg_r=(40, 0, 6), shin_r=(-90, 0, 0), leg_l=(80, 0, -6), shin_l=(-90, 0, 0), **JI)
    c.key(0, BASE, hips=(-8, -10, 0), hips_pos=(0, -3.4, 0), torso=(-8, 0, 0), chest=(-8, 0, 0), look=(-6, 0, 0), foot_r=(3.2, 0, 3.0, 0, 26), foot_l=(-3.0, 0, -3.2, 0, 8), knee_r=12, knee_l=12, aim_r=(.30, -.50, -1), forearm_r=(30, 0, 0), aim_l=(-.30, -.50, -1), forearm_l=(30, 0, 0), **JI)
    c.key(4, HIZA, aim_r=(.10, -.86, -.80), forearm_r=(8, 0, 0), aim_l=(-.10, -.86, -.80), forearm_l=(8, 0, 0), ease='inout_sine')
    c.key(6.4, HIZA, hips_pos=(0, -8.8, -.4), chest=(-20, -6, 0), aim_r=(.40, -.80, -.84), forearm_r=(6, 0, 0), aim_l=(-.40, -.80, -.84), forearm_l=(6, 0, 0), ease='inout_sine')
    c.key(10, HIZA, hips_pos=(0, -7.6, .8), chest=(-4, -6, 0), look=(-8, 0, 0), aim_r=(.62, -.10, -.90), forearm_r=(26, 0, 0), aim_l=(-.62, -.10, -.90), forearm_l=(26, 0, 0), ease='out_quad')
    SI = dict(HIZA, hips=(-10, 10, 0), hips_pos=(0, -7.0, 1.8), torso=(-6, 6, 0), chest=(-4, 10, 0), look=(-6, 4, 6), aim_r=(.06, .46, -1), forearm_r=(104, 0, 0), elbow_r=24, aim_l=(-.50, -.76, -.40), forearm_l=(30, 0, 0))
    c.key(17, SI, ease='inout_sine')
    c.key(23, SI, look=(-10, 6, 8), hips_pos=(0, -7.3, 1.9), ease='inout_sine')
    c.key(30, SI, look=(-5, 2, 5), ease='inout_sine')
    c.key(44, END, foot_r=(3.2, 0, 3.4, 0, 30), foot_l=(-2.8, 0, -3.8, 0, 6), leg_r=(0, 0, 0), shin_r=(0, 0, 0), leg_l=(0, 0, 0), shin_l=(0, 0, 0), ease='inout_sine')
    both(c, [(0, *FP_SEAL_R), (4, (3.4, -9.4, -14.2), (8.6, -14.4, -5.4), 88, 'inout_sine'), (6.4, (6.0, -9.0, -14.6), (10.4, -14.2, -5.6), 88, 'inout_sine'), (10, (8.6, -5.2, -13.2), (12.4, -11.6, -5.0), 40, 'out_quad')])
    fp(c, 'l', off(16))
    fp(c, 'r', (17, (10.4, -7.2, -11.6), (13.4, -14.0, -4.8), 10, 'inout_sine'), (30, (10.6, -7.6, -11.6), (13.6, -14.4, -4.8), 10, 'inout_sine'), off(38))  # 一人称では、猫のあくびを腕で隠さない
    c.cam(rot=[[0, 0, 0, 0], [5, 3.0, 0, 0, 'inout_sine'], [11, 0, 0, 0, 'out_quad'], [18, 0, 0, 1.6, 'inout_sine'], [30, 0, 0, 1.2, 'inout_sine'], [40, 0, 0, 0, 'inout_sine']])
    return c


# ================================================================ 精霊馬・先祖の陣
def shouryouuma():
    """片膝をつき、両手の飾りをそっと置く(4)。麻幹を持った右手を伸ばして火を移す(8)。煙に合わせて両腕を開きながら立ち(〜19)、
    右腕を高く上げて待ち(19〜27)、「行け」と前へ振り下ろす(31)。伸ばした腕のまま見送る(〜50)。"""
    c = cast('jutsu_shouryouuma', 66, mask='full', fade=(2, 8))
    HIZA = dict(BASE, hips=(-14, -14, 0), hips_pos=(0, -8.2, .2), torso=(-12, -4, 0), chest=(-12, -6, 0), look=(-10, 0, 0), foot_r=(3.4, 0, 5.2, -46, 24), foot_l=(-3.4, 0, -4.8, 0, 10), knee_r=20, knee_l=22, leg_r=(40, 0, 6), shin_r=(-90, 0, 0), leg_l=(80, 0, -6), shin_l=(-90, 0, 0), **JI)
    c.key(0, BASE, hips=(-6, -8, 0), hips_pos=(0, -3.0, 0), torso=(-6, 0, 0), chest=(-6, 0, 0), look=(-8, 0, 0), foot_r=(3.2, 0, 3.0, 0, 26), foot_l=(-3.0, 0, -3.2, 0, 8), knee_r=12, knee_l=12, aim_r=(.26, -.30, -1), forearm_r=(50, 0, 0), aim_l=(-.26, -.30, -1), forearm_l=(50, 0, 0), **JI)
    c.key(4, HIZA, aim_r=(.26, -.86, -.80), forearm_r=(6, 0, 0), aim_l=(-.26, -.86, -.80), forearm_l=(6, 0, 0), ease='inout_sine')
    c.key(5.4, HIZA, hips_pos=(0, -8.6, 0), aim_r=(.32, -.80, -.80), forearm_r=(10, 0, 0), aim_l=(-.32, -.80, -.80), forearm_l=(10, 0, 0), ease='inout_sine')
    # 右手だけで火を移す。左の袖で風をよける
    c.key(8, HIZA, hips_pos=(0, -8.8, -1.0), chest=(-20, 10, 0), aim_r=(-.06, -.74, -1), forearm_r=(2, 0, 0), aim_l=(-.10, -.40, -1), forearm_l=(66, 0, 0), elbow_l=26, ease='out_quad')
    c.key(11, HIZA, hips_pos=(0, -8.2, .6), chest=(-8, 0, 0), look=(-4, 0, 0), aim_r=(.30, -.50, -.90), forearm_r=(34, 0, 0), aim_l=(-.34, -.50, -.90), forearm_l=(34, 0, 0), ease='inout_sine')
    # 煙が横へ走るのに合わせて、両腕を左右へ開きながら立つ
    TATI = dict(BASE, hips=(0, 10, 0), hips_pos=(0, -1.6, .8), torso=(2, 4, 0), chest=(8, 6, 0), look=(4, 0, 0), foot_r=(3.8, 0, 4.0, 0, 38), foot_l=(-3.2, 0, -4.0, 0, 8), knee_r=12, knee_l=10, leg_r=(0, 0, 0), shin_r=(0, 0, 0), leg_l=(0, 0, 0), shin_l=(0, 0, 0), **JI)
    c.key(16, TATI, hips_pos=(0, -3.4, .6), aim_r=(1, -.10, -.40), forearm_r=(16, 0, 0), aim_l=(-1, -.10, -.40), forearm_l=(16, 0, 0), ease='inout_sine')
    c.key(20, TATI, aim_r=(.44, 1, -.10), forearm_r=(14, 0, 0), aim_l=(-.60, -.70, .10), forearm_l=(24, 0, 0), ease='inout_sine')
    c.key(27, TATI, hips=(4, 16, 0), hips_pos=(0, -2.2, 1.6), chest=(14, 14, 0), look=(4, 0, 0), aim_r=(.40, 1, .24), forearm_r=(20, 0, 0), aim_l=(-.60, -.64, .20), forearm_l=(30, 0, 0), ease='inout_sine')
    # 行け
    IKE = dict(TATI, hips=(-14, -26, 0), hips_pos=(0, -5.4, -3.4), torso=(-10, -12, 0), chest=(-12, -22, 0), look=(2, 0, 0), foot_r=(3.6, 0, 5.6, -30, 38), foot_l=(-3.2, 0, -7.8, 0, 4), knee_r=14, knee_l=18, aim_r=(.06, .06, -1), forearm_r=(2, 0, 0), aim_l=(-.70, -.40, .50), forearm_l=(30, 0, 0))
    c.key(31, IKE, ease='in_quad')
    c.key(32.4, IKE, hips_pos=(0, -6.0, -4.0), chest=(-15, -26, 0), aim_r=(.04, -.10, -1), ease='out_quad')
    c.key(38, IKE, hips_pos=(0, -5.2, -3.4), chest=(-9, -22, 0), aim_r=(.06, .10, -1), forearm_r=(5, 0, 0), ease='inout_sine')
    c.key(50, IKE, hips_pos=(0, -4.6, -3.0), chest=(-6, -20, 0), aim_r=(.08, .08, -1), forearm_r=(7, 0, 0), ease='inout_sine')
    c.key(66, END, foot_r=(3.2, 0, 3.4, 0, 30), foot_l=(-2.8, 0, -3.8, 0, 6), ease='inout_sine')
    both(c, [(0, *FP_SEAL_R), (4, (4.6, -9.2, -14.0), (9.6, -14.4, -5.2), 40, 'inout_sine'), (5.4, (5.2, -9.0, -13.8), (10, -14.4, -5.2), 40, 'inout_sine')])
    fp(c, 'l', (8, (-3.6, -6.6, -12.0), (-9.8, -12.4, -4.6), 70, 'out_quad'), (12, (-6.2, -8.2, -12.0), (-10.8, -14, -4.8), 40, 'inout_sine'), (16, (-10.4, -5.0, -11.4), (-13.8, -11.6, -3.8), 10, 'inout_sine'), off(21))
    fp(c, 'r', (8, (1.4, -7.4, -15.4), (8.0, -13.0, -5.8), 10, 'out_quad'), (12, (6.2, -8.2, -12.0), (10.8, -14, -4.8), 40, 'inout_sine'), (16, (10.4, -5.0, -11.4), (13.8, -11.6, -3.8), 10, 'inout_sine'), (20, (11.2, 4.0, -13.0), (15.2, -6.6, -5.2), -20, 'inout_sine'), (27, (11.6, 4.8, -12.2), (15.6, -5.8, -4.6), -24, 'inout_sine'),
       (31, (4.2, -3.6, -15.6), (9.4, -10.4, -5.4), 0, 'in_quad'), (33, (4.0, -4.4, -15.6), (9.2, -11.2, -5.4), 0, 'out_quad'), (46, (4.8, -4.4, -15.0), (9.8, -11.2, -5.2), 0, 'inout_sine'), off(58))
    c.cam(rot=[[0, 0, 0, 0], [4, 3.0, 0, 0, 'inout_sine'], [12, 1.4, 0, 0, 'inout_sine'], [20, -1.6, 0, 0, 'inout_sine'], [27, -2.0, 0, 0, 'inout_sine'], [31, 1.0, 0, 0, 'in_quad'], [32.4, 1.8, 0, 0, 'out_quad'], [38, 0, 0, 0, 'inout_sine']])
    c.ev([29.6, 'sound:taijutsu.whoosh_heavy'])
    return c


def shouryouuma_rei():
    """帰る先祖へ礼を返す。足は止めない（上半身だけ）"""
    c = cast('jutsu_shouryouuma_rei', 40, mask='upper', fade=(5, 7))
    TE = dict(BASE, torso=(0, 0, 0), chest=(0, 0, 0), look=(0, 0, 0), aim_r=(.16, -1, -.16), forearm_r=(8, 0, 0), aim_l=(-.16, -1, -.16), forearm_l=(8, 0, 0))
    c.key(0, TE)
    c.key(11, TE, torso=(-24, 0, 0), chest=(-20, 0, 0), look=(-34, 0, 0), aim_r=(.10, -1, -.50), aim_l=(-.10, -1, -.50), ease='inout_sine')
    c.key(24, TE, torso=(-25, 0, 0), chest=(-21, 0, 0), look=(-36, 0, 0), aim_r=(.10, -1, -.52), aim_l=(-.10, -1, -.52), ease='inout_sine')
    c.key(40, TE, ease='inout_sine')
    both(c, [off(0), off(40)])  # 腿の前へ下ろした手は、一人称では映らない
    c.cam(rot=[[0, 0, 0, 0], [11, 3.4, 0, 0, 'inout_sine'], [24, 3.6, 0, 0, 'inout_sine'], [38, 0, 0, 0, 'inout_sine']])
    return c


# ================================================================ 封癒・紫陽花の煙
def ajisai():
    """袖から薬包を出し(2)、目の高さで握りつぶす(5)。胸を反らせて息を吸い(8)、開いた掌の上から長く吹く(10〜19)。粉を払って戻る。"""
    c = cast('jutsu_ajisai', 34, mask='full', fade=(1, 6))
    A = dict(BASE, hips=(-3, 14, 0), hips_pos=(0, -1.8, 0), torso=(-3, 5, 0), chest=(-3, 8, 0), foot_r=(3.0, 0, -2.8, 0, 8), foot_l=(-2.8, 0, 3.4, 0, 28), knee_r=10, knee_l=12, **JI)
    c.key(0, A, look=(-6, 0, 0), aim_r=(.12, -.70, -.60), forearm_r=(70, 0, 0), aim_l=(-.10, -.55, -.80), forearm_l=(80, 0, 0))
    c.key(2.4, A, look=(-4, 0, 0), aim_r=(.30, -.20, -.94), forearm_r=(84, 0, 0), aim_l=(-.18, -.60, -.70), forearm_l=(76, 0, 0), ease='inout_sine')
    c.key(4.2, A, look=(0, 0, 0), aim_r=(.30, .16, -.96), forearm_r=(80, 0, 0), aim_l=(-.30, -.80, -.30), forearm_l=(60, 0, 0), ease='out_quad')
    c.key(5.2, A, hips_pos=(0, -2.2, 0), look=(0, 0, 0), aim_r=(.26, .06, -.96), forearm_r=(92, 0, 0), aim_l=(-.44, -.84, -.10), forearm_l=(50, 0, 0), chest=(-6, 4, 0), ease='in_quad')
    c.key(8.6, A, hips=(5, 18, 0), hips_pos=(0, -1.3, .8), torso=(8, 6, 0), chest=(12, 10, 0), look=(12, 0, 0), aim_r=(.30, -.26, -.92), forearm_r=(74, 0, 0), aim_l=(-.62, -.72, .30), forearm_l=(44, 0, 0), ease='inout_sine')
    H = dict(A, hips=(-12, 8, 0), hips_pos=(0, -3.0, -1.4), torso=(-9, 2, 0), chest=(-11, 2, 0), look=(-2, 0, 0), aim_r=(.16, -.10, -1), forearm_r=(26, 0, 0), aim_l=(-.70, -.50, .50), forearm_l=(40, 0, 0))
    c.key(10.4, H, ease='out_quad')
    c.key(15, H, hips=(-14, 2, 0), hips_pos=(0, -3.4, -1.7), look=(-2, -6, 0), aim_r=(.08, -.12, -1), ease='inout_sine')
    c.key(19.5, H, hips=(-15, -4, 0), chest=(-14, -4, 0), look=(-4, 4, 0), aim_r=(.02, -.16, -1), forearm_r=(20, 0, 0), ease='inout_sine')
    c.key(24, A, look=(0, 0, 0), aim_r=(.62, -.62, -.40), forearm_r=(24, 0, 0), aim_l=(-.40, -.86, .06), forearm_l=(26, 0, 0), ease='inout_sine')
    c.key(34, END, foot_r=(3.0, 0, -2.6, 0, 10), foot_l=(-2.8, 0, 3.2, 0, 28), ease='inout_sine')
    fp(c, 'r', (0, *FP_OFF_R), (2.6, (5.6, -4.4, -11.0), (10.6, -11, -4), -30, 'out_quad'), (4.2, (4.4, -3.2, -11.6), (10, -10.4, -4.6), -40, 'inout_sine'), (5.2, (4.4, -3.8, -11.2), (10, -11, -4.4), -40, 'in_quad'), (8.6, (4.8, -4.8, -10.4), (10.4, -11.6, -4), -60, 'inout_sine'),
       (10.4, (3.6, -5.0, -14.0), (9.4, -11.6, -6), -84, 'out_quad'), (19.5, (2.8, -5.2, -14.6), (8.8, -11.8, -6.4), -84, 'inout_sine'), (23, (9.0, -7.0, -11), (13, -14, -4), -30, 'inout_sine'), off(29))
    fp(c, 'l', (0, (-3.0, -8.6, -11), (-9.6, -14.6, -4), 30), (2.4, (-1.6, -7.6, -11), (-8.8, -13.6, -4), 30, 'inout_sine'), (6, *FP_OFF_L, 'inout_sine'))
    c.cam(rot=[[0, 0, 0, 0], [5.2, -1.2, 0, 0, 'in_quad'], [8.6, 3.4, 0, 0, 'inout_sine'], [10.6, -2.4, 0, 0, 'out_quad'], [19, -1.2, 0, 0, 'inout_sine'], [26, 0, 0, 0, 'inout_sine']])
    return c


# ================================================================ 体術・だいだら法師
OFF_ASI = dict(leg_r=(0, 0, 0), shin_r=(0, 0, 0), leg_l=(0, 0, 0), shin_l=(0, 0, 0))
TARE = dict(aim_r=(.52, -.86, -.10), forearm_r=(22, 0, 0), aim_l=(-.52, -.86, -.10), forearm_l=(22, 0, 0))  # 重い腕が、体の脇で垂れる


def _mata(s, mae=-2.1, usiro=6.8):
    """歩幅に開いた足。s=前に出ている足（1=右 -1=左）。一歩で 9px（巨人の7ブロック）"""
    f, b = (3.0, 0, mae, 0, 8), (3.0, .5, usiro, -20, 14)
    r, l = (f, b) if s > 0 else (b, f)
    return dict(foot_r=r, foot_l=(-l[0], *l[1:]), knee_r=8, knee_l=8, hips_pos=(0, -2.5, 1.6), **JI)


def _lr(s, a, b):
    """前の足と同じ側の値 a、反対側の値 b を、右左へ割り振る"""
    return (a, b) if s > 0 else (b, a)


def _kaeru(d, s):
    """右左を入れ替える（s<0 の時）"""
    if s > 0:
        return d
    o = {}
    for k, v in d.items():
        n = k[:-2] + ('_l' if k.endswith('_r') else '_r') if k[-2:] in ('_r', '_l') else k
        n = n.replace('_r_pos', '_#').replace('_l_pos', '_r_pos').replace('_#', '_l_pos')
        if isinstance(v, tuple):
            if k[:4] in ('foot', 'aim_') or k.endswith('_pos'):
                v = (-v[0], *v[1:])
            else:
                v = (v[0], -v[1], -v[2])
        o[n] = v
    return o


def daidara():
    """四股のように踏ん張って息を溜め、腹の底から三度ふくらむ(10・26・42)。膨れるたびに縮こまり、弾け、最後に背すじを伸ばして見下ろす。"""
    c = cast('jutsu_daidara', 66, mask='full', fade=(1.5, 5))
    SIKO = dict(BASE, hips=(-14, 0, 0), hips_pos=(0, -6.6, .8), torso=(-12, 0, 0), chest=(-10, 0, 0), look=(-6, 0, 0), foot_r=(5.2, 0, .6, 0, 40), foot_l=(-5.2, 0, .6, 0, 40), knee_r=34, knee_l=34,
                aim_r=(.70, -.60, -.55), forearm_r=(64, 0, 0), aim_l=(-.70, -.60, -.55), forearm_l=(64, 0, 0), **JI)
    HUKU = dict(SIKO, hips=(4, 0, 0), hips_pos=(0, -3.6, .4), torso=(8, 0, 0), chest=(14, 0, 0), look=(20, 0, 0), aim_r=(.95, -.24, .22), forearm_r=(34, 0, 0), aim_l=(-.95, -.24, .22), forearm_l=(34, 0, 0))
    c.key(0, BASE, hips=(-2, 0, 0), hips_pos=(0, -1.6, 0), look=(0, 0, 0), foot_r=(2.6, 0, .6, 0, 20), foot_l=(-2.6, 0, .6, 0, 20), aim_r=(.4, -.8, -.3), aim_l=(-.4, -.8, -.3), forearm_r=(40, 0, 0), forearm_l=(40, 0, 0), **JI)
    # 右足を高く上げて、どんと踏む
    c.key(3, BASE, hips=(0, 0, 14), hips_pos=(-2.4, -1.2, 0), torso=(-4, 0, -6), chest=(-2, 0, -4), look=(0, 0, 0), foot_r=(6.6, 5.4, -.4, 0, 40), foot_l=(-3.0, 0, .6, 0, 30), knee_r=30, knee_l=10, aim_r=(.9, -.2, -.2), aim_l=(-.7, -.6, -.4), forearm_r=(30, 0, 0), forearm_l=(60, 0, 0), ease='out_quad', **JI)
    c.key(5.2, SIKO, hips_pos=(0, -7.4, .8), ease='in_quad')
    c.key(8.4, SIKO, hips=(-24, 0, 0), chest=(-20, 0, 0), look=(-16, 0, 0), hips_pos=(0, -8.2, 1.0), aim_r=(.40, -.66, -.80), aim_l=(-.40, -.66, -.80), forearm_r=(86, 0, 0), forearm_l=(86, 0, 0), ease='inout_sine')
    for i, t in enumerate((10, 26, 42)):
        k = 1 + .22 * i
        c.key(t + 1.6, HUKU, chest=(14 * k, 0, 0), hips_pos=(0, -3.6 + 1.2 * i, .4), ease='out_expo')
        c.key(t + 4.5, HUKU, chest=(10 * k, 0, 0), look=(14, 0, 0), hips_pos=(0, -4.2 + 1.0 * i, .4), aim_r=(.86, -.44, .05), aim_l=(-.86, -.44, .05), ease='inout_sine')
        if i < 2:
            # 首と肩を片方ずつ回して、収まりの悪い体をならす
            q = 1 if i == 0 else -1
            c.key(t + 9, SIKO, hips=(-6, 0, 3 * q), hips_pos=(.6 * q, -5.6 + i, .6), chest=(-2, 8 * q, 6 * q), look=(4, 16 * q, 10 * q), aim_r=(.72, -.62, -.28), aim_l=(-.72, -.62, -.28), ease='inout_sine')
            c.key(t + 14.4, SIKO, hips=(-26, 0, 0), chest=(-22, 0, 0), look=(-16, 0, 0), hips_pos=(0, -8.0 + i, 1.0), aim_r=(.40, -.66, -.80), aim_l=(-.40, -.66, -.80), forearm_r=(86, 0, 0), forearm_l=(86, 0, 0), ease='inout_sine')
    # 三度目: 背すじを伸ばし、はるか下をゆっくり見渡す
    c.key(51, BASE, hips=(2, 0, 0), torso=(4, 0, 0), chest=(8, 0, 0), look=(12, 0, 0), aim_r=(.74, -.64, .10), forearm_r=(26, 0, 0), aim_l=(-.74, -.64, .10), forearm_l=(26, 0, 0), foot_r=(4.4, 0, .4, 0, 30), foot_l=(-4.4, 0, .4, 0, 30), knee_r=20, knee_l=20, hips_pos=(0, -1.4, .2), ease='inout_sine', **JI)
    c.key(57, BASE, hips=(-4, 6, 0), torso=(-6, 6, 0), chest=(-6, 8, 0), look=(-26, 14, 0), **TARE, foot_r=(4.0, 0, 2.6, 0, 20), foot_l=(-3.8, 0, -.8, 0, 16), knee_r=14, knee_l=14, hips_pos=(0, -1.8, .8), ease='inout_sine', **JI)
    c.key(66, BASE, hips=(-3, 0, 0), torso=(-4, 0, 0), chest=(-4, 0, 0), look=(-8, 0, 0), **TARE, **_mata(-1), ease='inout_sine')
    both(c, [(0, *FP_R), (3, (8.8, -6.0, -10.4), (13, -13, -3), 20, 'out_quad'), (5.2, (7.0, -9.4, -11.4), (12, -16, -4), 60, 'in_quad'), (8.4, (4.6, -9.8, -11.0), (11.4, -16, -4), 76, 'inout_sine'),
             (11.4, (11.8, -5.4, -11.6), (14, -14, -3), 10, 'out_expo'), (19, (9.0, -9.6, -11), (13, -16.4, -3.4), 40, 'inout_sine'), (24.4, (4.4, -9.6, -11.2), (11.4, -16, -4), 76, 'inout_sine'),
             (27.4, (12.2, -4.8, -11.8), (14.4, -14, -3), 8, 'out_expo'), (35, (9.2, -9.4, -11), (13, -16.4, -3.4), 40, 'inout_sine'), (40.4, (4.2, -9.4, -11.4), (11.4, -16, -4), 76, 'inout_sine'),
             (43.4, (12.6, -4.0, -12.0), (14.6, -14, -3), 4, 'out_expo'), (52, (7.0, -7.4, -13.4), (12, -14.6, -5), -10, 'inout_sine'), (58, (6.6, -7.8, -13.4), (12, -15, -5), -46, 'inout_sine'), off(65)])
    c.cam(rot=[[0, 0, 0, 0], [3, 1.6, 0, -2.4, 'out_quad'], [5.4, -4.4, 0, 0, 'in_quad'], [9, -6, 0, 0, 'inout_sine'], [12, 5, 0, 0, 'out_expo'], [19, 0, 2, 2, 'inout_sine'], [25, -5, 0, 0, 'inout_sine'], [28, 6, 0, 0, 'out_expo'], [35, 0, -2, -2, 'inout_sine'], [41, -5, 0, 0, 'inout_sine'], [44.4, 8, 0, 0, 'out_expo'], [56, -4, 0, 0, 'inout_sine'], [66, 0, 0, 0, 'inout_sine']])
    return c


def _tatsu(s):
    n = 'daidara_tatsu_' + ('r' if s > 0 else 'l')
    c = cast(n, 88, 'loop', mask='full', fade=(3, 4))
    m = _mata(s)
    P = dict(BASE, hips=(-3, 0, 0), torso=(-4, 0, 0), chest=(-4, 0, 0), look=(-8, 0, 0), **TARE)
    for t, y, q, z in ((0, 0, 0, 0), (22, .5, 5, 1.6), (44, 0, 0, 0), (66, .4, -5, -1.6), (88, 0, 0, 0)):
        c.key(t, dict(P, **m), hips_pos=(z * .3, -2.5 + y, 1.6), chest=(-4 + y * 9, q * .4, z), look=(-8, q * 2.0, 0), aim_r=(.52 + y * .12, -.86, -.10 + q * .02), aim_l=(-.52 - y * .12, -.86, -.10 - q * .02), ease='inout_sine')
    both(c, [(0, *FP_OFF_R), (88, *FP_OFF_R)])
    return c


def tatsu_r():
    """右足が前の立ち姿。山の息づかい"""
    return _tatsu(1)


def tatsu_l():
    """左足が前の立ち姿"""
    return _tatsu(-1)


def _fumu(s):
    """s の足を後ろから大きく持ち上げ(0〜7)、土踏まずまで一度に下ろす(12)。体は 1〜13 で 9px 進む"""
    c = cast('daidara_fumu_' + ('r' if s > 0 else 'l'), 16, mask='full', fade=(.6, 1))
    A = dict(BASE, hips=(-3, 0, 0), torso=(-4, 0, 0), chest=(-4, 0, 0), look=(-8, 0, 0), **TARE)
    su = lambda t: (lambda x: x * x * (3 - 2 * x))(min(1, max(0, (t - 1) / 12)))
    zi = lambda t: -2.1 + 8.96 * su(t)                       # 地に残る足。体が進んだぶん、後ろへ流れる
    #      t   持ち上げる足 (高さ, z, 傾き)  腰(x, y)     上体の倒れ ひねり 傾き  下を見る
    for t, y, z, p, hx, hy, le, tw, ro, lk in (
            (0, .5, 6.8, -20, 0, -2.5, -3, 0, 0, -8), (2, 1.8, 6.6, -38, -.8, -2.9, -6, 5, 3, -10), (5, 5.8, 3.4, -30, -1.6, -1.2, -4, 9, 7, -14), (8, 7.0, -2.6, -2, -1.6, -.4, 2, 4, 8, -20),
            (10, 5.2, -5.0, 14, -1.0, -.8, 2, -4, 5, -22), (12, 0, -2.9, 0, .4, -3.6, -9, -9, -3, -18), (13.4, 0, -2.1, 0, .5, -4.2, -11, -8, -4, -12), (16, 0, -2.1, 0, 0, -2.5, -3, 0, 0, -8)):
        rear = p if t < 12 else 0
        fr = (3.0, y, z, rear, 8)
        st = zi(t)
        k = su(t)
        bk = (3.0, .5 * max(0, (k - .55) / .45), st, -20 * max(0, (k - .55) / .45), 8 + 6 * k)
        sw = math.sin(math.pi * min(1, t / 13))
        d = dict(A, hips=(le, tw, ro), hips_pos=(hx, hy, 1.6), torso=(le * .6 - 2, -tw * .8, -ro * .6), chest=(le * .4 - 3, -tw * 1.1, -ro * .5), look=(lk, 0, 0), foot_r=fr, foot_l=(-bk[0], *bk[1:]), knee_r=8 + 10 * sw, knee_l=8,
                 aim_r=(.60, -.80, -.10 + .62 * sw), forearm_r=(22 + 14 * sw, 0, 0), aim_l=(-.60, -.80, -.10 - .70 * sw), forearm_l=(22 + 26 * sw, 0, 0), **JI)
        c.key(t, _kaeru(d, s), ease='inout_sine' if t not in (12,) else 'in_quad')
    a, b = ('l', 'r') if s > 0 else ('r', 'l')
    # 振り出す腕だけが、画面の隅をゆっくり横切る
    q = 1 if a == 'r' else -1
    fp(c, a, off(0) if a == 'r' else (0, *FP_OFF_L), (6, (q * 8.6, -8.6, -12.4), (q * 13, -16, -4.4), 30, 'inout_sine'), (12, (q * 9.4, -11.6, -11.0), (q * 13.4, -18, -4), 40, 'in_quad'), (16, *(FP_OFF_R if a == 'r' else FP_OFF_L), 'inout_sine'))
    fp(c, b, (0, *(FP_OFF_R if b == 'r' else FP_OFF_L)), (16, *(FP_OFF_R if b == 'r' else FP_OFF_L)))
    c.cam(rot=[[0, 0, 0, 0], [8, 2.4, 0, -1.8 * s, 'inout_sine'], [12, -2.6, 0, 1.0 * s, 'in_quad'], [16, 0, 0, 0, 'inout_sine']])
    return c


def fumu_r():
    return _fumu(1)


def fumu_l():
    return _fumu(-1)


def _utsu(s):
    """右の掌を天まで振り上げ(5)、腰から折れて地面へ叩きつける(9)。押しつけたまま一呼吸おき、体を起こす。s=前の足"""
    c = cast('daidara_utsu_' + ('r' if s > 0 else 'l'), 20, mask='full', fade=(1, 2))
    m = _mata(s)
    A = dict(BASE, hips=(-3, 0, 0), torso=(-4, 0, 0), chest=(-4, 0, 0), look=(-8, 0, 0), **TARE)
    c.key(0, dict(A, **m))
    c.key(5, dict(A, **m), hips=(8, -16, 0), hips_pos=(0, -1.9, 2.4), torso=(8, -14, 0), chest=(10, -16, 0), look=(-14, 12, 0), aim_r=(.40, .96, .30), forearm_r=(30, 0, 0), aim_l=(-.70, -.40, -.60), forearm_l=(40, 0, 0), ease='inout_sine')
    c.key(6.4, dict(A, **m), hips=(10, -18, 0), hips_pos=(0, -1.8, 2.6), torso=(10, -15, 0), chest=(12, -18, 0), look=(-18, 12, 0), aim_r=(.34, .92, .42), forearm_r=(36, 0, 0), aim_l=(-.66, -.36, -.70), forearm_l=(36, 0, 0), ease='inout_sine')
    U = dict(A, **m)
    U.update(hips=(-58, 6, 0), hips_pos=(0, -5.8, 1.2), torso=(-22, 10, 0), chest=(-14, 12, 0), look=(-18, 0, 0), aim_r=(-.06, -.98, -.22), forearm_r=(4, 0, 0), aim_l=(-.86, .20, .52), forearm_l=(34, 0, 0), knee_r=16, knee_l=16)
    c.key(9, U, ease='in_quad')
    c.key(10.4, U, hips=(-62, 6, 0), hips_pos=(0, -6.4, 1.2), ease='out_quad')
    c.key(13, U, hips=(-60, 6, 0), ease='inout_sine')
    c.key(20, dict(A, **m), ease='inout_sine')
    fp(c, 'r', (0, *FP_OFF_R), (4, (7.6, 1.6, -11.0), (12.4, -8, -3), -20, 'out_quad'), (6.4, (8.2, 5.4, -9.4), (13, -4.4, -2), -30, 'inout_sine'), (9, (2.4, -4.6, -17.6), (7.6, -9.4, -7), -78, 'in_quad'), (10.4, (2.4, -5.4, -18.0), (7.6, -10.2, -7.4), -78, 'out_quad'), (13, (2.8, -5.2, -17.4), (8, -10.6, -7), -74, 'inout_sine'), (19, *FP_OFF_R, 'inout_sine'))
    fp(c, 'l', (0, *FP_OFF_L), (5, (-9.4, -7.4, -11), (-13.4, -14.6, -3.6), 30, 'inout_sine'), (9, (-11.6, -9.0, -8.4), (-14.6, -15.6, -2), 30, 'in_quad'), (17, *FP_OFF_L, 'inout_sine'))
    c.cam(rot=[[0, 0, 0, 0], [6, 5, 3, 1, 'inout_sine'], [9, -10, -2, -1, 'in_quad'], [10.4, -7, -1, 0, 'out_quad'], [20, 0, 0, 0, 'inout_sine']])
    return c


def utsu_r():
    return _utsu(1)


def utsu_l():
    return _utsu(-1)


def _hiku(s):
    """両手をぐいと地へ伸ばして掴み(8)、二度こじって引き抜く(14)。頭の上へ担ぎ(20)、弓なりに反って放る(25)。s=前の足"""
    c = cast('daidara_hiku_' + ('r' if s > 0 else 'l'), 36, mask='full', fade=(1, 2))
    m = _mata(s)
    A = dict(BASE, hips=(-3, 0, 0), torso=(-4, 0, 0), chest=(-4, 0, 0), look=(-8, 0, 0), **TARE)
    c.key(0, dict(A, **m))
    T = dict(A, **m)
    T.update(hips=(-52, 0, 0), hips_pos=(0, -5.6, 1.4), torso=(-22, 0, 0), chest=(-14, 0, 0), look=(-10, 0, 0), aim_r=(.02, -.90, -.44), forearm_r=(10, 0, 0), aim_l=(-.02, -.90, -.44), forearm_l=(10, 0, 0), knee_r=16, knee_l=16)
    c.key(6.5, T, ease='inout_sine')
    c.key(8, T, hips=(-56, 0, 0), hips_pos=(0, -6.6, 1.4), aim_r=(-.10, -.92, -.40), aim_l=(.10, -.92, -.40), ease='in_quad')
    c.key(10, T, hips=(-50, 8, 4), hips_pos=(.5, -5.4, 1.8), ease='inout_sine')
    c.key(12, T, hips=(-54, -8, -4), hips_pos=(-.5, -6.6, 2.0), ease='inout_sine')
    c.key(14, T, hips=(-26, 0, 0), hips_pos=(0, -3.6, 2.6), torso=(-10, 0, 0), chest=(-2, 0, 0), aim_r=(.06, -.50, -.90), aim_l=(-.06, -.50, -.90), look=(-6, 0, 0), ease='out_expo')
    K = dict(A, **m)
    K.update(hips=(8, 0, 0), hips_pos=(0, -2.0, 2.4), torso=(8, 0, 0), chest=(10, 0, 0), look=(-6, 0, 0), aim_r=(.10, 1.0, -.16), forearm_r=(14, 0, 0), aim_l=(-.10, 1.0, -.16), forearm_l=(14, 0, 0))
    c.key(19, K, ease='inout_sine')
    c.key(22.6, K, hips=(18, 0, 0), hips_pos=(0, -3.0, 3.0), torso=(14, 0, 0), chest=(18, 0, 0), aim_r=(.12, .80, .56), aim_l=(-.12, .80, .56), forearm_r=(44, 0, 0), forearm_l=(44, 0, 0), look=(-10, 0, 0), ease='inout_sine')
    c.key(25, K, hips=(-16, 0, 0), hips_pos=(0, -2.6, .4), torso=(-14, 0, 0), chest=(-14, 0, 0), aim_r=(.16, .46, -1), aim_l=(-.16, .46, -1), forearm_r=(4, 0, 0), forearm_l=(4, 0, 0), look=(0, 0, 0), ease='in_quad')
    c.key(27, K, hips=(-34, 0, 0), hips_pos=(0, -4.2, .4), torso=(-16, 0, 0), chest=(-16, 0, 0), aim_r=(.24, -.60, -.70), aim_l=(-.24, -.60, -.70), forearm_r=(8, 0, 0), forearm_l=(8, 0, 0), look=(12, 0, 0), ease='out_quad')
    c.key(36, dict(A, **m), ease='inout_sine')
    both(c, [(0, *FP_OFF_R), (6, (4.4, -5.6, -17.0), (8.4, -11, -7), -20, 'inout_sine'), (8, (2.8, -6.4, -17.0), (8, -11.6, -7), 20, 'in_quad'), (10, (3.2, -5.4, -16.4), (8.4, -11, -6.6), 20, 'inout_sine'), (12, (2.8, -6.8, -16.0), (8.4, -12, -6), 20, 'inout_sine'),
             (14, (3.6, -3.0, -14.6), (9.4, -10, -5), 10, 'out_expo'), (19, (5.0, 5.8, -9.6), (11.6, -3.6, -3), -10, 'inout_sine'), (22.6, (6.6, 7.6, -6.4), (12.6, -1.6, -1), -10, 'inout_sine'), (25, (4.6, 2.2, -16.4), (9.4, -6, -6), -30, 'in_quad'), (27.4, (4.2, -5.6, -16.4), (9.4, -12, -6), -40, 'out_quad'), (34, *FP_OFF_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [7, -8, 0, 0, 'inout_sine'], [10, -7, 1.6, 1.6, 'inout_sine'], [12, -8, -1.6, -1.6, 'inout_sine'], [15, 1, 0, 0, 'out_expo'], [22.6, 5, 0, 0, 'inout_sine'], [25.6, -5, 0, 0, 'in_quad'], [36, 0, 0, 0, 'inout_sine']])
    return c


def hiku_r():
    return _hiku(1)


def hiku_l():
    return _hiku(-1)


def suwaru():
    """やれやれと腰に手をやって反り(5)、尻から落ちて「どすん」(12)。両膝に手を置き、大きく息を吐いて縮む(40〜66)。人の大きさで膝を抱えたまま座り、手をついて立つ(84)"""
    c = cast('daidara_suwaru', 84, mask='full', fade=(2, 6))
    A = dict(BASE, hips=(-3, 0, 0), torso=(-4, 0, 0), chest=(-4, 0, 0), look=(-8, 0, 0), **TARE)
    c.key(0, dict(A, **_mata(1)))
    c.key(5, A, hips=(6, 0, 0), hips_pos=(0, -1.0, 1.0), torso=(10, 0, 0), chest=(12, 0, 0), look=(18, 0, 0), foot_r=(3.6, 0, -1.8, 0, 16), foot_l=(-3.6, 0, 1.0, 0, 16), knee_r=12, knee_l=12, aim_r=(.90, -.30, .30), forearm_r=(80, 0, 0), aim_l=(-.90, -.30, .30), forearm_l=(80, 0, 0), ease='inout_sine', **JI)
    c.key(9, A, hips=(-20, 0, 0), hips_pos=(0, -4.4, 3.0), torso=(-14, 0, 0), chest=(-10, 0, 0), look=(4, 0, 0), foot_r=(3.8, 0, -3.0, 0, 16), foot_l=(-3.8, 0, -2.0, 0, 16), knee_r=16, knee_l=16, aim_r=(.70, .10, -.80), forearm_r=(20, 0, 0), aim_l=(-.70, .10, -.80), forearm_l=(20, 0, 0), ease='in_quad', **JI)
    S = dict(A, hips=(6, 0, 0), hips_pos=(0, -9.6, 3.6), torso=(-6, 0, 0), chest=(-8, 0, 0), look=(-4, 0, 0), foot_r=(4.6, 0, -7.0, 0, 18), foot_l=(-4.6, 0, -7.0, 0, 18), knee_r=20, knee_l=20, aim_r=(.62, -.56, -.62), forearm_r=(34, 0, 0), aim_l=(-.62, -.56, -.62), forearm_l=(34, 0, 0), **JI)
    c.key(12, S, foot_r=(4.8, 2.6, -8.4, 24, 18), foot_l=(-4.8, 2.6, -8.4, 24, 18), chest=(-22, 0, 0), look=(-10, 0, 0), aim_r=(.94, .24, -.30), aim_l=(-.94, .24, -.30), ease='in_quad')
    c.key(14, S, hips_pos=(0, -8.4, 3.6), foot_r=(4.8, 3.2, -8.6, 26, 18), foot_l=(-4.8, 3.2, -8.6, 26, 18), chest=(-10, 0, 0), aim_r=(.94, .40, -.30), aim_l=(-.94, .40, -.30), ease='out_quad')
    c.key(17, S, chest=(-18, 0, 0), ease='in_quad')
    c.key(24, S, chest=(6, 0, 0), torso=(2, 0, 0), look=(12, 0, 0), ease='inout_sine')               # 吸う
    c.key(38, S, chest=(-20, 0, 0), torso=(-12, 0, 0), look=(-14, 0, 0), ease='inout_sine')          # 吐く
    c.key(48, S, chest=(-12, 0, 0), torso=(-8, 0, 0), look=(-4, 14, 0), ease='inout_sine')
    c.key(58, S, chest=(-10, 0, 0), torso=(-6, 0, 0), look=(10, -8, 0), ease='inout_sine')
    c.key(66, S, chest=(-6, 0, 0), torso=(-4, 0, 0), look=(4, 0, 0), ease='inout_sine')
    c.key(74, BASE, hips=(-26, -10, 0), hips_pos=(0, -7.0, 1.4), torso=(-14, 0, 0), chest=(-10, 0, 0), look=(4, 0, 0), foot_r=(3.4, 0, 3.0, -20, 20), foot_l=(-3.2, 0, -3.6, 0, 10), knee_r=20, knee_l=20, aim_r=(.5, -.84, -.1), forearm_r=(12, 0, 0), aim_l=(-.3, -.70, -.60), forearm_l=(30, 0, 0), ease='inout_sine', **JI)
    c.key(84, END, foot_r=(3.0, 0, 3.0, 0, 30), foot_l=(-2.8, 0, -3.4, 0, 6), **OFF_ASI, ease='inout_sine')
    both(c, [(0, *FP_OFF_R), (6, (9.0, -8.4, -10), (13, -15, -3), 60, 'inout_sine'), (9, (8.4, -4.8, -13), (13, -12, -4), 0, 'in_quad'), (12, (11.8, -3.4, -11), (14.4, -12, -3), 0, 'in_quad'), (17, (7.4, -8.4, -13), (12, -15.6, -5), 40, 'inout_sine'), (24, (7.6, -8.0, -13), (12, -15.2, -5), 40, 'inout_sine'),
             (38, (7.0, -9.4, -13), (12, -16.4, -5), 40, 'inout_sine'), (60, (7.2, -9.0, -13), (12, -16, -5), 40, 'inout_sine'), off(74)])
    c.cam(rot=[[0, 0, 0, 0], [5, 4, 0, 0, 'inout_sine'], [9, -3, 0, 0, 'in_quad'], [12, -7, 0, 0, 'in_quad'], [14, 3, 0, 0, 'out_quad'], [17, -2, 0, 0, 'inout_sine'], [24, 2, 0, 0, 'inout_sine'], [38, -2.4, 0, 0, 'inout_sine'], [50, 0, 0, 0, 'inout_sine']])
    return c


def soumatou_wakare():
    """影絵の人が、遠くの自分へ大きく手を振る。伸び上がって二度半(4〜26)、名残に小さく会釈(32)"""
    c = cast('jutsu_soumatou_wakare', 40, mask='full', fade=(0, 5))
    S = dict(BASE, hips=(0, 0, 0), hips_pos=(0, -.6, 0), torso=(2, 0, 0), chest=(4, 0, 0), look=(8, 0, 0), foot_r=(2.6, 0, .6, 0, 12), foot_l=(-2.6, 0, -.8, 0, 10), knee_r=8, knee_l=8, aim_l=(-.30, -.94, -.10), forearm_l=(14, 0, 0))
    c.key(0, S, hips_pos=(0, -3.4, 0), chest=(-8, 0, 0), look=(-6, 0, 0), aim_r=(.40, -.86, -.30), forearm_r=(20, 0, 0), **JI)
    A, B = dict(aim_r=(.92, .62, -.10), forearm_r=(10, 0, 0), chest=(5, 0, -7), torso=(2, 0, -5), look=(8, 0, 6)), dict(aim_r=(-.05, 1.0, -.16), forearm_r=(20, 0, 0), chest=(6, 0, 4), torso=(3, 0, 3), look=(9, 0, -5))
    c.key(5, S, hips_pos=(0, .4, 0), foot_r=(2.6, 1.2, .6, 0, 12), foot_l=(-2.6, 1.2, -.8, 0, 10), **B, ease='out_back')
    for i, (t, q) in enumerate(((10, A), (15, B), (20, A), (25, B))):
        c.key(t, S, hips_pos=(0, .2, 0), **q, ease='inout_sine')
    c.key(32, S, chest=(-12, 0, 0), torso=(-8, 0, 0), look=(-12, 0, 0), aim_r=(.62, -.10, -.76), forearm_r=(46, 0, 0), ease='inout_sine')
    c.key(40, S, aim_r=(.40, -.86, -.30), forearm_r=(14, 0, 0), ease='inout_sine')
    return c


# ================================================================ 武具尽くし
#   Java の拍: 巻物を放る 3、字が武具になる 8〜20、切っ先がそろう 22、放つ 28〜44。抜いた武具の大技は、どれも 9 で当たる
def bugudzukushi():
    """巻物を両手で胸に構え、右手で帯をつかんで頭上へ放り上げる(3)。右腕で大きく二度輪を描いて渦を巻かせ(〜14)、両腕を広げて武具を従える(20)。
    右手を高く上げ(25)、敵へ振り下ろす(28)。降り注ぐ間は、左手を添えて指したまま踏みこらえる(〜44)。"""
    c = cast('jutsu_bugu', 60, mask='full', fade=(1, 7))
    B = dict(BASE, foot_r=(3.4, 0, 3.4, 0, 30), foot_l=(-3.0, 0, -3.0, 0, 8), **JI)
    c.key(0, B, hips=(-4, 14, 0), hips_pos=(0, -2.8, 0), torso=(-6, 8, 0), chest=(-8, 14, 0), look=(-10, 0, 0), aim_r=(-.20, -.30, -1), forearm_r=(66, 0, 0), aim_l=(.10, -.34, -1), forearm_l=(70, 0, 0))
    c.key(3, B, hips=(6, -18, 0), hips_pos=(0, -.4, .4), torso=(8, -8, 0), chest=(14, -16, 0), look=(26, 0, 0), aim_r=(.34, 1, -.10), forearm_r=(6, 0, 0), aim_l=(-.20, -.40, -1), forearm_l=(74, 0, 0), ease='out_cubic')
    for t, x, z, h in ((5.5, .74, .40, 12), (8, -.10, .74, 20), (10.5, -.66, -.10, -6), (13, .10, -.72, -18)):
        c.key(t, B, hips=(3, h, 0), hips_pos=(.4 * x, -1.6, .3 * z), torso=(4, h * .4, 0), chest=(8, h * .7, 4 * x), look=(18, -h * .3, 0), aim_r=(x, 1, z), forearm_r=(14, 0, 0), aim_l=(-.30, -.46, -.9), forearm_l=(66, 0, 0), ease='inout_sine')
    HIRO = dict(B, hips=(4, 0, 0), hips_pos=(0, -1.2, .8), torso=(8, 0, 0), chest=(14, 0, 0), look=(8, 0, 0), aim_r=(1, .18, -.16), forearm_r=(20, 0, 0), aim_l=(-1, .18, -.16), forearm_l=(20, 0, 0))
    c.key(18.5, HIRO, ease='inout_sine')
    c.key(22, HIRO, hips_pos=(0, -1.8, 1.0), aim_r=(1, .28, -.10), aim_l=(-1, .28, -.10), ease='inout_sine')
    c.key(25.4, B, hips=(8, 18, 0), hips_pos=(.2, -1.2, 2.2), torso=(10, 8, 0), chest=(16, 14, 0), look=(-4, 0, 0), foot_r=(3.6, 0, 4.6, 0, 36), foot_l=(-3.0, 1.8, -3.6, 14, 6), aim_r=(.26, 1, .30), forearm_r=(20, 0, 0), aim_l=(-.30, .20, -1), forearm_l=(10, 0, 0), ease='inout_sine')
    IKE = dict(B, hips=(-16, -26, 0), hips_pos=(0, -5.4, -3.6), torso=(-12, -10, 0), chest=(-12, -18, 0), look=(4, 0, 0), foot_r=(3.6, 0, 5.8, -30, 38), foot_l=(-3.4, 0, -6.4, 0, 6), knee_r=16, knee_l=20, aim_r=(.02, .02, -1), forearm_r=(2, 0, 0), aim_l=(-.70, -.50, .60), forearm_l=(40, 0, 0))
    c.key(28, IKE, ease='in_quad')
    for i, t in enumerate((31, 34, 37, 40, 43)):
        c.key(t, IKE, hips_pos=(0, -5.0 - .7 * (i % 2), -3.4), chest=(-10 - 4 * (i % 2), -18, 0), aim_r=(.02, .08 - .08 * (i % 2), -1), ease='inout_sine')
    c.key(47, IKE, hips=(-8, -16, 0), hips_pos=(0, -3.4, -1.6), chest=(-6, -10, 0), look=(2, 0, 0), aim_r=(.30, -.40, -.9), forearm_r=(30, 0, 0), aim_l=(-.4, -.6, -.6), forearm_l=(50, 0, 0), ease='inout_sine')
    c.key(60, END, foot_r=(3.2, 0, 3.0, 0, 30), foot_l=(-2.8, 0, -3.0, 0, 6), ease='inout_sine')
    c.tremble(.6, 28.5, 44, bones=('chest', 'arm_r'))
    fp(c, 'r', (0, *FP_SEAL_R), (3, (6.0, 6.2, -9.6), (12, -3.6, -3.4), 0, 'out_cubic'), (5.5, (9.6, 5.8, -7.4), (13.6, -3.4, -2.4), -10, 'inout_sine'), (8, (6.4, 6.4, -6.0), (12.4, -3.0, -1.4), 0, 'inout_sine'), (10.5, (2.6, 6.0, -8.8), (10.0, -3.6, -3.0), 10, 'inout_sine'), (13, (5.4, 5.4, -11.0), (11.4, -4.2, -4.2), 0, 'inout_sine'),
       (18.5, (13.4, -4.0, -8.6), (15.4, -11, -3.0), -30, 'inout_sine'), (25.4, (8.6, 6.4, -6.8), (13.4, -3.4, -2.0), -10, 'inout_sine'), (28, (4.0, -3.2, -16.0), (9.2, -10.4, -5.8), 6, 'in_quad'), (43, (4.2, -3.6, -15.6), (9.4, -10.8, -5.6), 6, 'inout_sine'), off(52))
    fp(c, 'l', (0, *FP_SEAL_L), (13, (-5.0, -8.2, -10.6), (-10.4, -13.6, -4), 20, 'inout_sine'), (18.5, (-13.4, -4.0, -8.6), (-15.4, -11, -3.0), 30, 'inout_sine'), off(27))
    c.cam(rot=[[0, 0, 0, 0], [3, 3.0, 0, 0, 'out_cubic'], [8, 1.6, 1.2, .6, 'inout_sine'], [13, .8, -1.0, -.6, 'inout_sine'], [22, .8, 0, 0, 'inout_sine'], [25.4, 2.0, .8, -.4, 'inout_sine'], [28, -3.6, -1.0, .6, 'in_quad'], [31, -.6, 0, 0, 'out_quad'], [44, 0, 0, 0, 'inout_sine']])
    c.ev([2.4, 'sound:taijutsu.whoosh_light'], [27.4, 'sound:taijutsu.whoosh_heavy'], [28, 'fx:core/step_dust@root'])
    return c


NUKI = dict(BASE, hips=(-30, 26, 0), hips_pos=(1.0, -6.6, -1.0), torso=(-18, 10, 0), chest=(-16, 16, 0), look=(-6, 0, 0), foot_r=(4.2, 0, 3.0, -6, 34), foot_l=(-3.6, 0, -4.4, 0, 8), knee_r=22, knee_l=22, aim_r=(.44, -1, -.44), forearm_r=(4, 0, 0), aim_l=(-.50, -.60, -.50), forearm_l=(50, 0, 0), **JI)


def bugu_yoko():
    """刺さった得物の柄をつかんで(2.5)、引き抜きざま左の肩ごしに振りかぶり(6)、腰から大きく横へ薙ぐ(9)。勢いで半歩流れる(13)。"""
    c = cast('jutsu_bugu_yoko', 30, mask='full', fade=(.6, 7))
    c.key(0, BASE, hips=(-6, 4, 0), hips_pos=(0, -2.4, 0), chest=(-6, 4, 0), look=(-6, 0, 0), foot_r=(3.4, 0, 3.2, 0, 30), foot_l=(-3.0, 0, -3.0, 0, 8), aim_r=(.4, -.6, -.6), aim_l=(-.4, -.5, -.6), **JI)
    c.key(2.5, NUKI, ease='out_quad')
    c.key(6, NUKI, hips=(4, 44, 0), hips_pos=(-.6, -2.6, 1.8), torso=(4, 20, 0), chest=(6, 34, 0), look=(0, -20, 0), foot_r=(3.8, 0, -2.6, 0, 20), foot_l=(-3.6, 0, 4.0, 0, 22), knee_r=12, knee_l=14, aim_r=(-.86, .50, -.30), forearm_r=(64, 0, 0), aim_l=(-.60, .30, -.70), forearm_l=(60, 0, 0), ease='out_cubic')
    YOKO = dict(NUKI, hips=(-10, -40, 0), hips_pos=(.6, -5.4, -4.4), torso=(-8, -20, 0), chest=(-8, -34, 0), look=(2, 20, 0), foot_r=(4.2, 0, -7.0, 0, 10), foot_l=(-3.8, 0, 5.6, -30, 26), knee_r=16, knee_l=16, aim_l=(-.90, .10, .50), forearm_l=(30, 0, 0))
    c.key(9, YOKO, hips=(-10, -8, 0), torso=(-8, -4, 0), chest=(-8, -6, 0), look=(2, 0, 0), aim_r=(.10, .02, -1), forearm_r=(2, 0, 0), ease='in_quad')
    c.key(11, YOKO, aim_r=(1, .04, .10), forearm_r=(4, 0, 0), ease='out_quad')
    c.key(14, YOKO, hips_pos=(.8, -5.0, -4.6), chest=(-6, -42, 0), aim_r=(.90, .14, .62), forearm_r=(16, 0, 0), ease='out_quad')
    c.key(19, YOKO, hips_pos=(.6, -4.6, -4.0), aim_r=(.90, -.10, .56), forearm_r=(20, 0, 0), ease='inout_sine')
    c.key(30, END, foot_r=(3.2, 0, 3.0, 0, 30), foot_l=(-2.8, 0, -3.0, 0, 6), ease='inout_sine')
    fp(c, 'r', (0, *off(0)[1:4]), (2.5, (6.0, -10.6, -12.6), (11, -15, -4.4), 30, 'out_quad'), (6, (-7.0, -1.4, -9.4), (3.0, -8.4, -3.6), 60, 'out_cubic'), (9, (3.0, -3.6, -16.4), (8.6, -10.6, -6.0), 10, 'in_quad'), (11, (14.4, -3.6, -9.6), (15.4, -10.4, -3.0), -20, 'out_quad'), (17, (14.6, -5.0, -7.0), (15.6, -11.6, -1.6), -24, 'inout_sine'), off(26))
    c.cam(rot=[[0, 0, 0, 0], [2.5, -2.0, 0, 0, 'out_quad'], [6, .6, -3.0, -1.0, 'out_cubic'], [9.6, -.6, 3.4, 1.6, 'in_quad'], [13, 0, 1.0, .4, 'out_quad'], [20, 0, 0, 0, 'inout_sine']])
    c.ev([8.0, 'sound:taijutsu.whoosh_heavy'], [9, 'fx:core/step_dust@root'])
    return c


def bugu_tuki():
    """柄をつかみ(2.5)、右の腰へ引きつけて低く構え(6)、踏みこんで一直線に突く(9)。突ききった形で止まる(〜15)。"""
    c = cast('jutsu_bugu_tuki', 30, mask='full', fade=(.6, 7))
    c.key(0, BASE, hips=(-6, 4, 0), hips_pos=(0, -2.4, 0), chest=(-6, 4, 0), look=(-6, 0, 0), foot_r=(3.4, 0, 3.2, 0, 30), foot_l=(-3.0, 0, -3.0, 0, 8), aim_r=(.4, -.6, -.6), aim_l=(-.4, -.5, -.6), **JI)
    c.key(2.5, NUKI, ease='out_quad')
    HIKI = dict(NUKI, hips=(-4, 40, 0), hips_pos=(.4, -5.4, 3.4), torso=(-4, 12, 0), chest=(-4, 22, 0), look=(-2, 0, 0), foot_r=(4.0, 0, 7.2, 0, 44), foot_l=(-3.4, 0, -4.4, 0, 6), knee_r=20, knee_l=14)
    c.key(6, HIKI, aim_r=(.50, -.40, .70), forearm_r=(86, 0, 0), aim_l=(-.10, .04, -1), forearm_l=(4, 0, 0), ease='out_cubic')
    TUKI = dict(NUKI, hips=(-14, -30, 0), hips_pos=(0, -7.0, -6.8), torso=(-12, -14, 0), chest=(-14, -26, 0), look=(8, 0, 0), foot_r=(3.4, 0, 6.6, -34, 30), foot_l=(-3.4, 0, -10.4, 0, 4), knee_r=12, knee_l=24)
    c.key(9, TUKI, aim_r=(.0, .02, -1), forearm_r=(0, 0, 0), aim_l=(-.60, -.10, .80), forearm_l=(14, 0, 0), ease='in_cubic')
    c.key(10, TUKI, hips_pos=(0, -7.4, -7.6), aim_r=(.0, .02, -1), aim_l=(-.60, -.06, .84), forearm_l=(10, 0, 0), ease='out_quad')
    c.key(16, TUKI, hips_pos=(0, -7.0, -7.2), aim_r=(.0, .0, -1), forearm_r=(2, 0, 0), aim_l=(-.60, -.14, .80), forearm_l=(16, 0, 0), ease='inout_sine')
    c.key(30, END, foot_r=(3.2, 0, 3.0, 0, 30), foot_l=(-2.8, 0, -3.0, 0, 6), ease='inout_sine')
    fp(c, 'r', (0, *off(0)[1:4]), (2.5, (6.0, -10.6, -12.6), (11, -15, -4.4), 30, 'out_quad'), (6, (9.0, -6.4, -5.6), (13.4, -12.4, .2), 10, 'out_cubic'), (9, (2.4, -3.4, -17.6), (8.0, -10.6, -7.0), 4, 'in_cubic'), (16, (2.6, -3.8, -17.0), (8.2, -11, -6.6), 4, 'inout_sine'), off(26))
    c.cam(rot=[[0, 0, 0, 0], [2.5, -2.0, 0, 0, 'out_quad'], [6, 1.0, 1.2, -.6, 'out_cubic'], [9.4, -1.6, -.8, .6, 'in_cubic'], [13, 0, 0, 0, 'out_quad']])
    c.ev([8.0, 'sound:taijutsu.whoosh_heavy'], [9, 'shake:0.35'], [9, 'fx:core/step_dust@root'])
    return c


def bugu_uti():
    """柄をつかみ(2.5)、両手で担ぎ上げて伸び上がり(6)、膝を落として地面へ叩きつける(9)。反動をこらえる(〜15)。"""
    c = cast('jutsu_bugu_uti', 32, mask='full', fade=(.6, 7))
    c.key(0, BASE, hips=(-6, 4, 0), hips_pos=(0, -2.4, 0), chest=(-6, 4, 0), look=(-6, 0, 0), foot_r=(3.4, 0, 3.2, 0, 30), foot_l=(-3.0, 0, -3.0, 0, 8), aim_r=(.4, -.6, -.6), aim_l=(-.4, -.5, -.6), **JI)
    c.key(2.5, NUKI, ease='out_quad')
    c.key(6, NUKI, hips=(12, 6, 0), hips_pos=(0, .4, 2.0), torso=(12, 4, 0), chest=(20, 6, 0), look=(4, 0, 0), foot_r=(3.6, 1.6, 3.4, -24, 26), foot_l=(-3.4, 0, -2.6, 0, 10), knee_r=6, knee_l=6, aim_r=(.12, 1, .46), forearm_r=(44, 0, 0), aim_l=(-.24, 1, .40), forearm_l=(50, 0, 0), ease='out_cubic')
    UTI = dict(NUKI, hips=(-34, -4, 0), hips_pos=(0, -8.4, -4.0), torso=(-26, -2, 0), chest=(-28, -4, 0), look=(20, 0, 0), foot_r=(4.4, 0, 4.4, -20, 30), foot_l=(-4.0, 0, -7.0, 0, 8), knee_r=26, knee_l=26, aim_r=(.02, -.50, -1), forearm_r=(4, 0, 0), aim_l=(.10, -.46, -1), forearm_l=(8, 0, 0))
    c.key(9, UTI, ease='in_cubic')
    c.key(10.4, UTI, hips_pos=(0, -9.0, -4.4), chest=(-32, -4, 0), ease='out_quad')
    c.key(16, UTI, hips_pos=(0, -8.0, -3.8), chest=(-24, -4, 0), ease='inout_sine')
    c.key(32, END, foot_r=(3.2, 0, 3.0, 0, 30), foot_l=(-2.8, 0, -3.0, 0, 6), ease='inout_sine')
    c.tremble(1.0, 9.4, 13, bones=('chest', 'arm_r', 'arm_l', 'head'))
    fp(c, 'r', (0, *off(0)[1:4]), (2.5, (6.0, -10.6, -12.6), (11, -15, -4.4), 30, 'out_quad'), (6, (4.0, 8.0, -6.4), (11, -1.6, -1.6), 0, 'out_cubic'), (9, (2.0, -8.6, -15.0), (8.0, -13.6, -5.0), 20, 'in_cubic'), (15, (2.2, -8.8, -14.6), (8.2, -13.8, -4.8), 20, 'inout_sine'), off(27))
    fp(c, 'l', off(0), (6, (-2.4, 7.0, -7.0), (-10, -2.6, -2.0), 0, 'out_cubic'), (9, (-1.6, -9.0, -13.4), (-7.4, -14, -4.0), 20, 'in_cubic'), (15, (-1.8, -9.2, -13.0), (-7.6, -14.2, -3.8), 20, 'inout_sine'), off(27))
    c.cam(rot=[[0, 0, 0, 0], [2.5, -2.0, 0, 0, 'out_quad'], [6, 3.6, 0, 0, 'out_cubic'], [9.4, -5.6, 0, 0, 'in_cubic'], [12, -1.0, 0, 0, 'out_quad'], [18, 0, 0, 0, 'inout_sine']])
    c.ev([7.8, 'sound:taijutsu.whoosh_heavy'], [9, 'shake:0.7'], [9, 'fx:core/step_dust@root'])
    return c


# ================================================================ 忍法・千糸の手毬
MARI = dict(BASE, hips=(-6, -8, 0), hips_pos=(0, -2.0, .2), torso=(-5, -3, 0), chest=(-7, -5, 0), look=(-16, 0, 0), foot_r=(3.0, 0, 2.6, 0, 26), foot_l=(-2.8, 0, -2.4, 0, 6), knee_r=12, knee_l=10,
            aimw_r=0, reachw_r=1, reach_r=(3.0, 20, -11), aim_l=(-.62, -.74, .16), forearm_l=(84, 0, 0), elbow_l=26)


def temari_hold():
    """てん(5)・てん(15)・てん(25)。右手で手毬をつく。左手は袂を押さえる。つくほど毬が大きくなり、手は高く、最後は手のひらを毬に当てて半身に引く(31)"""
    c = cast('jutsu_temari_hold', 31, 'hold', mask='full', fade=(2, 2))
    def tuku(t, y0, y1, z, dy, sizumu):
        """t で手が毬に合い、t+1.6 で押し切る"""
        c.key(t, MARI, reach_r=(3.0, y0, z), hips_pos=(0, -1.6 + dy, .2), chest=(-4, -8, 0), look=(-12 + dy * 3, 0, 0), ease='inout_sine')
        c.key(t + 1.8, MARI, reach_r=(2.6, y1, z - .6), hips_pos=(0, -2.8 - sizumu + dy, -.2), hips=(-9, -4, 0), chest=(-13, 1, 2), look=(-18 + dy * 3, 0, 0), ease='out_quad')
        c.key(t + 5.6, MARI, reach_r=(3.2, y1 + 2.4, z + .8), hips_pos=(0, -2.4 + dy, .1), chest=(-9, -4, 0), look=(-20 + dy * 4, 0, 0), ease='inout_sine')
    tuku(0, 20, 14.5, -11.5, 0, 0)
    tuku(10, 24.5, 18.5, -12.0, .2, .4)
    tuku(20, 30, 23.5, -11.0, .5, .9)
    c.key(28, MARI, reach_r=(3.4, 27, -8.6), hips_pos=(0, -2.2, .8), hips=(-4, -16, 0), chest=(-5, -14, 0), look=(-2, 0, 0), foot_r=(3.4, 0, 5.4, -10, 40), aim_l=(-.80, -.45, -.30), forearm_l=(50, 0, 0), ease='inout_sine')
    c.key(31, MARI, reach_r=(3.8, 26, -7.8), hips_pos=(0, -3.4, 1.2), hips=(-5, -26, 0), torso=(-6, -8, 0), chest=(-8, -14, 0), look=(-2, 0, 0), foot_r=(3.8, 0, 6.6, -14, 46), foot_l=(-2.6, 0, -2.6, 0, 4), knee_r=18, knee_l=14, aim_l=(-.86, -.30, -.40), forearm_l=(40, 0, 0), ease='out_quad')
    r = []
    for t, h in ((0, -5.4), (10, -3.4), (20, -1.0)):
        r += [(t, (4.4, h, -12.4), (10, -13.4, -4), -62, 'inout_sine'), (t + 1.8, (3.8, h - 4.6, -14.2), (9.4, -14.6, -5), -76, 'out_quad'), (t + 5.6, (4.4, h - 4.0, -13.0), (9.8, -14.2, -4.4), -68, 'inout_sine')]
    fp(c, 'r', *r, (28, (5.0, -2.0, -12.6), (10.4, -12, -3.6), -20, 'inout_sine'), (31, (5.6, -2.6, -12.0), (10.8, -12.4, -3.2), -12, 'out_quad'))
    fp(c, 'l', off(0), (31, *off(0)[1:4]))
    c.ev([5, 'sound:ninpo.senshi_temari.ten'], [15, 'sound:ninpo.senshi_temari.tenn'], [25, 'sound:ninpo.senshi_temari.tenten'])
    c.cam(rot=[[0, 0, 0, 0], [1.8, -.7, 0, 0, 'out_quad'], [6, 0, 0, 0, 'inout_sine'], [10, .3, 0, 0], [11.8, -1.0, 0, 0, 'out_quad'], [16, 0, 0, 0, 'inout_sine'], [20, .5, 0, 0], [21.8, -1.6, 0, 0, 'out_quad'], [27, 0, 0, 0, 'inout_sine']])
    return c


def temari():
    """回し蹴り。半身に沈み(3)、左足を軸に膝をたたんで振り込み(5.2)、足の甲で毬を蹴り抜く(7)。蹴った勢いのまま独楽のように一回りして(16)、低く止まる"""
    c = cast('jutsu_temari', 32, mask='full', fade=(1, 6))
    K = dict(BASE, hips=(-5, -26, 0), hips_pos=(0, -3.4, 1.2), torso=(-6, -8, 0), chest=(-8, -14, 0), look=(-2, 0, 0), foot_r=(3.8, 0, 6.6, -14, 46), foot_l=(-2.6, 0, -2.6, 0, 4), knee_r=18, knee_l=14,
             aim_r=(.34, -.20, -.95), forearm_r=(30, 0, 0), aim_l=(-.86, -.30, -.40), forearm_l=(40, 0, 0))
    c.key(0, K, **JI)
    c.key(3, K, hips=(-12, -48, 0), hips_pos=(0, -5.4, 1.8), torso=(-10, -10, 0), chest=(-12, -16, 0), foot_r=(4.0, 0, 7.4, -26, 60), knee_r=24, knee_l=22, aim_r=(.95, -.30, .30), forearm_r=(20, 0, 0), aim_l=(-.30, -.05, -1), forearm_l=(30, 0, 0), leg_r=(-20, 0, 10), shin_r=(-70, 0, 0), **JI, ease='out_cubic')
    c.key(5.2, K, hips=(4, 26, 10), hips_pos=(-.6, -1.6, -.6), torso=(2, 2, 6), chest=(2, 0, 8), look=(0, 0, 0), foot_l=(-1.4, 0, -2.6, 0, -40), knee_l=10, footw_r=0, footw_l=1, leg_r=(34, 0, 70), shin_r=(-96, 0, 0), ankle_r=(-24, 0, 0), aim_r=(1, -.05, .55), forearm_r=(12, 0, 0), aim_l=(-.70, .05, -.70), forearm_l=(50, 0, 0), ease='in_quad')
    c.key(7, K, hips=(6, 78, 21), hips_pos=(-1.0, -.8, -1.0), torso=(4, 6, 10), chest=(4, 6, 12), look=(0, 0, 0), foot_l=(-1.0, 0, -2.4, 0, -84), knee_l=6, footw_r=0, footw_l=1, leg_r=(28, 0, 104), shin_r=(-3, 0, 0), ankle_r=(-30, 0, 0), aim_r=(.60, -.30, 1), forearm_r=(10, 0, 0), aim_l=(-1, -.10, .10), forearm_l=(24, 0, 0), ease='out_expo')
    c.key(9.6, K, hips=(2, 142, 12), hips_pos=(-.8, -1.2, -.8), torso=(2, 10, 6), chest=(2, 10, 8), look=(0, 60, 0), foot_l=(-1.0, 0, -2.0, 0, -140), knee_l=8, footw_r=0, footw_l=1, leg_r=(26, 0, 84), shin_r=(-12, 0, 0), ankle_r=(-30, 0, 0), aim_r=(.7, 0, .7), forearm_r=(12, 0, 0), aim_l=(-.7, 0, -.7), forearm_l=(16, 0, 0), aimw_r=.4, aimw_l=.4, arm_r=(10, 0, 78), arm_l=(10, 0, -78), lookw=0, ease='out_quad')
    c.key(13, K, hips=(-6, 262, 4), hips_pos=(-.3, -2.6, -.2), torso=(-4, 8, 0), chest=(-4, 8, 0), look=(0, 0, 0), foot_l=(-1.4, 0, -1.6, 0, -250), knee_l=14, footw_r=0, footw_l=1, leg_r=(40, 0, 40), shin_r=(-60, 0, 0), ankle_r=(-10, 0, 0), forearm_r=(18, 0, 0), forearm_l=(18, 0, 0), aimw_r=0, aimw_l=0, arm_r=(14, 0, 66), arm_l=(14, 0, -66), lookw=0, ease='linear')
    T = dict(K, hips=(-12, 330, 0), hips_pos=(0, -6.6, .6), torso=(-8, -6, 0), chest=(-10, -10, 0), look=(0, 0, 0), foot_r=(4.2, 0, 4.6, 0, 40), foot_l=(-3.4, 0, -4.6, 0, 4), knee_r=24, knee_l=22, aim_r=(.95, -.45, .10), forearm_r=(16, 0, 0), aim_l=(-.35, -.30, -1), forearm_l=(24, 0, 0), leg_r=(20, 0, 14), shin_r=(-40, 0, 0), arm_r=(14, 0, 40), arm_l=(40, 0, -20))
    T['foot_l'] = (-3.4, 0, -4.6, 0, -356)
    c.key(17, T, **JI, ease='out_quad')
    c.key(22, T, hips=(-10, 334, 0), hips_pos=(0, -5.4, .5), chest=(-8, -8, 0), **JI, ease='inout_sine')
    e = dict(END)
    e['hips'] = (END['hips'][0], END['hips'][1] + 360, END['hips'][2])
    c.key(32, e, foot_r=(3.0, 0, 3.0, 0, 28), foot_l=(-2.8, 0, -3.0, 0, -354), leg_r=(0, 0, 0), shin_r=(0, 0, 0), lookw=1, **JI, ease='inout_sine')
    fp(c, 'r', (0, (5.6, -2.6, -12.0), (10.8, -12.4, -3.2), -12), (3, (8.8, -8.0, -9.0), (13, -14.4, -2), 40, 'out_cubic'), (7, (10.8, -6.2, -7.0), (14.6, -12, -1), 80, 'out_expo'), (13, (8.0, -8.4, -10), (12.6, -14.4, -3), 50, 'inout_sine'), off(24))
    fp(c, 'l', off(0), (3, (-3.4, -5.6, -13.4), (-9.4, -12.6, -5), 40, 'out_cubic'), (7, (-9.0, -7.4, -9.6), (-13, -13.6, -2), 70, 'out_expo'), (13, (-7.0, -9.4, -10), (-12, -15, -3), 50, 'inout_sine'), off(22))
    c.cam(rot=[[0, 0, 0, 0], [3, -1.6, 2.4, 1.0, 'out_cubic'], [7, 1.8, -4.6, -3.4, 'out_expo'], [10, .4, -1.6, -1.2, 'inout_sine'], [16, 0, 0, 0, 'inout_sine']])
    c.ev([5.4, 'sound:taijutsu.whoosh_heavy'], [7, 'shake:0.6'], [7, 'fx:core/step_dust@root'], [16.5, 'fx:core/step_dust@root'])
    return c


# ================================================================ 瞳術・逆さ井戸
IDO = dict(BASE, hips=(3, -10, 0), hips_pos=(0, -2.4, .8), torso=(4, -4, 0), chest=(6, -6, 0), look=(20, 0, 0), foot_r=(3.6, 0, 3.4, 0, 30), foot_l=(-3.2, 0, -3.2, 0, 4), knee_r=16, knee_l=12,
           aimw_r=0, aimw_l=0, reachw_r=1, reachw_l=1, reach_r=(1.4, 29, -9), reach_l=(-1.0, 21, -8.6))


def ido_hold():
    """見えない釣瓶の綱を、右・左と手繰り下ろす。空の井戸から目を離さない。一巡 16"""
    c = cast('jutsu_ido_hold', 16, 'loop', mask='upper', fade=(4, 3))
    a = dict(IDO, reach_r=(1.6, 31.0, -8.0), reach_l=(-1.4, 17.5, -8.8), chest=(9, -12, -3), torso=(5, -5, 0))
    b = dict(IDO, reach_r=(1.4, 17.5, -8.8), reach_l=(-1.6, 31.0, -8.0), chest=(6, 8, 3), torso=(3, 4, 0), hips_pos=(0, -3.0, .8))
    c.key(0, a, ease='inout_sine')
    c.key(4, a, reach_r=(1.0, 24.5, -10.6), reach_l=(-3.2, 23.5, -6.2), chest=(7, -2, 0), ease='in_quad')
    c.key(8, b, ease='out_quad')
    c.key(12, b, reach_l=(-1.0, 24.5, -10.6), reach_r=(3.2, 23.5, -6.2), chest=(7, 0, 0), ease='in_quad')
    c.key(16, a, ease='out_quad')
    up, dn, md, bk = ((2.4, 3.6, -11.6), (8.6, -4.6, -5.0), -10), ((2.8, -8.2, -12.0), (9.0, -14.0, -5.2), 18), ((2.2, -2.2, -13.6), (8.6, -9.6, -6.0), 4), ((5.4, -3.4, -9.6), (11.0, -10.0, -3.4), 0)
    fp(c, 'r', (0, *up), (4, *md, 'in_quad'), (8, *dn, 'out_quad'), (12, *bk, 'in_quad'), (16, *up, 'out_quad'))
    kg = lambda q: tuple((-q[0][0], *q[0][1:]) if k == 0 else (-q[1][0], *q[1][1:]) if k == 1 else q[2] for k in range(3))
    c._fp_teiban['l'] = []
    c.view('l', [(0, *kg(dn)), (4, *kg(bk), 'in_quad'), (8, *kg(up), 'out_quad'), (12, *kg(md), 'in_quad'), (16, *kg(dn), 'out_quad')])
    c.cam(rot=[[0, .3, .2, .3], [8, .3, -.2, -.3, 'inout_sine'], [16, .3, .2, .3, 'inout_sine']])
    return c


def ido():
    """綱を握ったまま伸び上がり(2.5)、井戸ごと引き落とすように両手を振り下ろす(5)。水の柱が落ちるのを、低く構えて受ける"""
    c = cast('jutsu_ido', 34, mask='full', fade=(1.5, 7))
    c.key(0, IDO, **JI)
    c.key(2.8, IDO, reach_r=(2.0, 33.5, -5.5), reach_l=(-2.0, 32.5, -6.0), hips=(8, 0, 0), hips_pos=(0, .2, 1.4), torso=(8, 0, 0), chest=(14, 0, 0), look=(26, 0, 0), foot_r=(3.6, 1.0, 3.2, -22, 26), knee_r=4, knee_l=4, **JI, ease='out_cubic')
    D = dict(IDO, reach_r=(4.6, 8.5, -8.6), reach_l=(-4.6, 8.5, -8.8), hips=(-26, 0, 0), hips_pos=(0, -7.4, -1.6), torso=(-20, 0, 0), chest=(-24, 0, 0), look=(6, 0, 0), foot_r=(4.8, 0, 4.4, -16, 30), foot_l=(-4.4, 0, -5.0, 0, 6), knee_r=26, knee_l=26)
    c.key(5, D, **JI, ease='in_cubic')
    c.key(6.6, D, hips_pos=(0, -8.2, -1.8), chest=(-28, 0, 0), **JI, ease='out_quad')
    c.key(18, D, hips_pos=(0, -7.0, -1.2), chest=(-18, 0, 0), look=(8, 0, 0), reach_r=(5.0, 10, -8.0), reach_l=(-5.0, 10, -8.2), **JI, ease='inout_sine')
    c.key(34, END, foot_r=(3.2, 0, 3.0, 0, 30), foot_l=(-2.8, 0, -3.0, 0, 6), reachw_r=0, reachw_l=0, **JI, ease='inout_sine')
    c.tremble(.9, 5.4, 11, bones=('chest', 'arm_r', 'arm_l', 'head'))
    both(c, [(0, (2.8, -2.0, -12.0), (8.8, -9.6, -5.2), 0, 'out_quad'), (2.8, (3.4, 6.4, -8.6), (9.4, -2.0, -3.4), -10, 'out_cubic'), (5, (5.6, -9.6, -11.6), (11, -15.2, -4.4), 24, 'in_cubic'), (16, (5.8, -9.2, -11.4), (11.2, -15.0, -4.2), 24, 'inout_sine'), off(26)])
    c.cam(rot=[[0, 0, 0, 0], [2.8, 2.6, 0, 0, 'out_cubic'], [5.4, -4.6, 0, 0, 'in_cubic'], [8.4, -.8, 0, 0, 'out_quad'], [14, 0, 0, 0, 'inout_sine']])
    c.ev([4, 'sound:taijutsu.whoosh_heavy'], [5, 'fx:core/step_dust@root'])
    return c


# ================================================================ 封印・縛鎖陣
def bakusa():
    """二本指を筆にして、足もとから大きく一円を引き(〜7)、掌で地を打つ(9)。拳を握って鎖を引き寄せること二度(23・31)、握ったまま保つ"""
    c = cast('jutsu_bakusa', 52, mask='full', fade=(1, 6))
    K = dict(BASE, hips=(-10, -10, 0), hips_pos=(0, -4.2, .4), torso=(-10, -6, 0), chest=(-12, -10, 0), look=(-6, 0, 0), foot_r=(4.2, 0, 4.2, -8, 34), foot_l=(-3.6, 0, -4.0, 0, 6), knee_r=22, knee_l=20,
             aim_l=(-.40, -.55, -.70), forearm_l=(60, 0, 0), reachw_r=0, reach_r=(2.6, 12, -10))
    c.key(0, K, aim_r=(-.55, -.55, -.75), forearm_r=(30, 0, 0), chest=(-12, 16, 0), **JI)
    c.key(3, K, aim_r=(-.15, -.45, -1), forearm_r=(6, 0, 0), chest=(-18, 10, 0), hips=(-14, 6, 0), look=(-14, 6, 0), **JI, ease='in_quad')
    c.key(5.4, K, aim_r=(.95, -.35, -.35), forearm_r=(4, 0, 0), chest=(-12, -26, -4), torso=(-10, -14, 0), hips=(-10, -20, 0), look=(-12, -10, 0), **JI, ease='linear')
    c.key(7.2, K, aim_r=(.55, .75, .20), forearm_r=(34, 0, 0), chest=(2, -20, 0), torso=(0, -10, 0), hips=(-4, -16, 0), hips_pos=(0, -2.6, .8), look=(-6, 0, 0), **JI, ease='out_quad')
    U = dict(K, hips=(-34, 0, 0), hips_pos=(0, -8.2, -1.0), torso=(-26, 4, 0), chest=(-26, 10, 0), look=(12, 0, 0), foot_r=(4.4, 0, 6.6, -40, 26), foot_l=(-3.8, 0, -4.8, 0, 8), knee_r=34, knee_l=30, aimw_r=0, reachw_r=1, reach_r=(2.4, 1.0, -11.5), aim_l=(-.85, -.30, .30), forearm_l=(40, 0, 0))
    c.key(9, U, **JI, ease='in_cubic')
    c.key(10.2, U, hips_pos=(0, -8.8, -1.2), chest=(-30, 10, 0), **JI, ease='out_quad')
    c.key(18.5, U, hips_pos=(0, -7.8, -.9), chest=(-23, 8, 0), look=(16, 0, 0), **JI, ease='inout_sine')
    M = dict(K, hips=(-8, -8, 0), hips_pos=(0, -4.4, .2), torso=(-8, -4, 0), chest=(-10, -4, 0), look=(-4, 0, 0), aim_r=(.18, -.02, -1), forearm_r=(12, 0, 0), aim_l=(-.22, -.05, -1), forearm_l=(14, 0, 0))
    c.key(21, M, **JI, ease='out_quad')                       # 両手を前へ突き出し、握る
    H1 = dict(M, hips=(2, -22, 0), hips_pos=(0, -5.2, 2.2), torso=(4, -10, 0), chest=(8, -22, -4), look=(-4, 0, 0), aim_r=(.72, -.30, .28), forearm_r=(86, 0, 0), aim_l=(-.30, -.10, -1), forearm_l=(26, 0, 0), foot_r=(4.4, 0, 6.2, -10, 40), knee_r=26)
    c.key(24, H1, **JI, ease='out_expo')
    c.key(28.6, M, hips_pos=(0, -4.6, .6), aim_l=(-.12, -.02, -1), **JI, ease='inout_sine')
    H2 = dict(M, hips=(4, 16, 0), hips_pos=(0, -6.0, 2.8), torso=(6, 8, 0), chest=(10, 16, 4), look=(-4, 0, 0), aim_r=(.50, -.36, .10), forearm_r=(96, 0, 0), aim_l=(-.66, -.34, .22), forearm_l=(92, 0, 0), foot_r=(4.6, 0, 6.8, -14, 40), knee_r=30, knee_l=24)
    c.key(32, H2, **JI, ease='out_expo')
    c.key(42, H2, hips_pos=(0, -5.4, 2.4), chest=(6, 12, 3), **JI, ease='inout_sine')
    c.key(52, END, reachw_r=0, foot_r=(3.2, 0, 3.0, 0, 30), foot_l=(-2.8, 0, -3.0, 0, 6), **JI, ease='inout_sine')
    c.tremble(.7, 32, 43, bones=('chest', 'arm_r', 'arm_l', 'head'))
    fp(c, 'r', (0, (-1.6, -6.4, -12.0), (5.6, -13.6, -5.0), 10), (3, (-2.4, -7.2, -14.6), (5.0, -14.4, -6.6), 8, 'in_quad'), (5.4, (9.6, -6.6, -11.6), (13.6, -13.4, -4), 20, 'linear'), (7.2, (8.0, 3.4, -8.0), (12.6, -5.2, -2.6), 0, 'out_quad'), (9, (2.0, -11.4, -12.4), (8.0, -16, -4.6), 6, 'in_cubic'),
       (18.5, (2.0, -11.2, -12.2), (8.0, -15.8, -4.6), 6), (21, (2.8, -4.6, -14.6), (8.6, -11.6, -6.4), 30, 'out_quad'), (24, (6.6, -7.8, -8.0), (12.2, -13.4, -2.0), 60, 'out_expo'), (28.6, (3.0, -4.8, -14.2), (8.8, -11.8, -6.2), 32, 'inout_sine'), (32, (5.6, -7.6, -7.6), (11.6, -13.4, -1.8), 62, 'out_expo'), (42, (5.6, -7.4, -8.0), (11.6, -13.2, -2.0), 60, 'inout_sine'), off(49))
    fp(c, 'l', off(0), (18.5, *off(0)[1:4]), (21, (-2.6, -4.8, -14.0), (-8.6, -11.8, -6.0), 30, 'out_quad'), (24, (-3.4, -4.4, -13.6), (-9.0, -11.4, -5.8), 34, 'out_expo'), (28.6, (-2.4, -4.6, -14.8), (-8.4, -11.6, -6.4), 30, 'inout_sine'), (32, (-5.6, -7.6, -7.6), (-11.6, -13.4, -1.8), 62, 'out_expo'), (42, (-5.6, -7.4, -8.0), (-11.6, -13.2, -2.0), 60, 'inout_sine'), off(49))
    c.cam(rot=[[0, 0, 0, 0], [3, -1.4, -1.6, 0, 'in_quad'], [5.4, -.8, 2.0, 0], [7.2, 1.4, .8, 0, 'out_quad'], [9.4, -4.6, 0, 0, 'in_cubic'], [12, -1.0, 0, 0, 'out_quad'], [21, 0, 0, 0, 'inout_sine'], [24, 2.4, 1.2, 1.0, 'out_expo'], [28.6, 0, 0, 0, 'inout_sine'], [32, 3.0, 0, 0, 'out_expo'], [40, 0, 0, 0, 'inout_sine']])
    c.ev([2.4, 'sound:taijutsu.whoosh_heavy'], [9, 'shake:0.5'], [9, 'fx:core/step_dust@root'], [24, 'fx:core/step_dust@root'], [32, 'fx:core/step_dust@root'])
    return c


def bakusa_simeru():
    """締め上げ: 拳を天へ突き上げて吊り(5)、一拍おいて、膝をつくほど叩き落とす(14)"""
    c = cast('jutsu_bakusa_simeru', 34, mask='full', fade=(1, 6))
    c.key(0, BASE, hips=(-12, 8, 0), hips_pos=(0, -5.6, 0), chest=(-14, 14, 0), look=(-4, 0, 0), foot_r=(3.8, 0, 3.8, 0, 30), foot_l=(-3.4, 0, -3.4, 0, 6), knee_r=22, knee_l=20, aim_r=(.20, -.80, -.60), forearm_r=(60, 0, 0), aim_l=(-.5, -.5, -.6), forearm_l=(60, 0, 0), **JI)
    A = dict(BASE, hips=(8, -10, 0), hips_pos=(0, .8, .4), torso=(8, -6, 0), chest=(12, -12, 6), look=(18, 0, 0), foot_r=(3.6, .8, 3.4, -20, 28), foot_l=(-3.2, 0, -3.4, 0, 6), knee_r=4, knee_l=4, aim_r=(.14, 1, -.10), forearm_r=(8, 0, 0), aim_l=(-.62, -.62, .30), forearm_l=(60, 0, 0), reachw_r=0, reach_r=(2.6, 12, -10))
    c.key(5, A, **JI, ease='out_expo')
    c.key(11, A, hips_pos=(0, 1.4, .8), chest=(16, -14, 6), forearm_r=(20, 0, 0), **JI, ease='inout_sine')
    D = dict(BASE, hips=(-32, 6, 0), hips_pos=(0, -8.2, -1.6), torso=(-24, 4, 0), chest=(-26, 12, 0), look=(14, 0, 0), foot_r=(4.4, 0, 6.4, -40, 28), foot_l=(-3.8, 0, -5.2, 0, 8), knee_r=34, knee_l=30, aimw_r=0, reachw_r=1, reach_r=(2.4, 1.0, -11.5), aim_l=(-.90, -.05, .45), forearm_l=(20, 0, 0))
    c.key(14, D, **JI, ease='in_cubic')
    c.key(15.6, D, hips_pos=(0, -8.8, -1.8), chest=(-30, 12, 0), **JI, ease='out_quad')
    c.key(23, D, hips_pos=(0, -7.6, -1.4), chest=(-22, 10, 0), **JI, ease='inout_sine')
    c.key(34, END, reachw_r=0, foot_r=(3.2, 0, 3.0, 0, 30), foot_l=(-2.8, 0, -3.0, 0, 6), **JI, ease='inout_sine')
    fp(c, 'r', (0, (3.6, -8.2, -11.0), (9.4, -14.4, -4.0), 40), (5, (3.0, 5.0, -8.4), (8.8, -3.4, -3.0), 0, 'out_expo'), (11, (3.0, 5.6, -7.8), (8.8, -2.8, -2.6), 0, 'inout_sine'), (14, (2.2, -11.0, -12.4), (8.2, -16, -4.6), 10, 'in_cubic'), (22, (2.4, -10.6, -12.0), (8.4, -15.6, -4.4), 12, 'inout_sine'), off(30))
    fp(c, 'l', off(0), (5, *off(0)[1:4]))
    c.cam(rot=[[0, 0, 0, 0], [5, 3.2, 0, 0, 'out_expo'], [11, 2.2, 0, 0, 'inout_sine'], [14.4, -5.0, 0, 0, 'in_cubic'], [18, -.6, 0, 0, 'out_quad'], [24, 0, 0, 0, 'inout_sine']])
    c.ev([3, 'sound:taijutsu.whoosh_heavy'], [12.4, 'sound:taijutsu.whoosh_heavy'], [14, 'shake:0.8'], [14, 'fx:core/step_dust@root'])
    return c


# ================================================================ 忍法・折鶴の舞
def orizuru():
    """懐から紙束を抜き(3)、身を縮めて(4.6)、胸をひらいて両手で頭上へ撒く(6)。舞い上がる紙を見上げ、両腕をゆっくり翼のように下ろし(24)、口元で刀印(32)、鶴を行かせる方へ指を伸ばす(38)。"""
    c = cast('jutsu_orizuru', 60, mask='full', fade=(1, 8))
    A = dict(BASE, hips=(-4, 12, 0), hips_pos=(0, -2.0, 0), torso=(-5, 6, 0), chest=(-5, 8, 0), foot_r=(3.2, 0, 3.4, 0, 30), foot_l=(-2.8, 0, -2.6, 0, -4), knee_r=12, knee_l=10, **JI)
    c.key(0, A, look=(-6, 4, 0), aim_r=(-.20, -.40, -.90), forearm_r=(100, 0, 0), aim_l=(-.30, -.86, -.36), forearm_l=(60, 0, 0))
    c.key(3, A, look=(-12, 8, 0), aim_r=(-.36, -.24, -.90), forearm_r=(112, 0, 0), aim_l=(.06, -.62, -.78), forearm_l=(92, 0, 0), ease='out_quad')
    c.key(4.6, A, hips=(-14, 4, 0), hips_pos=(0, -3.0, -.4), torso=(-14, 2, 0), chest=(-16, 0, 0), look=(-10, 0, 0), aim_r=(.06, -.66, -.76), forearm_r=(104, 0, 0), aim_l=(-.06, -.66, -.76), forearm_l=(104, 0, 0), ease='inout_sine')
    U = dict(A, hips=(6, 0, 0), hips_pos=(0, -.5, -.6), torso=(9, 0, 0), chest=(15, 0, 0), foot_r=(3.2, .6, 3.4, -14, 30), knee_r=4, knee_l=4)
    c.key(6.2, U, look=(24, 0, 0), aim_r=(.44, .86, -.34), forearm_r=(12, 0, 0), aim_l=(-.44, .86, -.34), forearm_l=(12, 0, 0), ease='in_quad')
    c.key(8, U, look=(32, 0, 0), aim_r=(.66, .76, .02), forearm_r=(6, 0, 0), aim_l=(-.66, .76, .02), forearm_l=(6, 0, 0), ease='out_quad')
    c.key(14, U, hips_pos=(0, -1.0, -.4), chest=(12, 0, 0), look=(34, 10, 0), aim_r=(.80, .60, .02), forearm_r=(12, 0, 0), aim_l=(-.80, .60, .02), forearm_l=(12, 0, 0), ease='inout_sine')
    c.key(24, A, hips=(0, 6, 0), hips_pos=(0, -1.8, 0), torso=(2, 3, 0), chest=(4, 4, 0), look=(16, -10, 0), aim_r=(.96, -.10, -.18), forearm_r=(16, 0, 0), aim_l=(-.96, -.10, -.18), forearm_l=(16, 0, 0), ease='inout_sine')
    I = dict(A, hips=(-6, 20, 0), hips_pos=(0, -2.6, .3), torso=(-3, 8, 0), chest=(-3, 10, 0), look=(-2, 2, 0), aim_l=(-.16, -.66, -.74), forearm_l=(84, 0, 0))
    c.key(31, I, aim_r=(.18, -.14, -.98), forearm_r=(116, 0, 0), ease='inout_sine')
    c.key(36, I, hips=(-4, 26, 0), chest=(-1, 14, 0), aim_r=(.24, -.06, -.96), forearm_r=(120, 0, 0), ease='inout_sine')
    S = dict(A, hips=(-10, -16, 0), hips_pos=(0, -3.0, -1.6), torso=(-7, -8, 0), chest=(-6, -12, 0), look=(-1, 0, 0), aim_l=(-.62, -.62, .48), forearm_l=(40, 0, 0))
    c.key(38.4, S, aim_r=(.02, .02, -1), forearm_r=(4, 0, 0), ease='in_quad')
    c.key(50, S, hips=(-9, -12, 0), hips_pos=(0, -2.8, -1.4), aim_r=(.10, .04, -1), forearm_r=(8, 0, 0), ease='inout_sine')
    c.key(60, END, foot_r=(3.0, 0, 3.0, 0, 28), foot_l=(-2.8, 0, -2.4, 0, -4), ease='inout_sine')
    fp(c, 'r', (0, (2.6, -7.6, -10.4), (9.4, -13.6, -3.6), -40), (3, (.6, -5.6, -9.8), (8.6, -11.6, -3.2), -50, 'out_quad'), (4.6, (2.2, -7.2, -10.6), (9.2, -13.4, -3.6), -60, 'inout_sine'), (6.4, (6.8, 1.6, -12.4), (12, -5.6, -5.0), -96, 'in_quad'),
       (9, (8.8, 2.6, -11.6), (13.4, -4.6, -4.4), -104, 'out_quad'), (15, (10.2, 1.2, -11.2), (14, -6, -4.2), -100, 'inout_sine'), (24, (11.6, -5.4, -11), (15, -12, -4), -84, 'inout_sine'), (31, (2.6, -3.6, -11.6), (9.4, -10.8, -4.6), 4, 'inout_sine'), (36, (3.0, -3.2, -10.8), (9.8, -10.4, -4), 4, 'inout_sine'), (38.6, (2.2, -4.4, -16.4), (8.8, -10.8, -7), 0, 'in_quad'), (50, (2.8, -4.6, -15.6), (9.2, -11.0, -6.6), 0, 'inout_sine'), off(58))
    fp(c, 'l', (0, *FP_OFF_L), (3, (-2.0, -8.2, -10.2), (-9.2, -14, -3.6), 40, 'out_quad'), (4.6, (-2.2, -7.2, -10.6), (-9.2, -13.4, -3.6), 60, 'inout_sine'), (6.4, (-6.8, 1.6, -12.4), (-12, -5.6, -5.0), 96, 'in_quad'), (9, (-8.8, 2.6, -11.6), (-13.4, -4.6, -4.4), 104, 'out_quad'), (15, (-10.2, 1.2, -11.2), (-14, -6, -4.2), 100, 'inout_sine'), (24, (-11.6, -5.4, -11), (-15, -12, -4), 84, 'inout_sine'), (30, *FP_OFF_L, 'inout_sine'))
    c.cam(rot=[[0, 0, 0, 0], [4.6, -2.6, 0, 0, 'inout_sine'], [6.6, 5.4, 0, 0, 'in_quad'], [14, 4.0, 0, 0, 'inout_sine'], [26, 0, 0, 0, 'inout_sine'], [38.4, -1.6, 0, 0, 'in_quad'], [50, 0, 0, 0, 'inout_sine']])
    return c


def matagu():
    """縮地: 畳んだ道を、ひと足でまたぐ。右足を高く上げ(2.4)、遠くへ踏み下ろす(5)。左足が後から越えてきて(8.5)、ふり返らずに立つ"""
    c = cast('jutsu_matagu', 18, mask='full', fade=(1, 6))
    A = dict(BASE, hips=(-3, 6, 0), hips_pos=(0, -2.0, .6), torso=(-3, 4, 0), chest=(-3, 6, 0), look=(-2, 0, 0), foot_r=(2.4, 0, 2.6, 0, 8), foot_l=(-2.4, 0, -1.0, 0, 2))
    c.key(0, A, aim_r=(-.06, .04, -1), forearm_r=(6, 0, 0), aim_l=(-.30, -.86, .30), forearm_l=(60, 0, 0))
    c.key(2.4, A, hips=(4, 14, 3), hips_pos=(0, .5, -1.2), torso=(4, 6, -2), chest=(6, 10, 0), look=(-10, -4, 0), foot_r=(2.0, 9.5, -6.4, 14, 4), foot_l=(-2.0, .8, 3.6, -26, 2), knee_r=8,
          aim_r=(.62, -.42, .56), forearm_r=(38, 0, 0), aim_l=(-.34, -.10, -.92), forearm_l=(52, 0, 0), ease='out_quad')
    c.key(5.0, A, hips=(-9, -10, 0), hips_pos=(0, -3.6, -5.0), torso=(-7, -5, 0), chest=(-6, -8, 0), look=(4, 4, 0), foot_r=(2.2, 0, -11.0, 0, 2), foot_l=(-2.0, 2.0, 7.4, -52, 2),
          aim_r=(.36, -.76, .52), forearm_r=(30, 0, 0), aim_l=(-.56, -.70, -.40), forearm_l=(44, 0, 0), ease='in_quad')
    c.key(8.0, A, hips=(-4, 4, -2), hips_pos=(0, -1.4, -2.2), torso=(-3, 2, 0), chest=(-2, 4, 0), look=(2, 0, 0), foot_r=(2.4, 0, -3.4, 0, 6), foot_l=(-2.0, 6.0, -2.6, -10, 2), knee_l=8,
          aim_r=(.22, -.94, -.20), forearm_r=(26, 0, 0), aim_l=(-.30, -.92, .20), forearm_l=(26, 0, 0), ease='inout_sine')
    c.key(11.0, A, hips=(-3, -6, 0), hips_pos=(0, -2.2, -.6), foot_r=(2.4, 0, 1.4, 0, 14), foot_l=(-2.4, 0, -2.8, 0, 0), aim_r=(.20, -.96, -.10), forearm_r=(24, 0, 0), aim_l=(-.22, -.95, -.12), forearm_l=(24, 0, 0), ease='out_quad')
    c.key(18, END, foot_r=(2.6, 0, 1.6, 0, 16), foot_l=(-2.5, 0, -1.6, 0, 2), ease='inout_sine')
    fp(c, 'r', (0, (4.6, -5.9, -14.6), (9.6, -10.6, -4.6), 88), (2.4, (8.8, -8.6, -10.4), (13, -13, -3.4), 40, 'out_quad'), (5, (9.4, -9.4, -8.6), (13.4, -14, -3), 20, 'in_quad'), off(12))
    fp(c, 'l', (0, *FP_OFF_L), (2.4, (-6.2, -5.4, -12.2), (-11, -11.6, -4.2), 30, 'out_quad'), (5, (-8.0, -8.0, -10.2), (-12.4, -13, -3.6), 20, 'in_quad'), (12, *FP_OFF_L))
    c.cam(rot=[[0, 0, 0, 0], [2.4, 1.8, -1.0, 1.2, 'out_quad'], [5, -2.6, 1.0, -1.0, 'in_quad'], [9, .5, 0, .3, 'inout_sine'], [14, 0, 0, 0, 'inout_sine']])
    return c


MK = dict(BASE, hips=(-3, 0, 0), hips_pos=(0, -2.6, .4), torso=(-3, 0, 0), chest=(-1, 0, 0), look=(-1, 0, 0), foot_r=(3.6, 0, 2.6, 0, 26), foot_l=(-3.4, 0, -2.2, 0, -8), knee_r=12, knee_l=12)
MK_O = dict(aim_r=(.88, .10, -.62), forearm_r=(10, 0, 0), aim_l=(-.88, .10, -.62), forearm_l=(10, 0, 0))


def makimono():
    """巻物納め: 胸の前で両手を合わせ(1.5)、横一文字に引きひらいて(5)、紙を張ったまま受ける。止まっているあいだも、紙に引かれて肩がかすかに動く"""
    c = cast('jutsu_makimono', 56, mask='full', fade=(1, 6))
    c.key(0, MK, aim_r=(-.30, -.30, -.90), forearm_r=(70, 0, 0), aim_l=(.30, -.30, -.90), forearm_l=(70, 0, 0))
    c.key(1.5, MK, hips_pos=(0, -3.0, .8), chest=(-8, 0, 0), look=(2, 0, 0), aim_r=(-.20, -.06, -1), forearm_r=(84, 0, 0), aim_l=(.20, -.06, -1), forearm_l=(84, 0, 0), ease='out_quad')
    c.key(5, MK, hips_pos=(0, -2.4, -.2), chest=(6, 0, 0), **MK_O, ease='out_expo')
    for t, a in ((14, 1), (24, -1), (34, 1), (44, -1)):
        c.key(t, dict(MK, **MK_O), hips_pos=(.12 * a, -2.7, 0), chest=(3 + a, 1.6 * a, 0), look=(-1, -1.5 * a, 0), aim_r=(.88, .10 + .03 * a, -.62), aim_l=(-.88, .10 - .03 * a, -.62), ease='inout_sine')
    c.key(56, dict(MK, **MK_O), ease='inout_sine')
    fp(c, 'r', (0, (3.0, -6.4, -11.2), (9.4, -12.4, -4), 0), (1.5, (1.6, -5.2, -11.8), (9.0, -11.6, -4), 0, 'out_quad'), (5, (11.4, -4.4, -13.0), (14.4, -11.0, -4.4), 20, 'out_expo'), (30, (11.6, -4.7, -13.0), (14.4, -11.2, -4.4), 22, 'inout_sine'), (56, (11.4, -4.4, -13.0), (14.4, -11.0, -4.4), 20, 'inout_sine'))
    fp(c, 'l', (0, (-3.0, -6.4, -11.2), (-9.4, -12.4, -4), 0), (1.5, (-1.6, -5.2, -11.8), (-9.0, -11.6, -4), 0, 'out_quad'), (5, (-11.4, -4.4, -13.0), (-14.4, -11.0, -4.4), -20, 'out_expo'), (30, (-11.6, -4.7, -13.0), (-14.4, -11.2, -4.4), -22, 'inout_sine'), (56, (-11.4, -4.4, -13.0), (-14.4, -11.0, -4.4), -20, 'inout_sine'))
    return c


def makimono_maku():
    """巻き取る: 両手を真ん中へ寄せ(8)、くるりと返して紐を締め(9.5)、右手で腰のうしろへ差す(13)"""
    c = cast('jutsu_makimono_maku', 20, mask='full', fade=(1, 6))
    c.key(0, dict(MK, **MK_O))
    c.key(7.5, MK, hips_pos=(0, -2.9, .6), chest=(-5, 0, 0), look=(-14, 0, 0), aim_r=(-.14, -.10, -1), forearm_r=(80, 0, 0), aim_l=(.14, -.10, -1), forearm_l=(80, 0, 0), ease='inout_sine')
    c.key(9.5, MK, hips_pos=(0, -2.6, .4), chest=(-3, 6, 0), look=(-12, 4, 0), aim_r=(-.02, .06, -1), forearm_r=(88, 0, 0), aim_l=(.20, -.20, -1), forearm_l=(84, 0, 0), ease='out_quad')
    c.key(13, MK, hips=(-2, -8, 0), chest=(2, -16, 0), look=(0, 10, 0), aim_r=(.42, -.66, .62), forearm_r=(74, 0, 0), aim_l=(-.24, -.90, -.36), forearm_l=(34, 0, 0), ease='inout_sine')
    c.key(20, END, foot_r=(3.2, 0, 2.2, 0, 22), foot_l=(-3.0, 0, -1.8, 0, -4), ease='inout_sine')
    fp(c, 'r', (0, (11.4, -4.4, -13.0), (14.4, -11.0, -4.4), 20), (7.5, (2.0, -5.6, -11.8), (9.2, -11.8, -4), 0, 'inout_sine'), (9.5, (2.4, -4.6, -11.4), (9.4, -11.4, -4), -40, 'out_quad'), off(14))
    fp(c, 'l', (0, (-11.4, -4.4, -13.0), (-14.4, -11.0, -4.4), -20), (7.5, (-2.0, -5.6, -11.8), (-9.2, -11.8, -4), 0, 'inout_sine'), (9.5, (-2.2, -6.2, -11.6), (-9.2, -12.2, -4), 10, 'out_quad'), (14, *FP_OFF_L))
    return c


def makimono_nage():
    """腰の巻物を抜き(3)、下からすくうように空へ放る(6)。見上げて(12)、紙の向こうの敵へ、開いた手を突き出す(15)"""
    c = cast('jutsu_makimono_nage', 40, mask='full', fade=(1, 7))
    c.key(0, MK, hips=(-2, -8, 0), chest=(0, -12, 0), aim_r=(.42, -.66, .62), forearm_r=(74, 0, 0), aim_l=(-.30, -.84, -.44), forearm_l=(46, 0, 0))
    c.key(3, MK, hips=(-8, -10, 0), hips_pos=(0, -4.2, .2), torso=(-8, -6, 0), chest=(-8, -14, 0), look=(6, 8, 0), aim_r=(.26, -.92, -.28), forearm_r=(30, 0, 0), aim_l=(-.40, -.60, -.70), forearm_l=(50, 0, 0), ease='out_quad')
    U = dict(MK, hips=(4, 8, 0), hips_pos=(0, -.8, -.8), torso=(6, 4, 0), chest=(10, 8, 0), foot_r=(3.4, .8, 2.2, -18, 24), knee_r=6, knee_l=6)
    c.key(5.6, U, look=(26, 0, 0), aim_r=(.10, .92, -.40), forearm_r=(6, 0, 0), aim_l=(-.56, -.40, -.72), forearm_l=(40, 0, 0), ease='in_quad')
    c.key(12, U, hips_pos=(0, -1.4, -.4), look=(28, 0, 0), aim_r=(.22, .86, -.46), forearm_r=(16, 0, 0), aim_l=(-.50, -.56, -.66), forearm_l=(44, 0, 0), ease='inout_sine')
    S = dict(MK, hips=(-9, 14, 0), hips_pos=(0, -3.2, -1.8), torso=(-7, 8, 0), chest=(-5, 12, 0), look=(4, -4, 0))
    c.key(15, S, aim_r=(-.04, .10, -1), forearm_r=(4, 0, 0), aim_l=(-.66, -.62, .42), forearm_l=(44, 0, 0), ease='in_quad')
    c.key(32, S, hips_pos=(0, -3.0, -1.6), aim_r=(.02, .12, -1), forearm_r=(8, 0, 0), aim_l=(-.64, -.64, .40), forearm_l=(46, 0, 0), ease='inout_sine')
    c.key(40, END, foot_r=(3.2, 0, 2.2, 0, 22), foot_l=(-3.0, 0, -1.8, 0, -4), ease='inout_sine')
    fp(c, 'r', (0, *off(0)[1:4]), (3, (5.4, -8.4, -10.8), (11.4, -14, -3.8), -30, 'out_quad'), (5.6, (4.4, 2.8, -13.0), (10.0, -5.0, -5.0), -60, 'in_quad'), (12, (6.4, 1.2, -12.4), (12, -6.4, -4.8), -70, 'inout_sine'), (15, (2.2, -4.2, -14.8), (9.0, -10.4, -5.0), 84, 'in_quad'), (32, (2.6, -4.4, -14.4), (9.2, -10.6, -4.8), 80, 'inout_sine'), off(38))
    c.cam(rot=[[0, 0, 0, 0], [3, -1.4, 0, .6, 'out_quad'], [5.8, 3.2, 0, -.6, 'in_quad'], [12, 2.0, 0, 0, 'inout_sine'], [15, -2.0, 0, 0, 'in_quad'], [24, 0, 0, 0, 'inout_sine']])
    return c


ITO = dict(BASE, hips_pos=(0, -.8, 0), torso=(-3, 0, 0), chest=(-2, 0, 0), look=(0, 0, 0), lookw=0, head=(4, -24, 0), aimw_r=0, aimw_l=0, footw_r=0, footw_l=0,
           arm_r=(6, 0, 78), forearm_r=(14, 0, 0), hand_r=(0, 0, 14), arm_l=(6, 0, -78), forearm_l=(14, 0, 0), hand_l=(0, 0, -14), leg_l=(4, 0, -3), shin_l=(-8, 0, 0), ankle_l=(-14, 0, 0), leg_r=(46, 0, 24), shin_r=(-92, 0, 0), ankle_r=(-30, 0, 0))


def tai_itoguruma_hold():
    """糸車: 左の爪先を軸に、右の膝をたたみ、両腕をひらいて回り続ける。六つで一回り"""
    c = cast('tai_itoguruma_hold', 6, 'loop', mask='full', fade=(2, 1))
    for t in range(0, 7):
        y = -60 * t
        s = math.sin(math.tau * t / 6)
        c.key(t, ITO, hips=(-3 + 1.5 * s, y, 2 * s), hips_pos=(0, -.8 + .25 * s, 0), arm_r=(6 + 4 * s, 0, 78), arm_l=(6 - 4 * s, 0, -78), ease='linear')
    fp(c, 'r', (0, (11.2, -4.6, -11.0), (14.6, -11, -3.6), 40), (3, (11.6, -5.4, -10.6), (14.8, -11.6, -3.4), 46, 'inout_sine'), (6, (11.2, -4.6, -11.0), (14.6, -11, -3.6), 40, 'inout_sine'))
    fp(c, 'l', (0, (-11.6, -5.4, -10.6), (-14.8, -11.6, -3.4), -46), (3, (-11.2, -4.6, -11.0), (-14.6, -11, -3.6), -40, 'inout_sine'), (6, (-11.6, -5.4, -10.6), (-14.8, -11.6, -3.4), -46, 'inout_sine'))
    return c


def tai_itoguruma():
    """回り始め: 右へ深くねじって溜め(2)、腕をひらきながら爪先へ乗って一回り(8)。そのまま hold へつながる"""
    c = cast('tai_itoguruma', 8, mask='full', fade=(1, 1))
    N = dict(ITO, leg_l=(26, 0, -10), shin_l=(-36, 0, 0), ankle_l=(8, 0, 0), leg_r=(18, 0, 16), shin_r=(-34, 0, 0), ankle_r=(10, 0, 0))
    c.key(0, N, hips=(-3, 0, 0), hips_pos=(0, -2.4, 0), arm_r=(30, 0, 24), forearm_r=(50, 0, 0), arm_l=(30, 0, -24), forearm_l=(50, 0, 0), head=(0, 0, 0))
    c.key(2, N, hips=(-8, 46, 0), hips_pos=(0, -3.8, .4), chest=(-6, 16, 0), arm_r=(34, 0, 40), forearm_r=(60, 0, 0), arm_l=(66, 0, 20), forearm_l=(70, 0, 0), head=(4, -40, 0), ease='out_quad')
    c.key(5, ITO, hips=(-4, -150, 0), hips_pos=(0, -1.6, 0), arm_r=(6, 0, 70), arm_l=(6, 0, -70), ease='in_quad')
    c.key(8, ITO, hips=(-3, -360, 0), hips_pos=(0, -.8, 0), ease='linear')
    fp(c, 'r', (0, (4.0, -6.4, -11.4), (9.8, -12.4, -4), 0), (2, (7.0, -6.8, -9.6), (12, -12.6, -3.4), 30, 'out_quad'), (5, (11.4, -5.0, -11.0), (14.6, -11, -3.6), 40, 'in_quad'), (8, (11.2, -4.6, -11.0), (14.6, -11, -3.6), 40, 'inout_sine'))
    fp(c, 'l', (0, (-4.0, -6.4, -11.4), (-9.8, -12.4, -4), 0), (2, (-1.8, -6.0, -11.4), (-8.6, -12, -4), -20, 'out_quad'), (5, (-11.4, -5.0, -11.0), (-14.6, -11, -3.6), -40, 'in_quad'), (8, (-11.6, -5.4, -10.6), (-14.8, -11.6, -3.4), -46, 'inout_sine'))
    return c


def tai_itoguruma_hodoku():
    """ほどく: 回りながら腕を胸へ巻き込み(2)、低く踏み止まって両腕を外へ振りほどく(4)。糸の重さで腕が流れ、ゆっくり構えに戻る"""
    c = cast('tai_itoguruma_hodoku', 26, mask='full', fade=(.6, 7))
    N = dict(ITO, head=(0, 0, 0))
    c.key(0, N, hips=(-3, -200, 0))
    c.key(2, N, hips=(-10, -300, 0), hips_pos=(0, -3.6, 0), chest=(-10, 0, 0), arm_r=(70, 0, 6), forearm_r=(104, 0, 0), arm_l=(70, 0, -6), forearm_l=(104, 0, 0), leg_l=(24, 0, -10), shin_l=(-34, 0, 0), ankle_l=(4, 0, 0), leg_r=(34, 0, 14), shin_r=(-60, 0, 0), ankle_r=(0, 0, 0), ease='linear')
    c.key(4, N, hips=(-4, -372, 0), hips_pos=(0, -5.6, 0), torso=(-2, 0, 0), chest=(8, 0, 0), head=(-6, 10, 0), arm_r=(-14, 0, 92), forearm_r=(2, 0, 0), hand_r=(0, 0, -20), arm_l=(-14, 0, -92), forearm_l=(2, 0, 0), hand_l=(0, 0, 20), leg_l=(48, 0, -24), shin_l=(-66, 0, 0), ankle_l=(18, 0, 0), leg_r=(40, 0, 30), shin_r=(-62, 0, 0), ankle_r=(20, 0, 0), ease='out_expo')
    c.key(12, N, hips=(-6, -366, 0), hips_pos=(0, -5.0, 0), torso=(-3, 0, 0), chest=(4, 0, 0), head=(-2, 5, 0), arm_r=(-4, 0, 74), forearm_r=(12, 0, 0), arm_l=(-4, 0, -74), forearm_l=(12, 0, 0), leg_l=(44, 0, -22), shin_l=(-60, 0, 0), ankle_l=(16, 0, 0), leg_r=(37, 0, 28), shin_r=(-57, 0, 0), ankle_r=(19, 0, 0), ease='inout_sine')
    e = dict(END)
    e['hips'] = (END['hips'][0], END['hips'][1] - 360, END['hips'][2])
    c.key(26, dict(ITO, **e), footw_r=0, footw_l=0, leg_r=(8, 0, 6), shin_r=(-12, 0, 0), leg_l=(8, 0, -6), shin_l=(-12, 0, 0), ankle_l=(4, 0, 0), ankle_r=(4, 0, 0), arm_r=(6, 0, 12), forearm_r=(22, 0, 0), arm_l=(6, 0, -12), forearm_l=(22, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0), head=(0, 0, 0), ease='inout_sine')
    fp(c, 'r', (0, (11.2, -4.6, -11.0), (14.6, -11, -3.6), 40), (2, (2.6, -5.0, -10.8), (9.4, -11.2, -3.8), -20, 'out_quad'), (4, (13.0, -4.2, -11.8), (15.6, -10.4, -3.8), 60, 'out_expo'), (12, (12.0, -5.6, -11.0), (15.0, -11.6, -3.6), 50, 'inout_sine'), off(22))
    fp(c, 'l', (0, (-11.2, -4.6, -11.0), (-14.6, -11, -3.6), -40), (2, (-2.6, -5.0, -10.8), (-9.4, -11.2, -3.8), 20, 'out_quad'), (4, (-13.0, -4.2, -11.8), (-15.6, -10.4, -3.8), -60, 'out_expo'), (12, (-12.0, -5.6, -11.0), (-15.0, -11.6, -3.6), -50, 'inout_sine'), (22, *FP_OFF_L))
    c.cam(rot=[[0, 0, 0, 0], [2, -1.4, 0, 0, 'out_quad'], [4, 2.0, 0, 0, 'out_expo'], [12, 0, 0, 0, 'inout_sine']])
    c.ev([4, 'fx:core/step_dust@root'])
    return c


KEI = dict(BASE, hips=(-4, 12, 0), hips_pos=(0, -3.0, .4), torso=(-3, 6, 0), chest=(-3, 8, 0), look=(-1, 0, 0), foot_r=(3.2, 0, 3.6, -8, 34), foot_l=(-2.8, 0, -3.8, 0, 2), knee_r=14, knee_l=12)


def _keiraku(migi):
    """二本指で突く。腰から先に回り、指先は最短をまっすぐ(2)。当てた所で一拍止めて(4)、すっと引く"""
    q = 1 if migi else -1
    n = 'tai_keiraku_' + ('r' if migi else 'l')
    c = cast(n, 14, mask='full', fade=(.6, 5))
    a, b = ('r', 'l') if migi else ('l', 'r')
    fa, fb = ((3.2, 0, 4.2, -10, 36), (-2.6, 0, -4.6, 0, 0)) if migi else ((-3.2, 0, 4.2, -10, -36), (2.6, 0, -4.6, 0, 0))
    K = dict(KEI, **{'foot_' + a: fa, 'foot_' + b: fb})
    hik = {'aim_' + a: (.34 * q, -.34, -.74), 'forearm_' + a: (118, 0, 0), 'aim_' + b: (-.14 * q, -.16, -1), 'forearm_' + b: (34, 0, 0)}
    tuk = {'aim_' + a: (-.06 * q, .04, -1), 'forearm_' + a: (1, 0, 0), 'arm_%s_pos' % a: (-.4 * q, .2, -2.0), 'aim_' + b: (.52 * -q, -.56, .10), 'forearm_' + b: (112, 0, 0)}
    c.key(0, K, hips=(-4, -18 * q, 0), chest=(-3, -20 * q, 0), torso=(-3, -8 * q, 0), **hik)
    c.key(2, K, hips=(-7, 24 * q, 0), hips_pos=(0, -3.6, -2.4), torso=(-6, 12 * q, 0), chest=(-5, 22 * q, 0), **tuk, ease='out_expo')
    c.key(4.5, K, hips=(-7, 25 * q, 0), hips_pos=(0, -3.6, -2.6), torso=(-6, 12 * q, 0), chest=(-5, 24 * q, 0), **tuk, ease='linear')
    h2 = dict(hik)
    h2['arm_%s_pos' % a] = (0, 0, 0)
    c.key(8.5, K, hips=(-4, 4 * q, 0), hips_pos=(0, -3.0, -.6), chest=(-3, 4 * q, 0), torso=(-3, 2 * q, 0), **{**h2, 'aim_' + a: (.10 * q, -.10, -1), 'forearm_' + a: (62, 0, 0), 'aim_' + b: (-.18 * q, -.22, -1), 'forearm_' + b: (70, 0, 0)}, ease='inout_sine')
    c.key(14, END, ease='inout_sine')
    fp(c, a, (0, (6.6 * q, -6.0, -8.0), (11 * q, -11.8, -1.6), 10), (2, (1.4 * q, -4.6, -15.4), (8.6 * q, -10.0, -5.6), 88, 'out_expo'), (4.5, (1.3 * q, -4.6, -15.6), (8.6 * q, -10.0, -5.6), 90, 'linear'), (8.5, (3.6 * q, -6.2, -11.4), (9.8 * q, -12, -4), 50, 'inout_sine'), *([off(13)] if migi else [(13, *FP_OFF_L)]))
    fp(c, b, (0, (-3.4 * q, -6.0, -12.6), (-9.4 * q, -12, -4.4), 60 * -q), (2, (-7.4 * q, -8.4, -8.6), (-12 * q, -14, -2.4), 20 * -q, 'out_expo'), (8.5, (-4.2 * q, -7.0, -11.0), (-10 * q, -13, -4), 40 * -q, 'inout_sine'), *([(13, *FP_OFF_L)] if migi else [off(13)]))
    c.cam(rot=[[0, 0, 0, 0], [2, .8, -1.2 * q, -.6 * q, 'out_expo'], [6, 0, 0, 0, 'inout_sine']])
    return c


def tai_keiraku_r():
    """経絡断ち: 右の二本指"""
    return _keiraku(True)


def tai_keiraku_l():
    """経絡断ち: 左の二本指"""
    return _keiraku(False)


def tai_keiraku_jibun():
    """自分の胸の灯へ、右の二本指をそっと当て(3)、息を吐いて離す"""
    c = cast('tai_keiraku_jibun', 18, mask='upper', fade=(1, 5))
    c.key(0, KEI, aim_r=(.10, -.40, -.90), forearm_r=(80, 0, 0), aim_l=(-.24, -.84, -.40), forearm_l=(60, 0, 0))
    c.key(3, KEI, chest=(-7, 6, 0), look=(-14, 0, 0), aim_r=(-.02, -.62, -.78), forearm_r=(126, 0, 0), aim_l=(-.20, -.80, -.50), forearm_l=(78, 0, 0), ease='out_quad')
    c.key(9, KEI, chest=(-3, 6, 0), look=(-10, 0, 0), aim_r=(-.02, -.60, -.80), forearm_r=(125, 0, 0), aim_l=(-.20, -.80, -.50), forearm_l=(78, 0, 0), ease='inout_sine')
    c.key(18, END, ease='inout_sine')
    fp(c, 'r', (0, (4.6, -7.0, -10.8), (10, -13, -3.8), 10), (3, (1.0, -7.4, -8.4), (8.6, -13, -3), -30, 'out_quad'), (9, (1.0, -7.2, -8.2), (8.6, -13, -3), -30, 'inout_sine'), off(15))
    return c


def hiza_kuzure():
    """灯が五つとも消えた人。糸の切れたように膝が折れ(5)、尻が踵へ落ちて、頭と両腕が垂れる(9)。長くうなだれて、最後にはっと顔を上げて立つ(58)"""
    c = cast('hiza_kuzure', 62, mask='full', fade=(1, 6))
    c.key(0, BASE, hips_pos=(0, -1.6, 0), look=(0, 0, 0), aim_r=(.24, -.90, -.20), forearm_r=(26, 0, 0), aim_l=(-.24, -.90, -.20), forearm_l=(26, 0, 0))
    A = dict(ITO, head=(0, 0, 0), arm_r=(4, 0, 6), arm_l=(4, 0, -6), forearm_r=(6, 0, 0), forearm_l=(6, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0))
    c.key(1.5, A, hips=(8, 0, 0), hips_pos=(0, -1.0, .6), torso=(6, 0, 0), chest=(8, 0, 0), head=(18, 4, 0), arm_r=(-16, 0, 14), arm_l=(-16, 0, -14), leg_r=(10, 0, 4), shin_r=(-24, 0, 0), leg_l=(10, 0, -4), shin_l=(-24, 0, 0), ankle_l=(12, 0, 0), ankle_r=(12, 0, 0), ease='out_quad')
    Z = dict(A, hips=(-6, 4, 0), hips_pos=(0, -6.6, .8), torso=(-8, 0, 0), chest=(-10, 0, 0), head=(-18, 6, 0), leg_r=(20, 0, 8), shin_r=(-108, 0, 0), ankle_r=(-54, 0, 0), leg_l=(20, 0, -8), shin_l=(-108, 0, 0), ankle_l=(-54, 0, 0))
    c.key(5, Z, arm_r=(26, 0, 12), arm_l=(26, 0, -12), ease='in_quad')
    S = dict(Z, hips=(-10, 6, 2), hips_pos=(0, -9.0, 2.0), torso=(-14, 0, 2), chest=(-16, 2, 3), head=(-30, 8, 6), leg_r=(42, 0, 10), shin_r=(-138, 0, 0), leg_l=(42, 0, -10), shin_l=(-138, 0, 0), ankle_r=(-40, 0, 0), ankle_l=(-40, 0, 0), arm_r=(30, 0, 8), arm_l=(30, 0, -8), forearm_r=(10, 0, 0), forearm_l=(10, 0, 0))
    c.key(9, S, ease='in_quad')
    c.key(11, S, hips_pos=(0, -8.6, 1.9), chest=(-13, 2, 3), head=(-26, 8, 5), ease='out_quad')
    for t, k in ((22, 1), (34, 0), (46, 1)):
        c.key(t, S, chest=(-16 + 2 * k, 2, 3), head=(-31 + 3 * k, 8, 6), ease='inout_sine')
    c.key(51, S, chest=(-6, 0, 0), torso=(-8, 0, 0), head=(4, 0, 0), arm_r=(20, 0, 14), arm_l=(20, 0, -14), forearm_r=(26, 0, 0), forearm_l=(26, 0, 0), ease='out_cubic')
    c.key(62, dict(ITO, **END), footw_r=0, footw_l=0, head=(0, 0, 0), leg_r=(8, 0, 5), shin_r=(-14, 0, 0), leg_l=(8, 0, -5), shin_l=(-14, 0, 0), ankle_l=(6, 0, 0), ankle_r=(6, 0, 0), arm_r=(6, 0, 10), forearm_r=(20, 0, 0), arm_l=(6, 0, -10), forearm_l=(20, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0), ease='inout_cubic')
    return c


ALL = [tai_keiraku_r, tai_keiraku_l, tai_keiraku_jibun, hiza_kuzure, tai_itoguruma, tai_itoguruma_hold, tai_itoguruma_hodoku, makimono, makimono_maku, makimono_nage, matagu, orizuru, soumatou_wakare, shouryouuma, shouryouuma_rei, nemurineko, senmaitsudzuri, izunaotoshi, tatamigaeshi, tatamigaeshi_kabe, tatamigaeshi_osu, henge, henge_toku, nezumizan, nezumizan_shime, nezumi_a, nezumi_b, nezumi_c, nezumi_d,
       ajisai, daidara, tatsu_r, tatsu_l, fumu_r, fumu_l, utsu_r, utsu_l, hiku_r, hiku_l, suwaru, bugudzukushi, bugu_yoko, bugu_tuki, bugu_uti, temari_hold, temari, ido_hold, ido, bakusa, bakusa_simeru]


def clips():
    return {f.__name__: f() for f in ALL}
