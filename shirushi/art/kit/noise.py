"""ベクトル化したノイズ。period を渡すと継ぎ目なく繰り返せる。"""
import numpy as np


def _hash(ix, iy, iz, seed):
    n = (ix.astype(np.int64) * 374761393 + iy.astype(np.int64) * 668265263 + iz.astype(np.int64) * 2147483647 + seed * 1274126177) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return (n ^ (n >> 16)) & 0xFFFFFFFF


def _wrap(i, p):
    return np.mod(i, p) if p else i


def value(x, y, z=0.0, seed=0, period=None):
    """0..1 の値ノイズ。"""
    x, y, z = np.broadcast_arrays(np.asarray(x, float), np.asarray(y, float), np.asarray(z, float))
    xi, yi, zi = np.floor(x).astype(int), np.floor(y).astype(int), np.floor(z).astype(int)
    fx, fy, fz = x - xi, y - yi, z - zi
    u, v, w = [f * f * f * (f * (f * 6 - 15) + 10) for f in (fx, fy, fz)]
    r = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                h = _hash(_wrap(xi + dx, period), _wrap(yi + dy, period), zi + dz, seed) / 4294967295.0
                r = r + h * (u if dx else 1 - u) * (v if dy else 1 - v) * (w if dz else 1 - w)
    return r


def perlin(x, y, z=0.0, seed=0, period=None):
    """おおよそ -1..1 の勾配ノイズ。"""
    x, y, z = np.broadcast_arrays(np.asarray(x, float), np.asarray(y, float), np.asarray(z, float))
    xi, yi, zi = np.floor(x).astype(int), np.floor(y).astype(int), np.floor(z).astype(int)
    fx, fy, fz = x - xi, y - yi, z - zi
    u, v, w = [f * f * f * (f * (f * 6 - 15) + 10) for f in (fx, fy, fz)]
    r = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                h = _hash(_wrap(xi + dx, period), _wrap(yi + dy, period), zi + dz, seed)
                a = (h & 0xFFFF) / 65535.0 * 2 * np.pi
                c = (h >> 16) / 65535.0 * 2 - 1
                s = np.sqrt(np.maximum(0, 1 - c * c))
                g = np.cos(a) * s * (fx - dx) + np.sin(a) * s * (fy - dy) + c * (fz - dz)
                r = r + g * (u if dx else 1 - u) * (v if dy else 1 - v) * (w if dz else 1 - w)
    return r * 1.6


def fbm(x, y, z=0.0, octaves=5, seed=0, period=None, gain=0.5, fn=perlin):
    s, a, t = 0, 1.0, 0
    x, y, z = np.asarray(x, float), np.asarray(y, float), np.asarray(z, float)
    for i in range(octaves):
        k = 2 ** i
        s = s + a * fn(x * k, y * k, z * k, seed + i * 17, period * k if period else None)
        t += a
        a *= gain
    return s / t


def ridged(x, y, z=0.0, octaves=5, seed=0, period=None):
    """尾根の立ったノイズ 0..1。筋・ひび・雷光に。"""
    s, a, t = 0, 1.0, 0
    for i in range(octaves):
        k = 2 ** i
        n = 1 - np.abs(perlin(np.asarray(x) * k, np.asarray(y) * k, np.asarray(z) * k, seed + i * 31, period * k if period else None))
        s = s + a * n * n
        t += a
        a *= 0.5
    return s / t


def worley(x, y, seed=0, period=None, k=1):
    """最寄りの点までの距離（k=1: F1, k=2: F2-F1）。細胞・石・鱗に。"""
    x, y = np.asarray(x, float), np.asarray(y, float)
    xi, yi = np.floor(x).astype(int), np.floor(y).astype(int)
    d1 = np.full(x.shape, 9.0)
    d2 = np.full(x.shape, 9.0)
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            cx, cy = xi + dx, yi + dy
            h = _hash(_wrap(cx, period), _wrap(cy, period), np.zeros_like(cx), seed)
            px, py = cx + (h & 0xFFFF) / 65535.0, cy + (h >> 16) / 65535.0
            d = np.hypot(x - px, y - py)
            d2 = np.where(d < d1, d1, np.minimum(d2, d))
            d1 = np.minimum(d1, d)
    return d1 if k == 1 else d2 - d1


def grid(w, h=None, scale=1.0):
    """画素の中心座標 (x, y) を 0..scale の範囲で返す。"""
    h = h or w
    y, x = np.mgrid[0:h, 0:w]
    return (x + 0.5) / w * scale, (y + 0.5) / h * scale


def norm(a):
    a = np.asarray(a, float)
    lo, hi = a.min(), a.max()
    return (a - lo) / (hi - lo + 1e-12)


def smooth(a, b, v):
    t = np.clip((np.asarray(v, float) - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)
