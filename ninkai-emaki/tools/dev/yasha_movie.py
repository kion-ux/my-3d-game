#!/usr/bin/env python3
"""七忍夜叉の予告編を、本物のクライアントで音つきに撮る。

    python3 tools/dev/yasha_movie.py 出力先 shinotsuki [--draft] [--name 名前] [--each 5]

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
    return ['world flat gamemode=survival difficulty=normal', 'cmd gamerule sendCommandFeedback false', 'cmd gamerule doDaylightCycle false', 'cmd gamerule doMobSpawning false', 'cmd gamerule doWeatherCycle false', 'cmd weather clear',
            f'cmd time set {time}', 'cmd kill @e[type=!player]', f'cmd tp @s 0.5 {G} 0.5 -90 2', 'cmd item replace entity @s weapon.mainhand with ninkai:katana', 'cmd effect give @s minecraft:resistance 1000000 3 true',
            'cmd effect give @s minecraft:saturation 1000000 1 true', 'key tap key.ninkai.mode', 'view back', 'hud off', 'fast 60']


def face(x, gap, z=0.5):
    """夜叉を x に、挑む者をその gap ブロック西に。どちらも相手を向く"""
    return [f'cmd tp @e[type=ninkai:yasha,limit=1] {x} {G} {z} 90 0', f'cmd tp @p {x - gap} {G} {z} -90 2']


# 夜叉の目の前 n ブロックに、向き合って立つ
FACE = 'cmd execute as @e[type=ninkai:yasha,limit=1] at @s run tp @p ^ ^ ^{} facing entity @s'


def shinotsuki():
    # 果たし状が燃える
    L = ['cam look 3.1 -58.45 2.5 1.0 -58.65 0.35', 'fast 2', 'FILM', 'cmd ninkai yasha come donrou', 'wait 27', 'cam look -2.6 -58.9 1.9 8 -58.2 -1.5', 'wait 18', 'cam off']
    # 登場（168）はカット割りが自分で進む
    L += ['wait 162', 'CUT', 'fast 9', 'cam look 10.0 -58.75 2.9 13.6 -58.8 1.25', 'fast 6', 'FILM', 'wait 62', 'CUT', 'cam off', 'cmd ninkai yasha phase 1', 'cmd ninkai yasha cue 0', FACE.format(14), 'fast 26']
    # 一人称の居合。音で弾き、三太刀返す
    L += [*face(20.5, 4.3), 'view first', 'hud hand', 'fast 4', 'cmd ninkai yasha cue 1', 'fast 3', 'FILM', 'wait 52', 'key down key.ninkai.guard', 'wait 8', 'key up key.ninkai.guard', 'wait 6',
          'key tap key.attack', 'wait 11', 'key tap key.attack', 'wait 11', 'key tap key.attack', 'wait 22', 'CUT']
    # 打ち合い: 横から
    L += ['view back', 'hud off', 'cmd ninkai yasha cue 0', FACE.format(14), 'fast 30', *face(20.5, 2.4), 'fast 3', 'cam look 19.3 -58.75 5.3 19.3 -58.95 0.5', CLASH + 'auto deflect', 'cmd ninkai yasha cue 11', 'FILM', 'wait 72', 'cam look 16.6 -59.35 4.0 19.7 -58.75 0.3', CLASH + 'auto on', 'wait 46', 'CUT', CLASH + 'auto off', 'cam off']
    # 雨を止める
    L += ['cmd ninkai yasha phase 2', 'fast 82', 'cmd ninkai yasha cue 0', *face(20.5, 4.4), 'fast 12', *face(20.5, 4.4), 'cmd ninkai yasha cue 2', 'fast 4', 'cam look 18.1 -58.75 2.8 20.5 -58.65 0.7', 'FILM', 'wait 34', 'view first', 'cam off', 'hud hand', 'key down key.right', 'wait 12', 'key up key.right', 'wait 26',
          'view back', 'hud off', 'cam look 18.6 -58.55 6.9 18.5 -58.9 0.6', 'wait 40', 'CUT']
    # 別れ
    L += ['cmd ninkai yasha cue 0', *face(20.5, 3.4), 'fast 4', 'cmd ninkai yasha phase 4', 'fast 40', *face(20.5, 3.4), 'fast 46', 'cam look 17.6 -58.55 2.6 20.75 -58.75 2.1', 'FILM', 'wait 70', 'cam look 18.0 -59.3 5.6 18.9 -55.9 -4', 'wait 54', 'CUT']
    return L


STORY = dict(shinotsuki=(shinotsuki, 15700))


def run(*a):
    return subprocess.run(a, capture_output=True, text=True)


def finish(o, b, n):
    """区切りごとに音を付け、一本につなぐ"""
    w, h = 480, 270
    pics, at, clips = [], 0, []
    for i in range(n):
        m = f'{b}.{i}.mkv'
        if not os.path.exists(m):
            print('撮れていない:', m)
            continue
        raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', m, '-vf', f'fps=20,scale={w}:{h}', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], capture_output=True).stdout
        f = np.frombuffer(raw, np.uint8).reshape(-1, h, w, 3)
        for t in range(0, len(f), o.each):
            im = Image.fromarray(f[t])
            ImageDraw.Draw(im).text((6, 4), f'{i}:{t} ({at + t})', fill='white', stroke_width=2, stroke_fill='black')
            pics.append(np.asarray(im))
        at += len(f)
        if o.draft:
            continue
        sec = float(run('ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', m).stdout or 0)
        # ゲームの曲は映像に入れない
        t = f'{b}.{i}.sounds.tsv'
        rows = [l for l in open(t, encoding='utf-8') if '\tminecraft:music' not in l]
        open(t, 'w', encoding='utf-8').writelines(rows)
        r = run(sys.executable, ROOT + '/tools/dev/film_audio.py', o.out, f'{os.path.basename(b)}.{i}', f'{sec:.3f}', f'{b}.{i}.wav')
        if r.returncode:
            print('音を付けられなかった:', r.stderr[-400:])
        clips.append((m, f'{b}.{i}.wav', sec))
    for i, a in enumerate(range(0, len(pics), 30)):
        q = pics[a:a + 30]
        q += [np.zeros((h, w, 3), np.uint8)] * (-len(q) % 5)
        Image.fromarray(np.concatenate([np.concatenate(q[j:j + 5], 1) for j in range(0, len(q), 5)], 0)).save(f'{b}.s{i + 1}.jpg', quality=88)
        print('一覧:', f'{b}.s{i + 1}.jpg')
    print('長さ:', at / 20, '秒')
    if o.draft or not clips:
        return
    a, g = [], ''
    for i, (m, s, sec) in enumerate(clips):
        a += ['-i', m, '-i', s]
        g += f'[{2 * i}:v]setpts=PTS-STARTPTS[v{i}];[{2 * i + 1}:a]asetpts=PTS-STARTPTS,afade=t=in:d=0.03,afade=t=out:st={sec - .04:.3f}:d=0.04[a{i}];'
    g += ''.join(f'[v{i}][a{i}]' for i in range(len(clips))) + f'concat=n={len(clips)}:v=1:a=1[v][q];[q]afade=t=out:st={at / 20 - 1.0:.2f}:d=1.0,alimiter=limit=0.95[a]'
    r = run('ffmpeg', '-v', 'error', '-y', *a, '-filter_complex', g, '-map', '[v]', '-map', '[a]', '-r', '60', '-c:v', 'libx264', '-preset', 'slow', '-crf', '19', '-pix_fmt', 'yuv420p', '-c:a', 'aac', '-b:a', '160k', '-movflags', '+faststart', b + '.mp4')
    print('動画:' if not r.returncode else r.stderr[-600:], b + '.mp4')


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('out')
    a.add_argument('who', choices=STORY)
    a.add_argument('--name')
    a.add_argument('--each', type=int, default=5)
    a.add_argument('--draft', action='store_true')
    o = a.parse_args()
    if not os.environ.get('NK_CHILD'):
        w = ROOT + '/tools/dev/patient.sh'
        os.execv(w, [w, o.out, sys.executable, os.path.abspath(__file__), *sys.argv[1:]])
    os.makedirs(o.out, exist_ok=True)
    name = o.name or o.who
    fn, time = STORY[o.who]
    body, n = [], 0
    for x in fn():
        if x == 'FILM':
            x, n = f'film start {name}.{n} {20 if o.draft else 60}', n + 1
        body.append('film stop' if x == 'CUT' else x)
    s = os.path.join(o.out, 'movie.txt')
    open(s, 'w').write('\n'.join([*stage(time), *body, 'quit']) + '\n')
    r = subprocess.run([ROOT + '/tools/dev/run.sh', s, o.out, '--size', '640x360' if o.draft else '1280x720', '--fps', '60', '--rd', '7', '--timeout', '580'])
    finish(o, os.path.join(o.out, name), n)
    sys.exit(r.returncode)


if __name__ == '__main__':
    main()
