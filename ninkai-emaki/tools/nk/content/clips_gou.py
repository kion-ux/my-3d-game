"""素手の型「剛」（docs/MOTION.md 一・二）。その場 / 前へ / 後ろへ の三つの連撃と、空中・走り込み・打ち上げ・溜め。

作り方の決まり
- 当たりは h tick。連撃の途中の手は h=6（間隔10 − 止め2 − 流れ2）、締めは h=8。
- 0 tick はもう溜めの途中。前の手の行き過ぎから 3 tick で溶けて、そのまま深くなり、2 tick で打ち、行き過ぎて、揺れて収まる。
- 力は 足 → 腰 → 胴 → 胸 → 肩 → 肘 の順に遅れて走る（LAG）。書くのは W(溜め) H(当たり) だけでよい。行き過ぎは自動。
- 蹴り足は kick(腿の向き・モデル座標) + kickx(膝の蝶番の軸) + shin(曲げ)。footw_r=0 の間だけ効く。
- 腕は aim(肩から手首への向き・モデル座標) + forearm(曲げ) + elbow(肘の張り) で書く。顔は look で相手を見続ける。
"""
import math

import numpy as np

from ..anim import _align, Clip
from ..mathx import euler, to_euler
from .poses import FP_L, FP_R

# 構え: 左足前。膝を曲げ、拳は頬の高さ
G = dict(hips=(-4, -24, 0), hips_pos=(0, -2.4, .4), torso=(-5, -6, 0), chest=(-7, -8, 0), look=(0, 0, 0),
         aim_r=(.10, .06, -.72), forearm_r=(106, 0, 0), elbow_r=(4,), aim_l=(-.02, .16, -.95), forearm_l=(78, 0, 0), elbow_l=(6,), arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0),
         foot_r=(3.2, 0, 5.2, -14, 42), foot_l=(-2.6, 0, -4.4, 0, 6), knee_r=(14,), knee_l=(10,), footw_r=(1,), footw_l=(1,),
         leg_r=(0, 0, 4), shin_r=(-20, 0, 0), leg_l=(0, 0, -4), shin_l=(-20, 0, 0))
# 締めの後に戻る先
LAG = dict(hips=0, hips_pos=0, torso=.35, chest=.7, look=.3, aim_r=1.0, aim_l=1.0, arm_r_pos=1.0, arm_l_pos=1.0, elbow_r=1.0, elbow_l=1.0, forearm_r=1.4, forearm_l=1.4,
           kick_r=.7, kick_l=.7, kickx_r=.2, kickx_l=.2, leg_r=.7, leg_l=.7, shin_r=1.4, shin_l=1.4, ankle_r=1.5, ankle_l=1.5, foot_r=-.2, foot_l=-.2, footw_r=-.4, footw_l=-.4, knee_r=0, knee_l=0)
OVER = dict(hips=.12, hips_pos=.10, torso=.16, chest=.18, aim_r=.10, aim_l=.10, arm_r_pos=.15, arm_l_pos=.15, leg_r=.08, leg_l=.08, kick_r=.10, kick_l=.10)


# 連撃の一つ前の手。足は前の手が置いた所から歩き出す（つなぎ目で床を滑らせない）
PREV = dict(combo_2='combo_1', combo_3='combo_2', combo_4='combo_3', combo_5='combo_4', combo_f2='combo_f1', combo_f3='combo_f2', combo_f4='combo_f3', combo_b2='combo_b1', combo_b3='combo_b2', combo_b4='combo_b3')
FEET = {}


def swing(name, W, H, h=6, L=None, S=None, O=None, A=None, E=None, lag=None, over=1.0, run=1.7, via=(), hold=3.0, osc=1.0, air=False, fade=(3, 4), limb=None):
    """W=溜め H=当たり O=行き過ぎ(差分) A=収まり(差分) S=0tick(差分。省くと W の6割) E=最後の姿勢(差分)
    limb: 打つ手足。'arm_r' 'arm_l' 'leg_r' 'leg_l'。そのひと続きだけ最後に着き、ほかは胸と同じ早さで動く"""
    L = L or h + 13
    c = Clip('player/' + name, L, mask='full', fade=fade, step=.25, air=air)
    w, H_ = {**G, **W}, {**G, **W, **H}
    s = {k: np.atleast_1d(np.asarray(G[k], float)) * .4 + np.atleast_1d(np.asarray(w[k], float)) * .6 for k in G} if S is None else {**w, **S}
    for q, v in FEET.get(PREV.get(name), {}).items():
        s['foot_' + q], s['footw_' + q] = v, (1,)
    done = {**H_, **(A or {})}
    FEET[name] = {q: done['foot_' + q] for q in 'rl' if float(np.atleast_1d(H_['footw_' + q])[0]) > .5}
    e = {**G, **(E or {})}
    lags = {**LAG, **(lag or {})}
    if limb:
        for k in ('aim', 'forearm', 'elbow', 'leg', 'kick', 'shin', 'ankle'):
            for q in 'rl':
                n = f'{k}_{q}'
                if n in lags and not (limb[-1] == q and (limb[:3] == 'arm') == (k in ('aim', 'forearm', 'elbow'))) and n not in (lag or {}):
                    lags[n] = .8
        lags.setdefault('arm_%s_pos' % limb[-1], 1.0)
    vk = {}
    for t, d in via:
        for k, v in d.items():
            vk.setdefault(k, []).append((t, v))
    names = {*w, *H_, *s, *e, *(O or {}), *(A or {}), *vk}
    f = lambda v: np.atleast_1d(np.asarray(v, float))
    for k in names:
        base = next(f(d[k]) for d in (w, H_, s, e, O or {}, A or {}) if k in d) if any(k in d for d in (w, H_, s, e, O or {}, A or {})) else f(vk[k][0][1])
        g = lambda d, z: f(d[k]) if d and k in d else z
        a, b = g(w, base), g(H_, base)
        end = h - 1.5 + min(1.5, lags.get(k, .8))
        t0 = max(.6, end - run - (.25 if k in ('hips', 'hips_pos') else 0))
        o = g(O, b + (b - a) * OVER.get(k, 0) * over)
        q = g(A, b * .75 + o * .25)
        c.set(0, **{k: g(s, a)})
        if k[:4] == 'foot' and k[4] == '_':
            t0, end = max(.4, end - run - .8), end - .2         # 足は先に出て、当たりの前に着く
        c.set(t0, 'out_sine', **{k: a})
        inner = [(t, v) for t, v in vk.get(k, []) if t0 < t < end]
        for t, v in inner:
            c.set(t, 'smooth', **{k: v})
        c.set(end, 'in_quad' if not inner else 'smooth', **{k: b})
        for t, v in vk.get(k, []):
            if t >= end:
                c.set(t, 'inout_sine', **{k: v})
        c.set(end + 1.3, 'out_quad', **{k: o})
        c.set(end + 1.3 + hold, 'inout_sine', **{k: q})
        c.set(L, 'inout_sine', **{k: g(e, base)})
    kicks(c)
    if osc:
        ring(c, h, L, osc)
    lift(c)
    c.ev([h, 'hit'])
    return c


def kicks(c):
    """kick_r / kick_l を脚の角度に直す"""
    for q in 'rl':
        if 'kick_' + q not in c.ch:
            continue
        near = {}

        def f(t, v, q=q, near=near):
            d, x = v.pop('kick_' + q), v.pop('kickx_' + q, np.array([1.0, 0, 0]))
            g = near.get(round(t - .25, 2), near.get('last', np.array([60.0, 0, 0])))
            v['leg_' + q] = near[round(t, 2)] = near['last'] = to_euler(euler(v['hips']).T @ _align(np.array([0, -1.0, 0]), d, x), g)
        c.add(f)


def ring(c, h, L, amp):
    """打った後の揺れ（周期7tick、2往復）と、残心の息"""
    def f(t, v):
        x = t - h - 1.2
        if x <= 0:
            return
        out = max(0.0, min(1.0, (L - t) / 4))
        q = lambda d: 0 if x < d else math.exp(-(x - d) * .28) * math.sin((x - d) * 2 * math.pi / 7) * out * amp
        br = (.5 - .5 * math.cos(x * .36)) * out * amp
        for k, d in (('hips_pos', (0, -.7 * q(0) + .3 * br, .3 * q(0))), ('torso', (-2.2 * q(.4) + .8 * br, 1.2 * q(.4), 0)), ('chest', (-3.4 * q(.8) + 2.0 * br, 2.4 * q(.8), 0))):
            v[k] = v[k] + np.array(d)
        for s, d in (('r', 1.3), ('l', 1.7)):
            v['aim_' + s] = v['aim_' + s] + np.array([0, .06 * q(d) + .02 * br, 0])
            v['forearm_' + s] = v['forearm_' + s] + np.array([5 * q(d + .5) + 2 * br, 0, 0])
    c.add(f)


def lift(c):
    """足を置き直す間だけ浮かせる（床を滑らせない）"""
    for s in 'rl':
        q = sorted(c.ch['foot_' + s], key=lambda k: k[0])

        def f(t, v, q=q, k='foot_' + s):
            for a, b in zip(q, q[1:]):
                d = math.hypot(b[1][0] - a[1][0], b[1][2] - a[1][2])
                if a[0] < t < b[0] and d > .8 and a[1][1] < .3 and b[1][1] < .3:
                    p = v[k] - a[1]
                    u = min(1, math.hypot(p[0], p[2]) / d)
                    v[k] = v[k] + np.array([0, min(1.8, d * .4) * 4 * u * (1 - u), 0, 0, 0])
        c.add(f)


# ---------------------------------------------------------------- 一人称
# (手首, 肘, ひねり)。拳は溜めで画面の外まで引かれ、打ちで中央へ走る。x は右手で書き、左手は裏返す
OUT = ((12.5, -9.5, -3.0), (15, -15, 5), 50)
FPS = dict(
    guard=((5.6, -4.8, -11.5), (9.5, -12, -3.5), 40),
    chuudan=((7.6, -7.4, -9.0), (11, -14, -2), 40),
    zuki=((.4, -1.7, -17.0), (5.2, -8.0, -5.5), 88), zuki_o=((.1, -1.5, -18.4), (4.8, -7.4, -6.8), 92),
    kagi_w=((14.5, -3.2, -5.5), (17, -8, 2), 70), kagi_m=((10.0, -1.2, -13.5), (15.5, -4.5, -5), 80), kagi=((-1.2, -1.0, -15.0), (8.5, -3.2, -8.5), 90), kagi_o=((-6.5, -1.6, -12.5), (3.5, -4.2, -9.5), 92),
    ura_w=((-8.0, -4.6, -8.5), (-.5, -8.0, -4.0), 60), ura=((-1.0, -1.4, -16.0), (6.5, -5.5, -6.5), 170), ura_o=((9.5, -2.2, -12.5), (13.5, -7.5, -3.5), 176),
    age_w=((6.5, -13.0, -8.0), (9.5, -19, -2), -60), age=((1.2, 1.6, -14.0), (4.8, -8.0, -9.0), -80), age_o=((.6, 6.5, -11.5), (4.2, -5.0, -9.5), -80),
    furi_w=((10.6, 5.6, -11.0), (16.0, -4.5, -3.5), 0), furi=((2.0, -5.6, -14.0), (6.8, 2.6, -5.5), 0), furi_o=((2.4, -8.6, -13.0), (7.6, -2.0, -4.0), 0),
    tei_w=((4.4, -8.2, -7.5), (9, -13, -1), -40), tei=((2.6, -2.8, -16.0), (7, -9.0, -6.5), 4), tei_o=((2.6, -2.6, -17.2), (6.8, -8.6, -7.8), 4),
    hiku_w=((3.4, -.6, -15.5), (8, -7, -6), 60), hiku=((7.0, -10.5, -7.5), (11, -16, -1), 40),
    hiraki=((13.0, -5.6, -9.0), (17, -11, -3), 70), out=OUT)


def fp(c, h, L, r=('chuudan', 'zuki', 'zuki_o'), l=('guard', 'out', 'out'), cam=(-2.2, 0, 0), sink=0.0, push=-1.6, hold=3.2, mid=None, br=None):
    """r / l = (溜め, 当たり, 行き過ぎ)。cam=当たりで振れる向き(上下, 左右, 傾き)。sink=沈み(px)"""
    for q, (a, b, o) in (('r', r), ('l', l)):
        m = 1 if q == 'r' else -1
        X = lambda n: tuple((v[0] * m, v[1], v[2]) if isinstance(v, tuple) else v for v in FPS[n])
        g = X('guard')
        lead = 1.9 if b not in ('out', 'hiku', 'hiraki') else 2.4
        k = [(0, *tuple(tuple(np.array(u) * .45 + np.array(v) * .55) if isinstance(u, tuple) else u * .45 + v * .55 for u, v in zip(g, X(a))), 'linear'), (h - lead, *X(a), 'out_sine')]
        if mid and q in mid:
            k.append((h - .75, *X(mid[q]), 'in_quad'))
        k += [(h, *X(b), 'in_quad' if not (mid and q in mid) else 'linear'), (h + 1.3, *X(o), 'out_quad'), (h + 1.3 + hold, *X(o), 'linear')]
        if br:
            (gx, gy, gz), (ex, ey, ez), gr = g
            k += [(br + 5, (gx * 1.12, gy - 1.6, gz + 1.8), (ex * 1.1, ey - 1.6, ez + 1.8), gr + 30, 'inout_sine'), (br + 7.6, (gx * .92, gy - 3.4, gz - 2.2), (ex, ey - 2.6, ez - 1.6), gr + 44, 'inout_sine')]
        k.append((L - 1, *g, 'inout_sine'))
        c.view(q, k)
    x, y, z = cam
    sigh = [[br + 5, 1.3, 0, 0, 'inout_sine'], [br + 7.8, -1.5, 0, 0, 'inout_sine']] if br else []
    c.cam(rot=[[0, 0, 0, 0], [h - 1.9, -x * .55, -y * .6, -z * .5, 'inout_sine'], [h, x, y, z, 'in_quad'], [h + 1.6, x * .6, y * .5, z * .5, 'out_sine'], [h + 6, 0, 0, 0, 'inout_sine'], *sigh, [L, 0, 0, 0, 'inout_sine']],
          pos=[[0, 0, 0, 0], [h - 1.9, 0, sink * .3, -push * .5, 'inout_sine'], [h, 0, -sink, push, 'in_quad'], [h + 2 + hold, 0, -sink * .8, push * .5, 'out_sine'], [L, 0, 0, 0, 'inout_sine']])
    return c


def breath(c, t, last=0):
    """締めの後の一拍: 深く吸って伸び上がり、鋭く吐いて拳を沈め、構え直す。t=吸い始め"""
    IN = dict(hips_pos=(0, -.9, last), torso=(3, 0, 0), chest=(10, 0, 0), aim_r=(.42, -.62, -.34), aim_l=(-.42, -.62, -.34), forearm_r=(92, 0, 0), forearm_l=(92, 0, 0), elbow_r=(24,), elbow_l=(24,))
    EX = dict(hips_pos=(0, -4.0, last), torso=(-9, 0, 0), chest=(-13, 0, 0), aim_r=(.20, -.58, -.70), aim_l=(-.20, -.58, -.70), forearm_r=(58, 0, 0), forearm_l=(58, 0, 0), elbow_r=(16,), elbow_l=(16,))
    c.set(t + 5.0, 'inout_sine', **IN)
    c.set(t + 7.6, 'inout_sine', **EX)
    c.set(t + 9.6, 'out_sine', **{**EX, 'hips_pos': (0, -3.5, last), 'chest': (-11, 0, 0)})
    c.ev([t + 5.6, 'sound:taijutsu.breath'], [t + 6.0, 'fx:melee/breath@mouth'])
    return c


GUARD_R = dict(aim_r=(.12, .14, -.74), forearm_r=(112, 0, 0), elbow_r=(6,))
GUARD_L = dict(aim_l=(-.12, .14, -.74), forearm_l=(112, 0, 0), elbow_l=(6,))
HIKITE_R = dict(aim_r=(.34, -.60, .52), forearm_r=(102, 0, 0), elbow_r=(0,))
HIKITE_L = dict(aim_l=(-.34, -.60, .52), forearm_l=(102, 0, 0), elbow_l=(0,))


# ---------------------------------------------------------------- その場
def combo_1():
    """右の直突き。後ろ足のかかとが浮き、腰が切れ、肩ごと前へ送り込む。"""
    W = dict(hips=(2, -52, 2), hips_pos=(.6, -3.4, 2.4), torso=(-2, -14, 2), chest=(-2, -14, 4), **HIKITE_R, aim_l=(.02, .12, -1), forearm_l=(34, 0, 0), elbow_l=(20,), arm_r_pos=(0, 0, 1.6), arm_l_pos=(0, 0, -1),
             foot_r=(3.4, 0, 6.0, 0, 48), foot_l=(-2.6, 0, -4.0, 6, 6), knee_r=(20,))
    H = dict(hips=(-12, 38, 0), hips_pos=(-.4, -4.2, -3.6), torso=(-9, 14, 0), chest=(-8, 26, -2), aim_r=(-.03, .03, -1), forearm_r=(2, 0, 0), elbow_r=(10,), **HIKITE_L, arm_r_pos=(-.5, .3, -3.0), arm_l_pos=(0, 0, 1),
             foot_l=(-2.8, 0, -8.2, 0, 4), foot_r=(2.8, 0, 5.4, -40, 18), knee_r=(2,), knee_l=(6,))
    c = swing('combo_1', W, H, limb='arm_r')
    return fp(c, 6, c.length)


def combo_2():
    """左の鉤突き。前の手の捻りをそのまま溜めに使い、肘を張って真横から薙ぐ。"""
    W = dict(hips=(-6, 54, -4), hips_pos=(-.8, -4.4, -2.0), torso=(-8, 18, -4), chest=(-4, 26, -8), aim_l=(-.80, -.18, .34), forearm_l=(84, 0, 0), elbow_l=(38,), **GUARD_R, arm_l_pos=(-.3, 0, 1.4),
             foot_l=(-2.8, 0, -7.4, 0, 10), foot_r=(2.8, 0, 5.0, -30, 22), knee_l=(16,))
    H = dict(hips=(-4, -40, 6), hips_pos=(.8, -2.8, -3.6), torso=(-4, -18, 6), chest=(-2, -34, 10), aim_l=(.34, .16, -.92), forearm_l=(80, 0, 0), elbow_l=(88,), arm_l_pos=(.8, .8, -1.8),
             aim_r=(.14, .14, -.7), forearm_r=(112, 0, 0), foot_l=(-3.0, 0, -7.0, -26, -52), foot_r=(3.6, 0, 4.4, 0, 52), knee_l=(-8,), knee_r=(18,))
    c = swing('combo_2', W, H, limb='arm_l', over=1.5)
    return fp(c, 6, c.length, r=('guard', 'chuudan', 'chuudan'), l=('kagi_w', 'kagi', 'kagi_o'), mid=dict(l='kagi_m'), cam=(-.4, -3.2, -1.8))


def combo_3():
    """回し裏拳。鉤突きの勢いのまま右へ一回り。腕が遅れて鞭のように走る。"""
    W = dict(hips=(-8, -96, 6), hips_pos=(.4, -4.6, -1.6), torso=(-8, -22, 0), chest=(-10, -30, 0), aim_r=(-.75, .02, -.35), forearm_r=(118, 0, 0), elbow_r=(60,), aim_l=(.5, .1, -.2), forearm_l=(120, 0, 0), elbow_l=(30,), look=(0, -40, 0),
             foot_l=(-1.6, 0, -4.6, 0, -70), foot_r=(2.6, 1.2, 4.2, -20, 70), knee_r=(10,), knee_l=(10,))
    H = dict(hips=(-2, -278, -8), hips_pos=(-.4, -2.4, -3.2), torso=(-2, 4, -4), chest=(0, 6, -8), aim_r=(.10, .22, -1), forearm_r=(5, 0, 0), elbow_r=(-70,), aim_l=(-.35, -.2, .9), forearm_l=(70, 0, 0), elbow_l=(30,), look=(0, 0, 0), arm_r_pos=(1.2, .4, 0),
             foot_l=(1.6, 0, 3.4, 0, -128), foot_r=(-1.4, 0, -6.6, 0, 58), knee_r=(6,), knee_l=(6,))
    A = dict(hips=(-6, -316, 0), chest=(-6, -4, -2), torso=(-6, -4, 0), aim_r=(.85, .1, -.55), forearm_r=(24, 0, 0))
    E = dict(hips=(-4, -360 + 24, 0), foot_r=(2.6, 0, -4.4, 0, 6), foot_l=(-3.2, 0, 5.2, -14, 42), torso=(-5, 6, 0), chest=(-7, 8, 0), aim_l=(-.10, .06, -.72), forearm_l=(106, 0, 0), aim_r=(.02, .16, -.95), forearm_r=(78, 0, 0))
    c = swing('combo_3', W, H, S=dict(hips=(-6, -62, 4), look=(0, -8, 0), foot_r=(3.4, 0, 4.6, 0, 56), foot_l=(-2.6, 0, -6.0, 0, -50)), A=A, E=E, limb='arm_r', run=2.4, lag=dict(look=-.5),
              via=[(4.2, dict(foot_r=(-3.2, 2.4, .6, -10, 64), aim_r=(-.3, .05, .9)))], O=dict(hips=(-4, -300, -6), aim_r=(.55, .22, -.8)))
    return fp(c, 6, c.length, r=('ura_w', 'ura', 'ura_o'), l=('chuudan', 'out', 'out'), cam=(-.4, 3.4, 2.0))


def combo_4():
    """左の上段回し蹴り。軸足が返り、上体は右へ大きく倒れて、足先は頭より高く抜ける。"""
    W = dict(hips=(-6, 40, 4), hips_pos=(1.0, -2.8, -2.0), torso=(-6, 12, 2), chest=(-4, 18, 4), aim_l=(-.5, .15, -.6), forearm_l=(76, 0, 0), elbow_l=(30,), **GUARD_R, foot_r=(2.0, 0, -3.6, 0, 36), knee_r=(12,),
             footw_l=(0,), kick_l=(-.62, .10, -.42), kickx_l=(0, -1, -.3), shin_l=(-122, 0, 0), foot_l=(-3.6, 1.0, 2.4, -30, 36), ankle_l=(-20, 0, 0))
    H = dict(hips=(8, -62, -58), hips_pos=(2.4, 6.4, -3.4), torso=(8, 8, -17), chest=(8, 10, -18), aim_l=(-.72, -.30, .62), forearm_l=(26, 0, 0), elbow_l=(20,), aim_r=(.1, .35, -.5), forearm_r=(112, 0, 0), elbow_r=(24,), look=(0, 0, 30),
             foot_r=(1.8, 5.4, -3.0, -56, 138), knee_r=(0,), footw_l=(0,), kick_l=(-.12, .74, -.66), kickx_l=(-.2, -.7, -.7), shin_l=(-3, 0, 0), ankle_l=(-34, 0, 0))
    O = dict(kick_l=(.42, .66, -.62), hips=(6, -84, -52), hips_pos=(2.6, 5.6, -3.4), foot_r=(1.8, 4.4, -3.2, -50, 140))
    A = dict(hips=(-2, -92, -20), kick_l=(.30, .12, -.90), shin_l=(-92, 0, 0), hips_pos=(1.8, -.4, -2.6), torso=(-2, 8, -4), chest=(-4, 10, -2), foot_r=(1.8, 0, -3.4, 0, 130))
    E = dict(foot_r=(3.2, 0, 3.6, -8, 44), foot_l=(-2.6, 0, -5.6, 0, 6), kick_l=(-.1, -.8, -.5))
    c = swing('combo_4', W, H, A=A, O=O, E=E, limb='leg_l', S=dict(footw_l=(.55,), hips=(-4, 34, 0), kick_l=(-.4, -.7, -.1), kickx_l=(.6, -.6, -.2), shin_l=(-70, 0, 0), foot_l=(-3.2, 0, 4.6, -20, 42)), L=20,
              lag=dict(hips=.2, foot_r=.1, aim_l=.3, forearm_l=.6, kick_l=1.45, shin_l=1.3), run=2.4, hold=3.6,
              via=[(5.0, dict(kick_l=(-.86, .62, -.22)))])
    c.set(13, 'inout_sine', footw_l=(0,))
    return fp(c, 6, c.length, r=('guard', 'chuudan', 'chuudan'), l=('kagi_w', 'hiraki', 'hiraki'), cam=(1.2, -3.0, 3.4))


def combo_5():
    """締め: 両拳を頭上で組み、跳んで、地を打つ。"""
    fist = dict(elbow_r=(30,), elbow_l=(30,))
    W = dict(hips=(22, -8, 0), hips_pos=(0, 5.4, -1.0), torso=(16, 0, 0), chest=(20, 0, 0), aim_r=(-.30, .96, .42), aim_l=(.30, .96, .42), forearm_r=(64, 0, 0), forearm_l=(64, 0, 0), **fist, look=(-4, 0, 0), arm_r_pos=(0, 1.2, .6), arm_l_pos=(0, 1.2, .6),
             footw_r=(0,), footw_l=(0,), leg_r=(4, 0, 8), shin_r=(-92, 0, 0), leg_l=(34, 0, -8), shin_l=(-96, 0, 0), foot_r=(3.4, 2, 2, -30, 20), foot_l=(-3.2, 2, -2, -30, 20))
    H = dict(hips=(-22, 0, 0), hips_pos=(0, -6.8, -2.6), torso=(-26, 0, 0), chest=(-24, 0, 0), aim_r=(-.26, -.92, -.42), aim_l=(.26, -.92, -.42), forearm_r=(8, 0, 0), forearm_l=(8, 0, 0), look=(6, 0, 0), arm_r_pos=(-.6, -1.0, -1.4), arm_l_pos=(.6, -1.0, -1.4),
             footw_r=(1,), footw_l=(1,), foot_r=(3.8, 0, 5.0, -48, 26), foot_l=(-4.2, 0, -5.6, 0, 20), knee_r=(20,), knee_l=(26,))
    S = dict(hips=(-12, -10, 0), hips_pos=(0, -3.2, -1.4), torso=(-10, 0, 0), chest=(-8, 0, 0), aim_r=(-.2, .2, -.8), aim_l=(.2, .2, -.8), forearm_r=(70, 0, 0), forearm_l=(70, 0, 0), footw_r=(.7,), footw_l=(.7,), foot_r=(3.2, 0, 3, -10, 30), foot_l=(-3.0, 0, -3, 0, 10), arm_r_pos=(0, 0, 0), arm_l_pos=(0, 0, 0))
    A = dict(hips=(-19, 0, 0), hips_pos=(0, -6.3, -2.5), chest=(-21, 0, 0), look=(0, 0, 0))
    c = swing('combo_5', W, H, h=8, L=36, S=S, A=A, hold=9, run=1.9, over=.5, osc=1.3, lag=dict(foot_r=.4, foot_l=.4, footw_r=.3, footw_l=.3, leg_r=0, leg_l=0, shin_r=0, shin_l=0, aim_l=1.0, forearm_l=1.4, look=.2),
              via=[(2.2, dict(hips_pos=(0, 1.4, -1.0)))])
    breath(c, 18, -1.4)
    return fp(c, 8, c.length, r=('furi_w', 'furi', 'furi_o'), l=('furi_w', 'furi', 'furi_o'), cam=(-6.0, 0, 0), sink=7, push=-2.5, hold=8.5, br=18)


# ---------------------------------------------------------------- 前へ
def combo_f1():
    """追い突き。床を蹴って大きく踏み込み、左拳を真っ直ぐ送る。"""
    W = dict(hips=(-6, 34, 0), hips_pos=(0, -4.6, 1.6), torso=(-8, 12, 0), chest=(-10, 20, 0), **HIKITE_L, aim_r=(-.1, .16, -.9), forearm_r=(60, 0, 0), elbow_r=(20,), arm_l_pos=(0, 0, 1.6), foot_l=(-2.6, 0, -2.6, 0, 8), foot_r=(3.0, 0, 5.8, -20, 30), knee_l=(16,), knee_r=(16,))
    H = dict(hips=(-16, -44, 0), hips_pos=(0, -5.2, -7.2), torso=(-10, -14, 0), chest=(-8, -28, 2), aim_l=(.03, .06, -1), forearm_l=(2, 0, 0), elbow_l=(10,), arm_l_pos=(.5, .3, -3.0), **HIKITE_R, foot_l=(-2.4, 0, -13.0, 0, 4), foot_r=(3.0, 0, 5.4, -44, 22), knee_l=(6,), knee_r=(0,))
    c = swing('combo_f1', W, H, limb='arm_l', over=.8)
    return fp(c, 6, c.length, r=('guard', 'out', 'out'), l=('chuudan', 'zuki', 'zuki_o'), cam=(-2.4, 0, .8), sink=1.6, push=-2.4)


def combo_f2():
    """右の膝。相手の頭を両手で引き落としながら、腰ごと突き上げる。"""
    W = dict(hips=(-14, -30, 0), hips_pos=(0, -4.6, -4.4), torso=(-8, -10, 0), chest=(-8, -10, 0), aim_r=(-.05, .55, -.9), aim_l=(.05, .55, -.9), forearm_r=(34, 0, 0), forearm_l=(34, 0, 0), elbow_r=(40,), elbow_l=(40,), foot_l=(-2.0, 0, -7.4, 0, 6), knee_l=(10,),
             footw_r=(0,), leg_r=(-24, 0, 8), shin_r=(-58, 0, 0), foot_r=(3, 0, 5.6, -40, 20))
    H = dict(hips=(28, 24, 8), hips_pos=(-.8, 1.8, -6.6), torso=(4, 6, 2), chest=(-12, 8, 2), aim_r=(.30, -.55, .16), aim_l=(-.30, -.60, .10), forearm_r=(76, 0, 0), forearm_l=(76, 0, 0), elbow_r=(20,), elbow_l=(20,), foot_l=(-1.4, 0, -6.4, -48, 24), knee_l=(0,),
             footw_r=(0,), leg_r=(118, 0, -6), shin_r=(-128, 0, 0), ankle_r=(-30, 0, 0), look=(8, 0, 0))
    E = dict(foot_r=(2.6, 0, -4.4, 0, 6), foot_l=(-3.2, 0, 5.2, -14, 42), hips=(-4, 24, 0), chest=(-7, 8, 0), torso=(-5, 6, 0))
    c = swing('combo_f2', W, H, limb='leg_r', S=dict(footw_r=(.6,)), E=E, lag=dict(aim_r=.6, aim_l=.7, forearm_r=.9, forearm_l=1.0))
    return fp(c, 6, c.length, r=('hiku_w', 'hiku', 'hiku'), l=('hiku_w', 'hiku', 'hiku'), cam=(2.4, 0, -.8), push=-1.8)


def combo_f3():
    """左の踵落とし。膝の流れから左脚が真上へ伸び、斧のように落ちる。"""
    W = dict(hips=(48, 6, 8), hips_pos=(.8, 6.6, -2.0), torso=(14, 0, 4), chest=(12, 0, 4), aim_r=(.8, .2, -.3), aim_l=(-.8, .1, .1), forearm_r=(40, 0, 0), forearm_l=(40, 0, 0), elbow_r=(30,), elbow_l=(30,), foot_r=(1.4, 5.6, -3.6, -56, 30), knee_r=(2,),
             footw_l=(0,), leg_l=(134, 0, -6), shin_l=(-8, 0, 0), ankle_l=(10, 0, 0), foot_l=(-2.6, 1, 3, -30, 20), look=(0, 0, 0))
    H = dict(hips=(4, 4, 4), hips_pos=(.4, 1.6, -2.6), torso=(-6, 0, 0), chest=(-8, 0, 0), aim_r=(.55, -.35, .8), aim_l=(-.55, -.35, .8), forearm_r=(20, 0, 0), forearm_l=(20, 0, 0), foot_r=(1.8, .6, -3.6, -24, 40), knee_r=(10,),
             footw_l=(0,), leg_l=(134, 0, -4), shin_l=(-2, 0, 0), ankle_l=(24, 0, 0), look=(6, 0, 0))
    O = dict(leg_l=(84, 0, -4), hips=(-26, 6, 0), hips_pos=(.2, -4.0, -4.4), shin_l=(-12, 0, 0), foot_r=(1.8, 0, -3.6, -10, 40), torso=(-16, 0, 0), chest=(-16, 0, 0))
    A = dict(leg_l=(80, 0, -4), shin_l=(-20, 0, 0), hips=(-22, 10, 0), hips_pos=(0, -4.0, -5.0), footw_l=(1,), foot_l=(-3.0, 0, -12.5, 0, 6))
    c = swing('combo_f3', W, H, limb='leg_l', S=dict(footw_l=(.5,), foot_r=(1.4, 0, -4.0, -10, 30), knee_r=(12,), hips=(-4, 14, 0), hips_pos=(.4, -2.6, -3.2), leg_l=(30, 0, -6), shin_l=(-50, 0, 0)), O=O, A=A, E=dict(foot_l=(-2.6, 0, -6.4, 0, 6)), run=1.5, L=20, lag=dict(leg_l=1.5, hips=.9, hips_pos=.9, torso=1.0, chest=1.0),
              via=[(2.2, dict(leg_l=(104, 0, -8), shin_l=(-46, 0, 0)))])
    c.set(6.8, 'linear', footw_l=(0,))
    c.set(8.0, 'inout_sine', footw_l=(1,))
    c.set(6.8, 'linear', foot_l=(-3.2, 0, -12.5, 0, 6))
    return fp(c, 6, c.length, r=('hiraki', 'hiraki', 'hiraki'), l=('hiraki', 'hiraki', 'hiraki'), cam=(-4.4, 0, 0), sink=3, push=-1.4)


def combo_f4():
    """締め: 双掌。右腰に気を丸め、大きく踏み込んで両の掌を突き出す。"""
    W = dict(hips=(-10, -46, 0), hips_pos=(.8, -6.0, .6), torso=(-10, -14, 0), chest=(-10, -22, 0), aim_r=(.40, -.55, .10), aim_l=(.62, -.42, -.10), forearm_r=(112, 0, 0), forearm_l=(86, 0, 0), elbow_r=(20,), elbow_l=(10,), arm_l_pos=(1.0, 0, -1.0), arm_r_pos=(0, 0, 1.2),
             foot_l=(-2.8, 0, -6.4, 0, 14), foot_r=(3.4, 0, 5.0, 0, 50), knee_l=(20,), knee_r=(26,))
    H = dict(hips=(-20, 6, 0), hips_pos=(0, -5.8, -9.4), torso=(-12, 0, 0), chest=(-4, 0, 0), aim_r=(.0, .10, -1), aim_l=(.0, .10, -1), forearm_r=(6, 0, 0), forearm_l=(6, 0, 0), elbow_r=(-30,), elbow_l=(-30,), arm_r_pos=(-.8, .4, -2.6), arm_l_pos=(.8, .4, -2.6),
             foot_r=(3.0, 0, -13.2, 0, 8), foot_l=(-3.2, 0, 1.6, -42, 22), knee_r=(8,), knee_l=(0,))
    E = dict(hips=(-4, 24, 0), torso=(-5, 6, 0), chest=(-7, 8, 0), foot_r=(2.6, 0, -8.4, 0, 6), foot_l=(-3.2, 0, 1.2, -14, 42), hips_pos=(0, -2.4, -3.6))
    c = swing('combo_f4', W, H, h=8, L=35, E=E, hold=8, over=.6, lag=dict(aim_l=1.0, forearm_l=1.4), osc=1.2)
    breath(c, 17, -5.0)
    return fp(c, 8, c.length, r=('tei_w', 'tei', 'tei_o'), l=('tei_w', 'tei', 'tei_o'), cam=(-2.6, 0, 0), sink=2.4, push=-3.4, hold=7.5, br=17)


# ---------------------------------------------------------------- 後ろへ
def combo_b1():
    """左の前蹴り。上体を引いて間を切り、足の裏で押し飛ばす。"""
    W = dict(hips=(-2, -20, 0), hips_pos=(.8, -1.6, 1.6), torso=(-10, -6, 0), chest=(-12, -6, 0), **GUARD_R, **GUARD_L, foot_r=(2.0, 0, 3.0, 0, 34), knee_r=(10,), footw_l=(0,), leg_l=(112, 0, -4), shin_l=(-128, 0, 0), ankle_l=(20, 0, 0), foot_l=(-2.4, 1, -4, 0, 6))
    H = dict(hips=(34, 26, 6), hips_pos=(.6, .2, -1.4), torso=(10, 4, 2), chest=(-4, 6, 0), aim_r=(.45, -.05, -.5), aim_l=(-.55, -.45, .35), forearm_r=(96, 0, 0), forearm_l=(50, 0, 0), elbow_r=(20,), elbow_l=(20,), foot_r=(1.8, 0, 2.6, -34, 62), knee_r=(0,),
             footw_l=(0,), leg_l=(74, 0, -4), shin_l=(-2, 0, 0), ankle_l=(60, 0, 0), look=(0, 0, 0))
    A = dict(leg_l=(96, 0, -4), shin_l=(-104, 0, 0), hips=(12, 10, 2), torso=(0, 0, 0))
    c = swing('combo_b1', W, H, limb='leg_l', S=dict(footw_l=(.4,), leg_l=(60, 0, -4), shin_l=(-90, 0, 0)), A=A, E=dict(foot_l=(-2.8, 0, -3.0, 0, 6)))
    c.set(11.5, 'inout_sine', footw_l=(0,))
    return fp(c, 6, c.length, r=('guard', 'guard', 'guard'), l=('guard', 'hiraki', 'hiraki'), cam=(2.8, 0, -1.2), push=1.4)


def combo_b2():
    """右の足払い。手を地につくほど沈み、脛が地面すれすれに円を描く。"""
    W = dict(hips=(-26, -64, 0), hips_pos=(-.8, -6.6, .8), torso=(-16, -20, 0), chest=(-14, -22, 0), aim_l=(-.4, -.9, -.4), forearm_l=(24, 0, 0), aim_r=(.7, .2, .5), forearm_r=(40, 0, 0), elbow_r=(20,), elbow_l=(10,), look=(0, 0, 0), foot_l=(-2.4, 0, -1.4, -30, 20), knee_l=(24,),
             footw_r=(0,), leg_r=(30, 0, 70), shin_r=(-60, 0, 0), foot_r=(6, .4, 6, 0, 60))
    H = dict(hips=(-20, 66, 10), hips_pos=(-1.6, -7.4, 0), torso=(-14, 6, -6), chest=(-10, 10, -10), aim_l=(-.75, -.75, .25), forearm_l=(14, 0, 0), aim_r=(.5, .25, .8), forearm_r=(26, 0, 0), foot_l=(-2.4, 0, -1.0, -44, 96), knee_l=(10,),
             footw_r=(0,), leg_r=(44, 0, 86), shin_r=(-2, 0, 0), ankle_r=(-20, 0, 0))
    O = dict(hips=(-18, 104, 8), leg_r=(40, 0, 84))
    A = dict(hips=(-16, 120, 4), leg_r=(40, 0, 60), shin_r=(-40, 0, 0))
    E = dict(hips=(-4, 24, 0), torso=(-5, 6, 0), chest=(-7, 8, 0), foot_r=(2.6, 0, -4.4, 0, 6), foot_l=(-3.2, 0, 5.2, -14, 42))
    c = swing('combo_b2', W, H, limb='leg_r', O=O, A=A, E=E, S=dict(footw_r=(.5,), hips=(-14, -40, 0), hips_pos=(0, -4.6, .6)), osc=.6)
    return fp(c, 6, c.length, r=('hiraki', 'hiraki', 'hiraki'), l=('chuudan', 'out', 'out'), cam=(-2.0, 4.0, -3.0), sink=6, push=-.6)


def combo_b3():
    """昇り拳。沈んだ低さから、膝・腰・肩を一気に伸ばして右拳を突き上げる。"""
    W = dict(hips=(-18, -40, 6), hips_pos=(.8, -6.6, -1.6), torso=(-14, -14, 6), chest=(-14, -22, 10), aim_r=(.35, -.85, .1), forearm_r=(66, 0, 0), elbow_r=(0,), **GUARD_L, foot_r=(3.4, 0, 3.0, -10, 34), foot_l=(-2.8, 0, -4.6, 0, 8), knee_r=(20,), knee_l=(22,))
    H = dict(hips=(8, 46, -4), hips_pos=(-.4, 1.4, -4.6), torso=(6, 14, -4), chest=(10, 22, -8), aim_r=(-.14, .92, -.48), forearm_r=(26, 0, 0), elbow_r=(-10,), arm_r_pos=(0, 2.0, -1.2), aim_l=(-.35, -.6, .4), forearm_l=(80, 0, 0), look=(-10, 0, 0),
             foot_l=(-2.4, 0, -5.4, -30, 10), foot_r=(2.8, 0, 1.6, -52, 14), knee_r=(0,), knee_l=(0,))
    c = swing('combo_b3', W, H, limb='arm_r', over=1.3)
    return fp(c, 6, c.length, r=('age_w', 'age', 'age_o'), l=('guard', 'out', 'out'), cam=(4.2, 0, -1.0), sink=-2.0, push=-1.4)


def combo_b4():
    """締め: 後ろ蹴り。背を向けて溜め、踵から一直線に突き抜く。"""
    W = dict(hips=(-16, 120, 0), hips_pos=(-.6, -3.6, -1.0), torso=(-14, 20, 0), chest=(-12, 24, 0), aim_r=(-.3, -.2, -.3), forearm_r=(110, 0, 0), aim_l=(.3, 0, .3), forearm_l=(110, 0, 0), look=(0, 50, 0), foot_l=(-1.2, 0, -3.0, 0, -110), knee_l=(10,),
             footw_r=(0,), leg_r=(96, 0, 4), shin_r=(-118, 0, 0), ankle_r=(20, 0, 0), foot_r=(2, 2, 2, 0, -100))
    H = dict(hips=(-58, 196, 0), hips_pos=(-.4, -.6, -2.2), torso=(4, -6, 0), chest=(14, -14, 0), aim_r=(.62, .1, .55), forearm_r=(30, 0, 0), aim_l=(-.5, .2, .8), forearm_l=(60, 0, 0), look=(0, 62, 0), foot_l=(-1.0, 0, -1.6, -20, -170), knee_l=(0,),
             footw_r=(0,), leg_r=(-48, 0, 4), shin_r=(-2, 0, 0), ankle_r=(50, 0, 0))
    A = dict(hips=(-46, 204, 0), leg_r=(-30, 0, 4), shin_r=(-20, 0, 0))
    E = dict(hips=(-4, 360 - 24, 0), look=(0, 360, 0), foot_r=(3.2, 0, 5.2, -14, 42), foot_l=(-2.6, 0, -4.4, 0, 6))
    c = swing('combo_b4', W, H, h=8, L=36, limb='leg_r', S=dict(hips=(-10, 66, 0), look=(0, 0, 0), footw_r=(.4,), foot_l=(-2.2, 0, -4, 0, -50), leg_r=(40, 0, 4), shin_r=(-70, 0, 0)), A=A, E=E, hold=6, lag=dict(look=-.6), osc=.8)
    c.set(17, 'inout_sine', footw_r=(0,))
    c.set(17.6, 'inout_sine', look=(0, 236, 0))
    c.set(22, 'inout_sine', look=(0, 352, 0))
    c.set(20, 'inout_sine', hips=(-14, 270, 0), leg_r=(40, 0, 6), shin_r=(-70, 0, 0), foot_l=(-2, 0, -3, 0, -80))
    G2 = {k: E.get(k, G[k]) for k in ('hips', 'look', 'foot_r', 'foot_l')}
    c.set(24.5, 'inout_sine', footw_r=(1,), **G2)
    breath(c, 21)
    return fp(c, 8, c.length, r=('chuudan', 'hiraki', 'hiraki'), l=('chuudan', 'hiraki', 'hiraki'), cam=(1.6, 5.0, 3.0), push=1.6, hold=6, br=21)


# ---------------------------------------------------------------- 宙・走り込み・打ち上げ・溜め
FLOAT = dict(hips_pos=(0, 1.0, 0), footw_r=(0,), footw_l=(0,), leg_r=(-14, 0, 6), shin_r=(-62, 0, 0), leg_l=(58, 0, -6), shin_l=(-88, 0, 0), ankle_r=(-30, 0, 0), ankle_l=(-24, 0, 0), foot_r=(3, 2, 3, -30, 20), foot_l=(-3, 2, -3, -30, 10))
AIRLAG = dict(leg_r=.6, leg_l=.6, shin_r=.9, shin_l=.9)


def air_combo_1():
    """空中一: 体を弓に反らせて溜め、右拳を斜め下へ叩き込む。前の膝を引きつけ、後ろ脚は流れる。"""
    W = {**FLOAT, **dict(hips=(20, -46, 0), torso=(10, -16, 0), chest=(8, -26, 0), aim_r=(.45, .50, .62), forearm_r=(96, 0, 0), elbow_r=(20,), aim_l=(.05, -.10, -1), forearm_l=(20, 0, 0), elbow_l=(20,), arm_r_pos=(0, .6, 1.4), leg_r=(-34, 0, 8), shin_r=(-84, 0, 0), leg_l=(20, 0, -6), shin_l=(-70, 0, 0))}
    H = {**FLOAT, **dict(hips=(-32, 40, 0), torso=(-16, 16, 0), chest=(-14, 28, 0), aim_r=(-.05, -.48, -.90), forearm_r=(2, 0, 0), elbow_r=(20,), **HIKITE_L, arm_r_pos=(-.4, 0, -3.0), leg_r=(-26, 0, 10), shin_r=(-30, 0, 0), leg_l=(104, 0, -6), shin_l=(-116, 0, 0))}
    c = swing('air_combo_1', W, H, limb='arm_r', E=FLOAT, S={**FLOAT, 'hips': (4, -22, 0)}, air=True, lag=AIRLAG, L=16)
    return fp(c, 6, c.length, cam=(-3.0, 0, 0))


def air_combo_2():
    """空中二: 宙で一回りして、踵を真っ直ぐ突き込む。"""
    W = {**FLOAT, **dict(hips=(-10, 106, 0), torso=(-14, 18, 0), chest=(-12, 24, 0), look=(0, 40, 0), aim_r=(-.3, -.2, -.3), forearm_r=(110, 0, 0), aim_l=(.3, 0, .3), forearm_l=(110, 0, 0), leg_r=(98, 0, 4), shin_r=(-122, 0, 0), ankle_r=(20, 0, 0), leg_l=(34, 0, -6), shin_l=(-96, 0, 0))}
    H = {**FLOAT, **dict(hips=(-52, 194, 0), torso=(4, -6, 0), chest=(12, -14, 0), look=(0, 62, 0), aim_r=(.7, .2, .4), forearm_r=(26, 0, 0), aim_l=(-.6, .2, .7), forearm_l=(40, 0, 0), leg_r=(-46, 0, 4), shin_r=(-2, 0, 0), ankle_r=(46, 0, 0), leg_l=(84, 0, -8), shin_l=(-118, 0, 0))}
    E = {**FLOAT, 'hips': (-4, 360 - 24, 0), 'look': (0, 0, 0)}
    c = swing('air_combo_2', W, H, limb='leg_r', E=E, S={**FLOAT, 'hips': (-6, 40, 0), 'look': (0, 0, 0)}, air=True, lag={**AIRLAG, 'look': -.5, 'leg_r': .9, 'shin_r': 1.4}, L=18, A=dict(hips=(-40, 214, 0), leg_r=(-10, 0, 4), shin_r=(-40, 0, 0)), hold=2.4, osc=.5)
    return fp(c, 6, c.length, r=('guard', 'hiraki', 'hiraki'), l=('chuudan', 'hiraki', 'hiraki'), cam=(1.0, 4.0, 2.4))


def air_combo_3():
    """空中の締め: 前へ一回転し、伸び切った右脚を斧のように落とす。"""
    TUCK = dict(aim_r=(-.05, -.5, -.8), aim_l=(.05, -.5, -.8), forearm_r=(70, 0, 0), forearm_l=(70, 0, 0), leg_r=(104, 0, 4), shin_r=(-124, 0, 0), leg_l=(108, 0, -4), shin_l=(-126, 0, 0), torso=(-26, 0, 0), chest=(-24, 0, 0), look=(0, 0, 0))
    W = {**FLOAT, **TUCK, **dict(hips=(-196, 0, 0), hips_pos=(0, 5, 0))}
    H = {**FLOAT, **dict(hips=(-350, 0, 0), hips_pos=(0, 1.4, 0), torso=(-18, 0, 0), chest=(-16, 0, 0), aim_r=(.80, -.05, .55), aim_l=(-.80, -.05, .55), forearm_r=(14, 0, 0), forearm_l=(14, 0, 0), leg_r=(84, 0, 3), shin_r=(-2, 0, 0), ankle_r=(22, 0, 0), leg_l=(-26, 0, -6), shin_l=(-80, 0, 0), look=(4, 0, 0))}
    c = swing('air_combo_3', W, H, h=8, L=24, limb='leg_r', E={**FLOAT, 'hips': (-364, -24, 0)}, S={**FLOAT, **TUCK, 'hips': (-40, 0, 0), 'torso': (-16, 0, 0), 'look': (0, 0, 0)}, air=True, run=3.0, hold=5,
              O=dict(hips=(-372, 0, 0), leg_r=(58, 0, 3)), A=dict(hips=(-366, 0, 0), leg_r=(62, 0, 3)), lag={**AIRLAG, 'leg_r': .8, 'shin_r': .4, 'look': -.8}, osc=.8)
    return fp(c, 8, c.length, r=('hiku_w', 'hiraki', 'hiraki'), l=('hiku_w', 'hiraki', 'hiraki'), cam=(-5.0, 0, 0), sink=2, hold=6)


def kick_launch():
    """打ち上げ蹴り。沈みきってから、右の踵を真上へ突き上げ、両腕は後ろへ流れる。"""
    W = dict(hips=(-24, -22, 0), hips_pos=(0, -6.8, .4), torso=(-18, -6, 0), chest=(-14, -6, 0), aim_r=(.35, -.55, .7), aim_l=(-.05, -.1, -.9), forearm_r=(40, 0, 0), forearm_l=(60, 0, 0), elbow_l=(20,), look=(2, 0, 0), foot_l=(-2.4, 0, -3.6, 0, 12), knee_l=(16,),
             footw_r=(0,), leg_r=(-20, 0, 6), shin_r=(-88, 0, 0), foot_r=(3, 1.5, 6.4, -50, 28))
    H = dict(hips=(44, 14, -4), hips_pos=(0, 3.4, -3.0), torso=(12, 4, 0), chest=(6, 6, 0), aim_r=(.75, -.10, .55), aim_l=(-.75, -.20, .60), forearm_r=(16, 0, 0), forearm_l=(16, 0, 0), elbow_r=(20,), elbow_l=(20,), look=(-6, 0, 0), foot_l=(-1.4, 2.4, -3.0, -54, 40), knee_l=(0,),
             footw_r=(0,), leg_r=(116, 0, -4), shin_r=(-2, 0, 0), ankle_r=(18, 0, 0))
    A = dict(leg_r=(108, 0, -2), shin_r=(-60, 0, 0), hips=(20, 12, 0), torso=(2, 0, 0))
    E = dict(foot_r=(2.6, 0, -4.4, 0, 6), foot_l=(-3.2, 0, 5.2, -14, 42), hips=(-4, 24, 0), chest=(-7, 8, 0), torso=(-5, 6, 0))
    c = swing('kick_launch', W, H, limb='leg_r', S=dict(footw_r=(.7,), hips_pos=(0, -4, .2), foot_r=(3.2, 0, 5.2, -14, 42)), A=A, E=E, O=dict(leg_r=(126, 0, -4), hips=(50, 16, -4)), hold=3.4, L=20)
    c.set(12.5, 'inout_sine', footw_r=(0,))
    return fp(c, 6, c.length, r=('guard', 'hiraki', 'hiraki'), l=('guard', 'hiraki', 'hiraki'), cam=(4.6, 0, -.8), sink=-2.0, push=-.8)


def combo_dash():
    """走り込み: 飛び蹴り。体を寝かせ、右の足刀を槍のように伸ばして飛び込む。"""
    W = dict(hips=(8, -30, 0), hips_pos=(0, 3.0, 0), torso=(-14, -8, 0), chest=(-12, -10, 0), aim_r=(.10, .30, -.9), aim_l=(-.1, .35, -.9), forearm_r=(74, 0, 0), forearm_l=(74, 0, 0), elbow_r=(24,), elbow_l=(24,),
             footw_r=(0,), footw_l=(0,), kick_r=(.35, .25, -.9), kickx_r=(-.2, .9, .3), shin_r=(-124, 0, 0), leg_l=(76, 0, -6), shin_l=(-112, 0, 0), foot_r=(2, 3, 2, 0, 0), foot_l=(-2, 3, 2, 0, 0))
    H = dict(hips=(2, 66, 56), hips_pos=(0, 4.2, 0), torso=(2, -4, 6), chest=(-2, -16, 8), look=(0, 0, 0), aim_r=(-.05, -.25, -.9), aim_l=(-.70, .30, .60), forearm_r=(44, 0, 0), forearm_l=(24, 0, 0), elbow_r=(20,), elbow_l=(20,),
             kick_r=(.02, .06, -1), kickx_r=(-.2, .9, .3), shin_r=(-2, 0, 0), ankle_r=(40, 0, 0), leg_l=(66, 0, 14), shin_l=(-124, 0, 0))
    S = dict(hips=(-12, -8, 0), hips_pos=(0, -2.6, 0), footw_r=(.3,), footw_l=(.8,), kick_r=(.1, -.6, -.7), shin_r=(-70, 0, 0), leg_l=(-10, 0, -4), shin_l=(-20, 0, 0))
    E = dict(foot_r=(2.6, 0, -4.4, 0, 6), foot_l=(-3.2, 0, 5.2, -14, 42), hips=(-4, 24, 0), torso=(-5, 6, 0), chest=(-7, 8, 0))
    A = dict(footw_r=(1,), footw_l=(1,), hips=(-16, 40, 0), hips_pos=(0, -5.6, -2.0), torso=(-10, 0, 0), chest=(-8, 0, 0), foot_r=(2.8, 0, -7.4, 0, 10), foot_l=(-3.0, 0, 5.4, -30, 40), kick_r=(.2, -.5, -.8), shin_r=(-60, 0, 0), ankle_r=(0, 0, 0))
    E.update(kick_r=(.1, -.9, -.4))
    c = swing('combo_dash', W, H, limb='leg_r', S=S, E=E, A=A, hold=3.4, L=22, run=2.2, lag=dict(hips=.2))
    return fp(c, 6, c.length, r=('guard', 'chuudan', 'chuudan'), l=('kagi_w', 'hiraki', 'hiraki'), cam=(2.0, -2.0, 4.0), sink=-3, push=-2.6)


# 溜め突き: 右拳を腰の後ろへ引き、左の掌を前へかざして深く沈む
TAME = dict(hips=(-6, -66, 2), hips_pos=(.8, -5.6, 2.6), torso=(-6, -18, 2), chest=(-4, -26, 6), aim_r=(.36, -.52, .66), forearm_r=(104, 0, 0), elbow_r=(0,), arm_r_pos=(0, 0, 1.8), aim_l=(.02, .14, -1), forearm_l=(14, 0, 0), elbow_l=(30,), arm_l_pos=(0, 0, -1.2),
            foot_r=(3.8, 0, 6.6, 0, 56), foot_l=(-2.8, 0, -5.6, 0, 6), knee_r=(28,), knee_l=(18,))


def tame_tsuki_hold():
    """溜めの構え（回る）。息は深く、拳は気の重さで細かく震える。"""
    c = Clip('player/tame_tsuki_hold', 40, loop='loop', mask='full', fade=(5, 3), step=.5)
    P = {**G, **TAME}
    c.set(0, **{k: np.atleast_1d(np.asarray(v, float)) for k, v in P.items()})
    c.set(40, 'linear', **{k: np.atleast_1d(np.asarray(v, float)) for k, v in P.items()})

    def f(t, v):
        a = t * 2 * math.pi / 40
        br, tr = math.sin(a), math.sin(a * 11) * .6 + math.sin(a * 17 + 1) * .4
        v['hips_pos'] = v['hips_pos'] + np.array([0, -.45 * br, .1 * br])
        v['chest'] = v['chest'] + np.array([2.2 * br, -1.6 * br, 0])
        v['aim_r'] = v['aim_r'] + np.array([.012 * tr, .016 * tr, 0])
        v['forearm_r'] = v['forearm_r'] + np.array([1.4 * tr, 0, 0])
        v['aim_l'] = v['aim_l'] + np.array([0, .03 * math.sin(a - .7), 0])
    c.add(f)
    keys = lambda q, n, a: [(t, (x + a * math.sin(t * 1.7), y + a * 1.4 * math.sin(t * 2 * math.pi / 40), z), e, r, 'inout_sine') for t in range(0, 41, 4) for (x, y, z), e, r in [n]]
    keep = lambda ks: [k if k[0] < 40 else (40, *ks[0][1:]) for k in ks]
    c.view('r', keep(keys('r', ((9.4, -5.6, -7.6), (12.5, -12, -.5), 30), .16)))
    c.view('l', keep(keys('l', ((-5.4, -3.4, -14.5), (-9.0, -10, -5.0), 60), .10)))
    c.cam(rot=[[0, .8, 1.0, .6], [20, 1.2, 1.0, .8, 'inout_sine'], [40, .8, 1.0, .6, 'inout_sine']], pos=[[0, 0, -.8, 1.2], [20, 0, -1.2, 1.4, 'inout_sine'], [40, 0, -.8, 1.2, 'inout_sine']])
    return c


def tame_tsuki():
    """溜め突き。沈んだ腰が弾け、半身から半身へ体ごと裏返る。拳は一直線。"""
    H = dict(hips=(-16, 52, 0), hips_pos=(-.4, -5.4, -7.6), torso=(-11, 16, 0), chest=(-8, 30, -2), aim_r=(-.02, .06, -1), forearm_r=(1, 0, 0), elbow_r=(10,), **HIKITE_L, arm_r_pos=(-.6, .4, -3.4), arm_l_pos=(0, 0, 1.6),
             foot_l=(-2.8, 0, -13.4, 0, 4), foot_r=(3.0, 0, 6.0, -48, 16), knee_r=(0,), knee_l=(6,))
    c = swing('tame_tsuki', {**TAME, 'hips': (-8, -72, 2)}, H, h=5, L=28, S=TAME, limb='arm_r', hold=9, osc=1.4)
    return fp(c, 5, c.length, r=('chuudan', 'zuki', 'zuki_o'), l=('zuki', 'out', 'out'), cam=(-3.6, 0, 0), sink=2.4, push=-4.0, hold=8)


# ---------------------------------------------------------------- 見得・解き
def nori():
    """拳を打ち合わせ、低く構え直す。型を抜いた時の見得（一人称でも両拳が画面の中で当たる）"""
    c = Clip('player/gou_kamae', 18, mask='upper', fade=(3, 5), step=.5)
    A = {**G, **dict(hips=(0, 0, 0), aim_r=(.55, -.2, -.6), aim_l=(-.55, -.2, -.6), forearm_r=(80, 0, 0), forearm_l=(80, 0, 0), elbow_r=(50,), elbow_l=(50,), chest=(6, 0, 0), torso=(2, 0, 0))}
    B = {**A, **dict(aim_r=(-.12, -.10, -.75), aim_l=(.12, -.10, -.75), forearm_r=(66, 0, 0), forearm_l=(66, 0, 0), elbow_r=(66,), elbow_l=(66,), chest=(-9, 0, 0), torso=(-5, 0, 0))}
    c.set(0, **{k: np.atleast_1d(np.asarray(v, float)) for k, v in G.items()})
    c.set(4, 'out_sine', **{k: np.atleast_1d(np.asarray(v, float)) for k, v in A.items()})
    c.set(6, 'in_quad', **{k: np.atleast_1d(np.asarray(v, float)) for k, v in B.items()})
    c.set(8.5, 'out_sine', **{k: np.atleast_1d(np.asarray(v, float)) for k, v in {**B, 'chest': (-5, 0, 0), 'aim_r': (.02, -.08, -.75), 'aim_l': (-.02, -.08, -.75)}.items()})
    c.set(18, 'inout_sine', **{k: np.atleast_1d(np.asarray(v, float)) for k, v in G.items()})
    c.ev([6, 'sound:taijutsu.fist_bump'], [6, 'shake:0.12'])
    for q, m in (('r', 1), ('l', -1)):
        c.view(q, [(0, (5.6 * m, -4.8, -11.5), (9.5 * m, -12, -3.5), 40), (4, (8.4 * m, -4.0, -11.5), (14 * m, -7.5, -5), 80, 'out_sine'), (6, (2.5 * m, -3.4, -12.5), (9.5 * m, -5.6, -7), 90, 'in_quad'), (8.5, (3.0 * m, -3.5, -12.5), (9.8 * m, -5.8, -7), 90, 'out_sine'), (18, (5.6 * m, -4.8, -11.5), (9.5 * m, -12, -3.5), 40, 'inout_sine')])
    return c


ALL = [combo_1, combo_2, combo_3, combo_4, combo_5, combo_f1, combo_f2, combo_f3, combo_f4, combo_b1, combo_b2, combo_b3, combo_b4,
       air_combo_1, air_combo_2, air_combo_3, kick_launch, combo_dash, tame_tsuki_hold, tame_tsuki, nori]
# 踏み込みの土ぼこり（tick）と、当たりの重さ（自分の画面だけ）
STOMP = dict(combo_1=5, combo_2=5, combo_3=5, combo_f1=5, combo_f4=7, combo_b3=4.5, combo_b4=6.5, kick_launch=4, combo_dash=.5, tame_tsuki=4.2)


def clips():
    out = {}
    for f in ALL:
        c = f()
        n = c.path.split('/')[1]
        if n != 'gou_kamae' and not n.endswith('_hold'):
            c.ev([max(.2, next(e[0] for e in c.events if e[1] == 'hit') - 2.8), 'sound:taijutsu.cloth'])
        if n in STOMP:
            c.ev([STOMP[n], 'fx:core/step_dust@root'])
        out[c.path] = c
    return out
