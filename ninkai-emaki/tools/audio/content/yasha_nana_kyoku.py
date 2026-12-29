"""名無の曲。能管（鋭くて、どの音階にもきちんとは合わない笛）と、水と、小鼓。
一の段では、主題の音がひとつずつ欠けてゆく（技を渡すたびに、名が一字ずつ消えたように）。欠けた所では、水が一滴落ちる。
三の段で、六人の夜叉の楽器が一節ずつ主題を返しに来て、最後に全員で弾く。別れでは六人がひと音ずつ、主題の六つの音を弾く。七つ目の音は、鳴らない。"""
import functools

import numpy as np
import scipy.signal as sg
from band import Band, hz
from blocks import tsurigane
from dsp import *
from nanahoshi import *
from nksound import sound
from parts import *
from score import groove, roll
from yasha_ken_kyoku import oshi, shizuku
from yasha_kuri_kyoku import hiku
from yasha_nana import yoruno
from yasha_tama_kyoku import shinobue
from yasha_tetsu_kyoku import biwa


def nokan(notes, spb, seed=1):
    """能管。'h'=ひしぎ（裏返った鋭い高音） 's'=下から大きくしゃくる 'v'=遅く深い揺り 'm'=息だけで始まる 'o'=終わりが落ちる 'k'=指で震わせる。
    ひとつひとつの音が、決まった高さからわずかに外れる"""
    end = max(b + d for b, _, d, _ in notes) * spb + .7
    m = n(end)
    f, a, br, vib, hi_ = (np.zeros(m) for _ in range(5))
    last = None
    r = rng(seed)
    for b, nm, d, ex in notes:
        i, j = n(b * spb) if b > 0 else 0, min(m, n((b + d) * spb))
        L = j - i
        t = np.arange(L) / SR
        tgt = hz(nm) * 2 ** (r.uniform(-.22, .22) / 12)
        start = tgt * 2 ** (-(4.2 if 's' in ex else 1.5) / 12) if last is None or 's' in ex else last
        g = tgt + (start - tgt) * np.exp(-t / (.110 if 's' in ex else .040))
        if 'k' in ex:
            g = np.where(np.sin(2 * np.pi * 8.5 * t) > 0, g, g * 2 ** (1.4 / 12))
        e = np.minimum(1, t / (.09 if 'm' in ex else .03)) * (1 - .22 * t / max(t[-1], 1e-3))
        rest = t[-1] - t
        if 'o' in ex:
            g = g * 2 ** (-3.5 / 12 * np.exp(-rest / .09))
        f[i:j] = g
        a[i:j] = e * np.minimum(1, (rest + .001) / (.16 if 'o' in ex else .05))
        br[i:j] = .26 + 1.1 * np.exp(-t / .06) + (2.0 * np.exp(-t / .30) if 'm' in ex else 0)
        if 'v' in ex:
            vib[i:j] = np.clip((t - .30) / .8, 0, 1)
        if 'h' in ex:
            hi_[i:j] = 1
        last = tgt
    f[f == 0] = last
    f = sg.sosfiltfilt(sg.butter(2, 50, 'low', fs=SR, output='sos'), f)
    a = sg.sosfiltfilt(sg.butter(1, 26, 'low', fs=SR, output='sos'), a)
    hi_ = sg.sosfiltfilt(sg.butter(1, 26, 'low', fs=SR, output='sos'), hi_)
    tt = np.arange(m) / SR
    lfo = np.sin(2 * np.pi * (4.2 * tt + .25 * np.sin(2 * np.pi * .31 * tt)))
    f = f * (1 + .019 * vib * lfo) * (1 + .0022 * lp(rng(seed + 1).standard_normal(m), 7) * 40)
    a = np.clip(a * (1 + .24 * vib * lfo), 0, 2)
    ph = 2 * np.pi * np.cumsum(f) / SR
    # 管の中の「喉」のせいで、上の音がきっちり倍にならない。それが能管の、かすれた鋭さ
    y = np.sin(ph) * (1 - .45 * hi_) + .52 * np.sin(2.013 * ph + .4) + .34 * np.sin(3.02 * ph) * (1 + hi_) + .15 * np.sin(4.05 * ph + 1) * (1 + 1.6 * hi_) + .06 * np.sin(5.1 * ph)
    air = tvf(noise(end, 177 + seed, .1)[:m], np.clip(f * .8, 200, 9000), np.clip(f * 4.2, 800, 13500), slope=12)
    air = air / (np.abs(air).max() + 1e-9)
    return (np.tanh(y * (.62 + .5 * hi_)) * .62 + air * br * (1.0 + .5 * hi_)) * a


@functools.lru_cache(None)
def kotsuzumi(k):
    """小鼓。0=ポ（打ったあと、紐を締めて音が上がる） 1=プ 2=タ 3=チ"""
    s = .7
    t = T(s)
    if k < 2:
        f = (176, 214)[k] * (1 + (.30, .12)[k] * (1 - np.exp(-t / .07)))
        x = (sine(f) + .34 * sine(f * 1.72) + .16 * sine(f * 2.55)) * hit(s, .004, (.17, .10)[k])
    else:
        x = modes(s, np.array([(432, 540)[k - 2]]) * np.array([1, 1.62, 2.4]), [.045, .024, .012], [1, .6, .3], 7 + k)
    return fade(x + bp(noise(s, 11000 + k, .2), 700, 4200) * hit(s, .0006, .008) * (.35, .45, .9, .7)[k], .0004, .05)


@functools.lru_cache(None)
def ootsuzumi():
    """大鼓。乾いた、一打ち"""
    s = .5
    return fade(modes(s, [905, 1430, 2210, 3320], [.030, .020, .012, .008], [1, .8, .5, .3], 71) + bp(noise(s, 11010), 1400, 8000) * hit(s, .0003, .007) * .9, .0003, .04)


@functools.lru_cache(None)
def shikabane(f):
    """水に落ちる一滴。欠けた音の代わり"""
    s = 2.0
    return fade(shizuku(f)[:n(1.8)] * .8 + mix(1.8, (drop(.4, f * .5, f, 0, .03), .0, .5)), .0005, .3)


class Mizube(Band):
    GAIN = {**Band.GAIN, 'nokan': .60, 'mizu': .42, 'tsuzumi': .74, 'ootsu': .30, 'yoru': .52, 'biwa': 1.05, 'fue': .46, 'kaneoto': .34, 'pad': .40}
    PAN = {**Band.PAN, 'nokan': .04, 'mizu': .34, 'tsuzumi': .26, 'ootsu': -.34, 'yoru': 0, 'biwa': -.22, 'fue': .30, 'kaneoto': -.10}
    WET = {**Band.WET, 'nokan': .55, 'mizu': .62, 'tsuzumi': .26, 'ootsu': .30, 'yoru': .10, 'biwa': .24, 'fue': .34, 'kaneoto': .40}

    def no(self, b, notes, v=1.0, seed=1):
        self.put('nokan', b, nokan(notes, self.spb, seed), v)

    def mizu(self, b, nm, v=1.0):
        self.put('mizu', b, shikabane(hz(nm)), v)

    def ko(self, b, k, v=1.0):
        self.put('tsuzumi', b, kotsuzumi(k), v)

    def oo(self, b, v=1.0):
        self.put('ootsu', b, ootsuzumi(), v)

    def kaze(self, b, d, v=1.0, seed=1):
        s = d * self.spb
        self.put('yoru', b, yoruno(s, 11100 + seed, 60, 520) * swell(s, .5, 1.3, 1.3) + bp(noise(s, 11120 + seed, .3), 900, 4200) * swell(s, .55, 2, 2) * .12, v)

    def bi(self, b, nm, d=1, v=1.0, yure=0):
        self.put('biwa', b, biwa(hz(nm), round(d * self.spb, 2), min(1, round(v * 2) / 2), 0, yure), v)


def music(name, ja, en, **k):
    return sound('yasha.nana.kyoku.' + name, ja=ja, en=en, stream=True, q=5, field='music', **{'loop': True, **k})


def kakeru(notes, naki):
    """番号 naki の音を抜いた節"""
    return [x for i, x in enumerate(notes) if i not in naki]


@music('ichi', '名無の笛・水に映る', 'Music: Nanashi, in the water')
def _(k):
    """一の段。岸の無い水の上に、笛がひとり。主題が、吹くたびに一音ずつ欠ける"""
    b = Mizube(58, 20, tail=6)
    for i in range(5):
        b.kaze(i * 16, 19, .55 + .1 * (i % 2), i + 1)
    for x, c, d, v in ((0, ['D2', 'A2'], 16, .15), (16, ['D2', 'A2'], 16, .17), (32, ['Bb1', 'F2'], 8, .17), (40, ['G1', 'D2'], 8, .17), (48, ['Eb2', 'Bb2'], 8, .18), (56, ['D2', 'A2'], 8, .18), (64, ['D2', 'A2', 'Eb3'], 16, .16)):
        b.pad(x, c, d, v)
    big = okt(nobashi(SHICHISEI, 1.5), 1)
    # 欠ける順: 終わりから
    for o, naki in ((2, ()), (20, (6,)), (36, (5, 6)), (52, (2, 5, 6))):
        b.no(o, kakeru(big, naki), .92 - .04 * len(naki), 3 + o)
        for i in naki:
            x, nm, _, _ = big[i]
            b.mizu(o + x, nm[:-1] + str(int(nm[-1]) - (0 if i != 6 else 0)), .85)
    b.no(68, [(0, 'A5', 2.4, 'mv'), (2.5, 'G5', .5, ''), (3, 'Eb5', 1.2, 's'), (4.4, 'D5', 4.0, 'mvo')], .72, 9)
    # 水琴
    for x, nm, v in ((0, 'D5', .5), (14.5, 'A5', .3), (15.25, 'Eb5', .24), (17.5, 'G4', .34), (31, 'Bb5', .30), (32.5, 'D5', .34), (33.75, 'A4', .24), (47, 'Eb5', .36), (48.5, 'Bb4', .30), (49.25, 'G5', .22), (62, 'D5', .40), (63.5, 'A5', .28), (65, 'Eb5', .28), (66, 'D4', .36), (77, 'G5', .24), (78.5, 'D5', .22)):
        b.mizu(x, nm, v)
    # 遠い鼓。人の気配だけ
    for bar in range(6, 20):
        o = bar * 4
        b.taiko(o, .20 if bar < 12 else .28)
        if bar % 2 == 0:
            b.ko(o + 2, 0, .26)
        if bar % 4 == 3:
            b.ko(o + 1.5, 1, .18)
            b.ko(o + 3, 0, .30)
    b.rin(0, 'D5', .26)
    b.rin(40, 'G5', .16)
    return b.mix(loop_beats=80, dens=.98)


@music('ni', '名無の笛・星が消える', 'Music: Nanashi, the stars go out')
def _(k):
    """二の段。闇。小鼓と大鼓が、見えない足音のように近づいてくる。笛は、振り向くたびに別の所で裏返る"""
    b = Mizube(94, 32, tail=4)
    A = [(0, 0, 1.0), (1.5, 2, .50), (2, 1, .62), (3, 0, .84), (3.5, 3, .34)]
    B = [(0, 0, .9), (.75, 3, .36), (1.5, 0, .72), (2.5, 2, .52), (3, 1, .60), (3.25, 1, .42), (3.5, 0, .80)]
    R = ['D2', 'D2', 'Eb2', 'D2', 'Bb1', 'A1', 'Eb2', 'D2']
    for bar in range(32):
        o, i = bar * 4, bar % 8
        for x, kk, v in (A if bar % 2 == 0 else B):
            b.ko(o + x, kk, v * (.62 if bar < 4 else .86))
        if bar >= 4 and bar % 2 == 1:
            b.oo(o + 1, .55)
            b.oo(o + 2.75, .40)
        if bar >= 8:
            b.taiko(o, .82)
            b.taiko(o + 2.5, .48)
            b.bass(o, R[i], 1.4, .55)
            b.bass(o + 1.5, R[i], .9, .40)
            b.bass(o + 2.5, R[i], 1.4, .50)
        if bar >= 16:
            for q in range(8):
                b.naka(o + q / 2, (.40, .16, .30, .18, .36, .20, .42, .28)[q])
        if bar >= 20:
            for x, v in ((0, .7), (.75, .45), (1.5, .6), (2.25, .4), (2.5, .6), (3.5, .5)):
                b.chug(o + x, R[i], .4, .52 * v)
        if i == 7:
            roll(b, o + 2, 2, .10, .62, div=6, who='naka')
        if bar % 4 == 1:
            b.mizu(o + 3.5, ('A4', 'Eb5', 'G4', 'D5')[bar // 4 % 4], .34)
    for i in range(4):
        b.kaze(i * 32, 30, .60, 11 + i)
    # 笛。裏返り、落ち、黙る
    b.no(0, [(0, 'D6', 1.6, 'hso')], .62, 21)
    b.no(9, [(0, 'A5', .5, ''), (.5, 'Bb5', 1.2, 'v'), (1.75, 'A5', .5, ''), (2.25, 'Eb5', 1.6, 'so')], .74, 22)
    b.no(17, [(0, 'D5', .5, 's'), (.5, 'Eb5', .5, ''), (1, 'G5', .5, ''), (1.5, 'A5', 1.5, 'k'), (3, 'Bb5', 1.8, 'vo')], .80, 23)
    b.no(25, [(0, 'D6', .75, 's'), (.75, 'C6', .5, ''), (1.25, 'A5', 1.0, ''), (2.25, 'G5', .5, ''), (2.75, 'Eb5', .5, ''), (3.25, 'D5', 2.6, 'vo')], .82, 24)
    b.no(32, okt(SHICHISEI, 1), .92, 25)
    b.no(40, okt(KOTAE, 1), .92, 26)
    b.no(50, [(0, 'A5', .5, 's'), (.5, 'A5', .25, ''), (.75, 'Bb5', .5, ''), (1.25, 'A5', .75, 'o'), (3, 'D6', 2.4, 'hso')], .78, 27)
    b.no(64, okt(SHICHISEI, 1), 1.0, 28)
    b.no(72, [(0, 'D5', .5, ''), (.5, 'G5', .5, ''), (1, 'A5', .5, ''), (1.5, 'D6', 2.0, 'sk'), (3.5, 'C6', .5, ''), (4, 'Bb5', 1.0, ''), (5, 'A5', 2.6, 'vo')], 1.0, 29)
    b.no(82, [(0, 'Eb6', 1.2, 'hs'), (1.25, 'D6', .75, ''), (2, 'Bb5', .75, ''), (2.75, 'A5', .5, ''), (3.25, 'G5', .75, ''), (4, 'Eb5', 1.4, 's'), (5.5, 'D5', 2.4, 'vo')], .95, 30)
    b.no(96, okt(SHICHISEI, 1), 1.0, 31)
    b.no(104, okt(KOTAE, 1), 1.0, 32)
    b.no(114, [(0, 'A5', .33, ''), (.33, 'Bb5', .33, ''), (.66, 'A5', .34, ''), (1, 'G5', .33, ''), (1.33, 'A5', .33, ''), (1.66, 'G5', .34, ''), (2, 'Eb5', .5, 's'), (2.5, 'D5', 1, 'o'), (5, 'D6', 3, 'hso')], .9, 33)
    for x, c, d in ((32, ['D3', 'A3'], 8), (40, ['Bb2', 'G3'], 8), (64, ['D3', 'A3', 'Eb4'], 8), (72, ['G2', 'D3', 'Bb3'], 8), (80, ['Eb3', 'Bb3'], 8), (96, ['D3', 'A3', 'D4'], 8), (104, ['Bb2', 'G3', 'D4'], 8), (112, ['A2', 'Eb3'], 14)):
        b.pad(x, c, d, .30)
    b.swell(60, 4, .55)
    b.crash(64, .42)
    b.crash(96, .36)
    return b.mix(loop_beats=128, dens=1.30)


@music('san', '名無の笛・七つ、揃う', 'Music: Nanashi, all seven')
def _(k):
    """三の段。空が回りだす。六人の夜叉が一人ずつ、自分の楽器で主題を返しに来る。最後に、七人で"""
    b = Mizube(120, 46, tail=4)
    R = ['D2', 'D2', 'G2', 'D2', 'Bb1', 'G2', 'Eb2', 'D2']
    for bar in range(46):
        o, i = bar * 4, bar % 8
        calm = 22 <= bar < 28
        if not calm:
            groove(b, bar, .72 if bar < 4 else .82 if bar < 16 else .98, 0 if bar < 4 else 1 if bar < 28 else 2)
            for x, v in ((0, .8), (.75, .5), (1.5, .7), (2.5, .7), (3, .5), (3.5, .6)):
                b.chug(o + x, R[i], .4, (.42 if bar < 16 else .60) * v)
            b.bass(o, R[i], 1.4, .60)
            b.bass(o + 1.5, R[i], .9, .46)
            b.bass(o + 2.5, R[i], 1.4, .54)
        else:
            b.taiko(o, .42)
            for x, kk, v in ((0, 0, .7), (1.5, 2, .4), (2, 1, .5), (3, 0, .7)):
                b.ko(o + x, kk, v)
        if bar % 2 == 1 and not calm:
            b.oo(o + 1, .40)
        if i == 7:
            roll(b, o + 2, 2, .16, .80, div=6, who='naka')
    b.no(0, [(0, 'D6', 2.4, 'hso'), (4, 'A5', .5, 's'), (4.5, 'Bb5', .5, ''), (5, 'A5', .5, ''), (5.5, 'G5', .5, ''), (6, 'Eb5', .75, 's'), (6.75, 'D5', 3.0, 'vo')], .80, 41)
    # 篠突の尺八
    b.shaku(16, SHICHISEI, 1.05)
    b.shaku(24, [(0, 'D4', .5, 's'), (.5, 'G4', .5, ''), (1, 'A4', .5, ''), (1.5, 'D5', 2.2, 'v')], .9)
    # 大鐘坊の鐘
    for x, nm, _, _ in SHICHISEI:
        b.put('kaneoto', 28 + x, tsurigane(3.0, hz(nm) / 2, 11200 + int(x * 2), .9), 1.0)
    # 繰音の三味線
    hiku(b, 36, SHICHISEI, .95)
    # 硯海の箏
    for x, nm, d, e in SHICHISEI:
        f = hz(nm) * 2
        b.put('koto', 44 + x, oshi(f, d * b.spb, 'y' if 'v' in e else 'a' if 's' in e else 'h', 1.0), .95)
        b.put('koto', 44 + x + .06, oshi(f / 2, d * b.spb, 'h', .3), .5)
    # 玉緒の篠笛
    b.put('fue', 52, shinobue([(x, nm[:-1] + str(int(nm[-1]) + 1), d, 'u' if d < 1.2 else 'uv') for x, nm, d, _ in SHICHISEI], b.spb), 1.0)
    for q in range(16):
        b.kane(52 + q / 2, .34 if q % 2 == 0 else .2, closed=q % 4 == 3)
    # 鉄心の琵琶
    for x, nm, d, e in SHICHISEI:
        b.bi(60 + x, nm[:-1] + '3', d, 1.0, 1 if 'v' in e else 0)
        b.bi(60 + x, nm[:-1] + '2', d, .6)
    # 名無の笛
    b.no(68, okt(SHICHISEI, 1), 1.05, 42)
    b.no(76, okt(KOTAE, 1), 1.05, 43)
    # 息を呑む間。水だけ
    b.no(90, [(0, 'A5', 2.0, 'mv'), (2.25, 'Bb5', 1.0, ''), (3.25, 'A5', .75, ''), (4, 'G5', 1.0, ''), (5, 'Eb5', 1.5, 's'), (6.5, 'D5', 4.5, 'mvo')], .80, 44)
    b.kaze(88, 24, .8, 21)
    for x, nm, v in ((88, 'D5', .6), (94, 'A4', .4), (99, 'Eb5', .44), (101, 'D5', .4), (104, 'G4', .4), (106, 'Bb4', .4), (108, 'D5', .5)):
        b.mizu(x, nm, v)
    b.swell(108, 4, .8)
    # 七人で
    for o, tema in ((112, SHICHISEI), (120, KOTAE), (128, SHICHISEI), (136, KOTAE), (152, SHICHISEI), (160, KOTAE)):
        b.no(o, okt(tema, 1), 1.0, 45 + o)
        b.shaku(o, tema, .70)
        hiku(b, o, tema, .62)
        for x, nm, d, e in tema:
            b.put('koto', o + x, oshi(hz(nm) * 2, d * b.spb, 'h', .3), .55)
            b.bi(o + x, nm[:-1] + str(int(nm[-1]) - 1), d, .75)
        b.put('fue', o, shinobue([(x, nm[:-1] + str(int(nm[-1]) + 1), d, '') for x, nm, d, _ in tema], b.spb), .55)
        b.put('kaneoto', o, tsurigane(3.4, 73.4, 11220, 1.2), 1.0)
    b.no(144, [(0, 'D6', 1.8, 'hs'), (2, 'C6', .5, ''), (2.5, 'Bb5', .5, ''), (3, 'A5', 1, ''), (4, 'G5', .5, ''), (4.5, 'A5', .5, ''), (5, 'Bb5', 1, 'k'), (6, 'A5', 1.8, 'vo')], 1.0, 60)
    b.no(168, [(0, 'A5', .5, 's'), (.5, 'Bb5', .5, ''), (1, 'D6', 1, ''), (2, 'Eb6', 1, 'h'), (3, 'D6', 4.4, 'hvo')], 1.0, 61)
    b.no(177, [(0, 'A5', .5, ''), (.5, 'G5', .5, ''), (1, 'Eb5', 1, 's'), (2, 'D5', 3, 'vo')], .9, 62)
    for x, c, d in ((68, ['D3', 'A3', 'D4'], 8), (76, ['Bb2', 'G3', 'D4'], 8), (88, ['D3', 'A3'], 12), (100, ['Eb3', 'Bb3'], 10), (112, ['D3', 'A3', 'D4'], 8), (120, ['G2', 'D3', 'Bb3'], 8), (128, ['Bb2', 'F3', 'D4'], 8), (136, ['G2', 'D3', 'Bb3'], 8), (144, ['Eb3', 'Bb3'], 8), (152, ['D3', 'A3', 'D4'], 8), (160, ['Bb2', 'G3', 'D4'], 8), (168, ['D3', 'A3'], 14)):
        b.pad(x, c, d, .34)
    for x, v in ((16, .4), (68, .6), (112, .8), (128, .5), (152, .7), (168, .5)):
        b.crash(x, v)
    b.swell(64, 4, .6)
    b.swell(148, 4, .6)
    return b.mix(loop_beats=184, dens=1.44)


@music('wakare', '名無の笛・名乗る', 'Music: Nanashi, your name', loop=False)
def _(k):
    """別れ。笛が、はじめて主題を最後まで吹く。それから六人の楽器が、ひと音ずつ同じ主題を弾く。七つ目の音は鳴らない（それは、来た者の名）"""
    b = Mizube(60, 34, tail=6, beats=1)
    b.kaze(0, 20, .5, 31)
    b.kaze(16, 20, .5, 32)
    b.no(1, okt(nobashi([(x, nm, d, 'v' if d > 1.2 else '') for x, nm, d, _ in SHICHISEI], 1.12), 1), .66, 71)
    b.mizu(12.4, 'D5', .4)
    o, k_ = 14, 1.25
    F = [(x * k_, nm, d) for x, nm, d, _ in SHICHISEI]
    b.shaku(o + F[0][0], [(0, 'D4', 2.4, 'v')], .62)
    b.put('kaneoto', o + F[1][0], tsurigane(4.0, hz('A3') / 1, 11240, 1.2), .72)
    hiku(b, o + F[2][0], [(0, 'Bb4', 2.0, 'v')], .50)
    b.put('koto', o + F[3][0], oshi(hz('G4'), 2.0, 'y', .7), .72)
    b.put('fue', o + F[4][0], shinobue([(0, 'A5', 1.8, 'v')], 1.0), .62)
    b.bi(o + F[5][0], 'Eb3', 2.4, .80, 1)
    # 七つ目。水が一滴。それきり、静か
    b.mizu(o + F[6][0], 'D5', .75)
    b.pad(1, ['D3', 'A3'], 10, .10)
    b.pad(14, ['G2', 'D3', 'Bb3'], 8, .11)
    b.pad(26, ['D3', 'A3', 'F#4'], 8, .15)
    b.rin(26.2, 'A5', .20)
    b.rin(27.4, 'D6', .14)
    for i, nm in enumerate(('D4', 'F#4', 'A4', 'D5')):
        b.put('koto', 26.4 + .16 * i, oshi(hz(nm), 3.0, 'h', .1), .30)
    return b.mix(dens=.74)
