"""影遁"""
from band import chudo, crash, hz, kane, odaiko, rim, shaku_line, shamisen_note, shime, suzu
from dsp import *
from nksound import sound
from parts import bell, metal, paper, smack, thump, whoosh, wood

SPB = .5   # 囃子の一拍（10tick）


def wrap(L, x):
    """L 秒の輪に畳む。はみ出した余韻は頭へ回す"""
    m = n(L)
    y = np.zeros(m)
    for i in range(0, len(x), m):
        q = x[i:i + m]
        y[:len(q)] += q
    return y


def voice(s, f, form, seed, rough=.25, breath=.15):
    """喉の声: のこぎり波に口の形（フォルマント）を掛ける"""
    src = saw(f * (1 + .012 * (noise(s, seed, 2.0))), s, seed) * (1 - rough + rough * wobble(s, 34, 1, seed + 1)) + noise(s, seed + 2, .4) * breath
    return sum(peak(bp(src, a * .72, a * 1.38), a, 4, 3) * g for a, g in form)


# ================================================================ 百鬼夜行
@sound('eiton.hyakkiyakou.hiraku', ja='絵巻が投げ開かれる', en='A picture scroll is flung open', dist=48)
def _(k):
    s = 1.9
    run = paper(s, 3010, 120, 2600) * env(s, (0, 0), (.10, .2), (.16, 1), (1.1, .8), (s, 0)) * 1.2
    flap = sum(mix(s, (bp(noise(.09, 3020 + i, .3), 260, 2600) * hit(.09, .002, .022), .16 + i * (.115 - .004 * i), .9 - .05 * i)) for i in range(13))
    return reverb(mix(s, (wood(.3, 620, 3011, .06), .02, .9), (smack(.2, 3012, 400, 3200, .02), .03, .8), (whoosh(1.3, 3013, 260, 2600, .35, .9, .6), .10, 1.0)) + run + flap, 1.1, .18)


@sound('eiton.hyakkiyakou.okiru', ja='絵が紙から起き上がる', en='Paintings rise off the paper', dist=48)
def _(k):
    s = 1.5
    y = np.zeros(n(s))
    for i in range(9):   # べりべりと剥がれる → 骨と下駄が立つ
        at = .02 + i * .062
        y += mix(s, (paper(.34, 3030 + i, 420, 3600) * swell(.34, .7, 1.5, 3), at, 1.1), (wood(.2, 300 + 60 * (i * 5 % 7), 3040 + i, .035), at + .30, .8), (thump(.3, 150 - 6 * i, 62, .05, .10), at + .30, .6))
    return reverb(y + mix(s, (shaku_line([(0, 'D4', 1.1, 's')], 1) * .30, .1, 1)), 1.2, .22)


@sound('eiton.hyakkiyakou.warau', ja='提灯お化けが笑う', en='A lantern spirit cackles', dist=48)
def _(k):
    s = 1.7
    y = np.zeros(n(s))
    for i in range(9):
        L = .15
        f = glide(L, 330 - 14 * i, 215 - 10 * i, .07)
        y += mix(s, (voice(L, f, ((820, 1), (1250, .8), (2700, .5)), 3050 + i, .55, .5) * swell(L, .25, 1, 1.6), .10 + i * .135, 1 - .06 * i))
    return reverb(drive(y, 1.8) + paper(s, 3065, 90, 4200) * .35 * env(s, (0, 0), (.1, 1), (s, 0)), 1.2, .26)


@sound('eiton.hyakkiyakou.taiko', ja='百鬼の囃子', en='Demon parade: drums', loop=True, dist=96, vol=.95)
def _(k):
    L = 8 * SPB
    ev = []
    for b in range(8):
        ev += [(odaiko(b % 3), b * SPB, 1.0 if b % 4 == 0 else .72), (wood(.2, 1450 if b % 2 else 1320, 3070 + b, .03), b * SPB, .55)]
        ev += [(shime(b % 3), (b + q) * SPB, g) for q, g in ((0, .42), (.5, .30), (.75, .22))]
        ev += [(kane(0 if q == 0 else 1), (b + q) * SPB, g) for q, g in ((0, .16), (.5, .26), (.75, .13))]
        # 琵琶の化けが、自分の弦をかき鳴らす
        for j, nm in enumerate((('D2', 'A2', 'D3', 'Eb3') if b % 4 != 3 else ('Bb1', 'F2', 'Bb2', 'D3'))):
            ev.append((shamisen_note(hz(nm), .42, False), (b + j * .035) * SPB, .34 - .03 * j))
    ev += [(chudo(1), 3.5 * SPB, .6), (chudo(2), 3.75 * SPB, .5), (chudo(0), 6.5 * SPB, .55), (chudo(1), 7.0 * SPB, .6), (chudo(2), 7.25 * SPB, .6), (chudo(0), 7.5 * SPB, .7), (chudo(1), 7.75 * SPB, .75), (rim(0), 1.5 * SPB, .4), (rim(1), 5.5 * SPB, .4)]
    return drive(wrap(L, mix(L + 1.6, *ev)), 1.25)


@sound('eiton.hyakkiyakou.fue', ja='百鬼の笛', en='Demon parade: flute', loop=True, dist=96, vol=.8)
def _(k):
    L = 16 * SPB
    tune = [(0, 'D6', .5, 's'), (.5, 'Eb6', .25, ''), (.75, 'D6', .25, ''), (1, 'Bb5', .5, ''), (1.5, 'A5', .5, ''), (2, 'Bb5', .25, ''), (2.25, 'A5', .25, ''), (2.5, 'G5', .5, ''), (3, 'A5', .9, 'v'),
            (4, 'A5', .5, 's'), (4.5, 'Bb5', .25, ''), (4.75, 'A5', .25, ''), (5, 'G5', .5, ''), (5.5, 'Eb5', .5, ''), (6, 'D5', 1.8, 'mv'),
            (8, 'G5', .5, 's'), (8.5, 'A5', .25, ''), (8.75, 'Bb5', .25, ''), (9, 'D6', .75, ''), (9.75, 'Eb6', .25, ''), (10, 'D6', .5, ''), (10.5, 'Bb5', .5, ''), (11, 'A5', .9, 'v'),
            (12, 'G6', .5, 'sm'), (12.5, 'Eb6', .5, ''), (13, 'D6', .5, ''), (13.5, 'Bb5', .25, ''), (13.75, 'A5', .25, ''), (14, 'Bb5', .3, ''), (14.4, 'A5', 1.4, 'mv')]
    a = shaku_line(tune, SPB)
    b = shaku_line([(x, m[:-1] + str(int(m[-1]) - 1), d, e) for x, m, d, e in tune if x >= 8], SPB) * .35   # 後半は低い笛が影のように重なる
    y = mix(L + 1.8, (a, 0, 1), (b, .03, 1), *[(suzu(i % 3), (i * 2 + 1) * SPB, .10) for i in range(8)])
    return wrap(L, reverb(y, 1.6, .24))


@sound('eiton.hyakkiyakou.nyuudou', ja='大入道が身を起こす', en='The giant monk rises', dist=128, dens=2.6)
def _(k):
    s = 3.4
    f = glide(s, 46, 82, .9) * (1 + .03 * np.sin(2 * np.pi * 3.1 * T(s)))
    throat = voice(s, f, ((260, 1), (520, .9), (980, .6), (2300, .35)), 3100, .6, .5) * env(s, (0, 0), (.7, .35), (1.5, 1), (2.6, .8), (s, 0)) * 1.7
    earth = tvf(noise(s, 3101, .9), 120, 900 + 700 * swell(s, .5)) * env(s, (0, 0), (.15, 1), (1.4, .7), (s, 0)) * 1.4 + grains(s, 60 * np.exp(-T(s) / 1.1), 3102, 260, 2200, (.006, .03), (.2, 1)) * .8
    bells = sum(mix(s, (bell(fq, 1.6, 3110 + i, .5), .5 + .22 * i, .10)) for i, fq in enumerate((1180, 980, 1320, 860, 1480)))
    return reverb(drive(throat + earth, 1.9) + bells + mix(s, (odaiko(2), 0, .9), (odaiko(1), 1.0, .8), (odaiko(0), 2.0, 1)), 2.4, .26)


@sound('eiton.hyakkiyakou.furiageru', ja='巨大な掌が落ちてくる', en='A giant palm descends', dist=96)
def _(k):
    s = .95
    return drive(whoosh(s, 3130, 160, 1500, .74, 1.3, .6, 2.6, 4) * 1.4 + sine(glide(s, 60, 190, .5)) * swell(s, .8, 2.4, 5) * .4, 1.6)


@sound('eiton.hyakkiyakou.tenohira', ja='大入道の掌が地を打つ', en='The giant palm slams down', dist=128, dens=3.2)
def _(k):
    s = 3.6
    slap = bp(noise(.5, 3140, .3), 420, 4600) * hit(.5, .0005, .045) * 2.2
    body = drive(sine(glide(1.6, 150, 38, .12)) * hit(1.6, .001, .42) * 2.0 + bp(noise(1.6, 3141, .9), 130, 1300) * hit(1.6, .001, .22) * 2.0, 2.2)
    stones = grains(s, 170 * np.exp(-T(s) / .55), 3142, 300, 3400, (.004, .03), (.2, 1)) * .9
    return reverb(mix(s, (slap, 0, 1), (body, .003, 1), (odaiko(2), 0, 1.4), (crash(1), .01, .12), (odaiko(1), .06, .8)) + stones * .7, 2.6, .24, hi=3400)


@sound('eiton.hyakkiyakou.tori', ja='一番鶏が鳴く', en='The first rooster crows', dist=128)
def _(k):
    s = 2.3
    t = T(s)
    # こっけこっこう: 短い二声 → 高く伸びて、しゃくれて落ちる
    f = np.interp(t, [0, .10, .16, .20, .30, .36, .42, .60, .95, 1.35, 1.75, 2.0], [560, 700, 640, 700, 860, 740, 820, 1130, 1190, 1120, 820, 560])
    a = np.interp(t, [0, .02, .12, .16, .20, .22, .32, .37, .41, .46, .9, 1.4, 1.8, 2.05, 2.3], [0, .8, .8, .05, .05, .9, .9, .05, .05, 1, 1, .85, .55, 0, 0])
    src = saw(f * (1 + .006 * np.sin(2 * np.pi * 27 * t)), s, 3150) * (.75 + .25 * wobble(s, 48, 1, 3151)) + noise(s, 3152, .2) * .20
    y = (bp(src, 700, 1700) * 1.1 + bp(src, 2100, 3900) * .9) * a
    return reverb(drive(y, 2.0), 2.4, .34)


@sound('eiton.hyakkiyakou.maku', ja='絵巻が巻き取られる', en='The scroll winds itself up', dist=64)
def _(k):
    s = 1.55
    r = np.linspace(180, 520, n(s))
    sweep = tvf(noise(s, 3160, .3), 300, 900 + 3200 * swell(s, .8)) * env(s, (0, 0), (.2, .5), (1.15, 1), (1.3, .1), (s, 0)) * .9
    flutter = np.maximum(0, np.sin(2 * np.pi * np.cumsum(r / 14) / SR)) ** 3
    return reverb(sweep * (.4 + .8 * flutter) + paper(s, 3161, 300, 4300) * env(s, (0, .4), (1.2, 1), (1.3, 0), (s, 0)) + mix(s, (wood(.3, 540, 3162, .05), 1.28, 1.2), (thump(.3, 170, 80, .04, .08), 1.28, .8)), .9, .16)


@sound('eiton.hyakkiyakou.musubu', ja='巻物の紐を結ぶ', en='The cord is tied', dist=24)
def _(k):
    s = .75
    return mix(s, (bp(noise(.22, 3170, .3), 700, 4200) * swell(.22, .6), .0, .7), (bp(noise(.18, 3171, .3), 900, 5200) * swell(.18, .7), .26, .8), (wood(.2, 760, 3172, .03), .46, 1), (bell(1760, .3, 3173, .10), .46, .15))
