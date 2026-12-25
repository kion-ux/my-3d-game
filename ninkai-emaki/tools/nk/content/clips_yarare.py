"""やられ・倒れ・起き上がり・最期と、並の敵(teki_*)の歩き・構え・得物の振り。
ゲームでは client/anim/body/BodyMoves が流す。倒れと起き上がりはサーバー(combat/effect/Knockdown)が合図する。

teki_* の振りは 0〜8 が振りかぶり、8〜9.5 が打ち、その後が振り抜き。振りかぶりは BodyMoves が間合いと間に合わせて進める。"""
import math

import numpy as np

from ..anim import Clip
from .clips_ashi import C, PX, S, STRIDE, V, _add, feet, gait
from .clips_kamae3 import LYING
from .poses import *

Z = dict(hand_r=(0, 0, 0), hand_l=(0, 0, 0))
PRONE = dict(hips=(-88, 0, 0), hips_pos=(0, -9.9, -2), torso=(3, 0, 0), chest=(4, 0, 0), head=(12, 58, 0), arm_r=(150, 0, 26), forearm_r=(58, 0, 0), arm_l=(28, 0, -40), forearm_l=(62, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0),
             leg_r=(-3, 0, 9), shin_r=(-14, 0, 0), ankle_r=(-58, 0, 0), leg_l=(2, 0, -7), shin_l=(-6, 0, 0), ankle_l=(-62, 0, 0))


# ---------------------------------------------------------------- 軽い被弾（加算。足は床に残り、foot_*_pos の分だけ踏み直す）

def yarare_mae():
    """正面から。頭が跳ね、腰が残って胸が折れ、右足が半歩下がって踏みとどまる。"""
    return _add('yarare_mae', 13, (.4, 4), [
        (0, dict(foot_r_pos=(0, 0, 0)), 'linear'),
        (1.6, dict(hips=(4, -7, 0), hips_pos=(.4, -.9, 1.7), torso=(8, -5, 1), chest=(12, -10, 3), head=(16, 8, -4), arm_r=(16, 0, 15), arm_l=(26, 0, -17), forearm_r=(18, 0, 0), forearm_l=(24, 0, 0), foot_r_pos=(.3, 1.3, 1.2)), 'out_cubic'),
        (4.2, dict(hips=(-1, -8, 0), hips_pos=(.4, -2.1, 1.9), torso=(-6, -4, 0), chest=(-7, -7, 1), head=(-10, 5, 2), arm_r=(6, 0, 12), arm_l=(10, 0, -13), forearm_r=(24, 0, 0), forearm_l=(28, 0, 0), foot_r_pos=(.6, 0, 3.4)), 'inout_sine'),
        (8.6, dict(hips=(-1, -3, 0), hips_pos=(.2, -.8, .8), torso=(-2, -1, 0), chest=(-2, -2, 0), head=(-2, 2, 0), arm_r=(-3, 0, 3), arm_l=(-3, 0, -3), forearm_r=(8, 0, 0), forearm_l=(8, 0, 0), foot_r_pos=(.4, 1.0, 1.8)), 'inout_sine'),
        (13, {}, 'inout_sine')], dict(torso=.2, chest=.5, head=.2, arm_r=.9, arm_l=1.1, forearm_r=1.6, forearm_l=1.8))


def yarare_ushiro():
    """背中から。腰が前へ突き出され、頭と腕が後ろに残り、左足が前へ泳いで支える。"""
    return _add('yarare_ushiro', 13, (.4, 4), [
        (0, dict(foot_l_pos=(0, 0, 0)), 'linear'),
        (1.6, dict(hips=(7, 6, 0), hips_pos=(0, -.7, -1.8), torso=(9, 4, 0), chest=(11, 7, -2), head=(22, -3, 0), arm_r=(-24, 0, 16), arm_l=(-30, 0, -18), forearm_r=(20, 0, 0), forearm_l=(16, 0, 0), foot_l_pos=(0, 1.4, -1.6)), 'out_cubic'),
        (4.4, dict(hips=(-7, 7, 0), hips_pos=(0, -2.2, -2.2), torso=(-10, 3, 0), chest=(-13, 5, 0), head=(-6, -3, 0), arm_r=(20, 0, 12), arm_l=(14, 0, -14), forearm_r=(18, 0, 0), forearm_l=(24, 0, 0), foot_l_pos=(-.3, 0, -3.8)), 'inout_sine'),
        (8.8, dict(hips=(-1, 3, 0), hips_pos=(0, -.8, -.9), torso=(-1, 1, 0), chest=(0, 2, 0), head=(3, -1, 0), arm_r=(-4, 0, 3), arm_l=(-3, 0, -3), forearm_r=(8, 0, 0), forearm_l=(8, 0, 0), foot_l_pos=(-.1, 1.0, -1.9)), 'inout_sine'),
        (13, {}, 'inout_sine')], dict(torso=.2, chest=.5, head=.3, arm_r=.9, arm_l=1.1, forearm_r=1.6, forearm_l=1.8))


def yarare_yoko():
    """右から打たれて左へ。胸が横に折れ、左足を開いて受け、右腕が遅れてぶら下がる。"""
    return _add('yarare_yoko', 13, (.4, 4), [
        (0, dict(foot_l_pos=(0, 0, 0)), 'linear'),
        (1.6, dict(hips=(0, 8, 5), hips_pos=(-1.6, -.8, .3), torso=(-3, 8, 10), chest=(-4, 14, 14), head=(0, -10, -17), arm_r=(6, 0, 26), arm_l=(12, 0, -32), forearm_r=(14, 0, 0), forearm_l=(26, 0, 0), foot_l_pos=(-1.4, 1.4, 0)), 'out_cubic'),
        (4.4, dict(hips=(-2, 7, 1), hips_pos=(-2.0, -2.2, .4), torso=(-6, 5, 2), chest=(-8, 9, 1), head=(-3, -9, 9), arm_r=(12, 0, 4), arm_l=(8, 0, -22), forearm_r=(26, 0, 0), forearm_l=(22, 0, 0), foot_l_pos=(-3.4, 0, .4)), 'inout_sine'),
        (8.8, dict(hips=(0, 3, -1), hips_pos=(-.8, -.8, .2), torso=(-1, 2, -2), chest=(-1, 3, -3), head=(1, -3, 1), arm_r=(-3, 0, 2), arm_l=(-2, 0, -5), forearm_r=(8, 0, 0), forearm_l=(8, 0, 0), foot_l_pos=(-1.8, 1.0, .2)), 'inout_sine'),
        (13, {}, 'inout_sine')], dict(torso=.2, chest=.5, head=.3, arm_r=.9, arm_l=1.1, forearm_r=1.6, forearm_l=1.8))


# ---------------------------------------------------------------- 吹き飛び

def kirimomi():
    """きりもみ。宙で背から回りながら、手足が外へ振られて伸び縮みする。"""
    c = Clip('player/kirimomi', 15, 'loop', mask='full', fade=(2.5, 2), air=True)

    def b(p):
        return {'root': (360 * p, 0, 0), 'root_pos': (0, 11 - 13 * C(p), -13 * S(p)), 'hips': (6 * S(p, .1), 12 * S(p, .3), 8 * S(p)), 'hips_pos': (0, 0, 0), 'torso': (10 + 8 * S(p, .15), 6 * S(p, .2), 5 * S(p, -.1)), 'chest': (10 + 10 * S(p, .05), 10 * S(p, .1), 7 * S(p, -.2)), 'head': (14 * S(p, -.1), 12 * S(p, .2), 8 * S(p, -.3)),
                'arm_r': (26 + 34 * S(p, -.05), 0, 78 + 24 * S(p, .2)), 'arm_l': (34 + 30 * S(p, .4), 0, -84 - 22 * S(p, .55)), 'forearm_r': (34 + 22 * S(p, -.2), 0, 0), 'forearm_l': (38 + 22 * S(p, .25), 0, 0),
                'leg_r': (24 + 26 * S(p, .1), 0, 12), 'shin_r': (-46 - 26 * S(p, -.05), 0, 0), 'leg_l': (14 + 30 * S(p, .55), 0, -14), 'shin_l': (-42 - 28 * S(p, .4), 0, 0), 'ankle_r': (-28, 0, 0), 'ankle_l': (-28, 0, 0)}
    for k in b(0):
        c.ch[k] = lambda t, k=k: np.asarray(b(t / 15)[k], float)
    return c


def kabe_uchi():
    """壁に叩きつけられる。背から張りつき、頭が打って跳ね、ずり落ちて尻をつく。"""
    c = Clip('player/kabe_uchi', 26, 'hold', mask='full', fade=(.4, 4), air=True)
    c.key(0, Z, hips=(4, 0, 0), hips_pos=(0, 1, 1), torso=(-8, 0, 0), chest=(-8, 0, 0), head=(-20, 0, 0), arm_r=(80, 0, 40), forearm_r=(20, 0, 0), arm_l=(84, 0, -44), forearm_l=(20, 0, 0), foot_r=(2.6, 3, -4, 0, 14), foot_l=(-2.6, 2, -5, 0, 14), knee_r=10, knee_l=10)
    c.key(1.6, Z, hips=(2, 0, 0), hips_pos=(0, 1.2, 3.0), torso=(6, 0, 0), chest=(8, 0, 0), head=(24, 6, 0), arm_r=(4, 0, 104), forearm_r=(20, 0, 0), arm_l=(4, 0, -96), forearm_l=(26, 0, 0), foot_r=(3.4, 2.4, .6, -20, 20), foot_l=(-3.2, 2.2, .2, -20, 18), knee_r=20, knee_l=20, ease='out_quart')
    c.key(5, Z, hips=(3, 0, 1), hips_pos=(.2, .4, 3.0), torso=(2, 0, 1), chest=(-2, 0, 2), head=(-16, 8, 4), arm_r=(6, 0, 84), forearm_r=(30, 0, 0), arm_l=(8, 0, -74), forearm_l=(36, 0, 0), foot_r=(3.4, 1.4, 0, -14, 20), foot_l=(-3.2, 1.2, -.4, -14, 18), knee_r=20, knee_l=20, ease='inout_sine')
    c.key(15, Z, hips=(14, -4, 3), hips_pos=(.4, -9.4, 1.6), torso=(-8, 0, 2), chest=(-14, 0, 4), head=(-26, 10, 6), arm_r=(10, 0, 30), forearm_r=(26, 0, 0), arm_l=(20, 0, -24), forearm_l=(34, 0, 0), foot_r=(4.0, 0, -8.2, 14, 22), foot_l=(-3.6, 0, -5.8, 6, 16), knee_r=16, knee_l=18, ease='in_quad')
    c.key(17.5, Z, hips=(12, -4, 4), hips_pos=(.4, -9.0, 1.7), torso=(-11, 0, 3), chest=(-19, 0, 6), head=(-34, 10, 8), arm_r=(6, 0, 20), forearm_r=(30, 0, 0), arm_l=(14, 0, -18), forearm_l=(38, 0, 0), foot_r=(4.0, 0, -8.4, 14, 22), foot_l=(-3.6, 0, -5.8, 6, 16), knee_r=16, knee_l=18, ease='out_quad')
    c.key(26, Z, hips=(14, -4, 5), hips_pos=(.4, -9.4, 1.6), torso=(-12, 0, 4), chest=(-22, 0, 7), head=(-38, 10, 9), arm_r=(4, 0, 17), forearm_r=(30, 0, 0), arm_l=(12, 0, -16), forearm_l=(38, 0, 0), foot_r=(4.0, 0, -8.6, 14, 22), foot_l=(-3.6, 0, -5.8, 6, 16), knee_r=16, knee_l=18, ease='inout_sine')
    c.lag(head=.4, arm_r=.6, arm_l=.8, forearm_r=1.2, forearm_l=1.4)
    c.ev([1.2, 'fx:core/land_dust@chest'], [1.2, 'sound:taijutsu.land'], [1.2, 'shake:0.35'])
    return c


def suberi_uke():
    """飛ばされて足から着き、低く滑って止まる。右手で床を掻き、顔は相手から離れない。"""
    c = Clip('player/suberi_uke', 26, mask='full', fade=(.8, 5))
    F = dict(foot_r=(4.4, 0, 7.4, -26, 34), foot_l=(-3.4, 0, -5.4, 16, 6), knee_r=22, knee_l=12)
    c.key(0, Z, F, hips=(6, -14, 0), hips_pos=(0, -2.4, 1.0), torso=(-4, -4, 0), chest=(-4, -6, 0), look=(-8, 0, 0), arm_r=(20, 0, 60), forearm_r=(30, 0, 0), arm_l=(60, 0, -60), forearm_l=(28, 0, 0), plant_r=(7.4, 5, 1), plantw_r=0)
    c.key(3, Z, F, hips=(-16, -26, -5), hips_pos=(.8, -6.6, 2.4), torso=(-18, -6, -6), chest=(-16, -8, -8), look=(-4, 0, 0), arm_r=(14, 0, 40), forearm_r=(14, 0, 0), arm_l=(24, 0, -86), forearm_l=(34, 0, 0), plant_r=(7.6, 3.2, .2), plantw_r=1, ease='out_cubic')
    c.key(11, Z, F, hips=(-18, -24, -5), hips_pos=(.8, -6.9, 2.0), torso=(-19, -6, -6), chest=(-17, -8, -8), look=(0, 0, 0), arm_r=(14, 0, 40), forearm_r=(14, 0, 0), arm_l=(10, 0, -70), forearm_l=(40, 0, 0), plant_r=(7.4, 3.2, -1.4), plantw_r=1, ease='out_sine')
    c.key(26, Z, dict(KAMAE), foot_r=(4.0, 0, 6.6, 0, 42), foot_l=(-3.2, 0, -5.0, 0, 8), plant_r=(7.0, 8, -3), plantw_r=0, hips_pos=(0, -3.4, 1.0), ease='inout_cubic')
    c.lag(arm_l=.7, forearm_l=1.2)
    return c


# ---------------------------------------------------------------- 倒れと起き上がり

def taore_mae():
    """前へ倒れる。膝、手、胸、顔の順に着き、胸が一度はねる。"""
    c = Clip('player/taore_mae', 40, 'hold', mask='full', fade=(1.2, 4), air=True)
    L = dict(footw_r=0, footw_l=0)
    c.key(0, Z, hips=(-14, 0, 0), hips_pos=(0, -1.6, -1), torso=(-10, 0, 0), chest=(-8, 0, 0), head=(20, 0, 0), arm_r=(60, 0, 24), forearm_r=(40, 0, 0), arm_l=(50, 0, -24), forearm_l=(40, 0, 0), leg_r=(8, 0, 4), shin_r=(-26, 0, 0), ankle_r=(-10, 0, 0), leg_l=(26, 0, -4), shin_l=(-30, 0, 0), ankle_l=(0, 0, 0))
    c.key(4, Z, hips=(-34, 0, 2), hips_pos=(0, -6.0, -2), torso=(-10, 0, 0), chest=(-6, 0, 0), head=(26, 10, 0), arm_r=(122, 0, 22), forearm_r=(36, 0, 0), arm_l=(112, 0, -26), forearm_l=(40, 0, 0), leg_r=(-22, 0, 6), shin_r=(-42, 0, 0), ankle_r=(-46, 0, 0), leg_l=(-12, 0, -6), shin_l=(-54, 0, 0), ankle_l=(-46, 0, 0), ease='in_quad')
    c.key(7, PRONE, hips=(-80, 0, 0), hips_pos=(0, -9.2, -2), torso=(8, 0, 0), chest=(10, 0, 0), head=(24, 34, 0), arm_r=(138, 0, 24), forearm_r=(70, 0, 0), arm_l=(110, 0, -36), forearm_l=(74, 0, 0), leg_r=(-2, 0, 8), shin_r=(-46, 0, 0), leg_l=(0, 0, -7), shin_l=(-34, 0, 0), ease='in_quad')
    c.key(9, PRONE, hips=(-85, 0, 0), hips_pos=(0, -9.3, -2), chest=(9, 0, 0), head=(20, 50, 0), arm_l=(70, 0, -42), shin_r=(-30, 0, 0), shin_l=(-22, 0, 0), ease='out_quad')
    c.key(12, PRONE, ease='in_quad')
    c.key(26, PRONE, chest=(6, 0, 0), torso=(4, 0, 0), ease='inout_sine')
    c.key(40, PRONE, ease='inout_sine')
    c.lag(arm_r=.5, arm_l=.8, forearm_r=1, forearm_l=1.2, head=.5)
    c.ev([6.4, 'fx:core/land_dust@root'], [6.4, 'sound:taijutsu.land'])
    return c


CROUCH = dict(hips=(-24, -10, 0), hips_pos=(0, -6.2, .6), torso=(-20, -4, 0), chest=(-16, -4, 0), head=(42, 14, 0), arm_r=(24, 0, 28), forearm_r=(40, 0, 0), arm_l=(34, 0, -22), forearm_l=(44, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0),
              foot_r=(3.2, 0, 4.4, -24, 26), foot_l=(-3.0, 0, -3.6, 0, 10), footw_r=1, footw_l=1, knee_r=20, knee_l=16)
UP = dict(hips=(-4, -8, 0), hips_pos=(0, -1.6, .3), torso=(-5, -2, 0), chest=(-6, -2, 0), head=(13, 12, 0), arm_r=(4, 0, 9), forearm_r=(26, 0, 0), arm_l=(10, 0, -9), forearm_l=(30, 0, 0), hand_r=(0, 0, 0), hand_l=(0, 0, 0),
          foot_r=(2.8, 0, 3.0, 0, 20), foot_l=(-2.6, 0, -2.6, 0, 8), footw_r=1, footw_l=1, knee_r=10, knee_l=8)


def okiru_mae():
    """うつ伏せから。両手で床を押し、片膝を引きつけ、前足を立てて腰から起きる。"""
    c = Clip('player/okiru_mae', 26, mask='full', fade=(1.5, 5), air=True)
    k = dict(leg_r=(60, 0, 5), shin_r=(-100, 0, 0), leg_l=(60, 0, -5), shin_l=(-100, 0, 0), ankle_r=(-20, 0, 0), ankle_l=(-10, 0, 0))
    c.key(0, PRONE, footw_r=0, footw_l=0, foot_r=(3.4, 1.2, 11, -50, 10), foot_l=(-3.2, 1.2, 10, -50, 8), knee_r=6, knee_l=6)
    c.key(6, PRONE, hips=(-80, 0, 0), hips_pos=(0, -8.4, 0), torso=(14, 0, 0), chest=(18, 0, 0), head=(22, 18, 0), arm_r=(64, 0, 16), forearm_r=(52, 0, 0), arm_l=(60, 0, -18), forearm_l=(56, 0, 0), leg_r=(6, 0, 8), shin_r=(-40, 0, 0), leg_l=(4, 0, -7), shin_l=(-24, 0, 0), footw_r=0, footw_l=0, foot_r=(3.4, 1.0, 10, -50, 14), foot_l=(-3.2, 1.2, 10, -50, 8), knee_r=10, knee_l=8, ease='inout_sine')
    c.key(12, dict(Z, **k), hips=(-62, -6, 0), hips_pos=(0, -5.4, 1.4), torso=(-6, 0, 0), chest=(4, 0, 0), head=(44, 10, 0), arm_r=(70, 0, 12), forearm_r=(6, 0, 0), arm_l=(66, 0, -14), forearm_l=(12, 0, 0), footw_r=1, footw_l=1, foot_r=(3.2, .8, 6.6, -40, 20), foot_l=(-3.0, 0, -1.6, 0, 12), knee_r=14, knee_l=18, ease='inout_sine')
    c.set(9, 'inout_sine', foot_l=(-3.2, 3.2, 3.4, -20, 10))
    c.key(17, dict(k), CROUCH, foot_r=(3.2, .4, 5.4, -30, 24), foot_l=(-3.0, 0, -2.4, 0, 10), arm_l=(52, 0, -8), forearm_l=(26, 0, 0), ease='inout_sine')
    c.key(26, dict(k), UP, foot_r=(3.0, 0, 4.4, 0, 22), foot_l=(-3.0, 0, -2.4, 0, 8), ease='inout_cubic')
    c.lag(head=.6, arm_r=.6, arm_l=.9, forearm_r=1, forearm_l=1.3)
    return c


def okiru_yoko():
    """仰向けから。上体を起こして右へ転がり、手をついて片膝になり、よろめいて立つ。並の敵はこちら。"""
    c = Clip('player/okiru_yoko', 28, mask='full', fade=(1.5, 5), air=True)
    k = dict(leg_r=(60, 0, 5), shin_r=(-90, 0, 0), leg_l=(60, 0, -5), shin_l=(-90, 0, 0))
    c.key(0, dict(k), LYING, footw_r=1, footw_l=1)
    c.key(7, Z, dict(k), hips=(44, -8, -4), hips_pos=(.4, -9.2, -2.4), torso=(-22, -6, -4), chest=(-28, -10, -6), head=(-20, 10, 0), arm_r=(-30, 0, 34), forearm_r=(16, 0, 0), arm_l=(66, 0, -8), forearm_l=(36, 0, 0), foot_r=(3.4, .5, -10.6, 14, 18), foot_l=(-2.6, 0, -9.0, 4, 10), footw_r=1, footw_l=1, knee_r=10, knee_l=14, ease='inout_sine')
    c.key(13.5, Z, dict(k), hips=(-18, -30, -14), hips_pos=(1.6, -7.2, -1.2), torso=(-24, -10, -8), chest=(-18, -10, -8), head=(16, 24, 8), arm_r=(20, 0, 30), forearm_r=(6, 0, 0), arm_l=(40, 0, -18), forearm_l=(46, 0, 0), foot_r=(4.0, .9, 3.4, -40, 26), foot_l=(-2.8, 0, -5.4, 0, 8), footw_r=1, footw_l=1, knee_r=24, knee_l=14, ease='inout_sine')
    c.key(20, Z, dict(k), hips=(-16, -14, 4), hips_pos=(-.6, -3.4, -.4), torso=(-16, -4, 5), chest=(-14, -4, 6), head=(10, 10, -8), arm_r=(22, 0, 14), forearm_r=(20, 0, 0), arm_l=(14, 0, -26), forearm_l=(28, 0, 0), foot_r=(3.4, 0, 3.6, -8, 22), foot_l=(-3.0, 0, -4.4, 0, 8), footw_r=1, footw_l=1, knee_r=12, knee_l=10, ease='inout_sine')
    c.key(28, dict(k), UP, foot_r=(3.4, 0, 3.6, 0, 20), foot_l=(-3.0, 0, -4.0, 0, 8), ease='inout_sine')
    c.steps(lift=1.4, hold=False)
    c.lag(head=.8, arm_r=.6, arm_l=.9, forearm_r=1.1, forearm_l=1.3)
    return c


# ---------------------------------------------------------------- 最期（20tick で消えるので、14tick までに着く）

def saigo_ushiro():
    """のけぞって膝が抜け、背から落ちる。腕が遅れて床を打つ。"""
    c = Clip('player/saigo_ushiro', 24, 'hold', mask='full', fade=(1.5, 4), air=True)
    k = dict(leg_r=(10, 0, 5), shin_r=(-30, 0, 0), leg_l=(20, 0, -5), shin_l=(-30, 0, 0), knee_r=10, knee_l=12)
    c.key(0, Z, k, hips=(0, 0, 0), hips_pos=(0, -.6, .4), torso=(4, 0, 0), chest=(4, 0, 0), head=(8, 0, 0), arm_r=(10, 0, 10), forearm_r=(14, 0, 0), arm_l=(10, 0, -10), forearm_l=(14, 0, 0), foot_r=(2.4, 0, .6, 0, 12), foot_l=(-2.4, 0, -1.0, 0, 8))
    c.key(4, Z, k, hips=(14, -10, 4), hips_pos=(.4, -2.8, 2.2), torso=(16, -4, 4), chest=(20, -6, 6), head=(26, 10, -6), arm_r=(46, 0, 46), forearm_r=(26, 0, 0), arm_l=(60, 0, -40), forearm_l=(30, 0, 0), foot_r=(2.6, 0, 1.6, 0, 16), foot_l=(-2.4, 0, -1.6, 4, 8), ease='out_quad')
    c.key(10.5, k, LYING, hips=(80, -8, 4), hips_pos=(.4, -9.7, 1.0), torso=(6, 0, 0), chest=(8, 0, 0), head=(-14, 12, 0), arm_r=(70, 0, 70), forearm_r=(30, 0, 0), arm_l=(84, 0, -60), forearm_l=(34, 0, 0), foot_r=(3.0, .3, -8.6, 24, 20), foot_l=(-2.6, 2.6, -8.0, 26, 10), ease='in_quad')
    c.key(13, k, LYING, hips_pos=(.4, -9.4, .6), hips=(86, -8, 3), arm_r=(26, 0, 78), arm_l=(34, 0, -66), foot_r=(3.4, .3, -10.0, 34, 24), foot_l=(-2.6, .6, -8.2, 14, 14), ease='out_quad')
    c.key(16, k, LYING, hips_pos=(.4, -10.0, .4), hips=(88, -8, 3), head=(-4, 26, 0), arm_r=(4, 0, 80), arm_l=(4, 0, -66), foot_r=(3.6, .3, -10.6, 40, 30), foot_l=(-2.6, 0, -8.4, 6, 16), ease='in_quad')
    c.key(24, k, LYING, hips_pos=(.4, -10.0, .4), hips=(88, -8, 3), head=(-4, 34, 0), arm_r=(2, 0, 82), arm_l=(2, 0, -67), foot_r=(3.8, .3, -11.0, 44, 34), foot_l=(-2.6, 0, -8.6, 6, 18), ease='out_sine')
    c.lag(arm_r=.6, arm_l=.9, forearm_r=1.2, forearm_l=1.4, head=.5)
    c.ev([10.5, 'fx:core/land_dust@root'], [10.5, 'sound:taijutsu.land'])
    return c


def saigo_mae():
    """膝から落ち、ひと息おいて、手も出ずに前へ倒れる。"""
    c = Clip('player/saigo_mae', 24, 'hold', mask='full', fade=(1.5, 4), air=True)
    c.key(0, Z, hips=(-4, 0, 0), hips_pos=(0, -.8, 0), torso=(-8, 0, 0), chest=(-10, 0, 0), head=(-6, 0, 0), arm_r=(10, 0, 8), forearm_r=(24, 0, 0), arm_l=(10, 0, -8), forearm_l=(24, 0, 0), leg_r=(14, 0, 4), shin_r=(-26, 0, 0), leg_l=(10, 0, -4), shin_l=(-22, 0, 0), ankle_r=(4, 0, 0), ankle_l=(4, 0, 0))
    c.key(4.6, Z, hips=(6, 4, 0), hips_pos=(0, -6.0, 1.4), torso=(-12, 0, 0), chest=(-16, 2, 3), head=(-18, 0, 4), arm_r=(16, 0, 14), forearm_r=(20, 0, 0), arm_l=(20, 0, -14), forearm_l=(20, 0, 0), leg_r=(6, 0, 6), shin_r=(-96, 0, 0), leg_l=(10, 0, -7), shin_l=(-100, 0, 0), ankle_r=(-54, 0, 0), ankle_l=(-54, 0, 0), ease='in_quad')
    c.key(8, Z, hips=(-6, 6, 2), hips_pos=(0, -5.8, .6), torso=(-14, 2, 2), chest=(-20, 4, 4), head=(-28, 0, 6), arm_r=(20, 0, 8), forearm_r=(14, 0, 0), arm_l=(24, 0, -8), forearm_l=(14, 0, 0), leg_r=(-2, 0, 6), shin_r=(-82, 0, 0), leg_l=(2, 0, -7), shin_l=(-86, 0, 0), ankle_r=(-54, 0, 0), ankle_l=(-54, 0, 0), ease='inout_sine')
    P = dict(PRONE, arm_r=(12, 0, 24), forearm_r=(20, 0, 0), arm_l=(8, 0, -34), forearm_l=(38, 0, 0), hips_pos=(0, -9.9, -3))
    c.key(14, P, hips=(-84, 4, 0), head=(10, 40, 0), leg_r=(-2, 0, 8), shin_r=(-30, 0, 0), leg_l=(0, 0, -8), shin_l=(-38, 0, 0), ease='in_cubic')
    c.key(16, P, hips=(-86, 4, 0), hips_pos=(0, -9.5, -3), chest=(7, 0, 0), head=(14, 52, 0), shin_r=(-18, 0, 0), shin_l=(-22, 0, 0), ease='out_quad')
    c.key(18.5, P, hips=(-88, 4, 0), ease='in_quad')
    c.key(24, P, hips=(-88, 4, 0), head=(11, 62, 0), ease='out_sine')
    c.lag(arm_r=.5, arm_l=.8, forearm_r=1.1, forearm_l=1.3)
    c.ev([4.4, 'fx:core/step_dust@root'], [14, 'fx:core/land_dust@root'], [14, 'sound:taijutsu.land'])
    return c


def saigo_yoko():
    """捻れて崩れる。右の膝が抜け、体が半回転しながら横ざまに落ちて、腕が体の上へ落ちる。"""
    c = Clip('player/saigo_yoko', 24, 'hold', mask='full', fade=(1.5, 4), air=True)
    c.key(0, Z, hips=(0, 0, 0), hips_pos=(0, -.8, 0), torso=(-2, 6, 0), chest=(0, 10, 0), head=(4, -10, 0), arm_r=(20, 0, 20), forearm_r=(20, 0, 0), arm_l=(14, 0, -20), forearm_l=(20, 0, 0), leg_r=(6, 0, 3), shin_r=(-16, 0, 0), leg_l=(6, 0, -3), shin_l=(-16, 0, 0), ankle_r=(4, 0, 0), ankle_l=(4, 0, 0))
    c.key(4.5, Z, hips=(-8, 34, -10), hips_pos=(1.0, -4.4, .4), torso=(-10, 14, -8), chest=(-8, 18, -12), head=(-8, -16, -12), arm_r=(56, 0, 50), forearm_r=(30, 0, 0), arm_l=(-10, 0, -56), forearm_l=(24, 0, 0), leg_r=(38, 0, 6), shin_r=(-84, 0, 0), leg_l=(20, 0, -8), shin_l=(-54, 0, 0), ankle_r=(-20, 0, 0), ankle_l=(-10, 0, 0), ease='inout_sine')
    E = dict(hips=(-6, 62, -86), hips_pos=(2.6, -9.0, 1.0), torso=(-8, 6, -2), chest=(-10, 8, -4), head=(-4, -8, -10), arm_r=(64, 0, 4), forearm_r=(24, 0, 0), arm_l=(52, 0, 18), forearm_l=(40, 0, 0), leg_r=(34, 0, 2), shin_r=(-62, 0, 0), leg_l=(16, 0, 4), shin_l=(-36, 0, 0), ankle_r=(-24, 0, 0), ankle_l=(-24, 0, 0))
    c.key(12, Z, E, hips=(-8, 54, -74), hips_pos=(2.4, -8.4, .8), arm_l=(20, 0, -50), arm_r=(80, 0, 30), leg_l=(24, 0, -10), ease='in_quad')
    c.key(14.2, Z, E, hips_pos=(2.6, -8.6, 1.0), arm_l=(34, 0, -26), head=(-4, -8, -20), ease='out_quad')
    c.key(17, Z, E, ease='in_quad')
    c.key(24, Z, E, head=(-8, -8, -12), arm_l=(56, 0, 20), ease='out_sine')
    c.lag(arm_r=.6, arm_l=.8, forearm_r=1.2, forearm_l=1.4, head=.5)
    c.ev([12, 'fx:core/land_dust@root'], [12, 'sound:taijutsu.land'])
    return c


# ---------------------------------------------------------------- 並の敵

def teki_tatsu():
    """得物を提げて立つ兵。重心をゆっくり片足へ移し、肩で息をする。"""
    c = Clip('player/teki_tatsu', 72, 'loop', mask='auto', fade=(4, 4))
    P = dict(Z, hips=(-2, -6, 1), hips_pos=(.8, -1.1, .2), torso=(-4, -2, -1), chest=(-5, -3, -1), head=(9, 7, 0), arm_r=(-2, 0, 9), forearm_r=(20, 0, 0), arm_l=(2, 0, -10), forearm_l=(24, 0, 0), foot_r=(2.8, 0, 1.4, 0, 16), foot_l=(-2.7, 0, -1.6, 0, 8), knee_r=8, knee_l=8)
    c.key(0, P)
    c.set(34, 'inout_sine', hips=(-2, -4, -2), hips_pos=(-.9, -1.4, .1), torso=(-5, -2, 1), chest=(-6, -2, 1), arm_r=(3, 0, 10), arm_l=(-2, 0, -9))
    c.key(72, P, ease='inout_sine')
    c.lag(chest=1, head=2, arm_r=3, arm_l=3)
    c.breathe(1.1, 2)
    return c


def shikabane():
    """屍の歩き。右足で踏み、左足を引きずって投げ出す。首は肩へ落ち、片腕だけが前へ伸びる。"""
    s = STRIDE['shikabane'] * PX
    c = Clip('player/shikabane', 14, 'loop', mask='auto', fade=(3, 4), speed=s / 14)
    c.cyc('foot_r', [(.0, 2.0, .3, -4.6, 8, 14), (.1, 2.0, 0, -4.6 + s * .1, 0, 14), (.3, 2.0, 0, -4.6 + s * .3, 0, 14), (.54, 2.0, .2, -4.6 + s * .54, -14, 14), (.66, 2.3, 2.2, 3.4, -30, 16), (.8, 2.5, 2.6, -1.2, -12, 16), (.92, 2.3, 1.4, -4.6, 8, 14)])
    c.cyc('foot_l', [(.46, -2.6, .2, -3.4, 0, 30), (.58, -2.6, 0, -3.4 + s * .12, 0, 30), (.80, -2.7, 0, -3.4 + s * .34, 0, 32), (.02, -2.8, .2, -3.4 + s * .56, -16, 34), (.14, -3.2, .7, 4.6, -26, 38), (.26, -3.4, .8, .8, -20, 36), (.38, -3.0, .6, -2.8, -6, 32)])

    def b(p):
        r = p - .03
        return {'hips_pos': (1.0 * C(r, -.3) + .2, -2.0 - .9 * C(r, -.52), .4), 'hips': (-6 + 2 * C(r, -.5), 10 * C(r) + 4, 5 * C(r, -.28) - 1), 'torso': (-9 + 3 * C(r, -.6), -5 * C(r, -.06), -5 * C(r, -.34) - 2), 'chest': (-11 + 4 * C(r, -.66), -8 * C(r, -.12) - 4, -6 * C(r, -.4) - 3),
                'head': (12 + 5 * C(r, -.72), 6, 11 + 7 * C(r, -.5)), 'arm_r': (58 + 7 * C(r, -.62), 0, 2 + 6 * C(r, -.4)), 'arm_l': (20 + 15 * C(r, -.12), 0, -9 + 6 * C(r, -.45)), 'forearm_r': (26 + 11 * C(r, -.76), 0, 0), 'forearm_l': (22 + 12 * C(r, -.26), 0, 0), 'hand_r': (0, 0, 0), 'hand_l': (0, 0, 0)}
    for k in b(0.0):
        c.ch[k] = lambda t, k=k: np.asarray(b(t / 14)[k], float)
    c.ch['knee_r'], c.ch['knee_l'] = (lambda t: V(12)), (lambda t: V(-2))
    return c


def shikabane_tatsu():
    """屍の立ち姿。糸の緩んだ人形のように、頭から遅れて揺れる。"""
    c = Clip('player/shikabane_tatsu', 60, 'loop', mask='auto', fade=(4, 4))
    P = dict(Z, foot_r=(2.6, 0, 1.2, 0, 14), foot_l=(-2.8, 0, -.8, 0, 28), knee_r=10, knee_l=2)
    c.key(0, P)
    c.key(60, P)

    def b(p):
        return {'hips_pos': (1.0 * S(p), -1.8 - .3 * S(p, 0, 2), .2), 'hips': (-3, 6 * S(p, .1), 3 * S(p, -.03)), 'torso': (-8 + 2 * S(p, .2, 2), 3 * S(p, .05), -4 * S(p, -.1) - 2), 'chest': (-11 + 3 * S(p, .12, 2), 5 * S(p, -.05), -5 * S(p, -.16) - 2), 'head': (6 + 6 * S(p, 0, 2), 8 * S(p, -.2), 10 + 8 * S(p, -.24)),
                'arm_r': (16 + 6 * S(p, -.2), 0, 5 + 5 * S(p, -.2)), 'arm_l': (12 + 7 * S(p, .2), 0, -5 + 5 * S(p, -.22)), 'forearm_r': (22 + 7 * S(p, -.32), 0, 0), 'forearm_l': (18 + 7 * S(p, .08), 0, 0)}
    for k in b(0.0):
        c.ch[k] = lambda t, k=k: np.asarray(b(t / 60)[k], float)
    return c


def shikabane_te():
    """獲物を見つけた屍の両腕。左右ばらばらに空を掻く（腕だけ）。"""
    c = Clip('player/shikabane_te', 26, 'loop', mask='arms', fade=(4, 5), air=True)

    def b(p):
        return {'arm_r': (92 + 10 * S(p), 0, -5 + 6 * S(p, .3)), 'arm_l': (80 + 13 * S(p, .37), 0, 6 + 6 * S(p, .6)), 'forearm_r': (16 + 12 * S(p, -.18), 0, 0), 'forearm_l': (24 + 14 * S(p, .17), 0, 0)}
    for k in b(0.0):
        c.ch[k] = lambda t, k=k: np.asarray(b(t / 26)[k], float)
    return c


FT = dict(foot_r=(2.8, 0, 2.6, 0, 22), foot_l=(-2.7, 0, -2.4, 0, 8), knee_r=12, knee_l=10)


def _furi(name, length, rows, lag=None, ev=()):
    """得物の一振り。0〜8 振りかぶり / 8〜9.5 打ち / 残り 振り抜きと戻り。脚は歩いていない時だけ使う"""
    c = Clip('player/' + name, length, mask='auto', fade=(2, 5))
    for t, kw, e in rows:
        k = dict(FT, **kw)
        if t == 8.0:                 # 踏み込んだ足はまだ床から離れている。打ちの頭で着く
            for f in ('foot_r', 'foot_l'):
                k[f] = (k[f][0], .45, *k[f][2:])
        c.key(t, Z, k, ease=e)
    c.steps(lift=1.3, hold=False)
    c.lag(**(lag or dict(torso=.15, chest=.35, head=.5, forearm_r=.5, forearm_l=.6, hand_r=.7)))
    c.ev([8.2, 'sound:taijutsu.whoosh_light'], *ev)
    return c


READY = dict(hips=(-3, -8, 0), hips_pos=(0, -1.8, .2), torso=(-5, -3, 0), chest=(-6, -4, 0), head=(12, 12, 0), arm_r=(16, 0, 10), forearm_r=(34, 0, 0), arm_l=(22, 0, -10), forearm_l=(36, 0, 0))


def teki_kiru():
    """袈裟。得物を右肩の後ろへ引き上げ、腰から回って左下へ振り抜く。"""
    return _furi('teki_kiru', 24, [
        (0, READY, 'linear'),
        (7.2, dict(hips=(4, -32, 0), hips_pos=(.6, -2.2, 1.6), torso=(3, -12, 3), chest=(5, -20, 5), head=(3, 52, -4), arm_r=(134, 0, 34), forearm_r=(76, 0, 0), hand_r=(18, 0, 0), arm_l=(58, 0, -16), forearm_l=(36, 0, 0), foot_l=(-2.8, .8, -3.4, 8, 8)), 'inout_sine'),
        (8.0, dict(hips=(0, -24, 0), hips_pos=(.3, -2.8, .6), torso=(-2, -10, 3), chest=(0, -22, 5), head=(6, 48, -4), arm_r=(142, 0, 30), forearm_r=(64, 0, 0), hand_r=(14, 0, 0), arm_l=(50, 0, -20), forearm_l=(40, 0, 0), foot_l=(-2.8, 0, -5.4, 0, 8)), 'inout_sine'),
        (9.6, dict(hips=(-13, 22, 0), hips_pos=(-.4, -3.8, -1.4), torso=(-15, 10, -4), chest=(-16, 22, -7), head=(26, -36, 6), arm_r=(38, 0, -24), forearm_r=(14, 0, 0), hand_r=(-34, 0, 0), arm_l=(-22, 0, -26), forearm_l=(40, 0, 0), foot_r=(2.8, .5, 3.4, -24, 30), foot_l=(-2.8, 0, -5.4, 0, 8)), 'out_quart'),
        (12.4, dict(hips=(-15, 28, 0), hips_pos=(-.4, -4.1, -1.5), torso=(-17, 13, -5), chest=(-19, 27, -8), head=(28, -44, 6), arm_r=(20, 0, -40), forearm_r=(26, 0, 0), hand_r=(-46, 0, 0), arm_l=(-30, 0, -28), forearm_l=(44, 0, 0), foot_r=(2.8, .5, 3.4, -24, 30), foot_l=(-2.8, 0, -5.4, 0, 8)), 'out_sine'),
        (24, dict(READY, foot_r=(2.8, 0, 2.2, 0, 22), foot_l=(-2.8, 0, -3.4, 0, 8)), 'inout_cubic')])


def teki_kaesu():
    """返し。左の腰から右上へ、体を開きながら払う。"""
    return _furi('teki_kaesu', 23, [
        (0, READY, 'linear'),
        (7.2, dict(hips=(-6, 26, 0), hips_pos=(-.6, -2.8, .8), torso=(-8, 12, -3), chest=(-8, 24, -5), head=(12, -46, 4), arm_r=(52, 0, -52), forearm_r=(64, 0, 0), hand_r=(-20, 0, 0), arm_l=(20, 0, -30), forearm_l=(60, 0, 0), foot_r=(2.8, .8, .8, 6, 14)), 'inout_sine'),
        (8.0, dict(hips=(-7, 18, 0), hips_pos=(-.3, -3.2, 0), torso=(-9, 11, -3), chest=(-9, 25, -5), head=(13, -42, 4), arm_r=(56, 0, -54), forearm_r=(60, 0, 0), hand_r=(-24, 0, 0), arm_l=(26, 0, -24), forearm_l=(60, 0, 0), foot_r=(2.8, 0, -1.8, 0, 14)), 'inout_sine'),
        (9.6, dict(hips=(-2, -26, 0), hips_pos=(.6, -2.8, -1.0), torso=(-2, -12, 3), chest=(2, -24, 6), head=(8, 48, -5), arm_r=(74, 0, 66), forearm_r=(12, 0, 0), hand_r=(-30, 0, 0), arm_l=(-28, 0, -34), forearm_l=(28, 0, 0), foot_r=(2.8, 0, -1.8, 0, 14), foot_l=(-2.7, .5, .8, -20, 14)), 'out_quart'),
        (12.2, dict(hips=(0, -32, 0), hips_pos=(.7, -3.0, -1.0), torso=(1, -15, 4), chest=(6, -30, 7), head=(5, 58, -6), arm_r=(66, 0, 92), forearm_r=(26, 0, 0), hand_r=(-18, 0, 0), arm_l=(-36, 0, -36), forearm_l=(32, 0, 0), foot_r=(2.8, 0, -1.8, 0, 14), foot_l=(-2.7, .5, .8, -20, 14)), 'out_sine'),
        (23, dict(READY, foot_r=(2.8, 0, 1.2, 0, 20), foot_l=(-2.7, 0, -2.4, 0, 8)), 'inout_cubic')])


def teki_ono():
    """斧。両手で天まで振りかぶって反り、体ごと落とす。床を打って跳ね返る。"""
    return _furi('teki_ono', 28, [
        (0, READY, 'linear'),
        (7.2, dict(hips=(9, -12, 0), hips_pos=(0, -.4, 1.8), torso=(9, -4, 0), chest=(13, -4, 0), head=(4, 18, 0), arm_r=(168, 0, 6), forearm_r=(48, 0, 0), hand_r=(34, 0, 0), arm_l=(150, 0, 14), forearm_l=(66, 0, 0), foot_l=(-2.7, 2.2, -3.6, 16, 8)), 'inout_sine'),
        (8.0, dict(hips=(2, -8, 0), hips_pos=(0, -1.2, .4), torso=(4, -3, 0), chest=(8, -2, 0), head=(8, 14, 0), arm_r=(166, 0, 5), forearm_r=(40, 0, 0), hand_r=(30, 0, 0), arm_l=(150, 0, 14), forearm_l=(58, 0, 0), foot_l=(-2.7, .4, -6.0, 4, 8)), 'inout_sine'),
        (9.8, dict(hips=(-30, 6, 0), hips_pos=(0, -5.8, -1.6), torso=(-24, 4, 0), chest=(-24, 4, 0), head=(56, -10, 0), arm_r=(46, 0, -8), forearm_r=(8, 0, 0), hand_r=(-30, 0, 0), arm_l=(42, 0, 22), forearm_l=(18, 0, 0), foot_r=(2.8, .8, 4.4, -34, 24), foot_l=(-2.7, 0, -6.0, 0, 8)), 'out_quart'),
        (11.6, dict(hips=(-26, 6, 0), hips_pos=(0, -5.2, -1.4), torso=(-21, 4, 0), chest=(-19, 4, 0), head=(50, -10, 0), arm_r=(56, 0, -8), forearm_r=(14, 0, 0), hand_r=(-24, 0, 0), arm_l=(50, 0, 20), forearm_l=(24, 0, 0), foot_r=(2.8, .8, 4.4, -34, 24), foot_l=(-2.7, 0, -6.0, 0, 8)), 'out_quad'),
        (16, dict(hips=(-26, 5, 0), hips_pos=(0, -5.4, -1.4), torso=(-21, 4, 0), chest=(-20, 4, 0), head=(50, -9, 0), arm_r=(50, 0, -8), forearm_r=(12, 0, 0), hand_r=(-28, 0, 0), arm_l=(40, 0, 6), forearm_l=(30, 0, 0), foot_r=(2.8, .8, 4.4, -34, 24), foot_l=(-2.7, 0, -6.0, 0, 8)), 'inout_sine'),
        (28, dict(READY, foot_r=(2.8, 0, 2.6, 0, 22), foot_l=(-2.7, 0, -4.0, 0, 8)), 'inout_cubic')], ev=([9.6, 'fx:core/step_dust@item_r'],))


def teki_tsuku():
    """突き。穂先を引いて溜め、後ろ足で床を蹴って腕と体を一直線に伸ばす。"""
    return _furi('teki_tsuku', 25, [
        (0, READY, 'linear'),
        (7.2, dict(hips=(1, -40, 0), hips_pos=(0, -3.0, 2.4), torso=(-3, -12, 0), chest=(-2, -18, 0), head=(6, 62, 0), arm_r=(-18, 0, 24), forearm_r=(104, 0, 0), hand_r=(0, 0, 0), arm_l=(76, 0, -4), forearm_l=(12, 0, 0), foot_l=(-2.7, .9, -3.0, 10, 6)), 'inout_sine'),
        (8.0, dict(hips=(-5, -30, 0), hips_pos=(0, -3.6, .6), torso=(-7, -10, 0), chest=(-6, -16, 0), head=(12, 52, 0), arm_r=(0, 0, 20), forearm_r=(98, 0, 0), hand_r=(0, 0, 0), arm_l=(64, 0, -8), forearm_l=(20, 0, 0), foot_l=(-2.7, 0, -6.6, 0, 6)), 'inout_sine'),
        (9.5, dict(hips=(-15, 26, 0), hips_pos=(0, -4.6, -3.0), torso=(-13, 10, 0), chest=(-11, 24, 0), head=(32, -46, 0), arm_r=(106, 0, -14), forearm_r=(4, 0, 0), hand_r=(0, 0, 0), arm_l=(-38, 0, -22), forearm_l=(34, 0, 0), foot_r=(2.8, .8, 5.0, -38, 34), foot_l=(-2.7, 0, -6.6, 0, 6)), 'out_quart'),
        (12, dict(hips=(-15, 28, 0), hips_pos=(0, -4.7, -3.2), torso=(-13, 11, 0), chest=(-11, 26, 0), head=(32, -48, 0), arm_r=(104, 0, -15), forearm_r=(6, 0, 0), hand_r=(0, 0, 0), arm_l=(-42, 0, -22), forearm_l=(36, 0, 0), foot_r=(2.8, .8, 5.0, -38, 34), foot_l=(-2.7, 0, -6.6, 0, 6)), 'out_sine'),
        (25, dict(READY, foot_r=(2.8, 0, 2.6, 0, 22), foot_l=(-2.7, 0, -3.6, 0, 8)), 'inout_cubic')])


def teki_tsume():
    """素手の屍。右腕を高く振り上げ、首ごと投げ出すように叩き下ろす。勢いで前へのめる。"""
    return _furi('teki_tsume', 25, [
        (0, dict(READY, head=(8, 6, 10), arm_r=(80, 0, 0), arm_l=(70, 0, 4)), 'linear'),
        (7.2, dict(hips=(6, -22, 0), hips_pos=(.6, -1.6, 1.6), torso=(6, -10, 4), chest=(10, -20, 9), head=(10, 34, 14), arm_r=(152, 0, 30), forearm_r=(58, 0, 0), arm_l=(78, 0, -4), forearm_l=(22, 0, 0), foot_l=(-2.8, .8, -2.6, 8, 20)), 'inout_sine'),
        (8.0, dict(hips=(0, -16, 0), hips_pos=(.4, -2.2, .6), torso=(1, -8, 4), chest=(5, -20, 8), head=(12, 28, 14), arm_r=(154, 0, 26), forearm_r=(50, 0, 0), arm_l=(66, 0, -8), forearm_l=(26, 0, 0), foot_l=(-2.8, 0, -5.0, 0, 20)), 'inout_sine'),
        (9.7, dict(hips=(-17, 20, 0), hips_pos=(-.4, -3.6, -1.8), torso=(-19, 10, -5), chest=(-21, 20, -9), head=(22, -26, -6), arm_r=(50, 0, -18), forearm_r=(10, 0, 0), arm_l=(6, 0, -20), forearm_l=(30, 0, 0), foot_r=(2.8, .5, 3.6, -24, 26), foot_l=(-2.8, 0, -5.0, 0, 20)), 'out_quart'),
        (12.6, dict(hips=(-21, 25, 0), hips_pos=(-.4, -4.4, -2.0), torso=(-23, 13, -6), chest=(-25, 26, -10), head=(14, -30, -4), arm_r=(20, 0, -32), forearm_r=(24, 0, 0), arm_l=(-4, 0, -24), forearm_l=(26, 0, 0), foot_r=(2.8, .5, 3.6, -24, 26), foot_l=(-2.8, 0, -5.0, 0, 20)), 'out_sine'),
        (25, dict(READY, head=(8, 6, 10), foot_r=(2.8, 0, 2.6, 0, 22), foot_l=(-2.8, 0, -3.2, 0, 20)), 'inout_cubic')], lag=dict(torso=.2, chest=.5, head=.9, forearm_r=.8, forearm_l=.8))


def teki_iru():
    """射た後の跳ね。弦の手が後ろへ抜け、胸が開く（加算）。"""
    return _add('teki_iru', 12, (.3, 4), [
        (0, {}, 'linear'),
        (1.4, dict(hips=(2, -4, 0), hips_pos=(0, -.4, .7), torso=(3, -5, 0), chest=(4, -9, 0), head=(-3, 8, 0), arm_r=(9, 0, 3), arm_l=(-10, 24, -34), forearm_l=(16, 0, 0)), 'out_cubic'),
        (5, dict(hips=(-1, -1, 0), hips_pos=(0, -.5, .1), torso=(-2, -1, 0), chest=(-2, -3, 0), head=(1, 3, 0), arm_r=(-4, 0, 0), arm_l=(-5, 10, -18), forearm_l=(12, 0, 0)), 'inout_sine'),
        (12, {}, 'inout_sine')], dict(torso=.2, chest=.4, arm_l=.2, forearm_l=.8))


# 滑らかさの検査に渡す印: 体が打たれる・床に着く時刻（そこでは急に変わってよい）。振りの 4〜8 は振りかぶりで、ゲームでは半分より遅く進む
HITS = {'yarare_mae': (1.6, 4), 'yarare_ushiro': (1.6, 4), 'yarare_yoko': (1.6, 4), 'kirimomi': range(0, 18, 3), 'taore_mae': (4, 7, 9.4), 'saigo_ushiro': (2, 10.5, 13), 'saigo_mae': (4.6, 14, 16), 'saigo_yoko': (3.4, 12, 14), 'teki_iru': (.8, 1.6), 'okiru_yoko': (4.4,)}
DRAG = {'kirimomi', 'kabe_uchi', 'taore_mae', 'saigo_ushiro', 'saigo_mae', 'saigo_yoko', 'shikabane'}

ALL = [yarare_mae, yarare_ushiro, yarare_yoko, kirimomi, kabe_uchi, suberi_uke, taore_mae, okiru_mae, okiru_yoko, saigo_ushiro, saigo_mae, saigo_yoko, teki_tatsu, shikabane, shikabane_tatsu, shikabane_te,
       teki_kiru, teki_kaesu, teki_ono, teki_tsuku, teki_tsume, teki_iru]


def clips():
    out = {}
    for f in ALL:
        c = f()
        n = f.__name__
        c.hits, c.drag = tuple(HITS.get(n, (3.6, 6.2, 8.8) if n.startswith('teki_') and c.loop == 'once' else ())), n in DRAG
        out[c.path] = c
    return out
