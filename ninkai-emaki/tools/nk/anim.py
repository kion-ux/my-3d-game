"""動きの制作。姿勢キー・足と手のIK・遅れ(オーバーラップ)を書くと、焼き込んで Clip JSON(FORMATS §3)にする。

    c = Clip('player/combo_1', 10)
    c.key(0, STANCE)
    c.key(2, STANCE, chest=(-4, -34, 0), arm_r=(-30, 0, 12), ease='out_cubic')     # 溜め
    c.key(3, STANCE, chest=(-10, 40, 0), arm_r=(88, 0, 0), ease='out_expo')        # 打つ
    c.save()

チャンネル名と意味
  <骨>            回転(度)。FORMATS §2 の骨名。値は束縛姿勢からの差
  <骨>_pos        移動(px)。例 hips_pos=(0,-2,0)
  foot_r_pos      加算クリップで、足を置く場所のずれ(px)。体を動かしても足は床に残り、この分だけ動く（BodyMoves が読む）
  foot_r / _l     足裏の目標 (x, y, z[, つま先の上下, つま先の外向き])。モデル座標。脚の角度は自動で解く
  knee_r / _l     膝の向き(度, 外が正)
  leg_r + shin_r  足の目標の代わりに角度で書く（その脚で foot が一度も使われない時、または footw_r=0 の間）
  reach_r / _l    手首の目標 (x,y,z)。胸の座標(束縛姿勢)。 reachw_r で重み(0..1)
  plant_r / _l    手首の目標 (x,y,z)。モデル座標（地面に手をつく等）。 plantw_r で重み
  elbow_r / _l    肘の張り(度, 外が正)
  aim_r / _l      肩から手首への向き (x,y,z)。モデル座標なので、胸をどれだけ捻っても腕の向きは変わらない。曲げは forearm_r で書く。 aimw_r で重み
                  elbow_r=90 で肘が上がり手が下を向く、-90 で手が上を向く（腕を真横へ出した時）
  blade_r / _l    持った刃の向き (x,y,z)。モデル座標。腕がどこにあっても刃先がそちらを指すよう手首を解く。書くと hand の代わりになる。 bladew_r で重み
  look            顔の向き(度)。モデル座標。体がどれだけ捻れても視線を保つ。書くと head の代わりになる。 lookw で重み
時間は tick。補間名は Java の Ease と同じ。
"""
import json
import math
import os

import numpy as np

from . import ASSETS
from .mathx import HUMANOID, euler, norm, skeleton, to_euler

BONES = [(n, p, v, (0, 0, 0)) for n, p, v in HUMANOID]
PIV = {n: np.array(v, float) for n, _, v in HUMANOID}


# ---- 補間（Java の Ease と同じ式） ----------------------------------------------
def ease(name, x):
    if x <= 0:
        return 0.0
    if x >= 1:
        return 1.0
    t, u = x, 1 - x
    p = {'quad': 2, 'cubic': 3, 'quart': 4}
    if name in ('linear', 'smooth'):
        return t
    if name == 'step':
        return 0.0
    kind, fn = name.split('_')
    if fn in p:
        n = p[fn]
        return t ** n if kind == 'in' else 1 - u ** n if kind == 'out' else (2 ** (n - 1) * t ** n if t < .5 else 1 - 2 ** (n - 1) * u ** n)
    if fn == 'sine':
        return {'in': 1 - math.cos(t * math.pi / 2), 'out': math.sin(t * math.pi / 2), 'inout': .5 - .5 * math.cos(t * math.pi)}[kind]
    if fn == 'expo':
        return {'in': 2 ** (10 * t - 10), 'out': 1 - 2 ** (-10 * t), 'inout': 2 ** (20 * t - 10) / 2 if t < .5 else (2 - 2 ** (-20 * t + 10)) / 2}[kind]
    if fn == 'back':
        if kind == 'in':
            return 2.70158 * t ** 3 - 1.70158 * t * t
        if kind == 'out':
            return 1 - 2.70158 * u ** 3 + 1.70158 * u * u
        c = 2.5949095
        return 4 * t * t * ((c + 1) * 2 * t - c) / 2 if t < .5 else (4 * u * u * ((c + 1) * -2 * u + c) + 2) / 2
    if name == 'out_elastic':
        return 2 ** (-10 * t) * math.sin((t * 10 - .75) * (2 * math.pi / 3)) + 1
    if name == 'out_bounce':
        n, d = 7.5625, 2.75
        if t < 1 / d:
            return n * t * t
        for a, b in ((1.5, .75), (2.25, .9375), (2.625, .984375)):
            if t < {1.5: 2, 2.25: 2.5, 2.625: 9}[a] / d:
                t -= a / d
                return n * t * t + b
    raise ValueError(f'補間名が不明: {name}')


def _cat(p0, p1, p2, p3, t):
    return .5 * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (3 * p1 - p0 - 3 * p2 + p3) * t ** 3)


def sample(keys, t, loop=False):
    """[(t, 値の配列, 補間)] を Java の Track.sample と同じ規則で引く"""
    n = len(keys)
    if n == 1 or t <= keys[0][0]:
        return np.array(keys[0][1], float)
    if t >= keys[-1][0]:
        return np.array(keys[-1][1], float)
    hi = 1
    while keys[hi][0] <= t:
        hi += 1
    lo = hi - 1
    span = keys[hi][0] - keys[lo][0]
    a = 1.0 if span <= 0 else (t - keys[lo][0]) / span
    v0, v1, e = np.asarray(keys[lo][1], float), np.asarray(keys[hi][1], float), keys[hi][2]
    if e == 'smooth':
        p0 = lo - 1 if lo > 0 else n - 2 if loop and n > 2 else lo
        p3 = hi + 1 if hi < n - 1 else 1 if loop and n > 2 else hi
        return _cat(np.asarray(keys[p0][1], float), v0, v1, np.asarray(keys[p3][1], float), a)
    return v0 + (v1 - v0) * ease(e, a)


def _track(js):
    """JSON のキー列 → sample() 用"""
    out = []
    for k in js:
        e = k[-1] if isinstance(k[-1], str) else 'linear'
        v = [float(x) for x in (k[1:-1] if isinstance(k[-1], str) else k[1:])]
        if len(v) < 3:
            v = v + [v[-1]] * (3 - len(v))
        out.append((float(k[0]), v, e))
    return out


# ---- IK ---------------------------------------------------------------------
def _align(e, d, x):
    """局所ベクトル e を d へ、局所X軸をなるべく x へ向ける回転"""
    d = norm(d)
    x = np.asarray(x, float)
    x = x - d * np.dot(d, x)
    if np.linalg.norm(x) < 1e-4:
        x = np.cross(d, [0, 0, 1.0])
    x = norm(x)
    le = norm(e)
    lx = norm(np.array([1.0, 0, 0]) - le * le[0])
    A = np.stack([lx, le, np.cross(lx, le)], 1)
    B = np.stack([x, d, np.cross(x, d)], 1)
    return B @ A.T


def solve_chain(D, U, F, sign, x):
    """2本骨。D=付け根→目標, U,F=上下の骨の束縛ベクトル, sign=曲げの向き(肘+1/膝-1)。返り値 (回転3x3, 曲げ角度, 足りない距離)"""
    L = np.linalg.norm(D)
    lo, hi = 0.0, 160.0

    def e(b):
        return U + euler((sign * b, 0, 0)) @ F
    mx = np.linalg.norm(e(0))
    if L >= mx:
        b = 0.0
    else:
        for _ in range(30):
            m = (lo + hi) / 2
            if np.linalg.norm(e(m)) > L:
                lo = m
            else:
                hi = m
        b = (lo + hi) / 2
    return _align(e(b), D, x), sign * b, max(0.0, L - mx)


def apply_arm_ik(pose, side, target, hand_rot, w, space='chest', elbow=0.0, stretch=True, near=None, x_ref=None):
    """手首を target へ。pose を書き換える。space='chest' は胸の束縛座標、'model' はモデル座標。"""
    if w <= 0:
        return
    s = 1 if side == 'r' else -1
    M = skeleton(BONES, pose)
    C = M['chest']
    Ci = np.linalg.inv(C)
    if space == 'chest':
        T = np.asarray(target, float)
        Rt = euler(hand_rot) if hand_rot is not None else None
    else:
        T = (Ci @ np.append(target, 1))[:3]
        Rt = C[:3, :3].T @ euler(hand_rot) if hand_rot is not None else None
    H = PIV['arm_' + side].copy()
    U, F = PIV['forearm_' + side] - H, PIV['hand_' + side] - PIV['forearm_' + side]
    d = T - H
    reach = np.linalg.norm(U + F)
    sh = np.zeros(3)
    if np.linalg.norm(d) > reach:
        over = np.linalg.norm(d) - reach
        sh = norm(d) * min(over, 2.5)
        d = d - sh
    x = euler((0, s * elbow, 0)) @ np.array([1.0, 0, 0]) if x_ref is None else np.asarray(x_ref, float)
    R, b, rest = solve_chain(d, U, F, 1, x)
    k = min(1.25, 1 + rest / reach) if stretch else 1.0
    ar, fr, hr = 'arm_' + side, 'forearm_' + side, 'hand_' + side
    cur = {n: np.asarray(pose.get(n, {}).get('rot', (0, 0, 0)), float) for n in (ar, fr, hr)}
    er = to_euler(R, near if near is not None else cur[ar])

    def setr(n, v, extra=None):
        p = dict(pose.get(n, {}))
        p['rot'] = cur[n] + (np.asarray(v, float) - cur[n]) * w
        if extra:
            p.update(extra)
        pose[n] = p
    setr(ar, er, {'pos': np.asarray(pose.get(ar, {}).get('pos', (0, 0, 0)), float) * (1 - w) + sh * w, **({'scl': np.array([1, 1 + (k - 1) * w, 1])} if k > 1.001 else {})})
    setr(fr, (b, 0, 0))
    if Rt is not None:
        setr(hr, to_euler((R @ euler((b, 0, 0))).T @ Rt, cur[hr]))


SIGN_ANCHOR = np.array([0, 18.5, -8.0])


def sign_ik(pose, side, pos, rot, w, world=None, ext=0.0):
    """印アンカー座標の手首へ腕を届かせる。Java の NkHumanoidPose#solve と同じ手順（肘は外側の下、足りなければ肩を最大2.5px、残りは1.25倍まで伸ばす）。world=モデル座標の目標"""
    if w <= .01:
        return
    s = 1 if side == 'r' else -1
    ar, fr, hr = 'arm_' + side, 'forearm_' + side, 'hand_' + side
    M = skeleton(BONES, pose)
    C = M['chest']
    CR = C[:3, :3]
    anchor = (C @ np.append(SIGN_ANCHOR, 1))[:3]
    target = anchor + CR @ np.asarray(pos, float) if world is None else np.asarray(world, float)
    A = M[ar]
    sh = (A @ np.append(PIV[ar], 1))[:3]
    ax = A[:3, 0].copy()
    ox = PIV[fr][0] - PIV[ar][0]
    U, Lw = abs(PIV[fr][1] - PIV[ar][1]), abs(PIV[hr][1] - PIV[fr][1]) + ext      # ext=3 で腕の先の面までを一本として届かせる
    reach, up, shift, stretch = U + Lw, sh.copy(), 0.0, 1.0
    for k in range(4):
        base = up + ox * ax
        d3 = target - base
        d = np.linalg.norm(d3)
        if d < 1e-3:
            return
        if k == 1 and d > reach:
            shift = min(2.5, d - reach)
            up = up + d3 * (shift / d)
            base = up + ox * ax
            d3 = target - base
            d = np.linalg.norm(d3)
        dr = d3 / d
        stretch = min(1.25, d / reach) if d > reach else 1.0
        la, lb = U * stretch, Lw * stretch
        ln = min(d, (la + lb) * .9999)
        co = float(np.clip((la * la + ln * ln - lb * lb) / (2 * la * ln), -1, 1))
        si = math.sqrt(1 - co * co)
        pole = CR @ np.array([s * .75, -1, .35])
        pole = pole - dr * np.dot(pole, dr)
        pole = norm(pole) if np.dot(pole, pole) > 1e-6 else ax
        elbow = base + co * la * dr + si * la * pole
        y = norm(base - elbow)
        z = norm(pole - y * np.dot(pole, y))
        ax = norm(np.cross(y, z))
        z = np.cross(ax, y)
    R = np.stack([ax, y, z], 1)

    def mix(n, q):
        cur = euler(pose.get(n, {}).get('rot', (0, 0, 0)))
        p = dict(pose.get(n, {}))
        p['rot'] = to_euler(slerp_m(cur, q, w), np.asarray(p.get('rot', (0, 0, 0)), float))
        pose[n] = p
        return p
    p = mix(ar, CR.T @ R)
    if shift > 0:
        p['pos'] = np.asarray(p.get('pos', (0, 0, 0)), float) + w * (CR.T @ (up - sh))
    v = R.T @ norm(target - elbow)
    bend = max(0.0, math.degrees(math.atan2(-v[2], -v[1])))
    mix(fr, euler((bend, 0, 0)))
    if stretch > 1:
        k = 1 + (stretch - 1) * w
        p['scl'] = np.asarray(p.get('scl', (1, 1, 1)), float) * [1, k, 1]
        h = dict(pose.get(hr, {}))
        h['scl'] = np.asarray(h.get('scl', (1, 1, 1)), float) * [1, 1 / k, 1]
        pose[hr] = h
    if rot is not None:
        # 前腕の向き（伸ばしの拡大を除く）
        F = CR @ euler(pose[ar]['rot']) @ euler(pose[fr]['rot'])
        mix(hr, F.T @ CR @ euler(rot))


def slerp_m(a, b, w):
    """回転行列の球面補間"""
    if w >= 1:
        return b
    d = a.T @ b
    an = math.acos(float(np.clip((np.trace(d) - 1) / 2, -1, 1)))
    if an < 1e-6:
        return b
    k = np.array([d[2, 1] - d[1, 2], d[0, 2] - d[2, 0], d[1, 0] - d[0, 1]]) / (2 * math.sin(an))
    K = np.array([[0, -k[2], k[1]], [k[2], 0, -k[0]], [-k[1], k[0], 0]])
    t = an * w
    return a @ (np.eye(3) + math.sin(t) * K + (1 - math.cos(t)) * K @ K)


def pose_at(js, t):
    """Clip JSON の時刻 t の姿勢 {骨: {rot,pos,scl}}。印アンカーIKも反映する（三人称）。"""
    L = js['length']
    loop = js.get('loop', 'once') == 'loop'
    if loop and L > 0:
        t = t % L if abs(t - L) > 1e-6 else t
    t = min(t, L)
    pose = {}
    for n, tr in js.get('bones', {}).items():
        pose[n] = {k: sample(_track(tr[k]), t, loop) for k in ('rot', 'pos', 'scl') if k in tr}
    for s in 'rl':
        h = js.get('ik', {}).get(s)
        if h:
            w = float(sample(_track(h['w']), t, loop)[0]) if 'w' in h else 1.0
            pos = sample(_track(h['pos']), t, loop) if 'pos' in h else np.zeros(3)
            rot = sample(_track(h['rot']), t, loop) if 'rot' in h else None
            sign_ik(pose, s, pos, rot, w)
    return pose


# ---- 制作 -------------------------------------------------------------------
def mirror_channels(p):
    """姿勢の左右反転"""
    out = {}
    for k, v in p.items():
        n = k[:-2] + '_l' if k.endswith('_r') else k[:-2] + '_r' if k.endswith('_l') else k
        n = n.replace('_r_pos', '_L_pos').replace('_l_pos', '_r_pos').replace('_L_pos', '_l_pos')
        v = tuple(v) if isinstance(v, (tuple, list, np.ndarray)) else v
        base = k.rsplit('_', 1)[0] if k[-2:] in ('_r', '_l') else k
        if base in ('foot',):
            v = (-v[0],) + tuple(v[1:])
        elif base in ('reach', 'plant', 'aim') or k.endswith('_pos'):
            v = (-v[0], v[1], v[2])
        elif isinstance(v, tuple) and len(v) == 3:
            v = (v[0], -v[1], -v[2])
        out[n] = v
    return out


class Clip:
    def __init__(self, path, length, loop='once', mask='auto', fade=(2, 4), step=.5, speed=0.0, air=False, sign=0):
        """sign: 直前に結んだ印をこのtickまで腕に残す。speed: 走りの速さ(px/tick)。接地中の足がこの速さで後ろへ流れるか検査する。air=True は地面の検査をしない。"""
        self.path, self.length, self.loop, self.mask, self.fade, self.step = path, float(length), loop, mask, fade, step
        self.speed, self.air, self.sign = speed, air, sign
        self.ch, self.fns, self.delay, self.events, self.wraps = {}, [], {}, [], {}
        self.iks, self.fp = {}, {}
        self.warnings = []
        self._js = None

    # 書き込み
    def set(self, t, ease='smooth', **ch):
        """時刻 t に、書いたチャンネルだけキーを打つ"""
        for k, v in ch.items():
            v = np.atleast_1d(np.asarray(v, float))
            if k in ('foot_r', 'foot_l') and len(v) < 5:
                v = np.concatenate([v, np.zeros(5 - len(v))])
            self.ch.setdefault(k, []).append((float(t), v, ease))
        self._js = None
        return self

    def key(self, t, *poses, ease='smooth', **ch):
        """姿勢キー。辞書を左から重ね、最後に個別指定で上書きして、全チャンネルに打つ"""
        p = {}
        for q in poses:
            p.update(q)
        p.update(ch)
        return self.set(t, ease, **p)

    def hold(self, a, b, drift=None):
        """a の姿勢を b まで保つ。drift={チャンネル: 差分} でわずかに流し続ける（止め絵にしない）"""
        self.held = (a, b)
        for k, ks in list(self.ch.items()):
            v = [q for q in ks if abs(q[0] - a) < 1e-6]
            if v:
                d = np.asarray((drift or {}).get(k, 0), float)
                nv = v[-1][1].copy()
                nv[:len(np.atleast_1d(d))] += d
                ks.append((float(b), nv, 'out_sine'))
        return self

    def cyc(self, name, pts, off=0.0):
        """周期チャンネル。pts=[(位相0..1, 値…)…] を滑らかな閉曲線で結ぶ。off は位相のずれ。"""
        P = sorted(((p[0] + off) % 1.0, np.array(p[1:], float)) for p in pts)
        n = len(P)

        def f(t):
            u = (t / self.length) % 1.0
            i = max([j for j in range(n) if P[j][0] <= u + 1e-9], default=n - 1)
            a, b = P[i], P[(i + 1) % n]
            t0, t1 = a[0], b[0] + (1 if b[0] <= a[0] else 0)
            uu = u + (1 if u < t0 - 1e-9 else 0)
            w = (uu - t0) / (t1 - t0)
            p0, p3 = P[(i - 1) % n], P[(i + 2) % n]
            tm = t0 - ((t0 - p0[0]) % 1.0 or 1.0)
            tp = t1 + ((p3[0] - t1) % 1.0 or 1.0)
            m0 = (b[1] - p0[1]) / (t1 - tm) * (t1 - t0)      # 不等間隔のエルミート
            m1 = (p3[1] - a[1]) / (tp - t0) * (t1 - t0)
            h = w * w * (3 - 2 * w)
            return a[1] * (1 - h) + b[1] * h + m0 * (w ** 3 - 2 * w * w + w) + m1 * (w ** 3 - w * w)
        self.ch[name] = f
        return self

    def add(self, fn):
        """fn(t, 値の辞書) で毎サンプル手を加える（呼吸・震え）"""
        self.fns.append(fn)
        return self

    def breathe(self, amp=1.0, cycles=1, phase=0.0):
        w = 2 * math.pi * cycles / self.length

        def f(t, v):
            s, c = math.sin(w * t + phase), math.sin(w * t + phase - .9)
            for k, d in (('chest', (1.6 * s, 0, 0)), ('torso', (-.5 * s, 0, 0)), ('head', (-1.1 * c, 0, 0)), ('hips_pos', (0, .16 * s, 0)), ('arm_r', (1.0 * c, 0, 1.3 * s)), ('arm_l', (1.0 * c, 0, -1.3 * s))):
                v[k] = v.get(k, np.zeros(3)) + np.array(d) * amp
        return self.add(f)

    def settle(self, amp=1.0, at=None, end=None):
        """決めの直後の余勢。勢いが 体→腕→頭 の順に抜けて2回ほど揺り戻し、そのあとも呼吸で流れ続ける。at..end を省くと最後の hold() の区間"""
        a, b = (at, end) if at is not None else self.held
        L = self.length

        def f(t, v):
            x = t - a
            if x <= 0:
                return
            out = 1.0 if t < b else max(0.0, 1 - (t - b) / max(1e-6, (L - b) * .7))
            q = lambda d: 0.0 if x <= d else math.exp(-(x - d) * .30) * math.sin((x - d) * 1.15) * out * amp
            br = (.5 - .5 * math.cos(min(x, 40) * .42)) * out * amp
            for k, d in (('hips_pos', (0, .75 * q(0) + .35 * br, 0)), ('hips', (1.2 * q(0), 0, 0)), ('torso', (1.8 * q(.4) + .8 * br, 0, 0)), ('chest', (3.2 * q(.8) + 2.2 * br, 1.6 * q(.8), 0))):
                if k in v:
                    v[k] = v[k] + np.array(d)
            for k, d, y in (('aim_r', 1.3, .085), ('aim_l', 1.8, .11)):
                if k in v:
                    v[k] = v[k] + np.array([0, y * q(d) + .035 * br, 0]) * np.linalg.norm(v[k])
            if 'look' in v:
                v['look'] = v['look'] + np.array([1.6 * q(2.0), 0, 0])
        return self.add(f)

    def tremble(self, amp=.6, a=0, b=1e9, bones=('chest', 'arm_r', 'arm_l', 'head')):
        """力みの震え（決まった並びなので毎回同じ）"""
        n = max(1, int(self.length))

        def f(t, v):
            if a <= t <= b:
                k = int(round(t * 2)) % (2 * n)
                for i, bn in enumerate(bones):
                    v[bn] = v.get(bn, np.zeros(3)) + amp * np.array([math.sin(k * 2.7 + i * 1.7), math.sin(k * 3.9 + i), math.sin(k * 4.7 + i * 2.3)])
        return self.add(f)

    def steps(self, lift=1.5, hold=True):
        """踏み替えの仕上げ。足を置き直す間だけ、速さに応じて足を浮かせる（床を滑らせない）。
        hold=True: 2つ目のキー（溜めの頂点）まで足を元の場所に残し、体が動いてから足が出る"""
        T = sorted({q[0] for ks in self.ch.values() if not callable(ks) for q in ks})
        for s in 'rl':
            ks = self.ch.get('foot_' + s)
            if ks and not callable(ks):
                if hold and len(T) > 2 and not any(q[0] == T[1] for q in ks):
                    ks.append((T[1], ks[0][1].copy(), 'linear'))
                q = sorted(ks, key=lambda k: k[0])

                def f(t, v, q=q, k='foot_' + s):
                    if v[k][1] < .3:
                        for a, b in zip(q, q[1:]):
                            d = math.hypot(b[1][0] - a[1][0], b[1][2] - a[1][2])
                            if a[0] < t < b[0] and d > .8:
                                w = v[k] - a[1]
                                u = min(1, math.hypot(w[0], w[2]) / d)
                                v[k] = v[k] + np.array([0, min(lift, d * .4) * 4 * u * (1 - u), 0, 0, 0])
                self.add(f)
        return self

    def lag(self, **d):
        """チャンネルごとの遅れ(tick)。体幹→腕→手の順に遅らせて、振りの余韻を作る。"""
        self.delay.update(d)
        return self

    def wrap(self, bone, t, rot=(0, 0, 0)):
        """t で角度を1回転ぶん戻す（宙返りの終わり）。見た目は変わらない。rot=差分(度)"""
        self.wraps[bone] = (t, np.array(rot, float))
        return self

    def ev(self, *e):
        self.events += [list(x) for x in e]
        return self

    def ik(self, side, pos, rot=None, w=None):
        """印アンカー座標の手首（一人称・三人称共用）。pos=[(t,x,y,z,補間)…]"""
        o = {'pos': [list(k) for k in pos]}
        if rot:
            o['rot'] = [list(k) for k in rot]
        if w:
            o['w'] = [list(k) for k in w]
        self.iks[side] = o
        return self

    def view(self, side, keys, w=None):
        """一人称の腕。keys=[(t, 手首, 肘, ひねり, 補間)…]。手首・肘は視点座標 px（右+X 上+Y 奥-Z）。
        前腕は肘→手首の向きに置かれる。画面の切れ目を見せないよう、肘は必ず画面の外へ。
        ひねり: 0=親指が上, 90=甲が上, -90=掌が上, 180=親指が下（左右同じ感覚で書ける）"""
        o, near = {'pos': [], 'rot': []}, None
        sg = 1 if side == 'r' else -1
        for k in keys:
            t, wr, el, roll = k[0], np.asarray(k[1], float), np.asarray(k[2], float), k[3]
            e = k[4] if len(k) > 4 else 'smooth'
            y = norm(el - wr)                       # 手の +Y は肘の方
            z = np.array([0, -1.0, 0]) + y * y[1]   # 親指(-Z)が上
            z = norm(z) if np.linalg.norm(z) > 1e-3 else np.array([0, 0, 1.0])
            R = np.stack([np.cross(y, z), y, z], 1) @ euler((0, sg * roll, 0))
            r = to_euler(R, near if near is not None else (100, 0, 0))
            near = r
            o['pos'].append([t, *[round(float(v), 3) for v in wr], e])
            o['rot'].append([t, *[round(float(v), 2) for v in r], e])
        if w:
            o['w'] = [list(x) for x in w]
        self.fp[side] = o
        return self

    def cam(self, rot=None, pos=None):
        """一人称カメラの揺れ。控えめに（3度以内）"""
        o = {}
        if rot:
            o['rot'] = [list(k) for k in rot]
        if pos:
            o['pos'] = [list(k) for k in pos]
        self.fp['cam'] = o
        return self

    # 評価
    def channels(self, t):
        v = {}
        L, loop = self.length, self.loop == 'loop'
        for k, ks in self.ch.items():
            d = self.delay.get(k, 0)
            u = t - d
            if loop:
                u = u % L if abs(u - L) > 1e-9 else L
            if callable(ks):
                v[k] = ks(u)
                continue
            ks = sorted(ks, key=lambda q: q[0])
            v[k] = sample(ks, max(0.0, u), loop)
        for f in self.fns:
            f(t, v)
        return v

    def solve(self, t, near=None):
        """時刻 t の骨の姿勢（IK 済み）"""
        near = near or {}
        v = self.channels(t)
        pose = {}
        for n, _, _ in HUMANOID:
            p = {}
            if n in v:
                p['rot'] = v[n]
            if n + '_pos' in v:
                p['pos'] = v[n + '_pos']
            if n + '_scl' in v:
                p['scl'] = v[n + '_scl']
            if p:
                pose[n] = p
        if 'look' in v or 'aim_r' in v or 'aim_l' in v:
            C = skeleton(BONES, pose)['chest'][:3, :3]
            if 'look' in v:
                w = float(v.get('lookw', [1])[0])
                h = np.asarray(pose.get('head', {}).get('rot', (0, 0, 0)), float)
                g = np.clip(to_euler(C.T @ euler(v['look']), near.get('head', np.zeros(3))), (-72, -82, -42), (72, 82, 42))
                pose.setdefault('head', {})['rot'] = h + (g - h) * w
            for s in 'rl':
                w = float(np.clip(v.get('aimw_' + s, [1])[0], 0, 1))
                if 'aim_' + s not in v or w <= 0:
                    continue
                b = float(pose.get('forearm_' + s, {}).get('rot', (0, 0, 0))[0])
                e = PIV['forearm_' + s] - PIV['arm_' + s] + euler((b, 0, 0)) @ (PIV['hand_' + s] - PIV['forearm_' + s])
                x = euler((0, (1 if s == 'r' else -1) * float(v.get('elbow_' + s, [0])[0]), 0)) @ np.array([1.0, 0, 0])
                a0 = np.asarray(pose.get('arm_' + s, {}).get('rot', (0, 0, 0)), float)
                a1 = to_euler(_align(e, C.T @ np.asarray(v['aim_' + s], float), x), near.get('arm_' + s, a0))
                pose.setdefault('arm_' + s, {})['rot'] = a1 if w >= 1 else to_euler(slerp_m(euler(a0), euler(a1), w), a1)
        for s in 'rl':
            sg = 1 if s == 'r' else -1
            f = v.get('foot_' + s)
            if f is not None:
                w = float(v.get('footw_' + s, [1])[0])
                M = skeleton(BONES, pose)
                Hm = M['hips']
                H = (Hm @ np.append(PIV['leg_' + s], 1))[:3]
                yaw = float(v.get('knee_' + s, [0])[0])
                hx = Hm[:3, :3] @ np.array([1.0, 0, 0])
                hx = np.array([hx[0], hx[1] * .35, hx[2]])
                x = euler((0, -sg * (yaw + f[4] * .5), 0)) @ norm(hx)
                T = np.asarray(f[:3], float)
                R, b, rest = solve_chain(T - H, np.array([0, -6.0, 0]), np.array([0, -6.0, 0]), -1, x)
                loc = Hm[:3, :3].T @ R
                nl = near.get('leg_' + s, np.zeros(3))
                rot, bend = to_euler(loc, nl), np.array([b, 0, 0])
                if w < 1:
                    a0 = np.asarray(pose.get('leg_' + s, {}).get('rot', (0, 0, 0)), float)
                    b0 = np.asarray(pose.get('shin_' + s, {}).get('rot', (0, 0, 0)), float)
                    rot, bend = a0 + (rot - a0) * w, b0 + (bend - b0) * w
                pose['leg_' + s] = {'rot': rot}
                pose['shin_' + s] = {'rot': bend}
                # 足首: 足裏を指定の傾き(つま先上げが正)と向きに保つ。自作モデルの foot_r/_l 用（プレイヤーには無い）
                M = skeleton(BONES, pose)
                S = M['shin_' + s][:3, :3]
                want = euler((0, -sg * f[4], 0)) @ euler((f[3], 0, 0))
                ft = to_euler(S.T @ want, near.get('foot_' + s, np.zeros(3)))
                pose['foot_' + s] = {'rot': np.clip(ft, -70, 70) * w}
                self._miss = max(getattr(self, '_miss', 0), rest * w)
            elif 'ankle_' + s in v:
                pose['foot_' + s] = {'rot': v['ankle_' + s]}
            for kind, sp in (('reach', 'chest'), ('plant', 'model')):
                g = v.get(f'{kind}_{s}')
                if g is not None:
                    w = float(np.clip(v.get(f'{kind}w_{s}', [1])[0], 0, 1))
                    hr = v.get('palm_' + s)
                    apply_arm_ik(pose, s, g, hr, w, sp, float(v.get('elbow_' + s, [0])[0]), stretch=False, near=near.get('arm_' + s))
        for s in 'rl':
            w = float(np.clip(v.get('bladew_' + s, [1])[0], 0, 1))
            if 'blade_' + s not in v or w <= 0:
                continue
            hn = 'hand_' + s
            d = norm(skeleton(BONES, pose)['forearm_' + s][:3, :3].T @ np.asarray(v['blade_' + s], float))
            c = float(np.clip(-d[2], -1, 1))
            ax = np.array([d[1], -d[0], 0.0])                       # (0,0,-1) から d への最短の回し
            ax = norm(ax) if np.linalg.norm(ax) > 1e-4 else np.array([1.0, 0, 0])
            k = np.array([[0, -ax[2], ax[1]], [ax[2], 0, -ax[0]], [-ax[1], ax[0], 0]])
            R = np.eye(3) + math.sqrt(max(0, 1 - c * c)) * k + (1 - c) * k @ k
            h0 = np.asarray(pose.get(hn, {}).get('rot', (0, 0, 0)), float)
            pose.setdefault(hn, {})['rot'] = to_euler(R if w >= 1 else slerp_m(euler(h0), R, w), near.get(hn, h0))
        return pose

    def bake(self):
        ts = list(np.round(np.arange(0, self.length + 1e-6, self.step), 4))
        if ts[-1] < self.length:
            ts.append(self.length)
        self._miss = 0
        tr, near = {}, {}
        for t in ts:
            p = self.solve(t, near)
            for n, q in p.items():
                for k, val in q.items():
                    tr.setdefault(n, {}).setdefault(k, {})[t] = np.array(val, float)
                if 'rot' in q:
                    near[n] = q['rot']
        self.poses = None
        bones = {}
        for n, ks in tr.items():
            o = {}
            for k, d in ks.items():
                rest = 1.0 if k == 'scl' else 0.0
                T = sorted(d)
                X = np.array([d[t] for t in T])
                if np.abs(X - rest).max() < (.05 if k == 'rot' else .004):
                    continue
                tol = {'rot': .30, 'pos': .025, 'scl': .004}[k]
                idx = _reduce(np.array(T), X, tol)
                keys = [[_r(T[i], 2), *(_r(x, 2) for x in X[i])] for i in idx]
                if k == 'rot' and n in self.wraps:
                    tw, dr = self.wraps[n]
                    a = [q for q in keys if q[0] < tw]
                    v = np.array([np.interp(tw, T, X[:, c]) for c in range(3)])
                    b = [[q[0], *(_r(x + e) for x, e in zip(q[1:], dr))] for q in keys if q[0] > tw]
                    keys = a + [[tw, *map(_r, v)], [tw, *map(_r, v + dr), 'step']] + b
                o[k] = keys
            if o:
                bones[n] = o
        return bones

    def to_json(self):
        if self._js is not None:
            return self._js
        o = {'length': _r(self.length), 'loop': self.loop, 'mask': self.mask, 'fade': list(self.fade), 'bones': self.bake()}
        if self.sign:
            o['sign'] = self.sign
        if self.iks:
            o['ik'] = self.iks
        if self.fp:
            o['fp'] = self.fp
        if self.events:
            o['events'] = sorted(self.events, key=lambda e: e[0])
        self._js = o
        return o

    def save(self, assets=ASSETS, check=True):
        js = self.to_json()
        p = os.path.join(assets, 'nk_anims', self.path + '.json')
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, 'w', encoding='utf-8') as f:
            f.write(dumps(js))
        if check:
            w = validate(js, speed=self.speed, air=self.air, planted=self._planted())
            if self._miss > .6:
                w.append(f'足が目標に {self._miss:.1f}px 届かない')
            self.warnings = w
            n = sum(len(k) for b in js['bones'].values() for k in b.values())
            print(f'[clip] {self.path}: {js["length"]}t {js["loop"]} 骨{len(js["bones"])} キー{n}' + ''.join('\n  注意: ' + x for x in w))
        return p

    def _planted(self):
        return any(k in ('foot_r', 'foot_l') for k in self.ch)

    def mirrored(self, path):
        """左右反転した別のクリップ（JSON の段階で反転）"""
        return JsonClip(path, mirror_json(self.to_json()), self.speed, self.air)


class JsonClip:
    """出来上がった JSON をそのまま扱う（反転・合成したもの）"""

    def __init__(self, path, js, speed=0, air=False):
        self.path, self._js, self.speed, self.air, self.length = path, js, speed, air, js['length']

    def to_json(self):
        return self._js

    def save(self, assets=ASSETS):
        p = os.path.join(assets, 'nk_anims', self.path + '.json')
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, 'w', encoding='utf-8') as f:
            f.write(dumps(self._js))
        w = validate(self._js, self.speed, self.air)
        print(f'[clip] {self.path}: 反転 {self._js["length"]}t' + ''.join('\n  注意: ' + x for x in w))
        return p


def _r(v, n=2):
    v = round(float(v), n) + 0.0
    return int(v) if v == int(v) else v


def dumps(js):
    """1トラック1行の読みやすい JSON"""
    def one(x):
        return json.dumps(x, ensure_ascii=False, separators=(',', ':'))
    out = []
    for k, v in js.items():
        if k in ('bones', 'ik', 'fp') and v:
            sub = ',\n'.join(f'  {one(n)}: {one(q)}' for n, q in v.items())
            out.append(f' "{k}": {{\n{sub}\n }}')
        else:
            out.append(f' "{k}": {one(v)}')
    return '{\n' + ',\n'.join(out) + '\n}\n'


def _reduce(T, X, tol):
    """直線補間の誤差が tol に収まる最小限のキーだけ残す（Douglas-Peucker）"""
    keep = {0, len(T) - 1}
    st = [(0, len(T) - 1)]
    while st:
        a, b = st.pop()
        if b - a < 2:
            continue
        w = ((T[a + 1:b] - T[a]) / (T[b] - T[a]))[:, None]
        e = np.abs(X[a] * (1 - w) + X[b] * w - X[a + 1:b]).max(1)
        i = int(e.argmax())
        if e[i] > tol:
            m = a + 1 + i
            keep.add(m)
            st += [(a, m), (m, b)]
    r = sorted(keep)
    if len(r) == 2 and np.abs(X[0] - X[-1]).max() < 1e-6:
        return [0]
    return r


def mirror_json(js):
    sw = lambda n: n[:-2] + '_l' if n.endswith('_r') else n[:-2] + '_r' if n.endswith('_l') else n

    def rot(ks):
        return [[k[0], k[1], -k[2] + 0.0, -k[3] + 0.0, *k[4:]] for k in ks]

    def pos(ks):
        return [[k[0], -k[1] + 0.0, k[2], k[3], *k[4:]] for k in ks]

    def hd(h):
        return {k: rot(v) if k == 'rot' else pos(v) if k == 'pos' else v for k, v in h.items()}
    o = json.loads(json.dumps(js))
    o['bones'] = {sw(n): hd(b) for n, b in js['bones'].items()}
    for sec in ('ik', 'fp'):
        if sec in js:
            q = {}
            for k, v in js[sec].items():
                if k in 'rl':
                    q['l' if k == 'r' else 'r'] = hd(v)
                elif k == 'cam':
                    q[k] = hd(v)
                else:
                    q[k] = v
            o[sec] = q
    return o


# ---- 検査 -------------------------------------------------------------------
LIMIT = {'forearm_r': ((-1, 155), (-60, 60), (-25, 25)), 'shin_r': ((-155, 1), (-15, 15), (-15, 15)), 'head': ((-75, 75), (-85, 85), (-45, 45)),
         'chest': ((-60, 45), (-70, 70), (-35, 35)), 'torso': ((-60, 45), (-60, 60), (-35, 35)), 'hand_r': ((-95, 95), (-95, 95), (-95, 95))}
# 体の角（骨, 束縛座標）: 地面へのめり込みを見る点
BODY = [('head', (x, y, z)) for x in (-4, 4) for y in (24, 32) for z in (-4, 4)] + [('chest', (x, y, z)) for x in (-4, 4) for y in (18, 24) for z in (-2, 2)] \
    + [('torso', (x, 12, z)) for x in (-4, 4) for z in (-2, 2)] \
    + [(f'shin_{s}', (g * 1.9 + x, y, z)) for s, g in (('r', 1), ('l', -1)) for x in (-1.6, 1.6) for y in (0, 6) for z in (-1.6, 1.6)] \
    + [(f'forearm_{s}', (g * 6 + x, y, z)) for s, g in (('r', 1), ('l', -1)) for x in (-1.6, 1.6) for y in (12.6, 18) for z in (-1.6, 1.6)]


def validate(js, speed=0.0, air=False, planted=False):
    w = []
    L = js['length']
    loop = js['loop'] == 'loop'
    if loop:
        a, b = pose_at(js, 0), pose_at(js, L)
        for n in a:
            for k in a[n]:
                d = np.abs(a[n][k] - b[n][k])
                if k == 'rot':
                    d = np.minimum(d % 360, 360 - d % 360)
                if d.max() > (.8 if k == 'rot' else .08):
                    w.append(f'輪の継ぎ目が合わない {n}.{k} 差{d.max():.1f}')
    lim = dict(LIMIT)
    for k in ('forearm_r', 'shin_r', 'hand_r'):
        lim[k[:-2] + '_l'] = lim[k]
    low, jump = 0.0, {}
    prev = None
    tl = None
    slide = 0.0
    for t in np.arange(0, L + 1e-6, .5):
        p = pose_at(js, t)
        for n, l in lim.items():
            if n in p and 'rot' in p[n]:
                for c in range(3):
                    v = p[n]['rot'][c]
                    if not l[c][0] - .6 <= v <= l[c][1] + .6:
                        jump[(n, 'xyz'[c])] = max(jump.get((n, 'xyz'[c]), (0,)), (abs(v), v, t))
        M = skeleton(BONES, p)
        ys = [((M[b] @ np.append(q, 1))[1], b) for b, q in BODY]
        m = min(ys)
        if m[0] < low - .01:
            low, lowat = m[0], (m[1], t)
        ft = {s: (M['shin_' + s] @ np.array([1.9 if s == 'r' else -1.9, 0, 0, 1]))[:3] for s in 'rl'}
        if prev is not None and planted:
            for s in 'rl':
                if ft[s][1] < .12 and prev[s][1] < .12:
                    d = ft[s] - prev[s] - np.array([0, 0, speed * .5])
                    sl = np.hypot(d[0], d[2])
                    if sl > slide:
                        slide, slat = sl, (s, t)
        prev = ft
    for (n, c), (_, v, t) in jump.items():
        w.append(f'関節の限界 {n}.{c}={v:.0f} (t={t:.1f})')
    if not air and low < -1.5:
        w.append(f'地面にめり込む {low:.1f}px {lowat[0]} (t={lowat[1]:.1f})')
    if planted and not air and slide > (.7 if not speed else 3.5):
        w.append(f'足滑り {slide * 2:.1f}px/tick 足{slat[0]} (t={slat[1]:.1f})')
    return w
