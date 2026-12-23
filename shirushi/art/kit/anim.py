"""
動きを書く道具。骨は geo/<id>.json（または人体 HUMAN）から読む。

    from kit.anim import Anim
    A = Anim('e031')
    c = A.clip('walk', 0.9, loop=True)
    c.osc('hips', pos=(0, .35, 0), freq=2)                    # 正弦の揺れ（ループが必ず閉じる）
    c.key('head', (0, (0, 0, 0)), (.4, (0, 18, 0), 'out_cubic'), (.9, (0, 0, 0)))
    c.foot('r', lambda t: ((−1.9, 高さ, 前後), つま先の角度))    # 足先を場所で決める（逆運動学）
    A.save()

回転は度・ZYX順。前へ振るのは X の負回転。位置[px]は骨の置き場所からのずれ。
key/osc/func は重ねると足し合わさる（set=True で置き換え）。最後に毎秒 fps 枚で焼き、余分な鍵を間引く。
"""
import json
import math
from collections import OrderedDict

import numpy as np

from .model import euler
from .paths import ASSETS, out


# ---- 緩急（エンジンの Ease と同じ式） ----
def _back(t):
    return 1 + 2.70158 * (t - 1) ** 3 + 1.70158 * (t - 1) ** 2


EASE = {
    'linear': lambda t: t, 'step': lambda t: 1.0 if t >= 1 else 0.0, 'smooth': lambda t: t * t * (3 - 2 * t),
    'in_quad': lambda t: t * t, 'out_quad': lambda t: 1 - (1 - t) ** 2,
    'in_cubic': lambda t: t ** 3, 'out_cubic': lambda t: 1 - (1 - t) ** 3, 'in_out_cubic': lambda t: 4 * t ** 3 if t < .5 else 1 - (-2 * t + 2) ** 3 / 2,
    'in_quart': lambda t: t ** 4, 'out_quart': lambda t: 1 - (1 - t) ** 4,
    'in_sine': lambda t: 1 - math.cos(t * math.pi / 2), 'out_sine': lambda t: math.sin(t * math.pi / 2), 'in_out_sine': lambda t: -(math.cos(math.pi * t) - 1) / 2,
    'in_expo': lambda t: 0.0 if t <= 0 else 2 ** (10 * t - 10), 'out_expo': lambda t: 1.0 if t >= 1 else 1 - 2 ** (-10 * t),
    'in_back': lambda t: 2.70158 * t ** 3 - 1.70158 * t * t, 'out_back': _back,
    'out_elastic': lambda t: 0.0 if t <= 0 else 1.0 if t >= 1 else 2 ** (-10 * t) * math.sin((t * 10 - .75) * 2 * math.pi / 3) + 1,
}


def curve(keys, t, loop_len=None):
    """[(時刻, 値, 緩急), …] を時刻 t で読む。緩急はその鍵へ向かう区間に掛かる。'spline' は前後を滑らかに通る。"""
    ks = [(k[0], np.asarray(k[1], float), k[2] if len(k) > 2 else 'smooth') for k in keys]
    if t <= ks[0][0] or len(ks) == 1:
        return ks[0][1]
    if t >= ks[-1][0]:
        return ks[-1][1]
    i = next(i for i in range(1, len(ks)) if ks[i][0] >= t)
    a, b = ks[i - 1], ks[i]
    f = (t - a[0]) / max(1e-9, b[0] - a[0])
    if b[2] == 'spline':
        p = ks[i - 2][1] if i >= 2 else (ks[-2][1] if loop_len and len(ks) > 2 else a[1])
        q = ks[i + 1][1] if i + 1 < len(ks) else (ks[1][1] if loop_len and len(ks) > 2 else b[1])
        return .5 * (2 * a[1] + (b[1] - p) * f + (2 * p - 5 * a[1] + 4 * b[1] - q) * f * f + (3 * a[1] - p - 3 * b[1] + q) * f ** 3)
    return a[1] + (b[1] - a[1]) * EASE[b[2]](f)


def to_euler(m):
    """回転行列 → 度 (x,y,z)、ZYX順。"""
    sy = -m[2, 0]
    if abs(sy) < 0.99999:
        return np.degrees([math.atan2(m[2, 1], m[2, 2]), math.asin(np.clip(sy, -1, 1)), math.atan2(m[1, 0], m[0, 0])])
    return np.degrees([math.atan2(-m[1, 2], m[1, 1]), math.asin(np.clip(sy, -1, 1)), 0])


class Rig:
    """骨格。bones: 名前 → (親, 置き場所, 静止の回転行列)"""

    def __init__(s, bones):
        s.bones = OrderedDict((n, (p, np.asarray(v, float), np.asarray(r, float))) for n, (p, v, r) in bones.items())

    @staticmethod
    def load(id):
        d = json.loads((ASSETS / f'geo/{id}.json').read_text(encoding='utf-8'))
        return Rig(OrderedDict((b['name'], (b.get('parent'), b['pivot'], euler(b.get('rotation', (0, 0, 0))))) for b in d['bones']))

    def world(s, pose):
        """pose: 骨 → (rot度, pos)。骨ごとの4x4（模型の絶対座標に掛ける）。"""
        M = {}
        for n, (par, pv, R0) in s.bones.items():
            r, p = pose.get(n, ((0, 0, 0), (0, 0, 0)))
            R = R0 @ euler(r)
            m = np.eye(4)
            m[:3, :3] = R
            m[:3, 3] = pv + np.asarray(p, float) - R @ pv
            M[n] = m if par is None else M[par] @ m
        return M

    def ik(s, pose, upper, lower, tip, target, pole):
        """上下二本の骨で、骨 lower に付いた点 tip を target へ届かせる。pole は肘・膝の向く方向の点。"""
        M = s.world(pose)
        par, pu, R0 = s.bones[upper]
        _, pl, R1 = s.bones[lower]
        P = M[par] if par else np.eye(4)
        off = np.asarray(pose.get(upper, ((0, 0, 0), (0, 0, 0)))[1], float)
        a = (P @ np.append(pu + off, 1))[:3]
        t, pole = np.asarray(target, float), np.asarray(pole, float)
        l1, l2 = np.linalg.norm(pl - pu), np.linalg.norm(np.asarray(tip, float) - pl)
        d = t - a
        L = np.clip(np.linalg.norm(d), abs(l1 - l2) + 1e-3, l1 + l2 - 1e-3)
        d = d / max(1e-9, np.linalg.norm(d))
        k = pole - a
        k = k - d * np.dot(k, d)
        k = k / max(1e-9, np.linalg.norm(k))
        ca = np.clip((l1 * l1 + L * L - l2 * l2) / (2 * l1 * L), -1, 1)
        e = a + d * l1 * ca + k * l1 * math.sqrt(1 - ca * ca)
        # 静止の向き（上の骨: pu→pl、下の骨: pl→tip）を合わせ、曲がる面の法線も合わせる
        def frame(y, n):
            y = y / np.linalg.norm(y)
            n = n - y * np.dot(n, y)
            n = n / max(1e-9, np.linalg.norm(n))
            return np.stack([n, y, np.cross(n, y)], -1)

        nw = np.cross(d, k)
        # 静止姿勢で曲がる面の法線は、模型のX軸とみなす
        nr = np.array([1.0, 0, 0])
        rest = np.cross(pl - pu, np.asarray(tip, float) - pl)
        if np.dot(nw, P[:3, :3] @ nr) < 0:
            nw = -nw
        Wu = frame(e - a, nw) @ frame(pl - pu, nr).T
        Wl = frame(t - e if np.linalg.norm(t - a) <= l1 + l2 else d, nw) @ frame(np.asarray(tip, float) - pl, nr).T
        pose[upper] = (to_euler(R0.T @ P[:3, :3].T @ Wu), off)
        pose[lower] = (to_euler(R1.T @ Wu.T @ Wl), pose.get(lower, ((0, 0, 0), (0, 0, 0)))[1])
        return Wl


class Clip:
    def __init__(s, anim, name, length, loop, fps):
        s.a, s.name, s.length, s.loop, s.fps = anim, name, length, loop, fps
        s.layers, s.iks, s.events = [], [], []

    # ---- 重ねる ----
    def key(s, bone, *keys, ch='rot', set=False):
        """鍵で動かす。keys = (時刻, (x,y,z), 緩急) の並び。"""
        s.layers.append((bone, ch, lambda t, k=keys: curve(k, t, s.length if s.loop else None), set))
        return s

    def pos(s, bone, *keys, set=False):
        return s.key(bone, *keys, ch='pos', set=set)

    def scl(s, bone, *keys):
        return s.key(bone, *keys, ch='scl', set=True)

    def osc(s, bone, rot=None, pos=None, freq=1, phase=0.0, shape=1.0):
        """正弦の揺れ。freq は一巡で何回、phase は 0..1 の遅れ。shape<1 で山を平らに。"""
        def f(t, amp):
            v = math.sin(2 * math.pi * (freq * t / s.length - phase))
            return np.asarray(amp, float) * (math.copysign(abs(v) ** shape, v))
        if rot is not None:
            s.layers.append((bone, 'rot', lambda t, a=rot: f(t, a), False))
        if pos is not None:
            s.layers.append((bone, 'pos', lambda t, a=pos: f(t, a), False))
        return s

    def func(s, bone, fn, ch='rot', set=False):
        """任意の関数 fn(t) → (x,y,z)。"""
        s.layers.append((bone, ch, fn, set))
        return s

    def chain(s, names, rot, freq=1, phase=0.0, lag=0.08, grow=1.0):
        """尾・紐・裾の、根元から先へ遅れて伝わる揺れ。"""
        for i, n in enumerate(names):
            s.osc(n, rot=np.asarray(rot, float) * grow ** i, freq=freq, phase=phase + lag * i)
        return s

    def ik(s, upper, lower, tip, target, pole, hand=None, hand_rot=None):
        """手先・足先を場所で決める。target と pole は fn(t) か定点。hand を渡すと末端の骨の向きも hand_rot(t)[度・世界] に固定する。"""
        s.iks.append((upper, lower, np.asarray(tip, float), target, pole, hand, hand_rot))
        return s

    def foot(s, side, fn, leg=None, shin=None, foot=None, tip=None, knee=(0, 6, 30)):
        """足。fn(t) → ((x, y, z) 足首の位置, つま先の上げ下げ[度])。膝は前へ曲がる。"""
        leg, shin = leg or f'leg_{side}', shin or f'shin_{side}'
        foot = foot or (f'foot_{side}' if f'foot_{side}' in s.a.rig.bones else None)
        tip = tip if tip is not None else (s.a.rig.bones[foot][1] if foot else s.a.rig.bones[shin][1] * [1, 0, 1])
        x = s.a.rig.bones[leg][1][0]
        s.iks.append((leg, shin, np.asarray(tip, float), lambda t: fn(t)[0], lambda t: np.asarray(fn(t)[0]) * [0, 0, 1] + [x + knee[0], knee[1], knee[2]], foot, lambda t: (fn(t)[1], 0, 0)))
        return s

    def event(s, t, name):
        """音や当たり判定の合図。"""
        s.events.append([round(t, 4), name])
        return s

    # ---- 焼く ----
    def pose(s, t):
        P, S_ = {}, {}
        for bone, ch, fn, rep in s.layers:
            v = np.asarray(fn(t), float)
            if ch == 'scl':
                S_[bone] = v
                continue
            r, p = P.get(bone, (np.zeros(3), np.zeros(3)))
            if ch == 'rot':
                r = v if rep else r + v
            else:
                p = v if rep else p + v
            P[bone] = (r, p)
        val = lambda q, t: np.asarray(q(t) if callable(q) else q, float)
        for up, lo, tip, tgt, pole, hand, hr in s.iks:
            W = s.a.rig.ik(P, up, lo, tip, val(tgt, t), val(pole, t))
            if hand:
                r0 = s.a.rig.bones[hand][2]
                want = euler(val(hr, t)) if hr is not None else np.eye(3)
                P[hand] = (to_euler(r0.T @ W.T @ want), P.get(hand, (0, np.zeros(3)))[1])
        return P, S_

    def bake(s):
        n = max(2, int(round(s.length * s.fps)) + 1)
        ts = np.linspace(0, s.length, n)
        tr = OrderedDict()
        for t in ts:
            P, S_ = s.pose(t if not (s.loop and t == ts[-1]) else 0.0)
            for b, (r, p) in P.items():
                tr.setdefault((b, 'rot'), []).append(r)
                tr.setdefault((b, 'pos'), []).append(p)
            for b, v in S_.items():
                tr.setdefault((b, 'scl'), []).append(v)
        bones = OrderedDict()
        for (b, ch), v in tr.items():
            assert b in s.a.rig.bones, f'{s.name}: 骨 {b} がない'
            v = np.array(v)
            assert np.isfinite(v).all(), f'{s.name}/{b}: 数値が壊れている'
            if ch == 'rot':
                v = np.degrees(np.unwrap(np.radians(v), axis=0))
            z = 1.0 if ch == 'scl' else 0.0
            if np.abs(v - z).max() < 1e-3:
                continue
            tol = {'rot': 0.25, 'pos': 0.015, 'scl': 0.004}[ch]
            keep = _thin(ts, v, tol)
            bones.setdefault(b, {})[ch] = [[round(float(ts[i]), 4)] + [round(float(x), 2 if ch == 'rot' else 3) for x in v[i]] for i in keep]
        d = {'length': round(s.length, 4), 'loop': {True: 'loop', False: 'once'}.get(s.loop, s.loop), 'bones': bones}
        if s.events:
            d['events'] = sorted(s.events)
        return d


def _thin(t, v, tol):
    """直線で結んで tol 以内に収まる鍵は捨てる。"""
    keep = [0, len(t) - 1]

    def rec(a, b):
        if b - a < 2:
            return
        f = ((t[a + 1:b] - t[a]) / (t[b] - t[a]))[:, None]
        e = np.abs(v[a] + (v[b] - v[a]) * f - v[a + 1:b]).max(1)
        i = int(np.argmax(e))
        if e[i] > tol:
            keep.append(a + 1 + i)
            rec(a, a + 1 + i)
            rec(a + 1 + i, b)

    rec(0, len(t) - 1)
    return sorted(keep)


class Anim:
    def __init__(s, id, rig=None, file=None):
        s.id, s.file = id, file or id
        s.rig = rig or Rig.load(id)
        s.clips = OrderedDict()

    def clip(s, name, length, loop=False, fps=30):
        """loop は True / False / 'hold'（最後の姿勢で止まる）。"""
        s.clips[name] = Clip(s, name, length, loop, fps)
        return s.clips[name]

    def save(s):
        d = OrderedDict((n, c.bake()) for n, c in s.clips.items())
        for n, c in d.items():
            if c['loop'] == 'loop':
                for b, ch in c['bones'].items():
                    for k, v in ch.items():
                        gap = np.abs(np.array(v[0][1:]) - np.array(v[-1][1:])).max()
                        if gap > (2.0 if k == 'rot' else 0.05):
                            print(f'  注意 {n}/{b}/{k}: 繰り返しのつなぎ目がずれている（{gap:.2f}）')
        p = out(f'anims/{s.file}.json')
        p.write_text(json.dumps({'clips': d}, separators=(',', ':'), ensure_ascii=False), encoding='utf-8')
        print(f'{s.file}: 動き{len(d)}本 {p.stat().st_size // 1024}KB — ' + ' '.join(f'{n}({c["length"]:g}s)' for n, c in d.items()))
        return s


def human():
    """人体の骨格（engine の HumanRig と同じ寸法）。"""
    b = OrderedDict()
    I = np.eye(3)
    b['root'] = (None, (0, 0, 0), I); b['hips'] = ('root', (0, 12, 0), I); b['chest'] = ('hips', (0, 17.5, 0), I); b['head'] = ('chest', (0, 24, 0), I)
    for s, k in (('r', -1), ('l', 1)):
        b[f'leg_{s}'] = ('hips', (1.9 * k, 12, 0), I); b[f'shin_{s}'] = (f'leg_{s}', (1.9 * k, 6, 0), I)
        b[f'arm_{s}'] = ('chest', (5 * k, 22, 0), I); b[f'forearm_{s}'] = (f'arm_{s}', (6 * k, 18, 0), I)
        b[f'hand_{s}'] = (f'forearm_{s}', (6 * k, 14.7, 0), I); b[f'item_{s}'] = (f'hand_{s}', (6 * k, 12.2, .4), I)
    return Rig(b)
