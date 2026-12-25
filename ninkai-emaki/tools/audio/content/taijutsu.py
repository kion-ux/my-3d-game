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


@sound('sword.koiguchi', ja='鯉口を切る', en='Thumb pushes the guard', vol=.7, field='taijutsu', dist=12)
def _(k):
    s = .28
    return mix(s, (metal(.24, 3400, 2101, .05, 1.0) * .55, .012, 1), (wood(.2, 760, 2102, .018), 0, .9)) + bp(noise(s, 2103), 1200, 5200) * hit(s, .001, .012) * .5


@sound('sword.sheath', ja='刀を納める', en='Blade sheathed', field='taijutsu', dist=20)
def _(k):
    s = 1.05
    sl = tvf(noise(s, 2107), 5200 - 3600 * np.minimum(1, T(s) / .52), 11000) * env(s, (0, 0), (.05, .30), (.44, .85), (.52, 0), (s, 0)) * .6
    end = mix(s, (wood(.3, 620, 2108, .035), .53, 1.0), (metal(.5, 2500, 2109, .13, .9) * .42, .535, 1))
    return reverb(sl + end, .8, .18, hi=8000)


@sound('sword.drag', ja='大物が地を擦る', en='Heavy weapon scrapes the ground', var=2, vol=.8, field='taijutsu', dist=20)
def _(k):
    s = .55
    rub = bp(noise(s, 2111 + k, .4), 260, 2600) * env(s, (0, 0), (.04, .8), (.30, 1), (.40, .25), (s, 0)) + grains(s, 130, 2113 + k, 500, 3600, (.003, .014)) * env(s, (0, .3), (.3, 1), (s, 0)) * .7
    return drive(rub + metal(s, 1500 + 120 * k, 2115 + k, .20, .8) * env(s, (0, .2), (.3, .7), (s, 0)) * .22, 1.5)


@sound('sword.twirl', ja='長柄を回す', en='Polearm whirls', var=2, vol=.8, field='taijutsu', dist=20)
def _(k):
    s = .75
    one = whoosh(.26, 2120 + k, 380, 1900, .5, .7, .4)
    return mix(s, (one, 0, .7), (one, .15, .9), (one, .30, 1), (one, .44, .7))


@sound('sword.draw', ja='刀を抜く', en='Blade drawn', field='taijutsu')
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


@sound('taijutsu.shunpo.vanish', ja='姿がかき消える', en='Vanishes in a flicker', var=2, dist=20)
def _(k):
    s = .42
    suck = tvf(noise(s, 2360 + 5 * k, .3), 420 + 2600 * (T(s) / s) ** 1.4, 1300 + 5200 * (T(s) / s) ** 1.2) * env(s, (0, 0), (.09, 1), (.13, .05), (s, 0))
    snap = mix(s, (smack(.2, 2364 + k, 900, 5200, .006), .125, .9), (tvf(noise(.25, 2366 + k), 1200, 4200) * hit(.25, .001, .03), .13, .6))
    scuff = grains(s, 300 * np.exp(-T(s) / .10), 2368 + k, 700, 3600, (.001, .008)) * .5
    return drive(suck * 1.2 + snap + scuff, 1.4)


@sound('taijutsu.shunpo.appear', ja='背後の気配', en='A presence behind you', var=2, dist=20)
def _(k):
    s = .55
    flap = tvf(noise(s, 2380 + 5 * k), 500, 3400) * wobble(s, 38, .9, 2381 + k) * env(s, (0, 0), (.006, 1), (.12, .35), (s, 0))
    slide = tvf(noise(s, 2384 + k, .5), 380, 1900) * env(s, (0, .5), (.05, .7), (.30, 0), (s, 0)) * .8 + grains(s, 170 * np.exp(-T(s) / .15), 2386 + k, 600, 3000, (.001, .010)) * .5
    return drive(flap * .8 + slide + smack(s, 2388 + k, 500, 2600, .012) * .6, 1.4)


@sound('taijutsu.shunpo.crit', ja='隙を断つ一撃', en='Opening struck', var=2, dist=30)
def _(k):
    s = .9
    x = smack(s, 2400 + 5 * k, 600, 5200, .012, 4) + modes(s, [520, 1130, 1980, 3050], [.06, .045, .03, .02], [1, .8, .6, .4], 2403 + k)
    hyoshi = wood(s, 1320, 2406, .055) * .8
    air = tvf(noise(s, 2408 + k), 900 + 3600 * np.exp(-T(s) / .05), 9000) * hit(s, .001, .07) * .7
    return reverb(drive(x + hyoshi + air + thump(s, 260, 128, .03, .05) * .6, 1.7), .6, .18, hi=5600)


@sound('taijutsu.shouryuu.kick', ja='踵が天へ突き抜ける', en='Heel launches skyward', var=2, dist=32)
def _(k):
    s = .85
    x = thump(s, 250, 128, .035, .08, 3) * .8 + smack(s, 2430 + 5 * k, 360, 3200, .022, 4) + modes(s, [330, 610, 1080, 1900], [.07, .05, .03, .015], [1, .8, .5, .3], 2433 + k)
    up = tvf(noise(s, 2436 + k, .3), 350 + 2400 * np.minimum(1, T(s) / .45), 900 + 4200 * np.minimum(1, T(s) / .45)) * env(s, (0, 0), (.03, .8), (.35, .45), (s, 0)) * .8
    return reverb(drive(x, 1.8) + up, .5, .14, hi=4200)


@sound('taijutsu.shouryuu.dragon', ja='墨の龍が昇る', en='Ink dragon ascends', dist=36)
def _(k):
    s = 1.6
    x = T(s) / s
    roar = saw(glide(s, 150, 330, .5) * (1 + .03 * np.sin(2 * np.pi * 23 * T(s))), seed=2450)
    roar = tvf(roar, 280, 700 + 1500 * np.sin(np.pi * x) ** 1.5, res=5) * env(s, (0, 0), (.10, .7), (.55, 1), (1.1, .3), (s, 0))
    wind = tvf(noise(s, 2452, .3), 400 + 1700 * x, 1200 + 4200 * x) * swell(s, .42, 1.6, 1.4) * wobble(s, 13, .6, 2453)
    brush_ = tvf(noise(s, 2455), 1600, 5200) * wobble(s, 30, .9, 2456) * swell(s, .22, 1, 1.8) * .4
    drum = mix(s, (modes(.9, [236, 398, 560], [.20, .12, .08], [1, .6, .35], 2457), .02, .6))
    return reverb(drive(roar * .55 + wind + brush_ + drum, 1.4), .9, .2, hi=5200)


@sound('taijutsu.shouryuu.heel', ja='踵が落ちる', en='Axe kick drops', var=2, dist=32)
def _(k):
    s = .8
    x = thump(s, 270, 142, .04, .08, 3) * .75 + smack(s, 2470 + 5 * k, 320, 3000, .024, 4.5) + modes(s, [290, 520, 990, 1700], [.08, .05, .03, .015], [1, .8, .5, .3], 2473 + k)
    down = tvf(noise(s, 2476 + k, .3), 300 + 2600 * np.exp(-T(s) / .14), 900 + 5000 * np.exp(-T(s) / .14)) * hit(s, .002, .16) * .8
    return reverb(drive(x + down, 1.8), .45, .13, hi=3800)


@sound('taijutsu.shouryuu.crash', ja='地が円く割れる', en='Ground cracks open', var=2, dist=40)
def _(k):
    s = 1.5
    x = thump(s, 210, 92, .05, .12, 3) + smack(s, 2490 + 5 * k, 280, 2400, .030, 4) + modes(s, [252, 415, 700], [.12, .08, .05], [1, .7, .4], 2493)
    split = grains(s, 520 * np.exp(-T(s) / .09), 2495 + k, 420, 3800, (.001, .012)) * .9
    fall = grains(s, 110 * swell(s, .35, 1.2, 1.6), 2498 + k, 600, 3200, (.002, .016)) * .6
    return reverb(drive(x + split, 1.8) + fall, .6, .14, hi=4000)


# ---- 剛の型と気拳（打撃の重なり: 布 → 風 → 打 → 罅 → 低い響き） ------------------------------------
def cloth(s, seed, at=.0, tau=.05):
    """袖や裾が張って鳴る「ばっ」"""
    n = tvf(noise(s, seed, .3), 420, 2600 + 1800 * np.exp(-T(s) / tau)) * hit(s, .006, tau) * (1 + .6 * np.sin(2 * np.pi * 47 * T(s)))
    return mix(s, (n, at, 1.0))


@sound('taijutsu.fist_bump', ja='両拳を打ち合わせる', en='Fists bump', var=2, vol=.7)
def _(k):
    s = .4
    return reverb(drive(thump(s, 360 - 20 * k, 170, .02, .035) * .5 + modes(s, [410 + 30 * k, 760, 1240], [.05, .03, .02], [.7, .5, .3], 2508 + k) + smack(s, 2510 + k, 500, 3400, .016) * 1.8 + cloth(s, 2513 + k, .0, .06) * .35, 1.4), .3, .1, hi=3600)


@sound('taijutsu.cloth', ja='袖が鳴る', en='Sleeve snaps', var=4, vol=.55)
def _(k):
    s = .26
    return cloth(s, 2520 + k, .01, .045 + .008 * k) + tvf(noise(s, 2526 + k, .8), 180, 700) * swell(s, .3, 1.2, 2) * .5


@sound('taijutsu.chi_blow', ja='気を乗せた一撃', en='Chi-laden blow', var=4, dist=36)
def _(k):
    s = .95
    x = thump(s, 260 - 12 * k, 96, .035, .08, 3) * .7 + smack(s, 2540 + 7 * k, 380, 4200, .024, 4) * 1.7 + modes(s, [318 + 14 * k, 540, 910], [.07, .05, .03], [.8, .6, .35], 2543 + k)
    burst = tvf(noise(s, 2545 + k, .4), 260 + 900 * np.exp(-T(s) / .07), 700 + 5200 * np.exp(-T(s) / .09)) * hit(s, .002, .15) * 2.2
    tear = grains(s, 420 * np.exp(-T(s) / .06), 2550 + k, 900, 5200, (.001, .007)) * .9
    hum = modes(s, [172 + 6 * k, 259 + 9 * k, 388], [.26, .20, .12], [.5, .34, .2], 2555 + k) * (1 + .4 * np.sin(2 * np.pi * 17 * T(s)))
    return reverb(drive(x + burst + tear + hum * .7, 1.8), .7, .18, hi=4600)


@sound('taijutsu.chi_gather', ja='拳に気が満ちる', en='Chi gathers in the fists', var=2, vol=.7, dist=20)
def _(k):
    s = 1.1
    x = T(s) / s
    draw = tvf(noise(s, 2570 + k, .4), 300 + 900 * x, 900 + 3000 * x) * swell(s, .7, 1.6, 2.2) * wobble(s, 15, .5, 2571)
    tone = sum(np.sin(2 * np.pi * np.cumsum(f * (1 + .5 * x)) / SR) * a for f, a in ((174, .5), (261, .36), (349, .22))) * swell(s, .72, 1.8, 2.4)
    return reverb(draw * .9 + tone * .5, .6, .18, hi=4200)


@sound('taijutsu.ground_slam', ja='拳が地を割る', en='Fists split the ground', var=3, dist=52)
def _(k):
    s = 2.0
    x = thump(s, 190 - 10 * k, 46, .06, .22, 3.2) * 1.25 + smack(s, 2590 + 7 * k, 240, 2600, .030, 4.5) + modes(s, [142, 236, 398, 655], [.22, .15, .09, .05], [1, .8, .5, .3], 2594 + k) * .9
    split = grains(s, 620 * np.exp(-T(s) / .10), 2597 + k, 380, 4200, (.001, .012)) * .95
    run = mix(s, (grains(1.0, 260 * swell(1.0, .2, 1, 2), 2601 + k, 700, 5200, (.0008, .006)), .10, .55))
    air = tvf(noise(s, 2604 + k, .9), 90, 260 + 2400 * np.exp(-T(s) / .09)) * hit(s, .003, .22)
    fall = mix(s, (grains(1.4, 90 * swell(1.4, .3, 1.1, 1.8), 2607 + k, 520, 3000, (.002, .016)), .35, .6))
    return reverb(drive(x + split + air, 1.9) + run + fall, 1.0, .18, hi=4200)
