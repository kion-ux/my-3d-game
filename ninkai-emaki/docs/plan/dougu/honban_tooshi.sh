#!/bin/bash
# β0.5.0 の本番クライアント通し: 忍びの国の世界 → 新しい大技を順に放つ → 大鐘坊 → 絵巻。引数: 出力先 画面番号
S=/tmp/claude-0/s/128759034667/scratchpad; O=$1; D=${2:-88}; W=$S/prod/client/run/saves/beta
rm -rf $O; mkdir -p $O; rm -rf $W; cp -r $S/prod/server/world_k $W; rm -rf $W/{session.lock,playerdata,stats,advancements}
python3 - $W/level.dat <<'P'
import gzip,sys
p=sys.argv[1]; d=bytearray(gzip.open(p).read()); k=b'\x01\x00\x0dallowCommands'; i=d.find(k); d[i+len(k)]=1; gzip.open(p,'wb').write(bytes(d))
P
K=$W/datapacks/nktest; F=$K/data/nktest/function; mkdir -p $F $K/data/minecraft/tags/function
echo '{"pack":{"pack_format":48,"description":"test"}}' > $K/pack.mcmeta
echo '{"values":["nktest:tick"]}' > $K/data/minecraft/tags/function/tick.json
echo 'execute as @a[tag=!nkready] at @s run function nktest:ready' > $F/tick.mcfunction
printf '%s\n' 'scoreboard objectives add nkwait dummy' 'scoreboard players add @s nkwait 1' 'execute if score @s nkwait matches 100.. run function nktest:go' > $F/ready.mcfunction
python3 - $F <<'P'
import sys
F=sys.argv[1]
go=['tag @s add nkready','gamemode creative @s','time set 5000','weather clear','gamerule doMobSpawning false','gamerule doDaylightCycle false','tp @s ~ ~1 ~ 0 0','item replace entity @s hotbar.0 with ninkai:hyakuhachi','item replace entity @s hotbar.1 with ninkai:hatashijou','ninkai level 100','ninkai learn all','ninkai mode ninja_on','ninkai chakra 9999','say ready']
C=[('suiton/umiwari', 330), ('doton/kunibiki', 330), ('hyoton/rikka', 300), ('taijutsu/daidara', 420), ('mokuton/gojuunotou', 260), ('doton/shougidaoshi', 260), ('suiton/shiraito', 190), ('mokuton/ouka_kekkai', 160), ('doton/dohyou', 170), ('mokuton/chikurinsou', 110), ('mokuton/nemu_tobari', 120), ('suiton/kurage', 110), ('mokuton/takageta', 120), ('fuuin/ajisai', 110), ('yoton/yougandan', 120), ('ninpo/tatamigaeshi', 110)]
t=60
for n,(c,d) in enumerate(C):
    go.append(f'schedule function nktest:c{n} {t}t')
    open(f'{F}/c{n}.mcfunction','w').write('\n'.join(['kill @e[type=minecraft:husk]','execute as @a at @s run summon minecraft:husk ^ ^1 ^9 {PersistenceRequired:1b}','execute as @a at @s run summon minecraft:husk ^2 ^1 ^10 {PersistenceRequired:1b}','execute as @a run ninkai chakra 9999','execute as @a run ninkai cooldown reset',f'say cast {c}',f'execute as @a at @s run ninkai cast {c}'])+'\n')
    t+=d
go.append(f'schedule function nktest:y {t}t')
open(F+'/y.mcfunction','w').write('\n'.join(['kill @e[type=minecraft:husk]','time set 15000','say yasha','execute as @a at @s run ninkai yasha come komon quick'])+'\n')
go.append(f'schedule function nktest:z {t+500}t')
open(F+'/z.mcfunction','w').write('execute as @a at @s run ninkai yasha clear\nsay owari\n')
open(F+'/go.mcfunction','w').write('\n'.join(go)+'\n')
P
timeout 1100 $S/prod/client.sh $O $D beta >/dev/null 2>&1 & CP=$!
export DISPLAY=:$D
for i in $(seq 1 300); do grep -q "logged in with entity id" $O/client.log 2>/dev/null && break; sleep 1; done
n=0; shot(){ n=$((n+1)); import -window root $O/$(printf %03d $n)_$1.jpg 2>/dev/null; }
for i in $(seq 1 90); do grep -q 'ready$' $O/client.log && break; sleep 1; done; shot ready
for i in $(seq 1 220); do sleep 2.5; c=$(grep -ao 'cast [a-z]*/[a-z_]*$\|yasha$\|owari$' $O/client.log | tail -1 | tr ' /' '__'); shot "$c"; [ "$c" = owari ] && break; kill -0 $CP 2>/dev/null || break; done
xdotool key Tab; sleep 3; shot emaki; xdotool key Escape; sleep 1
touch $O/done; kill $CP 2>/dev/null; pkill -P $CP 2>/dev/null; exit 0
