"""2次元流体（安定流体法＋渦の強調＋浮力）。炎・煙・墨のほどけ方を作る。

座標: 配列は [y,x]、y は下向き。速度は「マス/ステップ」。上向きの浮力は負の y。
"""
import numpy as np
from numba import njit, prange
from scipy.fft import dctn, idctn


@njit(cache=True, parallel=True)
def _advect(f, u, v, dt):
    H, W = f.shape
    out = np.empty_like(f)
    for y in prange(H):
        for x in range(W):
            px = min(max(x - u[y, x] * dt, 0.0), W - 1.001)
            py = min(max(y - v[y, x] * dt, 0.0), H - 1.001)
            i, j = int(px), int(py)
            a, b = px - i, py - j
            out[y, x] = ((f[j, i] * (1 - a) + f[j, i + 1] * a) * (1 - b)
                         + (f[j + 1, i] * (1 - a) + f[j + 1, i + 1] * a) * b)
    return out


@njit(cache=True, parallel=True)
def _mac(f, fwd, back, u, v, dt):
    """マコーマック補正（なまりを減らし、近傍の範囲に収める）"""
    H, W = f.shape
    out = np.empty_like(f)
    for y in prange(H):
        for x in range(W):
            px = min(max(x - u[y, x] * dt, 0.0), W - 1.001)
            py = min(max(y - v[y, x] * dt, 0.0), H - 1.001)
            i, j = int(px), int(py)
            lo = min(f[j, i], f[j, i + 1], f[j + 1, i], f[j + 1, i + 1])
            hi = max(f[j, i], f[j, i + 1], f[j + 1, i], f[j + 1, i + 1])
            out[y, x] = min(max(fwd[y, x] + 0.5 * (f[y, x] - back[y, x]), lo), hi)
    return out


class Fluid:
    def __init__(self, n, seed=0, vort=0.25, buoy=0.0, visc_drag=0.0, wall=3):
        self.n = n
        self.u = np.zeros((n, n), np.float32)
        self.v = np.zeros((n, n), np.float32)
        self.q = {}
        self.vort = vort
        self.buoy = buoy
        self.drag = visc_drag
        self.rng = np.random.default_rng(seed)
        k = np.pi * np.arange(n) / n
        lam = 2 * np.cos(k)[None, :] + 2 * np.cos(k)[:, None] - 4
        lam[0, 0] = 1
        self.lam = lam.astype(np.float32)
        e = np.minimum(np.arange(n), np.arange(n)[::-1]).astype(np.float32)
        e = np.clip(e / wall, 0, 1)
        self.sponge = e[None, :] * e[:, None]
        self.yy, self.xx = np.mgrid[0:n, 0:n].astype(np.float32)

    def field(self, name):
        if name not in self.q:
            self.q[name] = np.zeros((self.n, self.n), np.float32)
        return self.q[name]

    def splat(self, name, x, y, r, amt, u=0.0, v=0.0, mode="max"):
        """-1..1 座標の円形に量と速度を足す"""
        k = self.n / 2
        d2 = ((self.xx - (x + 1) * k) ** 2 + (self.yy - (y + 1) * k) ** 2) / (r * k) ** 2
        w = np.exp(-d2 * 2.0).astype(np.float32)
        f = self.field(name)
        if mode == "max":
            np.maximum(f, w * amt, out=f)
        else:
            f += w * amt
        if u or v:
            self.u += w * u
            self.v += w * v

    def project(self):
        u, v = self.u, self.v
        div = np.zeros_like(u)
        div[:, 1:-1] += (u[:, 2:] - u[:, :-2]) * 0.5
        div[1:-1, :] += (v[2:, :] - v[:-2, :]) * 0.5
        p = idctn(dctn(div, type=2, norm="ortho", overwrite_x=True) / self.lam, type=2, norm="ortho",
                  overwrite_x=True).astype(np.float32)
        u[:, 1:-1] -= (p[:, 2:] - p[:, :-2]) * 0.5
        v[1:-1, :] -= (p[2:, :] - p[:-2, :]) * 0.5

    def step(self, dt=1.0, buoy_field="T", cool=None):
        u, v = self.u, self.v
        if self.buoy and buoy_field in self.q:
            v -= self.q[buoy_field] * self.buoy * dt
        if self.vort:
            w = np.zeros_like(u)
            w[:, 1:-1] += (v[:, 2:] - v[:, :-2]) * 0.5
            w[1:-1, :] -= (u[2:, :] - u[:-2, :]) * 0.5
            a = np.abs(w)
            gx, gy = np.zeros_like(u), np.zeros_like(u)
            gx[:, 1:-1] = (a[:, 2:] - a[:, :-2]) * 0.5
            gy[1:-1, :] = (a[2:, :] - a[:-2, :]) * 0.5
            m = np.sqrt(gx * gx + gy * gy) + 1e-4
            u += self.vort * dt * gy / m * w
            v -= self.vort * dt * gx / m * w
        u *= self.sponge
        v *= self.sponge
        self.project()
        if self.drag:
            u *= 1 - self.drag * dt
            v *= 1 - self.drag * dt
        for k in list(self.q):
            f = self.q[k]
            a = _advect(f, u, v, dt)
            b = _advect(a, u, v, -dt)
            self.q[k] = _mac(f, a, b, u, v, dt)
        self.u, self.v = _advect(u, u, v, dt), _advect(v, u, v, dt)
        if cool:
            for k, (mul, sub) in cool.items():
                self.q[k] = np.maximum(self.q[k] * mul - sub, 0)


def loop_blend(a, n):
    """長さ n+m の列を、終わりの m コマで頭へ混ぜて n コマのループにする"""
    m = len(a) - n
    out = np.array(a[:n], np.float32)
    for i in range(m):
        w = (i + 1) / (m + 1)
        out[i] = a[i] * w + a[n + i] * (1 - w)
    return out
