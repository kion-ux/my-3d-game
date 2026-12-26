#!/usr/bin/env python
"""S12 STORMGATE (12 番ポンプ散弾銃) と 12 番実包 SM_Shell_12g / _Spent の生成

  python gen_s12.py                 全出力を作り直す (アトラス 4096)
  python gen_s12.py --preview       低解像度の確認だけ。書き出しなし
  python gen_s12.py --only gun|shell
  python gen_s12.py --block         材質なしの形状確認
  python gen_s12.py --no-bake       既存の T_S12 / T_Ammo12 のまま FBX・JSON・確認シートだけ作り直す

寸法はすべて cm・銃空間 (O = 握把で中指が巻く中心, +X 銃口, +Y 左, +Z 上)。
twlib に渡す直前に m へ直す。
"""
import argparse
import contextlib
import hashlib
import json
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
    "cap": ((0.10, 0.102, 0.10), 0.6, 1), "bead": ((0.78, 0.57, 0.28), 0.3, 1), "safety": ((0.06, 0.06, 0.065), 0.35, 1), "liner": ((0.022, 0.022, 0.022), 0.6, 0),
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
        Lathe([(1.7, 0.92), (1.95, 1.08), (2.75, 1.21)], 14, "X", (0, 0, BORE), name="c3"),
        Box((12.4, 0.36, 0.64), (11.6, -1.19, BORE), name="c3b"),                    # 抽筒子の逃げ溝
        Lathe([(17.0, 1.29), (21.5, 1.29)], 28, "X", (0, 0, BORE), name="c4"),
        Lathe([(18.5, 1.25), (21.5, 1.25)], 22, "X", (0, 0, MAG), name="c5"),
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
            pn = Lathe([(-0.3, r), (0.05, r), (0.085, r - 0.035), (0.085, r * 0.45), (0.06, r * 0.3), (0.06, 0)], 12,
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
    prof = [(BREECH, 1.17), (BREECH, 1.30), (BREECH + 0.06, 1.35), (25.6, 1.35), (27.2, 1.30), (31.0, 1.13), (36.0, 1.07),
            (63.62, 1.07), (63.72, 1.17), (64.46, 1.17), (MUZZLE, 1.09), (MUZZLE, 1.045), (64.52, 1.035), (64.52, 1.005),
            (64.57, 0.99), (64.57, 0.96), (64.46, 0.922), (26.0, 0.922), (24.7, 1.035), (BREECH + 0.24, 1.035), (BREECH + 0.21, 1.15)]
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
        add(P, smooth(Lathe(rr, 20, "X", (0, 0, BORE), name="spacer", mat=M["blue"]), 30), 0.6)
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
                (60.60, 0)], 28, "X", (0, 0, MAG), name="cap", mat=M["cap"])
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
    cut(fs, Lathe([(59, 1.0), (64, 1.0)], 16, "X", (0, 0, BORE), name="c"))
    bevel_sel(fs, lambda m, e: m.z > 10.6, 0.035, 1, 40)
    add(P, fs, 1.3)
    bd = Lathe([(-0.21, 0.0), (-0.175, 0.115), (-0.07, 0.205), (0.07, 0.205), (0.175, 0.115), (0.21, 0.0)], 12, "X",
               (62.62, 0, SIGHT), name="bead", mat=M["bead"])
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
FOREND_UV = {}


def forend_uv(me, uv, mi):
    """先台の外面を 1 枚に開く (輪ごとに島が割れるのを防ぐ)。周長 × 溝に沿った長さ"""
    sec = resample(FOREND_UV["sec"], 0.02)[0]
    cz = 6.6
    # 断面は 下 → 左上 → (開口) → 右上 → 下 と回る。右側は終点から測った負の長さにして 1 本につなぐ
    th = np.arctan2(sec[:, 0], cz - sec[:, 1])
    ln = np.r_[0, np.cumsum(np.linalg.norm(np.diff(sec, axis=0), axis=1))]
    ln = np.where(np.arange(len(sec)) <= len(sec) // 2, ln, ln - ln[-1])
    o = np.argsort(th)
    th, ln = th[o], ln[o]
    x, d = np.array(FOREND_UV["x"]), np.array(FOREND_UV["top"])
    sx = np.r_[0, np.cumsum(np.hypot(np.diff(x), np.diff(d)))]
    for p in me.polygons:
        if p.material_index not in mi:
            continue
        c, n = p.center / C, p.normal
        if abs(n.x) > 0.97 or math.hypot(c.y, c.z - MAG) < 1.5 or (c.z > 7.4 and abs(c.y) < 1.6) or n.z > 0.9:
            continue
        for li in p.loop_indices:
            q = me.vertices[me.loops[li].vertex_index].co / C
            uv[li] = np.interp(math.atan2(q.y, cz - q.z), th, ln) * 0.01, np.interp(q.x, x, sx) * 0.01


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
        rings += [ring(u + pit * 0.00, 0.015), ring(u + pit * 0.13, 0.17), ring(u + pit * 0.35, 0.17), ring(u + pit * 0.49, 0.015)]
    rings += [ring(x1 - 1.05, 0.0), ring(x1 - 0.55, 0.0), ring(x1 - 0.25, 0.05), ring(x1 - 0.08, 0.17), ring(x1, 0.34)]
    FOREND_UV["sec"] = loop
    FOREND_UV["x"] = [q[0][0] for q in rings]
    FOREND_UV["top"] = [min(z for _, y, z in q) for q in rings]                      # 下端の高さ = 溝の深さ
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
    cut(b, Box((3.6, 0.5, 0.56), (16.2, -1.12, BORE), name="c"), Box((9, 0.5, 0.80), (14.2, 1.15, 9.80), name="c"))
    add(P, smooth(b, 30), 1.2)
    ex = Plate(rounded([(14.5, 1.0), (17.78, 1.0), (17.78, 1.06), (17.62, 1.10), (17.62, 1.22), (17.45, 1.27), (14.9, 1.27), (14.5, 1.2)],
                       [0, 0, 0, 0, 0.05, 0.05, 0.1, 0.05], 2), 0.5, BORE, plane="XY", name="extr", mat=M["bars"])
    ex.data.transform(Matrix.Scale(-1, 4, Vector((0, 1, 0))))
    ex.data.flip_normals()
    add(P, smooth(ex, 30), 1.3)
    add(P, screw((15.1, -1.24, BORE), "-Y", 0.13, 0.03, 0, M["screw"], 10, 0, kind="none", sink=0.1), 1.2)
    sl = Plate(rounded([(11.5, 8.42), (15.75, 8.42), (15.75, 8.96), (11.5, 8.96)], 0.12, 2), 2.36, name="slide", mat=M["bars"])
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
    # 静止 = 発射可 (赤帯が左に見える)。右へ 0.45 押すと安全。エンジン側は動かさないので、撃てる状態を基準にする
    b = Lathe([(-0.89, 0), (-0.89, 0.305), (-0.84, 0.355), (0.90, 0.355), (0.92, 0.335), (1.17, 0.335), (1.19, 0.355), (1.29 - e, 0.355),
               (1.29, 0.355 - e), (1.29, 0)], 18, "Y", (x, 0, z), name="safety", mat=M["safety"])
    add("Safety", smooth(b, 35), 1.3)


BUILD = [build_receiver, build_barrel, build_ghost, build_stock, build_rack, build_pump, build_bolt, build_lifter, build_trigger,
         build_safety]


# ================================================================ 12 番実包
SHELL_X0 = -SHELL_L / 2                 # 底面。撃ち殻も同じ位置に底を置く


def xring(x, r, n=24, dx=None, dr=None):
    """X 軸まわりの断面。dx/dr(i) で折り目の凹凸を付ける"""
    out = []
    for i in range(n):
        a = math.tau * i / n
        q = r + (dr(i) if dr else 0.0)
        out.append((x + (dx(i) if dx else 0.0), q * math.sin(a), q * math.cos(a)))
    return out


def build_shell(name, spent=False):
    b = SHELL_X0
    fold = lambda i: (0.0, 0.30, 1.0, 0.30)[i % 4]                       # 星形の折り目 6 本
    if not spent:
        rings = [xring(b + 1.53, 1.0), xring(2.45, 1.015), xring(2.75, 0.95), xring(2.84, 0.835),
                 xring(2.80, 0.70, dx=lambda i: -0.05 * fold(i)), xring(2.71, 0.42, dx=lambda i: -0.09 * fold(i)),
                 xring(2.62, 0.15, dx=lambda i: -0.05 * fold(i)), xring(2.57, 0.04)]
    else:
        L = b + SHELL_SPENT
        pet = lambda k: (lambda i: k * (0.55 - fold(i)))                 # 開いた花弁の名残
        rings = [xring(b + 1.53, 1.0), xring(2.60, 1.015), xring(3.30, 1.02, dr=pet(0.035)),
                 xring(L, 1.045, dr=pet(0.10), dx=lambda i: -0.10 * fold(i)), xring(L - 0.02, 0.975, dr=pet(0.10), dx=lambda i: -0.10 * fold(i)),
                 xring(3.10, 0.94, dr=pet(0.02)), xring(-0.9, 0.91)]
    h = smooth(loft(rings, "hull", M["hull"]), 42)
    if spent:                                                            # 筒底の詰め物だけ別の色
        assign(h, M["wad"], [p.index for p in h.data.polygons if abs(p.normal.x) > 0.9 and abs(p.center.x / C + 0.9) < 0.05])
    hd = Lathe([(b + 0.35, 0), (b + 0.35, 0.40), (b, 0.42), (b, 1.07), (b + 0.05, 1.125), (b + 0.17, 1.125), (b + 0.215, 1.04),
                (b + 1.50, 1.036), (b + 1.58, 1.005), (b + 1.58, 0)], 24, "X", name="head", mat=M["shead"])
    pr = Lathe([(b + 0.03, 0), (b + 0.03, 0.22), (b + 0.005, 0.27), (b + 0.005, 0.355), (b + 0.05, 0.39), (b + 0.3, 0.39), (b + 0.3, 0)], 11, "X",
               name="primer", mat=M["primer"])
    if spent:                                                            # 撃針痕
        cut(pr, Lathe([(b - 0.1, 0.12), (b + 0.05, 0.10), (b + 0.09, 0)], 10, "X", name="c"))
    ob = join([h, smooth(hd, 32), smooth(pr, 32)], name)
    return ob


# ================================================================ 刻印の画像
SERIAL = "HW12-00648"


def save_mask(name, im):
    from PIL import Image
    p = PREVIEW / "stamps" / f"s12_{name}.png"
    p.parent.mkdir(parents=True, exist_ok=True)
    Image.merge("RGBA", (im, im, im, Image.new("L", im.size, 255))).save(p)
    return p


class Sheet:
    """cm 座標で描く刻印画像。flip = 左面 (右が -X) 用"""

    def __init__(self, x0, x1, z0, z1, ppc=130, flip=False):
        from PIL import Image, ImageDraw
        self.x0, self.x1, self.z0, self.z1, self.k, self.flip = x0, x1, z0, z1, ppc * 2, flip
        self.im = Image.new("L", (round((x1 - x0) * self.k), round((z1 - z0) * self.k)), 0)
        self.d = ImageDraw.Draw(self.im)

    def p(self, q):
        x = (self.x1 - q[0]) if self.flip else (q[0] - self.x0)
        return x * self.k, (self.z1 - q[1]) * self.k

    def line(self, pts, w, fill=255):
        a = [self.p(q) for q in pts]
        self.d.line(a, fill=fill, width=max(1, round(w * self.k)), joint="curve")
        r = w * self.k / 2
        for e in (a[0], a[-1]):
            self.d.ellipse([e[0] - r, e[1] - r, e[0] + r, e[1] + r], fill=fill)

    def disc(self, c, r, fill=255):
        x, y = self.p(c)
        r *= self.k
        self.d.ellipse([x - r, y - r, x + r, y + r], fill=fill)

    def text(self, s, c, h, font=tw.mats.FONT_SERIF, spacing=0.0):
        """h = 大文字の高さ"""
        from PIL import ImageFont
        f = ImageFont.truetype(font, 400)
        b = f.getbbox("H")
        f = ImageFont.truetype(font, round(400 * h * self.k / (b[3] - b[1])))
        b = f.getbbox("H")
        ws = [f.getlength(ch) + spacing * self.k for ch in s]
        x, y = self.p(c)
        x -= (sum(ws) - spacing * self.k) / 2
        for ch, w in zip(s, ws):
            self.d.text((x, y - (b[1] + b[3]) / 2), ch, fill=255, font=f)
            x += w
        return (sum(ws) - spacing * self.k) / self.k

    def mark(self, c, size, fill=255):
        """社印: 角形の水門枠の下に三段の波"""
        x, y = self.p(c)
        k = size * self.k / 100.0
        q = lambda a, b: (x + (a - 50) * k, y + (b - 50) * k)
        box_ = lambda a, b, c_, d_: self.d.rectangle([*q(a, b), *q(c_, d_)], fill=fill)
        box_(16, 8, 84, 16)
        box_(18, 16, 28, 54)
        box_(72, 16, 82, 54)
        box_(34, 22, 66, 40)
        box_(47, 16, 53, 22)
        for i in range(3):
            pts = [q(6 + t * 0.88, 62 + i * 13 + 3.2 * math.sin(t / 100 * math.tau * 2.5)) for t in range(101)]
            self.d.line(pts, fill=fill, width=max(1, round(6 * k)), joint="curve")

    def save(self, name):
        from PIL import Image
        return save_mask(name, self.im.resize((self.im.width // 2, self.im.height // 2), Image.LANCZOS))


def resample(pts, step, closed=True):
    p = np.asarray(list(pts) + ([pts[0]] if closed else []), float)
    t = np.r_[0, np.cumsum(np.linalg.norm(np.diff(p, axis=0), axis=1))]
    n = max(8, round(t[-1] / step))
    u = np.linspace(0, t[-1], n + 1)
    return np.stack([np.interp(u, t, p[:, 0]), np.interp(u, t, p[:, 1])], 1), t[-1]


def wave_border(sh, path, rad, width=0.30, amp=0.066, period=0.56):
    """二重線の間を走る波の縁飾り。path は反時計回り"""
    o = rounded(path, rad, 6)
    i = inset(o, width)
    m, ln = resample(inset(o, width / 2), 0.02)
    d = np.gradient(m, axis=0)
    nr = np.stack([-d[:, 1], d[:, 0]], 1)
    nr /= np.linalg.norm(nr, axis=1, keepdims=True) + 1e-12
    ph = np.linspace(0, math.tau * round(ln / period), len(m))
    # 前のめりの波: 位相をずらして波頭を傾ける
    w = m + nr * (amp * np.sin(ph + 0.20 * np.sin(ph)))[:, None]
    for q, k in ((o, 0.055), (i, 0.035)):
        sh.line(list(q) + [q[0], q[1]], k)
    sh.line([tuple(v) for v in w], 0.045)


def surge(sh, x0, x1, zc, h, n):
    """巻き込む大波の列 (彫刻の本図)"""
    p = (x1 - x0) / n
    for i in range(n):
        cx = x0 + (i + 0.62) * p
        c = (cx, zc + 0.10 * h)
        r = 0.80 * h
        s = (cx - 0.86 * p, zc - 0.92 * h)
        top = (c[0], c[1] + r)
        back = [(s[0] + (top[0] - s[0]) * t, s[1] + (top[1] - s[1]) * (t * t * (3 - 2 * t)) ** 0.8) for t in np.linspace(0, 1, 30)]
        sp = []
        for a in np.linspace(0, math.radians(500), 80):
            q = r * (1 - a / math.radians(500)) ** 0.75 + 0.05 * h
            sp.append((c[0] + q * math.sin(a), c[1] + q * math.cos(a)))
        sh.line(back + sp[1:], 0.062)
        for k, (dz, e) in enumerate(((0.26, 0.90), (0.50, 0.74), (0.72, 0.56))):      # 波の背の影線
            b = [(x + 0.10 * p * (k + 1), z - dz * h * smoothstep(j / 29, 0.05, 0.45)) for j, (x, z) in enumerate(back)][3:int(30 * e)]
            sh.line([(float(x), max(float(z), zc - 0.92 * h)) for x, z in b], 0.034)
        for a, rr in ((35, 1.32), (62, 1.42), (12, 1.36)):                          # しぶき
            sh.disc((c[0] + rr * r * math.sin(math.radians(a)), c[1] + rr * r * math.cos(math.radians(a))), 0.045)


REC_R, REC_L = (0.8, 21.0, 5.3, 10.7), (0.8, 8.4, 5.3, 10.7)


def engrave_right():
    sh = Sheet(*REC_R)
    path = [(1.35, 5.92), (20.5, 5.92), (20.5, 10.22), (18.6, 10.22), (18.6, 8.12), (9.9, 8.12), (9.9, 10.22), (3.35, 10.22), (1.35, 9.15)]
    wave_border(sh, path, [0.3, 0.3, 0.3, 0.3, 0.35, 0.35, 0.3, 0.8, 0.8])
    for c in ((4.1, 6.15), (10.75, 6.35)):                                            # ピンのまわりは飾りを切って輪で受ける
        sh.disc(c, 0.42, 0)
        sh.line(arc(*c, 0.40, 0, 360, 48), 0.045)
    sh.text("STORMGATE", (5.85, 9.02), 0.64, spacing=0.07)
    sh.line([(2.2, 8.36), (9.25, 8.36)], 0.04)
    sh.mark((2.85, 7.30), 1.28)
    sh.text("HOHENWEHR ARSENAL", (6.50, 7.83), 0.29, spacing=0.05)
    sh.text("12 GAUGE  2\u00be IN  70 MM", (6.50, 7.27), 0.255, tw.mats.FONT_COND, 0.03)
    sh.text("S12  No. " + SERIAL, (6.50, 6.74), 0.255, tw.mats.FONT_COND, 0.03)
    surge(sh, 12.15, 20.05, 6.96, 0.62, 5)
    return sh.save("right")


def engrave_left():
    sh = Sheet(*REC_L, flip=True)
    wave_border(sh, [(1.35, 5.92), (8.0, 5.92), (8.0, 10.22), (3.35, 10.22), (1.35, 9.15)], [0.3, 0.3, 0.3, 0.8, 0.8])
    sh.disc((4.1, 6.15), 0.42, 0)
    sh.line(arc(4.1, 6.15, 0.40, 0, 360, 48), 0.045)
    sh.mark((5.05, 8.72), 1.85)
    sh.text("HOHENWEHR", (4.72, 7.46), 0.42, spacing=0.07)
    sh.text("ARSENAL", (4.72, 6.82), 0.32, spacing=0.10)
    return sh.save("left")


def checker_images():
    """握把の切り目の範囲と縁取り。横 = 前後 b -2.5..2.5, 縦 = 軸 a -6.3..2.9"""
    ol = curve([(-1.62, -5.55), (-1.86, -3.6), (-1.90, -1.2), (-1.62, 0.35), (-0.95, 1.15), (-0.05, 2.15), (0.95, 2.45), (1.62, 1.6), (1.92, 0.0),
                (1.92, -2.6), (1.74, -5.45), (0.75, -5.22), (0.02, -5.72), (-0.75, -5.22), (-1.62, -5.55)], 0.05)
    dia = [(0.02, -0.55), (0.98, -1.95), (0.02, -3.35), (-0.94, -1.95)]
    a, b = Sheet(-2.5, 2.5, -6.3, 2.9, 200), Sheet(-2.5, 2.5, -6.3, 2.9, 200)
    a.d.polygon([a.p(q) for q in ol], fill=255)
    a.d.polygon([a.p(q) for q in dia], fill=0)
    for w, e in ((0.055, 0.0),):
        b.line(ol, w)
        b.line(dia + dia[:2], w)
    b.line(inset(ol[:-1][::1] if poly_area(ol) > 0 else ol[:-1][::-1], -0.11) + [], 0.03)
    m = Sheet(-2.5, 2.5, -6.3, 2.9, 200)
    m.mark((0.02, -1.95), 0.86)
    return a.save("chk"), b.save("chkb"), m.save("chkm")


def poly_area(p):
    p = np.asarray(p)
    q = np.roll(p, -1, 0)
    return float((p[:, 0] * q[:, 1] - q[:, 0] * p[:, 1]).sum() / 2)


def cartouche():
    """銃床右側の検査印"""
    sh = Sheet(-1.5, 1.5, -1.5, 1.5, 220)
    sh.line(arc(0, 0, 1.30, 0, 360, 80), 0.055)
    sh.line(arc(0, 0, 1.17, 0, 360, 80), 0.03)
    sh.mark((0, 0.18), 1.16)
    sh.text("12 \u00b7 648", (0, -0.72), 0.24, spacing=0.02)
    return sh.save("cart")


def shell_print():
    sh = Sheet(-1.75, 1.75, -0.7, 0.7, 260)
    sh.mark((-1.36, 0.02), 0.66)
    sh.text("HOHENWEHR", (0.36, 0.25), 0.235, tw.mats.FONT_COND, 0.02)
    sh.text("12/70  9 PELLET", (0.36, -0.20), 0.195, tw.mats.FONT_COND, 0.015)
    return sh.save("print")


def shell_head():
    """薬莢底の打刻"""
    from PIL import Image, ImageChops, ImageDraw, ImageFont
    px = 640
    im = Image.new("L", (px, px), 0)
    f = ImageFont.truetype(tw.mats.FONT_COND, round(px * 0.115))

    def put(txt, base, step, flip):
        nonlocal im
        for i, ch in enumerate(txt):
            off = (i - (len(txt) - 1) / 2) * step
            a = base + off if flip else base - off
            t = Image.new("L", (px, px), 0)
            ImageDraw.Draw(t).text((px / 2, px / 2), ch, fill=255, font=f, anchor="mm")
            t = t.rotate(a + 90 if flip else a - 90, resample=Image.BICUBIC)
            r = 0.325 * px
            im = ImageChops.lighter(im, ImageChops.offset(t, round(r * math.cos(math.radians(a))), round(-r * math.sin(math.radians(a)))))
    put("HOHENWEHR", 90, 15.5, False)
    put("12 \u00b7 12", 270, 14.0, True)
    return save_mask("head", im)


# ================================================================ 材質 (ベイク元)
class K:
    """G に足す小道具。座標は cm (アトラス前のオブジェクト座標 = 銃空間)"""

    def __init__(self, g):
        self.g = g
        s = g.node("ShaderNodeSeparateXYZ")
        g.put(s.inputs[0], g.pos(100.0))
        self.x, self.y, self.z = s.outputs
        n = g.node("ShaderNodeSeparateXYZ")
        g.put(n.inputs[0], g.node("ShaderNodeNewGeometry").outputs["Normal"])
        self.nx, self.ny, self.nz = n.outputs

    def vec(self, a, b, c=0.0):
        n = self.g.node("ShaderNodeCombineXYZ")
        for i, v in enumerate((a, b, c)):
            self.g.put(n.inputs[i], v)
        return n.outputs[0]

    def lin(self, a, b, c, d=0.0):
        """a*x + b*y + c*z + d"""
        g = self.g
        return g.add(g.add(g.mul(self.x, a), g.mul(self.y, b)), g.add(g.mul(self.z, c), d))

    def hyp(self, a, b):
        return self.g.math("SQRT", self.g.add(self.g.mul(a, a), self.g.mul(b, b)))

    def abs(self, a):
        return self.g.math("ABSOLUTE", a)

    def band(self, v, lo, hi, soft):
        return self.g.mul(self.g.ramp(v, lo - soft, lo), self.g.ramp(v, hi, hi + soft, 1.0, 0.0))

    def tri(self, v, period):
        """三角波 0..1"""
        f = self.g.math("FRACT", self.g.math("DIVIDE", v, period))
        return self.g.sub(1.0, self.g.mul(self.abs(self.g.sub(f, 0.5)), 2.0))


def cavity(g, dist=0.002, lo=0.28, hi=0.85):
    return g.inv(g.ramp(g.ao(dist, 3), lo, hi))


def metal(name, col, rough, bare=(0.46, 0.45, 0.43), wear=0.40, scr=0.30, grain=0.10, crystal=0.0, direction=(1, 0, 0), dirt=0.6, rad=0.00045, seed=0.0,
          marks=None, mark_col=(0.36, 0.35, 0.33), deep=2.8, rub=None, relief=None, tint=None, lines=0.0, cross=0.22):
    """皮膜つきの鋼。むら → 稜線の艶 → 手擦れ → 角の地金 → 擦り傷 → 隅の汚れ → 刻印 の順に重ねる。
    relief(g,k) = (高さ, 山の擦れ, 谷の汚れ), tint(g,k,base) = 焼けや煤"""
    def build(g):
        k = K(g)
        n1 = g.noise(g.pos(70, (seed, 0, 0)), 1.0, 5.0, 0.6)
        n2 = g.noise(g.pos(1500, (0, seed, 0)), 1.0, 2.0, 0.5)
        low = g.noise(g.pos(17, (seed, 3, 1)), 1.0, 3.0, 0.5)
        t = g.ramp(g.add(g.mul(n1, 0.65), g.mul(low, 0.35)), 0.32, 0.68)
        e = g.wear(rad, wear, 260)
        sheen = g.ramp(g.edge(rad * 3.5, 4.0, 2), 0.05, 0.8)
        s = g.scratches(95, direction, 0.03, seed)
        s2 = g.scratches(140, tuple(1 if d == 0 else 0 for d in direction), 0.02, seed + 5)
        s = g.max(s, g.mul(s2, cross))
        cav = cavity(g)
        base = g.mix(col[0], col[1], t)
        ro = g.add(g.lerp(rough[0], rough[1], t), g.mul(g.sub(n2, 0.5), 0.14))
        h = g.sub(g.mul(n2, grain), g.mul(s, 0.45))
        if crystal:                                                                  # 燐酸塩皮膜の結晶粒
            v = g.voronoi(g.pos(1250, (seed, 1, 2)), 1.0)
            base = g.mix(base, tuple(c * 1.45 for c in col[1]), g.mul(g.ramp(v, 0.15, 0.55, 1.0, 0.0), 0.35))
            h = g.add(h, g.mul(v, crystal))
        base = g.mix(base, tuple(c * 1.7 for c in col[1]), g.mul(sheen, 0.55))
        ro = g.sub(ro, g.mul(sheen, 0.10))
        bare_f = g.max(e, g.mul(s, scr))
        if rub is not None:
            rb = g.mul(rub(g, k), g.ramp(g.noise(g.pos((150, 700, 700), (seed, 2, 0)), 1.0, 6.0, 0.70), 0.42, 0.70))
            base = g.mix(base, tuple(c * 2.3 for c in col[1]), g.mul(rb, 0.7))
            ro = g.sub(ro, g.mul(rb, 0.16))
        dark = g.mul(cav, g.ramp(g.noise(g.pos(420), 1.0, 4.0), 0.25, 0.65))
        if relief is not None:
            rh, tip, deepm = relief(g, k)
            h = g.add(h, rh)
            bare_f = g.max(bare_f, g.mul(tip, g.ramp(n1, 0.35, 0.65, 0.15, 0.75)))
            dark = g.max(dark, deepm)
        base = g.mix(base, bare, bare_f)
        ro = g.lerp(ro, 0.29, bare_f)
        if tint is not None:
            base, ro = tint(g, k, base, ro)
        base = g.mix(base, (0.030, 0.026, 0.021), g.mul(dark, dirt))
        ro = g.lerp(ro, 0.74, g.mul(dark, dirt))
        if lines:                                                                    # 研磨目
            ln = g.noise(g.pos(tuple(60 if d else 4200 for d in direction)), 1.0, 3.0, 0.5)
            h = g.add(h, g.mul(ln, lines))
            ro = g.add(ro, g.mul(g.sub(ln, 0.5), 0.16))
        if marks is not None:
            st = marks(g)
            cut_ = g.mul(st, g.ramp(g.noise(g.pos(330, (7, seed, 0)), 1.0, 4.0), 0.25, 0.60, 0.68, 1.0))
            base = g.mix(base, mark_col, g.mul(cut_, 0.9))
            ro = g.lerp(ro, 0.42, g.mul(st, 0.8))
            h = g.sub(h, g.mul(st, deep))
        return dict(base=base, rough=g.math("MAXIMUM", ro, 0.14), metal=1.0, normal=g.bump(h, 0.00005, 0.9, g.round_edges(rad * 0.8)))
    return proc_mat("s12_" + name, build)


def plastic(name, col, rough=(0.50, 0.62), stipple=0.5, marks=None, relief=None, dust=0.35, seed=0.0):
    def build(g):
        k = K(g)
        n1 = g.noise(g.pos(60, (seed, 0, 0)), 1.0, 5.0, 0.6)
        n2 = g.noise(g.pos(2600), 1.0, 2.0, 0.6)
        v = g.ramp(g.voronoi(g.pos(1500), 1.0), 0.15, 0.75)
        edge = g.ramp(g.edge(0.0009, 5.0, 3), 0.08, 0.8)
        s = g.scratches(110, (1, 0, 0), 0.02, 2.0 + seed)
        base = g.mix(col[0], col[1], n1)
        ro = g.add(g.lerp(rough[0], rough[1], n1), g.mul(g.sub(n2, 0.5), 0.12))
        base = g.mix(base, tuple(c * 2.0 for c in col[1]), g.max(g.mul(edge, 0.5), g.mul(s, 0.35)))
        ro = g.sub(ro, g.mul(edge, 0.08))
        h = g.sub(g.mul(v, stipple), g.mul(s, 0.5))
        gr = g.mul(cavity(g, 0.0025, 0.30), g.ramp(g.noise(g.pos(300), 1.0, 5.0), 0.30, 0.70))
        if relief is not None:
            rh, tip, deepm = relief(g, k)
            h = g.add(h, rh)
            base = g.mix(base, tuple(c * 1.8 for c in col[1]), g.mul(tip, 0.35))
            gr = g.max(gr, g.mul(deepm, 0.8))
        base = g.mix(base, (0.080, 0.071, 0.057), g.mul(gr, dust))
        ro = g.lerp(ro, 0.80, g.mul(gr, 0.7))
        if marks is not None:
            base, ro, h = marks(g, k, base, ro, h)
        return dict(base=base, rough=ro, metal=0.0, normal=g.bump(h, 0.00005, 0.9, g.round_edges(0.0004)))
    return proc_mat("s12_" + name, build)


def walnut(name, slope=0.0, checker=False, seed=0.0, tone=1.0):
    """油仕上げの胡桃。樹心を銃の下に置いた年輪 + 繊維 + 導管 + 縮み杢。slope = 木目の傾き (後ろ下がり)"""
    imgs = checker_images() if checker else None
    cart = cartouche() if checker else None

    def build(g):
        k = K(g)
        s = g.add(k.x, g.mul(k.z, slope))                                             # 木目方向
        v = g.sub(k.z, g.mul(k.x, slope))
        warp = g.sub(g.noise(k.vec(g.mul(s, 0.075), g.mul(k.y, 0.16), g.mul(v, 0.16)), 1.0, 3.0, 0.5), 0.5)
        wob = g.sub(g.noise(k.vec(g.mul(s, 0.30), g.mul(k.y, 0.9), g.mul(v, 0.9)), 1.0, 4.0, 0.55), 0.5)
        rr = k.hyp(g.add(k.y, 3.4 + seed), g.add(v, 9.0))
        rr = g.add(g.add(rr, g.mul(warp, 5.5)), g.mul(wob, 0.55))
        ring = g.noise(k.vec(g.mul(rr, 3.1), g.mul(s, 0.05), seed), 1.0, 4.0, 0.62)
        streak = g.ramp(g.noise(k.vec(g.mul(rr, 1.05), g.mul(s, 0.045), 4.0 + seed), 1.0, 4.0, 0.55), 0.50, 0.70)
        fib = g.noise(k.vec(g.mul(s, 0.9), g.mul(k.y, 30), g.mul(v, 30)), 1.0, 3.0, 0.6)
        pore = g.ramp(g.noise(k.vec(g.mul(s, 2.1), g.mul(k.y, 40), g.mul(v, 40)), 1.0, 2.0, 0.5), 0.61, 0.71)
        curl = g.noise(k.vec(g.mul(g.add(s, g.mul(warp, 3.0)), 2.3), g.mul(k.y, 0.45), g.mul(v, 0.45)), 1.0, 3.0, 0.55, 0.5)
        curl = g.mul(g.sub(g.ramp(curl, 0.30, 0.70), 0.5), g.ramp(g.noise(g.pos(9, (seed, 5, 2)), 1.0, 2.0), 0.40, 0.66, 0.15, 1.0))
        t = g.add(g.add(g.mul(ring, 0.80), g.mul(curl, 0.26)), g.mul(g.sub(fib, 0.5), 0.20))
        d_, l_ = tuple(c * tone for c in (0.052, 0.0215, 0.0092)), tuple(c * tone for c in (0.235, 0.118, 0.050))
        c = g.mix(d_, l_, g.ramp(t, 0.18, 0.72))
        c = g.mix(c, tuple(q * 0.5 for q in d_), g.mul(streak, 0.70))
        c = g.mix(c, (0.020, 0.009, 0.005), g.mul(pore, 0.55))
        use = g.ramp(g.noise(g.pos(45, (1, 2, seed)), 1.0, 5.0, 0.6), 0.38, 0.68)
        w = g.wear(0.0010, 0.37, 150)
        gr = cavity(g, 0.004, 0.38, 0.85)
        sc = g.max(g.scratches(42, (1, 0, 0), 0.022, 3.0 + seed), g.mul(g.scratches(60, (0, 0, 1), 0.018, 9.0 + seed), 0.7))
        dent = g.mul(g.ramp(g.voronoi(g.pos((75, 105, 105), (seed, 0, 4)), 1.0), 0.05, 0.16, 1.0, 0.0), g.ramp(g.noise(g.pos(24, (8, 1, seed)), 1.0, 2.0), 0.56, 0.64))
        ro = g.add(g.lerp(0.36, 0.47, fib), g.mul(g.sub(0.5, curl), 0.05))
        ro = g.sub(ro, g.mul(use, 0.09))
        c = g.mix(c, (0.33, 0.185, 0.090), g.mul(g.max(w, g.mul(sc, 0.55)), 0.45))
        dk = g.mul(gr, 0.72)
        h = g.sub(g.mul(fib, 0.10), g.add(g.mul(pore, 0.42), g.add(g.mul(sc, 0.5), g.mul(dent, 2.2))))
        if checker:
            a_, b_ = k.lin(SG, 0, CG), k.lin(CG, 0, -SG)                              # 握把座標 (軸, 前後)
            cx, cz = gp(-1.7, 0.0)
            u, up, sz = (CG, 0, -SG), (SG, 0, CG), (0.05, 0.092)
            A = B = Q = None
            for sg in (1, -1):
                q = [g.stamp(i, V(cx, sg * 1.5, cz), u, up, sz, (0, sg, 0)) for i in imgs]
                if A is None:
                    A, B, Q = q
                else:
                    A, B, Q = g.max(A, q[0]), g.max(B, q[1]), g.max(Q, q[2])
            p = 0.128                                                                 # 1 インチ 20 本相当
            d1, d2 = g.add(g.mul(a_, 0.515), g.mul(b_, 0.857)), g.sub(g.mul(a_, 0.515), g.mul(b_, 0.857))
            ck = g.min(k.tri(d1, p), k.tri(d2, p))
            A = g.mul(A, g.inv(B))
            deepm, tip = g.mul(g.ramp(ck, 0.0, 0.50, 1.0, 0.0), A), g.mul(g.ramp(ck, 0.62, 0.95), A)
            c = g.mix(c, (0.30, 0.165, 0.080), g.mul(g.mul(tip, use), 0.34))
            brand = g.stamp(cart, V(-18.8, -2.2, 4.3), (1, 0, 0.06), (-0.06, 0, 1), (0.03, 0.03), (0, -1, 0))
            brand = g.mul(brand, g.ramp(g.noise(g.pos(160), 1.0, 4.0), 0.30, 0.52, 0.35, 1.0))
            dk = g.max(dk, g.max(g.max(g.mul(deepm, 0.80), g.mul(B, 0.85)), g.max(g.mul(brand, 0.80), g.mul(Q, 0.85))))
            ro = g.lerp(ro, 0.58, g.mul(A, 0.5))
            h = g.add(h, g.mul(g.mul(g.ramp(ck, 0.0, 0.92, smooth=False), A), 5.6))
            h = g.add(h, g.mul(g.mul(g.sub(1.0, A), g.inv(B)), 5.0))                  # 切り目は周囲より低い
            h = g.sub(h, g.add(g.mul(brand, 2.4), g.mul(Q, 3.2)))
        c = g.mix(c, (0.012, 0.0065, 0.004), dk)
        ro = g.lerp(ro, 0.62, g.max(dk, g.mul(pore, 0.4)))
        return dict(base=c, rough=ro, metal=0.0, normal=g.bump(h, 0.00005, 0.95, g.round_edges(0.0006)))
    return proc_mat("s12_" + name, build)


def materials():
    """材質表を手続き材質で埋める。色は 1 か所にまとめる"""
    PK = ((0.086, 0.090, 0.084), (0.126, 0.130, 0.121))
    BL = ((0.046, 0.048, 0.055), (0.066, 0.068, 0.076))
    ri, le = engrave_right(), engrave_left()

    def stamp_rect(g, img, r, side):
        c = V((r[0] + r[1]) / 2, side * HW, (r[2] + r[3]) / 2)
        return g.stamp(img, c, (-side, 0, 0), (0, 0, 1), ((r[1] - r[0]) * C, (r[3] - r[2]) * C), (0, side, 0))

    def rec_marks(g):
        out = g.ramp(K(g).abs(K(g).y), 1.70, 1.76)                 # 外側の面だけ。内壁には彫らない
        return g.mul(g.max(stamp_rect(g, ri, REC_R, -1), stamp_rect(g, le, REC_L, 1)), out)

    def carry(g, k):                                                                 # 片手で提げる所 = 機関部前端の下角と上の稜線
        lowc = g.mul(g.ramp(k.z, 6.9, 5.5), g.ramp(k.x, 11.0, 18.0, 0.25, 1.0))
        return g.max(lowc, g.mul(g.ramp(k.z, 10.9, 11.6), g.ramp(k.x, 8.0, 14.0, 0.2, 0.75)))

    def rib_top(g, k):                                                               # 上面の反射よけ縦溝
        m = g.mul(g.mul(k.band(k.abs(k.y), -1, 0.60, 0.03), k.band(k.x, 9.3, 20.4, 0.05)), g.ramp(k.nz, 0.80, 0.90))
        t = k.tri(g.add(k.y, 40.0), 0.12)
        return g.mul(g.mul(g.ramp(t, 0.12, 0.60), m), 3.2), g.mul(g.mul(g.ramp(t, 0.7, 1.0), m), 0.4), g.mul(g.mul(g.ramp(t, 0.0, 0.35, 1.0, 0.0), m), 0.75)

    M["park"] = metal("park", PK, (0.56, 0.68), wear=0.42, scr=0.30, grain=0.25, crystal=0.55, marks=rec_marks, rub=carry, relief=rib_top)

    def knurl(g, k):
        a = g.mul(g.math("ARCTAN2", k.y, g.sub(k.z, MAG)), 1.52)
        m = g.mul(k.band(k.x, 58.92, 59.92, 0.02), g.ramp(k.abs(k.nx), 0.3, 0.5, 1.0, 0.0))
        p = math.tau * 1.52 / 72
        t = g.min(k.tri(g.add(a, k.x), p), k.tri(g.sub(a, k.x), p))
        return g.mul(g.mul(g.ramp(t, 0.0, 0.85, smooth=False), m), 6.0), g.mul(g.ramp(t, 0.72, 0.96), m), g.mul(g.ramp(t, 0.0, 0.40, 1.0, 0.0), m)
    M["cap"] = metal("cap", PK, (0.56, 0.68), wear=0.43, grain=0.25, crystal=0.55, relief=knurl, seed=2.0)

    def heat(g, k, base, ro):
        n = g.noise(g.pos(60, (4, 0, 0)), 1.0, 4.0)
        f = g.mul(g.ramp(k.x, 30.0, 53.0), g.ramp(n, 0.30, 0.68))
        return g.mix(base, (0.105, 0.083, 0.068), g.mul(f, 0.45)), ro
    M["shield"] = metal("shield", ((0.080, 0.083, 0.080), (0.112, 0.115, 0.110)), (0.55, 0.67), wear=0.42, scr=0.42, grain=0.22, crystal=0.45, seed=4.0, tint=heat,
                        rub=lambda g, k: g.mul(g.ramp(k.z, 10.9, 11.5), 0.8))

    def muzzle(g, k, base, ro):                                                       # 筒内の磨き、銃口の煤と縁の地金
        r = k.hyp(k.y, g.sub(k.z, BORE))
        inn = g.mul(g.inv(g.ramp(r, 0.93, 0.955)), g.ramp(k.x, 24.0, 25.0))
        base, ro = g.mix(base, (0.34, 0.33, 0.32), g.mul(inn, 0.9)), g.lerp(ro, 0.24, inn)
        so = g.mul(g.mul(g.ramp(k.x, 61.5, 64.5), g.ramp(g.noise(g.pos((90, 300, 300)), 1.0, 5.0), 0.30, 0.66)), g.ramp(r, 1.3, 1.1))
        return g.mix(base, (0.022, 0.020, 0.018), g.mul(so, 0.8)), g.lerp(ro, 0.72, g.mul(so, 0.7))

    def tube_rub(g, k):                                                               # 先台が往復して擦れる弾倉管
        return g.mul(g.mul(k.band(k.x, 20.5, 45.5, 1.2), g.ramp(k.hyp(k.y, g.sub(k.z, MAG)), 1.29, 1.27, 1.0, 1.0)), g.ramp(k.z, 8.2, 8.0))

    def barrel_marks(g):
        sh = Sheet(-1.0, 1.0, -0.4, 0.4, 240)
        sh.text("12/70  CYL", (0, 0.14), 0.19, tw.mats.FONT_COND, 0.02)
        sh.text("H.A. 648", (0, -0.17), 0.15, tw.mats.FONT_COND, 0.02)
        im = sh.save("barrel")
        return g.stamp(im, V(58.42, -1.07, 9.86), (1, 0, 0), (0, 0, 1), (0.02, 0.008), (0, -1, 0))
    M["blue"] = metal("blue", BL, (0.36, 0.46), wear=0.40, scr=0.34, grain=0.06, cross=0.07, seed=6.0, rub=tube_rub, tint=muzzle, marks=barrel_marks)
    M["screw"] = metal("screw", ((0.046, 0.050, 0.066), (0.076, 0.074, 0.082)), (0.32, 0.44), wear=0.46, scr=0.3, rad=0.00035, seed=8.0)
    M["steel"] = metal("steel", ((0.47, 0.46, 0.44), (0.58, 0.57, 0.55)), (0.26, 0.38), bare=(0.66, 0.65, 0.63), wear=0.36, scr=0.4, lines=0.30, seed=10.0, dirt=0.8)
    M["bars"] = metal("bars", ((0.27, 0.27, 0.265), (0.37, 0.365, 0.355)), (0.34, 0.46), bare=(0.60, 0.59, 0.57), wear=0.40, scr=0.55, lines=0.25, seed=12.0, dirt=0.75)

    def red_band(g, k, base, ro):
        b = g.mul(k.band(k.y, 0.915, 1.175, 0.008), g.ramp(k.hyp(g.sub(k.x, SAFETY_POS[0]), g.sub(k.z, SAFETY_POS[2])), 0.30, 0.32))
        b = g.mul(b, g.ramp(g.noise(g.pos(520), 1.0, 5.0), 0.26, 0.34))
        return g.mix(base, (0.46, 0.020, 0.012), b), g.lerp(ro, 0.42, b)
    M["safety"] = metal("safety", ((0.046, 0.050, 0.066), (0.076, 0.074, 0.082)), (0.32, 0.44), wear=0.42, rad=0.00035, seed=9.0, tint=red_band)
    M["poly"] = plastic("poly", ((0.018, 0.019, 0.021), (0.031, 0.032, 0.034)), (0.50, 0.62), 0.5)

    def pad_rib(g, k):                                                                # 床尾面の波形すべり止め
        m = g.mul(g.ramp(g.mul(k.nx, -1.0), 0.86, 0.95), g.ramp(k.abs(k.y), 1.50, 1.42, 0.0, 1.0))
        m = g.mul(m, g.mul(g.ramp(k.z, -2.6, -2.4), g.ramp(k.z, 7.3, 7.5, 1.0, 0.0)))
        t = k.tri(g.add(g.add(k.z, 50.0), g.mul(g.math("SINE", g.mul(k.y, math.tau / 1.15)), 0.14)), 0.46)
        return g.mul(g.mul(g.ramp(t, 0.20, 0.55), m), 9.0), g.mul(g.mul(g.ramp(t, 0.6, 0.8), m), 0.6), g.mul(g.mul(g.ramp(t, 0.0, 0.35, 1.0, 0.0), m), 0.8)
    M["rubber"] = plastic("rubber", ((0.015, 0.0148, 0.0145), (0.024, 0.0235, 0.023)), (0.74, 0.86), 0.8, relief=pad_rib, dust=0.5, seed=3.0)
    M["follower"] = plastic("follower", ((0.035, 0.135, 0.145), (0.052, 0.180, 0.190)), (0.42, 0.55), 0.3, seed=5.0)
    M["walnut"] = walnut("walnut", 0.10, True)
    M["forend"] = walnut("forend", 0.0, False, 1.7, 1.08)
    M["bead"] = proc_mat("s12_bead", lambda g: dict(base=g.mix((0.74, 0.53, 0.25), (0.82, 0.62, 0.32), g.noise(g.pos(300), 1.0, 4.0)), rough=0.24, metal=1.0))


def shell_materials():
    pr, hs = shell_print(), shell_head()

    def hull(spent):
        def build(g):
            k = K(g)
            r = k.hyp(k.y, k.z)
            a = g.math("ARCTAN2", k.y, k.z)
            n1, n2 = g.noise(g.pos(120), 1.0, 5.0, 0.6), g.noise(g.pos(2400), 1.0, 2.0)
            end = 2.30
            zone = g.mul(k.band(k.x, -1.18, end, 0.05), g.ramp(r, 0.985, 0.998))
            rib = k.tri(g.mul(a, 1.015), math.tau * 1.015 / 64)                        # 筒の縦筋 64 本
            st = None
            for sg in (1, -1):
                q = g.stamp(pr, V(0.62, sg * 1.0, 0), (-sg, 0, 0), (0, 0, 1), (0.035, 0.014), (0, sg, 0))
                st = q if st is None else g.max(st, q)
            ink = g.mul(st, g.ramp(g.noise(g.pos(380, (2, 0, 0)), 1.0, 5.0, 0.65), 0.33, 0.44))
            s = g.scratches(120, (1, 0, 0), 0.03, 3.0)
            s2 = g.scratches(150, (0, 1, 1), 0.02, 6.0)
            gr = cavity(g, 0.0014, 0.32, 0.88)
            base = g.mix((0.245, 0.026, 0.017), (0.330, 0.040, 0.025), n1)
            base = g.mix(base, (0.43, 0.085, 0.055), g.mul(g.max(g.mul(g.ramp(rib, 0.72, 1.0), zone), g.mul(g.max(s, s2), 0.8)), 0.38))
            base = g.mix(base, (0.090, 0.010, 0.008), g.mul(g.max(gr, g.mul(g.mul(g.ramp(rib, 0.0, 0.35, 1.0, 0.0), zone), 0.75)), 0.65))
            ro = g.add(g.lerp(0.34, 0.46, n1), g.mul(g.sub(n2, 0.5), 0.10))
            h = g.sub(g.add(g.mul(n2, 0.10), g.mul(g.mul(g.ramp(rib, 0.0, 0.75), zone), 2.6)), g.mul(g.max(s, s2), 0.4))
            crease = g.mul(g.ramp(k.tri(g.add(a, math.pi / 3 + 20 * math.pi), math.pi / 3), 0.0, 0.16, 1.0, 0.0), g.mul(g.ramp(k.x, 2.45, 2.62), g.ramp(r, 0.90, 0.78)))
            if not spent:                                                             # 折り込んだ星形の筋
                base = g.mix(base, (0.050, 0.007, 0.006), g.mul(crease, 0.8))
                h = g.sub(h, g.mul(crease, 5.0))
            base = g.mix(base, (0.68, 0.62, 0.50), g.mul(ink, 0.92))
            ro = g.lerp(ro, 0.52, ink)
            if spent:                                                                 # 内側と口元の煤、熱で縮れた縁
                inn = g.mul(g.inv(g.ramp(r, 0.955, 0.985)), g.ramp(k.x, -1.0, -0.9))
                mouth = g.mul(g.ramp(k.x, 2.9, 4.0), g.ramp(g.noise(g.pos((140, 420, 420)), 1.0, 5.0), 0.28, 0.62))
                so = g.max(g.mul(inn, 0.9), g.mul(mouth, 0.72))
                base = g.mix(base, (0.018, 0.013, 0.011), so)
                ro = g.lerp(ro, 0.78, so)
            return dict(base=base, rough=ro, metal=0.0, normal=g.bump(h, 0.00005, 0.9, g.round_edges(0.0002)))
        return build

    def brass(tarn, stamp=None, col=(0.78, 0.57, 0.28), seed=0.0):
        def build(g):
            n1 = g.noise(g.pos(220, (seed, 0, 0)), 1.0, 5.0)
            ln = g.noise(g.pos((3400, 180, 180)), 1.0, 2.0)
            s = g.scratches(200, (1, 0, 0), 0.03, seed + 1)
            gr = cavity(g, 0.0010, 0.30, 0.90)
            c = g.mix(tuple(q * 0.88 for q in col), tuple(min(1, q * 1.05) for q in col), n1)
            c = g.mix(c, tarn, g.mul(g.ramp(g.noise(g.pos(330, (seed + 2, 5, 0)), 1.0, 6.0, 0.65), 0.50, 0.74), 0.40))
            c = g.mix(c, tuple(q * 0.2 for q in tarn), g.mul(gr, 0.75))
            ro = g.lerp(g.add(g.lerp(0.22, 0.34, n1), g.mul(g.sub(ln, 0.5), 0.10)), 0.60, g.mul(gr, 0.6))
            h = g.sub(g.mul(ln, 0.08), g.mul(s, 0.35))
            if stamp is not None:
                st = g.stamp(stamp, V(SHELL_X0, 0, 0), (0, -1, 0), (0, 0, 1), (0.0225, 0.0225), (-1, 0, 0))
                c, h = g.mix(c, tuple(q * 0.3 for q in tarn), g.mul(st, 0.8)), g.sub(h, g.mul(st, 3.0))
            return dict(base=c, rough=ro, metal=1.0, normal=g.bump(h, 0.00005, 0.9, g.round_edges(0.00018)))
        return build
    M["hull"] = proc_mat("a12_hull", hull(False))
    M["hull_s"] = proc_mat("a12_hull_s", hull(True))
    M["shead"] = proc_mat("a12_brass", brass((0.50, 0.31, 0.13), hs))
    M["primer"] = proc_mat("a12_primer", brass((0.42, 0.38, 0.30), None, (0.66, 0.63, 0.57), 5.0))
    M["wad"] = proc_mat("a12_wad", lambda g: dict(base=(0.05, 0.045, 0.038), rough=0.85, metal=0.0))


# ================================================================ アトラスとベイク
def finalize(obs, name):
    """部品をまとめ、解像度倍率を面属性に残し、ベイクと FBX が同じ三角形割りになるよう先に割る"""
    for o in obs:
        if o.modifiers:
            tw.geo.apply_all(o)
        me = o.data
        main_mat = next(m for m in me.materials if m)
        for i, m in enumerate(me.materials):                                          # 抜き型の側面は材質なしで残るので埋める (空だと焼かれない)
            if m is None:
                me.materials[i] = main_mat
        while me.uv_layers:
            me.uv_layers.remove(me.uv_layers[0])
        a = me.attributes.new("tw_w", "FLOAT", "FACE")
        a.data.foreach_set("value", [float(o.get("w", 1.0))] * len(me.polygons))
    ob = join(obs, name)
    m = ob.modifiers.new("tri", "TRIANGULATE")
    m.keep_custom_normals = True
    m.quad_method = "BEAUTY"
    tw.geo.apply_all(ob)
    return fix_normals(ob)


def fix_normals(ob, lim=0.68):
    """抜き型の細長い面で加重法線が暴れた所を、面の法線へ戻す"""
    me = ob.data
    nr = np.empty(len(me.loops) * 3)
    me.corner_normals.foreach_get("vector", nr)
    nr = nr.reshape(-1, 3)
    n = 0
    for p in me.polygons:
        li, f = list(p.loop_indices), np.array(p.normal)
        if (nr[li] @ f).min() < lim:
            nr[li] = f
            n += 1
    if n:
        me.normals_split_custom_set([tuple(v) for v in nr])
        me.update()
    return ob


def seen_fraction(objs, rays=20):
    """組み上げた状態で各面から外へ抜ける光線の割合"""
    vs, fs = [], []
    for o in objs:
        b = len(vs)
        vs += [o.matrix_world @ v.co for v in o.data.vertices]
        fs += [[b + i for i in p.vertices] for p in o.data.polygons]
    tree = BVHTree.FromPolygons(vs, fs)
    d = np.random.default_rng(3).normal(size=(rays, 3))
    d = [Vector(v).normalized() for v in d]
    out = {}
    for o in objs:
        r = np.zeros(len(o.data.polygons))
        for p in o.data.polygons:
            c = p.center + p.normal * 2e-5
            r[p.index] = sum(tree.ray_cast(c, v if v.dot(p.normal) > 0 else -v)[0] is None for v in d) / rays
        out[o.name] = r
    return out


def atlas(objs, seen, low=0.42, floor=None, margin=0.0016):
    """見える面ほど広く取るアトラス。展開中だけ無地の材質にする (刻印画像の縦横比で UV が歪むのを防ぐ)"""
    keep = [list(o.data.materials) for o in objs]
    dm = flat_mat("TW_UV_DUMMY", (0.5, 0.5, 0.5))
    for o in objs:
        for i in range(len(o.data.materials)):
            o.data.materials[i] = dm
        o.data.uv_layers.active = o.data.uv_layers.new(name="UVMap")

    def edit(f):
        select_only(objs)
        bpy.ops.object.mode_set(mode="EDIT")
        bpy.ops.mesh.select_all(action="SELECT")
        f()
        bpy.ops.object.mode_set(mode="OBJECT")

    def unwrap():
        bpy.ops.uv.smart_project(angle_limit=math.radians(60), island_margin=0.0, area_weight=0.0, correct_aspect=False, scale_to_bounds=False)
    edit(unwrap)
    for o in objs:
        if o.name == "Pump":
            lay = o.data.uv_layers.active
            uv = np.empty(len(o.data.loops) * 2)
            lay.uv.foreach_get("vector", uv)
            uv = uv.reshape(-1, 2)
            forend_uv(o.data, uv, [i for i, m in enumerate(keep[objs.index(o)]) if m.name.endswith("forend")])
            lay.uv.foreach_set("vector", uv.ravel())

    def even():
        bpy.ops.uv.select_all(action="SELECT")
        bpy.ops.uv.average_islands_scale()
    edit(even)
    for o in objs:
        me = o.data
        lay = me.uv_layers.active
        uv = np.empty(len(me.loops) * 2)
        lay.uv.foreach_get("vector", uv)
        uv = uv.reshape(-1, 2)
        ww = np.empty(len(me.polygons))
        me.attributes["tw_w"].data.foreach_get("value", ww)
        par = list(range(len(me.polygons)))

        def find(i):
            while par[i] != i:
                par[i] = par[par[i]]
                i = par[i]
            return i
        edge = {}
        for p in me.polygons:
            li = list(p.loop_indices)
            for a, b in zip(li, li[1:] + li[:1]):
                ka = (me.loops[a].vertex_index, *np.round(uv[a], 6))
                kb = (me.loops[b].vertex_index, *np.round(uv[b], 6))
                q = (ka, kb) if ka < kb else (kb, ka)
                if q in edge:
                    par[find(p.index)] = find(edge[q])
                else:
                    edge[q] = p.index
        w, ar = {}, {}
        for p in me.polygons:
            i = find(p.index)
            w[i] = w.get(i, 0) + p.area * float(smoothstep(seen[o.name][p.index], 0.02, 0.22))
            ar[i] = ar.get(i, 0) + p.area
        lo = (floor or {}).get(o.name, low)
        bore = o.name == "Receiver"
        for p in me.polygons:
            i = find(p.index)
            q = (lo + (1 - lo) * w[i] / max(ar[i], 1e-12)) * ww[p.index]
            if bore and 0.262 < p.center.x < 0.64 and math.hypot(p.center.y, p.center.z - BORE * C) < 0.0096:
                q = 0.22                                                              # 筒の中
            uv[list(p.loop_indices)] *= q
        lay.uv.foreach_set("vector", uv.ravel())

    def pack():
        bpy.ops.uv.select_all(action="SELECT")
        bpy.ops.uv.pack_islands(rotate=True, margin=margin, shape_method="CONCAVE")
    edit(pack)
    for o, ms in zip(objs, keep):
        for i, m in enumerate(ms):
            o.data.materials[i] = m
        o.data.attributes.remove(o.data.attributes["tw_w"])
    return objs


@contextlib.contextmanager
def batch(label):
    """短い撮影やベイクの連続を 1 回の順番待ちでまとめて済ませる (枠は 1 つしか使わない)"""
    import twlib.bake as tb
    import twlib.shot as ts
    keep = tb.heavy, ts.heavy
    with tw.paths.heavy(label):
        tb.heavy = ts.heavy = lambda *_: contextlib.nullcontext()
        try:
            yield
        finally:
            tb.heavy, ts.heavy = keep


def bake_set(objs, tex, size, samples, out_dir):
    """可動部どうしの影が焼き付かないよう離して並べて焼き、JPEG 4:4:4 にする"""
    from PIL import Image
    for i, o in enumerate(objs):
        o.location = (0, i * 1.0, 0)
    bpy.context.view_layer.update()
    fs = bake_atlas(objs, tex, size, samples, ao_dist=0.014, out_dir=out_dir)
    for o in objs:
        o.location = (0, 0, 0)
    bpy.context.view_layer.update()
    for f in fs.values():
        Image.open(f).convert("RGB").save(f.with_suffix(".jpg"), quality=95, subsampling=0)
        f.unlink()


# ================================================================ 部品表・JSON
GRIP_C = ((FORE[0] + FORE[1]) / 2, 0.0, 6.5)                                          # 先台の中心
#  名前: (原点, 種類, Blender 空間の軸, 最大, 補足)
MOVES = {
    "Receiver": ((0, 0, 0), None, None, 0, {}),
    "Pump": (GRIP_C, "translate", (-1, 0, 0), TRAVEL, {}),
    "Bolt": ((BREECH, 0, BORE), "translate", (-1, 0, 0), TRAVEL, {"driver": "Pump"}),
    "Lifter": (LIFT_PIVOT, "rotate", (0, -1, 0), 18.0, {"driver": "Pump", "driver_range": [0.6, 0.95]}),
    "Trigger": (TRIG_PIVOT, "rotate", (0, 1, 0), 12.0, {"break_at": 0.75}),
    "Safety": (SAFETY_POS, "translate", (0, -1, 0), 0.45, {"rest": "fire"}),
}
SADDLE = [(x, RACK_Y, z) for z in RACK_Z for x in reversed(RACK_X)]                   # 1 = 前上, 2 = 後上, 3 = 前下, 4 = 後下


def cm(p):
    return [c + 0.0 for c in ue_loc([v * C for v in p])]


def ue_dir(v):
    v = Vector(v).normalized()
    return [round(v.x, 5) + 0.0, round(-v.y, 5) + 0.0, round(v.z, 5) + 0.0]


def ue_axis(kind, v):
    v = Vector(v).normalized()
    q = (v.x, -v.y, v.z) if kind == "translate" else (-v.x, v.y, -v.z)
    return [round(c, 5) + 0.0 for c in q]


def weapon_json():
    parts = []
    for k, (o, kind, ax, mx, ex) in MOVES.items():
        mo = {"type": kind, "axis": ue_axis(kind, ax), "min": 0, "max": mx, **ex} if kind else None
        parts.append({"name": k, "mesh": f"SM_S12_{k}", "parent": None, "attach": cm(o), "motion": mo})
    for i, p in enumerate(SADDLE):
        parts.append({"name": f"Saddle{i + 1}", "mesh": "SM_Shell_12g", "parent": None, "attach": cm(p), "motion": None})
    load, ldir = cm((16.6, 0, 5.6)), ue_dir((0.42, 0, 0.91))
    return {
        "id": "S12", "display_ja": "S12 ストームゲート", "display_en": "S12 STORMGATE", "action": "pump", "caliber": "12/70", "parts": parts,
        "points": {
            "muzzle": cm((MUZZLE, 0, BORE)), "muzzle_dir": [1.0, 0.0, 0.0], "eject": cm((15.0, -1.75, 9.95)), "eject_dir": ue_dir((-0.16, -0.86, 0.48)),
            "sight_rear": cm((4.65, 0, SIGHT)), "sight_front": cm((62.62, 0, SIGHT)), "support": cm(GRIP_C), "rack": cm(GRIP_C),
            "magwell": load, "magwell_dir": ldir, "loadport": load, "loadport_dir": ldir,
            "chamber": cm((BREECH + SHELL_L / 2, 0, BORE)), "trigger": cm((5.6, 0, 3.6)), "grip": [0.0, 0.0, 0.0], "butt": cm((BUTT, 0, 3.0)),
            "sling_front": cm((56.3, 2.2, 4.8)), "sling_rear": cm((-19.05, 0, -3.0))},
        "mag": {"mesh": None, "capacity": 6, "seat": load, "round_mesh": "SM_Shell_12g", "case_mesh": "SM_Shell_12g_Spent"},
        "round": {"mesh": "SM_Shell_12g", "case_mesh": "SM_Shell_12g_Spent", "length": SHELL_L, "length_spent": SHELL_SPENT},
        "materials": {"MI_S12": "T_S12", "MI_Ammo12": "T_Ammo12"},
    }


def hulls(name):
    """落とす・掴む物だけに簡単な衝突形状を付ける (部品の原点基準)"""
    o = MOVES[name][0] if name in MOVES else (0, 0, 0)
    q = lambda ps: [V(*(a - b for a, b in zip(p, o))) for p in ps]
    pair = lambda x0, x1, y, z0, z1: [(x, s * y, z) for x in (x0, x1) for s in (1, -1) for z in (z0, z1)]
    if name == "Receiver":
        gr = [(*gp(a, b)[:1], s * 1.4, gp(a, b)[1]) for a in (-6.7, 4.5) for b in (-2.4, 2.4) for s in (1, -1)]
        st = [(BUTT + 0.1, s * 1.9, z) for z in (-4.2, 8.4) for s in (1, -1)] + [(0.8, s * 1.6, z) for z in (5.4, 10.2) for s in (1, -1)]
        body = pair(0.8, 21.0, 1.9, 5.3, 11.6) + [(x, 4.2, z) for x in (8.4, 20.6) for z in (5.9, 10.3)]
        return [ucx_hull("a", q(gr)), ucx_hull("b", q(st), 1), ucx_hull("c", q(body), 2), ucx_hull("d", q(pair(20.8, MUZZLE, 1.4, 5.6, 11.3)), 3),
                ucx_hull("e", q(pair(3.4, 11.4, 0.6, 1.8, 5.4)), 4)]
    if name == "Pump":
        return [ucx_hull("a", q(pair(FORE[0], FORE[1], 2.3, 4.4, 8.5)))]
    if name.startswith("Shell"):
        x1 = SHELL_X0 + (SHELL_SPENT if name.endswith("Spent") else SHELL_L)
        return [ucx_hull("a", [V(x, *p) for x in (SHELL_X0, x1) for p in circle(1.06, 8)])]
    return []


def export_all(sets):
    rep = []
    for o in [q for s in sets.values() for q in s]:
        k = o.name
        set_pivot(o, V(*(MOVES[k][0] if k in MOVES else (0, 0, 0))))
        n = {"Shell": "SM_Shell_12g", "Shell_Spent": "SM_Shell_12g_Spent"}.get(k, f"SM_S12_{k}")
        col = hulls(k)
        i = export_fbx(o, n, collisions=col)
        for c_ in col:
            bpy.data.objects.remove(c_)
        chk = [r for r in reimport_check(n) if not r["name"].startswith("UCX")][0]
        rep.append(f"{n:20s} tris {i['tris']:5d} nonmanifold/degenerate {check_solid(o)} size {i['size_cm']} reimport {[round(v * 100, 2) for v in chk['size_m']]} "
                   f"uv {chk['uv']} slots {chk['slots']}")
    write_json("weapons/S12.json", weapon_json())
    print("\n".join(rep), flush=True)


# ================================================================ 確認シート
VW = {  # 注視点 cm, 方向, 半幅 cm, レンズ
    "side": ((18.6, 0, 3.6), (0, -1, 0.05), 48, 85), "side2": ((18.6, 0, 3.6), (0, 1, 0.05), 48, 85),
    "hero": ((23, 0, 4.0), (0.75, -1, 0.38), 41, 70), "hero2": ((13, 0, 3.5), (-0.75, 1, 0.42), 43, 70),
    "recR": ((10.6, -1.8, 8.2), (0.10, -1, 0.10), 11.2, 70), "recL": ((9.5, 1.8, 8.2), (-0.12, 1, 0.15), 12.5, 70),
    "port": ((14.2, -1.8, 9.9), (-0.35, -1, 0.45), 5.5, 70), "load": ((14.5, 0, 5.3), (-0.45, -0.35, -1), 7.5, 60),
    "grip": ((0.0, 0, 0.3), (-0.25, -1, 0.1), 10.5, 70), "guard": ((7.5, 0, 3.8), (0.35, 1, -0.1), 6.0, 70),
    "ghost": ((5.6, 0, 12.3), (-0.8, -0.75, 0.5), 4.4, 70), "muzzle": ((61, 0, 9.0), (1.0, -0.75, 0.25), 7.0, 70),
    "rack": ((14.6, 3.2, 8.1), (-0.30, 1, 0.30), 8.0, 70), "fore": ((37.0, 0, 8), (-0.2, -1, 0.35), 11, 70), "back": ((28.0, 0, 7.5), (-0.25, -1, 0.25), 13, 70),
    "butt": ((-24, 0, 2.2), (-1, -0.8, 0.2), 9.5, 70), "stockR": ((-13, 0, 3.5), (0.05, -1, 0.15), 16, 70),
    "top": ((12, 0, 11.7), (-0.35, -0.25, 1), 12, 70), "aim": ((62, 0, SIGHT), (-1, 0, 0), None, 60),
    "eye": ((12, 0, 8.0), (-1, 0.42, 0.62), 21, 45), "shells": ((0.2, 0.6, 0.6), (-0.60, 1, 0.50), 5.4, 70), "shells2": ((0.6, 0.6, 0.2), (0.9, 0.8, 0.45), 5.4, 70),
}


def light(objs):
    """studio() と同じ照明。下からの弱い照り返しだけ足す"""
    import twlib.shot as sh
    lo, hi = bounds(objs)
    c, r = (lo + hi) / 2, max((hi - lo).length / 2, 1e-4)
    sh.world_color((0.42, 0.45, 0.50), (0.10, 0.10, 0.11), 0.55)
    k, sb = r * r, sh.softbox
    for n, d, s, p, col in (("K", (1.8, -2.6, 2.6), (2.6, 1.3), 150, (1, 0.95, 0.88)), ("F", (-3, -1.8, 0.8), (1.8, 2.8), 60, (0.8, 0.89, 1)),
                            ("C", (0.3, -6, 1.6), (7, 4.5), 150, (0.95, 0.97, 1)), ("C2", (-0.3, 6, 1.6), (7, 4.5), 110, (0.95, 0.97, 1)),
                            ("R", (-0.6, 2.8, 1.8), (3.4, 0.6), 120, (0.9, 0.95, 1)), ("T", (0.2, 0.1, 3.2), (3, 0.6), 80, (1, 1, 1)),
                            ("U", (0, -1.2, -2.8), (4, 1.2), 30, (1, 1, 1))):
        sb(n, c + Vector(d) * r, c, (s[0] * r, s[1] * r), p * k, col).visible_camera = False


def snap(objs, name, v, res=(900, 560), samples=24):
    import twlib.shot as sh
    for o in bpy.data.objects:
        if o.type == "MESH":
            o.hide_render = o not in objs
    t, d, half, lens = VW[v]
    t, d = Vector(V(*t)), Vector(d).normalized()
    if half is None:                                                                  # 照準: 目は環の後ろ 28 cm
        eye = Vector(V(4.65 - 28, 0, SIGHT))
        sh.camera(eye, eye + Vector((1, 0, 0)), 100, clip=(0.02, 10))
    else:
        dist = half * C / (18.0 / lens)
        sh.camera(t + d * dist, t, lens, clip=(dist * 0.02, dist * 60))
    return sh.render(PREVIEW / f"{name}_{v}.png", samples, res)


def from_json(pose=None, skip=()):
    """JSON だけを頼りに組み立てる (エンジン側と同じ手順)。pose = {部品名: 0..1}"""
    J = json.loads((DATA / "weapons" / "S12.json").read_text(encoding="utf-8"))
    for o in [o for o in bpy.data.objects if o.name.startswith("view_")]:
        bpy.data.objects.remove(o)
    bl = lambda p: Vector((p[0], -p[1], p[2])) * C
    out = []
    for p in J["parts"]:
        if p["name"] in skip:
            continue
        m = Matrix.Translation(bl(p["attach"]))
        mo, v = p["motion"], (pose or {}).get(p["name"], 0.0)
        if mo and v:
            a = mo["axis"]
            if mo["type"] == "translate":
                m = Matrix.Translation(bl(a) * v * mo["max"]) @ m
            else:
                m = m @ Matrix.Rotation(math.radians(v * mo["max"]), 4, Vector((-a[0], a[1], -a[2])))
        src = {"SM_Shell_12g": "Shell"}.get(p["mesh"], p["mesh"].replace("SM_S12_", ""))
        o = link(bpy.data.objects.new("view_" + p["name"], bpy.data.objects[src].data))
        o.matrix_world = m
        out.append(o)
    bpy.context.view_layer.update()
    return out


def add_view(src, loc, rot=(0, 0, 0)):
    from mathutils import Euler
    o = link(bpy.data.objects.new("view_x", bpy.data.objects[src].data))
    o.matrix_world = Matrix.Translation(Vector(V(*loc))) @ Euler([math.radians(a) for a in rot]).to_matrix().to_4x4()
    bpy.context.view_layer.update()
    return o


def sheets(which="ABCD", samples=24):
    out = []
    if "A" in which:
        g = from_json()
        light(g)
        r = [snap(g, "A", v, (1400, 520), samples) for v in ("side", "side2")]
        r += [snap(g, "A", v, (1400, 700), samples) for v in ("hero", "hero2")]
        out.append(contact(r, "sheet_A_overall.png", cols=1, width=1200))
    if "B" in which:
        g = from_json()
        light(g)
        out.append(contact([snap(g, "B", v, samples=samples) for v in ("recR", "recL", "grip", "port", "ghost", "muzzle", "fore", "butt")], "sheet_B_close.png"))
    if "C" in which:
        g = from_json({"Pump": 1.0, "Bolt": 1.0, "Lifter": 1.0, "Trigger": 1.0, "Safety": 1.0}, skip=("Saddle2",))
        light(g)
        r = [snap(g, "C1", v, samples=samples) for v in ("recR", "load", "back", "guard")]
        g = from_json()
        light(g)
        r += [snap(g, "C2", v, samples=samples) for v in ("load", "guard", "aim", "eye")]
        out.append(contact(r, "sheet_C_poses.png"))
    if "D" in which:
        from_json()
        s = [add_view("Shell", (0, 0, 0), (0, 0, 12)), add_view("Shell_Spent", (0.3, 2.9, 0), (0, 0, -8)), add_view("Shell", (0.2, -2.8, 0), (0, 0, 185))]
        light(s)
        out.append(contact([snap(s, "D", v, samples=samples) for v in ("shells", "shells2")], "sheet_D_shells.png"))
    return out


# ================================================================ 本体
CFG = {"gun": ("S12", "MI_S12", 4096), "shell": ("Ammo12", "MI_Ammo12", 1024)}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--block", action="store_true")
    ap.add_argument("--no-bake", action="store_true")
    ap.add_argument("--no-shots", action="store_true")
    ap.add_argument("--only", default="", choices=["", *CFG])
    ap.add_argument("--sheets", default="ABCD")
    ap.add_argument("--samples", type=int, default=8)
    a = ap.parse_args()
    reset(12)
    if a.block:
        flat_mats()
        for k in ("hull", "shead", "primer", "wad"):
            M[k] = M["red" if k == "hull" else "brass"]
    else:
        materials()
        shell_materials()
    for f in BUILD:
        f()
    sets = {"gun": [finalize(PARTS[k], k) for k in MOVES], "shell": [finalize([build_shell("Shell")], "Shell")]}
    if not a.block:
        M["hull"] = M["hull_s"]
    sets["shell"].append(finalize([build_shell("Shell_Spent", True)], "Shell_Spent"))
    for k, v in sets.items():
        log(k, sum(tris(o) for o in v), {o.name: (tris(o), check_solid(o)) for o in v})
    if a.block:
        lo, hi = bounds(sets["gun"])
        log("bounds", [round(v * 100, 2) for v in lo], [round(v * 100, 2) for v in hi])
        light(sets["gun"])
        contact([snap(sets["gun"], "block", v, (1000, 420), 12) for v in ("side", "hero2")], "block_sheet.png", cols=1)
        return
    out = TEX
    if a.preview:
        import twlib.mats as tm
        out = tm.TEX = PREVIEW / "tex"
        out.mkdir(parents=True, exist_ok=True)
    sad = [dup(sets["shell"][0], "occ") for _ in SADDLE]                                # 弾架の実包は隠れ具合の判定にだけ置く
    for o, p in zip(sad, SADDLE):
        o.location = V(*p)
    bpy.context.view_layer.update()
    seen = seen_fraction(sets["gun"] + sad)
    for o in sad:
        bpy.data.objects.remove(o)
    seen.update({o.name: np.ones(len(o.data.polygons)) for o in sets["shell"]})
    pend = {}
    for k, objs in sets.items():
        tex, slot, size = CFG[k]
        size = size // 2 if a.preview else size
        atlas(objs, seen, floor={"Pump": 0.6, "Bolt": 0.6, "Lifter": 0.6, "Trigger": 0.6, "Safety": 0.6})
        log(f"{tex}: {texel_density(objs, size):.1f} px/cm (平均)")
        h = hashlib.md5()                                                             # 焼いた時と UV が同じかを覚えておく (--no-bake の取り違え防止)
        for o in objs:
            u = np.empty(len(o.data.loops) * 2)
            o.data.uv_layers.active.uv.foreach_get("vector", u)
            h.update(np.round(u, 5).tobytes())
        f = PREVIEW / f"uv_{tex}{'_pv' if a.preview else ''}.txt"
        if a.no_bake or a.only not in ("", k):
            if f.exists() and f.read_text() != h.hexdigest():
                raise SystemExit(f"{tex}: 焼いた時と UV が違う。--no-bake を外して焼き直すこと")
        else:
            f.unlink(missing_ok=True)
            pend[k] = (f, h.hexdigest())
    for k, objs in sets.items():
        tex, slot, size = CFG[k]
        size = size // 2 if a.preview else size
        if not a.no_bake and a.only in ("", k):
            with batch(tex) if size <= 1024 else contextlib.nullcontext():
                bake_set(objs, tex, size, 3 if a.preview else a.samples, out)
            pend[k][0].write_text(pend[k][1])
            log(f"{tex}: ベイク完了 {size}")
        use_baked(objs, tex, slot)
    if a.preview:
        for o in [q for s in sets.values() for q in s]:
            set_pivot(o, V(*(MOVES[o.name][0] if o.name in MOVES else (0, 0, 0))))
        write_json("weapons/S12.json", weapon_json())
    else:
        export_all(sets)
        log("FBX / JSON")
    if not a.no_shots:
        for w in a.sheets:
            with batch("sheet " + w):
                log(str(sheets(w, 14 if a.preview else 28)[0]))


if __name__ == "__main__":
    main()
