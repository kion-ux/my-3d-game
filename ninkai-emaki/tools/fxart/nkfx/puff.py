"""丸い塊（煙・爆炎・水の粒）を、球の集まりとして描く。

球を高さ場に重ね、球ごとの丸みと全体の丸みを混ぜて光を当てるので、
アニメの爆煙のような「輪郭のはっきりした丸い房」になる。eat で片側から丸く欠けさせ、三日月になって散る。
"""
import numpy as np
from numba import njit
from scipy import ndimage as ndi

from . import noise

_tex = {}


def bite_tex(seed=0, n=512, cells=6):
    """丸い噛み跡用の順位テクスチャ（0..1で均一、継ぎ目なし）"""
    k = (seed, n, cells)
    if k not in _tex:
        y, x = np.mgrid[0:n, 0:n] / n
        wx = x * cells + noise.fbm(x * 4, y * 4, 0.3, (4, 4, 0), 2, seed=seed) * 0.35
        wy = y * cells + noise.fbm(x * 4, y * 4, 7.3, (4, 4, 0), 2, seed=seed + 1) * 0.35
        f1, _, c = noise.worley(wx, wy, 0.5, (cells, cells, 0), seed + 3, 0.95)
        g1, _, _ = noise.worley(wx * 2, wy * 2, 0.5, (cells * 2, cells * 2, 0), seed + 9, 0.95)
        v = f1 + 0.35 * g1 + c * 0.35
        r = np.empty(n * n, np.float32)
        r[np.argsort(v.ravel(), kind="stable")] = np.linspace(0, 1, n * n)
        _tex[k] = r.reshape(n, n)
    return _tex[k]


@njit(cache=True)
def _splat(P, H, W, tex):
    """P: x,y,z,r,heat,eat,穴の向き,乱数（画素単位）。手前の球の情報を返す"""
    T = tex.shape[0]
    zb = np.full((H, W), -1e9, np.float32)
    zl = np.full((H, W), -1e9, np.float32)      # 2番目の高さ（谷の影に使う）
    nx = np.zeros((H, W), np.float32)
    ny = np.zeros((H, W), np.float32)
    ht = np.zeros((H, W), np.float32)
    idx = np.full((H, W), -1, np.int32)
    for i in range(P.shape[0]):
        cx, cy, cz, r, heat, eat, u, v = P[i]
        if r < 0.5:
            continue
        r2 = r * r
        for y in range(max(0, int(cy - r)), min(H, int(cy + r) + 2)):
            dy = y - cy
            for x in range(max(0, int(cx - r)), min(W, int(cx + r) + 2)):
                dx = x - cx
                q = r2 - dx * dx - dy * dy
                if q <= 0:
                    continue
                q = np.sqrt(q)
                if eat > 0:
                    # 丸い穴を片側から広げ、最後は三日月の切れ端にして消す
                    e = eat * 1.62 * r
                    o = r * (1.02 - 0.40 * eat)
                    hx, hy = dx - np.cos(u) * o, dy - np.sin(u) * o
                    tx = tex[int((y * 0.9 + v) % T), int((x * 0.9 + v * 3) % T)]
                    if hx * hx + hy * hy < (e * (0.86 + 0.28 * tx)) ** 2:
                        continue
                z = cz + q
                if z > zb[y, x]:
                    zl[y, x] = zb[y, x]
                    zb[y, x] = z
                    nx[y, x] = dx / r
                    ny[y, x] = dy / r
                    ht[y, x] = heat
                    idx[y, x] = i
                elif z > zl[y, x]:
                    zl[y, x] = z
    return zb, zl, nx, ny, ht, idx


def cauliflower(rng, x, y, z, r, heat, eat=0.0, kids=7, kr=(0.32, 0.55), spread=0.78):
    """1つの塊を、親球＋表面の小球に分ける"""
    out = [(x, y, z, r, heat, eat)]
    for _ in range(kids):
        a = rng.uniform(0, 2 * np.pi)
        e = np.arcsin(rng.uniform(-0.15, 0.95))
        q = r * rng.uniform(*kr)
        d = r * spread
        out.append((x + np.cos(a) * np.cos(e) * d, y + np.sin(a) * np.cos(e) * d, z + np.sin(e) * d * 0.8, q,
                    heat, eat))
    return out


LIGHT = np.array([-0.46, -0.68, 0.57], np.float32)


def render(balls, size, ss, seed=0, light=LIGHT, body=0.35, center=None, radius=None, lump=0.05, cells=6, zex=2.6):
    """balls: [(x,y,z,r,heat,eat)] を中心原点 -1..1 で。

    zex は前後の間隔の誇張。大きいほど手前の房が奥の房を丸い弧で隠す（1だと直線で交わって岩に見える）。
    返り値 dict: mask, lam(0..1 の明るさ), heat, cav(0..1 谷の深さ), z, idx
    """
    n = size * ss
    k = n / 2
    rng = np.random.default_rng(seed + 991)
    P = np.asarray(balls, np.float64).reshape(-1, 6)
    Q = np.zeros((len(P), 8))
    Q[:, 0] = (P[:, 0] + 1) * k
    Q[:, 1] = (P[:, 1] + 1) * k
    Q[:, 2] = P[:, 2] * k * zex
    Q[:, 3] = P[:, 3] * k
    Q[:, 4:6] = P[:, 4:6]
    Q[:, 6] = rng.normal(0.75, 1.0, len(P))      # 穴の開く向き。光と反対側に寄せる
    Q[:, 7] = rng.uniform(0, 512, len(P))
    zb, zl, nx, ny, ht, idx = _splat(Q, n, n, bite_tex(seed % 5, cells=cells))
    m = idx >= 0
    # 全体の丸み
    if center is None:
        w = P[:, 3] ** 2 + 1e-6
        center = ((P[:, 0] * w).sum() / w.sum(), (P[:, 1] * w).sum() / w.sum())
    if radius is None:
        radius = max(0.15, np.max(np.hypot(P[:, 0] - center[0], P[:, 1] - center[1]) + P[:, 3]) if len(P) else 1)
    yy, xx = np.mgrid[0:n, 0:n].astype(np.float32) / k - 1 + 0.5 / k
    gx, gy = np.clip((xx - center[0]) / radius, -1, 1), np.clip((yy - center[1]) / radius, -1, 1)
    X = nx * (1 - body) + gx * body
    Y = ny * (1 - body) + gy * body
    if lump:
        f = 5.0
        X = X + noise.fbm(xx * f, yy * f, 0.5, octaves=2, seed=seed) * lump
        Y = Y + noise.fbm(xx * f, yy * f, 9.5, octaves=2, seed=seed) * lump
    Z = np.sqrt(np.clip(1 - X * X - Y * Y, 0, 1))
    lam = np.clip((X * light[0] + Y * light[1] + Z * light[2]) * 0.5 + 0.5, 0, 1)
    # 谷: 周囲より奥まっている所
    zz = np.where(m, zb, zb[m].min() if m.any() else 0)
    cav = np.clip((ndi.gaussian_filter(zz, k * 0.05) - zz) / (k * 0.10), 0, 1) * m
    return dict(mask=m, lam=np.where(m, lam, 0), heat=ht, cav=cav, z=zb, idx=idx, nx=X, ny=Y)


SMOKE_LV = (0.10, 0.36, 0.62, 0.88)


def tone(o, edges=(0.42, 0.62, 0.80), cav=0.30):
    """煙の塗り分け: 影・基調・明・縁の光。谷は暗く沈める"""
    b = np.digitize(o["lam"] - cav * o["cav"], edges).astype(np.int16)
    b[~o["mask"]] = -1
    return b


def cluster(rng, n, spread, r, zr=0.5, jitter=0.25):
    """円盤状にむらなく並べた塊の種。(角度, 半径, 奥行き, 大きさ, 位相ずれ)"""
    out = []
    for i in range(n):
        a = i * 2.39996 + rng.uniform(-.3, .3)
        q = ((i + 0.5) / n) ** 0.5
        out.append((a, q * spread, np.sqrt(max(0, 1 - q * q)) * rng.uniform(.5, 1) * zr, r * rng.uniform(1 - jitter, 1 + jitter), rng.uniform(-1, 1)))
    return out


def liquid(balls, size, ss, blur=0.022, merge=0.5, rim=0.30, light=LIGHT, zex=1.4, foam=0.0, foam_seed=0, t=0.0):
    """粒の集まりを、なめらかにつながった水面として塗る。段: 0深い 1基調 2明 3白(縁の泡と照り)"""
    n = size * ss
    k = n / 2
    o = render(balls, size, ss, lump=0, zex=zex)
    m = o["mask"].astype(np.float32)
    s = blur * k
    w = ndi.gaussian_filter(m, s)
    inside = w > merge
    z = ndi.gaussian_filter(np.where(o["mask"], o["z"], 0).astype(np.float32), s) / np.maximum(w, 1e-3)
    gy, gx = np.gradient(z)
    nz = 1 / np.sqrt(gx * gx + gy * gy + 1)
    nx, ny = -gx * nz, -gy * nz
    d = ndi.distance_transform_edt(inside) / k
    lam = nx * light[0] + ny * light[1] + nz * light[2]
    H = np.array([light[0], light[1], light[2] + 1.0])
    H /= np.linalg.norm(H)
    spec = np.clip(nx * H[0] + ny * H[1] + nz * H[2], 0, 1)
    b = np.full((n, n), 1, np.int16)
    b[(lam < 0.30) | (nz < 0.42)] = 0
    b[lam > 0.80] = 2
    b[(spec > 0.975) & (d > 0.02)] = 3
    if rim:
        b[d < rim * 0.06] = 2
    if foam:
        yy, xx = np.mgrid[0:n, 0:n] / k
        f1, f2, _ = noise.worley(xx * 9, yy * 9 - t, t * 2, seed=foam_seed)
        b[(f2 - f1 < 0.16 * foam) & (d < 0.10)] = 3
    b[~inside] = -1
    return b, dict(inside=inside, d=d, lam=lam, z=z, o=o)
