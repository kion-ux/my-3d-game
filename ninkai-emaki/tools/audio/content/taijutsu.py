"""体術・刀・守り"""
from dsp import *
from nksound import sound
from parts import *


@sound('taijutsu.whoosh_light', ja='拳が空を切る', en='Fist cuts the air', var=4, vol=.7)
def _(k):
    s = .24 + .02 * (k % 2)
    return whoosh(s, 1600 + 10 * k, 480 + 60 * k, 2500 + 260 * k, .40, .35, .35)


@sound('taijutsu.whoosh_heavy', ja='蹴りが唸る', en='Kick roars', var=3, vol=.85)
def _(k):
    s = .40
    return drive(whoosh(s, 1650 + 10 * k, 240, 1500 + 160 * k, .42, 1.0, .25), 1.4)


@sound('taijutsu.whoosh_blade', ja='刃が風を裂く', en='Blade cuts the wind', var=4, vol=.8)
def _(k):
    s = .30
    x = whoosh(s, 1700 + 10 * k, 900, 5000 + 400 * k, .36, .22, .8)
    return x + metal(s, 3100 + 170 * k, 1705 + k, .12, 1.1) * swell(s, .3, 1, 2) * .12


@sound('taijutsu.hit_light', ja='打撃', en='Strike lands', var=5, dist=24)
def _(k):
    s = .42
    f = 150 + 13 * ((k * 3) % 5)
    x = thump(s, f, 52, .030, .055) + smack(s, 1750 + 10 * k, 420, 3600 + 300 * k, .012) * .85 + mix(s, (smack(.2, 1755 + k, 900, 6000, .006), .011, .35))
    return reverb(drive(x, 1.6), .32, .13, hi=3800)


@sound('taijutsu.hit_heavy', ja='重い一撃', en='Heavy blow lands', var=4, dist=32)
def _(k):
    s = .8
    x = thump(s, 175 - 10 * k, 38, .042, .13, 3) * 1.25 + smack(s, 1810 + 10 * k, 300, 3000, .020, 4) + mix(s, (smack(.3, 1815 + k, 700, 5200, .010), .018, .5))
    crunch = grains(s, 380 * np.exp(-T(s) / .05), 1820 + k, 260, 2200, (.002, .010)) * .6
    air = tvf(noise(s, 1830 + k, .9), 90, 300 + 2600 * np.exp(-T(s) / .05)) * hit(s, .002, .09) * .9
    return reverb(drive(x + crunch + air, 1.9), .6, .16, hi=3000)


@sound('taijutsu.hit_blade', ja='斬撃が決まる', en='Blade lands', var=4, dist=24)
def _(k):
    s = .55
    slice_ = tvf(noise(s, 1860 + 10 * k), 1400 + 3600 * np.exp(-T(s) / .05), 12000) * hit(s, .001, .055) * 1.2
    ring = metal(s, 2500 + 190 * k, 1865 + k, .16, 1.0) * .20
    return reverb(drive(slice_ + ring + thump(s, 130, 55, .03, .05) * .7 + smack(s, 1868 + k, 500, 2800, .012) * .5, 1.5), .4, .14)


@sound('taijutsu.parry', ja='弾き返す', en='Parried', var=3, dist=40)
def _(k):
    s = 1.3
    clash = metal(s, 1750 + 140 * k, 1900 + 10 * k, .50, 1.15) * .55 + metal(s, 2630 + 90 * k, 1905 + k, .28, 1.2) * .35
    spark = grains(s, 260 * np.exp(-T(s) / .07), 1910 + k, 3800, 12000, (.0004, .004)) * .5
    return reverb(drive(clash + smack(s, 1915 + k, 1800, 9000, .006) * .9 + spark + thump(s, 210, 90, .02, .03) * .5, 1.4), 1.0, .22, hi=9000)


@sound('taijutsu.guard_raise', ja='構える', en='Guard raised', var=2, vol=.6)
def _(k):
    s = .26
    return whoosh(s, 1950 + k, 420, 1500, .35, .4, .2) * .8 + bp(noise(s, 1955 + k, .3), 700, 3400) * hit(s, .002, .02) * .5


@sound('taijutsu.guard', ja='受け止める', en='Blocked', var=3, dist=24)
def _(k):
    s = .45
    return reverb(drive(thump(s, 190, 72, .02, .05) + wood(s, 420 + 40 * k, 1970 + k, .045) * .7 + smack(s, 1975 + k, 600, 3200, .012) * .6, 1.6), .35, .12)


@sound('taijutsu.guard_break', ja='守りが崩れる', en='Guard broken', dist=32)
def _(k):
    s = 1.0
    x = thump(s, 220, 44, .05, .16, 3) + metal(s, 1180, 1990, .22, .8) * .35 + grains(s, 420 * np.exp(-T(s) / .09), 1995, 500, 5200, (.001, .010)) * .8
    return reverb(drive(x + smack(s, 1998, 400, 5200, .024, 4), 2), .8, .18)


@sound('taijutsu.land', ja='地に叩きつけられる', en='Slams into the ground', var=2, dist=24)
def _(k):
    s = .7
    return drive(thump(s, 120, 40, .04, .10) + bp(noise(s, 2010 + k, .7), 120, 1500) * hit(s, .001, .05) * 1.5 + grains(s, 160 * np.exp(-T(s) / .12), 2015 + k, 300, 2400, (.002, .01)) * .5, 1.7)


@sound('sword.swing', ja='刀を振るう', en='Sword swings', var=4, vol=.85, field='taijutsu')
def _(k):
    s = .34
    return whoosh(s, 2040 + 10 * k, 760, 4600 + 350 * k, .36, .3, .8) + metal(s, 3300 + 150 * k, 2045 + k, .16, 1.1) * swell(s, .28, 1, 2) * .16


@sound('sword.swing_heavy', ja='大きく斬り下ろす', en='Heavy slash', var=2, field='taijutsu')
def _(k):
    s = .55
    return drive(whoosh(s, 2090 + 10 * k, 420, 3600, .40, .8, .7) + metal(s, 2300, 2095 + k, .24, 1.0) * swell(s, .35, 1, 2) * .16, 1.3)


@sound('sword.draw', ja='鯉口を切る', en='Blade drawn', field='taijutsu')
def _(k):
    s = 1.1
    sl = tvf(noise(s, 2120), 1500 + 5200 * np.minimum(1, T(s) / .26), 13000) * env(s, (0, 0), (.02, .5), (.24, 1), (.30, 0), (s, 0)) * .8
    return reverb(sl + mix(s, (metal(.8, 2900, 2125, .42, 1.2) * .5, .23, 1)) + wood(s, 900, 2128, .02) * .5, .9, .2, hi=9000)


# ------------------------------------------------------------ 術

@sound('taijutsu.breath', ja='鋭く息を吐く', en='Sharp breath', var=3, vol=.8, dist=16)
def _(k):
    s = .30
    air = tvf(noise(s, 2210 + 9 * k, .5), 500 + 120 * k, 2600 - 900 * T(s) / s) * env(s, (0, 0), (.012, 1), (.07, .55), (.20, .12), (s, 0))
    voice = sine(glide(s, 215 + 14 * k, 120, .06)) * hit(s, .006, .045) * .55
    cloth = tvf(noise(s, 2215 + k), 1800, 5200) * hit(s, .001, .018) * .5
    return drive(air * 1.3 + voice + cloth, 1.6)


@sound('taijutsu.renga.fist', ja='拳が骨を打つ', en='Knuckles crack home', var=4, dist=24)
def _(k):
    s = .34
    bone = modes(s, [460 + 38 * k, 905 + 61 * k, 1690 + 90 * k, 2650], [.030, .022, .013, .008], [1, .8, .55, .3], 2230 + k)
    x = smack(s, 2235 + 7 * k, 520, 3800, .011) + bone * .9 + thump(s, 330 + 22 * k, 170, .020, .030) * .5
    cloth = tvf(noise(s, 2238 + k), 1500, 4800) * env(s, (0, 0), (.03, 0), (.045, .5), (.13, 0), (s, 0)) * .30
    return reverb(drive(x, 1.7) + cloth, .22, .09, hi=4200)


@sound('taijutsu.renga.kick', ja='回し蹴りが薙ぎ倒す', en='Roundhouse lands', var=3, dist=28)
def _(k):
    s = .60
    shin = modes(s, [310 + 22 * k, 640 + 30 * k, 1180, 2100], [.055, .038, .020, .012], [1, .8, .5, .3], 2260 + k)
    x = thump(s, 270 - 9 * k, 132, .030, .055, 2.6) * .7 + smack(s, 2263 + 7 * k, 420, 3300, .018, 3.5) + shin * .9
    flap = tvf(noise(s, 2268 + k), 900, 3600) * wobble(s, 46, .9, 2269 + k) * env(s, (0, 0), (.05, .7), (.24, .25), (s, 0)) * .45
    return reverb(drive(x, 1.8) + flap, .4, .12, hi=3600)


@sound('taijutsu.renga.palm', ja='掌底が空気ごと打ち抜く', en='Palm blasts through the air', var=2, dist=36)
def _(k):
    s = .95
    x = thump(s, 230, 105, .045, .10, 3) * .8 + smack(s, 2290 + 7 * k, 330, 3000, .024, 4) + mix(s, (smack(.3, 2294 + k, 800, 4600, .012), .016, .6))
    drum = modes(s, [238, 402, 566, 742], [.17, .11, .07, .05], [1, .6, .4, .25], 2297)
    air = tvf(noise(s, 2299 + k, .6), 220, 500 + 3200 * np.exp(-T(s) / .07)) * hit(s, .003, .12)
    return reverb(drive(x + drum * .7 + air * .9, 1.8), .6, .15, hi=3600)


@sound('taijutsu.renga.bite', ja='顎が噛み合う', en='Fangs snap shut', dist=28)
def _(k):
    s = .62
    clack = wood(s, 980, 2310, .050) + mix(s, (wood(.4, 1240, 2312, .040), .010, .8), (wood(.4, 760, 2313, .060), .021, .55))
    gnash = grains(s, 210 * np.exp(-T(s) / .06), 2315, 900, 4200, (.001, .006)) * .5
    return reverb(drive(clack + gnash + smack(s, 2316, 700, 4200, .008) * .6, 1.5), .5, .17, hi=5600)


@sound('taijutsu.renga.wall', ja='体が壁にめり込む', en='Body cracks the wall', var=2, dist=32)
def _(k):
    s = 1.3
    x = thump(s, 165, 46, .04, .12, 3) + smack(s, 2330 + 5 * k, 300, 2600, .026, 4)
    split = grains(s, 460 * np.exp(-T(s) / .07), 2333 + k, 500, 4200, (.001, .010)) * .9
    fall = grains(s, 90 * swell(s, .35, 1.2, 1.6), 2336 + k, 700, 3600, (.002, .014)) * .55
    return reverb(drive(x + split, 1.8) + fall, .6, .14, hi=4200)
