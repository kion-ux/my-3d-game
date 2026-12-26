"""T1 SWALLOW (高周波刀) + 鞘 / V4 VORTEX (重力手榴弾)

  python gen_t1.py               全出力を作り直す
  python gen_t1.py --preview     低解像度の確認だけ(書き出しなし)
  python gen_t1.py --only t1     t1 / v4 のどれかだけ
  python gen_t1.py --reuse       既存テクスチャのままメッシュと JSON だけ
  python gen_t1.py --sheet       書き出した FBX を読み直して最終シートを撮る

直立座標 (x = 刃/指の側, y = 左, z = 親指側へ伸びる握り軸) を cm で組み、ベイク後に握り軸の 18 度へ傾ける。
刀身と鞘はまっすぐに組んでから bend() で反らせる。原点 O = 中指が巻く位置。
"""
import argparse
import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import bpy  # noqa: E402
import bmesh  # noqa: E402
import numpy as np  # noqa: E402
from mathutils import Matrix, Vector  # noqa: E402

from twlib import *  # noqa: E402,F401,F403
from twlib import mats  # noqa: E402
from gen_r44 import (CM, HX, K, TAU, bool_, cm3, gp, jpegs, lerp_table, loft, mark_img, oct_hull, part, pillow, rrect, spline,  # noqa: E402
                     stamp_img, triangulate, ue)
from gen_blades import crisp, cyl_stamp, hair, lean, lines_x, side_text, stamps, steel_like, ux, z_table  # noqa: E402

GLOW = "MI_Arc_Glow"
TEAL = (0.10, 0.85, 0.80)


# ================================================================ 共通
def hexa(x, z, L, w, t=None):
    """z 方向に長い六角 (両端が尖る)。L = 全長, w = 幅, t = 尖りの長さ"""
    t = w * 0.62 if t is None else t
    return [(x, z - L / 2), (x + w / 2, z - L / 2 + t), (x + w / 2, z + L / 2 - t), (x, z + L / 2), (x - w / 2, z + L / 2 - t), (x - w / 2, z - L / 2 + t)]


def oct8(xb, xf, a, H, cb, cf, b):
    """八角の断面: 峰側 (xb, ±a), 肩 xb+cb / xf-cf で ±H, 刃側 (xf, ±b)"""
    r = [(xb, a), (xb + cb, H), (xf - cf, H), (xf, b)]
    return r + [(x, -y) for x, y in reversed(r)]


def to_m(ob, name=None, angle=35.0):
    """cm → m にして法線を整える。面の向きは部品ごとの体積の符号で決める。
    Blender の再計算は、刀のように細長く反った形で内外を見誤ることがある"""
    ob.data.transform(Matrix.Scale(CM, 4))
    clean(ob, 2e-7)
    bm = bmesh.new()
    bm.from_mesh(ob.data)
    left = set(bm.faces)
    while left:
        stack_, part_ = [left.pop()], []
        while stack_:
            f = stack_.pop()
            part_.append(f)
            for e in f.edges:
                for q in e.link_faces:
                    if q in left:
                        left.remove(q)
                        stack_.append(q)
        vol = sum(f.verts[0].co.dot(f.verts[k].co.cross(f.verts[k + 1].co)) for f in part_ for k in range(1, len(f.verts) - 1))
        if vol < 0:
            bmesh.ops.reverse_faces(bm, faces=part_)
    bm.to_mesh(ob.data)
    bm.free()
    if name:
        ob.name = ob.data.name = name
    return smooth(ob, angle)


def stack(rows, name, mat):
    """[(z, 断面の点列)] を積む"""
    return loft([[(x, y, z) for x, y in sec] for z, sec in rows], name, mat)


def slab(outline, y0, y1, name, mat):
    """xz 輪郭を y0..y1 へ押し出す"""
    return pillow(outline, abs(y1 - y0) / 2, 0.0, 1, name, mat, y0=(y0 + y1) / 2)


def closed_loft(rings, name, mat):
    """輪にした断面 (最後と最初も繋ぐ)"""
    bm = bmesh.new()
    rv = [[bm.verts.new(p) for p in r] for r in rings]
    m = len(rv[0])
    for i in range(len(rv)):
        a, b = rv[i], rv[(i + 1) % len(rv)]
        for k in range(m):
            j = (k + 1) % m
            bm.faces.new((a[k], a[j], b[j], b[k]))
    return from_bmesh(name, bm, mat)


def socket_screw(r, p, side, mat, proud=0.05, seg=16, hx=0.5):
    """六角穴の皿ねじ (側面)。side=+1 左 / -1 右"""
    s = lathe([(-0.10, 0), (-0.10, r), (proud - 0.03, r), (proud, r - 0.03), (proud, r * hx), (proud - 0.075, r * hx * 0.94), (proud - 0.075, 0)], seg, "Y" if side > 0 else "-Y", (0, 0, 0), "screw", mat)
    return move(s, p)


def glow_mat():
    return flat_mat(GLOW, TEAL, 0.4, 0.0, 2.2)


def finish(objs, name, slot, size, samples, a, weights, normals, splits, margin=0.0022, ao=0.014):
    """finish_set と同じ流れ。長い島が解像度を縛らないよう、splits の z (cm) で面を切ってから展開し、後で縫い戻す"""
    keep = [list(o.data.materials) for o in objs]
    for o in objs:
        for i in range(len(o.data.materials)):
            o.data.materials[i] = flat_mat("TW_UV_DUMMY", (0.5, 0.5, 0.5))
        bm = bmesh.new()
        bm.from_mesh(o.data)
        e = [e for e in bm.edges if any(abs(e.verts[0].co.z - z * CM) < 2e-5 and abs(e.verts[1].co.z - z * CM) < 2e-5 for z in splits.get(o.name, ()))]
        bmesh.ops.split_edges(bm, edges=e)
        bm.to_mesh(o.data)
        bm.free()
    uv_atlas(objs, margin=margin, weights=weights)
    for o, ms in zip(objs, keep):
        for i, m in enumerate(ms):
            o.data.materials[i] = m
        bm = bmesh.new()
        bm.from_mesh(o.data)
        bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-7)
        bm.to_mesh(o.data)
        bm.free()
        if o.data.has_custom_normals:
            select_only([o])
            bpy.ops.mesh.customdata_custom_splitnormals_clear()
        normals[o.name](o)
        triangulate(o)
    sz = 1536 if a.preview else size
    print(f"[{name}] tris", {o.name: tris(o) for o in objs}, "px/cm", round(texel_density(objs, sz), 1), flush=True)
    tag = name + "_pv" if a.preview else name
    if not a.reuse:
        for i, o in enumerate(objs):
            o.location = (0, 0, 2.0 * i)
        bpy.context.view_layer.update()
        bake_atlas(objs, tag, sz, 3 if a.preview else samples, ao_dist=ao)
        for o in objs:
            o.location = (0, 0, 0)
        bpy.context.view_layer.update()
        if not a.preview:
            jpegs(name)
    use_baked(objs, tag, slot)
    if a.preview:
        drop_preview(tag)


def drop_preview(tag):
    for im in bpy.data.images:
        if tag in im.name and im.filepath:
            im.pack()
    for t in ("BC", "N", "ORM"):
        (TEX / f"T_{tag}_{t}.png").unlink(missing_ok=True)


# ================================================================ T1 SWALLOW 寸法
Z_BASE, SPAN, SORI = 5.8, 58.1, -3.4                                          # 刀身の根元 / 長さ / 切先での反り
TIP = (-0.30, 63.9)
CELLS = ((13.2, 22.8), (24.0, 33.6), (34.8, 44.4))                           # 六角の樋 3 区画 = 溜め 3 段
CELL_T = 1.05                                                                # 樋の端の尖り
FUL_X, FUL_W, FUL_D = -0.40, 0.29, 0.135                                     # 樋の中心 / 半幅 / 深さ
SPINE = [(5.0, -1.50), (47.2, -1.45), (47.9, -0.99), (55, -0.88), (60, -0.64), (63.9, -0.30)]
EDGE = [(5.0, 1.50), (24, 1.47), (40, 1.42), (55.5, 1.34), (57.2, 1.21), (58.6, 0.98), (60, 0.70), (61.4, 0.38), (62.6, 0.08), (63.4, -0.14), (63.9, -0.29)]
THICK = [(5.0, 0.31), (45, 0.26), (55, 0.20), (60, 0.135), (62.6, 0.075), (63.4, 0.045), (63.9, 0.012)]
SPLIT_B, SPLIT_S = 33.6, 38.0


def bx(z):
    """反り: その高さでの x のずれ"""
    return SORI * (max(0.0, z - Z_BASE) / SPAN) ** 2


def bend(ob):
    for v in ob.data.vertices:
        v.co.x += bx(v.co.z)
    ob.data.update()
    return ob


def ful(z):
    """樋の半幅 (区画の外では 0)"""
    for a, b in CELLS:
        if a < z < b:
            return FUL_W * min(1.0, (z - a) / CELL_T, (b - z) / CELL_T)
    return 0.0


def t1_blade(M):
    zs = [5.0, 9.0]
    for a, b in CELLS:
        zs += [a, a + CELL_T, a + 3.55, b - 3.55, b - CELL_T, b]
    zs += [46.0, 47.2, 47.9, 49.5, 52.5, 55.5, 56.4, 57.2, 57.9, 58.6, 60.0, 61.4, 62.6, 63.4, 63.9]
    rings, names = [], ["flat", "flat", "wall", "floor", "wall", "flat", "bevel", "edge"]
    for z in zs:
        xs, xe, h = lerp_table(z, SPINE), lerp_table(z, EDGE), lerp_table(z, THICK)
        L = xe - xs
        hs = h if z < 47.5 else h * lerp_table(z, [(47.9, 0.62), (52.5, 0.40), (60, 0.30), (63.9, 0.5)])
        xr = min(0.30, xs + 0.62 * L) if z < 55 else xs + lerp_table(z, [(55, 0.56), (63.9, 0.5)]) * L
        c = min(0.03, L * 0.05)
        w = max(ful(z), 0.012 * min(1.0, L))
        d = min(FUL_D, ful(z) * 0.9)
        fx = min(FUL_X, xs + (xr - xs) * 0.55)
        y = lambda x: hs + (h - hs) * min(1.0, max(0.0, (x - xs - c) / (xr - xs - c)))
        wl = min(0.10, w * 0.35)
        eb = min(0.12, L * 0.25)
        he = min(0.040, h * 0.5)
        a = [(xs, hs * 0.86), (xs + c, hs), (fx - w, y(fx - w)), (fx - w + wl, y(fx - w) - d), (fx + w - wl, y(fx + w) - d), (fx + w, y(fx + w)), (xr, h), (xe - eb, he), (xe, 0.0022)]
        rings.append([Vector((x, q, z)) for x, q in a] + [Vector((x, -q, z)) for x, q in reversed(a)])
    ob = loft(rings, "blade", M["blade"])
    me = ob.data
    idx = {"flat": 0}
    for k, m in (("wall", "fuller"), ("floor", "fuller"), ("bevel", "bevel"), ("edge", "edge")):
        if me.materials.find(M[m].name) < 0:
            me.materials.append(M[m])
        idx[k] = me.materials.find(M[m].name)
    spans = names + ["edge"] + names[::-1] + ["flat"]
    n, fi = len(rings[0]), 0
    for j in range(len(zs) - 1):
        inside = ful((zs[j] + zs[j + 1]) / 2) > 0
        for i in range(n):
            s = spans[i]
            me.polygons[fi].material_index = 0 if s in ("wall", "floor") and not inside else idx[s]
            fi += 1
    lines = []
    for i in (6, 7):
        for m in (i, n - 1 - i):
            lines.append([Vector((r[m].x + bx(r[m].z), r[m].y, r[m].z)) for r in rings])
    return ob, lines


def t1_rail(M):
    """峰の導体を覆う陶質の背当て。段で終わり、そこから先は素の刃"""
    zs = [10.4]
    for a, b in CELLS:
        zs += [a, a + CELL_T, a + 3.55, b - 3.55, b - CELL_T, b]
    rows = []
    for z in zs + [45.9]:
        xs, h = lerp_table(z, SPINE), lerp_table(z, THICK)
        k = 1 if z < 45 else 0.9
        rows.append((z, [(xs - 0.32 * k, 0.15), (xs - 0.17, h + 0.085), (xs + 0.33, h + 0.085), (xs + 0.45, h - 0.03), (xs + 0.45, 0.03 - h), (xs + 0.33, -h - 0.085), (xs - 0.17, -h - 0.085), (xs - 0.32 * k, -0.15)]))
    xs, h = -1.45, 0.258
    rows.append((47.45, [(xs - 0.02, 0.12), (xs + 0.03, h + 0.02), (xs + 0.07, h + 0.02), (xs + 0.12, h - 0.03), (xs + 0.12, 0.03 - h), (xs + 0.07, -h - 0.02), (xs + 0.03, -h - 0.02), (xs - 0.02, -0.12)]))
    r = stack(rows, "rail", M["rail"])
    bool_(r, [box((0.42, 2, 0.20), (-1.95, 0, 14.2 + 0.52 * i), mat=M["dark"]) for i in range(5)])
    return r


def t1_collar(M):
    """振動子の筐体 (ハバキの位置): 六角窓から銅の巻線が見える"""
    s = lambda e, q=0.0: oct8(-2.04 + e * 0.6, 1.86 - e, 0.34, 0.90 - e * 1.0 - q, 0.42, 0.80, 0.16)
    rows = [(5.3, s(0.0)), (6.02, s(0.0)), (6.08, s(0.05, 0.02)), (6.22, s(0.05, 0.02)), (6.28, s(0.0)), (9.9, s(0.07)), (9.96, s(0.12, 0.02)), (10.10, s(0.12, 0.02)), (10.16, s(0.08)), (10.95, s(0.13)), (11.25, s(0.24, 0.04))]
    c = stack(rows, "collar", M["ti"])
    cut = []
    for sg in (1, -1):
        cut.append(slab(hexa(0.12, 8.06, 3.1, 0.98, 0.52), sg * 0.52, sg * 1.3, "win", M["dark"]))
        cut.append(slab(hexa(0.12, 8.06, 3.40, 1.22, 0.60), sg * 0.795, sg * 1.3, "bez", M["ti"]))
        for i in range(3):                                                   # 峰側の放熱孔
            cut.append(slab([(-1.42, 7.05 + 0.78 * i), (-0.86, 7.33 + 0.78 * i), (-0.86, 7.55 + 0.78 * i), (-1.42, 7.27 + 0.78 * i)], sg * 0.60, sg * 1.3, "vent", M["dark"]))
    bool_(c, cut)
    coil = [cyl(0.335, 3.4, (0.12, sg * 0.455, 8.06), "Z", 14, mat=M["copper"]) for sg in (1, -1)]
    sc = [socket_screw(0.16, (0.80, sg * q, z), sg, M["screw"], 0.04, 12) for sg in (1, -1) for z, q in ((6.62, 0.875), (9.56, 0.82))]
    return c, coil, sc


def t1_guard(M):
    """小さな鍔: 刃側は前へ、峰側は後ろへ流れる燕の翼"""
    st = [(-3.15, 4.02, 0.13, 0.50), (-2.95, 4.10, 0.24, 0.72), (-2.2, 4.50, 0.38, 1.12), (-1.3, 4.80, 0.50, 1.46), (-0.2, 4.90, 0.54, 1.58), (1.0, 4.92, 0.52, 1.52),
          (2.0, 5.10, 0.42, 1.20), (2.8, 5.55, 0.31, 0.88), (3.35, 6.02, 0.20, 0.62), (3.55, 6.24, 0.10, 0.44)]
    n = len(st)
    rings = []
    for i, (x, z, hz, hy) in enumerate(st):
        a, b = st[max(0, i - 1)], st[min(n - 1, i + 1)]
        t = Vector((b[0] - a[0], 0, b[1] - a[1])).normalized()
        u = Vector((-t.z, 0, t.x))
        c = min(0.17, hz * 0.55)
        o = Vector((x, 0, z))
        rings.append([o + u * v + Vector((0, y, 0)) for y, v in ((hy, hz - c), (hy - c, hz), (-hy + c, hz), (-hy, hz - c), (-hy, -hz + c), (-hy + c, -hz), (hy - c, -hz), (hy, -hz + c))])
    g = loft(rings, "guard", M["shell"])
    g.data.materials.append(M["ti"])                                         # 縁に削り出しの芯が見える
    for i, p in enumerate(g.data.polygons):
        if i >= 8 * (n - 1) or i % 8 in (3, 7) or i // 8 in (0, n - 2):
            p.material_index = 1
    return g


GRIP_F = [(1.50, 4.2), (1.46, 2.6), (1.40, -1.5), (1.50, -5.6), (1.56, -6.8), (1.50, -8.0), (1.42, -12.0), (1.52, -16.0), (1.66, -17.6)]
GRIP_Y = [(-17.6, 1.20), (-12, 1.10), (-6.8, 1.17), (-1.5, 1.10), (4.2, 1.20)]
PITCH = 1.12


def grip_xy(z, th, e=0.0):
    """握りの断面: 角を大きく丸めた長方形 (超楕円)"""
    a, b = lerp_table(z, z_table(GRIP_F, 2)) + e, lerp_table(z, GRIP_Y) + e
    c, s = math.cos(th), math.sin(th)
    r = (abs(c / a) ** 2.7 + abs(s / b) ** 2.7) ** (-1 / 2.7)
    return (r * c, r * s)


def wrap(z0, z1, hand, mat, n=18):
    """幅広の帯を重ね巻きした握り。1 周ごとに実際の段差がある"""
    turns = (z1 - z0) / PITCH + 1
    N = int(math.ceil(turns)) * n
    bm = bmesh.new()
    A, B = [], []
    for i in range(N + n + 1):
        th = TAU * i / n
        z = z0 - PITCH + PITCH * i / n
        for lst, dz, e in ((A, 0.0, 0.110), (B, PITCH - 0.035, 0.010)):
            q = min(z1, max(z0, z + dz))
            x, y = grip_xy(q, hand * th, e if z0 < z + dz < z1 else 0.0)
            lst.append(bm.verts.new((x, y, q)))
    for i in range(N + n):
        bm.faces.new((A[i], A[i + 1], B[i + 1], B[i]))
        if i + n + 1 < len(A):
            bm.faces.new((B[i], B[i + 1], A[i + n + 1], A[i + n]))
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-4)
    bmesh.ops.dissolve_degenerate(bm, edges=bm.edges, dist=1e-4)
    # 平らに潰れた端は面積ゼロの板になる → 捨てて穴を塞ぐ
    bad = [f for f in bm.faces if all(abs(v.co.z - z0) < 1e-4 for v in f.verts) or all(abs(v.co.z - z1) < 1e-4 for v in f.verts)]
    bmesh.ops.delete(bm, geom=bad, context="FACES")
    bmesh.ops.holes_fill(bm, edges=[e for e in bm.edges if e.is_boundary], sides=0)
    return from_bmesh("wrap", bm, mat)


def gring(rows, mat, n=26):
    """握りの断面に沿う金具の輪。rows = [(z, 張り出し)]"""
    return stack([(z, [grip_xy(z, TAU * (i + 0.5) / n, e) for i in range(n)]) for z, e in rows], "ring", mat)


def fork(ob, pts, r, mat):
    """燕尾の切り欠き (先端の斜めの落としも同時に)。pts[0] = 切り欠きの底"""
    c = slab(rounded(pts, [r] + [0] * (len(pts) - 1), 3), -2, 2, "fork", mat)
    return bool_(ob, c)


def t1_pommel(M):
    rows = [(-21.95, oct8(-1.86, 1.30, 0.26, 0.50, 0.20, 0.20, 0.26)), (-20.0, oct8(-1.92, 1.52, 0.40, 0.76, 0.30, 0.30, 0.40)), (-18.55, oct8(-1.80, 1.66, 0.52, 0.98, 0.42, 0.42, 0.52)), (-17.75, oct8(-1.66, 1.60, 0.52, 0.98, 0.42, 0.42, 0.52))]
    p = stack(rows, "pommel", M["shell"])
    fork(p, [(0.02, -19.45), (1.18, -21.10), (3, -21.02), (3, -23.5), (-3, -23.5), (-3, -21.62), (-1.52, -21.86)], 0.20, M["screw"])
    bool_(p, lathe([(-1.2, 0), (-1.2, 0.36), (-0.88, 0.33), (-0.76, 0.25), (0.76, 0.25), (0.88, 0.33), (1.2, 0.36), (1.2, 0)], 16, "Y", (-0.98, 0, -19.05), mat=M["ti"]))
    return p


def build_t1(M):
    b, lines = t1_blade(M)
    bool_(b, t1_rail(M), "UNION")
    c, coil, sc = t1_collar(M)
    bool_(b, c, "UNION")
    bool_(b, coil, "UNION")
    g = t1_guard(M)
    bool_(b, g, "UNION")
    fer = gring([(3.10, 0.03), (3.10, 0.13), (3.16, 0.17), (3.66, 0.17), (3.70, 0.10), (3.78, 0.10), (4.5, 0.10)], M["ti"])
    band = gring([(-7.42, 0.03), (-7.42, 0.12), (-7.36, 0.165), (-6.36, 0.165), (-6.30, 0.12), (-6.30, 0.03)], M["ti"])
    cap = gring([(-18.35, 0.04), (-17.62, 0.10), (-17.58, 0.165), (-17.12, 0.165), (-17.06, 0.12), (-17.06, 0.03)], M["ti"])
    acc = gring([(3.70, 0.02), (3.70, 0.135), (3.94, 0.135), (3.94, 0.02)], M["orange"])
    bool_(b, fer, "UNION")
    w1 = wrap(-6.34, 3.14, 1, M["wrap"])
    w2 = wrap(-17.10, -7.38, 1, M["wrap"])
    pm = t1_pommel(M)
    bool_(pm, cap, "UNION")
    for sg in (1, -1):
        sc.append(socket_screw(0.24, (0.0, sg * 1.31, -6.86), sg, M["screw"], 0.03, 14))
        sc.append(socket_screw(0.20, (0.80, sg * 0.90, -19.05), sg, M["screw"], 0.02, 12))
    ob = join([b, acc, band, w1, w2, pm] + sc, "SM_T1")
    bend(ob)
    to_m(ob, "SM_T1")
    return ob, lines


def t1_glow():
    """樋の底に貼った発光線。区画ごと・両面で 6 本"""
    out = []
    m = glow_mat()
    for a, b in CELLS:
        for sg in (1, -1):
            rows = []
            for z in (a + 0.62, a + 0.95, a + 3.55, b - 3.55, b - 0.95, b - 0.62):
                w = 0.085 if a + 0.8 < z < b - 0.8 else 0.012
                y = lerp_table(z, THICK) - FUL_D
                rows.append([(FUL_X - w, sg * (y - 0.01), z), (FUL_X - w * 0.8, sg * (y + 0.035), z), (FUL_X + w * 0.8, sg * (y + 0.035), z), (FUL_X + w, sg * (y - 0.01), z)])
            o = loft(rows, "glow", m)
            lay = o.data.uv_layers.new(name="UVMap")                         # U = 刃の根元 0 → 切先 1 (区画ごとに 1/3 ずつ), V = 幅
            for p in o.data.polygons:
                for li in p.loop_indices:
                    v = o.data.vertices[o.data.loops[li].vertex_index].co
                    lay.uv[li].vector = ((CELLS.index((a, b)) + (v.z - a) / (b - a)) / 3, 0.5 + (v.x - FUL_X) / 0.17 * 0.9)
            out.append(o)
    return to_m(bend(join(out, "SM_T1_Glow")), "SM_T1_Glow", 60)


# ---------------------------------------------------------------- 鞘
SH_B = [(11.35, -2.52), (14.2, -2.50), (47, -2.36), (56, -2.10), (62.2, -1.92)]
SH_F = [(11.35, 2.10), (14.2, 2.08), (47, 1.98), (56, 1.90), (62.2, 1.72)]
SH_H = [(11.35, 0.98), (14.2, 0.96), (47, 0.88), (62.2, 0.80)]


def sh_sec(z, e=0.0):
    return oct8(lerp_table(z, SH_B) - e, lerp_table(z, SH_F) + e, 0.36, lerp_table(z, SH_H) + e, 0.62, 1.05, 0.20)


def t1_sheath(M):
    zs = [14.25, 14.32, 18, 22, 26, 30, 34, SPLIT_S, 42, 46, 50, 54, 58, 61.9]
    b = stack([(z, sh_sec(z, -0.05 if z < 14.3 else 0.0)) for z in zs], "shell", M["shell"])
    th = stack([(z, sh_sec(z, e)) for z, e in ((11.36, 0.02), (11.44, 0.10), (11.92, 0.10), (12.0, 0.03), (12.12, 0.03), (12.20, 0.07), (13.95, 0.07), (14.07, 0.01), (14.07, -0.05), (14.4, -0.05))], "throat", M["ti"])
    # 鐺: 燕尾に割れた先端
    e = lambda q: sh_sec(62.0, q)
    ch = stack([(61.62, e(-0.03)), (61.66, e(0.06)), (61.74, e(0.10)), (64.3, oct8(-1.98, 1.76, 0.42, 0.84, 0.50, 0.70, 0.26)), (68.6, oct8(-1.36, 1.22, 0.22, 0.40, 0.22, 0.26, 0.16))], "chape", M["ti"])
    fork(ch, [(-0.08, 66.35), (0.92, 68.45), (3, 68.40), (3, 70), (-3, 70), (-3, 67.45), (-1.10, 67.60)], 0.22, M["dark"])
    bool_(ch, [slab([(-3, 62.55), (3, 62.55), (3, 62.70), (-3, 62.70)], sg * 0.83, sg * 1.3, "gr", M["dark"]) for sg in (1, -1)])
    # 背の取付け金具: 二本の柱と桟 (帯を通す)
    br = pillow(rounded([(-2.1, 23.4), (-2.1, 36.6), (-3.05, 36.3), (-3.42, 35.4), (-3.42, 24.6), (-3.05, 23.7)], [0, 0, 0.25, 0.35, 0.35, 0.25], 2), 0.50, 0.09, 1, "bracket", M["screw"])
    bool_(br, [slab(rounded([(-2.98, z0), (-2.52, z0), (-2.52, z1), (-2.98, z1)], 0.14, 2), -1, 1, "slot", M["dark"]) for z0, z1 in ((25.3, 29.5), (30.5, 34.7))])
    # 帯: 金具を締める二本の箍
    bd = [stack([(z, sh_sec(z, e)) for z, e in ((zc - 0.62, -0.02), (zc - 0.60, 0.05), (zc - 0.54, 0.09), (zc + 0.54, 0.09), (zc + 0.60, 0.05), (zc + 0.62, -0.02))], "band", M["shell2"]) for zc in (24.0, 36.0)]
    bool_(b, [th, ch], "UNION")
    bool_(b, br, "UNION")
    bool_(b, bd, "UNION")
    cut = []
    for a, q in CELLS:                                                       # 樋と重なる六角窓 (表裏に抜ける)
        zc = (a + q) / 2
        cut.append(slab(hexa(FUL_X, zc, 6.2, 0.62, 0.40), -2, 2, "win", M["dark"]))
    bool_(b, cut)
    cut = []
    for a, q in CELLS:
        for sg in (1, -1):
            zc = (a + q) / 2
            cut.append(slab(hexa(FUL_X, zc, 6.9, 1.06, 0.62), sg * (lerp_table(zc, SH_H) - 0.11), sg * 1.6, "bez", M["shell"]))
    for sg in (1, -1):                                                       # 先の放熱溝
        for i in range(4):
            z = 49.6 + i * 1.35
            cut.append(slab([(-0.95, z), (0.55, z + 0.85), (0.55, z + 1.20), (-0.95, z + 0.35)], sg * (lerp_table(z, SH_H) - 0.16), sg * 1.6, "vent", M["dark"]))
    bool_(b, cut)
    cav = stack([(z, [(lerp_table(z, SPINE) - 0.44, 0.45), (lerp_table(z, EDGE) + 0.14, 0.22), (lerp_table(z, EDGE) + 0.14, -0.22), (lerp_table(z, SPINE) - 0.44, -0.45)]) for z in (10.0, 14, 24, 34, 44, 47.2, 55, 56.4, 57.5, 58.8, 60, 61.6)] +
                [(63.8, [(-0.80, 0.30), (0.10, 0.18), (0.10, -0.18), (-0.80, -0.30)]), (64.6, [(-0.70, 0.2), (-0.1, 0.12), (-0.1, -0.12), (-0.70, -0.2)])], "cav", M["inside"])
    bool_(b, cav)
    ex = []
    for sg in (1, -1):                                                       # 橙の留め具 + ねじ
        ex.append(pillow(rounded([(0.10, 12.45), (1.00, 12.45), (1.00, 13.70), (0.10, 13.70)], 0.14, 2), 0.10, 0.045, 1, "latch", M["orange"], y0=sg * 1.06))
        for z in (24.0, 36.0):
            ex.append(socket_screw(0.23, (0.42, sg * (lerp_table(z, SH_H) + 0.085), z), sg, M["screw"], 0.03, 14))
        for x in (-1.28, 1.02):
            ex.append(socket_screw(0.17, (x, sg * 0.86, 63.35), sg, M["screw"], 0.04, 12))
    ob = join([b] + ex, "SM_T1_Sheath")
    bend(ob)
    return to_m(ob, "SM_T1_Sheath", 32)


# ================================================================ 材質
def crisp_line(g, k, v, w, s=0.00004):
    """|v| < w の細線"""
    return g.ramp(k.abs(v), w, w + s, 1.0, 0.0)


def nbx(g, k):
    """反りを打ち消した x (m)"""
    q = g.math("DIVIDE", g.max(g.sub(k.z, Z_BASE * CM), 0.0), SPAN * CM)
    return g.sub(k.x, g.mul(g.mul(q, q), SORI * CM))


def m_cera(marks=None, lo=(0.021, 0.022, 0.024), hi=(0.038, 0.039, 0.042), ink=(0.50, 0.50, 0.48), base_metal=True, seams=None):
    """暗色の陶質塗装: 梨地、角は擦れて灰色、ごく一部だけ下地まで抜ける"""
    def f(g):
        k = K(g)
        n, big, fi = g.noise(g.pos(150), 1.0, 6, 0.6), g.noise(g.pos(42), 1.0, 5), g.noise(g.pos(3600), 1.0, 3, 0.6)
        c = g.mix(lo, hi, g.add(g.mul(n, 0.55), g.mul(big, 0.45)))
        r = g.add(g.lerp(0.50, 0.62, n), g.mul(g.sub(fi, 0.5), 0.10))
        rub = g.ramp(big, 0.46, 0.66)
        r = g.sub(r, g.mul(rub, 0.07))                                       # 手擦れでわずかに艶が出る
        w1, w2 = g.wear(0.0009, 0.44, 210), g.wear(0.0006, 0.25, 260)
        sc = g.max(hair(g, k, 24, 2.0, 0.70, 2100, 26), g.max(hair(g, k, 71, 5.0, 0.71, 2100, 22), hair(g, k, 138, 8.0, 0.715, 1900, 22)))
        c = g.mix(c, (0.115, 0.116, 0.118), g.mul(g.max(w1, g.mul(sc, 0.38)), 0.62))
        c = g.mix(c, (0.40, 0.385, 0.365), g.mul(w2, 0.85))
        gr = g.mul(g.ramp(g.ao(0.003, 2), 0.42, 0.90, 1.0, 0.0), g.lerp(0.5, 1.0, big))
        c = g.mix(c, (0.070, 0.060, 0.048), g.mul(gr, 0.42))
        r = g.lerp(g.lerp(r, 0.36, g.mul(w2, 0.8)), 0.74, g.mul(gr, 0.7))
        h = g.sub(g.add(g.mul(fi, 1.7), g.mul(n, 1.2)), g.add(g.mul(sc, 1.6), g.mul(w1, 1.2)))
        if seams:
            s = seams(g, k)
            c = g.mix(c, (0.006, 0.006, 0.006), g.mul(s, 0.9))
            h = g.sub(h, g.mul(s, 26.0))
        if marks:
            t, e = marks(g)                                                  # 印刷 / 彫り
            rub2 = g.ramp(g.noise(g.pos(800), 1.0, 5, 0.7), 0.30, 0.40)
            if t is not None:
                t = g.mul(t, rub2)
                c = g.mix(c, ink, g.mul(t, 0.92))
                r = g.lerp(r, 0.58, t)
                h = g.add(h, g.mul(t, 1.2))
            if e is not None:
                c = g.mix(c, (0.012, 0.012, 0.012), g.mul(e, 0.6))
                h = g.sub(h, g.mul(e, 12.0))
        return dict(base=c, rough=r, metal=g.mul(w2, 0.9 if base_metal else 0.0), normal=g.bump(h, HX, 1.0, g.round_edges(0.0006)))
    return f


def m_ti(marks=None, lo=(0.300, 0.288, 0.272), hi=(0.420, 0.402, 0.380), r0=0.33, r1=0.46):
    """削り出しチタン: 一定送りの刃物目 + 梨地"""
    def f(g):
        k = K(g)
        l = g.lerp(g.noise(g.pos((90, 90, 3400)), 1.0, 3), g.noise(g.pos(2600), 1.0, 3), 0.5)
        d = steel_like(g, k, lo, hi, r0, r1, l, 0.7, marks(g) if marks else None, [(hair(g, k, 33, 2.0, 0.655, 1900, 70), 0.6), (hair(g, k, 118, 6.0, 0.665, 1900, 60), 0.6)], 0.42, (0.62, 0.60, 0.57), dent=0.7, scr_c=0.25)
        heat = g.ramp(g.noise(g.pos(48, (5, 2, 9)), 1.0, 4), 0.52, 0.72, 0.0, 0.16)
        d["base"] = g.mix(d["base"], (0.46, 0.33, 0.20), heat)
        return d
    return f


def m_blade(g):
    """窒化被膜の平地: 暗い鋼色。樋の縁だけ高周波の熱で焼き色が付く"""
    k = K(g)
    u = nbx(g, k)
    l = g.noise(k.vec(g.mul(u, 4200), g.mul(k.y, 400), g.mul(k.z, 26)), 1.0, 3, 0.6)
    t1 = text_image("t1_maker", "HOHENWEHR ARSENAL   HF 41 kHz", 220, mats.FONT_COND, pad=0.06)
    t2 = text_image("t1_no", "No. T1-0341", 200, mats.FONT_MONO, pad=0.06)
    X = lambda z, x: (x + bx(z))
    mk = stamps(g, [side_text(t1, X(48.6, -0.16), 0.24, 48.9, 0.20), side_text(t2, X(48.6, -0.16), -0.24, 48.4, 0.18)])
    d = steel_like(g, k, (0.120, 0.124, 0.132), (0.190, 0.194, 0.202), 0.34, 0.46, l, 0.45, mk, [(hair(g, k, 86, 2.0, 0.64, 2400, 60), 0.4), (hair(g, k, 20, 6.0, 0.67, 2400, 120), 0.4)], 0.36, (0.52, 0.51, 0.49), dent=0.5, scr_c=0.20, mark_col=(0.50, 0.49, 0.47))
    q = k.abs(g.sub(u, FUL_X * CM))
    zone = g.mul(k.band(k.z, 0.128, 0.448, 0.006), 1.0)
    wob = g.mul(g.sub(g.noise(g.pos(120), 1.0, 3), 0.5), 0.0012)
    e = g.add(q, wob)
    straw = g.mul(k.band(e, 0.0028, 0.0040, 0.0008), zone)
    blue = g.mul(k.band(e, 0.0045, 0.0050, 0.0008), zone)
    d["base"] = g.mix(g.mix(d["base"], (0.27, 0.165, 0.075), g.mul(straw, 0.42)), (0.085, 0.105, 0.20), g.mul(blue, 0.38))
    return d


def m_bevel(g):
    """研ぎ下ろした刃の面: 明るい鋼、刃に直角の目。長手の擦れは少しだけ"""
    k = K(g)
    n, l = g.noise(g.pos(60), 1.0, 4), lines_x(g, k, 5200, 60)
    s = g.max(hair(g, k, 86, 3.0, 0.69, 2300, 40), hair(g, k, 14, 7.0, 0.70, 2300, 60))
    gr = g.ramp(g.ao(0.0015, 2), 0.42, 0.88, 1.0, 0.0)
    c = g.mix(g.mix((0.47, 0.47, 0.468), (0.60, 0.598, 0.59), g.add(g.mul(l, 0.6), g.mul(n, 0.4))), (0.70, 0.69, 0.67), g.mul(s, 0.35))
    return dict(base=g.mix(c, (0.08, 0.07, 0.06), g.mul(gr, 0.5)), rough=g.add(g.lerp(0.24, 0.31, n), g.mul(l, 0.06)), metal=1.0, normal=g.bump(g.sub(g.mul(l, 0.45), g.mul(s, 0.7)), HX, 1.0, g.round_edges(0.0003)))


def m_edge(g):
    k = K(g)
    n, l = g.noise(g.pos(300), 1.0, 5), lines_x(g, k, 7000, 90)
    return dict(base=g.mix((0.66, 0.66, 0.65), (0.80, 0.79, 0.78), l), rough=g.add(g.lerp(0.15, 0.23, n), g.mul(l, 0.05)), metal=1.0, normal=g.bump(g.mul(l, 0.4), HX, 1.0))


def m_fuller(g):
    """樋の内側: 黒い放熱被膜、底は発光線の台座"""
    n, f = g.noise(g.pos(260), 1.0, 5), g.noise(g.pos(2600), 1.0, 3)
    return dict(base=g.mix((0.012, 0.014, 0.015), (0.030, 0.033, 0.034), n), rough=g.lerp(0.42, 0.56, f), metal=0.6, normal=g.bump(g.mul(f, 1.6), HX, 1.0, g.round_edges(0.0003)))


def m_dark(g):
    n = g.noise(g.pos(400), 1.0, 5)
    return dict(base=g.mix((0.010, 0.010, 0.011), (0.024, 0.024, 0.025), n), rough=0.72, metal=0.0, normal=g.bump(g.mul(n, 4.0), HX, 1.0))


def m_copper(pitch=0.00092, axis="z"):
    """エナメル銅線の整列巻き"""
    def f(g):
        k = K(g)
        c0 = k.z if axis == "z" else k.hyp(k.x, k.z)
        t = k.tri(c0, pitch)
        rd = g.math("SQRT", g.max(g.sub(1.0, g.mul(g.sub(1.0, t), g.sub(1.0, t))), 0.0))
        n = g.noise(g.pos((300, 300, 1100)), 1.0, 4)
        c = g.mix(g.mix((0.55, 0.215, 0.095), (0.74, 0.335, 0.165), n), (0.060, 0.020, 0.010), g.ramp(t, 0.10, 0.42, 1.0, 0.0))
        return dict(base=c, rough=g.lerp(0.24, 0.36, n), metal=0.9, normal=g.bump(g.mul(rd, 34.0), HX, 1.0))
    return f


def m_orange(g):
    k = K(g)
    n, f = g.noise(g.pos(180), 1.0, 6, 0.6), g.noise(g.pos(2600), 1.0, 3)
    w = g.wear(0.0005, 0.36, 240)
    gr = g.ramp(g.ao(0.002, 2), 0.42, 0.90, 1.0, 0.0)
    s = hair(g, k, 40, 3.0, 0.67, 1900, 60)
    c = g.mix((0.56, 0.135, 0.016), (0.70, 0.195, 0.026), n)
    c = g.mix(g.mix(c, (0.52, 0.50, 0.47), g.max(w, g.mul(s, 0.4))), (0.055, 0.030, 0.018), g.mul(gr, 0.65))
    return dict(base=c, rough=g.lerp(g.lerp(0.40, 0.50, f), 0.70, gr), metal=g.mul(w, 0.9), normal=g.bump(g.sub(g.mul(f, 1.2), g.mul(s, 1.5)), HX, 1.0, g.round_edges(0.0004)))


def m_wrap(g):
    """ゴム引きの帯: 菱の滑り止め、縁に織り端、手の当たる所は磨れて艶"""
    k = K(g)
    ph = g.math("DIVIDE", g.math("ARCTAN2", k.y, k.x), TAU)
    P = PITCH * CM
    t = g.math("FRACT", g.add(g.sub(g.math("DIVIDE", k.z, P), ph), 20.0 - (3.14 % PITCH) / PITCH))
    n, big, fi = g.noise(g.pos(130), 1.0, 6, 0.6), g.noise(g.pos(55), 1.0, 5), g.noise(g.pos(2400), 1.0, 3)
    a = g.mul(ph, 0.086)                                                     # 周長 8.6 cm
    d = 0.00125
    p, q = k.tri(g.add(a, g.mul(k.z, 0.62)), d), k.tri(g.sub(a, g.mul(k.z, 0.62)), d)
    dia = g.mul(g.ramp(p, 0.18, 0.62), g.ramp(q, 0.18, 0.62))
    use = g.mul(g.ramp(big, 0.40, 0.66), k.band(k.z, -0.052, 0.024, 0.012))
    c = g.mix((0.016, 0.018, 0.019), (0.036, 0.039, 0.040), g.add(g.mul(n, 0.5), g.mul(dia, 0.5)))
    w = g.wear(0.0009, 0.42, 190)
    c = g.mix(c, (0.105, 0.104, 0.098), g.mul(w, 0.5))
    gr = g.ramp(g.ao(0.003, 2), 0.42, 0.90, 1.0, 0.0)
    c = g.mix(c, (0.075, 0.062, 0.046), g.mul(g.mul(g.inv(dia), g.ramp(n, 0.40, 0.70)), 0.42))
    c = g.mix(c, (0.012, 0.010, 0.008), g.mul(gr, 0.7))
    r = g.lerp(g.lerp(0.70, 0.82, fi), 0.52, g.mul(use, dia))
    return dict(base=c, rough=r, metal=0.0, normal=g.bump(g.add(g.mul(dia, 17.0), g.mul(fi, 3.0)), HX, 1.0, g.round_edges(0.0007)))


def t1_ti_marks(g):
    t1 = text_image("t1_name", "T1  SWALLOW", 260, mats.FONT_COND, pad=0.06)
    mk = (mark_img("t1_mark", 512), 1.0)
    # 筐体の刃側の細い面 (両面) と、鞘の口金
    it = []
    for sg in (1, -1):
        it.append(side_text(mk, -1.10, sg * 1.03, 13.05, 1.15, False))
        it.append(side_text(t1, -0.32, sg * 0.82, 10.56, 0.36, False))
    return stamps(g, it)


def t1_shell_marks(g):
    n1 = text_image("t1_big", "SWALLOW", 300, mats.FONT_COND, pad=0.05)
    n2 = text_image("t1_sub", [("T1   HIGH-FREQUENCY BLADE", 1.0), ("HOHENWEHR ARSENAL", 0.86)], 200, mats.FONT_COND, pad=0.05, gap=0.42)
    n3 = text_image("t1_warn", "DRAW ONLY WHEN LIT LINE IS CLEAR", 200, mats.FONT_COND, pad=0.05)
    it = []
    for sg in (1, -1):
        it += [side_text(n1, 0.66 + bx(18.2), sg * 0.96, 18.3, 0.62), side_text(n2, 0.66 + bx(29.5), sg * 0.94, 29.8, 0.46), side_text(n3, 0.66 + bx(41.2), sg * 0.90, 41.2, 0.18)]
    return stamps(g, it), None


def sheath_seam(g, k):
    """左右の殻の合わせ目 (刃側と峰側の面に一本)"""
    return g.mul(crisp_line(g, k, k.y, 0.00022), g.ramp(k.z, 0.142, 0.143))


def t1_mats():
    P = proc_mat
    return dict(blade=P("T1_Blade", m_blade), bevel=P("T1_Bevel", m_bevel), edge=P("T1_Edge", m_edge), fuller=P("T1_Fuller", m_fuller), rail=P("T1_Rail", m_cera()), dark=P("T1_Dark", m_dark),
                inside=P("T1_Inside", m_dark), ti=P("T1_Ti", m_ti(t1_ti_marks)), copper=P("T1_Copper", m_copper()), screw=P("T1_Screw", m_ti(None, (0.16, 0.155, 0.15), (0.25, 0.245, 0.235), 0.30, 0.42)),
                shell=P("T1_Shell", m_cera(t1_shell_marks, seams=sheath_seam)), shell2=P("T1_Shell2", m_cera(None, (0.040, 0.041, 0.043), (0.062, 0.063, 0.066))), orange=P("T1_Orange", m_orange), wrap=P("T1_Wrap", m_wrap))


# ================================================================ V4 VORTEX
V_C = -0.25                                                                  # 球の中心の高さ
V_R = 2.42
V_HINGE = (0.98, 5.22)
V_PIN = (-0.12, 4.42)
TOP = V_C + 3.40


def sph(th, ph, r, sg):
    """y 軸まわりの極座標 (度)。sg で左右の面 (y 軸に対し 180 度回し = どちらから見ても同じ渦)"""
    t, p = math.radians(th), math.radians(ph)
    x, y, z = r * math.sin(t) * math.cos(p), r * math.cos(t), r * math.sin(t) * math.sin(p)
    return Vector((x, y, z + V_C)) if sg > 0 else Vector((-x, -y, z + V_C))


def spiral(i, sg, r0, r1, w, th0=25.0, th1=62.0, twist=78.0, n=4, n_arm=6, q0=0.0, q1=1.0):
    """渦の細長い隙間。両端へ細くなる"""
    rings = []
    for j in range(n + 1):
        q = q0 + (q1 - q0) * j / n
        th = th0 + (th1 - th0) * q
        ph = 360 / n_arm * i + twist * q ** 0.85
        e = 1e-2
        a, b = sph(th - e, ph - e * twist / (th1 - th0), 1, 1), sph(th + e, ph + e * twist / (th1 - th0), 1, 1)
        c = sph(th, ph, 1, 1)
        nr = (c - Vector((0, 0, V_C))).normalized()
        s = (b - a).cross(nr).normalized() * w * (0.30 + 0.70 * math.sin(math.pi * min(1, max(0, 0.08 + 0.80 * q))))
        o = Vector((0, 0, V_C))
        R = [o + nr * r0 - s, o + nr * r1 - s, o + nr * r1 + s, o + nr * r0 + s]
        if sg < 0:
            R = [Vector((-v.x, -v.y, v.z)) for v in R]
        rings.append(R)
    return rings


def yoke(M):
    """球を抱く枠: 外は角を落とした八角 (高さ 7 cm)、内は真円"""
    ol = rounded([(3.02, -1.45), (3.02, 1.45), (1.62, 3.40), (-1.62, 3.40), (-3.02, 1.45), (-3.02, -1.45), (-1.62, -3.40), (1.62, -3.40)], 0.42, 2)
    ang = sorted({round(math.degrees(math.atan2(z, x)) % 360, 3) for x, z in ol} | {float(a) for a in range(0, 360, 20)})
    keep = [ang[0]]
    for a in ang[1:]:
        if a - keep[-1] > 4.0:
            keep.append(a)
    rings = []
    for a in keep:
        d = Vector((math.cos(math.radians(a)), math.sin(math.radians(a))))
        ro = 9.0
        for (x0, z0), (x1, z1) in zip(ol, ol[1:] + ol[:1]):                  # 中心からの光線と輪郭の交点
            ex, ez = x1 - x0, z1 - z0
            det = d.x * -ez + d.y * ex
            if abs(det) > 1e-9:
                t = (x0 * -ez + z0 * ex) / det
                s = (d.x * z0 - d.y * x0) / det
                if t > 0 and -1e-6 <= s <= 1 + 1e-6:
                    ro = min(ro, t)
        ri, hw, c = 2.60, 0.64, 0.13
        sec = [(ri, hw - 0.07), (ri + 0.07, hw), (ro - c, hw), (ro, hw - c), (ro, -hw + c), (ro - c, -hw), (ri + 0.07, -hw), (ri, -hw + 0.07)]
        rings.append([(d.x * r, y, d.y * r + V_C) for r, y in sec])
    y = closed_loft(rings, "yoke", M["shell"])
    cut = []
    for z in (-1.02, -0.51, 0.0, 0.51, 1.02):                                # 指の当たる面の溝
        c = box((0.30, 1.6, 0.17), (3.02 + 0.055, 0, V_C + z), mat=M["shell"])
        cut.append(c)
    for sx in (1, -1):                                                       # 四隅の肉抜き
        for sz in (1, -1):
            a = [(sx * 2.62, V_C + sz * 1.55), (sx * 2.76, V_C + sz * 1.62), (sx * 1.78, V_C + sz * 2.98), (sx * 1.62, V_C + sz * 2.92)]
            for s in (1, -1):
                cut.append(slab(rounded(a, 0.04, 1), s * 0.50, s * 1.0, "pocket", M["dark"]))
    bool_(y, cut)
    return y


def build_v4(M):
    # 球: 左右の殻 + 腰の帯。軸は y
    A = lambda t, r=V_R: (r * math.cos(math.radians(t)), r * math.sin(math.radians(t)))
    half = [(V_R - 0.03, 0.0), (V_R - 0.03, 0.34), (V_R - 0.13, 0.42), (V_R - 0.13, 0.50), (V_R - 0.02, 0.56), (V_R - 0.05, 0.70), (V_R - 0.20, 0.74), (V_R - 0.20, 0.80)]
    half += [A(t) for t in (22, 36, 50, 64)] + [A(72.5), A(73.2, V_R - 0.05), A(73.6, V_R - 0.22), (0.30, V_R - 0.20), (0.24, V_R - 0.12)]
    prof = [(y, r) for y, r in half] + [(-y, r) for y, r in reversed(half)]
    b = lathe(prof, 28, "Y", (0, 0, V_C), "sphere", M["shell"])
    me = b.data
    me.materials.append(M["ti"])
    for p in me.polygons:                                                    # 中央の座と腰の帯はチタン
        c = p.center
        rr = math.hypot(c.x, c.z - V_C)
        if rr < 0.77 or abs(c.y) < 0.62:
            p.material_index = 1
    bool_(b, [loft(spiral(i, sg, 1.98, 2.75, 0.105), "slit", M["copper"]) for sg in (1, -1) for i in range(6)])
    bool_(b, [cyl(0.20, 0.5, (0, sg * (V_R + 0.09), V_C), "Y", 6, mat=M["dark"]) for sg in (1, -1)])
    # 枠と軸受け
    y = yoke(M)
    post = [lathe([(z0, 0), (z0, 0.62), (z1, 0.62), (z1, 0)], 16, "Z", mat=M["ti"]) for z0, z1 in ((V_C + 2.1, V_C + 2.75), (V_C - 2.75, V_C - 2.1))]
    bool_(b, post, "UNION")
    foot = lathe([(V_C - 3.56, 0), (V_C - 3.56, 0.42), (V_C - 3.50, 0.50), (V_C - 3.2, 0.50), (V_C - 3.2, 0)], 16, "Z", mat=M["ti"])
    bool_(y, foot, "UNION")
    bool_(b, y, "UNION")
    # 信管: 削り出しの台 + 陶質の箱
    neck = lathe([(TOP - 0.3, 0), (TOP - 0.3, 1.02), (TOP + 0.10, 1.02), (TOP + 0.16, 0.95), (TOP + 0.24, 0.95), (TOP + 0.24, 0)], 24, "Z", mat=M["ti"])
    bool_(neck, [slab([(-2, 2), (2, 2), (2, 4), (-2, 4)], s * 0.63, s * 2, "flat", M["ti"]) for s in (1, -1)])
    hd = pillow(rounded([(-0.92, TOP + 0.2), (1.10, TOP + 0.2), (1.22, 3.9), (1.24, 5.22), (0.98, 5.48), (0.72, 5.24), (0.62, 4.96), (-0.60, 4.96), (-0.92, 4.60)], [0.05, 0.05, 0.4, 0.20, 0.22, 0.12, 0.1, 0.06, 0.06], 2), 0.52, 0.07, 1, "head", M["shell"])
    bool_(hd, [cyl(0.135, 3, (V_PIN[0], 0, V_PIN[1]), "Y", 12, mat=M["ti"]), slab([(1.08, 3.62), (1.6, 3.62), (1.6, 4.52), (1.08, 4.52)], -0.16, 0.16, "led", M["dark"]),
               lathe([(4.80, 0), (4.80, 0.26), (5.2, 0.26), (5.2, 0)], 12, "Z", (0.05, 0, 0), mat=M["dark"]), cyl(0.60, 0.76, (V_HINGE[0], 0, V_HINGE[1]), "Y", 20, mat=M["ti"])])       # 鉤が回る逃げ。両脇に耳が残る
    bool_(neck, hd, "UNION")
    bool_(neck, cyl(0.12, 1.34, (V_HINGE[0], 0, V_HINGE[1]), "Y", 12, mat=M["ti"], chamfer=0.03), "UNION")
    bool_(b, neck, "UNION")
    bm = bmesh.new()                                                         # ブーリアンが残した同一平面の細切れをまとめる
    bm.from_mesh(b.data)
    bmesh.ops.dissolve_limit(bm, angle_limit=math.radians(0.6), verts=bm.verts, edges=bm.edges, delimit={"MATERIAL"})
    bm.to_mesh(b.data)
    bm.free()
    body = to_m(b, "SM_V4_Body", 36)

    # 安全レバー: 折り曲げた薄板。頭を越えて枠の後ろに沿う
    lx = -3.02 - 0.13
    pts = [(1.32, 4.92), (1.40, 5.22), (1.27, 5.52), (1.00, 5.60), (0.40, 5.42), (-0.55, 5.28), (-1.05, 5.12), (-1.75, 4.30), (-2.55, 3.05), (lx, 1.75), (lx - 0.02, 0.4), (lx - 0.02, -1.5), (lx - 0.16, -2.0), (lx - 0.36, -2.28)]
    n = len(pts)
    rings = []
    for i, (x, z) in enumerate(pts):
        q = Vector((x, 0, z))
        t0 = (q - Vector((pts[max(i - 1, 0)][0], 0, pts[max(i - 1, 0)][1])))
        t1 = (Vector((pts[min(i + 1, n - 1)][0], 0, pts[min(i + 1, n - 1)][1])) - q)
        t = ((t0.normalized() if i else t1.normalized()) + (t1.normalized() if i < n - 1 else t0.normalized())).normalized()
        u = Vector((t.z, 0, -t.x))
        k = i / (n - 1)
        w = lerp_table(k, [(0, 0.33), (0.23, 0.33), (0.29, 0.62), (0.46, 0.66), (0.56, 0.54), (0.88, 0.50), (0.95, 0.44), (1, 0.30)])
        ri = 0.07 * lerp_table(k, [(0.46, 0), (0.56, 1), (0.84, 1), (0.90, 0)])
        rings.append([q + Vector((0, a, 0)) + u * -h for a, h in ((-w, -0.05), (-w * 0.46, -0.05), (-w * 0.28, -0.05 + ri), (w * 0.28, -0.05 + ri), (w * 0.46, -0.05), (w, -0.05), (w, 0.05), (w * 0.46, 0.05), (w * 0.28, 0.05 + ri), (-w * 0.28, 0.05 + ri), (-w * 0.46, 0.05), (-w, 0.05))])
    lv = loft(rings, "lever", M["lever"])
    ck = [slab(rounded([(-0.64, 5.30), (0.34, 5.40), (0.26, 4.22), (0.08, 4.10), (-0.36, 4.10), (-0.56, 4.24)], [0.02, 0.02, 0.12, 0.08, 0.08, 0.12], 2), s * 0.565, s * 0.655, "cheek", M["lever"]) for s in (1, -1)]
    bool_(lv, ck, "UNION")
    bool_(lv, [cyl(0.135, 3, (V_PIN[0], 0, V_PIN[1]), "Y", 12, mat=M["lever"])])
    lever = to_m(lv, "SM_V4_Lever", 38)

    # ピン + 橙の引き手 (平たい D 環)
    px, pz = V_PIN
    st = M["pin"]
    pin = [cyl(0.095, 2.30, (px, 0.05, pz), "Y", 10, mat=st, chamfer=0.02)]
    pin.append(cyl(0.155, 0.10, (px, -1.02, pz), "Y", 10, mat=st, chamfer=0.02))
    er = 0.20
    ec = (px, 1.36, pz)
    pin.append(sweep([(ec[0], ec[1] - er * math.cos(a), ec[2] + er * math.sin(a)) for a in np.linspace(0, TAU, 13)[:-1]], circle(0.07, 6), "eye", st, up=(1, 0, 0), closed=True))
    tilt = math.radians(27)
    dn, ax, nr = Vector((0, math.sin(tilt), -math.cos(tilt))), Vector((1, 0, 0)), Vector((0, math.cos(tilt), math.sin(tilt)))
    top = Vector((ec[0], ec[1], ec[2] - er + 0.07))
    out = rounded([(-0.62, -0.14), (0.62, -0.14), (1.30, 0.95), (1.18, 2.50), (-1.18, 2.50), (-1.30, 0.95)], [0.3, 0.3, 0.45, 0.55, 0.55, 0.45], 2)
    inn = rounded([(-0.48, 0.13), (0.48, 0.13), (0.96, 1.02), (0.88, 2.16), (-0.88, 2.16), (-0.96, 1.02)], [0.18, 0.18, 0.35, 0.40, 0.40, 0.35], 2)
    rings = []
    for (a, c), (e, f) in zip(out, inn):
        q0, q1 = top + ax * a + dn * c, top + ax * e + dn * f
        m = (q1 - q0).normalized() * 0.05
        rings.append([q0 + nr * 0.05, q0 + m + nr * 0.10, q1 - m + nr * 0.10, q1 + nr * 0.05, q1 - nr * 0.05, q1 - m - nr * 0.10, q0 + m - nr * 0.10, q0 - nr * 0.05])
    pin.append(closed_loft(rings, "pull", M["orange"]))
    pn = to_m(join(pin, "SM_V4_Pin"), "SM_V4_Pin", 40)

    # 発光: 渦の溝の底 + 信管の灯
    gm, gl = glow_mat(), []
    for sg in (1, -1):
        for i in range(6):
            R = spiral(i, sg, 2.06, 2.16, 0.066, q0=0.08, q1=0.93)
            v = [p for r in R for p in (r[1], r[2])]
            f = [(2 * j, 2 * j + 2, 2 * j + 3, 2 * j + 1) for j in range(len(R) - 1)]
            o = mesh_obj("gl", v, f, gm)
            p = o.data.polygons[0]
            if p.normal.dot(p.center - Vector((0, 0, V_C))) < 0:
                o.data.flip_normals()
            lay = o.data.uv_layers.new(name="UVMap")
            for q in o.data.polygons:
                for li in q.loop_indices:
                    vi = o.data.loops[li].vertex_index
                    lay.uv[li].vector = ((vi // 2) / (len(R) - 1), 0.1 + 0.8 * (vi % 2))
            gl.append(o)
    led = pillow([(1.10, 3.72), (1.165, 3.72), (1.165, 4.42), (1.10, 4.42)], 0.075, 0.0, 1, "led", gm)
    lay = led.data.uv_layers.new(name="UVMap")
    for q in lay.uv:
        q.vector = (0.5, 0.5)
    gl.append(led)
    glow = join(gl, "SM_V4_Glow")
    to_m(glow, "SM_V4_Glow", 60)
    return dict(Body=body, Lever=lever, Pin=pn, Glow=glow)


def v4_marks(g):
    k = K(g)
    t1 = text_image("v4_name", "V4 VORTEX", 260, mats.FONT_COND, pad=0.06)
    t2 = text_image("v4_info", "PULL 7 m  1.1 s", 220, mats.FONT_COND, pad=0.06)
    t3 = text_image("v4_mk", "HOHENWEHR ARSENAL", 220, mats.FONT_COND, pad=0.06)
    it = []
    for sg in (1, -1):
        it += [side_text(t1, 0, sg * 0.64, V_C - 3.04, 0.42, False)]
        for (im, asp), sx in ((t2, 1), (t3, -1)):                            # 枠の平らな面の側辺に沿わせる
            it.append((im, (sx * 2.775, sg * 0.64, V_C), (0, 0, 1), (sg * 1.0, 0, 0), (0.185 * asp, 0.185), (0, sg, 0)))
    fl = [g.stamp(im, cm3(*o), u, v, (sz[0] * CM, sz[1] * CM), n) for im, o, u, v, sz, n in it]
    t = fl[0]
    for q in fl[1:]:
        t = g.max(t, q)
    return g.mul(t, k.band(k.abs(k.y), 0.0062, 0.0066, 0.0001)), None


def m_v4_lever(g):
    k = K(g)
    i, a = text_image("v4_lev", "HOLD  -  PULL PIN  -  THROW", 200, mats.FONT_COND, pad=0.06)
    t = g.stamp(i, cm3(-3.15, 0, -0.55), (0, 0, 1), (0, 1, 0), (2.6 * CM, 2.6 / a * CM), None)
    t = g.mul(t, g.ramp(k.nx, -0.45, -0.7))
    d = m_ti(None, (0.150, 0.150, 0.152), (0.215, 0.214, 0.214), 0.38, 0.52)(g)
    d["base"] = g.mix(d["base"], (0.62, 0.60, 0.55), g.mul(t, 0.9))
    d["rough"] = g.lerp(d["rough"], 0.55, t)
    return d


def v4_mats():
    P = proc_mat
    return dict(shell=P("V4_Shell", m_cera(v4_marks)), ti=P("V4_Ti", m_ti()), copper=P("V4_Copper", m_copper(0.0008, "r")), dark=P("V4_Dark", m_dark), lever=P("V4_Lever", m_v4_lever), pin=P("V4_Pin", m_ti(None, (0.44, 0.43, 0.42), (0.56, 0.55, 0.535), 0.26, 0.36)), orange=P("V4_Orange", m_orange))


# ================================================================ 出力
def report(objs):
    for o in objs:
        print(o.name, "nonmanifold/degenerate", check_solid(o), "tris", tris(o), flush=True)


def boxes(name, items):
    """[(x0,x1,半幅y,z0,z1)] 直立 cm の箱を反り + 傾きに合わせた凸包"""
    return [ucx_hull(name, [gp(x + bx(z), z, y) * CM for x in (a, b) for y in (-h, h) for z in (c, d)], i) for i, (a, b, h, c, d) in enumerate(items)]


def pv(objs, name, close, views=("hero", "side"), res=(960, 600)):
    contact(studio(objs, name, views, res, 14, close=close), name + "_sheet.png")


def d4(v):
    return [round(x, 4) for x in v]


def gen_t1(a):
    M = t1_mats()
    ob, lines = build_t1(M)
    sh, gl = t1_sheath(M), t1_glow()
    report([ob, sh, gl])
    if a.geo:
        for o in (ob, sh):
            smooth(o, 35)
        sh.location = (0.085, 0, 0)
        bpy.context.view_layer.update()
        return pv_t1([ob, gl, sh], "t1geo")
    finish([ob, sh], "T1", "MI_T1", a.size or 4096, 7, a, {"SM_T1_Sheath": 0.62}, {"SM_T1": lambda o: crisp(o, lines), "SM_T1_Sheath": lambda o: smooth(o, 32)},
           {"SM_T1": (SPLIT_B,), "SM_T1_Sheath": (SPLIT_S,)})
    if a.preview:
        sh.location = (0.085, 0, 0)
        bpy.context.view_layer.update()
        return pv_t1([ob, gl, sh], "t1pv")
    for o in (ob, sh, gl):
        lean(o)
    zz = (11.2, 24, 36, 48, 57.5)
    cb = [(-1.75, 1.75, 1.25, -20.8, 4.2), (-2.6, 3.2, 1.4, 4.2, 6.0), (-2.0, 1.85, 0.9, 6.0, 11.2)] + [(-1.75, 1.45, 0.33, p, q) for p, q in zip(zz[:-1], zz[1:])] + [(-0.9, 1.0, 0.18, 57.5, 63.5)]
    cs = [(-2.5, 2.1, 1.0, p, q) for p, q in ((11.4, 24), (24, 37), (37, 50))] + [(-2.1, 1.85, 0.9, 50, 67.5)]
    for o, c in ((ob, boxes("k", cb)), (gl, ()), (sh, boxes("s", cs))):
        i = export_fbx(o, collisions=c)
        print("export", i["name"], i["tris"], i["size_cm"], i["slots"])
    pt = lambda x, z, y=0.0: ux(x + bx(z), z, y)
    zs = (11.4, 16, 21, 26, 31, 36, 41, 46, 51, 55.5, 57.2, 58.6, 60, 61.4, 62.6, 63.4, 63.9)
    bd = Vector((TIP[0] + bx(TIP[1]), TIP[1])).normalized()
    write_json("weapons/T1.json", {
        "id": "T1", "display_ja": "T1 ツバメ", "action": "blade", "caliber": None,
        "parts": [part("Body", "SM_T1", None, (0, 0, 0), (0, 0, 0)), part("Glow", "SM_T1_Glow", "Body", (0, 0, 0), (0, 0, 0))],
        "points": {"tip": pt(*TIP), "edge": [pt(lerp_table(z, EDGE), z) for z in zs], "blade_dir": d4(ux(bd.x, bd.y)), "edge_dir": d4(ux(bd.y, -bd.x)), "support": ux(0, -12.2),
                   "grip_axis": d4(ux(0, 1)), "guard": ux(0, 4.9), "pommel": ux(0, -19.4), "blade_root": pt(0, 11.4), "edge_mid": pt(1.4, 38)},
        "mag": None,
        "glow": {"mesh": "SM_T1_Glow", "slot": GLOW, "cells": [[pt(FUL_X, p), pt(FUL_X, q)] for p, q in CELLS], "note": "3 fuller cells = 3 edge charges; UV0.x runs 0..1 from guard to tip, one third per cell"},
        "sheath": {"mesh": "SM_T1_Sheath", "attach": [0, 0, 0], "note": "sheath origin == sword origin when seated", "draw_dir": d4(ux(0, -1)), "draw_length": 53.0, "belt": pt(-3.2, 30.0), "belt_dir": d4(ux(-1, 0)),
                   "throat": pt(0, 11.4), "end": pt(0, 67.0)}})


def pv_t1(objs, name, S=14):
    """寝かせて撮る (切先を右、刃を下へ)"""
    R = Matrix.Rotation(math.radians(90), 4, "Y")
    for o in objs:
        o.matrix_world = R @ o.matrix_world
    bpy.context.view_layer.update()
    q = lambda x, z: tuple(R @ Vector(cm3(x, 0, z)))
    r = studio(objs, name, ("side",), (1400, 420), S)
    r += studio(objs, name, (), (700, 440), S, close={"tech": (q(0.2, 7.5), (-0.35, -1, 0.40), 0.17), "pommel": (q(0, -15), (-0.45, -1, 0.35), 0.17), "tip": (q(-1.2, 53), (0.35, -1, 0.35), 0.27),
                                                      "sheath": (q(8.4, 20), (-0.45, -1, 0.35), 0.26), "chape": (q(6.8, 62), (0.5, -1, 0.3), 0.20), "edge": (q(1.0, 24), (0.2, -1, -0.35), 0.20)})
    from PIL import Image
    ims = [Image.open(p).convert("RGB") for p in r]
    sh = Image.new("RGB", (1400, 420 + 440 * ((len(ims)) // 2)), (18, 18, 20))
    sh.paste(ims[0], (0, 0))
    for i, m in enumerate(ims[1:]):
        sh.paste(m, (700 * (i % 2), 420 + 440 * (i // 2)))
    sh.save(PREVIEW / f"{name}_sheet.png")


def gen_v4(a):
    M = v4_mats()
    P = build_v4(M)
    objs = list(P.values())
    report(objs)
    close = {"rear": (cm3(0, 0, 0.8), (-0.9, 0.9, 0.45), 1.0), "iris": (cm3(0, 0, 0), (0.25, -1, 0.2), 0.62)}
    if a.geo:
        return pv(objs, "v4geo", close)
    finish(objs[:3], "V4", "MI_V4", a.size or 2048, 8, a, None, {o.name: (lambda q, n=n: smooth(q, n)) for o, n in zip(objs, (36, 38, 40))}, {}, 0.003, 0.010)
    if a.preview:
        return pv(objs, "v4pv", close)
    piv = {"Body": (0, 0), "Lever": V_HINGE, "Pin": V_PIN, "Glow": (0, 0)}
    mo = {"Body": None, "Lever": ("rotate", (0, 1, 0), 95), "Pin": ("translate", (0, 1, 0), 2.6), "Glow": None}
    parts = []
    for k, o in P.items():
        lean(o)
        p = gp(*piv[k])
        set_pivot(o, p * CM)
        o.location = (0, 0, 0)
        col = ()
        if k == "Body":
            col = [lean(x) for x in (oct_hull("g", 2.95, V_C - 3.45, TOP, "Z"), oct_hull("h", 1.0, TOP, 5.4, "Z"))]
        elif k == "Lever":
            H = lambda i, q: ucx_hull("l", [(gp(x, z, y) - p) * CM for x, z in q for y in (-0.55, 0.55)], i)
            col = [H(0, ((1.4, 5.5), (1.3, 5.0), (-1.1, 5.2), (-0.6, 4.2))), H(1, ((-1.0, 5.2), (-0.9, 5.0), (-3.2, 1.8), (-3.0, 1.8), (-3.5, -2.3), (-3.1, -2.2)))]
        i = export_fbx(o, collisions=col)
        print("export", i["name"], i["tris"], i["size_cm"], i["slots"])
        parts.append(part(k, "SM_V4_" + k, None if k == "Body" else "Body", p, (0, 0, 0), mo[k]))
    write_json("weapons/V4.json", {"id": "V4", "display_ja": "V4 ボルテックス", "action": "grenade", "caliber": None, "parts": parts,
                                   "points": {"center": ux(0, V_C), "up": d4(ux(0, 1)), "pin_ring": ux(V_PIN[0], 3.05, 2.0), "pin_dir": [0, -1, 0], "vent": ux(0, 5.0), "support": ux(0, 0), "radius": 3.0, "spin_axis": [0, 1, 0]},
                                   "mag": None, "glow": {"mesh": "SM_V4_Glow", "slot": GLOW},
                                   "fuse": {"delay_s": 1.1, "lever_detach_deg": 95, "lever_detach_dir": d4(ux(0.5, 0.866)), "pin_free_at": 2.6}})


# ================================================================ 検証: FBX を読み直して撮る
def load(mesh, at=(0, 0, 0), mat=None):
    """書き出した FBX を読み、UE cm の位置 at に置く。UCX は捨てる"""
    old = set(bpy.data.objects)
    bpy.ops.import_scene.fbx(filepath=str(MESH / f"{mesh}.fbx"))
    ob = None
    for o in [o for o in bpy.data.objects if o not in old]:
        if o.name.startswith("UCX") or o.type != "MESH":
            bpy.data.objects.remove(o)
        else:
            ob = o
    for i, m in enumerate(ob.data.materials):
        nm = m.name.split(".")[0]
        ob.data.materials[i] = flat_mat("PV_Glow", TEAL, 0.4, 0.0, 2.2) if nm == GLOW else tex_mat("PV_" + nm, nm.replace("MI_", ""), vcol=False)
    bake_transform(ob)
    ob.matrix_world = Matrix.Translation((at[0] * CM, -at[1] * CM, at[2] * CM))
    return ob


def model(wid, pose=None):
    """JSON のとおりに組む。pose = {部品: 行程}"""
    js = json.loads((DATA / f"weapons/{wid}.json").read_text(encoding="utf-8"))
    P, W = {}, {}
    for p in js["parts"]:
        o = load(p["mesh"], (0, 0, 0))
        at = Matrix.Translation((p["attach"][0] * CM, -p["attach"][1] * CM, p["attach"][2] * CM))
        mo, q = p["motion"], (pose or {}).get(p["name"], 0)
        m = Matrix.Identity(4)
        if mo and q:
            ax = Vector(mo["axis"])
            m = Matrix.Translation(Vector((ax.x, -ax.y, ax.z)) * q * CM) if mo["type"] == "translate" else Matrix.Rotation(math.radians(q), 4, Vector((-ax.x, ax.y, -ax.z)))
        W[p["name"]] = (W[p["parent"]] if p["parent"] else Matrix.Identity(4)) @ at @ m
        o.matrix_world = W[p["name"]]
        P[p["name"]] = o
    return js, P


def shift(objs, m):
    for o in objs:
        o.matrix_world = m @ o.matrix_world
    bpy.context.view_layer.update()


def sheets(a):
    from PIL import Image
    S = 24
    R = Matrix.Rotation(math.radians(72), 4, "Y")                           # 握り軸 → +X
    T = lambda x, y, z: Matrix.Translation((x * CM, y * CM, z * CM))
    q = lambda x, z, dx=0.0, dz=0.0: tuple(T(dx, 0, dz) @ (R @ (gp(x, z) * CM)))
    reset(1)
    js, P = model("T1")
    sw = list(P.values())
    sh = load("SM_T1_Sheath")
    shift(sw + [sh], R)
    shift([sh], T(0, 0, -9))
    A = studio(sw + [sh], "fA", ("side",), (1600, 460), S)
    D = -9.0
    B = studio(sw + [sh], "fB", (), (800, 500), S, close={
        "tech": (q(0.2, 7.4), (-0.35, -1, 0.40), 0.150), "cells": (q(0.2, 24), (0.25, -1, -0.30), 0.17), "tip": (q(-2.2, 56), (0.25, -1, 0.25), 0.21), "pommel": (q(0, -15.5), (-0.40, -1, 0.35), 0.150),
        "throat": (q(-0.2, 18, 0, D), (-0.45, -1, 0.35), 0.19), "chape": (q(-3.0, 61, 0, D), (0.45, -1, 0.35), 0.17)})
    shift([sh], T(0, 0, 9))                                                  # 納めた姿
    A += studio(sw + [sh], "fA2", ((0.25, 1, 0.45),), (1600, 420), S)
    reset(1)
    _, P1 = model("V4")
    _, P2 = model("V4", {"Lever": 95, "Pin": 2.6})
    shift(P1.values(), T(0, 0, 0))
    shift(P2.values(), Matrix.Translation((-0.115, 0, 0)))
    V = list(P1.values()) + list(P2.values())
    A += studio(V, "fA3", ((0.35, -1, 0.30),), (1600, 760), S, fill=1.02)
    for o in P2.values():
        o.hide_render = True
    B += studio(list(P1.values()), "fB2", (), (800, 500), S, close={"iris": (tuple(gp(0, V_C) * CM), (0.30, -1, 0.15), 0.62), "head": (tuple(gp(0, 3.4) * CM), (0.75, 1, 0.45), 0.62)})
    # 手に持った姿 (右手 = 握り、左手 = 下の握り)
    reset(1)
    js, P = model("T1")
    sup = js["points"]["support"]
    C = list(P.values()) + [load("SM_Hand_R_Grip_T2"), load("SM_Hand_L_Grip_T2", sup)]
    shift(C, R)
    H = studio(C, "fC", (), (800, 560), S, close={"hands": (q(0, -5.0), (0.10, -1, 0.30), 0.36), "hands2": (q(0, -5.0), (-0.10, 1, 0.45), 0.36)})
    reset(1)
    _, P = model("V4")
    C = list(P.values()) + [load("SM_Hand_R_Grip_T0")]
    c0 = tuple(gp(0, 0.6) * CM)
    H += studio(C, "fC2", (), (800, 560), S, close={"gren": (c0, (0.55, 1, 0.35), 0.62), "gren2": (c0, (0.75, -1, 0.35), 0.62)})
    contact(H, "sheet_C_hands.png", 2, 1600)
    for paths, out, cols in ((A, "sheet_A_overall.png", 1), (B, "sheet_B_close.png", 2)):
        contact(paths, out, cols, 1600)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--preview", action="store_true")
    ap.add_argument("--geo", action="store_true", help="形だけ (手続き材質のまま撮る)")
    ap.add_argument("--sheet", action="store_true")
    ap.add_argument("--only", default="")
    ap.add_argument("--size", type=int, default=0)
    ap.add_argument("--reuse", action="store_true", help="既存テクスチャを使い、メッシュと JSON だけ書き直す")
    a = ap.parse_args()
    if a.sheet:
        return sheets(a)
    for nm, f in (("t1", gen_t1), ("v4", gen_v4)):
        if not a.only or a.only.lower() == nm:
            reset(1)
            mats._CH.clear()
            f(a)


if __name__ == "__main__":
    main()
