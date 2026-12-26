"""家並みキット: SM_House_A..N / SM_Warehouse_A, B

使い方: python gen_houses.py [--preview] [--only A,C,WA] [--street] [--closeup]
  引数なし   = 全棟を FBX + UCX + Data/kit/gen_houses.json へ書き出す
  --preview  = 書き出さず単体の見本画像だけ撮る   --street = 通りに並べて目の高さと屋根の上から撮る

仕組み: 壁は「正面から見た平面座標 (u, z, n)」を持つ Fr の上に、柱・梁・筋交い・窓・扉を部品として置く。
各階の割り付けは 1 文字 = 1 間 の文字列で書く (BAY を参照)。屋根は平面の最小値 + 棟のたるみで作る。
面ごとに頂点を分けるので平らな面の法線は正確。壁の裏など見えない面は作らない (閉じた立体ではない)。
"""
import json
import math
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from twlib import *  # noqa: E402,F401,F403
import bpy  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Vector  # noqa: E402
from mathutils.bvhtree import BVHTree  # noqa: E402

A3 = np.array
UPZ = A3((0.0, 0.0, 1.0))

# スロットの略号 → (材質名, テクスチャ, 1枚の実寸m, 貼り方)
SLOT = {
    "cream": ("MI_PlasterLime_Cream", "PlasterLime", 3.0, "w"), "ochre": ("MI_PlasterLime_Ochre", "PlasterLime", 3.0, "w"),
    "rose": ("MI_PlasterLime_Rose", "PlasterLime", 3.0, "w"), "sage": ("MI_PlasterLime_Sage", "PlasterLime", 3.0, "w"),
    "slatep": ("MI_PlasterLime_Slate", "PlasterLime", 3.0, "w"), "white": ("MI_PlasterLime", "PlasterLime", 3.0, "w"),
    "worn": ("MI_PlasterWorn", "PlasterWorn", 3.0, "w"), "oak": ("MI_TimberOak", "TimberOak", 2.0, "g"),
    "plank": ("MI_WoodPlank", "WoodPlank", 2.0, "g"), "clay": ("MI_RoofClay", "RoofClay", 2.0, "r"),
    "slate": ("MI_RoofSlate", "RoofSlate", 2.0, "r"), "rubble": ("MI_StoneRubble", "StoneRubble", 2.5, "w"),
    "ashlar": ("MI_StoneAshlar", "StoneAshlar", 4.0, "w"), "trim": ("MI_StoneTrim", "StoneTrim", 2.0, "w"),
    "brick": ("MI_BrickOld", "BrickOld", 2.0, "w"), "iron": ("MI_IronForged", "IronForged", 1.0, "w"),
    "oxide": ("MI_WoodPaint_Oxide", "WoodPaint", 1.5, "p"), "teal": ("MI_WoodPaint_Teal", "WoodPaint", 1.5, "p"),
    "bottle": ("MI_WoodPaint_Bottle", "WoodPaint", 1.5, "p"), "ivory": ("MI_WoodPaint_Ivory", "WoodPaint", 1.5, "p"),
    "madder": ("MI_CanvasCloth_Madder", "CanvasCloth", 1.0, "w"), "raw": ("MI_CanvasCloth_Raw", "CanvasCloth", 1.0, "w"),
    "glass": ("MI_GlassWindow", "GlassWindow", 1.0, "1"), "lit": ("MI_GlassLit", "GlassLit", 1.0, "1"),
}
# 瓦 1 枚の内側だけの UV 窓 (棟瓦と煙突の壺に使う)
TILE_UV = {
    "clay": [(.42, .547), (.475, .332), (.559, .334), (.775, .4), (.064, .17), (.893, .299), (.129, .324), (.795, .613), (.67, .545), (.516, .408), (.273, .26)],
    "slate": [(.881, .686), (.336, .244), (.633, .109), (.77, .799), (.084, .457), (.527, .795), (.59, .826), (.455, .104), (.029, .748)],
}


def unit(v):
    return v / (math.sqrt(float(v @ v)) or 1.0)


def clip(poly, a, b, c):
    """凸多角形を a*x + b*y <= c で切る"""
    out = []
    for i, p in enumerate(poly):
        q = poly[(i + 1) % len(poly)]
        dp, dq = a * p[0] + b * p[1] - c, a * q[0] + b * q[1] - c
        if dp <= 1e-7:
            out.append(p)
        if (dp < -1e-7 and dq > 1e-7) or (dp > 1e-7 and dq < -1e-7):
            t = dp / (dp - dq)
            out.append((p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t))
    r = []
    for p in out:
        if not r or abs(p[0] - r[-1][0]) + abs(p[1] - r[-1][1]) > 1e-5:
            r.append(p)
    if len(r) > 1 and abs(r[0][0] - r[-1][0]) + abs(r[0][1] - r[-1][1]) <= 1e-5:
        r.pop()
    return r if len(r) > 2 and area(r) > 1e-4 else []


def area(p):
    return abs(sum(p[i][0] * p[i - 1][1] - p[i - 1][0] * p[i][1] for i in range(len(p)))) / 2


class Fr:
    """壁面の局所座標。o = 原点(平面位置), n = 外向き水平法線。u は外から見て右向き"""

    def __init__(s, o, n):
        s.o = A3((o[0], o[1], 0.0), float)
        s.n = unit(A3((n[0], n[1], 0.0), float))
        s.u = np.cross(UPZ, s.n)

    def __call__(s, u, z, n=0.0):
        return s.o + s.u * u + s.n * n + A3((0.0, 0.0, z))

    def inv(s, p):
        d = A3(p, float) - s.o
        return float(d @ s.u), float(p[2]), float(d @ s.n)

    def sub(s, u, n, deg):
        """(u, n) を軸に deg 度だけ外へ回した小さな座標系 (開いた扉や鎧戸)"""
        a = math.radians(deg)
        f = Fr((0, 0), s.n * math.cos(a) + s.u * math.sin(a))
        f.o = s(u, 0, n)
        return f


class MB:
    """頂点・UV・頂点カラーを直接積む軽量メッシュビルダー"""
    lean = 0.0                                          # この高さより上の梁は面取りを省く

    def __init__(s, seed):
        s.v, s.f, s.uv, s.m, s.sm, s.c, s.slots = [], [], [], [], [], [], []
        s.R = np.random.default_rng(seed)

    def rnd(s, a=0.0, b=1.0):
        return float(s.R.uniform(a, b))

    def slot(s, k):
        if k not in s.slots:
            s.slots.append(k)
        return s.slots.index(k)

    def face(s, pts, uvs, mat, out=None, g=0.0, b=0.0, a=0.7, k=1.0, smooth=False):
        """g/b は数値か頂点ごとの列。k = AO に掛ける係数 (鉄物を暗く見せる)"""
        pts = [A3(p, float) for p in pts]
        n = len(pts)
        g = [g] * n if not hasattr(g, "__len__") else list(g)
        b = [b] * n if not hasattr(b, "__len__") else list(b)
        k = [k] * n if not hasattr(k, "__len__") else list(k)
        if out is not None:
            nm = sum((np.cross(pts[i] - pts[0], pts[(i + 1) % n] - pts[0]) for i in range(1, n - 1)), np.zeros(3))
            if nm @ A3(out, float) < 0:
                pts, uvs, g, b, k = pts[::-1], list(uvs)[::-1], g[::-1], b[::-1], k[::-1]
        i0 = len(s.v)
        s.v += pts
        s.c += [(g[i], b[i], a, k[i]) for i in range(n)]
        s.f.append(list(range(i0, i0 + n)))
        s.uv += [tuple(q) for q in uvs]
        s.m.append(s.slot(mat))
        s.sm.append(smooth)

    def grid(s, rows, uvs, mat, g=0.0, b=0.0, a=0.7, k=1.0, close=False, out=None):
        """頂点を共有する滑らかな面。rows[i][j] の格子"""
        i0, w, h = len(s.v), len(rows[0]), len(rows)
        P = [A3(p, float) for r in rows for p in r]
        s.v += P
        s.c += [(g, b, a, k)] * len(P)
        flip = False
        if out is not None:
            nm = np.cross(P[1] - P[0], P[w] - P[0])
            flip = nm @ A3(out(P[0]) if callable(out) else out, float) < 0
        m = s.slot(mat)
        for i in range(h - 1):
            for j in range(w - (0 if close else 1)):
                q = [(i, j), (i, j + 1), (i + 1, j + 1), (i + 1, j)]
                if flip:
                    q = q[::-1]
                s.f.append([i0 + x * w + (y % w) for x, y in q])
                s.uv += [uvs[x][y] for x, y in q]
                s.m.append(m)
                s.sm.append(True)

    # ---- UV
    def uvo(s, mat):
        """部品ごとの UV のずらし"""
        kind = SLOT[mat][3]
        if kind == "p":
            return (int(s.rnd(0, 7)) / 7.0, s.rnd())
        return (s.rnd(), s.rnd()) if kind == "g" else (0.0, 0.0)

    def uvq(s, mat, L, A, off):
        """長手 L, 横 A (m) → UV。塗装木は板目が V 方向なので入れ替える"""
        _, _, t, kind = SLOT[mat]
        if kind == "p":
            return (off[0] + A / t, off[1] + L / t)
        return (off[0] + L / t, off[1] + A / t)

    def obox(s, c, ax, h, mat, grain=0, skip="", ch=0.0, **kw):
        """向き付きの箱。ax = 3 軸, h = 半寸, skip = 省く面 ('0-','0+' を空白区切り)"""
        ax = [A3(a, float) for a in ax]
        c = A3(c, float)
        sk = skip.split()
        off = s.uvo(mat)
        kind = SLOT[mat][3]
        for i in range(3):
            j, k = [q for q in range(3) if q != i]
            for sg in (-1, 1):
                if f"{i}{'+' if sg > 0 else '-'}" in sk:
                    continue
                pts, uvs = [], []
                for p, q in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
                    P = c + ax[i] * (sg * h[i]) + ax[j] * (p * h[j]) + ax[k] * (q * h[k])
                    pts.append(P)
                    if kind in "gp":
                        l, a = (p * h[j], q * h[k]) if (grain == j or (grain != k)) else (q * h[k], p * h[j])
                        uvs.append(s.uvq(mat, l, a + i * 0.13 if kind == "g" else a, off))
                    elif kind == "1":
                        uvs.append(((p + 1) / 2, (q + 1) / 2))
                    else:
                        d = np.abs(ax[i] * sg)
                        t = SLOT[mat][2]
                        uvs.append((P[1] / t, P[2] / t) if d[0] > max(d[1], d[2]) else
                                   ((P[0] / t, P[2] / t) if d[1] > d[2] else (P[0] / t, P[1] / t)))
                s.face(pts, uvs, mat, ax[i] * sg, **kw)

    def fbox(s, F, u0, u1, z0, z1, n0, n1, mat, grain=None, skip="2-", **kw):
        """壁座標の箱。軸 0=u 1=z 2=n。既定で壁側の面を省く"""
        if grain is None:
            grain = 0 if (u1 - u0) >= (z1 - z0) else 1
        kw.setdefault("a", s.rnd(0.3, 1.0))
        dz = 0.002 * abs(float(F.n[1]))                 # 角で回り込む蛇腹どうしの天端を同一平面にしない
        z0, z1 = z0 + dz, z1 + dz
        s.obox(F((u0 + u1) / 2, (z0 + z1) / 2, (n0 + n1) / 2), (F.u, UPZ, F.n),
               (abs(u1 - u0) / 2, abs(z1 - z0) / 2, abs(n1 - n0) / 2), mat, grain, skip, **kw)

    def beam(s, F, pts, w, n1=0.0, n0=-0.07, mat="oak", ch=0.012, caps=(True, True), g=0.1, b=0.0, a=None, k=1.0, bow=None):
        """壁面に沿う角材。pts = (u, z) の折れ線。手斧仕上げのように幅と面をわずかに狂わせる"""
        pts = [A3(p, float) for p in pts]
        L = sum(math.dist(pts[i], pts[i + 1]) for i in range(len(pts) - 1))
        if L < 0.05:
            return
        if len(pts) == 2 and L > 1.6 and bow is None:
            d = (pts[1] - pts[0]) / L
            t = s.rnd(0.35, 0.65)
            pts = [pts[0], pts[0] + d * (L * t) + A3((-d[1], d[0])) * s.rnd(-0.012, 0.012), pts[1]]
        a = s.rnd(0.25, 1.0) if a is None else a
        if s.lean and pts[0][1] + pts[-1][1] > s.lean * 2:
            ch = 0.0
        off = s.uvo(mat)
        rows, acc, l = [], [], 0.0
        for i, p in enumerate(pts):
            d0 = unit(pts[i] - pts[i - 1]) if i else unit(pts[1] - pts[0])
            d1 = unit(pts[i + 1] - pts[i]) if i < len(pts) - 1 else d0
            t = unit(d0 + d1)
            q = A3((-t[1], t[0])) / max(0.5, float(t @ d1))
            l += math.dist(pts[i], pts[i - 1]) if i else 0
            ww = w * s.rnd(0.94, 1.05) / 2
            nn = n1 + s.rnd(-0.004, 0.004)
            sec = [(-ww, n0), (-ww, nn - ch), (-ww + ch, nn), (ww - ch, nn), (ww, nn - ch), (ww, n0)] if ch > 0 else \
                  [(-ww, n0), (-ww, nn), (ww, nn), (ww, n0)]
            rows.append([F(p[0] + q[0] * e, p[1] + q[1] * e, n) for e, n in sec])
            acc.append(l)
        per = [0.0]
        for i in range(1, len(rows[0])):
            per.append(per[-1] + math.dist(rows[0][i], rows[0][i - 1]))
        if SLOT[mat][3] == "p":                       # 塗装板の継ぎ目線を梁に出さない
            per = [0.015 + q / per[-1] * 0.18 for q in per]
        for i in range(len(rows) - 1):
            cen = (sum(rows[i]) + sum(rows[i + 1])) / (2 * len(rows[0]))
            for j in range(len(rows[0]) - 1):
                q = [rows[i][j], rows[i + 1][j], rows[i + 1][j + 1], rows[i][j + 1]]
                uv = [s.uvq(mat, acc[i], per[j], off), s.uvq(mat, acc[i + 1], per[j], off),
                      s.uvq(mat, acc[i + 1], per[j + 1], off), s.uvq(mat, acc[i], per[j + 1], off)]
                mid = sum(q) / 4 - cen
                s.face(q, uv, mat, mid, g=g, b=b, a=a, k=k)
        for e, row, sg in ((caps[0], rows[0], -1), (caps[1], rows[-1], 1)):
            if e:
                d = pts[1] - pts[0] if sg < 0 else pts[-1] - pts[-2]
                o = (F.u * d[0] + UPZ * d[1]) * sg
                s.face(row, [s.uvq(mat, F.inv(p)[0] * 0.5, F.inv(p)[2] + F.inv(p)[1] * 0.5, off) for p in row], mat, o, g=g + 0.15, b=b, a=a * 0.8, k=k)

    def patch(s, F, poly, n, mat, inset=0.13, g=0.26, gi=0.05, bulge=0.012, b=0.0, a=0.7, k=1.0, seam=False):
        """壁の 1 区画。縁を一回り内側に割って、隅の汚れと漆喰のふくらみを出す"""
        t = SLOT[mat][2]
        ou = (F.o[0] * 0.37 + F.o[1] * 0.61 + F.n[0] * 1.3 + F.n[1] * 0.7)
        uv = lambda p: ((p[0] + ou) / t, p[1] / t)
        zg = lambda z, e: min(1.0, e + max(0.0, 1.0 - z / 1.0) ** 1.5 * 0.55)
        zb = lambda z: min(1.0, b + max(0.0, 1.0 - (z + 0.1) / 0.9) * 0.5)
        ar, m = area(poly), len(poly)
        cx, cz = sum(p[0] for p in poly) / m, sum(p[1] for p in poly) / m
        mn = min(math.dist(poly[i], poly[i - 1]) for i in range(m))
        P0 = [F(p[0], p[1], n) for p in poly]
        G0 = [zg(p[1], g) for p in poly]
        B0 = [zb(p[1]) for p in poly]
        ko = -1.0 if seam else k                        # 負 = 帯の裏などに隠れた縁。確定時に内側の AO へ合わせる
        if ar < 0.35 or mn < inset * 2.4:
            s.face(P0, [uv(p) for p in poly], mat, F.n, g=G0, b=B0, a=a, k=ko)
            return
        inn = []
        for i, p in enumerate(poly):
            d0, d1 = unit(A3(poly[i - 1]) - A3(p)), unit(A3(poly[(i + 1) % m]) - A3(p))
            bi = d0 + d1
            sn = max(0.35, abs(d0[0] * d1[1] - d0[1] * d1[0]))
            q = A3(p) + bi * (inset / sn)
            inn.append((float(q[0]), float(q[1])))
        P1 = [F(p[0], p[1], n + s.rnd(-bulge * 0.3, bulge)) for p in inn]
        G1 = [zg(p[1], gi) for p in inn]
        for i in range(m):
            j = (i + 1) % m
            s.face([P0[i], P0[j], P1[j], P1[i]], [uv(poly[i]), uv(poly[j]), uv(inn[j]), uv(inn[i])], mat, F.n,
                   g=[G0[i], G0[j], G1[j], G1[i]], b=[B0[i], B0[j], zb(inn[j][1]), zb(inn[i][1])], a=a, k=[ko, ko, k, k])
        s.face(P1, [uv(p) for p in inn], mat, F.n, g=G1, b=[zb(p[1]) for p in inn], a=a, k=k)

    def tube(s, path, r, mat, seg=6, a=0.6, k=1.0, g=0.2, caps=False):
        P = [A3(p, float) for p in path]
        rows, uvs, l = [], [], 0.0
        ref = None
        off = s.uvo(mat)
        for i, p in enumerate(P):
            t = unit((P[i] - P[i - 1] if i else P[1] - P[0]) + (P[i + 1] - P[i] if i < len(P) - 1 else P[-1] - P[-2]))
            x = np.cross(t, UPZ if abs(t[2]) < 0.9 else A3((1.0, 0, 0))) if ref is None else ref - t * float(ref @ t)
            x = unit(x)
            ref = x
            y = np.cross(t, x)
            l += math.dist(P[i], P[i - 1]) if i else 0
            rr = r[i] if hasattr(r, "__len__") else r
            rows.append([p + x * (rr * math.cos(TAU * q / seg)) + y * (rr * math.sin(TAU * q / seg)) for q in range(seg + 1)])
            uvs.append([s.uvq(mat, l, q * 0.18 / seg, off) for q in range(seg + 1)])
        s.grid(rows, uvs, mat, g=g, a=a, k=k, out=lambda p0: p0 - P[0])
        if caps:
            for row, d in ((rows[0], P[0] - P[1]), (rows[-1], P[-1] - P[-2])):
                s.face(row[:-1], [s.uvq(mat, 0.02 * q, 0.03, off) for q in range(seg)], mat, d, a=a, k=k, g=g)

    def lathe(s, c, prof, mat, seg=8, a=0.6, k=1.0, g=0.2, tile=None, cap=True, b=0.0):
        """縦軸の回転体。prof = [(z, r)]。tile = 瓦 1 枚分の UV 窓"""
        c = A3(c, float)
        o = tile or (s.rnd(), s.rnd())
        rows, uvs, l = [], [], 0.0
        for i, (z, r) in enumerate(prof):
            l += math.dist(prof[i], prof[i - 1]) if i else 0
            rows.append([c + A3((r * math.cos(TAU * q / seg), r * math.sin(TAU * q / seg), z)) for q in range(seg + 1)])
            uvs.append([(o[0] + 0.05 * abs((q / seg * 2) % 2 - 1), o[1] + min(0.026, l * 0.05)) if tile else
                        (o[0] + q / seg * 0.5, o[1] + l * 0.5) for q in range(seg + 1)])
        s.grid(rows, uvs, mat, g=g, b=b, a=a, k=k, out=lambda p0: (p0 - c) * A3((1, 1, 0)))
        if cap and prof[-1][1] > 1e-3:
            s.face(rows[-1][:-1], [uvs[-1][q] for q in range(seg)], mat, UPZ, a=a, k=k, g=g)

    # ---- 確定
    def build(s, name, ao=True):
        me = bpy.data.meshes.new(name)
        me.from_pydata([tuple(map(float, p)) for p in s.v], [], s.f)
        for k in s.slots:
            me.materials.append(pmat(k))
        me.polygons.foreach_set("material_index", s.m)
        me.polygons.foreach_set("use_smooth", s.sm)
        uv = me.uv_layers.new(name="UVMap")
        uv.uv.foreach_set("vector", A3(s.uv, float).ravel())
        me.update()
        ob = link(bpy.data.objects.new(name, me))
        col = np.array([(1.0, g, b, a) for g, b, a, _ in s.c])
        n = len(me.vertices)
        nov = np.empty(n * 3)
        me.vertices.foreach_get("normal", nov)
        nov = nov.reshape(-1, 3)
        if ao:
            K = A3([c[3] for c in s.c])
            v = bake_ao(ob, A3(s.v), nov)
            for f in s.f:
                mk = [i for i in f if K[i] < 0]
                if mk:
                    ins = [v[i] for i in f if K[i] >= 0]
                    q = sum(ins) / len(ins) if ins else 0.62
                    for i in mk:
                        v[i] = max(v[i], q)
            col[:, 0] = v * np.abs(K)
        lay = me.color_attributes.new("Col", "BYTE_COLOR", "POINT")
        # BYTE_COLOR は color(リニア値)で入れると sRGB 変換される。書き出しは LINEAR 指定なのでこのまま正しく戻る
        lay.data.foreach_set("color", np.clip(col, 0, 1).ravel())
        me.color_attributes.active_color = lay
        return ob


def bake_ao(ob, co, no, dist=1.3, rays=22):
    """地面 z=0 を考慮した頂点 AO"""
    tree = BVHTree.FromPolygons([Vector(c) for c in co], [tuple(p.vertices) for p in ob.data.polygons])
    rng = np.random.default_rng(3)
    d = rng.normal(size=(rays, 3))
    d /= np.linalg.norm(d, axis=1, keepdims=True)
    # 同じ場所・同じ向きの頂点は使い回す
    key = {}
    ao = np.empty(len(co))
    for i in range(len(co)):
        kk = (*np.round(co[i], 2), *np.round(no[i], 1))
        if kk in key:
            ao[i] = key[kk]
            continue
        nv = no[i]
        cs = d @ nv
        D = np.where(cs[:, None] < 0, -d, d)
        cs = np.abs(cs)
        o = Vector(co[i] + nv * 0.012)
        hit = 0.0
        for r, c in zip(D, cs):
            if r[2] < -0.02 and 0 <= o.z < -r[2] * dist:
                hit += c * 0.6
                continue
            h = tree.ray_cast(o, Vector(r), dist)
            if h[3] is not None:
                hit += c * (1.0 - 0.65 * h[3] / dist)
        ao[i] = key[kk] = max(0.12, 1.0 - hit / max(1e-6, cs.sum()))
    return ao


def pmat(k):
    """プレビュー材質。UE の M_World と同じ順序で 汚れ・苔・個体差 を掛ける"""
    name, tex, _, kind = SLOT[k]
    m = bpy.data.materials.get(name)
    if m:
        return m
    tint = (1, 1, 1)
    T = json.loads((DATA / "tints.json").read_text())
    if name in T:
        tint = tuple(T[name])
    have = find_tex(f"T_{tex}_BC") is not None
    if kind == "1" and not have:
        return flat_mat(name, (0.02, 0.028, 0.034), 0.12) if k == "glass" else flat_mat(name, (0.95, 0.42, 0.12), 0.3, emit=0.8)
    if not have:
        base = {"PlasterLime": 0.75, "PlasterWorn": 0.55, "CanvasCloth": 0.8, "IronForged": 0.08}.get(tex, 0.4)
        tint = tuple(c * base for c in tint)
    if kind == "1":
        return tex_mat(name, tex, vcol=False, emit=2.0 if k == "lit" else 0.0)
    m = tex_mat(name, tex, tint=tint)
    g = G.__new__(G)
    g.mat, g.t = m, m.node_tree
    bsdf = next(n for n in g.t.nodes if n.type == "BSDF_PRINCIPLED")
    lk = bsdf.inputs["Base Color"].links
    col = lk[0].from_socket if lk else tuple(bsdf.inputs["Base Color"].default_value)
    at = g.node("ShaderNodeVertexColor", layer_name="Col")
    sp = g.node("ShaderNodeSeparateColor")
    g.put(sp.inputs[0], at.outputs[0])
    nz = g.noise(g.pos(1.0), 1.6, 5.0, 0.6)
    col = g.mix(col, (0.45, 0.42, 0.38, 1), g.mul(sp.outputs[1], g.ramp(nz, 0.25, 0.65, 0.5, 1.0)), "MULTIPLY")
    v = g.lerp(0.74, 1.10, at.outputs[1])
    col = g.mix(col, g.mix((0, 0, 0, 1), (1.2, 1.2, 1.2, 1), g.mul(v, 0.833)), 1.0, "MULTIPLY")
    ms = g.ramp(g.mul(sp.outputs[2], g.noise(g.pos(1.0), 7.0, 6.0, 0.7)), 0.24, 0.40)
    col = g.mix(col, (0.045, 0.062, 0.018, 1), g.mul(ms, 0.8))
    g.put(bsdf.inputs["Base Color"], col)
    return m


# ================================================================ 建具と軸組
# 1 文字 = 1 間。(幅, 高さ, 腰高)。ここに無い文字は壁で、筋交いの形を表す
BAY = {"w": (0.92, 1.28, 0.95), "W": (1.56, 1.32, 0.92), "v": (0.58, 0.82, 1.15), "t": (1.0, 1.7, 0.6), "d": (1.08, 2.12, 0.12),
       "D": (1.7, 2.35, 0.12), "g": (2.7, 2.75, 0.06), "l": (1.25, 1.95, 0.24), "s": (2.5, 1.75, 0.78), "q": (0.46, 0.6, 1.4)}
WIN = "wWvtsq"


class House:
    def __init__(h, name, seed, wall, timber="oak", stone="rubble", roof="clay", paint=None, lit=0.0, shutters=0.0, apron="..xc", door=None):
        h.name, h.wall, h.tb, h.stone, h.roofm, h.paint, h.plit = name, wall, timber, stone, roof, paint, lit
        h.m = MB(seed)
        h.psh, h.apron, h.doorm = shutters, apron, door or paint or timber
        h.col, h.hooks, h.perch, h.ledges = [], [], [], []
        h.F = {}

    # ---- 窓
    def window(h, F, u, z, w, hh, face=0.012, side=9.0, sash=None, cols=None, rows=None, c=0.062, state=None, sill=True, lit=None):
        """枠・障子・鉛桟・水切り・鎧戸。side = 隣の柱や角までの空き (鎧戸を開ける余地)"""
        m, R = h.m, h.m.rnd
        t = h.tb
        u0, u1, z0, z1 = u - w / 2, u + w / 2, z, z + hh
        a = R(0.3, 1.0)
        lit = (R() < h.plit) if lit is None else lit
        gm = "lit" if lit else "glass"
        B = -0.13
        for q0, q1 in ((u0 - c, u0), (u1, u1 + c)):
            m.fbox(F, q0, q1, z0, z1, B, face, t, 1, "2- 1- 1+", a=a, g=0.2)
        m.fbox(F, u0 - c - 0.01, u1 + c + 0.01, z1, z1 + c, B, face + 0.004, t, 0, "2-", a=a, g=0.2)
        if sill:
            m.fbox(F, u0 - c - 0.035, u1 + c + 0.035, z0 - 0.055, z0, B, 0.066, h.stone if h.sillstone else t, 0, "2-", a=a, g=0.35, b=0.35)
        else:
            m.fbox(F, u0 - c, u1 + c, z0 - c, z0, B, face, t, 0, "2-", a=a, g=0.3)
        sash = sash or (1 if w < 0.7 else (2 if w < 1.25 else (3 if w < 2 else max(3, round(w / 0.5)))))
        cols = cols or (2 if R() < 0.35 else 1)
        rows = rows or (3 if hh > 1.0 else 2)
        gz = -0.096
        fl = R() < 0.5
        uv = [(1, 0), (0, 0), (0, 1), (1, 1)] if fl else [(0, 0), (1, 0), (1, 1), (0, 1)]
        m.face([F(u0, z0, gz), F(u1, z0, gz), F(u1, z1, gz), F(u0, z1, gz)], uv, gm, F.n, a=a)
        st = "closed" if state == "closed" else state
        if st is None and R() < h.psh and w > 0.5:
            st = "open" if side > w / 2 + 0.02 else "none"
            if R() < 0.13:
                st = "closed"
        ajar = R() < 0.10 and st != "closed" and sash == 2
        sw = w / sash
        fm = h.paint if h.paint in ("ivory",) else t
        for i in range(sash):
            a0, a1 = u0 + i * sw, u0 + (i + 1) * sw
            if ajar and i == 0:
                f = F.sub(a0 + 0.01, face - 0.03, -R(14, 38))
                h.sash(f, 0, sw - 0.012, z0 + 0.01, z1 - 0.01, 0.0, cols, rows, fm, a, gm, True)
            else:
                h.sash(F, a0, a1, z0, z1, gz, cols, rows, fm, a, gm, False)
        if st in ("open", "half", "closed"):
            for sg, uh in ((-1, u0 - 0.004), (1, u1 + 0.004)):
                deg = {"open": R(173, 179), "half": R(118, 160), "closed": 0.0}[st]
                if st == "open" and R() < 0.10:
                    deg = R(160, 170)
                h.shutter(F, uh, sg, z0 - 0.015, z1 + 0.02, w / 2, deg)

    sillstone = False

    def sash(h, F, a0, a1, z0, z1, gz, cols, rows, mat, a, gm, free):
        m = h.m
        s, ft, sk = 0.042, gz + 0.034, "2-" if not free else ""
        e = 0.002
        hid = ("", "") if free else (" 0-", " 0+")
        for q, hd in zip(((a0 + e, a0 + s, z0 + e, z1 - e), (a1 - s, a1 - e, z0 + e, z1 - e)), hid):
            m.fbox(F, *q, gz, ft, mat, 1, sk + " 1- 1+" + hd, a=a, g=0.15)
        hid = ("", "") if free else (" 1-", " 1+")
        for q, hd in zip(((a0 + s, a1 - s, z0 + e, z0 + s + 0.008), (a0 + s, a1 - s, z1 - s, z1 - e)), hid):
            m.fbox(F, *q, gz, ft, mat, 0, sk + " 0- 0+" + hd, a=a, g=0.15)
        if free:
            p = [F(a0 + s, z0 + s, 0.016), F(a1 - s, z0 + s, 0.016), F(a1 - s, z1 - s, 0.016), F(a0 + s, z1 - s, 0.016)]
            uv = [(0, 0), (.5, 0), (.5, 1), (0, 1)]
            m.face(p, uv, "glass" if "glass" in m.slots else gm, F.n)
            m.face(p, uv, "glass" if "glass" in m.slots else gm, -F.n)
        w, g = 0.011, gz + 0.013
        iu0, iu1, iz0, iz1 = a0 + s, a1 - s, z0 + s, z1 - s
        for i in range(1, cols):
            c = iu0 + (iu1 - iu0) * i / cols
            m.fbox(F, c - w / 2, c + w / 2, iz0, iz1, gz, g, mat, 1, "2- 1- 1+", a=a, k=0.6)
        for i in range(1, rows):
            c = iz0 + (iz1 - iz0) * i / rows + m.rnd(-0.004, 0.004)
            m.fbox(F, iu0, iu1, c - w / 2, c + w / 2, gz, g, mat, 0, "2- 0- 0+", a=a, k=0.6)

    def shutter(h, F, uh, sg, z0, z1, ws, deg):
        """sg=-1 左吊元 / +1 右吊元。deg 0=閉 180=壁に沿って全開"""
        m, a = h.m, math.radians(deg)
        mat = h.paint or h.tb
        d = F.u * (math.cos(a) * -sg) + F.n * math.sin(a)
        nr = F.u * (math.sin(a) * -sg * -1) * -1 + F.n * -math.cos(a)
        ws = ws - 0.006
        o = F(uh, (z0 + z1) / 2, 0.022 if deg > 5 else 0.010)
        va = m.rnd(0.35, 1.0)
        c = o + d * (ws / 2) + nr * 0.014
        m.obox(c, (d, UPZ, nr), (ws / 2, (z1 - z0) / 2, 0.013), mat, 1, "", a=va, g=0.22, b=0.1)
        if deg > 5:
            H2 = (z1 - z0) / 2
            for zz in (-H2 * 0.68, H2 * 0.68):
                m.obox(c + UPZ * zz + nr * 0.022, (d, UPZ, nr), (ws / 2 - 0.02, 0.045, 0.010), mat, 0, "2-", a=va * 0.9, g=0.3)
            v = unit(d * (ws * 0.8) + UPZ * (H2 * 1.2))
            m.obox(c + nr * 0.0215, (v, np.cross(nr, v), nr), (math.hypot(ws * 0.4, H2 * 0.58), 0.035, 0.0085), mat, 0, "2- 0- 0+", a=va * 0.9, g=0.3)

    def iron(h, F, u0, u1, z0, z1, n0, n1, grain=None):
        """帯鉄。専用スロットが無い家では濡れた黒ずみとして梁材を暗く使う"""
        mt = "iron" if h.has_iron else h.tb
        h.m.fbox(F, u0, u1, z0, z1, n0, n1, mt, grain, "2-", a=0.3, g=0.0 if h.has_iron else 1.0, k=1.0 if h.has_iron else 0.12)

    has_iron = False

    def door(h, F, u, z, w, hh, kind="d", face=0.02, steps=True):
        """板戸: 1 枚ずつ段差のある板, 帯鉄, 引き輪, 敷居と石段"""
        m, R = h.m, h.m.rnd
        u0, u1, z1 = u - w / 2, u + w / 2, z + hh
        c = 0.11 if kind in "dl" else 0.17
        cm = h.stone if h.sillstone else h.tb
        a = R(0.4, 1.0)
        for q0, q1 in ((u0 - c, u0), (u1, u1 + c)):
            m.fbox(F, q0, q1, z - 0.02, z1, -0.22, face, cm, 1, "2- 1+", a=a, g=0.35)
        m.fbox(F, u0 - c - 0.03, u1 + c + 0.03, z1, z1 + c * 1.15, -0.22, face + 0.012, cm, 0, "2-", a=a, g=0.2)
        tr = 0.0
        if kind in "dD" and hh > 2.2:                  # 欄間
            tr = 0.38
            m.fbox(F, u0, u1, z1 - tr - 0.06, z1 - tr, -0.17, -0.05, h.tb, 0, "2- 0- 0+", a=a)
            m.face([F(u0, z1 - tr, -0.13), F(u1, z1 - tr, -0.13), F(u1, z1, -0.13), F(u0, z1, -0.13)], [(0, .3), (1, .3), (1, .7), (0, .7)],
                   "lit" if h.plit else "glass", F.n)
            for i in range(1, 4):
                q = u0 + w * i / 4
                m.fbox(F, q - 0.012, q + 0.012, z1 - tr, z1, -0.13, -0.10, h.tb, 1, "2- 1- 1+", a=a)
            tr += 0.06
        n = max(5, round(w / 0.19))
        leaves = 2 if w > 1.3 else 1
        ds = h.doorm
        zt = z1 - tr
        for i in range(n):
            q0, q1 = u0 + w * i / n + 0.003, u0 + w * (i + 1) / n - 0.003
            nn = -0.135 + R(-0.008, 0.008)
            m.fbox(F, q0, q1, z + R(0.01, 0.025), zt, -0.18, nn, ds, 1, "2- 1+", a=R(0.35, 1.0), g=0.35)
        m.face([F(u0, z, -0.175), F(u1, z, -0.175), F(u1, zt, -0.175), F(u0, zt, -0.175)], [(0, 0), (.1, 0), (.1, .1), (0, .1)], h.tb, F.n, k=0.1, g=1)
        for lf in range(leaves):
            a0, a1 = u0 + w * lf / leaves, u0 + w * (lf + 1) / leaves
            hinge = a0 if lf == 0 else a1
            far = hinge + (a1 - a0) * 0.82 * (1 if lf == 0 else -1)
            for zz in ((z + 0.28, zt - 0.3) if hh < 2.3 else (z + 0.3, (z + zt) / 2 + 0.05, zt - 0.3)):
                h.iron(F, min(hinge, far), max(hinge, far), zz - 0.03, zz + 0.03, -0.14, -0.112)
            hu = a1 - 0.12 if lf == 0 else a0 + 0.12
            zc = z + 1.02
            mt = "iron" if h.has_iron else h.tb
            m.tube([F(hu + 0.055 * math.sin(TAU * q / 8), zc - 0.055 + 0.055 * math.cos(TAU * q / 8), -0.105) for q in range(9)], 0.009, mt, 4,
                   k=1 if h.has_iron else 0.15, g=0 if h.has_iron else 1)
            h.iron(F, hu - 0.03, hu + 0.03, zc - 0.03, zc + 0.05, -0.14, -0.118)
        if steps and z < 0.5 and z > 0:                 # 踏み石 2 段
            m.fbox(F, u0 - c - 0.06, u1 + c + 0.06, -0.4, z, -0.2, 0.10, h.stone, 0, "2- 1-", a=R(0.4, 0.9), g=0.45, b=0.3)
            if kind != "g":
                m.fbox(F, u0 - 0.2 + R(-.05, .05), u1 + 0.2, -0.4, z * 0.5, 0.0, 0.40, h.stone, 0, "2- 1-", a=R(0.4, 0.9), g=0.55, b=0.4)

    # ---- 軸組
    def braces(h, F, ua, ub, za, zb, kind, w=0.13):
        """筋交い。柱より 6 mm 沈めて端を柱の下へ隠す"""
        m = h.m
        B, H = ub - ua, zb - za
        if B < 0.28 or H < 0.3:
            return
        if kind in "x/" "\\" and B / H < 0.42:
            kind = "k"
        d = -0.008
        kw = dict(mat=h.tb, w=w)
        if kind in "/x":
            m.beam(F, [(ua - .02, za), (ub + .02, zb)], n1=d, **kw)
        if kind in "\\x":
            m.beam(F, [(ua - .02, zb), (ub + .02, za)], n1=d - (0.012 if kind == "x" else 0), **kw)
        if kind == "k":
            q = min(0.62 * H, B * 0.95)
            m.beam(F, [(ua - .03, za + q), (ua + min(q * 0.8, B * 0.48), za - .02)], n1=d, **kw)
            m.beam(F, [(ub + .03, za + q), (ub - min(q * 0.8, B * 0.48), za - .02)], n1=d, **kw)
        if kind in "cS":                                # 曲がり材の筋交い
            hh = H * (0.95 if kind == "S" else 0.7)
            for sg, u0 in ((1, ua), (-1, ub)):
                rw = min(B * 0.47, hh * 0.75)
                pts = [(u0 + sg * rw * (1 - math.cos(t)) - sg * .02, za + hh * (1 - math.sin(t))) for t in np.linspace(0, math.pi / 2, 5)]
                pts = [(u0 + sg * (rw * math.sin(t)) - sg * .02, za + hh * math.cos(t) ** 1.0) for t in np.linspace(0, math.pi / 2, 5)] if kind == "S" else pts
                m.beam(F, pts, n1=d, **kw)
        if kind == "M":                                 # 中柱 + 長い脚 + 短い頭繋ぎ
            c = (ua + ub) / 2
            m.beam(F, [(c, za - .02), (c, zb + .02)], n1=-0.004, w=0.16, mat=h.tb)
            for sg in (-1, 1):
                e = c + sg * B * 0.5
                m.beam(F, [(c + sg * .05, za + H * 0.72), (e, za - .02)], n1=d, **kw)
                m.beam(F, [(c + sg * .05, za + H * 0.72), (c + sg * min(.55, B * .42), zb + .02)], n1=d - .006, w=0.11, mat=h.tb)
        if kind == "r":
            zz = za + H * m.rnd(0.42, 0.55)
            m.beam(F, [(ua - .02, zz), (ub + .02, zz)], n1=d, w=0.12, mat=h.tb)
            if B > 1.3:
                c = (ua + ub) / 2 + m.rnd(-.1, .1)
                m.beam(F, [(c, za), (c, zb)], n1=-0.004, w=0.13, mat=h.tb)
        if kind == "=":
            for t in (0.33, 0.66):
                m.beam(F, [(ua - .02, za + H * t), (ub + .02, za + H * t)], n1=d, w=0.11, mat=h.tb)

    def fill(h, F, ua, ub, za, zb, op, n, mat, lines=(), g=0.24):
        """開口 op=(u0,u1,z0,z1) を避けて壁を張る。lines = 半平面 (屋根勾配) の列"""
        rs = [(ua, ub, za, zb)] if op is None else \
             [(ua, ub, za, op[2]), (ua, ub, op[3], zb), (ua, op[0], op[2], op[3]), (op[1], ub, op[2], op[3])]
        for a0, a1, b0, b1 in rs:
            if a1 - a0 < 0.004 or b1 - b0 < 0.004:
                continue
            p = [(a0, b0), (a1, b0), (a1, b1), (a0, b1)]
            for L in lines:
                p = clip(p, *L)
                if not p:
                    break
            if p and g is None:                         # 無地の壁は間の境目を見せない
                h.m.patch(F, p, n, mat, g=0.05, gi=0.05, bulge=0.0, a=0.7, seam=True)
            elif p:
                h.m.patch(F, p, n, mat, g=g, a=h.m.rnd(0.45, 0.9))

    def layout(h, L, bays, post):
        """文字列 → 間の境界。開口は実寸, 残りを壁の間へ配る"""
        W = [(BAY[c][0] + 0.13 + post) if c in BAY else None for c in bays]
        free = 2 * L - sum(w for w in W if w)
        nb = sum(1 for w in W if w is None)
        if nb == 0 or free / nb < 0.3:
            t = [w or 0.5 for w in W]
            W = [w * 2 * L / sum(t) for w in t]
        else:
            j = [h.m.rnd(0.88, 1.14) if w is None else 0 for w in W]
            W = [w if w else free * q / sum(j) for w, q in zip(W, j)]
        e = [-L]
        for w in W:
            e.append(e[-1] + w)
        e[-1] = L
        return e

    def bay(h, F, ua, ub, z0, z1, ch, style, lines=(), top=None, zf=None, sideL=9, sideR=9, post=0.17, zw=None):
        """1 間ぶん。z0..z1 は胴差と桁の内側, zf = 床の高さ"""
        m = h.m
        timber = style == "timber"
        nw = -0.05 if timber else 0.0
        mat = h.wallmat(style)
        zf = z0 if zf is None else zf
        zw = zw or (z0, z1)
        op = None
        hp = post / 2 if timber else 0.0
        if ch in BAY:
            w, hh, sl = BAY[ch]
            w = min(w, ub - ua - post - 0.13)
            u = (ua + ub) / 2
            z = max(zf + sl, z0 + 0.075) if ch in WIN else zf + sl
            hh = min(hh, z1 - z - 0.09)
            if top is not None:
                hh = min(hh, top(abs(u) + w / 2 + 0.12) - z - 0.15)
            if hh < 0.4 or w < 0.3:
                ch = "."
            else:
                op = (u - w / 2 - 0.03, u + w / 2 + 0.03, z - 0.03, z + hh + 0.03)
        h.fill(F, ua, ub, *zw, op, nw, mat, lines, g=0.24 if timber else None)
        ia, ib = ua + hp, ub - hp
        if op:
            fc = 0.012 if timber else 0.03
            if ch in WIN:
                h.window(F, u, z, w, hh, fc, min(sideL, sideR) + (ub - ua - w) / 2, sash=5 if ch == "s" else None, rows=3 if ch in "st" else None,
                         state="none" if ch in "sq" else None)
            else:
                h.door(F, u, z, w, hh, ch, fc + 0.008, steps=z < 0.5)
            if timber and ch in WIN:
                zs, zh = z - 0.055 - 0.06, z + hh + 0.062 + 0.055
                if zs - z0 > 0.12:
                    m.beam(F, [(ia - .02, zs), (ib + .02, zs)], 0.12, -0.006, mat=h.tb)
                    k = h.apron[int(m.rnd(0, len(h.apron) - 0.001))]
                    if zs - .06 - z0 > 0.35:
                        h.braces(F, ia, ib, z0, zs - .06, k, 0.10)
                if z1 - zh > 0.05:
                    m.beam(F, [(ia - .02, zh), (ib + .02, zh)], 0.11, -0.006, mat=h.tb)
        elif timber and ch == "." and ub - ua > 1.75 and top is None:
            h.braces(F, ia, ib, z0, z1, "r")
        elif timber and ch not in ". ":
            zt = z1 if top is None else min(z1, top(max(abs(ia), abs(ib))) - 0.1)
            h.braces(F, ia, ib, z0, zt, ch)

    def wallmat(h, style):
        return {"timber": h.wall, "plaster": h.wall, "stone": h.stone, "brick": "brick", "plank": "plank"}[style]

    def storey(h, F, L, z0, z1, style, bays, ground=False, post=0.17):
        m = h.m
        timber = style == "timber"
        zp = 0.45 if ground else z0
        e = h.layout(L, bays, post)
        zb, zt = (zp + 0.19, z1 - 0.17) if timber else (zp, z1)
        doors = []
        for i, ch in enumerate(bays):
            h.bay(F, e[i], e[i + 1], zb, zt, ch, style, zf=z0, sideL=(e[i] - e[i - 1]) * .9 if i else 0.1, zw=(zp, z1),
                  sideR=(e[i + 2] - e[i + 1]) * .9 if i < len(bays) - 1 else 0.1, post=post)
            if ch in BAY and ch not in WIN and ground:
                c, w = (e[i] + e[i + 1]) / 2, min(BAY[ch][0], e[i + 1] - e[i] - post - 0.13)
                doors.append((c - w / 2 - 0.1, c + w / 2 + 0.1))
        if timber:
            segs, a = [], -L + 0.006
            for d in doors:
                segs.append((a, d[0]))
                a = d[1]
            segs.append((a, L - 0.006))
            for q in segs:                              # 土台は扉で切る
                m.beam(F, [(q[0], zp + 0.095), (q[1], zp + 0.095)], 0.19, 0.004, mat=h.tb, g=0.3, b=0.25 if ground else 0.05)
            m.beam(F, [(-L + 0.006, z1 - 0.085), (L - 0.006, z1 - 0.085)], 0.17, 0.004, mat=h.tb)
            for i, u in enumerate(e):
                if i in (0, len(e) - 1):
                    u += 0.1 if i == 0 else -0.1
                    m.beam(F, [(u, zb - .02), (u, zt + .02)], 0.186, 0.0, mat=h.tb, caps=(False, False), g=0.2)
                else:
                    m.beam(F, [(u + m.rnd(-.015, .015), zb - .02), (u, zt + .02)], post * m.rnd(0.92, 1.1), 0.0, mat=h.tb, caps=(False, False))
        if style == "plank":                            # 板張りの上に見える土台・桁・柱
            for zz, w in ((zp + .12, .24), (z1 - .10, .2)):
                m.beam(F, [(-L + .006, zz), (L - .006, zz)], w, .05, -.02, g=.3)
            for i, u in enumerate(e):
                q = (i == 0) - (i == len(e) - 1)
                m.beam(F, [(u + q * .13, zp + .2), (u + q * .13, z1 - .2)], .24 if q else .17, .045, -.02, caps=(False, False))
                for sg in (-1, 1):                      # 柱頭の短い方杖
                    if (i == 0 and sg < 0) or (i == len(e) - 1 and sg > 0) or bays[i if sg > 0 else i - 1] != ".":
                        continue
                    m.beam(F, [(u + q * .13 + sg * .05, z1 - 1.05), (u + q * .13 + sg * .8, z1 - .18)], .12, .035, -.02)
        if ground:
            h.plinth(F, L, doors)
        return e

    def plinth(h, F, L, doors, zt=0.45, o=0.035):
        a = -L - o
        for d in doors + [(L + o, None)]:
            b = d[0]
            if b - a > 0.02:
                n = max(1, round((b - a) / 2.4))
                for i in range(n):
                    x0, x1 = a + (b - a) * i / n, a + (b - a) * (i + 1) / n
                    h.m.patch(F, [(x0, -1.0), (x1, -1.0), (x1, 0.0), (x0, 0.0)], o, h.stone, 9, g=0.8, b=0.7, a=0.6)
                    h.m.patch(F, [(x0, 0.0), (x1, 0.0), (x1, zt - .05), (x0, zt - .05)], o, h.stone, 9, g=0.5, b=0.35, a=0.6)
                t = SLOT[h.stone][2]
                h.m.face([F(a, zt - .05, o), F(b, zt - .05, o), F(b, zt + .01, -0.06), F(a, zt + .01, -0.06)],
                         [(a / t, 0), (b / t, 0), (b / t, .06), (a / t, .06)], h.stone, UPZ + F.n, g=0.4, b=0.55)
            a = d[1]

    def jetty(h, F, L, z, j, brackets=()):
        """張り出し: 根太の木口, 天井板, 面取りした受け材, 持ち送り"""
        m = h.m
        p = [F(-L, z - 0.004, -j - 0.06), F(L, z - 0.004, -j - 0.06), F(L, z - 0.004, 0), F(-L, z - 0.004, 0)]
        m.face(p, [(0, 0), (L, 0), (L, j / 2), (0, j / 2)], h.tb, -UPZ, g=0.5, a=0.4)
        n = max(3, round(2 * L / 0.66))
        for i in range(n):
            u = -L + 0.13 + (2 * L - 0.26) * i / (n - 1) + m.rnd(-.02, .02)
            m.fbox(F, u - 0.075, u + 0.075, z - 0.185 + m.rnd(-.008, .008), z, -j - 0.06, -0.035 + m.rnd(-.012, .012), h.tb, 2, "2- 1+", g=0.25)
        for zz, w, nn in ((z + 0.018, 0.045, 0.030), (z + 0.062, 0.03, 0.018)):
            m.beam(F, [(-L + .002, zz), (L - .002, zz)], w, nn, -0.02, mat=h.tb, ch=0.010, a=.5)
        for u in brackets:
            h.bracket(F, u, z - 0.18, j, 0.62)

    def bracket(h, F, u, z, j, dz, w=0.13, mat=None):
        """曲線の持ち送り (壁面 n=-j から前へ)"""
        m, mat = h.m, mat or h.tb
        a, off = m.rnd(0.3, 0.9), m.uvo(mat)
        cv = [(-j + (j - 0.05) * (0.45 * (1 - math.cos(t)) + 0.55 * t / (math.pi / 2)) + .02, z - dz * (0.45 * (1 - math.sin(t)) + 0.55 * (1 - t / (math.pi / 2)))) for t in np.linspace(0, math.pi / 2, 5)]
        cv = [(-j, z - dz - 0.05)] + cv
        poly = cv + [(-0.05, z), (-j, z)] if False else cv + [(-j, z)]
        for sg in (-1, 1):
            m.face([F(u + sg * w / 2, zz, nn) for nn, zz in poly], [m.uvq(mat, zz, nn, off) for nn, zz in poly], mat, F.u * sg, a=a, g=0.2)
        for i in range(len(cv) - 1):
            (n0, z0), (n1, z1) = cv[i], cv[i + 1]
            m.face([F(u - w / 2, z0, n0), F(u + w / 2, z0, n0), F(u + w / 2, z1, n1), F(u - w / 2, z1, n1)],
                   [m.uvq(mat, z0, 0, off), m.uvq(mat, z0, w, off), m.uvq(mat, z1, w, off), m.uvq(mat, z1, 0, off)], mat, F.n - UPZ * 0.7, a=a, g=0.2)

    def gable(h, F, Hw, ze, tp, tiers, style="timber", hh=None, post=0.16):
        """妻壁。tiers = [(階高, 割り付け)]。勾配で切り取る"""
        m = h.m
        lines = [(tp, 1.0, ze + Hw * tp), (-tp, 1.0, ze + Hw * tp)] + ([(0.0, 1.0, ze + hh)] if hh else [])
        top = lambda u: min(ze + (Hw - u) * tp, ze + hh if hh else 1e9)
        zmax = top(0)
        z0 = ze
        timber = style == "timber"
        for i, (dz, bays) in enumerate(tiers + [(99, ".")]):
            z1 = min(z0 + dz, zmax)
            if z1 - z0 < 0.25:
                break
            a0, a1 = Hw - (z0 - ze) / tp, max(0.0, Hw - (z1 - ze) / tp)
            last = z1 >= zmax - 1e-6
            zb, zt = (z0 + (0.17 if i == 0 else 0.07), z1 - (0.08 if not last else 0)) if timber else (z0, z1)
            if last and not hh:
                h.fill(F, -a0, a0, z0, z1, None, -0.05 if timber else 0.0, h.wallmat(style), lines)
                if timber and z1 - z0 > 0.7:
                    m.beam(F, [(0, z0), (0, z1 - .2)], 0.15, -0.002, mat=h.tb)
            else:
                e = [-a0] + [q for q in h.layout(a1 if a1 > 0.6 else a0 * 0.6, bays, post)] + [a0]
                for j, ch in enumerate("." + bays + "."):
                    h.bay(F, e[j], e[j + 1], zb, zt, ch, style, lines, top, zf=z0, sideL=.5 if j < 2 else 0.6, sideR=.5, post=post, zw=(z0, z1))
                    if timber and 0 < j:
                        m.beam(F, [(e[j], zb - .02), (e[j], min(zt + .02, top(abs(e[j])) - .1))], post, -0.001, mat=h.tb, caps=(False, False))
                if timber:
                    for sg in (-1, 1):
                        q = (a0 + a1) / 2 + 0.05
                        if a0 - a1 > 0.9:
                            m.beam(F, [(sg * q, zb), (sg * q, top(q) - .12)], 0.13, -0.003, mat=h.tb, caps=(False, False))
            if timber:
                if i == 0:
                    m.beam(F, [(-a0 + .01, z0 + .085), (a0 - .01, z0 + .085)], 0.17, 0.003, mat=h.tb, g=0.25)
                if not last:
                    m.beam(F, [(-a1 - .05, z1), (a1 + .05, z1)], 0.16, 0.003, mat=h.tb)
            z0 = z1
        if timber:
            c = 0.10 * math.hypot(1, tp)
            for sg in (-1, 1):
                ue = (Hw - hh / tp) if hh else 0.0
                m.beam(F, [(sg * (Hw - .02), ze - c + .02 * tp), (sg * ue, ze + (Hw - ue) * tp - c)], 0.19, 0.006, mat=h.tb)
            if hh:
                m.beam(F, [(-ue, ze + hh - .09), (ue, ze + hh - .09)], 0.17, 0.008, mat=h.tb)


# ================================================================ 屋根
class Roof:
    """平面座標 (r=棟方向, c=直交)。高さ = 流れ面と妻側の面の最小値 + たるみ。ends = (r- 側, r+ 側)"""

    def __init__(s, h, rect, axis, ze, pitch, ends=("gable", "gable"), eo=0.42, vo=(0.28, 0.32), flare=0.62, sag=0.07, hh=2.6, hp=58, th=0.2, mat=None):
        x0, x1, y0, y1 = rect
        s.h, s.axis, s.ze, s.ends, s.eo, s.vo, s.sag, s.hh, s.th = h, axis, ze, ends, eo, vo, sag, hh, th
        s.mat = mat or h.roofm
        s.r0, s.r1, s.cc, s.H = (x0, x1, (y0 + y1) / 2, (y1 - y0) / 2) if axis == "X" else (y0, y1, (x0 + x1) / 2, (x1 - x0) / 2)
        s.tp, s.te = math.tan(math.radians(pitch)), math.tan(math.radians(hp))
        s.cosp = math.cos(math.radians(pitch))
        s.fl, s.rise = flare, s.H * s.tp
        s.R0 = s.r0 - (eo if ends[0] == "hip" else vo[0])
        s.R1 = s.r1 + (eo if ends[1] == "hip" else vo[1])
        s.ph = h.m.rnd(0, 6.28)
        s.Ho = s.H + eo

    def w(s, r, c, z):
        return A3((r, s.cc + c, z)) if s.axis == "X" else A3((s.cc - c, r, z))

    def dirv(s, r, c, z=0.0):
        return A3((r, c, z), float) if s.axis == "X" else A3((-c, r, z), float)

    def zside(s, c):
        a = abs(c)
        return s.ze + (s.H - a) * s.tp if a <= s.H else s.ze - (a - s.H) * s.tp * s.fl

    def zend(s, r, e):
        k = s.ends[e]
        if k not in ("hip", "half"):
            return 1e9
        d = (s.r1 - r) if e else (r - s.r0)
        if k == "hip":
            return s.ze + d * s.tp * (1 if d >= 0 else s.fl)
        return s.ze + s.hh + d * s.te

    def z(s, r, c):
        z = min(s.zside(c), s.zend(r, 0), s.zend(r, 1))
        t = (r - s.r0) / (s.r1 - s.r0)
        f = max(0.0, min(1.0, (z - s.ze) / s.rise))
        dz = -s.sag * max(0.0, 1 - (2 * t - 1) ** 2) * (0.35 + 0.65 * f)
        return z + dz + 0.016 * math.sin(r * 1.7 + s.ph) * math.cos(c * 1.3 + s.ph * 2) * (0 if t <= 0 or t >= 1 else 1)

    def polys(s):
        """面ごとの平面多角形 (clip 済み) と種類"""
        out = []
        for sg in (-1, 1):
            p = [(s.R0, 0), (s.R1, 0), (s.R1, s.Ho), (s.R0, s.Ho)]
            for e in (0, 1):
                k = s.ends[e]
                if k == "hip":       # H-a <= d
                    p = clip(p, -1, -1, -s.r0 - s.H) if e == 0 else clip(p, 1, -1, s.r1 - s.H)
                elif k == "half":    # (H-a)*tp <= hh + d*te
                    p = clip(p, -s.te, -s.tp, s.hh - s.r0 * s.te - s.H * s.tp) if e == 0 else clip(p, s.te, -s.tp, s.hh + s.r1 * s.te - s.H * s.tp)
            out.append(("side", sg, [(r, sg * a) for r, a in p]))
        for e in (0, 1):
            if s.ends[e] not in ("hip", "half"):
                continue
            a, b = (s.R0, s.r0 + s.H) if e == 0 else (s.r1 - s.H, s.R1)
            p = [(a, -s.Ho), (b, -s.Ho), (b, s.Ho), (a, s.Ho)]
            for sg in (-1, 1):
                if s.ends[e] == "hip":
                    p = clip(p, 1, sg, s.r0 + s.H) if e == 0 else clip(p, -1, sg, -s.r1 + s.H)
                else:
                    p = clip(p, s.te, sg * s.tp, s.H * s.tp - s.hh + s.r0 * s.te) if e == 0 else clip(p, -s.te, sg * s.tp, s.H * s.tp - s.hh - s.r1 * s.te)
            out.append(("end", e, p))
        return out

    def build(s, hole=None, inner=False, soffit=None):
        h, m = s.h, s.h.m
        t = SLOT[s.mat][2]
        soffit = soffit or h.tb
        nr = max(2, round((s.r1 - s.r0) / 1.35))
        rl = sorted({round(q, 4) for q in [s.R0, s.R1] + list(np.linspace(s.r0, s.r1, nr + 1))})
        nc = max(2, round(s.H / 1.5))
        cp = list(np.linspace(0, s.H, nc + 1)) + [s.Ho]
        cl = sorted({round(q, 4) for q in [-q for q in cp] + cp})
        edges = {}
        for kind, sg, poly in s.polys():
            idx, i0 = {}, None
            rng = m.rnd(0, 99)
            for i in range(len(rl) - 1):
                p0 = clip(clip(poly, 1, 0, rl[i + 1]), -1, 0, -rl[i])
                if not p0:
                    continue
                for j in range(len(cl) - 1):
                    p = clip(clip(p0, 0, 1, cl[j + 1]), 0, -1, -cl[j])
                    if not p:
                        continue
                    cr, cc = sum(q[0] for q in p) / len(p), sum(q[1] for q in p) / len(p)
                    if hole and hole(cr, cc):
                        continue
                    pts, uvs = [s.w(r, c, s.z(r, c) + s.th) for r, c in p], []
                    for r, c in p:
                        if kind == "side":
                            uvs.append(((r if sg < 0 else -r) / t + 0.31 * sg, -abs(c) / s.cosp / t))
                        else:
                            d = (s.r1 - r) if sg else (r - s.r0)
                            ce = s.cosp if s.ends[sg] == "hip" else 1 / math.hypot(1, s.te)
                            uvs.append(((c if sg else -c) / t + 0.17, d / ce / t))
                    nf = [abs(math.sin(r * 2.1 + c * 1.7 + rng)) for r, c in p]
                    bb = [min(1, 0.10 + 0.34 * q * q + (0.30 * q + .06) * (abs(c) > s.H - .05)) for q, (r, c) in zip(nf, p)]
                    # 頂点共有: 面内で同じ位置は同じ番号にして滑らかに
                    ids = []
                    for q, P, b in zip(p, pts, bb):
                        kk = (round(q[0], 3), round(q[1], 3))
                        if kk not in idx:
                            idx[kk] = len(m.v)
                            m.v.append(P)
                            m.c.append((0.12, b, 0.6, 1.0))
                        ids.append(idx[kk])
                    nm = np.cross(pts[1] - pts[0], pts[2] - pts[0])
                    if nm[2] < 0:
                        ids, uvs = ids[::-1], uvs[::-1]
                    m.f.append(ids)
                    m.uv += uvs
                    m.m.append(m.slot(s.mat))
                    m.sm.append(True)
                    out = abs(cc) > s.H or cr < s.r0 or cr > s.r1
                    if out or inner:                    # 軒裏・垂木の見える面
                        P = [s.w(r, c, s.z(r, c) + 0.02) for r, c in p]
                        o0 = m.rnd()
                        m.face(P, [(r / 2 + o0, c / 2) for r, c in p], soffit, -UPZ, g=0.45, a=m.rnd(0.3, 0.8), k=0.9)
                    for q in range(len(p)):
                        a, b = p[q], p[(q + 1) % len(p)]
                        ka, kb = (round(a[0], 3), round(a[1], 3)), (round(b[0], 3), round(b[1], 3))
                        if (kb, ka) in edges:
                            del edges[(kb, ka)]
                        else:
                            edges[(ka, kb)] = (cr, cc)
        done = set()
        for (a, b), cen in edges.items():
            if (b, a) in done or a == b:
                continue
            done.add((a, b))
            mid = ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2)
            o = s.dirv(mid[0] - cen[0], mid[1] - cen[1])
            L = math.dist(a, b)
            for za, zb, mt, sh in ((s.th, s.th - 0.075, s.mat, 0.0), (s.th - 0.075, 0.02, soffit, 0.0)):
                P = [s.w(*a, s.z(*a) + za), s.w(*b, s.z(*b) + za), s.w(*b, s.z(*b) + zb), s.w(*a, s.z(*a) + zb)]
                uv = [(0.02 + L / 2, .03), (0.02, .03), (0.02, 0), (0.02 + L / 2, 0)]
                m.face(P, uv, mt, o, g=0.3, b=0.5 if mt == s.mat else 0.1, a=0.6)
        s.ridge(hole)
        s.rafters()
        for e in (0, 1):
            if s.ends[e] in ("gable", "half"):
                s.verge(e)

    def ridge(s, hole=None):
        h, m = s.h, s.h.m
        dm = [s.H if k == "hip" else ((s.rise - s.hh) / s.te if k == "half" else None) for k in s.ends]
        a = s.r0 + dm[0] if dm[0] else s.R0 + 0.02
        b = s.r1 - dm[1] if dm[1] else s.R1 - 0.02
        runs = [[(a, 0.0), (b, 0.0)]]
        for e, k in enumerate(s.ends):                  # 隅棟
            if k in ("hip", "half"):
                rr = a if e == 0 else b
                for sg in (-1, 1):
                    if k == "hip":
                        q = (s.R0 if e == 0 else s.R1, sg * s.Ho)
                    else:
                        R = s.R0 if e == 0 else s.R1
                        q = (R, sg * (s.H - (s.hh - s.vo[e] * s.te) / s.tp))
                    runs.append([(rr, 0.0), q])
        for i, (p, q) in enumerate(runs):
            L = math.dist((*p, s.z(*p)), (*q, s.z(*q)))
            n = max(2, round(L / 0.42))
            for k in range(n):
                t0, t1 = k / n, min(1.0, (k + 1) / n + 0.02)
                A, B = [(p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t) for t in (t0, t1)]
                if hole and hole((A[0] + B[0]) / 2, 0.01):
                    continue
                PA, PB = s.w(*A, s.z(*A) + s.th - 0.035), s.w(*B, s.z(*B) + s.th - 0.035)
                if i == 0:
                    PA[2] += m.rnd(-.008, .008)
                d = unit(PB - PA)
                sd = unit(np.cross(d, UPZ))
                up = np.cross(sd, d)
                o = TILE_UV[s.mat][int(m.rnd(0, len(TILE_UV[s.mat]) - .01))]
                rows, uvs = [], []
                for P, r, v in ((PA, 0.150, 0), (PB, 0.166, 0.026)):
                    rows.append([P + sd * (r * math.cos(w)) + up * (r * 0.82 * math.sin(w)) for w in np.linspace(-0.12, math.pi + .12, 6)])
                    uvs.append([(o[0] + 0.05 * j / 5, o[1] + v) for j in range(6)])
                va = m.rnd(0.2, 1.0)
                m.grid(rows, uvs, s.mat, g=0.15, b=0.42, a=va, out=lambda p0, c=PA: p0 - c)
                m.face(rows[1], [(o[0] + 0.01 * j, o[1]) for j in range(6)], s.mat, d, a=va * 0.6, g=0.6, k=0.7)

    def rafters(s):
        """軒の垂木の鼻"""
        m = s.h.m
        n = max(3, round((s.r1 - s.r0) / 0.85))
        for sg in (-1, 1):
            for i in range(n):
                r = s.r0 + 0.12 + (s.r1 - s.r0 - 0.24) * i / (n - 1) + m.rnd(-.03, .03)
                a, b = s.w(r, sg * (s.H - 0.12), s.z(r, sg * (s.H)) + 0.02 + .0), s.w(r, sg * (s.Ho - 0.07), s.z(r, sg * (s.Ho - 0.07)) + 0.02)
                if min(s.zend(r, 0), s.zend(r, 1)) < s.zside(sg * s.H):
                    continue
                d = b - a
                L = float(np.linalg.norm(d))
                d = d / L
                sd = s.dirv(1, 0)
                up = np.cross(sd, d)
                up = up if up[2] > 0 else -up
                m.obox((a + b) / 2 - up * 0.055, (d, sd, up), (L / 2, 0.045, 0.055), s.h.tb, 0, "2+ 0-", a=m.rnd(0.3, 0.9), g=0.3)

    def frame(s, e, out=0.0):
        r = (s.r1 + out) if e else (s.r0 - out)
        p = s.w(r, 0, 0)
        return Fr(p, s.dirv(1 if e else -1, 0))

    def verge(s, e):
        """破風板とその笠木"""
        m = s.h.m
        r = s.R1 if e else s.R0
        F = Fr(s.w(r, 0, 0), s.dirv(1 if e else -1, 0))
        cu = 1 if float(F.u @ s.dirv(0, 1)) > 0 else -1
        ce = s.H - (s.hh - s.vo[e] * s.te) / s.tp if s.ends[e] == "half" else 0.0
        for sg in (-1, 1):
            cs = [s.Ho, s.H] + [ce + (s.H - ce) * q for q in ((0.66, 0.33, 0.0))]
            pts = [(cu * sg * c, s.z(r, sg * c) + s.th - 0.135) for c in cs]
            m.beam(F, pts, 0.235, 0.035, -0.02, mat=s.h.tb, ch=0.0, a=m.rnd(0.4, 0.9), g=0.2, caps=(True, False))
            pts = [(cu * sg * c, s.z(r, sg * c) + s.th + 0.012) for c in cs]
            m.beam(F, pts, 0.055, 0.055, -0.10, mat=s.h.tb, ch=0.0, a=m.rnd(0.3, 0.8), g=0.3, b=0.3, caps=(True, False))

    def gutter(s, sg, mat, pipe=(0.35,), zlow=0.25, wall=None):
        """軒樋と竪樋。pipe = r+ 端からの距離 (壁座標), wall = 竪樋が沿う壁の c"""
        m = s.h.m
        ra, rb = s.r0 - s.vo[0] + .05, s.r1 + s.vo[1] - .05
        n = max(2, round((rb - ra) / 3))
        c = sg * (s.Ho + 0.055)
        rows, rows2, uv = [], [], []
        off = m.uvo(mat)
        for i in range(n + 1):
            r = ra + (rb - ra) * i / n
            z = s.z(max(s.r0, min(s.r1, r)), sg * s.Ho) + s.th - 0.085 - 0.035 * i / n
            arc = [(0.065 * math.cos(w), 0.065 * math.sin(w)) for w in np.linspace(math.pi, TAU, 6)]
            rows.append([s.w(r, c + x, z + y) for x, y in arc])
            rows2.append([s.w(r, c + x * .86, z + y * .86 + .002) for x, y in arc])
            uv.append([m.uvq(mat, r, 0.02 + 0.03 * j, off) for j in range(6)])
        ctr = s.w((ra + rb) / 2, c, 0)
        cz = float(rows[0][0][2])
        m.grid(rows, uv, mat, g=0.35, a=0.5, b=0.2, out=lambda p0: s.dirv(0, -1) * (p0 - ctr) * 0 + s.dirv(0, -1))
        m.grid(rows2, uv, mat, g=0.9, a=0.3, b=0.6, k=0.6, out=s.dirv(0, 1))
        for e, i in ((0, 0), (1, n)):
            m.face(rows[i], uv[i], mat, s.dirv(1 if e else -1, 0), g=0.4)
        for p in pipe:
            r = s.r1 - p if p >= 0 else s.r0 - p
            z = s.z(max(s.r0, min(s.r1, r)), sg * s.Ho) + s.th - 0.16
            cw = sg * ((wall if wall is not None else s.H) + 0.075)
            path = [s.w(r, c, z), s.w(r, c, z - 0.12), s.w(r, cw, z - 0.12 - abs(c - cw) * 0.9), s.w(r, cw, zlow + .15), s.w(r, cw + sg * 0.12, zlow)]
            m.tube(path, 0.048, mat, 7, a=0.5, g=0.35)
            zz = z - 1.0
            while zz > zlow + 0.4:
                m.lathe(s.w(r, cw, zz), [(-.02, .0), (-.02, .06), (.02, .06), (.02, 0)], mat, 7, a=0.3, g=0.7, k=.6, cap=False)
                zz -= 1.9

    def hulls(s, split=True):
        pts, top = [], []
        dm = [s.H if k == "hip" else ((s.rise - s.hh) / s.te if k == "half" else 0) for k in s.ends]
        for e in (0, 1):
            r = (s.r1 + (0 if s.ends[e] == "hip" else s.vo[1])) if e else (s.r0 - (0 if s.ends[e] == "hip" else s.vo[0]))
            rr = r - dm[1] if e else r + dm[0]
            if s.ends[e] == "half":
                rr = (s.r1 - dm[1]) if e else (s.r0 + dm[0])
                ce = s.H - (s.hh - s.vo[e] * s.te) / s.tp
                pts += [s.w(r, q * ce, s.zside(ce) + s.th) for q in (-1, 1)]
            pts += [s.w(r, q * s.H, s.ze + z) for q in (-1, 1) for z in (0, s.th)] + [s.w(rr, 0, s.ze + s.rise + s.th + 0.06)]
        out = [pts]
        for sg in (-1, 1):
            out.append([s.w(r, sg * c, s.zside(c) + z) for r in (s.R0, s.R1) for c in (s.H - .02, s.Ho) for z in (0, s.th)])
        if "hip" in s.ends:
            for e in (0, 1):
                if s.ends[e] == "hip":
                    a, b = (s.r1, s.R1) if e else (s.R0, s.r0)
                    o = b if e else a
                    i = a if e else b
                    out.append([s.w(i, q * s.H, s.ze + z) for q in (-1, 1) for z in (0, s.th)] +
                               [s.w(o, q * s.Ho, s.zside(s.Ho) + z) for q in (-1, 1) for z in (0, s.th)])
        return out


def slab(m, q, th, mat, under, out_edges=(0, 1, 2, 3), g=0.15, b=0.4, uvf=None):
    """厚みのある四角い屋根板。q = 上面 4 点 (軒先左, 軒先右, 棟右, 棟左)"""
    q = [A3(p, float) for p in q]
    n = unit(np.cross(q[1] - q[0], q[3] - q[0]))
    if n[2] < 0:
        n = -n
    lo = [p - n * th for p in q]
    t = SLOT[mat][2]
    L, S = math.dist(q[0], q[1]), math.dist(q[0], q[3])
    o = m.rnd()
    x = unit(q[1] - q[0])
    uv = [(o + float((p - q[0]) @ x) / t, float(np.linalg.norm((p - q[0]) - x * float((p - q[0]) @ x))) / t) for p in q]
    m.face(q, uv, mat, n, g=g, b=b, a=0.6)
    m.face(lo, uv, under, -n, g=0.4, a=0.5)
    c = sum(q) / 4
    for i in out_edges:
        a, bb = q[i], q[(i + 1) % 4]
        la, lb = lo[i], lo[(i + 1) % 4]
        l = math.dist(a, bb)
        m.face([a, bb, lb, la], [(0, .03), (l / 2, .03), (l / 2, 0), (0, 0)], under, (a + bb) / 2 - c, g=0.3, b=0.2, a=0.5)


def ridge_caps(m, A, B, mat, r=0.13, step=0.4):
    n = max(1, round(math.dist(A, B) / step))
    A, B = A3(A, float), A3(B, float)
    d = unit(B - A)
    sd = unit(np.cross(d, UPZ))
    up = np.cross(sd, d)
    for k in range(n):
        P0, P1 = A + (B - A) * (k / n), A + (B - A) * ((k + 1) / n)
        o = TILE_UV[mat][int(m.rnd(0, len(TILE_UV[mat]) - .01))]
        rows = [[P + sd * (q * math.cos(w)) + up * (q * .8 * math.sin(w)) for w in np.linspace(0, math.pi, 5)] for P, q in ((P0, r), (P1, r * 1.1))]
        uvs = [[(o[0] + 0.012 * j, o[1] + v) for j in range(5)] for v in (0, .026)]
        a = m.rnd(.3, 1)
        m.grid(rows, uvs, mat, a=a, b=.35, g=.15, out=lambda p0, c=P0: p0 - c)
        for q, sg in ((0, -1), (1, 1)):
            m.face(rows[q], uvs[q], mat, d * sg, a=a * .6, g=.5)


def dormer(h, rf, r, sg, w=1.15, kind="gable", back=0.85, fh=1.32, ch="v", col=True):
    """屋根窓。kind = gable / shed"""
    m = h.m
    cf = rf.H - back
    zf = rf.z(r, sg * cf) + rf.th
    F = Fr(rf.w(r, sg * cf, 0), rf.dirv(0, sg))
    W = w / 2 + 0.17
    zt = zf + fh
    cb = lambda z: rf.H - (z - rf.th - rf.ze) / rf.tp           # 屋根面がその高さになる c
    # 正面
    ww, hh = w - 0.12, fh - 0.42
    op = (-ww / 2 - .03, ww / 2 + .03, zf + .22, zf + .22 + hh + .06)
    h.fill(F, -W, W, zf - 0.25, zt, op, -0.03, h.wall)
    h.window(F, 0, zf + .25, ww, hh, 0.02, 0.0, sash=2 if ww > .7 else 1, rows=2, cols=1, state="none", c=0.05)
    for q in (-1, 1):
        m.fbox(F, q * W - .06, q * W + .06, zf - .25, zt, -0.10, 0.028, h.tb, 1, "2-")
    m.fbox(F, -W - .06, W + .06, zt - .13, zt + .01, -0.10, 0.036, h.tb, 0, "2-")
    # 頬
    zb = zf - 0.02
    tpk = math.tan(math.radians(47)) if kind == "gable" else math.tan(math.radians(24))
    eo, fo = 0.16, 0.24
    zr = zt + W * tpk if kind == "gable" else 0
    for q in (-1, 1):
        A = F(q * W, zb - .1, 0.0)
        B = F(q * W, zt, 0.0)
        dpt = cf - cb(zt)
        if kind == "shed":
            dpt = (zt - zf) / (rf.tp - tpk)
        C = F(q * W, zt + (dpt * tpk if kind == "shed" else 0), -dpt - .15)
        D = F(q * W, zb - .1, -0.15)
        ofs = m.uvo("oak")
        n = 4                                           # 頬は竪板張りの色違いで割る
        for i in range(n):
            t0, t1 = i / n, (i + 1) / n
            p = [A + (D - A) * 0 + (C - B) * t0 + (B - A) * 0, 0]
            top0, top1 = B + (C - B) * t0, B + (C - B) * t1
            zl = lambda P: rf.z(r, sg * max(0.0, abs(float((P - rf.w(0, 0, 0)) @ rf.dirv(0, sg))))) + rf.th - .06
            lo0, lo1 = top0.copy(), top1.copy()
            lo0[2], lo1[2] = min(top0[2], zl(top0)), min(top1[2], zl(top1))
            m.face([lo0, top0, top1, lo1], [m.uvq(h.tb, P[2], float(P @ F.n), ofs) for P in (lo0, top0, top1, lo1)], h.tb, F.u * q, a=m.rnd(.3, .9), g=.3, b=.1)
    if kind == "gable":
        lines = [(tpk, 1.0, zt + W * tpk), (-tpk, 1.0, zt + W * tpk)]
        h.fill(F, -W, W, zt, zr, None, -0.03, h.wall, lines)
        m.fbox(F, -.05, .05, zt, zr - .1, -.04, .01, h.tb, 1)
        th = 0.10
        for q in (-1, 1):
            ze = zt - eo * tpk + .05
            zrr = zr + .05
            be, br = cf - cb(ze + .0), cf - cb(zrr)
            e = q * (W + eo)
            P = [F(e, ze + th, fo), F(e, ze + th, -be - .1), F(0, zrr + th, -br - .1), F(0, zrr + th, fo)]
            slab(m, P if q < 0 else P, th, rf.mat, h.tb, (0, 3) if True else (), b=0.45)
            m.beam(F, [(e, ze + th - .1), (0, zrr + th - .1)], .15, fo + .03, fo - .02, mat=h.tb, ch=0, g=.2)
        ridge_caps(m, F(0, zr + .05 + th, -(cf - cb(zr + .05)) - .1), F(0, zr + .05 + th, fo + .02), rf.mat, 0.12)
    else:
        zz = zt + .02
        D = (zz - zf + .1) / (rf.tp - tpk)
        P = [F(-W - eo, zz - fo * tpk + .11, fo), F(W + eo, zz - fo * tpk + .11, fo), F(W + eo, zz + D * tpk + .11, -D), F(-W - eo, zz + D * tpk + .11, -D)]
        slab(m, P, 0.11, rf.mat, h.tb, (0, 1, 3), b=0.45)
        zr = zz
    if col:
        dp = cf - cb(zt)
        pts = [F(q * W, z, n) for q in (-1, 1) for z, n in ((zf - .2, 0.02), (zt, 0.02), (zt, -dp))]
        if kind == "gable":
            pts += [F(0, zr + .17, fo), F(0, zr + .17, -(cf - cb(zr + .1)))]
        else:
            pts += [F(q * W, zz + D * tpk + .1, -D) for q in (-1, 1)] + [F(q * W, zt + .1, .1) for q in (-1, 1)]
        h.col.append(pts)
    h.perch.append(tuple(F(0, zr + (.2 if kind == "gable" else .3), -.4)))
    h.hooks.append(tuple(F(0, zt + .1, .25)))


def chimney(h, x, y, wx, wy, z0, z1, mat=None, pots=1, col=True, band=True):
    m, mat = h.m, mat or h.stone
    F = [Fr((x + wx / 2, y), (1, 0)), Fr((x, y + wy / 2), (0, 1)), Fr((x - wx / 2, y), (-1, 0)), Fr((x, y - wy / 2), (0, -1))]
    lv = [(z0, z1 - .34, 0.0), (z1 - .34, z1 - .22, .045), (z1 - .22, z1 - .08, .085), (z1 - .08, z1, .03)]
    if not band:
        lv = [(z0, z1 - .1, 0.0), (z1 - .1, z1, .03)]
    for i, f in enumerate(F):
        L = (wy if i % 2 == 0 else wx) / 2
        for a, b, o in lv:
            m.patch(f, [(-L - o, a), (L + o, a), (L + o, b), (-L - o, b)], o, mat, 9 if o else .2, g=0.25 if o == 0 else .5, gi=.15, b=.12, a=.6)
        for (a, b, o), (a2, b2, o2) in zip(lv[:-1], lv[1:]):
            q = max(o, o2)
            p = min(o, o2)
            P = [f(-L - p, b, p), f(L + p, b, p), f(L + q, b, q), f(-L - q, b, q)]
            m.face(P, [(0, 0), (L, 0), (L, .05), (0, .05)], mat, UPZ * (1 if o > o2 else -1), g=.5, b=.4)
    t = SLOT[mat][2]
    c = [F[0](-wy / 2 - .03, z1, .03), F[0](wy / 2 + .03, z1, .03), F[2](-wy / 2 - .03, z1, .03), F[2](wy / 2 + .03, z1, .03)]
    m.face(c, [(p[0] / t, p[1] / t) for p in c], mat, UPZ, g=.95, k=.6)
    al = wx > wy
    for i in range(pots):
        q = 0 if pots == 1 else (i / (pots - 1) - .5) * (max(wx, wy) - .42)
        r, hh = m.rnd(.105, .125), m.rnd(.38, .55)
        o = TILE_UV[h.roofm if h.roofm in TILE_UV else "clay"][i % 5]
        ptm = h.roofm if h.roofm in TILE_UV else mat
        m.lathe((x + (q if al else 0), y + (0 if al else q), z1 - .01), [(0, r * 1.15), (.05, r * 1.1), (.09, r), (hh - .1, r * .84), (hh - .07, r * .98), (hh, r * .96), (hh, r * .7), (hh - .15, r * .66)],
                ptm, 8, a=m.rnd(.3, 1), g=.35, tile=o if ptm in TILE_UV else None, cap=False)
        m.face([A3((x + (q if al else 0) + r * .7 * math.cos(w), y + (0 if al else q) + r * .7 * math.sin(w), z1 + hh - .14)) for w in np.linspace(0, TAU, 7)[:-1]],
               [(o[0], o[1])] * 6, ptm, UPZ, g=1, k=.12)
    if col:
        h.col.append([(x + sx * (wx / 2 + .04), y + sy * (wy / 2 + .04), z) for sx in (-1, 1) for sy in (-1, 1) for z in (z0 + 1.0, z1)])
    h.hooks.append((x, y, z1 - .2))


# ================================================================ 組み立て
SIDES = {"front": (1, 0), "left": (0, 1), "rear": (-1, 0), "right": (0, -1)}


def rect_frames(rc):
    x0, x1, y0, y1 = rc
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    return {"front": (Fr((x1, cy), (1, 0)), (y1 - y0) / 2), "left": (Fr((cx, y1), (0, 1)), (x1 - x0) / 2),
            "rear": (Fr((x0, cy), (-1, 0)), (y1 - y0) / 2), "right": (Fr((cx, y0), (0, -1)), (x1 - x0) / 2)}


def box_pts(rc, z0, z1):
    return [(x, y, z) for x in rc[:2] for y in rc[2:] for z in (z0, z1)]


def body(h, w, d, floors, bays, jet=None, brackets=True, styles=None, col=True, start=0):
    """floors = [(階高, 様式)], bays = {面: [階ごとの割り付け]}, jet = 前面の張り出し累計"""
    jet = jet or [0.0] * len(floors)
    styles = styles or {}
    z, prev = 0.0, None
    for k, (fh, st) in enumerate(floors):
        rc = (-d / 2, d / 2 + jet[k], -w / 2, w / 2)
        for sd, (F, L) in rect_frames(rc).items():
            h.F[(sd, k)] = (F, L)
            s = bays[sd][k]
            if s is None or k < start:
                continue
            h.storey(F, L, z, z + fh, styles.get((sd, k), st), s, ground=k == 0)
        if prev and jet[k] - jet[k - 1] > 0.05:
            F, L = h.F[("front", k)]
            h.jetty(F, L, z, jet[k] - jet[k - 1], [-L + .1, L - .1] + ([-L * .33, L * .33] if brackets else []))
        if col:
            if prev and prev[0] == rc:
                prev[2] = z + fh
            else:
                prev = [rc, -1.0 if k == 0 else z - .2, z + fh]
                h.col.append(prev)
        else:
            prev = [rc, z, z + fh]
        z += fh
    h.col = [box_pts(*c) if isinstance(c, list) and len(c) == 3 and isinstance(c[0], tuple) and len(c[0]) == 4 and not hasattr(c[1], "__len__") else c for c in h.col]
    h.top, h.rc = z, rc
    return rc, z


def roof(h, rc, z, axis="X", pitch=52, ends=("gable", "gable"), tiers=((2.5, "w"), (1.9, "v")), tiers2=None, gstyle="timber", gut=None, pipes=None, build=True, **kw):
    rf = Roof(h, rc, axis, z, pitch, ends, **kw)
    if build:
        rf.build()
    fr = rect_frames(rc)
    for e, sd in enumerate(("rear", "front") if axis == "X" else ("right", "left")):
        if ends[e] in ("gable", "half"):
            F, L = fr[sd]
            tt = (tiers2 or tiers) if e == 0 else tiers
            h.gable(F, L, z, rf.tp, list(tt), gstyle, hh=rf.hh if ends[e] == "half" else None)
    if gut:
        for sg in (-1, 1):
            rf.gutter(sg, gut, (pipes or {-1: (.32,), 1: (-.4,)}).get(sg, (.32,)))
    h.col += rf.hulls()
    zr = z + rf.rise + rf.th + .1
    a, b = (rf.r0 + (rf.H if ends[0] == "hip" else .6)), (rf.r1 - (rf.H if ends[1] == "hip" else .6))
    for t in (0.0, 0.5, 1.0):
        h.perch.append(tuple(rf.w(a + (b - a) * t, 0, zr)))
    for e in (0, 1):
        h.hooks.append(tuple(rf.w(rf.R1 if e else rf.R0, 0, zr - .25)))
    h.ledges.append([tuple(rf.w(a, 0, zr)), tuple(rf.w(b, 0, zr))])
    for sg in (-1, 1):
        h.ledges.append([tuple(rf.w(r, sg * rf.Ho, rf.zside(rf.Ho) + rf.th)) for r in (rf.r0, rf.r1)])
    h.rf = rf
    return rf


def anchor(h, F, u, z):
    mt = "iron" if h.has_iron else h.tb
    kw = dict(mat=mt, ch=0.0, a=.3, g=0.0 if h.has_iron else 1.0, k=1.0 if h.has_iron else .12)
    h.m.beam(F, [(u - .17, z - .24), (u + .17, z + .24)], .05, .034, -.02, **kw)
    h.m.beam(F, [(u - .17, z + .24), (u + .17, z - .24)], .05, .042, -.02, **kw)


def hoist(h, F, zr, tp, n0=.33, L=1.15, hood=True):
    """巻き上げ梁・鉄の環・小庇"""
    m = h.m
    zb = zr - .62
    m.fbox(F, -.09, .09, zb - .12, zb + .12, -.1, L, h.tb, 2, "", a=.7, g=.15)
    for q in (-1, 1):
        m.beam(Fr(F(q * .05, 0, 0), F.u * q), [((L - .35) * (1 if q < 0 else -1) * -1 * q * q * (1), zb - .1), (0, zb - .95)] if False else
               [(-q * (L - .3), zb - .08), (0, zb - .85)], .09, .035, -.035, mat=h.tb, ch=0.008)
    k = 1.0 if h.has_iron else .12
    mt = "iron" if h.has_iron else h.tb
    g = 0 if h.has_iron else 1
    P = lambda a, r, zc: F(0, zc + r * math.cos(a), L - .16 + r * math.sin(a))
    m.tube([P(TAU * i / 10, .085, zb - .19) for i in range(11)], .017, mt, 5, k=k, g=g)
    m.fbox(F, -.10, .10, zb - .135, zb + .13, L - .21, L - .11, mt, 0, "", a=.3, k=k, g=g)
    m.tube([F(0, zb - .27 + .11 * math.cos(TAU * i / 10) - .1, L - .16) + F.u * (.11 * math.sin(TAU * i / 10)) for i in range(11)], .013, mt, 5, k=k, g=g)
    if hood:
        for q in (-1, 1):
            e = .72
            slab(m, [F(q * e, zr - e * tp + .02, n0), F(q * e, zr - e * tp + .02, L + .12), F(0, zr + .02, L + .12), F(0, zr + .02, n0)], .09, h.roofm, h.tb, (0, 1), b=.4)
            m.beam(F, [(q * e, zr - e * tp - .06), (0, zr - .06)], .14, L + .15, L + .1, mat=h.tb, ch=0)
        ridge_caps(m, F(0, zr + .03, n0), F(0, zr + .03, L + .14), h.roofm, .13)
        h.col.append([F(q * u, z, n) for q in (-1, 1) for u, z in ((.72, zr - .72 * tp), (.02, zr + .1)) for n in (n0, L + .12)] + [F(0, zb - .12, n) for n in (n0, L)])
    h.hooks.append(tuple(F(0, zb - .47, L - .16)))


def lantern(h, F, u, z):
    """壁付きの灯り (点灯スロットを持つ家だけ)"""
    if not h.plit:
        return
    m = h.m
    kw = dict(k=1.0 if h.has_iron else .12, g=0.0 if h.has_iron else 1.0)
    mt = "iron" if h.has_iron else h.tb
    m.fbox(F, u - .04, u + .04, z - .15, z + .22, -.01, .03, mt, 1, "2-", a=.3, **kw)
    m.tube([F(u, z + .15, .0), F(u, z + .24, .15), F(u, z + .22, .38), F(u, z + .10, .42)], .013, mt, 5, **kw)
    c = F(u, z - .12, .42)
    f = Fr(c, F.n)
    for i in range(4):
        ff = f.sub(0, 0, 90 * i)
        p = [(-.075, z - .28), (.075, z - .28), (.10, z + .0), (-.10, z + .0)]
        m.face([ff(a, b, .075 + (.025 if j > 1 else 0)) for j, (a, b) in enumerate(p)], [(.3, .3), (.6, .3), (.6, .6), (.3, .6)], "lit", ff.n)
        m.beam(ff, [(-.08, z - .285), (-.105, z + .01)], .02, .10, .06, mat=mt, ch=0, a=.3, **kw)
    m.lathe(c + A3((0, 0, .12 - .02)), [(0, .16), (.05, .13), (.14, .03), (.17, .035), (.19, 0.0)], mt, 6, **kw)
    m.lathe(c + A3((0, 0, -.19)), [(-.03, .03), (0, .11), (.03, .11)], mt, 6, **kw)


def archwall(h, F, L, z0, z1, arches, th, mat, seg=8, ring=True, both=True, n0=0.0):
    """アーチ壁。arches = [(中心u, 半幅, 起拱点z)]。前後面・内輪・迫石の輪"""
    m = h.m
    t = SLOT[mat][2]
    for sg, n in ((1, n0), (-1, n0 - th)):
        if sg < 0 and not both:
            continue
        a = -L
        FF = F if sg > 0 else Fr(F(0, 0, 0), -F.n)
        nn = n if sg > 0 else -n
        for uc, r, zs in arches + [(L, 0, 0)]:
            b = uc - r
            if b - a > .02:
                q = (a, b) if sg > 0 else (-b, -a)
                m.patch(FF, [(q[0], z0), (q[1], z0), (q[1], z1), (q[0], z1)], nn, mat, .2, g=.35, b=.1, a=.6)
            if r:
                pts = [(uc - r * math.cos(math.pi * i / seg), zs + r * math.sin(math.pi * i / seg)) for i in range(seg + 1)]
                for i in range(seg):
                    (u0, y0), (u1, y1) = pts[i], pts[i + 1]
                    P = [(u0, y0), (u1, y1), (u1, z1), (u0, z1)]
                    m.face([F(u, z, n) for u, z in P], [((u * sg + F.o[1]) / t, z / t) for u, z in P], mat, F.n * sg, g=[.4, .4, .2, .2], a=.6)
            a = uc + r
    for uc, r, zs in arches:
        path = [(uc - r, z0)] + [(uc - r * math.cos(math.pi * i / seg), zs + r * math.sin(math.pi * i / seg)) for i in range(seg + 1)] + [(uc + r, z0)]
        l = 0
        for (u0, y0), (u1, y1) in zip(path[:-1], path[1:]):
            dl = math.dist((u0, y0), (u1, y1))
            m.face([F(u0, y0, n0), F(u1, y1, n0), F(u1, y1, n0 - th), F(u0, y0, n0 - th)], [(0, l / t), (0, (l + dl) / t), (th / t, (l + dl) / t), (th / t, l / t)],
                   mat, F.u * (uc - (u0 + u1) / 2) + UPZ * (zs - .01 - (y0 + y1) / 2 if y0 >= zs else 0), g=.4, a=.55, b=.15)
            l += dl
        if ring:
            for i in range(seg + 1):                    # 迫石
                a0, a1 = math.pi * i / (seg + 1) + .012, math.pi * (i + 1) / (seg + 1) - .012
                ro, nn = r + (.34 if i == seg // 2 else .27), n0 + (.045 if i == seg // 2 else .028)
                P = [(uc - q * math.cos(a), zs + q * math.sin(a)) for q, a in ((r - .005, a0), (r - .005, a1), (ro, a1), (ro, a0))]
                o = (m.rnd(), m.rnd())
                va = m.rnd(.3, 1)
                m.face([F(u, z, nn) for u, z in P], [(o[0] + u / t, o[1] + z / t) for u, z in P], mat, F.n, a=va, g=.2)
                for j in range(4):
                    p, q = P[j], P[(j + 1) % 4]
                    m.face([F(*p, nn), F(*q, nn), F(*q, n0 - .02), F(*p, n0 - .02)], [(o[0], 0), (o[0] + .1, 0), (o[0] + .1, .02), (o[0], .02)], mat,
                           F(*(A3(p) + A3(q)) / 2) - F(*(sum(A3(x) for x in P) / 4)), a=va, g=.35)
            for q in (-1, 1):                           # 起拱石
                m.fbox(F, uc + q * r - (.10 if q > 0 else .02), uc + q * r + (.02 if q > 0 else .10), 0, 0, 0, 0, mat) if False else None


def pillar(h, x, y, z0, z1, s=.2, mat=None):
    """面取りした独立柱"""
    m, mat = h.m, mat or h.tb
    a, c = s / 2, s / 2 - .014
    p = [(a, -c), (a, c), (c, a), (-c, a), (-a, c), (-a, -c), (-c, -a), (c, -a)]
    off, va, l = m.uvo(mat), m.rnd(.3, .9), 0.0
    for i in range(8):
        (x0, y0), (x1, y1) = p[i], p[(i + 1) % 8]
        d = math.dist(p[i], p[(i + 1) % 8])
        m.face([(x + x0, y + y0, z0), (x + x1, y + y1, z0), (x + x1, y + y1, z1), (x + x0, y + y0, z1)],
               [m.uvq(mat, 0, l, off), m.uvq(mat, 0, l + d, off), m.uvq(mat, z1 - z0, l + d, off), m.uvq(mat, z1 - z0, l, off)],
               mat, (x0 + x1, y0 + y1, 0), g=[.4, .4, .15, .15], a=va)
        l += d


def deck(h, rc, z, mat, under=None, th=.12, edges=()):
    m = h.m
    t = SLOT[mat][2]
    x0, x1, y0, y1 = rc
    nx, ny = max(1, round((x1 - x0) / 2.5)), max(1, round((y1 - y0) / 2.5))
    X, Y = np.linspace(x0, x1, nx + 1), np.linspace(y0, y1, ny + 1)
    for i in range(nx):
        for j in range(ny):
            p = [(X[i], Y[j]), (X[i + 1], Y[j]), (X[i + 1], Y[j + 1]), (X[i], Y[j + 1])]
            uv = [(q[1] / t, q[0] / t) if SLOT[mat][3] == "g" else (q[0] / t, q[1] / t) for q in p]
            m.face([(*q, z) for q in p], uv, mat, UPZ, g=[m.rnd(.1, .5) for _ in p], b=[m.rnd(0, .5) for _ in p])
            if under:
                m.face([(*q, z - th) for q in p], [(q[1] / 2, q[0] / 2) for q in p], under, -UPZ, g=.4)
    for sd in edges:
        F, L = rect_frames(rc)[sd]
        m.fbox(F, -L, L, z - th - .04, z + .005, -.08, .03, under or mat, 0, "2-", g=.3)


def rail(h, A, B, z, hh=1.0, step=.19, mat=None, post=True):
    m, mat = h.m, mat or h.tb
    A, B = A3((*A, 0.0)), A3((*B, 0.0))
    d = B - A
    L = float(np.linalg.norm(d))
    d /= L
    s = np.cross(UPZ, d)
    c = (A + B) / 2
    m.obox(c + UPZ * (z + hh), (d, UPZ, s), (L / 2, .035, .06), mat, 0, "", a=.8, g=.1)
    m.obox(c + UPZ * (z + .14), (d, UPZ, s), (L / 2, .03, .03), mat, 0, "0- 0+", a=.6, g=.3)
    n = round(L / step)
    for i in range(1, n):
        m.obox(A + d * (L * i / n) + UPZ * (z + hh / 2 + .06), (d, UPZ, s), (.018, hh / 2 - .10, .018), mat, 1, "1- 1+", a=m.rnd(.3, 1), g=.2)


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


def finish(h):
    """結合・AO・衝突・データ"""
    ob = h.m.build(h.name)
    print("  dead uv", h.name, fix_dead_uv(ob, lambda n: next((v[2] for v in SLOT.values() if v[0] == n), 2.0)))
    settle(h, ob)
    cols = [ucx_hull(h.name, [tuple(map(float, p)) for p in c], i) for i, c in enumerate(h.col)]
    lo, hi = bounds(ob)
    wall = {"rubble": "Stone", "ashlar": "Stone", "brick": "Stone", "plank": "Wood"}.get(h.wall, "Plaster")
    kit = {"wall": wall, "floor": "Stone" if h.name == "SM_House_M" else "Roof", "flags": [], "hooks": [ue_loc(p) for p in h.hooks], "perch": [ue_loc(p) for p in h.perch],
           "ledges": [[ue_loc(p) for p in q] for q in h.ledges], "tris": tris(ob), "size": [round((hi[i] - lo[i]) * 100, 1) for i in range(3)]}
    return ob, cols, kit


# ================================================================ 各棟
def house_a():
    h = House("SM_House_A", 11, "cream", lit=.38, shutters=.0, apron="..xk")
    rc, z = body(h, 7, 10, [(3.2, "timber"), (2.8, "timber"), (2.8, "timber")],
                 {"front": ["w.D", "/w.w\\", "xwwwx"], "rear": ["d.w", "kw.k", ".ww/"],
                  "left": [".v...v", "Sw.kwS", "/w..w\\"], "right": ["..v.w.", "kwx.wk", "/..w.\\"]}, jet=[0, .3, .6])
    rf = roof(h, rc, z, "X", 52, tiers=((2.45, "wlw"), (1.7, "v")), tiers2=((2.4, "w.w"), (1.7, "v")), gut="oak", sag=.10)
    hoist(h, Fr((rf.R1 - .32, 0), (1, 0)), z + rf.rise + rf.th - .02, rf.tp)
    chimney(h, -2.2, 1.0, .62, .9, 11.0, 14.5, pots=2)
    for u, zz in ((-3.0, 3.35), (3.1, 3.35), (0.2, 6.15)):
        anchor(h, h.F[("left", 0)][0], u, zz)
        anchor(h, h.F[("right", 0)][0], -u, zz)
    lantern(h, h.F[("front", 0)][0], .55, 2.35)
    return h


def house_b():
    h = House("SM_House_B", 23, "ochre", stone="ashlar", lit=.42, apron=".xc")
    rc, z = body(h, 8.5, 11, [(3.2, "stone"), (2.8, "timber"), (2.8, "timber")],
                 {"front": ["s.ds", "SwW.wS", "kw.W.k"], "rear": [".d.w", "xw.wx", "/w.w\\"],
                  "left": [".w..w.", "Sw.xw.S", "kw..wk"], "right": [".q..q.", "k.wx.k", "/.w.w\\"]}, jet=[0, .3, .3])
    F, L = h.F[("front", 0)]
    m = h.m
    rf = roof(h, rc, z, "X", 51, ends=("gable", "half"), tiers=((2.55, "/ww\\"),), tiers2=((2.5, "w.w"), (1.9, "v")), gut="oak", hh=2.55, hp=60, sag=.08)
    for u0, u1 in ((-3.9, -1.25), (1.35, 3.95)):        # 店の跳ね上げ台と小庇
        m.fbox(F, u0, u1, .80, .86, .03, .44, h.tb, 0, "", g=.3)
        for u in (u0 + .25, u1 - .25):
            h.bracket(Fr(F(0, 0, .45), F.n), u, .80, .42, .34, .08)
    slab(m, [F(-4.15, 2.72, .62), F(4.15, 2.72, .62), F(4.15, 3.02, .02), F(-4.15, 3.02, .02)], .07, "clay", "oak", (0, 1, 3), b=.5)
    for u in (-4.0, -1.1, 1.1, 4.0):
        h.bracket(Fr(F(0, 0, .5), F.n), u, 2.70, .48, .45, .10)
    chimney(h, -3.0, -1.6, .7, 1.0, 10.6, 15.0, pots=3)
    dormer(h, rf, 1.4, 1, 1.1, "shed")
    dormer(h, rf, -1.4, -1, 1.1, "shed")
    lantern(h, F, .95, 2.35)
    h.col.append([F(u, zz, n) for u in (-4.15, 4.15) for zz, n in ((2.65, .62), (2.72, .62), (3.02, 0), (2.8, 0))])
    for u in (-3.4, 0, 3.4):
        anchor(h, h.F[("left", 0)][0], u, 3.0)
        anchor(h, h.F[("right", 0)][0], u, 3.0)
    return h


def house_c():
    h = House("SM_House_C", 37, "white", paint="bottle", shutters=.95, apron=".")
    rc, z = body(h, 6, 9, [(3.2, "plaster"), (2.8, "timber")],
                 {"front": [".w.d", ".w.w."], "rear": ["d.w.", ".v.w."], "left": ["..w..", "/.w.\\"], "right": [".w..v.", "k.w..k"]}, jet=[0, .3])
    rf = roof(h, rc, z, "X", 50, ends=("half", "half"), tiers=((1.9, ".w."),), gut="bottle", hh=1.9, hp=56, sag=.13, eo=.46)
    chimney(h, 1.2, -1.0, .6, .6, 8.0, 10.95, pots=1)
    return h


def house_d():
    h = House("SM_House_D", 41, "worn", stone="brick", paint="teal", shutters=.8, apron="..k")
    rc, z = body(h, 9.5, 9, [(3.2, "brick"), (2.8, "timber"), (2.8, "timber")],
                 {"front": ["w.D.w", "Mw.w.wM", "x.w.w.x"], "rear": [".w.d.w", "k.w.w.k", ".v.w.v."],
                  "left": [".v.w.", "/w.w\\", "/w.w\\"], "right": [".w...", "/.w.\\", "xw.wx"]}, jet=[0, .3, .3])
    rf = roof(h, rc, z, "Y", 52, tiers=((2.4, "/w.w\\"), (1.8, "v")), gut="teal", sag=.12, pipes={-1: (.35,), 1: (.35, -.35)})
    dormer(h, rf, -2.2, -1, 1.2)
    dormer(h, rf, 2.1, -1, 1.2)
    chimney(h, -1.1, 0.2, .9, .62, 11.6, 15.6, pots=2)
    for u in (-3.0, 3.0):
        anchor(h, h.F[("left", 0)][0], u, 3.05)
        anchor(h, h.F[("right", 0)][0], u, 3.05)
    return h


def house_e():
    h = House("SM_House_E", 53, "cream", timber="oxide", stone="trim", lit=.45, apron=".xcc", door="oxide")
    h.m.lean = 3.0
    h.sillstone = True
    fl = [(3.2, "stone"), (2.8, "timber"), (2.8, "timber"), (2.8, "timber")]
    st = {("front", k): "plaster" for k in (1, 2, 3)}
    rc, z = body(h, 11, 12, fl, {"front": [".w.D.w.", ".t.....t.", ".t.....t.", ".w.w.w.w."], "rear": ["w.g.w", "xw.w.wx", "kw.w.wk", ".w.v.w."],
                                 "left": [".v..w..v.", "xw.w.w.x", "Sw.w.w.S", "/w..w..w\\"], "right": [".w..q..w.", "Sw..w.wS", "xw.w..wx", "/.w.w.\\"]}, styles=st)
    rf = roof(h, rc, z, "X", 52, ends=("gable", "wall"), tiers2=((2.5, "/w.w\\"), (2.2, "w"), (1.6, "v")), vo=(.3, -.06), gut="oxide", sag=.08)
    stepgable(h, h.F[("front", 0)][0], 5.5, z, rf.tp)
    F = h.F[("front", 0)][0]
    m = h.m
    for zz in (3.2, 6.0, 8.8, 11.6):                     # 胴蛇腹
        for a, b in (((-5.5, -1.35), (1.35, 5.5)) if zz < 8.7 else ((-5.5, 5.5),)):
            m.fbox(F, a, b, zz - .09, zz + .09, -.02, .07, "trim", 0, "2-", g=.3, b=.25)
            m.fbox(F, a, b, zz - .16, zz - .09, -.02, .04, "trim", 0, "2- 1+", g=.3)
    for q in (-1, 1):                                    # 隅石
        i, zz = 0, .5
        while zz < 11.3:
            if not any(abs(zz + .2 - s) < .3 for s in (3.2, 6.0, 8.8)):
                m.fbox(F, *sorted((q * 5.504, q * (5.5 - (.62 if i % 2 else .38)))), zz, zz + .42, -.02, .035, "trim", 0, "2-", g=.15)
            zz += .44
            i += 1
    # 出窓 (2・3 階)
    ox = (5.6, 6.75, -1.25, 1.25)
    ff = rect_frames(ox)
    for k, zz in enumerate((3.35, 5.95)):
        for sd in ("front", "left", "right"):
            f, L = ff[sd]
            h.storey(f, L, zz, zz + 2.6, "timber", "W" if sd == "front" else ".", post=.15)
            if sd == "front":                            # 腰板の扇彫り
                for u0 in (-.62, .62):
                    for a in np.linspace(.12, math.pi - .12, 7):
                        m.beam(f, [(u0 + .07 * math.cos(a), zz + .26 + .07 * math.sin(a)), (u0 + .5 * math.cos(a), zz + .26 + .5 * math.sin(a))], .075, .012 - .004 * math.cos(a), -.02, mat="oxide", ch=0)
    for i, (dx, dy, a, b) in enumerate(((1.1, 1.25, 3.18, 3.36), (.8, .98, 3.0, 3.18), (.5, .7, 2.82, 3.0), (.24, .42, 2.62, 2.82))):
        f, L = rect_frames((5.5, 5.5 + dx, -dy, dy))["front"]
        m.fbox(f, -dy, dy, a, b, -dx, .04, "trim", 0, "2-", g=.4, b=.2)
    zt = 8.55
    P = {s: A3(p, float) for s, p in {"a": (7.0, -1.5, zt), "b": (7.0, 1.5, zt), "c": (5.45, 1.5, zt), "d": (5.45, -1.5, zt), "e": (5.45, -.55, zt + 1.05), "f": (5.45, .55, zt + 1.05)}.items()}
    for q in (("a", "b", "f", "e"), ("b", "c", "f", "f"), ("d", "a", "e", "e")):
        pts = [P[i] for i in dict.fromkeys(q)]
        n = np.cross(pts[1] - pts[0], pts[2] - pts[0])
        m.face(pts, [((p[1] if abs(n[0]) > abs(n[1]) else p[0]) / 2, (p[2] - zt) * .7) for p in pts], "clay", UPZ, b=.5, g=.2)
    m.face([P["a"], P["b"], P["c"], P["d"]], [(0, 0), (1, 0), (1, .5), (0, .5)], "oxide", -UPZ)
    for i, j in (("a", "b"), ("b", "c"), ("d", "a")):
        c = (P[i] + P[j]) / 2
        m.obox(c - UPZ * .06, (unit(P[j] - P[i]), UPZ, unit(np.cross(P[j] - P[i], UPZ))), (math.dist(P[i], P[j]) / 2 + .02, .07, .035), "oxide", 0)
    h.col.append([(x, y, zz) for x, y in ((5.4, -1.25), (5.4, 1.25), (6.77, -1.25), (6.77, 1.25)) for zz in (3.1, 8.7)] + [(5.4, .55, 9.6), (5.4, -.55, 9.6)])
    h.perch.append((6.3, 0, 9.05))
    chimney(h, -2.5, -2.4, .7, 1.1, 15.0, 19.3, pots=3)
    chimney(h, 1.5, 2.8, .7, .7, 15.0, 18.6, pots=1)
    dormer(h, rf, -1.0, 1, 1.15)
    dormer(h, rf, -1.0, -1, 1.15)
    lantern(h, F, 1.5, 2.45)
    lantern(h, F, -1.5, 2.45)
    return h


def stepgable(h, F, Hw, ze, tp, th=.36):
    """階段破風: 層ごとの壁 + 笠石 + 擬宝珠"""
    m = h.m
    s = Hw / 5.5
    lay = [".w.w.w.", ".w.w.", "w.w", ".v.", ".", "."]
    z0 = 0.0
    for j, bays in enumerate(lay):
        a = Hw - j * s
        z1 = (j + 1) * s * tp + .42 if j < 5 else z0 + 1.0
        if j == 5:
            a = .42
        e = h.layout(a, bays, .1)
        for i, ch in enumerate(bays):
            h.bay(F, e[i], e[i + 1], ze + z0, ze + z1, ch, "plaster", zf=ze + z0 - .55, sideL=.5, sideR=.5)
        m.fbox(F, -a, a, ze + z0, ze + z1, -th, -.001, h.wall, 0, "2+ 1-", g=.35, b=.3)
        w = s if j < 4 else (s - .0 if j == 4 else .42)
        for q in ((-1, 1) if j < 5 else (0,)):
            lo, hi = sorted((q * (a + .05), q * (a - w - .02))) if q else (-a - .07, a + .07)
            if j == 4 and q:
                lo, hi = sorted((q * (a + .05), q * .40))
            m.fbox(F, lo, hi, ze + z1 - .02, ze + z1 + .09, -th - .05, .07, "trim", 0, "", g=.25, b=.5)
            if j in (0, 2, 4, 5):
                c = F(q * (a - .16) if q else 0, 0, -th / 2)
                k = 1.0 if q else 1.5
                m.lathe(c + UPZ * (ze + z1 + .08), [(0, .15 * k), (.08 * k, .15 * k), (.10 * k, .08 * k), (.2 * k, .06 * k), (.24 * k, .12 * k), (.34 * k, .165 * k), (.44 * k, .12 * k), (.5 * k, .04 * k), (.6 * k, 0.0)], "trim", 7, b=.3, a=m.rnd(.4, .9))
        if j < 5:
            m.fbox(F, -a + (s if False else 0), a, ze + z0 - .0, ze + z0 + .07, -.02, .05, "trim", 0, "2-", g=.3) if j else None
        h.col.append([F(q * a, zz, n) for q in (-1, 1) for zz in (ze + max(0, z0 - .3), ze + z1 + .09) for n in (-th, .05)])
        if j < 5:
            h.perch.append(tuple(F(a - .5, ze + z1 + .09, -.18)))
        z0 = z1
    # 層の衝突は 2 段ずつまとめる
    c = h.col[-6:]
    del h.col[-6:]
    h.col += [c[0], c[1], c[2], c[3], c[4] + c[5]]


def house_f():
    h = House("SM_House_F", 67, "sage", lit=.3, apron="x..c")
    rc, z = body(h, 6.5, 12, [(3.2, "stone"), (2.8, "timber"), (2.8, "timber"), (2.8, "timber")],
                 {"front": ["wd", "SwwS", "kwwk", "/ww\\"], "rear": [".w.d", "k.wk", "/w./", "xw.x"],
                  "left": [".v...w.", "Sw..x.wS", "kw.x.w.k", "/.w..w.\\"], "right": ["..w...v.", "k.w.x..k", "S.w...wS", "/w..x.w\\"]}, jet=[0, .3, .6, .9])
    rf = roof(h, rc, z, "X", 54, tiers=((2.3, "ww"), (1.7, "v")), tiers2=((2.3, "l"), (1.7, "v")), gut="oak", sag=.11, vo=(.28, .5))
    chimney(h, -1.0, -1.3, .62, .8, 13.6, 17.0, pots=2)
    chimney(h, -4.6, 0.7, .6, .6, 14.0, 17.0, pots=1)
    dormer(h, rf, 1.8, 1, 1.05, "gable")
    F = Fr((rf.r1, 0), (1, 0))
    m = h.m
    hoist(h, Fr((rf.R0 + .28, 0), (-1, 0)), z + rf.rise + rf.th - .02, rf.tp)
    return h


def house_g():
    h = House("SM_House_G", 71, "rose", stone="rubble", roof="slate", lit=.35, apron=".x")
    rc, z = body(h, 10, 10, [(3.2, "stone"), (2.8, "timber"), (2.8, "timber")],
                 {"front": ["..wDw.", "...w.wS", "...W.wk"], "rear": [".w.d.w.", "Sw.w.wS", "/w.w.w\\"],
                  "left": [".w..w.", "kw.xw.k", "/w..w\\"], "right": [".w..w...", "Sw.w....", "/w.w...."]}, jet=[0, 0, 0])
    rf = roof(h, rc, z, "X", 50, ends=("half", "gable"), tiers=((2.5, "w.w"), (2.2, "v")), tiers2=((3.2, ".w.w."),), hh=3.2, gut="oak", sag=.07, pipes={-1: (-.4,), 1: (-.4,)})
    # 隅の塔
    m = h.m
    n, R, cx, cy = 12, 1.5, 5 - .72, -5 + .72     # 隅から 0.78 m 張り出す
    ap, L = R * math.cos(math.pi / n), R * math.sin(math.pi / n)
    lv = [2.95, 5.95, 8.75, 11.5]
    m.lathe((cx, cy, 0), [(1.2, .0), (1.25, .30), (1.45, .40), (1.5, .72), (1.85, .92), (2.25, 1.22), (2.35, 1.42), (2.68, 1.46), (2.95, 1.53)], "rubble", 20, g=.35, a=.6, cap=False)
    m.lathe((cx, cy, 0), [(11.4, 1.53), (11.5, 1.60), (11.58, 1.68)], "oak", 24, g=.3, cap=False)
    prof = [(11.46, 1.80), (11.55, 1.82), (11.95, 1.50), (12.6, 1.16), (13.6, .72), (14.6, .28), (15.0, .10)]
    rows, uvs, l, seg = [], [], 0, 24
    for i, (zz, r) in enumerate(prof):
        l += math.dist(prof[i], prof[i - 1]) if i else 0
        rows.append([(cx + r * math.cos(TAU * q / seg), cy + r * math.sin(TAU * q / seg), zz + .012 * math.sin(q * 2.3 + i)) for q in range(seg + 1)])
        uvs.append([(-q / seg * 4.0, l / 2) for q in range(seg + 1)])
    m.grid(rows, uvs, "slate", g=.12, b=.3, a=.6, out=lambda p0: p0 - A3((cx, cy, 11)))
    m.face(rows[0][:-1], [(p[0] / 2, p[1] / 2) for p in rows[0][:-1]], "oak", -UPZ, g=.5)
    m.lathe((cx, cy, 14.95), [(0, .13), (.10, .12), (.14, .05), (.3, .045), (.36, .12), (.46, .15), (.56, .12), (.62, .03), (1.05, .012), (1.07, 0)], "oak", 8, k=.3, g=.8)
    for i in range(n):
        a = TAU * (i + .5) / n
        d = (math.cos(a), math.sin(a))
        F = Fr((cx + ap * d[0], cy + ap * d[1]), d)
        Fc = Fr((cx + R * math.cos(TAU * i / n), cy + R * math.sin(TAU * i / n)), (math.cos(TAU * i / n), math.sin(TAU * i / n)))
        for k in range(3):
            z0, z1 = lv[k], lv[k + 1]
            ends = [(cx + R * math.cos(TAU * q / n), cy + R * math.sin(TAU * q / n)) for q in (i, i + 1)]
            inside = all(x < 5 and y > -5 for x, y in ends)
            if k < 2 and inside:
                continue
            vis = cx + ap * d[0] > 5.3 or cy + ap * d[1] < -5.3
            win = (i % 2 == 0 and vis) if k < 2 else i % 3 != 1
            if win:
                hh = 1.35 if k < 2 else 1.1
                zz = z0 + (.95 if k < 2 else 1.05)
                h.fill(F, -L, L, z0, z1, (-.24, .24, zz - .02, zz + hh + .02), -.03, "rose")
                h.window(F, 0, zz, .42, hh, .015, 0, sash=1, cols=2, rows=4, c=.045, state="none")
            else:
                h.fill(F, -L, L, z0, z1, None, -.03, "rose")
            for zz, w, nn in ((z0 + .07, .15, .02), (z1 - .08, .14, .02)):
                m.beam(F, [(-L - .01, zz), (L + .01, zz)], w, nn, -.05, mat="oak", caps=(False, False), ch=0)
        for k in range(3):
            am = TAU * i / n
            if k < 2 and cx + R * math.cos(am) < 5.02 and cy + R * math.sin(am) > -5.02:
                continue
            m.beam(Fc, [(0, lv[k]), (0, lv[k + 1])], .13, .022, -.08, mat="oak", caps=(False, False), ch=0.0, bow=0)
    h.col.append([(cx + R * 1.02 * math.cos(TAU * i / 10), cy + R * 1.02 * math.sin(TAU * i / 10), zz) for i in range(10) for zz in (2.7, 11.5)])
    h.col.append([(cx + 1.8 * math.cos(TAU * i / 10), cy + 1.8 * math.sin(TAU * i / 10), 11.5) for i in range(10)] + [(cx + .75 * math.cos(TAU * i / 8), cy + .75 * math.sin(TAU * i / 8), 13.5) for i in range(8)] + [(cx, cy, 15.4)])
    h.col.append([(cx + r * math.cos(TAU * i / 8), cy + r * math.sin(TAU * i / 8), zz) for i in range(8) for r, zz in ((.6, 1.3), (1.46, 2.7))])
    h.hooks.append((cx, cy, 15.3))
    chimney(h, -2.4, 1.9, .7, .9, 11.6, 15.6, pots=2)
    lantern(h, h.F[("front", 0)][0], 2.7, 2.35)
    return h


def arcade(h, w, x1, dep, z1, n, r, zs, mat, piers=.0, ends=True):
    """正面の歩廊。地面から z1 まで。衝突は柱と上の帯"""
    m = h.m
    F = Fr((x1, 0), (1, 0))
    L, th = w / 2, .55
    pit = w / n
    arch = [(-L + pit * (i + .5), r, zs) for i in range(n)]
    archwall(h, F, L, -1.0, z1, arch, th, mat)
    for uc in [-L] + [-L + pit * i for i in range(1, n)] + [L]:   # 柱の沓石と起拱の帯
        a, b = max(-L, uc - (pit / 2 - r) - .03), min(L, uc + (pit / 2 - r) + .03)
        for zz, hh, o in ((-.2, .52, .04), (zs - .16, .16, .05)):
            m.fbox(F, a, b, zz, zz + hh, -th - .03, o, mat, 0, "1-", g=.35, b=.3 if zz < 0 else .1)
        h.col.append([F(u, zz, nn) for u in (a + .03, b - .03) for zz in (-1, zs + r * .55) for nn in (0, -th)])
    h.col.append([F(u, zz, nn) for u in (-L, L) for zz in (zs + r * .62, z1) for nn in (0, -th)])
    if ends:
        for sg in (-1, 1):
            Fs = Fr((x1 - dep / 2, sg * L), (0, sg))
            rr = (dep - .55) / 2 - .08
            archwall(h, Fs, dep / 2, -1.0, z1, [(.275 * sg, rr, z1 - rr - .55)], .5, mat, n0=-.002)
    nb = 5
    m.face([(x1 - dep, -L, z1 - .02), (x1, -L, z1 - .02), (x1, L, z1 - .02), (x1 - dep, L, z1 - .02)], [(0, 0), (0, dep / 2), (w / 2, dep / 2), (w / 2, 0)], h.tb, -UPZ, g=.4)
    for i in range(round(w / .95)):
        y = -L + .5 + (w - 1.0) * i / (round(w / .95) - 1)
        m.obox((x1 - dep / 2, y, z1 - .12), ((1, 0, 0), (0, 1, 0), (0, 0, 1)), (dep / 2, .08, .10), h.tb, 0, "0- 0+ 2+", a=m.rnd(.3, .9), g=.3)
    for i in range(nb):
        y0, y1 = -L + w * i / nb, -L + w * (i + 1) / nb
        m.face([(x1 - dep, y0, .05), (x1 + .04, y0, .05), (x1 + .04, y1, .05), (x1 - dep, y1, .05)], [(p[0] / SLOT[mat][2], p[1] / SLOT[mat][2]) for p in ((0, y0), (dep, y0), (dep, y1), (0, y1))], mat, UPZ, g=.35, b=.25)


def house_h():
    h = House("SM_House_H", 83, "cream", stone="ashlar", paint="oxide", shutters=.75, apron=".xk")
    h.m.lean = 5.8
    x1 = 4.5
    rc, z = body(h, 12, 9, [(3.2, "stone"), (2.8, "timber"), (2.8, "timber")],
                 {"front": [None, "Mw.w.w.wM", "k.w.w.w.k"], "rear": ["w.d..w", "k.w.w.w.k", "/w..w..w\\"],
                  "left": [None, "/w.w\\", "Sw.wS"], "right": [None, "Sw.wS", "/w.w\\"]}, jet=[0, .3, .3], col=False)
    g = rect_frames((-4.5, x1 - 2.2, -6, 6))
    h.storey(*g["front"], 0, 3.2, "stone", ".w.d.w.d.", ground=True)
    h.storey(*g["left"], 0, 3.2, "stone", ".w.w.", ground=True)
    h.storey(*g["right"], 0, 3.2, "stone", "..w..", ground=True)
    arcade(h, 12, x1, 2.2, 3.2, 3, 1.55, 1.25, "ashlar")
    h.col += [box_pts((-4.5, x1 - 2.2, -6, 6), -1, 3.2), box_pts(rc, 3.05, z)]
    rf = roof(h, rc, z, "Y", 52, tiers=((2.4, "/w.w\\"), (1.8, "v")), gut="oxide", sag=.11, pipes={-1: (), 1: (.4, -.4)})
    for r in (-3.7, 0.1, 3.8):
        dormer(h, rf, r, -1, 1.15)
    chimney(h, -1.0, -2.0, .95, .65, 11.4, 15.6, pots=3)
    # 14 個以内に収めるため屋根の軒 2 枚を 1 つの板にはせず、柱の外側 2 本を帯と兼用
    return h


def house_i():
    h = House("SM_House_I", 97, "rubble", stone="rubble", lit=1.0, door="oak")
    h.has_iron = True
    rc, z = body(h, 8, 8, [(3.2, "stone"), (2.8, "timber")], {"front": [".g.w.", "./w.w\\."], "rear": [".w.d.", ".w..w."], "left": [".w..", "/w.w\\"], "right": ["..w.", "k...k"]},
                 styles={(s, 1): "stone" for s in ("left", "right", "rear", "front")})
    rf = roof(h, rc, z, "X", 48, ends=("hip", "hip"), gut=None, sag=.05, eo=.5)
    m = h.m
    # 大煙突 (右の壁に張り付く)
    chimney(h, -.6, -3.55, 1.5, 1.35, -1.0, 11.6, pots=0)
    F = Fr((-.6, -4.225), (0, -1))
    m.fbox(F, -.98, .98, -1, 2.6, -.2, .16, "rubble", 0, "2-", g=.4, b=.3)
    m.face([F(-.98, 2.6, .16), F(.98, 2.6, .16), F(.75, 3.3, 0), F(-.75, 3.3, 0)], [(0, 0), (.8, 0), (.7, .3), (.1, .3)], "rubble", UPZ + F.n, b=.6, g=.4)
    for q in (-1, 1):
        m.face([F(q * .98, 2.6, .16), F(q * .98, 2.6, -.3), F(q * .75, 3.3, -.3), F(q * .75, 3.3, 0)], [(0, 0), (.2, 0), (.2, .3), (0, .3)], "rubble", F.u * q + UPZ * .3, b=.4, g=.4)
    for zz in (7.4, 9.2):                                # 煙突の鉄帯
        for f, L in rect_frames((-.6 - .75, -.6 + .75, -3.55 - .675, -3.55 + .675)).values():
            m.fbox(f, -L - .012, L + .012, zz, zz + .07, -.01, .014, "iron", 0, "2-", a=.4)
    m.lathe((-.6, -3.55, 11.6), [(0, .42), (.32, .36), (.34, .44), (.40, .44), (.40, .36)], "iron", 10, a=.5, cap=False)
    # 帆布の庇
    F, L = h.F[("front", 0)]
    ub, ua = 3.75, -3.75
    n = 7
    top = [(ua + (ub - ua) * i / n) for i in range(n + 1)]
    sagz = lambda i, t: -.10 * math.sin(math.pi * (i % 1 if False else (i / n * 3) % 1)) * t
    rows = [[F(u, 3.12 - 1.0 * t + sagz(i, t) - .14 * math.sin(math.pi * t), .06 + 1.75 * t) for i, u in enumerate(top)] for t in (0, .33, .66, 1)]
    uv = [[(u, t * 2) for u in top] for t in (0, .33, .66, 1)]
    m.grid(rows, uv, "madder", g=.25, a=.8, out=UPZ)
    m.grid([[p - UPZ * .012 for p in r] for r in rows], uv, "madder", g=.4, a=.5, out=-UPZ)
    fr = rows[-1]
    for i in range(n):                                   # 前垂れ
        a, b = fr[i], fr[i + 1]
        mid = (a + b) / 2 - UPZ * .27
        P = [a, b, b - UPZ * .16, mid, a - UPZ * .16]
        for sg in (1, -1):
            m.face([p + F.n * .004 * sg for p in P], [(0, .3), (1, .3), (1, .1), (.5, 0), (0, .1)], "madder", F.n * sg, a=.7 if i % 2 else .4, g=.3)
    for u in (ua + .1, 0.2, ub - .1):
        p = F(u, 0, 1.72)
        pillar(h, p[0], p[1], 0.0, 2.02, .10)
        m.tube([F(u, 2.02, 1.72), F(u, 3.05, .05)], .022, "iron", 5)
        h.col.append(box_pts((p[0] - .06, p[0] + .06, p[1] - .06, p[1] + .06), 0, 2.02))
    m.fbox(F, ua, ub, 1.98, 2.08, 1.67, 1.77, "oak", 0, "")
    h.col.append([F(u, zz, nn) for u in (ua, ub) for zz, nn in ((3.12, .02), (3.0, .02), (2.1, 1.8), (1.95, 1.8))])
    h.hooks.append(tuple(F(0, 2.0, 1.8)))
    # 金敷き台と水槽
    hf = F(-2.9, 0, .55)
    m.lathe(hf, [(-.3, .34), (0, .33), (.42, .31), (.44, .29), (.44, .26), (.30, .25)], "oak", 10, g=.4, cap=False)
    m.face([hf + A3((.25 * math.cos(a), .25 * math.sin(a), .33)) for a in np.linspace(0, TAU, 9)[:-1]], [(0, 0)] * 8, "iron", UPZ, k=.4)
    dormer(h, rf, .2, 1, 1.0, "shed")
    lantern(h, F, 1.05, 2.45) if False else None
    h.perch.append((0, 0, z + rf.rise + .3))
    return h


def house_j():
    h = House("SM_House_J", 101, "slatep", roof="slate", paint="ivory", shutters=.85, apron="..=")
    rc, z = body(h, 7.5, 10, [(3.2, "plaster"), (2.8, "timber"), (2.8, "timber")],
                 {"front": ["w.dw", "x.w.w.x", "Mw.wM"], "rear": [".d.w", "/.w.\\", "k.w.k"],
                  "left": [".w..w.", "Mw..wM", "/w.x.w\\"], "right": [".v...", "k.w..k", "/.w.w\\"]}, jet=[0, .3, .3])
    rf = roof(h, rc, z, "X", 53, ends=("half", "gable"), tiers=((2.5, "l"), (1.9, "v")), tiers2=((3.0, "w.w"),), hh=3.0, gut="ivory", sag=.06, vo=(.28, .42))
    chimney(h, .6, 0.0, .65, 1.25, 12.6, 15.6, pots=3)
    dormer(h, rf, -2.2, 1, 1.15, "gable")
    dormer(h, rf, 2.0, -1, 1.15, "gable")
    return h


def house_k():
    h = House("SM_House_K", 113, "worn", apron="..x")
    h.tarp = "raw"
    rc, z = body(h, 9, 11, [(3.2, "timber"), (2.8, "timber"), (2.8, "timber")],
                 {"front": ["w.D.w", "kw..wk", "/w.w.w\\"], "rear": [".w.d.", "x.w.wx", "k..w.k"],
                  "left": [".w...v.", "Sw.x.wS", "/w..x.w\\"], "right": ["..w..w.", "k.w.x..k", "/.w..w.\\"]}, jet=[0, .3, .3])
    m = h.m
    rf = Roof(h, rc, "X", z, 52, sag=.20, vo=(.30, .34))
    hole = lambda r, c: ((-3.6 < r < 0.2 and 1.0 < c < 3.7) or (1.2 < r < 4.2 and -3.2 < c < -1.4) or (-2.2 < r < -.8 and -2.4 < c < -.6 and False))
    rf.build(hole=hole, inner=True)
    for sg in (-1, 1):                                   # 室内から見える垂木と束
        for r in np.arange(rf.r0 + .25, rf.r1, .92):
            j = m.rnd(-.05, .05)
            a, b = rf.w(r + j, sg * (rf.H - .05), rf.z(r, rf.H) - .06), rf.w(r - j, sg * .05, rf.z(r, 0) - .10)
            d = b - a
            Lr = float(np.linalg.norm(d))
            if -.9 < r < -.0 and sg > 0:                 # 折れた垂木
                Lr *= .52
            d = unit(d)
            up = np.cross((1, 0, 0), d)
            up = up if up[2] > 0 else -up
            m.obox(a + d * Lr / 2, (d, (1, 0, 0), up), (Lr / 2, .055, .075), "oak", 0, "", a=m.rnd(.3, 1), g=.35)
    for r in (rf.r0 + 2.2, 0.3, rf.r1 - 2.4):            # 小屋梁 (頭上 2.6 m)
        zc = z + 2.75
        hw = rf.H - 2.75 / rf.tp - .12
        m.obox((r, 0, zc), ((0, 1, 0), (1, 0, 0), (0, 0, 1)), (hw, .08, .09), "oak", 0, "", a=.6, g=.2)
        for q in (-1, 1):
            pillar(h, r, q * 2.45, z, z + (rf.H - 2.45) * rf.tp - .1, .17)
    pillar(h, 1.4, -.9 - .55, z, z + 2.66, .14)
    deck(h, (rf.r0 + .02, rf.r1 - .02, -4.45, 4.45), z + .03, "oak", None)
    # 妻は中央 3 m を抜いて柱と千切れた下地だけ残す
    fr = rect_frames(rc)
    for e, sd in enumerate(("rear", "front")):
        F, L = fr[sd]
        tp = rf.tp
        lines = [(tp, 1.0, z + L * tp), (-tp, 1.0, z + L * tp)]
        for q in (-1, 1):
            a0, a1 = sorted((q * 1.55, q * L))
            h.fill(F, a0, a1, z, z + 2.75, None, -.05, h.wall, lines)
            m.patch(Fr(F(0, 0, -.10), -F.n), [p for p in clip([(-a1, z), (-a0, z), (-a0, z + 2.75), (-a1, z + 2.75)], *((tp, 1.0, z + L * tp) if q < 0 else (-tp, 1.0, z + L * tp)))], 0, h.wall)
            m.beam(F, [(q * 1.55, z + .0), (q * 1.55, z + 2.8)], .17, 0.0, -.16, mat="oak", caps=(False, False))
            m.fbox(F, q * 1.55 - .085, q * 1.55 + .085, z, z + 2.8, -.20, -.10, "oak", 1, "2+")
            m.beam(F, [(q * 1.7, z + 1.35), (q * (L - 1.35 / tp - .1), z + 1.35)], .13, -.004, mat="oak")
            m.beam(F, [(q * 1.65, z + 1.4), (q * 2.9, z + .1)], .12, -.008, mat="oak")
            c = .10 * math.hypot(1, tp)
            m.beam(F, [(q * (L - .02), z - c + .03), (0, z + L * tp - c)], .19, .006, mat="oak")
        m.beam(F, [(-L + .01, z + .085), (-1.45, z + .085)], .17, .003, mat="oak")
        m.beam(F, [(1.45, z + .085), (L - .01, z + .085)], .17, .003, mat="oak")
        m.fbox(F, -2.3, 2.3, z + 2.67, z + 2.86, -.16, .008, "oak", 0, "")
        # 上の三角: 半分は板で塞ぎ、半分は抜けたまま
        for i in range(9):
            u = -1.75 + i * .42
            t = z + (L - abs(u)) * tp - .12
            if (i + e * 3) % 5 == 3 or t < z + 3.0:
                continue
            m.fbox(F, u - .17, u + .17, z + 2.84 + m.rnd(0, .1), t - m.rnd(0, .35 if i % 3 == 0 else .05), -.10 + m.rnd(-.01, .01), -.065, "oak", 1, "", a=m.rnd(.2, 1), g=.4)
        for u, a in ((-.7, z + .55), (.55, z + .8)):     # 折れた間柱
            if e == 0:
                m.fbox(F, u - .06, u + .06, z, a - .2, -.12, -.01, "oak", 1, "")
    # 仮の支柱と帆布の覆い
    for y, x in ((4.5, 1.2), (4.5, 3.4)):
        d = unit(A3((0, -1.7, 5.0)))
        m.obox((x, y + .95, 2.35), (d, (1, 0, 0), np.cross(d, (1, 0, 0))), (2.72, .08, .08), "oak", 0, "", g=.3)
        m.obox((x, y + 1.80, .05), ((0, 1, 0), (1, 0, 0), (0, 0, 1)), (.3, .22, .10), "oak", 0, "", g=.5)
        h.col.append([(x + q, y + yy, zz) for q in (-.08, .08) for yy, zz in ((1.72, -.1), (1.95, -.1), (.02, 4.75), (.02, 4.95))])
    m.obox((2.3, 4.58, 4.72), ((1, 0, 0), (0, 1, 0), (0, 0, 1)), (1.5, .06, .10), "oak", 0, "", g=.3)
    for sg, r0, r1, c0, c1 in ((1, -4.2, -1.9, .10, 4.15), (-1, 2.6, 5.0, .10, 3.5)):
        n, k = 6, 6
        rows, uv = [], []
        for i in range(k + 1):
            c = c0 + (c1 - c0) * i / k
            row = []
            for j in range(n + 1):
                r = r0 + (r1 - r0) * j / n + .10 * math.sin(i * 1.3) * (1 if j in (0, n) else 0)
                # 桟で張った布なので、欠け口の上でも垂らさない (沈めると残った瓦が布を突き抜ける)
                row.append(rf.w(r, sg * c, rf.z(r, sg * c) + rf.th + .08 + .012 * math.sin(j * 2.1 + i)))
            rows.append(row)
            uv.append([(r0 + (r1 - r0) * j / n, i * .8) for j in range(n + 1)])
        m.grid(rows, uv, "raw", g=.62, a=.45, b=.3, out=UPZ)
        m.grid([[p - UPZ * .015 for p in r] for r in rows], uv, "raw", g=.5, a=.4, out=-UPZ)
        for i in (1, 3, 5):                              # 布を押さえる横桟
            c = c0 + (c1 - c0) * i / k
            up = np.cross(rf.w(r0, sg * (c + .1), rf.z(r0, sg * (c + .1))) - rf.w(r0, sg * c, rf.z(r0, sg * c)), (1, 0, 0))
            up = unit(up if up[2] > 0 else -up)
            m.obox((rf.w(r0 + .02, sg * c, rf.z(r0, sg * c)) + rf.w(r1 - .02, sg * c, rf.z(r1, sg * c))) / 2 + UPZ * (rf.th + .11), ((1, 0, 0), np.cross(up, (1, 0, 0)), up),
                   ((r1 - r0) / 2 + .06, .045, .02), "oak", 0, "", a=m.rnd(.3, .9), g=.3)
        for r in (r0 - .02, r1 + .02):                   # 押さえの桟
            a, b = rf.w(r, sg * c0, rf.z(r, c0) + rf.th + .1), rf.w(r, sg * c1, rf.z(r, sg * c1) + rf.th + .1)
            d = unit(b - a)
            m.obox((a + b) / 2, (d, (1, 0, 0), np.cross(d, (1, 0, 0))), (math.dist(a, b) / 2, .05, .025), "oak", 0, "", a=m.rnd(.3, .9), g=.3)
    chimney(h, -3.6, -1.9, .65, .65, 11.0, 13.6, pots=0, band=False)
    for sg in (-1, 1):                                   # 屋根は左右 2 枚の板 (中は通り抜け)
        h.col.append([rf.w(r, sg * c, rf.zside(c) + t) for r in (rf.R0, rf.R1) for c in (0, rf.H) for t in (-.12, rf.th)])
        h.col.append([rf.w(r, sg * c, rf.zside(c) + t) for r in (rf.R0, rf.R1) for c in (rf.H - .02, rf.Ho) for t in (0, rf.th)])
        for e in (0, 1):
            x = rf.r1 if e else rf.r0
            i = -.17 if e else .17
            h.col.append([(xx, sg * c, zz) for xx in (x, x + i) for c, zz in ((1.5, z), (4.45, z), (1.5, z + 2.8), (2.35, z + 2.8))])
    h.perch += [(4.6, 0, z + .05), (0, 0, z + .05), (-4.6, 0, z + .05), (0, 0, z + rf.rise + .3)]
    h.hooks += [(rf.r1, 0, z + 2.75), (rf.r0, 0, z + 2.75), (.3, 0, z + 2.7)]
    h.ledges.append([(rf.r0, 0, z), (rf.r1, 0, z)])
    h.rf = rf
    return h


def house_l():
    h = House("SM_House_L", 127, "ochre", lit=.5, apron=".xc", shutters=.0)
    h.m.lean = 5.8
    X = 5.0
    rc, z = body(h, 14, 10, [(3.2, "stone"), (2.8, "timber"), (2.8, "timber")],
                 {"front": [None, None, "Mw.w.x.w.wM"], "rear": [".w.d.g..w.", "kw.w.w.w.k", "/.w..w..w.\\"],
                  "left": [None, None, "/w..w\\"], "right": [None, None, "Sw.x.wS"]}, col=False)
    g = rect_frames((-5, X - 1.4, -7, 7))
    h.storey(*g["front"], 0, 3.2, "stone", "w.W.D.W.w", ground=True)
    h.storey(*g["front"], 3.2, 6.0, "timber", "/w.d.w.x.d.w\\")
    for sd, a, b in (("left", ".w..w.", "Sw.wS"), ("right", ".w...", "/w..w\\")):
        h.storey(*g[sd], 0, 3.2, "stone", a, ground=True)
        h.storey(*g[sd], 3.2, 6.0, "timber", b)
    m = h.m
    # 回廊: 石の柱脚の上に木柱, 床, 手すり
    deck(h, (X - 1.42, X, -7, 7), 3.22, "oak", "oak", .16, ("front",))
    ys = np.linspace(-6.86, 6.86, 7)
    F = Fr((X, 0), (1, 0))
    for i, y in enumerate(ys):
        pillar(h, X - .13, y, .55, 5.98, .22)
        for f, L in rect_frames((X - .32, X + .05, y - .185, y + .185)).values():
            m.patch(f, [(-L, -1), (L, -1), (L, .55), (-L, .55)], 0, "rubble", 9, g=.5, b=.4)
        m.face([(X - .32, y - .185, .55), (X + .05, y - .185, .55), (X + .05, y + .185, .55), (X - .32, y + .185, .55)], [(0, 0), (.15, 0), (.15, .15), (0, .15)], "rubble", UPZ, b=.4)
        m.obox((X - .75, y, 3.0), ((1, 0, 0), (0, 1, 0), (0, 0, 1)), (.72, .08, .10), "oak", 0, "0- 2+", g=.25)
        for q in (-1, 1):                                # 曲がり方杖
            if (i == 0 and q < 0) or (i == 6 and q > 0):
                continue
            for zz in (5.97, 3.0):
                pts = [(y + q * (.08 + .55 * (1 - math.cos(t))), zz - .62 + .62 * math.sin(t)) for t in np.linspace(0, math.pi / 2, 5)]
                m.beam(Fr((X - .07, 0), (1, 0)), pts, .10, 0.0, -.10, mat="oak", ch=0)
                m.beam(Fr((X - .17, 0), (-1, 0)), [(-a, b) for a, b in pts[::2]], .10, 0.0, -.02, mat="oak", ch=0)
        if i < 6:
            rail(h, (X - .13, y + .1), (X - .13, ys[i + 1] - .1), 3.22, .98, .26)
    for q in (-1, 1):
        rail(h, (X - 1.38, q * 6.88), (X - .22, q * 6.88), 3.22, .98, .2)
    m.fbox(F, -6.99, 6.99, 5.78, 5.98, -.25, .003, "oak", 0, "", g=.2)
    m.face([(X - 1.4, -7, 5.99), (X, -7, 5.99), (X, 7, 5.99), (X - 1.4, 7, 5.99)], [(0, 0), (0, .7), (7, .7), (7, 0)], "oak", -UPZ, g=.4)
    h.col += [box_pts((-5, X - 1.4, -7, 7), -1, 6.0), box_pts((X - 1.42, X + .03, -7, 7), 3.04, 3.24), box_pts((X - .2, X - .06, -7, 7), 3.24, 4.24), box_pts(rc, 5.85, z)]
    for y in (ys[0], ys[2], ys[4], ys[6]):
        h.col.append(box_pts((X - .32, X + .05, y - .16, y + .16), -1, 3.04))
    rf = roof(h, rc, z, "Y", 50, ends=("half", "half"), tiers=((3.0, "/w.w\\"),), hh=3.0, gut="oak", sag=.16, pipes={-1: (), 1: (.4, -.4)})
    dormer(h, rf, -3.6, -1, 1.5, "shed", ch="v")
    dormer(h, rf, 3.2, -1, 1.5, "shed", ch="v")
    chimney(h, -.9, -.2, 1.1, .7, 11.6, 15.9, pots=3)
    # 看板: 鉄の腕木に木札
    f2, _ = h.F[("front", 2)]
    m.tube([f2(1.5, 8.0, 0), f2(1.5, 8.05, .5), f2(1.5, 8.0, 1.25), f2(1.5, 7.9, 1.32)], .022, "oak", 5, k=.12, g=1)
    m.tube([f2(1.5, 7.45, 0), f2(1.5, 7.55, .3), f2(1.5, 7.95, .62)], .016, "oak", 5, k=.12, g=1)
    m.obox(f2(1.5, 7.42, .82), (f2.n, UPZ, f2.u), (.42, .34, .03), "oak", 0, "", a=.95, g=.1)
    for zz in (7.09, 7.75):
        m.obox(f2(1.5, zz, .82), (f2.n, UPZ, f2.u), (.45, .035, .045), "oak", 0, "", a=.5, k=.5)
    m.lathe(f2(1.5, 7.40, .82) + f2.u * .03, [(0, 0)], "oak", 4) if False else None
    for u in (-3.3, .55):
        lantern(h, g["front"][0], u, 2.35)
    h.perch += [(X - .75, y, 3.24) for y in (-5, 0, 5)]
    h.ledges.append([(X, -7, 3.24), (X, 7, 3.24)])
    h.hooks.append(tuple(f2(1.5, 7.95, .9)))
    return h


def house_m():
    h = House("SM_House_M", 131, "rose", timber="oak", stone="trim", paint="teal", lit=.25, shutters=.7, door="teal")
    h.sillstone = True
    fl = [(3.2, "stone"), (2.9, "plaster"), (2.9, "plaster")]
    rc, z = body(h, 8, 14, fl, {"front": [".w.D.", ".t.t.t.", ".w.w.w."], "rear": [".g..w", ".w.w.w.", ".w..w."],
                                "left": [".w..w..v.", ".w.w..w.w.", ".w..w.w.."], "right": ["..w..w...", ".w..w.w..", ".w.w..w.w."]})
    m = h.m
    for sd in SIDES:                                     # 蛇腹・隅石・胸壁
        F, L = h.F[(sd, 0)]
        for zz, o in ((3.2, .06), (6.1, .05)):
            m.fbox(F, -L - (o - .002), L + (o - .002), zz - .08, zz + .08, -.02, o, "trim", 0, "2-", g=.3, b=.3)
        for zz, o, hh in ((8.72, .05, .10), (8.82, .10, .10), (8.92, .17, .10)):
            m.fbox(F, -L - o + .003, L + o - .003, zz, zz + hh, -.02, o, "trim", 0, "2-", g=.35, b=.35)
        if sd in ("front", "rear"):
            for q in (-1, 1):
                i, zz = 0, .5
                while zz < 8.5:
                    if not any(abs(zz + .2 - s) < .3 for s in (3.2, 6.1)):
                        m.fbox(F, *sorted((q * (L + .004), q * (L - (.62 if i % 2 else .36)))), zz, zz + .42, -.02, .03, "trim", 0, "2-", g=.15)
                    zz += .44
                    i += 1
        # 胸壁: 外面, 内面, 笠石
        n = max(3, round(2 * L / 2.4))
        for i in range(n):
            a, b = -L + 2 * L * i / n, -L + 2 * L * (i + 1) / n
            m.patch(F, [(a, 9.0), (b, 9.0), (b, 9.82), (a, 9.82)], 0, h.wall, .12, g=.2, gi=.15, b=.15, bulge=0, seam=True)
        Fi = Fr(F(0, 0, -.30), -F.n)
        m.patch(Fi, [(-L + .3, 8.95), (L - .3, 8.95), (L - .3, 9.82), (-L + .3, 9.82)], 0, h.wall, .15, g=.4, b=.3)
        m.fbox(F, -L - .05, L + .05, 9.80, 9.90, -.35, .05, "trim", 0, "0- 0+" if False else "", g=.25, b=.45, a=.6) if sd in ("front", "rear") else \
            m.fbox(F, -L + .35, L - .35, 9.80, 9.90, -.35, .05, "trim", 0, "0- 0+", g=.25, b=.45, a=.6)
        for k in range(3):                               # 吐水口
            u = -L + 2 * L * (k + .5) / 3
            if sd in ("left", "right"):
                m.fbox(F, u - .09, u + .09, 9.02, 9.14, -.1, .42, "trim", 2, "", g=.6, b=.7)
        c = {"front": (6.7, 7, -4, 4), "rear": (-7, -6.7, -4, 4), "left": (-6.7, 6.7, 3.7, 4), "right": (-6.7, 6.7, -4, -3.7)}[sd]
        h.col.append(box_pts(c, 9.0, 9.9))
    deck(h, (-6.72, 6.72, -3.72, 3.72), 9.02, "trim")
    # 藤棚 (後ろ半分)
    px, py = (-5.9, -3.1), (-2.9, 0.0, 2.9)
    for x in px:
        for y in py:
            pillar(h, x, y, 9.02, 11.35, .16)
            m.obox((x, y, 9.08), ((1, 0, 0), (0, 1, 0), (0, 0, 1)), (.15, .15, .07), "trim", 0, "2-", g=.4)
        m.obox((x, 0, 11.43), ((0, 1, 0), (1, 0, 0), (0, 0, 1)), (3.4, .075, .10), "oak", 0, "", a=.6)
        for y in py:
            for q in (-1, 1):
                if abs(y + q * .5) < 3.3:
                    d = unit(A3((0, q * 1.0, 1.0)))
                    m.obox((x, y + q * .30, 11.08), (d, (1, 0, 0), np.cross(d, (1, 0, 0))), (.38, .045, .045), "oak", 0, "0- 0+")
    for i in range(12):
        y = -3.2 + 6.4 * i / 11 + m.rnd(-.05, .05)
        m.obox((-4.5, y, 11.58), (unit(A3((1, m.rnd(-.02, .02), m.rnd(-.008, .008)))), (0, 1, 0), (0, 0, 1)), (1.95 + m.rnd(-.1, .1), .035, .06), "oak", 0, "", a=m.rnd(.2, 1))
    h.col += [box_pts((-6.5, -2.5, -3.4, 3.4), 11.33, 11.64)] + [box_pts((x - .09, x + .09, y - .09, y + .09), 9, 11.4) for x in px for y in py]
    chimney(h, -1.2, 3.35, .9, .7, 8.9, 11.7, mat="trim", pots=0)
    # 屋上への階段室
    ho = (-2.4, -.4, -3.7, -1.9)
    for sd, (F, L) in rect_frames(ho).items():
        F0 = Fr(F(0, 0, 0), F.n)
        F0.o = F0.o
        if sd == "front":
            h.fill(F0, -L, L, 9.02, 11.1, (-.42, .42, 9.0, 10.92), 0.0, h.wall)
            h.door(F0, 0, 9.05, .8, 1.85, "d", .02, steps=False)
        else:
            m.patch(F0, [(-L, 9.02), (L, 9.02), (L, 11.1), (-L, 11.1)], 0, h.wall, g=.35, b=.15)
        m.fbox(F0, -L - .096, L + .096, 11.1, 11.2, -.3, .10, "trim", 0, "2-", g=.3, b=.4)
    m.face([(-2.5, -3.8, 11.204), (-.3, -3.8, 11.204), (-.3, -1.8, 11.204), (-2.5, -1.8, 11.204)], [(0, 0), (1.1, 0), (1.1, 1), (0, 1)], "trim", UPZ, g=.4, b=.5)
    h.col.append(box_pts((ho[0] - .1, ho[1] + .1, ho[2], ho[3] + .1), 9.0, 11.2))
    h.perch += [(3.5, 0, 9.05), (5.5, 2.5, 9.05), (5.5, -2.5, 9.05), (-4.5, 0, 9.05), (-4.5, 0, 11.66)]
    h.ledges += [[(7, -4, 9.9), (7, 4, 9.9)], [(-7, 4, 9.9), (7, 4, 9.9)], [(-7, -4, 9.9), (7, -4, 9.9)]]
    h.hooks += [(7, -3.8, 9.85), (7, 3.8, 9.85), (-3.1, 0, 11.45)]
    lantern(h, h.F[("front", 0)][0], .35, 2.45)
    return h


def house_n():
    h = House("SM_House_N", 139, "brick", timber="oak", stone="brick", paint="oxide", lit=.4, door="oxide")
    h.m.lean = 5.8
    rc, z = body(h, 10, 16, [(3.8, "brick"), (3.2, "timber")], {"front": ["w.g.w", "/w.W.w\\"], "rear": [".W.d.W.", "xw.w.wx"],
                 "left": [".W.W.W.W.", "/w.w.w.w.w\\"], "right": [".W.W.d.W.", "/w.w.w.w.w\\"]})
    rf = roof(h, rc, z, "X", 46, tiers=((2.4, "/l.w\\"), (2.0, ".")), tiers2=((2.4, "W.W"), (2.0, "v")), gut="oxide", sag=.10)
    # 越屋根 (採光)
    m = h.m
    c, x0, x1 = 1.25, -5.6, 4.6
    zb = rf.zside(c) + .1
    ze = zb + 1.25
    mr = (x0, x1, -c, c)
    for sd in ("left", "right"):
        F, L = rect_frames(mr)[sd]
        n = 6
        for i in range(n):
            a, b = -L + 2 * L * i / n, -L + 2 * L * (i + 1) / n
            h.fill(F, a, b, zb - .1, ze, (a + .1, b - .1, zb + .28, ze - .16), -.04, "oak")
            h.window(F, (a + b) / 2, zb + .30, b - a - .26, ze - zb - .50, .012, 0, sash=3, cols=1, rows=2, state="none", c=.05)
            m.beam(F, [(a if i else a + .07, zb - .1), (a if i else a + .07, ze)], .13, 0, mat="oak", caps=(False, False))
        m.beam(F, [(L - .07, zb - .1), (L - .07, ze)], .13, 0, mat="oak", caps=(False, False))
        m.beam(F, [(-L, ze - .06), (L, ze - .06)], .13, .006, mat="oak")
        m.beam(F, [(-L, zb + .17), (L, zb + .17)], .12, .006, mat="oak")
    r2 = Roof(h, mr, "X", ze, 34, sag=.05, eo=.34, vo=(.3, .3), th=.15)
    r2.build()
    for e, sd in enumerate(("rear", "front")):
        F, L = rect_frames(mr)[sd]
        zz = rf.z(x1 if e else x0, 0)
        h.fill(F, -L, L, zb - .3, ze, None, -.04, "oak")
        h.gable(F, L, ze, r2.tp, [(9, ".")])
        for q in (-1, 1):
            m.beam(F, [(q * (L - .08), zb - .2), (q * (L - .08), ze)], .15, 0, mat="oak", caps=(False, False))
        if e:
            h.window(F, 0, zb + .95, .9, .55, .012, 0, sash=2, rows=1, cols=1, state="none", c=.05) if ze - zb > 9 else None
    h.col.append([r2.w(r, q * cc, zz) for r in (r2.R0, r2.R1) for q in (-1, 1) for cc, zz in ((c, zb), (r2.Ho, r2.zside(r2.Ho) + .1), (r2.Ho, r2.zside(r2.Ho) + .15))] + [r2.w(r, 0, ze + r2.rise + .2) for r in (r2.R0, r2.R1)])
    h.perch += [tuple(r2.w(r, 0, ze + r2.rise + .25)) for r in (-3, 3)]
    h.ledges.append([tuple(r2.w(r, 0, ze + r2.rise + .25)) for r in (x0, x1)])
    chimney(h, -6.6, -3.0, 1.0, 1.0, 7.5, 14.6, mat="brick", pots=2)
    hoist(h, Fr((rf.R1 - .32, 0), (1, 0)), z + rf.rise + rf.th - .02, rf.tp)
    lantern(h, h.F[("front", 0)][0], 1.75, 3.0)
    for u in (-5.6, 0, 5.6):
        anchor(h, h.F[("left", 0)][0], u, 3.75)
        anchor(h, h.F[("right", 0)][0], u, 3.75)
    return h


def ware_a():
    h = House("SM_Warehouse_A", 151, "brick", timber="oak", stone="trim", paint="teal", door="teal")
    h.m.lean = 5.8
    h.sillstone = True
    fl = [(3.6, "brick"), (3.2, "brick"), (3.2, "timber")]
    rc, z = body(h, 14, 20, fl, {"front": ["w.w.g.w.w", ".w.w.l.w.w.", "xw.w.l.w.wx"], "rear": [".g...W.w.", ".w.w.w.w.", "/w.w.w.w\\"],
                                 "left": [".w..w..g..w..w.", ".w..w..w..w..w.", "/w.x.w.x.w.x.w\\"], "right": [".w..w..w..d..w.", ".w..w..w..w..w.", "/w.x.w.x.w.x.w\\"]})
    h.wall = "brick"
    rf = roof(h, rc, z, "X", 48, tiers=((2.7, "/w.l.w\\"), (2.5, "w.w"), (1.8, "v")), gut="teal", sag=.10, pipes={-1: (.4, -.4), 1: (.4, -.4)})
    m = h.m
    F, L = h.F[("front", 0)]
    for k, zz in enumerate((3.6, 6.8, 10.0)):            # 荷揚げ床
        m.fbox(F, -1.05, 1.05, zz + .02, zz + .12, .0, .62, "oak", 0, "2-", g=.4)
        for u in (-.85, .85):
            h.bracket(Fr(F(0, 0, .60), F.n), u, zz + .02, .58, .5, .12)
        h.perch.append(tuple(F(0, zz + .14, .35)))
    hoist(h, Fr((rf.R1 - .32, 0), (1, 0)), z + rf.rise + rf.th - .02, rf.tp, L=1.7)
    for sd in ("left", "right", "front", "rear"):
        F, L = h.F[(sd, 0)]
        for zz in (3.6, 6.8):
            segs = [(-L, L)] if sd != "front" else [(-L, -1.1), (1.1, L)]
            for a, b in segs:
                m.fbox(F, a, b, zz - .09, zz + .07, -.02, .055, "trim", 0, "2-", g=.3, b=.3)
        for i in range(6 if sd in ("left", "right") else 4):
            u = -L + .55 + (2 * L - 1.1) * i / (5 if sd in ("left", "right") else 3)
            if sd in ("front", "rear") or 0 < i < 5:
                anchor(h, F, u, 6.35)
        if sd in ("left", "right"):                      # 控え柱
            for u in np.linspace(-L + .3, L - .3, 6):
                m.fbox(F, u - .28, u + .28, -.8, 6.70, -.02, .075, "brick", 1, "2-", g=.3, b=.2, a=.6)
    chimney(h, -6.0, 3.0, 1.0, .8, 13.6, 19.0, mat="brick", pots=2)
    for r in (-4.0, 3.0):
        dormer(h, rf, r, 1, 1.5, "shed")
        dormer(h, rf, r, -1, 1.5, "shed")
    f = h.F[("front", 0)][0]
    h.col += [[f(u, zz + q, n) for u in (-1.05, 1.05) for q, n in ((.12, 0), (.12, .62), (0, .62), (-.3, 0))] for zz in (3.6, 6.8, 10.0)]
    return h


def ware_b():
    h = House("SM_Warehouse_B", 163, "plank", timber="oak", stone="rubble", roof="slate", paint="oxide", door="oxide")
    X = 7.0
    rc, z = body(h, 18, 14, [(4.2, "stone"), (3.8, "plank")], {"front": [None, "w..l.w..w.l..w"], "rear": [".g..w..g..w.", ".w..w..l..w..w."],
                                                              "left": [None, ".w..l..w."], "right": [None, ".w..w..w."]}, col=False)
    m = h.m
    g = rect_frames((-7, X - 2.6, -9, 9))
    h.storey(*g["front"], 0, 4.2, "stone", ".g.w.g.w.g.", ground=True)
    h.storey(*g["left"], 0, 4.2, "stone", ".w..g..w.", ground=True)
    h.storey(*g["right"], 0, 4.2, "stone", ".w..w..w.", ground=True)
    arcade(h, 18, X, 2.6, 4.2, 4, 1.62, 1.95, "rubble")
    h.col = [box_pts((-7, X - 2.6, -9, 9), -1, 4.2), box_pts(rc, 4.0, z)] + h.col[:-1]
    rf = roof(h, rc, z, "Y", 50, ends=("half", "half"), tiers=((3.6, ".w.l.w."),), gstyle="plank", hh=3.6, gut="oxide", sag=.12, pipes={-1: (), 1: (.4, -.4)})
    for r in (-5.0, 0.0, 5.0):
        dormer(h, rf, r, -1, 1.7, "shed" if r else "gable")
    chimney(h, -1.6, 4.2, .8, 1.1, 12.6, 17.2, pots=2)
    f = h.F[("front", 1)][0]
    m.fbox(f, -.1, .1, 7.45, 7.7, -.1, 1.3, "oak", 2, "", g=.2)
    return h


ALL = {"A": house_a, "B": house_b, "C": house_c, "D": house_d, "E": house_e, "F": house_f, "G": house_g, "H": house_h, "I": house_i, "J": house_j,
       "K": house_k, "L": house_l, "M": house_m, "N": house_n, "WA": ware_a, "WB": ware_b}


# ================================================================ 撮影と書き出し
def shoot(jobs, out, cols, res=(700, 525), samples=20, sun=(18, 60), width=1400):
    world_sky(sun[0], sun[1], .22, 1.0)
    ps = []
    for i, (loc, tgt, lens) in enumerate(jobs):
        camera(loc, tgt, lens, clip=(.05, 900))
        ps.append(render(PREVIEW / f"_{out}_{i}.png", samples, res))
    return contact(ps, f"{out}.png", cols, width)


def ground(size=120):
    g = box((size, size, .1), (0, 0, -.05), "ground", tex_mat("MI_Cobble", "Cobble", tint=(.8, .8, .8) if find_tex("T_Cobble_BC") else (.16, .15, .14), vcol=False))
    return uv_box(g, 2.0)


def main():
    a = sys.argv[1:]
    only = a[a.index("--only") + 1].split(",") if "--only" in a else list(ALL)
    prev, street, close = "--preview" in a, "--street" in a, "--closeup" in a or "--lineup" in a
    reset(1)
    kp = DATA / "kit" / "gen_houses.json"
    kit = json.loads(kp.read_text()) if kp.exists() else {}
    obs = {}
    for k in only:
        t0 = time.time()
        h = ALL[k]()
        ob, cols, info = finish(h)
        sl = [m.name for m in ob.data.materials]
        print(f"{h.name} tris={info['tris']} slots={len(sl)} ucx={len(cols)} size={info['size']} {time.time() - t0:.1f}s", "" if len(sl) <= 6 and len(cols) <= 14 else "!!!! OVER", sl if len(sl) > 6 else "", flush=True)
        obs[k] = ob
        if not (prev or street or close):
            if "--json" not in a:                            # 点の位置だけ直すときは形を書き出さない
                export_fbx(ob, h.name, cols)
            kit[h.name] = info
        for c in cols:
            bpy.data.objects.remove(c)
    if not (prev or street or close):
        write_json("kit/gen_houses.new.json" if "--dry" in a else "kit/gen_houses.json", dict(sorted(kit.items())))
        return
    ground()
    if prev:
        n = len(obs)
        for i, ob in enumerate(obs.values()):
            ob.location = (0, i * 26, 0)
        jobs = []
        for i, ob in enumerate(obs.values()):
            s = max(ob.dimensions.x, ob.dimensions.y * .9, ob.dimensions.z) * 1.0
            y = i * 26
            jobs += [((s * 1.55, y - s * .95, 7.5), (0, y, ob.dimensions.z * .42), 38), ((-s * 1.45, y + s * 1.1, 9.5), (0, y, ob.dimensions.z * .42), 38)]
        shoot(jobs, "prev_" + "".join(only), 4 if n > 2 else 2, (560, 520) if n > 2 else (800, 720), 14 if n > 2 else 24, sun=(20, 55))
    if street:                                          # 5.5 m の通りに向かい合わせで並べる
        gap = .75
        for keys, side in ((["A", "B", "F", "G"], 0), (["C", "J", "E", "D"], 1)):
            y = -4.0
            for k in keys:
                if k not in obs:
                    continue
                w = {"A": 7, "B": 8.5, "F": 6.5, "G": 10, "C": 6, "J": 7.5, "E": 11, "D": 9.5}[k]
                d = {"A": 10, "B": 11, "F": 12, "G": 10, "C": 9, "J": 10, "E": 12, "D": 9}[k]
                obs[k].location = (-d / 2, y + w / 2, 0) if side == 0 else (6.2 + d / 2, y + w / 2, 0)
                obs[k].rotation_euler = (0, 0, 0 if side == 0 else math.pi)
                y += w + gap
        jobs = [((3.6, -9.5, 1.65), (2.4, 12, 4.6), 24), ((2.0, 3.5, 1.65), (-3.0, 11.5, 4.6), 22),
                ((-9.5, -13.0, 15.5), (2.5, 14, 8.0), 28), ((-23.0, 1.0, 9.0), (0, 14, 7.0), 28)]
        shoot(jobs, "street", 2, (700, 500), 20, sun=(20, 152))
    if "--lineup" in a:                                 # 一列に並べて表と裏を横長に撮る
        y, pos = 0.0, []
        for k, ob in obs.items():
            w = ob.dimensions.y
            ob.location = (0, y + w / 2, 0)
            pos.append(y + w / 2)
            y += w + 3.5
        c, dst = (y - 3.5) / 2, y * .92 + 4
        shoot([((dst, c - y * .22, 9.0), (0, c, 5.6), 40), ((-dst, c + y * .22, 12.0), (0, c, 5.6), 40)], "line_" + "".join(only), 1, (1300, 520), 24, sun=(24, 62))
        return obs
    if close:
        for i, ob in enumerate(obs.values()):
            ob.location = (0, i * 60, 0)
        jobs = json.loads(a[a.index("--closeup") + 1])
        shoot([(tuple(q[0]), tuple(q[1]), q[2]) for q in jobs], "close_" + "".join(only), 3 if len(jobs) > 4 else 2, (640, 480), 20, sun=(22, 60))
    return obs


if __name__ == "__main__":
    main()
