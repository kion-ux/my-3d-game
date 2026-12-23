"""忍具・巻物を扱う動き。python3 tools/nk/build_clips.py items"""
from ..anim import Clip
from .poses import *

UP = dict(footw_r=1, footw_l=1)


def throw_ready():
    """投げる構え。耳の横に引いたまま、指先だけが狙いを探す"""
    c = Clip('player/throw_ready', 40, loop='loop', mask='upper', fade=(3, 2))
    a = dict(STANCE, chest=(4, -24, 0), torso=(2, -12, 0), head=(-2, 52, 0), arm_r=(112, 0, 44), forearm_r=(112, 0, 0), hand_r=(24, 0, 0), arm_l=(82, 0, 2), forearm_l=(14, 0, 0))
    b = dict(a, arm_r=(114, 0, 46), hand_r=(27, 0, 0), arm_l=(80, 0, 3))
    c.key(0, a)
    c.key(20, b, ease='inout_sine')
    c.key(40, a, ease='inout_sine')
    c.breathe(.6, 1)
    c.view('r', [(0, (6.6, .2, -9.5), (11.5, -5.5, -2.5), 24), (20, (6.7, .5, -9.3), (11.5, -5.3, -2.5), 26, 'inout_sine'), (40, (6.6, .2, -9.5), (11.5, -5.5, -2.5), 24, 'inout_sine')])
    return c


def windmill_ready():
    """大風車を横へ開いて構える"""
    c = Clip('player/windmill_ready', 40, loop='loop', mask='upper', fade=(5, 2))
    a = dict(STANCE, chest=(-4, -26, 0), torso=(-4, -14, 0), head=(8, 56, 0), arm_r=(30, 0, 78), forearm_r=(16, 0, 0), hand_r=(0, 0, 10), arm_l=(76, 0, 24), forearm_l=(40, 0, 0))
    c.key(0, a)
    c.key(20, a, arm_r=(33, 0, 80), chest=(-5, -28, 0), ease='inout_sine')
    c.key(40, a, ease='inout_sine')
    c.view('r', [(0, (8.0, -3.4, -11.5), (14, -9, -4), -30), (20, (8.1, -3.1, -11.4), (14, -8.8, -4), -32, 'inout_sine'), (40, (8.0, -3.4, -11.5), (14, -9, -4), -30, 'inout_sine')])
    return c


def catch_big():
    """帰ってきた大風車を、体を引きながら受ける"""
    c = Clip('player/catch_big', 11, mask='upper', fade=(1, 4))
    c.key(0, STANCE, arm_r=(84, 0, 10), forearm_r=(10, 0, 0), chest=(-6, 16, 0), torso=(-4, 8, 0), head=(10, -22, 0))
    c.key(2.4, STANCE, arm_r=(46, 0, 46), forearm_r=(50, 0, 0), chest=(4, -34, 0), torso=(4, -18, 0), head=(-2, 74, 0), arm_l=(20, 0, -36), ease='out_expo')
    c.hold(2.4, 5, dict(chest=(0, -4, 0)))
    c.key(11, STANCE, ease='inout_sine')
    c.view('r', [(0, (4.4, -2.0, -14.5), (8.5, -7, -6), 40), (2.4, (9.4, -4.6, -8.5), (14, -10, -2), 60, 'out_expo'), (5, (9.6, -4.9, -8.3), (14, -10, -2), 62, 'out_sine'), (11, *FP_OFF_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [2.4, 1.4, 1.8, 1.2, 'out_expo'], [11, 0, 0, 0, 'inout_sine']])
    return c


def slap_tag():
    """札を掌で叩きつけて貼る"""
    c = Clip('player/slap_tag', 10, mask='upper', fade=(.8, 4))
    c.key(0, STANCE)
    c.key(1.4, STANCE, chest=(2, -22, 0), torso=(0, -10, 0), head=(2, 46, 0), arm_r=(58, 0, 20), forearm_r=(96, 0, 0), hand_r=(40, 0, 0), ease='out_quad')
    c.key(2.6, STANCE, chest=(-10, 24, 0), torso=(-8, 12, 0), head=(16, -44, 0), arm_r=(90, 0, -6), forearm_r=(4, 0, 0), hand_r=(62, 0, 0), arm_r_pos=(-.3, 0, -1.6), arm_l=(-10, 0, -20), ease='out_expo')
    c.hold(2.6, 5, dict(arm_r=(-2, 0, 0)))
    c.key(10, STANCE, ease='inout_sine')
    c.view('r', [(0, *FP_R), (1.4, (6.4, -3.4, -8.5), (11, -9, -2), 80, 'out_quad'), (2.6, (1.6, -1.8, -14.8), (6.6, -7.6, -6), 92, 'out_expo'), (5, (1.5, -1.9, -15.0), (6.5, -7.6, -6), 92, 'out_sine'), (10, *FP_OFF_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [2.6, -.9, .8, -.5, 'out_expo'], [10, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [2.6, 0, 0, -.6, 'out_expo'], [10, 0, 0, 0, 'inout_sine']])
    return c


def slam_ball():
    """玉を足元へ叩きつける"""
    c = Clip('player/slam_ball', 12, mask='upper', fade=(.8, 5))
    c.key(0, STANCE)
    c.key(1.6, STANCE, chest=(16, -14, 0), torso=(8, -6, 0), head=(-10, 26, 0), arm_r=(172, 0, 16), forearm_r=(50, 0, 0), arm_l=(60, 0, -20), ease='out_quad')
    c.key(3, STANCE, chest=(-34, 16, 0), torso=(-22, 8, 0), head=(34, -20, 0), arm_r=(34, 0, 8), forearm_r=(8, 0, 0), hand_r=(-20, 0, 0), arm_l=(-40, 0, -30), ease='out_expo')
    c.hold(3, 6, dict(chest=(-2, 0, 0)))
    c.key(12, STANCE, ease='inout_sine')
    c.view('r', [(0, *FP_R), (1.6, (6.8, 4.6, -9), (10.5, -2.5, -3), 30, 'out_quad'), (3, (3.4, -8.6, -10.5), (8, -9.5, -2.5), 60, 'out_expo'), (6, (3.4, -9.2, -10), (8, -10, -2.5), 60, 'out_sine'), (12, *FP_OFF_R, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.6, 1.4, 0, 0, 'out_quad'], [3, -2.6, .6, 0, 'out_expo'], [12, 0, 0, 0, 'inout_sine']])
    return c


READ = dict(STAND, hips_pos=(0, -.5, .2), torso=(-3, 0, 0), chest=(-4, 0, 0), head=(22, 0, 0), arm_r=(50, 0, 8), forearm_r=(50, 0, 0), arm_l=(50, 0, -8), forearm_l=(50, 0, 0), foot_r=(2.8, 0, 1.4, 0, 14), foot_l=(-2.4, 0, -1.4, 0, 4))
GRIP_R, GRIP_L = (92, 14, -8), (92, -14, 8)


def both(c, keys, rot=True):
    """両手を左右対称に。keys=[(t, 半幅, 高さ, 奥, 補間, 手首の角度)…] 印アンカー座標"""
    for s, sg in (('r', 1), ('l', -1)):
        pos = [(t, sg * w, y, z, e) for t, w, y, z, e, *_ in keys]
        rt = []
        for t, w, y, z, e, *r in keys:
            q = r[0] if r else (92, 14, -8)
            rt.append((t, q[0], sg * q[1], sg * q[2], e))
        c.ik(s, pos, rt)


def read_scroll():
    """巻物を読み解く: 胸の前で構え、左右へ引き開き、目で追い、最後に掌で紋を受ける。時刻は MakimonoItem と揃える"""
    c = Clip('player/read_scroll', 62, mask='upper', fade=(4, 6))
    c.key(0, READ)
    c.key(4, READ, head=(26, 0, 0), ease='out_quad')
    c.key(12, READ, chest=(2, 0, 0), head=(14, 0, 0), ease='out_cubic')
    # 右から左へ、縦の行を追う
    c.key(18, READ, head=(16, 13, 0), ease='inout_sine')
    c.key(32, READ, head=(20, 0, 0), chest=(-2, 0, 0), ease='inout_sine')
    c.key(46, READ, head=(18, -13, 0), ease='inout_sine')
    c.key(51, READ, head=(6, 0, 0), chest=(7, 0, 0), torso=(3, 0, 0), ease='out_cubic')
    c.key(54, READ, head=(20, 0, 0), chest=(-12, 0, 0), torso=(-6, 0, 0), ease='out_expo')
    c.key(62, READ, ease='inout_sine')
    c.breathe(.6, 2)
    both(c, [(0, 2.2, -3.0, 1.5, 'linear'), (4, 1.9, -1.6, -.5, 'out_quad'), (12, 8.6, -1.2, -1.4, 'out_back'), (14, 8.2, -1.3, -1.3, 'inout_sine'), (30, 8.3, -1.6, -1.3, 'inout_sine'), (46, 8.2, -1.3, -1.3, 'inout_sine'),
             (51, 7.4, -.4, -.6, 'inout_sine'), (54, 5.0, -2.2, 2.2, 'out_expo', (70, 10, -40)), (62, 5.0, -4.2, 3.0, 'inout_sine', (60, 10, -40))])
    c.cam(rot=[[0, 0, 0, 0], [12, .5, 0, 0, 'out_cubic'], [18, .1, .5, 0, 'inout_sine'], [46, .1, -.5, 0, 'inout_sine'], [51, .9, 0, 0, 'out_quad'], [54, -1.6, 0, 0, 'out_expo'], [62, 0, 0, 0, 'inout_sine']])
    return c


def join_scroll():
    """切れ端を重ね合わせ、掌で押さえて継ぐ"""
    c = Clip('player/join_scroll', 36, mask='upper', fade=(4, 6))
    c.key(0, READ)
    c.key(8, READ, head=(28, 0, 0), ease='inout_sine')
    c.key(27, READ, head=(30, 0, 0), chest=(-8, 0, 0), ease='inout_sine')
    c.key(36, READ, head=(12, 0, 0), chest=(2, 0, 0), ease='inout_sine')
    both(c, [(0, 6.4, -2.4, 0, 'linear'), (6, 6.4, -1.4, -1, 'out_quad'), (14, 3.8, -1.6, -1, 'inout_cubic'), (22, 2.6, -1.8, -1, 'inout_cubic'), (27, 1.6, -2.0, -1, 'out_expo', (96, 40, -10)), (36, 2.2, -2.4, 0, 'inout_sine', (92, 30, -8))])
    return c


def soak_paper():
    """紙を両手で挟み、気を流し込む"""
    c = Clip('player/soak_paper', 48, mask='upper', fade=(4, 6))
    c.key(0, READ)
    c.key(8, READ, head=(24, 0, 0), ease='out_quad')
    c.key(34, READ, head=(26, 0, 0), chest=(-6, 0, 0), ease='inout_sine')
    c.key(48, READ, head=(16, 0, 0), chest=(2, 0, 0), ease='inout_sine')
    c.tremble(.4, 12, 40)
    both(c, [(0, 6.0, -3.0, 0, 'linear'), (8, 5.4, -1.6, -1, 'out_quad'), (34, 5.2, -1.4, -1, 'inout_sine'), (48, 5.4, -2.0, -.6, 'inout_sine')])
    return c


ALL = [throw_ready, windmill_ready, catch_big, slap_tag, slam_ball, read_scroll, join_scroll, soak_paper]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    return out
