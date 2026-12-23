"""
肩から指先まで、一枚の皮でつながる腕（右）。左はエンジンが左右を返して使う。
一人称の構え・刀・巻物と、三人称の近い距離で使う。

形は「距離の場」で肉付けし（肉・親指の付け根のふくらみ・拳の節・指の股）、その表面に格子を張る。
腕の筒と指の筒は別の格子だが、同じ場の表面と法線と重みを使うので、境目は出ない。
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from kit import flesh as F, human as H, mats as M, palette as C
from kit.model import Model, euler

X0 = -6.0
V = lambda o, y, z: np.stack(np.broadcast_arrays(X0 - np.asarray(o, float), np.asarray(y, float), np.asarray(z, float)), -1)  # 甲側・高さ・前 → 模型の座標

# ---- 腕と掌：高さごとの（半分の厚み, 半分の幅, 甲側へのずれ, 前へのずれ, 角の立ち具合） ----
_p = F.spline([
    (24.0, (2.00, 2.00, 0, 0, 9.0)), (22.0, (2.00, 2.00, 0, 0, 7.0)), (20.0, (1.93, 1.94, 0, 0, 5.0)), (18.6, (1.82, 1.84, 0, 0, 4.0)),
    (17.9, (1.80, 1.82, .02, 0, 3.6)), (17.1, (1.82, 1.84, .03, 0, 3.3)), (16.2, (1.58, 1.68, .03, 0, 3.0)), (15.4, (1.25, 1.45, .02, 0, 2.8)),
    (14.8, (1.03, 1.31, .02, 0, 2.7)), (14.3, (0.96, 1.36, .03, .02, 2.7)), (13.6, (0.90, 1.60, .05, .02, 2.8)), (12.9, (0.78, 1.74, .05, 0, 3.0)),
    (12.4, (0.62, 1.73, .04, 0, 3.0)), (12.0, (0.46, 1.66, .00, 0, 3.0)), (11.7, (0.34, 1.55, -.04, 0, 3.0))])


def _prof(y):
    h = _p(y)
    return np.stack([h[..., 0], h[..., 1], X0 - h[..., 2], h[..., 3], h[..., 4]], -1)


TF = euler((H.THUMB_REST[0], H.THUMB_REST[1], H.THUMB_REST[2]))  # 右手の親指の向き（列が局所のx,y,z）
T0 = V(*H.THUMB_BASE)
T1 = T0 - TF[:, 1] * H.THUMB_LEN[0]
T2 = T1 - TF[:, 1] * H.THUMB_LEN[1]
T3 = T2 - TF[:, 1] * H.THUMB_LEN[2]


def palm(p):
    d = F.limb(p, _prof, 24.4, 11.85, end=0.30)
    o = X0 - p[..., 0]
    d = F.smin(d, F.ball(p, V(-.42, 13.75, .95), (.62, 1.05, .78), p_=2.2), .45)          # 親指の付け根のふくらみ
    d = F.smin(d, F.ball(p, V(-.40, 13.55, -1.02), (.52, 1.05, .58), p_=2.2), .40)        # 小指側のふくらみ
    d = F.smin(d, F.bone(p, T0, T1 + TF[:, 1] * .12, (.52, .50), (.46, .45), 2.4, TF), .42)  # 親指の中手骨
    d = d + .16 * np.exp(-(((o + .95) / .45) ** 2 + ((p[..., 1] - 13.1) / .75) ** 2 + ((p[..., 2] + .05) / .75) ** 2))  # 掌のくぼみ
    for f in range(4):
        k, z = H.KNUCKLE_Y[f], H.FINGER_Z[f]
        d = F.smin(d, F.ball(p, V(.20 + H.FINGER_O[f], k + .06, z), (.44, .50, .41)), .16)  # 拳の節
        # 甲の筋：手首の中央から節へ
        t = np.clip((p[..., 1] - k) / (14.5 - k), 0, 1)
        zc = z * (1 - t) + z * .35 * t
        d = d - .055 * np.exp(-((p[..., 2] - zc) / .15) ** 2) * F.smooth(-.1, .35, o) * F.smooth(0, .15, t) * (1 - F.smooth(.72, 1, t))
    # 手首の小指側の骨
    d = F.smin(d, F.ball(p, V(.62, 15.05, -.86), (.42, .42, .36)), .30)
    return d


def finger(p, f):
    k, z, o = H.KNUCKLE_Y[f], H.FINGER_Z[f], H.FINGER_O[f]
    l1, l2, l3 = H.FINGER_LEN[f]
    s = .92 if f == 3 else 1.0
    a, b, c, e = V(o, k, z), V(o, k - l1, z), V(o, k - l1 - l2, z), V(o, k - l1 - l2 - l3 + .24 * s, z)
    d = F.bone(p, a, b, (.455 * s, .425 * s), (.385 * s, .385 * s), 2.7)
    d = F.smin(d, F.bone(p, b, c, (.375 * s, .385 * s), (.325 * s, .35 * s), 2.7), .10)
    d = F.smin(d, F.bone(p, c, e, (.320 * s, .345 * s), (.235 * s, .285 * s), 2.6), .10)
    d = F.smin(d, F.ball(p, b + V(.10, 0, 0) - V(0, 0, 0), (.335 * s, .33 * s, .375 * s)), .10)     # 第二関節
    d = F.smin(d, F.ball(p, c + V(.05, 0, 0) - V(0, 0, 0), (.295 * s, .27 * s, .345 * s)), .08)     # 第一関節
    d = F.smin(d, F.ball(p, (c + e) / 2 + V(-.10, -.02, 0) - V(0, 0, 0), (.25 * s, .36 * s, .30 * s)), .10)  # 指の腹
    d = F.smin(d, F.ball(p, (a + b) / 2 + V(-.10, .02, 0) - V(0, 0, 0), (.36 * s, .50 * s, .39 * s)), .10)
    return d


def thumb(p):
    d = F.bone(p, T1, T2, (.445, .435), (.40, .395), 2.6, TF)
    d = F.smin(d, F.bone(p, T2, T3 + TF[:, 1] * .24, (.405, .385), (.30, .25), 2.5, TF), .10)
    d = F.smin(d, F.ball(p, T1 + TF[:, 2] * .10, (.46, .42, .42), TF), .14)
    d = F.smin(d, F.ball(p, T2 + TF[:, 2] * .07, (.42, .33, .36), TF), .10)
    d = F.smin(d, F.ball(p, (T2 + T3) / 2 - TF[:, 2] * .10 - TF[:, 1] * .02, (.36, .42, .27), TF), .10)
    return d


def whole(p):
    d = palm(p)
    g = np.min([finger(p, f) for f in range(4)], 0)
    return F.smin(F.smin(d, g, .20), thumb(p), .30)


# ---- 重み ----
def seg_dist(p, a, b):
    d = b - a
    t = np.clip(((p - a) @ d) / (d @ d), 0, 1)
    return np.linalg.norm(p - a - t[..., None] * d, axis=-1)


def weights(p, chain=None):
    """位置だけで決まる重み。chain は指の筒（0-3、親指は 'thumb'）で、隣の指に引かれないようにする。"""
    y, z = p[..., 1], p[..., 2]
    fore = F.smooth(19.05, 17.05, y)
    hand = F.smooth(15.45, 14.0, y)
    w = {'arm_r': 1 - fore, 'forearm_r': fore * (1 - hand)}
    rest = fore * hand
    # 親指
    q = (p - T0) @ TF
    along = -q[..., 1]
    near = F.smooth(1.02, .42, seg_dist(p, T0, T1)) * F.smooth(-.25, .75, along) if chain in (None, 'thumb') else 0 * y
    if chain == 'thumb':
        near = np.maximum(near, F.smooth(.45, 1.0, along))
    l1, l2 = H.THUMB_LEN[0], H.THUMB_LEN[0] + H.THUMB_LEN[1]
    if chain == 'thumb':
        a, b = F.smooth(l1 - .24, l1 + .24, along), F.smooth(l2 - .20, l2 + .20, along)
    else:
        a = b = 0 * y
    w['thumb1_r'] = rest * near * (1 - a)
    w['thumb2_r'] = rest * near * a * (1 - b)
    w['thumb3_r'] = rest * near * a * b
    rest = rest * (1 - near)
    # 四本の指
    if chain == 'thumb':
        w['hand_r'] = rest
        return w
    lat = np.stack([np.exp(-((z - H.FINGER_Z[f]) / .36) ** 4) + 1e-6 for f in range(4)], -1)
    if chain is not None:
        lat = np.zeros(lat.shape); lat[..., chain] = 1
    lat = lat / lat.sum(-1, keepdims=True)
    k = (lat * np.array(H.KNUCKLE_Y)).sum(-1)
    m = F.smooth(k + .34, k - .38, y)
    w['hand_r'] = rest * (1 - m)
    for f, n in enumerate(H.FINGERS):
        s = H.KNUCKLE_Y[f] - y
        L1, L2 = H.FINGER_LEN[f][0], H.FINGER_LEN[f][0] + H.FINGER_LEN[f][1]
        a, b = (F.smooth(L1 - .21, L1 + .21, s), F.smooth(L2 - .18, L2 + .18, s)) if chain is not None else (0 * y, 0 * y)
        u = rest * m * lat[..., f]
        w[f'{n}1_r'], w[f'{n}2_r'], w[f'{n}3_r'] = u * (1 - a), u * a * (1 - b), u * a * b
    return w


# ---- 格子 ----
def ring_dirs(detail=2):
    """腕の輪の、柱ごとの (前後の起点の割合, 隅の起点か, 向き)。小指側から始めて 甲 → 親指側 → 掌 → 小指側。"""
    fr = [-.78, -.50, -.25, 0, .25, .50, .78] if detail == 2 else [-.70, 0, .70]
    ang = [36, 60] if detail == 2 else [45]
    c = [(-1, True, (0, 0, -1))]
    c += [(-1, True, (-np.sin(np.radians(a)), 0, -np.cos(np.radians(a)))) for a in ang]
    c += [(k, False, (-1, 0, 0)) for k in fr]
    c += [(1, True, (-np.cos(np.radians(a)), 0, np.sin(np.radians(a)))) for a in [90 - x for x in reversed(ang)]]
    c += [(1, True, (0, 0, 1))]
    c += [(1, True, (np.sin(np.radians(a)), 0, np.cos(np.radians(a)))) for a in ang]
    c += [(k, False, (1, 0, 0)) for k in reversed(fr)]
    c += [(-1, True, (np.cos(np.radians(a)), 0, -np.sin(np.radians(a)))) for a in [90 - x for x in reversed(ang)]]
    return c + [c[0]]


def tube_arm(ys, detail=2, f=palm):
    cols = ring_dirs(detail)
    O, D = [], []
    for y in ys:
        ho, hz, oc, zc, _ = _p(y)
        core = max(0.0, hz - ho * 1.02)
        for k, corner, d in cols:
            O.append(V(oc, y, zc + (np.sign(k) * core if corner else k * hz)))
            D.append(d)
    O, D = np.array(O), np.array(D, float)
    P, r = F.project(O, D, f, 3.4)
    return P.reshape(len(ys), len(cols), 3), O.reshape(len(ys), len(cols), 3)


def finger_rows(f, detail=2):
    l1, l2, l3 = H.FINGER_LEN[f]
    if detail == 2:
        s = [-.62, -.40, -.22, -.05, .12, .30, .52, l1 - .36, l1 - .20, l1 - .06, l1 + .08, l1 + .22, l1 + l2 - .30, l1 + l2 - .16, l1 + l2 - .03, l1 + l2 + .10, l1 + l2 + .24]
    else:
        s = [-.45, -.1, .3, l1 - .2, l1 + .1, l1 + l2 - .15, l1 + l2 + .1]
    return s, l1 + l2 + l3


def tube_finger(f, detail=2, n=12):
    s, L = finger_rows(f, detail)
    k, z, o = H.KNUCKLE_Y[f], H.FINGER_Z[f], H.FINGER_O[f]
    c0 = L - .32
    th = np.linspace(0, 2 * np.pi, n + 1)
    # 小指側から 甲 → 親指側 → 掌
    ring = np.stack([-np.sin(th), 0 * th, -np.cos(th)], -1)
    O, D = [], []
    for v in s + [c0]:
        O += [V(o, k - v, z)] * (n + 1); D += list(ring)
    for psi in ([22, 44, 64, 80, 90] if detail == 2 else [40, 90]):
        a = np.radians(psi)
        O += [V(o, k - c0, z)] * (n + 1); D += list(ring * np.cos(a) + np.array([0, -1, 0]) * np.sin(a))
    own = lambda p: F.smin(palm(p), finger(p, f), .20)
    O, D = np.array(O), np.array(D)
    R = len(O) // (n + 1)
    P, r = F.project(O, D, own, .74)
    # 掌に埋まる根元は細らせて、面が重ならないようにする
    _, r0 = F.project(O, D, lambda p: finger(p, f), .74)
    sink = np.repeat(F.smooth(-.02, -.40, np.array(s + [c0] * (R - len(s)))), n + 1)
    r = np.where(sink > 0, np.minimum(r, r0 * (1 - .35 * sink) + (r - r0).clip(0) * (1 - sink) ** 2), r)
    return (O + D * r[:, None]).reshape(R, n + 1, 3), own


def tube_thumb(detail=2, n=12):
    l1, l2, l3 = H.THUMB_LEN
    s = [.30, .55, .80, 1.0, l1 - .22, l1 - .06, l1 + .10, l1 + .28, l1 + l2 - .36, l1 + l2 - .20, l1 + l2 - .05, l1 + l2 + .10, l1 + l2 + .26] if detail == 2 else [.6, l1 - .1, l1 + .2, l1 + l2 - .2, l1 + l2 + .1]
    c0 = l1 + l2 + l3 - .34
    th = np.linspace(0, 2 * np.pi, n + 1)
    ring = np.stack([-np.sin(th), 0 * th, -np.cos(th)], -1)
    O, D = [], []
    ax = lambda v: T0 - TF[:, 1] * v
    for v in s + [c0]:
        O += [ax(v)] * (n + 1); D += list(ring @ TF.T)
    for psi in ([22, 44, 64, 80, 90] if detail == 2 else [40, 90]):
        a = np.radians(psi)
        O += [ax(c0)] * (n + 1); D += list((ring * np.cos(a) + np.array([0, -1, 0]) * np.sin(a)) @ TF.T)
    own = lambda p: F.smin(palm(p), thumb(p), .30)
    O, D = np.array(O), np.array(D)
    R = len(O) // (n + 1)
    P, r = F.project(O, D, own, .80)
    prim = lambda p: F.smin(F.bone(p, T0, T1, (.50, .48), (.45, .44), 2.4, TF), thumb(p), .1)
    _, r0 = F.project(O, D, prim, .80)
    sink = np.repeat(F.smooth(1.05, .35, np.array(s + [c0] * (R - len(s)))), n + 1)
    r = np.where(sink > 0, np.minimum(r, r0 * (1 - .30 * sink) + (r - r0).clip(0) * (1 - sink) ** 2), r)
    return (O + D * r[:, None]).reshape(R, n + 1, 3), own


def skin_paint(S):
    M.skin(C.SKIN_FAIR)(S)


def build(id='arm', detail=2, density=6.0):
    m = Model(id, density=density, seed=5, ao=.42, edge=0, top=.03, grad=0)
    for n, (p, v, r) in H.bones().items():
        if n in ('root', 'hips', 'chest') or n.endswith('_r') and not n.startswith(('leg', 'shin')):
            m.bone(n, p, v, r)
    ys = [24.0, 23.85, 23.0, 22.0, 21.0, 20.0, 19.4, 18.95, 18.55, 18.2, 17.85, 17.5, 17.1, 16.6, 16.1, 15.65, 15.3, 15.0, 14.7, 14.4, 14.1, 13.8, 13.5, 13.2, 12.9, 12.65, 12.4, 12.2, 12.0, 11.86] if detail == 2 \
        else [24.0, 23.8, 21, 19, 18, 17, 16, 15, 14.4, 13.6, 12.8, 12.2, 11.9]
    G, O = tube_arm(ys, detail)
    n = F.normals(G, whole)
    G[0] = O[0].mean(0) * [1, 1, 1]; G[0, :, 1] = 24.0
    n[0] = [0, 1, 0]
    # 指の間で閉じる
    G[-1] = G[-1] * .35 + O[-1] * .65
    m.skin(G, skin_paint, weights(G), n, shape='腕')
    for f, name in enumerate(H.FINGERS):
        G, own = tube_finger(f, detail, 12 if detail == 2 else 8)
        m.skin(G, skin_paint, weights(G, f), F.normals(G, own), shape=name)
    G, own = tube_thumb(detail, 12 if detail == 2 else 8)
    m.skin(G, skin_paint, weights(G, 'thumb'), F.normals(G, own), shape='thumb')
    return m


if __name__ == '__main__':
    build().save()
