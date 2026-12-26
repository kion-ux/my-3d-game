"""UV 展開: タイリング用の実寸投影と、固有テクスチャ用アトラス"""
import math

import bpy
import numpy as np

from .geo import select_only


def _uv_layer(ob, name="UVMap"):
    me = ob.data
    lay = me.uv_layers.get(name) or (me.uv_layers[0] if me.uv_layers else me.uv_layers.new(name=name))
    me.uv_layers.active = lay
    return lay


def uv_box(ob, tile=1.0, offset=(0.0, 0.0), along=None, faces=None):
    """面の向きごとに実寸で平面投影する。tile = テクスチャ1枚が覆うメートル。
    along="X"/"Y"/"Z" を与えると U をその軸へ揃える(木目を梁の長手方向へ通す)"""
    me = ob.data
    lay = _uv_layer(ob)
    co = np.empty(len(me.vertices) * 3)
    me.vertices.foreach_get("co", co)
    co = co.reshape(-1, 3)
    uv = np.empty(len(me.loops) * 2)
    lay.uv.foreach_get("vector", uv)
    uv = uv.reshape(-1, 2)
    ax = {"X": 0, "Y": 1, "Z": 2}.get(along)
    pick = set(faces) if faces is not None else None
    for p in me.polygons:
        if pick is not None and p.index not in pick:
            continue
        n = p.normal
        k = int(np.argmax(np.abs(n)))
        if ax is None:
            u, v = [(1, 2), (0, 2), (0, 1)][k]
        else:
            rest = [a for a in range(3) if a != ax]
            u = ax
            v = rest[0] if k == rest[1] else rest[1]
            if k == ax:                      # 木口
                u, v = rest
        sgn = 1.0 if (k == 1 and n[1] < 0) or (k == 0 and n[0] > 0) or k == 2 else -1.0
        for li in p.loop_indices:
            c = co[me.loops[li].vertex_index]
            uv[li, 0] = sgn * c[u] / tile + offset[0]
            uv[li, 1] = c[v] / tile + offset[1]
    lay.uv.foreach_set("vector", uv.ravel())
    me.update()
    return ob


def uv_atlas(objs, margin=0.004, angle=66.0, weights=None):
    """複数オブジェクトを 1 枚のアトラスへ重なりなく展開する。
    weights={オブジェクト名: 倍率} で見せ場の解像度を上げられる"""
    objs = objs if isinstance(objs, (list, tuple)) else [objs]
    for o in objs:
        _uv_layer(o)
    select_only(objs)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.smart_project(angle_limit=math.radians(angle), island_margin=margin, area_weight=0.0,
                             correct_aspect=True, scale_to_bounds=False)
    bpy.ops.uv.select_all(action="SELECT")
    bpy.ops.uv.average_islands_scale()
    bpy.ops.object.mode_set(mode="OBJECT")
    if weights:
        for o in objs:
            w = weights.get(o.name, 1.0)
            if w != 1.0:
                lay = o.data.uv_layers.active
                a = np.empty(len(o.data.loops) * 2)
                lay.uv.foreach_get("vector", a)
                lay.uv.foreach_set("vector", a * w)
    select_only(objs)
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.select_all(action="SELECT")
    bpy.ops.uv.pack_islands(rotate=True, margin=margin, shape_method="CONCAVE")
    bpy.ops.object.mode_set(mode="OBJECT")
    return objs


def texel_density(objs, size):
    """アトラスの平均解像度 (px/cm)"""
    a3 = a2 = 0.0
    for o in (objs if isinstance(objs, (list, tuple)) else [objs]):
        me = o.data
        lay = me.uv_layers.active.uv
        me.calc_loop_triangles()
        for t in me.loop_triangles:
            a3 += t.area
            p = [lay[i].vector for i in t.loops]
            a2 += abs((p[1].x - p[0].x) * (p[2].y - p[0].y) - (p[2].x - p[0].x) * (p[1].y - p[0].y)) / 2
    return math.sqrt(a2 / max(a3, 1e-12)) * size / 100.0


def fix_dead_uv(ob, tile, skip=("Glass", "MI_Lantern", "Glow", "Water")):
    """UV が線や点に潰れた面 (棟瓦の小口・梁の木口) を箱投影で張り直す。形も頂点の並びも変えない。
    潰れたままだと UE が接線を作れず、法線マップが黒い筋になる。tile(材質名) = 模様 1 枚の実寸 (m)"""
    from mathutils import Vector
    me = ob.data
    uv = me.uv_layers[0].uv
    names = [m.name for m in me.materials]
    n, area = 0, 0.0
    for p in me.polygons:
        nm = names[p.material_index]
        if p.area < 1e-7 or any(k in nm for k in skip):
            continue
        li = list(p.loop_indices)
        q = [uv[i].vector.copy() for i in li]
        a = sum(abs((q[i] - q[0]).cross(q[i + 1] - q[0])) / 2 for i in range(1, len(q) - 1))
        t = tile(nm)
        if a * t * t * 400 > p.area:
            continue
        ax = max(range(3), key=lambda k: abs(p.normal[k]))
        u, v = ((1, 2), (0, 2), (0, 1))[ax]
        k = .12 / t if "Roof" in nm else 1 / t                  # 瓦は 1 枚の模様の内側に収める
        o = sum(q, Vector((0, 0))) / len(q)
        for i in li:
            c = me.vertices[me.loops[i].vertex_index].co - p.center
            uv[i].vector = (o.x + c[u] * k, o.y + c[v] * k)
        n += 1
        area += p.area
    return n, round(area, 2)
