"""隅の陰（環境遮蔽）を光線で測る。三角形の木を作って numba で追う。"""
import numpy as np
from numba import njit, prange


def _build(tri, leaf=4):
    """tri: (n,3,3)。中央値で割った木を平らな配列で返す。"""
    n = len(tri)
    lo, hi = tri.min(1), tri.max(1)
    cen = (lo + hi) / 2
    order = np.arange(n)
    nodes = []

    def rec(a, b):
        i = len(nodes)
        ids = order[a:b]
        mn, mx = lo[ids].min(0), hi[ids].max(0)
        nodes.append([mn, mx, a, b, -1])
        if b - a > leaf:
            ax = int(np.argmax(np.ptp(cen[ids], axis=0)))
            order[a:b] = ids[np.argsort(cen[ids][:, ax], kind='stable')]
            m = (a + b) // 2
            rec(a, m)
            nodes[i][4] = rec(m, b)
        return i

    if n:
        import sys
        sys.setrecursionlimit(10000)
        rec(0, n)
    bb = np.array([[*x[0], *x[1]] for x in nodes], np.float64).reshape(-1, 6)
    ix = np.array([[x[2], x[3], x[4]] for x in nodes], np.int64).reshape(-1, 3)
    return bb, ix, tri[order].astype(np.float64)


@njit(cache=True, fastmath=True)
def _hit(o, d, bb, ix, tri, maxd):
    """最も近い距離。当たらなければ maxd。"""
    best = maxd
    inv = np.empty(3)
    for k in range(3):
        inv[k] = 1.0 / d[k] if abs(d[k]) > 1e-9 else 1e9
    stack = np.empty(64, np.int64)
    sp = 1
    stack[0] = 0
    while sp:
        sp -= 1
        i = stack[sp]
        t0, t1 = 0.0, best
        for k in range(3):
            a = (bb[i, k] - o[k]) * inv[k]
            b = (bb[i, k + 3] - o[k]) * inv[k]
            if a > b:
                a, b = b, a
            if a > t0:
                t0 = a
            if b < t1:
                t1 = b
        if t0 > t1:
            continue
        if ix[i, 2] < 0:
            for j in range(ix[i, 0], ix[i, 1]):
                ax, ay, az = tri[j, 0]
                e1x, e1y, e1z = tri[j, 1, 0] - ax, tri[j, 1, 1] - ay, tri[j, 1, 2] - az
                e2x, e2y, e2z = tri[j, 2, 0] - ax, tri[j, 2, 1] - ay, tri[j, 2, 2] - az
                px, py, pz = d[1] * e2z - d[2] * e2y, d[2] * e2x - d[0] * e2z, d[0] * e2y - d[1] * e2x
                det = e1x * px + e1y * py + e1z * pz
                if abs(det) < 1e-12:
                    continue
                f = 1.0 / det
                sx, sy, sz = o[0] - ax, o[1] - ay, o[2] - az
                u = f * (sx * px + sy * py + sz * pz)
                if u < -1e-6 or u > 1.000001:
                    continue
                qx, qy, qz = sy * e1z - sz * e1y, sz * e1x - sx * e1z, sx * e1y - sy * e1x
                v = f * (d[0] * qx + d[1] * qy + d[2] * qz)
                if v < -1e-6 or u + v > 1.000001:
                    continue
                t = f * (e2x * qx + e2y * qy + e2z * qz)
                if 1e-4 < t < best:
                    best = t
        else:
            stack[sp] = i + 1
            stack[sp + 1] = ix[i, 2]
            sp += 2
    return best


@njit(cache=True, parallel=True, fastmath=True)
def _bake(P, N, D, bb, ix, tri, maxd, bias):
    n = len(P)
    out = np.empty(n)
    for i in prange(n):
        nx, ny, nz = N[i]
        # 法線を軸にした座標
        if abs(ny) < 0.9:
            tx, ty, tz = nz, 0.0, -nx
        else:
            tx, ty, tz = 0.0, -nz, ny
        l = 1.0 / np.sqrt(tx * tx + ty * ty + tz * tz)
        tx *= l; ty *= l; tz *= l
        bx, by, bz = ny * tz - nz * ty, nz * tx - nx * tz, nx * ty - ny * tx
        o = np.empty(3)
        o[0], o[1], o[2] = P[i, 0] + nx * bias[i], P[i, 1] + ny * bias[i], P[i, 2] + nz * bias[i]
        # 画素ごとに回して縞を消す
        a = (i * 2.399963) % 6.283185
        ca, sa = np.cos(a), np.sin(a)
        s = 0.0
        d = np.empty(3)
        for j in range(len(D)):
            x, y, z = D[j, 0] * ca - D[j, 1] * sa, D[j, 0] * sa + D[j, 1] * ca, D[j, 2]
            d[0] = x * tx + y * bx + z * nx
            d[1] = x * ty + y * by + z * ny
            d[2] = x * tz + y * bz + z * nz
            t = _hit(o, d, bb, ix, tri, maxd)
            s += 1.0 - t / maxd
        out[i] = 1.0 - s / len(D)
    return out


def bake(P, N, tri, rays=48, maxd=7.0, bias=0.03):
    """各点の開け具合 0(塞がれている)..1(開けている)。bias は点を浮かせる量（点ごとでも可）。"""
    P, N = np.asarray(P, float).reshape(-1, 3), np.asarray(N, float).reshape(-1, 3)
    if not len(tri) or not len(P):
        return np.ones(len(P))
    k = np.arange(rays) + 0.5
    r = np.sqrt(k / rays)
    th = k * np.pi * (3 - np.sqrt(5))
    D = np.stack([r * np.cos(th), r * np.sin(th), np.sqrt(np.maximum(1e-4, 1 - r * r))], -1)
    bb, ix, t = _build(np.asarray(tri, float))
    return _bake(P, N, D, bb, ix, t, maxd, np.broadcast_to(np.asarray(bias, float), len(P)).copy())
