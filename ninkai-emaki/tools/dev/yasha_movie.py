#!/usr/bin/env python3
"""七忍夜叉の予告編を、本物のクライアントで音つきに撮る。

    python3 tools/dev/yasha_movie.py 出力先 shinotsuki [--draft] [--name 名前] [--from 0 --to 400] [--each 5]

<名前>.mp4（音つき）と <名前>.N.jpg（コマの一覧）を出す。--draft は小さめ・20fps・音なし。台本は下の STORY に、夜叉ごとに書く。
命令の返事は画面に出ない（sendCommandFeedback false）。カメラと二人の間に物が無い、平らな夜の野で撮る。
"""
import argparse
import os
import subprocess
import sys

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '../..'))
CLASH = 'call dev.kiso.ninkai.dev.clash.ClashDebug#'
G = -60


def stage(time):
    """挑む者は原点に立ち、東（+X）を向く。夜叉は 13 ブロック東に来る"""
    return ['world flat difficulty=normal', 'cmd gamerule sendCommandFeedback false', 'cmd gamerule doDaylightCycle false', 'cmd gamerule doMobSpawning false', 'cmd gamerule doWeatherCycle false', 'cmd weather clear',
            f'cmd time set {time}', 'cmd kill @e[type=!player]', f'cmd tp @s 0.5 {G} 0.5 -90 2', 'cmd item replace entity @s weapon.mainhand with ninkai:katana', 'cmd effect give @s minecraft:resistance 1000000 3 true',
            'cmd effect give @s minecraft:saturation 1000000 1 true', 'key tap key.ninkai.mode', 'view back', 'hud off', 'fast 60']


def shinotsuki():
    L = ['cmd ninkai yasha come donrou', 'cam at -1.6 -58.2 2.6 -112 6', 'fast 4', 'FILM', 'wait 50', 'cam off', 'wait 32']
    # 登場（168）はカット割りが自分で進む
    L += ['wait 168']
    # 礼: 二人を横から
    L += ['cam at 7.2 -58.7 8.2 180 3', 'wait 74', 'cam off']
    # 一人称の居合。音で弾き、二太刀返す
    L += ['cmd tp @s 9.2 -60 0.5 -90 0', 'view first', 'hud hand', 'cmd ninkai yasha phase 1', 'wait 6', 'cmd ninkai yasha cue 1', 'wait 57', 'key down key.ninkai.guard', 'wait 5', 'key up key.ninkai.guard', 'wait 14',
          'key tap key.attack', 'wait 10', 'key tap key.attack', 'wait 10', 'key tap key.attack', 'wait 24']
    # 打ち合い: 横から
    L += ['view back', 'hud off', 'cmd ninkai yasha cue 0', 'cam orbit 5.6 70 8 1.0', CLASH + 'auto deflect', 'cmd ninkai yasha cue 11', 'wait 74', 'cam orbit 4.6 128 5 1.1', CLASH + 'auto on', 'wait 56', CLASH + 'auto off', 'cam off']
    # 雨を止める
    L += ['cmd ninkai yasha cue 2', 'cam orbit 6.4 205 14 1.1', 'wait 40', 'view first', 'cam off', 'hud hand', 'key down key.left', 'wait 9', 'key up key.left', 'wait 32', 'view back', 'hud off', 'cam orbit 7.5 60 10 1.2', 'wait 44']
    # 別れ
    L += ['cmd ninkai yasha phase 4', 'fast 78', 'cam orbit 4.4 35 3 1.1', 'wait 84']
    return L


STORY = dict(shinotsuki=(shinotsuki, 18000))


def finish(o, b):
    if not os.path.exists(b + '.mkv'):
        return print('撮れていない:', b)
    w, h = 480, 270
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', b + '.mkv', '-vf', f'fps=20,scale={w}:{h}', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], capture_output=True).stdout
    f = np.frombuffer(raw, np.uint8).reshape(-1, h, w, 3)
    pics = []
    for t in range(o.first, min(o.to, len(f)), o.each):
        im = Image.fromarray(f[t])
        ImageDraw.Draw(im).text((6, 4), str(t), fill='white', stroke_width=2, stroke_fill='black')
        pics.append(np.asarray(im))
    for i, a in enumerate(range(0, len(pics), 40)):
        q = pics[a:a + 40]
        q += [np.zeros((h, w, 3), np.uint8)] * (-len(q) % 5)
        Image.fromarray(np.concatenate([np.concatenate(q[j:j + 5], 1) for j in range(0, len(q), 5)], 0)).save(f'{b}.{i + 1}.jpg', quality=88)
        print('一覧:', f'{b}.{i + 1}.jpg')
    print('長さ:', len(f) / 20, '秒')
    if o.draft:
        return
    sec = float(subprocess.run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', b + '.mkv'], capture_output=True, text=True).stdout or 0)
    r = subprocess.run([sys.executable, ROOT + '/tools/dev/film_audio.py', o.out, os.path.basename(b), f'{sec:.3f}', b + '.wav'], capture_output=True, text=True)
    a = ['-i', b + '.wav', '-map', '0:v', '-map', '1:a', '-c:a', 'aac', '-b:a', '160k'] if r.returncode == 0 else []
    if not a:
        print('音を付けられなかった:', r.stderr[-400:])
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', b + '.mkv', *a, '-r', '60', '-c:v', 'libx264', '-preset', 'slow', '-crf', '19', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', b + '.mp4'], check=True)
    print('動画:', b + '.mp4')


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('out')
    a.add_argument('who', choices=STORY)
    a.add_argument('--name')
    a.add_argument('--each', type=int, default=5)
    a.add_argument('--from', dest='first', type=int, default=0)
    a.add_argument('--to', type=int, default=99999)
    a.add_argument('--draft', action='store_true')
    o = a.parse_args()
    if not os.environ.get('NK_CHILD'):
        w = ROOT + '/tools/dev/patient.sh'
        os.execv(w, [w, o.out, sys.executable, os.path.abspath(__file__), *sys.argv[1:]])
    os.makedirs(o.out, exist_ok=True)
    name = o.name or o.who
    fn, time = STORY[o.who]
    body = [f'film start {name} {20 if o.draft else 60}' if x == 'FILM' else x for x in fn()]
    s = os.path.join(o.out, 'movie.txt')
    open(s, 'w').write('\n'.join([*stage(time), *body, 'film stop', 'quit']) + '\n')
    r = subprocess.run([ROOT + '/tools/dev/run.sh', s, o.out, '--size', '640x360' if o.draft else '1280x720', '--fps', '60', '--rd', '7', '--timeout', '580'])
    finish(o, os.path.join(o.out, name))
    sys.exit(r.returncode)


if __name__ == '__main__':
    main()
