"""周期つきの雑音。すべて numba で一括計算する。

x,y,z は同じ形の配列（または放送可能な配列）。per=(px,py,pz) は格子の周期で、整数。
時間を z に入れ、z が pz だけ進むと元に戻るので、ループするコマ絵が継ぎ目なく作れる。
"""
import numpy as np
from numba import njit, prange

BIG = 1 << 20


@njit(cache=True, inline="always")
def _hash(x, y, z, seed):
    h = (x * 374761393 + y * 668265263 + z * 2147483647 + seed * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 16)) * 2246822519) & 0xFFFFFFFF
    return (h ^ (h >> 13)) & 0xFFFFFFFF


@njit(cache=True, inline="always")
def _grad(h, x, y, z):
    h &= 15
    u = x if h < 8 else y
    v = y if h < 4 else (x if h == 12 or h == 14 else z)
    return (u if (h & 1) == 0 else -u) + (v if (h & 2) == 0 else -v)


@njit(cache=True, inline="always")
def _fade(t):
    return t * t * t * (t * (t * 6 - 15) + 10)


@njit(cache=True)
def _perlin(x, y, z, px, py, pz, seed):
    fx, fy, fz = np.floor(x), np.floor(y), np.floor(z)
    X, Y, Z = int(fx), int(fy), int(fz)
    x -= fx
    y -= fy
    z -= fz
    u, v, w = _fade(x), _fade(y), _fade(z)
    r = 0.0
    for dz in range(2):
        wz = w if dz else 1 - w
        for dy in range(2):
            wy = v if dy else 1 - v
            for dx in range(2):
                wx = u if dx else 1 - u
                g = _grad(_hash((X + dx) % px, (Y + dy) % py, (Z + dz) % pz, seed), x - dx, y - dy, z - dz)
                r += wx * wy * wz * g
    return r


@njit(cache=True, parallel=True)
def _fbm(x, y, z, px, py, pz, octaves, gain, ridged, seed):
    out = np.empty(x.size, np.float32)
    for i in prange(x.size):
        a, s, f, n = 1.0, 0.0, 1, 0.0
        for o in range(octaves):
            v = _perlin(x[i] * f, y[i] * f, z[i] * f, px * f, py * f, pz * f, seed + o * 101)
            if ridged:
                v = 1 - 2 * abs(v)
            s += v * a
            n += a
            a *= gain
            f *= 2
        out[i] = s / n
    return out


@njit(cache=True, parallel=True)
def _worley(x, y, z, px, py, pz, seed, jitter):
    n = x.size
    f1 = np.empty(n, np.float32)
    f2 = np.empty(n, np.float32)
    cid = np.empty(n, np.float32)
    for i in prange(n):
        X, Y, Z = int(np.floor(x[i])), int(np.floor(y[i])), int(np.floor(z[i]))
        a, b, c = 9.0, 9.0, 0
        for dz in range(-1, 2):
            for dy in range(-1, 2):
                for dx in range(-1, 2):
                    h = _hash((X + dx) % px, (Y + dy) % py, (Z + dz) % pz, seed)
                    ox = 0.5 + jitter * ((h & 1023) / 1023 - 0.5)
                    oy = 0.5 + jitter * (((h >> 10) & 1023) / 1023 - 0.5)
                    oz = 0.5 + jitter * (((h >> 20) & 1023) / 1023 - 0.5)
                    d = (X + dx + ox - x[i]) ** 2 + (Y + dy + oy - y[i]) ** 2 + (Z + dz + oz - z[i]) ** 2
                    if d < a:
                        b = a
                        a = d
                        c = h
                    elif d < b:
                        b = d
        f1[i] = np.sqrt(a)
        f2[i] = np.sqrt(b)
        cid[i] = (c % 65521) / 65521
    return f1, f2, cid


def _prep(x, y, z):
    x, y, z = np.broadcast_arrays(np.asarray(x, np.float64), np.asarray(y, np.float64), np.asarray(z, np.float64))
    return x.shape, x.ravel().copy(), y.ravel().copy(), z.ravel().copy()


def _per(per):
    return tuple(int(p) if p else BIG for p in per)


def fbm(x, y, z=0.0, per=(0, 0, 0), octaves=3, gain=0.5, seed=0):
    """-1..1 付近の雲状ノイズ"""
    s, x, y, z = _prep(x, y, z)
    return _fbm(x, y, z, *_per(per), octaves, gain, False, seed).reshape(s) * 1.5


def ridged(x, y, z=0.0, per=(0, 0, 0), octaves=3, gain=0.5, seed=0):
    """筋が立つノイズ（1に近いほど峰）"""
    s, x, y, z = _prep(x, y, z)
    return _fbm(x, y, z, *_per(per), octaves, gain, True, seed).reshape(s)


def worley(x, y, z=0.0, per=(0, 0, 0), seed=0, jitter=1.0):
    """(F1, F2, 細胞ごとの乱数)"""
    s, x, y, z = _prep(x, y, z)
    a, b, c = _worley(x, y, z, *_per(per), seed, jitter)
    return a.reshape(s), b.reshape(s), c.reshape(s)
