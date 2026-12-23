"""小さな立体（岩・氷・葉・折鶴・蝶）を面ごとに塗って回す、簡易3D描画。

座標は 右+x, 上+y, 手前+z。出力は画面座標（y下向き）。
"""
import numpy as np
from numba import njit
from scipy.spatial import ConvexHull


def rot(ax, ay, az):
    """X→Y→Z の順の回転行列（度）"""
    a, b, c = np.radians([ax, ay, az])
    X = np.array([[1, 0, 0], [0, np.cos(a), -np.sin(a)], [0, np.sin(a), np.cos(a)]])
    Y = np.array([[np.cos(b), 0, np.sin(b)], [0, 1, 0], [-np.sin(b), 0, np.cos(b)]])
    Z = np.array([[np.cos(c), -np.sin(c), 0], [np.sin(c), np.cos(c), 0], [0, 0, 1]])
    return Z @ Y @ X


def spin(axis, deg):
    """任意軸の回転行列"""
    a = np.asarray(axis, float)
    a /= np.linalg.norm(a)
    t = np.radians(deg)
    K = np.array([[0, -a[2], a[1]], [a[2], 0, -a[0]], [-a[1], a[0], 0]])
    return np.eye(3) + np.sin(t) * K + (1 - np.cos(t)) * K @ K


@njit(cache=True)
def _raster(T, UV, H, W):
    """T: 三角形(n,3,3) 画素座標+奥行き。面番号・uv・奥行き・縁までの近さ"""
    zb = np.full((H, W), -1e9, np.float32)
    fid = np.full((H, W), -1, np.int32)
    uu = np.zeros((H, W), np.float32)
    vv = np.zeros((H, W), np.float32)
    for i in range(T.shape[0]):
        x0, y0, z0 = T[i, 0]
        x1, y1, z1 = T[i, 1]
        x2, y2, z2 = T[i, 2]
        A = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if abs(A) < 1e-9:
            continue
        for y in range(max(0, int(min(y0, y1, y2))), min(H, int(max(y0, y1, y2)) + 2)):
            for x in range(max(0, int(min(x0, x1, x2))), min(W, int(max(x0, x1, x2)) + 2)):
                px, py = x + 0.5, y + 0.5
                b = ((px - x0) * (y2 - y0) - (x2 - x0) * (py - y0)) / A
                c = ((x1 - x0) * (py - y0) - (px - x0) * (y1 - y0)) / A
                a = 1 - b - c
                if a < 0 or b < 0 or c < 0:
                    continue
                z = a * z0 + b * z1 + c * z2
                if z > zb[y, x]:
                    zb[y, x] = z
                    fid[y, x] = i
                    uu[y, x] = a * UV[i, 0, 0] + b * UV[i, 1, 0] + c * UV[i, 2, 0]
                    vv[y, x] = a * UV[i, 0, 1] + b * UV[i, 1, 1] + c * UV[i, 2, 1]
    return fid, uu, vv, zb


LIGHT = np.array([-0.45, 0.70, 0.55])
LIGHT = LIGHT / np.linalg.norm(LIGHT)


def draw(V, F, size, ss=4, uv=None, persp=0.25, two_sided=False, light=LIGHT):
    """V:(n,3) -1..1, F:三角形。返り値 fid, u, v, 明るさ(0..1, 面ごと), 法線z"""
    n = size * ss
    V = np.asarray(V, float)
    F = np.asarray(F, int)
    k = 1 / (1 - V[:, 2] * persp)
    S = np.stack([(V[:, 0] * k + 1) * n / 2, (1 - V[:, 1] * k) * n / 2, V[:, 2] * n / 2], -1)
    T = S[F]
    uvs = np.zeros((len(F), 3, 2)) if uv is None else np.asarray(uv, float)
    fid, u, v, z = _raster(T, uvs, n, n)
    N = np.cross(V[F[:, 1]] - V[F[:, 0]], V[F[:, 2]] - V[F[:, 0]])
    N /= np.linalg.norm(N, axis=1, keepdims=True) + 1e-12
    if two_sided:
        N = np.where(N[:, 2:3] < 0, -N, N)
    lum = np.clip(N @ light * 0.5 + 0.5, 0, 1)
    m = fid >= 0
    L = np.where(m, lum[np.maximum(fid, 0)], 0)
    return dict(fid=fid, mask=m, u=u, v=v, lum=L, nz=np.where(m, N[np.maximum(fid, 0), 2], 0), z=z, N=N)


def rock(rng, n=14, squash=(1, 1, 1), jitter=0.25):
    """角ばった凸多面体。平らな割れ面が出るように点を間引く"""
    p = rng.normal(size=(n, 3))
    p /= np.linalg.norm(p, axis=1, keepdims=True)
    p *= 1 - rng.uniform(0, jitter, (n, 1))
    p *= np.asarray(squash)
    h = ConvexHull(p)
    F = h.simplices.copy()
    c = p.mean(0)
    for i, f in enumerate(F):
        a, b, d = p[f]
        if np.dot(np.cross(b - a, d - a), a - c) < 0:
            F[i] = f[::-1]
    return p, F


def sheet(shape, size, M, ss=6, w=1.0, h=1.0, bend=None, n=10, persp=0.2, shift=(0, 0, 0)):
    """曲がった薄い板に絵を貼って回す。shape(u,v)->段番号(-1=なし)。u,v は -1..1（v は上が+1）。

    bend(x,y)->z で反りを付ける。返り値: 段番号(ss倍), 裏向きか, 明るさ
    """
    g = np.linspace(-1, 1, n + 1)
    U, W = np.meshgrid(g, g)
    P = np.stack([U * w, W * h, np.zeros_like(U)], -1).reshape(-1, 3)
    if bend is not None:
        P[:, 2] = bend(U.ravel(), W.ravel())
    V = P @ np.asarray(M).T + np.asarray(shift)
    F, UV = [], []
    for j in range(n):
        for i in range(n):
            a, b, c, d = j * (n + 1) + i, j * (n + 1) + i + 1, (j + 1) * (n + 1) + i + 1, (j + 1) * (n + 1) + i
            for f in ((a, b, c), (a, c, d)):
                F.append(f)
                UV.append([(U.flat[k], W.flat[k]) for k in f])
    F = np.array(F)
    o = draw(V, F, size, ss, uv=UV, persp=persp, two_sided=True)
    N = np.cross(V[F[:, 1]] - V[F[:, 0]], V[F[:, 2]] - V[F[:, 0]])
    back = (N[np.maximum(o["fid"], 0), 2] < 0) & o["mask"]
    s = shape(o["u"], o["v"]).astype(np.int16)
    s[~o["mask"]] = -1
    return s, back, o["lum"], o["z"]
