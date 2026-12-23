"""印・溜め・発動の共通音"""
from dsp import *
from nksound import sound


@sound('cast.sign', ja='印を結ぶ', en='Hand sign', var=4, low=.35)
def _(k):
    """袖がはためき、掌が鋭く打ち合わさる。小さな拍子木のような芯を持たせて歯切れよく"""
    s = .30
    at = lambda x, d, g=1.0: np.roll(x, n(d)) * g
    snap = bp(noise(s, 10 + k), 1700, 7800) * hit(s, .0004, .009)
    clap = sum(at(bp(noise(s, 14 + k + 9 * i, .3), 650, 3000) * hit(s, .0006, .011), .004 + .006 * i, (1, .7, .45)[i]) for i in range(3))
    wood = modes(s, np.array([1480, 2630, 4210, 5900]) * (1 + .035 * k), [.038, .024, .015, .009], [1, .75, .5, .3], k)
    cloth = tvf(noise(s, 20 + k), 1500, np.interp(T(s), [0, .05, .3], [9000, 6000, 2200])) * swell(s, .05, 1.0, 3.0)
    palm = sine(glide(s, 260 + 14 * k, 150, .02)) * hit(s, .001, .022)
    return reverb(snap * 1.25 + clap * 1.1 + wood * .55 + cloth * .30 + palm * .45, .55, .16)


@sound('cast.release', ja='術を放つ', en='Technique released', var=2)
def _(k):
    s = .9
    boom = sine(glide(s, 170, 44, .07)) * hit(s, .002, .20)
    air = tvf(noise(s, 30 + k, .6), 90, np.interp(T(s), [0, .05, .5, .9], [6500, 3800, 500, 200])) * hit(s, .003, .16)
    ring = modes(s, [523, 784, 1046, 1568], [.22, .18, .14, .1], [.5, .4, .25, .15], k) * .3
    return reverb(drive(boom * 1.2 + air * .8, 1.5) + ring * .25, .9, .2)


@sound('cast.fizzle', ja='術がほどける', en='Technique fizzles', var=2)
def _(k):
    s = .55
    puff = tvf(noise(s, 40 + k, .8), 150, np.interp(T(s), [0, .12, .55], [3000, 1300, 250])) * swell(s, .1, 1, 2.2)
    drop = sine(glide(s, 420, 130, .15)) * hit(s, .004, .12) * wobble(s, 30, .6, k)
    return puff + drop * .35


def _loop(sec, fn):
    x = fn(sec + .4)
    return loop(x, .4)


@sound('cast.charge', ja='チャクラを練る', en='Chakra gathers', loop=True, vol=.7)
def _(k):
    def f(s):
        t = T(s)
        air = tvf(noise(s, 50, 1), 220, 900 + 500 * np.sin(2 * np.pi * t / 1.7), res=8) * wobble(s, 5, .6, 51)
        hum = (sine(73.4, s) + .6 * sine(110.1, s) + .35 * sine(146.9, s)) * (.8 + .2 * np.sin(2 * np.pi * 3 * t))
        return air * 1.2 + hum * .28
    return _loop(3.4, f)


@sound('cast.charge_fire', ja='炎が渦を巻く', en='Fire swirls', loop=True, vol=.85)
def _(k):
    def f(s):
        roar = tvf(noise(s, 60, 1.2), 70, 700 + 900 * (1 - wobble(s, 8, 1, 61)), res=4) * wobble(s, 11, .55, 62)
        hiss = bp(noise(s, 63), 2200, 7500) * wobble(s, 16, .8, 64) * .10
        crack = grains(s, 26, 65, 900, 5200, (.001, .010))
        return drive(roar * 2.2 + hiss + crack * .5 + sine(58, s) * .16, 1.6)
    return _loop(3.4, f)


@sound('cast.charge_wind', ja='風が集まる', en='Wind gathers', loop=True, vol=.75)
def _(k):
    def f(s):
        t = T(s)
        c = 700 + 420 * np.sin(2 * np.pi * t * .9) + 180 * np.sin(2 * np.pi * t * 2.3)
        return tvf(noise(s, 70, .8), c * .6, c * 1.5, res=14) * wobble(s, 6, .5, 71) + tvf(noise(s, 72, 1.6), 60, 260) * .7
    return _loop(3.4, f)


@sound('cast.charge_lightning', ja='雷が爆ぜる', en='Lightning crackles', loop=True, vol=.75)
def _(k):
    def f(s):
        t = T(s)
        buzz = drive(saw(100 + 3 * np.sin(2 * np.pi * 7 * t), seed=80) * wobble(s, 28, .95, 81), 5) * .30
        arc = hp(noise(s, 82), 2600) * (wobble(s, 34, 1, 83) ** 5) * 1.5
        zap = grains(s, 46, 84, 2200, 9500, (.0006, .006))
        return hp(buzz, 160) + arc * .8 + zap * .75 + sine(50, s) * .10
    return _loop(3.4, f)


@sound('cast.charge_earth', ja='大地が唸る', en='The earth groans', loop=True, vol=.85)
def _(k):
    def f(s):
        rum = lp(noise(s, 90, 1.8), 170) * wobble(s, 7, .7, 91) * 3
        grit = grains(s, 34, 92, 260, 1700, (.003, .016)) * .6
        return drive(rum + grit, 1.4)
    return _loop(3.4, f)
