#!/usr/bin/env python
"""TIDEWALL エフェクト / デカール / 蔦 / 窓 / 空 / 看板 / UI テクスチャ生成

  python gen_fx.py                 すべて作り直して SourceAssets へ書き出す
  python gen_fx.py --only Smoke    名前に一致するものだけ
  python gen_fx.py --preview       低解像度でプレビュー先にだけ書く (SourceAssets は触らない)
  python gen_fx.py --list          ジョブ一覧

画像座標は配列の [行(下向き), 列(右向き)]。法線は DirectX 規約 (G = 下向きが正)。
"""
import argparse
import json
import math
import os
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "Blender"))

import bpy  # noqa: E402  (bmesh より先に読む)
import numpy as np  # noqa: E402
from PIL import Image, ImageDraw, ImageFilter, ImageFont  # noqa: E402
from scipy import fft as sfft  # noqa: E402
from scipy import ndimage as ndi  # noqa: E402
from scipy.spatial import cKDTree  # noqa: E402

from twlib import *  # noqa: E402,F401,F403
from twlib.paths import DATA, PREVIEW, TEX, THREADS, heavy  # noqa: E402

TAU = math.tau
F32 = np.float32
ARGS = argparse.Namespace(preview=False, only=None, cache=False)
JOBS = {}
FONT_JP = "/usr/share/fonts/opentype/ipafont-gothic/ipagp.ttf"
POOL = ThreadPoolExecutor(THREADS)


def job(*outputs):
    """生成ジョブの登録。outputs は書き出すファイル名の語幹"""
    def deco(fn):
        JOBS[fn.__name__] = (outputs, fn)
        return fn
    return deco


# ================================================================ 共通部品
def out_dir():
    if ARGS.preview:
        d = PREVIEW / "lowres"
        d.mkdir(parents=True, exist_ok=True)
        return d
    return TEX


def cached(key, fn):
    """時間の掛かる中間結果。--cache のときだけ PREVIEW/cache に保存して使い回す"""
    if not ARGS.cache:
        return fn()
    p = PREVIEW / "cache" / f"{key}.npz"
    if p.exists():
        with np.load(p) as z:
            return tuple(z[k] for k in z.files)
    r = fn()
    p.parent.mkdir(parents=True, exist_ok=True)
    np.savez(p, *r)
    return r


def sat(x):
    return np.clip(x, 0.0, 1.0)


def sstep(x, lo, hi):
    t = sat((x - lo) / (hi - lo))
    return t * t * (3 - 2 * t)


def lerp(a, b, t):
    return a + (b - a) * t


def to_srgb(x):
    x = np.maximum(x, 0)
    return np.where(x <= 0.0031308, x * 12.92, 1.055 * np.power(np.maximum(x, 1e-9), 1 / 2.4) - 0.055)


def to_lin(x):
    return np.where(x <= 0.04045, x / 12.92, np.power((np.maximum(x, 0) + 0.055) / 1.055, 2.4))


def rgb(*c):
    """sRGB 0-255 → リニア"""
    return to_lin(np.array(c, F32) / 255.0).astype(F32)


def col3(c):
    return np.asarray(c, F32).reshape(1, 1, -1)


def mix3(a, b, m):
    """色の線形補間。m は 2D マスク"""
    return a + (b - a) * m[..., None]


def quant(x, seed=7, dither=True):
    """8bit 化。なだらかな階調の縞を消すため三角分布ディザを掛ける (0 と 1 は動かさない)"""
    x = np.asarray(x, np.float64) * 255.0
    if dither:
        r = np.random.default_rng(seed)
        n = r.random(x.shape) - r.random(x.shape)
        x = np.where((x > 0.0) & (x < 255.0), x + n * 0.5, x)
    return np.clip(np.rint(x), 0, 255).astype(np.uint8)


def bleed(rgb_, a, thr=0.02, soften=1.5):
    """透明部の RGB を最寄りの不透明色で埋める (ミップでの黒縁防止)"""
    solid = a > thr
    if solid.all() or not solid.any():
        return rgb_
    idx = ndi.distance_transform_edt(~solid, return_distances=False, return_indices=True)
    f = rgb_[idx[0], idx[1]]
    if soften > 0:
        g = np.stack([ndi.gaussian_filter(f[..., i], soften) for i in range(f.shape[2])], -1)
        f = np.where(solid[..., None], rgb_, g)
    return f


def save_png(name, rgb_, a=None, srgb=True, dither=True, seed=7):
    """rgb_ はリニア。srgb=False ならデータとしてそのまま書く"""
    v = to_srgb(rgb_) if srgb else rgb_
    q = quant(v, seed, dither)
    if a is not None:
        q = np.dstack([q, quant(a, seed + 1, dither)])
    p = out_dir() / f"{name}.png"
    Image.fromarray(q).save(p, optimize=True)
    return p


def save_jpg(name, v, srgb=True, dither=True, seed=7):
    q = quant(to_srgb(v) if srgb else v, seed, dither)
    p = out_dir() / f"{name}.jpg"
    Image.fromarray(q).save(p, quality=95, subsampling=0, optimize=True)
    return p


def shrink(a, k):
    """k×k 平均で縮小 (スーパーサンプリングの畳み込み)"""
    if k == 1:
        return a
    h, w = a.shape[:2]
    return a.reshape(h // k, k, w // k, k, *a.shape[2:]).mean((1, 3))


def gauss(a, s, wrap=False):
    if np.max(s) <= 0:
        return a
    return ndi.gaussian_filter(a, s, mode="wrap" if wrap else "nearest")


def normal_dx(h, scale, wrap=False):
    """高さ(px 単位換算で scale 倍) → DirectX 法線 0..1。h は明るい=高い"""
    m = "wrap" if wrap else "nearest"
    gx = ndi.correlate1d(h, [-0.5, 0, 0.5], axis=1, mode=m) * scale
    gy = ndi.correlate1d(h, [-0.5, 0, 0.5], axis=0, mode=m) * scale      # 行は下向き
    n = np.dstack([-gx, -gy, np.ones_like(h)])                            # 下向き +G = DirectX
    n /= np.linalg.norm(n, axis=2, keepdims=True)
    return (n * 0.5 + 0.5).astype(F32)


def shrink_normal(n, k):
    v = shrink(n * 2 - 1, k)
    v /= np.maximum(np.linalg.norm(v, axis=2, keepdims=True), 1e-6)
    return v * 0.5 + 0.5


def cavity(h, sigmas=(2, 5, 12), gain=1.0, wrap=False):
    """高さから簡易 AO (1=開放)。くぼみだけ暗くする"""
    o = np.zeros_like(h)
    for s in sigmas:
        o += np.maximum(gauss(h, s, wrap) - h, 0) / s
    return np.exp(-o * gain)


# ---------------------------------------------------------------- 周期ノイズ
def perlin(shape, freq, seed=0, octaves=1, gain=0.5, ridged=False, billow=False):
    """周期境界のパーリン fBm。freq = 格子数 (縦, 横)。概ね -1..1"""
    h, w = shape
    fy, fx = (freq, freq) if np.isscalar(freq) else freq
    r = np.random.default_rng(seed)
    out = np.zeros(shape, F32)
    amp, tot = 1.0, 0.0
    for _ in range(octaves):
        ang = (r.random((fy, fx)) * TAU).astype(F32)
        gx, gy = np.cos(ang), np.sin(ang)
        y, x = (np.arange(h) + 0.5) * fy / h, (np.arange(w) + 0.5) * fx / w
        iy, ix = np.floor(y).astype(int), np.floor(x).astype(int)
        ty, tx = (y - iy).astype(F32)[:, None], (x - ix).astype(F32)[None, :]

        def g(a, b):
            q = np.ix_((iy + a) % fy, (ix + b) % fx)
            return gx[q] * (tx - b) + gy[q] * (ty - a)

        u = tx * tx * tx * (tx * (tx * 6 - 15) + 10)
        v = ty * ty * ty * (ty * (ty * 6 - 15) + 10)
        n = lerp(lerp(g(0, 0), g(0, 1), u), lerp(g(1, 0), g(1, 1), u), v) * 1.5
        if ridged:
            n = 1 - 2 * np.abs(n)
        elif billow:
            n = 2 * np.abs(n) - 1
        out += n * amp
        tot += amp
        amp *= gain
        fy, fx = min(fy * 2, h), min(fx * 2, w)
    return out / tot


def spectral(shape, lo, hi, beta=1.0, seed=0, stretch=1.0):
    """帯域制限した 1/f^beta ノイズ (周期・平均0・標準偏差1)。lo/hi は 1 枚あたりの周期数。
    stretch>1 で縦方向に伸ばす"""
    h, w = shape
    r = np.random.default_rng(seed)
    f = sfft.rfft2(r.standard_normal(shape).astype(F32), workers=THREADS)
    ky = np.fft.fftfreq(h)[:, None] * h * stretch
    kx = np.fft.rfftfreq(w)[None, :] * w
    k = np.sqrt(kx * kx + ky * ky)
    amp = np.where((k >= lo) & (k <= hi), np.maximum(k, 1e-3) ** (-beta), 0).astype(F32)
    n = sfft.irfft2(f * amp, s=shape, workers=THREADS)
    return ((n - n.mean()) / n.std()).astype(F32)


def worley(shape, count, seed=0, k=2, aniso=(1.0, 1.0), warp=None, jitter=None):
    """周期境界のセルノイズ。(F1, F2, 最寄り番号) を返す。距離は平均セル間隔で正規化"""
    h, w = shape
    r = np.random.default_rng(seed)
    asp = w / h
    box = np.array([asp * aniso[1], 1.0 * aniso[0]])
    if jitter is None:
        pts = r.random((count, 2)) * box
    else:
        pts = jitter * box
    y, x = np.mgrid[0:h, 0:w]
    q = np.stack([(x + 0.5) / w, (y + 0.5) / h], -1).reshape(-1, 2)
    if warp is not None:
        q = q + np.stack([warp[0].ravel(), warp[1].ravel()], -1)
    q = np.mod(q, 1.0) * box
    q = np.minimum(q, np.nextafter(box, 0))
    d, i = cKDTree(np.mod(pts, box), boxsize=box).query(q, k=k, workers=THREADS)
    s = math.sqrt(box[0] * box[1] / len(pts))
    if k == 1:
        return (d.reshape(shape) / s).astype(F32), i.reshape(shape)
    return (d[:, 0].reshape(shape) / s).astype(F32), (d[:, 1].reshape(shape) / s).astype(F32), i[:, 0].reshape(shape)


def equalize(x, lo=0.0, hi=1.0):
    """順位で一様分布へ直す"""
    r = np.empty(x.size, F32)
    r[np.argsort(x, axis=None, kind="stable")] = np.linspace(lo, hi, x.size, dtype=F32)
    return r.reshape(x.shape)


def sample(img, x, y, mode="nearest", order=1):
    """img を (x 列, y 行) の画素座標で読む"""
    c = np.stack([np.asarray(y, F32), np.asarray(x, F32)])
    if img.ndim == 2:
        return ndi.map_coordinates(img, c, order=order, mode=mode, prefilter=order > 1)
    return np.stack([ndi.map_coordinates(img[..., i], c, order=order, mode=mode, prefilter=order > 1)
                     for i in range(img.shape[2])], -1)


def warp(img, dx, dy, mode="grid-wrap", order=1):
    h, w = img.shape[:2]
    y, x = np.mgrid[0:h, 0:w].astype(F32)
    return sample(img, x + dx, y + dy, mode, order)


def grid(n, m=None, span=1.0):
    """中心原点の座標 (x 右, y 上)。短辺が ±span"""
    m = m or n
    s = min(n, m)
    x = ((np.arange(m) + 0.5) - m / 2) / (s / 2) * span
    y = -((np.arange(n) + 0.5) - n / 2) / (s / 2) * span
    return np.meshgrid(x.astype(F32), y.astype(F32))


def noise3(n, cells, seed=0, octaves=1, gain=0.5, kind="perlin"):
    """周期境界の 3D ノイズ体積 (n^3)。kind="worley" は 1-F1 (丸い瘤) の fBm"""
    out = np.zeros((n, n, n), F32)
    amp, tot = 1.0, 0.0
    c = cells
    for o in range(octaves):
        r = np.random.default_rng(seed * 131 + o)
        if kind == "worley":
            j = np.stack(np.meshgrid(*[np.arange(c)] * 3, indexing="ij"), -1).reshape(-1, 3)
            pts = np.mod((j + r.random(j.shape)) / c, 1.0)
            g = (np.arange(n) + 0.5) / n
            tree = cKDTree(pts, boxsize=1.0)
            q = np.stack(np.meshgrid(g, g, g, indexing="ij"), -1).reshape(-1, 3)
            d = tree.query(q, k=1, workers=THREADS)[0].reshape(n, n, n) * c
            v = 1.0 - np.minimum(d, 1.2) / 0.62          # おおよそ -1..1
        else:
            gv = r.standard_normal((c, c, c, 3)).astype(F32)
            gv /= np.linalg.norm(gv, axis=-1, keepdims=True)
            t = (np.arange(n) + 0.5) * c / n
            i = np.floor(t).astype(int)
            f = (t - i).astype(F32)
            u = f * f * f * (f * (f * 6 - 15) + 10)
            v = np.zeros((n, n, n), F32)
            for a in (0, 1):
                for b in (0, 1):
                    for e in (0, 1):
                        gg = gv[np.ix_((i + a) % c, (i + b) % c, (i + e) % c)]
                        dt = (gg[..., 0] * (f - a)[:, None, None] + gg[..., 1] * (f - b)[None, :, None]
                              + gg[..., 2] * (f - e)[None, None, :])
                        w = ((u if a else 1 - u)[:, None, None] * (u if b else 1 - u)[None, :, None]
                             * (u if e else 1 - u)[None, None, :])
                        v += dt * w
            v *= 1.55
        out += (v * amp).astype(F32)
        tot += amp
        amp *= gain
        c = min(c * 2, n // 2)
    return out / tot


# ---------------------------------------------------------------- HDR (Radiance RGBE, RLE)
def save_hdr(path, img):
    """リニア RGB (float) を .hdr へ。UE は拡張子 .hdr を経緯度キューブマップとして読む"""
    img = np.maximum(np.asarray(img, np.float64), 0)
    h, w = img.shape[:2]
    m = img.max(2)
    e = np.where(m > 1e-32, np.ceil(np.log2(np.maximum(m, 1e-32))), -128).astype(int)
    f = np.ldexp(1.0, -e) * 256.0
    q = np.minimum(np.floor(img * f[..., None]), 255).astype(np.uint8)
    over = (img * f[..., None]).max(2) >= 256
    if over.any():
        e = e + over
        q = np.minimum(np.floor(img * (np.ldexp(1.0, -e) * 256.0)[..., None]), 255).astype(np.uint8)
    E = np.where(m > 1e-32, e + 128, 0).astype(np.uint8)
    q[m <= 1e-32] = 0
    px = np.dstack([q, E])
    out = bytearray(b"#?RADIANCE\n# TIDEWALL gen_fx.py\nFORMAT=32-bit_rle_rgbe\n\n" + f"-Y {h} +X {w}\n".encode())
    for y in range(h):
        out += bytes((2, 2, w >> 8, w & 255))
        for c in range(4):
            row = px[y, :, c]
            # 連長: 同値が 4 つ以上続く所だけ run、他は 128 個以下の literal
            cut_ = np.flatnonzero(np.diff(row)) + 1
            st = np.concatenate(([0], cut_))
            en = np.concatenate((cut_, [w]))
            lit = 0
            data = row.tobytes()

            def flush(a, b):
                while a < b:
                    n = min(128, b - a)
                    out.append(n)
                    out.extend(data[a:a + n])
                    a += n

            for a, b in zip(st.tolist(), en.tolist()):
                if b - a >= 4:
                    flush(lit, a)
                    k = a
                    while k < b:
                        n = min(127, b - k)
                        out.append(128 + n)
                        out.append(data[a])
                        k += n
                    lit = b
            flush(lit, w)
    Path(path).write_bytes(bytes(out))
    return path


# ================================================================ 3D 流体 (煙・砲炎・土埃)
class Fluid3:
    """周期立方体の非圧縮流体。MacCormack 移流 + FFT 圧力投影 + 渦強調。
    軸は (x 右, y 奥, z 上)、長さは領域 1.0"""

    def __init__(self, n, seed=0):
        self.n = n
        self.u = np.zeros((n, n, n, 3), F32)
        k = np.fft.fftfreq(n, 1.0 / n).astype(F32) * TAU
        kr = np.fft.rfftfreq(n, 1.0 / n).astype(F32) * TAU
        kn = np.where(np.abs(k) >= math.pi * n - 1, 0, k).astype(F32)       # ナイキストの微分は 0
        krn = np.where(np.abs(kr) >= math.pi * n - 1, 0, kr).astype(F32)
        self.k = (kn[:, None, None], kn[None, :, None], krn[None, None, :])
        k2 = k[:, None, None] ** 2 + k[None, :, None] ** 2 + kr[None, None, :] ** 2
        k2[0, 0, 0] = 1
        self.ik2 = (1.0 / k2).astype(F32)
        self.q = {}                                                       # 運ばれるスカラー量
        g = np.arange(n, dtype=F32)
        self.g = np.meshgrid(g, g, g, indexing="ij")

    def project(self, div=None, visc=0.0):
        """圧力投影。visc は格子最小波長が 1 回で受ける減衰 (高周波ほど強い)"""
        w = THREADS
        U = [sfft.rfftn(self.u[..., i], workers=w) for i in range(3)]
        D = 1j * (self.k[0] * U[0] + self.k[1] * U[1] + self.k[2] * U[2])
        if div is not None:
            D = D - sfft.rfftn(div, workers=w)
        P = -D * self.ik2
        P[0, 0, 0] = 0
        damp = np.exp(-visc * (1.0 / self.ik2 / (math.pi * self.n) ** 2) ** 2).astype(F32) if visc > 0 else 1.0
        for i in range(3):
            self.u[..., i] = sfft.irfftn((U[i] - 1j * self.k[i] * P) * damp, s=(self.n,) * 3, workers=w)

    def curl(self, u=None):
        u = self.u if u is None else u
        h = self.n / 2.0

        def d(f, ax):
            return (np.roll(f, -1, ax) - np.roll(f, 1, ax)) * h
        return np.stack([d(u[..., 2], 1) - d(u[..., 1], 2), d(u[..., 0], 2) - d(u[..., 2], 0),
                         d(u[..., 1], 0) - d(u[..., 0], 1)], -1)

    def confine(self, eps, dt):
        """渦強調: 数値拡散で失う小さな渦を補う"""
        w = self.curl()
        m = np.sqrt((w * w).sum(-1))
        h = self.n / 2.0
        g = np.stack([(np.roll(m, -1, a) - np.roll(m, 1, a)) * h for a in range(3)], -1)
        g /= np.sqrt((g * g).sum(-1, keepdims=True)) + 1e-4
        self.u += eps / self.n * dt * np.stack([g[..., 1] * w[..., 2] - g[..., 2] * w[..., 1],
                                                g[..., 2] * w[..., 0] - g[..., 0] * w[..., 2],
                                                g[..., 0] * w[..., 1] - g[..., 1] * w[..., 0]], -1)

    def _tri(self, F, c, lim=False):
        """三重線形補間。F は (N, 成分)、c は 3×M の格子座標。lim で周囲 8 点の最小最大も返す"""
        n = self.n
        i = np.floor(c)
        w = c - i
        i = i.astype(np.int32)
        a, b = i % n, (i + 1) % n
        X = (a[0] * (n * n), b[0] * (n * n))
        Y = (a[1] * n, b[1] * n)
        Z = (a[2], b[2])
        wx, wy, wz = w[0][:, None], w[1][:, None], w[2][:, None]
        v = [np.take(F, X[p] + Y[q] + Z[r], axis=0) for p in (0, 1) for q in (0, 1) for r in (0, 1)]
        o = (((v[0] * (1 - wz) + v[1] * wz) * (1 - wy) + (v[2] * (1 - wz) + v[3] * wz) * wy) * (1 - wx)
             + ((v[4] * (1 - wz) + v[5] * wz) * (1 - wy) + (v[6] * (1 - wz) + v[7] * wz) * wy) * wx)
        if not lim:
            return o
        lo, hi = v[0].copy(), v[0].copy()
        for t in v[1:]:
            np.minimum(lo, t, out=lo)
            np.maximum(hi, t, out=hi)
        return o, lo, hi

    def advect(self, dt, shift=(0, 0, 0)):
        """速度とスカラーをまとめて運ぶ。shift は領域ごと動かす量 (重心の追従)"""
        n, N = self.n, self.n ** 3
        names = list(self.q)
        F = np.concatenate([self.u] + [self.q[k][..., None] for k in names], -1).reshape(N, -1)
        U = self.u.reshape(N, 3)
        G = [g.reshape(N) for g in self.g]
        s = [dt * n * v for v in shift]
        out1, lo, hi = np.empty_like(F), np.empty_like(F), np.empty_like(F)
        ch = 1 << 17

        def back(st):
            e = min(st + ch, N)
            # 中点法で出発点を求める
            p = np.stack([G[a][st:e] - 0.5 * dt * n * U[st:e, a] for a in range(3)])
            um = self._tri(U, p)
            p = np.stack([G[a][st:e] - dt * n * um[:, a] - s[a] for a in range(3)])
            out1[st:e], lo[st:e], hi[st:e] = self._tri(F, p, True)

        list(POOL.map(back, range(0, N, ch)))
        res = np.empty_like(F)

        def forth(st):
            # 逆向きに運び戻した往復誤差の半分を足し、局所の最小最大で抑える (MacCormack)
            e = min(st + ch, N)
            p = np.stack([G[a][st:e] + 0.5 * dt * n * U[st:e, a] for a in range(3)])
            um = self._tri(U, p)
            p = np.stack([G[a][st:e] + dt * n * um[:, a] + s[a] for a in range(3)])
            r = out1[st:e] + 0.5 * (F[st:e] - self._tri(out1, p))
            res[st:e] = np.clip(r, lo[st:e], hi[st:e])

        list(POOL.map(forth, range(0, N, ch)))
        o = res.reshape(n, n, n, -1)
        self.u = o[..., :3].copy()
        for i, k in enumerate(names):
            self.q[k] = o[..., 3 + i].copy()


def curl_noise3(n, cells, seed, octaves=2, gain=0.5):
    """発散 0 の乱流初速 (rms = 1)"""
    f = Fluid3.__new__(Fluid3)
    f.n = n
    a = np.stack([noise3(n, cells, seed * 7 + i, octaves, gain) for i in range(3)], -1)
    v = f.curl(a)
    return v / np.sqrt((v * v).sum(-1).mean())


def sheared_depth(rho, d):
    """体積 rho (x,y,z) の各点から方向 d へ向かう光学的深さ。主軸に沿って剪断→累積→戻す"""
    d = np.asarray(d, float)
    d = d / np.linalg.norm(d)
    ax = int(np.argmax(np.abs(d)))
    n = rho.shape[0]
    v = np.moveaxis(rho, ax, 0)
    others = [i for i in range(3) if i != ax]
    s = [d[o] / abs(d[ax]) for o in others]
    if d[ax] < 0:
        v = v[::-1]
    step = 1.0 / (n * abs(d[ax]))
    F = sfft.rfft2(v, axes=(1, 2), workers=THREADS)
    ka = np.fft.fftfreq(n)[None, :, None] * TAU
    kb = np.fft.rfftfreq(n)[None, None, :] * TAU
    i = np.arange(n)[:, None, None]
    ph = np.exp(1j * (ka * s[0] + kb * s[1]) * i).astype(np.complex64)
    w = sfft.irfft2(F * ph, s=(n, n), axes=(1, 2), workers=THREADS)       # w[i, a, b] = v[i, a + s i, b + ...]
    c = np.cumsum(w[::-1], axis=0)[::-1] - 0.5 * w
    c = sfft.irfft2(sfft.rfft2(c, axes=(1, 2), workers=THREADS) * np.conj(ph), s=(n, n), axes=(1, 2), workers=THREADS)
    if d[ax] < 0:
        c = c[::-1]
    return np.maximum(np.moveaxis(c, 0, ax), 0).astype(F32) * step


def puff_light(rho, k, half=True):
    """体積の各点に届く光 (上の空 + 左上手前からの主光)。多重散乱を減衰を弱めた和で近似"""
    def sc(tau, w=((0.62, 0.9), (0.27, 0.28), (0.11, 0.07))):
        return sum(a * np.exp(-tau * b) for a, b in w)
    n = rho.shape[0]
    key = sc(sheared_depth(rho, (-0.52, -0.40, 0.75)) * k)
    r2 = rho.reshape(n // 2, 2, n // 2, 2, n // 2, 2).mean((1, 3, 5)) if half else rho
    amb = 0
    dirs = [((0, 0, 1), 1.0), ((0.8, -0.3, 0.5), 0.55), ((-0.8, -0.3, 0.5), 0.55), ((0.1, -0.9, 0.45), 0.75),
            ((0.0, 0.8, 0.6), 0.30), ((0.3, -0.5, -0.8), 0.18)]
    for d, w in dirs:
        amb = amb + w * sc(sheared_depth(r2, d) * k)
    amb = amb / sum(w for _, w in dirs)
    if half:
        amb = ndi.zoom(amb, 2, order=1, mode="grid-wrap", grid_mode=True)
    return 0.62 * key + 0.38 * amb


def puff_image(rho, k, kl=None):
    """正面 (-Y 側) から見た (明るさ×A, A)。行は上から下。kl は陰影用の濃さ"""
    n = rho.shape[0]
    L = puff_light(rho, kl or k)
    s = rho * (k / n)
    t = np.exp(-(np.cumsum(s, axis=1) - 0.5 * s))
    w = t * (1 - np.exp(-s))
    a = w.sum(1)
    c = (w * L).sum(1)
    return c.T[::-1], a.T[::-1]


def smoke_frames(n, frames=64, sub=2, seed=3):
    """1 つの煙塊が膨らみ、巻き、薄れるまで。(明るさ×A, A) を 1 コマずつ返す"""
    f = Fluid3(n)
    g = [(a + 0.5) / n - 0.5 for a in f.g]
    r = np.sqrt(g[0] ** 2 + g[1] ** 2 + g[2] ** 2)
    nz = noise3(n, 5, seed, 4, 0.55)
    ball = sstep(0.088 + 0.070 * nz - r, -0.008, 0.012)
    f.q["d"] = ball.astype(F32)
    f.q["t"] = ball.astype(F32)
    turb = curl_noise3(n, 6, seed, 3, 0.55)
    big = curl_noise3(n, 3, seed + 5, 3, 0.5)
    big2 = curl_noise3(n, 4, seed + 6, 3, 0.5)
    env = np.exp(-(r / 0.15) ** 2)[..., None]
    f.u = (turb * 0.85 * env).astype(F32)
    dt = 1.0 / 30 / sub
    t = 0.0
    for fr in range(frames):
        with heavy("smoke"):
            yield puff_image(f.q["d"], 46.0, 64.0 * (1 + 0.8 * t))
            for _ in range(sub):
                s = 23.0 * math.exp(-t / 0.125) + 1.6 * math.exp(-t / 1.3)
                T = f.q["t"]
                D = f.q["d"]
                f.u[..., 2] += dt * (0.35 + 1.0 * math.exp(-t / 0.35)) * T
                f.u += (dt * 1.7 * math.exp(-t / 1.0)) * (math.cos(2.2 * t) * big + math.sin(2.2 * t) * big2) * np.minimum(D * 2.5, 1)[..., None]
                f.confine(0.55 * math.exp(-t / 0.8), dt)
                f.project(s * np.minimum(D * 1.5, 1), visc=1.2)
                m = D + 1e-6
                cen = [float((f.u[..., i] * m).sum() / m.sum()) for i in range(3)]
                off = [float((g[i] * m).sum() / m.sum()) for i in range(3)]
                f.advect(dt, [-(cen[i] + 1.5 * off[i]) for i in range(3)])
                f.u *= math.exp(-0.9 * dt)
                f.q["t"] *= math.exp(-1.3 * dt - 0.20 * s * dt)
                f.q["d"] *= math.exp(-(0.10 + 0.70 * t) * dt - 0.30 * s * dt)
                D = f.q["d"]
                for ax in range(3):                                      # 格子由来の筋を消す弱い拡散
                    D = D + 0.022 * (np.roll(D, 1, ax) + np.roll(D, -1, ax) - 2 * D)
                f.q["d"] = np.maximum(D - 0.012 * dt * (1 + 2 * t), 0)
                t += dt


# ================================================================ デカール
def polar(noise, X, Y, turns=1.0, radial=0.35, mode="grid-wrap"):
    """周期ノイズを極座標で読む。列=角度 (継ぎ目なし)、行=半径の対数。放射状の筋になる"""
    h, w = noise.shape
    r = np.sqrt(X * X + Y * Y) + 1e-4
    th = np.arctan2(Y, X) / TAU + 0.5
    return sample(noise, th * w * turns, np.log(r) * h * radial, mode)


def strokes(n, lines, blur=0.0):
    """折れ線群を描いた 0..1 マスク。lines = [([(x,y),...], [幅...], 濃さ)]、座標は ±1、幅も同単位"""
    k = 2
    im = Image.new("L", (n * k, n * k), 0)
    d = ImageDraw.Draw(im)
    s = n * k / 2
    for pts, wd, val in lines:
        for i in range(len(pts) - 1):
            (x0, y0), (x1, y1) = pts[i], pts[i + 1]
            w = max(1, int(round((wd[i] + wd[i + 1]) / 2 * s)))
            c = int(255 * val)
            p0, p1 = ((x0 + 1) * s, (1 - y0) * s), ((x1 + 1) * s, (1 - y1) * s)
            d.line([p0, p1], fill=c, width=w)
            if w > 3:
                d.ellipse([p1[0] - w / 2, p1[1] - w / 2, p1[0] + w / 2, p1[1] + w / 2], fill=c)
    m = np.asarray(im.resize((n, n), Image.BOX), F32) / 255
    return gauss(m, blur)


def crack_line(r, start, ang, length, w0, step=0.02, wob=0.35, branch=0.0):
    """折れながら細っていくひび。(折れ線, 幅, 濃さ) の一覧"""
    out = []
    x, y = start
    a = ang
    m = max(3, int(length / step))
    pts, wd = [(x, y)], [w0]
    for i in range(m):
        a += r.normal(0, wob) * (0.5 if r.random() < 0.7 else 1.6)
        a += (ang - a) * 0.35
        x += math.cos(a) * step
        y += math.sin(a) * step
        pts.append((x, y))
        wd.append(w0 * (1 - (i + 1) / m) ** 0.8)
        if branch and r.random() < branch and i > 2:
            out += crack_line(r, (x, y), a + r.choice([-1, 1]) * r.uniform(0.5, 1.1), length * (1 - i / m) * 0.55,
                              wd[-1] * 0.7, step, wob, 0)
    out.append((pts, wd, 1.0))
    return out


def decal_out(name, bc, a, h, nscale, k, hole=None, fade=0.25):
    """k 倍で作った絵を縮小して BC(アルファ) と N を書く。hole は法線を平らにする暗い孔"""
    a = sat(a).astype(F32)
    # 端の 3px は必ず透明にする
    n, m = a.shape
    ey = np.minimum(np.arange(n), np.arange(n)[::-1])[:, None] / k
    ex = np.minimum(np.arange(m), np.arange(m)[::-1])[None, :] / k
    a = a * sstep(np.minimum(ey, ex), 2.0, 8.0)
    pm = shrink(bc * a[..., None], k)
    a2 = shrink(a, k)
    c = pm / np.maximum(a2, 1e-4)[..., None]
    c = bleed(np.where((a2 > 0.004)[..., None], c, 0), a2, 0.02, 2.0)
    nm = normal_dx(h, nscale)
    nm = shrink_normal(nm, k)
    f = sstep(a2, 0.0, fade)                                              # 透明部と孔の底は平らへ戻す
    if hole is not None:
        f = f * (1 - 0.92 * shrink(hole, k))
    f = f[..., None]
    v = (nm * 2 - 1) * f + np.array([0, 0, 1], F32) * (1 - f)
    v /= np.linalg.norm(v, axis=2, keepdims=True)
    r = [save_png(f"{name}_BC", c, a2), save_jpg(f"{name}_N", v * 0.5 + 0.5, srgb=False, dither=False)]
    return r


def _dres():
    return (1024, 2) if ARGS.preview else (2048, 4)


def facet_pit(x, y, c, rad, dep, r, m=9, p=1.5):
    """不揃いな平面で囲まれたくぼみ。縁で 0、中心で -dep。割れ石の角ばった輪郭になる"""
    u, v = x - c[0], y - c[1]
    q = np.full(x.shape, -1.0, F32)
    idx = np.zeros(x.shape, np.int8)
    a0 = r.uniform(0, TAU)
    for i in range(m):
        a = a0 + (i + r.uniform(-0.38, 0.38)) / m * TAU
        s = (u * math.cos(a) + v * math.sin(a)) / (rad * r.uniform(0.70, 1.18))
        idx = np.where(s > q, i, idx).astype(np.int8)
        q = np.maximum(q, s)
    return -dep * (1 - np.maximum(q, 0) ** p) - dep * np.maximum(-q, 0), q, idx


@job("T_Decal_BulletStone_BC", "T_Decal_BulletStone_N")
def bullet_stone():
    """石・漆喰の弾痕: 角ばって欠けた皿、段差のある割れ肌、奥の弾孔、放射ひび、吹いた粉"""
    n, k = _dres()
    r = np.random.default_rng(12)
    X, Y = grid(n)
    # 滑らかな歪み + 小片単位の段差状の歪みで、縁をギザギザに割る
    x = X + perlin((n, n), 4, 1, 5, 0.5) * 0.070
    y = Y + perlin((n, n), 4, 2, 5, 0.5) * 0.070
    xs, ys = x, y
    for cnt, amp, sd in ((700, 0.020, 3), (4200, 0.0085, 4)):
        _, idn = worley((n, n), cnt, sd, k=1)
        o = np.random.default_rng(sd).normal(0, amp, (cnt, 2)).astype(F32)
        x, y = x + o[idn, 0], y + o[idn, 1]
    h = np.zeros((n, n), F32)
    face = np.zeros((n, n), F32)
    for c, rad, dep, m in (((0.0, 0.0), 0.36, 0.165, 10), ((0.17, 0.12), 0.29, 0.092, 8), ((-0.19, 0.06), 0.27, 0.084, 7),
                           ((0.05, -0.20), 0.28, 0.090, 8), ((-0.13, 0.24), 0.18, 0.045, 6), ((0.26, -0.16), 0.19, 0.045, 6),
                           ((-0.25, -0.17), 0.16, 0.032, 6), ((0.40, 0.10), 0.12, 0.020, 5)):
        z, q, idx = facet_pit(x, y, c, rad, dep, r, m)
        tone = r.normal(0, 1, m).astype(F32)[idx]
        face = np.where(z < h, tone, face)
        h = np.minimum(h, z)
    for _ in range(34):                                                   # 縁の小欠け
        a, d = r.uniform(0, TAU), abs(r.normal(0.46, 0.11))
        rad = r.uniform(0.010, 0.040)
        z, q, idx = facet_pit(x, y, (d * math.cos(a), d * math.sin(a)), rad, rad * 0.30, r, 5)
        h = np.minimum(h, z)
    h = np.minimum(h, 0)
    cr = sstep(-h, 0.0, 0.005)
    # 割れ肌の段差 (貝殻状断口)
    lv = -h / 0.020 + 0.9 * perlin((n, n), 6, 5, 4, 0.55)
    h = h - 0.0075 * (sstep(lv - np.floor(lv), 0.72, 1.0) - (lv - np.floor(lv))) * cr
    grain = spectral((n, n), 60, n / 4, 0.35, 5)
    mid = perlin((n, n), 26, 7, 4, 0.6)
    f1, _, idn = worley((n, n), 11000, 6)
    speck = np.random.default_rng(8).random(11000).astype(F32)[idn]
    h = h + cr * (0.0011 * grain + 0.0050 * mid)
    rr = np.sqrt(xs * xs + ys * ys) * 0.6 + 0.4 * np.sqrt(x * x + y * y)
    pit = sstep(0.098 + 0.03 * perlin((n, n), 14, 9, 3) - rr, -0.014, 0.030)
    h = h - pit * 0.24
    cl = []
    for a in (0.35, 1.45, 2.6, 3.65, 4.6, 5.5):
        a += r.uniform(-0.3, 0.3)
        d = r.uniform(0.30, 0.38)
        cl += crack_line(r, (d * math.cos(a), d * math.sin(a)), a, r.uniform(0.28, 0.52), r.uniform(0.007, 0.012),
                         step=0.016, wob=0.5, branch=0.06)
    ck = strokes(n, cl, 0.6 * k / 4)
    h = h - ck * 0.030
    hs = gauss(h, 0.5 * k)
    ao = cavity(gauss(h, 1.0 * k) * n / 2, (3 * k, 9 * k, 24 * k), 0.75)
    fresh = col3(rgb(184, 174, 156)) * (1 + 0.075 * face + 0.07 * grain + 0.16 * mid)[..., None]
    fresh = mix3(fresh, col3(rgb(112, 103, 92)), 0.60 * sstep(speck, 0.88, 0.93) * sstep(f1, 0.55, 0.30))
    fresh = mix3(fresh, col3(rgb(226, 220, 208)), 0.60 * sstep(speck, 0.10, 0.05) * sstep(f1, 0.55, 0.30))
    fresh = fresh * (1 - 0.55 * sstep(-hs, 0.03, 0.17))[..., None]
    lead = sstep(0.24 + 0.10 * mid - rr, 0.0, 0.13) * (1 - pit)
    c = mix3(fresh, col3(rgb(88, 86, 86)), 0.62 * lead)
    c = mix3(c, col3(rgb(24, 21, 19)), pit * sstep(-hs, 0.14, 0.34))
    c = c * (0.12 + 0.88 * ao)[..., None]
    pn = polar(spectral((512, 1024), 6, 200, 0.8, 14), X, Y, 1, 0.10)
    halo = np.exp(-np.maximum(np.sqrt(X * X + Y * Y) - 0.32, 0) / 0.14) * sat(0.52 + 0.24 * pn) * sat(0.72 + 0.30 * grain)
    out = 1 - cr
    c = mix3(c, col3(rgb(208, 201, 186)), out * (1 - ck))
    c = mix3(c, col3(rgb(40, 36, 32)), ck)
    a = np.maximum(np.maximum(cr, ck * 0.92), halo * 0.62)
    return decal_out("T_Decal_BulletStone", c, a, hs * n / 2, 1.0, k, pit * sstep(-hs, 0.12, 0.30))


@job("T_Decal_BulletWood_BC", "T_Decal_BulletWood_N")
def bullet_wood():
    """木の弾痕 (木目は U 方向): 毛羽立った裂け目に、1 本ずつ起こしたささくれを重ねる"""
    n, k = _dres()
    r = np.random.default_rng(22)
    X, Y = grid(n, span=0.66)
    wv = perlin((n, n), (6, 2), 3, 3) * 0.018
    yy = Y + wv
    ax = np.sqrt(X * X + 0.02 ** 2)
    streak = ndi.gaussian_filter1d(spectral((n, n), 40, n / 4, 0.3, 5), 30 * k / 4, axis=1)
    streak /= streak.std()
    # 裂け目の下地: 細い繊維ごとに長さが違う
    cnt = 260
    f = (yy + 1) / 2 * cnt
    i = np.clip(np.floor(f).astype(int), 0, cnt - 1)
    fr = f - np.floor(f)
    ctr = (np.arange(cnt) + 0.5) / cnt * 2 - 1
    body = np.maximum(0, 1 - np.abs(ctr / 0.150) ** 2.2)
    lump = np.interp(np.arange(cnt), np.arange(0, cnt + 5, 5), r.uniform(0.45, 1.0, cnt // 5 + 1))
    LR = (body * 0.36 * lump * r.uniform(0.80, 1.05, cnt)).astype(F32)[i]
    LL = (body * 0.36 * np.roll(lump, 9) * r.uniform(0.80, 1.05, cnt)).astype(F32)[i]
    L = np.where(X > 0, LR, LL) + 1e-4
    t = ax / L
    torn = sstep(1.0 - t, 0.0, 0.10)
    bowl = np.exp(-(ax / 0.17) ** 1.6) * np.exp(-(yy / 0.13) ** 2)
    prof = np.sqrt(sat(1 - (2 * fr - 1) ** 2))
    h = torn * (-0.022 - 0.075 * bowl + 0.0035 * prof + 0.0018 * streak)
    tone = torn * r.normal(0, 0.5, cnt).astype(F32)[i]
    fib = torn.copy()
    # ささくれ: 孔の縁から左右へ、先細りの木片を重ねる
    zb = h.copy()
    for _ in range(190):
        sgn = r.choice([-1, 1])
        y0 = r.normal(0, 0.075)
        if abs(y0) > 0.17:
            continue
        ln = r.uniform(0.05, 0.34) * (1.05 - abs(y0) / 0.22)
        w0 = r.uniform(0.0035, 0.0135) * (0.6 + ln * 2)
        x0 = 0.085 * math.sqrt(max(0.05, 1 - (y0 / 0.115) ** 2)) * r.uniform(0.85, 1.7)
        th = r.normal(0, 0.05) + 0.25 * y0
        z0, z1 = r.uniform(-0.075, -0.020), r.uniform(-0.012, 0.026)
        dx, dy = X * sgn - x0, yy - y0
        s = (dx * math.cos(th) + dy * math.sin(th)) / ln
        q = -dx * math.sin(th) + dy * math.cos(th)
        q = q + 0.10 * w0 * np.sin(s * r.uniform(8, 20) + r.uniform(0, 6))
        w = w0 * np.sqrt(sat(1 - s)) * (0.55 + 0.45 * sstep(s, 0.0, 0.25))
        ins = (s > 0) & (s < 1) & (np.abs(q) < w)
        if not ins.any():
            continue
        z = z0 + (z1 - z0) * np.maximum(s, 0) ** 0.8 + 0.55 * w0 * np.sqrt(sat(1 - (q / np.maximum(w, 1e-5)) ** 2))
        ok = ins & (z > zb)
        zb[ok] = z[ok]
        tone[ok] = r.normal(0.25, 0.75)
        fib[ok] = 1
    h = zb + fib * 0.0010 * streak
    rr = np.sqrt((X / 1.10) ** 2 + (yy / 0.96) ** 2) + 0.010 * perlin((n, n), (40, 10), 41, 3) + 0.010 * streak * (np.abs(X) > np.abs(yy))
    hole = sstep(0.092 - rr, -0.004, 0.010)
    crush = np.exp(-np.maximum(rr - 0.092, 0) / 0.030)
    h = h - hole * (0.08 + 0.50 * sstep(0.092 - rr, 0, 0.06)) - 0.018 * crush * (1 - hole)
    cl = []
    for y0, x0, ln, w in ((0.012, 0.12, 0.46, 0.011), (-0.020, -0.12, 0.42, 0.011), (0.075, 0.18, 0.24, 0.006),
                          (-0.085, -0.20, 0.28, 0.007), (-0.050, 0.22, 0.26, 0.005), (0.055, -0.20, 0.24, 0.005)):
        s = 1 if x0 > 0 else -1
        m = 48
        w1 = np.cumsum(r.normal(0, 0.0015, m + 1))
        cl.append(([((x0 + s * ln * i / m) / 0.66, (y0 + w1[i]) / 0.66) for i in range(m + 1)],
                   [w / 0.66 * (1 - i / m) ** 0.7 * r.uniform(0.7, 1.2) for i in range(m + 1)], 1.0))
    ck = strokes(n, cl, 0.7 * k / 4)
    h = (h - ck * 0.030) / 0.66
    hs = gauss(h, 0.45 * k)
    ao = cavity(hs * n / 2, (1.5 * k, 5 * k, 12 * k), 0.70)
    lit = sstep(hs, -0.110, 0.012)
    fresh = mix3(col3(rgb(150, 112, 72)) * np.ones((n, n, 1), F32), col3(rgb(214, 184, 140)), lit)
    fresh = fresh * np.maximum(1 + 0.17 * tone + 0.09 * streak, 0.3)[..., None]
    c = mix3(fresh, col3(rgb(60, 46, 36)), 0.72 * crush)
    c = mix3(c, col3(rgb(16, 12, 10)), hole)
    c = c * (0.10 + 0.90 * ao)[..., None]
    c = mix3(c, col3(rgb(30, 21, 15)), ck * (1 - 0.5 * fib))
    grime = 0.40 * np.exp(-np.maximum(np.sqrt((X / 1.9) ** 2 + (Y / 0.95) ** 2) - 0.13, 0) / 0.075) * sat(0.8 + 0.2 * streak)
    c = mix3(c, col3(rgb(48, 36, 27)), (1 - fib) * (1 - ck) * (1 - hole))
    a = np.maximum.reduce([fib, hole, ck * 0.95, grime])
    return decal_out("T_Decal_BulletWood", c, a, hs * n / 2, 1.0, k, sstep(0.080 - rr, 0, 0.02))


@job("T_Decal_BulletMetal_BC", "T_Decal_BulletMetal_N")
def bullet_metal():
    """塗装鋼板の弾痕: すり鉢の凹み、めくれた孔縁、塗膜の割れ、地金の放射擦れ"""
    n, k = _dres()
    r = np.random.default_rng(31)
    X, Y = grid(n)
    R = np.sqrt(X * X + Y * Y)
    ang = polar(spectral((256, 1024), 3, 14, 0.9, 5), X, Y, 1, 0.03)
    fine = polar(spectral((512, 2048), 40, 700, 0.35, 6, 6.0), X, Y, 1, 0.06)
    jag = polar(spectral((256, 1024), 6, 60, 0.8, 7), X, Y, 1, 0.02)
    rr = R * (1 + 0.035 * ang)
    h = -0.085 * np.exp(-(rr / 0.36) ** 2) - 0.035 * np.exp(-(rr / 0.20) ** 2)
    edge_r = 0.122 + 0.010 * jag
    lip = np.exp(-((rr - edge_r - 0.030) / 0.022) ** 2) * (0.040 + 0.012 * jag)
    h = h + lip
    hole = sstep(edge_r - rr, -0.004, 0.006)
    # 孔縁の裂け目
    cl = []
    for i in range(7):
        a = i / 7 * TAU + r.uniform(-0.25, 0.25)
        d = 0.108
        cl += crack_line(r, (d * math.cos(a), d * math.sin(a)), a, r.uniform(0.045, 0.10), r.uniform(0.012, 0.020), 0.012, 0.12)
    tear = strokes(n, cl, 0.8 * k / 4)
    h = h - tear * 0.030 - hole * 0.45
    # 塗膜: 地金の露出は多角形の欠片で縁取られる
    f1, f2, idn = worley((n, n), 900, 9, warp=(perlin((n, n), 12, 3, 3) * 0.008, perlin((n, n), 12, 4, 3) * 0.008))
    rnd = r.random(900).astype(F32)[idn]
    keep = rr + 0.085 * (rnd - 0.5) + 0.03 * ang
    bare = sstep(0.335 - keep, -0.002, 0.004)
    primer = sstep(0.375 - keep + 0.012 * perlin((n, n), 60, 5, 2), -0.002, 0.004) * (1 - bare)
    h = h + 0.0075 * (1 - gauss(bare, 0.6 * k)) - 0.0035 * gauss(primer, 0.6 * k)
    craze = sstep((f2 - f1), 0.040, 0.010) * sstep(0.545 - keep, 0.0, 0.12) * (1 - bare)
    h = h - 0.006 * craze
    scr = sstep(fine, 0.8, 2.2) * sstep(rr, 0.14, 0.18)
    h = h + bare * (0.00055 * fine + 0.00035 * spectral((n, n), 40, n / 5, 0.7, 13))
    hs = gauss(h, 0.5 * k)
    ao = cavity(hs * n / 2, (2 * k, 7 * k, 18 * k), 0.40)
    steel = col3(rgb(158, 160, 162)) * (1 + 0.13 * fine + 0.05 * ang)[..., None]
    lead = np.exp(-np.maximum(rr - 0.13, 0) / 0.050)
    c = mix3(steel, col3(rgb(94, 95, 100)), 0.65 * lead)
    c = mix3(c, col3(rgb(214, 212, 206)), 0.75 * sat(lip * 22 - 0.25) * sat(0.7 + 0.3 * jag))
    c = mix3(c, col3(rgb(104, 74, 60)), primer * 0.92)
    c = mix3(c, col3(rgb(26, 25, 25)), sat(craze * 0.9 + tear * 0.95) * (1 - bare) + tear * bare)
    c = mix3(c, col3(rgb(12, 12, 13)), hole)
    c = c * (0.25 + 0.75 * ao)[..., None]
    soot = np.exp(-np.maximum(rr - 0.30, 0) / 0.11) * 0.38 * sat(0.8 + 0.25 * fine)
    out = (1 - bare) * (1 - primer) * (1 - craze)
    c = mix3(c, col3(rgb(38, 36, 35)), out)
    a = np.maximum.reduce([bare, primer * 0.95, craze * 0.85, soot, hole])
    return decal_out("T_Decal_BulletMetal", c, a, hs * n / 2, 1.0, k, gauss(hole, 1.0 * k))


@job("T_Decal_Slash_BC", "T_Decal_Slash_N")
def slash():
    """刃の切り傷 (U 方向): V 溝、めくれた縁、並走するかすり傷"""
    n, k = _dres()
    X, Y = grid(n)
    h = np.zeros((n, n), F32)
    core = np.zeros_like(h)
    wall = np.zeros_like(h)
    burr = np.zeros_like(h)
    en = spectral((n, n), 20, n / 6, 0.7, 4)
    nx = perlin((n, n), (2, 40), 5, 4, 0.6)
    for x0, x1, y0, bow, wd, dep, sk in ((-0.94, 0.92, 0.00, 0.060, 0.060, 0.125, 0.40), (-0.50, 0.80, -0.150, 0.045, 0.014, 0.020, 0.5),
                                         (-0.15, 0.66, 0.120, 0.050, 0.008, 0.010, 0.5)):
        t = (X - x0) / (x1 - x0)
        yc = y0 + bow * (1 - (2 * t - 1) ** 2) - 0.10 * (t - 0.5) + 0.004 * nx
        env = np.where((t > 0) & (t < 1), np.maximum(t, 1e-4) ** sk * np.maximum(1 - t, 1e-4) ** 0.9, 0)
        env = env / (sk / (sk + 0.9)) ** sk / (0.9 / (sk + 0.9)) ** 0.9
        w = wd * env * (1 + 0.16 * nx) + 1e-6
        d = (Y - yc) / w
        ins = sstep(1 - np.abs(d), 0.0, 0.10) * (env > 0.01)
        v = -dep * env * np.maximum(1 - np.abs(d), 0) ** 0.85
        h = np.minimum(h, v)
        core = np.maximum(core, ins * sstep(0.42 - np.abs(d + 0.10), 0.0, 0.30) * env)
        wall = np.maximum(wall, ins)
        up = 0.75 + 0.25 * np.sign(d)                                         # 上側の縁が強くめくれる
        b = np.exp(-((np.abs(d) - 1.10 - 0.05 * nx) / 0.17) ** 2) * env * up * sat(0.80 + 0.35 * nx)
        burr = np.maximum(burr, b * min(1.0, wd / 0.05))
    r = np.random.default_rng(41)
    chips = np.zeros_like(h)
    for _ in range(22):                                                    # 縁から欠けた小片
        t = r.uniform(0.10, 0.85)
        x0 = -0.94 + 1.86 * t
        yc = 0.060 * (1 - (2 * t - 1) ** 2) - 0.10 * (t - 0.5)
        s = r.choice([-1, 1])
        rad = r.uniform(0.006, 0.022) * (0.4 + math.sin(math.pi * t))
        cx, cy = x0, yc + s * (0.058 * math.sin(math.pi * t) ** 0.6 + rad * 0.25)
        wq = np.maximum(np.abs((X - cx) / (rad * 2.4) + (Y - cy) / rad * 0.4), np.abs((Y - cy) / rad)) + 0.30 * nx
        chips = np.maximum(chips, sstep(1 - wq, 0, 0.5))
    h = h + burr * 0.013 - chips * 0.008 * (1 - wall)
    h = h + (wall + chips) * 0.00045 * en
    hs = gauss(h, 0.5 * k)
    ao = cavity(hs * n / 2, (2 * k, 6 * k), 0.35)
    c = mix3(np.broadcast_to(col3(rgb(172, 160, 142)), (n, n, 3)), col3(rgb(206, 196, 178)), sat(burr * 1.2))
    c = c * (1 + 0.09 * en)[..., None]
    c = mix3(c, col3(rgb(20, 17, 15)), sat(core * 1.25))
    c = c * (0.25 + 0.75 * ao)[..., None]
    a = np.maximum.reduce([wall, burr * 0.75, chips * 0.80])
    return decal_out("T_Decal_Slash", c, a, hs * n / 2, 1.0, k)


@job("T_Decal_Scorch_BC", "T_Decal_Scorch_N")
def scorch():
    """爆発の焼け跡: 放射状に伸びた煤、灰の浮いた中心、飛び散り"""
    n, k = _dres()
    X, Y = grid(n)
    wx, wy = perlin((n, n), 4, 1, 5, 0.55) * 0.09, perlin((n, n), 4, 2, 5, 0.55) * 0.09
    x, y = X + wx, Y + wy
    R = np.sqrt(x * x + y * y)
    lobes = polar(spectral((256, 1024), 2, 9, 0.7, 3), x, y, 1, 0.015)
    rays = polar(spectral((256, 2048), 10, 90, 0.75, 4, 3.0), x, y, 1, 0.045)
    fine = polar(spectral((512, 2048), 50, 600, 0.6, 5, 4.0), x, y, 1, 0.10)
    grain = spectral((n, n), 30, n / 5, 0.8, 6)
    reach = 0.44 + 0.085 * lobes + 0.075 * rays + 0.020 * fine
    t = R / np.maximum(reach, 0.12)
    soot = np.exp(-np.maximum(t - 0.50, 0) ** 1.35 * 2.0)
    soot = soot * sat(0.96 + 0.06 * grain + 0.10 * fine * sstep(R, 0.15, 0.5))
    ash = sstep(0.27 + 0.07 * perlin((n, n), 7, 7, 5, 0.6) + 0.03 * lobes - R, -0.05, 0.12)
    ash = ash * sat(0.08 + 0.95 * perlin((n, n), 13, 8, 6, 0.66) + 0.10 * grain)
    r = np.random.default_rng(51)
    spat = np.zeros((n, n), F32)
    ls = []
    for _ in range(150):
        a, d = r.uniform(0, TAU), r.uniform(0.40, 0.90)
        ln = r.uniform(0.004, 0.045) * (1.1 - d * 0.6)
        ls.append(([(d * math.cos(a), d * math.sin(a)), ((d + ln) * math.cos(a), (d + ln) * math.sin(a))],
                   [r.uniform(0.004, 0.011)] * 2, r.uniform(0.35, 0.9) * (1.15 - d)))
    spat = strokes(n, ls, 0.9 * k / 4)
    c = mix3(np.broadcast_to(col3(rgb(70, 52, 38)), (n, n, 3)), col3(rgb(20, 18, 17)), sstep(soot, 0.22, 0.72))
    c = c * (1 + 0.12 * grain + 0.10 * fine)[..., None]
    c = mix3(c, col3(rgb(118, 111, 104)), ash * 0.80)
    c = mix3(c, col3(rgb(22, 20, 19)), spat * (1 - soot))
    cl = []
    for i in range(6):
        a = i / 6 * TAU + r.uniform(-0.4, 0.4)
        cl += crack_line(r, (0.05 * math.cos(a), 0.05 * math.sin(a)), a, r.uniform(0.20, 0.42), 0.010, 0.02, 0.4, 0.10)
    ck = strokes(n, cl, 0.8 * k / 4)
    c = mix3(c, col3(rgb(8, 7, 7)), ck * 0.85)
    h = -0.022 * np.exp(-(R / 0.22) ** 2) + 0.0006 * grain * soot + 0.006 * ash - 0.012 * ck
    a = np.maximum(soot ** 1.05 * 0.965, spat * 0.8)
    return decal_out("T_Decal_Scorch", c, a, gauss(h, 0.6 * k) * n / 2, 1.0, k)


@job("T_Decal_Puddle_BC", "T_Decal_Puddle_N")
def puddle():
    """石畳の水たまり。A = 水の濃さ (0.85 以上が水面、0.2〜0.6 は濡れて黒ずんだ縁)"""
    n, k = (1024, 1) if ARGS.preview else (2048, 2)
    X, Y = grid(n)
    # 地面の起伏: 緩い窪み + 敷石の丸み。水位で切ると石の頭が島になる
    low = perlin((n, n), 3, 61, 5, 0.52)
    f1, f2, idn = worley((n, n), 190, 62, warp=(perlin((n, n), 9, 63, 3) * 0.012, perlin((n, n), 9, 64, 3) * 0.012))
    r = np.random.default_rng(65)
    tilt = r.normal(0, 1, 190).astype(F32)[idn]
    stone = sstep(f2 - f1, 0.0, 0.42)
    R = np.sqrt((X / 1.04) ** 2 + (Y / 0.90) ** 2)
    ground = 1.18 * R ** 2.0 - 0.62 + 0.46 * low + 0.040 * gauss(stone, 5 * k) + 0.022 * gauss(tilt, 5 * k) \
        + 0.045 * perlin((n, n), 18, 66, 5, 0.6)
    depth = -ground
    water = sstep(depth, 0.000, 0.022)
    wet = sstep(depth, -0.20, 0.0) * sat(0.75 + 0.35 * perlin((n, n), 14, 67, 5, 0.6))
    d = sat(depth / 0.55)
    # 浅い所は底の泥が透け、深い所ほど暗い
    mud = perlin((n, n), 7, 68, 6, 0.6)
    silt = col3(rgb(74, 66, 54)) * (1 + 0.22 * mud + 0.10 * tilt)[..., None]
    c = mix3(silt, col3(rgb(24, 27, 27)), sat(0.35 + 1.15 * d))
    c = mix3(c, col3(rgb(44, 40, 34)) * (1 + 0.15 * mud)[..., None], 1 - water)
    foam = np.exp(-((depth - 0.012) / 0.010) ** 2) * sat(perlin((n, n), 20, 69, 4, 0.6) * 1.6 - 0.1)
    c = mix3(c, col3(rgb(126, 118, 102)), 0.55 * foam)                      # 縁に寄った泡と細かな塵
    fl = np.zeros((n, n), F32)
    ls = []
    for _ in range(34):                                                    # 浮いた枯葉のかけらと松葉
        a, q = r.uniform(0, TAU), r.uniform(0, 0.62) ** 0.7
        px, py, t, ln = q * math.cos(a), q * math.sin(a), r.uniform(0, math.pi), r.uniform(0.006, 0.026)
        ls.append(([(px, py), (px + ln * math.cos(t), py + ln * math.sin(t))], [r.uniform(0.0025, 0.007)] * 2, r.uniform(0.6, 1)))
    fl = strokes(n, ls, 0.5) * water
    c = mix3(c, col3(rgb(98, 74, 42)), fl * 0.85)
    a = np.maximum(water * (0.86 + 0.10 * d), wet * 0.60)
    a = np.maximum(a, fl * 0.95)
    a = a * sstep(1.0 - np.maximum(np.abs(X), np.abs(Y)), 0.01, 0.10)
    # 水面はほぼ平ら。縁の表面張力の盛り上がりと、ごく弱いさざ波だけ
    rip = spectral((n, n), 4, 18, 2.0, 70) * 0.00016
    men = np.exp(-np.maximum(depth, 0) / 0.020)
    h = np.where(depth > 0, rip * (1 - men) + 0.0034 * men, 0.0034 + 0.0005 * mud)
    h = gauss(h, 1.2 * k) + 0.0016 * gauss(fl, 0.8 * k)
    return decal_out("T_Decal_Puddle", c, a, h * n / 2, 1.0, k, None, 0.12)


@job("T_Decal_Leak_BC", "T_Decal_Leak_N")
def leak():
    """継ぎ目から垂れた錆・藻・白華の筋 (上端が漏れ口、下へ流れる)。
    壁の凹凸に沿って滴を流し、通った量を溜める。同じ凹みに集まるので筋が合流する"""
    H, W, k = (1024, 512, 1) if ARGS.preview else (4096, 2048, 2)
    r = np.random.default_rng(71)
    y = (np.arange(H, dtype=F32) + 0.5) / H                                   # 0 = 上端
    x = (np.arange(W, dtype=F32) + 0.5) / W
    X, Y = np.meshgrid(x, y)
    # 壁の凹凸: 勾配で滴が横へ逃げる
    pot = perlin((H, W), (26, 9), 80, 3, 0.55) + 0.35 * perlin((H, W), (90, 30), 81, 2)
    gx = np.gradient(gauss(pot, 3 * W / 1024), axis=1) * W
    src = [(0.27, 0.030, 0.8), (0.50, 0.050, 1.5), (0.61, 0.016, 0.7), (0.77, 0.022, 0.55)]
    prob = np.array([s[2] for s in src])
    m = 5200
    si = r.choice(len(src), m, p=prob / prob.sum())
    px = np.array([src[i][0] for i in si]) + r.normal(0, 1, m) * np.array([src[i][1] for i in si])
    kind = r.choice(3, m, p=(0.40, 0.48, 0.12))                               # 0 錆 1 藻 2 白華
    ln = r.gamma(2.2, 0.20, m) * np.array([0.6 + 0.35 * src[i][2] for i in si]) * np.array([1.0, 1.7, 0.9])[kind]
    amp = r.uniform(0.4, 1.0, m)
    seep = r.random(m) < 0.30                                                 # 継ぎ目全体からの薄い滲み
    px = np.where(seep, 0.13 + 0.74 * r.beta(1.6, 1.6, m), px)
    ln = np.where(seep, ln * 0.55, ln)
    ln = np.minimum(ln, 1.02)
    t0 = np.abs(r.normal(0, 0.012, m)) + 0.004
    dep = np.zeros((3, H, W), F32)
    vx = np.zeros(m)
    for j in range(H):
        c = np.clip((px * W).astype(int), 0, W - 1)
        t = j / H
        vx = 0.90 * vx - 0.10 * gx[j, c] * 0.040 + r.normal(0, 0.026, m)
        px = px + vx / H
        q = amp * np.clip((ln - t) / (0.45 * ln), 0, 1) * np.clip((t - t0) / 0.012, 0, 1)
        for a in range(3):
            s = kind == a
            dep[a, j] = np.bincount(c[s], q[s], W)[:W]
    dep = dep * (W / 512.0)

    def spread(d, sig, w):
        return sum(b * gauss(d, (a * 1.6 * W / 1024, a * W / 1024)) for a, b in zip(sig, w))
    rust = spread(dep[0], (1.0, 5, 18), (0.30, 0.45, 0.9))
    alg = spread(dep[1], (4, 14, 40), (0.30, 0.6, 1.5)) + 0.25 * spread(dep[0], (12, 42), (0.5, 1.4))
    lime = spread(dep[2], (1.3, 5), (0.5, 0.5))
    rust, alg, lime = (v / np.quantile(v[: H // 2], q) for v, q in ((rust, 0.97), (alg, 0.90), (lime, 0.985)))
    # 藻は下流でも育つので、行ごとの濃さの落ち込みを和らげる
    rm = gauss(np.quantile(alg, 0.97, axis=1), 60 * H / 4096)[:, None]
    alg = alg / np.maximum(rm / rm.max(), 0.02) ** 0.72 * 0.95
    n1 = perlin((H, W), (32, 16), 72, 6, 0.62)
    n2 = perlin((H, W), (90, 45), 75, 5, 0.65)
    fine = spectral((H, W), 40, W / 4, 0.7, 73)
    # 藻: 水気の濃い所から斑に広がる。縁ほどまだら
    A = sstep(alg * 1.30 + 0.45 * n1 + 0.40 * n2, 0.16, 0.85) * sstep(alg, 0.03, 0.30)
    dark = sstep(alg + 0.60 * n1 + 0.30 * n2, 0.45, 1.10)
    R = sat(1 - np.exp(-1.15 * np.maximum(rust * (1 + 0.75 * n1 + 0.5 * n2) - 0.05, 0))) * lerp(1.0, 0.55, sstep(Y, 0.10, 0.85))
    L = 0.62 * gauss(sstep(lime * (0.75 + 1.1 * n2 + 0.7 * n1) + 0.12 * fine * lime, 0.30, 1.30), 1.2 * k) * sstep(Y, 0.03, 0.14)
    c = mix3(col3(rgb(74, 78, 52)) * np.ones((H, W, 1), F32), col3(rgb(30, 35, 24)), dark)
    c = mix3(c, col3(rgb(104, 116, 52)), 0.45 * sstep(n2 + 0.10 * fine, 0.18, 0.55) * (1 - 0.5 * dark))
    rc = mix3(col3(rgb(142, 98, 58)) * np.ones((H, W, 1), F32), col3(rgb(76, 45, 27)), sat(R * 1.6 - 0.40 + 0.6 * n1))
    wr = sat(1.25 * R / (R + 0.95 * A * (0.45 + 0.75 * dark) + 0.10)) * sstep(R, 0.05, 0.35)
    c = mix3(c, rc, wr)
    c = mix3(c, col3(rgb(176, 168, 148)) * (1 + 0.10 * n2 + 0.05 * fine)[..., None], L)
    c = c * np.maximum(1 + 0.05 * fine + 0.12 * n1, 0.2)[..., None]
    a = 1 - (1 - 0.90 * R) * (1 - 0.88 * A * (0.55 + 0.45 * dark)) * (1 - 0.90 * L)
    a = a * sat(0.90 + 0.05 * fine + 0.20 * n2)
    lip = sstep(Y + 0.006 * n1, 0.001, 0.014)                                # 漏れ口は不揃いに滲み始める
    a = a * lip * sstep(np.minimum(X, 1 - X), 0.0, 0.08) * sstep(1 - Y, 0.0, 0.16)
    h = 1.5 * gauss(L, k) * (1 + 0.25 * n2) + 0.55 * dark * A * (0.8 + 0.5 * n2) + 0.35 * gauss(R, k)
    a = sat(a).astype(F32)
    a2 = shrink(a, k)
    c2 = shrink(c * a[..., None], k) / np.maximum(a2, 1e-4)[..., None]
    c2 = bleed(np.where((a2 > 0.004)[..., None], c2, 0), a2, 0.02, 2.0)
    v = shrink_normal(normal_dx(gauss(h, 1.0 * k), 1.1 * W / 1024), k) * 2 - 1
    f = sstep(a2, 0.0, 0.25)[..., None]
    v = v * f + np.array([0, 0, 1], F32) * (1 - f)
    v /= np.linalg.norm(v, axis=2, keepdims=True)
    return [save_png("T_Decal_Leak_BC", c2, a2), save_jpg("T_Decal_Leak_N", v * 0.5 + 0.5, srgb=False, dither=False)]


# ================================================================ 粒子スプライト
def fit_cells(frames, cell, margin, box=None):
    """全コマ共通の正方形で切り出し、cell px へ縮放する。frames = [(明るさ×A, A)]"""
    n = frames[0][1].shape[0]
    if box is None:
        m = np.max([a for _, a in frames], 0)
        ys, xs = np.nonzero(m > 0.012)
        cy, cx = (ys.min() + ys.max()) / 2, (xs.min() + xs.max()) / 2
        half = max(ys.max() - ys.min(), xs.max() - xs.min()) / 2 + 1
        box = (cx, cy, half * cell / (cell - 2 * margin))
    cx, cy, half = box
    g = (np.arange(cell) + 0.5) / cell * 2 - 1
    xx, yy = np.meshgrid(cx + g * half, cy + g * half)
    e = np.minimum(np.arange(cell), np.arange(cell)[::-1]).astype(F32)
    win = sstep(e, 1.0, margin * 0.9)
    win = win[:, None] * win[None, :]
    sig = max(0.0, 0.5 * (2 * half / cell - 1))
    out = []
    for c, a in frames:
        if sig > 0:
            c, a = gauss(c, sig), gauss(a, sig)
        a2 = np.maximum(sample(a.astype(F32), xx, yy, "constant", 3), 0) * win
        c2 = np.maximum(sample(c.astype(F32), xx, yy, "constant", 3), 0) * win
        out.append((c2, sat(a2)))
    return out, box


def sheet_of(cells, cols):
    rows = [np.hstack(cells[i:i + cols]) for i in range(0, len(cells), cols)]
    return np.vstack(rows)


def smoke_grey(c, a, lo, hi):
    """(明るさ×A, A) → 粒子色を掛ける前提の灰色 (リニア)。透明部は周囲の明るさで埋める"""
    g = c / np.maximum(a, 1e-3)
    # 透明ぎわは割り算が荒れるので、周囲の値へ滑らかに寄せる
    s = gauss(c, 5) / np.maximum(gauss(a, 5), 1e-4)
    g = lerp(s, g, sstep(a, 0.01, 0.10))
    g = bleed(np.where(a > 0.004, g, 0)[..., None], a, 0.012, 4.0)[..., 0]
    return lo + (hi - lo) * sat(g)


@job("T_FX_Smoke")
def smoke():
    """8x8 コマ。左上が先頭、右へ進む。3D 流体を解いて自己影つきで描く"""
    n, nf = (64, 64) if ARGS.preview else (192, 64)

    def sim():
        fr = list(smoke_frames(n, nf))
        return np.stack([f[0] for f in fr]).astype(np.float16), np.stack([f[1] for f in fr]).astype(np.float16)
    C, A = cached(f"smoke_{n}", sim)
    C, A = C.astype(F32), A.astype(F32)
    cell = 128 if ARGS.preview else 256
    fr, _ = fit_cells([(C[i], A[i]) for i in range(nf)], cell, cell // 32)
    out = []
    for i, (c, a) in enumerate(fr):
        a = a * (1 - sstep(np.float32(i), nf * 0.70, nf - 1.0))               # 最後は必ず 0 へ
        out.append((smoke_grey(c, fr[i][1], 0.02, 1.0), a))
    g = sheet_of([o[0] for o in out], 8)
    a = sheet_of([o[1] for o in out], 8)
    return [save_png("T_FX_Smoke", np.dstack([g] * 3), a)]


def blackbody(t):
    """温度 (千K) → リニア RGB の色味 (最大 1 に正規化)"""
    t = np.asarray(t, np.float64) * 10.0
    r = np.where(t <= 66, 1.0, 1.292936 * np.maximum(t - 60, 1e-3) ** -0.1332047592)
    g = np.where(t <= 66, 0.39008157 * np.log(np.maximum(t, 1.0)) - 0.63184144, 1.12989086 * np.maximum(t - 60, 1e-3) ** -0.0755148492)
    b = np.where(t >= 66, 1.0, np.where(t <= 19, 0.0, 0.54320679 * np.log(np.maximum(t - 10, 1e-3)) - 1.19625408))
    return to_lin(sat(np.stack([r, g, b], -1))).astype(F32)


@job("T_FX_Glow")
def glow():
    """柔らかい光の滲み。RGB = 明るさ (黒地に乗算済み)、A = 同じ明るさ。縁は必ず 0"""
    k = 4
    X, Y = grid(256 * k)
    r = np.sqrt(X * X + Y * Y)
    v = 0.38 * np.exp(-(r / 0.085) ** 2) + 0.32 * np.exp(-(r / 0.24) ** 2) + 0.30 / (1 + (r / 0.26) ** 2) ** 1.5
    v = shrink(v * np.maximum(1 - r * r, 0) ** 2, k)
    v = v / v.max()
    return [save_png("T_FX_Glow", np.dstack([v] * 3), v)]


@job("T_FX_Spark")
def spark():
    """火花 1 本。尾は U=0、白熱した頭は U=0.88。速度方向 = +U に引き伸ばして使う"""
    k = 4
    n = 256 * k
    u = ((np.arange(n) + 0.5) / n).astype(F32)[None, :]
    v = (((np.arange(n) + 0.5) / n) * 2 - 1).astype(F32)[:, None]
    hd = 0.88
    q = sat(u / hd)
    ahead = np.maximum(u - hd, 0)
    env = q ** 1.7 * (1 + 0.10 * np.sin(q * 34 + 1.0) * (1 - q)) * np.exp(-(ahead / 0.030) ** 2)
    w = (0.018 + 0.062 * q ** 1.2) * np.sqrt(np.maximum(1 - (np.maximum(u - 0.76, 0) / 0.165) ** 2, 0.03))
    v0 = 0.010 * np.sin(q * 7.0) * (1 - q)
    core = np.exp(-((v - v0) / w) ** 2) * env
    halo = np.exp(-np.abs((v - v0) / (w * 3.2)) ** 1.5) * env * np.exp(-(ahead / 0.055) ** 2)
    far = np.exp(-(((u - hd) / 0.20) ** 2 + (v / 0.42) ** 2)) * 0.10
    edge = sstep(np.minimum(np.minimum(u, 1 - u), (1 - np.abs(v)) / 2), 0.0, 0.06)
    e = (core * 1.0 + halo * 0.30 + far) * edge
    T = 1.5 + 2.3 * q ** 1.5 * (0.35 + 0.65 * core)
    c = blackbody(np.broadcast_to(T, e.shape)) * e[..., None] * 1.15
    c = c + (core ** 1.6 * edge * sstep(q, 0.45, 1.0))[..., None] * np.array([0.35, 0.55, 0.60], F32)
    c = sat(shrink(c, k))
    return [save_png("T_FX_Spark", c, c.max(2))]


@job("T_FX_Ring")
def ring():
    """衝撃波の輪。先端は鋭く、内側へ尾を引く。RGB = 白灰、A = 濃さ (乗算前)"""
    k = 4
    n = 512 * k
    X, Y = grid(n)
    a1 = polar(spectral((256, 2048), 2, 12, 0.9, 1), X, Y, 1, 0.004)
    r = np.sqrt(X * X + Y * Y) * (1 + 0.0045 * a1)
    st = polar(spectral((512, 4096), 30, 900, 0.55, 2, 3.0), X, Y, 1, 0.55)
    cl = polar(perlin((512, 4096), (8, 48), 3, 5, 0.6), X, Y, 1, 0.55)
    r0 = 0.905
    d = np.maximum(r0 - r, 0)
    front = np.where(r > r0, np.exp(-((r - r0) / 0.0085) ** 2), np.exp(-(d / 0.016) ** 1.4))
    tail = np.where(r <= r0, np.exp(-d / 0.085), front) * sat(0.52 + 0.80 * cl + 0.16 * st)
    haze = np.where(r <= r0, np.exp(-d / 0.30) * 0.10, 0) * sat(0.7 + 0.6 * cl)
    second = np.exp(-((r - 0.800 - 0.004 * a1) / 0.012) ** 2) * 0.16 * sat(0.6 + 0.8 * cl)
    a = sat(front * (0.90 + 0.10 * np.tanh(st)) * sat(0.86 + 0.30 * cl) + tail * 0.46 + haze + second)
    a = a * sstep(1 - r, 0.015, 0.075)
    g = sat(0.72 + 0.28 * front + 0.05 * st * (1 - front))
    a, g = shrink(a, k), shrink(g * a, k) / np.maximum(shrink(a, k), 1e-4)
    g = np.where(a > 0.004, g, 0.8)
    return [save_png("T_FX_Ring", np.dstack([g] * 3), a)]


@job("T_FX_Noise")
def noise_pack():
    """汎用ノイズ (リニア・タイル可)。R=雲状 fBm  G=丸いセル  B=稜線/水面の網目  A=細かい粒。
    どれも 0..1 に一様分布 (しきい値 x で面積 x が切れる)"""
    n = 512
    a = equalize(perlin((n, n), 4, 101, 7, 0.52))
    f1 = worley((n, n), 70, 102)[0]
    f1b = worley((n, n), 300, 103)[0]
    b = equalize(-(f1 + 0.35 * f1b) + 0.03 * perlin((n, n), 16, 104, 3))
    w = (perlin((n, n), 5, 105, 3) * 0.045, perlin((n, n), 5, 106, 3) * 0.045)
    g1, g2, _ = worley((n, n), 90, 107, warp=w)
    h1, h2, _ = worley((n, n), 130, 108, warp=w[::-1])
    c = equalize(-np.minimum(g2 - g1, 1.25 * (h2 - h1)) + 0.04 * perlin((n, n), 24, 109, 3))
    d = equalize(spectral((n, n), 26, 256, 0.15, 110) + 0.45 * spectral((n, n), 90, 256, -0.4, 111), 0.0, 1.0)
    d = 1 / 255 + d * 254 / 255                                             # A=0 の画素を作らない (取込時の穴埋め対策)
    return [save_png("T_FX_Noise", np.dstack([a, b, c]), d, srgb=False, dither=False)]


def wrap_dist(n):
    """周期座標の符号付き距離 (0 中心)"""
    x = np.arange(n, dtype=F32)
    return np.where(x > n / 2, x - n, x)


@job("T_FX_Foam")
def foam():
    """滝の泡 (上下左右タイル可、+V が落下方向)。先の丸い水塊が尾を引く形を FFT で敷き詰める。
    RGB = 泡の明暗、A = 泡の濃さ"""
    n = 512 if ARGS.preview else 2048
    k = n // (512 if ARGS.preview else 1024)
    r = np.random.default_rng(121)
    xx, yy = np.meshgrid(wrap_dist(n) / n, wrap_dist(n) / n)                  # yy>0 = 下
    acc = np.zeros((n, n), F32)
    # (個数, 幅, 尾の長さ, 強さ): 大きな水塊から細かい飛沫まで
    for cnt, wd, ln, am in ((34, 0.016, 0.190, 0.60), (120, 0.0085, 0.120, 0.62), (520, 0.0042, 0.070, 0.60),
                            (2600, 0.0020, 0.038, 0.50), (12000, 0.0010, 0.017, 0.34)):
        for v in range(5):
            w = wd * r.uniform(0.65, 1.5)
            l = ln * r.uniform(0.6, 1.5)
            up = np.maximum(-yy, 0)
            wob = 0.55 * w * np.sin(up / l * r.uniform(2, 5) + r.uniform(0, 6)) * np.minimum(up / l, 1.5)
            body = np.where(yy <= 0, np.exp(-up / l), np.exp(-(yy / (w * 1.3)) ** 2))
            wx = w * (1 + 0.9 * np.minimum(up / l, 2.0) ** 0.8)
            ker = body * np.exp(-((xx - wob) / wx) ** 2) * (w / wx) ** 0.6
            imp = np.zeros((n, n), F32)
            c = cnt // 5 + 1
            np.add.at(imp, (r.integers(0, n, c), r.integers(0, n, c)), r.gamma(2.0, 0.5, c))
            acc += am * sfft.irfft2(sfft.rfft2(imp, workers=THREADS) * sfft.rfft2(ker.astype(F32), workers=THREADS),
                                    s=(n, n), workers=THREADS)
    # 房ごとの粗密と、落ちながらの横揺れ
    group = perlin((n, n), (2, 7), 122, 3, 0.55)
    pulse = perlin((n, n), (5, 4), 123, 4, 0.55)
    acc = acc * np.exp(0.85 * group + 0.45 * pulse)
    sway = perlin((n, n), (3, 5), 124, 3, 0.5) * n * 0.020 + perlin((n, n), (9, 14), 125, 3, 0.5) * n * 0.0045
    acc = warp(acc, sway, 0 * sway)
    # 縦に伸ばした細粒で、水の繊維と気泡のざらつきを足す
    fib = ndi.gaussian_filter1d(spectral((n, n), 60, n / 3, 0.25, 126), 9 * k, axis=0, mode="wrap")
    fib = warp(fib / fib.std(), sway, 0 * sway)
    bub = spectral((n, n), 90, n / 3, 0.2, 127)
    acc = np.maximum(acc * (1 + 0.26 * fib + 0.10 * bub), 0)
    d = acc / np.quantile(acc, 0.80)
    a = 1 - np.exp(-1.05 * d ** 1.25)
    lum = 0.50 + 0.50 * sstep(a + 0.05 * fib, 0.30, 0.97)
    sh = np.clip((gauss(acc, 5 * k, True) - np.roll(gauss(acc, 5 * k, True), 7 * k, 0)) / acc.std(), -1.2, 1.2)
    lum = sat(lum + 0.060 * sh + 0.020 * fib)                               # 上から光を受けた水塊の丸み
    c = mix3(col3([0.40, 0.50, 0.54]) * np.ones((n, n, 1), F32), col3([0.93, 0.96, 0.98]), lum)
    a, c = shrink(a.astype(F32), k), shrink(c.astype(F32), k)
    return [save_png("T_FX_Foam", c, sat(a))]


@job("T_FX_Splash")
def splash():
    """4x4 コマの水しぶき。粒子を弾道で飛ばすと、速度むらから膜・水筋・水滴が自然に分かれる。
    水面はコマの下から 9% の高さ"""
    cell = 128 if ARGS.preview else 256
    k = 4
    n = cell * k
    r = np.random.default_rng(131)
    N = 60000 if ARGS.preview else 260000

    def nz(shape, seed, lo, hi, beta):
        return spectral(shape, lo, hi, beta, seed)
    tb = [(nz((256, 1024), 132 + i, 2, 40, 1.15), nz((256, 1024), 142 + i, 30, 300, 0.7)) for i in range(3)]

    def field(i, th, s):
        x, y = th / TAU * 1024, s * 255
        return sample(tb[i][0], x, y, "grid-wrap") * 0.75 + sample(tb[i][1], x, y, "grid-wrap") * 0.42

    # 王冠状の膜。放出位相 s が若いほど速い → 縦に引き伸ばされ、速度むらで水筋へちぎれる
    th = r.uniform(0, TAU, N)
    s = r.random(N) ** 0.75
    lob = 0.5 + 0.5 * np.sin(th * 9 + 1.6 * np.sin(th * 2 + 0.6) + 0.8)
    side = 1 + 0.16 * np.sin(th + 0.7) + 0.10 * np.sin(2 * th + 2.0)           # 左右非対称
    V = (3.05 - 2.25 * s ** 0.75) * side * (0.80 + 0.34 * lob ** 1.5 * (1 - s) + 0.150 * field(0, th, s))
    al = np.radians(11 + 34 * s + 7.5 * field(1, th, s))
    thv = th + 0.150 * field(2, th, s)
    vx, vy, vz = V * np.sin(al) * np.cos(thv), V * np.sin(al) * np.sin(thv), V * np.cos(al)
    r0 = 0.040 + 0.030 * s
    px, py = r0 * np.cos(th), r0 * np.sin(th)
    born = 0.080 * s
    dia = np.minimum(0.55 * r.random(N) ** -0.33, 3.2)
    # 跳ね返りの中央柱。細く立ち、くびれて滴に分かれる
    M = N // 9
    sj = r.random(M)
    tj = r.uniform(0, TAU, M)
    neck = 0.55 + 0.45 * np.sin(sj * 21 + 1.0) * sstep(1 - sj, 0.2, 0.7)
    rj = 0.021 * np.sqrt(r.random(M)) * neck * (0.55 + 0.75 * sj)
    wob = field(0, sj * TAU * 0.5, 0.1 * tj)
    jvz = 2.30 * (1 - sj) ** 0.8 + 0.16 * wob + 0.10 * np.sin(sj * 21)
    jx = 0.10 * (1 - sj) + 0.055 * field(1, sj * TAU * 0.5, 0.2 * tj)
    jy = 0.055 * field(2, sj * TAU * 0.5, 0.2 * tj)
    # 霧
    Q = N // 3
    mt = r.uniform(0, TAU, Q)
    mV = r.gamma(3.0, 0.42, Q)
    ma = np.radians(np.abs(r.normal(0, 34, Q)))
    out = []
    g = 6.6
    ph = math.radians(16)
    scale = n / 2 / 0.64
    base = n * 0.91

    def splat(x, y, z, w):
        u = n / 2 + x * scale
        v = base - (z * math.cos(ph) + y * math.sin(ph)) * scale
        i, j = np.floor(v).astype(int), np.floor(u).astype(int)
        ok = (i >= 0) & (i < n) & (j >= 0) & (j < n) & (w > 0)
        return np.bincount(i[ok] * n + j[ok], w[ok], n * n).reshape(n, n).astype(F32)

    norm = 60000.0 / N * (n / 512.0) ** 2
    LQ = 2.2
    for f in range(16):
        t = 0.030 + 0.0475 * f
        big, small = np.zeros((n, n), F32), np.zeros((n, n), F32)
        mist = np.zeros((n, n), F32)
        for sub in range(5):                                                 # 露光中の動きぶれ
            ts = t + (sub - 2) * 0.0024
            a = np.maximum(ts - born, 0)
            z = vz * a - 0.5 * g * a * a
            live = (ts > born) & (z > -0.004)
            dr = 1 - 0.10 * a
            X, Y = px + vx * a * dr, py + vy * a * dr
            w = live * dia ** 2
            big += splat(X, Y, z, w)
            small += splat(X, Y, z, live * (dia > 1.25) * dia ** 2)
            b = np.maximum(ts - 0.085 - 0.05 * sj, 0)
            zj = jvz * b - 0.5 * g * b * b
            lj = (b > 0) & (zj > -0.004)
            big += splat(rj * np.cos(tj) + jx * b, rj * np.sin(tj) + jy * b, zj, lj * 0.85)
            tm = max(ts, 1e-3)
            q = (1 - math.exp(-3.2 * tm)) / 3.2
            zm = mV * np.cos(ma) * q * 1.25 - 0.5 * 1.3 * tm * tm
            mist += splat(mV * np.sin(ma) * np.cos(mt) * q, mV * np.sin(ma) * np.sin(mt) * q, zm, (zm > 0) * 1.0)
        big, small, mist = big * norm / 5, small * norm / 5, mist * norm / 5
        F = gauss(big, 1.1 * n / 1024) * 0.55 + gauss(big, 2.6 * n / 1024) * 0.45
        drop = gauss(small, 1.5 * n / 1024)
        fade = 1 - sstep(np.float32(f), 9.0, 15.4)
        liq = 1 - np.exp(-np.maximum(F - 0.02, 0) * LQ)
        dr = 1 - np.exp(-drop * 5.0)
        ms = 1 - np.exp(-gauss(mist, 9 * n / 1024) * 1.2 - gauss(mist, 2.0 * n / 1024) * 0.25)
        # 着水点の泡の輪
        yy, xx = np.mgrid[0:n, 0:n].astype(F32)
        ex = (xx - n / 2) / scale
        ey = (base - yy) / scale / math.sin(ph)
        rr = np.sqrt(ex * ex + ey * ey)
        rad = 0.08 + 0.36 * (1 - math.exp(-2.6 * t))
        wn = polar(tb[0][0], ex, ey, 1, 0.05) * 0.5 + polar(tb[1][1], ex, ey, 1, 0.2) * 0.5
        rg = np.exp(-((rr - rad * (1 + 0.05 * wn)) / (0.035 + 0.05 * t)) ** 2) * sat(0.55 + 0.45 * wn)
        inner = sstep(rad - rr, 0, 0.12) * sat(0.25 + 0.38 * wn)
        surf = (0.70 * rg + 0.45 * inner) * math.exp(-1.6 * t) * sstep(np.float32(f), -1.0, 1.0)
        a = 1 - (1 - 0.92 * liq) * (1 - 0.95 * dr) * (1 - 0.42 * ms) * (1 - sat(surf))
        # 水の厚みの傾きから、上の空と縁の照りを拾う
        gy = np.gradient(gauss(F, 2.0 * n / 1024), axis=0)
        gx = np.gradient(gauss(F, 2.0 * n / 1024), axis=1)
        gm = np.sqrt(gx * gx + gy * gy) + 1e-5
        lit = sat(0.5 + 0.5 * (gy * 0.80 + gx * 0.45) / gm * sat(gm * 40))
        lum = 0.30 + 0.42 * lit + 0.18 * dr + 0.26 * sstep(F, 0.15, 1.4)
        lum = lerp(lum, 0.86, sat(ms * 0.55 + surf * 0.8) * (1 - 0.7 * liq))
        out.append((lum * a, a * fade ** 1.2, a))
    cg, ca = [], []
    e = np.minimum(np.arange(cell), np.arange(cell)[::-1]).astype(F32)
    win = sstep(e, 0.5, cell / 32)
    win = win[:, None] * win[None, :]
    for c, a, a0 in out:
        c, a, a0 = shrink(c, k), shrink(a, k), shrink(a0, k)
        v = sat(c / np.maximum(a0, 1e-3))
        v = bleed(np.where(a0 > 0.004, v, 0)[..., None], a0, 0.012, 3.0)
        cg.append(v * np.array([0.94, 0.98, 1.0], F32))
        ca.append(a * win)
    return [save_png("T_FX_Splash", sheet_of(cg, 4), sheet_of(ca, 4))]


# 砲炎 4 種: (噴流の角度[度], 強さ, 太さ) の一覧。中心 = 銃口の軸
FLASHES = (
    ((88, 1.00, 1.00), (18, 0.86, 0.95), (-52, 0.95, 1.05), (-128, 0.80, 0.95), (162, 0.92, 1.00)),
    ((92, 1.10, 1.15), (-30, 1.02, 1.15), (212, 0.94, 1.10), (30, 0.40, 0.7), (150, 0.35, 0.7)),
    ((48, 1.05, 1.0), (-44, 0.92, 1.0), (-137, 1.02, 1.0), (134, 0.90, 1.0), (92, 0.42, 0.7)),
    ((70, 0.72, 1.2), (10, 0.80, 1.2), (-40, 0.66, 1.1), (-95, 0.78, 1.2), (-150, 0.70, 1.1), (170, 0.76, 1.2), (118, 0.66, 1.1)),
)


def flash_volume(n, spec, seed):
    """銃口から噴き出す高温ガスを短時間だけ解き、(熱, 温度) の体積を返す"""
    f = Fluid3(n)
    x, y, z = [(a + 0.5) / n - 0.5 for a in f.g]
    r = np.random.default_rng(seed)
    nz = noise3(n, 9, seed, 3, 0.6)
    heat = sstep(0.050 + 0.022 * nz - np.sqrt(x * x + y * y + z * z), -0.008, 0.010)
    U = np.zeros((n, n, n, 3), F32)
    for ang, st, wd in spec:
        a = math.radians(ang + r.uniform(-5, 5))
        e = r.uniform(-0.30, 0.30)
        d = np.array([math.cos(a) * math.cos(e), math.sin(e), math.sin(a) * math.cos(e)])
        al = x * d[0] + y * d[1] + z * d[2]
        pr = np.sqrt(np.maximum(x * x + y * y + z * z - al * al, 0))
        w = 0.021 * wd * (1 + 2.2 * np.maximum(al, 0) / 0.2)
        core = np.exp(-(pr / w) ** 2) * sstep(al, -0.01, 0.03) * np.exp(-np.maximum(al - 0.07 * st, 0) / 0.050)
        heat = np.maximum(heat, core * sstep(0.115 * st - al + 0.045 * nz, -0.01, 0.02))
        U += (core * 9.0 * st)[..., None] * d.astype(F32)
    turb = curl_noise3(n, 10, seed + 3, 3, 0.65)
    f.u = (U + turb * 1.1 * np.minimum(heat * 1.5, 1)[..., None]).astype(F32)
    f.q["h"] = heat.astype(F32)
    f.q["t"] = heat.astype(F32)
    dt = 1 / 200
    f.project()
    for i in range(13):
        with heavy("flash"):
            t = i * dt
            f.confine(2.2, dt)
            f.project(34.0 * math.exp(-t / 0.022) * f.q["t"], visc=0.7)
            f.advect(dt)
            f.u *= math.exp(-7.0 * dt)
            f.q["t"] *= math.exp(-9.0 * dt)
    return f.q["h"], f.q["t"]


@job("T_FX_Muzzle")
def muzzle():
    """2x2 種の砲炎。RGB = 発光色 (黒地に乗算済み、加算合成用)、A = 明るさ"""
    n = 80 if ARGS.preview else 176
    cell = 256 if ARGS.preview else 512
    k = 2
    out = []
    for v, spec in enumerate(FLASHES):
        def sim():
            h, t = flash_volume(n, spec, 200 + v)
            return h.astype(np.float16), t.astype(np.float16)
        h, t = [a.astype(F32) for a in cached(f"flash_{n}_{v}", sim)]
        e = np.maximum(h, 0) ** 1.4 * (0.25 + t)
        L = np.zeros((n, n, 3), F32)
        # 奥から手前へ: 熱いほど白く、冷えた縁は橙から赤へ
        T = 1.35 + 2.6 * sat(t * 1.25) ** 0.9
        lut = blackbody(np.linspace(1.0, 4.2, 256))
        cidx = np.clip((T - 1.0) / 3.2 * 255, 0, 255).astype(np.uint8)
        for j in range(n):
            L += lut[cidx[:, j]] * e[:, j][..., None]
        L = L.transpose(1, 0, 2)[::-1] * (1.0 / n) * 34.0
        m = cell * k
        g = (np.arange(m) + 0.5) / m * n - 0.5
        hw = 0.80                                                           # 領域の 80% をコマいっぱいに
        g = (g - n / 2) * hw + n / 2
        xx, yy = np.meshgrid(g, g)
        # 画像側の歪みで格子より細かい炎の縁を足す (外向きに流れる)
        X, Y = grid(m)
        R = np.sqrt(X * X + Y * Y)
        dw = polar(spectral((512, 1024), 5, 60, 1.1, 210 + v), X, Y, 1, 0.16)
        dv = polar(spectral((512, 1024), 5, 60, 1.1, 220 + v), X, Y, 1, 0.16)
        amp = n * 0.0085 * sstep(R, 0.05, 0.5)
        img = sample(L, xx + dw * amp, yy + dv * amp, "constant", 3)
        fil = polar(spectral((512, 2048), 10, 160, 0.8, 230 + v, 3.0), X, Y, 1, 0.22)
        img = np.maximum(img, 0) * np.exp(0.30 * fil * sstep(R, 0.08, 0.35))[..., None]
        # 放射方向の動きぶれ
        acc = img * 0.4
        for s, w in ((0.965, 0.25), (0.93, 0.2), (0.89, 0.15)):
            c0 = (m - 1) / 2
            gy, gx = np.mgrid[0:m, 0:m].astype(F32)
            acc += w * sample(img, (gx - c0) * s + c0, (gy - c0) * s + c0)
        img = acc
        glowc = np.stack([gauss(img[..., i], m * 0.045) for i in range(3)], -1)
        img = img + glowc * np.array([0.34, 0.20, 0.10], F32)
        # 燃え残りの火の粉
        r = np.random.default_rng(240 + v)
        ls = []
        for _ in range(46):
            a = r.uniform(0, TAU)
            d0 = r.uniform(0.18, 0.72)
            ln = r.uniform(0.03, 0.16) * (1.1 - d0 * 0.7)
            bend = r.normal(0, 0.05)
            pts = [((d0 + ln * q) * math.cos(a + bend * q), (d0 + ln * q) * math.sin(a + bend * q)) for q in (0, 0.5, 1)]
            ls.append((pts, [0.0015, r.uniform(0.003, 0.0065), 0.002], r.uniform(0.35, 1.0)))
        sp = strokes(m, ls, 0.9)
        img = img + (sp ** 1.2)[..., None] * np.array([1.5, 0.62, 0.17], F32) + gauss(sp, 5)[..., None] * np.array([0.8, 0.25, 0.05], F32)
        img = 1 - np.exp(-1.55 * img)                                         # 芯は白へ飛ばす
        img = img * sstep(1 - np.maximum(np.abs(X), np.abs(Y)), 0.0, 0.14)[..., None]
        out.append(shrink(img.astype(F32), k))
    c = sheet_of(out, 2)
    return [save_png("T_FX_Muzzle", c, np.clip(c.max(2), 0, 1))]


@job("T_FX_Dust")
def dust():
    """土埃の一塊 (足音・着地・壁走り)。RGB = 陰影つきの灰色、A = 濃さ"""
    n = 80 if ARGS.preview else 160
    m = 512

    def sim():
        f = Fluid3(n)
        x, y, z = [(a + 0.5) / n - 0.5 for a in f.g]
        nz = noise3(n, 5, 251, 4, 0.55)
        r = np.sqrt((x / 1.35) ** 2 + y * y + ((z + 0.02) / 0.80) ** 2)
        b = sstep(0.110 + 0.080 * nz - r, -0.012, 0.020)
        f.q["d"] = b.astype(F32)
        tb = curl_noise3(n, 6, 252, 3, 0.6)
        out_ = np.stack([x * 6.0, y * 4.0, z * 2.6 + 0.25], -1) * np.exp(-(r / 0.16) ** 2)[..., None]
        f.u = ((tb * 0.95 + out_) * np.exp(-(r / 0.18) ** 2)[..., None]).astype(F32)
        t, dt = 0.0, 1 / 60
        for i in range(46):
            with heavy("dust"):
                s = 15 * math.exp(-t / 0.15) + 1.2
                D = f.q["d"]
                f.u += dt * 1.1 * tb * np.minimum(D * 2, 1)[..., None]
                f.confine(0.45, dt)
                f.project(s * np.minimum(D * 1.5, 1), visc=1.0)
                f.advect(dt)
                f.u *= math.exp(-1.4 * dt)
                f.q["d"] *= math.exp(-(0.35 + 0.30 * s) * dt)
                t += dt
        return (f.q["d"].astype(np.float16),)
    rho = cached(f"dust_{n}", sim)[0].astype(F32)
    # 倍の体積へ拡大し、粒立ちのノイズで縁を崩す
    big = ndi.zoom(rho, 2, order=1, mode="grid-wrap", grid_mode=True)
    N = big.shape[0]
    det = noise3(N, 20, 253, 4, 0.62)
    big = np.maximum(big * (1 + 1.1 * det) - 0.030 * (1 - 0.6 * det), 0)
    big /= np.quantile(big[big > 0.02], 0.98)
    c, a = puff_image(big, 15.0, 26.0)
    (fr,), _ = fit_cells([(c, a)], m, 20)
    g = smoke_grey(fr[0], fr[1], 0.02, 1.0)
    return [save_png("T_FX_Dust", np.dstack([g] * 3), sat(fr[1]) * 0.94)]



# ================================================================ 実行
def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--preview", action="store_true", help="低解像度。SourceAssets には書かない")
    ap.add_argument("--only", nargs="*", help="ジョブ名か出力名の一部 (大文字小文字は無視)")
    ap.add_argument("--cache", action="store_true", help="流体計算の結果をプレビュー先に残して使い回す")
    ap.add_argument("--list", action="store_true")
    ap.parse_args(namespace=ARGS)
    if ARGS.list:
        for k, (o, _) in JOBS.items():
            print(f"{k:14s} {' '.join(o)}")
        return
    keys = [w.lower() for w in (ARGS.only or [])]
    for k, (o, fn) in JOBS.items():
        if keys and not any(w in s.lower() for w in keys for s in (k, *o)):
            continue
        t = time.time()
        r = [Path(p) for p in fn()]
        print(f"[{k}] {time.time() - t:.1f}s  " + "  ".join(f"{p.name} {p.stat().st_size / 1024:.0f}KB" for p in r), flush=True)


if __name__ == "__main__":
    main()
