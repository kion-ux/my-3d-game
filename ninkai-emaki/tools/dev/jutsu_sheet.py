#!/usr/bin/env python3
"""術を印から通しで撮り、コマ送りの一覧1枚にする（確認の標準形）。

    python3 tools/dev/jutsu_sheet.py 出力先 katon/hibana [katon/hitsubame …] [--views tp,fp] [--len 70] [--hold 40] [--dist 9] [--time 6000]

1段目=術者の寄り（印の終わり〜放つ姿）、2〜4段目=三人称の全体、下2段=一人称。数字は発動からの tick。1回の起動で何術でも撮れる（1術あたり約15〜20秒）。
溜め・持続の術は押し続けて --hold tick 後に離す。切替の術は最後にもう一度押して切る。術装は 左クリック3回 → F → 解除。
  --follow 20      発動の20tick後に追撃を出す
  --cam "x y z tx ty tz"  三人称カメラ。術者は (0,0,0) から +X を向く。y は地面からの高さ
  --mobs 0         的を置かない        --keep  動画(mkv, 20fps)を残す（全コマ描くので数倍遅い）        --size 960x540
"""
import argparse
import json
import os
import subprocess
import sys

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '../..'))
G = -60
D = 'call dev.kiso.ninkai.dev.CastDebug#'


def view(o, j):
    f = j['far']
    return [float(x) for x in o.cam.split()] if o.cam else [-2.5 - f * .6, 2.8 + f * .3, 5.5 + f, o.dist * .45, 1.3 + f * .15, 0]


def closeup(o, j, w, h):
    """三人称カメラから見た術者の位置に合わせた切り抜き枠"""
    q = np.array(view(o, j))
    c, t, d = q[:3], q[3:], np.array([.5, 1.05, .5]) - q[:3]
    f = (t - c) / np.linalg.norm(t - c)
    r = np.cross(f, (0, 1, 0))
    r /= np.linalg.norm(r)
    k = h / 2 / np.tan(np.radians(35)) / (d @ f)
    x, y = w / 2 + d @ r * k, h / 2 - d @ np.cross(r, f) * k
    ch = min(h, max(k * 1.8 / .5, h / 5))
    cw = ch * w / h
    x0, y0 = min(max(0, x - cw / 2), w - cw), min(max(0, y - ch / 2), h - ch)
    return tuple(round(v) for v in (x0, y0, x0 + cw, y0 + ch))


def cells(o, v, lead, total):
    """一覧に並べるコマの番号。(寄り, 全体)"""
    n = (16 if v == 'tp' else 8) if len(o.views) > 1 else 24
    close = [min(total - 1, max(0, lead + x)) for x in (-5, 0, 3, 8)] if v == 'tp' else []  # 1段目は寄り
    a, m = (lead + 1, n - 4) if v == 'tp' else (max(0, lead - 6), n)
    # 出だしは細かく、名残は粗く
    k = np.unique(np.round(a + (total - 1 - a) * np.linspace(0, 1, m) ** 1.45).astype(int))
    while len(k) < m:
        k = np.unique(np.append(k, k[-1] - (m - len(k)) * 2 - 1))
    return close, [int(x) for x in k[:m]]


def script(o, jobs):
    L = ['world flat gamemode=creative mobs=false', 'cmd gamerule doDaylightCycle false', 'cmd gamerule doWeatherCycle false', 'cmd gamerule doMobSpawning false', 'cmd gamerule doMobLoot false',
         f'cmd time set {o.time}', 'cmd ninkai learn all', 'cmd ninkai level 60', 'call dev.kiso.ninkai.dev.hud.HudDebug#set extra.notices false', f'cmd tp @s 0.5 {G} 0.5 -90 3', 'ready 200', 'key tap key.ninkai.mode']
    # 風景の手がかり: 石畳・板塀・木・水たまり
    L += [f'cmd fill -3 {G - 1} -1 30 {G - 1} 1 minecraft:dirt_path', f'cmd fill 6 {G} -9 18 {G + 3} -9 minecraft:spruce_planks', f'cmd fill 6 {G + 4} -9 18 {G + 4} -9 minecraft:deepslate_tile_slab', f'cmd fill 16 {G - 1} 4 20 {G - 1} 8 minecraft:water',
          f'cmd place feature minecraft:cherry_bees_005 23 {G} -4', f'cmd place feature minecraft:oak 21 {G} 11']
    for j in jobs:
        for v in o.views:
            L += ['cam off', D + 'restore', 'cmd kill @e[type=!player]',D + 'select ' + j['id'], f'cmd tp @s 0.5 {G} 0.5 -90 3', 'cmd ninkai chakra 9999', 'cmd ninkai cooldown reset', 'cmd effect clear @s', 'cmd effect give @s minecraft:resistance 1000000 4 true']
            for i in range(o.mobs):
                L.append(f'cmd summon husk {o.dist + (i > 0) * 2 + .5} {G} {(0, 2.5, -2.5, 5, -5)[i % 5] + .5} {{Rotation:[90f,0f],attributes:[{{id:"minecraft:generic.movement_speed",base:0.0d}},{{id:"minecraft:generic.max_health",base:300d}}],Health:300f,PersistenceRequired:1b}}')
            if v == 'fp':
                L += ['view first', 'hud on', 'look -90 3']
            else:
                q = view(o, j)
                L += ['view back', 'hud off', 'look -90 3', f'cam look {q[0]} {G + q[1]} {q[2]} {q[3]} {G + q[4]} {q[5]}']
            L.append('fast 12')
            head = len(L)
            L += ['', 'wait 1', D + 'press ' + j['id']]
            n, t = j['lead'], j['type']
            if t in ('CHARGE', 'CHANNEL'):
                L += [f'wait {n + o.hold}', D + 'release']
                rest = o.len - (o.hold if t == 'CHANNEL' else 0)
            else:
                L += ['wait 2', D + 'release', f'wait {max(1, n - 2)}']
                rest = o.len
            if o.follow:
                L += [f'wait {o.follow}', D + 'follow']
                rest -= o.follow
            if t == 'MODE':
                L += ['wait 14'] + [D + 'primary', 'wait 14'] * 3 + [D + 'special', f'wait {max(10, rest - 70)}', D + 'cancel', 'wait 14']
            elif t == 'TOGGLE':
                L += [f'wait {max(10, rest - 20)}', D + 'press ' + j['id'], 'wait 2', D + 'release', 'wait 18']
            else:
                L += [f'wait {max(10, rest)}']
            total = sum(int(x[5:]) for x in L[head:] if x.startswith('wait '))
            close, wide = j[v] = cells(o, v, j['lead'], total)
            L[head] = f'film start {j["file"]}.{v} 20' + ('' if o.keep else ' 14 ' + ','.join(map(str, sorted({*close, *wide}))))
            L += ['film stop', D + 'cancel', 'fast 30']
    return '\n'.join(L + ['quit']) + '\n'


def frames(path, w, h):
    r = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-'], capture_output=True).stdout
    return np.frombuffer(r, np.uint8).reshape(-1, h, w, 3)


def sheet(o, j, out):
    rows = []
    w, h = map(int, o.size.split('x'))
    for v in o.views:
        p = f'{out}/{j["file"]}.{v}.mkv'
        if not os.path.exists(p):
            print('撮れていない:', p)
            continue
        f = frames(p, w, h)
        close, wide = j[v]
        at = {x: x for x in range(len(f))} if o.keep else {x: q for q, x in enumerate(sorted({*close, *wide}))}
        box = closeup(o, j, w, h)
        pics = []
        for q, i in enumerate(close + wide):
            im = Image.fromarray(f[min(at[i], len(f) - 1)])
            im = im.crop(box).resize((480, 270), Image.BICUBIC) if q < len(close) else im.resize((480, 270), Image.BOX if w % 480 == 0 else Image.LANCZOS)
            ImageDraw.Draw(im).text((6, 4), f'{v} {i - j["lead"]:+d}', fill='white', stroke_width=2, stroke_fill='black')
            pics.append(np.asarray(im))
        rows += [np.concatenate(pics[q:q + 4], 1) for q in range(0, len(pics) // 4 * 4, 4)]
        if not o.keep:
            os.remove(p)
    if rows:
        Image.fromarray(np.concatenate(rows, 0)).save(f'{out}/{j["file"]}.png')
        print('一覧:', f'{out}/{j["file"]}.png')


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('out')
    a.add_argument('ids', nargs='+')
    a.add_argument('--views', default='tp,fp')
    for k, v in dict(len=70, hold=40, dist=9, time=6000, mobs=3, follow=0).items():
        a.add_argument('--' + k, type=int, default=v)
    a.add_argument('--cam')
    a.add_argument('--keep', action='store_true')
    a.add_argument('--size', default='960x540')
    o = a.parse_args()
    if not os.environ.get('NK_CHILD'): # 4分で終わらなければ一度戻る。同じコマンドで続きを待てる
        w = ROOT + '/tools/dev/patient.sh'
        os.execv(w, [w, o.out, sys.executable, os.path.abspath(__file__), *sys.argv[1:]])
    o.views = o.views.split(',')
    master = {x['id']: x for x in json.load(open(ROOT + '/tools/data/jutsu_master.json', encoding='utf-8'))}
    jobs = []
    for i in o.ids:
        x = master[i]
        far = {'E': 0, 'D': 0, 'C': 1.5, 'B': 3, 'A': 5, 'S': 8}[x['rank']]
        jobs.append(dict(id='ninkai:' + i, file=i.replace('/', '_'), type=x['type'], lead=round(len(x['signs']) * 4.6) + 1, far=far))
    os.makedirs(o.out, exist_ok=True)
    s = os.path.join(o.out, 'script.txt')
    open(s, 'w').write(script(o, jobs))
    secs = 90 + sum(len(o.views) * (o.len + o.hold + j['lead'] + 90) // 6 for j in jobs)
    r = subprocess.run([ROOT + '/tools/dev/run.sh', s, o.out, '--size', o.size, '--fps', '60', '--rd', '5', '--timeout', str(min(560, secs))], capture_output=True, text=True)
    print('\n'.join(l for l in r.stdout.splitlines() if 'fml.toml' not in l and 'mcassetsroot' not in l)[-3000:])
    for j in jobs:
        sheet(o, j, o.out)
    return r.returncode


if __name__ == '__main__':
    sys.exit(main())
