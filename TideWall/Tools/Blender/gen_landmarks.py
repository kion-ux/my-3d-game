"""街の名所: SM_GuildHall / SM_Cathedral / SM_ClockTower / SM_MarketHall / SM_ControlTower / SM_GateHouse

使い方: python gen_landmarks.py [--only Guild,Clock,...] [--preview] [--shots JSON] [--noao]
  引数なし  = 全棟を FBX + UCX + Data/kit/gen_landmarks.json へ書き出す
  --preview = 書き出さず、隣家を添えて目の高さと屋根の高さから撮る

仕組み: gen_houses.py の MB (頂点を直接積む) と Fr (壁の座標 u, z, n) を土台に、石造用の部品を足す。
  band  = 平面多角形に沿って断面を回す (台座・蛇腹・尖塔・ドーム)   mold = 直線の蛇腹
  Op    = 尖頭 / 半円 / 矩形の開口。wall で穴を避けて壁を張り, reveal で奥行きのある抱きと迫縁を付ける
  断面は「外側の下 → 上 → 内側」の順にたどると面が外を向く
"""
import json
import math
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import gen_houses as gh  # noqa: E402
from gen_houses import *  # noqa: E402,F401,F403
import bpy  # noqa: E402
from mathutils import Vector  # noqa: E402
from mathutils.bvhtree import BVHTree  # noqa: E402
import numpy as np  # noqa: E402

SLOT.update({
    "copper": ("MI_CopperPatina", "CopperPatina", 2.0, "w"), "flag": ("MI_Flagstone", "Flagstone", 3.0, "w"),
    "brass": ("MI_BrassAged", "BrassAged", 1.0, "w"), "enamel": ("MI_SteelPaint", "SteelPaint", 1.5, "w"),
    "steel": ("MI_SteelPaint_Teal", "SteelPaint", 1.5, "w"), "rust": ("MI_IronRust", "IronRust", 1.0, "w"),
})
STONE = {"ashlar", "trim", "rubble", "flag", "clay", "slate", "brick"}
X, Y = A3((1.0, 0, 0)), A3((0, 1.0, 0))


def sq(cx, cy, hx, hy=None):
    hy = hx if hy is None else hy
    return [(cx - hx, cy - hy), (cx + hx, cy - hy), (cx + hx, cy + hy), (cx - hx, cy + hy)]


def ngon(cx, cy, r, n, a0=0.0):
    return [(cx + r * math.cos(a0 + TAU * i / n), cy + r * math.sin(a0 + TAU * i / n)) for i in range(n)]


class Op:
    """開口。uc=中心 r=半幅 z0=下端 zs=起拱点 p=円弧半径/半幅 (1=半円, 2=正三角形アーチ, 0=矩形で zs が上端)"""

    def __init__(s, uc, r, z0, zs, p=1.0, seg=5):
        s.uc, s.r, s.z0, s.zs, s.p, s.seg = uc, r, z0, zs, p, seg

    def grow(s, o, dz=0.0):
        if not s.p:
            return Op(s.uc, s.r + o, s.z0 - dz, s.zs + o, 0)
        return Op(s.uc, s.r + o, s.z0 - dz, s.zs, (s.r * s.p + o) / (s.r + o), s.seg)

    def arc(s, o=0.0):
        r = s.r + o
        if not s.p:
            return [(s.uc - r, s.zs + o), (s.uc + r, s.zs + o)]
        R, d = s.r * s.p + o, s.r * (s.p - 1)
        T = math.acos(max(0.0, d / R))
        L = [(d - R * math.cos(T * i / s.seg), s.zs + R * math.sin(T * i / s.seg)) for i in range(s.seg + 1)]
        return [(s.uc + a, z) for a, z in L] + [(s.uc - a, z) for a, z in L[-2::-1]]

    def path(s, o=0.0):
        return [(s.uc - s.r - o, s.z0)] + s.arc(o) + [(s.uc + s.r + o, s.z0)]

    @property
    def top(s):
        return max(z for _, z in s.arc())


class LM(House):
    has_iron = True

    def __init__(h, name, seed, wall, lv=(), **kw):
        super().__init__(name, seed, wall, **kw)
        h.lv, h.pts, h.posts = sorted(lv), {}, []                    # lv = 蛇腹の高さ (下の壁に雨だれを付ける)

    flat = None

    def sash(h, F, a0, a1, z0, z1, gz, cols, rows, mat, a, gm, free):
        """石枠の奥の窓は開け放さない (枠に当たるため)"""
        if free and h.flat is not None:
            u = h.flat.inv(F.o)[0] - .01
            return super().sash(h.flat, u, u + a1 + .012, z0 - .01, z1 + .01, -.096, cols, rows, mat, a, gm, False)
        super().sash(F, a0, a1, z0, z1, gz, cols, rows, mat, a, gm, free)

    # ---- 基本面
    def f(h, pts, mat, out=None, uv=None, **kw):
        pts = [A3(p, float) for p in pts]
        if uv is None:
            n = np.abs(np.cross(pts[1] - pts[0], pts[-1] - pts[0]))
            t = SLOT[mat][2]
            i = int(np.argmax(n))
            uv = [((p[1] if i == 0 else p[0]) / t, (p[1] if i == 2 else p[2]) / t) for p in pts]
        kw.setdefault("a", .62)
        h.m.face(pts, uv, mat, out, **kw)

    def lattice(h, P, UV, mat, a=.62, g=.1, b=.05, k=1.0, smooth=False):
        """P[i][j] を共有頂点の格子で張る。面の向きは (i,j)(i,j+1)(i+1,j+1)(i+1,j)"""
        m, w = h.m, len(P[0])
        i0 = len(m.v)
        m.v += [A3(p, float) for r in P for p in r]
        m.c += [(g, b, a, k)] * (len(P) * w)
        s = m.slot(mat)
        for i in range(len(P) - 1):
            for j in range(w - 1):
                m.f.append([i0 + i * w + j, i0 + i * w + j + 1, i0 + (i + 1) * w + j + 1, i0 + (i + 1) * w + j])
                m.uv += [tuple(UV[i][j]), tuple(UV[i][j + 1]), tuple(UV[i + 1][j + 1]), tuple(UV[i + 1][j])]
                m.m.append(s)
                m.sm.append(smooth)

    def box(h, x0, x1, y0, y1, z0, z1, mat, skip="", grain=0, col=False, **kw):
        kw.setdefault("a", h.m.rnd(.4, .9))
        h.m.obox(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), (X, Y, UPZ), ((x1 - x0) / 2, (y1 - y0) / 2, (z1 - z0) / 2), mat, grain, skip, **kw)
        if col:
            h.cb(x0, x1, y0, y1, z0, z1)

    def cb(h, x0, x1, y0, y1, z0, z1):
        h.col.append(box_pts((x0, x1, y0, y1), z0, z1))

    def bar(h, A, B, w, t, mat, up=UPZ, skip="", **kw):
        """A→B の角材。w=横幅, t=up 方向の厚み (中心線基準)"""
        A, B = A3(A, float), A3(B, float)
        d = B - A
        L = float(np.linalg.norm(d))
        d = d / L
        s = np.cross(A3(up, float), d)
        s = unit(s if float(s @ s) > 1e-6 else np.cross(X, d))
        kw.setdefault("a", h.m.rnd(.35, .95))
        h.m.obox((A + B) / 2, (d, s, np.cross(d, s)), (L / 2, w / 2, t / 2), mat, 0, skip, **kw)

    # ---- 壁
    def rect(h, F, a0, a1, b0, b1, n, mat, cu=3.2, cz=3.2, a=.62):
        if a1 - a0 < .004 or b1 - b0 < .004:
            return
        t = SLOT[mat][2]
        us = np.linspace(a0, a1, max(1, math.ceil((a1 - a0) / cu)) + 1)
        zs = set(np.linspace(b0, b1, max(1, math.ceil((b1 - b0) / cz)) + 1).round(4))
        for z in h.lv:
            zs |= {round(q, 4) for q in (z - .05, z - 1.1) if b0 + .15 < q < b1 - .15}
        if b0 < .5 < b1 - .4:
            zs.add(.9)
        zs = sorted(zs)
        o = F.o[0] * .37 + F.o[1] * .61 + F.n[0] * 1.3
        h.lattice([[F(u, z, n) for u in us] for z in zs], [[((u + o) / t, z / t) for u in us] for z in zs], mat, a=a + h.m.rnd(-.05, .05))

    def face(h, F, ua, ub, za, zb, ops=(), n=0.0, mat="ashlar", **kw):
        t = SLOT[mat][2]
        o = F.o[0] * .37 + F.o[1] * .61 + F.n[0] * 1.3
        x = ua
        for q in sorted(ops, key=lambda q: q.uc):
            h.rect(F, x, q.uc - q.r, za, zb, n, mat, **kw)
            h.rect(F, q.uc - q.r, q.uc + q.r, za, q.z0, n, mat, **kw)
            pts = q.arc()
            for (u0, y0), (u1, y1) in zip(pts[:-1], pts[1:]):
                if u1 - u0 > 1e-4:
                    P = [(u0, y0), (u1, y1), (u1, zb), (u0, zb)]
                    h.m.face([F(u, z, n) for u, z in P], [((u + o) / t, z / t) for u, z in P], mat, None, a=.62, g=.15)
            x = q.uc + q.r
        h.rect(F, x, ub, za, zb, n, mat, **kw)

    def reveal(h, F, op, prof, mat, foot=True, g=.25, a=.6, smooth=False):
        """prof = [(外への広がり o, 奥行き n)] を外から内へ"""
        t = SLOT[mat][2]
        R = [op.path(o) if foot else op.arc(o) for o, _ in prof]
        l = [0.0]
        for i in range(1, len(R[0])):
            l.append(l[-1] + math.dist(R[0][i], R[0][i - 1]))
        v = 0.0
        for k in range(len(prof) - 1):
            dv = math.dist(prof[k], prof[k + 1])
            A = [F(u, z, prof[k][1]) for u, z in R[k]]
            B = [F(u, z, prof[k + 1][1]) for u, z in R[k + 1]]
            uv = [[(v / t, q / t) for q in l], [((v + dv) / t, q / t) for q in l]]
            h.lattice([B, A], uv[::-1], mat, g=g, a=a, smooth=smooth)
            v += dv

    def sill(h, F, op, nin, mat, o=.1, th=.2, out=.09):
        L = op.r + o
        h.mold(F, op.uc - L, op.uc + L, [(op.z0 - th, 0), (op.z0 - th + .04, out), (op.z0 - .05, out), (op.z0 + .1, nin)], mat, g=.35)

    def mold(h, F, u0, u1, prof, mat, caps=True, cu=4.0, **kw):
        """直線の蛇腹。prof = [(z, n)] 下から上へ"""
        t = SLOT[mat][2]
        us = np.linspace(u0, u1, max(1, math.ceil((u1 - u0) / cu)) + 1)
        v = prof[0][0]
        kw.setdefault("a", h.m.rnd(.5, .8))
        for (z0, n0), (z1, n1) in zip(prof[:-1], prof[1:]):
            d = math.dist((z0, n0), (z1, n1))
            h.lattice([[F(u, z0, n0) for u in us], [F(u, z1, n1) for u in us]], [[(u / t, v / t) for u in us], [(u / t, (v + d) / t) for u in us]], mat, **kw)
            v += d
        if caps:
            for u, s in ((u0, -1), (u1, 1)):
                h.f([F(u, z, n) for z, n in prof], mat, F.u * s, uv=[(n / t, z / t) for z, n in prof], g=.3)

    def band(h, poly, prof, mat, skip=(), cu=4.0, a=.62, g=.12, b=.05, smooth=False):
        """凸多角形 (反時計回り) に断面 [(外への張り出し, z)] を回す"""
        t, n = SLOT[mat][2], len(poly)
        P = [A3(p, float) for p in poly]
        N = []
        for i in range(n):
            d = unit(P[(i + 1) % n] - P[i])
            N.append(A3((d[1], -d[0])))
        M = [(N[i - 1] + N[i]) / (1 + float(N[i - 1] @ N[i])) for i in range(n)]
        v = prof[0][1]
        for (o0, z0), (o1, z1) in zip(prof[:-1], prof[1:]):
            dv = math.dist((o0, z0), (o1, z1))
            for i in range(n):
                if i in skip:
                    continue
                j, d = (i + 1) % n, A3((-N[i][1], N[i][0]))
                A0, A1, B0, B1 = P[i] + M[i] * o0, P[j] + M[j] * o0, P[i] + M[i] * o1, P[j] + M[j] * o1
                L = max(math.dist(A0, A1), math.dist(B0, B1))
                k = max(1, math.ceil(L / cu))
                rows, uvs = [], []
                for Q0, Q1, z, vv in ((A0, A1, z0, v), (B0, B1, z1, v + dv)):
                    q = [Q0 + (Q1 - Q0) * s / k for s in range(k + 1)]
                    rows.append([(*p, z) for p in q])
                    uvs.append([(float(p @ d) / t + i * .37, vv / t) for p in q])
                if math.dist(A0, A1) < 1e-3 or math.dist(B0, B1) < 1e-3:       # 尖端
                    tri = [rows[0][0], rows[0][-1], rows[1][0]] if math.dist(B0, B1) < 1e-3 else [rows[0][0], rows[1][-1], rows[1][0]]
                    tuv = [uvs[0][0], uvs[0][-1], uvs[1][0]] if math.dist(B0, B1) < 1e-3 else [uvs[0][0], uvs[1][-1], uvs[1][0]]
                    h.m.face(tri, tuv, mat, None, a=a, g=g, b=b)
                else:
                    h.lattice(rows, uvs, mat, a=a, g=g, b=b, smooth=smooth)
            v += dv

    def disc(h, F, u, z, prof, mat, seg=32, a=.62, g=.12, k=1.0, a0=0.0, smooth=True):
        """壁面上の回転体。prof = [(半径, n)] 外の下 → 上 → 内"""
        t = SLOT[mat][2]
        cs = [(math.cos(a0 + TAU * i / seg), math.sin(a0 + TAU * i / seg)) for i in range(seg + 1)]
        for (r0, n0), (r1, n1) in zip(prof[:-1], prof[1:]):
            fl = abs(r0 - r1) >= abs(n0 - n1)
            U = lambda r, nn, i: ((u + r * cs[i][0]) / t, (z + r * cs[i][1]) / t) if fl else (i * TAU * r / seg / t, nn / t)
            if r1 < 1e-4:
                c = F(u, z, n1)
                for i in range(seg):
                    h.m.face([F(u + r0 * cs[i][0], z + r0 * cs[i][1], n0), F(u + r0 * cs[i + 1][0], z + r0 * cs[i + 1][1], n0), c],
                             [U(r0, n0, i), U(r0, n0, i + 1), (u / t, z / t)], mat, None, a=a, g=g, k=k)
                continue
            h.lattice([[F(u + r * c, z + r * s, nn) for c, s in cs] for r, nn in ((r0, n0), (r1, n1))],
                      [[U(r, nn, i) for i in range(seg + 1)] for r, nn in ((r0, n0), (r1, n1))], mat, a=a, g=g, k=k, smooth=smooth)

    def stroke(h, F, pts, w, n0, n1, mat, closed=False, top=.42, **kw):
        """台形断面の線材 (狭間飾り・紋章)。pts = (u, z)"""
        P = [A3(p, float) for p in pts]
        N, t = len(P), SLOT[mat][2]
        kw.setdefault("a", .65)
        kw.setdefault("g", .15)
        J = []
        for i in range(N):
            a = P[i] - P[i - 1] if (i or closed) else P[1] - P[0]
            b = P[(i + 1) % N] - P[i] if (i < N - 1 or closed) else P[-1] - P[-2]
            a, b = unit(a), unit(b)
            d = unit(a + b)
            J.append(A3((-d[1], d[0])) / max(.45, float(d @ b)))
        for i in range(N if closed else N - 1):
            j = (i + 1) % N
            ln = math.dist(P[i], P[j]) / t
            S = lambda q, e, n: F(P[q][0] + J[q][0] * e * w / 2, P[q][1] + J[q][1] * e * w / 2, n)
            q = J[i] + J[j]
            sd = F.u * q[0] + UPZ * q[1]
            uz = (P[i][0] + P[i][1]) / t
            for e0, z0, e1, z1, o in ((-1, n0, -top, n1, F.n * .3 - sd), (-top, n1, top, n1, F.n), (top, n1, 1, n0, F.n * .3 + sd)):
                h.m.face([S(i, e0, z0), S(j, e0, z0), S(j, e1, z1), S(i, e1, z1)], [(0, uz), (0, uz + ln), (.06, uz + ln), (.06, uz)], mat, o, **kw)

    # ---- 石造の飾り
    def quoins(h, cx, cy, sx, sy, z0, z1, mat="trim", l=(.95, .56), step=.5, out=.03):
        """隅石。長短交互、寸法は少しずつ違う"""
        z, i = z0, int(h.m.rnd(0, 2))
        while z < z1 - .2:
            s = min(step * h.m.rnd(.88, 1.12), z1 - z)
            a, b = (l[0], l[1]) if i % 2 else (l[1], l[0])
            a, b, o = a * h.m.rnd(.88, 1.1), b * h.m.rnd(.88, 1.1), out + h.m.rnd(-.008, .008)
            x0, x1, y0, y1 = cx - sx * a, cx + sx * o, cy - sy * b, cy + sy * o
            h.box(min(x0, x1), max(x0, x1), min(y0, y1), max(y0, y1), z + .012, z + s - .012, mat, a=h.m.rnd(.35, 1), g=.2)
            z += s
            i += 1

    def voussoirs(h, F, op, w, n0, n1, mat="trim", key=True):
        """迫石を 1 個ずつ。目地が見えるよう隙間を空ける"""
        pi, po = op.arc(-.005), op.arc(w)
        N = len(pi) - 1
        for i in range(N):
            c = key and i in (N // 2 - 1, N // 2) and op.p > 1.02
            A, B, C, D = A3(pi[i]), A3(pi[i + 1]), A3(po[i + 1]), A3(po[i])
            e = .012
            P = [A + (B - A) * e, B + (A - B) * e, C + (D - C) * e, D + (C - D) * e]
            nn, va = n1 + (.02 if c else h.m.rnd(-.006, .006)), h.m.rnd(.35, 1)
            h.f([F(*p, nn) for p in P], mat, F.n, a=va)
            cc = sum(P) / 4
            for k in range(4):
                p, q = P[k], P[(k + 1) % 4]
                dd = (p + q) / 2 - cc
                h.f([F(*p, nn), F(*q, nn), F(*q, n0), F(*p, n0)], mat, F.u * dd[0] + UPZ * dd[1], a=va, g=.35)

    def pinnacle(h, x, y, z0, s, H, mat="trim", crockets=True):
        """小尖塔: 軸・笠・角錐・頂華"""
        hs = s / 2
        zb = z0 + H * .36
        P = sq(x, y, hs)
        h.band(P, [(0, z0), (0, zb - .16), (.07, zb - .08), (.07, zb), (-.02, zb + .06), (.05 - hs, z0 + H * .9)], mat, g=.2, b=.15)
        h.band(sq(x, y, .05), [(-.02, z0 + H * .88), (.07, z0 + H * .91), (.07, z0 + H * .94), (-.01, z0 + H * .955), (-.05, z0 + H)], mat, g=.3)
        if crockets:
            for sx, sy in ((1, 1), (-1, 1), (-1, -1), (1, -1)):
                for t in (.22, .5, .76):
                    r = (hs - .02) * (1 - t) + .05 * t + .03
                    q = .075 * (1.2 - t * .5)
                    c = A3((x + sx * r, y + sy * r, zb + .06 + (H * .54 - .06) * t))
                    d = unit(A3((sx, sy, 1.0)))
                    e = unit(A3((-sy, sx, 0.0)))
                    h.m.obox(c, (d, e, np.cross(d, e)), (q, q * .8, q * .55), mat, 0, "0-", a=h.m.rnd(.4, 1), g=.2)

    def tracery(h, F, uc, r, p, z0, zs, lights, nb, nf, w=.13, mat="trim", lvl=0):
        """狭間飾り。偶数は再帰、3 は中央の円"""
        op = Op(uc, r, z0, zs, p, 6 if lvl == 0 else 4)
        h.stroke(F, op.path(-w * .35) if lvl == 0 else op.arc(0), w, nb, nf, mat)
        if lights == 1:
            return
        n = 2 if lights % 2 == 0 else 3
        rs = r / n
        zz = zs - r * (.12 if n == 2 else .30)
        Rm, dm = r * p, r * (p - 1)
        ps = max(1.15, p * .8)
        ss = Op(0, rs, z0, zz, ps, 4)
        for i in range(1, n):
            u = uc - r + 2 * rs * i
            h.stroke(F, [(u, z0), (u, zz + .02)], w, nb, nf - .004, mat)
        ap = 0
        for i in range(n):
            u = uc - r + rs * (2 * i + 1)
            h.tracery(F, u, rs - (.0 if lvl else .02), ps, z0, zz, lights // n, nb, nf - .02, w * .72, mat, lvl + 1)
            ap = Op(u, rs, z0, zz, ps, 4).top
        # 主アーチと小アーチに接する円を二分法で求める
        lo, hi = zz, zs + math.sqrt(max(0, Rm * Rm - dm * dm))
        for _ in range(40):
            c = (lo + hi) / 2
            r1 = Rm - math.hypot(dm, c - zs)
            r2 = (math.hypot(rs + rs * (ps - 1), c - zz) - rs * ps) if n == 2 else c - ap
            lo, hi = (c, hi) if r2 < r1 else (lo, c)
        rc = max(.08, min(r1, r2))
        k = max(10, round(rc * 20)) if lvl == 0 else 9
        ring = [(uc + rc * math.cos(TAU * i / k), c + rc * math.sin(TAU * i / k)) for i in range(k)]
        h.stroke(F, ring, w * .85, nb, nf - .012, mat, closed=True)
        if lvl == 0 and rc > .28:
            nf2, q = (4 if n == 2 else 5), 6
            a0 = h.m.rnd(0, .3) + math.pi / 4
            foil = []
            for i in range(nf2 * q):
                a = TAU * i / (nf2 * q)
                e = abs(math.cos(a * nf2 / 2)) ** .75
                foil.append((uc + rc * (.40 + .46 * e) * math.cos(a + a0), c + rc * (.40 + .46 * e) * math.sin(a + a0)))
            h.stroke(F, foil, w * .55, nb, nf - .03, mat, closed=True)

    def glazing(h, F, op, n, lights=1, lit=0.0, step=1.15, broken=0.0):
        """鉛桟ガラス。家用の窓テクスチャは中央の菱形だけを使う"""
        poly = op.path()
        z1 = max(z for _, z in poly)
        w, k = 2 * op.r / lights, 0
        gm0 = h.m.rnd() < lit
        z = op.z0
        while z < z1 - .02:
            zz = min(z + step, z1)
            for i in range(lights):
                a, b = op.uc - op.r + w * i, op.uc - op.r + w * (i + 1)
                p = poly
                for L in ((1, 0, b), (-1, 0, -a), (0, 1, zz), (0, -1, -z)):
                    p = clip(p, *L)
                    if not p:
                        break
                if p:
                    V = lambda q: (.34 + .32 * (q[0] - a) / w, (.50 + .42 * (q[1] - z) / step) if k % 2 else (.92 - .42 * (q[1] - z) / step))
                    h.m.face([F(*q, n) for q in p], [V(q) for q in p], "lit" if gm0 else "glass", F.n, a=.6)
            z, k = zz, k + 1

    def gothic(h, F, op, lights=2, lit=0.0, hood=True, w=.13, sill=True, mat="trim"):
        """尖頭窓一式。壁には op.grow(.0) の穴をあけておく"""
        h.reveal(F, op, [(0, 0), (0, -.09), (-.09, -.14), (-.09, -.24), (-.2, -.40)], mat)
        if hood:
            h.reveal(F, op, [(.27, -.01), (.27, .06), (.12, .08), (.06, -.01)], mat, foot=False)
        if sill:
            h.sill(F, op, -.42, mat)
        i = op.grow(-.19)
        h.tracery(F, i.uc, i.r, i.p, i.z0 + .06, i.zs, lights, -.42, -.27, w, mat)
        h.glazing(F, i, -.41, lights, lit)
        for zz in np.arange(i.z0 + 1.2, i.zs - .3, 1.3):                # 風除けの鉄棒
            h.m.fbox(F, i.uc - i.r, i.uc + i.r, zz - .015, zz + .015, -.40, -.36, "iron", 0, "2- 0- 0+", a=.4)

    def slit(h, F, u, z, w=.2, hh=1.3):
        op = Op(u, w, z, z + hh, 1.0, 3)
        h.reveal(F, op, [(0, 0), (-w * .35, -.34)], "trim")
        h.f([F(*q, -.34) for q in op.grow(-w * .35).path()], "iron", F.n, k=.18, g=1)
        h.mold(F, u - w - .1, u + w + .1, [(z - .14, 0), (z - .12, .06), (z - .03, .06), (z + .04, -.3)], "trim")
        return op

    def slope(h, q, mat, nx=6, ny=4, th=.12, seam=0.0, wob=.012, sag=0.0, edges=(0, 1, 2, 3), under="oak", g=.1, b=.1):
        """屋根面。q = 軒左, 軒右, 棟右, 棟左 (外から見て)。seam = 立てはぜの間隔 m"""
        q = [A3(p, float) for p in q]
        n = unit(np.cross(q[1] - q[0], q[3] - q[0]))
        t, ph = SLOT[mat][2], h.m.rnd(0, 6)
        x = unit(q[1] - q[0])
        y = np.cross(n, x)
        P, UV = [], []
        for i in range(ny + 1):
            s = i / ny
            A, B = q[0] + (q[3] - q[0]) * s, q[1] + (q[2] - q[1]) * s
            r = []
            for j in range(nx + 1):
                e = 0 if j in (0, nx) or i in (0, ny) else 1
                p = A + (B - A) * (j / nx)
                r.append(p + n * (e * wob * math.sin(j * 1.9 + i * 2.7 + ph)) - UPZ * (sag * math.sin(math.pi * j / nx) * (.4 + .6 * s)))
            P.append(r)
            UV.append([(float((p - q[0]) @ x) / t, float((p - q[0]) @ y) / t) for p in r])
        h.lattice(P, UV, mat, g=g, b=b, a=.6, smooth=True)
        ctr = sum(q) / 4
        E = [(P[0][j], P[0][j + 1]) for j in range(nx)] if 0 in edges else []
        E += [(P[i][nx], P[i + 1][nx]) for i in range(ny)] if 1 in edges else []
        E += [(P[ny][j], P[ny][j + 1]) for j in range(nx)] if 2 in edges else []
        E += [(P[i][0], P[i + 1][0]) for i in range(ny)] if 3 in edges else []
        for a, c in E:
            ln = math.dist(a, c) / t
            o = (a + c) / 2 - ctr
            h.m.face([a, c, c - n * th, a - n * th], [(0, .06), (ln, .06), (ln, 0), (0, 0)], mat, o - n * float(o @ n), g=.35, b=.2, a=.6)
        if under and edges:
            h.m.face([p - n * th for p in q], [(0, 0), (3, 0), (3, 2), (0, 2)], under, -n, g=.4, a=.5)
        if seam:
            L = math.dist(q[0], q[1])
            for i in range(1, int(L / seam) + 1):
                f = i * seam / L
                if f > .995:
                    break
                A, B = q[0] + (q[1] - q[0]) * f, q[3] + (q[2] - q[3]) * f
                d = -UPZ * (sag * math.sin(math.pi * f))
                h.bar(A + n * .02 + d * .4, B + n * .02 + d, .05, .07, mat, up=n, skip="2- 1- 1+" if False else "2-", a=h.m.rnd(.4, .9), g=.05)

    def stack(h, o, d, hw, lv, mat="ashlar", foot=.0):
        """控え壁。o から外向き d の座標 s で (z, s内, s外) の段を積む"""
        o, d = A3((*o, 0.0)), A3((*d, 0.0))
        e = np.cross(UPZ, d)
        t = SLOT[mat][2]
        for (z0, a0, b0), (z1, a1, b1) in zip(lv[:-1], lv[1:]):
            Q = lambda s, w, z: o + d * s + e * w + UPZ * z
            out = [(b0, b1, [Q(b0, -hw, z0), Q(b0, hw, z0), Q(b1, hw, z1), Q(b1, -hw, z1)])]
            for a, b, p in out:
                h.lattice([p[:2], p[3:1:-1]], [[(-hw / t, z0 / t), (hw / t, z0 / t)], [(-hw / t, (z0 + math.dist((b0, z0), (b1, z1))) / t), (hw / t, (z0 + math.dist((b0, z0), (b1, z1))) / t)]], mat)
            h.f([Q(a0, hw, z0), Q(a0, -hw, z0), Q(a1, -hw, z1), Q(a1, hw, z1)], mat, None, uv=[(hw / t, z0 / t), (-hw / t, z0 / t), (-hw / t, z1 / t), (hw / t, z1 / t)], g=.12)
            if z1 - z0 > .01:
                for w in (-hw, hw):
                    h.f([Q(a0, w, z0), Q(b0, w, z0), Q(b1, w, z1), Q(a1, w, z1)], mat, e * w, uv=[(s / t, z / t) for s, z in ((a0, z0), (b0, z0), (b1, z1), (a1, z1))], g=.12)

    def flyer(h, o, d, hw, si, so, za, zb, zt0, zt1):
        """飛び梁。下端は四分円、上端は歩ける笠石"""
        o, d = A3((*o, 0.0)), A3((*d, 0.0))
        e = np.cross(UPZ, d)
        Q = lambda s, w, z: o + d * s + e * w + UPZ * z
        T, N = math.radians(76), 8
        aa = (so - si) / (1 - math.cos(T))
        lo = [(so - aa * (1 - math.cos(T * i / N)), za + (zb - za) * math.sin(T * i / N) / math.sin(T)) for i in range(N + 1)]
        up = lambda s: zt0 + (zt1 - zt0) * (so - s) / (so - si)
        t = SLOT["ashlar"][2]
        l = 0
        for (s0, z0), (s1, z1) in zip(lo[:-1], lo[1:]):
            for w in (-hw, hw):
                P = [(s0, z0), (s1, z1), (s1, up(s1)), (s0, up(s0))]
                h.f([Q(s, w, z) for s, z in P], "ashlar", e * w, uv=[(s / t, z / t) for s, z in P], g=.2)
            dl = math.dist((s0, z0), (s1, z1))
            h.f([Q(s0, -hw, z0), Q(s0, hw, z0), Q(s1, hw, z1), Q(s1, -hw, z1)], "trim", d * (s0 - so) - UPZ, uv=[(0, l), (.35, l), (.35, l + dl / 2), (0, l + dl / 2)], g=.35)
            l += dl / 2
        A, B = Q(so + .15, 0, up(so + .15) + .06), Q(si - .05, 0, up(si - .05) + .06)
        n = 5
        for i in range(n):                              # 笠石は 1 枚ずつ
            j = h.m.rnd(-.012, .012)
            h.bar(A + (B - A) * (i / n) + UPZ * j, A + (B - A) * ((i + 1) / n - .006) + UPZ * j, hw * 2 + .16, .16, "trim", g=.3, b=.35, a=h.m.rnd(.35, 1))
        h.col.append([Q(s, w, z) for s in (si, so) for w in (-hw - .05, hw + .05) for z in (up(s) + .12, up(s) - (1.2 if s == si else 1.7))])
        h.hooks.append(tuple(Q((si + so) / 2, 0, up((si + so) / 2) - .8)))
        h.perch.append(tuple(Q((si + so) / 2, 0, up((si + so) / 2) + .15)))

    def ring(h, p, n, r=.15, drop=True):
        """鉄の環 (フック点)"""
        p, n = A3(p, float), unit(A3(n, float))
        s = unit(np.cross(n, UPZ)) if abs(n[2]) < .9 else X
        u = np.cross(s, n)
        mt, kw = ("iron", dict(a=.3)) if h.has_iron else (h.tb, dict(a=.3, k=.12, g=1.0))
        h.m.obox(p + n * .01, (s, u, n), (.11, .11, .02), mt, 0, "2-", **kw)
        h.m.obox(p + n * .07, (s, u, n), (.025, .025, .06), mt, 0, "2-", **kw)
        c = p + n * .12 - (u if abs(n[2]) < .9 else -n) * r * (1 if drop else 0)
        v = u if abs(n[2]) < .9 else n
        h.m.tube([c + s * (r * math.cos(TAU * i / 10)) + v * (r * math.sin(TAU * i / 10)) for i in range(11)], .021, mt, 5, **kw)
        h.hooks.append(tuple(c))

    def rungs(h, F, u, z0, z1, w=.24, step=.32):
        """壁に植えた手掛かり金物"""
        z = z0
        while z < z1:
            q = w * h.m.rnd(.94, 1.05)
            o, d = h.m.rnd(-.012, .012), .17 + h.m.rnd(-.012, .012)
            for s in (-1, 1):
                h.m.fbox(F, u + s * q + o - .014, u + s * q + o + .014, z - .014, z + .014, -.02, d, "iron", 2, "2- 2+", a=.35)
            h.m.fbox(F, u - q + o - .014, u + q + o + .014, z - .016, z + .016, d - .02, d + .014, "iron", 0, "", a=.35)
            z += step

    def rail_iron(h, A, B, hh=1.05, mat="steel", kick=True, seg=5):
        A, B = A3(A, float), A3(B, float)
        L = math.dist(A, B)
        n = max(1, round(L / 1.5))
        for i in range(n + 1):
            p = A + (B - A) * (i / n)
            if any(math.dist(p, q) < .06 for q in h.posts):
                continue
            h.posts.append(p)
            h.m.tube([p, p + UPZ * hh], .024, mat, 5, g=.1)
            h.m.obox(p + UPZ * .02, (X, Y, UPZ), (.07, .07, .02), mat, 0, "2-", g=.3)
        for zz, r in ((hh, .026), (hh * .55, .016)):
            h.m.tube([A + UPZ * zz, B + UPZ * zz], r, mat, seg, g=.1, caps=True)
        if kick and abs(A[2] - B[2]) < .1:
            h.bar(A + UPZ * .09, B + UPZ * .09, .012, .14, mat, g=.3)

    def lamp(h, F, u, z):
        p, h.plit = h.plit, 1.0
        gh.lantern(h, F, u, z)
        h.plit = p

    def waves(h, F, u, z, w, mat="trim", n=.0, k=3):
        """社紋: 三段の波線"""
        for i in range(k):
            pts = [(u - w / 2 + w * j / 16, z - i * w * .2 + w * .055 * math.sin(TAU * 2 * j / 16)) for j in range(17)]
            h.stroke(F, pts, w * .085, n - .01, n + .055, mat, g=.05)


# ================================================================ 仕上げ
def noise(p, s=1.0, ph=0.0):
    q = p * s
    v = np.sin(q[:, 0] * 1.31 + q[:, 2] * .77 + ph) * np.cos(q[:, 1] * 1.17 - q[:, 2] * .41 + ph * 2)
    return .5 + .25 * v + .25 * np.sin(q[:, 0] * 2.9 - q[:, 1] * 2.3 + q[:, 2] * 1.9 + ph)


def weather(h):
    """雨だれ・足元の汚れ・上面の苔を頂点カラーへ足す"""
    m = h.m
    V = np.array(m.v)
    N = np.zeros_like(V)
    st, met, pl, tl = (np.zeros(len(V), bool) for _ in range(4))
    names = m.slots
    for f, mi in zip(m.f, m.m):
        p = V[f]
        n = np.cross(p[1] - p[0], p[-1] - p[0])
        n = n / (np.linalg.norm(n) or 1)
        N[f] += n
        st[f] = names[mi] in STONE
        met[f] = names[mi] in ("glass", "lit", "enamel", "brass")
        pl[f] = SLOT[names[mi]][1] == "PlasterLime"
        tl[f] = names[mi] in ("clay", "slate")
    N /= np.maximum(1e-6, np.linalg.norm(N, axis=1, keepdims=True))
    C = np.array(m.c, float)
    n1, n2 = noise(V, 1.7, 1.0), noise(V * A3((1, 1, .22)), 3.1, 2.0)
    G, B = C[:, 0].copy(), C[:, 1].copy()
    up = np.clip(N[:, 2], 0, 1)
    up = np.where(tl, up * .12, up)                     # 瓦は屋根側で苔を付け済み
    ver = np.abs(N[:, 2]) < .5
    for z in h.lv:
        d = z - V[:, 2]
        G += np.where(ver & (d > -.02) & (d < 2.4), np.exp(-np.maximum(d, 0) / .8) * (.18 + .55 * n2), 0)
    G = np.where(pl, C[:, 0] + (G - C[:, 0]) * .45, G)
    foot = np.exp(-np.maximum(V[:, 2], 0) / 1.1)
    G += foot * (.25 + .3 * n1)
    B = np.where(st, B + foot * (.25 + .5 * n1) + up * (.1 + .62 * n1 * n1) + (N[:, 1] < -.5) * np.where(tl, .03, .22) * n2, B * .4)
    B += np.where(st & ver & (n2 > .8), .25, 0)
    C[:, 0], C[:, 1] = np.where(met, C[:, 0] * .6, np.clip(G, 0, 1)), np.clip(B, 0, .85)
    m.c = [tuple(c) for c in C]


def fix_uv(ob):
    """UV が線や点に潰れた面 (棟瓦の小口・梁の木口・手すりの天端) を箱投影で張り直す。
    潰れたままだと UE が接線を作れず、法線マップが黒い筋になる"""
    me = ob.data
    uv = me.uv_layers[0].uv
    size = [next((v[2] for v in SLOT.values() if v[0] == m.name), 2.0) for m in me.materials]
    n = 0
    for p in me.polygons:
        li = list(p.loop_indices)
        q = [uv[i].vector.copy() for i in li]
        a = sum(abs((q[i] - q[0]).cross(q[i + 1] - q[0])) / 2 for i in range(1, len(q) - 1))
        nm = me.materials[p.material_index].name
        t = size[p.material_index]
        if p.area < 1e-7 or a * t * t * 400 > p.area or "Glass" in nm or nm == "MI_Lantern":
            continue
        ax = max(range(3), key=lambda k: abs(p.normal[k]))
        u, v = ((1, 2), (0, 2), (0, 1))[ax]
        k = .12 / t if "Roof" in nm else 1 / t                 # 瓦は 1 枚の模様の内側に収める
        o = sum((x for x in q), Vector((0, 0))) / len(q)
        for i in li:
            c = me.vertices[me.loops[i].vertex_index].co - p.center
            uv[i].vector = (o.x + c[u] * k, o.y + c[v] * k)
        n += 1
    return n


def settle(h, ob):
    """立ち位置と鉤の点を実際の面へ合わせる。半寄棟では棟が短く、roof() の点が宙に浮くため"""
    t = BVHTree.FromPolygons([v.co for v in ob.data.vertices], [tuple(p.vertices) for p in ob.data.polygons])
    out = []
    for p in h.perch:
        for k in (1, .9, .8, .7, .6, .5):                      # 中央へ寄せながら足場を探す
            q = t.ray_cast(Vector((p[0] * k, p[1] * k, p[2] + .4)), Vector((0, 0, -1)), .9)
            if q[0] is not None and q[1].z > .3:
                out.append((q[0].x, q[0].y, q[0].z + .02))
                break
        else:
            print("  perch dropped", h.name, p)
    h.perch = out
    for i, p in enumerate(h.hooks):
        q = t.find_nearest(Vector(p))
        if q[3] > .35:
            h.hooks[i] = tuple(q[0] + q[1] * .05)


def done(h, ao=True, floor="Stone", wall="Stone", flags=()):
    weather(h)
    ob = h.m.build(h.name, ao=ao)
    fix_uv(ob)
    settle(h, ob)
    cols = [ucx_hull(h.name, [tuple(map(float, p)) for p in c], i) for i, c in enumerate(h.col)]
    lo, hi = bounds(ob)
    kit = {"wall": wall, "floor": floor, "flags": list(flags), "hooks": [ue_loc(p) for p in h.hooks], "perch": [ue_loc(p) for p in h.perch],
           "ledges": [[ue_loc(p) for p in q] for q in h.ledges], "points": {k: [ue_loc(p) for p in v] for k, v in h.pts.items()},
           "tris": tris(ob), "size": [round((hi[i] - lo[i]) * 100, 1) for i in range(3)]}
    return ob, cols, kit


def loopledge(h, hx, hy, z, cx=0.0, cy=0.0):
    p = sq(cx, cy, hx, hy)
    h.ledges += [[(*p[i], z), (*p[(i + 1) % 4], z)] for i in range(4)]


# ================================================================ 時計塔
def clock_tower():
    lv = [7.6, 12.0, 16.0, 20.2, 24.2, 28.2, 31.8, 34.6, 43.2, 49.5, 53.3]
    h = LM("SM_ClockTower", 211, "ashlar", lv)
    m, R = h.m, h.m.rnd
    fr = lambda hx, cx=0.0, cy=0.0: rect_frames((cx - hx, cx + hx, cy - hx, cy + hx))
    # 台座と入口
    door = Op(0, 1.15, 0.36, 2.0, 1.25, 5)
    f0 = fr(4.5)["front"][0]
    base = [(0, -1), (0, .42), (-.07, .52), (-.07, 2.95)]
    h.band(sq(0, 0, 4.5), base, "ashlar", skip=(1,), cu=2.4)
    h.face(f0, -4.5, 4.5, -1, 2.95, [door.grow(.35, .0)], n=-.07, cu=2.2)
    h.face(f0, -4.5, 4.5, 2.95, 4.2, [], n=-.35)
    h.band(sq(0, 0, 4.5), [(-.07, 2.95), (.05, 3.05), (.05, 3.28), (-.38, 3.62)], "trim", skip=(1,))
    for a, b in ((-4.5, -1.75), (1.75, 4.5)):
        h.mold(f0, a, b, [(2.95, -.07), (3.05, .05), (3.28, .05), (3.62, -.38)], "trim")
    og = door.grow(.35)
    h.face(f0, -1.75, 1.75, 2.0, 4.6, [Op(0, 1.5, 2.0, 2.0, og.p, 5)], n=0.06, cu=9, cz=9, mat="trim")
    h.f([f0(-1.75, 4.6, .06), f0(1.75, 4.6, .06), f0(1.75, 4.6, -.4), f0(-1.75, 4.6, -.4)], "trim", UPZ)
    for s in (-1, 1):
        h.f([f0(s * 1.75, 2, .06), f0(s * 1.75, 4.6, .06), f0(s * 1.75, 4.6, -.4), f0(s * 1.75, 2, -.4)], "trim", f0.u * s)
        h.f([f0(s * 1.5, 2, .06), f0(s * 1.75, 2, .06), f0(s * 1.75, 2, -.1), f0(s * 1.5, 2, -.1)], "trim", -UPZ)
    h.reveal(f0, og, [(0, .06), (0, -.2), (-.12, -.26), (-.12, -.42), (-.35, -.62)], "trim")
    h.f([f0(*q, -.62) for q in door.path()], "oak", f0.n, k=.4)
    n = 11
    for i in range(n):                                  # 縦板の扉
        a, b = -1.13 + 2.26 * i / n, -1.13 + 2.26 * (i + 1) / n
        zt = min(z for u, z in door.arc() if a - .3 <= u <= b + .3) if i not in (0, n - 1) else 2.2
        m.fbox(f0, a + .004, b - .004, .38, max(2.0, zt), -.62, -.55 + R(-.01, .01), "oak", 1, "2-", a=R(.3, 1), g=.3)
    for z in (.9, 1.75):
        m.fbox(f0, -1.02, 1.02, z - .04, z + .04, -.56, -.525, "iron", 0, a=.4)
    for i in range(3):
        h.box(4.4, 5.55 - i * .32, -1.7 + i * .18, 1.7 - i * .18, -.6 if i == 0 else i * .12, (i + 1) * .12, "trim", "0- 2-", g=.35)
    h.waves(f0, 0, 4.25, .9, "brass", .06)
    # 胴: 隅の控えと蛇腹
    for sx in (-1, 1):
        for sy in (-1, 1):
            h.band(sq(sx * 3.75, sy * 3.75, .75), [(-.0, 3.3), (0, 11.7), (-.14, 12.05), (-.14, 19.6), (-.42, 20.3)], "ashlar", cu=9)
            for z in (7.6, 16.0):
                h.band(sq(sx * 3.75, sy * 3.75, .75), [(0 if z < 12 else -.14, z - .2), (.09 if z < 12 else -.05, z - .1), (.09 if z < 12 else -.05, z), (0 if z < 12 else -.14, z + .09)], "trim")
            h.quoins(sx * 4.0, sy * 4.0, sx, sy, 20.4, 34.4)
    for k, (sd, (F, L)) in enumerate(fr(4.05).items()):
        for a, b, hx, z0 in ((3.4, 20.2, 3.05, 5.2 + k * 1.05), (20.2, 34.6, 4.0, 21.6 + (k * 1.1) % 4)):
            F = Fr((F.n[0] * (4.05 if a < 20 else 4.0), F.n[1] * (4.05 if a < 20 else 4.0)), F.n)
            sl, z, j = [], z0, 0
            while z < b - 2.2:                          # 螺旋階段に沿って窓が段々に上がる
                if all(abs(z + .8 - q) > .95 for q in lv):
                    sl.append((R(-1.0, -.4) if j % 2 else R(.3, 1.1), z))
                z += 3.5 + R(-.1, .1)
                j += 1
            cur = a
            for u, z in sl:
                h.face(F, -hx, hx, cur, z - .3, cu=2.7)
                h.face(F, -hx, hx, z - .3, z + 1.9, [h.slit(F, u, z)], cu=2.7)
                cur = z + 1.9
            h.face(F, -hx, hx, cur, b, cu=2.7)
            for z in [q for q in lv if a < q <= b]:
                e = hx if a < 20 else 4.0
                h.mold(F, -e, e, [(z - .22, -.02), (z - .1, .11), (z + .0, .11), (z + .1, -.02)], "trim", caps=a > 20) if a < 20 else None
    for z in (24.2, 28.2, 31.8):
        h.band(sq(0, 0, 4.0), [(0, z - .22), (.12, z - .1), (.12, z), (0, z + .1)], "trim")
    # 文字盤の階
    h.band(sq(0, 0, 4.0), [(0, 34.35), (.14, 34.5), (.26, 34.6), (.26, 34.78), (.1, 34.95)], "trim")
    h.band(sq(0, 0, 4.1), [(0, 34.9), (0, 38.9), (0, 43.0)], "ashlar", cu=2.8)
    for sx in (-1, 1):
        for sy in (-1, 1):
            h.quoins(sx * 4.1, sy * 4.1, sx, sy, 35.0, 42.8, l=(.8, .5))
    h.band(sq(0, 0, 4.1), [(0, 42.75), (.12, 42.9), (.12, 43.08), (.24, 43.12), (.42, 43.5), (.52, 43.54), (.52, 43.88), (.47, 44.0)], "trim", cu=2.5)
    for F, L in fr(4.1).values():
        for i in range(9):
            u = -3.8 + 7.6 * i / 8
            m.fbox(F, u - .13, u + .13, 43.1, 43.46, .1, .36, "trim", 1, "2- 1+", a=R(.4, 1), g=.35)
    times = [(5, 18.5), (5, 17.0), (4, 30.0), (5, 19.5)]
    for k, (F, L) in enumerate(fr(4.1).values()):
        dial(h, F, 0, 38.95, 2.95, *times[k])
        for s in (-1, 1):
            h.ring(F(s * 3.45, 42.35, .03), F.n)
        m.fbox(F, -.9, .9, 35.35, 35.42, 0, .05, "trim", 0, a=.6)
        h.waves(F, 0, 35.95 - .35, .7, "trim", 0.0) if k % 2 else None
    # 制御室: 4 面のアーチ
    N = 6
    for i in range(N):
        for j in range(N):
            e = 4.58
            P = [(-e + 2 * e * (i + a) / N, -e + 2 * e * (j + b) / N, 44.0) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))]
            h.f(P, "flag", UPZ, a=.6, g=.15 + R(0, .2))
    A = Op(0, 1.2, 44.0, 46.95, 1.12, 8)
    lv2 = 49.4
    for F, L in fr(4.15).values():
        h.face(F, -4.15, 4.15, 44, lv2, [A], cu=2.4)
        Fi = Fr(F(0, 0, -.65), -F.n)
        h.face(Fi, -3.5, 3.5, 44, 49.3, [A], cu=2.4)
        h.reveal(F, A, [(0, 0), (0, -.3), (0, -.65)], "trim", g=.2)
        h.voussoirs(F, A, .34, -.02, .05)
        h.voussoirs(Fi, A, .28, -.02, .03)
        h.mold(F, -4.15, -1.2, [(46.75, 0), (46.82, .07), (46.98, .07), (47.03, 0)], "trim")
        h.mold(F, 1.2, 4.15, [(46.75, 0), (46.82, .07), (46.98, .07), (47.03, 0)], "trim")
        h.ring(F(0, 48.95, .02), F.n)
        for s in (-1, 1):                               # 天井を受ける持ち送り
            m.fbox(Fi, s * 2.35 - .14, s * 2.35 + .14, 48.35, 48.86, 0, .28, "trim", 1, "2-", g=.3)
    for sx in (-1, 1):
        for sy in (-1, 1):
            h.quoins(sx * 4.15, sy * 4.15, sx, sy, 44.05, 49.2, l=(.85, .5))
            h.pinnacle(sx * 3.88, sy * 3.88, 50.02, .5, 2.3)
    # 造作: 時計の駆動軸, 傘歯車, 壁際の長椅子, 工具棚
    for k, (F, L) in enumerate(fr(3.5).items() if False else fr(3.5).values()):
        G = Fr(F.o, -F.n)
        m.tube([G(2.95, 44.0, .22), G(2.95, 49.2, .22)], .035, "brass", 8, a=.6)
        for z in (45.1, 47.6):
            m.fbox(G, 2.87, 3.03, z - .05, z + .05, 0, .27, "iron", 0, "2-", a=.4)
        m.lathe(G(2.95, 0, .22), [(44.0, .12), (44.1, .12), (44.14, .06)], "iron", 10)
        h.disc(G, 2.95, 48.35, [(.2, .12), (.2, .17), (.16, .19), (0, .19)], "brass", 14, a=.5)
        if k != 2:                                      # 長椅子
            m.fbox(G, -3.2, -1.45, 44.42, 44.48, .02, .42, "oak", 0, "", a=R(.4, .9))
            for u in (-3.05, -1.6):
                m.fbox(G, u - .04, u + .04, 44.0, 44.42, .06, .38, "oak", 1, "1- 1+", a=.5)
        else:                                           # 棚と工具
            for z in (44.5, 45.15, 45.8):
                m.fbox(G, -3.2, -1.5, z, z + .035, .0, .3, "oak", 0, "2-", a=R(.4, .9), g=.2)
            for u in (-3.22, -1.5):
                m.fbox(G, u, u + .04, 44.0, 45.95, 0, .3, "oak", 1, "2-", a=.6)
            for u, z, rr in ((-2.9, 44.535, .11), (-2.5, 45.185, .09), (-1.9, 44.535, .13), (-2.1, 45.185, .1)):
                m.lathe(G(u, z, .15), [(0, rr), (.22, rr), (.25, rr * .6), (.3, rr * .6)], "brass" if rr < .1 else "iron", 8, a=R(.3, .9))
    hole = 1.25
    for x in (-2.35, 2.35, -hole - .12, hole + .12):     # 鐘室床の大梁
        h.box(x - .14, x + .14, -3.5, 3.5, 48.86, 49.22, "oak", "1- 1+", grain=1, a=R(.3, .9), g=.2)
    for y in (-hole - .12, hole + .12):
        h.box(-hole, hole, y - .12, y + .12, 48.9, 49.2, "oak", "0- 0+", a=R(.3, .9), g=.2)
    planks(h, -3.5, 3.5, -3.5, 3.5, 49.22, 49.28, "oak", axis="Y", hole=(-hole - .05, hole + .05, -hole - .05, hole + .05), under=True)
    h.band(sq(0, 0, 4.15), [(0, 49.35), (.1, 49.45), (.32, 49.7), (.4, 49.72), (.4, 49.92), (.34, 50.0)], "trim", cu=2.5)
    for a, b, c, d in ((-4.5, 4.5, -4.5, -hole), (-4.5, 4.5, hole, 4.5), (-4.5, -hole, -hole, hole), (hole, 4.5, -hole, hole)):
        k1, k2 = max(1, round((b - a) / 1.8)), max(1, round((d - c) / 1.8))
        for i in range(k1):
            for j in range(k2):
                h.f([(a + (b - a) * (i + p) / k1, c + (d - c) * (j + q) / k2, 50.0) for p, q in ((0, 0), (1, 0), (1, 1), (0, 1))], "flag", UPZ, g=.2 + R(0, .2))
    for F, s in ((Fr((-hole, 0), (1, 0)), 1), (Fr((hole, 0), (-1, 0)), 1), (Fr((0, -hole), (0, 1)), 1), (Fr((0, hole), (0, -1)), 1)):
        m.fbox(F, -hole - .14, hole + .14, 49.2, 50.16, -.14, 0.0, "oak", 0, "", a=R(.4, .9), g=.25)
    # 鐘室
    ops = [Op(-1.3, .82, 50, 52.0, 1.0, 5), Op(1.3, .82, 50, 52.0, 1.0, 5)]
    for F, L in fr(3.3).values():
        h.face(F, -3.3, 3.3, 50, 53.4, ops, cu=2.4)
        Fi = Fr(F(0, 0, -.5), -F.n)
        h.face(Fi, -2.8, 2.8, 50, 53.4, ops, cu=2.4)
        for o in ops:
            h.reveal(F, o, [(0, 0), (0, -.5)], "trim", g=.25)
            h.voussoirs(F, o, .24, -.02, .04)
        m.fbox(F, -3.3, 3.3, 51.84, 51.98, 0, .05, "trim", 0) if False else None
        # 外へ突き出す巻き上げ梁
        h.bar(F(0, 53.0, -2.6), F(0, 53.03, 1.75), .24, .28, "oak", a=.6)
        h.bar(F(0, 52.05, .02), F(0, 52.88, 1.0), .14, .16, "oak", a=.5)
        h.ring(F(0, 52.88, 1.55), -UPZ, r=.13)
        h.cb(*sorted((float(F(-.12, 0, 0)[0]), float(F(.12, 0, 1.75)[0]))), *sorted((float(F(-.12, 0, 0)[1]), float(F(.12, 0, 1.75)[1]))), 52.85, 53.15)
    for x in (-.85, .85):                               # 鐘を吊る組み
        h.box(x - .15, x + .15, -2.8, 2.8, 52.45, 52.85, "oak", "1- 1+", grain=1, g=.2)
        h.hooks.append((x, 0, 52.45))
    for y in (-1.75, 1.75):
        h.box(-2.8, 2.8, y - .13, y + .13, 52.86, 53.14, "oak", "0- 0+", g=.2)
        h.hooks.append((0, y, 52.85))
    h.f([(-2.8, -2.8, 53.36), (2.8, -2.8, 53.36), (2.8, 2.8, 53.36), (-2.8, 2.8, 53.36)], "oak", -UPZ, g=.4)
    h.band(sq(0, 0, 3.3), [(0, 53.2), (.1, 53.28), (.3, 53.5), (.42, 53.52), (.42, 53.72), (.3, 53.76)], "trim", cu=2.4)
    cap = [(.52, 53.72), (.52, 53.84), (.22, 53.98), (.0, 54.2), (-.1, 54.5), (-.2, 54.9), (-.42, 55.3), (-.82, 55.68), (-1.4, 56.0), (-2.0, 56.28), (-2.35, 56.55)]
    h.band(sq(0, 0, 3.3), cap, "copper", cu=1.7, g=.1)
    h.f([(x, y, 53.73) for x, y in sq(0, 0, 3.8)], "copper", -UPZ, g=.5)
    for sx in (-1, 1):
        for sy in (-1, 1):
            m.tube([(sx * (3.3 + o + .01), sy * (3.3 + o + .01), z + .02) for o, z in cap[1:]], .055, "copper", 6, a=.8)
    for F, L in fr(3.3).values():
        for f in (-.5, 0, .5):
            m.tube([F(f * (3.3 + o) * (1 if i < 7 else .99), z + .02, o + .01) for i, (o, z) in enumerate(cap) if i], .03, "copper", 4, a=.8)
    h.band(sq(0, 0, .95), [(0, 56.5), (.12, 56.58), (.12, 56.7), (-.1, 56.78), (-.45, 57.05), (-.75, 57.35), (-.86, 57.5)], "copper")
    m.lathe((0, 0, 57.4), [(0, .1), (.05, .22), (.14, .27), (.24, .22), (.3, .07), (.42, .05), (.75, .025), (.9, .0)], "brass", 10, a=.7, g=.1)
    # 裏面の梯子
    Fb = Fr((-4.0, 0), (-1, 0))
    h.rungs(Fr((-4.05, 0), (-1, 0)), 1.7, .5, 20.1)
    h.rungs(Fb, 1.7, 20.5, 34.2)
    h.rungs(Fr((-4.1, 0), (-1, 0)), 3.3, 35.1, 43.0)
    # 衝突
    h.cb(-4.45, 4.45, -4.45, 4.45, -1, 3.45)
    h.cb(-4.05, 4.05, -4.05, 4.05, 3.4, 20.3)
    for sx in (-1, 1):
        for sy in (-1, 1):
            h.cb(*sorted((sx * 3.0, sx * 4.45)), *sorted((sy * 3.0, sy * 4.45)), 3.4, 19.8)
            h.cb(*sorted((sx * 1.2, sx * 4.15)), *sorted((sy * 3.5, sy * 4.15)), 44, 49.3)
            h.cb(*sorted((sx * 3.5, sx * 4.15)), *sorted((sy * 1.2, sy * 3.5)), 44, 49.3)
            h.cb(*sorted((sx * 2.12, sx * 3.3)), *sorted((sy * 2.12, sy * 3.3)), 50, 53.4)
            h.cb(sx * 3.88 - .27, sx * 3.88 + .27, sy * 3.88 - .27, sy * 3.88 + .27, 50, 51.6)
    h.cb(-4.05, 4.05, -4.05, 4.05, 20.3, 43.1)
    h.col.append([(x, y, 43.0) for x, y in sq(0, 0, 4.2)] + [(x, y, z) for x, y in sq(0, 0, 4.6) for z in (43.5, 44.0)])
    for a, b, c, d in ((-1.2, 1.2, 3.5, 4.15), (-1.2, 1.2, -4.15, -3.5), (3.5, 4.15, -1.2, 1.2), (-4.15, -3.5, -1.2, 1.2)):
        h.cb(a, b, c, d, 47.95, 49.3)
    for a, b, c, d in ((-.48, .48, 2.8, 3.3), (-.48, .48, -3.3, -2.8), (2.8, 3.3, -.48, .48), (-3.3, -2.8, -.48, .48)):
        h.cb(a, b, c, d, 50, 53.4)
    for a, b, c, d in ((-4.5, 4.5, -4.5, -hole), (-4.5, 4.5, hole, 4.5), (-4.5, -hole, -hole, hole), (hole, 4.5, -hole, hole)):
        h.cb(a, b, c, d, 48.9, 50.0)
    for x in (-.85, .85):
        h.cb(x - .15, x + .15, -2.8, 2.8, 52.45, 52.85)
    h.col.append([(x, y, z) for x, y in sq(0, 0, 3.78) for z in (53.4, 53.86)] + [(x, y, 54.4) for x, y in sq(0, 0, 3.25)])
    h.col.append([(x, y, 54.3) for x, y in sq(0, 0, 3.25)] + [(x, y, 55.3) for x, y in sq(0, 0, 2.9)] + [(x, y, 56.0) for x, y in sq(0, 0, 1.95)] + [(x, y, 56.7) for x, y in sq(0, 0, 1.0)] + [(0, 0, 58.2)])
    h.perch += [(2.2, 2.2, 44.05), (0, 0, 44.05), (3.9, 0, 50.05), (-3.9, 0, 50.05), (0, 3.9, 50.05), (0, -3.9, 50.05)]
    for z, e in ((44, 4.6), (50, 4.5), (53.86, 3.8), (34.75, 4.25), (28.2, 4.12), (24.2, 4.12)):
        loopledge(h, e, e, z)
    h.pts = {"console": [(1.9, 0, 44.0)], "bell": [(0, 0, 52.45)], "arches": [(4.15, 0, 44), (0, 4.15, 44), (-4.15, 0, 44), (0, -4.15, 44)], "ladder": [(-4.3, -1.7, 0.0)]}
    return h, dict(flags=["Climb"])


def dial(h, F, u, z, r, hr, mi):
    """文字盤: 石の輪, 琺瑯引きの鉄板 12 枚, 鍛鉄の数字, 真鍮の分目盛, 針"""
    m, R = h.m, h.m.rnd
    h.disc(F, u, z, [(r + .28, -.01), (r + .28, .07), (r + .2, .13), (r + .02, .15), (r - .06, .1), (r - .14, .04)], "trim", 40)
    for i in range(12):
        a = TAU * i / 12
        P = [(rr * math.cos(a + d), rr * math.sin(a + d)) for rr, d in ((r - .1, .008), (r - .1, .26), (r - .1, .516), (1.48, .516), (1.48, .26), (1.48, .008))]
        nn = .05 + R(-.004, .006)
        t = SLOT["enamel"][2]
        o = (R(), R())
        h.f([F(u + p, z + q, nn) for p, q in P], "enamel", F.n, uv=[(o[0] + p / t, o[1] + q / t) for p, q in P], a=R(.4, 1), g=.1)
    h.disc(F, u, z, [(r - .06, .02), (1.4, .02)], "iron", 24, k=.4)
    h.disc(F, u, z, [(1.52, .03), (1.52, .085), (1.42, .085), (1.40, .03)], "brass", 36, a=.7)
    h.disc(F, u, z, [(1.42, .04), (0.0, .04)], "copper", 24, a=.5, g=.2)
    h.disc(F, u, z, [(r - .13, .03), (r - .13, .075), (r - .17, .075), (r - .17, .03)], "iron", 40)
    for i in range(60):
        a, b = TAU * i / 60, i % 5 == 0
        c, s = math.cos(a), math.sin(a)
        l, w = (.13, .028) if b else (.07, .012)
        rr = r - .24
        d, e = F.u * c + UPZ * s, F.u * -s + UPZ * c
        m.obox(F(u + rr * c, z + rr * s, .065), (d, e, F.n), (l / 2, w, .018), "iron", 0, "2- 0- 0+", a=.5)
    rom = ["XII", "I", "II", "III", "IIII", "V", "VI", "VII", "VIII", "IX", "X", "XI"]
    H, W = .72, {"I": .17, "V": .40, "X": .42}
    for i, tx in enumerate(rom):
        a = TAU * i / 12
        up, rt = A3((math.sin(a), math.cos(a))), A3((math.cos(a), -math.sin(a)))
        c0 = up * ((r - .3 + 1.5) / 2 - .02)
        x = -sum(W[c] for c in tx) / 2
        for j, c in enumerate(tx):
            w = W[c]
            xm = x + w / 2
            st = {"I": [((xm, -H / 2), (xm, H / 2), .085)], "V": [((xm - .13, H / 2), (xm, -H / 2), .085), ((xm + .13, H / 2), (xm, -H / 2), .045)],
                  "X": [((xm - .14, H / 2), (xm + .14, -H / 2), .085), ((xm + .14, H / 2), (xm - .14, -H / 2), .045)]}[c]
            for q, (p0, p1, ww) in enumerate(st):
                P0, P1 = c0 + rt * p0[0] + up * p0[1], c0 + rt * p1[0] + up * p1[1]
                A, B = F(u + P0[0], z + P0[1], .075 + .004 * q), F(u + P1[0], z + P1[1], .075 + .004 * q)
                h.bar(A, B, ww, .05, "iron", up=F.n, skip="2-", a=.35, g=0)
            x += w
        for e in (-H / 2, H / 2):                       # 上下のひげ
            P0, P1 = c0 + rt * (-sum(W[c] for c in tx) / 2) + up * e, c0 + rt * (sum(W[c] for c in tx) / 2) + up * e
            h.bar(F(u + P0[0], z + P0[1], .072), F(u + P1[0], z + P1[1], .072), .035, .045, "iron", up=F.n, skip="2-", a=.35, g=0)
    for ang, ln, w, nn, tail in (((hr % 12 + mi / 60) * 30, 1.5, .17, .17, .45), (mi * 6, 2.42, .12, .23, .75)):
        a = math.radians(ang)
        up, rt = A3((math.sin(a), math.cos(a))), A3((math.cos(a), -math.sin(a)))
        P = [(-w * .55, -tail), (w * .55, -tail), (w * .45, 0), (w * .5, ln * .62), (w * 1.25, ln * .74), (0, ln), (-w * 1.25, ln * .74), (-w * .5, ln * .62), (-w * .45, 0)]
        Q = [(u + rt[0] * p + up[0] * q, z + rt[1] * p + up[1] * q) for p, q in P]
        for s in (0, 4, 7):                             # 前面 (凸に割る)
            idx = {0: (0, 1, 2, 3, 7, 8), 4: (3, 4, 5, 6, 7), 7: ()}[s]
            if idx:
                h.f([F(*Q[k], nn) for k in idx], "iron", F.n, a=.3, g=0, k=.75)
        for k in range(9):
            q0, q1 = Q[k], Q[(k + 1) % 9]
            c = A3(q0) + A3(q1) - 2 * A3((u, z)) - 2 * up * ln * .4
            h.f([F(*q0, nn), F(*q1, nn), F(*q1, nn - .045), F(*q0, nn - .045)], "iron", F.u * c[0] + UPZ * c[1], a=.3, g=0)
        h.disc(F, u - up[0] * tail, z - up[1] * tail, [(.17, nn - .04), (.17, nn + .012), (0, nn + .02)], "brass", 12)
    h.disc(F, u, z, [(.26, .03), (.24, .2), (.18, .27), (.08, .3), (0, .31)], "brass", 16)


def planks(h, x0, x1, y0, y1, z0, z1, mat="plank", axis="X", hole=None, under=False, w=.24, gap=.008, miss=0.0, over=0.0):
    """板を 1 枚ずつ敷く。axis = 板の長手"""
    m = h.m
    a, b = (y0, y1) if axis == "X" else (x0, x1)
    n = max(1, round((b - a) / w))
    e = [a + (b - a) * (i + (m.rnd(-.12, .12) if 0 < i < n else 0)) / n for i in range(n + 1)]
    for i in range(n):
        p, q = e[i] + gap / 2, e[i + 1] - gap / 2
        s0, s1 = (x0, x1) if axis == "X" else (y0, y1)
        segs = [(s0 - m.rnd(0, over), s1 + m.rnd(0, over))]
        if hole:
            ha, hb, hc, hd = (hole[2], hole[3], hole[0], hole[1]) if axis == "X" else hole
            if q > ha + .01 and p < hb - .01:
                segs = [(s0, hc), (hd, s1)]
        for s, t in segs:
            if t - s < .05 or m.rnd() < miss:
                continue
            d = m.rnd(-.006, .006)
            if axis == "X":
                h.box(s, t, p, q, z0 + d, z1 + d, mat, "" if under else "2-", 0, a=m.rnd(.3, 1), g=m.rnd(.05, .35))
            else:
                h.box(p, q, s, t, z0 + d, z1 + d, mat, "" if under else "2-", 1, a=m.rnd(.3, 1), g=m.rnd(.05, .35))


# ================================================================ 大聖堂
def cathedral():
    lv = [10.0, 21.6, 34.6]
    h = LM("SM_Cathedral", 331, "ashlar", lv)
    m, R = h.m, h.m.rnd
    XF, XB, bays = 17.6, -19.0, 6
    pitch = (XF - XB) / bays
    Yn, Ya, Zr = 5.5, 9.0, 29.6
    plinth = [(-1, .16), (.7, .16), (1.0, .0)]
    for sg in (-1, 1):
        Fa, Fn = Fr(((XF + XB) / 2, sg * Ya), (0, sg)), Fr(((XF + XB) / 2, sg * Yn), (0, sg))
        L = (XF - XB) / 2
        cs = [-L + pitch * (i + .5) for i in range(bays)]
        # 側廊
        wo = [Op(c + R(-.02, .02), 1.25, 3.0 + R(-.02, .02), 6.3, 1.7) for c in cs]
        h.face(Fa, -L, L, -1, 9.7, wo, cu=2.4)
        h.mold(Fa, -L, L, plinth, "trim")
        h.mold(Fa, -L, L, [(9.45, 0), (9.6, .1), (9.75, .28), (9.95, .3), (10.02, .24)], "trim")
        for o in wo:
            h.gothic(Fa, o, 2, lit=.28)
        # 高窓の壁
        wo = [Op(c, 1.45, 14.6 + R(-.02, .02), 18.3, 1.6) for c in cs]
        h.face(Fn, -L, L, 12.6, 21.7, wo, cu=2.4)
        for o in wo:
            h.gothic(Fn, o, 3 if sg * o.uc < 8 else 4, lit=.16)
        h.mold(Fn, -L, L, [(13.35, -.01), (13.45, .1), (13.6, .1), (13.75, -.01)], "trim")
        h.mold(Fn, -L, L, [(21.35, 0), (21.5, .12), (21.75, .34), (21.95, .36), (22.05, .3)], "trim")
        # 側廊の片流れ
        A, B = Fa(-L, 9.98, .42), Fa(L, 9.98, .42)
        C, D = Fn(L, 13.4, -.02), Fn(-L, 13.4, -.02)
        h.slope([A, B, C, D] if sg > 0 else [A, B, C, D], "copper", 18, 3, .1, seam=1.0, edges=(0, 1, 3), under="trim", sag=.02)
        h.cb(*sorted((XB, XF)), *sorted((sg * Yn, sg * Ya)), -1, 9.9)
        h.col.append([(x, sg * y, z) for x in (XB, XF) for y, z in ((Yn, 9.8), (Ya + .42, 9.85), (Ya + .42, 10.0), (Yn, 13.45))])
        # 側廊の端 (後陣側)
        Fe = Fr((XB, sg * (Yn + Ya) / 2), (-1, 0))
        o = Op(0, 1.05, 3.2, 6.6, 1.7)
        h.face(Fe, -1.75, 1.75, -1, 9.98, [o], cu=2)
        h.gothic(Fe, o, 2, lit=.6)
        q = [(-1.75, 9.98), (1.75, 9.98), (1.75, 13.45), (-1.75, 13.45)]
        q = [p for p in q if not (p[1] > 13 and (p[0] * float(Fe.u[1]) > 0) == (sg > 0))]
        h.f([Fe(*p) for p in q], "ashlar", Fe.n)
        # 控え壁と飛び梁
        for i in range(bays + 1):
            x = XB + pitch * i
            if i == bays:
                continue
            x += .5 if i == 0 else 0
            h.stack((x, 0), (0, sg), .52, [(-1, Ya - .1, 12.16), (.7, Ya - .1, 12.16), (1.0, Ya - .1, 12.0), (6.4, Ya - .1, 12.0), (7.2, Ya - .1, 11.45), (11.6, Ya - .1, 11.45),
                                           (12.2, Ya - .1, 11.05), (16.6, Ya - .1, 11.05)])
            F = Fr((x, sg * 11.05), (0, sg))
            for z, o in ((6.35, .95), (11.55, .4)):     # 水切り
                h.mold(F, -.6, .6, [(z - .12, o), (z - .02, o + .1), (z + .1, o + .1), (z + .2, o)], "trim", a=.7)
            h.band(sq(x, sg * 9.97, .52, 1.07), [(0, 16.3), (.1, 16.42), (.1, 16.62), (0, 16.7)], "trim")
            h.f([(x - .52, sg * 8.9, 16.7), (x + .52, sg * 8.9, 16.7), (x + .52, sg * 11.04, 16.7), (x - .52, sg * 11.04, 16.7)], "trim", UPZ, g=.3, b=.4)
            h.pinnacle(x, sg * 10.35, 16.68, .8 + R(-.02, .02), 4.0 + R(-.1, .1), crockets=True)
            if not (i == 3 and sg > 0):
                h.flyer((x, 0), (0, sg), .3, Yn, 9.0, 13.9, 17.9, 15.9, 19.5)
            else:                                       # 1 本だけ木の支保工で補強中
                h.flyer((x, 0), (0, sg), .3, Yn, 9.0, 13.9, 17.9, 15.9, 19.5)
                for e in (-.2, .2):
                    h.bar((x + e, sg * 8.75, 12.2), (x + e, sg * 6.0, 17.3), .16, .16, "oak")
                    h.bar((x + e, sg * 5.62, 13.5), (x + e, sg * 6.6, 16.6), .14, .14, "oak")
            h.stack((x, 0), (0, sg), .36, [(12.8, Yn - .1, Yn + .42), (20.6, Yn - .1, Yn + .42), (21.3, Yn - .1, Yn + .05)], "trim")
            # 竜頭の代わりの真っ直ぐな吐水口
            F = Fr((x, sg * Yn), (0, sg))
            h.bar(F(0, 21.2, .1), F(0, 21.05, 1.35), .26, .28, "trim", g=.4, b=.5)
            h.hooks.append(tuple(F(0, 21.0, 1.2)))
            h.col.append([(x + a, sg * s, z) for a in (-.52, .52) for s, z in ((Ya - .1, -1), (12.05, -1), (12.05, 6.6), (11.45, 11.8), (11.05, 12.2), (11.05, 16.7), (Ya - .1, 16.7))])
            h.perch.append((x, sg * 9.45, 16.75))
    # 身廊の屋根
    e = .75
    for sg in (-1, 1):
        a, b = (XB, XF + 7.0) if sg < 0 else (XF + 7.0, XB)
        h.slope([(a, sg * (Yn + e), 21.95), (b, sg * (Yn + e), 21.95), (b, sg * .3, Zr), (a, sg * .3, Zr)], "copper", 26, 6, .14, seam=1.0, wob=.018, edges=(0, 1, 3), under="trim", sag=.05)
    for i in range(24):                                 # 走れる棟: 幅 0.75 の銅板の笠
        x0, x1 = XB - .2 + (XF + 6.9 - XB) * i / 24, XB - .2 + (XF + 6.9 - XB) * (i + 1) / 24
        d = -.05 * math.sin(math.pi * (i + .5) / 24) + R(-.008, .008)
        h.box(x0, x1 - .008, -.38, .38, Zr - .06 + d, Zr + .1 + d, "copper", "2-", a=R(.3, 1), g=.1)
        if i % 3 == 1:
            for s in (-1, 1):
                h.bar((x0, s * .37, Zr + .02 + d), (x0, s * .6, Zr - .28 + d), .05, .05, "iron")
    for x in (-13.0, -5.0, 3.0, 11.0):                   # 小屋裏の換気窓
        for sg in (-1, 1):
            lucarne(h, x + sg * 1.5, sg, Yn + e, 21.95, Zr, 24.6 + R(-.1, .1))
    h.col.append([(x, sg * y, z) for x in (XB, XF + 7.0) for sg in (-1, 1) for y, z in ((Yn + e, 21.85), (Yn + e, 22.0), (.38, Zr + .1))])
    h.cb(XB, XF, -Yn, Yn, -1, 21.9)
    for x in (-18, -10, -2, 6, 14, 21):
        h.perch.append((x, 0, Zr + .12))
    h.ledges.append([(XB, 0, Zr + .1), (XF + 6.8, 0, Zr + .1)])
    for sg in (-1, 1):
        h.ledges += [[(XB, sg * (Yn + e), 22), (XF, sg * (Yn + e), 22)], [(XB, sg * (Ya + .4), 10), (XF, sg * (Ya + .4), 10)]]
    # 後陣
    P = [(XB + Yn * math.cos(a), Yn * math.sin(a)) for a in [math.pi / 2 + math.pi * i / 5 for i in range(6)]]
    rf = lambda o: [(XB + (Yn + o) * math.cos(a), (Yn + o) * math.sin(a)) for a in [math.pi / 2 + math.pi * i / 5 for i in range(6)]]
    apex = (XB, 0, Zr)
    for i in range(5):
        a, b = A3(P[i]), A3(P[i + 1])
        d = unit(b - a)
        F = Fr((a + b) / 2, (d[1], -d[0]))
        L = math.dist(a, b) / 2
        o = Op(0, .95, 3.4, 17.0, 1.8)
        h.face(F, -L, L, -1, 21.7, [o], cu=2)
        h.gothic(F, o, 2, lit=1.0 if i == 2 else .3, w=.12)
        t = .13
        h.mold(F, -L - .12, L + .12, [(10.4, -.42), (10.4, -.2), (10.62, -.2), (10.62, -.42)], "trim", caps=False)
        h.mold(F, -L - .05, L + .05, plinth, "trim", caps=False)
        h.mold(F, -L - t, L + t, [(21.35, 0), (21.5, .12), (21.75, .34), (21.95, .36), (22.05, .3)], "trim", caps=False)
        q = rf(e * 1.05)
        A, B = (*q[i], 21.95), (*q[i + 1], 21.95)
        n = 4
        rows = [[A3(A) + (A3(apex) - A3(A)) * s, A3(A) * .5 + A3(B) * .5 + (A3(apex) - A3(A) * .5 - A3(B) * .5) * s, A3(B) + (A3(apex) - A3(B)) * s] for s in np.linspace(0, .97, n + 1)]
        sl = math.dist(rows[0][1], apex)
        h.lattice([r for r in rows], [[(k * math.dist(r[0], r[2]) / 4, s * sl / 2) for k in range(3)] for s, r in zip(np.linspace(0, .97, n + 1), rows)], "copper", b=.1)
        h.f([A, B, (*P[i + 1], 21.9), (*P[i], 21.9)], "trim", -UPZ, g=.5)
        h.f([A, B, (B[0], B[1], 21.82), (A[0], A[1], 21.82)], "copper", F.n)
        for s in (A3(A),):
            m.tube([s + UPZ * .05, A3(apex) * .97 + s * .03 + UPZ * .05], .07, "copper", 5)
        m.tube([(A3(A) + A3(B)) / 2 + UPZ * .04, A3(apex) * .9 + (A3(A) + A3(B)) * .05 + UPZ * .04], .035, "copper", 4)
    for i in range(1, 5):
        a = math.pi / 2 + math.pi * i / 5
        d = (math.cos(a), math.sin(a))
        h.stack((XB, 0), d, .42, [(-1, 5.3, 7.1), (.7, 5.3, 7.1), (1.0, 5.3, 7.0), (9.0, 5.3, 7.0), (9.8, 5.3, 6.5), (16.5, 5.3, 6.5), (17.6, 5.3, 5.9), (20.4, 5.3, 5.9), (21.2, 5.3, 5.4)])
        h.pinnacle(XB + d[0] * 6.55, d[1] * 6.55, 16.0, .62, 3.4)
        c = A3((XB, 0, 0)) + A3((*d, 0)) * 1.0
        ee = A3((-d[1], d[0], 0))
        h.col.append([A3((XB, 0, 0)) + A3((*d, 0)) * s + ee * w + UPZ * z for w in (-.42, .42) for s, z in ((5.2, -1), (7.05, -1), (7.0, 9.4), (6.5, 16.8), (5.9, 20.4), (5.2, 21))])
        h.hooks.append((XB + d[0] * 6.55, d[1] * 6.55, 18.6))
    h.col.append([(*p, z) for p in P for z in (-1, 21.9)])
    h.col.append([(*p, z) for p in rf(e) for z in (21.85, 22)] + [apex])
    m.lathe((XB - .3, 0, Zr - .2), [(0, .28), (.3, .3), (.42, .14), (1.0, .09), (1.15, .2), (1.35, .24), (1.5, .16), (1.62, .05), (2.6, .03), (2.7, 0)], "copper", 8)
    h.hooks.append((XB - .3, 0, Zr + .9))
    # 双塔
    for sg in (-1, 1):
        church_tower(h, 21.6, sg * 7.6, sg)
    front(h)
    h.pts = {"portal": [(26, 0, 0)], "ridge": [(XB, 0, Zr + .1), (XF + 6.8, 0, Zr + .1)], "tower_gallery": [(25.3, 7.6, 35.0), (25.3, -7.6, 35.0)]}
    return h, dict(flags=[])


def lucarne(h, x, sg, ye, ze, zr, z, w=.55, hh=1.0):
    """銅葺き屋根の三角の換気窓。足掛かりになる"""
    m = h.m
    tp = (zr - ze) / (ye - .3)
    yr = lambda zz: ye - (zz - ze) / tp
    F = Fr((x, sg * (yr(z) + .1)), (0, sg))
    h.f([F(-w, z, 0), F(w, z, 0), F(0, z + hh, 0)], "oak", F.n, k=.35, g=.6)
    for i in range(4):
        zz = z + .12 + i * .19
        e = w * (1 - (zz - z) / hh) - .04
        h.bar(F(-e, zz, .0), F(e, zz, .0), .1, .03, "oak", up=F.n * .7 + UPZ * .7)
    dp = yr(z) + .1 - yr(z + hh)
    for s in (-1, 1):
        q = [F(s * (w + .1), z - .1, .16), F(0, z + hh + .08, .16), F(0, z + hh + .08, -dp - .3), F(s * (w + .1), z - .1, -.35)]
        n = np.cross(q[1] - q[0], q[2] - q[0])
        n = unit(n if n[2] > 0 else -n)
        h.f(q, "copper", n, a=.7)
        h.f([p - n * .06 for p in q], "copper", -n, g=.5)
        h.f([q[0], q[1], q[1] - n * .06, q[0] - n * .06], "copper", F.n)
        h.f([q[0], q[3], q[3] - n * .06, q[0] - n * .06], "copper", F.u * s - UPZ)
    m.tube([F(0, z + hh + .1, .18), F(0, z + hh + .1, -dp - .2)], .05, "copper", 5)
    h.col.append([F(-w, z - .1, .1), F(w, z - .1, .1), F(0, z + hh + .1, .1), F(0, z + hh + .1, -dp - .2)])


def church_tower(h, cx, cy, sg):
    m, R = h.m, h.m.rnd
    H = 4.0
    fr = rect_frames((cx - H, cx + H, cy - H, cy + H))
    outer = "left" if sg > 0 else "right"
    inner = "right" if sg > 0 else "left"
    for sd, (F, L) in fr.items():
        z0 = -1 if sd in ("front", outer) else (9.0 if sd == "rear" else 21.0)
        if sd in ("front", outer):
            if sd == "front":
                o1 = Op(0, 1.15, 0.2, 2.9, 1.7)
                h.face(F, -L, L, -1, 10, [o1.grow(.45)], cu=2)
                g = o1.grow(.45)
                h.reveal(F, g, [(0, 0), (0, -.2), (-.15, -.28), (-.15, -.45), (-.3, -.52), (-.3, -.7), (-.45, -.8)], "trim")
                h.reveal(F, g, [(.3, -.01), (.3, .08), (.12, .11), (.05, -.01)], "trim", foot=False)
                h.face(F, -1.15, 1.15, 2.9, 4.8, [], n=-.8, mat="trim") if False else None
                h.f([F(*q, -.8) for q in o1.arc()], "trim", F.n, g=.3)
                h.waves(F, 0, 3.75, .8, "trim", -.8)
                door_leaf(h, F, 0, .2, 2.3, 2.7, -.8)
                wimperg(h, F, 0, 2.15, 4.1, 7.9, 0.0, .26)
                h.box(cx + H - .9, cx + H + .4, cy - 1.7, cy + 1.7, -.4, .2, "trim", "0- 2-")
            else:
                o1 = Op(0, 1.3, 3.0, 6.4, 1.7)
                h.face(F, -L, L, -1, 10, [o1], cu=2)
                h.gothic(F, o1, 2, lit=.5)
            h.mold(F, -L, L, [(-1, .16), (.7, .16), (1.0, 0)], "trim") if sd != "front" else [h.mold(F, a, b, [(-1, .16), (.7, .16), (1.0, 0)], "trim") for a, b in ((-L, -1.75), (1.75, L))]
            o2 = Op(0, 1.35, 11.6, 17.2, 1.8)
            h.face(F, -L, L, 10, 21.6, [o2], cu=2)
            h.gothic(F, o2, 4 if (sg > 0) == (sd == "front") else 2, lit=.4)
            h.mold(F, -L, L, [(9.8, 0), (9.92, .14), (10.1, .14), (10.3, 0)], "trim")
        elif sd == "rear":
            h.face(F, -L, L, -1, 21.6, [], cu=2.7)
            h.mold(F, -L, L, [(9.8, 0), (9.92, .14), (10.1, .14), (10.3, 0)], "trim")
        b = [Op(-1.35, .82, 24.4 + R(-.03, .03), 30.6, 1.8), Op(1.35, .82, 24.4, 30.6, 1.8)]
        zz = 21.6 if sd != inner else 20.5
        h.face(F, -L, L, zz, 34.7, b, cu=2)
        for o in b:                                     # 鐘楼の鎧窓
            h.reveal(F, o, [(.0, 0), (0, -.12), (-.12, -.2), (-.12, -.55)], "trim")
            h.reveal(F, o, [(.24, -.01), (.24, .06), (.1, .09), (.05, -.01)], "trim", foot=False)
            h.sill(F, o, -.55, "trim")
            h.f([F(*q, -.56) for q in o.grow(-.12).path()], "oak", F.n, k=.15, g=1)
            z, i = o.z0 + .5, 0
            while z < o.zs + .8:
                e = min(.68, .7 * math.sqrt(max(.02, 1 - ((z - o.zs) / 1.35) ** 2)) if z > o.zs else .68)
                if R() > .06:
                    h.bar(F(o.uc - e, z, -.3), F(o.uc + e, z + R(-.02, .02), -.3), .42, .035, "oak", up=F.n * .62 + UPZ * .78, a=R(.3, 1), g=.35)
                z += .44
    P = sq(cx, cy, H)
    h.band(P, [(0, 21.4), (.12, 21.52), (.28, 21.7), (.28, 21.9), (.0, 22.15)], "trim", cu=3)
    h.band(P, [(0, 34.3), (.12, 34.45), (.3, 34.8), (.42, 34.84), (.42, 35.0), (.3, 35.0), (.3, 35.55), (.36, 35.6), (.36, 35.74), (.02, 35.74), (.02, 35.0)], "trim", cu=2.7)
    h.f([(x, y, 35.0) for x, y in sq(cx, cy, H + .02)], "trim", UPZ, g=.4, b=.4)
    for sd, (F, L) in fr.items():
        for i in range(11):                             # 蛇腹の持ち送り
            u = -L + .3 + (2 * L - .6) * i / 10
            m.fbox(F, u - .1, u + .1, 34.45, 34.78, .05, .34, "trim", 1, "2- 1+", a=R(.4, 1), g=.4)
    for sx in (-1, 1):                                  # 隅の控え
        for sy in (-1, 1):
            x, y = cx + sx * (H - .45), cy + sy * (H - .45)
            low = -1 if (sx > 0 or sy == sg) and sy == sg or sx > 0 else 9
            low = -1 if sy == sg else low if not (sx < 0 and sy != sg) else 21
            h.band(sq(x, y, .85), [(.0, low), (0, 9.7), (-.08, 10.2), (-.08, 21.2), (-.2, 21.8), (-.2, 33.2), (-.42, 34.2)] if low < 9.7 else [(-.2, 21), (-.2, 33.2), (-.42, 34.2)], "ashlar", cu=9)
            h.pinnacle(cx + sx * (H - .12), cy + sy * (H - .12), 35.5, .78, 4.1 + R(-.15, .15))
            h.col.append([(cx + sx * (H - .12) + a, cy + sy * (H - .12) + b, z) for a in (-.4, .4) for b in (-.4, .4) for z in (35, 37)] + [(cx + sx * (H - .12), cy + sy * (H - .12), 39.4)])
    # 銅の八角尖塔。左右で高さと頂華を変える
    zt = 46.0 if sg > 0 else 44.9
    r = 3.25
    pl = ngon(cx, cy, r, 8, math.pi / 8)
    h.band(ngon(cx, cy, r + .12, 8, math.pi / 8), [(0, 35.0), (0, 35.9), (.08, 35.95), (.08, 36.1)], "trim")
    h.band(pl, [(.36, 36.05), (.34, 36.15), (-.1, 36.55), (-.62, 38.0), (-1.32, 40.6), (-2.12, 43.2), (-2.9, zt - .4)], "copper", cu=9, g=.12, b=.1)
    ap = math.cos(math.pi / 8)
    for i in range(8):
        a = math.pi / 8 + TAU * i / 8
        pr = [(r + o / ap, z) for o, z in ((.34, 36.15), (-.1, 36.55), (-.62, 38.0), (-1.32, 40.6), (-2.12, 43.2), (-2.9, zt - .4))]
        m.tube([(cx + q * math.cos(a), cy + q * math.sin(a), z) for q, z in pr], .06, "copper", 5, a=.8)
        if i % 2 == sg % 2 if sg > 0 else i % 2:
            b = a + math.pi / 8
            F = Fr((cx + (r * ap - .72) * math.cos(b), cy + (r * ap - .72) * math.sin(b)), (math.cos(b), math.sin(b)))
            for s in (-1, 1):                           # 尖塔の小窓
                h.f([F(s * .42, 38.0, .45), F(0, 39.0, .45), F(0, 39.35, -.38), F(s * .42, 38.0, -.1)], "copper", F.u * s + UPZ, a=.8)
            h.f([F(-.36, 38.02, .38), F(.36, 38.02, .38), F(0, 38.85, .38)], "oak", F.n, k=.2, g=1)
    if sg > 0:
        m.lathe((cx, cy, zt - .5), [(0, .34), (.12, .3), (.2, .12), (.5, .1), (.6, .24), (.8, .3), (1.0, .22), (1.12, .06), (2.1, .035), (2.2, 0)], "copper", 8)
    else:
        m.lathe((cx, cy, zt - .5), [(0, .34), (.15, .3), (.25, .1), (.9, .07), (1.7, .03), (1.75, 0)], "iron", 8)
        for a in (0.4, 0.4 + math.pi / 2):              # 曲がった風見の腕
            d = A3((math.cos(a), math.sin(a), .12))
            h.bar(A3((cx, cy, zt + .55)) - d * .6, A3((cx, cy, zt + .55)) + d * .6, .035, .035, "iron")
        # 修理中の足場板と、めくれた銅板
        b = -math.pi / 2
        F = Fr((cx, cy - (r * ap - .95)), (0, -1))
        for i in range(5):
            h.bar(F(-1.0, 38.7 + i * .32, .33 - i * .085), F(.75 + R(-.2, .2), 38.7 + i * .32, .33 - i * .085), .05, .16, "oak", up=UPZ, g=.4)
        h.bar(F(-1.5, 38.2, .85), F(1.5, 38.2, .85), .5, .05, "oak")
        for u in (-1.2, 1.2):
            h.bar(F(u, 38.15, -.2), F(u, 38.15, 1.15), .09, .09, "oak")
            h.bar(F(u, 37.2, .35), F(u, 38.12, 1.05), .07, .07, "oak")
        h.cb(cx - 1.5, cx + 1.5, *sorted((float(F(0, 0, .55)[1]), float(F(0, 0, 1.15)[1]))), 38.1, 38.22)
        h.perch.append(tuple(F(0, 38.25, .85)))
    h.cb(cx - H, cx + H, cy - H, cy + H, -1, 35.0)
    for sx in (-1, 1):
        for sy in (-1, 1):
            low = 21 if (sx < 0 and sy != sg) else -1
            h.cb(*sorted((cx + sx * (H - 1.3), cx + sx * (H + .38))), *sorted((cy + sy * (H - 1.3), cy + sy * (H + .38))), low, 33.4)
    for a, b, c, d in ((-4.3, 4.3, 3.98, 4.3), (-4.3, 4.3, -4.3, -3.98), (3.98, 4.3, -4.3, 4.3), (-4.3, -3.98, -4.3, 4.3)):
        h.cb(cx + a, cx + b, cy + c, cy + d, 34.8, 35.74)
    h.col.append([(x, y, 35.0) for x, y in ngon(cx, cy, r + .15, 8, math.pi / 8)] + [(x, y, 36.4) for x, y in ngon(cx, cy, r + .1, 8, math.pi / 8)])
    h.col.append([(x, y, 36.3) for x, y in ngon(cx, cy, r, 8, math.pi / 8)] + [(x, y, 38.0) for x, y in ngon(cx, cy, r - .67, 8, math.pi / 8)] + [(cx, cy, zt)])
    for sd, (F, L) in fr.items():
        h.hooks.append(tuple(F(0, 34.6, .3)))
        h.perch.append(tuple(F(0, 35.02, -.45)))
    loopledge(h, H + .3, H + .3, 35.74, cx, cy)
    loopledge(h, H + .28, H + .28, 21.9, cx, cy)


def door_leaf(h, F, u, z, w, hh, n, mat="oak"):
    """二枚扉: 板, 枠, 帯鉄, 引き輪"""
    m = h.m
    k = max(6, round(w / .2))
    for i in range(k):
        a, b = u - w / 2 + w * i / k, u - w / 2 + w * (i + 1) / k
        m.fbox(F, a + .004, b - .004, z + .01, z + hh, n - .01, n + .05 + m.rnd(-.008, .008), mat, 1, "2-", a=m.rnd(.3, 1), g=.3)
    m.fbox(F, u - w / 2 - .02, u + w / 2 + .02, z + hh, z + hh + .22, n - .01, n + .12, "trim", 0, "2-", g=.3)
    m.fbox(F, u - .035, u + .035, z + .02, z + hh, n + .04, n + .085, mat, 1, "2-", a=.4)
    for zz in (z + .4, z + hh * .52, z + hh - .35):
        for s in (-1, 1):
            m.fbox(F, *sorted((u + s * .1, u + s * (w / 2 - .02))), zz - .045, zz + .045, n + .05, n + .078, "iron" if h.has_iron else "oak", 0, a=.35, k=1.0 if h.has_iron else .15)
    for s in (-1, 1):
        c = (u + s * .24, z + hh * .42)
        m.tube([F(c[0] + .09 * math.cos(TAU * i / 8), c[1] + .09 * math.sin(TAU * i / 8), n + .1) for i in range(9)], .014, "iron" if h.has_iron else "oak", 4, a=.3, k=1.0 if h.has_iron else .15)


def wimperg(h, F, u, w, z0, z1, n, t):
    """扉口の上の飾り破風: 縁, 葉飾り, 中の三つ葉, 頂華"""
    m = h.m
    for s in (-1, 1):
        h.stroke(F, [(u + s * w, z0), (u, z1)], t, n - .02, n + .2 + .006 * s, "trim", top=.7)
        d = unit(A3((-s * w, z1 - z0)))
        for q in (.2, .36, .52, .68, .84):
            p = A3((u + s * w, z0)) + A3((-s * w, z1 - z0)) * q + A3((s * d[1], abs(d[0]))) * (t * .5 + .07)
            ax = F.u * d[0] + UPZ * d[1]
            m.obox(F(p[0], p[1], n + .1), (ax, np.cross(F.n, ax), F.n), (.13, .1, .09), "trim", 0, "", a=m.rnd(.4, 1), g=.25)
        c = F(u + s * w, z0 - .16, n + .08)
        m.obox(c, (F.u, UPZ, F.n), (t * .55, .2, .16), "trim", 0, "2-", g=.3)
    c, r = z0 + (z1 - z0) * .69, w * .15
    h.stroke(F, [(u + (r + r * .42 * math.cos(3 * a)) * math.sin(a), c + (r + r * .42 * math.cos(3 * a)) * math.cos(a)) for a in np.linspace(0, TAU, 19)[:-1]], .09, n - .01, n + .1, "trim", closed=True)
    m.lathe(F(u, z1 + .02, n + .1), [(-.1, .13), (.12, .1), (.2, .22), (.36, .26), (.5, .12), (.62, .1), (.72, .18), (.86, .14), (1.0, 0)], "trim", 7, g=.25)


def front(h):
    """正面中央: 重なる迫縁の扉口, 薔薇窓, 破風"""
    m, R = h.m, h.m.rnd
    F = Fr((25.0, 0), (1, 0))
    L = 3.62
    op = Op(0, 1.55, 0.36, 3.6, 1.75, 6)
    g = op.grow(1.15)
    h.face(F, -L, L, -1, 9.6, [g], n=.55, cu=2)
    prof = []
    for i in range(5):                                  # 5 重の迫縁
        o, n = -.23 * i, .55 - .32 * i
        prof += [(o, n), (o, n - .2), (o - .09, n - .26), (o - .09, n - .32)]
    prof += [(-1.15, -1.1)]
    h.reveal(F, g, prof, "trim", g=.2)
    h.reveal(F, g, [(.36, .54), (.36, .66), (.16, .7), (.06, .54)], "trim", foot=False)
    Fz = -1.1
    h.f([F(*q, Fz) for q in op.arc()], "trim", F.n, g=.25)
    h.waves(F, 0, 5.05, 1.5, "trim", Fz)
    h.disc(F, 0, 5.75, [(.34, Fz), (.34, Fz + .09), (.24, Fz + .12), (.2, Fz + .05), (0, Fz + .05)], "trim", 16)
    door_leaf(h, F, 0, .36, 3.06, 3.05, Fz)
    wimperg(h, F, 0, 3.25, 5.0, 9.95, .55, .34)
    for i in range(3):
        h.box(23.8, 26.55 - i * .32, -2.74, 2.74, -.6 if i == 0 else i * .12, (i + 1) * .12, "trim", "0- 2-", g=.35)
    h.mold(F, -L, L, [(9.45, .55), (9.6, .66), (9.85, .66), (10.15, .0)], "trim", caps=False)
    # 盲アーケード
    n = 6
    ops = [Op(-L + 2 * L * (i + .5) / n, .43, 10.5, 11.7, 1.7, 3) for i in range(n)]
    h.face(F, -L, L, 10.1, 13.2, ops, n=0, cu=9)
    for o in ops:
        h.reveal(F, o, [(0, 0), (0, -.1), (-.08, -.16), (-.08, -.3)], "trim")
        h.f([F(*q, -.3) for q in o.grow(-.08).path()], "ashlar", F.n, g=.4)
    h.mold(F, -L, L, [(13.0, 0), (13.1, .12), (13.3, .12), (13.45, 0)], "trim", caps=False)
    # 薔薇窓
    zc, r = 17.0, 2.55
    seg = 32
    pts = [(r * math.cos(TAU * i / seg), zc + r * math.sin(TAU * i / seg)) for i in range(seg + 1)]
    t = SLOT["ashlar"][2]
    for i in range(seg):
        (u0, y0), (u1, y1) = pts[i], pts[i + 1]
        up = (y0 + y1) / 2 > zc
        zb = 21.6 if up else 13.2
        P = [(u0, y0), (u1, y1), (u1, zb), (u0, zb)]
        h.f([F(u, z, 0) for u, z in P], "ashlar", F.n, uv=[(u / t, z / t) for u, z in P], g=.15)
    h.face(F, -L, -r, 13.2, 21.6, cu=9)
    h.face(F, r, L, 13.2, 21.6, cu=9)
    h.disc(F, 0, zc, [(r + .34, -.01), (r + .34, .09), (r + .14, .13), (r, .02), (r - .02, -.14), (r - .14, -.2), (r - .14, -.36), (r - .24, -.48)], "trim", 40)
    ri = r - .22
    h.disc(F, 0, zc, [(ri, -.5), (0, -.5)], "lit", 24) if False else None
    for i in range(12):
        a0, a1 = TAU * i / 12, TAU * (i + 1) / 12
        am = (a0 + a1) / 2
        q = lambda rr, a: (rr * math.cos(a), zc + rr * math.sin(a))
        e = [q(ri, a0), q(ri, am), q(ri, a1), q(.55, a1), q(.55, a0)]
        h.f([F(*p, -.5) for p in e], "lit", F.n, uv=[(.34, .95), (.5, .98), (.66, .95), (.54, .5), (.46, .5)], a=.6)
        h.stroke(F, [q(.55, a0), q(1.62, a0)], .11, -.5, -.32, "trim")
        b = [q(1.62, a0), q(1.86, a0 + .07), q(2.0, am), q(1.86, a1 - .07), q(1.62, a1)]
        h.stroke(F, b, .1, -.5, -.33, "trim")
        c = q(2.12, a0)
        h.stroke(F, [(c[0] + .2 * math.cos(TAU * k / 8), c[1] + .2 * math.sin(TAU * k / 8)) for k in range(8)], .07, -.5, -.35, "trim", closed=True)
    h.disc(F, 0, zc, [(.66, -.5), (.64, -.34), (.56, -.29), (.48, -.34), (.46, -.5)], "trim", 20)
    h.f([F(.5 * math.cos(TAU * k / 12), zc + .5 * math.sin(TAU * k / 12), -.49) for k in range(12)], "lit", F.n,
        uv=[(.5 + .12 * math.cos(TAU * k / 12), .72 + .12 * math.sin(TAU * k / 12)) for k in range(12)])
    for k in range(6):
        a = TAU * k / 6 + .3
        h.stroke(F, [(.12 * math.cos(a), zc + .12 * math.sin(a)), (.5 * math.cos(a), zc + .5 * math.sin(a))], .06, -.49, -.38, "trim")
    h.mold(F, -L, L, [(21.4, 0), (21.55, .12), (21.75, .3), (21.95, .3), (22.1, .1)], "trim", caps=False)
    # 破風
    zg = 30.6
    P = [(-L, 22.0), (L, 22.0), (L, 25.4), (0, zg), (-L, 25.4)]
    o = Op(0, .8, 24.0, 26.0, 1.7)
    # 破風の壁: 開口の左右を台形で張る
    zl = lambda u: zg - abs(u) * (zg - 25.4) / L
    for s in (-1, 1):
        for a, b in ((.8, 2.2), (2.2, L)):
            Q = [(s * a, 22.0), (s * b, 22.0), (s * b, zl(b)), (s * a, zl(a))]
            h.f([F(*q, 0) for q in Q], "ashlar", F.n, uv=[(q[0] / t, q[1] / t) for q in Q])
    h.rect(F, -.8, .8, 22.0, 24.0, 0, "ashlar")
    ar = o.arc()
    for (u0, y0), (u1, y1) in zip(ar[:-1], ar[1:]):
        Q = [(u0, y0), (u1, y1), (u1, zl(u1)), (u0, zl(u0))]
        h.f([F(*q, 0) for q in Q], "ashlar", F.n, uv=[(q[0] / t, q[1] / t) for q in Q])
    h.gothic(F, o, 2, lit=1)
    Fr2 = Fr((24.45, 0), (-1, 0))
    h.f([Fr2(-L, 21.9), Fr2(L, 21.9), Fr2(L, 25.4), Fr2(0, zg), Fr2(-L, 25.4)], "ashlar", Fr2.n)
    for s in (-1, 1):
        k = 7
        for i in range(k):
            A, B = (24.73, s * L * (1 - i / k), zl(L * (1 - i / k)) + .06), (24.73, s * L * (1 - (i + .985) / k), zl(L * (1 - (i + .985) / k)) + .06)
            h.bar(A, B, .78, .2, "trim", g=.25, b=.3, a=R(.35, 1))
            c = (A3(A) + A3(B)) / 2 + UPZ * .18
            m.obox(c + X * .2, (X, unit(A3(B) - A3(A)), np.cross(X, unit(A3(B) - A3(A)))), (.09, .14, .12), "trim", 0, "2-" if s > 0 else "2+", a=R(.4, 1), g=.3)
    h.pinnacle(24.73, 0, zg + .02, .5, 2.4)
    h.hooks += [(25.1, 0, zg + 1.0), (25.3, 0, 21.8)]
    h.cb(17.6, 25.0, -3.7, 3.7, -1, 22.0)
    h.cb(24.9, 25.55, -3.7, 3.7, 5.9, 10.05)
    for s in (-1, 1):
        h.cb(24.0, 25.55, *sorted((s * 2.7, s * 3.7)), -1, 6)
        h.cb(23.9, 24.6, *sorted((s * 1.6, s * 2.8)), -1, 6)
    h.col[-6] = box_pts((17.6, 23.95, -3.7, 3.7), -1, 9.8)
    h.cb(17.6, 25.0, -3.7, 3.7, 9.7, 22.0)
    h.col.append([(x, y, z) for x in (24.35, 25.1) for y, z in ((-3.62, 21.9), (3.62, 21.9), (3.62, 25.5), (-3.62, 25.5), (0, zg + .15))])
    h.cb(23.8, 26.5, -2.65, 2.65, -1, .3)
    h.perch.append((25.2, 0, 10.2))


# ================================================================ 組合会館 (屋上 = 武器庫と訓練場)
class Skirt:
    """腰折れ屋根の 1 面を gh.dormer へ渡すための代役 (F = 壁の座標系, c = 壁から測って内側が 0)"""

    def __init__(s, F, H, ze, tp, th, mat):
        s.F, s.H, s.ze, s.tp, s.th, s.mat = F, H, ze, tp, th, mat

    def z(s, r, c):
        return s.ze + (s.H - abs(c)) * s.tp

    def w(s, r, c, z):
        return s.F(r, z, c - s.H)

    def dirv(s, r, c, z=0.0):
        return s.F.u * r + s.F.n * c + UPZ * z


def stonewin(h, F, u, z, w, hh, top="flat", rows=4, state=None):
    """石枠の十字窓。壁から 0.16 奥まる"""
    m = h.m
    d = .16
    G = h.flat = Fr(F(0, 0, -d), F.n)
    op = Op(u, w / 2 + .07, z - .06, z + hh + .06, 0)
    h.reveal(F, op, [(.17, -.01), (.17, .055), (0, .055), (0, -d - .02)], "trim", g=.2, a=m.rnd(.4, .8))
    h.sill(F, op, -d, "trim", o=.24, th=.18, out=.1)
    h.window(G, u, z, w, hh, .0, 0.0, sash=2, cols=2, rows=rows, state="none", sill=False)
    zt = op.zs + .17
    if top == "tri":
        W = w / 2 + .36
        h.mold(F, u - W, u + W, [(zt, 0), (zt + .04, .09), (zt + .1, .09), (zt + .14, .02)], "trim")
        for s in (-1, 1):
            h.stroke(F, [(u + s * W, zt + .17), (u, zt + .52)], .13, -.01, .09 + .004 * s, "trim", top=.7)
        h.f([F(u - W, zt + .12, .03), F(u + W, zt + .12, .03), F(u, zt + .5, .03)], "trim", F.n, g=.3)
    elif top == "arc":
        W = w / 2 + .32
        pts = [(u + W * math.sin(a) / math.sin(.8), zt + .12 + .42 * (math.cos(a) - math.cos(.8)) / (1 - math.cos(.8))) for a in np.linspace(-.8, .8, 7)]
        h.mold(F, u - W, u + W, [(zt, 0), (zt + .04, .08), (zt + .1, .08), (zt + .13, .02)], "trim")
        h.stroke(F, pts, .12, -.01, .085, "trim", top=.7)
        h.f([F(p, q, .025) for p, q in pts], "trim", F.n, g=.3)
    else:
        h.mold(F, u - w / 2 - .3, u + w / 2 + .3, [(zt, 0), (zt + .05, .1), (zt + .11, .1), (zt + .16, 0)], "trim")


def guild_hall():
    lv = [4.0, 7.5, 10.75]
    h = LM("SM_GuildHall", 431, "rose", lv, stone="ashlar", roof="slate", lit=.3)
    h.has_iron = False
    m, R = h.m, h.m.rnd
    D, W, Z1, Z2, Z3 = 9.0, 11.0, 4.0, 7.5, 11.0
    fr = rect_frames((-D, D, -W, W))
    # 1 階: 歩廊と切石積み
    gh.arcade(h, 2 * W, D, 2.6, Z1, 5, 1.55, 1.95, "ashlar")
    g = Fr((D - 2.6, 0), (1, 0))
    ops = [Op(u, .75, 1.0, 2.35, 1.0, 5) for u in (-8.6, -4.3, 4.3, 8.6)]
    dop = Op(0, 1.3, .06, 2.1, 1.0, 6)
    h.face(g, -W, W, -.1, Z1, ops + [dop], cu=2.4)
    for o in ops:
        grille(h, g, o)
    h.reveal(g, dop, [(.3, -.01), (.3, .07), (.1, .1), (0, .02), (0, -.25)], "trim")
    h.f([g(*q, -.3) for q in dop.path()], "oak", g.n, k=.3)
    door_leaf(h, g, 0, .06, 2.5, 2.05, -.25)
    n = 9
    for i in range(1, n):                               # 欄間の放射桟
        a = math.pi * i / n
        h.bar(g(.25 * math.cos(a), 2.36 + .25 * math.sin(a), -.2), g(1.22 * math.cos(a), 2.36 + .95 * math.sin(a), -.2), .05, .06, "oak", up=g.n)
    for s in (-1, 1):
        h.lamp(g, s * 1.95, 2.7)
    for sd, us in (("left", (-6.2, -3.1, 0, 3.1, 5.6)), ("right", (-6.4, -3.3, .1, 3.2, 5.9)), ("rear", (-8.8, -5.6, 1.2, 4.2, 8.4))):
        F, L = fr[sd]
        o = [Op(u + R(-.05, .05), .72, 1.15, 2.45, 1.0, 5) for u in us]
        # 歩廊の脇は arcade が張るので前端 2.6 m を空ける
        a, b = (-L + 2.6 if sd == "left" else -L), (L - 2.6 if sd == "right" else L)
        o = [q for q in o if a + .9 < q.uc < b - .9 and not (sd == "rear" and -6.2 < q.uc < -1.8)]
        h.face(F, a, b, -1, Z1, o, cu=2.4)
        for q in o:
            grille(h, F, q)
        h.mold(F, a, b, [(-1, .12), (.5, .12), (.66, 0)], "trim")
    # 上階
    ax = {"front": (-9.3, -6.2, -3.1, 0, 3.1, 6.2, 9.3), "left": (-6.9, -3.4, 0, 3.4, 6.9), "right": (-6.9, -3.4, 0, 3.4, 6.9), "rear": (-9.0, -7.0, .6, 3.6, 6.4, 9.0)}
    for sd, (F, L) in fr.items():
        for k, (z0, z1) in enumerate(((Z1, Z2), (Z2, Z3))):
            wins = []
            for i, u in enumerate(ax[sd]):
                w, hh = (1.35, 2.0) if sd == "front" else (1.15, 1.75)
                if sd in ("left", "right") and (i + k) % 4 == 2:
                    continue
                wins.append((u + R(-.04, .04), z0 + (.95 if k == 0 else .8) + (0 if sd == "front" else .1), w, hh if k == 0 else hh - .15, i))
            h.face(F, -L, L, z0, z1 - (.3 if k else 0), [Op(u, w / 2 + .07, z - .06, z + hh + .06, 0) for u, z, w, hh, _ in wins], mat="rose", cu=2.6)
            for u, z, w, hh, i in wins:
                stonewin(h, F, u, z, w, hh, ("tri", "arc")[i % 2] if sd == "front" and k == 0 else "flat", rows=4 if hh > 1.8 else 3)
        if sd == "front":                               # 付け柱
            for u in (-7.75, -4.65, -1.55, 1.55, 4.65, 7.75):
                for z0, z1 in ((Z1 + .2, Z2 - .12), (Z2 + .2, Z3 - .3)):
                    m.fbox(F, u - .2, u + .2, z0, z1, -.01, .075, "trim", 1, "2- 1- 1+", a=R(.4, .8), g=.15)
                    for a, b, o in ((z0, z0 + .22, .11), (z1 - .3, z1 - .18, .1), (z1 - .12, z1, .13)):
                        m.fbox(F, u - .2 - o * .4, u + .2 + o * .4, a, b, -.01, o, "trim", 0, "2-", a=R(.4, .9), g=.25)
    P = sq(0, 0, D, W)
    h.band(P, [(0, Z1 - .22), (.08, Z1 - .12), (.08, Z1 + .02), (.03, Z1 + .16), (0, Z1 + .18)], "trim")
    h.band(P, [(0, Z2 - .16), (.09, Z2 - .06), (.09, Z2 + .06), (.0, Z2 + .16)], "trim")
    h.band(P, [(0, 10.62), (.08, 10.7), (.08, 10.82), (.3, 11.0), (.42, 11.02), (.42, 11.2), (.34, 11.26)], "trim")
    for sx in (-1, 1):
        for sy in (-1, 1):
            h.quoins(sx * D, sy * W, sx, sy, .7 if sx < 0 else 4.2, 10.5, step=.44, out=.045)
    for sd, (F, L) in fr.items():                       # 軒下の持ち送り
        k = round(2 * L / .78)
        for i in range(k + 1):
            u = -L + .12 + (2 * L - .24) * i / k
            m.fbox(F, u - .07, u + .07, 10.76, 10.99, .05, .3, "trim", 1, "2- 1+", a=R(.4, 1), g=.35)
    # 腰折れ屋根: 11.2 → 14.0
    zo, zi, oo, oi = 11.2, 14.0, .5, -2.72
    tp = (zi - zo) / (oo - oi)
    pr = [(oo + (oi - oo) * t, zo + (zi - zo) * t - .05 * math.sin(math.pi * t)) for t in np.linspace(0, 1, 5)]
    # スレートは段ごとに色を変えて積む
    for a, b in zip(pr[:-1], pr[1:]):
        h.band(P, [a, b], "slate", cu=1.6, a=R(.5, .75), b=.2, smooth=True)
    h.band(P, [(.3, 11.12), (.5, 11.12), (.5, 11.2)], "oak")
    for sx in (-1, 1):
        for sy in (-1, 1):
            gh.ridge_caps(m, (sx * (D + oo), sy * (W + oo), zo + .02), (sx * (D + oi), sy * (W + oi), zi + .02), "slate", .13)
    # 屋上: 16 x 12 m の空き
    tx, ty = 6.0, 8.0
    for i in range(6):
        for j in range(8):
            q = [(-tx + 2 * tx * (i + a) / 6, -ty + 2 * ty * (j + b) / 8, 14.0 + (0 if (i + a) % 6 == 0 or (j + b) % 8 == 0 else .0)) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))]
            h.f(q, "flag", UPZ, g=R(.05, .3), a=.62 + R(-.05, .05))
    gaps = {"front": [(-5.3, -2.7)], "left": [(-1.2, 1.2)], "right": [], "rear": [(2.5, 5.5)]}
    fi = rect_frames((-tx - .28, tx + .28, -ty - .28, ty + .28))
    for sd, (F, L) in fi.items():
        cur, runs = -L, []
        gp = gaps[sd] if sd != "rear" else [(-5.7, -2.3)]
        for a, b in gp:
            runs.append((cur, a))
            cur = b
        runs.append((cur, L))
        for a, b in runs:
            if b - a < .3:
                continue
            e0, e1 = 0 if a > -L else .28, 0 if b < L else .28
            if sd in ("left", "right"):
                pass
            h.mold(F, a, b, [(13.75, .0), (14.12, .0), (14.12, -.27)], "trim", b=.2)
            Fi = Fr(F(0, 0, -.28), -F.n)
            h.mold(Fi, -b + e1, -a - e0, [(14.0, 0), (14.119, 0), (14.119, -.02)], "trim")
            h.bar(F(a - (.05 if a == -L else 0), 14.95, -.14), F(b + (.05 if b == L else 0), 14.95, -.14) + UPZ * (.003 if sd in ("front", "rear") else 0), .4, .14, "trim", g=.2, b=.3)
            nn = max(1, round((b - a) / 2.6))
            for i in range(nn + 1):                     # 親柱
                u = a + .16 + (b - a - .32) * i / nn
                if (i == 0 and a == -L or i == nn and b == L) and sd in ("left", "right"):
                    continue
                m.fbox(F, u - .16, u + .16, 14.12, 14.88, -.27, -.01, "trim", 1, "1+ 1-", a=R(.4, .9), g=.2)
                if i in (0, nn):
                    m.fbox(F, u - .2, u + .2, 15.02, 15.14, -.32, .04, "trim", 0, "1-", g=.2, b=.3)
                    m.lathe(F(u, 15.12, -.14), [(0, .07), (.05, .06), (.12, .15), (.24, .18), (.36, .13), (.42, .0)], "trim", 8, g=.2, b=.3)
                if i < nn:
                    d = (b - a - .32) / nn
                    kk = max(2, round((d - .32) / .27))
                    for j in range(kk):
                        v = u + .16 + (d - .32) * (j + .5) / kk
                        c = F(v, 0, -.14)
                        m.lathe((c[0], c[1], 14.1), [(0, .075), (.1, .075), (.14, .05), (.32, .095), (.62, .045), (.66, .075), (.78, .075)], "trim", 5, g=.25, cap=False, a=R(.4, .9))
    h.band(sq(0, 0, tx + .28, ty + .28), [(.02, 13.9), (.02, 14.02), (-.3, 14.02)], "trim", b=.3)
    # 発進台: 屋上から屋根の外へ張り出す板
    y0, y1 = -5.2, -2.8
    planks(h, 5.7, 10.35, y0, y1, 13.94, 14.02, "oak", "X", under=True, w=.3, over=.05)
    for y in (y0 + .25, -4.0, y1 - .25):
        h.bar((5.9, y, 13.82), (10.15, y, 13.82), .16, .22, "oak", a=R(.4, .9))
        h.bar((8.95, y, 11.6), (9.85, y, 13.72), .13, .15, "oak")
    h.box(9.9, 10.08, y0 - .05, y1 + .05, 13.62, 13.78, "oak", grain=1)
    for y in (y0, y1):
        h.bar((6.2, y, 14.07), (10.2, y, 14.07), .1, .12, "oak")
    h.ring((10.0, -4.0, 13.62), -UPZ, .14)
    planks(h, -1.1, 1.1, 7.8, 10.2, 13.94, 14.02, "oak", "Y", under=True, w=.3, over=.05)
    for x in (-.85, .85):
        h.bar((x, 8.0, 13.82), (x, 10.05, 13.82), .16, .22, "oak")
        h.bar((x, 10.6 - .2, 11.75), (x, 9.7, 13.72), .13, .15, "oak") if False else h.bar((x, 9.0, 13.0), (x, 9.9, 13.72), .13, .15, "oak")
    h.ring((0, 9.95, 13.93), -UPZ, .14)
    # 屋根窓・煙突
    for sd, us in (("front", (1.2, 5.6)), ("left", (-4.6, 4.4)), ("right", (-5.2, -.6, 4.6)), ("rear", (6.0, 1.4))):
        F, L = fr[sd]
        G = Fr(F(0, 0, oo), F.n)
        for u in us:
            sk = Skirt(G, 3.2, zo - .1, tp, .1, "slate")
            gh.dormer(h, sk, u, 1, 1.05 + R(-.05, .08), "gable", back=.75 + R(-.05, .1), fh=1.22)
    gh.chimney(h, -2.6, 9.55, 1.3, .7, 11.6, 16.6, "ashlar", pots=3)
    gh.chimney(h, 2.2, -9.6, .8, .7, 11.6, 16.2, "ashlar", pots=2)
    # 階段塔 (背面から張り出し、屋上へ出る扉)
    cx, cy, hx, hy = -7.9, 4.0, 1.85, 1.75
    tf = rect_frames((cx - hx, cx + hx, cy - hy, cy + hy))
    T = sq(cx, cy, hx, hy)
    F, L = tf["rear"]
    ow = [Op(0, .5, z, z + 1.1, 1.0, 4) for z in (3.4, 6.6, 9.8, 13.4)]
    cur = -1
    for q in ow:
        h.face(F, -L, L, cur, q.top + .4, [q], mat="ashlar")
        grille(h, F, q, bars=False)
        cur = q.top + .4
    h.face(F, -L, L, cur, 16.6, mat="ashlar")
    for sd in ("left", "right"):
        G, L2 = tf[sd]
        s = 1 if sd == "right" else -1                  # 本体から出た部分だけ下まで
        a, b = (-L2, -L2 + .75) if sd == "right" else (L2 - .75, L2)
        h.face(G, a, b, -1, 11.0, mat="ashlar")
        o = Op(0, .42, 14.6, 15.5, 1.0, 4)
        h.face(G, -L2, L2, 11.0, 16.6, [o], mat="ashlar", cu=2)
        grille(h, G, o, bars=False)
    G, L2 = tf["front"]
    o = Op(0, .62, 14.0, 15.75, 1.0, 5)
    h.face(G, -L2, L2, 13.8, 16.6, [o], mat="ashlar")
    h.reveal(G, o, [(.24, -.01), (.24, .06), (0, .06), (0, -.22)], "trim")
    h.f([G(*q, -.26) for q in o.path()], "oak", G.n, k=.4)
    for i in range(6):
        a = -.62 + 1.24 * i / 6
        m.fbox(G, a + .004, a + 1.24 / 6 - .004, 14.02, 15.72 + .5 * math.cos((i - 2.5) * .5), -.27, -.2 + R(-.006, .006), "oak", 1, "2-", a=R(.3, 1), g=.3)
    for z in (14.45, 15.45):
        m.fbox(G, -.55, .5, z - .04, z + .04, -.21, -.175, "oak", 0, a=.3, k=.12, g=1)
    h.lamp(G, 1.15, 15.6)
    h.band(T, [(0, 16.3), (.1, 16.42), (.34, 16.62), (.34, 16.8), (.26, 16.86)], "trim")
    rp = [(.5, 16.74), (.44, 16.82), (-.1, 17.12), (-1.2, 17.95), (-1.74, 18.45)]
    h.band(T, rp, "slate", b=.2)
    h.band(T, [(.26, 16.72), (.5, 16.74)], "oak")
    for sx in (-1, 1):
        for sy in (-1, 1):
            h.quoins(cx + sx * hx, cy + sy * hy, sx, sy, -.8 if sx < 0 else 14.1, 16.2, l=(.6, .38), step=.44) if sx < 0 else None
            for (o0, z0), (o1, z1) in zip(rp[1:-1], rp[2:]):
                gh.ridge_caps(m, (cx + sx * (hx + o0), cy + sy * (hy + o0), z0), (cx + sx * (hx + o1), cy + sy * (hy + o1), z1), "slate", .1)
    m.lathe((cx, cy, 18.4), [(0, .16), (.1, .14), (.16, .05), (.4, .04), (.46, .12), (.56, .15), (.66, .1), (.72, .02), (1.3, .01), (1.32, 0)], "trim", 8)
    h.waves(fr["front"][0], 0, 10.35, 1.0, "trim") if False else None
    # 2 階の露台
    F = fr["front"][0]
    h.mold(F, -2.0, 2.0, [(4.02, .0), (4.08, .7), (4.14, .82), (4.3, .86), (4.34, .8), (4.34, .0)], "trim", b=.3)
    for u in (-1.6, 0, 1.6):
        h.mold(F, u - .14, u + .14, [(3.3, 0), (3.42, .16), (3.7, .24), (3.86, .5), (4.03, .72)], "trim")
    B0 = Fr(F(0, 0, .72), F.n)
    for G, l0 in ((B0, 1.92), (Fr(F(1.86, 0, .36), F.u), .42), (Fr(F(-1.86, 0, .36), -F.u), .42)):
        e = 0 if l0 > 1 else .06
        h.bar(G(-l0 + e, 5.2 - e * .1, 0), G(l0 - e, 5.2 - e * .1, 0), .24, .12, "trim", g=.2, b=.3)
        for i in range(round(l0 * 2 / .29)):
            v = -l0 + .2 + (2 * l0 - .4) * i / max(1, round(l0 * 2 / .29) - 1)
            c = G(v, 0, 0)
            m.lathe((c[0], c[1], 4.34), [(0, .07), (.08, .07), (.12, .045), (.28, .085), (.56, .04), (.6, .07), (.8, .07)], "trim", 5, g=.25, cap=False, a=R(.4, .9))
    for s in (-1, 1):
        h.box(9.62, 9.86, s * 1.9 - .12, s * 1.9 + .12, 4.34, 5.32, "trim")
    h.cb(9.0, 9.84, -2.0, 2.0, 4.04, 4.34)
    h.cb(9.62, 9.84, -2.0, 2.0, 4.34, 5.26)
    h.ring(F(0, 3.98, .5), -UPZ, .13)
    h.perch.append((9.35, 0, 4.4))
    # 正面の銘板
    F = fr["front"][0]
    h.disc(F, 0, 3.62 + 3.68, [(.0, 0), (0, 0)], "trim", 3) if False else None
    m.fbox(F, -.95, .95, 9.98 + .06, 10.58, -.01, .05, "trim", 0, a=.7)
    h.waves(F, 0, 10.44, .85, "trim", .05)
    # 衝突 (arcade の分は登録済み)
    h.cb(-D, D - 2.6, -W, W, -1, Z1)
    h.cb(-D, D, -W, W, Z1 - .05, 11.0)
    h.col.append([(x, y, z) for x, y in sq(0, 0, D + oo, W + oo) for z in (11.0, 11.2)] + [(x, y, 14.0) for x, y in sq(0, 0, 6.28, 8.28)])
    H1 = 15.03
    for a in ((6.0, 6.3, -8.3, -5.3), (6.0, 6.3, -2.7, 8.3), (-6.3, 6.3, -8.3, -8.0), (-6.3, -1.2, 8.0, 8.3), (1.2, 6.3, 8.0, 8.3), (-6.3, -6.0, -8.3, 2.25), (-6.3, -6.0, 5.75, 8.3)):
        h.cb(*a, 14.0, H1)
    h.cb(5.7, 10.35, y0, y1, 13.72, 14.02)
    h.cb(-1.1, 1.1, 7.8, 10.2, 13.72, 14.02)
    h.cb(cx - hx, cx + hx, cy - hy, cy + hy, -1, 16.7)
    h.col.append([(x, y, 16.75) for x, y in sq(cx, cy, hx + .5, hy + .5)] + [(x, y, 18.4) for x, y in sq(cx, cy, .15, .06)])
    h.perch += [(0, 0, 14.05), (4, 5, 14.05), (4, -6, 14.05), (10, -4, 14.07)]
    loopledge(h, D + .45, W + .45, 11.25)
    loopledge(h, 6.28, 8.28, 15.03)
    h.pts = {"player_start": [(-3.5, 0, 14.0)], "armoury": [(0, 7.2, 14.0)], "rack": [(-3.0, 7.4, 14.0), (3.0, 7.4, 14.0)], "targets": [(5.0, -7.2, 14.0), (2.0, -7.2, 14.0), (-1.0, -7.2, 14.0)],
             "launch": [(10.2, -4.0, 14.02), (0, 10.1, 14.02)], "terrace_min": [(-6, -8, 14.0)], "terrace_max": [(6, 8, 14.0)]}
    return h, dict(wall="Plaster", floor="Stone")


def grille(h, F, op, bars=True):
    """石造の小窓: 抱き・ガラス・鉄格子"""
    m = h.m
    h.reveal(F, op, [(0, 0), (0, -.1), (-.05, -.28)], "trim")
    h.voussoirs(F, op, .24, -.02, .035) if op.p else None
    h.sill(F, op, -.28, "trim")
    i = op.grow(-.05)
    h.glazing(F, i, -.27, 1 if op.r < .6 else 2, lit=.4)
    k = "iron" if h.has_iron else h.tb
    kw = dict(k=1.0 if h.has_iron else .15, g=0 if h.has_iron else 1.0, a=.35)
    m.fbox(F, op.uc - .03, op.uc + .03, op.z0, op.top - .04, -.27, -.21, h.tb, 1, "2- 1- 1+")
    m.fbox(F, op.uc - op.r, op.uc + op.r, op.zs - .03, op.zs + .03, -.27, -.205, h.tb, 0, "2- 0- 0+")
    if bars:
        for u in np.linspace(-op.r, op.r, 6)[1:-1]:
            m.fbox(F, op.uc + u - .011, op.uc + u + .011, op.z0 + .02, op.zs + math.sqrt(max(.01, op.r ** 2 - u * u)), -.1, -.078, k, 1, "1- 1+", **kw)
        for t in (.3, .75):
            z = op.z0 + (op.zs - op.z0) * t
            m.fbox(F, op.uc - op.r, op.uc + op.r, z - .014, z + .014, -.112, -.066, k, 0, "0- 0+", **kw)


# ================================================================ 市場の大屋根
def market_hall():
    h = LM("SM_MarketHall", 541, "plank", [], stone="trim", roof="clay")
    m, R = h.m, h.m.rnd
    xs = [-12 + 4 * i for i in range(7)]
    yp, ze = 6.35, 5.2
    # 石の床と段
    h.band(sq(0, 0, 12.7, 7.1), [(.36, -1), (.36, .13), (.33, .15), (0, .15), (0, .28), (-.03, .3), (-.5, .3)], "trim", cu=2.2, b=.2)
    for i in range(9):
        for j in range(5):
            q = [(-12.25 + 24.5 * (i + a) / 9, -6.65 + 13.3 * (j + b) / 5, .302) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))]
            h.f(q, "flag", UPZ, g=R(.05, .4), b=R(0, .2), a=.62)
    rf = gh.Roof(h, (-12.2, 12.2, -6.75, 6.75), "X", ze + .14, 50, ("half", "half"), eo=1.0, vo=(.7, .7), flare=.72, sag=.13, hh=3.4, hp=60, th=.2)
    # 嵐で瓦が落ちた穴 (垂木だけ残る)。小屋裏に光が入り、鉤で飛び込める
    st = 24.4 / 18
    holes = {1: (-12.2 + 6 * st, -12.2 + 8 * st), -1: (-12.2 + 12 * st, -12.2 + 14 * st)}
    c1, c2 = 6.75 / 2, 6.75 * .75
    rf.build(inner=True, hole=lambda q, c: c1 < abs(c) < c2 and holes[1 if c > 0 else -1][0] < q < holes[1 if c > 0 else -1][1])
    tp = rf.tp
    zr = lambda y: rf.zside(y)
    # 柱 14 本 (太さと傾きを少しずつ変える)
    for i, x in enumerate(xs):
        for s in (-1, 1):
            y = s * yp
            dx, dy, w = R(-.03, .03), R(-.02, .02), R(.30, .34)
            h.band(sq(x, y, .3), [(.05, .28), (.05, .5), (0, .56), (-.03, .92), (-.11, 1.0), (-.2, 1.0)], "trim", g=.35, b=.3)
            pts = []
            for z, k in ((1.0, 1.0), (4.0, .98), (ze - .2, .98)):
                f = (z - 1) / 4
                pts.append([(x + dx * f + a * w / 2 * k, y + dy * f + b * w / 2 * k, z) for a, b in ((-1, -1), (-.72, -1), (.72, -1), (1, -1), (1, .72), (1, 1), (-1, 1), (-1, -1))])
            corner = [(-1, -.8), (-.8, -1), (.8, -1), (1, -.8), (1, .8), (.8, 1), (-.8, 1), (-1, .8), (-1, -.8)]
            va, off, t = R(.3, .95), (R(), R()), 2.0
            rows, uv = [], []
            for z in (1.0, 2.4, 3.9, ze - .18):
                f = (z - 1) / 4
                rows.append([(x + dx * f + a * w / 2, y + dy * f + b * w / 2, z) for a, b in corner])
                uv.append([(off[0] + z / t, off[1] + .16 * q / t) for q in range(9)])
            h.lattice(rows, uv, "oak", a=va, g=.15)
            # 方杖: 梁方向と桁方向
            h.bar((x, s * (yp - .12), 3.55), (x, s * (yp - 1.55), ze - .12), .17, .2, "oak")
            for q in (-1, 1):
                if -12 < x + q * 1 < 12:
                    curved(h, (x + q * .12, y, 3.5), (x + q * 1.5, y, ze - .2), .16, .2)
            for q in (0, 1):
                h.m.tube([(x + .175 * math.cos(a), y + .175 * math.sin(a), 2.1 + .02 * q) for a in np.linspace(0, TAU, 7)], .012, "iron", 4) if False else None
            h.cb(x - .3, x + .3, y - .3, y + .3, .3, 1.0)
            h.cb(x - .17, x + .17, y - .17, y + .17, 1.0, ze)
    for s in (-1, 1):                                    # 軒桁 (継手で 3 本に分ける)
        for a, b in ((-12.75, -4.4), (-4.4, 3.7), (3.7, 12.75)):
            h.bar((a, s * yp, ze - .04 + R(-.01, .01)), (b, s * yp, ze - .04 + R(-.01, .01)), .28, .3, "oak")
        h.cb(-12.75, 12.75, s * yp - .15, s * yp + .15, ze - .2, ze + .1)
    # 小屋組 7 組
    for i, x in enumerate(xs):
        z = ze + .16
        h.bar((x + R(-.02, .02), -yp - .5, z), (x + R(-.02, .02), yp + .5, z + R(-.02, .02)), .26, .32, "oak", a=R(.3, .9))
        h.cb(x - .14, x + .14, -yp - .4, yp + .4, z - .16, z + .16)
        h.hooks += [(x, 0, z - .16), (x, 3.2, z - .16), (x, -3.2, z - .16)]
        half = i in (0, 6)
        yt = 3.55
        zc = zr(yt) - .26
        for s in (-1, 1):
            h.bar((x, s * 3.0, z + .16), (x, s * 3.0, zr(3.0) - .2), .2, .22, "oak")     # 束
            h.bar((x, s * (yp + .1), zr(yp + .1) - .14), (x, s * (.2 if not half else 4.1), zr(.2 if not half else 4.1) - .14), .2, .24, "oak", up=UPZ)
            h.bar((x, s * 3.0, z + .9), (x, s * 4.6, z + .2), .15, .16, "oak")
        zcol = 8.85
        if not half:
            h.bar((x, -3.15, zcol), (x, 3.15, zcol + R(-.02, .02)), .2, .24, "oak")
            h.bar((x, 0, zcol + .1), (x, 0, zr(0) - .15), .2, .22, "oak", up=X)
            for s in (-1, 1):
                h.bar((x, 0, zcol + 1.2), (x, s * 1.9, zr(1.9) - .28), .14, .16, "oak")
                h.bar((x, s * 3.0, zcol - 1.1), (x, s * 1.7, zcol - .1), .14, .16, "oak")
            h.cb(x - .1, x + .1, -3.15, 3.15, zcol - .12, zcol + .12)
            h.hooks.append((x, 0, zcol - .12))
            h.perch.append((x, 2.0, zcol + .15))            # 棟の真下は束と合掌で頭がつかえる
    for s in (-1, 1):                                    # 母屋
        for y in (3.0, 5.0):
            a = 12.5
            h.bar((-a, s * y, zr(y) - .06), (a, s * y, zr(y) - .06), .18, .2, "oak")
        n = 24
        for i in range(n + 1):                          # 垂木
            x = -12.0 + 24 * i / n + R(-.05, .05)
            if min(abs(x - q) for q in xs) < .25:
                continue
            y1 = max(.1, rf.H - (rf.hh + min(x + 12.2, 12.2 - x) * rf.te) / tp + .1)
            q0, q1 = (x, s * (rf.H + .05), rf.z(x, rf.H + .05) - .03), (x, s * y1, rf.z(x, y1) - .03)
            h.bar(q0, q1, .09, .11, "oak", skip="0- 0+", g=.35)
    # 妻面: 目板を張り, 中央に荷上げ口を空ける
    for e, x in ((0, -12.2), (1, 12.2)):
        F = Fr((x, 0), (1 if e else -1, 0))
        zt = lambda u: min(rf.zside(u), rf.ze + rf.hh) - .02
        u = -6.2
        while u < 6.2:
            w = R(.2, .3)
            v = min(u + w, 6.2)
            op = abs((u + v) / 2) < 1.25
            if op and R() < 2:
                z0, z1a, z1b = 8.2, zt(u), zt(v)
            else:
                z0, z1a, z1b = ze + .34 - R(0, .12), zt(u), zt(v)
            if min(z1a, z1b) - z0 > .1 and not (R() < .05):
                nn, va, gg = R(-.008, .008), R(.25, 1), R(.1, .4)
                uo = (R(), R())
                P = [(u + .005, z0), (v - .005, z0), (v - .005, z1b), (u + .005, z1a)]
                uv = [m.uvq("plank", q[1], q[0] - u, uo) for q in P]
                h.f([F(*q, .03 + nn) for q in P], "plank", F.n, uv=uv, a=va, g=gg)
                h.f([F(*q, -.01 + nn) for q in P], "plank", -F.n, uv=uv, a=va, g=gg)
                for q0, q1, o in ((P[0], P[3], -F.u), (P[1], P[2], F.u), (P[0], P[1], -UPZ)):
                    h.f([F(*q0, .03 + nn), F(*q1, .03 + nn), F(*q1, -.01 + nn), F(*q0, -.01 + nn)], "plank", o, uv=[(0, 0), (.5, 0), (.5, .02), (0, .02)], a=va, g=.5)
            u = v
        for s in (-1, 1):
            m.fbox(F, *sorted((s * 1.25, s * 1.42)), ze + .3, 8.35, -.05, .07, "oak", 1, "")
        m.fbox(F, -1.5, 1.5, 8.1, 8.3, -.05, .08, "oak", 0, "")
        for s in (-1, 1):
            h.col.append([(x + d, s * y, z) for d in (-.05, .05) for y, z in ((1.25, ze + .3), (6.15, ze + .3), (6.15, 5.95), (3.9, 8.6), (1.25, 8.6))])
        h.cb(*sorted((x - .05, x + .05)), -3.4, 3.4, 8.15, 8.75)
        gh.hoist(h, Fr((x, 0), (1 if e else -1, 0)), 9.0, tp, n0=.0, L=1.5, hood=False) if e else None
    # 中二階: 梁に板を渡した荷置き場
    planks(h, -12.0, -4.0, -2.9, 2.9, ze + .33, ze + .38, "plank", "X", under=True, w=.27, gap=.012, over=.12, miss=.04)
    h.cb(-12.1, -3.9, -2.9, 2.9, ze + .3, ze + .38)
    planks(h, -4.0, 12.1, -.55, .25, ze + .33, ze + .375, "plank", "X", under=True, w=.26, gap=.015)
    h.cb(-4.0, 12.1, -.55, .25, ze + .3, ze + .375)
    A, B = A3((-1.7, 2.45, .3)), A3((-3.95, 2.45, ze + .36))  # 梯子段
    for y in (2.05, 2.85):
        h.bar(A + Y * (y - 2.45), B + Y * (y - 2.45), .06, .22, "oak")
    for i in range(1, 17):
        p = A + (B - A) * (i / 17)
        h.box(p[0] - .11, p[0] + .11, 2.08, 2.82, p[2] - .02, p[2] + .02, "plank", grain=1)
    h.col.append([(p[0] + dx, y, p[2] + dz) for p in (A, B) for y in (2.05, 2.85) for dx, dz in ((0, 0), (-.0, -.15))])
    # 吊り灯りと環
    for x, y in ((-6, -4.6), (2, 4.4), (6, -4.4), (10, 0.9), (-10, 4.4)):
        zz = ze + .16 if min(abs(x - q) for q in xs) < .1 else ze
        xx = min(xs, key=lambda q: abs(q - x))
        m.tube([(xx, y, ze), (xx, y, 4.05)], .012, "iron", 4)
        c = A3((xx, y, 3.75))
        for k in range(4):
            f = Fr((xx, y), (math.cos(k * math.pi / 2 + .5), math.sin(k * math.pi / 2 + .5)))
            h.f([f(-.085, 3.55, .085), f(.085, 3.55, .085), f(.11, 3.9, .11), f(-.11, 3.9, .11)], "lit", f.n, uv=[(.4, .6), (.6, .6), (.6, .8), (.4, .8)])
            h.bar(f(-.09, 3.53, .09), f(-.115, 3.92, .115), .02, .02, "iron")
        m.lathe((xx, y, 3.9), [(0, .17), (.05, .14), (.13, .04), (.17, 0)], "iron", 6)
        m.lathe((xx, y, 3.5), [(-.03, .03), (0, .12), (.04, .12)], "iron", 6)
    # 落ちかけの瓦と、穴の縁に残った野地板
    for s in (-1, 1):
        for k in range(4):
            yy = c1 + (c2 - c1) * (.12 + .22 * k)
            xa, xb = holes[s]
            if k != 2:
                h.bar((xa - .1, s * yy, zr(yy) + .1), (xb + .1 - (R(.3, 1.4) if k % 2 else 0), s * yy, zr(yy) + .1), .13, .03, "oak", up=(0, s * tp, 1), g=.4)
    for x in (-8, 0, 8):
        h.ring((x, 1.6, ze + .0), -UPZ, .14)
    # 衝突: 中へ入れるので屋根は薄い板で
    a = 12.9
    ce = rf.H - rf.hh / tp
    for s in (-1, 1):
        x1 = rf.r1 - (rf.rise - rf.hh) / rf.te
        rx = lambda c: min(a, rf.r1 - ((rf.H - c) * tp - rf.hh) / rf.te) if c < ce else a
        for cb_, ca, xa, xb in ((rf.H, c2, None, None), (c2, c1, None, holes[s][0]), (c2, c1, holes[s][1], None), (c1, 0, None, None)):
            P = [((-rx(c) if xa is None else xa) if q < 0 else (rx(c) if xb is None else xb), s * c, zr(c) + d) for c in (cb_, ca) for q in (-1, 1) for d in (.0, .2)]
            if cb_ == c2:                               # 半寄棟の折れ点も含める
                P += [((-a if xa is None else xa) if q < 0 else (a if xb is None else xb), s * ce, zr(ce) + d) for q in (-1, 1) for d in (.0, .2)]
            h.col.append(P)
        h.hooks.append((sum(holes[s]) / 2, s * (c1 - .2), zr(c1 - .2) + .1))
        h.col.append([(x, s * y, zr(y) + d) for x in (-a, a) for y in (rf.H, rf.Ho) for d in (.0, .2)])
        h.col.append([(s * a, q * ce, zr(ce) + d) for q in (-1, 1) for d in (0, .2)] + [(s * x1, 0, zr(0) + d) for d in (0, .24)])
        # 妻の三角壁
    h.cb(-12.7, 12.7, -7.1, 7.1, -1, .3)
    h.cb(-13.06, 13.06, -7.46, 7.46, -1, .15)
    zrr = rf.ze + rf.rise + .28
    rr = rf.r1 - (rf.rise - rf.hh) / rf.te - .4
    h.perch += [(-rr, 0, zrr), (0, 0, zrr), (rr, 0, zrr), (-8, 0, ze + .4)]
    h.ledges += [[(-rr, 0, zrr), (rr, 0, zrr)]] + [[(-12, s * rf.Ho, rf.zside(rf.Ho) + .2), (12, s * rf.Ho, rf.zside(rf.Ho) + .2)] for s in (-1, 1)]
    h.pts = {"loft": [(-8, 0, ze + .38)], "gable_doors": [(12.2, 0, ze + .4), (-12.2, 0, ze + .4)]}
    return h, dict(wall="Wood", floor="Roof")


def curved(h, A, B, w, t, n=4):
    """曲がり材の方杖"""
    A, B = A3(A, float), A3(B, float)
    C = A3((A[0] * .72 + B[0] * .28, A[1] * .72 + B[1] * .28, A[2] * .2 + B[2] * .8))
    P = [(1 - s) ** 2 * A + 2 * s * (1 - s) * C + s * s * B for s in np.linspace(0, 1, n + 1)]
    va = h.m.rnd(.3, .9)
    for p, q in zip(P[:-1], P[1:]):
        h.bar(p, q + (q - p) * .02, w, t, "oak", a=va, skip="0- 0+")


# ================================================================ 制御塔 (煉瓦と鉄)
def flight(h, A, d, run, rise, w, n=26, col=True):
    """鉄の外階段。A = 登り口の中心"""
    m = h.m
    A, d = A3(A, float), A3((*d, 0.0))
    e = np.cross(UPZ, d)
    B = A + d * run + UPZ * rise
    for i in range(1, n + 1):
        p = A + d * (run * (i - .5) / n) + UPZ * (rise * i / n - .02)
        m.obox(p, (d, e, UPZ), (run / n / 2 + .015, w / 2 - .03, .018), "rust", 1, "", a=m.rnd(.35, .9), g=.25)
    for s in (-1, 1):
        h.bar(A + e * s * w / 2 - UPZ * .02, B + e * s * w / 2 - UPZ * .02, .03, .26, "steel")
    k = 5
    s = -1 if float(e @ (A - A3((0, 0, A[2])))) < 0 else 1
    for i in range(k + 1):
        p = A + (B - A) * (i / k) + e * s * (w / 2 + .03)
        m.tube([p, p + UPZ * 1.0], .02, "steel", 5)
    for hh, r in ((1.0, .024), (.55, .014)):
        m.tube([A + e * s * (w / 2 + .03) + UPZ * hh, B + e * s * (w / 2 + .03) + UPZ * hh], r, "steel", 5, caps=True)
    if col:
        h.col.append([p + e * q * w / 2 + UPZ * dz for p, z0 in ((A, .18), (B, 0.0)) for q in (-1, 1) for dz in (z0, -.2)])
    return B


def control_tower():
    lv = [.9, 4.9, 9.3, 14.4]
    h = LM("SM_ControlTower", 641, "brick", lv, stone="trim")
    m, R = h.m, h.m.rnd
    S, Zt = 3.5, 16.0
    fr = rect_frames((-S, S, -S, S))
    skip_u = {}
    for sd, (F, L) in fr.items():
        ops, col = [], {}
        rows = [(1.45, 1.9), (6.0, 2.0), (10.6, 2.0)]
        cur = -1
        for k, (z, hh) in enumerate(rows):
            us = (-1.35, 1.35)
            o = [Op(u, .62, z, z + hh - .5, 1.0, 5) for u in us]
            if k == 0:
                o = [Op(0, .95, .3, 2.35, 1.0, 6)] if sd == "front" else ([Op(-1.35, .62, z, z + hh - .5, 1.0, 5)] if sd == "rear" else o)
            zz = [4.75, 9.15, 14.2][k]
            h.face(F, -L, L, cur, zz, o, mat="brick", cu=2.4)
            cur = zz
            for q in o:
                if sd == "front" and k == 0:
                    h.reveal(F, q, [(0, 0), (0, -.3)], "brick", g=.3)
                    h.voussoirs(F, q, .3, -.02, .06)
                    h.f([F(*p, -.32) for p in q.path()], "steel", F.n, k=.6)
                    for i in range(6):
                        a = -.95 + 1.9 * i / 6
                        m.fbox(F, a + .01, a + 1.9 / 6 - .01, .32, 2.35 + .8 * math.sqrt(max(0, 1 - ((i - 2.5) / 3.1) ** 2)), -.33, -.28, "steel", 1, "2-", a=R(.4, 1), g=.25)
                    for z2 in (.7, 1.9):
                        m.fbox(F, -.92, .92, z2 - .05, z2 + .05, -.29, -.25, "rust", 0)
                    continue
                ironwin(h, F, q)
        # 隅柱と中柱
        for a, b in ((-L, -L + .75), (L - .75, L), (-.28, .28)):
            if sd == "front" and a == -.28:
                h.m.fbox(F, a, b, 4.9, 14.2, -.01, .075, "brick", 1, "2- 1- 1+", a=.62, g=.15)
            else:
                h.m.fbox(F, a, b, .85, 14.2, -.01, .075, "brick", 1, "2- 1- 1+", a=.62, g=.15)
        for i in range(12):                             # 煉瓦の持ち送り
            u = -L + .25 + (2 * L - .5) * i / 11
            m.fbox(F, u - .14, u + .14, 14.32, 14.85, 0, .2, "brick", 1, "2- 1+", a=R(.4, .9), g=.3)
    P = sq(0, 0, S)
    h.band(P, [(.12, -1), (.12, .75), (.0, .92)], "trim", b=.2, skip=(1,))
    F, L = fr["front"]
    for a, b in ((-L - .0, -1.02), (1.02, L + .0)):
        h.mold(F, a, b, [(-1, .12), (.75, .12), (.92, 0)], "trim", b=.2)
    for z in (4.95, 9.35):
        h.band(P, [(.0, z - .2), (.1, z - .14), (.1, z + .02), (.08, z + .06), (0, z + .1)], "trim")
    h.band(P, [(0, 14.2), (0, 14.9)], "brick")
    h.band(P, [(.0, 14.82), (.24, 14.84), (.24, 15.1), (.3, 15.12), (.3, 15.3), (.0, 15.34), (.0, 15.72)], "trim")
    # 鉄の床組み
    E = 4.95
    for sd, (F, L) in fr.items():
        for u in (-3.2, -1.1, 1.1, 3.2):
            if sd == "right" and u > -.4:
                continue
            h.bar(F(u, 15.6, -.05), F(u, 15.6, E - S), .12, .24, "steel")
            h.bar(F(u, 14.0, .06), F(u, 15.5, E - S - .15), .1, .14, "steel")
            m.fbox(F, u - .13, u + .13, 13.75, 14.25, .0, .09, "steel", 1)
            for q in (13.87, 14.13):
                m.lathe(F(u, q, .09) - UPZ * .0, [(-.02, .0), (-.02, .025), (.02, .025), (.02, 0)], "rust", 6) if False else None
    hx0, hx1, hy0, hy1 = .1, 3.55, -4.93, -3.62            # 階段の抜け穴
    fE = rect_frames((-E, E, -E, E))
    for sd, (F, L) in fE.items():
        ex = .06 if sd in ("front", "rear") else 0.0
        m.fbox(F, -L - ex, L + ex, 15.52, 15.98, -.06, .06, "steel", 0, "", a=.6, g=.2)
        for i in range(13):                             # 鋲
            u = -L + .3 + (2 * L - .6) * i / 12
            for z in (15.6, 15.9):
                m.obox(F(u, z, .07), (F.u, UPZ, F.n), (.028, .028, .014), "steel", 0, "2-", a=.3)
    planks(h, -E, E, -E, E, 15.9, 16.0, "plank", "X", hole=(hx0, hx1, hy0, hy1), under=True, w=.33, gap=.012)
    for y in (hy1 + .06,):
        h.bar((hx0 - .1, y, 15.8), (hx1 + .1, y, 15.8), .1, .24, "steel")
    h.bar((hx0 - .06, hy0, 15.8), (hx0 - .06, hy1, 15.8), .1, .24, "steel")
    # 手摺 (正面と左に発進口)
    z = 16.0
    for A, B in (((E - .08, -E + .1, z), (E - .08, -1.3, z)), ((E - .08, 1.3, z), (E - .08, E - .08, z)), ((E - .08, E - .08, z), (1.2, E - .08, z)), ((-1.2, E - .08, z), (-E + .08, E - .08, z)),
                 ((-E + .08, E - .08, z), (-E + .08, -E + .08, z)), ((-E + .08, -E + .08, z), (E - .08, -E + .08, z)), ((hx0 - .06, hy0 + .1, z), (hx0 - .06, hy1 + .08, z)), ((hx0 - .06, hy1 + .08, z), (hx1 - .3, hy1 + .08, z))):
        h.rail_iron(A, B)
    # 日除けの鉄屋根: 緩い円筒
    hw, hl = 2.75, 3.05
    for sx in (-1, 1):
        for sy in (-1, 1):
            x, y = sx * hw - .55, sy * (hl - .25)
            m.lathe((x, y, 16.0), [(0, .17), (.06, .17), (.1, .1), (.3, .075), (2.75, .06), (2.85, .11), (2.95, .13)], "steel", 8, g=.15)
            for d in ((-sx * .75, 0), (0, -sy * .75)):
                h.bar((x, y, 18.35), (x + d[0], y + d[1], 18.95), .05, .07, "steel")
            h.cb(x - .08, x + .08, y - .08, y + .08, 16, 19)
    for y in (-hl + .25, 0, hl - .25):
        h.bar((-hw - .65, y, 19.02), (hw - .45, y, 19.02), .08, .16, "steel")
    for x in (-hw - .55, hw - .55):
        h.bar((x, -hl - .1, 19.0), (x, hl + .1, 19.0), .1, .18, "steel")
    n = 8
    th = np.linspace(-1, 1, n + 1)
    cv = lambda t: (-.55 + (hw + .45) * t, 19.12 + .78 * (1 - t * t))
    k = 14
    for lo, sgn in ((0, 1), (-.05, -1)):
        rows = [[(cv(t)[0], -hl - .35 + (2 * hl + .7) * j / k, cv(t)[1] + lo) for j in range(k + 1)] for t in th]
        uv = [[(j * (2 * hl + .7) / k / 1.5, i * .8 / 1.5) for j in range(k + 1)] for i in range(n + 1)]
        if sgn > 0:
            h.lattice(rows[::-1], uv[::-1], "steel", smooth=True, g=.2, b=.2)
        else:
            h.lattice(rows, uv, "rust", smooth=True, g=.3)
    for j in range(k + 1):                              # 波板のリブ
        y = -hl - .33 + (2 * hl + .66) * j / k
        m.tube([(cv(t)[0], y, cv(t)[1] + .01) for t in th], .035, "steel", 4, a=R(.4, .9))
    for t in (-1, 1):
        x, zz = cv(t)
        h.bar((x, -hl - .36, zz - .02), (x, hl + .36, zz - .02), .05, .1, "steel")
    h.col.append([(cv(t)[0], y, cv(t)[1] + d) for t in (-1, -.4, .4, 1) for y in (-hl - .35, hl + .35) for d in (-.12, .04)])
    m.tube([(.0, 0, 19.0), (0, 0, 18.65)], .015, "iron", 4)
    m.lathe((0, 0, 18.3), [(0, .2), (.08, .19), (.2, .08), (.34, .05), (.36, 0)], "steel", 10)
    h.f([(.2 * math.cos(TAU * i / 10), .2 * math.sin(TAU * i / 10), 18.302) for i in range(10)], "lit", -UPZ, uv=[(.5 + .1 * math.cos(TAU * i / 10), .75 + .1 * math.sin(TAU * i / 10)) for i in range(10)])
    # 外階段 3 本と踊り場
    w, c = 1.05, 4.3
    r3 = 16.0 / 3
    B = flight(h, (3.45, c, .0), (-1, 0), 6.9, r3, w)
    B2 = flight(h, (-c, 3.45, r3), (0, -1), 6.9, r3, w)
    flight(h, (-3.45, -c, 2 * r3), (1, 0), 6.9, 16.0 - 2 * r3 - .0, w)
    for x, y, z in ((-c, c, r3), (-c, -c, 2 * r3)):
        h.box(x - .62, x + .85, *sorted((y - (.62 if y < 0 else .85), y + (.62 if y > 0 else .85))), z - .05, z, "rust", col=True, g=.3)
        for a, b in (((x - .6, y - .8), (x - .6, y + .8)), ((x - .6, y + math.copysign(.6, y)), (x + .84, y + math.copysign(.6, y)))):
            if a[0] == b[0]:
                a, b = (x - .6, y - (.6 if y < 0 else .85)), (x - .6, y + (.6 if y > 0 else .85))
            h.rail_iron((*a, z), (*b, z))
        for q in ((x + .5, y), (x - .4, y)):
            h.bar((q[0], q[1], z - .12), (q[0] * .8, q[1] * .8, z - .12), .08, .14, "steel")
        G = Fr((x + .0, math.copysign(S, y)), (0, math.copysign(1, y)))
        h.bar((x + .75, math.copysign(S + .02, y), z - 1.3), (x, y, z - .15), .08, .1, "steel")
        h.bar((-S - .02, y - math.copysign(.75, y), z - 1.3), (x, y, z - .15), .08, .1, "steel")
        h.hooks.append((x, y, z - .2))
    for x in (-1.6, 1.4):                                # 階段の受け金物
        zz = r3 * (3.45 - x) / 6.9
        h.bar((x, S, zz - .3), (x, c + .5, zz - .3), .07, .1, "steel")
        zz = 2 * r3 + r3 * (x + 3.45) / 6.9
        h.bar((x, -S, zz - .3), (x, -c - .5, zz - .3), .07, .1, "steel")
        zz = r3 + r3 * (3.45 - x) / 6.9
        h.bar((-S, x, zz - .3), (-c - .5, x, zz - .3), .07, .1, "steel")
    # 管: 正面右の太い給水管と細い蒸気管
    def pipe(path, r, seg=10, step=2.6):
        m.tube(path, r, "rust", seg, a=R(.4, .8), g=.25)
        for a, b in zip(path[:-1], path[1:]):
            a, b = A3(a), A3(b)
            L = math.dist(a, b)
            if abs(b[2] - a[2]) > 1.5:
                for i in range(int(L / step) + 1):
                    p = a + (b - a) * min(.98, (i + .1) * step / L)
                    m.lathe(p, [(-.05, r), (-.05, r + .07), (.05, r + .07), (.05, r)], "rust", seg, cap=False, a=R(.3, .9))
                    h.box(S - .02, p[0] + .05, p[1] - .04, p[1] + .04, p[2] - .33, p[2] - .27, "iron") if p[0] > S else None
    pipe([(3.98, -2.3, -.6), (3.98, -2.3, 12.9), (3.86, -2.3, 13.15), (3.3, -2.3, 13.2)], .24, 12)
    pipe([(3.8, -2.95, -.6), (3.8, -2.95, 11.2), (3.7, -2.95, 11.38), (3.3, -2.95, 11.4)], .12, 8)
    pipe([(3.78, 2.65, 3.0), (3.78, 2.65, 15.3)], .09, 8)
    m.tube([(3.3, 2.65, 2.9), (3.68, 2.65, 2.9), (3.78, 2.65, 3.02)], .09, "rust", 8)
    h.cb(3.4, 4.24, -3.1, -2.05, -1, 13.2)
    G = Fr((3.98, -2.3), (1, 0))
    m.tube([G(0, 1.35, 0), G(0, 1.35, .42)], .05, "steel", 6)
    m.lathe((3.98, -2.3, 1.35), [(-.3, .24), (-.28, .36), (-.2, .36), (-.12, .3), (.12, .3), (.2, .36), (.28, .36), (.3, .24)], "steel", 12, cap=False)
    m.tube([G(.27 * math.cos(TAU * i / 14), 1.35 + .27 * math.sin(TAU * i / 14), .42) for i in range(15)], .024, "steel", 5)
    for i in range(5):
        a = TAU * i / 5
        h.bar(G(0, 1.35, .42), G(.26 * math.cos(a), 1.35 + .26 * math.sin(a), .42), .035, .025, "steel", up=X)
    h.disc(fr["front"][0], -1.62, 1.9, [(.2, .02), (.2, .1), (.17, .12), (.16, .09), (0, .09)], "iron", 14)
    h.lamp(fr["front"][0], 1.55, 2.75)
    # 屋上の小さな水槽と避雷針
    m.lathe((-3.9, 3.9, 16.0), [(0, .5), (.03, .55), (1.3, .55), (1.36, .5), (1.55, .3), (1.62, .1), (1.7, .1), (1.72, 0)], "steel", 14)
    for zz in (.35, 1.0):
        m.lathe((-3.9, 3.9, 16 + zz), [(-.03, .55), (-.03, .575), (.03, .575), (.03, .55)], "rust", 14, cap=False)
    h.cb(-4.45, -3.35, 3.35, 4.45, 16, 17.6)
    m.lathe((-.55, 3.3, 19.75), [(0, .05), (1.6, .02), (1.62, 0)], "iron", 5)
    # 中央の床の環 (UE 側の操作卓の位置) と縁のフック環
    for F, L in fE.values():
        h.ring(F(0, 15.62, .06), F.n, .15)
    h.cb(-S - .06, S + .06, -S - .06, S + .06, -1, 15.6)
    for a in ((-E, hx0, -E, E), (hx1, E, -E, E), (hx0, hx1, hy1, E)):
        h.cb(*a, 15.55, 16.0)
    for A, B in (((E - .1, E), (-E, -1.3)), ((E - .1, E), (1.3, E)), ((-E, -1.2), (E - .1, E)), ((1.2, E), (E - .1, E)), ((-E, -E + .1), (-E, E)), ((-E, E), (-E, -E + .1))):
        h.cb(*A, *B, 16, 17.05)
    h.perch += [(2.5, 2.5, 16.05), (-2.5, -2.0, 16.05), (0, 0, 19.95), (-4.2, 4.2, r3 + .05)]
    loopledge(h, E, E, 16.0)
    h.pts = {"console": [(1.6, 0, 16.0)], "stair_foot": [(3.9, 4.3, 0)], "gaps": [(4.95, 0, 16.0), (0, 4.95, 16.0)]}
    return h, dict(floor="Wood")


def ironwin(h, F, op):
    """工場の鉄窓: 煉瓦の抱き, 石の楣, 細い鉄桟, 1 枚割れ"""
    m = h.m
    h.reveal(F, op, [(0, 0), (0, -.24)], "brick", g=.3)
    h.voussoirs(F, op, .26, -.02, .04)
    h.sill(F, op, -.24, "trim")
    h.glazing(F, op, -.22, 1, lit=.25, step=.8)
    r = op.r
    h.reveal(F, op, [(0, -.14), (-.05, -.14), (-.05, -.21)], "steel")
    for u in (-r / 3, r / 3):
        t = op.zs + math.sqrt(r * r - u * u)
        m.fbox(F, op.uc + u - .014, op.uc + u + .014, op.z0, t - .02, -.22, -.17, "steel", 1, "2- 1- 1+")
    z = op.z0 + .45
    while z < op.top - .1:
        e = r if z < op.zs else math.sqrt(max(.01, r * r - (z - op.zs) ** 2))
        m.fbox(F, op.uc - e, op.uc + e, z - .014, z + .014, -.22, -.172, "steel", 0, "2- 0- 0+")
        z += .45


# ================================================================ 門楼
def gate_house():
    lv = [6.2, 9.7]
    h = LM("SM_GateHouse", 743, "cream", lv, stone="ashlar", roof="clay", lit=.5)
    m, R = h.m, h.m.rnd
    XH, YH, Zs, Zt = 3.6, 5.6, 9.9, 12.7
    fr = rect_frames((-XH, XH, -YH, YH))
    op = Op(0, 2.25, -1.0, 2.55, 1.12, 7)
    for sd in ("front", "rear"):
        F, L = fr[sd]
        g = op.grow(.42)
        h.face(F, -L, L, -1, 6.2, [g], mat="rubble", cu=2.2)
        h.reveal(F, g, [(0, 0), (0, -.35), (-.18, -.42), (-.2, -.75), (-.42, -.8), (-.42, -1.0)], "trim", g=.3)
        h.voussoirs(F, g, .48, -.02, .055)
        for s in (-1, 1):
            h.mold(F, *sorted((s * 2.68, s * 3.3)), [(2.4, 0), (2.46, .08), (2.6, .08), (2.66, 0)], "trim")
            h.mold(F, *sorted((s * 2.67, s * L)), [(-1, .1), (.6, .1), (.8, 0)], "trim")
            m.lathe(F(s * 2.5, 0, .28), [(-.3, .24), (0, .22), (.55, .17), (.7, .1), (.75, 0)], "trim", 8, g=.4, b=.3)     # 車除け
        o = [Op(-2.9, .42, 7.2, 8.2, 1.0, 4), Op(2.9, .42, 7.2, 8.2, 1.0, 4)]
        h.face(F, -L, L, 6.2, Zs, o, mat="rubble", cu=2.2)
        for q in o:
            grille(h, F, q)
        # 紋章の額
        h.reveal(F, Op(0, .85, 6.95, 8.75, 0), [(.2, -.01), (.2, .08), (.08, .11), (0, .03)], "trim")
        h.f([F(-.85, 6.95, .02), F(.85, 6.95, .02), F(.85, 8.75, .02), F(-.85, 8.75, .02)], "trim", F.n, g=.3)
        h.mold(F, -1.15, 1.15, [(8.98, 0), (9.04, .14), (9.14, .14), (9.24, 0)], "trim")
        h.mold(F, -1.08, 1.08, [(6.68, 0), (6.72, .12), (6.86, .12), (6.93, .04)], "trim")
        h.waves(F, 0, 8.3, 1.3, "trim", .02)
        h.lamp(F, 3.35, 3.5)
        h.ring(F(0, 5.55, .03), F.n, .17)
    for sd in ("left", "right"):
        F, L = fr[sd]
        d = Op(.4 if sd == "left" else -.5, .55, 6.35, 7.95, 1.0, 4)     # 城壁の上へ出る扉
        h.face(F, -L, L, -1, 6.2, [Op(-1.4, .32, 2.2, 3.0, 1.0, 3)] if sd == "left" else [], mat="rubble", cu=2.2)
        if sd == "left":
            grille(h, F, Op(-1.4, .32, 2.2, 3.0, 1.0, 3))
        h.face(F, -L, L, 6.2, Zs, [d], mat="rubble", cu=2.2)
        h.reveal(F, d, [(.22, -.01), (.22, .06), (0, .06), (0, -.25)], "trim")
        h.f([F(*q, -.27) for q in d.path()], "oak", F.n, k=.4)
        for i in range(5):
            a = d.uc - .55 + 1.1 * i / 5
            m.fbox(F, a + .004, a + .216, 6.37, 7.95 + .45 * math.cos((i - 2) * .62), -.28, -.2 + R(-.006, .006), "oak", 1, "2-", a=R(.3, 1), g=.3)
        for z in (6.7, 7.7):
            m.fbox(F, d.uc - .5, d.uc + .45, z - .04, z + .04, -.21, -.175, "iron", 0, a=.35)
        h.box(*((d.uc * F.u[0] - .9, d.uc * F.u[0] + .9) if True else ()), *sorted((float(F.n[1]) * YH, float(F.n[1]) * (YH + .85))), 6.16, 6.34, "trim", col=True, g=.3, b=.4)
        for q in (-.6, .6):
            h.mold(F, d.uc + q - .12, d.uc + q + .12, [(5.6, 0), (5.72, .2), (5.95, .45), (6.16, .75)], "trim")
        h.mold(F, -L, L, [(-1, .1), (.6, .1), (.8, 0)], "trim")
        h.perch.append(tuple(F(d.uc, 6.36, .45)))
    P = sq(0, 0, XH, YH)
    h.band(P, [(0, 6.0), (.09, 6.1), (.09, 6.24), (0, 6.34)], "trim")
    for sx in (-1, 1):
        for sy in (-1, 1):
            if (sx, sy) != (-1, 1):
                h.quoins(sx * XH, sy * YH, sx, sy, .85, 9.4, l=(1.0, .6), step=.48, out=.045)
    # 通路のヴォールト
    F = Fr((XH, 0), (1, 0))
    path = op.path()
    ln = 2 * XH - 2.0
    t = SLOT["rubble"][2]
    l = [0]
    for a, b in zip(path[:-1], path[1:]):
        l.append(l[-1] + math.dist(a, b))
    nn = 5
    rows = [[F(u, z, -1.0 - ln * i / nn) for u, z in path] for i in range(nn + 1)]
    h.lattice(rows[::-1], [[(1 + ln * i / nn / t, q / t) for q in l] for i in range(nn + 1)][::-1], "rubble", g=.35, b=.15)
    for i in range(1, 3):                               # 肋
        n0 = -1.0 - ln * i / 3
        h.reveal(F, op, [(.0, n0 + .2), (-.14, n0 + .16), (-.14, n0 - .16), (.0, n0 - .2)], "trim", g=.35)
    # 落とし格子 (3.1 m まで上がって止まっている)
    x = XH - 1.35
    for i in range(12):
        y = -2.06 + 4.12 * i / 11
        zb = 3.12 + R(-.01, .01)
        zt = op.zs + math.sqrt(max(0, (op.r * op.p) ** 2 - (abs(y) + op.r * (op.p - 1)) ** 2)) + .1
        if zt - zb > .15:
            h.box(x - .045, x + .045, y - .045, y + .045, zb, zt, "oak", grain=2, a=R(.3, .7))
            h.f([(x - .045, y - .045, zb), (x + .045, y - .045, zb), (x, y, zb - .28)], "iron", -Y)
            h.f([(x + .045, y - .045, zb), (x + .045, y + .045, zb), (x, y, zb - .28)], "iron", X)
            h.f([(x + .045, y + .045, zb), (x - .045, y + .045, zb), (x, y, zb - .28)], "iron", Y)
            h.f([(x - .045, y + .045, zb), (x - .045, y - .045, zb), (x, y, zb - .28)], "iron", -X)
    for z in (3.35, 3.8, 4.25, 4.65):
        e = math.sqrt(max(.1, (op.r * op.p) ** 2 - (z - op.zs) ** 2)) - op.r * (op.p - 1)
        h.box(x - .06, x + .06, -e - .03, e + .03, z - .045, z + .045, "iron", a=.4)
    for i in range(3):
        for j in range(3):
            q = [(-XH - .3 + (2 * XH + .6) * (i + a) / 3, -2.24 + 4.48 * (j + b) / 3, .015) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))]
            h.f(q, "trim", UPZ, g=.5)
    # 木骨の見張り階
    ox, oy = 4.0, 6.0
    h.band(P, [(0, 9.5), (.08, 9.6), (.08, Zs - .02)], "trim")
    f2 = rect_frames((-ox, ox, -oy, oy))
    for sd, (F, L) in f2.items():
        h.storey(F, L, Zs, Zt, "timber", "Mw.w.w.M" if sd in ("front", "rear") else "/w.w\\")
        k = round(2 * L / .95)
        for i in range(k + 1):                          # 持ち出し梁と石の受け
            u = -L + .2 + (2 * L - .4) * i / k
            m.fbox(F, u - .09, u + .09, Zs - .2, Zs + .02, -.55, .07, "oak", 2, "1+", a=R(.3, .9), g=.25)
            if abs(u) < L - .45:
                h.mold(F, u - .11, u + .11, [(9.1, -.4), (9.3, -.32), (9.5, -.12), (Zs - .2, -.05)], "trim")
    h.f([(x, y, Zs + .02) for x, y in sq(0, 0, ox, oy)], "oak", -UPZ, g=.5)
    rf = gh.roof(h, (-ox, ox, -oy, oy), Zt, "Y", 51, ends=("half", "half"), tiers=((1.9, "/w\\"),), hh=2.5, sag=.09, eo=.5)
    gh.dormer(h, rf, -1.6, -1, 1.05, "gable", back=.9)
    gh.dormer(h, rf, 2.1, 1, 1.05, "shed", back=1.0)
    gh.chimney(h, -1.2, -3.4, .7, .8, 14.5, 18.6, "rubble", pots=2)
    # 階段の小塔
    cx, cy, r, n = -2.95, 4.95, 1.35, 12
    pl = ngon(cx, cy, r, n, math.pi / n)
    h.band(pl, [(.12, -1), (.12, .6), (0, .85), (0, 6.0), (0, 9.8), (0, 12.6), (0, 14.9)], "rubble", cu=9)
    for z in (6.1, 12.75):
        h.band(pl, [(0, z - .1), (.09, z), (.09, z + .14), (0, z + .24)], "trim")
    h.band(pl, [(0, 14.6), (.1, 14.75), (.26, 14.95), (.26, 15.1), (.2, 15.14)], "trim")
    cone = [(.42, 15.02), (.4, 15.1), (.1, 15.45), (-.3, 16.3), (-.75, 17.5), (-1.14, 18.65)]
    h.band(pl, cone, "clay", cu=9, b=.2)
    h.band(pl, [(.2, 15.0), (.42, 15.02)], "oak")
    m.lathe((cx, cy, 18.5), [(0, .22), (.12, .2), (.2, .08), (.4, .06), (.48, .13), (.58, .16), (.68, .1), (.74, .03), (1.35, .015), (1.38, 0)], "iron", 8, a=.5)
    ap = r * math.cos(math.pi / n)
    for i, z in ((5, 2.6), (6, 4.9), (4, 7.2), (6, 10.4), (3, 13.3), (5, 13.3), (7, 13.3), (1, 13.3)):
        a = math.pi / n + TAU * (i + .5) / n
        F = Fr((cx + ap * math.cos(a), cy + ap * math.sin(a)), (math.cos(a), math.sin(a)))
        for q in ((-.17, -.1, z, z + .95), (.1, .17, z, z + .95), (-.17, .17, z + .95, z + 1.07), (-.21, .21, z - .1, z)):
            m.fbox(F, *q, -.02, .055, "trim", None, "2-", g=.3)
        h.f([F(-.1, z, .012), F(.1, z, .012), F(.1, z + .95, .012), F(-.1, z + .95, .012)], "glass", F.n, uv=[(.42, .5), (.58, .5), (.58, .95), (.42, .95)])
    # 衝突
    h.cb(-XH, XH, -YH, -2.25, -1, 9.95)
    h.cb(-XH, XH, 2.25, YH, -1, 9.95)
    for s in (-1, 1):
        h.col.append([(x, s * y, z) for x in (-XH, XH) for y, z in ((2.3, 2.6), (2.3, 6), (1.0, 6), (1.0, 4.75), (1.9, 3.9))])
    h.cb(-XH, XH, -2.3, 2.3, 5.0, 9.95)
    h.cb(-ox, ox, -oy, oy, 9.85, Zt)
    h.cb(x - .06, x + .06, -1.9, 1.9, 2.9, 4.9)
    h.col.append([(*p, z) for p in ngon(cx, cy, r + .02, 10) for z in (-1, 15.0)])
    h.col.append([(*p, 15.1) for p in ngon(cx, cy, r + .4, 10)] + [(*p, 15.5) for p in ngon(cx, cy, r + .08, 8)] + [(cx, cy, 18.6)])
    h.hooks += [(cx, cy, 19.0), (XH - 1.35, 0, 3.3)]
    loopledge(h, XH + .08, YH + .08, 6.28)
    h.pts = {"passage": [(4.2, 0, 0), (-4.2, 0, 0)], "wall_walk": [(0, 6.2, 6.34), (0, -6.2, 6.34)]}
    return h, dict(wall="Stone", floor="Roof")


# ================================================================ 書き出しと撮影
ALL = {"Guild": guild_hall, "Cathedral": cathedral, "Clock": clock_tower, "Market": market_hall, "Control": control_tower, "Gate": gate_house}
VIEWS = {  # (カメラ, 注視点, 焦点距離)。最初の 2 つは目の高さ, 残りは屋根の高さと寄り
    "Guild": [((25, -13, 1.65), (2, 0, 7.5), 24), ((-15, 24, 1.65), (0, 2, 8), 24), ((19, 17, 17.5), (0, 0, 13), 28), ((-5.2, 5.0, 15.65), (12, -5, 13.5), 20)],
    "Cathedral": [((56, -26, 1.65), (10, 0, 19), 22), ((2, -34, 1.65), (2, 0, 14), 20), ((-46, 34, 24), (0, 0, 16), 28), ((-14, 0, 31.4), (22, 0, 33), 20)],
    "Clock": [((24, -13, 1.65), (0, 0, 27), 18), ((17, 11, 40), (0, 0, 42.5), 28), ((3.0, 2.6, 45.65), (-3, -1.5, 46.2), 17), ((12, -13, 58), (0, 0, 49), 30)],
    "Market": [((21, -14, 1.65), (0, 0, 5.2), 24), ((9.5, 3.4, 1.95), (-6, -1.5, 5.6), 18), ((-19, 16, 15), (0, 0, 7), 28), ((-9.5, -1.0, 7.25), (10, .3, 7.4), 18)],
    "Control": [((16, -11, 1.65), (0, 0, 9.5), 22), ((-12, 14, 1.65), (0, 0, 9), 22), ((13, 11, 20.5), (0, 0, 16.5), 28), ((-3.6, -2.6, 17.65), (4.5, 1.5, 17.2), 18)],
    "Gate": [((17, -7, 1.65), (0, 0, 8.0), 22), ((-15, 11, 1.65), (0, 0, 8.5), 22), ((12, 12, 15), (0, 0, 11.5), 28), ((5.5, 1.0, 1.65), (-3, -.4, 3.4), 18)],
}


def neighbours(k, hx, hy):
    """見本用の隣家 (書き出さない)"""
    if k == "Cathedral":
        spots = [("E", 30, 40, 180), ("B", -8, 42, -90), ("F", 5, 43, -90), ("C", 30, -44, 180)]
    else:
        spots = [("B", 0, hy + 5.4, 0), ("F", -1, -hy - 6.2, 0), ("E", -hx - 14, 3, 0), ("C", -hx - 13, -8, 0)]
    for key, x, y, a in spots:
        g = gh.ALL[key]()
        ob = g.m.build("nb_" + key, ao=False)
        ob.location, ob.rotation_euler = (x, y, 0), (0, 0, math.radians(a))


def main():
    a = sys.argv[1:]
    only = a[a.index("--only") + 1].split(",") if "--only" in a else list(ALL)
    prev = "--preview" in a
    reset(1)
    kp = DATA / "kit" / "gen_landmarks.json"
    kit = json.loads(kp.read_text()) if kp.exists() else {}
    for k in only:
        t0 = time.time()
        h, opt = ALL[k]()
        ob, cols, info = done(h, ao="--noao" not in a, **opt)
        sl = [m.name for m in ob.data.materials]
        ok = len(sl) <= 8 and info["tris"] <= 60000
        print(f"{h.name} tris={info['tris']} slots={len(sl)} ucx={len(cols)} size={info['size']} {time.time() - t0:.1f}s", "" if ok else "!!!! OVER", " ".join(s[3:] for s in sl), flush=True)
        if not prev and "--shots" not in a:
            export_fbx(ob, h.name, cols)
            kit[h.name] = info
        for c in cols:
            bpy.data.objects.remove(c)
        if prev or "--shots" in a:
            gh.ground(240)
            if "--bare" not in a:
                neighbours(k, ob.dimensions.x / 2, ob.dimensions.y / 2)
            v = json.loads(a[a.index("--shots") + 1]) if "--shots" in a else VIEWS[k]
            smp = int(a[a.index("--spp") + 1]) if "--spp" in a else 16
            sun = json.loads(a[a.index("--sun") + 1]) if "--sun" in a else (20, 128)
            res = (700, 560)
            gh.shoot([(tuple(q[0]), tuple(q[1]), q[2]) for q in v], ("lm_" if prev else "cl_") + k, 2, res, smp, sun=sun)
            reset(1)
            for mm in list(bpy.data.materials):
                bpy.data.materials.remove(mm)
    if not prev and "--shots" not in a:
        write_json("kit/gen_landmarks.json", dict(sorted(kit.items())))


if __name__ == "__main__":
    main()
