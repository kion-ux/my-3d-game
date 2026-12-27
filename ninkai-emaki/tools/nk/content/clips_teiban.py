"""定番の型20術だけの動き。時刻は Java の定数（jutsu/pack/teiban）と合わせる"""
from .clips_cast import FP_SEAL_L, FP_SEAL_R, cast
from .clips_kamae import BASE, END, fp, off
from .poses import *

R, L = {}, {}
SORA = dict(footw_r=0, footw_l=0)
JI = dict(footw_r=1, footw_l=1)
YOKO_TE = dict(aimw_r=1, aimw_l=1)


def both(c, keys):
    """一人称の両腕を左右対称に打つ。keys=[(t, 手首, 肘, ひねり, 補間)]"""
    fp(c, 'r', *keys)
    fp(c, 'l', *[(k[0], (-k[1][0], *k[1][1:]), (-k[2][0], *k[2][1:]), *k[3:]) if len(k) > 2 else k for k in keys])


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


ALL = [henge, henge_toku]


def clips():
    return {f.__name__: f() for f in ALL}
