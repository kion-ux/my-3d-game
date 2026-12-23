"""モデル制作の部品。箱・傾けた箱・板・旋盤・管・刃・角・花弁・布を置き、塗りと画像の詰め込みは自動で行う。

    m = Model('npc/demo', density=2)
    m.humanoid()
    b = m['chest']
    b.box((-4, 18, -2), (4, 24, 2), cloth('sumi'))
    m.mirror()          # *_r の骨に置いた物を *_l へ写す
    m.save()            # nk_models/npc/demo.json と textures/nk/npc/demo.png

座標はすべて束縛姿勢のモデル座標(px)。+X=本人の右、+Y=上、-Z=正面（FORMATS §1）。
"""
import json
import math
import os

import numpy as np
from PIL import Image

from . import ASSETS
from .mathx import HUMANOID, bezier, euler, norm, skeleton
from . import paint as _paint

# 揺れ骨の既定。stiff=戻る強さ damp=速度の残り grav=垂れる強さ drag=引かれる強さ limit=角度の上限
DYN = {
    'hair': dict(stiff=0.34, damp=0.74, grav=0.12, drag=0.45, limit=[38, 25, 30]),
    'hair_long': dict(stiff=0.20, damp=0.80, grav=0.35, drag=0.65, limit=[62, 35, 42]),
    'scarf': dict(stiff=0.10, damp=0.86, grav=0.38, drag=0.95, limit=[95, 55, 50]),
    'sleeve': dict(stiff=0.22, damp=0.76, grav=0.55, drag=0.60, limit=[58, 25, 45]),
    'cloth': dict(stiff=0.26, damp=0.74, grav=0.45, drag=0.55, limit=[55, 20, 28]),
    'tail': dict(stiff=0.24, damp=0.82, grav=0.12, drag=0.60, limit=[46, 46, 30]),
    'ear': dict(stiff=0.45, damp=0.70, grav=0.05, drag=0.35, limit=[28, 20, 25]),
    'chain': dict(stiff=0.06, damp=0.90, grav=0.80, drag=0.55, limit=[85, 40, 85]),
    'tassel': dict(stiff=0.08, damp=0.88, grav=0.70, drag=0.60, limit=[80, 30, 80]),
    'feather': dict(stiff=0.36, damp=0.72, grav=0.10, drag=0.45, limit=[30, 20, 24]),
    'pouch': dict(stiff=0.42, damp=0.66, grav=0.35, drag=0.35, limit=[22, 10, 16]),
}


def V(*a):
    return np.array(a[0] if len(a) == 1 else a, float)


class Patch:
    """画像の1区画に対応する面。grid は (行+1, 列+1, 3) の頂点で、行は絵の下方向、列は右方向。"""

    def __init__(self, grid, name, mat, dens, uvw=None):
        self.grid = np.asarray(grid, float)
        self.name, self.mat, self.dens = name, mat, dens
        g = self.grid
        cw = np.linalg.norm(np.diff(g, axis=1), axis=2)   # 行ごとの列幅
        rh = np.linalg.norm(np.diff(g, axis=0), axis=2)
        self.wpx = float(cw.sum(1).max()) if cw.size else 0.0
        self.hpx = float(rh.sum(0).max()) if rh.size else 0.0
        self.us = self._cum(cw.max(0))
        self.vs = self._cum(rh.max(1))
        if uvw:                                           # 展開した寸法の指定（三角形の絵など）
            self.wpx, self.hpx = uvw
        self.src = None      # 写し元（mirror で画像を共有する時）
        self.flip = False
        self.rect = None
        self.hidden = False

    @staticmethod
    def _cum(d):
        c = np.concatenate([[0], np.cumsum(d)])
        return c / c[-1] if c[-1] > 1e-9 else np.linspace(0, 1, len(d) + 1)

    @property
    def size(self):
        return max(1, int(round(self.wpx * self.dens + 0.02))), max(1, int(round(self.hpx * self.dens + 0.02)))

    def sample(self, w, h):
        """各画素の中心の位置と法線（要素の局所座標）。"""
        u, v = (np.arange(w) + 0.5) / w, (np.arange(h) + 0.5) / h
        g = self.grid
        ci = np.clip(np.searchsorted(self.us, u, 'right') - 1, 0, g.shape[1] - 2)
        ri = np.clip(np.searchsorted(self.vs, v, 'right') - 1, 0, g.shape[0] - 2)
        fu = ((u - self.us[ci]) / np.maximum(self.us[ci + 1] - self.us[ci], 1e-9))[None, :, None]
        fv = ((v - self.vs[ri]) / np.maximum(self.vs[ri + 1] - self.vs[ri], 1e-9))[:, None, None]
        a, b = g[np.ix_(ri, ci)], g[np.ix_(ri, ci + 1)]
        c, d = g[np.ix_(ri + 1, ci)], g[np.ix_(ri + 1, ci + 1)]
        p = (a * (1 - fu) + b * fu) * (1 - fv) + (c * (1 - fu) + d * fu) * fv
        right = (b - a) * (1 - fv) + (d - c) * fv
        down = (c - a) * (1 - fu) + (d - b) * fu
        n = np.cross(down, right)
        flat = np.linalg.norm(n, axis=2) < 1e-9
        if flat.any():
            n[flat] = norm(n[~flat].mean(0)) if (~flat).any() else (0, 1, 0)
        return p, norm(n)


class Elem:
    def __init__(self, bone, kind, patches, rot, pivot, tint=None, two_sided=False, smooth=False, frm=None, to=None, inflate=0.0, occlude=True, name=None):
        self.bone, self.kind, self.patches = bone, kind, patches
        self.rot, self.pivot = V(rot), V(pivot)
        self.tint, self.two_sided, self.smooth = tint, two_sided, smooth
        self.frm, self.to, self.inflate, self.occlude, self.name = frm, to, inflate, occlude, name
        for p in patches:
            p.elem = self

    def world(self, p):
        """要素の局所座標 → モデル座標（骨の束縛角は含まない）。"""
        if not self.rot.any():
            return np.asarray(p, float)
        return (np.asarray(p, float) - self.pivot) @ euler(self.rot).T + self.pivot


BOX_FACES = {
    'n': lambda a, b: ((b[0], b[1], a[2]), (a[0], b[1], a[2]), (b[0], a[1], a[2]), (a[0], a[1], a[2])),
    's': lambda a, b: ((a[0], b[1], b[2]), (b[0], b[1], b[2]), (a[0], a[1], b[2]), (b[0], a[1], b[2])),
    'e': lambda a, b: ((b[0], b[1], b[2]), (b[0], b[1], a[2]), (b[0], a[1], b[2]), (b[0], a[1], a[2])),
    'w': lambda a, b: ((a[0], b[1], a[2]), (a[0], b[1], b[2]), (a[0], a[1], a[2]), (a[0], a[1], b[2])),
    'u': lambda a, b: ((b[0], b[1], b[2]), (a[0], b[1], b[2]), (b[0], b[1], a[2]), (a[0], b[1], a[2])),
    'd': lambda a, b: ((b[0], a[1], a[2]), (a[0], a[1], a[2]), (b[0], a[1], b[2]), (a[0], a[1], b[2])),
}


def _pick(mat, face):
    """mat は塗り1つか {'n':…, 'side':…, 'ud':…, '*':…}。None の面は作らない。"""
    if not isinstance(mat, dict):
        return mat
    if face in mat:
        return mat[face]
    if face in 'nsew' and 'side' in mat:
        return mat['side']
    if face in 'ew' and 'ew' in mat:
        return mat['ew']
    if face in 'ns' and 'ns' in mat:
        return mat['ns']
    if face in 'ud' and 'ud' in mat:
        return mat['ud']
    return mat.get('*')


class Bone:
    def __init__(self, model, name, parent, pivot, rot=(0, 0, 0), dyn=None):
        self.model, self.name, self.parent = model, name, parent
        self.pivot, self.rot = V(pivot), V(rot)
        self.dyn = dict(DYN[dyn]) if isinstance(dyn, str) else dyn
        self.elems = []

    def _add(self, e):
        self.elems.append(e)
        return e

    def _dens(self, density, face=None):
        d = density if density is not None else self.model.density
        return d.get(face, d.get('*', self.model.density)) if isinstance(d, dict) else d

    # ---- 箱 -------------------------------------------------------------
    def box(self, frm, to, mat, inflate=0.0, rot=(0, 0, 0), pivot=None, density=None, faces='nsewud', tint=None, occlude=True, name=None):
        a0, b0 = np.minimum(V(frm), V(to)), np.maximum(V(frm), V(to))
        a, b = a0 - inflate, b0 + inflate
        piv = (a + b) / 2 if pivot is None else V(pivot)
        ps = []
        for f in faces:
            m = _pick(mat, f)
            if m is None:
                continue
            tl, tr, bl, br = BOX_FACES[f](a, b)
            ps.append(Patch([[tl, tr], [bl, br]], f, m, self._dens(density, f)))
        for p in ps:
            p.box = (a, b)
        return self._add(Elem(self, 'cube', ps, rot, piv, tint, frm=a0, to=b0, inflate=inflate, occlude=occlude, name=name))

    def cbox(self, center, size, mat, **k):
        c, s = V(center), V(size) / 2
        return self.box(c - s, c + s, mat, **k)

    def taper(self, frm, to, mat, top=(1, 1), bottom=(1, 1), shift=(0, 0), rot=(0, 0, 0), pivot=None, density=None, faces='nsewud', tint=None,
              occlude=True, name=None, smooth=False, minx=None):
        """上下で太さの違う箱。top/bottom=(x倍率, z倍率)、shift=上面のずれ(x,z)。髪束・鼻面・手足に使う。minx=x の下限（脚の内側が左右で重ならないように）。"""
        a, b = np.minimum(V(frm), V(to)), np.maximum(V(frm), V(to))
        c = (a + b) / 2

        def fix(p):
            p = V(p)
            up = p[1] > c[1]
            s = top if up else bottom
            q = V(c[0] + (p[0] - c[0]) * s[0], p[1], c[2] + (p[2] - c[2]) * s[1])
            if up:
                q[0] += shift[0]
                q[2] += shift[1]
            if minx is not None:
                q[0] = max(q[0], minx)
            return q
        ps = []
        for f in faces:
            m = _pick(mat, f)
            if m is None:
                continue
            tl, tr, bl, br = (fix(p) for p in BOX_FACES[f](a, b))
            if max(np.linalg.norm(tl - tr), np.linalg.norm(bl - br)) < 0.02 or max(np.linalg.norm(tl - bl), np.linalg.norm(tr - br)) < 0.02:
                continue
            p = Patch([[tl, tr], [bl, br]], f, m, self._dens(density, f))
            p.box = (a, b)
            ps.append(p)
        return self._add(Elem(self, 'mesh', ps, rot, c if pivot is None else pivot, tint, smooth=smooth, occlude=occlude, name=name))

    wedge = taper

    # ---- 曲面 -----------------------------------------------------------
    def surface(self, grid, mat, rot=(0, 0, 0), pivot=(0, 0, 0), density=None, tint=None, two_sided=True, smooth=True, name='surf', occlude=True):
        """頂点の格子 (行,列,3) をそのまま面にする。行=絵の下方向、列=右方向、表は「下×右」の側。"""
        p = Patch(grid, name, mat, self._dens(density))
        p.box = (p.grid.reshape(-1, 3).min(0), p.grid.reshape(-1, 3).max(0))
        return self._add(Elem(self, 'mesh', [p], rot, pivot, tint, two_sided=two_sided, smooth=smooth, occlude=occlude, name=name))

    def plane(self, tl, tr, bl, mat, **k):
        """3つの角で決める1枚の板（両面）。"""
        tl, tr, bl = V(tl), V(tr), V(bl)
        k.setdefault('smooth', False)
        return self.surface([[tl, tr], [bl, tr + bl - tl]], mat, **k)

    def cloth_sheet(self, top_l, top_r, length, mat, segs=4, flare=1.0, curve=(0, 0, 0), wave=0.0, cols=4, **k):
        """垂れ布。上辺の2点から下へ length。flare=裾の広がり、curve=裾のずれ、wave=ひだの深さ(px)。"""
        a, b = V(top_l), V(top_r)
        mid, side = (a + b) / 2, (b - a) / 2
        out = norm(np.cross(b - a, V(0, 1, 0)))
        g = []
        for r in range(segs + 1):
            t = r / segs
            c = mid + V(0, -length * t, 0) + V(curve) * t * t
            row = []
            for q in range(cols + 1):
                s = q / cols * 2 - 1
                w = wave * t * math.sin(q * math.pi) if cols < 2 else wave * t * (1 if q % 2 else -1)
                row.append(c + side * s * (1 + (flare - 1) * t) + out * w)
            g.append(row)
        return self.surface(g, mat, **k)

    def lathe(self, profile, mat, center=(0, 0, 0), segs=8, axis='y', arc=(0, 360), smooth=True, caps=(False, False), square=0.0, **k):
        """回転体。profile=[(半径, 高さ)…] を上から下へ。axis は回転軸。square>0 で断面を角丸の四角へ近づける（頭や胴に沿わせる物）。"""
        c = V(center)
        ang = np.radians(np.linspace(arc[0], arc[1], segs + 1))
        g = []
        for r, y in profile:
            row = []
            for t in ang:
                # 角度0=正面(-Z)。右(-X)回りに進めると外から見て左→右になる
                x, z = -r * math.sin(t), -r * math.cos(t)
                if square:
                    q = 2 + 10 * square
                    f = (abs(math.sin(t)) ** q + abs(math.cos(t)) ** q) ** (-1 / q)
                    x, z = x * f, z * f
                row.append(c + {'y': V(x, y, z), 'z': V(x, z, -y), 'x': V(y, x, z)}[axis])
            g.append(row)
        if axis == 'x':
            g = [row[::-1] for row in g]
        elif axis == 'z':
            g = [row[::-1] for row in g][::1]
            g = [row[::-1] for row in g]
        e = self.surface(g, mat, smooth=smooth, two_sided=k.pop('two_sided', False), **k)
        gg = e.patches[0].grid
        for i, cap in enumerate(caps):
            if cap:
                ring = gg[0 if i == 0 else -1]
                self._disc(ring, cap if not isinstance(cap, bool) else mat, flip=i == 1, **{q: v for q, v in k.items() if q in ('tint', 'density', 'rot', 'pivot')})
        return e

    def _disc(self, ring, mat, flip=False, **k):
        """輪の頂点列を、正方形に展開した円盤で塞ぐ。"""
        ring = ring[:-1]
        n = len(ring)
        c = ring.mean(0)
        half = n // 2
        # 帯状の格子にする: 上半分と下半分を同じ列数で向かい合わせる
        up = [ring[i] for i in range(half + 1)]
        dn = [ring[(n - i) % n] for i in range(half + 1)]
        g = [up, dn] if not flip else [dn, up]
        nrm = np.cross(g[1][half // 2] - g[0][half // 2], g[0][-1] - g[0][0])
        e = self.surface(g, mat, smooth=False, two_sided=False, **k)
        return e

    def tube(self, path, radius, mat, segs=6, n=None, squash=1.0, smooth=True, up=(0, 0, 1), two_sided=False, cap=True, twist=0.0, **k):
        """点列に沿った管。radius は数値か、始点→終点の列（先細り）。縄・角・尾・刃の芯に使う。squash=断面のつぶれ。"""
        n = n or max(2, (len(path) - 1) * 3)
        p = bezier(path, n) if len(path) > 2 or n > 1 else V(path)
        rad = np.interp(np.linspace(0, 1, n + 1), np.linspace(0, 1, len(np.atleast_1d(radius))), np.atleast_1d(radius))
        tan = norm(np.gradient(p, axis=0))
        ref = V(up)
        g = []
        for i in range(n + 1):
            t = tan[i]
            sx = np.cross(ref, t)
            if np.linalg.norm(sx) < 1e-3:
                sx = np.cross(V(1, 0, 0.01), t)
            sx = norm(sx)
            ref = norm(np.cross(t, sx))
            row = []
            for j in range(segs + 1):
                a = 2 * math.pi * j / segs + math.radians(twist) * i / n + math.pi / segs
                row.append(p[i] + rad[i] * (sx * math.cos(a) + ref * math.sin(a) * squash))
            g.append(row)
        # 「下×右」が外を向くように列の向きを決める
        G = np.array(g)
        out = G[0, 0] - p[0]
        nn = np.cross(G[1, 0] - G[0, 0], G[0, 1] - G[0, 0])
        if np.dot(nn, out) < 0:
            G = G[:, ::-1]
        if cap and rad[0] > 0.12:
            G = np.concatenate([np.repeat(p[None, :1], G.shape[1], 1), G])
        if cap and rad[-1] > 0.12:
            G = np.concatenate([G, np.repeat(p[None, -1:], G.shape[1], 1)])
        return self.surface(G, mat, smooth=smooth, two_sided=two_sided, **k)

    def horn(self, path, radius, mat, segs=6, **k):
        """先の尖った角・爪・牙。"""
        return self.tube(path, [radius, radius * 0.8, radius * 0.5, 0.03], mat, segs=segs, **k)

    def torus(self, center, R, r, mat, segs=10, ring=5, axis='z', squash=1.0, arc=(0, 360), **k):
        c = V(center)
        full = abs(arc[1] - arc[0]) >= 359.9
        pts = []
        for t in np.radians(np.linspace(arc[0], arc[1], segs + 1)):
            a, b = math.cos(t) * R, math.sin(t) * R * squash
            pts.append(c + {'z': V(a, b, 0), 'y': V(a, 0, b), 'x': V(0, a, b)}[axis])
        g = []
        ax = {'z': V(0, 0, 1), 'y': V(0, 1, 0), 'x': V(1, 0, 0)}[axis]
        for p in pts:
            o = norm(p - c)
            g.append([p + r * (o * math.cos(t) + ax * math.sin(t)) for t in np.linspace(0, 2 * math.pi, ring + 1)])
        G = np.array(g)
        nn = np.cross(G[1, 0] - G[0, 0], G[0, 1] - G[0, 0])
        if np.dot(nn, G[0, 0] - pts[0]) < 0:
            G = G[:, ::-1]
        return self.surface(G, mat, two_sided=not full, **k)

    def blade(self, base, tip, width, thick, mat, curve=0.0, edge=(0, 0, -1), n=5, edge_mat=None, kissaki=0.82, **k):
        """刀身。base→tip。edge=刃の向き、curve=反り(px)。断面は棟が厚く刃が尖る。edge_mat 省略で両面とも mat。"""
        base, tip = V(base), V(tip)
        ax = norm(tip - base)
        e = V(edge)
        e = norm(e - ax * np.dot(e, ax))
        sd = np.cross(ax, e)
        L = np.linalg.norm(tip - base)
        spine, cut, rid = [], [], []
        for i in range(n + 1):
            t = i / n
            c = base + ax * L * t - e * curve * (4 * t * (1 - t)) * -1
            w = width
            if t > kissaki:
                w = width * (1 - ((t - kissaki) / (1 - kissaki)) ** 1.6)
            spine.append(c - e * width * 0.5)
            cut.append(c - e * width * 0.5 + e * max(w, 0.02))
            rid.append(c - e * width * 0.5 + e * max(w, 0.02) * 0.42)
        spine, cut, rid = map(np.array, (spine, cut, rid))
        th = np.minimum(1, (1 - np.linspace(0, 1, n + 1)) / 0.1 + 0.25)[:, None] * thick / 2
        out = []
        # 絵は行=根元→先、列=棟→刃。左右で鏡写しに使えるよう同じ並びにする
        for s in (1, -1):
            g = np.stack([spine + sd * th * s * 0.8, rid + sd * th * s, cut], axis=1)
            if s < 0:
                g = g[:, ::-1]
            nn = np.cross(g[1, 0] - g[0, 0], g[0, 1] - g[0, 0])
            if np.dot(nn, sd * s) < 0:
                g = g[:, ::-1]
            out.append(self.surface(g, mat, two_sided=False, smooth=False, name='blade', **k))
        g = np.stack([spine + sd * th * 0.8, spine - sd * th * 0.8], axis=1)
        nn = np.cross(g[1, 0] - g[0, 0], g[0, 1] - g[0, 0])
        if np.dot(nn, -e) < 0:
            g = g[:, ::-1]
        out.append(self.surface(g, edge_mat or mat, two_sided=False, smooth=False, name='mune', **k))
        return out

    def petal(self, base, tip, width, mat, normal=(0, 0, -1), curl=0.0, n=4, cup=0.0, shape=None, **k):
        """花弁・羽・葉。base→tip、幅は中ほどが最大。curl=先の反り(px)、cup=縁の持ち上がり(px)。shape=[(t,幅の割合)…]"""
        base, tip = V(base), V(tip)
        ax = tip - base
        nr = V(normal)
        nr = norm(nr - norm(ax) * np.dot(nr, norm(ax)))
        sd = np.cross(norm(ax), nr)
        shape = shape or [(0, .35), (.35, 1), (.7, .85), (1, .08)]
        ts, ws = zip(*shape)
        g = []
        for i in range(n + 1):
            t = i / n
            c = base + ax * t + nr * curl * t * t
            w = np.interp(t, ts, ws) * width / 2
            g.append([c + sd * w * s + nr * cup * abs(s) * (1 - t * .5) for s in (-1, 0, 1)] if cup else [c - sd * w, c + sd * w])
        G = np.array(g)
        if np.dot(np.cross(G[1, 0] - G[0, 0], G[0, 1] - G[0, 0]), nr) < 0:
            G = G[:, ::-1]
        k.setdefault('smooth', bool(cup or curl))
        return self.surface(G, mat, **k)

    def extrude(self, outline, depth, mat, origin=(0, 0, 0), right=(-1, 0, 0), up=(0, 1, 0), side_mat=None, **k):
        """平面の輪郭 [(x,y)…]（正面から見て反時計回り・凸でなくてよい横帯分割）を厚み depth で押し出す。
        輪郭は y の行ごとに左右の端を取った帯として張るので、縦に単調な形（紋・鍔・飾り板）向き。"""
        o, r, u = V(origin), norm(V(right)), norm(V(up))
        f = np.cross(-u, r)      # 表の向き（下×右）
        pts = np.asarray(outline, float)
        ys = np.unique(pts[:, 1])[::-1]
        L, R = [], []
        m = len(pts)
        for y in ys:
            xs = []
            for i in range(m):
                a, b = pts[i], pts[(i + 1) % m]
                lo, hi = min(a[1], b[1]), max(a[1], b[1])
                if lo - 1e-9 <= y <= hi + 1e-9:
                    xs += [a[0], b[0]] if hi - lo < 1e-9 else [a[0] + (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1])]
            L.append((min(xs), y))
            R.append((max(xs), y))

        def P(q, d):
            return o + r * q[0] + u * q[1] + f * d
        es = [self.surface([[P(a, depth / 2), P(b, depth / 2)] for a, b in zip(L, R)], mat, two_sided=False, smooth=False, **k),
              self.surface([[P(b, -depth / 2), P(a, -depth / 2)] for a, b in zip(L, R)], mat, two_sided=False, smooth=False, **k)]
        sm = side_mat or mat
        es.append(self.surface([[P(a, -depth / 2), P(a, depth / 2)] for a in L], sm, two_sided=False, smooth=False, **k))
        es.append(self.surface([[P(b, depth / 2), P(b, -depth / 2)] for b in R], sm, two_sided=False, smooth=False, **k))
        if R[0][0] - L[0][0] > 0.05:
            es.append(self.surface([[P(L[0], -depth / 2), P(R[0], -depth / 2)], [P(L[0], depth / 2), P(R[0], depth / 2)]], sm, two_sided=False, smooth=False, **k))
        if R[-1][0] - L[-1][0] > 0.05:
            es.append(self.surface([[P(L[-1], depth / 2), P(R[-1], depth / 2)], [P(L[-1], -depth / 2), P(R[-1], -depth / 2)]], sm, two_sided=False, smooth=False, **k))
        return es


class Model:
    def __init__(self, path, density=2, seed=1, max_size=512):
        self.path, self.density, self.seed, self.max_size = path, density, seed, max_size
        self.bones, self.order = {}, []
        self.locators, self.colliders = {}, []
        self.image = self.glow = None
        self.size = None
        self.tints = {}         # プレビュー用の既定色 {枠: 0xRRGGBB}。JSON の "tints" にも書く

    # ---- 骨 -------------------------------------------------------------
    def bone(self, name, parent=None, pivot=(0, 0, 0), rot=(0, 0, 0), dyn=None):
        if name in self.bones:
            raise ValueError(f'骨が重複: {name}')
        if parent is not None and parent not in self.bones:
            raise ValueError(f'親の骨がありません: {parent}（{name}）')
        b = Bone(self, name, parent, pivot, rot, dyn)
        self.bones[name] = b
        self.order.append(name)
        return b

    def __getitem__(self, name):
        return self.bones[name]

    def __contains__(self, name):
        return name in self.bones

    def humanoid(self):
        for n, p, v in HUMANOID:
            self.bone(n, p, v)
        return self

    def chain(self, name, parent, points, dyn=None, rots=None):
        """揺れ骨の鎖。points の各点を支点にした name_1, name_2 … を作って返す（最後の点は終端で骨にしない）。"""
        out = []
        for i, p in enumerate(points[:-1]):
            out.append(self.bone(f'{name}_{i + 1}', parent if i == 0 else out[-1].name, p, rots[i] if rots else (0, 0, 0), dyn))
        return out

    def locator(self, name, bone, pos, rot=(0, 0, 0)):
        self.locators[name] = dict(bone=bone, pos=[round(float(v), 3) for v in pos], rot=[round(float(v), 2) for v in rot])

    def collider(self, bone, a, b, r):
        """揺れ骨が中へ入らないカプセル。a,b=束縛座標の両端, r=半径(px)"""
        self.colliders.append(dict(bone=bone, a=[round(float(v), 3) for v in a], b=[round(float(v), 3) for v in b], r=round(float(r), 3)))

    def bone_list(self):
        return [(n, self.bones[n].parent, self.bones[n].pivot, self.bones[n].rot) for n in self.order]

    def elems(self):
        for n in self.order:
            yield from self.bones[n].elems

    # ---- 左右の写し ------------------------------------------------------
    def mirror(self, frm='_r', to='_l', share=True, only=None):
        """名前に _r を含む骨と、その骨の部品を左へ写す。share=True なら画像も共有（左右反転して使う）。"""
        def swap(n):
            if n is None:
                return None
            if n.endswith(frm):
                return n[:-len(frm)] + to
            return n.replace(frm + '_', to + '_')
        for n in list(self.order):
            t = swap(n)
            if t == n or (only and n not in only):
                continue
            b = self.bones[n]
            if t in self.bones:
                nb = self.bones[t]
            else:
                nb = self.bone(t, swap(b.parent), b.pivot * V(-1, 1, 1), b.rot * V(1, -1, -1), dict(b.dyn) if b.dyn else None)
            for e in list(b.elems):
                nb.elems.append(self._mirror_elem(e, nb, share))
        return self

    @staticmethod
    def _mirror_elem(e, nb, share=True):
        fx = V(-1, 1, 1)
        swapf = {'e': 'w', 'w': 'e'}
        ps = []
        for p in e.patches:
            q = Patch(p.grid[:, ::-1] * fx, swapf.get(p.name, p.name), p.mat, p.dens, (p.wpx, p.hpx))
            q.box = (V(-p.box[1][0], p.box[0][1], p.box[0][2]), V(-p.box[0][0], p.box[1][1], p.box[1][2]))
            q.us = 1 - p.us[::-1]
            if share:
                q.src, q.flip = (p.src or p), not p.flip
            ps.append(q)
        frm = to = None
        if e.kind == 'cube':
            frm, to = V(-e.to[0], e.frm[1], e.frm[2]), V(-e.frm[0], e.to[1], e.to[2])
        return Elem(nb, e.kind, ps, e.rot * V(1, -1, -1), e.pivot * fx, e.tint, e.two_sided, e.smooth, frm, to, e.inflate, e.occlude, e.name)

    def copy_elem(self, e, bone):
        nb = self.bones[bone]
        ps = []
        for p in e.patches:
            q = Patch(p.grid, p.name, p.mat, p.dens, (p.wpx, p.hpx))
            q.box, q.src = p.box, p.src or p
            ps.append(q)
        ne = Elem(nb, e.kind, ps, e.rot, e.pivot, e.tint, e.two_sided, e.smooth, e.frm, e.to, e.inflate, e.occlude, e.name)
        nb.elems.append(ne)
        return ne

    # ---- 仕上げ ----------------------------------------------------------
    def cull(self):
        """同じ骨の不透明な箱に完全に埋もれた面を消す。"""
        for n in self.order:
            es = self.bones[n].elems
            solids = [e for e in es if e.kind == 'cube' and e.occlude and len(e.patches) >= 5]
            for e in es:
                for p in e.patches:
                    pts = e.world(p.grid.reshape(-1, 3))
                    for s in solids:
                        if s is e:
                            continue
                        q = (pts - s.pivot) @ euler(s.rot) + s.pivot if s.rot.any() else pts
                        a, b = s.frm - s.inflate, s.to + s.inflate
                        if (q > a + 0.004).all() and (q < b - 0.004).all():
                            p.hidden = True
                            break

    def triangles(self, pose=None, hidden=False, occluders=False):
        """描画と遮蔽計算に使う三角形の列。返り値は辞書の配列たち。"""
        mats = skeleton(self.bone_list(), pose)
        P, N, UV, flags, tint, bone = [], [], [], [], [], []
        for e in self.elems():
            if occluders and not e.occlude:
                continue
            m = mats[e.bone.name]
            for p in e.patches:
                if p.hidden and not hidden:
                    continue
                g = e.world(p.grid.reshape(-1, 3)).reshape(p.grid.shape)
                g = g @ m[:3, :3].T + m[:3, 3]
                if g.shape[0] == 2 and g.shape[1] == 2:
                    nr = np.cross(g[1, 0] - g[0, 1], g[1, 1] - g[0, 0])
                    vn = np.broadcast_to(norm(nr), g.shape)
                else:
                    vn = self._vnormals(g) if e.smooth else None
                R, C = g.shape[0] - 1, g.shape[1] - 1
                if (p.src or p).rect:
                    us, vs = self._uv(p)
                else:
                    us, vs = p.us, p.vs
                for r in range(R):
                    for c in range(C):
                        q = [g[r, c], g[r + 1, c], g[r + 1, c + 1], g[r, c + 1]]
                        uv = [(us[c], vs[r]), (us[c], vs[r + 1]), (us[c + 1], vs[r + 1]), (us[c + 1], vs[r])]
                        if vn is None:
                            fn = norm(np.cross(q[1] - q[3], q[2] - q[0]))
                            ns = [fn] * 4
                        else:
                            ns = [vn[r, c], vn[r + 1, c], vn[r + 1, c + 1], vn[r, c + 1]]
                        for t in ((0, 1, 2), (0, 2, 3)):
                            a = [q[i] for i in t]
                            if np.linalg.norm(np.cross(a[1] - a[0], a[2] - a[0])) < 1e-7:
                                continue
                            P.append(a)
                            N.append([ns[i] for i in t])
                            UV.append([uv[i] for i in t])
                            flags.append(1 if e.two_sided else 0)
                            tint.append(e.tint)
                            bone.append(e.bone.name)
        return dict(P=np.array(P).reshape(-1, 3, 3), N=np.array(N).reshape(-1, 3, 3), UV=np.array(UV).reshape(-1, 3, 2), two=np.array(flags, np.int8), tint=tint, bone=bone)

    @staticmethod
    def _vnormals(g):
        """格子の頂点法線（面法線の平均。端が一致する輪は繋げ、同じ位置の頂点は合算する）"""
        d = np.zeros_like(g)
        fn = np.cross(g[1:, :-1] - g[:-1, 1:], g[1:, 1:] - g[:-1, :-1])
        d[:-1, :-1] += fn
        d[1:, :-1] += fn
        d[1:, 1:] += fn
        d[:-1, 1:] += fn
        key = np.round(g.reshape(-1, 3), 3)
        _, inv = np.unique(key, axis=0, return_inverse=True)
        inv = inv.reshape(-1)
        s = np.zeros((inv.max() + 1, 3))
        np.add.at(s, inv, d.reshape(-1, 3))
        return norm(s[inv]).reshape(g.shape)

    def _uv(self, p):
        """区画の頂点UV（テクセル）。隣の区画が滲まないようほんの少し内側を指す。"""
        s = p.src or p
        x, y, w, h = s.rect
        i = 0.02
        us = p.us if not p.flip else 1 - p.us
        return x + i + us * (w - 2 * i), y + i + p.vs * (h - 2 * i)

    def finish(self, ao=True, size=None, verbose=True):
        """面の整理 → 画像の詰め込み → 塗り → 遮蔽と光の焼き込み。"""
        self.cull()
        todo = []
        for e in self.elems():
            for p in e.patches:
                if p.hidden and p.src is None:
                    if not any(q.src is p and not q.hidden for ee in self.elems() for q in ee.patches):
                        continue
                if p.src is None:
                    todo.append(p)
        self._pack(todo, size)
        W, H = self.size
        self.image = np.zeros((H, W, 4), np.uint8)
        self.glow = np.zeros((H, W, 4), np.uint8)
        occ = self.triangles(occluders=True) if ao else None
        mats = skeleton(self.bone_list())
        for i, p in enumerate(todo):
            x, y, w, h = p.rect
            rgba, gl = _paint.bake(self, p, w, h, mats[p.elem.bone.name], occ, seed=self.seed * 1000 + i)
            self.image[y:y + h, x:x + w] = rgba
            self.glow[y:y + h, x:x + w] = gl
        self.patches = todo
        self.warnings = self.validate()
        if verbose:
            c = self.count()
            used = sum(p.rect[2] * p.rect[3] for p in todo) / (W * H)
            print(f'[model] {self.path}: 部品{c["elems"]} 面{c["faces"]} 骨{len(self.order)} 画像{W}x{H}({used:.0%})')
            for s in self.warnings:
                print('  注意:', s)
        return self

    def count(self):
        faces = sum((p.grid.shape[0] - 1) * (p.grid.shape[1] - 1) for e in self.elems() for p in e.patches if not p.hidden)
        return dict(elems=sum(1 for _ in self.elems()), faces=faces)

    def _pack(self, patches, size=None):
        order = sorted(patches, key=lambda p: (-p.size[1], -p.size[0]))
        sizes = [size] if size else [(64, 64), (128, 64), (128, 128), (256, 128), (256, 256), (512, 256), (512, 512), (1024, 512), (1024, 1024)]
        area = sum(p.size[0] * p.size[1] for p in patches)
        for W, H in sizes:
            if W * H < area or max(W, H) > max(self.max_size, max(size or (0,))):
                continue
            if self._skyline(order, W, H):
                self.size = (W, H)
                return
        raise ValueError(f'{self.path}: 画像に入りきりません（{area}画素）。density を下げるか max_size を上げてください')

    @staticmethod
    def _skyline(order, W, H):
        sky = [(0, 0, W)]   # x, y, 幅
        res = []
        for p in order:
            w, h = p.size
            best = None
            for i, (x, _, _) in enumerate(sky):
                if x + w > W:
                    break
                y, left, j = 0, w, i
                while left > 0:
                    y = max(y, sky[j][1])
                    left -= sky[j][2]
                    j += 1
                if y + h <= H and (best is None or (y + h, x) < best[:2]):
                    best = (y + h, x, y)
            if best is None:
                return False
            _, x, y = best
            res.append((p, (x, y, w, h)))
            ns = []
            for sx, sy, sw in sky:
                if sx + sw <= x or sx >= x + w:
                    ns.append((sx, sy, sw))
                    continue
                if sx < x:
                    ns.append((sx, sy, x - sx))
                if sx + sw > x + w:
                    ns.append((x + w, sy, sx + sw - x - w))
            ns.append((x, y + h, w))
            ns.sort()
            sky = []
            for s in ns:
                if sky and sky[-1][1] == s[1]:
                    sky[-1] = (sky[-1][0], s[1], sky[-1][2] + s[2])
                else:
                    sky.append(s)
        for p, r in res:
            p.rect = r
        return True

    # ---- 検査 ------------------------------------------------------------
    def validate(self, budget=None):
        w = []
        c = self.count()
        if budget and not budget[0] <= c['elems'] <= budget[1]:
            w.append(f'部品数 {c["elems"]} が目安 {budget} の外')
        for n, l in self.locators.items():
            if l['bone'] not in self.bones:
                w.append(f'位置 {n} の骨 {l["bone"]} がない')
        for n in self.order:
            b = self.bones[n]
            if b.dyn and not b.elems and not any(self.bones[o].parent == n for o in self.order):
                w.append(f'揺れ骨 {n} に部品がない')
        # ちらつき: 同じ平面・同じ向きで重なる面
        items = []
        mats = skeleton(self.bone_list())
        for e in self.elems():
            m = mats[e.bone.name]
            for p in e.patches:
                if p.hidden or p.grid.shape[:2] != (2, 2):
                    continue
                g = e.world(p.grid.reshape(-1, 3)) @ m[:3, :3].T + m[:3, 3]
                nr = np.cross(g[2] - g[1], g[3] - g[0])
                L = np.linalg.norm(nr)
                if L > 1e-6:
                    items.append((nr / L, g, e, p))
        if items:
            nr = np.array([i[0] for i in items])
            ce = np.array([i[1].mean(0) for i in items])
            rad = np.array([np.linalg.norm(i[1] - i[1].mean(0), axis=1).max() for i in items])
            d = (nr * ce).sum(1)
            par = nr @ nr.T
            two = np.array([i[2].two_sided for i in items])
            same = (par > 0.9998) | ((par < -0.9998) & (two[:, None] | two[None]))
            off = np.abs(ce @ nr.T - d[None, :])
            dist = np.linalg.norm(ce[:, None] - ce[None], axis=2)
            hit = same & (off < 0.012) & (dist < rad[:, None] + rad[None])
            seen = 0
            for i, j in zip(*np.nonzero(np.triu(hit, 1))):
                ar = self._overlap(items[i][1], items[j][1], nr[i])
                if items[i][2] is items[j][2] or ar < 0.12:
                    continue
                seen += 1
                if seen <= 14:
                    a, b = items[i], items[j]
                    w.append(f'面の重なり {a[2].bone.name}/{a[2].name or a[2].kind}.{a[3].name} と {b[2].bone.name}/{b[2].name or b[2].kind}.{b[3].name} 中心{np.round(a[1].mean(0), 2)} 面積{ar:.1f}')
            if seen > 14:
                w.append(f'面の重なり ほか{seen - 14}件')
        return w

    @staticmethod
    def _overlap(a, b, n):
        x = norm(np.cross(n, V(0.3, 1, 0.2)))
        y = np.cross(n, x)

        def poly(g):
            return [np.array([np.dot(g[i], x), np.dot(g[i], y)]) for i in (0, 1, 3, 2)]

        def ccw(p):
            s = sum(p[i][0] * p[(i + 1) % 4][1] - p[(i + 1) % 4][0] * p[i][1] for i in range(4))
            return p if s > 0 else p[::-1]
        A, B = ccw(poly(a)), ccw(poly(b))
        out = A
        for i in range(4):
            p, q = B[i], B[(i + 1) % 4]
            inp, out = out, []
            for k in range(len(inp)):
                s, e = inp[k], inp[(k + 1) % len(inp)]
                ds = (q[0] - p[0]) * (s[1] - p[1]) - (q[1] - p[1]) * (s[0] - p[0])
                de = (q[0] - p[0]) * (e[1] - p[1]) - (q[1] - p[1]) * (e[0] - p[0])
                if ds >= 0:
                    out.append(s)
                if ds * de < 0:
                    out.append(s + (e - s) * ds / (ds - de))
            if not out:
                return 0.0
        return abs(sum(out[i][0] * out[(i + 1) % len(out)][1] - out[(i + 1) % len(out)][0] * out[i][1] for i in range(len(out)))) / 2

    # ---- 書き出し ---------------------------------------------------------
    def to_json(self):
        def r(a, n=3):
            return [round(float(v), n) + 0.0 for v in a]
        bones = []
        for n in self.order:
            b = self.bones[n]
            o = {'name': n}
            if b.parent:
                o['parent'] = b.parent
            o['pivot'] = r(b.pivot)
            if b.rot.any():
                o['rot'] = r(b.rot, 2)
            cubes, meshes = [], {}
            for e in b.elems:
                vis = [p for p in e.patches if not p.hidden]
                if not vis:
                    continue
                if e.kind == 'cube':
                    c = {'from': r(e.frm), 'to': r(e.to)}
                    if e.inflate:
                        c['inflate'] = round(e.inflate, 3)
                    if e.rot.any():
                        c['pivot'], c['rot'] = r(e.pivot), r(e.rot, 2)
                    if e.tint:
                        c['tint'] = e.tint
                    uv = {}
                    for p in vis:
                        us, vs = self._uv(p)
                        uv[p.name] = r([us[0], vs[0], us[-1], vs[-1]], 2)
                    c['uv'] = uv
                    cubes.append(c)
                    continue
                # 描き方の同じ面は1つの mesh にまとめる（smooth な物は部品ごとに分ける。法線が混ざるため）
                key = (e.smooth and id(e), e.two_sided, e.tint)
                me = meshes.setdefault(key, {'v': [], 'f': [], '_i': {}, 'smooth': bool(e.smooth), 'two_sided': bool(e.two_sided), 'tint': e.tint})
                for p in vis:
                    g = e.world(p.grid.reshape(-1, 3)).reshape(p.grid.shape)
                    us, vs = self._uv(p)

                    def vi(q):
                        kq = tuple(r(q))
                        if kq not in me['_i']:
                            me['_i'][kq] = len(me['v'])
                            me['v'].append(list(kq))
                        return me['_i'][kq]
                    for i in range(g.shape[0] - 1):
                        for j in range(g.shape[1] - 1):
                            q = [(i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1)]
                            ids = [vi(g[a]) for a in q]
                            uvs = [(us[a[1]], vs[a[0]]) for a in q]
                            keep = [k for k in range(4) if ids[k] != ids[k - 1]]
                            if len(set(ids)) < 3:
                                continue
                            if len(keep) == 3:
                                ids, uvs = [ids[k] for k in keep], [uvs[k] for k in keep]
                                ids.append(ids[2])
                                uvs.append(uvs[2])
                            me['f'].append(ids + r([c for t in uvs for c in t], 2))
            if cubes:
                o['cubes'] = cubes
            if meshes:
                o['mesh'] = []
                for me in meshes.values():
                    d = {'v': me['v'], 'f': me['f'], 'smooth': me['smooth'], 'two_sided': me['two_sided']}
                    if me['tint']:
                        d['tint'] = me['tint']
                    o['mesh'].append(d)
            if b.dyn:
                o['dyn'] = b.dyn
            bones.append(o)
        out = {'texture': f'textures/nk/{self.path}.png'}
        if self.glow.any():
            out['glow'] = f'textures/nk/{self.path}_glow.png'
        out['size'] = list(self.size)
        if self.tints:
            out['tints'] = {k: f'{v:06X}' for k, v in self.tints.items()}
        out['bones'] = bones
        if self.locators:
            out['locators'] = self.locators
        if self.colliders:
            out['colliders'] = self.colliders
        return out

    def save(self, assets=ASSETS):
        if self.image is None:
            self.finish()
        jp = os.path.join(assets, 'nk_models', self.path + '.json')
        tp = os.path.join(assets, 'textures/nk', self.path + '.png')
        os.makedirs(os.path.dirname(jp), exist_ok=True)
        os.makedirs(os.path.dirname(tp), exist_ok=True)
        js = json.dumps(self.to_json(), ensure_ascii=False, separators=(',', ':'))
        with open(jp, 'w', encoding='utf-8') as f:
            f.write(js.replace('{"name"', '\n{"name"'))
        Image.fromarray(self.image).save(tp, optimize=True)
        gp = tp[:-4] + '_glow.png'
        if self.glow.any():
            Image.fromarray(self.glow).save(gp, optimize=True)
        elif os.path.exists(gp):
            os.remove(gp)
        return jp
