"""篠突の曲。尺八ひとつ。段が進むほど、雨粒（琴）が増え、最後は雨が昇るのに合わせて上へ駆ける。
約束: 木を打つ音と澄んだ金の音は入れない（囮の木鳴りと鯉口の音を、耳で聞き分ける相手だから）。"""
import numpy as np
from band import Band
from nanahoshi import *
from nksound import sound
from score import roll

SHIZUKU = ['D5', 'Eb5', 'G5', 'A5', 'Bb5', 'D6']


def music(name, ja, en):
    return sound('yasha.shino.kyoku.' + name, ja=ja, en=en, stream=True, loop=True, q=5, field='music')


@music('ichi', '篠突の調べ・雨を聴く', 'Music: Shinotsuki, listening to the rain')
def _(k):
    """一の段。間の方が長い。尺八がひと節吹いては黙り、雨だれのような琴が、忘れた頃に落ちる"""
    b, r = Band(66, 16, tail=4), np.random.default_rng(41)
    b.shaku(4, SHICHISEI, .95)
    b.shaku(20, KOTAE, .85)
    b.shaku(32, nobashi([(0, 'A4', 1.5, 'm'), (1.5, 'Bb4', .5, ''), (2, 'A4', 1, ''), (3, 'G4', 1, ''), (4, 'Eb4', 1, 's'), (5, 'D4', 2.4, 'v')], 1.5), .9)
    b.shaku(48, zurashi(SHICHISEI, 0), .8)
    x = 1.5
    while x < 63:
        nm = SHIZUKU[int(r.integers(0, 6))]
        b.koto(x, nm, 2, r.uniform(.16, .34))
        if r.random() < .3:
            b.koto(x + .25, SHIZUKU[int(r.integers(0, 4))], 2, .14)
        x += r.choice([1.5, 2, 2.5, 3, 3.5])
    for bar in range(0, 16, 2):
        b.taiko(bar * 4, .42)
        b.taiko(bar * 4 + .75, .22)
    b.pad(28, ['D3', 'A3'], 10, .34)
    b.pad(46, ['G2', 'D3'], 8, .30)
    b.pad(56, ['D3', 'A3'], 7, .30)
    return b.mix(loop_beats=64, dens=.95)


KOTO = [['D4', 'A4', 'Eb5', 'D5', 'A4', 'Bb4', 'A4', 'G4'], ['D4', 'G4', 'D5', 'Bb4', 'G4', 'A4', 'G4', 'Eb4'], ['Eb4', 'Bb4', 'Eb5', 'D5', 'Bb4', 'A4', 'G4', 'A4'], ['D4', 'A4', 'D5', 'Eb5', 'D5', 'A4', 'Bb4', 'A4']]


@music('ni', '篠突の調べ・雨を止める', 'Music: Shinotsuki, holding the rain')
def _(k):
    """二の段。雨脚が揃いはじめる。琴が八分で降り続け、太鼓が低く寄せてくる"""
    b = Band(96, 24, tail=3)
    for bar in range(24):
        o, sec, i = bar * 4, bar // 8, bar % 8
        for q in range(8):
            if sec == 0 and i < 2 and q % 2:
                continue
            b.koto(o + q / 2, KOTO[i % 4][q], .75, (.46 if q % 4 == 0 else .30) * (1 + .12 * sec))
        b.taiko(o, .80)
        b.taiko(o + 2.5, .52)
        if sec:
            b.taiko(o + 1.75, .34)
            for q in range(16):
                b.shime(o + q / 4, (.40 if q % 4 == 0 else .16 if q % 2 else .26) * (.8 + .2 * sec))
        if i % 4 == 3:
            roll(b, o + 2, 2, .10, .55 + .1 * sec, div=6)
        root = ['D2', 'D2', 'G2', 'D2', 'Bb1', 'Eb2', 'G2', 'D2'][i]
        b.bass(o, root, 3.6, .62)
        b.pad(o, {'D2': ['D3', 'A3'], 'G2': ['G2', 'D3'], 'Bb1': ['Bb2', 'G3'], 'Eb2': ['Eb3', 'Bb3']}[root], 4, .42)
        if sec == 2:
            for x, nm in ((0, 'D4'), (.75, 'Eb4'), (1.5, 'D4'), (2.5, 'A3'), (3.25, 'D4')):
                b.shamisen(o + x, nm, .3, .5)
    b.shaku(8, nobashi(SHICHISEI, 1), 1.0)
    b.shaku(16, KOTAE, .95)
    b.shaku(32, okt(SHICHISEI, 0), 1.0)
    b.shaku(40, [(0, 'G4', 1.5, 's'), (1.5, 'A4', .5, ''), (2, 'Bb4', 1, ''), (3, 'C5', 1, ''), (4, 'D5', 3.4, 'sv')], 1.0)
    b.shaku(52, [(0, 'Eb5', 1, 's'), (1, 'D5', 1, ''), (2, 'Bb4', 1, ''), (3, 'A4', 1, ''), (4, 'G4', 2, 'v'), (6, 'A4', 3.2, 'v')], .95)
    b.shaku(64, SHICHISEI, 1.05)
    b.shaku(72, KOTAE, 1.05)
    b.shaku(84, [(0, 'D5', 2, 'mv'), (2, 'Eb5', 1, ''), (3, 'D5', 1, ''), (4, 'A4', 1, ''), (5, 'Bb4', 1, ''), (6, 'A4', 4.4, 'v')], 1.0)
    return b.mix(loop_beats=96, dens=1.15)


# 昇る雨。低い D から、四拍で二オクターブを駆け上がる
NOBORI = [['D3', 'A3', 'D4', 'Eb4', 'G4', 'A4', 'Bb4', 'D5', 'G4', 'A4', 'Bb4', 'D5', 'Eb5', 'G5', 'A5', 'D6'], ['G3', 'D4', 'G4', 'A4', 'Bb4', 'D5', 'Eb5', 'G5', 'A4', 'Bb4', 'D5', 'Eb5', 'G5', 'A5', 'Bb5', 'D6'],
          ['Eb3', 'Bb3', 'Eb4', 'G4', 'A4', 'Bb4', 'D5', 'Eb5', 'G4', 'Bb4', 'D5', 'Eb5', 'G5', 'A5', 'Bb5', 'Eb6'], ['D3', 'A3', 'D4', 'G4', 'A4', 'D5', 'Eb5', 'G5', 'A4', 'D5', 'Eb5', 'G5', 'A5', 'Bb5', 'D6', 'A5']]


@music('san', '篠突の調べ・雨が昇る', 'Music: Shinotsuki, the rain that rises')
def _(k):
    """三の段。琴はすべて下から上へ。尺八は一オクターブ高く、息の限り。途中で一度、太鼓も琴も止まり、笛だけが残る"""
    b = Band(138, 36, tail=3)
    R = ['D2', 'D2', 'G2', 'Eb2', 'Bb1', 'G2', 'Eb2', 'D2']
    for bar in range(36):
        o, i = bar * 4, bar % 8
        quiet = 16 <= bar < 20
        lv = .86 if bar < 8 else 1.0
        if quiet:
            if bar == 19:
                roll(b, o, 4, .15, 1.0)
            b.pad(o, [['D3', 'A3'], ['Eb3', 'Bb3'], ['G3', 'D4'], ['A3', 'D4']][bar - 16], 4, .7)
            continue
        for q in range(16):
            b.koto(o + q / 4, NOBORI[[0, 3, 1, 2, 0, 1, 2, 3][i]][q], .4, (.30 + .020 * q) * lv)
        b.taiko(o, 1.0 * lv)
        b.taiko(o + 1.5, .74 * lv)
        b.taiko(o + 2.5, .86 * lv)
        for x, v in ((.75, .42), (1, .5), (2, .6), (3, .62), (3.5, .52), (3.75, .6)):
            b.naka(o + x, v * lv)
        for q in range(16):
            b.shime(o + q / 4, (.62 if q % 4 == 2 else .24 if q % 2 else .40) * lv)
        for x in range(8):
            b.bass(o + x / 2, R[i], .4, .80 if x % 2 == 0 else .55)
        b.pad(o, {'D2': ['D3', 'A3'], 'G2': ['G2', 'D3'], 'Bb1': ['Bb2', 'F3'], 'Eb2': ['Eb3', 'Bb3']}[R[i]], 4, .55)
        if bar >= 20:
            for x in (0, 1.5, 2.5, 3):
                b.chug(o + x, R[i], .8, .62, mute=x != 0)
        if i == 7:
            roll(b, o + 2, 2, .3, 1.0)
    hi = okt(SHICHISEI, 1)
    b.shaku(16, hi, .9)
    b.shaku(24, okt(KOTAE, 0), 1.0)
    b.shaku(32, [(0, 'D5', 1.5, 's'), (1.5, 'Eb5', .5, ''), (2, 'G5', 1.5, 's'), (3.5, 'Eb5', .5, ''), (4, 'D5', 3.6, 'v'), (8, 'Bb4', 1, ''), (9, 'D5', 1, ''), (10, 'Eb5', 1, ''), (11, 'D5', 1, ''), (12, 'A4', 3.6, 'v')], 1.0)
    b.shaku(48, [(0, 'D5', 1.5, 's'), (1.5, 'A5', .5, ''), (2, 'Bb5', 2, 'v'), (4, 'A5', 1, ''), (5, 'G5', 1, ''), (6, 'Eb5', 2, 'v'), (8, 'D5', 6, 'mv')], .95)
    b.shaku(64, nobashi(zurashi(SHICHISEI, 0), 1.6), 1.0)
    b.shaku(80, hi, 1.05)
    b.shaku(88, okt(KOTAE, 1), .85)
    b.shaku(96, [(0, 'G5', 2, 'sv'), (2, 'A5', 1, ''), (3, 'Bb5', 1, ''), (4, 'A5', 3.4, 'v'), (8, 'G5', 1, ''), (9, 'Eb5', 1, ''), (10, 'D5', 1, ''), (11, 'Eb5', 1, ''), (12, 'D5', 3.6, 'mv')], 1.0)
    b.shaku(112, hi, 1.05)
    b.shaku(120, okt(KOTAE, 0), 1.05)
    b.shaku(130, [(0, 'A4', 1, ''), (1, 'Bb4', 1, ''), (2, 'D5', 1, ''), (3, 'Eb5', 1, ''), (4, 'D5', 7, 'sv')], 1.0)
    for bar in (0, 8, 20, 28):
        b.crash(bar * 4, .7)
    b.swell(76, 4, .8)
    return b.mix(loop_beats=144, dens=1.3)


@sound('yasha.shino.kyoku.wakare', ja='篠突の調べ・別れ', en='Music: Shinotsuki, farewell', stream=True, q=5, field='music')
def _(k):
    """別れ。伴奏は無い。ひと節だけ、ゆっくり"""
    b = Band(60, 4, tail=3)
    b.shaku(0, [(0, 'D4', 1.5, 'm'), (1.5, 'A4', .5, ''), (2, 'Bb4', 2, 'v'), (4, 'G4', 1, ''), (5, 'A4', 1, ''), (6, 'Eb4', 1.2, 's'), (7.2, 'D4', 4.6, 'v')], .95)
    b.koto(10.5, 'D5', 3, .30)
    b.koto(12, 'A5', 3, .20)
    b.pad(6.5, ['D3', 'A3'], 7, .28)
    return b.mix(dens=.9)
