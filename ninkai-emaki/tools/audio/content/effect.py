"""体の異変・忍法のしるし"""
from dsp import *
from nksound import sound
from parts import *


@sound('effect.exhaust', ja='チャクラが尽きる', en='Chakra exhausted', vol=.9)
def _(k):
    s = 1.6
    beat = lambda at, g: (thump(.4, 78, 42, .03, .08), at, g)
    breath_ = tvf(noise(s, 2700, .6), 400, 1900) * env(s, (0, 0), (.45, .7), (.7, .1), (1.1, .8), (s, 0)) * .5
    return mix(s, beat(0, 1), beat(.17, .7), beat(.78, .9), beat(.95, .6)) + breath_


@sound('effect.chill', ja='体が凍える', en='Chilled', var=2, vol=.8)
def _(k):
    s = 1.0
    return reverb(grains(s, 110 * np.exp(-T(s) / .3), 2720 + k, 2600, 9500, (.002, .03)) * .7 + metal(s, 3600 + 200 * k, 2725 + k, .22, .9) * .14 + tvf(noise(s, 2728 + k), 3500, 9000) * swell(s, .15, 1, 2) * .3, .9, .24, hi=9000)


@sound('effect.terror', ja='恐怖に呑まれる', en='Seized by terror', vol=.9)
def _(k):
    s = 2.0
    t = T(s)
    x = sum(sine(f * (1 + .006 * np.sin(2 * np.pi * (3 + i) * t)), s) for i, f in enumerate((55, 58.3, 82.4, 87.3))) * .3
    return reverb(drive(x * env(s, (0, 0), (.9, 1), (1.05, .5), (s, 0)) + tvf(noise(s, 2740, 1), 200, 300 + 1400 * swell(s, .5)) * swell(s, .48, 2, 3) * 1.3, 1.6), 1.6, .24)


@sound('effect.paralysis', ja='体が痺れる', en='Paralysed', var=2, vol=.8)
def _(k):
    s = .6
    return hp(drive(saw(96 + 7 * k, s) * wobble(s, 42, 1, 2760 + k), 6), 220) * hit(s, .002, .16) * .5 + grains(s, 150 * np.exp(-T(s) / .15), 2765 + k, 2200, 9500, (.0005, .005)) * .9


@sound('ninpo.substitute', ja='変わり身', en='Substitution', dist=32, field='effect')
def _(k):
    import move  # 変わり身は身のこなしと同じ煙の音を少し低く
    return pitch(move._sub(0), .92)
