"""紹介映像の曲。場面の割り付け（小節）を受け取り、場面ごとの表情で組み立てる。

  python3 trailer.py 割り付け.json 出力.wav      割り付け = {"場面名": [始まりの小節, 小節数], …, "hits": [小節, …]}
"""
import json
import sys
import wave

import numpy as np
from band import Band, SR
from score import *


def compose(plan):
    hits = plan.pop('hits', [])
    total = max(a + n for a, n in plan.values())
    b = Band(150, total, tail=4.5)
    at = lambda k: plan.get(k, (None, 0))
    # 題字: 尺八ひとり。最後の拍へ向けて太鼓が迫る
    o, n = at('title')
    if o is not None:
        o *= 4
        b.rin(o, 'D5', 1)
        b.pad(o, ['D2', 'A2', 'D3'], n * 4 - .5, 1)
        b.shaku(o + .5, [(0, 'A4', 2.2, 'mv'), (2.2, 'Bb4', .5, ''), (2.7, 'A4', 1.1, ''), (3.8, 'G4', .5, ''), (4.3, 'Eb4', .6, ''), (4.9, 'D4', 2.0, 'v')], 1.1)
        for x, nm in ((0, 'D4'), (1, 'A4'), (2, 'Eb5'), (2.5, 'D5'), (4, 'G4'), (4.5, 'A4'), (5, 'D5')):
            b.koto(o + x, nm, 1.5, .55)
        b.taiko(o, .7)
        b.taiko(o + 4, .5)
        roll(b, o + n * 4 - 2, 2, .15, .9)
        b.swell(o + n * 4 - 2, 2, .8)
    # 駆ける場面: 主題は最初の火遁の途中から始まり、場面をまたいで流れる
    body = [k for k in ('fire_fp', 'fire_tp', 'run', 'rock', 'wind', 'tai') if k in plan]
    first, last = at(body[0])[0], at(body[-1])[0] + at(body[-1])[1]
    for bar in range(first, last):
        i = bar - first
        lead = i < 2
        root = ROOTS[(i - 2) % 8]
        groove(b, bar, .75 if lead else 1, 0 if i == 0 else 2 if (i - 2) % 8 == 7 else 1)
        if lead:
            riff(b, bar, i, 1)
        else:
            chug(b, bar, root)
            if (i - 2) % 2:
                riff(b, bar, i, .55)
        if bar == last - 1:
            roll(b, bar * 4 + 2, 2, .3, .9)
    bars = last - first - 2
    theme(b, first + 2, min(8, bars), level=1.05)
    if bars > 8:
        theme(b, first + 10, bars - 8, start=4 if bars - 8 <= 4 else 0, level=1.05)
    for k in body:
        b.crash(at(k)[0] * 4, .85)
        b.taiko(at(k)[0] * 4, 1)
    # 雷の溜め: 音を抜き、太鼓だけが灯りとともに詰まっていく
    o, n = at('bolt_fp')
    if o is not None:
        o *= 4
        b.crash(o, .7)
        b.pad(o, ['D2', 'A2', 'Eb3'], n * 4 + 3, 1.1)
        b.chug(o, 'D2', n * 4 - .5, .55, mute=False)
        for i in range(n * 4):
            b.taiko(o + i, .55 + .4 * i / (n * 4))
            if i >= n * 2:
                b.naka(o + i + .5, .7)
        b.shaku(o, [(1, 'D5', 2.5, 'm'), (3.5, 'Eb5', .5, ''), (4, 'D5', n * 4 - 4.6, 'sv')], .85)
    o, n = at('bolt_tp')
    if o is not None:
        o *= 4
        hit = hits[0] * 4 if hits else o + 4
        roll(b, o, hit - o - 1.5, .25, 1, 4, 'shime')
        roll(b, o, hit - o - 1.5, .35, 1, 2, 'taiko')
        b.swell(o, hit - o - 1.4, 1)
        # 1拍半の静寂 → 落雷
        for x in (0, .02, .045):
            b.taiko(hit + x, 1.15)
        b.crash(hit, 1.2)
        b.crash(hit + .03, .8)
        b.chug(hit, 'D2', 7.5, 1.1, mute=False)
        b.bass(hit, 'D2', 6, 1)
        b.shaku(hit + 3, [(0, 'A4', 1.5, 'm'), (1.5, 'Bb4', .5, ''), (2, 'D5', max(2, o + n * 4 - hit - 5.2), 'sv')], .95)
        for x, nm in ((4, 'D4'), (4.5, 'A4'), (5, 'Bb4'), (5.5, 'D5'), (6, 'Eb5'), (6.5, 'D5')):
            b.koto(hit + x, nm, 1.5, .7)
    # 締め: 主題の結びを全員で、鈴の余韻
    o, n = at('end')
    if o is not None:
        o *= 4
        b.crash(o, .9)
        for x, v in ((0, 1), (1.5, .8), (2.5, .9), (3, .8), (3.5, .9), (4, 1.1)):
            b.taiko(o + x, v)
        for x, nm in ((0, 'Eb2'), (2, 'C2')):
            b.chug(o + x, nm, 1.9, .95, mute=False)
            b.bass(o + x, nm, 1.8, 1)
        b.shaku(o, [(0, 'Eb4', .75, 's'), (.75, 'G4', .75, ''), (1.5, 'A4', .5, ''), (2, 'Bb4', 1, ''), (3, 'C5', 1, ''), (4, 'D5', 4.5, 'sv')], 1.1)
        b.chug(o + 4, 'D2', 6, 1.05, mute=False)
        b.bass(o + 4, 'D2', 5, 1)
        b.crash(o + 4, 1.1)
        for i, nm in enumerate(('D4', 'A4', 'D5', 'Eb5', 'G5', 'A5', 'D6')):
            b.koto(o + 4 + i * .25, nm, 2, .8)
        b.rin(o + 6, 'D5', 1)
    return b.mix(dens=1.3), b.spb


if __name__ == '__main__':
    plan = json.load(open(sys.argv[1]))
    x, _ = compose(plan)
    with wave.open(sys.argv[2], 'wb') as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((x * 32767).astype('<i2').tobytes())
    print(f'{len(x) / SR:.2f} 秒')
