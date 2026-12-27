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


ALL = [henge, henge_toku, nezumizan, nezumizan_shime, nezumi_a, nezumi_b, nezumi_c, nezumi_d]


def clips():
    return {f.__name__: f() for f in ALL}
