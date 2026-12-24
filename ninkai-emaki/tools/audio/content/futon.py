"""風遁"""
from dsp import *
from nksound import sound
from parts import *  # noqa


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


# ---- 空弾: 掌で押し固めた空気が、栓を抜くように弾ける

def pop(s, seed, f0, f1, tau):
    """空気の栓。管の共鳴が一瞬で下がる"""
    x = sine(glide(s, f0, f1, tau * .6)) * hit(s, .0012, tau)
    return x + tvf(noise(s, seed, .3), f1 * 1.4, f0 * 2.2, slope=20, res=8) * hit(s, .001, tau * .8) * 1.1


@sound('futon.kuudan.fire', ja='空気を撃ち出す', en='Air bursts from palm', var=3, dist=28)
def _(k):
    s = .5
    ring = tvf(noise(s, 1204 + k), 1500 + 1800 * np.exp(-T(s) / .07), 5200, res=9) * hit(s, .003, .09) * .7
    return drive(pop(s, 1200 + 9 * k, 620 + 40 * k, 210, .055) * 1.3 + ring + whoosh(s, 1210 + k, 420, 2600, .30, .35, .4, 1.2, 2.0) * .6, 1.6)


@sound('futon.kuudan.hit', ja='空気の塊がぶつかる', en='Air bullet thuds', var=3, dist=32)
def _(k):
    s = .8
    body = thump(s, 330 + 20 * k, 95, .03, .09) * .8 + pop(s, 1230 + k, 880, 260, .05) * .8
    slap = smack(s, 1240 + k, 900, 5200, .012) * .7
    grass = grains(s, 90, 1250 + k, 1800, 7000, (.001, .006)) * swell(s, .22, 1, 2.2) * .5
    return drive(body + slap + grass + whoosh(s, 1260 + k, 300, 1800, .16, .5, .3, .9, 2.2) * .8, 1.5)


# ---- 鎌鼬: 薄い刃の笛鳴りと、鼬の短い声

def yip(s, seed, f=1500, at=.0):
    """鼬の「きっ」という声"""
    L = .13
    t = T(L)
    p = f * (1 + .55 * np.sin(np.pi * np.minimum(1, t / L)) ** 1.5)
    x = sine(p) + .45 * sine(p * 2.02) + .2 * sine(p * 3.01)
    return mix(s, (drive(x * swell(L, .35, 1, 1.5), 1.8), at, .5))


@sound('futon.kamaitachi.slash', ja='鎌鼬が駆ける', en='Sickle weasel darts', var=3, dist=32)
def _(k):
    s = .6
    t = T(s)
    edge = tvf(noise(s, 1300 + 7 * k), 2200 + 2600 * np.exp(-((t - .10) / .07) ** 2), 9500, res=11) * swell(s, .20, 1.2, 2.6)
    sing = sine(1900 + 240 * k + 700 * np.exp(-t / .08)) * hit(s, .012, .10) * .16
    return drive(whoosh(s, 1310 + k, 620, 3800, .22, .35, .5, 1.1, 2.3) + edge * .8 + sing + yip(s, 1320 + k, 1350 + 180 * k, .05) * .42, 1.4)


@sound('futon.kamaitachi.cut', ja='鎌がかすめる', en='Sickle nicks', var=3, dist=28)
def _(k):
    s = .4
    return drive(smack(s, 1340 + k, 1400, 7000, .010) + tvf(noise(s, 1344 + k), 1100, 5200, res=6) * hit(s, .001, .045) * 1.2 + metal(s, 1650 + 130 * k, 1346 + k, .10, 1.1, 5) * .22 + thump(s, 420, 160, .02, .04) * .5, 1.6)


@sound('futon.kamaitachi.scar', ja='壁に切り傷が走る', en='Wall gets scored', var=3, dist=28)
def _(k):
    s = .6
    return drive(smack(s, 1350 + k, 900, 5200, .014) + grains(s, 130, 1354 + k, 900, 5200, (.001, .008)) * hit(s, .002, .14) + tvf(noise(s, 1358 + k), 700, 3000, res=8) * hit(s, .001, .06), 1.5)


@sound('futon.kamaitachi.wound', ja='遅れて傷が開く', en='Hidden wounds open', dist=36)
def _(k):
    s = 1.1
    x = np.zeros(n(s))
    for i, at in enumerate((0, .055, .11)):
        q = tvf(noise(.5, 1370 + i), 1500 + 500 * i, 7800, res=8) * hit(.5, .001, .06)
        x = mix(s, (x, 0, 1), (q, at, 1.1), (metal(.6, 1500 + 420 * i, 1380 + i, .22, 1.1, 6), at, .24), (yip(.3, 0, 1500 + 260 * i), at + .10, .5))
    return reverb(drive(x + thump(s, 380, 110, .04, .10) * .8 + whoosh(s, 1390, 420, 3000, .14, .6, .5, 1, 2.4) * .8, 1.6), .7, .12)


# ---- 風乗り: 風を孕む大きな布袋

def flap(s, seed, at=0.0, f=260, tau=.05):
    """厚い布がひとつ、ばさりと煽られる"""
    q = .32
    x = tvf(noise(q, seed, .5), f * .7, f * 5, slope=18, res=4) * hit(q, .006, tau) * 1.2 + smack(q, seed + 1, 700, 3600, .010) * .5
    return mix(s, (x, at, 1))


@sound('futon.kazenori.rise', ja='風袋が膨らみ舞い上がる', en='Wind sack swells and lifts', dist=40)
def _(k):
    s = 1.5
    up = tvf(noise(s, 1400, .3), 240 + 900 * T(s) / s, 900 + 2600 * T(s) / s, slope=20, res=7) * env(s, (0, 0), (.09, 1), (.5, .7), (s, 0), curve=1.3)
    body = flap(s, 1402, 0, 230, .09) * 1.5 + flap(s, 1404, .13, 300, .05) * .8 + flap(s, 1406, .30, 340, .04) * .5
    return drive(up * 1.1 + body + whoosh(s, 1408, 320, 2600, .10, .8, .5, .9, 2.2) * 1.2 + thump(s, 260, 90, .04, .10) * .7, 1.5)


@sound('futon.kazenori.puff', ja='風袋が一息吹く', en='Wind sack puffs', var=3, dist=36)
def _(k):
    s = .95
    lip = tvf(noise(s, 1420 + k), 620 + 60 * k, 1500 + 1500 * np.exp(-T(s) / .12), slope=24, res=10) * hit(s, .010, .20) * 1.1
    return drive(lip + flap(s, 1424 + 5 * k, .0, 250, .06) * 1.2 + flap(s, 1426 + 5 * k, .20, 330, .04) * .5 + whoosh(s, 1430 + k, 380, 2900, .14, .5, .5, .9, 2.3) * .9, 1.5)


@sound('futon.kazenori.loop', ja='風を切って滑空する', en='Gliding on the wind', loop=True, dist=24, vol=.8)
def _(k):
    s = 4.6
    t = T(s)
    a = 520 + 130 * np.sin(2 * np.pi * .37 * t) + 60 * np.sin(2 * np.pi * .9 * t)
    whistle = tvf(noise(s, 1440, .3), a * .86, a * 1.18, slope=30, res=13) * .55 + tvf(noise(s, 1441), a * 2.4, a * 3.1, slope=30, res=11) * .16
    air = bp(noise(s, 1442, .6), 220, 1500) * wobble(s, 3, .35, 1443) * .9 + bp(noise(s, 1444), 1800, 6000) * wobble(s, 5, .5, 1445) * .16
    cloth = sum(flap(s, 1450 + 3 * i, at, 260 + 30 * (i % 3), .035) * (.20 + .08 * (i % 2)) for i, at in enumerate((.3, .72, 1.25, 1.6, 2.2, 2.55, 3.1, 3.7)))
    return loop(drive(whistle + air + cloth, 1.3), .6)


@sound('futon.kazenori.land', ja='風を散らして降り立つ', en='Lands in a gust', var=2, dist=32)
def _(k):
    s = 1.0
    return drive(whoosh(s, 1470 + k, 260, 1900, .10, .8, .4, .8, 2.4) * 1.2 + thump(s, 240, 95, .03, .07) * .7 + flap(s, 1474 + k, .03, 240, .06) + grains(s, 90, 1478 + k, 1500, 6000, (.001, .006)) * hit(s, .02, .22) * .4, 1.5)


@sound('futon.kazenori.fold', ja='風袋がほどける', en='Wind sack unravels', dist=28)
def _(k):
    s = .8
    return drive(flap(s, 1480, .0, 300, .05) + flap(s, 1483, .11, 380, .035) * .7 + flap(s, 1486, .20, 460, .03) * .4 + whoosh(s, 1489, 1500, 500, .2, .3, .4, 1, 2) * .6, 1.3)
