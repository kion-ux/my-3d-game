"""刀と武器10種の固有の動き（docs/WORLD.md §5）。組み込みの型（sword_ tanto_ oomono_ yari_）に無い手だけをここに置く。
前半は決め手（右クリックの長押し）と締め、後半は新しい型: 鎖鎌 kusari_ / 手甲鉤 kagi_ / 鉄扇 ougi_。
刃物は nk/ken.py、手甲鉤は素手と同じ clips_gou.swing で書く。鎖と分銅は絵の側（client.item.buki.Kusari）が、拳の動きに合わせて飛ばす。"""
import math

import numpy as np

from ..ken import A, AIRLEG, B, FEET, Ken, S, cut, lift, pose_loop, st
from . import clips_gou as gou
from .clips_ken import AIR, AIR2, _run
from .clips_oomono import G as OO
from .clips_tanto import G as TA, GUARD, LOW_L
from .clips_yari import G as YA, ONE, wheel

SLIDE = dict(foot_r=(3.2, 0, -9.6, 0, 8), foot_l=(-3.6, 0, 6.4, -46, 30))
LOW = dict(foot_r=(4.4, 0, 6.2, -10, 40), foot_l=(-3.4, 0, -6.4, 0, 8))


def _g(G):
    """置き場の辞書を選んで cut を呼ぶ"""
    q = lambda v: G[v] if isinstance(v, str) and v in G else v

    def g(name, h, L, W, H, F, *a, E, **k):
        for f in ('after', 'mid'):
            if f in k:
                k[f] = [(t, q(s), *r) for t, s, *r in k[f]]
        return cut(name, h, L, (q(W[0]), W[1]), (q(H[0]), H[1]), (q(F[0]), F[1]), (q(E[0]), E[1]), *a, **k)
    return g


ken, tan, oo, yari = _g(S), _g(TA), _g(OO), _g(YA)
KS = (((3.0, 14.8, -8.6), (-.10, .50, -.86), (4.4, -7.8, -13.6), (-.14, .56, -.82), (12, -18, -4)), B(24, -12, 0, 3.4, .4))   # 刀の構え


# ================================================================ 忍者刀「影抜き」: 身を伏せ、影のように抜ける
def ninja_4():
    """締め: 沈み込んで一回り、低い所から斬り上げて抜ける"""
    return ken('ninja_4', 6, 28, ('RD', B(-84, -36, -4, 8.6, .8)), ('C', B(18, -22, 4, 6.4, 4.4)), ('LU', B(84, 6, 12, 2.0, 5.0)), ('L2', 'R3'), E=KS, run=2.6, follow=1.8, hold=6, sink=3, push=-3, cam=(1.2, 4.0, -3.6), osc=.7,
               turns=dict(spin=[(0, -8), (1.8, 0), (6.0, 352, 'inout_sine'), (7.8, 360, 'out_quad')]), ev=[[2.4, 'fx:core/step_dust@root'], [6, 'fx:core/step_dust@root']])


HIDE = ((8.0, 12.4, 4.6), (.24, -.30, .92), (10.6, -8.2, -8.6), (.84, -.16, .42), (17, -19, 0))


def ninja_tame_hold():
    return pose_loop('ninja_tame_hold', 16, (HIDE, B(-56, -46, -4, 9.6, .8)), feet=LOW, off=0, free=GUARD, look=(-2, 0, 0), fade=(4, 2), sway=.35, eye_l=LOW_L)


def ninja_tame():
    """影抜き: 地を這って駆け抜け、行き過ぎてから刃を払う"""
    c = ken('ninja_tame', 5, 34, (HIDE, B(-66, -50, -4, 10.2, 1.6)), ('CD', B(18, -44, 6, 9.6, 7.4)), ('LD', B(86, -40, 14, 9.4, 8.0)), (LOW, SLIDE), E=KS, s0=HIDE, run=1.6, follow=1.6, hold=5, cam=(-.6, 3.6, -5.0), sink=7, push=-5, osc=.4, fade=(1, 5), off=[(0, 0), (22, 0), (29, 1)], free=GUARD,
            after=[(15.0, 'LD', B(80, -34, 12, 8.4, 7.4), 'inout_sine'), (17.4, 'R', B(-40, -16, -8, 5.6, 6.8), 'inout_sine')],
            ev=[[1.0, 'fx:core/step_dust@root'], [3.4, 'fx:core/step_dust@root'], [6, 'fx:core/land_dust@root'], [16, 'sound:taijutsu.whoosh_blade']])
    return c


# ================================================================ 小太刀「受け流し」: 刃の背で流し、体を入れ替えて斬る
UKE = ((2.6, 22.6, -10.6), (-.86, .18, -.48), (2.6, -.6, -13.8), (-.92, .22, -.30), (13, -12, -3))


def kodachi_tame_hold():
    return pose_loop('kodachi_tame_hold', 24, (UKE, B(-14, 4, -4, 4.8, -.6)), feet='R2', off=0, free=dict(aim_l=(.10, .10, -.99), forearm_l=(96, 0, 0), elbow_l=(30,)), look=(-1, 0, 0), grip=0, fade=(2, 2), sway=.4,
                     eye_l=[(0, (-4.8, -4.4, -11.5), (-10, -13, -3), 70), (24, (-4.8, -4.4, -11.5), (-10, -13, -3), 70)])


def kodachi_tame():
    """流した力で体を一つ回し、首から胴へ二つ"""
    return tan('kodachi_tame', 5, 30, ('LU', B(70, 6, 8, 4.0, -.6)), ('CB', B(4, -22, 0, 6.0, 4.4)), ('RO', B(-54, -12, -12, 5.6, 5.0)), ('R2', 'R3'), E=(TA['K'], B(14, -24, 0, 4.4, .6)), s0=UKE, grip=0, off=[(0, 0)], free=GUARD, eye_l=LOW_L, run=1.8, follow=1.4, hold=4, fade=(1, 5), cam=(1.0, -3.2, 3.0), push=-3, osc=.6,
               turns=dict(spin=[(0, 0), (1.0, 0), (5.0, -352, 'inout_sine'), (6.4, -360, 'out_quad')]), after=[(8.4, 'CL', B(20, -30, 4, 7.0, 5.8), 'in_quad'), (10.0, 'LL', B(78, -36, 12, 7.8, 6.2), 'out_cubic')],
               ev=[[1.4, 'fx:core/step_dust@root'], [7.4, 'sound:taijutsu.whoosh_blade'], [5, 'fx:core/step_dust@root']])


# ================================================================ 大太刀「三日月」: 背まで引いた長刀で、前の半円を一息に薙ぐ
FAR = ((8.4, 16.6, 5.0), (.10, .12, .99), (11.2, -4.6, -9.6), (.66, .22, .72), (18, -16, -1))


FAR_B = B(-98, -24, -12, 9.8, -1.2)
FAR_F = dict(foot_r=(5.6, 0, 6.0, 0, 54), foot_l=(-4.8, 0, -7.4, 0, 10))


def oodachi_tame_hold():
    return pose_loop('oodachi_tame_hold', 26, (FAR, FAR_B), feet=FAR_F, look=(-2, 0, 0), fade=(6, 2), sway=.6)


def oodachi_tame():
    """刃先は腰の高さの平らな輪を一筆で走る。振り抜いた刃に引かれ、後ろの足がずるりと追う"""
    r1 = ((10.6, 14.8, -.6), (.93, .04, .36), (11.4, -6.0, -11.6), (.97, .14, .16), (18, -17, -2))
    r2 = ((8.4, 15.4, -7.8), (.76, .02, -.65), (8.6, -5.8, -14.6), (.74, .12, -.66), (16, -17, -3))
    far = dict(foot_r=(5.0, 0, -11.0, 0, 20), foot_l=(-5.4, 0, 6.6, -44, 44))
    return oo('oodachi_tame', 7, 48, (FAR, B(-110, -28, -14, 11.2, -1.4)), ('C', B(12, -26, 4, 9.8, 6.4)), ('L', B(118, -26, 20, 9.6, 8.4)), None, E=(OO['K'], B(-20, -14, 6, 4.4, 0)), s0=FAR, body0=FAR_B, mid=[(5.0, r1, B(-62, -26, -8, 10.8, 1.0)), (6.05, r2, B(-22, -26, -2, 10.2, 4.0))], run=3.0, follow=2.8, hold=12, over=.05,
              cam=(-1.2, 6.0, -5.6), sink=5, push=-4, osc=.5, fade=(1, 5),
              legs=[(0, dict(**FAR_F, knee_r=(14,), knee_l=(14,), footw_r=(1,), footw_l=(1,))), (3.6, dict(FAR_F)), (6.6, far, 'inout_sine'), (9.6, far), (16, dict(foot_l=(-7.0, 0, 1.6, -30, 40), foot_r=(5.0, 0, -11.0, 0, 20)), 'out_quad'), (30, dict(foot_l=(-7.0, 0, 1.6, -30, 40), foot_r=(5.0, 0, -11.0, 0, 20))), (47.5, FEET['R'], 'inout_sine')],
              ev=[[6.6, 'fx:core/land_dust@root'], [10, 'fx:core/step_dust@root'], [28, 'sound:sword.drag']])


# ================================================================ 薙刀「円月」: 柄の端を持ち、大きな輪を二つ描く
def nagi_4():
    """締め: 頭の上で返し、肩から腰へ大きく斬り落とす"""
    return yari('nagi_4', 8, 32, ('UP', B(-46, 18, -8, 1.4, .6)), ('CD', B(22, -36, 6, 7.4, 6.2)), ('LL', B(82, -44, 14, 8.6, 7.0)), ('R2', 'R3'), E=(YA['K'], B(26, -14, 0, 3.6, .4)), grip=7, run=2.6, follow=2.0, hold=8, sink=5, push=-3.6, cam=(-4.6, 3.4, -3.2), osc=.6, ev=[[2, 'sound:sword.twirl'], [8, 'fx:core/land_dust@root']])


def nagi_tame_hold():
    return pose_loop('nagi_tame_hold', 24, (YA['RL'], B(-82, -28, -8, 8.0, .4)), feet='WL', grip=7, look=(-2, 0, 0), fade=(5, 2), sway=.5)


def nagi_tame():
    """円月: 低く一周、起き上がりながらもう一周"""
    side = ((8.8, 12.4, .6), (.82, .0, .57), YA['RL'][2], YA['RL'][3], YA['RL'][4])        # 回り出す前に刃を膝の高さで水平に起こす（下げたままだと地に潜る）
    low = ((2.4, 12.2, -11.2), (-.06, -.05, -.99), (2.8, -8.6, -15.2), (-.08, -.12, -.99), (12, -20, -4))
    return yari('nagi_tame', 7, 50, (side, B(-88, -32, -8, 9.4, .4)), (low, B(16, -34, 4, 9.4, 3.0)), (low, B(16, -34, 4, 9.0, 3.0)), ('WL', 'WR'), E=(YA['K'], B(26, -14, 0, 3.6, .4)), s0=YA['RL'], grip=7, run=3.2, follow=2.2, over=0, hold=9, push=-1.6, sink=4, cam=(-1.0, 4.2, -4.4), osc=.5, fade=(1, 5), off=[(0, 1), (3, 0), (22, 0), (30, 1)],
                turns=dict(spin=[(0, -6), (2.6, 0), (7, 356, 'inout_sine'), (13, 712, 'linear'), (15.6, 720, 'out_quad')]), after=[(10, 'C', B(16, -20, 4, 5.6, 3.2), 'inout_sine'), (13, 'C', B(16, -16, 4, 5.0, 3.4), 'linear'), (15.4, 'L', B(92, -18, 12, 6.0, 3.6), 'out_cubic')],
                ev=[[3, 'fx:core/step_dust@root'], [7, 'fx:core/step_dust@root'], [10.4, 'sound:sword.swing_heavy'], [13, 'fx:core/land_dust@root']])


# ================================================================ 六尺棒「風車受け」: 回して弾き、回した勢いのまま突く
def bou_2():
    """石突きで下から、返して先で横から"""
    w = ((6.6, 15.0, 1.0), (.20, .72, .66), (9.8, -5.6, -10.6), (.34, .70, .62), (17, -17, -2))
    hit = ((4.2, 18.0, -9.0), (.10, .74, .66), (6.0, -3.6, -15.2), (.16, .80, .56), (15, -16, -5))
    return yari('bou_2', 5, 24, (w, B(-44, -8, -4, 4.6, .8)), (hit, B(28, -14, 4, 4.6, 3.0)), (hit, B(34, -14, 4, 4.6, 3.4)), ('L2', 'R2'), E=(YA['K'], B(26, -14, 0, 3.6, .4)), grip=7, prev=None, run=1.8, follow=1.3, over=.04, cam=(1.4, 1.8, -1.2), settle=5,
                after=[(7.4, 'R', B(-54, -8, -8, 5.0, 3.6), 'inout_sine'), (9, 'C', B(18, -20, 4, 5.8, 4.4), 'in_quad'), (10.6, 'L', B(84, -20, 10, 6.0, 4.8), 'out_cubic')], ev=[[7.8, 'sound:taijutsu.whoosh_heavy']])


def bou_4():
    """締め: 頭上で一度回し、反って真っ向から打ち据える"""
    w = wheel((4.4, 27.0, -2.4), (8.4, 6.0, -12), (18, -6, -3), 4, 2, 90, 1)
    return yari('bou_4', 9, 36, ('UP', B(-10, 28, 0, .2, 1.0)), ('CD', B(8, -40, 0, 8.0, 7.0)), ('DN', B(10, -52, 0, 9.0, 7.6)), ('L2', 'R3'), E=(YA['K'], B(26, -14, 0, 3.6, .4)), grip=7, run=2.0, follow=1.2, over=.02, hold=9, sink=7, push=-4, cam=(-6.4, 0, 0), osc=.5, off=[(0, 1), (1.6, 0), (6.0, 0), (7.4, 1)],
                mid=[(1.6, w[0], B(-34, 8, -4, 1.4, .4)), (2.9, w[1], B(-30, 10, -4, 1.0, .6)), (4.2, w[2], B(-26, 14, -4, .8, .8)), (5.4, w[3], B(-20, 20, 0, .4, 1.0))], ev=[[2, 'sound:sword.twirl'], [9, 'fx:core/land_dust@root']])


def bou_tame_hold():
    """体の前で棒を回し続ける。飛んで来る物を弾く"""
    c = Ken('bou_tame_hold', 12, 'loop', fade=(3, 2))
    c.grip = 0
    w = wheel((3.2, 19.4, -11.6), (3.8, -3.0, -15.0), (13, -15, -4), 4, 1, 0, 1)
    c.blade = [(i * 1.5, w[i % 4], 'linear') for i in range(9)]
    for i in range(5):
        a = 12 * i / 4
        c.set(a, 'inout_sine', **B(6 + (3 if i % 2 else -3), -12, 0, 6.4 + (.3 if i % 2 else 0), 1.0))
    c.set(0, **FEET['R2'], knee_r=(14,), knee_l=(14,), look=(-1, 0, 0), off=(0,), aim_l=(-.30, .06, -.95), forearm_l=(38, 0, 0), elbow_l=(24,))
    c.dense = (0, 12)
    return c.wire([(0, (-7.6, -6.4, -12.6), (-12.5, -15, -3), 60), (12, (-7.6, -6.4, -12.6), (-12.5, -15, -3), 60)])


def bou_tame():
    return yari('bou_tame', 6, 34, ('P', B(-58, -4, -8, 7.4, -3.0)), ('T', B(48, -26, 0, 6.6, 7.6)), ('TT', B(60, -32, 0, 7.4, 9.0)), ('R2', 'R3'), E=(YA['K'], B(26, -14, 0, 3.6, .4)), s0=YA['P'], body0=B(-20, -10, -2, 6.4, 0), grip=7, run=1.7, follow=1.6, hold=9, sink=4, push=-6, cam=(-2.0, 2.0, 0), osc=.6, fade=(1, 5), off=[(0, 0), (3, 1), (6.4, 1), (7.4, 0), (20, 0), (26, 1)], free=ONE,
                ev=[[5.4, 'fx:core/land_dust@root']])


# ================================================================ 鎖鎌: 右手に鎌、左手に鎖。分銅で縛り、手繰り、刈る
KU = {**TA, 'K': ((5.4, 14.4, -7.6), (.16, .62, -.76), (6.8, -7.8, -13.0), (.10, .74, -.66), (15, -18, -4)), 'KB': ((8.2, 15.6, 1.8), (.40, .52, .76), (9.0, -6.4, -13.0), (.34, .88, -.18), (16, -18, -3))}
kus = _g(KU)
FURI = dict(aim_l=(-.62, .34, -.70), forearm_l=(58, 0, 0), elbow_l=(26,))            # 左手は顔の横で分銅を回す
FURI_L = [(0, (-8.6, -5.4, -13.2), (-13.5, -17, -4), 60), (1, (-8.6, -5.4, -13.2), (-13.5, -17, -4), 60)]
KUB = B(-16, -16, 0, 4.2, .2)
KUE = (KU['K'], KUB)
KUF = dict(foot_r=(3.4, 0, 4.4, -8, 36), foot_l=(-3.0, 0, -5.6, 0, 8))


def arm(c, side='l', keys=()):
    """空いた腕の道筋。keys=[(t, 肩から手への向き, 肘の曲げ, 肘の張り, 補間)]"""
    for t, d, f, e, *x in keys:
        c.set(t, x[0] if x else 'inout_sine', **{'aim_' + side: d, 'forearm_' + side: (f, 0, 0), 'elbow_' + side: (e,)})
    return c


THROW = lambda h: [(0, (-.60, .30, .20), 74, 30), (h - 2, (-.52, .42, .74), 70, 26, 'out_sine'), (h, (-.06, .10, -.99), 4, 12, 'in_quad'), (h + 6, (-.10, .04, -.99), 8, 12)]
THROW_L = lambda h, L: [(0, (-9.2, -4.0, -11.4), (-14.5, -15, -3), 40), (h - 2, (-11.0, -1.4, -8.4), (-16, -12, 1), 40, 'out_sine'), (h, (-2.2, -2.2, -17.0), (-8, -9.5, -6.5), 88, 'in_quad'), (h + 6, (-2.8, -2.8, -16.4), (-8.5, -10, -6), 88), (L, *FURI_L[0][1:], 'inout_sine')]


def ku(name, h, L, W, H, F, feet, left=None, eye=None, **k):
    k.setdefault('E', KUE)
    k.setdefault('look', (-2, 0, 0))
    k.setdefault('end', KUF)
    c = kus(name, h, L, W, H, F, feet, grip=0, off=[(0, 0)], free=left and dict(aim_l=left[0][1], forearm_l=(left[0][2],), elbow_l=(left[0][3],)) or FURI, eye_l=eye or FURI_L, **k)
    if left:
        c.ch['aim_l'], c.ch['forearm_l'], c.ch['elbow_l'] = [], [], []
        arm(c, 'l', [*left, (L, FURI['aim_l'], FURI['forearm_l'][0], FURI['elbow_l'][0])])
    return c


def kusari_kamae():
    """左手で分銅を回し、鎌は胸の前"""
    c = pose_loop('kusari_kamae', 48, KUE, feet=KUF, off=0, free=FURI, look=(-1, 0, 0), grip=0, eye_l=FURI_L)

    def f(t, v):
        a = t / 48 * 2 * np.pi * 4
        v['aim_l'] = v['aim_l'] + np.array([.035 * np.cos(a), 0, .05 * np.sin(a)])
    c.add(f)
    return c


def kusari_run():
    return _run('kusari_run', KU['KB'], (-8,), 0, free=dict(arm_l=(-30, 0, -26), forearm_l=(60, 0, 0)), eye_l=LOW_L)


def kusari_1():
    """鎌: 右上から掻き切る"""
    return ku('kusari_1', 5, 18, ('RU', B(-66, 4, -10, 4.0, .4)), ('C', B(18, -24, 4, 6.0, 3.8)), ('LL', B(70, -32, 12, 6.8, 4.4)), (KUF, 'R2'), run=1.9, follow=1.5, cam=(-1.4, 2.4, -2.2), left=[(0, (-.50, .10, -.70), 80, 24), (5, (-.74, -.10, .40), 70, 20), (12, (-.74, .0, .20), 66, 22)])


def kusari_2():
    """分銅: 左手から真っ直ぐ投げる"""
    return ku('kusari_2', 5, 20, ('L', B(58, -12, 8, 5.0, .8)), ('KB', B(-34, -22, -4, 5.8, 4.4)), ('KB', B(-44, -26, -6, 6.2, 5.2)), ('R2', dict(foot_l=(-2.8, 0, -8.6, 0, 6), foot_r=(3.4, 0, 5.8, -44, 26))), prev='kusari_1', run=2.0, follow=1.4, cam=(-1.0, -2.4, 1.0), push=-2.4, left=THROW(5), eye=THROW_L(5, 20))


SWEEP = lambda h: [(0, (-.60, .34, .40), 50, 24), (h - 2.4, (-.86, .26, .44), 24, 14, 'out_sine'), (h, (-.10, .14, -.98), 6, 10, 'in_quad'), (h + 2, (.74, .02, -.66), 12, 20, 'out_cubic'), (h + 7, (.66, -.06, -.70), 24, 20)]
SWEEP_L = lambda h, L: [(0, (-9.6, -4.0, -11.4), (-14.5, -15, -3), 60), (h - 2.4, (-12, -2.4, -8.4), (-16.5, -13, 1), 60, 'out_sine'), (h, (-1.6, -1.8, -16.6), (-9, -8, -7), 88, 'in_quad'), (h + 2, (7.6, -3.4, -13.4), (-3.5, -7.4, -9), 92, 'out_cubic'), (h + 7, (6.4, -4.6, -12.8), (-4, -9, -8), 92), (L, *FURI_L[0][1:], 'inout_sine')]


def kusari_3():
    """分銅: 頭上から大きく輪を描いて薙ぐ"""
    return ku('kusari_3', 6, 24, ('KB', B(66, 6, 8, 3.2, 2.0)), ('KB', B(-26, -18, -4, 5.6, 4.0)), ('KB', B(-78, -20, -12, 6.2, 4.4)), ('L3', 'WL'), prev='kusari_2', run=2.4, follow=2.0, cam=(-.6, -4.2, 3.4), left=SWEEP(6), eye=SWEEP_L(6, 24), ev=[[2.4, 'fx:core/step_dust@root']])


def kusari_4():
    """締め: 鎖を手繰り寄せ、跳び込んで鎌を打ち込む"""
    return ku('kusari_4', 8, 32, ('OH', B(-44, 16, -8, -2.4, 1.4)), ('ST', B(26, -36, 4, 6.6, 7.0)), ('SD', B(40, -48, 6, 8.2, 7.8)), None, prev='kusari_3', run=2.0, follow=1.3, over=.03, hold=8, sink=5, push=-4, cam=(-5.2, 1.6, -.8), osc=.5,
              left=[(0, (-.10, .06, -.98), 6, 12), (3.4, (-.46, -.30, .70), 96, 10, 'inout_sine'), (8, (-.60, -.20, .60), 80, 20), (18, (-.60, -.20, .60), 80, 20)],
              eye=[(0, (-2.8, -2.8, -16.4), (-8.5, -10, -6), 88), (3.4, (-9.6, -8.4, -6.0), (-14, -15, 1), 40, 'inout_sine'), (18, (-9.8, -8.8, -7.0), (-14, -16, 0), 40), (32, *FURI_L[0][1:], 'inout_sine')],
              legs=[(0, dict(**FEET['WL'], footw_r=(1,), footw_l=(1,), **AIRLEG, knee_r=(14,), knee_l=(14,))), (2.6, dict(footw_r=(1,), footw_l=(1,))), (4.6, dict(footw_r=(0,), footw_l=(0,), leg_r=(66, 0, 8), shin_r=(-96, 0, 0), leg_l=(16, 0, -8), shin_l=(-90, 0, 0)), 'inout_sine'),
                    (7.7, dict(footw_r=(1,), footw_l=(1,), foot_r=(3.4, 0, -10.0, 0, 10), foot_l=(-3.8, 0, 5.4, -48, 28)), 'in_quad'), (22, dict(foot_r=(3.4, 0, -10.0, 0, 10), foot_l=(-3.8, 0, 5.4, -48, 28))), (31, KUF, 'inout_sine')],
              ev=[[2.6, 'fx:core/step_dust@root'], [8, 'fx:core/land_dust@root']])


KAE = (KU['K'], B(-6, -10, 0, 0, 0))


def kusari_air1():
    return ku('kusari_air1', 4, 16, ('RU', B(-66, 8, -14, 0, 0)), ('C', B(18, -20, -8, 0, 1.4)), ('L', B(82, -20, 0, 0, 1.6)), 'R', E=KAE, legs=AIR, air=True, cam=(-1.0, 2.4, -2.8), run=1.8)


def kusari_air2():
    """宙で一回り、分銅の輪"""
    return ku('kusari_air2', 5, 20, ('KB', B(56, 6, 8, 0, 0)), ('KB', B(-20, -14, -4, 0, 1.4)), ('KB', B(-66, -16, -8, 0, 1.6)), 'R', E=KAE, prev='kusari_air1', legs=AIR2, air=True, run=2.2, follow=1.8, cam=(-.6, -3.6, 3.0), left=SWEEP(5), eye=SWEEP_L(5, 20),
              turns=dict(spin=[(0, 0), (1.4, 0), (5, -340, 'inout_sine'), (7, -360, 'out_quad')]))


DROP = lambda h: [(0, (-.40, .60, .40), 40, 20), (h - 2, (-.24, .92, .30), 24, 14, 'out_sine'), (h, (-.08, -.20, -.97), 4, 10, 'in_quad'), (h + 2, (-.08, -.72, -.69), 6, 10, 'out_cubic'), (h + 8, (-.10, -.70, -.68), 12, 10)]
DROP_L = lambda h, L: [(0, (-8, 4, -10.6), (-15, -4, -2), 20), (h - 2, (-8.6, 8.4, -8.6), (-15, -1, 0), 10, 'out_sine'), (h, (-2.6, -4.4, -15.8), (-7.4, 1, -7), 0, 'in_quad'), (h + 2, (-3.0, -9.4, -14.0), (-7.6, -2, -5), 0, 'out_cubic'), (h + 8, (-3.0, -9.4, -14.0), (-7.6, -3, -5), 0), (L, *FURI_L[0][1:], 'inout_sine')]


def kusari_slam():
    """真上で溜めた分銅を真下へ"""
    return ku('kusari_slam', 6, 26, ('KB', B(20, 28, 0, -1.6, 0)), ('KB', B(-12, -40, 0, 0, 2.0)), ('KB', B(-16, -52, 0, 1.8, 2.2)), 'R', E=KAE, prev='kusari_air2', run=2.4, follow=1.4, over=.02, hold=6, air=True, cam=(-6.4, 0, 0), push=-2.2, left=DROP(6), eye=DROP_L(6, 26),
              legs=[(0, dict(footw_r=(0,), footw_l=(0,), **AIRLEG)), (3, dict(leg_r=(70, 0, 6), shin_r=(-104, 0, 0), leg_l=(76, 0, -6), shin_l=(-108, 0, 0)), 'inout_sine'), (6, dict(leg_r=(6, 0, 14), shin_r=(-56, 0, 0), leg_l=(52, 0, -14), shin_l=(-72, 0, 0)), 'smooth'), (16, dict(leg_r=(6, 0, 14), shin_r=(-56, 0, 0), leg_l=(52, 0, -14), shin_l=(-72, 0, 0))), (26, dict(leg_r=(10, 0, 6), shin_r=(-40, 0, 0), leg_l=(30, 0, -6), shin_l=(-50, 0, 0)), 'inout_sine')])


def kusari_age():
    """足元から鎌で引っ掛け上げる"""
    up = ((4.0, 26.4, -6.8), (.16, .92, -.36), (7.8, 5.0, -13), (.20, .94, -.26), (16, -10, -3))
    return ku('kusari_age', 5, 24, ('RL', B(-62, -42, -6, 9.0, -.2)), ('CB', B(14, -6, 0, 2.4, 4.0)), (up, B(38, 24, 6, -3.0, 3.4)), (KUF, dict(foot_r=(2.6, 0, -5.8, -40, 6), foot_l=(-3.0, 0, 2.2, -52, 24))), run=2.0, follow=1.7, hold=2, cam=(5.0, 0, -1.6), sink=-3, ev=[[4.6, 'fx:core/step_dust@root']])


def kusari_dash():
    """滑り込みながら分銅で足元を払う"""
    return ku('kusari_dash', 5, 28, ('KB', B(70, -30, 10, 7.6, .8)), ('KB', B(-20, -34, -4, 9.0, 5.0)), ('KB', B(-70, -34, -14, 9.4, 5.4)), (KUF, dict(foot_l=(-3.4, 0, -10.0, 8, 10), foot_r=(4.4, 0, 5.8, -46, 40))), run=2.2, follow=1.9, hold=5, cam=(-.4, -3.6, 4.4), sink=6, push=-3, osc=.5, fade=(2, 4),
              left=[(0, (-.70, -.10, .50), 40, 20), (2.8, (-.90, -.16, .40), 20, 14, 'out_sine'), (5, (-.10, -.36, -.92), 6, 10, 'in_quad'), (7, (.72, -.40, -.56), 12, 20, 'out_cubic'), (14, (.60, -.40, -.60), 24, 20)], eye=SWEEP_L(5, 28),
              ev=[[4.4, 'fx:core/step_dust@root'], [7, 'fx:core/step_dust@root'], [9.4, 'fx:core/step_dust@root']])


MAWASU = dict(aim_l=(-.42, .88, -.18), forearm_l=(24, 0, 0), elbow_l=(14,))


def kusari_tame_hold():
    """頭上で分銅を唸らせる"""
    c = pose_loop('kusari_tame_hold', 16, (KU['KB'], B(28, 2, 4, 6.6, -.6)), feet='L2', off=0, free=MAWASU, look=(-1, 0, 0), fade=(5, 2), sway=.4, grip=0, eye_l=[(0, (-8.0, -.6, -13.4), (-13, -12, -4), 20), (4, (-7.2, .2, -13.0), (-13, -12, -4), 20), (8, (-8.0, .8, -12.4), (-13, -12, -4), 20), (12, (-8.8, .2, -13.0), (-13, -12, -4), 20), (16, (-8.0, -.6, -13.4), (-13, -12, -4), 20)])

    def f(t, v):
        a = t / 16 * 2 * np.pi * 2
        v['aim_l'] = v['aim_l'] + np.array([.10 * np.cos(a), 0, .10 * np.sin(a)])
    c.add(f)
    return c


# 鎖を引く間、鎌は頭の横で待つ。一人称では右下から立てて見せる
TAGU = (KU['RU'][0], KU['RU'][1], (9.0, -4.4, -13.2), (.26, .94, -.10), (16, -16, -3))


def kusari_tame():
    """手繰り: 分銅を投げて巻き付け、体ごと引く"""
    return ku('kusari_tame', 5, 40, ('KB', B(54, 4, 6, 4.8, -1.0)), ('KB', B(-34, -24, -4, 6.4, 6.0)), ('KB', B(-42, -28, -4, 6.8, 6.6)), ('L2', dict(foot_l=(-2.8, 0, -10.0, 0, 6), foot_r=(3.4, 0, 5.8, -46, 26))), run=1.8, follow=1.4, fade=(1, 5), cam=(-1.4, -2.6, 1.4), push=-4, osc=.4, hold=6,
              left=[(0, (-.42, .80, .30), 24, 14), (3, (-.40, .60, .66), 60, 20, 'out_sine'), (5, (-.04, .10, -.99), 2, 10, 'in_quad'), (10.5, (-.06, .08, -.99), 4, 10), (14, (-.56, -.18, .72), 84, 14, 'inout_sine'), (26, (-.56, -.20, .66), 84, 16)],
              eye=[(0, (-8.2, -.4, -12.6), (-13.5, -12, -3), 20), (2.6, (-10.6, -1.4, -8.6), (-15.5, -12, 1), 40, 'out_sine'), (5, (-1.8, -2.0, -17.6), (-7.6, -9, -7), 88, 'in_quad'), (10.5, (-2.2, -2.4, -17.0), (-8, -9.6, -6.6), 88), (14, (-9.6, -7.6, -6.6), (-15, -13, 1), 60, 'inout_sine'), (26, (-9.6, -8.4, -7.0), (-15, -14, 0), 60), (40, *FURI_L[0][1:], 'inout_sine')],
              after=[(11, 'KB', B(-40, -26, -4, 6.8, 6.4), 'inout_sine'), (14, TAGU, B(44, 4, 8, 8.4, 1.0), 'inout_sine'), (20, TAGU, B(36, 0, 6, 8.0, 1.2), 'inout_sine')], ev=[[4.4, 'fx:core/step_dust@root'], [14, 'fx:core/land_dust@root']])


def kusari_nuki():
    """手に取る: 鎖を解いて分銅を一回し、鎌を立てる"""
    c = ku('kusari_nuki', 9, 24, ('RL', B(-40, -20, -4, 4.8, .2)), ('RU', B(-26, -4, -4, 3.0, .2)), ('K', KUB), (KUF, KUF), fade=(4, 5), run=4.0, follow=4.0, over=0, osc=.4, cam=(0, 0, 0), push=0)
    c.events = [e for e in c.events if e[1] != 'hit'] if hasattr(c, 'events') else c.events
    return c


# ================================================================ 鉄扇: 閉じて打ち、開いて斬り、扇いで吹き飛ばす
OU = {**TA, 'K': ((4.4, 17.4, -9.0), (-.30, .52, -.80), (5.6, -5.6, -13.8), (-.24, .72, -.64), (14, -17, -4)), 'HI': ((5.6, 27.0, -5.4), (.20, .90, -.38), (9.4, 5.6, -12.4), (.16, .94, -.30), (18, -9, -3)),
      'OF': ((9.8, 21.6, -2.0), (.90, .40, -.16), (12.0, .6, -11.4), (.88, .46, -.12), (18, -12, -3)), 'LO': ((-6.6, 19.0, -4.6), (-.92, .30, .24), (-8.4, -2.8, -12.6), (-.92, .38, -.08), (4, -16, -3))}
oug = _g(OU)
MAI = dict(aim_l=(-.80, .10, .30), forearm_l=(26, 0, 0), elbow_l=(30,))                # 空いた手は後ろへ流す（舞の手）
MAI_L = [(0, (-10.4, -7.6, -10.4), (-14.5, -16, -3), 60), (1, (-10.4, -7.6, -10.4), (-14.5, -16, -3), 60)]
OUB = B(18, -4, 0, 2.6, .2)
OUE = (OU['K'], OUB)


def ou(name, h, L, W, H, F, feet, **k):
    k.setdefault('E', OUE)
    k.setdefault('free', MAI)
    k.setdefault('eye_l', MAI_L)
    k.setdefault('off', [(0, 0)])
    return oug(name, h, L, W, H, F, feet, grip=0, run=k.pop('run', 1.7), follow=k.pop('follow', 1.5), settle=k.pop('settle', 2.8), **k)


def ougi_kamae():
    return pose_loop('ougi_kamae', 64, OUE, feet='R', off=0, free=MAI, look=(0, 0, 0), grip=0, eye_l=MAI_L)


def ougi_run():
    return _run('ougi_run', ((8.8, 15.0, 2.0), (.62, .10, .76), (10.8, -7.4, -10.4), (.86, .14, .40), (16, -18, -2)), (-6,), 0, eye_l=MAI_L)


def ougi_1():
    """閉じたまま、手首で打つ"""
    return ou('ougi_1', 4, 15, ('RU', B(-46, 4, -8, 2.8, 0)), ('C', B(18, -16, 4, 4.4, 3.2)), ('LL', B(54, -22, 8, 4.8, 3.6)), ('R', 'R2'), cam=(-1.6, 1.4, -1.0))


def ougi_2():
    """返しざまに開いて薙ぐ"""
    return ou('ougi_2', 4, 16, ('LO', B(66, -8, 8, 3.8, 2.4)), ('CB', B(0, -10, 0, 4.0, 3.8)), ('OF', B(-46, 0, -10, 3.0, 4.0)), ('R2', 'L2'), prev='ougi_1', cam=(.6, -2.4, 2.0))


def ougi_3():
    """開いた骨の先で、掬い上げて払い落とす"""
    return ou('ougi_3', 4, 20, ('RL', B(-60, -24, -6, 6.0, 2.0)), ('CB', B(6, -4, 0, 2.6, 4.0)), ('LU', B(52, 10, 8, .4, 4.2)), ('L2', 'R2'), prev='ougi_2', cam=(2.2, 1.4, -1.6), after=[(7.2, 'C', B(10, -18, 2, 4.8, 4.6), 'in_quad'), (8.6, 'OF', B(-44, -14, -10, 5.0, 4.8), 'out_cubic')], ev=[[6.2, 'sound:taijutsu.whoosh_blade']])


def ougi_4():
    """締め: 舞うように一回り、開いた扇を横一文字"""
    return ou('ougi_4', 6, 28, ('LO', B(80, -10, 10, 4.6, 1.4)), ('CB', B(-4, -14, 0, 4.8, 4.2)), ('OF', B(-62, 2, -14, 2.8, 4.8)), ('R2', 'R3'), prev='ougi_3', run=2.6, follow=2.0, hold=7, cam=(.6, -4.2, 3.6), push=-2.4, osc=.6,
              turns=dict(spin=[(0, 8), (1.6, 0), (6.0, -352, 'inout_sine'), (7.8, -360, 'out_quad')]), ev=[[2, 'fx:core/step_dust@root'], [6, 'fx:core/step_dust@root']])


OAE = (OU['K'], B(8, -6, 0, 0, 0))


def ougi_air1():
    return ou('ougi_air1', 4, 15, ('LO', B(62, 0, 10, 0, 0)), ('CB', B(0, -14, 0, 0, 1.4)), ('OF', B(-52, -4, -10, 0, 1.6)), 'R', E=OAE, legs=AIR, air=True, cam=(-.6, -2.4, 2.4))


def ougi_air2():
    """宙返りしながら縦に扇ぐ"""
    return ou('ougi_air2', 4, 17, ('RL', B(-50, -12, -6, 0, 0)), ('CB', B(6, -4, 0, 0, 1.4)), ('HI', B(26, 20, 4, 0, .8)), 'R', E=OAE, prev='ougi_air1', legs=AIR2, air=True, cam=(3.4, 0, -1.2), turns=dict(flip=[(0, 0), (2.4, 0), (9.5, -360, 'inout_sine'), (10, -360)]))


def ougi_slam():
    """開いた扇を真下へ叩きつけ、風で押し潰す"""
    down = ((2.4, 13.0, -11.4), (-.04, -.52, -.85), (3.2, -8.0, -15.0), (-.12, -.24, -.96), (12, -18, -4))
    return ou('ougi_slam', 5, 24, ('HI', B(-20, 26, -4, -2.0, 0)), ('CL', B(8, -36, 0, 0, 2.0)), (down, B(10, -48, 0, 1.6, 2.2)), 'R', E=OAE, prev='ougi_air2', run=2.0, follow=1.3, over=.02, hold=6, air=True, cam=(-5.6, 0, 0), push=-2,
              legs=[(0, dict(footw_r=(0,), footw_l=(0,), **AIRLEG)), (5, dict(leg_r=(30, 0, 12), shin_r=(-80, 0, 0), leg_l=(58, 0, -12), shin_l=(-90, 0, 0)), 'smooth'), (14, dict(leg_r=(30, 0, 12), shin_r=(-80, 0, 0), leg_l=(58, 0, -12), shin_l=(-90, 0, 0))), (24, dict(leg_r=(10, 0, 6), shin_r=(-40, 0, 0), leg_l=(30, 0, -6), shin_l=(-50, 0, 0)), 'inout_sine')])


def ougi_age():
    return ou('ougi_age', 5, 24, ('RL', B(-58, -34, -6, 7.6, 0)), ('CB', B(10, -4, 0, 2.4, 3.8)), ('HI', B(30, 22, 4, -2.8, 3.2)), ('R', dict(foot_r=(2.6, 0, -5.8, -40, 6), foot_l=(-3.0, 0, 2.2, -52, 24))), run=2.0, hold=2, cam=(5.0, 0, -1.6), sink=-3)


def ougi_dash():
    """すれ違いざま、開いた扇で首を撫でる"""
    return ou('ougi_dash', 4, 24, ('LO', B(74, -22, 10, 5.4, .8)), ('CB', B(-4, -24, -2, 6.0, 5.6)), ('OF', B(-66, -8, -16, 4.8, 6.2)), ('R2', SLIDE), run=1.8, follow=1.8, hold=5, cam=(-.4, -3.4, 4.4), sink=3, push=-3.2, osc=.5, fade=(2, 4), ev=[[3.4, 'fx:core/step_dust@root'], [6, 'fx:core/step_dust@root']])


OPENB = ((8.6, 22.4, 4.0), (.44, .56, .70), (10.4, -5.0, -13.0), (.56, .82, .04), (17, -17, -3))


def ougi_tame_hold():
    return pose_loop('ougi_tame_hold', 24, (OPENB, B(-62, 8, -8, 5.2, -.8)), feet='L2', off=0, free=dict(aim_l=(-.16, .04, -.98), forearm_l=(20, 0, 0), elbow_l=(20,)), look=(0, 0, 0), grip=0, fade=(5, 2), sway=.5, eye_l=[(0, (-6.8, -5.4, -14), (-12, -14, -4), 80), (24, (-6.8, -5.4, -14), (-12, -14, -4), 80)])


def ougi_tame():
    """大扇ぎ: 体ごと振り抜いて、前の空気を丸ごと押し出す"""
    return ou('ougi_tame', 6, 38, (OPENB, B(-74, 12, -8, 5.8, -1.0)), ('C', B(14, -26, 4, 6.6, 6.2)), ('LO', B(92, -22, 14, 6.6, 7.0)), ('L2', 'R3'), s0=OPENB, run=2.2, follow=2.2, hold=9, cam=(-1.4, 5.0, -4.0), sink=3, push=-4, osc=.6, fade=(1, 5), ev=[[5.6, 'fx:core/land_dust@root']])


def ougi_hiraki():
    """見得: 開いて顔の前で返し、ぱちりと閉じる"""
    c = Ken('ougi_hiraki', 26, fade=(4, 6))
    c.grip = 0
    a = ((3.4, 21.6, -9.6), (.30, .94, -.14), (4.6, -.6, -13.6), (.28, .95, -.12), (14, -14, -4))
    b = ((1.0, 22.0, -10.2), (-.62, .78, -.10), (.6, -.4, -14.0), (-.62, .78, -.08), (12, -14, -4))
    c.blade = [(0, st(OU['K']), 'linear'), (6, st(a), 'inout_sine'), (12, st(b), 'inout_sine'), (17, st(b), 'linear'), (21, st(OU['C']), 'in_quad'), (26, st(OU['K']), 'inout_sine')]
    for t, q in ((0, OUB), (6, B(4, 4, 0, 1.8, 0)), (12, B(22, 2, 2, 2.0, 0)), (17, B(22, 2, 2, 2.0, 0)), (21, B(12, -8, 0, 3.2, .6)), (26, OUB)):
        c.set(t, 'inout_sine', **q)
    c.set(0, **FEET['R'], knee_r=(12,), knee_l=(12,), look=(0, 0, 0), off=(0,), **MAI)
    return c.wire(MAI_L)


# ================================================================ 手甲鉤: 両の前腕の四本爪。拳でなく、掻く・抉る・挟む
FP = gou.FPS
FP.update(sak_w=((10.8, -.2, -11.4), (14.6, -11.5, -4.4), 30), sak=((-.6, -2.6, -15.4), (7.6, .6, -7.6), 60), sak_o=((-7.4, -7.0, -12.4), (2.8, -3.2, -9.0), 70),              # 上から斜めに裂く
          suk_w=((11.6, -11.4, -7.4), (15.5, -17, 1), -40), suk=((1.6, -2.4, -15.6), (7.4, -9.6, -7.0), -60), suk_o=((-3.6, 5.2, -12.6), (4.4, -4.0, -8.0), -60),          # 下から掬う
          yoko_w=((14.6, -3.4, -5.8), (18, -8, 2), 80), yoko=((0, -2.6, -16.0), (9, -5, -8), 88), yoko_o=((-8.2, -3.4, -12.6), (2.6, -5.6, -9.4), 92),
          tsuki_w=((9.6, -7.8, -4.8), (13, -13, 4), 88), tsuki=((1.0, -2.6, -18.0), (5.6, -8.6, -6.8), 88), tsuki_o=((.8, -2.6, -19.0), (5.4, -8.4, -7.6), 88),
          neko=((6.8, -5.4, -12.4), (11.5, -13, -3), 70))
FP_KAGI = {**{k: v for k, v in FP.items()}, 'guard': FP['neko']}

NEKO_R = dict(aim_r=(.22, -.06, -.90), forearm_r=(84, 0, 0), elbow_r=(26,))
NEKO_L = dict(aim_l=(-.16, .10, -.94), forearm_l=(66, 0, 0), elbow_l=(22,))
KG = dict(hips=(-10, -20, 0), hips_pos=(0, -4.6, .2), torso=(-10, -6, 0), chest=(-12, -6, 0), **NEKO_R, **NEKO_L, foot_r=(3.8, 0, 5.6, -20, 40), foot_l=(-3.0, 0, -5.4, 0, 8), knee_r=(18,), knee_l=(16,))
CR = lambda s, d, f, e: {f'aim_{s}': (d[0] * (1 if s == 'r' else -1), d[1], d[2]), f'forearm_{s}': (f, 0, 0), f'elbow_{s}': (e,)}


class _Kagi:
    """gou の構えと一人称の待ちを、手甲鉤の低い構えへ差し替えて作る"""

    def __enter__(self):
        self.g, self.f = dict(gou.G), dict(gou.FPS)
        gou.G.update(KG)
        gou.FPS.update(FP_KAGI)

    def __exit__(self, *_):
        gou.G.clear()
        gou.G.update(self.g)
        gou.FPS.clear()
        gou.FPS.update(self.f)


KPREV = dict(kagi_2='kagi_1', kagi_3='kagi_2', kagi_4='kagi_3', kagi_5='kagi_4')
gou.PREV.update(KPREV)


def kg(name, W, H, h, L, r, l, cam, limb='arm_r', sink=0, push=-1.8, mid=None, ev=(), **k):
    c = gou.swing(name, W, H, h=h, L=L, limb=limb, **k)
    gou.fp(c, h, L, r=r, l=l, cam=cam, sink=sink, push=push, mid=mid)
    if ev:
        c.ev(*ev)
    return c


def kagi_1():
    """右の爪で、上から斜めに引き裂く"""
    W = dict(hips=(-4, -56, 2), hips_pos=(.6, -4.2, 1.6), torso=(-2, -16, 4), chest=(4, -18, 8), **CR('r', (.62, .72, .10), 62, 40), **CR('l', (.10, .06, -.98), 50, 20), foot_r=(3.6, 0, 6.0, -20, 44))
    H = dict(hips=(-16, 34, 0), hips_pos=(-.4, -5.8, -3.8), torso=(-12, 14, -4), chest=(-14, 24, -8), **CR('r', (-.18, .02, -.98), 16, 40), **CR('l', (.46, -.40, .60), 90, 16), foot_l=(-2.8, 0, -8.4, 0, 6), foot_r=(3.0, 0, 5.4, -40, 20))
    return kg('kagi_1', W, H, 4, 16, ('sak_w', 'sak', 'sak_o'), ('guard', 'out', 'out'), (-2.0, 2.6, -2.2), O=CR('r', (-.62, -.44, -.62), 26, 50))


def kagi_2():
    """左の爪で追う"""
    W = dict(hips=(-6, 54, -2), hips_pos=(-.6, -5.0, -2.4), torso=(-6, 16, -4), chest=(2, 20, -8), **CR('l', (.62, .72, .10), 62, 40), **CR('r', (.24, -.10, -.90), 90, 24), foot_l=(-2.8, 0, -8.0, 0, 8), foot_r=(3.0, 0, 5.2, -40, 20))
    H = dict(hips=(-16, -30, 0), hips_pos=(.4, -5.8, -4.4), torso=(-12, -14, 4), chest=(-14, -24, 8), **CR('l', (-.18, .02, -.98), 16, 40), **CR('r', (.46, -.40, .60), 90, 16), foot_l=(-3.0, 0, -8.0, -10, -20), foot_r=(3.4, 0, 4.4, -10, 44))
    return kg('kagi_2', W, H, 4, 16, ('guard', 'out', 'out'), ('sak_w', 'sak', 'sak_o'), (-2.0, -2.6, 2.2), limb='arm_l', O=CR('l', (-.62, -.44, -.62), 26, 50))


def kagi_3():
    """両の爪を左右から閉じ、挟んで裂く"""
    W = dict(hips=(-4, -6, 0), hips_pos=(0, -5.4, -1.4), torso=(6, 0, 0), chest=(16, 0, 0), **CR('r', (.92, .24, .10), 34, 40), **CR('l', (.92, .24, .10), 34, 40), foot_l=(-3.0, 0, -8.0, 0, 10), foot_r=(3.2, 0, 4.8, -20, 40))
    H = dict(hips=(-18, 4, 0), hips_pos=(0, -6.2, -5.0), torso=(-14, 0, 0), chest=(-18, 0, 0), **CR('r', (-.30, .02, -.95), 22, 60), **CR('l', (-.30, -.08, -.95), 22, 60), foot_l=(-3.4, 0, -8.6, 0, 12), foot_r=(3.6, 0, 4.4, -34, 30))
    return kg('kagi_3', W, H, 4, 18, ('yoko_w', 'yoko', 'yoko_o'), ('yoko_w', 'yoko', 'yoko_o'), (-3.0, 0, 0), O={**CR('r', (-.60, -.20, -.70), 40, 70), **CR('l', (-.60, -.26, -.70), 40, 70)}, lag=dict(aim_l=1.0, forearm_l=1.4, elbow_l=1.0))


def kagi_4():
    """沈んで、右の爪を下から抉り上げる"""
    W = dict(hips=(-20, -48, 0), hips_pos=(.4, -7.0, -1.6), torso=(-18, -12, 0), chest=(-10, -16, 2), **CR('r', (.40, -.86, .30), 40, 14), **CR('l', (.10, .16, -.96), 70, 20), foot_l=(-3.2, 0, -8.0, 0, 10), foot_r=(3.4, 0, 5.4, -36, 40))
    H = dict(hips=(2, 34, 0), hips_pos=(0, -2.2, -4.6), torso=(4, 14, 0), chest=(10, 22, -4), **CR('r', (-.06, .56, -.82), 18, 10), **CR('l', (.46, -.40, .60), 90, 16), foot_r=(3.0, 0, 5.2, -52, 20))
    return kg('kagi_4', W, H, 5, 19, ('suk_w', 'suk', 'suk_o'), ('guard', 'out', 'out'), (3.2, 1.6, -1.6), sink=-2, O=CR('r', (-.26, .92, -.24), 24, 10), ev=[[4, 'fx:core/step_dust@root']])


def kagi_5():
    """締め: 体を回し、両の爪を続けて叩き込む"""
    W = dict(hips=(-6, -70, 0), hips_pos=(.4, -6.0, -.6), torso=(0, -18, 4), chest=(8, -22, 8), **CR('r', (.74, .58, .30), 30, 30), **CR('l', (-.20, .30, -.70), 60, 60), foot_l=(-3.0, 0, -7.6, 0, 10), foot_r=(3.4, 0, 5.6, -20, 46))
    H = dict(hips=(-20, 40, 0), hips_pos=(-.4, -7.6, -6.4), torso=(-16, 16, -4), chest=(-18, 28, -10), **CR('r', (-.20, -.14, -.97), 8, 40), **CR('l', (.80, -.10, -.20), 30, 40), foot_r=(3.2, 0, -8.6, 0, 8), foot_l=(-3.6, 0, 5.8, -46, 30))
    return kg('kagi_5', W, H, 7, 32, ('sak_w', 'sak', 'sak_o'), ('yoko_w', 'hiraki', 'hiraki'), (-4.6, 3.6, -3.4), sink=4, push=-3.8, hold=9, run=2.2, O={**CR('r', (-.60, -.58, -.52), 20, 50), **CR('l', (.90, .10, .30), 20, 30)}, ev=[[3, 'fx:core/step_dust@root'], [7, 'fx:core/land_dust@root']])


KAIR = dict(hips_pos=(0, 0, 0), footw_r=(0,), footw_l=(0,), leg_r=(20, 0, 8), shin_r=(-76, 0, 0), leg_l=(62, 0, -8), shin_l=(-88, 0, 0))


def kagi_air1():
    W = dict(hips=(0, -46, 0), chest=(6, -20, 8), **CR('r', (.66, .70, .10), 56, 40), **KAIR)
    H = dict(hips=(-14, 30, 0), chest=(-14, 24, -8), **CR('r', (-.20, -.04, -.98), 12, 40), **CR('l', (.70, .10, .30), 40, 30), **{**KAIR, 'hips_pos': (0, 0, -1.4)})
    return kg('kagi_air1', W, H, 4, 16, ('sak_w', 'sak', 'sak_o'), ('guard', 'out', 'out'), (-1.6, 2.4, -2.4), air=True, E=KAIR, O=CR('r', (-.62, -.44, -.62), 26, 50))


def kagi_air2():
    W = dict(hips=(0, 46, 0), chest=(6, 20, -8), **CR('l', (.66, .70, .10), 56, 40), **KAIR)
    H = dict(hips=(-14, -30, 0), chest=(-14, -24, 8), **CR('l', (-.20, -.04, -.98), 12, 40), **CR('r', (.70, .10, .30), 40, 30), **{**KAIR, 'hips_pos': (0, 0, -1.4)})
    return kg('kagi_air2', W, H, 4, 16, ('guard', 'out', 'out'), ('sak_w', 'sak', 'sak_o'), (-1.6, -2.4, 2.4), limb='arm_l', air=True, E=KAIR, O=CR('l', (-.62, -.44, -.62), 26, 50))


def kagi_slam():
    """両の爪を頭上から、相手ごと地へ"""
    W = dict(hips=(14, 0, 0), chest=(24, 0, 0), torso=(10, 0, 0), **CR('r', (.26, .94, .20), 30, 10), **CR('l', (.26, .94, .20), 30, 10), **KAIR)
    H = dict(hips=(-34, 0, 0), chest=(-26, 0, 0), torso=(-20, 0, 0), **CR('r', (.02, -.36, -.93), 8, 14), **CR('l', (.02, -.36, -.93), 8, 14), **{**KAIR, 'hips_pos': (0, 0, -2)})
    return kg('kagi_slam', W, H, 6, 24, ('furi_w', 'furi', 'furi_o'), ('furi_w', 'furi', 'furi_o'), (-6.0, 0, 0), sink=3, air=True, E=KAIR, run=2.0, hold=6, lag=dict(aim_l=1.0, forearm_l=1.4, elbow_l=1.0), O={**CR('r', (.04, -.80, -.60), 10, 14), **CR('l', (.04, -.80, -.60), 10, 14)})


def kagi_age():
    W = dict(hips=(-24, -10, 0), hips_pos=(0, -7.0, -.4), torso=(-18, 0, 0), chest=(-18, 0, 0), **CR('r', (.50, -.80, .34), 30, 12), **CR('l', (.50, -.80, .34), 30, 12))
    H = dict(hips=(6, 4, 0), hips_pos=(0, -.4, -3.4), torso=(8, 0, 0), chest=(14, 0, 0), **CR('r', (.02, .62, -.78), 14, 10), **CR('l', (.02, .62, -.78), 14, 10), foot_l=(-2.8, 0, -5.6, -40, 6), foot_r=(3.0, 0, 3.4, -52, 20))
    return kg('kagi_age', W, H, 5, 24, ('suk_w', 'suk', 'suk_o'), ('suk_w', 'suk', 'suk_o'), (5.0, 0, 0), sink=-3, lag=dict(aim_l=1.0, forearm_l=1.4, elbow_l=1.0), O={**CR('r', (.10, .96, -.10), 20, 10), **CR('l', (.10, .96, -.10), 20, 10)})


def kagi_dash():
    """四つ足のように低く跳び、すれ違いざま両脇を裂く"""
    W = dict(hips=(-40, 0, 0), hips_pos=(0, -7.6, .6), torso=(-14, 0, 0), chest=(-8, 0, 0), **CR('r', (.66, -.20, .72), 30, 20), **CR('l', (.66, -.20, .72), 30, 20), look=(4, 0, 0))
    H = dict(hips=(-34, 0, 0), hips_pos=(0, -7.8, -6.0), torso=(-14, 0, 0), chest=(-14, 0, 0), **CR('r', (.40, .06, -.92), 6, 30), **CR('l', (.40, .06, -.92), 6, 30), foot_l=(-3.2, 0, -9.6, 0, 8), foot_r=(3.6, 0, 6.2, -46, 30))
    return kg('kagi_dash', W, H, 4, 26, ('suk_w', 'yoko', 'hiraki'), ('suk_w', 'yoko', 'hiraki'), (-2.6, 0, 0), sink=6, push=-4, hold=6, fade=(2, 4), lag=dict(aim_l=1.0, forearm_l=1.4, elbow_l=1.0), O={**CR('r', (.94, .06, .10), 10, 30), **CR('l', (.94, .06, .10), 10, 30)}, ev=[[3.4, 'fx:core/step_dust@root'], [6, 'fx:core/step_dust@root']])


def _loop(name, L, pose, eye, fade=(4, 5), sway=1.0):
    c = gou.Clip('player/' + name, L, 'loop', mask='full', fade=fade, step=.5)
    P = {**KG, **pose}
    for i in range(5):
        t, a, z = L * i / 4, math.sin(i * math.pi / 2) * sway, math.cos(i * math.pi / 2) * sway
        q = {k: np.atleast_1d(np.asarray(v, float)).copy() for k, v in P.items() if k not in ('hips_pos', 'chest', 'aim_r', 'aim_l')}
        c.set(t, 'inout_sine', **q, hips_pos=np.array(P['hips_pos'], float) + (.5 * a, -.3 + .3 * z, 0), chest=np.array(P['chest'], float) + (2.0 * a, 1.0 * z, 0), aim_r=np.array(P['aim_r'], float) + (0, .03 * a, 0), aim_l=np.array(P['aim_l'], float) + (0, .04 * z, 0))
    c.set(0, look=pose.get('look', (0, 0, 0)))
    for s, m in (('r', 1), ('l', -1)):
        w, e, r = FP[eye]
        c.view(s, [(L * i / 4, (w[0] * m, w[1] + .25 * math.sin(i * math.pi / 2 + (0 if m > 0 else 1.2)) * sway, w[2]), (e[0] * m, e[1], e[2]), r, 'inout_sine') for i in range(5)])
    return c


def kagi_kamae():
    return _loop('kagi_kamae', 44, {}, 'neko')


def kagi_run():
    """両腕を後ろへ流し、爪で風を切る"""
    c = _run('kagi_run', ((8.6, 13.6, 3.6), (.30, -.10, .95), (10.4, -8.6, -9.6), (.84, -.10, .50), (16, -19, -2)), (0,), 0, eye_l=LOW_L)
    return c


def kagi_tame_hold():
    """獣のように沈み、両の爪を脇へ引く"""
    return _loop('kagi_tame_hold', 16, dict(hips=(-30, 0, 0), hips_pos=(0, -6.8, .6), torso=(-12, 0, 0), chest=(-6, 0, 0), **CR('r', (.60, -.36, .70), 84, 20), **CR('l', (.60, -.36, .70), 84, 20), look=(0, 0, 0)), 'tsuki_w', fade=(4, 2), sway=.5)


def kagi_tame():
    """乱れ裂き: 踏み込みながら左右六度、締めに両爪を開く"""
    L, h, n, gap = 42, 4, 6, 2.6
    c = gou.Clip('player/kagi_tame', L, mask='full', fade=(1, 5), step=.25)
    base = dict(hips=(-18, 0, 0), hips_pos=(0, -6.6, -3.0), torso=(-12, 0, 0), chest=(-12, 0, 0), look=(0, 0, 0))
    c.set(0, **{**KG, **base, 'hips_pos': (0, -6.8, .4)}, footw_r=(1,), footw_l=(1,), leg_r=(0, 0, 4), shin_r=(-20, 0, 0), leg_l=(0, 0, -4), shin_l=(-20, 0, 0))
    up = {'r': CR('r', (.62, .74, -.10), 60, 40), 'l': CR('l', (.62, .74, -.10), 60, 40)}
    dn = {'r': CR('r', (-.40, -.26, -.86), 14, 46), 'l': CR('l', (-.40, -.26, -.86), 14, 46)}
    gu = {'r': up['r'], 'l': up['l']}
    eyes = {'r': [], 'l': []}
    X = lambda k, s: tuple((v[0] * (1 if s == 'r' else -1), v[1], v[2]) if isinstance(v, tuple) else v for v in FP[k])
    for s in 'rl':
        c.set(0, **CR(s, (.60, -.30, .66), 84, 20))
        eyes[s].append((0, *X('tsuki_w', s), 'linear'))
    for i in range(n):
        s, o, t = 'rl'[i % 2], 'lr'[i % 2], h + i * gap
        y = 34 if s == 'r' else -34
        if i < 2:
            c.set(max(.6, t - 1.7), 'inout_sine', **up[s])
            eyes[s].append((max(.6, t - 1.7), *X('sak_w', s), 'inout_sine'))
        c.set(t, 'in_quad', **dn[s], )
        c.set(t + .7, 'out_quad', **CR(s, (-.62, -.52, -.56), 24, 50))
        eyes[s] += [(t, *X('sak', s), 'in_quad'), (t + .7, *X('sak_o', s), 'out_quad')]
        if i + 2 < n + 1:
            c.set(t + gap * 2 - 1.7, 'inout_sine', **gu[s])
            eyes[s].append((t + gap * 2 - 1.7, *X('sak_w', s), 'inout_sine'))
        c.set(t, 'inout_sine', hips=(-18, y * .5, 0), torso=(-12, y * .3, 0), chest=(-14, y * .7, -y * .2), hips_pos=(0, -6.6, -3.4 - i * .7))
    t = h + n * gap + 1.4                          # 締め: 両の爪を交差させて外へ開く
    for s in 'rl':
        c.set(t, 'in_quad', **CR(s, (-.10, .02, -.99), 20, 40))
        c.set(t + 1.6, 'out_cubic', **CR(s, (.92, .10, -.10), 14, 30))
        c.set(t + 9, 'inout_sine', **CR(s, (.86, .0, -.06), 20, 30))
        eyes[s] += [(t, *X('yoko', s), 'in_quad'), (t + 1.6, *X('hiraki', s), 'out_cubic'), (t + 9, *X('hiraki', s), 'linear'), (L - 1, *X('neko', s), 'inout_sine')]
        c.view(s, sorted(eyes[s], key=lambda k: k[0]))
    c.set(t - .3, 'in_quad', hips=(-24, 0, 0), torso=(-14, 0, 0), chest=(-18, 0, 0), hips_pos=(0, -7.6, -8.4))
    c.set(t + 1.6, 'out_cubic', hips=(-10, 0, 0), torso=(0, 0, 0), chest=(12, 0, 0), hips_pos=(0, -6.2, -8.6))
    c.set(t + 9, 'inout_sine', hips=(-10, 0, 0), torso=(0, 0, 0), chest=(8, 0, 0), hips_pos=(0, -5.8, -8.2))
    c.set(L, 'inout_sine', **KG)
    for q, a, b in (('foot_l', (-3.2, 0, -8.6, 0, 8), (-3.4, 0, -11.6, 0, 12)), ('foot_r', (3.4, 0, 3.4, -36, 30), (3.6, 0, 1.6, -40, 34))):
        c.set(3.6, 'inout_sine', **{q: a})
        c.set(11.0, 'linear', **{q: a})
        c.set(13.6, 'inout_sine', **{q: b})
        c.set(L - 8, 'linear', **{q: b})
    gou.lift(c)
    c.ev([h, 'hit'], *[[h + i * gap - .6, 'sound:taijutsu.whoosh_blade'] for i in range(1, n)], [t, 'fx:core/land_dust@root'], [4, 'fx:core/step_dust@root'])
    c.cam(rot=[[0, 0, 0, 0], *[[h + i * gap, -.8, (1.8 if i % 2 == 0 else -1.8), (-1.4 if i % 2 == 0 else 1.4), 'inout_sine'] for i in range(n)], [t, -3.4, 0, 0, 'in_quad'], [t + 3, 1.0, 0, 0, 'out_quad'], [L, 0, 0, 0, 'inout_sine']], pos=[[0, 0, 0, 0], [h, 0, -3, -3, 'inout_sine'], [t, 0, -4, -5, 'inout_sine'], [L, 0, 0, 0, 'inout_sine']])
    return c


def kagi_nuki():
    """手に取る: 両の爪を胸の前で打ち合わせる"""
    W = dict(hips_pos=(0, -3.4, 0), **CR('r', (.70, .10, -.60), 70, 50), **CR('l', (.70, .10, -.60), 70, 50))
    H = dict(hips_pos=(0, -4.4, -.4), chest=(-6, 0, 0), **CR('r', (.10, .14, -.97), 78, 70), **CR('l', (.10, .14, -.97), 78, 70))
    c = gou.swing('kagi_nuki', W, H, h=8, L=22, run=2.4, fade=(3, 5), lag=dict(aim_l=1.0, forearm_l=1.4))
    X = lambda k, s: tuple((v[0] * (1 if s == 'r' else -1), v[1], v[2]) if isinstance(v, tuple) else v for v in k)
    for s in 'rl':
        c.view(s, [(0, *X(FP['neko'], s)), (5, *X(((10.4, -3.6, -11), (16, -9, -3), 70), s), 'inout_sine'), (8, *X(((2.4, -3.0, -13.4), (10.5, -6.6, -7), 70), s), 'in_quad'), (10, *X(((3.8, -3.2, -13), (11.5, -7, -6), 70), s), 'out_quad'), (21, *X(FP['neko'], s), 'inout_sine')])
    return c


KEN = [ninja_4, ninja_tame_hold, ninja_tame, kodachi_tame_hold, kodachi_tame, oodachi_tame_hold, oodachi_tame, nagi_4, nagi_tame_hold, nagi_tame, bou_2, bou_4, bou_tame_hold, bou_tame,
       kusari_kamae, kusari_run, kusari_1, kusari_2, kusari_3, kusari_4, kusari_air1, kusari_air2, kusari_slam, kusari_age, kusari_dash, kusari_tame_hold, kusari_tame, kusari_nuki,
       ougi_kamae, ougi_run, ougi_1, ougi_2, ougi_3, ougi_4, ougi_air1, ougi_air2, ougi_slam, ougi_age, ougi_dash, ougi_tame_hold, ougi_tame, ougi_hiraki]
KAGI = [kagi_kamae, kagi_run, kagi_1, kagi_2, kagi_3, kagi_4, kagi_5, kagi_air1, kagi_air2, kagi_slam, kagi_age, kagi_dash, kagi_tame_hold, kagi_tame, kagi_nuki]


def clips():
    out = {}
    for f in KEN:
        c = f()
        out[c.path] = c
    with _Kagi():
        for f in KAGI:
            c = f()
            out[c.path] = c
    return out
