"""定番の型20術だけの動き。時刻は Java の定数（jutsu/pack/teiban）と合わせる"""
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


ALL = [shouryouuma, shouryouuma_rei, nemurineko, senmaitsudzuri, izunaotoshi, tatamigaeshi, tatamigaeshi_osu, henge, henge_toku, nezumizan, nezumizan_shime, nezumi_a, nezumi_b, nezumi_c, nezumi_d]


def clips():
    return {f.__name__: f() for f in ALL}
