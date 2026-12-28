"""玉緒。火薬・紙・竹・縄・祭りの木の音だけで組む。金物は鉦と鈴だけで、刃の音は持たない。
約束: 花火は「乾いた破裂 → 胸を押す低音 → 山びこ」。近くで割れる玉は種ごとに尾の音が違い、耳だけで聞き分けられる。
声は笑い・息・小さな悲鳴だけで、言葉は無い。最後の線香花火では、ほかの音がぜんぶ消える"""
from dsp import *
from katon import crackle, tama_pan
from nksound import sound
from parts import *


def yozora(x, sec=1.8, wet=.24, lo=120, hi=4600):
    """夜の広い河原の響き"""
    return reverb(x, sec, wet, lo=lo, hi=hi, pre=.03)


def chikaku(x, sec=.9, wet=.14):
    return reverb(x, sec, wet, lo=160, hi=6500, pre=.010)


def parapara(s, seed, rate=240, tau=.6, at=.08):
    """先割れ。細かい星が、ぱらぱらと弾けつづける"""
    t = T(s)
    r = np.where(t < at, 0, rate * np.exp(-(t - at) / tau))
    return grains(s, r, seed, 1700, 7600, (.0008, .005), (.15, 1), 5) + grains(s, r * .4, seed + 1, 420, 1500, (.003, .012), (.2, .8)) * 1.1


def shuu(s, seed, lo=500, hi=6000, peak=.2, up=1.0, down=1.4):
    """火薬が噴く。ざらついた、白い息"""
    e = swell(s, peak, up, down)
    return tvf(noise(s, seed, .2), lo, 1200 + (hi - 1200) * e, 14) * e * wobble(s, 38, .55, seed + 1) + crackle(s, seed + 2, 130 * e + 4, body=.8) * .7


def fue(s, f0, f1, seed, yure=.012, hz_=18, iki=.35):
    """玉につけた笛。昇りながら、細く震える"""
    t = T(s)
    f = np.interp(t, [0, s], [f0, f1]) * (1 + yure * np.sin(2 * np.pi * hz_ * t))
    return sine(f) * .5 + sine(f * 2.01) * .12 + tvf(noise(s, seed, .2), f * .8, f * 1.9, res=9) * iki


def ha(s, seed, f=560, kuchi=(700, 1250, 2700), iki=.45):
    """「は」。喉の短いひと声。kuchi=口の形（響く所を三つ）"""
    e = env(s, (0, 0), (.018, 1), (s * .45, .62), (s, 0))
    v = saw(glide(s, f * 1.10, f * .90, s * .5), seed=seed) * e
    n_ = noise(s, seed + 1, .2) * env(s, (0, .8), (.03, 1), (s * .6, .25), (s, 0)) * iki
    x = v + n_
    a, b, c = kuchi
    return bp(x, a * .78, a * 1.25) + bp(x, b * .82, b * 1.2) * .7 + bp(x, c * .85, c * 1.2) * .28


def take(s, f, seed, tau=.05):
    """竹を打つ。中が空の、こん、という音"""
    return modes(s, [f, f * 2.76, f * 5.2, f * 1.52], [tau * 1.6, tau, tau * .5, tau * .8], [1, .5, .2, .35], seed) + bp(noise(s, seed + 1), 1200, 6000) * hit(s, .0004, .006) * .7


def tako(s, seed, peak=.4, f=60):
    """大きな紙が風をはらむ。ばん、と張る低音つき"""
    e = swell(s, peak, 1.4, 1.5)
    return tvf(noise(s, seed, .8), 90, 300 + 1900 * e, 14) * e * wobble(s, 16, .7, seed + 1) * 1.5 + paper(s, seed + 2, 140, 3800) * e * .7 + sine(glide(s, f * 1.7, f, .06)) * e * .35


# ---------------------------------------------------------------- 本人

@sound('yasha.tama.warau', ja='玉緒が、からからと笑う', en='Tamao laughs out loud', vol=.85, dist=34, var=2)
def _(k):
    s = 1.7
    P = ((0, 600, 1), (.17, 650, 1), (.33, 640, .95), (.49, 600, .85), (.66, 560, .7), (.85, 520, .5), (1.06, 480, .32)) if k == 0 else ((0, 520, .8), (.22, 660, 1), (.37, 690, 1), (.52, 660, .9), (.67, 610, .7), (.83, 560, .5))
    return yozora(mix(s, *[(ha(.16, 7000 + 20 * k + i, f), t, a) for i, (t, f, a) in enumerate(P)]), 1.1, .16, 250)


@sound('yasha.tama.warau_ko', ja='くすっと笑う', en='A soft giggle', vol=.6, dist=22)
def _(k):
    s = .8
    return chikaku(mix(s, *[(ha(.11, 7050 + i, f, (520, 1500, 2900), .9), t, a) for i, (t, f, a) in enumerate(((0, 560, .8), (.13, 610, .9), (.27, 560, .6), (.42, 520, .35)))]))


@sound('yasha.tama.kya', ja='きゃっ', en='A startled yelp', vol=.9, dist=32)
def _(k):
    s = .55
    x = saw(np.interp(T(s), [0, .06, .22, s], [640, 1040, 900, 620]), seed=7060) * env(s, (0, 0), (.02, 1), (.18, .8), (.36, 0), (s, 0)) + noise(s, 7061, .2) * env(s, (0, .8), (.05, .4), (.3, 0), (s, 0)) * .5
    return chikaku(bp(x, 700, 1200) + bp(x, 1700, 2500) * .7 + bp(x, 2900, 3600) * .25, 1.0, .18)


@sound('yasha.tama.otto', ja='おっとと', en='Whoa, whoa', vol=.8, dist=26)
def _(k):
    s = 1.0
    return chikaku(mix(s, (ha(.15, 7070, 470, (480, 900, 2500)), 0, .9), (ha(.10, 7072, 520, (480, 900, 2500)), .22, .8), (ha(.14, 7074, 560, (480, 900, 2500)), .36, .7), (tako(.8, 7076, .4) * .6, .05, .8)))


@sound('yasha.tama.mo', ja='もう、とむくれる', en='A huffy sigh', vol=.7, dist=24)
def _(k):
    s = .7
    x = saw(np.interp(T(s), [0, .1, .4, s], [430, 520, 430, 340]), seed=7080) * env(s, (0, 0), (.06, .9), (.3, .7), (.5, 0), (s, 0)) + noise(s, 7081, .3) * env(s, (0, 0), (.3, .2), (.48, .7), (s, 0)) * .5
    return chikaku(bp(x, 360, 640) + bp(x, 850, 1200) * .4)


@sound('yasha.tama.fun', ja='ふんっ、と力を込める', en='A grunt of effort', vol=.8, dist=26)
def _(k):
    s = .42
    x = saw(glide(s, 480, 360, .08), seed=7090) * hit(s, .008, .10) + noise(s, 7091, .3) * hit(s, .004, .07) * .9
    return chikaku(bp(x, 330, 620) + bp(x, 1100, 1700) * .4)


@sound('yasha.tama.iki', ja='肩で息をつく', en='Catching her breath', vol=.6, dist=18, var=2)
def _(k):
    s = .95
    return bp(noise(s, 7100 + k, .3), 500, 2600) * env(s, (0, 0), (.18, .7), (.36, .1), (.44, 0), (.52, .9), (s, 0)) + bp(noise(s, 7104 + k, .5), 260, 900) * env(s, (0, 0), (.5, 0), (.58, .6), (s, 0)) * .7


@sound('yasha.tama.fu', ja='火縄を、ふっと吹く', en='She blows on the match cord', vol=.65, dist=18)
def _(k):
    s = .6
    return tvf(noise(s, 7110, .15), 700, 700 + 3800 * swell(s, .3, 1, 2)) * swell(s, .28, 1, 2.2) + crackle(s, 7111, np.interp(T(s), [0, .15, .5, s], [0, 70, 20, 0])) * .5


@sound('yasha.tama.suru', ja='衣が鳴る', en='Cloth rustles', vol=.45, dist=14, var=2)
def _(k):
    s = .42
    return bp(noise(s, 7120 + k, .4), 500, 4200) * swell(s, .35, 1.2, 1.7) * wobble(s, 24, .7, 7122 + k)


@sound('yasha.tama.suberu', ja='凧が地を滑る', en='The kite skims the ground', vol=.7, dist=24)
def _(k):
    s = .8
    return chikaku(tako(s, 7130, .35) * .9 + bp(noise(s, 7133, .5), 260, 2400) * swell(s, .4, 1, 1.5) * .8)


@sound('yasha.tama.haneru', ja='凧を蹴って跳ぶ', en='She springs off the kite', vol=.85, dist=28, var=2)
def _(k):
    s = .55
    return chikaku(sine(glide(s, 168 + 14 * k, 84, .035)) * hit(s, .001, .09) * 1.4 + take(s, 520 + 40 * k, 7140 + k, .035) * .5 + tako(s, 7142 + k, .25, 70) * .8)


@sound('yasha.tama.tomaru', ja='凧が、ばさりと止まる', en='The kite flares to a stop', vol=1, dist=48)
def _(k):
    s = 1.1
    return yozora(tako(s, 7150, .22, 52) * 1.3 + thump(s, 118, 58, .03, .12) * .8 + mix(s, (take(.3, 610, 7153), .10, .3), (paper(.7, 7154, 160), .25, .5)), 1.2, .16)


@sound('yasha.tama.suwaru', ja='地に、ちょこんと座る', en='She settles on the ground', vol=.6, dist=18)
def _(k):
    s = .7
    return chikaku(thump(s, 105, 62, .03, .06) * .8 + bp(noise(s, 7160, .5), 300, 2600) * swell(s, .3, 1, 2) * .7)


@sound('yasha.tama.shirimochi', ja='尻もちをつく', en='She lands on her backside', vol=1, dist=36)
def _(k):
    s = 1.2
    return chikaku(thump(s, 132, 50, .035, .15, 2.2) * 1.3 + mix(s, (take(.4, 470, 7170), .015, .7), (take(.4, 620, 7171), .06, .5), (take(.4, 380, 7172), .13, .4), (paper(.8, 7173, 200, 3400), .02, .9), (bell(1980, .8, 7174, .2), .09, .08)), 1.0, .16)


# ---------------------------------------------------------------- 祭りの道具

@sound('yasha.tama.hyoushigi', ja='拍子木', en='Wooden clappers', vol=.9, dist=48, var=2)
def _(k):
    s = .9
    return yozora(drive(wood(s, 1240 + 60 * k, 7200 + k, .07) + wood(s, 1560 + 40 * k, 7203 + k, .05) * .6 + sine(glide(s, 680, 580, .01)) * hit(s, .0006, .04) * .5, 1.3), 1.3, .24)


@sound('yasha.tama.tomoru', ja='提灯に、次々と灯が入る', en='Lanterns light up one after another', vol=.9, dist=72)
def _(k):
    s = 4.6
    P = []
    for i in range(18):
        at = .12 + 4.0 * (i / 18) ** .92
        P.append((bp(noise(.35, 7220 + i, .5), 260, 2200) * swell(.35, .2, .8, 2) * .8 + sine(glide(.35, 300, 520, .05)) * hit(.35, .01, .06) * .25, at, .8))
        if i % 3 == 0:
            P.append((bell((1175, 1318, 1568, 1760, 2093, 2349)[i // 3], 1.2, 7250 + i, .35), at + .03, .13))
    return yozora(mix(s, *P), 1.6, .26)


@sound('yasha.tama.unari', ja='凧の弓が、ぶうんと唸る', en='The bow on the kite hums', vol=.9, dist=80)
def _(k):
    s = 2.6
    t = T(s)
    f = np.interp(t, [0, .9, 1.5, s], [92, 132, 120, 88]) * (1 + .010 * np.sin(2 * np.pi * 5.5 * t))
    e = swell(s, .42, 1.5, 1.5)
    x = drive(saw(f, seed=7270) * (.7 + .3 * np.sin(2 * np.pi * 27 * t)), 1.6)
    return yozora((bp(x, 90, 420) * 1.3 + bp(x, 700, 1300) * .35) * e + tvf(noise(s, 7271, .7), 160, 400 + 1500 * e) * e * .8, 1.6, .2)


@sound('yasha.tama.haru', ja='新しい紙を張る', en='Fresh paper is pasted on', vol=.8, dist=26, var=2)
def _(k):
    s = .5
    return chikaku(paper(s, 7280 + k, 220, 5200) * .9 + mix(s, (smack(.2, 7284 + k, 300, 2600, .02) + thump(.2, 190, 110, .012, .04) * .7, .20, 1)))


@sound('yasha.tama.furu', ja='手筒を振り回す', en='The hand cannon sweeps past', vol=.95, dist=30, var=3)
def _(k):
    s = .5
    return chikaku(whoosh(s, 7300 + k, 150, 1300 + 140 * k, .42, 1.1, .12) * 1.25 + crackle(s, 7304 + k, np.interp(T(s), [0, .15, .3, s], [0, 60, 40, 0])) * .5, .8, .12)


@sound('yasha.tama.furu_omo', ja='手筒を振り下ろす', en='The hand cannon swings down hard', vol=1, dist=36, var=2)
def _(k):
    s = .75
    return chikaku(whoosh(s, 7310 + k, 110, 1150, .46, 1.4, .12, 2.6, 2.2) * 1.4 + crackle(s, 7314 + k, np.interp(T(s), [0, .25, .45, s], [0, 90, 40, 0])) * .55)


@sound('yasha.tama.tsuki', ja='手筒で突く', en='The hand cannon thrusts', vol=.95, dist=30)
def _(k):
    s = .42
    return chikaku(whoosh(s, 7320, 220, 2000, .34, .9, .2, 1.6, 2.4) * 1.2 + take(s, 330, 7323, .04) * .3)


@sound('yasha.tama.keri', ja='回し蹴り', en='A spinning kick', vol=.85, dist=26, var=2)
def _(k):
    s = .36
    return chikaku(whoosh(s, 7330 + k, 300, 2300 + 200 * k, .4, .6, .3) + bp(noise(s, 7333 + k, .4), 600, 4000) * swell(s, .5, 1, 2) * .25)


@sound('yasha.tama.nageru', ja='玉を放る', en='A shell is tossed', vol=.8, dist=30, var=2)
def _(k):
    s = .5
    return chikaku(whoosh(s, 7340 + k, 320, 1900, .3, .5, .25) * .9 + crackle(s, 7343 + k, np.interp(T(s), [0, .1, s], [20, 90, 50])) * .5)


@sound('yasha.tama.nageru_omo', ja='大玉を放る', en='A great shell is heaved', vol=.95, dist=36)
def _(k):
    s = .9
    return chikaku(whoosh(s, 7350, 110, 900, .4, 1.4, .08) * 1.3 + thump(s, 104, 60, .03, .08) * .7 + crackle(s, 7353, 50) * .35)


@sound('yasha.tama.otosu', ja='凧ごと落ちてくる', en='Kite and all, she drops', vol=1, dist=44)
def _(k):
    s = 1.0
    return yozora(tako(s, 7360, .1, 46) + thump(s, 140, 44, .04, .2, 2.4) * 1.5 + bp(noise(s, 7363, .7), 160, 1800) * hit(s, .003, .16) * 1.1, 1.0, .14)


@sound('yasha.tama.sasu', ja='火矢をつがえる', en='A rocket is slotted in', vol=.6, dist=20)
def _(k):
    s = .3
    return chikaku(take(s, 760, 7370, .02) * .8 + bp(noise(s, 7371, .4), 700, 4000) * swell(s, .3, 1, 2) * .5)


@sound('yasha.tama.utsu', ja='玉を打ち出す', en='A shell is knocked skyward', vol=1, dist=48)
def _(k):
    s = .9
    return yozora(sine(glide(s, 236, 92, .03)) * hit(s, .001, .12) * 1.6 + take(s, 300, 7380, .06) * .8 + bp(noise(s, 7381, .4), 300, 3000) * hit(s, .0006, .04) * 1.3 + shuu(s, 7383, peak=.12) * .4, 1.1, .16)


@sound('yasha.tama.taguru', ja='縄を手繰る', en='Rope is hauled in', vol=.8, dist=40, var=2)
def _(k):
    s = .9
    r = np.interp(T(s), [0, .1, .4, .5, .8, s], [0, 1, .2, 1, .2, 0])
    return chikaku(bp(noise(s, 7390 + k, .5), 280, 2600) * wobble(s, 42, .85, 7392 + k) * r * 1.1 + bp(saw(np.interp(T(s), [0, s], [120, 170]), seed=7394), 300, 1400) * r * .22)


@sound('yasha.tama.yobu', ja='天へ呼びかける', en='She calls to the sky', vol=.9, dist=64)
def _(k):
    s = 2.0
    P = [(ha(.34, 7400, 620, (760, 1300, 2700), .3), .05, .8), (ha(.62, 7402, 720, (700, 1150, 2800), .3), .42, 1)]
    return yozora(mix(s, *P, (whoosh(1.2, 7404, 260, 2000, .4, .8, .3), .3, .7)), 1.9, .3)


# ---------------------------------------------------------------- 玉

@sound('yasha.tama.jiri', ja='導火線が、じりじりと鳴る', en='A fuse sizzles', vol=.9, dist=26)
def _(k):
    s = 1.5
    t = T(s)
    u = t / s
    chi = mix(s, *[(sine(glide(.05, 2300, 1900, .01)) * hit(.05, .0008, .010), float(a), .35) for a in np.cumsum(np.linspace(.17, .05, 14)) if a < s - .06])
    return tvf(noise(s, 7500, .15), 1500 + 900 * u, 5200 + 2400 * u, res=4) * wobble(s, 41, .8, 7501) * (.35 + .65 * u) * env(s, (0, 0), (.03, 1), (s - .03, 1), (s, 0)) + crackle(s, 7502, 60 + 170 * u, 1900, 7000) * .7 + chi


@sound('yasha.tama.wareru', ja='玉が割れて、花が開く', en='A shell bursts into bloom', vol=1, dist=72, var=3)
def _(k):
    s = 2.0
    return yozora(drive(tama_pan(s, 7510 + 20 * k, .30 + .08 * k), 1.5) + parapara(s, 7516 + 20 * k, 260, .38, .10) * .30, 1.6, .18)


@sound('yasha.tama.wareru_ko', ja='小さな玉が爆ぜる', en='A small shell pops', vol=.85, dist=40, var=3)
def _(k):
    s = .8
    return yozora(bp(noise(s, 7580 + k, .3), 500, 4600) * hit(s, .0005, .022) * 2 + sine(glide(s, 260 + 20 * k, 110, .03)) * hit(s, .001, .07) * 1.2 + parapara(s, 7584 + 3 * k, 170, .16, .03) * .4, 1.0, .16)


@sound('yasha.tama.wareru_oo', ja='尺玉が、どおんと割れる', en='A great shell bursts', vol=1, dist=160)
def _(k):
    s = 3.4
    return yozora(drive(tama_pan(s, 7600, 1.0) * 1.1 + thump(s, 92, 34, .07, .42, 1.8) * .9, 1.7) + parapara(s, 7606, 330, .8, .22) * .34, 2.2, .2)


@sound('yasha.tama.hachi', ja='蜂が唸って飛び回る', en='Hornets buzz in every direction', vol=.95, dist=44)
def _(k):
    s = 1.5
    t = T(s)
    y = np.zeros(n(s))
    for i in range(6):
        f = (250 + 46 * i) * (1 + .16 * np.sin(2 * np.pi * (2.1 + .43 * i) * t + i)) * np.interp(t, [0, s], [.86, 1.35])
        y = y + bp(saw(f, seed=7620 + i), 380, 3400) * wobble(s, 9 + i, .8, 7630 + i) * .34
    return chikaku(y * env(s, (0, 0), (.05, 1), (1.15, .85), (1.32, 0), (s, 0)) + shuu(s, 7640, 900, 6500, .3) * .5 + mix(s, *[(bp(noise(.12, 7645 + i), 700, 5000) * hit(.12, .0005, .014) * 1.4, 1.28 + .025 * i, .7) for i in range(5)]), 1.1, .16)


@sound('yasha.tama.kaesu', ja='玉を打ち返す', en='A shell is batted back', vol=1, dist=40, var=2)
def _(k):
    s = .7
    return chikaku(drive(sine(glide(s, 330 + 26 * k, 150, .02)) * hit(s, .0008, .07) * 1.5 + take(s, 520 + 40 * k, 7650 + k, .05) * 1.1 + smack(s, 7653 + k, 700, 5200, .012) * .9, 1.5) + bell(1760 + 160 * k, s, 7656 + k, .16) * .16 + whoosh(s, 7658 + k, 500, 3600, .22, .2, .5) * .4, 1.0, .16)


@sound('yasha.tama.kaesu_oo', ja='大玉を打ち返す', en='A great shell is driven back', vol=1, dist=56, var=2)
def _(k):
    s = 1.1
    return yozora(drive(sine(glide(s, 214 + 12 * k, 74, .035)) * hit(s, .0008, .18) * 1.9 + take(s, 268 + 16 * k, 7670 + k, .09) * 1.1 + smack(s, 7673 + k, 420, 3800, .02) * 1.1, 1.8) + bell(1318 + 120 * k, s, 7676 + k, .3) * .16 + whoosh(s, 7678 + k, 260, 2600, .3, .6, .4) * .5, 1.3, .18)


@sound('yasha.tama.kuguri', ja='無事にくぐり抜ける', en='Safely through the ring', vol=.8, dist=30)
def _(k):
    s = 1.1
    return chikaku(bell(1568, s, 7690, .5) * .7 + mix(s, (bell(2349, .9, 7691, .45), .07, .55), (bell(3136, .8, 7692, .3), .14, .25)), 1.4, .24)


@sound('yasha.tama.shikeru', ja='火が湿気って消える', en='The fuse fizzles out', vol=.8, dist=24)
def _(k):
    s = .95
    return chikaku(tvf(noise(s, 7700, .2), 700, np.interp(T(s), [0, .1, s], [6500, 3400, 900])) * env(s, (0, 0), (.01, 1), (.25, .4), (s, 0), curve=1.5) + mix(s, (drop(.3, 480, 900, tau=.03), .45, .3), (drop(.3, 620, 1100, tau=.03), .62, .2)))


@sound('yasha.tama.noboru', ja='玉が、ひゅるると昇る', en='A shell whistles upward', vol=.85, dist=160, var=2)
def _(k):
    s = 1.35
    x = fue(s, 760 + 90 * k, 1480 + 120 * k, 7710 + k) * env(s, (0, 0), (.08, .8), (.85, .55), (1.12, 0), (s, 0))
    return yozora(x + sine(glide(s, 150, 74, .04)) * hit(s, .001, .10) * .8, 1.8, .28)


@sound('yasha.tama.don', ja='空で花火が開く', en='Fireworks open overhead', vol=.9, dist=220, var=3)
def _(k):
    s = 2.6
    return yozora(drive(lp(tama_pan(s, 7730 + 20 * k, .62 + .1 * k), 3600), 1.4) + parapara(s, 7736 + 20 * k, 210, .55, .18) * .22, 2.4, .28, hi=3600)


@sound('yasha.tama.don_oo', ja='大輪が、夜空いっぱいに開く', en='A vast bloom fills the sky', vol=1, dist=300)
def _(k):
    s = 4.2
    return yozora(drive(lp(tama_pan(s, 7800, 1.15), 3800) * 1.1 + thump(s, 84, 30, .08, .55, 1.7) * .9, 1.6) + parapara(s, 7806, 300, 1.0, .34) * .30, 2.8, .28, hi=3800)


@sound('yasha.tama.parapara', ja='先割れが、ぱらぱらと鳴る', en='Embers crackle across the sky', vol=.8, dist=200, var=2)
def _(k):
    s = 2.2
    return yozora(parapara(s, 7810 + 4 * k, 260, .8, .02) * env(s, (0, .4), (.15, 1), (s, 0)), 2.0, .3, 200, 6000)


# ---------------------------------------------------------------- 凧

@sound('yasha.tama.ito', ja='凧糸が、びいんと鳴る', en='The kite line twangs', vol=1, dist=48)
def _(k):
    s = 1.2
    t = T(s)
    f = 196 * (1 + .05 * np.exp(-t / .06) * np.sin(2 * np.pi * 9 * t))
    x = drive(pluck(196, s, .9965, .8, .2, 7820) * 1.3 + saw(f, seed=7821) * hit(s, .001, .16) * .35, 1.7)
    return yozora(x + smack(s, 7822, 900, 6000, .008) * .8 + bp(noise(s, 7823, .3), 800, 5000) * hit(s, .001, .05) * .6, 1.2, .18)


@sound('yasha.tama.yabure', ja='凧の紙が裂ける', en='The kite tears', vol=1, dist=44, var=2)
def _(k):
    s = .8
    return chikaku(bp(noise(s, 7830 + k, .15), 700, 6200) * wobble(s, 68, .95, 7832 + k) * env(s, (0, 0), (.01, 1), (.30, .7), (.42, 0), (s, 0)) * 1.4 + paper(s, 7834 + k, 220, 5200) * .5 + crackle(s, 7836 + k, 40) * .3 + take(s, 420, 7838 + k, .03) * .3)


@sound('yasha.tama.ochiru', ja='きりもみで墜ちる', en='The kite spins out of the sky', vol=1, dist=64)
def _(k):
    s = 1.25
    t = T(s)
    m = .5 + .5 * np.sin(2 * np.pi * np.cumsum(np.interp(t, [0, s], [4, 11])) / SR)
    return chikaku(tvf(noise(s, 7850, .6), 160, np.interp(t, [0, s], [2600, 900]), 14) * (.35 + .65 * m) * env(s, (0, 0), (.05, .8), (1.0, 1), (1.1, 0), (s, 0)) * 1.4 + fue(s, 1100, 420, 7852, .03, 9, .5) * env(s, (0, 0), (.1, .4), (1.0, .3), (1.1, 0), (s, 0)) * .5 + paper(s, 7854, 160) * m * .6)


@sound('yasha.tama.moeru', ja='凧の縁に火が走る', en='Fire runs along the kite', vol=.95, dist=40)
def _(k):
    s = 1.6
    return chikaku(tvf(noise(s, 7860, .9), 150, np.interp(T(s), [0, .15, .6, s], [600, 3000, 1500, 500])) * env(s, (0, 0), (.10, 1), (.7, .55), (s, 0)) * wobble(s, 13, .5, 7861) * 1.5 + crackle(s, 7862, np.interp(T(s), [0, .2, s], [0, 120, 20]), body=1) * .7)


# ---------------------------------------------------------------- 返しと遠間

@sound('yasha.tama.bakuchiku', ja='爆竹が鳴りつづける', en='Firecrackers go off in a string', vol=1, dist=48)
def _(k):
    s = 1.9
    r = rng(7870)
    P, t = [], .02
    i = 0
    while t < 1.35:
        q = float(r.uniform(.7, 1.3))
        P.append((bp(noise(.16, 7872 + i % 9, .2), 500 * q, 5200) * hit(.16, .0004, .012) * 2 + sine(glide(.16, 420 * q, 170 * q, .012)) * hit(.16, .0006, .018) * .5, t, float(r.uniform(.45, 1))))
        t += float(r.uniform(.022, .075))
        i += 1
    return yozora(drive(mix(s, *P), 1.4), 1.3, .18)


@sound('yasha.tama.kemuri', ja='煙玉が、ぼふんと弾ける', en='A smoke ball puffs open', vol=1, dist=40)
def _(k):
    s = 1.4
    return chikaku(sine(glide(s, 210, 70, .05)) * hit(s, .002, .14) * 1.5 + tvf(noise(s, 7900, .9), 120, np.interp(T(s), [0, .06, .3, s], [500, 2600, 1200, 400])) * env(s, (0, 0), (.02, 1), (.3, .5), (s, 0), curve=1.4) * 1.6)


@sound('yasha.tama.ryuu', ja='龍勢が、しゅうと飛ぶ', en='A rocket streaks off', vol=.95, dist=56, var=2)
def _(k):
    s = .95
    return yozora(shuu(s, 7910 + 5 * k, 420, 6200, .12, .7, 1.2) * 1.3 + fue(s, 900 + 80 * k, 2100, 7913 + k, .02, 30, .4) * swell(s, .3, 1, 1.5) * .45 + sine(glide(s, 190, 90, .03)) * hit(s, .001, .06), 1.2, .18)


@sound('yasha.tama.tedu', ja='手筒が、ごうごうと火を噴く', en='The hand cannon roars', vol=1, dist=60)
def _(k):
    s = 1.75
    t = T(s)
    e = env(s, (0, 0), (.03, 1), (1.05, .9), (1.35, .3), (s, 0))
    return chikaku(drive(tvf(noise(s, 7930, .7), 120, 1500 + 2800 * e, 12) * e * wobble(s, 30, .5, 7931) * 1.8 + bp(saw(74 + 5 * np.sin(2 * np.pi * 13 * t), seed=7932), 70, 320) * e * .7, 1.7) + crackle(s, 7933, 260 * e + 2, body=1.1) * .9 + sine(glide(s, 170, 70, .04)) * hit(s, .001, .14) * 1.3, 1.1, .14)


@sound('yasha.tama.tedu_ko', ja='手筒がひと噴きする', en='The hand cannon spits fire', vol=1, dist=44, var=2)
def _(k):
    s = .8
    return chikaku(drive(shuu(s, 7940 + 6 * k, 200, 5200, .10, .7, 1.6) * 1.4 + sine(glide(s, 200, 76, .035)) * hit(s, .001, .10) * 1.5 + bp(noise(s, 7944 + k, .4), 300, 2600) * hit(s, .001, .05) * 1.2, 1.6), 1.0, .16)


@sound('yasha.tama.tedu_tame', ja='火縄が一段、赤くなる', en='The match burns brighter', vol=.75, dist=20, var=2)
def _(k):
    s = .5
    return chikaku(bell(1175 + 220 * k, s, 7960 + k, .14) * .4 + crackle(s, 7962 + k, np.interp(T(s), [0, .06, s], [0, 180, 10])) * .7 + tvf(noise(s, 7964 + k, .3), 900, 4200) * swell(s, .2, 1, 2) * .6)


@sound('yasha.tama.tedu_hane', ja='筒の底が、どんと抜ける', en='The cannon kicks at the last', vol=1, dist=80)
def _(k):
    s = 2.0
    return yozora(drive(tama_pan(s, 7970, .55) * 1.1 + thump(s, 150, 46, .04, .22, 2.2) * 1.2, 1.8) + parapara(s, 7976, 220, .34, .07) * .32, 1.6, .18)


# ---------------------------------------------------------------- 大技

@sound('yasha.tama.haeru', ja='地から筒が生える', en='Mortars push up through the earth', vol=1, dist=72)
def _(k):
    s = 1.3
    P = [(take(.3, 260 + 34 * (i % 5), 8000 + i, .05) * .9 + thump(.3, 130, 74, .02, .05) * .7, .03 + .042 * i, .5 + .5 * ((i * 7) % 5) / 4) for i in range(17)]
    return chikaku(mix(s, *P) + tvf(noise(s, 8020, 1.0), 90, 900) * env(s, (0, 0), (.05, 1), (.7, .4), (s, 0)) * .9, 1.1, .16)


@sound('yasha.tama.tsutsu', ja='筒が火を噴く', en='A mortar fires', vol=.95, dist=64, var=3)
def _(k):
    s = 1.1
    return yozora(drive(sine(glide(s, 176 + 14 * k, 66, .04)) * hit(s, .001, .15) * 1.6 + bp(noise(s, 8030 + k, .5), 180, 1500) * hit(s, .001, .07) * 1.7 + shuu(s, 8033 + 4 * k, 300, 5600, .10, .6, 1.8) * .8, 1.6) + parapara(s, 8045 + 3 * k, 150, .22, .16) * .25, 1.3, .16)


@sound('yasha.tama.ageru', ja='揚げ薬が、どんと押し上げる', en='A lifting charge fires', vol=1, dist=56)
def _(k):
    s = 1.0
    return yozora(sine(glide(s, 120, 250, .10)) * hit(s, .002, .20) * 1.5 + tvf(noise(s, 8060, .4), 260, np.interp(T(s), [0, .15, s], [900, 4200, 1200])) * swell(s, .22, .8, 1.8) * 1.3, 1.2, .16)


@sound('yasha.tama.agaru', ja='空へ打ち上がる', en='Launched into the sky', vol=1, dist=48)
def _(k):
    s = 1.4
    return yozora(whoosh(s, 8070, 260, 3000, .28, 1.0, .4, 1.2, 1.6) * 1.4 + fue(s, 520, 1500, 8073, .02, 14, .3) * swell(s, .35, 1, 1.4) * .4, 1.5, .22)


@sound('yasha.tama.taki', ja='火の滝が落ちはじめる', en='A curtain of fire pours down', vol=1, dist=72)
def _(k):
    s = 3.2
    t = T(s)
    e = env(s, (0, 0), (.35, 1), (2.4, .85), (s, 0))
    return yozora(tvf(noise(s, 8080, .15), 900, 2600 + 4200 * e, 12) * e * wobble(s, 26, .45, 8081) * 1.0 + crackle(s, 8082, 320 * e + 2, 1900, 7600, .6) * .9 + tvf(noise(s, 8084, .9), 120, 700) * e * .8 + mix(s, *[(bp(noise(.1, 8086 + i), 900, 6000) * hit(.1, .0005, .01) * 1.2, .02 * i, .8 - .03 * i) for i in range(16)]), 1.6, .18)


@sound('yasha.tama.noboru_tourou', ja='灯籠が、いっせいに昇る', en='Lanterns rise all together', vol=1, dist=90)
def _(k):
    s = 5.0
    t = T(s)
    P = [(bell(f, 2.2, 8100 + i, .8), .25 + .30 * i, .22) for i, f in enumerate((587, 880, 932, 1175, 1568, 1760, 1865, 2349, 3136))]
    return yozora(mix(s, *P) + tvf(noise(s, 8120, .8), 160, 300 + 900 * swell(s, .35, 1.2, 1.4)) * swell(s, .35, 1.2, 1.4) * .9 + sine(np.interp(t, [0, 2.2, s], [98, 147, 147])) * swell(s, .4, 1.4, 1.6) * .35, 2.6, .34)


@sound('yasha.tama.kaze', ja='雲の上の風', en='Wind above the clouds', vol=1, dist=120)
def _(k):
    s = 5.5
    e = swell(s, .25, 1.0, 1.1)
    return tvf(noise(s, 8140, .7), 130, 500 + 1500 * e * wobble(s, 1.3, .5, 8141), 14, 4) * e * 1.3 + tvf(noise(s, 8142, .2), 1500, 5200) * e * wobble(s, 2.4, .7, 8143) * .25


# ---------------------------------------------------------------- 四尺玉

@sound('yasha.tama.uchiage', ja='大筒の火蓋が落ちる', en='The great mortar is lit', vol=1, dist=120)
def _(k):
    s = 1.2
    return yozora(wood(s, 640, 8150, .09) * .8 + crackle(s, 8151, np.interp(T(s), [0, .5, 1.0, s], [30, 160, 260, 0])) * .9 + thump(s, 120, 60, .03, .10) * .8, 1.4, .2)


@sound('yasha.tama.uchiage_oo', ja='四尺玉が、地を揺らして昇る', en='The colossal shell shakes the ground and climbs', vol=1, dist=240)
def _(k):
    s = 4.0
    t = T(s)
    tube = bp(noise(s, 8160, .7), 90, 520) * hit(s, .0015, .22) * 2.4 + sine(glide(s, 112, 42, .08)) * hit(s, .001, .50) * 2.1
    gas = tvf(noise(s, 8161, .8), 160, np.interp(t, [0, .1, .6, s], [4600, 2600, 900, 240])) * env(s, (0, 0), (.008, 1), (.3, .45), (1.4, .12), (s, 0), curve=1.4) * 1.5
    y = drive(tube + gas, 1.9)
    return yozora(y + mix(s, (fue(2.4, 420, 760, 8164, .010, 7, .6) * env(2.4, (0, 0), (.3, .7), (1.8, .35), (2.4, 0)), .35, .55)), 2.6, .24, hi=3400)


@sound('yasha.tama.fuhatsu', ja='大玉が、開かずに地へ落ちる', en='The shell thuds down, unlit', vol=1, dist=90)
def _(k):
    s = 1.8
    return yozora(drive(thump(s, 96, 34, .06, .32, 2.2) * 1.6 + bp(noise(s, 8180, .8), 110, 1200) * hit(s, .002, .14) * 1.5, 1.6) + take(s, 150, 8182, .12) * .5 + mix(s, (tvf(noise(1.0, 8184, .2), 800, 3600) * swell(1.0, .2, 1, 2), .5, .5)), 1.5, .18)


@sound('yasha.tama.yon_kaesu', ja='四尺玉を、天へ打ち返す', en='The colossal shell is sent back to heaven', vol=1, dist=140)
def _(k):
    s = 2.4
    return yozora(drive(sine(glide(s, 170, 48, .05)) * hit(s, .0008, .42) * 2.1 + take(s, 176, 8190, .16) * 1.2 + smack(s, 8193, 320, 3600, .03) * 1.2, 2.0) + bell(988, s, 8195, .7) * .22 + mix(s, (whoosh(1.6, 8197, 180, 2400, .3, 1.0, .4), .04, .8), (fue(1.5, 560, 1150, 8199, .012, 9, .5) * swell(1.5, .3, 1, 1.4), .15, .4)), 2.2, .24)


@sound('yasha.tama.yonshaku', ja='空がぜんぶ、花になる', en='The whole sky becomes a flower', vol=1, dist=400, stream=True)
def _(k):
    s = 8.5
    t = T(s)
    y = drive(lp(tama_pan(s, 8210, 1.6), 4200) * 1.2 + thump(s, 74, 26, .10, .95, 1.6) * 1.2, 1.8)
    for i, (at, a) in enumerate(((.55, .34), (1.15, .24), (1.95, .16), (3.0, .10))):  # 山が、ひとつずつ返す
        L = 2.2
        y = mix(s, (y, 0, 1), (lp(noise(L, 8220 + i, 1.0), 520 - 80 * i) * hit(L, .03, .35 + .12 * i) * 2.4, at, a))
    kin = parapara(s, 8230, 420, 2.2, .5) * .30 + tvf(noise(s, 8234, .1), 2600, 7400) * env(s, (0, 0), (.6, 0), (1.6, .5), (4.5, .25), (s, 0)) * wobble(s, 23, .6, 8235) * .20
    ko = [(lp(tama_pan(1.6, 8240 + 9 * i, .3), 2600), 1.75 + .20 * i, .20) for i in range(12)]
    return yozora(mix(s, (y + kin, 0, 1), *ko), 3.2, .3, hi=4200)


# ---------------------------------------------------------------- 線香花火（ほかの音は、ぜんぶ消えている）

@sound('yasha.tama.senkou_tsubomi', ja='小さな火の玉が、ふるえる', en='A tiny ember trembles', vol=.9, dist=12)
def _(k):
    s = 1.6
    return tvf(noise(s, 8300, .1), 2400, 6400, res=3) * wobble(s, 31, .8, 8301) * env(s, (0, 0), (.3, .6), (1.3, .5), (s, 0)) * .7 + grains(s, 16, 8302, 2200, 7000, (.0006, .003)) * .5


@sound('yasha.tama.senkou_botan', ja='ぱち、ぱち、と牡丹の火花', en='Peony sparks, snap by snap', vol=.9, dist=14)
def _(k):
    s = 2.2
    r = rng(8310)
    P = [(bp(noise(.09, 8312 + i % 7), 1100, 6400) * hit(.09, .0004, .007) * 1.6 + sine(glide(.09, 1500, 900, .01)) * hit(.09, .0006, .008) * .22, float(a), float(r.uniform(.4, 1))) for i, a in enumerate(np.sort(r.uniform(.02, 2.0, 21)))]
    return reverb(mix(s, *P), .7, .14)


@sound('yasha.tama.senkou_matsuba', ja='松葉の火花が、しきりに爆ぜる', en='Pine needle sparks crackle on and on', vol=1, dist=16)
def _(k):
    s = 2.9
    e = env(s, (0, .3), (.4, 1), (2.2, .8), (s, 0))
    return reverb(crackle(s, 8330, 150 * e + 2, 2000, 7600, .5) * 1.1 + tvf(noise(s, 8332, .05), 3000, 8000) * e * wobble(s, 35, .8, 8333) * .22, .7, .14)


@sound('yasha.tama.senkou_yanagi', ja='火花が、柳のように垂れる', en='Sparks droop like willow', vol=.85, dist=14)
def _(k):
    s = 2.4
    e = env(s, (0, .8), (.8, .5), (s, 0))
    return reverb(grains(s, 34 * e + 1, 8340, 2600, 7600, (.001, .006), (.2, .8)) + tvf(noise(s, 8342, .05), 2400, 6200) * e * wobble(s, 19, .7, 8343) * .28, .8, .16)


@sound('yasha.tama.senkou_chiru', ja='散り菊が、ぽつ、ぽつ', en='The last petals fall', vol=.8, dist=12)
def _(k):
    s = 2.4
    return reverb(mix(s, *[(bp(noise(.08, 8350 + i), 1500, 6000) * hit(.08, .0005, .006) * 1.4, a, v) for i, (a, v) in enumerate(((.05, .8), (.32, .6), (.66, .7), (1.10, .5), (1.62, .4), (2.05, .3)))]), .9, .18)


@sound('yasha.tama.senkou_ochiru', ja='火の玉が、落ちる', en='The ember drops', vol=.9, dist=14)
def _(k):
    s = 1.6
    return reverb(mix(s, (sine(glide(.3, 620, 340, .06)) * hit(.3, .004, .05) * .4, 0, 1), (tvf(noise(1.1, 8360, .1), 1500, np.interp(T(1.1), [0, 1.1], [5200, 1500])) * hit(1.1, .004, .20), .20, .8)), 1.2, .24)
