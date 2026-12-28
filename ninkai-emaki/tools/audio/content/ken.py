"""刀。鋼の細い音と、紙・息・足。術のような鳴り物は使わない"""
from dsp import *
from nksound import sound
from parts import *


def scrape(s, seed, f0, f1, k=1.0):
    """刃と刃が擦れて走る: 近い倍音の束が滑る"""
    f = glide(s, f0, f1, s * .6)
    body = (sine(f) * .42 + sine(f * 1.503) * .28 + sine(f * 2.76) * .14) * (.55 + .45 * wobble(s, 80, .9, seed))
    return (body + bp(noise(s, seed + 1, .2), 1800, 8200) * .55) * k


@sound('sword.nagashi', ja='刃の上を滑らせる', en='Blade slides off the blade', var=3, vol=.95, field='taijutsu', dist=32)
def _(k):
    s = .62
    sl = scrape(s, 8100 + 7 * k, 1900 + 120 * k, 4200 + 260 * k) * env(s, (0, 0), (.012, 1), (.20, .7), (.34, 0), (s, 0)) * .55
    tick = metal(.45, 2700 + 180 * k, 8130 + k, .10, 1.1) * .5
    air = whoosh(.42, 8140 + k, 600, 3200, .45, .5, .5) * .45
    return reverb(mix(s, (tick, 0, 1), (sl, .004, 1), (air, .14, .8)), .7, .14, hi=9000)


@sound('sword.kiwami', ja='澄んだ一太刀', en='A clear cut', vol=1, field='taijutsu', dist=48)
def _(k):
    s = 1.5
    ring = metal(1.4, 4150, 8201, .42, .8) * .30 + metal(1.4, 6230, 8202, .30, .7) * .16
    cut = whoosh(.22, 8203, 1500, 9000, .22, .2, .9) * .9
    low = bp(noise(.5, 8204, .8), 70, 260) * hit(.5, .002, .07) * .9
    return reverb(mix(s, (cut, .10, 1), (ring, .20, 1), (low, .20, .7)), 1.4, .26, lo=120, hi=10000)


@sound('sword.furu', ja='血振り', en='Blade flicked clean', var=2, vol=.6, field='taijutsu', dist=16)
def _(k):
    s = .3
    return whoosh(s, 8300 + k, 900, 5200, .3, .25, .8) * .8 + bp(noise(s, 8310 + k), 2500, 7000) * hit(s, .001, .02) * .3
