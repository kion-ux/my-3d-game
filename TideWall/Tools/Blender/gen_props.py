#!/usr/bin/env python
"""小道具一式 (樽・木箱・荷車・屋台・街灯・小舟・像・武具棚ほか) と、エンジン補助メッシュ (SM_FxQuad など)

  python gen_props.py                 全メッシュを書き出し、Data/kit/gen_props.json を更新
  python gen_props.py --only Cart     名前の一部で絞る (カンマ区切り。SM_ は省略可)
  python gen_props.py --preview       書き出さずに見本の場面を撮る (--scene square,quay で絞る / --quick = 簡易描画)
  python gen_props.py --check         書き出したうえで、読み直し検査と同一平面の検査をする
形は gen_gimmicks.Kit を継いだ K に部材として積む。1 部材 = 1 つの閉じた立体。葉札だけが開いた面。
"""
import argparse
import contextlib
import json
import math
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from twlib import *  # noqa: F401,F403,E402
import bmesh  # noqa: E402
import bpy  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Vector  # noqa: E402

import gen_gimmicks as GG  # noqa: E402
from gen_gimmicks import Kit, V3, X, Y, Z, circ, emblem, frame, kit_mat, low, rect, unit  # noqa: E402

OAK, PLANK, IRON, RUST, BRASS = "MI_TimberOak", "MI_WoodPlank", "MI_IronForged", "MI_IronRust", "MI_BrassAged"
TEAL, OXIDE, OCHRE, GRAPH = ("MI_SteelPaint_" + c for c in ("Teal", "Oxide", "Ochre", "Graphite"))
W_OX, W_TE, W_BO, W_IV = ("MI_WoodPaint_" + c for c in ("Oxide", "Teal", "Bottle", "Ivory"))
C_MA, C_IN, C_RA = ("MI_CanvasCloth_" + c for c in ("Madder", "Indigo", "Raw"))
TRIM, RUBBLE, BRICK, CLAY, SLATE = "MI_StoneTrim", "MI_StoneRubble", "MI_BrickOld", "MI_RoofClay", "MI_RoofSlate"
ROPE, LEATHER, COPPER, CRUST, LIME = "MI_RopeHemp", "MI_LeatherWorn", "MI_CopperPatina", "MI_PlasterLime_Ochre", "MI_PlasterLime_Cream"
LANTERN, IVY, WATER, GRAVEL = "MI_Lantern", "MI_Ivy", "MI_Water", "MI_GravelWet"
for _k, _t in dict(BrickOld=2.0, RoofClay=2.0, RoofSlate=2.0, GravelWet=2.0, MossGround=2.0, Cobble=2.0, Flagstone=3.0, PlasterWorn=3.0, Water=4.0,
                   RopeSteel=1.0).items():
    GG.TILE.setdefault(_k, _t)

# 板目 1 枚ごとの V 範囲 (px / 2048, 上から)。単品の板に継ぎ目の線が出ないよう、この中へ収める
ROWS = {"WoodPlank": [(4, 176), (184, 365), (373, 535), (543, 704), (712, 886), (1113, 1275), (1283, 1492), (1500, 1656), (1664, 1822)],
        "WoodPaint": [(6, 208), (218, 424), (434, 636), (646, 830), (840, 1024), (1034, 1218), (1228, 1423), (1433, 1626), (1636, 1846)]}
WORLD = {"BrickOld", "StoneRubble", "StoneAshlar", "Flagstone"}        # 目地が水平のセットは実寸の平面投影


def rot(yaw=0.0, pitch=0.0, roll=0.0):
    a, b, c = (math.radians(q) for q in (yaw, pitch, roll))
    ca, sa, cb, sb, cc, sc = math.cos(a), math.sin(a), math.cos(b), math.sin(b), math.cos(c), math.sin(c)
    return np.array([[ca, -sa, 0], [sa, ca, 0], [0, 0, 1]]) @ np.array([[cb, 0, sb], [0, 1, 0], [-sb, 0, cb]]) @ np.array([[1, 0, 0], [0, cc, -sc], [0, sc, cc]])


class K(Kit):
    """Kit + 入れ子の座標変換・板 1 枚ごとの木目・布・葉札"""

    def __init__(self, name, **k):
        k.setdefault("grime", low(0.0, 0.5, 0.35))
        super().__init__(name, **k)
        self.T = np.eye(4)
        self.closed, self.leaf, self.wide = [], [], False
        self.solid_col = True

    @contextlib.contextmanager
    def at(self, p=(0, 0, 0), yaw=0.0, pitch=0.0, roll=0.0, s=1.0):
        old = self.T
        M = np.eye(4)
        M[:3, :3], M[:3, 3] = rot(yaw, pitch, roll) * s, p
        self.T = old @ M
        yield self
        self.T = old

    def tf(self, P):
        return np.asarray(P, float) @ self.T[:3, :3].T + self.T[:3, 3]

    def cbox(self, c, s, rot=None):
        super().cbox(c, s, rot)
        self.col[-1] = [self.tf(q) for q in self.col[-1]]
        return self

    def chull(self, pts):
        self.col.append([self.tf(p) for p in pts])
        return self

    def ccyl(self, p0, p1, r, n=8, r2=None):
        F = frame(np.asarray(p1, float) - np.asarray(p0, float))
        C = circ(1.0, n, math.pi / n)
        return self.chull([np.asarray(p, float) + F[:, 1] * a * q + F[:, 2] * b * q for p, q in ((p0, r), (p1, r2 or r)) for a, b in C])

    def hook(self, *ps):
        return super().hook(*[self.tf(p) for p in ps])

    def perch(self, *ps):
        return super().perch(*[self.tf(p) for p in ps])

    def _tail(self, f0, n, closed, g, b, a, W):
        """面番号と頂点色の帳尻を合わせる (raw 用)"""
        self.fe += [self.ne] * (len(self.f) - f0)
        self.ne += 1
        self.closed += [closed] * (len(self.f) - f0)
        gg = np.full(n, float(g)) + (self.grime_fn(W) if self.grime_fn else 0)
        bb = np.full(n, float(b)) + (self.moss_fn(W) if self.moss_fn else 0)
        self.g.append(np.clip(gg * self.rng.uniform(0.75, 1.25, n), 0, 1))
        self.b.append(np.clip(bb * self.rng.uniform(0.6, 1.3, n), 0, 1))
        self.a.append(np.full(n, self.rng.uniform(0.3, 1.0) if a is None else a))
        self.nv += n

    def loft(self, rings, mat, closed=False, caps=(True, True), cap_u=None, **k):
        P = self.tf(rings)
        f0, u0 = len(self.f), len(self.uv)
        if cap_u is not None:
            cap_u = self.T[:3, :3] @ np.asarray(cap_u, float)
        super().loft(P, mat, closed=closed, caps=caps, cap_u=cap_u, **k)
        self.closed += [True] * (len(self.f) - f0)
        tex = mat[3:].split("_")[0]
        if tex in ROWS and P.shape[1] in (4, 8) and not self.wide:
            self._rows(P, f0, u0, tex, closed)
        elif tex in WORLD:
            V, i = P.reshape(-1, 3), u0
            t = GG.TILE[tex]
            for f in self.f[f0:]:
                q = V[np.asarray(f) - (self.nv - len(V))]
                n = np.abs(np.cross(q[1] - q[0], q[2] - q[0]))
                a, b = ((1, 2), (0, 2), (0, 1))[int(np.argmax(n))]
                for p in q:
                    self.uv[i] = (p[a] / t, p[b] / t)
                    i += 1
        return self

    def _rows(self, P, f0, u0, tex, closed):
        """板の各面を、テクスチャの板 1 枚の中へ収める"""
        m, n = P.shape[:2]
        R, tile, r0 = ROWS[tex], GG.TILE[tex], int(self.rng.integers(9))
        c = 1 if tex == "WoodPlank" else 0                   # 継ぎ目と直交する UV 成分
        w = np.linalg.norm(np.roll(P, -1, 1) - P, axis=2).max(0)
        i = u0

        def cell(j, width):
            a, b = R[(r0 + j) % len(R)]
            a, b = a / 2048, b / 2048
            if c:
                a, b = 1 - b, 1 - a
            return (a + b) / 2, min(1 / tile, (b - a) * 0.97 / max(width, 1e-6))

        for _ in range(m if closed else m - 1):
            for j in range(n):
                mid, sc = cell(j * 4 // n, w[j])
                for q, sg in zip(range(4), (-1, 1, 1, -1)):
                    t = list(self.uv[i + q])
                    t[c] = mid + sg * w[j] * sc / 2
                    self.uv[i + q] = tuple(t)
                i += 4
        for f in self.f[f0 + (m if closed else m - 1) * n:]:
            v = np.array(self.uv[i:i + len(f)])
            mid, sc = cell(5, np.ptp(v[:, c]) * tile)
            v[:, c] = mid + (v[:, c] - (v[:, c].max() + v[:, c].min()) / 2) * tile * sc
            self.uv[i:i + len(f)] = [tuple(q) for q in v]
            i += len(f)

    def raw(self, V, F, UV, mats, closed=True, g=0.0, b=0.0, a=None):
        V = self.tf(V)
        f0, b0 = len(self.f), self.nv
        for f, uv, mt in zip(F, UV, mats if not isinstance(mats, str) else [mats] * len(F)):
            if mt not in self.mats:
                self.mats.append(mt)
            self.f.append(tuple(b0 + int(i) for i in f))
            self.uv += [tuple(map(float, q)) for q in uv]
            self.m.append(self.mats.index(mt))
        self.v.append(V)
        self._tail(f0, len(V), closed, g, b, a, V)
        return self

    def cloth(self, G, t, mat, g=0.08, b=0.0, a=None, tile=1.0):
        """格子 G[行][列] を厚み t の布にする。mat は名前か (行, 列) → 名前"""
        G = np.asarray(G, float)
        R, C = G.shape[:2]
        N = np.cross(np.gradient(G, axis=0), np.gradient(G, axis=1))
        N /= np.maximum(np.linalg.norm(N, axis=2, keepdims=True), 1e-9)
        V = np.concatenate([(G + N * t / 2).reshape(-1, 3), (G - N * t / 2).reshape(-1, 3)])
        o = self.rng.random(2)
        u = np.r_[0, np.cumsum(np.linalg.norm(np.diff(G, axis=1), axis=2).mean(0))] / tile + o[0]
        v = np.r_[0, np.cumsum(np.linalg.norm(np.diff(G, axis=0), axis=2).mean(1))] / tile + o[1]
        mt = mat if callable(mat) else (lambda r, c: mat)
        F, U, M = [], [], []
        top, bot = (lambda r, c: r * C + c), (lambda r, c: R * C + r * C + c)
        for r in range(R - 1):
            for c in range(C - 1):
                uv = [(u[c], v[r]), (u[c + 1], v[r]), (u[c + 1], v[r + 1]), (u[c], v[r + 1])]
                q = [(r, c), (r, c + 1), (r + 1, c + 1), (r + 1, c)]
                F += [[top(*x) for x in q], [bot(*x) for x in q[::-1]]]
                U += [uv, uv[::-1]]
                M += [mt(r, c)] * 2
        e = t / tile
        for r in range(R - 1):
            for c, s in ((0, 1), (C - 1, -1)):
                q = [top(r, c), top(r + 1, c), bot(r + 1, c), bot(r, c)][::s]
                F.append(q)
                U.append([(u[c], v[r]), (u[c], v[r + 1]), (u[c] + e, v[r + 1]), (u[c] + e, v[r])][::s])
                M.append(mt(r, min(c, C - 2)))
        for c in range(C - 1):
            for r, s in ((0, -1), (R - 1, 1)):
                q = [top(r, c), top(r, c + 1), bot(r, c + 1), bot(r, c)][::s]
                F.append(q)
                U.append([(u[c], v[r]), (u[c + 1], v[r]), (u[c + 1], v[r] + e), (u[c], v[r] + e)][::s])
                M.append(mt(min(r, R - 2), c))
        return self.raw(V, F, U, M, True, g, b, a)

    def leafcard(self, c, n, up, size, cell, nrm=None, ao=1.0, bend=0.0, aspect=1.0):
        """葉札 1 枚 (中央で折れる 4 三角)。nrm = 陰影用の法線 (樹冠の外向き)"""
        n = unit(n)
        s = unit(np.cross(up, n))
        w = np.cross(n, s)
        r, q = divmod(cell, 4)
        x0, x1, y1, y0 = (q + 0.02) / 4, (q + 0.98) / 4, 1 - (r + 0.02) / 4, 1 - (r + 0.98) / 4
        c = np.asarray(c, float)
        h = size / 2
        rows = [(-h, 0, y0), (0, bend * size, (y0 + y1) / 2), (h, 0, y1)] if bend else [(-h, 0, y0), (h, 0, y1)]
        V = [c + s * a * h * aspect + w * b + n * d for b, d, _ in rows for a in (-1, 1)]
        U = [(u, v) for _, _, v in rows for u in (x0, x1)]
        F = [(0, 1, 3, 2), (2, 3, 5, 4)][:len(rows) - 1]
        i = self.nv
        self.raw(V, F, [[U[j] for j in f] for f in F], IVY, closed=False, a=self.rng.uniform(0.2, 1.0))
        nn = unit(self.T[:3, :3] @ np.asarray(nrm if nrm is not None else n, float))
        self.leaf.append((i, len(V), nn, np.clip(ao + self.rng.uniform(-0.08, 0.08), 0.2, 1.0)))
        return self

    def nail(self, p, N, r=0.006, mat=IRON):
        F = frame(N)
        p = np.asarray(p, float) - F[:, 0] * 0.001
        C = circ(1, 4, self.rng.random() * 3)
        self.loft([p + np.outer(C[:, 0] * r, F[:, 1]) + np.outer(C[:, 1] * r, F[:, 2]),
                   p + F[:, 0] * r * 0.6 + np.outer(C[:, 0] * r * .6, F[:, 1]) + np.outer(C[:, 1] * r * .6, F[:, 2])], mat, caps=(False, True))
        self.ends = self.ends[:-2]
        return self

    def rope(self, path, r=0.012, n=5, **k):
        return self.pipe(path, r, ROPE, n, **k)

    def ball(self, c, r, mat, n=8, m=4, sq=1.0, **k):
        t = np.linspace(0.16, math.pi - 0.16, m + 1)
        return self.lathe(np.asarray(c, float), Z, [(-math.cos(a) * r * sq, math.sin(a) * r) for a in t], mat, n, **k)

    def solid(self, ob, mat, tile, g=0.1, b=0.0, a=0.7):
        """Blender のメッシュを箱投影 UV で取り込む (原寸・この座標系)"""
        me = ob.data
        co = np.empty(len(me.vertices) * 3)
        me.vertices.foreach_get("co", co)
        co = co.reshape(-1, 3)
        F = [tuple(p.vertices) for p in me.polygons]
        U = []
        for p in me.polygons:
            q = co[list(p.vertices)]
            k = int(np.argmax(np.abs(np.array(p.normal))))
            i, j = ((1, 2), (0, 2), (0, 1))[k]
            U.append(np.column_stack([q[:, i], q[:, j]]) / tile)
        self.raw(co, F, U, mat, True, g, b, a)
        bpy.data.objects.remove(ob)
        return self

    def build(self, rays=24):
        V = np.vstack(self.v)
        me = bpy.data.meshes.new(self.name)
        me.from_pydata(V.tolist(), [], self.f)
        me.uv_layers.new(name="UVMap").uv.foreach_set("vector", np.asarray(self.uv, np.float32).ravel())
        for m in self.mats:
            me.materials.append(kit_mat(m))
        me.polygons.foreach_set("material_index", self.m)
        c = me.color_attributes.new("Col", "BYTE_COLOR", "POINT")
        G, B, A = (np.concatenate(q) for q in (self.g, self.b, self.a))
        c.data.foreach_set("color", np.column_stack([np.ones(len(V)), G, B, A]).ravel())
        me.color_attributes.active_color = c
        ob = link(bpy.data.objects.new(self.name, me))
        bm = bmesh.new()
        bm.from_mesh(me)
        bm.faces.ensure_lookup_table()
        bmesh.ops.recalc_face_normals(bm, faces=[f for f, q in zip(bm.faces, self.closed) if q])
        bm.to_mesh(me)
        bm.free()
        smooth(ob, 48)
        ao = vertex_ao(ob, dist=self.ao, rays=rays, ground=self.ground, floor=0.22, tint=A)
        for e, nb in self.ends:
            ao[e] = np.maximum(ao[e], np.maximum(0.72 * ao[nb], 0.5))
        me = ob.data
        if self.leaf:
            nl = np.empty(len(me.loops) * 3, np.float32)
            me.corner_normals.foreach_get("vector", nl)
            nl = nl.reshape(-1, 3)
            vi = np.empty(len(me.loops), int)
            me.loops.foreach_get("vertex_index", vi)
            vn = np.full((len(V), 3), np.nan)
            for i, n, nn, q in self.leaf:
                vn[i:i + n], ao[i:i + n] = nn, q
            hit = ~np.isnan(vn[vi, 0])
            nl[hit] = vn[vi][hit]
            me.normals_split_custom_set(nl.tolist())
        me.color_attributes["Col"].data.foreach_set("color", np.column_stack([ao, G, B, A]).ravel())
        return ob


BUILD = {}


def mesh(fn):
    BUILD["SM_" + fn.__name__] = fn
    return fn


# ================================================================ 共通部品
def spiral(c, r0, r1, a0, a1, U, W, n=14):
    """平面 (U, W) 上の渦"""
    c, U, W = np.asarray(c, float), np.asarray(U, float), np.asarray(W, float)
    t = np.linspace(0, 1, n)
    return [c + (U * math.cos(math.radians(a0 + (a1 - a0) * q)) + W * math.sin(math.radians(a0 + (a1 - a0) * q))) * (r0 + (r1 - r0) * q) for q in t]


def strap(k, path, w, t, mat, N, **kw):
    """帯鉄。N = 帯の幅方向"""
    P = [np.asarray(p, float) for p in path]
    N = unit(N)
    rg = []
    for i, p in enumerate(P):
        d = unit(P[min(i + 1, len(P) - 1)] - P[max(i - 1, 0)])
        s = np.cross(N, d)
        rg.append([p + N * a + s * b for a, b in ((-w / 2, -t / 2), (w / 2, -t / 2), (w / 2, t / 2), (-w / 2, t / 2))])
    return k.loft(rg, mat, **kw)


def nailrow(k, p0, p1, n, N, r=0.006):
    p0, p1 = np.asarray(p0, float), np.asarray(p1, float)
    for t in (np.arange(n) + 0.5) / n:
        k.nail(p0 + (p1 - p0) * t + k.rng.normal(0, 0.003, 3) * (1 - np.abs(unit(N))), N, r)


def staves(k, H, R, r, n=16, mat=OAK, t=0.022, seg=4, z0=0.0, bulge=1.0):
    """樽・桶の側板。1 枚ずつ厚みと出入りを変え、合わせ目を溝として見せる"""
    for i in range(n):
        a = TAU * i / n
        d, s = V3(math.cos(a), math.sin(a), 0), V3(-math.sin(a), math.cos(a), 0)
        j = k.rng.uniform(-0.0025, 0.0025)
        e0, e1 = k.rng.uniform(-0.004, 0.004, 2)
        rg = []
        for q in np.linspace(0, 1, seg + 1):
            rr = r + (R - r) * (1 - (2 * q - 1) ** 2) ** bulge + j
            hw = rr * math.tan(math.pi / n)
            z = z0 + H * q + (e0 if q == 0 else e1 if q == 1 else 0)
            rg.append([d * (rr - t) - s * hw * 0.93 + Z * z, d * (rr - t) + s * hw * 0.93 + Z * z,
                       d * (rr - 0.004) + s * hw * 0.985 + Z * z, d * (rr + 0.001) + s * hw * 0.70 + Z * z,
                       d * (rr + 0.001) - s * hw * 0.70 + Z * z, d * (rr - 0.004) - s * hw * 0.985 + Z * z])
        k.loft(rg, mat)


def hoop(k, z, w, r1, r2, mat=IRON, n=20, t=0.0045):
    k.lathe((0, 0, z), Z, [(-w / 2, r1 - 0.008), (-w / 2, r1 + t), (w / 2, r2 + t), (w / 2, r2 - 0.008)], mat, n, caps=(False, False), ph=0.13)
    k.ends = k.ends[:-2]


def barrel(k, H=0.92, R=0.34, r=0.285, n=16, top=True):
    staves(k, H, R, r, n)
    rad = lambda z: r + (R - r) * (1 - (2 * z / H - 1) ** 2)
    for z, w in ((0.045, 0.045), (0.20, 0.036), (H - 0.20, 0.036), (H - 0.045, 0.045)):
        hoop(k, z, w, rad(z - w / 2), rad(z + w / 2))
    k.cyl((0, 0, 0.02), (0, 0, 0.05), r - 0.012, OAK, 12)
    if top:
        ri = r - 0.016
        for i in range(3):                                       # 鏡板 3 枚
            y0, y1 = -ri + 2 * ri * i / 3 + 0.0015, -ri + 2 * ri * (i + 1) / 3 - 0.0015
            q = [(math.sqrt(max(ri * ri - y * y, 0.0)), y) for y in np.linspace(y0, y1, 5)]
            k.prism([(x, y) for x, y in q] + [(-x, y) for x, y in q[::-1]], 0.02, OAK, (0, 0, H - 0.034 + k.rng.uniform(-.002, .002)), X, Y)
        k.cyl((0.11, 0.05, H - 0.03), (0.11, 0.05, H - 0.012), 0.022, OAK, 8)


def crate(k, sx, sy, sz, mat=PLANK, trim=OAK, nb=4, lid=True, iron=False, nails=True, battens=True):
    """板箱。外形 = (sx, sy, sz)。桟と鉄帯はその外へ 16 mm 出る"""
    t, r = 0.018, k.rng
    k.wide = True
    k.box((0, 0, sz / 2 - 0.004), (sx - 2 * t - 0.004, sy - 2 * t - 0.004, sz - 0.03), OAK, 0, grime=0.9, tint=0.0)
    k.wide = False
    h = (sz - 0.012) / nb
    for s in (-1, 1):
        for i in range(nb):
            z = 0.006 + h * (i + 0.5)
            hh = h - r.uniform(0.004, 0.010)
            j = r.uniform(-0.003, 0.002)
            k.beam((-sx / 2 + r.uniform(0, .006), s * (sy / 2 - t / 2 + j), z), (sx / 2 - r.uniform(0, .006), s * (sy / 2 - t / 2 + j), z + r.uniform(-.003, .003)), t, hh, mat, 0.003)
            j = r.uniform(-0.003, 0.002)
            k.beam((s * (sx / 2 - t / 2 + j), -sy / 2 + t, z), (s * (sx / 2 - t / 2 + j), sy / 2 - t, z + r.uniform(-.003, .003)), t, hh, mat, 0.003)
    if battens:
        for s in (-1, 1):
            for e in (-1, 1):
                x, y = e * (sx / 2 - 0.045), s * (sy / 2 + 0.008)
                k.beam((x, y, 0.004), (x + r.uniform(-.004, .004), y, sz - 0.004), 0.075, 0.016, trim, 0.003, up=Y)
                x, y = s * (sx / 2 + 0.008), e * (sy / 2 - 0.030)
                k.beam((x, y, 0.004), (x, y + r.uniform(-.004, .004), sz - 0.004), 0.075, 0.016, trim, 0.003, up=X)
                if nails:
                    for i in range(nb):
                        z = 0.006 + h * (i + 0.5)
                        k.nail((e * (sx / 2 - 0.045) + r.uniform(-.015, .015), s * (sy / 2 + 0.016), z), Y * s)
                        k.nail((s * (sx / 2 + 0.016), e * (sy / 2 - 0.030) + r.uniform(-.015, .015), z), X * s)
    if lid:
        n = max(3, round(sy / 0.16))
        w = sy / n
        for i in range(n):
            y = -sy / 2 + w * (i + 0.5)
            k.beam((-sx / 2 - .006 + r.uniform(-.006, .006), y, sz + .009), (sx / 2 + .006 + r.uniform(-.006, .006), y + r.uniform(-.002, .002), sz + .009 + r.uniform(-.002, .002)), w - r.uniform(.004, .009), 0.018, mat, 0.003)
        for e in (-1, 1):
            k.beam((e * sx * 0.31, -sy / 2 + .02, sz + .026), (e * sx * 0.31 + r.uniform(-.01, .01), sy / 2 - .02, sz + .026), 0.07, 0.016, trim, 0.003)
            if nails:
                nailrow(k, (e * sx * 0.31, -sy / 2 + .03, sz + .034), (e * sx * 0.31, sy / 2 - .03, sz + .034), n, Z)
    if iron:
        for x in (-sx * 0.36, sx * 0.36):
            q = sy / 2 + 0.003
            strap(k, [(x, -q, 0.0), (x, -q, sz * .5), (x, -q, sz + .024), (x, 0, sz + .0255), (x, q, sz + .024), (x, q, sz * .5), (x, q, 0.0)], 0.04, 0.005, IRON, X)
            for s in (-1, 1):
                for z in (0.06, sz * .5, sz - .05):
                    k.nail((x, s * (q + .002), z), Y * s, 0.008)


def sack(k, h=0.62, r=0.24, mat=C_RA, lean=0.0, n=14, tie=True, flat=1.0):
    """口を縛った麻袋"""
    p, q = k.rng.uniform(0, TAU, 2)
    n = max(n, 16)
    pr = [(0.0, .72, 0), (.03, .95, 0), (.16, 1.06, .02), (.36, 1.05, .03), (.56, .96, .05), (.70, .74, .09), (.785, .40, .16), (.82, .27, .16), (.86, .30, .2), (.93, .46, .26), (1.0, .50, .3)]
    rg = []
    for z, s, f in pr:
        a = np.arange(n) * TAU / n
        w = 1 + f * np.where(np.arange(n) % 2, 1, -1) * (.6 + .4 * np.cos(a * 3 + p)) + 0.06 * np.cos(a * 2 + q + z * 3) + (0.045 * np.sin(a * 3 + z * 8 + q) if .02 < z < .7 else 0)
        rg.append(np.column_stack([np.cos(a) * r * s * w * flat + lean * h * z * z, np.sin(a) * r * s * w, np.full(n, h * z) + 0.014 * np.cos(a * 3 + q) * (z > .3)]))
    k.loft(rg, mat, grime=.45, tint=k.rng.uniform(.0, .25))
    if tie:
        c = V3(lean * h * .82 ** 2, 0, h * .815)
        k.torus(c, Z, r * .285, 0.009, ROPE, 10, 4)
        k.torus(c + Z * .014, V3(.05, .02, 1), r * .285, 0.009, ROPE, 10, 4)


def pillow(k, L=0.56, W=0.32, H=0.17, mat=C_RA, sag=0.0):
    """寝かせた土のう (長手 = Y)"""
    rg = []
    p = k.rng.uniform(0, TAU)
    for t in (0, .035, .10, .25, .5, .75, .90, .965, 1):
        e = abs(2 * t - 1)
        w, h = W / 2 * (1 - 0.30 * e ** 5), H / 2 * (max(1 - e ** 3.2, 0.0) ** 0.55 * 0.94 + 0.06)
        a = np.arange(10) * TAU / 10 + 0.314
        cx, cz = np.cos(a), np.sin(a)
        x = np.sign(cx) * np.abs(cx) ** .75 * w * (1 + .04 * np.sin(p + 7 * t))
        z = np.sign(cz) * np.abs(cz) ** .75 * h * np.where(cz < 0, .9, 1.05) + H / 2 - sag * math.sin(math.pi * t) + 0.007 * np.sin(5 * a + p + 9 * t)
        rg.append(np.column_stack([x, np.full(10, (t - .5) * L), z]))
    k.loft(rg, mat, grime=.4, tint=k.rng.uniform(.0, .45))


def ropecoil(k, R=0.30, r=0.016, turns=4, rings=2, n=16, tail=True, lay=5):
    """巻いた綱。段ごとに外→内へ重ねる"""
    P = []
    for j in range(rings):
        for i in range(turns):
            rad = R - i * r * 1.92 if j % 2 == 0 else R - (turns - 1 - i) * r * 1.92
            for q in range(n):
                t = q / n
                nx = rad + (-(r * 1.92) if j % 2 == 0 else r * 1.92) * t * (i < turns - 1)
                a = TAU * t + j * .4
                z = r + j * r * 1.75 + (r * 1.75 * t if i == turns - 1 and j < rings - 1 else 0) + k.rng.normal(0, r * .10)
                P.append((math.cos(a) * nx, math.sin(a) * nx * .98, z))
    if tail:
        a = TAU * 1.0 + (rings - 1) * .4
        q = V3(*P[-1])
        P += [q + V3(.03, .07, .004), V3(R * .98, R * .55, r * 2.2), V3(R * 1.25, R * .75, r), V3(R * 1.5, R * .62, r), V3(R * 1.72, R * .75, r)]
    k.rope(P, r, lay)


def lantern_head(k, O=(0, 0, 0), s=1.0, body=IRON, cap=COPPER):
    """四角い街灯の灯室。O = 底の中心、高さ約 0.80 s。枠は硝子より 7 mm 前に出る"""
    with k.at(O, s=s):
        a, b, h = 0.115, 0.175, 0.40                              # 底の半幅・上の半幅・硝子の高さ
        q = math.sqrt(2)
        k.lathe((0, 0, 0), Z, [(-.045, .05), (-.02, .06), (-.012, a * q + .012), (.010, a * q + .018), (.022, a * q + .004)], body, 4)
        k.loft([[(sx * (r - .010), sy * (r - .010), z) for sx, sy in ((-1, -1), (1, -1), (1, 1), (-1, 1))] for r, z in ((a, .018), (b, h + .015))], LANTERN, tint=1.0)
        for i in range(4):
            c, d = ((1, 1), (-1, 1), (-1, -1), (1, -1))[i], ((-1, 1), (-1, -1), (1, -1), (1, 1))[i]
            k.beam((c[0] * a, c[1] * a, .012), (c[0] * b, c[1] * b, h + .02), .020, .020, body, .004, up=V3(c[0], c[1], 0))
            for f, w in ((0.03, .020), (0.62, .010), (0.985, .022)):
                r = a + (b - a) * f - (.004 if w == .010 else 0)
                k.beam((c[0] * r, c[1] * r, .018 + h * f), (d[0] * r, d[1] * r, .018 + h * f), .014 if w > .01 else .010, w, body, 0)
        # 屋根: 反りのある四角錐 → 通気筒 → 笠 → 擬宝珠
        k.lathe((0, 0, h), Z, [(.020, b * q * .90), (.022, b * q + .035), (.034, b * q + .038), (.060, b * q * .80), (.105, b * q * .52), (.165, b * q * .34), (.180, .062)], cap, 4)
        k.cyl((0, 0, h + .16), (0, 0, h + .235), .052, body, 10)
        for i in range(5):
            t = TAU * i / 5
            k.box((.053 * math.cos(t), .053 * math.sin(t), h + .205), (.006, .014, .036), cap, 0, rot=rot(math.degrees(t)))
        k.lathe((0, 0, h), Z, [(.230, .055), (.234, .092), (.243, .092), (.275, .040), (.292, .016), (.305, .016), (.322, .028), (.342, .022), (.385, .004)], cap, 10)


def basket(k, p, r, h, mat=ROPE, fill=None):
    """縄編みの籠"""
    p = np.asarray(p, float)
    k.cyl(p + Z * .004, p + Z * .02, r * .78, mat, 10)
    m = max(3, int(h / 0.036))
    for i in range(m):
        t = i / (m - 1)
        k.torus(p + Z * (.018 + (h - .035) * t), Z, r * (.80 + .20 * t), .0205, mat, 10, 4)
    if fill:
        k.lathe(p + Z * (h * .72), Z, [(0, r * .9), (r * .16, r * .72), (r * .26, r * .35), (r * .28, .01)], fill, 9)


def fruit(k, p, r, mat):
    a = k.rng.uniform(0, 6)
    k.lathe(np.asarray(p, float), unit(k.rng.normal(0, .35, 3) + Z), [(-r * .5, r * .85), (r * .1, r), (r * .62, r * .74), (r * .80, r * .20)], mat, 6, ph=a, caps=(False, True))
    k.ends = k.ends[:-2]


def loaf(k, p, L=0.26, w=0.12, h=0.09, yaw=0.0, mat=CRUST):
    """切れ目を入れた丸太パン"""
    with k.at(p, yaw):
        rg = []
        for t in (0, .06, .2, .4, .6, .8, .94, 1):
            e = math.sqrt(max(1 - (2 * t - 1) ** 2, 0)) * .85 + .15 * (0 < t < 1) + .05
            a = np.arange(8) * TAU / 8 + .39
            rg.append(np.column_stack([np.full(8, (t - .5) * L), np.cos(a) * w / 2 * e, h * .42 + np.sin(a) * h * (.42 if True else 1) * e * np.where(np.sin(a) > 0, 1.25, .9)]))
        k.loft(rg, mat, grime=.15)
        for x in (-.22, 0, .22):
            k.beam((x * L - .02, -w * .22, h * .93), (x * L + .02, w * .22, h * .93), .010, .008, C_RA, 0)


def tin(k, p, s=(0.10, 0.16, 0.09), yaw=0.0, mat=OCHRE):
    """弾薬の平缶。蓋の縁と掛け金つき"""
    with k.at(p, yaw):
        x, y, z = s
        k.box((0, 0, z * .42), (x, y, z * .84), mat, .004)
        k.box((0, 0, z * .90), (x + .005, y + .005, z * .20), mat, .004)
        k.box((x / 2 + .003, 0, z * .80), (.006, .022, z * .30), BRASS, .001)


# ================================================================ 荷
@mesh
def Barrel():
    k = K("SM_Barrel", moss=low(0, .35, .3), floor="Wood", wall="Wood", flags=("NoWallRun",))
    barrel(k)
    return k.ccyl((0, 0, 0), (0, 0, .92), .325).perch((0, 0, .92))


@mesh
def Crate_A():
    k = K("SM_Crate_A", moss=low(0, .2, .25), floor="Wood", wall="Wood", flags=("NoWallRun",))
    crate(k, .90, .70, .70)
    for s in (-1, 1):                                            # 綱の取っ手
        k.rope([(s * .455, -.10, .50), (s * .478, -.105, .47), (s * .487, -.05, .415), (s * .489, .04, .41), (s * .478, .105, .47), (s * .455, .10, .50)], .010, 5)
    return k.cbox((0, 0, .365), (.93, .73, .73)).perch((0, 0, .73))


@mesh
def Crate_B():
    k = K("SM_Crate_B", moss=low(0, .2, .25), floor="Wood", wall="Wood", flags=("NoWallRun",))
    crate(k, 1.20, .78, .54, W_TE, OAK, 3, iron=True, battens=False)
    for y in (-.22, .22):                                        # 蝶番と掛け金 (正面 +X)
        k.box((-.606, y, .515), (.008, .05, .09), IRON, .001)
        k.cyl((-.612, y - .028, .545), (-.612, y + .028, .545), .008, IRON, 6)
    k.box((.606, 0, .500), (.008, .05, .10), IRON, .001)
    k.torus((.622, 0, .47), Y, .020, .005, IRON, 8, 4)
    emblem(k, (.6015, .0, .235), .20, W_IV, .0035)
    for s in (-1, 1):
        k.box((0, s * .397, .37), (.16, .012, .05), OAK, .003)
        k.rope([(-.055, s * .402, .37), (-.05, s * .425, .345), (0, s * .435, .325), (.05, s * .425, .345), (.055, s * .402, .37)], .010, 5)
    return k.cbox((0, 0, .283), (1.22, .80, .566)).perch((0, 0, .566))


@mesh
def CrateStack():
    k = K("SM_CrateStack", moss=low(0, .2, .25), floor="Wood", wall="Wood", flags=("NoWallRun",))
    with k.at((-.05, -.46, 0), 4):
        crate(k, .92, .80, .74, nb=4)
        k.cbox((0, 0, .385), (.95, .83, .77))
    with k.at((.02, .46, 0), -7):
        crate(k, .80, .72, .60, W_OX, OAK, 3, iron=True, battens=False)
        k.cbox((0, 0, .312), (.82, .74, .625))
    with k.at((-.08, -.34, .775), 13):
        crate(k, .72, .60, .50, nb=3)
        k.cbox((0, 0, .265), (.75, .63, .53))
        k.perch((0, 0, .53))
    with k.at((.05, .42, .628), 24, 0):
        crate(k, .46, .36, .28, nb=2, nails=False)
        k.cbox((0, 0, .15), (.49, .39, .31))
    with k.at((.62, -.60, 0), 20):
        sack(k, .52, .20, C_RA, .10)
    # 荷縄: 大箱と上の箱をひと回り
    k.rope([(-.05 + .12, -.88, .02), (.07, -.885, .45), (.075, -.875, .785), (.07, -.66, .82), (.10, -.645, 1.02), (.11, -.63, 1.318), (.05, -.34, 1.335), (-.02, -.045, 1.318), (-.03, -.03, 1.02), (-.02, -.028, .79)], .011, 5)
    return k


@mesh
def Sack():
    k = K("SM_Sack", floor="Wood", wall="Wood", flags=("NoWallRun", "NoHook"))
    with k.at((-.06, .06, 0), 20):
        sack(k, .68, .25, C_RA, .06)
    with k.at((.20, -.26, .02), 70, 0, 0):                        # もう 1 袋は寝かせて寄り掛ける
        with k.at((-.24, 0, .19), 0, 82):
            sack(k, .60, .20, C_RA, .0, flat=.85)
    k.lathe((.34, .22, 0), Z, [(0, .11), (.012, .10), (.022, .05), (.026, .008)], CRUST, 9)   # こぼれた穀物
    return k.ccyl((-.06, .06, 0), (-.04, .06, .60), .25, 8, .18).cbox((.10, -.26, .17), (.62, .42, .34))


@mesh
def Sandbags():
    k = K("SM_Sandbags", moss=low(0, .35, .5), floor="Stone", wall="Stone", flags=("NoWallRun", "NoHook"))
    for j, (n, off) in enumerate(((4, 0.0), (3, .02), (3, -.12), (2, .05))):
        for i in range(n):
            y = (i - (n - 1) / 2) * .52 + off + k.rng.uniform(-.02, .02)
            for x in ((-.16, .17) if j == 0 else (k.rng.uniform(-.04, .04),)):
                with k.at((x, y, j * .150 + k.rng.uniform(-.004, .004)), k.rng.uniform(-6, 6), k.rng.uniform(-3, 3), k.rng.uniform(-3, 3)):
                    pillow(k, .56, .34, .172, C_RA, .008)
    return k.cbox((0, 0, .08), (.68, 2.12, .17)).cbox((0, 0, .32), (.36, 1.6, .32)).cbox((0, .05, .54), (.34, 1.05, .15)).perch((0, 0, .6))


@mesh
def RopeCoil():
    k = K("SM_RopeCoil", floor="Wood", wall="Wood", flags=("NoWallRun", "NoHook"))
    ropecoil(k, .30, .017, 4, 3, 14)
    return k.ccyl((0, 0, 0), (0, 0, .10), .31)


@mesh
def Bollard():
    k = K("SM_Bollard", moss=low(0, .2, .5), floor="Metal", wall="Metal", flags=("NoWallRun",))
    k.box((0, 0, -.02), (.62, .62, .16), TRIM, .02)
    k.lathe((0, 0, .06), Z, [(0, .235), (.03, .235), (.045, .20), (.07, .165), (.14, .140), (.40, .130), (.46, .150), (.50, .205), (.545, .220), (.59, .200), (.62, .12), (.63, .02)], IRON, 18)
    for i in range(4):
        a = TAU * (i + .5) / 4
        k.nut((.205 * math.cos(a), .205 * math.sin(a), .09), Z, .016)
    P = [(.158 * math.cos(a), .158 * math.sin(a), .235 + .034 * a / TAU + .006 * math.sin(3 * a)) for a in np.linspace(0, TAU * 3.0, 42)]
    k.rope(P + [(.185, .10, .34), (.21, .22, .22), (.24, .30, .085), (.33, .40, .078), (.46, .36, .016), (.62, .42, .016)], .017, 6)
    return k.cbox((0, 0, .03), (.62, .62, .07)).ccyl((0, 0, .06), (0, 0, .69), .19).hook((0, 0, .60)).perch((0, 0, .69))


# ================================================================ 荷車
def wheel(k, c, r=0.50, side=1, spokes=10):
    """荷車の車輪 (軸 = Y)。スポークは外へ皿状に開く"""
    with k.at(c):
        ph = k.rng.uniform(0, 60)
        for i in range(5):
            k.arc((0, side * .02, 0), Y, X, r - .082, r - .012, .052, OAK, ph + i * 72 + .5, ph + (i + 1) * 72 - .5, 3, .006, moss=.1)
        k.arc((0, side * .02, 0), Y, X, r - .0125, r, .056, IRON, 0, 360, 24)
        k.lathe((0, -side * .13, 0), Y * side, [(0, .055), (.01, .062), (.05, .066), (.09, .088), (.17, .088), (.21, .066), (.25, .056), (.265, .045)], OAK, 12)
        for h in (.030, .215):
            k.lathe((0, side * (-.13 + h), 0), Y * side, [(-.016, .058), (-.016, .071), (.016, .069), (.016, .055)], IRON, 12, caps=(False, False))
            k.ends = k.ends[:-2]
        k.cyl((0, side * .13, 0), (0, side * .165, 0), .026, IRON, 8)
        k.beam((0, side * .150, -.05), (0, side * .150, .055), .008, .008, IRON, 0)          # 割りピン
        for i in range(spokes):
            a = TAU * i / spokes + math.radians(ph) + .2
            d = V3(math.cos(a), 0, math.sin(a))
            k.beam(d * .07 + Y * side * .0, d * (r - .075) + Y * side * .02, .040, .030, OAK, .0, up=Y, taper=.72)


@mesh
def Cart():
    k = K("SM_Cart", moss=low(0, .3, .25), floor="Wood", wall="Wood", flags=("NoWallRun",))
    r = k.rng
    for s in (-1, 1):
        wheel(k, (-.18, s * .66, .50), .50, s)
        # 長柄は荷台の下を通って前へ伸び、握りで細くなる
        rg = []
        for t, z, w, y in ((-.98, .598, .07, .40), (-.2, .600, .075, .40), (.70, .605, .075, .40), (1.15, .66, .062, .405), (1.55, .76, .048, .40), (1.62, .78, .038, .398), (1.86, .835, .036, .395)):
            rg.append(V3(t, s * y, z) + np.column_stack([np.zeros(8), rect(w * .85, w, w * .22)]))
        k.loft(rg, OAK, grime=.1)
        k.beam((.66, s * .40, .58), (.70, s * .42, 0.0), .055, .045, OAK, .006, taper=.8, moss=.2)                 # 止め脚
        k.box((.68, s * .405, .56), (.09, .10, .05), IRON, .003)
    k.beam((-.18, -.50, .50), (-.18, .50, .50), .085, .085, OAK, .012)                                             # 車軸の枕木
    k.cyl((-.18, -.60, .50), (-.18, .60, .50), .024, IRON, 8)
    k.beam((.67, -.41, .26), (.67, .41, .26), .04, .05, OAK, .005)
    k.beam((1.30, -.40, .695), (1.30, .40, .695), .045, .045, OAK, .008)
    for x in (-.90, -.45, .08, .55):
        k.beam((x, -.54, .655), (x, .54, .655), .07, .045, OAK, .005, jit=.003)
    for i in range(6):                                                                                              # 床板
        y = -.46 + .184 * i
        k.beam((-1.02 + r.uniform(-.02, .02), y, .690), (.68 + r.uniform(-.02, .02), y + r.uniform(-.004, .004), .690 + r.uniform(-.003, .003)), .176, .026, PLANK, .004, sag=.004)
    for s in (-1, 1):                                                                                               # 外へ開く側板
        for i, z in enumerate((.79, .955)):
            y = .555 + (z - .70) * .30
            k.beam((-1.0 + r.uniform(-.02, .02), s * y, z), (.66 + r.uniform(-.02, .02), s * (y + r.uniform(-.006, .006)), z + r.uniform(-.004, .004)), .022, .156, PLANK, .004, up=V3(0, s * .29, 1))
        for x in (-.92, -.18, .56):
            k.beam((x, s * .575, .62), (x, s * .685, 1.075), .05, .032, OAK, .005, up=V3(0, s, -.25))
            for z in (.76, .93):
                k.nut((x, s * (.594 + (z - .70) * .245), z), V3(0, s, -.25), .009)
    for i, z in enumerate((.785, .945)):
        k.beam((.665 + i * .02, -.56 - i * .045, z), (.665 + i * .02, .56 + i * .045, z + .004), .022, .150, PLANK, .004)
    k.beam((-1.03, -.56, .785), (-1.03, .56, .785), .022, .150, PLANK, .004)
    for y in (-.30, .30):
        k.beam((-1.052, y, .70), (-1.045, y, .88), .05, .02, IRON, .002, up=X)
    # 荷: 袋 3、木箱、綱の束、樽
    with k.at((-.70, .24, .70), 10):
        sack(k, .56, .215, C_RA, .10)
    with k.at((-.72, -.22, .70), 200):
        sack(k, .60, .22, C_RA, -.04)
    with k.at((-.22, -.27, .70), 8):
        crate(k, .46, .42, .34, nb=2, nails=False)
    with k.at((.36, .20, .703), 0):
        barrel(k, .58, .225, .19, 12)
    with k.at((.02, .33, .72), 100, 0):
        with k.at((-.22, 0, .15), 0, 80):
            sack(k, .5, .165, C_RA, 0, flat=.9)
    k.rope([(-.92, .70, 1.03), (-.80, .45, 1.15), (-.70, .1, 1.17), (-.74, -.25, 1.19), (-.92, -.70, 1.03), (-.93, -.735, .90)], .009, 5)   # 荷締め
    k.cbox((-.18, 0, .645), (1.75, 1.16, .116))
    for s in (-1, 1):
        k.cbox((-.18, s * .60, .88), (1.75, .09, .36))
    k.cbox((.68, 0, .86), (.06, 1.2, .34))
    k.ccyl((.36, .20, .70), (.36, .20, 1.28), .21, 8)
    k.cbox((-.22, -.27, .88), (.48, .44, .36))
    for s in (-1, 1):
        k.ccyl((-.18, s * .58, .50), (-.18, s * .80, .50), .49, 10)
        k.cbeam((.68, s * .40, .62), (1.86, s * .398, .82), .07, .08)
    k.cbox((-.70, 0, .95), (.50, 1.0, .50))
    return k.perch((.32, -.30, .703))


# ================================================================ 屋台
def canopy(k, fn, nx, ny, mats, t=0.006, valance=0.24, scal=5, **kw):
    """縞の天幕。fn(u, v) → 点 (u: 奥0→手前1, v: 右0→左1)。前縁に波形の垂れを付ける"""
    st = len(mats)
    G = [[fn(u, v) for v in np.linspace(0, 1, ny + 1)] for u in np.linspace(0, 1, nx + 1)]
    for q in ((.45, 1.0) if valance else ()):
        row = []
        for j, v in enumerate(np.linspace(0, 1, ny + 1)):
            e = fn(1.0, v)
            d = valance * q * (1 if q < 1 else (.80 + .20 * (1 if j % 2 else 0)))
            row.append(e + V3(.018 + .022 * q * math.sin(v * 19 + q), 0, -d))
        G.append(row)
    k.cloth(G, t, lambda r, c: mats[(c // 2) % st], **kw)


@mesh
def Stall_A():
    k = K("SM_Stall_A", ao=1.1, moss=low(0, .25, .3), floor="Wood", wall="Wood", flags=("NoWallRun",))
    r = k.rng
    F, B = (.92, 2.20), (-.90, 2.66)                              # 前柱・後柱の (x, 高さ)
    for s in (-1, 1):
        k.beam((F[0], s * 1.38, 0), (F[0] - .02, s * 1.36, F[1]), .085, .085, OAK, .010, bow=.008)
        k.beam((B[0], s * 1.38, 0), (B[0], s * 1.37, B[1]), .085, .085, OAK, .010, bow=-.008)
        k.beam((B[0] - .10, s * 1.37, B[1] + .055), (F[0] + .30, s * 1.37, F[1] - .035), .06, .08, OAK, .008)
        k.beam((B[0], s * 1.375, 1.90), (B[0] + .50, s * 1.37, B[1] - .10), .05, .06, OAK, .006)
        k.beam((F[0] - .02, s * 1.375, 1.70), (F[0] - .02, s * .98, F[1] - .07), .05, .06, OAK, .006)
        k.beam((B[0], s * 1.38, .30), (F[0], s * 1.38, .30), .045, .08, OAK, .006)
    k.beam((F[0] - .02, -1.48, F[1] - .035), (F[0] - .02, 1.48, F[1] - .03), .07, .09, OAK, .008, sag=.015)
    k.beam((B[0], -1.46, B[1] - .045), (B[0], 1.46, B[1] - .045), .07, .09, OAK, .008)
    k.beam((B[0] - .10, 0, B[1] + .055), (F[0] + .30, 0, F[1] - .035), .05, .07, OAK, .006, sag=.012)

    def roof(u, v):
        x = B[0] - .16 + (F[0] + .40 - B[0] + .16) * u
        w = 1.62 + .03 * u
        y = -w + 2 * w * v
        bay = abs(math.sin(math.pi * 2 * v))                      # 垂木の間でたるむ
        return V3(x, y, B[1] + .135 - (B[1] - F[1] + .195) * u * 1.03 - (.05 * math.sin(math.pi * u) + .012) * bay + .010 * math.sin(11 * v + 5 * u))
    canopy(k, roof, 6, 24, (C_MA, C_RA), scal=5)
    # 台: 天板 4 枚、前と脇の腰板、下の棚
    for i in range(4):
        x = .06 + .215 * i
        k.beam((x, -1.33 + r.uniform(-.02, .02), .885 + .004 * i), (x + r.uniform(-.005, .005), 1.33 + r.uniform(-.02, .02), .885 + .004 * i), .205, .034, OAK, .005, sag=.008)
    for i in range(4):
        z = .215 + .178 * i
        k.beam((.885, -1.335 + r.uniform(0, .02), z), (.885, 1.335 - r.uniform(0, .02), z + r.uniform(-.004, .004)), .024, .171, W_BO, .004)
    for y in (-.70, 0, .70):
        k.beam((.860, y, .08), (.860, y, .86), .06, .03, OAK, .004, up=X)
    for i in range(3):
        k.beam((-.02 + .24 * i, -1.33, .335), (-.02 + .24 * i, 1.33, .335), .225, .026, OAK, .004, sag=.012)
    # 品物: 傾けた果物箱 3 つ
    for y, m in ((-1.03, C_MA), (-.50, CRUST), (.03, C_MA)):
        with k.at((.60, y, .905), 0, 17):
            for s in (-1, 1):
                k.beam((-.20, s * .235, .075), (.24, s * .235, .075), .014, .13, OAK, .002)
                k.beam((s * .22 + .02, -.235, .070), (s * .22 + .02, .235, .070), .014, .12, OAK, .002)
            k.box((.02, 0, .05), (.42, .46, .10), OAK, 0, grime=.8, tint=.1)
            for a in range(4):
                for b in range(4):
                    fruit(k, (-.135 + .105 * a + r.uniform(-.012, .012), -.17 + .113 * b + r.uniform(-.012, .012), .135 + r.uniform(-.012, .016)), r.uniform(.047, .056), m)
            fruit(k, (.02, .04, .205), .05, m)
            fruit(k, (-.06, -.06, .20), .05, m)
        k.box((.37, y, .955), (.06, .42, .075), OAK, .004)
    # パン籠・丸いチーズ・真鍮の秤
    basket(k, (.56, .62, .905), .20, .14)
    for i, (x, y, z, w) in enumerate(((.50, .56, .97, 20), (.62, .60, .975, -15), (.55, .71, .97, 75), (.57, .62, 1.045, 40))):
        loaf(k, (x, y, z), .27, .115, .095, w)
    for i, (x, y, z, q) in enumerate(((.16, 1.08, .905, .155), (.15, 1.07, .995, .145), (.22, .74, .905, .12))):
        k.cyl((x, y, z), (x, y, z + .088), q, C_RA if i != 1 else CRUST, 14, ch=.012)
    with k.at((.52, 1.10, .905), 8):
        k.lathe((0, 0, 0), Z, [(0, .085), (.012, .085), (.022, .03), (.06, .016), (.30, .012), (.32, .022), (.345, .01)], BRASS, 10)
        k.beam((0, -.19, .322), (0, .19, .300), .010, .016, BRASS, .003)
        for s, d in ((-1, .322), (1, .300)):
            for a in range(3):
                q = TAU * a / 3
                k.beam((0, s * .185, d), (.075 * math.cos(q), s * .185 + .075 * math.sin(q), d - .20), .003, .003, BRASS, 0)
            k.lathe((0, s * .185, d - .215), Z, [(0, .03), (.006, .075), (.016, .086), (.017, .08), (.008, .03)], BRASS, 12)
    k.cyl((.36, 1.06, .905), (.36, 1.06, .945), .025, BRASS, 8)
    k.cyl((.36, 1.13, .905), (.36, 1.13, .930), .018, BRASS, 8)
    # 奥: 吊るした籠と縄、棚の下の樽と袋
    for y, d in ((-.80, .30), (.42, .38)):
        k.rope([(B[0] + .01, y, B[1] - .08), (B[0] + .02, y + .005, B[1] - .08 - d)], .006, 4)
        with k.at((B[0] + .02, y, B[1] - .08 - d - .17)):
            basket(k, (0, 0, 0), .13, .12)
            k.rope(spiral((0, 0, .10), .125, .125, 0, 180, Y, Z, 7), .007, 4)
    with k.at((-.45, -1.0, 0), 30):
        sack(k, .62, .23, C_RA, .05)
    with k.at((-.52, 1.0, 0), 200):
        sack(k, .56, .22, C_RA, -.05)
    basket(k, (.28, -.55, .35), .19, .18, fill=CRUST)
    k.cbox((.42, 0, .455), (.98, 2.74, .91))
    for x, h in (F, B):
        for s in (-1, 1):
            k.cbox((x, s * 1.375, h / 2), (.09, .09, h))
    k.chull([roof(u, v) + V3(0, 0, d) for u in (0, 1) for v in (0, 1) for d in (-.06, .01)])
    k.cbox((-.52, 1.0, .24), (.42, .42, .48)).cbox((-.45, -1.0, .27), (.44, .44, .54))
    return k.hook((F[0], 1.37, F[1]), (F[0], -1.37, F[1])).perch((-.1, 0, 2.52))


@mesh
def Stall_B():
    k = K("SM_Stall_B", ao=1.1, moss=low(0, .25, .3), floor="Wood", wall="Wood", flags=("NoWallRun",))
    r = k.rng
    H, W = 2.62, 1.36
    for s in (-1, 1):                                             # 合掌の支柱を端で組み、棟木を渡す
        for e in (-1, 1):
            k.beam((e * .98, s * W, 0), (-e * .07, s * (W - .01 * e), H + .13), .058, .058, OAK, .010, bow=.012 * e)
        k.rope(spiral((0, s * W, H + .015), .058, .058, 0, 720, X, Z, 17), .009, 4)
        k.beam((-.80, s * (W - .035), .62), (.80, s * (W - .035), .62), .035, .06, OAK, .005)
    k.cyl((0, -1.66, H + .055), (0, 1.66, H + .050), .036, OAK, 10)

    def roof(u, v):
        t = 2 * u - 1
        y = -1.55 + 3.10 * v
        x = t * 1.06
        sag = .07 * math.sin(math.pi * abs(t)) * (1 - .55 * abs(2 * v - 1) ** 3) + .012 * math.sin(9 * v + 6 * t)
        return V3(x, y, H + .105 - .95 * abs(t) ** .94 - sag)
    st = (C_IN, C_RA)
    G = [[roof(u, v) for v in np.linspace(0, 1, 21)] for u in np.linspace(0, 1, 11)]
    lip = lambda e, s: [[roof(e, v) + V3(s * (.012 + .012 * math.sin(v * 23)) * q, 0, -.20 * q * (1 if q < 1 or j % 2 else .82)) for j, v in enumerate(np.linspace(0, 1, 21))] for q in (.5, 1.0)]
    k.cloth(lip(0, -1)[::-1] + G + lip(1, 1), .006, lambda a, c: st[(c // 2) % 2])
    for s in (-1, 1):                                             # 張り綱と杭
        for e in (-1, 1):
            a, b = V3(e * 1.05, s * 1.54, H - .87), V3(e * 1.42, s * 1.98, .06)
            k.rope([a, (a + b) / 2 - Z * .03, b], .007, 4)
            k.beam(b + V3(-e * .015, -s * .02, .07), b + V3(e * .02, s * .03, -.10), .03, .03, OAK, .005)
    # 奥の垂れ幕 (下 2/3 を隠す)
    k.cloth([[V3(-.93 + .22 * q + .022 * math.sin(v * 31 + q * 2), -1.30 + 2.60 * v, .10 + 1.62 * q) for v in np.linspace(0, 1, 19)] for q in (0, .5, 1)], .006, C_RA, g=.2)
    k.cyl((-.715, -1.40, 1.735), (-.715, 1.40, 1.735), .018, OAK, 6)
    # 台: 馬 2 脚に板 3 枚、垂れ布
    for y in (-.85, .85):
        for e in (-1, 1):
            for q in (-.18, .18):
                k.beam((.34 + e * .27, y + q * 1.25, 0), (.34 + e * .10, y + q, .80), .045, .045, OAK, .005)
        k.beam((-.02, y, .795), (.70, y, .795), .07, .07, OAK, .006)
    for i in range(3):
        k.beam((.10 + .25 * i, -1.22 + r.uniform(-.03, .03), .848), (.10 + .25 * i, 1.22 + r.uniform(-.03, .03), .848 + r.uniform(-.003, .003)), .24, .032, OAK, .004, sag=.010)
    k.cloth([[V3(*p) + V3(.012 * math.sin(v * 27 + 1) * (i > 2) * (i - 2) * .6, 0, 0) for v, p in ((v, (x, -.62 + 1.24 * v, z)) for v in np.linspace(0, 1, 15))]
             for i, (x, z) in enumerate(((.02, .8705), (.42, .8665), (.742, .869), (.757, .845), (.764, .62), (.768, .40)))], .005, C_MA)
    # 反物: 巻いた布を積む。端は渦が見えるよう 2 段の輪に
    def bolt(p, L, q, yaw, m):
        with k.at(p, yaw):
            k.lathe((0, -L / 2, 0), Y, [(-.004, q * .35), (-.004, q * .8), (.004, q * .98), (.012, q), (L - .012, q * .98), (L - .004, q * .96), (L + .004, q * .78), (L + .004, q * .3)], m, 12)
            k.cyl((0, -L / 2 - .02, 0), (0, L / 2 + .02, 0), q * .22, OAK, 6)
            strap(k, [(q * .7, 0, q * .72), (q * 1.0, 0, q * .25), (q * 1.02, 0, -q * .3)], L * .92, .004, m, Y)
    for i, (y, m) in enumerate(((-1.04, C_IN), (-.86, C_RA), (-.95, C_MA))):
        bolt((.36, y, .864 + .084 + (.142 if i == 2 else 0)), .74, .086, 90 + r.uniform(-5, 5), m)
    for i in range(3):                                            # 畳んだ布
        for j in range((3, 5, 2)[i]):
            with k.at((.42, -.32 + .30 * i, .878 + .036 * j), r.uniform(-5, 5)):
                k.cloth([[V3(x, y, .012 * math.sin(3 * x + j)) for y in np.linspace(-.12, .12, 4)] for x in np.linspace(-.17, .17, 3)], .032, (C_RA, C_IN, C_MA)[(i + j) % 3])
    # 革の鞄と帯
    with k.at((.38, .95, .867), 12):
        k.box((0, 0, .13), (.15, .32, .25), LEATHER, .03)
        k.box((.012, 0, .185), (.155, .33, .15), LEATHER, .012)
        k.box((.093, 0, .10), (.006, .035, .06), IRON, .001)
        strap(k, spiral((0, 0, .235), .13, .13, 5, 175, Y, Z, 9), .035, .006, LEATHER, X)
    for i, y in enumerate((-.55, -.42, -.31)):
        k.rope([(.0, y, H + .02), (.0, y, H - .10)], .005, 4)
        strap(k, spiral((0, y, H - .36), .055, .055, 90, 450, X, Z, 11) if i == 1 else [(0, y, H - .08), (.01, y, H - .40), (.0, y, H - .80 - .05 * i)], .04, .006, LEATHER, Y)
    # 立て掛けた太巻き
    for i, (x, y, m) in enumerate(((-.42, -1.05, C_MA), (-.46, -.86, C_IN), (-.44, 1.02, C_RA))):
        a, b = V3(x + .16, y, 0), V3(x - .13, y + .02 * i, 1.32 + .1 * i)
        k.lathe(a, b - a, [(0, .055), (0, .080), (.006, .088), (1.30, .086), (1.306, .078), (1.306, .04)], m, 12)
    k.cbox((.38, 0, .44), (.80, 2.5, .88))
    k.cbox((-.80, 0, .9), (.10, 2.6, 1.75))
    for s in (-1, 1):
        k.chull([roof(u, v) + V3(0, 0, d) for u in (.5, .5 + s * .5) for v in (0, 1) for d in (-.05, .02)])
        k.cbeam((.98, s * W, 0), (0, s * W, H), .07, .07).cbeam((-.98, s * W, 0), (0, s * W, H), .07, .07)
    return k.hook((0, 1.6, H), (0, -1.6, H)).perch((0, 0, H + .08))


# ================================================================ 灯り
@mesh
def LampPost():
    """高さ 4.2。鋳鉄の台座・縦溝の柱・はしご掛けの腕木・四角い灯室"""
    k = K("SM_LampPost", ao=.5, moss=low(0, .3, .35), floor="Metal", wall="Metal", flags=("NoWallRun",))
    k.box((0, 0, .02), (.52, .52, .20), TRIM, .018)
    k.lathe((0, 0, .11), Z, [(0, .205), (.035, .205), (.050, .185), (.075, .182), (.085, .168), (.40, .148), (.41, .162), (.44, .168), (.465, .160), (.475, .130), (.53, .098), (.60, .084)], IRON, 8)
    for i in range(4):
        a = TAU * i / 4 + TAU / 8
        k.nut((.215 * math.cos(a), .215 * math.sin(a), .12), Z, .013)
    with k.at((.1545, 0, .33), 0, -3.6):                          # 点検口のふた
        k.box((0, 0, 0), (.012, .085, .21), IRON, .004)
        for z in (-.085, .085):
            k.nail((.006, 0, z), X, .007)
    n = 20                                                       # 縦溝: 山と谷を交互に置く
    def flute(z, r, d):
        a = np.arange(n) * TAU / n
        q = np.where(np.arange(n) % 2, 1.0, 1.0 - d)
        return np.column_stack([np.cos(a) * r * q, np.sin(a) * r * q, np.full(n, z)])
    k.loft([flute(.70, .072, 0), flute(.74, .072, .13), (flute(1.60, .063, .13)), flute(2.50, .054, .13), flute(2.54, .054, 0)], IRON, grime=.1)
    for z, r in ((.735, .072), (1.62, .064), (2.53, .056)):
        k.lathe((0, 0, z), Z, [(-.035, r), (-.028, r + .012), (-.012, r + .010), (0, r + .024), (.012, r + .010), (.028, r + .012), (.035, r)], IRON, 14, caps=(False, False))
        k.ends = k.ends[:-2]
    k.lathe((0, 0, 2.50), Z, [(0, .046), (.52, .040), (.545, .056), (.565, .056), (.585, .040), (.80, .036), (.82, .062), (.855, .070), (.875, .050)], IRON, 12)
    k.cyl((0, -.40, 2.90), (0, .40, 2.90), .015, IRON, 8)          # はしご掛け
    for s in (-1, 1):
        k.ball((0, s * .41, 2.90), .026, IRON, 8, 4)
        k.pipe(spiral((0, s * .115, 2.795), .085, .022, 90, 90 + s * 420, Y, Z, 15), .008, IRON, 5)
    for i in range(4):                                           # 灯室を受ける 4 本の腕
        a = TAU * (i + .5) / 4
        d = V3(math.cos(a), math.sin(a), 0)
        strap(k, [d * .040 + Z * 3.12, d * .105 + Z * 3.17, d * .150 + Z * 3.27, d * .150 + Z * 3.395], .020, .009, IRON, np.cross(Z, d))
    with k.at((0, 0, 3.372), .8):
        lantern_head(k, (0, 0, 0), 1.075)
    k.cbox((0, 0, .35), (.42, .42, .70)).ccyl((0, 0, .6), (0, 0, 3.35), .075, 8).cbox((0, 0, 3.74), (.38, .38, .76))
    k.meta["light"] = ue_loc((0, 0, 3.60))
    return k.hook((0, .40, 2.90), (0, -.40, 2.90), (0, 0, 3.30))


@mesh
def LampWall():
    """原点 = 壁面、取付板の中心"""
    k = K("SM_LampWall", ao=.5, ground=False, grime=None, floor="Metal", wall="Metal", flags=("NoWallRun",))
    k.prism([(-.055, -.20), (.055, -.20), (.055, .12), (.0, .18), (-.055, .12)], .014, IRON, (.007, 0, 0), Y, Z, .003)
    for z in (-.165, .09):
        k.nut((.013, 0, z), X, .012)
    k.beam((.01, 0, .06), (.70, 0, .06), .022, .030, IRON, .004)
    k.pipe([(.012, 0, -.15), (.10, 0, -.145), (.24, 0, -.10), (.36, 0, -.02), (.42, 0, .05)], .011, IRON, 6)
    k.pipe(spiral((.135, 0, -.035), .085, .018, -60, 380, X, Z, 16), .0085, IRON, 5)
    k.pipe(spiral((.715, 0, .100), .040, .012, -90, 300, X, Z, 12), .0085, IRON, 5)
    k.torus((.60, 0, .020), Y, .026, .006, IRON, 10, 5)
    k.torus((.60, 0, -.022), X, .024, .006, IRON, 10, 5)
    lantern_head(k, (.60, 0, -.72), .86)
    k.meta["light"] = ue_loc((.60, 0, -.53))
    return k.cbox((.36, 0, .02), (.72, .05, .12)).cbox((.60, 0, -.38), (.32, .32, .72)).hook((.55, 0, .08))


# ================================================================ 広場
@mesh
def Bench():
    k = K("SM_Bench", ao=.5, moss=low(0, .4, .3), floor="Wood", wall="Wood", flags=("NoWallRun",))
    for y in (-.74, .74):
        # 鋳鉄の脚: 前脚 - 座 - 背 を一筆で
        strap(k, [(.26, y, 0), (.215, y, .20), (.235, y, .40), (.20, y, .425), (-.17, y, .405), (-.225, y, .44), (-.275, y, .66), (-.325, y, .86)], .045, .016, IRON, Y)
        strap(k, [(-.30, y, 0), (-.225, y, .20), (-.18, y, .40)], .045, .016, IRON, Y)
        k.pipe(spiral((.02, y, .27), .125, .03, 100, 560, X, Z, 18), .009, IRON, 5)
        strap(k, [(.225, y, .41), (.24, y, .60), (.20, y, .645), (-.10, y, .64), (-.262, y, .62)], .04, .013, IRON, Y)
        for x in (.265, -.30):
            k.box((x, y, .008), (.09, .075, .016), IRON, .003)
    for i, x in enumerate((.195, .105, .015, -.075, -.160)):
        k.beam((x, -.93 + k.rng.uniform(-.004, .004), .432 - .002 * i), (x, .93, .432 - .002 * i), .080, .030, OAK, .006, sag=.004 + .002 * (i % 3), up=V3(.0 if i else .12, 0, 1))
        for y in (-.74, .74):
            k.nail((x, y, .447 - .002 * i), Z, .008)
    for i, (x, z) in enumerate(((-.236, .545), (-.262, .665), (-.288, .785))):
        k.beam((x, -.93, z), (x, .93 + k.rng.uniform(-.004, .004), z), .092, .026, OAK, .006, up=V3(1, 0, .22), sag=.003)
    return k.cbox((.0, 0, .225), (.50, 1.86, .45)).cbox((-.27, 0, .64), (.10, 1.86, .42)).perch((0, 0, .45))


@mesh
def Well():
    k = K("SM_Well", ao=.8, moss=low(0, .8, .75), floor="Stone", wall="Stone", flags=("NoWallRun",))
    r = k.rng
    for i in range(8):
        k.arc((0, 0, .02), Z, X, .60, 1.12, .12, TRIM, i * 45 + .6, i * 45 + 44.4, 2, .012)
    for j in range(3):                                           # 石積み 3 段 + 笠石
        n, off = 11, r.uniform(0, 30)
        for i in range(n):
            w = 360 / n
            k.arc((0, 0, .08 + .205 * j + .1), Z, X, .60, .855 + r.uniform(-.012, .012), .198, TRIM, off + i * w + .5, off + (i + 1) * w - .5, 2, .014)
    for i in range(9):
        k.arc((0, 0, .765 + r.uniform(-.003, .003)), Z, X, .555, .915, .10, TRIM, i * 40 + 12.4, i * 40 + 51.6, 2, .016)
    k.cyl((0, 0, -.05), (0, 0, .33), .598, WATER, 20, moss=0)
    for s in (-1, 1):
        k.beam((0, s * .74, .80), (0, s * .72, 2.12), .115, .115, OAK, .014)
        k.beam((0, s * .73, 1.62), (.0, s * .73, 1.62 + .001), .001, .001, OAK, 0) if False else None
        for e in (-1, 1):
            k.beam((e * .02, s * .725, 1.72), (e * .46, s * .725, 1.985), .05, .055, OAK, .006)
            k.beam((0, s * .725, 2.36), (e * .72, s * .725, 1.825), .06, .07, OAK, .008)
        k.box((0, s * .74, .845), (.17, .16, .06), IRON, .004)
    k.beam((0, -.88, 2.385), (0, .88, 2.385), .075, .075, OAK, .010)
    for e in (-1, 1):                                            # 板葺き 5 段の羽重ね
        for i in range(5):
            t = i / 5
            a = V3(e * (.02 + .76 * t), 0, 2.445 - .565 * t)
            d = unit(V3(e * .76, 0, -.565))
            nn = V3(e * .565, 0, .76) / math.hypot(.565, .76)
            y = [-.94, r.uniform(-.35, .1), r.uniform(.3, .5), .94]
            for q in range(3):
                c0 = a + d * .10 + nn * (.022 + r.uniform(0, .005))
                k.beam(c0 + Y * (y[q] + .003), c0 + Y * (y[q + 1] - .003), .215 + r.uniform(-.008, .012), .020, OAK, .003, up=nn - d * .085, moss=.35 * (e < 0) + .15)
    k.beam((0, -.96, 2.462), (0, .96, 2.462), .12, .028, OAK, .006, moss=.3)
    # 巻き胴・把手・綱・桶
    k.cyl((0, -.66, 1.42), (0, .66, 1.42), .085, OAK, 12)
    k.cyl((0, -.86, 1.42), (0, .98, 1.42), .020, IRON, 8)
    k.beam((0, .96, 1.42), (.05, .965, 1.10), .035, .018, IRON, .003, up=Y)
    k.cyl((.05, .955, 1.105), (.05, 1.14, 1.105), .017, OAK, 8, ch=.004)
    P = [(.099 * math.cos(a), -.13 + .034 * a / TAU, 1.42 + .099 * math.sin(a)) for a in np.linspace(math.pi, math.pi + TAU * 5, 41)]
    k.rope(P + [(-.098, .04, 1.34), (-.085, .05, 1.17)], .015, 5)
    with k.at((-.08, .05, .83), 25, 4):
        staves(k, .26, .150, .118, 10, OAK, .016, 1, bulge=1)
        k.cyl((0, 0, .015), (0, 0, .035), .105, OAK, 10)
        for z, q in ((.05, .1185), (.205, .1185)):
            hoop(k, z, .022, q, q + .001, n=14)
        k.pipe(spiral((0, 0, .20), .123, .123, 0, 180, X, Z, 9), .007, IRON, 5)
    k.ccyl((0, 0, 0), (0, 0, .81), .88, 10)
    for s in (-1, 1):
        k.cbox((0, s * .73, 1.5), (.12, .12, 1.4))
    k.chull([(x, y, z) for x, z in ((-.80, 1.84), (.80, 1.84), (0, 2.47), (0, 2.38)) for y in (-.95, .95)])
    return k.hook((0, .88, 2.4), (0, -.88, 2.4)).perch((0, 0, 2.48))


# ================================================================ 小舟
@mesh
def Boat():
    """全長 5.5 の鎧張りの伝馬舟。船首 = +X。z=0 は竜骨の底、喫水 0.20 (床板 0.25 は水面より上)"""
    k = K("SM_Boat", ao=.5, moss=low(0, .22, .75), grime=low(.0, .35, .5), floor="Wood", wall="Wood", flags=("NoWallRun",))
    r = k.rng
    XS = np.array([-2.62, -2.2, -1.6, -.9, -.2, .5, 1.1, 1.65, 2.1, 2.42, 2.64])
    U = (XS + 2.62) / 5.26
    beam_ = np.interp(U, [0, .12, .3, .48, .65, .8, .9, .96, 1], [.50, .62, .745, .785, .73, .56, .35, .19, .032])
    sheer = .60 + .34 * np.clip(U - .42, 0, 1) ** 2 * 2.2 + .16 * np.clip(.42 - U, 0, 1) ** 2 * 3
    keel = .055 + np.interp(U, [0, .15, .8, .9, .96, 1], [.09, .02, 0, .05, .16, .34])

    def S(i, v):
        """断面 i の外板上の点 (y >= 0)。船首ほど V 形"""
        f = float(np.interp(U[i], [0, .6, .9, 1], [.62, .60, .95, 1.1]))
        g = float(np.interp(U[i], [0, .6, .9, 1], [2.1, 2.3, 1.35, 1.05]))
        return V3(XS[i], .022 + (beam_[i] - .022) * math.sin(math.pi / 2 * v) ** f, keel[i] + (sheer[i] - keel[i]) * v ** g)

    def Nr(i, v):
        d = S(i, min(v + .02, 1)) - S(i, max(v - .02, 0))
        return unit(V3(0, d[2], -d[1]))
    E = [0.015, .20, .37, .53, .68, .84, 1.0]
    t = .015
    for s in (-1, 1):
        m = V3(1, s, 1)
        for a in range(6):
            rg = []
            for i in range(len(XS)):
                lo, hi = S(i, E[a]), S(i, min(E[a + 1] + .035, 1))
                n0, n1 = Nr(i, E[a]), Nr(i, E[a + 1])
                md, nm = S(i, (E[a] + E[a + 1]) / 2), Nr(i, (E[a] + E[a + 1]) / 2)
                q = t if a else 0
                rg.append([(lo + n0 * q) * m, (md + nm * q * .5) * m, hi * m, (hi + n1 * t) * m, (md + nm * (q * .5 + t)) * m, (lo + n0 * (q + t)) * m])
            k.loft(rg, W_TE if a == 5 else OAK, tint=r.uniform(.35, .9), moss=.15 if a < 2 else 0)
        # 舷縁 (外側の擦り材と天端)
        k.loft([(S(i, .985) + V3(0, .022, 0)) * m + np.array([(0, b * s, c) for b, c in ((-.045, -.012), (.022, -.018), (.026, .012), (.012, .022), (-.045, .022))]) for i in range(len(XS))], OAK, tint=.85)
        for i in (2, 4, 6):                                      # 櫂受け
            if i != 6:
                p = S(i, 1) * m + Z * .022
                k.box(p, (.16, .05, .035), OAK, .005)
                for e in (-.045, .045):
                    k.cyl(p + X * e, p + X * e + Z * .13, .011, IRON, 6)
    for i, x in enumerate(np.linspace(-2.3, 2.15, 10)):          # 肋骨は蒸し曲げで両舷ひと続き
        j = int(np.clip(np.searchsorted(XS, x) - 1, 0, len(XS) - 2))
        w = (x - XS[j]) / (XS[j + 1] - XS[j])
        P = []
        for v in (-1, -.82, -.6, -.38, -.15, .15, .38, .6, .82, 1):
            q = S(j, abs(v)) * (1 - w) + S(j + 1, abs(v)) * w
            nn = Nr(j, abs(v))
            P.append((q - nn * .010) * V3(1, 1 if v > 0 else -1, 1))
        strap(k, P, .032, .020, OAK, X)
    k.beam((-2.55, 0, .045), (1.75, 0, .035), .055, .09, OAK, .010, n=3)
    strap(k, [(1.70, 0, .035), (2.08, 0, .075), (2.40, 0, .19), (2.62, 0, .39), (2.72, 0, .70), (2.735, 0, sheer[-1] + .10)], .060, .085, OAK, Y)
    k.torus((2.79, 0, .62), V3(0, 1, 0), .045, .009, IRON, 12, 5)
    tr = [S(0, v) for v in np.linspace(0.02, 1, 9)]                # 船尾の鏡板
    out = [(q[1] - .004, q[2]) for q in tr] + [(-q[1] + .004, q[2]) for q in tr[::-1]]
    out[8:10] = [out[8], (0.0, sheer[0] + .05), out[9]]
    k.prism(out, .032, W_TE, (-2.622, 0, 0), Y, Z, .005)
    k.wide = True
    fl = []                                                       # 床板 (水面より上で内側いっぱい)
    for i in range(len(XS) - 1):
        vs = np.linspace(0, 1, 60)
        y = max([S(i, v)[1] for v in vs if S(i, v)[2] <= .255] or [.02])
        fl.append((XS[i], y - .006))
    k.wide = False
    for a in range(5):
        lo, hi = -1 + .4 * a, -1 + .4 * (a + 1)
        rg = [[(x, y * lo + .003, .236), (x, y * hi - .003, .236), (x, y * hi - .003, .254), (x, y * lo + .003, .254)] for x, y in fl]
        k.loft(rg, PLANK, grime=.35, moss=.12)
    for i, wd in ((1, .30), (3, .235), (5, .235), (7, .22)):     # 腰掛け板
        y = float(S(i, .72)[1]) - .012
        z = float(S(i, .72)[2])
        k.beam((XS[i], -y, z), (XS[i], y, z), wd, .032, OAK, .006, up=Z, sag=.004)
        for s in (-1, 1):
            k.prism([(0, 0), (.0, -.13), (.055, 0)], .10, OAK, (XS[i], s * (y - .055), z - .016), Y * s, Z)
    # 櫂 2 本、舫い綱、垢汲みの桶
    for y, a, z in ((.17, 1.5, .52), (.32, -2.5, .535)):
        with k.at((-.35, y, z), a, .6):
            k.cyl((-1.25, 0, 0), (.80, 0, 0), .021, OAK, 8)
            k.cyl((-1.42, 0, 0), (-1.24, 0, 0), .016, OAK, 8)
            k.loft([np.column_stack([np.full(8, x), rect(w, h, h * .4)]) for x, w, h in ((.76, .040, .040), (.95, .09, .026), (1.35, .145, .018), (1.52, .140, .014))], OAK)
            k.cyl((-.32, 0, 0), (-.10, 0, 0), .025, ROPE, 8)
    with k.at((1.98, .0, .262), 40):
        ropecoil(k, .17, .012, 3, 2, 12, tail=False)
    k.rope([(2.79, 0, .575), (2.70, .10, .80), (2.55, .13, sheer[-1] + .02), (2.38, .05, .62), (2.12, .10, .33)], .012, 5)
    with k.at((-1.95, -.20, .256), 0):
        staves(k, .20, .115, .09, 9, OAK, .014, 1)
        k.cyl((0, 0, .01), (0, 0, .025), .08, OAK, 9)
        hoop(k, .05, .018, .092, .093, n=12)
        hoop(k, .155, .018, .092, .093, n=12)
        k.pipe(spiral((0, 0, .16), .095, .095, 0, 180, X, Z, 7), .006, IRON, 4)
    k.chull([(x, s * y, z) for x, y, z in ((-2.6, .3, .05), (1.6, .25, .02), (-2.62, .52, .30), (1.7, .40, .30), (.0, .72, .28), (-1.6, .70, .28)) for s in (-1, 1)] + [(2.5, 0, .28)])
    for s in (-1, 1):                                            # 舷側
        for a, b in ((0, 3), (3, 6), (6, 10)):
            k.chull([(S(i, v) - Y * e) * V3(1, s, 1) for i in (a, b) for v in (.60, 1.0) for e in (0, .07)])
    k.cbox((-2.62, 0, .45), (.05, .9, .5))
    return k.hook((2.79, 0, .62)).perch((0, 0, .26), (-1.2, 0, .26))


# ================================================================ 壁付き
@mesh
def FlowerBox():
    """原点 = 壁面、箱の上縁の高さ (窓台のすぐ下)"""
    k = K("SM_FlowerBox", ao=.35, ground=False, grime=low(-.25, -.05, .5), moss=low(-.24, -.10, .4), floor="Wood", wall="Wood", flags=("NoWallRun", "NoHook"))
    r = k.rng
    k.beam((.235, -.56, -.105), (.235, .56, -.105), .020, .20, W_BO, .004)
    k.beam((.030, -.55, -.105), (.030, .55, -.105), .018, .19, OAK, .003)
    for s in (-1, 1):
        k.beam((.022, s * .55, -.107), (.226, s * .55, -.107), .020, .185, W_BO, .004)
        # 腕金
        strap(k, [(.006, s * .38, .02), (.006, s * .38, -.36)], .030, .008, IRON, Y)
        strap(k, [(.006, s * .38, -.215), (.13, s * .38, -.222), (.256, s * .38, -.215), (.262, s * .38, -.06)], .030, .007, IRON, Y)
        k.pipe([(.012, s * .38, -.345), (.06, s * .38, -.335), (.14, s * .38, -.29), (.20, s * .38, -.222)], .007, IRON, 5)
    k.beam((.13, -.55, -.205), (.13, .55, -.205), .20, .016, OAK, .002)
    k.box((.13, 0, -.045), (.19, 1.08, .03), OAK, 0, grime=1, tint=0)     # 土
    for i in range(17):
        y = -.50 + 1.0 * (i + .5) / 17 + r.uniform(-.03, .03)
        x = .13 + r.uniform(-.05, .08)
        n = unit(V3(.8, (y / .55) * .5 + r.uniform(-.3, .3), .55 + r.uniform(-.2, .4)))
        k.leafcard((x, y, .04 + r.uniform(-.03, .06)), n, Z, r.uniform(.24, .32), int(r.integers(8)), unit(V3(.5, 0, 1)), .9, .08)
    for i in range(6):
        k.leafcard((.262 + .012 * (i % 3), -.46 + .185 * i, -.13), V3(1, r.uniform(-.3, .3), .15), Z, r.uniform(.24, .34), 8 + int(r.integers(4)), V3(1, 0, .4), .9)
    for i in range(26):                                          # 花: 小さな花房 (布の赤と生成り)
        y, z = -.50 + 1.0 * r.random(), r.uniform(.04, .19)
        x = .16 + r.uniform(-.06, .12) - z * .15
        q = r.uniform(.016, .026)
        d = unit(V3(.6 + r.uniform(-.4, .4), r.uniform(-.6, .6), .8))
        k.lathe((x, y, z), d, [(-q * .3, q * .55), (q * .15, q), (q * .75, q * .55)], C_MA, 6, ph=r.uniform(0, 3), caps=(False, True))
        k.ends = k.ends[:-2]
    return k.cbox((.13, 0, -.11), (.25, 1.14, .22))


@mesh
def Railing_2m():
    """長さ 2 m (Y)。親柱は y=-1 側だけなので、そのまま 2 m 間隔で継げる。端は SM_Railing_Post で閉じる"""
    k = K("SM_Railing_2m", ao=.35, moss=low(0, .15, .3), floor="Metal", wall="Metal", flags=("NoWallRun",))
    _rail_post(k, -1.0)
    k.beam((0, -.985, .115), (0, .985, .115), .030, .014, IRON, .002)
    k.beam((0, -.985, .915), (0, .985, .915), .030, .014, IRON, .002)
    rg = [np.column_stack([q[:, 0], np.full(8, y), 1.012 + q[:, 1]]) for y in (-1.0, 0, 1.0) for q in [np.array([(-.030, -.010), (.030, -.010), (.034, .002), (.026, .014), (.010, .020), (-.010, .020), (-.026, .014), (-.034, .002)])]]
    k.loft(rg, OAK)
    k.beam((0, -.985, .994), (0, .985, .994), .034, .010, IRON, 0)
    for i in range(11):
        y = -1 + 2 * (i + 1) / 12
        if i % 2:
            k.beam((0, y, .115), (0, y, .992), .013, .013, IRON, 0)
        else:                                                    # 中ほどに巻き飾りを付けた子柱
            k.beam((0, y, .115), (0, y, .915), .013, .013, IRON, 0)
            k.ball((0, y, .55), .020, IRON, 6, 3)
            for s in (-1, 1):
                k.pipe(spiral((0, y + s * .046, .955), .031, .031, 0, 360, Y, Z, 9)[:-1], .0045, IRON, 4, closed=True) if s > 0 else None
    return k.cbox((0, 0, .515), (.07, 2.0, 1.03))


def _rail_post(k, y):
    k.box((0, y, .006), (.13, .13, .05), IRON, .006)
    k.lathe((0, y, 0), Z, [(.02, .040), (.05, .036), (.09, .026), (.45, .022), (.50, .030), (.55, .022), (.98, .021), (1.02, .034), (1.035, .034), (1.05, .018), (1.066, .034), (1.095, .042), (1.124, .034), (1.138, .010)], IRON, 10)


@mesh
def Railing_Post():
    k = K("SM_Railing_Post", ao=.3, moss=low(0, .15, .3), flags=("NoWallRun",))
    _rail_post(k, 0)
    return k.cbox((0, 0, .57), (.08, .08, 1.14))


@mesh
def Ladder_3m():
    """原点 = 壁面の足元。踏み桟は x=0.17、間隔 0.30 で上へ継げる"""
    k = K("SM_Ladder_3m", ao=.4, moss=low(0, .5, .35), floor="Wood", wall="Wood", flags=("Climb",))
    for s in (-1, 1):
        k.beam((.17, s * .235, .0), (.17 + k.rng.uniform(-.004, .004), s * .232, 3.0), .042, .075, OAK, .007, up=X, n=3, bow=.004 * s)
        for z in (.55, 2.35):
            strap(k, [(.006, s * .30, z), (.006, s * .262, z), (.10, s * .262, z), (.205, s * .262, z)], .045, .007, IRON, Z)
            k.nut((.01, s * .292, z), X, .010)
            k.nut((.17, s * .266, z), Y * s, .010)
    for i in range(10):
        z = .15 + .30 * i
        k.cyl((.17 + k.rng.uniform(-.003, .003), -.265, z + k.rng.uniform(-.004, .004)), (.17, .265, z + k.rng.uniform(-.004, .004)), .0165, OAK, 7, grime=.1)
    for z in (.30, 1.50, 2.70):                                  # 締め付けの鉄棒
        k.cyl((.17, -.26, z - .10), (.17, .26, z - .10), .006, IRON, 5)
    k.meta["climb"] = [ue_loc((.17, 0, 0)), ue_loc((.17, 0, 3.0))]
    return k.cbox((.17, 0, 1.5), (.09, .54, 3.0)).hook((.17, 0, 2.85))


@mesh
def Stairs_3m():
    """上がり 3.0・奥行 4.2・幅 2.4。正面 (+X) から登り、x=-2.1 で z=3.0 に着く"""
    k = K("SM_Stairs_3m", ao=.7, moss=low(0, .8, .45), floor="Wood", wall="Wood", flags=("NoWallRun",))
    r, n = k.rng, 16
    ru, ri = 4.2 / n, 3.0 / n
    d = unit(V3(-4.2, 0, 3.0))
    for y in (-1.13, 0, 1.13):                                   # 側桁 (段の下に通す)
        k.beam((2.10, y, -.03), (-2.08, y, 2.825), .075, .24, OAK, .010, up=Z, n=2, moss=.1)
    for i in range(n):
        x, z = 2.1 - ru * (i + .5), ri * (i + 1)
        for q in (-.077, .077):
            k.beam((x + q, -1.20 + r.uniform(-.012, .012), z - .022 + r.uniform(-.002, .002)), (x + q, 1.20 + r.uniform(-.012, .012), z - .022 + r.uniform(-.002, .002)), .148, .044, OAK, .006, sag=.006, n=2)
        k.beam((x + .118, -1.12, z - .115), (x + .118, 1.12, z - .115), .020, ri - .040, PLANK, .002, grime=.25)
    for y in (-1.13, 1.13):                                      # 支柱・貫・手すり
        k.beam((-1.95, y, 0), (-1.95, y, 2.62), .11, .11, OAK, .012)
        k.beam((-.55, y, 0), (-.55, y, 1.66), .10, .10, OAK, .012)
        k.beam((-1.95, y, .35), (-.55, y, 1.25), .05, .09, OAK, .006)
        k.box((-1.95, y, .03), (.24, .24, .16), TRIM, .012)
        k.box((-.55, y, .03), (.24, .24, .16), TRIM, .012)
        for i, x in enumerate((1.95, .62, -.70, -2.02)):
            z = (2.1 - x) / 4.2 * 3.0
            k.beam((x, y * 1.035, max(z - .22, 0)), (x + r.uniform(-.006, .006), y * 1.035, z + .96), .070, .070, OAK, .008)
        k.beam((2.02, y * 1.035, 1.00), (-2.10, y * 1.035, 3.945), .062, .055, OAK, .012, n=3)
        k.beam((1.96, y * 1.035, .56), (-2.03, y * 1.035, 3.41), .035, .075, OAK, .006)
    k.beam((-1.95, -1.13, 2.52), (-1.95, 1.13, 2.52), .09, .14, OAK, .010)
    k.chull([(x, y, z) for y in (-1.2, 1.2) for x, z in ((2.1 + .02, 0), (2.1 - ru * .5, ri), (-2.1, 3.0), (-2.1, 2.72), (1.8, 0))])
    for y in (-1.17, 1.17):
        k.cbeam((2.02, y, .72), (-2.10, y, 3.68), .07, .52)
        k.cbox((-1.95, y * .966, 1.3), (.12, .12, 2.6))
    return k.perch((-2.07, 0, 3.0))


@mesh
def Scaffold():
    """幅 3 (Y)・奥行 2 (X)・高さ 4。床は z=2.0 と 4.0"""
    k = K("SM_Scaffold", ao=.8, moss=low(0, .5, .25), floor="Wood", wall="Wood", flags=("NoWallRun",))
    r = k.rng
    XP, YP = (-.88, .88), (-1.38, 0, 1.38)
    lash = []
    for x in XP:
        for y in YP:
            k.cyl((x, y, 0), (x + r.uniform(-.02, .02), y + r.uniform(-.02, .02), 4.0 if y or x > 0 else 4.0), .048 * r.uniform(.95, 1.08), OAK, 8, r2=.042)
            k.box((x, y, .012), (.24, .24, .035), PLANK, .003)
    for z in (1.90, 3.90):
        for x in XP:
            s = 1 if x > 0 else -1
            k.cyl((x + s * .085, -1.62 + r.uniform(-.06, .06), z - .02), (x + s * .085, 1.60 + r.uniform(-.06, .06), z), .043, OAK, 8, r2=.038)
            lash += [(x + s * .04, y, z - .01) for y in YP]
        for y in (-1.30, .08, 1.30):
            k.cyl((-1.12, y, z + .022), (1.12, y, z + .022 + .001), .037, OAK, 8)
        for i in range(8):
            x = -.80 + .228 * i
            k.beam((x + r.uniform(-.004, .004), -1.50 + r.uniform(-.07, .05), z + .078), (x + r.uniform(-.01, .01), 1.50 + r.uniform(-.05, .07), z + .078 + r.uniform(-.002, .006)), .215, .038, PLANK, .005, sag=.014, n=2)
    for s, x in ((1, .88), (-1, -.88)):                          # 筋交い
        k.cyl((x + s * .05, -1.45 * s, .25), (x + s * .05, 1.42 * s, 3.62), .034, OAK, 7)
        lash.append((x + s * .03, 0, 1.94))
    for y in (-1.38, 1.38):
        k.cyl((-.98, y * 1.045, 1.0), (.98, y * 1.045, 1.04), .035, OAK, 7)
        k.cyl((-.92, y * 1.05, 2.12), (.92, y * 1.05, 3.72), .031, OAK, 7)
    for p in lash:                                               # 縄の結び
        q = np.asarray(p, float)
        k.torus(q + Z * .02, V3(.25, .1, 1), .066, .010, ROPE, 8, 4)
        k.torus(q - Z * .02, V3(-.2, .15, 1), .066, .010, ROPE, 8, 4)
    for s in (-1, 1):                                            # 中のはしご
        k.beam((.55, .55 + s * .19, 0), (.10, .55 + s * .19, 2.95), .032, .055, OAK, .005, up=X)
    for i in range(9):
        z = .28 + .30 * i
        k.cyl((.55 - .1525 * z, .34, z), (.55 - .1525 * z, .76, z), .014, OAK, 6)
    k.cloth([[V3(.965 + .03 * math.sin(v * 17) * q + .02 * q, -1.45 + 1.25 * v, 3.93 - 1.35 * q - .05 * math.sin(v * math.pi) * q) for v in np.linspace(0, 1, 11)] for q in (0, .35, .7, 1)], .006, C_RA, g=.25)
    with k.at((-.35, -.85, 2.0), 20):
        staves(k, .26, .150, .118, 9, OAK, .016, 1)
        k.cyl((0, 0, .02), (0, 0, .20), .108, C_RA, 9)
        hoop(k, .07, .02, .121, .122, n=12)
    for z in (1.98, 3.98):
        k.cbox((0, 0, z), (1.86, 3.02, .08))
    for x in XP:
        for y in YP:
            k.cbox((x, y, 2.0), (.09, .09, 3.92))
    return k.hook((.9, 1.4, 3.9), (.9, -1.4, 3.9), (-.9, 1.4, 3.9), (-.9, -1.4, 3.9)).perch((-.10, 0, 1.997), (-.10, 0, 3.997))


def _plank(k, L, beams):
    r = k.rng
    h = .045
    z = .10 if beams else 0.0
    sg = .012 * L / 4
    f = lambda t: -sg * 4 * t * (1 - t)
    if beams:
        for s in (-1, 1):
            k.beam((-L / 2 + .05, s * .16, .052), (L / 2 - .05, s * .16, .052), .085, .10, OAK, .010, sag=sg, n=6)
    ws = [(-.128, .238), (.128, .238)]
    for y, w in ws:
        k.beam((-L / 2 + r.uniform(-.03, .03), y, z + h / 2 + .012), (L / 2 + r.uniform(-.03, .03), y + r.uniform(-.006, .006), z + h / 2 + .012 + r.uniform(-.003, .003)), w, h, PLANK, .007, sag=sg, n=6)
    m = round(L / .62)
    for i in range(m):                                           # 滑り止めの桟と釘
        t = (i + .5) / m
        x = -L / 2 + L * t + r.uniform(-.03, .03)
        zz = z + h + .012 + f(t)
        k.beam((x, -.215 + r.uniform(-.015, .015), zz + .007), (x + r.uniform(-.012, .012), .215, zz + .007), .040, .018, OAK, .003)
        for y in (-.15, .15):
            k.nail((x, y, zz + .016), Z, .007)
    for s in (-1, 1):                                            # 下の添え木と綱
        k.beam((s * (L / 2 - .22), -.24, z + .004), (s * (L / 2 - .22), .24, z + .004), .10, .022, OAK, .003)
        x, t = s * (L / 2 - .36), .36 / L
        zz = f(t)
        k.rope([(x, -.262, .0 + zz), (x + .004, -.262, z + h + .02 + zz), (x, 0, z + h + .026 + zz), (x + .006, .262, z + h + .02 + zz), (x, .262, .0 + zz), (x, 0, -.004 + zz)], .010, 5, closed=True)
    k.cbox((0, 0, (z + h + .012) / 2), (L, .50, z + h + .012))
    return k.perch((L * .06, .12, z + h + .012 - sg)).hook((L / 2 - .3, 0, z + .05), (-L / 2 + .3, 0, z + .05))


@mesh
def Plank_4m():
    return _plank(K("SM_Plank_4m", ao=.25, ground=False, moss=lambda W: .25, floor="Wood", wall="Wood", flags=("NoWallRun",)), 4.0, False)


@mesh
def Plank_7m():
    return _plank(K("SM_Plank_7m", ao=.25, ground=False, moss=lambda W: .25, floor="Wood", wall="Wood", flags=("NoWallRun",)), 7.0, True)


@mesh
def Awning():
    """幅 3・出 1.4。原点 = 壁面、天幕の付け根の高さ"""
    k = K("SM_Awning", ao=.7, ground=False, grime=None, floor="Wood", wall="Wood", flags=("NoWallRun",))
    k.beam((.03, -1.52, -.005), (.03, 1.52, -.005), .055, .07, OAK, .006)

    def f(u, v):
        x = .035 + 1.35 * u
        bay = abs(math.sin(math.pi * 2 * v))
        return V3(x, -1.50 + 3.0 * v, .040 - .58 * u - (.045 * math.sin(math.pi * u) + .01) * bay + .006 * math.sin(17 * v + 4 * u))
    canopy(k, f, 5, 24, (W_OX if False else C_IN, C_RA), valance=.20)
    k.cyl((1.37, -1.50, -.575), (1.37, 1.50, -.575), .016, IRON, 7)
    for y in (-1.46, 0, 1.46):
        k.cyl((.05, y, .000), (1.37, y, -.575), .012, IRON, 6)
        k.cyl((.03, y, -.86), (1.35, y, -.590), .012, IRON, 6)
        k.box((.008, y, -.86), (.016, .06, .14), IRON, .002)
        k.torus((1.37, y, -.575), Y, .022, .007, IRON, 8, 4)
    k.chull([f(u, v) + V3(0, 0, d) for u in (0, 1) for v in (0, 1) for d in (-.05, .01)])
    return k.hook((1.37, 1.46, -.57), (1.37, -1.46, -.57)).perch((.7, 0, -.27))


@mesh
def Banner():
    """幅 0.9・丈 2.6。原点 = 壁面、横木の高さ"""
    k = K("SM_Banner", ao=.4, ground=False, grime=low(-2.7, -1.6, .5), floor="Wood", wall="Wood", flags=("NoWallRun", "NoHook"))
    for s in (-1, 1):
        k.box((.007, s * .36, 0), (.014, .06, .16), IRON, .002)
        k.pipe([(.01, s * .36, -.05), (.10, s * .36, -.045), (.16, s * .36, -.01)], .009, IRON, 5)
        k.torus((.165, s * .36, .018), Y, .024, .007, IRON, 9, 4)
        k.ball((.165, s * .55, .018), .028, BRASS, 8, 4)
    k.cyl((.165, -.54, .018), (.165, .54, .018), .015, OAK, 8)
    fx = lambda y, z: .165 + .020 * math.sin(y * 9 + 1.0) * min(1, -z / .8 + .12) + .022 * math.sin(y * 5.2 - z * 1.7) * (-z / 2.6) + .02 * math.sin(z * 2.1)
    ys = np.linspace(-.45, .45, 13)
    zs = [.036, .02, -.02, -.30, -.6, -.9, -1.2, -1.5, -1.8, -2.1, -2.35]
    G = []
    for i, z in enumerate(zs):
        G.append([V3(fx(y, z) if i > 1 else (.165 if i == 0 else .183), y, z) for y in ys])
    G.append([V3(fx(y, -2.6), y, -2.42 - .20 * abs(math.sin(math.pi * (y + .45) / .45 * .5 * 2 / 2 + 0)) - .0) for y in ys])   # 二つ山の裾
    gold = lambda r, c: C_RA if c in (0, 11) else C_IN
    k.cloth(G, .005, gold)

    def on(pts, w, lift=0.0):                                              # 生成りの当て布で印を縫い付ける
        P = [V3(fx(y, z) + .0052, y, z) for y, z in pts]
        rg = []
        for i, p in enumerate(P):
            d = unit(P[min(i + 1, len(P) - 1)] - P[max(i - 1, 0)])
            s = unit(np.cross(X, d))
            q = []
            for a, e in ((-w / 2, 0), (w / 2, 0), (w / 2, .003), (-w / 2, .003)):
                h = p + s * a
                q.append(V3(fx(h[1], h[2]) + .0024 + (e + lift if e else 0), h[1], h[2]))
            rg.append(q)
        k.loft(rg, C_RA, tint=.9)
    ln = lambda a, b, n=5: [(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t) for t in np.linspace(0, 1, n)]
    on(ln((-.29, -.70), (.29, -.70), 8), .065, .003)
    on(ln((-.24, -.73), (-.24, -1.13)), .055)
    on(ln((.24, -.73), (.24, -1.13)), .055)
    on(ln((-.215, -.95), (.215, -.95), 7), .042)
    for z in (-1.24, -1.36, -1.48):
        on([(y, z + .030 * math.sin(y * 21.8 + .5)) for y in np.linspace(-.29, .29, 21)], .042)
    k.solid_col = False
    return k


@mesh
def Laundry():
    """Y 方向 6 m の物干し綱。原点 = 両端を結ぶ線の中点 (端は y=±3, z=0)"""
    k = K("SM_Laundry", ao=.35, ground=False, grime=None, floor="Wood", wall="Wood", flags=("NoWallRun", "NoHook"))
    r = k.rng
    sag = lambda y: -.26 * (1 - (y / 3) ** 2)
    k.rope([(0, y, sag(y)) for y in np.linspace(-3, 3, 19)], .006, 4)
    for s in (-1, 1):
        k.torus((0, s * 3.0, 0), X, .022, .006, IRON, 8, 4)

    def hang(y0, w, h, m, n=8, rows=5, taper=0.0, fold=.02, ov=.05, ph=0.0):
        """綱に掛けた布。裏へ ov だけ折り返す"""
        G = []
        for q in [-ov / h, 0] + list(np.linspace(0, 1, rows + 1)[1:]):
            row = []
            for v in np.linspace(0, 1, n + 1):
                y = y0 + w * (v - .5) * (1 + taper * max(q, 0))
                c = sag(y0 + w * (v - .5)) - .018 * abs(math.sin(v * math.pi * 2)) * (q >= 0)
                a = fold * max(q, 0) ** .6
                row.append(V3((-.010 if q < 0 else .0) + a * math.sin(v * 13 + ph) + .012 * max(q, 0) * math.sin(q * 5 + ph), y, c + .010 * (q == 0) - (abs(q) * h)))
            G.append(row)
        k.cloth(G, .005, m)
        for e in (-.36, .36):
            y = y0 + w * e
            k.beam((-.012, y, sag(y) + .028), (-.004, y + .004, sag(y) - .042), .010, .022, OAK, 0)

    def sleeve(y, z, s, L, m, a):
        d = unit(V3(.05, s * math.sin(a), -math.cos(a)))
        C = circ(1, 8)
        F = frame(d, X)
        k.loft([V3(.0, y, z) + d * L * t + np.outer(C[:, 0] * w * .5, F[:, 1]) + np.outer(C[:, 1] * .022 * (1 + .4 * math.sin(6 * t)), F[:, 2]) for t, w in ((0, .17), (.35, .155), (.7, .14), (1, .12))], m)
    hang(-2.05, 1.25, 1.25, C_RA, 12, 5, 0, .035, .25, 0)
    hang(-.72, .56, .74, C_MA, 8, 5, .10, .022, .04, 1)          # シャツ
    for s in (-1, 1):
        sleeve(-.72 + s * .27, sag(-.72) - .08, s, .50, C_MA, .30)
    hang(.06, .40, .20, C_IN, 6, 2, .05, .010, .04, 2)            # ズボン
    for s in (-1, 1):
        k.loft([V3(.004 * i, .06 + s * (.102 + .012 * i), sag(.06) - .17 - .20 * i) + np.column_stack([q[:, 1], q[:, 0], np.zeros(8)]) for i, q in enumerate([circ(1, 8) * V3(w, .030 + .008 * (i % 2)) for i, w in enumerate((.105, .098, .092, .088, .090))])], C_IN)
    hang(.82, .62, .70, C_RA, 8, 5, .12, .024, .04, 3)
    for s in (-1, 1):
        sleeve(.82 + s * .30, sag(.82) - .08, s, .46, C_RA, .22)
    hang(1.75, .50, .85, C_IN, 6, 4, 0, .024, .16, 4)
    hang(2.38, .42, .55, C_RA, 6, 3, 0, .018, .10, 5)
    k.solid_col = False
    return k


def _sign(k, num, shape, w, h):
    """袖看板。腕は +X、板面は ±Y。絵柄は MI_Sign_0n (UV 0..1) を板の両面に貼る"""
    m = f"MI_Sign_{num:02d}"
    L = w + .22
    k.prism([(-.045, -.20), (.045, -.20), (.060, 0), (.045, .20), (-.045, .20), (-.060, 0)], .014, IRON, (.007, 0, 0), Y, Z, .003)
    for z in (-.15, .15):
        k.nut((.013, 0, z), X, .012)
    k.beam((.01, 0, .10), (L, 0, .10), .018, .032, IRON, .003)
    k.pipe([(.012, 0, -.16), (.10, 0, -.13), (.22, 0, -.03), (.30, 0, .085)], .010, IRON, 6)
    k.pipe(spiral((.10, 0, .015), .065, .014, 90, 520, X, Z, 15), .007, IRON, 5)
    k.pipe(spiral((L + .005, 0, .145), .045, .012, -90, 330, X, Z, 13), .008, IRON, 5)
    k.pipe(spiral((L - .115, 0, .135), .032, .010, 270, -120, X, Z, 11), .007, IRON, 5)
    x0, z0 = .13, -.02
    for x in (.18, .82):
        p = V3(x0 + w * x, 0, .072)
        k.torus(p, Y, .020, .005, IRON, 9, 4)
        k.torus(p - Z * .035, X, .018, .005, IRON, 9, 4)
        k.box((p[0], 0, z0 - .004), (.03, .036, .036), IRON, .003)
    if shape == "oval":
        P = [(.5 + .487 * math.cos(a), .5 + .474 * math.sin(a)) for a in np.linspace(0, TAU, 25)[:-1]]
    elif shape == "notch":
        c, d = .030, .062
        P = [(c + .012, .02), (1 - c - .012, .02), (1 - c, d), (.985, d + .02), (.985, 1 - d - .02), (1 - c, 1 - d), (1 - c - .012, .98), (c + .012, .98), (c, 1 - d), (.015, 1 - d - .02), (.015, d + .02), (c, d)]
    else:
        c = .02 if shape == "rect" else .045
        P = [(.012 + c, .02), (.988 - c, .02), (.988, .02 + c), (.988, .98 - c), (.988 - c, .98), (.012 + c, .98), (.012, .98 - c), (.012, .02 + c)]
    P = np.array(P)
    Q = np.column_stack([P[:, 0] * w, (P[:, 1] - 1) * h])
    dz = .03 if shape == "oval" else 0.0
    with k.at((x0, 0, z0 + dz), 0, k.rng.uniform(-1.2, 1.2)):
        cen = Q.mean(0)
        k.prism((Q - cen) * 1.012 + cen, .026, OAK, (0, 0, 0), X, Z, .005, tint=.5)
        # 額縁の鉄帯と、板から 1.5 mm 浮かせた絵
        for s in (-1, 1):
            V = np.column_stack([Q[:, 0], np.full(len(Q), s * .0150), Q[:, 1]])
            V2 = np.column_stack([Q[:, 0], np.full(len(Q), s * .0128), Q[:, 1]])
            n = len(Q)
            uv = [(p[0], p[1]) if s < 0 else (1 - p[0], p[1]) for p in P]
            F = [tuple(range(n)) if s < 0 else tuple(range(n))[::-1]]
            U = [uv if s < 0 else uv[::-1]]
            for i in range(n):
                j = (i + 1) % n
                F.append((i, n + i, n + j, j) if s < 0 else (j, n + j, n + i, i))
                U.append([uv[i], uv[i], uv[j], uv[j]] if s < 0 else [uv[j], uv[j], uv[i], uv[i]])
            k.raw(np.vstack([V, V2]), F, U, m, True, 0, 0, .8)
    k.cbox((L / 2, 0, .10), (L, .04, .06)).cbox((x0 + w / 2, 0, z0 - h / 2), (w, .04, h))
    return k.hook((L - .05, 0, .12))


@mesh
def SignBracket():
    return _sign(K("SM_SignBracket", ao=.3, ground=False, grime=None, flags=("NoWallRun",)), 1, "notch", 1.10, .55)


@mesh
def SignBracket_B():
    return _sign(K("SM_SignBracket_B", ao=.3, ground=False, grime=None, flags=("NoWallRun",)), 2, "rect", 1.10, .55)


@mesh
def SignBracket_C():
    return _sign(K("SM_SignBracket_C", ao=.3, ground=False, grime=None, flags=("NoWallRun",)), 3, "oval", 1.10, .55)


@mesh
def SignBracket_D():
    return _sign(K("SM_SignBracket_D", ao=.3, ground=False, grime=None, flags=("NoWallRun",)), 4, "rect", .55, 1.10)


# ================================================================ 屋根の上
def _pot(k, p, r, h):
    """素焼きの煙突壺。瓦の継ぎ目が出ないよう、瓦 1 枚の内側だけの UV 窓へ縮める"""
    u0 = len(k.uv)
    k.lathe(p, Z, [(-.04, r * 1.12), (.05, r * 1.12), (.07, r), (h * .55, r * .86), (h * .86, r * .84), (h * .87, r * 1.02), (h * .95, r * 1.05), (h, r * .98), (h - .01, r * .70), (h - .12, r * .66)], CLAY, 14)
    a = np.array(k.uv[u0:])
    a = (a - a.min(0)) / np.ptp(a, axis=0)
    a[:, 1] = np.abs(a[:, 1] * 2 - 1)
    o = [(.42, .547), (.475, .332), (.064, .17), (.795, .613), (.67, .545)][int(k.rng.integers(5))]
    k.uv[u0:] = [(o[0] + .045 * v, o[1] + .024 * u) for u, v in a]


@mesh
def Chimney_A():
    """煉瓦 0.92 x 0.62、高さ約 2.2。根元は z=-0.8 まで (勾配屋根に埋める)"""
    k = K("SM_Chimney_A", ao=.6, ground=False, moss=low(-.3, .8, .55), grime=low(-.2, .4, .4), floor="Stone", wall="Stone", flags=("NoWallRun",))
    sq = lambda a, b, z: [(-a, -b, z), (a, -b, z), (a, b, z), (-a, b, z)]
    k.loft([sq(.44, .29, -.8), sq(.44, .29, .5), sq(.438, .292, 1.38)], BRICK, tint=.7)
    k.loft([sq(.468, .318, 1.38), sq(.468, .318, 1.455)], BRICK, tint=.55)      # 持ち送り 2 段
    k.loft([sq(.498, .348, 1.455), sq(.498, .348, 1.60)], BRICK, tint=.8)
    k.loft([sq(.53, .38, 1.60), sq(.535, .385, 1.655), sq(.50, .35, 1.69), sq(.44, .29, 1.715)], TRIM, moss=.4)
    k.loft([sq(.475, .325, .02), sq(.47, .32, .10), sq(.442, .294, .125)], COPPER)                  # 水切り
    _pot(k, (-.21, 0, 1.70), .135, .46)
    with k.at((.21, .01, 1.70), 0, 1.5, -1):
        _pot(k, (0, 0, 0), .125, .56)
    k.cbox((0, 0, .40), (.90, .60, 2.4)).cbox((0, 0, 1.58), (1.04, .74, .24)).cbox((0, 0, 1.95), (.70, .28, .50))
    return k.hook((.5, 0, 1.6), (-.5, 0, 1.6))


@mesh
def Chimney_B():
    """漆喰塗りの細い煙突。石板の笠を 4 本の束で浮かせ、脇に鉄の煙管"""
    k = K("SM_Chimney_B", ao=.6, ground=False, moss=low(-.3, .9, .5), grime=low(-.2, .8, .5), floor="Stone", wall="Stone", flags=("NoWallRun",))
    sq = lambda a, b, z, x=0, y=0: [(x - a, y - b, z), (x + a, y - b, z), (x + a, y + b, z), (x - a, y + b, z)]
    k.loft([sq(.335, .335, -.8), sq(.33, .33, .3), sq(.315, .318, 1.0), sq(.302, .300, 1.62)], "MI_PlasterWorn", grime=.1)
    k.loft([sq(.35, .35, 1.62), sq(.355, .355, 1.68), sq(.31, .31, 1.72)], TRIM, moss=.3)
    for a in (-1, 1):
        for b in (-1, 1):
            k.box((a * .225, b * .225, 1.80), (.12, .12, .20), BRICK, 0)
    k.box((0, 0, 1.77), (.36, .36, .12), IRON, 0, grime=1, tint=0)                                  # 煤けた煙道
    k.loft([sq(.39, .39, 1.90), sq(.40, .40, 1.905), sq(.40, .395, 1.945), sq(.385, .385, 1.955)], TRIM, moss=.5)
    k.loft([sq(.33, .33, 1.955, .01), sq(.31, .32, 1.995, .012)], TRIM, moss=.6)
    k.pipe([(.12, .44, -.3), (.12, .44, 1.2), (.12, .44, 1.95)], .062, RUST, 10)
    for z in (.45, 1.35):
        k.torus((.12, .44, z), Z, .064, .010, IRON, 12, 4)
        k.beam((.12, .30, z), (.12, .385, z), .03, .012, IRON, 0)
    k.lathe((.12, .44, 1.95), Z, [(.0, .058), (.05, .058), (.051, .125), (.065, .125), (.14, .01)], RUST, 10)
    k.loft([sq(.37, .37, .02), sq(.365, .365, .11), sq(.33, .33, .13)], COPPER)
    k.cbox((0, 0, .45), (.66, .66, 2.5)).cbox((0, 0, 1.85), (.80, .80, .30)).cbox((.12, .44, .8), (.13, .13, 2.5))
    return k.hook((.33, 0, 1.6), (-.33, 0, 1.6)).perch((0, 0, 1.99))


@mesh
def Weathervane():
    """川かます (魚) の風見。z=0 は棟"""
    k = K("SM_Weathervane", ao=.3, ground=False, moss=None, grime=low(-.1, .5, .3), floor="Metal", wall="Metal", flags=("NoWallRun",))
    k.lathe((0, 0, -.12), Z, [(0, .13), (.10, .11), (.16, .05), (.30, .030), (.33, .045), (.36, .045), (.38, .022)], COPPER, 12)
    k.cyl((0, 0, .20), (0, 0, 1.52), .015, IRON, 8, r2=.010)
    k.ball((0, 0, .78), .062, COPPER, 12, 6)
    k.beam((-.30, 0, .60), (.30, 0, .60), .016, .016, IRON, .003)
    k.beam((0, -.30, .602), (0, .30, .602), .016, .016, IRON, .003)
    for p in ((.31, 0), (-.31, 0), (0, .31), (0, -.31)):
        k.ball((*p, .60), .022, COPPER, 8, 4)
    for a in range(4):
        q = TAU * (a + .5) / 4
        d = V3(math.cos(q), math.sin(q), 0)
        k.pipe(spiral(d * .055 + Z * .52, .052, .014, 180, 560, d, Z, 12), .005, IRON, 4)
    with k.at((0, 0, 1.22), 24):
        up = [(-.40, .02), (-.52, .13), (-.545, .12), (-.50, 0), (-.545, -.13), (-.52, -.14), (-.40, -.045), (-.30, -.07), (-.24, -.15), (-.20, -.075), (.0, -.10), (.06, -.175), (.12, -.095), (.28, -.08), (.42, -.045), (.545, -.022), (.55, -.008),
              (.43, .0), (.56, .018), (.55, .032), (.42, .055), (.28, .085), (.08, .105), (-.12, .10), (-.18, .175), (-.27, .17), (-.29, .072)]
        k.prism(up, .012, COPPER, (0, 0, 0), X, Z, .003)
        k.torus((.36, 0, .022), Y, .014, .006, BRASS, 8, 4)
        for x in (-.10, .10):
            k.pipe([(x + .05, -.008, .075), (x + .03, -.0085, .0), (x + .05, -.008, -.07)], .0045, BRASS, 4)
            k.pipe([(x + .05, .008, .075), (x + .03, .0085, .0), (x + .05, .008, -.07)], .0045, BRASS, 4)
    k.lathe((0, 0, 1.44), Z, [(0, .014), (.02, .024), (.05, .018), (.14, .002)], COPPER, 8)
    return k.cbox((0, 0, .75), (.06, .06, 1.5)).hook((0, 0, .8))


# ================================================================ 配管・鎖
@mesh
def PipeRun_4m():
    """縦管 2 本。原点 = 壁面の足元。4 m ごとに継げる"""
    k = K("SM_PipeRun_4m", ao=.5, moss=low(0, .8, .35), floor="Metal", wall="Metal", flags=("Climb",))
    a, b = V3(.155, -.11, 0), V3(.125, .16, 0)
    k.cyl(a, a + Z * 4, .078, TEAL, 14)
    k.cyl(b, b + Z * 4, .040, COPPER, 10)
    for z in (.06, 1.36, 2.70, 3.94):
        for s in (-.0125, .0125):
            k.cyl(a + Z * (z + s - .011), a + Z * (z + s + .011), .125, TEAL, 14, ch=.003)
        for i in range(6):
            q = TAU * i / 6 + .3
            k.nut(a + V3(.103 * math.cos(q), .103 * math.sin(q), z + .022), Z, .009)
    for z in (.75, 2.05, 3.35):                                  # 腕金とバンド
        k.box((.012, .02, z), (.024, .56, .075), IRON, .003)
        for p, r in ((a, .083), (b, .044)):
            strap(k, [V3(.02, p[1] - r - .012, z)] + [V3(p[0], p[1], z) + V3(math.cos(t), math.sin(t), 0) * r for t in np.linspace(-1.35, 1.35, 7)] + [V3(.02, p[1] + r + .012, z)], .045, .007, IRON, Z)
        for y in (-.235, .25):
            k.nut((.022, y, z), X, .012)
    k.lathe(b + Z * 1.72, Z, [(-.07, .04), (-.06, .052), (.06, .052), (.07, .04)], BRASS, 10)        # 止水栓
    k.cyl(b + Z * 1.72, b + Z * 1.72 + X * .12, .016, BRASS, 8)
    k.handwheel(b + Z * 1.72 + X * .125, X, .060, OXIDE, 4, .008, .014, 12)
    k.pipe([b + Z * 2.45, b + Z * 2.45 - V3(-.02, .10, 0), (.155, -.05, 2.45)], .020, COPPER, 7)
    k.meta["climb"] = [ue_loc((.15, 0, 0)), ue_loc((.15, 0, 4.0))]
    return k.cbox((.13, .02, 2.0), (.24, .52, 4.0)).hook((.15, 0, 3.3))


@mesh
def Valve():
    """壁付きの手動弁。原点 = 壁面、ハンドル軸の高さ"""
    k = K("SM_Valve", ao=.4, ground=False, moss=lambda W: .15, grime=low(-.6, .0, .4), flags=("NoWallRun",))
    k.box((.012, 0, 0), (.024, .44, .44), IRON, .004)
    for a in (-.18, .18):
        for b in (-.18, .18):
            k.nut((.022, a, b), X, .014)
    k.lathe((.02, 0, 0), X, [(0, .165), (.02, .165), (.035, .135), (.10, .125), (.115, .150), (.14, .150), (.15, .12), (.17, .055), (.24, .050)], TEAL, 16)
    for i in range(8):
        q = TAU * i / 8
        k.nut((.158, .134 * math.cos(q), .134 * math.sin(q)), X, .008)
    k.cyl((.24, 0, 0), (.335, 0, 0), .020, BRASS, 10)
    for s in (-1, 1):                                            # 上下へ伸びる管とフランジ
        k.cyl((.085, 0, s * .10), (.085, 0, s * .595), .058, TEAL, 12)
        k.cyl((.085, 0, s * .27), (.085, 0, s * .315), .096, TEAL, 12, ch=.003)
        k.cyl((.085, 0, s * .555), (.085, 0, s * .60), .096, TEAL, 12, ch=.003)
        for i in range(6):
            q = TAU * i / 6
            k.nut((.085 + .078 * math.cos(q), .078 * math.sin(q), s * .555 - (0 if s > 0 else 0)), Z * -s, .008)
    k.handwheel((.30, 0, 0), X, .235, OXIDE, 5, .0145, .034, 24, dish=.02, hubmat=BRASS)
    k.cyl((.35, .13, .19), (.43, .13, .19), .015, OAK, 8, ch=.004)
    k.box((.176, 0, -.095), (.008, .10, .035), BRASS, .001)
    return k.cbox((.085, 0, 0), (.17, .44, 1.2)).cbox((.31, 0, 0), (.08, .50, .50))


@mesh
def ChainHang_4m():
    """原点 = 吊り点。真下へ 4 m、先は鉤"""
    k = K("SM_ChainHang_4m", ao=.2, ground=False, grime=lambda W: .15, moss=None, flags=("Climb", "NoWallRun"))
    k.torus((0, 0, -.03), Y, .042, .011, IRON, 12, 5)
    L, w, r = .150, .044, .0115
    z, n = -.066, 0
    while z - L + 2 * r > -3.72:
        c = V3(k.rng.normal(0, .002), k.rng.normal(0, .002), z - L / 2 + r)
        s = V3(1, .15, 0) if n % 2 else V3(-.15, 1, 0)
        s = unit(s + V3(*k.rng.normal(0, .06, 2), 0))
        a = L / 2 - r
        P = [c + s * u * w + Z * v for u, v in ((1, a - .042), (.62, a - .010), (-.62, a - .010), (-1, a - .042), (-1, .042 - a), (-.62, .010 - a), (.62, .010 - a), (1, .042 - a))]
        k.pipe(P, r, IRON, 4, closed=True)
        z -= L - 2 * r - .012
        n += 1
    k.lathe((0, 0, z + .02), -Z, [(0, .012), (.01, .026), (.05, .030), (.075, .022), (.09, .018)], IRON, 10)
    P = [(0, 0, z - .06), (.0, 0, z - .10), (.045, 0, z - .135), (.062, 0, z - .185), (.035, 0, z - .235), (-.015, 0, z - .245), (-.055, 0, z - .215), (-.066, 0, z - .175)]
    k.pipe(P, .016, IRON, 7)
    k.cyl((-.066, 0, z - .177), (-.074, 0, z - .125), .015, IRON, 7, r2=.003)
    return k.cbox((0, 0, -1.98), (.09, .09, 3.96)).hook((0, 0, -.05), (0, 0, z - .1))


# ================================================================ 緑
def _ivy(k, dens, stems, seed):
    r = np.random.default_rng(seed)
    pts = []
    for y0, top, drift, w in stems:                              # 蔓の幹。葉は幹の近くほど濃い
        P, y, z = [], y0, 0.0
        while z < top:
            P.append((.022 + .010 * r.random(), y, z))
            y += drift + r.normal(0, .06)
            y = min(max(y, -1.42), 1.42)
            z += .27
        P.append((.02, y, top))
        m = len(P)
        k.pipe(P, w, OAK, 5, grime=.3)
        k.pipe([(p[0] + .008, p[1] + .05 * math.sin(i * 1.3), p[2]) for i, p in enumerate(P[:max(3, m * 2 // 3)])], w * .55, OAK, 4, grime=.2)
        pts += [(p[1], p[2], i / m) for i, p in enumerate(P)]
    pts = np.array(pts)
    n = 0
    tries = 0
    while n < dens and tries < 4000:
        tries += 1
        y, z = r.uniform(-1.40, 1.40), r.uniform(.05, 3.86) ** 1.0
        d = np.min(np.hypot(pts[:, 0] - y, (pts[:, 1] - z) * .8))
        if r.random() > math.exp(-(d / .30) ** 2):
            continue
        s = r.uniform(.46, .72) * (1.0 if d < .2 else .82)
        y, z = max(min(y, 1.5 - s * .42), -1.5 + s * .42), max(min(z, 4.0 - s * .42), s * .36)
        t = r.uniform(-.28, .28)
        x = .05 + .10 * r.random() * (1 - min(d / .5, .8)) + .02
        x = max(x, .02 + s * .5 * (abs(t) + .12))
        cell = int(r.integers(8)) if d < .30 else int(r.choice([8, 9, 10, 11, 14, 15]))
        k.leafcard((x, y, z), (1, t, r.uniform(-.10, .38)), (0, r.uniform(-.5, .5), 1), s, cell, unit(V3(1, t * .6, .35)), .55 + .45 * min(1, x / .13), r.uniform(.02, .09))
        n += 1
    for y, z, q in pts[::1]:                                     # 伸びる先端と垂れ枝
        if q > .82 or r.random() < .16:
            up = q > .82
            k.leafcard((.10 + r.uniform(0, .05), y + r.uniform(-.1, .1), min(z + (.12 if up else -.15), 3.75) if z > .3 else .3), (1, r.uniform(-.2, .2), .2), (0, r.uniform(-.3, .3), 1), r.uniform(.45, .62),
                       int(r.choice([12, 13]) if up else r.choice([8, 9, 10, 11])), unit(V3(1, 0, .35)), .95)
    k.meta["climb"] = [ue_loc((.12, 0, 0)), ue_loc((.12, 0, 4.0))]
    return k.cbox((.07, 0, 2.0), (.14, 2.8, 4.0))


@mesh
def Ivy_A():
    """壁に付く蔦 3 x 4 m。原点 = 壁面の足元"""
    k = K("SM_Ivy_A", ao=.3, grime=None, moss=None, floor="Foliage", wall="Foliage", flags=("Climb", "NoHook"))
    return _ivy(k, 74, ((-.95, 3.3, .03, .020), (-.35, 3.9, -.015, .026), (.20, 3.6, .045, .022), (.85, 2.7, .02, .017), (.55, 1.5, -.05, .012)), 5)


@mesh
def Ivy_B():
    k = K("SM_Ivy_B", ao=.3, grime=None, moss=None, floor="Foliage", wall="Foliage", flags=("Climb", "NoHook"))
    return _ivy(k, 56, ((-.15, 3.95, .08, .026), (.0, 3.1, -.11, .020), (.25, 1.9, .10, .015), (-.6, 1.6, -.03, .013)), 11)


@mesh
def Tree_A():
    """高さ 7 m のすずかけ。幹は z=2.4 まで枝なし"""
    k = K("SM_Tree_A", ao=1.2, moss=low(0, 1.4, .5), floor="Foliage", wall="Wood", flags=("NoWallRun",))
    r = np.random.default_rng(41)
    C = V3(.05, -.05, 4.95)
    k.lathe((0, 0, -.05), Z, [(0, .34), (.06, .27), (.16, .215), (.35, .185)], OAK, 9, moss=.2)

    def limb(p, d, L, r0, r1, depth, seg):
        P, R = [np.asarray(p, float)], [r0]
        d = unit(d)
        for i in range(seg):
            d = unit(d + r.normal(0, (.07, .15, .18)[depth], 3) + Z * (.10 if depth else .25))
            P.append(P[-1] + d * L / seg)
            R.append(r0 + (r1 - r0) * (i + 1) / seg)
        n = (9, 6, 4)[depth]
        c = circ(1, n)
        rg, ref = [], None
        for i, q in enumerate(P):
            t = unit(P[min(i + 1, seg)] - P[max(i - 1, 0)])
            F = frame(t, X if ref is None else ref)
            ref = F[:, 2]
            rg.append(q + np.outer(c[:, 0] * R[i] * (1 + .10 * math.sin(i * 2.1)), F[:, 1]) + np.outer(c[:, 1] * R[i], F[:, 2]))
        k.loft(rg, OAK, moss=.1)
        return P, d
    trunk, d = limb((0, 0, .1), V3(.0, .0, 1), 3.5, .185, .115, 0, 6)
    tips = []
    for i in range(7):
        a = TAU * i / 7 + r.uniform(-.25, .25)
        b = trunk[min(4 + i % 3, 6)]
        P, dd = limb(b, V3(math.cos(a), math.sin(a), r.uniform(.45, 1.1)), r.uniform(1.5, 2.1), .075, .034, 1, 4)
        tips.append(P[-1])
        for q in range(2):
            e = unit(dd + r.normal(0, .55, 3))
            P2, _ = limb(P[2 + q], e, r.uniform(.8, 1.2), .032, .012, 2, 2)
            tips += [P2[-1], P2[1]]
    P, dd = limb(trunk[-1], V3(.0, .0, 1), 2.7, .10, .030, 1, 4)
    tips += P[2:]
    for i, q in enumerate(tips):
        for j in range(4):
            o = unit(q - C + r.normal(0, .5, 3))
            c = q + o * r.uniform(.05, .45) + r.normal(0, .16, 3)
            c = C + (c - C) * min(1, 2.30 / max(np.linalg.norm((c - C) * V3(1, 1, 1.05)), 1e-6))
            n = unit(o + r.normal(0, .45, 3) + Z * .2)
            dep = np.linalg.norm(c - C) / 2.3
            k.leafcard(c, n, unit(V3(r.normal(0, .5), r.normal(0, .5), 1)), r.uniform(.85, 1.25), int(r.integers(8)), unit(c - C + Z * .55), .38 + .62 * min(dep, 1) ** 1.5 * (.75 + .25 * (c[2] > C[2])))
    for i in range(64):                                          # 樹冠の殻を埋める (黄金角の配置を崩したもの)
        z = 1 - 1.72 * (i + .5) / 64
        a, q = i * 2.39996 + r.uniform(-.3, .3), math.sqrt(max(1 - z * z, .02))
        o = V3(math.cos(a) * q, math.sin(a) * q, z)
        c = C + o * V3(2.05, 2.05, 1.72) * r.uniform(.72, 1.0) * (1 + .13 * math.sin(3 * a + 5 * z))
        k.leafcard(c, unit(o + r.normal(0, .4, 3)), unit(V3(r.normal(0, .5), r.normal(0, .5), 1)), r.uniform(.9, 1.3), int(r.integers(8)), unit(o + Z * .4), .72 + .28 * (z > 0))
    for i in range(16):                                          # 垂れる下枝
        a = r.uniform(0, TAU)
        c = C + V3(math.cos(a) * r.uniform(1.3, 1.9), math.sin(a) * r.uniform(1.3, 1.9), r.uniform(-1.7, -1.1))
        k.leafcard(c, V3(math.cos(a), math.sin(a), .2), Z, r.uniform(.7, 1.0), 8 + int(r.integers(4)), unit(V3(math.cos(a), math.sin(a), .1)), .7)
    k.ccyl((0, 0, 0), (.05, 0, 3.4), .17, 8)
    return k.hook((.05, 0, 3.3))


@mesh
def Bush():
    k = K("SM_Bush", ao=.5, moss=None, grime=None, floor="Foliage", wall="Foliage", flags=("NoWallRun", "NoHook"))
    r = np.random.default_rng(17)
    C = V3(0, 0, .42)
    for i in range(7):
        a = TAU * i / 7 + r.uniform(-.2, .2)
        k.pipe([(.05 * math.cos(a), .05 * math.sin(a), -.03), (.22 * math.cos(a), .22 * math.sin(a), .3), (.42 * math.cos(a + .2), .42 * math.sin(a + .2), .72)], .013, OAK, 4)
    for i in range(34):
        z = 1 - (i + .5) / 34 * 1.35
        a = i * 2.399
        q = math.sqrt(max(1 - min(z, 1) ** 2, 0.05))
        o = V3(math.cos(a) * q, math.sin(a) * q, z)
        f = r.uniform(.72, 1.0) if i % 4 else .45
        c = C + o * V3(.52, .56, .42) * f
        k.leafcard(c, unit(o + r.normal(0, .35, 3) + Z * .15), Z + r.normal(0, .3, 3), r.uniform(.42, .60), int(r.integers(8)), unit(o + Z * .5), (.45 + .55 * f) * (.7 + .3 * (z > 0)), .08)
    k.solid_col = False
    return k


# ================================================================ 像
def _figure(S):
    """潜水夫の胴と手足。筒を重ねてボクセルで一体化し、関節に布のしわを刻む"""
    t = K("TMP", ground=False, grime=None)

    def tube(P, R, n=14, up=X):
        P, R = np.array(P, float), np.array(R, float)
        u = np.linspace(0, len(P) - 1, 4 * (len(P) - 1) + 1)
        p = np.column_stack([np.interp(u, range(len(P)), P[:, i]) for i in range(3)])
        for _ in range(2):
            p[1:-1] = (p[:-2] + 2 * p[1:-1] + p[2:]) / 4
        q = np.column_stack([np.interp(u, range(len(P)), R[:, i]) for i in range(2)])
        d0, d1 = unit(p[0] - p[1]), unit(p[-1] - p[-2])
        p = np.vstack([p[0] + d0 * q[0].min() * .55, p[0] + d0 * q[0].min() * .35, p, p[-1] + d1 * q[-1].min() * .35, p[-1] + d1 * q[-1].min() * .55])
        q = np.vstack([q[0] * .35, q[0] * .8, q, q[-1] * .8, q[-1] * .35])
        c, rg = circ(1, n), []
        for i in range(len(p)):
            F = frame(p[min(i + 1, len(p) - 1)] - p[max(i - 1, 0)], up)
            rg.append(p[i] + np.outer(c[:, 0] * q[i, 0], F[:, 1]) + np.outer(c[:, 1] * q[i, 1], F[:, 2]))
        t.loft(rg, OAK)
    bones = [[(.02, -.105, .97), (.045, -.15, .53), (-.04, -.175, .10)], [(.02, .105, .97), (.20, .155, .60), (.175, .175, .17)],
             [(.03, -.20, 1.455), (.15, -.385, 1.60), (.375, -.345, 1.86)], [(.03, .20, 1.455), (-.02, .375, 1.20), (.17, .33, 1.02)]]
    rad = [[(.118, .125), (.094, .100), (.088, .092)], [(.118, .125), (.094, .100), (.088, .092)], [(.088, .088), (.074, .074), (.056, .056)], [(.088, .088), (.074, .074), (.056, .056)]]
    tube([(.0, 0, .92), (.0, 0, 1.03), (.015, 0, 1.17), (.03, 0, 1.33), (.03, 0, 1.46), (.03, 0, 1.55)], [(.165, .135), (.178, .145), (.172, .142), (.205, .160), (.200, .135), (.11, .10)], 18)
    for b, r in zip(bones, rad):
        tube(b, r)
    V = np.vstack(t.v)
    ob = mesh_obj("TMP_fig", V.tolist(), t.f)
    clean(ob, 1e-7)
    m = ob.modifiers.new("r", "REMESH")
    m.mode, m.voxel_size = "VOXEL", .0185
    m = ob.modifiers.new("s", "SMOOTH")
    m.factor, m.iterations = .5, 5
    apply_all(ob)
    co, no = (np.empty(len(ob.data.vertices) * 3) for _ in range(2))
    ob.data.vertices.foreach_get("co", co)
    ob.data.vertices.foreach_get("normal", no)
    co, no = co.reshape(-1, 3), no.reshape(-1, 3)
    D, best = np.zeros(len(co)), np.full(len(co), 9.0)
    for bi, b in enumerate(bones):                               # 関節に寄る輪じわ
        b = np.array(b)
        L = np.linalg.norm(np.diff(b, axis=0), axis=1)
        for i in range(2):
            a, e = b[i], unit(b[i + 1] - b[i])
            s = np.clip((co - a) @ e, 0, L[i])
            r = co - a - np.outer(s, e)
            d = np.linalg.norm(r, axis=1)
            F = frame(e)
            an = np.arctan2(r @ F[:, 1], r @ F[:, 2])
            g = s + (L[0] if i else 0)
            j = np.exp(-((g - L[0]) / .13) ** 2) + .9 * np.exp(-((g - L.sum() + .02) / .11) ** 2) + .6 * np.exp(-(g / .12) ** 2) + .16
            w = np.sin(g * 58 + 2.9 * np.sin(an + 1.3 * bi) + 1.1 * np.sin(2 * an + 3 * i + 9 * g)) * .5 + .5
            f = .021 * j * (w ** 1.8 - .40) * (.55 + .45 * np.sin(2 * an + 13 * g + 2 * bi))
            hit = d < best
            D[hit], best[hit] = f[hit], d[hit]
    z, an = co[:, 2], np.arctan2(co[:, 1], co[:, 0])
    tor = np.clip((best - .10) / .06, 0, 1) * (z > .95)
    D = D * (1 - tor) + tor * .015 * np.sin(z * 52 + 1.8 * np.sin(2 * an) + np.sin(5 * an)) * (np.exp(-((z - 1.06) / .08) ** 2) + .35)
    ob.data.vertices.foreach_set("co", (co + no * D[:, None]).ravel())
    ob.data.update()
    decimate(ob, 4300 / tris(ob))
    return move(ob, scale=(S, S, S))


@mesh
def Statue():
    """広場の像 4.5 m: 灯を掲げる潜水夫。八角の石段・切石の台座・緑青の銅"""
    k = K("SM_Statue", ao=.8, moss=lambda W: low(0, .55, .5)(W) + .22 * (W[:, 2] > 1.45) * (W[:, 2] < 1.8), grime=lambda W: low(0, 2.0, .35)(W), floor="Stone", wall="Stone", flags=("NoWallRun",))
    r = k.rng
    for j, (R0, R1, z, h) in enumerate(((.60, 1.62, .0, .20), (.50, 1.22, .20, .17))):
        for i in range(8):
            k.arc((0, 0, z + h / 2 + r.uniform(-.002, .002)), Z, X, R0, R1, h, TRIM, 22.5 + i * 45 + .25, 22.5 + (i + 1) * 45 - .25, 1, .016)
    q = math.sqrt(2)
    k.lathe((0, 0, .37), Z, [(0, .66 * q), (.07, .66 * q), (.085, .645 * q), (.12, .60 * q), (.15, .565 * q), (.165, .55 * q)], TRIM, 4)
    for j in range(3):                                           # 切石 3 段、目地を互い違いに
        z = .535 + .315 * j
        a = .53 - .008 * j
        for s in (-1, 1):
            c, sz = ((0, s * a / 2, z + .157), (2 * a, a - .002, .311)) if j % 2 == 0 else ((s * a / 2, 0, z + .157), (a - .002, 2 * a, .311))
            k.box(c, sz, TRIM, .012)
    k.lathe((0, 0, 1.478), Z, [(0, .53 * q), (.02, .545 * q), (.05, .60 * q), (.065, .635 * q), (.125, .640 * q), (.14, .625 * q), (.165, .52 * q)], TRIM, 4)
    k.box((.532, 0, 1.005), (.026, .62, .56), COPPER, .006)       # 銘板 (正面)
    k.box((.540, 0, 1.005), (.022, .555, .495), BRASS, .004, tint=.35)
    emblem(k, (.553, 0, .995), .36, BRASS, .012)
    for y in (-.285, .285):
        for z in (.755, 1.255):
            k.rivet((.545, y, z), X, .012, BRASS)
    for s in (-1, 1):                                            # 両脇の鉄環
        k.box((0, s * .535, 1.10), (.12, .03, .12), IRON, .004)
        k.torus((0, s * .575, 1.03), Y, .085, .013, IRON, 16, 6)
    k.lathe((0, 0, 1.64), Z, [(0, .50), (.03, .505), (.055, .47), (.075, .43)], COPPER, 24)

    S, z0 = 1.40, 1.70
    with k.at((-.02, 0, z0)):
        k.solid(_figure(S), COPPER, 2.0, g=.12)
        with k.at(s=S):
            # 鉛底の靴
            for (x, y, z), yaw in (((-.035, -.175, 0), -8), ((.185, .175, .07), 10)):
                with k.at((x, y, z), yaw):
                    c8 = circ(1, 12)
                    k.loft([np.column_stack([np.full(12, xx), np.sign(c8[:, 0]) * np.abs(c8[:, 0]) ** .6 * w, .032 + h * .5 + np.sign(c8[:, 1]) * np.abs(c8[:, 1]) ** .6 * h * .5]) for xx, w, h in
                            ((-.122, .035, .05), (-.112, .055, .13), (-.05, .066, .155), (.03, .070, .135), (.11, .076, .100), (.185, .070, .082), (.222, .045, .058), (.23, .02, .03))], COPPER)
                    k.prism(rounded([(-.13, -.062), (.04, -.074), (.20, -.080), (.245, -.03), (.245, .03), (.20, .080), (.04, .074), (-.13, .062)], .02, 2), .034, COPPER, (0, 0, .017), X, Y, .004)
                    for xx in (-.02, .06):
                        strap(k, [(xx, -.075, .04), (xx, -.070, .10), (xx, -.03, .158 - xx * .35), (xx, .03, .158 - xx * .35), (xx, .070, .10), (xx, .075, .04)], .026, .006, COPPER, X)
            k.lathe((.185, .175, 0), Z, [(0, .19), (.03, .185), (.055, .165), (.072, .13)], COPPER, 9)             # 左足の下の岩
            # 胴当て (肩金) と兜
            el = lambda rr: [np.column_stack([np.cos(a) * w * .80 + .03, np.sin(a) * w, np.full(24, z)]) for z, w in rr for a in [np.arange(24) * TAU / 24]]
            k.loft(el([(1.415, .205), (1.43, .238), (1.455, .245), (1.500, .225), (1.540, .175), (1.565, .150), (1.60, .148), (1.605, .163), (1.635, .163), (1.64, .148)]), COPPER)
            for i in range(12):
                a = TAU * (i + .5) / 12
                k.nut((math.cos(a) * .233 * .80 + .03, math.sin(a) * .233, 1.462), unit(V3(math.cos(a), math.sin(a), .9)), .011, BRASS)
            HC = V3(.035, 0, 1.765)
            k.lathe(HC, Z, [(-.135, .125), (-.10, .150), (-.05, .168), (0, .172), (.05, .166), (.10, .143), (.14, .105), (.165, .055), (.172, .012)], COPPER, 22)
            for d, rr in ((V3(1, 0, -.04), .068), (V3(.25, 1, .0), .052), (V3(.25, -1, .0), .052), (V3(.62, 0, .80), .042)):
                d = unit(d)
                o = HC + d * .150
                F = frame(d)
                k.lathe(o, d, [(-.01, rr + .014), (.020, rr + .014), (.024, rr + .020), (.034, rr + .020), (.038, rr + .006), (.030, rr - .004), (.018, rr - .006)], COPPER, 16, caps=(False, False))
                k.ends = k.ends[:-2]
                k.cyl(o, o + d * .022, rr, IRON, 14, tint=0, grime=.6)
                for j in (-1, 0, 1):
                    e = math.sqrt(max(rr ** 2 - (j * rr * .5) ** 2, 0))
                    k.beam(o + d * .034 + F[:, 1] * j * rr * .5 - F[:, 2] * e, o + d * .034 + F[:, 1] * j * rr * .5 + F[:, 2] * e, .006, .006, BRASS, 0)
            for s in (-1, 1):                                    # 兜と肩金をつなぐ掛け金、排気弁
                k.box(HC + V3(.03, s * .150, -.135), (.05, .02, .05), BRASS, .004)
            k.cyl(HC + V3(-.02, -.12, .10), HC + V3(-.03, -.175, .145), .022, COPPER, 9, ch=.004)
            k.cyl(HC + V3(-.13, .06, .03), HC + V3(-.205, .085, .045), .022, COPPER, 9)
            hose = [HC + V3(*p) for p in ((-.20, .083, .044), (-.27, .11, .03), (-.31, .12, -.08), (-.29, .10, -.30), (-.235, .05, -.52), (-.215, .02, -.72), (-.27, .06, -1.0), (-.33, .16, -1.30), (-.32, .25, -1.60), (-.22, .40, -1.752), (.10, .46, -1.755))]
            k.pipe(hose, .021, COPPER, 7)
            # 胸の錘・帯・小刀
            k.prism(rounded([(-.085, .07), (.085, .07), (.095, -.01), (.045, -.10), (-.045, -.10), (-.095, -.01)], .018, 2), .035, COPPER, (.200, 0, 1.275), Y, Z, .006)
            for s in (-1, 1):
                strap(k, [(.200, s * .06, 1.33), (.208, s * .085, 1.40), (.185, s * .115, 1.46)], .022, .007, COPPER, Y)
            belt = [V3(math.cos(a) * .158 + .005, math.sin(a) * .190, 1.02 + .012 * math.cos(a)) for a in np.arange(20) * TAU / 20]
            rg = []
            for i, p in enumerate(belt):
                n = unit(V3(p[0] / .158, p[1] / .190, 0))
                rg.append([p + n * a + Z * b for a, b in ((-.012, -.026), (.008, -.026), (.008, .026), (-.012, .026))])
            k.loft(rg, COPPER, closed=True)
            k.box((.172, 0, 1.032), (.012, .070, .062), BRASS, .003)
            with k.at((.035, .197, .955), 0, 0, 6):
                k.box((0, 0, -.06), (.045, .022, .19), COPPER, .006)
                k.cyl((0, 0, .035), (0, 0, .135), .015, COPPER, 8, ch=.004)
            # 右手: 灯の輪を握る。左手: 綱の束
            h = V3(.405, -.340, 1.905)
            k.ball(h, .050, COPPER, 10, 5)
            k.lathe(V3(.35, -.349, 1.835), unit(h - V3(.35, -.349, 1.835)), [(0, .062), (.02, .066), (.035, .058)], COPPER, 12)
            for i in range(4):
                y = -.040 + .026 * i
                k.pipe([h + V3(.010, y, .040), h + V3(.052, y, .024), h + V3(.058, y, -.022), h + V3(.022, y, -.046)], .0155, COPPER, 6)
            k.pipe([h + V3(-.01, .048, .01), h + V3(.035, .062, .0), h + V3(.062, .040, .006)], .0165, COPPER, 6)
            with k.at(h + V3(.038, 0, -.555)):
                lantern_head(k, (0, 0, 0), .60, COPPER, COPPER)
                k.pipe([(0, -.105, .245), (0, -.112, .38), (0, -.075, .505), (0, 0, .548), (0, .075, .505), (0, .112, .38), (0, .105, .245)], .0085, COPPER, 6)
            g = V3(.195, .322, 1.005)
            k.ball(g, .048, COPPER, 10, 5)
            k.lathe(V3(.13, .342, 1.043), unit(g - V3(.13, .342, 1.043)), [(0, .062), (.02, .066), (.035, .058)], COPPER, 12)
            for i in range(4):
                y = -.036 + .024 * i
                k.pipe([g + V3(.030, y, .036), g + V3(.052, y, .0), g + V3(.034, y, -.042), g + V3(-.01, y, -.044)], .0145, COPPER, 6)
            for i, (rr, y) in enumerate(((.112, -.030), (.122, -.006), (.115, .020))):
                k.torus(g + V3(.030, y, -.100 - .004 * i), V3(.12 * (i - 1), 1, 0), rr, .011, COPPER, 18, 5)
            k.pipe([g + V3(.03, .03, -.215), g + V3(.05, .06, -.45), g + V3(.06, .05, -.75), g + V3(.10, -.02, -.94), g + V3(.09, -.20, -.985), g + V3(-.15, -.55, -.985)], .011, COPPER, 5)
    with k.at((.24, -.44, 1.945), 0, -14, 12):                    # 足元の水門ハンドル
        k.handwheel((0, 0, 0), X, .205, COPPER, 6, .017, .042, 18)
    k.meta["light"] = ue_loc(V3(-.02, 0, z0) + (V3(.443, -.34, 1.905 - .43)) * S)
    k.ccyl((0, 0, 0), (0, 0, .20), 1.58, 8).ccyl((0, 0, .2), (0, 0, .37), 1.18, 8).cbox((0, 0, .98), (1.10, 1.10, 1.24)).cbox((0, 0, 1.58), (1.27, 1.27, .16))
    k.cbox((.0, 0, 2.55), (.50, .62, 1.70)).cbox((0, 0, 3.80), (.62, .70, .92)).cbox((.58, -.48, 3.95), (.42, .40, .90))
    return k.hook((.55, -.48, 4.35), (.03, 0, 4.42)).perch((-.45, .45, 1.643), (.95, 0, .37))


# ================================================================ 武具庫
@mesh
def ArmouryRack():
    """幅 2.2・奥行 0.55・高さ 2.15 の銃架。中段に長物 4 挺、上段の革張り掛けに短銃と刃物、下は引き出し"""
    k = K("SM_ArmouryRack", ao=.5, moss=None, grime=low(0, .25, .3), floor="Wood", wall="Wood", flags=("NoWallRun",))
    r = k.rng
    for s in (-1, 1):                                            # 側板 (前縁を繰形に落とす)
        P = [(-.26, 0), (.27, 0), (.27, .66), (.255, .70), (.13, .80), (.10, .88), (.10, 1.62), (.12, 1.70), (.16, 1.76), (.16, 2.04), (.12, 2.08), (-.26, 2.08)]
        k.prism(P, .045, OAK, (0, s * 1.08, 0), X, Z, .006)
        k.box((.0, s * 1.08, .03), (.60, .075, .06), OAK, .008)
    for i in range(12):                                          # 背板 (縦羽目)
        w = 2.11 / 12
        k.beam((-.235 + r.uniform(-.002, .002), -1.055 + w * (i + .5), .06), (-.235, -1.055 + w * (i + .5), 2.06), .018, w - .004, W_TE, .003, up=Y)
    k.box((-.248, 0, 1.05), (.006, 2.10, 1.98), OAK, 0, grime=1, tint=0)
    k.beam((-.05, -1.15, 2.098), (-.05, 1.15, 2.098), .46, .036, OAK, .010)                         # 天板と蛇腹
    k.beam((.15, -1.10, 2.055), (.15, 1.10, 2.055), .05, .05, OAK, .014)
    k.beam((.125, -1.06, 1.885), (.125, 1.06, 1.885), .024, .29, OAK, .005)                          # 幕板に真鍮の印
    emblem(k, (.140, 0, 1.888), .195, BRASS, .010)
    for y in (-.90, -.50, .50, .90):
        k.box((.139, y, 1.888), (.004, .13, .045), BRASS, .001)
        for e in (-.055, .055):
            k.nail((.141, y + e, 1.888), X, .004, BRASS)
    # 引き出し 3 杯
    k.beam((.0, -1.06, .69), (.0, 1.06, .69), .50, .034, OAK, .008)
    k.beam((.0, -1.06, .10), (.0, 1.06, .10), .48, .030, OAK, .004)
    k.box((-.02, 0, .39), (.42, 2.10, .52), OAK, 0, grime=1, tint=0)
    for i, y in enumerate((-.70, 0, .70)):
        out = (.0, .035, .0)[i]
        for j, (z, h) in enumerate(((.545, .22), (.265, .30))):
            o = out if j == 0 else 0
            k.box((.240 + o, y, z), (.024, .672, h), W_TE, .005)
            k.box((.253 + o, y, z), (.008, .56, h - .10), W_TE, .003)
            for e in (-.14, .14) if j else (0,):
                k.pipe([(.255 + o, y + e - .05, z + .02), (.285 + o, y + e - .045, z + .005), (.290 + o, y + e, z - .004), (.285 + o, y + e + .045, z + .005), (.255 + o, y + e + .05, z + .02)], .007, BRASS, 6)
                for q in (-.05, .05):
                    k.lathe((.256 + o, y + e + q, z + .02), X, [(0, .015), (.004, .014), (.008, .006)], BRASS, 8)
            k.box((.258 + o, y, z + h * .33), (.004, .11, .032), BRASS, .001)
    for y in (-.35, .35):
        k.beam((.245, y, .11), (.245, y, .675), .022, .030, OAK, .003, up=Y)
    # 長物: 床尾の受け皿と、革を巻いた銃身受け
    long_ = []
    k.beam((.06, -1.05, .745), (.06, 1.05, .745), .27, .024, OAK, .004)
    k.beam((.195, -1.05, .775), (.195, 1.05, .775), .022, .075, OAK, .005)
    k.beam((-.13, -1.05, 1.36), (-.13, 1.05, 1.36), .19, .040, OAK, .006)
    for i in range(6):
        y = -.92 + .368 * i
        k.beam((-.04, y, 1.36), (.075, y, 1.352), .085, .040, OAK, .012)                            # 銃身受けの歯
        if i < 5:
            c = y + .184
            strap(k, [(.052, c - .097, 1.386), (-.02, c - .094, 1.386), (-.052, c - .05, 1.386), (-.056, c, 1.386), (-.052, c + .05, 1.386), (-.02, c + .094, 1.386), (.052, c + .097, 1.386)], .046, .008, LEATHER, Z)
            for e in (-.093, .093):
                k.box((.075, c, .765), (.20, .010, .018), LEATHER, 0) if e < 0 else None
            k.lathe((.139, c, 1.70), X, [(0, .02)], BRASS, 8) if False else None
            if i != 2:
                long_.append((c, "long"))
    # 上段: 短銃と刃物の鉤 (革張りの木札に真鍮の二又)
    short = []
    k.beam((-.215, -1.05, 1.600), (-.215, 1.05, 1.600), .030, .11, OAK, .006)
    for i in range(6):
        y = -.86 + .344 * i
        k.box((-.190, y, 1.600), (.022, .15, .085), LEATHER, .005)
        for e in (-.035, .035):
            k.pipe([(-.18, y + e, 1.605), (-.10, y + e, 1.600), (-.075, y + e, 1.612), (-.070, y + e, 1.635)], .0065, BRASS, 6)
        short.append(y)
    # 天板の上と中段の隅の小物
    for y, w, m in ((-.86, 6, OCHRE), (-.66, -4, OCHRE), (-.765, 12, None)):
        tin(k, (-.10, y, 2.116 + (0 if m else .092)), (.13, .17, .088), w, OCHRE)
    with k.at((-.07, .58, 2.116), 30):
        ropecoil(k, .135, .010, 4, 3, 12, tail=False)
    k.box((-.06, .92, 2.186), (.24, .22, .14), OAK, .006)
    k.box((-.06, .92, 2.262), (.25, .23, .016), OAK, .004)
    for e in (-1, 1):
        k.box((-.06 + e * .08, .92, 2.19), (.022, .226, .148), IRON, .001)
    k.cbox((.0, 0, .36), (.54, 2.22, .72)).cbox((-.18, 0, 1.40), (.17, 2.20, 1.36)).cbox((-.05, 0, 2.0), (.44, 2.24, .23))
    for s in (-1, 1):
        k.cbox((-.08, s * 1.08, 1.40), (.36, .045, 1.36))
    k.meta["mounts"] = dict(long=[dict(butt=ue_loc((.08, c, .76)), barrel=ue_loc((-.02, c, 1.385)), up=[0, 0, 1]) for c, _ in long_], short=[ue_loc((-.09, y, 1.625)) for y in short])
    return k


@mesh
def ArmouryTable():
    """作業台 2.2 x 0.9 x 0.92。万力・革敷き・弾の盆・油差し・手入れ棒"""
    k = K("SM_ArmouryTable", ao=.45, moss=None, grime=low(0, .3, .35), floor="Wood", wall="Wood", flags=("NoWallRun",))
    r = k.rng
    for i in range(4):                                           # 厚い天板
        x = -.335 + .2235 * i
        k.beam((x, -1.10 + r.uniform(-.004, .004), .885 + r.uniform(-.0012, .0012)), (x, 1.10 + r.uniform(-.004, .004), .885 + r.uniform(-.0012, .0012)), .2205, .070, OAK, .007)
    for s in (-1, 1):
        k.beam((-.448, s * 1.02, .815), (.448, s * 1.02, .815), .10, .070, OAK, .006)
        for x in (-.36, .36):
            k.beam((x, s * .92, 0), (x, s * .92, .84), .095, .095, OAK, .010)
            k.nut((x + .049 * (1 if x > 0 else -1), s * .92, .74), X * (1 if x > 0 else -1), .014)
        k.beam((-.36, s * .92, .16), (.36, s * .92, .16), .06, .09, OAK, .006)
        for x in (-.41, .41):
            k.box((x, s * 1.103, .885), (.05, .006, .05), IRON, .001)
    k.beam((0, -.93, .16), (0, .93, .16), .07, .10, OAK, .006)
    for i in range(4):                                           # 下の棚
        k.beam((-.27 + .18 * i, -.90, .222), (-.27 + .18 * i, .90, .222), .172, .024, PLANK if False else OAK, .003)
    k.beam((.385, -.87, .795), (.385, .87, .795), .022, .15, OAK, .004)
    k.beam((-.385, -.87, .795), (-.385, .87, .795), .022, .15, OAK, .004)
    for i, y in enumerate((-.42, .32)):                          # 引き出し
        o = .0 if i else .055
        k.box((.402 + o, y, .790), (.024, .56, .125), W_TE, .005)
        if o:
            for s in (-1, 1):
                k.box((.37, y + s * .262, .785), (.13, .012, .095), OAK, .001)
            k.box((.37, y, .745), (.13, .52, .010), OAK, 0)
        k.pipe([(.412 + o, y - .06, .800), (.445 + o, y - .052, .785), (.452 + o, y, .778), (.445 + o, y + .052, .785), (.412 + o, y + .06, .800)], .0075, BRASS, 6)
        for q in (-.06, .06):
            k.lathe((.413 + o, y + q, .800), X, [(0, .016), (.005, .014), (.010, .006)], BRASS, 8)
    T = .9202
    # 革の敷物 (端が少し反る)
    k.cloth([[V3(-.24 + .56 * a, -.42 + .86 * b, T + .0035 + .010 * max(0, abs(2 * b - 1) - .86) / .14 * (a > .5)) for b in np.linspace(0, 1, 13)] for a in np.linspace(0, 1, 5)], .005, LEATHER, tile=.4)
    # 万力 (右手前の角)
    with k.at((.30, -.93, T), 0):
        k.lathe((0, 0, 0), Z, [(0, .070), (.014, .070), (.022, .050), (.060, .042)], IRON, 14)
        k.box((-.015, 0, .085), (.15, .075, .060), IRON, .010)
        k.box((-.045, 0, .135), (.050, .125, .075), IRON, .008)
        k.box((.085, 0, .135), (.042, .125, .075), IRON, .008)
        k.box((.085, 0, .085), (.045, .060, .060), IRON, .006)
        for x in (-.018, .062):
            k.box((x, 0, .158), (.008, .118, .030), IRON, .001, tint=.95)
        k.cyl((-.02, 0, .080), (.165, 0, .080), .013, IRON, 10)
        k.cyl((.155, 0, .080), (.185, 0, .080), .020, IRON, 10, ch=.003)
        k.cyl((.171, -.085, .055), (.171, .085, .105), .0065, IRON, 7)
        for s in (-1, 1):
            k.ball((.171, s * .087, .080 + s * .0255), .012, IRON, 7, 3)
    # 弾を立てた盆
    with k.at((-.27, .20, T), 6):
        k.box((0, 0, .016), (.17, .30, .032), OAK, .004)
        for a in range(4):
            for b in range(8):
                if (a, b) in ((3, 6), (3, 7), (2, 7)):
                    continue
                c = V3(-.054 + .036 * a, -.126 + .036 * b, .026)
                k.lathe(c, Z, [(0, .0095), (.040, .0095), (.044, .0075), (.058, .0062), (.064, .002)], BRASS, 7, caps=(False, True))
                k.ends = k.ends[:-2]
    # 平缶・油差し・工具・洗い矢・布・ランプ
    tin(k, (-.31, -.42, T), (.13, .19, .10), 8, OCHRE)
    tin(k, (-.30, -.41, T + .103), (.13, .19, .10), -9, OCHRE)
    tin(k, (-.32, -.66, T), (.11, .15, .075), 20, OCHRE)
    with k.at((-.12, .62, T)):
        k.lathe((0, 0, 0), Z, [(0, .046), (.006, .048), (.040, .046), (.075, .018), (.085, .012), (.105, .010)], BRASS, 12)
        k.pipe([(0, 0, .098), (.012, 0, .125), (.05, 0, .150), (.10, 0, .162)], .0045, BRASS, 6)
        k.pipe([(-.040, 0, .05), (-.075, 0, .055), (-.075, 0, .085), (-.022, 0, .078)], .004, BRASS, 5)
    for i, (x, y, w, L) in enumerate(((.16, .30, 82, .30), (.21, .28, 96, .26), (.02, .02, 88, .62))):
        with k.at((x, y, T + .0125 + .006), w):
            k.cyl((-L * .5, 0, 0), (L * .5, 0, 0), .0042 if i == 2 else .006, IRON if i < 2 else BRASS, 6)
            k.lathe((-L * .5, 0, 0), -X, [(0, .008), (.012, .0115), (.075, .0115), (.09, .006)], OAK, 8)
            if i == 1:
                k.box((L * .5, 0, 0), (.035, .012, .004), IRON, 0)
    k.cloth([[V3(-.02 + .22 * a + .02 * b, -.36 + .20 * b, T + .010 + .006 * (1 + math.sin(9 * a + 5 * b)) + .003 * math.sin(11 * b + 3 * a)) for b in np.linspace(0, 1, 9)] for a in np.linspace(0, 1, 9)], .004, C_RA, g=.5, a=.2)
    lantern_head(k, (-.27, .82, T + .028), .46, BRASS, BRASS)
    k.pipe([(-.27, .82 - .075, T + .22), (-.27, .82 - .10, T + .33), (-.27, .82, T + .43), (-.27, .82 + .10, T + .33), (-.27, .82 + .075, T + .22)], .004, BRASS, 5)
    # 棚の上: 木箱と巻いた帆布
    with k.at((-.02, -.55, .235), 4):
        crate(k, .46, .52, .30, OAK, nb=2, nails=False)
    with k.at((.0, .45, .235), 0):
        k.lathe((0, -.30, .085), Y, [(0, .03), (0, .078), (.008, .085), (.60, .085), (.608, .078), (.608, .03)], C_RA, 12)
        k.lathe((-.16, -.27, .070), Y, [(0, .03), (0, .063), (.008, .070), (.52, .070), (.528, .063), (.528, .03)], C_RA, 12)
        for y in (-.15, .16):
            k.torus((0, y, .085), Y, .0875, .006, LEATHER, 12, 4)
    k.cbox((0, 0, .85), (.90, 2.2, .14))
    k.cbox((0, 0, .39), (.80, 1.95, .78))
    k.meta["mounts"] = dict(mat=ue_loc((.04, 0, T + .008)), size=[56, 86])
    return k.perch((0, .3, T))


@mesh
def AmmoCrate():
    """蝶番 = 箱の奥 (-X) の上縁 = 外形箱の (min x, 0, max z)。ここより外へ何も出さないこと"""
    k = K("SM_AmmoCrate", ao=.3, moss=None, grime=low(0, .10, .35), floor="Wood", wall="Wood", flags=("NoWallRun", "NoHook"))
    sx, sy, h, t = .230, .370, .36, .020
    for s in (-1, 1):
        for z, w in ((.092, .172), (.270, .180)):
            k.beam((s * (sx - t / 2 - .002), -sy, z), (s * (sx - t / 2 - .002), sy, z), t, w - .003, W_TE, .003)
            k.beam((-sx + t + .002, s * (sy - t / 2), z), (sx - t - .002, s * (sy - t / 2), z), t, w - .003, W_TE, .003)
    k.box((0, 0, .015), (2 * sx - .042, 2 * sy - .042, .022), OAK, 0)
    k.box((0, 0, .026), (2 * sx - .042, 2 * sy - .042, .004), OAK, 0, grime=.8, tint=.1)
    for y in (-.25, .25):                                        # 帯鉄 (底から前後へ) と蝶番の座
        k.box((sx + .001, y, .18), (.004, .038, .356), IRON, .001)
        k.box((-sx + .0025, y, .18), (.004, .038, .356), IRON, .001)
        for z in (.05, .19, .31):
            k.nail((sx + .003, y, z), X, .007)
    for y in (-.30, .30):
        k.beam((-sx + .02, y, .004), (sx - .02, y, .004), .05, .014, OAK, .002)
    k.box((sx + .003, 0, .315), (.008, .055, .05), BRASS, .002)
    k.torus((sx + .010, 0, .318), Y, .011, .003, BRASS, 8, 4)
    emblem(k, (sx + .0005, 0, .190), .150, C_RA, .003)
    for s in (-1, 1):
        k.box((0, s * (sy + .010), .245), (.17, .020, .045), OAK, .004)
        k.pipe([(-.055, s * (sy + .010), .240), (-.055, s * (sy + .030), .215), (-.03, s * (sy + .038), .178), (.03, s * (sy + .038), .178), (.055, s * (sy + .030), .215), (.055, s * (sy + .010), .240)], .0065, IRON, 6)
    # 中身: 平缶 3、弾の木枠、巻いた包帯
    for i, y in enumerate((-.285, -.165, -.045)):
        tin(k, (-.095, y, .028), (.175, .108, .235 + .012 * (i == 1)), k.rng.uniform(-2, 2), OCHRE)
        k.pipe([(-.095 - .03, y, .262), (-.095 - .025, y, .285), (-.095 + .025, y, .285), (-.095 + .03, y, .262)], .004, IRON, 5)
    k.box((.105, -.165, .115), (.17, .34, .172), OAK, .004)
    for a in range(4):
        for b in range(8):
            c = V3(.045 + .040 * a, -.305 + .040 * b, .196)
            k.lathe(c, Z, [(0, .0115), (.045, .0115), (.050, .009), (.068, .0078), (.076, .002)], BRASS, 7, caps=(False, True))
            k.ends = k.ends[:-2]
    for i, (x, y, z, q) in enumerate(((-.115, .165, .100, .068), (-.115, .285, .098, .060), (.035, .165, .098, .064), (-.05, .225, .205, .060))):
        k.lathe((x, y, z - .070), Z, [(0, q * .4), (0, q * .9), (.006, q), (.132, q), (.138, q * .9), (.136, q * .4)], C_RA, 12)
        k.lathe((x, y, z - .070), Z, [(.052, q), (.052, q + .003), (.086, q + .003), (.086, q)], OCHRE, 12, caps=(False, False))
        k.ends = k.ends[:-2]
    k.lathe((.150, .185, .028), Z, [(0, .030), (.12, .030), (.135, .014), (.16, .013), (.168, .017), (.180, .015)], BRASS, 10)
    k.lathe((.150, .275, .028), Z, [(0, .030), (.12, .030), (.135, .014), (.16, .013), (.168, .017), (.180, .015)], BRASS, 10)
    k.col.append([V3(a * sx, b * sy, c) for a in (-1, 1) for b in (-1, 1) for c in (0, h)])
    k.meta["hinge"] = ue_loc((-sx, 0, h))
    return k


@mesh
def AmmoCrate_Lid():
    """原点 = 蝶番。閉じた姿勢"""
    k = K("SM_AmmoCrate_Lid", ao=.2, ground=False, moss=None, grime=None, floor="Wood", wall="Wood", flags=("NoWallRun", "NoHook"))
    L, W = .462, .372
    for i in range(3):
        x = .006 + (L - .006) / 3 * (i + .5)
        k.beam((x, -W - .003, .0135), (x, W + .003, .0135), (L - .006) / 3 - .003, .021, W_TE, .004)
    for y in (-.25, .25):
        k.box((L / 2 + .002, y, .0265), (L - .004, .038, .005), IRON, .001)
        k.box((L + .003, y, .008), (.004, .038, .040), IRON, .001)
        k.cyl((.006, y - .030, .012), (.006, y + .030, .012), .0060, IRON, 8)
        for x in (.06, .23, .40):
            k.nail((x, y, .029), Z, .007)
        k.beam((.05, y * .62, -.004), (L - .05, y * .62, -.004), .045, .016, OAK, .002)
    k.box((L + .004, 0, .004), (.006, .046, .046), BRASS, .001)
    k.box((L + .0055, 0, -.030), (.004, .036, .045), BRASS, .001)
    emblem(k, (.231, 0, .0245), .165, C_RA, .003, Z, Y)
    k.cbox((.232, 0, .014), (.464, .75, .030))
    return k


# ================================================================ エンジン補助メッシュ
def _plain(name, V, F, UV, slot, N=None, smooth_=True, col=None):
    """UV と法線を明示した素のメッシュ。N = 頂点法線"""
    me = bpy.data.meshes.new(name)
    me.from_pydata([tuple(map(float, v)) for v in V], [], F)
    me.uv_layers.new(name="UVMap").uv.foreach_set("vector", np.asarray([q for f in UV for q in f], np.float32).ravel())
    me.materials.append(kit_mat(slot))
    c = me.color_attributes.new("Col", "BYTE_COLOR", "POINT")
    c.data.foreach_set("color", np.asarray(col if col is not None else [(1, 0, 0, .7)] * len(V), float).ravel())
    me.color_attributes.active_color = c
    me.polygons.foreach_set("use_smooth", [smooth_] * len(F))
    if N is not None and any(p.normal @ Vector(np.sum([N[i] for i in p.vertices], 0)) <= 0 for p in me.polygons):
        raise ValueError(name + ": 面の裏表と法線が食い違う")
    if N is not None:
        me.normals_split_custom_set_from_vertices([tuple(map(float, n)) for n in N])
    me.update()
    return link(bpy.data.objects.new(name, me))


def _sphere(name, R, nu, nv, slot, inside):
    """経度 u・緯度 v の球。u=0.5 が +X、右 (UE の +Y) へ増える。天頂が画像の上端"""
    V, uv, F, U = [], [], [], []
    for j in range(nv + 1):
        for i in range(nu + 1):
            a, b = TAU * (i / nu - .5), math.pi * j / nv
            V.append((R * math.sin(b) * math.cos(a), -R * math.sin(b) * math.sin(a), R * math.cos(b)))
            uv.append((i / nu, 1 - j / nv))
    for j in range(nv):
        for i in range(nu):
            a, b = j * (nu + 1) + i, (j + 1) * (nu + 1) + i
            q = [a, a + 1, b + 1, b] if j else [a, b + 1, b]
            q = q if j < nv - 1 else [a, a + 1, b]
            F.append(q[::-1] if inside else q)                   # 見える側が表
            U.append([uv[x] for x in F[-1]])
    s = -1 if inside else 1
    return _plain(name, V, F, U, slot, [unit(V3(*p)) * s for p in V])


HELP = {}


def helper(fn):
    HELP["SM_" + fn.__name__] = fn
    return fn


@helper
def FxQuad():
    """1x1 cm、YZ 面、表 = +X。U は UE の +Y、画像の上 = +Z"""
    h = .005
    return _plain("SM_FxQuad", [(0, h, -h), (0, -h, -h), (0, -h, h), (0, h, h)], [(0, 3, 2, 1)], [[(0, 0), (0, 1), (1, 1), (1, 0)]], "MI_IronForged", [(1, 0, 0)] * 4)


@helper
def Cable():
    n, r = 8, .006
    V, F, U, N = [], [], [], []
    for x in (0, 1):
        for i in range(n + 1):
            a = TAU * i / n
            V.append((x, r * math.cos(a), r * math.sin(a)))
            N.append((0, math.cos(a), math.sin(a)))
    for i in range(n):
        F.append((i, i + 1, n + 2 + i, n + 1 + i))
        U.append([(0, i / n), (0, (i + 1) / n), (1, (i + 1) / n), (1, i / n)])
    for x, s in ((0, -1), (1, 1)):
        b = len(V)
        for i in range(n):
            a = TAU * i / n
            V.append((x, r * math.cos(a), r * math.sin(a)))
            N.append((s, 0, 0))
        F.append(tuple(range(b, b + n))[::s])
        U.append([(x + .003 * math.cos(TAU * i / n), .5 + .5 * math.sin(TAU * i / n)) for i in range(n)][::s])
    return _plain("SM_Cable", V, F, U, "MI_RopeSteel", N)


@helper
def Beam():
    ob = box((1.0, .01, .01), (.5, 0, 0), "SM_Beam", kit_mat(IRON))
    uv_box(ob, 1.0, along="X")
    me = ob.data
    c = me.color_attributes.new("Col", "BYTE_COLOR", "POINT")
    c.data.foreach_set("color", [1, 0, 0, .7] * len(me.vertices))
    me.color_attributes.active_color = c
    return ob


@helper
def Orb():
    return _sphere("SM_Orb", .005, 16, 10, IRON, False)


@helper
def ShadeSphere():
    return _sphere("SM_ShadeSphere", .30, 32, 20, IRON, True)


@helper
def SkyDome():
    return _sphere("SM_SkyDome", 1.0, 64, 32, "MI_Sky", True)


def _water(name, xs, ys, foam):
    V, C, F, U = [], [], [], []
    for y in ys:
        for x in xs:
            V.append((x, y, 0))
            C.append((1, 0, foam(x, y), .7))
    n = len(xs)
    for j in range(len(ys) - 1):
        for i in range(n - 1):
            f = (j * n + i, j * n + i + 1, (j + 1) * n + i + 1, (j + 1) * n + i)
            F.append(f)
            U.append([(V[q][0] / 4, V[q][1] / 4) for q in f])
    return _plain(name, V, F, U, WATER, [(0, 0, 1)] * len(V), col=C)


@helper
def WaterPlane_20m():
    g = np.linspace(-10, 10, 11)
    return _water("SM_WaterPlane_20m", g, g, lambda x, y: 0)


@helper
def WaterStrip_18x20():
    """X 方向 20 m・Y 方向 18 m (運河の幅)。岸の 0.6 m に泡の頂点色"""
    ys = [-9, -8.7, -8.3, -7, -5, -3, -1, 1, 3, 5, 7, 8.3, 8.7, 9]
    return _water("SM_WaterStrip_18x20", np.linspace(-10, 10, 11), ys, lambda x, y: (1.0 if abs(y) > 8.9 else .45 if abs(y) > 8.5 else 0))


# ================================================================ プレビュー材質と場面
def premats():
    """kit_mat が知らないスロットを先に作る"""
    tex_mat(IVY, "Ivy", alpha=True)
    m = bpy.data.materials[IVY]
    g = G.__new__(G)
    g.mat, g.t = m, m.node_tree
    p = next(n for n in g.t.nodes if n.type == "BSDF_PRINCIPLED")
    p.inputs["Roughness"].default_value = .55
    p.inputs["Metallic"].default_value = 0
    flat_mat(WATER, (.010, .034, .032), .08)
    flat_mat("MI_RopeSteel", (.30, .30, .29), .38, 1.0)
    flat_mat("MI_Sky", (.4, .55, .8), 1.0)
    for i in range(1, 5):
        m = bpy.data.materials.new(f"MI_Sign_{i:02d}")
        m.use_nodes = True
        g = G.__new__(G)
        g.mat, g.t = m, m.node_tree
        g.t.nodes.clear()
        o, p = g.node("ShaderNodeOutputMaterial"), g.node("ShaderNodeBsdfPrincipled")
        f = TEX / f"T_Sign_{i:02d}.png"
        if f.exists():
            t = g.node("ShaderNodeTexImage", image=bpy.data.images.load(str(f), check_existing=True))
            g.put(p.inputs["Base Color"], t.outputs[0])
        p.inputs["Roughness"].default_value = .55
        g.t.links.new(p.outputs[0], o.inputs[0])


_CACHE, _FAST = {}, []


def get(n):
    """この生成器のメッシュ、無ければ書き出し済み FBX (近所の建物) を持ってくる"""
    n = n if n.startswith("SM_") else "SM_" + n
    if n in _CACHE:
        return _CACHE[n]
    if n in BUILD or n in HELP:
        ob = BUILD[n]().build(16) if n in BUILD else HELP[n]()
    elif _FAST:                                                    # 簡易描画では近所の建物を省く
        return None
    else:
        f = next(iter(sorted(MESH.rglob(n + ".fbx"))), None)
        if f is None:
            return None
        old, om = set(bpy.data.objects), set(bpy.data.materials)
        bpy.ops.import_scene.fbx(filepath=str(f))
        for m in [m for m in bpy.data.materials if m not in om]:
            m.name = "IMP_" + m.name                              # 取り込みが作った白い材質に名前を取られないようにする
        ob = None
        for o in [o for o in bpy.data.objects if o not in old]:
            if o.name.startswith("UCX"):
                bpy.data.objects.remove(o)
            else:
                ob = o
        bake_transform(ob)
        for i, m in enumerate(ob.data.materials):
            b = m.name.split(".")[0].replace("IMP_", "")
            ob.data.materials[i] = flat_mat("CTXM_" + b, (.03, .035, .04) if "Window" in b else (.9, .5, .2), .15, emit=0 if "Window" in b else 1) if b.startswith("MI_Glass") else kit_mat(b)
    ob.hide_render = True
    ob.location = (0, 0, -500)
    _CACHE[n] = ob
    return ob


def put(n, p, yaw=0.0, s=1.0):
    ob = get(n)
    if ob is None:
        return
    o = bpy.data.objects.new(ob.name + "_i", ob.data)
    link(o)
    o.matrix_world = Matrix.Translation(Vector(p)) @ Matrix.Rotation(math.radians(yaw), 4, "Z") @ Matrix.Scale(s, 4)
    return o


def wipe():
    for o in list(bpy.data.objects):
        if o.name.split(".")[0].endswith("_i") or o.name.startswith(("GND", "CTX", "REF")):
            bpy.data.objects.remove(o)


def scene_square():
    GG.ground((-14, 16, -16, 16))
    for n, p, y in (("House_A", (-10.5, -7.6, 0), 0), ("House_B", (-10.5, .3, 0), 0), ("House_C", (-10.5, 7.7, 0), 0), ("House_J", (-10.5, 14.7, 0), 0)):
        put(n, p, y)
    put("Statue", (-1.2, .2, 0), 0)
    put("Stall_A", (.4, -5.0, 0), 35)
    put("Stall_B", (-2.2, 5.0, 0), -25)
    put("LampPost", (3.1, -2.2, 0), 10)
    put("LampPost", (-3.6, -3.6, 0), 40)
    put("Bench", (2.2, 3.6, 0), -50)
    put("Cart", (3.4, 1.0, 0), 205)
    put("Tree_A", (-5.2, 9.2, 0), 0)
    put("Well", (-4.6, 1.8, 0), 20)
    put("Sack", (2.9, -4.3, 0), 0)
    put("Barrel", (2.3, -5.9, 0), 0)
    put("Bush", (-5.6, -1.2, 0), 0)
    return {"square": ((9.6, 2.6, 1.65), (-1.0, -.2, 1.75), 26), "stall": ((3.6, -4.2, 1.65), (.3, -4.95, 1.15), 28), "stallB": ((.9, 3.0, 1.65), (-2.1, 5.0, 1.15), 28), "statue": ((3.3, -1.2, 1.65), (-1.0, .1, 2.9), 30),
            "cart": ((5.6, 2.4, 1.55), (3.2, .9, .72), 30), "lamp": ((4.6, -1.3, 2.9), (3.1, -2.2, 3.35), 38)}


def scene_quay():
    GG.ground((0, 24, -9, 9), 0, "MI_Flagstone") if False else GG.ground((-14, 14, 0, 14))
    GG.slab("CTX_wall", (0, .30, -2.05), (28, .62, 4.0), "MI_StoneAshlar", .5)
    GG.slab("CTX_kerb", (0, .32, .02), (28, .72, .16), TRIM, .2)
    GG.water((-30, 30, -30, .3), -.80)
    put("Boat", (1.2, -1.35, -1.0), 176)
    put("Bollard", (-.9, 1.0, .02), -90)
    put("Bollard", (4.6, 1.0, .02), -60)
    put("CrateStack", (2.4, 3.3, 0), -80)
    put("Barrel", (.75, 3.1, 0), 0)
    put("Barrel", (.15, 3.55, 0), 70)
    put("Crate_B", (-1.6, 3.3, 0), -70)
    put("Crate_A", (-1.55, 3.4, .566), -50)
    put("RopeCoil", (.35, 1.9, 0), 30)
    put("Sack", (3.95, 2.6, 0), -90)
    put("Sandbags", (-3.6, 2.2, 0), -60)
    put("ChainHang_4m", (-.2, 2.4, 4.2), 0)
    put("Railing_2m", (6.5, .7, .1), 90)
    put("Railing_2m", (8.5, .7, .1), 90)
    put("Railing_Post", (9.5, .7, .1), 90)
    put("Crane_Base", (6.2, 7.0, 0), -90)
    put("Warehouse_A", (-4, 20, 0), -90)
    return {"quay": ((-3.0, -2.6, 1.2), (1.3, 1.6, .15), 24), "clutter": ((.2, .6, 1.65), (1.1, 3.3, .62), 28), "boat": ((-1.9, .6, 1.4), (1.6, -1.3, -.6), 26)}


def scene_wall():
    GG.ground((-1, 14, -9, 9))
    GG.slab("CTX_wall", (-.30, 0, 3.4), (.6, 18, 7.4), "MI_PlasterLime_Cream", .1)
    GG.slab("CTX_base", (-.27, 0, .3), (.62, 18, .9), "MI_StoneAshlar", .3)
    put("Ivy_A", (0.005, 6.2, 0))
    put("Ivy_B", (0.005, -7.0, 0))
    put("LampWall", (0, 3.2, 2.7))
    put("SignBracket", (0, 4.25, 3.4))
    put("SignBracket_C", (0, -5.1, 3.4))
    put("SignBracket_D", (0, -.2, 3.5))
    put("Awning", (0, 1.4, 2.75))
    put("FlowerBox", (0, 1.4, 1.25))
    put("Banner", (0, -1.4, 3.7))
    put("PipeRun_4m", (0.03, -2.65, 0))
    put("Valve", (0.03, -3.55, 1.25))
    put("Ladder_3m", (0.03, -4.45, 0))
    put("Laundry", (2.2, 0, 4.7), 0)
    put("Bench", (.55, 3.6, 0))
    return {"wall": ((8.2, 1.2, 1.65), (0, -.2, 2.0), 22), "wallclose": ((2.3, 1.6, 1.65), (.1, 3.1, 2.1), 26), "pipes": ((1.9, -2.6, 1.55), (.0, -3.5, 1.5), 24)}


def scene_armoury():
    GG.slab("CTX_floor", (0, 0, -.1), (9, 9, .2), "MI_WoodPlank")
    GG.slab("CTX_wall", (-1.0, 0, 1.6), (.5, 9, 3.4), BRICK)
    put("ArmouryRack", (-.47, -1.35, 0))
    put("ArmouryTable", (.35, 1.45, 0), 0)
    put("AmmoCrate", (.95, -.25, 0), 20)
    o = put("AmmoCrate_Lid", (0, 0, 0))
    if o:
        o.matrix_world = Matrix.Translation(Vector((.95, -.25, 0))) @ Matrix.Rotation(math.radians(20), 4, "Z") @ Matrix.Translation(Vector((-.23, 0, .36))) @ Matrix.Rotation(math.radians(-105), 4, "Y")
    o = put("AmmoCrate", (1.7, .5, 0), 40)
    o = put("AmmoCrate_Lid", tuple(Matrix.Rotation(math.radians(40), 3, "Z") @ Vector((-.23, 0, .36)) + Vector((1.7, .5, 0))), 40)
    return {"armoury": ((3.4, -.6, 1.65), (-.3, .1, .95), 24), "table": ((1.35, .75, 1.55), (.30, 1.35, .95), 24), "rack": ((1.05, -1.0, 1.65), (-.5, -1.40, 1.25), 24), "ammo": ((1.75, -.62, .95), (.95, -.22, .22), 30)}


def scene_roof():
    GG.ground((-14, 22, -14, 14), -.02)
    GG.slab("CTX_r1", (-3.2, 0, 1.5), (6.0, 8, 3.2), "MI_PlasterLime_Ochre")
    GG.slab("CTX_r2", (9.0, 0, 1.5), (6.0, 8, 3.2), "MI_PlasterLime_Rose")
    GG.slab("CTX_t1", (-3.2, 0, 3.16), (6.3, 8.3, .16), SLATE)
    GG.slab("CTX_t2", (9.0, 0, 3.16), (6.3, 8.3, .16), SLATE)
    put("Plank_7m", (2.9, .8, 3.24), 2)
    put("Chimney_A", (-2.2, -1.8, 3.24), 90)
    put("Chimney_B", (-1.4, 2.9, 3.24), 0)
    put("Weathervane", (-3.6, -.2, 3.36), 0)
    put("Scaffold", (12.9 - 5.0, -5.4, 0), 90)
    put("Stairs_3m", (2.9, -5.6, 0), 180)
    put("Plank_4m", (10.2, .5, 3.24), 75)
    put("Tree_A", (3.0, 7.0, 0), 80)
    put("Bush", (2.0, 4.2, 0), 0)
    put("Ladder_3m", (-.19, -2.6, .1), 0)
    return {"roof": ((-5.4, -3.2, 5.2), (2.0, .6, 3.6), 22), "street": ((3.6, -12.4, 1.65), (4.2, -4.0, 2.0), 22)}


SCENES = {f.__name__[6:]: f for f in (scene_square, scene_quay, scene_wall, scene_armoury, scene_roof)}


def shots(names, only, res, spp, fast, sun=(18, 62)):
    from twlib.shot import _scene
    premats()
    if fast:
        _FAST.append(1)
    lease = GG.Lease()
    for sc in names:
        wipe()
        cams = SCENES[sc]()
        for c, (p, t, lens) in cams.items():
            if only and c not in only:
                continue
            world_sky(sun[0], sun[1] if sc != "quay" else 200, .30 if sc != "armoury" else .55, .9)
            bpy.context.scene.view_settings.exposure = -.1
            camera(p, t, lens, clip=(.02, 800))
            if fast:
                bpy.context.view_layer.update()
                GG.quick(PREVIEW / f"q_{c}.png", res, sun)
            else:
                s = _scene(spp, res)
                s.render.filepath = str(PREVIEW / f"{c}.png")
                with lease:
                    bpy.ops.render.render(write_still=True)
            print("shot", c, flush=True)
    lease.close()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--only", default="")
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--quick", action="store_true")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--scene", default="")
    ap.add_argument("--cam", default="")
    ap.add_argument("--spp", type=int, default=20)
    ap.add_argument("--res", type=int, default=800)
    ap.add_argument("--rays", type=int, default=28)
    a = ap.parse_args()
    reset(1)
    if a.preview or a.quick:
        shots(a.scene.split(",") if a.scene else list(SCENES), [c for c in a.cam.split(",") if c], (a.res, a.res * 5 // 8), a.spp, a.quick)
        return
    premats()
    sel = [s if s.startswith("SM_") else "SM_" + s for s in a.only.split(",") if s]
    kitp = DATA / "kit" / "gen_props.json"
    kit = json.loads(kitp.read_text()) if kitp.exists() else {}
    for n in [*BUILD, *HELP]:
        if sel and not any(n.startswith(s) for s in sel):
            continue
        k = BUILD[n]() if n in BUILD else None
        ob = k.build(a.rays) if k else HELP[n]()
        lo, hi = bounds(ob)
        bm = bmesh.new()
        bm.from_mesh(ob.data)
        op = sum(1 for e in bm.edges if e.is_boundary)
        nm = sum(1 for e in bm.edges if not e.is_manifold and not e.is_boundary)
        dg = sum(1 for f in bm.faces if f.calc_area() < (1e-12 if k else 0))
        bm.free()
        size = [round(v, 3) for v in (hi - lo)]
        print(f"{n:24s} tris {tris(ob):6d} ucx {len(k.col) if k else 0:3d} slots {len(ob.data.materials)} size {size} z {lo.z:.2f}..{hi.z:.2f} open {op} nonman {nm} degen {dg}", flush=True)
        col = [ucx_hull(n, c, j) for j, c in enumerate(k.col)] if k else []
        info = export_fbx(ob, n, col)
        for c in col:
            bpy.data.objects.remove(c)
        meta = dict(k.meta) if k else dict(wall="Metal", floor="Metal", flags=["NoHook", "NoWallRun"], hooks=[], perch=[], helper=True)
        kit[n] = dict(meta, tris=info["tris"], size=info["size_cm"], collision=bool(col))
        if a.check:
            if k:
                GG.check_play(n, k, ob)
                GG.check_fight(n, k)
            r = reimport_check(n)
            q = next(q for q in r if not q["name"].startswith("UCX"))
            d = max(abs(q["size_m"][i] - size[i]) for i in range(3))
            print(f"    reimport {'ok' if d < .002 else 'BAD'} uv={q['uv']} vcol={q['vcol']} ucx={sum(x['name'].startswith('UCX') for x in r)}", flush=True)
        bpy.data.objects.remove(ob)
    write_json("kit/gen_props.json", dict(sorted(kit.items())))
    print("total", len(kit), "meshes", sum(v["tris"] for v in kit.values()), "tris")


if __name__ == "__main__":
    main()
