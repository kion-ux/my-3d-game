"""曲"""
from band import Band
from nksound import sound
from score import *


@sound('music.battle', ja='戦の調べ', en='Music: battle', stream=True, loop=True, q=5, field='music')
def _(k):
    """戦: 8小節の導入 → 主題 → 掛け合い → 主題（厚く）。輪になる"""
    b = Band(150, 40)
    for bar in range(40):
        sec, i = bar // 8, bar % 8
        root = ROOTS[i]
        if sec == 0:
            groove(b, bar, .9, 1 if i >= 2 else 0)
            riff(b, bar, i)
            if i >= 4:
                chug(b, bar, 'D2' if i != 7 else 'Eb2', .8)
        elif sec in (1, 4):
            groove(b, bar, 1, 1 + (i == 7))
            chug(b, bar, root)
            if i % 2:
                riff(b, bar, i, .6)
        elif sec == 2:
            # 掛け合い: 三味線と琴が半小節ずつ
            groove(b, bar, .8, 1 if i % 2 else 0)
            chug(b, bar, ['D2', 'D2', 'Eb2', 'Eb2', 'G2', 'G2', 'Bb1', 'C2'][i], .75, hold=i % 2 == 0)
            for x, nm in RIFF[i % 4]:
                (b.shamisen if (x < 2) == (i % 2 == 0) else b.koto)(bar * 4 + x, nm if (x < 2) == (i % 2 == 0) else nm[:-1] + '5', .25, .85)
        else:
            # 引く: 太鼓だけが残り、尺八が長く鳴る
            groove(b, bar, .7, 0)
            b.pad(bar * 4, ['D3', 'A3'] if i % 4 < 2 else ['Eb3', 'Bb3'] if i % 4 == 2 else ['D3', 'G3'], 4, .9)
            for q in range(8):
                b.koto(bar * 4 + q / 2, ['D4', 'A4', 'Eb5', 'D5', 'A4', 'Bb4', 'A4', 'G4'][q], .5, .42)
            if i >= 6:
                roll(b, bar * 4, 4, .2 + .3 * (i - 6), .5 + .5 * (i - 6))
    theme(b, 8)
    theme(b, 32, level=1.05)
    b.shaku(24 * 4, [(0, 'D5', 4, 'mv'), (4, 'Bb4', 1.5, ''), (5.5, 'A4', 2.5, 'v'), (8, 'G4', 2, 's'), (10, 'Eb4', 2, ''), (12, 'D4', 3.6, 'v'), (16, 'A4', 3, 'mv'), (19, 'Bb4', 1, ''), (20, 'D5', 4, 'sv')], .95)
    for bar in (0, 8, 16, 24, 32):
        b.crash(bar * 4, .9)
    return b.mix(loop_beats=160)
