#!/usr/bin/env python
"""動く仕掛け一式 (昇降機・索道・水車・水門・蒸気口・圧力タンク・起重機・制御盤・鐘・的・滝・フック環)

  python gen_gimmicks.py                 全メッシュを書き出し、JSON を更新
  python gen_gimmicks.py --only LIFT     仕掛け ID またはメッシュ名で絞る
  python gen_gimmicks.py --preview       書き出さずに撮影だけ (静止位置と最大動作位置)
  python gen_gimmicks.py --check         書き出した FBX を読み直して寸法を確かめる
部材は Kit に積み上げる。1 部材 = 1 つの閉じた立体で、UV は部材の長手方向に沿わせる。
"""
import argparse
import json
import math
import sys
import time
import zlib
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from twlib import *  # noqa: F401,F403,E402
import bmesh  # noqa: E402
import bpy  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Quaternion, Vector  # noqa: E402

OAK, PLANK, IRON, RUST, BRASS = "MI_TimberOak", "MI_WoodPlank", "MI_IronForged", "MI_IronRust", "MI_BrassAged"
TEAL, OXIDE, OCHRE, GRAPH = ("MI_SteelPaint_" + c for c in ("Teal", "Oxide", "Ochre", "Graphite"))
ASHLAR, TRIM, ROPE = "MI_StoneAshlar", "MI_StoneTrim", "MI_RopeHemp"
W_OX, W_IV, ENAMEL = "MI_WoodPaint_Oxide", "MI_WoodPaint_Ivory", "MI_PlasterLime_Cream"
PLAIN = "MI_SteelPaint"
MADDER, LEATHER = "MI_CanvasCloth_Madder", "MI_LeatherWorn"
LAMP, LANTERN, GLASS, FALL = "MI_Lamp", "MI_Lantern", "MI_GlassOld", "MI_WaterFall"
TILE = dict(StoneAshlar=4.0, StoneRubble=2.5, StoneTrim=2.0, Flagstone=3.0, TimberOak=2.0, WoodPlank=2.0, WoodPaint=1.5,
            IronForged=1.0, IronRust=1.0, SteelPaint=1.5, BrassAged=1.0, RopeHemp=0.2, CanvasCloth=1.0, LeatherWorn=0.4,
            CopperPatina=2.0, GlassOld=1.0, PlasterLime=3.0)
X, Y, Z = np.eye(3)
R2D = math.degrees


def V3(*a):
    return np.array(a, float)


def unit(v):
    v = np.asarray(v, float)
    return v / max(np.linalg.norm(v), 1e-12)


def frame(d, up=Z):
    """長手 d を X とする直交基底 (列ベクトル: 長手, 横, 上)"""
    x = unit(d)
    u = np.asarray(up, float)
    if abs(x @ unit(u)) > 0.985:
        u = X if abs(x[0]) < 0.9 else Y
    y = unit(np.cross(u, x))
    return np.column_stack([x, y, np.cross(x, y)])


def rect(w, h, c=0.0):
    a, b = w / 2, h / 2
    if c <= 0:
        return np.array([(-a, -b), (a, -b), (a, b), (-a, b)])
    c = min(c, 0.45 * min(w, h))
    return np.array([(-a + c, -b), (a - c, -b), (a, -b + c), (a, b - c), (a - c, b), (-a + c, b), (-a, b - c), (-a, -b + c)])


def circ(r, n, ph=0.0):
    t = np.arange(n) * TAU / n + ph
    return np.column_stack([np.cos(t) * r, np.sin(t) * r])


def inset(P, c):
    P = np.asarray(P, float)
    e = np.roll(P, -1, 0) - P
    e /= np.maximum(np.linalg.norm(e, axis=1, keepdims=True), 1e-9)
    area = 0.5 * np.sum(P[:, 0] * np.roll(P[:, 1], -1) - np.roll(P[:, 0], -1) * P[:, 1])
    s = 1.0 if area > 0 else -1.0
    n = np.column_stack([-e[:, 1], e[:, 0]]) * s
    m = n + np.roll(n, 1, 0)
    k = np.maximum(np.sum(m * m, 1) / 2, 0.35)
    return P + m / k[:, None] * c


class Kit:
    """部材を積んで 1 メッシュにまとめる"""

    def __init__(self, name, ao=0.8, moss=None, grime=None, floor="Metal", wall="Metal", flags=(), ground=True):
        self.name, self.ao = name, ao
        self.rng = np.random.default_rng(zlib.crc32(name.encode()))
        self.v, self.f, self.m, self.uv, self.uv1 = [], [], [], [], []
        self.g, self.b, self.a = [], [], []
        self.nv = 0
        self.mats, self.ends, self.col = [], [], []
        self.moss_fn, self.grime_fn, self.ground = moss, grime, ground
        self.meta = dict(wall=wall, floor=floor, flags=list(flags), hooks=[], perch=[])
        self.two_sided = False
        self.fe, self.ne = [], 0

    # ---------------------------------------------------- 積み上げ
    def loft(self, rings, mat, closed=False, caps=(True, True), grime=0.0, moss=0.0, tint=None, cap_u=None):
        """断面の列を面でつなぐ。closed=True で輪にする。U=進行方向, V=断面の周方向"""
        P = np.asarray(rings, float)
        m, n = P.shape[:2]
        if mat not in self.mats:
            self.mats.append(mat)
        mi = self.mats.index(mat)
        tex = mat[3:].split("_")[0]
        tile = TILE.get(tex, 1.0)
        nxt = np.roll(P, -1, 0) - P
        seg = np.linalg.norm(nxt, axis=2).mean(1)
        u = np.r_[0, np.cumsum(seg)]
        per = np.linalg.norm(np.roll(P, -1, 1) - P, axis=2)
        v = np.r_[0, np.cumsum(per[np.argmax(per.sum(1))])]
        off = self.rng.random(2)
        swap = tex == "WoodPaint"        # 板目が V 方向のセット

        def uvp(a, b):
            q = (a / tile + off[0], b / tile + off[1])
            return (q[1], q[0]) if swap else q

        b0 = self.nv
        f0 = len(self.f)
        self.v.append(P.reshape(-1, 3))
        for i in range(m if closed else m - 1):
            i2 = (i + 1) % m
            for j in range(n):
                j2 = (j + 1) % n
                self.f.append((b0 + i * n + j, b0 + i * n + j2, b0 + i2 * n + j2, b0 + i2 * n + j))
                self.uv += [uvp(u[i], v[j]), uvp(u[i], v[j + 1]), uvp(u[i + 1], v[j + 1]), uvp(u[i + 1], v[j])]
                self.m.append(mi)
        if not closed:
            for side, i in ((0, 0), (1, m - 1)):
                if not caps[side]:
                    continue
                R = P[i]
                e1 = unit(R[1] - R[0]) if cap_u is None else unit(cap_u)
                nn = unit(np.cross(R[1] - R[0], R[n // 2] - R[0]))
                e2 = np.cross(nn, e1)
                idx = range(n) if side else range(n - 1, -1, -1)
                self.f.append(tuple(b0 + i * n + j for j in idx))
                self.uv += [uvp((R[j] - R[0]) @ e1, (R[j] - R[0]) @ e2) for j in idx]
                self.m.append(mi)
            self.ends.append((b0 + np.arange(n), b0 + n + np.arange(n)))
            self.ends.append((b0 + (m - 1) * n + np.arange(n), b0 + (m - 2) * n + np.arange(n)))
        self.fe += [self.ne] * (len(self.f) - f0)
        self.ne += 1
        k = m * n
        W = self.v[-1]
        gg = np.full(k, float(grime)) + (self.grime_fn(W) if self.grime_fn else 0)
        bb = np.full(k, float(moss)) + (self.moss_fn(W) if self.moss_fn else 0)
        self.g.append(np.clip(gg * self.rng.uniform(0.75, 1.25, k), 0, 1))
        self.b.append(np.clip(bb * self.rng.uniform(0.6, 1.3, k), 0, 1))
        self.a.append(np.full(k, self.rng.uniform(0.3, 1.0) if tint is None else tint))
        self.nv += k
        return self

    def beam(self, p0, p1, w, h, mat, ch=0.012, up=Z, n=None, sag=0.0, taper=1.0, jit=0.0, bow=0.0, **k):
        """面取り角材。w=横幅 h=上方向の厚み, sag=中央の垂れ, bow=横の反り"""
        p0, p1 = np.asarray(p0, float), np.asarray(p1, float)
        if jit:
            p0, p1 = p0 + self.rng.normal(0, jit, 3), p1 + self.rng.normal(0, jit, 3)
        L = np.linalg.norm(p1 - p0)
        F = frame(p1 - p0, up)
        n = n or max(1, int(round(L / 2.2))) + (1 if (sag or bow) and L > 1 else 0)
        S = rect(w, h, ch)
        rg = []
        for i in range(n + 1):
            t = i / n
            s = 1 + (taper - 1) * t
            c = p0 + (p1 - p0) * t + F[:, 1] * bow * 4 * t * (1 - t) - F[:, 2] * sag * 4 * t * (1 - t)
            rg.append(c + np.outer(S[:, 0] * s, F[:, 1]) + np.outer(S[:, 1] * s, F[:, 2]))
        return self.loft(rg, mat, **k)

    def box(self, c, s, mat, ch=0.006, rot=None, n=1, **k):
        """箱。いちばん長い辺を木目方向にする"""
        c, s = np.asarray(c, float), np.asarray(s, float)
        M = np.eye(3) if rot is None else rot
        a = int(np.argmax(s))
        o1, o2 = {0: (1, 2), 1: (0, 2), 2: (0, 1)}[a]
        d = M[:, a] * s[a] / 2
        S = rect(s[o1], s[o2], ch)
        rg = [c + d * t + np.outer(S[:, 0], M[:, o1]) + np.outer(S[:, 1], M[:, o2]) for t in np.linspace(-1, 1, n + 1)]
        return self.loft(rg, mat, **k)

    def prism(self, P, t, mat, O=(0, 0, 0), U=X, W=Z, ch=0.0, **k):
        """輪郭 P (U,W 平面) を法線方向へ厚み t だけ押し出す"""
        P = np.asarray(P, float)
        O, U, W = np.asarray(O, float), unit(U), unit(W)
        N = np.cross(U, W)

        def ring(Q, d):
            return O + np.outer(Q[:, 0], U) + np.outer(Q[:, 1], W) + N * d
        if ch > 0:
            Q = inset(P, ch)
            r = [ring(Q, -t / 2), ring(P, -t / 2 + ch), ring(P, t / 2 - ch), ring(Q, t / 2)]
        else:
            r = [ring(P, -t / 2), ring(P, t / 2)]
        return self.loft(r, mat, cap_u=U, **k)

    def cyl(self, p0, p1, r, mat, n=12, r2=None, ch=0.0, **k):
        p0, p1 = np.asarray(p0, float), np.asarray(p1, float)
        L = np.linalg.norm(p1 - p0)
        r2 = r if r2 is None else r2
        pr = [(0, r - ch), (ch, r), (L - ch, r2), (L, r2 - ch)] if ch > 0 else [(0, r), (L, r2)]
        return self.lathe(p0, p1 - p0, pr, mat, n, **k)

    def lathe(self, O, N, prof, mat, n=16, closed=False, ph=None, **k):
        """回転体。prof=[(軸方向, 半径)]"""
        F = frame(N)
        C = circ(1.0, n, math.pi / n if ph is None else ph)
        rg = [np.asarray(O, float) + F[:, 0] * h + np.outer(C[:, 0] * r, F[:, 1]) + np.outer(C[:, 1] * r, F[:, 2]) for h, r in prof]
        return self.loft(rg, mat, closed=closed, **k)

    def pipe(self, path, r, mat, n=8, closed=False, **k):
        """折れ線に沿う丸棒・管・縄"""
        P = [np.asarray(p, float) for p in path]
        m = len(P)
        C = circ(r, n, math.pi / n)
        ref, rg = None, []
        for i, p in enumerate(P):
            a = P[i - 1] if (i or closed) else p
            b = P[(i + 1) % m] if (i < m - 1 or closed) else p
            t = unit(b - a)
            if ref is None:
                F = frame(t)
            else:
                s = unit(np.cross(ref, t))
                F = np.column_stack([t, s, np.cross(t, s)])
            ref = F[:, 2]
            rg.append(p + np.outer(C[:, 0], F[:, 1]) + np.outer(C[:, 1], F[:, 2]))
        return self.loft(rg, mat, closed=closed, **k)

    def arc(self, O, N, ref, r0, r1, t, mat, a0=0.0, a1=360.0, n=24, ch=0.0, **k):
        """扇形の輪板。角度は ref から N まわり (度)"""
        O, N, e1 = np.asarray(O, float), unit(N), unit(ref)
        e2 = np.cross(N, e1)
        full = abs(a1 - a0) >= 359.99
        S = rect(r1 - r0, t, ch)
        A = np.radians(np.linspace(a0, a1, n + 1))
        A = A[:-1] if full else A
        rg = [O + np.outer(S[:, 0] + (r0 + r1) / 2, e1 * math.cos(q) + e2 * math.sin(q)) + np.outer(S[:, 1], N) for q in A]
        return self.loft(rg, mat, closed=full, **k)

    def torus(self, O, N, R, r, mat, n=20, sec=6, **k):
        F = frame(N)
        A = np.arange(n) * TAU / n
        return self.pipe([np.asarray(O, float) + F[:, 1] * R * math.cos(a) + F[:, 2] * R * math.sin(a) for a in A], r, mat, sec,
                         closed=True, **k)

    # ---------------------------------------------------- 金物
    def rivet(self, p, N, r=0.012, mat=IRON, **k):
        F = frame(N)
        p = np.asarray(p, float) - F[:, 0] * r * 0.1
        C = circ(1, 6, self.rng.random())
        rg = [p + F[:, 0] * h + np.outer(C[:, 0] * q, F[:, 1]) + np.outer(C[:, 1] * q, F[:, 2]) for h, q in ((0, r), (r * 0.75, r * 0.72))]
        self.loft(rg, mat, caps=(False, True), **k)
        self.ends = self.ends[:-2]
        return self

    def rivets(self, p0, p1, n, N, r=0.012, mat=IRON, **k):
        for t in ((np.arange(n) + 0.5) / n if n > 1 else [0.5]):
            self.rivet(np.asarray(p0, float) * (1 - t) + np.asarray(p1, float) * t, N, r, mat, **k)
        return self

    def nut(self, p, N, r=0.018, mat=IRON):
        """座金つき六角ナット"""
        F = frame(N)
        p = np.asarray(p, float) - F[:, 0] * r * 0.15
        C, D = circ(1, 6, self.rng.random()), None
        rg = [p + F[:, 0] * h + np.outer(C[:, 0] * q, F[:, 1]) + np.outer(C[:, 1] * q, F[:, 2])
              for h, q in ((0, r * 1.5), (r * 0.35, r * 1.5), (r * 0.36, r), (r * 1.25, r))]
        self.loft(rg, mat, caps=(False, True))
        self.ends = self.ends[:-2]
        return self

    def gear(self, O, N, r, t, teeth, mat, depth=0.03, ref=X):
        N = unit(N)
        e1 = unit(np.asarray(ref, float) - N * (N @ np.asarray(ref, float)))
        P = []
        for i in range(teeth):
            for q, rr in ((-0.30, r - depth), (-0.17, r), (0.17, r), (0.30, r - depth)):
                a = (i + q) * TAU / teeth
                P.append((math.cos(a) * rr, math.sin(a) * rr))
        self.prism(P, t, mat, O, e1, np.cross(N, e1))
        return self

    def handwheel(self, O, N, r, mat, spokes=5, wire=0.014, hub=0.03, n=20, dish=0.0, hubmat=None):
        O, N = np.asarray(O, float), unit(N)
        F = frame(N)
        self.torus(O + N * dish, N, r, wire, mat, n, 6)
        for i in range(spokes):
            a = TAU * i / spokes + 0.3
            d = F[:, 1] * math.cos(a) + F[:, 2] * math.sin(a)
            self.beam(O + d * hub * 0.6, O + N * dish + d * r, wire * 1.7, wire * 1.1, mat, 0.003, up=N)
        self.cyl(O - N * hub * 0.8, O + N * hub * 0.8, hub, hubmat or mat, 12, ch=0.004)
        return self

    def chain(self, p0, p1, L, r, mat=IRON):
        """輪をつないだ鎖。L=1 環の内のり+太さ"""
        p0, p1 = np.asarray(p0, float), np.asarray(p1, float)
        D = np.linalg.norm(p1 - p0)
        n = max(1, int(round((D - 2 * r) / (L - 2 * r))))
        F = frame(p1 - p0)
        for i in range(n):
            c = p0 + (p1 - p0) * ((i + 0.5) / n)
            s = F[:, 1] if i % 2 else F[:, 2]
            a, b = L / 2 - r, L * 0.30
            pts = [c + F[:, 0] * (a - b * 0.8) + s * b, c + F[:, 0] * (a - b * 0.15) + s * b * 0.7, c + F[:, 0] * a,
                   c + F[:, 0] * (a - b * 0.15) - s * b * 0.7, c + F[:, 0] * (a - b * 0.8) - s * b,
                   c - F[:, 0] * (a - b * 0.8) - s * b, c - F[:, 0] * (a - b * 0.15) - s * b * 0.7, c - F[:, 0] * a,
                   c - F[:, 0] * (a - b * 0.15) + s * b * 0.7, c - F[:, 0] * (a - b * 0.8) + s * b]
            self.pipe(pts, r, mat, 5, closed=True)
        return self

    def lantern(self, p, s=1.0):
        """吊り下げ灯 (p = 吊り点)"""
        p = np.asarray(p, float)
        self.torus(p - Z * 0.025 * s, Y, 0.022 * s, 0.005 * s, IRON, 10, 4)
        self.lathe(p - Z * 0.05 * s, -Z, [(0, 0.02 * s), (0.02 * s, 0.05 * s), (0.055 * s, 0.085 * s), (0.065 * s, 0.085 * s)], IRON, 8)
        self.cyl(p - Z * 0.115 * s, p - Z * 0.27 * s, 0.058 * s, LANTERN, 8)
        self.cyl(p - Z * 0.27 * s, p - Z * 0.30 * s, 0.078 * s, IRON, 8)
        for i in range(4):
            a = TAU * (i + 0.5) / 4
            q = p + V3(math.cos(a), math.sin(a), 0) * 0.07 * s
            self.beam(q - Z * 0.11 * s, q - Z * 0.28 * s, 0.009 * s, 0.009 * s, IRON, 0)
        return self

    # ---------------------------------------------------- 衝突とゲーム情報
    def cbox(self, c, s, rot=None):
        M = np.eye(3) if rot is None else rot
        q = [np.asarray(c, float) + M @ (np.array([i, j, k]) * np.asarray(s, float) / 2) for i in (-1, 1) for j in (-1, 1) for k in (-1, 1)]
        self.col.append(q)
        return self

    def cbeam(self, p0, p1, w, h, up=Z):
        p0, p1 = np.asarray(p0, float), np.asarray(p1, float)
        return self.cbox((p0 + p1) / 2, (np.linalg.norm(p1 - p0), w, h), frame(p1 - p0, up))

    def chull(self, pts):
        self.col.append([np.asarray(p, float) for p in pts])
        return self

    def hook(self, *ps):
        self.meta["hooks"] += [ue_loc(p) for p in ps]
        return self

    def perch(self, *ps):
        self.meta["perch"] += [ue_loc(p) for p in ps]
        return self

    # ---------------------------------------------------- 仕上げ
    def build(self, rays=28):
        V = np.vstack(self.v)
        me = bpy.data.meshes.new(self.name)
        me.from_pydata(V.tolist(), [], self.f)
        uv = me.uv_layers.new(name="UVMap")
        uv.uv.foreach_set("vector", np.asarray(self.uv, np.float32).ravel())
        if self.uv1:
            u1 = me.uv_layers.new(name="UVMetres")
            u1.uv.foreach_set("vector", np.asarray(self.uv1, np.float32).ravel())
            me.uv_layers.active_index = 0
        for m in self.mats:
            me.materials.append(kit_mat(m))
        me.polygons.foreach_set("material_index", self.m)
        c = me.color_attributes.new("Col", "BYTE_COLOR", "POINT")
        G, B, A = (np.concatenate(q) for q in (self.g, self.b, self.a))
        c.data.foreach_set("color", np.column_stack([np.ones(len(V)), G, B, A]).ravel())
        ob = link(bpy.data.objects.new(self.name, me))
        if not self.two_sided:
            bm = bmesh.new()
            bm.from_mesh(me)
            bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
            bm.to_mesh(me)
            bm.free()
        smooth(ob, 50)
        if not self.two_sided:
            ao = vertex_ao(ob, dist=self.ao, rays=rays, ground=self.ground, floor=0.22, tint=A)
            for e, nb in self.ends:         # 他の部材に埋まった端が部材全体を暗くしないようにする
                ao[e] = np.maximum(ao[e], np.maximum(0.72 * ao[nb], 0.5))
            col = np.column_stack([ao, G, B, A])
            ob.data.color_attributes["Col"].data.foreach_set("color", col.ravel())
        return ob


# ---------------------------------------------------------------- プレビュー材質
_TINT = {k: v for k, v in json.loads((DATA / "tints.json").read_text()).items() if k.startswith("MI_")}
_FLAT = dict(IronForged=(0.085, 0.080, 0.075), IronRust=(0.20, 0.085, 0.04), BrassAged=(0.42, 0.27, 0.10), RopeHemp=(0.33, 0.24, 0.13),
             CanvasCloth=(0.6, 0.55, 0.45), LeatherWorn=(0.12, 0.06, 0.03), GlassOld=(0.35, 0.40, 0.36), PlasterLime=(0.8, 0.78, 0.72), SteelPaint=(1, 1, 1), WoodPaint=(1, 1, 1),
             Flagstone=(0.3, 0.29, 0.27), Cobble=(0.25, 0.24, 0.22), WoodPlank=(0.3, 0.2, 0.12), TimberOak=(0.25, 0.16, 0.09))


def kit_mat(name):
    """tex_mat に頂点カラー G(汚れ) B(苔) A(個体差) を加えたプレビュー材質"""
    m = bpy.data.materials.get(name)
    if m:
        return m
    if name in (LAMP, LANTERN):
        return flat_mat(name, (1.0, 0.50, 0.16), 0.3, 0, 4.0 if name == LANTERN else 2.5)
    if name == FALL:
        return flat_mat(name, (0.80, 0.88, 0.92), 0.35, 0, 0.15, 0.62)
    tex = name[3:].split("_")[0]
    has = find_tex(f"T_{tex}_BC") is not None
    t = _TINT.get(name, (1, 1, 1))
    if not has:
        t = tuple(a * b for a, b in zip(t, _FLAT.get(tex, (0.4, 0.4, 0.4))))
    m = tex_mat(name, tex, tint=t)
    g = G.__new__(G)
    g.mat, g.t = m, m.node_tree
    p = next(n for n in g.t.nodes if n.type == "BSDF_PRINCIPLED")
    if not has:
        p.inputs["Roughness"].default_value = 0.42 if tex in ("BrassAged", "SteelPaint", "IronForged") else 0.8
        p.inputs["Metallic"].default_value = 1.0 if tex in ("BrassAged", "IronForged") else 0.0
    s = p.inputs["Base Color"].links[0].from_socket if p.inputs["Base Color"].links else None
    c = g.node("ShaderNodeVertexColor", layer_name="Col")
    q = g.node("ShaderNodeSeparateColor")
    g.put(q.inputs[0], c.outputs[0])
    n = g.noise(g.pos(3.0), 1.0, 5.0, 0.6)
    k = g.lerp(0.72, 1.12, c.outputs[1])
    x = g.mix(s, g.mix((0, 0, 0), (1, 1, 1), k), 1.0, "MULTIPLY")
    x = g.mix(x, g.mix(x, (0.30, 0.26, 0.21), 1.0, "MULTIPLY"), g.mul(q.outputs[1], g.ramp(n, 0.25, 0.65)))
    x = g.mix(x, (0.045, 0.060, 0.018), g.ramp(g.mul(q.outputs[2], n), 0.20, 0.42, 0, 0.85))
    g.put(p.inputs["Base Color"], x)
    return m


BUILD, DEVICE = {}, {}


def mesh(fn):
    BUILD["SM_" + fn.__name__] = fn
    return fn


def low(z0, z1, a=1.0):
    """z1 から z0 へ下るほど強くなるマスク"""
    return lambda W: a * np.clip((z1 - W[:, 2]) / (z1 - z0), 0, 1)


# ================================================================ LIFT
# 正面 +X と背面 -X が開いた 3x3 の床。左右 (±Y) の格子柱に沿って走る。原点 = 床の上面の中心
@mesh
def Lift_Car():
    k = Kit("SM_Lift_Car", grime=lambda W: 0.25 + 0.3 * (W[:, 2] < 0.02), floor="Wood")
    r = k.rng
    y = -1.44
    for i in range(12):                                   # 床板 (前後方向)
        w = 0.236 + r.uniform(-0.006, 0.006)
        k.beam((-1.46 + r.uniform(0, 0.012), y + w / 2, -0.03 + r.uniform(-0.004, 0)), (1.46 - r.uniform(0, 0.012), y + w / 2, -0.03),
               w - 0.007, 0.06, OAK, 0.006, n=2, sag=r.uniform(-0.002, 0.003), grime=0.25)
        for x in (-1.2, 0, 1.2):
            k.rivet((x + r.uniform(-0.01, 0.01), y + w * 0.3, 0.0), Z, 0.009)
            k.rivet((x + r.uniform(-0.01, 0.01), y + w * 0.75, 0.0), Z, 0.009)
        y += 0.24
    for s in (-1, 1):                                     # 外周の溝形鋼と縁の山形鋼
        k.box((s * 1.475, 0, -0.105), (0.05, 3.0, 0.20), OCHRE)
        k.box((s * 1.462, 0, 0.004), (0.075, 3.0, 0.010), OCHRE, 0.002)
        k.rivets((s * 1.501, -1.4, -0.15), (s * 1.501, 1.4, -0.15), 9, X * s, 0.013, OCHRE)
        k.box((0, s * 1.475, -0.105), (2.90, 0.05, 0.20), TEAL)
        k.beam((-1.40, s * 0.35, -0.24), (1.40, s * 0.35, -0.24), 0.07, 0.10, TEAL)
    for x in (-1.2, -0.45, 0.45, 1.2):
        k.box((x, 0, -0.125), (0.09, 2.9, 0.13), TEAL)
    # 巻上機 (床下) と歯車
    k.box((0.0, 1.02, -0.34), (0.46, 0.52, 0.28), GRAPH, 0.03)
    k.cyl((0.0, 0.72, -0.34), (0.0, 0.32, -0.34), 0.13, GRAPH, 14, ch=0.02)
    for q in (0.42, 0.50, 0.58, 0.66):
        k.arc((0, q, -0.34), Y, X, 0.12, 0.155, 0.012, GRAPH, n=14)
    k.cyl((0.0, 1.28, -0.34), (0.0, 1.70, -0.34), 0.035, IRON, 10)
    k.gear((0.0, 1.655, -0.34), Y, 0.155, 0.05, 14, IRON, 0.035)
    # 側枠 (溝形の対) と上梁
    for s in (-1, 1):
        for x in (-0.17, 0.17):
            k.beam((x, s * 1.53, -0.30), (x, s * 1.53, 2.74), 0.07, 0.07, TEAL, 0.006, up=X, n=2)
        for z in (-0.18, 0.60, 1.40, 2.20):
            k.box((0, s * 1.568, z), (0.42, 0.012, 0.16), TEAL, 0.002)
            k.rivets((-0.17, s * 1.574, z - 0.05), (0.17, s * 1.574, z - 0.05), 2, Y * s, 0.012)
            k.rivets((-0.17, s * 1.574, z + 0.05), (0.17, s * 1.574, z + 0.05), 2, Y * s, 0.012)
        for x in (-1.42, 1.42):                            # 斜め吊り棒
            k.pipe([(x, s * 1.50, 0.02), (np.sign(x) * 0.20, s * 1.50, 2.50)], 0.014, IRON, 6)
            k.cyl((x * 0.62, s * 1.50, 0.94), (x * 0.575, s * 1.50, 1.04), 0.024, IRON, 6)
            k.nut((x, s * 1.50, 0.012), Z, 0.022)
        for z in (0.16, 2.46):                             # 案内輪
            for x in (-0.055, 0.055):
                k.cyl((x, s * 1.60, z - 0.02), (x, s * 1.60, z + 0.02), 0.05, IRON, 12, ch=0.005)
            k.box((0, s * 1.60, z + 0.035), (0.22, 0.12, 0.02), IRON, 0.003)
            k.box((0, s * 1.60, z - 0.035), (0.22, 0.12, 0.02), IRON, 0.003)
        # 手すり
        for x in (-1.44, -0.80, 0.80, 1.44):
            k.beam((x, s * 1.44, 0), (x, s * 1.44, 1.06), 0.045, 0.045, TEAL, 0.004)
        k.pipe([(-1.44, s * 0.98, 0.0), (-1.44, s * 0.98, 1.00), (-1.44, s * 1.03, 1.06), (-1.44, s * 1.39, 1.06), (-1.39, s * 1.44, 1.06),
                (1.39, s * 1.44, 1.06), (1.44, s * 1.39, 1.06), (1.44, s * 1.03, 1.06), (1.44, s * 0.98, 1.00), (1.44, s * 0.98, 0.0)],
               0.024, OCHRE, 8, grime=0.1)
        for z in (0.36, 0.70):
            k.pipe([(-1.44, s * 0.98, z), (-1.44, s * 1.44, z), (1.44, s * 1.44, z), (1.44, s * 0.98, z)], 0.013, TEAL, 6)
        k.box((0, s * 1.44, 0.07), (2.84, 0.014, 0.13), TEAL, 0.003)
    for x in (-0.09, 0.09):
        k.beam((x, -1.62, 2.80), (x, 1.62, 2.80), 0.05, 0.20, TEAL, 0.006, n=2, sag=0.006)
    for q in (-1.2, -0.6, 0.6, 1.2):
        k.box((0, q, 2.80), (0.14, 0.05, 0.16), IRON, 0.004)
    k.box((0, 0, 2.80), (0.13, 0.16, 0.26), IRON, 0.01)     # フックを掛ける吊り環
    k.torus((0, 0, 2.60), Y, 0.11, 0.020, IRON, 18, 8)
    k.lantern((0.0, 0.95, 2.70), 1.15)
    k.lantern((0.0, -0.95, 2.70), 1.15)
    k.cbox((0, 0, -0.10), (3.0, 3.0, 0.20))
    for s in (-1, 1):
        k.cbox((0, s * 1.45, 0.54), (2.95, 0.06, 1.08))
        k.cbox((0, s * 1.55, 1.75), (0.42, 0.09, 1.95))
        for x in (-1, 1):
            k.cbox((x * 1.44, s * 1.21, 0.54), (0.06, 0.48, 1.08))
    k.cbox((0, 0, 2.80), (0.24, 3.24, 0.21))
    k.cbox((0, 0.95, -0.34), (0.46, 0.80, 0.28))
    k.hook((0, 0, 2.52), (0, 0.9, 2.68), (0, -0.9, 2.68))
    k.perch((0.6, 0.12, 0), (-0.6, 0.12, 0))
    return k


@mesh
def Lift_Mast_5m():
    """案内柱 5 m ぶん (左右 2 本)。z=0,5,10... に積む。原点 = 床の中心軸"""
    k = Kit("SM_Lift_Mast_5m", ao=0.5, moss=lambda W: 0.12 + 0 * W[:, 0], grime=lambda W: 0.25 + 0 * W[:, 0], flags=["Climb"], ground=False)
    for s in (-1, 1):
        yc, h = s * 1.86, 0.15
        cs = [(-h, yc - h), (h, yc - h), (h, yc + h), (-h, yc + h)]
        for x, y in cs:                                   # 四隅の山形鋼
            k.beam((x, y, 0), (x, y, 5), 0.055, 0.055, GRAPH, 0.006, n=2)
        for f in range(4):                                # 綾材
            (x0, y0), (x1, y1) = cs[f], cs[(f + 1) % 4]
            nn = unit((y1 - y0, -(x1 - x0), 0)) * 0.030
            for j in range(8):
                z0, z1 = 0.10 + j * 0.60, 0.10 + (j + 1) * 0.60
                a, b = ((x0, y0), (x1, y1)) if (j + f) % 2 else ((x1, y1), (x0, y0))
                k.beam(V3(*a, z0) + nn, V3(*b, z1) + nn, 0.045, 0.010, GRAPH, 0, up=nn)
        for z in (0.05, 4.95):                            # 継手
            k.box((0, yc, z), (0.42, 0.42, 0.025 if z < 1 else 0.022), GRAPH, 0.004)
            if z < 1:
                for x, y in cs:
                    k.nut((x * 1.22, yc + (y - yc) * 1.22, z + 0.012), Z, 0.018)
        k.box((0, s * 1.672, 2.5), (0.05, 0.05, 5.0), IRON, 0.006)       # 案内レール
        for z in (0.6, 1.9, 3.2, 4.5):
            k.box((0, s * 1.70, z), (0.16, 0.03, 0.10), IRON, 0.003)
    k.box((0.10, 1.695, 2.5), (0.045, 0.03, 5.0), IRON, 0.003)           # ラック
    for i in range(50):
        z = 0.05 + i * 0.1
        k.prism([(-0.022, 0), (0.022, 0), (0.010, 0.030), (-0.010, 0.030)], 0.045, IRON, (0.10, 1.681, z), Z, -Y)
    k.box((0, 2.045, 2.5), (0.05, 0.05, 5.0), IRON, 0.006)               # 釣合おもりの案内
    for y in (1.50, 2.27):                                # 主索と釣合索
        for x in (-0.05, 0.05):
            k.cyl((x, y, 0), (x, y, 5), 0.011, IRON, 6)
    for s in (-1, 1):
        k.cbox((0, s * 1.87, 2.5), (0.38, 0.38, 5.0))
    k.hook((0, 1.86, 4.95), (0, -1.86, 4.95), (0, 1.86, 2.5), (0, -1.86, 2.5))
    return k


@mesh
def Lift_Head():
    """柱の最上部: 滑車と梁。原点 = 柱頭の高さの中心軸"""
    k = Kit("SM_Lift_Head", ground=False, grime=lambda W: 0.25 + 0 * W[:, 0])
    for s in (-1, 1):
        k.box((0, s * 1.86, 0.02), (0.46, 0.46, 0.04), GRAPH, 0.004)
        for x in (-0.16, 0.16):
            k.beam((x, s * 1.86, 0), (x, s * 1.62, 0.50), 0.07, 0.07, TEAL)
    for x in (-0.20, 0.20):
        k.beam((x, -2.15, 0.60), (x, 2.55, 0.60), 0.07, 0.22, TEAL, 0.008, n=2)
        k.rivets((x + np.sign(x) * 0.036, -2.0, 0.60), (x + np.sign(x) * 0.036, 2.4, 0.60), 14, X * np.sign(x), 0.014)
    for y in (-2.0, -0.7, 0.7):
        k.box((0, y, 0.60), (0.34, 0.06, 0.16), IRON, 0.005)
    k.lathe((-0.075, 1.885, 0.72), X, [(0, 0.33), (0.0, 0.40), (0.02, 0.41), (0.055, 0.385), (0.095, 0.385), (0.13, 0.41), (0.15, 0.40), (0.15, 0.33)],
            IRON, 28, closed=True)
    for i in range(6):
        a = TAU * i / 6
        k.beam((0, 1.885, 0.72), (0, 1.885 + 0.35 * math.cos(a), 0.72 + 0.35 * math.sin(a)), 0.06, 0.05, IRON, 0.006, up=X)
    k.cyl((-0.05, 1.885, 0.72), (0.05, 1.885, 0.72), 0.095, IRON, 14, ch=0.008)
    k.cyl((-0.27, 1.885, 0.72), (0.27, 1.885, 0.72), 0.045, IRON, 12, ch=0.005)
    for x in (-0.20, 0.20):
        k.box((x, 1.885, 0.735), (0.09, 0.26, 0.09), BRASS, 0.01)
    for x in (-0.13, 0.12):                                                  # 点検用の歩み板
        k.beam((x, -2.12, 0.735), (x, 1.30, 0.735), 0.235, 0.045, OAK, 0.007, n=2, sag=0.004)
    k.cbox((0, 0.2, 0.60), (0.48, 4.7, 0.24))
    k.cbox((-0.005, -0.41, 0.735), (0.49, 3.42, 0.05))
    k.cbox((0, 1.885, 0.72), (0.2, 0.8, 0.8))
    for s in (-1, 1):
        k.cbox((0, s * 1.80, 0.25), (0.46, 0.5, 0.5))
    k.hook((0, 0, 0.5), (0, -1.4, 0.5)).perch((0.12, -0.6, 0.755))
    return k


@mesh
def Lift_Tie():
    """壁つなぎ。柱の心から -X へ 3.6 m。余りは壁に埋まる"""
    k = Kit("SM_Lift_Tie", ground=False, moss=lambda W: 0.2 + 0 * W[:, 0], grime=lambda W: 0.3 + 0 * W[:, 0])
    for s in (-1, 1):
        y = s * 1.86
        k.beam((-0.12, y, 0), (-3.60, y, 0), 0.09, 0.12, GRAPH, 0.008, n=2)
        k.beam((-0.20, y, 0.95), (-2.6, y, 0.05), 0.06, 0.06, GRAPH)
        k.box((-0.19, y, 0), (0.03, 0.40, 0.26), GRAPH)
        k.box((-0.19, y, 0.95), (0.03, 0.40, 0.16), GRAPH)
        k.box((-3.60, y, 0), (0.05, 0.42, 0.42), IRON, 0.008)
        for a in (-0.14, 0.14):
            for b in (-0.14, 0.14):
                k.nut((-3.57, y + a, b), X, 0.024)
        k.cbox((-1.85, y, 0), (3.5, 0.10, 0.13))
    k.beam((-1.2, -1.86, 0), (-3.3, 1.86, 0), 0.05, 0.05, GRAPH)
    k.beam((-3.3, -1.86, 0.012), (-1.2, 1.86, 0.012), 0.05, 0.045, GRAPH)
    k.hook((-1.9, 1.86, -0.05), (-1.9, -1.86, -0.05))
    return k


@mesh
def Lift_Counter():
    """釣合おもり。原点 = 中心"""
    k = Kit("SM_Lift_Counter", ground=False, grime=lambda W: 0.35 + 0 * W[:, 0])
    z = -0.84
    for i in range(9):
        h = 0.175
        k.box((k.rng.uniform(-0.008, 0.008), 0.02 + k.rng.uniform(-0.004, 0.004), z + h / 2), (0.70, 0.27, h - 0.008), GRAPH if i % 4 else IRON, 0.012)
        z += h
    for x in (-0.37, 0.37):
        k.box((x, 0.02, 0), (0.05, 0.16, 1.94), TEAL)
        for q in (-0.8, 0.8):
            k.box((np.sign(x) * 0.055, -0.185, q), (0.035, 0.09, 0.12), IRON)
    for q in (-0.92, 0.92):
        k.box((0, 0.0, q), (0.81, 0.24, 0.09), TEAL, 0.01)
        k.box((0, -0.15, q * 0.87), (0.20, 0.10, 0.05), IRON)
    for x in (-0.05, 0.05):
        k.cyl((x, 0, 0.95), (x, 0, 1.10), 0.028, IRON, 8, r2=0.016)
        k.nut((x, 0, 0.965), Z, 0.026)
    k.cbox((0, 0, 0), (0.79, 0.30, 1.94))
    k.hook((0, 0, 1.0)).perch((0, 0, 0.97))
    return k


# ================================================================ ZIP
@mesh
def Zip_Post():
    """索道の柱。索は +X へ出る。滑車の上端 (0,0,2.82) が掛け点"""
    k = Kit("SM_Zip_Post", grime=low(0, 1.2, 0.6), moss=low(0, 0.7, 0.5), wall="Wood", floor="Wood")
    for y in (-0.62, 0.62):
        k.beam((-1.75, y, 0.08), (0.75, y, 0.08), 0.18, 0.16, OAK, 0.02, jit=0.006)
    for x in (-1.55, 0.0, 0.58):
        k.beam((x, -0.80, 0.21), (x, 0.80, 0.21), 0.17, 0.13, OAK, 0.016, jit=0.004)
    for s in (-1, 1):
        k.beam((0, s * 0.145, 0.24), (0, s * 0.115, 2.86), 0.13, 0.19, OAK, 0.018, up=X, n=3, bow=0.012 * s)
        k.beam((-1.48, s * 0.55, 0.24), (-0.05, s * 0.19, 2.42), 0.11, 0.13, OAK, 0.014, n=2)
        k.beam((0, s * 0.72, 0.24), (0, s * 0.20, 1.35), 0.10, 0.10, OAK, 0.012, up=X)
        k.beam((0.55, s * 0.16, 0.24), (0.06, s * 0.15, 1.25), 0.09, 0.10, OAK, 0.012)
        for z in (2.42, 1.28):
            k.box((0, s * (0.19 if z < 2 else 0.195), z), (0.24, 0.012, 0.14), IRON, 0.002)
            k.nut((0.05, s * 0.202, z), Y * s, 0.02)
            k.nut((-0.06, s * 0.202, z + 0.02), Y * s, 0.02)
        for x in (-1.55, 0.0, 0.58):
            k.nut((x + 0.03, s * 0.62, 0.275), Z, 0.02)
        k.box((0, s * 0.055, 2.66), (0.28, 0.014, 0.40), IRON, 0.003)
    k.lathe((0, -0.030, 2.66), Y, [(0, 0.10), (0, 0.175), (0.012, 0.178), (0.030, 0.160), (0.048, 0.178), (0.060, 0.175), (0.060, 0.10)], IRON, 24, closed=True)
    k.cyl((0, -0.032, 2.66), (0, 0.032, 2.66), 0.105, BRASS, 16)
    k.cyl((0, -0.23, 2.66), (0, 0.23, 2.66), 0.024, IRON, 10)
    k.cyl((0, 0.20, 2.66), (0, 0.24, 2.66), 0.042, IRON, 6)
    k.cyl((0, -0.20, 2.66), (0, -0.24, 2.66), 0.042, IRON, 6)
    k.box((0, 0, 2.91), (0.30, 0.42, 0.07), OAK, 0.016)
    k.prism([(-0.19, 0), (0.19, 0), (0.17, 0.04), (-0.17, 0.04)], 0.50, IRON, (0, 0, 2.945), X, Z)
    # 後ろの巻胴と控え索
    k.cyl((-1.30, -0.42, 0.52), (-1.30, 0.42, 0.52), 0.10, OAK, 12)
    for y in (-0.40, -0.12, 0.12, 0.40):
        k.cyl((-1.30, y - 0.012, 0.52), (-1.30, y + 0.012, 0.52), 0.17, IRON, 16)
    for i in range(7):
        k.torus((-1.30, -0.082 + i * 0.027, 0.52), Y, 0.108, 0.0135, IRON, 14, 4)
    for y in (-0.52, 0.52):
        k.prism([(-0.20, 0), (0.20, 0), (0.07, 0.34), (-0.07, 0.34)], 0.05, IRON, (-1.30, y, 0.27), X, Z)
    k.cyl((-1.30, -0.62, 0.52), (-1.30, 0.62, 0.52), 0.025, IRON, 8)
    k.gear((-1.30, 0.46, 0.52), Y, 0.16, 0.03, 18, IRON, 0.02)
    k.pipe([(-0.075, 0, 2.795), (-0.30, 0, 2.42), (-1.19, 0.03, 0.55)], 0.011, IRON, 6)
    k.pipe([(0.03, 0, 2.831), (-0.03, 0, 2.831), (-0.08, 0, 2.79)], 0.011, IRON, 6)
    k.lantern((0.0, 0.30, 2.86), 1.0)
    k.beam((0, 0.18, 2.90), (0, 0.36, 2.90), 0.02, 0.02, IRON, 0)
    k.prism([(0, 0), (0.42, -0.05), (0.33, -0.13), (0.44, -0.24), (0, -0.27)], 0.006, MADDER, (-0.02, -0.21, 2.86), unit((-0.75, -0.65, -0.1)), Z)
    k.cbox((0, 0, 1.45), (0.24, 0.40, 2.95))
    k.cbeam((-1.48, 0, 0.3), (-0.05, 0, 2.42), 0.9, 0.14)
    for y in (-0.62, 0.62):
        k.cbox((-0.50, y, 0.08), (2.5, 0.18, 0.16))
    for x in (-1.55, 0.0, 0.58):
        k.cbox((x, 0, 0.20), (0.17, 1.6, 0.15))
    k.cbox((-1.30, 0, 0.50), (0.36, 1.1, 0.46))
    k.hook((0, 0, 2.60)).perch((0.58, 0.45, 0.275))
    return k


@mesh
def Zip_Handle():
    """滑車つき取っ手。原点 = 索との接点 (索は X 方向)、握り棒は 0.36 m 下"""
    k = Kit("SM_Zip_Handle", ground=False, ao=0.12)
    for x in (-0.085, 0.085):
        k.lathe((x, -0.017, 0.042), Y, [(0, 0.012), (0, 0.050), (0.005, 0.052), (0.017, 0.031), (0.029, 0.052), (0.034, 0.050), (0.034, 0.012)],
                BRASS, 24, closed=True)
        k.cyl((x, -0.040, 0.042), (x, 0.040, 0.042), 0.011, IRON, 10)
        for s in (-1, 1):
            k.nut((x, s * 0.028, 0.042), Y * s, 0.013)
    cheek = rounded([(-0.145, 0.085), (0.145, 0.085), (0.150, 0.010), (0.045, -0.075), (0.040, -0.150), (-0.040, -0.150), (-0.045, -0.075), (-0.150, 0.010)],
                    [0.035, 0.035, 0.035, 0.03, 0.01, 0.01, 0.03, 0.035], 4)
    for s in (-1, 1):
        k.prism(cheek, 0.006, OCHRE, (0, s * 0.025, 0), X, Z, 0.0012)
        for x, z in ((0, 0.070), (0, -0.045)):
            k.rivet((x, s * 0.028, z), Y * s, 0.008)
    k.box((0, 0, 0.070), (0.20, 0.044, 0.010), IRON, 0.002)
    k.box((0, 0, -0.045), (0.03, 0.044, 0.03), IRON, 0.002)
    k.box((0, 0, -0.215), (0.050, 0.022, 0.26), IRON, 0.004)
    k.cyl((0, -0.034, -0.125), (0, 0.034, -0.125), 0.010, IRON, 10)
    k.box((0, 0, -0.350), (0.062, 0.070, 0.056), IRON, 0.010)
    k.cyl((0, -0.245, -0.360), (0, 0.245, -0.360), 0.0125, IRON, 12, ch=0.002)
    for s in (-1, 1):
        k.cyl((0, s * 0.040, -0.360), (0, s * 0.225, -0.360), 0.0165, LEATHER, 14, ch=0.003)
        k.cyl((0, s * 0.225, -0.360), (0, s * 0.242, -0.360), 0.023, BRASS, 14, ch=0.004)
        k.pipe([(0, s * 0.216, -0.345), (0, s * 0.16, -0.27), (0, s * 0.03, -0.20)], 0.006, IRON, 6)
    k.meta["hooks"] = []
    return k


# ================================================================ WHEEL
WR0, WR1, NP = 4.78, 6.0, 16


@mesh
def Wheel_Rim():
    """水車の回転部。軸 Y が原点を通る。羽根 16 枚は水平位置で足場になる (奥行 1.2 x 幅 2.1)"""
    rad = lambda W: np.hypot(W[:, 0], W[:, 2])
    k = Kit("SM_Wheel_Rim", ao=0.9, ground=False, floor="Wood", wall="Wood",
            moss=lambda W: 0.60 * np.clip((rad(W) - 3.8) / 1.6, 0, 1), grime=lambda W: 0.25 + 0.2 * (rad(W) > 4.6))
    r = k.rng

    def P(rr, a, y=0.0):
        return V3(rr * math.cos(a), y, rr * math.sin(a))
    for i in range(NP):
        a = TAU * i / NP
        d, t = P(1, a), P(1, a + TAU / 4)
        tl = r.uniform(-0.012, 0.012)
        for j, (ra, w) in enumerate(((4.99, 0.40), (5.40, 0.39), (5.80, 0.38))):    # 羽根板 3 枚
            ya, yb = -1.045 + r.uniform(0, 0.015), 1.045 - r.uniform(0, 0.015)
            if (i, j) in ((3, 2), (10, 2), (13, 1)):                                 # 傷んだ板
                yb -= r.uniform(0.18, 0.42)
            c = d * (ra + r.uniform(-0.004, 0.004)) + t * r.uniform(-0.004, 0.004)
            k.beam(c + Y * ya + t * tl, c + Y * yb - t * tl, w - 0.012, 0.065, OAK, 0.010, up=t, n=1, taper=r.uniform(0.97, 1.0))
        for y in (-0.62, 0.62):                                                      # 羽根を支える腕木
            k.beam(d * 4.62 - t * 0.085 + Y * y, d * 5.94 - t * 0.085 + Y * y, 0.11, 0.10, OAK, 0.012, up=t)
            for q in (5.05, 5.40, 5.80):
                k.rivet(d * q + t * 0.033 + Y * (y + r.uniform(-0.02, 0.02)), t, 0.020)
        k.cbox(d * 5.41, (1.22, 2.12, 0.075), np.column_stack([d, Y, -t]))
    sa = TAU / NP
    for s in (-1, 1):
        for i in range(NP):                                                          # 環材 (側板)
            a0 = R2D(sa * (i + 0.5)) + 0.18
            k.arc((0, s * (1.10 + r.uniform(-0.004, 0.004)), 0), Y, X, WR0 - 0.10 + r.uniform(-0.01, 0.01), 5.40 + r.uniform(-0.014, 0.010), 0.095, OAK,
                  -a0, -a0 - R2D(sa) + 0.36, 3, 0.012)
            m = P(1, sa * (i + 0.5))
            tt = P(1, sa * (i + 0.5) + TAU / 4)
            k.box(m * 5.04 + Y * s * 1.153, (0.44, 0.012, 0.36), IRON, 0.002, rot=np.column_stack([tt, Y, m]))
            for u, w in ((-0.15, 0.11), (-0.15, -0.11), (0.15, 0.11), (0.15, -0.11)):
                k.rivet(m * (5.04 + w) + tt * u + Y * s * 1.159, Y * s, 0.024)
        for i in range(8):                                                           # 輻
            a = TAU * i / 8
            k.beam(P(0.34, a, s * 0.92), P(5.32, a, s * 1.0), 0.17, 0.20, OAK, 0.018, up=Y, n=2, bow=r.uniform(-0.018, 0.018), taper=0.86)
            k.box(P(5.05, a, s * 1.158), (0.42, 0.014, 0.10), IRON, 0.002, rot=np.column_stack([P(1, a), Y, np.cross(P(1, a), Y)]))
            for q in (0.50, 0.68):
                k.nut(P(q, a, s * 1.075), Y * s, 0.024)
            k.arc((0, s * 0.955, 0), Y, X, 2.86, 2.99, 0.09, IRON if i % 2 else OAK, R2D(a) + 0.4, R2D(a) + 44.6, 3)   # 中環
        k.arc((0, s * 1.045, 0), Y, X, 0.30, 0.80, 0.055, IRON, n=20)       # 輻受けの鋳鉄円盤
        k.arc((0, s * 1.09, 0), Y, X, 0.30, 0.44, 0.10, IRON, n=16, ch=0.015)
    for i in range(32):                                                              # 底板 (羽根の付け根をふさぐ胴)
        a = TAU * (i + 0.5) / 32
        k.beam(P(WR0 - 0.06, a, -1.06) , P(WR0 - 0.06, a, 1.06), 0.905 + r.uniform(-0.02, 0.01), 0.05, OAK, 0.008, up=P(1, a), jit=0.004)
    for i in range(8):                                                               # 左右の輻を結ぶ筋交い
        a = TAU * i / 8
        k.beam(P(1.5, a, -0.90), P(3.6, a, 0.92), 0.09, 0.09, OAK, 0.012, up=P(1, a + TAU / 4))
    k.cyl((0, -1.72, 0), (0, 1.72, 0), 0.31, OAK, 16, ch=0.02)
    for y in (-1.66, -1.36, -0.45, 0.0, 0.45, 1.36, 1.66):
        k.arc((0, y, 0), Y, X, 0.30, 0.328, 0.07, IRON, n=16)
    k.cyl((0, -2.10, 0), (0, 2.10, 0), 0.10, IRON, 16, ch=0.01)
    for i in range(NP):
        k.cbox(P(WR0 - 0.06, sa * (i + 0.5)), (0.06, 2.24, 1.86), np.column_stack([P(1, sa * (i + 0.5)), Y, np.cross(P(1, sa * (i + 0.5)), Y)]))
        k.hook(P(5.95, sa * i, 0))
        if i % 8 == 0:
            k.perch(P(5.4, sa * i, 0.3) + Z * 0.035)
    k.chull([V3(0.33 * math.cos(a), y, 0.33 * math.sin(a)) for a in np.arange(8) * TAU / 8 for y in (-1.72, 1.72)])
    return k


@mesh
def Wheel_Frame():
    """軸受けの石脚 2 基。原点 = 水車の軸心。脚は z=-9 まで (水路の底に埋める)"""
    k = Kit("SM_Wheel_Frame", ao=1.4, wall="Stone", floor="Stone",
            moss=lambda W: np.clip((-2.0 - W[:, 2]) / 3.5, 0, 1) * 0.95 + 0.12, grime=lambda W: 0.25 + 0.3 * np.clip((-1 - W[:, 2]) / 6, 0, 1))
    r = k.rng
    for s in (-1, 1):
        z, i = -9.0, 0
        top = -1.02
        while z < top - 0.05:                                    # 切石積み (段ごとに少しずれる)
            h = min(r.uniform(0.52, 0.72), top - z)
            if top - z - h < 0.35:
                h = top - z
            t = (z + 9) / 8
            hw = 1.85 - 0.45 * t
            cut0 = r.uniform(-0.5, 0.5) * hw
            xs = [-hw, cut0, hw] if i % 2 else [-hw, -hw * 0.42 + r.uniform(-.1, .1), hw * 0.38 + r.uniform(-.1, .1), hw]
            for x0, x1 in zip(xs[:-1], xs[1:]):
                k.box(((x0 + x1) / 2, s * (1.80 + r.uniform(-0.012, 0.012)), z + h / 2), (x1 - x0 - 0.012, 0.98 + r.uniform(-0.02, 0.02), h - 0.012), ASHLAR, 0.028)
            k.box((0, s * 1.80, z + h / 2), (2 * hw - 0.08, 0.92, h), TRIM, 0)      # 目地
            z += h
            i += 1
        k.box((0, s * 1.80, -0.90), (3.02, 1.10, 0.24), TRIM, 0.03, n=2)
        k.beam((-1.30, s * 1.80, -0.64), (1.30, s * 1.80, -0.64), 0.46, 0.30, OAK, 0.022, n=2)
        k.beam((-0.80, s * 1.80, -0.36), (0.80, s * 1.80, -0.36), 0.42, 0.26, OAK, 0.022)
        for x in (-0.66, 0.66):
            k.box((x, s * 1.80, -0.42), (0.09, 0.50, 0.86), IRON, 0.004)
            k.nut((x, s * 1.62, 0.01), Z, 0.03)
            k.nut((x, s * 1.98, 0.01), Z, 0.03)
        # 軸受け箱
        k.prism([(-0.42, -0.235), (0.42, -0.235), (0.42, -0.17), (0.24, -0.12), (0.20, 0.0), (-0.20, 0.0), (-0.24, -0.12), (-0.42, -0.17)], 0.34, GRAPH, (0, s * 1.93, 0), X, Z, 0.01)
        cap = [(0.20, 0.004)] + [(0.20 * math.cos(q), 0.03 + 0.17 * math.sin(q)) for q in np.linspace(0.1, math.pi - 0.1, 9)] + [(-0.20, 0.004)]
        k.prism(cap, 0.30, GRAPH, (0, s * 1.93, 0), X, Z, 0.01)
        for x in (-0.32, 0.32):
            k.nut((x, s * 1.93, -0.165), Z, 0.032)
        k.cyl((0, s * 1.93, 0.20), (0, s * 1.93, 0.30), 0.035, BRASS, 10)
        k.lathe((0, s * 1.93, 0.29), Z, [(0, 0.03), (0.0, 0.055), (0.07, 0.055), (0.09, 0.03), (0.10, 0.008)], BRASS, 12)
        k.arc((0, s * 1.755, 0), Y, X, 0.10, 0.135, 0.03, BRASS, n=16)
        k.torus((0.0, s * 2.36, -1.35), X, 0.15, 0.022, IRON, 16, 6)
        k.box((0.0, s * 2.31, -1.20), (0.12, 0.05, 0.14), IRON, 0.008)
        k.cbox((0, s * 1.80, -0.89), (3.0, 1.10, 0.26))
        k.chull([(x * (1.85 if zz < -5 else 1.40), s * y, zz) for x in (-1, 1) for y in (1.31, 2.29) for zz in (-9, -1.02)])
        k.cbox((0, s * 1.80, -0.64), (2.6, 0.46, 0.30))
        k.cbox((0, s * 1.80, -0.36), (1.6, 0.46, 0.26))
        k.cbox((0, s * 1.93, -0.02), (0.84, 0.34, 0.44))
        k.hook((0, s * 2.36, -1.50)).perch((1.1, s * 1.8, -0.49), (-1.1, s * 1.8, -0.49))
    return k


# ================================================================ GATE
GIRD = [0.30, 1.55, 2.95, 4.50, 6.20, 8.05, 10.05, 12.55, 14.75, 17.10, 19.55]     # 下ほど水圧が高いので桁を詰める


def emblem(k, O, s, mat, t=0.05, N=X, U=Y):
    """印: 四角い水門枠の下に三本の波"""
    O, N, U = np.asarray(O, float), unit(N), unit(U)
    W = np.cross(N, U)
    q = lambda u, w: O + U * u * s + W * w * s
    b = 0.10 * s
    for a, c in (((-0.5, 0.0), (-0.5, 0.52)), ((0.5, 0.0), (0.5, 0.52))):
        k.beam(q(*a), q(*c), b, t, mat, 0.006, up=N)
    k.beam(q(-0.55, 0.50), q(0.55, 0.50), b, t * 1.15, mat, 0.006, up=N)
    k.beam(q(-0.5, 0.20), q(0.5, 0.20), b * 0.7, t * 0.8, mat, 0.006, up=N)
    for z in (-0.13, -0.31, -0.49):
        P = [q(u, z + 0.055 * math.sin(u * TAU * 1.5 + 0.5)) for u in np.linspace(-0.55, 0.55, 19)]
        S = rect(b * 0.75, t * 0.8, 0.005)
        rg = []
        for i, p in enumerate(P):
            tt = unit(P[min(i + 1, 18)] - P[max(i - 1, 0)])
            sd = np.cross(N, tt)
            rg.append(p + np.outer(S[:, 0], sd) + np.outer(S[:, 1], N))
        k.loft(rg, mat)


@mesh
def Gate_Leaf():
    """大水門の扉 12x20。原点 = 下端中央, +X = 下流 (街) 側。開くと上へ滑る"""
    k = Kit("SM_Gate_Leaf", ao=0.9, ground=False, floor="Metal", moss=lambda W: 0.75 * np.clip((9 - W[:, 2]) / 9, 0, 1) + 0.12,
            grime=lambda W: 0.35 + 0.35 * np.clip((6 - W[:, 2]) / 6, 0, 1))
    r = k.rng
    k.box((-0.16, 0, 10.0), (0.05, 12.3, 20.0), RUST, 0.01, n=5)                      # 上流側の水密板
    z = 0.0
    while z < 19.98:                                                                   # 横張りの厚板
        h = min(r.uniform(0.27, 0.36), 20.0 - z)
        if 20.0 - z - h < 0.12:
            h = 20.0 - z
        j = r.uniform(-2.6, 2.6)
        for y0, y1 in ((-6.0, j), (j, 6.0)):
            k.beam((-0.07 + r.uniform(-0.010, 0.012), y0 + 0.004, z + h / 2), (-0.07 + r.uniform(-0.010, 0.012), y1 - 0.004, z + h / 2),
                   h - 0.012, 0.13, OAK, 0.012, up=X, n=1)
        z += h
    ys = [-5.86, -3.95, -1.98, 0.0, 1.98, 3.95, 5.86]
    for y in ys:                                                                       # 縦桁
        k.box((0.09, y, 10.0), (0.18, 0.05, 19.96), GRAPH, 0.006, n=4)
        k.box((0.185, y, 10.0), (0.02, 0.20 if abs(y) < 5 else 0.26, 19.96), GRAPH, 0.004, n=4)
    for i, zz in enumerate(GIRD):                                                      # 横桁 (踏み面になる I 形)
        k.box((0.13, 0, zz), (0.28, 12.22, 0.05), OXIDE, 0.006, n=3)
        k.box((0.285, 0, zz - 0.10), (0.03, 12.22, 0.25), OXIDE, 0.006, n=3)
        for y in ys:
            for b in (-0.17, -0.03):
                k.rivet((0.300, y + 0.07 * np.sign(b + 0.1) - (0 if abs(y) < 5 else 0.05 * np.sign(y)), zz + b), X, 0.030, OXIDE)
            if i < len(GIRD) - 1:                                                      # 控え板
                k.prism([(0, 0), (0.25, 0), (0.02, 0.30)], 0.02, GRAPH, (0.0, y + 0.03, zz + 0.025), X, Z)
    for s in (-1, 1):
        k.box((0.05, s * 6.06, 10.0), (0.44, 0.12, 20.0), GRAPH, 0.01, n=4)
        for zz in (1.0, 4.2, 8.0, 12.4, 17.6):                                         # 走行ころ
            k.cyl((0.09, s * 6.12, zz), (0.09, s * 6.34, zz), 0.27, IRON, 18, ch=0.02)
            k.cyl((0.09, s * 6.08, zz), (0.09, s * 6.38, zz), 0.07, BRASS, 10)
        y = s * 3.95                                                                    # 吊り金具とラック棒
        for d in (-0.13, 0.13):
            k.prism([(-0.20, 0), (0.26, 0), (0.12, 0.62), (-0.06, 0.62)], 0.05, IRON, (0.03, y + d, 19.95), X, Z, 0.006)
        k.cyl((0.03, y - 0.22, 20.40), (0.03, y + 0.22, 20.40), 0.07, IRON, 12, ch=0.008)
        k.box((0.03, y, 22.3), (0.16, 0.16, 4.2), IRON, 0.012, n=2)
    k.box((-0.04, 0, 0.09), (0.34, 12.0, 0.20), OAK, 0.03, n=3, moss=0.3)               # 止水材
    k.box((0.05, 0, 20.02), (0.46, 12.20, 0.06), GRAPH, 0.006, n=3)
    k.lathe((0.18, 0, 11.30), X, [(0, 1.02), (0.13, 1.02), (0.15, 1.00), (0.15, 0.90), (0.13, 0.88)], OXIDE, 40)
    for i in range(20):
        a = TAU * i / 20
        k.rivet((0.330, 0.95 * math.cos(a), 11.30 + 0.95 * math.sin(a)), X, 0.022, IRON)
    emblem(k, (0.335, 0, 11.27), 1.05, BRASS)
    k.cbox((-0.08, 0, 10.0), (0.26, 12.24, 20.0))
    for zz in GIRD:
        k.cbox((0.17, 0, zz - 0.10), (0.26, 12.22, 0.25))
        k.hook(*[(0.30, y, zz) for y in (-3.95, 0.0, 3.95)])
    k.perch((0.20, 1.0, GIRD[3] + 0.025), (0.20, 3, GIRD[6] + 0.025), (0.05, 0, 20.05))
    return k


@mesh
def Gate_Frame():
    """大水門の枠。開口 12x20、溝は x -0.30..0.40、原点 = 敷居中央"""
    k = Kit("SM_Gate_Frame", ao=1.2, moss=lambda W: 0.8 * np.clip((6 - W[:, 2]) / 7, 0, 1) + 0.1, grime=lambda W: 0.4 + 0 * W[:, 0])
    for s in (-1, 1):
        k.box((0.66, s * 6.40, 10.0), (0.46, 0.80, 21.6), TEAL, 0.02, n=5)              # 下流側の溝縁
        k.box((-0.56, s * 6.40, 10.0), (0.46, 0.80, 21.6), TEAL, 0.02, n=5)
        k.box((0.05, s * 6.70, 10.0), (0.90, 0.30, 21.6), GRAPH, 0.01, n=5)
        for y in (6.08, 6.72):
            k.box((0.905, s * y, 10.0), (0.03, 0.12, 21.6), TEAL, 0.004, n=3)
            k.rivets((0.92, s * y, 0.3), (0.92, s * y, 20.0), 20, X, 0.028, TEAL)
        k.box((0.434, s * 6.03, 10.0), (0.03, 0.05, 20.4), BRASS, 0.004, n=2)            # 摺動面
        for z in (0.6, 5.0, 10.0, 15.0):
            k.box((0.93, s * 6.40, z), (0.04, 0.84, 0.34), TEAL, 0.006)
            for y in (6.10, 6.30, 6.50, 6.70):
                k.nut((0.95, s * y, z), X, 0.030)
        k.cbox((0.66, s * 6.40, 9.7), (0.52, 0.80, 21.4))
        k.cbox((-0.45, s * 6.40, 9.7), (0.70, 0.84, 21.4))
    for x in (0.68, -0.56):                                                              # 上梁 (扉は間を抜ける)
        k.box((x, 0, 20.48), (0.49, 13.66, 0.94), TEAL, 0.02, n=4)
        k.cbox((x, 0, 20.48), (0.46, 13.7, 0.94))
    for z in (20.08, 20.88):
        k.box((0.925, 0, z), (0.05, 13.7, 0.14), TEAL, 0.006, n=3)
        k.rivets((0.95, -6.7, z), (0.95, 6.7, z), 24, X, 0.026, TEAL)
    k.cyl((1.16, -4.6, 20.48), (1.16, 4.6, 20.48), 0.055, IRON, 12)                      # 連動軸と歯車箱
    for y in (-3.95, 3.95):
        k.box((1.10, y, 20.48), (0.42, 0.66, 0.66), GRAPH, 0.05)
        k.cyl((1.31, y, 20.48), (1.37, y, 20.48), 0.24, GRAPH, 18, ch=0.015)
        for i in range(6):
            a = TAU * i / 6
            k.nut((1.37, y + 0.19 * math.cos(a), 20.48 + 0.19 * math.sin(a)), X, 0.018)
        k.handwheel((1.46, y, 20.48), X, 0.34, OXIDE, 6, 0.022, 0.05, 22)
    for y in (-4.6, -1.5, 1.5, 4.6):
        k.box((1.05, y, 20.42), (0.30, 0.12, 0.24), IRON, 0.012)
    for x0, z1, w, m in ((0.10, 0.0, 1.86, TRIM), (1.45, -0.18, 0.90, TRIM)):            # 石の敷居と水切り
        y = -6.05
        while y < 6.0:
            L = min(k.rng.uniform(1.3, 1.9), 6.05 - y)
            if 6.05 - y - L < 0.6:
                L = 6.05 - y
            k.box((x0 + k.rng.uniform(-0.01, 0.01), y + L / 2, z1 - 0.40), (w, L - 0.012, 0.80), m, 0.03, moss=0.4)
            y += L
    k.box((0.05, 0, 0.0), (0.40, 12.0, 0.03), IRON, 0.004, n=2)
    k.cbox((0.10, 0, -0.40), (1.86, 12.2, 0.80))
    k.cbox((1.45, 0, -0.58), (0.90, 12.2, 0.80))
    k.hook((0.9, 0, 20.0), (0.9, -3, 20.0), (0.9, 3, 20.0), (0.95, 6.4, 10), (0.95, -6.4, 10)).perch((0.68, 0, 20.95), (1.4, 0, -0.18))
    return k


@mesh
def Sluice_Leaf():
    """運河の小水門の扉 6x4。原点 = 下端中央"""
    k = Kit("SM_Sluice_Leaf", ao=0.6, ground=False, floor="Wood", moss=low(0, 3.2, 0.9), grime=lambda W: 0.35 + 0 * W[:, 0])
    r = k.rng
    y = -3.0
    while y < 2.99:
        w = min(r.uniform(0.24, 0.33), 3.0 - y)
        if 3.0 - y - w < 0.12:
            w = 3.0 - y
        t = r.uniform(-0.025, 0.02)
        k.beam((-0.05 + r.uniform(-.006, .006), y + w / 2, 0.02), (-0.05 + r.uniform(-.006, .006), y + w / 2, 4.0 + t), w - 0.010, 0.10, OAK, 0.010, up=X, n=2)
        y += w
    for z in (0.35, 1.45, 2.65, 3.70):
        k.beam((0.07, -3.02, z), (0.07, 3.02, z), 0.15, 0.24, OAK, 0.02, up=Z, n=2, sag=r.uniform(0, 0.012))
        for q in (-2.6, -1.6, -0.55, 0.55, 1.6, 2.6):
            k.nut((0.148, q + r.uniform(-.03, .03), z + 0.04), X, 0.022)
    for s in (-1, 1):
        k.beam((0.15, s * 2.55, 0.45), (0.15, s * 0.35, 3.55), 0.10, 0.014, IRON, 0, up=X)
        k.box((0.16, s * 1.60, 2.0), (0.018, 0.14, 3.95), IRON, 0.003)
        k.box((0.215, s * 1.60, 4.35), (0.10, 0.10, 8.3), IRON, 0.008, n=3)               # ラック棒 (床桁に固定)
        for i in range(64):
            z = 1.0 + i * 0.115
            k.prism([(-0.030, 0), (0.030, 0), (0.014, 0.038), (-0.014, 0.038)], 0.09, IRON, (0.265, s * 1.60, z), Z, X)
        for z in (0.35, 1.45, 2.65, 3.70):
            k.box((0.20, s * 1.60, z), (0.12, 0.30, 0.06), IRON, 0.004)
    k.beam((-0.02, -3.0, 4.04), (-0.02, 3.0, 4.04), 0.24, 0.10, OAK, 0.02, n=2, sag=-0.01)
    k.cbox((0.02, 0, 2.04), (0.26, 6.04, 4.08))
    for s in (-1, 1):
        k.cbox((0.22, s * 1.6, 6.3), (0.14, 0.12, 4.4))
    k.hook((0.1, 0, 4.05), (0.22, 1.6, 8.45), (0.22, -1.6, 8.45)).perch((0, 0, 4.09), (0, 2.2, 4.09), (0, -2.2, 4.09))
    return k


@mesh
def Sluice_Frame():
    """小水門の枠。全幅 6.5 (2 連で水路 13 m をふさぐ)。z=0 が川底、z=7.0 が渡り板 (=街路面)"""
    k = Kit("SM_Sluice_Frame", ao=1.1, wall="Wood", floor="Wood", moss=low(0, 4.5, 0.95), grime=lambda W: 0.35 + 0 * W[:, 0])
    r = k.rng
    for s in (-1, 1):
        y = s * 3.12
        k.beam((0.37, y, -1.0), (0.37, y, 8.55), 0.26, 0.26, OAK, 0.024, up=X, n=4, bow=0.01 * s)
        k.beam((-0.34, y, -1.0), (-0.34, y, 8.55), 0.26, 0.26, OAK, 0.024, up=X, n=4)
        k.box((0.02, s * 3.20, 3.6), (0.50, 0.09, 9.2), OAK, 0.01, n=3)
        k.beam((2.55, y, -0.2), (0.48, y, 4.6), 0.22, 0.24, OAK, 0.022, n=2)
        k.beam((-2.2, y, -0.2), (-0.46, y, 3.4), 0.20, 0.22, OAK, 0.022, n=2)
        for z in (1.2, 3.7, 6.2, 8.2):
            for x in (0.50, -0.47):
                k.box((x, y, z), (0.014, 0.25, 0.10), IRON, 0.002)
                k.nut((x + (0.007 if x > 0 else -0.007), y, z), X * np.sign(x), 0.022)
        k.box((0.245, s * 2.985, 3.4), (0.014, 0.03, 8.4), IRON, 0.002)
        k.beam((0.45, y, 6.10), (1.52, y, 6.80), 0.14, 0.16, OAK, 0.016)                 # 渡り板の持ち送り
        k.beam((0.40, y, 6.86), (1.62, y, 6.86), 0.16, 0.16, OAK, 0.016)
        k.cbeam((0.37, y, -1.0), (0.37, y, 8.55), 0.26, 0.26, X)
        k.cbox((-0.13, s * 3.16, 3.78), (0.70, 0.20, 9.55))
        k.cbeam((2.55, y, -0.2), (0.48, y, 4.6), 0.22, 0.24)
        k.cbeam((-2.2, y, -0.2), (-0.46, y, 3.4), 0.20, 0.22)
    for x in (0.37, -0.34):
        k.beam((x, -3.235, 8.42), (x, 3.235, 8.42), 0.275, 0.30, OAK, 0.024, n=3, sag=0.015)
    k.cbox((0.37, 0, 8.42), (0.26, 6.5, 0.30))
    k.cbox((-0.34, 0, 8.42), (0.26, 6.5, 0.30))
    k.box((0.10, 0, -0.22), (0.95, 6.47, 0.44), OAK, 0.03, n=2, moss=0.3)
    k.box((1.55, 0, -0.45), (2.0, 6.5, 0.70), TRIM, 0.04, n=2, moss=0.3)
    k.cbox((0.85, 0, -0.4), (2.9, 6.5, 0.72))
    x = 0.535
    for i in range(4):                                                                   # 渡り板
        w = 0.262 + r.uniform(-0.006, 0.004)
        k.beam((x + w / 2, -3.25 + r.uniform(0, .02), 6.972 + r.uniform(-.004, .002)), (x + w / 2, 3.25 - r.uniform(0, .02), 6.972), w - 0.008, 0.055, OAK, 0.008,
               n=3, sag=r.uniform(0.004, 0.014), grime=0.2)
        x += 0.265
    for q in (-1.6, 0, 1.6):
        k.beam((0.48, q, 6.88), (1.60, q, 6.88), 0.12, 0.13, OAK, 0.012)
        k.beam((0.50, q, 6.30), (1.40, q, 6.82), 0.022, 0.022, IRON, 0)
    k.cbox((1.06, 0, 6.90), (1.12, 6.5, 0.20))
    for q in (-3.10, -1.55, 0.0, 1.55, 3.10):                                             # 手すり
        k.beam((1.54, q, 6.80), (1.54, q, 8.05), 0.08, 0.08, OAK, 0.010, jit=0.004)
    k.beam((1.54, -3.24, 8.05), (1.54, 3.24, 8.05), 0.12, 0.07, OAK, 0.014, n=3, sag=0.02)
    k.beam((1.54, -3.24, 7.52), (1.54, 3.24, 7.52), 0.035, 0.09, OAK, 0.008, n=2, sag=0.01)
    k.cbox((1.54, 0, 7.54), (0.10, 6.5, 1.08))
    k.cyl((0.50, -2.7, 7.90), (0.50, 2.7, 7.90), 0.035, IRON, 10)                         # 巻上げ軸
    for s in (-1, 1):
        k.gear((0.42, s * 1.60, 7.90), Y, 0.155, 0.09, 12, IRON, 0.035)
        k.beam((0.42, s * 1.42, 7.90), (0.40, s * 1.42, 8.40), 0.10, 0.06, IRON, 0.006, up=X)
        k.beam((0.42, s * 1.78, 7.90), (0.40, s * 1.78, 8.40), 0.10, 0.06, IRON, 0.006, up=X)
        k.beam((0.46, s * 2.62, 7.90), (0.40, s * 2.62, 8.40), 0.10, 0.06, IRON, 0.006, up=X)
    k.gear((0.50, 0.30, 7.90), Y, 0.26, 0.05, 28, IRON, 0.025)
    k.gear((0.78, 0.30, 7.77), Y, 0.075, 0.07, 9, IRON, 0.022)
    k.cyl((0.78, -0.05, 7.77), (0.78, 0.42, 7.77), 0.022, IRON, 8)
    k.box((0.64, 0.10, 7.86), (0.44, 0.05, 0.30), GRAPH, 0.01)
    k.box((0.44, 0.10, 8.14), (0.10, 0.05, 0.40), GRAPH, 0.008)
    k.handwheel((0.78, -0.10, 7.77), Y, 0.27, OXIDE, 5, 0.017, 0.04, 20)
    k.cbox((0.60, 0.15, 7.86), (0.55, 0.5, 0.5))
    k.hook((0.37, 0, 8.25), (0.37, 2.4, 8.25), (0.37, -2.4, 8.25)).perch((1.0, 1.5, 7.0), (1.0, -1.5, 7.0), (0.37, 1.0, 8.56))
    return k


# ================================================================ VENT
@mesh
def Vent_Base():
    """蒸気の噴き出し口 1.6 角。石の縁に鋳鉄の格子。地面より上だけで成り立つ (高さ 0.17)"""
    k = Kit("SM_Vent_Base", ao=0.35, grime=lambda W: 0.35 + 0.3 * (np.hypot(W[:, 0], W[:, 1]) < 0.5), moss=lambda W: 0.25 * (np.abs(W[:, :2]).max(1) > 0.8))
    r = k.rng
    for i in range(4):                                                                     # 斜めの石縁 (人が蹴つまずかない勾配)
        a = i * TAU / 4
        u, n = V3(-math.sin(a), math.cos(a), 0), V3(math.cos(a), math.sin(a), 0)
        cuts = [-0.96, r.uniform(-0.45, 0.45), 0.96]
        for q0, q1 in zip(cuts[:-1], cuts[1:]):
            tw = r.uniform(-0.006, 0.006)
            S = [(0.965, -0.10), (0.955, 0.035), (0.80, 0.128 + tw), (0.70, 0.128 + tw), (0.70, -0.10)]
            m0, m1 = q0 + 0.005, q1 - 0.005
            rg = []
            for q in (m0, m1):
                rg.append([n * x + u * (q if abs(q) < 0.9 else np.sign(q) * x) + Z * z for x, z in S])
            k.loft(rg, TRIM, grime=0.15)
    for s in (-1, 1):                                                                       # 鋳鉄枠
        k.box((s * 0.725, 0, 0.130), (0.09, 1.54, 0.036), IRON, 0.006)
        k.box((0, s * 0.725, 0.130), (1.36, 0.09, 0.036), IRON, 0.006)
        for q in (-0.62, 0.62):
            k.nut((s * 0.725, q, 0.147), Z, 0.017)
            k.nut((q, s * 0.725, 0.147), Z, 0.017)
    k.box((0, 0, 0.012), (1.42, 1.42, 0.02), RUST, 0)
    for i in range(17):                                                                     # 格子
        y = -0.64 + i * 0.08
        w = math.sqrt(max(0.0, 0.33 ** 2 - y * y))
        for x0, x1 in (((-0.69, -w), (w, 0.69)) if w > 0.05 else ((-0.69, 0.69),)):
            k.box(((x0 + x1) / 2, y, 0.108), (x1 - x0, 0.020, 0.062), IRON, 0.004)
    for q in (-0.46, 0.46):
        k.box((q, 0, 0.098), (0.026, 1.38, 0.04), IRON, 0.003)
    k.lathe((0, 0, 0.015), Z, [(0, 0.34), (0.13, 0.355), (0.150, 0.345), (0.150, 0.30), (0.10, 0.27), (0, 0.27)], IRON, 28, closed=True)
    k.lathe((0, 0, 0.012), Z, [(0, 0.24), (0.05, 0.22), (0.115, 0.145), (0.150, 0.14), (0.155, 0.125), (0.150, 0.108), (0.05, 0.10), (0, 0.10)], BRASS, 24, closed=True)
    for i in range(8):
        a = TAU * (i + 0.5) / 8
        d = V3(math.cos(a), math.sin(a), 0)
        k.beam(d * 0.13 + Z * 0.085, d * 0.31 + Z * 0.10, 0.018, 0.05, IRON, 0.003)
        k.nut(d * 0.325 + Z * 0.164, Z, 0.013)
    for s in (-1, 1):                                                                       # 目印の黄色い角
        for q in (-1, 1):
            k.prism([(0, 0), (0.20, 0), (0, 0.20)], 0.006, OCHRE, (s * 0.765, q * 0.765, 0.1505), X * -s, Y * -q)
    k.chull([(x * a, y * a, z) for a, z in ((0.96, -0.05), (0.96, 0.03), (0.78, 0.145)) for x in (-1, 1) for y in (-1, 1)])
    return k


# ================================================================ TANK
def _skid(k):
    r = k.rng
    for y in (-0.36, 0.36):
        k.prism([(-0.66, 0.05), (-0.58, 0.0), (0.58, 0.0), (0.66, 0.05), (0.66, 0.12), (-0.66, 0.12)], 0.09, GRAPH, (0, y, 0), X, Z, 0.006)
        for x in (-0.60, 0.60):
            k.torus((x, y, 0.15), Y, 0.045, 0.012, IRON, 12, 5)
    for x in (-0.42, 0.0, 0.42):
        k.beam((x, -0.46, 0.155), (x, 0.46, 0.155), 0.12, 0.07, OAK, 0.012, jit=0.004)
        for y in (-0.36, 0.36):
            k.nut((x + r.uniform(-.02, .02), y, 0.19), Z, 0.014)
    k.arc((0, 0, 0.225), Z, X, 0.34, 0.45, 0.07, GRAPH, n=24, ch=0.008)
    for i in range(4):
        a = TAU * (i + 0.5) / 4
        d = V3(math.cos(a), math.sin(a), 0)
        k.box(d * 0.47 + Z * 0.23, (0.05, 0.10, 0.12), GRAPH, 0.006, rot=np.column_stack([d, np.cross(Z, d), Z]))
        k.nut(d * 0.485 + Z * 0.20, d, 0.013)


def _shell_fittings(k, z, R):
    k.arc((0, 0, z), Z, X, R - 0.004, R + 0.012, 0.075, OXIDE, n=28, ch=0.004)
    for i in range(18):
        a = TAU * i / 18
        d = V3(math.cos(a), math.sin(a), 0)
        k.rivet(d * (R + 0.012) + Z * z, d, 0.011, OXIDE)


@mesh
def Tank():
    """赤い圧力タンク (橇つき, 高さ 1.7)。撃つと破裂する"""
    k = Kit("SM_Tank", ao=0.4, grime=low(0, 0.7, 0.6), moss=low(0, 0.35, 0.4))
    _skid(k)
    R = 0.40
    prof = [(0.24, 0.10), (0.245, 0.24), (0.275, 0.33), (0.33, 0.385), (0.40, R)] + [(1.18, R)] + \
           [(1.18 + 0.20 * math.sin(q), R * math.cos(q) ** 0.8) for q in np.linspace(0.25, 1.35, 6)] + [(1.385, 0.05)]
    k.lathe((0, 0, 0), Z, prof, OXIDE, 32)
    for z in (0.42, 0.80, 1.16):
        _shell_fittings(k, z, R)
    k.arc((0, 0, 0.98), Z, X, R - 0.004, R + 0.004, 0.12, OCHRE, n=32, ch=0.002)                  # 危険帯
    k.box((R + 0.008, 0, 0.62), (0.014, 0.20, 0.13), BRASS, 0.004)
    for y in (-0.085, 0.085):
        for z in (0.57, 0.67):
            k.rivet((R + 0.014, y, z), X, 0.006, IRON)
    for i in range(3):
        k.box((R + 0.0155, 0, 0.655 - i * 0.032), (0.003, 0.13 - 0.02 * i, 0.008), GRAPH, 0)
    k.lathe((0, 0, 1.36), Z, [(0, 0.09), (0.05, 0.09), (0.052, 0.12), (0.085, 0.12), (0.087, 0.05), (0.14, 0.045), (0.145, 0.03)], IRON, 18)      # 頭部の弁
    for i in range(6):
        a = TAU * i / 6
        k.nut((0.103 * math.cos(a), 0.103 * math.sin(a), 1.443), Z, 0.010)
    k.cyl((0, 0, 1.49), (0, 0, 1.60), 0.014, BRASS, 8)
    k.handwheel((0, 0, 1.60), Z, 0.095, IRON, 4, 0.010, 0.020, 18, hubmat=BRASS)
    k.cyl((0.0, 0.03, 1.47), (0.0, 0.17, 1.47), 0.022, BRASS, 10)
    k.lathe((0, 0.17, 1.40), Z, [(0, 0.022), (0.0, 0.030), (0.13, 0.030), (0.14, 0.040), (0.16, 0.040), (0.19, 0.012)], BRASS, 12)                 # 安全弁
    k.pipe([(0.03, -0.03, 1.47), (0.10, -0.10, 1.47), (0.16, -0.16, 1.50), (0.17, -0.17, 1.56)], 0.011, BRASS, 8)                                   # 圧力計
    k.lathe((0.145, -0.17, 1.61), X, [(0, 0.055), (0, 0.066), (0.045, 0.066), (0.050, 0.060), (0.046, 0.054)], BRASS, 20)
    k.cyl((0.189, -0.17, 1.61), (0.193, -0.17, 1.61), 0.055, ENAMEL, 20)
    for a in np.linspace(-2.2, 2.2, 7):
        k.box((0.194, -0.17 + 0.044 * math.sin(a), 1.61 + 0.044 * math.cos(a)), (0.002, 0.004, 0.012), GRAPH, 0, rot=frame(X, (0, math.sin(a), math.cos(a))))
    k.beam((0.195, -0.17, 1.61), (0.195, -0.205, 1.585), 0.005, 0.002, OXIDE, 0, up=X)
    for s in (-1, 1):                                                                              # 吊り耳と保護枠
        k.prism([(-0.05, 0), (0.05, 0), (0.035, 0.09), (-0.035, 0.09)], 0.016, OXIDE, (0, s * 0.31, 1.27), X, Z, 0.002)
        k.pipe([(-0.18 * s, 0.33, 1.20), (-0.20 * s, 0.24, 1.60), (-0.20 * s, 0.10, 1.70), (-0.20 * s, -0.10, 1.70), (-0.20 * s, -0.24, 1.60), (-0.18 * s, -0.33, 1.20)], 0.014, IRON, 6)
    k.pipe([(-0.38, 0.0, 0.52), (-0.47, 0.0, 0.52), (-0.50, 0.0, 0.49), (-0.50, 0.0, 0.25)], 0.024, IRON, 8)
    k.cyl((-0.50, 0, 0.30), (-0.50, 0, 0.24), 0.042, BRASS, 8)
    k.cbox((0, 0, 0.12), (1.32, 0.94, 0.24))
    k.chull([(0.41 * math.cos(a), 0.41 * math.sin(a), z) for a in np.arange(10) * TAU / 10 for z in (0.2, 1.20)] +
            [(0.24 * math.cos(a), 0.24 * math.sin(a), 1.66) for a in np.arange(6) * TAU / 6])
    return k


@mesh
def Tank_Broken():
    """破裂後: 裂けた胴の下半分"""
    k = Kit("SM_Tank_Broken", ao=0.4, grime=lambda W: 0.45 + 0.55 * np.clip((W[:, 2] - 0.4) / 0.4, 0, 1))
    r = k.rng
    _skid(k)
    n, R, T = 32, 0.40, 0.010
    ang = np.arange(n) * TAU / n
    top = 0.62 + 0.16 * np.sin(ang * 2 + 0.6) + 0.10 * np.sin(ang * 5 + 1.1) + r.uniform(-0.05, 0.06, n)
    out = np.clip(0.10 * np.sin(ang * 3 + 0.4) + 0.08 + r.uniform(-0.03, 0.04, n), -0.05, 0.24)     # 花びら状のめくれ
    c = np.column_stack([np.cos(ang), np.sin(ang)])

    def ring(z, rad):
        return np.column_stack([c * np.broadcast_to(rad, n)[:, None], np.broadcast_to(z, n)])
    rg = [ring(0.24, 0.10), ring(0.245, 0.24), ring(0.275, 0.33), ring(0.33, 0.385), ring(0.40, R), ring(0.40 + (top - 0.40) * 0.45, R + out * 0.12),
          ring(0.40 + (top - 0.40) * 0.8, R + out * 0.55), ring(top - out * 0.35, R + out),
          ring(top - out * 0.35 - 0.004, R + out - T), ring(0.40 + (top - 0.40) * 0.8, R + out * 0.55 - T), ring(0.40 + (top - 0.40) * 0.45, R + out * 0.12 - T),
          ring(0.40, R - T), ring(0.34, 0.37), ring(0.30, 0.30), ring(0.27, 0.10)]
    k.loft(rg[:8], OXIDE, caps=(True, False))
    k.loft(rg[7:], RUST, caps=(False, True), grime=0.5)
    _shell_fittings(k, 0.42, R)
    for a, L in ((0.8, 0.52), (2.9, 0.40), (4.6, 0.60)):                                          # 飛び散った板
        d = V3(math.cos(a), math.sin(a), 0)
        s = np.cross(Z, d)
        o = d * (0.72 + r.uniform(0, 0.1)) + Z * 0.02
        m = 6
        w = [L * 0.22 * q for q in (0.5, 1.0, 1.1, 0.8, 0.55, 0.1)]
        U = [o + s * (i / (m - 1) - 0.5) * L + Z * (0.05 * math.sin(i * 0.63)) for i in range(m)]
        k.loft([[U[i] - d * w[i], U[i] + d * w[i], U[i] + d * w[i] * 0.95 + Z * T, U[i] - d * w[i] * 0.95 + Z * T] for i in range(m)], OXIDE, grime=0.5)
    k.pipe([(-0.38, 0.0, 0.50), (-0.47, 0.0, 0.50), (-0.50, 0.0, 0.47), (-0.50, 0.0, 0.25)], 0.024, IRON, 8)
    k.cbox((0, 0, 0.12), (1.32, 0.94, 0.24))
    k.chull([(0.43 * math.cos(a), 0.43 * math.sin(a), z) for a in np.arange(8) * TAU / 8 for z in (0.2, 0.62)])
    return k


# ================================================================ RING
@mesh
def Ring_Wall():
    """壁付けのフック環 (鉄の目板 0.5 m)。原点 = 壁面, +X が表"""
    k = Kit("SM_Ring_Wall", ao=0.25, ground=False, grime=low(-0.25, 0.1, 0.5), moss=low(-0.28, -0.05, 0.5))
    P = rounded([(-0.17, -0.25), (0.17, -0.25), (0.25, -0.17), (0.25, 0.17), (0.17, 0.25), (-0.17, 0.25), (-0.25, 0.17), (-0.25, -0.17)], 0.02, 2)
    k.prism(P, 0.024, IRON, (0.008, 0, 0), Y, Z, 0.004)
    k.box((0.026, 0, 0), (0.018, 0.12, 0.44), IRON, 0.004)
    for y in (-0.17, 0.17):
        for z in (-0.17, 0.17):
            k.nut((0.020, y, z), X, 0.022)
    eye = rounded([(0, -0.085), (0.075, -0.085), (0.150, -0.04), (0.150, 0.04), (0.075, 0.085), (0, 0.085)], [0, 0.03, 0.04, 0.04, 0.03, 0], 4)
    for s in (-1, 1):
        k.prism(eye, 0.024, IRON, (0.030, s * 0.040, 0.075), X, Z, 0.004)
    k.cyl((0.125, -0.066, 0.075), (0.125, 0.066, 0.075), 0.021, IRON, 12, ch=0.004)
    F = frame(unit((1, 0, 0.30)))
    A = np.arange(28) * TAU / 28                                                                    # 少し前へ傾いて垂れる環
    k.pipe([V3(0.150, 0, -0.075) + F[:, 1] * 0.150 * math.cos(a) + F[:, 2] * 0.150 * math.sin(a) for a in A], 0.0185, IRON, 10, closed=True, tint=1.0)
    k.pipe([V3(0.150, 0, -0.075) + F[:, 1] * 0.150 * math.cos(a) + F[:, 2] * 0.150 * math.sin(a) for a in np.linspace(-2.2, -0.94, 8)], 0.0215, BRASS, 10)      # 掛け跡で光る面
    k.cbox((0.02, 0, 0), (0.05, 0.5, 0.5))
    k.hook((0.16, 0, -0.20))
    return k


@mesh
def Ring_Hang():
    """鎖で下がるフック環。原点 = 吊り元, 全長 1.5"""
    k = Kit("SM_Ring_Hang", ao=0.2, ground=False, grime=lambda W: 0.3 + 0 * W[:, 0])
    k.cyl((0, 0, 0.0), (0, 0, -0.03), 0.075, IRON, 14, ch=0.006)
    k.torus((0, 0, -0.065), X, 0.040, 0.012, IRON, 14, 6)
    k.chain((0, 0, -0.085), (0, 0, -1.135), 0.105, 0.0095, IRON)
    k.torus((0, 0, -1.150), X, 0.030, 0.011, IRON, 12, 6)
    k.torus((0, 0, -1.32), Y, 0.150, 0.0185, IRON, 28, 10)
    F = np.linspace(-2.2, -0.94, 8)
    k.pipe([V3(0.150 * math.cos(a), 0, -1.32 + 0.150 * math.sin(a)) for a in F], 0.0215, BRASS, 10)
    k.box((0, 0, -1.175), (0.05, 0.06, 0.05), IRON, 0.01)
    k.cbox((0, 0, -1.32), (0.34, 0.06, 0.34))
    k.hook((0, 0, -1.45))
    return k


# ================================================================ CRANE
@mesh
def Crane_Base():
    """踏み車式起重機の塔。高さ 6.0 に旋回環。踏み車は別メッシュ (0,0,2.42)"""
    k = Kit("SM_Crane_Base", ao=1.2, wall="Wood", floor="Wood", moss=low(-0.5, 1.6, 0.8), grime=low(0, 2.5, 0.6))
    r = k.rng
    for z, h, m in ((-1.0, 0.98, 0.12), (-0.02, 0.32, 0.06), (0.30, 0.30, 0.0)):                     # 石の基壇
        for s in (-1, 1):
            for x0, x1 in ((-2.25 - m, r.uniform(-0.9, -0.2)), (None, None)):
                if x0 is None:
                    continue
                mid2 = r.uniform(0.4, 1.0)
                for a, b in ((x0, x1), (x1, mid2), (mid2, 2.25 + m)):
                    k.box(((a + b) / 2, s * (1.80 + m), z + h / 2), (b - a - 0.012, 0.86, h - 0.01), TRIM, 0.03)
            mid = r.uniform(-0.5, 0.5)
            for a, b in ((-1.40, mid), (mid, 1.40)):
                k.box((s * (1.82 + m), (a + b) / 2, z + h / 2), (0.86, b - a - 0.012, h - 0.01), TRIM, 0.03)
    k.box((0, 0, 0.0), (3.0, 3.0, 0.9), ASHLAR, 0, grime=0.5)
    B, T, H = 1.90, 1.62, 5.55
    cs = [(-1, -1), (1, -1), (1, 1), (-1, 1)]
    at = lambda sx, sy, z: V3(sx * (B + (T - B) * (z - 0.6) / (H - 0.6)), sy * (B + (T - B) * (z - 0.6) / (H - 0.6)) * 0.94, z)
    for sx, sy in cs:
        k.beam(at(sx, sy, 0.60), at(sx, sy, H), 0.32, 0.32, OAK, 0.028, up=X, n=3, bow=r.uniform(-0.012, 0.012))
        k.box(at(sx, sy, 0.68), (0.40, 0.40, 0.16), IRON, 0.01)
        k.cbeam(at(sx, sy, 0.60), at(sx, sy, H), 0.33, 0.33, X)
    for i in range(4):
        a, b = cs[i], cs[(i + 1) % 4]
        nn = unit(V3(b[1] - a[1], a[0] - b[0], 0))
        for z, w in ((0.76, 0.28), (3.72, 0.24), (H - 0.10, 0.30)):                                  # 台輪・貫
            k.beam(at(*a, z + 0.014 * (i % 2)), at(*b, z + 0.014 * (i % 2)), w * 0.86, w, OAK, 0.02, n=2, sag=0.006)
        if i % 2 == 0:                                                                              # ±Y 面: 方杖 (踏み車が見える)
            for p, q in ((a, b), (b, a)):
                m = at(*p, 2.0)
                e = at(*p, 0.92) * 0.62 + at(*q, 0.92) * 0.38
                k.beam(m, e, 0.16, 0.16, OAK, 0.014)
                k.beam(at(*p, 2.7), at(*p, 3.62) * 0.70 + at(*q, 3.62) * 0.30, 0.16, 0.16, OAK, 0.014)
        else:                                                                                       # ±X 面: 筋交い
            k.beam(at(*a, 0.95) + nn * 0.05, at(*b, 3.60) + nn * 0.05, 0.15, 0.17, OAK, 0.014, up=nn, n=2)
            k.beam(at(*b, 0.95) - nn * 0.10, at(*a, 3.60) - nn * 0.10, 0.15, 0.17, OAK, 0.014, up=nn, n=2)
        # 上半分の羽目板
        za, zb = 3.86, H - 0.28
        L = np.linalg.norm(at(*b, za) - at(*a, za))
        t = 0.05
        while t < 0.95:
            w = min(r.uniform(0.17, 0.24), (0.955 - t) * L)
            tm = t + w / L / 2
            lo = at(*a, za) * (1 - tm) + at(*b, za) * tm - Z * r.uniform(0.0, 0.05) + nn * (0.10 + r.uniform(-.004, .004))
            hi = at(*a, zb) * (1 - tm) + at(*b, zb) * tm + nn * 0.10
            k.beam(lo, hi, 0.030, w - 0.009, W_OX, 0.005, up=np.cross(nn, Z))
            t += w / L
        k.beam(at(*a, za + 0.02) + nn * 0.135, at(*b, za + 0.02) + nn * 0.135, 0.035, 0.12, OAK, 0.006)
        for z in (0.76, 3.72, H - 0.10):
            for p in (a, b):
                o = at(*p, z)
                c = o * 0.90 + (at(*a, z) + at(*b, z)) / 2 * 0.10
                k.nut(c + nn * 0.145, nn, 0.024)
        k.chull([at(*c, z) * V3(1.06, 1.06, 1) for c in (a, b) for z in (3.72, H)] + [at(*c, z) * V3(0.94, 0.94, 1) for c in (a, b) for z in (3.72, H)])
    for x in (-0.95, 0.95):                                                                         # 頂部の床梁と床板
        k.beam((x, -1.95, H + 0.12), (x, 1.95, H + 0.12), 0.22, 0.26, OAK, 0.02)
    y = -1.98
    while y < 1.95:
        w = min(r.uniform(0.24, 0.30), 1.98 - y)
        if 1.98 - y - w < 0.1:
            w = 1.98 - y
        k.beam((-2.02 + r.uniform(0, .03), y + w / 2, 5.835 + r.uniform(-.004, .004)), (2.02 - r.uniform(0, .03), y + w / 2, 5.835), w - 0.008, 0.07, OAK, 0.008, n=2, grime=0.2)
        y += w
    for s in (-1, 1):
        k.beam((s * 2.03, -2.0, 5.86), (s * 2.03, 2.0, 5.86), 0.08, 0.20, OAK, 0.014)
        k.beam((-2.0, s * 2.02, 5.86), (2.0, s * 2.02, 5.86), 0.08, 0.20, OAK, 0.014)
        k.beam((-1.9, s * 0.30, 3.72), (1.9, s * 0.30, 3.72), 0.20, 0.24, OAK, 0.018, n=2)
    k.arc((0, 0, 5.93), Z, X, 0.98, 1.24, 0.12, IRON, n=36, ch=0.012)                                # 旋回環
    for i in range(18):
        a = TAU * (i + 0.5) / 18
        k.nut((1.20 * math.cos(a), 1.20 * math.sin(a), 5.985), Z, 0.018)
    k.cyl((0, 0, 3.60), (0, 0, 6.0), 0.17, IRON, 14)                                                 # 心柱の軸受け
    k.arc((0, 0, 3.88), Z, X, 0.16, 0.34, 0.10, IRON, n=18, ch=0.012)
    k.arc((0, 0, 5.90), Z, X, 0.16, 0.30, 0.12, BRASS, n=18, ch=0.012)
    for s in (-1, 1):                                                                               # 踏み車の軸受け
        k.beam((-1.80, s * 1.02, 2.20), (1.80, s * 1.02, 2.20), 0.20, 0.24, OAK, 0.018, n=2)
        for x in (-0.95, 0.95):
            k.beam((x, s * 1.02, 0.45), (x, s * 1.02, 2.10), 0.18, 0.18, OAK, 0.016)
        k.box((0, s * 1.02, 2.40), (0.34, 0.20, 0.20), IRON, 0.02)
        k.cbox((0, s * 1.02, 2.2), (3.6, 0.2, 0.3))
    # 梯子 (-X 面)
    for y in (-0.24, 0.24):
        k.beam((-2.42, y, 0.0), (-2.10, y, 6.35), 0.06, 0.09, OAK, 0.008, n=2)
    for i in range(19):
        z = 0.32 + i * 0.31
        x = -2.42 + 0.32 * z / 6.35
        k.cyl((x, -0.25, z), (x, 0.25, z), 0.019, OAK if i % 6 else IRON, 6)
    k.lantern((1.95, -1.90, 5.72), 1.1)
    k.cbox((0, 0, -0.2), (5.0, 4.9, 1.6))
    k.cbox((0, 0, 5.77), (4.12, 4.10, 0.24))
    k.chull([(1.24 * math.cos(a), 1.24 * math.sin(a), z) for a in np.arange(12) * TAU / 12 for z in (5.85, 5.99)])
    k.cbeam((-2.42, 0, 0.0), (-2.10, 0, 6.3), 0.56, 0.10)
    k.cyl((0, 0, 3.1), (0, 0, 3.62), 0.05, IRON, 8)
    k.hook((1.95, -1.9, 5.7), (2.05, 1.95, 5.75), (-2.05, 1.95, 5.75), (-2.05, -1.95, 5.75)).perch((1.6, 1.5, 5.87), (-1.6, 1.5, 5.87), (1.6, -1.5, 5.87))
    return k


@mesh
def Crane_Treadwheel():
    """踏み車 (装飾。旋回に合わせて回す)。軸 Y"""
    k = Kit("SM_Crane_Treadwheel", ao=0.7, ground=False, floor="Wood", wall="Wood", grime=lambda W: 0.3 + 0 * W[:, 0])
    r = k.rng
    R = 1.55
    P = lambda q, a, y: V3(q * math.cos(a), y, q * math.sin(a))
    for i in range(32):
        a = TAU * (i + 0.5) / 32
        k.beam(P(R - 0.04, a, -0.56), P(R - 0.04, a, 0.56), 0.288, 0.035, OAK, 0.005, up=P(1, a, 0), jit=0.003)
        if i % 2:
            k.beam(P(R - 0.075, a, -0.55), P(R - 0.075, a, 0.55), 0.04, 0.03, OAK, 0, up=P(1, a, 0))
    for s in (-1, 1):
        for i in range(8):
            a0 = i * 45 + r.uniform(-1, 1)
            k.arc((0, s * 0.60, 0), Y, X, R - 0.20, R + 0.01, 0.07, OAK, a0 + 0.4, a0 + 44.6, 3, 0.008)
        for i in range(4):
            a = TAU * i / 8 + 0.2
            o = s * (0.60 + (i - 1.5) * 0.014)
            k.beam(P(-R + 0.08, a, o), P(R - 0.08, a, o), 0.07, 0.13, OAK, 0.010, up=P(1, a + TAU / 4, 0), n=2)
        k.arc((0, s * 0.68, 0), Y, X, 0.08, 0.24, 0.04, IRON, n=18, ch=0.006)
    k.cyl((0, -0.88, 0), (0, 0.88, 0), 0.115, OAK, 12)
    k.cyl((0, -1.08, 0), (0, 1.08, 0), 0.05, IRON, 12)
    k.chull([P(R, a, y) for a in np.arange(12) * TAU / 12 for y in (-0.62, 0.62)])
    return k


TIP, TIPZ, ROOTZ = 12.0, 3.30, 0.62


@mesh
def Crane_Jib():
    """旋回部と 12 m の腕。原点 = 旋回軸 (塔頂の旋回環の上)。腕の上は歩ける (幅 0.62)"""
    k = Kit("SM_Crane_Jib", ao=0.9, ground=False, floor="Wood", wall="Wood", grime=lambda W: 0.25 + 0 * W[:, 0], moss=lambda W: 0.10 + 0 * W[:, 0])
    r = k.rng
    bz = lambda x: ROOTZ + (TIPZ - ROOTZ) * (x + 0.4) / (TIP + 0.4)
    half = lambda x: 0.46 - 0.20 * (x + 0.4) / (TIP + 0.4)
    k.arc((0, 0, 0.055), Z, X, 0.92, 1.22, 0.10, IRON, n=32, ch=0.012)
    for i in range(8):
        a = TAU * (i + 0.5) / 8
        d = V3(math.cos(a), math.sin(a), 0)
        k.cyl(d * 1.00 + Z * 0.045, d * 1.19 + Z * 0.045, 0.043, IRON, 10)
    for s in (-1, 1):
        k.beam((-3.35, s * 0.52, 0.27), (1.35, s * 0.52, 0.27), 0.26, 0.32, OAK, 0.024, n=2)       # 台枠
        k.beam((s * 1.05, -0.95, 0.255), (s * 1.05, 0.95, 0.255), 0.24, 0.25, OAK, 0.02)
        for x in (-2.3, -1.05, 0.0, 1.05):
            k.nut((x, s * 0.655, 0.29), Y * s, 0.026)
        k.beam((-0.25, s * 0.52, 0.40), (0.05, s * 0.36, 3.95), 0.22, 0.24, OAK, 0.02, up=X, n=2)     # 主柱
        k.beam((-1.75, s * 0.52, 0.42), (-0.02, s * 0.40, 3.25), 0.16, 0.18, OAK, 0.016, n=2)
        # 腕の親材 (2 本継ぎ, 鉄帯で継ぐ)
        a, m, e = V3(-0.4, s * half(-0.4), bz(-0.4)), V3(6.0, s * half(6.0), bz(6.0) + 0.025), V3(TIP - 0.10, s * half(TIP), bz(TIP - 0.10))
        k.beam(a, m, 0.17, 0.34, OAK, 0.020, n=4, sag=0.02, taper=0.90)
        k.beam(m - unit(m - a) * 0.02, e, 0.155, 0.31, OAK, 0.020, n=4, sag=0.03, taper=0.74)
        for x in (5.55, 5.85, 6.15, 6.45):
            k.box((x, s * half(x), bz(x) + 0.01), (0.07, 0.19, 0.37), IRON, 0.004)
        for x, z in ((6.9, 3.80), (11.55, 3.92)):                                                  # 吊り棒とターンバックル
            p, q = V3(0.05, s * 0.36, z), V3(x, s * (half(x) + 0.02), bz(x) + 0.14)
            k.pipe([p, q], 0.017, IRON, 6)
            c = p * 0.72 + q * 0.28
            u = unit(q - p)
            k.beam(c - u * 0.16, c + u * 0.16, 0.055, 0.035, IRON, 0.006)
            k.box(q - Z * 0.05, (0.16, 0.05, 0.16), IRON, 0.008)
        k.pipe([(-0.05, s * 0.38, 3.85), (-3.05, s * 0.52, 0.48)], 0.020, IRON, 6)
        k.pipe([(1.2, s * 0.36, 0.42), (3.8, s * 0.20, bz(3.8) - 0.62), (7.4, s * half(7.4), bz(7.4) - 0.12)], 0.016, IRON, 6)  # 下弦の張り棒
        k.beam((3.8, s * half(3.8), bz(3.8) - 0.10), (3.8, s * 0.20, bz(3.8) - 0.63), 0.09, 0.09, OAK, 0.008, up=X)
    k.beam((3.8, -0.30, bz(3.8) - 0.62), (3.8, 0.30, bz(3.8) - 0.62), 0.10, 0.09, IRON, 0.006)
    x = -0.2
    while x < TIP - 0.75:                                                                           # 歩み板 (横張り)
        w = r.uniform(0.21, 0.27)
        if not (r.random() < 0.06 and 2 < x < 10):
            h = half(x) + 0.055
            k.beam((x + w / 2, -h - r.uniform(0, .02), bz(x + w / 2) + 0.185 + r.uniform(-.003, .005)), (x + w / 2, h + r.uniform(0, .02), bz(x + w / 2) + 0.185),
                   w - 0.012, 0.045, OAK, 0.006, up=unit((-(TIPZ - ROOTZ), 0, TIP + 0.4)), n=1, grime=0.2)
        x += w
    for q in (1.2, 3.8, 6.0, 8.2, 10.2):
        k.beam((q, -half(q), bz(q)), (q, half(q), bz(q)), 0.10, 0.14, OAK, 0.01)
    k.beam((0.05, -0.62, 3.98), (0.05, 0.62, 3.98), 0.26, 0.20, OAK, 0.02)                         # 頂つなぎ
    k.box((0.05, 0, 3.875), (0.24, 0.84, 0.05), IRON, 0.006)
    for s in (-1, 1):
        k.box((0.05, s * 0.36, 3.86), (0.30, 0.27, 0.30), IRON, 0.008)
    # 釣合おもり (石を詰めた木箱)
    for s in (-1, 1):
        for j in range(4):
            k.beam((-3.35, s * 0.80, 0.56 + j * 0.24), (-2.05, s * 0.80, 0.56 + j * 0.24), 0.06, 0.228, OAK, 0.008, jit=0.004)
            k.beam((-2.70 + s * 0.65, -0.84, 0.56 + j * 0.24), (-2.70 + s * 0.65, 0.84, 0.56 + j * 0.24), 0.06, 0.228, OAK, 0.008, jit=0.004)
        for xx in (-3.2, -2.2):
            k.box((xx, s * 0.84, 0.92), (0.07, 0.02, 1.02), IRON, 0.003)
            k.nut((xx, s * 0.85, 1.32), Y * s, 0.02)
            k.nut((xx, s * 0.85, 0.52), Y * s, 0.02)
    k.box((-2.70, 0, 0.90), (1.24, 1.55, 0.92), "MI_StoneRubble", 0.04)
    for i in range(9):
        k.box((-3.15 + (i % 3) * 0.44 + r.uniform(-.05, .05), -0.5 + (i // 3) * 0.5 + r.uniform(-.05, .05), 1.37 + r.uniform(0, .05)),
              (r.uniform(.32, .46), r.uniform(.36, .5), r.uniform(.16, .26)), "MI_StoneRubble", 0.05, rot=frame((math.cos(q := r.uniform(-.5, .5)), math.sin(q), r.uniform(-.1, .1))))
    # 巻胴と索
    k.cyl((-1.15, -0.40, 0.78), (-1.15, 0.40, 0.78), 0.17, OAK, 14)
    for y in (-0.38, 0.38):
        k.cyl((-1.15, y - 0.015, 0.78), (-1.15, y + 0.015, 0.78), 0.27, IRON, 20)
    for i in range(16):
        k.torus((-1.15, -0.30 + i * 0.030, 0.78), Y, 0.182, 0.015, ROPE, 14, 4)
    k.cyl((-1.15, -0.72, 0.78), (-1.15, 0.72, 0.78), 0.03, IRON, 8)
    k.gear((-1.15, 0.45, 0.78), Y, 0.30, 0.05, 26, IRON, 0.03)
    for y in (-0.52, 0.52):
        k.box((-1.15, y, 0.60), (0.20, 0.10, 0.44), IRON, 0.01)
    k.pipe([(-1.10, 0.0, 0.97), (0.03, 0.0, 3.72)], 0.015, ROPE, 6)
    k.cyl((0.05, -0.14, 3.62), (0.05, 0.14, 3.62), 0.12, IRON, 16, ch=0.01)
    k.pipe([(0.10, 0.0, 3.745), (6.0, 0.0, 3.66), (TIP - 0.02, 0.0, TIPZ + 0.262)], 0.015, ROPE, 6)
    # 先端の滑車
    for s in (-1, 1):
        k.prism(rounded([(-0.62, -0.10), (0.02, -0.16), (0.24, -0.06), (0.24, 0.12), (0.06, 0.20), (-0.62, 0.17)], 0.05, 3), 0.03, IRON, (TIP, s * 0.19, TIPZ), X, Z, 0.004)
        k.beam((TIP - 0.75, s * half(TIP), bz(TIP - 0.75)), (TIP - 0.15, s * 0.20, TIPZ), 0.08, 0.24, OAK, 0.01)
        for xx in (-0.50, -0.30):
            k.nut((TIP + xx, s * 0.206, TIPZ + 0.03), Y * s, 0.02)
    k.lathe((TIP, -0.045, TIPZ), Y, [(0, 0.05), (0, 0.255), (0.015, 0.265), (0.045, 0.235), (0.075, 0.265), (0.09, 0.255), (0.09, 0.05)], IRON, 24, closed=True)
    k.cyl((TIP, -0.24, TIPZ), (TIP, 0.24, TIPZ), 0.05, BRASS, 12, ch=0.006)
    k.lantern((TIP - 0.45, 0.33, TIPZ - 0.12), 1.0)
    k.beam((TIP - 0.45, 0.2, TIPZ - 0.13), (TIP - 0.45, 0.36, TIPZ - 0.13), 0.02, 0.02, IRON, 0)
    sl = lambda x0, x1: [(xx, s * (half(xx) + 0.09), bz(xx) + dz) for xx in (x0, x1) for s in (-1, 1) for dz in (-0.17, 0.205)]
    k.chull(sl(-0.4, 6.0)).chull(sl(6.0, TIP - 0.2))
    k.cbox((TIP - 0.12, 0, TIPZ + 0.02), (0.72, 0.42, 0.42))
    k.cbox((-1.0, 0, 0.22), (4.7, 1.32, 0.42))
    k.cbox((-2.70, 0, 0.92), (1.38, 1.70, 1.10))
    for s in (-1, 1):
        k.cbeam((-0.25, s * 0.52, 0.40), (0.05, s * 0.36, 3.95), 0.24, 0.24, X)
    k.cbox((0.05, 0, 3.98), (0.30, 1.24, 0.24))
    k.chull([(1.2 * math.cos(a), 1.2 * math.sin(a), z) for a in np.arange(10) * TAU / 10 for z in (0.0, 0.4)])
    k.hook((TIP + 0.20, 0, TIPZ), (TIP - 0.45, 0.33, TIPZ - 0.15), (8.2, 0, bz(8.2) - 0.15), (3.8, 0, bz(3.8) - 0.66), (0.05, 0, 3.88))
    k.perch((10.6, 0.05, bz(10.6) + 0.21), (6.0, 0.05, bz(6.0) + 0.21), (-2.7, 0, 1.46))
    return k


ROPE_L = 3.2


@mesh
def Crane_Hook():
    """先端滑車から下がる索・滑車箱・鉤。原点 = 滑車の接点 (上端)"""
    k = Kit("SM_Crane_Hook", ao=0.3, ground=False, grime=lambda W: 0.3 + 0 * W[:, 0])
    for y in (-0.0,):
        k.cyl((0, y, 0.02), (0, y, -ROPE_L), 0.015, ROPE, 6)
    z = -ROPE_L
    k.lathe((0, 0, z + 0.10), -Z, [(0, 0.020), (0.02, 0.032), (0.10, 0.045), (0.13, 0.030)], IRON, 10)
    for s in (-1, 1):
        k.prism(rounded([(-0.13, 0.05), (0.13, 0.05), (0.17, -0.12), (0.17, -0.26), (0.10, -0.40), (-0.10, -0.40), (-0.17, -0.26), (-0.17, -0.12)], 0.05, 3),
                0.035, OCHRE, (0, s * 0.062, z), X, Z, 0.006)
        k.nut((0, s * 0.082, z - 0.19), Y * s, 0.03)
        for x in (-0.09, 0.09):
            k.nut((x, s * 0.082, z - 0.34), Y * s, 0.014)
            k.nut((x, s * 0.082, z + 0.01), Y * s, 0.014)
    k.cyl((0, -0.04, z - 0.19), (0, 0.04, z - 0.19), 0.155, IRON, 20, ch=0.012)
    k.box((0, 0, z - 0.40), (0.15, 0.13, 0.08), IRON, 0.012)
    k.cyl((0, 0, z - 0.43), (0, 0, z - 0.50), 0.045, BRASS, 12, ch=0.006)
    P = [(0, 0.0), (0, -0.10), (0.03, -0.17), (0.10, -0.23), (0.145, -0.31), (0.125, -0.40), (0.05, -0.465), (-0.045, -0.465), (-0.115, -0.41), (-0.150, -0.33), (-0.165, -0.26)]
    R_ = [0.032, 0.034, 0.040, 0.048, 0.056, 0.060, 0.060, 0.054, 0.044, 0.032, 0.014]
    rg = []
    for i, (x, q) in enumerate(P):
        a, b = P[max(i - 1, 0)], P[min(i + 1, len(P) - 1)]
        t = unit((b[0] - a[0], 0, b[1] - a[1]))
        sd = np.cross(t, Y)
        C = circ(R_[i], 10)
        rg.append(V3(x - 0.02, 0, z - 0.48 + q) + np.outer(C[:, 0] * 0.8, Y) + np.outer(C[:, 1], sd))
    k.loft(rg, IRON)
    k.cbox((0, 0, z - 0.19), (0.34, 0.20, 0.50))
    k.cbox((-0.01, 0, z - 0.74), (0.36, 0.14, 0.50))
    k.hook((0, 0, z - 0.92)).perch((0, 0, z + 0.05))
    return k


# ================================================================ CONSOLE
LEVER_REST = -50.0


@mesh
def Console():
    """制御盤 幅 1.3。操作者は +X 側に立つ。右手側 (+Y) にレバー、左手側に小ハンドル"""
    k = Kit("SM_Console", ao=0.3, grime=low(0, 0.5, 0.5))
    side = [(-0.30, 0.0), (0.22, 0.0), (0.22, 0.09), (0.16, 0.14), (0.16, 0.76), (0.31, 0.90), (0.31, 0.955), (-0.06, 1.115), (-0.10, 1.52), (-0.30, 1.52)]
    k.prism([(x + (0.012 if x < -0.25 else -0.012), z + (0.004 if z < 0.01 else -0.012 if z > 0.9 else 0)) for x, z in side], 1.24, TEAL, (0, 0, 0), X, Z, 0.006)
    for s in (-1, 1):
        k.prism(rounded(side, [0.0, 0.01, 0.02, 0.03, 0.05, 0.03, 0.02, 0.04, 0.05, 0.05], 3), 0.035, GRAPH, (0, s * 0.6325, 0), X, Z, 0.005)
        for x, z in ((-0.24, 0.10), (0.10, 0.16), (-0.24, 0.80), (0.10, 0.74), (-0.24, 1.44)):
            k.rivet((x, s * 0.650, z), Y * s, 0.012, IRON)
    k.box((-0.04, 0, 0.03), (0.60, 1.34, 0.06), IRON, 0.008)
    # 正面の扉 (鎧窓・蝶番・取っ手)
    for y in (-0.31, 0.31):
        k.box((0.154, y, 0.45), (0.020, 0.58, 0.56), TEAL, 0.006)
        for i in range(6):
            k.box((0.168, y, 0.27 + i * 0.030), (0.016, 0.34, 0.012), GRAPH, 0.003, rot=frame((1, 0, -0.6)))
        for z in (0.26, 0.64):
            k.cyl((0.168, y + np.sign(y) * 0.285, z - 0.035), (0.168, y + np.sign(y) * 0.285, z + 0.035), 0.010, BRASS, 8)
        for a in (-0.25, 0.25):
            for z in (0.20, 0.70):
                k.rivet((0.164, y + a, z), X, 0.007, IRON)
        k.pipe([(0.162, y - np.sign(y) * 0.22, 0.50), (0.196, y - np.sign(y) * 0.22, 0.50), (0.196, y - np.sign(y) * 0.22, 0.60), (0.162, y - np.sign(y) * 0.22, 0.60)], 0.007, BRASS, 8)
    k.pipe([(0.30, -0.60, 0.88), (0.355, -0.60, 0.88), (0.365, -0.59, 0.88), (0.365, 0.59, 0.88), (0.355, 0.60, 0.88), (0.30, 0.60, 0.88)], 0.013, BRASS, 10)      # 手すり
    # 傾いた天板
    p0, p1 = V3(0.298, 0, 0.947), V3(-0.055, 0, 1.100)
    u = unit(p1 - p0)
    n = np.cross(Y, u) * -1 if np.cross(Y, u)[2] < 0 else np.cross(Y, u)
    on = lambda y, t, h=0.0: p0 + (p1 - p0) * t + Y * y + n * h
    k.box(on(-0.12, 0.5, 0.003), (0.32, 0.86, 0.008), GRAPH, 0.002, rot=np.column_stack([u, np.cross(n, u), n]))
    for y in (-0.52, -0.28, 0.04, 0.28):
        for t in (0.10, 0.90):
            k.rivet(on(y, t, 0.007), n, 0.005, BRASS)
    for i, y in enumerate((-0.18, 0.02, 0.22)):                                                      # 表示灯 3 つ
        k.lathe(on(y, 0.68, 0.004), n, [(0, 0.044), (0.014, 0.044), (0.018, 0.036), (0.010, 0.030)], BRASS, 20)
        k.lathe(on(y, 0.68, 0.012), n, [(0, 0.031), (0.014, 0.029), (0.024, 0.020), (0.028, 0.008)], LAMP, 16)
        k.box(on(y, 0.40, 0.009), (0.022, 0.09, 0.005), BRASS, 0.001, rot=np.column_stack([u, np.cross(n, u), n]))
        k.cyl(on(y, 0.22, 0.004), on(y, 0.22, 0.016), 0.014, BRASS, 12)
        k.cyl(on(y, 0.22, 0.012), on(y, 0.22, 0.045) + u * (0.014 if i % 2 else -0.014), 0.0045, IRON, 8, r2=0.0065)
    # 背板と計器
    for y, R, a in ((0.0, 0.135, 0.9), (-0.36, 0.098, -1.2), (0.36, 0.098, 0.2)):
        c = V3(-0.095, y, 1.325 if y == 0 else 1.330)
        nn = unit((1, 0, 0.10))
        F = frame(nn)
        k.lathe(c, nn, [(0, R + 0.012), (0.026, R + 0.012), (0.034, R + 0.004), (0.030, R - 0.006), (0.012, R - 0.008)], BRASS, 32)
        k.lathe(c + nn * 0.012, nn, [(0, R - 0.007), (0.003, R - 0.007)], ENAMEL, 32)
        for q in np.linspace(-2.3, 2.3, 11):
            d = F[:, 1] * math.sin(q) + F[:, 2] * math.cos(q)
            big = abs(round(q / 0.46) % 5) == 0
            k.box(c + nn * 0.0157 + d * (R - 0.024), (0.0016, 0.006 if big else 0.0035, 0.022 if big else 0.014), GRAPH, 0, rot=np.column_stack([nn, np.cross(d, nn), d]))
        k.arc(c + nn * 0.0155, nn, F[:, 2], R - 0.050, R - 0.044, 0.0016, OXIDE, 60, 132, 8)
        d = F[:, 1] * math.sin(a) + F[:, 2] * math.cos(a)
        k.beam(c + nn * 0.021 - d * R * 0.22, c + nn * 0.021 + d * (R - 0.030), 0.007, 0.003, OXIDE, 0, up=nn, taper=0.35)
        k.cyl(c + nn * 0.014, c + nn * 0.026, 0.010, BRASS, 12)
        for j in range(6):
            b = TAU * (j + 0.5) / 6
            k.rivet(c + (F[:, 1] * math.cos(b) + F[:, 2] * math.sin(b)) * (R + 0.020), nn, 0.006, IRON)
    emblem(k, (-0.080, -0.195, 1.205), 0.080, BRASS, 0.006, unit((1, 0, 0.10)))
    k.box((-0.20, 0, 1.532), (0.24, 1.30, 0.024), GRAPH, 0.006)
    # レバーの扇形案内
    for s in (-1, 1):
        q = [(0.182 * math.sin(a), 0.182 * math.cos(a)) for a in np.linspace(-1.25, 1.25, 15)]
        k.prism([(0.10, -0.075), (-0.11, -0.035)] + q, 0.010, GRAPH, (0.115, 0.46 + s * 0.026, 1.020), X, Z, 0.0015)
        k.arc((0.115, 0.46 + s * 0.026, 1.020), Y, Z, 0.180, 0.188, 0.018, BRASS, -72, 72, 14)
        k.nut((0.115, 0.46 + s * 0.031, 1.020), Y * s, 0.016)
    for q in (-70, 70):
        a = math.radians(q)
        k.cyl((0.115 + 0.165 * math.sin(a), 0.43, 1.020 + 0.165 * math.cos(a)), (0.115 + 0.165 * math.sin(a), 0.49, 1.020 + 0.165 * math.cos(a)), 0.008, BRASS, 8)
    k.lathe(on(-0.44, 0.52, 0.0), n, [(0, 0.062), (0.016, 0.062), (0.022, 0.050), (0.030, 0.030), (0.055, 0.026)], BRASS, 20)                                           # 小ハンドルの座
    # 背面の配管
    for y, h in ((-0.42, 0.95), (-0.30, 0.70), (0.38, 0.82)):
        k.pipe([(-0.29, y, h), (-0.36, y, h), (-0.385, y, h - 0.03), (-0.385, y, 0.0)], 0.020, IRON if y > 0 else BRASS, 8)
        k.cyl((-0.385, y, h * 0.5 - 0.03), (-0.385, y, h * 0.5 + 0.03), 0.032, IRON, 6)
        k.box((-0.385, y, 0.012), (0.10, 0.10, 0.024), IRON, 0.004)
    k.chull([(x, s * 0.65, z) for x, z in ((-0.40, 0), (0.24, 0), (0.33, 0.90), (0.31, 0.96), (-0.06, 1.12), (-0.40, 1.12)) for s in (-1, 1)])
    k.cbox((-0.20, 0, 1.30), (0.24, 1.30, 0.46))
    k.perch((-0.2, 0, 1.55))
    return k


@mesh
def Console_Lever():
    """主レバー。原点 = 支点。静止で奥へ 50 度倒れ、手前へ 100 度引く"""
    k = Kit("SM_Console_Lever", ao=0.12, ground=False)
    k.cyl((0, -0.018, 0), (0, 0.018, 0), 0.030, IRON, 14, ch=0.003)
    k.beam((0, 0, 0.0), (0, 0, 0.30), 0.026, 0.014, IRON, 0.003, up=X, taper=0.8)
    k.cyl((0, 0, 0.285), (0, 0, 0.305), 0.018, BRASS, 14, ch=0.003)
    k.lathe((0, 0, 0.305), Z, [(0, 0.0145), (0.01, 0.0165), (0.05, 0.0175), (0.09, 0.0170), (0.115, 0.0150)], LEATHER, 16)
    k.lathe((0, 0, 0.42), Z, [(0, 0.0165), (0.006, 0.019), (0.018, 0.0225), (0.030, 0.019), (0.038, 0.008)], BRASS, 16)
    k.pipe([(0.020, 0, 0.305), (0.030, 0, 0.330), (0.030, 0, 0.385)], 0.0035, BRASS, 6)                # 掛け金の握り
    k.pipe([(0.020, 0, 0.305), (0.014, 0, 0.19)], 0.003, IRON, 6)
    k.box((0.010, 0, 0.185), (0.020, 0.020, 0.030), BRASS, 0.003)
    a = math.radians(LEVER_REST)
    M = np.array([[math.cos(a), 0, math.sin(a)], [0, 1, 0], [-math.sin(a), 0, math.cos(a)]])
    k.v = [v @ M.T for v in k.v]
    k.grip = M @ V3(0, 0, 0.365)
    return k


@mesh
def Console_Wheel():
    """小ハンドル。原点 = 中心, 軸 +X"""
    k = Kit("SM_Console_Wheel", ao=0.12, ground=False)
    k.handwheel((0, 0, 0), X, 0.115, OXIDE, 4, 0.0095, 0.022, 28, dish=0.018, hubmat=BRASS)
    k.nut((0.017, 0, 0), X, 0.011, IRON)
    k.cyl((0.018, 0.115, 0), (0.030, 0.115, 0), 0.007, IRON, 8)
    k.lathe((0.028, 0.115, 0), X, [(0, 0.009), (0.02, 0.013), (0.045, 0.0125), (0.055, 0.007)], BRASS, 12)
    return k


# ================================================================ BELL
@mesh
def Bell():
    """鐘 (口径 1.6)。原点 = 揺れ軸 (Y)"""
    k = Kit("SM_Bell", ao=0.7, ground=False, grime=lambda W: 0.25 + 0 * W[:, 0], moss=lambda W: 0.30 * np.clip((-0.35 - W[:, 2]) / 1.0, 0, 1))
    zt = -0.30
    out = [(0.0, 0.30), (-0.03, 0.385), (-0.09, 0.425), (-0.20, 0.445), (-0.24, 0.452), (-0.255, 0.462), (-0.275, 0.462), (-0.29, 0.454), (-0.50, 0.480),
           (-0.72, 0.530), (-0.90, 0.600), (-0.925, 0.622), (-0.945, 0.622), (-0.96, 0.628), (-1.08, 0.700), (-1.18, 0.775), (-1.235, 0.800), (-1.265, 0.792)]
    inn = [(-1.265, 0.765), (-1.18, 0.690), (-1.02, 0.600), (-0.80, 0.500), (-0.50, 0.420), (-0.15, 0.385), (-0.07, 0.30)]
    k.lathe((0, 0, zt), Z, [(0.0, 0.05)] + out, BRASS, 48, caps=(True, False), tint=0.85)
    k.lathe((0, 0, zt), Z, [out[-1]] + inn + [(-0.06, 0.05)], BRASS, 48, caps=(False, True), tint=0.45, grime=0.3)
    for i in range(24):                                                                              # 帯の下の波形飾り
        a0, a1 = TAU * i / 24, TAU * (i + 1) / 24
        P = [V3((0.452 + 0.006) * math.cos(a), (0.452 + 0.006) * math.sin(a), zt - 0.335 - 0.022 * math.sin(math.pi * t)) for t, a in ((t, a0 + (a1 - a0) * t) for t in np.linspace(0, 1, 5))]
        k.pipe(P, 0.008, BRASS, 5, tint=0.85)
    emblem(k, (0.512, 0, zt - 0.60), 0.20, BRASS, 0.020, unit((1, 0, 0.22)))
    for i in range(6):                                                                               # 竜頭
        a = TAU * i / 6
        d = V3(math.cos(a), math.sin(a), 0)
        k.pipe([d * 0.20 + Z * (zt - 0.01), d * 0.21 + Z * (zt + 0.09), d * 0.13 + Z * (zt + 0.17), d * 0.04 + Z * (zt + 0.19)], 0.035, BRASS, 6, tint=0.7)
    k.beam((0, -0.92, 0.10), (0, 0.92, 0.10), 0.32, 0.38, OAK, 0.03, n=3, sag=-0.02)                  # 揺れ木
    for y in (-0.60, -0.22, 0.22, 0.60):
        w = 0.10
        k.box((0, y, 0.295), (0.34, w, 0.016), IRON, 0.003)
        for s in (-1, 1):
            k.box((s * 0.169, y, -0.02 if abs(y) < 0.3 else 0.10), (0.016, w, 0.64 if abs(y) < 0.3 else 0.40), IRON, 0.003)
            k.nut((s * 0.11, y, 0.303), Z, 0.02)
    k.box((0, 0, -0.115), (0.36, 0.60, 0.05), IRON, 0.008)
    for s in (-1, 1):
        k.cyl((0, s * 0.86, 0), (0, s * 1.10, 0), 0.05, IRON, 14, ch=0.006)
        k.box((0, s * 0.925, 0.05), (0.26, 0.025, 0.30), IRON, 0.004)
        for x in (-0.09, 0.09):
            k.nut((x, s * 0.938, 0.13), Y * s, 0.018)
    k.box((-0.30, 0.76, 0.12), (0.46, 0.09, 0.12), OAK, 0.014)                                         # 綱を引く腕
    k.torus((-0.50, 0.76, 0.03), X, 0.040, 0.010, IRON, 12, 5)
    k.chull([(0.47 * math.cos(a), 0.47 * math.sin(a), z) for a in np.arange(10) * TAU / 10 for z in (zt, zt - 0.70)] +
            [(0.80 * math.cos(a), 0.80 * math.sin(a), zt - 1.25) for a in np.arange(12) * TAU / 12])
    k.cbox((0, 0, 0.10), (0.34, 1.86, 0.42))
    k.hook((0, 0, 0.32)).perch((0, 0, 0.31))
    return k


@mesh
def Bell_Clapper():
    """舌。原点 = 吊り元 (鐘の原点から (0,0,-0.42))"""
    k = Kit("SM_Bell_Clapper", ao=0.15, ground=False)
    k.torus((0, 0, 0), Y, 0.045, 0.014, IRON, 14, 6)
    k.lathe((0, 0, -0.045), -Z, [(0, 0.022), (0.60, 0.030), (0.70, 0.045), (0.77, 0.082), (0.84, 0.098), (0.91, 0.082), (0.96, 0.050), (1.06, 0.042), (1.08, 0.030)], IRON, 16)
    return k


@mesh
def Bell_Frame():
    """鐘を吊る木枠。原点 = 床。揺れ軸は z=2.05"""
    k = Kit("SM_Bell_Frame", ao=0.9, wall="Wood", floor="Wood", grime=low(0, 0.8, 0.5))
    H = 2.05
    for s in (-1, 1):
        y = s * 1.08
        k.beam((-1.15, y, 0.12), (1.15, y, 0.12), 0.24, 0.24, OAK, 0.022, n=2)
        for sx in (-1, 1):
            k.beam((sx * 0.92, y, 0.22), (sx * 0.17, y, H - 0.12), 0.20, 0.22, OAK, 0.02, up=X, n=2)
            k.nut((sx * 0.92, y + s * 0.125, 0.14), Y * s, 0.024)
        k.beam((-0.62, y, 1.02), (0.62, y, 1.02), 0.16, 0.18, OAK, 0.016)
        k.beam((-0.36, y, H - 0.16), (0.36, y, H - 0.16), 0.26, 0.20, OAK, 0.02)
        k.prism([(-0.17, -0.07), (0.17, -0.07), (0.15, -0.03), (0.09, 0.0)] + [(0.09 * math.cos(q), 0.09 * math.sin(q)) for q in np.linspace(0.2, math.pi - 0.2, 7)] + [(-0.09, 0.0), (-0.15, -0.03)],
                0.13, IRON, (0, y, H), X, Z, 0.006)
        for x in (-0.13, 0.13):
            k.nut((x, y, H - 0.045), Z, 0.018)
        k.cbox((0, y, 0.12), (2.3, 0.24, 0.24))
        for sx in (-1, 1):
            k.cbeam((sx * 0.92, y, 0.22), (sx * 0.17, y, H - 0.08), 0.20, 0.22, X)
    for x in (-0.95, 0.95):
        k.beam((x, -1.15, 0.30), (x, 1.15, 0.30), 0.20, 0.18, OAK, 0.018, n=2)
        k.beam((x * 0.52, -1.02, 1.02), (x * 0.90, -0.30, 0.36), 0.10, 0.10, OAK, 0.01)
        k.beam((x * 0.52, 1.02, 1.02), (x * 0.90, 0.30, 0.36), 0.10, 0.10, OAK, 0.01)
        k.cbox((x, 0, 0.30), (0.2, 2.3, 0.18))
    return k


# ================================================================ TARGET
def _bull(k, O, N, rs, t=0.005):
    """同心円の的 (塗り分けを薄板で重ねる)"""
    O, N = np.asarray(O, float), unit(N)
    for i, (r, m) in enumerate(rs):
        k.cyl(O + N * (t * i * 0.7), O + N * t * (i + 1), r, m, 28)


@mesh
def Target_Stand():
    """倒れる的の台。蝶番は z=0.30"""
    k = Kit("SM_Target_Stand", ao=0.35, grime=low(0, 0.4, 0.6), moss=low(0, 0.15, 0.4))
    for y in (-0.34, 0.34):
        k.beam((-0.55, y, 0.05), (0.34, y, 0.05), 0.12, 0.10, OAK, 0.012, jit=0.004)
    for x in (-0.44, 0.22):
        k.beam((x, -0.44, 0.115), (x, 0.44, 0.115), 0.11, 0.05, OAK, 0.008, jit=0.003)
        for y in (-0.34, 0.34):
            k.nut((x, y, 0.140), Z, 0.013)
    k.box((0.0, 0, 0.155), (0.22, 0.62, 0.05), IRON, 0.008)
    k.box((0.0, 0, 0.100), (0.16, 0.50, 0.08), OAK, 0.008)
    for s in (-1, 1):
        k.prism(rounded([(-0.09, 0), (0.09, 0), (0.035, 0.155), (-0.035, 0.155)], [0, 0, 0.03, 0.03], 4), 0.022, IRON, (0, s * 0.235, 0.175), X, Z, 0.003)
        k.nut((0, s * 0.246, 0.30), Y * s, 0.016)
        k.pipe([(-0.36, s * 0.235, 0.15), (-0.16, s * 0.235, 0.21), (-0.09, s * 0.235, 0.205)], 0.010, IRON, 6)
    k.cyl((0, -0.27, 0.30), (0, 0.27, 0.30), 0.014, IRON, 10)
    for y0 in (-0.17, 0.09):                                                                          # 起き上がりばね
        k.pipe([V3(0.026 * math.cos(a), y0 + 0.08 * a / (TAU * 6), 0.30 + 0.026 * math.sin(a)) for a in np.linspace(0, TAU * 6, 49)], 0.0045, IRON, 5)
    k.box((0.10, 0, 0.215), (0.02, 0.50, 0.14), OCHRE, 0.004, rot=frame((1, 0, 0.3)))                   # 弾よけ板
    k.beam((-0.42, 0, 0.14), (-0.42, 0, 0.215), 0.14, 0.30, OAK, 0.01, up=Y)                           # 倒れた板の受け
    k.cbox((-0.10, 0, 0.09), (0.90, 0.80, 0.18))
    k.cbox((0.0, 0, 0.24), (0.2, 0.52, 0.16))
    return k


@mesh
def Target_Plate():
    """倒れる的の板。原点 = 下端の蝶番 (軸 Y)。+X が表"""
    k = Kit("SM_Target_Plate", ao=0.2, ground=False, floor="Metal", grime=lambda W: 0.2 + 0 * W[:, 0])
    H = [(0.13, 0.03), (0.15, 0.09), (0.24, 0.17), (0.295, 0.30), (0.295, 0.48), (0.345, 0.50), (0.345, 0.62), (0.295, 0.64), (0.295, 0.80), (0.24, 0.93),
         (0.10, 0.99), (0.10, 1.04), (0.155, 1.07), (0.185, 1.30), (0.235, 1.33), (0.16, 1.41), (0.045, 1.45), (0.045, 1.50)]
    P = rounded(H + [(-y, z) for y, z in reversed(H)], 0.018, 2)
    k.prism(P, 0.014, OCHRE, (0, 0, 0), Y, Z, 0.002)
    k.prism([(y * 0.90, 0.765 + (z - 0.765) * 0.965) for y, z in P], 0.006, PLAIN, (0.0085, 0, 0), Y, Z, 0.001)
    _bull(k, (0.0095, 0, 0.55), X, ((0.215, OXIDE), (0.160, PLAIN), (0.105, OXIDE), (0.050, OCHRE)))
    _bull(k, (0.0095, 0, 1.205), X, ((0.100, OXIDE), (0.050, OCHRE)))
    for y in (-0.12, 0.12):
        k.cyl((0, y - 0.05, 0), (0, y + 0.05, 0), 0.024, IRON, 12)
        k.box((-0.012, y, 0.11), (0.012, 0.07, 0.22), IRON, 0.003)
        for z in (0.12, 0.19):
            k.rivet((0.011, y, z), X, 0.010, IRON)
    k.box((-0.018, 0, 0.70), (0.022, 0.05, 1.20), IRON, 0.004)
    k.box((-0.0165, 0, 0.45), (0.018, 0.50, 0.05), IRON, 0.004)
    k.box((-0.0165, 0, 0.86), (0.018, 0.48, 0.05), IRON, 0.004)
    r = k.rng
    for i in range(9):                                                                                # 弾着のへこみ
        y, z = r.normal(0, 0.11), 0.55 + r.normal(0, 0.13)
        k.lathe((0.0105 if math.hypot(y, z - 0.55) > 0.22 else 0.0235, y, z), X, [(0, 0.018), (0.003, 0.014), (0.0015, 0.007)], IRON, 8)
    k.cbox((0, 0, 0.53), (0.045, 0.62, 1.0))
    k.cbox((0, 0, 1.23), (0.045, 0.43, 0.44))
    return k


@mesh
def Target_Swing():
    """吊り下げ的。原点 = 上の揺れ軸 (Y), 板の中心は 0.95 下"""
    k = Kit("SM_Target_Swing", ao=0.2, ground=False, grime=lambda W: 0.2 + 0 * W[:, 0])
    for s in (-1, 1):
        k.torus((0, s * 0.16, -0.015), X, 0.028, 0.008, IRON, 12, 5)
        k.pipe([(0, s * 0.16, -0.04), (0, s * 0.16, -0.70)], 0.008, IRON, 6)
        k.torus((0, s * 0.16, -0.72), X, 0.022, 0.007, IRON, 10, 5)
        k.nut((0.010, s * 0.16, -0.755), X, 0.012)
    k.cyl((-0.008, 0, -0.95), (0.008, 0, -0.95), 0.27, OCHRE, 36, ch=0.002)
    _bull(k, (0.0075, 0, -0.95), X, ((0.245, PLAIN), (0.185, OXIDE), (0.125, PLAIN), (0.065, OCHRE)))
    k.arc((-0.004, 0, -0.95), X, Z, 0.262, 0.278, 0.022, IRON, n=36)
    r = k.rng
    for i in range(6):
        y, z = r.normal(0, 0.09), -0.95 + r.normal(0, 0.09)
        k.lathe((0.0215, y, z), X, [(0, 0.017), (0.003, 0.013), (0.0015, 0.006)], IRON, 8)
    k.chull([(x, 0.27 * math.cos(a), -0.95 + 0.27 * math.sin(a)) for a in np.arange(10) * TAU / 10 for x in (-0.02, 0.025)])
    return k


@mesh
def Target_Gallows():
    """吊り下げ的の架台。揺れ軸は z=2.02"""
    k = Kit("SM_Target_Gallows", ao=0.5, wall="Wood", floor="Wood", grime=low(0, 0.5, 0.6), moss=low(0, 0.3, 0.5))
    for s in (-1, 1):
        y = s * 0.62
        k.beam((-0.50, y, 0.06), (0.50, y, 0.06), 0.13, 0.12, OAK, 0.014, jit=0.004)
        k.beam((0, y, 0.10), (0, y, 2.10), 0.12, 0.12, OAK, 0.012, up=X, n=2, bow=0.01)
        for sx in (-1, 1):
            k.beam((sx * 0.42, y, 0.12), (sx * 0.05, y, 0.75), 0.08, 0.08, OAK, 0.008)
        k.beam((0, y, 1.66), (0, y - s * 0.36, 2.05), 0.08, 0.08, OAK, 0.008, up=X)
        k.torus((0, s * 0.16, 2.045), X, 0.028, 0.008, IRON, 12, 5)
        k.nut((0.062, y, 2.12), X, 0.016)
        k.cbox((0, y, 1.05), (0.13, 0.13, 2.1))
        k.cbox((0, y, 0.06), (1.0, 0.13, 0.12))
    k.beam((0, -0.82, 2.14), (0, 0.82, 2.14), 0.13, 0.15, OAK, 0.016, n=2, sag=0.008)
    k.beam((0, -0.60, 0.17), (0, 0.60, 0.17), 0.09, 0.10, OAK, 0.01)
    k.cbox((0, 0, 2.14), (0.13, 1.64, 0.15))
    k.hook((0, 0, 2.05))
    return k


# ================================================================ WATERFALL
def _curtain(k, w, h, strips, throw, seed):
    """水の幕。UV0: U=0..1 (帯の幅), V は UE で上 0 → 下 1。UV1: 実寸/4 m。頂点カラー G=泡 B=濡れ A=不透明度"""
    r = np.random.default_rng(seed)
    if FALL not in k.mats:
        k.mats.append(FALL)
    rows, cols = 13, 4
    for (cx, sw, dx) in strips:
        ph = r.uniform(0, 6)
        top = r.uniform(0.0, 0.05)
        V, base = [], k.nv
        for i in range(rows):
            t = (i / (rows - 1)) ** 1.25
            z = -top - (h - top) * t
            x = throw * math.sqrt(t) + dx * (0.25 + t) + 0.10 * math.sin(t * 7 + ph) * t
            ww = sw * (1.0 - 0.10 * t + 0.10 * math.sin(t * 5 + ph))
            for j in range(cols + 1):
                u = j / cols
                V.append((x + 0.10 * math.sin(u * math.pi) + 0.06 * math.sin(u * 9 + t * 11 + ph) * t, cx + (u - 0.5) * ww + 0.05 * math.sin(t * 9 + ph + u * 2), z))
        for i in range(rows - 1):
            for j in range(cols):
                a = i * (cols + 1) + j
                k.f.append((base + a, base + a + cols + 1, base + a + cols + 2, base + a + 1))
                k.m.append(k.mats.index(FALL))
                for ii, jj in ((i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1)):
                    q = (ii / (rows - 1)) ** 1.25
                    k.uv.append((jj / cols, 1.0 - q))
                    k.uv1.append(((cx + (jj / cols - 0.5) * sw) / 4.0, 1.0 - q * h / 4.0))
        n = len(V)
        T = np.repeat([(i / (rows - 1)) ** 1.25 for i in range(rows)], cols + 1)
        E = np.tile([math.sin(math.pi * min(max(j / cols, 0.04), 0.96)) for j in range(cols + 1)], rows)
        k.v.append(np.array(V))
        k.g.append(np.clip(0.25 + 0.65 * T + 0.25 * (1 - E), 0, 1))
        k.b.append(np.full(n, 1.0))
        k.a.append(np.clip(E * 1.3, 0, 1) * np.clip((1 - T) * 5, 0.0, 1))
        k.nv += n
    k.two_sided = True


@mesh
def Fall_A():
    """大滝 8x24。原点 = 落ち口の縁の中央, +X へ放物線を描く"""
    k = Kit("SM_Fall_A", flags=["NoHook", "NoWallRun"])
    _curtain(k, 8, 24, [(-2.7, 2.9, 0.0), (0.1, 3.1, 0.08), (2.75, 2.8, 0.02), (-1.45, 2.2, 0.45), (1.55, 2.4, 0.50), (-3.4, 1.2, 0.30), (3.45, 1.1, 0.28), (0.1, 1.5, 0.75)], 2.2, 11)
    return k


@mesh
def Fall_B():
    """小滝 2x10"""
    k = Kit("SM_Fall_B", flags=["NoHook", "NoWallRun"])
    _curtain(k, 2, 10, [(-0.42, 1.2, 0.0), (0.45, 1.15, 0.05), (0.02, 0.9, 0.22), (-0.75, 0.55, 0.14)], 1.0, 23)
    return k


@mesh
def Splash_Ring():
    """滝つぼの泡の輪 (9x5, 水面に置く)。UV0: U=周方向, V=内 0 → 外 1"""
    k = Kit("SM_Splash_Ring", flags=["NoHook", "NoWallRun"])
    r = k.rng
    k.mats.append(FALL)
    n = 28
    jag = 0.05 * np.sin(np.arange(n) * TAU / n * 3 + 0.7) + 0.045 * np.sin(np.arange(n) * TAU / n * 5 + 2.1) + r.uniform(-0.025, 0.025, n)

    def sheet(prof, op, layer):
        base, V, A = k.nv, [], []
        for i, (q, z) in enumerate(prof):
            for j in range(n + 1):
                a = TAU * (j % n) / n
                s = 1 + jag[(j + layer * 5) % n] * (0.4 + i * 0.4)
                V.append((2.5 * q * s * math.cos(a), 4.5 * q * s * math.sin(a), z * (1 + 1.5 * jag[(j * 3 + layer) % n])))
                A.append(op[i])
        for i in range(len(prof) - 1):
            for j in range(n):
                a = base + i * (n + 1) + j
                k.f.append((a, a + n + 1, a + n + 2, a + 1))
                k.m.append(0)
                for ii, jj in ((i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1)):
                    k.uv.append((jj / n * 4, 1.0 - ii / (len(prof) - 1)))
                    k.uv1.append((jj / n * 5.6, ii * 0.3))
        k.v.append(np.array(V))
        m = len(V)
        k.g.append(np.full(m, 1.0))
        k.b.append(np.full(m, 1.0))
        k.a.append(np.array(A))
        k.nv += m
    sheet([(0.22, 0.10), (0.42, 0.34), (0.62, 0.20), (0.82, 0.07), (1.0, 0.03)], (0.5, 1, 0.9, 0.55, 0.0), 0)
    sheet([(0.30, 0.02), (0.36, 0.75), (0.46, 1.25)], (0.8, 0.5, 0.0), 1)                               # 立ち上がる飛沫
    sheet([(0.50, 0.02), (0.60, 0.40), (0.72, 0.62)], (0.7, 0.4, 0.0), 2)
    k.two_sided = True
    return k


# ================================================================ JSON
def part(name, mesh_, parent=None, attach=(0, 0, 0), motion=None, **kw):
    m = None
    if motion:
        ty, ax, lo, hi = motion
        ax = unit(ax)
        a = (ax[0], -ax[1], ax[2]) if ty == "translate" else (-ax[0], ax[1], -ax[2])
        m = dict(type=ty, axis=[round(float(v), 5) + 0.0 for v in a], min=lo, max=hi)
    return dict(name=name, mesh=mesh_, parent=parent, attach=ue_loc(attach), motion=m, **kw)


def devices():
    """LIFT は柱 20 段 = 100 m, 停止階の最上 9200 cm を前提にした値。短くするなら Counter の z = 最上階 + 200 cm, Head の z = 柱の長さ"""
    P = lambda **k: {n: ue_loc(v) for n, v in k.items()}
    lever = V3(0.115, 0.46, 1.020)
    a = math.radians(LEVER_REST)
    grip = lever + V3(math.sin(a), 0, math.cos(a)) * 0.365
    wn = unit((0.153, 0, 0.353))
    wpos = V3(0.298, 0, 0.947) + (V3(-0.055, 0, 1.100) - V3(0.298, 0, 0.947)) * 0.52 + Y * -0.44 + wn * 0.066
    hz = 6.0 + TIPZ
    return {
        "LIFT": dict(display_ja="壁の昇降機", parts=[
            part("Mast", "SM_Lift_Mast_5m", repeat=dict(step=[0, 0, 500], count=20)), part("Car", "SM_Lift_Car", None, (0, 0, 0.34), ("translate", Z, 0, 9200)),
            part("Counter", "SM_Lift_Counter", None, (0, 2.27, 94.0), ("translate", -Z, 0, 9200)), part("Head", "SM_Lift_Head", None, (0, 0, 100.0))],
            points=P(floor=(0, 0, 0.34), sheave=(0, 1.885, 100.72), cable_car=(0, 1.5, 3.1), cable_counter=(0, 2.27, 95.0), hook=(0, 0, 2.86), motor=(0, 0.95, 0.0))),
        "ZIP": dict(display_ja="索道", parts=[part("Post", "SM_Zip_Post"), part("Handle", "SM_Zip_Handle", None, (0.45, 0, 2.822), ("translate", X, 0, 100000))],
                    points=P(cable=(0.03, 0, 2.822), grab=(0.45, 0, 2.822 - 0.36), grab_l=(0.45, 0.13, 2.822 - 0.36), grab_r=(0.45, -0.13, 2.822 - 0.36))),
        "WHEEL": dict(display_ja="大水車", parts=[part("Frame", "SM_Wheel_Frame"), part("Rim", "SM_Wheel_Rim", None, (0, 0, 0), ("rotate", Y, 0, 360))],
                      points=P(axle=(0, 0, 0), splash=(-1.5, 0, -5.4), top=(0, 0, 6.0))),
        "GATE": dict(display_ja="大水門", parts=[part("Frame", "SM_Gate_Frame"), part("Leaf", "SM_Gate_Leaf", None, (0, 0, 0), ("translate", Z, 0, 1400))],
                     points=P(fall=(5.8, 0, -0.5), foam=(8.3, 0, -24.08), sound=(5.0, 0, 1.0), opening=(0, 0, 10.0))),
        "SLUICE": dict(display_ja="運河の水門", parts=[part("Frame", "SM_Sluice_Frame"), part("Leaf", "SM_Sluice_Leaf", None, (0, 0, 0), ("translate", Z, 0, 380))],
                       points=P(fall=(0.6, 0, 2.0), foam=(2.2, 0, 2.05), sound=(0.6, 0, 1.6), wheel=(0.78, -0.10, 7.77), walkway=(1.06, 0, 7.0))),
        "VENT": dict(display_ja="蒸気口", parts=[part("Base", "SM_Vent_Base")], points=P(nozzle=(0, 0, 0.17), launch=(0, 0, 0.16))),
        "TANK": dict(display_ja="圧力タンク", parts=[part("Tank", "SM_Tank")], broken="SM_Tank_Broken",
                     points=P(center=(0, 0, 0.8), valve=(0, 0, 1.60), blast=(0, 0, 0.9), gauge=(0.19, -0.17, 1.61))),
        "CRANE": dict(display_ja="踏み車起重機", parts=[
            part("Base", "SM_Crane_Base"), part("Treadwheel", "SM_Crane_Treadwheel", "Base", (0, 0, 2.42), ("rotate", Y, 0, 360)),
            part("Jib", "SM_Crane_Jib", "Base", (0, 0, 6.0), ("rotate", Z, -70, 70)),
            part("Hook", "SM_Crane_Hook", "Jib", (TIP + 0.245, 0, TIPZ), ("rotate", Y, -35, 35))],
            points=P(slew=(0, 0, 6.0), tip=(TIP + 0.245, 0, hz), hook=(TIP + 0.245, 0, hz - ROPE_L - 0.92), deck=(6.0, 0, 6.0 + ROOTZ + (TIPZ - ROOTZ) * 6.4 / 12.4 + 0.21))),
        "CONSOLE": dict(display_ja="制御盤", parts=[
            part("Base", "SM_Console"), part("Lever", "SM_Console_Lever", "Base", lever, ("rotate", Y, 0, 100)),
            part("Wheel", "SM_Console_Wheel", "Base", wpos, ("rotate", wn, 0, 360))],
            points=P(lever=grip, lever_hinge=lever, wheel=wpos, lamp=(0.09, 0.02, 1.07), lamp_l=(0.09, -0.18, 1.07), lamp_r=(0.09, 0.22, 1.07), stand=(0.75, 0, 0))),
        "BELL": dict(display_ja="警鐘", parts=[
            part("Frame", "SM_Bell_Frame"), part("Bell", "SM_Bell", "Frame", (0, 0, 2.05), ("rotate", Y, -38, 38)),
            part("Clapper", "SM_Bell_Clapper", "Bell", (0, 0, -0.42), ("rotate", Y, -14, 14))], points=P(yoke=(0, 0, 2.05), center=(0, 0, 1.15), mouth=(0, 0, 0.48))),
        "TARGET": dict(display_ja="訓練標的", parts=[part("Stand", "SM_Target_Stand"), part("Plate", "SM_Target_Plate", "Stand", (0, 0, 0.30), ("rotate", -Y, 0, 88))],
                       points=P(center=(0.02, 0, 0.85), bonus=(0.02, 0, 1.505), hinge=(0, 0, 0.30))),
        "TARGET_SWING": dict(display_ja="吊り標的", parts=[part("Gallows", "SM_Target_Gallows"), part("Swing", "SM_Target_Swing", "Gallows", (0, 0, 2.02), ("rotate", Y, -55, 55))],
                             points=P(center=(0.02, 0, 1.07), pivot=(0, 0, 2.02))),
    }


def write_devices():
    for i, d in devices().items():
        write_json(f"gimmicks/{i}.json", dict(id=i, **d))


def ue2b(p):
    return Vector((p[0] / 100, -p[1] / 100, p[2] / 100))


def pose(dev, obs, at=(0, 0, 0), yaw=0.0, amount=0.0, skip=()):
    """JSON の値だけを使って組み立てる (JSON の検算を兼ねる)。amount は 0..1 または部品別 dict"""
    W, out = {}, []
    root = Matrix.Translation(Vector(at)) @ Matrix.Rotation(math.radians(yaw), 4, "Z")
    for p in dev["parts"]:
        M = (W[p["parent"]] if p["parent"] else root) @ Matrix.Translation(ue2b(p["attach"]))
        mo = p["motion"]
        if mo:
            t = amount.get(p["name"], 0.0) if isinstance(amount, dict) else amount
            v = mo["max"] * t if t >= 0 else mo["min"] * -t
            ax = Vector(mo["axis"])
            if mo["type"] == "translate":
                M = M @ Matrix.Translation(Vector((ax.x, -ax.y, ax.z)) * v / 100)
            else:
                M = M @ Matrix.Rotation(math.radians(v), 4, Vector((-ax.x, ax.y, -ax.z)))
        W[p["name"]] = M
        if p["mesh"] in skip or p["mesh"] not in obs:
            continue
        out.append(inst(obs[p["mesh"]], M))
    return out, W


def inst(ob, M):
    o = bpy.data.objects.new(ob.name + "_i", ob.data)
    link(o)
    o.matrix_world = M if isinstance(M, Matrix) else Matrix.Translation(Vector(M))
    return o


# ================================================================ 撮影
def ground(size, z=0.0, mat="MI_Cobble", holes=None):
    k = Kit("GND")
    TILE.setdefault("Cobble", 2.0)
    n = 8
    x0, x1, y0, y1 = size
    k.loft([[(x0 + (x1 - x0) * i / n, y1, z - 0.3), (x0 + (x1 - x0) * i / n, y0, z - 0.3), (x0 + (x1 - x0) * i / n, y0, z), (x0 + (x1 - x0) * i / n, y1, z)] for i in range(n + 1)], mat, tint=0.7)
    return k.build(rays=4)


def slab(name, c, s, mat, moss=0.0, tint=0.7):
    k = Kit(name)
    k.box(c, s, mat, 0.02, n=6, moss=moss, tint=tint)
    return k.build(rays=4)


def person(at):
    """1.75 m の背比べ用の杭"""
    k = Kit("REF")
    k.cyl((*at[:2], at[2]), (*at[:2], at[2] + 1.45), 0.17, "MI_CanvasCloth_Indigo", 10, r2=0.20)
    k.lathe((*at[:2], at[2] + 1.48), Z, [(0, 0.07), (0.08, 0.11), (0.2, 0.11), (0.27, 0.05)], LEATHER, 10)
    return k.build(rays=4)


def clear_instances():
    for o in list(bpy.data.objects):
        if o.name.split(".")[0].endswith("_i") or o.name.split(".")[0] in ("GND", "REF") or o.name.startswith("CTX"):
            bpy.data.objects.remove(o)


def water(size, z):
    x0, x1, y0, y1 = size
    m = flat_mat("CTX_water", (0.012, 0.045, 0.042), 0.07)
    return mesh_obj("CTX_water", [(x0, y0, z), (x1, y0, z), (x1, y1, z), (x0, y1, z)], [(0, 1, 2, 3)], m)


def quick(path, res, sun):
    """Cycles を使わない確認用の簡易描画 (Z バッファ, 1 スレッド)。形・姿勢・すき間の点検用"""
    from PIL import Image
    W, H = res
    cam = bpy.context.scene.camera
    M = np.array(cam.matrix_world.inverted())
    f = cam.data.lens / 36.0 * W
    zb = np.full((H, W), 1e9)
    im = np.tile(np.linspace((150, 175, 205), (205, 205, 200), H)[:, None, :], (1, W, 1))
    e, a = math.radians(sun[0]), math.radians(sun[1])
    L = V3(math.sin(a) * math.cos(e), math.cos(a) * math.cos(e), math.sin(e))
    base = dict(TimberOak=(.36, .25, .16), WoodPlank=(.36, .30, .24), StoneAshlar=(.5, .5, .47), StoneTrim=(.58, .56, .5), StoneRubble=(.42, .4, .36), Cobble=(.38, .38, .38),
                SteelPaint=(1, 1, 1), WoodPaint=(1, 1, 1), IronForged=(.17, .17, .18), BrassAged=(.62, .45, .2), IronRust=(.35, .2, .13), BrickOld=(.45, .25, .2))
    for ob in bpy.context.scene.objects:
        if ob.type != "MESH" or ob.hide_render:
            continue
        me = ob.data
        me.calc_loop_triangles()
        n = len(me.vertices)
        co = np.empty(n * 3)
        me.vertices.foreach_get("co", co)
        w = np.c_[co.reshape(-1, 3), np.ones(n)] @ np.array(ob.matrix_world).T
        c = (w @ M.T)[:, :3]
        T = np.empty(len(me.loop_triangles) * 3, int)
        me.loop_triangles.foreach_get("vertices", T)
        T = T.reshape(-1, 3)
        mi = np.empty(len(T), int)
        me.loop_triangles.foreach_get("material_index", mi)
        cols = []
        for m in me.materials:
            t = np.array(_TINT.get(m.name, (1, 1, 1))) ** 0.6
            cols.append(np.array(base.get(m.name[3:].split("_")[0], (.4, .5, .55))) * t if m.name not in (LAMP, LANTERN) else V3(1.3, 1.0, .5))
        cols = np.array(cols or [(.1, .25, .27)])
        ao = np.ones(n)
        if "Col" in me.color_attributes:
            b = np.empty(n * 4)
            me.color_attributes["Col"].data.foreach_get("color", b)
            ao = b.reshape(-1, 4)[:, 0]
        P = w[T][:, :, :3]
        N = np.cross(P[:, 1] - P[:, 0], P[:, 2] - P[:, 0])
        N /= np.maximum(np.linalg.norm(N, axis=1, keepdims=True), 1e-12)
        sh = 0.35 + 0.18 * N[:, 2] + 0.85 * np.clip(N @ L, 0, 1)
        C = c[T]
        ok = np.all(C[:, :, 2] < -0.05, axis=1)
        sx = W / 2 + f * C[:, :, 0] / -np.minimum(C[:, :, 2], -0.05)
        sy = H / 2 - f * C[:, :, 1] / -np.minimum(C[:, :, 2], -0.05)
        iz = 1 / -np.minimum(C[:, :, 2], -0.05)
        for k in np.nonzero(ok)[0]:
            x, y = sx[k], sy[k]
            x0, x1 = max(int(x.min()), 0), min(int(x.max()) + 2, W)
            y0, y1 = max(int(y.min()), 0), min(int(y.max()) + 2, H)
            if x0 >= x1 or y0 >= y1:
                continue
            d = (x[1] - x[0]) * (y[2] - y[0]) - (x[2] - x[0]) * (y[1] - y[0])
            if abs(d) < 1e-9:
                continue
            gx, gy = np.meshgrid(np.arange(x0, x1) + .5, np.arange(y0, y1) + .5)
            u = ((gx - x[0]) * (y[2] - y[0]) - (x[2] - x[0]) * (gy - y[0])) / d
            v = ((x[1] - x[0]) * (gy - y[0]) - (gx - x[0]) * (y[1] - y[0])) / d
            q = (1 - u - v) * iz[k, 0] + u * iz[k, 1] + v * iz[k, 2]
            z = 1 / np.maximum(q, 1e-9)
            z0 = zb[y0:y1, x0:x1]
            hit = (u >= 0) & (v >= 0) & (u + v <= 1) & (z < z0)
            if hit.any():
                z0[hit] = z[hit]
                o = ao[T[k]]
                g = 0.35 + 0.65 * ((1 - u - v) * o[0] + u * o[1] + v * o[2])
                im[y0:y1, x0:x1][hit] = (255 * np.clip(cols[min(mi[k], len(cols) - 1)] * sh[k], 0, 1) ** 0.8)[None] * g[hit][:, None]
    Image.fromarray(np.clip(im, 0, 255).astype(np.uint8)).save(path)


class Lease:
    """撮影枠を 1 回借りたら 60 秒までは続けて撮る (1 枚ごとの順番待ちを減らす)"""

    def __init__(self):
        self.h, self.t = None, 0.0

    def __enter__(self):
        if self.h is None:
            self.h = heavy("gimmicks")
            self.h.__enter__()
            self.t = time.time()

    def __exit__(self, *e):
        if time.time() - self.t > 60:
            self.close()

    def close(self):
        if self.h is not None:
            self.h.__exit__(None, None, None)
            self.h = None


def shots(ids, obs, res=(820, 480), spp=12, fast=False):
    """1 枚に静止位置と最大動作位置を並べて撮る"""
    from twlib.shot import _scene
    D = devices()
    lease = Lease()

    def shot(name, cam, tgt, lens=32, sun=(18, 60), r=None):
        world_sky(sun[0], sun[1], 0.28, 0.9)
        bpy.context.scene.view_settings.exposure = -0.2
        camera(cam, tgt, lens, clip=(0.02, 800))
        if fast:
            bpy.context.view_layer.update()
            quick(PREVIEW / f"q_{name}.png", r or res, sun)
            print("quick", name, flush=True)
            return
        s = _scene(spp, r or res)
        s.render.filepath = str(PREVIEW / f"{name}.png")
        with lease:
            bpy.ops.render.render(write_still=True)
        print("shot", name, flush=True)

    for ob in obs.values():
        ob.hide_render = True
    I = lambda n, at, sc=(1, 1, 1): inst(obs[n], Matrix.Translation(Vector(at)) @ Matrix.Diagonal((*sc, 1)))
    for i in ids:
        clear_instances()
        if i == "LIFT":
            ground((-3.6, 14, -14, 20))
            slab("CTX_wall", (-5.1, 3, 9), (3, 36, 22), ASHLAR, 0.3)
            for y, amt in ((0, 0.0), (6.4, 0.055)):
                pose(D[i], obs, (0, y, 0), amount=amt, skip=("SM_Lift_Mast_5m", "SM_Lift_Head", "SM_Lift_Counter"))
                I("SM_Lift_Counter", (0, y + 2.27, 7.6 - amt * 92))       # 撮影用に柱を 10 m へ縮めた位置
                for z in (0, 5):
                    I("SM_Lift_Mast_5m", (0, y, z))
                    I("SM_Lift_Tie", (0, y, z + 4.3))
                I("SM_Lift_Head", (0, y, 10))
            person((2.6, 1.6, 0))
            shot("LIFT", (13.5, 9.0, 1.65), (-0.6, 3.0, 4.6), 24, (18, 70))
        elif i == "ZIP":
            slab("CTX_roof", (0, 0, -0.2), (5, 6, 0.4), PLANK, 0.1)
            pose(D[i], obs)
            for y in (0,):
                k = Kit("CTX_cable")
                k.pipe([(0.03, y, 2.822), (30, y, 2.0)], 0.011, IRON, 6)
                k.build(4)
            shot("ZIP", (3.4, 1.9, 1.65), (0.1, 0, 1.6), 28, (18, 70), (600, 480))
        elif i == "WHEEL":
            water((-30, 30, -30, 30), -5.65)
            slab("CTX_q1", (0, 7.2, -4.8), (40, 9, 8.2), ASHLAR, 0.5)
            pose(D[i], obs, amount=9 / 360)
            person((5.2, 0.2, 0.0))
            shot("WHEEL", (10.6, -6.6, 1.9), (2.6, 0, -0.2), 22, (18, 120))
        elif i == "GATE":
            water((-30, 60, -60, 60), -24)
            for y in (-26, 0, 26):
                slab("CTX_w", (-2.2, y, 5), (6, 12.3, 60), ASHLAR, 0.4)
            for y, amt in ((-13, 0.0), (13, 1.0)):
                slab("CTX_w", (-2.2, y, -12.6), (6, 13.7, 23.6), ASHLAR, 0.6)
                slab("CTX_w", (-3.6, y, 27.6), (3.2, 13.7, 13.2), ASHLAR, 0.2)
                pose(D[i], obs, (0, y, 0), amount=amt)
            I("SM_Fall_A", (1.6, 13, 0.0), (1, 1.45, 1))
            I("SM_Splash_Ring", (4.2, 13, -24), (1.3, 1.5, 1.3))
            shot("GATE", (46, 24, -6), (0, -0.5, 6), 26, (18, 55))
            clear_instances()
            pose(D[i], obs)
            shot("GATE_close", (6.0, 5.6, 6.4), (0.1, -0.4, 9.6), 24, (18, 55), (600, 480))
        elif i == "SLUICE":
            water((-30, 0.0, -14, 14), 2.0)
            water((0.0, 30, -14, 14), 1.3)
            for s in (-1, 1):
                slab("CTX_q1", (0, s * 11.0, 0), (40, 9, 14), ASHLAR, 0.5)
            pose(D[i], obs, (0, 3.25, 0), amount=0.0)
            pose(D[i], obs, (0, -3.25, 0), amount=1.0)
            person((1.0, 5.0, 7.0))
            I("SM_Splash_Ring", (2.0, -3.2, 1.3), (0.5, 0.6, 0.3))
            shot("SLUICE", (12.0, 7.8, 8.8), (0, -0.6, 5.0), 24, (18, 60))
        elif i in ("VENT", "TANK", "RING"):
            if "PROPS" in D:
                continue
            D["PROPS"] = 1
            ground((-6, 6, -6, 8))
            slab("CTX_w", (-1.6, 1, 1.5), (1.0, 14, 5), ASHLAR, 0.2)
            pose(D["VENT"], obs, (0.55, -1.45, 0))
            pose(D["TANK"], obs, (0.1, 0.35, 0))
            I("SM_Tank_Broken", (0.0, 2.2, 0))
            I("SM_Ring_Wall", (-1.1, -0.45, 1.9))
            I("SM_Ring_Hang", (-0.6, -1.6, 3.0))
            shot("PROPS", (4.2, 0.2, 1.65), (-0.1, 0.2, 0.85), 28, (18, 75))
        elif i == "CRANE":
            ground((-14, 40, -2.4, 50))
            water((-40, 60, -60, -2.4), -5)
            slab("CTX_q", (13, -2.8, -3.4), (54, 0.8, 6.8), ASHLAR, 0.6)
            pose(D[i], obs)
            pose(D[i], obs, (-9, 17, 0), amount={"Jib": -1.0, "Hook": 0.4, "Treadwheel": 0.1})
            person((4.4, 2.8, 0))
            shot("CRANE", (17.5, 17.0, 1.65), (0.8, 3.6, 5.0), 22, (18, 70))
            shot("CRANE_deck", (-1.9, 1.35, 9.2), (6.5, 0, 7.7), 22, (18, 40), (600, 480))
        elif i == "CONSOLE":
            ground((-4, 4, -4, 4), 0, "MI_StoneTrim")
            slab("CTX_w", (-1.2, 0, 1.4), (0.5, 6, 2.8), "MI_BrickOld")
            pose(D[i], obs, (0, -0.85, 0))
            pose(D[i], obs, (0, 0.85, 0), amount={"Lever": 1.0, "Wheel": 0.3})
            shot("CONSOLE", (2.0, 0.55, 1.65), (0.0, 0.05, 0.95), 26, (22, 80))
            shot("CONSOLE_close", (0.70, 1.45, 1.45), (0.02, 0.98, 1.12), 30, (22, 80), (600, 480))
        elif i == "BELL":
            slab("CTX_f", (0, 0, -0.1), (7, 9, 0.2), PLANK)
            pose(D[i], obs, (0, -1.6, 0))
            pose(D[i], obs, (0, 1.6, 0), amount={"Bell": 1.0, "Clapper": -1.0})
            shot("BELL", (4.8, 2.7, 1.65), (0, 0.1, 1.15), 28, (18, 70))
        elif i == "TARGET":
            ground((-6, 6, -6, 6))
            pose(D["TARGET"], obs, (0, 0.75, 0))
            pose(D["TARGET"], obs, (0, -0.45, 0), amount=1.0)
            pose(D["TARGET_SWING"], obs, (-0.6, 2.4, 0))
            pose(D["TARGET_SWING"], obs, (-0.6, -2.0, 0), amount=0.7)
            shot("TARGET", (4.3, 0.9, 1.65), (0, 0.2, 0.95), 28, (18, 80))
    lease.close()


SETS = dict(LIFT="SM_Lift", ZIP="SM_Zip", WHEEL="SM_Wheel", GATE="SM_Gate", SLUICE="SM_Sluice", VENT="SM_Vent", TANK="SM_Tank", CRANE="SM_Crane",
            CONSOLE="SM_Console", BELL="SM_Bell", TARGET="SM_Target", RING="SM_Ring", FALL="SM_Fall")


def check_fight(n, k):
    """別の部材どうしが同じ向き・同じ平面で重なる場所 (ちらつきの原因) を探す"""
    V = np.vstack(k.v)
    G = {}
    for f, e in zip(k.f, k.fe):
        P = V[list(f)]
        c = P.mean(0)
        nn = np.cross(P - c, np.roll(P, -1, 0) - c).sum(0)
        A = np.linalg.norm(nn) / 2
        if A < 2e-4:
            continue
        nn /= 2 * A
        if nn[np.argmax(np.abs(nn))] < 0:
            nn = -nn                                         # 向きは後で部材中心から判定
        G.setdefault((*np.round(nn, 2), round(float(c @ nn) / 0.0015)), []).append((e, P, nn, c, A))
    cen = {}
    for f, e in zip(k.f, k.fe):
        cen.setdefault(e, []).append(V[list(f)].mean(0))
    cen = {e: np.mean(q, 0) for e, q in cen.items()}
    bad = []
    for g in G.values():
        for i in range(len(g)):
            for j in range(i + 1, len(g)):
                (e1, P, nn, c, A), (e2, Q, _, d, B) = g[i], g[j]
                if e1 == e2 or np.any(P.min(0) > Q.max(0) + 1e-4) or np.any(Q.min(0) > P.max(0) + 1e-4):
                    continue
                if ((c - cen[e1]) @ nn) * ((d - cen[e2]) @ nn) <= 0:
                    continue                                 # 向かい合わせの接触面は見えない
                u = unit(P[1] - P[0])
                w = np.cross(nn, u)
                a2, b2 = np.c_[P @ u, P @ w], np.c_[Q @ u, Q @ w]
                lo, hi = np.maximum(a2.min(0), b2.min(0)), np.minimum(a2.max(0), b2.max(0))
                if np.any(hi - lo < 0.004):
                    continue
                pt = lo + (hi - lo) * np.random.default_rng(1).random((40, 2))

                def ins(R, p):
                    x1, y1 = R[:, 0][:, None], R[:, 1][:, None]
                    x2, y2 = np.roll(R[:, 0], -1)[:, None], np.roll(R[:, 1], -1)[:, None]
                    with np.errstate(divide="ignore", invalid="ignore"):
                        return (((y1 > p[:, 1]) != (y2 > p[:, 1])) & (p[:, 0] < (x2 - x1) * (p[:, 1] - y1) / (y2 - y1) + x1)).sum(0) % 2 == 1
                fr = (ins(a2, pt) & ins(b2, pt)).mean()
                ar = fr * np.prod(hi - lo)
                if ar > 3e-4:
                    bad.append((round(float(ar), 4), [round(float(q), 2) for q in (c + d) / 2]))
    bad.sort(key=lambda q: -q[0])
    if bad:
        print(f"    coplanar {len(bad)}", bad[:7], flush=True)


def check_play(n, k, ob):
    """足場点の真下に見た目の面と衝突面の両方があるか、衝突形状が見た目からはみ出していないかを調べる"""
    from mathutils.bvhtree import BVHTree
    vis = BVHTree.FromObject(ob, bpy.context.evaluated_depsgraph_get())
    for c in k.meta["perch"]:
        p = ue2b(c) + Vector((0, 0, 0.5))
        h = vis.ray_cast(p, Vector((0, 0, -1)), 1.5)
        top = None
        for j, pts in enumerate(k.col):
            u = ucx_hull(n, pts, 90)
            t = BVHTree.FromPolygons([v.co.copy() for v in u.data.vertices], [tuple(f.vertices) for f in u.data.polygons])
            q = t.ray_cast(p, Vector((0, 0, -1)), 1.5)
            if q[0] is not None:
                top = max(top if top is not None else -99, q[0].z)
            bpy.data.objects.remove(u)
        z = c[2] / 100
        v = h[0].z if h[0] is not None else None
        ok = v is not None and top is not None and abs(v - top) < 0.05 and abs(v - z) < 0.08
        print(f"    perch {c} visible {v if v is None else round(v, 3)} ucx {top if top is None else round(top, 3)} {'ok' if ok else 'BAD'}", flush=True)
    if k.col:
        A = np.array([q for c in k.col for q in c])
        V = np.array([v.co for v in ob.data.vertices])
        print("    ucx-visible bounds", np.round(A.min(0) - V.min(0), 3), np.round(A.max(0) - V.max(0), 3), flush=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--only", default="")
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--shots", action="store_true", help="書き出したうえで撮影もする")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--quick", action="store_true", help="--preview を簡易描画で行う")
    ap.add_argument("--spp", type=int, default=20)
    ap.add_argument("--rays", type=int, default=28)
    a = ap.parse_args()
    a.preview = a.preview or a.quick
    reset(1)
    sel = [s for s in a.only.split(",") if s]
    ids = [s for s in sel if s in SETS] or ([] if sel else list(SETS))
    need = {n for n in BUILD if not sel or n in sel or any(n.startswith(SETS[i]) for i in ids)}
    if "FALL" in ids or "GATE" in ids or "SLUICE" in ids:
        need |= {n for n in BUILD if n.startswith(("SM_Fall", "SM_Splash"))} if (a.preview or a.shots or "FALL" in ids) else set()
    kitp = DATA / "kit" / "gen_gimmicks.json"
    kit = json.loads(kitp.read_text()) if kitp.exists() else {}
    obs = {}
    for n in [n for n in BUILD if n in need]:
        k = BUILD[n]()
        if k.name != n:
            raise ValueError(n)
        ob = k.build(a.rays)
        if n == "SM_Gate_Leaf":
            print("  dead uv", n, fix_dead_uv(ob, lambda s: next((v for q, v in TILE.items() if s.startswith("MI_" + q)), 2.0)))
        obs[n] = ob
        lo, hi = bounds(ob)
        bm = bmesh.new()
        bm.from_mesh(ob.data)
        op = sum(1 for e in bm.edges if e.is_boundary)
        nm = sum(1 for e in bm.edges if not e.is_manifold and not e.is_boundary)
        dg = sum(1 for f in bm.faces if f.calc_area() < 1e-12)
        bm.free()
        size = [round(v, 3) for v in (hi - lo)]
        print(f"{n:24s} tris {tris(ob):6d} ucx {len(k.col):3d} slots {len(k.mats)} size {size} z {lo.z:.2f}..{hi.z:.2f} open {op} nonman {nm} degen {dg}", flush=True)
        if a.preview:
            continue
        col = [ucx_hull(n, c, j) for j, c in enumerate(k.col)]
        info = export_fbx(ob, n, col)
        for c in col:
            bpy.data.objects.remove(c)
        kit[n] = dict(k.meta, tris=info["tris"], size=info["size_cm"])
        if a.check:
            check_play(n, k, ob)
            if not k.two_sided:
                check_fight(n, k)
            r = reimport_check(n)
            main_ = next(q for q in r if not q["name"].startswith("UCX"))
            d = max(abs(main_["size_m"][i] - size[i]) for i in range(3))
            print(f"    reimport ok={d < 0.002} uv={main_['uv']} vcol={main_['vcol']} ucx={sum(q['name'].startswith('UCX') for q in r)}", flush=True)
    if not a.preview:
        write_json("kit/gen_gimmicks.json", dict(sorted(kit.items())))
        write_devices()
    if a.preview or a.shots:
        shots(ids, obs, spp=a.spp, fast=a.quick)


if __name__ == "__main__":
    main()
