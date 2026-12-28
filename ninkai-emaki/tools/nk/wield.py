"""両手で扱う得物の姿勢。Java の client.anim.human.Wield と同じ計算を下見で行う。

    c = WieldClip('player/fude_yoko', 24)
    c.key(0, KAMAE, hand=(7.5, 12, -2), tip=(.80, -.42, .25))       # hand=利き手の拳(モデル座標) tip=得物の先の向き(モデル座標)
    c.set(6, off=0)                                                   # off=0 で反対の手を柄から離す（1=握る）
    c.eye([(0, (4.5, -5.5, -14), (.82, .1, -.56)), …])                # 一人称: (時刻, 拳, 先の向き[, 補間])。肘は自動
"""
import numpy as np

from .anim import BONES, Clip, sign_ik
from .mathx import euler, norm, skeleton, to_euler

GRIP = 8.0


def arc_rot(a, b):
    """a を b へ最短で回す 3x3"""
    a, b = norm(np.asarray(a, float)), norm(np.asarray(b, float))
    c = float(a @ b)
    if c > .999999:
        return np.eye(3)
    if c < -.9999:
        p = norm(np.cross(a, [1, 0, 0] if abs(a[0]) < .9 else [0, 1, 0]))
        return 2 * np.outer(p, p) - np.eye(3)
    v = np.cross(a, b)
    K = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
    return np.eye(3) + K + K @ K / (1 + c)


def roll_to(R, d, edge, w=1.0):
    """得物の向き R（先=-Z、刃=-Y）を、先の向き d のまわりに回して、刃を edge の側へ向ける。w=どこまで回すか"""
    d = norm(np.asarray(d, float))
    e = np.asarray(edge, float)
    e = e - d * (e @ d)
    if np.linalg.norm(e) < 1e-3 or w <= 1e-3:
        return R
    e, c = norm(e), R @ np.array([0, -1.0, 0])
    a = np.arctan2(float(np.cross(c, e) @ d), float(c @ e)) * w
    K = np.array([[0, -d[2], d[1]], [d[2], 0, -d[0]], [-d[1], d[0], 0]])
    return (np.eye(3) + np.sin(a) * K + (1 - np.cos(a)) * K @ K) @ R


def item_matrix(pose):
    """得物の座標（握り=原点） → モデル座標"""
    M = skeleton(BONES, pose)
    A = M['hand_r'].copy()
    A[:3, :3] = np.stack([norm(A[:3, i]) for i in range(3)], 1)
    fore = np.stack([norm(M['forearm_r'][:3, i]) for i in range(3)], 1)
    wrist = (M['hand_r'] @ [6, 15, 0, 1])[:3]
    A[:3, 3] = wrist + fore @ [0, -1.8, 0]
    return A


def left_hand(pose, grip=GRIP):
    """反対の手を柄へ。返り値=足りなかった距離"""
    w = float(np.clip(np.asarray(pose.get('item_l', {}).get('scl', (1, 1, 1)), float)[0], 0, 1))
    if w <= .01:
        return 0.0
    M = skeleton(BONES, pose)
    A = item_matrix(pose)
    T = (A @ [0, 0, grip, 1])[:3]
    C = M['chest'][:3, :3]
    sh = (M['chest'] @ [-6, 22, 0, 1])[:3]
    d = norm(sh + C @ [-2.6, -5.5, 1.4] - T)
    end = T - d * 1.1
    sign_ik(pose, 'l', (0, 0, 0), None, w, world=end, ext=3.0)
    return max(0.0, float(np.linalg.norm(end - sh)) - 10.0) * w


class WieldClip(Clip):
    wield = True

    def __init__(self, *a, **k):
        super().__init__(*a, **k)
        self.far = (0, 0)

    def solve(self, t, near=None):
        pose = super().solve(t, near)
        v = self.channels(t)
        if 'tip' in v:
            F = np.stack([norm(skeleton(BONES, pose)['forearm_r'][:3, i]) for i in range(3)], 1)
            b = F.T @ norm(v['tip'])
            R = arc_rot((0, 0, -1), b)
            if 'edge' in v:      # 刃筋: 刃を、得物の走る向きへ立てる
                R = roll_to(R, b, F.T @ np.asarray(v['edge'], float), float(np.clip(v.get('edgew', [1])[0], 0, 1)))
            pose['hand_r'] = {'rot': to_euler(R, (near or {}).get('hand_r', np.zeros(3)))}
        o = float(np.clip(v.get('off', [1])[0], 0, 1))
        pose['item_l'] = {'scl': np.array([o, 1, 1])}
        p = {k: dict(q) for k, q in pose.items()}
        m = left_hand(p, getattr(self, 'grip', GRIP))
        if m > self.far[0]:
            self.far = (m, t)
        return pose

    def channels(self, t):
        v = super().channels(t)
        if 'hand' in v:
            v['plant_r'] = v['hand']
        return v

    def bake(self):
        b = super().bake()
        if self.far[0] > 3.5:
            self.warnings.append(f'反対の手が柄に {self.far[0]:.1f}px 届かない (t={self.far[1]:.1f})')
            print(f'  注意: {self.path} ' + self.warnings[-1])
        b.setdefault('item_l', {}).setdefault('scl', [[0, 1, 1, 1]])
        return b

    def eye(self, keys, elbow=(12.5, -17, -4.0)):
        """一人称。keys=[(t, 拳, 先の向き, 補間)…]"""
        from .anim import _r
        pos, rot, item, nr, ni = [], [], [], None, None
        for k in keys:
            t, g, d = k[0], np.asarray(k[1], float), norm(np.asarray(k[2], float))
            e = k[3] if len(k) > 3 and isinstance(k[3], str) else 'smooth'
            el = np.asarray(k[4], float) if len(k) > 4 else np.asarray(elbow, float)
            y = norm(el - g)
            # 前腕の向きは肘で決まる。親指はなるべく得物の先の方へ
            z = -(d - y * (d @ y))
            z = norm(z) if np.linalg.norm(z) > .12 else norm(np.cross([1, 0, 0], y))
            R = np.stack([np.cross(y, z), y, z], 1)
            I = arc_rot((0, 0, -1), R.T @ d)
            if len(k) > 5 and k[5] is not None:
                I = roll_to(I, R.T @ d, R.T @ np.asarray(k[5][0], float), k[5][1])
            r = to_euler(R, nr if nr is not None else (100, 0, 0))
            i = to_euler(I, ni if ni is not None else (0, 0, 0))
            nr, ni = r, i
            w = g + y * 1.8
            pos.append([t, *[_r(float(q), 2) for q in w], e])
            rot.append([t, *[_r(float(q), 2) for q in r], e])
            item.append([t, *[_r(float(q), 2) for q in i], e])
        self.fp['r'] = {'pos': pos, 'rot': rot, 'item': item}
        return self


def eye_parts(js, t, sample, track, grip=GRIP):
    """一人称の下見: (得物の 4x4, 左手首の 4x4 か None)"""
    h = js['fp']['r']
    lp = js['loop'] == 'loop'
    p = sample(track(h['pos']), t, lp)
    R = euler(sample(track(h['rot']), t, lp))
    I = euler(sample(track(h['item']), t, lp)) if 'item' in h else np.eye(3)
    A = np.eye(4)
    A[:3, :3], A[:3, 3] = R @ I, p + R @ [0, -1.8, 0]
    s = js['bones'].get('item_l', {}).get('scl')
    w = float(sample(track(s), t, lp)[0]) if s else 1.0
    if 'l' in js['fp'] and grip != 4.4 or w < .5:
        return A, None, w
    T = (A @ [0, 0, grip, 1])[:3]
    if grip not in (GRIP, 4.4) and T[1] > 2:
        return A, None, w
    # 拳が右上にある時、左腕は画面の真ん中を通さず下から添える（Java の Wield.tuck）
    high = min(1, max(0, (T[1] - .8) / 2.0)) if grip == 4.4 else 0     # 刀は頭の上でも両手（Wield.overhead）
    high = high * high * (3 - 2 * high)
    d = norm(np.array([-12.5 + (0 if grip == GRIP else 1.25 * max(0.0, T[0] - 1)), -17 + 26 * high, -4.5 - 5.5 * high]) - T)
    z = norm(np.cross([1, 0, 0], d))
    L = np.eye(4)
    L[:3, :3], L[:3, 3] = np.stack([np.cross(d, z), d, z], 1), T + d * 1.9
    return A, L, w
