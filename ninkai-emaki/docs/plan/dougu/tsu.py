import re,sys
S='/tmp/claude-0/s/128759034667/scratchpad'; last={}
for t in sys.argv[1:]:
    for l in open(f'{S}/t/tsuyosa_{t}/client.log',errors='replace'):
        m=re.search(r'\[npc\] t(\d+) me hp\S+ mid\S+ dealt\S+ taken([\d.]+) hits(\d+).*?\| ([a-z_]+)\d+ L(\d+).*?hp(\d+)/(\d+)',l)
        if m: last[m[4]]=(int(m[1]),float(m[2]),int(m[3]),m[5],m[7])
for k,v in last.items(): print(f'{k:12} {v[0]/20:.0f}秒 傷{v[1]:.0f} 当たり{v[2]} 毎秒{v[1]/max(v[0],1)*20:.2f} 鉄鎧の体力20が尽きるまで{20/max(v[1]/max(v[0],1)*20,.01):.0f}秒 相手の体力{v[4]}')
