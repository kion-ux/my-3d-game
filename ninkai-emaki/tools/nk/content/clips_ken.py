"""刀の型「太刀」。両手で握り、腰で斬る。書き方は nk/ken.py。
構えは二つ: 抜いた後の中段（sword_kamae）と、鞘に納めた居合腰（sword_osame）。三秒打ち合わなければ納め、次の一打は抜き打ちになる。"""
from ..ken import A, AIRLEG, B, FEET, Ken, cut, norm, pose_loop, st
from .clips_move import RUN_FOOT, _s, feet as run_feet, wave

# 中段: 右足前。切っ先は相手の喉
KAMAE_S = ((2.8, 14.6, -7.8), (-.12, .44, -.89), (4.0, -8.6, -15.0), (-.21, .42, -.88), (12.0, -18.5, -4))
KAMAE = (KAMAE_S, B(8, -14, 0, 2.6, .4))
# 居合腰: 鞘は左の腰。右手は柄、左手は鯉口
SAYA_S = ((-1.6, 14.0, -8.0), (-.30, -.20, .93), (-3.4, -10.4, -13.6), (-.62, -.24, .60), (7, -19, -5))
SAYA = (SAYA_S, B(30, -22, 0, 4.0, .8))
SAYA_L = dict(aim_l=(-.02, -.78, -.42), forearm_l=(58, 0, 0), elbow_l=(30,))
FP_OUT_L = [(0, (-9, -13, -7), (-12, -20, -1), 40), (1, (-9, -13, -7), (-12, -20, -1), 40)]
HIT = [('sound:sword.swing', -1.6)]


def sword_kamae():
    return pose_loop('sword_kamae', 64, KAMAE, edge=(0, -1, 0))


def sword_osame():
    return pose_loop('sword_osame', 72, SAYA, feet='R2', off=0, free=SAYA_L, look=(-3, 0, 0), fade=(5, 5), sway=.7, eye_l=FP_OUT_L)


def _run(name, blade, body, off, free=None, eye_l=None):
    c = Ken(name, 10, 'loop', fade=(3, 4), speed=4.8)
    run_feet(c, RUN_FOOT)
    c.set(0, off=(off,), look=(-4, 0, 0))
    s = st(blade)
    for i in range(9):
        t = 10 * i / 8
        k = _s(t, 10, 2, -.30)
        c.blade.append((t, (s[0] + A(.3 * _s(t, 10, 1, .1), .7 * k, 0), s[1] + A(0, .06 * k, 0), s[2] + A(.2 * _s(t, 10, 1, .1), .5 * k, 0), s[3] + A(0, .03 * k, 0), s[4]), 'smooth'))
    wave(c, 'hips_pos', (0, -3.0, -.2), (.35, .95, .35), 2, -.19)
    wave(c, 'hips', (-18, body[0] * .3, 0), (2, 9, 3), 1, .25)
    wave(c, 'torso', (-17, body[0] * .3, 0), (0, -4, -2), 1, .22)
    wave(c, 'chest', (-17, body[0] * .4, 0), (0, -6, -2.5), 1, .20)
    c.set(0, **(free or dict(arm_l=(-50, 8, -18), forearm_l=(18, 0, 0))))
    c.ev([0, 'fx:core/step_dust@root'], [5, 'fx:core/step_dust@root'])
    return c.wire(eye_l)


RUN_L = [(0, (-9.6, -8.0, -11), (-14, -15, -4), 50), (5, (-9.2, -7.2, -11.4), (-14, -14.5, -4), 50), (10, (-9.6, -8.0, -11), (-14, -15, -4), 50)]


def sword_run():
    """抜き身で駆ける。右手一本、刃は後ろへ低く流す"""
    return _run('sword_run', ((8.8, 12.4, 1.0), (.34, -.16, .93), (9.2, -8.2, -11.6), (.80, -.30, .30), (15, -18, -3)), (-16,), 0, eye_l=RUN_L)


def sword_run_osame():
    """納めたまま駆ける。左手で鞘を押さえ、右手は柄に掛けておく"""
    return _run('sword_run_osame', SAYA_S, (26,), 0, SAYA_L, FP_OUT_L)


# ---------------------------------------------------------------- 置き場
# 一人称は画面の座標で書く: E(拳の x, y, 奥行き, 切っ先の x, y)。x は ±1.24、y は ±0.70 が画面の端、(0,0) が狙い。
# 手は低く、刃が画面を横切る。的のある真ん中を腕で塞がない
def E(sx, sy, z, tx, ty, back=False, el=None, L=17.0):
    f = A(sx * z, sy * z, -z)
    r = A(tx, ty, -1.0)
    a, b, c = r @ r, -2 * (r @ f), f @ f - L * L
    q = max(0.0, b * b - 4 * a * c) ** .5
    k = (-b - q) / (2 * a) if back else (-b + q) / (2 * a)
    return tuple(f), tuple(r * k - f), el or (f[0] * .45 + 10.5, min(-15.0, f[1] - 9.5), -4.5)


def U(sx, sy, z=14.5, el=(19, 8, -3), way=(-.12, .62, .78)):
    """頭の上へ振りかぶる一人称の置き場: 拳は画面の上の縁、刃は頭の後ろへ抜ける（反りが目の前へ垂れない）"""
    return A(sx * z, (sy + .04) * z, -z).tolist(), norm(A(*way)).tolist(), el


def Q(hand, tip, eye):
    return (hand, tip, *eye)


# 袈裟（右上 → 左下）
KESA_W = Q((6.4, 24.2, 1.0), (.16, .86, .48), E(.66, -.08, 15, 1.00, .95, el=(16, -15, -4)))
KESA_H = Q((2.9, 19.4, -10.6), (-.14, .40, -.90), E(.24, -.36, 16, -.06, .20))
KESA_F = Q((-4.4, 13.0, -8.4), (-.54, -.40, -.74), E(-.40, -.56, 15.5, -1.02, -.40))
# 逆袈裟（左下 → 右上）
GYAKU_W = Q((-5.2, 12.2, -5.0), (-.66, -.48, .58), E(-.50, -.60, 13, -1.30, -.62))
GYAKU_H = Q((1.6, 17.0, -11.8), (-.12, -.06, -.99), E(.02, -.44, 16, -.14, -.02))
GYAKU_F = Q((6.4, 24.6, -5.6), (.52, .74, -.42), E(.62, -.14, 15, .98, .66, el=(16, -15, -4)))
# 胴（右 → 左、腰の高さ）
DOU_W = Q((7.6, 16.2, 2.4), (.66, .14, .74), E(.74, -.42, 13, 1.36, -.14, el=(16, -16, -4)))
DOU_H = Q((2.4, 15.6, -11.8), (.10, -.02, -.99), E(.22, -.46, 16, .06, -.18))
DOU_F = Q((-5.6, 15.0, -7.6), (-.86, -.06, -.50), E(-.44, -.50, 15.5, -1.20, -.26))
# 左の袈裟（左上 → 右下）。腕が交わる
HIDARI_W = Q((-3.4, 24.0, -2.6), (-.30, .84, .44), E(-.56, -.16, 14, -.90, .95, el=(3, -20, -3)))
HIDARI_H = Q((.8, 19.0, -11.2), (.12, .40, -.91), E(-.06, -.38, 16, .12, .20))
HIDARI_F = Q((6.4, 12.6, -7.4), (.58, -.42, -.70), E(.52, -.56, 15, 1.08, -.40))
# 唐竹（頭上 → 臍）
KARA_W = Q((1.8, 28.4, .4), (.02, .52, .85), U(.34, .50))
KARA_V = Q((5.4, 21.0, -6.4), (.34, .92, .20), E(.86, -.10, 14, 1.16, 1.0, el=(19, -13, -4)))      # 振りかぶりへの通り道: 右の肩先を上がる。目の前を横切らない
KARA_H = Q((1.6, 19.8, -11.8), (-.02, .34, -.94), E(.10, -.36, 16, .00, .24))
KARA_F = Q((1.4, 13.4, -11.8), (-.03, -.30, -.95), E(.10, -.62, 15.5, -.01, -.30))
# 突き
TSUKI_W = Q((6.6, 16.4, 2.2), (-.10, .10, -.99), E(.62, -.54, 9.5, .08, -.06, el=(14, -15, 2)))
TSUKI_H = Q((1.2, 18.8, -13.6), (-.02, .06, -1), E(.20, -.36, 19, .01, -.06, el=(11, -16, -6)))
TSUKI_F = Q((.8, 18.8, -14.6), (-.02, .05, -1), E(.19, -.35, 20, .01, -.06, el=(11, -16, -7)))
TATE_E, YOKO_E = (0, -1, 0), (-1, -.15, 0)      # 突きの刃の向き: 縦 / 寝かせる

_cut = cut


def _neck(b):
    """体の向き B の時の、両肩の真ん中"""
    from ..anim import BONES
    from ..mathx import skeleton
    pose = {q: dict(rot=b[q]) for q in ('hips', 'torso', 'chest') if q in b}
    pose['hips']['pos'] = b.get('hips_pos', A(0, 0, 0))
    return (skeleton(BONES, pose)['chest'] @ [0, 22, 0, 1])[:3]


def on(b, s, y=.55, z=.92):
    """置き場は中段の体を基準に書いてある。沈み、踏み込んだ分だけ拳も運ぶ（腕が縮んで肘が張らない）"""
    s = st(s)
    d = _neck(b) - _neck(KAMAE[1])
    return (s[0] + A(d[0] * .8, d[1] * y, d[2] * z), *s[1:])


def put(q, z=.92):
    return (on(q[1], q[0], z=z), q[1], *q[2:])


def cut(name, h, L, W, H, F, E_, feet=('R', 'R2'), **k):
    """刀の一太刀。刃筋を立てる（刃がいつも走る向きを向く）"""
    k.setdefault('edge', 'way')
    k.setdefault('run', 1.9)
    k.setdefault('eye_l', FP_OUT_L)     # 柄を離した左手は画面の外へ
    if k.get('after'):
        k['after'] = [(q[0], on(q[2], q[1]), *q[2:]) for q in k['after']]
    return _cut(name, h, L, W if k.get('s0') is not None else put(W, .3), put(H, .75), put(F, .75), E_, feet, **k)


# ---------------------------------------------------------------- その場: 袈裟 → 逆袈裟 → 胴 → 唐竹
STEP = [4.6, 'fx:core/step_dust@root']


def sword_1():
    return cut('sword_1', 5, 18, (KESA_W, B(-58, 5, -8, 3.4, -1.2)), (KESA_H, B(10, -18, 3, 5.0, 3.2)), (KESA_F, B(50, -28, 9, 5.8, 4.2)), KAMAE, ('R', 'R2'), cam=(-1.8, 2.0, 2.4), ev=[STEP])


def sword_2():
    """返す刀。左の腰から右の肩口へ斬り上げる。左足が出る"""
    return cut('sword_2', 5, 18, (GYAKU_W, B(66, -30, 12, 6.4, 2.0)), (GYAKU_H, B(16, -14, 2, 4.4, 4.2)), (GYAKU_F, B(-34, 4, -9, 2.6, 4.4)), KAMAE, ('R2', 'L2'), prev='sword_1', cam=(2.0, -2.2, -2.2), ev=[STEP])


def sword_3():
    """胴: 上がった刃を右の腰へ巻き込み、右足を深く踏んで真横に抜く"""
    return cut('sword_3', 5, 20, (DOU_W, B(-66, -12, -4, 5.8, 1.6)), (DOU_H, B(4, -20, 4, 7.0, 4.4)), (DOU_F, B(62, -20, 9, 6.8, 5.0)), KAMAE, ('L2', 'R3'), prev='sword_2', run=2.1, follow=1.9, cam=(-.6, 3.0, 2.6), sink=1.5, ev=[STEP])


STAMP = [(0, dict(foot_l=(-3.2, 0, 5.6, -30, 30), foot_r=(2.8, 0, -7.6, 0, 6), footw_r=(1,), footw_l=(1,), leg_r=(60, 0, 4), shin_r=(-92, 0, 0), knee_r=(14,), knee_l=(14,))),
         (2.6, dict(footw_r=(1,), foot_r=(2.8, 0, -3.0, 0, 6))), (4.2, dict(footw_r=(0,)), 'inout_sine'), (6.0, dict(footw_r=(0,), leg_r=(78, 0, 6), shin_r=(-84, 0, 0), foot_l=(-3.2, 0, 5.6, -36, 28)), 'inout_sine'),
         (7.7, dict(footw_r=(1,), foot_r=(3.0, 0, -10.6, 0, 6), foot_l=(-3.6, 0, 6.2, -48, 26)), 'in_quad'), (23, dict(foot_r=(3.0, 0, -10.6, 0, 6), foot_l=(-3.6, 0, 6.2, -48, 26))), (31.5, FEET['R'], 'inout_sine')]


def sword_4():
    """締め・唐竹割り: 右足を高く上げて踏み下ろし、頭上から臍まで真っ直ぐに落とす"""
    return cut('sword_4', 8, 32, (KARA_W, B(-8, 20, 0, .6, -.6)), (KARA_H, B(2, -24, 0, 6.0, 5.6)), (KARA_F, B(3, -36, 0, 8.2, 6.4)), KAMAE, prev='sword_3', mid=[(2.0, KARA_V)], run=1.8, follow=1.3, over=.05, hold=8, sink=5, push=-2.4, cam=(-4.6, 0, 0), osc=.6, legs=STAMP,
               ev=[[8, 'fx:core/land_dust@root']], eye_l=None)


# ---------------------------------------------------------------- 前へ: 突き → 抜き胴 → 左の袈裟 → 諸手突き
def sword_f1():
    return cut('sword_f1', 5, 18, (TSUKI_W, B(-50, -6, 0, 5.0, -1.2)), (TSUKI_H, B(26, -20, 0, 5.4, 6.0)), (TSUKI_F, B(32, -24, 0, 5.8, 7.0)), KAMAE, ('R', 'R3'), run=1.7, follow=1.3, edge=(TATE_E, TATE_E), cam=(-1.0, 1.4, .8), push=-3.0, ev=[STEP])


def sword_f2():
    """引き抜いた刃をそのまま脇へ回し、踏み込んで胴を抜く"""
    return cut('sword_f2', 5, 18, (DOU_W, B(-68, -14, -4, 5.8, 2.4)), (DOU_H, B(12, -20, 5, 6.6, 5.0)), (DOU_F, B(70, -18, 11, 6.2, 5.6)), KAMAE, ('R3', 'L3'), prev='sword_f1', cam=(-.6, 3.0, 2.6))


def sword_f3():
    return cut('sword_f3', 5, 19, (HIDARI_W, B(62, 4, 9, 4.0, 3.0)), (HIDARI_H, B(8, -20, -3, 5.4, 5.0)), (HIDARI_F, B(-46, -28, -11, 6.2, 5.0)), KAMAE, ('L3', 'R3'), prev='sword_f2', cam=(-1.8, -2.4, -2.4), ev=[STEP])


def sword_f4():
    """締め: 顔の横に寝かせた刃ごと跳び込み、体ごと突き抜く"""
    w = Q((7.4, 22.6, 2.4), (-.14, -.06, -.99), E(.66, -.20, 9.0, .10, -.02, el=(17, -9, 2)))
    return cut('sword_f4', 8, 32, (w, B(-74, -4, -4, 6.8, -2.6)), (TSUKI_H, B(40, -28, 0, 6.6, 9.0)), (Q((.5, 18.2, -15.4), (0, .02, -1), E(.17, -.33, 21, .0, -.05, el=(11, -16, -8))), B(48, -32, 0, 7.0, 10.2)), KAMAE, ('R3', 'WL', dict(foot_r=(2.6, 0, -13.4, 0, 4), foot_l=(-3.2, 0, 6.6, -52, 20))), prev='sword_f3',
               run=1.7, follow=1.3, over=.03, hold=8, sink=3, push=-5, edge=(YOKO_E, YOKO_E), cam=(-2.0, 1.6, 1.0), osc=.6, ev=[[7.4, 'fx:core/land_dust@root']])


# ---------------------------------------------------------------- 後ろへ: 引き面 → 脛払い → 逆風 → 大車
def sword_b1():
    w = Q((2.6, 27.6, -.4), (.08, .62, .78), U(.35, .50))
    return cut('sword_b1', 5, 18, (w, B(-10, 14, 0, 1.6, -1.0)), (KARA_H, B(4, -16, 0, 4.2, -2.4)), (KARA_F, B(8, -26, 0, 5.4, -2.8)), KAMAE, ('R', dict(foot_r=(2.8, 0, -3.0, 0, 6), foot_l=(-3.4, 0, 8.6, -20, 36))), push=1.2, cam=(-2.8, 0, 0), eye_l=None)


def sword_b2():
    """沈んで脛を払う"""
    w = Q((-5.6, 13.0, -4.6), (-.78, -.16, .60), E(-.52, -.52, 13, -1.30, -.40))
    low = Q((2.0, 9.6, -11.2), (-.10, -.22, -.97), E(.06, -.60, 15.5, -.02, -.40))
    f = Q((6.4, 9.8, -7.0), (.70, -.20, -.68), E(.60, -.58, 14, 1.24, -.50))
    return cut('sword_b2', 5, 18, (w, B(70, -34, 8, 8.4, 0)), (low, B(12, -40, 0, 9.4, 1.6)), (f, B(-44, -36, -8, 8.8, 1.8)), KAMAE, ('R', 'WR', 'WL'), prev='sword_b1', cam=(-1.6, -2.8, -2.0), sink=4)


def sword_b3():
    """低い脇構えから天へ。相手を浮かせる"""
    w = Q((7.6, 11.6, 1.8), (.44, -.52, .73), E(.76, -.58, 12, 1.30, -.80))
    h = Q((2.2, 17.0, -11.8), (-.02, -.10, -.99), E(.14, -.46, 16, .04, -.06))
    f = Q((-1.8, 26.0, -6.4), (-.34, .88, -.34), E(-.60, -.02, 15, -.86, .86, el=(-3, -18, -4)))
    return cut('sword_b3', 5, 19, (w, B(-66, -32, -10, 7.6, 1.0)), (h, B(4, -8, 0, 3.0, 3.6)), (f, B(34, 14, 8, 1.0, 3.0)), KAMAE, ('WL', 'L2'), prev='sword_b2', cam=(3.2, 1.2, 1.0))


def sword_b4():
    """締め: 一歩退いて溜め、大きく一文字"""
    w = Q((7.6, 20.0, 3.6), (.62, .34, .71), E(.80, -.26, 12.5, 1.40, .30, el=(17, -14, -3)))
    f = Q((-6.4, 16.4, -6.2), (-.94, .02, -.34), E(-.50, -.44, 15, -1.26, -.16))
    return cut('sword_b4', 8, 32, (w, B(-84, -4, -8, 6.6, -3.4)), (DOU_H, B(10, -20, 4, 7.4, 4.6)), (f, B(82, -20, 11, 7.0, 5.0)), KAMAE, ('L2', dict(foot_l=(-3.2, 0, -5.0, 0, 6), foot_r=(3.8, 0, 8.6, -12, 44)), 'WR'), prev='sword_b3', run=1.8, follow=1.7, hold=7, off=[(8.4, 1), (10, 0), (22, 0), (28, 1)],
               cam=(-1.4, 4.2, 3.0), sink=3, osc=.7, ev=[[7.4, 'fx:core/land_dust@root']])


# ---------------------------------------------------------------- 空中・走り込み・打ち上げ・居合
AIR = [(0, dict(footw_r=(0,), footw_l=(0,), **AIRLEG)), (4, dict(leg_r=(8, 0, 10), shin_r=(-64, 0, 0), leg_l=(64, 0, -8), shin_l=(-84, 0, 0)), 'inout_sine'), (9, dict(leg_r=(-14, 0, 8), shin_r=(-44, 0, 0), leg_l=(50, 0, -10), shin_l=(-90, 0, 0)), 'inout_sine'), (16, dict(leg_r=(16, 0, 6), shin_r=(-40, 0, 0), leg_l=(34, 0, -6), shin_l=(-58, 0, 0)), 'inout_sine')]
AIR2 = [(0, dict(footw_r=(0,), footw_l=(0,), **AIRLEG)), (4, dict(leg_l=(4, 0, -10), shin_l=(-70, 0, 0), leg_r=(66, 0, 8), shin_r=(-88, 0, 0)), 'inout_sine'), (9, dict(leg_l=(-16, 0, -10), shin_l=(-46, 0, 0), leg_r=(52, 0, 10), shin_r=(-92, 0, 0)), 'inout_sine'), (16, dict(leg_l=(16, 0, -6), shin_l=(-40, 0, 0), leg_r=(34, 0, 6), shin_r=(-58, 0, 0)), 'inout_sine')]
AIR_E = (KAMAE_S, B(8, -10, 0, 0, 0))


def sword_air1():
    return cut('sword_air1', 4, 16, (KESA_W, B(-66, 8, -16, 0, 0)), (KESA_H, B(14, -20, -10, 0, 1.4)), (KESA_F, B(70, -20, -2, 0, 1.6)), AIR_E, legs=AIR, air=True, cam=(-1.4, 2.6, 3.0))


def sword_air2():
    return cut('sword_air2', 4, 16, (GYAKU_W, B(76, -26, 6, 0, 0)), (GYAKU_H, B(10, -4, 10, 0, 1.4)), (GYAKU_F, B(-54, 14, 16, 0, 1.0)), AIR_E, prev='sword_air1', legs=AIR2, air=True, cam=(1.6, -2.6, -3.0), turns=dict(spin=[(0, 0), (1.6, 0), (4.4, -360, 'inout_sine'), (5, -360)]), run=2.2)


def sword_slam():
    """前へ一回り宙を返り、刃を落とす"""
    return cut('sword_slam', 5, 24, (KARA_W, B(-6, 20, 0, -2.0, 0)), (KARA_H, B(4, -40, 0, 0, 2.0)), (KARA_F, B(2, -50, 0, 2.0, 2.4)), AIR_E, prev='sword_air2', run=2.2, follow=1.2, over=.03, hold=6, air=True, cam=(-6.0, 0, 0), push=-2.4,
               turns=dict(flip=[(0, 0), (1.0, 0), (4.6, 360, 'inout_sine'), (5, 360)]),
               legs=[(0, dict(footw_r=(0,), footw_l=(0,), **AIRLEG)), (2.6, dict(leg_r=(84, 0, 6), shin_r=(-112, 0, 0), leg_l=(92, 0, -6), shin_l=(-118, 0, 0)), 'inout_sine'), (5, dict(leg_r=(-6, 0, 8), shin_r=(-54, 0, 0), leg_l=(66, 0, -8), shin_l=(-70, 0, 0)), 'smooth'), (14, dict(leg_r=(-10, 0, 8), shin_r=(-60, 0, 0), leg_l=(60, 0, -8), shin_l=(-74, 0, 0))), (24, dict(leg_r=(10, 0, 6), shin_r=(-40, 0, 0), leg_l=(30, 0, -6), shin_l=(-50, 0, 0)), 'inout_sine')], eye_l=None)


SLIDE = dict(foot_r=(3.4, 0, -9.6, 8, 8), foot_l=(-4.2, 0, 6.8, -30, 40))


def sword_dash():
    """走り込み: 低く沈んだまま胴を抜き、斬った先で滑って止まる"""
    return cut('sword_dash', 5, 26, (DOU_W, B(-64, -34, -6, 6.4, 1.0)), (DOU_H, B(16, -34, 6, 8.0, 5.0)), (DOU_F, B(86, -26, 14, 8.2, 5.6)), KAMAE, ('R2', SLIDE), run=2.0, follow=2.0, hold=5, off=[(5.4, 1), (7, 0), (17, 0), (23, 1)], cam=(-.6, 3.6, 4.6), sink=5, push=-3, osc=.6, fade=(2, 4),
               ev=[[4.4, 'fx:core/step_dust@root'], [7, 'fx:core/step_dust@root'], [9.4, 'fx:core/step_dust@root']])


AGE_W = Q((7.6, 11.6, 1.8), (.44, -.52, .73), E(.76, -.58, 12, 1.30, -.80))
AGE_H = Q((2.2, 17.0, -11.8), (-.02, -.10, -.99), E(.14, -.46, 16, .04, -.06))
AGE_F = Q((-1.8, 26.0, -6.4), (-.34, .88, -.34), E(-.60, -.02, 15, -.86, .86, el=(-3, -18, -4)))


def sword_age():
    """打ち上げ: 地をかすめて天へ。体ごと伸び上がる"""
    return cut('sword_age', 5, 24, (AGE_W, B(-72, -36, -8, 8.4, -.6)), (AGE_H, B(8, 2, 0, .4, 4.0)), (AGE_F, B(30, 26, 4, -2.6, 3.4)), KAMAE, ('R', dict(foot_r=(2.6, 0, -6.2, -34, 6), foot_l=(-3.2, 0, 3.0, -48, 24))), run=2.0, follow=1.8, hold=2, cam=(5.0, 0, 1.6), sink=-3, ev=[[4.4, 'fx:core/step_dust@root']])


FREE_SAYA = dict(aim_l=(-.42, -.62, .40), forearm_l=(70, 0, 0), elbow_l=(20,))
# 抜き付け: 左の腰から前へ走り、右へ抜ける。一人称は左下の鯉口から、刃が的の胸を横切る
NUKI_M = Q((1.0, 17.4, -10.8), (-.70, .02, -.71), E(-.10, -.46, 14.5, -.80, -.30))
NUKI_H = Q((4.6, 18.6, -12.4), (.06, .06, -1), E(.24, -.36, 16, -.06, -.06))
NUKI_F = Q((10.4, 20.4, -3.4), (.86, .20, -.18), E(.66, -.22, 15, 1.20, .02, el=(17, -15, -4)))


def sword_iai():
    """抜き打ち: 鞘を引きながら抜き、左から右へ一閃。抜いた刃がそのまま右上へ抜ける"""
    return cut('sword_iai', 5, 22, (SAYA_S, B(52, -30, 6, 6.2, 1.0)), (NUKI_H, B(-6, -20, 0, 6.0, 4.8)), (NUKI_F, B(-52, -14, -10, 5.4, 5.2)), KAMAE, ('R2', 'R3'), s0=SAYA_S, body0=SAYA[1], run=1.7, mid=[(4.2, NUKI_M)], follow=1.8, hold=2, free=FREE_SAYA, off=[(0, 0), (13, 0), (19, 1)],
               cam=(.4, -3.8, -3.0), push=-2.4, fade=(1, 4), ev=[[3.2, 'sound:sword.draw'], [4.4, 'fx:core/step_dust@root']])


def sword_tame_hold():
    """溜め: 鞘に納めたまま深く沈む。震えるほど張りつめる"""
    s = ((-2.4, 13.4, -7.0), (-.34, -.16, .93), (-4.2, -10.8, -13.0), (-.66, -.20, .56), (6, -20, -5))
    return pose_loop('sword_tame_hold', 20, (s, B(56, -34, 8, 7.0, .4)), feet='R2', off=0, free=SAYA_L, look=(-2, 0, 0), fade=(4, 2), sway=.45, eye_l=FP_OUT_L)


TAME_S = ((-2.4, 13.4, -7.0), (-.34, -.16, .93), (-4.2, -10.8, -13.0), (-.66, -.20, .56), (6, -20, -5))


def sword_tame():
    """溜め居合・一文字: 大きく踏み込み、真横に抜き払う。残心は長い"""
    end = Q((11.4, 18.4, -1.0), (.94, .06, .34), E(.74, -.30, 14.5, 1.40, -.02, el=(17, -16, -4)))
    return cut('sword_tame', 5, 36, (TAME_S, B(62, -36, 8, 7.4, .6)), (NUKI_H, B(-14, -24, 0, 7.4, 7.0)), (end, B(-78, -20, -10, 6.8, 7.6)), KAMAE, ('R2', dict(foot_r=(2.8, 0, -12.6, 0, 4), foot_l=(-3.4, 0, 6.2, -48, 24))), s0=SAYA_S, run=1.6, mid=[(4.3, NUKI_M)], follow=1.9, hold=10,
               free=FREE_SAYA, off=[(0, 0), (24, 0), (32, 1)], cam=(.6, -5.0, -4.0), push=-4, sink=3, osc=.6, fade=(1, 5), ev=[[3.2, 'sound:sword.draw'], [4.2, 'fx:core/land_dust@root']])


def sword_noutou():
    """見得: 刃を払い、くるりと返して鞘に納める"""
    c = Ken('sword_noutou', 38, fade=(5, 5))
    K = st(KAMAE_S)
    side = st(((9.4, 16.4, -5.6), (.72, .04, -.69), (11.0, -5.0, -13.0), (.62, .10, -.78), (17, -16, -3)))
    down = st(((9.8, 12.4, -4.2), (.56, -.62, -.55), (11.6, -8.0, -12.4), (.66, -.50, -.56), (17, -18, -3)))
    turn = st(((2.6, 17.4, -10.6), (-.10, .90, -.42), (2.6, -5.8, -15.4), (-.20, .94, -.28), (12, -17, -4)))
    koi = st(((-1.4, 17.6, -11.4), (-.52, .30, .80), (-1.6, -5.8, -15.0), (-.90, .30, .32), (9, -17, -5)))
    slot = st(((.6, 15.8, -13.4), (-.32, -.06, .95), (-.6, -8.4, -16.4), (-.70, -.06, .62), (9, -18, -6)))
    S_ = st(SAYA_S)
    c.blade = [(0, K, 'linear'), (5, side, 'inout_sine'), (7.4, down, 'in_quad'), (10.5, down, 'linear'), (16, turn, 'inout_sine'), (20.5, koi, 'inout_sine'), (25, slot, 'inout_sine'), (31, (S_[0] + A(.4, .2, -.9), S_[1], S_[2] + A(.4, .3, -.6), S_[3], S_[4]), 'inout_sine'), (33, S_, 'in_quad'), (38, S_, 'linear')]
    for t, b in ((0, KAMAE[1]), (5, B(-16, -4, 0, 2.6, .4)), (7.8, B(-22, -10, -4, 3.4, .4)), (11, B(-18, -8, -3, 3.0, .4)), (17, B(8, -4, 0, 2.0, .4)), (22, B(24, -8, 0, 2.2, .6)), (31, B(28, -12, 0, 2.8, .6)), (33.4, B(30, -20, 0, 3.8, .8)), (38, SAYA[1])):
        c.set(t, 'inout_sine', **b)
    c.set(0, **FEET['R'], knee_r=(12,), knee_l=(12,), look=(-1, 0, 0), off=(1,), aim_l=(-.3, -.8, -.4), forearm_l=(60, 0, 0), elbow_l=(20,))
    c.set(3, off=(.0,))
    c.set(17, 'inout_sine', aim_l=(-.24, -.72, -.44), look=(-8, 12, 0))
    c.set(27, 'inout_sine', look=(-10, 14, 0))
    c.set(38, 'inout_sine', look=(-3, 0, 0), **SAYA_L)
    c.set(26, **FEET['R'])
    c.set(34, 'inout_sine', **FEET['R2'])
    from ..ken import lift
    lift(c)
    c.ev([5.6, 'sound:sword.swing'], [33, 'sound:sword.sheath'])
    c.view('l', [(0, (-9, -13, -7), (-12, -20, -1), 40), (18, (-9, -13, -7), (-12, -20, -1), 40), (23, (-6.2, -9.6, -13.5), (-11, -18, -4), 40, 'inout_sine'), (34, (-6.8, -11.2, -12.5), (-12, -19, -4), 40, 'inout_sine'), (38, (-9, -13, -7), (-12, -20, -1), 40)])
    return c.wire()


def sword_nuki():
    """手に取った時: 柄に手を掛け、鯉口を切る"""
    c = Ken('sword_nuki', 18, fade=(3, 5))
    S_ = st(SAYA_S)
    far = st(((3.6, 15.4, -7.4), (-.10, .10, -.99), (6.4, -10.6, -12.4), (-.40, .20, -.86), (13, -20, -4)))
    c.blade = [(0, far, 'linear'), (5, S_, 'inout_sine'), (9, (S_[0] + A(.2, .1, -.8), *S_[1:]), 'inout_sine'), (11, S_, 'in_quad'), (18, S_, 'linear')]
    for t, b in ((0, B(0, -8, 0, 2, .2)), (6, B(26, -14, 0, 3, .6)), (11, SAYA[1]), (18, SAYA[1])):
        c.set(t, 'inout_sine', **b)
    c.set(0, **FEET['R'], knee_r=(12,), knee_l=(12,), look=(-1, 0, 0), off=(0,), **SAYA_L)
    c.set(5, **FEET['R'])
    c.set(10, 'inout_sine', **FEET['R2'])
    from ..ken import lift
    lift(c)
    c.osc = (9.4, .7)
    c.ev([9, 'sound:sword.koiguchi'])
    return c.wire(FP_OUT_L)


ALL = [sword_kamae, sword_osame, sword_run, sword_run_osame, sword_1, sword_2, sword_3, sword_4, sword_f1, sword_f2, sword_f3, sword_f4, sword_b1, sword_b2, sword_b3, sword_b4, sword_air1, sword_air2, sword_slam, sword_dash, sword_age, sword_iai, sword_tame_hold, sword_tame, sword_noutou, sword_nuki]


def clips():
    out = {}
    for f in ALL:
        c = f()
        out[c.path] = c
    return out
