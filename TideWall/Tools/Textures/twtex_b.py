"""タイリング PBR テクスチャ生成の共通部品 (numpy / scipy のみ)

規約: 配列は [行, 列]。列 = +U、行 = 下向き = -V。長さはミリ、色はリニア RGB。
すべて周期境界で計算するので継ぎ目が出ない。乱数は解像度に依存しない(低解像度の試作と本番で同じ柄になる)。
"""
import math
import os
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np
import scipy.fft as sfft
import scipy.ndimage as ndi
from PIL import Image
from scipy.special import ndtr

F = np.float32
WORKERS = max(1, int(os.environ.get("TW_THREADS", "2")))
ROOT = Path(__file__).resolve().parents[2]
TEX = ROOT / "SourceAssets" / "Textures"
PREVIEW = Path(os.environ.get("TW_PREVIEW", str(ROOT / "Saved" / "Previews")))


# ---------------------------------------------------------------- 小物
def sstep(a, b, x):
    """滑らかな段。a > b なら下り"""
    t = np.clip((x - F(a)) * F(1.0 / (b - a)), 0, 1)
    return t * t * (3 - 2 * t)


def lstep(a, b, x):
    return np.clip((x - F(a)) * F(1.0 / (b - a)), 0, 1)


def lerp(a, b, t):
    return a + (b - a) * t


def H(code):
    """'a5623f' のような sRGB 表記をリニアへ"""
    c = np.array([int(code[i:i + 2], 16) / 255 for i in (0, 2, 4)])
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4).astype(F)


def enc(x):
    """リニア → sRGB (0..1)"""
    x = np.clip(x, 0, 1)
    return np.where(x <= 0.0031308, x * 12.92, 1.055 * np.power(np.maximum(x, 1e-8), 1 / 2.4) - 0.055).astype(F)


def dec(x):
    return np.where(x <= 0.04045, x / 12.92, ((x + 0.055) / 1.055) ** 2.4).astype(F)


def lut(x, stops, lo=0.0, hi=1.0):
    """グラデーションマップ。stops = [(位置, 値または色), ...]"""
    xs = [s[0] for s in stops]
    ys = np.array([np.atleast_1d(s[1]) for s in stops], dtype=np.float64)
    g = np.linspace(lo, hi, 1024)
    t = np.stack([np.interp(g, xs, ys[:, k]) for k in range(ys.shape[1])], -1).astype(F)
    i = np.clip((x - lo) * (1023.0 / (hi - lo)), 0, 1023).astype(np.int16)
    r = t[i]
    return r[..., 0] if ys.shape[1] == 1 else r


def luma(c):
    return c[..., 0] * F(0.2126) + c[..., 1] * F(0.7152) + c[..., 2] * F(0.0722)


def smin(a, b, k):
    """角を丸めた min"""
    h = np.clip(F(0.5) + (b - a) * F(0.5 / k), 0, 1)
    return b + (a - b) * h - F(k) * h * (1 - h)


def smax(a, b, k):
    return -smin(-a, -b, k)


def _blocks(n, rows=256):
    return [slice(i, min(n, i + rows)) for i in range(0, n, rows)]


def par(fn, n, rows=256):
    """行ブロックごとに fn(slice) を並列実行(キャッシュに収まる大きさで回す)"""
    bl = _blocks(n, rows)
    if WORKERS == 1:
        for b in bl:
            fn(b)
    else:
        with ThreadPoolExecutor(WORKERS) as ex:
            list(ex.map(fn, bl))


# ---------------------------------------------------------------- タイル
class Tile:
    """size_m 四方の周期面。px は出力解像度、ss は内部の倍率(縮小時に縁が滑らかになる)"""

    def __init__(self, size_m, px=2048, ss=1, seed=0):
        self.px, self.ss, self.seed = px, ss, seed
        self.n = n = px * ss
        self.size = size_m * 1000.0
        self.p = self.size / n
        a = ((np.arange(n) + 0.5) * self.p).astype(F)
        self.x, self.y = a[None, :], a[:, None]

    def rng(self, k):
        return np.random.default_rng((self.seed, k))

    def zeros(self, v=0.0):
        return np.full((self.n, self.n), v, F)

    # ---- ノイズ
    def noise(self, lo, hi, beta=1.0, sx=1.0, sy=1.0, ang=0.0, seed=0):
        """波長 lo..hi mm の帯域ノイズ(平均0, 標準偏差1)。振幅 ~ f^-beta (1=各オクターブ同量, 2=なめらか)。
        sx, sy = 横・縦への引き伸ばし。ang = 引き伸ばし軸の回転(度)"""
        n, L = self.n, self.size
        c, s = math.cos(math.radians(ang)), math.sin(math.radians(ang))
        top = L / lo
        Kx = min(2048, int(math.ceil(top * math.hypot(c / sx, s / sy))) + 1)
        Ky = min(2048, int(math.ceil(top * math.hypot(s / sx, c / sy))) + 1)
        r = self.rng(seed)
        re = r.standard_normal((2 * Ky + 1, Kx + 1), dtype=F)
        im = r.standard_normal((2 * Ky + 1, Kx + 1), dtype=F)
        cx, cy = min(Kx, n // 2 - 1), min(Ky, n // 2 - 1)
        re, im = re[Ky - cy:Ky + cy + 1, :cx + 1], im[Ky - cy:Ky + cy + 1, :cx + 1]
        kx = np.arange(cx + 1, dtype=F)[None, :]
        ky = np.arange(-cy, cy + 1, dtype=F)[:, None]
        fa, fb = (kx * c + ky * s) * sx, (-kx * s + ky * c) * sy
        f = np.sqrt(fa * fa + fb * fb)
        f0 = L / hi
        w = sstep(f0 * 0.55, f0 * 1.05, f) * (1 - sstep(top * 0.8, top, f))
        w *= np.power(np.maximum(f, F(1e-3)), F(-beta))
        w[cy, 0] = 0
        sp = np.zeros((n, n // 2 + 1), np.complex64)
        z = (re + 1j * im) * w
        sp[:cy + 1, :cx + 1] = z[cy:]
        sp[n - cy:, :cx + 1] = z[:cy]
        o = sfft.irfft2(sp, s=(n, n), workers=WORKERS).astype(F, copy=False)
        o -= o.mean()
        o /= o.std() + 1e-12
        return o

    def uni(self, *a, **k):
        """0..1 に一様分布するノイズ。しきい値 = 面積率として使える"""
        return ndtr(self.noise(*a, **k)).astype(F)

    def line(self, lo, hi, beta=1.0, seed=0, m=None):
        """1次元の周期ノイズ (長さ n)"""
        n, L = self.n, self.size
        r = self.rng(seed)
        K = min(2048, int(L / lo) + 1)
        z = r.standard_normal(K + 1) + 1j * r.standard_normal(K + 1)
        k = np.arange(K + 1)
        w = np.where((k >= L / hi * 0.8) & (k > 0), np.maximum(k, 1e-3) ** (-beta), 0) * (1 - sstep(K * 0.8, K, k))
        sp = np.zeros(n // 2 + 1, complex)
        c = min(K, n // 2 - 1)
        sp[:c + 1] = (z * w)[:c + 1]
        o = np.fft.irfft(sp, n)
        return ((o - o.mean()) / (o.std() + 1e-12)).astype(F)

    # ---- 胞体 (Worley)
    def cells(self, cx, cy=None, jit=0.9, seed=0, x=None, y=None, edge=False, shift=0.0):
        """最近傍点までの距離 f1, f2 (mm, 横幅 cx 基準の等方尺度), 番号 id, 点への差 dx, dy。
        x, y に歪めた座標 (mm) を渡せる。edge=True で境界までの正確な距離 e も返す。shift = 奇数行のずらし(セル幅比)"""
        cy = cy or cx
        n, L = self.n, self.size
        nx, ny = max(3, round(L / cx)), max(3, round(L / cy))
        if shift:
            ny += ny % 2
        cw, ch = L / nx, L / ny
        asp = cw / ch
        r = self.rng(seed)
        rx = (0.5 + jit * (r.random((ny, nx)) - 0.5) + shift * (np.arange(ny)[:, None] % 2)).astype(F).ravel()
        ry = (0.5 + jit * (r.random((ny, nx)) - 0.5)).astype(F).ravel()
        X = self.x if x is None else x
        Y = self.y if y is None else y
        o = {k: np.empty((n, n), F) for k in ("f1", "f2", "dx", "dy")}
        o["id"] = np.empty((n, n), np.int32)
        if edge:
            o["e"] = np.empty((n, n), F)
        rng_j = (-1, 0, 1) if not shift else (-2, -1, 0, 1)

        def run(b):
            gx = np.broadcast_to((X if X.shape[0] == 1 else X[b]) / F(cw), (b.stop - b.start, n))
            gy = np.broadcast_to((Y if Y.shape[0] == 1 else Y[b]) / F(ch), (b.stop - b.start, n))
            ix, iy = np.floor(gx).astype(np.int32), np.floor(gy).astype(np.int32)
            fx, fy = gx - ix, gy - iy
            f1 = np.full(fx.shape, 1e9, F)
            f2 = np.full(fx.shape, 1e9, F)
            ID = np.zeros(fx.shape, np.int32)
            DX, DY = np.zeros(fx.shape, F), np.zeros(fx.shape, F)
            got = []
            for di in (-1, 0, 1):
                row = (iy + di) % ny * nx
                for dj in rng_j:
                    q = row + (ix + dj) % nx
                    ax = rx.take(q) + dj - fx
                    ay = (ry.take(q) + di - fy)
                    d = ax * ax + ay * ay
                    lt = d < f1
                    f2 = np.where(lt, f1, np.minimum(f2, d))
                    f1 = np.where(lt, d, f1)
                    ID = np.where(lt, q, ID)
                    DX = np.where(lt, ax, DX)
                    DY = np.where(lt, ay, DY)
                    if edge:
                        got.append((ax, ay))
            o["f1"][b] = np.sqrt(f1) * F(cw)
            o["f2"][b] = np.sqrt(f2) * F(cw)
            o["id"][b] = ID
            o["dx"][b] = DX * F(cw)
            o["dy"][b] = DY * F(ch)
            if edge:
                e = np.full(fx.shape, 1e9, F)
                for ax, ay in got:
                    ex, ey = ax - DX, ay - DY
                    l2 = ex * ex + ey * ey
                    m = l2 > 1e-9
                    t = ((ax + DX) * ex + (ay + DY) * ey) * F(0.5) / np.sqrt(np.maximum(l2, F(1e-9)))
                    e = np.where(m, np.minimum(e, t), e)
                o["e"][b] = e * F(cw)

        par(run, n, 128)
        o["n"] = nx * ny
        o["asp"] = asp
        return o

    def rnd(self, cell, seed=0):
        """胞体ごとの一様乱数 0..1"""
        return self.rng(seed).random(cell["n"], dtype=F)[cell["id"]]

    # ---- 標本化とフィルター
    def sample(self, img, x, y, order=1):
        """img を座標 (mm) で周期参照する"""
        n = self.n
        x, y = np.broadcast_arrays(x, y)
        if order > 1:
            img = ndi.spline_filter(img, order, output=F, mode="grid-wrap")
        out = np.empty(x.shape, F)

        def run(b):
            c = np.stack([y[b] / F(self.p) - F(0.5), x[b] / F(self.p) - F(0.5)])
            ndi.map_coordinates(img, c, output=out[b], order=order, mode="grid-wrap", prefilter=False)

        par(run, x.shape[0], 256)
        return out

    def warp(self, img, dx=0.0, dy=0.0, order=1):
        return self.sample(img, self.x + dx, self.y + dy, order)

    def blur(self, img, mm, my=None):
        """ガウスぼかし。mm = 横の標準偏差, my = 縦"""
        sx, sy = mm / self.p, (mm if my is None else my) / self.p
        if max(sx, sy) <= 6:
            return ndi.gaussian_filter(img, (sy, sx), mode="wrap", truncate=3.0)
        n = self.n
        fx = np.fft.rfftfreq(n).astype(F)[None, :]
        fy = np.fft.fftfreq(n).astype(F)[:, None]
        k = np.exp(-2 * np.pi ** 2 * ((fx * sx) ** 2 + (fy * sy) ** 2)).astype(F)
        return sfft.irfft2(sfft.rfft2(img, workers=WORKERS) * k, s=(n, n), workers=WORKERS).astype(F, copy=False)

    def hump(self, h, mm, gain):
        """凸(+)凹(-)の強さ -1..1。mm = 見る大きさ、gain = 1mm あたりの感度"""
        return np.tanh((h - self.blur(h, mm)) * F(gain))

    def streak(self, src, length, wob=0.0, seed=0, vary=0.0, up=False):
        """src から下 (-V) へ垂れる筋。length = 減衰長 mm, wob = 横揺れの傾き, vary = 列ごとの長さのむら"""
        n = self.n
        s = src[::-1] if up else src
        k = np.full(n, math.exp(-self.p / length), F)
        if vary:
            k = np.exp(-self.p / (length * np.exp(vary * self.line(4, 60, 0.5, seed + 1)))).astype(F)
        drift = self.line(30, 500, 1.2, seed + 2) * wob if wob else np.zeros(n, F)
        out = np.empty_like(src)
        a = np.zeros(n, F)
        idx = np.arange(n)
        acc = 0.0
        for lap in range(2):
            for i in range(n):
                acc += float(drift[i])
                j = int(round(acc))
                if j:
                    a = a[(idx - j) % n]
                    acc -= j
                a = np.maximum(a * k, s[i])
                if lap:
                    out[i] = a
        return out[::-1] if up else out

    def grad(self, h):
        """勾配 (mm/mm): 右, 下"""
        q = F(0.5 / self.p)
        gx, gy = np.empty_like(h), np.empty_like(h)
        gx[:, 1:-1] = (h[:, 2:] - h[:, :-2]) * q
        gx[:, 0] = (h[:, 1] - h[:, -1]) * q
        gx[:, -1] = (h[:, 0] - h[:, -2]) * q
        gy[1:-1] = (h[2:] - h[:-2]) * q
        gy[0] = (h[1] - h[-1]) * q
        gy[-1] = (h[0] - h[-2]) * q
        return gx, gy

    def normal(self, h, gain=1.0, smax=2.6):
        """DirectX 規約の法線 (n, n, 3)。y は画像の下向きが正"""
        gx, gy = self.grad(h)
        gx *= F(-gain)
        gy *= F(-gain)
        k = 1 / np.sqrt(1 + (gx * gx + gy * gy) / F(smax * smax))   # 急な縁を寝かせて破綻を防ぐ
        gx *= k
        gy *= k
        z = 1 / np.sqrt(1 + gx * gx + gy * gy)
        return np.stack([gx * z, gy * z, z], -1)

    def ao(self, h, radius=40.0, dirs=12, steps=8, gain=1.0, bias=0.02):
        """高さ場の地平線 AO。radius mm まで見る"""
        n, p = self.n, self.p
        pad = int(math.ceil(radius / p)) + 2
        hp = np.pad(h, pad, mode="wrap")
        d = np.unique(np.round(np.geomspace(1.5, radius / p, steps), 2))
        off = []
        for k in range(dirs):
            t = 2 * math.pi * (k + 0.35) / dirs
            off.append([(int(round(math.sin(t) * r)), int(round(math.cos(t) * r))) for r in d])
        out = np.empty((n, n), F)

        def run(b):
            m = b.stop - b.start
            h0 = hp[pad + b.start:pad + b.stop, pad:pad + n]
            acc = np.zeros((m, n), F)
            for o in off:
                t = np.zeros((m, n), F)
                for oy, ox in o:
                    if oy == 0 and ox == 0:
                        continue
                    q = hp[pad + b.start + oy:pad + b.stop + oy, pad + ox:pad + n + ox] - h0
                    q *= F(gain / (math.hypot(oy, ox) * p))
                    np.maximum(t, q, out=t)
                t = np.maximum(t - F(bias), 0)
                acc += 1 / (1 + t * t)
            out[b] = acc / dirs

        par(run, n, 128)
        return out

    # ---- 局所スタンプ
    def win(self, cx, cy, rx, ry=None):
        """中心と半径 (mm) から (添字, 局所x, 局所y, 範囲)。端では折り返す"""
        ry = rx if ry is None else ry
        n, p = self.n, self.p
        c0, c1 = int(math.floor((cx - rx) / p)), int(math.ceil((cx + rx) / p)) + 1
        r0, r1 = int(math.floor((cy - ry) / p)), int(math.ceil((cy + ry) / p)) + 1
        xl = ((np.arange(c0, c1) + 0.5) * p - cx).astype(F)[None, :]
        yl = ((np.arange(r0, r1) + 0.5) * p - cy).astype(F)[:, None]
        if c0 >= 0 and r0 >= 0 and c1 <= n and r1 <= n:
            return (slice(r0, r1), slice(c0, c1)), xl, yl, (r0, r1, c0, c1)
        return np.ix_(np.arange(r0, r1) % n, np.arange(c0, c1) % n), xl, yl, (r0, r1, c0, c1)

    def off(self, img, w, dx, dy):
        """win の範囲 w を (dx, dy) mm ずらした場所の img。部品ごとに別の柄を割り当てる"""
        n = self.n
        ox, oy = int(dx / self.p), int(dy / self.p)
        return img[np.ix_(np.arange(w[0] + oy, w[1] + oy) % n, np.arange(w[2] + ox, w[3] + ox) % n)]

    def pick(self, w, count, seed=0):
        """重み画像 w に比例して count 個の位置 (mm) を選ぶ"""
        r = self.rng(seed)
        k = max(1, self.n // 512)
        m = w[:self.n // k * k, :self.n // k * k].reshape(self.n // k, k, self.n // k, k).mean((1, 3)).astype(np.float64)
        c = np.cumsum(m.ravel())
        i = np.searchsorted(c, r.random(count) * c[-1])
        i = np.minimum(i, m.size - 1)
        q = self.p * k
        return ((i % m.shape[1] + r.random(count)) * q), ((i // m.shape[1] + r.random(count)) * q)

    def blob(self, ang, rng, rough=0.25, lobes=9, fall=1.0):
        """角度配列に対する不規則な輪郭の倍率 (平均1)"""
        o = np.ones_like(ang)
        for k in range(2, lobes):
            o += F(rough * rng.normal() / k ** fall) * np.cos(ang * k + F(rng.random() * 6.283))
        return np.maximum(o, F(0.25))

    # ---- 細い線の群れ(草・繊維・ひげ根)
    def strokes(self, X, Y, Z, W, cross=5, crown=0.35, batch=2500):
        """折れ線の束を Z バッファへ描く。X, Y, Z, W は (本数, 点数) の mm (W = 半幅)。
        返り値: z (無い所は -1e9), id, t (根元0→先1), s (横 -1..1)"""
        n, p = self.n, self.p
        z = np.full(n * n, -1e9, F)
        ID = np.full(n * n, -1, np.int32)
        T = np.zeros(n * n, F)
        S = np.zeros(n * n, F)
        M, K = X.shape
        tt = np.linspace(0, 1, K, dtype=F)
        sc = np.linspace(-1, 1, cross, dtype=F) * F(0.97)
        dx, dy = np.gradient(X, axis=1), np.gradient(Y, axis=1)
        ln = np.sqrt(dx * dx + dy * dy) + 1e-9
        nx, ny = -dy / ln, dx / ln
        for a in range(0, M, batch):
            b = slice(a, min(M, a + batch))
            w = W[b][..., None]
            px = X[b][..., None] + nx[b][..., None] * w * sc
            py = Y[b][..., None] + ny[b][..., None] * w * sc
            pz = Z[b][..., None] + w * F(crown) * (1 - sc * sc)
            ix = np.floor(px / p).astype(np.int64) % n
            iy = np.floor(py / p).astype(np.int64) % n
            q = (iy * n + ix).ravel()
            pz = np.broadcast_to(pz, px.shape).ravel().astype(F)
            o = np.argsort(pz, kind="stable")
            q, pz = q[o], pz[o]
            ok = pz > z[q]
            q, pz, o = q[ok], pz[ok], o[ok]
            z[q] = pz
            ii, kk, cc = np.unravel_index(o, px.shape)
            ID[q] = ii + a
            T[q] = tt[kk]
            S[q] = sc[cc]
        r = (n, n)
        return z.reshape(r), ID.reshape(r), T.reshape(r), S.reshape(r)


# ---------------------------------------------------------------- 層の重ね塗り
class Surf:
    """高さ h (mm)・色 c・粗さ r・金属 m をまとめて重ねる"""

    def __init__(self, T, color=(0.5, 0.5, 0.5), rough=0.7, metal=0.0):
        n = T.n
        self.T = T
        self.h = T.zeros()
        self.c = np.empty((n, n, 3), F)
        self.c[:] = np.asarray(color, F)
        self.r = T.zeros(rough) if np.isscalar(rough) else rough.astype(F)
        self.m = T.zeros(metal)

    def put(self, mask, color=None, rough=None, metal=None):
        """mask (0..1) の濃さで色・粗さ・金属を上書きする"""
        mask = np.clip(mask, 0, 1).astype(F, copy=False)
        if color is not None:
            arr = isinstance(color, np.ndarray) and color.ndim == 3
            for k in range(3):
                q = color[..., k] if arr else F(color[k])
                self.c[..., k] += (q - self.c[..., k]) * mask
        if rough is not None:
            self.r += (rough - self.r) * mask
        if metal is not None:
            self.m += (metal - self.m) * mask
        return self

    def mul(self, mask, k):
        """mask の所だけ色を k 倍 (数値か色)"""
        k = np.broadcast_to(np.asarray(k, F), (3,))
        for i in range(3):
            self.c[..., i] *= 1 + mask * (k[i] - 1)
        return self

    def gain(self, f):
        """明るさを画素ごとの倍率 f で変える"""
        for i in range(3):
            self.c[..., i] *= f
        return self


# ---------------------------------------------------------------- 書き出し
def _down(a, k):
    if k == 1:
        return a
    n = a.shape[0] // k
    return a.reshape(n, k, n, k, *a.shape[2:]).mean((1, 3), dtype=np.float32)


def finish(T, S, nrm_gain=1.0, ao_radius=40.0, ao_gain=1.0, ao_pow=1.0, extra_ao=None, dirs=12, steps=8,
           rough_lim=(0.04, 1.0), fine=None):
    """Surf から出力解像度の {bc, n, orm} (いずれも 0..1 の float, bc はリニア) を作る。
    fine = 法線だけに足す細部の高さ"""
    nr = _down(T.normal(S.h if fine is None else S.h + fine, nrm_gain), T.ss)
    nr /= np.sqrt((nr * nr).sum(-1, keepdims=True))
    ao = T.ao(S.h, ao_radius, dirs, steps, ao_gain)
    if extra_ao is not None:
        ao *= extra_ao
    if ao_pow != 1.0:
        ao = np.power(ao, F(ao_pow))
    orm = np.stack([_down(np.clip(ao, 0, 1), T.ss), _down(np.clip(S.r, *rough_lim), T.ss), _down(np.clip(S.m, 0, 1), T.ss)], -1)
    return {"bc": np.clip(_down(S.c, T.ss), 0, 1), "n": nr, "orm": orm}


def to8(x, seed=0):
    """三角分布ディザーつき 8bit 化(滑らかな面の縞を防ぐ)"""
    r = np.random.default_rng(seed)
    d = r.random(x.shape, F) - r.random(x.shape, F)
    return np.clip(np.floor(x * 255 + 0.5 + d * 0.5), 0, 255).astype(np.uint8)


def write(name, m, out=None, only=("BC", "N", "ORM")):
    out = Path(out or TEX)
    out.mkdir(parents=True, exist_ok=True)
    files = []
    src = {"BC": lambda: enc(m["bc"]), "N": lambda: m["n"] * 0.5 + 0.5, "ORM": lambda: m["orm"]}
    for tag in only:
        f = out / f"T_{name}_{tag}.jpg"
        Image.fromarray(to8(src[tag](), 7)).save(f, quality=95, subsampling=0)
        files.append(f)
    return files


def read(name, src=None, only=("BC", "N", "ORM")):
    """書き出した JPG を読み戻す(圧縮後の見えで判断するため)"""
    src = Path(src or TEX)
    a = {}
    for tag in only:
        a[tag] = np.asarray(Image.open(src / f"T_{name}_{tag}.jpg").convert("RGB"), F) / 255
    m = {}
    if "BC" in a:
        m["bc"] = dec(a["BC"])
    if "N" in a:
        n = a["N"] * 2 - 1
        m["n"] = n / np.sqrt((n * n).sum(-1, keepdims=True) + 1e-9)
    if "ORM" in a:
        m["orm"] = a["ORM"]
    return m


def seam(img):
    """継ぎ目の段差 / 内部の隣接差 (1 前後なら継ぎ目なし)。(横, 縦)"""
    a = img.astype(F)
    dx = np.abs(np.diff(a, axis=1)).mean((0, 2) if a.ndim == 3 else 0)
    dy = np.abs(np.diff(a, axis=0)).mean((1, 2) if a.ndim == 3 else 1)
    ex, ey = np.abs(a[:, 0] - a[:, -1]).mean(), np.abs(a[0] - a[-1]).mean()
    return float(ex / (dx.mean() + 1e-9)), float(ey / (dy.mean() + 1e-9)), \
        float((ex - dx.mean()) / (dx.std() + 1e-9)), float((ey - dy.mean()) / (dy.std() + 1e-9))


# ---------------------------------------------------------------- 早見(Blender を使わない簡易照明)
def relight(m, az=215.0, el=24.0, sun=(3.3, 2.75, 2.0), sky=(0.55, 0.63, 0.78), tilt=35.0, tint=(1, 1, 1), expo=1.0):
    """平らに置いた面を低い太陽で照らした見え。az = 光の来る向き(画像上で右から反時計回り, 度), tilt = 視線の傾き"""
    bc, n, orm = m["bc"] * np.asarray(tint, F), m["n"], m["orm"]
    e, a = math.radians(el), math.radians(az)
    L = np.array([math.cos(a) * math.cos(e), -math.sin(a) * math.cos(e), math.sin(e)], F)
    V = np.array([0, math.sin(math.radians(tilt)), math.cos(math.radians(tilt))], F)
    Hh = (L + V) / np.linalg.norm(L + V)
    nl = np.clip(n @ L, 0, 1)
    nv = np.clip(n @ V, 0.05, 1)
    nh = np.clip(n @ Hh, 0, 1)
    ao, ro, me = orm[..., 0], np.clip(orm[..., 1], 0.05, 1), orm[..., 2]
    a2 = ro ** 4
    D = a2 / (np.pi * (nh * nh * (a2 - 1) + 1) ** 2)
    k = (ro + 1) ** 2 / 8
    G = 1 / ((nl * (1 - k) + k) * (nv * (1 - k) + k) * 4)
    vh = float(V @ Hh)
    out = np.empty_like(bc)
    up = np.clip(n[..., 2] * 0.5 + 0.5, 0, 1)
    dark = lerp(F(0.35), F(1.0), ao)
    for i in range(3):
        c = bc[..., i] * dark
        f0 = 0.04 * (1 - me) + c * me
        fr = f0 + (1 - f0) * (1 - vh) ** 5
        fe = f0 + (np.maximum(1 - ro, f0) - f0) * (1 - nv) ** 5
        dif = c * (1 - me)
        out[..., i] = (dif / np.pi + D * G * fr) * nl * sun[i] * 1.6 + (dif * up + fe * 0.8) * ao * sky[i] * 0.55
    return tone(out * expo)


def tone(x):
    """AgX 風の軽い肩つきトーンカーブ"""
    x = np.maximum(x, 0) * 1.25
    y = x * (2.51 * x + 0.03) / (x * (2.43 * x + 0.59) + 0.14)
    return enc(np.clip(y, 0, 1))


def pic(a):
    return Image.fromarray(np.clip(a * 255 + 0.5, 0, 255).astype(np.uint8))


def look(name, m, crop=(0.35, 0.35), out=None, tint=(1, 1, 1), az=215.0, el=24.0, zoom=2, expo=1.0, w=1400):
    """早見シート: 上段 = 2x2 タイル照明 / 色 / 法線 / ORM、下段 = 等倍の寄り"""
    n = m["bc"].shape[0]
    q = w // 2
    li = relight(m, az, el, tint=tint, expo=expo)
    lit = pic(li)
    big = Image.new("RGB", (2 * n, 2 * n))
    for i in range(2):
        for j in range(2):
            big.paste(lit, (i * n, j * n))
    sh = Image.new("RGB", (w, q * 2), (18, 18, 20))
    sh.paste(big.resize((q, q), Image.LANCZOS), (0, 0))
    h = q // 2
    sh.paste(pic(enc(m["bc"])).resize((h, h), Image.LANCZOS), (q, 0))
    sh.paste(pic(m["n"] * 0.5 + 0.5).resize((h, h), Image.LANCZOS), (q + h, 0))
    for k in range(3):
        sh.paste(pic(m["orm"][..., k]).resize((h // 2, h // 2), Image.LANCZOS), (q + (k % 2) * h // 2, h + (k // 2) * h // 2))
    c = h // zoom
    x0, y0 = int(crop[0] * n), int(crop[1] * n)
    pb = pic(enc(np.roll(m["bc"], (-y0, -x0), (0, 1))[:c, :c]))
    sh.paste(pb.resize((h, h), Image.BICUBIC), (q + h, h))
    c = q // zoom
    for k, (ox, oy) in enumerate(((0, 0), (0.43, 0.37))):
        x0, y0 = int((crop[0] + ox) % 1 * n), int((crop[1] + oy) % 1 * n)
        cr = pic(np.roll(li, (-y0, -x0), (0, 1))[:c, :c])
        sh.paste(cr.resize((q, q), Image.BICUBIC), (k * q, q))
    p = Path(out or PREVIEW) / f"look_{name}.png"
    p.parent.mkdir(parents=True, exist_ok=True)
    sh.save(p)
    return p
