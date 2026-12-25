"""弾き合い（combat/clash）。受ける側の弾き4方向×得物と素手、強い弾き、打つ側の跳ね返り、崩れ、敵の打ち込み、決め手。

弾き・跳ね返りは「当たった瞬間」に再生される。止め（ヒットストップ）で t=0 の姿勢がそのまま保たれるので、t=0 が刃のぶつかった形。
方向は受ける側の体から見た側: ru=右上 lu=左上 rd=右下 ld=左下。打ち込み(uchi_*)の当たりは "hit" イベント。"""
from ..anim import Clip
from .clips_tai import FP_K, KATANA
from .poses import FP_L, FP_OFF_L, STANCE

Z3 = (0, 0, 0)
# 刀を体の正面に立てる受けの構え。両手で柄を持つ（左手は柄頭へ寄せる）
KAMAE = dict(STANCE, hips=(-2, -14, 0), hips_pos=(0, -2.3, -.4), torso=(-6, -6, 0), chest=(-8, -8, 0), head=(14, 27, 0),
             arm_r=(52, 0, -10), forearm_r=(58, 0, 0), hand_r=(-38, 0, 0), arm_l=(50, 0, 26), forearm_l=(66, 0, 0), arm_r_pos=Z3, arm_l_pos=Z3,
             foot_r=(3.4, 0, 4.6, -6, 34), foot_l=(-2.8, 0, -4.8, 0, 6), knee_r=14, knee_l=10)
# 素手の受け。前腕を盾にして顔と胴を隠す
TATE = dict(KAMAE, arm_r=(74, 0, -16), forearm_r=(98, 0, 0), hand_r=Z3, arm_l=(62, 0, 14), forearm_l=(104, 0, 0))
FP_KAMAE = ((3.2, -4.8, -12), (8.4, -11.8, -4.6), 22)
FP_TATE_R = ((3.6, -5.2, -11), (8.6, -12, -4.5), 30)
FP_TATE_L = ((-4.2, -6.0, -12), (-8.8, -12.6, -5), 30)


def c_(name, L, mask='auto', fade=(1, 3), **k):
    return Clip('player/' + name, L, mask=mask, fade=fade, **k)


def guard_yaiba():
    c = c_('guard_yaiba', 40, loop='loop', fade=(1.2, 3.5))
    c.key(0, KAMAE)
    c.key(20, KAMAE, chest=(-9, -10, 0), arm_r=(54, 0, -11), hand_r=(-40, 0, 0), hips_pos=(0, -2.6, -.4))
    c.key(40, KAMAE)
    c.breathe(.7)
    a, b = FP_KAMAE, ((3.3, -4.55, -12), (8.4, -11.6, -4.6), 24)
    c.view('r', [(0, *a), (20, *b), (40, *a)])
    return c


# ---------------------------------------------------------------- 弾き（得物）

def _kick(c, x, y, z, L=9):
    """一人称: 当たった側へ頭が持っていかれて、すぐ戻る"""
    c.cam(rot=[[0, x * .55, y * .55, z * .55], [1.2, x, y, z, 'out_expo'], [4, -x * .18, -y * .15, -z * .1, 'inout_sine'], [L, 0, 0, 0, 'inout_sine']])


def _hajiki(key, hit, push, back, fp, kick, L=10):
    """hit=刃のぶつかった形 push=押し払って行き過ぎた形 back=戻り際"""
    c = c_('hajiki_' + key, L)
    c.key(0, KAMAE, **hit)
    c.key(1.7, KAMAE, **{**hit, **push}, ease='out_expo')
    c.hold(1.7, 3.6, dict(chest=(.6, 1.2, 0), hips_pos=(0, .25, -.1)))
    c.key(L, KAMAE, **back, ease='inout_sine')
    c.lag(arm_l=.25, forearm_l=.35, head=.2)
    f0, f1 = fp
    c.view('r', [(0, *f0), (1.6, *f1, 'out_expo'), (3.4, *[tuple(a * .97 for a in f1[0]), f1[1], f1[2]], 'out_sine'), (L, *FP_KAMAE, 'inout_sine')])
    _kick(c, *kick)
    return c


def hajiki_ru():
    return _hajiki('ru',
                   dict(hips=(-4, -2, 0), chest=(-6, -4, 2), torso=(-4, -2, 0), head=(12, 6, 0), arm_r=(76, 0, 2), forearm_r=(44, 0, 0), hand_r=(-48, 0, -14), arm_l=(48, 0, 20), forearm_l=(52, 0, 0)),
                   dict(hips=(2, -26, 0), hips_pos=(.7, -2.0, -1.6), chest=(2, -24, -5), torso=(0, -14, -3), head=(6, 62, 3), arm_r=(98, 0, 38), forearm_r=(26, 0, 0), hand_r=(-56, 0, -26), arm_l=(16, 0, -40), forearm_l=(64, 0, 0),
                        foot_l=(-2.8, 0, -6.4, 0, 8)),
                   dict(chest=(-6, -14, 0), head=(12, 34, 0)),
                   (((1.6, -2.4, -13.4), (7.6, -9.4, -5.6), 40), ((7.2, .6, -12.6), (11.6, -7, -5.4), -46)), (-1.0, 1.9, 1.7))


def hajiki_lu():
    return _hajiki('lu',
                   dict(hips=(-4, -22, 0), chest=(-6, -16, 0), torso=(-4, -8, 0), head=(12, 44, 0), arm_r=(80, 0, -18), forearm_r=(40, 0, 0), hand_r=(-46, 0, 18), arm_l=(56, 0, 6), forearm_l=(60, 0, 0)),
                   dict(hips=(0, 16, 0), hips_pos=(-.8, -2.1, -1.8), chest=(0, 26, 6), torso=(0, 14, 3), head=(8, -54, -3), arm_r=(92, 0, -50), forearm_r=(22, 0, 0), hand_r=(-52, 0, 30), arm_l=(30, 0, -34), forearm_l=(74, 0, 0),
                        foot_l=(-3.2, 0, -6.6, 0, -4)),
                   dict(chest=(-6, 2, 0), head=(12, 16, 0)),
                   (((3.6, -2.2, -13.2), (9.0, -9.4, -5.6), -12), ((-3.4, .2, -13.2), (4.4, -7.4, -6), 62)), (-1.0, -1.9, -1.7))


def hajiki_rd():
    # 切っ先を下げて、右の腰の外へ払う（手を返して刃が下を向く）
    return _hajiki('rd',
                   dict(hips=(-6, -6, 0), hips_pos=(0, -3.0, -.8), chest=(-10, -4, 0), torso=(-8, -2, 0), head=(20, 8, 0), arm_r=(62, 0, 6), forearm_r=(46, 0, 0), hand_r=(8, -118, 0), arm_l=(34, 0, 20), forearm_l=(70, 0, 0)),
                   dict(hips=(-2, -34, 0), hips_pos=(.9, -3.4, -1.4), chest=(-6, -30, -4), torso=(-6, -16, -3), head=(20, 78, 0), arm_r=(48, 0, 48), forearm_r=(26, 0, 0), hand_r=(14, -146, 0), arm_l=(56, 0, 18), forearm_l=(56, 0, 0),
                        foot_r=(4.4, 0, 4.8, 0, 44)),
                   dict(hips_pos=(0, -2.6, -.6), chest=(-9, -16, 0), head=(14, 38, 0)),
                   (((2.4, -4.6, -13), (8, -10.8, -5), 108), ((8.2, -5.8, -12), (12, -12.4, -5), 196)), (1.2, 1.7, 1.2))


def hajiki_ld():
    return _hajiki('ld',
                   dict(hips=(-6, -20, 0), hips_pos=(0, -3.0, -.8), chest=(-10, -14, 0), torso=(-8, -8, 0), head=(20, 42, 0), arm_r=(58, 0, -22), forearm_r=(44, 0, 0), hand_r=(-64, 48, 0), arm_l=(36, 0, 6), forearm_l=(66, 0, 0)),
                   dict(hips=(-4, 22, 0), hips_pos=(-.9, -3.5, -1.6), chest=(-8, 30, 5), torso=(-8, 16, 3), head=(22, -62, 0), arm_r=(50, 0, -58), forearm_r=(26, 0, 0), hand_r=(-72, 92, 0), arm_l=(-22, 0, -38), forearm_l=(58, 0, 0),
                        foot_l=(-3.6, 0, -6.0, 0, -6)),
                   dict(hips_pos=(0, -2.6, -.6), chest=(-9, 2, 0), head=(14, 16, 0)),
                   (((3.6, -4.4, -13), (9, -10.6, -5), 34), ((-3.8, -5.4, -12.6), (3.6, -11.6, -5.4), 118)), (1.2, -1.7, -1.2))


def hajiki_tsuyoi():
    """強い弾き: 沈んで受け止め、下から大きく跳ね上げて踏み込む。攻めに転じる形で終わる。"""
    c = c_('hajiki_tsuyoi', 15, mask='full', fade=(1, 3))
    c.key(0, KAMAE, hips=(-6, 14, 0), hips_pos=(0, -4.2, -.6), torso=(-10, 8, 0), chest=(-12, 14, 3), head=(24, -32, 0), arm_r=(74, 0, -30), forearm_r=(48, 0, 0), hand_r=(-44, 0, 26), arm_l=(66, 0, 14), forearm_l=(50, 0, 0),
          foot_r=(3.6, 0, 5.4, -14, 36), foot_l=(-3.0, 0, -5.6, 0, 6))
    c.key(1.0, KAMAE, hips=(-8, 18, 0), hips_pos=(0, -5.0, -1.2), torso=(-12, 10, 0), chest=(-14, 18, 3), head=(28, -40, 0), arm_r=(66, 0, -34), forearm_r=(62, 0, 0), hand_r=(-60, 0, 28), arm_l=(60, 0, 18), forearm_l=(62, 0, 0),
          foot_r=(3.6, 0, 5.4, -14, 36), foot_l=(-3.0, 0, -5.6, 0, 6), ease='out_cubic')
    c.key(3.0, KAMAE, hips=(10, -40, 0), hips_pos=(.6, -1.2, -4.4), torso=(8, -18, -5), chest=(14, -30, -9), head=(-14, 84, 6), arm_r=(150, 0, 44), forearm_r=(8, 0, 0), hand_r=(-72, 0, -20), arm_l=(20, 0, -48), forearm_l=(30, 0, 0),
          foot_r=(3.4, 0, 3.4, -38, 40), foot_l=(-3.0, 0, -8.6, 0, 10), knee_r=8, knee_l=6, ease='out_expo')
    c.hold(3.0, 7.5, dict(chest=(2, -5, 0), arm_r=(5, 0, 4), hips_pos=(0, .4, -.4)))
    c.key(15, KAMAE, hips=(0, -24, 0), hips_pos=(0, -2.6, -2), chest=(-6, -16, 0), head=(12, 44, 0), arm_r=(64, 0, 18), forearm_r=(62, 0, 0), hand_r=(-44, 0, 0), foot_l=(-2.8, 0, -7, 0, 8), foot_r=(3.4, 0, 2.6, -6, 36), ease='inout_sine')
    c.lag(arm_l=.4, forearm_l=.5)
    c.view('r', [(0, (-1.4, -4.4, -12.6), (5.4, -11, -5.4), 86), (1.0, (-2.6, -5.8, -12), (4.4, -12, -5.4), 104, 'out_cubic'), (3.0, (7.0, 2.6, -11.4), (11.6, -5, -5), -44, 'out_expo'), (7.5, (7.6, 3.0, -11), (12, -4.8, -5), -52, 'out_sine'), (15, *FP_KAMAE, 'inout_sine')])
    c.cam(rot=[[0, 1.2, -1.2, -1.4], [1, 1.6, -1.6, -1.8, 'out_quad'], [3, -2.8, 2.4, 2.4, 'out_expo'], [7.5, -1.2, 1, 1, 'out_sine'], [15, 0, 0, 0, 'inout_sine']])
    return c


# ---------------------------------------------------------------- 弾き（素手。前腕で払う）

def _te(key, hit, push, back, fr, fl, kick, L=10):
    c = c_('hajiki_te_' + key, L)
    c.key(0, TATE, **hit)
    c.key(1.7, TATE, **{**hit, **push}, ease='out_expo')
    c.hold(1.7, 3.6, dict(chest=(.6, 1.0, 0), hips_pos=(0, .25, -.1)))
    c.key(L, TATE, **back, ease='inout_sine')
    c.lag(head=.2)
    c.view('r', [(0, *fr[0]), (1.6, *fr[1], 'out_expo'), (3.4, *fr[1], 'linear'), (L, *FP_TATE_R, 'inout_sine')])
    c.view('l', [(0, *fl[0]), (1.6, *fl[1], 'out_expo'), (3.4, *fl[1], 'linear'), (L, *FP_TATE_L, 'inout_sine')])
    _kick(c, *kick)
    return c


REST_R, REST_L = ((5.2, -7.4, -10), (9.4, -13.4, -3.6), 30), ((-5.6, -7.6, -10.4), (-9.6, -13.6, -4), 30)


def hajiki_te_ru():
    return _te('ru',
               dict(hips=(-4, -4, 0), chest=(-6, -4, 0), head=(12, 8, 0), arm_r=(96, 0, -12), forearm_r=(70, 0, 0), arm_l=(40, 0, 8), forearm_l=(108, 0, 0)),
               dict(hips=(0, -28, 0), hips_pos=(.6, -2.0, -1.6), chest=(2, -26, -4), torso=(0, -14, -3), head=(6, 66, 3), arm_r=(112, 0, 44), forearm_r=(50, 0, 0), arm_l=(58, 0, 20), forearm_l=(104, 0, 0), foot_l=(-2.8, 0, -6.4, 0, 8)),
               dict(chest=(-7, -14, 0), head=(12, 34, 0)),
               (((1.6, -.6, -12.6), (6.2, -9, -7), 30), ((7.4, 1.6, -11.6), (11, -7.4, -6), -20)), (REST_L, REST_L), (-1.0, 1.9, 1.7))


def hajiki_te_lu():
    return _te('lu',
               dict(hips=(-4, -20, 0), chest=(-6, -14, 0), head=(12, 42, 0), arm_l=(94, 0, 14), forearm_l=(72, 0, 0), arm_r=(40, 0, -6), forearm_r=(112, 0, 0)),
               dict(hips=(0, 14, 0), hips_pos=(-.6, -2.0, -1.6), chest=(2, 22, 4), torso=(0, 12, 3), head=(6, -46, -3), arm_l=(110, 0, -42), forearm_l=(52, 0, 0), arm_r=(60, 0, -22), forearm_r=(104, 0, 0), foot_l=(-3.2, 0, -6.4, 0, -2)),
               dict(chest=(-7, 0, 0), head=(12, 18, 0)),
               (REST_R, REST_R), (((-1.6, -.6, -12.8), (-6.2, -9, -7), 30), ((-7.6, 1.4, -11.8), (-11, -7.4, -6), -20)), (-1.0, -1.9, -1.7))


def hajiki_te_rd():
    # 前腕を下げて外へ払う
    return _te('rd',
               dict(hips=(-6, -6, 0), hips_pos=(0, -3.0, -.8), chest=(-12, -4, 0), head=(20, 10, 0), arm_r=(58, 0, -16), forearm_r=(34, 0, 0), arm_l=(56, 0, 12), forearm_l=(108, 0, 0)),
               dict(hips=(-2, -32, 0), hips_pos=(.8, -3.4, -1.4), chest=(-8, -28, -4), torso=(-6, -14, -3), head=(20, 74, 0), arm_r=(36, 0, 42), forearm_r=(20, 0, 0), arm_l=(70, 0, 20), forearm_l=(106, 0, 0), foot_r=(4.4, 0, 4.8, 0, 44)),
               dict(hips_pos=(0, -2.6, -.6), chest=(-9, -16, 0), head=(14, 38, 0)),
               (((1.4, -5.2, -14), (6.4, -9.4, -6), 60), ((8.4, -7.0, -12.6), (11.4, -11.4, -5), 90)), (REST_L, REST_L), (1.2, 1.7, 1.2))


def hajiki_te_ld():
    return _te('ld',
               dict(hips=(-6, -18, 0), hips_pos=(0, -3.0, -.8), chest=(-12, -12, 0), head=(20, 38, 0), arm_l=(58, 0, 18), forearm_l=(34, 0, 0), arm_r=(58, 0, -10), forearm_r=(110, 0, 0)),
               dict(hips=(-2, 18, 0), hips_pos=(-.8, -3.4, -1.4), chest=(-8, 26, 4), torso=(-6, 14, 3), head=(20, -54, 0), arm_l=(34, 0, -44), forearm_l=(20, 0, 0), arm_r=(72, 0, -20), forearm_r=(106, 0, 0), foot_l=(-3.6, 0, -5.6, 0, -6)),
               dict(hips_pos=(0, -2.6, -.6), chest=(-9, 2, 0), head=(14, 16, 0)),
               (REST_R, REST_R), (((-1.4, -5.2, -14), (-6.4, -9.4, -6), 60), ((-8.4, -7.0, -12.6), (-11.4, -11.4, -5), 90)), (1.2, -1.7, -1.2))


def hajiki_te_tsuyoi():
    """両の前腕を十字に組んで受け止め、左右へ割って胸を開かせる。"""
    c = c_('hajiki_te_tsuyoi', 15, mask='full', fade=(1, 3))
    X = dict(KAMAE, hips=(-8, -6, 0), hips_pos=(0, -4.4, -.6), torso=(-10, -2, 0), chest=(-14, -4, 0), head=(28, 10, 0), arm_r=(88, 0, -26), forearm_r=(62, 0, 0), hand_r=Z3, arm_l=(88, 0, 26), forearm_l=(62, 0, 0), foot_r=(3.6, 0, 5.4, -14, 36), foot_l=(-3.0, 0, -5.6, 0, 6))
    c.key(0, X)
    c.key(1.1, X, hips_pos=(0, -5.0, -1.2), chest=(-17, -4, 0), head=(32, 10, 0), arm_r=(84, 0, -30), forearm_r=(80, 0, 0), arm_l=(84, 0, 30), forearm_l=(80, 0, 0), ease='out_cubic')
    c.key(3.0, X, hips=(6, -10, 0), hips_pos=(0, -1.6, -4.6), torso=(8, -4, 0), chest=(16, -6, 0), head=(-14, 20, 0), arm_r=(82, 0, 62), forearm_r=(26, 0, 0), arm_l=(82, 0, -62), forearm_l=(26, 0, 0), foot_r=(3.4, 0, 3.4, -38, 40), foot_l=(-3.0, 0, -8.6, 0, 8), ease='out_expo')
    c.hold(3.0, 7.5, dict(chest=(3, 0, 0), arm_r=(3, 0, 5), arm_l=(3, 0, -5), hips_pos=(0, .4, -.4)))
    c.key(15, TATE, hips_pos=(0, -2.6, -2), foot_l=(-2.8, 0, -7, 0, 8), foot_r=(3.4, 0, 2.6, -6, 36), ease='inout_sine')
    c.view('r', [(0, (-1.2, -2.2, -12), (5.6, -9.4, -6.4), 60), (1.1, (-1.8, -3.0, -11.2), (5.2, -10, -6), 66, 'out_cubic'), (3.0, (8.4, -.6, -12), (12.4, -8, -5.4), -10, 'out_expo'), (7.5, (8.9, -.4, -11.8), (12.8, -8, -5.4), -14, 'out_sine'), (15, *FP_TATE_R, 'inout_sine')])
    c.view('l', [(0, (1.0, -2.8, -13), (-5.8, -9.8, -7), 60), (1.1, (1.6, -3.6, -12.2), (-5.4, -10.4, -6.6), 66, 'out_cubic'), (3.0, (-8.4, -.8, -12.4), (-12.4, -8.2, -5.6), -10, 'out_expo'), (7.5, (-8.9, -.6, -12.2), (-12.8, -8.2, -5.6), -14, 'out_sine'), (15, *FP_TATE_L, 'inout_sine')])
    c.cam(rot=[[0, 1.6, 0, 0], [1.1, 2.2, 0, 0, 'out_quad'], [3, -3, 0, 0, 'out_expo'], [15, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, .4], [3, 0, .1, -1.0, 'out_expo'], [15, 0, 0, 0, 'inout_sine']])
    return c


# ---------------------------------------------------------------- 打つ側が弾かれる

def _hajikare(name, s):
    """得物の腕が来た方へ跳ね、胸が開く。s=+1 右へ / -1 左へ"""
    c = c_(name, 11, fade=(.8, 3.5))
    A = dict(KATANA, hips=(-6, 6 * s, 0), hips_pos=(0, -2.6, -2.4), chest=(-8, 8 * s, 0), torso=(-6, 4 * s, 0), head=(14, -16 * s, 0), arm_r=(88, 0, -6), forearm_r=(12, 0, 0), hand_r=(-44, 0, 0), arm_l=(10, 0, -34), forearm_l=(46, 0, 0), foot_l=(-2.6, 0, -6.4, 0, 6), foot_r=(2.8, 0, 4.2, -14, 28))
    if s > 0:
        p = dict(hips=(8, -20, 0), hips_pos=(.5, -1.2, 1.0), chest=(16, -28, -8), torso=(8, -14, -5), head=(-6, 58, 4), arm_r=(116, 0, 74), forearm_r=(18, 0, 0), hand_r=(-20, 0, -24), arm_l=(44, 0, -40), forearm_l=(40, 0, 0))
        v = [(0, (1, -3, -13.4), (7.4, -9, -5.8), 40), (1.5, (9.4, 1.6, -9.6), (13, -6, -4.4), -76, 'out_expo')]
    else:
        p = dict(hips=(8, 26, 0), hips_pos=(-.5, -1.4, 1.0), chest=(14, 30, 8), torso=(8, 14, 5), head=(-4, -64, -4), arm_r=(104, 0, -64), forearm_r=(44, 0, 0), hand_r=(-30, 0, 30), arm_l=(-14, 0, -52), forearm_l=(34, 0, 0))
        v = [(0, (3, -3, -13.4), (8.6, -9, -5.8), 10), (1.5, (-5.6, .8, -10.8), (2.6, -7, -5.4), 96, 'out_expo')]
    c.key(0, A)
    c.key(1.7, A, **p, foot_l=(-2.6, 1.0, -4.6, 16, 6), foot_r=(3.0, 0, 5.8, -6, 32), ease='out_expo')
    c.key(3.6, A, **{**p, 'hips_pos': (p['hips_pos'][0], -2.0, 1.2)}, foot_l=(-2.6, 0, -3.0, 0, 6), foot_r=(3.0, 0, 5.8, -4, 32), ease='out_sine')
    c.key(11, KATANA, ease='inout_sine')
    c.lag(hand_r=.3, arm_l=.4, forearm_l=.6, head=.3)
    c.view('r', v + [(3.6, tuple(q * 1.02 for q in v[1][1]), v[1][2], v[1][3], 'out_sine'), (11, *FP_K, 'inout_sine')])
    c.cam(rot=[[0, .6, 0, 0], [1.6, -1.8, 1.4 * s, 1.8 * s, 'out_expo'], [11, 0, 0, 0, 'inout_sine']])
    return c


def hajikare_tsuyoi():
    """強く弾かれる: 得物が頭の上まで跳ね上がり、のけぞって二歩よろける。胸がまるごと開く。"""
    c = c_('hajikare_tsuyoi', 26, mask='full', fade=(.8, 4))
    A = dict(KATANA, hips=(-10, 10, 0), hips_pos=(0, -3.4, -3.0), chest=(-12, 12, 0), torso=(-8, 6, 0), head=(20, -24, 0), arm_r=(84, 0, -10), forearm_r=(10, 0, 0), hand_r=(-50, 0, 0), arm_l=(6, 0, -36), forearm_l=(46, 0, 0), foot_l=(-2.6, 0, -7.4, 0, 6), foot_r=(2.8, 0, 4.6, -20, 28))
    c.key(0, A)
    c.key(2.0, A, hips=(20, -14, 0), hips_pos=(.3, -.8, 2.6), torso=(16, -8, -4), chest=(24, -16, -8), head=(8, 34, 4), arm_r=(172, 0, 46), forearm_r=(16, 0, 0), hand_r=(24, 0, -10), arm_l=(66, 0, -78), forearm_l=(22, 0, 0), foot_l=(-2.8, 4.2, -5.6, 46, 6), foot_r=(3.0, 0, 5.4, 0, 30), ease='out_expo')
    c.key(4.4, A, hips=(16, -10, 0), hips_pos=(0, -2.4, 4.0), torso=(12, -6, -2), chest=(20, -12, -5), head=(-2, 26, 2), arm_r=(150, 0, 66), forearm_r=(26, 0, 0), hand_r=(10, 0, -20), arm_l=(48, 0, -70), forearm_l=(30, 0, 0), foot_l=(-3.2, 0, 7.2, -4, 10), foot_r=(3.0, 0, 5.4, 6, 30), ease='out_quad')
    c.key(8.0, A, hips=(4, 6, 0), hips_pos=(-.3, -3.4, 6.2), torso=(-4, 4, 2), chest=(-2, 6, 4), head=(6, -16, 0), arm_r=(98, 0, 62), forearm_r=(34, 0, 0), hand_r=(-10, 0, -26), arm_l=(20, 0, -58), forearm_l=(44, 0, 0), foot_l=(-3.2, 0, 7.2, 0, 10), foot_r=(3.4, 0, 9.6, -8, 34), ease='inout_sine')
    c.key(15, A, hips=(-10, 10, 0), hips_pos=(0, -4.2, 5.2), torso=(-12, 4, 0), chest=(-16, 6, 2), head=(26, -18, 0), arm_r=(36, 0, 40), forearm_r=(34, 0, 0), hand_r=(-20, 0, 0), arm_l=(16, 0, -30), forearm_l=(60, 0, 0), foot_l=(-3.2, 0, 1.6, 0, 8), foot_r=(3.4, 0, 9.6, -14, 34), ease='inout_sine')
    c.key(26, KATANA, ease='inout_sine')
    c.lag(hand_r=.4, arm_l=.5, forearm_l=.8, head=.5)
    c.ev([4.4, 'sound:hajiki.ashi'], [8, 'sound:hajiki.ashi'])
    c.view('r', [(0, (.6, -3.4, -13.2), (7, -9.6, -5.8), 50), (2, (9.2, 5.6, -8), (12, -2.4, -4), -60, 'out_expo'), (6, (9.8, 3.6, -8.6), (13, -4.4, -4), -70, 'out_sine'), (15, (7.4, -6.4, -10.4), (11.4, -12.6, -4), -20, 'inout_sine'), (26, *FP_K, 'inout_sine')])
    c.view('l', [(0, (-8, -9, -9), (-11, -16, -3), 30), (2, (-8.6, .4, -10), (-12.6, -7, -4.4), 0, 'out_expo'), (8, (-8.6, -3, -10), (-12.4, -10, -4), 20, 'inout_sine'), (15, *FP_OFF_L, 'inout_sine'), (26, *FP_OFF_L)])
    c.cam(rot=[[0, .8, 0, 0], [2, -3, .8, 1.6, 'out_expo'], [8, .8, -.4, -1, 'inout_sine'], [26, 0, 0, 0, 'inout_sine']])
    return c


def uke_tome():
    """受け: 構えた得物が胸へ押し込まれる小さな揺れ（構えの上に重ねる）"""
    c = c_('uke_tome', 7, mask='add', fade=(0, 3))
    Z = dict(hips=Z3, hips_pos=Z3, torso=Z3, chest=Z3, head=Z3, arm_r=Z3, forearm_r=Z3, arm_l=Z3, forearm_l=Z3)
    c.key(0, Z)
    c.key(1.6, Z, hips=(5, 0, 0), hips_pos=(0, -1.0, 1.5), torso=(5, 4, 0), chest=(8, 6, 0), head=(-8, -6, 0), arm_r=(-18, 0, -4), forearm_r=(22, 0, 0), arm_l=(-18, 0, 4), forearm_l=(22, 0, 0), ease="out_cubic")
    c.key(3.2, Z, hips=(-1, 0, 0), hips_pos=(0, -.7, .5), chest=(-2, 1, 0), head=(2, 0, 0), arm_r=(5, 0, 0), forearm_r=(-5, 0, 0), arm_l=(5, 0, 0), forearm_l=(-5, 0, 0), ease='inout_sine')
    c.key(7, Z, ease='inout_sine')
    c.cam(rot=[[0, 0, 0, 0], [1, -1.5, .5, .5, 'out_expo'], [3.2, .3, 0, 0, 'inout_sine'], [7, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [1, 0, -.3, .7, 'out_expo'], [7, 0, 0, 0, 'inout_sine']])
    return c


def kuzure():
    """構え崩れ: 得物が流れ、膝が折れて片手を地につく。肩で息をして、やっと立つ。"""
    c = c_('kuzure', 34, mask='full', fade=(1.2, 4))
    A = dict(KATANA, hips=(14, -6, 0), hips_pos=(0, -1.2, 2.0), torso=(12, -4, 0), chest=(20, -8, 0), head=(4, 18, 0), arm_r=(130, 0, 60), forearm_r=(24, 0, 0), hand_r=(0, 0, -20), arm_l=(70, 0, -70), forearm_l=(24, 0, 0), foot_l=(-2.6, 0, -3.6, 20, 6), foot_r=(2.9, 0, 5.0, 0, 30))
    c.key(0, KATANA, arm_r=(80, 0, 0), chest=(-4, 0, 0))
    c.key(1.8, A, ease='out_expo')
    c.key(5.0, A, hips=(-8, 4, 0), hips_pos=(0, -4.0, 3.4), torso=(-10, 2, 0), chest=(-12, 4, 0), head=(20, -10, 0), arm_r=(60, 0, 46), forearm_r=(30, 0, 0), hand_r=(10, 0, 0), arm_l=(40, 0, -40), forearm_l=(40, 0, 0), foot_l=(-3.0, 0, -3.6, 0, 8), foot_r=(3.2, 0, 7.6, -30, 30), ease='inout_sine')
    K = dict(A, hips=(-16, 10, 0), hips_pos=(0, -7.0, 1.2), torso=(-18, 4, 0), chest=(-20, 6, 4), head=(8, -14, 0), arm_r=(48, 0, 22), forearm_r=(10, 0, 0), hand_r=(-10, 30, 0), arm_l=(52, 0, 10), forearm_l=(70, 0, 0), foot_l=(-3.0, 0, -4.2, 0, 8), foot_r=(3.2, 0, 7.8, -64, 26), knee_r=10, knee_l=14)
    c.key(9.0, K, ease='in_quad')
    c.key(11.0, K, hips_pos=(0, -7.7, 1.2), chest=(-26, 6, 4), head=(-2, -14, 0), ease='out_quad')
    c.key(16, K, hips_pos=(0, -6.9, 1.2), chest=(-16, 6, 4), head=(12, -14, 0), arm_l=(48, 0, 6), ease='inout_sine')
    c.key(21, K, hips_pos=(0, -7.3, 1.2), chest=(-22, 6, 4), head=(4, -14, 0), ease='inout_sine')
    c.key(25, K, hips_pos=(0, -6.8, 1.0), chest=(-16, 4, 2), head=(18, -12, 0), ease='inout_sine')
    c.key(34, KATANA, ease='inout_sine')
    c.lag(hand_r=.5, arm_l=.5, forearm_l=.8, head=.6)
    c.ev([5, 'sound:hajiki.ashi'], [9.2, 'sound:hajiki.hiza'])
    c.view('r', [(0, *FP_K), (1.8, (9.4, 3.6, -8.4), (12.6, -4, -4), -60, 'out_expo'), (9, (7.6, -7.4, -10), (11.4, -14, -4), 60, 'inout_sine'), (25, (7.4, -7.0, -10), (11.4, -13.6, -4), 60, 'inout_sine'), (34, *FP_K, 'inout_sine')])
    c.view('l', [(0, *FP_OFF_L), (1.8, (-8.8, 1, -10), (-12.6, -6.4, -4.4), 0, 'out_expo'), (9, (-3.8, -7.4, -11), (-8.4, -13.4, -4.6), 80, 'inout_sine'), (25, (-3.8, -7.0, -11), (-8.4, -13.2, -4.6), 80, 'inout_sine'), (34, *FP_OFF_L, 'inout_sine')])
    c.cam(rot=[[0, 0, 0, 0], [1.8, -3, 1, 2, 'out_expo'], [9, 2.6, -.6, -2, 'inout_sine'], [16, 1.4, 0, -1, 'inout_sine'], [21, 2.2, 0, -1, 'inout_sine'], [34, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [9, 0, -1.6, 0, 'inout_sine'], [25, 0, -1.4, 0, 'inout_sine'], [34, 0, 0, 0, 'inout_sine']])
    return c


# ---------------------------------------------------------------- 敵の打ち込み（当たりは "hit"）
# 振りかぶりは前の一打の跳ね返りと同じ形なので、0.2秒の間でもつながる

U = dict(KATANA, hips_pos=(0, -2.2, -1.2), foot_l=(-2.6, 0, -5.4, 0, 6), foot_r=(2.8, 0, 4.0, -8, 28))


def _uchi(name, up, hit, thru, ready, L=13, th=3.6, tw=1.9, **k):
    c = c_('uchi_' + name, L, fade=(1, 3), **k)
    c.key(0, U)
    c.key(tw, U, **up, ease='out_cubic')
    c.key(th, U, **hit, ease='in_quad')
    c.key(th + 1.1, U, **thru, ease='out_expo')
    c.hold(th + 1.1, th + 3.6, dict(chest=(-1, 1, 0), hips_pos=(0, -.2, -.2)))
    c.key(L, U, **ready, ease='inout_sine')
    c.lag(arm_l=.3, forearm_l=.5, hand_r=.12)
    c.ev([th, 'hit'])
    return c


def uchi_kesa():
    """右の肩から袈裟に。受ける側の左上へ"""
    return _uchi('kesa',
                 dict(hips=(4, -34, 0), hips_pos=(0, -1.2, .6), torso=(6, -14, -4), chest=(8, -26, -6), head=(-2, 68, 4), arm_r=(156, 0, 36), forearm_r=(60, 0, 0), hand_r=(4, 0, 0), arm_l=(78, 0, 0), forearm_l=(40, 0, 0)),
                 dict(hips=(-10, 6, 0), hips_pos=(0, -3.6, -2.6), torso=(-10, 6, 2), chest=(-10, 10, 2), head=(20, -18, 0), arm_r=(98, 0, -6), forearm_r=(8, 0, 0), hand_r=(-30, 0, 10), arm_l=(6, 0, -34), forearm_l=(44, 0, 0), foot_l=(-2.6, 0, -7.4, 0, 4), foot_r=(2.8, 0, 5.2, -22, 28)),
                 dict(hips=(-14, 26, 0), hips_pos=(0, -4.6, -3.2), torso=(-14, 14, 4), chest=(-14, 24, 6), head=(34, -56, -4), arm_r=(54, 0, -42), forearm_r=(8, 0, 0), hand_r=(-26, 0, 0), arm_l=(-36, 0, -44), forearm_l=(30, 0, 0), foot_l=(-2.6, 0, -8, 0, 2), foot_r=(2.8, 0, 6, -30, 26)),
                 dict(hips=(0, 8, 0), chest=(-8, 12, 0), head=(12, -18, 0), arm_r=(36, 0, -26), forearm_r=(36, 0, 0), hand_r=(-70, 0, 0)))


def uchi_gyaku():
    """左の肩へ担いで返し袈裟。受ける側の右上へ"""
    return _uchi('gyaku',
                 dict(hips=(2, 30, 0), hips_pos=(-.4, -1.6, .4), torso=(4, 14, 4), chest=(4, 28, 6), head=(2, -66, -4), arm_r=(120, 0, -66), forearm_r=(86, 0, 0), hand_r=(10, 0, 0), arm_l=(20, 0, -40), forearm_l=(60, 0, 0)),
                 dict(hips=(-8, -4, 0), hips_pos=(0, -3.4, -2.8), torso=(-8, -4, 0), chest=(-8, -8, -2), head=(16, 14, 0), arm_r=(98, 0, 10), forearm_r=(8, 0, 0), hand_r=(-30, 0, -12), arm_l=(40, 0, -30), forearm_l=(50, 0, 0), foot_l=(-2.8, 0, -7.4, 0, 6), foot_r=(2.8, 0, 5.2, -22, 30)),
                 dict(hips=(-10, -26, 0), hips_pos=(.4, -4.2, -3.2), torso=(-10, -14, -4), chest=(-10, -28, -6), head=(28, 66, 4), arm_r=(58, 0, 52), forearm_r=(10, 0, 0), hand_r=(-36, 0, 0), arm_l=(30, 0, -40), forearm_l=(40, 0, 0), foot_l=(-2.8, 0, -8, 0, 8), foot_r=(3.0, 0, 6, -30, 34)),
                 dict(hips=(0, -26, 0), chest=(-4, -20, 0), head=(9, 52, 0), arm_r=(44, 0, 36), forearm_r=(50, 0, 0), hand_r=(-50, 0, 0)))


def uchi_nagi():
    """右から胴を薙ぐ。受ける側の左下へ"""
    return _uchi('nagi',
                 dict(hips=(-2, -44, 0), hips_pos=(.5, -3.0, -.2), torso=(-4, -16, 0), chest=(-4, -30, -4), head=(12, 86, 0), arm_r=(58, 0, 76), forearm_r=(34, 0, 0), hand_r=(-66, 0, 0), arm_l=(66, 0, 6), forearm_l=(56, 0, 0)),
                 dict(hips=(-8, 4, 0), hips_pos=(0, -4.4, -2.6), torso=(-8, 4, 0), chest=(-8, 6, 2), head=(18, -12, 0), arm_r=(72, 0, 4), forearm_r=(6, 0, 0), hand_r=(-84, 40, 0), arm_l=(10, 0, -44), forearm_l=(36, 0, 0), foot_l=(-2.8, 0, -7.4, 0, 2), foot_r=(3.0, 0, 5.2, -22, 28)),
                 dict(hips=(-10, 36, 0), hips_pos=(-.4, -4.8, -3.0), torso=(-8, 16, 2), chest=(-8, 30, 6), head=(24, -78, 0), arm_r=(66, 0, -56), forearm_r=(10, 0, 0), hand_r=(-84, 60, 0), arm_l=(-34, 0, -54), forearm_l=(26, 0, 0), foot_l=(-2.8, 0, -8, 0, 0), foot_r=(3.0, 0, 6, -34, 22)),
                 dict(hips=(0, 10, 0), chest=(-8, 14, 0), head=(12, -22, 0), arm_r=(40, 0, -30), forearm_r=(38, 0, 0), hand_r=(-76, 0, 0)))


def uchi_ura():
    """左から返して裏で薙ぐ。受ける側の右下へ"""
    return _uchi('ura',
                 dict(hips=(-6, 36, 0), hips_pos=(-.6, -3.4, -.4), torso=(-6, 16, 2), chest=(-8, 30, 6), head=(18, -78, 0), arm_r=(52, 0, -62), forearm_r=(54, 0, 0), hand_r=(-90, 30, 0), arm_l=(-6, 0, -40), forearm_l=(66, 0, 0)),
                 dict(hips=(-8, -2, 0), hips_pos=(0, -4.2, -2.8), torso=(-8, -2, 0), chest=(-8, -4, 0), head=(18, 8, 0), arm_r=(72, 0, -4), forearm_r=(6, 0, 0), hand_r=(-84, -40, 0), arm_l=(20, 0, -44), forearm_l=(36, 0, 0), foot_l=(-2.8, 0, -7.4, 0, 6), foot_r=(3.0, 0, 5.2, -22, 30)),
                 dict(hips=(-6, -34, 0), hips_pos=(.6, -3.8, -3.2), torso=(-4, -14, -2), chest=(-2, -28, -6), head=(14, 76, 2), arm_r=(78, 0, 66), forearm_r=(6, 0, 0), hand_r=(-84, -50, 0), arm_l=(20, 0, -52), forearm_l=(26, 0, 0), foot_l=(-2.8, 0, -8, 0, 10), foot_r=(3.2, 0, 6, -30, 38)),
                 dict(hips=(0, -28, 0), chest=(-4, -22, 0), head=(9, 56, 0), arm_r=(56, 0, 42), forearm_r=(50, 0, 0), hand_r=(-54, 0, 0)))


def uchi_tame():
    """溜めて真っ向。大きく担いで一呼吸止まり、体ごと落とす。受ける側の右上へ"""
    c = c_('uchi_tame', 21, mask='full', fade=(1.2, 4))
    c.key(0, U)
    up = dict(U, hips=(12, 20, 0), hips_pos=(-.3, -.6, 2.6), torso=(10, 10, 2), chest=(16, 18, 4), head=(-14, -48, -2), arm_r=(176, 0, -24), forearm_r=(66, 0, 0), hand_r=(24, 0, 0), arm_l=(150, 0, 26), forearm_l=(54, 0, 0), foot_l=(-2.6, 1.8, -4.4, 18, 4), foot_r=(2.9, 0, 5.4, 0, 32))
    c.key(4.6, up, ease='out_cubic')
    c.key(7.2, up, hips_pos=(-.3, -.3, 3.2), chest=(20, 20, 4), arm_r=(184, 0, -22), arm_l=(156, 0, 24), foot_l=(-2.6, 2.8, -4.8, 24, 4), ease='out_sine')
    c.key(9.0, U, hips=(-16, -6, 0), hips_pos=(0, -4.4, -4.6), torso=(-16, -4, 0), chest=(-18, -8, 0), head=(36, 14, 0), arm_r=(100, 0, 6), forearm_r=(6, 0, 0), hand_r=(-28, 0, -8), arm_l=(84, 0, 30), forearm_l=(30, 0, 0), foot_l=(-2.8, 0, -10.4, 0, 4), foot_r=(2.9, 0, 5.4, -34, 30), ease='in_cubic')
    c.key(10.1, U, hips=(-22, -14, 0), hips_pos=(0, -6.6, -5.2), torso=(-20, -8, 0), chest=(-24, -14, -2), head=(48, 30, 0), arm_r=(48, 0, 14), forearm_r=(6, 0, 0), hand_r=(-40, 0, 0), arm_l=(40, 0, 24), forearm_l=(30, 0, 0), foot_l=(-2.8, 0, -10.4, 0, 4), foot_r=(2.9, 0, 5.8, -44, 30), ease='out_expo')
    c.hold(10.1, 14, dict(hips_pos=(0, .5, 0), chest=(3, 0, 0)))
    c.key(21, U, ease='inout_sine')
    c.lag(hand_r=.15, head=.2)
    c.ev([9, 'hit'], [9, 'fx:core/land_dust@foot_l'])
    return c


def uchi_tsuki():
    """突き。半身に引き絞り、切っ先を合わせて一直線に"""
    c = c_('uchi_tsuki', 20, mask='full', fade=(1.2, 4))
    c.key(0, U)
    b = dict(U, hips=(-2, -58, 0), hips_pos=(.4, -4.2, 2.8), torso=(-4, -14, 0), chest=(-4, -20, 0), head=(12, 86, 0), arm_r=(2, 0, 42), forearm_r=(84, 0, 0), hand_r=(-86, -30, 0), arm_l=(84, 0, 34), forearm_l=(8, 0, 0), foot_l=(-2.4, 0, -6.2, 0, 14), foot_r=(3.4, 0, 6.4, 0, 60))
    c.key(4.5, b, ease='out_cubic')
    c.key(8.4, b, hips_pos=(.4, -4.7, 3.4), chest=(-4, -24, 0), arm_r=(-6, 0, 44), ease='out_sine')
    c.key(10.2, U, hips=(-14, -4, 0), hips_pos=(0, -5.0, -6.4), torso=(-10, 4, 0), chest=(-8, 14, 0), head=(26, -16, 0), arm_r=(82, 0, -8), forearm_r=(4, 0, 0), hand_r=(-86, 0, 0), arm_l=(-30, 0, -46), forearm_l=(22, 0, 0), foot_l=(-2.6, 0, -12, 0, 4), foot_r=(3.2, 0, 4.6, -46, 40), ease='in_cubic')
    c.key(11.2, U, hips=(-16, 4, 0), hips_pos=(0, -5.4, -7.6), torso=(-12, 8, 0), chest=(-8, 22, 0), head=(28, -32, 0), arm_r=(84, 0, -14), forearm_r=(2, 0, 0), hand_r=(-86, 0, 0), arm_l=(-38, 0, -50), forearm_l=(18, 0, 0), foot_l=(-2.6, 0, -12, 0, 4), foot_r=(3.2, 0, 4.6, -52, 40), ease='out_expo')
    c.hold(11.2, 14, dict(hips_pos=(0, .3, .4)))
    c.key(20, U, ease='inout_sine')
    c.ev([10.2, 'hit'])
    return c


def uchi_ashi():
    """足払い。沈み込みながら背を見せて一回り、伸ばした脚で足元を刈る"""
    c = c_('uchi_ashi', 21, mask='full', fade=(1.2, 4))
    B = dict(U, footw_r=1, footw_l=1, leg_r=(20, 0, 6), shin_r=(-40, 0, 0), leg_l=(20, 0, -6), shin_l=(-40, 0, 0))
    c.key(0, B)
    c.key(4.6, B, hips=(-10, 46, 0), hips_pos=(0, -4.2, -.6), torso=(-10, 14, 0), chest=(-14, 22, 0), head=(26, -72, 0), arm_r=(40, 0, -50), forearm_r=(50, 0, 0), hand_r=(-70, 0, 0), arm_l=(-10, 0, -40), forearm_l=(60, 0, 0), ease='out_cubic')
    c.key(7.4, B, hips=(-14, 64, 0), hips_pos=(0, -7.4, -1.4), torso=(-18, 14, 0), chest=(-20, 18, 0), head=(34, -78, 0), arm_r=(30, 0, -44), forearm_r=(60, 0, 0), hand_r=(-70, 0, 0), arm_l=(60, 0, -20), forearm_l=(20, 0, 0), footw_r=.2, leg_r=(54, 0, 40), shin_r=(-20, 0, 0), foot_l=(-2.4, 0, -2.8, -20, 40), ease='inout_sine')
    c.key(10.4, B, hips=(-14, -30, 0), hips_pos=(0, -8.0, -1.8), torso=(-16, -12, 0), chest=(-20, -18, 0), head=(38, 46, 0), arm_r=(40, 0, 60), forearm_r=(30, 0, 0), hand_r=(-60, 0, 0), arm_l=(66, 0, -14), forearm_l=(10, 0, 0), footw_r=0, leg_r=(84, 0, -8), shin_r=(-6, 0, 0), foot_l=(-2.4, 0, -2.0, -30, 0), ease='in_quad')
    c.key(12.0, B, hips=(-14, -86, 0), hips_pos=(0, -7.8, -1.4), torso=(-14, -16, 0), chest=(-16, -20, 0), head=(34, 88, 0), arm_r=(50, 0, 80), forearm_r=(24, 0, 0), hand_r=(-60, 0, 0), arm_l=(60, 0, -10), forearm_l=(20, 0, 0), footw_r=0, leg_r=(66, 0, 34), shin_r=(-14, 0, 0), foot_l=(-2.4, 0, -1.4, -30, -40), ease='out_expo')
    c.key(21, B, ease='inout_sine')
    c.ev([10.4, 'hit'], [9.6, 'fx:core/land_dust@foot_r'])
    return c


def uchi_tsukami():
    """つかみ。得物を引いて、空いた左の腕を胸倉へ伸ばす"""
    c = c_('uchi_tsukami', 22, mask='full', fade=(1.2, 4))
    c.key(0, U)
    b = dict(U, hips=(2, 34, 0), hips_pos=(-.4, -3.0, 2.4), torso=(2, 12, 0), chest=(2, 22, 0), head=(10, -62, 0), arm_r=(64, 0, -10), forearm_r=(40, 0, 0), hand_r=(-60, 0, 0), arm_l=(-34, 0, -40), forearm_l=(86, 0, 0), foot_l=(-3.2, 0, -1.4, 0, -14), foot_r=(2.8, 0, 6.0, -4, 20))
    c.key(4.8, b, ease='out_cubic')
    c.key(8.8, b, hips_pos=(-.4, -3.6, 3.0), chest=(2, 28, 0), arm_l=(-42, 0, -44), ease='out_sine')
    c.key(11.0, U, hips=(-14, -26, 0), hips_pos=(0, -4.2, -6.0), torso=(-10, -12, 0), chest=(-8, -26, 0), head=(26, 60, 0), arm_r=(-10, 0, 46), forearm_r=(40, 0, 0), hand_r=(-40, 0, 0), arm_l=(92, 0, 18), forearm_l=(4, 0, 0), foot_l=(-2.6, 0, -11, 0, 10), foot_r=(3.2, 0, 4.4, -44, 40), ease='in_cubic')
    c.key(13.4, U, hips=(-4, -10, 0), hips_pos=(0, -3.4, -4.4), torso=(-4, -6, 0), chest=(4, -10, 0), head=(12, 26, 0), arm_r=(-14, 0, 44), forearm_r=(50, 0, 0), hand_r=(-40, 0, 0), arm_l=(70, 0, 6), forearm_l=(76, 0, 0), foot_l=(-2.6, 0, -11, 0, 10), foot_r=(3.2, 0, 4.4, -30, 40), ease='inout_sine')
    c.key(22, U, ease='inout_sine')
    c.ev([11, 'hit'])
    return c


def kamae_teki():
    """打ち合いの間の、敵の立ち姿。得物を正面に置き、足をわずかに踏み替えながら間合いを計る"""
    c = c_('kamae_teki', 48, loop='loop', fade=(4, 5))
    K = dict(KATANA, hips=(-2, -20, 0), hips_pos=(0, -2.4, -.6), torso=(-6, -8, 0), chest=(-8, -10, 0), head=(14, 38, 0), arm_r=(50, 0, 2), forearm_r=(52, 0, 0), hand_r=(-52, 0, 0), arm_l=(44, 0, 8), forearm_l=(66, 0, 0), foot_l=(-2.8, 0, -4.8, 0, 6), foot_r=(3.4, 0, 4.4, -6, 34))
    c.key(0, K)
    c.key(14, K, hips_pos=(.5, -2.7, -1.2), arm_r=(54, 0, 0), hand_r=(-58, 0, 0))
    c.key(20, K, hips_pos=(.4, -2.5, -1.2), foot_l=(-2.8, 0, -5.8, 0, 6))
    c.key(36, K, hips_pos=(-.4, -2.6, -.2), arm_r=(48, 0, 4), foot_l=(-2.8, 0, -5.8, 0, 6))
    c.key(48, K)
    c.breathe(.9, 2)
    return c


# ---------------------------------------------------------------- 決め手（当たりは10tick目）

def _kimete(name, K, keys, lag=None, views=None, cam=None, fx=None, L=26):
    c = c_(name, L, mask='full', fade=(1, 4))
    for t, d, e in keys:
        c.key(t, K, **d, ease=e)
    c.lag(**(lag or {}))
    c.ev([10, 'hit'], *(fx or []))
    for s, v in (views or {}).items():
        c.view(s, v)
    if cam:
        c.cam(rot=cam)
    return c


def kimete_katana_1():
    """居合の構えから、胴を抜けて駆け抜ける横一文字"""
    lo = dict(hips=(-16, 52, 0), hips_pos=(0, -5.6, -.4), torso=(-14, 16, 0), chest=(-16, 28, 0), head=(38, -90, 0), arm_r=(36, 0, -58), forearm_r=(74, 0, 0), hand_r=(-96, 60, 0), arm_l=(20, 0, -24), forearm_l=(84, 0, 0), foot_l=(-2.8, 0, -6.6, 0, 0), foot_r=(3.2, 0, 6.6, -34, 30))
    return _kimete('kimete_katana_1', KATANA, [
        (0, {}, 'smooth'), (3.0, lo, 'out_cubic'), (7.8, {**lo, 'hips_pos': (0, -6.2, -1.2), 'chest': (-18, 32, 0)}, 'out_sine'),
        (10, dict(hips=(-10, -10, 0), hips_pos=(0, -5.0, -6.4), torso=(-8, -8, 0), chest=(-8, -14, 0), head=(20, 28, 0), arm_r=(80, 0, 16), forearm_r=(4, 0, 0), hand_r=(-88, -30, 0), arm_l=(20, 0, -52), forearm_l=(30, 0, 0), foot_l=(-2.8, 0, -11.4, 0, 6), foot_r=(3.2, 0, 4.4, -46, 36)), 'in_cubic'),
        (11.2, dict(hips=(-6, -52, 0), hips_pos=(.4, -4.6, -7.0), torso=(-4, -18, -2), chest=(2, -34, -6), head=(12, 100, 0), arm_r=(84, 0, 84), forearm_r=(4, 0, 0), hand_r=(-88, -40, 0), arm_l=(36, 0, -66), forearm_l=(16, 0, 0), foot_l=(-2.8, 0, -11.4, 0, 18), foot_r=(3.6, 0, 4.4, -46, 60)), 'out_expo'),
        (18, dict(hips=(-6, -56, 0), hips_pos=(.4, -4.2, -6.6), torso=(-4, -20, -2), chest=(4, -38, -6), head=(10, 106, 0), arm_r=(80, 0, 92), forearm_r=(6, 0, 0), hand_r=(-84, -44, 0), arm_l=(34, 0, -68), forearm_l=(18, 0, 0), foot_l=(-2.8, 0, -11.4, 0, 18), foot_r=(3.6, 0, 4.4, -40, 60)), 'out_sine'),
        (26, {}, 'inout_sine')], dict(arm_l=.4, forearm_l=.6),
        dict(r=[(0, *FP_K), (3, (-5.4, -6.2, -10.6), (2.4, -11, -5), 128, 'out_cubic'), (7.8, (-6.0, -6.4, -10.2), (2, -11.2, -5), 132, 'out_sine'), (10, (1.6, -3.6, -13.6), (7.6, -9.4, -5.8), 88, 'in_cubic'), (11.2, (9.6, -2.4, -9.6), (13, -8.6, -4.4), -88, 'out_expo'), (18, (10, -2.2, -9.2), (13.2, -8.4, -4.4), -92, 'out_sine'), (26, *FP_K, 'inout_sine')]),
        [[0, 0, 0, 0], [6, 1.2, -1.8, -1.6, 'inout_sine'], [10, 0, 0, 0, 'in_cubic'], [11.2, -1.4, 3, 2.6, 'out_expo'], [18, -.8, 2, 1.8, 'out_sine'], [26, 0, 0, 0, 'inout_sine']])


def kimete_katana_2():
    """踏み込んで切っ先を沈め、下から斬り上げる一文字"""
    lo = dict(hips=(-18, -40, 0), hips_pos=(0, -6.0, .4), torso=(-16, -14, 0), chest=(-18, -22, 0), head=(42, 72, 0), arm_r=(-10, 0, 46), forearm_r=(30, 0, 0), hand_r=(-60, 0, 0), arm_l=(76, 0, 26), forearm_l=(30, 0, 0), foot_l=(-2.6, 0, -7, 0, 10), foot_r=(3.2, 0, 6.8, -34, 44))
    return _kimete('kimete_katana_2', KATANA, [
        (0, {}, 'smooth'), (3.0, lo, 'out_cubic'), (7.8, {**lo, 'hips_pos': (0, -6.8, 0), 'arm_r': (-20, 0, 50)}, 'out_sine'),
        (10, dict(hips=(-4, 2, 0), hips_pos=(0, -4.4, -6.0), torso=(-4, 2, 0), chest=(-4, 6, 0), head=(12, -8, 0), arm_r=(76, 0, 2), forearm_r=(4, 0, 0), hand_r=(-76, 0, 0), arm_l=(10, 0, -44), forearm_l=(40, 0, 0), foot_l=(-2.8, 0, -10.8, 0, 4), foot_r=(3.2, 0, 2.6, -46, 34)), 'in_cubic'),
        (11.3, dict(hips=(12, 26, 0), hips_pos=(0, -.8, -7.2), torso=(12, 12, 4), chest=(20, 24, 8), head=(-18, -56, -4), arm_r=(168, 0, -16), forearm_r=(6, 0, 0), hand_r=(-30, 0, 0), arm_l=(-40, 0, -50), forearm_l=(24, 0, 0), foot_l=(-2.8, 0, -10.8, 0, 0), foot_r=(3.0, 0, -3.4, -40, 24)), 'out_expo'),
        (18, dict(hips=(12, 28, 0), hips_pos=(0, -1.1, -7.0), torso=(12, 13, 4), chest=(23, 26, 8), head=(-20, -60, -4), arm_r=(174, 0, -14), forearm_r=(8, 0, 0), hand_r=(-26, 0, 0), arm_l=(-42, 0, -52), forearm_l=(24, 0, 0), foot_l=(-2.8, 0, -10.8, 0, 0), foot_r=(3.0, 0, -3.4, -36, 24)), 'out_sine'),
        (26, {}, 'inout_sine')], dict(arm_l=.4, forearm_l=.6),
        dict(r=[(0, *FP_K), (3, (7.8, -8, -9.4), (12, -13, -3), -120, 'out_cubic'), (7.8, (8.2, -8.6, -9), (12.2, -13, -3), -128, 'out_sine'), (10, (2.4, -4, -13.6), (8, -10, -6), -20, 'in_cubic'), (11.3, (1.8, 5.2, -11), (7.4, -3, -6), 14, 'out_expo'), (18, (1.9, 5.6, -10.6), (7.6, -2.6, -6), 18, 'out_sine'), (26, *FP_K, 'inout_sine')]),
        [[0, 0, 0, 0], [6, 2.2, 1, 1, 'inout_sine'], [10, .6, 0, 0, 'in_cubic'], [11.3, -3, -1, -1.4, 'out_expo'], [18, -2, -.6, -.8, 'out_sine'], [26, 0, 0, 0, 'inout_sine']])


def kimete_te_1():
    """腰を落として引き絞り、両の掌底で胸を突き抜く"""
    lo = dict(hips=(-10, -50, 0), hips_pos=(.3, -5.4, 1.6), torso=(-8, -14, 0), chest=(-8, -24, 0), head=(26, 80, 0), arm_r=(-20, 0, 24), forearm_r=(104, 0, 0), arm_l=(4, 0, 0), forearm_l=(96, 0, 0), foot_l=(-2.6, 0, -6.4, 0, 14), foot_r=(3.6, 0, 6.2, -10, 56))
    return _kimete('kimete_te_1', STANCE, [
        (0, {}, 'smooth'), (3.0, lo, 'out_cubic'), (7.8, {**lo, 'hips_pos': (.3, -6.0, 2.2), 'arm_r': (-28, 0, 26)}, 'out_sine'),
        (10, dict(hips=(-16, -4, 0), hips_pos=(0, -4.8, -6.6), torso=(-12, 0, 0), chest=(-10, 2, 0), head=(30, 0, 0), arm_r=(94, 0, -14), forearm_r=(4, 0, 0), arm_l=(94, 0, 14), forearm_l=(4, 0, 0), foot_l=(-2.8, 0, -11.6, 0, 4), foot_r=(3.2, 0, 4.4, -48, 34)), 'in_cubic'),
        (11.4, dict(hips=(-18, 0, 0), hips_pos=(0, -4.8, -7.8), torso=(-14, 0, 0), chest=(-10, 4, 0), head=(32, -4, 0), arm_r=(98, 0, -10), forearm_r=(0, 0, 0), arm_l=(98, 0, 10), forearm_l=(0, 0, 0), foot_l=(-2.8, 0, -11.6, 0, 4), foot_r=(3.2, 0, 4.4, -54, 34)), 'out_expo'),
        (18, dict(hips=(-16, 0, 0), hips_pos=(0, -4.5, -7.2), torso=(-12, 0, 0), chest=(-8, 4, 0), head=(28, -4, 0), arm_r=(94, 0, -12), forearm_r=(6, 0, 0), arm_l=(94, 0, 12), forearm_l=(6, 0, 0), foot_l=(-2.8, 0, -11.6, 0, 4), foot_r=(3.2, 0, 4.4, -48, 34)), 'out_sine'),
        (26, {}, 'inout_sine')], None,
        dict(r=[(0, (5.6, -5.6, -11.5), (9.5, -12, -3.5), 40), (3, (6.6, -7.4, -8), (10, -13, -1), 40, 'out_cubic'), (7.8, (7, -7.6, -7.2), (10.4, -13, -.6), 40, 'out_sine'), (10, (2.6, -2.8, -16.4), (6.8, -8.6, -8.6), 80, 'in_cubic'), (18, (2.8, -3.0, -16), (7, -8.8, -8.4), 80, 'out_sine'), (26, (5.6, -5.6, -11.5), (9.5, -12, -3.5), 40, 'inout_sine')],
             l=[(0, *FP_L), (3, (-3.0, -7.6, -8.6), (-8, -13, -2), 60, 'out_cubic'), (7.8, (-3.0, -7.8, -7.8), (-8, -13, -1.4), 60, 'out_sine'), (10, (-2.6, -3.2, -16.8), (-6.8, -9, -9), 80, 'in_cubic'), (18, (-2.8, -3.4, -16.4), (-7, -9.2, -8.8), 80, 'out_sine'), (26, *FP_L, 'inout_sine')]),
        [[0, 0, 0, 0], [6, -.8, 1.4, 1, 'inout_sine'], [10, 1.4, 0, 0, 'in_cubic'], [11.4, 2.4, 0, 0, 'out_expo'], [26, 0, 0, 0, 'inout_sine']])


def kimete_te_2():
    """沈んで懐へ入り、肘から突き上げる一撃"""
    lo = dict(hips=(-20, 34, 0), hips_pos=(-.4, -7.0, .4), torso=(-18, 12, 0), chest=(-20, 22, 0), head=(44, -62, 0), arm_r=(-6, 0, 16), forearm_r=(92, 0, 0), arm_l=(70, 0, 20), forearm_l=(80, 0, 0), foot_l=(-3.0, 0, -5.4, 0, -4), foot_r=(3.2, 0, 6.6, -30, 26))
    return _kimete('kimete_te_2', STANCE, [
        (0, {}, 'smooth'), (3.0, lo, 'out_cubic'), (7.8, {**lo, 'hips_pos': (-.4, -7.7, .2), 'arm_r': (-20, 0, 18)}, 'out_sine'),
        (10, dict(hips=(2, -14, 0), hips_pos=(0, -3.2, -6.4), torso=(2, -8, 0), chest=(4, -16, 0), head=(-4, 36, 0), arm_r=(104, 0, -14), forearm_r=(66, 0, 0), arm_l=(10, 0, -20), forearm_l=(100, 0, 0), foot_r=(3.0, 0, -9.6, 0, 14), foot_l=(-2.8, 0, 1.6, -40, 20)), 'in_cubic'),
        (11.3, dict(hips=(14, -34, 0), hips_pos=(0, .4, -7.6), torso=(12, -14, -4), chest=(18, -28, -6), head=(-24, 72, 0), arm_r=(166, 0, -12), forearm_r=(30, 0, 0), arm_l=(-30, 0, -28), forearm_l=(96, 0, 0), foot_r=(3.0, 0, -9.6, 0, 24), foot_l=(-2.8, 0, 1.0, -56, 24)), 'out_expo'),
        (18, dict(hips=(12, -34, 0), hips_pos=(0, 0, -7.4), torso=(12, -14, -4), chest=(20, -30, -6), head=(-26, 76, 0), arm_r=(172, 0, -10), forearm_r=(26, 0, 0), arm_l=(-32, 0, -28), forearm_l=(96, 0, 0), foot_r=(3.0, 0, -9.6, 0, 24), foot_l=(-2.8, 0, 1.0, -50, 24)), 'out_sine'),
        (26, {}, 'inout_sine')], None,
        dict(r=[(0, (5.6, -5.6, -11.5), (9.5, -12, -3.5), 40), (3, (6.4, -8.4, -8.6), (10, -14, -1.6), 60, 'out_cubic'), (7.8, (6.6, -9.0, -8), (10.2, -14, -1.4), 60, 'out_sine'), (10, (2.4, -1.6, -13), (6, -9.4, -9), 30, 'in_cubic'), (11.3, (2.2, 6.0, -10.6), (5.8, -3, -8), 20, 'out_expo'), (18, (2.3, 6.2, -10.2), (6, -2.8, -7.8), 20, 'out_sine'), (26, (5.6, -5.6, -11.5), (9.5, -12, -3.5), 40, 'inout_sine')],
             l=[(0, *FP_L), (3, (-3.6, -4.4, -11.6), (-8.4, -11, -4.6), 40, 'out_cubic'), (7.8, (-3.6, -4.2, -11.4), (-8.4, -11, -4.6), 40, 'out_sine'), (10, *FP_OFF_L, 'in_quad'), (18, *FP_OFF_L), (26, *FP_L, 'inout_sine')]),
        [[0, 0, 0, 0], [6, 2.4, -1, -1, 'inout_sine'], [10, .6, 0, 0, 'in_cubic'], [11.3, -3, 1.2, 1, 'out_expo'], [26, 0, 0, 0, 'inout_sine']])


def clips():
    out = {}
    for f in (guard_yaiba, hajiki_ru, hajiki_lu, hajiki_rd, hajiki_ld, hajiki_tsuyoi, hajiki_te_ru, hajiki_te_lu, hajiki_te_rd, hajiki_te_ld, hajiki_te_tsuyoi, hajikare_tsuyoi, uke_tome, kuzure,
              uchi_kesa, uchi_gyaku, uchi_nagi, uchi_ura, uchi_tame, uchi_tsuki, uchi_ashi, uchi_tsukami, kamae_teki, kimete_katana_1, kimete_katana_2, kimete_te_1, kimete_te_2):
        c = f()
        out[c.path.split('/')[-1]] = c.steps(hold=False)
    for n, s in (('hajikare_r', 1), ('hajikare_l', -1)):
        out[n] = _hajikare(n, s).steps(hold=False)
    return out
