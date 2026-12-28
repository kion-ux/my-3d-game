#!/usr/bin/env python3
"""七忍夜叉の予告編を、本物のクライアントで音つきに撮る。

    python3 tools/dev/yasha_movie.py 出力先 shinotsuki [--draft] [--name 名前] [--each 5]

--part 4-8 とすると、その場面だけを撮り直し（ほかは早送りで通り過ぎる）、残っている前の回の場面とつなぐ。
<名前>.mp4（音つき）と <名前>.N.jpg（コマの一覧）を出す。--draft は小さめ・20fps・音なし。台本は下の STORY に、夜叉ごとに書く。
命令の返事は画面に出ない（sendCommandFeedback false）。カメラと二人の間に物が無い、平らな夜の野で撮る。
"""
import argparse
import os
import subprocess
import sys

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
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
    L += [*face(9, 4.3), 'view first', 'hud hand', 'fast 4', 'cmd ninkai yasha cue 1', 'fast 3', 'FILM', 'wait 52', 'key down key.ninkai.guard', 'wait 8', 'key up key.ninkai.guard', 'wait 6',
          'key tap key.attack', 'wait 11', 'key tap key.attack', 'wait 11', 'key tap key.attack', 'wait 22', 'CUT']
    # 打ち合い: 横から
    L += ['view back', 'hud off', 'cmd ninkai yasha cue 0', FACE.format(14), 'fast 30', *face(9, 2.4), 'fast 3', 'cam look 7.8 -58.75 5.3 7.8 -58.95 0.5', CLASH + 'auto deflect', 'cmd ninkai yasha cue 11', 'FILM', 'wait 72', 'cam look 5.1 -59.35 4.0 8.2 -58.75 0.3', CLASH + 'auto on', 'wait 46', 'CUT', CLASH + 'auto off', 'cam off']
    # 雨を止める
    L += ['cmd ninkai yasha phase 2', 'fast 82', 'cmd ninkai yasha cue 0', *face(9, 4.4), 'fast 12', *face(9, 4.4), 'cmd ninkai yasha cue 2', 'fast 4', 'cam look 6.6 -58.75 2.8 9 -58.65 0.7', 'FILM', 'wait 34', 'view first', 'cam off', 'hud hand', 'key down key.right', 'wait 12', 'key up key.right', 'wait 26',
          'view back', 'hud off', 'cam look 7.1 -58.55 6.9 7 -58.9 0.6', 'wait 40', 'CUT']
    # 笠が雨にさらわれ、目が開く。雨が昇りはじめる
    L += ['cmd ninkai yasha cue 0', *face(9, 4.4), 'fast 30', 'cam off', 'FILM', 'cmd ninkai yasha phase 3', 'wait 104', 'CUT']
    # 逆さ雨: 水を斬り上げ、輪のすぼむ所から水の太刀が昇る。右へ歩いて抜ける
    L += ['fast 8', 'cmd ninkai yasha cue 0', *face(9, 6), 'fast 3', 'cmd ninkai yasha cue 4', 'fast 6', 'cam look 6.6 -59.2 2.9 9 -58.4 0.6', 'FILM', 'wait 26', 'view first', 'cam off', 'hud hand', 'wait 8', 'key down key.right', 'wait 40', 'key up key.right', 'CUT', 'view back', 'hud off']
    # 十二打。昇る雨の中で、息もつかずに弾き合う
    L += ['cmd ninkai yasha cue 0', FACE.format(14), 'fast 54', *face(9, 2.4), 'fast 3', *face(9, 2.4), 'cam look 6.0 -59.5 3.9 8.1 -58.62 0.4', CLASH + 'auto deflect', 'cmd ninkai yasha cue 5', 'FILM', 'wait 34', 'cam glide 10 look 8.6 -58.5 5.2 7.9 -58.85 0.5', 'wait 48', 'CUT', CLASH + 'auto off', 'cam off']
    # 最後の一太刀。雲が消え、水が鏡になる。鯉口の音だけで弾く
    L += ['fast 20', 'cmd ninkai yasha cue 0', *face(9, 5), 'fast 4', 'cmd ninkai yasha cue 6', 'fast 40', 'cam look 5.9 -59.6 5.4 8.0 -58.9 -2', 'FILM', 'wait 30', 'view first', 'cam off', 'hud hand', 'wait 50', 'key down key.ninkai.guard', 'wait 9', 'key up key.ninkai.guard', 'wait 22', 'CUT', 'view back', 'hud off']
    # 別れ
    L += [*face(9, 3.4), 'fast 52', 'cam look 6.1 -58.55 2.6 9.25 -58.75 2.1', 'FILM', 'wait 70', 'cam look 6.5 -59.3 5.6 7.4 -55.9 -4', 'wait 54', 'CUT']
    return L


def daishoubou():
    PLAY = 'call dev.kiso.ninkai.dev.yasha.DaiDebug#play '
    # 影が落ち、鐘が落ち、静まり、持ち上がる（158）。カット割りが自分で進む
    L = ['fast 2', 'cmd ninkai yasha come komon', 'fast 34', 'FILM', 'wait 178', 'CUT', 'cam off', 'cmd ninkai yasha phase 1', 'cmd ninkai yasha cue 0', 'fast 30']
    # 撞く。低い輪を跳び、高い輪をしゃがみ、拍で撞き返す
    L += [*face(9, 6.5), 'fast 4', PLAY + 'yoke', 'cmd ninkai yasha cue 1', 'fast 18', 'cam look 3.6 -59.45 6.4 6.6 -58.7 0.2', 'FILM', 'wait 46', 'view first', 'cam off', 'hud hand', 'wait 62', 'view back', 'hud off', 'cam look 2.6 -58.6 5.6 6.8 -58.5 0.4', 'wait 76', 'CUT', PLAY + 'off', 'cam off']
    # 振り回す。頭の上を過ぎる
    L += ['cmd ninkai yasha cue 0', *face(9, 6), 'fast 40', *face(9, 6), PLAY + 'on', 'cmd ninkai yasha cue 2', 'fast 24', 'cam look 9.6 -59.4 9.6 8.4 -57.7 0.5', 'FILM', 'wait 44', 'view first', 'cam off', 'hud hand', 'wait 62', 'view back', 'hud off', 'cam look 1.6 -59.3 5.2 7.0 -58.2 0.4', 'wait 34', 'CUT', PLAY + 'off', 'cam off']
    # 灯がともる
    L += ['cmd ninkai yasha cue 0', *face(9, 6), 'fast 30', 'FILM', 'cmd ninkai yasha phase 2', 'wait 82', 'CUT']
    # 伏せ鐘。中で三度打って、弾け飛ぶ
    L += ['cmd ninkai yasha cue 0', *face(9, 6), 'fast 20', PLAY + 'caught', 'cmd ninkai yasha cue 3', 'fast 6', 'cam look 5.8 -59.5 5.6 7.0 -57.0 0.5', 'FILM', 'wait 26', 'CUT', 'fast 22', 'view first', 'cam off', 'hud hand', 'FILM', 'wait 112', 'view back', 'hud off', 'cam look 2.0 -59.2 6.0 5.6 -57.8 0.4', 'wait 30', 'CUT', PLAY + 'off', 'cam off']
    # 額で割る。雪
    L += ['cmd ninkai yasha cue 0', *face(9, 6), 'fast 40', 'FILM', 'cmd ninkai yasha phase 3', 'wait 106', 'CUT']
    # 百八
    L += ['cmd ninkai yasha cue 0', *face(9, 6), 'fast 6', PLAY + 'yoke', 'cmd ninkai yasha cue 5', 'fast 40', 'view first', 'hud hand', 'FILM', 'wait 60', 'view back', 'hud off', 'cam look 4.4 -56.4 7.4 7.4 -59.2 0.4', 'wait 50', 'CUT', PLAY + 'off', 'cam off']
    # 太鼓は四つで消える。八つ目を、共に打つ。拍ごとのカット割りは DaiDebug#kazoe が持つ
    L += ['cmd ninkai yasha cue 0', *face(9, 5), 'fast 30', *face(9, 5), 'hud hand', 'call dev.kiso.ninkai.dev.yasha.DaiDebug#kazoe', 'cmd ninkai yasha cue 6', 'fast 62', 'cam look 4.2 -59.6 7.2 7.0 -57.4 -0.6', 'FILM', 'cam glide 60 look 4.6 -59.4 6.4 7.2 -57.2 -0.6', 'wait 220', 'CUT', PLAY + 'off', 'hud off']
    # 初日の出。カット割りは芝居が自分で持つ
    L += ['cam off', 'FILM', 'wait 216', 'CUT']
    return L


def dai(cue, phase, gap, *shots):
    """大鐘坊の奥義ひとつ。shots=[(撮り方の命令, 待ち)…]"""
    def f():
        L = ['fast 2', 'cmd ninkai yasha come komon', 'fast 200', f'cmd ninkai yasha phase {phase}', 'cmd ninkai yasha cue 0', 'fast 110', 'cmd ninkai yasha cue 0', *face(9, gap), 'fast 30', *face(9, gap), 'fast 3', 'wait 24', f'cmd ninkai yasha cue {cue}', 'FILM']
        for c, w in shots:
            L += [*([c] if isinstance(c, str) else c), f'wait {w}']
        return L + ['CUT']
    return f


DAI = 'call dev.kiso.ninkai.dev.yasha.DaiDebug#play '

def migaru(star='donrou'):
    """七人に共通の身のこなし（Migaru 100〜111）を、番号の順に横から"""
    L = [f'cmd ninkai yasha come {star} quick', 'fast 130', 'cmd ninkai yasha cue 0', 'fast 10']
    for n, gap, wait in ((60, 3, 20), (61, 3, 18), (62, 3, 22), (63, 4, 24), (64, 4, 24), (65, 3, 28), (66, 3, 30), (67, 6, 26), (68, 7, 30)):
        L += ['cam off', *face(8, gap), 'fast 6', 'cam look 5.6 -58.7 7.2 6.2 -58.7 0.5' if n != 67 else 'cam look 3.6 -58.7 7.2 4.6 -58.7 0.5', 'FILM', 'wait 3', f'cmd ninkai yasha cue {n}', f'wait {wait}', 'CUT', 'fast 12']
    # 空中戦。挑む者は高く跳んでいる
    L += ['cam off', *face(8, 4), 'fast 6', 'cam look 5.8 -58.9 8.6 6.0 -56.8 0.5', CLASH + 'auto deflect', 'FILM', 'cmd effect give @p minecraft:levitation 1 12 true', 'wait 9', 'cmd ninkai yasha cue 69', 'wait 80', 'CUT', CLASH + 'auto off', 'cam off']
    return L


def waza():
    """篠突のA級の技・返し・遠間の手。1 雨燕 2 八重時雨 3 音置き 4 水走り 5 三羽 6〜9 返し"""
    L = ['cmd ninkai yasha come donrou quick', 'fast 130', 'cmd ninkai yasha cue 0', 'fast 10']
    # 群れの雨燕。カットの後、三羽目までは後ろから、終いの一羽は横から
    L += ['cam off', *face(8, 7), 'fast 8', 'FILM', 'cmd ninkai yasha cue 35', 'wait 96', 'cam look 3.4 -58.3 6.4 4.6 -58.0 0.2', 'wait 66', 'CUT', 'fast 60', 'cmd ninkai yasha cue 0']
    # 八重時雨。波紋の本物を待ち、刃まで
    L += ['cam off', *face(8, 5), 'fast 30', *face(8, 5), 'fast 4', 'FILM', 'cmd ninkai yasha cue 36', 'wait 86', 'cam look 1.0 -55.2 7.4 3.0 -59.4 0.5', 'wait 100', 'CUT', 'cam off', 'fast 60', 'cmd ninkai yasha cue 0']
    # 音置き。一人称で、高いか低いかを見る
    L += ['cam off', *face(8, 5), 'fast 30', *face(8, 5), 'fast 4', 'FILM', 'cmd ninkai yasha cue 37', 'wait 42', 'cam look -1.0 -58.2 6.6 2.6 -58.9 0.5', 'wait 52', 'view first', 'cam off', 'hud hand', 'wait 60', 'CUT', 'view back', 'hud off', 'fast 60', 'cmd ninkai yasha cue 0']
    L += ['cam off', *face(9, 9), 'fast 20', *face(9, 9), 'cam look 1.6 -58.6 5.4 4.8 -58.9 0.3', 'fast 3', 'FILM', 'cmd ninkai yasha cue 34', 'wait 50', 'CUT', 'fast 20', 'cmd ninkai yasha cue 0']
    L += ['cam off', *face(9, 9), 'fast 20', *face(9, 9), 'cam look 2.4 -58.8 6.4 4.4 -58.2 0.3', 'fast 3', 'FILM', 'cmd ninkai yasha cue 45', 'wait 64', 'CUT', 'fast 20', 'cmd ninkai yasha cue 0']
    for n, gap, wait in ((30, 2.8, 34), (31, 2.6, 36), (32, 2.6, 40), (33, 4.4, 46)):
        L += ['cam off', *face(8, gap), 'fast 20', *face(8, gap), 'fast 3', 'cam look 5.0 -58.9 5.6 6.4 -58.6 0.5', 'FILM', 'wait 3', f'cmd ninkai yasha cue {n}', f'wait {wait}', 'CUT', 'fast 16', 'cmd ninkai yasha cue 0']
    return L


def daigi():
    """篠突のS級の技。1 銀竹林 2 雲居断ち"""
    BOT = 'call dev.kiso.ninkai.dev.yasha.YashaBot#play '
    L = ['cmd ninkai yasha come donrou quick', 'fast 130', 'cmd ninkai yasha cue 0', 'cmd ninkai yasha phase 2', 'fast 90', 'cmd ninkai yasha cue 0', 'fast 10']
    L += ['cam off', *face(8, 6), 'fast 30', *face(8, 6), 'fast 4', BOT + 'dance', 'FILM', 'cmd ninkai yasha cue 38', 'wait 116', 'cam look -1.4 -55.6 8.6 4.6 -58.6 0.5', 'wait 32', 'view first', 'cam off', 'hud hand', 'wait 84', 'view back', 'hud off', 'wait 94', 'CUT', BOT + 'off', 'fast 60', 'cmd ninkai yasha cue 0']
    L += ['cmd ninkai yasha phase 3', 'fast 120', 'cmd ninkai yasha cue 0', 'fast 10', 'cam off', *face(8, 6), 'fast 30', *face(8, 6), 'fast 4', BOT + 'dance', 'FILM', 'cmd ninkai yasha cue 39', 'wait 122', 'view first', 'hud hand', 'wait 46', 'view back', 'hud off', 'wait 180', 'CUT', BOT + 'off', 'fast 30']
    return L


STORY = dict(waza=(waza, 15700), daigi=(daigi, 15700), migaru=(migaru, 15700), shinotsuki=(shinotsuki, 15700), daishoubou=(daishoubou, 13200))
# 大鐘坊の奥義ひとつずつ（確かめ用）
STORY['dai.koma'] = (dai(31, 1, 7, ('cam off', 90), (['view first', 'hud hand', DAI + 'koma'], 110), (['view back', 'hud off'], 60)), 13200)

STORY['dai.kodama'] = (dai(32, 1, 8, ('cam off', 92), (['view first', 'hud hand', DAI + 'nomase'], 60), (['view back', 'hud off'], 130)), 13200)

STORY['dai.jidai'] = (dai(33, 2, 8, ('cam off', 74), ([DAI + 'noru'], 60), (['view first', 'hud hand'], 34), (['view back', 'hud off'], 110)), 13200)


STORY['dai.nanae'] = (dai(34, 2, 9, ('cam off', 78), (['view first', 'hud hand', DAI + 'on'], 60), (['view back', 'hud off'], 262)), 13200)
STORY['dai.nanae_naru'] = (dai(34, 2, 9, ('cam off', 74), (['hud hand', DAI + 'narasu'], 250)), 13200)


def gaeshi():
    """返し三つと、受け。横から"""
    L = ['fast 2', 'cmd ninkai yasha come komon', 'fast 200', 'cmd ninkai yasha phase 1', 'cmd ninkai yasha cue 0', 'fast 110']
    for n, gap, wait in ((21, 2.6, 40), (22, 3, 44), (23, 4, 44), (90, 3, 60), (66, 3, 30), (68, 7, 32), (65, 3, 28)):
        L += ['cam off', 'cmd ninkai yasha cue 0', *face(9, gap), 'fast 40', *face(9, gap), 'fast 4', 'cam look 7.2 -58.7 7.4 7.8 -58.5 0.5', 'FILM', 'wait 3', f'cmd ninkai yasha cue {n}', f'wait {wait}', 'CUT']
    return L


STORY['dai.gaeshi'] = (gaeshi, 13200)


def run(*a):
    return subprocess.run(a, capture_output=True, text=True)


def kyoku(o, b, i, at, bed):
    """区切り i で鳴っていた曲の音量だけを写し取り、記録からは外す。曲はカットをまたいで一本で流す"""
    t, memo = f'{b}.{i}.sounds.tsv', f'{b}.{i}.kyoku.tsv'
    keep, mine = [], {}
    # 前の回につないだ時に外した曲の行は、控えから思い出す
    if os.path.exists(memo) and os.path.getmtime(memo) >= os.path.getmtime(t):
        mine = dict(l.rstrip('\n').split('\t') for l in open(memo, encoding='utf-8'))
    for l in open(t, encoding='utf-8'):
        r = l.rstrip('\n').split('\t')
        if '\tminecraft:music' in l:
            continue
        if '.kyoku.' in r[1] and r[-1].startswith('loop'):
            mine[r[-1][4:].strip(':')] = r[2]
            continue
        keep.append(l)
    open(t, 'w', encoding='utf-8').writelines(keep)
    open(memo, 'w', encoding='utf-8').writelines(f'{k}\t{v}\n' for k, v in mine.items())
    for l in open(f'{b}.{i}.loops.tsv', encoding='utf-8'):
        r = l.split('\t')
        if r[1] in mine:
            bed.setdefault(mine[r[1]], []).append((at + float(r[0]), float(r[2])))


def lay(o, bed, sec):
    """曲の床。同じ曲は、間が空いても続きから"""
    import film_audio as F
    out = np.zeros((int(sec * F.SR), 2))
    for path, g in bed.items():
        x, g = F.ogg(f'{o.out}/sounds/{path}'), np.array(sorted(g))
        t = np.arange(len(out)) / F.SR
        v = np.interp(t, g[:, 0], g[:, 1], left=0, right=0)
        # 次に鳴るまで 1.5 秒より空く所は黙る
        for p, q in zip(g[:-1, 0], g[1:, 0]):
            if q - p > 1.5:
                v[(t > p) & (t < q)] = 0
        w = int(.12 * F.SR)
        v = np.convolve(v, np.ones(w) / w, 'same')
        on = v > 1e-4
        ph = np.cumsum(on) % len(x)
        out += x[ph] * (v * on)[:, None]
    return out


def finish(o, b, n):
    """区切りごとに音を付け、一本につなぐ"""
    w, h = 480, 270
    pics, at, clips, bed, clock = [], 0, [], {}, 0.0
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
        kyoku(o, b, i, clock, bed)
        clock += sec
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
    g += ''.join(f'[v{i}][a{i}]' for i in range(len(clips))) + f'concat=n={len(clips)}:v=1:a=1[v][z];[z][{2 * len(clips)}:a]amix=inputs=2:duration=first:normalize=0[q];[q]afade=t=out:st={at / 20 - 1.0:.2f}:d=1.0,alimiter=limit=0.8:level=disabled[a]'
    import film_audio as F
    F.save(b + '.kyoku.wav', lay(o, bed, clock))
    a += ['-i', b + '.kyoku.wav']
    r = run('ffmpeg', '-v', 'error', '-y', *a, '-filter_complex', g, '-map', '[v]', '-map', '[a]', '-r', '60', '-c:v', 'libx264', '-preset', 'slow', '-crf', '19', '-pix_fmt', 'yuv420p', '-c:a', 'aac', '-b:a', '160k', '-movflags', '+faststart', b + '.mp4')
    print('動画:' if not r.returncode else r.stderr[-600:], b + '.mp4')


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('out')
    a.add_argument('who', choices=STORY)
    a.add_argument('--name')
    a.add_argument('--each', type=int, default=5)
    a.add_argument('--draft', action='store_true')
    a.add_argument('--part', help='撮る場面の番号（4-8 など）')
    o = a.parse_args()
    if not os.environ.get('NK_CHILD'):
        w = ROOT + '/tools/dev/patient.sh'
        os.execv(w, [w, o.out, sys.executable, os.path.abspath(__file__), *sys.argv[1:]])
    os.makedirs(o.out, exist_ok=True)
    name = o.name or o.who
    fn, time = STORY[o.who]
    body, n, cut = [], 0, 0
    p, q = map(int, o.part.split('-')) if o.part else (0, 99)
    for x in fn():
        # 撮らない場面は、同じ手順のまま描かずに早送りする
        on = p <= cut <= q
        if x == 'FILM':
            x, n = f'film start {name}.{n} {20 if o.draft else 60}', n + 1
            if not on:
                continue
        elif x == 'CUT':
            x, cut = 'film stop', cut + 1
            if not on:
                continue
        elif not on and x.startswith(('cam ', 'key ')):
            # 早送りの中で押すと、構えが解けないまま残る
            continue
        elif not on and x.startswith('wait '):
            x = 'fast' + x[4:]
        body.append(x)
        if cut > q:
            break
    s = os.path.join(o.out, 'movie.txt')
    open(s, 'w').write('\n'.join([*stage(time), *body, 'quit']) + '\n')
    r = subprocess.run([ROOT + '/tools/dev/run.sh', s, o.out, '--size', '640x360' if o.draft else '1280x720', '--fps', '60', '--rd', '7', '--timeout', '900'])
    finish(o, os.path.join(o.out, name), n)
    sys.exit(r.returncode)


if __name__ == '__main__':
    main()
