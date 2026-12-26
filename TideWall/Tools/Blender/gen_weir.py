"""大堰 (THE GREAT WEIR)・水道橋・石橋・木橋・遠景家並みの生成

  python gen_weir.py [--only 名前[,名前]] [--preview] [--shots 場面[,場面]] [--res 960] [--samples 24]

石の置き方: 目地は面から 45mm 引いた「縁」で必ず揃え、石ごとに出入り・面取り・欠けを変える。
こうすると隣り合う石に隙間が出ず、テクスチャの繰り返しも石の境目で切れる。
頂点カラー Col: R=AO  G=黒ずみ・石灰筋  B=藻と湿り  A=石ごとの明るさ(0.5〜1, 0.86 が基準)
"""
import argparse
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from twlib import *  # noqa: E402,F403
import bpy  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Vector, noise  # noqa: E402

TILE = {"StoneAshlar": 4.0, "StoneRubble": 2.5, "StoneTrim": 2.0, "Cobble": 2.0, "Flagstone": 3.0, "TimberOak": 2.0,
        "WoodPlank": 2.0, "RoofClay": 2.0, "RoofSlate": 2.0, "CopperPatina": 2.0, "IronForged": 1.0, "IronRust": 1.0,
        "SteelPaint_Oxide": 1.5, "BrickOld": 2.0, "PlasterLime_Cream": 3.0, "PlasterLime_Ochre": 3.0,
        "PlasterLime_Rose": 3.0, "PlasterLime_Sage": 3.0, "PlasterLime_Slate": 3.0, "PlasterWorn": 3.0,
        "Water": 4.0, "GlassLit": 1.0, "GlassWindow": 1.0, "Lantern": 1.0}
ASH, TRM, FLG, IRN, COP, OXI, LIT, LAN = ("StoneAshlar", "StoneTrim", "Flagstone", "IronForged", "CopperPatina",
                                          "SteelPaint_Oxide", "GlassLit", "Lantern")
OUTW = Vector((-1, 0, 0))
FALL = {"StoneAshlar": (.33, .32, .29), "StoneTrim": (.40, .36, .30), "Flagstone": (.33, .32, .30), "Cobble": (.27, .26, .25),
        "IronForged": (.07, .068, .065), "IronRust": (.22, .10, .05), "CopperPatina": (.20, .42, .35), "WoodPlank": (.30, .22, .15),
        "TimberOak": (.16, .10, .06), "RoofClay": (.40, .17, .10), "RoofSlate": (.13, .14, .16), "StoneRubble": (.32, .29, .25),
        "PlasterLime": (.8, .78, .74), "SteelPaint": (.75, .75, .75)}


# ------------------------------------------------------------------ メッシュ組み立て器
class MB:
    def __init__(s, seed):
        s.r = np.random.default_rng(seed)
        s.v, s.f, s.uv, s.mi, s.slots = [], [], [], [], []
        s.tint, s.g, s.b = [], [], []
        s.T = Matrix.Identity(4)
        s.hulls, s.hooks, s.perch, s.climb, s.ledges, s.streaks = [], [], [], [], [], []

    def u(s, a, b):
        return float(s.r.uniform(a, b))

    def slot(s, mat):
        if mat not in s.slots:
            s.slots.append(mat)
        return s.slots.index(mat)

    def tn(s, mat):
        k = s.r.random()
        lo, hi = (.72, .98) if k < .82 else ((.55, .7) if k < .92 else (.96, 1.0))
        return s.u(lo, hi) if mat in (ASH, TRM, FLG, "Cobble", "StoneRubble") else s.u(.78, .94)

    def add(s, V, F, mat, M=None, out=None, off=None, along=None, tint=None, g=0.0, b=0.0, uvs=None, solid=True):
        """out: 面の表向き (ベクトル or 面ごとの配列)。省略時は凸立体とみなし重心から外向き"""
        V = [Vector(p) for p in V]
        W = [(s.T @ (M @ p if M else p)) for p in V]
        if off is None:
            off = (s.u(0, 1), int(s.r.integers(0, 8)) / 8 if mat == ASH else s.u(0, 1))
        t, mi, base = TILE[mat], s.slot(mat), len(s.v)
        s.v += W
        tn = s.tn(mat) if tint is None else tint
        s.tint += [tn] * len(V)
        s.g += [g] * len(V)
        s.b += [b] * len(V)
        cen = sum(W, Vector()) / len(W)
        ax = {"X": 0, "Y": 1, "Z": 2}.get(along)
        for i, f in enumerate(F):
            f = list(f)
            n, nl = newell([W[k] for k in f]), newell([V[k] for k in f])
            if n.length < 1e-12:
                continue
            o = (out[i] if isinstance(out, list) else out)
            if o is not None:
                o = s.T.to_3x3() @ Vector(o)
            elif solid:
                o = sum((W[k] for k in f), Vector()) / len(f) - cen
            uv = list(uvs[i]) if uvs else None
            if o is not None and n.dot(o) < 0:
                f.reverse()
                nl = -nl
                if uv:
                    uv.reverse()
            if uv is None:
                a = [abs(c) for c in nl]
                k = a.index(max(a))
                if ax is None:
                    iu, iv = [(1, 2), (0, 2), (0, 1)][k]
                else:
                    rest = [q for q in range(3) if q != ax]
                    iu, iv = (ax, rest[0] if k == rest[1] else rest[1]) if k != ax else rest
                sg = 1.0 if (k == 1 and nl[1] < 0) or (k == 0 and nl[0] > 0) or k == 2 else -1.0
                uv = [(sg * V[q][iu] / t + off[0], V[q][iv] / t + off[1]) for q in f]
            s.f.append([base + k for k in f])
            s.uv.append(uv)
            s.mi.append(mi)

    # -------- 衝突・情報
    def hull(s, pts):
        s.hulls.append([s.T @ Vector(p) for p in pts])

    def hbox(s, lo, hi):
        s.hull([(x, y, z) for x in (lo[0], hi[0]) for y in (lo[1], hi[1]) for z in (lo[2], hi[2])])

    def hook(s, *p):
        s.hooks.append(s.T @ Vector(p))

    def pch(s, *p):
        s.perch.append(s.T @ Vector(p))

    # -------- 基本立体
    def box(s, lo, hi, mat, M=None, bev=0.0, skip="", **k):
        """bev>0 で全稜を面取り。skip は見えない面 ('x'=-X 'X'=+X ...)"""
        x0, y0, z0 = lo
        x1, y1, z1 = hi
        if bev <= 0:
            V = [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]
            fs = {"z": (0, 3, 2, 1), "Z": (4, 5, 6, 7), "y": (0, 1, 5, 4), "X": (1, 2, 6, 5), "Y": (2, 3, 7, 6), "x": (3, 0, 4, 7)}
            return s.add(V, [f for q, f in fs.items() if q not in skip], mat, M, **k)
        V, idx = [], {}
        for ix, x in enumerate((x0, x1)):
            for iy, y in enumerate((y0, y1)):
                for iz, z in enumerate((z0, z1)):
                    sx, sy, sz = (1 - 2 * ix), (1 - 2 * iy), (1 - 2 * iz)
                    for a in range(3):      # a 軸の面に乗る頂点
                        p = [x + sx * bev, y + sy * bev, z + sz * bev]
                        p[a] = (x, y, z)[a]
                        idx[ix, iy, iz, a] = len(V)
                        V.append(p)
        F, nm = [], ("xX", "yY", "zZ")
        for a in range(3):
            b, c = (a + 1) % 3, (a + 2) % 3
            for q in (0, 1):
                if nm[a][q] in skip:
                    continue
                r = []
                for ib, ic in ((0, 0), (1, 0), (1, 1), (0, 1)):
                    t = [0, 0, 0]
                    t[a], t[b], t[c] = q, ib, ic
                    r.append(idx[(*t, a)])
                F.append(r)
        for a in range(3):                  # 稜
            b, c = (a + 1) % 3, (a + 2) % 3
            for ib in (0, 1):
                for ic in (0, 1):
                    if nm[b][ib] in skip and nm[c][ic] in skip:
                        continue
                    r = []
                    for q, w in ((0, b), (1, b), (1, c), (0, c)):
                        t = [0, 0, 0]
                        t[a], t[b], t[c] = q, ib, ic
                        r.append(idx[(*t, w)])
                    F.append(r)
        for ix in (0, 1):
            for iy in (0, 1):
                for iz in (0, 1):
                    if sum(nm[a][q] in skip for a, q in enumerate((ix, iy, iz))) < 2:
                        F.append([idx[ix, iy, iz, a] for a in range(3)])
        s.add(V, F, mat, M, **k)

    def prism(s, poly, ta, tb, mat, axis="Y", caps=(1, 1), smoothuv=True, **k):
        """断面 poly を axis 方向 a..b へ押し出す(凹形可)。axis Y: poly=(x,z)  X: (y,z)  Z: (x,y)"""
        put = {"Y": lambda p, t: (p[0], t, p[1]), "X": lambda p, t: (t, p[0], p[1]), "Z": lambda p, t: (p[0], p[1], t)}[axis]
        n = len(poly)
        ar = sum(poly[i][0] * poly[(i + 1) % n][1] - poly[(i + 1) % n][0] * poly[i][1] for i in range(n))
        if ar < 0:
            poly = poly[::-1]
        V = [put(p, ta) for p in poly] + [put(p, tb) for p in poly]
        F, O = [], []
        for i in range(n):
            j = (i + 1) % n
            d = (poly[j][0] - poly[i][0], poly[j][1] - poly[i][1])
            F.append((i, j, n + j, n + i))
            O.append(put((d[1], -d[0]), 0))
        e = Vector(put((0, 0), 1))
        for q, f, o in ((0, range(n), -e), (1, range(n, 2 * n), e)):
            if caps[q]:
                F.append(list(f))
                O.append(o)
        s.add(V, F, mat, out=O, **k)

    def cap(s, lo, hi, c, mat=TRM, **k):
        """笠石: 上稜だけ面取り"""
        (x0, y0, z0), (x1, y1, z1) = lo, hi
        V = [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (x0, y0, z1 - c), (x1, y0, z1 - c), (x1, y1, z1 - c), (x0, y1, z1 - c),
             (x0 + c, y0 + c, z1), (x1 - c, y0 + c, z1), (x1 - c, y1 - c, z1), (x0 + c, y1 - c, z1)]
        s.add(V, [(3, 2, 1, 0), (8, 9, 10, 11)] + [(a + i, a + (i + 1) % 4, a + 4 + (i + 1) % 4, a + 4 + i) for a in (0, 4) for i in range(4)], mat, **k)

    def cyl(s, p0, p1, r, n, mat, r2=None, caps=(1, 1), a0=0.0, **k):
        p0, p1 = Vector(p0), Vector(p1)
        d = p1 - p0
        L = d.length
        d.normalize()
        e = d.orthogonal().normalized()
        h = d.cross(e)
        r2 = r if r2 is None else r2
        V = [p + (e * math.cos(a0 + TAU * i / n) + h * math.sin(a0 + TAU * i / n)) * q for p, q in ((p0, r), (p1, r2)) for i in range(n)]
        t = TILE[mat]
        o = s.u(0, 1)
        F, U = [], []
        for i in range(n):
            j = (i + 1) % n
            va, vb = TAU * i / n * r / t + o, TAU * (i + 1) / n * r / t + o
            F.append((i, j, n + j, n + i))
            U.append([(va, o), (vb, o), (vb, L / t + o), (va, L / t + o)] if mat in (COP,) else [(o, va), (o, vb), (L / t + o, vb), (L / t + o, va)])
        for q, f in ((0, range(n)), (1, range(n, 2 * n))):
            if caps[q] and (r, r2)[q] > 1e-6:
                F.append(list(f))
                U.append([((V[c] - p0).dot(e) / t, (V[c] - p0).dot(h) / t) for c in f])
        s.add(V, F, mat, uvs=U, **k)

    def disc(s, c, ax, prof, n, mat, **k):
        """低い回転体(座金・ハブ)。prof=[(高さ,半径)...] 外側へ向かって"""
        c, ax = Vector(c), Vector(ax).normalized()
        e = ax.orthogonal().normalized()
        h = ax.cross(e)
        V, F, O = [], [], []
        for hh, r in prof:
            V += [c + ax * hh + (e * math.cos(TAU * i / n) + h * math.sin(TAU * i / n)) * r for i in range(n)]
        for q in range(len(prof) - 1):
            for i in range(n):
                j = (i + 1) % n
                F.append((q * n + i, q * n + j, q * n + n + j, q * n + n + i))
                m = (V[q * n + i] + V[q * n + j] + V[q * n + n + j]) / 3 - c
                O.append((m - ax * m.dot(ax)).normalized() * .3 + ax * (1 if prof[q + 1][1] < prof[q][1] else .001))
        F.append(list(range((len(prof) - 1) * n, len(prof) * n)))
        O.append(ax)
        s.add(V, F, mat, out=O, **k)

    def band(s, path, prof, mat, stone=2.4, closed=False, caps=True, jit=.008, z=0.0, **k):
        """平面の折れ線 path=[(x,y)] に沿って断面 prof=[(張り出し, z)] を回す(蛇腹)。石 1 個ずつ別面にする。外側=進行方向の左"""
        P = [Vector((p[0], p[1])) for p in path]
        n = len(P)
        N = []
        for i in range(n):
            a = (P[i] - P[i - 1]).normalized() if (i > 0 or closed) else None
            b = (P[(i + 1) % n] - P[i]).normalized() if (i < n - 1 or closed) else None
            a, b = a or b, b or a
            na, nb = Vector((-a.y, a.x)), Vector((-b.y, b.x))
            m = na + nb
            N.append(m / max(m.dot(na), .3))
        for i in range(n if closed else n - 1):
            p, q, np_, nq = P[i], P[(i + 1) % n], N[i], N[(i + 1) % n]
            L = (q - p).length
            c = max(1, round(L / stone))
            ts = [0.0] + sorted(min(max((j + s.u(-.2, .2)) / c, .02), .98) for j in range(1, c)) + [1.0]
            d = (q - p) / max(L, 1e-9)
            o2 = Vector((-d.y, d.x, 0))
            for t0, t1 in zip(ts, ts[1:]):
                e = s.u(-jit, jit) if 0 < t0 or t1 < 1 else 0
                V = []
                for t in (t0, t1):
                    b, nn = p.lerp(q, t), np_.lerp(nq, t)
                    V += [(b.x + nn.x * (h + (e if h > .02 else 0)), b.y + nn.y * (h + (e if h > .02 else 0)), w + z) for h, w in prof]
                m = len(prof)
                F = [(j, j + 1, m + j + 1, m + j) for j in range(m - 1)]
                O = []
                for j in range(m - 1):
                    dh, dw = prof[j + 1][0] - prof[j][0], prof[j + 1][1] - prof[j][1]
                    O.append(o2 * dw + Vector((0, 0, -dh)))     # prof は下から上へ
                if caps and not closed and ((i == 0 and t0 == 0) or (i == n - 2 and t1 == 1)):
                    if i == 0 and t0 == 0:
                        F.append(list(range(m)))
                        O.append((-d.x, -d.y, 0))
                    if i == n - 2 and t1 == 1:
                        F.append(list(range(m, 2 * m)))
                        O.append((d.x, d.y, 0))
                s.add(V, F, mat, out=O, along="Y" if abs(d.y) > .5 else "X", **k)

    def rows(s, outline, z0, z1, mat, rh=(1.25, 1.75), closed=False, dev=.03, j=.035, c=.05, skipseg=(), **k):
        """石 1 段ずつの塔・控え壁。outline(z) は外側=進行方向左の折れ線"""
        z = z0
        hs = []
        while z < z1 - 1e-6:
            h = s.u(*rh)
            if z1 - z - h < rh[0] * .6:
                h = z1 - z
            hs.append((z, z + h))
            z += h
        for za, zb in hs:
            d = s.u(-.4, 1) * dev
            cc = min(c, (zb - za) * .2)
            V = []
            for zz, o in ((za, -j), (za + cc, d), (zb - cc, d + s.u(-.3, .3) * dev), (zb, -j)):
                P = [Vector(p) for p in outline(zz)]
                n = len(P)
                for i in range(n):
                    a = (P[i] - P[i - 1]).normalized() if (i > 0 or closed) else None
                    b = (P[(i + 1) % n] - P[i]).normalized() if (i < n - 1 or closed) else None
                    a, b = a or b, b or a
                    na, nb = Vector((-a.y, a.x)), Vector((-b.y, b.x))
                    m = na + nb
                    m = m / max(m.dot(na), .3)
                    q = P[i] + m * o
                    V.append((q.x, q.y, zz))
            F, O = [], []
            for q in range(3):
                for i in range(n if closed else n - 1):
                    if i in skipseg:
                        continue
                    e = (i + 1) % n
                    F.append((q * n + i, q * n + e, q * n + n + e, q * n + n + i))
                    dd = Vector(V[n + e]) - Vector(V[n + i])
                    O.append((-dd.y, dd.x, 0))
            s.add(V, F, mat, out=O, **k)


def newell(p):
    n = Vector((0, 0, 0))
    for i in range(len(p)):
        a, b = p[i], p[(i + 1) % len(p)]
        n += Vector(((a.y - b.y) * (a.z + b.z), (a.z - b.z) * (a.x + b.x), (a.x - b.x) * (a.y + b.y)))
    return n


# ------------------------------------------------------------------ 壁面の部品 (表=-X)
def panel(m, y0, y1, z0, z1, xf, d=0.0, c=.045, mat=ASH, ycuts=(), step=(3.6, 2.6), ero=.25, **k):
    """切石数個分の面。縁は xf+.045 に固定、表は d だけ出る"""
    def cuts(a, b, extra, st):
        L = [a] + sorted(q for q in extra if a + .12 < q < b - .12) + [b]
        o = [a]
        for p, q in zip(L, L[1:]):
            n = max(1, math.ceil((q - p) / st - 1e-6))
            o += [p + (q - p) * i / n for i in range(1, n + 1)]
        return o
    cy, cz = min(c, (y1 - y0) * .2), min(c, (z1 - z0) * .2)
    ys, zs = cuts(y0 + cy, y1 - cy, ycuts, step[0]), cuts(z0 + cz, z1 - cz, (), step[1])
    ny, nz = len(ys), len(zs)
    V = [[xf(z) - d, y, z] for z in zs for y in ys]
    for i, sy, sz in ((0, 1, 1), (ny - 1, -1, 1), ((nz - 1) * ny, 1, -1), (nz * ny - 1, -1, -1)):
        if m.r.random() < ero:                       # 欠けた角
            e = m.u(.04, .15) * min(1, (z1 - z0))
            V[i][1] += sy * e
            V[i][2] += sz * e * .7
        else:
            V[i][1] += m.u(-.015, .02) * sy
            V[i][2] += m.u(-.015, .02) * sz
    R = len(V)
    V += [(xf(z) + .045, y, z) for z, y in ((z0, y0), (z0, y1), (z1, y1), (z1, y0))]
    F = [(j * ny + i, j * ny + i + 1, j * ny + ny + i + 1, j * ny + ny + i) for j in range(nz - 1) for i in range(ny - 1)]
    F.append([R, R + 1] + [i for i in range(ny - 1, -1, -1)])
    F.append([R + 2, R + 3] + [(nz - 1) * ny + i for i in range(ny)])
    F.append([R + 1, R + 2] + [j * ny + ny - 1 for j in range(nz - 1, -1, -1)])
    F.append([R + 3, R] + [j * ny for j in range(nz)])
    m.add(V, F, mat, out=OUTW, **k)


def field(m, y0, y1, z0, z1, xf, holes=(), mat=ASH, w=(2.6, 6.2), rh=(1.0, 1.5, 1.5, .5, 1.5, 2.0), dev=1.0, ycuts=(), hull=None, **k):
    """矩形の壁面を石群に割り付ける。holes=(ya,yb,za,zb) は空ける矩形"""
    zl = sorted({z0, z1, *[min(max(q, z0), z1) for h in holes for q in h[2:4]]})
    for a, b in zip(zl, zl[1:]):
        z = a
        while z < b - 1e-6:
            h = float(m.r.choice(rh))
            if (z * 2) % 1 > 1e-6:                   # 段をテクスチャの 0.5m 目に戻す
                h = max(.3, math.ceil(z * 2) / 2 - z)
            if b - z - h < .45:
                h = b - z
            iv = [(y0, y1)]
            for ha, hb, za, zb in holes:
                if za < z + h / 2 < zb:
                    iv = [q for p in iv for q in ((p[0], min(p[1], ha)), (max(p[0], hb), p[1])) if q[1] - q[0] > .02]
            for ya, yb in iv:
                n = max(1, round((yb - ya) / m.u(*w)))
                cs = [ya] + [ya + (yb - ya) * (i + m.u(-.28, .28)) / n for i in range(1, n)] + [yb]
                for p, q in zip(cs, cs[1:]):
                    kk = m.r.random()
                    d = 0.0 if kk < .45 else (m.u(.012, .05) if kk < .9 else m.u(-.03, -.01))
                    act = [c for s in m.streaks if s[1] > z for c in (s[0] - 1.6 * s[2], s[0] - .5 * s[2], s[0] + .5 * s[2], s[0] + 1.6 * s[2])
                           if s[1] - s[3] < z + h]
                    panel(m, p, q, z, z + h, xf, d * dev, mat=mat, ycuts=act, **k)
                m.add([(xf(z) + .075, ya, z), (xf(z) + .075, yb, z), (xf(z + h) + .075, yb, z + h), (xf(z + h) + .075, ya, z + h)],
                      [(0, 1, 2, 3)], mat, out=OUTW, tint=.55, g=.8)
            z += h


def stone4(m, i0, i1, o1, o0, xf, d, rd, cen, mat=TRM, c=.045, reveal=True, **k):
    """迫石・抱き石。i=内側の 2 点, o=外側の 2 点 (y,z)。内側の小口を rd まで奥へ延ばす"""
    P = [Vector(p) for p in (i0, i1, o1, o0)]
    g = sum(P, Vector((0, 0))) / 4
    Q = [p + (g - p).normalized() * min(c * 1.5, (g - p).length * .3) for p in P]
    V = [(xf(p.y) + .04, p.x, p.y) for p in P] + [(xf(p.y) - d, p.x, p.y) for p in Q]
    F, O = [(4, 5, 6, 7), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7)], [OUTW] * 4
    e = P[1] - P[0]
    nn = Vector((-e.y, e.x))
    if nn.dot(Vector(cen) - P[0]) < 0:
        nn = -nn
    o = (0, nn.x, nn.y)
    V += [(xf(p.y) - d + c, p.x, p.y) for p in P[:2]] + [(xf(p.y) + rd, p.x, p.y) for p in P[:2]]
    F += [(4, 5, 9, 8)] + ([(8, 9, 11, 10)] if reveal else [])
    O += [(-1, o[1], o[2])] + ([o] if reveal else [])
    m.add(V, F, mat, out=O, **k)


def surround(m, yc, r, zbot, zspr, w, rd, xf, n, proj=.05, jamb=1.0, key=1.3, full=False, **k):
    """抱き石 + 迫石の枠。full=True は円窓"""
    cen = (yc, zspr)
    if not full and zspr - zbot > .1:
        nj = max(1, round((zspr - zbot) / jamb))
        for sg in (-1, 1):
            for i in range(nj):
                a, b = zbot + (zspr - zbot) * i / nj, zbot + (zspr - zbot) * (i + 1) / nj
                ww = w * (1.22 if i % 2 else .86)
                stone4(m, (yc + sg * r, a), (yc + sg * r, b), (yc + sg * (r + ww), b), (yc + sg * (r + ww), a), xf,
                       proj + m.u(-.015, .02), rd, (yc, (a + b) / 2), **k)
    A = TAU if full else math.pi
    for i in range(n):
        a, b = A * i / n, A * (i + 1) / n
        kk = key if (not full and i == n // 2) else 1.0
        ww = w * kk * (1.0 if i % 2 else 1.1)
        f = lambda t, q: (yc + q * math.cos(t), zspr + q * math.sin(t))
        stone4(m, f(a, r), f(b, r), f(b, r + ww), f(a, r + ww), xf, proj * (2.2 if kk > 1 else 1) + m.u(-.012, .022), rd, cen, **k)


def spandrel(m, yc, r, zc, ya, yb, za, zb, xf, n, full=False, mat=ASH, hull=0, rd=1.0, hr=None, **k):
    """円弧と外枠矩形の間を放射状に埋める"""
    A0, A1 = (0, TAU) if full else (0, math.pi)
    ang = {A0 + (A1 - A0) * i / n for i in range(n + 1)}
    for y, z in ((ya, zb), (yb, zb)) + (((ya, za), (yb, za)) if full else ()):
        ang.add(math.atan2(z - zc, y - yc) % TAU)
    ang = sorted(ang)

    def rim(t):
        c, s_ = math.cos(t), math.sin(t)
        q = min([(yb - yc) / c if c > 1e-9 else 1e9, (ya - yc) / c if c < -1e-9 else 1e9,
                 (zb - zc) / s_ if s_ > 1e-9 else 1e9, (za - zc) / s_ if s_ < -1e-9 and full else 1e9])
        return yc + c * q, zc + s_ * q
    P = [(yc + r * math.cos(t), zc + r * math.sin(t)) for t in ang] + [rim(t) for t in ang]
    q = len(ang)
    m.add([(xf(z), y, z) for y, z in P], [(i, i + 1, q + i + 1, q + i) for i in range(q - 1)], mat, out=OUTW, **k)
    # 外周の小口: 隣の石群の縁(奥まった目地)との隙間を塞ぐ
    m.add([(xf(z) + dx, y, z) for dx in (0, .12) for y, z in P[q:]], [(i, i + 1, q + i + 1, q + i) for i in range(q - 1)], mat,
          out=[(0, (P[q + i][0] + P[q + i + 1][0]) / 2 - yc, (P[q + i][1] + P[q + i + 1][1]) / 2 - zc) for i in range(q - 1)], g=.5)
    if hull < 0:                                      # 小さな開口: まぐさ 1 個で代用
        m.hull([(xf(z) + dx, y, z) for z in (zc + (hr or r) * .70, zb) for y in (ya, yb) for dx in (-.02, rd)])
    elif hull:
        ta = [A0 + (A1 - A0) * i / hull for i in range(hull + 1)]
        ta = sorted(set(ta) | {t for t in ang if min(abs(t - x) for x in ta) > .12})
        for a, b in zip(ta, ta[1:]):
            pp = [(yc + (hr or r) * math.cos(t), zc + (hr or r) * math.sin(t)) for t in (a, b)] + [rim(a), rim(b)]
            m.hull([(xf(z) + dx, y, z) for y, z in pp for dx in (-.02, rd)])


def arch(m, yc, r, zbot, zspr, xf, w, rd, n, rect, proj=.085, back=ASH, jamb=1.0, hull=4, full=False, bk=None, **k):
    """開口 1 つ: 枠石 + 三角壁 + 奥壁。返り値は field へ渡す穴矩形"""
    ya, yb, za, zb = rect
    surround(m, yc, r, zbot, zspr, w, rd, xf, n, proj, jamb, full=full)
    spandrel(m, yc, r + w * .55, zspr, ya, yb, za if full else zspr, zb, xf, n if n < 14 else n // 2 * 2, full, hull=hull, rd=rd, hr=r)
    if back and hull:                                        # 奥壁の当たり
        m.hull([(x, y, z) for z in (zspr - r if full else zbot, zspr + r) for y in (yc - r, yc + r) for x in (xf(z) + rd - .02, xf(z) + rd + 1.0)])
    if not full:                                             # 敷居の上面
        x = xf(zbot)
        m.add([(q, y, zbot + .004) for q, y in ((x + .02, yc - r - .06), (x + rd + .12, yc - r - .06), (x + rd + .12, yc + r + .06), (x + .02, yc + r + .06))], [(0, 1, 2, 3)], TRM, out=(0, 0, 1), g=.35, b=.15)
    if back:
        kw = dict(w=(1.4, 3.6), dev=.6)
        kw.update(bk or {})
        field(m, yc - r - .02, yc + r + .02, (zspr - r if full else zbot) - .02, zspr + r + .02, lambda z: xf(z) + rd - .045, mat=back, **kw)
    return [(ya, yb, za, zb)] if full else [(ya, yb, zspr, zb), (yc - r - w * .8, yc + r + w * .8, zbot, zspr)]


# ------------------------------------------------------------------ 金物
def ladder(m, x, y, z0, z1, xwall, w=.42, pitch=.34, ghost=False):
    """ghost: 形は作らず、場所だけを climb に残す。掴めるはしごは gen_city.py が SM_Ladder_3m で壁に沿わせて置く"""
    if ghost:
        m.climb.append((m.T @ Vector((x - .06, y - w / 2, z0)), m.T @ Vector((x + .06, y + w / 2, z1))))
        return
    for sg in (-1, 1):
        m.box((x - .03, y + sg * w / 2 - .008, z0), (x + .03, y + sg * w / 2 + .008, z1), IRN, skip="z")
    n = int((z1 - z0) / pitch)
    for i in range(1, n):
        z = z0 + i * pitch
        m.cyl((x, y - w / 2, z), (x, y + w / 2, z), .013, 4, IRN, caps=(0, 0), a0=.785)
    z = z0 + 1.2
    while z < z1:
        for sg in (-1, 1):
            m.box((x + .02, y + sg * w / 2 - .02, z), (xwall(z) + .06, y + sg * w / 2 + .02, z + .05), IRN, skip="xX")
        z += 3.4
    m.climb.append((m.T @ Vector((x - .06, y - w / 2, z0)), m.T @ Vector((x + .06, y + w / 2, z1))))


def tieplate(m, y, z, x, kind=0, r=.42):
    x -= .045                                           # 出の大きい石に埋もれない位置
    m.disc((x + .03, y, z), OUTW, [(0, r), (.08, r * .96)], 12, IRN) if kind == 0 else None
    if kind == 1:                                     # X 形の控え金物
        for a in (.7, -.7):
            M = Matrix.Translation((x, y, z)) @ Matrix.Rotation(a, 4, "X")
            m.box((-.05, -.09, -1.0), (.06, .09, 1.0), IRN, M, bev=.012, skip="X")
    m.disc((x - .04, y, z), OUTW, [(0, .15), (.05, .13), (.15, .07)], 6, IRN)


def spout(m, y, z, xf, L=.95, w=.46):
    """石の吐水口。先端に銅の舌"""
    x = xf(z)
    m.box((x - L * .55, y - w / 2 - .12, z - .42), (x + .1, y + w / 2 + .12, z), TRM, bev=.04, skip="X", b=.4)
    for sg in (-1, 1):
        a, b = sorted((sg * w / 2, sg * (w / 2 - .12)))
        m.prism([(x + .1, z), (x - L, z - .04), (x - L, z + .16), (x + .1, z + .3)], y + a, y + b, TRM, b=.5)
    m.prism([(x + .1, z - .2), (x - L, z - .16), (x - L, z), (x + .1, z + .02)], y - w / 2 + .1, y + w / 2 - .1, TRM, b=.9)
    m.prism([(x - L + .2, z + .015), (x - L - .2, z - .03), (x - L - .26, z - .14), (x - L - .22, z - .14), (x - L - .18, z - .05), (x - L + .2, z)],
            y - w / 2 + .11, y + w / 2 - .11, COP)
    m.hbox((x - L, y - w / 2 - .06, z - .4), (x + .1, y + w / 2 + .06, z + .2))
    m.hook(x - L * .8, y, z - .1)


def lantern(m, x, y, z, xw_):
    """壁付き腕木の灯り。x=灯心"""
    m.box((xw_ - .085, y - .07, z + .15), (xw_ + .04, y + .07, z + .75), IRN)
    m.box((x - .06, y - .018, z + .55), (xw_, y + .018, z + .60), IRN)
    m.box((-.02, -.015, 0), (.02, .015, .52), IRN, Matrix.Translation((xw_ - .02, y, z + .2)) @ Matrix.Rotation(-math.radians(48), 4, "Y"))
    m.cyl((x, y, z + .41), (x, y, z + .55), .02, 4, IRN, caps=(0, 0))
    m.cyl((x, y, z + .26), (x, y, z + .42), .21, 6, COP, r2=.05, caps=(1, 1))
    m.cyl((x, y, z - .06), (x, y, z + .27), .105, 6, LAN, r2=.145, caps=(0, 0), tint=1)
    m.cyl((x, y, z - .10), (x, y, z - .05), .10, 6, COP, r2=.125)
    for i in range(3):
        a = TAU * i / 3
        c, s_ = math.cos(a), math.sin(a)
        m.cyl((x + .112 * c, y + .112 * s_, z - .06), (x + .152 * c, y + .152 * s_, z + .27), .012, 3, IRN, caps=(0, 0))


def rivet(m, x, y, z, r=.045, h=.035):
    V = [(x - h, y, z)] + [(x + .005, y + r * math.cos(TAU * i / 5), z + r * math.sin(TAU * i / 5)) for i in range(5)]
    m.add(V, [(0, 1 + i, 1 + (i + 1) % 5) for i in range(5)], IRN, out=OUTW)


def irondoor(m, y, z, x, w=1.5, h=2.3, hinge=1, mat=OXI):
    """鋲打ち鉄扉 (表=-X)。奥壁 x から手前へ組む"""
    for a, b, c, d in ((-w / 2 - .12, -w / 2, 0, h + .12), (w / 2, w / 2 + .12, 0, h + .12), (-w / 2, w / 2, h, h + .12)):
        m.box((x - .14, y + a, z + c), (x + .06, y + b, z + d), IRN, skip="X")
    m.box((x - .07, y - w / 2, z + .02), (x + .05, y + w / 2, z + h), mat, skip="X", g=.35)
    for q in (.16, .52, .88):
        m.box((x - .095, y - w / 2 + .03, z + h * q - .05), (x - .06, y + w / 2 - .03, z + h * q + .05), IRN, skip="X")
    for sg in (-1, 1):
        m.box((x - .09, y + sg * (w / 2 - .09) - .04, z + .05), (x - .06, y + sg * (w / 2 - .09) + .04, z + h - .04), mat, skip="X")
    yy = y - hinge * (w / 2 - .22)
    m.cyl((x - .16, yy, z + 1.02), (x - .06, yy, z + 1.02), .03, 6, IRN, caps=(1, 0))
    m.box((x - .17, yy - .02, z + .98), (x - .14, yy + hinge * .2, z + 1.05), IRN)


def grille(m, y, z0, z1, r, x, lit=None, zc=None, n=5):
    """アーチ開口の鉄格子。lit で奥に灯り"""
    zc = z1 - r if zc is None else zc
    for i in range(n):
        yy = y - r + 2 * r * (i + 1) / (n + 1)
        t = zc + math.sqrt(max(r * r - (yy - y) ** 2, 0))
        b = z0 if z0 is not None else zc - math.sqrt(max(r * r - (yy - y) ** 2, 0))
        m.cyl((x, yy, b - .03), (x, yy, t + .03), .03, 4, IRN, caps=(0, 0), a0=.785)
    lo = z0 if z0 is not None else zc - r
    for q in (.3, .72):
        zz = lo + (z1 - lo) * q
        hw = r if zz < zc and z0 is not None else math.sqrt(max(r * r - (zz - zc) ** 2, 0))
        m.box((x - .012, y - hw - .03, zz - .035), (x + .045, y + hw + .03, zz + .035), IRN)
    if lit:
        m.add([(x + .22, y - r, lo), (x + .22, y + r, lo), (x + .22, y + r, z1), (x + .22, y - r, z1)], [(0, 1, 2, 3)], lit, out=OUTW, tint=1,
              uvs=[[(0, 0), (1, 0), (1, 1), (0, 1)]])


def valveset(m, y, z, x):
    """銅管と手回し弁"""
    for sg, r in ((-.55, .11), (.5, .08)):
        m.cyl((x - .24, y + sg, z), (x - .24, y + sg, z + 2.9), r, 8, COP, caps=(0, 0))
        for q in (.5, 1.9):
            m.cyl((x - .24, y + sg, z + q), (x - .24, y + sg, z + q + .09), r + .05, 8, IRN)
    m.cyl((x - .24, y - .5, z + 1.15), (x - .24, y + .45, z + 1.15), .09, 8, COP, caps=(0, 0))
    m.cyl((x - .24, y, z + 1.15), (x - .62, y, z + 1.15), .035, 6, IRN)
    c = Vector((x - .58, y, z + 1.15))
    n = 10
    P = [c + Vector((0, math.cos(TAU * i / n), math.sin(TAU * i / n))) * .32 for i in range(n)]
    for i in range(n):
        m.cyl(P[i], P[(i + 1) % n], .022, 4, OXI, caps=(0, 0))
    for i in (0, 3, 5, 8):
        m.cyl(c, P[i], .016, 4, OXI, caps=(0, 0))


# ------------------------------------------------------------------ 仕上げ
def finalize(m, name, neigh=(), ao=2.4, ground=0.0, damp=9.0, damp_amt=.95, rays=28, floor_ao=.12, base_g=.10, use_ground=False):
    me = bpy.data.meshes.new(name)
    me.from_pydata([tuple(p) for p in m.v], [], m.f)
    for q in m.slots:
        me.materials.append(pv_mat("MI_" + q))
    me.polygons.foreach_set("material_index", m.mi)
    me.uv_layers.new(name="UVMap").uv.foreach_set("vector", np.array([c for f in m.uv for p in f for c in p], dtype=np.float32))
    co = np.array([tuple(p) for p in m.v])
    lay = me.color_attributes.new("Col", "BYTE_COLOR", "POINT")
    me.update()
    ob = link(bpy.data.objects.new(name, me))
    no = np.empty(len(co) * 3)
    me.vertices.foreach_get("normal", no)
    no = no.reshape(-1, 3)
    n1 = np.array([noise.noise((p[0] * .3, p[1] * .33 + 7, p[2] * .24)) for p in co]) * .5 + .5
    n2 = np.array([noise.noise((p[0] * .8 + 31, p[1] * 1.1, p[2] * .5)) for p in co]) * .5 + .5
    G, B = np.array(m.g), np.array(m.b)
    fing = np.array([noise.noise((p[0] * .1, p[1] * .42 + 3, p[2] * .05)) for p in co]) * .5 + .5
    fing2 = np.array([noise.noise((p[0] * .1, p[1] * 1.3 + 9, p[2] * .06)) for p in co]) * .5 + .5
    low = np.exp(-np.maximum(co[:, 2] - ground, 0) / (damp * (.35 + 1.5 * np.clip(fing, .1, .9))))
    up = np.clip(no[:, 2], 0, 1)
    B = B + damp_amt * low * np.clip(.35 + 1.3 * (n1 - .35), 0, 1.2) + .30 * up * np.clip(n2 * 2 - .7, 0, 1)
    G = G + base_g + .55 * low * (.4 + n2) + .55 * np.clip(n1 - .45, 0, 1)
    tint = np.clip(np.array(m.tint) + .34 * (n1 - .5) * (np.array(m.tint) < .995), .3, 1)
    for y, z, w, L, sb, sg in m.streaks + m.drips:
        t = (z - co[:, 2]) / L
        ok = (t > -.01) & (t < 1) & (np.abs(co[:, 1] - y) < w * 6)
        if not ok.any():
            continue
        tt = np.clip(t[ok], 0, 1)
        yy = co[ok, 1] - y - .35 * w * np.sin(co[ok, 2] * .55 + y)
        k = 1.0 if w < .9 else .55 + .9 * fing2[ok]          # 太い帯は縦の細筋に割る
        a = np.clip(1.25 * np.exp(-(np.abs(yy) / (w * (.75 + .9 * tt))) ** 2.6), 0, 1) * (1 - tt) ** .55 * (.72 + .56 * n2[ok]) * k * np.clip(1 - up[ok] * .5, 0, 1)
        B[ok] = np.maximum(B[ok], sb * a)
        G[ok] = np.maximum(G[ok], sg * a)
    ex = []
    for d in neigh:
        e = bpy.data.objects.new("_n", me)
        e.location = d
        link(e)
        ex.append(e)
    bpy.context.view_layer.update()
    vertex_ao(ob, ao, rays, use_ground, ex, floor_ao, tint=tint)
    for e in ex:
        bpy.data.objects.remove(e)
    a = np.empty(len(co) * 4)
    lay = me.color_attributes["Col"]
    lay.data.foreach_get("color", a)
    a = a.reshape(-1, 4)
    a[:, 1], a[:, 2] = np.clip(G, 0, 1), np.clip(B, 0, 1)
    lay.data.foreach_set("color", a.ravel())
    smooth(ob, 40)
    ob["tw"] = 1
    return ob


def pv_mat(slot):
    """プレビュー用: tex_mat に G/B/A の効き(エンジンの M_Surface 想定)を足す"""
    m = bpy.data.materials.get(slot)
    if m:
        return m
    import json
    s = slot[3:]
    tints = json.loads((DATA / "tints.json").read_text()) if (DATA / "tints.json").exists() else {}
    if s == "GlassLit":
        return flat_mat(slot, (1.0, .52, .18), .4, emit=2.5)
    if s == "Lantern":
        return flat_mat(slot, (1.0, .60, .25), .4, emit=9)
    if s == "GlassWindow":
        return flat_mat(slot, (.02, .025, .03), .12)
    if s == "Water":
        return flat_mat(slot, (.02, .045, .04), .05)
    t = s.split("_")[0]
    has = find_tex(f"T_{t}_BC") is not None
    tint = tints.get(slot, (1, 1, 1))
    if not has:
        tint = tuple(a * b for a, b in zip(tint, FALL.get(t, (.5, .5, .5))))
    m = tex_mat(slot, t, tint)
    nt = m.node_tree
    p = next(n for n in nt.nodes if n.type == "BSDF_PRINCIPLED")
    if not has:
        p.inputs["Metallic"].default_value = .8 if t in ("IronForged",) else 0
        p.inputs["Roughness"].default_value = .55 if t == "IronForged" else .75
    g = G.__new__(G)
    g.mat, g.t = m, nt
    a = g.node("ShaderNodeVertexColor", layer_name="Col")
    sp = g.node("ShaderNodeSeparateColor")
    g.put(sp.inputs[0], a.outputs[0])
    src = p.inputs["Base Color"].links[0].from_socket if p.inputs["Base Color"].links else (*tint, 1)
    lum = g.node("ShaderNodeRGBToBW")
    g.put(lum.inputs[0], src)
    c = g.mix(src, g.mix((0, 0, 0, 1), (1, 1, 1, 1), g.add(.52, g.mul(a.outputs[1], .56))), 1.0, "MULTIPLY")
    c = g.mix(c, g.mix(c, (.34, .30, .25, 1), 1.0, "MULTIPLY"), g.math("MULTIPLY", sp.outputs[1], .9, clamp=True))
    bb = g.ramp(g.sub(sp.outputs[2], g.mul(lum.outputs[0], .45)), .06, .62)
    c = g.mix(c, g.mix(c, (.30, .42, .13, 1), 1.0, "MULTIPLY") if t in ("CopperPatina", "IronForged") else g.mix((.034, .052, .016, 1), c, .30), g.mul(bb, .88))
    g.put(p.inputs["Base Color"], c)
    if p.inputs["Roughness"].links:
        g.put(p.inputs["Roughness"], g.lerp(p.inputs["Roughness"].links[0].from_socket, .34, g.mul(bb, .55)))
    return m


# ------------------------------------------------------------------ 大堰本体
BAT = .016                      # 転び(勾配) 92m で 1.47m
ZG = {22: -3.2, 45: -3.0, 70: -2.6}    # 回廊の外縁 x
RIB_Y, SEAM = 8.2, 9.84
RIBP = [(-8, 3, 1.55), (3, 22, 1.15), (22, 45, .95), (45, 70, .80), (70, 90.5, .62)]


def xw(z):
    return BAT * max(z, 0)


def ribp(z):
    return next((p for a, b, p in RIBP if a <= z < b), .62)


def ribs(m, tiers=RIBP):
    for i, (a, b, p) in enumerate(tiers):
        c = .10
        R = lambda z, p=p: [(xw(z) + .05, RIB_Y), (xw(z) - p + c, RIB_Y), (xw(z) - p, RIB_Y + c), (xw(z) - p, SEAM), (xw(z) - p + .36, SEAM)]
        L = lambda z, R=R: [(x, -y) for x, y in reversed(R(z))]
        for f in (R, L):
            m.rows(f, a, b, TRM, rh=(1.4, 2.2), dev=.045, b=.08 if i < 2 else 0)
        for sg in (-1, 1):
            ya, yb = sorted((sg * (SEAM - .06), sg * 10))
            m.add([(xw(z) - p + .34, y, z) for z, y in ((a, ya), (a, yb), (b, yb), (b, ya))], [(0, 1, 2, 3)], ASH, out=OUTW, tint=.55, g=.8, b=.25)
            ya, yb = sorted((sg * RIB_Y, sg * 10))
            m.hull([(x, y, z) for z in (a, b) for y in (ya, yb) for x in (xw(z) - p, xw(z) + .5)])
        # 継ぎ目の竪樋 (+Y 側だけが持つ)
        t = (a if i else 0.2, min(b, 88.2))
        q = [(xw(z) - p + .17, 10.0, z) for z in t]
        m.cyl(q[0], q[1], .105, 8, COP, caps=(1, 1), g=.2)
        z = t[0] + .6
        while z < t[1]:
            m.cyl((xw(z) - p + .17, 10, z), (xw(z) - p + .17, 10, z + .12), .14, 8, COP, tint=.7, caps=(1, 1) if z < 30 else (1, 0))
            z += 4.7
    m.band([(xw(3), y) for y in ()] or [(xw(3) + .02, RIB_Y), (xw(3) - 1.15, RIB_Y), (xw(3) - 1.15, SEAM)], [(0, 2.96), (.42, 2.98), (.42, 3.16), (.0, 3.55)], TRM, stone=1.6, b=.25)
    m.band([(xw(3) - 1.15, -SEAM), (xw(3) - 1.15, -RIB_Y), (xw(3) + .02, -RIB_Y)], [(0, 2.96), (.42, 2.98), (.42, 3.16), (.0, 3.55)], TRM, stone=1.6, b=.25)


def string(m, z, h=.42, o=.24, y0=-SEAM, y1=SEAM):
    p, x = ribp(z), xw(z)
    path = [(x - p, y0), (x - p, -RIB_Y), (x, -RIB_Y), (x, RIB_Y), (x - p, RIB_Y), (x - p, y1)]
    m.band(path, [(-.03, z), (o * .45, z + .02), (o * .55, z + h * .3), (o, z + h * .45), (o, z + h * .72), (-.03, z + h)], TRM, stone=2.1, b=.06, g=.05)
    m.hull([(x - o, -RIB_Y, z + .1), (x - o, RIB_Y, z + .1), (x, -RIB_Y, z), (x, RIB_Y, z), (x - o, -RIB_Y, z + h * .75), (x - o, RIB_Y, z + h * .75), (x, -RIB_Y, z + h), (x, RIB_Y, z + h)])
    for _ in range(9):
        y = m.u(-9.3, 9.3)
        m.drips.append((y, z + .1, m.u(.12, .5), m.u(2, 8), m.u(0, .45), m.u(.35, .85)))


def corbel(m, y0, y1, xb, xe, zs, H=3.0, **k):
    L = xb - xe
    rr = min(.42, L / 3 * .8)
    zz = [zs - H * .43, zs - H * .72, zs - H]
    P = [(xb + .15, zs), (xe, zs)]
    for i in range(3):
        x = xe + L * i / 3
        for a in (0, 30, 60, 90):
            t = math.radians(a)
            P.append((x + rr * (1 - math.cos(t)), zz[i] + rr * (1 - math.sin(t))))
    P.append((xb + .15, zs - H))
    m.prism(P, y0, y1, TRM, g=.12, **k)
    m.hull([(x, y, z) for y in (y0, y1) for x, z in ((xb, zs), (xe, zs), (xe, zz[0] + rr), (xe + rr, zz[0]), (xb, zz[2]), (xe + L * .67, zz[2] + rr * .3))])


CORB = [-5.813, -2.907, 0.0, 2.907, 5.813]


def gallery(m, zf, xo, corbels=CORB, y0=-10.0, y1=10.0, hatch=None, gap=None, vault=True, lamps=(-7.35, -2.45, 2.45), beams=(-4.36, 4.36), girder=False):
    x, p = xw(zf), ribp(zf)
    zs, xe = zf - .55, xo + .24
    ent = [(-9.67, -8.37), (8.37, 9.67)]
    ent = [e for e in ent if e[0] >= y0 and e[1] <= y1]
    for a, b in ent:
        corbel(m, a, b, xw(zs - 1.5) - ribp(zs - 1), xe, zs)
        m.hook(xe + .3, (a + b) / 2, zs - 1.25)
    for c in corbels:
        w = .35 + m.u(-.01, .01)
        corbel(m, c - w, c + w, xw(zs - 1.5), xe, zs)
        m.hook(xe + .25, c, zs - 1.25)
        ent.append((c - .35, c + .35))
    ent.sort()
    edges = [y0] + [q for e in ent for q in e] + [y1]
    xv = xe + .10
    for a, b in zip(edges[0::2], edges[1::2]):
        if b - a < .05:
            continue
        half = b - a < .5                                   # 継ぎ目の半スパン
        hb = hatch is not None and a < hatch < b
        xb = x - 1.05 if hb else x + .1
        if vault and not half:
            r, yc = (b - a) / 2, (a + b) / 2
            n = 6
            A = [(yc - r * math.cos(math.pi * i / n), zs - .12 - r + r * math.sin(math.pi * i / n)) for i in range(n + 1)]
            for i in range(n):
                (ya, za), (yb, zb) = A[i], A[i + 1]
                m.add([(xv, ya, za), (xv, yb, zb), (xv, yb, zs), (xv, ya, zs)], [(0, 1, 2, 3)], TRM, out=OUTW, off=(.3, .1))
                m.add([(xv, ya, za), (xv, yb, zb), (xb, yb, zb), (xb, ya, za)], [(0, 1, 2, 3)], TRM, out=(0, yc - (ya + yb) / 2, zs - 1.3 - (za + zb) / 2 - .2), g=.2)
                if hb:
                    m.add([(xb, ya, za), (xb, yb, zb), (xb, yb, zs), (xb, ya, zs)], [(0, 1, 2, 3)], TRM, out=(1, 0, 0))
            m.hbox((xv, a, zs - .12), (xb, b, zs))
        elif half:
            m.add([(xv, a, zs - .15), (xv, b, zs - .15), (x - p + .36, b, zs - .15), (x - p + .36, a, zs - .15)], [(0, 1, 2, 3)], TRM, out=(0, 0, -1))
            m.add([(xv, a, zs - .15), (xv, b, zs - .15), (xv, b, zs), (xv, a, zs)], [(0, 1, 2, 3)], TRM, out=OUTW)
    xq = xv + .02 if vault else x + .1
    m.add([(xo, y0, zs), (xo, y1, zs), (xq, y1, zs), (xq, y0, zs)], [(0, 1, 2, 3)], TRM, out=(0, 0, -1))
    m.band([(xo, y0), (xo, y1)], [(-.05, zs - .01), (.05, zs + .02), (.05, zs + .16), (.13, zs + .26), (.13, zs + .46), (.0, zs + .56)], TRM, stone=1.7, caps=False, b=.12, g=.08)
    # 床石
    ys = sorted({y0, y1, *([hatch - .45, hatch + .45] if hatch else [])})
    hx = x - 1.0
    for a, b in zip(ys, ys[1:]):
        hh = hatch is not None and a <= hatch <= b
        side = hatch is not None and not hh and (abs(a - hatch) < .5 or abs(b - hatch) < .5)
        n = max(1, round((b - a) / 1.9))
        xs = [xo + .30, xo + 1.75, hx if hh else x + .08]
        for i in range(n):
            ya, yb = a + (b - a) * i / n, a + (b - a) * (i + 1) / n
            for xa, xb in zip(xs, xs[1:]):
                m.add([(q, y, zf) for q, y in ((xa, ya), (xb, ya), (xb, yb), (xa, yb))], [(0, 1, 2, 3)], FLG, out=(0, 0, 1), g=.1)
        m.hbox((xo - .1, a, zs), (hx if hh else x + .5, b, zf))
        if hh:
            for lo, hi in (((hx - .06, a - .06, zf - .5), (hx + .02, b + .06, zf + .035)), ((hx, a - .07, zf - .5), (x + .02, a + .01, zf + .035)), ((hx, b - .01, zf - .5), (x + .02, b + .07, zf + .035))):
                m.box(lo, hi, IRN)
    # 胸壁と笠石
    pier = sorted([(a + b) / 2 for a, b in ent])
    hw = {q: (.36 if abs(q) > 8 else .27) for q in pier}
    ends = [y0] + pier + [y1]
    for i, q in enumerate(pier):
        h = hw[q]
        m.box((xo - .05, q - h, zf - .02), (xo + .42, q + h, zf + .98), TRM, skip="zZ", b=.05)
        m.cap((xo - .11, q - h - .06, zf + .98), (xo + .48, q + h + .06, zf + 1.13 + m.u(0, .02)), .05, b=.12)
    for i in range(len(ends) - 1):
        a = ends[i] + hw.get(ends[i], 0) - .02
        b = ends[i + 1] - hw.get(ends[i + 1], 0) + .02
        if b - a < .1:
            continue
        if gap is not None and i == gap:                     # 崩れた胸壁を鉄柵で塞いだ箇所
            for e, s_ in ((a, 1), (b, -1)):
                for h0, h1, l in ((0, .42, .62), (.42, .80, .30)):
                    ya, yb = sorted((e, e + s_ * l))
                    m.box((xo + .02, ya, zf + h0 - .02), (xo + .35, yb, zf + h1), TRM, bev=.05, skip="z")
            m.box((xo + .04, a, zf - .02), (xo + .33, b, zf + .13), TRM, bev=.04, skip="z")
            for t in (.28, .72):
                yy = a + (b - a) * t
                m.box((xo + .15, yy - .025, zf), (xo + .20, yy + .025, zf + 1.02), IRN, skip="z")
            for z in (.42, .72, 1.0):
                m.cyl((xo + .175, a, zf + z), (xo + .175, b, zf + z + m.u(-.03, .01)), .022, 5, IRN, caps=(0, 0))
            m.hbox((xo + .02, a, zf), (xo + .33, b, zf + 1.0))
            continue
        full = abs(a - y0) < .03 or abs(b - y1) < .03
        a2, b2 = (a + .02 if abs(a - y0) < .03 else a), (b - .02 if abs(b - y1) < .03 else b)
        n = max(1, round((b2 - a2) / 1.7))
        cs = [a2] + [a2 + (b2 - a2) * (j + m.u(-.2, .2)) / n for j in range(1, n)] + [b2]
        for c0, c1 in zip(cs, cs[1:]):
            m.box((xo + .02 + m.u(-.01, .012), c0, zf - .02), (xo + .36 + m.u(-.012, .01), c1, zf + .87), TRM, skip="zZyY", g=.08)
        n = max(1, round((b2 - a2) / 1.9))
        cs = [a2] + [a2 + (b2 - a2) * (j + m.u(-.15, .15)) / n for j in range(1, n)] + [b2]
        for c0, c1 in zip(cs, cs[1:]):
            t, w = m.u(-.012, .012), m.u(-.012, .012)
            m.prism([(xo - .06 + w, zf + .87), (xo - .06 + w, zf + .95 + t), (xo - .01 + w, zf + 1.0 + t), (xo + .39 + w, zf + 1.0 + t), (xo + .44 + w, zf + .95 + t), (xo + .44 + w, zf + .87)],
                    c0 + .004, c1 - .004, TRM, b=.14, g=.05)
        if not full and m.r.random() < .7:                    # 水抜きの筋
            m.drips.append(((a + b) / 2 + m.u(-.5, .5), zf - .2, .16, m.u(1.5, 3), .7, .6))
    m.hbox((xo - .05, y0, zf), (xo + .40, y1 if gap is None else y1, zf + 1.0))
    m.ledges.append(((xo + .17, y0, zf + 1.0), (xo + .17, y1, zf + 1.0)))
    for y in beams:                                          # 荷揚げ梁
        if not y0 < y < y1:
            continue
        zb = zs - .20
        for lo, hi in (((xo - 1.25, y - .10, zb - .03), (x + .1, y + .10, zb)), ((xo - 1.25, y - .10, zb - .30), (x + .1, y + .10, zb - .27)), ((xo - 1.25, y - .014, zb - .28), (x + .1, y + .014, zb - .02))):
            m.box(lo, hi, IRN, skip="X")
        m.box((xo - 1.12, y - .05, zb - .46), (xo - 1.02, y + .05, zb - .28), IRN)
        c = Vector((xo - 1.07, y, zb - .60))
        P = [c + Vector((0, math.sin(TAU * i / 8), math.cos(TAU * i / 8))) * .15 for i in range(8)]
        for i in range(8):
            m.cyl(P[i], P[(i + 1) % 8], .028, 4, IRN, caps=(0, 0))
        m.hbox((xo - 1.25, y - .1, zb - .3), (xo + .3, y + .1, zb))
        m.hook(*c)
    for y in lamps:
        if y0 < y < y1:
            lantern(m, xw(zf + 2.7) - .55, y, zf + 2.35, xw(zf + 2.7))
    for y in (-7.0, -3.4, 3.4, 7.0):
        if y0 < y < y1:
            m.pch((xo + .4 + x) / 2, y, zf)


def niches(m, zf, ys=(-4.9, 0, 4.9), fill=("grille", "door", "valve"), r=1.4):
    H = []
    zs = zf + 2.4
    for y, f in zip(ys, fill):
        H += arch(m, y, r, zf, zs, xw, .46, 1.05, 7, (y - 1.95, y + 1.95, zf, zf + 4.5), jamb=1.2, hull=-1)
        x = xw(zf + 1) + 1.05
        if f == "door":
            irondoor(m, y - .1, zf, x - .07)
        elif f == "lit":                                     # 番人の小部屋: 腰壁と小窓
            m.box((x - .20, y - .72, zf + 1.05), (x + .05, y + .72, zf + 2.75), TRM, bev=.035, skip="X")
            m.add([(x - .205, y + a, zf + c) for a, c in ((-.42, 1.3), (.42, 1.3), (.42, 2.5), (-.42, 2.5))], [(0, 1, 2, 3)], LIT, out=OUTW, tint=1, uvs=[[(0, 0), (1, 0), (1, 1), (0, 1)]])
            for lo, hi in (((-.02, 1.28), (.02, 2.52)), ((-.44, 1.86), (.44, 1.9)), ((-.46, 1.26), (-.41, 2.54)), ((.41, 1.26), (.46, 2.54)), ((-.46, 2.49), (.46, 2.54)), ((-.46, 1.26), (.46, 1.31))):
                m.box((x - .235, y + lo[0], zf + lo[1]), (x - .19, y + hi[0], zf + hi[1]), IRN, skip="X")
            m.box((x - .62, y - 1.3, zf - .02), (x + .05, y + 1.3, zf + .46), TRM, bev=.03, skip="Xz")
        elif f == "grille":
            m.box((x - .35, y - r, zf - .02), (x + .05, y + r, zf + .95), TRM, bev=.03, skip="Xz")
            grille(m, y, zf + .95, zs + r, r - .02, x - .30, None, zs)
        elif f == "valve":
            valveset(m, y, zf, x - .05)
        m.pch(xw(zf) + .3, y, zf)
    return H


def solids(m, y0, y1, z0, z1, holes):
    """開口を避けて壁の当たりを矩形に割る"""
    zl = sorted({z0, z1, *[min(max(q, z0), z1) for h in holes for q in h[2:4]]})
    for a, b in zip(zl, zl[1:]):
        iv = [(y0, y1)]
        for ha, hb, za, zb in holes:
            if za < (a + b) / 2 < zb:
                iv = [q for p in iv for q in ((p[0], min(p[1], ha)), (max(p[0], hb), p[1])) if q[1] - q[0] > .02]
        for ya, yb in iv:
            m.hull([(x, y, z) for z in (a, b) for y in (ya, yb) for x in (xw(z) - .025, xw(z) + 1.3)])


def unring(H, w=.46):
    return H


def weir_shell(m, back=1.25, skip=()):
    """芯の当たりと裏面・側面"""
    for a, b in ((-8, 22), (22, 45), (45, 70), (70, 92)):
        if (a, b) in skip:
            continue
        m.hull([(x, y, z) for z in (a, b) for y in (-10, 10) for x in (xw(z) + back, 6)])
    m.add([(6, y, z) for y, z in ((-10, -8), (10, -8), (10, 92), (-10, 92))], [(0, 1, 2, 3)], ASH, out=(1, 0, 0), b=.5)
    for sg in (-1, 1):
        m.add([(xw(-8) + .3, sg * 9.99, -8), (6, sg * 9.99, -8), (6, sg * 9.99, 91.9), (xw(92) + .1, sg * 9.99, 91.9)], [(0, 1, 2, 3)], ASH, out=(0, sg, 0))


def tier0(m, var, door=(-3.2, 0.0), wet=1.0):
    m.streaks += [(var["sp0"], 11.6, .34, 11.5, .95 * wet, .9), (7.0, 18.2, .3, 9, .6, .8)]
    H = arch(m, 0, 6.0, -8, 9.0, xw, 1.05, .55, 17, (-RIB_Y, RIB_Y, 0, 16.5), proj=.09, back=None, jamb=1.55, hull=8)
    bx = lambda z: xw(z) + .55 - .045
    h2 = arch(m, door[0], .85, door[1], door[1] + 1.95, bx, .34, .45, 7, (door[0] - 1.3, door[0] + 1.3, 0, 3.5), jamb=.65, hull=0, back=None)
    irondoor(m, door[0], door[1], xw(1) + .98, w=1.4, h=2.05)
    m.add([(xw(1) + .97, y, z) for y, z in ((door[0] - .9, 0), (door[0] + .9, 0), (door[0] + .9, 2.9), (door[0] - .9, 2.9))], [(0, 1, 2, 3)], TRM, out=OUTW, tint=.6)
    for i in range(2):
        m.box((xw(1) - .15 - .32 * (1 - i), door[0] - 1.25 + .1 * i, -.3), (xw(1) + .55, door[0] + 1.25 - .1 * i, .16 * (i + 1) - .0), TRM, bev=.025, skip="zX")
    cy = var["cul"]
    h3 = arch(m, cy, 1.15, -8, .9, bx, .42, 1.6, 9, (cy - 1.75, cy + 1.75, 0, 2.5), jamb=1.0, hull=0, bk=dict(tint=.4, b=.8, g=.9))
    grille(m, cy, -1.2, 2.05, 1.13, xw(1) + .8, None, .9, 6)
    m.box((xw(0) - .45, cy - 1.3, -1.6), (xw(0) + .6, cy + 1.3, -.95), TRM, bev=.05, skip="zX", b=.8)
    bh = h2 + h3
    field(m, -6.02, 6.02, -8, 15.0, bx, [(a, b, za, zb) for a, b, za, zb in bh], w=(2.0, 4.6), dev=.8)
    m.hull([(x, y, z) for z in (-8, 15.2) for y in (-6.1, 6.1) for x in (xw(z) + .53, xw(z) + 1.4)])
    field(m, -RIB_Y, RIB_Y, -8, 22, xw, [(-6.8, 6.8, -8, 9.0), (-RIB_Y, RIB_Y, 9.0, 16.5)])
    solids(m, -RIB_Y, RIB_Y, -8, 22, [(-6.0, 6.0, -8, 9), (-RIB_Y, RIB_Y, 9.0, 16.5)])
    spout(m, var["sp0"], 11.6, bx)
    for y, z in ((-7.45, 16.9), (7.45, 16.9)):
        tieplate(m, y, z, xw(z), 0)
    tieplate(m, var["sp0"] * -1.6 - 2.2, 8.2, bx(8.2), 1)
    if var.get("lad0"):
        ladder(m, xw(0) + .20, 5.35 if False else 7.27, 0.1, 22.0, lambda z: xw(z))


def seg(name, seed, var):
    m = MB(seed)
    m.drips = list(var["zones"])
    ribs(m)
    L0, L1, L2 = var["ladders"]
    var = dict(var, lad0=False)
    if L0:
        ladder(m, xw(0) - .30, 7.27, .05, 23.0, lambda z: xw(z), ghost=True)
    if L1:
        ladder(m, xw(22) - .30, 7.27, 22.0, 46.0, lambda z: xw(z), ghost=True)
    if L2:
        ladder(m, xw(45) - .30, 7.27, 45.0, 71.0, lambda z: xw(z), ghost=True)
    hy = 7.27
    # 筋の源を先に決めておく(面の割り付けがこの位置に頂点を入れる)
    m.streaks += [(0, 33.4, .30, 13, .9, .85), (0.1, 57.4, .75, 18, 1.0, .95), (var["s3"], 77.2, .28, 9, .8, .8), (var["s1"], 41, .3, 12, .45, .9), (var["s2"], 66, .35, 15, .5, .95)]
    tier0(m, var, door=var.get("door", (-3.2, 0.0)))
    gallery(m, 22, ZG[22], hatch=hy if L0 else None, gap=var["gap"][0], lamps=var["lamps"][0])
    # --- 22..45
    H = niches(m, 22, fill=var["n1"])
    A = []
    for y in (-3.9, 3.9):
        A += arch(m, y, 3.1, 30.0, 35.0, xw, 0.62, .42, 9, (y - 3.9 if y > 0 else -RIB_Y, y + 3.9 if y < 0 else RIB_Y, 30, 39.0), proj=.07, jamb=1.7, hull=4,
                  bk=dict(w=(2.0, 4.0), dev=.7))
    A = [(a, b, za, zb) for a, b, za, zb in A]
    field(m, -RIB_Y, RIB_Y, 22, 45, xw, H + A)
    solids(m, -RIB_Y, RIB_Y, 22, 45, H + A)
    string(m, 27.6)
    spout(m, 0, 33.4, xw)
    for y in (-3.9, 3.9):
        m.band([(xw(30), y - 3.35), (xw(30), y + 3.35)], [(-.02, 29.62), (.10, 29.64), (.16, 29.72), (.16, 29.95), (-.0, 30.04)], TRM, stone=1.9, b=.2)
    y, x = var["hatch"], xw(32) + .42                        # 点検口か控え金物のどちらか
    if name.endswith("_B"):
        m.box((x - .10, y - .75, 31.3), (x + .1, y + .75, 32.9), TRM, bev=.03, skip="X")
        m.box((x - .15, y - .5, 31.52), (x, y + .5, 32.66), IRN, bev=.015, skip="X", g=.5)
        for z in (31.75, 32.4):
            m.box((x - .17, y - .5, z), (x - .13, y + .5, z + .07), IRN, skip="X")
    else:
        tieplate(m, -y, 33.0, x, 1)
    for y in (-7.6, 0, 7.6):
        tieplate(m, y, 40.2, xw(40), 0, .36)
    gallery(m, 45, ZG[45], hatch=hy if L1 else None, gap=var["gap"][1], lamps=var["lamps"][1])
    # --- 45..70
    H = niches(m, 45, fill=var["n2"])
    string(m, 50.8)
    r = 1.7
    O = arch(m, 0, r, 0, 59.0, xw, 0.62, 1.0, 14, (-2.7, 2.7, 56.5, 61.5), proj=.09, hull=8, full=True, bk=dict(tint=.35, b=.7, g=.9))
    grille(m, 0, None, 60.7, r - .02, xw(59) + .45, None, 59.0, 5)
    B = patch(m, var["patch"][0])
    field(m, -RIB_Y, RIB_Y, 45, 70, xw, H + O + B)
    solids(m, -RIB_Y, RIB_Y, 45, 70, H + O)
    slit(m, var["slit"][0], 53.4)
    for y in (-3.05, 3.05):
        tieplate(m, y, 64.2, xw(64), 1)
    m.box((xw(57) - .55, -.9, 56.35), (xw(57) + .1, .9, 56.62), TRM, bev=.05, skip="X", b=.9)
    m.hook(xw(57) - .4, 0, 56.4)
    string(m, 65.0, .34, .18)
    gallery(m, 70, ZG[70], hatch=hy if L2 else None, gap=var["gap"][2], lamps=var["lamps"][2])
    # --- 70..92
    H = niches(m, 70, fill=var["n3"])
    top(m, var, H)
    weir_shell(m)
    return m


def patch(m, rects):
    """積み直しの跡: 石の色と割り付けが違う矩形"""
    for a, b, za, zb, t in rects:
        field(m, a, b, za, zb, lambda z: xw(z) - .02, tint=t, g=-.08 if t > .9 else .15, w=(1.4, 2.6), rh=(1.0, .5, 1.0))
    return [r[:4] for r in rects]


def slit(m, y, z):
    """内部通路の小さな灯り窓。壁の大きさを測る物差しになる"""
    x = xw(z + .6)
    m.box((x - .12, y - .34, z - .2), (x + .1, y + .34, z + 1.45), TRM, bev=.03, skip="X")
    m.add([(x - .125, y + a, z + c) for a, c in ((-.14, 0), (.14, 0), (.14, 1.2), (-.14, 1.2))], [(0, 1, 2, 3)], LIT, out=OUTW, tint=1, uvs=[[(0, 0), (.3, 0), (.3, 1), (0, 1)]])
    for q in (.3, .6, .9):
        m.box((x - .15, y - .17, z + q), (x - .12, y + .17, z + q + .03), IRN, skip="X")


def top(m, var, H):
    string(m, 75.8, .36, .2)
    C = patch(m, var["patch"][1])
    slit(m, var["slit"][1], 79.0)
    string(m, 86.6, .3, .14)
    for i in range(5):                                       # 水抜き孔の列
        y = -6.4 + 3.2 * i + m.u(-.25, .25)
        z = 83.6 + m.u(-.1, .1)
        x = xw(z)
        for lo, hi in (((-.32, .22), (.32, .40)), ((-.36, -.34), (.36, -.16)), ((-.34, -.16), (-.18, .22)), ((.18, -.16), (.34, .22))):
            m.box((x - .13, y + lo[0], z + lo[1]), (x + .08, y + hi[0], z + hi[1]), TRM, skip="X")
        m.add([(x - .068, y + a, z + c) for a, c in ((-.2, -.18), (.2, -.18), (.2, .24), (-.2, .24))], [(0, 1, 2, 3)], TRM, out=OUTW, tint=.3, g=1, b=.6)
        if m.r.random() < .75:
            m.drips.append((y, z - .1, m.u(.25, .7), m.u(4, 12), m.u(.2, .7), m.u(.6, 1)))
    spout(m, var["s3"], 77.2, xw, L=.7, w=.36)
    field(m, -RIB_Y, RIB_Y, 70, 90.6, xw, H + C)
    solids(m, -RIB_Y, RIB_Y, 70, 92, H)
    # 頂部の持送り蛇腹
    x = xw(90)
    n = 18
    for i in range(n):
        y = -10 + 20 * (i + .5) / n
        xb = x - ribp(89) if abs(y) > RIB_Y - .1 else x
        d = xb - (x - 1.0)
        m.prism([(xb + .1, 90.35), (xb - d + .02, 90.35), (xb - d + .02, 90.0), (xb - d * .75, 89.72), (xb - d * .25, 89.5), (xb + .1, 89.2)], y - .23, y + .23, TRM, g=.15)
    m.hook(x - .8, -5, 89.9)
    m.hook(x - .8, 5, 89.9)
    m.band([(x - .95, -10), (x - .95, 10)], [(-1.2, 90.32), (.05, 90.34), (.05, 90.62), (.16, 90.75), (.16, 91.0), (.30, 91.2), (.38, 91.42), (.38, 91.72), (.30, 91.92)], TRM, stone=1.6, caps=False, g=.06)
    m.add([(x - 1.26, -10, 91.92), (x - 1.26, 10, 91.92), (6, 10, 91.92), (6, -10, 91.92)], [(0, 1, 2, 3)], TRM, out=(0, 0, 1))
    m.hull([(q, y, z) for y in (-10, 10) for q, z in ((x - 1.3, 91.4), (x - 1.3, 91.92), (6, 91.92), (6, 90), (x, 89.4), (x - 1.0, 90.35))])
    for _ in range(8):
        m.drips.append((m.u(-9, 9), 91, m.u(.15, .5), m.u(3, 9), m.u(0, .3), m.u(.4, .9)))


VAR_A = dict(ladders=(0, 1, 0), sp0=1.0, cul=2.6, s1=-6.9, s2=5.2, s3=-1.55, gap=(None, 2, None), n1=("grille", "door", "valve"), n2=("lit", "grille", "door"), n3=("door", "lit", "grille"),
             lamps=((-7.35, 2.45), (-2.45, 7.0), (-7.35, 2.45)), hatch=-4.3, slit=(5.6, -4.6),
             patch=(((-7.0, -2.5, 60.0, 64.0, .97), (3.5, 8.2, 54.0, 57.0, .66)), ((1.5, 6.5, 78.0, 81.5, .96),)),
             zones=((-5.6, 91, 1.9, 34, .45, .95), (3.2, 69.5, 2.2, 22, .35, .9), (0, 57.4, 1.7, 30, .75, .95), (6.6, 44.3, 1.5, 24, .7, .9), (-3.0, 21, 2.0, 17, .8, .85)))
VAR_B = dict(ladders=(1, 0, 1), door=(3.1, 0.0), sp0=-1.2, cul=-2.9, s1=6.6, s2=-6.3, s3=4.65, gap=(3, None, 5), n1=("valve", "lit", "door"), n2=("door", "valve", "grille"), n3=("grille", "door", "lit"),
             lamps=((-2.45, 5.0), (-7.35, 2.45), (-2.45, 5.0)), hatch=4.6, slit=(-5.9, 1.4),
             patch=(((3.6, 7.4, 58.5, 62.0, .98),), ((-8.2, -4.0, 80.0, 82.5, .64), (-1.0, 2.5, 77.0, 79.0, .97))),
             zones=((4.8, 91, 2.4, 26, .3, .95), (-2.2, 86, 1.3, 40, .5, .9), (0, 57.4, 1.5, 16, .7, .9), (-6.0, 65, 1.8, 26, .55, .95), (2.4, 44.3, 2.4, 20, .6, .85), (5.2, 21, 1.6, 20, .85, .9)))


def gate(name, seed):
    """大水門の区画。扉は別メッシュ: 溝の中心 x=+1.9, 下端 z=24"""
    m = MB(seed)
    m.drips = []
    var = dict(VAR_A, sp0=0.6, cul=2.6, s3=1.55, slit=(0, 5.0), patch=((), ((-7.5, -3.0, 77.5, 81.0, .95),)), zones=((5.4, 91, 2.6, 30, .4, .95), (-4.6, 75, 1.9, 22, .4, .95), (-7.2, 44, 1.2, 40, .8, .95), (7.3, 44, 1.2, 40, .8, .95), (0, 22.6, 5.0, 22, .7, .8)), n3=("grille", "door", "lit"))
    m.drips += var["zones"]
    ribs(m)
    m.streaks += [(-6.4, 23, .5, 22, .95, .9), (6.4, 23, .5, 22, .95, .9), (-3.4, 18.4, .5, 17, .85, .85), (3.6, 18.4, .6, 17, .9, .85), (0, 18.4, .4, 15, .7, .8), (var["s3"], 77.2, .28, 9, .8, .8)]
    m.streaks += [(s * 7.3, 44, .3, 19, .55, .95) for s in (-1, 1)]
    tier0(m, var, wet=1.2)
    # 水叩き: 深い持送り 5 本に載る石の樋
    zl, zi, xl = 23.55, 24.0, -3.7
    for y in (-5.9, -2.95, 0, 2.95, 5.9):
        corbel(m, y - .5, y + .5, xw(19), xl + .35, 22.6, 4.3, b=.45)
        m.hook(xl + .6, y, 20.9)
    n = 6
    for i in range(n):                                       # 樋の底石
        ya, yb = -6.2 + 12.4 * i / n, -6.2 + 12.4 * (i + 1) / n
        for xa, xb in ((xl, xl + 2), (xl + 2, 1.3)):
            za, zb = [zl + (zi - zl) * (q - xl) / (1.3 - xl) for q in (xa, xb)]
            e = m.u(-.012, .012)
            m.prism([(xa, 22.6), (xb, 22.6), (xb, zb + e), (xa + (.12 if xa == xl else 0), za + e), (xa, za - .14)], ya, yb, TRM, b=.75, g=.3)
    m.prism([(xl - .06, zl - .46), (xl - .06, zl - .12), (xl + .09, zl + .035), (xl + .5, zl + .085), (xl + .5, zl), (xl + .02, zl - .46)], -6.0, 6.0, IRN, b=.4)
    m.hull([(x, y, z) for y in (-6.2, 6.2) for x, z in ((xl, 22.6), (1.3, 22.6), (1.3, zi), (xl, zl))])
    for sg in (-1, 1):                                       # 袖壁
        ya, yb = sorted((sg * 6.0, sg * 6.85))
        P = [(xl - .05, 22.4), (-3.3, 21.4), (.45, 21.4), (.45, 25.6), (-1.2, 25.35), (xl + .25, 24.75), (xl - .05, 24.45)]
        m.prism(P, ya, yb, TRM, b=.35, g=.1)
        m.prism([(xl - .15, 24.42), (xl + .20, 24.77), (-1.2, 25.36), (.2, 25.6), (.2, 25.78), (-1.25, 25.54), (xl + .12, 24.95), (xl - .15, 24.65)], ya - .07, yb + .07, TRM, b=.3)
        m.hull([(x, y, z) for y in (ya, yb) for x, z in P])
        for i in range(5):                                   # 回廊から袖壁へ上がる石段
            a, b = sorted((sg * (6.85 + .27 * i), sg * (6.85 + .27 * (i + 1))))
            h = 22 + .5 * (5 - i)
            m.box((-1.75, a, 21.9), (.36, b + 0, h), TRM, bev=.02, skip="z")
            m.hbox((-1.75, a, 21.9), (.36, b, h))
        m.pch(-2.2, sg * 9.0, 22)
    gallery(m, 22, ZG[22], corbels=[], y0=-10, y1=-6.85, vault=False, lamps=(), beams=())
    gallery(m, 22, ZG[22], corbels=[], y0=6.85, y1=10, vault=False, lamps=(), beams=())
    m.pch(-1.5, 0, 23.9)
    # --- 開口部 22..45
    hole = [(-6.0, 6.0, 24.0, 44.0)]
    field(m, -RIB_Y, RIB_Y, 22, 45, xw, hole)
    solids(m, -RIB_Y, RIB_Y, 22, 45, hole)
    X = lambda z: xw(z)
    for sg in (-1, 1):                                       # 側壁 (奥まで) と戸溝
        for i in range(5):
            za, zb = 24 + 4 * i, 28 + 4 * i
            for xa, xb in ((xw(za), 1.5), (2.3, 5.5)):
                m.add([(xa if xa > 1 else xw(za), sg * 6, za), (xb, sg * 6, za), (xb, sg * 6, zb), (xa if xa > 1 else xw(zb), sg * 6, zb)], [(0, 1, 2, 3)], ASH, out=(0, -sg, 0), b=.75, g=.6, tint=.6)
        a, b = sorted((sg * 6.0, sg * 6.45))
        for lo, hi in (((1.5, a, 24), (1.62, b, 44)), ((2.18, a, 24), (2.3, b, 44))):
            m.box(lo, hi, IRN, skip="z")
        m.box((1.5, *sorted((sg * 6.38, sg * 6.5))[:1], 24), (2.3, sorted((sg * 6.38, sg * 6.5))[1], 44), IRN, skip="z")
        m.hbox((xw(24), *sorted((sg * 6.0, sg * 8))[:1], 24), (1.5, sorted((sg * 6.0, sg * 8))[1], 44))
        m.hbox((2.3, *sorted((sg * 6.0, sg * 8))[:1], 24), (6, sorted((sg * 6.0, sg * 8))[1], 44))
        # 見付けの鋲打ち鉄枠
        for i in range(4):
            za, zb = 24 + 5 * i, 29 + 5 * i
            a, b = sorted((sg * 5.97, sg * 6.62))
            V = lambda z, d: xw(z) - d
            m.add([(V(z, d), y, z) for d in (.11, -.1) for z in (za + .01, zb - .01) for y in (a, b)],
                  [(0, 1, 3, 2), (0, 1, 5, 4), (2, 3, 7, 6), (0, 2, 6, 4), (1, 3, 7, 5)], IRN, out=[OUTW, (0, 0, -1), (0, 0, 1), (0, -1, 0), (0, 1, 0)], along="Z", g=.3)
            for j in range(9):
                z = za + .3 + (zb - za - .6) * j / 8
                for q in (a + .08, b - .08):
                    rivet(m, V(z, .11), q, z)
        for z in (28.5, 33.5, 38.5):
            tieplate(m, sg * 7.35, z, xw(z), 0, .34)
    m.add([(xw(24) + .2, -6, 24), (5.5, -6, 24), (5.5, 6, 24), (xw(24) + .2, 6, 24)], [(0, 1, 2, 3)], TRM, out=(0, 0, 1), b=.9, g=.6, tint=.6)
    m.box((1.55, -6, 23.9), (2.25, 6, 24.06), IRN, skip="z")
    m.hbox((.2, -6.5, 22.5), (6, 6.5, 24))
    for i in range(8):                                       # 奥の角落し (止水材) 8 段
        za, zb = 24 + 2.5 * i, 26.5 + 2.5 * i
        for ya, yb in ((-6, -2), (-2, 2), (2, 6)):
            panel(m, ya, yb, za, zb, lambda z: 5.5, m.u(0, .05), .07, step=(2.1, 2.6), ero=0, b=m.u(.12, .40), g=m.u(.35, .7), tint=m.u(.34, .56))
    m.add([(xw(44) - .05, -6, 44), (5.5, -6, 44), (5.5, 6, 44), (xw(44) - .05, 6, 44)], [(0, 1, 2, 3)], ASH, out=(0, 0, -1), b=.5, g=.8, tint=.5)
    m.hbox((5.4, -6.5, 24), (6, 6.5, 44))
    m.hbox((xw(44), -6.5, 44), (6, 6.5, 45))
    # まぐさ桁: 鈑桁 2 本 + 横桁。回廊 45 を受ける
    x = xw(44)
    for xa, za, zb in ((x - .42, 43.35, 44.45), (ZG[45] + .22, 43.6, 44.45)):
        m.box((xa - .015, -8.2, za), (xa + .015, 8.2, zb), IRN, along="Y")
        for z in (za - .03, zb - .02):
            m.box((xa - .17, -8.25, z), (xa + .17, 8.25, z + .035), IRN, along="Y")
        for i in range(13):
            y = -7.8 + 1.3 * i
            m.box((xa - .14, y - .012, za), (xa + .14, y + .012, zb), IRN, skip="zZ")
        m.hbox((xa - .17, -8.2, za - .03), (xa + .17, 8.2, zb))
    for i in range(7):
        y = -6.5 + 13 * i / 6
        m.box((ZG[45] + .22, y - .07, 43.95), (x - .42, y + .07, 44.18), IRN, skip="xX", along="X")
        m.hook(-1.4, y, 43.95)
    m.add([(ZG[45] + .1, -8.3, 44.42), (x, -8.3, 44.42), (x, 8.3, 44.42), (ZG[45] + .1, 8.3, 44.42)], [(0, 1, 2, 3)], IRN, out=(0, 0, -1), g=.4)
    m.hook(x - .42, 0, 43.4)
    gallery(m, 45, ZG[45], corbels=[], vault=False, lamps=(-7.35, 2.45), beams=())
    # --- 巻上げ機 45..70
    H = niches(m, 45, ys=(0,), fill=("door",))
    string(m, 50.8)
    B = arch(m, 0, 2.2, 54.0, 60.0, xw, .6, .9, 11, (-3.2, 3.2, 54, 63.0), proj=.08, jamb=1.2, hull=4, bk=dict(tint=.6, g=.5))
    field(m, -RIB_Y, RIB_Y, 45, 70, xw, H + B)
    solids(m, -RIB_Y, RIB_Y, 45, 70, H + B)
    string(m, 65.0, .34, .18)
    for sg in (-1, 1):
        y = sg * 4.75
        x = xw(55)
        m.box((x - .62, y - .13, 45.0), (x - .36, y + .13, 63.6), IRN, skip="z", along="Z")          # 歯竿
        for i in range(int((58 - 46) / .42)):
            z = 46 + i * .42
            m.box((x - .74, y - .11, z), (x - .60, y + .11, z + .19), IRN, skip="X")
        for z in (48.3, 53.0, 63.2):                          # 案内金物
            for q in (-.27, .17):
                m.box((x - .70, y + q, z), (xw(z) + .05, y + q + .10, z + .36), IRN, skip="X")
            m.box((x - .82, y - .3, z), (x - .70, y + .3, z + .36), IRN, bev=.02)
        zc = 59.6                                             # 歯車箱
        m.prism(rounded([(xw(zc) + .05, zc - 1.7), (x - .95, zc - 1.35), (x - 1.15, zc + .9), (x - .8, zc + 1.6), (xw(zc) + .05, zc + 1.9)], .25, 2), y - .95, y + .95, "SteelPaint_Oxide", g=.3)
        m.hull([(q, yy, z) for yy in (y - .95, y + .95) for q, z in ((xw(zc) + .05, zc - 1.7), (x - .95, zc - 1.35), (x - 1.15, zc + .9), (x - .8, zc + 1.6), (xw(zc) + .05, zc + 1.9))])
        for q in (-1.02, .95):
            m.box((x - 1.20, y + q, zc - .16), (xw(zc) + .1, y + q + .07, zc + .2), IRN, skip="X")
        yy = y - sg * 1.32
        cx = x - .55
        ng = 20
        pts = []
        for i in range(ng):
            for r_, da in ((1.02, -.10), (1.16, -.05), (1.16, .05), (1.02, .10)):
                a = TAU * i / ng + da
                pts.append((cx + r_ * math.cos(a), zc + r_ * math.sin(a)))
        m.prism(pts, yy - .09, yy + .09, IRN, caps=(0, 0))
        I = [(cx + .84 * math.cos(TAU * i / ng), zc + .84 * math.sin(TAU * i / ng)) for i in range(ng)]
        for s2 in (-1, 1):
            V = [(px, yy + s2 * .09, pz) for px, pz in pts] + [(px, yy + s2 * .09, pz) for px, pz in I]
            F = []
            for i in range(ng):
                j = (i + 1) % ng
                F.append((4 * i, 4 * i + 1, 4 * i + 2, 4 * i + 3, len(pts) + i))
                F.append((4 * i + 3, 4 * j, len(pts) + j, len(pts) + i))
            m.add(V, F, IRN, out=(0, s2, 0))
        m.add([(px, yy + q, pz) for q in (-.09, .09) for px, pz in I], [(i, (i + 1) % ng, ng + (i + 1) % ng, ng + i) for i in range(ng)], IRN,
              out=[(cx - (I[i][0] + I[(i + 1) % ng][0]) / 2, 0, zc - (I[i][1] + I[(i + 1) % ng][1]) / 2) for i in range(ng)])
        for i in range(3):
            M = Matrix.Translation((cx, yy, zc)) @ Matrix.Rotation(TAU * i / 6 + .2, 4, "Y")
            m.box((-.86, -.045, -.08), (.86, .045, .08), IRN, M, skip="xX")
        m.cyl((cx, y - sg * .9, zc), (cx, yy - sg * .16, zc), .16, 8, IRN)
        m.hull([(cx + 1.1 * math.cos(TAU * i / 8), yy + q, zc + 1.1 * math.sin(TAU * i / 8)) for i in range(8) for q in (-.09, .09)])
        m.hook(x - 1.1, y, zc + .6)
        m.pch(x - .5, y, zc + 1.9)
    m.cyl((xw(59) - .55, -3.4, 59.6), (xw(59) - .55, 3.4, 59.6), .09, 8, IRN, caps=(0, 0))
    m.hook(xw(59) - .55, 0, 59.5)
    gallery(m, 70, ZG[70], lamps=(-7.35, 2.45))
    H = niches(m, 70, fill=var["n3"])
    top(m, var, H)
    weir_shell(m, skip=((22, 45),))
    return m


# ------------------------------------------------------------------ 天端・巻上げ小屋・遠景
def crown(name, seed):
    """原点は壁の基準点の真上 z=92。床の上面が z=0"""
    m = MB(seed)
    m.drips = []
    x0, x1 = .18, 6.35
    m.band([(x0, -10), (x0, 10)], [(-.3, -.09), (.0, -.085), (.0, .02)], TRM, stone=1.7, caps=False)
    n = 8
    xs = [x0, 1.15, 2.35, 3.15, 4.15, 4.95, 6.3]
    for i in range(n):                                       # 床石
        ya, yb = -10 + 20 * i / n, -10 + 20 * (i + 1) / n
        for j, (a, b) in enumerate(zip(xs, xs[1:])):
            e = m.u(-.004, .004)
            m.add([(a, ya, e), (b, ya, e), (b, yb, e), (a, yb, e)], [(0, 1, 2, 3)], FLG, out=(0, 0, 1), g=.25 if 1 < j < 4 else .05, b=.15 if j in (0, 5) else 0)
    m.hull([(x, y, z) for x in (x0, x1) for y in (-10, 10) for z in (-.12, 0)])
    for xx, side in ((x0 + .04, -1), (x1 - .46, 1)):         # 胸壁 (市街側 / 海側)
        piers = [-7.5, -2.5, 2.5, 7.5]
        for q in piers:
            m.box((xx - .06, q - .34, -.02), (xx + .48, q + .34, 1.18), TRM, skip="zZ", b=.08)
            m.cap((xx - .13, q - .42, 1.18), (xx + .55, q + .42, 1.36 + m.u(0, .02)), .06, b=.15)
            m.hbox((xx - .1, q - .38, 0), (xx + .52, q + .38, 1.37))
        ends = [-10.34] + piers + [10.34]
        for i, (p, q) in enumerate(zip(ends, ends[1:])):
            a, b = max(p + .34, -10), min(q - .34, 10)
            k = max(1, round((b - a) / 1.45))
            cs = [a] + [a + (b - a) * (j + m.u(-.15, .15)) / k for j in range(1, k)] + [b]
            for c0, c1 in zip(cs, cs[1:]):
                m.box((xx + m.u(-.012, .01), c0, -.02), (xx + .42 + m.u(-.01, .012), c1, .92), TRM, skip="zZyY", g=.1)
                t = m.u(-.014, .014)
                m.prism([(xx - .08, .92), (xx - .08, 1.0 + t), (xx - .02, 1.06 + t), (xx + .44, 1.06 + t), (xx + .50, 1.0 + t), (xx + .50, .92)], c0 + .004, c1 - .004, TRM, b=.15)
        m.hbox((xx - .05, -10, 0), (xx + .47, 10, 1.06))
        m.ledges.append(((xx + .2, -10, 1.06), (xx + .2, 10, 1.06)))
    for q in (2.52, 3.62):                                   # 巻上げ台車の軌条
        m.prism([(q - .06, .0), (q - .035, .03), (q - .012, .035), (q - .012, .085), (q - .034, .095), (q - .034, .125), (q + .034, .125), (q + .034, .095), (q + .012, .085), (q + .012, .035), (q + .035, .03), (q + .06, 0)],
                -10, 10, IRN, caps=(0, 0), along="Y")
        for i in range(10):
            y = -9 + 2 * i
            m.box((q - .13, y - .07, -.01), (q + .13, y + .07, .028), IRN, skip="z")
    # 灯柱
    y, x = 2.5, x0 + .25
    m.cyl((x, y, 1.34), (x, y, 1.62), .16, 8, IRN, r2=.10, caps=(0, 1))
    m.cyl((x, y, 1.6), (x, y, 4.3), .062, 8, IRN, r2=.042, caps=(0, 0))
    for z in (2.3, 3.9):
        m.cyl((x, y, z), (x, y, z + .09), .085, 8, IRN)
    m.box((x - .02, y - .42, 4.02), (x + .02, y + .42, 4.07), IRN)
    m.cyl((x, y, 4.3), (x, y, 4.42), .05, 8, COP, r2=.17)
    m.cyl((x, y, 4.42), (x, y, 4.92), .16, 6, LAN, r2=.23, caps=(0, 0), tint=1)
    for i in range(6):
        a = TAU * i / 6
        m.cyl((x + .165 * math.cos(a), y + .165 * math.sin(a), 4.42), (x + .235 * math.cos(a), y + .235 * math.sin(a), 4.92), .014, 3, IRN, caps=(0, 0))
    m.cyl((x, y, 4.92), (x, y, 5.18), .32, 6, COP, r2=.07)
    m.cyl((x, y, 5.18), (x, y, 5.36), .03, 5, COP, r2=.01)
    m.hbox((x - .07, y - .07, 1.3), (x + .07, y + .07, 5.0))
    # 引上げ用ダビット (フックの的)
    y = -2.5
    P = [(x, y, 1.3), (x, y, 2.9), (x - .12, y, 3.35), (x - .45, y, 3.68), (x - .95, y, 3.82), (x - 2.0, y, 3.86)]
    for a, b in zip(P, P[1:]):
        m.cyl(a, b, .075, 8, IRN, caps=(0, 0))
    m.cyl((x, y, 1.33), (x, y, 1.6), .17, 8, IRN, r2=.12)
    m.cyl((x, y, 2.2), (x - 1.15, y, 3.76), .03, 5, IRN, caps=(0, 0))
    m.disc((x - 1.95, y - .06, 3.62), (0, 1, 0), [(0, .19), (.12, .19)], 12, IRN)
    m.disc((x - 1.95, y + .06, 3.62), (0, -1, 0), [(0, .19), (.12, .19)], 12, IRN)
    m.box((x - 2.0, y - .09, 3.42), (x - 1.9, y + .09, 3.90), IRN)
    c = Vector((x - 1.95, y, 3.27))
    Q = [c + Vector((0, math.sin(TAU * i / 8), math.cos(TAU * i / 8))) * .15 for i in range(8)]
    for i in range(8):
        m.cyl(Q[i], Q[(i + 1) % 8], .028, 4, IRN, caps=(0, 0))
    m.hbox((x - .09, y - .09, 1.3), (x + .09, y + .09, 3.4))
    m.hbox((x - 2.05, y - .09, 3.4), (x + .05, y + .09, 3.92))
    m.hook(*c)
    m.hook(x, 2.5, 4.05)
    m.hook(x0, -7.5, 1.2)
    m.hook(x0, 7.5, 1.2)
    m.streaks.append((0, -.5, .1, .1, 0, 0))
    m.pch(1.7, -6, 0)
    m.pch(1.7, 6, 0)
    m.pch(4.9, 0, 0)
    return m


def winch(name, seed):
    """天端の巻上げ小屋 (軌条をまたぎ、Y 方向に走り抜けられる)。原点は天端床 z=0, 壁の基準点と同じ"""
    m = MB(seed)
    m.drips = [(m.u(-3, 3), 3.4, .3, 3, .5, .7) for _ in range(5)]
    X0, X1, Y0, H = .75, 5.75, 3.2, 3.9
    for sx, xa, xb in ((-1, X0, X0 + .75), (1, X1 - .75, X1)):
        f = lambda z, xa=xa, xb=xb: [(xa, Y0), (xb, Y0), (xb, -Y0), (xa, -Y0)]
        m.rows(f, -.05, H, TRM, rh=(.6, .85), closed=True, dev=.025, b=.05)
        m.hbox((xa, -Y0, 0), (xb, Y0, H))
        for y in (-1.5, 1.5):                                # 外壁の窓
            xf = xa if sx < 0 else xb
            m.box((xf - .07, y - .55, 1.35), (xf + .07, y + .55, 2.75), TRM, bev=.03)
            xs = xf + sx * .075
            m.add([(xs, y + a, z) for a, z in ((-.38, 1.55), (.38, 1.55), (.38, 2.55), (-.38, 2.55))], [(0, 1, 2, 3)], LIT, out=(sx, 0, 0), tint=1, uvs=[[(0, 0), (1, 0), (1, 1), (0, 1)]])
            for a in (-.40, -.02, .36):
                m.box((min(xs, xs + sx * .03), y + a, 1.53), (max(xs, xs + sx * .03), y + a + .04, 2.57), IRN)
    r = 1.75
    for sg in (-1, 1):                                       # 妻側アーチ
        yy = sg * (Y0 - .07)
        n = 8
        A = [(3.25 - r * math.cos(math.pi * i / n), 2.2 + r * .92 * math.sin(math.pi * i / n)) for i in range(n + 1)]
        ya, yb = sorted((yy, yy - sg * .55))
        pts = [(X0 + .7, H), (X0 + .7, 2.2)] + A[0:] + [(X1 - .7, 2.2), (X1 - .7, H)]
        m.prism(pts, ya, yb, TRM)
        for i in range(n):
            a, b = A[i], A[i + 1]
            ca = Vector((3.25, 2.2))
            q = [Vector(a), Vector(b)]
            o = [ca + (p - ca) * 1.22 for p in q]
            m.prism([tuple(q[0]), tuple(q[1]), tuple(o[1]), tuple(o[0])], *sorted((yy + sg * (.13 + m.u(0, .03)), yy - sg * .1)), TRM)
        m.hbox((X0 + .7, ya, 3.75), (X1 - .7, yb, H))
    # 軒蛇腹
    m.band([(X0, Y0), (X1, Y0), (X1, -Y0), (X0, -Y0)], [(-.1, H - .05), (.10, H), (.18, H + .12), (.30, H + .2), (.30, H + .36), (-.4, H + .40)], TRM, closed=True, stone=1.5, b=.1)
    m.add([(X0 + .1, -Y0, H - .02), (X1 - .1, -Y0, H - .02), (X1 - .1, Y0, H - .02), (X0 + .1, Y0, H - .02)], [(0, 1, 2, 3)], "TimberOak", out=(0, 0, -1), tint=.6)
    for y in (-2, -.7, .7, 2):
        m.box((X0 + .5, y - .12, H - .32), (X1 - .5, y + .12, H - .02), "TimberOak", skip="xX", along="X")
    # 銅葺きの寄棟 + 換気塔
    e, z0, z1 = .42, H + .36, 6.6
    a, b, c, d = X0 - e, X1 + e, -Y0 - e, Y0 + e
    ra, rb = 3.25, 1.35
    V = [(a, c, z0), (b, c, z0), (b, d, z0), (a, d, z0), (ra, -rb, z1), (ra, rb, z1)]
    mid = [tuple(Vector(V[i]).lerp(Vector(V[j]), .45) - Vector((0, 0, .16))) for i, j in ((0, 4), (1, 4), (2, 5), (3, 5))]
    V += mid
    F = [(0, 1, 7, 6), (6, 7, 4), (1, 2, 8, 7), (7, 8, 5, 4), (2, 3, 9, 8), (8, 9, 5), (3, 0, 6, 9), (9, 6, 4, 5)]
    m.add(V, F, COP, out=(0, 0, 1))
    m.box((a, c, z0 - .10), (b, d, z0 - .002), COP, skip="Z")
    for i, j in ((0, 6), (1, 7), (2, 8), (3, 9), (6, 4), (7, 4), (8, 5), (9, 5), (4, 5)):
        m.cyl(V[i], V[j], .06, 6, COP, caps=(1, 1), tint=.7)
    m.box((ra - .55, -.55, z1 - .75), (ra + .55, .55, z1 + .55), "WoodPlank", skip="z", along="Z")
    P = [(ra - .8, -.8, z1 + .55), (ra + .8, -.8, z1 + .55), (ra + .8, .8, z1 + .55), (ra - .8, .8, z1 + .55), (ra, 0, z1 + 1.25)]
    m.add(P, [(0, 1, 4), (1, 2, 4), (2, 3, 4), (3, 0, 4), (3, 2, 1, 0)], COP)
    m.cyl((ra, 0, z1 + 1.2), (ra, 0, z1 + 1.9), .03, 6, IRN, r2=.012)
    m.hull([Vector(p) for p in V[:6]])
    m.hull([(ra + sx * .8, sy * .8, z1 + .5) for sx in (-1, 1) for sy in (-1, 1)] + [(ra + sx * .55, sy * .55, z1 - .7) for sx in (-1, 1) for sy in (-1, 1)] + [(ra, 0, z1 + 1.25)])
    # 市街側へ突き出す巻上げ梁
    m.box((X0 - 2.3, -.14, 3.18), (X0 + 1.2, .14, 3.52), "TimberOak", bev=.02, along="X")
    m.box((X0 - 2.32, -.16, 3.16), (X0 - 2.12, .16, 3.54), IRN)
    m.cyl((X0 - 1.9, -.10, 2.98), (X0 - 1.9, .10, 2.98), .2, 12, IRN)
    m.box((X0 - 1.95, -.13, 2.9), (X0 - 1.85, .13, 3.2), IRN)
    m.hbox((X0 - 2.3, -.14, 2.95), (X0, .14, 3.52))
    m.hook(X0 - 1.9, 0, 3.0)
    lantern(m, X0 - .45, 2.6, 2.7, X0)
    m.pch(3.25, 0, 0)
    return m


def far(name, seed):
    """遠景の環。幅 100m, 中央原点, 表=-X。端は控え壁の中心で継ぐ"""
    m = MB(seed)
    W, P = 50.0, 20.0
    m.drips = [(m.u(-48, 48), z, m.u(.8, 2.2), m.u(10, 26), m.u(.1, .5), m.u(.5, .95)) for z in (21, 44, 69, 90, 58) for _ in range(9)]
    zs = [-8, 9, 21, 33, 44, 57, 69, 80, 92]
    ys = [-50 + 20 * i for i in range(6)]
    for i in range(5):
        a, b = ys[i] + 1.7, ys[i + 1] - 1.7
        yc = (a + b) / 2
        # 0-21: 大アーチ, 22-44: 双子アーチは 1 つにまとめる
        for z0, z1, r, zs_ in ((-8, 21, 6.0, 9.0), (45, 69, 1.7, 59)):
            if r > 3:
                m.add([(xw(z) + .5, y, z) for y, z in ((yc - r, z0), (yc + r, z0), (yc + r, zs_ + r), (yc - r, zs_ + r))], [(0, 1, 2, 3)], ASH, out=OUTW, tint=.6, g=.45, b=.3)
                spandrel(m, yc, r, zs_, a, b, z0, z1, xw, 6, tint=.74, g=.2)
                for y0, y1 in ((a, yc - r), (yc + r, b)):
                    m.add([(xw(z), y, z) for y, z in ((y0, z0), (y1, z0), (y1, zs_), (y0, zs_))], [(0, 1, 2, 3)], ASH, out=OUTW, tint=.74, g=.2)
        for z0, z1 in ((21, 33), (33, 44), (44, 57), (57, 69), (69, 80), (80, 92)):
            m.add([(xw(z), y, z) for z, y in ((z0, a), (z0, yc), (z0, b), (z1, b), (z1, yc), (z1, a))], [(0, 1, 4, 5), (1, 2, 3, 4)], ASH, out=OUTW, tint=m.u(.62, .84), g=.22)
        m.add([(xw(59) - .04, yc + 1.8 * math.cos(TAU * q / 6), 59 + 1.8 * math.sin(TAU * q / 6)) for q in range(6)], [range(6)], TRM, out=OUTW, tint=.5, g=1, b=.3)
    for i, y in enumerate(ys):                               # 控え壁
        lo, hi = max(y - 1.7, -50), min(y + 1.7, 50)
        for a, b, p in ((-8, 22, 1.15), (22, 45, .95), (45, 70, .8), (70, 91, .6)):
            V = [(xw(z) + dx, q, z) for z in (a, b) for dx, q in ((.1, lo), (-p, lo), (-p, hi), (.1, hi))]
            F, O = [(1, 2, 6, 5)], [OUTW]
            if lo > -50:
                F.append((0, 1, 5, 4)); O.append((0, -1, 0))
            if hi < 50:
                F.append((2, 3, 7, 6)); O.append((0, 1, 0))
            m.add(V, F, TRM, out=O, tint=m.u(.74, .88), g=.12)
    for zf, xo in ZG.items():                                # 回廊
        for a, b in zip(ys, ys[1:]):
            V = [(xw(zf) + .1, zf - 3.4), (xo + .5, zf - 1.1), (xo, zf - .9), (xo, zf + 1.0), (xo + .4, zf + 1.0), (xo + .4, zf), (xw(zf) + .1, zf)]
            m.add([(x, y, z) for y in (a, b) for x, z in V], [(i, i + 1, 8 + i, 7 + i) for i in range(6)], TRM,
                  out=[(-.6, 0, -1), (0, 0, -1), OUTW, (0, 0, 1), (1, 0, 0), (0, 0, 1)], off=(.1, .2), tint=.8, g=.1)
            m.add([(x - .05, y, z) for y in (a, b) for x, z in V[:3]], [(0, 1, 4, 3), (1, 2, 5, 4)], TRM, out=[(-.6, 0, -1), (0, 0, -1)], tint=.42, g=.95)
    V = [(xw(90) + .1, 88.6), (.35, 90.4), (.2, 93.1), (.65, 93.1), (.65, 92.0), (6, 92.0), (6, 93.1), (6.4, 93.1), (6.4, 60)]
    O = [(-1, 0, -.6), OUTW, (0, 0, 1), (1, 0, 0), (0, 0, 1), OUTW, (0, 0, 1), (1, 0, 0)]
    for a, b in ((-50, 0), (0, 50)):
        m.add([(x, y, z) for y in (a, b) for x, z in V], [(i, i + 1, 10 + i, 9 + i) for i in range(8)], TRM, out=O, off=(.1, .2), tint=.9)
    m.hull([(x, y, z) for y in (-50, 50) for x, z in ((-.6, -8), (.4, 92), (6.4, 92), (6.4, -8))])
    for zf, xo in ZG.items():
        m.hbox((xo, -50, zf - 1), (3, 50, zf))
    return m


# ------------------------------------------------------------------ 水道橋
RZ = Matrix.Rotation(math.pi, 4, "Z")


def both(m, fn):
    """-X 面用の部品を +X 面にも別の乱数で組む。fn(sg): sg=+1 のとき y 座標は反転済みで渡すこと"""
    fn(1)
    m.T = RZ
    fn(-1)
    m.T = Matrix.Identity(4)


def aq_pier(m, y=-5.0):
    def out(z, e=0.0):
        k = .22 * max(0, (15 - z) / 16) + e
        c = .16
        x, w = 1.5 + k, 1.0 + k
        return [(-x + c, y + w), (x - c, y + w), (x, y + w - c), (x, y - w + c), (x - c, y - w), (-x + c, y - w), (-x, y - w + c), (-x, y + w - c)]
    m.rows(lambda z: out(z, .22), -1, 1.3, TRM, rh=(.9, 1.3), closed=True, dev=.03, b=.2)
    m.band(out(1.3, .22), [(-.02, 1.28), (.07, 1.30), (.07, 1.44), (-.24, 1.66)], TRM, closed=True, stone=1.6, b=.2)
    m.rows(out, 1.3, 15.4, ASH, rh=(1.0, 1.6), closed=True, dev=.035)
    m.band(out(15.4), [(-.05, 15.36), (.08, 15.40), (.12, 15.62), (.20, 15.70), (.20, 15.94), (-.05, 16.02)], TRM, closed=True, stone=1.5)
    m.hull([(sx * (1.5 + k), y + sy * (1 + k), z) for sx in (-1, 1) for sy in (-1, 1) for z, k in ((-1, .22), (15.4, .02))])
    m.hbox((-1.68, y - 1.18, 15.4), (1.68, y + 1.18, 16))
    m.hbox((-1.95, y - 1.45, -1), (1.95, y + 1.45, 1.5))


def aq_channel(m, y0, y1, open_end=0):
    zc = 27.4
    path = [(-1.45, y0), (-1.45, y1)]
    prof = [(-.05, zc - .02), (.05, zc), (.09, zc + .2), (.26, zc + .3), (.26, zc + .52), (.12, zc + .62)]
    m.band(path, prof, TRM, stone=1.6, caps=False, b=.25)
    m.band([(1.45, y1), (1.45, y0)], prof, TRM, stone=1.6, caps=False, b=.25)
    for sg in (-1, 1):
        n = max(1, round((y1 - y0) / 1.7))
        cs = [y0] + [y0 + (y1 - y0) * (j + m.u(-.2, .2)) / n for j in range(1, n)] + [y1]
        for a, b in zip(cs, cs[1:]):
            e = m.u(-.015, .015)
            xa, xb = sorted((sg * 1.1, sg * (1.60 + e)))
            m.box((xa, a, zc + .55), (xb, b, 29.86), TRM, skip="zZyY", b=.15 + m.u(0, .3), g=.15)
        n = max(1, round((y1 - y0) / 1.45))
        cs = [y0] + [y0 + (y1 - y0) * (j + m.u(-.15, .15)) / n for j in range(1, n)] + [y1]
        for a, b in zip(cs, cs[1:]):
            t, w = m.u(-.014, .010), m.u(-.012, .012)
            xi, xo = sg * (1.06 + w), sg * (1.68 + w)
            m.prism([(xi, 29.85), (xi, 29.95 + t), (sg * (1.10 + w), 30 + t), (sg * (1.62 + w), 30 + t), (xo, 29.95 + t), (xo, 29.85)], a + .004, b - .004, TRM, b=.2, g=.05)
        xa, xb = sorted((sg * 1.08, sg * 1.66))
        m.hbox((xa, y0, 27.9), (xb, y1, 30))
        m.ledges.append(((sg * 1.37, y0, 30), (sg * 1.37, y1, 30)))
    n = max(1, round((y1 - y0) / 2.5))
    for i in range(n):
        a, b = y0 + (y1 - y0) * i / n, y0 + (y1 - y0) * (i + 1) / n
        m.add([(-1.1, a, 29.15), (1.1, a, 29.15), (1.1, b, 29.15), (-1.1, b, 29.15)], [(0, 1, 2, 3)], "Water", out=(0, 0, 1), tint=1)
        m.add([(-1.1, a, 28.6), (1.1, a, 28.6), (1.1, b, 28.6), (-1.1, b, 28.6)], [(0, 1, 2, 3)], FLG, out=(0, 0, 1), b=.9)
    m.hbox((-1.65, y0, 27.4), (1.65, y1, 28.6))


def aqueduct(name, seed):
    m = MB(seed)
    m.drips = []
    m.streaks += [(-2.6, 27.8, .28, 9, .9, .8), (3.4, 27.8, .22, 7, .8, .8), (1.0, 21.4, .25, 5, .6, .8), (-5.0, 16, .5, 14, .8, .8)]
    aq_pier(m)
    xf = lambda z: -1.45

    def face(sg):
        surround(m, 0, 4.0, 16, 16, .72, 1.45, xf, 15, proj=.08, key=1.35)
        spandrel(m, 0, 4.4, 16, -5, 5, 16, 21.5, xf, 14, hull=6 if sg > 0 else 0, rd=2.9, hr=4.0)
        H = []
        for y in (-3.333, 0, 3.333):
            H += arch(m, y, 1.15, 22.3, 25.0, xf, .36, 1.45, 5, (y - 1.6667, y + 1.6667, 22.3, 27.0), proj=.05, jamb=1.4, back=None, hull=-1 if sg > 0 else 0)
        field(m, -5, 5, 21.5, 27.4, xf, H, w=(1.6, 3.4))
        m.box((-1.62, -.62, 16.0), (-1.3, .62, 21.5), TRM, M=Matrix.Translation((0, sg * -5, 0)), skip="XzZ", b=.1) if False else None
        for z in (21.52,):
            m.band([(-1.45, -5), (-1.45, 5)], [(-.03, z), (.10, z + .02), (.17, z + .16), (.17, z + .34), (-.03, z + .44)], TRM, stone=1.8, caps=False, b=.15)
        for y in (-3.333, 0, 3.333):
            m.box((-1.60, y - 1.3, 22.02), (0, y + 1.3, 22.32), TRM, bev=.03, skip="zX", b=.3)
    both(m, face)
    # 橋脚軸の付け柱 (継ぎ目を隠す)
    for sg in (-1, 1):
        a, b = sorted((sg * 1.4, sg * 1.63))
        m.hbox((a, -5.55, 16), (b, -4.45, 21.5))
        for i in range(4):
            m.box((a, -5.55 + m.u(0, .03), 16.0 + i * 1.37), (b + (0 if sg < 0 else m.u(0, .03)), -4.45 + m.u(0, .03), 16.0 + (i + 1) * 1.37), TRM, bev=.03, skip="z")
        tieplate(m, 0, 0, 0, 0, .3) if False else None
    for a, b in ((-5, -4.483), (-2.183, -1.15), (1.15, 2.183), (4.483, 5)):
        m.hbox((-1.46, a, 21.5), (1.46, b, 27.4))
    m.hbox((-1.6, -5, 21.5), (1.6, 5, 22.3))
    aq_channel(m, -5, 5)
    # 主アーチ要石の下に吊り環 (フックの的)
    m.cyl((0, 0, 20.05), (0, 0, 19.5), .035, 5, IRN, caps=(0, 0))
    m.disc((0, 0, 20.02), (0, 0, -1), [(0, .22), (.05, .2)], 8, IRN)
    P = [Vector((0, .22 * math.sin(TAU * i / 8), 19.3 + .22 * math.cos(TAU * i / 8))) for i in range(8)]
    for i in range(8):
        m.cyl(P[i], P[(i + 1) % 8], .032, 4, IRN, caps=(0, 0))
    m.hook(0, 0, 19.2)
    m.hbox((-.05, -.2, 19.1), (.05, .2, 20))
    for y in (-3.333, 0, 3.333):
        m.hook(0, y, 26.1)
        m.pch(0, y, 22.32)
    m.pch(-1.37, 0, 30)
    m.pch(1.37, -5, 30)
    return m


def aq_end(name, seed):
    m = MB(seed)
    m.drips = []
    m.streaks += [(-4.2, 27.5, .3, 12, .8, .8), (1.5, 26.5, .3, 13, .8, .85)]
    aq_pier(m)
    X, Y0, Y1 = 2.5, -4.05, 4.5
    c = .12
    f = lambda z, e=0.0: [(-X - e + c, Y1 + e), (X + e - c, Y1 + e), (X + e, Y1 + e - c), (X + e, Y0 - e + c), (X + e - c, Y0 - e), (-X - e + c, Y0 - e), (-X - e, Y0 - e + c), (-X - e, Y1 + e - c)]
    m.rows(lambda z: f(z, .3), -1, 1.5, TRM, rh=(1.0, 1.3), closed=True, b=.2)
    m.band(f(0, .3), [(-.02, 1.48), (.07, 1.5), (.07, 1.66), (-.32, 1.95)], TRM, closed=True, stone=1.7, b=.2)
    m.rows(f, 1.5, 27.4, ASH, rh=(1.0, 2.0), closed=True, dev=.03)
    for sx in (-1, 1):                                       # 隅石
        for y in (Y0, Y1):
            z, i = 1.95, 0
            while z < 27.2:
                h = min(m.u(.55, .8), 27.35 - z)
                lx, ly = (1.05, .62) if i % 2 else (.62, 1.05)
                p = .075 + m.u(0, .025)
                xa, xb = sorted((sx * (X + p), sx * (X - lx)))
                sy = 1 if y > 0 else -1
                ya, yb = sorted((y + sy * p, y - sy * ly))
                m.box((xa, ya, z + .008), (xb, yb, z + h - .008), TRM, skip=("X" if sx < 0 else "x") + ("y" if sy > 0 else "Y") + ("zZ" if h < .3 else ""))
                z += h
                i += 1
    m.hull([(x, y, z) for x in (-X, X) for y in (Y0, Y1) for z in (-1, 28)])
    m.hbox((-X - .31, Y0 - .31, -1), (X + .31, Y1 + .31, 1.7))
    for z in (9.6, 18.6):
        m.band(f(0), [(-.03, z), (.10, z + .02), (.18, z + .18), (.18, z + .38), (-.03, z + .5)], TRM, closed=True, stone=1.9, b=.12)
    m.band(f(0), [(-.03, 27.3), (.10, 27.34), (.22, 27.6), (.38, 27.72), (.38, 28.0), (.1, 28.1)], TRM, closed=True, stone=1.7, b=.12)
    # 窓と扉 (両側面)
    for sg in (1, -1):
        m.T = Matrix.Identity(4) if sg > 0 else RZ
        yo = .2 * sg
        irondoor(m, yo, 0.32, -X - .37, w=1.3, h=2.2)
        m.box((-X - .95, yo - 1.0, -.3), (-X, yo + 1.0, .32), TRM, bev=.03, skip="zX")
        m.hbox((-X - .95, yo - 1.0, -.3), (-X, yo + 1.0, .32))
        m.hbox((-X - .42, yo - 1.15, .3), (-X, yo + 1.15, 3.4))
        surround(m, yo, .82, .3, 2.55, .34, .3, lambda z: -X - .35, 7, proj=.06, jamb=.75)
        m.add([(-X - .36, yo + a, z) for a, z in ((-.86, .3), (.86, .3), (.86, 2.6), (.6, 3.2), (0, 3.4), (-.6, 3.2), (-.86, 2.6))], [range(7)], TRM, out=OUTW, tint=.55)
        for z in (12.5, 21.5):
            m.box((-X - .12, yo - .62, z - .3), (-X + .1, yo + .62, z + 2.0), TRM, bev=.035, skip="X")
            m.add([(-X - .125, yo + a, z + b) for a, b in ((-.3, 0), (.3, 0), (.3, 1.7), (-.3, 1.7))], [(0, 1, 2, 3)], LIT, out=OUTW, tint=1, uvs=[[(0, 0), (1, 0), (1, 1), (0, 1)]])
            for i in range(4):
                m.box((-X - .16, yo - .34, z + .1 + i * .46), (-X - .12, yo + .34, z + .14 + i * .46), IRN, skip="X")
            m.box((-X - .15, yo - .02, z), (-X - .12, yo + .02, z + 1.7), IRN, skip="X")
        tieplate(m, yo - 1.4, 16.2, -X, 0)
        tieplate(m, yo + 1.5, 16.2, -X, 0)
    # 梯子 (+Y 面)
    m.T = Matrix.Translation((0, Y1, 0)) @ Matrix.Rotation(-math.pi / 2, 4, "Z")
    ladder(m, -.62, .9, .1, 31.0, lambda z: 0.0)
    m.T = Matrix.Identity(4)
    spoutT = Matrix.Translation((0, Y1, 0)) @ Matrix.Rotation(-math.pi / 2, 4, "Z")
    m.T = spoutT
    spout(m, -1.2, 26.4, lambda z: 0.0)
    m.T = Matrix.Identity(4)
    # 取付部 y -5..Y0 と水槽
    for sg in (1, -1):
        m.T = Matrix.Identity(4) if sg > 0 else RZ
        a, b = sorted((sg * -5.0, sg * (Y0 + .1)))
        field(m, a, b, 16, 27.4, lambda z: -1.45, w=(1, 1.1))
    m.T = Matrix.Identity(4)
    m.hbox((-1.46, -5, 16), (1.46, Y0, 27.4))
    aq_channel(m, -5, Y0 + .1)
    tk = .5
    for lo, hi in (((-X, Y0, 0), (-X + tk, Y1, 0)), ((X - tk, Y0, 0), (X, Y1, 0)), ((-X, Y1 - tk, 0), (X, Y1, 0)), ((-X, Y0, 0), (-1.1, Y0 + tk, 0)), ((1.1, Y0, 0), (X, Y0 + tk, 0))):
        m.box((lo[0], lo[1], 28.0), (hi[0], hi[1], 29.88), TRM, skip="zZ", b=.3)
        m.box((lo[0] - .07, lo[1] - .07, 29.86), (hi[0] + .07, hi[1] + .07, 30 + m.u(-.01, .01)), TRM, bev=.04, skip="z", b=.25)
        m.hbox((lo[0], lo[1], 28), (hi[0], hi[1], 30))
    m.add([(-X + tk, Y0, 29.15), (X - tk, Y0, 29.15), (X - tk, Y1 - tk, 29.15), (-X + tk, Y1 - tk, 29.15)], [(0, 1, 2, 3)], "Water", out=(0, 0, 1), tint=1)
    m.add([(-X + tk, Y0, 28.1), (X - tk, Y0, 28.1), (X - tk, Y1 - tk, 28.1), (-X + tk, Y1 - tk, 28.1)], [(0, 1, 2, 3)], FLG, out=(0, 0, 1), b=.9)
    m.hbox((-X, Y0, 27.4), (X, Y1, 28.6))
    for sx in (-1, 1):                                       # 隅柱と取水門
        for y in (Y0 + .25, Y1 - .25):
            m.box((sx * 2.25 - .33, y - .33, 29.99), (sx * 2.25 + .33, y + .33, 31.1), TRM, bev=.035, skip="z", b=.1)
            m.cyl((sx * 2.25, y, 31.1), (sx * 2.25, y, 31.5), .36, 4, COP, r2=.04, a0=.785)
            m.hbox((sx * 2.25 - .33, y - .33, 30), (sx * 2.25 + .33, y + .33, 31.1))
            m.hook(sx * 2.25, y, 31)
        m.box((sx * 1.28 - .09, Y0 + .1, 29.98), (sx * 1.28 + .09, Y0 + .35, 32.2), IRN, bev=.01, skip="z")
    m.box((-1.5, Y0 + .08, 32.2), (1.5, Y0 + .37, 32.45), IRN, along="X")
    m.box((-1.1, Y0 + .18, 30.9), (1.1, Y0 + .27, 32.0), OXI, bev=.01, g=.4)
    m.cyl((0, Y0 + .22, 31.9), (0, Y0 + .22, 33.0), .035, 6, IRN)
    m.hook(0, Y0 + .22, 32.3)
    m.hbox((-1.5, Y0 + .08, 32.2), (1.5, Y0 + .37, 32.45))
    m.pch(0, Y1 - .25, 30)
    return m


# ------------------------------------------------------------------ 橋
def bridge_stone(name, seed):
    """Y 方向に渡る三連石橋。運河 |y|<9, 両岸に 3m の取付。車道天端 z=0→1.2"""
    m = MB(seed)
    m.drips = [(m.u(-9, 9), .3, .35, 3, .6, .8) for _ in range(9)]
    dz = lambda y: 1.2 * max(0, 1 - (abs(y) / 12) ** 2.2)
    X = 3.4
    AR = [(0, 3.5, -3.252, 3.602), (6.85, 2.15, -2.2, 2.15), (-6.85, 2.15, -2.2, 2.15)]  # 中心y, 半幅, 円心z, 半径
    w = .55

    def face(sg):
        xf = lambda z: -X
        ys = set()
        for yc, h, zc, R in AR:
            yc *= sg
            a0 = math.acos(h / R)
            n = 13 if R > 3 else 9
            A = [a0 + (math.pi - 2 * a0) * i / n for i in range(n + 1)]
            for i, (a, b) in enumerate(zip(A, A[1:])):
                k = w * (1.35 if i == n // 2 else (1.0 if i % 2 else 1.12))
                p = lambda t, r: (yc + r * math.cos(t), zc + r * math.sin(t))
                stone4(m, p(a, R), p(b, R), p(b, R + k), p(a, R + k), xf, .06 + m.u(0, .03), X + .005, (yc, zc), b=.25)
            Ro = R + w * .5
            q = [yc + Ro * math.cos(t) for t in A]
            zt = [zc + Ro * math.sin(t) for t in A]
            for i in range(n):
                y0, y1 = q[i], q[i + 1]
                m.add([(-X, y0, zt[i]), (-X, y1, zt[i + 1]), (-X, y1, dz(y1) - .12), (-X, y0, dz(y0) - .12)], [(0, 1, 2, 3)], ASH, out=OUTW, off=(.13 * sg, .25), tint=.85)
            ys.add((min(q), max(q), zt[0]))
        ys = sorted(ys)
        # 迫受けより外・間
        G = [(-12, ys[0][0]), (ys[0][1], ys[1][0]), (ys[1][1], ys[2][0]), (ys[2][1], 12)]
        for a, b in G:
            m.add([(-X, a, -7.6), (-X, b, -7.6), (-X, b, dz(b) - .12), (-X, a, dz(a) - .12)], [(0, 1, 2, 3)], ASH, out=OUTW, off=(.3, .25), tint=.8)
        # 路面縁の帯石と欄干
        n = 14
        cs = [-12 + 24 * (i + (m.u(-.12, .12) if 0 < i < n else 0)) / n for i in range(n + 1)]
        for a, b in zip(cs, cs[1:]):
            e = m.u(-.012, .012)
            P = lambda x0, x1, z0, z1: [(x, y, dz(y) + z) for z in (z0, z1) for x, y in ((x0, a + .004), (x1, a + .004), (x1, b - .004), (x0, b - .004))]
            Q = [(4, 5, 6, 7), (0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7), (0, 1, 2, 3)]
            m.add(P(-X - .16, -X + .3, -.30, -.06), Q, TRM, b=.25)
            m.add(P(-X - .02 + e, -X + .40 + e, -.10, .90), [Q[0], Q[2], Q[4], Q[1], Q[3]], TRM, b=.1, g=.1)
            V = P(-X - .09 + e, -X + .47 + e, .88, .96) + P(-X - .03 + e, -X + .41 + e, 1.0, 1.02)[4:]
            m.add(V, [(0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7), (4, 5, 9, 8), (5, 6, 10, 9), (6, 7, 11, 10), (7, 4, 8, 11), (8, 9, 10, 11), (0, 1, 2, 3)], TRM, b=.2)
            m.hull(P(-X - .02, -X + .40, 0, 1.01))
        m.ledges.append((m.T @ Vector((-X + .2, -12, dz(12) + 1)), m.T @ Vector((-X + .2, 12, dz(12) + 1))))
        for y in (-12.0, 12.0):                              # 親柱
            m.box((-X - .22, y - .36, -.8), (-X + .56, y + .36, 1.32), TRM, bev=.04, skip="z", b=.12)
            m.box((-X - .29, y - .43, 1.32), (-X + .63, y + .43, 1.5), TRM, bev=.05, skip="z", b=.12)
            m.cyl((-X + .17, y, 1.5), (-X + .17, y, 1.72), .30, 8, TRM, r2=.12)
            m.hbox((-X - .22, y - .36, -.8), (-X + .56, y + .36, 1.5))
        for y in (-4.1, 4.1):                                # 橋脚上の控え柱と鉄環
            m.box((-X - .20, y - .45, -1.3), (-X + .1, y + .45, dz(y) - .3), TRM, bev=.04, skip="zXZ", b=.2)
            m.box((-X - .12, y - .3, dz(y) - .1), (-X + .46, y + .3, dz(y) + 1.12), TRM, bev=.04, skip="z", b=.1)
            tieplate(m, y, -.3, -X - .20, 0, .2)
            m.hook(-X - .35, y, -.3)
    both(m, face)
    for y in (-4.1, 4.1):                                    # 水切り付き橋脚
        P = lambda z, y=y: [(-X - .1, y + .56), (X + .1, y + .56), (X + 1.25, y), (X + .1, y - .56), (-X - .1, y - .56), (-X - 1.25, y)]
        m.rows(P, -7.6, -1.9, TRM, rh=(.6, .95), closed=True, dev=.03, b=.55)
        for sx in (-1, 1):
            m.add([(sx * (X + .1), y + .64, -1.92), (sx * (X + 1.27), y, -1.92), (sx * (X + .1), y - .64, -1.92), (sx * X, y, -.95)], [(0, 1, 3), (1, 2, 3), (0, 1, 2)], TRM, b=.6)
        m.hull([(px, py, z) for px, py in P(0) for z in (-7.6, -1.9)])
        m.hbox((-X, y - .6, -2.2), (X, y + .6, dz(4.7)))
    # 当たり: 迫石帯を台形で
    for yc, h, zc, R in AR:
        a0 = math.acos(h / R)
        n = 5
        A = [a0 + (math.pi - 2 * a0) * i / n for i in range(n + 1)]
        for a, b in zip(A, A[1:]):
            m.hull([(sx * X, yc + R * math.cos(t), z) for t in (a, b) for sx in (-1, 1) for z in (zc + R * math.sin(t), dz(yc + R * math.cos(t)))])
        m.hook(0, yc, zc + R - .05)
    for sg in (-1, 1):
        a, b = sorted((sg * 9, sg * 12))
        m.hull([(x, y, z) for x in (-X, X) for y in (a, b) for z in (-7.6, dz(y))])
        m.add([(-X, sg * 12, -7.6), (X, sg * 12, -7.6), (X, sg * 12, 0), (-X, sg * 12, 0)], [(0, 1, 2, 3)], ASH, out=(0, sg, 0))
        m.add([(-X, sg * 9.0, -7.6), (X, sg * 9.0, -7.6), (X, sg * 9.0, -2.2), (-X, sg * 9.0, -2.2)], [(0, 1, 2, 3)], ASH, out=(0, -sg, 0), b=.4, off=(.2, .5))
    n = 12
    xs = [-3.05, -2.2, -1.0, 0, 1.0, 2.2, 3.05]
    cz = lambda x: .05 * (1 - (x / 3) ** 2)
    for i in range(n):
        a, b = -12 + 24 * i / n, -12 + 24 * (i + 1) / n
        V = [(x, y, dz(y) + cz(x)) for y in (a, b) for x in xs]
        k = len(xs)
        m.add(V, [(j, j + 1, k + j + 1, k + j) for j in range(k - 1)], "Cobble", out=(0, 0, 1), off=(0, 0), tint=.85, g=.12, b=.05)
    m.pch(0, 0, 1.25)
    m.pch(0, 9, dz(9))
    m.pch(0, -9, dz(9))
    return m


def bridge_foot(name, seed):
    """木の歩道橋。Y 方向, 支間 18m, 床 z=3.0, 両端に階段"""
    m = MB(seed)
    m.drips = []
    OAK, PLK = "TimberOak", "WoodPlank"

    def beam(p, q, w, h, mat=OAK, bev=.018, up=(0, 0, 1), **k):
        p, q = Vector(p), Vector(q)
        d = (q - p)
        L = d.length
        d.normalize()
        s_ = d.cross(Vector(up))
        s_ = s_.normalized() if s_.length > 1e-4 else Vector((1, 0, 0))
        u = s_.cross(d)
        M = Matrix.Translation(p) @ Matrix((d, s_, u)).transposed().to_4x4()
        m.box((0, -w / 2, -h / 2), (L, w / 2, h / 2), mat, M, bev=bev, along="X", **k)
    sag = lambda y: -.045 * max(0, 1 - (y / 9) ** 2)
    for x in (-.98, .98):                                    # 主桁
        for a, b in ((-9.3, 0), (0, 9.3)):
            beam((x, a, 2.76 + sag(a)), (x, b, 2.76 + sag(b)), .24, .34)
        m.box((x - .135, -.5, 2.60), (x + .135, .5, 2.68), IRN, along="Y")
        # 斜材 (方杖) と水平つなぎ
        for sg in (-1, 1):
            beam((x, sg * 8.75, -.1), (x, sg * 4.6, 2.55), .20, .22, up=(1, 0, 0))
            m.box((x - .13, sg * 4.75 - .2, 2.38), (x + .13, sg * 4.75 + .2, 2.62), IRN, bev=.01)
        beam((x, -4.6, 2.46), (x, 4.6, 2.46), .20, .22)
    for y in (-4.6, 0, 4.6):
        beam((-1.25, y, 2.48), (1.25, y, 2.48), .18, .20)
    for sg in (-1, 1):                                       # 岸の橋脚架構
        y = sg * 8.95
        for x in (-.98, .98):
            beam((x * 1.18, y, -1.0), (x, y, 2.6), .26, .26, up=(0, 1, 0))
            m.box((x * 1.16 - .24, y - .24, -1.0), (x * 1.16 + .24, y + .24, .12), TRM, bev=.03, skip="z", b=.3)
        beam((-1.35, y, 2.50), (1.35, y, 2.50), .24, .24)
        beam((-1.1, y + sg * .02, .4), (.95, y + sg * .02, 2.3), .10, .16, up=(0, 1, 0))
        beam((1.1, y - sg * .08, .4), (-.95, y - sg * .08, 2.3), .10, .16, up=(0, 1, 0))
        m.hbox((-1.3, y - .15, -1), (-.9, y + .15, 2.6))
        m.hbox((.9, y - .15, -1), (1.3, y + .15, 2.6))
        # 階段
        n = 15
        y0, y1 = sg * 9.5, sg * 13.7
        for x in (-1.08, 1.08):
            beam((x, y0 - sg * .15, 2.93), (x, y1 + sg * .05, -.05), .09, .34)
        for i in range(n):
            t = (i + .5) / n
            z = 3.0 * (1 - (i + 1) / (n + 1))
            yy = y0 + (y1 - y0) * t
            M = Matrix.Translation((m.u(-.01, .01), yy, z - .025)) @ Matrix.Rotation(m.u(-.012, .012), 4, "Y")
            m.box((-1.17, -.155, -.03), (1.17, .155, .025), PLK, M, bev=.008, along="X", g=.15, b=.1)
        m.hull([(x, y, z) for x in (-1.15, 1.15) for y, z in ((y0 - sg * .1, 3.0), (y0 - sg * .1, 2.6), (y1 + sg * .1, .05), (y1 + sg * .1, -.3))])
        # 階段の手すり
        for x in (-1.14, 1.14):
            for t in (.04, .5, .97):
                p = Vector((x, y0 + (y1 - y0) * t, 3.0 * (1 - t)))
                beam(p + Vector((0, 0, -.1)), p + Vector((0, 0, 1.02)), .09, .09, up=(0, 1, 0))
            a, b = Vector((x, y0 - sg * .2, 4.04)), Vector((x, y1 + sg * .15, .98))
            beam(a, b, .11, .08)
            beam(a - Vector((0, 0, .48)), b - Vector((0, 0, .48)), .05, .10)
            m.hull([p + Vector((dx, 0, dz_)) for p in (a, b) for dx in (-.05, .05) for dz_ in (-.95, .04)])
    y = -9.55
    while y < 9.5:                                           # 床板
        w = min(m.u(.21, .30), 9.55 - y)
        if w < .08:
            break
        M = Matrix.Translation((m.u(-.03, .03), y + w / 2, 2.965 + sag(y) + m.u(-.007, .006))) @ Matrix.Rotation(m.u(-.008, .008), 4, "Y") @ Matrix.Rotation(m.u(-.006, .006), 4, "Z")
        m.box((-1.2, -w / 2 + .006, -.035), (1.2, w / 2 - .006, .032), PLK, M, bev=0, along="X", g=.12, b=.08)
        y += w
    m.hbox((-1.2, -9.55, 2.6), (1.2, 9.55, 3.0))
    for sg in (-1, 1):                                       # 欄干
        x = sg * 1.12
        ps = [-9.35 + 18.7 * i / 8 for i in range(9)]
        for i, y in enumerate(ps):
            lean = m.u(-.015, .02) * sg
            beam((x, y, 2.55 + sag(y)), (x + lean, y, 4.02 + sag(y)), .10, .10, up=(0, 1, 0))
            if i % 2 == 0 and 0 < i < 8:
                beam((x + sg * .62, y, 2.48), (x + sg * .04, y, 3.62), .07, .08, up=(0, 1, 0))
                beam((sg * .8, y, 2.50), (x + sg * .70, y, 2.50), .10, .12)
                m.hook(x + sg * .6, y, 2.5)
        for a, b in zip(ps, ps[1:]):
            beam((x + m.u(-.01, .01), a - .02, 4.04 + sag(a)), (x + m.u(-.01, .01), b + .02, 4.04 + sag(b)), .13, .085)
            beam((x, a, 3.55 + sag(a)), (x, b, 3.55 + sag(b)), .05, .11)
            beam((x - sg * .0, a, 3.12 + sag(a)), (x, b, 3.12 + sag(b)), .04, .16)
        m.hbox((x - .06, -9.4, 3.0), (x + .06, 9.4, 4.08))
        m.ledges.append(((x, -9.4, 4.08), (x, 9.4, 4.08)))
    m.hbox((-1.1, -4.6, 2.35), (1.1, 4.6, 2.6))
    for x in (-.98, .98):
        for sg in (-1, 1):
            m.hull([(x + dx, y, z) for dx in (-.1, .1) for y, z in ((sg * 8.9, -.2), (sg * 8.6, -.2), (sg * 4.8, 2.6), (sg * 4.4, 2.6))])
    m.hook(0, 0, 2.4)
    m.hook(0, 4.6, 2.4)
    m.hook(0, -4.6, 2.4)
    m.pch(0, 0, 3)
    return m


# ------------------------------------------------------------------ 遠景の家並み
def farhouse(name, seed, conf):
    """12x40 の家列。壁・屋根・窓の暗がりだけ。60m 以遠用"""
    m = MB(seed)
    m.drips = []
    y = -20.0
    walls = ["PlasterLime_Cream", "PlasterLime_Ochre", "PlasterLime_Sage", "PlasterLime_Rose"][conf % 4:] + ["PlasterLime_Cream"]
    widths = []
    while y < 20 - 1e-6:
        w = m.u(6.2, 9.5)
        if 20 - y - w < 5.5:
            w = 20 - y
        if w > 11:
            w /= 2
        widths.append((y, y + w))
        y += w
    for i, (a, b) in enumerate(widths):
        gable = (i + conf) % 3 != 0
        ez = float(m.r.choice([6.2, 8.8, 8.8, 9.6])) + m.u(-.3, .3)
        d0, d1 = -6 + m.u(0, .9), 6 - m.u(0, .8)
        w = b - a
        yc = (a + b) / 2
        mat = walls[int(m.r.integers(0, 2))]
        rf = "RoofClay" if m.r.random() < .72 else "RoofSlate"
        rise = min(w / 2 * 1.22, 13.0 - ez) if gable else min(4.4 + m.u(-.4, .4), 13.0 - ez)
        t = m.u(.75, 1)
        for x, sx in ((d1, 1), (d0, -1)):
            P = [(x, a, -1), (x, b, -1), (x, b, ez), (x, a, ez)] + ([(x, yc, ez + rise)] if gable else [])
            m.add(P, [(0, 1, 2, 3)] + ([(3, 2, 4)] if gable else []), mat, out=(sx, 0, 0), tint=t, g=.1)
        for yy, sy in ((a, -1), (b, 1)):
            xm = (d0 + d1) / 2
            P = [(d0, yy, -1), (d1, yy, -1), (d1, yy, ez), (d0, yy, ez)] + ([] if gable else [(xm, yy, ez + rise)])
            m.add(P, [(0, 1, 2, 3)] + ([] if gable else [(3, 2, 4)]), mat, out=(0, sy, 0), tint=t * .95)
        e, th = .45, .22
        if gable:
            k = rise / (w / 2)
            for sy, yy in ((-1, a + .02), (1, b - .02)):
                q = [(yy + sy * e * .3, ez - k * e * .3), (yc, ez + rise)]
                V = [(x, y_, z + dz_) for dz_ in (0, th) for x in (d0 - e, d1 + e) for y_, z in q]
                L = math.hypot(w / 2, rise) / 2
                U = [(0, 0), (0, L), ((d1 - d0) / 2, 0), ((d1 - d0) / 2, L)]
                m.add(V, [(4, 5, 7, 6), (0, 1, 5, 4), (2, 3, 7, 6), (0, 2, 6, 4), (0, 1, 3, 2)], rf, out=[(0, sy, 1), (-1, 0, 0), (1, 0, 0), (0, sy, 0), (0, 0, -1)], tint=t,
                      uvs=[[U[c % 4] for c in f] for f in ((4, 5, 7, 6), (0, 1, 5, 4), (2, 3, 7, 6), (0, 2, 6, 4), (0, 1, 3, 2))])
        else:
            xm = (d0 + d1) / 2
            for sx, xe in ((-1, d0), (1, d1)):
                k = rise / abs(xe - xm)
                q = [(xe + sx * e, ez - k * e), (xm, ez + rise)]
                V = [(x, y_, z + dz_) for dz_ in (0, th) for y_ in (a - .04, b + .04) for x, z in q]
                L = math.hypot(6, rise) / 2
                U = [(0, 0), (0, L), (w / 2, 0), (w / 2, L)]
                fs = ((4, 5, 7, 6), (0, 1, 5, 4), (2, 3, 7, 6), (0, 2, 6, 4), (0, 1, 3, 2))
                m.add(V, fs, rf, out=[(sx, 0, 1), (0, -1, 0), (0, 1, 0), (sx, 0, 0), (0, 0, -1)], tint=t, uvs=[[U[c % 4] for c in f] for f in fs])
        for yy, sy in ((a, -1), (b, 1)):
            if abs(yy) < 19.9:
                continue
            for z in (1.0, 4.1, 6.9):
                for j in range(4):
                    if z + 1.5 < ez and m.r.random() < .7:
                        x_ = d0 + (d1 - d0) * (j + .5) / 4 + m.u(-.4, .4)
                        m.add([(x_ - .42, yy + sy * .05, z), (x_ + .42, yy + sy * .05, z), (x_ + .42, yy + sy * .05, z + 1.25), (x_ - .42, yy + sy * .05, z + 1.25)], [(0, 1, 2, 3)],
                              LIT if m.r.random() < .15 else "GlassWindow", out=(0, sy, 0), tint=1, uvs=[[(0, 0), (1, 0), (1, 1), (0, 1)]])
        # 木組みの帯と窓 (前後)
        for x, sx in ((d1, 1), (d0, -1)):
            xo = x + sx * .05
            for z in (3.0, 5.8, 8.6):
                if z < ez + .1:
                    m.add([(xo, a, z), (xo, b, z), (xo, b, z + .25), (xo, a, z + .25)], [(0, 1, 2, 3)], "TimberOak", out=(sx, 0, 0), along="Y")
            n = max(2, int(w / 2.3))
            for z in (1.0, 4.1, 6.9):
                if z + 1.3 > ez:
                    continue
                for j in range(n):
                    if m.r.random() < .12:
                        continue
                    y_ = a + w * (j + .5) / n + m.u(-.15, .15)
                    lit = m.r.random() < .2
                    m.add([(xo, y_ - .42, z), (xo, y_ + .42, z), (xo, y_ + .42, z + 1.25), (xo, y_ - .42, z + 1.25)], [(0, 1, 2, 3)], LIT if lit else "GlassWindow", out=(sx, 0, 0), tint=1,
                          uvs=[[(0, 0), (1, 0), (1, 1), (0, 1)]])
        cx, cy = m.u(-3, 3), (yc + m.u(.8, 1.6)) if gable else m.u(a + 1.2, b - 1.2)
        zt = ez + rise * .8 + 1.1
        m.box((cx - .4, cy - .35, ez + .5), (cx + .4, cy + .35, zt), "BrickOld", skip="z")
        m.hull([(x, y_, z) for x in (d0, d1) for y_ in (a, b) for z in (-1, ez)])
        m.hull([(x, y_, ez) for x in (d0, d1) for y_ in (a, b)] + ([(x, yc, ez + rise) for x in (d0, d1)] if gable else [((d0 + d1) / 2, y_, ez + rise) for y_ in (a, b)]))
    return m


# ------------------------------------------------------------------ 出力
N20 = [(0, 20, 0), (0, -20, 0)]
ITEMS = {
    "SM_Weir_Seg": (lambda n: seg(n, 11, VAR_A), dict(neigh=N20), dict(wall="Stone", floor="Stone", flags=[])),
    "SM_Weir_Seg_B": (lambda n: seg(n, 12, VAR_B), dict(neigh=N20), dict(wall="Stone", floor="Stone", flags=[])),
    "SM_Weir_Gate": (lambda n: gate(n, 13), dict(neigh=N20), dict(wall="Stone", floor="Stone", flags=[])),
    "SM_Weir_Crown": (lambda n: crown(n, 14), dict(neigh=N20, damp_amt=0, ao=1.2, ground=-99), dict(wall="Stone", floor="Stone", flags=[])),
    "SM_Weir_Winch": (lambda n: winch(n, 15), dict(damp_amt=.2, damp=1.5, ao=1.5), dict(wall="Stone", floor="Metal", flags=[])),
    "SM_Weir_Far": (lambda n: far(n, 16), dict(neigh=[(0, 100, 0), (0, -100, 0)], ao=1.6, rays=40, floor_ao=.6), dict(wall="Stone", floor="Stone", flags=[])),
    "SM_Aqueduct_Bay": (lambda n: aqueduct(n, 21), dict(neigh=[(0, 10, 0), (0, -10, 0)], damp=5), dict(wall="Stone", floor="Stone", flags=[])),
    "SM_Aqueduct_End": (lambda n: aq_end(n, 22), dict(damp=5), dict(wall="Stone", floor="Stone", flags=[])),
    "SM_Bridge_Stone": (lambda n: bridge_stone(n, 23), dict(ground=-5, damp=1.6, damp_amt=.9, ao=1.8), dict(wall="Stone", floor="Stone", flags=[])),
    "SM_Bridge_Foot": (lambda n: bridge_foot(n, 24), dict(damp=1.2, damp_amt=.5, ao=1.0), dict(wall="Wood", floor="Wood", flags=[])),
    "SM_FarHouse_A": (lambda n: farhouse(n, 31, 0), dict(damp=2, ao=3), dict(wall="Plaster", floor="Roof", flags=[])),
    "SM_FarHouse_B": (lambda n: farhouse(n, 38, 1), dict(damp=2, ao=3), dict(wall="Plaster", floor="Roof", flags=[])),
    "SM_FarHouse_C": (lambda n: farhouse(n, 35, 2), dict(damp=2, ao=3), dict(wall="Plaster", floor="Roof", flags=[])),
    "SM_FarHouse_D": (lambda n: farhouse(n, 47, 3), dict(damp=2, ao=3), dict(wall="Plaster", floor="Roof", flags=[])),
}
EXTRA = {"SM_Weir_Gate": {"leaf": [1.9, 0, 24.0], "waterfall": [-3.9, 0, 23.5]}, "SM_Weir_Seg": {}, }


def build(name, rays=None):
    f, kw, info = ITEMS[name]
    m = f(name)
    if rays:
        kw = dict(kw, rays=rays)
    ob = finalize(m, name, **kw)
    if name.startswith("SM_FarHouse"):
        print("  dead uv", name, fix_dead_uv(ob, lambda n: next((v for k, v in TILE.items() if n.startswith("MI_" + k)), 2.0)))
    return ob, m, info


def export(name):
    ob, m, info = build(name)
    cols = [ucx_hull(name, h, i) for i, h in enumerate(m.hulls)]
    r = export_fbx(ob, name, cols, sub="Env")
    lo, hi = bounds(ob)
    d = dict(info, hooks=[ue_loc(p) for p in m.hooks], perch=[ue_loc(p) for p in m.perch], ledges=[[ue_loc(a), ue_loc(b)] for a, b in m.ledges],
             tris=r["tris"], size=[round((hi[i] - lo[i]) * 100, 1) for i in range(3)])
    if m.climb:
        d["climb"] = [[list(q) for q in (map(min, ue_loc(a), ue_loc(b)), map(max, ue_loc(a), ue_loc(b)))] for a, b in m.climb]
    if EXTRA.get(name):
        d["attach"] = {k: ue_loc(v) for k, v in EXTRA[name].items()}
    print(name, "tris", r["tris"], "verts", r["verts"], "ucx", len(cols), "size", d["size"], "slots", r["slots"], flush=True)
    for c in cols + [ob]:
        me = c.data
        bpy.data.objects.remove(c)
        bpy.data.meshes.remove(me)
    return d


def write_kit(new):
    import json
    p = DATA / "kit" / "gen_weir.json"
    old = json.loads(p.read_text()) if p.exists() else {}
    old.update(new)
    write_json("kit/gen_weir.json", {k: old[k] for k in ITEMS if k in old})


# ------------------------------------------------------------------ プレビュー
def place(src, loc, rz=0):
    o = bpy.data.objects.new(src.name + "_i", src.data)
    o.location = loc
    o.rotation_euler = (0, 0, rz)
    return link(o)


def shots(names, res, samples):
    reset(1)
    cache = {}

    def S(n):
        if n not in cache:
            cache[n] = build(n, rays=12)[0]
            cache[n].location = (0, 0, -3000)
        return cache[n]
    W, H = res, round(res * 9 / 16)
    world_sky(18, -52, .20, 1.0)
    bpy.context.scene.view_settings.exposure = -.1
    grd = mesh_obj("G", [(-400, -400, 0), (139, -400, 0), (139, -39, 0), (-400, -39, 0), (-400, -21, 0), (139, -21, 0), (139, 400, 0), (-400, 400, 0)], [(0, 1, 2, 3), (4, 5, 6, 7)], pv_mat("MI_Cobble"))
    uv_box(grd, 2.0)
    grd.data.color_attributes.new("Col", "BYTE_COLOR", "POINT")
    grd.data.color_attributes[0].data.foreach_set("color", [1, .1, .1, .8] * 8)
    wt = mesh_obj("W", [(-400, -39, -5), (139, -39, -5), (139, -21, -5), (-400, -21, -5)], [(0, 1, 2, 3)], pv_mat("MI_Water"))
    out = []
    X = 140

    def weir():
        for i in range(13):
            y = -120 + 20 * i
            n = "SM_Weir_Gate" if y in (-40, 80) else ("SM_Weir_Seg" if (i * 5 // 2) % 2 else "SM_Weir_Seg_B")
            place(S(n), (X, y, 0))
            place(S("SM_Weir_Crown"), (X, y, 92))
            if i % 3 == 1:
                place(S("SM_Weir_Winch"), (X, y, 92))
        for k in (-1, 1):
            a = k * math.radians(5.6)
            for j in range(2):
                a = k * math.radians(2.76 + 5.52 * j)
                q = Vector((X, k * 130.0)) if j == 0 else q
                d = Vector((-math.sin(a), math.cos(a))) * k
                place(S("SM_Weir_Far"), (*(q + d * 50), 0), a)
                q = q + d * 100
    if any(n in names for n in ("market", "roof", "foot", "wall", "gallery", "gate", "crown", "under", "close")):
        weir()
    if any(n in names for n in ("market", "roof", "aq", "aqtop")):
        for i in range(12):
            place(S("SM_Aqueduct_Bay"), (95, -55 + 10 * i, 0))
        place(S("SM_Aqueduct_End"), (95, 65, 0))
        place(S("SM_Aqueduct_End"), (95, -65, 0), math.pi)
    if any(n in names for n in ("market", "roof", "foot")):
        for n, p in (("SM_FarHouse_A", (60, 30, 0)), ("SM_FarHouse_B", (70, -65, 0)), ("SM_FarHouse_C", (25, 52, 0)), ("SM_FarHouse_D", (38, -68, 0))):
            place(S(n), p, math.pi / 2 if n[-1] in "CD" else 0)
        place(S("SM_Bridge_Stone"), (-20 + 50, -30, 0))
        place(S("SM_Bridge_Foot"), (75, -30, 0))
    if "bridges" in names:
        place(S("SM_Bridge_Stone"), (0, -30, 0))
        place(S("SM_Bridge_Foot"), (16, -30, 0))
        place(S("SM_FarHouse_B"), (34, -58, 0), math.pi / 2)
    if "far" in names:
        for i, c in enumerate("ABCD"):
            place(S("SM_FarHouse_" + c), (60, -60 + 41 * i, 0), math.pi * (i % 2))
    CAM = {
        "market": ((-4, 1, 1.65), (100, -9, 36), 20), "roof": ((48, 58, 24), (140, -60, 40), 20), "wall": ((118, -7, 1.65), (139, 6, 22), 16),
        "close": ((138.9, -3.2, 31.6), (140.9, 1.6, 33.6), 20), "gallery": ((138.4, -7.6, 23.65), (139.3, 6, 24.2), 18), "under": ((131, 16, 30), (139, 2, 43), 24),
        "gate": ((106, -26, 24), (140, -41, 38), 20), "crown": ((141.3, -33, 93.75), (143.0, 10, 94.3), 18), "foot": ((66, -21.5, 1.0), (76, -31, 1.6), 22),
        "aq": ((80, -18, 1.65), (95, 8, 15), 18), "aqtop": ((94, -14, 31.8), (96, 30, 28.5), 22),
        "bridges": ((-15, -22, -1.85), (4, -31.5, -1.2), 20), "far": ((0, 0, 1.65), (60, 0, 6), 22),
    }
    for n in names:
        c = CAM[n]
        camera(c[0], c[1], c[2], clip=(.05, 5000))
        out.append(render(PREVIEW / f"weir_{n}.png", samples, (W, H)))
        print("shot", n, flush=True)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--only")
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--shots")
    ap.add_argument("--res", type=int, default=800)
    ap.add_argument("--samples", type=int, default=20)
    a = ap.parse_args()
    if a.shots or a.preview:
        ns = (a.shots or "market,wall,gallery,aq,bridges,gate").split(",")
        contact(shots(ns, a.res, a.samples), "sheet_" + "_".join(ns)[:60] + ".png", cols=2 if len(ns) > 1 else 1, width=min(1400, a.res * 2))
        return
    reset(1)
    names = a.only.split(",") if a.only else list(ITEMS)
    write_kit({n: export(n) for n in names})


if __name__ == "__main__":
    main()
