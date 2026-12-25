"""人型の敵の暮らしと合図: 火にあたる・研ぐ・見張る・眠る、気づく・怪しむ・呼ぶ、職能の見せ技の身振り。"""
import math

import numpy as np

from ..anim import Clip
from .clips_kamae3 import V, living
from .poses import *

TAU = 2 * math.pi
# 火のそばに腰を落とす: 踵をつけてしゃがみ、前腕を膝に預ける
SHAGAMI = dict(STAND, hips=(-14, 0, 0), hips_pos=(0, -7.7, 2.6), torso=(-16, 0, 0), chest=(-14, 0, 0), look=(-8, 0, 0),
               arm_r=(62, 0, 10), forearm_r=(44, 0, 0), arm_l=(66, 0, -8), forearm_l=(38, 0, 0), foot_r=(3.4, 0, -.6, 0, 26), foot_l=(-3.2, 0, -1.4, 0, 22), knee_r=22, knee_l=22)
# あぐら
AGURA = dict(STAND, hips=(-4, 0, 0), hips_pos=(0, -10.1, 1.5), torso=(-6, 0, 0), chest=(-8, 0, 0), look=(-10, 0, 0),
             arm_r=(34, 0, 12), forearm_r=(52, 0, 0), arm_l=(34, 0, -12), forearm_l=(52, 0, 0))
AGURA_ASHI = dict(leg_r=(74, 0, 52), shin_r=(-128, 0, 0), leg_l=(80, 0, -50), shin_l=(-124, 0, 0))
AGURA = {k: v for k, v in AGURA.items() if not k.startswith(('foot', 'knee'))} | AGURA_ASHI
# 片膝をつく: 左膝が地、右足が前
HIZA = dict(STAND, hips=(-6, 8, 0), hips_pos=(0, -6.6, 1.2), torso=(-14, 0, 0), chest=(-14, -4, 0), look=(-16, 0, 0), foot_r=(2.8, 0, -4.6, 0, 12), foot_l=(-2.6, 1.0, 6.6, -40, 8), knee_r=8, knee_l=4)
# 腕を組んで立つ
UDEGUMI = dict(STAND, hips=(0, -8, 1), hips_pos=(.5, -.35, 0), torso=(2, -2, 0), chest=(3, -3, -1), look=(0, 0, 0), arm_r=(38, 0, 26), forearm_r=(96, 0, 0), arm_l=(44, 0, -22), forearm_l=(92, 0, 0),
               foot_r=(3.2, 0, .9, 0, 24), foot_l=(-3.0, 0, -.7, 0, 14))


def _naka(name, base, length, f, fade=(9, 7)):
    c = Clip(f'player/{name}', length, 'loop', fade=fade)
    c.key(0, base)
    c.add(f)
    return c


def suwaru():
    n = 240

    def f(t, v):
        b, w = TAU * 4 * t / n, TAU * 2 * t / n
        v['chest'] = v['chest'] + V(1.8 * math.sin(b), 2 * math.sin(w), 1.0 * math.sin(w + 1))
        v['torso'] = v['torso'] + V(0, 0, 1.4 * math.sin(w))
        v['hips_pos'] = v['hips_pos'] + V(.35 * math.sin(w), .1 * math.sin(b), 0)
        # 手をあぶる: 指先を火へ出し、ときどき揉む
        k = max(0, math.sin(TAU * t / n)) ** 2
        r = math.sin(TAU * 20 * t / n) * k
        v['arm_r'] = v['arm_r'] + V(14 * k + 2 * r, 0, -9 * k)
        v['arm_l'] = v['arm_l'] + V(12 * k - 2 * r, 0, 9 * k)
        v['forearm_r'] = v['forearm_r'] + V(-14 * k + 4 * r, 0, 0)
        v['forearm_l'] = v['forearm_l'] + V(-12 * k - 4 * r, 0, 0)
    return _naka('teki_suwaru', SHAGAMI, n, f)


def togu():
    n = 156  # 26 tick に一度、刃を押し出して引く

    def f(t, v):
        u = (t % 26) / 26
        s = math.sin(math.pi * min(1, u / .42)) ** 2 if u < .84 else 0
        push = -math.cos(TAU * min(1, u / .84)) * .5 + .5
        v['arm_r'] = v['arm_r'] + V(18 * push, 0, 0)
        v['forearm_r'] = v['forearm_r'] + V(-34 * push, 0, 0)
        v['torso'] = v['torso'] + V(-5 * push, 0, 0)
        v['chest'] = v['chest'] + V(-3 * push + 2.2 * math.sin(TAU * 3 * t / n), -4 * push, 0)
        v['hips_pos'] = v['hips_pos'] + V(.4 * math.sin(TAU * 2 * t / n), 0, 0)
        # 六度目に刃をかざして見る
        k = math.sin(math.pi * max(0, (t - 130) / 26)) ** 2 if t > 130 else 0
        v['look'] = v['look'] + V(14 * k, -8 * k, 6 * k)
        v['forearm_r'] = v['forearm_r'] + V(40 * k, 0, 0)
    return _naka('teki_togu', dict(AGURA, arm_r=(46, 0, -6), forearm_r=(66, 0, 0), hand_r=(-40, 0, 30), arm_l=(44, 0, 16), forearm_l=(62, 0, 0), look=(-20, 0, 0)), n, f)


def miharu():
    n = 260

    def f(t, v):
        b, w = TAU * 4 * t / n, TAU * t / n
        x = math.sin(w)
        v['hips_pos'] = v['hips_pos'] + V(1.1 * x + .25 * math.sin(3 * w + 1), -.2 * (1 - abs(x)), .2 * math.sin(b))
        v['hips'] = v['hips'] + V(0, 3 * x, -2.2 * x)
        v['torso'] = v['torso'] + V(0, 0, 2.0 * x)
        v['chest'] = v['chest'] + V(1.8 * math.sin(b), -3 * x, 1.2 * x)
    c = _naka('teki_miharu', UDEGUMI, n, f)
    # 腕組み: 右の前腕が外、左が内
    c.ik('r', [(0, -3.6, .4, -1.2), (130, -3.6, .8, -1.2, 'inout_sine'), (260, -3.6, .4, -1.2, 'inout_sine')])
    c.ik('l', [(0, 3.4, -.8, .6), (130, 3.4, -.4, .6, 'inout_sine'), (260, 3.4, -.8, .6, 'inout_sine')])
    return c


def neru():
    n = 180

    def f(t, v):
        b = TAU * 2 * t / n
        v['chest'] = v['chest'] + V(3 * math.sin(b), 0, 1.5 * math.sin(b * 1.5 + 1))
        v['torso'] = v['torso'] + V(0, 0, 1.6 * math.sin(TAU * t / n))
        # 舟をこぐ
        k = max(0, math.sin(TAU * t / n - 1.2)) ** 6
        v['look'] = v['look'] + V(-10 * k + 2 * math.sin(b), 0, 4 * math.sin(TAU * t / n))
    return _naka('teki_neru', dict(AGURA, torso=(-14, 0, 4), chest=(-16, 0, 3), look=(-46, 0, 10), arm_r=(24, 0, -4), forearm_r=(70, 0, 0), arm_l=(24, 0, 4), forearm_l=(74, 0, 0)), n, f)


def kizuku():
    """見つけた: 肩が跳ね、重心が落ち、構えへ流れる"""
    c = Clip('player/teki_kizuku', 15, fade=(1, 5))
    c.key(0, STAND)
    c.key(2.5, STAND, ease='out_cubic', hips_pos=(0, .5, .8), torso=(7, 0, 0), chest=(8, 0, 0), head=(-6, 0, 0), arm_r=(-10, 0, 26), forearm_r=(40, 0, 0), arm_l=(-8, 0, -26), forearm_l=(38, 0, 0))
    c.key(7.5, KAMAE, ease='inout_sine', hips_pos=(0, -3.6, .2), torso=(-13, -5, 0))
    c.key(15, KAMAE)
    return c


def ayashimu():
    """怪しむ: 首を伸ばして片耳を向ける"""
    c = Clip('player/teki_ayashimu', 30, mask='upper', fade=(4, 6))
    c.key(0, dict(torso=(0, 0, 0), chest=(0, 0, 0), arm_r=(0, 0, 4), forearm_r=(8, 0, 0), arm_l=(0, 0, -4), forearm_l=(8, 0, 0)))
    c.key(6, ease='out_cubic', torso=(-7, 5, 0), chest=(-6, 7, 3), arm_r=(16, 0, 9), forearm_r=(48, 0, 0), arm_l=(-6, 0, -9), forearm_l=(16, 0, 0))
    c.key(24, ease='inout_sine', torso=(-8, 3, 0), chest=(-7, 5, 4), arm_r=(20, 0, 9), forearm_r=(56, 0, 0), arm_l=(-6, 0, -9), forearm_l=(16, 0, 0))
    c.key(30, torso=(0, 0, 0), chest=(0, 0, 0), arm_r=(0, 0, 4), forearm_r=(8, 0, 0), arm_l=(0, 0, -4), forearm_l=(8, 0, 0))
    return c


def hirumu():
    """仲間の最期に気圧される"""
    c = Clip('player/teki_hirumu', 16, fade=(2, 5))
    c.key(0, KAMAE)
    c.key(4, KAMAE, ease='out_cubic', hips_pos=(0, -2.2, 1.6), torso=(6, 0, 0), chest=(7, 6, 0), look=(4, 0, 0), arm_l=(74, 0, -4), forearm_l=(104, 0, 0), arm_r=(34, 0, 22), forearm_r=(86, 0, 0))
    c.key(9, KAMAE, ease='inout_sine', hips_pos=(0, -2.6, 1.2), torso=(2, 0, 0))
    c.key(16, KAMAE)
    return c


def yubibue():
    """指笛: 左手を口へ、胸に息をためて反り、吹きながら前へ"""
    c = Clip('player/teki_yubibue', 24, mask='upper', fade=(3, 5))
    lo = dict(torso=(0, 0, 0), chest=(0, 0, 0), arm_l=(20, 0, -8), forearm_l=(40, 0, 0), arm_r=(0, 0, 8), forearm_r=(20, 0, 0))
    c.key(0, lo)
    c.key(6, ease='out_cubic', torso=(7, 0, 0), chest=(10, 0, 0), arm_l=(96, 0, 30), forearm_l=(118, 0, 0), arm_r=(-14, 0, 14), forearm_r=(26, 0, 0))
    c.key(9.5, ease='in_cubic', torso=(-8, 0, 0), chest=(-10, 0, 0), arm_l=(98, 0, 30), forearm_l=(118, 0, 0), arm_r=(-22, 0, 18), forearm_r=(30, 0, 0))
    c.key(18, ease='inout_sine', torso=(-6, 0, 0), chest=(-8, 0, 0), arm_l=(97, 0, 30), forearm_l=(118, 0, 0), arm_r=(-20, 0, 17), forearm_r=(30, 0, 0))
    c.key(24, lo)
    return c


def shizumu():
    """影へ沈む: 膝を折り、片手をついて、墨の中へ落ちていく"""
    c = Clip('player/teki_shizumu', 12, fade=(1, 1))
    c.key(0, KAMAE_TANTOU)
    c.key(3, ease='out_cubic', hips=(-18, 10, 0), hips_pos=(0, -7.5, 1), torso=(-26, 0, 0), chest=(-18, 0, 0), look=(4, 0, 0), arm_r=(-34, 0, 24), forearm_r=(40, 0, 0), arm_l=(66, 0, -6), forearm_l=(14, 0, 0))
    c.key(8, ease='in_cubic', hips=(-24, 10, 0), hips_pos=(0, -21, 1), torso=(-32, 0, 0), chest=(-20, 0, 0), look=(8, 0, 0), arm_r=(-60, 0, 30), forearm_r=(30, 0, 0), arm_l=(120, 0, -10), forearm_l=(20, 0, 0),
          foot_r=(2.6, -13, -4.8, 0, 8), foot_l=(-3.2, -13, 4.8, 0, 42))
    c.key(12, ease='linear', hips_pos=(0, -34, 1), foot_r=(2.6, -26, -4.8, 0, 8), foot_l=(-3.2, -26, 4.8, 0, 42))
    return c


def nawa():
    """黒縄: 右手を頭上で三度回し、踏み込んで投げ、両手で手繰る"""
    c = Clip('player/teki_nawa', 38, fade=(3, 6))
    c.key(0, KAMAE)
    c.key(4, KAMAE, ease='out_cubic', hips=(0, 14, 0), hips_pos=(0, -2.2, 1.0), torso=(4, 6, 0), chest=(6, 10, 0), arm_r=(150, 0, 30), forearm_r=(34, 0, 0), arm_l=(58, 0, -20), forearm_l=(40, 0, 0))
    c.key(16, KAMAE, ease='inout_sine', hips=(0, 24, 0), hips_pos=(0, -2.8, 1.6), torso=(7, 8, 0), chest=(9, 16, 0), arm_r=(146, 0, 34), forearm_r=(48, 0, 0), arm_l=(70, 0, -14), forearm_l=(26, 0, 0))
    c.key(20, KAMAE, ease='in_cubic', hips=(-10, -34, 0), hips_pos=(0, -4.4, -2.6), torso=(-14, -10, 0), chest=(-12, -22, 0), arm_r=(94, 0, 6), forearm_r=(8, 0, 0), arm_l=(-10, 0, -24), forearm_l=(50, 0, 0), foot_l=(-2.4, 0, -6.6, 0, 8))
    c.key(23, KAMAE, ease='out_cubic', hips=(-8, -30, 0), hips_pos=(0, -4.6, -2.0), torso=(-12, -8, 0), chest=(-10, -18, 0), arm_r=(88, 0, 2), forearm_r=(14, 0, 0), arm_l=(72, 0, 20), forearm_l=(30, 0, 0), foot_l=(-2.4, 0, -6.6, 0, 8))
    c.key(29, KAMAE, ease='out_cubic', hips=(2, 10, 0), hips_pos=(0, -4.2, 2.2), torso=(8, 6, 0), chest=(8, 14, 0), arm_r=(38, 0, 14), forearm_r=(112, 0, 0), arm_l=(74, 0, 14), forearm_l=(60, 0, 0), foot_l=(-2.4, 0, -6.6, 0, 8))
    c.key(38, KAMAE)

    def f(t, v):
        if t < 18:
            a, k = t * (.5 + .35 * t / 20), min(1, t / 4)
            v['arm_r'] = v['arm_r'] + V(12 * k * math.cos(a), 0, 14 * k * math.sin(a))
            v['chest'] = v['chest'] + V(3 * k * math.cos(a), 0, 4 * k * math.sin(a))
            v['hips_pos'] = v['hips_pos'] + V(.6 * k * math.sin(a), 0, .4 * k * math.cos(a))
    c.add(f)
    return c


def sunakake():
    """砂かけ: 身を沈めて左手で地をすくい、下から払い上げる"""
    c = Clip('player/teki_sunakake', 20, fade=(2, 5))
    c.key(0, KAMAE)
    c.key(6, KAMAE, ease='out_cubic', hips=(-20, 24, 0), hips_pos=(0, -6.6, .6), torso=(-30, 14, 0), chest=(-22, 16, 0), look=(10, 0, 0), arm_l=(34, 0, -22), forearm_l=(4, 0, 0), arm_r=(20, 0, 26), forearm_r=(80, 0, 0))
    c.key(9, KAMAE, ease='inout_sine', hips=(-20, 30, 0), hips_pos=(0, -6.9, .9), torso=(-31, 16, 0), chest=(-22, 20, 0), look=(12, 0, 0), arm_l=(14, 0, -26), forearm_l=(4, 0, 0), arm_r=(20, 0, 26), forearm_r=(80, 0, 0))
    c.key(12, KAMAE, ease='in_cubic', hips=(2, -24, 0), hips_pos=(0, -2.4, -1.2), torso=(4, -12, 0), chest=(8, -18, 0), look=(2, 0, 0), arm_l=(132, 0, 6), forearm_l=(12, 0, 0), arm_r=(0, 0, 26), forearm_r=(60, 0, 0))
    c.key(15, KAMAE, ease='out_cubic', hips=(2, -28, 0), hips_pos=(0, -2.2, -1.2), torso=(5, -14, 0), chest=(9, -20, 0), arm_l=(148, 0, 12), forearm_l=(26, 0, 0), arm_r=(2, 0, 24), forearm_r=(66, 0, 0))
    c.key(20, KAMAE)
    return c


def oomawashi():
    """大車: 得物の重さに体を預け、三回り。止まると目が回って膝に手をつく"""
    c = Clip('player/teki_oomawashi', 78, fade=(3, 7))
    hold = dict(arm_r=(74, 0, 8), forearm_r=(14, 0, 0), hand_r=(-70, 0, 0), arm_l=(78, 0, 34), forearm_l=(26, 0, 0))
    foot = dict(foot_r=(4.6, 0, 1.6, 0, 40), foot_l=(-4.4, 0, -1.6, 0, 16))
    c.key(0, KAMAE_OOMONO)
    c.key(9, KAMAE_OOMONO, foot, ease='out_cubic', hips=(-4, 40, 0), hips_pos=(.6, -4.4, 1.0), torso=(-8, 22, 0), chest=(-4, 26, 0), look=(0, 0, 0), arm_r=(50, 0, 36), forearm_r=(40, 0, 0), hand_r=(-40, 0, 0), arm_l=(74, 0, 44), forearm_l=(40, 0, 0))
    c.key(15, KAMAE_OOMONO, foot, ease='inout_sine', hips=(-4, 50, 0), hips_pos=(.8, -4.9, 1.2), torso=(-9, 26, 0), chest=(-4, 30, 0), look=(0, 0, 0), arm_r=(46, 0, 40), forearm_r=(44, 0, 0), hand_r=(-40, 0, 0), arm_l=(74, 0, 46), forearm_l=(42, 0, 0))
    c.key(20, KAMAE_OOMONO, foot, hold, ease='in_cubic', hips=(-6, 0, 0), hips_pos=(0, -4.4, 0), torso=(4, -14, 0), chest=(5, -18, 0), look=(0, 20, 0))
    c.key(47, KAMAE_OOMONO, foot, hold, ease='linear', hips=(-6, 0, 0), hips_pos=(0, -4.2, 0), torso=(5, -14, 0), chest=(6, -18, 0), look=(0, 20, 0))
    c.key(53, KAMAE_OOMONO, foot, ease='out_cubic', hips=(-18, 8, 4), hips_pos=(1.4, -5.4, -1.0), torso=(-26, 6, 4), chest=(-18, 4, 4), look=(-16, 0, 8), arm_r=(56, 0, 14), forearm_r=(26, 0, 0), hand_r=(-90, 0, 0), arm_l=(52, 0, -4), forearm_l=(24, 0, 0))
    c.key(64, KAMAE_OOMONO, foot, ease='inout_sine', hips=(-16, -4, -3), hips_pos=(-1.0, -5.8, -.6), torso=(-28, -4, -4), chest=(-18, -2, -3), look=(-22, 0, -8), arm_r=(56, 0, 14), forearm_r=(26, 0, 0), hand_r=(-90, 0, 0), arm_l=(54, 0, -4), forearm_l=(24, 0, 0))
    c.key(78, KAMAE_OOMONO)
    # 左へ三回り。足は体と一緒に、つま先で刻みながら回る
    total = -1080

    def f(t, v):
        u = min(1, max(0, (t - 14.5) / 37.5))
        # 出だしと止まりはなめらかに: 速さが台形になるように進める
        p, q = .22, .30
        a = total * (u * u / (2 * p) if u < p else u - p / 2 if u < 1 - q else 1 - p / 2 - q / 2 - (1 - u) ** 2 / (2 * q)) / (1 - p / 2 - q / 2)
        if u <= 0 or u >= 1:
            return
        v['hips'] = v['hips'] + V(0, a, 0)
        r = math.radians(a)
        cs, sn = math.cos(r), math.sin(r)
        for k in ('foot_r', 'foot_l'):
            x, y, z, p, w = v[k]
            v[k] = V(x * cs + z * sn, y + .6 * abs(math.sin(r * 2 + (0 if k == 'foot_r' else 1.5))), -x * sn + z * cs, p, w + a)
        v['look'] = v['look'] + V(0, a, 0)
    c.add(f)
    return c


def toki():
    """鬨の声: 得物を天へ突き上げ、胸をいっぱいに開いて吠える"""
    c = Clip('player/teki_toki', 32, fade=(3, 6))
    c.key(0, KAMAE_OOMONO)
    c.key(6, KAMAE_OOMONO, ease='out_cubic', hips=(-16, 0, 0), hips_pos=(0, -5.8, .6), torso=(-24, 0, 0), chest=(-22, 0, 0), look=(-24, 0, 0), arm_r=(40, 0, 20), forearm_r=(100, 0, 0), arm_l=(40, 0, -20), forearm_l=(100, 0, 0))
    c.key(10, KAMAE_OOMONO, ease='in_cubic', hips=(4, 0, 0), hips_pos=(0, -1.8, .2), torso=(12, 0, 0), chest=(18, 0, 0), look=(26, 0, 0), arm_r=(166, 0, 14), forearm_r=(10, 0, 0), hand_r=(-20, 0, 0), arm_l=(-14, 0, -52), forearm_l=(52, 0, 0))
    c.key(24, KAMAE_OOMONO, ease='inout_sine', hips=(5, 0, 0), hips_pos=(0, -1.5, .2), torso=(13, 0, 0), chest=(20, 0, 0), look=(30, 0, 0), arm_r=(170, 0, 12), forearm_r=(8, 0, 0), hand_r=(-20, 0, 0), arm_l=(-18, 0, -58), forearm_l=(48, 0, 0))
    c.key(32, KAMAE_OOMONO)
    c.tremble(1.1, 10, 24)
    return c


def _yama(t, a, b, r=8):
    """a から b の間だけ 1。両端は r tick でなだらかに"""
    k = min(1, max(0, (t - a) / r)) - min(1, max(0, (t - b) / r))
    return k * k * (3 - 2 * k)


def yaku():
    """片膝で串を火にかざす。ときどき串を返し、二度ほど口元へ運んで息を吹く"""
    n = 280

    def f(t, v):
        b = TAU * 5 * t / n
        v['chest'] = v['chest'] + V(1.6 * math.sin(b), 1.5 * math.sin(TAU * t / n), 0)
        v['torso'] = v['torso'] + V(0, 0, 2.0 * math.sin(TAU * 3 * t / n))
        # 串を返す
        for a in (52, 104, 236):
            k = math.sin(math.pi * min(1, max(0, (t - a) / 12)))
            v['hand_r'] = v['hand_r'] + V(0, 0, 46 * k)
            v['forearm_r'] = v['forearm_r'] + V(7 * k, 0, 0)
        # 口元へ引いて吹く
        k = _yama(t, 146, 204, 12)
        blow = max(0, math.sin(TAU * (t - 160) / 22)) * _yama(t, 160, 200, 4)
        v['arm_r'] = v['arm_r'] + V(-2 * k, 0, -16 * k)
        v['forearm_r'] = v['forearm_r'] + V(82 * k, 0, 0)
        v['look'] = v['look'] + V(6 * k - 7 * blow, 8 * k, 0)
        v['chest'] = v['chest'] + V(5 * k - 6 * blow, 0, 0)
        # 左手で火の粉を払う
        w = _yama(t, 14, 40, 7)
        v['arm_l'] = v['arm_l'] + V(26 * w, 0, 10 * w * math.sin(TAU * t / 9))
    return _naka('teki_yaku', dict(HIZA, look=(-14, 0, 0), arm_r=(58, 0, -4), forearm_r=(20, 0, 0), hand_r=(-14, 0, 0), arm_l=(48, 0, -10), forearm_l=(48, 0, 0)), n, f)


def ikou():
    """あぐらで後ろ手をつき、空いた手で身振りをまじえて話す"""
    n = 300

    def f(t, v):
        b = TAU * 4 * t / n
        v['chest'] = v['chest'] + V(1.8 * math.sin(b), 3 * math.sin(TAU * t / n), 0)
        v['torso'] = v['torso'] + V(0, 0, 1.5 * math.sin(TAU * 2 * t / n + 1))
        # 話す: 手の甲を返しながら、二つ三つ押し出す
        k = _yama(t, 40, 118, 10)
        v['arm_r'] = v['arm_r'] + V((14 + 8 * math.sin(TAU * t / 26)) * k, 0, 22 * k)
        v['forearm_r'] = v['forearm_r'] + V((10 - 20 * math.sin(TAU * t / 26 - .6)) * k, 0, 0)
        v['look'] = v['look'] + V(3 * k * math.sin(TAU * t / 26), 0, 3 * k)
        # 笑う: 肩がゆれ、顎が上がる
        w = _yama(t, 190, 236, 8)
        v['look'] = v['look'] + V(15 * w, 0, -5 * w)
        v['chest'] = v['chest'] + V((6 + 3.4 * math.sin(TAU * t / 6)) * w, 0, 0)
        v['arm_r'] = v['arm_r'] + V(8 * w, 0, -6 * w)
    return _naka('teki_ikou', dict(AGURA, torso=(12, 4, 0), chest=(4, 4, 0), look=(-14, -4, 0), arm_l=(-42, 0, -18), forearm_l=(8, 0, 0), hand_l=(-50, 0, 0), arm_r=(36, 0, 8), forearm_r=(40, 0, 0)), n, f)


def kikimimi():
    """座ったまま、手を止めて耳を澄ます。背が伸び、右手が腰の柄を探る"""
    n = 120

    def f(t, v):
        b = TAU * 2 * t / n
        v['chest'] = v['chest'] + V(1.8 * math.sin(b), 1.5 * math.sin(TAU * t / n), 0)
        v['torso'] = v['torso'] + V(0, 0, 1.4 * math.sin(TAU * t / n + 1))
        v['look'] = v['look'] + V(0, 3 * math.sin(TAU * t / n), 3 * math.sin(TAU * t / n + .6))
    return _naka('teki_kikimimi', dict(AGURA, torso=(4, 0, 0), chest=(5, 0, 2), look=(3, 0, 9), arm_r=(26, 0, -18), forearm_r=(66, 0, 0), arm_l=(20, 0, 2), forearm_l=(74, 0, 0)), n, f, fade=(5, 6))


def akubi():
    """見張りのあくび: 右手を口へ、左の拳を天へ伸ばし、背を反らして、肩が落ちる"""
    c = Clip('player/teki_akubi', 56, mask='upper', fade=(6, 9))
    lo = dict(torso=(0, 0, 0), chest=(0, 0, 0), look=(0, 0, 0), arm_r=(30, 0, 10), forearm_r=(60, 0, 0), arm_l=(20, 0, -10), forearm_l=(50, 0, 0))
    c.key(0, lo)
    c.key(12, ease='inout_sine', torso=(4, 0, 2), chest=(6, 0, 2), look=(14, 0, 4), arm_r=(86, 0, -24), forearm_r=(116, 0, 0), arm_l=(96, 0, -34), forearm_l=(80, 0, 0))
    c.key(24, ease='inout_sine', torso=(9, 0, 4), chest=(13, 0, 4), look=(24, 0, 8), arm_r=(94, 0, -26), forearm_r=(118, 0, 0), arm_l=(164, 0, -20), forearm_l=(26, 0, 0))
    c.key(34, ease='inout_sine', torso=(10, 0, 5), chest=(14, 0, 5), look=(25, 0, 9), arm_r=(93, 0, -26), forearm_r=(118, 0, 0), arm_l=(170, 0, -16), forearm_l=(14, 0, 0))
    c.key(45, ease='inout_sine', torso=(-6, 0, 0), chest=(-8, 0, 0), look=(-14, 0, -3), arm_r=(24, 0, 8), forearm_r=(40, 0, 0), arm_l=(20, 0, -14), forearm_l=(24, 0, 0))
    c.key(56, lo)
    c.tremble(.7, 24, 36)
    return c


def kazasu():
    """手をかざして遠くを見る"""
    c = Clip('player/teki_kazasu', 64, mask='upper', fade=(6, 8))
    lo = dict(torso=(0, 0, 0), chest=(0, 0, 0), look=(0, 0, 0), arm_r=(20, 0, 10), forearm_r=(50, 0, 0), arm_l=(10, 0, -10), forearm_l=(40, 0, 0))
    up = dict(torso=(-7, 0, 0), chest=(-6, 6, 0), look=(5, 0, 0), arm_r=(118, 0, 6), forearm_r=(112, 0, 0), hand_r=(0, 0, 0), arm_l=(-8, 0, -30), forearm_l=(66, 0, 0))
    c.key(0, lo)
    c.key(11, ease='out_cubic', **up)
    c.key(30, ease='inout_sine', **dict(up, torso=(-9, 8, 0), chest=(-7, 12, 2), look=(5, 10, 0)))
    c.key(50, ease='inout_sine', **dict(up, torso=(-8, -8, 0), chest=(-6, -8, -2), look=(5, -10, 0)))
    c.key(64, lo)
    return c


def clips():
    cs = [yaku(), ikou(), kikimimi(), akubi(), kazasu(), suwaru(), togu(), miharu(), neru(), kizuku(), ayashimu(), hirumu(), yubibue(), shizumu(), nawa(), sunakake(), oomawashi(), toki()]
    return {c.path if hasattr(c, 'path') else str(i): c for i, c in enumerate(cs)}
