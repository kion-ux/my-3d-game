"""雷遁"""
from dsp import *
from nksound import sound
from parts import drop, metal, thump, whoosh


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
