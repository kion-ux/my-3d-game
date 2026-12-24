"""土遁"""
from dsp import *
from nksound import sound
from parts import smack, thump, whoosh


def crack(s, seed, size=1.0):
    """岩が割れて突き上がる: 硬い割れ音の束＋砂利＋低い突き上げ"""
    r = rng(seed)
    y = np.zeros(n(s))
    for i in range(5):
        at = 0 if i == 0 else r.uniform(.006, .11)
        f = np.array([190, 330, 545, 880, 1390, 2150]) * r.uniform(.8, 1.25) / size ** .5
        c = modes(.4, f, [.050, .042, .030, .020, .013, .009], r.uniform(.4, 1, 6), seed + i, bend=.12) + bp(noise(.4, seed + 10 + i), 500, 5200) * hit(.4, .0005, .014) * 1.6
        y += mix(s, (c, at, 1 if i == 0 else r.uniform(.3, .75)))
    up = sine(glide(s, 52, 105, .09)) * hit(s, .010, .11 * size) * 1.1
    grav = grains(s, np.interp(T(s), [0, .03, .25, s], [40, 420, 90, 0]), seed + 20, 260, 2600, (.002, .014)) * .55
    dust = tvf(noise(s, seed + 21, 1), 120, 900) * env(s, (0, 0), (.05, 1), (s, 0), curve=2) * .5
    return drive(y * .8 + up + grav + dust, 1.7)


@sound('doton.crack', ja='岩が突き出る', en='Rock erupts', var=4, dist=32)
def _(k):
    return crack(.9, 500 + 40 * k)


@sound('doton.iwayari.slam', ja='大地に掌を打つ', en='Palms strike the earth', dist=32)
def _(k):
    s = 1.1
    th = sine(glide(s, 105, 34, .06)) * hit(s, .001, .19) * 1.6
    sl = bp(noise(s, 700, .5), 180, 2400) * hit(s, .0006, .035) * 1.6
    return reverb(drive(th + sl + mix(s, (crack(.9, 710, 1.3), .03, .55)), 1.7), .9, .12, hi=2600)


@sound('doton.iwayari.pierce', ja='岩の槍が貫く', en='Stone spears pierce', var=4, dist=40)
def _(k):
    s = .85
    return mix(s, (crack(.8, 740 + 40 * k, .9), 0, 1), (tvf(noise(.25, 760 + k), 700, 4200) * swell(.25, .35), .0, .5))


@sound('doton.rumble', ja='地鳴り', en='Ground rumbles', var=2, dist=48)
def _(k):
    s = 2.6
    return drive(lp(noise(s, 900 + k, 1.8), 140) * wobble(s, 8, .6, 901 + k) * env(s, (0, 0), (.1, 1), (1.2, .7), (s, 0)) * 4 + grains(s, 50, 902 + k, 200, 1500, (.003, .02)) * env(s, (0, .3), (.5, 1), (s, 0)) * .5, 1.5)


@sound('doton.crumble', ja='岩が崩れる', en='Rock crumbles', var=3, dist=24)
def _(k):
    s = 1.2
    return grains(s, np.interp(T(s), [0, .1, .5, s], [160, 260, 90, 0]), 930 + k, 180, 2600, (.002, .02)) + lp(noise(s, 940 + k, 1.5), 260) * env(s, (0, 0), (.06, 1), (s, 0), curve=1.7) * 1.4


# ---------------------------------------------------------------- 石礫
def pebble(s, seed, base=820, tau=.030, amp=1.0):
    """丸石どうしの硬く短い「コッ」。石は倍音が整わず、すぐ止まる"""
    r = rng(seed)
    f = np.array([1, 1.62, 2.31, 3.48, 4.9]) * base * r.uniform(.94, 1.06, 5)
    return modes(s, f, [tau, tau * .7, tau * .5, tau * .3, tau * .2], [1, .7, .55, .35, .2], seed, bend=.05) * amp + bp(noise(s, seed + 5), 900, 5600) * hit(s, .0003, .006) * 1.1


@sound('doton.ishitsubute.rise', ja='石が浮き上がる', en='Stones leap from the ground', dist=20)
def _(k):
    s = .95
    y = mix(s, (thump(.4, 150, 62, .05, .10), 0, .9), (bp(noise(.3, 1201, .6), 260, 1900) * hit(.3, .001, .045), 0, 1.0))
    for i in range(6):
        y += mix(s, (pebble(.2, 1210 + i, 520 + 95 * i, .035), .035 + .042 * i, .55 - .04 * i))
    grit = grains(s, np.interp(T(s), [0, .05, .3, s], [120, 320, 90, 20]), 1230, 700, 4200, (.002, .010)) * .5
    lift = tvf(noise(s, 1231, .7), 200, np.interp(T(s), [0, .28, s], [500, 1900, 500])) * swell(s, .28, 1.4, 2.2) * .5
    return reverb(drive(y + grit + lift, 1.4), .5, .08)


@sound('doton.ishitsubute.flick', ja='石を弾く', en='Stone is flicked', var=4, dist=20)
def _(k):
    s = .34
    snap = pebble(s, 1260 + 11 * k, 690 + 40 * k, .022) + smack(s, 1261 + 11 * k, 420, 3600, .012) * .7
    return drive(snap + thump(s, 230, 110, .02, .035) * .7 + mix(s, (whoosh(.28, 1262 + 11 * k, 600, 3400, .22), .004, .55)), 1.5)


@sound('doton.ishitsubute.hit', ja='石つぶてが当たる', en='Stone pellet hits', var=4, dist=24)
def _(k):
    s = .5
    y = pebble(s, 1300 + 13 * k, 560 + 55 * k, .040, 1.1) + thump(s, 260, 120, .02, .045) * .9 + bp(noise(s, 1302 + 13 * k), 380, 2600) * hit(s, .0005, .020) * 1.2
    return drive(y + mix(s, (grains(.4, 130, 1303 + k, 900, 5000, (.002, .008)) * env(.4, (0, 1), (.4, 0)), .03, .45)), 1.6)


@sound('doton.ishitsubute.tap', ja='石が跳ねる', en='Stone skips', var=4, dist=18)
def _(k):
    s = .3
    return pebble(s, 1340 + 7 * k, 980 + 70 * k, .024) + thump(s, 320, 170, .015, .02) * .5 + mix(s, (grains(.22, 90, 1345 + k, 1200, 5200, (.002, .006)), .02, .35))


@sound('doton.ishitsubute.thud', ja='大きな石がめり込む', en='Heavy stone slams home', var=2, dist=32)
def _(k):
    s = .95
    y = thump(s, 190, 58, .05, .13) * 1.2 + crack(s, 1370 + 30 * k, .8) * .8 + pebble(s, 1371 + 30 * k, 340, .07, 1.0)
    y += mix(s, (pebble(.2, 1372 + k, 720, .02), .20, .35), (pebble(.2, 1373 + k, 800, .02), .31, .22), (pebble(.2, 1374 + k, 860, .02), .38, .14))
    return reverb(drive(y, 1.5), .5, .08)
