"""UE 向け書き出し: FBX (cm / +X前 / +Z上), 衝突形状, 目録 JSON"""
import json
import math

import bpy  # bpy を先に読み込まないと bmesh が見つからない
import bmesh
from mathutils import Vector

from .geo import apply_all, bounds, link, mesh_obj, select_only, tris
from .paths import DATA, MESH


def ue_loc(p):
    """Blender メートル → UE cm"""
    return [round(p[0] * 100, 4), round(-p[1] * 100, 4), round(p[2] * 100, 4)]


def ue_quat(q):
    """Blender クォータニオン → UE (x, y, z, w)。Y 反転に対応"""
    return [round(-q.x, 6), round(q.y, 6), round(-q.z, 6), round(q.w, 6)]


def ucx_box(target, size, center=(0, 0, 0), rot_z=0.0, idx=0):
    """UCX 箱コリジョン"""
    x, y, z = (s / 2 for s in size)
    c, s = math.cos(rot_z), math.sin(rot_z)
    v = []
    for zz in (-z, z):
        for a, b in ((-x, -y), (x, -y), (x, y), (-x, y)):
            v.append((center[0] + a * c - b * s, center[1] + a * s + b * c, center[2] + zz))
    f = [(0, 3, 2, 1), (4, 5, 6, 7), (0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7)]
    return mesh_obj(f"UCX_{target}_{idx:02d}", v, f)


def ucx_hull(target, points, idx=0):
    """点群の凸包コリジョン"""
    bm = bmesh.new()
    for p in points:
        bm.verts.new(p)
    r = bmesh.ops.convex_hull(bm, input=bm.verts)
    for v in [e for e in r["geom_interior"] if isinstance(e, bmesh.types.BMVert)]:
        bm.verts.remove(v)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    me = bpy.data.meshes.new(f"UCX_{target}_{idx:02d}")
    bm.to_mesh(me)
    bm.free()
    return link(bpy.data.objects.new(me.name, me))


def export_fbx(ob, name=None, collisions=(), sub="", manifest=True, extra=None):
    """1 メッシュ = 1 FBX。ob の原点がそのまま UE のピボットになる(位置・回転は書き出さない)。
    collisions には ucx_box / ucx_hull の結果(ob と同じ原点基準)を渡す"""
    name = name or ob.name
    if ob.modifiers:
        apply_all(ob)
    keep = (ob.location.copy(), ob.rotation_euler.copy(), ob.scale.copy(), ob.name)
    ob.location, ob.rotation_euler, ob.scale = (0, 0, 0), (0, 0, 0), (1, 1, 1)
    ob.name = ob.data.name = name
    for i, c in enumerate(collisions):
        c.name = c.data.name = f"UCX_{name}_{i:02d}"
    bpy.context.view_layer.update()
    d = MESH / sub
    d.mkdir(parents=True, exist_ok=True)
    f = d / f"{name}.fbx"
    select_only([ob, *collisions], ob)
    bpy.ops.export_scene.fbx(
        filepath=str(f), use_selection=True, object_types={"MESH"}, global_scale=1.0, apply_unit_scale=True,
        apply_scale_options="FBX_SCALE_NONE", axis_forward="-Z", axis_up="Y", bake_space_transform=False,
        use_mesh_modifiers=False, mesh_smooth_type="FACE", use_tspace=False, use_triangles=True,
        colors_type="LINEAR", prioritize_active_color=True, use_custom_props=False, bake_anim=False,
        path_mode="STRIP", embed_textures=False, add_leaf_bones=False)
    lo, hi = bounds(ob)
    info = {
        "name": name, "file": str(f.relative_to(MESH)), "tris": tris(ob), "verts": len(ob.data.vertices),
        "slots": [m.name if m else "None" for m in ob.data.materials],
        "size_cm": [round((hi[i] - lo[i]) * 100, 2) for i in range(3)],
        "min_cm": [round(v, 2) for v in ue_loc((lo.x, hi.y, lo.z))],
        "max_cm": [round(v, 2) for v in ue_loc((hi.x, lo.y, hi.z))],
        "collisions": len(collisions), "vcol": "Col" in ob.data.color_attributes, "uv": len(ob.data.uv_layers),
    }
    if extra:
        info.update(extra)
    ob.location, ob.rotation_euler, ob.scale = keep[0], keep[1], keep[2]
    ob.name = keep[3]
    bpy.context.view_layer.update()
    if manifest:
        add_manifest(info)
    return info


def add_manifest(info):
    """メッシュごとに 1 ファイルの目録を書く(並行実行でも衝突しない)"""
    d = DATA / "manifest"
    d.mkdir(parents=True, exist_ok=True)
    (d / f"{info['name']}.json").write_text(json.dumps(info, ensure_ascii=False, indent=1), encoding="utf-8")


def write_json(name, obj):
    p = DATA / name
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps(obj, ensure_ascii=False, indent=1), encoding="utf-8")
    return p


def reimport_check(name, sub=""):
    """書き出した FBX を読み直し、寸法・UV・材質名・衝突の有無を確かめる"""
    before = set(bpy.data.objects)
    bpy.ops.import_scene.fbx(filepath=str(MESH / sub / f"{name}.fbx"))
    new = [o for o in bpy.data.objects if o not in before]
    r = []
    for o in new:
        lo, hi = bounds(o)
        r.append({"name": o.name, "size_m": [round(hi[i] - lo[i], 4) for i in range(3)], "uv": len(o.data.uv_layers),
                  "slots": [m.name for m in o.data.materials if m], "vcol": [c.name for c in o.data.color_attributes]})
    for o in new:
        bpy.data.objects.remove(o)
    return r
