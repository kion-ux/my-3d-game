"""鉄心の曲。琵琶ひとつが、橋を渡ってくる。大きな撥が胴を打つ音・さわりの唸り・押して揺れる余韻。
太鼓の代わりに、橋板を踏む足音が拍を刻む。段が進むほど弾く手が増え、三の段で七つ星の主題を七人で弾く。最後は一面の琵琶だけが残る。
約束: 三味線・尺八・箏・笛は使わない（ほかの夜叉の楽器）。合図に使う高い革の音は、曲には入れない。"""
import functools

import numpy as np
from band import Band, hz
from dsp import *
from nanahoshi import *
from nksound import sound
from parts import *
from score import roll
from yasha_tetsu import ita

SCALE = ['D', 'Eb', 'G', 'A', 'Bb']


def tonari(nm, k=1):
    p, o = nm[:-1], int(nm[-1])
    i = SCALE.index(p) + k
    return SCALE[i % 5] + str(o + i // 5)


@functools.lru_cache(None)
def biwa(f, sec, hard, oshi, yure):
    """琵琶の一音。oshi=弾いたあとに弦を押して上げる半音の数、yure=余韻の揺れ。hard=撥の強さ"""
    s = max(1.0, sec + .9)
    x = pluck(f, s * 1.25, .9976, .52 + .34 * hard, .065, int(f * 3) + 11, buzz=.35)
    # さわり: 打ってすぐではなく、少しおくれて唸り出す
    t0 = np.arange(len(x)) / SR
    saw_ = hp(np.tanh(x * 9) - np.tanh(x * 4), 1300) * (1 - np.exp(-t0 / .035)) * np.exp(-t0 / (.55 + .25 * hard))
    x = x + bp(saw_, 1300, 6200) * (.75 + .55 * hard)
    m = n(s)
    t = np.arange(m) / SR
    u = np.clip((t - .10) / .16, 0, 1)
    r = 2 ** ((oshi * u * u * (3 - 2 * u) + yure * .28 * np.sin(2 * np.pi * 5.1 * t) * np.clip((t - .22) / .3, 0, 1)) / 12)
    x = np.interp(np.cumsum(r) - r[0], np.arange(len(x)), x, right=0)
    body = modes(s, [104, 172, 268, 415, 702], [.10, .075, .05, .03, .016], [.7, .8, .55, .35, .2], 21)
    bachi = bp(noise(s, int(f) + 3, .3), 320, 3600) * hit(s, .0004, .010) * 1.0 + wood(s, 300, 23, .018) * .4
    return fade(peak(x, 760, 1.4, 1.7) + (body * .75 + bachi) * (.35 + .75 * hard), .0004, .12)


@functools.lru_cache(None)
def ashi(k):
    """橋板を踏む、大きな足"""
    s = 1.0
    return fade(reverb(ita(s, (132, 148, 118)[k], 10300 + 4 * k, .085, 1.1) + thump(s, 118, 46, .03, .10) * 1.0, .9, .20, lo=70, hi=3600)[:n(s)], .0004, .2)


class Hashi(Band):
    GAIN = {**Band.GAIN, 'shamisen': 1.15, 'koto': .86, 'rim': .62, 'odaiko': .60, 'chudo': .42, 'shime': .34, 'chugL': .24, 'chugR': .24, 'bass': .28, 'pad': .34}
    PAN = {**Band.PAN, 'shamisen': -.12, 'koto': .38, 'rim': 0}
    WET = {**Band.WET, 'shamisen': .24, 'koto': .30, 'rim': .16, 'odaiko': .16}

    def bi(self, b, nm, d=1, v=1.0, oshi=0, yure=0, ni=False):
        self.put('koto' if ni else 'shamisen', b, biwa(hz(nm), round(d * self.spb, 2), min(1, round(v * 2) / 2), oshi, yure), v)

    def ashi(self, b, v=1.0):
        self.put('rim', b, ashi(int(b) % 3), v)

    def harau(self, b, names, v=1.0, ma=.030, d=2.5, ni=False):
        """四本の弦を、撥で一息に払う"""
        for i, nm in enumerate(names):
            self.bi(b + i * ma / self.spb, nm, d, v * (.72 + .28 * i / max(1, len(names) - 1)), ni=ni)

    def kuzusu(self, b, nm, beats, v0=.25, v1=.95, ma0=.5, ma1=.125, ni=False):
        """崩れ。間を詰めながら、嵐のように弾きつづける"""
        t = 0.0
        while t < beats - 1e-6:
            u = t / beats
            self.bi(b + t, nm, .25, (v0 + (v1 - v0) * u) * (1 if int(t / ma1) % 2 == 0 else .75), ni=ni)
            t += ma0 + (ma1 - ma0) * min(1, u * 1.25)

    def fushi(self, b, notes, v=1.0, k=0, ni=False):
        """節を琵琶で弾く。v=揺らす、s=下から押し上げる、m=崩れで消える、無印=ひと撥"""
        for x, nm, d, e in notes:
            nm = nm[:-1] + str(int(nm[-1]) + k)
            if 's' in e and nm[:-1] in SCALE:
                a = tonari(nm, -1)
                o = round(12 * np.log2(hz(nm) / hz(a)))
                self.bi(b + x, a, d, v, oshi=o if o <= 3 else 0, yure=1, ni=ni) if o <= 3 else self.bi(b + x, nm, d, v, yure=1, ni=ni)
            elif 'm' in e:
                self.bi(b + x, nm, d, v, ni=ni)
                for i in range(int(d * 4)):
                    self.bi(b + x + .5 + i * .25 * .92 ** i, nm, .25, v * .5 * .88 ** i, ni=ni)
            else:
                self.bi(b + x, nm, d, v, yure=1 if 'v' in e or d >= 2 else 0, ni=ni)


def music(name, ja, en):
    return sound('yasha.tetsu.kyoku.' + name, ja=ja, en=en, stream=True, loop=True, q=5, field='music')


@music('ichi', '鉄心の琵琶・月の出', 'Music: Tesshin, moonrise')
def _(k):
    """一の段。誰もいない橋を、一面の琵琶が歩いてくる。撥と撥のあいだの間が、いちばん大きな音"""
    b = Hashi(78, 26, tail=5)
    for bar in range(26):
        o = bar * 4
        b.ashi(o, .60 if bar < 8 else .85)
        b.ashi(o + 2, .34 if bar < 8 else .56)
        if bar >= 6:
            b.taiko(o, .46 if bar < 14 else .72)
            if bar % 2 == 1:
                b.taiko(o + 3, .26 if bar < 14 else .42)
                b.taiko(o + 3.5, .34 if bar < 14 else .54)
        if bar >= 14:
            b.bass(o, ['D2', 'D2', 'Bb1', 'A1', 'G1', 'G1', 'Eb2', 'D2'][bar % 8], 3.6, .50)
            for x, v in ((1, .22), (1.5, .14), (2.5, .20), (3, .26), (3.5, .16)):
                b.naka(o + x, v)
    # 名乗り
    b.harau(0, ['D2', 'A2', 'D3', 'A3'], 1.0, .045, 4)
    b.bi(3, 'Eb3', 1, .55, oshi=-1, yure=1)
    b.bi(4.5, 'D3', 3, .80, yure=1)
    b.harau(8, ['G2', 'D3', 'G3'], .95, .040, 3)
    b.bi(10, 'A3', .5, .7)
    b.bi(10.5, 'Bb3', 1.4, .85, yure=1)
    b.bi(12, 'A3', 1, .7)
    b.bi(13, 'Eb3', 1, .6)
    b.bi(14, 'D3', 2, .85, yure=1)
    b.kuzusu(16, 'D2', 6, .20, .90, .6, .13)
    b.harau(22, ['D2', 'A2', 'D3', 'A3', 'D4'], 1.05, .028, 3)
    # 七つ星。低く、二倍にゆっくり
    b.fushi(28, nobashi(SHICHISEI, 2), .95, -1)
    b.fushi(46, [(0, 'G3', 1, ''), (1, 'A3', 1, ''), (2, 'Bb3', 1.5, 'v'), (3.5, 'A3', .5, ''), (4, 'G3', 1, ''), (5, 'Eb3', 1, ''), (6, 'D3', 3, 'm')], .85)
    b.fushi(56, SHICHISEI, 1.0, -1)
    b.fushi(64, KOTAE, 1.0, -1)
    b.fushi(76, SHICHISEI, 1.05)
    b.fushi(84, [(0, 'D4', 1, 's'), (1, 'Eb4', .5, ''), (1.5, 'D4', .5, ''), (2, 'A3', 1.5, 'v'), (4, 'Bb3', 1, ''), (5, 'A3', 1, ''), (6, 'G3', 1, ''), (7, 'Eb3', 1, '')], .95)
    b.kuzusu(92, 'D3', 5, .25, 1.0, .45, .125)
    b.harau(98, ['D2', 'A2', 'D3', 'A3'], 1.0, .05, 5)
    # もう一面。橋の向こうの端から
    for bar in range(14, 24):
        seq = [['D3', 'A3', 'Eb3', 'A3'], ['D3', 'Bb3', 'G3', 'Bb3'], ['Bb2', 'G3', 'D3', 'G3'], ['A2', 'Eb3', 'A3', 'Eb3']][bar // 2 % 4]
        for i in range(8):
            b.bi(bar * 4 + i / 2, seq[i % 4], .5, .34 if i % 4 == 0 else .20, ni=True)
    for x, c, d in ((28, ['D2', 'A2'], 16), (56, ['D3', 'A3'], 8), (64, ['G2', 'D3', 'Bb3'], 8), (76, ['D3', 'A3', 'D4'], 8), (84, ['Bb2', 'G3'], 8)):
        b.pad(x, c, d, .26)
    b.rin(0, 'A5', .30)
    b.rin(56, 'D6', .22)
    return b.mix(loop_beats=104, dens=1.22)


KATA = [(0, 'D2', 1.0), (.75, 'D2', .62), (1.5, 'A2', .82), (2, 'D3', .70), (2.75, 'Eb3', .74), (3.5, 'D3', .60)]  # 三・三・二の歩き


@music('ni', '鉄心の琵琶・月の中天', 'Music: Tesshin, the high moon')
def _(k):
    """二の段。足が速くなる。低い弦が三・三・二で歩き、もう一面が崩れで答える。川の灯のように、鈴がまれに流れる"""
    b = Hashi(104, 34, tail=4)
    R = [0, 0, 4, 0, -3, -3, 1, 0]
    for bar in range(34):
        o, i = bar * 4, bar % 8
        for x, nm, v in KATA:
            q = tonari(nm, {0: 0, 4: 2, -3: -2, 1: 1}[R[i]]) if R[i] else nm
            b.bi(o + x, q, .5, v * (.72 if bar < 4 else .82))
        b.ashi(o, .82)
        b.ashi(o + 1.5, .46)
        b.ashi(o + 2.75, .56)
        if bar >= 2:
            b.taiko(o, .85)
            b.taiko(o + 1.5, .44)
            b.taiko(o + 2.75, .58)
        if bar >= 8:
            for q in range(8):
                b.naka(o + q / 2, (.44, .18, .24, .40, .20, .26, .42, .24)[q])
            b.bass(o, ['D2', 'D2', 'G2', 'D2', 'Bb1', 'Bb1', 'Eb2', 'D2'][i], 3.4, .55)
        if bar >= 18:
            for x, v in ((0, .8), (.75, .5), (1.5, .7), (2, .4), (2.75, .7), (3.5, .5)):
                b.chug(o + x, ['D2', 'D2', 'G2', 'D2', 'Bb1', 'Bb1', 'Eb2', 'D2'][i], .4, .60 * v)
        if i == 7:
            roll(b, o + 2, 2, .14, .70, div=6, who='naka')
        if bar % 4 == 2:
            b.suzu(o + 3, .30)
    b.fushi(16, SHICHISEI, 1.0)
    b.kuzusu(28, 'A3', 4, .25, .95, .33, .125, ni=True)
    b.fushi(32, KOTAE, 1.0)
    for j, bar in enumerate(range(10, 18)):
        o = bar * 4
        a = [[(0, 'D4', 1.0), (.5, 'D4', .6), (.75, 'Eb4', .7), (1, 'D4', .8), (1.5, 'A3', .7)], [(0, 'G4', 1.0), (.5, 'Eb4', .7), (1, 'D4', .8), (1.5, 'Eb4', .7)], [(0, 'A4', 1.0), (.25, 'A4', .5), (.5, 'Bb4', .8), (1, 'A4', .7), (1.5, 'G4', .7)], [(0, 'Eb4', .9), (.5, 'D4', .7), (1, 'A3', .8), (1.5, 'Bb3', .7)]][j % 4]
        for x, nm, v in a:
            b.bi(o + x, nm, .5, v)
            b.bi(o + 2 + x, nm[:-1] + str(int(nm[-1]) - 1), .5, v * .85, ni=True)
    b.fushi(72, SHICHISEI, 1.08)
    b.fushi(72, SHICHISEI, .6, -1, ni=True)
    b.fushi(80, KOTAE, 1.08)
    b.fushi(80, KOTAE, .6, -1, ni=True)
    b.kuzusu(96, 'D4', 4, .4, 1.0, .25, .125)
    b.harau(100, ['D3', 'A3', 'D4', 'A4'], 1.05, .025, 3)
    b.fushi(104, [(0, 'A4', 1.5, 'v'), (1.5, 'Bb4', .5, ''), (2, 'A4', 1, ''), (3, 'G4', 1, ''), (4, 'Eb4', 1.5, 's'), (5.5, 'D4', .5, ''), (6, 'A3', 1, ''), (7, 'Bb3', 1, '')], 1.0)
    b.fushi(112, SHICHISEI, 1.05)
    b.kuzusu(124, 'D3', 6, .3, 1.05, .33, .11)
    b.kuzusu(126, 'A3', 4, .3, .95, .25, .11, ni=True)
    b.harau(132, ['D2', 'A2', 'D3', 'A3', 'D4'], 1.0, .03, 4)
    for x, c, d in ((32, ['G2', 'D3', 'Bb3'], 8), (72, ['D3', 'A3', 'D4'], 8), (80, ['G2', 'D3', 'Bb3'], 8), (104, ['Bb2', 'G3', 'D4'], 8), (112, ['D3', 'A3'], 8)):
        b.pad(x, c, d, .34)
    b.swell(68, 4, .6)
    b.crash(72, .5)
    b.crash(104, .4)
    return b.mix(loop_beats=136, dens=1.36)


HAYA = [[(0, 'D3'), (.25, 'D3'), (.5, 'A3'), (.75, 'D3'), (1, 'Eb3'), (1.25, 'D3'), (1.5, 'A3'), (1.75, 'Bb3'), (2, 'A3'), (2.25, 'D3'), (2.5, 'G3'), (2.75, 'D3'), (3, 'Eb3'), (3.25, 'D3'), (3.5, 'A2')],
        [(0, 'G3'), (.25, 'G3'), (.5, 'Bb3'), (.75, 'G3'), (1, 'A3'), (1.25, 'G3'), (1.5, 'D4'), (1.75, 'Bb3'), (2, 'A3'), (2.25, 'G3'), (2.5, 'Eb3'), (2.75, 'G3'), (3, 'A3'), (3.25, 'G3'), (3.5, 'Eb3'), (3.75, 'D3')],
        [(0, 'Bb2'), (.25, 'D3'), (.5, 'G3'), (.75, 'D3'), (1, 'Bb3'), (1.25, 'G3'), (1.5, 'D3'), (1.75, 'G3'), (2, 'Bb2'), (2.25, 'D3'), (2.5, 'A3'), (2.75, 'G3'), (3, 'Eb3'), (3.5, 'D3')],
        [(0, 'A2'), (.25, 'Eb3'), (.5, 'A3'), (.75, 'Eb3'), (1, 'Bb3'), (1.25, 'A3'), (1.5, 'Eb3'), (1.75, 'A3'), (2, 'D4'), (2.25, 'Bb3'), (2.5, 'A3'), (2.75, 'G3'), (3, 'Eb3'), (3.25, 'D3'), (3.5, 'A2'), (3.75, 'A2')]]


@music('san', '鉄心の琵琶・七人懸かり', 'Music: Tesshin, seven as one')
def _(k):
    """三の段。七つの得物と七人の影。主題の七つの音を、一音ずつ違う鳴り物が受け持ち、終わりには全員で弾く"""
    b = Hashi(132, 44, tail=4)
    R = ['D2', 'D2', 'G2', 'G2', 'Bb1', 'Bb1', 'A1', 'A1']
    for bar in range(44):
        o, i = bar * 4, bar % 8
        futari = 16 <= bar < 24
        if not futari:
            for x, nm in HAYA[i // 2]:
                b.bi(o + x, nm, .25, (.92 if x == int(x) else .56) * (.8 if bar < 4 else .9), ni=bar >= 8)
        for x, v in (((0, 1.0), (1.5, .62), (2, .8), (3.25, .5)) if not futari else ((0, .9), (2, .5))):
            b.taiko(o + x, v)
        b.ashi(o, .8)
        b.ashi(o + 2, .6)
        if bar >= 4 and not futari:
            for q in range(16):
                b.naka(o + q / 4, (.46, .14, .20, .30, .40, .14, .22, .30, .44, .14, .20, .32, .40, .16, .26, .34)[q])
            for x, v in ((0, 1), (.5, .5), (.75, .7), (1.5, .9), (2, .7), (2.5, .5), (3, .9), (3.5, .6)):
                b.chug(o + x, R[i], .35, .72 * v)
            b.bass(o, R[i], 3.7, .7)
        if futari:
            b.bass(o, R[i], 3.8, .5)
        if i == 7:
            roll(b, o + 2, 2, .2, .95, div=8, who='naka')
        if bar in (4, 8, 24, 32, 36):
            b.crash(o, .7)
    b.fushi(32, nobashi(SHICHISEI, 2), 1.05)
    b.fushi(48, nobashi(KOTAE, 2)[:5], 1.0)
    # 七人。一つの音に、一人
    N = [(64, 'D4'), (67, 'A4'), (69, 'Bb4'), (72, 'G4'), (75, 'A4'), (78, 'Eb4'), (81, 'D4')]
    for j, (x, nm) in enumerate(N):
        b.harau(x, [nm[:-1] + str(int(nm[-1]) - 2), nm[:-1] + str(int(nm[-1]) - 1), nm], 1.05, .022, 3)
        (b.suzu, b.naka, b.kane, b.crash, b.taiko, b.ashi, b.rin)[j](x) if j != 6 else b.rin(x, 'D6', .8)
        b.kuzusu(x + 1, nm[:-1] + '3', 1.75, .2, .6, .25, .125, ni=True)
    b.kuzusu(88, 'D3', 8, .3, 1.1, .33, .0833)
    b.kuzusu(90, 'A3', 6, .3, 1.0, .25, .0833, ni=True)
    b.swell(88, 8, 1.0)
    # 全員で
    b.fushi(96, nobashi(SHICHISEI, 2), 1.1)
    b.fushi(96, nobashi(SHICHISEI, 2), .9, 1)
    b.fushi(112, nobashi(KOTAE, 2), 1.1)
    b.fushi(112, nobashi(KOTAE, 2)[:6], .8, 1)
    b.fushi(128, SHICHISEI, 1.1, 1)
    b.fushi(136, KOTAE, 1.1)
    b.fushi(144, SHICHISEI, 1.1)
    b.fushi(144, SHICHISEI, .9, 1)
    b.fushi(152, [(0, 'D5', 1, ''), (1, 'Bb4', 1, ''), (2, 'A4', 1, ''), (3, 'G4', 1, ''), (4, 'A4', 1, ''), (5, 'Eb4', 1, 's'), (6, 'D4', 2, 'v')], 1.1)
    b.kuzusu(162, 'D4', 6, .4, 1.1, .25, .0833)
    b.harau(168, ['D2', 'A2', 'D3', 'A3', 'D4'], 1.1, .022, 4)
    for x, c, d in ((32, ['D3', 'A3', 'D4'], 16), (48, ['G2', 'D3', 'Bb3'], 16), (64, ['D3', 'A3'], 24), (96, ['D3', 'A3', 'D4', 'A4'], 16), (112, ['G2', 'D3', 'Bb3', 'D4'], 16), (128, ['D3', 'A3', 'D4'], 16), (144, ['Bb2', 'G3', 'D4'], 16)):
        b.pad(x, c, d, .46)
    return b.mix(loop_beats=176, dens=1.46)


@sound('yasha.tetsu.kyoku.wakare', ja='鉄心の琵琶・渡る', en='Music: Tesshin, crossing', stream=True, q=5, field='music')
def _(k):
    """別れ。夜が明けてゆく橋で、琵琶が一面だけ。主題の最後の音が、はじめて明るい所へほどける。足音は、だんだん遠くなる"""
    b = Hashi(60, 24, tail=6, beats=1)
    b.harau(0, ['D2', 'A2', 'D3'], .60, .07, 4)
    b.fushi(1.5, [(0, 'D3', 1.2, 'v'), (1.2, 'A3', .6, ''), (1.8, 'Bb3', 1.6, 'v'), (3.4, 'G3', .9, ''), (4.3, 'A3', .9, ''), (5.2, 'Eb3', .9, 's'), (6.1, 'D3', 2.4, 'v')], .66)
    b.harau(10, ['G2', 'D3', 'G3'], .52, .06, 3)
    b.fushi(11, [(0, 'A3', .8, ''), (.8, 'Bb3', .6, ''), (1.4, 'D4', 2.0, 'v'), (3.4, 'C4', .7, ''), (4.1, 'A3', 1.0, 'v'), (5.1, 'G3', .8, ''), (5.9, 'A3', 1.4, 'v')], .60)
    # 陰のない音へ
    b.harau(19, ['D2', 'A2', 'D3', 'F#3'], .58, .09, 5)
    b.bi(20.6, 'A3', 1, .42, yure=1)
    b.bi(21.6, 'D4', 4, .50, yure=1)
    for i, x in enumerate((11.8, 12.7, 13.6, 14.5, 15.5, 16.5, 17.6, 18.7, 19.9)):
        b.ashi(x, .34 * .80 ** i)
    for x, c, d, v in ((1.5, ['D3', 'A3'], 8, .10), (10, ['G2', 'D3', 'Bb3'], 4.5, .12), (14.5, ['F2', 'C3', 'A3'], 4.5, .12), (19, ['D3', 'A3', 'F#4'], 6, .14)):
        b.pad(x, c, d, v)
    b.rin(19, 'A5', .16)
    return b.mix(dens=.80)
