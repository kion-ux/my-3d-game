"""曲の部品: 主題・刻み・三味線の型。戦の曲も紹介映像の曲もここから組み立てる（旋律はこの作品のための新作）"""
from band import Band

# 主題（8小節・都節）: (拍, 音, 拍数, 表情)
THEME = [
    (0, 'A4', 1.5, 'm'), (1.5, 'Bb4', .5, ''), (2, 'A4', 1, ''), (3, 'G4', 1, ''),
    (4, 'Eb4', 1.5, 's'), (5.5, 'D4', .5, ''), (6, 'G4', 2, 'v'),
    (8, 'A4', 1, ''), (9, 'Bb4', 1, ''), (10, 'D5', 1.5, 's'), (11.5, 'C5', .5, ''),
    (12, 'Bb4', .5, ''), (12.5, 'A4', 3.4, 'v'),
    (16, 'D5', 1.5, 'm'), (17.5, 'Eb5', .5, ''), (18, 'D5', 1, ''), (19, 'Bb4', 1, ''),
    (20, 'A4', 1, ''), (21, 'Bb4', .5, ''), (21.5, 'A4', .5, ''), (22, 'G4', 2, 'v'),
    (24, 'Eb4', 1, 's'), (25, 'G4', 1, ''), (26, 'A4', 1, ''), (27, 'Bb4', .5, ''), (27.5, 'C5', .5, ''),
    (28, 'D5', 3.8, 'sv'),
]
ROOTS = ['D2', 'Eb2', 'G2', 'D2', 'Bb1', 'G2', 'Eb2', 'D2']
UP = {'D2': 'D3', 'Eb2': 'Eb3', 'G2': 'G3', 'Bb1': 'Bb2', 'C2': 'C3'}

# 三味線の型（1小節ぶん・16分刻み）
RIFF = [
    [(0, 'D4'), (.25, 'D4'), (.5, 'Eb4'), (.75, 'D4'), (1, 'G4'), (1.5, 'Eb4'), (2, 'D4'), (2.25, 'D4'), (2.5, 'A3'), (3, 'D4'), (3.5, 'Eb4')],
    [(0, 'G4'), (.25, 'A4'), (.5, 'G4'), (.75, 'Eb4'), (1, 'D4'), (1.5, 'A3'), (2, 'D4'), (2.25, 'Eb4'), (2.5, 'G4'), (3, 'A4'), (3.25, 'Bb4'), (3.5, 'A4'), (3.75, 'G4')],
    [(0, 'D4'), (.25, 'D4'), (.5, 'Eb4'), (.75, 'D4'), (1, 'A4'), (1.5, 'G4'), (2, 'Bb4'), (2.25, 'A4'), (2.5, 'G4'), (3, 'Eb4'), (3.5, 'D4')],
    [(0, 'A4'), (.25, 'Bb4'), (.5, 'A4'), (.75, 'G4'), (1, 'A4'), (1.25, 'G4'), (1.5, 'Eb4'), (1.75, 'D4'), (2, 'Eb4'), (2.5, 'D4'), (3, 'A3'), (3.25, 'A3'), (3.5, 'D4')],
]


def groove(b, bar, level=1.0, busy=1):
    """疾走する太鼓。busy 0=間を取る 1=走る 2=畳みかける"""
    o = bar * 4
    b.taiko(o, level)
    b.taiko(o + 1.5, .72 * level)
    b.taiko(o + 2.5, .85 * level)
    if busy:
        for x, v in ((.75, .5), (1, .6), (2, .75), (3, .7), (3.5, .62), (3.75, .7)):
            b.naka(o + x, v * level)
        for i in range(16):
            b.shime(o + i / 4, level * (.85 if i % 4 == 2 else .34 if i % 2 else .55))
        b.rim(o + 1, .8 * level)
        b.rim(o + 3, .9 * level)
        for i in range(8):
            b.kane(o + i / 2, level * (.8 if i % 2 else .45), closed=i % 2 == 0)
            b.suzu(o + i / 2, level * (.95 if i % 2 else .5))
    if busy > 1:
        for x in (.5, 1.25, 2.25, 3.25):
            b.naka(o + x, .6 * level)


def chug(b, bar, root, level=1.0, hold=False):
    o = bar * 4
    if hold:
        b.chug(o, root, 3.9, level, mute=False)
    else:
        for x in (0, 1, 2, 3):
            b.chug(o + x, root, .5, level * (1 if x % 2 == 0 else .85))
            b.chug(o + x + .5, root, .25, level * .62)
            b.chug(o + x + .75, root, .25, level * .72)
    for x in ([0, 1, 2, 3] if hold else [0, .5, .75, 1, 1.5, 1.75, 2, 2.5, 2.75, 3, 3.5, 3.75]):
        b.bass(o + x, UP.get(root, root).replace('3', '2') if root != 'Bb1' else 'Bb1', 1 if hold else .25, level * (.9 if x == int(x) else .65))


def riff(b, bar, k, level=.9):
    for x, nm in RIFF[k % 4]:
        b.shamisen(bar * 4 + x, nm, .25, level * (1 if x == int(x) else .74))


def roll(b, beat, beats, v0=.2, v1=1.0, div=8, who='naka'):
    """だんだん強くなる連打"""
    k = int(beats * div)
    for i in range(k):
        getattr(b, who)(beat + i / div, v0 + (v1 - v0) * (i / max(1, k - 1)) ** 1.6)


def theme(b, bar, bars=8, start=0, level=1.0, double=True):
    """主題を start 小節目から bars 小節ぶん。琴が拍の頭を1オクターブ上で飾る"""
    part = [(x - start * 4, nm, d, e) for x, nm, d, e in THEME if start * 4 <= x < (start + bars) * 4]
    b.shaku(bar * 4, part, level)
    if double:
        for x, nm, d, e in part:
            if d >= 1 or x == int(x):
                b.koto(bar * 4 + x, nm[:-1] + str(int(nm[-1]) + 1), d, .55 * level)
