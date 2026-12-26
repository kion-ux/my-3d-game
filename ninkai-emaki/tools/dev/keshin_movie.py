#!/usr/bin/env python3
"""化身の全編（顕現 → 三段の舞 → 裾払い → 盾 → 術 → 舞納め）を、三人称と一人称で音つきに撮る。

    python3 tools/dev/keshin_movie.py 出力先 hiougi[,mio,…] [--views tp,fp] [--parts open,combo,dash,guard,cast,mai] [--time 6000] [--draft]

<化身>.<tp|fp>.mp4（音つき）と .jpg（コマの一覧）を出す。--draft は小さめ・音なし。--each 4 は一覧の間隔（tick）。--from 0 --to 100 で一覧の範囲を絞る。
"""
import argparse
import os
import subprocess
import sys

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '../..'))
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import jutsu_movie  # noqa: E402

D = jutsu_movie.D
G = -60
SCHOOL = dict(hiougi=('katon', 'katon/guren_ohdama'), mio=('suiton', 'suiton/suidan'), chihaya=('futon', 'futon/kuudan'), toonari=('raiton', 'raiton/raikyuu'), iwato=('doton', 'doton/ganken'))
LEN = dict(open=112, combo=74, dash=58, guard=56, cast=54, mai=126)


def husks(dist, n=5, side=2.6, y=G, mid=0):
    out = []
    for i in range(n):
        z = (0, 1, -1, 2, -2)[i % 5] * side
        out.append(f'cmd summon husk {dist + abs(z) * .35 + .5} {y} {z + mid + .5} {{Rotation:[90f,0f],PersistenceRequired:1b,attributes:[{{id:"minecraft:generic.movement_speed",base:0.0d}},{{id:"minecraft:generic.follow_range",base:0.0d}},{{id:"minecraft:generic.max_health",base:300d}}],Health:300f}}')
    return out


def script(o):
    class J:
        pass
    j = J()
    j.time, j.setup, j.views = o.time, None, []
    # 舞納めの広場を空ける（木は脇へ）
    L = [x.replace('spruce 34 -60 18', 'spruce 56 -60 30').replace('spruce 38 -60 2', 'spruce 58 -60 0') for x in jutsu_movie.script(j, []).splitlines()[:-1]]
    for o.kind, v in [(k, v) for k in o.kinds for v in o.views]:
        L += ['cam off', D + 'restore', 'cmd kill @e[type=!player]', f'cmd tp @s 0.5 {G} 0.5 -90 3', 'cmd ninkai keshin end', 'cmd ninkai keshin learn', 'cmd ninkai keshin full', 'cmd ninkai chakra 9999', 'cmd ninkai cooldown reset', 'cmd effect clear @s',
              'cmd effect give @s minecraft:resistance 1000000 4 true', 'cmd item replace entity @s weapon.mainhand with air']
        if SCHOOL[o.kind][1]:
            L += [D + 'select ninkai:' + SCHOOL[o.kind][1]]
        L += [*husks(9), *husks(31, 4, 2.2, mid=12), 'view first' if v == 'fp' else 'view back', 'hud on', 'look -90 2', 'fast 60', f'film start {o.kind}.{v} {20 if o.draft else 60}', 'wait 10']
        for p in o.parts:
            if p == 'open':
                L += ['key tap key.ninkai.keshin', f'wait {LEN[p]}'] if 'open' in o.parts else []
            elif p == 'combo':
                L += ['key tap key.attack', 'wait 11', 'key tap key.attack', 'wait 11', 'key tap key.attack', f'wait {LEN[p] - 22}']
            elif p == 'dash':
                L += ['key down key.forward', 'wait 8', 'key tap key.ninkai.dash', 'wait 16', 'key up key.forward', 'key down key.right', 'wait 3', 'key tap key.ninkai.dash', 'wait 12', 'key up key.right', f'wait {LEN[p] - 39}']
            elif p == 'guard':
                L += [f'cmd execute at @s run summon skeleton ~15 {G} ~2 {{Rotation:[90f,0f],PersistenceRequired:1b,HandItems:[{{id:"minecraft:bow",count:1}},{{}}],attributes:[{{id:"minecraft:generic.max_health",base:300d}}],Health:300f}}', 'key down key.ninkai.guard', 'wait 8',
                      f'cmd execute at @s run summon arrow ~9 ~2.2 ~ {{Motion:[-2.2d,0.05d,0.0d]}}', 'wait 10', f'cmd execute at @s run summon arrow ~9 ~2.6 ~1 {{Motion:[-2.2d,0.05d,-0.2d]}}', 'wait 8', f'cmd execute at @s run summon small_fireball ~8 ~1.6 ~ {{Motion:[-1.0d,0.0d,0.0d],acceleration_power:0.1d}}', f'wait {LEN[p] - 34}',
                      'key up key.ninkai.guard', 'wait 8']
            elif p == 'cast' and SCHOOL[o.kind][1]:
                L += [D + 'press ninkai:' + SCHOOL[o.kind][1], 'wait 8', D + 'release', f'wait {LEN[p] - 8}']
            elif p == 'mai':
                L += ['key tap key.ninkai.keshin', f'wait {LEN[p]}']
        L += ['film stop', D + 'cancel', 'fast 60']
    return '\n'.join(L + ['quit']) + '\n'


def finish(o, v):
    b = f'{o.out}/{o.kind}.{v}'
    if not os.path.exists(b + '.mkv'):
        return print('撮れていない:', b)
    w, h = 480, 270
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', b + '.mkv', '-vf', f'fps=20,scale={w}:{h}', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], capture_output=True).stdout
    f = np.frombuffer(raw, np.uint8).reshape(-1, h, w, 3)
    pics = []
    for t in range(o.first, min(o.to, len(f) - 11), o.each):
        im = Image.fromarray(f[t + 10])
        ImageDraw.Draw(im).text((6, 4), f'{v} {t}', fill='white', stroke_width=2, stroke_fill='black')
        pics.append(np.asarray(im))
    for n, a in enumerate(range(0, len(pics), 40)):
        q = pics[a:a + 40]
        q += [np.zeros((h, w, 3), np.uint8)] * (-len(q) % 5)
        Image.fromarray(np.concatenate([np.concatenate(q[i:i + 5], 1) for i in range(0, len(q), 5)], 0)).save(f'{b}.{n + 1}.jpg', quality=88)
        print('一覧:', f'{b}.{n + 1}.jpg')
    if o.draft:
        os.replace(b + '.mkv', b + '.draft.mkv')
        return
    sec = float(subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', b + '.mkv'], capture_output=True, text=True).stdout or 0)
    r = subprocess.run([sys.executable, ROOT + '/tools/dev/film_audio.py', o.out, f'{o.kind}.{v}', f'{sec:.3f}', b + '.wav'], capture_output=True, text=True)
    a = ['-i', b + '.wav', '-map', '0:v', '-map', '1:a', '-c:a', 'aac', '-b:a', '160k'] if r.returncode == 0 else []
    if not a:
        print('音を付けられなかった:', r.stderr[-400:])
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', b + '.mkv', *a, '-r', '60', '-c:v', 'libx264', '-preset', 'fast', '-crf', '20', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', b + '.mp4'], check=True)
    print('動画:', b + '.mp4')
    for x in ('.wav', '.mkv'):
        os.path.exists(b + x) and os.remove(b + x)


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('out')
    a.add_argument('kind')
    a.add_argument('--views', default='tp,fp')
    a.add_argument('--parts', default='open,combo,dash,guard,cast,mai')
    for k, v in dict(time=6000, each=4, to=9999).items():
        a.add_argument('--' + k, type=int, default=v)
    a.add_argument('--from', dest='first', type=int, default=0)
    a.add_argument('--draft', action='store_true')
    a.add_argument('--size')
    a.add_argument('--server', action='store_true', help='専用サーバーへつないで撮る（同期の確かめ）')
    o = a.parse_args()
    if not os.environ.get('NK_CHILD'):
        w = ROOT + '/tools/dev/patient.sh'
        os.execv(w, [w, o.out, sys.executable, os.path.abspath(__file__), *sys.argv[1:]])
    o.views, o.parts, o.kinds = o.views.split(','), o.parts.split(','), o.kind.split(',')
    os.makedirs(o.out, exist_ok=True)
    s = os.path.join(o.out, 'movie.txt')
    open(s, 'w').write(script(o))
    n = sum(LEN[p] for p in o.parts) + 150
    r = subprocess.run([ROOT + '/tools/dev/run.sh', s, o.out, '--size', o.size or ('640x360' if o.draft else '1280x720'), '--fps', '60', '--rd', '7', '--timeout', str(min(560, 110 + len(o.kinds) * len(o.views) * n * (1 if o.draft else 3) // 8)), *(['--server'] if o.server else [])], capture_output=True, text=True)
    print('\n'.join(l for l in r.stdout.splitlines() if 'fml.toml' not in l and 'mcassetsroot' not in l)[-2500:])
    for o.kind in o.kinds:
        for v in o.views:
            finish(o, v)
    return r.returncode


if __name__ == '__main__':
    sys.exit(main())
