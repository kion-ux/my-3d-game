"""
肉付けの道具。体を「距離の場」（表面が 0、内側が負）で定義し、その表面へ格子を張る。
腕から指までのように枝分かれする形も、同じ場の表面と勾配（法線）を使うので継ぎ目が見えない。

    f = lambda p: smin(arm(p), finger(p), 0.2)
    G = project(原点の格子, 向きの格子, f, 最大半径)     # 外側から光を当てて表面を拾う
"""
import numpy as np


def smin(a, b, k):
    """滑らかな合体。k は丸みの大きさ[px]。"""
    h = np.clip(0.5 + 0.5 * (b - a) / k, 0, 1)
    return b * (1 - h) + a * h - k * h * (1 - h)


def smax(a, b, k):
    return -smin(-a, -b, k)


def smooth(a, b, x):
    t = np.clip((np.asarray(x, float) - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def lp(v, p):
    """丸みを選べる長さ。p=2 で円、4 で角の丸い四角、8 でほぼ四角。"""
    a = np.maximum(np.abs(v), 1e-9)
    return np.sum(a ** p, -1) ** (1 / p)


def spline(keys):
    """[(位置, 値の列), …] を単調に滑らかに結ぶ関数。"""
    from scipy.interpolate import PchipInterpolator
    keys = sorted(keys, key=lambda k: k[0])
    x = np.array([k[0] for k in keys], float)
    y = np.array([k[1] for k in keys], float)
    f = PchipInterpolator(x, y, axis=0)
    return lambda q: f(np.clip(q, x[0], x[-1]))


def limb(p, prof, y0, y1, end=0.8):
    """
    縦(y)に伸びる太さの変わる柱。prof(y) → (半幅x, 半幅z, 中心x, 中心z, 角の立ち具合)。
    y1(下)〜y0(上) の外は end の丸みで閉じる。
    """
    y = np.clip(p[..., 1], y1, y0)
    h = prof(y)
    ex = np.abs(p[..., 1] - y) / end
    v = np.stack([(p[..., 0] - h[..., 2]) / h[..., 0], ex, (p[..., 2] - h[..., 3]) / h[..., 1]], -1)
    q = h[..., 4]
    a = np.maximum(np.abs(v), 1e-9)
    r = np.sum(a ** q[..., None], -1) ** (1 / q)
    return (r - 1) * np.minimum(h[..., 0], h[..., 1])


def bone(p, a, b, ra, rb, p_=2.7, frame=None, end=0.9):
    """
    点 a から b への骨。ra, rb は両端の (半幅x, 半幅z)。frame は局所軸の行列（列が x, y, z。y は b→a）。
    """
    a, b = np.asarray(a, float), np.asarray(b, float)
    d = b - a
    L = np.linalg.norm(d)
    if frame is None:
        frame = np.eye(3)
    q = (p - a) @ frame  # 局所座標。骨は −y へ伸びる
    t = np.clip(-q[..., 1] / L, 0, 1)
    hx = ra[0] + (rb[0] - ra[0]) * t
    hz = ra[1] + (rb[1] - ra[1]) * t
    ey = (np.abs(-q[..., 1] - t * L)) / (np.minimum(hx, hz) * end)
    r = lp(np.stack([q[..., 0] / hx, ey, q[..., 2] / hz], -1), p_)
    return (r - 1) * np.minimum(hx, hz)


def ball(p, c, r, frame=None, p_=2.0):
    """楕円体。"""
    q = p - np.asarray(c, float)
    if frame is not None:
        q = q @ frame
    r = np.broadcast_to(np.asarray(r, float), 3)
    return (lp(q / r, p_) - 1) * r.min()


def project(O, D, f, rmax, n=72, inside=0.0):
    """原点 O から向き D へ、f=0 となる最も外側の点。rmax の時点でまだ内側なら rmax で止める。"""
    O, D = np.broadcast_arrays(np.asarray(O, float), np.asarray(D, float))
    rmax = np.broadcast_to(np.asarray(rmax, float), O.shape[:-1])
    ts = np.linspace(0, 1, n)
    lo, hi = np.zeros(rmax.shape), rmax.copy()
    found = np.zeros(rmax.shape, bool)
    prev = f(O + D * rmax[..., None])
    stuck = prev < 0
    for t in ts[::-1][1:]:
        r = rmax * t
        v = f(O + D * r[..., None])
        hit = (v < 0) & ~found & ~stuck
        lo = np.where(hit, r, lo)
        hi = np.where(hit, r + rmax / (n - 1), hi)
        found |= hit
    for _ in range(22):
        m = (lo + hi) / 2
        v = f(O + D * m[..., None])
        lo, hi = np.where(v < 0, m, lo), np.where(v < 0, hi, m)
    r = np.where(stuck, rmax, np.where(found, (lo + hi) / 2, inside))
    return O + D * r[..., None], r


def normals(P, f, e=0.03):
    """場の勾配から、面の割り方に左右されない法線。"""
    g = np.zeros(P.shape)
    for k in range(3):
        d = np.zeros(3)
        d[k] = e
        g[..., k] = f(P + d) - f(P - d)
    n = np.linalg.norm(g, axis=-1, keepdims=True)
    return g / np.maximum(n, 1e-9)
