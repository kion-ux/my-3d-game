"""風遁"""
from dsp import *
from nksound import sound
from parts import whoosh


@sound('futon.gust', ja='突風', en='Gust blows', var=3, dist=32)
def _(k):
    s = .9
    return drive(whoosh(s, 1000 + 10 * k, 260, 1900, .28, .9, .3, 1.4, 1.8), 1.3)


@sound('futon.blade', ja='風の刃が走る', en='Wind blade slices', var=3, dist=32)
def _(k):
    s = .55
    x = whoosh(s, 1040 + 10 * k, 900, 5200, .22, .25, .9, 1.2, 2.2)
    ring = tvf(noise(s, 1050 + k), 3000 + 2600 * np.exp(-T(s) / .1), 11000, res=6) * hit(s, .004, .10) * .5
    return drive(x + ring, 1.3)


def howl(s, seed, f0=420, depth=240, slow=.7):
    """竜巻の唸り: 逆位相でうねる2本の共鳴と、地を這う低音"""
    t = T(s)
    a, b = f0 + depth * np.sin(2 * np.pi * slow * t), f0 * 1.9 - depth * 1.3 * np.sin(2 * np.pi * slow * 1.43 * t + 1)
    w = noise(s, seed, .5)
    x = tvf(w, a * .72, a * 1.32, slope=34, res=15) * 1.1 + tvf(noise(s, seed + 1, .3), b * .8, b * 1.25, slope=34, res=13) * .6
    low = lp(noise(s, seed + 2, 1.7), 150) * wobble(s, 6, .6, seed + 3) * 3.4
    spin = .62 + .38 * np.sin(2 * np.pi * 4.4 * t)
    hiss = bp(noise(s, seed + 4), 2600, 9000) * (.05 + .10 * spin)
    return x * spin + low + hiss


@sound('futon.senpuujin.cast', ja='旋風を巻き起こす', en='Whirlwind rises', dist=40)
def _(k):
    s = 1.5
    up = howl(s, 1100, 300, 160, 1.1) * env(s, (0, 0), (.45, 1), (.9, .75), (s, 0), curve=1.2)
    return drive(whoosh(s, 1110, 240, 2600, .30, 1.1, .4, 1.6, 1.7) * 1.2 + up * .9, 1.5)


@sound('futon.senpuujin.loop', ja='旋風が唸る', en='Whirlwind howls', loop=True, dist=40, vol=.9)
def _(k):
    x = howl(4.6, 1130)
    deb = grains(4.6, 16, 1140, 300, 2600, (.002, .012)) * .35
    return loop(drive(x + deb, 1.4), .6)


@sound('futon.senpuujin.burst', ja='旋風が弾ける', en='Whirlwind bursts', dist=48)
def _(k):
    s = 1.6
    boom = sine(glide(s, 130, 36, .09)) * hit(s, .003, .26) * 1.1
    return reverb(drive(whoosh(s, 1160, 220, 3200, .10, 1.4, .6, 1, 2.4) * 1.7 + boom, 1.7), 1.0, .14)
