#!/usr/bin/env python
"""LOCKMASTER 水門番: 高さ 28 m の四脚歩行起重機 (ボス)

  python gen_boss.py                     全部品を書き出し、JSON を更新
  python gen_boss.py --only Hull,Jib     メッシュ名の一部で絞る (JSON は書かない)
  python gen_boss.py --preview --views hero,deck   書き出さずに撮影
  python gen_boss.py --check             書き出した FBX を読み直す

船体の原点 = 股関節の高さの中心 (地面から 16 m)。脚は静止姿勢で -Z へ伸び、上 11 m / 下 12 m。
脚の膝の軸は「膝を突き出す向き (pole) に直角」。四隅の脚は対角へ膝を出すので、脚メッシュは隅ごとに向きが違う。
部材を積む道具 (Part) は gen_enemies.py と共用する。
"""
import argparse
import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from twlib import *  # noqa: F401,F403,E402
from twlib.export import write_json  # noqa: E402
import gen_enemies as E  # noqa: E402
import bpy  # noqa: E402
import bmesh  # noqa: E402
import numpy as np  # noqa: E402
from gen_enemies import BRASS, CORE, EYE, GRAPH, IRON, OCHRE, OXIDE, TEAL, V3, X, Y, Z, Part, circ, frame, rect, ue_axis, unit  # noqa: E402
from mathutils import Matrix, Vector  # noqa: E402

IVORY, LIT, LAMP = "MI_WoodPaint_Ivory", "MI_GlassLit", "MI_Lantern"
E.TILE.update(WoodPaint=1.5, GlassLit=1.0)

HZ, D = 16.0, 1.5                              # 股関節の高さ, 甲板 (船体座標)
UP, LO, SOLE = 11.0, 12.0, 1.4
HIP = V3(5.5, 3.1, 0)
FOOT = V3(5.5 + 4.55, 3.1 + 4.55, 0)
CORNER = {"FL": (1, 1), "FR": (1, -1), "RL": (-1, 1), "RR": (-1, -1)}
SLEW = V3(1.6, 0, D)                           # 旋回軸
BOOM = V3(0.6, 0, 2.2)                         # 腕木の軸 (砲塔座標)
CAN = V3(0.35, 1.78, 3.25)
VZ, VY = -0.60, 3.74                           # 側面の弁
TU, TN = V3(0.766, 0, 0.643), V3(-0.643, 0, 0.766)   # 船尾の弁: 斜面の上向き, 法線
TC = V3(-4.90, 0, 2.95)
GF = -2.15                                     # 側廊の床
STACK = V3(-3.15, 0, 0)
NEST = 7.6                                     # 見張り台


def octa(hx, hy, c):
    return np.array([(hx, -hy + c), (hx, hy - c), (hx - c, hy), (-hx + c, hy), (-hx, hy - c), (-hx, -hy + c), (-hx + c, -hy), (hx - c, -hy)], float)


def clip(P, Q):
    """凸多角形 P を凸多角形 Q (反時計回り) で切り取る"""
    P = [np.asarray(p, float) for p in P]
    for i in range(len(Q)):
        a, b = Q[i], Q[(i + 1) % len(Q)]
        n = np.array([-(b - a)[1], (b - a)[0]])
        o = []
        for j in range(len(P)):
            p, q = P[j - 1], P[j]
            dp, dq = (p - a) @ n, (q - a) @ n
            if (dp >= 0) != (dq >= 0):
                o.append(p + (q - p) * dp / (dp - dq))
            if dq >= 0:
                o.append(q)
        P = o
        if len(P) < 3:
            return None
    return np.array(P)


class _Ops:
    """法線の自動計算は、口の開いた部材 (鋲、輪、穂) をときどき裏返す。UE は裏面を描かないので、島ごとに外向きへ直す"""

    def __getattr__(self, n):
        return getattr(bmesh.ops, n)

    @staticmethod
    def recalc_face_normals(bm, faces):
        bmesh.ops.recalc_face_normals(bm, faces=faces)
        seen = set()
        for s in bm.faces:
            if s in seen:
                continue
            q, isl = [s], []
            seen.add(s)
            while q:
                x = q.pop()
                isl.append(x)
                for e in x.edges:
                    for y in e.link_faces:
                        if y not in seen:
                            seen.add(y)
                            q.append(y)
            c = sum((v.co for x in isl for v in x.verts), Vector()) / sum(len(x.verts) for x in isl)
            if sum(x.normal.dot(x.calc_center_median() - c) * x.calc_area() for x in isl) < 0:
                for x in isl:
                    x.normal_flip()


E.bmesh = type("bmesh_", (), dict(new=staticmethod(bmesh.new), ops=_Ops()))


class Big(Part):
    """大型機械用の追加部品"""

    def stud(self, p, N, r=0.024, mat=GRAPH, h=0.6):
        """鋲。5 枚の三角形を丸く陰影づける"""
        mat = self.remap.get(mat, mat)
        if mat not in self.mats:
            self.mats.append(mat)
        F, a = frame(N), self.rng.random() * 6
        p = np.asarray(p, float)
        t = np.arange(5) * TAU / 5 + a
        W = np.vstack([p + np.outer(np.cos(t) * r, F[:, 1]) + np.outer(np.sin(t) * r, F[:, 2]), p + F[:, 0] * r * h])
        b, off = self.nv, self.rng.random(2)
        self.v.append(self.tf(W))
        c = np.column_stack([np.cos(t), np.sin(t)]) * r
        for i in range(5):
            j = (i + 1) % 5
            self.f.append((b + i, b + j, b + 5))
            self.uv += [tuple(c[i] + off), tuple(c[j] + off), tuple(off)]
        self.m += [self.mats.index(mat)] * 5
        self.hard += [89] * 5
        self.g.append(np.full(6, 0.3))
        self.b.append(np.zeros(6))
        self.a.append(np.full(6, self.rng.uniform(0.4, 1)))
        self.nv += 6
        return self

    def studs(self, p0, p1, N, pitch=0.22, r=0.024, mat=GRAPH, ends=True):
        p0, p1 = np.asarray(p0, float), np.asarray(p1, float)
        n = max(2, int(round(np.linalg.norm(p1 - p0) / pitch)) + 1)
        for t in np.linspace(0, 1, n) if ends else (np.arange(n) + 0.5) / n:
            self.stud(p0 + (p1 - p0) * t, N, r, mat)
        return self

    def ringstuds(self, O, N, R, n, r=0.024, mat=GRAPH, ph=0.0):
        F = frame(N)
        for a in np.arange(n) * TAU / n + ph:
            self.stud(np.asarray(O, float) + (F[:, 1] * math.cos(a) + F[:, 2] * math.sin(a)) * R, N, r, mat)
        return self

    def gauge(self, p, N, r=0.11, a=0.6, up=Z):
        """圧力計: 真鍮の枠、白い文字盤、針"""
        p, N = np.asarray(p, float), unit(N)
        F = frame(N, up)
        self.lathe(p, N, [(0, r), (0.05, r), (0.062, r * 0.88), (0.045, r * 0.84)], BRASS, 10, caps=(False, False), hard=40)
        self.lathe(p + N * 0.030, N, [(0, r * 0.86), (0.014, r * 0.86)], IVORY, 10, caps=(False, True), hard=40, tint=0.9)
        d = F[:, 1] * math.cos(a) + F[:, 2] * math.sin(a)
        self.beam(p + N * 0.050 - d * r * 0.2, p + N * 0.050 + d * r * 0.68, 0.014, 0.006, GRAPH, up=N, n=1, caps=(False, False))
        for q in np.linspace(-0.7, math.pi + 0.7, 5):
            d = F[:, 1] * math.cos(q) + F[:, 2] * math.sin(q)
            self.beam(p + N * 0.046 + d * r * 0.62, p + N * 0.046 + d * r * 0.80, 0.008, 0.006, GRAPH, up=N, n=1, caps=(False, False))
        return self

    def hand(self, p, N, R, mat=OXIDE, n=12, spokes=4):
        """手回し輪"""
        p, F = np.asarray(p, float), frame(N)
        self.torus(p, N, R, R * 0.10, mat, n, 4)
        for a in np.arange(spokes) * math.pi / spokes * (2 if spokes % 2 else 1):
            d = F[:, 1] * math.cos(a) + F[:, 2] * math.sin(a)
            self.beam(p - d * R * (1 if spokes % 2 == 0 else 0), p + d * R, R * 0.13, R * 0.10, mat, up=F[:, 0], n=1, caps=(False, False))
        self.cyl(p - F[:, 0] * R * 0.8, p + F[:, 0] * R * 0.18, R * 0.16, BRASS, 6, caps=(False, True))
        return self

    def rail(self, pts, h=1.1, closed=False, pitch=1.35, kick=True, mat=GRAPH, col=True):
        """手すり: 支柱、二本の横棒、つま先板。わずかに歪ませる"""
        P = [np.asarray(p, float) for p in pts]
        n = len(P)
        for i in range(n if closed else n - 1):
            a, b = P[i], P[(i + 1) % n]
            m = max(1, int(round(np.linalg.norm(b - a) / pitch)))
            for j in range(m + (0 if closed or i < n - 2 else 1)):
                q = a + (b - a) * j / m
                w = q + Z * h + V3(*self.rng.normal(0, 0.006, 2), 0)
                self.cyl(q, w, 0.026, mat, 5, caps=(False, False), hard=80, grime=0.3)
                self.box(q + Z * 0.012, (0.13, 0.13, 0.024), mat, caps=(True, True))
            if kick:
                self.beam(a + Z * 0.075, b + Z * 0.075, 0.012, 0.12, mat, n=1, grime=0.5)
            if col:
                self.cbeam(a + Z * h / 2, b + Z * h / 2, 0.06, h)
        Q = P + ([] if closed else [])
        top = [q + Z * (h + self.rng.uniform(-0.010, 0.006)) for q in Q]
        self.pipe(top, 0.028, mat, 6, closed)
        self.pipe([q + Z * h * 0.55 for q in Q], 0.018, mat, 4, closed)
        return self

    def cleats(self, O, U, W, L, n, pitch, N=Z, mat=IRON, w=0.045, t=0.014):
        """滑り止めの桟。O から W 方向へ n 本、U 方向に長さ L"""
        O, U, W = np.asarray(O, float), unit(U), unit(W)
        for i in range(n):
            c = O + W * pitch * i + U * self.rng.uniform(-0.01, 0.01)
            self.beam(c - U * L / 2, c + U * L / 2, w, t * 2, mat, up=N, n=1, grime=0.15)
        return self

    def eye_ring(self, p, N, R=0.17, r=0.034, mat=OCHRE, ref=Z):
        """フック用の吊り環。座金つき"""
        p, N = np.asarray(p, float), unit(N)
        F = frame(N, ref)
        self.beam(p - F[:, 2] * 0.16, p + F[:, 2] * 0.16, 0.22, 0.05, GRAPH, up=N, n=1)
        for s in (-1, 1):
            self.stud(p + F[:, 2] * 0.12 * s + N * 0.025, N, 0.03)
        self.cyl(p, p + N * 0.09, 0.055, GRAPH, 6)
        self.torus(p + N * (0.07 + R * 0.95), F[:, 1], R, r, mat, 10, 4)
        return self

    def chain(self, path, pitch=0.42, w=0.16, t=0.05, mat=GRAPH, side=X):
        """板リンクの鎖。path は閉じた折れ線"""
        P = [np.asarray(p, float) for p in path]
        P = P + [P[0]]
        s = np.r_[0, np.cumsum([np.linalg.norm(b - a) for a, b in zip(P[:-1], P[1:])])]
        n = int(round(s[-1] / pitch))
        A = np.array(P)
        Q = np.column_stack([np.interp(np.linspace(0, s[-1], n + 1), s, A[:, i]) for i in range(3)])
        for i in range(n):
            a, b = Q[i], Q[i + 1]
            d = unit(b - a)
            e = pitch * 0.12
            if i % 2:
                self.beam(a - d * e, b + d * e, w * 0.45, t * 1.5, mat, up=np.cross(d, side), n=1, grime=0.6)
            else:
                for q in (-1, 1):
                    self.beam(a - d * e + side * q * w * 0.36, b + d * e + side * q * w * 0.36, w * 0.18, t * 2.2, mat, up=np.cross(d, side), n=1, caps=(False, False), grime=0.6)
        return self

    def links(self, p, n, pitch=0.24, r=0.022, mat=GRAPH):
        """丸環の鎖を真下へ n 個"""
        p = np.asarray(p, float)
        for i in range(n):
            c = p - Z * pitch * (i + 0.5)
            s = X if i % 2 else Y
            h, w = pitch * 0.68, pitch * 0.30
            self.pipe([c + Z * h, c + Z * h * .45 + s * w, c - Z * h * .45 + s * w, c - Z * h, c - Z * h * .45 - s * w, c + Z * h * .45 - s * w], r, mat, 4, True)
        return self

    def lamp(self, p, N=Z, s=1.0):
        """防水ランタン。籠つき"""
        p, N = np.asarray(p, float), unit(N)
        self.lathe(p, N, [(0, 0.10 * s), (0.05 * s, 0.10 * s)], BRASS, 8)
        self.lathe(p + N * 0.05 * s, N, [(0, 0.07 * s), (0.14 * s, 0.075 * s)], LAMP, 8, caps=(False, False))
        self.lathe(p + N * 0.19 * s, N, [(0, 0.10 * s), (0.03 * s, 0.11 * s), (0.09 * s, 0.03 * s)], BRASS, 8, caps=(True, True))
        F = frame(N)
        for a in range(4):
            q = (F[:, 1] * math.cos(a * math.pi / 2) + F[:, 2] * math.sin(a * math.pi / 2)) * 0.098 * s
            self.beam(p + q + N * 0.04 * s, p + q + N * 0.21 * s, 0.012 * s, 0.012 * s, BRASS, n=1, caps=(False, False))
        return self


def emblem(k, O, U, W, s, mat, t=0.03):
    """標章: 水門の枠と三本の波"""
    O, U, W = np.asarray(O, float), unit(U), unit(W)
    N = np.cross(U, W)
    for a, b in (((-1, -1.0), (-1, 1.0)), ((1, -1.0), (1, 1.0)), ((-1.18, 1.0), (1.18, 1.0))):
        k.beam(O + (U * a[0] + W * a[1]) * s, O + (U * b[0] + W * b[1]) * s, s * 0.17, t * 2, mat, up=N, n=1)
    for j in range(3):
        c = (j - 1) * 0.52 - 0.22
        k.pipe([O + (U * u + W * (c + 0.13 * math.sin(u * 5.2))) * s for u in np.linspace(-0.74, 0.74, 7)], s * 0.075, mat, 4)


BUILD = {}


def mesh(name, *args, ao=1.2, **k):
    def deco(fn):
        def run(rays=20):
            p = Big("SM_Lockmaster_" + name, ao, **k)
            fn(p, *args)
            return p, p.build(rays)
        BUILD["SM_Lockmaster_" + name] = run
        return fn
    return deco


# ================================================================ 船体
SH = dict(hx=5.6, hy=3.2, c=1.9)
DK = dict(hx=6.1, hy=3.9, c=2.0)


def hip_bracket(k, sx, sy):
    n, t = V3(sx, sy, 0) / math.sqrt(2), V3(-sy, sx, 0) / math.sqrt(2)
    H = HIP * V3(sx, sy, 1)
    arc = [(0.84 * math.cos(a), 0.84 * math.sin(a)) for a in np.radians(np.linspace(-70, 70, 9))]
    P = [(-1.35, -1.75), (-0.85, -1.70)] + arc + [(-0.6, 1.36), (-1.35, 1.36)]
    for s in (-1, 1):
        k.prism(P, 0.16, GRAPH, H + t * s * 1.24, n, Z, ch=0.02, hard=True)
        k.lathe(H + t * s * 1.30, t * s, [(0, 0.60), (0.12, 0.60), (0.12, 0.40), (0.26, 0.38)], GRAPH, 18, hard=35, caps=(False, True))
        k.cap(H + t * s * 1.55, t * s, 0.26, BRASS, n=10)
        k.ringstuds(H + t * s * 1.42, t * s, 0.50, 8, 0.035)
        k.lathe(H + t * s * 1.17, -t * s, [(0, 0.90), (0.20, 0.86)], GRAPH, 12, hard=35)
        for a in np.radians(np.linspace(-60, 60, 6)):       # 縁の鋲
            k.stud(H + n * 0.74 * math.cos(a) + Z * 0.74 * math.sin(a) + t * s * 1.32, t * s, 0.026)
        k.studs(H - n * 1.02 + t * s * 1.32 - Z * 1.5, H - n * 1.02 + t * s * 1.32 + Z * 1.2, t * s, 0.36)
        k.cbox(H - n * 0.35 + t * s * 1.24, (2.0, 0.18, 2.2), np.column_stack([n, t, Z]))
        k.hose([H - n * 1.15 + t * s * 0.7 + Z * 0.9, H - n * 0.7 + t * s * 0.8 + Z * 1.18, H - n * 0.15 + t * s * 1.05 + Z * 1.05], 0.035, GRAPH, BRASS, 1, 6)
    k.beam(H - n * 0.95 - t * 1.2 - Z * 1.5, H - n * 0.95 + t * 1.2 - Z * 1.5, 0.5, 0.14, GRAPH, n=1)
    k.eye_ring(H - n * 1.19 - Z * 1.9, n + Z * -0.3)


def valve_seat(k, O, N, U):
    """弁の座: 胴から張り出す円筒と、締め金の並ぶ鍔"""
    k.lathe(O - N * 0.62, N, [(0, 1.30), (0.50, 1.30), (0.50, 1.40), (0.60, 1.40), (0.62, 1.38), (0.62, 1.20)], TEAL, 28, hard=35, caps=(False, False))
    k.lathe(O - N * 0.10, N, [(0, 1.24), (0.02, 1.22)], GRAPH, 24, hard=35)
    k.ringstuds(O, N, 1.352, 16, 0.03)
    k.lathe(O - N * 0.10, N, [(0, 0.34), (0.10, 0.32), (0.10, 0.20), (0.24, 0.18)], BRASS, 10, hard=35, caps=(False, True))


@mesh("Hull", ao=1.6, grime=lambda W: 0.25 + 0.35 * np.clip(-W[:, 2] / 2.5, 0, 1), moss=lambda W: 0.45 * np.clip((-1.2 - W[:, 2]) / 1.6, 0, 1))
def _(k):
    def S(i, z):
        return z, octa(SH["hx"] - i, SH["hy"] - i, SH["c"] - i * 0.59)
    # 胴: 外板は上の段が下の段に重なる
    k.stack([S(1.15, -2.95), S(0.22, -2.32), S(0.05, -2.30), S(0.04, -1.15), S(0.02, -1.13), S(0.02, 0.10), S(0, 0.12), S(0, D - 0.12)], TEAL)
    for q in ((3.3, 2.6, -2.63), (3.3, 2.6, 0.0)):
        pass
    k.cbox((0, 0, (D - 2.6) / 2), (2 * 3.7, 6.4, D + 2.6 - 0.02))
    k.chull([(x, y, z) for x, y in octa(5.6, 3.2, 1.9) for z in (-2.3, D - 0.1)])
    k.chull([(x, y, z) for x, y in octa(4.6, 2.1, 1.25) for z in (-2.95, -2.3)] + [(x, y, -2.3) for x, y in octa(5.5, 3.1, 1.85)])
    # 継ぎ目の鋲と縦の当て板
    O8 = octa(**SH)
    for j in range(8):
        a, b = O8[j], O8[(j + 1) % 8]
        d = unit(np.append(b - a, 0))
        N = np.cross(d, Z)
        if j % 2 == 1:
            continue
        L = np.linalg.norm(b - a)
        for z, o in ((-1.05, 0.02), (0.20, 0.0), (D - 0.24, 0.0), (-2.2, 0.05)):
            k.studs(np.append(a, z) + d * 0.12 - N * o, np.append(b, z) - d * 0.12 - N * o, N, 0.48)
        for s in ((0.30, 0.70) if L < 4 else (0.12, 0.88)):
            c = np.append(a, 0) + d * L * s
            k.beam(c - Z * 2.25 + N * 0.006, c + Z * (D - 0.14) + N * 0.006, 0.26, 0.03, TEAL, up=N, n=1, grime=0.3)
            for q in (-0.08, 0.08):
                k.studs(c + d * q - Z * 2.05 + N * 0.021, c + d * q + Z * 1.05 + N * 0.021, N, 0.345)
    for z in (-2.31, -0.02):                                     # 船底の帯金
        pass
    for x in (-3.4, -1.2, 1.2, 3.4):                             # 船底の肋
        k.beam((x, -2.1, -3.0), (x, 2.1, -3.0), 0.16, 0.16, GRAPH, n=1)
    k.beam((-4.6, 0, -3.06), (4.6, 0, -3.06), 0.34, 0.24, GRAPH, n=1)
    for x, y in ((-2.4, 1.1), (2.3, -1.0)):                      # 船底の排水弁
        k.lathe((x, y, -2.9), -Z, [(0, 0.34), (0.12, 0.34), (0.12, 0.22), (0.42, 0.20), (0.44, 0.27), (0.52, 0.27)], GRAPH, 12, hard=35)
        k.hand((x + 0.32, y, -3.18), X, 0.15, OXIDE, 10, 4)
    k.links((3.0, 0.9, -2.9), 6, 0.30, 0.030)
    k.links((-3.2, -1.2, -2.9), 4, 0.30, 0.030)
    # 甲板: 骨の上に鋼板を一枚ずつ敷く。滑り止めの桟は歩く所だけ
    P = octa(**DK)
    k.prism(P, 0.10, GRAPH, (0, 0, D - 0.075), X, Y, hard=True)
    k.band(P, D - 0.10, 0.20, 0.03, GRAPH)
    k.chull([(x, y, z) for x, y in P for z in (D - 0.14, D)])
    In = octa(DK["hx"] - 0.02, DK["hy"] - 0.02, DK["c"])
    xs = np.r_[-6.1, -4.2, -2.2, -0.35, 1.5, 3.5, 4.8, 6.1]
    ys = np.r_[-3.9, -2.65, -1.32, 1.32, 2.65, 3.9]
    for i in range(7):
        for j in range(5):
            C = clip([(xs[i] + .006, ys[j] + .006), (xs[i + 1] - .006, ys[j] + .006), (xs[i + 1] - .006, ys[j + 1] - .006), (xs[i] + .006, ys[j + 1] - .006)], In)
            if C is None:
                continue
            c = C.mean(0)
            z = D + k.rng.uniform(-0.004, 0.002)
            k.prism(C, 0.05, IRON, (0, 0, z - 0.025), X, Y, hard=True, grime=0.25)
            if (j == 2 and i in (0, 1, 2)) or np.linalg.norm(c - (1.6, 0)) < 1.5:
                continue
            w = np.ptp(C, 0)
            for q in C:
                e = q + (c - q) / np.linalg.norm(c - q) * 0.10
                k.stud((*e, z), Z, 0.022, IRON, 0.35)
            al = X if (i + j) % 2 else Y
            o = Y if (i + j) % 2 else X
            L, M = (w[0], w[1]) if (i + j) % 2 else (w[1], w[0])
            if len(C) == 4:
                n = int((M - 0.24) / 0.24)
                k.cleats(np.append(c, z) - o * 0.24 * (n - 1) / 2, al, o, L * 0.80, n, 0.24)
            else:
                k.cleats(np.append(c, z) - o * 0.12, al, o, L * 0.42, 2, 0.24)
    for x in (-2.95, 2.95):                                      # 甲板受けの持ち送り
        for s in (-1, 1):
            k.prism([(0, 0), (0.66, 0), (0.66, -0.10), (0, -0.62)], 0.05, GRAPH, (x, s * 3.18, D - 0.12), Y * s, Z, hard=True)
    for s in (-1, 1):
        for y in (-1.0, 1.0):
            k.prism([(0, 0), (0.46, 0), (0.46, -0.10), (0, -0.62)], 0.05, GRAPH, (s * 5.58, y, D - 0.12), X * s, Z, hard=True)
    for c in CORNER.values():
        hip_bracket(k, *c)
    # --- 側面の弁と側廊
    for s in (-1, 1):
        Yn = Y * s
        O = V3(0, s * VY, VZ)
        valve_seat(k, O, Yn, Z)
        for q in (-0.16, 0.16):                                  # 蓋の蝶番の受け
            k.box(V3(q * 5.2, s * (VY + 0.02), VZ + 1.42), (0.07, 0.24, 0.24), GRAPH)
        k.box((0, s * 4.30, GF - 0.04), (5.9, 2.14, 0.08), GRAPH, n=3)
        for i in range(4):
            x0 = -2.95 + i * 1.475
            k.box((x0 + 0.7375, s * 4.30, GF - 0.005), (1.455, 2.10, 0.05), IRON, n=1, grime=0.3, moss=0.12)
            k.cleats((x0 + 0.20, s * 4.80, GF + 0.018), Y, X, 0.92, 5, 0.27)
        k.cbox((0, s * 4.30, GF - 0.05), (5.9, 2.14, 0.10))
        for x in (-2.7, 0.0, 2.7):
            k.beam((x, s * 2.9, GF - 0.17), (x, s * 5.34, GF - 0.17), 0.12, 0.18, GRAPH, n=1)
            k.beam((x, s * 2.35, -2.86), (x, s * 4.75, GF - 0.25), 0.10, 0.10, GRAPH, n=1)
        for x in (-2.86, 2.86):                                  # 吊り棒
            k.cyl((x, s * 3.97, GF), (x, s * 3.97, D - 0.05), 0.03, GRAPH, 6, caps=(False, False))
            k.nut((x, s * 3.97, GF + 0.02), Z, 0.05)
        # 蒸気管: 弁の座から前後の股関節へ
        for sx, r in ((-1, 0.115), (1, 0.085)):
            z = VZ + 0.62 if sx < 0 else VZ - 0.45
            k.pipe([(sx * 1.2, s * 3.52, z), (sx * 1.9, s * 3.52, z), (sx * 2.35, s * 3.42, z + 0.10), (sx * 3.45, s * 3.42, z + 0.10), (sx * 3.72, s * 3.10, z + 0.10)], r, BRASS if sx < 0 else GRAPH, 8, grime=0.35)
            for x in (1.62, 2.7):
                k.cyl((sx * x, s * (3.52 if x < 2 else 3.42), z + (0 if x < 2 else 0.10)) - X * 0.05, (sx * x, s * (3.52 if x < 2 else 3.42), z + (0 if x < 2 else 0.10)) + X * 0.05, r * 1.5, GRAPH, 8, hard=30)
            k.beam((sx * 2.7, s * 3.15, z + 0.10), (sx * 2.7, s * 3.36, z + 0.10), 0.05, 0.14, GRAPH, n=1)
        # 計器板
        bx = 2.05 * s
        k.box((bx, s * 3.24, -0.62), (0.56, 0.06, 0.74), GRAPH)
        k.gauge((bx - 0.12, s * 3.27, -0.42), Yn, 0.115, 0.5)
        k.gauge((bx + 0.14, s * 3.27, -0.42), Yn, 0.085, 2.0)
        k.gauge((bx + 0.10, s * 3.27, -0.70), Yn, 0.085, 1.1)
        k.hand((bx - 0.13, s * 3.36, -0.76), Yn, 0.10, OXIDE, 10, 3)
        k.pipe([(bx - 0.13, s * 3.29, -0.95), (bx - 0.13, s * 3.29, -1.6), (bx - 0.13 - 0.3 * s, s * 3.29, -1.8), (bx - 0.5 * s, s * 3.29, -1.8)], 0.022, BRASS, 5)
        k.lamp((-2.2 * s, s * 3.24, 0.62), Yn - Z * 0.0, 1.0)
    # --- 旋回輪
    k.gear(SLEW + Z * 0.10, Z, 1.92, 0.20, 26, GRAPH, 0.10)
    k.lathe(SLEW, Z, [(0.18, 1.72), (0.24, 1.70)], BRASS, 24, hard=35)
    k.cyl(SLEW + Z * 0.0, SLEW + Z * 0.20, 0.0 + 1.80, GRAPH, 24, caps=(False, False))
    boiler(k)
    stern_valve(k)
    deck_gear(k)


def boiler(k):
    """短く太い船用ボイラー。焚口は前"""
    r, cz = 1.12, D + 1.32
    x0, x1 = -3.92, -1.36
    k.lathe((x0, 0, cz), X, [(0, r - 0.05), (0.05, r), (x1 - x0 - 0.05, r), (x1 - x0, r - 0.05)], TEAL, 28, hard=35, ph=0.0, grime=0.2)
    for x in (x0 + 0.25, (x0 + x1) / 2, x1 - 0.22):
        k.lathe((x - 0.05, 0, cz), X, [(0, r - 0.01), (0, r + 0.022), (0.10, r + 0.022), (0.10, r - 0.01)], BRASS, 28, hard=35, caps=(False, False))
    k.ringstuds((x1, 0, cz), X, r - 0.09, 18, 0.028)
    k.lathe((x1 - 0.01, 0, cz), X, [(0, r - 0.17), (0.03, r - 0.17)], GRAPH, 28, hard=35, caps=(False, True))
    for s in (-1, 1):                                            # 焚口の扉
        c = V3(x1 + 0.02, s * 0.42, cz - 0.30)
        k.lathe(c, X, [(0, 0.33), (0.05, 0.33), (0.07, 0.30), (0.10, 0.10)], GRAPH, 16, hard=35, caps=(False, True))
        k.beam(c + V3(0.08, -0.36 * s, 0.13), c + V3(0.08, 0.16 * s, 0.13), 0.06, 0.03, BRASS, up=X, n=1)
        k.beam(c + V3(0.08, -0.36 * s, -0.13), c + V3(0.08, 0.16 * s, -0.13), 0.06, 0.03, BRASS, up=X, n=1)
        k.cyl(c + V3(0.05, -0.37 * s, -0.20), c + V3(0.05, -0.37 * s, 0.20), 0.032, BRASS, 6)
        for q in (-0.10, 0.0, 0.10):
            k.box(c + V3(0.10, 0.02, q * 0.9), (0.02, 0.15 - abs(q) * 0.6, 0.028), LAMP)
        for x in (x0 + 0.45, x1 - 0.45):                         # 鞍形の台
            k.prism([(-1.02, 0), (-0.42, 0), (-0.42, 0.36), (-0.70, 0.52), (-0.92, 0.80), (-1.02, 0.80)] if s < 0 else [(1.02, 0), (1.02, 0.80), (0.92, 0.80), (0.70, 0.52), (0.42, 0.36), (0.42, 0)], 0.18, GRAPH, (x, 0, D), Y, Z, hard=True)
    k.gauge((x1 + 0.02, 0, cz + 0.42), X, 0.19, 0.9)
    k.gauge((x1 + 0.02, -0.42, cz + 0.36), X, 0.11, 1.7)
    k.cyl((x1 + 0.09, 0.42, cz + 0.16), (x1 + 0.09, 0.42, cz + 0.60), 0.024, LAMP, 6)     # 水面計
    for z in (0.14, 0.62):
        k.cyl((x1, 0.42, cz + z), (x1 + 0.13, 0.42, cz + z), 0.045, BRASS, 6)
    k.box((x1 + 0.35, 0, D + 0.03), (0.60, 1.7, 0.05), IRON, grime=0.7)                     # 灰受け
    k.cbox(((x0 + x1) / 2, 0, D + 1.0), (x1 - x0, 1.7, 2.0))
    k.chull([(x, y, z) for x in (x0, x1) for y, z in [(r * math.cos(a), cz + r * math.sin(a)) for a in np.arange(8) * TAU / 8 + TAU / 16]])
    # 蒸気だめと安全弁、汽笛
    dx = x1 - 0.72
    k.lathe((dx, 0, cz + r - 0.10), Z, [(0, 0.42), (0.10, 0.36), (0.46, 0.36), (0.62, 0.26), (0.68, 0.08)], BRASS, 16, hard=50, caps=(False, True))
    for s in (-1, 1):
        k.cyl((dx, s * 0.16, cz + r + 0.50), (dx, s * 0.16, cz + r + 0.78), 0.05, BRASS, 6, ch=0.01)
    k.beam((dx - 0.3, 0.16, cz + r + 0.80), (dx + 0.34, 0.16, cz + r + 0.76), 0.03, 0.04, GRAPH, n=1)
    k.cbox((dx, 0, cz + r + 0.25), (0.7, 0.7, 0.7))
    # 煙突: 帯、冠、控え棒
    sx, z0, z1 = STACK[0], cz + r - 0.14, 12.0
    k.lathe((sx, 0, z0), Z, [(0, 0.62), (0.16, 0.60), (0.55, 0.42), (3.2, 0.40), (5.9, 0.385), (z1 - z0 - 0.62, 0.37), (z1 - z0 - 0.42, 0.52), (z1 - z0, 0.55), (z1 - z0, 0.47), (z1 - z0 - 0.7, 0.30)], GRAPH, 16, hard=40, caps=(False, True))
    for z in (4.75, 6.77, 9.2, 10.6):
        k.lathe((sx, 0, z), Z, [(0, 0.37), (0, 0.425), (0.10, 0.425), (0.10, 0.37)], BRASS if z in (4.75, 10.6) else GRAPH, 16, hard=35, caps=(False, False))
        k.box((sx, 0.44, z + 0.05), (0.10, 0.10, 0.08), GRAPH)
    k.chull([(sx + .42 * math.cos(a), .42 * math.sin(a), z) for a in np.arange(8) * TAU / 8 for z in (z0, NEST - 0.2)])
    k.chull([(sx + .45 * math.cos(a), .45 * math.sin(a), z) for a in np.arange(8) * TAU / 8 for z in (NEST - 0.2, z1)])
    for s in (-1, 1):
        for q, e in ((V3(-5.5, s * 2.9, D), 6.82), (V3(-0.75, s * 3.55, D), 6.82)):
            a = V3(sx, s * 0.36, e)
            k.cyl(q + Z * 0.05, a, 0.018, GRAPH, 6, caps=(False, False))
            k.box(a - Y * s * 0.0, (0.12, 0.10, 0.12), GRAPH)
            d = unit(a - q)
            k.cyl(q + d * 0.55, q + d * 0.95, 0.035, BRASS, 6)
            k.box(q + Z * 0.04, (0.18, 0.18, 0.08), GRAPH)
    # 見張り台
    N0 = [(1.32 * math.cos(a), 1.32 * math.sin(a)) for a in np.arange(12) * TAU / 12 + TAU / 24]
    k.arc((sx, 0, NEST - 0.03), Z, X, 0.36, 1.34, 0.06, IRON, n=12, hard=True, grime=0.3)
    k.band(np.array(N0) + (sx, 0), NEST - 0.05, 0.12, 0.03, GRAPH)
    for a in np.arange(6) * TAU / 6 + TAU / 12:
        d = V3(math.cos(a), math.sin(a), 0)
        k.prism([(0.36, -0.06), (1.28, -0.06), (1.28, -0.12), (0.36, -0.62)], 0.045, GRAPH, (sx, 0, NEST), d, Z, hard=True)
        k.cleats(V3(sx, 0, NEST + 0.004) + d * 0.62, np.cross(Z, d), d, 0.42, 3, 0.24)
    k.chull([(sx + x, y, z) for x, y in N0 for z in (NEST - 0.12, NEST)])
    k.lamp((sx + 0.40, 0, NEST + 1.4), unit(V3(1, 0, 0.15)), 1.3)


def stern_valve(k):
    """船尾の弁室: 斜めの天面に弁が寝る"""
    O = TC
    a, b = O - TU * 1.42, O + TU * 1.42
    P = [(a[0], D), (b[0], D), (b[0], b[2] - 0.05), (b[0] - 0.12, b[2] - 0.05), (a[0], a[2] - 0.12)]
    k.prism(P, 2.70, TEAL, (0, 0, 0), X, Z, ch=0.02, hard=True)
    k.chull([(x, y, z) for x, z in P for y in (-1.35, 1.35)])
    k.lathe(O - TN * 0.34, TN, [(0, 1.30), (0.22, 1.30), (0.22, 1.40), (0.32, 1.40), (0.34, 1.38), (0.34, 1.20)], TEAL, 28, hard=35, caps=(False, False))
    k.lathe(O - TN * 0.10, TN, [(0, 1.24), (0.02, 1.22)], GRAPH, 24, hard=35)
    k.ringstuds(O, TN, 1.352, 16, 0.03)
    k.lathe(O - TN * 0.10, TN, [(0, 0.34), (0.10, 0.32), (0.10, 0.20), (0.24, 0.18)], BRASS, 10, hard=35, caps=(False, True))
    k.chull([O + (TU * math.cos(q) + Y * math.sin(q)) * 1.38 + TN * h for q in np.arange(10) * TAU / 10 for h in (-0.3, 0.0)])
    for q in (-0.83, 0.83):
        k.box(O + TU * 1.42 + Y * q + TN * 0.02, (0.24, 0.07, 0.24), GRAPH, rot=np.column_stack([TU, Y, TN]))
    for s in (-1, 1):
        N = Y * s
        k.studs((a[0] + 0.12, s * 1.35, D + 0.12), (b[0] - 0.12, s * 1.35, D + 0.12), N, 0.26)
        k.studs((b[0] - 0.12, s * 1.35, D + 0.3), (b[0] - 0.12, s * 1.35, b[2] - 0.2), N, 0.26)
        k.studs((a[0] + 0.10, s * 1.35, D + 0.3), (a[0] + 0.10, s * 1.35, a[2] - 0.2), N, 0.26)
        # 点検扉と計器
        k.box((-4.55, s * 1.37, D + 0.72), (0.86, 0.05, 1.02), GRAPH)
        k.box((-4.55, s * 1.40, D + 0.72), (0.74, 0.04, 0.90), TEAL)
        for z in (0.42, 1.02):
            k.cyl((-4.99, s * 1.40, D + z - 0.07), (-4.99, s * 1.40, D + z + 0.07), 0.028, BRASS, 6)
        k.hand((-4.30, s * 1.47, D + 0.72), N, 0.11, BRASS, 10, 3)
    k.gauge((-4.0, 1.36, D + 1.55), Y, 0.13, 1.3)
    k.gauge((-4.0, -1.36, D + 1.55), -Y, 0.13, 0.4)
    # 太い蒸気管: 汽缶から弁室へ
    for s in (-1, 1):
        k.pipe([(-3.5, s * 0.80, D + 2.05), (-3.75, s * 1.02, D + 2.12), (-4.0, s * 1.06, D + 1.98), (-4.2, s * 1.08, D + 1.6)], 0.10, BRASS, 8)
    k.eye_ring((-5.62, 0, D - 0.62), -X)
    k.box((-5.62, 0, D - 1.7), (0.05, 1.5, 0.9), GRAPH)          # 船尾の銘板
    emblem(k, V3(-5.66, 0, D - 1.78), -Y, Z, 0.26, BRASS, 0.03)


def deck_gear(k):
    """前甲板の道具。腕木が頭の高さを掃くので、どれも 1.2 m より低い"""
    # 巻き胴 (キャプスタン)
    c = V3(4.85, -1.75, D)
    k.lathe(c, Z, [(0, 0.44), (0.08, 0.44), (0.10, 0.30), (0.34, 0.22), (0.62, 0.27), (0.70, 0.36), (0.86, 0.36), (0.92, 0.24)], GRAPH, 14, hard=35, caps=(False, True))
    for a in np.arange(6) * TAU / 6:
        d = V3(math.cos(a), math.sin(a), 0)
        k.box(c + d * 0.33 + Z * 0.78, (0.10, 0.07, 0.07), BRASS, rot=np.column_stack([d, np.cross(Z, d), Z]))
        k.beam(c + d * 0.27 + Z * 0.12, c + d * 0.24 + Z * 0.60, 0.05, 0.05, GRAPH, up=d, n=1)
    k.pipe([c + V3(0.31 * math.cos(a), 0.31 * math.sin(a), 0.20 + 0.03 * a / TAU * 2) for a in np.linspace(0, 2 * TAU, 17)], 0.028, IRON, 4, hard=80)
    k.cbox(c + Z * 0.45, (0.72, 0.72, 0.9))
    # 昇降口
    c = V3(4.75, 1.55, D)
    k.box(c + Z * 0.16, (1.10, 1.10, 0.32), GRAPH)
    k.box(c + Z * 0.36, (1.18, 1.18, 0.08), TEAL, ch=0.02)
    k.hand(c + Z * 0.52, Z, 0.19, OXIDE, 12, 3)
    for s in (-1, 1):
        k.box(c + V3(-0.60, s * 0.36, 0.34), (0.10, 0.14, 0.12), BRASS)
        for t in (-1, 1):
            k.stud(c + V3(s * 0.5, t * 0.5, 0.40), Z, 0.026)
    k.cbox(c + Z * 0.2, (1.18, 1.18, 0.40))
    # 係船柱
    for s in (-1, 1):
        for x in (3.62, 3.98):
            k.lathe((x, s * 3.35, D), Z, [(0, 0.12), (0.34, 0.11), (0.36, 0.16), (0.44, 0.15)], GRAPH, 10, hard=40, caps=(False, True))
        k.box((3.80, s * 3.35, D + 0.02), (0.74, 0.34, 0.05), GRAPH)
        k.cbox((3.80, s * 3.35, D + 0.22), (0.66, 0.32, 0.44))
    # 左舷: 水槽。右舷: 石炭箱
    c = V3(-3.3, 3.12, D + 0.62)
    k.lathe(c - X * 1.15, X, [(0, 0.30), (0.07, 0.46), (0.12, 0.50), (2.18, 0.50), (2.23, 0.46), (2.30, 0.30)], TEAL, 14, hard=40)
    for x in (-0.75, 0.0, 0.75):
        k.lathe(c + X * (x - 0.035), X, [(0, 0.49), (0, 0.518), (0.07, 0.518), (0.07, 0.49)], BRASS, 14, hard=35, caps=(False, False))
    for x in (-0.75, 0.75):
        k.prism([(-0.46, -0.62), (0.46, -0.62), (0.46, -0.10), (0.30, -0.40), (0, -0.49), (-0.30, -0.40), (-0.46, -0.10)], 0.10, GRAPH, c + X * x, Y, Z, hard=True)
    k.gauge(c + V3(1.16, 0, 0.02), X, 0.12, 2.2)
    k.hose([c + V3(-0.9, -0.42, -0.20), c + V3(-0.95, -0.72, -0.58), c + V3(-0.7, -1.1, -0.57), c + V3(-0.3, -1.6, -0.50), c + V3(-0.1, -2.05, -0.30)], 0.05, GRAPH, BRASS, 4, 6)
    k.cbox(c, (2.3, 1.0, 1.24))
    c = V3(-3.3, -3.10, D)
    P = [(-0.52, 0), (0.46, 0), (0.46, 0.66), (-0.52, 1.02)]
    k.prism(P, 2.30, GRAPH, c, Y, Z, ch=0.015, hard=True)
    q = unit(V3(0, 0.98, -0.36))
    for s in (-0.57, 0.57):
        k.box(c + V3(s, -0.02, 0.865), (1.06, 1.06, 0.05), TEAL, rot=np.column_stack([X, q, np.cross(X, q)]))
        k.pipe([c + V3(s - 0.12, 0.28, 0.80), c + V3(s - 0.12, 0.30, 0.86), c + V3(s + 0.12, 0.30, 0.86), c + V3(s + 0.12, 0.28, 0.80)], 0.014, BRASS, 5)
    for x in (-1.0, 0.0, 1.0):
        k.studs(c + V3(x, 0.46, 0.10), c + V3(x, 0.46, 0.58), Y, 0.16)
    k.chull([c + V3(x, y, z) for y, z in P for x in (-1.15, 1.15)])
    # ホース巻き取り器 (前部左の手すり際)
    c = V3(2.9, -3.42, D + 0.50)
    for s in (-1, 1):
        k.lathe(c + X * s * 0.20, X * s, [(0, 0.38), (0.03, 0.38)], OCHRE, 14, hard=35)
        k.beam(c + X * s * 0.26 - Z * 0.5, c + X * s * 0.26 + Z * 0.05, 0.10, 0.04, GRAPH, up=X, n=1)
    for x in np.linspace(-0.13, 0.13, 3):
        k.torus(c + X * x, X, 0.28, 0.045, GRAPH, 12, 4)
    k.hand(c + X * 0.32, X, 0.12, OXIDE, 10, 3)
    k.cbox(c - Z * 0.05, (0.6, 0.76, 0.9))
    # 船首: 灯、銘、フック環、緩衝材
    for s in (-1, 1):
        k.lamp((5.62, s * 0.95, 0.55), X, 1.5)
        k.eye_ring((s * 0.0 + 5.62, s * 0.45, -0.55), X)
        k.eye_ring((s * 3.25, 3.22, 0.55), Y)
        k.eye_ring((s * 3.25, -3.22, 0.55), -Y)
        k.box((5.72, s * 0.78, -1.62), (0.22, 0.34, 1.10), GRAPH, ch=0.03)
    k.box((5.62, 0, 0.55), (0.05, 1.2, 0.96), GRAPH)
    emblem(k, V3(5.655, 0, 0.45), Y, Z, 0.30, BRASS, 0.03)


@mesh("Rail_Deck", ao=0.6)
def _(k):
    """船体の手すり。はしごの口は開ける"""
    x, y, c = DK["hx"] - 0.07, DK["hy"] - 0.07, DK["c"] - 0.03
    z = D
    k.rail([(-2.12, y, z), (x - c, y, z), (x, y - c, z), (x, -y + c, z), (x - c, -y, z), (2.86, -y, z)])
    k.rail([(2.12, -y, z), (-x + c, -y, z), (-x, -y + c, z), (-x, -0.45, z)])
    k.rail([(-x, 0.45, z), (-x, y - c, z), (-x + c, y, z), (-2.86, y, z)])
    for s in (-1, 1):
        k.rail([(-2.9, s * 3.40, GF), (-2.9, s * 5.32, GF), (2.9, s * 5.32, GF), (2.9, s * 3.40, GF)], pitch=1.45)
    N = [(STACK[0] + 1.30 * math.cos(a), 1.30 * math.sin(a), NEST) for a in np.radians(np.arange(110, 431, 32))]
    k.rail(N, pitch=0.9)


# ================================================================ はしご
def ladder(k, L, N, w=0.46, back=0.20, stays=()):
    """原点 = 上端の床の高さ。下へ L、上へ 1.0 (手掛かり)。N = 登る人のいる側"""
    N = unit(N)
    t = np.cross(Z, N)
    for s in (-1, 1):
        k.beam(t * s * w / 2 - Z * L, t * s * w / 2 + Z * 1.0, 0.018, 0.075, GRAPH, up=N, n=2, grime=0.4)
        k.pipe([t * s * w / 2 + Z * 0.98, t * s * w / 2 + Z * 1.08 - N * 0.10, t * s * w / 2 + Z * 1.06 - N * 0.34, t * s * w / 2 + Z * 0.7 - N * 0.36], 0.018, GRAPH, 5)
        for z in stays:
            z, q = z if isinstance(z, tuple) else (z, back)
            k.beam(t * s * w / 2 + Z * z, t * s * w / 2 + Z * z - N * q, 0.05, 0.014, GRAPH, n=1)
    n = int(L / 0.30)
    for i in range(n + 1):
        z = -L + 0.12 + (L - 0.14) * i / n
        k.cyl(-t * w / 2 + Z * z, t * w / 2 + Z * z, 0.017, IRON, 4, caps=(False, False), hard=89, grime=0.05)
    k.cbox(Z * (1.0 - L) / 2, (0.10, w + 0.02, L + 1.0), np.column_stack([N, t, Z]))


@mesh("Ladder_Hull", ao=0.4, remap={IRON: GRAPH})
def _(k):
    """船体に付く 4 本。1 部品にまとめ、当たりは 1 本ずつ"""
    for o, L, N, q in (((-2.49, DK["hy"] + 0.11, D), D - GF, Y, dict(stays=(-0.1, -1.0))), ((2.49, -DK["hy"] - 0.11, D), D - GF, -Y, dict(stays=(-0.1, -1.0))),
                       ((-DK["hx"] - 0.11, 0, D), 9.1, -X, dict(back=0.55, stays=(-0.3, -1.6, -3.0, -4.0))), ((STACK[0], 1.42, NEST), NEST - D - 0.32, Y, dict(back=1.0, stays=(-0.4, -2.6, (-4.5, 0.32))))):
        k.warp, n = (lambda P, o=np.array(o, float): P + o), len(k.col)
        ladder(k, L, N, **q)
        k.col[n:] = [[k.tf(p) for p in c] for c in k.col[n:]]
    k.warp = None


mesh("Ladder_Turret", 3.72, -X, ao=0.4, remap={IRON: GRAPH})(lambda k, L, N: ladder(k, L, N, back=0.16, stays=(-0.1, -3.0)))


# ================================================================ 弁と蓋
def valve(k, N, U):
    """大弁の輪 (直径 2.2 m)。奥に熱で光る窓"""
    N, U = unit(N), unit(U)
    W = np.cross(N, U)
    k.torus(V3(0, 0, 0), N, 1.03, 0.072, OXIDE, 30, 5, hard=89, grime=0.2)
    for i in range(6):
        a = i * TAU / 6 + 0.22
        d = U * math.cos(a) + W * math.sin(a)
        e = U * math.cos(a + 0.16) + W * math.sin(a + 0.16)
        k.loft([[c + np.cross(N, d) * p * w + N * q * 0.045 for p, q in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
                for c, w in ((d * 0.14 + N * 0.05, 0.075), (d * 0.45 + e * 0.12 + N * 0.03, 0.055), (e * 1.0, 0.05))], OXIDE, caps=(False, False), grime=0.25)
        k.lathe(e * 1.03 + N * 0.05, N, [(0, 0.05), (0.05, 0.055), (0.07, 0.03)], BRASS, 6, hard=50, caps=(False, True))
    k.lathe(-N * 0.02, N, [(0, 0.20), (0.10, 0.20), (0.13, 0.15), (0.18, 0.14)], BRASS, 12, hard=35)
    k.nut(N * 0.16, N, 0.085, GRAPH)
    k.cyl(-N * 0.26, N * 0.02, 0.085, GRAPH, 8, caps=(False, False))
    k.lathe(-N * 0.235, N, [(0.045, 0.86), (0.075, 0.42)], CORE, 18, caps=(False, False), hard=35)
    for i in range(8):
        a = i * TAU / 8 + 0.1
        d = U * math.cos(a) + W * math.sin(a)
        k.beam(d * 0.40 - N * 0.17, d * 0.90 - N * 0.17, 0.05, 0.03, GRAPH, up=N, n=1)
    for r in (0.40, 0.89):
        k.lathe(-N * 0.235, N, [(0, r - 0.03), (0.085, r - 0.03), (0.085, r + 0.03), (0, r + 0.03)], GRAPH, 16, hard=35, caps=(False, False))
    k.chull([(U * math.cos(q) + W * math.sin(q)) * 1.10 + N * h for q in np.arange(12) * TAU / 12 for h in (-0.16, 0.12)])


def cap(k, N, U, seed=0):
    """弁の蓋。原点 = 上縁の蝶番。伏せた鍋の形で中空"""
    N, U = unit(N), unit(U)
    W = np.cross(N, U)
    c = -U * 1.42 + N * 0.02
    k.lathe(c, N, [(-0.05, 1.22), (-0.05, 1.31), (0.38, 1.31), (0.47, 1.22), (0.53, 0.80), (0.56, 0.05), (0.50, 0.04), (0.44, 1.05), (0.36, 1.23)], OCHRE, 20, closed=True, hard=35, grime=0.25)
    k.lathe(c + N * 0.52, N, [(0, 0.24), (0.07, 0.22), (0.09, 0.10)], GRAPH, 12, hard=35, caps=(False, True))
    k.lathe(c + N * 0.03, N, [(0, 1.30), (0, 1.335), (0.09, 1.335), (0.09, 1.30)], GRAPH, 24, hard=35, caps=(False, False))
    for i in range(5):                                           # 放射状の押さえ帯
        a = i * TAU / 5 + 0.3
        d = U * math.cos(a) + W * math.sin(a)
        s = np.cross(N, d)
        k.loft([[c + d * r + N * h + s * q * 0.06 + N * t for q, t in ((-1, -0.01), (1, -0.01), (1, 0.022), (-1, 0.022))] for r, h in ((0.18, 0.56), (0.80, 0.535), (1.20, 0.475), )], GRAPH)
        for r, h in ((0.45, 0.571), (0.75, 0.558), (1.05, 0.520)):
            k.stud(c + d * r + N * h, N, 0.03, BRASS)
    for a in np.arange(16) * TAU / 16:
        d = U * math.cos(a) + W * math.sin(a)
        k.stud(c + d * 1.312 + N * 0.24, d, 0.028)
    for q in (-0.83, 0.83):                                      # 蝶番の腕
        k.beam(W * q * 0.92 - U * 0.50 + N * 0.42, W * q * 0.92 + N * 0.20, 0.09, 0.05, GRAPH, up=N, n=1)
        k.beam(W * q * 0.92 + N * 0.22, W * q * 0.92 - N * 0.02, 0.09, 0.08, GRAPH, up=U, n=1)
    k.cyl(-W * 0.95, W * 0.95, 0.045, BRASS, 8)
    k.pipe([c - U * 1.30 + W * 0.22 + N * 0.20, c - U * 1.42 + W * 0.20 + N * 0.20, c - U * 1.42 - W * 0.20 + N * 0.20, c - U * 1.30 - W * 0.22 + N * 0.20], 0.022, BRASS, 5)
    for h0, h1, r in ((0.0, 0.42, 1.31), (0.42, 0.56, 1.0)):
        k.chull([c + (U * math.cos(q) + W * math.sin(q)) * r + N * h for q in np.arange(10) * TAU / 10 for h in (h0, h1)])


for _n, _N, _U in (("L", Y, Z), ("R", -Y, Z), ("T", TN, TU)):
    mesh("Valve_" + _n, _N, _U, ao=0.5, remap={GRAPH: BRASS})(valve)
    mesh("ValveCap_" + _n, _N, _U, ao=0.6, remap={BRASS: GRAPH})(cap)
WOFF = 0.26                                    # 座の面から輪の面まで


# ================================================================ 砲塔
@mesh("Turret", ao=1.0, grime=lambda W: 0.25, remap={IRON: GRAPH})
def _(k):
    # 台盤 (旋回輪に乗る)
    k.lathe(V3(0, 0, 0.245), Z, [(0, 1.78), (0.10, 1.78), (0.14, 1.70), (0.20, 1.70)], GRAPH, 24, hard=35)
    k.ringstuds((0, 0, 0.345), Z, 1.74, 24, 0.028)
    k.chull([(1.75 * math.cos(a), 1.75 * math.sin(a), z) for a in np.arange(12) * TAU / 12 for z in (0.2, 0.45)])
    # 二枚の側板: 腕木を挟む。上に運転室を載せる
    for s in (-1, 1):
        P = [(-1.35, 0.44), (1.25, 0.44), (1.20, 1.2), (1.02, 2.30), (1.05, 4.02), (-1.10, 4.02), (-1.10, 2.6)]
        k.prism(P, 0.10, TEAL, (0, s * 0.95, 0), X, Z, ch=0.015, hard=True)
        k.chull([(x, y, z) for x, z in P for y in (s * 0.90, s * 1.0)])
        N = Y * s
        for a, b in ((P[0], P[1]), (P[2], P[3]), (P[3], P[4]), (P[6], P[5]), (P[0], P[6])):
            a, b = np.array(a), np.array(b)
            c = (np.array((0.0, 2.2)) - (a + b) / 2) * 0.09
            k.beam((a[0] + c[0], s * 1.02, a[1] + c[1]), (b[0] + c[0], s * 1.02, b[1] + c[1]), 0.16, 0.045, GRAPH, up=N, n=1)
            k.studs((a[0] + c[0], s * 1.044, a[1] + c[1]), (b[0] + c[0], s * 1.044, b[1] + c[1]), N, 0.28, ends=False)
        # 腕木の軸受け
        k.lathe(BOOM + N * 0.98, N, [(0, 0.46), (0.09, 0.46), (0.09, 0.34), (0.22, 0.32)], GRAPH, 16, hard=35, caps=(False, True))
        k.cap(BOOM + N * 1.19, N, 0.22, BRASS, n=10)
        k.ringstuds(BOOM + N * 1.07, N, 0.40, 8, 0.03)
        k.lathe(BOOM + N * 0.90, -N, [(0, 0.44), (0.16, 0.42)], GRAPH, 14, hard=35, caps=(False, True))
        # 砲の腕
        C = CAN * V3(1, s, 1)
        k.prism([(-0.34, 0), (0.34, 0), (0.24, 0.46), (-0.24, 0.46)], 0.40, GRAPH, (C[0], s * 1.0, C[2]), X, N, ch=0.02, hard=True)
        k.cyl(C - N * 0.36, C - N * 0.24, 0.30, BRASS, 12, ch=0.02)
        k.hose([(-0.75, s * 1.02, 2.85), (-0.72, s * 1.32, 2.75), (-0.35, s * 1.48, 2.95), (C[0] - 0.22, s * 1.30, C[2] - 0.12)], 0.05, GRAPH, BRASS, 3, 5)
    for x, z in ((-1.18, 0.95), (1.1, 0.62)):                   # つなぎ梁
        k.box((x, 0, z), (0.16, 1.9, 0.34), GRAPH)
        k.studs((x + math.copysign(0.08, x), -0.75, z), (x + math.copysign(0.08, x), 0.75, z), X * math.copysign(1, x), 0.30)
    # 右: 旋回用の蒸気機関。左: 歯車箱と昇り口
    for y in (-1.22, -1.52):
        k.cyl((-0.95, y, 0.86), (-0.25, y, 0.86), 0.13, GRAPH, 10, ch=0.02)
        k.cyl((-0.25, y, 0.86), (0.28, y, 0.86), 0.035, BRASS, 6, caps=(False, False))
        k.lathe((-0.98, y, 0.86), -X, [(0, 0.16), (0.05, 0.16)], BRASS, 10)
        k.box((-0.60, y, 0.62), (0.80, 0.18, 0.40), GRAPH)
    k.lathe((0.52, -1.10, 0.90), -Y, [(0, 0.40), (0.0, 0.50), (0.10, 0.50), (0.10, 0.40)], GRAPH, 18, hard=35, closed=True)
    for a in np.arange(3) * math.pi / 3:
        d = V3(math.cos(a), 0, math.sin(a)) * 0.42
        k.beam(V3(0.52, -1.15, 0.90) - d, V3(0.52, -1.15, 0.90) + d, 0.05, 0.05, GRAPH, up=Y, n=1, caps=(False, False))
    k.cyl((0.52, -1.0, 0.90), (0.52, -1.62, 0.90), 0.05, BRASS, 8)
    k.box((0.52, -1.52, 0.66), (0.24, 0.14, 0.44), GRAPH)
    k.cbox((-0.15, -1.32, 0.85), (1.8, 0.64, 0.85))
    k.box((0.10, 1.32, 0.80), (1.30, 0.58, 0.72), GRAPH, ch=0.03)
    k.box((0.10, 1.32, 1.17), (1.38, 0.66, 0.05), GRAPH)
    k.box((-0.36, 1.615, 0.72), (0.30, 0.03, 0.44), TEAL)
    k.studs((-0.47, 1.63, 0.53), (-0.47, 1.63, 0.91), Y, 0.19)
    k.studs((-0.25, 1.63, 0.53), (-0.25, 1.63, 0.91), Y, 0.19)
    for y in (1.06, 1.58):
        k.studs((-0.52, y, 1.195), (0.72, y, 1.195), Z, 0.31)
    k.gear((0.10, 1.68, 0.80), Y, 0.34, 0.09, 14, BRASS, 0.05)
    k.gear((0.55, 1.68, 0.66), Y, 0.17, 0.09, 9, GRAPH, 0.05)
    k.cbox((0.10, 1.36, 0.80), (1.30, 0.70, 0.72))
    k.gauge((0.52, 1.61, 1.02), Y, 0.08, 1.0)
    # 運転室の床と張り出し
    k.box((-0.22, 0, 4.09), (3.10, 2.72, 0.12), GRAPH, n=1)
    k.box((-0.22, 0, 4.155), (3.06, 2.68, 0.03), IRON, grime=0.3)
    k.cbox((-0.22, 0, 4.10), (3.10, 2.72, 0.14))
    k.cleats((-1.66, 0, 4.172), Y, X, 1.9, 3, 0.22)
    cab(k)
    k.eye_ring((-1.80, 0.95, 4.09), -X)
    k.eye_ring((-1.80, -0.95, 4.09), -X)


def cab(k):
    """運転室: 窓は奥まり、桟と雨樋がある。中は無人で灯だけが点く"""
    x0, x1, w, z0, z1 = -0.95, 1.28, 1.08, 4.17, 6.35
    k.box(((x0 + x1) / 2, 0, z0 + 0.45), (x1 - x0, 2 * w, 0.90), TEAL, ch=0.02)
    k.box(((x0 + x1) / 2, 0, z1 - 0.10), (x1 - x0, 2 * w, 0.28), TEAL, ch=0.02)
    k.box(((x0 + x1) / 2, 0, (z0 + z1) / 2 + 0.32), (x1 - x0 - 0.16, 2 * w - 0.16, 1.05), LIT, tint=0.8)
    zz0, zz1 = z0 + 0.88, z1 - 0.22
    for x in (x0 + 0.05, (x0 + x1) / 2 - 0.05, x1 - 0.05):
        for s in (-1, 1):
            k.box((x, s * (w - 0.05), (zz0 + zz1) / 2), (0.10, 0.10, zz1 - zz0), TEAL)
    for y in (-0.36, 0.36):
        k.box((x1 - 0.05, y, (zz0 + zz1) / 2), (0.10, 0.08, zz1 - zz0), TEAL)
        k.box((x0 + 0.05, y, (zz0 + zz1) / 2), (0.10, 0.08, zz1 - zz0), TEAL)
    zm = zz0 + 0.62
    for s in (-1, 1):
        k.box(((x0 + x1) / 2, s * (w - 0.045), zm), (x1 - x0 - 0.1, 0.05, 0.05), BRASS)
        k.box((x0 + 0.045 if s < 0 else x1 - 0.045, 0, zm), (0.05, 2 * w - 0.1, 0.05), BRASS)
        k.box(((x0 + x1) / 2, s * (w + 0.02), zz0 - 0.01), (x1 - x0 + 0.06, 0.10, 0.05), GRAPH)
        k.studs((x0 + 0.1, s * w, z0 + 0.10), (x1 - 0.1, s * w, z0 + 0.10), Y * s, 0.24)
        k.studs((x0 + 0.1, s * w, z0 + 0.78), (x1 - 0.1, s * w, z0 + 0.78), Y * s, 0.24)
    k.studs((x1, -w + 0.1, z0 + 0.12), (x1, w - 0.1, z0 + 0.12), X, 0.24)
    # 屋根: 反った板と棟、煙抜き、警笛
    k.loft([[(x, y, z1 + 0.04 + 0.30 * (1 - (y / 1.24) ** 2) + t) for y, t in [(q, 0.0) for q in np.linspace(-1.24, 1.24, 7)] + [(q, -0.05) for q in np.linspace(1.24, -1.24, 7)]] for x in (x0 - 0.18, x1 + 0.26)], GRAPH, hard=20)
    k.box(((x0 + x1) / 2, 0, z1 + 0.14), (x1 - x0 - 0.02, 1.5, 0.26), TEAL)
    k.lathe((-0.45, 0.35, z1 + 0.28), Z, [(0, 0.13), (0.30, 0.13), (0.30, 0.22), (0.36, 0.20), (0.44, 0.04)], BRASS, 10, hard=40, caps=(False, True))
    k.lathe((0.35, -0.42, z1 + 0.42), X, [(0, 0.05), (0.40, 0.07), (0.62, 0.17), (0.62, 0.14), (0.45, 0.04)], BRASS, 10, hard=40)
    k.cyl((0.42, -0.42, z1 + 0.22), (0.42, -0.42, z1 + 0.42), 0.03, GRAPH, 6)
    k.chull([(x, y, z) for x in (x0, x1) for y in (-w, w) for z in (z0, z1 + 0.1)] + [(x, 0, z1 + 0.36) for x in (x0, x1)])
    # 正面の探照灯 = 目
    c = V3(x1 + 0.02, 0, z0 + 0.46)
    k.lathe(c, X, [(0, 0.22), (0.12, 0.24), (0.20, 0.42), (0.56, 0.44), (0.60, 0.47), (0.66, 0.47), (0.66, 0.40), (0.56, 0.39)], BRASS, 18, hard=35)
    k.lathe(c + X * 0.565, X, [(0, 0.40), (0.03, 0.36), (0.055, 0.20)], EYE, 18, hard=60, caps=(False, True))
    for a in (-0.18, 0.0, 0.18):
        k.beam(c + V3(0.655, a * 1.0, -math.sqrt(0.41 ** 2 - a * a)), c + V3(0.655, a, math.sqrt(0.41 ** 2 - a * a)), 0.018, 0.018, GRAPH, up=X, n=1)
    for s in (-1, 1):
        k.beam(c + V3(0.0, s * 0.5, 0), c + V3(0.42, s * 0.5, 0), 0.05, 0.12, GRAPH, n=1)
        k.cyl(c + V3(0.38, s * 0.42, 0), c + V3(0.38, s * 0.54, 0), 0.06, BRASS, 8)
    # 後ろの扉
    k.box((x0 - 0.02, 0.0, z0 + 0.95), (0.05, 0.72, 1.80), GRAPH)
    k.box((x0 - 0.045, 0.0, z0 + 0.62), (0.03, 0.56, 1.00), TEAL)
    k.box((x0 - 0.050, 0.0, z0 + 1.48), (0.02, 0.48, 0.50), LIT)
    k.pipe([(x0 - 0.05, 0.26, z0 + 0.95), (x0 - 0.12, 0.26, z0 + 0.95), (x0 - 0.12, 0.26, z0 + 1.10), (x0 - 0.05, 0.26, z0 + 1.10)], 0.014, BRASS, 5)


@mesh("Rail_Turret", ao=0.5)
def _(k):
    z = 4.17
    for s in (-1, 1):
        k.rail([(-1.72, s * 0.32, z), (-1.72, s * 1.30, z), (1.26, s * 1.30, z)], pitch=1.0)


# ================================================================ 腕木と爪
JL = 18.0


def jib_sec(x):
    """腕木の断面 (幅, 上端, 下端)"""
    w = np.interp(x, [0, 1.2, 5, 18], [0.70, 0.74, 0.92, 0.50])
    t = np.interp(x, [0, 1.2, 5, 11, 18], [0.26, 0.32, 0.55, 0.50, 0.26])
    b = np.interp(x, [0, 1.2, 5, 11, 18], [-0.26, -0.30, -0.50, -0.46, -0.24])
    return w, t, b


@mesh("Jib", ao=0.7, grime=lambda W: 0.22, remap={IRON: GRAPH})
def _(k):
    st = np.r_[0.0, 1.2, np.linspace(2.6, 17.4, 12)]
    c = [[], [], [], []]
    for x in st:
        w, t, b = jib_sec(x)
        for i, (s, z) in enumerate(((1, t), (-1, t), (-1, b), (1, b))):
            c[i].append(V3(x, s * w / 2, z))
    for i in range(4):                                           # 主材
        for a, b in ((0, 1), (1, 4), (4, 9), (9, 13)):
            k.beam(c[i][a], c[i][b], 0.11, 0.11, OCHRE, n=1, caps=(a == 0, b == 13), hard=True)
    for j in range(1, 14):                                       # 腹材: 斜材は交互
        q = [c[i][j] for i in range(4)]
        for a, b in ((0, 1), (2, 3), (0, 3), (1, 2)):
            k.beam(q[a], q[b], 0.06, 0.06, OCHRE, n=1, caps=(False, False))
        if j < 13:
            r = [c[i][j + 1] for i in range(4)]
            f = j % 2
            for a, b in ((0, 3), (1, 2), (3, 2)):
                k.beam(q[a] if f else q[b], r[b] if f else r[a], 0.055, 0.055, OCHRE, n=1, caps=(False, False))
        for s, i in ((1, 0), (-1, 1)):                           # 節の添え板
            if j < 13:
                p = c[i][j] + Y * s * 0.058 - Z * 0.05
                k.box(p, (0.30, 0.016, 0.22), GRAPH)
                k.stud(p + V3(0.09 * (-1) ** j, s * 0.008, 0.04), Y * s, 0.026)
    # 根元: 軸、胴板、尾の釣り合い錘
    k.cyl(-Y * 0.70, Y * 0.70, 0.20, BRASS, 12)
    for s in (-1, 1):
        k.prism([(-1.9, -0.30), (-0.2, -0.40), (0.2, -0.40), (1.3, -0.34), (1.3, 0.36), (0.3, 0.44), (-0.3, 0.44), (-1.9, 0.30)], 0.05, OCHRE, (0, s * 0.40, 0), X, Z, hard=True)
        k.lathe(Y * s * 0.42, Y * s, [(0, 0.36), (0.12, 0.34)], GRAPH, 14, hard=35, caps=(False, True))
        k.studs((-1.7, s * 0.425, 0.20), (1.1, s * 0.425, 0.28), Y * s, 0.28)
        k.studs((-1.7, s * 0.425, -0.20), (1.1, s * 0.425, -0.25), Y * s, 0.28)
    for x, z in ((-2.12, 0.0), (-1.84, 0.0)):
        k.box((x, 0, z), (0.26, 1.20, 0.92), GRAPH, ch=0.03)
    k.cyl((-1.98, -0.64, 0.24), (-1.98, 0.64, 0.24), 0.05, BRASS, 6)
    # 巻き胴と索: 胴から先端の滑車へ
    k.cyl((1.75, -0.30, 0.44), (1.75, 0.30, 0.44), 0.20, IRON, 12)
    for s in (-1, 1):
        k.lathe((1.75, s * 0.30, 0.44), Y * s, [(0, 0.32), (0.04, 0.32)], GRAPH, 14, hard=35)
        k.beam((1.75, s * 0.36, 0.44), (1.75, s * 0.36, -0.05), 0.14, 0.05, GRAPH, up=Y, n=1)
        k.pipe([(1.75, s * 0.10, 0.64), (6.2, s * 0.10, 0.755), (12.5, s * 0.09, 0.70), (17.6, s * 0.08, 0.54), (17.95, s * 0.08, 0.40)], 0.018, GRAPH, 4)
    for x in (6.2, 12.5):
        k.cyl((x, -0.2, 0.68), (x, 0.2, 0.68), 0.06, BRASS, 8)
        for s in (-1, 1):
            k.box((x, s * 0.20, 0.62), (0.10, 0.03, 0.22), GRAPH)
    # 上面の歩み板 (人が走れる幅)
    for i in range(6):
        a, b = 2.2 + i * 2.5, 2.2 + (i + 1) * 2.5 - 0.02
        (wa, ta, _b), (wb, tb, _b) = jib_sec(a), jib_sec(b)
        for s in (-1, 1):
            k.beam((a, s * 0.225, ta + 0.075), (b, s * 0.225, tb + 0.075), 0.22, 0.03, IRON, n=1, grime=0.3)
    for x in np.arange(2.5, 17.0, 0.5):
        t = jib_sec(x)[1]
        for s in (-1, 1):
            k.beam((x, s * 0.13, t + 0.092), (x, s * 0.32, t + 0.092), 0.035, 0.016, IRON, n=1, caps=(False, False))
    # 先端: 滑車とその頬板
    for s in (-1, 1):
        k.prism([(17.2, -0.24), (17.9, -0.36), (18.18, -0.30), (18.24, 0.05), (18.0, 0.42), (17.6, 0.44), (17.2, 0.26)], 0.05, GRAPH, (0, s * 0.27, 0), X, Z, hard=True)
        k.nut((18.0, s * 0.295, 0.12), Y * s, 0.07, BRASS)
        k.nut((18.0, s * 0.295, -0.22), Y * s, 0.05, BRASS)
    for y in (-0.09, 0.09):
        k.lathe((18.0, y - 0.05, 0.12), Y, [(0, 0.10), (0, 0.30), (0.03, 0.30), (0.05, 0.25), (0.07, 0.30), (0.10, 0.30), (0.10, 0.10)], BRASS, 14, hard=35, caps=(False, False))
    k.cyl((18.0, -0.28, 0.12), (18.0, 0.28, 0.12), 0.05, GRAPH, 8)
    k.lamp((17.35, 0.0, -0.30), -Z, 1.3)
    for x in (6.6, 11.2, 15.8):
        k.eye_ring((x, 0, jib_sec(x)[2] - 0.05), -Z, 0.18, 0.036, GRAPH, ref=Y)
        k.beam((x, -jib_sec(x)[0] / 2, jib_sec(x)[2]), (x, jib_sec(x)[0] / 2, jib_sec(x)[2]), 0.12, 0.05, OCHRE, n=1)
    for a, b in ((-0.4, 5.0), (5.0, 11.0), (11.0, 18.2)):
        k.chull([(x, s * jib_sec(max(x, 0))[0] / 2 * 1.1, z) for x in (a, b) for s in (-1, 1) for z in (jib_sec(max(x, 0))[1] + 0.08, jib_sec(max(x, 0))[2] - 0.05)])
    k.cbox((-1.35, 0, 0), (1.8, 1.0, 0.92))


@mesh("Claw", ao=0.7, grime=lambda W: 0.5, remap={BRASS: GRAPH})
def _(k):
    """原点 = 腕木の先の吊りピン。四本爪の掴み"""
    k.links((0, 0, 0.10), 3, 0.30, 0.035)
    k.box((0, 0, -1.02), (0.44, 0.30, 0.42), GRAPH, ch=0.03)
    for s in (-1, 1):
        k.lathe((0, s * 0.155, -1.02), Y * s, [(0, 0.27), (0.04, 0.27), (0.06, 0.12)], BRASS, 14, hard=35, caps=(False, True))
    k.cyl((0, 0, -1.2), (0, 0, -1.62), 0.09, BRASS, 8)
    k.lathe((0, 0, -1.90), Z, [(0, 0.22), (0.06, 0.40), (0.24, 0.40), (0.34, 0.20)], OCHRE, 14, hard=35)
    k.lathe((0, 0, -2.62), Z, [(0, 0.10), (0.08, 0.20), (0.62, 0.20), (0.72, 0.24)], GRAPH, 10, hard=35)
    k.lathe((0, 0, -2.58), Z, [(0, 0.24), (0.0, 0.30), (0.16, 0.30), (0.16, 0.24)], BRASS, 12, hard=35, caps=(False, False))
    for i in range(4):
        a = i * TAU / 4 + TAU / 8
        d, t = V3(math.cos(a), math.sin(a), 0), V3(-math.sin(a), math.cos(a), 0)
        # 爪: 根元のピンから外へ張り、内へ曲がって尖る
        C = [(0.34, -1.78, .20, .17), (0.78, -1.92, .26, .17), (1.12, -2.35, .28, .16), (1.16, -2.90, .24, .15), (0.90, -3.42, .18, .12), (0.52, -3.72, .05, .06)]
        rg = []
        for j, (r, z, h, w) in enumerate(C):
            q0, q1 = C[max(j - 1, 0)], C[min(j + 1, 5)]
            u = unit(V3(q1[0] - q0[0], 0, q1[1] - q0[1]))
            n = d * -u[2] + Z * u[0]
            rg.append([d * r + Z * z + n * h / 2 * p + t * w / 2 * q for p, q in ((-1, -1), (1, -1), (1, 1), (-1, 1))])
        k.loft(rg, OCHRE, hard=30)
        k.cyl(d * 0.36 - Z * 1.80 - t * 0.17, d * 0.36 - Z * 1.80 + t * 0.17, 0.08, GRAPH, 8)
        k.beam(d * 0.24 - Z * 2.50, d * 1.0 - Z * 2.42, 0.07, 0.10, GRAPH, n=1)
        k.cyl(d * 1.03 - Z * 2.42 - t * 0.13, d * 1.03 - Z * 2.42 + t * 0.13, 0.06, BRASS, 6)
        k.chull([p for g in rg[1:4] for p in g])
        k.chull([p for g in rg[3:] for p in g])
        for r, z in ((1.24, -2.45), (1.27, -2.80)):
            k.stud(d * r + Z * z, d, 0.035)
    k.torus((0, 0, -1.72), Z, 0.44, 0.035, GRAPH, 14, 5)
    k.cbox((0, 0, -1.75), (0.8, 0.8, 1.75))


# ================================================================ 蒸気砲
def cannon(k, s):
    """原点 = 俯仰の軸。砲口は +X"""
    k.cyl(-Y * s * 0.26, Y * s * 0.30, 0.17, GRAPH, 12)
    k.lathe(V3(-0.95, 0, 0), X, [(0, 0.10), (0.05, 0.20), (0.14, 0.29), (0.78, 0.30), (1.45, 0.27), (1.50, 0.20), (2.75, 0.155), (2.80, 0.21), (3.02, 0.23), (3.06, 0.20), (3.06, 0.115), (2.55, 0.10)], GRAPH, 14, hard=40)
    for x in (-0.62, 0.20, 0.46):
        k.lathe(V3(x, 0, 0), X, [(0, 0.28), (0, 0.325), (0.09, 0.325), (0.09, 0.28)], BRASS, 14, hard=35, caps=(False, False))
        k.box((x + 0.045, 0, -0.34), (0.09, 0.10, 0.08), BRASS)
    for x in (0.85, 1.20, 1.55):
        k.lathe(V3(x, 0, 0), X, [(0, 0.17), (0, 0.225), (0.05, 0.225), (0.05, 0.17)], BRASS, 12, hard=35, caps=(False, False))
    k.ringstuds((0.55, 0, 0), X, 0.245, 10, 0.022)
    # 上の駐退筒と蒸気管
    for y in (-0.13, 0.13):
        k.cyl((-0.55, y, 0.36), (0.75, y, 0.36), 0.065, GRAPH, 8, ch=0.012)
        k.cyl((0.75, y, 0.36), (1.80, y, 0.30), 0.028, BRASS, 6, caps=(False, False))
    k.box((1.80, 0, 0.24), (0.10, 0.40, 0.18), GRAPH)
    for x in (-0.40, 0.55):
        k.box((x, 0, 0.32), (0.09, 0.42, 0.12), GRAPH)
    k.gauge((-0.94, 0, 0.0), -X, 0.13, 0.8)
    k.hand((-0.60, -s * 0.36, -0.05), -Y * s, 0.13, OXIDE, 10, 3)
    k.hose([(-0.40, s * 0.02, -0.30), (-0.45, s * 0.06, -0.48), (-0.15, s * 0.05, -0.55), (0.12, 0, -0.32)], 0.045, GRAPH, BRASS, 3, 5)
    k.cbox((-0.10, 0, 0.05), (1.7, 0.62, 0.72))
    k.cbeam((0.7, 0, 0), (2.1, 0, 0), 0.40, 0.40)


mesh("Cannon_L", 1, ao=0.5, grime=lambda W: 0.3, remap={OXIDE: BRASS, IVORY: BRASS})(cannon)
mesh("Cannon_R", -1, ao=0.5, grime=lambda W: 0.3, remap={OXIDE: BRASS, IVORY: BRASS})(cannon)


# ================================================================ 脚 (基準形は 膝の軸 = X, 膝の出る側 = +Y。隅ごとに Z まわりへ回す)
def turn(c):
    d = V3(*CORNER[c], 0) / math.sqrt(2)
    R = np.column_stack([np.cross(d, Z), d, Z])
    return lambda P: P @ R.T


def hsec(w, h, z, lip=0.09, web=0.10):
    """H 形の断面。X 側の腹板が凹む"""
    a, b, i, t = w / 2, h / 2, w / 2 - web, h / 2 - lip
    return [(x, y, z) for x, y in ((-a, -b), (a, -b), (a, -t), (i, -t), (i, t), (a, t), (a, b), (-a, b), (-a, t), (-i, t), (-i, -t), (-a, -t))]


def leg_upper(k, c):
    k.lathe(V3(0, 0, 0), X, [(-1.02, 0.42), (-0.92, 0.72), (-0.55, 0.95), (-0.20, 1.03), (0.20, 1.03), (0.55, 0.95), (0.92, 0.72), (1.02, 0.42)], GRAPH, 14, hard=50)
    for x in (-0.24, 0.24):
        k.lathe(V3(x - 0.05, 0, 0), X, [(0, 1.0), (0, 1.06), (0.10, 1.06), (0.10, 1.0)], BRASS, 14, hard=35, caps=(False, False))
    st = [(-0.55, 1.05, 1.25), (-2.0, 1.28, 1.62), (-5.6, 1.18, 1.42), (-9.15, 1.02, 1.12)]
    k.loft([hsec(w, h, z) for z, w, h in st], TEAL, hard=True, grime=0.15)
    wh = lambda z: (np.interp(-z, [0.55, 2.0, 5.6, 9.15], [1.05, 1.28, 1.18, 1.02]), np.interp(-z, [0.55, 2.0, 5.6, 9.15], [1.25, 1.62, 1.42, 1.12]))  # noqa: E731
    # 上面 (膝側) は通路: 桟と縁
    n = 21
    for i in range(n):
        z = -1.65 - i * 0.36
        w, h = wh(z)
        k.beam((-w * 0.36, h / 2 + 0.012, z), (w * 0.36, h / 2 + 0.012, z), 0.05, 0.05, IRON, up=Y, n=1, grime=0.1)
    for s in (-1, 1):
        for a, b in (((-1.5), (-5.6)), ((-5.6), (-9.1))):
            (wa, ha), (wb, hb) = wh(a), wh(b)
            k.beam((s * (wa / 2 - 0.03), ha / 2 + 0.04, a), (s * (wb / 2 - 0.03), hb / 2 + 0.04, b), 0.05, 0.10, GRAPH, up=Y, n=1)
            for e in (-1, 1):
                k.studs((s * wa / 2, e * (ha / 2 - 0.045), a), (s * wb / 2, e * (hb / 2 - 0.045), b), X * s, 0.52, 0.026, ends=False)
        for z in (-2.0, -3.75, -5.5, -7.3, -9.0):                # 腹板の補剛材
            w, h = wh(z)
            k.box((s * (w / 2 - 0.05), 0, z), (0.10, h - 0.17, 0.05), GRAPH)
    # 当て板と点検口
    for z in (-3.75, -7.3):
        w, h = wh(z)
        k.loft([[(-w / 2 - .02, -h / 2 - .02, q), (w / 2 + .02, -h / 2 - .02, q), (w / 2 + .02, h / 2 + .02, q), (-w / 2 - .02, h / 2 + .02, q)] for q in (z - 0.15, z + 0.15)], GRAPH, hard=True)
    w, h = wh(-4.6)
    k.box((-w / 2 + 0.09, 0, -4.6), (0.05, 0.62, 0.80), GRAPH, ch=0.01)
    k.hand((-w / 2 + 0.0, 0, -4.6), -X, 0.12, OXIDE, 8, 3)
    # 膝を挟む頬板とピン
    for s in (-1, 1):
        k.strap(0.56, 0.86, 2.15, 0.15, GRAPH, s * 0.60, "X", 6, z0=-8.85, ch=0.015)
        k.ringstuds((s * 0.68, 0, -11.0), X * s, 0.72, 12, 0.03)
        k.studs((s * 0.68, -0.36, -8.8), (s * 0.68, 0.36, -8.8), X * s, 0.24, 0.03)
        k.cap(V3(s * 0.72, 0, -11.0), X * s, 0.42, BRASS, 0.16, 12)
    # 鎖の駆動: 股の小歯車から膝の大歯車へ
    x = 0.86
    k.gear((x, 0, -1.55), X, 0.36, 0.09, 9, GRAPH, 0.07, Y)
    k.gear((x, 0, -11.0), X, 0.58, 0.09, 14, BRASS, 0.07, Y)
    k.cyl((0.5, 0, -1.55), (0.96, 0, -1.55), 0.13, BRASS, 8)
    A = [(x, 0.36 * math.cos(a), -1.55 + 0.36 * math.sin(a)) for a in np.linspace(0.02, math.pi - 0.02, 5)]
    B = [(x, 0.58 * math.cos(a), -11.0 + 0.58 * math.sin(a)) for a in np.linspace(math.pi, TAU, 6)]
    k.chain(A + [(x, -0.55, -6.2)] + B + [(x, 0.40, -6.4)], 0.66, 0.16, 0.048, GRAPH, X)
    k.box((0.78, 0.47, -6.4), (0.14, 0.10, 0.30), BRASS)         # 張り駒
    # 反対側: 蒸気管と留め金
    for y, r, m in ((0.30, 0.065, BRASS), (0.12, 0.045, GRAPH), (-0.32, 0.05, GRAPH)):
        k.pipe([(-0.78, y * 0.7, -0.95), (-0.72, y, -1.5), (-0.64, y, -4.0) if y != 0.12 else (-0.66, -0.12, -3.6), (-0.60, y, -8.6), (-0.56, y * 0.8, -9.0)], r, m, 6)
    for z in (-2.4, -4.0 + 0.9, -6.4, -8.2):
        k.box((-0.64 - (z + 8.6) * 0.012, 0.0, z), (0.05, 0.86, 0.10), GRAPH)
    k.chull([p for z, w, h in (st[0], st[1], st[2]) for p in hsec(w, h, z)])
    k.chull([p for z, w, h in (st[2], st[3]) for p in hsec(w, h, z)])
    k.cbox((0, 0, -10.4), (1.5, 1.5, 2.6))
    k.cbox((0, 0, 0), (2.0, 1.5, 1.5))


def leg_lower(k, c):
    k.cyl(-X * 0.50, X * 0.50, 0.70, GRAPH, 14)
    k.lathe(-X * 0.12, X, [(0, 0.69), (0, 0.75), (0.24, 0.75), (0.24, 0.69)], BRASS, 14, hard=35, caps=(False, False))
    k.loft([[(sx * w / 2, sy * h / 2 + o, z) for sx, sy in ((-1, -1), (1, -1), (1, 1), (-1, 1))] for z, w, h, o in ((-0.35, 0.86, 1.00, 0), (-1.45, 0.92, 1.05, 0), (-1.95, 1.22, 1.36, 0), (-2.75, 1.22, 1.36, 0))], TEAL, hard=True)
    for s in (-1, 1):
        k.studs((s * 0.61, -0.55, -2.1), (s * 0.61, 0.55, -2.1), X * s, 0.22)
        k.studs((s * 0.61, -0.55, -2.62), (s * 0.61, 0.55, -2.62), X * s, 0.22)
        k.studs((-0.5, s * 0.68, -2.1), (0.5, s * 0.68, -2.1), Y * s, 0.25)
        k.studs((-0.5, s * 0.68, -2.62), (0.5, s * 0.68, -2.62), Y * s, 0.25)
    # 膝当て: 外側だけに付く曲げ板
    A = np.radians(np.linspace(-48, 62, 7))
    k.loft([[(x, r * math.cos(a), r * math.sin(a)) for x, r in ((-0.74, 1.02), (0.74, 1.02), (0.74, 1.09), (0.62, 1.12), (-0.62, 1.12), (-0.74, 1.09))] for a in A], OCHRE, hard=30, grime=0.3)
    for s in (-1, 1):
        for a in A[1::2]:
            k.stud((s * 0.55, 1.12 * math.cos(a), 1.12 * math.sin(a)), V3(0, math.cos(a), math.sin(a)), 0.034)
        k.beam((s * 0.36, 0.64, -0.55), (s * 0.36, 0.76, -1.55), 0.10, 0.30, GRAPH, up=Y, n=1)
    # 骨組み: 四本の柱と筋交い。中に蓄圧筒
    z0, z1 = -2.7, -8.7
    G = [(1, 1), (-1, 1), (-1, -1), (1, -1)]
    cr = lambda z, i: V3(G[i][0] * np.interp(-z, [2.7, 8.7], [0.50, 0.36]), G[i][1] * np.interp(-z, [2.7, 8.7], [0.58, 0.38]), z)  # noqa: E731
    zs = np.linspace(z0, z1, 6)
    for i in range(4):
        k.beam(cr(z0, i), cr(z1, i), 0.17, 0.17, TEAL, up=Y, n=2, hard=True, caps=(False, False))
        for j in range(5):
            a, b = i, (i + 1) % 4
            if i == 0:                                           # 外面は横桟 = 手掛かり
                for z in np.linspace(zs[j], zs[j + 1], 4)[:-1]:
                    k.cyl(cr(z, 0) + Y * 0.05, cr(z, 1) + Y * 0.05, 0.03, IRON, 4, caps=(False, False), hard=89)
                continue
            if j:
                k.beam(cr(zs[j], a), cr(zs[j], b), 0.08, 0.08, GRAPH, n=1, caps=(False, False))
            f = (i + j) % 2
            k.beam(cr(zs[j + f], a), cr(zs[j + 1 - f], b), 0.075, 0.06, GRAPH, n=1, caps=(False, False))
        for j in range(1, 5):
            p = cr(zs[j], i)
            k.box(p + V3(G[i][0] * 0.088, 0, 0), (0.018, 0.20, 0.34), GRAPH)
            k.stud(p + V3(G[i][0] * 0.098, 0, 0.09), X * G[i][0], 0.028)
    k.lathe((0, -0.02, -8.8), Z, [(0, 0.19), (0.35, 0.22), (5.4, 0.22), (5.7, 0.12), (6.1, 0.09)], GRAPH, 10, hard=40, caps=(False, False), grime=0.4)
    for z in (-4.1, -5.9, -7.7):
        k.lathe((0, -0.02, z), Z, [(0, 0.21), (0, 0.25), (0.12, 0.25), (0.12, 0.21)], BRASS, 10, hard=35, caps=(False, False))
    # 下の枠と緩衝筒
    k.loft([[(x, y, z) for x, y in rect(w, h, 0.12)] for z, w, h in ((-8.55, 0.98, 1.04), (-9.25, 1.02, 1.06), (-9.45, 0.86, 0.90))], TEAL, hard=True, moss=0.3)
    k.ringstuds((0, 0, -9.45), -Z, 0.37, 0 or 8, 0.03)
    for s in (-1, 1):
        k.studs((s * 0.50, -0.34, -8.9), (s * 0.50, 0.34, -8.9), X * s, 0.23)
        k.studs((-0.34, s * 0.525, -8.9), (0.34, s * 0.525, -8.9), Y * s, 0.23)
    k.lathe((0, 0, -9.4), -Z, [(0, 0.33), (1.10, 0.33), (1.10, 0.39), (1.28, 0.39), (1.30, 0.30)], GRAPH, 14, hard=35, caps=(False, True), moss=0.3)
    k.cyl((0, 0, -10.6), (0, 0, -11.7), 0.235, BRASS, 14, caps=(False, False), grime=0.3)
    for s in (-1, 1):                                            # 案内棒
        k.cyl((s * 0.52, 0, -9.0), (s * 0.52, 0, -11.55), 0.055, GRAPH, 6)
        k.box((s * 0.43, 0, -10.62), (0.34, 0.14, 0.16), GRAPH)
        k.box((s * 0.36, 0, -11.50), (0.46, 0.22, 0.20), GRAPH, ch=0.02)
        k.beam((s * 0.40, 0, -11.45), (s * 0.40, 0, -12.0), 0.16, 0.40, GRAPH, up=Y, n=1)
        k.lathe((s * 0.32, 0, -12.0), X * s, [(0, 0.27), (0.16, 0.27)], GRAPH, 12, hard=35)
        k.cap(V3(s * 0.49, 0, -12.0), X * s, 0.15, BRASS, n=8)
    k.lathe((0, 0, -11.75), Z, [(0, 0.30), (0.16, 0.30), (0.26, 0.24)], GRAPH, 12, hard=35)
    k.pipe([(0.30, -0.60, -2.6), (0.30, -0.66, -3.2), (0.26, -0.56, -5.6), (0.24, -0.48, -8.5)], 0.045, BRASS, 6)
    k.hose([(0.24, -0.50, -8.9), (0.26, -0.66, -9.3), (0.24, -0.55, -9.9), (0.20, -0.34, -10.2)], 0.045, GRAPH, BRASS, 2, 5)
    k.eye_ring((0, 0.68, -2.36), Y, 0.17, 0.034, OCHRE, ref=X)
    k.cbox((0, 0.1, -0.9), (1.0, 1.9, 2.6))
    k.cbox((0, 0, -2.3), (1.24, 1.38, 1.0))
    k.chull([cr(z, i) * V3(1.17, 1.17, 1) for z in (z0, z1) for i in range(4)])
    k.cbox((0, 0, -9.05), (1.02, 1.06, 0.9))
    k.cbox((0, 0, -10.75), (1.10, 0.66, 2.5))


def wet(k, c):
    return None


def foot(k):
    """足: 踝の球受け、八枚の肋、縁の厚い踏み板。z=-1.4 が接地面"""
    P = [(1.5 * math.cos(a), 1.5 * math.sin(a)) for a in np.arange(12) * TAU / 12 + TAU / 24]
    q = lambda s: [(x * s, y * s) for x, y in P]  # noqa: E731
    k.stack([(-1.30, q(0.90)), (-1.24, q(1.0)), (-0.98, q(1.0)), (-0.92, q(0.95)), (-0.86, q(0.66))], TEAL)
    k.lathe((0, 0, -0.90), Z, [(0, 0.74), (0.22, 0.60), (0.55, 0.46), (0.72, 0.46), (0.74, 0.38)], GRAPH, 12, hard=35)
    k.lathe((0, 0, 0), X, [(-0.30, 0.18), (-0.18, 0.30), (0.18, 0.30), (0.30, 0.18)], BRASS, 14, hard=50)
    for i in range(6):
        a = i * TAU / 6 + 0.02
        d = V3(math.cos(a), math.sin(a), 0)
        k.prism([(0.36, -0.90), (1.40, -0.92), (1.40, -0.80), (0.90, -0.62), (0.46, -0.24), (0.36, -0.24)], 0.07, GRAPH, (0, 0, 0), d, Z, hard=True)
        k.stud(d * 1.44 - Z * 1.10, d, 0.045)
    for i in range(6):                                           # 接地の歯
        a = i * TAU / 6 + TAU / 12
        d = V3(math.cos(a), math.sin(a), 0)
        t = np.cross(Z, d)
        k.box(d * 1.02 - Z * 1.34, (0.62, 0.42, 0.14), GRAPH, rot=np.column_stack([d, t, Z]))
        k.stud(d * 1.12 - Z * 0.90, Z, 0.055)
    k.box((0, 0, -1.34), (1.1, 1.1, 0.14), GRAPH)
    k.chull([(x, y, z) for x, y in P for z in (-1.4, -0.92)])
    k.chull([(0.75 * math.cos(a), 0.75 * math.sin(a), -0.92) for a in np.arange(8) * TAU / 8] + [(0.46 * math.cos(a), 0.46 * math.sin(a), 0.2) for a in np.arange(8) * TAU / 8])


for _c in CORNER:
    mesh("LegUpper_" + _c, _c, warp=turn(_c), ao=0.9, remap={IRON: GRAPH, OXIDE: BRASS})(leg_upper)
    mesh("LegLower_" + _c, _c, warp=turn(_c), ao=0.9, remap={IRON: GRAPH}, grime=lambda W: 0.2 + 0.6 * np.clip((-7.5 - W[:, 2]) / 3, 0, 1), moss=lambda W: 0.8 * np.clip((-8.6 - W[:, 2]) / 2, 0, 1))(leg_lower)
mesh("Foot", ao=0.7, remap={BRASS: GRAPH}, grime=lambda W: 0.7, moss=lambda W: 0.85)(foot)


# ================================================================ JSON
def device():
    P = E.P_
    q = "SM_Lockmaster_"
    p = [P("Hull", q + "Hull", None, (0, 0, HZ)),
         P("Turret", q + "Turret", "Hull", SLEW, "rotate", Z, -125, 125),
         P("Jib", q + "Jib", "Turret", BOOM, "rotate", -Y, -12, 25),
         P("Claw", q + "Claw", "Jib", (JL, 0, -0.22), "rotate", Y, -12, 25),
         P("CannonL", q + "Cannon_L", "Turret", CAN, "rotate", -Y, -42, 30),
         P("CannonR", q + "Cannon_R", "Turret", CAN * V3(1, -1, 1), "rotate", -Y, -42, 30),
         P("ValveL", q + "Valve_L", "Hull", (0, VY + WOFF, VZ), "rotate", Y, 0, 360),
         P("ValveR", q + "Valve_R", "Hull", (0, -VY - WOFF, VZ), "rotate", -Y, 0, 360),
         P("ValveT", q + "Valve_T", "Hull", TC + TN * WOFF, "rotate", TN, 0, 360),
         P("ValveCapL", q + "ValveCap_L", "Hull", (0, VY + 0.04, VZ + 1.42), "rotate", X, 0, 98),
         P("ValveCapR", q + "ValveCap_R", "Hull", (0, -VY - 0.04, VZ + 1.42), "rotate", -X, 0, 98),
         P("ValveCapT", q + "ValveCap_T", "Hull", TC + TU * 1.42 + TN * 0.04, "rotate", Y, 0, 108),
         P("Fittings", q + "Fittings", "Hull", (0, 0, 0)),
         P("CabGlow", q + "CabGlow", "Turret", (0, 0, 0)),
         P("LadderHull", q + "Ladder_Hull", "Hull", (0, 0, 0)),
         P("LadderTurret", q + "Ladder_Turret", "Turret", (-1.88, 0, 4.17)),
         P("RailDeck", q + "Rail_Deck", "Hull", (0, 0, 0)),
         P("RailTurret", q + "Rail_Turret", "Turret", (0, 0, 0))]
    legs = []
    for i, (c, (sx, sy)) in enumerate(CORNER.items()):
        m = V3(sx, sy, 1)
        p += [P("LegUpper" + c, q + "LegUpper_" + c, "Hull", HIP * m, "ik", V3(sy, -sx, 0) / math.sqrt(2) + 0.0, -150, 150),
              P("LegLower" + c, q + "LegLower_" + c, "LegUpper" + c, (0, 0, -UP), "ik", V3(sy, -sx, 0) / math.sqrt(2) + 0.0, -150, 150),
              P("Foot" + c, q + "Foot", "LegLower" + c, (0, 0, -LO), "ik", Y, -45, 45)]
        legs.append(dict(hip=HIP * m + Z * HZ, foot=FOOT * m + Z * SOLE, upper=UP, lower=LO, sole=SOLE, pole=V3(sx, sy, 0.45), group=i % 2 ^ (sx < 0), parent="Hull",
                         parts=["LegUpper" + c, "LegLower" + c, "Foot" + c]))
    W = lambda *a: V3(*a) + Z * HZ  # noqa: E731
    T = lambda *a: V3(*a) + SLEW + Z * HZ  # noqa: E731
    J = lambda *a: V3(*a) + BOOM + SLEW + Z * HZ  # noqa: E731
    pt = dict(center=("Hull", W(0, 0, 0.3)), eye=("Turret", T(1.95, 0, 4.63)))
    for i, (n, s) in enumerate((("L", 1), ("R", -1))):
        c = CAN * V3(1, s, 1)
        pt[f"cannon_{n}"] = ("Turret", T(*c))
        pt[f"muzzle_{i}"] = ("Cannon" + n, T(*(c + X * 2.11)))
    for i, (n, v) in enumerate((("L", V3(0, VY + WOFF, VZ)), ("R", V3(0, -VY - WOFF, VZ)), ("T", TC + TN * WOFF))):
        pt[f"valve_{i}"] = ("Valve" + n, W(*v))
    pt["jib_tip"] = ("Jib", J(JL, 0, 0))
    pt["claw"] = ("Claw", J(JL, 0, -2.9))
    pt["smoke"] = ("Hull", W(STACK[0], 0, 12.05))
    pt["whistle"] = ("Hull", W(-2.08, 0, 4.75))
    DECK = [("Hull", (5.3, -0.92, D)), ("Hull", (3.9, 2.6, D)), ("Hull", (3.6, -2.4, D)), ("Hull", (-1.2, 2.6, D)), ("Hull", (-1.2, -2.6, D)), ("Hull", (-5.0, 2.2, D)), ("Hull", (-5.0, -2.2, D)),
            ("Hull", (-1.9, 4.85, GF)), ("Hull", (1.9, -4.85, GF)), ("Hull", (STACK[0] + 0.85, 0, NEST)), ("Turret", (-1.35, 0.7, 4.17))]
    for i, (h, v) in enumerate(DECK):
        pt[f"deck_{i}"] = (h, (W if h == "Hull" else T)(*v))
    R = [("Hull", (5.88, 0.45, -0.55)), ("Hull", (3.25, 3.48, 0.55)), ("Hull", (3.25, -3.48, 0.55)), ("Hull", (-3.25, 3.48, 0.55)), ("Hull", (-3.25, -3.48, 0.55)), ("Hull", (-5.88, 0, D - 0.62)),
         ("Hull", (STACK[0] + 1.3, 0, NEST + 1.1)), ("Hull", (STACK[0], 0, 11.2)),
         ("Turret", (-2.06, 0.95, 4.09)), ("Turret", (-2.06, -0.95, 4.09)), ("Turret", (0.2, 0, 6.7)),
         ("Jib", (6.6, 0, -0.78)), ("Jib", (11.2, 0, -0.74)), ("Jib", (15.8, 0, -0.6)), ("Claw", (0, 0, -1.72))]
    n = dict(Hull=0, Turret=0, Jib=0, Claw=0)
    for h, v in R:
        w = dict(Hull=W, Turret=T, Jib=J, Claw=lambda *a: J(JL + a[0], a[1], a[2] - 0.22))[h](*v)
        pt["hook_" + ("" if h == "Hull" else h.lower() + "_") + str(n[h])] = (h, w)
        n[h] += 1
    return dict(ja="水門番", origin="ground under the hull centre", parts=p, legs=legs, points=pt,
                weak=[("ValveL", (0, 0, 0), 0.95), ("ValveR", (0, 0, 0), 0.95), ("ValveT", (0, 0, 0), 0.95)])


def write_all(info):
    keep = E.BUILD.copy()
    old = (DATA / "kit" / "gen_enemies.json").read_text()        # 雑魚の目録には触らない
    E.write_devices({"LOCKMASTER": device()}, {})
    (DATA / "kit" / "gen_enemies.json").write_text(old, encoding="utf-8")
    E.BUILD.update(keep)
    J = json.loads((DATA / "enemies" / "LOCKMASTER.json").read_text())
    K = {}
    for p in J["parts"]:
        if p["mesh"] in K or p["mesh"] not in info:
            continue
        own = {n: v["p"] for n, v in J["points_local"].items() if v["part"] == p["name"]}
        fl = ["Climb"] if any(s in p["name"] for s in ("Ladder", "Rail", "Leg")) else ["Enemy", "NoWallRun"] if p["name"].startswith("Valve") else []
        K[p["mesh"]] = dict(wall="Metal", floor="Metal", flags=fl, hooks=[v for n, v in own.items() if n.startswith("hook")], perch=[v for n, v in own.items() if n.startswith("deck")],
                            tris=info[p["mesh"]]["tris"], size=info[p["mesh"]]["size_cm"])
    write_json("kit/gen_boss.json", K)
    return J


# ================================================================ 組み立てと書き出し
SPLIT = {"Hull": ("Fittings", {OXIDE, OCHRE, IVORY, LAMP}), "Turret": ("CabGlow", {OCHRE, IVORY, LIT, EYE})}


def split(ob, name, take):
    """材質で 2 つに分ける (描画 1 回あたり 4 材質まで)。陰は分ける前に焼いてあるので継ぎ目は出ない"""
    n = ob.copy()
    n.data = ob.data.copy()
    n.name = n.data.name = name
    link(n)
    for o, keep in ((ob, lambda m: m not in take), (n, lambda m: m in take)):
        me = o.data
        names = [m.name for m in me.materials]
        bm = bmesh.new()
        bm.from_mesh(me)
        bmesh.ops.delete(bm, geom=[f for f in bm.faces if not keep(names[f.material_index])], context="FACES")
        left = [i for i, m in enumerate(names) if keep(m)]
        for f in bm.faces:
            f.material_index = left.index(f.material_index)
        bm.to_mesh(me)
        bm.free()
        mats = [me.materials[i] for i in left]
        idx = np.empty(len(me.polygons), np.int32)
        me.polygons.foreach_get("material_index", idx)
        me.materials.clear()
        for m in mats:
            me.materials.append(m)
        me.polygons.foreach_set("material_index", idx)
    return n


def build_all(only=(), rays=20):
    """{メッシュ名: (物体, 当たりの凸包)}"""
    R = {}
    for n, fn in BUILD.items():
        short = n[len("SM_Lockmaster_"):]
        extra = SPLIT.get(short)
        if only and not any(o in short or (extra and o in extra[0]) for o in only):
            continue
        k, ob = fn(rays)
        R[n] = (ob, k.hulls())
        if extra:
            q = "SM_Lockmaster_" + extra[0]
            R[q] = (split(ob, q, extra[1]), [])
    return R


def pose(J, obs, root, motion=None, drop=0.0, feet=None):
    """JSON だけから姿勢を組む (数値の検算を兼ねる)。脚の向きは TWEnemyLegs.cpp と同じ: 膝の軸 = 下向き x pole"""
    motion, feet, W = motion or {}, feet or {}, {}
    look = lambda f, s: Matrix((f, s, f.cross(s))).transposed()  # noqa: E731
    leg = {n: (l, j, i) for i, l in enumerate(J["legs"]) for j, n in enumerate(l["parts"])}
    R3 = root.to_3x3()
    for p in J["parts"]:
        n = p["name"]
        M = (W[p["parent"]] if p["parent"] else root @ Matrix.Translation((0, 0, -drop))) @ Matrix.Translation(E.ub(p["attach"]))
        if n in leg:
            l, j, i = leg[n]
            pole = E.ub([c * 100 for c in l["pole"]])
            if j == 0:
                H, T, U, L = M.translation.copy(), root @ E.ub(l["foot"]) + Vector(feet.get(i, (0, 0, 0))), l["upper"] / 100, l["lower"] / 100
                r = min((T - H).length, (U + L) * 0.999)
                d = (T - H).normalized()
                q = R3 @ pole
                q = (q - d * q.dot(d)).normalized()
                al = (U * U - L * L + r * r) / (2 * r)
                l["_k"] = (H, H + d * al + q * math.sqrt(max(U * U - al * al, 0)), H + d * r, (T - H).cross(R3 @ pole).normalized())
            H, K, A, S = l["_k"]
            if j < 2:
                rest = look(Vector((0, 0, -1)), Vector((0, 0, -1)).cross(pole).normalized())
                f = ((K - H) if j == 0 else (A - K)).normalized()
                M = (look(f, S) @ rest.inverted()).to_4x4()
                M.translation = H if j == 0 else K
            else:
                M = R3.to_4x4()
                M.translation = A
        elif n in motion and p["motion"]:
            a = p["motion"]["axis"]
            M = M @ Matrix.Rotation(math.radians(motion[n]), 4, Vector((-a[0], a[1], -a[2])))
        W[n] = M
        if p["mesh"] in obs:
            o = bpy.data.objects.new("I_" + n, obs[p["mesh"]].data)
            link(o)
            o.matrix_world = M
    return W


# ================================================================ 撮影: 30 m 幅の船だまりに立たせ、12 m の家と並べる
def town():
    kit = Big("Canal", 2.0)
    mat = dict(q="MI_StoneAshlar", c="MI_Cobble", f="MI_Flagstone", t="MI_StoneTrim")
    E.TILE.update(StoneAshlar=4.0, Cobble=2.0, Flagstone=3.0, StoneTrim=2.0)
    for s in (-1, 1):
        kit.box((0, s * 40, -4.0), (160, 45, 8), mat["c"])                    # 街路
        kit.box((0, s * 16.25, -5.75), (160, 2.5, 4.5), mat["f"])             # 岸
        kit.box((0, s * 17.52, -2.0), (160, 0.10, 4.0), mat["q"])
        kit.box((0, s * 14.98, -5.6), (160, 0.10, 4.3), mat["q"])
        kit.box((0, s * 17.65, 0.05), (160, 0.45, 0.30), mat["t"])
        kit.box((0, s * 15.1, -3.45), (160, 0.40, 0.22), mat["t"])
    kit.build(6)
    w = flat_mat("MI_Water", (0.020, 0.034, 0.028), 0.07)
    g = G.__new__(G)
    g.mat, g.t = w, w.node_tree
    b = next(n for n in g.t.nodes if n.type == "BSDF_PRINCIPLED")
    g.put(b.inputs["Normal"], g.bump(g.noise(g.pos(1.0), 1.4, 3.0, 0.55), 0.035, 1.0))
    me = bpy.data.meshes.new("Water")
    me.from_pydata([(-80, -15, -5), (80, -15, -5), (80, 15, -5), (-80, 15, -5)], [], [(0, 1, 2, 3)])
    me.materials.append(w)
    link(bpy.data.objects.new("Water", me))
    cache = {}

    def put(n, x, y, yaw, z=0.0):
        if n not in cache:
            old = set(bpy.data.objects)
            bpy.ops.import_scene.fbx(filepath=str(MESH / f"{n}.fbx"))
            new = [o for o in bpy.data.objects if o not in old]
            cache[n] = next(o for o in new if o.type == "MESH" and not o.name.startswith("UCX"))
            for o in new:
                if o is not cache[n]:
                    bpy.data.objects.remove(o)
            for sl in cache[n].material_slots:
                m, q = sl.material, sl.material.name.split(".")[0]
                if not m.get("kit"):
                    m.name = "OLD_" + q
                    sl.material = E.kit_mat(q)
                    sl.material["kit"] = 1
            bpy.context.view_layer.update()
            cache[n]["B"] = [c for r in cache[n].matrix_world for c in r]
            cache[n].location = (0, 0, -500)
        o = bpy.data.objects.new(n + "_i", cache[n].data)
        link(o)
        q = cache[n]["B"]
        o.matrix_world = E.at(x, y, yaw, z) @ Matrix([q[i:i + 4] for i in range(0, 16, 4)])
    x = -30.0
    for n, w in (("J", 7.5), ("B", 8.5), ("A", 7.0), ("F", 6.5), ("D", 9.5), ("E", 11.0), ("G", 10.0), ("A", 7.0)):
        put("SM_House_" + n, x + w / 2, 27.0, -90)
        x += w + 0.3
    x = 6.0
    for n, w in (("C", 6.0), ("K", 9.0), ("H", 12.0), ("F", 6.5)):
        put("SM_House_" + n, x + w / 2, -27.0, 90)
        x += w + 0.3
    for x in (-24, -8, 8, 24):
        put("SM_LampPost", x, 18.6, 0)
        put("SM_LampPost", x + 5, -18.6, 0)
    put("SM_Boat", -13, -11.5, 12, -5.0)


VIEW = {                                       # 名前: (座標系, 位置, 注視点, 焦点距離, 姿勢)
    "street": ("world", (-33, -20.5, 1.65), (1, 1, 8.0), 24, "fight"),
    "roof": ("world", (-21, -25, 13.5), (3, 2, 8.5), 26, "fight"),
    "quay": ("world", (-13.5, -16.2, -1.85), (0, 0, 8.5), 20, "fight"),
    "deck": ("Hull", (-5.3, 2.5, D + 1.65), (3.2, -1.6, D + 1.3), 20, "deck"),
    "bow": ("Hull", (5.55, 1.2, D + 1.65), (-3.5, -0.6, D + 1.9), 20, "deck"),
    "valve": ("Hull", (2.1, -4.95, GF + 1.65), (-0.6, -3.9, -0.4), 20, "deck"),
    "top": ("Hull", (-3.2, 3.55, D + 1.65), (-4.9, 0, D + 1.6), 20, "deck"),
    "nest": ("Hull", (STACK[0] + 0.2, -0.95, NEST + 1.65), (7.5, 2.5, 0), 20, "deck"),
    "knee": ("LegUpperFR", (-2.2, -5.2, -9.4), (0, 0, -10.6), 28, "deck"),
    "back": ("Hull", (0.05, 1.35, D + 1.65), (-1.7, -0.15, D + 1.35), 22, "deck"),
    "stern": ("Hull", (-10.5, 5.2, 0.4), (-3.5, 0.4, 0.3), 24, "fight"),
    "gallery": ("Hull", (2.55, 4.95, GF + 1.65), (0.2, 3.7, -0.75), 20, "deck"),
    "hip": ("Hull", (2.2, -5.0, GF + 1.65), (4.9, -2.9, -0.3), 22, "fight"),
    "cab": ("Turret", (6.5, 2.6, 5.2), (0.4, 0.2, 4.6), 28, "fight"),
    "kneel": ("world", (-33, -20.5, 1.65), (0, 0, 3.5), 24, "kneel"),
}
POSE = {
    "fight": (dict(Turret=24, Jib=9, Claw=9, CannonL=4, CannonR=-6, ValveCapL=0, ValveCapR=96, ValveCapT=0), 0.0),
    "deck": (dict(Turret=-14, Jib=5, Claw=5, CannonL=2, CannonR=8, ValveCapR=98, ValveCapT=108, ValveCapL=0), 0.0),
    "kneel": (dict(Turret=-35, Jib=-3, Claw=-3, CannonL=-20, CannonR=-25, ValveCapR=98, ValveCapT=0), 7.2),
}


def shots(J, obs, views, res, spp):
    world_sky(18, 220.7, 0.22, 1.0)
    for o in obs.values():                                       # 灯だけは発光に差し替える
        for sl in o.material_slots:
            if sl.material.name in (LAMP, LIT):
                sl.material = flat_mat("GLOW_" + sl.material.name, (1.0, 0.50, 0.16), 0.4, 0, 2.0 if sl.material.name == LAMP else 0.7)
    bpy.context.scene.view_settings.exposure = -0.3
    town()
    base = set(bpy.data.objects)
    for o in obs.values():
        o.hide_render = True
        o.location = (0, 0, -600)
    root = E.at(0, 0, 204, -7.0)
    last, W = None, None
    for v in views:
        space, p, q, lens, ps = VIEW[v]
        if ps != last:
            for o in [o for o in bpy.data.objects if o not in base]:
                bpy.data.objects.remove(o)
            W, last = pose(J, obs, root, *POSE[ps]), ps
            bpy.context.view_layer.update()
        M = W.get(space, Matrix())
        camera(M @ Vector(p), M @ Vector(q), lens, clip=(0.05, 900))
        print(render(PREVIEW / f"{v}.png", spp, res), flush=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--only", default="")
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--views", default="street,roof,deck,bow")
    ap.add_argument("--res", default="1100x700")
    ap.add_argument("--spp", type=int, default=16)
    a = ap.parse_args()
    reset(5)
    only = [q for q in a.only.split(",") if q]
    if a.check:
        for p in dict.fromkeys(p["mesh"] for p in device()["parts"]):
            r = reimport_check(p)
            print(p, r[0]["size_m"], "uv", r[0]["uv"], "col", r[0]["vcol"], "ucx", len(r) - 1, r[0]["slots"], flush=True)
        return
    R = build_all(only, 8 if a.preview else 20)
    info = {}
    for n, (ob, hulls) in R.items():
        nm, dg = check_solid(ob)
        print(f"{n:28s} tris {tris(ob):5d} slots {len(ob.data.materials)} hulls {len(hulls):2d} nonmanifold {nm} degenerate {dg}", flush=True)
        if not a.preview:
            cs = [ucx_hull(n, q, j) for j, q in enumerate(hulls)]
            info[n] = export_fbx(ob, n, cs)
            for c in cs:
                bpy.data.objects.remove(c)
    if only:
        return
    parts = [p["mesh"] for p in device()["parts"]]
    print("LOCKMASTER total tris", sum(tris(R[m][0]) for m in parts), "parts", len(parts), "slots", sum(len(R[m][0].data.materials) for m in parts), flush=True)
    J = write_all(info) if not a.preview else json.loads((DATA / "enemies" / "LOCKMASTER.json").read_text())
    if a.preview:
        shots(J, {n: o for n, (o, _h) in R.items()}, a.views.split(","), tuple(map(int, a.res.split("x"))), a.spp)


if __name__ == "__main__":
    main()
