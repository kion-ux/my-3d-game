#!/bin/bash
# 実クライアントを仮想ディスプレイで起動し、台本どおりに操作してスクリーンショットを撮る。
#   tools/dev/run.sh <台本.txt> <出力ディレクトリ> [--size 1280x720] [--timeout 秒] [--user 名前] [--lang ja_jp] [--rd 6] [--fps 20] [--server]
# --server: 専用サーバーも一緒に起動し、台本の1行目を `world server` にするとそこへ接続する。`console 命令` でサーバーの操作盤に打ち込む。
# 事前に tools/dev/build.sh を通しておくこと。同時起動は全エージェント合計2つまで（自動で順番待ち）。
# 4分で終わらない時は一度戻る。同じコマンドをもう一度実行すれば続きを待てる（tools/dev/patient.sh）。
if [ -z "$NK_CHILD" ] && [ $# -ge 2 ]; then D="$(cd "$(dirname "$0")" && pwd)"; exec "$D/patient.sh" "$2" "$D/run.sh" "$@"; fi
source "$(dirname "$0")/env.sh"
SCRIPT="$(realpath "$1")"; mkdir -p "$2"; OUT="$(realpath "$2")"; shift 2
SIZE=1280x720; TIMEOUT=240; USERN=Shinobi8; LANGC=ja_jp; RD=6; FPS=20; SERVER=
while [ $# -gt 0 ]; do case "$1" in
  --size) SIZE=$2; shift 2;; --timeout) TIMEOUT=$2; shift 2;; --user) USERN=$2; shift 2;; --lang) LANGC=$2; shift 2;; --rd) RD=$2; shift 2;; --fps) FPS=$2; shift 2;; --server) SERVER=1; shift;;
  *) echo "unknown option $1"; exit 2;; esac; done
W=${SIZE%x*}; H=${SIZE#*x}
[ -d "$NK_OUT/main/classes" ] && [ -d "$NK_OUT/harness" ] || { echo "先に tools/dev/build.sh を実行してください"; exit 2; }
# 起動した時点の中身を写し取って使う。順番待ちや撮影の間に build.sh を回しても、この実機には影響しない
SNAP="$NK_ROOT/run/snap.$$"
snap() { rm -rf "$SNAP"; mkdir -p "$SNAP/main"; cp -a "$NK_OUT/main/classes" "$NK_OUT/main/resources" "$SNAP/main/"; cp -a "$NK_OUT/harness" "$SNAP/"; }
snap; trap 'rm -rf "$SNAP"' EXIT
nk_slot client ${NK_CLIENTS:-2}
if [ -n "$NK_JOB" ]; then
  : > "$NK_JOB.started"
  # 並んでいる間にビルドし直していたら、新しい中身で撮る（ビルドの途中なら終わるのを待つ）
  if [ -f "$NK_JOB.refresh" ]; then for i in $(seq 1 60); do [ -f "$NK_OUT/.busy" ] || break; sleep 1; done; [ -f "$NK_OUT/.busy" ] || snap; fi
fi
GD="$NK_ROOT/run/dev$NK_SLOT"; mkdir -p "$GD/config"; rm -rf "$GD/saves" "$GD/crash-reports" "$GD"/hs_err*; cd "$GD"
cat > options.txt <<O
version:3955
renderDistance:$RD
simulationDistance:5
graphicsMode:1
maxFps:$FPS
enableVsync:false
guiScale:2
onboardAccessibility:false
tutorialStep:none
skipMultiplayerWarning:true
joinedFirstServer:true
narrator:0
lang:$LANGC
pauseOnLostFocus:false
soundCategory_master:1.0
fovEffectScale:1.0
O
printf 'earlyWindowControl = false\n' > config/fml.toml
LIBS="$(echo "$NK_CP" | tr ':' '\n' | grep -v 'ninkai-emaki/build/\(classes\|resources\)' | paste -sd:)"
DISP=$((100 + NK_SLOT)); while [ -e "/tmp/.X11-unix/X$DISP" ]; do DISP=$((DISP + 10)); done
Xvfb ":$DISP" -screen 0 "${W}x${H}x24" +extension GLX -nolisten tcp >/dev/null 2>&1 & XP=$!
trap 'kill $XP 2>/dev/null; rm -rf "$SNAP"' EXIT
for i in $(seq 1 50); do [ -e "/tmp/.X11-unix/X$DISP" ] && break; sleep 0.1; done
export DISPLAY=":$DISP" LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe ALSOFT_DRIVERS=null
M="$SNAP/main"; HN="$SNAP/harness"
SARGS=()
if [ -n "$SERVER" ]; then
  SD="$NK_ROOT/run/join$NK_SLOT"; rm -rf "$SD"; mkdir -p "$SD"; PORT=$((25650 + NK_SLOT))
  ( cd "$SD"; echo 'eula=true' > eula.txt
    printf 'online-mode=false\nserver-ip=127.0.0.1\nserver-port=%d\nlevel-type=minecraft\\:flat\nview-distance=6\nsimulation-distance=5\nspawn-protection=0\n' $PORT > server.properties )
  mkfifo "$SD/in.pipe"; exec 9<>"$SD/in.pipe"
  SCP="$(sed -n '2p' "$NK_MODDEV/serverRunClasspath.txt" | tr ':' '\n' | grep -v 'ninkai-emaki/build/\(classes\|resources\)' | paste -sd:)"
  ( cd "$SD"; exec timeout -k 5 "$TIMEOUT" "$JAVA_HOME/bin/java" -Xmx1500m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -cp "$SCP" "@$NK_MODDEV/serverRunVmArgs.txt" \
    "-Dfml.modFolders=ninkai%%$M/classes:ninkai%%$M/resources" net.neoforged.devlaunch.Main "@$NK_MODDEV/serverRunProgramArgs.txt" < in.pipe > "$OUT/server.log" 2>&1 ) & SP=$!
  trap 'kill $XP $SP 2>/dev/null; rm -rf "$SNAP"' EXIT
  for i in $(seq 1 120); do grep -q 'Done (' "$OUT/server.log" 2>/dev/null && break; kill -0 $SP 2>/dev/null || break; sleep 1; done
  SARGS=("-Dninkai.server=127.0.0.1:$PORT" "-Dninkai.console=$SD/in.pipe")
fi
timeout -k 5 "$TIMEOUT" "$JAVA_HOME/bin/java" -Xms1300m -Xmx2600m -Xmn650m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:MetaspaceSize=320m -XX:InitialCodeCacheSize=96m -XX:ReservedCodeCacheSize=240m -XX:+UnlockDiagnosticVMOptions -XX:-BytecodeVerificationRemote -cp "$LIBS" "@$NK_MODDEV/clientRunVmArgs.txt" \
  "-Dfml.modFolders=ninkai%%$M/classes:ninkai%%$M/resources:ninkai_dev%%$HN" \
  "-Dninkai.script=$SCRIPT" "-Dninkai.out=$OUT" "${SARGS[@]}" ${NK_JVM:-} \
  net.neoforged.devlaunch.Main "@$NK_MODDEV/clientRunProgramArgs.txt" --username "$USERN" --width "$W" --height "$H" > "$OUT/client.log" 2>&1 & JP=$!
# 起動に失敗するとエラー画面のまま時間切れまで居座るので、見つけ次第止める
( while kill -0 $JP 2>/dev/null; do sleep 2; grep -q "Mod loading has failed\|Preparing crash report\|---- Minecraft Crash Report" "$OUT/client.log" && { sleep 3; pkill -KILL -P $JP 2>/dev/null; break; }; done ) & WP=$!
wait $JP; RC=$?; kill $WP 2>/dev/null
if [ -n "$SERVER" ]; then
  sleep 1; echo stop >&9; wait $SP; echo "[run] server exit=$?  log=$OUT/server.log"
  grep -E "(ERROR|FATAL|WARN)\]" "$OUT/server.log" | cut -c1-220 | grep -v -i "yggdrasil\|offline mode\|insecure\|unknown players\|online-mode" | sort | uniq -c | sort -rn | head -20
  grep -n -E "Exception|Caused by|invalid dist" "$OUT/server.log" | grep -v -i "yggdrasil\|UnknownHost\|authlib" | cut -c1-220 | head -15
fi
echo "[run] exit=$RC  shots=$(find "$OUT" -maxdepth 1 -name '*.png' -newer "$GD/options.txt" | wc -l)  log=$OUT/client.log"
grep -E "\[NKDEV\]" "$OUT/client.log" | sed 's/^.*\[NKDEV\]/[NKDEV]/' | tail -${NK_TAIL:-40}
if [ $RC -ne 0 ]; then echo "[run] --- 異常終了。末尾:"; grep -v "^\s*at \(java\|jdk\|cpw\|net.neoforged.fml\)" "$OUT/client.log" | tail -45; fi
[ -d crash-reports ] && for f in crash-reports/*; do [ -f "$f" ] && { echo "[run] CRASH: $f"; head -60 "$f"; }; done
grep -E "(ERROR|WARN)\]" "$OUT/client.log" | grep -i -E "ninkai|nk_" | grep -v -E "yggdrasil" | sort | uniq -c | sort -rn | head -${NK_ERRS:-25}
grep -n -E "Exception|Error:" "$OUT/client.log" | grep -v -i -E "yggdrasil|mojang\.com|minecraftservices|UnknownHost|MinecraftClientException" | head -15
exit $RC
