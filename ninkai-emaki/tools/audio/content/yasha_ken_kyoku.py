"""硯海の曲。箏が書く。右手の爪が点と払い、左手の押し手が、墨のにじみ。
下を十七絃（低い箏）が支え、拍は水琴窟の滴と、紙を撫でる穂で刻む。段が進むと紙が狭くなるように音が増え、最後は一枚の余白へ戻る。
約束: 三味線は繰音、尺八は篠突の楽器なので使わない。金の段でも鐘は磬だけ。"""
import functools

import numpy as np
from band import Band, hz, koto_note
from dsp import *
from nanahoshi import *
from nksound import sound
from score import roll

SCALE = ['D', 'Eb', 'G', 'A', 'Bb']


def ue(nm, k=1):
    """都節の中で k つ隣の絃"""
    p, o = nm[:-1], int(nm[-1])
    i = SCALE.index(p) + k
    return SCALE[i % 5] + str(o + i // 5)


@functools.lru_cache(None)
def oshi(f, sec, kata, haba):
    """左手で絃を押して音を曲げる。kata: a=後押し(弾いてから上げる) o=押し放し(上げておいて戻す) y=揺り h=引き色(わずかに下げて戻す)"""
    x = koto_note(f, sec + .5)
    m = len(x)
    t = np.arange(m) / SR
    k = {'a': 1 / (1 + np.exp(-(t - .20) / .035)),
         'o': 1 - 1 / (1 + np.exp(-(t - .26) / .045)),
         'y': np.clip((t - .16) / .2, 0, 1) * (.5 - .5 * np.cos(2 * np.pi * 5.2 * t)) * np.exp(-t / 1.3),
         'h': -np.exp(-((t - .22) / .07) ** 2)}[kata]
    r = 2 ** (k * haba / 12)
    return np.interp(np.cumsum(r) - 1, np.arange(m), x, right=0)


@functools.lru_cache(None)
def shizuku(f):
    """水琴窟"""
    s = 1.8
    return modes(s, [f, f * 1.006, f * 2.32, f * 3.89], [.5, .42, .2, .1], [1, .7, .3, .14], int(f)) + sine(glide(s, f * .55, f, .012)) * hit(s, .0008, .03) * .5


@functools.lru_cache(None)
def ho(k, sec):
    """穂が紙を撫でる一刷け。拍の裏に置く"""
    e = swell(sec, .3, 1.2, 1.8)
    return (tvf(noise(sec, 9800 + k, .2), 500 + 900 * e, 1600 + 3600 * e, 14) * e + grains(sec, 300, 9810 + k, 2400, 9000, (.0008, .003), (.1, .7), 3) * e * .5) * 1.2


class Koto(Band):
    """箏二面と十七絃"""
    GAIN = {**Band.GAIN, 'koto': 1.22, 'shamisen': 1.05, 'suzu': 1.5, 'rin': .26, 'shime': .46}
    WET = {**Band.WET, 'shamisen': .26, 'suzu': .16}

    def e(self, b, nm, d=1, v=1.0, kata=None, haba=1.0):
        f = hz(nm)
        self.put('koto', b, koto_note(f, d * self.spb) if kata is None else oshi(f, d * self.spb, kata, haba), v)

    def e2(self, b, nm, d=1, v=1.0):
        """向かい合うもう一面。左から鳴る"""
        self.put('shamisen', b, koto_note(hz(nm) * 1.0012, d * self.spb), v * .8)

    def hiku_(self, b, nm, d=1, v=1.0):
        """十七絃。低くて太い"""
        f = hz(nm)
        x = koto_note(f, d * self.spb + .4)
        self.put('bass', b, lp(x, 1500) * 2.4, v)

    def drop(self, b, nm, v=1.0):
        self.put('rin', b, shizuku(hz(nm)), v)

    def ho(self, b, d=.5, v=1.0):
        self.put('suzu', b, ho(int(b * 4) % 5, d * self.spb), v)

    def nagashi(self, b, d, hi='D6', kazu=11, v=.5, up=False):
        """流し爪。高い絃から低い絃へ、だんだん遅く"""
        nm = [ue(hi, -i) for i in range(kazu)]
        for i, x in enumerate(nm[::-1] if up else nm):
            t = (i / kazu) ** (.82 if up else 1.25)
            self.e(b + d * t, x, 1.2, v * (.55 + .45 * (i / kazu if up else 1 - .5 * i / kazu)))

    def suri(self, b, nm, d, v=.5, k=6):
        """すくい爪の連なり（トレモロ）"""
        m = max(2, int(d * k))
        for i in range(m):
            self.e(b + i * d / m, nm, .3, v * (1 if i % 2 == 0 else .6) * (.5 + .5 * np.sin(np.pi * (i + 1) / (m + 1))))


def fushi(b, at, notes, v=1.0, wari=False):
    """節を箏で書く。s=押し放し v=揺り m=引き色で消える 無印=ひと爪。wari=割り爪（オクターブ下を添える）"""
    for x, nm, d, e in notes:
        kata, haba = ('o', 1.0) if 's' in e else ('y', .6) if 'v' in e else ('h', .5) if 'm' in e else (None, 0)
        o = at + x
        b.e(o, nm, d, v, kata, haba)
        if wari and nm[-1] > '3':
            b.e(o + .02, nm[:-1] + str(int(nm[-1]) - 1), d, v * .5)
        if d >= 2 and 'v' in e:   # 伸ばす音の尻に、爪で小さく返す
            b.e(o + d - .5, ue(nm), .25, v * .30)
            b.e(o + d - .25, nm, .4, v * .34)


def music(name, ja, en):
    return sound('yasha.ken.kyoku.' + name, ja=ja, en=en, stream=True, loop=True, q=5, field='music')


@music('ichi', '硯海の書・白紙', 'Music: Kenkai, white paper')
def _(k):
    """一の段。何も無い紙に、滴がひとつ。箏は一字ずつ置くように弾いて、間のほうを長く取る。八小節ごとに一枚、下の声が増える"""
    b = Koto(88, 24, tail=4)
    NE = ['D2', 'D2', 'G2', 'D2', 'Eb2', 'Bb1', 'G2', 'D2']
    AYA = [['D4', 'A4', 'D5', 'A4'], ['D4', 'G4', 'D5', 'Eb5'], ['G3', 'D4', 'Bb4', 'A4'], ['D4', 'A4', 'Eb5', 'D5'], ['Eb4', 'Bb4', 'G4', 'Eb5'], ['Bb3', 'G4', 'D5', 'Bb4'], ['G3', 'D4', 'A4', 'G4'], ['D4', 'A4', 'D5', 'A5']]
    for bar in range(24):
        o, i, sec = bar * 4, bar % 8, bar // 8
        for x, nm in ((0, 'D5'), (2.5, 'A5')) if i % 2 == 0 else ((1, 'Bb5'), (3.25, 'G5')):
            b.drop(o + x, nm, .5 if sec == 0 else .36)
        b.ho(o + 1, 1, .34 + .1 * sec)
        b.ho(o + 3, .8, .26 + .1 * sec)
        if bar >= 2:
            b.hiku_(o, NE[i], 3.5, .62)
        if bar >= 4:
            b.taiko(o, .34 + .12 * sec)
            b.hiku_(o + 2.5, {'D2': 'A2', 'G2': 'D3', 'Eb2': 'Bb2', 'Bb1': 'G2'}[NE[i]], 1.2, .34)
        if sec >= 1:
            for q in range(8):
                b.e2(o + q / 2, AYA[i][q % 4], .8, (.44 if q % 4 == 0 else .26) + .05 * sec)
            b.taiko(o + 2.5, .22 + .1 * sec)
            b.rim(o + 3.5, .22)
        if sec >= 2:
            for x, v in ((1, .30), (1.5, .18), (3, .34), (3.5, .22), (3.75, .26)):
                b.shime(o + x, v)
            b.pad(o, {'D2': ['D3', 'A3'], 'G2': ['G2', 'D3'], 'Bb1': ['Bb2', 'G3'], 'Eb2': ['Eb3', 'Bb3']}[NE[i]], 4, .28)
        if i == 7:
            b.nagashi(o + 2, 2, 'D6', 11, .34)
    # 一字ずつ
    fushi(b, 0, [(0, 'D4', 3, 'v'), (3, 'A4', 1, ''), (4, 'Bb4', 2.6, 's'), (7, 'A4', 1, 'm')], .92)
    fushi(b, 8, [(0, 'G4', 1.5, ''), (1.5, 'A4', .5, ''), (2, 'Eb4', 2, 's'), (4, 'D4', 3.6, 'v')], .9)
    fushi(b, 16, [(0, 'D5', 2, 'v'), (2, 'Bb4', .5, ''), (2.5, 'A4', 1.5, 's'), (4, 'G4', 1, ''), (5, 'Eb4', 1, ''), (6, 'D4', 2, 'm')], .92)
    # 七つ星
    fushi(b, 32, SHICHISEI, 1.0, True)
    fushi(b, 40, [(0, 'D4', .5, ''), (.5, 'Eb4', .5, ''), (1, 'G4', 1, ''), (2, 'A4', 2, 'v'), (4, 'Bb4', .5, ''), (4.5, 'A4', .5, ''), (5, 'G4', .5, ''), (5.5, 'Eb4', .5, 's'), (6, 'D4', 2, 'v')], .95)
    fushi(b, 48, KOTAE, 1.0, True)
    fushi(b, 56, [(0, 'Eb5', 1, 's'), (1, 'D5', .5, ''), (1.5, 'Bb4', .5, ''), (2, 'A4', 1.5, 'v'), (4, 'G4', .5, ''), (4.5, 'A4', .5, '')], .95)
    # 二面で呼び交わす
    fushi(b, 64, okt(SHICHISEI, 1), .86, True)
    fushi(b, 72, [(0, 'A5', 1, ''), (1, 'G5', .5, ''), (1.5, 'Eb5', .5, 's'), (2, 'D5', 2, 'v'), (4, 'Bb4', .5, ''), (4.5, 'D5', .5, ''), (5, 'Eb5', .5, ''), (5.5, 'D5', .5, ''), (6, 'A4', 2, 'v')], .9, True)
    fushi(b, 80, KOTAE, 1.0, True)
    fushi(b, 88, [(0, 'G4', .5, ''), (.5, 'A4', .5, ''), (1, 'Bb4', .5, ''), (1.5, 'A4', .5, ''), (2, 'G4', .5, ''), (2.5, 'Eb4', .5, 's'), (3, 'D4', 3, 'v')], 1.0, True)
    return b.mix(loop_beats=96, dens=1.0)


# 早書き。一小節を十六の点で
HAYA = [['D4', 'A4', 'D5', 'A4', 'Eb5', 'D5', 'A4', 'D5', 'G5', 'Eb5', 'D5', 'A4', 'Bb4', 'A4', 'G4', 'A4'],
        ['Eb4', 'Bb4', 'Eb5', 'Bb4', 'G5', 'Eb5', 'Bb4', 'Eb5', 'A5', 'G5', 'Eb5', 'D5', 'Eb5', 'D5', 'Bb4', 'G4'],
        ['G3', 'D4', 'G4', 'D4', 'A4', 'G4', 'D4', 'G4', 'Bb4', 'A4', 'G4', 'Eb4', 'G4', 'A4', 'Bb4', 'D5'],
        ['A3', 'Eb4', 'A4', 'Eb4', 'Bb4', 'A4', 'Eb4', 'A4', 'D5', 'Bb4', 'A4', 'G4', 'Eb4', 'D4', 'Eb4', 'A4']]


def haya(b, bar, k, v, who='e2', o_=0):
    for i, nm in enumerate(HAYA[k % 4]):
        getattr(b, who)(bar * 4 + i / 4, nm[:-1] + str(int(nm[-1]) + o_), .5, v * (1 if i % 8 == 0 else .72 if i % 4 == 0 else .46 if i % 2 == 0 else .34))


@music('ni', '硯海の書・墨界', 'Music: Kenkai, the world of ink')
def _(k):
    """二の段。紙が墨に沈む。もう一面の箏が早書きで走り、十七絃と太鼓が、筆を担いだ老人の足取りで揺れる（三・三・二）"""
    b = Koto(126, 32, tail=3.5)
    R = ['D2', 'D2', 'Eb2', 'D2', 'G2', 'G2', 'Bb1', 'A1']
    UP = {'D2': ['D3', 'A3'], 'G2': ['G2', 'D3'], 'Bb1': ['Bb2', 'G3'], 'Eb2': ['Eb3', 'Bb3'], 'A1': ['A2', 'Eb3']}
    K = {'D2': 0, 'Eb2': 1, 'G2': 2, 'Bb1': 1, 'A1': 3}
    for bar in range(32):
        o, i, sec = bar * 4, bar % 8, bar // 8
        lv = (.80, .92, .74, 1.0)[sec]
        for x, v in ((0, .95), (1.5, .66), (3, .74)):  # 三・三・二
            b.taiko(o + x, v * lv)
            b.hiku_(o + x, R[i], 1.4, v * .72 * lv)
        for x, v in ((.75, .30), (2.25, .40), (2.5, .34), (3.5, .46), (3.75, .34)):
            b.naka(o + x, v * lv)
        for q in range(16):
            b.shime(o + q / 4, (.54 if q in (0, 6, 12) else .30 if q % 4 == 2 else .15) * lv)
        for x in (.5, 1.5, 2.5, 3.5):
            b.ho(o + x, .5, .62 * lv)
        b.rim(o + 1, .40 * lv)
        b.rim(o + 3.5, .34 * lv)
        for x in range(8):
            b.bass(o + x / 2, R[i], .4, (.74 if x in (0, 3, 6) else .34) * lv)
        b.pad(o, UP[R[i]], 4, .42)
        if sec != 2:
            haya(b, bar, K[R[i]], .72 * lv)
        else:  # 山水。早書きが止み、滴と流し爪だけの、広い景
            for x, nm in ((0, 'D5'), (1.5, 'A5'), (3, 'G5')):
                b.drop(o + x, nm, .5)
            if i % 2 == 0:
                b.nagashi(o, 3.6, ['D6', 'Eb6', 'G6', 'D6'][i // 2], 14, .40, up=i % 4 == 2)
        if sec == 3:
            haya(b, bar, K[R[i]], .40, 'e', 0)
            for x in (0, 1.5, 3):
                b.chug(o + x, R[i], .7, .34, mute=x != 0)
        if i == 7:
            roll(b, o + 2, 2, .14, .9)
        if i == 0:
            b.crash(o, .36)
    fushi(b, 0, [(0, 'D5', 1.5, 'v'), (1.5, 'Eb5', .5, ''), (2, 'D5', 1, ''), (3, 'A4', 1, 's'), (4, 'Bb4', 1.5, 'v'), (5.5, 'A4', .5, ''), (6, 'G4', 1, ''), (7, 'A4', 1, '')], .95, True)
    fushi(b, 8, [(0, 'Bb4', 1.5, 's'), (1.5, 'G4', .5, ''), (2, 'Eb4', 2, 'v'), (4, 'D4', .5, ''), (4.5, 'G4', .5, ''), (5, 'A4', .5, ''), (5.5, 'Bb4', .5, ''), (6, 'A4', 2, 'v')], .95, True)
    fushi(b, 16, [(0, 'G5', 1, 's'), (1, 'Eb5', .5, ''), (1.5, 'D5', 1.5, 'v'), (3, 'Bb4', 1, ''), (4, 'A4', 1, ''), (5, 'Bb4', .5, ''), (5.5, 'D5', .5, ''), (6, 'Eb5', 2, 's')], .95, True)
    fushi(b, 24, [(0, 'D5', 1, ''), (1, 'Bb4', 1, ''), (2, 'G4', 1, ''), (3, 'Bb4', 1, ''), (4, 'A4', 3, 'v')], .95, True)
    fushi(b, 32, okt(SHICHISEI, 1), 1.0, True)
    fushi(b, 40, okt(KOTAE, 0), 1.0, True)
    fushi(b, 48, okt(SHICHISEI, 1), 1.0, True)
    fushi(b, 56, [(0, 'A5', 1, 'v'), (1, 'G5', .5, ''), (1.5, 'Eb5', .5, ''), (2, 'D5', 1, 's'), (3, 'Eb5', .5, ''), (3.5, 'D5', .5, ''), (4, 'Bb4', .5, ''), (4.5, 'A4', .5, ''), (5, 'G4', .5, ''), (5.5, 'Eb4', .5, ''), (6, 'D4', 2, 'v')], 1.0, True)
    fushi(b, 66, nobashi(SHICHISEI, 2), .92)
    fushi(b, 84, nobashi([(0, 'G4', 1, 's'), (1, 'A4', 1, ''), (2, 'D5', 2.4, 'v')], 2), .9)
    fushi(b, 96, okt(SHICHISEI, 1), 1.05, True)
    fushi(b, 104, okt(KOTAE, 1), .92, True)
    fushi(b, 112, [(0, 'G5', 2, 'v'), (2, 'A5', 1, 's'), (3, 'G5', 1, ''), (4, 'Eb5', 1, ''), (5, 'D5', 1, ''), (6, 'Bb4', 1, ''), (7, 'D5', 1, ''), (8, 'A4', 1, ''), (9, 'Bb4', 1, ''), (10, 'D5', 4, 'v')], 1.05, True)
    b.swell(92, 4, .6)
    return b.mix(loop_beats=128, dens=1.2)


@music('san', '硯海の書・紺紙金泥', 'Music: Kenkai, gold on indigo')
def _(k):
    """三の段。寝起きの老人が、本気で書く。大太鼓が一画、箏二面が一斉に払う。真ん中で紙が一枚、まっ白に戻って、滴だけが残る"""
    b = Koto(144, 40, tail=4)
    R = ['D2', 'D2', 'Bb1', 'G2', 'Eb2', 'Eb2', 'A1', 'A1']
    UP = {'D2': ['D3', 'A3', 'D4'], 'G2': ['G2', 'D3', 'Bb3'], 'Bb1': ['Bb2', 'G3', 'D4'], 'Eb2': ['Eb3', 'Bb3', 'G3'], 'A1': ['A2', 'Eb3', 'A3']}
    K = {'D2': 0, 'Eb2': 1, 'G2': 2, 'Bb1': 1, 'A1': 3}
    for bar in range(40):
        o, i = bar * 4, bar % 8
        if 16 <= bar < 22:  # 余白
            b.drop(o, ['D5', 'A5', 'Bb5', 'G5', 'A5', 'Eb5'][bar - 16], .9)
            b.drop(o + 2.5, ['A5', 'D6', 'G5', 'D5', 'D6', 'D5'][bar - 16], .5)
            b.ho(o + 1, 1.4, .8)
            b.hiku_(o, ['D2', 'D2', 'Bb1', 'G2', 'Eb2', 'A1'][bar - 16], 4, .8)
            b.taiko(o, .5)
            if bar >= 19:
                haya(b, bar, K[['D2', 'D2', 'Bb1', 'G2', 'Eb2', 'A1'][bar - 16]], .16 + .14 * (bar - 19))
            if bar == 21:
                roll(b, o, 4, .10, 1.0)
                b.swell(o, 4, .9)
            continue
        lv = .88 if bar < 8 else 1.0
        # 永字の拍: 点・横・縦・払い。太鼓が字を書く
        for x, v in ((0, 1.0), (.75, .60), (1.5, .84), (2.5, .90), (3.25, .56)):
            b.taiko(o + x, v * lv)
        for x, v in ((.5, .40), (1, .56), (2, .62), (3, .66), (3.5, .54), (3.75, .62)):
            b.naka(o + x, v * lv)
        for q in range(16):
            b.shime(o + q / 4, (.62 if q % 4 == 2 else .22 if q % 2 else .40) * lv)
        for x in range(8):
            b.bass(o + x / 2, R[i], .4, .80 if x % 2 == 0 else .54)
        for x in (.5, 1.5, 2.5, 3.5):
            b.ho(o + x, .5, .85 * lv)
        b.kane(o, .5 * lv)
        b.kane(o + 2.5, .4 * lv, closed=True)
        b.rim(o + 1, .55 * lv)
        b.rim(o + 3, .65 * lv)
        b.pad(o, UP[R[i]], 4, .52)
        b.hiku_(o, R[i], 1.5, .8)
        b.hiku_(o + 1.5, R[i], 1.0, .6)
        b.hiku_(o + 2.5, R[i], 1.4, .7)
        haya(b, bar, K[R[i]], .80 * lv)
        if bar >= 8:
            haya(b, bar, K[R[i]] + 1, .34, 'e', 0)
            for x in (0, .75, 1.5, 2.5, 3.25):
                b.chug(o + x, R[i], .5 if x else .7, .54 * lv, mute=x != 0)
        if i in (3, 7):
            b.nagashi(o + 2.4, 1.5, 'G6' if i == 7 else 'D6', 13, .52, up=i == 7)
        if i == 7:
            roll(b, o + 2, 2, .3, 1.0)
    for x in (0, 8, 22, 30, 38):
        b.crash(x * 4, .60)
        b.rin(x * 4, 'D6', .5)
    hi = okt(SHICHISEI, 1)
    fushi(b, 0, [(0, 'D5', 2, 'v'), (2, 'A5', 1, ''), (3, 'G5', .5, ''), (3.5, 'Eb5', .5, ''), (4, 'D5', 1, 's'), (5, 'Bb4', 1, ''), (6, 'D5', 2, 'v')], 1.0, True)
    fushi(b, 8, [(0, 'Bb4', 1, ''), (1, 'D5', 1, ''), (2, 'G5', 1.5, 's'), (3.5, 'Eb5', .5, ''), (4, 'D5', 1, ''), (5, 'Bb4', .5, ''), (5.5, 'G4', .5, ''), (6, 'A4', 2, 'v')], 1.0, True)
    fushi(b, 16, [(0, 'Eb5', 1.5, 'v'), (1.5, 'G5', .5, ''), (2, 'Bb5', 2, 's'), (4, 'A5', 1, ''), (5, 'G5', 1, ''), (6, 'Eb5', 2, 'v')], 1.0, True)
    fushi(b, 24, [(0, 'D5', .5, ''), (.5, 'Eb5', .5, ''), (1, 'D5', .5, ''), (1.5, 'A4', .5, ''), (2, 'Bb4', 1, ''), (3, 'A4', 1, ''), (4, 'Eb5', 1, 's'), (5, 'D5', 1.4, 'v')], 1.0, True)
    fushi(b, 32, hi, 1.05, True)
    fushi(b, 40, okt(KOTAE, 1), .95, True)
    fushi(b, 48, hi, 1.05, True)
    fushi(b, 56, [(0, 'G5', 1, ''), (1, 'A5', 1, ''), (2, 'Bb5', 1.5, 's'), (3.5, 'A5', .5, ''), (4, 'G5', .5, ''), (4.5, 'Eb5', .5, ''), (5, 'D5', 1, ''), (6, 'D5', 2, 'v')], 1.05, True)
    fushi(b, 66, [(0, 'D4', 4, 'v'), (6, 'A4', 2, ''), (8, 'Bb4', 4, 's'), (13, 'A4', 3, 'm')], .85)
    fushi(b, 88, hi, 1.1, True)
    fushi(b, 96, okt(KOTAE, 1), 1.0, True)
    fushi(b, 104, [(0, 'A5', 1, 'v'), (1, 'Bb5', 1, 's'), (2, 'A5', 1, ''), (3, 'G5', 1, ''), (4, 'Eb5', 1, ''), (5, 'G5', 1, ''), (6, 'A5', 2, 'v')], 1.05, True)
    fushi(b, 112, [(0, 'D6', 2, 'v'), (2, 'Bb5', 1, ''), (3, 'A5', 1, ''), (4, 'G5', 1, 's'), (5, 'Eb5', 1, ''), (6, 'D5', 2, 'v')], 1.0, True)
    fushi(b, 120, hi, 1.1, True)
    fushi(b, 128, okt(KOTAE, 1), 1.0, True)
    fushi(b, 136, [(0, 'Bb4', .5, ''), (.5, 'D5', .5, ''), (1, 'Eb5', .5, ''), (1.5, 'G5', .5, ''), (2, 'A5', .5, ''), (2.5, 'Bb5', .5, ''), (3, 'A5', 1, 's'), (4, 'G5', 1, ''), (5, 'Eb5', 1, ''), (6, 'D5', 2, 'v')], 1.1, True)
    for x, nm in ((144, 'D5'), (148, 'Eb5'), (152, 'G5'), (156, 'A5')):
        b.suri(x, nm, 4, .85, 6)
        b.suri(x, nm[:-1] + '4', 4, .55, 6)
    return b.mix(loop_beats=160, dens=1.32)


@sound('yasha.ken.kyoku.wakare', ja='硯海の書・落款', en='Music: Kenkai, the seal', stream=True, q=5, field='music')
def _(k):
    """別れ。舟が出る。箏ひとつ、七つ星をほどくように弾いて、最後の払いは、書かずに置いてゆく"""
    b = Koto(60, 8, tail=5)
    for x, nm, d, v, e in ((0, 'D4', 1.5, .8, 'y'), (1.5, 'A4', .5, .6, None), (2, 'Bb4', 2, .8, 'o'), (4, 'G4', 1, .66, None), (5, 'A4', 1, .62, None), (6, 'Eb4', 1, .72, 'o'), (7, 'D4', 3, .8, 'y')):
        b.e(x, nm, d + 1, v, e, 1.0 if e == 'o' else .5)
    for x, nm, v in ((0, 'D3', .4), (2, 'G3', .34), (4, 'Eb3', .32), (6, 'A2', .32), (7, 'D3', .4), (11, 'G2', .34), (15, 'D2', .5)):
        b.hiku_(x, nm, 4, v)
    for x, nm, v in ((10, 'D5', .5), (10.5, 'Eb5', .3), (11, 'G5', .46), (12, 'A5', .5), (13, 'G5', .3), (13.5, 'Eb5', .3), (15, 'D5', .6)):
        b.e(x, nm, 3, v, 'y' if v == .5 else None, .4)
    b.nagashi(16.5, 4.5, 'D7', 21, .30)
    for x, nm, v in ((3.4, 'A5', .3), (8.6, 'D6', .34), (12.6, 'Bb5', .22), (17, 'G5', .2), (22.4, 'D6', .4), (25.0, 'A5', .24)):
        b.drop(x, nm, v)
    for x in (1, 5, 9, 13, 17, 21):  # 舟が水を分ける
        b.ho(x, 3.2, .34)
    b.pad(0, ['D3', 'A3'], 9, .06)
    b.pad(10, ['G2', 'D3', 'Bb3'], 6, .07)
    b.pad(16, ['D3', 'A3', 'D4'], 11, .07)
    return b.mix(dens=.85)
