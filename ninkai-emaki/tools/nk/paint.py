"""塗り。面ごとの局所座標で描く「層」を + で重ねて使う。

    mat = cloth('sumi', fold=.6) + wagara('asanoha', 'ai').on(band(0, 4)) + hem('kin')

- 明るさは tone(0..1) という1枚の値で持ち、最後に「色相をずらした階調」から色を引く。
  遮蔽・光・縁の明線も tone に足すので、影は青紫へ、光は黄へ自然に転ぶ。
- 包み座標 s（正面中央から体を一周）と t（上端からの距離）を使うので、模様は箱の角をまたいで繋がる。
- 階調 'grey' は実行時に色を掛ける部分(tint)用。
"""
import math

import numpy as np
from numba import njit

from .mathx import euler, fbm, noise, norm, smoothstep

# ---- 色 -----------------------------------------------------------------
PALETTE = {  # 名: (影, 基調, 明) … ART.md の基本色
    'sumi': (0x141318, 0x26242C, 0x4A4652), 'washi': (0xB8A98A, 0xE9DEC4, 0xF8F2E2), 'shu': (0x7A1E1C, 0xC23A2C, 0xE8705A),
    'kin': (0x7A5522, 0xC79A45, 0xF2D88A), 'ai': (0x141D38, 0x24386A, 0x4F6FAE), 'tetsu': (0x2A2E36, 0x5C636E, 0xA9B2BD),
    'ki': (0x3B2517, 0x7A5233, 0xB98A5A), 'kawa': (0x3A2418, 0x6E4527, 0xA8703F), 'hotai': (0x8F8672, 0xD6CDB6, 0xF2ECDC),
    'tsuchi': (0x8A6A48, 0xC7A87C, 0xE6D0A6),
    # 補助色
    'grey': (0x6E6E72, 0xBEBEBE, 0xF4F4F4), 'shiro': (0x9AA0B4, 0xE6E6EA, 0xFFFFFF), 'kuro': (0x0C0B10, 0x1A181F, 0x3A3743),
    'hada': (0xB97A5C, 0xEFC09A, 0xFFE3C4), 'hada_iro': (0xA5714F, 0xD9A277, 0xF5CBA0), 'hada_koi': (0x5E3A2A, 0x96633F, 0xC08B5C),
    'hada_shiro': (0xC48E7E, 0xF6D3BC, 0xFFF0E2), 'koke': (0x20301F, 0x3F5A38, 0x78915A), 'matsu': (0x16282A, 0x27474A, 0x4F7F7C),
    'kuri': (0x2A1614, 0x57302A, 0x8F5A48), 'nezu': (0x3A3A46, 0x6B6B78, 0xA2A2AE), 'hai': (0x4C4A50, 0x8B8788, 0xC4BFB8),
    'fuji': (0x3A3050, 0x6E5F92, 0xAB9CC8), 'uguisu': (0x33351E, 0x666A3C, 0xA0A46A), 'enji': (0x3E1018, 0x74202A, 0xAE4A4C),
    'daidai': (0x8A3A14, 0xD9732A, 0xF8B45E), 'kohaku': (0x7A3E10, 0xD08A28, 0xFBD675), 'momo': (0xB05C70, 0xEBA0AC, 0xFFD9DC),
    'mizu': (0x2C5A78, 0x5FA3BE, 0xB4E2EA), 'shinchu': (0x5A3E1A, 0xA67C36, 0xE6C678), 'doou': (0x4A2418, 0x96512E, 0xD69058),
    'hone': (0x8A7A60, 0xD8CBA8, 0xF6EFD8), 'ishi': (0x44454E, 0x7C7D80, 0xB4B3AC), 'suna': (0xA07A4C, 0xD8B47C, 0xF4DEAE),
    'wara': (0x7A5A2C, 0xC2A05A, 0xEAD492), 'gofun': (0xA9A6B4, 0xF2F0EC, 0xFFFFFF), 'sometsuke': (0x18306A, 0x2E58A8, 0x7EA4DC),
    'konjo': (0x0E1428, 0x1A2746, 0x3A5282), 'sabi': (0x4A2214, 0x8A4A28, 0xC07C48),
}


def rgb(h):
    if isinstance(h, str):
        h = int(h.lstrip('#'), 16)
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], float) / 255


def _lin(c):
    return np.where(c <= .04045, c / 12.92, ((c + .055) / 1.055) ** 2.4)


def _srgb(c):
    c = np.clip(c, 0, 1)
    return np.where(c <= .0031308, c * 12.92, 1.055 * c ** (1 / 2.4) - .055)


_M1 = np.array([[.4122214708, .5363325363, .0514459929], [.2119034982, .6806995451, .1073969566], [.0883024619, .2817188376, .6299787005]])
_M2 = np.array([[.2104542553, .7936177850, -.0040720468], [1.9779984951, -2.4285922050, .4505937099], [.0259040371, .7827717662, -.8086757660]])
_M1I, _M2I = np.linalg.inv(_M1), np.linalg.inv(_M2)


def oklab(c):
    return np.cbrt(_lin(np.asarray(c, float)) @ _M1.T) @ _M2.T


def unoklab(l):
    return _srgb(((np.asarray(l, float) @ _M2I.T) ** 3) @ _M1I.T)


class Ramp:
    """暗→明の色階段。tone 0.2=影 0.5=基調 0.8=明。両端はさらに青紫/黄へ寄せて伸ばす。"""

    def __init__(self, dark, base, bright, steps=10):
        d, b, l = (oklab(rgb(c)) for c in (dark, base, bright))
        gray = abs(b[1]) + abs(b[2]) < 0.012 and abs(d[1]) + abs(d[2]) < 0.012
        lo = d + (d - b) * 0.45 + (0 if gray else np.array([0, 0.004, -0.012]))
        lo[0] = max(lo[0], 0.05 if b[0] < 0.4 else 0.12)
        hi = l + (l - b) * 0.45 + (0 if gray else np.array([0, 0.0, 0.010]))
        hi[0] = min(hi[0], 1.0)
        hi[1:] *= 0.75 if hi[0] > 0.95 else 1
        self.steps = steps
        t = np.linspace(0, 1, steps + 1)
        ks = np.array([0, .2, .5, .8, 1.0])
        kv = np.stack([lo, d, b, l, hi])
        self.table = unoklab(np.stack([np.interp(t, ks, kv[:, i]) for i in range(3)], 1))

    def __call__(self, tone):
        i = np.clip(np.floor(np.asarray(tone) * self.steps + .5), 0, self.steps).astype(int)
        return self.table[i]


def shades(c, contrast=1.0):
    """1色から (影,基調,明) を作る。影は青紫へ、明は黄へ色相をずらす。"""
    l = oklab(rgb(c))
    ch, h = math.hypot(l[1], l[2]), math.atan2(l[2], l[1])

    def mk(dl, target, k, cs):
        d = (target - h + math.pi) % (2 * math.pi) - math.pi
        hh, cc = h + d * k, ch * cs + 0.008
        return np.array([np.clip(l[0] + dl * contrast, .05, .99), cc * math.cos(hh), cc * math.sin(hh)])
    d = mk(-0.20 - 0.10 * l[0], math.radians(290), .18, .92)
    b = mk(0.17 * (1.25 - l[0] * .6), math.radians(95), .16, .95)

    def hx(v):
        r = np.round(unoklab(v) * 255).astype(int)
        return int(r[0]) << 16 | int(r[1]) << 8 | int(r[2])
    base = c if isinstance(c, int) else int(str(c).lstrip('#'), 16)
    return hx(d), base, hx(b)


_ramps = {}


def ramp(c):
    """'sumi' のような色名 / 0xRRGGBB / (影,基調,明) → Ramp"""
    if isinstance(c, Ramp):
        return c
    if c not in _ramps:
        t = PALETTE[c] if isinstance(c, str) and c in PALETTE else c if isinstance(c, tuple) else shades(c)
        _ramps[c] = Ramp(*t)
    return _ramps[c]


# ---- 描画の文脈 ------------------------------------------------------------
class Ctx:
    """1面ぶんの画布。X,Y=絵の左上からの px、U,V=0..1、P=位置、s,t=包み座標(px)。"""

    def __init__(self, patch, w, h, seed, mat4_bone):
        self.w, self.h, self.face, self.dens, self.seed = w, h, patch.name, patch.dens, seed
        self.P, self.N = patch.sample(w, h)
        self.elem = patch.elem
        R = euler(self.elem.rot)
        self.W = self.elem.world(self.P.reshape(-1, 3)).reshape(self.P.shape) @ mat4_bone[:3, :3].T + mat4_bone[:3, 3]
        self.WN = self.N @ R.T @ mat4_bone[:3, :3].T
        self.wpx, self.hpx = max(patch.wpx, .01), max(patch.hpx, .01)
        self.ix, self.iy = np.meshgrid(np.arange(w), np.arange(h))
        self.U, self.V = (self.ix + .5) / w, (self.iy + .5) / h
        self.X, self.Y = self.U * self.wpx, self.V * self.hpx
        self.box = patch.box
        a, b = patch.box
        cx, x, y, z = (a[0] + b[0]) / 2, self.P[..., 0], self.P[..., 1], self.P[..., 2]
        hw = (b[0] - a[0]) / 2
        if self.face in 'nud' and len(self.face) == 1:
            self.s = cx - x
        elif self.face == 'w':
            self.s = hw + z - a[2]
        elif self.face == 'e':
            self.s = -hw - (z - a[2])
        elif self.face == 's':
            self.s = hw + (b[2] - a[2]) + x - a[0]
        else:
            self.s = self.X - self.wpx / 2
        self.t = b[1] - y if self.face in tuple('nsew') else (-(z - a[2]) if self.face == 'u' else (b[1] - a[1]) + z - a[2] if self.face == 'd' else self.Y)
        self.surf = self.face not in tuple('nsewud')
        self.tone = np.full((h, w), .5)
        self.fine = np.zeros((h, w))            # 階調を引いた後のごく弱い明暗（織り目）
        self.ramps, self.rid = [ramp('grey')], np.zeros((h, w), int)
        self.a = np.ones((h, w))
        self.raw, self.rawm = np.zeros((h, w, 3)), np.zeros((h, w), bool)
        self.glow, self.ga = np.zeros((h, w, 3)), np.zeros((h, w))
        self.edge, self.ao, self.key = 1.0, 1.0, 1.0
        self.rng = np.random.default_rng(seed)

    STATE = ('tone', 'fine', 'rid', 'a', 'raw', 'rawm', 'glow', 'ga')

    def base(self, r, tone=.5):
        self.ramps.append(ramp(r))
        self.rid[:] = len(self.ramps) - 1
        self.tone[:] = tone
        self.rawm[:] = False

    def fill(self, r, mask, tone=None):
        """mask の所だけ別の色階段に変える。tone 省略なら今の明るさを引き継ぐ。"""
        self.ramps.append(ramp(r))
        self.rid[mask] = len(self.ramps) - 1
        self.rawm[mask] = False
        if tone is not None:
            self.tone[mask] = tone[mask] if isinstance(tone, np.ndarray) else tone

    def put(self, color, mask):
        """陰影を受けない固有色（瞳など）"""
        self.raw[mask] = rgb(color)
        self.rawm[mask] = True

    def relief(self, height, k=1.0):
        """高さの絵 → 左上から照らした明暗を足す。"""
        gy, gx = np.gradient(height) if min(height.shape) > 1 else (np.zeros_like(height),) * 2
        self.tone += k * (gx + gy)

    def q(self, scale=1.0, sy=None):
        """包み座標の雑音用の3次元点"""
        return np.stack([self.s * scale, self.t * (scale if sy is None else sy), np.zeros_like(self.s)], -1)

    def n3(self, freq, seed=0, oct=1):
        return fbm(self.P, freq, self.seed_mat + seed, oct)

    @property
    def seed_mat(self):
        return self.elem.bone.model.seed * 131

    @property
    def si(self):
        return np.floor(self.s * self.dens + 1e-4).astype(int)

    @property
    def ti(self):
        return np.floor(self.t * self.dens + 1e-4).astype(int)


class L:
    """塗りの層。+ で重ね、.on(範囲) で塗る場所を限る。"""

    def __init__(self, *fns):
        self.fns = list(fns)

    def __add__(self, o):
        return L(*self.fns, *(o.fns if isinstance(o, L) else [o]))

    def __call__(self, c):
        for f in self.fns:
            f(c)

    def on(self, *masks, invert=False):
        def f(c):
            m = np.ones((c.h, c.w), bool)
            for k in masks:
                m &= k(c)
            if invert:
                m = ~m
            if not m.any():
                return
            keep = {k: getattr(c, k).copy() for k in Ctx.STATE}
            self(c)
            for k, v in keep.items():
                getattr(c, k)[~m] = v[~m]
        return L(f)


def layer(fn):
    def mk(*a, **k):
        return L(lambda c: fn(c, *a, **k))
    mk.__doc__, mk.__name__ = fn.__doc__, fn.__name__
    return mk


# ---- 範囲 -----------------------------------------------------------------
def band(a, b):
    """上端からの距離 a..b px の帯（包み座標なので4面で揃う）"""
    return lambda c: (c.t >= a) & (c.t < b)


def bottom(a):
    """下端から a px"""
    return lambda c: c.hpx - c.Y <= a


def heights(lo, hi):
    """モデル座標の高さで範囲を決める"""
    return lambda c: (c.P[..., 1] >= lo) & (c.P[..., 1] < hi)


def faces(names):
    return lambda c: np.full((c.h, c.w), c.face in tuple(names))


def rect(x0, y0, x1, y1, face=None):
    """面の左上からの px 矩形"""
    return lambda c: (c.X >= x0) & (c.X < x1) & (c.Y >= y0) & (c.Y < y1) & (face is None or c.face in tuple(face))


def center_band(half):
    """正面中央から左右 half px"""
    return lambda c: np.abs(c.s) < half


def disc(cx, cy, r, face=None):
    return lambda c: ((c.X - cx) ** 2 + (c.Y - cy) ** 2 < r * r) & (face is None or c.face in tuple(face))


def ragged(depth=1.5, freq=.9, seed=5):
    """下端がほつれて欠けた形（この範囲の外を hole() で抜く）"""
    return lambda c: c.hpx - c.Y > depth * np.clip(noise(np.stack([c.s, c.s * 0 + seed, c.s * 0], -1), freq, seed) * 1.6 - .25, 0, 1.2)


@layer
def hole(c, keep):
    """keep の外を透明にする"""
    c.a[~keep(c)] = 0


@layer
def alpha(c, v):
    c.a *= v


# ---- 模様（テクセル単位の小片） ------------------------------------------------
TILES = {
    'seigaiha': ['..####..', '.#....#.', '#..##..#', '#.#..#.#', '##....##', '#......#', '.#....#.', '#.#..#.#'],
    'uroko': ['#.......', '##......', '###.....', '####....', '#####...', '######..', '#######.', '########'],
    'ichimatsu': ['####....'] * 4 + ['....####'] * 4,
    'shippo': ['...##...', '.##..##.', '.#....#.', '#......#', '#......#', '.#....#.', '.##..##.', '...##...'],
    'yagasuri': ['#......#', '##....##', '###..###', '########', '.######.', '..####..', '...##...', '........'],
    'asanoha': ['......#.....', '#.....#.....', '.##...#...##', '...##.#.##..', '.....###....', '...##.#.##..', '.##...#...##', '#.....#.....',
                '#.....#.....', '#..##.#.##..', '###.......##', '#..##...##..', '#....#.#....', '#.....#.....'],
    'kagome': ['#..#....', '.##.....', '.##.....', '#..#..##', '....##..', '..##..##', '##......', '...#....'],
    'hishi': ['...#....', '..#.#...', '.#...#..', '#.....#.', '.#...#..', '..#.#...', '...#....', '........'],
    'kikko': ['..####..', '.#....#.', '#......#', '#......#', '.#....#.', '..####..', '#......#', '#......#'],
    'kasuri': ['........', '..#.....', '.###....', '..#.....', '........', '......#.', '.....###', '......#.'],
    'shima': ['#...'], 'yokoshima': ['#', '.', '.', '.'], 'koushi': ['#####', '#....', '#....', '#....', '#....'],
}


def tile_mask(c, name, ox=0, oy=0, k=1):
    t = np.array([[ch == '#' for ch in r] for r in TILES[name]])
    return t[((c.ti // k + oy) % t.shape[0]), ((c.si // k + ox) % t.shape[1])]


@layer
def wagara(c, name, r=None, tone=None, delta=0.14, ox=0, oy=0, k=1):
    """和柄。r を渡せば別色で、渡さなければ同じ色の明暗(delta)で織り出す。"""
    m = tile_mask(c, name, ox, oy, k)
    if r is None:
        c.tone[m] += delta
    else:
        c.fill(r, m, tone)


@layer
def kumo(c, r=None, delta=.13, freq=.32, seed=3, thick=.055):
    """雲・水の流れるような曲線文様"""
    q = c.q()
    n = fbm(q + noise(q, .5, seed + 9)[..., None] * 1.2, (freq, freq * 1.8, 1), c.seed_mat + seed, 2)
    m = np.abs((n * 5) % 1 - .5) < thick * 5
    if r is None:
        c.tone[m] += delta
    else:
        c.fill(r, m)


@layer
def karakusa(c, r=None, delta=.15, scale=4.0, seed=2, th=.42):
    """唐草。格子ごとに向きの違う渦巻きを茎で繋ぐ。"""
    s, t = c.s / scale, c.t / scale
    i, j = np.floor(s), np.floor(t)
    fx, fy = s - i - .5, t - j - .5
    d = np.where((i + j) % 2 == 0, 1, -1)
    fx = fx * d
    rr, an = np.hypot(fx, fy), np.arctan2(fy, fx)
    spiral = np.abs(rr - (.10 + .30 * ((an / (2 * math.pi)) % 1)))
    stem = np.abs(fy + d * .18 * np.sin(fx * math.pi * 2)) + np.where(rr < .42, 9, 0)
    m = (np.minimum(spiral, stem) * scale * c.dens) < th * 1.35
    if r is None:
        c.tone[m] += delta
    else:
        c.fill(r, m, .5)


# ---- 素材 -----------------------------------------------------------------
@layer
def cloth(c, r='sumi', fold=.5, weave=.5, tone=.5, freq=.55, slant=.25, seed=0, drape=0.0):
    """布。fold=折り目の深さ、slant=折り目の傾き、drape=裾へ向かって増える縦ひだ。"""
    c.base(r, tone)
    q = np.stack([c.s + c.t * slant, c.t * .17, np.zeros_like(c.s)], -1)
    h = fbm(q + noise(q, .6, c.seed_mat + 5 + seed)[..., None] * .9, freq, c.seed_mat + seed, 2)
    rid = 1 - np.abs(2 * h - 1)
    c.tone += (h - .5) * .36 * fold
    c.relief(rid * .62 * fold * 2 / c.dens)
    crease = rid > .955
    c.tone[crease] -= .13 * fold
    if drape:
        w = np.sin(c.s * 2.2 + 2 * noise(q, .4, c.seed_mat + 8 + seed)) * smoothstep(0, max(c.hpx, 1), c.Y)
        c.tone += w * .13 * drape
    c.fine += np.where((c.si + c.ti) % 2 == 0, .018, -.018) * weave
    c.fine += np.where(c.ti % 4 == 0, -.012, 0) * weave


@layer
def leather(c, r='kawa', tone=.48, wear=.6, seed=0):
    """革。ゆるいむら、細かな皺、角の擦れ。"""
    c.base(r, tone)
    c.tone += (c.n3(.7, seed, 2) - .5) * .28
    n = c.n3((1.5, 2.6, 1.5), seed + 3)
    c.tone[np.abs(n - .5) < .035] -= .10
    e = np.minimum(np.minimum(c.ix, c.w - 1 - c.ix), np.minimum(c.iy, c.h - 1 - c.iy))
    if min(c.w, c.h) >= 4:
        c.tone += np.where((e == 0) & (c.n3(1.3, seed + 7) > .45), .16 * wear, 0)
    c.edge = .8


@layer
def steel(c, r='tetsu', angle=20, bands=1.0, tone=.5, scratch=.6, seed=0, period=7.0):
    """鋼。帯状の映り込み（暗→明→鋭い白→中間）と擦り傷。"""
    c.base(r, tone)
    if min(c.wpx, c.hpx) < 1.3 or c.wpx * c.hpx < 5:      # 小さな金具は斜めの光1本だけにする
        c.tone += (.20 - .42 * (c.U * .45 + c.V * .9)) * bands
        c.edge = 1.4
        return
    if c.wpx * c.hpx < 26:
        scratch, period = scratch * .3, max(period, (c.wpx + c.hpx) * .85)
    a = math.radians(angle)
    v = c.s * math.sin(a) + c.t * math.cos(a) + (c.n3(.25, seed) - .5) * .6 + seed * 1.7
    u = (v / period) % 1
    prof = np.interp(u, [0, .16, .30, .36, .44, .62, .80, 1], [-.10, .02, .26, .40, .10, -.16, -.04, -.10])
    c.tone += prof * bands
    n = noise(np.stack([c.s * 3.2 + c.t * 2.4, c.t * .35 - c.s * .3, c.s * 0], -1), 1, c.seed_mat + seed)
    c.tone[n > .86] += .12 * scratch
    c.tone[n < .10] -= .10 * scratch
    c.edge = 1.7


def brass(r='shinchu', **k):
    k.setdefault('period', 5.0)
    return steel(r, **k)


def gold(**k):
    k.setdefault('period', 4.5)
    return steel('kin', **k)


@layer
def lacquer(c, r='sumi', tone=.45, seed=0, at=.22):
    """漆。なめらかな面に鋭い照りが1本。"""
    c.base(r, tone)
    c.tone += .10 * (1 - c.V)
    v = c.V + (c.s * .04)
    c.tone[np.abs(v - at) < .6 / max(c.h, 2)] += .30
    c.tone[np.abs(v - at - 1.2 / max(c.h, 2)) < .5 / max(c.h, 2)] += .10
    c.edge = 1.4


@layer
def wood(c, r='ki', axis='y', tone=.5, seed=0, grain=1.0):
    """木。軸に沿って流れる木目と節。"""
    c.base(r, tone)
    al, ac = (c.t, c.s) if axis == 'y' else (c.s, c.t)
    q = np.stack([ac * 1.7, al * .16, ac * 0 + seed], -1)
    n = fbm(q, 1.0, c.seed_mat + seed, 2)
    k = (n * 6) % 1
    c.tone += (np.abs(k - .5) - .25) * .42 * grain
    c.tone[k < .12] -= .10 * grain
    c.tone += (noise(q * [1, 6, 1], 1, c.seed_mat + 7) - .5) * .10


@layer
def bandage(c, r='hotai', width=1.35, slant=.22, tone=.54, seed=0, dirt=.5):
    """包帯。斜めに巻いた帯の重なり。"""
    c.base(r, tone)
    v = (c.t + np.abs((c.s + 40) % 8 - 4) * slant * 1.2 + .15 * np.sin(c.s * 1.3)) / width
    f, i = v % 1, np.floor(v)
    px = 1 / (width * c.dens)
    c.tone += (f - .5) * -.10
    c.tone[f > 1 - px * 1.05] -= .24
    c.tone[f < px * 1.05] += .10
    c.tone += (noise(np.stack([i, i * 0, i * 0], -1), 1.7, seed) - .5) * .10
    c.tone -= smoothstep(.58, .85, c.n3(.5, seed + 4, 2)) * .22 * dirt
    c.fine += np.where(c.si % 2 == 0, .012, -.012)
    c.edge = .6


@layer
def skin(c, r='hada', tone=.52, blush=0.0, muscle=0.0):
    c.base(r, tone)
    c.tone += (c.n3(.35, 11) - .5) * .07
    if muscle:
        h = np.sin(c.s * 1.5) * .5 + np.cos(c.t * 1.1 + .6) * .4
        c.relief(h * .10 * muscle)
    c.edge, c.ao = .55, .85


@layer
def hair(c, r='sumi', tone=.44, ring=None, seed=0, flow=.22, tip=None, tipc=None):
    """髪。縦に流れる束、艶の輪(ring=モデルの高さ)、毛先の色(tipc)。"""
    c.base(r, tone)
    along, across = (c.Y, c.X) if c.surf else (c.t, c.s)
    if c.face == 'u' or c.face == 'd':
        along, across = c.P[..., 2], c.P[..., 0]
    q = np.stack([across * 1.55 + along * flow, along * .20, across * 0 + seed], -1)
    n = noise(q, 1, c.seed_mat + seed)
    fine = noise(q * [2.4, 1, 1], 1, c.seed_mat + seed + 3)
    c.tone += (n - .5) * .46 + (fine - .5) * .16
    c.tone[np.abs(n - .5) < .05] -= .08
    if ring is not None:
        j = (noise(np.stack([across * 1.9, across * 0, across * 0], -1), 1, seed + 9) - .5) * 1.5
        d = np.abs(c.P[..., 1] - ring - j) if not c.surf else np.abs(c.V - .28 - j * .1) * 4
        c.tone += np.where(d < .50, .30, np.where(d < .95, .12, 0))
    if tip:
        m = c.V > 1 - tip * (.75 + .5 * n)
        if tipc is not None:
            c.fill(tipc, m)
        else:
            c.tone += np.where(m, .12, 0)
    c.edge = .7


@layer
def fur(c, r='shiro', tone=.55, length=1.6, seed=0, lie='down', dark=.5):
    """毛並み。互い違いに重なる毛束の先を描く。"""
    c.base(r, tone)
    a, b = (c.Y, c.X) if c.surf or c.face in tuple('nsew') and lie == 'down' else (c.X, c.Y) if c.face in tuple('nsew') else (c.P[..., 2], c.P[..., 0])
    if lie == 'back' and c.face in tuple('ew'):
        a, b = c.P[..., 2] + c.t * .35, c.t
    w = .95
    row = np.floor(a / length * 1.0)
    best = np.zeros_like(a)
    tone = np.zeros_like(a)
    for dr in (0, 1):
        rr = row - dr
        off = _h1(rr, seed) * w
        col = np.floor((b + off) / w)
        fx = (b + off) / w - col
        jit = _h1(rr * 31 + col, seed + 1)
        fy = (a - rr * length) / length - jit * .35
        tipw = np.clip(1.15 - fy * .85, 0, 1)            # 先ほど細い
        ins = (np.abs(fx - .5) * 2 < tipw) & (fy < 1.35) & (fy > -.4)
        sh = (jit - .5) * .16 + (.5 - fx) * .16 + np.where(fy > .85, .14, 0)
        use = ins & (best < 2 - dr)
        tone = np.where(use, sh, tone)
        best = np.where(use, 2 - dr, best)
    c.tone += tone - np.where(best == 0, .20 * dark, np.where(best == 1, .06 * dark, 0))
    c.tone += (c.n3(.4, seed, 2) - .5) * .16
    c.edge = .35


def _h1(x, seed=0):
    x = np.asarray(x, float)
    return noise(np.stack([x * 1.0 + .5, x * 0 + .5, x * 0 + .5], -1) * 7.31, 1, seed + 77) if False else ((np.sin(x * 127.1 + seed * 311.7) * 43758.5453) % 1)


@layer
def feather(c, r='sumi', tone=.45, w=1.6, l=2.0, seed=0, tipc=None, shaft=True):
    """羽の重なり。丸い先と羽軸。"""
    c.base(r, tone)
    a, b = (c.Y, c.X) if c.surf or c.face in tuple('nsew') else (c.P[..., 2], c.P[..., 0])
    row = np.floor(a / l)
    done = np.zeros(a.shape, bool)
    for dr in (0, 1):
        rr = row - dr
        off = (rr % 2) * w * .5
        col = np.floor((b + off) / w)
        fx = ((b + off) / w - col - .5) * 2
        fy = (a - rr * l) / l
        lim = 1.0 + .45 * np.sqrt(np.clip(1 - fx * fx, 0, 1))
        ins = (fy < lim) & ~done
        j = _h1(rr * 13 + col, seed)
        t = (j - .5) * .14 - fx * .06 - fy * .10
        t = np.where(lim - fy < .75 / (l * c.dens) * 1.6, t + .20, t)
        if shaft:
            t = np.where(np.abs(fx) * w * c.dens < .8, t + .08, t)
        c.tone[ins] += t[ins]
        if tipc is not None:
            m = ins & (lim - fy < .42)
            c.fill(tipc, m)
        done |= ins
    c.edge = .5


@layer
def scales(c, r='matsu', tone=.5, w=1.5, l=1.2, seed=0):
    """鱗。1枚ずつ丸みと縁の照り。"""
    c.base(r, tone)
    row = np.floor(c.t / l)
    done = np.zeros(c.s.shape, bool)
    for dr in (0, 1):
        rr = row - dr
        col = np.floor(c.s / w + (rr % 2) * .5)
        fx = (c.s / w + (rr % 2) * .5 - col - .5) * 2
        fy = (c.t - rr * l) / l
        lim = 1 + .5 * np.sqrt(np.clip(1 - fx * fx, 0, 1))
        ins = (fy < lim) & ~done
        t = (_h1(rr * 7 + col, seed) - .5) * .14 - fx * .10 + np.where(lim - fy < .30, .18, -.02) - np.where(fy < .25, .12, 0)
        c.tone[ins] += t[ins]
        done |= ins
    c.edge = .8


@layer
def stone(c, r='ishi', tone=.5, seed=0, crack=.6):
    c.base(r, tone)
    c.tone += (c.n3(.45, seed, 3) - .5) * .55
    h = c.n3(.8, seed + 2, 2)
    c.relief(h * 1.2 * 2 / c.dens)
    n = fbm(c.P + (c.n3(.7, seed + 5)[..., None] - .5) * 2, .38, c.seed_mat + seed + 6, 2)
    m = np.abs(n - .5) < .016 * crack * 2
    c.tone[m] -= .30
    c.edge = 1.3


@layer
def sand(c, r='suna', tone=.52, seed=0, flow=.5):
    """砂。風紋と細粒。"""
    c.base(r, tone)
    v = c.t * 1.5 + 2.4 * fbm(c.P, (.35, .25, .35), c.seed_mat + seed, 2)
    c.relief(np.sin(v * 2.4) * .16 * flow * 2 / c.dens)
    c.fine += (c.rng.random((c.h, c.w)) - .5) * .05


@layer
def porcelain(c, tone=.60, seed=0):
    """白磁。青みの影と小さな照り、ところどころ貫入。"""
    c.base('gofun', tone)
    c.tone += (c.n3(.3, seed) - .5) * .12
    n = fbm(c.P, .55, c.seed_mat + seed + 4, 2)
    c.tone[np.abs(n - .5) < .010] -= .14
    c.edge, c.key = 1.4, 1.2


@layer
def bone(c, r='hone', tone=.54, seed=0):
    c.base(r, tone)
    n = noise(np.stack([c.s * 1.8, c.t * .3, c.s * 0], -1), 1, c.seed_mat + seed)
    c.tone += (n - .5) * .26 + (c.n3(.5, seed + 2, 2) - .5) * .20
    c.tone[c.n3(1.6, seed + 5) > .84] -= .22
    c.edge = 1.0


@layer
def ink(c, tone=.30, seed=0, wet=.5):
    """墨。濃淡の滲みと筆の掠れ。"""
    c.base('sumi', tone)
    n = c.n3((.5, .3, .5), seed, 3)
    c.tone += (n - .5) * .7
    c.tone[n > .66] += .16 * wet
    dry = noise(np.stack([c.s * 2.6, c.t * .22, c.s * 0], -1), 1, c.seed_mat + seed + 4)
    c.tone[dry > .80] += .18
    c.edge = .5


@layer
def paper(c, r='washi', tone=.55, seed=0):
    c.base(r, tone)
    c.tone += (c.n3(.6, seed, 2) - .5) * .16
    n = noise(np.stack([c.s * .9 + c.t, c.t * 2.8 - c.s, c.s * 0], -1), 1, c.seed_mat + seed)
    c.tone[n > .90] -= .08
    c.edge = .7


@layer
def rope(c, r='shu', pitch=1.0, tone=.5, seed=0, along='y'):
    """撚り縄。斜めの山を描く。along は縄の伸びる向き（画像の y か x）。"""
    c.base(r, tone)
    a, b = (c.Y, c.X) if along == 'y' else (c.X, c.Y)
    f = ((a + b * .8) / max(pitch, getattr(c, 'min_pitch', 0))) % 1
    c.tone += np.interp(f, [0, .15, .45, .8, 1], [-.26, .02, .20, -.02, -.26])
    c.edge = .2


@layer
def straw(c, r='wara', tone=.5, seed=0, axis='y', bind=2.4):
    """藁・菅。細い筋を束ねて横糸で編む。"""
    c.base(r, tone)
    a, b = (c.Y, c.X) if axis == 'y' else (c.X, c.Y)
    n = noise(np.stack([b * 2.4, a * .25, b * 0], -1), 1, c.seed_mat + seed)
    c.tone += (n - .5) * .5
    if bind:
        c.tone[(a % bind) < 1 / c.dens] -= .20
        c.tone[((a - 1 / c.dens) % bind) < 1 / c.dens] += .10


@layer
def chainmail(c, r='tetsu', back='kuro', tone=.55):
    """鎖帷子・網の肌着。菱の網目。"""
    c.base(back, .36)
    a, b = (c.si + c.ti) % 4, (c.si - c.ti) % 4
    m = (a == 0) | (b == 0)
    c.fill(r, m, tone)
    c.tone[(a == 0) & (b == 0)] += .20
    c.edge = .2


@layer
def netting(c, r='kuro', under='hada'):
    """肌の透ける網目"""
    c.base(under, .46)
    m = ((c.si + c.ti) % 4 == 0) | ((c.si - c.ti) % 4 == 0)
    c.fill(r, m, .5)
    c.edge = .2


@layer
def flat(c, r, tone=.5, edge=1.0):
    c.base(r, tone)
    c.edge = edge


@layer
def ember(c, r=(0x7A1E0C, 0xF0701C, 0xFFE08A), tone=.5, amount=1.0, seed=0):
    """熾火。発光層にも描く。"""
    c.base(r, tone)
    c.tone += (c.n3(.7, seed, 3) - .5) * .9
    c.glow[:] = ramp(r)(c.tone)
    c.ga[:] = amount


# ---- 飾り -----------------------------------------------------------------
@layer
def tone(c, d):
    c.tone += d


@layer
def color(c, r, t=None):
    """模様や陰影はそのままに、色だけ差し替える（.on() と組み合わせる）"""
    c.fill(r, np.ones((c.h, c.w), bool), t)


@layer
def grad(c, amount=-.15, a=0.0, b=1.0):
    """上から下への明暗"""
    c.tone += amount * smoothstep(a, b, c.V)


@layer
def hem(c, r=None, width=None, delta=.16, sides='b', line=True):
    """縁取り。sides は b(下) t(上) l r の組。r 省略なら同色の明るい縁＋暗い縫い線。"""
    w = 1 if width is None else max(1, int(round(width * c.dens)))
    d = {'b': c.h - 1 - c.iy, 't': c.iy, 'l': c.ix, 'r': c.w - 1 - c.ix}
    m = np.zeros((c.h, c.w), bool)
    n = m.copy()
    for s in sides:
        m |= d[s] < w
        n |= d[s] == w
    n &= ~m
    if r is None:
        c.tone[m] += delta
    else:
        c.fill(r, m, .56)
    if line:
        c.tone[n] -= .16


@layer
def stitch(c, r=None, inset=.75, sides='btlr', every=3):
    """縫い目の点線"""
    k = max(1, int(round(inset * c.dens)))
    d = {'b': c.h - 1 - c.iy, 't': c.iy, 'l': c.ix, 'r': c.w - 1 - c.ix}
    m = np.zeros((c.h, c.w), bool)
    inside = np.ones((c.h, c.w), bool)
    for s in sides:
        inside &= d[s] >= k
    for s in sides:
        m |= (d[s] == k) & (((c.ix if s in 'bt' else c.iy) % every) != 0)
    m &= inside
    if r is None:
        c.tone[m] += .20
    else:
        c.fill(r, m, .6)


@layer
def stripe(c, r, a, b, tone=None, axis='t'):
    """包み座標での帯。axis='t' は横帯、's' は縦帯"""
    v = c.t if axis == 't' else c.s
    c.fill(r, (v >= a) & (v < b), tone)


@layer
def line(c, y=None, x=None, d=-.22):
    """1画素の溝と、その下(右)の明線。y,x は面の左上からの px"""
    if y is not None:
        k = int(round(y * c.dens))
        c.tone[c.iy == k] += d
        c.tone[c.iy == k + 1] -= d * .55
    if x is not None:
        k = int(round(x * c.dens))
        c.tone[c.ix == k] += d
        c.tone[c.ix == k + 1] -= d * .55


@layer
def rivets(c, pts, r=None, size=1):
    """鋲。pts は面の左上からの px"""
    for x, y in pts:
        i, j = int(x * c.dens), int(y * c.dens)
        m = (c.ix >= i) & (c.ix < i + size) & (c.iy >= j) & (c.iy < j + size)
        if r is not None:
            c.fill(r, m, .6)
        c.tone[m] += .22
        c.tone[(c.ix >= i) & (c.ix < i + size) & (c.iy == j + size)] -= .22


@layer
def art(c, rows, colors, at=None, face=None, k=1, flip=False, tone=None, engrave=0.0):
    """文字絵を貼る。rows=文字列の並び、colors={文字: 色 | ('put',色) | ('tone',差) | ('glow',色)}。at=左上(px)。省略で中央。
    engrave>0 なら '#' を彫り込みにする。"""
    if face is not None and c.face not in tuple(face):
        return
    H, W = len(rows) * k, max(len(r) for r in rows) * k
    ox, oy = ((c.w - W) // 2, (c.h - H) // 2) if at is None else (int(round(at[0] * c.dens)), int(round(at[1] * c.dens)))
    x, y = (c.ix - ox) // k, (c.iy - oy) // k
    if flip:
        x = W // k - 1 - x
    g = np.full((c.h, c.w), ' ')
    for j, r in enumerate(rows):
        for i, ch in enumerate(r):
            if ch not in ' .':
                g[(x == i) & (y == j)] = ch
    if engrave:
        m = g == '#'
        c.tone[m] -= .30 * engrave
        below = np.zeros_like(m)
        below[1:] = m[:-1]
        c.tone[below & ~m] += .20 * engrave
        return
    for ch, v in colors.items():
        m = g == ch
        if not m.any():
            continue
        if isinstance(v, tuple) and v[0] == 'put':
            c.put(v[1], m)
        elif isinstance(v, tuple) and v[0] == 'tone':
            c.tone[m] += v[1]
        elif isinstance(v, tuple) and v[0] == 'glow':
            c.put(v[1], m)
            c.glow[m] = rgb(v[1])
            c.ga[m] = 1
        else:
            c.fill(v, m, .5 if tone is None else tone)


@layer
def splash(c, r='sumi', amount=.5, freq=.8, seed=0, tone=None):
    """飛沫・汚れ・血・苔。大きな塊と小さな点。"""
    n = c.n3(freq, seed + 40, 3)
    m = n > 1 - amount * .55
    c.fill(r, m, tone)


@layer
def dirt(c, r='kuri', height=2.0, amount=.8, seed=0):
    """下端から上がる土汚れ"""
    n = c.n3((1.1, .4, 1.1), seed + 21, 2)
    m = (c.hpx - c.Y) < height * (n * 1.6 - .1) * amount
    c.tone[m] -= .07
    c.fill(r, m & (n > .42))


@layer
def scratches(c, n=3, seed=0, d=.24):
    """斜めの切り傷"""
    rg = np.random.default_rng(c.seed_mat + seed)
    for _ in range(n):
        x, y, l, a = rg.random() * c.w, rg.random() * c.h, 2 + rg.random() * 4, rg.uniform(.4, 1.1) * rg.choice([-1, 1])
        for t in np.linspace(0, l, int(l * 2) + 1):
            i, j = int(x + t * math.cos(a)), int(y + abs(t * math.sin(a)))
            if 0 <= i < c.w and 0 <= j < c.h:
                c.tone[j, i] -= d
                if j + 1 < c.h:
                    c.tone[j + 1, i] += d * .6


@layer
def paint(c, fn):
    """自由な塗り: fn(c)"""
    fn(c)


@layer
def glow(c, col, mask=None, amount=1.0):
    m = mask(c) if mask else np.ones((c.h, c.w), bool)
    c.glow[m] = rgb(col)
    c.ga[m] = amount


# ---- 焼き込み ---------------------------------------------------------------
def _fib(n):
    i = np.arange(n) + .5
    phi = np.arcsin(np.sqrt(i / n))
    th = math.pi * (1 + 5 ** .5) * i
    return np.stack([np.cos(th) * np.sin(phi), np.sin(th) * np.sin(phi), np.cos(phi)], 1)


_DIRS = _fib(32)


@njit(cache=True, fastmath=True)
def _occlude(P, N, A, E1, E2, w, dirs, maxd):
    out = np.ones(P.shape[0])
    for i in range(P.shape[0]):
        nx, ny, nz = N[i]
        if abs(ny) < .9:
            tx, ty, tz = -nz, 0.0, nx
        else:
            tx, ty, tz = 0.0, nz, -ny
        l = math.sqrt(tx * tx + ty * ty + tz * tz) + 1e-12
        tx /= l; ty /= l; tz /= l
        bx, by, bz = ny * tz - nz * ty, nz * tx - nx * tz, nx * ty - ny * tx
        ox, oy, oz = P[i, 0] + nx * .03, P[i, 1] + ny * .03, P[i, 2] + nz * .03
        occ = 0.0
        for d in range(dirs.shape[0]):
            a, b, c = dirs[d]
            dx, dy, dz = tx * a + bx * b + nx * c, ty * a + by * b + ny * c, tz * a + bz * b + nz * c
            best, bw = maxd, 0.0
            for k in range(A.shape[0]):
                e1, e2 = E1[k], E2[k]
                px, py, pz = dy * e2[2] - dz * e2[1], dz * e2[0] - dx * e2[2], dx * e2[1] - dy * e2[0]
                det = e1[0] * px + e1[1] * py + e1[2] * pz
                if abs(det) < 1e-9:
                    continue
                inv = 1.0 / det
                sx, sy, sz = ox - A[k, 0], oy - A[k, 1], oz - A[k, 2]
                u = (sx * px + sy * py + sz * pz) * inv
                if u < 0 or u > 1:
                    continue
                qx, qy, qz = sy * e1[2] - sz * e1[1], sz * e1[0] - sx * e1[2], sx * e1[1] - sy * e1[0]
                v = (dx * qx + dy * qy + dz * qz) * inv
                if v < 0 or u + v > 1:
                    continue
                t = (e2[0] * qx + e2[1] * qy + e2[2] * qz) * inv
                if t > 0 and t < best:
                    best, bw = t, w[k]
            f = 1 - best / maxd
            occ += bw * f
        out[i] = 1 - occ / dirs.shape[0]
    return out


AO_DIST = 3.2


def bake(model, patch, w, h, bone_m, occ, seed):
    c = Ctx(patch, w, h, seed, bone_m)
    patch.mat(c)
    T = c.tone.copy()
    ny = c.WN[..., 1]
    # 上面を明るく、下面を暗く。側面は上から下へわずかに落とす
    T += c.key * (np.where(ny > .5, .07, 0) + np.where(ny < -.5, -.15, 0) - .05 * c.V * (np.abs(ny) <= .5))
    # 箱の縁: 上と左の明線、下の暗線
    if not c.surf and c.edge:
        k = c.edge
        if c.h >= 4 and c.face != 'd':
            T[0] += .10 * k
            T[-1] -= .07 * k
        if c.w >= 4 and c.face != 'd':
            T[1:, 0] += .05 * k
            T[1:, -1] -= .04 * k
    if occ is not None and len(occ['P']):
        tri = occ['P']
        W = c.W.reshape(-1, 3)
        lo, hi = W.min(0) - AO_DIST, W.max(0) + AO_DIST
        tmin, tmax = occ.setdefault('min', tri.min(1)), occ.setdefault('max', tri.max(1))
        near = ((tmax >= lo) & (tmin <= hi)).all(1)
        if near.any():
            t = tri[near]
            bones = [b for b, k in zip(occ['bone'], near) if k]
            me = patch.elem.bone
            par = me.parent
            kin = {me.name, par} | {n for n in model.order if model.bones[n].parent == me.name}
            ww = np.array([1.0 if b in kin else .55 for b in bones])
            ao = _occlude(W, c.WN.reshape(-1, 3), t[:, 0].copy(), t[:, 1] - t[:, 0], t[:, 2] - t[:, 0], ww, _DIRS, AO_DIST).reshape(h, w)
            T -= (1 - ao) * .62 * c.ao
    col = np.zeros((h, w, 3))
    for i, r in enumerate(c.ramps):
        m = c.rid == i
        if m.any():
            col[m] = r(T[m])
    col = np.clip(col * (1 + c.fine[..., None] * 1.6), 0, 1)
    if c.rawm.any():
        col[c.rawm] = c.raw[c.rawm]
    a = np.where(c.a >= .5, 1, 0) if c.a.min() > .98 or c.a.max() <= 1 and set(np.unique(c.a)) <= {0., 1.} else c.a
    rgba = np.dstack([np.round(col * 255), np.round(a * 255)]).astype(np.uint8)
    rgba[a <= 0] = 0
    g = np.dstack([np.round(np.clip(c.glow, 0, 1) * 255), np.round(np.clip(c.ga, 0, 1) * a * 255)]).astype(np.uint8)
    g[g[..., 3] == 0] = 0
    return rgba, g
