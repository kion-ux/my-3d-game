"""形状生成: 実寸メートルのソリッドモデリング部品"""
import math

import bpy  # bpy を先に読み込まないと bmesh が見つからない
import bmesh
import numpy as np
from mathutils import Matrix, Vector

TAU = math.tau


# ---------------------------------------------------------------- 基本
def reset(seed=0):
    """空のシーンに初期化する"""
    bpy.ops.wm.read_factory_settings(use_empty=True)
    s = bpy.context.scene
    s.unit_settings.system = "METRIC"
    s.unit_settings.scale_length = 1.0
    np.random.seed(seed)
    return s


def link(obj):
    if obj.name not in bpy.context.scene.collection.all_objects:
        bpy.context.scene.collection.objects.link(obj)
    return obj


def mesh_obj(name, verts, faces, mat=None, smooth=False):
    me = bpy.data.meshes.new(name)
    me.from_pydata([tuple(v) for v in verts], [], [tuple(f) for f in faces])
    me.validate()
    me.update()
    ob = link(bpy.data.objects.new(name, me))
    if mat is not None:
        me.materials.append(mat)
    if smooth:
        me.shade_smooth()
    return ob


def from_bmesh(name, bm, mat=None):
    me = bpy.data.meshes.new(name)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(me)
    bm.free()
    ob = link(bpy.data.objects.new(name, me))
    if mat is not None:
        me.materials.append(mat)
    return ob


def select_only(objs, active=None):
    bpy.ops.object.select_all(action="DESELECT")
    for o in objs:
        o.hide_set(False)
        o.select_set(True)
    bpy.context.view_layer.objects.active = active or objs[0]


def apply_all(ob):
    """モディファイアを確定する"""
    dg = bpy.context.evaluated_depsgraph_get()
    me = bpy.data.meshes.new_from_object(ob.evaluated_get(dg), preserve_all_data_layers=True, depsgraph=dg)
    old = ob.data
    ob.modifiers.clear()
    ob.data = me
    me.name = ob.name
    if old.users == 0:
        bpy.data.meshes.remove(old)
    return ob


def bake_transform(ob):
    """オブジェクト変換を頂点に焼き込み、原点をワールド原点へ戻す"""
    ob.data.transform(ob.matrix_world)
    if ob.matrix_world.determinant() < 0:
        ob.data.flip_normals()
    ob.matrix_world = Matrix.Identity(4)
    ob.data.update()
    return ob


def set_pivot(ob, p):
    """見た目を変えずにピボット(原点)を p へ移す。以後 ob.location が取付位置になる"""
    bake_transform(ob)
    p = Vector(p)
    ob.data.transform(Matrix.Translation(-p))
    ob.location = p
    bpy.context.view_layer.update()
    return ob


def move(ob, loc=(0, 0, 0), rot=(0, 0, 0), scale=None):
    """回転(度, XYZ)→平行移動を頂点へ焼き込む"""
    m = Matrix.Translation(Vector(loc)) @ Matrix.LocRotScale(None, _euler(rot), Vector(scale) if scale else None)
    ob.data.transform(m)
    if m.determinant() < 0:
        ob.data.flip_normals()
    ob.data.update()
    return ob


def _euler(rot):
    from mathutils import Euler
    return Euler([math.radians(a) for a in rot], "XYZ")


def dup(ob, name=None):
    o = ob.copy()
    o.data = ob.data.copy()
    if name:
        o.name = name
        o.data.name = name
    return link(o)


def mirror_y(ob, name=None):
    """左右反転コピー(左手用など)"""
    o = dup(ob, name)
    bake_transform(o)
    o.data.transform(Matrix.Scale(-1, 4, Vector((0, 1, 0))))
    o.data.flip_normals()
    return o


def join(objs, name=None):
    """材質スロットを保って1つに結合する"""
    objs = [o for o in objs if o is not None]
    for o in objs:
        if o.modifiers:
            apply_all(o)
        bake_transform(o)
    if len(objs) > 1:
        select_only(objs)
        bpy.ops.object.join()
    ob = bpy.context.view_layer.objects.active if len(objs) > 1 else objs[0]
    if name:
        ob.name = name
        ob.data.name = name
    return ob


def tris(ob):
    ob.data.calc_loop_triangles()
    return len(ob.data.loop_triangles)


# ---------------------------------------------------------------- 立体
def box(size, center=(0, 0, 0), name="box", mat=None, bevel=0.0, seg=2):
    x, y, z = (s / 2 for s in size)
    v = [(-x, -y, -z), (x, -y, -z), (x, y, -z), (-x, y, -z), (-x, -y, z), (x, -y, z), (x, y, z), (-x, y, z)]
    f = [(0, 3, 2, 1), (4, 5, 6, 7), (0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7)]
    ob = mesh_obj(name, [(a + center[0], b + center[1], c + center[2]) for a, b, c in v], f, mat)
    return bevel_edges(ob, bevel, seg) if bevel > 0 else ob


def _axis_matrix(axis):
    """ローカル +Z を指定軸へ向ける行列"""
    a = {"X": Vector((1, 0, 0)), "Y": Vector((0, 1, 0)), "Z": Vector((0, 0, 1)),
         "-X": Vector((-1, 0, 0)), "-Y": Vector((0, -1, 0)), "-Z": Vector((0, 0, -1))}.get(axis)
    if a is None:
        a = Vector(axis).normalized()
    return a.to_track_quat("Z", "Y").to_matrix().to_4x4() if a.z != 1 else Matrix.Identity(4)


def lathe(profile, segments=48, axis="X", center=(0, 0, 0), name="lathe", mat=None, closed=False):
    """回転体。profile = [(軸方向の位置, 半径), ...]。半径0の端点は極として閉じる。
    closed=True は輪(トーラス状)。閉じたソリッドになる"""
    bm = bmesh.new()
    rings = []
    for h, r in profile:
        if r <= 1e-9:
            rings.append([bm.verts.new((0, 0, h))])
        else:
            rings.append([bm.verts.new((r * math.cos(TAU * i / segments), r * math.sin(TAU * i / segments), h))
                          for i in range(segments)])
    pairs = list(zip(rings[:-1], rings[1:])) + ([(rings[-1], rings[0])] if closed else [])
    for a, b in pairs:
        n = segments
        for i in range(n):
            j = (i + 1) % n
            if len(a) == 1 and len(b) == 1:
                continue
            if len(a) == 1:
                bm.faces.new((a[0], b[i], b[j]))
            elif len(b) == 1:
                bm.faces.new((a[i], b[0], a[j]))
            else:
                bm.faces.new((a[i], b[i], b[j], a[j]))
    if not closed:
        for r in (rings[0], rings[-1]):
            if len(r) > 1:
                bm.faces.new(r)
    ob = from_bmesh(name, bm, mat)
    ob.data.transform(Matrix.Translation(Vector(center)) @ _axis_matrix(axis))
    ob.data.update()
    return ob


def cyl(r, length, center=(0, 0, 0), axis="X", segments=32, name="cyl", mat=None, chamfer=0.0, r2=None):
    """中心指定の円柱。chamfer で両端を面取り、r2 で先端側半径"""
    r2 = r if r2 is None else r2
    h = length / 2
    c = chamfer
    prof = [(-h, r - c), (-h + c, r), (h - c, r2), (h, r2 - c)] if c > 0 else [(-h, r), (h, r2)]
    return lathe(prof, segments, axis, center, name, mat)


def tube(r_out, r_in, length, center=(0, 0, 0), axis="X", segments=32, name="tube", mat=None, chamfer=0.0):
    h = length / 2
    c = chamfer
    prof = [(-h, r_in + c), (-h, r_out - c), (-h + c, r_out), (h - c, r_out), (h, r_out - c), (h, r_in + c),
            (h - c, r_in), (-h + c, r_in)] if c > 0 else [(-h, r_in), (-h, r_out), (h, r_out), (h, r_in)]
    return lathe(prof, segments, axis, center, name, mat, closed=True)


def rounded(points, radii, seg=5):
    """折れ線ポリゴンの角を丸める。radii は数値または点ごとの配列"""
    pts = [Vector((p[0], p[1])) for p in points]
    n = len(pts)
    rr = [radii] * n if isinstance(radii, (int, float)) else list(radii)
    out = []
    for i in range(n):
        p, a, b = pts[i], pts[i - 1], pts[(i + 1) % n]
        u, v = (a - p), (b - p)
        lu, lv = u.length, v.length
        r = rr[i]
        if r <= 0 or lu < 1e-9 or lv < 1e-9:
            out.append(tuple(p))
            continue
        u, v = u / lu, v / lv
        ang = math.acos(max(-1, min(1, u.dot(v))))
        if ang > math.pi - 1e-3 or ang < 1e-3:
            out.append(tuple(p))
            continue
        d = min(r / math.tan(ang / 2), lu * 0.49, lv * 0.49)
        r = d * math.tan(ang / 2)
        c = p + (u + v).normalized() * (r / math.sin(ang / 2))
        s, e = p + u * d - c, p + v * d - c
        a0, a1 = math.atan2(s.y, s.x), math.atan2(e.y, e.x)
        da = (a1 - a0 + math.pi) % TAU - math.pi
        for k in range(seg + 1):
            t = a0 + da * k / seg
            out.append((c.x + r * math.cos(t), c.y + r * math.sin(t)))
    return out


def plate(outline, thickness, center_y=0.0, name="plate", mat=None, holes=(), plane="XZ", bevel=0.0, seg=2):
    """2D 輪郭(穴つき可)を厚み方向へ押し出したソリッド。
    plane="XZ" は銃の側面形状 (x=前, z=上) を Y 方向に左右対称へ押し出す"""
    from mathutils.geometry import delaunay_2d_cdt
    loops = [list(outline)] + [list(h) for h in holes]
    vs, es, fs = [], [], []
    for lp in loops:
        b = len(vs)
        n = len(lp)
        vs += [Vector((p[0], p[1])) for p in lp]
        es += [(b + i, b + (i + 1) % n) for i in range(n)]
    ov, _oe, of, orig_v, _, _ = delaunay_2d_cdt(vs, es, [], 0, 1e-9)

    def inside(p, poly):
        c = False
        n = len(poly)
        for i in range(n):
            (x1, y1), (x2, y2) = poly[i][:2], poly[(i + 1) % n][:2]
            if (y1 > p[1]) != (y2 > p[1]) and p[0] < (x2 - x1) * (p[1] - y1) / (y2 - y1) + x1:
                c = not c
        return c

    keep = []
    for f in of:
        c = sum((ov[i] for i in f), Vector((0, 0))) / len(f)
        if inside(c, loops[0]) and not any(inside(c, h) for h in loops[1:]):
            keep.append(f)
    h = thickness / 2
    put = {"XZ": lambda p, d: (p[0], center_y + d, p[1]),
           "XY": lambda p, d: (p[0], p[1], center_y + d),
           "YZ": lambda p, d: (center_y + d, p[0], p[1])}[plane]
    bm = bmesh.new()
    lo = [bm.verts.new(put(p, -h)) for p in ov]
    hi = [bm.verts.new(put(p, h)) for p in ov]
    cnt = {}
    for f in keep:
        bm.faces.new([lo[i] for i in f])
        bm.faces.new([hi[i] for i in reversed(f)])
        for i in range(len(f)):
            e = (f[i], f[(i + 1) % len(f)])
            cnt[e] = 1
    for (a, b) in list(cnt):
        if (b, a) not in cnt:
            bm.faces.new((lo[b], lo[a], hi[a], hi[b]))
    for v in [v for v in bm.verts if not v.link_faces]:
        bm.verts.remove(v)
    bmesh.ops.dissolve_limit(bm, angle_limit=0.0005, verts=bm.verts, edges=bm.edges)
    ob = from_bmesh(name, bm, mat)
    return bevel_edges(ob, bevel, seg) if bevel > 0 else ob


def sweep(path, profile, name="sweep", mat=None, up=(0, 0, 1), closed=False, caps=True, scales=None):
    """断面 profile [(横,縦)] を path に沿って掃引する(用心金・手すり・配管など)"""
    P = [Vector(p) for p in path]
    n = len(P)
    bm = bmesh.new()
    rings = []
    ref = Vector(up)
    for i, p in enumerate(P):
        a = P[i - 1] if (i > 0 or closed) else P[i]
        b = P[(i + 1) % n] if (i < n - 1 or closed) else P[i]
        t = (b - a).normalized()
        side = t.cross(ref)
        if side.length < 1e-6:
            side = t.orthogonal()
        side.normalize()
        u = side.cross(t).normalized()
        ref = u if closed is False else ref
        s = scales[i] if scales else 1.0
        rings.append([bm.verts.new(p + side * (q[0] * s) + u * (q[1] * s)) for q in profile])
    m = len(profile)
    for i in range(n if closed else n - 1):
        a, b = rings[i], rings[(i + 1) % n]
        for k in range(m):
            j = (k + 1) % m
            bm.faces.new((a[k], a[j], b[j], b[k]))
    if caps and not closed:
        bm.faces.new(rings[0])
        bm.faces.new(list(reversed(rings[-1])))
    return from_bmesh(name, bm, mat)


def circle(r, seg=12, squash=1.0):
    return [(r * math.cos(TAU * i / seg), r * squash * math.sin(TAU * i / seg)) for i in range(seg)]


def spring(radius, wire, length, coils, center=(0, 0, 0), axis="X", seg=16, wire_seg=6, name="spring", mat=None):
    pts = []
    n = int(coils * seg)
    for i in range(n + 1):
        t = i / n
        pts.append((radius * math.cos(TAU * coils * t), radius * math.sin(TAU * coils * t), (t - 0.5) * length))
    ob = sweep(pts, circle(wire, wire_seg), name, mat)
    ob.data.transform(Matrix.Translation(Vector(center)) @ _axis_matrix(axis))
    ob.data.shade_smooth()
    return ob


def text_solid(text, height, depth, loc=(0, 0, 0), rot=(0, 0, 0), name="text", mat=None, font=None, align="CENTER"):
    """押し出し文字。そのまま刻印のブーリアンにも使える"""
    cu = bpy.data.curves.new(name, "FONT")
    cu.body = text
    cu.size = height * 1.4
    cu.extrude = depth / 2
    cu.align_x = align
    cu.align_y = "CENTER"
    cu.resolution_u = 3
    if font:
        cu.font = bpy.data.fonts.load(font, check_existing=True)
    tmp = link(bpy.data.objects.new(name + "_c", cu))
    dg = bpy.context.evaluated_depsgraph_get()
    me = bpy.data.meshes.new_from_object(tmp.evaluated_get(dg))
    bpy.data.objects.remove(tmp)
    ob = link(bpy.data.objects.new(name, me))
    if mat is not None:
        me.materials.clear()
        me.materials.append(mat)
    return move(ob, loc, rot)


# ---------------------------------------------------------------- 加工
def boolean(target, cutters, op="DIFFERENCE", solver="EXACT", keep=False):
    cutters = cutters if isinstance(cutters, (list, tuple)) else [cutters]
    for c in cutters:
        m = target.modifiers.new("b", "BOOLEAN")
        m.operation = op
        m.solver = solver
        m.object = c
    apply_all(target)
    if not keep:
        for c in cutters:
            me = c.data
            bpy.data.objects.remove(c)
            if me.users == 0:
                bpy.data.meshes.remove(me)
    # ブーリアン後は法線が古い補間値のまま残り、平面に斜めの陰が出る。必ず作り直す
    clean(target, 1e-7)
    if target.data.has_custom_normals:
        select_only([target])
        bpy.ops.mesh.customdata_custom_splitnormals_clear()
    return smooth(target, 35)


def cut(target, *cutters, solver="EXACT"):
    return boolean(target, list(cutters), "DIFFERENCE", solver)


def union(target, *others, solver="EXACT"):
    return boolean(target, list(others), "UNION", solver)


def bevel_edges(ob, width, seg=2, angle=30.0, profile=0.5, harden=True):
    """角度しきい値で面取りし、法線を整える"""
    if width <= 0:
        return ob
    m = ob.modifiers.new("bev", "BEVEL")
    m.width = width
    m.segments = seg
    m.limit_method = "ANGLE"
    m.angle_limit = math.radians(angle)
    m.profile = profile
    m.harden_normals = False
    m.use_clamp_overlap = True
    m.miter_outer = "MITER_ARC"
    apply_all(ob)
    return smooth(ob, 35) if harden else ob


def smooth(ob, angle=35.0, weighted=True):
    """角度で硬軟を分け、面積加重法線を適用"""
    ob.data.shade_smooth()
    ob.data.set_sharp_from_angle(angle=math.radians(angle))
    if weighted:
        m = ob.modifiers.new("wn", "WEIGHTED_NORMAL")
        m.keep_sharp = True
        m.weight = 50
        apply_all(ob)
    return ob


def clean(ob, dist=1e-6):
    bm = bmesh.new()
    bm.from_mesh(ob.data)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=dist)
    bmesh.ops.dissolve_degenerate(bm, edges=bm.edges, dist=dist)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bm.to_mesh(ob.data)
    bm.free()
    ob.data.update()
    return ob


def check_solid(ob):
    """非多様体辺・縮退面の数を返す(0,0 が理想)"""
    bm = bmesh.new()
    bm.from_mesh(ob.data)
    nm = sum(1 for e in bm.edges if not e.is_manifold)
    dg = sum(1 for f in bm.faces if f.calc_area() < 1e-14)
    bm.free()
    return nm, dg


def decimate(ob, ratio):
    m = ob.modifiers.new("dec", "DECIMATE")
    m.ratio = ratio
    m.use_collapse_triangulate = True
    return apply_all(ob)


def bounds(objs):
    pts = [o.matrix_world @ Vector(c) for o in (objs if isinstance(objs, (list, tuple)) else [objs]) for c in o.bound_box]
    lo = Vector((min(p.x for p in pts), min(p.y for p in pts), min(p.z for p in pts)))
    hi = Vector((max(p.x for p in pts), max(p.y for p in pts), max(p.z for p in pts)))
    return lo, hi
