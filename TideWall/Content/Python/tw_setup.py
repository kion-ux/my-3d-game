"""全体の構築。初回起動の確認ダイアログ、[ツール] メニュー、バッチのすべてがここを通る"""
import contextlib
import hashlib
import os

import unreal

import tw_audio
import tw_check
import tw_common as tw
import tw_input
import tw_level
import tw_materials
import tw_merge
import tw_meshes
import tw_textures

STAMP = os.path.join(tw.SAVED, "build_stamp")
_busy = False


def stamp():
    """元データと構築スクリプトの版。変わっていれば次の起動で作り直しを勧める"""
    h = hashlib.sha1()
    scripts = os.path.dirname(os.path.abspath(tw.__file__))
    for path in [os.path.join(scripts, n) for n in sorted(os.listdir(scripts)) if n.startswith("tw_") and n.endswith(".py")] + [
            p for folder in ("Data", "Textures", "Meshes", "Audio") for p in tw.files(folder, ".json", ".png", ".jpg", ".hdr", ".fbx", ".wav")]:
        h.update(f"{os.path.basename(path)}:{os.path.getsize(path)}".encode())
    return h.hexdigest()


def up_to_date():
    if not tw.EAL.does_asset_exist(tw.MAP) or not os.path.isfile(STAMP):
        return False
    with open(STAMP, encoding="utf-8") as f:
        return f.read().strip() == stamp()


def run(mode="all", force=False):
    """mode: all / level / materials / check。結果の見出し (OK / WARN / ERROR) を返す"""
    global _busy
    if _busy:
        return "BUSY"
    _busy = True
    state = tw.State()
    if mode == "materials" and state.data.get(tw_meshes.NUMBERS) != tw_merge.mark():
        mode = "all"                                             # 色や組が増えて番号の表が変わった。メッシュの UV1 も書き直さないと色が入れ替わる
    if mode == "all":
        with contextlib.suppress(OSError):                      # 途中で落ちたら「未完了」と分かるように、先に消す
            os.remove(STAMP)
    r = tw.begin()
    cancelled = False
    steps = {
        "all": [("textures", lambda: tw_textures.build(state, force)), ("materials", lambda: tw_materials.build(state, force)),
                ("meshes", lambda: tw_meshes.build(state, force)), ("audio", lambda: tw_audio.build(state, force)),
                ("input", tw_input.build), ("level", tw_level.build), ("check", tw_check.build)],
        "level": [("level", tw_level.build)],
        "materials": [("textures", lambda: tw_textures.build(state)), ("materials", lambda: tw_materials.build(state, True)),
                      ("slots", tw_meshes.refresh_materials)],
        "check": [("check", tw_check.build)],
    }[mode]
    try:
        with unreal.ScopedEditorTransaction("TIDEWALL"):
            pass                                                # 直前の編集と混ざらないよう区切る
        for name, action in steps:
            r.info("--- " + name)
            with r.guard(name):
                action()
        if mode != "check":
            tw.EAL.save_directory(tw.GAME, True, True)
    except tw.Cancelled:
        cancelled = True
        r.error("cancelled by the user")
    finally:
        state.save()
        if mode == "all" and not r.errors:
            with open(STAMP, "w", encoding="utf-8") as f:
                f.write(stamp())
        head = r.close()
        _busy = False
    summary(r, head, cancelled)
    return head


def summary(r, head, cancelled):
    if unreal.SystemLibrary.is_unattended():
        return
    if cancelled:
        text = "途中で中止しました。もう一度実行すると、続きから始めます。"
    else:
        text = {"OK": "完了しました。", "WARN": f"完了しました (注意 {len(r.warnings)} 件)。", "ERROR": f"{len(r.errors)} 件の問題がありました。"}[head]
        text += "\n\n" + "\n".join(f"・{line}" for line in (r.errors + r.warnings)[:12])
        if len(r.errors) + len(r.warnings) > 12:
            text += f"\nほか {len(r.errors) + len(r.warnings) - 12} 件"
    text += f"\n\n記録: {r.path}"
    unreal.EditorDialog.show_message("TIDEWALL", text, unreal.AppMsgType.OK, unreal.AppReturnType.OK)


def open_level():
    """起動時の空のマップを開いているときだけ、街へ切り替える"""
    world = unreal.get_editor_subsystem(unreal.UnrealEditorSubsystem).get_editor_world()
    if world is not None and world.get_path_name().startswith("/Engine/Maps/"):
        unreal.get_editor_subsystem(unreal.LevelEditorSubsystem).load_level(tw.MAP)


def run_if_needed():
    if up_to_date():
        open_level()
        return
    first = not tw.EAL.does_asset_exist(tw.MAP)
    if first:
        text = "ゲームの素材とマップをまだ作っていません。今から作りますか?"
    elif not os.path.isfile(STAMP):
        text = "前回の構築が途中で終わったか、問題が残っています。続きから作りますか?"
    else:
        text = "素材が更新されています。変わった分を作り直しますか?"
    text += "\n\n初回は 20〜60 分ほどかかります。途中で止めても、次は続きから始まります。"
    answer = unreal.EditorDialog.show_message("TIDEWALL", text, unreal.AppMsgType.YES_NO, unreal.AppReturnType.YES)
    if answer == unreal.AppReturnType.YES:
        run("all")
    elif not first:
        open_level()


def menu(mode, force=False):
    """[ツール] メニューから。全部の作り直しだけは時間がかかるので確かめる"""
    if force:
        answer = unreal.EditorDialog.show_message("TIDEWALL", "すべての素材を取り込み直します。20〜60 分ほどかかります。よろしいですか?",
                                                  unreal.AppMsgType.YES_NO, unreal.AppReturnType.NO)
        if answer != unreal.AppReturnType.YES:
            return
    run(mode, force)


def add_menu():
    menus = unreal.ToolMenus.get()
    tools = menus.extend_menu("LevelEditor.MainMenu.Tools")
    tools.add_section("TideWall", "TIDEWALL")
    for name, label, tip, call in (
            ("TWAll", "変わった分だけ作り直す", "更新された素材だけを取り込み、レベルを組み直します", "menu('all')"),
            ("TWForce", "すべて作り直す", "素材をすべて取り込み直します", "menu('all', True)"),
            ("TWLevel", "レベルだけ作り直す", "layout.json の通りに置き直します。手で足したものは残ります", "menu('level')"),
            ("TWMaterials", "マテリアルだけ作り直す", "マテリアルを作り直して割り当てます", "menu('materials')"),
            ("TWCheck", "検査", "足りない素材や寸法の違いを一覧にします", "menu('check')")):
        entry = unreal.ToolMenuEntry(name=name, type=unreal.MultiBlockType.MENU_ENTRY)
        entry.set_label(label)
        entry.set_tool_tip(tip)
        entry.set_string_command(unreal.ToolMenuStringCommandType.PYTHON, "", "import tw_setup; tw_setup." + call)
        tools.add_menu_entry("TideWall", entry)
    menus.refresh_all_widgets()
