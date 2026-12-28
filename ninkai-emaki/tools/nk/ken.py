"""得物の型の組み立て（docs/MOTION.md 二）。刃の通り道を「置き場」の並びで書くと、体・腕・両足・一人称をまとめて作る。

    cut('sword_1', 5, 18, W=('RU', B(-66, 6, 6)), H=('C', B(14, -14)), F=('LD', B(84, -26)), feet=('R', 'R2'), prev=None)

- W 溜め / H 当たり / F 行き過ぎ。置き場 = (拳, 先の向き, 一人称の拳, 一人称の先の向き, 一人称の肘)。体は B(左への向き, 前後, 傾き)
- 力は 足 → 腰 → 胴 → 胸 → 拳 → 先 の順に遅れて走る。拳は肩のまわりの弧を、先は球の上の最短を通る
- spin / flip は体ごと回す角度の道筋 [(t, 度)…]。置き場は正面から見たまま書けばよい（回した分は自動で掛かる）
"""
import math

import numpy as np

from .anim import ease, sample
from .mathx import euler, norm, to_euler
from .wield import WieldClip, arc_rot

A = lambda *v: np.array(v, float)
P0 = A(0, 20, -1)                # 拳が回る中心（胸の奥）
E0 = A(0, -3.5, -1.5)            # 一人称の中心

# 置き場。右手で握る。+X=右 -Z=前
S = {
    # 刀・大物（両手）
    'RU': ((6.6, 24.6, 1.6), (.22, .82, .52), (9.8, 2.6, -11), (.34, .88, .22), (17, -10, -3)),
    'RUb': ((7.4, 25.4, 3.4), (.30, .42, .86), (11.6, 4.6, -9.5), (.42, .66, .62), (19, -8, -2)),
    'R': ((8.2, 15.0, 3.2), (.70, .02, .71), (9.8, -5.2, -11.8), (.90, .18, -.20), (16, -17, -3)),
    'RD': ((8.4, 11.6, 3.0), (.50, -.36, .79), (9.8, -7.6, -11.8), (.84, -.26, -.28), (16, -19, -3)),
    'LU': ((-4.2, 24.4, -2.4), (-.40, .80, .45), (-12.2, -2.2, -12), (-.42, .90, .12), (-7, -20, -3)),
    'L': ((-5.6, 15.8, -4.0), (-.76, .04, .65), (-8.2, -4.8, -12.6), (-.92, .14, -.24), (4, -18, -3)),
    'LD': ((-5.0, 11.8, -5.2), (-.66, -.40, .64), (-7.8, -7.4, -12.6), (-.80, -.28, -.32), (4, -20, -3)),
    'UP': ((3.2, 28.8, 1.6), (.03, .42, .91), (10.6, 8.6, -11), (.02, .66, .74), (20, -4, -3)),
    'DN': ((1.4, 11.2, -12.4), (-.05, -.46, -.89), (4.4, -9.0, -16), (-.20, -.08, -.97), (12, -19, -4)),
    'C': ((2.4, 17.4, -11.4), (-.06, .04, -1), (2.6, -5.4, -15.6), (-.10, .10, -.99), (12, -17, -4)),
    'CU': ((2.8, 21.0, -11.0), (-.04, .30, -.95), (3.2, -2.4, -15.6), (-.08, .30, -.95), (12, -15, -4)),
    'CD': ((2.2, 14.0, -11.6), (-.06, -.18, -.98), (2.8, -8.0, -15.4), (-.12, -.06, -.99), (12, -18, -4)),
    'TW': ((7.2, 16.0, 3.4), (-.12, .05, -.99), (10.2, -6.4, -5.8), (-.42, .16, -.90), (16, -17, 3)),
    'TWh': ((7.4, 22.6, 2.4), (-.14, -.06, -.99), (10.6, .4, -6.6), (-.44, -.06, -.90), (18, -10, 2)),
    'T': ((1.0, 18.6, -13.6), (-.02, .04, -1), (3.2, -6.8, -17), (-.13, .11, -.98), (12, -17, -5)),
    'RISE': ((3.4, 26.8, -7.2), (.10, .94, -.32), (8.6, 5.4, -13), (.20, .96, -.16), (17, -10, -3)),
    'BACKU': ((3.6, 28.0, .6), (.12, .60, .79), (10.8, 8.4, -10), (.12, .80, .58), (20, -4, -3)),
}


def st(s):
    return tuple(A(*v) for v in (S[s] if isinstance(s, str) else s))


def B(yaw=0, pitch=0, roll=0, sink=3, fwd=0, side=0, **k):
    """体の向き: yaw=左へ pitch=後ろへ(−で前へ倒れる) roll=左へ倒れる(+)。腰・胴・胸へ配る"""
    d = dict(hips=A(pitch * .30, yaw * .42, roll * .35), torso=A(pitch * .30, yaw * .18, roll * .30), chest=A(pitch * .40, yaw * .40, roll * .35), hips_pos=A(side, -sink, -fwd))
    d.update({q: A(*np.atleast_1d(v)) for q, v in k.items()})
    return d


# 足: 前足の側。数が大きいほど広い
FEET = {
    'R': dict(foot_r=(2.8, 0, -4.6, 0, 6), foot_l=(-3.0, 0, 4.8, -14, 34)), 'R2': dict(foot_r=(2.8, 0, -7.6, 0, 6), foot_l=(-3.2, 0, 5.6, -34, 30)), 'R3': dict(foot_r=(2.8, 0, -9.4, 0, 6), foot_l=(-3.4, 0, 5.8, -44, 26)),
    'L': dict(foot_l=(-2.8, 0, -4.6, 0, 6), foot_r=(3.0, 0, 4.8, -14, 34)), 'L2': dict(foot_l=(-2.8, 0, -7.6, 0, 6), foot_r=(3.2, 0, 5.6, -34, 30)), 'L3': dict(foot_l=(-2.8, 0, -9.4, 0, 6), foot_r=(3.4, 0, 5.8, -44, 26)),
    'W': dict(foot_r=(5.2, 0, 1.2, 0, 30), foot_l=(-5.2, 0, -1.6, 0, 24)), 'WL': dict(foot_r=(4.8, 0, 4.4, 0, 44), foot_l=(-4.4, 0, -5.4, 0, 16)), 'WR': dict(foot_r=(4.4, 0, -5.4, 0, 16), foot_l=(-4.8, 0, 4.4, 0, 44)),
}
def ft(f):
    return FEET[f] if isinstance(f, str) else f


KNEES = dict(knee_r=(12,), knee_l=(12,))
AIRLEG = dict(leg_r=(24, 0, 6), shin_r=(-70, 0, 0), leg_l=(52, 0, -6), shin_l=(-92, 0, 0))
_END = {}


def path(keys, t, centre):
    """刃の道。keys=[(t, 拳, 向き, 補間)]。拳は centre のまわりの弧、向きは最短の弧"""
    if t <= keys[0][0]:
        return keys[0][1], norm(keys[0][2])
    for a, b in zip(keys, keys[1:]):
        if t <= b[0]:
            x = (t - a[0]) / max(1e-6, b[0] - a[0])
            u = x if b[3] == 'linear' else x * x * (3 - 2 * x) if b[3] == 'smooth' else ease(b[3], x)
            pa, pb = a[1] - centre, b[1] - centre
            la, lb = np.linalg.norm(pa), np.linalg.norm(pb)
            hand = centre + _slerp(pa / la, pb / lb, u) * (la + (lb - la) * u)
            # 大きく回る間は弦を通らず弧に膨らませる。小さい動きは直線に近い
            return hand, _slerp(norm(a[2]), norm(b[2]), u)
    return keys[-1][1], norm(keys[-1][2])


def _slerp(a, b, u):
    c = float(np.clip(a @ b, -1, 1))
    if c > .9995:
        return norm(a + (b - a) * u)
    if c < -.995:
        b = norm(b + A(.12, .06, 0))
        c = float(np.clip(a @ b, -1, 1))
    th = math.acos(c)
    return (a * math.sin((1 - u) * th) + b * math.sin(u * th)) / math.sin(th)


class Ken(WieldClip):
    """得物の動き1本。blade に道を持ち、三人称と一人称の両方へ焼く"""
    grip = 4.4

    def __init__(self, name, L, loop='once', **k):
        k.setdefault('fade', (3, 4))
        k.setdefault('step', .5 if loop == 'loop' else .25)
        super().__init__('player/' + name, L, loop, **k)
        self.blade, self.look3, self.turns, self.dense, self.osc = [], [], {}, (0, 0), None
        self.hasuji = None      # 刃筋: (当たり, 振りの始まり, 振りの終わり, 始めの刃の向き(三人称, 一人称), 決め打ちの向き)

    def body(self, t, d, e='smooth'):
        self.set(t, e, **{k: v for k, v in d.items()})

    def wire(self, eye_l=None):
        """道をチャンネルへ。最後に1度呼ぶ"""
        tp = [(t, s[0], s[1], e) for t, s, e in self.blade]
        self.ch['hand'] = lambda t: path(tp, t, P0)[0] + self._shake(t)[0]
        self.ch['tip'] = lambda t: norm(path(tp, t, P0)[1] + self._shake(t)[1])
        ew = None
        if self.hasuji:
            e3 = self._edges(lambda t: path(tp, t, P0), P0, 0)
            self.ch['edge'], self.ch['edgew'] = (lambda t: e3(t)[0]), (lambda t: A(e3(t)[1]))
        if self.turns:
            self.add(self._turn)
        fp = [(t, s[2], s[3], e) for t, s, e in self.look3 or self.blade]
        el = [(t, s[4], A(0, 0, -1), e) for t, s, e in self.look3 or self.blade]
        a, b = self.dense
        ts, t = [0.0], 0.0
        while t < self.length - 1e-6:
            t = min(self.length, t + (.34 if a - .1 < t < b else 1.0))
            ts.append(round(t, 3))
        ks = []
        if self.hasuji:
            ew = self._edges(lambda t: path(fp, t, E0), E0, 1)
        for t in ts:
            h, d = path(fp, t, E0)
            q = self._shake(t)
            ks.append((t, h + q[0] * .5, norm(d + q[1] * .4), 'linear', self._elbow(el, t), ew(t) if ew else None))
        self.eye(ks)
        if eye_l:
            self.view('l', eye_l)
        return self

    def _edges(self, at, centre, fp):
        """刃の向き。振る間は刃先の走る向き、前後はそこへ手首を返し、終いは下へ戻す。返り値 t → (向き, 効かせる強さ)"""
        h, a, b, start, fixed, w0, wl = self.hasuji
        L = self.length

        def tip(t):
            p, d = at(t)
            q = p + d * 11
            if self.turns and not fp:
                sp = float(sample(self.turns['spin'], t)[0]) if 'spin' in self.turns else 0.0
                fl = float(sample(self.turns['flip'], t)[0]) if 'flip' in self.turns else 0.0
                R = euler((0, sp, 0)) @ euler((-fl, 0, 0))
                return R, q
            return np.eye(3), q

        def way(t):
            if fixed is not None:
                return A(*fixed[fp if len(fixed) == 2 else 0])
            (Ra, pa), (Rb, pb) = tip(t - .12), tip(t + .12)
            c = A(0, 13, 0) if not fp else A(0, 0, 0)
            v = Rb @ (pb - c) - Ra @ (pa - c)
            v = tip(t)[0].T @ v
            d = at(t)[1]
            return norm(v - d * (v @ d))
        run = [a + (h - a) * .55, a + (h - a) * .8, h, h + (b - h) * .45]
        ks = [(0.0, A(*start[fp]) if start is not None else A(0, -1, 0), w0)]
        w1 = way(run[0])
        ks += [(max(.3, a), w1, 1.0)] + [(t, way(t), 1.0) for t in run]
        ks += [(min(L - 3, b + 3), ks[-1][1], 1.0), (L - .4 if L - .4 > b + 3.4 else L, A(0, -1, 0), wl)]
        self.last_edge = getattr(self, 'last_edge', [None, None])
        self.last_edge[fp] = tuple(ks[-2][1])

        def f(t):
            if t <= ks[0][0]:
                return ks[0][1], ks[0][2]
            for p, q in zip(ks, ks[1:]):
                if t <= q[0]:
                    x = (t - p[0]) / max(1e-6, q[0] - p[0])
                    x = x * x * (3 - 2 * x)
                    d = at(t)[1]
                    u, v = p[1] - d * (p[1] @ d), q[1] - d * (q[1] @ d)
                    if np.linalg.norm(u) < 1e-3 or np.linalg.norm(v) < 1e-3:
                        return q[1], p[2] + (q[2] - p[2]) * x
                    # 刃は棟の側を回らず、刀身のまわりを近い方へ返す
                    return _slerp(norm(u), norm(v), x), p[2] + (q[2] - p[2]) * x
            return ks[-1][1], ks[-1][2]
        return f

    @staticmethod
    def _elbow(keys, t):
        if t <= keys[0][0]:
            return keys[0][1]
        for a, b in zip(keys, keys[1:]):
            if t <= b[0]:
                x = (t - a[0]) / max(1e-6, b[0] - a[0])
                return a[1] + (b[1] - a[1]) * (x * x * (3 - 2 * x))
        return keys[-1][1]

    def _shake(self, t):
        """打った後の揺れ（周期7tick・2往復）と残心の息"""
        if not self.osc:
            return A(0, 0, 0), A(0, 0, 0)
        h, amp = self.osc
        x = t - h - 1.6
        if x <= 0:
            return A(0, 0, 0), A(0, 0, 0)
        out = max(0.0, min(1.0, (self.length - t) / 4)) * amp
        q, br = math.exp(-x * .28) * math.sin(x * 2 * math.pi / 7) * out * min(1, x), (.5 - .5 * math.cos(x * .36)) * out
        return A(0, .8 * q + .25 * br, .2 * q), A(0, .10 * q + .02 * br, 0)

    def _turn(self, t, v):
        """体ごと回す。spin=左回り flip=前回り(正)"""
        sp = float(sample(self.turns['spin'], t)[0]) if 'spin' in self.turns else 0.0
        fl = float(sample(self.turns['flip'], t)[0]) if 'flip' in self.turns else 0.0
        if abs(sp) < 1e-6 and abs(fl) < 1e-6:
            return
        R = euler((0, sp, 0)) @ euler((-fl, 0, 0))
        c = A(0, 13, 0) + v.get('hips_pos', A(0, 0, 0)) * A(1, 1, 1)
        for k in ('hand', 'plant_r'):
            if k in v:
                v[k] = c + R @ (np.asarray(v[k], float) - c)
        v['tip'] = R @ v['tip']
        if 'edge' in v:
            v['edge'] = R @ v['edge']
        for q, m in (('r', -1), ('l', 1)):
            if 'aim_' + q in v:
                v['aim_' + q] = R @ v['aim_' + q]
            f = v.get('foot_' + q)
            if f is not None and abs(fl) < 1e-6:
                p = euler((0, sp, 0)) @ A(f[0], 0, f[2])
                lift = abs(math.sin(math.radians(sp) * 1.0)) * .9 if 6 < abs(sp) % 360 < 354 else 0
                v['foot_' + q] = A(p[0], f[1] + lift, p[2], f[3], f[4] + m * sp)
        near = getattr(self, '_nh', {})
        g = near.get(round(t - self.step, 3), near.get('last', v['hips'] + A(-fl, sp, 0)))
        v['hips'] = near[round(t, 3)] = near['last'] = to_euler(R @ euler(v['hips']), g)
        self._nh = near
        a = ((sp + 180) % 360) - 180
        b = ((fl + 180) % 360) - 180
        # 回る間、顔は体に残り、最後に先に相手へ戻る
        v['lookw'] = A(max(0.0, 1 - max(abs(a), abs(b)) / 70))


def lift(c):
    """足を置き直す間だけ浮かせる"""
    for s in 'rl':
        q = sorted(c.ch.get('foot_' + s, []), key=lambda k: k[0])

        def f(t, v, q=q, k='foot_' + s):
            for a, b in zip(q, q[1:]):
                d = math.hypot(b[1][0] - a[1][0], b[1][2] - a[1][2])
                if a[0] < t < b[0] and d > .5 and a[1][1] < .3 and b[1][1] < .3:
                    x = math.hypot(v[k][0] - a[1][0], v[k][2] - a[1][2]) / d
                    x = min(1, x)
                    v[k] = v[k] + A(0, max(.45, min(1.9, d * .35)) * min(1, 4.5 * x * (1 - x) + (.15 if .02 < x < .98 else 0)), 0, 0, 0)
        c.add(f)


LEAD = dict(hips=1.1, hips_pos=1.0, torso=.8, chest=.5)
FREE_L = dict(arm_l=(-18, 0, -52), forearm_l=(34, 0, 0))


def cut(name, h, L, W, H, F, E, feet=('R', 'R2'), prev=None, s0=None, mid=(), run=2.2, follow=1.7, over=.10, osc=1.0, settle=3.4, off=None, air=False, legs=None, turns=None, cam=(-2, 0, 0), sink=0, push=-1.4,
        fade=(3, 4), free=None, hold=0, ev=(), look=(-1, 0, 0), grip=4.4, eyes=None, end=None, ring=1.0, eye_l=None, cls=None, keep=None, mask='full', rate=1.0, after=(), body0=None, edge=None, edge0=None, w0=None, wl=1.0):
    """W/H/F/E = (置き場, B)。mid=[(t, 置き場[, B])] 途中の通り道。prev=前の手の名前（足と刃をそこから始める）
    after=[(t, 置き場, B[, 補間])] 一太刀の後に続ける二の太刀（時刻は動き出しから）。最後の置き場が終いの姿になる
    s0/body0=溜めの構えから放つ手で、0 tick の刃と体の姿（体は省けば W の姿。沈めた腰のまま放つ）
    off=[(t, 握り)] free=空いた左腕 hold=締めの姿のまま待つ tick。hit は h に入る"""
    c = (cls or Ken)(name, L, mask=mask, fade=fade, air=air)
    c.grip = grip
    w, hh, f, e = W, H, F, E
    tw = h - run
    p = _END.get(prev) if prev else None
    b0 = p['blade'] if p else st(e[0]) if s0 is None else st(s0)
    body0 = p['body'] if p else body0 or (e[1] if s0 is None else w[1])
    sw, sh, sf, se = st(w[0]), st(hh[0]), st(f[0]), st(e[0])
    # 0 tick はもう溜めの途中
    u0 = .45
    start = tuple(path([(0, x, y, 'linear'), (1, x2, y2, 'linear')], u0, cen)[i] for x, y, x2, y2, cen, i in ((b0[0], b0[1], sw[0], sw[1], P0, 0), (b0[0], b0[1], sw[0], sw[1], P0, 1), (b0[2], b0[3], sw[2], sw[3], E0, 0), (b0[2], b0[3], sw[2], sw[3], E0, 1))) + (b0[4] * (1 - u0) + sw[4] * u0,)
    c.blade = [(0, start, 'linear'), (tw, sw, 'out_sine')]
    for m in mid:
        c.blade.append((m[0], st(m[1]), 'linear' if m[0] > tw + .01 else 'inout_sine'))
    c.blade.sort(key=lambda k: k[0])
    deep = _over(sh, sf, over)
    if after:
        sf = st(after[-1][1])
        f = (after[-1][1], after[-1][2])
        first = (st(F[0]), F[1])
        deep = first[0]
        settle = max(settle, after[-1][0] - h - follow + 1.6)
    c.blade += [(h, sh, 'in_quad' if not [m for m in mid if tw < m[0] < h] else 'linear'), (h + follow, deep, 'out_cubic' if not after else 'out_quad'), *[(q[0], st(q[1]), q[3] if len(q) > 3 else 'in_quad') for q in after], (h + follow + settle, sf, 'inout_sine')]
    if hold:
        c.blade.append((h + follow + settle + hold, sf, 'linear'))
    c.blade.append((L, se, 'inout_sine'))
    if eyes:
        c.look3 = [(k[0], st(k[1]) if isinstance(k[1], str) else (sw[0], sw[1], *(A(*q) for q in k[1])), k[2] if len(k) > 2 else 'smooth') for k in eyes]
    c.osc = (h, osc)
    c.dense = (tw, max([h + follow, *[q[0] for q in after]]) + .4)
    for k in w[1]:
        ld = LEAD.get(k, 0)
        a, b, o, z = (np.asarray(q[1].get(k, w[1][k]), float) for q in (w, hh, f, e))
        c.set(0, **{k: np.asarray(body0.get(k, a), float) * (1 - u0) + a * u0})
        c.set(max(.4, tw - ld * .7), 'out_sine', **{k: a})
        for m in mid:
            if len(m) > 2 and k in m[2]:
                c.set(max(.6, m[0] - ld), 'smooth', **{k: np.asarray(m[2][k], float)})
        c.set(h - ld * .35, 'in_quad', **{k: b})
        if after:
            c.set(h + follow - ld * .3, 'out_quad', **{k: np.asarray(first[1].get(k, b), float)})
            for q in after:
                c.set(q[0] - ld * .3, q[3] if len(q) > 3 else 'in_quad', **{k: np.asarray(q[2].get(k, o), float)})
        else:
            c.set(h + follow - ld * .3, 'out_cubic', **{k: o + (o - b) * over})
        c.set(h + follow + settle, 'inout_sine', **{k: o})
        if hold:
            c.set(h + follow + settle + hold, 'inout_sine', **{k: o + (z - o) * .10})
        c.set(L, 'inout_sine', **{k: z})
    # 足
    if legs is None:
        fe = {k: A(*v) for k, v in (p['feet'] if p else ft(feet[0])).items()}
        fh = ft(feet[-1])
        fw = ft(feet[1]) if len(feet) > 2 else None
        for q in ('foot_r', 'foot_l'):
            c.set(0, **{q: fe[q]})
            back = np.linalg.norm((A(*fh[q]) - fe[q])[[0, 2]]) < 1.2
            if fw is not None:
                c.set(max(.8, tw - .3), 'inout_sine', **{q: fw[q]})
                c.set(max(1.0, tw), 'linear', **{q: fw[q]})
            else:
                c.set(max(.5, tw - (.9 if not back else .2)), 'linear', **{q: fe[q]})
            c.set(h - .3, 'inout_sine', **{q: fh[q]})
            c.set(max(h + 5, L - 9), 'linear', **{q: fh[q]})
            c.set(L - .5, 'inout_sine', **{q: ft(end or 'R')[q]})
        c.set(0, **KNEES)
    else:
        for t, d, *x in legs:
            c.set(t, x[0] if x else 'smooth', **d)
    lift(c)
    c.set(0, look=look)
    c.set(0, off=(1,))
    for t, o in off or ():
        c.set(t, 'inout_sine', off=(o,))
    fr = {**FREE_L, **(free or {})}
    if 'aim_l' in fr:
        fr.pop('arm_l', None)
    c.set(0, **fr)
    if turns:
        c.turns = {k: [(t, A(d), (x[0] if x else 'smooth')) for t, d, *x in v] for k, v in turns.items()}
    c.ev([h, 'hit'], *ev)
    x, y, z = cam
    c.cam(rot=[[0, 0, 0, 0], [tw, -x * .5, -y * .6, -z * .5, 'inout_sine'], [h, x, y, z, 'in_quad'], [h + 1.8, x * .6, y * .5, z * .5, 'out_sine'], [h + 7, 0, 0, 0, 'inout_sine'], [L, 0, 0, 0]],
          pos=[[0, 0, 0, 0], [tw, 0, sink * .25, -push * .5, 'inout_sine'], [h, 0, -sink, push, 'in_quad'], [h + 4 + hold * .6, 0, -sink * .75, push * .4, 'out_sine'], [L, 0, 0, 0, 'inout_sine']])
    if edge is not None:
        last = after[-1][0] if after else h + follow
        c.hasuji = (h, tw, last, edge0 or (p or {}).get('edge'), None if edge == 'way' else edge, w0 if w0 is not None else 0.0 if s0 is not None else 1.0, wl)
    c.wire(eye_l)
    _END[name] = dict(edge=getattr(c, 'last_edge', None), blade=sf, body={k: np.asarray(v, float) for k, v in {**w[1], **hh[1], **f[1]}.items()}, feet=ft(feet[-1]) if legs is None else FEET['R'])
    return c


def _over(a, b, k):
    """行き過ぎ: a→b の弧をさらに k だけ延ばす"""
    out = []
    for i, cen in ((0, P0), (2, E0)):
        pa, pb = a[i] - cen, b[i] - cen
        la, lb = np.linalg.norm(pa), np.linalg.norm(pb)
        out.append(cen + arc_rot(norm(pa + (pb - pa) * (1 - k)), norm(pb)) @ (pb / lb) * lb)
        d0, d1 = norm(a[i + 1]), norm(b[i + 1])
        out.append(arc_rot(_slerp(d0, d1, 1 - k), d1) @ d1)
    return (*out, b[4])


def pose_loop(name, L, keys, feet='R', off=1, free=None, look=(-1, 0, 0), fade=(4, 5), sway=1.0, legs=None, grip=4.4, eye_l=None, edge=None, **k):
    """構えの輪。keys=(置き場, B)。息と重心の移りは自動"""
    c = Ken(name, L, 'loop', fade=fade, **k)
    c.grip = grip
    s, b = st(keys[0]), keys[1]
    for i in range(5):
        t = L * i / 4
        a, z = math.sin(i * math.pi / 2), math.cos(i * math.pi / 2)
        n = (s[0] + A(.10 * a, .45 * a * sway, .15 * z - .15), norm(s[1] + A(.02 * z - .02, .035 * a, .01 * z - .01) * sway), s[2] + A(.12 * z - .12, .30 * a, 0), norm(s[3] + A(.015 * z, .03 * a, 0)), s[4])
        c.blade.append((t, n, 'smooth' if False else 'inout_sine'))
        c.set(t, **{q: np.asarray(v, float) + {'hips_pos': A(.55 * a, -.25 + .25 * z, 0), 'chest': A(2.2 * a, 1.2 * z - 1.2, .6 * a), 'torso': A(.8 * a, 0, 0)}.get(q, A(0, 0, 0)) * sway for q, v in b.items()})
    fe = ft(feet)
    if edge is not None:
        c.hasuji = (L / 2, 0, L, (edge, edge), (edge, edge), 1.0, 1.0)
    c.set(0, **fe, **KNEES, look=look, off=(off,), **{**({} if 'aim_l' in (free or {}) else FREE_L), **(free or {})})
    c.dense = (0, 0)
    c.wire(eye_l)
    return c
