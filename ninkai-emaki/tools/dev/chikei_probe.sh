#!/bin/bash
# 専用サーバーで本物のチャンクを作り、地形を数字にする。
#   tools/dev/chikei_probe.sh 台本.txt 出力先 [--seed 数] [--type ninkai:shinobi_no_kuni|minecraft:normal] [--timeout 秒] [--keep 世界の写し先] [--load 前の世界] [--landmarks true|false] [--bare]
# --load は前に作った世界の続き、--landmarks はふつうの世界の一本杉と立岩、--bare は飾りの登録そのものを外す（元の土地と比べる用）。
# 台本: time x z 半径 / land x z 半径 [絵の名前] / near / towns 半径 （中身は src/dev の dev/world/ChikeiProbe.java）
source "$(dirname "$0")/env.sh"
SCRIPT="$(realpath "$1")"; mkdir -p "$2"; OUT="$(realpath "$2")"; shift 2
SEED=1; TYPE=ninkai:shinobi_no_kuni; TIMEOUT=900; KEEP=; LOAD=; MARKS=true; BARE=
while [ $# -gt 0 ]; do case "$1" in --seed) SEED=$2; shift 2;; --type) TYPE=$2; shift 2;; --timeout) TIMEOUT=$2; shift 2;; --keep) KEEP=$2; shift 2;; --load) LOAD=$2; shift 2;; --landmarks) MARKS=$2; shift 2;; --bare) BARE=1; shift;; *) echo "unknown option $1"; exit 2;; esac; done
nk_slot chikei 2
GD="${NK_ROOT:?}/run/chikei${NK_SLOT:?}"; rm -rf "${GD:?}/world" "${GD:?}/snap" "${GD:?}/crash-reports"; mkdir -p "$GD/snap/main"; cd "$GD" || exit 2
cp -a "$NK_OUT/main/classes" "$NK_OUT/main/resources" snap/main/; cp -a "$NK_OUT/harness" snap/
echo "eula=true" > eula.txt
[ -n "$LOAD" ] && cp -a "$LOAD" world
mkdir -p config/ninkai; printf 'landmarks = %s\n' "$MARKS" > config/ninkai/world-common.toml
[ -n "$BARE" ] && rm -f "${GD:?}/snap/main/resources/data/ninkai/neoforge/biome_modifier/kazari.json"
cat > server.properties <<O
level-seed=$SEED
level-type=${TYPE//:/\\:}
online-mode=false
server-ip=127.0.0.1
server-port=$((27700 + NK_SLOT))
max-tick-time=-1
view-distance=3
simulation-distance=3
spawn-monsters=false
spawn-animals=false
O
LIBS="$(echo "$NK_CP" | tr ':' '\n' | grep -v 'ninkai-emaki/build/\(classes\|resources\)' | paste -sd:)"
timeout -k 5 "$TIMEOUT" "$JAVA_HOME/bin/java" -Xmx2600m -XX:+UseSerialGC -Dmax.bg.threads=1 -cp "$LIBS" "@$NK_MODDEV/serverRunVmArgs.txt" \
  "-Dfml.modFolders=ninkai%%$GD/snap/main/classes:ninkai%%$GD/snap/main/resources:ninkai_dev%%$GD/snap/harness" \
  "-Dninkai.chikei=$SCRIPT" "-Dninkai.out=$OUT" ${NK_JVM:-} \
  net.neoforged.devlaunch.Main "@$NK_MODDEV/serverRunProgramArgs.txt" > "$OUT/server.log" 2>&1
RC=$?
grep -E "\[CHIKEI\]" "$OUT/server.log" | sed 's/^.*\[CHIKEI\] //'
[ -n "$KEEP" ] && { mkdir -p "$KEEP"; cp -a "${GD:?}/world/." "$KEEP/"; }
[ -d crash-reports ] && for f in crash-reports/*; do [ -f "$f" ] && { echo "CRASH: $f"; head -40 "$f"; }; done
grep -E "(ERROR|FATAL)\]" "$OUT/server.log" | cut -c1-220 | sort | uniq -c | head -12
grep -n -E "Exception|Caused by" "$OUT/server.log" | grep -v -i "yggdrasil\|UnknownHost\|mojang" | cut -c1-220 | head -12
echo "[probe] seed=$SEED type=$TYPE exit=$RC"
