"""火遁"""
from dsp import *
from nksound import sound


def breath(s, seed, weight=1.0):
    t = T(s)
    body = tvf(noise(s, seed, 1.0), 90, np.interp(t, [0, .07, s * .5, s], [500, 5600, 2600, 350]), res=3) * wobble(s, 26, .5, seed + 1)
    low = lp(noise(s, seed + 2, 1.7), 190) * wobble(s, 13, .5, seed + 3) * 3.2 * weight
    hiss = bp(noise(s, seed + 4), 3000, 9500) * .16 * wobble(s, 20, .7, seed + 5)
    e = env(s, (0, 0), (.035, 1), (.12, .86), (s * .55, .66), (s, 0), curve=1.2)
    return drive((body * 1.7 + low + hiss) * e + grains(s, np.interp(t, [0, .2, s], [10, 60, 8]), seed + 6, 700, 4800, (.001, .012)) * .32, 1.9)


def blast(s, seed, size=1.0):
    """爆発: 破裂 → 腹に来る低音 → 破片と残り火 → 遠い響き"""
    t = T(s)
    snap = noise(s, seed) * hit(s, .0004, .010) * 1.2 + hp(noise(s, seed + 1), 1800) * hit(s, .0004, .035) * .6
    body = tvf(noise(s, seed + 2, .9), None, 260 + 5200 * np.exp(-t / .16) + 700 * np.exp(-t / .6)) * hit(s, .002, .30 * size, .03) * 2.6
    sub = sine(glide(s, 118 / size ** .5, 29, .13 * size)) * hit(s, .002, .36 * size, .05) * 1.7
    second = tvf(noise(s, seed + 3, 1.2), None, 900) * mix(s, (hit(s - .09, .012, .22 * size), .09, 1)) * 1.3
    rumble = lp(noise(s, seed + 4, 1.8), 150) * env(s, (0, 0), (.12, 1), (s * .4, .5), (s, 0), curve=1.6) * wobble(s, 9, .6, seed + 5) * 4
    fire = tvf(noise(s, seed + 6, 1), 160, 1500) * env(s, (0, 0), (.2, .8), (s * .6, .25), (s, 0)) * wobble(s, 17, .7, seed + 7) * .8
    deb = grains(s, np.interp(t, [0, .10, .35, 1.4, s], [0, 0, 120, 26, 0]), seed + 8, 240, 3800, (.002, .022)) * .8
    return reverb(drive(squash(snap + body + sub + second, .75) * 1.3 + rumble + fire, 2.4) + deb * .34, 1.8, .16, hi=3200)


@sound('katon.breath', ja='炎を吐く', en='Flames roar', var=2, dist=32)
def _(k):
    return breath(1.3, 100 + 20 * k)


@sound('katon.burst', ja='火が爆ぜる', en='Fire bursts', var=3, dist=32)
def _(k):
    return blast(1.7, 160 + 20 * k, .6)


@sound('katon.burst_large', ja='大きな爆炎', en='Great fire explosion', var=2, dist=64)
def _(k):
    return blast(3.0, 240 + 20 * k, 1.0)


@sound('katon.guren_ohdama.breath', ja='紅蓮の大玉を吐き出す', en='Crimson sphere roars forth', dist=48)
def _(k):
    s = 1.7
    push = sine(glide(s, 150, 38, .11)) * hit(s, .003, .28)
    return drive(breath(s, 300, 1.5) + push * 1.1, 1.3)


@sound('katon.guren_ohdama.fly', ja='火の玉が唸る', en='Fireball hums', loop=True, dist=32)
def _(k):
    s = 2.4
    t = T(s)
    x = tvf(noise(s, 330, 1.2), 60, 900 + 500 * np.sin(2 * np.pi * 5 * t), res=5) * (.65 + .35 * np.sin(2 * np.pi * 10 * t)) * wobble(s, 18, .4, 331)
    return loop(drive(x * 2.4 + grains(s, 30, 332, 800, 4000, (.001, .008)) * .3, 1.6), .4)


@sound('katon.guren_ohdama.burst', ja='紅蓮大玉が炸裂する', en='Crimson sphere detonates', dist=80)
def _(k):
    return blast(3.8, 360, 1.35)


@sound('katon.fire_small', ja='火がつく', en='Fire catches', var=3)
def _(k):
    s = .5
    return tvf(noise(s, 400 + k, .8), 180, np.interp(T(s), [0, .06, .5], [900, 3600, 500])) * swell(s, .16, 1, 2) + grains(s, 30, 410 + k, 900, 4000, (.001, .008)) * .4
