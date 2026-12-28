#!/bin/bash
# wt/rel から配布の jar を作り、軽くして、本番の試験場（サーバーとクライアント）へ置く
S=/tmp/claude-0/s/128759034667/scratchpad; cd $S/wt/rel/ninkai-emaki; V=$(sed -n 's/^mod_version=//p' gradle.properties)
/opt/gradle/bin/gradle --offline -q jar 2>&1 | grep -v '^$' | tail -5
J=build/libs/ninkai-emaki-1.21.1-$V.jar; O=$S/t/out/ninkai-emaki-1.21.1-$V.jar; mkdir -p $S/t/out
NK_SHRINK_CACHE=$S/work/shrink python3 tools/release/shrink.py $J $O || exit 1
rm -f $S/prod/server/mods/ninkai*.jar $S/prod/client/run/mods/ninkai*.jar; cp $O $S/prod/server/mods/; cp $O $S/prod/client/run/mods/
git log -1 --format='%h %s' | cut -c1-80; sha256sum $O | cut -c1-16
