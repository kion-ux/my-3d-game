#!/usr/bin/env bash
# 街の道を、本番の移動コード (FTWMover) を使うボットで確かめる。Unreal は要らない。bpy と numpy の入った Python と clang++ が要る。
#
#   prove.sh          配置を作り、全部の道を試し、塔ごとの道筋を出す
#   prove.sh -t       その前に、乗れないフックの点を動かす・足す・消す (Tools/Blender/gen_city_hooks.json を書き換える)
#   prove.sh -w       最後に、確かめた道だけを使って配置 (layout.json と地面の FBX) を書き出す
#   1 本だけ見る:     cd 出力先; ./bot legs.txt -t hook 212 245
#   環境変数: PYTHON=python3, CXX=clang++, TW_JOBS=2, TW_BUILD=出力先 (既定 Saved/LevelTest)
set -euo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$HERE/../../.." && pwd)"
TESTS="$ROOT/Tools/Tests" SRC="$ROOT/Source/TideWall" CITY="$ROOT/Tools/Blender/gen_city.py"
PYTHON="${PYTHON:-python3}" CXX="${CXX:-clang++}" JOBS="${TW_JOBS:-2}" OUT="${TW_BUILD:-$ROOT/Saved/LevelTest}"
TUNE=0 WRITE=0
for A in "$@"; do
	case "$A" in
		-t) TUNE=1 ;;
		-w) WRITE=1 ;;
		*) sed -n '2,8p' "${BASH_SOURCE[0]}"; exit 2 ;;
	esac
done
mkdir -p "$OUT/gen"
cd "$OUT"
export PYTHONDONTWRITEBYTECODE=1
# UnrealHeaderTool の代わりに空の *.generated.h を置く
for N in $(grep -hoE '"[A-Za-z0-9_]+\.generated\.h"' "$SRC"/Core/*.h | tr -d '"' | sort -u); do : > "gen/$N"; done
"$CXX" -std=c++20 -O2 -I"$TESTS" -I"$TESTS/shim" -I"$SRC" -Igen "$HERE/bot.cpp" "$TESTS/shim/TWShim/Shim.cpp" "$TESTS/world.cpp" "$SRC/Core/TWMover.cpp" -o bot

fly() {
	"$PYTHON" "$HERE/export_bot.py" legs.txt
	local PIDS=() I
	for ((I = 0; I < JOBS; I++)); do ./bot legs.txt "$I" "$JOBS" > "part$I.txt" & PIDS+=($!); done
	for I in "${PIDS[@]}"; do wait "$I"; done
	for ((I = 0; I < JOBS; I++)); do cat "part$I.txt"; done > result.txt
	rm -f part*.txt
}
fly
if [ "$TUNE" = 1 ]; then
	"$PYTHON" "$HERE/tune_hooks.py" legs.txt result.txt ./bot | tee tune.log | tail -1
	rm -f tune.txt
	fly
fi
if [ "$WRITE" = 1 ]; then "$PYTHON" "$CITY" --proven result.txt > city.log; else "$PYTHON" "$CITY" --dry --proven result.txt > city.log; fi
grep -E "route|spawn|zip |overlaps|floating|solids|wrong ground|jump links" city.log || true
# 技ごとの成功率。フックは 8 割、敵の道は全部が合格の線
awk '{ n[$2]++; if ($1 == "OK") k[$2]++ }
	END { for (h in n) printf "%-6s %5d / %5d  %5.1f %%\n", h, k[h], n[h], 100 * k[h] / n[h]
	      bad = k["hook"] < .8 * n["hook"] || k["lane"] < n["lane"]; print bad ? "FAILED" : "PASS"; exit bad }' result.txt
