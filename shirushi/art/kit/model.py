"""
模型を組む道具。形を置く → 隅の陰を焼く → 絵を塗る → 詰める → 書き出す、を一度に行う。

    from kit.model import Model, xf
    from kit import mats as M, palette as C

    m = Model('w01')
    b = m.bone('root')
    b.box((-1, 0, -1), (1, 8, 1), M.wood(C.SPRUCE))
    m.save()

座標は模型の絶対座標[px]（16px=1ブロック）。上 +Y、正面 +Z、人物の右手側 −X。
絵は 1px = density テクセル（既定 2）。画素に揃えた、にじみのない絵になる。
材質は「面 S を受け取って塗る関数」。kit/mats.py に基本の材質、S の使い方は class Face を参照。
"""
import json
import math
from collections import OrderedDict

import numpy as np
from PIL import Image

from . import ao as AO
from . import noise as N
from .palette import Ramp
from .paths import ROOT, out

GLOW, DOUBLE, TRANSLUCENT, NEAR, MID, FAR, LOW = 1, 2, 4, 8, 16, 32, 64
LOD = {None: 0, 'near': NEAR, 'mid': MID, 'far': FAR, 'low': LOW}


def euler(r):
    """度 (x,y,z) → 回転行列。エンジンと同じ ZYX 順。"""
    x, y, z = (math.radians(v) for v in r)
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return rz @ ry @ rx


def xf(pos=(0, 0, 0), rot=(0, 0, 0), pivot=(0, 0, 0), scale=1.0):
    """形を置く位置と傾き。pivot を中心に回してから pos だけずらす。"""
    m = np.eye(4)
    s = np.diag(np.broadcast_to(np.asarray(scale, float), 3))
    m[:3, :3] = euler(rot) @ s
    p = np.asarray(pivot, float)
    m[:3, 3] = np.asarray(pos, float) + p - m[:3, :3] @ p
    return m


def aim(a, b, roll=0.0):
    """a から b へ向く変換（局所の −Y が a→b）。長さは変えない。"""
    a, b = np.asarray(a, float), np.asarray(b, float)
    d = b - a
    y = -d / np.linalg.norm(d)
    ref = np.array([0, 0, 1.0]) if abs(y[2]) < 0.95 else np.array([0, 1.0, 0])
    x = np.cross(y, ref); x /= np.linalg.norm(x)
    z = np.cross(x, y)
    c, s = math.cos(math.radians(roll)), math.sin(math.radians(roll))
    m = np.eye(4)
    m[:3, 0], m[:3, 1], m[:3, 2], m[:3, 3] = x * c - z * s, y, x * s + z * c, a
    return m


def _apply(m, p):
    p = np.asarray(p, float)
    return p if m is None else p @ m[:3, :3].T + m[:3, 3]


def _unit(v):
    v = np.asarray(v, float)
    n = np.linalg.norm(v, axis=-1, keepdims=True)
    return v / np.where(n < 1e-12, 1, n)


def _newell(p):
    q = np.roll(p, -1, 0)
    return _unit(np.array([((p[:, 1] - q[:, 1]) * (p[:, 2] + q[:, 2])).sum(), ((p[:, 2] - q[:, 2]) * (p[:, 0] + q[:, 0])).sum(), ((p[:, 0] - q[:, 0]) * (p[:, 1] + q[:, 1])).sum()]))


def _frame(n):
    """面の法線 → 絵の右向き・下向き。上を向く面は正面側が絵の下。"""
    if n[1] > 0.985:
        v = np.array([0, 0, 1.0])
    elif n[1] < -0.985:
        v = np.array([0, 0, -1.0])
    else:
        v = np.array([0, -1.0, 0])
    v = _unit(v - n * np.dot(v, n))
    return np.cross(n, v), v


def _ears(uv):
    """二次元の多角形（凹みも可）を三角形へ。uv は下向きvの座標。"""
    n = len(uv)
    idx = list(range(n))
    area = sum(uv[i][0] * uv[(i + 1) % n][1] - uv[(i + 1) % n][0] * uv[i][1] for i in range(n))
    s = 1 if area > 0 else -1

    def cr(a, b, c):
        return s * ((b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]))

    out_ = []
    guard = 0
    while len(idx) > 3 and guard < 5000:
        guard += 1
        for k in range(len(idx)):
            i, j, l = idx[k - 1], idx[k], idx[(k + 1) % len(idx)]
            if cr(uv[i], uv[j], uv[l]) <= 1e-9:
                continue
            if any(cr(uv[i], uv[j], uv[o]) > -1e-9 and cr(uv[j], uv[l], uv[o]) > -1e-9 and cr(uv[l], uv[i], uv[o]) > -1e-9 for o in idx if o not in (i, j, l)):
                continue
            out_.append((i, j, l))
            idx.pop(k)
            break
        else:
            break
    if len(idx) == 3:
        out_.append(tuple(idx))
    return out_


class Patch:
    """絵の一枚に対応する面の集まり。"""

    def __init__(s, bone, shape, face, mat, flags, seed):
        s.bone, s.shape, s.face, s.mat, s.flags, s.seed = bone, shape, face, mat, flags, seed
        s.src = None      # 絵を共有する相手
        s.cast = True
        s.cols = None     # 曲面で列ごとに角が立つか
        s.poly = None
        s.skin = None     # 骨 → 重みの格子（皮のように曲がる面）
        s.NN = None       # 頂点の法線（なめらかな陰影）


class Face:
    """
    材質が塗る一枚の面。配列はすべて (縦, 横) のテクセル並び。

    位置を知る:
      S.x, S.y   面の中央からの横[px]（見た目の右が +）と、上端からの縦[px]
      S.u, S.v   左上からの[px]     S.W, S.H  面の大きさ[px]
      S.P        模型の中の位置      S.Q  形ごとの局所の位置      S.L  それを 0..1 にしたもの
      S.N        面の向き           S.face  'front','back','right','left','top','bottom','side' など
      S.ao       隅の陰 0..1        S.edge  いちばん近い角までの距離[px]（S.et 上 S.eb 下 S.el 左 S.er 右）
      S.rng      この面専用の乱数

    塗る（値 v は段の中の明るさ 0..1、0.5 が地の色）:
      S.base(段, v)                 全面を塗る
      S.add(量, mask)               明るさを足す
      S.put(mask, 段, v, glow=…)    一部を塗る。glow は発光、alpha は透け、lit=False で陰影なし
      S.emboss(高さ, k)             凹凸の陰影を足す
      mask を作る: S.rect S.disc S.line S.stroke S.polygon S.ring、 S.noise(大きさ[px])
    """

    def __init__(s, p, model):
        s.patch, s.model, s.face, s.shape = p, model, p.face, p.shape
        s.W, s.H, tw, th = p.W, p.H, p.tw, p.th
        s.d = model.density
        s.px = 1.0 / model.density
        i, j = np.meshgrid(np.arange(tw), np.arange(th))
        s.i, s.j = i, j
        s.u, s.v = (i + 0.5) / tw * p.W, (j + 0.5) / th * p.H
        s.x, s.y = s.u - p.W / 2, s.v
        big = np.full(s.u.shape, 99.0)
        s.et, s.eb, s.el, s.er = big.copy(), big.copy(), big.copy(), big.copy()
        if p.poly is not None:
            s.P = p.o + s.u[..., None] * p.ua + s.v[..., None] * p.va
            s.Q = p.lo_ + s.u[..., None] * p.lua + s.v[..., None] * p.lva
            s.N = np.broadcast_to(p.n, s.P.shape)
            uv = p.poly
            for a, b in zip(uv, np.roll(uv, -1, 0)):
                e = b - a
                l = np.hypot(*e)
                if l < 1e-6:
                    continue
                t = np.clip(((s.u - a[0]) * e[0] + (s.v - a[1]) * e[1]) / (l * l), 0, 1)
                d = np.hypot(s.u - a[0] - t * e[0], s.v - a[1] - t * e[1])
                ox, oy = -e[1] / l, e[0] / l  # 辺の外向き（表から見て反時計回り、vは下向き）
                for arr, k in ((s.et, -oy), (s.eb, oy), (s.el, -ox), (s.er, ox)):
                    if k > 0.707:
                        np.minimum(arr, d, out=arr)
        else:
            cu = np.clip(np.searchsorted(p.U, s.u[0], 'right') - 1, 0, len(p.U) - 2)
            cv = np.clip(np.searchsorted(p.V, s.v[:, 0], 'right') - 1, 0, len(p.V) - 2)
            fu = (s.u[0] - p.U[cu]) / np.maximum(1e-9, p.U[cu + 1] - p.U[cu])
            fv = (s.v[:, 0] - p.V[cv]) / np.maximum(1e-9, p.V[cv + 1] - p.V[cv])

            def lerp(G):
                a, b = G[cv][:, cu], G[cv][:, cu + 1]
                c, d = G[cv + 1][:, cu], G[cv + 1][:, cu + 1]
                x, y = fu[None, :, None], fv[:, None, None]
                return (a * (1 - x) + b * x) * (1 - y) + (c * (1 - x) + d * x) * y

            s.P, s.Q = lerp(p.G), lerp(p.GL)
            s.N = p.GN[cv][:, cu] if p.NN is None else _unit(lerp(p.NN))
            s.cu, s.cv = np.broadcast_to(cu, s.u.shape), np.broadcast_to(cv[:, None], s.u.shape)
            if p.ends[0]:
                s.et = s.v.copy()
            if p.ends[1]:
                s.eb = p.H - s.v
            if p.cols is not None:
                for k, hard in enumerate(p.cols):
                    if hard:
                        dd = s.u - p.U[k]
                        s.el = np.where(dd >= 0, np.minimum(s.el, dd), s.el)
                        s.er = np.where(dd < 0, np.minimum(s.er, -dd), s.er)
        s.edge = np.minimum(np.minimum(s.et, s.eb), np.minimum(s.el, s.er))
        rng = np.maximum(1e-6, p.hi - p.lo)
        s.L = (s.Q - p.lo) / rng
        s.size = rng
        s.rng = np.random.default_rng(p.seed)
        s.ao = np.ones(s.u.shape)
        # 塗り先
        s.ramps, s.which = [], np.zeros(s.u.shape, int)
        s.val = np.full(s.u.shape, 0.5)
        s.rgb = np.full(s.u.shape + (3,), np.nan)
        s.glow, s.alpha, s.lit = np.zeros(s.u.shape), np.ones(s.u.shape), np.ones(s.u.shape)
        f = model.finish
        s.k_ao, s.k_edge, s.k_top, s.k_grad, s.dither = f['ao'], f['edge'], f['top'], f['grad'], f['dither']

    # ---- 塗る ----
    def _ramp(s, r):
        if not isinstance(r, Ramp):
            r = Ramp.of(r) if isinstance(r, str) else Ramp(*r)
        for i, q in enumerate(s.ramps):
            if q is r:
                return i
        s.ramps.append(r)
        return len(s.ramps) - 1

    def base(s, ramp, v=0.5):
        s.which[:] = s._ramp(ramp)
        s.val[:] = v
        s.rgb[:] = np.nan
        return s

    def add(s, d, mask=None):
        s.val += d if mask is None else np.where(mask, d, 0)
        return s

    def put(s, mask, ramp=None, v=None, add=None, glow=None, alpha=None, lit=None, rgb=None):
        mask = np.asarray(mask, bool)
        if ramp is not None:
            s.which = np.where(mask, s._ramp(ramp), s.which)
            s.rgb[mask] = np.nan
        if v is not None:
            s.val = np.where(mask, v, s.val)
        if add is not None:
            s.val = np.where(mask, s.val + add, s.val)
        if glow is not None:
            s.glow = np.where(mask, glow, s.glow)
        if alpha is not None:
            s.alpha = np.where(mask, alpha, s.alpha)
        if lit is not None:
            s.lit = np.where(mask, float(lit), s.lit)
        if rgb is not None:
            from .color import rgb as hx
            s.rgb[mask] = hx(rgb) if isinstance(rgb, str) else rgb
        return s

    def emboss(s, h, k=0.2, mask=None):
        """高さ h の凹凸に左上から光を当てる。"""
        gy, gx = np.gradient(np.asarray(h, float)) if min(h.shape) > 1 else (np.zeros(h.shape), np.zeros(h.shape))
        return s.add(np.clip((gx * 0.55 + gy) * k, -0.4, 0.4), mask)

    def finishk(s, ao=None, edge=None, top=None, grad=None, dither=None):
        """仕上げの強さを、この面だけ変える。"""
        if ao is not None: s.k_ao = ao
        if edge is not None: s.k_edge = edge
        if top is not None: s.k_top = top
        if grad is not None: s.k_grad = grad
        if dither is not None: s.dither = dither
        return s

    # ---- 形 ----  x は中央から、y は上端から[px]
    def rect(s, x0, y0, x1, y1):
        return (s.x >= x0) & (s.x < x1) & (s.y >= y0) & (s.y < y1)

    def disc(s, cx, cy, rx, ry=None):
        return ((s.x - cx) / rx) ** 2 + ((s.y - cy) / (ry or rx)) ** 2 <= 1

    def ring(s, cx, cy, r, w):
        return np.abs(np.hypot(s.x - cx, s.y - cy) - r) <= w / 2

    def seg(s, x0, y0, x1, y1):
        """線分までの距離と、線分上の位置 0..1"""
        dx, dy = x1 - x0, y1 - y0
        t = np.clip(((s.x - x0) * dx + (s.y - y0) * dy) / max(1e-9, dx * dx + dy * dy), 0, 1)
        return np.hypot(s.x - x0 - t * dx, s.y - y0 - t * dy), t

    def line(s, x0, y0, x1, y1, w=0.5):
        return s.seg(x0, y0, x1, y1)[0] <= w / 2

    def stroke(s, pts):
        """太さの変わる筆の線。pts = [(x, y, 太さ), …]"""
        m = np.zeros(s.u.shape, bool)
        for (x0, y0, w0), (x1, y1, w1) in zip(pts[:-1], pts[1:]):
            d, t = s.seg(x0, y0, x1, y1)
            m |= d <= (w0 + (w1 - w0) * t) / 2
        return m

    def polygon(s, pts):
        m = np.zeros(s.u.shape, bool)
        for (x0, y0), (x1, y1) in zip(pts, pts[1:] + pts[:1]):
            c = (y0 > s.y) != (y1 > s.y)
            with np.errstate(divide='ignore', invalid='ignore'):
                m ^= c & (s.x < (x1 - x0) * (s.y - y0) / (y1 - y0 if y1 != y0 else 1e-9) + x0)
        return m

    def noise(s, scale=4.0, octaves=3, seed=0, stretch=(1, 1, 1), local=False):
        """-1..1 の模様。scale は大きさ[px]。隣の面と繋がる。"""
        p = (s.Q if local else s.P) / (scale * np.asarray(stretch, float))
        return N.fbm(p[..., 0] + 31.7, p[..., 1] + 11.3, p[..., 2] + 57.1, octaves, seed + s.model.seed * 101)

    def grain(s, seed=0):
        """テクセルごとの乱れ -1..1"""
        return np.random.default_rng(s.patch.seed * 31 + seed).random(s.u.shape) * 2 - 1

    # ---- 仕上げ ----
    def result(s):
        v = s.val.copy()
        px = s.px * 1.02
        big_h, big_w = s.H > 2.2 * s.px, s.W > 2.2 * s.px
        light = s.k_ao * (s.ao - 1) + s.k_top * s.N[..., 1]
        if s.k_edge:
            if big_h:
                light = light + s.k_edge * (s.et < px) - s.k_edge * 0.8 * (s.eb < px)
            if big_w:
                light = light + s.k_edge * 0.45 * (s.el < px) - s.k_edge * 0.35 * (s.er < px)
        if s.k_grad:
            light = light + s.k_grad * (np.clip(s.P[..., 1] / max(1.0, s.model.top), 0, 1) - 0.5)
        v = v + light * s.lit
        if s.dither:
            b = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16 - 0.47
            v = v + b[s.j % 4, s.i % 4] * s.dither / 7
        rgb = np.zeros(s.u.shape + (3,))
        if not s.ramps:
            s.ramps.append(Ramp.of('#808080'))
        for i, r in enumerate(s.ramps):
            m = s.which == i
            n = len(r.c)
            rgb[m] = r.c[np.clip(np.floor(v[m] * n), 0, n - 1).astype(int)]
        own = ~np.isnan(s.rgb[..., 0])
        if own.any():
            k = np.clip(1 + light * s.lit * 1.3, 0.35, 1.35)[..., None]
            rgb = np.where(own[..., None], np.nan_to_num(s.rgb) * k, rgb)
        return np.clip(rgb, 0, 1), np.clip(s.glow, 0, 1), np.clip(s.alpha, 0, 1)


class Bone:
    def __init__(s, model, name, parent, pivot, rot):
        s.m, s.name, s.parent = model, name, parent
        s.pivot, s.rot = np.asarray(pivot, float), np.asarray(rot, float)
        s.locators = OrderedDict()

    def locator(s, name, pos):
        """名札。武器の握り、口、鈴など、演出が付く点。"""
        s.locators[name] = [float(v) for v in pos]
        return s

    # ---- 面を足す ----
    def _patch(s, shape, face, mat, flags, lod, seed):
        if isinstance(mat, dict):
            mat = mat.get(face, mat.get('*'))
        if mat is None:
            return None
        s.m._n += 1
        p = Patch(s.name, shape or f'{s.name}#{s.m._n}', face, mat, flags | LOD[lod], (seed if seed is not None else s.m._n) + s.m.seed * 7919)
        s.m.patches.append(p)
        return p

    def _poly(s, pts, loc, face, mat, shape=None, flags=0, lod=None, seed=None, at=None, bbox=None, frame=None, cast=True):
        """平らな多角形。pts は局所座標で、表から見て反時計回り。"""
        pts = np.asarray(pts, float)
        p = s._patch(shape, face, mat, flags, lod, seed)
        if p is None:
            return None
        nl = _newell(pts)
        ua, va = frame if frame is not None else _frame(nl)
        a = np.stack([pts @ ua, pts @ va], -1)
        mn = a.min(0)
        uv = a - mn
        ol = nl * np.dot(pts.mean(0), nl) + ua * mn[0] + va * mn[1]
        p.poly = uv
        p.lo_, p.lua, p.lva = ol, ua, va
        m3 = np.eye(3) if at is None else at[:3, :3]
        k = np.cbrt(abs(np.linalg.det(m3)))
        p.o, p.ua, p.va = _apply(at, ol), m3 @ ua, m3 @ va
        p.scale = k
        p.n = _unit(np.cross(p.va, p.ua))
        p.W, p.H = max(1e-3, float(uv[:, 0].max())), max(1e-3, float(uv[:, 1].max()))
        p.lo, p.hi = bbox if bbox is not None else (pts.min(0), pts.max(0))
        p.verts = _apply(at, pts)
        p.cast = cast
        tri = [(0, i, i + 1) for i in range(1, len(pts) - 1)] if len(pts) <= 4 else _ears(uv)
        if len(pts) == 4:
            p.quads = [(0, 1, 2, 3)]
        else:
            p.quads = [(a_, b_, c_, c_) for a_, b_, c_ in tri]
        s.m._size(p, k)
        return p

    def _grid(s, G, face, mat, shape=None, flags=0, lod=None, seed=None, at=None, hard=None, ends=(True, True), cast=True):
        """格子の面。G[行][列]。行は上から下、列は表から見て左から右。"""
        GL = np.asarray(G, float)
        p = s._patch(shape, face, mat, flags, lod, seed)
        if p is None:
            return None
        G = _apply(at, GL.reshape(-1, 3)).reshape(GL.shape)
        du = np.linalg.norm(np.diff(G, axis=1), axis=-1).mean(0)
        dv = np.linalg.norm(np.diff(G, axis=0), axis=-1).mean(1)
        # 幅がゼロの行（尖った先）に引かれすぎないよう、最大寄りで測る
        du = np.maximum(du, np.linalg.norm(np.diff(G, axis=1), axis=-1).max(0) * 0.8)
        p.U, p.V = np.concatenate([[0], np.cumsum(du)]), np.concatenate([[0], np.cumsum(dv)])
        p.W, p.H = float(p.U[-1]), float(p.V[-1])
        p.G, p.GL = G, GL
        d1 = G[1:, 1:] - G[:-1, :-1]
        d2 = G[:-1, 1:] - G[1:, :-1]
        p.GN = _unit(np.cross(d1, d2))
        p.lo, p.hi = GL.reshape(-1, 3).min(0), GL.reshape(-1, 3).max(0)
        p.ends = ends
        if hard is not None:
            p.cols = [bool(hard)] * len(p.U) if isinstance(hard, bool) else list(hard)
        p.cast = cast
        s.m._size(p, 1.0)
        return p

    # ---- 形 ----
    def box(s, a, b, mat, at=None, inflate=0.0, top=(1, 1), bottom=(1, 1), shift=(0, 0), faces=None, shape=None, flags=0, lod=None, seed=None, cast=True):
        """
        箱。a と b は向かい合う角。top/bottom は上面と下面の (横, 奥) の倍率（先細り）、shift は上面のずれ。
        faces は付ける面の名前（既定は全部）。mat は {'front':…, '*':…} のように面ごとにも渡せる。
        """
        a, b = np.minimum(a, b).astype(float) - inflate, np.maximum(a, b).astype(float) + inflate
        c, h = (a + b) / 2, (b - a) / 2

        def v(x, y, z):
            k = top if y > 0 else bottom
            o = shift if y > 0 else (0, 0)
            return [c[0] + x * h[0] * k[0] + o[0], c[1] + y * h[1], c[2] + z * h[2] * k[1] + o[1]]

        F = {'front': [(-1, -1, 1), (1, -1, 1), (1, 1, 1), (-1, 1, 1)], 'back': [(1, -1, -1), (-1, -1, -1), (-1, 1, -1), (1, 1, -1)],
             'right': [(-1, -1, -1), (-1, -1, 1), (-1, 1, 1), (-1, 1, -1)], 'left': [(1, -1, 1), (1, -1, -1), (1, 1, -1), (1, 1, 1)],
             'top': [(-1, 1, 1), (1, 1, 1), (1, 1, -1), (-1, 1, -1)], 'bottom': [(-1, -1, -1), (1, -1, -1), (1, -1, 1), (-1, -1, 1)]}
        allp = np.array([v(x, y, z) for x in (-1, 1) for y in (-1, 1) for z in (-1, 1)])
        bb = (allp.min(0), allp.max(0))
        shape = shape or f'{s.name}#{s.m._n + 1}'
        for f, q in F.items():
            if faces is not None and f not in faces:
                continue
            p = np.array([v(*k) for k in q])
            # 尖らせて潰れた面は除く
            if np.linalg.norm(np.cross(p[2] - p[0], p[3] - p[1])) < 1e-4:
                continue
            s._poly(p, None, f, mat, shape, flags, lod, seed, at, bb, cast=cast)
        return s

    def cbox(s, a, b, mat, c=0.6, at=None, cap=None, shape=None, flags=0, lod=None, seed=None, top=(1, 1), bottom=(1, 1), cy=0.0):
        """縦の角を落とした箱（八角柱）。c は落とす幅、cy は上下の縁を丸める高さ。"""
        a, b = np.minimum(a, b).astype(float), np.maximum(a, b).astype(float)
        cx, cz, hx, hz = (a[0] + b[0]) / 2, (a[2] + b[2]) / 2, (b[0] - a[0]) / 2, (b[2] - a[2]) / 2

        def ring(y, k, inset):
            X, Z = hx * k[0] - inset, hz * k[1] - inset
            q = min(c, X * 0.9, Z * 0.9)
            r = [(0, -Z), (-X + q, -Z), (-X, -Z + q), (-X, Z - q), (-X + q, Z), (X - q, Z), (X, Z - q), (X, -Z + q), (X - q, -Z), (0, -Z)]
            return [(cx + x, y, cz + z) for x, z in r]

        rings = [ring(b[1], top, cy), ring(b[1] - cy, top, 0), ring(a[1] + cy, bottom, 0), ring(a[1], bottom, cy)] if cy > 0 else [ring(b[1], top, 0), ring(a[1], bottom, 0)]
        s._grid(rings, 'side', mat, shape, flags, lod, seed, at, hard=[False] + [True] * 8 + [False], ends=(True, True))
        cap = cap or mat
        s._poly(np.array(rings[0][:-1]), None, 'top', cap, shape, flags, lod, seed, at)
        s._poly(np.array(rings[-1][:-1])[::-1], None, 'bottom', cap, shape, flags, lod, seed, at)
        return s

    def lathe(s, profile, n, mat, at=None, caps=(True, True), cap=None, hard=None, shape=None, flags=0, lod=None, seed=None, squash=(1, 1), arc=(0, 360), wave=None):
        """
        ろくろ。profile = [(半径, 高さ), …] を上から下へ。n は角の数（少ないほど角張る）。
        squash=(横,奥) でつぶす。wave(角度[度], 行) → 半径の倍率。
        """
        full = arc[1] - arc[0] >= 359.9
        th = np.radians(np.linspace(arc[0], arc[1], n + 1) + (0 if full else 0))
        G = [[(-math.sin(t) * r * squash[0] * (wave(math.degrees(t), j) if wave else 1), y, -math.cos(t) * r * squash[1] * (wave(math.degrees(t), j) if wave else 1)) for t in th] for j, (r, y) in enumerate(profile)]
        hard = (n <= 10) if hard is None else hard
        s._grid(G, 'side', mat, shape, flags, lod, seed, at, hard=hard, ends=(profile[0][0] > 0.01, profile[-1][0] > 0.01))
        if full:
            cap = cap or mat
            if caps[0] and profile[0][0] > 0.01:
                s._poly(np.array(G[0][:-1]), None, 'top', cap, shape, flags, lod, seed, at)
            if caps[1] and profile[-1][0] > 0.01:
                s._poly(np.array(G[-1][:-1])[::-1], None, 'bottom', cap, shape, flags, lod, seed, at)
        return s

    def prism(s, p0, p1, r0, r1, n, mat, **k):
        """p0 から p1 への角柱・円柱。"""
        L = float(np.linalg.norm(np.asarray(p1, float) - np.asarray(p0, float)))
        return s.lathe([(r0, 0), (r1, -L)], n, mat, at=aim(p0, p1), **k)

    def tube(s, pts, radii, n, mat, caps=(True, True), cap=None, hard=None, shape=None, flags=0, lod=None, seed=None, flat=1.0, up=(0, 0, 1)):
        """点の列に沿う管。radii は点ごとの半径（一つでも可）。flat で厚みをつぶす。縄・尾・腕・蛇に。"""
        P = np.asarray(pts, float)
        R = np.broadcast_to(np.asarray(radii, float), len(P))
        T = _unit(np.gradient(P, axis=0))
        z = np.asarray(up, float)
        G = []
        th = np.linspace(0, 2 * np.pi, n + 1)
        for i in range(len(P)):
            z = z - T[i] * np.dot(z, T[i])
            if np.linalg.norm(z) < 1e-4:
                z = np.cross(T[i], [1, 0, 0])
            z = _unit(z)
            x = np.cross(z, T[i])
            G.append([P[i] + (x * math.sin(t) * -1 + z * -math.cos(t) * flat) * R[i] for t in th])
        G = np.array(G)
        # 向きを確かめ、裏返っていれば直す
        c = G[0, :-1].mean(0)
        nrm = np.cross(G[1, 1] - G[0, 0], G[0, 1] - G[1, 0]) if len(G) > 1 else np.zeros(3)
        if np.dot(nrm, G[0, 0] - c + G[0, 1] - c) < 0:
            G = G[:, ::-1]
        hard = (n <= 6) if hard is None else hard
        s._grid(G, 'side', mat, shape, flags, lod, seed, None, hard=hard, ends=(R[0] > 0.01, R[-1] > 0.01))
        cap = cap or mat
        for k, ring, want in ((0, G[0, :-1], -T[0]), (1, G[-1, :-1], T[-1])):
            if caps[k] and R[-k] > 0.01:
                q = ring if np.dot(_newell(ring), want) > 0 else ring[::-1]
                s._poly(q, None, 'end', cap, shape, flags, lod, seed)
        return s

    def loft(s, rings, mat, at=None, caps=(True, True), cap=None, hard=False, shape=None, flags=0, lod=None, seed=None):
        """
        輪切りをつなぐ。rings は上から下へ、各輪は同じ点数の [(x,y,z), …]。
        点は背中(-Z)から始め、人物の右(-X) → 正面(+Z) → 左(+X) の順（最後に最初の点を足さなくてよい）。
        """
        G = np.asarray(rings, float)
        G = np.concatenate([G, G[:, :1]], 1)
        s._grid(G, 'side', mat, shape, flags, lod, seed, at, hard=hard)
        cap = cap or mat
        if caps[0]:
            s._poly(G[0][:-1], None, 'top', cap, shape, flags, lod, seed, at)
        if caps[1]:
            s._poly(G[-1][:-1][::-1], None, 'bottom', cap, shape, flags, lod, seed, at)
        return s

    def sheet(s, G, mat, back=None, at=None, thick=0.12, shape=None, flags=0, lod=None, seed=None, ends=(True, True)):
        """布や紙の一枚。G[行][列]。back を渡すと裏地を別に塗り、わずかな厚みを付ける。"""
        G = np.asarray(G, float)
        if back is None:
            s._grid(G, 'sheet', mat, shape, flags | DOUBLE, lod, seed, at, ends=ends)
            return s
        d1, d2 = G[1:, 1:] - G[:-1, :-1], G[:-1, 1:] - G[1:, :-1]
        n = _unit(np.cross(d1, d2))
        nv = np.zeros(G.shape)
        for a in (0, 1):
            for b in (0, 1):
                nv[a:a + n.shape[0], b:b + n.shape[1]] += n
        nv = _unit(nv)
        s._grid(G + nv * thick / 2, 'sheet', mat, shape, flags, lod, seed, at, ends=ends)
        s._grid((G - nv * thick / 2)[:, ::-1], 'back', back, shape, flags, lod, seed, at, ends=ends)
        return s

    def poly(s, pts, mat, face='poly', at=None, shape=None, flags=0, lod=None, seed=None):
        """平らな一枚。表から見て反時計回り。"""
        s._poly(pts, None, face, mat, shape, flags, lod, seed, at)
        return s

    def plate(s, outline, thick, mat, side=None, at=None, shape=None, flags=0, lod=None, seed=None, back=None):
        """外形 [(x,y), …]（正面から見て反時計回り）を厚み thick で押し出す。刃・飾り・札に。中心は z=0。"""
        o = np.asarray(outline, float)
        if sum(o[i][0] * o[(i + 1) % len(o)][1] - o[(i + 1) % len(o)][0] * o[i][1] for i in range(len(o))) < 0:
            o = o[::-1]
        z = thick / 2
        f = np.column_stack([o, np.full(len(o), z)])
        b = np.column_stack([o, np.full(len(o), -z)])
        bb = (np.append(o.min(0), -z), np.append(o.max(0), z))
        s._poly(f, None, 'front', mat, shape, flags, lod, seed, at, bb)
        s._poly(b[::-1], None, 'back', back or mat, shape, flags, lod, seed, at, bb)
        side = side or mat
        for i in range(len(o)):
            j = (i + 1) % len(o)
            s._poly(np.array([f[i], b[i], b[j], f[j]]), None, 'rim', side, shape, flags, lod, seed, at, bb)
        return s


class Model:
    def __init__(s, id, density=2.0, seed=1, **finish):
        s.id, s.density, s.seed = id, density, seed
        s.bones = OrderedDict()
        s.patches = []
        s._n = 0
        s.top = 32.0
        # 仕上げ：隅の陰・縁の照り・上向きの明るさ・足元の暗さ・網掛け
        s.finish = dict(ao=0.55, edge=0.085, top=0.05, grad=0.06, dither=0.0)
        s.finish.update(finish)
        s.ao_pose = {}
        s.ao_dist = 7.0

    def bone(s, name, parent=None, pivot=(0, 0, 0), rot=(0, 0, 0)):
        """骨を作る（同じ名前なら既にある骨を返す）。"""
        if name in s.bones:
            return s.bones[name]
        if parent is None and s.bones:
            parent = next(iter(s.bones))
        assert parent is None or parent in s.bones, f'親の骨がない: {parent}'
        s.bones[name] = Bone(s, name, parent, pivot, rot)
        return s.bones[name]

    def __getitem__(s, k):
        return s.bones[k]

    def skin(s, G, mat, weights, normals=None, face='side', shape=None, flags=0, lod=None, seed=None, ends=(False, False), cast=True, hard=None):
        """
        皮のように曲がる一枚。G[行][列] は静止姿勢での本当の位置（骨の静止の傾きも効いた後）。
        weights = {骨の名前: 重みの格子(行,列)}。多くても4本へ絞って合計1に直す。normals を渡すとなめらかな陰影になる。
        """
        root = next(iter(s.bones.values()))
        p = root._grid(G, face, mat, shape, flags, lod, seed, hard=hard, ends=ends, cast=cast)
        if p is None:
            return None
        p.bone = '*'
        names = list(weights)
        w = np.stack([np.broadcast_to(np.asarray(weights[n], float), p.G.shape[:2]) for n in names], -1).copy()
        if w.shape[-1] > 4:
            cut = np.sort(w, -1)[..., -4][..., None]
            w = np.where(w >= cut, w, 0)
        t = w.sum(-1, keepdims=True)
        assert (t > 1e-6).all(), f'{shape}: どの骨にも付いていない頂点がある'
        w = w / t
        p.skin = {n: w[..., i] for i, n in enumerate(names) if w[..., i].max() > 1e-4}
        for n in p.skin:
            assert n in s.bones, f'骨がない: {n}'
        p.NN = None if normals is None else np.asarray(normals, float)
        return p

    def _size(s, p, k):
        p.tw, p.th = max(1, round(p.W * k * s.density)), max(1, round(p.H * k * s.density))

    # ---- 左右 ----
    def mirror(s, a='_r', b='_l', only=None):
        """名前が a で終わる骨と形を、左右を返して b へ写す。絵は共有する。"""
        for name, bn in list(s.bones.items()):
            if not name.endswith(a) or (only and name not in only):
                continue
            q = name[:-len(a)] + b
            par = bn.parent[:-len(a)] + b if bn.parent and bn.parent.endswith(a) else bn.parent
            nb = s.bone(q, par, bn.pivot * [-1, 1, 1], bn.rot * [1, -1, -1])
            for k, v in bn.locators.items():
                nb.locators[k[:-len(a)] + b if k.endswith(a) else k + b] = [-v[0], v[1], v[2]]
            for p in [p for p in s.patches if p.bone == name]:
                s._n += 1
                c = Patch(q, p.shape + b, p.face, None, p.flags, p.seed)
                c.src = p.src or p
                c.cast, c.cols = p.cast, p.cols
                if p.poly is not None:
                    c.verts = (p.verts * [-1, 1, 1])[::-1]
                    c.poly = p.poly[::-1]
                    n = len(c.verts)
                    c.quads = [tuple(n - 1 - i for i in reversed(x)) for x in p.quads]
                    c.n = p.n * [-1, 1, 1]
                else:
                    c.G = (p.G * [-1, 1, 1])[:, ::-1]
                    c.U, c.V = p.U[::-1], p.V
                s.patches.append(c)
        for p in [p for p in s.patches if p.skin and any(n.endswith(a) for n in p.skin)]:
            s._n += 1
            c = Patch('*', p.shape + b, p.face, None, p.flags, p.seed)
            c.src, c.cast, c.cols = p.src or p, p.cast, p.cols
            c.G, c.U, c.V = (p.G * [-1, 1, 1])[:, ::-1], p.U[::-1], p.V
            c.NN = None if p.NN is None else (p.NN * [-1, 1, 1])[:, ::-1]
            c.skin = {(n[:-len(a)] + b if n.endswith(a) else n): w[:, ::-1] for n, w in p.skin.items()}
            s.patches.append(c)
        return s

    # ---- 行列 ----
    def _mats(s, pose=None):
        M = {}
        for n, b in s.bones.items():
            R = euler(b.rot)
            if pose and n in pose:
                R = R @ euler(pose[n])
            m = np.eye(4)
            m[:3, :3] = R
            m[:3, 3] = b.pivot - R @ b.pivot
            M[n] = m if b.parent is None else M[b.parent] @ m
        M['*'] = np.eye(4)
        return M

    def _quads(s, p):
        """[(位置4つ, 絵の位置4つ[px]), …]"""
        if p.poly is not None:
            return [(p.verts[list(q)], p.poly[list(q)]) for q in p.quads]
        r = []
        for j in range(len(p.V) - 1):
            for i in range(len(p.U) - 1):
                v = np.array([p.G[j, i], p.G[j + 1, i], p.G[j + 1, i + 1], p.G[j, i + 1]])
                t = np.array([(p.U[i], p.V[j]), (p.U[i], p.V[j + 1]), (p.U[i + 1], p.V[j + 1]), (p.U[i + 1], p.V[j])])
                a, b = np.linalg.norm(v[0] - v[3]) < 1e-5, np.linalg.norm(v[1] - v[2]) < 1e-5
                if a and b:
                    continue
                if a:
                    t[0] = t[3] = (t[0] + t[3]) / 2
                    v, t = v[[0, 1, 2, 2]], t[[0, 1, 2, 2]]
                elif b:
                    t[1] = t[2] = (t[1] + t[2]) / 2
                    v, t = v[[0, 1, 3, 3]], t[[0, 1, 3, 3]]
                r.append((v, t))
        return r

    # ---- 書き出し ----
    def save(s, tex='entity', check=True, quiet=False):
        own = [p for p in s.patches if p.src is None]
        s.top = max([1.0] + [q[0][:, 1].max() for p in s.patches for q in s._quads(p)])
        faces = [Face(p, s) for p in own]
        # 隅の陰
        rest = s._mats(s.ao_pose)
        tri = []
        for p in s.patches:
            if not p.cast or p.flags & (FAR | LOW):
                continue
            for v, _ in s._quads(p):
                w = _apply(rest[p.bone], v)
                tri.append(w[[0, 1, 2]])
                if np.linalg.norm(w[2] - w[3]) > 1e-6:
                    tri.append(w[[0, 2, 3]])
        if s.finish['ao'] and tri:
            Ps = np.concatenate([_apply(rest[f.patch.bone], f.P.reshape(-1, 3)) for f in faces])
            Ns = np.concatenate([f.N.reshape(-1, 3) @ rest[f.patch.bone][:3, :3].T for f in faces])
            # 曲面は絵の位置と三角形がわずかにずれるので、多めに浮かせて測る
            bias = np.concatenate([np.full(f.u.size, 0.03 if f.patch.poly is not None else 0.22) for f in faces])
            a = AO.bake(Ps, Ns, np.array(tri), maxd=s.ao_dist, bias=bias)
            k = 0
            for f in faces:
                f.ao = a[k:k + f.u.size].reshape(f.u.shape)
                k += f.u.size
        img = []
        for f in faces:
            f.patch.mat(f)
            img.append(f.result())
        # 詰める
        W, H, pos = _pack([(p.tw + 2, p.th + 2) for p in own])
        rgba, glow = np.zeros((H, W, 4)), np.zeros((H, W, 4))
        for p, (rgb, g, al), (x, y) in zip(own, img, pos):
            p.at = (x + 1, y + 1)
            pad = lambda t: np.pad(t, ((1, 1), (1, 1)) + ((0, 0),) * (t.ndim - 2), mode='edge')
            rgba[y:y + p.th + 2, x:x + p.tw + 2] = np.dstack([pad(rgb), pad(al)])
            if g.any():
                glow[y:y + p.th + 2, x:x + p.tw + 2] = np.dstack([pad(rgb), pad(g)])
        to8 = lambda t: (np.clip(t, 0, 1) * 255 + 0.5).astype(np.uint8)
        Image.fromarray(to8(rgba), 'RGBA').save(out(f'textures/{tex}/{s.id}.png'), optimize=True)
        gp = out(f'textures/{tex}/{s.id}_glow.png')
        if glow.any():
            Image.fromarray(to8(glow), 'RGBA').save(gp, optimize=True)
        elif gp.exists():
            gp.unlink()
        # 骨と面
        bones, nq = [], 0
        for n, b in s.bones.items():
            qs = []
            for p in s.patches:
                if p.bone != n:
                    continue
                o = p.src or p
                sx, sy = o.tw / o.W, o.th / o.H
                for v, t in s._quads(p):
                    r = []
                    for k in range(4):
                        uu = min(max(t[k][0] * sx, 0.03), o.tw - 0.03) + o.at[0]
                        vv = min(max(t[k][1] * sy, 0.03), o.th - 0.03) + o.at[1]
                        r += [_r(v[k][0]), _r(v[k][1]), _r(v[k][2]), _r(uu), _r(vv)]
                    r.append(p.flags)
                    qs.append(r)
            nq += len(qs)
            d = OrderedDict(name=n)
            if b.parent:
                d['parent'] = b.parent
            d['pivot'] = [_r(v) for v in b.pivot]
            if np.abs(b.rot).max() > 0:
                d['rotation'] = [_r(v) for v in b.rot]
            if qs:
                d['quads'] = qs
            if b.locators:
                d['locators'] = {k: [_r(x) for x in v] for k, v in b.locators.items()}
            bones.append(d)
        skins = [s._skin_json(p) for p in s.patches if p.skin]
        nq += sum(len(k['q']) // 4 for k in skins)
        doc = {'texture': [W, H], 'bones': bones}
        if skins:
            doc['skins'] = skins
        s.doc = doc
        near = sum(len(s._quads(p)) for p in s.patches if not p.flags & (FAR | LOW))
        far = sum(len(s._quads(p)) for p in s.patches if not p.flags & (NEAR | MID))
        out(f'geo/{s.id}.json').write_text(json.dumps(doc, separators=(',', ':'), ensure_ascii=False), encoding='utf-8')
        if not quiet:
            print(f'{s.id}: 骨{len(s.bones)} 面{nq}（近景{near} 遠景{far}） 絵{W}x{H}')
        if check:
            for w in s.fights():
                print('  重なった面:', w)
        return s

    def _skin_json(s, p):
        """頂点 = x y z nx ny nz u v 骨 重み×4組。面は頂点番号4つ。"""
        o = p.src or p
        sx, sy = o.tw / o.W, o.th / o.H
        names = list(p.skin)
        N_ = p.NN
        if N_ is None:
            N_ = np.zeros(p.G.shape)
            for a in (0, 1):
                for b in (0, 1):
                    N_[a:a + p.GN.shape[0], b:b + p.GN.shape[1]] += p.GN if hasattr(p, 'GN') else 0
            N_ = _unit(N_)
        R, C = p.G.shape[:2]
        v = []
        for j in range(R):
            for i in range(C):
                uu = min(max(p.U[i] * sx, 0.03), o.tw - 0.03) + o.at[0]
                vv = min(max(p.V[j] * sy, 0.03), o.th - 0.03) + o.at[1]
                w = sorted(((float(p.skin[n][j, i]), k) for k, n in enumerate(names)), reverse=True)[:4]
                w += [(0.0, 0)] * (4 - len(w))
                v += [_r(x) for x in p.G[j, i]] + [_r(x) for x in N_[j, i]] + [_r(uu), _r(vv)]
                for a, k in w:
                    v += [k, _r(a)]
        q = []
        for j in range(R - 1):
            for i in range(C - 1):
                a = [j * C + i, (j + 1) * C + i, (j + 1) * C + i + 1, j * C + i + 1]
                P = [p.G[j, i], p.G[j + 1, i], p.G[j + 1, i + 1], p.G[j, i + 1]]
                t, b = np.linalg.norm(P[0] - P[3]) < 1e-5, np.linalg.norm(P[1] - P[2]) < 1e-5
                if t and b:
                    continue
                q += [a[0], a[1], a[2], a[2]] if t else [a[0], a[1], a[3], a[3]] if b else a
        return {'flags': p.flags, 'bones': names, 'v': v, 'q': q}

    def fights(s, eps=0.02, limit=12):
        """同じ平面に重なって、ちらつく恐れのある面を探す。"""
        rest = s._mats()
        L = []
        for p in s.patches:
            if p.flags & (FAR | LOW) or p.skin:
                continue
            for v, _ in s._quads(p):
                w = _apply(rest[p.bone], v)
                n = np.cross(w[2] - w[0], w[3] - w[1])
                a = np.linalg.norm(n)
                if a > 0.02:
                    L.append((p, w, n / a, a / 2))
        if not L:
            return []
        Nn = np.array([x[2] for x in L])
        C = np.array([x[1].mean(0) for x in L])
        D = (Nn * C).sum(1)
        lo, hi = np.array([x[1].min(0) for x in L]), np.array([x[1].max(0) for x in L])
        r = []
        for i in range(len(L)):
            j = np.arange(i + 1, len(L))
            ok = (Nn[j] @ Nn[i] > 0.9995) & (np.abs(D[j] - D[i]) < eps) & np.all(lo[j] < hi[i] - 0.05, 1) & np.all(hi[j] > lo[i] + 0.05 - 0.06 * (hi[i] - lo[i] < 0.05), 1)
            for k in j[ok]:
                if L[i][0] is L[k][0]:
                    continue
                ua, va = _frame(Nn[i])
                area = _overlap(np.stack([L[i][1] @ ua, L[i][1] @ va], -1), np.stack([L[k][1] @ ua, L[k][1] @ va], -1))
                if area > 0.06:
                    r.append(f'{L[i][0].shape}/{L[i][0].face} と {L[k][0].shape}/{L[k][0].face}（{area:.1f}px²、中心 {np.round(C[k], 1).tolist()}）')
                    if len(r) >= limit:
                        return r + ['…']
        return r


def _overlap(a, b):
    """凸多角形の重なりの面積。"""
    def area(p):
        return 0.5 * sum(p[i][0] * p[(i + 1) % len(p)][1] - p[(i + 1) % len(p)][0] * p[i][1] for i in range(len(p)))
    a, b = [tuple(x) for x in a], [tuple(x) for x in b]
    if area(a) < 0: a = a[::-1]
    if area(b) < 0: b = b[::-1]
    P = a
    for i in range(len(b)):
        p, q = b[i], b[(i + 1) % len(b)]
        if abs(p[0] - q[0]) + abs(p[1] - q[1]) < 1e-9:
            continue
        side = lambda r: (q[0] - p[0]) * (r[1] - p[1]) - (q[1] - p[1]) * (r[0] - p[0])
        R = []
        for k in range(len(P)):
            c, d = P[k], P[(k + 1) % len(P)]
            sc, sd = side(c), side(d)
            if sc >= 0:
                R.append(c)
            if sc * sd < 0:
                t = sc / (sc - sd)
                R.append((c[0] + (d[0] - c[0]) * t, c[1] + (d[1] - c[1]) * t))
        P = R
        if len(P) < 3:
            return 0.0
    return abs(area(P))


def _r(v):
    v = round(float(v), 3)
    return int(v) if v == int(v) else v


def _pack(sizes):
    """長方形を2の冪の一枚へ詰める。"""
    order = sorted(range(len(sizes)), key=lambda i: (-sizes[i][1], -sizes[i][0]))
    total = sum(a * b for a, b in sizes)
    best = None
    for W in (32, 64, 128, 256, 512, 1024, 2048):
        if W < max(a for a, _ in sizes):
            continue
        sky = np.zeros(W, int)
        pos = [None] * len(sizes)
        for i in order:
            w, h = sizes[i]
            # 幅 w の窓ごとの最大の高さ
            from numpy.lib.stride_tricks import sliding_window_view
            m = sliding_window_view(sky, w).max(1)
            x = int(np.argmin(m))
            pos[i] = (x, int(m[x]))
            sky[x:x + w] = m[x] + h
        H = 1
        while H < sky.max():
            H *= 2
        if H > 2048:
            continue
        cost = W * H * (1 + 0.02 * abs(math.log2(W / H)))
        if best is None or cost < best[0]:
            best = (cost, W, H, pos)
    assert best, f'絵が大きすぎる（{total}テクセル）。density を下げるか、mirror で共有する'
    return best[1:]
