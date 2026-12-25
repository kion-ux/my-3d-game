"""継ぎ目なしテクスチャ用ヘルパ (numpy / scipy のみ)

・長さはすべて mm。高さ場 h も mm (+ が手前)。画像の行は下向き = 壁では重力方向
・ノイズは周期スペクトル合成かハッシュ格子なので、端は数式上つながる
・解像度を変えても模様は同じ(スペクトルは REF 基準で作り、低い側だけ使う)
"""
import os
import zlib
from concurrent.futures import ThreadPoolExecutor

import numpy as np
from scipy import fft as sfft
from scipy import ndimage as ndi
from scipy.special import ndtr

THREADS = int(os.environ.get("TW_THREADS", "2"))
REF = 2048
F = np.float32
_POOL = ThreadPoolExecutor(max_workers=THREADS)
_TAB = np.random.default_rng(20260).random((6, 1 << 16)).astype(F)


# ---------------------------------------------------------------- 小道具
def ss(a, b, x):
    """smoothstep。a > b なら下り坂"""
    w = b - a
    if isinstance(w, np.ndarray):
        w = np.where(np.abs(w) < 1e-6, F(1e-6), w)
    t = np.clip((x - a) / w, 0.0, 1.0)
    return (t * t * (3.0 - 2.0 * t)).astype(F) if isinstance(t, np.ndarray) else t * t * (3 - 2 * t)


def lerp(a, b, t):
    return a + (b - a) * t


def smax(a, b, k):
    """角を k (mm) だけ馴染ませた max"""
    d = a - b
    return 0.5 * (a + b + np.sqrt(d * d + k * k))


def smin(a, b, k):
    d = a - b
    return 0.5 * (a + b - np.sqrt(d * d + k * k))


def mix(col, c2, m):
    """リニア色 col (n,n,3) を c2 へマスク m で寄せる"""
    m = m[..., None] if m.ndim == 2 else m
    c2 = np.asarray(c2, F)
    return col + (c2 - col) * m


def lum(c):
    return c[..., 0] * 0.2126 + c[..., 1] * 0.7152 + c[..., 2] * 0.0722


def srgb(x):
    x = np.clip(x, 0.0, 1.0)
    return np.where(x <= 0.0031308, x * 12.92, 1.055 * np.power(np.maximum(x, 1e-8), 1 / 2.4) - 0.055).astype(F)


def _hash(a, b, c):
    h = a.astype(np.uint32) * np.uint32(374761393)
    h += b.astype(np.uint32) * np.uint32(668265263)
    h += c
    h ^= h >> np.uint32(13)
    h *= np.uint32(1274126177)
    h ^= h >> np.uint32(16)
    return h


def _rows(fn, n, step=64):
    """行ブロックごとに並列実行して縦に連結する"""
    parts = list(_POOL.map(lambda r: fn(slice(r, min(r + step, n))), range(0, n, step)))
    if isinstance(parts[0], tuple):
        return tuple(np.concatenate(p, 0) for p in zip(*parts))
    return np.concatenate(parts, 0)


class Tile:
    """1 枚のタイル。size_m = 実寸の一辺"""

    def __init__(self, size_m, n=REF, seed=1):
        self.n, self.S, self.seed = n, size_m * 1000.0, seed
        self.px = self.S / n
        c = (np.arange(n, dtype=F) + 0.5) * F(self.px)
        self.X, self.Y = np.meshgrid(c, c)
        self._fx = (sfft.rfftfreq(n, 1.0 / n) / self.S).astype(F)[None, :]
        self._fy = (sfft.fftfreq(n, 1.0 / n) / self.S).astype(F)[:, None]
        self._fr = np.sqrt(self._fx ** 2 + self._fy ** 2)

    # ------------------------------------------------------------ 乱数
    def rng(self, key):
        return np.random.default_rng([self.seed, zlib.crc32(str(key).encode())])

    def _white(self, key):
        r = self.rng(key)
        w = r.standard_normal((REF, REF // 2 + 1, 2), dtype=F)
        w = w[..., 0] + 1j * w[..., 1]
        if self.n != REF:
            h = self.n // 2
            w = np.concatenate([w[:h], w[-h:]], 0)[:, :h + 1]
        w[:, -1] = 0
        w[self.n // 2] = 0
        w[0, 0] = 0
        return w

    def _synth(self, key, amp):
        a = sfft.irfft2(self._white(key) * amp, s=(self.n, self.n), workers=THREADS).astype(F)
        return a / max(float(a.std()), 1e-12)

    def _warpf(self, ax, ang):
        """異方性: ang 方向(度, 画像座標)へ ax 倍引き伸ばした周波数の大きさ"""
        if ax == 1.0:
            return self._fr
        t = np.deg2rad(ang)
        a = self._fx * np.cos(t) + self._fy * np.sin(t)
        b = -self._fx * np.sin(t) + self._fy * np.cos(t)
        return np.sqrt((a * ax) ** 2 + b ** 2)

    def fbm(self, key, wl, H=0.8, lo=0.0, ax=1.0, ang=0.0):
        """最大波長 wl (mm) の fBm。wl より長い成分は切るのでタイル規模の斑が出ない。平均0 分散1"""
        f = self._warpf(ax, ang)
        f0 = 1.0 / wl
        q = np.maximum(f, 1e-9) / f0
        amp = q ** (-(1.0 + H)) * (1.0 - np.exp(-(q ** 4)))
        if lo > 0:
            amp = amp * np.exp(-((f * lo) ** 2) * 1.2)
        return self._synth(key, amp)

    def band(self, key, wl, bw=0.45, ax=1.0, ang=0.0):
        """波長 wl 付近だけの帯域ノイズ (bw = オクターブ幅)"""
        f = self._warpf(ax, ang)
        q = np.log2(np.maximum(f, 1e-9) * wl) / bw
        return self._synth(key, np.exp(-0.5 * q * q) * np.maximum(f, 1e-9) ** -0.5)

    def u(self, g):
        """正規場 → 一様分布 0..1 (しきい値がそのまま面積率になる)"""
        return ndtr(g).astype(F)

    # ------------------------------------------------------------ 画像処理
    def blur(self, a, sigma):
        """ガウスぼかし (mm)。周期境界"""
        if sigma <= 0:
            return a
        if sigma / self.px < 3.0:
            return ndi.gaussian_filter(a, sigma / self.px, mode="wrap", truncate=3.5)
        g = np.exp(-2.0 * (np.pi * sigma * self._fr) ** 2)
        return sfft.irfft2(sfft.rfft2(a, workers=THREADS) * g, s=a.shape, workers=THREADS).astype(F)

    def warp(self, a, dx, dy, order=1):
        """a を (dx,dy) mm だけずらした位置から読む"""
        n = self.n
        x = self.X / self.px - 0.5 + dx / self.px
        y = self.Y / self.px - 0.5 + dy / self.px
        if order > 1:
            return ndi.map_coordinates(a, [y, x], order=order, mode="grid-wrap").astype(F)
        x0, y0 = np.floor(x), np.floor(y)
        fx, fy = (x - x0).astype(F), (y - y0).astype(F)
        x0, y0 = x0.astype(np.int32) % n, y0.astype(np.int32) % n
        x1, y1 = (x0 + 1) % n, (y0 + 1) % n
        if a.ndim == 3:
            fx, fy = fx[..., None], fy[..., None]
        return (a[y0, x0] * (1 - fx) * (1 - fy) + a[y0, x1] * fx * (1 - fy)
                + a[y1, x0] * (1 - fx) * fy + a[y1, x1] * fx * fy).astype(F)

    def grad(self, h):
        """dh/dx, dh/dy (無次元の勾配)。4 次精度で細部を残す"""
        k = np.array([1, -8, 0, 8, -1], F) / F(12 * self.px)
        gx = ndi.correlate1d(h, k, axis=1, mode="wrap")
        gy = ndi.correlate1d(h, k, axis=0, mode="wrap")
        return gx, gy

    def normal(self, h, smax_=3.0):
        """DirectX 規約 (G = 下向き) の法線 0..1。極端な傾きだけ圧縮する"""
        gx, gy = self.grad(h)
        s2 = gx * gx + gy * gy
        k = 1.0 / np.sqrt(1.0 + s2 / (smax_ * smax_))
        gx, gy = gx * k, gy * k
        L = 1.0 / np.sqrt(gx * gx + gy * gy + 1.0)
        return np.stack([-gx * L, -gy * L, L], -1) * 0.5 + 0.5

    def hbao(self, h, radius, dirs=10, steps=9, k=1.0):
        """高さ場の遮蔽 (余弦重み)。1 = 開放"""
        px = self.px
        rs = np.unique(np.round(np.geomspace(1.0, max(radius / px, 2.0), steps)).astype(int))
        tot = np.zeros_like(h)
        for i in range(dirs):
            t = 2 * np.pi * (i + 0.5) / dirs
            best = np.zeros_like(h)
            last = None
            for r in rs:
                o = (int(round(np.sin(t) * r)), int(round(np.cos(t) * r)))
                if o == last or o == (0, 0):
                    continue
                last = o
                d = np.hypot(*o) * px
                fall = 1.0 - (d / (radius * 1.15)) ** 2
                s = (np.roll(h, (-o[0], -o[1]), (0, 1)) - h) * F(max(fall, 0.05) / d * k)
                np.maximum(best, s, out=best)
            tot += 1.0 / (1.0 + best * best)
        return tot / dirs

    def edt(self, mask):
        """mask 内の各画素から最寄りの外側までの距離 (mm)。周期境界"""
        n = self.n
        p = n // 4
        m = np.pad(mask, p, mode="wrap")
        return (ndi.distance_transform_edt(m)[p:p + n, p:p + n] * self.px).astype(F)

    # ------------------------------------------------------------ セル系
    def cells(self, pitch, seed=0, jit=0.9, key=None, uv=None, wx=None, wy=None, want=("f1", "f2", "id")):
        """ハッシュ格子のワーリーノイズ。pitch = セル寸法 mm か (横, 縦)。
        uv を渡すとその局所座標 (mm) で評価し、key (整数配列: 石の番号など) ごとに模様を変える。
        渡さなければタイル全体で周期化する。返り値は want の順:
        f1,f2 = 最寄り/次点の距離 (mm) / id = セル乱数 0..1 / id2 = 別の乱数 / dx,dy = 中心からの変位 (mm)"""
        pu, pv = pitch if isinstance(pitch, (tuple, list)) else (pitch, pitch)
        per = None
        if uv is None:
            U, V = self.X, self.Y
            mu, mv = max(1, round(self.S / pu)), max(1, round(self.S / pv))
            pu, pv, per = self.S / mu, self.S / mv, (mu, mv)
        else:
            U, V = uv
        sd = np.uint32((seed * 2654435761 + 97) & 0xFFFFFFFF)

        def run(sl):
            u, v = U[sl], V[sl]
            if wx is not None:
                u = u + wx[sl]
            if wy is not None:
                v = v + wy[sl]
            u, v = u / F(pu), v / F(pv)
            iu, iv = np.floor(u), np.floor(v)
            fu, fv = u - iu, v - iv
            iu, iv = iu.astype(np.int32), iv.astype(np.int32)
            kk = sd if key is None else sd + key[sl].astype(np.uint32) * np.uint32(2246822519)
            b1 = np.full(u.shape, 1e9, F)
            b2 = np.full(u.shape, 1e9, F)
            hid = np.zeros(u.shape, np.uint32)
            bx = np.zeros(u.shape, F)
            by = np.zeros(u.shape, F)
            for dv in (-1, 0, 1):
                for du in (-1, 0, 1):
                    cu, cv = iu + du, iv + dv
                    if per:
                        cu, cv = cu % per[0], cv % per[1]
                    h = _hash(cu, cv, kk)
                    lo = h & np.uint32(0xFFFF)
                    x = (du + F(0.5) + (_TAB[0][lo] - F(0.5)) * F(jit) - fu) * F(pu)
                    y = (dv + F(0.5) + (_TAB[1][lo] - F(0.5)) * F(jit) - fv) * F(pv)
                    d = x * x + y * y
                    m = d < b1
                    b2 = np.where(m, b1, np.minimum(b2, d))
                    b1 = np.where(m, d, b1)
                    hid = np.where(m, h, hid)
                    bx = np.where(m, -x, bx)
                    by = np.where(m, -y, by)
            lo = hid & np.uint32(0xFFFF)
            o = {"f1": lambda: np.sqrt(b1), "f2": lambda: np.sqrt(b2), "id": lambda: _TAB[2][lo],
                 "id2": lambda: _TAB[3][lo], "dx": lambda: bx, "dy": lambda: by, "id3": lambda: _TAB[4][lo]}
            return tuple(o[w]() for w in want)

        r = _rows(run, self.n)
        return r if len(want) > 1 else r[0]

    def scars(self, pitch, seed=0, jit=0.9, key=None, uv=None, wx=None, wy=None, curv=1.0, tilt=0.3, amp=0.5, ring=1):
        """欠き取り痕の重なり: 各セルが傾いた放物面の凹みを持ち、最小値を採る。
        凹面どうしの境に鋭い稜が残り、ノミ痕や割れ肌になる。値は無次元 (深さの単位は呼び手が掛ける)。
        curv を小さく tilt を大きくすると平らな割れ面になる(その時は ring=2 で近傍を広げる)"""
        pu, pv = pitch if isinstance(pitch, (tuple, list)) else (pitch, pitch)
        per = None
        if uv is None:
            U, V = self.X, self.Y
            mu, mv = max(1, round(self.S / pu)), max(1, round(self.S / pv))
            pu, pv, per = self.S / mu, self.S / mv, (mu, mv)
        else:
            U, V = uv
        sd = np.uint32((seed * 2654435761 + 1013) & 0xFFFFFFFF)

        def run(sl):
            u, v = U[sl], V[sl]
            if wx is not None:
                u = u + wx[sl]
            if wy is not None:
                v = v + wy[sl]
            u, v = u / F(pu), v / F(pv)
            iu, iv = np.floor(u), np.floor(v)
            fu, fv = u - iu, v - iv
            iu, iv = iu.astype(np.int32), iv.astype(np.int32)
            kk = sd if key is None else sd + key[sl].astype(np.uint32) * np.uint32(2246822519)
            best = np.full(u.shape, 1e9, F)
            for dv in range(-ring, ring + 1):
                for du in range(-ring, ring + 1):
                    cu, cv = iu + du, iv + dv
                    if per:
                        cu, cv = cu % per[0], cv % per[1]
                    lo = _hash(cu, cv, kk) & np.uint32(0xFFFF)
                    x = du + F(0.5) + (_TAB[0][lo] - F(0.5)) * F(jit) - fu
                    y = dv + F(0.5) + (_TAB[1][lo] - F(0.5)) * F(jit) - fv
                    z = _TAB[2][lo] * F(amp) + ((_TAB[3][lo] - F(0.5)) * x + (_TAB[4][lo] - F(0.5)) * y) * F(2 * tilt)
                    z += (x * x + y * y) * F(curv)
                    np.minimum(best, z, out=best)
            return best

        return _rows(run, self.n)

    # ------------------------------------------------------------ 流れ
    def flow(self, src, decay, h=None, steer=0.0, spread=0.02, loops=3):
        """水を上から下へ流して残留量を積む(解像度に依らない)。src = 1mm あたりの供給、decay = 減衰長 mm (数値か配列)、
        spread = 1mm 流れるごとに増える横方向の分散 (mm^2)。h を渡すと低い側へ寄りながら流れ、筋にまとまる"""
        n = self.n
        k = np.exp(-self.px / np.maximum(decay, 1e-3)).astype(F) if isinstance(decay, np.ndarray) else F(np.exp(-self.px / decay))
        src = src * F(self.px)
        s = None
        if h is not None and steer > 0:
            gx = ndi.correlate1d(self.blur(h, 3.0), np.array([-0.5, 0, 0.5], F) / F(self.px), axis=1, mode="wrap")
            s = np.clip(-gx * steer, -0.48, 0.48).astype(F)
            sr, sl = np.maximum(s, 0), np.maximum(-s, 0)
        # 広がりが大きい時は 1 行あたりの上限を超えないよう核を広げる
        sp = spread / (2 * self.px)
        hop = max(1, int(np.ceil(np.sqrt(sp / 0.25))))
        sp = sp / (hop * hop)
        row = np.zeros(n, F)
        out = np.empty_like(src)
        a, b = F(1 - 2 * sp), F(sp)
        for _ in range(loops):
            for r in range(n):
                if s is not None:
                    R, L = row * sr[r], row * sl[r]
                    row = row - R - L
                    row[1:] += R[:-1]
                    row[0] += R[-1]
                    row[:-1] += L[1:]
                    row[-1] += L[0]
                if sp > 1e-6:
                    row = row * a + (np.roll(row, hop) + np.roll(row, -hop)) * b
                row = row * (k[r] if isinstance(k, np.ndarray) else k) + src[r]
                out[r] = row
        return out

    # ------------------------------------------------------------ 局所描画
    def window(self, cx, cy, rx, ry=None):
        """(cx,cy) mm を中心とする窓。返り値 = 周期添字, 中心からの X, Y (mm)"""
        ry = rx if ry is None else ry
        c0, c1 = int(np.floor((cx - rx) / self.px)), int(np.ceil((cx + rx) / self.px)) + 1
        r0, r1 = int(np.floor((cy - ry) / self.px)), int(np.ceil((cy + ry) / self.px)) + 1
        c1, r1 = min(c1, c0 + self.n), min(r1, r0 + self.n)
        c, r = np.arange(c0, c1), np.arange(r0, r1)
        X = ((c + 0.5) * self.px - cx).astype(F)[None, :]
        Y = ((r + 0.5) * self.px - cy).astype(F)[:, None]
        return np.ix_(r % self.n, c % self.n), X, Y

    def polyline(self, pts, reach, width=None):
        """折れ線への距離場 (mm)。reach より遠い所は reach。width があれば (距離, 幅) を返す"""
        d = np.full((self.n, self.n), reach, F)
        w = np.zeros((self.n, self.n), F) if width is not None else None
        for i in range(len(pts) - 1):
            (x0, y0), (x1, y1) = pts[i], pts[i + 1]
            cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
            ix, X, Y = self.window(cx, cy, abs(x1 - x0) / 2 + reach, abs(y1 - y0) / 2 + reach)
            ax, ay = x0 - cx, y0 - cy
            ex, ey = x1 - x0, y1 - y0
            L2 = max(ex * ex + ey * ey, 1e-9)
            t = np.clip(((X - ax) * ex + (Y - ay) * ey) / L2, 0, 1)
            q = np.sqrt((X - ax - ex * t) ** 2 + (Y - ay - ey * t) ** 2).astype(F)
            cur = d[ix]
            m = q < cur
            d[ix] = np.where(m, q, cur)
            if w is not None:
                w[ix] = np.where(m, lerp(width[i], width[i + 1], t), w[ix])
        return d if w is None else (d, w)


# ---------------------------------------------------------------- 石積みの割付け
class Stones:
    """凸多角形の集まりを描き込み、画素ごとに
    id = 最寄りの石 / sd = 縁からの距離 mm (内側 +, 目地 -) / lx, ly = 石の中心からの座標 mm を持つ"""

    def __init__(self, T, polys, radius=6.0, wx=None, wy=None, reach=40.0, sharp=1.0):
        n = T.n
        self.T, self.count = T, len(polys)
        self.sd = np.full((n, n), -reach, F)
        self.id = np.full((n, n), -1, np.int32)
        self.lx = np.zeros((n, n), F)
        self.ly = np.zeros((n, n), F)
        self.center = np.array([np.mean(p, 0) for p in polys])
        rad = np.broadcast_to(np.asarray(radius, float), (len(polys),))
        for i, P in enumerate(polys):
            P = np.asarray(P, float)
            c = self.center[i]
            hx, hy = np.abs(P - c).max(0) + reach + 6
            ix, X, Y = T.window(c[0], c[1], hx, hy)
            X, Y = np.broadcast_arrays(X, Y)
            Xw = X + (wx[ix] if wx is not None else 0)
            Yw = Y + (wy[ix] if wy is not None else 0)
            Q = P - c
            area = 0.5 * np.sum(Q[:, 0] * np.roll(Q[:, 1], -1) - np.roll(Q[:, 0], -1) * Q[:, 1])
            sg = 1.0 if area > 0 else -1.0
            r = rad[i]
            mn = np.full(X.shape, 1e9, F)
            acc = np.zeros(X.shape, F)
            for k in range(len(Q)):
                a, b = Q[k], Q[(k + 1) % len(Q)]
                e = b - a
                L = np.hypot(*e)
                if L < 1e-6:
                    continue
                nx, ny = -e[1] / L * sg, e[0] / L * sg
                d = ((Xw - a[0]) * nx + (Yw - a[1]) * ny).astype(F)
                np.minimum(mn, d, out=mn)
                acc += np.maximum(r - d, 0) ** 2
            sd = np.where(mn >= r, mn, r - np.sqrt(acc)).astype(F)
            cur = self.sd[ix]
            m = sd > cur
            self.sd[ix] = np.where(m, sd, cur)
            self.id[ix] = np.where(m, i, self.id[ix])
            self.lx[ix] = np.where(m, X, self.lx[ix])
            self.ly[ix] = np.where(m, Y, self.ly[ix])
        # 窓の外は最寄りの石番号で埋める
        if (self.id < 0).any():
            p = n // 8
            bad = np.pad(self.id < 0, p, mode="wrap")
            j = ndi.distance_transform_edt(bad, return_distances=False, return_indices=True)
            pid = np.pad(self.id, p, mode="wrap")
            self.id = pid[j[0], j[1]][p:p + n, p:p + n]

    def per(self, values):
        """石ごとの値を画素へ展開"""
        return np.asarray(values)[self.id].astype(F)

    def local(self, ang):
        """石ごとの角度 (rad) で回した局所座標"""
        c, s = self.per(np.cos(ang)), self.per(np.sin(ang))
        return self.lx * c + self.ly * s, -self.lx * s + self.ly * c


# ---------------------------------------------------------------- 乱積みの割付け
def pack(T, sizes, rng, grid=512, contact=14.0, relax=4, tilt=(3.0, 9.0), q=(3.0, 6.0), scatter=0.25):
    """職人が隙間へ石を選んで詰める要領の配置。sizes = [(半幅, 半高), ...] mm を大きい順に置く。
    先頭の scatter 割は互いに離して散らし(大石が固まらない)、残りは重ならず最も接する所へ入れる。
    最後にセル重心へ数回寄せて隙間を均す。返り値 dict(c=中心, r=半径, a=角度rad, q=角ばり)"""
    S, px = T.S, T.S / grid
    sizes = sorted(sizes, key=lambda s: -s[0] * s[1])
    occ = np.zeros((grid, grid), F)
    C, R = [], []
    p = grid // 2
    for i, (a, b) in enumerate(sizes):
        ka, kb = max(1, int(round(a / px))), max(1, int(round(b / px)))
        kc = int(round(contact / px))
        inner = ndi.uniform_filter(occ, (2 * kb + 1, 2 * ka + 1), mode="wrap") * ((2 * kb + 1) * (2 * ka + 1))
        outer = ndi.uniform_filter(occ, (2 * (kb + kc) + 1, 2 * (ka + kc) + 1), mode="wrap") * ((2 * (kb + kc) + 1) * (2 * (ka + kc) + 1))
        if i < scatter * len(sizes):
            d = np.full((grid, grid), 1e3, F) if not C else \
                ndi.distance_transform_edt(np.pad(occ < 0.5, p, mode="wrap"))[p:p + grid, p:p + grid]
            score = np.minimum(d, 0.24 * grid) * rng.uniform(0.55, 1.0, occ.shape) - 1e3 * inner
        else:
            score = (outer - inner) - 14.0 * inner + rng.random(occ.shape) * (2 * kc * (ka + kb)) * 0.6
        j = int(np.argmax(score))
        r, c = divmod(j, grid)
        if inner[r, c] > 0.42 * (2 * kb + 1) * (2 * ka + 1):
            continue
        C.append(((c + 0.5) * px, (r + 0.5) * px))
        R.append((a, b))
        occ[np.ix_(np.arange(r - kb, r + kb + 1) % grid, np.arange(c - ka, c + ka + 1) % grid)] = 1
    C, R = np.array(C), np.array(R)
    n = len(C)
    big = np.clip((R[:, 0] * R[:, 1]) / 9000.0, 0, 1)
    A = np.deg2rad(rng.normal(0, 1, n) * lerp(tilt[1], tilt[0], big))
    Q = rng.uniform(q[0], q[1], n)
    lo = Tile(S / 1000.0, grid, 1)
    for _ in range(relax):
        idx, lx, ly, _, _ = metric_cells(lo, C, R, A, Q)
        cnt = np.maximum(np.bincount(idx.ravel(), minlength=n), 1)
        mx = np.bincount(idx.ravel(), lx.ravel(), n) / cnt
        my = np.bincount(idx.ravel(), ly.ravel(), n) / cnt
        vx = np.bincount(idx.ravel(), lx.ravel() ** 2, n) / cnt - mx ** 2
        vy = np.bincount(idx.ravel(), ly.ravel() ** 2, n) / cnt - my ** 2
        ca, sa = np.cos(A), np.sin(A)
        C = (C + 0.7 * np.stack([mx * ca - my * sa, mx * sa + my * ca], 1)) % S
        R = 0.5 * R + 0.5 * np.stack([np.sqrt(3 * np.maximum(vx, 50)), np.sqrt(3 * np.maximum(vy, 50))], 1)
    return dict(c=C, r=R, a=A, q=Q)


def metric_cells(T, C, R, A, Q, wx=None, wy=None):
    """角ばった距離 (|u/a|^q+|v/b|^q)^(1/q) が最小の石へ画素を割り当てる。
    返り値 id, lx, ly (石の軸に沿った局所座標 mm), m1, m2 (最小と次点の距離)"""
    n = T.n
    m1 = np.full((n, n), 1e6, F)
    m2 = np.full((n, n), 1e6, F)
    idx = np.zeros((n, n), np.int32)
    LX, LY = np.zeros((n, n), F), np.zeros((n, n), F)
    for i in range(len(C)):
        a, b = R[i]
        rch = 2.1 * max(a, b) + 25
        ix, X, Y = T.window(C[i, 0], C[i, 1], rch)
        X, Y = np.broadcast_arrays(X, Y)
        if wx is not None:
            Xw, Yw = X + wx[ix], Y + wy[ix]
        else:
            Xw, Yw = X, Y
        ca, sa = np.cos(A[i]), np.sin(A[i])
        u, v = Xw * ca + Yw * sa, -Xw * sa + Yw * ca
        m = ((np.abs(u) / a) ** Q[i] + (np.abs(v) / b) ** Q[i]) ** (1 / Q[i])
        m = m.astype(F)
        # 大小の石で目地が中間に来るよう、縁からの実距離に直す
        m = (m - 1.0) * F(min(a, b))
        o1, o2 = m1[ix], m2[ix]
        w = m < o1
        m2[ix] = np.where(w, o1, np.minimum(o2, m))
        m1[ix] = np.where(w, m, o1)
        idx[ix] = np.where(w, i, idx[ix])
        LX[ix] = np.where(w, u, LX[ix])
        LY[ix] = np.where(w, v, LY[ix])
    return idx, LX, LY, m1, m2


class Rubble:
    """不定形の石積み。Stones と同じ id / sd / lx / ly を持つ"""

    def __init__(self, T, lay, joint=14.0, radius=22.0, wx=None, wy=None):
        self.T, self.count, self.center = T, len(lay["c"]), lay["c"]
        self.id, self.lx, self.ly, _, _ = metric_cells(T, lay["c"], lay["r"], lay["a"], lay["q"], wx, wy)
        i = self.id
        edge = (i != np.roll(i, -1, 1)) | (i != np.roll(i, -1, 0)) | (i != np.roll(i, 1, 1)) | (i != np.roll(i, 1, 0))
        d0 = T.blur(T.edt(~edge), T.px * 0.9)
        # 小石は芯が消えない範囲まで目地と丸みを詰める
        deep = ndi.maximum(d0, i, np.arange(self.count)) if i.max() + 1 >= self.count else np.full(self.count, 9.0)
        deep = np.maximum(np.nan_to_num(np.asarray(deep, float), nan=0.0, neginf=0.0), 0.0)
        jt = np.minimum(np.broadcast_to(np.asarray(joint, float), (self.count,)) * 0.5, deep * 0.35)
        rr = np.minimum(np.broadcast_to(np.asarray(radius, float), (self.count,)), np.maximum((deep - jt) * 0.6, 0.0))
        R = self.per(rr) + 0.01
        J = self.per(jt)
        core = d0 > J + R                                        # 削って膨らませ、角を丸める
        out = T.blur(T.edt(~core), T.px * 0.9)
        self.sd = np.where(core, np.maximum(d0 - J, R), R - out).astype(F)
        self.r = lay["r"]

    per = Stones.per
    local = Stones.local


def fillet(sd, r):
    """縁の丸み。sd=0 で r 下がり、sd=r で 0 になる円弧 (mm, 正の沈み量)"""
    t = np.clip(r - sd, 0, r)
    return r - np.sqrt(np.maximum(r * r - t * t, 0))


def quad(x0, y0, x1, y1, rng, jit):
    """角をずらした四角形 (画像座標・時計回り)"""
    j = rng.uniform(-jit, jit, (4, 2))
    return np.array([[x0, y0], [x1, y0], [x1, y1], [x0, y1]]) + j


def chips(T, h, spots, rng, rough=None, mask=None):
    """貝殻状の欠け。spots = [(x, y, 半径, 深さ), ...] mm。球で削り取り、削れた量のマスクへ加算する"""
    out = np.zeros_like(h) if mask is None else mask
    for x, y, r, d in spots:
        ix, X, Y = T.window(x, y, r * 1.25)
        el, a = rng.uniform(0.7, 1.35), rng.uniform(0, np.pi)
        ca, sa = np.cos(a), np.sin(a)
        U, V = (X * ca + Y * sa) * el, (-X * sa + Y * ca) / el
        q = (U * U + V * V) / (r * r)
        cur = h[ix]
        z = cur.max() - d * (1.0 - q)
        if rough is not None:
            z = z + rough[ix]
        nz = np.minimum(cur, z)
        out[ix] = np.maximum(out[ix], np.clip((cur - nz) / max(d * 0.35, 1e-3), 0, 1))
        h[ix] = nz
    return out


def wander(rng, x, y, ang, length, step=9.0, wob=0.30, pull=0.10):
    """割れ目の折れ線。角度は ang(rad) を中心にふらつき、細かい揺れも持つ"""
    k = max(2, int(length / step))
    a = np.empty(k)
    v = 0.0
    for i in range(k):
        v = v * (1 - pull) + rng.normal(0, wob)
        a[i] = ang + v
    a = np.convolve(np.pad(a, 1, mode="edge"), [0.25, 0.5, 0.25], "valid") + rng.normal(0, wob * 0.5, k)
    s = step * rng.uniform(0.7, 1.3, k)
    return list(zip(x + np.concatenate([[0], np.cumsum(np.cos(a) * s)]), y + np.concatenate([[0], np.cumsum(np.sin(a) * s)])))


# ---------------------------------------------------------------- 仕上げ
def even_out(T, c, sigma, k):
    """波長の長い明暗だけ k の割合で均し、並べたときの繰り返し模様を弱める"""
    L = lum(c)
    lo = T.blur(L, sigma)
    g = np.power(float(L.mean()) / np.maximum(lo, 1e-4), k)
    return c * g[..., None]


def even_cols(T, c, sigma=70, k=0.6):
    """列ごとの平均の明暗を均す。縦筋が上下のタイルで一直線につながって見えるのを防ぐ"""
    m = ndi.gaussian_filter1d(lum(c).mean(0).astype(np.float64), sigma / T.px, mode="wrap")
    return c * np.power(m.mean() / m, k).astype(F)[None, :, None]


def clamp_albedo(c, lo=0.04, hi=0.6):
    """リニア反射率を lo..hi へ滑らかに収める"""
    c = np.where(c < lo * 2, lo + (np.maximum(c, 0) / (lo * 2)) ** 2 * lo, c)
    k = hi * 0.85
    return np.where(c > k, k + (hi - k) * np.tanh((c - k) / (hi - k)), c).astype(F)


def save_jpg(a, path, q=95):
    """0..1 配列を JPEG 4:4:4 で保存"""
    from PIL import Image
    im = Image.fromarray((np.clip(a, 0, 1) * 255 + 0.5).astype(np.uint8), "RGB")
    im.save(path, quality=q, subsampling=0, optimize=True)


def seam_ratio(a):
    """端をまたぐ差と内部の差の比。1 前後なら継ぎ目なし。(横, 縦)"""
    a = a.astype(np.float64)
    if a.ndim == 2:
        a = a[..., None]
    r = []
    for ax in (1, 0):
        d = np.abs(np.diff(a, axis=ax)).mean()
        e = np.abs(np.take(a, 0, ax) - np.take(a, -1, ax)).mean()
        r.append(float(e / max(d, 1e-9)))
    return r


def lit(bc, nrm, orm, light=(-0.75, -0.45, 0.42), sun=3.2, amb=0.55, view=(0, 0, 1)):
    """確認用の簡易シェーディング。bc はリニア、nrm は DirectX 法線。light は画像座標 (右, 下, 手前)"""
    N = nrm * 2.0 - 1.0
    N /= np.maximum(np.linalg.norm(N, axis=-1, keepdims=True), 1e-6)
    L = np.array(light, float)
    L /= np.linalg.norm(L)
    V = np.array(view, float)
    V /= np.linalg.norm(V)
    H = (L + V) / np.linalg.norm(L + V)
    nl = np.clip(N @ L, 0, 1)
    nh = np.clip(N @ H, 0, 1)
    ao, ro = orm[..., 0], np.clip(orm[..., 1], 0.05, 1)
    a2 = ro ** 4
    D = a2 / (np.pi * ((nh * nh) * (a2 - 1) + 1) ** 2)
    spec = 0.04 * D * 0.25
    up = 0.5 - 0.5 * N[..., 1]
    c = bc * ((nl * sun)[..., None] * np.array([1.0, 0.88, 0.72]) + (amb * ao * (0.7 + 0.6 * up))[..., None] * np.array([0.85, 0.95, 1.12]))
    c = c + (spec * nl * sun * 3.0)[..., None] * np.array([1.0, 0.9, 0.76])
    c = c * 0.75
    return srgb(c / (1 + c * 0.35))
