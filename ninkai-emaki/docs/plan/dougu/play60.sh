#!/bin/bash
# β0.6.0 の本番クライアント通し: β0.5.0 で遊んだ世界を開く → 引き継ぎを見る → 新しい術 → 焔ノ里へ → 果たし状で夜叉。引数: 出力先 画面番号
S=/tmp/claude-0/s/128759034667/scratchpad; O=$1; D=${2:-88}; W=$S/prod/client/run/saves/old05
rm -rf $O; mkdir -p $O; rm -rf $W; cp -r $S/prod/client/run/saves/beta $W; rm -f $W/session.lock; rm -rf $W/datapacks/nktest
K=$W/datapacks/nk60; F=$K/data/nk60/function; mkdir -p $F $K/data/minecraft/tags/function
echo '{"pack":{"pack_format":48,"description":"test"}}' > $K/pack.mcmeta
echo '{"values":["nk60:tick"]}' > $K/data/minecraft/tags/function/tick.json
echo 'execute as @a[tag=!nk60] at @s run function nk60:ready' > $F/tick.mcfunction
printf '%s\n' 'scoreboard objectives add nk60 dummy' 'scoreboard players add @s nk60 1' 'execute if score @s nk60 matches 60.. run function nk60:go' > $F/ready.mcfunction
python3 - $F <<'P'
import sys
F=sys.argv[1]
def f(n,*l): open(f'{F}/{n}.mcfunction','w').write('\n'.join(l)+'\n')
go=['tag @s add nk60','ninkai info','say hikitsugi','ninkai yasha clear','gamemode creative @s','time set 5000','weather clear','gamerule doMobSpawning false','gamerule doDaylightCycle false','ninkai learn all','ninkai mode ninja_on','ninkai chakra 9999','forceload add 180 -3196 300 -3076','say ready']
C=[('hyoton/setsugetsuka',150),('kuchiyose/bugudzukushi',150),('ninpo/shukuchi_shirube',90),('fuuin/shihou_kekkai',110)]
t=50
for n,(c,d) in enumerate(C):
    go.append(f'schedule function nk60:c{n} {t}t')
    f(f'c{n}','kill @e[type=minecraft:husk]','execute as @a at @s run summon minecraft:husk ^ ^1 ^9 {PersistenceRequired:1b}','execute as @a run ninkai chakra 9999','execute as @a run ninkai cooldown reset',f'say cast {c}',f'execute as @a at @s run ninkai cast {c}'); t+=d
go+= [f'schedule function nk60:h {t}t',f'schedule function nk60:h2 {t+140}t',f'schedule function nk60:y {t+280}t',f'schedule function nk60:z {t+760}t']
f('h','kill @e[type=minecraft:husk]','execute as @a run ninkai mode ninja_off','execute positioned 240 0 -3136 positioned over world_surface run tp @a ~ ~34 ~46 180 30','execute as @a run effect give @s minecraft:levitation 14 255 true','say homura')
f('h2','effect clear @a minecraft:levitation','execute positioned 240 0 -3120 positioned over world_surface run tp @a ~ ~ ~ 180 4','say machi')
f('y','time set 15000','execute positioned 240 0 -2900 positioned over world_surface run tp @a ~ ~ ~ 180 4','execute as @a run item replace entity @s weapon.mainhand with ninkai:hatashijou[ninkai:hoshi=rokuson]','say hatashijou')
f('z','say owari')
f('nai','execute as @a at @s run ninkai yasha come komon quick')
f('go',*go)
P
timeout 260 $S/prod/client.sh $O $D old05 >/dev/null 2>&1 & CP=$!
export DISPLAY=:$D
for i in $(seq 1 120); do grep -q "logged in with entity id" $O/client.log 2>/dev/null && break; sleep 1; done
n=0; shot(){ n=$((n+1)); import -window root $O/$(printf %03d $n)_$1.jpg 2>/dev/null; }
for i in $(seq 1 60); do grep -aq 'ready$' $O/client.log && break; sleep 1; done; shot ready
u=0
for i in $(seq 1 90); do sleep 1.5; c=$(grep -ao 'cast [a-z]*/[a-z_]*$\|homura$\|machi$\|hatashijou$\|owari$' $O/client.log | tail -1 | tr ' /' '__'); shot "$c"; [ "$c" = hatashijou ] && [ $u -lt 3 ] && { u=$((u+1)); xdotool click 3; }; [ "$c" = owari ] && break; kill -0 $CP 2>/dev/null || break; done
touch $O/done; pkill -P $CP 2>/dev/null; kill $CP 2>/dev/null; exit 0
