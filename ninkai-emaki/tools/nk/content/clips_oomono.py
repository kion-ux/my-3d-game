"""大物の型「大物」。大太刀・金砕棒・斧。重さに引かれて体ごと振る。書き方は nk/ken.py。
先は地を引きずり、振り終わりは得物に体を持っていかれる。溜めは長く、締めは地を割る。"""
from ..ken import A, AIRLEG, B, FEET, Ken, cut, lift, pose_loop, st
from .clips_ken import AIR, AIR2, AIR_E as _AE, _run

G = {
    'K': ((5.4, 20.2, -3.0), (.44, .66, .61), (8.0, -5.4, -12.6), (.52, .78, .34), (15, -17, -3)),          # 肩に担ぐ
    'GR': ((8.0, 11.6, 3.4), (.44, -.66, .61), (10.2, -7.4, -11.4), (.82, -.42, .10), (16, -19, -3)),        # 右後ろの地に先を付ける
    'GL': ((-4.8, 11.4, -2.4), (-.56, -.64, .52), (-7.6, -7.2, -12.4), (-.80, -.42, -.10), (4, -19, -3)),
    'R': ((8.4, 16.6, 3.6), (.66, .06, .75), (10.2, -4.8, -11.4), (.88, .22, .18), (16, -17, -3)),
    'L': ((-5.8, 16.4, -3.6), (-.74, .08, .67), (-8.2, -4.4, -12.4), (-.90, .20, .06), (4, -18, -3)),
    'LU': ((-3.8, 24.8, -1.2), (-.36, .66, .66), (-12.2, -2.4, -11.8), (-.42, .88, .22), (-7, -20, -3)),
    'RU': ((7.2, 25.2, 2.4), (.26, .60, .76), (10.6, 3.6, -10.6), (.38, .82, .38), (18, -9, -3)),
    'UP': ((2.8, 28.6, 2.2), (.04, .10, .99), (10.6, 8.6, -10.4), (.02, .52, .85), (20, -4, -3)),
    'C': ((2.2, 17.0, -11.8), (-.04, .02, -1), (2.6, -5.6, -15.8), (-.08, .08, -.99), (12, -17, -4)),
    'CD': ((1.8, 13.4, -12.0), (-.02, -.26, -.97), (2.8, -7.8, -15.8), (-.10, -.04, -.99), (12, -18, -4)),
    'CU': ((2.6, 20.0, -11.4), (-.04, .26, -.96), (3.0, -3.0, -15.6), (-.08, .28, -.95), (12, -15, -4)),
    'GND': ((1.2, 10.0, -11.4), (-.03, -.56, -.83), (4.2, -9.2, -15.6), (-.20, -.14, -.97), (12, -19, -4)),
    'BUTT': ((6.0, 20.4, 1.0), (.30, .74, .60), (8.6, -2.4, -11.6), (.42, .84, .32), (17, -14, -3)),
}
KB = B(-16, -8, 4, 3.2, .2)
KAMAE = (G['K'], KB)


def g(name, h, L, W, H, F, *a, E=KAMAE, **k):
    q = lambda v: (G[v[0]] if isinstance(v[0], str) else v[0], v[1])
    for f in ('after', 'mid'):
        if f in k:
            k[f] = [(t, G[s] if isinstance(s, str) else s, *r) for t, s, *r in k[f]]
    return cut(name, h, L, q(W), q(H), q(F), E, *a, run=k.pop('run', 2.8), follow=k.pop('follow', 2.3), settle=k.pop('settle', 4.4), over=k.pop('over', .13), osc=k.pop('osc', 1.2), **k)


def oomono_kamae():
    """肩に担いで立つ。重さで少し傾く"""
    return pose_loop('oomono_kamae', 76, KAMAE, feet='R', look=(-1, 0, 0), sway=.8)


def oomono_run():
    """先を地に引きずって駆ける"""
    c = _run('oomono_run', ((8.4, 11.4, 4.2), (.30, -.50, .81), (10.6, -7.8, -10.4), (.84, -.34, .22), (16, -19, -2)), (-34,), 0, eye_l=[(0, (-9.4, -9.4, -10.5), (-13, -18, -3), 40), (10, (-9.4, -9.4, -10.5), (-13, -18, -3), 40)])
    c.ev([2, 'sound:sword.drag'])
    return c


# ---------------------------------------------------------------- その場: 引きずり上げ → 一回り薙ぎ → 地割り
def oomono_1():
    """地を掻きながら左上へ振り上げる"""
    return g('oomono_1', 9, 30, ('GR', B(-86, -30, -12, 7.0, -1.6)), ('C', B(18, -16, 4, 5.4, 3.4)), ('LU', B(86, 4, 16, 3.4, 4.2)), ('R', 'R2'), cam=(-1.0, 3.0, -3.0), push=-2.0, ev=[[4.6, 'sound:sword.drag'], [8, 'fx:core/step_dust@root']])


def oomono_2():
    """振り上げた重さに引かれて一回りし、逆から薙ぎ倒す"""
    return g('oomono_2', 9, 32, ('LU', B(96, -4, 14, 5.0, 2.0)), ('C', B(6, -22, -2, 6.6, 4.0)), ('R', B(-92, -18, -14, 6.0, 4.0)), ('R2', 'L2'), prev='oomono_1', mid=[(6.0, 'L', B(92, -12, 10, 6.0, 2.8))], cam=(-1.2, -4.0, 3.6), push=-2.0,
             turns=dict(spin=[(0, 14), (2.4, 0), (8.8, -352, 'inout_sine'), (11.2, -360, 'out_quad')]), ev=[[4.4, 'fx:core/step_dust@root'], [8.6, 'fx:core/step_dust@root']])


def oomono_3():
    """締め: 伸び上がって頭の後ろまで振りかぶり、地まで叩き割る"""
    return g('oomono_3', 12, 44, ('UP', B(-8, 34, 0, -3.6, -1.0)), ('CD', B(4, -38, 0, 7.4, 6.0)), ('GND', B(2, -58, 0, 8.6, 6.8)), prev='oomono_2', run=2.8, follow=1.3, over=.02, hold=13, sink=8, push=-3, cam=(-7.0, 0, 0), osc=.4,
             legs=[(0, dict(foot_r=(3.2, 0, 5.6, -34, 30), foot_l=(-2.8, 0, -7.6, 0, 6), footw_r=(1,), footw_l=(1,), **AIRLEG, knee_r=(14,), knee_l=(14,))), (5.6, dict(foot_r=(3.0, 0, -4.0, -14, 8), foot_l=(-3.4, 0, 4.6, -44, 30)), 'inout_sine'), (7.6, dict(footw_r=(1,), footw_l=(1,))), (9.6, dict(footw_r=(0,), footw_l=(.0,), leg_r=(46, 0, 10), shin_r=(-90, 0, 0), leg_l=(-6, 0, -10), shin_l=(-70, 0, 0)), 'inout_sine'),
                   (11.6, dict(footw_r=(1,), footw_l=(1,), foot_r=(4.6, 0, -8.6, 0, 16), foot_l=(-4.6, 0, 5.8, -40, 34)), 'in_quad'), (31, dict(foot_r=(4.6, 0, -8.6, 0, 16), foot_l=(-4.6, 0, 5.8, -40, 34))), (43.5, FEET['R'], 'inout_sine')],
             ev=[[12, 'fx:core/land_dust@root'], [26, 'sound:sword.drag']])


# ---------------------------------------------------------------- 前へ: 担ぎ当て → 薙ぎ払い → 跳び割り
def oomono_f1():
    """担いだまま肩からぶつかり、その勢いで縦に落とす"""
    return g('oomono_f1', 9, 30, ('BUTT', B(-64, -20, -6, 6.4, 1.2)), ('CD', B(30, -36, 4, 7.4, 6.6)), ('GND', B(40, -48, 6, 8.0, 7.0)), ('R', 'L2', 'L3'), run=2.6, cam=(-3.6, 1.6, 0), push=-3.4, ev=[[6, 'fx:core/step_dust@root'], [8.8, 'fx:core/land_dust@root']])


def oomono_f2():
    """地から引き抜き、低く薙いで足を払う"""
    low = ((2.4, 12.2, -11.6), (-.04, -.18, -.98), (2.6, -8.0, -15.6), (-.06, -.06, -.99), (12, -19, -4))
    return g('oomono_f2', 9, 32, ('GL', B(98, -36, 14, 8.2, 4.0)), (low, B(4, -34, -2, 8.0, 6.0)), ('R', B(-88, -20, -14, 6.6, 6.0)), ('L3', 'R3'), prev='oomono_f1', cam=(-.6, -3.8, 3.4), push=-2.6, ev=[[4, 'sound:sword.drag'], [8.6, 'fx:core/step_dust@root']])


def oomono_f3():
    """締め: 横へ一回り跳びながら、回った重さを全部地へ落とす"""
    return g('oomono_f3', 12, 46, ('RU', B(-70, 8, -8, 4.4, 1.0)), ('CD', B(12, -40, 4, 7.0, 7.6)), ('GND', B(16, -58, 6, 8.8, 8.6)), prev='oomono_f2', run=3.4, follow=1.3, over=.02, hold=14, sink=8, push=-5, cam=(-6.4, 2.0, -2.0), osc=.4,
             turns=dict(spin=[(0, -10), (4.4, 0), (11.2, 356, 'inout_sine'), (12, 360)]),
             legs=[(0, dict(**FEET['R3'], footw_r=(1,), footw_l=(1,), **AIRLEG, knee_r=(14,), knee_l=(14,))), (5.2, dict(footw_r=(1,), footw_l=(1,))), (7.6, dict(footw_r=(0,), footw_l=(0,), leg_r=(58, 0, 12), shin_r=(-96, 0, 0), leg_l=(16, 0, -12), shin_l=(-88, 0, 0)), 'inout_sine'),
                   (11.7, dict(footw_r=(1,), footw_l=(1,), foot_r=(4.4, 0, -10.0, 0, 14), foot_l=(-4.6, 0, 5.4, -46, 34)), 'in_quad'), (33, dict(foot_r=(4.4, 0, -10.0, 0, 14), foot_l=(-4.6, 0, 5.4, -46, 34))), (45.5, FEET['R'], 'inout_sine')],
             ev=[[4.8, 'fx:core/step_dust@root'], [12, 'fx:core/land_dust@root']])


# ---------------------------------------------------------------- 後ろへ: 柄打ち → 振り戻し → 大風車
def oomono_b1():
    """石突きで突き放す"""
    w = ((7.4, 19.0, 2.0), (.10, .26, .96), (9.6, -3.6, -9.6), (.34, .46, .82), (17, -15, -2))
    hit = ((2.6, 19.4, -10.4), (.06, .30, .95), (4.6, -4.2, -16.6), (.16, .50, .85), (14, -16, -5))
    return g('oomono_b1', 9, 28, (w, B(-60, -4, -4, 4.8, -.8)), (hit, B(32, -18, 4, 5.2, 3.0)), (hit, B(36, -20, 4, 5.4, 3.2)), ('R', dict(foot_r=(2.8, 0, -5.4, 0, 6), foot_l=(-3.4, 0, 7.6, -16, 36))), run=1.9, follow=1.4, over=.05, cam=(-1.4, 1.4, 0), push=-1.6, off=[(0, 1)])


def oomono_b2():
    return g('oomono_b2', 9, 32, ('R', B(-94, -26, -10, 7.8, -1.0)), ('CD', B(14, -28, 4, 7.6, 2.2)), ('L', B(98, -22, 16, 6.8, 3.0)), ('R', 'WL', 'W'), prev='oomono_b1', cam=(-.8, 4.2, -3.4), ev=[[8.6, 'fx:core/step_dust@root']])


def oomono_b3():
    """締め: 得物に振られるまま二度回って薙ぎ払う"""
    return g('oomono_b3', 12, 50, ('R', B(-84, -16, -8, 7.0, .4)), ('C', B(16, -20, 4, 7.0, 3.0)), ('C', B(16, -20, 4, 7.0, 3.0)), ('W', 'WR'), prev='oomono_b2', run=4.0, follow=2.4, over=0, hold=8, sink=3, push=-2, cam=(-1.0, 4.6, -4.4), osc=.5, off=[(18, 1), (20, 0), (34, 0), (42, 1)],
             turns=dict(spin=[(0, -14), (5.4, 0), (12, 352, 'inout_sine'), (18, 712, 'linear'), (21, 720, 'out_quad')]), after=[(18, 'C', B(16, -20, 4, 7.0, 3.0), 'linear'), (20.6, 'L', B(100, -22, 16, 6.8, 3.4), 'out_cubic')],
             ev=[[5, 'fx:core/step_dust@root'], [12, 'fx:core/step_dust@root'], [16, 'sound:sword.swing_heavy'], [18, 'fx:core/land_dust@root'], [21, 'fx:core/step_dust@root']])


# ---------------------------------------------------------------- 空中・走り込み・打ち上げ・溜め
AE = (G['K'], B(-6, -10, 0, 0, 0))


def oomono_air1():
    return g('oomono_air1', 6, 22, ('RU', B(-80, 10, -18, 0, 0)), ('C', B(16, -22, -10, 0, 1.4)), ('L', B(98, -22, 0, 0, 1.6)), E=AE, legs=AIR, air=True, run=2.4, cam=(-1.2, 3.4, -3.6))


def oomono_air2():
    """下から大きく振り上げ、反って体ごと後ろへ持っていかれる"""
    return g('oomono_air2', 6, 24, ('GL', B(90, -34, 12, 0, 0)), ('C', B(6, -10, 4, 0, 1.4)), ('UP', B(-22, 30, -4, 0, .6)), E=AE, prev='oomono_air1', legs=AIR2, air=True, run=2.4, cam=(3.4, -2.0, 2.4))


def oomono_slam():
    return g('oomono_slam', 6, 30, ('UP', B(-6, 32, 0, -2.0, 0)), ('CD', B(4, -46, 0, 0, 2.0)), ('GND', B(2, -60, 0, 2.4, 2.4)), E=AE, prev='oomono_air2', run=2.6, follow=1.2, over=.02, hold=9, air=True, cam=(-7.0, 0, 0), push=-2.6,
             turns=dict(flip=[(0, 0), (1.0, 0), (5.6, 360, 'inout_sine'), (6, 360)]),
             legs=[(0, dict(footw_r=(0,), footw_l=(0,), **AIRLEG)), (3.2, dict(leg_r=(88, 0, 6), shin_r=(-114, 0, 0), leg_l=(94, 0, -6), shin_l=(-118, 0, 0)), 'inout_sine'), (6, dict(leg_r=(10, 0, 16), shin_r=(-60, 0, 0), leg_l=(60, 0, -16), shin_l=(-76, 0, 0)), 'smooth'), (18, dict(leg_r=(10, 0, 16), shin_r=(-60, 0, 0), leg_l=(60, 0, -16), shin_l=(-76, 0, 0))), (30, dict(leg_r=(10, 0, 6), shin_r=(-40, 0, 0), leg_l=(30, 0, -6), shin_l=(-50, 0, 0)), 'inout_sine')])


SLIDE = dict(foot_r=(4.0, 0, -9.0, 8, 12), foot_l=(-4.8, 0, 6.8, -26, 44))


def oomono_dash():
    """走り込み: 引きずってきた先を、滑りながら大きく払い上げる"""
    return g('oomono_dash', 7, 34, ('GR', B(-92, -38, -10, 7.6, .6)), ('CD', B(16, -30, 6, 7.8, 5.4)), ('LU', B(100, -2, 20, 4.6, 6.0)), ('R2', SLIDE), run=2.6, follow=2.4, hold=6, off=[(8, 1), (10, 0), (24, 0), (30, 1)], cam=(-.4, 4.2, -5.0), sink=5, push=-3.4, osc=.6, fade=(2, 4),
             ev=[[1.0, 'sound:sword.drag'], [6.4, 'fx:core/land_dust@root'], [9, 'fx:core/step_dust@root'], [11.4, 'fx:core/step_dust@root']])


def oomono_age():
    """打ち上げ: 地をえぐって真上へ放り上げる"""
    up = ((3.0, 28.0, -4.2), (.06, .92, .38), (9.4, 6.6, -12), (.14, .92, .36), (18, -8, -3))
    return g('oomono_age', 8, 34, ('GR', B(-88, -44, -10, 9.6, -1.0)), ('CD', B(8, -10, 0, 3.0, 4.4)), (up, B(30, 34, 4, -3.4, 3.4)), ('R', dict(foot_r=(2.8, 0, -6.0, -36, 8), foot_l=(-3.4, 0, 3.4, -50, 26))), run=2.8, follow=2.2, hold=3, cam=(6.0, 0, -2.0), sink=-3, push=-2, ev=[[4.4, 'sound:sword.drag'], [7.4, 'fx:core/land_dust@root']])


def oomono_tame_hold():
    return pose_loop('oomono_tame_hold', 18, (G['UP'], B(-14, 32, 0, 2.6, -1.4)), feet=dict(foot_r=(4.0, 0, -4.4, 0, 14), foot_l=(-4.2, 0, 5.6, -8, 40)), look=(-3, 0, 0), fade=(6, 2), sway=.6)


def oomono_tame():
    """山崩し: 溜めきった重さを踏み込みごと地へ"""
    return g('oomono_tame', 6, 46, ('UP', B(-16, 38, 0, 1.6, -1.8)), ('CD', B(6, -40, 0, 8.4, 7.4)), ('GND', B(4, -62, 0, 9.6, 8.2)), (dict(foot_r=(4.0, 0, -4.4, 0, 14), foot_l=(-4.2, 0, 5.6, -8, 40)), dict(foot_r=(4.6, 0, -11.0, 0, 14), foot_l=(-4.6, 0, 6.0, -48, 34))), s0=G['UP'], run=2.6, follow=1.3, over=.02, hold=18, cam=(-8.0, 0, 0), sink=9, push=-5, osc=.4, fade=(1, 5),
             ev=[[5.6, 'fx:core/land_dust@root'], [28, 'sound:sword.drag']])


def oomono_katsugi():
    """見得: 先を地に落とし、片手で引き起こして肩へ放り上げる"""
    c = Ken('oomono_katsugi', 30, fade=(4, 6))
    drop = st(((6.0, 11.0, -8.0), (.30, -.62, -.72), (8.4, -9.4, -13.2), (.20, -.10, -.97), (16, -20, -4)))
    swing = st(((8.6, 15.4, -4.6), (.88, -.10, -.46), (11.4, -5.4, -12.4), (.86, .20, -.46), (18, -16, -3)))
    top = st(((6.6, 25.6, -3.4), (.42, .90, -.10), (9.8, 2.8, -12.4), (.34, .94, -.04), (18, -9, -3)))
    c.blade = [(0, st(G['K']), 'linear'), (7, drop, 'in_quad'), (12, drop, 'linear'), (16.5, swing, 'inout_sine'), (20, top, 'out_quad'), (24, (st(G['K'])[0] + A(.2, -1.0, .2), *st(G['K'])[1:]), 'in_quad'), (30, st(G['K']), 'inout_sine')]
    for t, b in ((0, KB), (7, B(14, -22, 0, 4.0, 1.0)), (12, B(12, -24, -2, 4.4, .8)), (17, B(-24, -10, -8, 3.4, .2)), (20.5, B(-10, 10, -4, .8, 0)), (24.4, B(-20, -16, 6, 4.8, .2)), (30, KB)):
        c.set(t, 'inout_sine', **b)
    c.set(0, **FEET['R'], knee_r=(12,), knee_l=(12,), look=(-1, 0, 0), off=(0,), arm_l=(-14, 0, -40), forearm_l=(30, 0, 0))
    c.set(24, off=(0,))
    c.set(29, 'inout_sine', off=(1,))
    c.dense = (12, 24)
    c.ev([7, 'fx:core/step_dust@root'], [6.6, 'sound:sword.drag'], [24, 'sound:taijutsu.cloth'])
    return c.wire([(0, (-9.4, -10.4, -10.5), (-13, -18, -3), 40), (30, (-9.4, -10.4, -10.5), (-13, -18, -3), 40)])


ALL = [oomono_kamae, oomono_run, oomono_1, oomono_2, oomono_3, oomono_f1, oomono_f2, oomono_f3, oomono_b1, oomono_b2, oomono_b3, oomono_air1, oomono_air2, oomono_slam, oomono_dash, oomono_age, oomono_tame_hold, oomono_tame, oomono_katsugi]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    return out
