"""身のこなし"""
from dsp import *
from nksound import sound
from parts import *


@sound('move.dash', ja='地を蹴る音', en='Quick dash', var=4, vol=.8)
def _(k):
    s = .42
    x = whoosh(s, 2200 + 10 * k, 380, 3300 + 240 * k, .20, .7, .5, 1.1, 2.4)
    return drive(x + smack(s, 2205 + k, 250, 1800, .018) * .55 + thump(s, 130, 60, .02, .035) * .5, 1.3)


@sound('move.air_jump', ja='宙を蹴る音', en='Air step', var=2, vol=.75)
def _(k):
    s = .42
    c = np.interp(T(s), [0, .05, .16, s], [500, 900, 2700, 1500])
    return tvf(noise(s, 2240 + k, .5), c * .6, c * 1.4, res=8) * hit(s, .004, .10) * 1.6 + thump(s, 240, 110, .03, .04) * .5


@sound('move.wall_jump', ja='壁を蹴る音', en='Wall kick', var=2, vol=.85)
def _(k):
    s = .42
    return drive(thump(s, 170, 62, .025, .05) + smack(s, 2260 + k, 350, 2800, .015) * .7 + whoosh(s, 2265 + k, 400, 2100, .25, .4, .3, 1, 2.4) * .8 + grains(s, 90 * np.exp(-T(s) / .1), 2270 + k, 500, 3200, (.001, .008)) * .4, 1.4)


@sound('move.charge_jump', ja='大きく跳ぶ音', en='Mighty leap', var=2, dist=24)
def _(k):
    s = .8
    return drive(thump(s, 120, 40, .06, .12) * 1.1 + whoosh(s, 2290 + 5 * k, 260, 2800, .22, 1, .4, 1, 2) * 1.2 + grains(s, 150 * np.exp(-T(s) / .15), 2295 + k, 280, 2400, (.002, .01)) * .45, 1.6)


@sound('move.vault', ja='飛び越える音', en='Vault', var=3, vol=.6)
def _(k):
    s = .30
    return whoosh(s, 2310 + 5 * k, 360, 1500 + 120 * k, .35, .4, .25) + smack(s, 2315 + k, 400, 2200, .010) * .5


@sound('move.land_roll', ja='受け身を取る音', en='Rolls to land', var=2, vol=.8)
def _(k):
    s = .55
    r = tvf(noise(s, 2340 + k, .5), 220, 2600) * wobble(s, 22, .85, 2345 + k) * swell(s, .3, 1, 1.8)
    return thump(s, 105, 52, .03, .05) * .7 + r * 1.2


@sound('move.land_hard', ja='重い着地音', en='Heavy landing', var=2, dist=24)
def _(k):
    s = .8
    return reverb(drive(thump(s, 125, 34, .045, .13, 3) * 1.2 + bp(noise(s, 2360 + k, .8), 110, 1600) * hit(s, .001, .06) * 1.6 + grains(s, 240 * np.exp(-T(s) / .12), 2365 + k, 260, 2600, (.002, .012)) * .6, 1.8), .5, .12, hi=2400)


@sound('move.splash', ja='水しぶき', en='Splash', var=3, vol=.8)
def _(k):
    s = .6
    r = rng(2380 + k)
    x = tvf(noise(s, 2385 + k, .4), 380, 900 + 4800 * np.exp(-T(s) / .08)) * hit(s, .004, .11) * 1.3
    for i in range(7):
        x = x + drop(s, r.uniform(420, 900), r.uniform(1100, 2300), r.uniform(.03, .36), r.uniform(.010, .026)) * r.uniform(.08, .26)
    return x


def _sub(k):
    s = .85
    pop = drive(sine(glide(s, 330 - 20 * k, 74, .035)) * hit(s, .001, .055), 2.4) * 1.1
    puff = tvf(noise(s, 2410 + k, .7), 130, 500 + 4200 * np.exp(-T(s) / .09)) * hit(s, .004, .14) * 1.7
    log = mix(s, (wood(.5, 310, 2415 + k, .07), .16, .55), (wood(.4, 285, 2418 + k, .05), .29, .25))
    return reverb(drive(pop + puff, 1.5) + log, .5, .14)


@sound('move.substitute', ja='変わり身の煙', en='Body replacement', var=2, dist=32)
def _(k):
    return _sub(k)


@sound('move.wall_step', ja='壁を駆ける音', en='Runs along the wall', var=4, vol=.45)
def _(k):
    s = .16
    return thump(s, 190 + 12 * k, 95, .012, .018) * .8 + smack(s, 2440 + k, 500, 2600 + 200 * k, .007) * .6


@sound('move.water_step', ja='水面を駆ける音', en='Runs on water', var=4, vol=.45)
def _(k):
    s = .28
    r = rng(2460 + k)
    x = tvf(noise(s, 2465 + k, .3), 700, 5200) * hit(s, .003, .030) * .7
    return x + drop(s, r.uniform(380, 520), r.uniform(1000, 1500), .004, .020) * .7 + drop(s, r.uniform(700, 900), r.uniform(1700, 2300), .055, .012) * .3
