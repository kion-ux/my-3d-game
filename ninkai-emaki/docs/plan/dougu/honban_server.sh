#!/bin/bash
# 本番サーバーの起動点検（忍びの国の新しい世界）
S=/tmp/claude-0/s/128759034667/scratchpad; cd $S/prod/server; rm -rf world_k; cp server.properties $S/t/sp.bak
sed -i 's/^level-name=.*/level-name=world_k/; s/^level-type=.*/level-type=ninkai\\:shinobi_no_kuni/; s/^level-seed=.*/level-seed=3/' server.properties
P=$(mktemp -u); mkfifo $P; (bash run.sh --nogui < $P > $S/t/srv40.log 2>&1; echo "exit $?" >> $S/t/srv40.log) & exec 3>$P
for i in $(seq 1 200); do grep -q "Done (" $S/t/srv40.log && break; sleep 1; done
for c in "ninkai" "loot spawn 0 100 0 loot minecraft:chests/ancient_city" "summon ninkai:yasha 0 120 0" "kill @e[type=ninkai:yasha]" "ninkai yasha clear" "say ok"; do echo "$c" >&3; sleep 0.5; done
sleep 3; echo stop >&3; exec 3>&-; wait; rm -f $P; cp $S/t/sp.bak server.properties
grep -a "Done (\|exit \|ERROR\|Exception\|WARN.*ninkai\|Preparing level\|ok$" $S/t/srv40.log | grep -v "yggdrasil\|Yggdrasil\|authlib\|UnknownHost" | cut -c1-220 | head -20
