"""静的メッシュの取り込み: 寸法の照合、マテリアル、LOD、衝突 (SourceAssets/Meshes -> /Game/TideWall/Meshes)"""
import os

import unreal

import tw_common as tw
import tw_materials

RULES = 2                      # 設定を変えたら上げる。全メッシュを取り込み直す
TOLERANCE = 0.8                # cm

# (三角形の割合, 画面に占める大きさ)。先頭が最も細かい
LODS = {
    "building": ((1.0, 1.0), (0.45, 0.45), (0.18, 0.20), (0.06, 0.08)),
    "prop": ((1.0, 1.0), (0.45, 0.30), (0.15, 0.10)),
    "gimmick": ((1.0, 1.0), (0.50, 0.35), (0.20, 0.12)),
    "enemy": ((1.0, 1.0), (0.50, 0.35), (0.20, 0.12)),
    "boss": ((1.0, 1.0), (0.60, 0.25), (0.30, 0.10)),      # 手すりやトラスが細いので控えめに減らす
    "hero": ((1.0, 1.0), (0.40, 0.15)),
    "ground": ((1.0, 1.0), (0.50, 0.40)),
    "helper": (),
}
# 水路と井戸の水は静か。頂点色 B を泡に使わせない
SWAP = {("SM_Aqueduct_Bay", "MI_Water"): "MI_Water_Still", ("SM_Aqueduct_End", "MI_Water"): "MI_Water_Still", ("SM_Well", "MI_Water"): "MI_Water_Still"}

_kit = None


def kit():
    """{メッシュ名: 材質・金具・足場などの遊びの情報}。分類 kind を足して返す"""
    global _kit
    if _kit is None:
        _kit = {}
        kinds = {"gen_houses": "building", "gen_landmarks": "building", "gen_weir": "building", "gen_props": "prop",
                 "gen_gimmicks": "gimmick", "gen_enemies": "enemy", "gen_boss": "boss"}
        for path in tw.files("Data/kit", ".json"):
            kind = kinds.get(tw.stem(path), "building")
            for name, data in tw.read_json("Data", "kit", os.path.basename(path)).items():
                _kit[name] = {**data, "kind": "ground" if name.startswith("SM_Ground") else "helper" if data.get("helper") else kind}
    return _kit


def kind_of(name):
    if name.startswith("SM_Ground"):
        return "ground"
    return kit().get(name, {}).get("kind", "hero")


def manifest(name):
    return tw.read_json("Data", "manifest", name + ".json")


# ---------------------------------------------------------------- 取り込み
def options(info, variant):
    """従来の FBX 取り込み器の設定。variant = (単位変換, 前を X へ)"""
    ui = unreal.FbxImportUI()
    static = unreal.FBXImportType.FBXIT_STATIC_MESH
    tw.props(ui, automated_import_should_detect_type=False, mesh_type_to_import=static, original_import_type=static, import_mesh=True,
             import_as_skeletal=False, import_animations=False, import_materials=False, import_textures=False, create_physics_asset=False)
    data = ui.get_editor_property("static_mesh_import_data")
    paint = unreal.VertexColorImportOption
    tw.props(data, combine_meshes=True, transform_vertex_to_absolute=True, convert_scene=True, convert_scene_unit=variant[0],
             force_front_x_axis=variant[1], import_uniform_scale=1.0, auto_generate_collision=False, one_convex_hull_per_ucx=True,
             generate_lightmap_u_vs=False, remove_degenerates=True, build_nanite=False, build_reversed_index_buffer=False,
             reorder_material_to_fbx_order=True, normal_import_method=unreal.FBXNormalImportMethod.FBXNIM_IMPORT_NORMALS,
             normal_generation_method=unreal.FBXNormalGenerationMethod.MIKK_T_SPACE, compute_weighted_normals=False,
             vertex_color_import_option=paint.REPLACE if info["vcol"] else paint.OVERRIDE)
    if not info["vcol"]:
        # 頂点色が無いと白 = 汚れと苔が最大になる。遮蔽なし・汚れなしの色で埋める
        tw.sp(data, unreal.Color(r=255, g=0, b=0, a=128), "vertex_override_color")
    return ui


def bounds_error(mesh, info):
    box = mesh.get_bounding_box()
    got = [box.min.x, box.min.y, box.min.z, box.max.x, box.max.y, box.max.z]
    return max(abs(a - b) for a, b in zip(got, [*info["min_cm"], *info["max_cm"]]))


def skew(info):
    """向きや左右の取り違えを見分けやすい形ほど大きい"""
    lo, hi, size = info["min_cm"], info["max_cm"], info["size_cm"]
    return min(abs(lo[0] + hi[0]), abs(lo[1] + hi[1])) + 0.2 * abs(size[0] - size[1])


def calibrate(table):
    """左右も前後も非対称なメッシュを 1 つ試し、寸法が目録と一致する設定を選ぶ"""
    r = tw.report()
    name = max((n for n in table if max(table[n][1]["size_cm"]) < 6000), key=lambda n: skew(table[n][1]))
    path, info = table[name]
    best = None
    for variant in ((False, False), (True, False), (False, True), (True, True)):
        mesh = tw.import_files([(path, tw.MESHES, name)], lambda v=variant: options(info, v)).get(name)
        if not isinstance(mesh, unreal.StaticMesh):
            continue
        error = bounds_error(mesh, info)
        r.info(f"FBX test {name} unit={variant[0]} front_x={variant[1]}: bounds differ by {error:.2f} cm")
        if best is None or error < best[0]:
            best = (error, variant)
        if error <= TOLERANCE:
            break
    if best is None:
        raise RuntimeError("the FBX test import produced no static mesh")
    if best[0] > TOLERANCE:
        r.error(f"no FBX setting reproduces the size of {name} (best {best[0]:.1f} cm off): meshes will have a wrong size or direction")
    return best[1]


def sources():
    """{名前: (ファイル, 目録)}。下のフォルダーも探す"""
    table = {}
    for path in tw.files("Meshes", ".fbx"):
        name = tw.stem(path)
        info = manifest(name)
        if info is None:
            tw.report().error(f"{name}.fbx has no manifest")
        elif name in table:
            tw.report().error(f"{name}.fbx exists twice")
        else:
            table[name] = (path, info)
    return table


def finish(mesh, name, info):
    """取り込んだ後の設定。保存まで行う"""
    r = tw.report()
    sm = unreal.get_editor_subsystem(unreal.StaticMeshEditorSubsystem)
    kind = kind_of(name)
    assign(mesh, name)

    error = bounds_error(mesh, info)
    if error > TOLERANCE:
        r.error(f"{name}: bounds differ from the manifest by {error:.2f} cm")

    build = sm.get_lod_build_settings(mesh, 0)
    want = dict(recompute_normals=False, recompute_tangents=True, use_mikk_t_space=True, generate_lightmap_u_vs=False)
    if any(build.get_editor_property(k) != v for k, v in want.items()):
        tw.props(build, **want)
        sm.set_lod_build_settings(mesh, 0, build)
    nanite = sm.get_nanite_settings(mesh)
    if nanite.get_editor_property("enabled"):
        tw.sp(nanite, False, "enabled")
        sm.set_nanite_settings(mesh, nanite)

    steps = LODS[kind] if info["tris"] > 1200 else ()
    if steps:
        plan = unreal.StaticMeshReductionOptions()
        rows = []
        for share, screen in steps:
            row = unreal.StaticMeshReductionSettings()
            tw.props(row, percent_triangles=share, screen_size=screen)
            rows.append(row)
        tw.props(plan, auto_compute_lod_screen_size=False, reduction_settings=rows)
        if sm.set_lods(mesh, plan) < len(steps):
            r.warn(f"{name}: only {mesh.get_num_lods()} of {len(steps)} LODs were made")

    hulls = sm.get_convex_collision_count(mesh) + sm.get_simple_collision_count(mesh)
    if info["collisions"] and hulls < info["collisions"]:
        r.warn(f"{name}: {hulls} of {info['collisions']} collision hulls arrived")
    if not hulls and kind == "ground":
        sm.set_collision_complexity(mesh, unreal.CollisionTraceFlag.CTF_USE_COMPLEX_AS_SIMPLE)
    elif not hulls and kind == "hero" and not name.startswith(("SM_Hand_", "SM_LG2_", "SM_Hook_", "SM_Rig_")):
        sm.add_simple_collisions(mesh, unreal.ScriptCollisionShapeType.BOX)     # 落とした銃や弾倉が床で止まるように
    tw.save(mesh)
    r.count("meshes imported")


def assign(mesh, name):
    """スロット名と同じ名前のインスタンスを割り当てる"""
    for index, slot in enumerate(mesh.get_editor_property("static_materials")):
        want = str(slot.get_editor_property("material_slot_name"))
        # Blender が重複名に付ける番号を外す
        head, _, tail = want.replace(".", "_").rpartition("_")
        if len(tail) == 3 and tail.isdigit():
            want = head
        look = tw_materials.get(SWAP.get((name, want), want))
        if look is None:
            tw.report().warn(f"{name}: no material for slot {want}")
        else:
            mesh.set_material(index, look)


def build(state, force=False):
    r = tw.report()
    table = sources()
    todo = {}
    for name, (path, info) in table.items():
        mark = tw.signature(path, RULES, kind_of(name), info["slots"])
        if force or not state.fresh(f"{tw.MESHES}/{name}", mark):
            todo[name] = mark
        else:
            r.count("meshes kept")
    if not todo:
        return
    tw.cvar("Interchange.FeatureFlags.Import.FBX 0")
    variant = calibrate(table)
    names = list(todo)
    with tw.progress(len(names), "メッシュ") as step:
        for first in range(0, len(names), 12):
            part = names[first:first + 12]
            step(f"{first + len(part)}/{len(names)} {part[0]}", len(part))
            with r.guard("meshes " + part[0]):
                got = {}
                for name in part:
                    # 頂点色の有無で設定が変わるので 1 件ずつ渡す
                    path, info = table[name]
                    got.update(tw.import_files([(path, tw.MESHES, name)], lambda i=info: options(i, variant)))
                for name, mesh in got.items():
                    with r.guard(name):
                        if not isinstance(mesh, unreal.StaticMesh):
                            raise RuntimeError(f"imported as {type(mesh).__name__}")
                        finish(mesh, name, table[name][1])
                        state.done(f"{tw.MESHES}/{name}", todo[name])
            state.save()
            unreal.SystemLibrary.collect_garbage()


def refresh_materials():
    """マテリアルだけ作り直したときに、割り当てを確かめ直す"""
    for name in sources():
        mesh = get(name)
        if mesh is not None:
            assign(mesh, name)
            tw.EAL.save_loaded_asset(mesh, True)


def get(name):
    mesh = tw.load(f"{tw.MESHES}/{name}")
    return mesh if isinstance(mesh, unreal.StaticMesh) else None
