#!/usr/bin/env python3
"""A級・S級の全編を、実際のカット割り・カットイン・音つきで撮る。

    python3 tools/dev/jutsu_movie.py 出力先 raiton/tenrai_kannari [--views tp,fp] [--len 200] [--hold 20] [--dist 14] [--time 6000] [--draft]

術ごと・視点ごとに <系統_術>.<tp|fp>.mp4（音つき）と .jpg（コマの一覧。数字は発動からの tick）を出す。
  --draft     20fps・小さめ・音なし。構図と間の確認用（数倍速い）
  --each 4    一覧に並べるコマの間隔（tick）   --from -26 --to 150  一覧にする範囲
  --hurt      途中で的が反撃する代わりに、しゃがんで抜ける操作を1回入れる（抜けた後の画面の確認）
  --follow 150  放ってから150tick後に追撃を出す
  --setup f   台本の命令を足す（地形・的）。1行1命令
  --sneak N   溜め・持続の N tick 目から 18 tick だけしゃがむ（しゃがむと働きの変わる術）
  --play f    放ったあとの操作の台本（乗り物・術装の撮影用）。1行1命令
"""
import argparse
import json
import os
import re
import subprocess
import sys

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '../..'))
G = -60
D = 'call dev.kiso.ninkai.dev.CastDebug#'


def script(o, jobs):
    g = G
    L = ['world flat gamemode=creative mobs=false', 'cmd gamerule doDaylightCycle false', 'cmd gamerule doWeatherCycle false', 'cmd gamerule doMobSpawning false', 'cmd gamerule doMobLoot false', 'cmd gamerule commandModificationBlockLimit 200000',
         f'cmd time set {o.time}', 'cmd ninkai learn all', 'cmd ninkai learn hiden', 'cmd ninkai level 100', 'cmd clear @s', 'call dev.kiso.ninkai.dev.hud.HudDebug#set extra.notices false', f'cmd tp @s 0.5 {g} 0.5 -90 3']
    # 大きさの物差し: 参道・石垣と板塀・木立・岩・池
    L += [f'cmd fill -6 {g - 1} -1 34 {g - 1} 1 minecraft:dirt_path', f'cmd fill 4 {g} -13 26 {g} -13 ninkai:ishigaki_kirikomi', f'cmd fill 4 {g + 1} -13 26 {g + 2} -13 minecraft:spruce_planks', f'cmd fill 4 {g + 3} -13 26 {g + 3} -13 minecraft:deepslate_tile_slab',
          f'cmd fill 20 {g - 1} 10 26 {g - 1} 15 minecraft:water', f'cmd fill 30 {g} -8 33 {g + 3} -5 minecraft:mossy_cobblestone', f'cmd fill 31 {g + 4} -7 32 {g + 5} -6 minecraft:mossy_cobblestone']
    L += [f'cmd place feature minecraft:{k} {x} {g} {z}' for k, x, z in (('cherry_bees_005', 24, -24), ('oak', 6, 21), ('spruce', -8, -9), ('spruce', 38, 2), ('cherry_bees_005', 15, -19), ('spruce', 33, -22), ('oak', -9, 10), ('spruce', 40, -12), ('spruce', 34, 18))]
    L += ['cmd kill @e[type=item]', 'ready 260', 'key tap key.ninkai.mode', 'wait 25']
    if o.setup:
        L += [x.strip() for x in open(o.setup) if x.strip()]
    for j in jobs:
        for v in o.views:
            L += ['cam off', D + 'restore', 'cmd kill @e[type=!player]', D + 'select ' + j['id'], f'cmd tp @s 0.5 {g} 0.5 -90 3', 'cmd ninkai chakra 9999', 'cmd ninkai cooldown reset', 'cmd effect clear @s', f'cmd item replace entity @s weapon.mainhand with {j["item"] or "air"}', 'cmd effect give @s minecraft:resistance 1000000 4 true']
            for i in range(o.mobs):
                L.append(f'cmd summon husk {o.dist + (i > 0) * 2 + .5} {g} {(0, 2.5, -2.5, 5, -5)[i % 5] + .5} {{Rotation:[90f,0f],PersistenceRequired:1b,attributes:[{{id:"minecraft:generic.movement_speed",base:0.0d}},{{id:"minecraft:generic.max_health",base:300d}}],Health:300f}}')
            L += ['view first' if v == 'fp' else 'view back', 'hud on', 'look -90 2', 'fast 40', f'film start {j["file"]}.{v} {20 if o.draft else 60}', 'wait 6', D + 'press ' + j['id']]
            if j['type'] in ('CHARGE', 'CHANNEL'):
                h = j['lead'] + (max(o.hold, 60) if j['type'] == 'CHANNEL' else o.hold)
                if o.sneak and o.sneak + 20 < h: L += [f'wait {o.sneak}', 'key down key.sneak', 'wait 18', 'key up key.sneak', f'wait {h - o.sneak - 18}', D + 'release']
                else: L += [f'wait {h}', D + 'release']
            else:
                L += ['wait 2', D + 'release', f'wait {max(1, j["lead"] - 2)}']
            if o.follow:
                L += [f'wait {o.follow}', D + 'follow']
            if o.play:
                L += [x.strip() for x in open(o.play) if x.strip()]
            L += [f'wait {o.len // 3}', 'key down key.sneak', 'wait 4', 'key up key.sneak', f'wait {o.len - o.len // 3 - 4}'] if o.hurt else [f'wait {max(1, o.len - o.follow - (sum(int(x.split()[1]) for x in open(o.play) if x.startswith("wait ")) if o.play else 0))}']
            L += ['film stop', D + 'cancel', 'fast 40']
    return '\n'.join(L + ['quit']) + '\n'


def finish(o, j, v):
    b = f'{o.out}/{j["file"]}.{v}'
    if not os.path.exists(b + '.mkv'):
        return print('撮れていない:', b)
    fps = 20 if o.draft else 60
    w, h = 480, 270
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', b + '.mkv', '-vf', f'fps=20,scale={w}:{h}', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], capture_output=True).stdout
    f = np.frombuffer(raw, np.uint8).reshape(-1, h, w, 3)
    lead = j['lead'] + 6
    at = [t for t in range(o.first, o.to + 1, o.each) if 0 <= t + lead < len(f)]
    pics = []
    for t in at:
        im = Image.fromarray(f[t + lead])
        ImageDraw.Draw(im).text((6, 4), f'{v} {t:+d}', fill='white', stroke_width=2, stroke_fill='black')
        pics.append(np.asarray(im))
    pics += [np.zeros((h, w, 3), np.uint8)] * (-len(pics) % 5)
    Image.fromarray(np.concatenate([np.concatenate(pics[q:q + 5], 1) for q in range(0, len(pics), 5)], 0)).save(b + '.jpg', quality=88)
    print('一覧:', b + '.jpg')
    if not o.draft:
        sec = float(subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', b + '.mkv'], capture_output=True, text=True).stdout or 0)
        r = subprocess.run([sys.executable, ROOT + '/tools/dev/film_audio.py', o.out, f'{j["file"]}.{v}', f'{sec:.3f}', b + '.wav'], capture_output=True, text=True)
        a = ['-i', b + '.wav', '-map', '0:v', '-map', '1:a', '-c:a', 'aac', '-b:a', '160k'] if r.returncode == 0 else []
        if not a:
            print('音を付けられなかった:', r.stderr[-400:])
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', b + '.mkv', *a, '-r', str(fps), '-c:v', 'libx264', '-preset', 'fast', '-crf', '20', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', b + '.mp4'], check=True)
        print('動画:', b + '.mp4')
        os.path.exists(b + '.wav') and os.remove(b + '.wav')
    os.remove(b + '.mkv')


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('out')
    a.add_argument('ids', nargs='+')
    a.add_argument('--views', default='tp,fp')
    for k, v in dict(len=190, hold=20, dist=14, time=6000, mobs=4, each=4, to=170, follow=0, sneak=0).items():
        a.add_argument('--' + k, type=int, default=v)
    a.add_argument('--from', dest='first', type=int, default=-26)
    for k in ('draft', 'hurt'):
        a.add_argument('--' + k, action='store_true')
    a.add_argument('--setup')
    a.add_argument('--play')
    a.add_argument('--size')
    o = a.parse_args()
    if not os.environ.get('NK_CHILD'):  # 4分で終わらなければ一度戻る。同じコマンドで続きを待てる
        w = ROOT + '/tools/dev/patient.sh'
        os.execv(w, [w, o.out, sys.executable, os.path.abspath(__file__), *sys.argv[1:]])
    o.views = o.views.split(',')
    o.size = o.size or ('640x360' if o.draft else '1280x720')
    master = {x['id']: x for f in ('jutsu_master.json', 'hiden_master.json') if os.path.exists(f'{ROOT}/tools/data/{f}') for x in json.load(open(f'{ROOT}/tools/data/{f}', encoding='utf-8'))}
    # 秘伝は台帳に無いので、登録の行から印の数と流派を読む
    kind = dict(HIRYUU='ninkai:hiryuusou', SUMIZOME='ninkai:oofude')
    for n, r, p, st in re.findall(r'register\(S, "(\w+)",\s*\(\) -> new \w+\(Jutsu\.props\(S, JutsuRank\.(\w)((?:, \w+)*)\).*?style\(HidenStyle\.(\w+)\)', open(ROOT + '/src/main/java/dev/kiso/ninkai/jutsu/pack/HidenPack.java', encoding='utf-8').read(), re.S):
        master['hiden/' + n] = dict(type='INSTANT', signs=p.split(', ')[1:], item=kind.get(st))
    jobs = [dict(item=master[i].get('item'), id='ninkai:' + i, file=i.replace('/', '_'), type=master[i]['type'], lead=round(len(master[i]['signs']) * 4.6) + 1) for i in o.ids]
    os.makedirs(o.out, exist_ok=True)
    s = os.path.join(o.out, 'movie.txt')
    open(s, 'w').write(script(o, jobs))
    secs = 90 + sum(len(o.views) * (o.len + o.hold + j['lead'] + 90) * (1 if o.draft else 3) // 8 for j in jobs)
    r = subprocess.run([ROOT + '/tools/dev/run.sh', s, o.out, '--size', o.size, '--fps', '60', '--rd', '7', '--timeout', str(min(560, secs))], capture_output=True, text=True)
    print('\n'.join(l for l in r.stdout.splitlines() if 'fml.toml' not in l and 'mcassetsroot' not in l)[-2500:])
    for j in jobs:
        for v in o.views:
            finish(o, j, v)
    return r.returncode


if __name__ == '__main__':
    sys.exit(main())
