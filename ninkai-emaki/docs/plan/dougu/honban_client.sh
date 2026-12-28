#!/bin/bash
# 本番と同じ起動: 公式インストーラーの版＋mods/ の jar。usage: client.sh <出力> <display番号> [ワールド名]
S=/tmp/claude-0/s/128759034667/scratchpad; R=$S/prod/client; OUT=$1; D=$2; W=$3; mkdir -p "$OUT"; G=$R/run; mkdir -p $G/mods
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 LIBGL_ALWAYS_SOFTWARE=1 DISPLAY=:$D
Xvfb :$D -screen 0 1280x720x24 +extension GLX >/dev/null 2>&1 & XP=$!
trap 'kill $XP 2>/dev/null' EXIT
sleep 1; cd $G
L=$R/libraries; B=$(python3 -I -c "
import json,sys
d=json.load(open('$R/versions/neoforge-21.1.268/neoforge-21.1.268.json'))
for a in d['arguments']['jvm']: print(a.replace('\${library_directory}','$L').replace('\${classpath_separator}',':').replace('\${version_name}','neoforge-21.1.268'))")
mapfile -t JVM <<< "$B"
"$JAVA_HOME/bin/java" -Xmx2600m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 "${JVM[@]}" -cp "$(cat $R/cp.txt)" cpw.mods.bootstraplauncher.BootstrapLauncher \
  --username Shinobi8 --version neoforge-21.1.268 --gameDir $G --assetsDir /root/.gradle/caches/neoformruntime/assets --assetIndex 17 --uuid 00000000-0000-0000-0000-000000000000 --accessToken 0 --userType legacy --versionType release --width 1280 --height 720 \
  --fml.neoForgeVersion 21.1.268 --fml.fmlVersion 4.0.45 --fml.mcVersion 1.21.1 --fml.neoFormVersion 20240808.144430 --launchTarget forgeclient ${W:+--quickPlaySingleplayer "$W"} > "$OUT/client.log" 2>&1
echo "exit $?" >> "$OUT/client.log"
