"""玉緒の曲。祭囃子。篠笛が吹き、鉦が刻み、締太鼓が跳ね、大太鼓が地を打つ。手拍子は、集まってくる人の数だけ増える。
音の並びは民謡音階（D F G A C）で明るく、七つ星の主題のところだけ都節に翳る。
一の段は宵の口、遠くから近づいてくる囃子。二の段は花盛りの早囃子。三の段は大詰めの乱れ打ち。別れは、笛だけが川の向こうへ帰ってゆく。
約束: 尺八は篠突、三味線は繰音、箏は硯海の楽器なので使わない。"""
import functools

import numpy as np
import scipy.signal as sg
from band import Band, hz
from dsp import *
from nanahoshi import *
from nksound import sound
from score import roll

HANE = (0, .29, .5, .79)                                      # 十六分の跳ね


def h16(q):
    return q // 4 + HANE[q % 4]


def h8(b):
    """八分の裏を、少し後ろへ"""
    f = b - int(b)
    return int(b) + (.5 + .08 if abs(f - .5) < .01 else f)


def shinobue(notes, spb):
    """篠笛。澄んで高く、息は細い。'u'=打ち指（上の音を一瞬はさむ） 'v'=揺り 's'=しゃくり 'k'=ころころと転がす"""
    end = max(b + d for b, _, d, _ in notes) * spb + .5
    m = n(end)
    f, a, br, vib = np.zeros(m), np.zeros(m), np.zeros(m), np.zeros(m)
    last = None
    for b, nm, d, ex in notes:
        i, j = n(b * spb) if b > 0 else 0, min(m, n((b + d) * spb))
        L = j - i
        t = np.arange(L) / SR
        tgt = hz(nm)
        g = np.full(L, tgt)
        if 's' in ex or last is None:
            g = tgt * 2 ** (-1.6 / 12 * np.exp(-t / .045))
        else:
            g = tgt + (last - tgt) * np.exp(-t / .010)
        if 'u' in ex:
            g = np.where((t > .012) & (t < .050), tgt * 2 ** (2.2 / 12), g)
        if 'k' in ex:
            g = np.where((np.sin(2 * np.pi * 11 * t) > .2) & (t < d * spb * .75), tgt * 2 ** (2 / 12), g)
        f[i:j] = g
        e = np.minimum(1, t / .016) * (1 - .22 * t / max(t[-1], 1e-3))
        a[i:j] = e * np.minimum(1, (t[-1] - t + .001) / .028)
        br[i:j] = .10 + .8 * np.exp(-t / .022)
        if 'v' in ex:
            vib[i:j] = np.clip((t - .16) / .35, 0, 1)
        last = tgt
    f[f == 0] = last
    f = sg.sosfiltfilt(sg.butter(2, 110, 'low', fs=SR, output='sos'), f)
    a = sg.sosfiltfilt(sg.butter(1, 45, 'low', fs=SR, output='sos'), a)
    tt = np.arange(m) / SR
    lfo = np.sin(2 * np.pi * 5.9 * tt)
    f = f * (1 + .009 * vib * lfo)
    a = np.clip(a * (1 + .16 * vib * lfo), 0, 2)
    ph = 2 * np.pi * np.cumsum(f) / SR
    y = np.sin(ph) + .30 * np.sin(2 * ph + .3) + .10 * np.sin(3 * ph) + .03 * np.sin(4 * ph + 1)
    air = tvf(noise(end, 78, .1)[:m], np.clip(f * .9, 200, 9000), np.clip(f * 2.6, 600, 13000), slope=14)
    air = air / (np.abs(air).max() + 1e-9)
    return (y * .5 + air * br) * a


@functools.lru_cache(None)
def te(k):
    """手拍子。大勢が、すこしずつずれる"""
    s = .28
    r = rng(8400 + k)
    return reverb(mix(s, *[(bp(noise(.12, 8410 + 9 * k + i, .1), 700 + 60 * i, 3400 + 200 * i) * hit(.12, .0005, .014), float(r.uniform(0, .028)), .7) for i in range(7)]), .5, .2)


@functools.lru_cache(None)
def chan(k):
    """手持ちの鉦。0=チャン（響かせる） 1=チキ（押さえる） 2=こする裏"""
    s = .9 if k == 0 else .16
    f = np.array([1180, 1196, 2710, 3320, 4420, 5890, 7300.])
    return modes(s, f, (.30 if k == 0 else .030) * np.array([1, .9, .7, .6, .4, .3, .2]), [1, .8, .7, .5, .45, .3, .2], 8450 + k) + bp(noise(s, 8455 + k), 3500, 11000) * hit(s, .0003, .004) * .6


class Matsuri(Band):
    GAIN = {**Band.GAIN, 'shaku': 1.45, 'koto': .95, 'suzu': .66, 'kane': .24, 'shime': .52, 'crash': .36, 'odaiko': .54, 'chudo': .36, 'chugL': .22, 'chugR': .22, 'bass': .24}
    WET = {**Band.WET, 'shaku': .34, 'koto': .42, 'suzu': .16, 'kane': .20}
    PAN = {**Band.PAN, 'shaku': .10, 'koto': -.34, 'suzu': .0}

    def fue(self, b, notes, v=1.0):
        self.put('shaku', b, shinobue(notes, self.spb), v)

    def fue2(self, b, notes, v=1.0):
        """もう一管。左の、すこし遠くから"""
        self.put('koto', b, shinobue([(x + .012, nm, d, e) for x, nm, d, e in notes], self.spb), v)

    def te(self, b, v=1.0):
        self.put('suzu', b, te(int(b) % 4), v)

    def chan(self, b, k=0, v=1.0):
        self.put('kane', b, chan(k), v)

    def konchiki(self, bar, v=1.0, komakai=False):
        """コンチキチン。鉦の一小節"""
        o = bar * 4
        for q, k, w in ((0, 0, 1), (2, 1, .5), (3, 1, .62), (4, 0, .8), (6, 1, .5), (7, 1, .62), (8, 0, .9), (10, 1, .5), (11, 1, .62), (12, 1, .7), (13, 1, .5), (14, 1, .7), (15, 1, .5)):
            self.chan(o + h16(q), k, v * w)
        if komakai:
            for q in (1, 5, 9):
                self.chan(o + h16(q), 1, v * .34)

    def teke(self, bar, v=1.0, kata=0):
        """締太鼓。テケテン テケテン テンテン ツクツク"""
        P = (((0, .9), (2, .4), (3, .55), (4, .9), (6, .4), (7, .55), (8, .9), (10, .8), (12, .5), (13, .34), (14, .6), (15, .4)),
             ((0, .9), (1, .36), (2, .5), (4, .8), (5, .36), (6, .5), (8, .9), (9, .4), (10, .56), (11, .4), (12, .9), (14, .7)),
             ((0, .8), (3, .7), (6, .8), (8, .5), (9, .5), (10, .6), (11, .6), (12, .8), (13, .5), (14, .9), (15, .6)))[kata % 3]
        for q, w in P:
            self.shime(bar * 4 + h16(q), v * w)


A1 = [(0, 'A5', 1.5, 'v'), (1.5, 'G5', .5, ''), (2, 'A5', .5, ''), (2.5, 'C6', .5, 'u'), (3, 'A5', 1, ''), (4, 'G5', .5, ''), (4.5, 'F5', .5, ''), (5, 'D5', 1, ''), (6, 'F5', .5, 'u'), (6.5, 'G5', .5, ''), (7, 'A5', 1, 'k')]
A2 = [(0, 'C6', 1, 'v'), (1, 'A5', .5, ''), (1.5, 'G5', .5, ''), (2, 'A5', 1, 'u'), (3, 'G5', .5, ''), (3.5, 'F5', .5, ''), (4, 'G5', .5, 'u'), (4.5, 'F5', .5, ''), (5, 'D5', 2.6, 'v')]
B1 = [(0, 'D6', 1.5, 'sv'), (1.5, 'C6', .5, ''), (2, 'A5', 1, 'u'), (3, 'C6', .5, ''), (3.5, 'A5', .5, ''), (4, 'G5', 1, 'u'), (5, 'A5', .5, ''), (5.5, 'G5', .5, ''), (6, 'F5', .5, ''), (6.5, 'G5', .5, ''), (7, 'D5', 1, '')]
B2 = [(0, 'D5', .5, ''), (.5, 'F5', .5, ''), (1, 'G5', .5, ''), (1.5, 'A5', .5, 'u'), (2, 'C6', 1, ''), (3, 'D6', 1, 'u'), (4, 'C6', .5, ''), (4.5, 'A5', .5, ''), (5, 'G5', .5, ''), (5.5, 'A5', .5, 'u'), (6, 'D5', 2, 'v')]
# 早囃子の掛け合い。細かく転がす
C1 = [(0, 'D6', .5, 'u'), (.5, 'C6', .25, ''), (.75, 'A5', .25, ''), (1, 'C6', .5, 'u'), (1.5, 'A5', .25, ''), (1.75, 'G5', .25, ''), (2, 'A5', .5, 'u'), (2.5, 'G5', .25, ''), (2.75, 'F5', .25, ''), (3, 'G5', 1, 'k'), (4, 'F5', .5, 'u'), (4.5, 'G5', .5, ''), (5, 'A5', .5, 'u'), (5.5, 'C6', .5, ''), (6, 'D6', 2, 'kv')]
C2 = [(0, 'F6', .5, 'u'), (.5, 'D6', .5, ''), (1, 'C6', .5, ''), (1.5, 'D6', .5, 'u'), (2, 'A5', 1, 'v'), (3, 'C6', .5, ''), (3.5, 'A5', .5, ''), (4, 'G5', .5, 'u'), (4.5, 'A5', .25, ''), (4.75, 'G5', .25, ''), (5, 'F5', .5, ''), (5.5, 'G5', .5, 'u'), (6, 'D5', 2, 'v')]


def haneru(notes):
    """節も、囃子といっしょに跳ねさせる"""
    out = []
    for b, nm, d, e in notes:
        x, y = h8(b), h8(b + d)
        out.append((x, nm, max(.12, y - x), e))
    return out


def shita(notes, k=3):
    """下に添える管。民謡音階で k つ下"""
    S = ['C', 'D', 'F', 'G', 'A']
    out = []
    for b, nm, d, e in notes:
        p, o = nm[:-1], int(nm[-1])
        if p not in S:
            out.append((b, nm[:-1] + str(o - 1), d, e))
            continue
        i = S.index(p) + 5 * o - k
        out.append((b, S[i % 5] + str(i // 5), d, e.replace('k', '')))
    return out


def music(name, ja, en):
    return sound('yasha.tama.kyoku.' + name, ja=ja, en=en, stream=True, loop=True, q=5, field='music')


@music('ichi', '玉緒の囃子・宵宮', 'Music: Tamao, festival eve')
def _(k):
    """一の段。遠くの囃子が、だんだん近づいてくる。八小節ごとに、鉦、締太鼓、手拍子が増える"""
    b = Matsuri(112, 32, tail=4)
    NE = ['D2', 'D2', 'G2', 'D2', 'F2', 'C2', 'G2', 'D2']
    UP = {'D2': ['D3', 'A3'], 'G2': ['G2', 'D3'], 'F2': ['F2', 'C3'], 'C2': ['C3', 'G3']}
    for bar in range(32):
        o, i, sec = bar * 4, bar % 8, bar // 8
        lv = (.62, .80, .90, 1.0)[sec]
        b.taiko(o, .72 * lv)
        b.taiko(o + h8(2.5), .44 * lv)
        if bar % 2:
            b.taiko(o + 3, .50 * lv)
        b.konchiki(bar, .46 * lv, sec == 3)
        if sec >= 1 or bar >= 4:
            b.teke(bar, .56 * lv, 0 if i % 4 != 3 else 2)
        if sec >= 1:
            b.bass(o, NE[i], 1.4, .60 * lv)
            b.bass(o + h8(2.5), NE[i], .9, .44 * lv)
            b.rim(o + 1, .26 * lv)
            b.rim(o + 3, .30 * lv)
        if sec >= 2:
            b.te(o + 1, .50)
            b.te(o + 3, .56)
            b.pad(o, UP[NE[i]], 4, .30)
        if sec == 3:
            b.naka(o + h8(1.5), .34)
            b.naka(o + 2, .30)
            b.te(o + h8(3.5), .30)
        if i == 7:
            roll(b, o + 2, 2, .12, .5 + .1 * sec)
            for q in range(8, 16):
                b.chan(o + h16(q), 1, .30 + .03 * q)
    F = haneru
    for at, nt, v in ((0, A1, .62), (8, A2, .66), (16, B1, .70), (24, B2, .72), (32, A1, .90), (40, A2, .90), (48, B1, .95), (56, B2, .95)):
        b.fue(at, F(nt), v)
    # 七つ星。ここだけ都節に翳る
    b.fue(64, okt(SHICHISEI, 1), 1.0)
    b.fue(72, okt(KOTAE, 1), .95)
    b.fue2(66, okt(nobashi([(0, 'D4', 1.5, 'v'), (2, 'G4', 1.4, 'v')], 2), 0), .5)
    for at, nt in ((80, A1), (88, B2), (96, A1), (104, A2), (112, B1), (120, B2)):
        b.fue(at, F(nt), 1.0)
        if at >= 96:
            b.fue2(at, F(shita(nt)), .72)
    return b.mix(loop_beats=128, dens=1.05)


@music('ni', '玉緒の囃子・花盛り', 'Music: Tamao, full bloom')
def _(k):
    """二の段。夜になって、花火が上がりつづける。笛二管の掛け合いと、三つ割りで転がる締太鼓、みんなの手拍子"""
    b = Matsuri(146, 40, tail=3.5)
    R = ['D2', 'D2', 'F2', 'C2', 'D2', 'D2', 'G2', 'A1']
    UP = {'D2': ['D3', 'A3', 'D4'], 'F2': ['F2', 'C3', 'A3'], 'C2': ['C3', 'G3'], 'G2': ['G2', 'D3', 'Bb3'], 'A1': ['A2', 'E3']}
    for bar in range(40):
        o, i, sec = bar * 4, bar % 8, bar // 8
        lv = (.84, .92, .74, 1.0, 1.0)[sec]
        for x, v in ((0, .95), (h8(1.5), .60), (2, .50), (3, .78)):
            b.taiko(o + x, v * lv)
        for q, v in ((3, .34), (6, .46), (7, .30), (10, .44), (11, .34), (14, .54), (15, .42)):
            b.naka(o + h16(q), v * lv)
        b.konchiki(bar, .60 * lv, True)
        b.teke(bar, .74 * lv, (0, 1, 0, 2)[i % 4])
        b.te(o + 1, .62 * lv)
        b.te(o + 3, .70 * lv)
        if i % 4 == 3:
            b.te(o + h8(2.5), .5 * lv)
            b.te(o + h8(3.5), .5 * lv)
        b.rim(o + 1, .34 * lv)
        b.rim(o + 3, .40 * lv)
        for x in range(8):
            b.bass(o + h8(x / 2), R[i], .4, (.76 if x in (0, 3, 6) else .40) * lv)
        b.pad(o, UP[R[i]], 4, .40)
        if sec >= 3:
            for x in (0, h8(1.5), 3):
                b.chug(o + x, R[i], .6, .34, mute=x != 0)
        if i == 7:
            roll(b, o + 2, 2, .16, .95)
        if i == 0:
            b.crash(o, .34)
    F = haneru
    PL = ((0, A1, 1), (8, C1, 2), (16, A2, 1), (24, C2, 2), (32, B1, 1), (40, C1, 2), (48, B2, 1), (56, C2, 2))
    for at, nt, w in PL:
        (b.fue if w == 1 else b.fue2)(at, F(nt), 1.0 if w == 1 else 1.25)
    b.fue(64, okt(nobashi(SHICHISEI, 2), 1), 1.0)            # 花火の間（ま）。主題を、倍にゆっくり
    b.fue2(80, okt(KOTAE, 1), 1.1)
    b.fue(88, okt(SHICHISEI, 1), 1.0)
    for at, nt in ((96, C1), (104, C2), (112, B1), (120, B2), (128, C1), (136, C2)):
        b.fue(at, F(nt), 1.0)
        b.fue2(at, F(shita(nt)), .84)
    b.fue(144, okt(SHICHISEI, 1), 1.05)
    b.fue(152, F(B2), 1.05)
    b.fue2(144, okt(SHICHISEI, 0), .9)
    b.fue2(152, F(shita(B2)), .9)
    b.swell(92, 4, .7)
    return b.mix(loop_beats=160, dens=1.22)


@music('san', '玉緒の囃子・大詰め', 'Music: Tamao, grand finale')
def _(k):
    """三の段。煙と金の雨の中の、乱れ打ち。真ん中で一度、笛ひとつと手拍子だけになり、そこから総出で戻ってくる"""
    b = Matsuri(160, 48, tail=4)
    R = ['D2', 'D2', 'Bb1', 'C2', 'D2', 'F2', 'G2', 'A1']
    UP = {'D2': ['D3', 'A3', 'D4'], 'F2': ['F2', 'C3', 'A3'], 'C2': ['C3', 'G3', 'E4'], 'G2': ['G2', 'D3', 'Bb3'], 'A1': ['A2', 'E3', 'A3'], 'Bb1': ['Bb2', 'F3', 'D4']}
    F = haneru
    for bar in range(48):
        o, i = bar * 4, bar % 8
        if 24 <= bar < 32:                                     # 手締めの間
            b.te(o + 1, .9)
            b.te(o + 3, .95)
            if bar % 2:
                b.te(o + h8(2.5), .7)
            b.konchiki(bar, .30 + .04 * (bar - 24))
            b.taiko(o, .50 + .05 * (bar - 24))
            if bar >= 28:
                b.teke(bar, .30 + .16 * (bar - 28), 1)
                b.bass(o, R[i], 3.6, .6)
            if bar == 31:
                roll(b, o, 4, .12, 1.0)
                b.swell(o, 4, 1.0)
            continue
        lv = .90 if bar < 8 else 1.0
        for x, v in ((0, 1.0), (h8(.5), .50), (h8(1.5), .82), (2, .66), (3, .92), (h8(3.5), .60)):
            b.taiko(o + x, v * lv)
        for q, v in ((2, .40), (3, .44), (5, .40), (7, .50), (9, .46), (10, .62), (11, .46), (13, .56), (14, .70), (15, .60)):
            b.naka(o + h16(q), v * lv)
        b.konchiki(bar, .70 * lv, True)
        b.teke(bar, .86 * lv, (1, 0, 1, 2)[i % 4])
        for x in (1, 3):
            b.te(o + x, .78 * lv)
            b.rim(o + x, .55 * lv)
        for x in range(8):
            b.bass(o + h8(x / 2), R[i], .4, .82 if x % 2 == 0 else .54)
        b.pad(o, UP[R[i]], 4, .50)
        for x in (0, h8(.5), h8(1.5), 2, 3, h8(3.5)):
            b.chug(o + x, R[i], .42 if x else .6, .52 * lv, mute=x not in (0, 3))
        if i in (3, 7):
            roll(b, o + 2, 2, .24, 1.0)
        if i in (0, 4):
            b.crash(o, .52 if i == 0 else .30)
    for at, nt in ((0, C1), (8, C2), (16, B1), (24, B2), (32, C1), (40, C2)):
        b.fue(at, F(nt), 1.05)
        if at >= 16:
            b.fue2(at, F(shita(nt)), .92)
    hi = okt(SHICHISEI, 1)
    b.fue(48, hi, 1.1)
    b.fue2(48, okt(SHICHISEI, 0), .9)
    b.fue(56, okt(KOTAE, 1), 1.05)
    b.fue2(56, okt(KOTAE, 0), .8)
    for at, nt in ((64, B1), (72, C2), (80, C1), (88, B2)):
        b.fue(at, F(nt), 1.08)
        b.fue2(at, F(shita(nt)), .95)
    b.fue(96, okt(nobashi(SHICHISEI, 2), 1), .95)            # 笛ひとつ
    b.fue(112, okt(KOTAE, 1), 1.0)
    b.fue2(116, okt([(0, 'D4', 2, 'v'), (2, 'G4', 2, 'v')], 0), .7)
    for at, nt in ((128, hi), (136, okt(KOTAE, 1)), (144, F(C1)), (152, F(C2)), (160, hi), (168, F(B2)), (176, F(C1)), (184, F(C2))):
        b.fue(at, nt, 1.12)
        b.fue2(at, [(x, nm[:-1] + str(int(nm[-1]) - 1), d, e.replace('k', '')) for x, nm, d, e in nt] if nt is hi or at == 136 else shita(nt), .95)
    return b.mix(loop_beats=192, dens=1.34)


@sound('yasha.tama.kyoku.wakare', ja='玉緒の囃子・あとの祭り', en='Music: Tamao, after the festival', stream=True, q=5, field='music')
def _(k):
    """別れ。片付いた広場で、笛がひとつ。遠くの鉦が、思い出したように二つ三つ鳴る。線香花火の間は、ずっと小さい"""
    b = Matsuri(54, 10, tail=5)
    b.fue(0, [(0, 'D5', 1.5, 'v'), (1.5, 'A5', .5, ''), (2, 'Bb5', 2, 'sv'), (4, 'G5', 1, ''), (5, 'A5', 1, 'u'), (6, 'Eb5', 1, 's'), (7, 'D5', 3, 'v')], .62)
    b.fue(11, [(0, 'D5', 1, ''), (1, 'F5', .5, ''), (1.5, 'G5', .5, ''), (2, 'A5', 2.4, 'v'), (4.5, 'G5', .5, 'u'), (5, 'F5', 1, ''), (6, 'D5', 3.4, 'v')], .54)
    b.fue(22, [(0, 'A5', 1.5, 'sv'), (1.5, 'G5', .5, ''), (2, 'F5', 1, ''), (3, 'G5', 1, 'u'), (4, 'D5', 5, 'v')], .44)
    b.fue2(31, [(0, 'A5', 1, ''), (1, 'C6', 1, 'u'), (2, 'D6', 4, 'v')], .26)
    for x, v in ((3.4, .16), (10, .20), (10.62, .12), (20.6, .14), (27.4, .16), (28, .10), (36.5, .12)):
        b.chan(x, 0, v)
    for x, v in ((0, .22), (8, .18), (16, .16), (24, .14)):
        b.taiko(x, v)
    for x, c, d in ((0, ['D3', 'A3'], 8), (8, ['G2', 'D3', 'Bb3'], 5), (13, ['F2', 'C3', 'A3'], 6), (19, ['D3', 'A3'], 6), (25, ['G2', 'D3'], 4), (29, ['D3', 'A3', 'D4'], 10)):
        b.pad(x, c, d, .07)
    for x, nm, v in ((4, 'A5', .16), (15, 'D6', .16), (26, 'F6', .12), (37, 'D6', .18)):
        b.rin(x, nm, v)
    return b.mix(dens=.85)
