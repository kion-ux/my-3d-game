"""口寄せ・大蝦蟇。素材は「喉の鳴り（湿った弁が一つずつ開く粒）」と「雨」。同じ声の作りで、大蝦蟇は低く遅く、雨蛙は高く速い"""
from band import odaiko
from dsp import *
from nksound import sound
from parts import *
from doton import rumble
from suiton import bubbles, slap
from yasha_shino import rain, water


def nodo(s, rate, f, seed, tau=.010, naka=2.35, ue=5.1, sizumi=.0, iki=.12):
    """喉の弁の粒。rate=一秒の粒数(始め,終わり) f=響きの高さ(始め,終わり)"""
    r = np.random.default_rng(seed)
    y = np.zeros(int((s + .3) * SR))
    t = .006
    while t < s:
        u = t / s
        q = rate[0] + (rate[1] - rate[0]) * u
        h = (f[0] + (f[1] - f[0]) * u) * r.uniform(.97, 1.03)
        L = min(.12, tau * 7)
        x = T(L)
        g = np.sin(2 * np.pi * h * x * (1 - sizumi * x / L)) * np.exp(-x / tau) + .42 * np.sin(2 * np.pi * h * naka * x + 1) * np.exp(-x / (tau * .55)) + .16 * np.sin(2 * np.pi * h * ue * x) * np.exp(-x / (tau * .3))
        g += iki * bp(noise(L, int(r.integers(1 << 30))), h * 1.4, h * 7) * np.exp(-x / (tau * .5))
        i = int(t * SR)
        y[i:i + len(g)] += g * r.uniform(.82, 1.0) * np.minimum(1, x / .0006)
        t += r.uniform(.9, 1.1) / q
    return y[:len(T(s))]


def amagaeru(seed, f=2350, s=.13):
    """雨蛙の一声「クヮ」"""
    y = nodo(s, (62, 78), (f * .92, f * 1.06), seed, .0055, 1.52, 2.6, iki=.05)
    return y * env(s, (0, 0), (.02, .7), (.07, 1), (s * .85, .8), (s, 0))


def geroo(s, seed, f=(215, 168), rate=(30, 22)):
    """大蝦蟇の声。腹に響く低い粒と、胸の唸り"""
    y = nodo(s, rate, f, seed, .020, 2.7, 6.2, .06, .16)
    mune = np.sin(2 * np.pi * np.cumsum(np.interp(T(s), (0, s), (f[0] * .36, f[1] * .33))) / SR) * .55
    return (y + mune * np.minimum(1, np.abs(y) * 2 + .35)) * env(s, (0, 0), (.05, .8), (s * .35, 1), (s * .8, .7), (s, 0))


@sound('kuchiyose.ohgama.ame', ja='小雨が蓮の葉を打つ', en='Light rain patters on a lotus leaf', vol=.8, dist=28, loop=True)
def _(k):
    s = 7.0
    r = np.random.default_rng(12601)
    # 葉を打つ粒は、太鼓の皮のように少し鳴る
    ha = mix(s, *[(np.sin(2 * np.pi * r.uniform(260, 620) * T(.07)) * np.exp(-T(.07) / r.uniform(.006, .016)) + .5 * bp(noise(.07, 12610 + i), 900, 4200) * np.exp(-T(.07) / .006), float(r.uniform(0, s - .1)), float(r.uniform(.12, .5))) for i in range(90)])
    sita = mix(s, *[(drop(.16, 1200 * r.uniform(.7, 1.6), 620 * r.uniform(.8, 1.5), 0, r.uniform(.02, .05), 12720 + i), float(r.uniform(0, s - .2)), float(r.uniform(.10, .30))) for i in range(26)])
    return loop(rain(s, 12602, .5) * .55 + ha * .55 + sita, .5)


@sound('kuchiyose.ohgama.sizuku', ja='大きな雫が弾ける', en='A fat droplet bursts', dist=28, var=4)
def _(k):
    s = .8
    r = np.random.default_rng(12800 + k)
    return reverb(mix(s, (drop(.22, r.uniform(620, 900), r.uniform(300, 420), 0, .05, 12801 + k), 0, .9), (slap(.4, 12810 + k, .5, .8), 0, .7), (water(.5, 12820 + k, 1300, 700, 5, .22), .04, .45)), .8, .20)


@sound('kuchiyose.ohgama.otiru', ja='雲の上から、大きなものが落ちてくる', en='Something huge drops from the clouds', dist=96)
def _(k):
    s = 1.5
    t = T(1.12)
    kaze = tvf(noise(1.12, 12830, .4), 90 + 60 * t, 500 + 2600 * (t / 1.12) ** 2.2, slope=16, res=6) * (t / 1.12) ** 1.5
    kasa = bp(noise(1.12, 12831), 500, 2600) * (.5 + .5 * np.sin(2 * np.pi * np.cumsum(14 + 22 * t) / SR)) * (t / 1.12) ** 1.8      # 裏返った傘がばたつく
    fue = np.sin(2 * np.pi * np.cumsum(1050 - 640 * (t / 1.12) ** 1.4) / SR) * (t / 1.12) * .12
    y = (kaze * 1.3 + kasa * .55 + fue) * env(1.12, (0, 0), (.95, 1), (1.09, 1), (1.12, 0))
    return reverb(mix(s, (y, 0, 1)), 1.0, .16)


@sound('kuchiyose.ohgama.tyakuti', ja='地響きとともに、泥水が王冠になって立つ', en='It lands; muddy water leaps up in a crown', dist=128)
def _(k):
    s = 4.0
    pon = mix(.7, (whoosh(.12, 12850, 300, 2600, .04, .6, .8), 0, .9), (thump(.4, 320, 170, .012, .06), .07, .9), (bp(noise(.3, 12851), 500, 3200) * np.exp(-T(.3) / .035), .07, .7))      # 傘が ぽんと戻る
    return reverb(drive(mix(s, (thump(2.2, 118, 26, .05, .46), 0, 2.1), (thump(.9, 74, 40, .03, .2), .03, 1.1), (slap(1.4, 12841, 2.6, 1.1), 0, 1.6), (slap(1.2, 12842, 1.8, .9), .05, 1.0), (water(2.0, 12843, 1000, 480, 26, 1.5), .22, .55), (rumble(1.8, 12844, 30, 130) * env(1.8, (0, 0), (.03, 1), (1.8, 0)), 0, .9), (bubbles(1.8, 46, 12845) * env(1.8, (0, 0), (.3, 1), (1.8, 0)), .3, .35), (pon, .34, .75)), 1.6), 2.0, .24)


@sound('kuchiyose.ohgama.hiraku', ja='蓮がぽんとひらく', en='A lotus pops open', dist=20, var=3)
def _(k):
    s = .7
    f = (392, 466, 523)[k]
    return reverb(mix(s, (drop(.14, f * 1.6, f * 2.4, 0, .04, 12860 + k), 0, .55), (thump(.12, f * 1.1, f * .8, .006, .024), .02, .7), (koto(f * 2, .6, 12863 + k), .03, .30), (bp(noise(.12, 12866 + k), 1200, 5200) * np.exp(-T(.12) / .02), .02, .25)), .9, .26)


@sound('kuchiyose.ohgama.geko', ja='大蝦蟇が低く一声鳴く', en='The great toad croaks, low and long', dist=112)
def _(k):
    s = 3.0
    return reverb(drive(mix(s, (geroo(.30, 12870, (190, 232), (34, 30)), 0, .8), (geroo(.86, 12871, (228, 158), (31, 19)), .34, 1.5), (rumble(1.2, 12872, 34, 110) * env(1.2, (0, 0), (.12, 1), (1.2, 0)), .3, .5)), 1.5), 1.8, .26)


@sound('kuchiyose.ohgama.kero', ja='雨蛙が鳴く', en='A tree frog chirps', dist=24, var=3)
def _(k):
    s = .9
    f = (2250, 2520, 2040)[k]
    return reverb(mix(s, *[(amagaeru(12880 + 10 * k + i, f), .17 * i, 1 - .1 * i) for i in range(2 + k % 2)]), .8, .2)


def dododon(seed, f0, f1, s, v):
    """喉袋の太鼓。張った皮の頭と、水を含んだ胴"""
    t = T(s)
    dou = np.sin(2 * np.pi * np.cumsum(f1 + (f0 - f1) * np.exp(-t / .045)) / SR) * np.exp(-t / (s * .26))
    kawa = modes(s, [f1 * 2.3, f1 * 3.6, f1 * 5.3], [.10, .06, .03], [.5, .3, .18], seed)
    return (dou * 1.5 + 1.7 * kawa + .8 * np.sin(2 * np.pi * f1 * 3 * t) * np.exp(-t / .09) + bp(noise(s, seed + 1), 180, 1700) * np.exp(-t / .014) * .8 + bubbles(s, 26, seed + 2, 200, 700) * np.exp(-t / .16) * .4) * v


@sound('kuchiyose.ohgama.taiko', ja='喉袋が太鼓のように鳴る', en='The throat sac booms like a drum', dist=80, var=2)
def _(k):
    s = 1.8
    return reverb(drive(mix(s, (dododon(12900 + 5 * k, 190, 92, 1.0, 1.2), 0, 1.0), (slap(.4, 12903 + k, .8, .6), .01, .5)), 2.4), 1.3, .22)


@sound('kuchiyose.ohgama.taiko_oo', ja='膨らみきった喉が、雨粒ごと吹き払う', en='A full-throated boom blows the very rain away', dist=128)
def _(k):
    s = 3.6
    ame = tvf(noise(1.3, 12915, .1), 1200, 8200 - 5200 * T(1.3) / 1.3) * env(1.3, (0, 0), (.04, 1), (.35, .45), (1.3, 0))
    return reverb(drive(mix(s, (dododon(12910, 168, 54, 2.0, 1.7), 0, 1.0), (odaiko(0), .0, .8), (geroo(.42, 12911, (182, 128), (40, 26)), .01, .55), (ame, .03, .7), (rumble(1.6, 12912, 30, 120) * env(1.6, (0, 0), (.04, 1), (1.6, 0)), .02, .7)), 2.4), 2.0, .26)


@sound('kuchiyose.ohgama.sita', ja='舌が鞭のように伸びる', en='A tongue lashes out', dist=56)
def _(k):
    s = .9
    t = T(.26)
    nobi = np.sin(2 * np.pi * np.cumsum(180 + 900 * (t / .26) ** 1.6) / SR) * env(.26, (0, 0), (.02, .8), (.18, 1), (.26, 0))
    return reverb(mix(s, (slap(.3, 12920, .5, .9), 0, .9), (nobi, .01, .45), (whoosh(.26, 12921, 260, 3400, .16, .7, .8), 0, 1.0), (bubbles(.3, 90, 12922, 300, 1200), 0, .4)), .7, .16)


@sound('kuchiyose.ohgama.maku', ja='舌がべたりと巻きつく', en='The tongue sticks and wraps tight', dist=48)
def _(k):
    s = 1.1
    t = T(.5)
    siburu = bp(noise(.5, 12930), 260, 1500) * (np.sin(2 * np.pi * np.cumsum(38 - 30 * t / .5) / SR) > .1) * env(.5, (0, 0), (.04, 1), (.5, 0))
    return reverb(drive(mix(s, (slap(.4, 12931, 1.0, 1.0), 0, 1.4), (thump(.3, 170, 80, .02, .07), 0, 1.0), (siburu, .06, .6), (bubbles(.6, 60, 12932, 240, 900), .04, .5)), 1.4), .8, .16)


@sound('kuchiyose.ohgama.nageru', ja='首のひと振りで投げ飛ばす', en='Flung away with a toss of the head', dist=56)
def _(k):
    s = 1.4
    return reverb(drive(mix(s, (geroo(.24, 12940, (240, 196), (44, 36)), 0, .7), (whoosh(.5, 12941, 140, 2400, .14, .9, .7), .03, 1.4), (slap(.3, 12942, .5, .8), .02, .5), (water(.7, 12943, 1200, 600, 9, .5), .12, .4)), 1.3), .9, .18)


@sound('kuchiyose.ohgama.tobu', ja='大蝦蟇が地を蹴って跳ぶ', en='The toad launches itself skyward', dist=80)
def _(k):
    s = 2.0
    return reverb(drive(mix(s, (thump(.8, 110, 44, .03, .16), 0, 1.6), (slap(.9, 12950, 1.6, 1.0), 0, 1.2), (whoosh(.9, 12951, 90, 1500, .22, .9, .7), .02, 1.2), (geroo(.18, 12952, (200, 250), (46, 50)), .0, .5), (water(1.0, 12953, 1000, 520, 12, .7), .15, .4)), 1.4), 1.3, .2)


@sound('kuchiyose.ohgama.kasa', ja='傘が回り、雫が渦を巻いて散る', en='The lotus umbrella whirls, slinging droplets', dist=64)
def _(k):
    s = 2.4
    t = T(1.9)
    k_ = np.clip((t - .1) / 1.7, 0, 1)
    hz = 1.0 + 9 * np.sin(np.pi * k_) ** 1.2                                     # 回りの速さ
    huu = .5 + .5 * np.sin(2 * np.pi * np.cumsum(hz * 2) / SR)
    kaze = tvf(noise(1.9, 12960, .2), 220, 700 + 2600 * np.sin(np.pi * k_), slope=14, res=5) * (.35 + .65 * huu) * np.sin(np.pi * k_) ** .7
    sz = tvf(noise(1.9, 12961, .05), 2600, 9000) * (.3 + .7 * huu) * np.sin(np.pi * k_) ** 1.4
    return reverb(mix(s, (kaze, 0, 1.3), (sz, 0, .5), (water(1.6, 12962, 1400, 760, 26, 1.3), .25, .4), (bubbles(1.6, 40, 12963) * env(1.6, (0, 0), (.4, 1), (1.6, 0)), .2, .25)), 1.0, .2)


@sound('kuchiyose.ohgama.gassyou', ja='三匹の雨蛙が輪唱し、大蝦蟇が低く合わせる', en='Three tree frogs sing a round over a deep hum', dist=48)
def _(k):
    s = 5.4
    p = []
    # 一匹目 1.0 拍ごとに三声ずつ、二匹目・三匹目が二拍・四拍おくれて追う。高さは三つの音で重なる
    for no, (f, t0) in enumerate(((2093, 0.0), (2349, .4), (2637, .8))):
        for r_ in range(3):
            for j, v in enumerate((1, .85, .95)):
                p.append((amagaeru(13000 + 40 * no + 9 * r_ + j, f * (1 if j != 1 else .94), .115), t0 + 1.2 * r_ + .14 * j, .62 * v))
    for i in range(6):
        p.append((geroo(.42, 13200 + i, (112, 100), (26, 24)) * .8, .30 + .6 * i, .42))
        p.append((koto((523.3, 587.3, 659.3, 784, 659.3, 587.3)[i], 1.4, 13220 + i), .05 + .6 * i, .16))
    for i in range(10):
        p.append((drop(.2, 1400 + 120 * (i % 4), 760, 0, .05, 13240 + i), .2 + .39 * i, .16))
    return reverb(mix(s, *p), 1.6, .30)


@sound('kuchiyose.ohgama.kaeru', ja='一礼して、雨ごと空へ昇っていく', en='It bows, then leaps skyward and takes the rain with it', dist=112)
def _(k):
    s = 7.0
    t = T(2.0)
    nobo = tvf(noise(2.0, 13305, .1), 400 + 900 * t / 2, 2200 + 5200 * t / 2, slope=14, res=4) * env(2.0, (0, 0), (.25, 1), (1.1, .5), (2.0, 0))
    ten = mix(1.8, *[(drop(.16, 700 + 95 * i, 1150 + 150 * i, 0, .04, 13310 + i), .09 * i, .35 - .012 * i) for i in range(17)])
    niji = [(koto(f, 2.4, 13340 + i), 2.95 + .13 * i, .24) for i, f in enumerate((523.3, 587.3, 659.3, 784, 880, 1046.5, 1174.7))]
    return reverb(drive(mix(s, (geroo(.5, 13300, (150, 128), (24, 20)), .12, .6), (thump(1.0, 112, 40, .03, .2), 1.2, 1.7), (slap(1.2, 13301, 1.9, 1.0), 1.2, 1.3), (whoosh(1.3, 13302, 90, 2400, .3, 1.0, .7), 1.2, 1.1), (nobo, 1.3, .8), (ten, 1.35, .5), (water(1.6, 13303, 1100, 560, 18, 1.2), 1.4, .4), *niji, (bell(1046.5, 3.0, 13350, 2.4), 3.9, .12)), 1.2), 2.2, .28)


@sound('kuchiyose.ohgama.asi', ja='ぺたりと湿った足音', en='A wet, slapping footfall', dist=20, var=4)
def _(k):
    s = .55
    return reverb(mix(s, (slap(.28, 13400 + 5 * k, .6, .55), 0, .8), (thump(.16, 120 + 10 * k, 62, .012, .04), 0, .8), (bubbles(.3, 50, 13402 + 5 * k, 260, 900), .03, .35)), .5, .12)
