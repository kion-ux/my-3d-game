"""繰音の曲。太棹の三味線ひとつが、芝居小屋を動かす。段が進むほど弾く手が増え、最後の一糸で一本の弦だけが残る。
下に歯車の刻み（四拍子の上を三拍で回る琴）を敷き、人の弾く三味線と、からくりの琴が、少しずつ噛み合わなくなる。
約束: 尺八は使わない（篠突の楽器）。拍子木の高い一打は合図の音なので、曲には入れない。"""
import numpy as np
from band import Band
from nanahoshi import *
from nksound import sound
from score import roll

SCALE = ['D', 'Eb', 'G', 'A', 'Bb']


def ue(nm, k=1):
    """都節の中で k つ隣の音"""
    p, o = nm[:-1], int(nm[-1])
    i = SCALE.index(p) + k
    return SCALE[i % 5] + str(o + i // 5)


def tsuma(b, at, nm, d, v):
    """つま弾き。撥の上げ下げを細かく重ねて、音を伸ばす"""
    k = max(2, int(round(d * 4)))
    for i in range(k):
        b.shamisen(at + i * d / k, nm, .25, v * ((1 if i % 2 == 0 else .62) * (.72 + .28 * abs(np.cos(np.pi * i / k)))))


def tataki(b, at, nm, d, v, end=.10):
    """叩き。間を詰めながら弱くなってゆく一本弾き"""
    t, g = 0.0, .62
    while t < d:
        b.shamisen(at + t, nm, .3, v * (1 - .62 * t / d))
        t += g
        g = max(end, g * .80)


def hiku(b, at, notes, v=1.0, kiri=True):
    """節を三味線で弾く。s=下からすくい上げる、v=つま弾きで伸ばす、m=叩きで消える、無印=ひと撥と、はじき"""
    for x, nm, d, e in notes:
        o = at + x
        if 's' in e and nm[:-1] in SCALE:
            b.shamisen(o - .125, ue(nm, -1), .12, v * .55)
        if 'v' in e:
            b.shamisen(o, nm, .4, v)
            tsuma(b, o + .25, nm, max(.5, d - .5), v * .72)
        elif 'm' in e:
            tataki(b, o, nm, d, v)
        else:
            b.shamisen(o, nm, d * .8, v)
            if d >= 1 and nm[:-1] in SCALE:
                b.shamisen(o + .5, ue(nm), .12, v * .42)
                b.shamisen(o + .625, nm, .3, v * .48)


# 歯車の琴。六つで一回り。四拍子の上を三拍ずつずれてゆく
WA = [['D4', 'A4', 'D5', 'Eb5', 'D5', 'A4'], ['Eb4', 'Bb4', 'Eb5', 'G5', 'Eb5', 'Bb4'], ['G3', 'D4', 'G4', 'Bb4', 'G4', 'D4'], ['A3', 'Eb4', 'A4', 'Bb4', 'A4', 'Eb4']]


def wa(b, bar, bars, v, div=2, oku=0, seq=(0, 0, 1, 0, 2, 2, 3, 0), hazure=0.0):
    r = np.random.default_rng(83 + bar)
    for i in range(bars * 4 * div):
        k = seq[(i // (4 * div)) % len(seq)]
        nm = WA[k][i % 6]
        nm = nm[:-1] + str(int(nm[-1]) + oku)
        b.koto(bar * 4 + i / div + float(r.uniform(-hazure, hazure)), nm, .5, v * (1.0 if i % 6 == 0 else .62 if i % 3 == 0 else .46))


def tokei(b, bar, v):
    """歯車の爪。表と裏で高さが違う"""
    for i in range(8):
        b.rim(bar * 4 + i / 2, v * (.55 if i % 2 == 0 else .30))


def music(name, ja, en):
    return sound('yasha.kuri.kyoku.' + name, ja=ja, en=en, stream=True, loop=True, q=5, field='music')


@music('ichi', '繰音の糸・宵の口', 'Music: Kurine, the house opens')
def _(k):
    """一の段。小屋が開く。歯車の琴が細く回り、三味線は口上のように、弾いては間を取る。だんだん囃子が寄ってくる"""
    b = Band(112, 28, tail=3)
    wa(b, 0, 28, .34, 2)
    for bar in range(28):
        o, i = bar * 4, bar % 8
        tokei(b, bar, .5 if bar < 8 else .7)
        if bar >= 4:
            b.taiko(o, .50 if bar < 12 else .72)
            b.taiko(o + 2.5, .30 if bar < 12 else .46)
        if bar >= 8:
            for x, v in ((.5, .30), (1, .42), (1.75, .24), (2, .34), (3, .44), (3.5, .28)):
                b.shime(o + x, v)
        if bar >= 12:
            b.kane(o + 1, .34, closed=True)
            b.kane(o + 3, .42)
            b.bass(o, ['D2', 'D2', 'Eb2', 'D2', 'G2', 'G2', 'Bb1', 'D2'][i], 3.4, .50)
        if bar >= 16 and i % 2 == 1:
            b.naka(o + 2.75, .3)
            b.naka(o + 3, .46)
            b.naka(o + 3.5, .4)
        if i == 7:
            roll(b, o + 3, 1, .1, .5, div=6, who='shime')
    # 口上: 低い弦で名乗り、七つ星を一本ずつ
    hiku(b, 4, [(0, 'D3', 1.5, ''), (1.5, 'A3', .5, ''), (2, 'D4', 3, 'm')], .95)
    hiku(b, 12, [(0, 'G3', .5, ''), (.5, 'A3', .5, ''), (1, 'Bb3', .5, ''), (1.5, 'A3', 1, ''), (3, 'Eb3', .5, 's'), (3.5, 'D3', 2.4, 'm')], .95)
    hiku(b, 20, [(0, 'D4', .75, ''), (.75, 'D4', .25, ''), (1, 'Eb4', .5, ''), (1.5, 'D4', .5, ''), (2, 'A3', 1, ''), (4, 'G4', .5, 's'), (4.5, 'Eb4', .5, ''), (5, 'D4', 2.6, 'm')], .9)
    hiku(b, 32, SHICHISEI, 1.0)
    hiku(b, 40, [(0, 'A4', .5, ''), (.5, 'Bb4', .25, ''), (.75, 'A4', .25, ''), (1, 'G4', .5, ''), (1.5, 'Eb4', .5, ''), (2, 'D4', 1, ''), (3, 'A3', .5, ''), (3.5, 'D4', .5, ''), (4, 'Eb4', .5, 's'), (4.5, 'G4', .5, ''), (5, 'A4', 2.6, 'm')], .95)
    hiku(b, 48, KOTAE, 1.0)
    hiku(b, 60, [(0, 'D5', .5, ''), (.5, 'Bb4', .5, ''), (1, 'A4', .5, ''), (1.5, 'G4', .5, ''), (2, 'Eb4', .5, ''), (2.5, 'D4', .5, ''), (3, 'A3', .5, ''), (3.5, 'D4', .5, '')], .9)
    # 掛け合い: 高い弦と低い弦が、舞台の上手と下手で呼び合う
    for j, bar in enumerate(range(16, 24)):
        o = bar * 4
        a = [[(0, 'D4'), (.25, 'D4'), (.5, 'Eb4'), (.75, 'D4'), (1, 'A3'), (1.5, 'D4')], [(0, 'G4'), (.25, 'Eb4'), (.5, 'D4'), (1, 'Eb4'), (1.25, 'D4'), (1.5, 'A3')], [(0, 'A4'), (.25, 'A4'), (.5, 'Bb4'), (.75, 'A4'), (1, 'G4'), (1.5, 'Eb4')], [(0, 'Eb4'), (.25, 'D4'), (.5, 'A3'), (1, 'Bb3'), (1.25, 'A3'), (1.5, 'D4')]][j % 4]
        for x, nm in a:
            b.shamisen(o + x, nm, .25, .86 if x == int(x) else .62)
            b.shamisen(o + 2 + x, nm[:-1] + str(int(nm[-1]) - 1), .25, .80 if x == int(x) else .56)
    hiku(b, 96, SHICHISEI, 1.05)
    hiku(b, 104, [(0, 'D5', 1.5, 'v'), (1.5, 'Eb5', .5, ''), (2, 'D5', 1, ''), (3, 'Bb4', .5, ''), (3.5, 'A4', .5, ''), (4, 'G4', .5, ''), (4.5, 'Eb4', .5, 's'), (5, 'D4', 2.8, 'm')], 1.0)
    b.pad(32, ['D3', 'A3'], 8, .28)
    b.pad(48, ['Bb2', 'G3'], 8, .28)
    b.pad(96, ['D3', 'A3'], 12, .34)
    return b.mix(loop_beats=112, dens=1.05)


# 夜の部の早弾き。一小節ずつ、十六分で
HAYA = [[(0, 'D4'), (.25, 'D4'), (.5, 'Eb4'), (.75, 'D4'), (1, 'A3'), (1.25, 'D4'), (1.5, 'Eb4'), (1.75, 'G4'), (2, 'A4'), (2.25, 'G4'), (2.5, 'Eb4'), (2.75, 'D4'), (3, 'Eb4'), (3.25, 'D4'), (3.5, 'A3')],
        [(0, 'D4'), (.25, 'A3'), (.5, 'D4'), (.75, 'Eb4'), (1, 'G4'), (1.5, 'G4'), (1.75, 'A4'), (2, 'Bb4'), (2.25, 'A4'), (2.5, 'G4'), (2.75, 'Eb4'), (3, 'D4'), (3.5, 'D4')],
        [(0, 'G4'), (.25, 'G4'), (.5, 'A4'), (.75, 'G4'), (1, 'Eb4'), (1.25, 'D4'), (1.5, 'Eb4'), (1.75, 'G4'), (2, 'A4'), (2.25, 'Bb4'), (2.5, 'A4'), (2.75, 'G4'), (3, 'A4'), (3.25, 'G4'), (3.5, 'Eb4'), (3.75, 'D4')],
        [(0, 'Eb4'), (.25, 'D4'), (.5, 'A3'), (1, 'Bb3'), (1.25, 'A3'), (1.5, 'G3'), (2, 'A3'), (2.25, 'Bb3'), (2.5, 'D4'), (2.75, 'Eb4'), (3, 'G4'), (3.25, 'Eb4'), (3.5, 'D4'), (3.75, 'A3')]]


def haya(b, bar, k, v=.86, o_=0):
    for x, nm in HAYA[k % 4]:
        b.shamisen(bar * 4 + x, nm[:-1] + str(int(nm[-1]) + o_), .25, v * (1 if x == int(x) else .68))


@music('ni', '繰音の糸・夜の部', 'Music: Kurine, the evening show')
def _(k):
    """二の段。早い三味線が二挺、互い違いに弾く。太鼓は裏から入り、歯車の琴は少しずつ拍を外しはじめる"""
    b = Band(132, 32, tail=3)
    R = ['D2', 'D2', 'G2', 'Eb2', 'Bb1', 'G2', 'Eb2', 'D2']
    wa(b, 0, 32, .30, 3, hazure=.03)
    for bar in range(32):
        o, i, sec = bar * 4, bar % 8, bar // 8
        lv = (.80, .92, .86, 1.0)[sec]
        b.taiko(o, .95 * lv)
        b.taiko(o + 1.5, .60 * lv)
        b.taiko(o + 2.75, .74 * lv)
        for x, v in ((.75, .34), (2, .52), (3, .46), (3.5, .40)):
            b.naka(o + x, v * lv)
        for q in range(16):
            b.shime(o + q / 4, (.62 if q % 8 == 4 else .40 if q % 4 == 0 else .16 if q % 2 else .28) * lv)
        tokei(b, bar, .8)
        b.kane(o + .5, .40 * lv, closed=True)
        b.kane(o + 1.5, .40 * lv, closed=True)
        b.kane(o + 3, .60 * lv)
        for x in range(8):
            b.bass(o + x / 2, R[i], .4, (.80 if x % 2 == 0 else .50) * lv)
        b.pad(o, {'D2': ['D3', 'A3'], 'G2': ['G2', 'D3'], 'Bb1': ['Bb2', 'F3'], 'Eb2': ['Eb3', 'Bb3']}[R[i]], 4, .40)
        if sec != 2:
            haya(b, bar, i, .84)
        else:  # 弾き手が増えて、一拍ごとに受け渡す
            for x, nm in HAYA[i % 4]:
                b.shamisen(o + x, nm if int(x) % 2 == 0 else nm[:-1] + str(int(nm[-1]) - 1), .25, .82 if x == int(x) else .56)
        if sec >= 3:
            for x in (0, 1.5, 2.5):
                b.chug(o + x, R[i], .7, .42, mute=x != 0)
        if i == 7:
            roll(b, o + 2, 2, .16, .95)
        if i == 0:
            b.crash(o, .42)
    hiku(b, 32, okt(SHICHISEI, 1), .92)
    hiku(b, 40, okt([(0, 'G4', 1, 's'), (1, 'A4', .5, ''), (1.5, 'Bb4', .5, ''), (2, 'A4', 1.5, 'v'), (4, 'Eb4', 1, 's'), (5, 'G4', .5, ''), (5.5, 'Eb4', .5, ''), (6, 'D4', 2, 'v')], 1), .92)
    hiku(b, 52, okt(KOTAE, 0), 1.0)
    for j in range(8):  # 三の節。琴が二つ、鏡合わせに上と下から
        for q in range(8):
            up = ['D4', 'G4', 'A4', 'D5', 'Eb5', 'G5', 'A5', 'Bb5'][q]
            dn = ['Bb5', 'A5', 'G5', 'Eb5', 'D5', 'A4', 'G4', 'D4'][q]
            b.koto(64 + j * 4 + q / 2, up if j % 2 == 0 else dn, .6, .40 + .02 * j)
    hiku(b, 80, [(0, 'D5', 2, 'v'), (2, 'Eb5', 1, 's'), (3, 'D5', .5, ''), (3.5, 'Bb4', .5, ''), (4, 'A4', 1, ''), (5, 'Bb4', .5, ''), (5.5, 'A4', .5, ''), (6, 'G4', .5, ''), (6.5, 'Eb4', .5, ''), (7, 'D4', 1, ''), (8, 'A4', 5, 'm')], 1.0)
    hiku(b, 96, okt(SHICHISEI, 1), 1.0)
    hiku(b, 104, okt(KOTAE, 0), 1.05)
    hiku(b, 116, [(0, 'D5', 1, ''), (1, 'Eb5', 1, 's'), (2, 'D5', .5, ''), (2.5, 'Bb4', .5, ''), (3, 'A4', .5, ''), (3.5, 'G4', .5, ''), (4, 'Eb4', .5, ''), (4.5, 'G4', .5, ''), (5, 'A4', .5, ''), (5.5, 'Bb4', .5, ''), (6, 'D5', 4, 'v')], 1.05)
    b.swell(92, 4, .7)
    return b.mix(loop_beats=128, dens=1.25)


@music('san', '繰音の糸・大詰め', 'Music: Kurine, the last act')
def _(k):
    """三の段。頭巾を脱いだ手が、すべての弦を同時に鳴らす。真ん中で糸が切れたように囃子が消え、低い一本の弦だけが拍を打つ"""
    b = Band(152, 40, tail=3)
    R = ['D2', 'Eb2', 'G2', 'D2', 'Bb1', 'Eb2', 'G2', 'D2']
    UP = {'D2': 'D3', 'Eb2': 'Eb3', 'G2': 'G3', 'Bb1': 'Bb2'}
    for bar in range(40):
        o, i = bar * 4, bar % 8
        if 16 <= bar < 21:  # 糸が切れる。心の臓の拍
            b.shamisen(o, 'D3', .8, .95)
            b.shamisen(o + .5, 'D3', .5, .55)
            b.shamisen(o + 2, 'D3', .8, .86)
            b.shamisen(o + 2.5, 'D3', .5, .50)
            b.taiko(o, .55)
            b.taiko(o + .5, .30)
            b.pad(o, [['D3', 'A3'], ['Eb3', 'Bb3'], ['D3', 'A3'], ['G2', 'D3'], ['A2', 'Eb3']][bar - 16], 4, .7)
            for q in range(6):
                b.koto(o + q * 4 / 6, WA[[0, 1, 0, 2, 3][bar - 16]][q], .6, .24)
            if bar == 20:
                roll(b, o, 4, .10, 1.0)
                b.swell(o, 4, .9)
            continue
        lv = .88 if bar < 8 else 1.0
        b.taiko(o, 1.0 * lv)
        b.taiko(o + 1.5, .76 * lv)
        b.taiko(o + 2.5, .88 * lv)
        for x, v in ((.75, .44), (1, .54), (2, .62), (3, .66), (3.25, .40), (3.5, .54), (3.75, .62)):
            b.naka(o + x, v * lv)
        for q in range(16):
            b.shime(o + q / 4, (.66 if q % 4 == 2 else .24 if q % 2 else .42) * lv)
        for x in range(8):
            b.bass(o + x / 2, R[i], .4, .82 if x % 2 == 0 else .56)
            b.kane(o + x / 2, (.62 if x % 2 else .34) * lv, closed=x % 2 == 0)
        b.rim(o + 1, .6 * lv)
        b.rim(o + 3, .7 * lv)
        b.pad(o, {'D2': ['D3', 'A3'], 'G2': ['G2', 'D3'], 'Bb1': ['Bb2', 'F3'], 'Eb2': ['Eb3', 'Bb3']}[R[i]], 4, .50)
        if bar >= 8:
            for x in (0, .75, 1.5, 2, 2.75, 3.5):
                b.chug(o + x, R[i], .5 if x else .7, .60 * lv, mute=x != 0)
        # 十の指: 二挺が半拍ずれて同じ手を追いかける
        for x, nm in HAYA[i % 4]:
            b.shamisen(o + x, nm, .25, (.86 if x == int(x) else .58) * lv)
            if bar >= 21:
                b.koto(o + x + .5 if x < 3.5 else o + x, nm[:-1] + str(int(nm[-1]) + 1), .3, .30)
        if i == 7:
            roll(b, o + 2, 2, .3, 1.0)
    for x in (0, 8, 21, 29, 37):
        b.crash(x * 4, .66)
    hi = okt(SHICHISEI, 1)
    hiku(b, 32, hi, 1.0)
    hiku(b, 40, KOTAE, 1.05)
    hiku(b, 50, [(0, 'D5', 1, ''), (1, 'Eb5', 1, 's'), (2, 'G5', 2, 'v'), (4, 'Eb5', .5, ''), (4.5, 'D5', .5, ''), (5, 'Bb4', .5, ''), (5.5, 'A4', .5, ''), (6, 'G4', .5, ''), (6.5, 'A4', .5, ''), (7, 'Bb4', .5, ''), (7.5, 'D5', .5, ''), (8, 'A4', 3.4, 'v')], 1.0)
    hiku(b, 66, [(0, 'A3', 1, ''), (1, 'Bb3', 1, ''), (2, 'A3', 3, 'm')], .85)
    hiku(b, 84, nobashi(hi, 1), 1.05)
    hiku(b, 92, okt(KOTAE, 1), .95)
    hiku(b, 100, [(0, 'G5', 2, 'sv'), (2, 'A5', 1, ''), (3, 'Bb5', 1, ''), (4, 'A5', 3, 'v'), (8, 'G5', 1, ''), (9, 'Eb5', 1, ''), (10, 'D5', 1, ''), (11, 'Eb5', 1, ''), (12, 'D5', 3.6, 'v')], 1.0)
    hiku(b, 118, hi, 1.05)
    hiku(b, 126, KOTAE, 1.05)
    hiku(b, 136, [(0, 'A4', 1, ''), (1, 'Bb4', 1, ''), (2, 'D5', 1, ''), (3, 'Eb5', 1, 's'), (4, 'G5', 1, ''), (5, 'Eb5', .5, ''), (5.5, 'D5', .5, ''), (6, 'Bb4', 1, ''), (7, 'A4', 1, ''), (8, 'D5', 12, 'v')], 1.05)
    return b.mix(loop_beats=160, dens=1.35)


@sound('yasha.kuri.kyoku.wakare', ja='繰音の糸・幕引き', en='Music: Kurine, the curtain falls', stream=True, q=5, field='music')
def _(k):
    """別れ。弦は一本。七つ星をゆっくり弾いて、最後のひとつで手が止まる。間のあと、別の弦が、その一音を弾く"""
    b = Band(58, 6, tail=4)
    for x, nm, d, v in ((0, 'D4', 1.5, .8), (1.5, 'A4', .5, .62), (2, 'Bb4', 2, .8), (4, 'G4', 1, .66), (5, 'A4', 1, .62), (6, 'Eb4', 2, .7)):
        b.shamisen(x, nm, d, v)
        if d >= 1.5:
            b.shamisen(x + d * .62, nm, .5, .26)
    b.koto(11, 'D4', 5, .62)
    b.koto(11.5, 'A4', 5, .34)
    b.koto(12, 'D5', 5, .40)
    b.koto(13.5, 'A5', 5, .22)
    b.koto(15, 'D6', 5, .16)
    b.pad(11, ['D3', 'A3'], 7, .08)
    b.pad(11, ['G3', 'Bb3'], 6, .05)
    return b.mix(dens=.9)
