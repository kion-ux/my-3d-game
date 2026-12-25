"""バッチ用の入口。

UnrealEditor-Cmd.exe TideWall.uproject -ExecutePythonScript="tw_cli.py" -TWMode=all -unattended
手元の試し運転 (エンジンなし): TW_FAKE=<偽の unreal があるフォルダー> python tw_cli.py --dry-run [all|level|materials|check] [--force]
"""
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
DRY = "--dry-run" in sys.argv
if HERE not in sys.path:
    sys.path.insert(0, HERE)
if DRY:
    sys.path.insert(0, os.environ["TW_FAKE"])

import unreal  # noqa: E402

import tw_setup  # noqa: E402

MODES = ("all", "level", "materials", "check")


def main():
    line = unreal.SystemLibrary.get_command_line()
    found = re.search(r"-TWMode=(\w+)", line, re.IGNORECASE)
    words = [w for w in sys.argv[1:] if w in MODES]
    mode = found[1].lower() if found else words[0] if words else "all"
    force = "--force" in sys.argv or "-twforce" in line.lower()
    unreal.AssetRegistryHelpers.get_asset_registry().wait_for_completion()
    head = tw_setup.run(mode if mode in MODES else "all", force)
    unreal.log(f"[TIDEWALL] {mode}: {head}")
    if DRY:
        unreal.tw_summary()


main()
