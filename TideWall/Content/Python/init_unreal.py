"""エディターが起動時に自動で読む。準備が整うのを待って [ツール] メニューを足し、必要なら構築を勧める"""
import unreal


def _boot():
    state = {"handle": None, "ticks": 0, "busy": False}

    def tick(_delta):
        if state["busy"]:
            return
        state["ticks"] += 1
        if state["ticks"] < 60:                                # 画面と最初のレベルが出るまで待つ
            return
        if unreal.AssetRegistryHelpers.get_asset_registry().is_loading_assets() and state["ticks"] < 20000:
            return
        state["busy"] = True                                   # 進行表示の間も tick は呼ばれるので、先に外す
        unreal.unregister_slate_post_tick_callback(state["handle"])
        import tw_setup
        tw_setup.add_menu()
        tw_setup.run_if_needed()

    state["handle"] = unreal.register_slate_post_tick_callback(tick)


_line = unreal.SystemLibrary.get_command_line().lower()
# クック・バッチ・無人実行では何もしない
if not any(word in _line for word in ("-run=", "-executepythonscript", "-unattended", "-game")) and not unreal.SystemLibrary.is_unattended():
    _boot()
