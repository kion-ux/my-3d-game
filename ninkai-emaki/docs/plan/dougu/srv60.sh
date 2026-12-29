#!/bin/bash
# β0.6.0 本番サーバー: 忍びの国の新しい世界で起動し、里・村・砦の場所を調べて建てさせ、敵と夜叉を出して止める
S=/tmp/claude-0/s/128759034667/scratchpad; cd $S/prod/server; L=$S/t/srv60.log; rm -rf world_60 $S/t/srv60*; cp server.properties $S/t/sp.bak
sed -i 's/^level-name=.*/level-name=world_60/; s/^level-type=.*/level-type=ninkai\\:shinobi_no_kuni/; s/^level-seed=.*/level-seed=3/' server.properties
P=$S/t/srv60.pipe; mkfifo $P; (bash run.sh --nogui < $P > $L 2>&1; echo "exit $?" >> $L) & exec 3>$P
for i in $(seq 1 100); do grep -q "Done (" $L && break; sleep 1; done
t(){ echo "$1" >&3; sleep ${2:-0.5}; }
for k in homura yamazato kokujou_toride; do t "locate structure ninkai:$k" 2; done
sleep 4
for k in homura yamazato kokujou_toride; do
  read X Z < <(grep -a "nearest ninkai:$k" $L | tail -1 | sed -E 's/.*\[(-?[0-9]+), [^,]*, (-?[0-9]+)\].*/\1 \2/'); echo "$k $X $Z" >> $S/t/srv60_pos
  [ -n "$X" ] && t "execute positioned $X 0 $Z run forceload add ~-60 ~-60 ~60 ~60"
done
sleep 14; t "tick query"; t "summon ninkai:yasha 0 120 0"; t "kill @e[type=ninkai:yasha]"; t "ninkai yasha clear"; t "loot spawn 0 100 0 loot minecraft:chests/ancient_city"
t "execute as @e[type=!item] run data get entity @s Pos" 1 ; t "say ok" 3; t stop; exec 3>&-; wait; rm -f $P; cp $S/t/sp.bak server.properties
cat $S/t/srv60_pos
grep -a "Done (\|^exit \|/ERROR\|/FATAL\|Exception\|WARN.*inkai\|nearest\|average\|ok$\|Can't keep up" $L | grep -v "yggdrasil\|Yggdrasil\|authlib\|UnknownHost" | cut -c1-230 | sort | uniq -c | sort -rn | head -30
