#!/bin/bash
# 忍びの国の地形を、ゲームを起動せずに絵と数字で確かめる（約8秒）。sights なら谷・岩峰・岩門・大杉・滝の場所を並べる。
#   tools/dev/chikei_lab.sh land|vanilla|sights|trees|kawa|walk <一辺の画素> <1画素のブロック数> <出力先の頭> <種>[,x,z] …
source "$(dirname "$0")/env.sh"
LIBS="$(echo "$NK_CP" | tr ':' '\n' | grep -v 'ninkai-emaki/build/\(classes\|resources\)' | paste -sd:)"
mkdir -p "$NK_OUT/lab"; cd "$NK_OUT/lab"
exec "$JAVA_HOME/bin/java" -Xmx2g -Dstdout.encoding=UTF-8 -cp "$NK_OUT/main/classes:$NK_OUT/harness:$NK_OUT/main/resources:$LIBS" ${NK_JVM:-} dev.kiso.ninkai.dev.world.ChikeiLab "$@" 2>&1 | grep -v "StatusConsoleListener\|^WARN"
