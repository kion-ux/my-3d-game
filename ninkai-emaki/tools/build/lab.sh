#!/bin/bash
# 画面なしの専用サーバーで集落を実際の地形に建て、区画を書き出す(実機の枠を使わない。描画は lab.py)。
#   tools/build/lab.sh 台本.txt 出力先 [--seed 数] [--type minecraft:normal|minecraft:flat] [--timeout 秒]
# 台本: place ninkai:homura 0 0 名前 [半径] / locate ninkai:homura 名前 [半径]
source "$(dirname "$0")/../dev/env.sh"
SCRIPT="$(realpath "$1")"; mkdir -p "$2"; OUT="$(realpath "$2")"; shift 2
SEED=1; TYPE=minecraft:normal; TIMEOUT=600
while [ $# -gt 0 ]; do case "$1" in --seed) SEED=$2; shift 2;; --type) TYPE=$2; shift 2;; --timeout) TIMEOUT=$2; shift 2;; *) echo "unknown option $1"; exit 2;; esac; done
nk_slot lab 1
GD="$NK_ROOT/run/lab"; rm -rf "$GD/world" "$GD/crash-reports"; mkdir -p "$GD/snap/main"; cd "$GD" || exit 2
rm -rf snap; mkdir -p snap/main; cp -a "$NK_OUT/main/classes" "$NK_OUT/main/resources" snap/main/; cp -a "$NK_OUT/harness" snap/
echo "eula=true" > eula.txt
cat > server.properties <<O
level-seed=$SEED
level-type=${TYPE//:/\\:}
online-mode=false
server-port=$((25600 + RANDOM % 2000))
max-tick-time=-1
spawn-protection=0
view-distance=3
simulation-distance=3
generate-structures=true
spawn-monsters=false
spawn-npcs=false
spawn-animals=false
O
LIBS="$(echo "$NK_CP" | tr ':' '\n' | grep -v 'ninkai-emaki/build/\(classes\|resources\)' | paste -sd:)"
timeout -k 5 "$TIMEOUT" nice -n 5 "$JAVA_HOME/bin/java" -Xmx2200m -XX:+UseSerialGC -cp "$LIBS" "@$NK_MODDEV/serverRunVmArgs.txt" \
  "-Dfml.modFolders=ninkai%%$GD/snap/main/classes:ninkai%%$GD/snap/main/resources:ninkai_dev%%$GD/snap/harness" \
  "-Dninkai.lab=$SCRIPT" "-Dninkai.out=$OUT" -Dninkai.world.trace=true ${NK_JVM:-} \
  net.neoforged.devlaunch.Main "@$NK_MODDEV/serverRunProgramArgs.txt" > "$OUT/server.log" 2>&1
RC=$?
grep -E "\[LAB\]|\[world\]" "$OUT/server.log" | sed 's/^.*Ninkai\/\]: //; s/^.*SiteLab\/\]: //' | cut -c1-260 | tail -${NK_TAIL:-60}
[ -d crash-reports ] && for f in crash-reports/*; do [ -f "$f" ] && { echo "[lab] CRASH: $f"; head -50 "$f"; }; done
grep -E "(ERROR|WARN)\]" "$OUT/server.log" | grep -i -E "ninkai|LAB" | sort | uniq -c | sort -rn | head -20
grep -n -E "Exception|Error:" "$OUT/server.log" | grep -v -i -E "yggdrasil|mojang\.com|UnknownHost" | head -15
echo "[lab] exit=$RC log=$OUT/server.log"
