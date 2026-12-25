"""検査: C++ が名前で読むアセット、寸法、スロット、設定がそろっているかを一覧にする"""
import os
import re

import unreal

import tw_common as tw
import tw_input
import tw_materials
import tw_meshes
import tw_textures


def code_names():
    """Source/ の TEXT("SM_...") などから、実行時に名前で読むアセットを拾う"""
    found = {}
    for base, _, names in os.walk(os.path.join(tw.PROJECT, "Source")):
        for name in names:
            if name.endswith((".cpp", ".h")):
                with open(os.path.join(base, name), encoding="utf-8") as f:
                    for text in re.findall(r'TEXT\("((?:SM|MI|M|S|T)_[A-Za-z0-9_]+)"\)', f.read()):
                        found.setdefault(text, name)
    return found


def missing_code_assets():
    r = tw.report()
    sounds = {re.sub(r"_\d+$", "", tw.stem(p)) for p in tw.files("Audio", ".wav")} | {tw.stem(p) for p in tw.files("Audio", ".wav")}
    for name, where in sorted(code_names().items()):
        if name.startswith("SM_"):
            fine = tw.EAL.does_asset_exist(f"{tw.MESHES}/{name}")
        elif name.startswith("S_") or (name.startswith("M_") and name in sounds):
            fine = name in sounds and any(tw.EAL.does_asset_exist(f"{tw.AUDIO}/{name}{tail}") for tail in ("", "_1"))
        elif name.startswith("T_"):
            fine = tw.EAL.does_asset_exist(f"{tw.TEXTURES}/{name}")
        else:
            fine = tw.EAL.does_asset_exist(f"{tw.MATERIALS}/{name}")
        r.count("assets named in C++")
        if not fine:
            r.warn(f"{where} uses {name}, which does not exist")


def meshes():
    r = tw.report()
    for name, (_, info) in tw_meshes.sources().items():
        mesh = tw_meshes.get(name)
        if mesh is None:
            r.error(f"mesh {name} is not imported")
            continue
        error = tw_meshes.bounds_error(mesh, info)
        if error > tw_meshes.TOLERANCE:
            r.error(f"mesh {name}: size is off by {error:.1f} cm")
        for slot in mesh.get_editor_property("static_materials"):
            if slot.get_editor_property("material_interface") is None:
                r.error(f"mesh {name}: slot {slot.get_editor_property('material_slot_name')} is empty")
        r.count("meshes checked")


def textures():
    r = tw.report()
    for name in tw_textures.sources():
        asset = tw_textures.get(name)
        if asset is None:
            r.error(f"texture {name} is not imported")
            continue
        for key, value in tw_textures.settings(name, tw_textures.kind_of(name)).items():
            if asset.get_editor_property(key) != value:
                r.warn(f"texture {name}: {key} is {asset.get_editor_property(key)}, expected {value}")
        r.count("textures checked")


def materials():
    r = tw.report()
    for name in (*tw_materials.MASTERS, *tw_materials.slots()):
        if tw_materials.get(name) is None:
            r.error(f"material {name} is missing")


def inputs():
    """Python と C++ のキー表が食い違うと、操作の一部が黙って効かなくなる"""
    r = tw.report()
    with open(os.path.join(tw.PROJECT, "Source", "TideWall", "Player", "TWInput.cpp"), encoding="utf-8") as f:
        code = re.findall(r'\{ TEXT\("(IA_\w+)"\), EKeys::(\w+), EInputActionValueType::(\w+) \}', f.read())
    ours = [(name, key, str(kind).split(".")[-1].split(":")[0].strip("<> ").lower()) for name, key, kind in tw_input.ROWS]
    if [c[:2] for c in code] != [o[:2] for o in ours]:
        r.error("the key table in tw_input.py differs from TWInput.cpp")
    for name, _, _ in tw_input.ROWS:
        if not tw.EAL.does_asset_exist(f"{tw.INPUT}/{name}"):
            r.error(f"input action {name} is missing")
    if not tw.EAL.does_asset_exist(tw.INPUT + "/IMC_TideWall"):
        r.error("IMC_TideWall is missing")


def settings():
    """プロジェクト設定が効いているか。違うと実機で影や像が出ない"""
    r = tw.report()
    for name, want in (("r.ForwardShading", 1), ("r.MobileHDR", 0), ("r.Mobile.ShadingPath", 0), ("vr.MobileMultiView", 1), ("r.AllowStaticLighting", 0)):
        have = unreal.SystemLibrary.get_console_variable_int_value(name)
        if have != want:
            r.warn(f"{name} is {have}, expected {want}")


def build():
    r = tw.report()
    for part in (meshes, textures, materials, inputs, missing_code_assets, settings):
        with r.guard("check " + part.__name__):
            part()
    if not tw.EAL.does_asset_exist(tw.MAP):
        r.error("the level L_Hohenwehr does not exist")
