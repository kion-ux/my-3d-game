"""硯海。筆・紙・水・墨だけで組む。刃の音は持たない。
約束: 書く音は「穂が紙を撫でる長い擦れ」、字が本当になる音は「水琴窟の一滴＋その字の色」。七つの字は、耳だけで聞き分けられるように色を変える"""
from band import kane, koto_note, odaiko
from dsp import *
from nksound import sound
from parts import *


def ma(x, sec=1.6, wet=.24, lo=170, hi=6200):
    """何も無い白い間の響き。遠くまで柔らかく伸びる"""
    return reverb(x, sec, wet, lo=lo, hi=hi, pre=.022)


def fude(s, seed, lo=500, hi=3200, peak=.35, kasure=.5, body=.5):
    """穂が紙を走る。押さえると低く、払うと高くかすれる。kasure=毛の割れ"""
    e = swell(s, peak, 1.2, 1.7)
    hosoi = grains(s, 420, seed + 3, 1800, 7800, (.0008, .004), (.1, .8), 3.0) * e * kasure
    nure = tvf(noise(s, seed, .35), lo * .5, lo + (hi - lo) * e, 14) * e * (.55 + .45 * wobble(s, 27, .7, seed + 1))
    return nure * 1.2 + hosoi * .9 + bp(noise(s, seed + 2, .8), 90, 420) * e * body


def suikin(s, f, seed, tau=.5, amp=1.0):
    """水琴窟の一滴。甕の底で、澄んだ音が二つに割れて返る"""
    r = rng(seed)
    x = modes(s, [f, f * 1.006, f * 2.32, f * 3.89, f * 5.7], [tau, tau * .85, tau * .4, tau * .22, tau * .12], [1, .7, .34, .18, .1], seed)
    y = sine(glide(s, f * .55, f * 1.02, .012)) * hit(s, .0008, .03) * .5
    return (x + y) * amp + bp(noise(s, seed + 1), 2500, 9000) * hit(s, .0003, .003) * .25 * float(r.uniform(.8, 1.1))


def shizuku_(s, f, seed, big=1.0):
    """水面に落ちる滴。泡の上ずる音と、小さな跳ね"""
    x = sine(glide(s, f, f * 2.1, .05)) * hit(s, .001, .045 * big) + sine(glide(s, f * 1.6, f * 3.2, .03)) * hit(s, .001, .022) * .4
    hane = mix(s, *[(sine(glide(.12, f * q, f * q * 1.8, .03)) * hit(.12, .001, .016), t, a) for q, t, a in ((2.2, .07, .35), (2.9, .10, .25), (2.5, .15, .18))])
    return x + hane + bp(noise(s, seed), 800, 5000) * hit(s, .0004, .012) * .5 + thump(s, 190, 80, .02, .06 * big) * .6 * big


def washi(s, seed, peak=.4, rate=150):
    """和紙がひるがえる・擦れる"""
    e = swell(s, peak, 1.3, 1.6)
    return paper(s, seed, rate, 4600) * e + bp(noise(s, seed + 5, .6), 180, 1500) * e * wobble(s, 17, .8, seed + 6) * .7


def shibuki_(s, seed, k=9, f=520):
    """墨が跳ねて散る。粒がばらばらと紙に落ちる"""
    r = rng(seed)
    return mix(s, *[(shizuku_(.3, f * float(r.uniform(.7, 1.9)), seed + i, .4), float(r.uniform(0, s * .55)) ** 1.1, float(r.uniform(.25, .8))) for i in range(k)])


# ---------------------------------------------------------------- 本人の所作

@sound('yasha.ken.ashi', ja='裸足が紙を踏む', en='Bare feet pad on paper', vol=.5, dist=14, var=3)
def _(k):
    s = .32
    return ma(thump(s, 118, 70, .02, .045) * .9 + paper(s, 9000 + k, 90, 2600) * env(s, (0, 0), (.012, .6), (.10, .2), (.22, 0)) * .5 + bp(noise(s, 9003 + k, .5), 300, 1500) * hit(s, .004, .03) * .6, .8, .12)


@sound('yasha.ken.shigoku', ja='髭をしごく', en='He strokes his beard', vol=.5, dist=14)
def _(k):
    s = 1.0
    return ma(fude(s, 9010, 900, 3800, .4, .9, .1) * .6, .8, .14)


@sound('yasha.ken.warau', ja='老人が、ほ、ほ、と笑う', en='The old man chuckles', vol=.8, dist=28)
def _(k):
    # 喉の奥で転がす、息の多い笑い。言葉は無い
    s = 1.9
    parts = []
    for i, (t, f, a) in enumerate(((0, 168, .9), (.24, 176, 1), (.46, 170, .9), (.70, 160, .75), (.96, 148, .6), (1.24, 138, .42))):
        L = .20
        src = saw(glide(L, f * 1.05, f * .92, .1), seed=9020 + i) * env(L, (0, 0), (.02, 1), (.09, .6), (.20, 0)) + noise(L, 9030 + i, .2) * env(L, (0, .5), (.05, .9), (.2, 0)) * .4
        v = bp(src, 330, 620) * 1.0 + bp(src, 760, 1150) * .55 + bp(src, 2300, 3100) * .13
        parts.append((v, t, a))
    return ma(mix(s, *parts), 1.2, .18, 200)


@sound('yasha.ken.neiki', ja='寝息', en='Soft, sleeping breath', vol=.7, dist=20)
def _(k):
    s = 2.4
    su = bp(noise(s, 9040, .2), 700, 2600) * env(s, (0, 0), (.5, .5), (.95, .8), (1.1, 0), (s, 0))
    ha = bp(noise(s, 9041, .5), 260, 1300) * env(s, (0, 0), (1.25, 0), (1.45, .8), (2.1, .2), (s, 0))
    return ma(su + ha + mix(s, (suikin(1.2, 880, 9042, .5, .10), 1.15, 1)), 1.4, .2)


@sound('yasha.ken.otto', ja='おっとっと', en='He slips and flails', vol=.9, dist=26)
def _(k):
    s = 1.2
    return ma(mix(s, (whoosh(.4, 9050, 300, 1800, .5, .4, .3), 0, .8), (whoosh(.4, 9051, 420, 2300, .4, .3, .4), .28, .8), (whoosh(.4, 9052, 380, 2000, .5, .3, .4), .55, .7), (fude(.7, 9053, 300, 1600, .5, .3, .6), .1, .5)), .9, .16)


@sound('yasha.ken.shirimochi', ja='尻もちをつく', en='He sits down hard', vol=1, dist=30)
def _(k):
    s = .9
    return ma(thump(s, 128, 52, .035, .13, 2.2) * 1.2 + paper(s, 9060, 120, 3000) * hit(s, .004, .07) * .7 + wood(s, 300, 9061, .04) * .3, .9, .16, 60)


@sound('yasha.ken.achi', ja='あちち', en='He pats out the embers', vol=.9, dist=26)
def _(k):
    s = 1.4
    hi = bp(noise(s, 9070, .3), 300, 3600) * wobble(s, 14, .9, 9071) * env(s, (0, .7), (.5, .6), (1.1, .1), (s, 0)) * .5
    return ma(mix(s, (hi, 0, 1), *[(smack(.2, 9072 + i, 400, 2600, .012) + thump(.2, 170, 90, .01, .03) * .6, .18 + .17 * i, .8) for i in range(5)]), .9, .14)


# ---------------------------------------------------------------- 筆

@sound('yasha.ken.furu', ja='大筆が空を切る', en='The great brush sweeps the air', vol=.95, dist=30, var=3)
def _(k):
    s = .55
    w = whoosh(s, 9100 + k, 170, 1500 + 160 * k, .42, .9, .16) * 1.1
    ho = whoosh(s, 9104 + k, 900, 5200, .48, .1, .8, 2.4, 2.2) * .45                       # 穂の毛がばらける
    return ma(w + ho + mix(s, (shibuki_(.4, 9108 + k, 4, 700), .2, .25)), .8, .14, 110)


@sound('yasha.ken.furu_omo', ja='大筆が、体ごと振り抜かれる', en='The great brush swings with his whole body', vol=1, dist=36, var=2)
def _(k):
    s = .85
    return ma(whoosh(s, 9112 + k, 90, 1100, .46, 1.3, .14, 1.8, 1.6) * 1.4 + whoosh(s, 9115 + k, 700, 4600, .5, .1, .8, 2.4, 2.0) * .5 + mix(s, (shibuki_(.5, 9118 + k, 7, 560), .36, .35)), 1.0, .17, 70)


@sound('yasha.ken.tsuki', ja='穂先が突き出される', en='The brush tip lunges', vol=.95, dist=30, var=2)
def _(k):
    s = .5
    return ma(whoosh(s, 9120 + k, 260, 3200, .28, .6, .3, 2.6, 2.4) * 1.2 + thump(s, 180, 90, .02, .05) * .5 + mix(s, (shibuki_(.3, 9122 + k, 4, 800), .14, .3)), .8, .14, 110)


@sound('yasha.ken.ten', ja='点が落ちる', en='A dot of ink falls', vol=.95, dist=30, var=3)
def _(k):
    s = .7
    return ma(shizuku_(s, 300 - 20 * k, 9130 + k, 1.4) + smack(s, 9133 + k, 260, 1900, .016) * .8 + thump(s, 140, 62, .03, .09) * .8, 1.1, .2, 70)


@sound('yasha.ken.kaku', ja='筆が、紙を走る', en='The brush runs across paper', vol=.9, dist=34, var=3)
def _(k):
    s = 1.0
    a, b, c = fude(.42, 9140 + 5 * k, 420, 2600, .3, .5, .7), fude(.36, 9141 + 5 * k, 520, 3000, .4, .5, .6), fude(.55, 9142 + 5 * k, 380, 3600, .35, .8, .7)
    return ma(mix(s, (a, 0, .9), (b, .26, .8), (c, .46, 1), (thump(.2, 120, 70, .02, .04), 0, .4)), 1.2, .2, 110)


@sound('yasha.ken.kaku_haya', ja='一息に書く', en='Written in a single breath', vol=.9, dist=34, var=3)
def _(k):
    s = .62
    return ma(mix(s, (fude(.26, 9150 + 4 * k, 500, 3000, .3, .5, .6), 0, .9), (fude(.40, 9151 + 4 * k, 480, 4200, .3, .9, .6), .17, 1)), 1.0, .18, 120)


@sound('yasha.ken.harau', ja='払いが抜ける', en='A long stroke sweeps free', vol=.95, dist=36, var=2)
def _(k):
    s = .8
    return ma(fude(s, 9160 + k, 360, 4600, .28, 1.0, .8) + whoosh(s, 9162 + k, 400, 3800, .4, .3, .5) * .5, 1.2, .2, 100)


@sound('yasha.ken.nuku', ja='筆を抜く', en='The brush is drawn', vol=.85, dist=28)
def _(k):
    s = .8
    return ma(mix(s, (wood(.3, 640, 9170, .03) * .7, 0, 1), (fude(.5, 9171, 700, 4600, .5, .6, .2), .03, .8), (suikin(.7, 1318.5, 9172, .25, .35), .30, 1)), 1.2, .2)


@sound('yasha.ken.tsukeru', ja='筆が、墨を含む', en='The brush drinks ink', vol=.9, dist=26)
def _(k):
    s = 1.1
    guchu = bp(noise(s, 9180, .8), 120, 900) * swell(s, .35, 1.4, 1.8) * wobble(s, 12, .9, 9181)
    return ma(guchu * 1.4 + mix(s, (shizuku_(.5, 260, 9182, 1.2), .05, .9), (shizuku_(.4, 420, 9183, .6), .55, .6), (shizuku_(.4, 520, 9184, .5), .78, .5)), 1.2, .22, 70)


@sound('yasha.ken.oku', ja='筆を置く', en='The brush is laid down', vol=.7, dist=20)
def _(k):
    s = .6
    return ma(wood(s, 480, 9190, .04) * .8 + mix(s, (wood(.3, 620, 9191, .025), .09, .4)), 1.0, .2)


@sound('yasha.ken.kasugu', ja='大筆を担ぐ', en='He shoulders the great brush', vol=.75, dist=20)
def _(k):
    s = .7
    return ma(thump(s, 150, 80, .02, .06) * .8 + wood(s, 260, 9200, .05) * .6 + washi(s, 9201, .3, 90) * .4, .8, .14)


@sound('yasha.ken.tateru', ja='大筆が、紙に突き立つ', en='The great brush plunges down', vol=1.1, dist=52)
def _(k):
    s = 1.5
    x = odaiko(0)
    return ma(mix(s, (x[:n(1.4)], 0, .8), (shizuku_(.7, 170, 9210, 2.0), .01, 1.0), (shibuki_(.9, 9211, 12, 420), .06, .6), (smack(.3, 9212, 200, 2200, .02), 0, 1.0)), 1.6, .24, 40)


@sound('yasha.ken.nageru', ja='筆が放られる', en='The brush is thrown', vol=1, dist=36)
def _(k):
    s = .9
    r = mix(s, *[(whoosh(.2, 9220 + i, 300 + 60 * i, 2200 + 260 * i, .4, .3, .4), .09 * i, .8 - .07 * i) for i in range(7)])
    return ma(r + mix(s, (shibuki_(.4, 9229, 5, 700), .02, .4)), 1.2, .2, 120)


@sound('yasha.ken.toru', ja='筆が、手に戻る', en='The brush lands back in his hand', vol=1, dist=32)
def _(k):
    s = .8
    return ma(smack(s, 9230, 300, 2600, .012) + wood(s, 340, 9231, .05) * .9 + thump(s, 170, 80, .02, .06) * .8 + mix(s, (suikin(.6, 1174.7, 9232, .2, .25), .04, 1)), 1.0, .18, 80)


@sound('yasha.ken.hane', ja='墨がはね散る！', en='Ink splashes out!', vol=1, dist=34, var=2)
def _(k):
    s = 1.0
    return ma(mix(s, (whoosh(.4, 9240 + k, 260, 3000, .3, .7, .3, 2.4, 2.2), 0, 1.1), (shizuku_(.5, 210, 9242 + k, 1.4), .05, .8), (shibuki_(.9, 9244 + k, 14, 560), .08, .9)), 1.0, .18, 80)


@sound('yasha.ken.shizuku', ja='墨の滴が落ちる', en='A drop of ink falls', vol=.9, dist=32, var=3)
def _(k):
    s = 1.5
    f = (587.33, 698.46, 440.0)[k]
    return ma(mix(s, (shizuku_(.6, 230 + 30 * k, 9250 + k, 1.2), 0, 1), (suikin(1.3, f * 2, 9253 + k, .45, .42), .07, 1)), 2.0, .30, 90)


@sound('yasha.ken.shu', ja='朱が入る', en='Vermilion ink bites in', vol=.95, dist=34, var=2)
def _(k):
    s = .9
    return ma(fude(s, 9260 + k, 700, 5200, .3, .8, .3) * .8 + mix(s, (suikin(.8, 1108.7, 9262 + k, .28, .35), .02, 1), (suikin(.8, 1567.98, 9264 + k, .2, .2), .05, 1)), 1.3, .22, 200)


@sound('yasha.ken.hashiru', ja='墨の筋が、紙を這ってくる！', en='A line of ink races across the paper!', vol=1.1, dist=52)
def _(k):
    s = 1.8
    x = fude(s, 9270, 200, 2600, .5, .7, 1.1)
    une = .55 + .45 * np.sin(2 * np.pi * 2.9 * T(s))
    return ma(x * une * 1.3 + bp(noise(s, 9271, .9), 50, 260) * swell(s, .5, 1.5, 1.5) * 1.1 + mix(s, (shibuki_(1.2, 9272, 9, 600), .2, .4)), 1.2, .2, 50)


# ---------------------------------------------------------------- 七つの字

@sound('yasha.ken.ji.omoi', ja='「重」が効く！', en='"HEAVY" takes hold!', vol=1.1, dist=40)
def _(k):
    s = 1.8
    return ma(mix(s, (thump(1.4, 96, 34, .07, .34, 2.2), 0, 1.3), (modes(1.5, [65.4, 98, 131, 196], [.5, .32, .2, .12], [1, .6, .4, .2], 9300), 0, .7), (sine(glide(1.2, 300, 70, .5)) * hit(1.2, .01, .3), 0, .4), (suikin(1.2, 293.66, 9301, .4, .35), .02, 1)), 1.8, .24, 34)


@sound('yasha.ken.ji.suberu', ja='「滑」が効く', en='"SLIP" takes hold', vol=1, dist=36)
def _(k):
    s = 1.6
    kira = mix(s, *[(suikin(.8, f, 9310 + i, .22, .4), .05 * i, 1 - .1 * i) for i, f in enumerate((1174.7, 1396.9, 1760, 2349.3, 2793.8))])
    return ma(kira + tvf(noise(s, 9317, .1), np.linspace(3200, 7000, n(s)), np.linspace(5200, 11000, n(s)), 18) * swell(s, .25, 1.5, 2) * .35, 2.0, .3, 260)


@sound('yasha.ken.ji.tomaru', ja='「止」が効く！', en='"HALT" takes hold!', vol=1.1, dist=40)
def _(k):
    s = 1.3
    q = wood(.4, 520, 9320, .05) * 1.0 + smack(.4, 9321, 400, 4600, .010) * 1.1 + thump(.4, 180, 90, .01, .05)
    return ma(mix(s, (q, 0, 1), (q, .075, .8), (q, .15, .65), (kane(1)[:n(.4)], 0, .35), (suikin(1.0, 440, 9322, .25, .4), .15, 1)), 1.0, .16, 90)


@sound('yasha.ken.ji.sakasa', ja='「逆」が効く', en='"INVERT" takes hold', vol=1, dist=40)
def _(k):
    # 落ちる音を、逆さに
    s = 1.8
    x = mix(s, (thump(1.0, 160, 50, .05, .22), 0, 1), (suikin(1.2, 587.33, 9330, .5, .8), 0, 1), (whoosh(1.0, 9331, 200, 2600, .5, .6, .3), .0, .8))[::-1]
    return ma(x * env(s, (0, .2), (1.3, 1), (1.72, 1), (s, 0)) + mix(s, (suikin(.9, 1174.7, 9332, .3, .4), .04, 1)) + sine(glide(s, 220, 880, .9)) * swell(s, .6, 1.4, 2) * .12, 1.6, .28, 80)


@sound('yasha.ken.ji.moeru', ja='「燃」がくすぶる', en='"BURN" begins to smoulder', vol=1, dist=36)
def _(k):
    s = 1.8
    hi = bp(noise(s, 9340, .4), 160, 2400) * wobble(s, 11, .8, 9341) * env(s, (0, 0), (.08, .8), (.6, .5), (s, 0))
    return ma(hi + grains(s, 26, 9342, 1500, 7000, (.001, .006), (.2, 1), 5) * env(s, (0, .6), (1.2, .8), (s, 0)) * .7 + mix(s, (suikin(1.0, 698.46, 9343, .3, .35), 0, 1)), 1.0, .16, 90)


@sound('yasha.ken.moeagaru', ja='字が燃え上がる！', en='The word bursts into flame!', vol=1.2, dist=52)
def _(k):
    s = 1.9
    e = env(s, (0, 0), (.03, 1), (.35, .7), (1.2, .25), (s, 0))
    return ma(tvf(noise(s, 9350, .6), 60, 500 + 3400 * e, 14) * e * 1.6 + thump(s, 130, 42, .06, .2, 2.4) * 1.1 + grains(s, 60, 9351, 1400, 8000, (.001, .006), (.2, 1), 5) * e * .7, 1.2, .18, 45)


@sound('yasha.ken.ji.nemuru', ja='「眠」が効く', en='"SLEEP" takes hold', vol=1, dist=36)
def _(k):
    s = 3.0
    r = [(587.33, 0), (440, .32), (349.23, .64), (293.66, 1.0)]
    return ma(mix(s, *[(suikin(1.8, f, 9360 + i, .7, .5), t, .9 - .12 * i) for i, (f, t) in enumerate(r)]) + sine(glide(s, 146.8, 130, 1.5)) * swell(s, .3, 1.2, 1.4) * .22 * (.8 + .2 * np.sin(2 * np.pi * 3.2 * T(s))), 2.6, .4, 110)


@sound('yasha.ken.ji.nashi', ja='「無」', en='"NOTHING"', vol=1, dist=36)
def _(k):
    # 音が吸い込まれて、耳の中だけが残る
    s = 2.2
    x = bp(noise(s, 9370, .3), 200, 3200) * env(s, (0, .8), (.22, 0), (s, 0)) * .6
    return ma(x + sine(T(s) * 0 + 1046.5) * env(s, (0, 0), (.25, .10), (1.0, .06), (s, 0)) + mix(s, (suikin(1.6, 523.25, 9371, .8, .30), .24, 1)), 2.4, .34, 200)


@sound('yasha.ken.kieru', ja='墨になって消える', en='He dissolves into ink', vol=.95, dist=34)
def _(k):
    s = 1.3
    return ma(bp(noise(s, 9380, .6), 140, 1500) * swell(s, .3, 1.4, 1.6) * wobble(s, 9, .7, 9381) * 1.2 + mix(s, (shibuki_(.9, 9382, 8, 480), .1, .45), (suikin(1.0, 349.23, 9383, .35, .3), .25, 1)), 1.6, .28, 70)


# ---------------------------------------------------------------- 紙と世界

@sound('yasha.ken.egaku', ja='山水が、描き起こされる', en='A landscape paints itself into being', vol=1.1, dist=64)
def _(k):
    s = 3.4
    st = mix(s, *[(fude(.8, 9400 + 3 * i, 300 + 40 * i, 2600 + 260 * i, .35, .6, .6), .26 * i, .75) for i in range(9)])
    mizu = mix(s, *[(suikin(1.6, f, 9430 + i, .5, .30), .4 + .34 * i, 1) for i, f in enumerate((293.66, 440, 587.33, 698.46, 880, 1174.7))])
    return ma(st + mizu + bp(noise(s, 9440, .8), 70, 340) * swell(s, .5, 1.3, 1.5) * .6, 2.4, .32, 70)


@sound('yasha.ken.in', ja='落款が押される', en='A seal is pressed', vol=1.1, dist=60)
def _(k):
    s = 1.5
    return ma(mix(s, (thump(1.0, 120, 48, .04, .16, 2.4), 0, 1.2), (smack(.3, 9450, 240, 2000, .018), 0, 1), (wood(.4, 300, 9451, .05), 0, .5), (kane(0)[:n(1.2)], .01, .28)), 1.8, .28, 45)


@sound('yasha.ken.shimiru', ja='墨が、紙を呑みこむ', en='Ink swallows the paper', vol=1.2, dist=64)
def _(k):
    s = 3.2
    e = swell(s, .3, 1.5, 1.6)
    ne = bp(noise(s, 9460, .95), 34, 220) * e * 1.6
    ji = grains(s, 170, 9461, 500, 3600, (.002, .010), (.1, .8), 4) * swell(s, .45, 1.6, 1.6) * .6
    return ma(ne + ji + mix(s, (shizuku_(.8, 120, 9462, 2.6), 0, 1.2), *[(suikin(1.6, f, 9463 + i, .6, .3), .5 + .4 * i, 1) for i, f in enumerate((220, 207.65, 146.83, 138.59))]), 2.6, .34, 34)


@sound('yasha.ken.mekuru', ja='紙がめくれる', en='Paper turns', vol=.9, dist=30, var=2)
def _(k):
    s = .8
    return ma(washi(s, 9470 + 7 * k, .4, 170), 1.0, .18, 150)


@sound('yasha.ken.mekuri', ja='大地が、頁のようにめくれる！', en='The earth turns like a page!', vol=1.3, dist=80)
def _(k):
    s = 3.6
    e = swell(s, .5, 1.6, 1.5)
    big = bp(noise(s, 9480, .9), 40, 380) * e * wobble(s, 5.5, .8, 9481) * 2.0
    hi = paper(s, 9482, 120, 3600) * e * 1.0 + whoosh(s, 9483, 120, 2000, .55, 1.0, .2, 1.6, 1.6)
    kin = mix(s, *[(koto_note(f, 1.4), 1.7 + .055 * i, .22) for i, f in enumerate((293.66, 311.13, 392, 440, 466.16, 587.33, 622.25, 784, 880, 932.33, 1174.7))])
    return ma(big + hi + kin + mix(s, (thump(1.2, 100, 34, .06, .3, 2.2), 2.5, 1.0)), 2.2, .28, 36)


@sound('yasha.ken.kami_ochiru', ja='大きな紙が、降りてくる', en='A vast sheet of paper descends', vol=1, dist=56)
def _(k):
    s = 1.4
    return ma(washi(s, 9490, .6, 80) * .9 + whoosh(s, 9491, 80, 700, .7, 1.2, .15, 1.6, 3) * 1.1, 1.4, .22, 60)


@sound('yasha.ken.utsusu', ja='紙が伏せられ、墨を写し取る！', en='The sheet slaps down and takes the ink!', vol=1.2, dist=60, var=2)
def _(k):
    s = 1.7
    return ma(mix(s, (smack(.4, 9500 + k, 160, 2600, .03), 0, 1.4), (thump(1.0, 110, 40, .05, .2, 2.4), 0, 1.3), (washi(1.1, 9502 + k, .35, 150), .22, .9), (shibuki_(.7, 9504 + k, 8, 380), .02, .4)), 1.6, .24, 42)


@sound('yasha.ken.mizu', ja='地が、水面に変わる', en='The ground becomes water', vol=1.1, dist=56)
def _(k):
    s = 3.0
    nami = bp(noise(s, 9510, .7), 120, 1300) * swell(s, .3, 1.3, 1.5) * wobble(s, 2.6, .6, 9511)
    return ma(nami + mix(s, (shizuku_(.9, 150, 9512, 2.2), .02, 1), *[(suikin(1.6, f, 9513 + i, .6, .34), .3 + .33 * i, 1) for i, f in enumerate((440, 587.33, 698.46, 880, 698.46))]), 2.6, .36, 70)


@sound('yasha.ken.yama', ja='山が、描かれたまま立ち上がる！', en='A painted mountain heaves up!', vol=1.2, dist=60, var=2)
def _(k):
    s = 1.9
    e = env(s, (0, 0), (.05, 1), (.5, .55), (s, 0))
    ishi = bp(noise(s, 9520 + k, .9), 50, 700) * e * wobble(s, 19, .8, 9522 + k) * 1.7
    return ma(ishi + thump(s, 120, 38, .06, .24, 2.4) * 1.2 + mix(s, *[(wood(.3, 170 * q, 9524 + i + 9 * k, .05), .1 + .09 * i, .5) for i, q in enumerate((1, 1.4, .8, 1.7, 1.2, .9))]), 1.4, .2, 38)


@sound('yasha.ken.ichimonji', ja='横一文字が、世界を断つ！', en='One horizontal stroke severs the world!', vol=1.3, dist=80)
def _(k):
    s = 2.4
    w = whoosh(s, 9530, 70, 2600, .18, 1.5, .3, 2.6, 1.5) * 1.6 + fude(s, 9531, 160, 4200, .16, 1.0, 1.2)
    return ma(w + mix(s, (odaiko(0)[:n(1.6)], .02, .9), (sine(glide(1.4, 1400, 220, .5)) * hit(1.4, .003, .3), .02, .12)), 2.2, .28, 40)


@sound('yasha.ken.tatsu', ja='岩が断たれる', en='Rock is cut clean through', vol=1.1, dist=48, var=2)
def _(k):
    s = 1.2
    return ma(mix(s, (whoosh(.22, 9540 + k, 1500, 8000, .3, .1, .9, 2.4, 2.4), 0, .8), (smack(.3, 9542 + k, 900, 6000, .010), .05, 1), (bp(noise(.9, 9544 + k, .7), 90, 900) * swell(.9, .6, 1.6, 1.6) * wobble(.9, 23, .9, 9546 + k), .15, 1.1)), 1.2, .2, 70)


@sound('yasha.ken.kuzureru', ja='断たれた頂が、崩れ落ちる', en='The severed peak comes down', vol=1.2, dist=52)
def _(k):
    s = 1.9
    r = rng(9550)
    stones = mix(s, *[(wood(.3, float(r.uniform(110, 320)), 9551 + i, .05) + thump(.3, 120, 60, .02, .05) * .7, float(r.uniform(0, .9)), float(r.uniform(.3, .9))) for i in range(12)])
    return ma(stones + thump(s, 100, 34, .06, .28, 2.4) * 1.3 + bp(noise(s, 9570, .8), 60, 1200) * hit(s, .01, .35) * 1.1, 1.4, .2, 36)


@sound('yasha.ken.taihitsu', ja='天の大筆が、地を走る！', en='The brush of heaven drags across the earth!', vol=1.2, dist=80, var=3)
def _(k):
    s = 1.2
    return ma(fude(s, 9580 + 4 * k, 110, 1900 + 200 * k, .32, .8, 1.8) * 1.5 + bp(noise(s, 9581 + 4 * k, .95), 34, 190) * swell(s, .35, 1.6, 1.6) * 1.6, 1.6, .24, 34)


# ---------------------------------------------------------------- 金泥

@sound('yasha.ken.kin', ja='金の字が灯る', en='A golden word lights', vol=1, dist=52, var=2)
def _(k):
    s = 1.5
    f = (587.33, 698.46)[k]
    return ma(mix(s, (fude(.45, 9600 + k, 900, 5200, .4, .5, .1), 0, .5), (bell(f, 1.4, 9602 + k, .4), .02, .55), (bell(f * 1.5, 1.2, 9604 + k, .3), .05, .3), (bell(f * 2, 1.1, 9606 + k, .24), .08, .22)), 2.0, .3, 240)


@sound('yasha.ken.kin_tatsu', ja='書かれたとおりに、断たれる！', en='It is cut as it is written!', vol=1.2, dist=64, var=2)
def _(k):
    s = 1.3
    return ma(mix(s, (whoosh(.4, 9610 + k, 500, 7000, .2, .4, .7, 2.6, 2.0), 0, 1.3), (metal(1.0, 740 - 50 * k, 9612 + k, .3, 1.0), .03, .5), (thump(.6, 160, 56, .03, .12, 2.4), .02, 1), (bell(1174.7, 1.0, 9614 + k, .25), .02, .25)), 1.5, .24, 80)


@sound('yasha.ken.kin_chiru', ja='金の字が、粉になって降る', en='Golden words fall as dust', vol=1, dist=56)
def _(k):
    s = 3.2
    r = rng(9620)
    F = (1174.7, 1244.5, 1568, 1760, 1864.7, 2349.3, 2489, 3136)
    return ma(mix(s, *[(bell(F[int(r.integers(0, 8))], .9, 9621 + i, .2), 2.4 * (i / 30) ** 1.2, float(r.uniform(.08, .26))) for i in range(30)]) + grains(s, 60, 9660, 4000, 11000, (.001, .008), (.05, .4), 6) * swell(s, .35, 1.3, 1.5) * .3, 2.6, .36, 300)


# ---------------------------------------------------------------- 最後の一行

@sound('yasha.ken.maru', ja='朱の丸が付く', en='A red circle: correct', vol=1.1, dist=40, var=2)
def _(k):
    s = 1.3
    return ma(mix(s, (fude(.5, 9700 + k, 800, 4800, .4, .7, .2), 0, .8), (koto_note(587.33, 1.0), .12, .5), (koto_note(880, 1.0), .19, .45), (suikin(1.0, 1174.7, 9702 + k, .35, .3), .19, 1)), 1.6, .24, 200)


@sound('yasha.ken.shippe', ja='墨のしっぺが飛ぶ！', en='An inky rap on the forehead!', vol=1.1, dist=34)
def _(k):
    s = .8
    return ma(mix(s, (whoosh(.22, 9710, 500, 4600, .5, .3, .6, 2.4, 2.4), 0, .9), (smack(.3, 9711, 500, 3600, .010), .19, 1.4), (thump(.3, 210, 110, .01, .04), .19, 1), (shibuki_(.4, 9712, 6, 800), .22, .4)), .9, .15, 110)


@sound('yasha.ken.hanamaru', ja='花丸が咲く', en='A flower of red ink blooms', vol=1.2, dist=60)
def _(k):
    s = 3.2
    F = (293.66, 440, 466.16, 587.33, 784, 880, 932.33, 1174.7, 1568, 1760)
    return ma(mix(s, (fude(1.4, 9720, 600, 4800, .5, .7, .3), 0, .8), *[(koto_note(f, 1.6), .10 + .115 * i, .42) for i, f in enumerate(F)], (suikin(1.8, 1174.7, 9721, .7, .4), 1.3, 1), (suikin(1.8, 1760, 9722, .6, .3), 1.42, 1), (kane(0)[:n(1.2)], 1.3, .25)), 2.4, .32, 160)
