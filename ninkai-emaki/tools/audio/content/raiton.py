"""雷遁"""
from dsp import *
from nksound import sound
from parts import bell, drop, koto, metal, paper, smack, thump, whoosh


def tear(s, seed, dens=900, tau=.05, hi=11000):
    """空気が裂ける: 密な不規則の衝撃列"""
    d = grains(s, dens * np.exp(-T(s) / tau) + 14 * np.exp(-T(s) / (tau * 5)), seed, 1400, hi, (.0003, .003), (.4, 1))
    return d + hp(noise(s, seed + 1), 1500) * hit(s, .0002, tau * .4) * wobble(s, 120, .95, seed + 2) * 1.6


def thunder(s, seed, size=1.0):
    t = T(s)
    r = rng(seed)
    crackle = tear(s, seed, 1400, .055) * 1.25
    body = tvf(noise(s, seed + 3, .8), None, 300 + 6800 * np.exp(-t / .07) + 1100 * np.exp(-t / .4)) * hit(s, .001, .20 * size, .02) * 2.4
    sub = sine(glide(s, 96, 27, .16)) * hit(s, .003, .42 * size, .04) * 1.5
    roll = np.zeros(len(t))
    for i in range(9):  # 遠くへ転がっていく雷鳴
        at = r.uniform(.12, s * .72)
        L = r.uniform(.5, 1.3)
        roll += mix(s, (lp(noise(L, seed + 20 + i, 1.7), r.uniform(90, 260)) * swell(L, r.uniform(.15, .4), 1.2, 1.6) * 4.6, at, r.uniform(.35, 1) * np.exp(-at / (s * .42))))
    return reverb(drive(squash(crackle + body + sub, .8) * 1.35 + roll, 2.2), 2.6, .20, hi=2600)


@sound('raiton.spark', ja='雷が散る', en='Lightning sparks', var=4)
def _(k):
    s = .28
    return tear(s, 1200 + 10 * k, 700, .035) + drive(saw(118 + 9 * k, s) * wobble(s, 60, 1, 1205 + k), 4) * hit(s, .001, .05) * .35


@sound('raiton.bolt', ja='稲妻が走る', en='Lightning strikes', var=3, dist=48)
def _(k):
    return thunder(1.9, 1240 + 40 * k, .6)


@sound('raiton.tenrai_kannari.swing', ja='雷を掲げた手を振り下ろす', en='Hand swings down the lightning', dist=32)
def _(k):
    s = .7
    return drive(whoosh(s, 1380, 380, 3400, .45, .9, .5) + tear(s, 1390, 260, .3) * .4 * swell(s, .5), 1.4)


@sound('raiton.tenrai_kannari.strike', ja='天雷が落ちる', en='Heavenly thunder crashes down', dist=128, dens=3.4)
def _(k):
    s = 5.2
    # 天が裂ける一撃: 裂け目の高い音、胸を打つ胴、大太鼓の皮、遠くへ転がる尾
    split = bp(noise(.5, 1480, .2), 900, 9000) * hit(.5, .0004, .040) * 2.2
    body = drive(sine(glide(1.4, 165, 46, .10)) * hit(1.4, .0008, .34) * 2.2 + bp(noise(1.4, 1481, .8), 140, 1500) * hit(1.4, .001, .16) * 2.0, 2.2)
    skin = modes(1.8, 58 * np.array([1, 1.59, 2.14, 2.65, 3.16, 4.1]), [.60, .34, .22, .15, .10, .06], [1, .7, .5, .35, .25, .15], 1482, bend=.4, bend_tau=.05)
    return mix(s, (thunder(s, 1400, 1.5), 0, 1), (split, 0, 1), (body, .004, 1), (skin, .004, 1.3), (thunder(1.6, 1470, .7), .16, .5), (thunder(2.2, 1475, .9), .62, .35))


@sound('raiton.tenrai_kannari.drum', ja='雷神の太鼓', en="Thunder god's drum", var=3, dist=48)
def _(k):
    s = 1.3
    f = [66, 70, 75][k]
    skin = modes(s, f * np.array([1, 1.59, 2.14, 2.65, 3.16]), [.42, .22, .15, .10, .07], [1, .55, .38, .25, .16], k, bend=.35, bend_tau=.045)
    return reverb(drive(skin * 1.5 + bp(noise(s, 1500 + k, .4), 250, 2600) * hit(s, .0006, .016) * 1.2 + tear(s, 1510 + 9 * k, 500, .06) * .45, 1.8), 1.0, .18)


# ---------------------------------------------------------------- 静電

def snap(s, seed, f=2100, tau=.012):
    """静電気の「ぱちっ」: 乾いた一発と、指先の皮膚を打つ短い胴"""
    return bp(noise(s, seed, .15), 1300, 7800) * hit(s, .0002, tau) * 2.4 + modes(s, f * np.array([1, 1.63, 2.4]), [.012, .008, .005], [1, .6, .4], seed) * .9 + bp(noise(s, seed + 1, .5), 280, 1100) * hit(s, .0004, tau * 1.7) * 1.5


@sound('raiton.seiden.zap', ja='静電気が弾ける', en='Static snaps', var=4)
def _(k):
    s, r = .62, rng(2000 + k)
    y = mix(s, (snap(.2, 2010 + 7 * k, r.uniform(1700, 2500)), 0, .55), (snap(.22, 2040 + 7 * k, r.uniform(1500, 2200), .017), .095, 1.15))
    # 松葉の火花: だんだんまばらになる爆ぜ
    pine = grains(s, 190 * np.exp(-np.maximum(0, T(s) - .1) / .16) * (T(s) > .1), 2070 + k, 1800, 8200, (.0008, .006), (.25, 1)) * .8
    hum = drive(saw(172 + 14 * k, s, k) * wobble(s, 70, 1, 2090 + k), 3) * env(s, (0, .3), (.1, 1), (.2, .25), (s, 0)) * .16
    return y + pine + bp(hum, 200, 3000)


@sound('raiton.seiden.wet', ja='濡れた体に電気が走る', en='Current runs through soaked body', var=2)
def _(k):
    s = .95
    y = mix(s, (snap(.2, 2110 + 7 * k, 1500), 0, .6), (snap(.3, 2120 + 7 * k, 1250, .026), .095, 1.3))
    fizz = tvf(noise(s, 2130 + k), 900, 2600 + 4200 * np.exp(-T(s) / .2)) * env(s, (0, 0), (.1, 1), (.35, .4), (s, 0)) * wobble(s, 90, .8, 2140 + k) * .9
    buzz = bp(drive(saw(128 + 10 * k, s, k) * wobble(s, 46, 1, 2150 + k), 4), 220, 2600) * env(s, (0, .2), (.1, 1), (.4, .5), (s, 0)) * .45
    drips = sum(drop(s, 700 + 260 * i, 1500 + 300 * i, .34 + .11 * i, .03, i) for i in range(3)) * .22
    return y + fizz + buzz + drips


# ---------------------------------------------------------------- 雷針

@sound('raiton.raishin.throw', ja='雷の針が飛ぶ', en='Lightning needles fly', var=3)
def _(k):
    s = .5
    y = np.zeros(n(s))
    for i in range(3):  # 3本がわずかにずれて空気を縫う
        L = .30
        f = (3400 + 420 * i + 160 * k) * np.exp(-T(L) / .30)
        zip_ = tvf(noise(L, 2200 + 10 * k + i, .1), f * .62, f * 1.5) * swell(L, .16, 1.2, 2.4) + sine(f * .5) * swell(L, .14, 1, 3) * .30
        y += mix(s, (zip_, .012 + .026 * i, .9 - .12 * i))
    return y * 1.2 + metal(s, 1850 + 130 * k, 2230 + k, .10, 1) * hit(s, .001, .09) * .30 + bp(noise(s, 2240 + k, .5), 260, 1300) * swell(s, .16, 1.4, 3) * .9 + tear(s, 2250 + 9 * k, 260, .05) * .35


@sound('raiton.raishin.stick', ja='雷の針が刺さる', en='Lightning needle pierces', var=4)
def _(k):
    s = .55
    tick = bp(noise(s, 2300 + k, .3), 700, 5200) * hit(s, .0003, .009) * 2.2 + sine(glide(s, 420 + 40 * k, 190, .02)) * hit(s, .0006, .035) * .9
    # 柄が震える「びぃん」
    ring = metal(s, 1240 + 170 * k, 2310 + k, .16, .8, 6) * (1 + .7 * np.sin(2 * np.pi * (31 + 3 * k) * T(s))) * hit(s, .001, .17) * .55
    return tick + ring + grains(s, 120 * np.exp(-T(s) / .1), 2320 + k, 2200, 8000, (.0005, .004)) * .5


@sound('raiton.raishin.sew', ja='雷の糸が締まる', en='Lightning thread pulls tight', var=2)
def _(k):
    s = .95
    x = T(s)
    # 糸が巻き取られて高くなり、ぴんと張って唸る
    reel = tvf(noise(s, 2400 + k, .2), 500 + 2600 * np.minimum(1, x / .2) ** 2, 1500 + 5200 * np.minimum(1, x / .2) ** 2) * env(s, (0, .1), (.19, 1), (.22, .1), (s, 0)) * wobble(s, 60, .7, 2410 + k)
    taut = np.zeros(n(s))
    for i, f in enumerate((311, 466, 622)):
        p = pluck(f * (1 + .02 * k), s - .2, .994, .8, .09, 2420 + i, buzz=.5)
        taut += mix(s, (p, .2 + .012 * i, .75 - .15 * i))
    return reel * 1.1 + taut + mix(s, (tear(.5, 2430 + k, 700, .06), .2, .9))


# ---------------------------------------------------------------- 雷槍

def _loop(sec, fn):
    x = fn(sec + .4)
    return loop(x, .4)

def ground_run(s, seed, tau=.16, lo=260, hi=3400):
    """地を走る放電: 太い唸りが細かく途切れながら遠のく"""
    g = drive(saw(92, s, seed) + .7 * saw(139, s, seed + 1), 5) * np.clip(wobble(s, 38, 1, seed + 2) * 1.5 - .3, 0, 1)
    return bp(g, lo, hi) * hit(s, .002, tau, .02) * 1.1 + tear(s, seed + 3, 620, tau * .7, 8200) * .7


@sound('raiton.raiyari.charge', ja='雷の槍を練る', en='Lightning lance forms', loop=True, vol=.8)
def _(k):
    def f(s):
        t = T(s)
        coil = drive(saw(110, s) + .8 * saw(165.4, s) + .5 * saw(220.9, s), 3) * (.7 + .3 * np.sin(2 * np.pi * 6 * t))
        return bp(coil, 260, 2400) * .42 + grains(s, 46, 2500, 1500, 6800, (.0008, .008)) * .75 + bp(noise(s, 2501), 1600, 5200) * wobble(s, 24, .9, 2502) * .16
    return _loop(3.0, f)


@sound('raiton.raiyari.ready', ja='槍の鎌刃が開く', en='Lance blades snap open')
def _(k):
    s = .8
    return metal(s, 880, 2510, .28, 1.1) * .8 + mix(s, (metal(.6, 1320, 2511, .22, 1), .035, .6), (snap(.2, 2512, 1500), 0, .8)) + bp(noise(s, 2513, .3), 900, 4200) * swell(s, .05, 1, 3) * .6


@sound('raiton.raiyari.throw', ja='雷の槍が放たれる', en='Lightning lance is hurled', var=2, dist=48)
def _(k):
    s = 1.1
    x = T(s)
    crack = tear(s, 2520 + 9 * k, 1500, .04) * 1.2 + bp(noise(s, 2521 + k, .4), 320, 1500) * hit(s, .0008, .07) * 2.2
    body = drive(sine(glide(s, 520, 185, .06)) * hit(s, .001, .10), 2.4) * .55
    # 空へ抜けていく尾
    fly = tvf(noise(s, 2530 + k, .3), 900 * np.exp(-x / .5), 5200 * np.exp(-x / .42) + 500) * hit(s, .004, .26, .03) * .9
    hum = bp(drive(saw(196 * np.exp(-x / 1.6), s, k), 4), 260, 2600) * hit(s, .004, .22) * np.clip(wobble(s, 52, 1, 2533 + k), 0, 1) * .55
    return drive(squash(crack + body + fly + hum, .8), 1.4)


@sound('raiton.raiyari.pierce', ja='雷の槍が貫く', en='Lance runs through', var=2)
def _(k):
    s = .6
    return smack(s, 2540 + k, 420, 3600, .018) * 1.4 + sine(glide(s, 520, 130, .035)) * hit(s, .0008, .06) * 1.1 + metal(s, 720 + 60 * k, 2545 + k, .12, .8) * .4 + tear(s, 2550 + 9 * k, 900, .05) * .9


@sound('raiton.raiyari.land', ja='雷が地を走る', en='Lightning rakes the ground', var=2, dist=48)
def _(k):
    s = 1.7
    boom = bp(noise(s, 2560 + k, .7), 150, 1300) * hit(s, .001, .12) * 2.6 + sine(glide(s, 210, 58, .07)) * hit(s, .001, .20) * 1.1
    stone = grains(s, 95 * np.exp(-T(s) / .28), 2565 + k, 350, 2600, (.004, .03), (.2, 1)) * .8
    return reverb(drive(squash(tear(s, 2570 + 9 * k, 1500, .06) * 1.1 + boom + ground_run(s, 2580 + k, .30) * 1.0 + stone, .8), 1.7), 1.2, .13, hi=3200)


@sound('raiton.raiyari.shatter', ja='雷の槍が砕ける', en='Lightning lance shatters', var=2, dist=40)
def _(k):
    s = 1.3
    glass = sum(mix(s, (metal(.5, f, 2590 + i + 10 * k, .10, 1.1, 6), .012 * i, .5)) for i, f in enumerate((1180, 1570, 2090, 2630)))
    return reverb(glass + tear(s, 2600 + 9 * k, 1200, .05) + bp(noise(s, 2605 + k, .5), 240, 1500) * hit(s, .001, .08) * 1.8 + ground_run(s, 2610 + k, .20) * .8, .9, .10, hi=4200)


# ---------------------------------------------------------------- 連鎖雷

def links(s, seed, count, spread, base=1500):
    """鎖の輪が鳴る"""
    r = rng(seed)
    return sum(mix(s, (metal(.22, base * r.uniform(.8, 1.5), seed + i, r.uniform(.02, .06), 1, 6), r.uniform(0, spread), r.uniform(.3, 1))) for i in range(count))


@sound('raiton.rensarai.hop', ja='雷が跳ぶ', en='Lightning leaps', var=4, dist=32)
def _(k):
    s = .75
    f = 1 + .05 * k
    zap = tear(s, 2700 + 9 * k, 1100, .045) * .9 + bp(noise(s, 2705 + k, .4), 380, 1700) * hit(s, .001, .045) * 1.9
    leap = bp(drive(saw(glide(s, 620 * f, 190 * f, .06), s, k), 4), 300, 3200) * hit(s, .001, .10) * .6
    return zap + leap + links(s, 2710 + 20 * k, 8, .22) * .34


@sound('raiton.rensarai.haul', ja='雷の鎖が張り詰める', en='Lightning chain hauls taut', dist=40)
def _(k):
    s = 1.3
    drag = links(s, 2800, 22, .17, 1100) * .45
    taut = mix(s, (metal(1.0, 392, 2830, .30, .9), .17, .9), (metal(.9, 587, 2831, .24, 1), .18, .6), (thump(.5, 190, 70, .05, .10), .17, 1.1), (tear(.8, 2832, 1300, .06), .17, 1.0), (bp(noise(.5, 2833, .5), 260, 1500) * hit(.5, .001, .09), .17, 2.0))
    return reverb(drag + taut, 1.0, .12, hi=3800)


# ---------------------------------------------------------------- 電光石火

def flint(s, seed, f=2600):
    """火打石を打つ「かっ」"""
    return modes(s, f * np.array([1, 1.41, 2.17, 2.9]), [.014, .010, .006, .004], [1, .8, .5, .3], seed) + bp(noise(s, seed, .2), 700, 4600) * hit(s, .0002, .012) * 1.8


@sound('raiton.denkou.ready', ja='足もとで雷が爆ぜる', en='Lightning coils underfoot', var=2)
def _(k):
    s = .5
    x = T(s)
    rise = tvf(noise(s, 2900 + k, .3), 300 + 1500 * np.minimum(1, x / .16) ** 2, 900 + 4200 * np.minimum(1, x / .16) ** 2) * env(s, (0, .1), (.15, 1), (.2, .1), (s, 0)) * wobble(s, 70, .8, 2905 + k)
    return rise * .9 + mix(s, (flint(.2, 2910 + k, 2200), 0, .7), (flint(.2, 2915 + k, 2700), .07, .5)) + tear(s, 2920 + 9 * k, 500, .06) * .5


@sound('raiton.denkou.leg', ja='稲妻が駆け抜ける', en='Lightning streaks past', var=4, dist=32)
def _(k):
    s = .42
    x = T(s)
    f = 1 + .07 * k
    pass_ = tvf(noise(s, 2930 + k, .3), 900 * f * np.exp(-x / .10) + 260, 5400 * f * np.exp(-x / .09) + 700) * hit(s, .004, .055, .01) * 1.9
    tone = bp(drive(saw(glide(s, 880 * f, 210 * f, .05), s, k), 4), 320, 3000) * hit(s, .001, .06) * .7
    return drive(pass_ + tone + flint(s, 2940 + 3 * k, 2300 + 200 * k) * .8 + tear(s, 2950 + 9 * k, 700, .03) * .6, 1.3)


@sound('raiton.denkou.land', ja='滑って止まる', en='Skids to a halt')
def _(k):
    s = .7
    skid = bp(noise(s, 2960, .7), 300, 2600) * env(s, (0, .2), (.03, 1), (.28, .5), (.45, 0), (s, 0)) * wobble(s, 48, .7, 2961)
    return skid * 1.1 + grains(s, 260 * np.exp(-T(s) / .16), 2962, 500, 3600, (.002, .010)) * .7 + mix(s, (bp(drive(saw(147, .4), 4), 300, 2400) * hit(.4, .002, .10) * np.clip(wobble(.4, 55, 1, 2963), 0, 1), .05, .35))


@sound('raiton.denkou.open', ja='斬り痕が一斉に開く', en='Every cut bursts open at once', var=2, dist=48)
def _(k):
    s = 1.4
    edge = metal(s, 1480 + 90 * k, 2970 + k, .16, 1.1) * .45 + bp(noise(s, 2972 + k, .2), 1500, 6500) * hit(s, .0004, .03) * 1.2
    crack = sum(mix(s, (tear(.6, 2980 + 20 * k + i, 1400, .045), .035 * i, .95 - .18 * i)) for i in range(4))
    body = bp(noise(s, 2990 + k, .5), 240, 1500) * hit(s, .001, .085) * 2.5 + sine(glide(s, 390, 120, .05)) * hit(s, .001, .09) * .9
    return reverb(drive(squash(edge + crack * .9 + body, .8), 1.6) + mix(s, (flint(.3, 2995, 2500), 0, .7)), 1.0, .12, hi=4200)


# ---------------------------------------------------------------- 雷爪

def talon(s, seed, f=1900, tau=.22):
    """研いだ鉄の爪が擦れて鳴く高い声。わずかにずれた2つの高さがうなる"""
    m = metal(s, f, seed, tau, 1.0, 6) + metal(s, f * 1.034, seed + 1, tau * .9, .9, 6) * .8
    return m * (1 + .35 * np.sin(2 * np.pi * 17 * T(s)))


@sound('raiton.raisou.charge', ja='雷の爪が低く唸る', en='Thunder talons growl', loop=True, vol=.85)
def _(k):
    def f(s):
        t = T(s)
        # 獣の喉の唸り（粗い断続）と、鉄が擦れる細い高音の二重音
        rasp = .55 + .45 * np.sign(np.sin(2 * np.pi * 27 * t + 1.4 * np.sin(2 * np.pi * 1.0 * t))) * .8
        growl = bp(drive(saw(74, s) + .8 * saw(111.5, s) + .5 * saw(149, s), 5) * lp(rasp, 400), 170, 1500) * .62
        whine = (sine(np.full(len(t), 2090.)) + .7 * sine(np.full(len(t), 2161.)) + .35 * sine(np.full(len(t), 3320.))) * (.6 + .4 * np.sin(2 * np.pi * 3 * t)) * .085
        scrape = bp(noise(s, 3001, .3), 1500, 4600) * np.clip(wobble(s, 13, 1, 3002) * 1.6 - .5, 0, 1) * .34
        grit = grains(s, 60, 3003, 500, 3000, (.002, .012), (.2, 1)) * .5
        return growl + whine + scrape + grit
    return _loop(3.0, f)


@sound('raiton.raisou.full', ja='五本の爪が伸びきる', en='Five talons lock out')
def _(k):
    s = .8
    y = sum(mix(s, (metal(.6, f, 3010 + i, .16, 1, 6), .028 * i, .42)) for i, f in enumerate((1180, 1420, 1690, 2010, 2390)))
    return y + mix(s, (snap(.2, 3016, 1700), .11, 1)) + bp(noise(s, 3017, .4), 300, 1500) * hit(s, .002, .08) * 1.0


@sound('raiton.raisou.dash', ja='雷の爪が地を裂いて走る', en='Talons tear along the ground', var=2, dist=48)
def _(k):
    s = 1.2
    x = T(s)
    kick = sine(glide(s, 260, 62, .05)) * hit(s, .001, .10) * 1.2 + bp(noise(s, 3020 + k, .5), 220, 1400) * hit(s, .001, .07) * 2.2
    rip = tvf(noise(s, 3022 + k, .4), 420 + 500 * np.exp(-x / .2), 1500 + 3600 * np.exp(-x / .25)) * env(s, (0, .2), (.05, 1), (.30, .7), (.6, .1), (s, 0)) * wobble(s, 85, .85, 3024 + k) * 1.5
    stone = grains(s, 420 * np.exp(-x / .25), 3026 + k, 380, 3200, (.003, .018), (.2, 1)) * .8
    return drive(squash(kick * 1.2 + lp(rip + stone + tear(s, 3028 + 9 * k, 1000, .09) * .6, 4200) + talon(s, 3030 + k, 2050, .20) * .26, .8), 1.5)


@sound('raiton.raisou.rake', ja='雷の爪が食い込む', en='Talons rake flesh', var=3, dist=40)
def _(k):
    s = .8
    # 五本が続けざまに入る
    cuts = sum(mix(s, (bp(noise(.2, 3040 + 7 * k + i, .3), 900 + 180 * i, 5200) * hit(.2, .0004, .018), .009 * i, 1.0 - .12 * i)) for i in range(5))
    body = smack(s, 3050 + k, 300, 2200, .030) * 1.5 + sine(glide(s, 340, 88, .045)) * hit(s, .0008, .11) * 1.3
    return drive(squash(cuts * 1.2 + body + talon(s, 3055 + 2 * k, 1560 + 90 * k, .20) * .50, .85), 1.6)


@sound('raiton.raisou.pierce', ja='紫電が背後へ噴き抜ける', en='Violet lightning bursts through', var=2, dist=64)
def _(k):
    s = 1.7
    x = T(s)
    boom = bp(noise(s, 3070 + k, .6), 180, 1500) * hit(s, .001, .13) * 2.7 + sine(glide(s, 230, 52, .07)) * hit(s, .001, .22) * 1.2
    fan = sum(mix(s, (tear(.8, 3080 + 20 * k + i, 1500, .06), .022 * i, .8 - .09 * i)) for i in range(5))
    away = tvf(noise(s, 3090 + k, .3), 500 * np.exp(-x / .4) + 160, 5000 * np.exp(-x / .30) + 700) * hit(s, .004, .30, .03)
    return reverb(drive(squash(boom + fan * .8 + away + ground_run(s, 3095 + k, .30) * .9, .8), 1.8), 1.3, .15, hi=3400)


@sound('raiton.raisou.halt', ja='爪を立てて止まる', en='Talons dig in to a stop')
def _(k):
    s = 1.0
    skid = bp(noise(s, 3100, .6), 320, 2800) * env(s, (0, .3), (.03, 1), (.24, .5), (.42, 0), (s, 0)) * wobble(s, 62, .8, 3101)
    return lp(skid, 3000) * 1.4 + lp(grains(s, 300 * np.exp(-T(s) / .2), 3102, 420, 3000, (.003, .016)), 3600) * .9 + mix(s, (talon(.8, 3103, 1320, .20), .03, .38)) + mix(s, (tear(.5, 3105, 420, .12), .18, .5))


# ---------------------------------------------------------------- 雷獣召来

def smoothstep(a, b, x):
    q = np.clip((x - a) / (b - a), 0, 1)
    return q * q * (3 - 2 * q)


def beast_voice(s, seed, f0, open_, rough=31):
    """獣の喉。割れた低い声を、口の開き(open_ 0..1)で母音のように変える"""
    x = T(s)
    ph = np.cumsum(f0 * (1 + .03 * wobble(s, 14, 1, seed))) / SR
    throat = np.sign(np.sin(2 * np.pi * ph)) * .5 + (2 * (ph % 1) - 1) + .7 * (2 * ((ph * 1.503) % 1) - 1)
    rasp = .60 + .40 * np.sin(2 * np.pi * rough * x + 2.2 * np.sin(2 * np.pi * 7.3 * x))
    v = drive(lp(throat, 5200) * rasp + bp(noise(s, seed + 1, .3), 500, 4200) * .55, 3)
    return tvf(v, 190 + 260 * open_, 700 + 2600 * open_) + bp(v, 850, 1500) * .55 * open_


@sound('raiton.raijuu.palm', ja='掌を地につける', en='Palms slam the earth', dist=24)
def _(k):
    s = .5
    return smack(s, 3200, 320, 2600, .024) * 1.9 + sine(glide(s, 420, 170, .04)) * hit(s, .001, .06) * .7 + bp(noise(s, 3203, .4), 260, 1100) * hit(s, .001, .08) * 2.4 + mix(s, (tear(.35, 3202, 700, .05), .02, .7))


@sound('raiton.raijuu.call', ja='雷獣が躍り出る', en='Thunder beast bursts from the ground', dist=48)
def _(k):
    s = 1.7
    x = T(s)
    split = bp(noise(s, 3210, .6), 200, 1700) * hit(s, .001, .11) * 2.2 + grains(s, 520 * np.exp(-x / .22), 3211, 350, 3000, (.003, .02), (.2, 1)) * .9
    voice = beast_voice(s, 3212, 92 + 70 * np.exp(-((x - .30) / .16) ** 2), np.clip(1.2 - np.abs(x - .32) / .30, 0, 1)) * env(s, (0, 0), (.08, .3), (.26, 1), (.55, .5), (1.0, 0), (s, 0)) * 1.1
    return reverb(drive(squash(split + voice + mix(s, (ground_run(.9, 3214, .24), .02, 1.1)), .8), 1.6), 1.1, .12, hi=3400)


@sound('raiton.raijuu.run', ja='雷獣が駆ける', en='Thunder beast gallops', loop=True, vol=.9, dist=32)
def _(k):
    # 六本脚の襲歩: 三つ連なる足音が一周期に二度。クリップ(12tick を 1.7 倍速)に合わせる
    cyc = 12 / 1.7 / 20
    n_ = 8
    s = cyc * n_
    out = np.zeros(n(s + .4))
    r = rng(3220)
    for c_ in range(n_ + 2):
        for i, u in enumerate((.02, .09, .32, .40, .62, .70)):
            at = (c_ + u) * cyc
            if at > s + .15:
                continue
            q = .22
            paw = sine(glide(q, 300 + 40 * (i % 2), 120, .03)) * hit(q, .001, .028) * .9 + bp(noise(q, 3221 + i, .3), 500, 2600) * hit(q, .001, .016) * 1.2 + tear(q, 3230 + i, 520, .022, 7000) * .55
            out += mix(s + .4, (paw, at, r.uniform(.7, 1)))
    x = T(s + .4)
    out += bp(drive(saw(88, s + .4) + .6 * saw(133, s + .4), 5) * np.clip(wobble(s + .4, 30, 1, 3240) * 1.5 - .5, 0, 1), 260, 2600) * .30
    out += beast_voice(s + .4, 3242, np.full(len(x), 74.), np.full(len(x), .18)) * (.5 + .5 * np.sin(2 * np.pi * x / (cyc * 2))) * .30
    return loop(out, .4)


@sound('raiton.raijuu.leap', ja='雷獣が跳びかかる', en='Thunder beast pounces', dist=40)
def _(k):
    s = 1.0
    x = T(s)
    v = beast_voice(s, 3250, 110 + 120 * np.exp(-((x - .26) / .14) ** 2), np.clip(1.25 - np.abs(x - .28) / .26, 0, 1), 37) * env(s, (0, .2), (.10, .4), (.22, 1), (.48, .6), (.66, 0), (s, 0))
    return drive(squash(v * 1.1 + whoosh(s, 3251, 380, 2600, .32) * .9 + mix(s, (tear(.6, 3252, 800, .08), .14, .7)), .8), 1.4)


@sound('raiton.raijuu.bite', ja='雷獣が噛みつく', en='Thunder beast bites down', dist=40)
def _(k):
    s = .7
    jaw = mix(s, (smack(.4, 3260, 420, 3600, .014), 0, 1.6), (smack(.4, 3261, 300, 2200, .024), .018, 1.2))
    return drive(squash(jaw * 1.3 + sine(glide(s, 480, 150, .05)) * hit(s, .001, .08) * .8 + bp(noise(s, 3264, .4), 260, 1200) * hit(s, .001, .08) * 1.3 + tear(s, 3262, 1200, .06) + beast_voice(s, 3263, np.full(n(s), 86.), np.full(n(s), .25)) * hit(s, .02, .16) * .6, .8), 1.6)


@sound('raiton.raijuu.graze', ja='雷獣の体が掠める', en='Beast hide shocks', var=2)
def _(k):
    s = .5
    return tear(s, 3270 + 9 * k, 900, .045) + bp(noise(s, 3274 + k, .4), 320, 1700) * hit(s, .001, .05) * 1.3 + ground_run(s, 3276 + k, .07) * .7


@sound('raiton.raijuu.howl', ja='雷獣が天へ吠える', en='Thunder beast howls at the sky', dist=80)
def _(k):
    # 0.4秒で放電: それまでは息を吸って低く唸り、毛の先へ電気が集まる
    s = 2.0
    x = T(s)
    u = smoothstep(.36, .46, x)
    f0 = 70 + u * (205 + 45 * np.exp(-((x - .75) / .25) ** 2)) - 90 * smoothstep(1.15, 1.7, x) * u
    v = beast_voice(s, 3280, f0, .10 + .85 * u * (1 - smoothstep(1.1, 1.7, x)), 24) * env(s, (0, .35), (.30, .5), (.40, .35), (.47, 1), (1.15, .75), (1.75, 0), (s, 0))
    rise = tvf(noise(s, 3282, .2), 300 + 1500 * np.clip(x / .4, 0, 1) ** 2, 1200 + 4200 * np.clip(x / .4, 0, 1) ** 2) * env(s, (0, .05), (.38, .9), (.42, 0), (s, 0)) * wobble(s, 60, .8, 3283)
    return reverb(drive(squash(v * 1.2 + rise * .9, .8), 1.5), 1.6, .20, hi=3600)


@sound('raiton.raijuu.burst', ja='雷獣が雷になって天へ帰る', en='Beast turns to lightning and rises', dist=96, dens=3.0)
def _(k):
    s = 3.0
    first = bp(noise(s, 3290, .6), 180, 1600) * hit(s, .001, .13) * 2.6 + sine(glide(s, 210, 48, .08)) * hit(s, .001, .24) * 1.2 + tear(s, 3291, 1500, .07) + ground_run(s, 3292, .30) * 1.0
    up = mix(s, (thunder(2.5, 3300, .8), .30, .95))
    return carry(drive(squash(first + up, .55), 1.3) * env(s, (0, 1), (.27, .5), (.33, 1), (.8, .8), (1.7, .4), (s, 0)), .35, 230)


# ---------------------------------------------------------------- 雷鎧

def clack(s, seed, f=900):
    """漆を塗った鉄の板が噛み合う: 短い木と鉄の間の音"""
    return metal(s, f, seed, .045, .8, 6) * .9 + smack(s, seed + 1, 420, 2600, .012) * 1.2 + bp(noise(s, seed + 2, .3), 700, 3000) * hit(s, .0005, .018) * .9


@sound('raiton.raigai.don', ja='雷の鎧が噛み合う', en='Lightning armor locks together', dist=40)
def _(k):
    # 板が閉じる時刻（tick）は RaigaiFx の PIECES と同じ。最後に兜
    s = 1.8
    x = T(s)
    y = sum(mix(s, (clack(.4, 3400 + 9 * i, f), at / 20, g)) for i, (at, f, g) in enumerate(((1.6, 760, .8), (2.4, 900, .85), (3.2, 620, 1.1), (4.3, 1010, .95), (5.0, 1180, .9), (6.0, 540, 1.5))))
    gust = whoosh(s, 3460, 300, 2200, .14) * 1.1
    seal = mix(s, (tear(1.0, 3461, 1100, .09), .30, 1.0), (ground_run(1.2, 3463, .32), .30, 1.0), (metal(1.2, 640, 3465, .34, 1, 8), .30, .45))
    # 兜の緒が締まる鈴の一打
    ring_ = mix(s, (bell(1320, 1.3, 3466, .5), .40, .30))
    return reverb(drive(squash(y * 1.1 + gust + seal + ring_, .8), 1.4), .9, .10, hi=3800)


@sound('raiton.raigai.loop', ja='鎧を雷が走る', en='Armor hums with lightning', loop=True, vol=.6, dist=16)
def _(k):
    def f(s):
        t = T(s)
        hum = bp(drive(saw(110, s) + .7 * saw(165, s) + .4 * saw(220.7, s), 4) * (.72 + .28 * np.sin(2 * np.pi * 5 * t)), 220, 1400) * .34
        flick = grains(s, 26, 3480, 1400, 6000, (.001, .006), (.2, 1)) * .7
        zaps = sum(mix(s, (tear(.25, 3481 + i, 600, .025, 8000), at, .5)) for i, at in enumerate((.31, .94, 1.52, 2.37, 2.88)))
        wind = bp(noise(s, 3490, .5), 320, 1300) * (.6 + .4 * np.sin(2 * np.pi * .5 * t + 1)) * .30
        return hum + flick + zaps + wind
    return _loop(3.0, f)


@sound('raiton.raigai.chase', ja='鎧の雷が追いかける', en='Armor lightning follows the blow', var=3, dist=32)
def _(k):
    s = .55
    return drive(squash(snap(s, 3500 + 5 * k, 1700 + 160 * k, .016) * 1.1 + tear(s, 3502 + 9 * k, 1000, .045) + bp(noise(s, 3504 + k, .4), 300, 1500) * hit(s, .001, .055) * 1.7, .85), 1.4)


@sound('raiton.raigai.retort', ja='触れた者が感電する', en='Attacker is shocked', var=2, dist=24)
def _(k):
    s = .7
    buzz = bp(drive(saw(132 + 14 * k, s) * np.clip(wobble(s, 44, 1, 3520 + k) * 1.6 - .3, 0, 1), 5), 320, 2800) * env(s, (0, .8), (.03, 1), (.28, .6), (.45, 0), (s, 0)) * .9
    return buzz + tear(s, 3522 + 7 * k, 900, .06) + smack(s, 3526 + k, 350, 2200, .02) * .9


@sound('raiton.raigai.off', ja='雷の鎧が弾け飛ぶ', en='Lightning armor bursts apart', dist=40)
def _(k):
    s = 1.6
    pop = bp(noise(s, 3540, .5), 240, 1800) * hit(s, .001, .10) * 2.3 + tear(s, 3541, 1200, .07)
    r = rng(3542)
    falls = sum(mix(s, (clack(.35, 3543 + 5 * i, r.uniform(700, 1700)), .06 + .52 * (i / 9) ** .8, .8 * (1 - i / 12))) for i in range(9))
    return reverb(drive(squash(pop + falls + mix(s, (ground_run(.9, 3590, .22), .02, .8)), .8), 1.5), .9, .10, hi=3800)


# ---------------------------------------------------------------- 天雷神鳴の奥義（雷神の登場・溜め・神鳴り）

@sound('raiton.tenrai_kannari.raijin', ja='雲を割って雷神が吼える', en='The thunder god splits the clouds and roars', dist=128)
def _(k):
    s = 3.4
    t = T(s)
    # 雲が裂ける転がり → 喉の奥の吼え（三つの声を重ね、母音の山を動かす） → 遠くへ
    e = env(s, (0, 0), (.16, 0), (.42, 1), (1.3, .8), (2.1, 0), (s, 0), curve=1.3)
    f = np.interp(t, [0, .3, .7, 1.6, s], [70, 96, 118, 82, 60])
    v = sum(drive(saw(f * r, s, 1600 + i) * wobble(s, 31 + 6 * i, .55, 1610 + i), 3.4) for i, r in enumerate((1, .503, 1.26)))
    open_ = np.interp(t, [0, .3, .8, 2.0], [420, 560, 980, 480])
    voice = (tvf(v, 160, open_, res=7) + bp(v, 1000, 2300) * .34 + tvf(noise(s, 1620, .7), 300, open_ * 2.2, res=3) * .8 * wobble(s, 27, .7, 1621)) * e
    split = thunder(2.6, 1630, 1.0)
    skin = modes(1.6, 52 * np.array([1, 1.59, 2.14, 2.65, 3.16]), [.55, .30, .2, .14, .1], [1, .6, .45, .3, .2], 1640, bend=.4, bend_tau=.05)
    return reverb(drive(mix(s, (split, 0, .85), (skin, .02, 1.0), (voice, 0, 1.15)), 1.7), 2.4, .22, hi=3600)


@sound('raiton.tenrai_kannari.tame', ja='雷が桴へ吸い込まれる', en='Lightning gathers in the drumsticks', dist=96)
def _(k):
    s = 1.05                                                    # 最後の0.2秒は無音に渡すので、ぷつりと切る
    t = T(s)
    up = (t / s) ** 2.2
    buzz = drive(saw(70 * 2 ** (2.3 * up), s, 1650) * wobble(s, 48, .8, 1651), 3) * .5
    air = tvf(noise(s, 1652, .5), 200 + 500 * up, 700 + 6400 * up, res=4) * 1.3
    ticks = tear(s, 1653, 60, 9) * .5 + grains(s, 20 + 260 * up, 1654, 900, 5200, (.0006, .006)) * .9
    return drive((buzz + air + ticks) * env(s, (0, 0), (.1, .25), (s * .9, 1), (s - .03, 1), (s, 0), curve=1.4), 1.6)


@sound('raiton.tenrai_kannari.kannari', ja='神鳴りが天地を打つ', en='Divine thunder strikes heaven and earth', dist=192, dens=3.4)
def _(k):
    s = 6.4
    low = drive(sine(glide(2.4, 190, 38, .16)) * hit(2.4, .001, .62, .05) * 2.6 + bp(noise(2.4, 1660, .8), 120, 1300) * hit(2.4, .001, .26) * 2.3, 2.6)
    skin = modes(2.6, 46 * np.array([1, 1.59, 2.14, 2.65, 3.16, 4.1]), [.95, .5, .32, .22, .15, .1], [1, .75, .55, .4, .28, .16], 1661, bend=.5, bend_tau=.06)
    split = bp(noise(.7, 1662, .2), 800, 8600) * hit(.7, .0004, .06) * 2.6
    deb = grains(3.2, np.interp(T(3.2), [0, .3, .7, 3.2], [0, 90, 120, 0]), 1663, 260, 3400, (.002, .024)) * .9
    return mix(s, (thunder(s, 1670, 2.0), 0, 1), (split, 0, 1.1), (low, .003, 1.1), (skin, .003, 1.5), (thunder(2.4, 1680, .9), .22, .55), (thunder(3.0, 1690, 1.2), .85, .5), (deb, .35, .5))


# ---------------------------------------------------------------- 放電流
# 龍の声は「鳴き龍」: 龍の天井画の下で拍子木を打つと、床と天井を往復する残響が鈴の転がるように鳴く。その往復を音高にして、放電の喉へ重ねる

def naki(s, seed, rate=27, f=1180, tau=.5, slide=0.0):
    """鳴き龍: 細かく返る木の響き。返るたびに柔らかく遠くなる"""
    x = np.zeros(n(s))
    at, i = 0.0, 0
    while at < s - .06:
        k = np.exp(-at / tau)
        q = min(.13, s - at)
        g = modes(q, f * (1 - slide * at) * np.array([1, 1.52, 2.31, 3.4]), [.030, .020, .012, .007], [1, .6, .35 * k, .2 * k], seed + i % 5)
        x += mix(s, (g, at, k * (1 if i % 2 == 0 else .72)))
        at += 1 / (rate * (1 + .25 * at / s))
        i += 1
    return x


def ryuu_voice(s, seed, f0, open_):
    """龍の喉: 雷獣より太く長い。二つの割れた声が唸り合い、口の開きで明るくなる"""
    x = T(s)
    a = beast_voice(s, seed, f0, open_, 19)
    ph = np.cumsum(f0 * 2.02 * (1 + .012 * np.sin(2 * np.pi * 5.2 * x))) / SR
    cry = drive(np.sin(2 * np.pi * ph + 1.4 * np.sin(2 * np.pi * ph * .5)), 2.4)
    return a + bp(cry, 260, 2600) * open_ * .75


@sound('raiton.rairyuu.call', ja='掌から電流が地へ走る', en='Current pours into the ground', dist=40)
def _(k):
    s = 1.2
    x = T(s)
    palm = smack(s, 4000, 320, 2600, .024) * 1.7 + sine(glide(s, 440, 160, .05)) * hit(s, .001, .07) * .8
    spread = sum(mix(s, (ground_run(.8, 4010 + 7 * i, .16 + .04 * i, 280, 3600), .03 + .06 * i, .9 - .16 * i)) for i in range(4))
    rise = bp(drive(saw(74 * 2 ** (1.1 * np.minimum(1, x / .36)), s, 4040) * wobble(s, 44, .8, 4041), 4), 240, 2600) * env(s, (0, 0), (.30, .9), (.40, .3), (s, 0)) * .6
    return drive(squash(palm + spread + rise, .8), 1.5)


@sound('raiton.rairyuu.loop', ja='電流が地を這い続ける', en='Current keeps crawling', loop=True, vol=.8, dist=28)
def _(k):
    def f(s):
        x = T(s)
        hum = drive(saw(98, s, 4050) + .7 * saw(147.3, s, 4051), 5) * np.clip(wobble(s, 26, 1, 4052) * 1.4 - .25, 0, 1)
        return bp(hum, 260, 2800) * .62 + grains(s, 62, 4053, 1300, 6800, (.0008, .008), (.2, 1)) * .85 + bp(noise(s, 4054, .3), 900, 4200) * np.clip(wobble(s, 11, 1, 4055) - .25, 0, 1) * .45
    return _loop(3.0, f)


@sound('raiton.rairyuu.rise', ja='雷の龍が地から昇る', en='Lightning dragon rises from the earth', dist=80, dens=3.0)
def _(k):
    s = 2.8
    x = T(s)
    split = bp(noise(s, 4060, .6), 180, 1700) * hit(s, .001, .16) * 2.4 + sine(glide(s, 230, 52, .10)) * hit(s, .001, .26) * 1.2 + grains(s, 480 * np.exp(-x / .30), 4061, 320, 3000, (.003, .022), (.2, 1)) * .9 + tear(s, 4062, 1300, .07)
    f0 = 58 + 96 * np.exp(-((x - .62) / .34) ** 2)
    v = ryuu_voice(s, 4063, f0, np.clip(1.15 - np.abs(x - .66) / .55, 0, 1)) * env(s, (0, 0), (.16, .25), (.5, 1), (1.05, .6), (1.7, 0), (s, 0)) * .95
    return reverb(drive(squash(split + v + mix(s, (naki(1.9, 4070, 25, 1040, .55, .06), .55, .62)), .8), 1.6), 1.5, .16, hi=3600)


@sound('raiton.rairyuu.voice', ja='雷の龍がうねり飛ぶ', en='Lightning dragon coils through the air', loop=True, vol=.85, dist=48)
def _(k):
    def f(s):
        x = T(s)
        w = .5 + .5 * np.sin(2 * np.pi * x / 1.5 - .7)
        air = tvf(noise(s, 4080, .5), 260 + 200 * w, 900 + 1900 * w) * (.45 + .55 * w) * .9
        throat = beast_voice(s, 4081, 61 + 9 * w, .10 + .25 * w, 17) * (.4 + .6 * w) * .42
        strikes = sum(mix(s, (tear(.35, 4090 + 9 * i, 900, .035), at, .8)) for i, at in enumerate((.22, .61, 1.12, 1.74, 2.05, 2.66)))
        return air + throat + strikes + bp(drive(saw(123, s, 4085), 4) * np.clip(wobble(s, 34, 1, 4086) * 1.4 - .3, 0, 1), 300, 3000) * .30
    return _loop(3.0, f)


@sound('raiton.rairyuu.bite', ja='雷の龍が噛み抜く', en='Lightning dragon tears through', var=3, dist=48)
def _(k):
    s = 1.0
    jaw = mix(s, (smack(.4, 4100 + k, 400, 3600, .016), 0, 1.7), (smack(.4, 4105 + k, 280, 2200, .026), .020, 1.3))
    body = sine(glide(s, 430 + 30 * k, 105, .06)) * hit(s, .001, .11) * 1.1 + bp(noise(s, 4110 + k, .4), 240, 1300) * hit(s, .001, .10) * 1.5
    return drive(squash(jaw + body + tear(s, 4120 + 9 * k, 1500, .07) * 1.1 + ground_run(s, 4130 + k, .16) * .8 + mix(s, (naki(.7, 4140 + k, 31 + 2 * k, 1250 + 90 * k, .2), .05, .30)), .8), 1.6)


@sound('raiton.rairyuu.water', ja='水面いっぱいに電気が走る', en='Current floods the water', var=3, dist=40)
def _(k):
    s = 1.3
    x = T(s)
    fizz = tvf(noise(s, 4150 + k), 700, 1800 + 5000 * np.exp(-x / .3)) * hit(s, .006, .30, .05) * wobble(s, 70, .85, 4153 + k) * 1.3
    buzz = bp(drive(saw(131 + 9 * k, s, k) * wobble(s, 40, 1, 4156 + k), 4), 240, 2800) * env(s, (0, .4), (.08, 1), (.6, .45), (s, 0)) * .55
    slap = bp(noise(s, 4160 + k, .5), 260, 1500) * hit(s, .001, .06) * 1.8
    drips = sum(drop(s, 620 + 210 * i, 1400 + 260 * i, .20 + .12 * i, .04, i + k) for i in range(5)) * .24
    return drive(slap + fizz + buzz + drips + tear(s, 4165 + 9 * k, 800, .09) * .7, 1.4)


@sound('raiton.rairyuu.coil', ja='雷の龍がとぐろを巻く', en='Lightning dragon coils tight', dist=64)
def _(k):
    s = 1.35                                                   # 1.15秒で放電。締まるほど速く高くなる
    x = T(s)
    u = np.clip(x / 1.12, 0, 1)
    ph = np.cumsum(2.2 + 7.5 * u ** 1.6) / SR
    turn = .35 + .65 * (.5 - .5 * np.cos(2 * np.pi * ph))
    sweep = tvf(noise(s, 4170, .4), 260 + 700 * u, 1100 + 4200 * u ** 1.5) * turn * 1.35
    coil = bp(drive(saw(84 * 2 ** (1.7 * u), s, 4171) + .6 * saw(126.4 * 2 ** (1.7 * u), s, 4172), 4), 260, 3000) * turn * (.35 + .5 * u)
    dust = grains(s, 60 + 260 * u ** 2, 4173, 700, 5200, (.0008, .009), (.2, 1)) * .8
    return drive((sweep + coil + dust) * env(s, (0, .1), (.12, .55), (1.0, 1), (1.13, 1), (1.17, 0), (s, 0)), 1.6)


@sound('raiton.rairyuu.roar', ja='雷の龍が吼える', en='Lightning dragon roars', dist=112)
def _(k):
    s = 2.4
    x = T(s)
    f0 = 74 + 118 * np.exp(-((x - .30) / .22) ** 2) - 18 * np.clip(x - .8, 0, 1)
    v = ryuu_voice(s, 4180, f0, np.clip(1.3 - np.abs(x - .34) / .62, 0, 1)) * env(s, (0, .15), (.10, .8), (.24, 1), (.62, .9), (1.25, 0), (s, 0))
    return reverb(drive(squash(v * 1.25 + tear(s, 4182, 700, .16) * .55 + mix(s, (naki(1.9, 4183, 24, 1120, .6, .08), .30, .75)), .8), 1.7), 1.9, .22, hi=3800)


@sound('raiton.rairyuu.burst', ja='龍が解けて四方へ放電する', en='Dragon bursts into currents', dist=160, dens=3.2)
def _(k):
    s = 4.6
    x = T(s)
    first = bp(noise(s, 4200, .6), 170, 1700) * hit(s, .001, .17) * 2.7 + sine(glide(s, 240, 44, .10)) * hit(s, .001, .34) * 1.4 + tear(s, 4201, 1700, .09) * 1.2
    # 四方へ走り去る: 位置の違う地走りが重なって遠のく
    run = sum(mix(s, (ground_run(1.5, 4210 + 7 * i, .20 + .07 * i, 240, 3600 - 260 * i), .02 + .055 * i, 1.1 - .14 * i)) for i in range(6))
    stones = grains(s, np.interp(x, [0, .15, .5, 2.2, s], [0, 160, 110, 6, 0]), 4230, 280, 3200, (.002, .024), (.2, 1)) * .9
    rest = sum(mix(s, (tear(.4, 4240 + 9 * i, 600, .04), at, .34 - .05 * i)) for i, at in enumerate((1.35, 1.75, 2.3, 2.9)))
    return carry(drive(squash(first + run + stones + mix(s, (thunder(3.6, 4250, 1.4), .02, .85)), .6), 1.4) + rest + mix(s, (naki(2.2, 4260, 21, 980, .7, .10), .55, .42)), .35, 230)


# ================================================================ 天元・雷の一局
# 碁の音で組む: 盤の線は箏の駆け上がり、石は榧の盤を打つ「パチン」、片づけは碁笥の中の石
def patin(s, seed, size=1.0):
    """榧の盤に石を打つ: 石の硬い当たり、盤の厚い胴、裏のへその響き"""
    f = 1.0 / size
    click = modes(s, np.array([2150, 3420, 4980, 6900]) * f ** .6, [.016, .011, .008, .005], [1, .7, .5, .3], seed) + smack(s, seed + 1, 1200, 6800, .006, 2.4)
    ita = modes(s, np.array([238, 402, 655, 910, 1310]) * f, np.array([.15, .10, .07, .05, .035]) * size ** .5, [1, .85, .7, .5, .35], seed + 2, bend=.12, bend_tau=.02)
    heso = sine(glide(s, 150 * f, 74 * f, .06)) * hit(s, .001, .16 * size)
    return click * 1.25 + ita * 1.5 + heso * 1.2


@sound('raiton.tengen.hiraku', ja='足元から十九の路が走る', en='Nineteen lines race out from the feet', dist=64)
def _(k):
    s = 2.4
    clap = bp(noise(.3, 2000, .3), 500, 4200) * hit(.3, .0006, .022) * 1.6 + thump(.3, 260, 150, .03, .05)
    parts = [(clap, 0, .9)]
    # 十九本の線: 平調子を駆け上がる箏。だんだん速く
    sc = [0, 1, 5, 7, 8]
    for i in range(19):
        f = 146.8 * 2 ** ((sc[i % 5] + 12 * (i // 5)) / 12)
        at = .10 + .62 * (i / 18) ** .85
        parts.append((koto(f, 1.3, 2010 + i, .6) * hit(1.3, .0005, .55), at, .34 + .016 * i))
        parts.append((tear(.16, 2040 + i, 420, .02), at, .16))
    run = tvf(noise(1.0, 2070, .5), 260, np.interp(T(1.0), [0, .7, 1], [700, 5200, 1500]), res=3) * swell(1.0, .68, 1.6, 2.2) * 1.3
    parts += [(run, .04, .8), (bell(880, 1.4, 2080, .7), .82, .20), (bell(1318, 1.4, 2081, .6), .86, .14)]
    return reverb(drive(mix(s, *parts), 1.3), 1.5, .20)


@sound('raiton.tengen.sensu', ja='扇がぱっと開く', en='A folding fan snaps open', dist=32)
def _(k):
    s = .5
    pat = mix(s, (smack(.05, 2119, 800, 5000, .006, 2), 0, .5), *[(bp(noise(.05, 2100 + i, .2), 900, 6200) * hit(.05, .0004, .006) + modes(.05, [980 + 60 * i, 2300], [.010, .006], [1, .5], i), .02 + .055 * (i / 13) ** .8, .35 + .05 * i) for i in range(14)])
    snap = smack(.3, 2120, 700, 5200, .012, 3) + thump(.3, 330, 200, .02, .03)
    return mix(s, (pat, 0, 1), (snap, .078, 1.5), (paper(.3, 2125, 120) * hit(.3, .002, .07), .08, .5), (whoosh(.3, 2130, 400, 2600, .3), .03, .5))


@sound('raiton.tengen.te', ja='雲の上から碁石が打たれる', en='A stone is played from above the clouds', var=3, dist=96, dens=3.0)
def _(k):
    s = 2.6
    body = patin(1.2, 2210 + 20 * k, 1.5 + .12 * k)
    low = drive(sine(glide(1.2, 176, 52, .09)) * hit(1.2, .001, .22) * 1.6 + bp(noise(1.2, 2230 + k, .8), 160, 1400) * hit(1.2, .001, .09) * 1.5, 2.0)
    ring = koto([146.8, 164.8, 196.0][k], 1.8, 2240 + k, .4) * .5
    return reverb(mix(s, (hp(body, 120), 0, 3.2), (hp(low, 60), 0, .30), (hp(thunder(1.9, 2250 + 30 * k, .55), 170), .012, .62), (ring, .05, .8), (tear(.8, 2260 + 9 * k, 160, .28), .06, .7)), 1.3, .16)


@sound('raiton.tengen.kakomi', ja='囲んだ目が雷で満ちる', en='Lightning floods the captured points', dist=80, dens=3.0)
def _(k):
    s = 2.4
    t = T(s)
    up = np.interp(t, [0, .12, .5, s], [0, 1, .5, 0])
    hum = drive(sum(saw(f, s, 2300 + i) for i, f in enumerate((73.4, 110.4, 146.6))) * wobble(s, 44, .7, 2310), 3) * up * .55
    fire = tvf(noise(s, 2320, .5), 240, 900 + 5200 * up, res=3) * up * 1.3
    pops = mix(s, *[(tear(.4, 2330 + i, 900, .035), .02 + .022 * i, .55) for i in range(9)])
    gong = modes(s, 98 * np.array([1, 1.48, 2.1, 2.9, 3.7]), [.9, .6, .4, .28, .2], [1, .7, .5, .35, .2], 2350)
    return reverb(drive(mix(s, (hum, 0, 1), (fire, 0, 1), (pops, 0, 1), (gong, 0, .55)), 1.6), 1.4, .18)


@sound('raiton.tengen.ama', ja='雲が割れ、天の手が降りてくる', en='The clouds part and a hand descends from heaven', dist=128)
def _(k):
    s = 2.1                                                     # 打つ直前の無音へ渡すので、尾は切る
    t = T(s)
    # 絹の袖が空をなでる長い風、低い笙のような和音、遠い鈴
    kinu = tvf(noise(s, 2400, .6), 180, np.interp(t, [0, .5, 1.2, s], [500, 1900, 900, 2600]), res=2.5) * np.interp(t, [0, .45, 1.1, 1.9, s], [0, 1, .5, .9, 0]) * 1.5
    sho = sum(np.tanh(1.6 * sine(np.full(len(t), f)) + .7 * sine(np.full(len(t), f * 2.003))) * a for f, a in ((293.7, .5), (440, .42), (587.3, .34), (659.3, .3), (880, .18))) * np.interp(t, [0, .5, 1.6, s - .06, s], [0, .35, .8, 1, 0]) * wobble(s, 5, .18, 2410)
    low = sine(glide(s, 62, 44, 1.0)) * np.interp(t, [0, .6, 1.9, s], [0, .9, .7, 0])
    rin = mix(s, (bell(1174.7, 1.4, 2420, .9), .12, .35), (bell(1568, 1.2, 2421, .8), .80, .28))
    ticks = grains(s, 10 + 130 * (t / s) ** 2.4, 2430, 1500, 6500, (.0006, .005)) * .7
    return drive(mix(s, (kinu, 0, 1), (sho, 0, .60), (low, 0, .28), (rin, 0, 1), (ticks, 0, 1)), 1.3)


@sound('raiton.tengen.uchi', ja='天元に最後の石が打たれる', en='The last stone strikes the center of heaven', dist=192, dens=3.4)
def _(k):
    s = 6.0
    big = patin(2.0, 2500, 2.6)
    low = drive(sine(glide(2.4, 170, 36, .15)) * hit(2.4, .001, .60, .04) * 2.4 + bp(noise(2.4, 2510, .8), 130, 1300) * hit(2.4, .001, .22) * 2.0, 2.4)
    # 盤の端まで順に立つ三百六十一の柱: 駆け上がる弦と放電
    run = []
    for i in range(10):
        f = 110 * 2 ** ([0, 7, 12, 17, 19, 24, 29, 31, 36, 41][i] / 12)
        run += [(koto(f, 1.6, 2520 + i, .7) * hit(1.6, .0005, .7), .10 + .052 * i, .9), (tear(.5, 2540 + i, 700, .06), .10 + .052 * i, .5)]
    deb = grains(3.4, np.interp(T(3.4), [0, .3, .9, 3.4], [0, 70, 100, 0]), 2560, 900, 5200, (.002, .03)) * .55   # 金箔と小石が降る
    gong = modes(4.5, 58.3 * np.array([1, 1.52, 2.03, 2.71, 3.4, 4.2, 5.6]), [2.2, 1.6, 1.2, .8, .6, .4, .3], [1, .7, .6, .45, .3, .22, .15], 2570)
    return mix(s, (hp(big, 90), 0, 4.2), (low, .004, .42), (hp(thunder(s, 2580, 1.7), 110), .012, .9), (mix(2.6, *run), 0, .85), (hp(gong, 80), .01, .7), (deb, .5, 1.1), (hp(thunder(2.6, 2590, 1.0), 120), .70, .45))


@sound('raiton.tengen.goke', ja='碁石が碁笥へ戻る', en='The stones return to their bowls', dist=32)
def _(k):
    s = 2.8
    r = rng(2600)
    parts = [(paper(.4, 2601, 120) * hit(.4, .003, .12), 0, .35)]
    for i in range(8):
        at = .52 + .15 * i
        for j in range(3):   # 落ちて、ふたつ転がる
            f = r.uniform(.86, 1.18)
            parts.append((modes(.22, np.array([1720, 2840, 4300, 5900]) * f, [.018, .012, .008, .005], [1, .7, .45, .3], 2610 + i * 3 + j) + modes(.22, np.array([410, 690]) * f, [.030, .02], [1, .6], i) * .8, at + [0, .055, .095][j] + r.uniform(0, .012), [1, .45, .25][j]))
    futa = modes(.4, [320, 560, 980, 1540], [.05, .035, .02, .012], [1, .7, .5, .3], 2650) * 1.4
    return reverb(mix(s, *parts, (futa, 2.05, 1.2), (whoosh(.5, 2660, 300, 1500, .4), .1, .25)), .7, .14)


# ================================================================ 雷鳥居・千里矢
@sound('raiton.ikazuchi_torii.tatsu', ja='雷の鳥居が地に刺さる', en='A gate of lightning stabs into the ground', var=3, dist=64)
def _(k):
    s = 1.3
    # 二本の柱（ダン・ダン）、横へ走る貫、最後に縄が張る
    parts = []
    for i, at in enumerate((0, .055)):
        parts += [(smack(.4, 2700 + 9 * k + i, 420, 4600, .012, 3), at, 1.2), (modes(.8, np.array([186, 322, 540, 905]) * (1 + .05 * i + .03 * k), [.20, .13, .08, .04], [1, .8, .5, .3], 2710 + k + i), at, .75), (tear(.45, 2720 + 5 * k + i, 1100, .05), at, .9)]
    parts += [(tear(.35, 2740 + k, 1500, .09, 9000) * np.interp(T(.35), [0, .06, .35], [.2, 1, .3]), .11, .55), (koto([392, 440, 349.2][k], 1.0, 2750 + k, .7), .17, .55), (thump(.4, 210, 84, .05, .08), 0, .45)]
    return reverb(mix(s, *parts), .8, .14)


@sound('raiton.ikazuchi_torii.nageru', ja='苦無を全身で投げる', en='A kunai is hurled with the whole body', dist=40)
def _(k):
    s = .8
    cloth = whoosh(.42, 2760, 260, 2400, .55)
    ring = modes(.6, [2350, 3720, 5480], [.16, .10, .06], [1, .5, .3], 2761)
    return mix(s, (cloth, 0, 1.1), (paper(.3, 2762, 160) * hit(.3, .03, .06), .02, .5), (smack(.2, 2763, 900, 6000, .008, 3), .145, 1.2), (ring, .148, .35), (whoosh(.5, 2764, 900, 5200, .16), .15, .9), (tear(.4, 2765, 900, .07), .15, .5))


@sound('raiton.ikazuchi_torii.kuguru', ja='苦無が鳥居をくぐり、輪が開く', en='The kunai passes a gate and a ring bursts open', var=3, dist=64)
def _(k):
    s = .9
    f = [523.3, 587.3, 659.3][k]
    zip_ = tvf(noise(.22, 2770 + k, .4), glide(.22, 6200, 900, .05), glide(.22, 9000, 2200, .05), res=2) * hit(.22, .001, .045) * 1.6
    return reverb(mix(s, (zip_, 0, 1.1), (smack(.3, 2775 + k, 700, 5200, .010, 3), .004, 1), (koto(f, .8, 2780 + k, .8) * hit(.8, .0005, .30), .004, .9), (tear(.4, 2785 + k, 1200, .05), .01, .7), (bp(noise(.5, 2790 + k, .6), 240, 900) * hit(.5, .002, .10), .004, .9)), .7, .12)


@sound('raiton.ikazuchi_torii.ataru', ja='髪一筋の光が胸を抜ける', en='A hair-thin light passes through the heart', dist=48)
def _(k):
    s = .75                                                     # このあとの無音のために短く切る
    chi = smack(.08, 2800, 1800, 8000, .003, 2)
    rin = bell(1975.5, .7, 2801, .35) * .8 + bell(2960, .7, 2802, .25) * .35
    ma = bp(noise(.6, 2803, .3), 420, 1500) * np.interp(T(.6), [0, .01, .08, .6], [0, 1, .15, 0]) * .8
    return mix(s, (chi, 0, 1.3), (rin, .002, .8), (ma, 0, .8), (tear(.3, 2804, 500, .03), 0, .4)) * np.interp(T(s), [0, .55, s], [1, 1, 0])


@sound('raiton.ikazuchi_torii.hajike', ja='鳥居が爆ぜる', en='A gate bursts apart', var=3, dist=96, dens=3.0)
def _(k):
    s = 1.6
    body = drive(bp(noise(.7, 2820 + k, .7), 230, 1900) * hit(.7, .001, .10) * 2.2 + sine(glide(.7, 240, 90, .05)) * hit(.7, .001, .12), 2.2)
    wood = modes(.9, np.array([268, 455, 790, 1310, 2050]) * (1 + .06 * k), [.16, .11, .07, .045, .03], [1, .8, .6, .4, .25], 2830 + k)
    shards = mix(1.2, *[(modes(.18, np.array([1900, 3300, 5100]) * (1 + .1 * (i % 4)), [.02, .013, .008], [1, .6, .4], 2840 + 7 * k + i), .05 + .05 * i, .5 - .04 * i) for i in range(9)])
    return reverb(mix(s, (body, 0, 1.3), (wood, .002, .9), (smack(.3, 2850 + k, 600, 5600, .012, 3), 0, 1.2), (tear(.9, 2855 + k, 900, .16), .004, .9), (shards, 0, .7)), .9, .14)


@sound('raiton.ikazuchi_torii.oitsuku', ja='置き去りにされた音が、いま追いつく', en='The sound that was left behind catches up', dist=176, dens=3.4)
def _(k):
    s = 4.6
    # 遠くから一気に近づく裂け目 → 空気の壁 → 長い尾
    rush = tvf(noise(.30, 2870, .5), glide(.30, 500, 2600, .16), glide(.30, 1800, 8200, .16), res=2) * np.interp(T(.30), [0, .24, .30], [.05, 1, .2])
    wall = drive(bp(noise(1.6, 2871, .8), 190, 2300) * hit(1.6, .0008, .20, .03) * 2.8 + sine(glide(1.6, 210, 58, .08)) * hit(1.6, .001, .26) * 1.2, 2.6)
    crack = mix(1.2, *[(tear(.6, 2875 + i, 1300, .07), .028 * i, 1 - .14 * i) for i in range(5)])
    yahane = mix(2.4, *[(koto(f, 1.8, 2885 + i, .7), .05 * i, .6) for i, f in enumerate((196, 293.7, 392, 587.3))])
    return mix(s, (rush, 0, .5), (wall, .06, 1.25), (smack(.5, 2880, 500, 5200, .016, 3), .06, 1.5), (crack, .06, .9), (hp(thunder(4.3, 2881, 1.35), 110), .08, .85), (yahane, .10, .5), (hp(thunder(2.4, 2882, .8), 130), .9, .35))


# ================================================================ 雷受け傘
def _abura(s, seed, lo=500, hi=3600, grain=140):
    """油紙の張る・こすれる音"""
    return bp(paper(s, seed, grain), lo, hi)


@sound('raiton.raigasa.hiraku', ja='番傘が開く', en='A paper parasol snaps open', dist=32)
def _(k):
    s = .8
    hone = [(modes(.10, np.array([620, 1180, 2100]) * (1 + .04 * (i % 5)), [.02, .012, .008], [1, .6, .3], 3000 + i), .01 + .012 * i, .32) for i in range(9)]
    haru = bp(noise(.3, 3010, .4), 180, 1500) * hit(.3, .002, .045) * 1.8 + sine(glide(.3, 190, 120, .04)) * hit(.3, .002, .06) * .9
    return reverb(mix(s, (whoosh(.22, 3011, 300, 2600, .7), 0, .8), *hone, (haru, .13, 1.2), (_abura(.35, 3012) * hit(.35, .002, .07), .13, .9), (tear(.3, 3013, 900, .05), .15, .4)), .5, .08)


@sound('raiton.raigasa.loop', ja='傘が回る', en='A parasol turns', loop=True, dist=20)
def _(k):
    s = 1.6
    t = T(s)
    ma = np.zeros(len(t))
    for i in range(8):                                              # 骨が風を切る: 一巡り八つ
        p = ((t / s * 8 - i) % 8)
        ma += np.exp(-((np.minimum(p, 8 - p)) / .30) ** 2)
    kaze = bp(noise(s, 3020, .5), 260, 1300) * (.25 + .75 * ma) * .6
    take_ = bp(noise(s, 3021, .2), 1500, 4200) * np.clip(ma - .75, 0, 1) * .5
    hum = (sine(np.full(len(t), 120.0)) * .10 + sine(np.full(len(t), 241.25)) * .05) * (.8 + .2 * np.sin(2 * np.pi * t / s * 4))
    return kaze + take_ + hum


@sound('raiton.raigasa.uke', ja='油紙が攻めを受け流す', en='Oiled paper sheds a blow', var=3, dist=32)
def _(k):
    s = .55
    tai = (bp(noise(.3, 3030 + k, .5), 240, 1900) * hit(.3, .001, .035) * 1.6 + sine(glide(.3, [300, 270, 330][k], 170, .03)) * hit(.3, .001, .07))
    return reverb(mix(s, (tai, 0, 1.2), (_abura(.3, 3034 + k) * hit(.3, .001, .06), .004, .8), (whoosh(.32, 3037 + k, 3000, 700, .3), .03, .6), (tear(.35, 3040 + k, 1300, .07), .02, .55)), .5, .08)


@sound('raiton.raigasa.tamaru', ja='雷の雫が溜まる', en='A drop of lightning gathers', var=2, dist=20)
def _(k):
    s = .6
    f = [880, 987.8][k]
    shizuku = sine(glide(.16, f * .72, f * 1.5, .05)) * hit(.16, .003, .035)
    return reverb(mix(s, (shizuku, 0, .8), (bell(f * 2, .5, 3050 + k, .16), .04, .4), (tear(.2, 3052 + k, 2200, .03, 9000), .03, .35)), .7, .16)


@sound('raiton.raigasa.hanatsu', ja='傘が唸って回り、玉を弾き飛ばす', en='The parasol whirls and flings the lightning back', dist=64)
def _(k):
    s = 1.3
    t = T(1.0)
    f = np.interp(t, [0, .10, .20, .30, 1.0], [6, 4, 38, 34, 9])   # ひねって溜め、一気に回って緩む
    fase = np.cumsum(f) / len(t)
    uta = bp(noise(1.0, 3060, .5), 260, 2300) * (.2 + .8 * (.5 + .5 * np.cos(2 * np.pi * fase)) ** 3) * np.interp(t, [0, .12, .20, .5, 1], [.15, .2, 1.3, .8, 0])
    hana = [(tear(.4, 3070 + i, 700 + 160 * i, .06), .20 + .018 * i, .42) for i in range(6)]
    ton = drive(bp(noise(.4, 3078, .6), 200, 1500) * hit(.4, .001, .06) * 1.8 + sine(glide(.4, 220, 95, .05)) * hit(.4, .001, .10), 1.6)
    return reverb(mix(s, (uta, 0, 1.2), (ton, .20, 1.1), (smack(.25, 3079, 700, 5200, .010, 3), .20, .9), (_abura(.3, 3080) * hit(.3, .002, .06), .20, .6), *hana), .6, .10)


@sound('raiton.raigasa.hajike', ja='雷の玉が弾ける', en='A bead of lightning bursts', var=3, dist=48)
def _(k):
    s = .7
    pon = bp(noise(.3, 3090 + k, .6), 320, 2600) * hit(.3, .001, .04) * 1.8 + sine(glide(.3, [420, 380, 460][k], 150, .03)) * hit(.3, .001, .06)
    return reverb(mix(s, (drive(pon, 1.6), 0, 1.2), (smack(.18, 3094 + k, 900, 6200, .007, 3), 0, .9), (tear(.5, 3097 + k, 1000, .09), .004, .8)), .5, .09)


@sound('raiton.raigasa.tojiru', ja='パチンと傘をたたむ', en='The parasol clicks shut', dist=32)
def _(k):
    s = .7
    pachi = modes(.16, [780, 1490, 2650, 3900], [.03, .02, .012, .008], [1, .8, .5, .3], 3100)
    shizuku = [(sine(glide(.08, 900 + 210 * i, 1500 + 260 * i, .03)) * hit(.08, .002, .018), .24 + .045 * i, .22) for i in range(4)]
    return reverb(mix(s, (_abura(.14, 3101) * np.interp(T(.14), [0, .10, .14], [.1, 1, 0]), 0, .7), (pachi, .10, 1.3), (smack(.1, 3102, 1200, 6000, .004, 2), .10, .9), (whoosh(.22, 3103, 500, 2600, .5), .17, .6), *shizuku), .6, .12)


# ================================================================ 雷でんでん
def _den(s, seed, f=196, up=1.0):
    """でんでん太鼓の皮: 小さく張った皮と、玉の当たる硬い音。尻に静電気"""
    kawa = modes(.5, np.array([f, f * 1.59, f * 2.14, f * 2.92]) * up, [.085, .06, .04, .025], [1, .75, .5, .3], seed)
    tama = modes(.08, [1450 * up, 2650 * up, 4100 * up], [.010, .007, .005], [1, .7, .4], seed + 1)
    return mix(s, (kawa, 0, 1.2), (tama, 0, .8), (bp(noise(.12, seed + 2, .4), 500, 2600) * hit(.12, .001, .016), 0, .7), (tear(.22, seed + 3, 2000, .045, 9000), .006, .45))


@sound('raiton.dendendaiko.den', ja='でんでん太鼓が鳴る', en='A rattle-drum beats', var=2, dist=24)
def _(k):
    return reverb(_den(.6, 3200 + 7 * k, [205, 216][k]), .5, .10)


@sound('raiton.dendendaiko.dededen', ja='デデンと雷が両側で鳴る', en='Thunder answers the drum on both sides', dist=56)
def _(k):
    s = 1.3
    ora = drive(bp(noise(.5, 3220, .6), 170, 1500) * hit(.5, .001, .07) * 1.9 + sine(glide(.5, 230, 88, .05)) * hit(.5, .001, .13), 1.8)
    ato = [(tear(.5, 3230 + i, 700, .09), .01 + .035 * i, .5) for i in range(3)]
    return reverb(mix(s, (_den(.9, 3221, 172), 0, 1.0), (ora, .002, 1.1), (smack(.25, 3224, 700, 5600, .010, 3), 0, .9), *ato), .8, .14)


# ================================================================ 稲妻車
@sound('raiton.inazuma_guruma.tobu', ja='丸まって跳ぶ', en='Someone leaps and curls up', dist=24)
def _(k):
    s = .8
    return mix(s, (whoosh(.30, 3300, 240, 1500, .5), .06, .9), (thump(.3, 170, 80, .04, .06), .09, .7), (whoosh(.34, 3301, 700, 3400, .6), .16, .7), (tear(.5, 3302, 900, .14, 8000) * np.interp(T(.5), [0, .22, .5], [.1, 1, .2]), .10, .8))


@sound('raiton.inazuma_guruma.loop', ja='雷の車輪が唸る', en='A wheel of lightning growls along', loop=True, dist=48)
def _(k):
    s = 1.2
    t = T(s)
    n = 22                                                           # 一回りに歯が十一。二回り
    fase = (t / s * n) % 1
    ha = np.exp(-fase * 7)
    kamu = bp(noise(s, 3310, .5), 380, 2600) * ha * 1.1
    uta = drive((np.sign(np.sin(2 * np.pi * t / s * 132)) * .16 + sine(np.full(len(t), 220 / s * 1.0)) * .14) * (.6 + .4 * ha), 1.4)
    hibana = bp(noise(s, 3311, .1), 3200, 9000) * (.10 + .30 * ha * (np.sin(2 * np.pi * t / s * 5) > .2))
    return kamu + bp(uta, 90, 2400) + hibana


@sound('raiton.inazuma_guruma.kezuru', ja='歯が削る', en='Teeth of lightning grind', var=3, dist=40)
def _(k):
    s = .5
    ha = mix(.3, *[(smack(.09, 3320 + 7 * k + i, 800, 5200, .005, 2), .022 * i, .9 - .12 * i) for i in range(5)])
    kin = modes(.25, np.array([1720, 2900, 4480]) * (1 + .06 * k), [.035, .022, .014], [1, .6, .4], 3340 + k)
    return reverb(mix(s, (ha, 0, 1.2), (kin, .004, .35), (bp(noise(.2, 3344 + k, .5), 260, 1700) * hit(.2, .001, .04) * 1.7, 0, 1.0), (tear(.3, 3347 + k, 1300, .07), .01, .6)), .4, .07)


@sound('raiton.inazuma_guruma.haneru', ja='車輪が弾けて跳ね上がる', en='The wheel bursts and flings its rider up', dist=48)
def _(k):
    s = 1.0
    hane = sine(glide(.35, 150, 420, .10)) * hit(.35, .002, .09)
    chiru = [(modes(.14, np.array([2100, 3500, 5200]) * (1 + .09 * (i % 4)), [.02, .013, .008], [1, .6, .4], 3360 + i), .04 + .035 * i, .34 - .03 * i) for i in range(8)]
    return reverb(mix(s, (smack(.25, 3350, 600, 5200, .010, 3), 0, 1.1), (hane, 0, .7), (tear(.6, 3351, 800, .11), .004, .9), (whoosh(.5, 3352, 400, 2600, .3), .06, .9), *chiru), .6, .11)


@sound('raiton.inazuma_guruma.kakato', ja='雷の踵が落ちる', en='A thunderous heel drops', dist=80)
def _(k):
    s = 1.5
    don = drive(bp(noise(.6, 3370, .7), 140, 1300) * hit(.6, .001, .09) * 2.0 + sine(glide(.6, 200, 62, .05)) * hit(.6, .001, .15) * 1.1, 2.0)
    ishi = mix(1.0, *[(bp(noise(.08, 3380 + i, .5), 500, 2600) * hit(.08, .001, .014), .10 + .06 * i + .015 * (i % 3), .55 - .05 * i) for i in range(9)])
    return reverb(mix(s, (don, 0, 1.3), (smack(.3, 3371, 500, 5600, .012, 3), 0, 1.1), (tear(.8, 3372, 700, .15), .006, .9), (ishi, 0, .7)), .8, .13)


# ================================================================ 稲光・影焼き
@sound('raiton.inabikari.pachin', ja='指が鳴り、光が弾ける', en='Fingers snap and the world goes white', dist=64)
def _(k):
    s = 1.5
    yubi = mix(.12, (modes(.10, [1180, 2050, 3300], [.016, .010, .007], [1, .7, .4], 3400), 0, 1.0), (bp(noise(.05, 3401, .3), 900, 5200) * hit(.05, .0008, .006), 0, 1.2))
    # 光: 音の抜けた一瞬のあと、薄い膜の張るような高い余韻と、乾いた遠雷
    maku = (bell(2637, 1.1, 3402, .5) * .35 + bell(3951, 1.1, 3403, .35) * .18) * np.interp(T(1.1), [0, .05, .3, 1.1], [0, 1, .5, 0])
    kawaki = mix(.9, *[(smack(.2, 3405 + i, 500, 4600, .008, 2), at, g) for i, (at, g) in enumerate(((0, 1.0), (.035, .7), (.09, .5), (.17, .32)))])
    to = drive(bp(noise(.9, 3410, .7), 120, 760) * hit(.9, .01, .22), 1.3)
    return reverb(mix(s, (yubi, 0, 1.4), (maku, .015, .8), (kawaki, .02, .9), (to, .05, .7)), 1.0, .16)


@sound('raiton.inabikari.yaku', ja='影が焼き付く', en='Shadows burn into the ground', dist=32)
def _(k):
    s = 1.8
    t = T(s)
    r = np.random.default_rng(3420)
    juu = bp(noise(s, 3421, .3), 1400, 6400) * np.interp(t, [0, .04, .25, 1.0, s], [0, 1, .45, .12, 0])
    hibi = np.zeros(len(t))
    for a in np.sort(r.uniform(.05, 1.5, 34)):
        i = int(a * len(t) / s); m = min(len(t) - i, 260)
        hibi[i:i + m] += r.uniform(.3, 1) * np.exp(-np.arange(m) / 40) * r.choice([-1, 1])
    return reverb(mix(s, (juu, 0, .9), (bp(hibi, 700, 5200), 0, 1.1), (sine(glide(.5, 160, 90, .1)) * hit(.5, .01, .12), 0, .5)), .5, .08)


@sound('raiton.inabikari.utsu', ja='影を打たれ、本人が痛む', en='A struck shadow hurts its owner', var=3, dist=40)
def _(k):
    s = .9
    niku = bp(noise(.3, 3430 + k, .6), 180, 1500) * hit(.3, .001, .04) * 1.9 + sine(glide(.3, [240, 220, 262][k], 100, .04)) * hit(.3, .001, .08)
    ura = np.flip(bell([1318, 1244, 1396][k], .4, 3435 + k, .12)) * .5            # 逆さの鈴: 影の側から届く
    return reverb(mix(s, (ura, 0, .5), (drive(niku, 1.7), .04, 1.2), (smack(.2, 3440 + k, 600, 5000, .008, 3), .04, .9), (tear(.5, 3444 + k, 900, .08), .045, .7)), .7, .12)

