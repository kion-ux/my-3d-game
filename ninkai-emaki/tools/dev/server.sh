#!/bin/bash
# 専用サーバーを起動し、コンソール命令を流して止める。クライアント専用クラスの混入や起動時の失敗を見つける。
#   tools/dev/server.sh <出力ディレクトリ> [命令ファイル(1行1命令。wait 秒 も可)] [--timeout 秒]
source "$(dirname "$0")/env.sh"
OUT="$1"; mkdir -p "$OUT"; OUT="$(realpath "$OUT")"; shift
CMDS=""; [ -f "$1" ] && { CMDS="$(realpath "$1")"; shift; }
TIMEOUT=240; [ "$1" = --timeout ] && TIMEOUT=$2
[ -f "$NK_MODDEV/serverRunClasspath.txt" ] || { echo "統合担当に頼んで gradle prepareServerRun createServerLaunchScript を1回実行してください"; exit 2; }
SNAP="$NK_ROOT/run/snap.$$"; mkdir -p "$SNAP/main"; cp -a "$NK_OUT/main/classes" "$NK_OUT/main/resources" "$SNAP/main/"
trap 'rm -rf "$SNAP"' EXIT
nk_slot client ${NK_CLIENTS:-2}
GD="$NK_ROOT/run/server$NK_SLOT"; rm -rf "$GD"; mkdir -p "$GD"; cd "$GD"
echo 'eula=true' > eula.txt
printf 'online-mode=false\nserver-ip=127.0.0.1\nserver-port=%d\nlevel-type=minecraft\\:flat\nview-distance=5\nsimulation-distance=5\nspawn-protection=0\nenable-query=false\nenable-rcon=false\n' $((25600 + NK_SLOT)) > server.properties
SCP="$(sed -n '2p' "$NK_MODDEV/serverRunClasspath.txt" | tr ':' '\n' | grep -v 'ninkai-emaki/build/\(classes\|resources\)' | paste -sd:)"
mkfifo in.pipe; exec 9<>in.pipe
timeout -k 5 "$TIMEOUT" "$JAVA_HOME/bin/java" -Xmx2g -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -cp "$SCP" "@$NK_MODDEV/serverRunVmArgs.txt" \
  "-Dfml.modFolders=ninkai%%$SNAP/main/classes:ninkai%%$SNAP/main/resources" net.neoforged.devlaunch.Main "@$NK_MODDEV/serverRunProgramArgs.txt" < in.pipe > "$OUT/server.log" 2>&1 & JP=$!
READY=0
for i in $(seq 1 "$TIMEOUT"); do
  grep -q 'Done (' "$OUT/server.log" && { READY=1; break; }
  kill -0 $JP 2>/dev/null || break
  sleep 1
done
if [ $READY = 1 ]; then
  [ -n "$CMDS" ] && while IFS= read -r l; do case "$l" in ''|'#'*) ;; 'wait '*) sleep "${l#wait }";; *) echo "$l" >&9;; esac; done < "$CMDS"
  sleep 2; echo stop >&9
fi
wait $JP; RC=$?
echo "[server] ready=$READY exit=$RC log=$OUT/server.log"
grep -E "Done \(|(ERROR|FATAL)\]" "$OUT/server.log" | cut -c1-220 | head -20
grep -n -E "Exception|Error:|invalid dist|Caused by" "$OUT/server.log" | grep -v -i "yggdrasil\|UnknownHost" | cut -c1-220 | head -20
[ $READY = 1 ] && [ $RC = 0 ]
