#!/usr/bin/env python
"""敵 3 種の部品メッシュ: DRONE 見張り番 / SENTINEL 歩哨番 / CRAWLER 這い番

  python gen_enemies.py                  全部品を組み、敵ごとに 1 枚のアトラスへ焼いて書き出す
  python gen_enemies.py --only DRONE     敵 ID またはメッシュ名で絞る (焼きは敵 1 体が単位)
  python gen_enemies.py --no-bake        焼き済みの T_<敵>_* を使い、メッシュと JSON だけを書き出す
  python gen_enemies.py --preview        書き出さずに撮影だけ (立ち・移動・攻撃)。--source で焼く前の材質のまま撮る
  python gen_enemies.py --check          書き出した FBX を読み直して寸法・材質を確かめる

部品の原点 = 上側の関節。脚は静止姿勢で -Z へ伸び、次の関節までの長さは JSON の upper / lower と一致する。
脚メッシュの +X は常に胴体の前方。姿勢は Z = -(膝 - 股), X ≒ 胴体前方 で決まる。
腕の前腕と砲身は静止姿勢で +X (そのまま照準方向)。

材質は 1 体 1 枚: MI_Drone / MI_Sentinel / MI_Crawler。発光する MI_Core_Glow と MI_Eye_Glow だけを別スロットに残す。
左右で対になる部品は左を組んで鏡写しにし、アトラスも共有する。どの方向からも見えない面は書き出す前に落とす。
"""
import argparse
import json
import math
import re
import sys
import zlib
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from twlib import *  # noqa: F401,F403,E402
from twlib.export import write_json  # noqa: E402
import bmesh  # noqa: E402
import bpy  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Quaternion, Vector  # noqa: E402
from mathutils.bvhtree import BVHTree  # noqa: E402

IRON, RUST, BRASS, COPPER = "MI_IronForged", "MI_IronRust", "MI_BrassAged", "MI_CopperPatina"
TEAL, OXIDE, OCHRE, GRAPH = ("MI_SteelPaint_" + c for c in ("Teal", "Oxide", "Ochre", "Graphite"))
LEATHER, OAK, ROPE = "MI_LeatherWorn", "MI_TimberOak", "MI_RopeHemp"
CORE, EYE = "MI_Core_Glow", "MI_Eye_Glow"
TILE = dict(TimberOak=2.0, IronForged=1.0, IronRust=1.0, SteelPaint=1.5, BrassAged=1.0, RopeHemp=0.2, LeatherWorn=0.4, CopperPatina=2.0,
            Cobble=2.0, StoneAshlar=4.0, CanvasCloth=1.0)
X, Y, Z = np.eye(3)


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

    def __init__(self, name, ao=0.8, moss=None, grime=None, ground=True):
        self.name, self.ao = name, ao
        self.rng = np.random.default_rng(zlib.crc32(name.encode()))
        self.v, self.f, self.m, self.uv, self.raw, self.lid = [], [], [], [], [], 0
        self.g, self.b, self.a = [], [], []
        self.nv = 0
        self.mats, self.ends, self.col = [], [], []
        self.moss_fn, self.grime_fn, self.ground = moss, grime, ground

    def loft(self, rings, mat, closed=False, caps=(True, True), grime=0.0, moss=0.0, tint=None, was=0):
        """断面の列を面でつなぐ。closed=True で輪にする。U=進行方向, V=断面の周方向。
        was = 角数を減らす前の頂点数。乱数の消費量をそろえ、ほかの部材の色むらと模様の位置を変えない"""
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

        self.lid += 1
        lid = self.lid

        def uvp(a, b, cap=0):
            self.raw.append((a + cap * 50.0, b + lid * 20.0))         # アトラス用: 実寸のまま、島ごとに離しておく
            return (a / tile + off[0], b / tile + off[1])

        b0 = self.nv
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
                e1 = unit(R[1] - R[0])
                nn = unit(np.cross(R[1] - R[0], R[n // 2] - R[0]))
                e2 = np.cross(nn, e1)
                idx = range(n) if side else range(n - 1, -1, -1)
                self.f.append(tuple(b0 + i * n + j for j in idx))
                self.uv += [uvp((R[j] - R[0]) @ e1, (R[j] - R[0]) @ e2, 1 + side) for j in idx]
                self.m.append(mi)
            self.ends.append((b0 + np.arange(n), b0 + n + np.arange(n)))
            self.ends.append((b0 + (m - 1) * n + np.arange(n), b0 + (m - 2) * n + np.arange(n)))
        k = m * n
        W = self.v[-1]
        gg = np.full(k, float(grime)) + (self.grime_fn(W) if self.grime_fn else 0)
        bb = np.full(k, float(moss)) + (self.moss_fn(W) if self.moss_fn else 0)
        draw = lambda a, b: np.resize(self.rng.uniform(a, b, was or k), k)
        self.g.append(np.clip(gg * draw(0.75, 1.25), 0, 1))
        self.b.append(np.clip(bb * draw(0.6, 1.3), 0, 1))
        self.a.append(np.full(k, self.rng.uniform(0.3, 1.0) if tint is None else tint))
        self.nv += k
        return self

    def beam(self, p0, p1, w, h, mat, ch=0.0, up=Z, n=None, sag=0.0, taper=1.0, jit=0.0, bow=0.0, **k):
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
        return self.loft(r, mat, **k)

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


    def rivet(self, p, N, r=0.012, mat=IRON, **k):
        """丸頭の鋲。6 枚の三角を丸く陰影づけする"""
        F = frame(N)
        p = np.asarray(p, float) - F[:, 0] * r * 0.1
        C = circ(r, 6, self.rng.random())
        self.fan(p + np.outer(C[:, 0], F[:, 1]) + np.outer(C[:, 1], F[:, 2]), p + F[:, 0] * r * 0.72, mat, **k)
        return self

    def fan(self, ring, tip, mat, grime=0.0, moss=0.0):
        raise NotImplementedError

    def rivets(self, p0, p1, n, N, r=0.012, mat=IRON, **k):
        for t in ((np.arange(n) + 0.5) / n if n > 1 else [0.5]):
            self.rivet(np.asarray(p0, float) * (1 - t) + np.asarray(p1, float) * t, N, r, mat, **k)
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

# 描画回数を抑えるため、部品ごとに材質スロットをまとめる
DARK = {IRON: GRAPH, LEATHER: GRAPH, RUST: GRAPH}
DARK2 = {**DARK, COPPER: BRASS, OCHRE: BRASS}
DARK3 = {**DARK, COPPER: BRASS, TEAL: GRAPH}


class Part(Kit):
    """敵の部品 1 つ。hard = 折れ目を立てる角度 (True は 28 度)。細い管と輪は角数を減らし、陰影だけ丸くする"""

    def __init__(self, name, ao=0.22, scale=1.0, warp=None, remap=None, **k):
        super().__init__(name, ao, ground=False, **k)
        self.hard, self.scale, self.warp, self.remap = [], scale, warp, remap or {}

    def tf(self, P):
        """部品全体の変形と倍率"""
        P = np.asarray(P, float)
        return (self.warp(P) if self.warp else P) * self.scale

    def loft(self, rings, mat, hard=False, **k):
        a = len(self.f)
        super().loft(self.tf(rings), self.remap.get(mat, mat), **k)
        self.hard += [28 if hard is True else hard or 50] * (len(self.f) - a)
        return self

    def fan(self, ring, tip, mat, **k):
        """縁の輪と頂点 1 つの低い円錐。loft と同じだけ乱数を使う"""
        R, c = np.asarray(ring, float), np.asarray(tip, float)
        n = len(R)
        a, b = len(self.f), len(self.uv)
        self.loft([R, R], mat, caps=(False, False), was=10, **k)
        e1 = unit(R[0] - R.mean(0))
        e2 = np.cross(unit(c - R.mean(0)), e1)
        q = [((p - R.mean(0)) @ e1, (p - R.mean(0)) @ e2) for p in (*R, c)]
        T = TILE.get(self.mats[self.m[-1]][3:].split("_")[0], 1.0)
        o = np.array(self.uv[b]) if self.uv[b:] else np.zeros(2)
        b0, lid = self.nv - 2 * n, self.lid
        del self.f[a:], self.m[a + n:], self.uv[b:], self.raw[b:], self.hard[a + n:]
        self.v[-1] = np.vstack([self.tf(R), self.tf(c[None])])
        for g in (self.g, self.b, self.a):
            g[-1] = g[-1][:n + 1]
        self.nv = b0 + n + 1
        self.ends = self.ends[:-2]
        for i in range(n):
            j = (i + 1) % n
            self.f.append((b0 + i, b0 + j, b0 + n))
            for s in (i, j, n):
                self.uv.append((q[s][0] / T + o[0], q[s][1] / T + o[1]))
                self.raw.append((q[s][0], q[s][1] + lid * 20.0))
        self.hard[a:] = [80] * n
        return self

    def twist(self, m, flip):
        """直前の loft (m 段) の四角を三角に割る。flip = 逆の対角線を使う辺。ねじれた薄板の表裏が突き抜けないようにする"""
        n = len(flip)
        a, b = len(self.f) - 2 - m * n, len(self.uv) - 2 * n - 4 * m * n
        F, U, R, H = self.f[a:a + m * n], self.uv[b:b + 4 * m * n], self.raw[b:b + 4 * m * n], self.hard[a:a + m * n]
        cut_ = [((1, 2, 3), (1, 3, 0)) if flip[i % n] else ((0, 1, 2), (0, 2, 3)) for i in range(m * n)]
        self.f[a:a + m * n] = [tuple(f[c] for c in q) for f, qs in zip(F, cut_) for q in qs]
        for L, S in ((self.uv, U), (self.raw, R)):
            L[b:b + 4 * m * n] = [S[4 * i + c] for i, qs in enumerate(cut_) for q in qs for c in q]
        self.m[a:a + m * n] = np.repeat(self.m[a:a + m * n], 2).tolist()
        self.hard[a:a + m * n] = np.repeat(H, 2).tolist()
        return self

    def beam(self, p0, p1, w, h, mat, ch=0.0, **k):
        return super().beam(p0, p1, w, h, mat, ch if min(w, h) > 0.024 else 0, **k)       # 細い材は面取りを省く

    def box(self, c, s, mat, ch=0.0, rot=None, n=1, **k):
        return super().box(c, s, mat, ch if sorted(s)[0] > 0.024 else 0, rot, n, **k)

    def pipe(self, path, r, mat, n=6, closed=False, **k):
        return super().pipe(path, r, mat, n, closed, **{"hard": 75, **k})

    def torus(self, O, N, R, r, mat, n=14, sec=5, **k):
        F, A = frame(N), np.arange(n) * TAU / n
        return self.pipe([np.asarray(O, float) + F[:, 1] * R * math.cos(a) + F[:, 2] * R * math.sin(a) for a in A], r, mat, sec, True, **k)

    def nut(self, p, N, r=0.018, mat=IRON):
        """六角ナット (座は母材に埋まる)"""
        F = frame(N)
        p, C = np.asarray(p, float) - F[:, 0] * r * 0.15, circ(1, 6, self.rng.random())
        self.loft([p + F[:, 0] * h + np.outer(C[:, 0] * q, F[:, 1]) + np.outer(C[:, 1] * q, F[:, 2]) for h, q in ((0, r * 1.12), (r * 1.15, r))], mat, caps=(False, True), hard=True)
        self.ends = self.ends[:-2]
        return self

    def strap(self, r0, r1, L, t, mat, at=0.0, axis="Y", n=6, o0=0.0, o1=0.0, ch=0.004, z0=0.0, **k):
        """2 つの軸穴を結ぶ頬板。原点から -Z へ L。axis=軸の向き, at=軸方向の位置, o0/o1=横ずれ"""
        a = math.asin((r0 - r1) / L)
        P = [(o0 + r0 * math.cos(q), z0 + r0 * math.sin(q)) for q in np.linspace(-a, math.pi + a, n + 1)]
        P += [(o1 + r1 * math.cos(q), z0 - L + r1 * math.sin(q)) for q in np.linspace(math.pi + a, TAU - a, n + 1)]
        U = X if axis == "Y" else Y
        N = Y if axis == "Y" else X
        return self.prism(P, t, mat, N * at, U, Z, ch, **k)

    def band(self, P, z, w, t, mat, ins=0.004, **k):
        """水平断面 P (XY) を巻く帯金"""
        A, B = inset(P, ins), inset(P, -t)
        rg = [[(*a, z - w / 2), (*b, z - w / 2), (*b, z + w / 2), (*a, z + w / 2)] for a, b in zip(A, B)]
        return self.loft(rg, mat, closed=True, hard=True, **k)

    def stack(self, secs, mat, **k):
        """水平断面 [(z, P)] を積んだ胴。P は XY 多角形"""
        return self.loft([[(x, y, z) for x, y in P] for z, P in secs], mat, hard=True, **k)

    def gun(self, O, N, prof, mat, n=16, **k):
        """外形から口元を回って内径の底まで続く回転体"""
        return self.lathe(O, N, prof, mat, n, **k)

    def cap(self, p, N, r, mat=BRASS, h=None, n=10):
        """軸端のふた: 段つきの円盤と中央のナット"""
        h = h or r * 0.35
        N = unit(N)
        self.lathe(np.asarray(p, float) - N * h * 0.4, N, [(0, r), (h * 1.4, r * 0.84)], mat, n, caps=(False, True), hard=30)
        self.ends = self.ends[:-2]
        q = np.asarray(p, float) + N * h
        return self.nut(q, N, r * 0.36) if r > 0.03 else self.rivet(q, N, r * 0.42, IRON)

    def ram(self, p0, p1, r, L, mat=GRAPH, rod=BRASS, n=10):
        """油圧筒 p0 から p1 へ。L=筒の長さ。残りは磨いた棒"""
        p0, p1 = np.asarray(p0, float), np.asarray(p1, float)
        d = unit(p1 - p0)
        T = np.linalg.norm(p1 - p0)
        head = [(0, r * 0.8), (r * 0.3, r)] if r > 0.022 else [(0, r)]
        self.lathe(p0, d, head + [(L - r * 0.9, r), (L - r * 0.88, r * 1.18), (L, r * 1.18)], mat, n, was=5 * n)
        self.cyl(p0 + d * (L - r * 0.2), p0 + d * T, r * 0.52, rod, 8, caps=(False, True), grime=0.25)
        self.rivet(p0 + d * r * 0.9 + frame(d)[:, 2] * r, frame(d)[:, 2], r * 0.3, BRASS)
        return self

    def hose(self, pts, r=0.011, mat=LEATHER, end=BRASS, m=3, n=5, was=0):
        """両端に口金のついた油圧ホース (Catmull-Rom)"""
        P = [np.asarray(p, float) for p in pts]
        Q = [2 * P[0] - P[1]] + P + [2 * P[-1] - P[-2]]
        path = []
        for i in range(1, len(Q) - 2):
            a, b, c, d = Q[i - 1:i + 3]
            for t in np.arange(m) / m:
                path.append(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
        path.append(P[-1])
        self.pipe(path, r, mat, n, grime=0.3, was=was)
        for a, b in ((path[0], path[1]), (path[-1], path[-2])):
            self.cyl(a, a + unit(b - a) * r * 2.6, r * 1.45, end, 5, caps=(False, True))
        return self

    def hulls(self):
        return [[self.tf(p) for p in q] for q in self.col]

    def build(self, rays=24, others=()):
        """メッシュを組む。UVMap = 材質のタイル, Atlas = 実寸の展開 (後で詰める), open = 面ごとの見え具合"""
        V = np.vstack(self.v)
        me = bpy.data.meshes.new(self.name)
        me.from_pydata(V.tolist(), [], self.f)
        for n, uv in (("UVMap", self.uv), ("Atlas", self.raw)):
            me.uv_layers.new(name=n).uv.foreach_set("vector", np.asarray(uv, np.float32).ravel())
        for m in self.mats:
            me.materials.append(kit_mat(m))
        me.polygons.foreach_set("material_index", self.m)
        c = me.color_attributes.new("Col", "BYTE_COLOR", "POINT")
        g, b, a = (np.concatenate(q) for q in (self.g, self.b, self.a))
        c.data.foreach_set("color", np.column_stack([np.ones(len(V)), g, b, a]).ravel())
        ob = link(bpy.data.objects.new(self.name, me))
        bm = bmesh.new()
        bm.from_mesh(me)
        bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
        bm.faces.ensure_lookup_table()
        orient(bm)
        for f in bm.faces:
            f.smooth = True
        for e in bm.edges:
            if len(e.link_faces) == 2:
                h = self.hard[e.link_faces[0].index]
                e.smooth = e.calc_face_angle(0.0) < math.radians(h)
        bm.to_mesh(me)
        bm.free()
        ao = vertex_ao(ob, dist=self.ao, rays=rays, ground=False, floor=0.22, tint=a)
        for e, nb in self.ends:             # 他の部材に埋まった端が部材全体を暗くしないようにする
            ao[e] = np.maximum(ao[e], np.maximum(0.72 * ao[nb], 0.5))
        ob.data.color_attributes["Col"].data.foreach_set("color", np.column_stack([ao, g, b, a]).ravel())
        self.full = tris(ob)
        cull(ob, openness(ob, others))
        weigh(ob)
        return ob


def orient(bm):
    """つながった殻ごとに体積の符号を見て、内向きの殻を裏返す (薄いねじれ翼や鋲で自動判定が外れるため)"""
    left = set(bm.faces)
    while left:
        shell, todo = [], [left.pop()]
        while todo:
            f = todo.pop()
            shell.append(f)
            for e in f.edges:
                for q in e.link_faces:
                    if q in left:
                        left.remove(q)
                        todo.append(q)
        vs = {v for f in shell for v in f.verts}
        c = sum((v.co for v in vs), Vector()) / len(vs)
        if sum((f.calc_center_median() - c).dot(f.normal) * f.calc_area() for f in shell) < 0:
            bmesh.ops.reverse_faces(bm, faces=shell)


def weigh(ob):
    """面積で重みづけした法線を焼き込む"""
    w = ob.modifiers.new("wn", "WEIGHTED_NORMAL")
    w.keep_sharp, w.weight = True, 50
    apply_all(ob)


# ---------------------------------------------------------------- 見えない面を落とす
_BALL = None


def openness(ob, others=()):
    """面ごとに、外まで抜ける視線の割合 0..1。others = [[(頂点, 面, 行列), ...], ...] は可動域の代表姿勢ごとの隣の部品"""
    global _BALL
    if _BALL is None:
        i = np.arange(160) + 0.5
        z, a = 1 - 2 * i / 160, i * math.pi * (3 - math.sqrt(5))
        q = np.sqrt(1 - z * z)
        _BALL = np.column_stack([q * np.cos(a), q * np.sin(a), z])
        np.random.default_rng(3).shuffle(_BALL)
    me = ob.data
    own = BVHTree.FromPolygons([v.co for v in me.vertices], [tuple(p.vertices) for p in me.polygons])
    near = []
    for pose_ in others:
        V, F = [], []
        for v, f, M in pose_:
            k = len(V)
            V += [M @ Vector(p) for p in v]
            F += [tuple(i + k for i in q) for q in f]
        near.append(BVHTree.FromPolygons(V, F))
    out = np.zeros(len(me.polygons))
    for p in me.polygons:
        n, c = np.array(p.normal), np.array(p.center)
        P = [np.array(me.vertices[i].co) for i in p.vertices]
        S = [c] + [q * 0.86 + c * 0.14 for q in P] + [(a + b) * 0.43 + c * 0.14 for a, b in zip(P, P[1:] + P[:1])]
        D = [Vector(d) for d in _BALL if d @ n > 0.05]
        hit = tot = 0
        for j, s in enumerate(S):
            o = Vector(s + n * 0.0004)
            for d in D[j % 3::3]:
                tot += 1
                if own.ray_cast(o, d, 4.0)[0] is None and (not near or any(t.ray_cast(o, d, 4.0)[0] is None for t in near)):
                    hit += 1
        if hit == 0:                            # 見えない判定は、縁まで細かく探し直してから下す
            E = P + [(a + b) / 2 for a, b in zip(P, P[1:] + P[:1])]
            for j, s in enumerate(q * k + c * (1 - k) for k in (0.98, 0.93, 0.7, 0.45, 0.2) for q in E):
                o = Vector(s + n * 0.0004)
                if any(own.ray_cast(o, d, 4.0)[0] is None and (not near or any(t.ray_cast(o, d, 4.0)[0] is None for t in near)) for d in D[j % 2::2]):
                    hit = 1
                    break
        out[p.index] = hit / max(tot, 1)
    return out


def cull(ob, seen, limit=1e-6):
    """どこからも見えない面を捨て、見え具合を面の属性に残す"""
    me = ob.data
    me.attributes.new("open", "FLOAT", "FACE").data.foreach_set("value", seen.astype(np.float32))
    bm = bmesh.new()
    bm.from_mesh(me)
    lay = bm.faces.layers.float["open"]
    bmesh.ops.delete(bm, geom=[f for f in bm.faces if f[lay] < limit], context="FACES")
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if not v.link_faces], context="VERTS")
    bm.to_mesh(me)
    bm.free()


def mirrored(src, name):
    """Y で鏡写しにした右側。アトラスの位置は左と同じ (接線の向きは MikkTSpace が裏返す)"""
    ob = src.copy()
    ob.data = src.data.copy()
    ob.name = ob.data.name = name
    link(ob)
    bm = bmesh.new()
    bm.from_mesh(ob.data)
    for v in bm.verts:
        v.co.y = -v.co.y
    bmesh.ops.reverse_faces(bm, faces=bm.faces)
    bm.to_mesh(ob.data)
    bm.free()
    if "custom_normal" in ob.data.attributes:
        ob.data.attributes.remove(ob.data.attributes["custom_normal"])
    weigh(ob)
    return ob


# ---------------------------------------------------------------- プレビュー材質
_TINT = {k: v for k, v in json.loads((DATA / "tints.json").read_text()).items() if k.startswith("MI_")}
_FLAT = dict(IronForged=(0.085, 0.080, 0.075), IronRust=(0.20, 0.085, 0.04), BrassAged=(0.42, 0.27, 0.10))


def kit_mat(name):
    """tex_mat に頂点カラー G(汚れ) B(苔) A(個体差) を加えたプレビュー材質"""
    m = bpy.data.materials.get(name)
    if m:
        return m
    if name == CORE:
        return flat_mat(name, (1.0, 0.22, 0.03), 0.3, 0, 4.5)
    if name == EYE:
        return flat_mat(name, (1.0, 0.62, 0.20), 0.2, 0, 2.2)
    tex = name[3:].split("_")[0]
    t = _TINT.get(name, (1, 1, 1))
    if find_tex(f"T_{tex}_BC") is None:
        t = tuple(a * b for a, b in zip(t, _FLAT.get(tex, (0.4, 0.4, 0.4))))
    m = tex_mat(name, tex, tint=t)
    next(n for n in m.node_tree.nodes if n.type == "UVMAP").uv_map = "UVMap"
    g = G.__new__(G)
    g.mat, g.t = m, m.node_tree
    p = next(n for n in g.t.nodes if n.type == "BSDF_PRINCIPLED")
    s = p.inputs["Base Color"].links[0].from_socket
    c = g.node("ShaderNodeVertexColor", layer_name="Col")
    q = g.node("ShaderNodeSeparateColor")
    g.put(q.inputs[0], c.outputs[0])
    n = g.noise(g.pos(9.0), 1.0, 5.0, 0.6)
    x = g.mix(s, g.mix((0, 0, 0), (1, 1, 1), g.lerp(0.75, 1.10, c.outputs[1])), 1.0, "MULTIPLY")
    x = g.mix(x, g.mix(x, (0.26, 0.21, 0.16), 1.0, "MULTIPLY"), g.mul(q.outputs[1], g.ramp(n, 0.25, 0.65)))
    x = g.mix(x, (0.045, 0.060, 0.018), g.ramp(g.mul(q.outputs[2], n), 0.20, 0.42, 0, 0.8))
    g.put(p.inputs["Base Color"], x)
    return m


def bake_mat(name):
    """kit_mat と同じ見えを、焼き込み用の色・粗さ・金属・AO・法線に分けたもの"""
    tex = name[3:].split("_")[0]
    if name in (CORE, EYE):
        return proc_mat("SRC_" + name, lambda g: dict(base=(0.5, 0.2, 0.05), rough=0.4, metal=0.0, ao=1.0))

    def build(g):
        uv = g.node("ShaderNodeUVMap", uv_map="UVMap").outputs[0]

        def tx(k):
            n = g.node("ShaderNodeTexImage", image=load(find_tex(f"T_{tex}_{k}"), k == "BC"))
            g.put(n.inputs[0], uv)
            return n.outputs[0]

        def rgb(s):
            n = g.node("ShaderNodeSeparateColor")
            g.put(n.inputs[0], s)
            return n.outputs
        vc = g.node("ShaderNodeVertexColor", layer_name="Col")
        ao, grime, moss = rgb(vc.outputs[0])
        orm = rgb(tx("ORM"))
        n = g.noise(g.pos(9.0), 1.0, 5.0, 0.6)
        x = g.mix(tx("BC"), _TINT.get(name, (1, 1, 1)), 1.0, "MULTIPLY")
        x = g.mix(x, g.mix((0, 0, 0), (1, 1, 1), g.lerp(0.75, 1.10, vc.outputs[1])), 1.0, "MULTIPLY")
        dirt = g.mul(grime, g.ramp(n, 0.25, 0.65))
        x = g.mix(x, g.mix(x, (0.26, 0.21, 0.16), 1.0, "MULTIPLY"), dirt)
        wet = g.ramp(g.mul(moss, n), 0.20, 0.42, 0, 0.8)
        x = g.mix(x, (0.045, 0.060, 0.018), wet)
        rough = g.lerp(orm[1], g.max(orm[1], 0.80), g.mul(dirt, 0.5))        # 汚れは艶を消す (M_World と同じ考え)
        rough = g.lerp(rough, 0.9, wet)
        metal = g.mul(orm[2], g.inv(wet))
        near = g.ramp(g.ao(0.025, 4), 0.0, 1.0, 0.55, 1.0, smooth=False)      # 鋲や帯金の際に細かい影を足す
        s = rgb(tx("N"))
        c = g.node("ShaderNodeCombineColor")
        g.put(c.inputs[0], s[0])
        g.put(c.inputs[1], g.inv(s[1]))
        g.put(c.inputs[2], s[2])
        nm = g.node("ShaderNodeNormalMap", uv_map="UVMap")
        g.put(nm.inputs["Color"], c.outputs[0])
        # 角の丸み: 面取りを省いた稜線と、部材の合わせ目に細い丸みを焼く
        geo = g.node("ShaderNodeNewGeometry").outputs["Normal"]

        def vec(op, a, b=None):
            q = g.node("ShaderNodeVectorMath", operation=op)
            g.put(q.inputs[0], a)
            g.put(q.inputs[1], b)
            return q.outputs[0]
        soft = vec("SUBTRACT", g.round_edges(ROUND, 6), geo)
        return dict(base=x, rough=rough, metal=metal, ao=g.mul(g.mul(orm[0], ao), near), normal=vec("NORMALIZE", vec("ADD", nm.outputs[0], soft)))
    return proc_mat("SRC_" + name, build)


def load(path, color):
    im = bpy.data.images.load(str(path), check_existing=True)
    im.colorspace_settings.name = "sRGB" if color else "Non-Color"
    return im


BUILD = {}


PARTS = {}


def mesh(name, *args, ao=0.22, **k):
    def deco(fn):
        def part():
            p = Part(name, ao, **k)
            fn(p, *args)
            return p
        PARTS[name] = part

        def run(rays=24):
            p = part()
            return p, p.build(rays, neighbours(name))
        BUILD[name] = run
        return fn
    return deco


def sides(base, **k):
    """左右別メッシュ。s=+1 左, -1 右。右の見た目は左の鏡写し、衝突形状は右の値で作る"""
    def deco(fn):
        mesh(base + "_L", 1, **k)(fn)
        mesh(base + "_R", -1, **k)(fn)

        def run(rays=24, left=None):
            p = PARTS[base + "_R"]()
            return p, mirrored(left or BUILD[base + "_L"](rays)[1], base + "_R")
        BUILD[base + "_R"] = run
        return fn
    return deco


# 決して外れない隣どうし: (部品, 覆う部品, 覆う側の原点, 回転軸, 角度または送り量の代表値)
def covers():
    A = {"SM_Drone_Eye": [("SM_Drone_Body", (-0.158, 0, 0.03), None, Z, (35, 0, -35))],
         "SM_Drone_Body": [("SM_Drone_Eye", (0.158, 0, -0.03), Z, None, (-35, 0, 35))],
         "SM_Sentinel_Barrel": [("SM_Sentinel_ForeArm_R", (-0.420 * GUN, 0, 0), None, -X, (0.0, -0.07, -0.14))],
         "SM_Crawler_Brush": [("SM_Crawler_SegFront", (-0.420, 0, 0.030), None, X, (0, 40, 80))]}
    turn = tuple(range(-100, 101, 25))
    dz = SLEW - HIP[2]
    A["SM_Sentinel_Torso"] = [("SM_Sentinel_Pelvis", (0, 0, -dz), None, Z, turn)]
    A["SM_Sentinel_Pelvis"] = [("SM_Sentinel_Torso", (0, 0, dz), Z, None, turn)]
    neck = (-22, -11, 0, 11, 22)
    A["SM_Crawler_SegFront"] = [("SM_Crawler_SegMid", (-0.262, 0, 0), None, Z, neck)]
    A["SM_Crawler_SegRear"] = [("SM_Crawler_SegMid", (0.262, 0, 0), None, Z, neck)]
    return A


def neighbours(name):
    out = []
    for other, at_, own, back, vals in covers().get(name, ()):
        q = PARTS[other]()
        V, F = np.vstack(q.v), q.f
        for v in vals:
            T = Matrix.Translation(at_)
            if other == "SM_Sentinel_ForeArm_R":            # 砲身の後座: 覆う筒が相対的に前へ出る
                M = Matrix.Translation(Vector(at_) + Vector((-v, 0, 0)))
            elif own is not None:                           # 子が親の上で回る。親から見た子の位置
                M = T @ Matrix.Rotation(math.radians(v), 4, Vector(own))
            else:                                           # 子から見た親の位置
                M = Matrix.Rotation(math.radians(-v), 4, Vector(back)) @ T
            out.append([(V, F, M)])
    return out


def low(z0, z1, a=1.0):
    return lambda W: a * np.clip((z1 - W[:, 2]) / (z1 - z0), 0, 1)


def waves(k, O, U, W, s, mat, t=0.008):
    """標章: 水門の枠と三本の波"""
    O, U, W = np.asarray(O, float), unit(U), unit(W)
    N = np.cross(U, W)
    for a, b in (((-1, -1.0), (-1, 1.0)), ((1, -1.0), (1, 1.0)), ((-1.18, 1.0), (1.18, 1.0))):
        k.beam(O + (U * a[0] + W * a[1]) * s, O + (U * b[0] + W * b[1]) * s, s * 0.17, t * 2, mat, 0.0015, up=N)
    for j in range(3):
        c = (j - 1) * 0.52 - 0.22
        k.pipe([O + (U * u + W * (c + 0.13 * math.sin(u * 5.2))) * s for u in np.linspace(-0.74, 0.74, 9)], s * 0.075, mat, 5)


# ================================================================ DRONE  原点 = 胴の中心
DUCT = [(sx * 0.335, sy * 0.335, 0.115 if sx < 0 else 0.055) for sx, sy in ((1, 1), (1, -1), (-1, 1), (-1, -1))]


@mesh("SM_Drone_Body", remap=DARK, ao=0.16)
def _(k):
    F = circ(1, 8, math.pi / 8)
    ring = lambda z, r: (z, F * r)
    # 角灯の胴。下すぼまりの八角、帯金と角の押さえ
    k.stack([ring(-0.19, 0.088), ring(-0.178, 0.100), ring(0.055, 0.166), ring(0.085, 0.166)], TEAL)
    for i in range(8):
        d = V3(*F[i], 0)
        k.beam(d * 0.101 - Z * 0.175, d * 0.166 + Z * 0.055, 0.017, 0.010, BRASS, 0, up=d)
    k.band(F * 0.160, 0.068, 0.034, 0.013, BRASS)
    k.band(F * 0.099, -0.178, 0.022, 0.010, BRASS)
    for i in range(8):
        a, b = V3(*F[i], 0), V3(*F[(i + 1) % 8], 0)
        n = unit(a + b)
        k.rivets(a * 0.173 + Z * 0.068, b * 0.173 + Z * 0.068, 2, n, 0.0060)
    # 緑青の笠と煙突、吊り環
    k.lathe(Z * 0.083, Z, [(0, 0.17), (0.004, 0.192), (0.014, 0.194), (0.030, 0.165), (0.080, 0.086)], COPPER, 15, moss=0.25, was=90)
    k.lathe(Z * 0.165, Z, [(0, 0.070), (0.040, 0.070), (0.044, 0.100), (0.054, 0.100), (0.082, 0.048), (0.100, 0.012)], BRASS, 10, was=84)
    for i in range(8):
        a = TAU * i / 8
        d = V3(math.cos(a), math.sin(a), 0)
        k.box(d * 0.069 + Z * 0.186, (0.012, 0.016, 0.026), LEATHER, 0, frame(d), tint=0.3)
    k.torus((0, 0, 0.283), Y, 0.024, 0.006, IRON, 10, 3, was=60)
    # 目のくぼみと庇
    k.lathe((0.095, 0, -0.03), X, [(0, 0.088), (0, 0.104), (0.075, 0.106), (0.082, 0.100), (0.082, 0.089)], BRASS, 16, closed=True, hard=40, was=120)
    k.arc((0.200, 0, -0.03), X, Z, 0.107, 0.118, 0.115, TEAL, -78, 78, 10, was=52)
    for a in (-55, 0, 55):
        d = Z * math.cos(math.radians(a)) + Y * math.sin(math.radians(a))
        k.rivet(V3(0.160, 0, -0.03) + d * 0.118, d, 0.006, BRASS)
        k.rivet(V3(0.240, 0, -0.03) + d * 0.118, d, 0.006, BRASS)
    # 顎下の矢撃ち筒
    k.box((0.085, 0, -0.205), (0.16, 0.074, 0.058), GRAPH, 0.012, grime=0.4)
    k.gun((0.15, 0, -0.205), X, [(0, 0.026), (0.07, 0.024), (0.07, 0.017), (0.17, 0.0155), (0.172, 0.023), (0.207, 0.0235), (0.208, 0.011), (0.12, 0.010)], IRON, 12, was=126, hard=40)
    for i in range(3):
        k.lathe((0.232 + i * 0.022, 0, -0.205), X, [(-0.0055, 0.0155), (0, 0.0232), (0.0055, 0.0155)], COPPER, 10, caps=(False, False), hard=80, was=40)
    k.hose([(0.04, 0.037, -0.20), (0.03, 0.085, -0.19), (0.02, 0.112, -0.13)], 0.009, m=2, was=35)
    k.beam((0.10, 0, -0.175), (0.13, 0, -0.12), 0.05, 0.016, BRASS, 0.004)
    # 背の核。真鍮の籠に入ったマントル
    c = V3(-0.218, 0, -0.02)
    k.lathe(c - Z * 0.118, Z, [(0, 0.034), (0.010, 0.060), (0.034, 0.072), (0.046, 0.072), (0.048, 0.046)], BRASS, 12, was=80)
    k.lathe(c - Z * 0.074, Z, [(0, 0.042), (0.02, 0.055), (0.12, 0.055), (0.146, 0.042)], CORE, 12, was=64)
    k.lathe(c + Z * 0.066, Z, [(0, 0.046), (0.002, 0.072), (0.016, 0.072), (0.040, 0.034), (0.050, 0.012)], BRASS, 12, was=80)
    for i in range(6):
        a = TAU * (i + 0.5) / 6
        d = V3(math.cos(a), math.sin(a), 0)
        k.pipe([c + d * 0.066 - Z * 0.078, c + d * 0.071 - Z * 0.01, c + d * 0.065 + Z * 0.07], 0.0048, IRON, 3, was=12)
    for z in (-0.105, 0.055):
        k.box((-0.135, 0, z), (0.10, 0.055, 0.018), GRAPH, 0.004)
    k.hose([(-0.218, 0.0, 0.092), (-0.20, 0.03, 0.128), (-0.14, 0.05, 0.110)], 0.008, COPPER, m=2, was=35)
    # 腕・送風筒・電動機受け
    for D, (sx, sy) in zip(DUCT, ((1, 1), (1, -1), (-1, 1), (-1, -1))):
        D = V3(*D)
        d = unit(V3(sx, sy, 0))
        q = V3(-d[1], d[0], 0)
        a, b = d * 0.150 + Z * 0.068, D - d * 0.195
        k.beam(a, b, 0.046, 0.030, GRAPH, 0, taper=0.8, grime=0.2, was=16)
        k.pipe([a + q * 0.030 - Z * 0.008, (a + b) / 2 + q * 0.034 - Z * 0.014, b + q * 0.028 - Z * 0.004], 0.0075, COPPER, 4, was=15)
        k.box(b + d * 0.002, (0.024, 0.075, 0.058), GRAPH, 0.0, frame(d))
        for t in (-1, 1):
            k.rivet(b - d * 0.010 + q * t * 0.026, -d, 0.0085)
        k.lathe(D, Z, [(-0.052, 0.180), (-0.055, 0.192), (0.012, 0.207), (0.056, 0.196), (0.026, 0.176)], TEAL, 20 if sx > 0 else 18, closed=True, grime=0.15, hard=60, was=120)
        if sx > 0:
            k.lathe(D + Z * 0.018, Z, [(-0.015, 0.2035), (0.0, 0.2115), (0.015, 0.2005)], OCHRE, 20, caps=(False, False), hard=60, was=80)
        k.lathe(D - Z * 0.052, Z, [(0, 0.028), (0.048, 0.033)], GRAPH, 9, was=30)
        for i in range(4):
            e = d * math.cos(math.pi / 2 * i) + q * math.sin(math.pi / 2 * i)
            k.beam(D + e * 0.028 - Z * 0.032, D + e * 0.180 - Z * 0.036, 0.007, 0.026, IRON, 0)
        k.torus(D + Z * 0.052, Z, 0.092, 0.0035, IRON, 9, 3, was=36)       # 指よけの網
        for i in range(3):
            e = d * math.cos(TAU * i / 3) + q * math.sin(TAU * i / 3)
            k.pipe([D + e * 0.090 + Z * 0.052, D + e * 0.188 + Z * 0.053], 0.0035, IRON, 3)
    # 盾の蝶番受け
    for s in (1, -1):
        for z in (-0.125, -0.025):
            k.beam((0.02, s * 0.085, z), (0.043, s * 0.252, z), 0.034, 0.012, GRAPH, 0.003)
        k.cyl((0.043, s * 0.246, -0.145), (0.043, s * 0.246, -0.005), 0.0085, BRASS, 6, was=16)
    # 非対称の装備: 左にボンベ、右に警笛
    k.lathe((-0.10, 0.135, -0.155), X, [(0, 0.012), (0.012, 0.030), (0.12, 0.030), (0.140, 0.014), (0.160, 0.012)], COPPER, 9, was=72)
    for x in (-0.075, 0.0):
        k.lathe((x, 0.135, -0.155), X, [(-0.005, 0.0285), (0, 0.0355), (0.005, 0.0285)], IRON, 10, caps=(False, False), hard=80, was=48)
        k.beam((x, 0.135, -0.13), (x, 0.09, -0.09), 0.012, 0.008, IRON, 0.002)
    k.gun((-0.10, -0.150, -0.125), unit(V3(1, -0.25, -0.1)), [(0, 0.011), (0.12, 0.024), (0.16, 0.044), (0.172, 0.056), (0.172, 0.050), (0.13, 0.020)], BRASS, 9, was=84)
    k.beam((-0.07, -0.155, -0.125), (-0.05, -0.08, -0.09), 0.02, 0.012, IRON, 0.003)
    # 着地爪 (点検用の挟み具を兼ねる)
    for s in (1, -1):
        pts = [(0.02, 0.055, -0.17), (0.035, 0.115, -0.215), (0.035, 0.150, -0.285), (0.02, 0.120, -0.355), (0.0, 0.070, -0.385)]
        for i in range(4):
            a, b = V3(*pts[i]) * V3(1, s, 1), V3(*pts[i + 1]) * V3(1, s, 1)
            w = (0.024, 0.021, 0.017, 0.012, 0.004)
            k.beam(a, b, w[i], w[i] * 1.35, GRAPH if i < 2 else IRON, 0.003 if i < 2 else 0, taper=w[i + 1] / w[i], up=X)
        k.cap((0.050, s * 0.115, -0.215), X, 0.017, BRASS, n=8)
        k.cap((0.0475, s * 0.150, -0.285), X, 0.014, BRASS, n=8)
        k.ram((0.01, s * 0.045, -0.20), (0.02, s * 0.136, -0.292), 0.010, 0.062, n=6)
    k.lathe(-Z * 0.255, Z, [(0, 0.010), (0.012, 0.026), (0.030, 0.034), (0.045, 0.030), (0.065, 0.075), (0.072, 0.080)], BRASS, 12, grime=0.4, was=96)
    k.cbox((0, 0, -0.04), (0.33, 0.33, 0.44))
    for D in DUCT:
        k.cbox(D, (0.40, 0.40, 0.12))
    k.cbox((-0.22, 0, -0.02), (0.15, 0.15, 0.25))


@mesh("SM_Drone_Rotor", remap=DARK2, ao=0.10)
def _(k):
    k.lathe(-Z * 0.006, Z, [(0, 0.030), (0.022, 0.032), (0.034, 0.026), (0.047, 0.010)], BRASS, 8, hard=60, was=60)
    S = np.array([(-0.5, -0.02), (0.05, -0.09), (0.5, 0.0), (-0.05, 0.11)])
    for i in range(5):
        a = TAU * i / 5
        d, q = V3(math.cos(a), math.sin(a), 0), V3(-math.sin(a), math.cos(a), 0)
        rg = []
        for r, c, tw in ((0.024, 0.034, 42), (0.065, 0.057, 33), (0.135, 0.055, 18), (0.169, 0.026, 13)):
            w = math.radians(tw + k.rng.uniform(-0.8, 0.8))
            u, v = q * math.cos(w) - Z * math.sin(w), q * math.sin(w) + Z * math.cos(w)
            rg.append(d * r + Z * 0.008 + np.outer(S[:, 0] * c, -u) + np.outer(S[:, 1] * c * 0.55, v))
        k.rng.uniform()
        k.loft(rg, BRASS if i else COPPER, grime=0.2, was=30).twist(3, (0, 0, 1, 1))
    k.cbox((0, 0, 0.008), (0.24, 0.24, 0.03))


@mesh("SM_Drone_Eye", remap=DARK, ao=0.08)
def _(k):
    k.lathe((0, 0, 0), X, [(-0.066, 0.040), (-0.045, 0.066), (-0.015, 0.080), (0.012, 0.081), (0.034, 0.074), (0.044, 0.066)], GRAPH, 14, was=120)
    k.lathe((0, 0, 0), X, [(0.034, 0.054), (0.036, 0.071), (0.070, 0.066), (0.078, 0.058)], BRASS, 20, closed=True, was=88)
    k.lathe((0, 0, 0), X, [(0.050, 0.0540), (0.072, 0.040), (0.083, 0.003)], EYE, 18, caps=(False, True), was=80)
    k.torus((0.0815, 0, 0), X, 0.026, 0.0028, IRON, 14, 3, was=56)
    for a in (90, 210, 330):
        d = V3(0, math.cos(math.radians(a)), math.sin(math.radians(a)))
        k.beam(d * 0.026 + X * 0.0815, d * 0.060 + X * 0.071, 0.006, 0.005, IRON, 0.001)
        k.rivet(d * 0.0695 + X * 0.050, d, 0.0055)
    for a in (30, 150, 270):
        d = V3(0, math.cos(math.radians(a)), math.sin(math.radians(a)))
        k.nut(d * 0.080, d, 0.007)
    k.cbox((0.01, 0, 0), (0.15, 0.15, 0.15))


@sides("SM_Drone_Shield", remap=DARK2, ao=0.12)
def _(k, s):
    H = V3(0.043, 0.246 * s, -0.08)
    A = np.radians(np.linspace(80, 21, 8))
    top = np.interp(np.degrees(A), [21, 34, 70, 80], [-0.035, 0.022, 0.030, 0.018])
    bot = np.interp(np.degrees(A), [21, 40, 72, 80], [-0.125, -0.205, -0.195, -0.150])
    P = lambda a, r, z: V3(math.cos(a) * r, s * math.sin(a) * r, z) - H
    k.loft([[P(a, 0.243, b), P(a, 0.256, b), P(a, 0.256, t), P(a, 0.243, t)] for a, t, b in zip(A, top, bot)], TEAL, grime=0.2, was=40)
    for w in (0.18, 0.82):                         # 帯金は板の輪郭に沿わせる
        z = bot + (top - bot) * w
        k.loft([[P(a, 0.2545, q - 0.008), P(a, 0.2625, q - 0.008), P(a, 0.2625, q + 0.008), P(a, 0.2545, q + 0.008)] for a, q in zip(A, z)], BRASS, was=40)
        for i in (1, 3, 5):
            k.rivet(P(A[i], 0.2625, z[i]), P(A[i], 1, 0) + H * V3(1, 1, 0), 0.0065)
    a = A[-1]
    k.pipe([P(a, 0.2495, z) for z in (bot[-1] - 0.004, top[-1] + 0.004)], 0.010, IRON, 5, was=18)
    for z in (-0.105, -0.045):
        k.cyl(P(A[0], 0.246, z - 0.014) + V3(0, 0, 0), P(A[0], 0.246, z + 0.014), 0.015, GRAPH, 8)
        k.beam(P(A[0], 0.246, z), P(A[2], 0.264, z), 0.026, 0.007, GRAPH, 0.002)
    m = math.radians(50)
    n = V3(math.cos(m), s * math.sin(m), 0)
    for z in (-0.115, -0.095, -0.075, -0.055):          # 放熱のよろい板
        k.beam(P(m + 0.15, 0.257, z), P(m - 0.15, 0.257, z), 0.013, 0.006, GRAPH, up=unit(n + Z * 0.7), grime=0.4)
    k.chull([P(a, r, z) for a in np.radians((80, 80 - 59 * 4 / 9, 21)) for r in (0.236, 0.264) for z in (-0.19, 0.02)])


# ================================================================ SENTINEL  原点 = 地面。膝は後ろへ曲がる
HIP, KNEE, ANK, SOLE = V3(0.0, 0.36, 1.18), 0.62, 0.68, 0.16
ARM, GUN, FORE = 1.15, 1.22, 1.12                     # 上腕, 砲, 左前腕の倍率
SLEW, SHO, ELB = 1.36, V3(0.0, 0.65, 2.08), 0.42 * ARM


def oct_(xb, xf, hw, cb, cf):
    """平面断面: 後ろの隅切り cb, 前の隅切り cf"""
    return np.array([(xb, -hw + cb), (xb + cb, -hw), (xf - cf, -hw), (xf, -hw + cf * 1.35), (xf, hw - cf * 1.35), (xf - cf, hw), (xb + cb, hw), (xb, hw - cb)])


@mesh("SM_Sentinel_Pelvis", remap={**DARK, TEAL: GRAPH})
def _(k):
    k.box((0, 0, -0.01), (0.24, 0.46, 0.19), GRAPH, 0.022, grime=0.4)
    for z in (0.092, -0.112):
        k.box((0, 0, z), (0.32, 0.44, 0.024), GRAPH, 0.005, grime=0.35)
    for s in (1, -1):
        k.cyl((0, s * 0.18, 0), (0, s * 0.31, 0), 0.098, IRON, 18, ch=0.006, grime=0.4)
        k.box((0, s * 0.215, 0), (0.29, 0.028, 0.25), GRAPH, 0.02)
        for y in (0.07, 0.15):
            for x in (1, -1):
                k.prism([(0, -0.10), (0.05, -0.10), (0.05, 0.08), (0, 0.08)], 0.014, GRAPH, (x * 0.115, s * y, 0), X * x, Z)
    # 旋回環と小歯車
    k.lathe(Z * 0.10, Z, [(0, 0.235), (0.018, 0.235), (0.020, 0.20), (0.075, 0.20)], IRON, 24, grime=0.5)
    k.gear(Z * 0.145, Z, 0.226, 0.034, 19, IRON, 0.020)
    k.gear((0.265, 0.0, 0.145), Z, 0.050, 0.040, 9, BRASS, 0.014)
    k.cyl((0.265, 0, -0.10), (0.265, 0, 0.115), 0.048, TEAL, 14, ch=0.008)
    k.cyl((0.265, 0, -0.125), (0.265, 0, -0.095), 0.032, BRASS, 10)
    k.box((0.20, 0, 0.0), (0.12, 0.075, 0.10), GRAPH, 0.01)
    # 作動油タンクと配管
    k.lathe((-0.215, -0.20, -0.02), Y, [(0, 0.050), (0.018, 0.074), (0.36, 0.074), (0.378, 0.050)], COPPER, 16, grime=0.3)
    for y in (-0.10, 0.09):
        k.lathe((-0.215, y - 0.009, -0.02), Y, [(0, 0.0775), (0.018, 0.0775)], IRON, 16)
    k.cyl((-0.215, 0.12, 0.045), (-0.215, 0.12, 0.080), 0.018, BRASS, 8)
    for s in (1, -1):
        k.hose([(-0.21, s * 0.17, -0.075), (-0.18, s * 0.24, -0.12), (-0.09, s * 0.27, -0.06), (-0.07, s * 0.235, 0.02)], 0.012)
    k.pipe([(0.02 + 0.045 * math.cos(a), 0, -0.165 + 0.045 * math.sin(a)) for a in np.radians(np.linspace(100, 380, 9))], 0.012, IRON, 6)
    k.cbox((0, 0, 0.01), (0.34, 0.50, 0.24))
    k.cbox((-0.215, 0, -0.02), (0.15, 0.38, 0.15))


@sides("SM_Sentinel_Hip", remap=DARK3)
def _(k, s):
    k.lathe((0, -0.074, 0), Y, [(0, 0.10), (0.004, 0.124), (0.020, 0.128), (0.128, 0.128), (0.144, 0.124), (0.148, 0.10)], GRAPH, 20, grime=0.35)
    for y in (-0.060, 0.044):
        k.lathe((0, y, 0), Y, [(0, 0.126), (0.002, 0.1345), (0.014, 0.1345), (0.016, 0.126)], BRASS, 20, caps=(False, False), hard=True, grime=0.3)
    k.arc((0, 0, 0), Y, Z, 0.126, 0.139, 0.062, IRON, -62, 62, 8, 0.004)
    for a in (-45, 0, 45):
        d = V3(math.sin(math.radians(a)), 0, math.cos(math.radians(a)))
        k.nut(d * 0.138, d, 0.012)
    k.cyl((0, -0.075, -0.0), (0, 0.075, 0.0), 0.04, IRON, 10)
    k.cyl((0.10, 0, 0.07), (0.150, 0, 0.105), 0.016, BRASS, 8)
    k.chull([(0.13 * math.cos(a), y, 0.13 * math.sin(a)) for a in np.arange(8) * TAU / 8 for y in (-0.075, 0.075)])


@sides("SM_Sentinel_Thigh", remap=DARK2)
def _(k, s):
    L = KNEE
    for y in (-0.100, 0.100):
        k.strap(0.135, 0.098, L, 0.028, TEAL if y * s > 0 else GRAPH, y, "Y", 7, ch=0.006, grime=0.25)
        d = Y * np.sign(y)
        k.cap(V3(0, y, 0) + d * 0.016, d, 0.070, BRASS, 0.016, 14)
        k.cap(V3(0, y, -L) + d * 0.016, d, 0.050, BRASS, 0.014, 12)
        for z in (-0.20, -0.41):
            for x in (-0.065, 0.065):
                k.rivet((x, y + d[1] * 0.0135, z), d, 0.011)
    # 箱桁の芯と前板
    k.beam((0.012, 0, -0.165), (0.006, 0, -0.485), 0.176, 0.120, GRAPH, 0.012, up=X, grime=0.4)
    k.loft([[(0.075, -w, z), (0.098, -w * 0.72, z), (0.098, w * 0.72, z), (0.075, w, z), (0.055, w * 0.9, z), (0.055, -w * 0.9, z)] for z, w in
            ((-0.150, 0.068), (-0.175, 0.094), (-0.42, 0.080), (-0.470, 0.050))], TEAL, hard=True, grime=0.25)
    for z in (-0.20, -0.395):
        for y in (-0.042, 0.042):
            k.rivet((0.098, y, z), X, 0.010)
    # 膝を起こす油圧筒 → 引き棒 → 板鎖 → 膝の滑車 (フォークリフトと同じ仕組み)
    k.lathe((-0.115, 0, -0.095), -Z, [(0, 0.030), (0.014, 0.052), (0.245, 0.052), (0.247, 0.060), (0.272, 0.060), (0.276, 0.036)], GRAPH, 16, grime=0.3)
    k.cyl((-0.115, 0, -0.36), (-0.115, 0, -0.47), 0.026, BRASS, 12, grime=0.2)
    k.box((-0.115, 0, -0.485), (0.050, 0.130, 0.040), IRON, 0.006, grime=0.4)
    for z in (-0.14, -0.30):
        k.beam((-0.04, 0, z), (-0.165, 0, z), 0.120, 0.022, GRAPH, 0.004)
        k.nut((-0.165, 0.040, z), -X, 0.010)
        k.nut((-0.165, -0.040, z), -X, 0.010)
    for y in (-0.040, 0.040):
        P = [V3(-0.114, y, -0.505 - 0.038 * i) for i in range(4)]
        P += [V3(-0.110 * math.cos(a), y, -L - 0.110 * math.sin(a)) for a in np.radians((12, 38, 64, 90))]
        for i, (a, b) in enumerate(zip(P[:-1], P[1:])):
            o = unit(np.cross(Y, b - a))
            k.beam(a - (b - a) * 0.18, b + (b - a) * 0.18, 0.028 if i % 2 else 0.018, 0.020 + 0.003 * (i % 2), IRON, 0, up=o, grime=0.5)
    # 外側の蓄圧器とホース
    k.lathe((0.045, s * 0.140, -0.175), -Z, [(0, 0.012), (0.012, 0.028), (0.205, 0.028), (0.24, 0.012)], COPPER, 10)
    for z in (-0.21, -0.35):
        k.lathe((0.045, s * 0.140, z - 0.006), Z, [(0, 0.0315), (0.012, 0.0315)], IRON, 10)
        k.box((0.045, s * 0.118, z), (0.020, 0.018, 0.012), IRON, 0.002)
    k.hose([(0.045, s * 0.140, -0.412), (0.02, s * 0.155, -0.46), (-0.05, s * 0.150, -0.44), (-0.105, s * 0.085, -0.345), (-0.112, s * 0.050, -0.335)], 0.010)
    k.cbeam((0, 0, 0.02), (0, 0, -L - 0.02), 0.24, 0.24, up=X)


@sides("SM_Sentinel_Shin", remap=DARK2)
def _(k, s):
    L = ANK
    k.cyl((0, -0.083, 0), (0, 0.083, 0), 0.080, IRON, 18, ch=0.005, grime=0.5)
    for y in (-0.062, 0, 0.062):
        k.lathe((0, y - 0.008, 0), Y, [(0, 0.098), (0.016, 0.098)], IRON, 16, grime=0.5)
    R = lambda x0, x1, w, z, c: [(x0, -w + c, z), (x0 + c, -w, z), (x1 - c, -w, z), (x1, -w + c, z), (x1, w - c, z), (x1 - c, w, z), (x0 + c, w, z), (x0, w - c, z)]
    k.loft([R(-0.050, 0.050, 0.070, -0.03, 0.015), R(-0.075, 0.062, 0.078, -0.12, 0.018), R(-0.100, 0.070, 0.108, -0.17, 0.024),
            R(-0.098, 0.074, 0.108, -0.33, 0.024), R(-0.070, 0.062, 0.092, -0.375, 0.022)], GRAPH, hard=True, grime=0.35)
    k.loft([[(0.066, -w, z), (0.092, -w * 0.62, z), (0.092, w * 0.62, z), (0.066, w, z), (0.050, w * 0.9, z), (0.050, -w * 0.9, z)] for z, w in
            ((-0.105, 0.050), (-0.135, 0.092), (-0.30, 0.092), (-0.36, 0.060))], TEAL, hard=True, grime=0.3)
    k.beam((0.0935, -0.045, -0.29), (0.0935, 0.045, -0.29), 0.030, 0.006, OCHRE, 0.0015, up=X, grime=0.5)
    for y in (-0.06, 0.06):
        k.rivet((0.088, y * 0.8, -0.155), X, 0.010)
        k.rivet((0.088, y * 0.8, -0.325), X, 0.009)
    for z in (-0.20, -0.30):
        k.box((-0.012, 0, z), (0.196, 0.226, 0.022), GRAPH, 0.012)
        for y in (-1, 1):
            k.nut((-0.06, y * 0.113, z), Y * y, 0.010)
            k.nut((0.04, y * 0.113, z), Y * y, 0.010)
    # 二本のオレオ緩衝脚。真鍮の内筒が伸び縮みする
    for y in (-0.056, 0.056):
        k.lathe((-0.012, y, -0.355), -Z, [(0, 0.046), (0.040, 0.046), (0.042, 0.053), (0.064, 0.053)], GRAPH, 14, caps=(False, True), grime=0.5)
        k.cyl((-0.012, y, -0.41), (-0.012, y, -0.615), 0.033, BRASS, 12, caps=(False, False), grime=0.2)
    # 回り止めのはさみリンク
    for z0, z1, x1 in ((-0.385, -0.495, 0.150), (-0.610, -0.500, 0.150)):
        for y in (-0.030, 0.030):
            k.beam((0.050, y * 1.15, z0), (x1, y * 0.6, z1), 0.012, 0.026, IRON, 0.003)
        k.cyl((0.050, -0.052, z0), (0.050, 0.052, z0), 0.012, BRASS, 8)
    k.cyl((0.150, -0.036, -0.4975), (0.150, 0.036, -0.4975), 0.012, BRASS, 8)
    # 足首の二股
    k.box((-0.004, 0, -0.610), (0.120, 0.190, 0.040), GRAPH, 0.010, grime=0.5)
    for y in (-0.076, 0.076):
        k.strap(0.048, 0.050, 0.075, 0.024, GRAPH, y, "Y", 5, ch=0.004, z0=-0.605, grime=0.4)
        k.cap((0, y + 0.012 * np.sign(y), -L), Y * np.sign(y), 0.032, BRASS, 0.012, 10)
    k.hose([(-0.080, s * 0.075, -0.345), (-0.115, s * 0.085, -0.42), (-0.095, s * 0.085, -0.54), (-0.045, s * 0.080, -0.605)], 0.010)
    k.cbeam((0, 0, 0.04), (0, 0, -0.38), 0.22, 0.19, up=X)
    k.cbeam((0, 0, -0.38), (0, 0, -L), 0.19, 0.14, up=X)


@sides("SM_Sentinel_Foot", remap=DARK, grime=low(-SOLE, -0.02, 0.5), moss=low(-SOLE, -0.08, 0.45))
def _(k, s):
    k.cyl((0, -0.060, 0), (0, 0.060, 0), 0.052, IRON, 16, ch=0.004, grime=0.4)
    k.beam((0, 0, -0.01), (0.015, 0, -0.10), 0.112, 0.090, GRAPH, 0.012, up=X, taper=1.35)
    P = np.array([(-0.185, -0.095), (-0.135, -0.150), (0.175, -0.165), (0.290, -0.095), (0.290, 0.095), (0.175, 0.165), (-0.135, 0.150), (-0.185, 0.095)])
    k.prism(P, 0.034, GRAPH, (0, 0, -0.104), X, Y, 0.007, hard=True)
    k.band(P * 0.985, -0.100, 0.052, 0.013, IRON, 0.010)
    for x, y, h in ((1, 0, 0.080), (-1, 0, 0.080), (0.35, 1, 0.075), (0.35, -1, 0.075), (-0.55, 1, 0.07), (-0.55, -1, 0.07)):
        d = unit(V3(x, y, 0))
        r = 0.255 if x == 1 else 0.155 if x == -1 else 0.142
        k.prism([(0.035, 0.0), (r, 0.0), (r, 0.014), (0.05, h)], 0.016, GRAPH, d * 0 + Z * -0.090, d, Z)
    for x, y in ((0.20, 0.10), (0.20, -0.10), (-0.13, 0.085), (-0.13, -0.085), (0.06, 0.135), (0.06, -0.135)):
        k.nut((x, y, -0.087), Z, 0.014)
    # 靴底: 船台と同じ樫の枕木を並べる
    for i, x in enumerate((-0.145, -0.050, 0.045, 0.140, 0.228)):
        w = (0.250, 0.300, 0.310, 0.310, 0.235)[i]
        k.box((x + k.rng.normal(0, 0.003), k.rng.normal(0, 0.004), -0.138), (0.082, w, 0.044), OAK, 0.008, grime=0.5)
    # 前爪と踵爪
    for y, a in ((-0.095, -14), (0.095, 14), (0.0, 0)):
        d = V3(math.cos(math.radians(a)), math.sin(math.radians(a)), 0)
        o = V3(0.262 if a else 0.275, y, -0.092)
        for p, q, w, h, t in ((o - d * 0.03, o + d * 0.050, 0.046, 0.050, 0.9), (o + d * 0.045 + Z * 0.002, o + d * 0.100 - Z * 0.052, 0.042, 0.044, 0.30)):
            k.beam(p, q, w, h, IRON, 0.006, taper=t)
    o = V3(-0.180, 0, -0.095)
    k.beam(o + X * 0.02, o - X * 0.045 - Z * 0.055, 0.080, 0.045, IRON, 0.006, taper=0.45)
    k.chull([(x, y, z) for x, y in P for z in (-SOLE, -0.085)])
    k.cbox((0.01, 0, -0.04), (0.14, 0.13, 0.17))


@mesh("SM_Sentinel_Torso", remap=DARK, ao=0.35)
def _(k):
    k.lathe(Z * 0.0, Z, [(0, 0.215), (0.004, 0.245), (0.045, 0.245), (0.05, 0.23)], GRAPH, 20, grime=0.4)
    A = [(0.045, oct_(-0.17, 0.200, 0.205, 0.05, 0.070)), (0.10, oct_(-0.18, 0.225, 0.245, 0.06, 0.080)), (0.30, oct_(-0.20, 0.300, 0.325, 0.07, 0.115)),
         (0.55, oct_(-0.20, 0.320, 0.400, 0.08, 0.140)), (0.64, oct_(-0.20, 0.285, 0.400, 0.08, 0.130)), (0.715, oct_(-0.18, 0.185, 0.330, 0.07, 0.100))]
    k.stack(A, TEAL, grime=0.22)
    at = lambda z: np.array([[np.interp(z, [a[0] for a in A], [a[1][i][j] for a in A]) for j in (0, 1)] for i in range(8)])
    for z, w in ((0.115, 0.034), (0.345, 0.030), (0.575, 0.034)):
        P = at(z)
        k.band(P, z, w, 0.010, GRAPH, 0.012, grime=0.35)
        Q = inset(P, -0.010)
        for i, n in ((1, 2), (2, 2), (3, 4), (4, 2), (5, 2)):
            a, b = Q[i], Q[(i + 1) % 8]
            e = b - a
            k.rivets((*(a + e * 0.03), z), (*(b - e * 0.03), z), n, V3(e[1], -e[0], 0), 0.0115)
    for i in (2, 3, 4, 5):                      # 舳先の縦目板
        pts = [V3(*(at(z)[i]), z) for z in (0.13, 0.30, 0.55)]
        n = V3(*unit(at(0.3)[i] - V3(0.0, 0)[:2]), 0)
        for a, b in zip(pts[:-1], pts[1:]):
            k.beam(a + n * 0.002, b + n * 0.002, 0.034, 0.014, GRAPH, 0.003, up=n, grime=0.3)
    # 前面: 点検扉, 圧力計, よろい窓
    f = lambda z, y=0.0, o=0.0: V3(np.interp(z, [0.10, 0.30, 0.55], [0.225, 0.300, 0.320]) + o, y, z)
    k.beam(f(0.375, 0.055, 0.006), f(0.545, 0.055, 0.006), 0.205, 0.020, TEAL, 0.007, up=X, grime=0.15)
    for y in (-0.048, 0.158):
        k.beam(f(0.368, y, 0.014), f(0.552, y, 0.014), 0.012, 0.014, BRASS, 0.003, up=X)
    k.lathe(f(0.462, 0.055, 0.012), X, [(0, 0.026), (0.010, 0.024), (0.012, 0.012), (0.026, 0.012)], BRASS, 12, caps=(False, True), hard=40)      # 締め金の取っ手
    k.beam(f(0.440, 0.015, 0.036), f(0.484, 0.095, 0.036), 0.016, 0.012, IRON, up=X)
    k.rivet(f(0.462, 0.055, 0.041), X, 0.009, BRASS)
    for z in (0.40, 0.52):
        k.cyl(f(z - 0.014, 0.172, 0.014), f(z + 0.014, 0.172, 0.014), 0.010, IRON, 8)
    k.lathe(f(0.480, -0.110, 0.0), X, [(0, 0.040), (0.030, 0.046), (0.034, 0.040), (0.024, 0.037)], BRASS, 14, hard=40)
    k.beam(f(0.474, -0.110, 0.026), f(0.505, -0.126, 0.0255), 0.004, 0.003, IRON, 0, up=X)
    k.hose([f(0.440, -0.112, 0.014), f(0.40, -0.120, 0.030), f(0.36, -0.150, 0.004)], 0.007, COPPER)
    for i in range(4):
        z = 0.165 + i * 0.042
        c = f(z, 0, 0.004)
        k.beam(c - Y * 0.105 + X * 0.004, c + Y * 0.105 + X * 0.004, 0.034, 0.008, GRAPH, 0.002, up=unit(V3(0.75, 0, 1)), grime=0.5)
    for y in (-0.112, 0.112):
        k.beam(f(0.150, y, 0.006), f(0.312, y, 0.006), 0.012, 0.018, GRAPH, 0.003, up=X)
    # 肩の梁: 起重機と同じ I 形鋼
    I = [(-0.060, -0.075), (0.060, -0.075), (0.060, -0.058), (0.012, -0.050), (0.012, 0.050), (0.060, 0.058), (0.060, 0.075), (-0.060, 0.075), (-0.060, 0.058),
         (-0.012, 0.050), (-0.012, -0.050), (-0.060, -0.058)]
    k.prism(I, 1.02, OCHRE, (0, 0, 0.765), X, Z, hard=True, grime=0.35)
    for s in (1, -1):
        k.box((0, s * 0.510, 0.745), (0.165, 0.026, 0.200), GRAPH, 0.02)
        k.cyl((0, s * 0.49, 0.72), (0, s * 0.62, 0.72), 0.070, IRON, 16, grime=0.5)
        for x in (-0.055, 0.055):
            k.nut((x, s * 0.523, 0.81), Y * s, 0.012)
        for y in (0.20, 0.34, 0.45):
            for x in (1, -1):
                k.prism([(0, -0.055), (0.043, -0.060), (0.043, 0.060), (0, 0.055)], 0.010, OCHRE, (x * 0.011, s * y, 0.765), X * x, Z)
        k.prism([(0.30, 0.690), (0.385, 0.560), (0.50, 0.690)], 0.018, GRAPH, (-0.03, 0, 0), Y * s, Z, grime=0.3)
        for y in (0.13, 0.30):
            k.rivet((0.035, s * y, 0.840), Z, 0.011)
            k.rivet((-0.035, s * y, 0.840), Z, 0.011)
    # 背の汽缶
    B = V3(-0.300, 0, 0)
    k.lathe(B + Z * 0.03, Z, [(0, 0.12), (0.02, 0.190), (0.05, 0.215), (0.74, 0.215), (0.80, 0.196), (0.845, 0.145), (0.865, 0.07)], OXIDE, 20, grime=0.3, moss=0.05)
    for z in (0.115, 0.265, 0.575, 0.745):
        k.lathe(B + Z * (z - 0.016), Z, [(0, 0.212), (0.002, 0.2235), (0.030, 0.2235), (0.032, 0.212)], BRASS if z in (0.115, 0.745) else IRON, 20, caps=(False, False), hard=True)
    for i in range(6):
        a = math.radians(105 + i * 30)
        for z in (0.115, 0.745):
            d = V3(math.cos(a), math.sin(a), 0)
            k.rivet(B + d * 0.223 + Z * z, d, 0.0095)
    # 焚き口 = 弱点の核
    C = V3(-0.500, 0, 0.42)
    k.lathe(C, -X, [(0, 0.128), (0, 0.158), (0.046, 0.158), (0.058, 0.148), (0.058, 0.122), (0.030, 0.110)], BRASS, 20, closed=True, grime=0.3, hard=40)
    k.lathe(C, -X, [(0, 0.114), (0.018, 0.112), (0.034, 0.085), (0.044, 0.006)], CORE, 18)
    for i in range(6):
        a = TAU * (i + 0.5) / 6
        k.nut(C + V3(-0.052, 0.136 * math.cos(a), 0.136 * math.sin(a)), -X, 0.0115)
    for y in (-0.052, 0, 0.052):
        h = math.sqrt(0.118 ** 2 - y * y)
        k.beam(C + V3(-0.052, y, -h), C + V3(-0.052, y, h), 0.013, 0.012, IRON, 0.003, up=X, grime=0.6)
    # 煙突, 安全弁, 蒸気管
    k.lathe(B + V3(0.01, 0.095, 0.83), Z, [(0, 0.070), (0.03, 0.054), (0.30, 0.050), (0.302, 0.062), (0.325, 0.062), (0.327, 0.050), (0.36, 0.050), (0.36, 0.040), (0.27, 0.040)], IRON, 14,
            grime=0.5)
    k.lathe(B + V3(0.01, 0.095, 1.212), Z, [(0, 0.074), (0.006, 0.078), (0.036, 0.022), (0.040, 0.006)], IRON, 14, grime=0.4)
    for a in (30, 150, 270):
        d = V3(math.cos(math.radians(a)), math.sin(math.radians(a)), 0)
        k.beam(B + V3(0.01, 0.095, 1.17) + d * 0.046, B + V3(0.01, 0.095, 1.216) + d * 0.050, 0.010, 0.006, IRON, 0, up=d)
    v = B + V3(0.02, -0.095, 0.83)
    k.lathe(v, Z, [(0, 0.045), (0.05, 0.030), (0.055, 0.040), (0.075, 0.040), (0.08, 0.024), (0.14, 0.014)], BRASS, 10, caps=(False, True), hard=40)
    k.beam(v + V3(-0.02, 0, 0.118), v + V3(0.19, -0.02, 0.112), 0.012, 0.016, IRON, 0.002)
    k.cyl(v + V3(0.165, -0.018, 0.075), v + V3(0.165, -0.018, 0.118), 0.026, IRON, 10, ch=0.004)
    for s in (1, -1):
        k.pipe([B + V3(0.06, s * 0.150, 0.70), B + V3(0.09, s * 0.235, 0.76), B + V3(0.13, s * 0.290, 0.875), (-0.130, s * 0.36, 0.890), (-0.080, s * 0.485, 0.875), (-0.078, s * 0.505, 0.790)],
               0.019, COPPER, 7, grime=0.2)
        k.cyl((-0.145, s * 0.325, 0.884), (-0.118, s * 0.385, 0.889), 0.027, BRASS, 8)
        k.beam((0.0, s * 0.40, 0.835), (-0.112, s * 0.40, 0.872), 0.022, 0.008, IRON, 0.002)
    # 吊り上げ環
    for y in (0.17, -0.17):
        k.torus((0.0, y, 0.868), Y, 0.028, 0.0085, IRON, 12, 5)
    k.chull([(x, y, z) for z, P in (A[0], A[3], A[5]) for x, y in P])
    k.chull([B + V3(0.22 * math.cos(a), 0.22 * math.sin(a), z) for a in np.arange(8) * TAU / 8 for z in (0.03, 0.88)])
    k.cbox((0, 0, 0.765), (0.14, 1.06, 0.18))
    k.cbox((-0.545, 0, 0.42), (0.06, 0.30, 0.30))
    k.cbeam(B + V3(0.01, 0.095, 0.85), B + V3(0.01, 0.095, 1.24), 0.12, 0.12)


@mesh("SM_Sentinel_Head", remap=DARK, ao=0.14)
def _(k):
    k.lathe(-Z * 0.025, Z, [(0, 0.080), (0.018, 0.080), (0.022, 0.056), (0.034, 0.066), (0.046, 0.056), (0.058, 0.066), (0.070, 0.056), (0.110, 0.070)], LEATHER, 12, grime=0.3)
    k.lathe(Z * 0.070, Z, [(0, 0.060), (0.002, 0.080), (0.022, 0.080), (0.024, 0.060)], BRASS, 14)
    # 縦長の信号灯箱。前は二枚の頬板で挟んだ細い隙間
    S = [(0.085, oct_(-0.090, 0.060, 0.060, 0.02, 0.020)), (0.130, oct_(-0.120, 0.075, 0.078, 0.03, 0.022)), (0.385, oct_(-0.112, 0.070, 0.074, 0.03, 0.022)),
         (0.405, oct_(-0.095, 0.060, 0.062, 0.03, 0.020))]
    k.stack(S, TEAL, grime=0.2)
    for s in (1, -1):
        k.loft([[(0.060, s * 0.020, z), (x, s * 0.022, z), (x - 0.006, s * 0.034, z), (0.060, s * 0.070, z)] for z, x in ((0.115, 0.082), (0.150, 0.118), (0.350, 0.108), (0.388, 0.078))],
               GRAPH, hard=True, grime=0.25)
        for z in (0.165, 0.335):
            k.rivet((0.088, s * 0.050, z), V3(0.62, s * 0.78, 0), 0.007, BRASS)
    k.box((0.076, 0, 0.250), (0.016, 0.042, 0.215), EYE, 0.003)
    for z in (0.185, 0.250, 0.315):                # 隙間に渡したよろい板
        k.beam((0.098, -0.024, z), (0.098, 0.024, z), 0.022, 0.005, IRON, 0.001, up=unit(V3(0.45, 0, 1)))
    k.beam((0.092, 0, 0.128), (0.118, 0, 0.140), 0.060, 0.014, BRASS, 0.003)
    # 庇と通気笠
    k.stack([(0.398, oct_(-0.135, 0.150, 0.096, 0.035, 0.045)), (0.408, oct_(-0.138, 0.153, 0.099, 0.035, 0.045)), (0.445, oct_(-0.085, 0.065, 0.055, 0.025, 0.030)),
             (0.452, oct_(-0.080, 0.060, 0.050, 0.025, 0.030))], COPPER, moss=0.25, grime=0.2)
    k.lathe((-0.010, 0, 0.445), Z, [(0, 0.034), (0.022, 0.034), (0.024, 0.052), (0.032, 0.052), (0.052, 0.018), (0.056, 0.006)], BRASS, 12)
    for a in range(4):
        d = V3(math.cos(a * 1.571 + 0.4), math.sin(a * 1.571 + 0.4), 0)
        k.box((-0.010, 0, 0.457) + d * 0.033, (0.008, 0.022, 0.012), LEATHER, 0.001, frame(d), tint=0.3)
    # 左に鐘, 右に取っ手と管
    k.beam((-0.03, 0.070, 0.300), (-0.03, 0.128, 0.310), 0.018, 0.010, IRON, 0.002)
    k.gun((-0.03, 0.118, 0.306), -Z, [(0, 0.008), (0.006, 0.020), (0.040, 0.026), (0.058, 0.038), (0.058, 0.033), (0.030, 0.020)], BRASS, 12)
    k.pipe([(-0.075, -0.070, 0.190), (-0.075, -0.108, 0.200), (-0.075, -0.108, 0.330), (-0.075, -0.068, 0.340)], 0.008, IRON, 6)
    k.hose([(-0.10, -0.02, 0.150), (-0.155, -0.02, 0.120), (-0.160, -0.01, 0.040), (-0.120, 0.0, -0.02)], 0.011)
    k.chull([(x, y, z) for z, P in (S[1], (0.44, S[2][1])) for x, y in P])


@sides("SM_Sentinel_UpperArm", remap=DARK3, ao=0.18, scale=ARM)
def _(k, s):
    L = ELB / ARM
    k.cyl((0, -0.055, 0), (0, 0.055, 0), 0.095, GRAPH, 20, ch=0.008, grime=0.4)
    k.cap((0, s * 0.055, 0), Y * s, 0.064, BRASS, 0.016, 14)
    k.arc((0, s * 0.012, 0), Y, Z, 0.128, 0.144, 0.190, OCHRE, -82, 82, 9, grime=0.3, hard=True)       # 肩覆い
    k.arc((0, s * 0.012, 0), Y, Z, 0.140, 0.151, 0.022, GRAPH, -82, 82, 9, hard=True)
    for a in (-55, 0, 55):
        d = V3(math.sin(math.radians(a)), 0, math.cos(math.radians(a)))
        k.beam(d * 0.090, d * 0.130, 0.05, 0.018, GRAPH, 0.003, up=Y)
        for y in (-0.055, 0.080):
            k.rivet(d * 0.143 + Y * s * y, d, 0.010)
    for y in (-0.052, 0.052):
        k.strap(0.080, 0.066, L, 0.022, GRAPH, y, "Y", 5, ch=0.004, grime=0.3)
        k.cap((0, y + 0.012 * np.sign(y), -L), Y * np.sign(y), 0.042, BRASS, 0.012, 12)
    k.beam((0.004, 0, -0.10), (0.002, 0, -0.335), 0.088, 0.088, TEAL, 0.010, up=X, grime=0.3)
    k.ram((-0.075, 0, -0.085), (-0.052, 0, -L + 0.045), 0.030, 0.185, n=12)
    k.box((-0.070, 0, -0.100), (0.050, 0.105, 0.030), GRAPH, 0.005)
    k.hose([(-0.095, s * 0.018, -0.115), (-0.135, s * 0.030, -0.085), (-0.120, s * 0.055, 0.0), (-0.085, s * 0.040, 0.045)], 0.010)
    k.cyl((0, -0.050, -L), (0, 0.050, -L), 0.045, IRON, 12)
    k.cbox((0, s * 0.012, 0.03), (0.29, 0.19, 0.23))
    k.cbeam((0, 0, -0.05), (0, 0, -L - 0.05), 0.13, 0.16, up=X)


@mesh("SM_Sentinel_ForeArm_R", remap=DARK2, ao=0.18, scale=GUN)
def _(k):
    # 薬室箱。肘の二股は上腕の外側を抱く
    R = lambda x, w, z0, z1, c=0.022: [(x, -w + c, z0), (x, w - c, z0), (x, w, z0 + c), (x, w, z1 - c), (x, w - c, z1), (x, -w + c, z1), (x, -w, z1 - c), (x, -w, z0 + c)]
    k.loft([R(0.085, 0.080, -0.075, 0.075), R(0.105, 0.100, -0.105, 0.090), R(0.355, 0.100, -0.105, 0.090), R(0.385, 0.082, -0.085, 0.075)], GRAPH, hard=True, grime=0.3)
    for y in (-0.082, 0.082):
        k.beam((-0.060, y, 0), (0.150, y, 0), 0.026, 0.120, GRAPH, 0.012, grime=0.3)
        d = Y * np.sign(y)
        k.cap(V3(0, y, 0) + d * 0.012, d, 0.046, BRASS, 0.012, 12)
        k.rivets(V3(0.125, 0.100 * np.sign(y), -0.075), V3(0.345, 0.100 * np.sign(y), -0.075), 4, d, 0.009)
    k.box((-0.080, 0, 0), (0.035, 0.150, 0.100), IRON, 0.010)
    # 矢の回転弾倉
    M = V3(0.115, 0, 0.165)
    k.lathe(M, X, [(0, 0.080), (0.010, 0.098), (0.130, 0.098), (0.140, 0.086)], TEAL, 18, grime=0.2)
    for x in (0.028, 0.112):
        k.lathe(M + X * (x - 0.007), X, [(0, 0.096), (0.002, 0.1035), (0.012, 0.1035), (0.014, 0.096)], BRASS, 18, caps=(False, False), hard=True)
    for i in range(7):
        a = TAU * i / 7
        c = M + V3(0.136, 0.058 * math.cos(a), 0.058 * math.sin(a))
        k.lathe(c, X, [(0, 0.018), (0.020, 0.018), (0.054, 0.002)], BRASS if i % 3 else COPPER, 7, caps=(False, True))
    k.cap(M + X * 0.138, X, 0.022, IRON, 0.02, 10)
    k.beam((0.135, 0, 0.075), (0.235, 0, 0.075), 0.110, 0.050, GRAPH, 0.010)
    k.arc(M + X * 0.070, X, Z, 0.103, 0.115, 0.050, IRON, -70, 70, 7, 0.003, grime=0.4)
    # 駐退機と砲口側の案内筒
    for y in (-0.062, 0.062):
        k.ram((0.120, y, -0.128), (0.505, y, -0.128), 0.028, 0.30, TEAL, BRASS, 12)
        k.box((0.200, y, -0.112), (0.040, 0.050, 0.030), GRAPH, 0.004)
    k.lathe((0.370, 0, 0), X, [(0, 0.066), (0, 0.086), (0.060, 0.086), (0.064, 0.098), (0.092, 0.098), (0.094, 0.0615)], BRASS, 18, closed=True, grime=0.2)
    for i in range(6):
        a = TAU * (i + 0.5) / 6
        k.nut((0.463, 0.081 * math.cos(a), 0.081 * math.sin(a)), X, 0.009)
    k.hose([(0.300, -0.100, 0.030), (0.300, -0.150, 0.010), (0.200, -0.165, -0.040), (0.080, -0.140, -0.050), (0.040, -0.098, -0.030)], 0.013)
    k.pipe([(0.330, 0.102, 0.045), (0.330, 0.125, 0.050), (0.180, 0.125, 0.050), (0.180, 0.102, 0.045)], 0.009, IRON, 6)
    k.cbox((0.20, 0, 0.0), (0.56, 0.21, 0.25))
    k.cbox((0.19, 0, 0.18), (0.16, 0.21, 0.19))


@mesh("SM_Sentinel_Barrel", remap={GRAPH: IRON, LEATHER: IRON, COPPER: BRASS}, ao=0.12, scale=GUN)
def _(k):
    # 原点 = 砲身の抜け止め(前腕の先端)。後端 15 cm は案内筒の中に入る
    k.gun((-0.150, 0, 0), X, [(0, 0.0585), (0.205, 0.0585), (0.215, 0.050), (0.480, 0.044), (0.488, 0.062), (0.690, 0.074), (0.700, 0.068), (0.700, 0.034), (0.45, 0.030)], IRON, 18, grime=0.25)
    k.lathe((0.080, 0, 0), X, [(0.013 * i, 0.0605 if i % 2 else 0.0500) for i in range(11)], COPPER, 16, hard=20)      # 加熱コイル
    k.lathe((0.236, 0, 0), X, [(0, 0.044), (0.002, 0.0535), (0.020, 0.0535), (0.022, 0.044)], EYE, 16, closed=True)
    for x in (0.222, 0.258):
        k.lathe((x, 0, 0), X, [(0, 0.044), (0.001, 0.062), (0.013, 0.062), (0.014, 0.044)], BRASS, 16, caps=(False, False), hard=True)
    for i in range(6):                              # 砲口の排気溝
        a = TAU * i / 6
        d = V3(0, math.cos(a), math.sin(a))
        k.box(V3(0.450, 0, 0) + d * 0.068, (0.105, 0.017, 0.010), LEATHER, 0, np.column_stack([X, np.cross(d, X), d]), tint=0.3)
    for x in (0.372, 0.520):
        k.torus((x, 0, 0), X, 0.066 + (x > 0.4) * 0.0055, 0.007, BRASS, 16, 4)
    for y in (-0.062, 0.062):
        k.box((0.034, y, -0.128), (0.020, 0.052, 0.052), GRAPH, 0.004)
    k.box((0.034, 0, -0.092), (0.018, 0.150, 0.080), GRAPH, 0.008)
    k.cbeam((0, 0, 0), (0.55, 0, 0), 0.14, 0.14)


@mesh("SM_Sentinel_ForeArm_L", remap=DARK3, ao=0.18, scale=FORE)
def _(k):
    for y in (-0.082, 0.082):
        k.beam((-0.050, y, 0), (0.300, y * 0.9, 0), 0.024, 0.100, GRAPH, 0.010, taper=0.8, grime=0.3)
        d = Y * np.sign(y)
        k.cap(V3(0, y, 0) + d * 0.012, d, 0.044, BRASS, 0.012, 12)
        for x in (0.14, 0.24):
            k.rivet((x, y * 0.95 + d[1] * 0.011, 0.018), d, 0.009)
    k.box((0.115, 0, 0), (0.040, 0.150, 0.075), GRAPH, 0.008)
    k.box((-0.055, 0, 0), (0.028, 0.160, 0.080), IRON, 0.008)
    k.ram((0.105, 0, -0.012), (0.345, 0, -0.012), 0.036, 0.155, TEAL, BRASS, 14)
    # 盾の掛け金。落とすときは左右の爪が開く
    k.box((0.330, 0, 0), (0.050, 0.200, 0.140), GRAPH, 0.012, grime=0.3)
    for y in (-0.085, 0.085):
        k.beam((0.320, y, 0.075), (0.385, y, 0.092), 0.034, 0.030, IRON, 0.005)
        k.beam((0.320, y, -0.075), (0.385, y, -0.092), 0.034, 0.030, IRON, 0.005)
        k.nut((0.356, y, 0), X, 0.015)
    k.hose([(0.13, 0.050, 0.040), (0.10, 0.060, 0.090), (0.02, 0.050, 0.095), (-0.045, 0.03, 0.045)], 0.011)
    k.cbox((0.155, 0, 0), (0.42, 0.20, 0.16))


def shield_warp(P):
    """上の両肩を落として後ろへ倒し、裾を前へ出す"""
    P, z = P.copy(), P[..., 2]
    t = np.clip((z - 0.27) / 0.25, 0, 1)
    P[..., 1] = -0.03 + (P[..., 1] + 0.03) * (1 - 0.24 * t)
    P[..., 0] += -0.075 * t + 0.16 * np.clip(-0.36 - z, 0, 1)
    return P


@mesh("SM_Sentinel_Shield", remap={**DARK, "MI_GlassOld": GRAPH}, ao=0.20, warp=shield_warp, grime=low(-0.62, 0.2, 0.3), moss=low(-0.66, -0.15, 0.30))
def _(k):
    # 小さな水門の扉そのもの: 樫板 + 鉄の縁 + 横桁。原点 = 裏の掛け金
    Y0, Y1, Z0, Z1 = -0.40, 0.34, -0.66, 0.52
    bend = lambda y: 0.122 - 0.56 * (y + 0.03) ** 2
    bumps = [(0.12, 0.23, 0.10, 0.016), (-0.26, -0.25, 0.13, 0.020), (0.26, -0.52, 0.12, 0.028)]           # 打痕
    def sx(y, z):
        d = 0.006 * math.sin(z * 3.1 + 0.4)
        for a, b, r, h in bumps:
            d -= h * math.exp(-((y - a) ** 2 + (z - b) ** 2) / r ** 2)
        return bend(y) + d
    ys = np.linspace(Y0, Y1, 8)
    def sheet(z0, z1, x0, x1, mat, n=5, ys=ys, **kw):
        """湾曲した板。横断面を縦に積む"""
        rg = []
        for z in np.linspace(z0, z1, n):
            rg.append([(sx(y, z) + x1, y, z) for y in ys] + [(sx(y, z) + x0, y, z) for y in ys[::-1]])
        k.loft(rg, mat, hard=True, **kw)
    # 上の覗き窓を避けて三枚に分ける
    sheet(Z0, 0.300, -0.012, 0.012, OXIDE, 8, grime=0.25)
    sheet(0.395, Z1, -0.012, 0.012, OXIDE, 3, grime=0.2)
    for a, b in ((Y0, -0.20), (0.14, Y1)):
        sheet(0.290, 0.405, -0.012, 0.012, OXIDE, 2, np.linspace(a, b, 4), grime=0.2)
    sheet(0.292, 0.403, -0.010, -0.002, "MI_GlassOld", 2, np.linspace(-0.205, 0.145, 5))
    for y in (-0.115, -0.03, 0.055):
        k.beam((sx(y, 0.34) + 0.012, y, 0.285), (sx(y, 0.35) + 0.012, y, 0.410), 0.014, 0.014, IRON, 0.003, up=X)
    # 縁の鋼と横桁
    def rail(z, w, x0, x1, mat, a=Y0, b=Y1, **kw):
        yy = np.linspace(a, b, 8)
        k.loft([[(sx(y, z) + x0, y, z - w / 2), (sx(y, z) + x1, y, z - w * 0.40), (sx(y, z) + x1, y, z + w * 0.40), (sx(y, z) + x0, y, z + w / 2)] for y in yy], mat, hard=True, **kw)
    for z in (Z0 + 0.024, Z1 - 0.024):
        rail(z, 0.056, -0.022, 0.026, GRAPH, Y0 - 0.012, Y1 + 0.012, grime=0.35)
    for z in (0.268, -0.09, -0.40):
        rail(z, 0.052, 0.008, 0.038, OCHRE, Y0 + 0.02, Y1 - 0.02, grime=0.4)
        for y in np.linspace(Y0 + 0.07, Y1 - 0.07, 5):
            k.rivet((sx(y, z) + 0.038, y, z), X, 0.0120)
    rail(0.425, 0.030, 0.008, 0.024, BRASS, -0.225, 0.165)
    for y, o in ((Y0, -1), (Y1, 1)):
        zz = np.linspace(Z0, Z1, 8)
        k.loft([[(sx(y, z) - 0.022, y - 0.024, z), (sx(y, z) + 0.026, y - 0.020, z), (sx(y, z) + 0.026, y + 0.020, z), (sx(y, z) - 0.022, y + 0.024, z)] for z in zz], GRAPH, hard=True, grime=0.35)
        for z in np.linspace(Z0 + 0.13, Z1 - 0.13, 5):
            k.rivet((sx(y, z) + 0.026, y, z), X, 0.0105)
    waves(k, (sx(-0.03, 0.09) + 0.016, -0.03, 0.090), Y, Z, 0.088, BRASS, 0.010)
    # 下縁の革パッキンと裏の補強
    k.loft([[(sx(y, Z0) - 0.014, y, Z0 - 0.034 - 0.006 * math.sin(y * 23)), (sx(y, Z0) + 0.014, y, Z0 - 0.030 - 0.006 * math.sin(y * 23)), (sx(y, Z0) + 0.014, y, Z0 + 0.02), (sx(y, Z0) - 0.014, y, Z0 + 0.02)]
            for y in np.linspace(Y0 + 0.01, Y1 - 0.01, 9)], LEATHER, grime=0.7)
    for y in (-0.105, 0.065):
        for z0, z1 in ((Z0 + 0.05, 0.27),):
            k.beam((sx(y, -0.2) - 0.030, y, z0), (sx(y, 0) - 0.034, y, z1), 0.036, 0.044, GRAPH, 0.005, up=X, n=2, grime=0.4)
    for z in (0.085, -0.085):
        k.box((0.030, 0.06, z), (0.075, 0.26, 0.032), IRON, 0.006, grime=0.4)
    k.cbox((0.075, -0.03, -0.07), (0.10, 0.78, 1.22))


# ================================================================ CRAWLER  原点 = 地面。膝は上へ曲がる
CH, CU, CL, CS = 0.36, 0.34, 0.50, 0.06           # 胴の高さ, 上脚, 下脚, 足首の高さ


def hull(x, w, zt, zb, c=0.07):
    """YZ 断面: 上が丸く下が平たい管"""
    return [(x, -w + c * 0.5, zb), (x, w - c * 0.5, zb), (x, w, zb + c * 0.6), (x, w, zt - c * 1.25), (x, w - c * 0.45, zt - c * 0.42), (x, w - c * 1.35, zt),
            (x, -w + c * 1.35, zt), (x, -w + c * 0.45, zt - c * 0.42), (x, -w, zt - c * 1.25), (x, -w, zb + c * 0.6)]


def hoop(k, x, w, zt, zb, wd, t, mat, c=0.07, **kw):
    """胴を巻く帯"""
    A = np.array(hull(x, w - 0.004, zt - 0.004, zb + 0.004, c))
    B = np.array(hull(x, w + t, zt + t, zb - t, c))
    k.loft([[a - X * wd / 2, b - X * wd / 2, b + X * wd / 2, a + X * wd / 2] for a, b in zip(A, B)], mat, closed=True, hard=True, **kw)


def hip_block(k, x, s, y):
    """股関節の受け: 胴の横腹にボルト止め"""
    k.box((x, s * (y - 0.050), 0.0), (0.150, 0.036, 0.135), GRAPH, 0.012, grime=0.4)
    for a in (-0.055, 0.055):
        for z in (-0.048, 0.048):
            k.nut((x + a, s * (y - 0.032), z), Y * s, 0.0095)
        k.strap(0.036, 0.046, 0.04, 0.020, GRAPH, x + a, "X", 4, o0=s * y, o1=s * (y - 0.045), ch=0, z0=0.012, grime=0.4)
        k.cap((x + a + math.copysign(0.010, a), s * y, 0), X * np.sign(a), 0.026, BRASS, 0.010, 10)


@mesh("SM_Crawler_SegMid", remap={**DARK, ROPE: GRAPH, COPPER: BRASS}, ao=0.16, grime=low(-0.15, 0.08, 0.35))
def _(k):
    k.loft([hull(-0.215, 0.165, 0.085, -0.120), hull(-0.185, 0.185, 0.105, -0.135), hull(0.185, 0.185, 0.105, -0.135), hull(0.215, 0.165, 0.085, -0.120)], OCHRE, hard=True, grime=0.3)
    for x in (-0.165, 0.165):
        hoop(k, x, 0.185, 0.105, -0.135, 0.032, 0.009, GRAPH, grime=0.4)
        for s in (1, -1):
            for z in (-0.065, 0.0):
                k.rivet((x, s * 0.194, z), Y * s, 0.0085)
            k.rivet((x, s * 0.06, 0.114), Z, 0.0085)
    for s in (1, -1):
        hip_block(k, 0.0, s, 0.235)
    # 核の座: 真鍮の縁と鋲、発光する丸窓
    k.lathe((0.005, 0, 0.098), Z, [(0, 0.092), (0, 0.122), (0.020, 0.122), (0.026, 0.114), (0.026, 0.092)], BRASS, 18, closed=True, grime=0.3, hard=40)
    k.lathe((0.005, 0, 0.100), Z, [(0, 0.092), (0.018, 0.090), (0.050, 0.066), (0.070, 0.006)], CORE, 16, caps=(False, True))
    for a in (0, 90):
        d = V3(math.cos(math.radians(a + 45)), math.sin(math.radians(a + 45)), 0)
        k.pipe([V3(0.005, 0, 0.112) + d * 0.104 * math.cos(q) + Z * 0.066 * math.sin(q) for q in np.radians(np.linspace(0, 180, 8))], 0.0055, IRON, 4)
    # 蓋の蝶番 (後縁)
    for y in (-0.085, 0.085):
        k.box((-0.158, y, 0.118), (0.030, 0.040, 0.040), GRAPH, 0.005)
    k.cyl((-0.158, -0.120, 0.135), (-0.158, 0.120, 0.135), 0.009, BRASS, 8)
    k.box((0.160, 0, 0.115), (0.024, 0.060, 0.026), BRASS, 0.004)
    # 底のそり板と管掃除の毛
    k.box((0, 0, -0.148), (0.36, 0.20, 0.022), RUST, 0.006, grime=0.6)
    for s in (1, -1):
        k.loft([[(x, s * 0.128 - 0.016, -0.14), (x, s * 0.128 + 0.016, -0.14), (x + k.rng.normal(0, 0.003), s * 0.140 + 0.022, -0.205 + k.rng.normal(0, 0.006)),
                 (x, s * 0.140 - 0.020, -0.205 + k.rng.normal(0, 0.006))] for x in np.linspace(-0.15, 0.15, 10)], ROPE, grime=0.8)
        k.pipe([(-0.20, s * 0.150, 0.075), (-0.10, s * 0.196, 0.066), (0.10, s * 0.196, 0.066), (0.20, s * 0.150, 0.075)], 0.009, COPPER, 7)
    k.cbox((0, 0, -0.02), (0.44, 0.40, 0.25))
    k.cbox((0, 0, 0.0), (0.16, 0.56, 0.10))


@mesh("SM_Crawler_Lid", remap={BRASS: GRAPH}, ao=0.14)
def _(k):
    # 原点 = 後縁の蝶番。中空の厚板
    c, z0 = V3(0.163, 0, -0.030), 0.0
    P = np.array(rounded([(-0.150, -0.140), (0.150, -0.110), (0.150, 0.110), (-0.150, 0.140)], 0.035, 2))
    sec = lambda s, z: [(x * s + c[0], y * s, z + c[2]) for x, y in P]
    k.loft([sec(0.40, 0.092), sec(0.78, 0.078), sec(0.93, 0.030), sec(0.95, 0.0), sec(1.03, 0.0), sec(1.0, 0.038), sec(0.84, 0.090), sec(0.42, 0.108)], OXIDE, hard=True, grime=0.25)
    k.loft([[(x * 1.028 + c[0], y * 1.028, c[2] + z) for z, in ((-0.004,), (0.020,))] + [(x * 1.075 + c[0], y * 1.075, c[2] + z) for z in (0.018, -0.002)] for x, y in P], GRAPH, closed=True,
           hard=True, grime=0.4)
    for y in (-0.052, 0, 0.052):
        k.pipe([(x + c[0], y * (1 - 0.12 * (x > 0.05)), c[2] + z) for x, z in ((-0.132, 0.045), (-0.108, 0.098), (0.108, 0.098), (0.136, 0.045))], 0.0075, GRAPH, 6)
    for y in (-0.120, 0.0, 0.120):
        k.box((0.006, y, -0.002), (0.040, 0.034, 0.014), GRAPH, 0.003)
        k.cyl((0, y - 0.018, 0), (0, y + 0.018, 0), 0.015, GRAPH, 8)
    k.pipe([(0.318, -0.045, -0.010), (0.342, -0.040, 0.004), (0.342, 0.040, 0.004), (0.318, 0.045, -0.010)], 0.008, BRASS, 6)
    k.chull([(x * s + c[0], y * s, z + c[2]) for x, y in P[::2] for s, z in ((1.05, 0.0), (0.8, 0.108))])


@mesh("SM_Crawler_SegFront", remap={IRON: GRAPH, RUST: GRAPH, COPPER: BRASS, TEAL: GRAPH}, ao=0.16, grime=low(-0.16, 0.06, 0.35))
def _(k):
    # 原点 = 中胴との首。蛇腹の中心
    k.lathe((-0.055, 0, -0.012), X, [(0.018 * i, 0.128 if i % 2 else 0.106) for i in range(7)], LEATHER, 14, grime=0.5)
    k.loft([hull(0.045, 0.150, 0.080, -0.110), hull(0.075, 0.178, 0.105, -0.135), hull(0.300, 0.200, 0.125, -0.145), hull(0.365, 0.190, 0.105, -0.145), hull(0.400, 0.165, 0.070, -0.140)],
           OCHRE, hard=True, grime=0.3)
    for x, w, zt, zb in ((0.095, 0.180, 0.107, -0.136), (0.310, 0.1985, 0.123, -0.145)):
        hoop(k, x, w, zt, zb, 0.030, 0.009, GRAPH, grime=0.4)
        for s in (1, -1):
            k.rivet((x, s * (w + 0.009), -0.06), Y * s, 0.0085)
            k.rivet((x, s * 0.07, zt + 0.009), Z, 0.0085)
    for s in (1, -1):
        hip_block(k, 0.200, s, 0.245)
    # 回転刷毛の口輪
    k.lathe((0.375, 0, -0.030), X, [(0, 0.115), (0, 0.158), (0.030, 0.166), (0.078, 0.166), (0.080, 0.146), (0.030, 0.115)], IRON, 20, closed=True, grime=0.5, hard=40)
    k.cyl((0.35, 0, -0.030), (0.425, 0, -0.030), 0.052, GRAPH, 14)
    k.lathe((0.408, 0, -0.030), X, [(0, 0.160), (0.002, 0.173), (0.022, 0.173), (0.024, 0.160)], BRASS, 20, caps=(False, False), hard=True)
    # 顎の軸受けと油圧筒
    for s in (1, -1):
        for z in (-0.058, 0.002):
            k.beam((0.330, s * 0.165, z), (0.408, s * 0.215, z), 0.050, 0.014, GRAPH, 0.004)
        k.cyl((0.405, s * 0.212, -0.072), (0.405, s * 0.212, 0.016), 0.013, BRASS, 8)
        k.ram((0.255, s * 0.215, 0.045), (0.375, s * 0.232, 0.020), 0.019, 0.075, TEAL, n=10)
    # 前照灯と庇, 右に汽笛
    for y, r, x in ((0.0, 0.056, 0.352),):
        c = V3(x - 0.050, y, 0.152 - (0.056 - r) * 0.8)
        k.lathe(c, X, [(0, r * 0.45), (0.018, r * 0.95), (0.066, r * 1.06), (0.066, r * 0.88), (0.054, r * 0.86)], BRASS, 14)
        k.lathe(c + X * 0.050, X, [(0, r * 0.86), (0.008, r * 0.84), (0.020, r * 0.06)], EYE, 12, caps=(False, True))
        k.arc(c + X * 0.062, X, Z, r * 1.08, r * 1.26, 0.050, GRAPH, -72, 72, 6, hard=True)
        k.beam(c + V3(0.025, 0, -r * 0.8), V3(c[0] + 0.010, y, 0.095), 0.024, 0.030, GRAPH, 0.004)
    for z in (-0.35, 0.35):
        k.beam((0.379, z * 0.056, 0.098), (0.379, z * 0.056, 0.206), 0.005, 0.005, IRON, 0)
    k.gun((0.300, -0.105, 0.105), unit(V3(0.25, -0.1, 1)), [(0, 0.012), (0.018, 0.012), (0.020, 0.020), (0.085, 0.020), (0.092, 0.012), (0.110, 0.006)], BRASS, 10)
    k.hose([(0.300, 0.030, 0.152), (0.240, 0.030, 0.165), (0.170, 0.050, 0.135), (0.150, 0.055, 0.105)], 0.008)
    k.hose([(0.305, -0.105, 0.112), (0.260, -0.120, 0.132), (0.190, -0.110, 0.128), (0.130, -0.095, 0.100)], 0.009, COPPER)
    k.box((0.215, 0, -0.156), (0.29, 0.19, 0.022), RUST, 0.006, grime=0.6)
    k.cbox((0.22, 0, -0.01), (0.36, 0.40, 0.27))
    k.cbox((0.20, 0, 0.0), (0.16, 0.58, 0.10))
    k.cbox((0.335, 0, 0.155), (0.10, 0.26, 0.10))


@mesh("SM_Crawler_SegRear", remap={IRON: GRAPH, RUST: GRAPH}, ao=0.16, grime=low(-0.15, 0.06, 0.35))
def _(k):
    k.lathe((0.055, 0, -0.012), -X, [(0, 0.095)] + [(0.011 * i + 0.006, 0.128 if i % 2 else 0.108) for i in range(10)] + [(0.120, 0.095)], LEATHER, 16, grime=0.5)
    k.loft([hull(-0.045, 0.150, 0.080, -0.110), hull(-0.075, 0.175, 0.100, -0.135), hull(-0.300, 0.170, 0.090, -0.130), hull(-0.420, 0.125, 0.040, -0.105, 0.05), hull(-0.450, 0.095, 0.010, -0.085, 0.04)],
           OCHRE, hard=True, grime=0.35)
    for x, w, zt, zb in ((-0.095, 0.176, 0.101, -0.136), (-0.305, 0.171, 0.091, -0.131)):
        hoop(k, x, w, zt, zb, 0.030, 0.009, GRAPH, grime=0.4)
        for s in (1, -1):
            k.rivet((x, s * (w + 0.009), -0.06), Y * s, 0.0085)
    for s in (1, -1):
        hip_block(k, -0.200, s, 0.235)
    # ホース巻き胴
    c = V3(-0.225, 0.015, 0.175)
    k.cyl(c - Y * 0.095, c + Y * 0.095, 0.040, IRON, 12, grime=0.4)
    for y in (-0.098, 0.098):
        k.lathe(c + Y * (y - 0.0045), Y, [(0, 0.098), (0.009, 0.098)], OXIDE, 18, grime=0.3)
        k.box(V3(-0.225, 0.015 + y * 1.18, 0.125), (0.050, 0.012, 0.120), GRAPH, 0.004)
        k.cap(c + Y * y * 1.25, Y * np.sign(y), 0.022, BRASS, 0.010, 10)
    k.lathe(c - Y * 0.092, Y, [(0.0184 * i, (0.083 if i < 7 else 0.069) if i % 2 else (0.068 if i < 7 else 0.052)) for i in range(11)], LEATHER, 14, grime=0.5, hard=70)
    k.hose([c + V3(-0.070, 0.055, -0.02), (-0.330, 0.075, 0.115), (-0.400, 0.060, 0.085), (-0.450, 0.025, 0.040), (-0.485, 0.0, -0.020)], 0.0165, m=4)
    # 尾の管継手と排気管
    k.lathe((-0.440, 0, -0.035), -X, [(0, 0.062), (0.014, 0.062), (0.016, 0.038), (0.060, 0.034), (0.062, 0.046), (0.090, 0.046), (0.092, 0.034), (0.060, 0.026)], BRASS, 12)
    for i in range(3):
        a = TAU * i / 3 + 0.3
        k.box((-0.516, 0.048 * math.cos(a), -0.035 + 0.048 * math.sin(a)), (0.022, 0.014, 0.014), BRASS, 0.002)
    k.gun((-0.130, -0.125, 0.070), unit(V3(-0.45, -0.25, 1)), [(0, 0.024), (0.02, 0.018), (0.13, 0.018), (0.132, 0.024), (0.158, 0.026), (0.158, 0.019), (0.10, 0.014)], IRON, 10, grime=0.7)
    k.lathe((-0.115, 0.100, 0.075), Z, [(0, 0.028), (0.012, 0.028), (0.014, 0.018), (0.042, 0.018), (0.044, 0.026), (0.058, 0.024)], BRASS, 8, caps=(False, True), hard=40)
    k.box((-0.200, 0, -0.146), (0.26, 0.18, 0.022), RUST, 0.006, grime=0.6)
    k.cbox((-0.245, 0, -0.02), (0.40, 0.36, 0.24))
    k.cbox((-0.200, 0, 0.0), (0.16, 0.56, 0.10))
    k.cbox((-0.225, 0.015, 0.175), (0.20, 0.25, 0.20))


@mesh("SM_Crawler_Brush", remap={IRON: GRAPH}, ao=0.08)
def _(k):
    # 原点 = 回転軸の付け根。+X へ伸びる
    k.lathe((-0.010, 0, 0), X, [(0, 0.045), (0.030, 0.052), (0.115, 0.044), (0.120, 0.030)], GRAPH, 14, grime=0.4)
    for x, r, n, m in ((0.026, 0.150, 23, RUST), (0.056, 0.138, 21, BRASS), (0.086, 0.116, 17, RUST)):        # 毛束の輪: 外周が乱れる
        P = []
        for i in range(n):
            for q, h in ((-0.22, 0.80), (0.12, 1.0)):
                a = (i + q + k.rng.normal(0, 0.05)) * TAU / n
                P.append((r * (h + k.rng.normal(0, 0.025)) * math.cos(a), r * (h + k.rng.normal(0, 0.025)) * math.sin(a)))
        k.prism(P, 0.022, m, (x, 0, 0), Y, Z, grime=0.5)
    for i in range(4):                               # 超硬の削り刃
        a = TAU * i / 4
        d, q = V3(0, math.cos(a), math.sin(a)), V3(0, -math.sin(a), math.cos(a))
        k.loft([[X * 0.105 + d * 0.012 - q * 0.010, X * 0.105 + d * 0.012 + q * 0.012, X * 0.150 + d * 0.012 + q * 0.008, X * 0.156 + d * 0.012 - q * 0.004],
                [X * 0.108 + d * 0.060 + q * 0.004, X * 0.108 + d * 0.060 + q * 0.022, X * 0.142 + d * 0.056 + q * 0.018, X * 0.148 + d * 0.056 + q * 0.008],
                [X * 0.112 + d * 0.092 + q * 0.024, X * 0.112 + d * 0.090 + q * 0.032, X * 0.126 + d * 0.086 + q * 0.030, X * 0.128 + d * 0.088 + q * 0.026]], IRON, hard=True)
    k.lathe((0.110, 0, 0), X, [(0, 0.034), (0.030, 0.030), (0.036, 0.020), (0.075, 0.006), (0.080, 0.002)], BRASS, 10)
    k.cbox((0.065, 0, 0), (0.15, 0.25, 0.25))


@sides("SM_Crawler_Jaw", remap={GRAPH: IRON, BRASS: IRON}, ao=0.10, scale=1.36)
def _(k, s):
    # 原点 = 縦の軸。内側に鋸歯のある鎌
    out = [(-0.022, 0.020), (0.030, 0.040), (0.095, 0.040), (0.160, 0.016), (0.215, -0.034), (0.246, -0.100), (0.252, -0.128)]
    ins = [(0.232, -0.112), (0.216, -0.098), (0.214, -0.074), (0.196, -0.066), (0.190, -0.046), (0.170, -0.042), (0.160, -0.022), (0.140, -0.022), (0.126, -0.008), (0.104, -0.010),
           (0.088, 0.000), (0.040, -0.012), (0.0, -0.028), (-0.024, -0.014)]
    P = np.array(out + ins) * V3(1, s)[:2]
    k.prism(P, 0.026, IRON, (0, 0, -0.030), X, Y, 0.004, hard=True, grime=0.3)
    Q = np.array([(-0.012, 0.030), (0.030, 0.052), (0.095, 0.052), (0.155, 0.030), (0.150, 0.014), (0.095, 0.026), (0.030, 0.022), (-0.012, 0.008)]) * V3(1, s)[:2]
    k.prism(Q, 0.044, OXIDE, (0, 0, -0.030), X, Y, 0.004, hard=True, grime=0.35)
    k.cyl((0, 0, -0.056), (0, 0, -0.004), 0.030, GRAPH, 12, ch=0.004)
    for x, y in ((0.045, 0.036), (0.095, 0.038), (0.135, 0.028)):
        k.rivet((x, s * y, -0.008), Z, 0.0075, BRASS)
    k.chull([(x, y, z) for x, y in P[[0, 1, 2, 4, 6, 7, 12, 19]] for z in (-0.045, -0.012)])


@sides("SM_Crawler_LegUpper", remap=DARK3, ao=0.10)
def _(k, s):
    # +Y*s が上面 (膝の頂点側)
    for x in (-0.034, 0.034):
        k.strap(0.040, 0.036, CU, 0.013, GRAPH if x < 0 else OCHRE, x, "X", 4, ch=0, grime=0.3)
        k.cap((x + math.copysign(0.006, x), 0, -CU), X * np.sign(x), 0.024, BRASS, 0.009, 8)
    k.cyl((-0.042, 0, 0), (0.042, 0, 0), 0.034, IRON, 10, grime=0.5)
    k.beam((0, -s * 0.004, -0.062), (0, -s * 0.004, -CU + 0.055), 0.058, 0.050, OCHRE, 0.008, up=Y * s, grime=0.3)
    k.ram((0, s * 0.052, -0.050), (0, s * 0.052, -CU + 0.052), 0.0195, 0.150, TEAL, n=8)
    k.box((0, s * 0.036, -0.066), (0.044, 0.036, 0.022), GRAPH, 0.004)
    k.box((0, s * 0.050, -CU + 0.048), (0.052, 0.024, 0.024), IRON, 0.004)
    P = [V3(0, s * 0.050, -CU + 0.048)] + [V3(0, s * 0.047 * math.cos(a), -CU - 0.047 * math.sin(a)) for a in np.radians((-25, 15, 55))]
    for a, b in zip(P[:-1], P[1:]):
        k.beam(a, b, 0.026, 0.008, IRON, 0, up=unit(np.cross(X, b - a)), grime=0.5)
    k.hose([(0.018, s * 0.030, 0.010), (0.046, s * 0.040, -0.06), (0.046, s * 0.020, -0.20), (0.030, s * 0.010, -CU + 0.03)], 0.0065, m=2)
    k.cbeam((0, s * 0.01, 0.03), (0, s * 0.01, -CU - 0.03), 0.10, 0.12, up=Y)


@sides("SM_Crawler_LegLower", remap=DARK, ao=0.10)
def _(k, s):
    k.cyl((-0.027, 0, 0), (0.027, 0, 0), 0.038, IRON, 12, grime=0.4)
    R = lambda w, y0, y1, z, c: [(-w, s * (y0 + c), z), (-w + c, s * y0, z), (w - c, s * y0, z), (w, s * (y0 + c), z), (w, s * (y1 - c), z), (w - c, s * y1, z), (-w + c, s * y1, z), (-w, s * (y1 - c), z)]
    k.loft([R(0.024, -0.024, 0.030, -0.012, 0.006), R(0.026, -0.026, 0.046, -0.080, 0.008), R(0.024, -0.020, 0.040, -0.230, 0.008), R(0.019, -0.017, 0.022, -0.345, 0.006)], GRAPH, hard=True, grime=0.35)
    k.loft([[(-0.030, s * 0.030, z), (-0.018, s * y, z), (0.018, s * y, z), (0.030, s * 0.030, z)] for z, y in ((-0.050, 0.046), (-0.090, 0.062), (-0.240, 0.054), (-0.310, 0.034))], OCHRE,
           hard=True, grime=0.35)
    for z, y in ((-0.105, 0.062), (-0.225, 0.055)):
        k.rivet((0, s * y, z), Y * s, 0.0085)
    k.lathe((0, 0, -0.325), -Z, [(0, 0.022), (0.022, 0.024), (0.024, 0.028), (0.042, 0.027)], BRASS, 10, caps=(False, True))
    k.cyl((0, 0, -0.36), (0, 0, -0.475), 0.0135, IRON, 8, caps=(False, False), grime=0.2)
    k.lathe((0, 0, -0.462), -Z, [(0, 0.015), (0.012, 0.025), (0.046, 0.025), (0.060, 0.012)], IRON, 10, grime=0.4)
    k.cbeam((0, s * 0.012, 0.02), (0, s * 0.005, -CL), 0.065, 0.075, up=Y)


@mesh("SM_Crawler_Foot", remap=DARK, ao=0.07, grime=low(-0.06, 0.0, 0.4), moss=low(-0.06, -0.02, 0.4))
def _(k):
    k.lathe((0, 0, 0.022), -Z, [(0, 0.030), (0.020, 0.038), (0.034, 0.050), (0.054, 0.053)], GRAPH, 12, grime=0.4)
    k.lathe((0, 0, -0.030), -Z, [(0, 0.044), (0.024, 0.044), (0.030, 0.036)], LEATHER, 12, caps=(False, True), grime=0.6)
    for i in range(3):
        a = TAU * i / 3
        d = V3(math.cos(a), math.sin(a), 0)
        k.beam(d * 0.040 - Z * 0.012, d * 0.074 - Z * 0.018, 0.024, 0.020, IRON, 0.004)
        k.beam(d * 0.070 - Z * 0.014, d * 0.092 - Z * 0.060, 0.022, 0.018, IRON, 0, taper=0.25)
    k.cbox((0, 0, -0.025), (0.14, 0.14, 0.07))


# ================================================================ 組み立て (Blender 座標, m)
def P_(name, mesh_, parent=None, attach=(0, 0, 0), kind=None, axis=X, lo=0.0, hi=0.0):
    return dict(name=name, mesh=mesh_, parent=parent, attach=V3(*attach), kind=kind, axis=V3(*axis), lo=lo, hi=hi)


def devices():
    D = {}
    p = [P_("Body", "SM_Drone_Body")]
    for i, d in enumerate(DUCT):
        n = ("FL", "FR", "RL", "RR")[i]
        p.append(P_("Rotor" + n, "SM_Drone_Rotor", "Body", V3(*d) + Z * 0.004, "rotate", Z if i in (0, 3) else -Z, 0, 360))
    p += [P_("Eye", "SM_Drone_Eye", "Body", (0.158, 0, -0.03), "rotate", Z, -35, 35),
          P_("ShieldL", "SM_Drone_Shield_L", "Body", (0.043, 0.246, -0.08), "rotate", Z, 0, 70),
          P_("ShieldR", "SM_Drone_Shield_R", "Body", (0.043, -0.246, -0.08), "rotate", -Z, 0, 70)]
    D["DRONE"] = dict(ja="見張り番", parts=p, legs=[], origin="body centre",
                      points=dict(muzzle=("Body", (0.360, 0, -0.205)), eye=("Eye", (0.241, 0, -0.03)), core=("Body", (-0.218, 0, -0.02)), center=("Body", (0, 0, -0.03)),
                                  gun_hub=("Body", (0.15, 0, -0.205)), smoke=("Body", (0, 0, 0.27))),
                      weak=[("Body", (-0.220, 0, -0.02), 0.125)])
    A = SHO - Z * SLEW
    p = [P_("Pelvis", "SM_Sentinel_Pelvis", None, (0, 0, HIP[2])),
         P_("Torso", "SM_Sentinel_Torso", "Pelvis", (0, 0, SLEW - HIP[2]), "rotate", Z, -100, 100),
         P_("Head", "SM_Sentinel_Head", "Torso", (0.135, 0, 0.735), "rotate", Z, -70, 70),
         P_("UpperArmR", "SM_Sentinel_UpperArm_R", "Torso", A * V3(1, -1, 1), "rotate", -Y, -35, 70),
         P_("ForeArmR", "SM_Sentinel_ForeArm_R", "UpperArmR", (0, 0, -ELB), "rotate", -Y, -50, 60),
         P_("BarrelR", "SM_Sentinel_Barrel", "ForeArmR", (0.420 * GUN, 0, 0), "translate", -X, 0, 0.14),
         P_("UpperArmL", "SM_Sentinel_UpperArm_L", "Torso", A, "rotate", -Y, -35, 70),
         P_("ForeArmL", "SM_Sentinel_ForeArm_L", "UpperArmL", (0, 0, -ELB), "rotate", -Y, -50, 60),
         P_("Shield", "SM_Sentinel_Shield", "ForeArmL", (0.360 * FORE, -0.11, 0))]
    legs = []
    for s, n in ((1, "L"), (-1, "R")):
        m = V3(1, s, 1)
        h = HIP * m
        p += [P_("Hip" + n, "SM_Sentinel_Hip_" + n, "Pelvis", (0, s * HIP[1], 0), "rotate", X, -20, 20),
              P_("Thigh" + n, "SM_Sentinel_Thigh_" + n, "Pelvis", (0, s * HIP[1], 0), "ik", Y, -70, 80),
              P_("Shin" + n, "SM_Sentinel_Shin_" + n, "Thigh" + n, (0, 0, -KNEE), "ik", Y, -140, 0),
              P_("Foot" + n, "SM_Sentinel_Foot_" + n, "Shin" + n, (0, 0, -ANK), "ik", Y, -45, 45)]
        legs.append(dict(hip=h, foot=V3(0.02, s * 0.40, SOLE), upper=KNEE, lower=ANK, sole=SOLE, pole=V3(-1, s * 0.10, 0), group=0 if s > 0 else 1, parent="Pelvis",
                         parts=["Thigh" + n, "Shin" + n, "Foot" + n]))
    D["SENTINEL"] = dict(ja="歩哨番", parts=p, legs=legs, origin="ground under the pelvis",
                         points=dict(muzzle=("BarrelR", (0.972 * GUN, -SHO[1], SHO[2] - ELB)), eye=("Head", (0.265, 0, SLEW + 0.735 + 0.25)), core=("Torso", (-0.545, 0, SLEW + 0.42)),
                                     center=("Torso", (0, 0, SLEW + 0.35)), smoke=("Torso", (-0.29, 0.095, SLEW + 1.26)), shield=("Shield", (0.360 * FORE + 0.13, SHO[1] - 0.14, SHO[2] - ELB - 0.05))),
                         weak=[("Torso", (-0.535, 0, 0.42), 0.16)])
    p = [P_("SegMid", "SM_Crawler_SegMid", None, (0, 0, CH)),
         P_("Lid", "SM_Crawler_Lid", "SegMid", (-0.158, 0, 0.135), "rotate", -Y, 0, 105),
         P_("SegFront", "SM_Crawler_SegFront", "SegMid", (0.262, 0, 0), "rotate", Z, -22, 22),
         P_("SegRear", "SM_Crawler_SegRear", "SegMid", (-0.262, 0, 0), "rotate", Z, -22, 22),
         P_("Brush", "SM_Crawler_Brush", "SegFront", (0.420, 0, -0.030), "rotate", X, 0, 360),
         P_("JawL", "SM_Crawler_Jaw_L", "SegFront", (0.405, 0.212, 0.0), "rotate", Z, -8, 48),
         P_("JawR", "SM_Crawler_Jaw_R", "SegFront", (0.405, -0.212, 0.0), "rotate", -Z, -8, 48)]
    legs = []
    for r, (seg, sx, lx, y, fx) in enumerate((("SegFront", 0.262, 0.200, 0.245, 0.640), ("SegMid", 0, 0, 0.235, 0.010), ("SegRear", -0.262, -0.200, 0.235, -0.620))):
        for s, n in ((1, "L"), (-1, "R")):
            t = "FMR"[r] + n
            p += [P_("Upper" + t, "SM_Crawler_LegUpper_" + n, seg, (lx, s * y, 0), "ik", X, -150, 150),
                  P_("Lower" + t, "SM_Crawler_LegLower_" + n, "Upper" + t, (0, 0, -CU), "ik", X, -150, 150),
                  P_("Foot" + t, "SM_Crawler_Foot", "Lower" + t, (0, 0, -CL), "ik", X, -60, 60)]
            legs.append(dict(hip=V3(sx + lx, s * y, CH), foot=V3(fx, s * (0.66 if r != 1 else 0.70), CS), upper=CU, lower=CL, sole=CS, pole=V3(0, s * 0.15, 1), group=(r + (s < 0)) % 2,
                             parent=seg, parts=["Upper" + t, "Lower" + t, "Foot" + t]))
    D["CRAWLER"] = dict(ja="這い番", parts=p, legs=legs, origin="ground under the middle segment",
                        points=dict(muzzle=("SegFront", (0.86, 0, CH - 0.03)), eye=("SegFront", (0.632, 0, CH + 0.152)), core=("SegMid", (0.005, 0, CH + 0.14)), center=("SegMid", (0, 0, CH)),
                                    bite=("SegFront", (0.90, 0, CH - 0.03)), smoke=("SegRear", (-0.46, -0.16, CH + 0.22))),
                        weak=[("SegMid", (0.005, 0, 0.135), 0.13)])
    return D


def rest_world(parts):
    """静止姿勢 (回転なし) での部品原点"""
    W = {}
    for p in parts:
        W[p["name"]] = p["attach"] + (W[p["parent"]] if p["parent"] else 0)
    return W


def ue_axis(a, kind):
    a = [a[0], -a[1], a[2]] if kind == "translate" else [-a[0], a[1], -a[2]]
    return [round(float(v), 4) + 0.0 for v in a]


def write_devices(D, info):
    for i, d in D.items():
        W = rest_world(d["parts"])
        J = dict(id=i, display_ja=d["ja"], origin=d["origin"], parts=[], points={}, points_local={}, legs=[], weakpoints=[])
        for p in d["parts"]:
            mv = p["kind"] in ("rotate", "translate")
            k = 100.0 if p["kind"] == "translate" else 1.0
            ax = ue_axis(p["axis"], p["kind"]) if p["kind"] else None
            J["parts"].append(dict(name=p["name"], mesh=p["mesh"], parent=p["parent"], attach=ue_loc(p["attach"]),
                                   motion=dict(type=p["kind"], axis=ax, min=round(p["lo"] * k, 3), max=round(p["hi"] * k, 3)) if mv else None,
                                   ik=p["kind"] == "ik", axis=ax, limits=[round(p["lo"] * k, 3), round(p["hi"] * k, 3)] if p["kind"] else None))
        for n, (q, v) in d["points"].items():
            J["points"][n] = ue_loc(v)
            J["points_local"][n] = dict(part=q, p=ue_loc(V3(*v) - W[q]))
        for n, l in enumerate(d["legs"]):
            J["points"][f"hip_{n}"], J["points"][f"foot_{n}"] = ue_loc(l["hip"]), ue_loc(l["foot"])
            J["legs"].append(dict(hip=ue_loc(l["hip"]), foot=ue_loc(l["foot"]), upper=round(l["upper"] * 100, 3), lower=round(l["lower"] * 100, 3), sole=round(l["sole"] * 100, 3),
                                  pole=[round(float(v), 4) + 0.0 for v in l["pole"] / np.linalg.norm(l["pole"]) * V3(1, -1, 1)], group=l["group"], parent=l["parent"], parts=l["parts"]))
        for q, c, r in d["weak"]:
            J["weakpoints"].append(dict(part=q, center=ue_loc(c), radius=round(r * 100, 2)))
        write_json(f"enemies/{i}.json", J)
    kp = DATA / "kit" / "gen_enemies.json"
    old = json.loads(kp.read_text()) if kp.exists() else {}
    for n, v in info.items():
        old[n] = dict(wall="Metal", floor="Metal", flags=["NoHook", "NoWallRun"], hooks=[], perch=[], tris=v["tris"], size=v["size_cm"])
    write_json("kit/gen_enemies.json", {n: old[n] for n in BUILD if n in old})


# ================================================================ 姿勢 (JSON だけから組む = 数値の検算を兼ねる)
def ub(p):
    return Vector((p[0] / 100, -p[1] / 100, p[2] / 100))


def pose(J, obs, root, motion=None, feet=None, pitch=None):
    """root = 胴の行列 (足以外が従う)。feet = {脚番号: 足首の位置 (地面座標)}。UE 側と同じ 2 円の解"""
    motion, feet, pitch = motion or {}, feet or {}, pitch or {}
    W = {}
    leg_of = {n: i for i, l in enumerate(J["legs"]) for n in l["parts"]}
    for p in J["parts"]:
        M = (W[p["parent"]] if p["parent"] else root["body"]) @ Matrix.Translation(ub(p["attach"]))
        n = p["name"]
        if n in leg_of:
            l = J["legs"][leg_of[n]]
            j = l["parts"].index(n)
            if j == 0:
                H = M.translation
                T = Vector(feet.get(leg_of[n], root["ground"] @ ub(l["foot"])))
                U, L = l["upper"] / 100, l["lower"] / 100
                D = T - H
                r = min(D.length, (U + L) * 0.999)
                d = D.normalized()
                al = (U * U - L * L + r * r) / (2 * r)
                q = root["body"].to_3x3() @ Vector((l["pole"][0], -l["pole"][1], l["pole"][2]))
                q = (q - d * q.dot(d)).normalized()
                K = H + d * al + q * math.sqrt(max(U * U - al * al, 0))
                l["_k"] = (H, K, H + d * r)
            A, B = l["_k"][j:j + 2] if j < 2 else (l["_k"][2], None)
            f = (root["body"] if j < 2 else root["ground"]).to_3x3() @ Vector((1, 0, 0))
            z = (A - B).normalized() if j < 2 else root["ground"].to_3x3() @ Vector((0, 0, 1))
            x = (f - z * f.dot(z)).normalized()
            y = z.cross(x)
            M = Matrix((x, y, z)).transposed().to_4x4()
            M.translation = A
            if j == 2 and leg_of[n] in pitch:
                M = M @ Matrix.Rotation(math.radians(pitch[leg_of[n]]), 4, "Y")
        elif n in motion and p["motion"]:
            m = p["motion"]
            for m, v in ([(m, motion[n])] if not isinstance(motion[n], tuple) else [(dict(type="rotate", axis=a), v) for a, v in motion[n]]):
                a = m["axis"]
                M = M @ (Matrix.Translation(ub(a) * v) if m["type"] == "translate" else Matrix.Rotation(math.radians(v), 4, Vector((-a[0], a[1], -a[2]))))
        W[n] = M
        o = bpy.data.objects.new("I_" + n, obs[p["mesh"]].data)
        link(o)
        o.matrix_world = M
    return W


def at(x, y, yaw=0.0, z=0.0, pit=0.0, roll=0.0):
    return Matrix.Translation((x, y, z)) @ Matrix.Rotation(math.radians(yaw), 4, "Z") @ Matrix.Rotation(math.radians(pit), 4, "Y") @ Matrix.Rotation(math.radians(roll), 4, "X")


def lineup(i, J, obs):
    """立ち・移動・攻撃を横一列に置く"""
    out = []

    def put(x, y, yaw, dz=0.0, pit=0.0, roll=0.0, off=None, lift=None, **m):
        g = at(x, y, yaw)
        b = at(x, y, yaw, dz, pit, roll)
        F, Pt = {}, {}
        for n, o in (off or {}).items():
            F[n] = g @ (ub(J["legs"][n]["foot"]) + Vector(o[:3]))
            if len(o) > 3:
                Pt[n] = o[3]
        out.append(pose(J, obs, dict(body=b, ground=g), m, F, Pt))
    if i == "DRONE":
        put(0, 2.75, 158, 2.05, 6, 4, RotorFL=30, RotorFR=8, RotorRL=60, RotorRR=45, ShieldL=30, ShieldR=30)
        put(0, 1.4, -8, 2.0, 0, 2, RotorFL=20, RotorFR=50, RotorRL=10, RotorRR=33)
        put(0.1, 0, 14, 2.15, 17, -9, RotorFL=44, RotorFR=12, RotorRL=70, RotorRR=25, Eye=-12)
        put(0.3, -1.3, 22, 1.85, 9, 0, RotorFL=5, RotorFR=60, RotorRL=40, RotorRR=15, Eye=6, ShieldL=62, ShieldR=62)
    elif i == "SENTINEL":
        put(0, 4.4, 152, Torso=6, UpperArmR=14, ForeArmR=-8)
        put(0, 2.3, -6, Head=8)
        put(0.2, 0, 10, -0.045, 5, 2, {0: (0.44, 0, 0.13, 10), 1: (-0.36, 0, 0.055, 22)}, Torso=-6, UpperArmR=18, ForeArmR=-22, UpperArmL=-8, ForeArmL=4, Head=-4)
        put(0.3, -2.3, 20, -0.10, 3, 0, {0: (0.22, 0.03, 0), 1: (-0.26, -0.04, 0)}, Torso=8, UpperArmR=26, ForeArmR=-16, BarrelR=9, UpperArmL=30, ForeArmL=-26, Head=-6)
    else:
        put(0, 2.95, 150, Lid=100, SegRear=6)
        put(0, 1.42, -10)
        put(0.1, 0, 12, 0.01, -3, 2, {0: (0.13, 0, 0.09), 1: (-0.12, 0, 0), 2: (-0.13, 0, 0), 3: (0.12, 0, 0.08), 4: (0.12, 0, 0.09), 5: (-0.1, 0, 0)}, SegFront=9, SegRear=-8, Brush=30, JawL=20, JawR=20)
        put(0.2, -1.5, 22, 0.17, -24, 0, {0: (0.16, 0.05, 0.42), 1: (0.20, -0.05, 0.36)}, Lid=95, Brush=10, JawL=46, JawR=46, SegFront=-4, SegRear=6)
    return out


# ================================================================ アトラス
ROUND = 0.0022                                   # 焼き込む角の丸み (m)
ATLAS = {"DRONE": ("Drone", 2048), "SENTINEL": ("Sentinel", 4096), "CRAWLER": ("Crawler", 2048)}
TWIN = re.compile(r"_R$")


def lead(D, i):
    """アトラスに場所を取る部品 (鏡写しの右側は左と共有)"""
    out = []
    for p in D[i]["parts"]:
        n = p["mesh"]
        n = TWIN.sub("_L", n) if TWIN.sub("_L", n) in BUILD and "ForeArm" not in n else n
        if n not in out:
            out.append(n)
    return out


def pack(obs, size, gap=5):
    """実寸の展開を 1 枚へ詰める。奥まった島は小さく、発光面は点にする"""
    for ob in obs:
        me = ob.data
        lay = me.uv_layers["Atlas"].uv
        uv = np.empty(len(me.loops) * 2)
        lay.foreach_get("vector", uv)
        uv = uv.reshape(-1, 2)
        op, ar = np.empty(len(me.polygons)), np.empty(len(me.polygons))
        me.attributes["open"].data.foreach_get("value", op)
        me.polygons.foreach_get("area", ar)
        first = np.array([p.loop_start for p in me.polygons])
        poly = np.repeat(np.arange(len(me.polygons)), [p.loop_total for p in me.polygons])
        key = np.round(uv[first, 1] / 20.0).astype(int) * 4 + np.round(uv[first, 0] / 50.0).astype(int)
        glow = [i for i, m in enumerate(me.materials) if m.name in (CORE, EYE)]
        w = np.empty(len(key))
        for k in np.unique(key):
            s = key == k
            w[s] = np.clip(0.55 + 3.0 * (op[s] * ar[s]).sum() / max(ar[s].sum(), 1e-9), 0.55, 1.0)
        w[np.isin([p.material_index for p in me.polygons], glow)] = 0.02
        lay.foreach_set("vector", (uv * w[poly][:, None]).ravel().astype(np.float32))
        me.uv_layers.active = me.uv_layers["Atlas"]
    select_only(obs)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.select_all(action="SELECT")
    bpy.ops.uv.pack_islands(rotate=True, rotate_method="CARDINAL", scale=True, margin_method="FRACTION", margin=gap / size, shape_method="AABB")
    bpy.ops.object.mode_set(mode="OBJECT")


def density(obs, size):
    """px/cm の面積平均と、面積の 95% が超える値"""
    d, a = [], []
    for ob in obs:
        me = ob.data
        uv = me.uv_layers["Atlas"].uv
        glow = {i for i, m in enumerate(me.materials) if m.name in (CORE, EYE)}
        me.calc_loop_triangles()
        for q in me.loop_triangles:
            if q.material_index in glow or q.area < 1e-7:
                continue
            x, y, z = (np.array(uv[i].vector) for i in q.loops)
            u, v = y - x, z - x
            d.append(math.sqrt(abs(u[0] * v[1] - u[1] * v[0]) / 2 / q.area) * size / 100)
            a.append(q.area)
    d, a = np.array(d), np.array(a)
    o = np.argsort(d)
    return (d * a).sum() / a.sum(), d[o][np.searchsorted(np.cumsum(a[o]), 0.05 * a.sum())], (d * d * a).sum() * 1e4 / size ** 2


def bake(name, obs, size, spp):
    """各部品を離して置き、BC / ORM / N を焼いて隙間を隣の色で埋める"""
    from PIL import Image
    from scipy import ndimage
    keep = {}
    for i, ob in enumerate(obs):
        keep[ob] = list(ob.data.materials)
        for j, m in enumerate(keep[ob]):
            s = "SRC_" + m.name
            ob.data.materials[j] = bpy.data.materials.get(s) or bake_mat(m.name)
        ob.location = (i * 6.0, 40, 0)
    bpy.context.view_layer.update()
    fs = bake_atlas(obs, name, size, spp, margin=0, out_dir=PREVIEW)
    fill = None
    for tag in ("BC", "ORM", "N"):
        im = np.array(Image.open(fs[tag]).convert("RGB"))
        if fill is None:                                    # 焼かれなかった画素 = 初期色のまま
            void = np.all(im == np.array(VOID), axis=2)
            fill = ndimage.distance_transform_edt(void, return_distances=False, return_indices=True)
            print(f"T_{name}: filled {100 * (1 - void.mean()):.1f} %", flush=True)
        out = Image.fromarray(im[tuple(fill)])
        f = TEX / f"T_{name}_{tag}.jpg"
        out.save(f, quality=92, subsampling=0)
        fs[tag].unlink()
        print(f"  {f.name} {size}px {f.stat().st_size // 1024} KB", flush=True)
    for ob, ms in keep.items():
        for j, m in enumerate(ms):
            ob.data.materials[j] = m
        ob.location = (0, 0, 0)


VOID = (51, 51, 51)                                     # bake_atlas の BC の初期色 0.2


def dress(ob, name, source=False):
    """アトラスの UV だけを残し、スロットを MI_<敵> と発光材質にまとめる"""
    me = ob.data
    if source:
        return
    me.uv_layers.remove(me.uv_layers["UVMap"])
    me.uv_layers["Atlas"].name = "UVMap"
    me.uv_layers.active = me.uv_layers[0]
    me.uv_layers[0].active_render = True
    old = [m.name for m in me.materials]
    new = [tex_mat("MI_" + name, name, vcol=False)] + [kit_mat(m) for m in (CORE, EYE) if m in old]
    to = [next((j for j, m in enumerate(new) if m.name == o), 0) for o in old]
    idx = [to[p.material_index] for p in me.polygons]
    me.materials.clear()
    for m in new:
        me.materials.append(m)
    me.polygons.foreach_set("material_index", idx)
    me.attributes.remove(me.attributes["open"])
    me.update()


# ================================================================ 撮影
def scene_context():
    k = Part("CTX_ground", 0.3)
    k.loft([[(x, 9, -0.3), (x, -9, -0.3), (x, -9, 0), (x, 9, 0)] for x in np.linspace(-8, 14, 12)], "MI_Cobble", tint=0.7)
    k.build(4)
    k = Part("CTX_wall", 0.3)
    k.loft([[(-5.2, y, -0.3), (-3.9, y, -0.3), (-4.1, y, 4.2), (-5.2, y, 4.2)] for y in np.linspace(-9, 9, 10)], "MI_StoneAshlar", tint=0.7, moss=0.25)
    k.box((-4.6, 0, 4.32), (1.5, 18, 0.24), "MI_StoneAshlar", 0.03, tint=0.6, moss=0.4)
    k.build(4)
    k = Part("CTX_props", 0.3)
    for y in (-4.6, 4.3):
        k.cyl((-3.0, y, -0.1), (-3.0, y, 0.95), 0.17, IRON, 16, ch=0.03)
    k.box((-3.3, 3.0, 0.35), (0.7, 1.1, 0.7), OAK, 0.02)
    k.build(6)


def clear(prefix="I_"):
    for o in list(bpy.data.objects):
        if o.name.startswith(prefix):
            bpy.data.objects.remove(o)


def shots(ids, obs, res=(1280, 640), spp=20, views=("line", "front", "back")):
    for o in obs.values():
        o.hide_render = True
    world_sky(20, 128, 0.30, 0.95)
    if "CTX_ground" not in bpy.data.objects:
        scene_context()
    out = []
    for i in ids:
        J = json.loads((DATA / "enemies" / f"{i}.json").read_text())
        clear()
        W = lineup(i, J, obs)
        c = [w["Body" if i == "DRONE" else "Torso" if i == "SENTINEL" else "SegMid"].translation for w in W]
        if i == "SENTINEL":
            V = dict(line=((10.2, 1.5, 1.65), (0, 1.08, 1.27), 40), front=(c[1] + Vector((2.7, -0.9, 0.0)), c[1] + Vector((0, 0.1, 0.12)), 36), back=(c[0] + Vector((2.8, -0.7, 0.15)), c[0] + Vector((0, 0, 0.02)), 32),
                     legs=(c[3] + Vector((1.9, 1.5, -0.9)), c[3] + Vector((0, 0.1, -0.75)), 36), far=((40, 6, 3.2), (0, 0, 1.3), 120))
        elif i == "DRONE":
            V = dict(line=((5.4, 0.9, 1.65), (0, 0.72, 1.98), 41), front=(c[1] + Vector((1.25, -0.42, -0.12)), c[1] + Vector((0, 0, -0.06)), 36), back=(c[0] + Vector((1.45, -0.25, 0.10)), c[0] + Vector((0, 0.02, -0.04)), 36),
                     far=((40, 6, 1.65), (0, 0, 2.0), 160))
        else:
            V = dict(line=((5.6, 1.0, 1.65), (0.1, 0.72, 0.36), 34), front=(c[1] + Vector((1.75, -0.65, 0.42)), c[1] + Vector((0.2, 0, 0.0)), 36), back=(c[0] + Vector((1.55, -0.55, 0.85)), c[0] + Vector((0.05, 0, 0.02)), 36),
                     far=((40, 6, 3.2), (0, 0, 0.4), 160))
        near, aim = dict(SENTINEL=((0.95, -0.45, 0.25), (0.25, -0.05, 0.38)), DRONE=((0.62, -0.42, 0.02), (0.08, -0.03, -0.06)), CRAWLER=((0.95, -0.42, 0.40), (0.32, -0.08, 0.06)))[i]
        V["near"] = (c[1] + Vector(near), c[1] + Vector(aim), 32)
        r = 1.0 if i == "SENTINEL" else 0.45                # 屋根の上から見下ろす
        V["roof"] = (c[-1] + Vector((3.6, 1.6, 4.2)) * r, c[-1] + Vector((0, 0.35 * r, -0.15 * r)), 34)
        bpy.context.scene.view_settings.exposure = -0.1
        for v in views:
            if v not in V:
                continue
            camera(*V[v], clip=(0.02, 500))
            f = PREVIEW / f"{i}_{v}.png"
            render(f, spp, res)
            out.append(f)
            print("shot", f.name, flush=True)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--only", default="")
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--no-bake", action="store_true", help="焼き済みの T_<敵>_* をそのまま使う")
    ap.add_argument("--source", action="store_true", help="焼く前のタイル材質のまま撮る (--preview と併用)")
    ap.add_argument("--size", type=int, default=0, help="アトラスの一辺。0 は ATLAS の値")
    ap.add_argument("--bake-spp", type=int, default=6)
    ap.add_argument("--views", default="line,front,back")
    ap.add_argument("--res", default="1280x640")
    ap.add_argument("--spp", type=int, default=20)
    a = ap.parse_args()
    a.preview |= a.source
    reset(5)
    D = devices()
    only = [s for s in a.only.split(",") if s]
    ids = [i for i in D if not only or i in only or any(p["mesh"] in only for p in D[i]["parts"])]
    need = [n for n in BUILD if any(p["mesh"] == n for i in ids for p in D[i]["parts"]) and (not only or n in only or any(i in only for i in ids))]
    if a.check:
        for n in need:
            for q in list(bpy.data.materials):
                bpy.data.materials.remove(q)
            r = reimport_check(n)
            m = r[0]
            print(n, m["size_m"], "uv", m["uv"], "col", m["vcol"], "ucx", len(r) - 1, m["slots"])
        return
    obs, info, hulls = {}, {}, {}
    for i in ids:                               # 焼きは敵 1 体が単位なので、書き出さない部品も組む
        for n in lead(D, i):
            obs[n] = BUILD[n]()[1]
        q = [obs[n] for n in lead(D, i)]
        name, size = ATLAS[i]
        size = a.size or size
        if not a.source:
            pack(q, size)
            print("%s atlas %d: %.1f px/cm mean, 95%% of the area over %.1f, uv use %.0f %%" % (i, size, *density(q, size)[:2], 100 * density(q, size)[2]), flush=True)
            if not (a.no_bake or a.preview) or find_tex(f"T_{name}_BC") is None:
                bake(name, q, size, a.bake_spp)
        for p in D[i]["parts"]:                 # 右側は展開が決まってから鏡写しにする
            n = p["mesh"]
            if n not in obs:
                obs[n] = BUILD[n](left=obs[TWIN.sub("_L", n)])[1]
        for n in {p["mesh"] for p in D[i]["parts"]}:
            dress(obs[n], name, a.source)
    for n in need:
        ob = obs[n]
        nm, dg = check_solid(ob)
        lo, hi = bounds(ob)
        print(f"{n:28s} tris {tris(ob):5d} open edges {nm} degenerate {dg} size {[round(hi[i] - lo[i], 3) for i in range(3)]}", flush=True)
        if not a.preview:
            cs = [ucx_hull(n, q, j) for j, q in enumerate(PARTS[n]().hulls())]
            info[n] = export_fbx(ob, n, cs)
            for c in cs:
                bpy.data.objects.remove(c)
    for i in ids:
        q = [obs[p["mesh"]] for p in D[i]["parts"]]
        print(i, "total tris", sum(map(tris, q)), "parts", len(q), "slots", sum(len(o.data.materials) for o in q), flush=True)
    if a.preview:
        w, h = map(int, a.res.split("x"))
        shots(ids, obs, (w, h), a.spp, a.views.split(","))
        return
    write_devices({i: D[i] for i in ids}, info)


if __name__ == "__main__":
    main()
