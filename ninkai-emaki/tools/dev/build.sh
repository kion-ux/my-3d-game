#!/bin/bash
# 全体を javac で直接ビルドする（Gradle より速く、ワークツリーごとに独立）。
#   tools/dev/build.sh            全体ビルド（main + 開発ハーネス + リソース）
#   tools/dev/build.sh --res      リソースだけ更新（テクスチャ/モデル/JSON/音を変えただけの時）
#   tools/dev/build.sh --check X  X以下の .java だけ型検査（出力なし・高速）。他人の壊れたファイルの影響を受けない
set -e
source "$(dirname "$0")/env.sh"
LIBS="$(echo "$NK_CP" | tr ':' '\n' | grep -v 'ninkai-emaki/build/\(classes\|resources\)' | paste -sd:)"
JAVAC=(python3 "$NK_ROOT/tools/dev/javac.py") # 常駐コンパイラ。NK_JAVACD=0 なら普通の javac
JAVAC_OPTS=(-encoding UTF-8 --release 21 -proc:none -nowarn -Xlint:none -Xmaxerrs 60 -g -J-Xmx1200m)

if [ "$1" = "--check" ]; then
  shift
  FILES=$(for p in "$@"; do if [ -d "$p" ]; then find "$p" -name '*.java'; else echo "$p"; fi; done)
  T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
  nk_slot javac 3
  "${JAVAC[@]}" "${JAVAC_OPTS[@]}" -implicit:none -cp "$LIBS" -sourcepath "$NK_ROOT/src/main/java" -d "$T" $FILES 2>&1 | grep -v '^Note:' | head -${NK_LINES:-80}
  exit ${PIPESTATUS[0]}
fi

mkdir -p "$NK_OUT/main/classes" "$NK_OUT/main/resources" "$NK_OUT/harness"
: > "$NK_OUT/.busy"; trap 'rm -f "$NK_OUT/.busy"' EXIT # 撮影側が作りかけを写し取らないための目印
python3 "$NK_ROOT/tools/dev/mirror.py" "$NK_ROOT/src/main/resources" "$NK_OUT/main/resources" assets/ninkai/lang assets/ninkai/sounds.json META-INF/neoforge.mods.toml
python3 "$NK_ROOT/tools/data/build_master.py" > "$NK_OUT/master.log" || { cat "$NK_OUT/master.log"; exit 1; } # 術の一覧(json, docs/JUTSU.md)は設計書 tools/data/*.py から毎回作る
python3 "$NK_ROOT/tools/dev/gen.py" "$NK_ROOT" "$NK_OUT/main/resources"
[ "$1" = "--res" ] && { echo "[build] resources ok"; exit 0; }

nk_slot javac 3
STAGE="$NK_OUT/main/classes.new"; rm -rf "$STAGE"; mkdir -p "$STAGE"
find "$NK_ROOT/src/main/java" -name '*.java' > "$NK_OUT/main.lst"
if ! "${JAVAC[@]}" "${JAVAC_OPTS[@]}" -cp "$LIBS" -d "$STAGE" @"$NK_OUT/main.lst" > "$NK_OUT/javac.log" 2>&1; then
  grep -v '^Note:' "$NK_OUT/javac.log" | head -${NK_LINES:-80}; echo "[build] FAILED (全文: $NK_OUT/javac.log)"; exit 1
fi
rm -rf "$NK_OUT/main/classes"; mv "$STAGE" "$NK_OUT/main/classes"
HS="$NK_OUT/harness.new"; rm -rf "$HS"; mkdir -p "$HS"
find "$NK_ROOT/src/dev/java" -name '*.java' > "$NK_OUT/dev.lst"
"${JAVAC[@]}" "${JAVAC_OPTS[@]}" -cp "$NK_OUT/main/classes:$LIBS" -d "$HS" @"$NK_OUT/dev.lst" 2>&1 | grep -v '^Note:' | head -40
[ ${PIPESTATUS[0]} -eq 0 ] || { echo "[build] harness FAILED"; exit 1; }
cp -r "$NK_ROOT/src/dev/resources/." "$HS/"
rm -rf "$NK_OUT/harness"; mv "$HS" "$NK_OUT/harness"
echo "[build] ok: $(wc -l < "$NK_OUT/main.lst") files"
