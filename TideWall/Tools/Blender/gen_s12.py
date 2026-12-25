#!/usr/bin/env python
"""S12 STORMGATE (12 番ポンプ散弾銃) と 12 番実包 SM_Shell_12g / _Spent の生成

  python gen_s12.py                 全出力を作り直す (アトラス 4096)
  python gen_s12.py --preview       低解像度の確認だけ。書き出しなし
  python gen_s12.py --only gun|shell
  python gen_s12.py --block         材質なしの形状確認

寸法はすべて cm・銃空間 (O = 握把で中指が巻く中心, +X 銃口, +Y 左, +Z 上)。
twlib に渡す直前に m へ直す。
"""
import argparse
import math
import os
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
import bmesh
import numpy as np
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree
from mathutils.geometry import delaunay_2d_cdt
from scipy.interpolate import CubicSpline
from scipy.spatial import cKDTree

import twlib as tw
from twlib import *  # noqa: F401,F403

C = 0.01
T0 = time.time()


def log(*a):
    print(f"[{time.time() - T0:6.1f}s]", *a, flush=True)


# ================================================================ 主要寸法
BORE, MAG = 9.9, 6.8                    # 銃身軸・管状弾倉軸の高さ
RX0, RX1 = 0.8, 21.0                    # 機関部の後端・前端
RZ0, RZ1, HW = 5.3, 11.7, 1.82          # 機関部の下面・上面・半幅
BREECH, MUZZLE = 17.6, 64.6             # 薬室後端と銃口 = 銃身長 47.0
BUTT = -27.4                            # 床尾板の後端 → 全長 92.0
TRAVEL = 8.6                            # 先台・遊底の行程
SIGHT = 12.9                            # 照準線の高さ
GA = math.radians(18.0)
SG, CG = math.sin(GA), math.cos(GA)
SHELL_L, SHELL_SPENT = 5.7, 6.9
GRIP_END = 6.45                         # 握把木部の下端 (軸方向)
FORE = (30.0, 45.0)                     # 先台木部の前後端(静止位置)
LIFT_PIVOT = (10.75, 0.0, 6.35)
TRIG_PIVOT = (5.5, 0.0, 6.3)
SAFETY_POS = (10.15, 0.0, 4.66)
RACK_X = (11.55, 17.75)                 # 側面弾架: 実包中心の X (後列, 前列)
RACK_Z = (9.36, 6.86)                   # 同 Z (上段, 下段)
RACK_Y = 3.2
PORT = (10.6, 17.9, 8.75, 11.05)        # 排莢口 x0,x1,z0,z1
LOAD = (11.5, 19.1, 1.18)               # 装填口 x0,x1,半幅


def gp(a, b):
    """握把座標 (a=軸に沿って上, b=前) → (x, z)"""
    return a * SG + b * CG, a * CG - b * SG


# ================================================================ 形状の補助
def V(*p):
    return tuple(v * C for v in p)


def S2(pts):
    return [(p[0] * C, p[1] * C) for p in pts]


def Box(size, center, **k):
    b = k.pop("bevel", 0.0) * C
    return box(V(*size), V(*center), bevel=b, **k)


def Lathe(prof, seg=32, axis="X", center=(0, 0, 0), **k):
    return lathe([(h * C, r * C) for h, r in prof], seg, axis, V(*center), **k)


def Plate(pts, th, cy=0.0, **k):
    k["bevel"] = k.pop("bevel", 0.0) * C
    k["holes"] = [S2(h) for h in k.pop("holes", ())]
    return plate(S2(pts), th * C, cy * C, **k)


def Sweep(path, prof, **k):
    return sweep([V(*p) for p in path], S2(prof), **k)


def loft(rings, name="loft", mat=None, caps=(True, True)):
    """同じ点数の閉断面 [(x,y,z)...] を順につないだソリッド"""
    bm = bmesh.new()
    vr = [[bm.verts.new(V(*p)) for p in r] for r in rings]
    n = len(rings[0])
    for a, b in zip(vr[:-1], vr[1:]):
        for i in range(n):
            j = (i + 1) % n
            bm.faces.new((a[i], a[j], b[j], b[i]))
    if caps[0]:
        bm.faces.new(vr[0])
    if caps[1]:
        bm.faces.new(vr[-1])
    return from_bmesh(name, bm, mat)


def arc(cx, cy, r, a0, a1, n):
    """角度(度)の円弧。両端を含む n+1 点"""
    return [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / n)),
             cy + r * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)]


def obround(cx, cy, length, width, n=5, ang=0.0):
    """長円"""
    r, h = width / 2, (length - width) / 2
    pts = [(x + h, y) for x, y in arc(0, 0, r, -90, 90, n)] + [(x - h, y) for x, y in arc(0, 0, r, 90, 270, n)]
    c, s = math.cos(math.radians(ang)), math.sin(math.radians(ang))
    return [(cx + x * c - y * s, cy + x * s + y * c) for x, y in pts]


def inset(poly, d):
    """閉多角形 (反時計回り) を内側へ d だけ寄せる"""
    p = np.asarray(poly, float)
    a = p - np.roll(p, 1, 0)
    b = np.roll(p, -1, 0) - p
    a /= np.linalg.norm(a, axis=1, keepdims=True) + 1e-12
    b /= np.linalg.norm(b, axis=1, keepdims=True) + 1e-12
    na, nb = np.stack([-a[:, 1], a[:, 0]], 1), np.stack([-b[:, 1], b[:, 0]], 1)
    m = na + nb
    m /= np.maximum((m * na).sum(1, keepdims=True), 0.35)
    return [tuple(v) for v in p + m * d]


def curve(pts, step=0.05):
    """通過点を滑らかに結ぶ密な折れ線"""
    p = np.asarray(pts, float)
    t = np.r_[0, np.cumsum(np.linalg.norm(np.diff(p, axis=0), axis=1) ** 0.6)]
    cs = CubicSpline(t, p, bc_type="natural")
    n = max(8, int(np.linalg.norm(np.diff(p, axis=0), axis=1).sum() / step))
    return cs(np.linspace(0, t[-1], n + 1))


def dense(pts, step=0.05):
    out = [np.asarray(pts[0], float)]
    for a, b in zip(pts[:-1], pts[1:]):
        a, b = np.asarray(a, float), np.asarray(b, float)
        n = max(1, int(np.linalg.norm(b - a) / step))
        out += [a + (b - a) * i / n for i in range(1, n + 1)]
    return np.array(out)


def adapt(pts, max_turn=10.0, max_len=2.0):
    """曲がりの強い所ほど細かく折れ線を間引く"""
    p = np.asarray(pts, float)
    d = np.diff(p, axis=0)
    ang = np.unwrap(np.arctan2(d[:, 1], d[:, 0]))
    out, last, la = [0], 0, ang[0]
    for i in range(1, len(p) - 1):
        ln = np.linalg.norm(p[i] - p[last])
        if abs(math.degrees(ang[i] - la)) >= max_turn or ln >= max_len:
            out.append(i)
            last, la = i, ang[i]
    if len(out) > 1 and np.linalg.norm(p[-1] - p[out[-1]]) < 0.35 * max_len and \
            abs(math.degrees(ang[-1] - la)) < 0.4 * max_turn:
        out.pop()
    return p[out + [len(p) - 1]]


def in_poly(q, poly):
    """偶奇判定 (配列版)"""
    q, p = np.atleast_2d(q), np.asarray(poly)
    x1, y1 = p[:, 0], p[:, 1]
    x2, y2 = np.roll(x1, -1), np.roll(y1, -1)
    c = np.zeros(len(q), bool)
    for a, b, d, e in zip(x1, y1, x2, y2):
        if b == e:
            continue
        m = (b > q[:, 1]) != (e > q[:, 1])
        c ^= m & (q[:, 0] < (d - a) * (q[:, 1] - b) / (e - b) + a)
    return c


def smoothstep(x, a, b):
    t = np.clip((np.asarray(x, float) - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


class Pillow:
    """側面輪郭 + 縁の丸み + 厚み分布から作る左右対称ソリッド (銃床用)。
    chain = [(点列, 丸める?), ...] 反時計回りの閉路。field(x,z) → (半幅 T, 縁の平坦半幅 T0, 丸み幅 R)"""

    def __init__(self, chain, field):
        self.chain = [(np.asarray(p, float), r) for p, r in chain]
        self.field = field
        self.tree = cKDTree(np.vstack([dense(p, 0.02) for p, r in self.chain if r]))

    def half(self, q, edge=False):
        q = np.atleast_2d(q)
        t, t0, r = self.field(q[:, 0], q[:, 1])
        s = np.zeros(len(q)) if edge else self.tree.query(q)[0]
        u = 1 - np.clip(s / r, 0, 1)
        return t0 + (t - t0) * np.sqrt(np.clip(1 - u * u, 0, 1))

    def cut_points(self, a, b, ths, inner):
        """切断辺の上に、縁の丸みに合わせて点を置く"""
        a, b = np.asarray(a, float), np.asarray(b, float)
        ln = np.linalg.norm(b - a)
        n = max(40, int(ln / 0.01))
        q = a + (b - a) * np.linspace(0, 1, n + 1)[:, None]
        s = self.tree.query(q)[0]
        r = self.field(q[:, 0], q[:, 1])[2]
        th = np.degrees(np.arccos(np.clip(1 - np.clip(s / r, 0, 1), -1, 1)))
        idx = [0]
        for i in range(1, n):
            hit = any((th[i - 1] - t) * (th[i] - t) <= 0 and th[i - 1] != th[i] for t in ths[1:])
            far = np.linalg.norm(q[i] - q[idx[-1]]) > inner
            if (hit and np.linalg.norm(q[i] - q[idx[-1]]) > 0.03) or far:
                idx.append(i)
        if np.linalg.norm(q[-1] - q[idx[-1]]) < 0.03 and len(idx) > 1:
            idx.pop()
        return q[idx]                       # 終点は次の辺の始点

    def mesh(self, name, mat=None, ths=(0, 24, 47, 69, 90), inner=lambda x, z: 2.0, max_turn=10, max_len=2.0, extra=()):
        """inner(x,z) = 平らな所の点間隔。extra = 必ず置く点"""
        bd, edge, cuts, ring = [], [], [], []
        for i, (pts, rnd) in enumerate(self.chain):
            if rnd:
                p = adapt(pts, max_turn, max_len)
                bd.append(p[:-1])
                edge.append(np.ones(len(p) - 1, bool))
                d = np.gradient(p, axis=0)
                nrm = np.stack([-d[:, 1], d[:, 0]], 1)
                nrm /= np.linalg.norm(nrm, axis=1, keepdims=True)
                r = self.field(p[:, 0], p[:, 1])[2]
                for k in ths[1:]:
                    w = r * (1 - math.cos(math.radians(k)))
                    ring.append((p + nrm * w[:, None], w))
            else:
                m = (pts[0] + pts[-1]) / 2
                p = self.cut_points(pts[0], pts[-1], ths, float(inner(*m)))
                e = np.zeros(len(p), bool)
                e[0] = self.chain[i - 1][1]          # 丸め縁から続く時だけ縁の点
                bd.append(p)
                edge.append(e)
                cuts.append(dense(pts, 0.05))
        bd, edge = np.vstack(bd), np.concatenate(edge)
        nb = len(bd)
        ct, tr = cKDTree(np.vstack(cuts)), cKDTree(bd)
        pts = [tuple(p) for p in bd]

        def put(q, gap, gap_bd):
            """既にある点から離れていれば置く"""
            for v, g_, gb in zip(q, gap, gap_bd):
                o = np.array(pts[nb:]).reshape(-1, 2)
                if np.linalg.norm(o - v, axis=1).min(initial=9.0) > g_ and tr.query(v)[0] > gb:
                    pts.append(tuple(v))
        if len(extra):
            put(np.asarray(extra, float), [0.05] * len(extra), [0.05] * len(extra))
        for q, w in ring:
            ok = in_poly(q, bd) & (np.abs(self.tree.query(q)[0] - w) < 0.02 + 0.02 * w) & (ct.query(q)[0] > 0.2)
            put(q[ok], np.minimum(0.16, 0.5 * w[ok] + 0.03), [0.04] * int(ok.sum()))
        lo, hi = bd.min(0), bd.max(0)
        g = np.array([(x + (0.15 if j % 2 else 0), z) for j, z in enumerate(np.arange(lo[1], hi[1], 0.26))
                      for x in np.arange(lo[0], hi[0], 0.3)])
        s, r = self.tree.query(g)[0], self.field(g[:, 0], g[:, 1])[2]
        h = np.array([inner(*v) for v in g])
        k = in_poly(g, bd) & (s > r + 0.25 * h) & (ct.query(g)[0] > 0.4 * h)
        put(g[k], 0.92 * h[k], 0.5 * h[k])
        # 出力形式 1 = 拘束辺の内側だけ (重心判定だと切断辺上の針状三角形を誤る)
        ov, _e, of, orig, _, _ = delaunay_2d_cdt([Vector(p) for p in pts], [(i, (i + 1) % nb) for i in range(nb)], [], 1, 1e-7)
        P = np.array([(v.x, v.y) for v in ov])
        h = self.half(P)
        bidx = {}
        for i, o in enumerate(orig):
            for k in o:
                if k < nb:
                    bidx[k] = i
                    if edge[k]:
                        h[i] = self.half(P[i:i + 1], True)[0]
        bm = bmesh.new()
        L = [bm.verts.new(V(p[0], a, p[1])) for p, a in zip(P, h)]
        R = [bm.verts.new(V(p[0], -a, p[1])) for p, a in zip(P, h)]
        for f in of:
            bm.faces.new([L[i] for i in reversed(f)])
            bm.faces.new([R[i] for i in f])
        for i in range(nb):
            a, b = bidx[i], bidx[(i + 1) % nb]
            bm.faces.new((L[a], L[b], R[b], R[a]))
        for v in [v for v in bm.verts if not v.link_faces]:
            bm.verts.remove(v)
        return from_bmesh(name, bm, mat)


def bevel_sel(ob, pred, width, seg=1, min_angle=25.0, profile=0.5):
    """pred(中点 cm, 辺) が真の折れ目だけ面取りする。微小辺があっても幅が潰れない"""
    bm = bmesh.new()
    bm.from_mesh(ob.data)
    es = [e for e in bm.edges if len(e.link_faces) == 2 and math.degrees(e.calc_face_angle(0)) > min_angle
          and pred((e.verts[0].co + e.verts[1].co) / 2 / C, e)]
    bmesh.ops.bevel(bm, geom=es, offset=width * C, segments=seg, profile=profile, affect="EDGES",
                    offset_type="OFFSET", clamp_overlap=True, miter_outer="ARC", loop_slide=True)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-7)
    bmesh.ops.dissolve_degenerate(bm, edges=bm.edges, dist=1e-7)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(ob.data)
    bm.free()
    ob.data.update()
    if ob.data.has_custom_normals:
        select_only([ob])
        bpy.ops.mesh.customdata_custom_splitnormals_clear()
    return smooth(ob, 35)


def rotate_x(ob, deg, cy=0.0, cz=0.0):
    """銃軸まわり (点 (cy,cz) を通る X 軸) に回す"""
    c = Vector(V(0, cy, cz))
    ob.data.transform(Matrix.Translation(c) @ Matrix.Rotation(math.radians(deg), 4, "X") @ Matrix.Translation(-c))
    ob.data.update()
    return ob


def screw(center, axis, r=0.34, h=0.16, slot=0.0, mat=None, seg=14, dome=0.35, name="screw", kind="slot", sink=0.3):
    """頭が見えるねじ。axis = 頭の向き。sink だけ母材に埋める"""
    ax = tw.geo._axis_matrix(axis)
    e = r * 0.16
    prof = [(-sink, r * 0.97), (h - e, r), (h, r - e), (h + r * dome * 0.35, r * 0.45), (h + r * dome * 0.42, 0)]
    if dome <= 0:
        prof = [(-sink, r * 0.97), (h - e, r), (h, r - e), (h, 0)]
    ob = Lathe(prof, seg, "Z", name=name, mat=mat)
    if kind == "slot":
        k = Box((r * 2.4, r * 0.30, r * 0.55), (0, 0, h + r * dome * 0.42 - r * 0.02), name="k")
        k.data.transform(Matrix.Rotation(math.radians(slot), 4, "Z"))
        cut(ob, k)
    elif kind == "hex":
        k = Lathe([(h - r * 0.75, r * 0.52), (h + 1, r * 0.52)], 6, "Z", name="k")
        cut(ob, k)
    ob.data.transform(Matrix.Translation(Vector(V(*center))) @ ax)
    ob.data.update()
    return smooth(ob, 35)


# ================================================================ 部品の登録
PARTS = {}


def add(part, ob, w=1.0, mat=None):
    """part = メッシュ名。w = アトラスでの解像度倍率"""
    if mat is not None:
        assign(ob, mat)
    ob["w"] = w
    PARTS.setdefault(part, []).append(ob)
    return ob


M = {}
FLAT = {  # 形状確認用の単色 (色, 粗さ, 金属)
    "park": ((0.10, 0.102, 0.10), 0.6, 1), "blue": ((0.05, 0.052, 0.058), 0.38, 1), "shield": ((0.075, 0.077, 0.078), 0.5, 1),
    "walnut": ((0.16, 0.075, 0.032), 0.45, 0), "forend": ((0.20, 0.10, 0.045), 0.5, 0), "rubber": ((0.022, 0.022, 0.022), 0.8, 0),
    "brass": ((0.78, 0.57, 0.28), 0.35, 1), "steel": ((0.52, 0.51, 0.49), 0.35, 1), "bars": ((0.42, 0.42, 0.41), 0.35, 1),
    "poly": ((0.026, 0.026, 0.027), 0.55, 0), "follower": ((0.045, 0.16, 0.17), 0.5, 0), "red": ((0.45, 0.02, 0.015), 0.5, 0),
    "screw": ((0.06, 0.06, 0.065), 0.35, 1), "inner": ((0.09, 0.09, 0.09), 0.6, 1),
}


def flat_mats():
    for k, (c, r, m) in FLAT.items():
        M[k] = flat_mat("FLAT_" + k, c, r, m)


# ================================================================ 機関部
def rtop(x):
    """機関部上面の高さ。後端は銃床の握り首へ落ちる"""
    return RZ1 - 1.35 * max(0.0, (3.6 - x) / 2.8) ** 1.8


def rec_ring(x, d=0.0):
    """機関部の外形断面。d = 内側へ寄せる量"""
    zt, rt, rb = rtop(x), 1.25, 0.45
    half = arc(HW - rb, RZ0 + rb, rb, -90, 0, 3) + arc(HW - rt, zt - rt, rt, 0, 90, 6)
    ring = half + [(-y, z) for y, z in reversed(half)]
    if d:
        ring = inset(ring, d)
    return [(x, y, z) for y, z in ring]


def build_receiver():
    P = "Receiver"
    xs = [RX0, 1.2, 1.65, 2.15, 2.7, 3.2, 3.75, 12.0, RX1 - 0.16]
    b = loft([rec_ring(x) for x in xs] + [rec_ring(RX1, 0.16)], "rec_body", M["park"])
    # --- 内部: 遊底室・昇弾室・管の通し穴・作動桿の溝
    x0, x1, hw = LOAD
    cut(b,
        Box((17.6, 3.0, 3.3), (1.5 + 8.8, 0, 7.35), name="c1"),
        Lathe([(2.7, 1.21), (17.7, 1.21)], 28, "X", (0, 0, BORE), name="c2"),
        Box((1.4, 2.0, 2.0), (2.15, 0, 9.5), name="c3"),
        Lathe([(17.0, 1.29), (21.5, 1.29)], 28, "X", (0, 0, BORE), name="c4"),
        Lathe([(18.5, 1.25), (21.5, 1.25)], 28, "X", (0, 0, MAG), name="c5"),
        *[Box((3.0, 0.33, 1.12), (20.2, s * 1.35, 8.2), name="c6") for s in (1, -1)])
    # 装填口 (下面) と用心鉄座の開口。前縁は親指で押し込めるよう斜めに逃がす
    cut(b, Plate(rounded([(2.2, -hw), (x1, -hw), (x1, hw), (2.2, hw)], 0.42, 4), 2.0, 5.2, plane="XY", name="c7"),
        Lathe([(-0.2, 0.62), (2.2, 1.45)], 20, (0.93, 0, -0.37), (18.35, 0, 6.05), name="c8"))
    # 排莢口
    px0, px1, pz0, pz1 = PORT
    cut(b, Plate(rounded([(px0, pz0), (px1, pz0), (px1, pz1), (px0, pz1)], 0.38, 4), 1.8, -1.75, name="c9"))
    bevel_sel(b, lambda m, e: px0 - 0.1 < m.x < px1 + 0.1 and pz0 - 0.1 < m.z < pz1 + 0.15 and m.y < -1.05
              and max(abs(v.co.y) for v in e.verts) > 0.0118, 0.055, 1, 40)
    bevel_sel(b, lambda m, e: m.z < 5.36 and 11.0 < m.x < 20.2 and abs(m.y) < 1.5, 0.07, 1, 40)
    add(P, b, 1.25)

    # --- 用心鉄座 (底板) と引金の通し溝
    tp = Plate(rounded([(3.9, 5.02), (8.95, 5.02), (9.15, 4.6), (9.55, 4.18), (10.1, 4.02), (10.75, 4.16), (11.15, 4.55),
                        (11.42, 5.02), (11.42, 5.9), (3.9, 5.9)], [0, 0.3, 0.4, 0.4, 0.5, 0.5, 0.4, 0.25, 0, 0], 4), 1.7,
               name="tplate", mat=M["park"])
    wide = Plate([(3.9, 5.06), (11.42, 5.06), (11.42, 5.85), (3.9, 5.85)], 2.34, name="tp2", mat=M["park"])
    union(tp, wide)
    cut(tp, Plate(rounded([(4.75, -0.43), (7.1, -0.43), (7.1, 0.43), (4.75, 0.43)], 0.2, 3), 2.0, 5.4, plane="XY", name="c"),
        Lathe([(-2, 0.385), (2, 0.385)], 20, "Y", (SAFETY_POS[0], 0, SAFETY_POS[2]), name="c"))
    bevel_sel(tp, lambda m, e: m.z < 5.2 and m.x > 4.0, 0.06, 1, 40)
    add(P, tp, 1.1)

    # --- 用心鉄: 前は安全子の座から、後ろは握把前面へ入る帯
    path = curve([(9.55, 4.75), (9.32, 4.1), (8.95, 3.1), (8.35, 2.38), (7.4, 1.98), (6.2, 1.84), (5.0, 1.84), (4.0, 1.93),
                  (3.05, 2.12)], 0.05)
    path = adapt(path, 8, 1.2)
    prof = rounded([(-0.62, -0.145), (0.62, -0.145), (0.62, 0.145), (-0.62, 0.145)], 0.09, 2)
    gd = Sweep([(x, 0, z) for x, z in path], prof, name="guard", mat=M["park"], up=(1, 0, 0),
               scales=[1.0] * len(path))
    add(P, smooth(gd, 40))
    # 握把前面に沈めた舌片とねじ
    ys = [-0.52, -0.36, -0.18, 0, 0.18, 0.36, 0.52]

    def front(y, up):
        k = max(0.0, abs(y) - 0.3)
        return 2.5 + up - (1.2 - math.sqrt(1.44 - k * k))
    rings = []
    for a, wd, up in ((2.55, 1, 0.03), (1.0, 1, 0.03), (-0.55, 0.96, 0.03), (-0.85, 0.78, 0.03), (-1.0, 0.42, 0.025)):
        top = [(a, y * wd, front(y * wd, up)) for y in ys]
        bot = [(a, y * wd, front(y * wd, -0.18)) for y in reversed(ys)]
        rings.append([(gp(q, b_)[0], y, gp(q, b_)[1]) for q, y, b_ in top + bot])
    tang = loft(rings, "tang", M["park"])
    add(P, smooth(tang, 40))
    x, z = gp(-0.25, 2.5)
    add(P, screw((x, 0, z), (CG, 0, -SG), 0.27, 0.035, 25, M["screw"], 12, 0.1))

    # --- 横貫きピン (用心鉄座の固定 2 本 + 昇弾板の軸)
    for x, z, r in ((4.1, 6.15, 0.24), (10.75, 6.35, 0.24)):
        for s in ((-1, 1) if x < 8 else (-1,)):
            pn = Lathe([(-0.3, r), (0.05, r), (0.085, r - 0.035), (0.085, r * 0.45), (0.06, r * 0.3), (0.06, 0)], 14,
                       "Y" if s > 0 else "-Y", (x, s * HW, z), name="pin", mat=M["screw"])
            add(P, smooth(pn, 35))
    # 作動解除レバー (左前)
    lv = Plate(rounded([(7.55, 4.62), (8.75, 4.62), (8.75, 5.12), (7.55, 5.12)], 0.14, 3), 0.42, 1.02, name="latch",
               mat=M["screw"], bevel=0.05, seg=1)
    add(P, lv)

    # --- 内部に見える部品: 蹴子・弾止め
    ej = Plate(rounded([(7.6, 9.55), (9.3, 9.45), (9.3, 9.95), (7.6, 10.15)], 0.08, 2), 0.16, 1.17, name="ejector", mat=M["steel"])
    add(P, ej, 0.6)
    for s in (1, -1):
        st = Plate(rounded([(12.2, 6.35), (18.95, 6.5), (18.95, 7.25), (12.2, 7.05)], 0.1, 2), 0.12, s * 1.36, name="stop",
                   mat=M["bars"])
        add(P, st, 0.6)


# ================================================================ 銃身・放熱覆い・弾倉
def build_barrel():
    P = "Receiver"
    prof = [(BREECH, 1.09), (BREECH, 1.30), (BREECH + 0.06, 1.35), (25.6, 1.35), (27.2, 1.30), (31.0, 1.13), (36.0, 1.07),
            (63.62, 1.07), (63.72, 1.17), (64.46, 1.17), (MUZZLE, 1.09), (MUZZLE, 1.045), (64.52, 1.035), (64.52, 1.005),
            (64.57, 0.99), (64.57, 0.96), (64.46, 0.922), (26.0, 0.922), (24.7, 1.035), (BREECH + 0.06, 1.035)]
    b = lathe([(h * C, r * C) for h, r in prof], 32, "X", V(0, 0, BORE), "barrel", M["blue"], closed=True)
    cut(b, Box((0.6, 0.62, 0.62), (17.75, -1.2, BORE), name="c"),
        *[rotate_x(Box((0.2, 0.2, 0.2), (64.58, 0, BORE + 0.955), name="c"), a, 0, BORE) for a in (45, 135, 225, 315)])
    add(P, smooth(b, 30))

    # --- 放熱覆い: 5 列の長穴を半ピッチずらして抜く
    r0, r1, a0, a1, n = 1.52, 1.645, -27, 207, 22
    def sh(x, d):
        o = arc(0, BORE, r1 + d, a0, a1, n)
        i = arc(0, BORE, r0 + d, a1, a0, n)
        return [(x, y, z) for y, z in o + i]
    s = loft([sh(22.0, 0.07), sh(22.32, 0.07), sh(22.55, 0), (sh(53.75, 0)), sh(53.98, 0.07), sh(54.3, 0.07)], "shield",
             M["shield"])
    k = []
    for row, ang in enumerate((90, 47, 133, 4, 176)):
        off = 0.0 if row in (0, 3, 4) else 1.72
        for i in range(9 if off == 0 else 8):
            o = Plate(obround(24.5 + off + i * 3.44, 0, 2.5, 0.66, 4), 1.2, BORE + 1.6, plane="XY", name="c")
            k.append(rotate_x(o, ang - 90, 0, BORE))
    cut(s, join(k, "slots"))
    add(P, s, 0.9)
    # 覆いを支える間座と止めねじ
    for x in (23.15, 53.15):
        rr = [(x - 0.45, 1.02), (x - 0.45, 1.44), (x - 0.38, 1.525), (x + 0.38, 1.525), (x + 0.45, 1.44), (x + 0.45, 1.02)]
        add(P, smooth(Lathe(rr, 24, "X", (0, 0, BORE), name="spacer", mat=M["blue"]), 30), 0.6)
        for s_ in (1, -1):
            a = math.radians(-14)
            c = (x, s_ * 1.64 * math.cos(a), BORE + 1.64 * math.sin(a))
            add(P, screw(c, (0, s_ * math.cos(a), math.sin(a)), 0.26, 0.09, 20 + x * 7, M["screw"], 12, 0.5))

    # --- 管状弾倉・送弾子・蓋
    t = lathe([(h * C, r * C) for h, r in [(19.02, 1.25), (19.02, 1.27), (19.06, 1.3), (58.9, 1.3), (58.9, 1.19), (19.1, 1.19)]],
              32, "X", V(0, 0, MAG), "tube", M["blue"], closed=True)
    add(P, smooth(t, 30))
    f = Lathe([(21.2, 0.99), (19.95, 0.99), (19.85, 0.92), (19.85, 0.62), (20.0, 0.5), (20.0, 0)], 20, "X", (0, 0, MAG),
              name="follower", mat=M["follower"])
    add(P, smooth(f, 35), 0.8)
    cp = Lathe([(58.35, 1.31), (58.35, 1.44), (58.43, 1.52), (58.62, 1.52), (58.68, 1.47), (58.78, 1.47), (58.84, 1.52),
                (59.98, 1.52), (60.06, 1.44), (60.12, 1.44), (60.42, 1.36), (60.62, 1.14), (60.66, 0.95), (60.60, 0.90),
                (60.60, 0)], 32, "X", (0, 0, MAG), name="cap", mat=M["park"])
    add(P, smooth(cp, 30), 1.1)

    # --- 銃身と弾倉をつなぐ締め金
    x0, x1 = 55.45, 57.15
    rb, rm, w = 1.36, 1.60, 0.92
    ab = math.degrees(math.asin(w / rb))
    am = math.degrees(math.asin(w / rm))
    ol = arc(0, BORE, rb, -90 + ab, 270 - ab, 14) + arc(0, MAG, rm, 90 + am, 450 - am, 16)
    cl = Plate(ol, x1 - x0, (x0 + x1) / 2, plane="YZ", name="clamp", mat=M["park"],
               holes=[[(y, z) for y, z in arc(0, BORE, 1.06, 0, 360, 20)[:-1]], [(y, z) for y, z in arc(0, MAG, 1.29, 0, 360, 24)[:-1]]])
    bevel_sel(cl, lambda m, e: True, 0.07, 1, 50)
    add(P, cl)
    for s_ in (1, -1):
        add(P, screw(((x0 + x1) / 2, s_ * 0.92, 8.4), "Y" if s_ > 0 else "-Y", 0.33, 0.22, 60, M["screw"], 14,
                     0, kind="hex" if s_ > 0 else "slot"))
    # 負い紐環 (左下)
    lp = curve([(56.3, 1.30, 5.75), (56.3, 1.95, 5.45), (56.3, 2.3, 4.85), (56.3, 2.05, 4.25), (56.3, 1.45, 4.2),
                (56.3, 1.05, 4.7), (56.3, 0.95, 5.35)], 0.1)
    lp = lp[np.linspace(0, len(lp) - 1, 13).astype(int)]
    add(P, smooth(Sweep(lp, circle(0.12, 7), name="loop", mat=M["blue"], up=(1, 0, 0)), 60), 0.8)

    # --- 照星: 銃身に載る台座 + 階段状の斜面 + 真鍮玉
    fs = Plate(rounded([(59.6, 10.75), (63.45, 10.75), (63.45, 11.35), (62.95, 12.72), (62.35, 12.72), (59.6, 11.12)],
                       [0, 0, 0.12, 0.12, 0.05, 0.1], 3), 0.36, name="fsight", mat=M["blue"])
    bs = Plate([(1.0, 10.35), (0.62, 11.15), (0.3, 11.42), (-0.3, 11.42), (-0.62, 11.15), (-1.0, 10.35)], 3.75, 61.55, plane="YZ",
               name="fbase", mat=M["blue"])
    union(fs, bs)
    cut(fs, Lathe([(59, 1.0), (64, 1.0)], 24, "X", (0, 0, BORE), name="c"))
    bevel_sel(fs, lambda m, e: m.z > 10.6, 0.035, 1, 40)
    add(P, fs, 1.3)
    bd = Lathe([(-0.16, 0.0), (-0.135, 0.085), (-0.05, 0.152), (0.05, 0.152), (0.135, 0.085), (0.16, 0.0)], 12, "X",
               (62.62, 0, SIGHT), name="bead", mat=M["brass"])
    add(P, smooth(bd, 60), 1.6)


# ================================================================ 環孔照門
def build_ghost():
    P = "Receiver"
    base = Plate(rounded([(3.75, 11.55), (8.6, 11.55), (8.6, 11.8), (8.0, 12.08), (6.0, 12.08), (5.7, 12.3), (3.95, 12.3),
                          (3.75, 12.1)], [0, 0, 0.1, 0.2, 0.15, 0.15, 0.1, 0.1], 3), 1.14, name="gbase", mat=M["blue"])
    bevel_sel(base, lambda m, e: m.z > 11.6, 0.05, 1, 40)
    add(P, base, 1.2)
    # 輪: 内側を鋭くして細く見せる
    ring = lathe([(h * C, r * C) for h, r in [(4.42, 0.40), (4.42, 0.50), (4.50, 0.555), (4.80, 0.555), (4.88, 0.50), (4.88, 0.40),
                                              (4.70, 0.355), (4.60, 0.355)]], 24, "X", V(0, 0, SIGHT), "ring", M["blue"], closed=True)
    add(P, smooth(ring, 35), 1.5)
    st = Plate(rounded([(4.38, 12.1), (4.92, 12.1), (4.88, 12.48), (4.42, 12.48)], 0.04, 2), 0.62, name="stem", mat=M["blue"],
               bevel=0.03, seg=1)
    add(P, st, 1.2)
    for s_ in (1, -1):
        w = Plate(rounded([(3.95, 11.5), (6.05, 11.5), (6.05, 12.2), (5.35, 13.5), (4.35, 13.5), (3.95, 12.6)],
                          [0, 0, 0.25, 0.35, 0.35, 0.4], 4), 0.2, s_ * 0.86, name="ear", mat=M["blue"],
                  holes=[arc(4.75, 12.9, 0.2, 0, 360, 10)[:-1]] if False else ())
        bevel_sel(w, lambda m, e: True, 0.045, 1, 50)
        add(P, w, 1.2)
        ft = Box((2.1, 0.62, 0.26), (5.0, s_ * 0.66, 11.72), name="foot", mat=M["blue"], bevel=0.05, seg=1)
        add(P, ft)
    # 左右調整つまみ (右) と軸端 (左)
    kn = Lathe([(0, 0.2), (0.05, 0.27), (0.3, 0.27), (0.35, 0.22), (0.35, 0)], 16, "-Y", (4.65, -0.95, 12.35), name="knob",
               mat=M["screw"])
    add(P, smooth(kn, 35))
    add(P, screw((4.65, 0.95, 12.35), "Y", 0.17, 0.05, 40, M["screw"], 10, 0.2, sink=0.1))
    for x, a in ((6.7, 15), (7.6, 80)):
        add(P, screw((x, 0, 12.05), "Z", 0.27, 0.05, a, M["screw"], 12, 0.15))


# ================================================================ 銃床
def stock_shape():
    top = curve([(0.8, 10.39), (0.05, 9.80), (-1.1, 9.29), (-2.9, 8.93), (-5.3, 8.84), (-7.6, 9.10), (-10.0, 9.50), (-12.6, 9.68),
                 (-18.0, 9.40), (-24.0, 8.92), (-28.5, 8.52)], 0.04)
    # 親指の付け根が入る首下の円弧 → 床尾へ緩く膨らんだ下線
    c, r = (-4.206, 2.6), 2.3
    web = arc(c[0], c[1], r, 113, -18, 60)
    e = web[0]
    low = curve([(-29.0, -4.95), (-24.0, -3.12), (-18.5, -0.93), (-13.0, 1.36), (-8.5, 3.28), e], 0.04)
    p1a, p1b = butt_line(2.48)
    top = clip_curve(top, p1a, p1b, keep_first=True)
    low = clip_curve(low, p1a, p1b, keep_first=False)

    def flare(a):
        return 0.12 * float(smoothstep(-a, 5.2, 6.5))
    end = -GRIP_END
    back = [gp(a, -2.5 - flare(a)) for a in np.linspace(1.16, end, 90)]
    frnt = [gp(a, 2.5 + flare(a)) for a in np.linspace(end, 6.364, 140)]
    lower = np.vstack([low, web[1:], back[1:]])
    j = (RX0, 5.28)
    chain = [(top, True), ([top[-1], lower[0]], False), (lower, True), ([lower[-1], frnt[0]], False), (np.array(frnt), True),
             ([frnt[-1], j], False), ([j, top[0]], False)]

    def field(x, z):
        x, z = np.asarray(x, float), np.asarray(z, float)
        a, b = x * SG + z * CG, x * CG - z * SG
        tb = np.interp(x, [-30, -25, -20, -13, -9, -5.5, -2.5, -0.5, 0.8], [2.2, 2.2, 2.13, 1.97, 1.80, 1.67, 1.70, 1.78, 1.84])
        g = smoothstep(b, -5.4, -2.6) * (1 - smoothstep(z, 2.6, 6.4))
        tg = 1.5 + 0.08 * smoothstep(-a, 5.2, 6.5) + 0.05 * np.exp(-((a + 1.8) / 2.2) ** 2)
        ts = tb + (tg - tb) * g
        # 機関部との合わせ目では、その断面 (下角の丸みごと) を写し、後ろへ行くほど溶かす
        q = np.clip((z - 5.28) / 0.47, 0, 1)
        rec = np.where(z > 5.28, 1.42 + (HW + 0.025 - 1.42) * np.sqrt(1 - (1 - q) ** 2), 1.42 + (tg - 1.42) * smoothstep(5.28 - z, 0, 2.4))
        f = smoothstep(x, -3.4, RX0)
        t = ts + (rec - ts) * f
        # 上縁は機関部の丸みから頬当ての丸みへ
        up = smoothstep(z, 5.6, 6.6)
        t0 = 0.3 + (np.interp(x, [-9, -3, 0.8], [0.34, 0.42, 0.60]) - 0.3) * up
        r = np.interp(x, [-26, -14, -8, -3, 0.8], [2.1, 2.0, 1.75, 1.45, 1.25])
        r = 1.2 + (r - 1.2) * np.maximum(up, smoothstep(-x, 4.0, 8.0))
        return t, t0, r
    return Pillow(chain, field)


def butt_line(d):
    """床尾面 (踵で BUTT, 4 度のピッチ) から前へ d の直線の 2 点"""
    k = 0.07
    return (BUTT + d + (8.55 - 14.0) * k, 14.0), (BUTT + d + (8.55 + 10.0) * k, -10.0)


def clip_curve(p, a, b, keep_first):
    """直線 ab との交点で曲線を切る"""
    p, a, b = np.asarray(p), np.array(a), np.array(b)
    n = np.array([-(b - a)[1], (b - a)[0]])
    s = (p - a) @ n
    i = int(np.nonzero(s[:-1] * s[1:] <= 0)[0][0])
    q = p[i] + (p[i + 1] - p[i]) * (s[i] / (s[i] - s[i + 1]))
    return np.vstack([p[:i + 1], q]) if keep_first else np.vstack([q, p[i + 1:]])


def build_stock():
    P = "Receiver"
    sh = stock_shape()
    ex = [(x, z) for x in (0.45, -0.05, -0.7, -1.5) for z in (5.31, 5.42, 5.58, 5.80)] + [(RX0 - 0.02, 5.4)]

    def gap(x, z):
        return 1.0 + 1.5 * float(smoothstep(math.hypot(x + 0.5, (z - 5.5) * 1.1), 2.0, 7.5))
    st = sh.mesh("stock", M["walnut"], ths=(0, 20, 41, 62, 80, 90), inner=gap, max_turn=9, max_len=1.7, extra=ex)
    add(P, smooth(st, 42), 1.1)

    # --- 床尾板: 銃床の切り口をそのまま延ばす
    a, b = sh.chain[1][0][0], sh.chain[1][0][1]
    q = a + (b - a) * np.r_[0, 0.012, 0.035, 0.07, 0.115, 0.165, np.linspace(0.25, 0.75, 5), 0.835, 0.885, 0.93, 0.965, 0.988, 1][:, None]
    h = sh.half(q)
    h[0] = sh.half(q[:1], True)[0]
    h[-1] = sh.half(q[-1:], True)[0]
    ax = np.array([-(b - a)[1], (b - a)[0]]) / np.linalg.norm(b - a)     # 後ろ向き法線
    if ax[0] > 0:
        ax = -ax
    along = (b - a) / np.linalg.norm(b - a)
    L = np.linalg.norm(b - a)
    prof = [(0 + float((v - a) @ along), float(k)) for v, k in zip(q, h)]
    loop = prof + [(u, -k) for u, k in reversed(prof)]                   # (along, y) 時計回りに注意
    ar = sum(p[0] * r[1] - r[0] * p[1] for p, r in zip(loop, loop[1:] + loop[:1]))
    if ar < 0:
        loop = loop[::-1]

    def ring(d, ins, cup=0.0):
        r = inset(loop, ins)
        out = []
        for u, y in r:
            dd = d - cup * (1 - ((u - L / 2) / (L / 2)) ** 2)
            o = a + along * u + ax * dd
            out.append((o[0], y, o[1]))
        return out
    sp = loft([ring(-0.02, 0.02), ring(-0.02, -0.0), ring(0.27, -0.0), ring(0.27, 0.02)], "spacer2", M["poly"])
    add(P, smooth(sp, 35), 0.8)
    pad = loft([ring(0.26, 0.05), ring(0.30, 0.0), ring(0.36, -0.02), ring(0.98, -0.02), ring(1.04, 0.06), ring(1.14, 0.06), ring(1.20, -0.02),
                ring(1.95, 0.0), ring(2.25, 0.10), ring(2.42, 0.30), ring(2.48, 0.62), ring(2.48, 1.5, 0.12)], "pad", M["rubber"])
    add(P, smooth(pad, 40), 0.7)

    # --- 握把の底金とねじ
    def gr(a_, ins):
        o = rounded([(-2.63, -1.59), (2.63, -1.59), (2.63, 1.59), (-2.63, 1.59)], 1.25, 5)
        r = inset(o, ins)
        return [(gp(a_, b_)[0], y, gp(a_, b_)[1]) for b_, y in r]
    cap = loft([gr(-GRIP_END + 0.05, 0.04), gr(-GRIP_END - 0.02, -0.01), gr(-GRIP_END - 0.24, -0.01), gr(-GRIP_END - 0.32, 0.07)], "gcap", M["park"])
    add(P, smooth(cap, 35), 0.9)
    x, z = gp(-GRIP_END - 0.32, 0)
    add(P, screw((x, 0, z), (-SG, 0, -CG), 0.42, 0.03, 30, M["screw"], 14, 0.12))
    # --- 後ろの負い紐金具
    bx, bz = -19.3, -1.27
    st = Lathe([(-0.4, 0.3), (0.06, 0.3), (0.1, 0.42), (0.2, 0.42), (0.25, 0.2), (0.75, 0.2), (0.85, 0.12), (0.85, 0)], 12,
               (0.39, 0, -0.92), (bx, 0, bz), name="stud", mat=M["blue"])
    add(P, smooth(st, 35), 0.7)
    lp = [(bx + 0.25 + 0.0 * i, 1.05 * math.sin(t), bz - 1.25 - 0.75 * math.cos(t)) for i, t in
          enumerate(np.linspace(math.radians(-162), math.radians(162), 12))]
    add(P, smooth(Sweep(lp, circle(0.13, 7), name="loop2", mat=M["blue"], up=(1, 0, 0)), 60), 0.7)
    bar = cyl(0.13 * C, 0.9 * C, V(bx + 0.25, 0, bz - 0.55), "Y", 8, "loopbar", M["blue"])
    add(P, smooth(bar, 40), 0.6)
    return sh


# ================================================================ 側面弾架
def build_rack():
    P = "Receiver"
    xa, xb = 8.35, 20.62
    pl = Plate(rounded([(xa, 5.85), (xb, 5.85), (xb, 10.4), (xa, 10.4)], 0.35, 3), 0.5, 1.82, name="rackplate", mat=M["park"])
    bevel_sel(pl, lambda m, e: m.y > 1.9, 0.05, 1, 50)
    add(P, pl, 0.9)
    for xc in RACK_X:
        ob = None
        x0, x1 = xc - 0.75, xc + 2.15
        base = Box((x1 - x0, 0.34, 4.0), ((x0 + x1) / 2, 2.1, sum(RACK_Z) / 2), name="cr", mat=M["poly"])
        for z in RACK_Z:
            o = arc(RACK_Y, z, 1.22, 62, 298, 13)
            i = arc(RACK_Y, z, 1.045, 298, 62, 13)
            c_ = Plate(o + i, x1 - x0, (x0 + x1) / 2, plane="YZ", name="cr", mat=M["poly"])
            union(base, c_)
        ob = base
        bevel_sel(ob, lambda m, e: m.y > 2.4 and (abs(m.x - x0) < 0.02 or abs(m.x - x1) < 0.02 or m.y > 3.6), 0.05, 1, 50)
        add(P, ob, 0.85)
        # リムを受ける段
        xs = xc - SHELL_L / 2 - 0.13
        for z in RACK_Z:
            s = Plate(rounded([(1.95, z - 0.85), (2.75, z - 0.6), (3.0, z - 0.3), (3.0, z + 0.3), (2.75, z + 0.6), (1.95, z + 0.85)],
                              [0, 0.2, 0.2, 0.2, 0.2, 0], 2), 0.22, xs, plane="YZ", name="stop", mat=M["poly"])
            bevel_sel(s, lambda m, e: m.y > 2.1, 0.03, 1, 50)
            add(P, s, 0.7)
    for x, z, a in ((14.72, 9.95, 10), (14.72, 6.3, 70), (20.2, 8.11, 35), (8.75, 8.11, 120)):
        add(P, screw((x, 2.07, z), "Y", 0.24, 0.12, a, M["screw"], 12, 0, kind="hex"))


# ================================================================ 可動部
def build_pump():
    P = "Pump"
    x0, x1 = FORE
    # 外形の半断面 (左)。上端は放熱覆いの下へ潜る
    half = curve([(0.0, 4.2), (0.85, 4.32), (1.65, 4.75), (2.2, 5.45), (2.46, 6.35), (2.48, 7.2), (2.32, 8.05), (2.02, 8.62)], 0.03)
    half = half[np.linspace(0, len(half) - 1, 12).astype(int)]
    loop = [(y, z) for y, z in half] + [(-y, z) for y, z in reversed(half[1:])]

    def ring(x, d):
        r = inset(loop, d)
        return [(x, y, min(z, 8.62)) for y, z in r]
    rings = [ring(x0, 0.34), ring(x0 + 0.1, 0.16), ring(x0 + 0.32, 0.03), ring(x0 + 0.62, 0.0), ring(x0 + 1.05, 0.0)]
    n, a = 13, x0 + 1.25
    pit = (x1 - 1.25 - a) / n
    for i in range(n):
        u = a + i * pit
        rings += [ring(u + pit * 0.00, 0.03), ring(u + pit * 0.13, 0.17), ring(u + pit * 0.35, 0.17), ring(u + pit * 0.50, 0.03),
                  ring(u + pit * 0.75, 0.0)]
    rings += [ring(x1 - 1.05, 0.0), ring(x1 - 0.55, 0.0), ring(x1 - 0.25, 0.05), ring(x1 - 0.08, 0.17), ring(x1, 0.34)]
    fe = loft(rings, "forend", M["forend"])
    ch = [(-1.56, 9.5), (-1.56, 7.45)] + [p for p in arc(0, MAG, 1.42, 153, 387, 14)] + [(1.56, 7.45), (1.56, 9.5)]
    cut(fe, Plate(ch, 20, (x0 + x1) / 2, plane="YZ", name="c"))
    add(P, smooth(fe, 38), 1.15)
    # 前の締め環
    nut = lathe([(h * C, r * C) for h, r in [(x1 - 0.12, 1.40), (x1 - 0.12, 1.78), (x1 + 0.38, 1.78), (x1 + 0.46, 1.70), (x1 + 0.46, 1.45),
                                             (x1 + 0.41, 1.40)]], 28, "X", V(0, 0, MAG), "nut", M["blue"], closed=True)
    cut(nut, Box((1.4, 4, 3), (x1 + 0.2, 0, MAG + 2.72), name="c"),
        *[rotate_x(Box((0.24, 0.42, 0.5), (x1 + 0.42, 0, MAG - 1.75), name="c"), a_, 0, MAG) for a_ in (0, 60, -60, 120, -120)])
    add(P, smooth(nut, 30), 0.9)
    # 後ろの受け金と左右の作動桿
    o = [(-1.98, 8.55)] + [p for p in arc(0, MAG, 1.86, 158, 382, 14)] + [(1.98, 8.55), (1.24, 8.55), (1.24, 7.5)] + \
        [p for p in arc(0, MAG, 1.40, 28, -208, 14)] + [(-1.24, 7.5), (-1.24, 8.55)]
    pl = Plate(o, 0.34, x0 - 0.02, plane="YZ", name="yoke", mat=M["bars"])
    bevel_sel(pl, lambda m, e: m.x < x0 - 0.1, 0.05, 1, 50)
    add(P, pl, 0.8)
    for s in (1, -1):
        bar = Plate(rounded([(11.6, 7.78), (30.2, 7.78), (30.2, 8.62), (15.6, 8.62), (15.2, 8.35), (13.4, 8.35), (13.0, 8.62), (11.6, 8.62)],
                            [0.2, 0, 0, 0.15, 0.1, 0.1, 0.15, 0.2], 3), 0.24, s * 1.35, name="bar", mat=M["bars"])
        bevel_sel(bar, lambda m, e: True, 0.035, 1, 50)
        add(P, bar, 0.9)


def build_bolt():
    P = "Bolt"
    b = Lathe([(10.45, 0.0), (10.45, 0.78), (10.6, 0.88), (10.62, 1.02), (11.2, 1.15), (16.55, 1.15), (16.6, 1.10), (16.72, 1.10), (16.77, 1.15),
               (17.5, 1.15), (BREECH, 1.06), (BREECH, 0.42), (17.55, 0.36), (17.55, 0.13), (17.35, 0.13), (17.35, 0)], 30, "X", (0, 0, BORE),
              name="bolt", mat=M["steel"])
    cut(b, Box((3.6, 0.5, 0.56), (16.2, -1.12, BORE), name="c"), Box((3, 0.5, 0.4), (17.1, 1.12, BORE - 0.15), name="c"))
    add(P, smooth(b, 30), 1.2)
    ex = Plate(rounded([(14.5, 1.0), (17.78, 1.0), (17.78, 1.06), (17.62, 1.10), (17.62, 1.22), (17.45, 1.27), (14.9, 1.27), (14.5, 1.2)],
                       [0, 0, 0, 0, 0.05, 0.05, 0.1, 0.05], 2), 0.5, BORE, plane="XY", name="extr", mat=M["bars"])
    ex.data.transform(Matrix.Scale(-1, 4, Vector((0, 1, 0))))
    ex.data.flip_normals()
    add(P, smooth(ex, 30), 1.3)
    add(P, screw((15.1, -1.24, BORE), "-Y", 0.13, 0.03, 0, M["screw"], 10, 0, kind="none", sink=0.1), 1.2)
    sl = Plate(rounded([(11.5, 8.42), (15.75, 8.42), (15.75, 9.3), (11.5, 9.3)], 0.15, 2), 2.36, name="slide", mat=M["bars"])
    bevel_sel(sl, lambda m, e: m.z < 8.8, 0.06, 1, 50)
    add(P, sl, 0.8)


def build_lifter():
    P = "Lifter"
    x0, x1 = 11.55, 18.95

    def ring(x, dz=0.0, h=50):
        o = arc(0, 6.80 + dz, 1.38, -90 - h, -90 + h, 10)
        i = arc(0, 6.80 + dz, 1.15, -90 + h, -90 - h, 10)
        return [(x, y, z) for y, z in o + i]
    t = loft([ring(x0), ring(x1 - 0.5), ring(x1, 0.07)], "lifter", M["steel"])
    cut(t, Plate(obround(x1 + 0.1, 0, 1.9, 0.95, 6), 3, 5.5, plane="XY", name="c"))
    arms = []
    for s in (1, -1):
        a = Plate(rounded([(10.35, 5.98), (11.3, 5.98), (11.75, 5.85), (13.6, 5.85), (13.6, 6.15), (12.2, 6.75), (10.35, 6.75)],
                          [0.36, 0.1, 0.1, 0.05, 0.1, 0.5, 0.36], 3), 0.18, s * 1.0, name="arm", mat=M["steel"])
        arms.append(a)
    union(t, *arms)
    bevel_sel(t, lambda m, e: True, 0.03, 1, 50)
    add(P, t, 1.1)
    pin = Lathe([(-1.28, 0.2), (1.28, 0.2)], 12, "Y", (LIFT_PIVOT[0], 0, LIFT_PIVOT[2]), name="lpin", mat=M["screw"])
    add(P, smooth(pin, 35), 0.5)


def build_trigger():
    f = curve([(5.98, 5.75), (5.74, 4.7), (5.6, 3.6), (5.72, 2.95), (6.12, 2.42)], 0.03)
    f = adapt(f, 9, 0.8)
    r = curve([(5.86, 2.26), (5.4, 2.72), (5.1, 3.6), (5.06, 4.7), (4.98, 5.75)], 0.03)
    r = adapt(r, 12, 0.9)
    t = Plate([tuple(p) for p in f] + [tuple(p) for p in r], 0.7, name="trigger", mat=M["blue"])
    bevel_sel(t, lambda m, e: m.z < 5.7, 0.13, 2, 50)
    add("Trigger", t, 1.3)
    hub = Lathe([(-0.36, 0.55), (0.36, 0.55)], 16, "Y", TRIG_PIVOT, name="hub", mat=M["blue"])
    arm = Plate([(4.98, 5.7), (5.98, 5.7), (5.95, 6.3), (5.0, 6.3)], 0.68, name="tarm", mat=M["blue"])
    union(hub, arm)
    add("Trigger", hub, 0.5)


def build_safety():
    x, _, z = SAFETY_POS
    e = 0.05
    # 静止 = 安全 (右へ突き出す)。左へ 0.45 押すと赤帯が左に出て発射可
    b = Lathe([(-1.34, 0), (-1.34, 0.3), (-1.29, 0.355), (0.50, 0.355), (0.50, 0.30), (0.53, 0.30), (0.53, 0.355), (0.84 - e, 0.355),
               (0.84, 0.355 - e), (0.84, 0)], 18, "Y", (x, 0, z), name="safety", mat=M["screw"])
    add("Safety", smooth(b, 35), 1.3)


BUILD = [build_receiver, build_barrel, build_ghost, build_stock, build_rack, build_pump, build_bolt, build_lifter, build_trigger,
         build_safety]


# ================================================================ 12 番実包 (block-out 用の仮)
def shell_dummy():
    r = 1.015
    b = Lathe([(-2.85, 0), (-2.85, 1.125), (-2.67, 1.125), (-2.65, 1.03), (-1.25, 1.03), (-1.24, r), (2.7, r), (2.85, 0.85), (2.65, 0)],
              24, "X", name="shell", mat=M["red"])
    return smooth(b, 35)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--block", action="store_true")
    ap.add_argument("--only", default="")
    ap.add_argument("--views", default="side,side2")
    a = ap.parse_args()
    reset(12)
    flat_mats()
    for f in BUILD:
        f()
        log(f.__name__)
    for p, obs in PARTS.items():
        print(p, sum(tris(o) for o in obs), [(o.name, tris(o), check_solid(o)) for o in obs])
    print("TOTAL", sum(tris(o) for obs in PARTS.values() for o in obs))
    objs = [o for obs in PARTS.values() for o in obs]
    d = shell_dummy()
    for x in RACK_X:
        for z in RACK_Z:
            s = dup(d, "sad")
            s.location = V(x, RACK_Y, z)
            objs.append(s)
    bpy.data.objects.remove(d)
    bpy.context.view_layer.update()
    lo, hi = bounds(objs)
    log("bounds", [round(v * 100, 2) for v in lo], [round(v * 100, 2) for v in hi], "L", round((hi.x - lo.x) * 100, 2))
    r = studio(objs, "block", tuple(a.views.split(",")), res=(1400, 560), samples=16, fill=1.06)
    contact(r, "block_sheet.png", cols=1)


if __name__ == "__main__":
    main()
