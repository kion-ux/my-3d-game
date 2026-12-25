#!/usr/bin/env bash
# コアの単体テストを差分ビルドして実行する。Unreal は要らない。
#
#   run_core_tests.sh [-m Gun,Nav] [-f] [-c] [-n] [試験名の一部...] [-v] [-l]
#     -m 名前,...  その部品だけ: Core/TW<名前>.cpp と tests/test_<名前(小文字)>*.cpp。他の部品が壊れていても回せる
#     -f           最適化あり・サニタイザーなし(長いシミュレーション用)。既定は ASan + UBSan
#     -c           Core のヘッダーと .cpp の文法と決まり(std:: 禁止など)の検査だけ
#     -n           ビルドだけ
#   環境変数: TW_BUILD=出力先 (既定 Tools/Tests/build), TW_JOBS=並列数 (既定 2), CXX=clang++
#
# tests/test_*.cpp に「// TW_NEEDS: Mover Gun」と書くと、Core/TWMover.cpp などが未作成のあいだは飛ばす。
set -u
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SRC="$(cd "$HERE/../../Source/TideWall" && pwd)"
CXX="${CXX:-clang++}"
JOBS="${TW_JOBS:-2}"
OUT="${TW_BUILD:-$HERE/build}"
MODULES="" FAST=0 RUN=1 SYNTAX=0 ARGS=()
while [ $# -gt 0 ]; do
	case "$1" in
		-m) MODULES="${2:?-m には部品名が要る}"; shift ;;
		-f) FAST=1 ;;
		-n) RUN=0 ;;
		-c) SYNTAX=1; RUN=0 ;;
		-h|--help) sed -n '2,13p' "${BASH_SOURCE[0]}"; exit 0 ;;
		*) ARGS+=("$1") ;;
	esac
	shift
done
mkdir -p "$OUT/gen" || exit 2
OUT="$(cd "$OUT" && pwd)"
# 同じ出力先を 2 つのプロセスが同時に触らないようにする
exec 9>"$OUT/.lock"
flock 9

WARN=(-std=c++20 -Wall -Wextra -Wshadow -Wno-unused-parameter -Werror)
if [ "$FAST" = 1 ]; then
	KIND=fast; OPT=(-O2 -g1); LINK=()
else
	KIND=san; OPT=(-O1 -g1 -fno-omit-frame-pointer -fsanitize=address,undefined -fno-sanitize-recover=all); LINK=(-fsanitize=address,undefined)
fi
INC=(-I"$HERE" -I"$HERE/shim" -I"$SRC" -I"$OUT/gen")

# UnrealHeaderTool の代わりに、参照されている *.generated.h を空で用意する
while IFS= read -r NAME; do
	[ -f "$OUT/gen/$NAME" ] || : > "$OUT/gen/$NAME"
done < <(grep -hoE '"[A-Za-z0-9_]+\.generated\.h"' "$SRC"/Core/*.h | tr -d '"' | sort -u)

shopt -s nullglob
# コアの決まり: std::・例外・RTTI を使わない、取り込みは Core/ と CoreMinimal.h だけ
lint() {
	local BAD=0 F
	for F in "$SRC"/Core/*.h "$SRC"/Core/*.cpp; do
		if sed 's,//.*,,' "$F" | grep -nE '\bstd::|\b(try|catch|throw|dynamic_cast|typeid|printf|rand)\b|^#include +<' | sed "s,^,  $(basename "$F"):," | grep .; then BAD=1; fi
		if grep -nE '^#include +"' "$F" | grep -vE '"(Core/TW[A-Za-z]+\.h|CoreMinimal\.h|TW[A-Za-z]+\.generated\.h)"' | sed "s,^,  $(basename "$F"):," | grep .; then BAD=1; fi
	done
	[ $BAD = 0 ] || echo "コアの決まりに反する行がある (上記)"
	return $BAD
}
if [ "$SYNTAX" = 1 ]; then
	RC=0
	lint || RC=1
	for F in "$SRC"/Core/*.h "$SRC"/Core/*.cpp; do
		# 各ヘッダーが単独でも読めることを確かめる
		printf '#include "Core/%s"\n' "$(basename "$F")" | "$CXX" "${WARN[@]}" -Wimplicit-float-conversion -Wno-implicit-int-float-conversion "${INC[@]}" -x c++ -fsyntax-only - || { echo "NG $(basename "$F")"; RC=1; }
	done
	[ $RC = 0 ] && echo "PASS: 文法検査"
	exit $RC
fi

# --- 対象のファイルを選ぶ
FILES=("$HERE/shim/TWShim/Shim.cpp" "$HERE/test_framework.cpp" "$HERE/world.cpp")
TAG=all
if [ -n "$MODULES" ]; then
	TAG="${MODULES//,/_}"
	for M in ${MODULES//,/ }; do
		LOWER="$(printf %s "$M" | tr '[:upper:]' '[:lower:]')"
		FOUND=0
		for F in "$SRC/Core/TW$M.cpp" "$HERE"/tests/test_"$LOWER"*.cpp; do
			[ -f "$F" ] && FILES+=("$F") && FOUND=1
		done
		[ $FOUND = 1 ] || { echo "部品 $M のファイルがない" >&2; exit 2; }
	done
else
	FILES+=("$SRC"/Core/*.cpp "$HERE"/tests/test_*.cpp)
fi
KEEP=()
for F in "${FILES[@]}"; do
	SKIP=""
	for N in $(sed -n 's,^// *TW_NEEDS: *,,p' "$F" | tr ',\r' '  '); do
		if [ ! -f "$SRC/Core/TW$N.cpp" ]; then
			SKIP="$N"
		elif [[ " ${FILES[*]} ${KEEP[*]-} " != *" $SRC/Core/TW$N.cpp "* ]]; then
			KEEP+=("$SRC/Core/TW$N.cpp")
		fi
	done
	if [ -n "$SKIP" ]; then echo "飛ばす: $(basename "$F") (Core/TW$SKIP.cpp がまだない)"; else KEEP+=("$F"); fi
done

# --- make に任せる。命令行が変わったら全部作り直す
DIR="$OUT/$KIND"
mkdir -p "$DIR/obj"
MK="$DIR/$TAG.mk"
EXE="$DIR/tests_$TAG"
STAMP="$DIR/flags"
FLAGS="$CXX $("$CXX" -dumpversion) ${WARN[*]} ${OPT[*]} ${INC[*]} v1"
[ -f "$STAMP" ] && [ "$(cat "$STAMP")" = "$FLAGS" ] || printf %s "$FLAGS" > "$STAMP"
{
	OBJS=()
	RULES=""
	for F in "${KEEP[@]}"; do
		B="$(basename "$F" .cpp)"
		EXTRA=""
		# 本番のコードには、暗黙の double → float も許さない
		[[ "$F" == "$SRC"/* ]] && EXTRA="-Wimplicit-float-conversion -Wno-implicit-int-float-conversion"
		OBJS+=("$DIR/obj/$B.o")
		RULES+="$DIR/obj/$B.o: $F $STAMP"$'\n\t'"@echo '  CXX $B.cpp'; $CXX ${WARN[*]} $EXTRA ${OPT[*]} ${INC[*]} -MMD -MP -c $F -o \$@"$'\n'
	done
	echo "all: $EXE"
	echo "$EXE: ${OBJS[*]} $MK"
	printf '\t@%s\n' "$CXX ${LINK[*]-} ${OBJS[*]} -o \$@"
	printf '%s' "$RULES"
	echo "-include ${OBJS[*]/%.o/.d}"
} > "$MK.new"
cmp -s "$MK.new" "$MK" && rm "$MK.new" || mv "$MK.new" "$MK"
if ! make -f "$MK" -k -j"$JOBS" --no-print-directory all > "$DIR/$TAG.log" 2>&1; then
	grep -E "error:|warning:|undefined reference|^make.*(Error|エラー)|note: .*declared" "$DIR/$TAG.log" | sort -u | head -60
	echo "FAILED: ビルドできない (全文: $DIR/$TAG.log)"
	exit 1
fi
[ "$RUN" = 1 ] || { echo "PASS: ビルドのみ $EXE"; exit 0; }
flock -u 9
[ -n "$MODULES" ] || lint
export ASAN_OPTIONS="${ASAN_OPTIONS:-detect_leaks=1:strict_init_order=1:detect_stack_use_after_return=1}"
export UBSAN_OPTIONS="${UBSAN_OPTIONS:-print_stacktrace=1}"
"$EXE" ${ARGS[@]+"${ARGS[@]}"}
