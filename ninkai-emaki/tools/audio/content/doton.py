"""土遁"""
from dsp import *
from nksound import sound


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
