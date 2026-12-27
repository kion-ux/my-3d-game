"""影遁"""
from band import chudo, crash, hz, kane, odaiko, rim, shaku_line, shamisen_note, shime, suzu
from dsp import *
from nksound import sound
from parts import bell, drop, koto, metal, paper, smack, thump, whoosh, wood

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


# ================================================================ 影喰い
@sound('eiton.kagegui.tame', ja='影が口を開けて待つ', en='A shadow hungers', loop=True, dist=24, vol=.8)
def _(k):
    L = 4.0
    t = T(L)
    hum = sum(np.sin(2 * np.pi * f * t + p) * g for f, p, g in ((96, 0, .5), (144, 1, .42), (192.5, 2, .34), (289, 1.4, .22)))
    hum = hum * (.7 + .3 * np.sin(2 * np.pi * t * .5))
    lick = wrap(L, sum(mix(6, (bp(noise(.5, 3200 + i, .3), 500, 1900) * swell(.5, .6), .3 + i * 1.0, .5), (wood(.12, 900 + 130 * (i % 3), 3210 + i, .012), .7 + i * 1.0, .35)) for i in range(4)))
    return hum * .5 + lick


@sound('eiton.kagegui.hashiru', ja='影が地を走る', en='A shadow races along the ground', dist=40)
def _(k):
    s = 1.0
    run = tvf(noise(s, 3220, .4), 220, 700 + 2600 * swell(s, .35)) * env(s, (0, 0), (.02, .9), (.28, 1), (.5, .25), (s, 0)) * 1.3
    grass = grains(s, 90 * swell(s, .3), 3221, 700, 2600, (.006, .025), (.2, 1)) * .3
    return mix(s, (whoosh(.7, 3222, 240, 1500, .3, .7, .5), 0, 1.0), (smack(.12, 3223, 300, 2400, .015), 0, .8)) + run + grass


@sound('eiton.kagegui.ha', ja='影の縁に歯が立つ', en='Teeth sprout from the shadow', dist=40)
def _(k):
    s = .95
    y = np.zeros(n(s))
    for i in range(11):   # 端から順に、かちかちと
        y += mix(s, (wood(.14, 640 + 95 * (i * 4 % 7), 3230 + i, .014), .02 + .042 * i, .9), (bp(noise(.04, 3245 + i), 1500, 4600) * hit(.04, .0006, .009), .02 + .042 * i, .7))
    return y + mix(s, (voice(.8, glide(.8, 84, 128, .5), ((420, 1), (900, .7), (2300, .3)), 3260, .8, .8) * swell(.8, .7, 1.4, 3), .05, .8))


@sound('eiton.kagegui.kamu', ja='影の顎が閉じる', en='The shadow jaws snap shut', dist=80, dens=3)
def _(k):
    s = 1.7
    clack = mix(s, (wood(.3, 620, 3270, .06), 0, 2.4), (wood(.3, 448, 3271, .07), .006, 2.2), (rim(1), 0, 1.0), (bp(noise(.06, 3272, .1), 1300, 5200) * hit(.06, .0004, .014), 0, 1.6))
    body = drive(sine(glide(.9, 170, 48, .07)) * hit(.9, .001, .20) * 2.0 + bp(noise(.9, 3273, .8), 160, 1500) * hit(.9, .001, .12) * 1.8, 2.2)
    shut = grains(s, 90 * np.exp(-T(s) / .3), 3274, 300, 2600, (.006, .03), (.2, 1)) * .8
    return reverb(clack + mix(s, (body, .002, .55), (odaiko(1), .004, .45)) + shut * 1.6, 1.2, .20, hi=3600)


@sound('eiton.kagegui.mogu', ja='影が噛みしめる', en='The shadow chews', dist=40)
def _(k):
    s = 1.0
    y = np.zeros(n(s))
    for i, at in enumerate((.08, .36)):
        y += mix(s, (wood(.2, 430 - 40 * i, 3280 + i, .03), at, 1.0), (smack(.18, 3283 + i, 260, 1900, .03), at, 1.2), (grains(.24, 130, 3286 + i, 300, 2400, (.005, .02), (.3, 1)) * hit(.24, .01, .08), at, 1.1), (thump(.25, 150, 70, .03, .08), at, 1.0))
    return y


@sound('eiton.kagegui.nomu', ja='影が呑み下す', en='The shadow gulps', dist=48)
def _(k):
    s = .9
    f = np.interp(T(s), [0, .06, .14, .22, .34, s], [430, 310, 560, 260, 165, 120])
    g = sine(f) * env(s, (0, 0), (.02, .9), (.10, .4), (.15, 1), (.34, .5), (.6, 0), (s, 0)) * 1.8
    wet = bp(noise(s, 3290, .4), 500, 2100) * env(s, (0, 0), (.03, .8), (.08, .1), (.16, 1), (.24, .1), (s, 0))
    return reverb(drive(g, 2.4) + wet * 1.6 + mix(s, (thump(.4, 160, 72, .05, .10), .15, .6)), .7, .18)


@sound('eiton.kagegui.oyogu', ja='影の瘤が地を這う', en='A bulge swims through the shadow', dist=40)
def _(k):
    s = .8
    t = T(s)
    slosh = tvf(noise(s, 3300, .5), 180, 700 + 900 * (.5 + .5 * np.sin(2 * np.pi * 6.5 * t))) * env(s, (0, 0), (.08, 1), (.6, .9), (s, 0)) * 1.4
    drops = sum(mix(s, (sine(glide(.07, 420 + 90 * (i % 3), 900 + 120 * (i % 4), .03)) * hit(.07, .002, .02), .06 + i * .095, .5)) for i in range(7))
    return slosh + drops + grains(s, 90, 3301, 700, 3600, (.004, .02), (.2, 1)) * .5


@sound('eiton.kagegui.haku', ja='影が吐き出す', en='The shadow spits', dist=48)
def _(k):
    s = 1.1
    hup = mix(s, (voice(.16, glide(.16, 120, 210, .1), ((500, 1), (1100, .8), (2500, .4)), 3310, .6, .6) * swell(.16, .8), 0, .8))
    pop = mix(s, (sine(glide(.14, 250, 760, .03)) * hit(.14, .001, .035), .105, 1.4), (smack(.3, 3313, 300, 3400, .035), .11, 1.8), (thump(.3, 190, 70, .03, .09), .11, 1.1))
    splat = grains(s, 120 * np.exp(-np.maximum(0, T(s) - .22) / .14) * (T(s) > .16), 3314, 300, 2000, (.008, .03), (.2, 1)) * .9
    return reverb(hup + pop + splat, .6, .12)


# ================================================================ 常闇・岩戸隠れ
@sound('eiton.tokoyami.kashiwade', ja='柏手が響く', en='A ritual clap rings out', dist=48)
def _(k):
    s = 1.6
    clap = mix(s, (bp(noise(.12, 3400, .1), 900, 3600) * hit(.12, .0004, .016), 0, 2.2), (bp(noise(.12, 3401, .1), 1300, 4800) * hit(.12, .0004, .010), .004, 1.6), (thump(.2, 240, 130, .02, .05), 0, .8))
    return reverb(clap + mix(s, (suzu(1) * .4, .02, .5)), 2.4, .5, hi=4200)


@sound('eiton.tokoyami.iwato', ja='岩戸が空を動く', en='Stone doors grind across the sky', dist=128, dens=2.6)
def _(k):
    s = 1.75
    t = T(s)
    grind = tvf(noise(s, 3410, .9), 120, 520 + 900 * swell(s, .7)) * (.6 + .4 * wobble(s, 19, 1, 3411)) * env(s, (0, 0), (.12, 1), (1.3, 1), (1.6, .9), (s, 0)) * 2.0
    chips = grains(s, 80 + 160 * swell(s, .8), 3412, 420, 2800, (.006, .03), (.2, 1)) * env(s, (0, .3), (1.5, 1), (s, .2)) * 1.0
    groan = voice(s, glide(s, 92, 70, 1.2), ((260, 1), (620, .7), (1500, .25)), 3413, .5, .3) * swell(s, .75, 1.2, 1.6) * .8
    return reverb(drive(grind + groan, 1.7) + chips, 2.0, .24, hi=3200)


@sound('eiton.tokoyami.tojiru', ja='岩戸が閉ざされる', en='The stone doors slam shut', dist=128, dens=3)
def _(k):
    s = 3.4
    hitb = drive(sine(glide(1.4, 180, 46, .10)) * hit(1.4, .001, .36) * 1.6 + bp(noise(1.4, 3420, .8), 180, 1700) * hit(1.4, .001, .20) * 2.0, 2.2)
    stone = mix(s, (wood(.5, 210, 3421, .10), 0, 1.6), (wood(.5, 318, 3422, .08), .008, 1.4), (smack(.3, 3423, 400, 3400, .04), 0, 1.6))
    fall = grains(s, 120 * np.exp(-T(s) / .8), 3424, 300, 2600, (.006, .03), (.2, 1)) * .8
    return reverb(mix(s, (hitb, .002, .9), (odaiko(1), 0, .8)) + stone + fall, 3.4, .36, hi=2800)


@sound('eiton.tokoyami.yami', ja='闇が息をひそめる', en='The dark holds its breath', loop=True, dist=32, vol=.7)
def _(k):
    L = 6.0
    t = T(L)
    dro = sum(np.sin(2 * np.pi * np.round(f * L) / L * t + p) * g for f, p, g in ((110, 0, .40), (164.8, 1.2, .30), (220.4, 2.1, .20), (311, .4, .12)))
    dro = dro * (.65 + .35 * np.sin(2 * np.pi * t / 3))
    iki = wrap(L, sum(mix(8, (bp(noise(1.3, 3430 + i, .5), 420, 1500) * swell(1.3, .35), .2 + 2.0 * i, .45)) for i in range(3)))
    shizuku = wrap(L, mix(9, (sine(glide(.10, 1500, 900, .03)) * hit(.10, .001, .03), 1.6, .30), (sine(glide(.10, 1180, 760, .03)) * hit(.10, .001, .03), 4.3, .24)))
    return dro * .55 + iki + shizuku


@sound('eiton.tokoyami.fuiuchi', ja='闇からの一太刀', en='A strike from the dark', dist=32, var=3)
def _(k):
    s = .7
    return reverb(mix(s, (whoosh(.22, 3440 + k, 900, 4200, .5, .5, .3), 0, 1.2), (smack(.2, 3444 + k, 500, 3600, .02), .06, 1.5), (metal(.5, 1180 + 90 * k, 3448 + k) * .6, .06, .8), (thump(.25, 200, 90, .02, .06), .06, .9)), .8, .2)


@sound('eiton.tokoyami.tori', ja='遠くで一番鶏が鳴く', en='A distant rooster crows', dist=128)
def _(k):
    s = 1.9
    t = T(s)
    f = np.interp(t, [0, .08, .14, .18, .25, .30, .36, .50, .80, 1.15, 1.45, 1.6], [600, 760, 700, 760, 940, 800, 900, 1240, 1310, 1240, 900, 620])
    a = np.interp(t, [0, .02, .10, .13, .17, .19, .26, .31, .34, .38, .75, 1.2, 1.5, 1.7, s], [0, .8, .8, .05, .05, .9, .9, .05, .05, 1, 1, .85, .55, 0, 0])
    src = saw(f * (1 + .007 * np.sin(2 * np.pi * 25 * t)), s, 3450) * (.75 + .25 * wobble(s, 44, 1, 3451)) + noise(s, 3452, .2) * .18
    return reverb(drive((bp(src, 760, 1850) * 1.1 + bp(src, 2300, 4200) * .8) * a, 1.8), 3.4, .5)


@sound('eiton.tokoyami.hiraku', ja='岩戸が細く開く', en='The stone doors crack open', dist=128)
def _(k):
    s = 2.4
    crack = mix(s, (wood(.4, 330, 3460, .06), 0, 1.6), (smack(.2, 3461, 400, 3600, .02), 0, 1.5), (wood(.3, 470, 3462, .05), .10, 1.0))
    grind = tvf(noise(s, 3463, .8), 160, 900) * (.6 + .4 * wobble(s, 23, 1, 3464)) * env(s, (0, 0), (.08, 1), (.6, .5), (1.4, .2), (s, 0)) * 1.4
    # 光: 笙のように重なる高い音
    hikari = sum(sine(np.full(n(s), hz(x))) * swell(s, .55, 1.6, 1.4) * g for x, g in (('A4', .5), ('B4', .4), ('E5', .45), ('F#5', .3), ('A5', .25), ('B5', .15)))
    return reverb(crack + grind + hikari * .5, 2.4, .32)


@sound('eiton.tokoyami.obi', ja='朝日の帯が地を薙ぐ', en='A blade of dawn sweeps the ground', dist=96)
def _(k):
    s = 2.2
    sweep = tvf(noise(s, 3470, .3), 700, 1600 + 3400 * swell(s, .5)) * swell(s, .5, 1.4, 1.4) * 1.0
    kira = sum(mix(s, (bell(1320 * (1 + .122 * ((i * 5) % 7)), .7, 3471 + i, .12), .05 + i * .10, .28)) for i in range(12))
    hum = sum(sine(np.full(n(s), hz(x))) * g for x, g in (('E4', .4), ('A4', .4), ('E5', .3), ('B5', .15))) * swell(s, .5, 1.3, 1.5)
    return reverb(sweep + kira + hum * .8 + mix(s, (shaku_line([(0, 'E5', 1.6, 's')], 2) * .45, .15, 1)), 2.0, .3)


@sound('eiton.tokoyami.yakeru', ja='影が光に焼かれる', en='The light sears its mark', dist=48, var=3)
def _(k):
    s = 1.0
    siz = bp(noise(s, 3480 + k, .1), 1600, 5200) * hit(s, .002, .16) * .8
    return reverb(mix(s, (smack(.25, 3484 + k, 420, 3600, .03), 0, 1.8), (thump(.35, 210, 70, .03, .11), 0, 1.2), (metal(.7, 880 + 70 * k, 3488 + k) * .5, 0, .6)) + siz, 1.0, .2)


# ================================================================ 影刃・影渡り・影潜み・影手裏剣
def numari(s, seed, f0=300, f1=90, amp=1.0):
    """影の水面: とぷん、と沈む粘った水音"""
    f = np.interp(T(s), [0, .05, .11, s], [f0, f0 * .62, f0 * 1.25, f1])
    y = drive(sine(f) * env(s, (0, 0), (.015, 1), (.10, .55), (.14, .9), (min(.40, s * .8), .1), (s, 0)) * 1.6, 2.0)
    return (y + bp(noise(s, seed, .3), 480, 2200) * env(s, (0, 0), (.02, .9), (.09, .15), (.15, .7), (min(.36, s * .7), 0), (s, 0)) * 1.3) * amp


@sound('eiton.kageba.hashiru', ja='影が足元を走る', en='A shadow slides forward', dist=32, vol=.6)
def _(k):
    s = .55
    return tvf(noise(s, 3500, .4), 260, 600 + 2300 * swell(s, .5)) * env(s, (0, 0), (.03, 1), (.3, .7), (s, 0)) * 1.4 + mix(s, (numari(.4, 3501, 260, 110), 0, .6))


@sound('eiton.kageba.nuku', ja='影から刃が抜ける', en='A blade is drawn from the shadow', dist=36, var=3)
def _(k):
    s = .7
    saya = tvf(noise(s, 3510 + k, .1), 900, 2200 + 4200 * np.clip(T(s) / .1, 0, 1)) * env(s, (0, 0), (.01, .9), (.09, 1), (.16, .1), (s, 0)) * 1.2
    return reverb(saya + mix(s, (metal(.6, 1240 + 110 * k, 3514 + k) * .7, .05, .8), (whoosh(.22, 3518 + k, 500, 3000, .4, .5, .3), 0, 1.0), (smack(.12, 3522 + k, 300, 2600, .015), .02, .8)), .7, .16)


@sound('eiton.kageba.oodachi', ja='影の大太刀が斬り上がる', en='A great shadow blade rises', dist=48)
def _(k):
    s = 1.2
    saya = tvf(noise(s, 3530, .15), 500, 1500 + 4200 * np.clip(T(s) / .14, 0, 1)) * env(s, (0, 0), (.01, .9), (.13, 1), (.24, .12), (s, 0)) * 1.3
    return reverb(saya + mix(s, (metal(1.1, 760, 3531) * .8, .06, 1.0), (metal(.9, 1142, 3532) * .5, .06, .7), (whoosh(.4, 3533, 220, 1900, .35, .6, .4), 0, 1.3), (thump(.35, 190, 74, .04, .10), .03, 1.0), (rim(1), .03, .6)), 1.3, .22)


@sound('eiton.kagewatari.shizumu', ja='影に沈む', en='Someone sinks into a shadow', dist=32, vol=.6)
def _(k):
    s = .9
    return mix(s, (numari(.6, 3540, 320, 80), 0, 1.2), (numari(.4, 3541, 210, 90, .6), .18, .8)) + tvf(noise(s, 3542, .6), 200, 1400 - 1000 * np.clip(T(s) / .4, 0, 1)) * swell(s, .3) * .5


@sound('eiton.kagewatari.namidatsu', ja='影が波立つ', en='A shadow ripples', dist=32, vol=.6)
def _(k):
    s = .6
    return sum(mix(s, (sine(glide(.10, 330 + 70 * i, 620 + 90 * i, .04)) * hit(.10, .003, .03), .02 + .085 * i, .8)) for i in range(5)) + bp(noise(s, 3550, .4), 400, 1700) * swell(s, .4) * .5


@sound('eiton.kagewatari.ukabu', ja='影から人が現れる', en='Someone rises from a shadow', dist=36, vol=.6)
def _(k):
    s = .9
    y = mix(s, (numari(.5, 3560, 180, 420), 0, 1.2), (smack(.16, 3561, 280, 2100, .025), .14, 1.1))
    return y + sum(mix(s, (sine(glide(.06, 700 + 130 * (i % 4), 1200 + 160 * (i % 3), .02)) * hit(.06, .001, .016), .22 + .05 * i, .4)) for i in range(9))


@sound('eiton.kagewatari.kiru', ja='影から斬りつける', en='A strike out of the shadow', dist=32)
def _(k):
    s = .6
    return reverb(mix(s, (whoosh(.24, 3570, 600, 3600, .4, .5, .35), 0, 1.6), (metal(.45, 1480, 3571) * .5, .05, .7), (smack(.1, 3572, 400, 3000, .014), .03, .8)), .6, .15)


@sound('eiton.kagemogumi.shizumu', ja='影に溶ける', en='Someone melts into their shadow', dist=20, vol=.6)
def _(k):
    s = .9
    return mix(s, (numari(.7, 3580, 240, 70), 0, 1.0)) + tvf(noise(s, 3581, .7), 160, 1100 - 850 * np.clip(T(s) / .5, 0, 1)) * swell(s, .35) * .6


@sound('eiton.kagemogumi.suberu', ja='影が滑る', en='A shadow glides', loop=True, dist=10, vol=.55)
def _(k):
    L = 3.0
    t = T(L)
    dro = sum(np.sin(2 * np.pi * np.round(f * L) / L * t + p) * g for f, p, g in ((132, 0, .4), (198, 1.3, .3), (265, .4, .16)))
    return dro * (.6 + .4 * np.sin(2 * np.pi * t / 1.5)) * .5 + wrap(L, sum(mix(4, (bp(noise(.5, 3590 + i, .4), 380, 1500) * swell(.5, .5), .1 + .75 * i, .5)) for i in range(4)))


@sound('eiton.kagemogumi.ukabu', ja='影から立ち上がる', en='Someone stands up out of a shadow', dist=28, vol=.6)
def _(k):
    s = .8
    return mix(s, (numari(.5, 3600, 170, 460), 0, 1.3), (whoosh(.3, 3601, 300, 1800, .4, .6, .5), .02, .8)) + sum(mix(s, (sine(glide(.06, 760 + 120 * (i % 3), 1240, .02)) * hit(.06, .001, .016), .2 + .055 * i, .35)) for i in range(8))


@sound('eiton.kagemogumi.fuiuchi', ja='影からの不意打ち', en='A blow from the shadow', dist=32)
def _(k):
    s = .8
    return reverb(mix(s, (whoosh(.2, 3610, 800, 4000, .4, .5, .3), 0, 1.3), (smack(.22, 3611, 420, 3400, .025), .05, 1.8), (metal(.6, 990, 3612) * .7, .05, .9), (thump(.3, 200, 80, .03, .08), .05, 1.1)), .9, .2)


@sound('eiton.kageshuriken.nageru', ja='手裏剣が一枚飛ぶ', en='A single shuriken flies', dist=36)
def _(k):
    s = .9
    t = T(s)
    spin = bp(noise(s, 3620, .1), 1500, 4600) * (.35 + .65 * np.maximum(0, np.sin(2 * np.pi * 27 * t)) ** 2) * env(s, (0, 0), (.03, 1), (.4, .7), (s, 0))
    return mix(s, (whoosh(.25, 3621, 500, 2800, .3, .6, .4), 0, 1.4), (metal(.5, 2050, 3622) * .4, .01, .6)) + spin * 1.1


@sound('eiton.kageshuriken.fueru', ja='地の影が枝分かれする', en='Its shadow splits along the ground', dist=36)
def _(k):
    s = .7
    y = np.zeros(n(s))
    for i, at in enumerate((0, .10, .115, .24, .25, .262, .276, .29, .30)):
        y += mix(s, (tvf(noise(.22, 3630 + i, .3), 320, 900 + 260 * i) * swell(.22, .3), at, .7), (wood(.08, 700 + 60 * i, 3642 + i, .010), at, .5))
    return y


@sound('eiton.kageshuriken.kiru', ja='影の手裏剣が斬り上げる', en='Shadow shuriken slice upward', dist=36, var=3)
def _(k):
    s = .45
    t = T(s)
    spin = bp(noise(s, 3650 + k, .1), 1200, 4200) * (.3 + .7 * np.maximum(0, np.sin(2 * np.pi * 31 * t)) ** 2) * env(s, (0, 0), (.02, 1), (.16, .6), (.34, 0), (s, 0))
    return spin * 1.2 + mix(s, (smack(.1, 3654 + k, 380, 3000, .012), 0, 1.2), (metal(.35, 1500 + 160 * k, 3658 + k) * .45, 0, .8), (thump(.14, 260, 130, .02, .04), 0, .6))


@sound('eiton.kageshuriken.ukeru', ja='手裏剣を受け止める', en='The shuriken is caught', dist=20)
def _(k):
    s = .7
    return reverb(mix(s, (smack(.08, 3670, 500, 2800, .012), 0, 1.6), (metal(.6, 2050, 3671) * .7, .004, 1.0), (wood(.12, 720, 3672, .015), 0, .7), (suzu(2) * .3, .06, .5)), .7, .15)


@sound('eiton.kagenui.nuu', ja='影の糸が地を縫う', en='Shadow thread stitches the ground', dist=32)
def _(k):
    s = .8
    y = np.zeros(n(s))
    for i in range(7):
        y += mix(s, (smack(.06, 3700 + i, 700, 3400, .008), .02 + .075 * i, .8), (bp(noise(.07, 3710 + i, .3), 900, 3000) * swell(.07, .6), .045 + .075 * i, .9), (wood(.07, 420 + 30 * i, 3720 + i, .012), .02 + .075 * i, .6))
    return y


@sound('eiton.kagenui.ochiru', ja='大針が降る', en='A great needle falls', dist=48)
def _(k):
    s = .5
    return mix(s, (whoosh(.42, 3730, 3400, 480, .8, .5, .3), 0, 1.8), (metal(.4, 1760, 3731) * .3, .02, .6))


@sound('eiton.kagenui.tomeru', ja='影が縫い止められる', en='A shadow is pinned fast', dist=56)
def _(k):
    s = 1.3
    return reverb(mix(s, (thump(.4, 230, 82, .03, .10), 0, 1.6), (smack(.16, 3740, 320, 2800, .02), 0, 1.8), (metal(1.2, 1180, 3741) * .8, .01, 1.0), (metal(.9, 1770, 3742) * .4, .015, .7), (suzu(1) * .4, .08, .5)), 1.2, .2)


@sound('eiton.kagenui.hiku', ja='影の糸を引き絞る', en='The shadow thread pulls taut', dist=40)
def _(k):
    s = .7
    t = T(s)
    kishimu = np.sin(2 * np.pi * np.cumsum(260 + 420 * np.clip(t / .3, 0, 1)) / len(t) * s) * (.5 + .5 * np.sign(np.sin(2 * np.pi * 46 * t))) * swell(s, .4) * .35
    return kishimu + mix(s, (whoosh(.3, 3750, 400, 2600, .5, .5, .4), 0, 1.0)) + sum(mix(s, (smack(.07, 3755 + i, 600, 3200, .009), .16 + .045 * i, .9)) for i in range(6))


@sound('eiton.kagenui.taoreru', ja='自らの影に引き倒される', en='Dragged down by their own shadow', dist=40)
def _(k):
    s = .8
    return reverb(mix(s, (thump(.3, 260, 110, .03, .08), 0, .9), (smack(.24, 3760, 380, 2600, .03), 0, 2.2), (numari(.4, 3761, 260, 90), .03, .6)), .7, .15)


@sound('eiton.kageboushi.nobiru', ja='影が三方へ伸びる', en='A shadow stretches three ways', dist=36)
def _(k):
    s = 1.0
    return tvf(noise(s, 3800, .5), 240, 500 + 1700 * np.clip(T(s) / .5, 0, 1)) * swell(s, .45) * .9 + sum(mix(s, (whoosh(.4, 3801 + i, 260, 1500, .4, .5, .5), .05 + .11 * i, .9), (wood(.1, 520 - 60 * i, 3805 + i, .014), .05 + .11 * i, .5)) for i in range(3))


@sound('eiton.kageboushi.okiru', ja='影法師が身を起こす', en='Shadow figures stand up', dist=36)
def _(k):
    s = 1.6
    return reverb(sum(mix(s, (numari(.6, 3810 + i, 130, 330, .6), .16 * i, .7), (whoosh(.5, 3814 + i, 220, 1700, .6, .5, .5), .16 * i, .8), (rim(i) * .5, .42 + .16 * i, .9)) for i in range(3)) + mix(s, (suzu(1) * .35, .8, .6)), 1.2, .2)


@sound('eiton.kageboushi.naguru', ja='影法師が拳を写す', en='A shadow echoes the blow', dist=28, var=3)
def _(k):
    s = .35
    return mix(s, (whoosh(.16, 3820 + k, 420, 2400, .4, .5, .35), 0, 1.1), (smack(.12, 3824 + k, 380, 2700, .016), .03, 2.2), (thump(.14, 300, 160, .02, .04), .03, .35))


@sound('eiton.kageboushi.kagee', ja='影法師が影絵を放つ', en='A shadow casts a silhouette', dist=40)
def _(k):
    s = .8
    return reverb(mix(s, (whoosh(.4, 3830, 260, 2600, .35, .6, .4), 0, 1.7), (voice(.3, glide(.3, 190, 330, .2), ((450, 1.0), (820, .7), (2300, .25)), 3831, .3, .4) * .3, 0, .7), (rim(1), .02, .8)), .8, .18)


@sound('eiton.kageboushi.hajikeru', ja='影絵が弾ける', en='The silhouette bursts', dist=44)
def _(k):
    s = .8
    return reverb(mix(s, (smack(.24, 3840, 260, 2900, .03), 0, 1.8), (thump(.4, 220, 78, .03, .10), 0, 1.4), (numari(.35, 3841, 420, 110), .04, .6)), .8, .16)


@sound('eiton.kageboushi.kabau', ja='影法師が身代わりになる', en='A shadow takes the blow', dist=36)
def _(k):
    s = .9
    return reverb(mix(s, (smack(.16, 3850, 340, 2600, .02), 0, 1.6), (numari(.6, 3851, 380, 70), .03, .9), (wood(.2, 380, 3852, .03), 0, .8)), .7, .16)


@sound('eiton.kageboushi.kaeru', ja='影法師が足もとへ帰る', en='The shadows return to your feet', dist=24, vol=.8)
def _(k):
    s = 1.1
    return tvf(noise(s, 3860, .5), 240, 2000 - 1500 * np.clip(T(s) / .6, 0, 1)) * swell(s, .4) * .8 + mix(s, (numari(.5, 3861, 340, 120), .2, .6), (suzu(1) * .5, .55, .7))


def nyaa(s, f0, f1, f2, seed, tojiru=.7):
    """猫の声: 口を開いて（ニ→ャ→オ）閉じる"""
    t = T(s) / s
    f = np.interp(t, (0, .25, .6, 1), (f0, f1, f1 * .96, f2))
    ph = 2 * np.pi * np.cumsum(f) / len(t) * s
    src = sum(np.sin(ph * k + .3 * k) / k ** .9 for k in range(1, 9)) * (1 + .10 * np.sin(2 * np.pi * 27 * T(s))) + noise(s, seed, .4) * .10
    a = np.interp(t, (0, .3, tojiru, 1), (0, 1, .8, 0))
    return (bp(src, 380, 900) * (1 - a) + bp(src, 800, 2400) * a * 1.2) * np.sin(np.pi * np.clip(t, 0, 1)) ** .6


@sound('eiton.kagenekomata.me', ja='影の中で目が開く', en='Eyes open in the shadow', dist=28, vol=.8)
def _(k):
    s = 1.2
    y = mix(s, (numari(.6, 3900, 170, 90, .6), 0, .7))
    for i in range(3):
        y += mix(s, (wood(.10, 640 + 120 * i, 3902 + i, .012), .08 + .08 * i, .7), (sine(glide(.14, 900 + 160 * i, 1400 + 200 * i, .05)) * hit(.14, .004, .05), .08 + .08 * i, .35))
    return reverb(y + mix(s, (suzu(1) * .3, .42, .6)), .8, .18)


@sound('eiton.kagenekomata.okiru', ja='影猫又が伸びをする', en='Shadow cats yawn and stretch', dist=32)
def _(k):
    s = 1.7
    return reverb(mix(s, (numari(.4, 3910, 160, 380, .5), 0, .7), (nyaa(.9, 330, 520, 300, 3911, .8) * .8, .35, 1.0), (suzu(1) * .5, 1.18, .8), (suzu(2) * .4, 1.27, .6)), .7, .14)


@sound('eiton.kagenekomata.tobu', ja='影猫又が跳びかかる', en='A shadow cat pounces', dist=32)
def _(k):
    s = .7
    return mix(s, (whoosh(.3, 3920, 380, 2200, .4, .5, .4), .2, 1.2), (nyaa(.36, 420, 780, 560, 3921, .6) * .7, .18, .9), (suzu(1) * .4, .22, .6))


@sound('eiton.kagenekomata.kaku', ja='影猫又が引っ掻く', en='A shadow cat scratches', dist=32, var=3)
def _(k):
    s = .35
    y = mix(s, (whoosh(.13, 3930 + k, 900, 4000, .4, .5, .3), 0, .9))
    for i in range(3):
        y += mix(s, (bp(noise(.09, 3934 + 4 * k + i, .1), 1500, 4200) * hit(.09, .002, .03), .03 + .012 * i, 1.0))
    return y + mix(s, (smack(.08, 3950 + k, 420, 2600, .012), .03, .9))


@sound('eiton.kagenekomata.ubau', ja='影猫又が得物を奪う', en='A shadow cat snatches a weapon', dist=32)
def _(k):
    s = .8
    return reverb(mix(s, (smack(.10, 3960, 500, 3000, .012), 0, 1.3), (metal(.5, 1320, 3961) * .5, .01, .7), (nyaa(.3, 520, 640, 600, 3962, .5) * .6, .12, .8), (suzu(2) * .4, .10, .6)), .6, .14)


@sound('eiton.kagenekomata.otosu', ja='影猫又が得物を置く', en='A shadow cat drops its prize', dist=24)
def _(k):
    s = 1.0
    return reverb(mix(s, (metal(.5, 980, 3970) * .5, 0, .8), (wood(.16, 430, 3971, .02), 0, 1.0), (nyaa(.45, 480, 700, 520, 3972, .6) * .6, .22, .8)), .5, .12)


@sound('eiton.kagenekomata.goro', ja='影猫又がくつろぐ', en='A shadow cat settles down', dist=20)
def _(k):
    s = .9
    return mix(s, (nyaa(.4, 460, 560, 400, 3980, .5) * .5, 0, .7), (suzu(1) * .5, .30, .7), (smack(.14, 3981, 260, 1400, .03), .28, .5))


@sound('eiton.kagenekomata.nodo', ja='影猫又が喉を鳴らす', en='A shadow cat purrs', loop=True, dist=12, vol=.7)
def _(k):
    L = 3.0
    t = T(L)
    pul = np.maximum(0, np.sin(2 * np.pi * 25 * t)) ** 3                       # 毎秒25回の喉の震え
    iki = .62 + .38 * np.sin(2 * np.pi * t / 1.5) ** 2                          # 吸って、吐いて
    return wrap(L, (bp(noise(L, 3990, .5), 180, 620) * 1.4 + bp(noise(L, 3991, .3), 700, 1900) * .5) * pul * iki)


# ================================================================ 夜の巨人・星呑み

def sho(s, notes, seed, up=.45, down=.3):
    """笙。細い竹の簧が息で重なる和音。鳴り始めも終わりも息でふくらむ"""
    y = np.zeros(n(s))
    for i, nm in enumerate(notes):
        f = hz(nm) * (1 + .0016 * noise(s, seed + i, 2.0))
        e = env(s, (0, 0), (up * s * (.6 + .5 * i / len(notes)), 1), ((1 - down) * s, .85), (s, 0))
        y += sum(sine(f * h, s, i * .7 + h) * a for h, a in ((1, 1), (2, .55), (3, .42), (4, .16), (5, .18), (7, .07))) * e * (.8 + .2 * wobble(s, 5, 1, seed + 20 + i))
    return y / len(notes)


def hoshikuzu(s, count, seed, lo=1500, hi=5200, first=0.0, dense=1.0):
    """星屑: ばらばらに鳴る小さな鈴"""
    r = np.random.default_rng(seed)
    at = first + (s - first - .5) * np.sort(r.random(count)) ** dense
    return mix(s, *[(bell(r.uniform(lo, hi), .5, seed + i, .16), at[i], r.uniform(.25, .9)) for i in range(count)])


@sound('eiton.hoshinomi.nobiru', ja='影が地平まで伸びる', en='A shadow stretches to the horizon', dist=72)
def _(k):
    s = 1.7
    run = tvf(noise(s, 5100, .7), lo=glide(s, 60, 190, .5), hi=glide(s, 420, 2600, .6)) * swell(s, .42, 1.6, 2.0) * 1.3
    low = sine(glide(s, 48, 92, .8), s) * swell(s, .5, 1.4, 1.8) * 1.1
    return reverb(run + low + hoshikuzu(s, 12, 5101, first=.1) * .35 + mix(s, (shamisen_note(hz('D3'), .9, 0), 0, .8)), 1.8, .28)


@sound('eiton.hoshinomi.tatsu', ja='夜が人の形に立ち上がる', en='Night rises in the shape of a man', dist=160)
def _(k):
    s = 3.0
    y = sine(glide(s, 38, 74, 1.4), s) * env(s, (0, 0), (1.2, 1), (2.2, .7), (s, 0)) * 1.2
    y += voice(s, glide(s, 62, 98, 1.3), ((300, 1), (620, .55), (1100, .2)), 5110, .12, .3) * env(s, (0, 0), (1.4, .8), (2.1, .5), (s, 0)) * .7
    y += tvf(noise(s, 5113, .8), lo=90, hi=glide(s, 320, 1500, 1.0)) * swell(s, .5, 2, 1.8) * .8
    return reverb(mix(s, (y, 0, 1), (odaiko(1), .06, .7), (odaiko(0), 1.38, 1.0)), 2.6, .32)


@sound('eiton.hoshinomi.suu', ja='星と灯りが吸い込まれる', en='Stars and lamplight are drawn in', dist=160)
def _(k):
    s = 1.9
    pull = tvf(noise(s, 5120, .5), lo=glide(s, 180, 700, .8), hi=glide(s, 900, 5200, .8)) * swell(s, .78, 2.4, 4) * .9
    return reverb(pull + hoshikuzu(s, 34, 5121, 1200, 5600, dense=.6) * .6 + sho(s, ('A4', 'B4', 'E5', 'F#5'), 5122, .7, .12) * .55, 2.2, .34)


@sound('eiton.hoshinomi.hiza', ja='巨人が膝をつく', en='The giant kneels', dist=160)
def _(k):
    s = 1.8
    cloth = tvf(noise(s, 5130, .8), lo=70, hi=glide(s, 1500, 380, .6)) * swell(s, .35, 1.6, 1.8)
    return reverb(mix(s, (cloth, 0, 1.0), (odaiko(1), .60, 1.0), (thump(1.0, 74, 34, .12, .45), .60, 1.1), (shaku_line([(0, 'E4', 1.4, 's')], 1) * .28, .1, 1)), 2.2, .28)


@sound('eiton.hoshinomi.sukuu', ja='巨人の両手が地をすくう', en='Giant hands scoop up the earth', dist=160)
def _(k):
    s = 2.6
    drag = bp(noise(s, 5140, .6) * wobble(s, 26, .9, 5141, .2), 110, 1500) * env(s, (0, .1), (.28, 1), (.5, .7), (1.0, .25), (s, 0)) * 1.3
    soil = grains(s, 90, 5142, 500, 3200, (.004, .03)) * env(s, (0, 0), (.3, 1), (1.0, .8), (2.2, .2), (s, 0)) * .7
    lift = sine(glide(s, 40, 96, 1.6), s) * env(s, (0, 0), (.5, .3), (1.6, .9), (s, 0)) * .8
    return reverb(drive(mix(s, (drag, 0, 1), (thump(1.1, 96, 34, .10, .4), .30, 1.3), (smack(.3, 5143, 200, 2400, .05), .30, .8)), 1.7) + soil + lift, 1.8, .24)


@sound('eiton.hoshinomi.umi', ja='胸の中は星の海', en='A sea of stars within its chest', dist=160)
def _(k):
    s = 2.0   # 投げ放つ前の静けさまで
    chord = sho(s, ('A4', 'B4', 'D5', 'E5', 'A5', 'B5'), 5150, .35, .22) * 1.0
    line = mix(s, *[(bell(hz(nm), 1.3, 5151 + i, .5), .22 + i * .12, .85) for i, nm in enumerate(('E5', 'B5', 'A5', 'D6', 'E6', 'B6', 'A6'))])
    return fade(reverb(chord + line * .55 + sine(55, s) * swell(s, .5, 1, 1) * .5, 2.4, .42, tail=False)[:n(s)], .02, .25)


@sound('eiton.hoshinomi.hanatsu', ja='巨人が流星を放つ', en='The giant looses shooting stars', dist=160)
def _(k):
    s = 1.8
    y = mix(s, (whoosh(1.0, 5160, 300, 5200, .22, 1.0, .5), 0, 1.2), (odaiko(1), 0, .9), (kane(0), .02, .35))
    for i in range(7):
        L = .55
        y += mix(s, (sine(glide(L, 2600 - 160 * i, 420, .25), L) * hit(L, .02, .2) * .20 + bp(noise(L, 5170 + i, .2), 1500, 6000) * swell(L, .3, 1, 2) * .30, .06 + i * .09, 1))
    return reverb(y, 1.8, .28)


@sound('eiton.hoshinomi.ryuusei', ja='流星が落ちる', en='A falling star lands', dist=96, var=3)
def _(k):
    s = 1.3
    y = drive(mix(s, (thump(.9, 128 - 12 * k, 40, .05, .26), 0, 1.2), (smack(.25, 5180 + k, 300, 4600, .03), 0, 1.0)), 2.0)
    return reverb(y + grains(s, 60, 5185 + k, 900, 5200) * hit(s, .002, .22) * .6 + mix(s, (metal(.9, 1320 + 210 * k, 5190 + k, .30, .8), .01, .38), (bell(2100 + 330 * k, .8, 5194 + k, .3), .05, .4)), 1.4, .22)


@sound('eiton.hoshinomi.akeru', ja='夜が明ける', en='Day breaks', dist=96)
def _(k):
    s = 3.2
    chord = sho(s, ('D4', 'A4', 'D5', 'E5', 'F#5', 'A5'), 5200, .42, .42) * 1.0
    k1 = mix(s, *[(koto(hz(nm), 1.8, 5210 + i), .30 + i * .15, .8 - .05 * i) for i, nm in enumerate(('D4', 'F#4', 'A4', 'B4', 'D5', 'F#5', 'A5'))])
    wind = bp(noise(s, 5201, .6), 300, 1800) * swell(s, .5, 1.4, 1.4) * .22
    return reverb(chord + k1 * .75 + wind, 2.4, .34)


# ================================================================ 百目

def neba(L, f0, f1, seed, wet=1.0):
    """濡れたまぶたが開く音: 短い泡と、ねばる糸"""
    return sine(glide(L, f0, f1, L * .4), L) * hit(L, .004, L * .3) * .6 + bp(noise(L, seed, .3) * wobble(L, 70, .9, seed + 1, .1), 700, 3600) * swell(L, .25, 1, 2.2) * .7 * wet


@sound('eiton.hyakume.nijimu', ja='墨の闇がにじむ', en='An inky dark seeps in', dist=48)
def _(k):
    s = 1.9
    low = sine(glide(s, 70, 46, .8), s) * swell(s, .35, 1.2, 1.6) * .9
    ooze = tvf(noise(s, 5300, .8), lo=70, hi=glide(s, 260, 1100, .8)) * swell(s, .5, 1.6, 1.6) * 1.1
    drops = mix(s, *[(drop(.3, 900 - 70 * i, 1500 - 90 * i, .0, .04, 5302 + i), .2 + i * .23, .5) for i in range(6)])
    return reverb(low + ooze + drops + mix(s, (shaku_line([(0, 'D4', 1.2, 'm')], 1) * .30, .15, 1)), 1.9, .32)


@sound('eiton.hyakume.hitotsu', ja='目がひとつ開く', en='An eye opens', dist=40)
def _(k):
    s = .8
    return reverb(mix(s, (neba(.26, 260, 520, 5310), 0, 1.2), (shamisen_note(hz('G#4'), .4, 0), .06, .55), (rim(0), .05, .35)), 1.3, .26)


@sound('eiton.hyakume.hyaku', ja='百の目がいっせいに開く', en='A hundred eyes open at once', dist=64)
def _(k):
    s = 1.8
    r = np.random.default_rng(5320)
    wet = mix(s, *[(neba(r.uniform(.10, .22), r.uniform(200, 420), r.uniform(460, 1100), 5321 + i), float(np.abs(r.normal(0, .075))), r.uniform(.25, .6)) for i in range(26)])
    # 不揃いの弦をかき鳴らす、背筋の寒くなる和音
    saw_ = mix(s, *[(shamisen_note(hz(nm), 1.2, 0), .010 * i, .60) for i, nm in enumerate(('G#3', 'A3', 'D4', 'D#4', 'G#4', 'A4'))])
    return reverb(drive(mix(s, (odaiko(1), 0, 1.1)) + wet, 1.5) + saw_ * .8, 1.8, .30)


@sound('eiton.hyakume.kodou', ja='見られている', en='You are being watched', dist=36, var=2)
def _(k):
    s = .8
    return lp(mix(s, (thump(.4, 78 - 4 * k, 40, .05, .10, 1.4), 0, 1.0), (thump(.4, 66 - 4 * k, 36, .05, .09, 1.3), .19, .7)), 320) + mix(s, (neba(.09, 420, 620, 5350 + k, .8), .36, .16))


@sound('eiton.hyakume.hari', ja='黒い涙の針が飛ぶ', en='A black tear darts', dist=36, var=3)
def _(k):
    s = .6
    return reverb(mix(s, (whoosh(.22, 5360 + k, 900, 6500, .30, .5, 1.0), 0, .9), (drop(.2, 1500 + 160 * k, 700, 0, .03, 5364 + k), 0, .6), (smack(.12, 5367 + k, 900, 5200, .010), .15, .9), (wood(.15, 820 + 60 * k, 5370 + k, .02), .15, .5)), .8, .16)


@sound('eiton.hyakume.tojiru', ja='百の目が閉じる', en='A hundred eyes close', dist=48)
def _(k):
    s = 1.3
    r = np.random.default_rng(5380)
    y = mix(s, *[(neba(.10, r.uniform(500, 900), r.uniform(180, 300), 5381 + i, .7), .26 * r.random(), r.uniform(.25, .5)) for i in range(20)])
    return reverb(y + mix(s, (tvf(noise(.7, 5399, .7), lo=60, hi=glide(.7, 1800, 160, .2)) * swell(.7, .3, 1, 2), .04, .9), (chudo(0), .28, .7)), 1.6, .30)


@sound('eiton.hyakume.oome', ja='真後ろで大きな目が開く', en='One vast eye opens right behind', dist=80)
def _(k):
    s = 2.0
    y = neba(.7, 90, 240, 5400) * 1.1
    moan = voice(s, glide(s, 58, 84, .7), ((260, 1), (520, .6), (950, .25)), 5402, .2, .35) * env(s, (0, 0), (.5, 1), (1.2, .7), (s, 0)) * .8
    return reverb(mix(s, (y, 0, 1), (moan, 0, 1), (odaiko(0), .04, .8), (shamisen_note(hz('D3'), 1.4, 0), .30, .7), (shamisen_note(hz('D#3'), 1.4, 0), .33, .6)), 2.0, .32)


@sound('eiton.hyakume.mabataki', ja='大目が瞬く', en='The vast eye blinks', dist=80)
def _(k):
    s = 1.5
    y = drive(mix(s, (thump(1.0, 118, 32, .07, .34), .10, 1.4), (smack(.35, 5410, 160, 2600, .05), .09, 1.1), (neba(.3, 300, 90, 5411), 0, .9)), 2.0)
    return reverb(y + mix(s, (wood(.4, 190, 5413, .08), .10, .7)), 1.6, .24)


# ================================================================ 障子影

@sound('eiton.shoujikage.suberu', ja='障子がすべる', en='A paper screen slides', dist=36, var=2)
def _(k):
    s = .34
    # 蝋を引いた敷居を木が走る: 低い唸りと、かすれた高み
    run = bp(noise(s, 5500 + k, .5) * wobble(s, 46, .7, 5502 + k, .3), 240, 1500) * 1.2 + bp(noise(s, 5504 + k, .2), 2400, 6400) * .5
    return run * env(s, (0, 0), (.03, .5), (.15, 1), (.20, .7), (.24, 0), (s, 0)) + mix(s, (wood(.1, 420 + 30 * k, 5506 + k, .02), 0, .35))


@sound('eiton.shoujikage.tan', ja='障子がぴしゃりと閉まる', en='A paper screen slams shut', dist=44, var=2)
def _(k):
    s = .8
    y = mix(s, (wood(.22, 330 + 24 * k, 5510 + k, .035), 0, 1.3), (wood(.16, 760 + 40 * k, 5512 + k, .018), .002, .9), (thump(.25, 150, 74, .02, .06), 0, .8), (smack(.10, 5514 + k, 900, 4600, .008), 0, .7))
    # 張った紙が震える
    kami = bp(noise(.3, 5516 + k, .4), 180, 900) * hit(.3, .002, .06)
    return reverb(y + mix(s, (kami, .004, .7)), .7, .16)


@sound('eiton.shoujikage.tomoru', ja='障子の内に灯がともる', en='A lamp is lit behind the paper', dist=36)
def _(k):
    s = 2.0
    hi = mix(s, (bp(noise(.5, 5520, .6), 500, 3200) * swell(.5, .22, 1.2, 2.4), 0, .9), (lp(noise(.7, 5521, .8), 300) * swell(.7, .3, 1, 2), .05, .9))
    return reverb(hi + mix(s, (shamisen_note(hz('D4'), 1.3, 0), .26, .75), (shamisen_note(hz('D#4'), 1.1, 0), .52, .55), (chudo(0), .27, .35)), 1.5, .26)


@sound('eiton.shoujikage.kiru', ja='影が斬る', en='A shadow cuts', dist=44, var=3)
def _(k):
    s = .8
    saku = bp(noise(.16, 5530 + k, .15), 1300, 8200) * env(.16, (0, 0), (.02, 1), (.09, .6), (.16, 0))
    y = mix(s, (whoosh(.20, 5532 + k, 700, 5200, .35, .5, 1.0), 0, .8), (saku, .055, 1.0), (paper(.22, 5534 + k, 200, 3400), .06, .9), (thump(.2, 170, 66, .02, .06), .055, .9), (rim(0), .055, .5))
    return reverb(y, .9, .18)


@sound('eiton.shoujikage.hajikeru', ja='影が弾ける', en='The shadow bursts', dist=48)
def _(k):
    s = 1.3
    r = np.random.default_rng(5540)
    d = mix(s, *[(drop(.12, r.uniform(300, 900), r.uniform(900, 1800), 0, .02, 5541 + i), .02 + .30 * r.random() ** 1.6, r.uniform(.2, .6)) for i in range(16)])
    return reverb(drive(mix(s, (odaiko(1), 0, 1.0), (smack(.3, 5560, 200, 2600, .04), 0, 1.1)), 1.6) + d, 1.3, .24)


@sound('eiton.shoujikage.kesu', ja='灯が消える', en='The lamp goes out', dist=32)
def _(k):
    s = .7
    return bp(noise(s, 5570, .6), 260, 2400) * env(s, (0, 0), (.02, 1), (.09, .55), (.30, .12), (s, 0)) * 1.3 + lp(noise(s, 5571, .9), 200) * hit(s, .01, .10)


@sound('eiton.shoujikage.aku', ja='障子がいっせいに開く', en='Every screen flies open', dist=52)
def _(k):
    s = 1.3
    run = bp(noise(.26, 5580, .4), 260, 3600) * swell(.26, .75, 1.6, 1)
    y = mix(s, (run, 0, 1.2), *[(wood(.24, f, 5581 + i, .035), .13 + .012 * i, 1.0) for i, f in enumerate((300, 352, 326, 390))], (chudo(1), .14, .9), (smack(.12, 5590, 700, 4200, .01), .14, .8))
    return reverb(y, 1.1, .20)


@sound('eiton.shoujikage.chin', ja='鍔が鳴る', en='A sword guard clicks home', dist=44)
def _(k):
    s = 1.6
    suru = bp(noise(.16, 5600, .2), 2600, 7600) * swell(.16, .8, 1.4, 1)
    return reverb(mix(s, (suru, 0, .35), (metal(1.2, 2350, 5601, .30), .15, .9), (metal(.5, 3900, 5602, .10), .15, .5), (wood(.1, 980, 5603, .012), .148, .9)), 1.8, .28)


# ================================================================ 影切り鋏

@sound('eiton.kagekiri.hiraku', ja='大鋏が口を開ける', en='Great scissors open wide', dist=36)
def _(k):
    s = .9
    suru = bp(noise(.30, 5700, .25), 2200, 7800) * swell(.30, .7, 1.6, 1.2)
    y = mix(s, (suru, 0, .8), (metal(.7, 1650, 5701, .16), .10, .5), (whoosh(.45, 5702, 260, 1900, .6, .8, .5), .08, .9), (lp(noise(.4, 5703, .7), 420) * swell(.4, .6, 1.4, 1), .10, .8))
    return reverb(y, .9, .16)


@sound('eiton.kagekiri.shakin', ja='大鋏が影を断つ', en='Great scissors snip a shadow away', dist=48)
def _(k):
    s = 1.5
    # シャ: 二枚の刃が根元から先へ擦れ合い、だんだん高くなる / キン: 先が合って鳴る
    m = n(.075)
    f = np.linspace(2600, 6800, m)
    sha = np.sin(2 * np.pi * np.cumsum(f) / SR) * noise(.075, 5710, .1)[:m] * 1.4 + bp(noise(.075, 5711, .1), 3000, 9000)[:m]
    sha = sha * np.linspace(.25, 1, m) ** 1.3
    y = mix(s, (sha, 0, 1.0), (metal(1.2, 2900, 5712, .26), .072, 1.0), (metal(.9, 4350, 5713, .15), .074, .6), (thump(.22, 190, 78, .015, .05), .070, 1.1), (paper(.20, 5714, 260, 4200), .078, .7), (rim(1), .070, .7))
    return reverb(y, 1.2, .20)


@sound('eiton.kagekiri.hagasu', ja='影が地面から剥がれる', en='A shadow peels off the ground', dist=36)
def _(k):
    s = 1.3
    r = np.random.default_rng(5720)
    peri = sum(mix(s, (bp(noise(.05, 5721 + i, .3), 300 + 40 * i, 3400) * hit(.05, .002, .012), .01 + i * .028, .5 + .3 * r.random())) for i in range(13))
    hira = sum(mix(s, (bp(noise(.11, 5740 + i, .4), 240, 2000) * hit(.11, .012, .03), .42 + i * .14, .8 - .12 * i)) for i in range(5))
    return reverb(peri + hira + mix(s, (whoosh(.8, 5750, 200, 1300, .45, .7, .5), .30, .6)), .9, .15)


@sound('eiton.kagekiri.oru', ja='影を折りたたむ', en='A shadow is folded', dist=20, var=3)
def _(k):
    s = .34
    return mix(s, (paper(.24, 5760 + k, 150, 3600) * env(.24, (0, 0), (.02, .8), (.12, 1), (.24, 0)), 0, .9), (smack(.05, 5764 + k, 700, 3600, .008), .13, .7), (thump(.12, 240, 130, .01, .03), .13, .5))


@sound('eiton.kagekiri.shimau', ja='影を懐へしまう', en='A shadow is tucked away', dist=20)
def _(k):
    s = .55
    kinu = bp(noise(.22, 5770, .5), 500, 3000) * swell(.22, .55, 1.4, 1.4)
    return mix(s, (kinu, 0, .7), (thump(.16, 160, 88, .012, .04), .20, 1.0), (smack(.06, 5771, 300, 1600, .012), .20, .6))


@sound('eiton.kagekiri.hirogeru', ja='影を振って広げる', en='A shadow is shaken open', dist=36)
def _(k):
    s = 1.0
    basa = lambda sd: mix(.3, (smack(.10, sd, 260, 3200, .02), 0, 1.0), (bp(noise(.26, sd + 1, .4), 200, 2200) * hit(.26, .004, .06), .004, 1.1), (thump(.18, 150, 80, .015, .04), 0, .7))
    return reverb(mix(s, (paper(.12, 5780, 220, 4600), 0, .7), (basa(5781), .09, 1.1), (whoosh(.45, 5784, 280, 2300, .45, .9, .6), .28, 1.0)), .8, .15)


@sound('eiton.kagekiri.tatsu', ja='影が持ち主の前に立つ', en='The shadow stands before its owner', dist=36)
def _(k):
    s = 1.1
    nobi = np.sin(2 * np.pi * np.cumsum(np.geomspace(62, 148, n(.5))) / SR) * swell(.5, .8, 1.5, .8)
    return reverb(mix(s, (thump(.3, 120, 52, .02, .09), 0, 1.0), (drop(.2, 420, 900, 0, .04, 5790), .02, .5), (nobi, .10, .7), (bp(noise(.45, 5791, .6), 180, 1100) * swell(.45, .8, 1.6, .8), .10, .7)), 1.0, .22)


@sound('eiton.kagekiri.naguru', ja='影が持ち主を殴る', en='The shadow punches its owner', dist=52)
def _(k):
    s = 1.4
    y = mix(s, (thump(.5, 170, 44, .03, .14), 0, 1.5), (smack(.18, 5800, 260, 3600, .022), 0, 1.3), (odaiko(1), .004, .8), (drop(.18, 700, 260, 0, .04, 5801), .05, .4))
    return reverb(drive(y, 1.8), 1.0, .18)


@sound('eiton.kagekiri.modoru', ja='影が足もとへ帰る', en='The shadow returns to its owner', dist=24)
def _(k):
    s = .8
    return reverb(mix(s, (bp(noise(.5, 5810, .6), 200, 1300) * swell(.5, .7, 1.6, 1), 0, .8), (drop(.16, 300, 640, 0, .04, 5811), .34, .7), (thump(.2, 110, 70, .02, .05), .36, .7)), .9, .2)


# ================================================================ 影時計

@sound('eiton.kagedokei.kizamu', ja='地に刻みが浮かぶ', en='Hour marks cut into the ground', dist=36)
def _(k):
    s = 1.1
    kari = [(mix(.12, (bp(noise(.09, 5900 + i, .3), 900 + 90 * i, 5200) * hit(.09, .001, .014), 0, .9), (wood(.1, 520 + 34 * i, 5920 + i, .02), 0, .6)), .02 + .030 * i, .55 + .03 * i) for i in range(12)]
    return reverb(mix(s, *kari, (thump(.3, 110, 60, .02, .08), .36, .5)), .8, .16)


@sound('eiton.kagedokei.kachi', ja='影の針がカチと進む', en='The shadow hand ticks forward', dist=40, var=2)
def _(k):
    s = .7
    # 大きな木の歯車が一つ落ちる: 爪が外れる音と、受ける音
    return reverb(mix(s, (wood(.08, 1500 + 120 * k, 5940 + k, .010), 0, .8), (metal(.25, 2700 + 160 * k, 5942 + k, .03), .004, .35), (wood(.25, 410 + 26 * k, 5944 + k, .035), .042, 1.3), (thump(.2, 150, 82, .015, .05), .042, .9), (rim(1), .042, .5)), .9, .2)


@sound('eiton.kagedokei.mawaru', ja='影の針が一気に回る', en='The shadow hand whirls around', dist=52)
def _(k):
    s = 1.0
    # 歯車がほどけて、カチカチカチ…と詰まって行き、風の唸りになる
    ts = [.5 * (1 - (1 - i / 15) ** 1.0) ** .62 for i in range(16)]
    kachi = [(wood(.06, 900 + 40 * i, 5950 + i, .010), t, .55 + .02 * i) for i, t in enumerate(ts)]
    return reverb(mix(s, (whoosh(.72, 5970, 170, 2600, .80, 1.0, .7, 2.6, 1.6), 0, 1.4), *kachi, (lp(noise(.66, 5971, .8), 260) * swell(.66, .82, 2.0, 1), 0, 1.0)), .8, .14)


@sound('eiton.kagedokei.kane', ja='時の鐘が鳴る', en='The hour bell tolls', dist=64)
def _(k):
    s = 3.2
    return reverb(mix(s, (bell(196, 3.0, 5980, 1.3), 0, 1.0), (bell(98, 3.0, 5981, 1.6), 0, .7), (thump(.3, 130, 62, .02, .08), 0, .9), (wood(.2, 300, 5982, .03), 0, .8)), 2.2, .26)


@sound('eiton.kagedokei.hane', ja='影の針が跳ね起きる', en='The shadow hand springs upright', dist=44)
def _(k):
    s = 1.0
    m = n(.55)
    f = np.geomspace(74, 176, m) * (1 + .05 * np.sin(2 * np.pi * 17 * np.arange(m) / SR) * np.linspace(1, 0, m))
    bane = np.sign(np.sin(2 * np.pi * np.cumsum(f) / SR)) * np.exp(-np.arange(m) / SR * 5.5)
    return reverb(mix(s, (lp(bane, 1500), 0, .8), (whoosh(.34, 5990, 320, 3200, .5, .9, .8), 0, .9), (thump(.2, 140, 80, .015, .05), 0, .7)), .9, .18)


@sound('eiton.kagedokei.taoreru', ja='影の針が倒れて地を割る', en='The shadow hand crashes down', dist=60)
def _(k):
    s = 1.8
    r = np.random.default_rng(6000)
    ishi = [(bp(noise(.07, 6001 + i, .3), 400, 3600) * hit(.07, .001, .012), .06 + .55 * r.random() ** 1.5, .3 + .3 * r.random()) for i in range(14)]
    y = mix(s, (smack(.25, 6020, 180, 5200, .03), 0, 1.4), (thump(.8, 120, 34, .04, .22), 0, 1.6), (odaiko(1), 0, .8), (metal(.7, 1300, 6021, .10), .002, .3))
    return reverb(drive(y, 1.7) + mix(s, *ishi), 1.2, .2)


# ================================================================ 影結び

@sound('eiton.kagemusubi.nobiru', ja='影の裾が紐になって伸びる', en='Shadow hems stretch into cords', dist=36)
def _(k):
    s = .8
    kinu = bp(noise(.5, 6050, .5), 260, 2200) * swell(.5, .7, 1.6, 1)
    nobi = np.sin(2 * np.pi * np.cumsum(np.geomspace(150, 330, n(.42))) / SR) * swell(.42, .8, 1.4, 1)
    return reverb(mix(s, (kinu, 0, .9), (nobi, .04, .35), (whoosh(.45, 6051, 220, 1500, .6, .7, .5), 0, .7)), .7, .14)


@sound('eiton.kagemusubi.musubu', ja='影がきゅっと結ばれる', en='The shadows are tied in a bow', dist=36)
def _(k):
    s = .9
    m = n(.20)
    kyu = np.sin(2 * np.pi * np.cumsum(np.geomspace(420, 1150, m)) / SR) * (.6 + .4 * np.sign(np.sin(2 * np.pi * 58 * np.arange(m) / SR))) * swell(.20, .75, 1.3, 1)
    return reverb(mix(s, (kyu, 0, .55), (bp(noise(.22, 6060, .4), 500, 3400) * swell(.22, .8, 1.5, 1), 0, .8), (thump(.2, 200, 96, .012, .05), .19, 1.1), (rim(0), .19, .6), (smack(.08, 6061, 500, 3000, .012), .19, .7)), .8, .16)


@sound('eiton.kagemusubi.hiku', ja='結ばれた影に引かれる', en='The tied shadow yanks', dist=32, var=2)
def _(k):
    s = .5
    return reverb(mix(s, (bp(noise(.10, 6070 + k, .4), 300, 2000) * hit(.10, .004, .03), 0, .9), (thump(.25, 170 + 14 * k, 70, .018, .07), .01, 1.2), (drop(.12, 240, 420 + 40 * k, 0, .03, 6072 + k), .02, .5)), .6, .12)


@sound('eiton.kagemusubi.hodokeru', ja='影がぱちんと戻る', en='The shadows snap back', dist=40)
def _(k):
    s = .9
    shu = bp(noise(.12, 6080, .3), 600, 4200) * swell(.12, .8, 1.6, 1)
    pachi = lambda sd: mix(.25, (smack(.09, sd, 900, 6200, .007), 0, 1.2), (thump(.16, 230, 100, .01, .04), 0, .8))
    return reverb(mix(s, (shu, 0, .7), (pachi(6081), .11, 1.0), (pachi(6084), .145, .9), (thump(.3, 120, 60, .02, .08), .16, .7)), .7, .14)
