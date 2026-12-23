"""術アイコンの土台: 座標・図形・陰影・画素化・重ね合わせ。

座標はすべて 64x64 の「画素単位」(左上が 0,0)。図形は 8 倍の高解像度で作り、
Layer.fill() が色の段階(ランプ)へ量子化しながら 64x64 に落とす。だから境目は常にくっきりする。
"""
import math
from functools import lru_cache

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage as ndi
from scipy.spatial import cKDTree

W = 64
S = 8
N = W * S
_ax = (np.arange(N, dtype=np.float32) + .5) / S
XX, YY = np.meshgrid(_ax, _ax)
_a64 = np.arange(W, dtype=np.float32) + .5
X64, Y64 = np.meshgrid(_a64, _a64)
TAU = math.tau


# ---------------------------------------------------------------- 色
def hexrgb(h):
    if isinstance(h, str):
        h = h.lstrip('#')
        return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], np.float32) / 255
    if isinstance(h, (int, np.integer)):
        return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], np.float32) / 255
    return np.asarray(h, np.float32)


def ramp(*cols):
    """'#rrggbb' を暗→明の順に並べたランプ。空白区切りの1文字列でもよい。"""
    if len(cols) == 1 and isinstance(cols[0], str):
        cols = cols[0].split()
    return np.stack([hexrgb(c) for c in cols])


def mix(a, b, t):
    return hexrgb(a) * (1 - t) + hexrgb(b) * t


# ---------------------------------------------------------------- 雑音
@lru_cache(maxsize=256)
def _vn(cell, seed, n):
    rng = np.random.default_rng(seed)
    size = W / cell
    g = int(math.ceil(size)) + 4
    grid = rng.random((g, g)).astype(np.float32)
    c = (np.arange(n) + .5) / n * size + 1.5
    c2, c1 = np.meshgrid(c, c)
    out = ndi.map_coordinates(grid, [c1, c2], order=3, mode='wrap')
    return out.astype(np.float32)


def noise(cell=8, seed=0, octaves=3, n=N, gain=.5):
    """0..1 のなめらかな雑音。cell は一番大きな斑の大きさ(画素)。"""
    out, amp, tot = 0, 1., 0
    for o in range(octaves):
        out = out + _vn(cell / 2 ** o, seed + o * 101, n) * amp
        tot += amp
        amp *= gain
    out = out / tot
    return np.clip((out - .5) * 1.5 + .5, 0, 1)


def streak(angle=45, length=26, width=1.6, seed=0, n=N, octaves=2):
    """筆目のような、一方向へ伸びた雑音 0..1。"""
    rng = np.random.default_rng(seed)
    a = math.radians(angle)
    u = (np.arange(n) + .5) / n * W
    x, y = np.meshgrid(u, u)
    al = (x * math.cos(a) + y * math.sin(a)) / length
    ac = (-x * math.sin(a) + y * math.cos(a)) / width
    g = rng.random((160, 160)).astype(np.float32)
    out = ndi.map_coordinates(g, [ac + 80, al + 80], order=3, mode='wrap')
    if octaves > 1:
        out = out * .65 + .35 * ndi.map_coordinates(g[::-1], [ac * 2 + 40, al * 2 + 40], order=3, mode='wrap')
    return np.clip((out - .5) * 1.6 + .5, 0, 1).astype(np.float32)


# ---------------------------------------------------------------- 点と曲線
def pts(p):
    return np.asarray([q[:2] for q in p], np.float32)


def move(p, at=(0, 0), rot=0, scale=1, flip=False, origin=(0, 0)):
    """点列(角の印つきでもよい)を origin 中心に反転→拡大→回転し at へ置く。"""
    a = math.radians(rot)
    ca, sa = math.cos(a), math.sin(a)
    sx, sy = (scale, scale) if np.isscalar(scale) else scale
    out = []
    for q in p:
        x, y = (q[0] - origin[0]) * sx, (q[1] - origin[1]) * sy
        if flip:
            x = -x
        out.append((x * ca - y * sa + at[0], x * sa + y * ca + at[1]) + tuple(q[2:]))
    return out


def curve(p, closed=False, step=.25, tension=.5):
    """点を滑らかに通る曲線。(x, y, 1) と書いた点は角になる。"""
    P = [tuple(q) + (0,) * (3 - len(q)) for q in p]
    n = len(P)
    if n < 3 and not closed:
        a, b = np.array(P[0][:2]), np.array(P[-1][:2])
        k = max(2, int(np.linalg.norm(b - a) / step))
        return np.array([a + (b - a) * t for t in np.linspace(0, 1, k)], np.float32)
    out = []
    segs = n if closed else n - 1
    for i in range(segs):
        p1, p2 = P[i], P[(i + 1) % n]
        p0 = P[(i - 1) % n] if (closed or i > 0) else p1
        p3 = P[(i + 2) % n] if (closed or i + 2 < n) else p2
        a, b = np.array(p1[:2], float), np.array(p2[:2], float)
        d = np.linalg.norm(b - a) + 1e-6
        # 弦の長さに合わせて接線を縮め、行き過ぎ(こぶ)を防ぐ
        def tan(prev, nxt, cur):
            v = np.array(nxt[:2], float) - np.array(prev[:2], float)
            L = np.linalg.norm(v)
            return v / L * d * tension * 1.5 if L > 1e-6 else v * 0
        m1 = (b - a) * .6 if p1[2] else tan(p0, p2, p1)
        m2 = (b - a) * .6 if p2[2] else tan(p1, p3, p2)
        k = max(2, int(d / step))
        t = np.linspace(0, 1, k, endpoint=False)[:, None]
        h = (2 * t ** 3 - 3 * t ** 2 + 1) * a + (t ** 3 - 2 * t ** 2 + t) * m1 \
            + (-2 * t ** 3 + 3 * t ** 2) * b + (t ** 3 - t ** 2) * m2
        out.append(h)
    if not closed:
        out.append(np.array([P[-1][:2]], float))
    return np.concatenate(out).astype(np.float32)


def wiggle(a, b, amp, waves=1., phase=0, n=24):
    """a→b へ波打つ点列(蛇・煙・リボンの背骨用)。"""
    a, b = np.array(a, float), np.array(b, float)
    d = b - a
    L = np.linalg.norm(d)
    nrm = np.array([-d[1], d[0]]) / L
    t = np.linspace(0, 1, n)
    return [tuple(a + d * k + nrm * amp * math.sin(phase + k * waves * TAU)) for k in t]


def arc(c, r, a0, a1, n=40, ry=None, rot=0):
    """円弧の点列。角度は度、0=右、90=下。"""
    ry = r if ry is None else ry
    a = np.radians(np.linspace(a0, a1, n))
    p = np.stack([np.cos(a) * r, np.sin(a) * ry], 1)
    q = math.radians(rot)
    m = np.array([[math.cos(q), math.sin(q)], [-math.sin(q), math.cos(q)]])
    return [tuple(v) for v in (p @ m + np.array(c))]


def spiral(c, r0, r1, a0, turns, n=120, ry=1., rot=0):
    t = np.linspace(0, 1, n)
    a = np.radians(a0) + t * turns * TAU
    r = r0 + (r1 - r0) * t
    p = np.stack([np.cos(a) * r, np.sin(a) * r * ry], 1)
    q = math.radians(rot)
    m = np.array([[math.cos(q), math.sin(q)], [-math.sin(q), math.cos(q)]])
    return [tuple(v) for v in (p @ m + np.array(c))]


# ---------------------------------------------------------------- 図形 (高解像度の被覆 0/1)
def poly(p):
    im = Image.new('L', (N, N))
    ImageDraw.Draw(im).polygon([(float(q[0]) * S, float(q[1]) * S) for q in p], fill=1)
    return np.asarray(im, np.float32).copy()


def blob(p):
    """曲線で囲んだ面。角にしたい点は (x, y, 1)。"""
    return poly(curve(p, closed=True))


def disc(c, r):
    return ((XX - c[0]) ** 2 + (YY - c[1]) ** 2 <= r * r).astype(np.float32)


def oval(c, rx, ry, rot=0):
    a = math.radians(rot)
    x, y = XX - c[0], YY - c[1]
    u, v = x * math.cos(a) + y * math.sin(a), -x * math.sin(a) + y * math.cos(a)
    return ((u / rx) ** 2 + (v / ry) ** 2 <= 1).astype(np.float32)


def half(p, ang):
    """点 p を通る直線の片側(ang 方向へ向かって右手側)。切り口・マスク用。"""
    a = math.radians(ang)
    return ((XX - p[0]) * -math.sin(a) + (YY - p[1]) * math.cos(a) >= 0).astype(np.float32)


def union(*m):
    out = m[0]
    for k in m[1:]:
        out = np.maximum(out, k)
    return out


def cut(a, *b):
    for k in b:
        a = a * (1 - np.clip(k, 0, 1))
    return a


def both(*m):
    out = m[0]
    for k in m[1:]:
        out = out * k
    return out


def _pad_edt(m):
    return ndi.distance_transform_edt(m > .5).astype(np.float32) / S


def dist_in(m):
    return _pad_edt(m)


def dist_out(m):
    return _pad_edt(m < .5)


def grow(m, r):
    if r <= 0:
        return (dist_in(m) > -r).astype(np.float32)
    return (dist_out(m) <= r).astype(np.float32)


def shift(m, dx, dy):
    return ndi.shift(m, (dy * S, dx * S), order=0, mode='constant')


def warp(f, amp=1.5, cell=7, seed=0):
    """形のふちを手描きらしく揺らす。"""
    dx = (noise(cell, seed + 11, 2) - .5) * 2 * amp * S
    dy = (noise(cell, seed + 47, 2) - .5) * 2 * amp * S
    yy, xx = np.mgrid[0:N, 0:N].astype(np.float32)
    return ndi.map_coordinates(f, [yy + dy, xx + dx], order=1, mode='constant')


class Ribbon:
    """曲線に沿った帯。mask と、沿う向き u(0..1)・横 v(-1..1)・長さ s(画素) の座標を持つ。

    w は太さ。数値、[始,…,終] の並び、または u→太さ の関数。
    """

    def __init__(self, p, w, sharp=True, dense=False, cap=True):
        c = np.asarray(p, np.float32) if dense else curve(p, step=.2)
        seg = np.linalg.norm(np.diff(c, axis=0), axis=1)
        s = np.concatenate([[0], np.cumsum(seg)])
        self.length = float(s[-1])
        u = s / max(s[-1], 1e-6)
        if callable(w):
            wd = np.array([w(k) for k in u], np.float32)
        elif np.isscalar(w):
            wd = np.full(len(u), w, np.float32)
        else:
            wd = np.interp(u, np.linspace(0, 1, len(w)), w).astype(np.float32)
        tg = np.gradient(c, axis=0)
        tg /= np.linalg.norm(tg, axis=1, keepdims=True) + 1e-6
        self.c, self.t, self.wd, self.uc = c, tg, wd, u
        R = wd.max() / 2 + 1.5
        x0, y0 = np.floor((c.min(0) - R) * S).astype(int).clip(0, N)
        x1, y1 = np.ceil((c.max(0) + R) * S).astype(int).clip(0, N)
        self.mask = np.zeros((N, N), np.float32)
        self.u = np.zeros((N, N), np.float32)
        self.v = np.zeros((N, N), np.float32)
        self.d = np.full((N, N), 99, np.float32)
        if x1 > x0 and y1 > y0:
            q = np.stack([XX[y0:y1, x0:x1].ravel(), YY[y0:y1, x0:x1].ravel()], 1)
            dd, ii = cKDTree(c).query(q, distance_upper_bound=float(R) + 6)
            bad = ii >= len(c)
            ii = np.where(bad, 0, ii)
            rel = q - c[ii]
            cr = tg[ii, 0] * rel[:, 1] - tg[ii, 1] * rel[:, 0]
            hw = np.maximum(wd[ii] / 2, 1e-3)
            v = np.sign(cr) * dd / hw
            ok = (np.abs(v) <= 1) & ~bad
            if not cap:
                al = tg[ii, 0] * rel[:, 0] + tg[ii, 1] * rel[:, 1]
                ok &= ~(((ii == 0) & (al < -.15)) | ((ii == len(c) - 1) & (al > .15)))
            sh = (y1 - y0, x1 - x0)
            sl = (slice(y0, y1), slice(x0, x1))
            self.mask[sl] = ok.reshape(sh)
            self.u[sl] = u[ii].reshape(sh)
            self.v[sl] = np.clip(v, -4, 4).reshape(sh)
            self.d[sl] = np.where(bad, 99, dd).reshape(sh)
        self.s = self.u * self.length

    def at(self, u):
        i = int(np.clip(np.searchsorted(self.uc, u), 0, len(self.c) - 1))
        return tuple(self.c[i]), tuple(self.t[i]), float(self.wd[i])

    def ang(self, u):
        t = self.at(u)[1]
        return math.degrees(math.atan2(t[1], t[0]))


def line(p, w=1.):
    return Ribbon(p, w).mask


# ---------------------------------------------------------------- 陰影(0..1 の明るさ)
LIGHT = np.array([-.52, -.62, .58])


def inflate(m, r=5., soft=.6, light=LIGHT, amb=.12):
    """輪郭からふくらませた立体の明るさ。r=ふくらみの幅(画素)。指・石・果実など何にでも使う基本の陰影。"""
    d = np.minimum(dist_in(m) / r, 1)
    h = np.sqrt(np.clip(1 - (1 - d) ** 2, 0, 1)) * r
    h = ndi.gaussian_filter(h, soft * S)
    gy, gx = np.gradient(h, 1 / S)
    k = 1 / np.sqrt(gx * gx + gy * gy + 1)
    l = light / np.linalg.norm(light)
    t = (-gx * l[0] - gy * l[1] + l[2]) * k
    return np.clip(amb + t * (1 - amb), 0, 1)


def grad(p0, p1):
    """p0 で 0、p1 で 1 になる直線の濃淡。"""
    d = np.array(p1, float) - np.array(p0, float)
    return np.clip(((XX - p0[0]) * d[0] + (YY - p0[1]) * d[1]) / (d @ d), 0, 1)


def radial(c, r, ry=None, rot=0):
    """中心で 1、半径 r で 0。"""
    a = math.radians(rot)
    x, y = XX - c[0], YY - c[1]
    u, v = x * math.cos(a) + y * math.sin(a), -x * math.sin(a) + y * math.cos(a)
    return np.clip(1 - np.sqrt((u / r) ** 2 + (v / (ry or r)) ** 2), 0, 1)


def down(a):
    return a.reshape(W, S, W, S).mean((1, 3))


def _clean(idx, on):
    """孤立した1画素の色を、まわりに合わせて消す。"""
    p = np.pad(idx, 1, mode='edge')
    o = np.pad(on, 1)
    nb = [(p[1:-1, :-2], o[1:-1, :-2]), (p[1:-1, 2:], o[1:-1, 2:]), (p[:-2, 1:-1], o[:-2, 1:-1]), (p[2:, 1:-1], o[2:, 1:-1])]
    same = sum(((v == idx) & k).astype(int) for v, k in nb)
    cnt = sum(k.astype(int) for _, k in nb)
    med = np.where(cnt > 0, sum(v * k for v, k in nb) / np.maximum(cnt, 1), idx)
    lone = on & (same == 0) & (cnt >= 3)
    return np.where(lone, np.rint(med).astype(int), idx)


AA = np.array([0, .34, .67, 1.], np.float32)


def crisp(cov, thr=.5):
    """被覆率を 4 段階の不透明度へ。ふちが 1 画素だけ柔らかく、内側は硬い。"""
    k = np.clip(cov * (.5 / thr), 0, 1)
    return AA[np.clip(np.floor(k * 3.4 - .2 + .5).astype(int), 0, 3)]


# ---------------------------------------------------------------- レイヤー
class Layer:
    """主役を組み立てる透明な板。fill() を重ね、最後に finish() で縁取りと縁の光を付ける。"""

    def __init__(self):
        self.rgb = np.zeros((W, W, 3), np.float32)
        self.a = np.zeros((W, W), np.float32)
        self.hi = np.zeros((N, N), np.float32)

    def _over(self, col, al):
        al = np.clip(al, 0, 1)
        na = al + self.a * (1 - al)
        k = np.where(na > 1e-4, al / np.maximum(na, 1e-4), 0)[..., None]
        self.rgb = self.rgb * (1 - k) + col * k
        self.a = na

    def fill(self, m, rmp, tone=.6, line=0, ink=None, thr=.5, grain=0, gseed=0, gang=45, alpha=1., clean=True, inside=False):
        """面 m をランプ rmp で塗る。

        tone  : 明るさ 0..1 (数値か高解像度の配列)。ランプの段に切り分けられる。
        line  : 部品の外側に引く暗い線の太さ(画素)。重なりがはっきりする。0.8 前後が標準。
        thr   : 細い形は .35 くらいに下げると途切れない。
        grain : 筆目の強さ(.1 前後)。gang はその向き。
        inside: True なら、すでに描いた部分の上だけに塗る(模様・影・血管など)。
        """
        rmp = rmp if isinstance(rmp, np.ndarray) and rmp.ndim == 2 else ramp(rmp)
        if inside:
            m = m * (self.hi > .5)
        if line:
            ik = hexrgb(ink) if ink is not None else rmp[0] * np.array([.42, .38, .46], np.float32)
            self._over(ik, crisp(down(grow(m, line)), .5))
            self.hi = np.maximum(self.hi, grow(m, line * .5))
        cov = down(m)
        t = np.broadcast_to(np.asarray(tone, np.float32), (N, N))
        if grain:
            t = t + (streak(gang, 18, 1.7, gseed) - .5) * 2 * grain
        w = np.maximum(cov, 1e-4)
        t64 = down(np.where(m > .5, t, 0) if m.max() <= 1 else t) / w
        n = len(rmp)
        idx = np.clip(np.floor(t64 * n).astype(int), 0, n - 1)
        if clean:
            idx = _clean(idx, cov > .4)
        self._over(rmp[idx], crisp(cov, thr) * alpha)
        self.hi = np.maximum(self.hi, m)
        return self

    def tint(self, m, col, strength=.5, mode='mix'):
        """描いた部分だけに色をかぶせる(照り返し・影)。境目は段になる。"""
        c = hexrgb(col)
        f = np.floor(np.clip(down(m), 0, 1) * 4 + .3) / 4 * strength
        f = np.clip(f, 0, 1)[..., None]
        if mode == 'mix':
            self.rgb = self.rgb * (1 - f) + c * f
        elif mode == 'mul':
            self.rgb = self.rgb * (1 - f + c * f)
        else:
            self.rgb = 1 - (1 - self.rgb) * (1 - c * f)
        return self

    def clip(self, m):
        """図形 m の外へはみ出した分を消す(球の中の人影、鏡の中の顔など)。"""
        self.a = self.a * crisp(down(m))
        self.hi = self.hi * m
        return self

    def rim(self, col, strength=.75, lim=None):
        """左上のふちに 1 画素の明るい線。"""
        on = self.a > .6
        pad = np.pad(on, 1, constant_values=True)   # 画面の外は「続きがある」とみなす

        def nb(dx, dy):
            return ~pad[1 + dy:1 + dy + W, 1 + dx:1 + dx + W]
        # 左上が空いている画素だけ。右上がりの斜面に点線が出るのを防ぐ
        e = on & nb(-1, -1) & (nb(-1, 0) | nb(0, -1))
        k = e * strength
        if lim is not None:
            k = k * (down(lim) > .5)
        k = k[..., None]
        self.rgb = self.rgb * (1 - k) + hexrgb(col) * k
        return self

    def outline(self, col, w=1.1, strength=1.):
        """シルエット全体の外周を暗い同系色で囲む。"""
        al = crisp(down(grow(self.hi, w)), .5) * strength
        k = al * (1 - self.a)
        na = self.a + k
        kk = np.where(na > 1e-4, k / np.maximum(na, 1e-4), 0)[..., None]
        self.rgb = self.rgb * (1 - kk) + hexrgb(col) * kk
        self.a = na
        self.hi = np.maximum(self.hi, grow(self.hi, w))
        return self


class Icon:
    """1枚のアイコン。背景 → 光 → Layer → 手前の光、の順に重ねる。"""

    def __init__(self, bg):
        self.rgb = bg.astype(np.float32).copy()

    def put(self, layer, shadow=.0, sdx=1.5, sdy=2., alpha=1.):
        if shadow:
            s = crisp(down(shift(layer.hi, sdx, sdy))) * shadow
            self.rgb *= (1 - s[..., None] * np.array([.8, .8, .7]))
        k = (layer.a * alpha)[..., None]
        self.rgb = self.rgb * (1 - k) + layer.rgb * k
        return self

    def fill(self, m, rmp, tone=.6, thr=.5, alpha=1., **kw):
        """縁取りの要らないもの(遠景・煙・飛沫)を直接塗る。"""
        l = Layer()
        l.fill(m, rmp, tone, thr=thr, **kw)
        return self.put(l, alpha=alpha)

    def glow(self, m, col, r=6, strength=.8, bands=6, seed=3, gam=1.):
        """図形 m のまわりの光。なめらかにせず bands 段に切るので、拡大しても画素の絵に見える。"""
        f = ndi.gaussian_filter(down(m), r / 2)
        f = f / max(f.max(), 1e-4)
        f = np.clip(f, 0, 1) ** (.7 * gam)
        f = f * (.9 + .2 * noise(6, seed, 2, n=W))
        f = np.floor(np.clip(f, 0, 1) * bands + .35) / bands * strength
        self.rgb = 1 - (1 - self.rgb) * (1 - hexrgb(col) * np.clip(f, 0, 1)[..., None])
        return self

    def add(self, m, col, strength=1., thr=.4):
        """くっきりした光(加算ふう)。"""
        a = crisp(down(m), thr)[..., None] * strength
        self.rgb = 1 - (1 - self.rgb) * (1 - hexrgb(col) * a)
        return self

    def dark(self, m, strength=.5, col='#08060c', r=0):
        """影を落とす。r を付けるとぼかして段に切る。"""
        f = down(m)
        if r:
            f = np.floor(np.clip(ndi.gaussian_filter(f, r / 2), 0, 1) * 5 + .4) / 5
        k = (f * strength)[..., None]
        self.rgb = self.rgb * (1 - k) + hexrgb(col) * k
        return self

    def sparks(self, p, col='#fff6d0', halo='#ff9a30', r=1.):
        """点在する火花・泡・光点。p は (x, y[, 大きさ 0〜2])。1 以上は十字の画素で光る。"""
        for q in p:
            x, y = int(q[0]), int(q[1])
            k = q[2] if len(q) > 2 else 1
            def dot(px, py, c, a):
                if 0 <= px < W and 0 <= py < W:
                    self.rgb[py, px] = self.rgb[py, px] * (1 - a) + hexrgb(c) * a
            if k >= 1:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    dot(x + dx, y + dy, halo, .75 if k >= 2 else .45)
            if k >= 2:
                for dx, dy in ((2, 0), (-2, 0), (0, 2), (0, -2)):
                    dot(x + dx, y + dy, halo, .4)
            dot(x, y, col if k >= 1 else mix(col, halo, .55), 1 if k >= 1 else .8)
        return self

    def image(self):
        d = np.sqrt((X64 - 32) ** 2 + (Y64 - 32) ** 2)
        v = np.floor(np.clip((d - 27) / 14, 0, 1) * 5) / 5
        # 隅だけ墨へ沈める。白熱した画素は灰色に濁らせない
        lum = np.clip(self.rgb.max(2) * 1.6 - .6, 0, 1)
        out = self.rgb * (1 - .45 * (v * (1 - lum))[..., None])
        return Image.fromarray((np.clip(out, 0, 1) * 255 + .5).astype(np.uint8), 'RGB')
