"""線の道具: 太さの変わる折れ線、稲妻、筆の掠れ、飛沫。"""
import numpy as np
from numba import njit

from . import noise


@njit(cache=True)
def _poly(P, H, W, pad, d, u, s, w):
    """P: x,y,half,u の列（画素単位）。中心線までの距離を太さで割った値が最小の線を採る"""
    for i in range(P.shape[0] - 1):
        x0, y0, w0, u0 = P[i]
        x1, y1, w1, u1 = P[i + 1]
        if u1 < u0:       # 線の切れ目
            continue
        m = max(w0, w1) + pad
        dx, dy = x1 - x0, y1 - y0
        L2 = dx * dx + dy * dy
        if L2 < 1e-9:
            continue
        L = np.sqrt(L2)
        for y in range(max(0, int(min(y0, y1) - m)), min(H, int(max(y0, y1) + m) + 2)):
            for x in range(max(0, int(min(x0, x1) - m)), min(W, int(max(x0, x1) + m) + 2)):
                t = ((x + 0.5 - x0) * dx + (y + 0.5 - y0) * dy) / L2
                t = min(max(t, 0.0), 1.0)
                ex, ey = x + 0.5 - x0 - dx * t, y + 0.5 - y0 - dy * t
                e = np.sqrt(ex * ex + ey * ey)
                ww = w0 + (w1 - w0) * t
                k = e / max(ww, 1e-3)
                if e < m and k < d[y, x]:
                    d[y, x] = k
                    u[y, x] = u0 + (u1 - u0) * t
                    s[y, x] = np.copysign(k, dx * ey - dy * ex) if L > 0 else k
                    w[y, x] = ww


class Lines:
    """線の束。d=中心線からの距離/半幅（1未満が内側）、u=線に沿った位置、s=符号つき、w=半幅(-1..1単位)"""

    def __init__(self, size, ss=4):
        self.n = size * ss
        self.k = self.n / 2
        z = (self.n, self.n)
        self.d = np.full(z, 1e6, np.float32)
        self.u = np.zeros(z, np.float32)
        self.s = np.zeros(z, np.float32)
        self.w = np.zeros(z, np.float32)

    def add(self, pts, half, u=None, pad=0.05):
        pts = np.asarray(pts, np.float64)
        n = len(pts)
        P = np.zeros((n, 4))
        P[:, :2] = (pts + 1) * self.k
        P[:, 2] = np.broadcast_to(np.asarray(half, np.float64), n) * self.k
        if u is None:
            L = np.r_[0, np.cumsum(np.hypot(*np.diff(pts, axis=0).T))]
            u = L / max(L[-1], 1e-9)
        P[:, 3] = u
        _poly(P, self.n, self.n, pad * self.k, self.d, self.u, self.s, self.w)
        return self


def bezier(p, n=48):
    """制御点 2..4 個のベジエ曲線"""
    t = np.linspace(0, 1, n)[:, None]
    lev = [np.broadcast_to(np.asarray(q, np.float64), (n, 2)) for q in p]
    while len(lev) > 1:
        lev = [a * (1 - t) + b * t for a, b in zip(lev[:-1], lev[1:])]
    return np.array(lev[0])


def spline(p, n=64, closed=False):
    """点を通る滑らかな曲線（Catmull-Rom）"""
    p = np.asarray(p, np.float64)
    q = np.vstack([p[-1:], p, p[:2]]) if closed else np.vstack([2 * p[:1] - p[1:2], p, 2 * p[-1:] - p[-2:-1]])
    m = len(p) if closed else len(p) - 1
    t = np.linspace(0, m, n)
    i = np.minimum(t.astype(int), m - 1)
    f = (t - i)[:, None]
    a, b, c, d = q[i], q[i + 1], q[i + 2], q[i + 3]
    return 0.5 * (2 * b + (c - a) * f + (2 * a - 5 * b + 4 * c - d) * f ** 2 + (3 * b - a - 3 * c + d) * f ** 3)


def jag(rng, a, b, rough=0.22, depth=4):
    """稲妻の折れ線。長さの揃わない直線どうしが鋭く折れるように、分割位置を散らし、細かい段でも弱めすぎない"""
    p = [np.asarray(a, float), np.asarray(b, float)]
    for lv in range(depth):
        q = [p[0]]
        side = rng.choice([-1, 1])
        for s, e in zip(p[:-1], p[1:]):
            d = e - s
            side = -side if rng.random() < .8 else side
            nrm = np.array([-d[1], d[0]])
            m = s + d * rng.uniform(0.28, 0.72) + nrm * rough * (1.0 if lv == 0 else 1.45) * rng.uniform(0.35, 1.0) * side
            q += [m, e]
        p = q
    return np.array(p)


def taper(n, head=0.15, tail=0.6, minw=0.0, sharp=1.0):
    """入りと抜けの太さ 0..1"""
    t = np.linspace(0, 1, n)
    a = np.clip(t / max(head, 1e-6), 0, 1) ** 0.8
    b = np.clip((1 - t) / max(tail, 1e-6), 0, 1) ** sharp
    return np.maximum(np.minimum(a, b), minw)


def bristle(u, s, seed=0, along=5.0, across=9.0):
    """筆の毛筋 0..1。u 方向に長く伸びた筋"""
    n = noise.fbm(u * along, s * across, 0.5, octaves=3, gain=0.6, seed=seed)
    m = noise.fbm(u * along * 0.4, s * across * 2.3, 4.5, octaves=2, seed=seed + 5)
    return np.clip(0.5 + 0.5 * (n * 0.7 + m * 0.5), 0, 1)
