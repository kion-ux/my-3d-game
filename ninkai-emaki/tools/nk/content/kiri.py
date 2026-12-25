"""斬り結び・鍔迫り合い・受けられない攻めへの三つの返し（combat/clash/Kiri・Tsuba・Clash.evaded）。
二人の見え方は決め手と同じ見本で見る: python3 tools/nk/pair.py out.png kiri kiritsuyoi tsuba mikiri fumidai kara"""
from .kimete import AKI, FP_K, FP_OFF_L, G, HIZA, ORE, Y, Pair, fpw


def _both(p, keys):
    for t, base, e, k in keys:
        p.A(t, base, e, **k)
        p.V(t, base, e, **k)


HIT = dict(G, hips=(-14, 14, 0), hips_pos=(0, -4.0, -3.0), torso=(-8, 8, 0), chest=(-8, 16, 0), look=(0, 0, 0), aim_r=(-.1, .12, -1), forearm_r=(22, 0, 0), blade_r=(-.55, .8, -.35), aim_l=(-.3, .05, -1), forearm_l=(40, 0, 0), foot_l=(-2.8, 0, -7, 0, 6), foot_r=(3.6, 0, 4.6, -30, 34))
NOKE = dict(G, hips=(10, 20, 0), hips_pos=(0, -4.2, 3.0), torso=(8, 8, 0), chest=(16, 18, -4), look=(-6, 0, 0), aim_r=(.55, .75, -.1), forearm_r=(40, 0, 0), blade_r=(.5, .75, .7), aim_l=(-.8, .1, -.5), forearm_l=(40, 0, 0), foot_l=(-3.2, 0, -7.6, 12, 8), foot_r=(4.2, 0, 4.4, 0, 44))
SUBE = dict(G, hips=(-16, 26, 0), hips_pos=(0, -6.2, .6), torso=(-12, 8, 0), chest=(-12, 14, 0), look=(4, 0, 0), aim_r=(.9, -.3, .4), forearm_r=(28, 0, 0), blade_r=(.75, -.05, .75), aim_l=(-.45, -.5, -1), forearm_l=(36, 0, 0), foot_l=(-3.4, 0, -7.0, 0, 8), foot_r=(4.4, 0, 6.6, 0, 48))
VIEW_R = [(0, (.4, -2.6, -13), (6.6, -8.4, -5.6), 30), (1.6, (8.2, -3.6, -9.6), (12.6, -10, -3), -30, 'out_expo')]


def kiri():
    """斬り結び: 同じ瞬間に打ち合い、弾かれた刃に引かれて上体が反り、低く沈んで足で地を掻きながら滑る"""
    p = Pair('kiri', 22, 0, 0, names=('kiri', None))
    p.me(0, 0, 0, -1.12).me(1.5, 0, 0, -1.0).me(11, 0, 0, -2.5, ease='out_cubic').me(22, 0, 0, -2.5)
    p.foe(0, 0, 0, 1.12).foe(1.5, 0, 0, 1.0).foe(11, 0, 0, 2.5, ease='out_cubic').foe(22, 0, 0, 2.5)
    _both(p, [(0, HIT, 'linear', {}), (1.8, NOKE, 'out_expo', {}), (3.4, NOKE, 'linear', dict(chest=(19, 22, -5))), (7, SUBE, 'inout_sine', {}), (11.5, SUBE, 'out_sine', dict(hips_pos=(0, -6.8, .4), chest=(-14, 15, 0))), (22, G, 'inout_sine', {})])
    p.a.lag(blade_r=.3, aim_l=.4, forearm_l=.7)
    p.a.view('r', [*VIEW_R, (7, (8.4, -5.6, -8.8), (12.6, -11.4, -3), -50, 'inout_sine'), (12, (8.2, -6.0, -8.8), (12.6, -11.8, -3), -50), (22, *FP_K, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0], [1.4, -3.4, 1.4, 2.2, 'out_expo'], [7, 1.2, 0, -.8, 'inout_sine'], [22, 0, 0, 0, 'inout_sine']])
    return p


def kiritsuyoi():
    """三合目: 体ごと弾き飛ばされ、片手を地について長く滑る"""
    p = Pair('kiritsuyoi', 30, 0, 0, names=('kiri_tsuyoi', None))
    p.me(0, 0, 0, -1.12).me(1.5, 0, 0, -1.05).me(15, 0, 0, -5.0, ease='out_cubic').me(30, 0, 0, -5.0)
    p.foe(0, 0, 0, 1.12).foe(1.5, 0, 0, 1.05).foe(15, 0, 0, 5.0, ease='out_cubic').foe(30, 0, 0, 5.0)
    AIR = dict(NOKE, hips=(20, 24, 0), hips_pos=(0, .8, 2), torso=(12, 8, 0), chest=(20, 22, -6), look=(-12, 0, 0), aim_r=(.8, .9, .3), blade_r=(.6, .6, 1), aim_l=(-1, .6, -.2), forearm_l=(24, 0, 0), foot_l=(-3.2, 3.6, -6.4, 30, 8), foot_r=(4.2, 2.6, -1, 20, 30))
    TE = dict(SUBE, hips=(-26, 34, 0), hips_pos=(0, -7.8, .6), torso=(-20, 8, 0), chest=(-20, 6, 8), look=(6, 0, 0), aim_r=(1, .3, .6), forearm_r=(24, 0, 0), blade_r=(.7, .4, .8), aim_l=(-.55, -1, -.5), forearm_l=(4, 0, 0), foot_l=(-4.2, 0, -6.0, 0, 20), foot_r=(5.0, 0, 8.2, 0, 56))
    _both(p, [(0, HIT, 'linear', {}), (1.8, NOKE, 'out_expo', {}), (4.4, AIR, 'out_sine', {}), (7.6, TE, 'in_quad', {}), (9, TE, 'out_quad', dict(hips_pos=(0, -7.2, .6))), (16, TE, 'inout_sine', {}), (30, G, 'inout_sine', {})])
    p.a.lag(blade_r=.3, aim_l=.4, forearm_l=.7)
    p.a.view('r', [*VIEW_R, (5, (9.4, -2.6, -8.6), (13.4, -9, -2.4), -36, 'out_sine'), (8, (9.4, -4.0, -8.2), (13.2, -10, -2.4), -60, 'in_quad'), (16, (9.2, -4.6, -8.2), (13.2, -10.6, -2.4), -60), (30, *FP_K, 'inout_sine')])
    p.a.view('l', [(0, *FP_OFF_L), (5, *FP_OFF_L), (8, (-3.6, -8.8, -11), (-8.4, -13.8, -4.4), 80, 'in_quad'), (16, (-3.6, -8.8, -11), (-8.4, -13.8, -4.4), 80), (20, *FP_OFF_L, 'in_quad'), (30, *FP_OFF_L)])
    p.a.cam(rot=[[0, 0, 0, 0], [1.4, -4.4, 1.8, 3, 'out_expo'], [5, -3, 0, 4, 'out_sine'], [8, 4, 0, -1.6, 'in_quad'], [16, 1, 0, 0, 'inout_sine'], [30, 0, 0, 0]])
    return p


BEATS = (14, 24, 32)
SERI = dict(G, hips=(-16, -10, 0), hips_pos=(0, -4.6, -2.4), torso=(-10, -2, 0), chest=(-10, 0, 0), look=(4, 0, 0), aim_r=(-.18, .2, -1), forearm_r=(66, 0, 0), blade_r=(-.5, .85, -.1), aim_l=(.25, .02, -1), forearm_l=(62, 0, 0), foot_l=(-2.8, 0, -6.2, 0, 8), foot_r=(3.8, 0, 6.4, -30, 36))


def tsuba():
    """鍔迫り合い: 噛み合った刃を両手で押し合う。拍ごとに二人が体を入れる"""
    p = Pair('tsuba', 46, 0, 0, names=('tsuba', None))
    p.me(0, 0, 0, -1.12).me(46, 0, 0, -1.12)
    p.foe(0, 0, 0, 1.12).foe(46, 0, 0, 1.12)
    OSU = dict(SERI, hips=(-24, -4, 0), hips_pos=(0, -5.2, -3.0), torso=(-14, 2, 0), chest=(-14, 6, 0), look=(12, 0, 0), aim_r=(-.18, .28, -1), forearm_r=(44, 0, 0), blade_r=(-.4, .9, .05), aim_l=(.25, .08, -1), forearm_l=(42, 0, 0), foot_r=(3.8, 0, 6.4, -46, 30))
    TAME = dict(SERI, hips=(-12, -14, 0), hips_pos=(0, -5.2, -1.0), chest=(-6, -4, 0), forearm_r=(82, 0, 0), forearm_l=(76, 0, 0))
    k = [(0, HIT, 'linear', {}), (4, SERI, 'inout_sine', {})]
    for b in BEATS:
        k += [(b - 3.4, TAME, 'inout_sine', {}), (b, OSU, 'in_quad', {}), (b + 2.4, OSU, 'out_sine', dict(hips_pos=(0, -5.0, -2.8)))]
    _both(p, k + [(40, SERI, 'inout_sine', {}), (46, SERI, 'linear', {})])
    for c in (p.a, p.v):
        c.tremble(.7, 3, 44, bones=('chest', 'arm_r', 'arm_l'))
    # 刃は画面の下を横切って噛み合い、相手の顔を隠さない
    W = (-.86, .48, -.22)
    fp = [(0, *fpw((4.4, -4.6, -13), (9.4, -11.6, -6), W))]
    fl = [(0, *FP_OFF_L), (4, (-1.2, -7.4, -10.4), (-7.6, -12.4, -4), 60, 'inout_sine')]
    for b in BEATS:
        fp += [(b - 3.4, *fpw((5.2, -6.6, -10.2), (10.2, -13, -3.6), W), 'inout_sine'), (b, *fpw((4.0, -4.9, -13.4), (9.2, -11.8, -6.4), W), 'in_quad'), (b + 2.4, *fpw((4.2, -5.3, -12.8), (9.4, -12.2, -5.8), W), 'out_sine')]
        fl += [(b - 3.4, (-.4, -7.6, -9.8), (-7, -12.6, -3.6), 60, 'inout_sine'), (b, (-1, -6.6, -13), (-7.4, -11.6, -6), 60, 'in_quad'), (b + 2.4, (-.8, -7.0, -12.4), (-7.2, -12, -5.6), 60, 'out_sine')]
    p.a.view('r', fp + [(46, *fpw((4.4, -5.8, -11.4), (9.6, -12.4, -4.6), W), 'inout_sine')])
    p.a.view('l', fl + [(46, (-.6, -7.2, -11), (-7.2, -12.2, -4.8), 60, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0]] + [q for i, b in enumerate(BEATS) for q in ([b - 3.4, -.8, 0, (-1) ** i * .8, 'inout_sine'], [b, 1.6, 0, (-1) ** i * -1.4, 'in_quad'])] + [[46, 0, 0, 0, 'inout_sine']])
    return p


def tsubakachi():
    """競り勝つ: 肩で押し割り、開いた相手へ刃を返して立つ"""
    p = Pair('tsubakachi', 24, 0, 0, names=('tsuba_kachi', None))
    p.me(0, 0, 0, -1.12).me(5, 0, 0, -.5, ease='out_quad').me(24, 0, 0, -.5)
    p.foe(0, 0, 0, 1.12).foe(9, 0, 0, 2.6, ease='out_cubic').foe(24, 0, 0, 2.6)
    p.A(0, SERI).A(1.6, SERI, 'inout_sine', hips=(-10, -20, 0), hips_pos=(0, -5.4, 0), chest=(-6, -10, 0))
    p.A(3.6, SERI, 'in_quad', hips=(-20, 34, 0), hips_pos=(0, -4.8, -5.4), torso=(-10, 14, 0), chest=(-10, 34, 0), aim_r=(-.8, .1, -.8), forearm_r=(20, 0, 0), blade_r=(-.8, .6, .2), aim_l=(-.5, -.2, .3), forearm_l=(60, 0, 0), foot_l=(-2.8, 0, -8.6, 0, 6), foot_r=(3.8, 0, 4.6, -46, 26))
    p.A(9, SERI, 'out_sine', hips=(-16, 40, 0), hips_pos=(0, -5.4, -4.6), torso=(-8, 16, 0), chest=(-6, 38, 4), aim_r=(-1, .3, -.2), forearm_r=(20, 0, 0), blade_r=(-.6, .6, .7), aim_l=(-.6, -.2, .4), forearm_l=(60, 0, 0), foot_l=(-2.8, 0, -8.6, 0, 6), foot_r=(3.8, 0, 4.6, -40, 30)).A(24, G)
    N = dict(AKI, foot_l=(-3.2, 0, -5, 20, 10), foot_r=(3.4, 0, 6, 0, 30), hips_pos=(0, -3.6, 3))
    p.V(0, SERI).V(4.6, N, 'out_expo').V(14, N, 'inout_sine', chest=(10, -6, 0)).V(24, Y, 'inout_sine')
    p.a.view('r', [(0, *fpw((4.4, -5.8, -11.4), (9.6, -12.4, -4.6), (-.86, .48, -.22))), (1.6, (3, -5.6, -8.6), (9, -11, -2.6), 20, 'inout_sine'), (3.6, (-4.8, -3, -12.4), (2.6, -8.6, -5.6), 90, 'in_quad'), (9, (-5.6, -3.4, -11.6), (2, -8.8, -5.2), 96, 'out_sine'), (24, *FP_K, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0], [3.6, 1.8, 1.8, 2.6, 'in_quad'], [10, 0, 0, 0, 'out_sine'], [24, 0, 0, 0]])
    return p


def mikiri():
    """見切り: 突きを刃で叩き落とし、得物の上へ足を踏み下ろして地へ縫い付ける"""
    p = Pair('mikiri', 26, 0, 0, names=('mikiri', 'mikirare'))
    p.me(0, 0, 0, -1.3).me(4, 0, 0, -1.2, ease='out_quad').me(26, 0, 0, -1.2)
    p.foe(0, 0, 0, .7).foe(4, 0, 0, .85).foe(14, 0, 0, .85).foe(21, 0, 0, 1.3).foe(26, 0, 0, 1.3)
    p.A(0, G, hips=(-6, -20, 0), aim_r=(.5, .8, -.6), forearm_r=(50, 0, 0), blade_r=(.1, 1, .5), look=(-10, 0, 0))
    p.A(1.8, G, 'in_quad', hips=(-14, 16, 0), hips_pos=(0, -3.8, -1.6), chest=(-14, 18, 0), look=(-22, 0, 0), aim_r=(-.3, -.5, -1), forearm_r=(12, 0, 0), blade_r=(-.6, -.55, -.7), aim_l=(-.8, .1, -.3), forearm_l=(40, 0, 0), foot_r=(2.6, 3, -2, 10, 10), foot_l=(-2.8, 0, -1.4, 0, 14))
    p.A(3.2, G, 'out_quad', hips=(-6, 10, 0), hips_pos=(0, -1.6, -1), chest=(-12, 10, 0), look=(-26, 0, 0), aim_r=(.2, -.2, -1), forearm_r=(50, 0, 0), blade_r=(-.3, .4, -1), aim_l=(-1, .3, -.2), forearm_l=(30, 0, 0), foot_r=(1.6, 9, -7, 24, 4), foot_l=(-2.8, 0, -.6, 0, 16))
    F = dict(G, hips=(-22, -6, 0), hips_pos=(0, -4.4, -4.2), torso=(-12, 0, 0), chest=(-14, -4, 0), look=(-10, 0, 0), aim_r=(.9, .2, .2), forearm_r=(54, 0, 0), blade_r=(.1, .8, -.7), aim_l=(-.5, -.8, -.8), forearm_l=(40, 0, 0), foot_r=(1.0, 1.4, -10, 0, 6), foot_l=(-2.8, 0, 3.4, -36, 20))
    p.A(5, F, 'in_cubic').A(6.4, F, 'out_quad', hips_pos=(0, -3.8, -4.0)).A(14, F, 'inout_sine', aim_r=(.8, .5, .4), blade_r=(0, 1, .1)).A(26, G)
    T = dict(G, hips=(-24, 24, 0), hips_pos=(0, -5.4, -4), torso=(-14, 10, 0), chest=(-14, 26, 0), look=(6, 0, 0), aim_r=(-.05, 0, -1), forearm_r=(4, 0, 0), blade_r=(0, 0, -1), aim_l=(-.6, -.4, .6), forearm_l=(40, 0, 0), foot_l=(-2.8, 0, -8, 0, 6), foot_r=(3.4, 0, 5, -44, 26))
    p.V(0, T).V(1.8, T, 'in_quad', hips=(-34, 20, 0), chest=(-28, 24, 0), look=(-20, 0, 0), aim_r=(0, -.9, -.8), blade_r=(0, -.5, -1))
    J = dict(T, hips=(-40, 14, 0), hips_pos=(0, -6.4, -4), torso=(-24, 6, 0), chest=(-32, 16, 6), look=(-14, 0, 10), aim_r=(0, -1, -.55), forearm_r=(2, 0, 0), blade_r=(0, -.22, -1), aim_l=(-.8, -.6, .2))
    p.V(5, J, 'in_quad').V(7, J, 'inout_sine', look=(10, 0, 0)).V(10, J, 'inout_sine', hips=(-34, 18, 0), look=(0, 10, 0), aim_l=(.1, -1, -.6)).V(14, J, 'inout_sine', hips=(-32, 20, 0), look=(6, 0, 0), aim_l=(.1, -1, -.6))
    p.V(17, AKI, 'out_expo', hips=(8, 0, 0), chest=(12, 0, 0), look=(6, 0, 0)).V(26, G)
    p.a.view('r', [(0, (6, 2.6, -9), (11, -3, -3), 0), (1.8, (-1.4, -6.6, -13), (5.6, -11, -6), 60, 'in_quad'), (3.6, (4.4, -5, -10), (9.8, -10.6, -4), 20, 'inout_sine'), (6, (8, -3.4, -8.6), (12.4, -9.6, -3), -10, 'inout_sine'), (14, (7.4, -3, -8.6), (12, -9.2, -3), -10), (26, *FP_K, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0], [1.8, 2.4, 0, 1.4, 'in_quad'], [3.4, -1.6, 0, 0, 'out_sine'], [5, 4.2, 0, -1, 'in_cubic'], [8, .6, 0, 0, 'out_sine'], [26, 0, 0, 0]])
    p.mark(5, 'ji', 0, .05, -.2, 0, .5)
    return p


def fumidai():
    """踏み台: 足払いを跳び、相手の肩を踏んで後ろへ離れる"""
    p = Pair('fumidai', 26, 0, 0, names=('fumidai', 'fumare'))
    p.me(0, 0, .7, -1.3).me(4, 0, 1.1, -.75).me(7, 0, 1.0, -.8).me(12, 0, 1.4, -1.8, ease='out_quad').me(18, 0, 0, -2.9, ease='in_quad').me(26, 0, 0, -2.9)
    p.foe(0, 0, 0, .2).foe(26, 0, 0, .2)
    A0 = dict(G, footw_r=0, footw_l=0, hips=(-8, 0, 0), hips_pos=(0, 0, 0), chest=(-10, 0, 0), look=(-24, 0, 0), aim_r=(.9, .3, .3), forearm_r=(50, 0, 0), blade_r=(.6, .3, 1), aim_l=(-1, .4, 0), forearm_l=(40, 0, 0), leg_r=(96, 0, 6), shin_r=(-110, 0, 0), leg_l=(80, 0, -10), shin_l=(-120, 0, 0))
    p.A(0, A0).A(4, A0, 'out_sine', leg_r=(112, 0, 4), shin_r=(-104, 0, 0)).A(6, A0, 'in_cubic', hips=(4, 0, 0), leg_r=(58, 0, 0), shin_r=(-8, 0, 0), leg_l=(20, 0, -10), shin_l=(-90, 0, 0), chest=(-16, 0, 0), look=(-30, 0, 0))
    p.A(12, A0, 'inout_sine', hips=(16, 0, 0), chest=(6, 0, 0), look=(-14, 0, 0), leg_r=(40, 0, 6), shin_r=(-60, 0, 0), leg_l=(20, 0, -8), shin_l=(-80, 0, 0), aim_r=(.9, .7, .1), aim_l=(-.9, .7, 0))
    p.A(18, G, 'in_quad', hips=(-18, 10, 0), hips_pos=(0, -6.0, .4), chest=(-14, 6, 0), look=(4, 0, 0), aim_r=(.9, -.3, .3), forearm_r=(30, 0, 0), blade_r=(.7, .1, .7), aim_l=(-.4, -.8, -.6), forearm_l=(20, 0, 0)).A(26, G)
    S = dict(G, hips=(-28, 40, 0), hips_pos=(0, -7, 0), torso=(-14, 14, 0), chest=(-14, 30, 0), look=(4, 0, 0), aim_r=(-.8, -.7, -.5), forearm_r=(8, 0, 0), blade_r=(-1, -.1, 0), aim_l=(-.6, -.8, .4), forearm_l=(30, 0, 0))
    p.V(0, S).V(4.4, S, 'inout_sine', look=(24, 0, 0))
    F = dict(HIZA, hips=(-30, 14, 0), hips_pos=(0, -7.6, 0), torso=(-24, 4, 0), chest=(-34, 8, 14), look=(-66, 10, 20), aim_r=(.5, -1, -.6), aim_l=(-.5, -1, -.5), forearm_r=(4, 0, 0), forearm_l=(6, 0, 0))
    p.V(7, F, 'out_expo').V(9, F, 'out_quad', hips_pos=(0, -7.0, 0)).V(16, F, 'inout_sine', look=(-40, 10, 10)).V(26, Y, 'inout_sine')
    p.a.view('r', [(0, *FP_K), (5, (8.4, -6.4, -9), (12.6, -12, -3), -40, 'inout_sine'), (12, (8, -3.6, -9), (12.4, -9.4, -3), -40, 'inout_sine'), (18, (8.4, -7, -9), (12.6, -12.4, -3), -50, 'in_quad'), (26, *FP_K, 'inout_sine')])
    p.a.cam(rot=[[0, 0, 0, 0], [4, 1.4, 0, 0, 'inout_sine'], [6, 4, 0, 1.2, 'in_cubic'], [12, -2.4, 0, 0, 'out_sine'], [18, 2.6, 0, 0, 'in_quad'], [26, 0, 0, 0]])
    p.mark(6, 'te', 0, 1.2, -.1, 90, .5)
    return p


def kara():
    """空掴み: 抱え込んだ腕の中に、墨の影しか残っていない"""
    p = Pair('kara', 30, 0, 0, names=(None, 'karatsukami'))
    p.me(0, 1.6, 0, 1.4, 200).me(30, 1.6, 0, 1.4, 200)
    p.foe(0, 0, 0, .8).foe(5, 0, 0, .2, ease='out_quad').foe(12, 0, 0, -.5).foe(30, 0, 0, -.5)
    p.A(0, G).A(30, G)
    p.V(0, G, hips=(-20, 0, 0), chest=(-12, 0, 0), aim_r=(.5, .1, -1), aim_l=(-.5, .1, -1), forearm_r=(10, 0, 0), forearm_l=(10, 0, 0), blade_r=(0, .3, -1))
    p.V(2, ORE, 'in_quad', hips=(-22, 0, 0), chest=(-26, 0, 0), look=(-20, 0, 0), aim_r=(-.35, -.1, -1), aim_l=(.35, -.1, -1), forearm_r=(70, 0, 0), forearm_l=(74, 0, 0), foot_l=(-3, 0, -5.6, 0, 6))
    p.V(6, ORE, 'inout_sine', hips=(-30, 0, 0), hips_pos=(0, -3.4, -2), chest=(-30, 0, 0), look=(-40, 0, 0), aim_r=(-.1, -.6, -1), aim_l=(.1, -.6, -1), forearm_r=(70, 0, 0), forearm_l=(74, 0, 0), foot_r=(3.2, 0, -5.6, 0, 10), foot_l=(-3, .6, 4.4, -44, 6))
    p.V(12, Y, 'inout_sine', hips=(-22, 10, 0), hips_pos=(0, -4.2, -1.6), chest=(-18, 0, 0), look=(-10, 30, 0), aim_r=(.4, -.6, -.9), aim_l=(-.4, -.6, -.9), forearm_r=(50, 0, 0), forearm_l=(50, 0, 0), foot_l=(-3, 0, -5.8, 0, 6), foot_r=(3.2, 0, 3.6, -30, 20))
    p.V(19, Y, 'inout_sine', look=(4, -46, 0), chest=(-4, -20, 0)).V(30, G)
    return p


KIRI = {f.__name__: f for f in (kiri, kiritsuyoi, tsuba, tsubakachi, mikiri, fumidai, kara)}
