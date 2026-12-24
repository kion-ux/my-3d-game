"""雷遁"""
from dsp import *
from nksound import sound
from parts import drop, metal, smack, thump, whoosh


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
